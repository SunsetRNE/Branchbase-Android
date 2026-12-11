//! 带**响应头元数据**的 GET 结果与 JNI 信封（`docs/specs/github-api-ports.md` §2）。
//!
//! ## 为什么单独一个文件
//!
//! [`crate::api::client::ApiClient::get_json`] 只把 body 带回来：条件请求（`etag` / `last-modified`）、
//! 限流退避（`retry-after` / `x-ratelimit-*`）、能力发现（`x-oauth-scopes`）三件事都只能从**响应头**拿，
//! 而它把 304 也折成 `HTTP_304` 错误（`!status.is_success()`）。这里给一条**平行**的新路：
//! 老函数一个字节都不改，调用方按需选用。
//!
//! 纯函数（信封序列化 / 头白名单 / 截断）都在这里，单测不碰网络。

use serde::Deserialize;

/// 透出的响应头**白名单**（全小写）。
///
/// 为什么是白名单而不是「全量透出」：信封要过 JNI 字符串、再进日志与缓存键，
/// `set-cookie` 之类既没用又是负担；只给上层真正会用的十个。
pub(crate) const META_HEADER_ALLOWLIST: [&str; 10] = [
    "etag",
    "last-modified",
    "x-ratelimit-limit",
    "x-ratelimit-remaining",
    "x-ratelimit-reset",
    "x-ratelimit-resource",
    "retry-after",
    "x-poll-interval",
    "x-oauth-scopes",
    "x-github-request-id",
];

/// 错误 body 的截断上限（字节，按 UTF-8 字符边界切）。
///
/// 错误 body 只进日志（界面按 `code` 换文案），而 GitHub 的错误页在个别情况下会很大；
/// 截到 8 KiB 既够排障，又不让一个失败响应占满 JNI 字符串。
pub(crate) const ERROR_BODY_MAX_BYTES: usize = 8 * 1024;

/// 一次 GET 的元数据结果。
///
/// 与 `get_json` 的两处刻意差别：
/// - **4xx / 5xx / 304 也算 `Ok`**（带 [`status`](Self::status)）：调用方要按状态码分支
///   （304 = 没变、429 = 退避、401 = 续期），折成 `Err` 就只剩一句文案；
/// - **带响应头白名单**（[`headers`](Self::headers)）。
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct HttpMeta {
    pub status: u16,
    /// 2xx 的原文；304 时为 `None`；错误 body 截到 [`ERROR_BODY_MAX_BYTES`]。
    pub body: Option<String>,
    /// 白名单内的响应头（小写名）。**缺失的头不出现**（不要空串 —— 上层要分得清「缺失」与「空」）。
    pub headers: Vec<(String, String)>,
}

impl HttpMeta {
    /// 这一轮是不是 2xx。
    pub fn is_success(&self) -> bool {
        (200..300).contains(&self.status)
    }

    /// 304：条件请求命中，body 为空。
    pub fn not_modified(&self) -> bool {
        self.status == 304
    }

    /// 取一个头（大小写不敏感；缺失返回 `None`）。
    pub fn header(&self, name: &str) -> Option<&str> {
        self.headers
            .iter()
            .find(|(k, _)| k.eq_ignore_ascii_case(name))
            .map(|(_, v)| v.as_str())
    }
}

impl HttpMeta {
    /// 把一次**已经读完**的响应折成 [`HttpMeta`]（纯函数，单测不碰网络）。
    ///
    /// 口径：
    /// - 2xx：body 原样；
    /// - 304：`body = None`（条件请求命中，本来就没有 body）；
    /// - 其它（4xx / 5xx / 3xx）：body 截到 [`ERROR_BODY_MAX_BYTES`] —— 只进日志。
    pub(crate) fn from_response(
        status: reqwest::StatusCode,
        headers: &reqwest::header::HeaderMap,
        text: String,
    ) -> Self {
        let body = if status.is_success() {
            Some(text)
        } else if status.as_u16() == 304 {
            None
        } else {
            Some(truncate_utf8(text, ERROR_BODY_MAX_BYTES))
        };
        Self {
            status: status.as_u16(),
            body,
            headers: collect_headers(headers),
        }
    }
}

