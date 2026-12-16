//! GitHub 网页（github.com）通道 —— 用浏览器会话 Cookie 调网页内部端点。
//!
//! ## 为什么需要这条通道
//!
//! 仓库级的「自定义通知」（Watch 面板里的 Custom）**没有公开 API**：
//! - REST 的 `PUT /repos/{o}/{r}/subscription` 只有 `subscribed` / `ignored` 两个布尔；
//! - GraphQL 的 `SubscriptionState` 只有 `SUBSCRIBED` / `IGNORED` / `UNSUBSCRIBED`。
//!
//! 网页版走的是 `POST /{owner}/{repo}/notifications/subscribe`（Rails 内部端点）。
//! OAuth token 到不了那里：实测 github.com 的 HTML 与内部端点**只认浏览器会话 cookie**，
//! 带 `Authorization: token/bearer` 或 Basic 一律 302 到 `/login`。因此 App 侧先用内嵌
//! WebView 让用户登录一次，把 Cookie 交给这里。
//!
//! ## 防伪要求（照搬网页版 `verifiedFetch`，见 notifications-subscriptions-menu 的运行时）
//!
//! 网页版 POST 不带 `authenticity_token` 表单字段，靠这几个头：
//! - `X-Requested-With: XMLHttpRequest`
//! - `X-Fetch-Nonce: <meta name="fetch-nonce">` —— **每次页面加载不同、与会话绑定**，
//!   所以每次写入前都必须重新取一次页面；
//! - `X-GitHub-Client-Version: <meta name="release">`
//! - `GitHub-Verified-Fetch: true`
//!
//! ## 顺带解决「判定准确性」
//!
//! 同一个仓库页的 `react-app.embeddedData` 里 `payload.sidebarAbout` 一次给出网页版的真实关系态：
//! `star.viewerHasStarred` / `fork.canFork` / `fork.forkabilityError` /
//! `watch.subscriptionType` / `watch.subscribableThreadTypes`。
//! 这比 REST 更接近网页语义（例如 `forkabilityError` 能直接区分「自己的仓库」与
//! 「组织禁用了复刻」），而且**一个请求就够**。

use crate::api::client::shared_http;
use crate::error::{CoreError, Result};

/// 网页 UA。
///
/// 用桌面 Chrome：GitHub 的 React 页面在桌面 UA 下才会输出
/// `react-app.embeddedData`（判定数据的载体）；移动 UA 会拿到精简页面。
const WEB_UA: &str =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";

/// 仓库页 embeddedData 的定位标记（`<script type="application/json" data-target="…">`）。
const EMBEDDED_MARK: &str = "data-target=\"react-app.embeddedData\">";

/// 一个已登录的 GitHub 网页会话（cookie 由 App 的 WebView 导出）。
#[derive(Debug, Clone)]
pub struct WebSession {
    host: String,
    cookie: String,
}

/// 网页会话失效的稳定码。壳侧据此换本地化文案，并清掉过期的 Cookie。
const SESSION_EXPIRED: &str = "WEB_SESSION_EXPIRED";

/// 「网页会话已失效」的引擎错误（带稳定码，见 [SESSION_EXPIRED]）。
fn session_expired() -> CoreError {
    CoreError::coded(SESSION_EXPIRED, "网页会话已失效，请重新登录 GitHub")
}

/// 带会话 Cookie 取回的页面是否其实**没有登录**（纯函数，有单测）。
///
/// 判据与写路径一直用的那条相同：已登录页面才带非空的 `user-login` meta。
/// 它是会话过期最早、也最可靠的信号 —— 过期后 GitHub 对公开页仍回 200，只是把人当游客。
fn is_logged_out(html: &str) -> bool {
    extract_meta(html, "user-login").unwrap_or_default().is_empty()
}

impl WebSession {
    pub fn new(host: impl Into<String>, cookie: impl Into<String>) -> Self {
        Self { host: host.into(), cookie: cookie.into() }
    }

    /// 网页站点的根（网页端点在 github.com，不在 api.github.com）。
    fn base(&self) -> String {
        if self.host.is_empty() || self.host == "github.com" {
            "https://github.com".to_string()
        } else {
            format!("https://{}", self.host)
        }
    }

