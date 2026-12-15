//! GitHub Trending 网页（`github.com/trending`）通道 —— 解析网页，**没有官方 API**。
//!
//! ## 为什么解析网页
//!
//! GitHub 不提供 Trending 接口：REST 的 OpenAPI 描述与 GraphQL schema 里都没有 `trending`。
//! 官方能替代的只有两样，都给不出「这段时间涨了多少」：
//!
//! - `/search/repositories?sort=stars` —— 排的是**累计**星标；
//! - `/repos/{owner}/{repo}/stargazers/history` —— 按周的新增星标，但得先知道仓库名。
//!
//! Trending 页每行末尾那句 `N stars today / this week / this month` 是唯一现成的增量口径，
//! 所以这里直接取页面、按行解析。
//!
//! ## 脆在哪（改之前先看这里）
//!
//! 页面是给人看的 HTML，没有版本契约：GitHub 改一次结构，这里就可能一行都解析不出来。
//! 因此约定 **解析不出任何行 = 报错**，而不是返回空数组 —— 空数组会被界面读成
//! 「今天没有热门仓库」，把结构变化伪装成正常状态。
//!
//! 定位尽量不靠 class 名（页面正在改样式，出现过 `tmp-mr-3` 这类临时类名）：
//! 仓库名走 `<h2>` 里的 `href="/owner/repo"`，星标 / 复刻走结尾的 `/stargazers` / `/forks`，
//! 语言走 `itemprop="programmingLanguage"`，周期增量走那句英文。行本身的 `<article class="Box-row">`
//! 只做前缀匹配，class 值后面加什么都能认。
//!
//! ## 不带凭据
//!
//! 页面是公开的，请求**不带** Authorization：网页端不认 OAuth token（见 [`super::web`]），
//! 也没有理由把用户的令牌发到 github.com 的网页通道上。

use crate::api::client::shared_http;
use crate::error::{CoreError, Result};
use serde::Serialize;

/// 与 API 客户端同一个 UA（`api/client.rs` 的 `Branchbase/0.1`）。
///
/// 2026-12-15 实测：Trending 页对这个 UA 与对桌面 Chrome UA 返回同样的完整页面。
const TRENDING_UA: &str = "Branchbase/0.1";

/// 一行的起点标签与 class 前缀（class 值允许带后缀，属性顺序不假设）。
const ROW_TAG: &str = "<article";
const ROW_CLASS: &str = "class=\"Box-row";

/// 统计周期。网页上认不出的值按日报处理，这里保持一致。
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub enum Since {
    #[default]
    Daily,
    Weekly,
    Monthly,
}

impl Since {
    /// 网页参数值（`?since=`）。
    pub fn as_str(self) -> &'static str {
        match self {
            Self::Daily => "daily",
            Self::Weekly => "weekly",
            Self::Monthly => "monthly",
        }
    }

    /// 认参数值；未知值按日报（网页的行为）。
    pub fn from_wire(s: &str) -> Self {
        match s {
            "weekly" => Self::Weekly,
            "monthly" => Self::Monthly,
            _ => Self::Daily,
        }
    }
}

/// Trending 页的一行。
#[derive(Debug, Clone, PartialEq, Eq, Serialize)]
pub struct TrendingRepo {
    pub owner: String,
    pub repo: String,
    pub description: String,
    pub language: Option<String>,
    /// 累计星标。
    pub stars: u64,
    /// 累计复刻。
    pub forks: u64,
    /// 这一周期（日报 / 周报 / 月报）新增的星标数。
    pub stars_period: u64,
}

/// 取 Trending 页的 HTML（匿名 GET，不带凭据）。
pub async fn fetch(host: &str, since: Since) -> Result<String> {
    let base = if host.is_empty() || host == "github.com" {
        "https://github.com".to_string()
    } else {
        format!("https://{host}")
    };
    let url = format!("{base}/trending?since={}", since.as_str());
    let resp = shared_http()
        .get(&url)
        .header("User-Agent", TRENDING_UA)
        .header("Accept", "text/html,application/xhtml+xml")
        .send()
        .await?;
    let status = resp.status();
    let text = resp.text().await?;
    if !status.is_success() {
        return Err(CoreError::http(status.as_u16(), ""));
    }
    Ok(text)
}