/// 从响应头里挑出白名单内的那些（名统一小写；值不是合法 UTF-8 的头直接跳过）。
pub(crate) fn collect_headers(map: &reqwest::header::HeaderMap) -> Vec<(String, String)> {
    META_HEADER_ALLOWLIST
        .iter()
        .filter_map(|name| {
            map.get(*name)
                .and_then(|v| v.to_str().ok())
                .map(|v| (name.to_string(), v.to_string()))
        })
        .collect()
}

/// 按 UTF-8 字符边界截断（超长时截到不超过 `max` 字节的最后一个完整字符）。
pub(crate) fn truncate_utf8(text: String, max: usize) -> String {
    if text.len() <= max {
        return text;
    }
    let mut end = max;
    while end > 0 && !text.is_char_boundary(end) {
        end -= 1;
    }
    text[..end].to_string()
}

/// `nativeGetJsonWithMeta` 的 `options` 入参。
///
/// 走 JSON 而不是继续加形参：以后加字段不用再动 JNI 签名（ABI）。
/// **字段缺失 / JSON 损坏 / 类型不对都退化成「不带任何头」，不会失败** ——
/// 与 `nativeTranslate` 的 `Options::parse` 同一口径。
#[derive(Debug, Default, Clone, PartialEq, Eq, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct MetaOptions {
    /// `If-None-Match`（上一次响应的 `etag`）。
    #[serde(default)]
    pub if_none_match: Option<String>,
    /// `If-Modified-Since`（上一次响应的 `last-modified`）。
    #[serde(default)]
    pub if_modified_since: Option<String>,
    /// 自定义 `Accept`；缺省 `application/json`。
    #[serde(default)]
    pub accept: Option<String>,
}

impl MetaOptions {
    /// 解析并归一：空白值当缺失。
    pub fn parse(raw: &str) -> Self {
        serde_json::from_str::<Self>(raw)
            .unwrap_or_default()
            .normalized()
    }

    fn normalized(self) -> Self {
        fn clean(v: Option<String>) -> Option<String> {
            v.map(|s| s.trim().to_string()).filter(|s| !s.is_empty())
        }
        Self {
            if_none_match: clean(self.if_none_match),
            if_modified_since: clean(self.if_modified_since),
            accept: clean(self.accept),
        }
    }
}

/// 响应信封（2xx / 304 / 4xx / 5xx 都走这里）。
///
/// - 2xx 与 304：`code` / `message` 为 `null` —— **304 是正常结局，不是错误**；
/// - 4xx / 5xx：`code = "HTTP_<status>"`，`message` 与 `CoreError::http` 的文案逐字一致
///   （日志锚点不漂），`body` 是截断后的错误原文。
pub fn response_envelope(meta: &HttpMeta) -> String {
    if meta.is_success() || meta.not_modified() {
        envelope(
            Some(meta.status),
            meta.body.as_deref(),
            &meta.headers,
            None,
            None,
        )
    } else {
        let body = meta.body.as_deref().unwrap_or_default();
        let err = crate::error::CoreError::http(meta.status, body);
        envelope(
            Some(meta.status),
            meta.body.as_deref(),
            &meta.headers,
            err.code(),
            Some(&err.to_string().replace('\n', " ")),
        )
    }
}

/// 失败信封（没发出去 / 没回来）：`status` 为 `null`。
pub fn failure_envelope(code: Option<&str>, message: &str) -> String {
    envelope(None, None, &[], code, Some(&message.replace('\n', " ")))
}