    /// 带会话的网页 GET，返回 HTML 文本。
    ///
    /// cookie 为空 = **匿名访问**：判定数据里 `canStar`/`canWatch` 都是 false，
    /// 但 Custom 的可选事件清单（`subscribableThreadTypes`）依然可读 ——
    /// 它是仓库能力而非用户状态，公开页就有。
    pub async fn get_html(&self, path: &str) -> Result<String> {
        let url = format!("{}{}", self.base(), path);
        let mut req = shared_http()
            .get(&url)
            .header("User-Agent", WEB_UA)
            .header("Accept", "text/html,application/xhtml+xml");
        if !self.cookie.is_empty() {
            req = req.header("Cookie", &self.cookie);
        }
        let resp = req.send().await?;
        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            return Err(CoreError::http(status.as_u16(), ""));
        }
        Ok(text)
    }

    /// 仓库页的判定数据（`react-app.embeddedData` 的 JSON 文本，已从 230KB 页面里剥出来）。
    ///
    /// **读路径也校验登录态**（2.2.8 / 642）：带了 Cookie 却拿到未登录页面 = 会话已失效，如实报错。
    /// 以前这里只看 2xx，过期后静默返回游客视角的数据（`viewerHasStarred` / `canStar` / `canWatch`
    /// 全是 false），调用方只能靠 `canStar != false` 猜；现在壳侧拿到稳定码就能清掉过期 Cookie、
    /// 提示重新登录。没带 Cookie（匿名）不算失效 —— 那份游客数据本来就是调用方要的。
    pub async fn repo_embedded(&self, owner: &str, repo: &str) -> Result<String> {
        let html = self.get_html(&format!("/{owner}/{repo}")).await?;
        if !self.cookie.is_empty() && is_logged_out(&html) {
            return Err(session_expired());
        }
        extract_embedded_data(&html)
            .map(|s| s.to_string())
            .ok_or_else(|| CoreError::Other("网页结构变化：找不到 react-app.embeddedData".into()))
    }

    /// 调一个网页内部 POST 端点（网页版 FormData 的等价形态）。
    ///
    /// 自己先取一次 [page_path] 拿当次的 `fetch-nonce` / `release`，再发 POST ——
    /// nonce 与会话绑定且每次页面加载都变，复用旧值会被判为伪造请求（422）。
    pub async fn post_form(
        &self,
        page_path: &str,
        post_path: &str,
        fields: &[(String, String)],
    ) -> Result<String> {
        let html = self.get_html(page_path).await?;
        // 会话过期的最早信号：已登录页面才会带非空的 user-login（与读路径同一条判据）
        if is_logged_out(&html) {
            return Err(session_expired());
        }
        let nonce = extract_meta(&html, "fetch-nonce").unwrap_or_default();
        let version = extract_meta(&html, "release").unwrap_or_default();

        let mut serializer = url::form_urlencoded::Serializer::new(String::new());
        for (k, v) in fields {
            serializer.append_pair(k, v);
        }
        let body = serializer.finish();

        let base = self.base();
        let url = format!("{base}{post_path}");
        // 用**不跟随重定向**的客户端：会话过期时 GitHub 把内部 POST 302 到 /login，
        // 跟随会把登录页当成写成功的正文（见 client.rs 的 web_form_http）。
        let resp = crate::api::client::web_form_http()
            .post(&url)
            .header("Cookie", &self.cookie)
            .header("User-Agent", WEB_UA)
            .header("Accept", "application/json")
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("X-Requested-With", "XMLHttpRequest")
            .header("X-Fetch-Nonce", nonce)
            .header("X-GitHub-Client-Version", version)
            .header("GitHub-Verified-Fetch", "true")
            .header("Referer", format!("{base}{page_path}"))
            .header("Origin", base)
            .body(body)
            .send()
            .await?;

        let status = resp.status();
        let text = resp.text().await?;
        // 未跟随重定向：302/303 基本就是会话掉了（网页端会踢回登录页）
        if status.is_redirection() {
            return Err(session_expired());
        }
        if !status.is_success() {
            let brief: String = text.chars().take(200).collect();
            return Err(CoreError::http(status.as_u16(), &brief));
        }
        Ok(text)
    }
}

/// 取出 `react-app.embeddedData` 那段 JSON（找不到返回 None）。
///
/// 不用正则：页面 230KB，而标记唯一、`</script>` 紧随其后，字符串查找足够且没有额外依赖。
pub fn extract_embedded_data(html: &str) -> Option<&str> {
    let start = html.find(EMBEDDED_MARK)? + EMBEDDED_MARK.len();
    let rest = &html[start..];
    let end = rest.find("</script>")?;
    Some(rest[..end].trim())
}

/// 取 `<meta name="X" content="Y">` 的 Y。
///
/// GitHub 输出的属性顺序固定为 `name` 在前、`content` 紧随（`<meta name="release" content="…"
/// data-turbo-track="reload">` 这种尾巴不影响）；仍做循环查找，避免页面里出现同名子串时取错。
pub fn extract_meta(html: &str, name: &str) -> Option<String> {
    let needle = format!("name=\"{name}\"");
    let mut from = 0usize;
    while let Some(rel) = html[from..].find(&needle) {
        let idx = from + rel;
        // 400 字节窗口：`content="…"` 一定紧跟 meta 标签，不必扫整页。
        // **终点可能落在多字节字符中间**（content 里有中文 / emoji 的页面），旧实现直接
        // `&html[idx..end]` 会 panic："byte index is not a char boundary" —— panic 跨过
        // `extern "system"` 边界就是 SIGABRT（issue #2 P0-4 的另一半；JNI 侧的兜底见
        // `bridge/jni.rs`，这里是不该依赖兜底的那一层）。退到最近的字符边界即可：
        // 窗口只用于找 `content="`，少几个字节不影响结果。
        let end = floor_char_boundary(html, (idx + 400).min(html.len()));
        let window = &html[idx..end];
        if let Some(c) = window.find("content=\"") {
            let s = c + "content=\"".len();
            if let Some(e) = window[s..].find('"') {
                return Some(window[s..s + e].to_string());
            }
        }
        from = idx + needle.len();
    }
    None
}