/// 取 Trending 并解析成仓库数组 JSON（给 JNI 的唯一入口）。
///
/// `options` 是 JSON 对象 `{"since":"daily|weekly|monthly"}`；缺字段、认不出的值、
/// 解析不了的 JSON 都按日报 —— 与网页的行为一致，调用方不必为拼错一个字段背锅。
pub async fn trending(host: &str, options: &str) -> Result<String> {
    let since = serde_json::from_str::<serde_json::Value>(options)
        .ok()
        .and_then(|v| v.get("since").and_then(|s| s.as_str()).map(Since::from_wire))
        .unwrap_or_default();
    let html = fetch(host, since).await?;
    let rows = parse(&html);
    if rows.is_empty() {
        return Err(CoreError::Other(
            "网页结构变化：trending 页没有解析出任何仓库".into(),
        ));
    }
    serde_json::to_string(&rows).map_err(Into::into)
}

/// 把整页解析成行列表。认不出仓库名的行直接跳过（宁缺毋滥）。
pub fn parse(html: &str) -> Vec<TrendingRepo> {
    let mut rows = Vec::new();
    let mut rest = html;
    while let Some(start) = rest.find(ROW_TAG) {
        let after_tag = &rest[start + ROW_TAG.len()..];
        let Some(tag_end) = after_tag.find('>') else {
            break;
        };
        if !is_row_tag(&after_tag[..tag_end]) {
            rest = after_tag;
            continue;
        }
        let body = &after_tag[tag_end + 1..];
        // 没闭合就不解析：截断的响应里这一行可能只到一半，照样能认出仓库名，
        // 但星标 / 增量是缺的 —— 给半行不如不给。
        let Some(end) = body.find("</article>") else {
            break;
        };
        if let Some(repo) = parse_row(&body[..end]) {
            rows.push(repo);
        }
        rest = &body[end..];
    }
    rows
}

/// 这个 `<article …>` 是不是一条仓库行：class 里要有 `Box-row` 这个**词**
/// （`Box-row-header` 这种不算），后面跟着引号或空白。
fn is_row_tag(tag: &str) -> bool {
    tag.match_indices(ROW_CLASS).any(|(i, _)| {
        matches!(
            tag.as_bytes().get(i + ROW_CLASS.len()),
            Some(b'"') | Some(b' ') | Some(b'\t') | Some(b'\n')
        )
    })
}

/// 解析一行。`<h2>` 里没有像样的 `/owner/repo` 链接就算这行认不出。
fn parse_row(row: &str) -> Option<TrendingRepo> {
    let (owner, repo) = repo_path(row)?;
    // 说明是 `</h2>` 之后的第一个 `<p>`；没有就是没有描述。
    let description = after(row, "</h2>")
        .and_then(|rest| element_text(rest, "<p", "</p>"))
        .map(clean)
        .unwrap_or_default();
    let language = element_text(row, "itemprop=\"programmingLanguage\"", "</span>")
        .map(clean)
        .filter(|s| !s.is_empty());
    Some(TrendingRepo {
        owner,
        repo,
        description,
        language,
        stars: link_count(row, "/stargazers\""),
        forks: link_count(row, "/forks\""),
        stars_period: period_stars(row),
    })
}

/// `<h2>` 里第一个 `href="/owner/repo"` 拆成 owner / repo。
///
/// 只认恰好两段、且两段都非空的路径：`/login?return_to=…`、带子路径的地址都因此被排除。
fn repo_path(row: &str) -> Option<(String, String)> {
    let h2 = after(row, "<h2")?;
    let href = after(h2, "href=\"/")?;
    let path = &href[..href.find('"')?];
    let path = path.split(['?', '#']).next().unwrap_or(path);
    let mut parts = path.split('/');
    let owner = parts.next()?.trim();
    let repo = parts.next()?.trim();
    if parts.next().is_some() || owner.is_empty() || repo.is_empty() {
        return None;
    }
    Some((owner.to_string(), repo.to_string()))
}