/// 信封的固定形状（字段语义见 `docs/specs/github-api-ports.md` §2.1）。
fn envelope(
    status: Option<u16>,
    body: Option<&str>,
    headers: &[(String, String)],
    code: Option<&str>,
    message: Option<&str>,
) -> String {
    let map: serde_json::Map<String, serde_json::Value> = headers
        .iter()
        .map(|(k, v)| (k.clone(), serde_json::Value::String(v.clone())))
        .collect();
    serde_json::json!({
        "status": status,
        "body": body,
        "headers": map,
        "code": code,
        "message": message,
    })
    .to_string()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn meta(status: u16, body: Option<&str>, headers: &[(&str, &str)]) -> HttpMeta {
        HttpMeta {
            status,
            body: body.map(str::to_string),
            headers: headers
                .iter()
                .map(|(k, v)| (k.to_string(), v.to_string()))
                .collect(),
        }
    }

    fn parse(raw: &str) -> serde_json::Value {
        serde_json::from_str(raw).expect("信封必须是合法 JSON")
    }

    /// 2xx：body 原样、头小写、`code` / `message` 为 null。
    #[test]
    fn 成功信封带响应头且没有错误码() {
        let m = meta(
            200,
            Some("[{\"id\":\"1\"}]"),
            &[("etag", "W/\"abc\""), ("x-ratelimit-remaining", "4999")],
        );
        let v = parse(&response_envelope(&m));
        assert_eq!(v["status"], 200);
        assert_eq!(v["body"], "[{\"id\":\"1\"}]");
        assert_eq!(v["headers"]["etag"], "W/\"abc\"");
        assert_eq!(v["headers"]["x-ratelimit-remaining"], "4999");
        assert!(v["code"].is_null());
        assert!(v["message"].is_null());
    }

    /// 304 是**正常结局**：`body` 为 null、无错误码（现在 `get_json` 会把它折成 `HTTP_304` 错误）。
    #[test]
    fn 未修改是正常结局而不是错误() {
        let m = meta(304, None, &[("etag", "W/\"abc\"")]);
        let v = parse(&response_envelope(&m));
        assert_eq!(v["status"], 304);
        assert!(v["body"].is_null());
        assert!(v["code"].is_null(), "304 不该带错误码：{}", v["code"]);
        assert!(m.not_modified());
        assert!(!m.is_success());
    }

    /// 4xx / 5xx：带稳定码 `HTTP_<status>` 与旧文案（与 `CoreError::http` 逐字一致）。
    #[test]
    fn 失败响应带稳定码与旧文案() {
        let m = meta(404, Some("{\"message\":\"Not Found\"}"), &[]);
        let v = parse(&response_envelope(&m));
        assert_eq!(v["status"], 404);
        assert_eq!(v["code"], "HTTP_404");
        assert_eq!(
            v["message"],
            "未知错误: HTTP 404: {\"message\":\"Not Found\"}"
        );
        assert_eq!(v["body"], "{\"message\":\"Not Found\"}");
    }

    /// 缺失的头**不出现**（不要空串）。
    #[test]
    fn 缺失的响应头不出现在信封里() {
        let m = meta(200, Some("{}"), &[("etag", "W/\"x\"")]);
        let v = parse(&response_envelope(&m));
        let headers = v["headers"].as_object().expect("headers 是对象");
        assert!(headers.contains_key("etag"));
        assert!(!headers.contains_key("retry-after"));
        assert!(!headers.contains_key("x-oauth-scopes"));
    }

    /// 没发出去 / 没回来：`status` 为 null，码取自 `CoreError::code()`。
    #[test]
    fn 传输层失败没有状态码() {
        let v = parse(&failure_envelope(
            Some("NETWORK"),
            "HTTP 请求失败: 连接超时",
        ));
        assert!(v["status"].is_null());
        assert!(v["body"].is_null());
        assert_eq!(v["code"], "NETWORK");
        assert_eq!(v["message"], "HTTP 请求失败: 连接超时");
    }

    /// 换行压成空格：它要进一行日志。
    #[test]
    fn 信封消息里的换行压成空格() {
        let v = parse(&failure_envelope(None, "第一行\n第二行"));
        assert_eq!(v["message"], "第一行 第二行");
        assert!(v["code"].is_null());
    }

    /// 头白名单：只透出那十个，且名统一小写。
    #[test]
    fn 只透出白名单里的头() {
        let mut map = reqwest::header::HeaderMap::new();
        map.insert("ETag", "W/\"abc\"".parse().unwrap());
        map.insert("X-RateLimit-Reset", "1700000000".parse().unwrap());
        map.insert("Set-Cookie", "a=b".parse().unwrap());
        map.insert("Authorization", "token secret".parse().unwrap());
        let got = collect_headers(&map);
        assert_eq!(
            got,
            vec![
                ("etag".to_string(), "W/\"abc\"".to_string()),
                ("x-ratelimit-reset".to_string(), "1700000000".to_string()),
            ]
        );
        assert!(!got
            .iter()
            .any(|(k, _)| k == "set-cookie" || k == "authorization"));
    }

    /// 截断按字符边界切（不能切出半个 UTF-8 字符）。
    #[test]
    fn 截断不切半个字符() {
        assert_eq!("abc", truncate_utf8("abc".to_string(), 8));
        assert_eq!("ab", truncate_utf8("abc".to_string(), 2));
        // 「中」是 3 字节：上限 4 字节时只能留 1 个字。
        assert_eq!("中", truncate_utf8("中文".to_string(), 4));
        assert_eq!("", truncate_utf8("中文".to_string(), 2));
    }

    /// options：正常解析；空白当缺失；损坏 / 类型不对整体退化成默认。
    #[test]
    fn options_解析与退化() {
        let ok = MetaOptions::parse(
            r#"{"ifNoneMatch":"W/\"a\"","ifModifiedSince":"Thu, 25 Oct 2012 15:16:27 GMT","accept":"application/vnd.github+json"}"#,
        );
        assert_eq!(ok.if_none_match.as_deref(), Some("W/\"a\""));
        assert_eq!(
            ok.if_modified_since.as_deref(),
            Some("Thu, 25 Oct 2012 15:16:27 GMT")
        );
        assert_eq!(ok.accept.as_deref(), Some("application/vnd.github+json"));

        let blank = MetaOptions::parse(r#"{"ifNoneMatch":"   ","accept":""}"#);
        assert_eq!(blank, MetaOptions::default());

        assert_eq!(MetaOptions::parse(""), MetaOptions::default());
        assert_eq!(MetaOptions::parse("not json"), MetaOptions::default());
        assert_eq!(
            MetaOptions::parse(r#"{"ifNoneMatch":123}"#),
            MetaOptions::default()
        );
        assert_eq!(MetaOptions::parse(r#"{}"#), MetaOptions::default());
    }

    /// 响应折叠：2xx 原样、304 无 body、4xx / 5xx 截断。
    #[test]
    fn 响应折叠按状态码分流() {
        let mut headers = reqwest::header::HeaderMap::new();
        headers.insert("etag", "W/\"abc\"".parse().unwrap());

        let ok = HttpMeta::from_response(reqwest::StatusCode::OK, &headers, "[]".to_string());
        assert_eq!(ok.body.as_deref(), Some("[]"));
        assert_eq!(ok.header("etag"), Some("W/\"abc\""));

        let nm =
            HttpMeta::from_response(reqwest::StatusCode::NOT_MODIFIED, &headers, String::new());
        assert_eq!(nm.status, 304);
        assert!(nm.body.is_none());
        assert!(nm.not_modified());

        let long = "x".repeat(ERROR_BODY_MAX_BYTES + 100);
        let err = HttpMeta::from_response(reqwest::StatusCode::FORBIDDEN, &headers, long);
        assert_eq!(err.status, 403);
        assert_eq!(
            err.body.as_deref().map(str::len),
            Some(ERROR_BODY_MAX_BYTES)
        );
    }

    /// 头按大小写不敏感取（Rust 侧与 Kotlin 侧同口径）。
    #[test]
    fn 取头不区分大小写() {
        let m = meta(200, Some("{}"), &[("x-poll-interval", "60")]);
        assert_eq!(m.header("X-Poll-Interval"), Some("60"));
        assert_eq!(m.header("x-poll-interval"), Some("60"));
        assert_eq!(m.header("retry-after"), None);
    }
}