/// 把字节下标退到最近的 UTF-8 字符边界（`str::floor_char_boundary` 至今仍是 unstable）。
///
/// 传进来的 `i` 超出 `s.len()` 时返回 `s.len()`，因此可以安全地用于「min(上限)」之后的切片。
fn floor_char_boundary(s: &str, mut i: usize) -> usize {
    if i >= s.len() {
        return s.len();
    }
    while i > 0 && !s.is_char_boundary(i) {
        i -= 1;
    }
    i
}

#[cfg(test)]
mod tests {
    use super::{SESSION_EXPIRED, extract_embedded_data, extract_meta, is_logged_out, session_expired};

    /// 读路径的登录态判据：带 Cookie 却拿到「未登录」页面 = 会话已失效。
    #[test]
    fn logged_out_page_is_detected_by_empty_user_login() {
        assert!(is_logged_out("<meta name=\"user-login\" content=\"\">"));
        assert!(is_logged_out("<html>没有这个 meta 的页面</html>"));
        assert!(!is_logged_out("<meta name=\"user-login\" content=\"octocat\">"));
    }

    /// 失效要给**稳定码**：壳侧靠它换本地化文案、清掉过期 Cookie，而不是去匹配中文原文。
    #[test]
    fn session_expired_carries_a_stable_code() {
        assert_eq!(Some(SESSION_EXPIRED), session_expired().code());
    }

    #[test]
    fn meta_content_is_read() {
        let html = r#"<meta name="fetch-nonce" content="v2:abc-123"><meta name="user-login" content="">"#;
        assert_eq!(extract_meta(html, "fetch-nonce").as_deref(), Some("v2:abc-123"));
        assert_eq!(extract_meta(html, "user-login").as_deref(), Some(""));
        assert_eq!(extract_meta(html, "release"), None);
    }

    /// `release` 后面还挂着别的属性 —— 不能把 ` data-turbo-track="reload"` 一起吃进去。
    #[test]
    fn meta_stops_at_closing_quote() {
        let html = r#"<meta name="release" content="54447dd" data-turbo-track="reload">"#;
        assert_eq!(extract_meta(html, "release").as_deref(), Some("54447dd"));
    }

    #[test]
    fn embedded_data_is_extracted() {
        let html = r#"<div><script type="application/json" data-target="react-app.embeddedData">{"payload":{"a":1}}</script></div>"#;
        assert_eq!(extract_embedded_data(&html), Some(r#"{"payload":{"a":1}}"#));
        assert_eq!(extract_embedded_data("<html></html>"), None);
    }

    /// 400 字节窗口的终点落在多字节字符中间时不得 panic（旧实现直接切片 → SIGABRT）。
    ///
    /// 构造：`name="x"` 之后放 3 字节宽的中文，让 `idx + 400` 正好切在第 134 个字符中间。
    #[test]
    fn meta_window_does_not_split_multibyte_chars() {
        let filler = "名".repeat(300); // 900 字节，远超窗口
        let html = format!(r#"<meta name="x" content="c">{filler}"#);
        let idx = 0;
        // 400 与 3 互质之外的组合：确认窗口终点确实不在边界上（否则这个测试是空转的）
        let end = (idx + 400).min(html.len());
        assert!(!html.is_char_boundary(end), "测试构造失误：400 恰好落在字符边界");
        assert_eq!(extract_meta(&html, "x").as_deref(), Some("c"));
    }

    /// 字符边界回退：正好落在边界上时不动；越界时钳到末尾。
    #[test]
    fn floor_char_boundary_is_safe() {
        let s = "a名"; // 4 字节：`a` 占 0、`名` 占 1..=3
        assert_eq!(super::floor_char_boundary(s, 0), 0);
        assert_eq!(super::floor_char_boundary(s, 1), 1);
        assert_eq!(super::floor_char_boundary(s, 2), 1); // 切在「名」中间 → 退到 1
        assert_eq!(super::floor_char_boundary(s, 3), 1);
        assert_eq!(super::floor_char_boundary(s, 4), 4); // 末尾本身是边界
        assert_eq!(super::floor_char_boundary(s, 99), 4);
    }
}