/// `needle` 之后的内容。
fn after<'a>(haystack: &'a str, needle: &str) -> Option<&'a str> {
    haystack
        .find(needle)
        .map(|i| &haystack[i + needle.len()..])
}

/// 从 `open` 所在标签的 `>` 之后取到 `close` 之前（标签之间的原文，可能还含标签）。
fn element_text<'a>(haystack: &'a str, open: &str, close: &str) -> Option<&'a str> {
    let rest = after(haystack, open)?;
    let gt = rest.find('>')?;
    let inner = &rest[gt + 1..];
    Some(inner.split(close).next().unwrap_or(inner))
}

/// 行内某个链接（`href` 以 `suffix` 结尾）里的数字，如 `/stargazers"` 后的 `14,754`。
fn link_count(row: &str, suffix: &str) -> u64 {
    let Some(rest) = after(row, suffix) else {
        return 0;
    };
    let Some(gt) = rest.find('>') else {
        return 0;
    };
    let text = rest[gt + 1..].split("</a>").next().unwrap_or("");
    // 先去标签：真实页面里数字前面是一整段 `<svg viewBox="0 0 16 16"><path d="M8 .25a.75…">`，
    // 直接数数字会把图标路径里的全算进去。
    parse_number(&strip_tags(text))
}

/// 行尾那句 `1,689 stars today` 里的数字。三个周期词都找一遍，网页换措辞时至少还能认出一档。
fn period_stars(row: &str) -> u64 {
    for phrase in [" stars today", " stars this week", " stars this month"] {
        if let Some(i) = row.find(phrase) {
            return number_before(&row[..i]);
        }
    }
    0
}

/// 文本里的数字（千分位逗号忽略）；没有数字返回 0。
fn parse_number(text: &str) -> u64 {
    let digits: String = text.chars().filter(|c| c.is_ascii_digit()).collect();
    digits.parse().unwrap_or(0)
}

/// 文本**末尾**的那串数字（`1,689 stars today` 里 `stars` 之前的部分）。
///
/// 只认 ASCII 数字与逗号，所以回退点永远落在字符边界上，不会切进多字节字符中间。
fn number_before(text: &str) -> u64 {
    let bytes = text.as_bytes();
    let mut start = bytes.len();
    while start > 0 && (bytes[start - 1].is_ascii_digit() || bytes[start - 1] == b',') {
        start -= 1;
    }
    parse_number(&text[start..])
}

/// 去标签 + 解实体 + 压空白。
fn clean(raw: &str) -> String {
    decode_entities(&strip_tags(raw))
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
}

/// 去掉 `<…>`（没有闭合的 `<` 之后的内容一并丢掉）。
fn strip_tags(raw: &str) -> String {
    let mut out = String::with_capacity(raw.len());
    let mut rest = raw;
    while let Some(lt) = rest.find('<') {
        out.push_str(&rest[..lt]);
        match rest[lt..].find('>') {
            Some(gt) => rest = &rest[lt + gt + 1..],
            None => {
                rest = "";
                break;
            }
        }
    }
    out.push_str(rest);
    out
}

/// 解 HTML 实体（命名的那几个 + 数字引用）。认不出的 `&…` 原样留着。
fn decode_entities(s: &str) -> String {
    if !s.contains('&') {
        return s.to_string();
    }
    let mut out = String::with_capacity(s.len());
    let mut rest = s;
    while let Some(amp) = rest.find('&') {
        out.push_str(&rest[..amp]);
        let tail = &rest[amp..];
        // 实体最长也就 `&#x10FFFF;`（9 个字符）；更长的多半是正文里的 `&`，不是实体。
        let entity = tail
            .find(';')
            .filter(|semi| *semi <= 10)
            .map(|semi| &tail[1..semi]);
        let decoded = entity.and_then(|e| match e {
            "amp" => Some('&'),
            "lt" => Some('<'),
            "gt" => Some('>'),
            "quot" => Some('"'),
            "apos" | "#39" => Some('\''),
            "nbsp" => Some(' '),
            _ if e.starts_with("#x") || e.starts_with("#X") => {
                u32::from_str_radix(&e[2..], 16).ok().and_then(char::from_u32)
            }
            _ if e.starts_with('#') => e[1..].parse::<u32>().ok().and_then(char::from_u32),
            _ => None,
        });
        match decoded {
            Some(c) => {
                out.push(c);
                rest = &tail[entity.unwrap().len() + 2..];
            }
            None => {
                out.push('&');
                rest = &tail[1..];
            }
        }
    }
    out.push_str(rest);
    out
}

#[cfg(test)]
mod tests {
    use super::{decode_entities, parse, parse_row, Since, TrendingRepo};

    /// 一行真实页面的骨架（2026-12-15 取样后裁掉头像、SVG 路径与埋点属性）。
    const ROW: &str = r#"
<article class="Box-row">
<div class="float-right d-flex">
<a href="/login?return_to=%2Fcli%2Fcli" rel="nofollow">Star</a>
</div>
<h2 class="h3 lh-condensed">
<a data-hydro-click="{&quot;event_type&quot;:&quot;explore.click&quot;}" href="/cli/cli">
<span class="text-normal">cli /</span>
cli</a>  </h2>
<p class="col-9 color-fg-muted my-1 tmp-pr-4">
GitHub’s official command line tool
</p>
<div class="f6 color-fg-muted mt-2">
<span class="tmp-mr-3 d-inline-block ml-0 tmp-ml-0">
<span class="repo-language-color" style="background-color: #3572A5"></span>
<span itemprop="programmingLanguage">Go</span>
</span>
<a href="/cli/cli/stargazers" class="tmp-mr-3 Link Link--muted d-inline-block"><svg aria-label="star" height="16" viewBox="0 0 16 16" width="16"><path d="M8 .25a.75.75 0 0 1 .673.418l1.882 3.815"></path></svg>
39,812</a>
<a href="/cli/cli/forks" class="tmp-mr-3 Link Link--muted d-inline-block"><svg aria-label="fork" height="16" viewBox="0 0 16 16" width="16"><path d="M5 5.372v.878c0 .414.336.75.75.75"></path></svg>
6,300</a>
<span class="d-inline-block float-sm-right"><svg class="octicon octicon-star"></svg>
1,689 stars today
</span>  </div>
</article>
"#;

    #[test]
    fn parses_a_full_row() {
        let rows = parse(ROW);
        assert_eq!(
            rows,
            vec![TrendingRepo {
                owner: "cli".into(),
                repo: "cli".into(),
                description: "GitHub’s official command line tool".into(),
                language: Some("Go".into()),
                stars: 39812,
                forks: 6300,
                stars_period: 1689,
            }]
        );
    }

    #[test]
    fn row_without_description_language_or_period() {
        let row = r#"<article class="Box-row">
<h2 class="h3 lh-condensed"><a href="/o/r">o/r</a></h2>
<div><a href="/o/r/stargazers">12</a><a href="/o/r/forks">3</a></div>
</article>"#;
        let rows = parse(row);
        assert_eq!(rows.len(), 1);
        assert_eq!(rows[0].description, "");
        assert_eq!(rows[0].language, None);
        assert_eq!(rows[0].stars, 12);
        assert_eq!(rows[0].forks, 3);
        assert_eq!(rows[0].stars_period, 0);
    }

    #[test]
    fn reads_all_three_period_phrases() {
        for (phrase, expected) in [
            ("42 stars today", 42),
            ("1,234 stars this week", 1234),
            ("9,876 stars this month", 9876),
        ] {
            let row = format!(
                r#"<article class="Box-row"><h2><a href="/o/r">o/r</a></h2><span>{phrase}</span></article>"#
            );
            assert_eq!(parse(&row)[0].stars_period, expected, "{phrase}");
        }
    }

    #[test]
    fn tolerates_extra_classes_and_attributes_on_the_row_tag() {
        let row = r#"<article class="Box-row Box-row--padded" data-view-component="true">
<h2><a href="/o/r">o/r</a></h2></article>"#;
        assert_eq!(parse(row).len(), 1);
    }

    #[test]
    fn skips_rows_without_a_repo_link() {
        // 侧栏 / 其它板块的 article，以及 `</h2>` 前没有仓库链接的行，都不该进来
        let html = r#"<article class="Box-row">nothing here</article>
<article class="Box-row"><h2><a href="/login?return_to=%2Fcli%2Fcli">Star</a></h2></article>
<article class="Box-row"><h2><a href="/o/r/tree/main">o/r</a></h2></article>
<article class="Box-row"><h2><a href="/cli/cli">cli/cli</a></h2></article>"#;
        let rows = parse(html);
        assert_eq!(rows.len(), 1);
        assert_eq!((rows[0].owner.as_str(), rows[0].repo.as_str()), ("cli", "cli"));
    }

    #[test]
    fn ignores_articles_of_other_classes() {
        let html = r#"<article class="Box-row-header"><h2><a href="/a/b">a/b</a></h2></article>
<article class="Box-row"><h2><a href="/c/d">c/d</a></h2></article>"#;
        let rows = parse(html);
        assert_eq!(rows.len(), 1);
        assert_eq!(rows[0].repo, "d");
    }

    #[test]
    fn empty_or_unrelated_html_yields_no_rows() {
        assert!(parse("").is_empty());
        assert!(parse("<html><body><div>It looks like we don't have any trending repositories.</div></body></html>").is_empty());
        // 行没闭合（截断的响应）：不该死循环，也不该把半行当成完整的一行
        assert!(parse("<article class=\"Box-row\"><h2><a href=\"/o/r\">o/r</a>").is_empty());
    }

    #[test]
    fn description_is_stripped_decoded_and_collapsed() {
        let row = r#"<article class="Box-row"><h2><a href="/o/r">o/r</a></h2>
<p class="col-9">  A &amp; B &lt;3 &#39;x&#39; &quot;y&quot; &nbsp; <b>bold</b>
   emoji 🚀 &unknown; &#x4E2D;  </p></article>"#;
        assert_eq!(
            parse(row)[0].description,
            "A & B <3 'x' \"y\" bold emoji 🚀 &unknown; 中"
        );
    }

    #[test]
    fn multibyte_text_never_panics() {
        // 周期短语前面紧挨着多字节字符：回退找数字时不能切进字符中间
        let row = "<article class=\"Box-row\"><h2><a href=\"/o/r\">o/r</a></h2><span>热门仓库 stars today</span></article>";
        assert_eq!(parse(row)[0].stars_period, 0);
        assert!(decode_entities("名&名").contains('&'));
    }

    #[test]
    fn repo_path_rejects_anything_but_two_segments() {
        assert!(parse_row("<h2><a href=\"/only\">x</a></h2>").is_none());
        assert!(parse_row("<h2><a href=\"/a/b/c\">x</a></h2>").is_none());
        assert!(parse_row("<h2><a href=\"/a//\">x</a></h2>").is_none());
        assert!(parse_row("<div>no h2</div>").is_none());
        let pair = parse_row("<h2><a href=\"/a/b?x=1#y\">x</a></h2>").unwrap();
        assert_eq!((pair.owner.as_str(), pair.repo.as_str()), ("a", "b"));
    }

    #[test]
    fn since_falls_back_to_daily_for_unknown_values() {
        assert_eq!(Since::from_wire("weekly"), Since::Weekly);
        assert_eq!(Since::from_wire("monthly"), Since::Monthly);
        assert_eq!(Since::from_wire("daily"), Since::Daily);
        assert_eq!(Since::from_wire("bogus"), Since::Daily);
        assert_eq!(Since::from_wire(""), Since::Daily);
        assert_eq!(Since::default(), Since::Daily);
        assert_eq!(Since::Weekly.as_str(), "weekly");
    }
}
