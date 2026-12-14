//! GitHub OAuth **Device Flow**（RFC 8628）
//!
//! ## 为什么不是「授权码 + PKCE」
//!
//! GitHub 的 token 端点 `POST /login/oauth/access_token` 即使在 S256 PKCE 下**仍要求
//! `client_secret`**：官方文档 step 2 的参数表里 `client_secret` 一栏是 Required，而
//! `code_verifier` 只是「Strongly recommended」（2026-12-01 核对）。GitHub 也不区分
//! public / confidential client（2025-07-14 的 PKCE 公告原文：「GitHub does not distinguish
//! between public and confidential clients」）。
//!
//! 客户端里放 secret 等于公开 —— 于是 token 兑换只有两条路：服务端代理（本项目没有），
//! 或改用 **Device Flow**。Device Flow 只用公开的 `client_id`：
//!
//! ```text
//! POST /login/device/code        → device_code + user_code + verification_uri + expires_in + interval
//! 用户在浏览器输入 user_code 并授权
//! POST /login/oauth/access_token → 带 device_code 轮询，直到拿到 token
//! ```
//!
//! ## 状态放在哪
//!
//! 本模块**无状态**：设备码、轮询间隔、过期时间都交给调用方（Kotlin 的
//! `OAuthStateMachine`）持有。这样 JNI 不需要跨线程保存会话，重试 / 取消也由 UI 层决定。

use crate::api::client::oauth_http;
use crate::error::{CoreError, Result};
use crate::models::{DeviceCode, OAuthConfig, Session, Token, User};

/// Device Flow 轮询用的 `grant_type`（RFC 8628 / GitHub 文档逐字值）。
const DEVICE_GRANT: &str = "urn:ietf:params:oauth:grant-type:device_code";

/// 把设备码 / token 端点的错误体归到稳定码（界面据此给结论，正文只进日志）。
///
/// 只认 GitHub 文档里列出的原因；认不出时返回 `None`，交给 [device_failure] 按状态码再分一次。
/// `authorization_pending` 与 `slow_down` 不是失败，是轮询协议的一部分 —— 但这里仍用
/// `CoreError` 表达，让 Kotlin 只有一条「看码决定下一步」的通道。
fn device_error_code(text: &str) -> Option<&'static str> {
    if text.contains("authorization_pending") {
        Some("AUTH_DEVICE_PENDING")
    } else if text.contains("slow_down") {
        Some("AUTH_DEVICE_SLOW_DOWN")
    } else if text.contains("expired_token") || text.contains("token_expired") {
        Some("AUTH_DEVICE_EXPIRED")
    } else if text.contains("access_denied") {
        Some("AUTH_DEVICE_DENIED")
    } else if text.contains("device_flow_disabled") {
        Some("AUTH_DEVICE_FLOW_DISABLED")
    } else if text.contains("incorrect_client_credentials") {
        Some("AUTH_CLIENT_CREDENTIALS")
    } else {
        None
    }
}

/// 设备码 / token 端点失败时该给调用方什么错。
///
/// - 认得出设备流错误 → 稳定码（pending / slow_down 由调用方继续轮询）；
/// - **429 / 5xx** → `HTTP_<status>`（[CoreError::http]）：GitHub 或链路暂时不可用，
///   设备码还在有效期内，调用方可以原样重试。归到终态码会把一轮没坏的设备流直接判死
///   —— 2.1.5 / 552 之前就是这样，用户只能重走一遍；
/// - 其余 → `AUTH_GITHUB_ERROR`（终态）。
fn device_failure(status: reqwest::StatusCode, text: &str) -> CoreError {
    let message = format!("GitHub 设备授权错误 ({status}): {text}");
    if let Some(code) = device_error_code(text) {
        return CoreError::coded(code, message);
    }
    if status.as_u16() == 429 || status.is_server_error() {
        return CoreError::http(status.as_u16(), text);
    }
    CoreError::coded("AUTH_GITHUB_ERROR", message)
}

/// OAuth 客户端（无状态；配置只含公开的 client_id 与 host）。
#[derive(Debug, Clone)]
pub struct OAuthClient {
    config: OAuthConfig,
}

impl OAuthClient {
    pub fn new(config: OAuthConfig) -> Self {
        Self { config }
    }

    /// 申请设备码（`POST /login/device/code`）。
    ///
    /// 只发 `client_id` 与 `scope` —— 设备流没有 secret，也不使用回调地址。
    pub async fn request_device_code(&self) -> Result<DeviceCode> {
        let endpoint = format!("https://{}/login/device/code", self.config.host);
        let client = oauth_http();

        let scope = self.config.scopes.join(" ");
        let mut form: Vec<(&str, &str)> = vec![("client_id", self.config.client_id.as_str())];
        if !scope.is_empty() {
            form.push(("scope", scope.as_str()));
        }

        let resp = client
            .post(&endpoint)
            .header("Accept", "application/json")
            .header("User-Agent", "Branchbase/2.0")
            .form(&form)
            .send()
            .await?;

        let status = resp.status();
        let text = resp.text().await?;

        // 设备流没在 App 设置里启用时，GitHub 回 404 + 一段 HTML/JSON；归到可行动的码上。
        if status.as_u16() == 404 && !text.contains("\"error\"") {
            return Err(CoreError::coded(
                "AUTH_DEVICE_FLOW_DISABLED",
                format!("设备流未启用或端点不存在 ({status}): {text}"),
            ));
        }
        if !status.is_success() || text.contains("\"error\"") {
            return Err(device_failure(status, &text));
        }

        let code: DeviceCode = serde_json::from_str(&text)?;
        Ok(code)
    }

    /// 轮询一次设备授权结果（`POST /login/oauth/access_token`）。
    ///
    /// - 用户还没授权：`AUTH_DEVICE_PENDING`；
    /// - 轮询太快：`AUTH_DEVICE_SLOW_DOWN`（调用方把间隔 +5s）；
    /// - 成功：拉一次 `/user` 组装会话返回（与旧授权码流程的返回形状一致）。
    ///   **拉 `/user` 失败不会让这次成功作废** —— 会话照常返回，只是 `user` 缺失（见下）。
    pub async fn poll_device_token(&self, device_code: &str) -> Result<Session> {
        let endpoint = format!("https://{}/login/oauth/access_token", self.config.host);
        let client = oauth_http();

        let resp = client
            .post(&endpoint)
            .header("Accept", "application/json")
            .header("User-Agent", "Branchbase/2.0")
            .form(&[
                ("client_id", self.config.client_id.as_str()),
                ("device_code", device_code),
                ("grant_type", DEVICE_GRANT),
            ])
            .send()
            .await?;

        let status = resp.status();
        let text = resp.text().await?;

        if !status.is_success() || text.contains("\"error\"") {
            return Err(device_failure(status, &text));
        }

        let token: Token = serde_json::from_str(&text)?;

        // 拉 `/user` 失败**不能让刚到手的令牌作废**（2.1.5 / 552）：设备码此刻已被 GitHub 消费，
        // 把令牌丢进 `Err` 等于让用户重走一整轮（重新申请设备码、重新打开浏览器），而授权那一步
        // 他明明已经做完了。这里退化成 `user: None` 把令牌交回去，由 Kotlin 侧 `persistAccount`
        // 事后补全 —— 它本来就在补「老会话 / OAuth 直登时缺失」的 user。
        let user = self.fetch_user(&token.access_token).await.ok();

        Ok(Session {
            token,
            user,
            host: self.config.host.clone(),
        })
    }

    /// 拉取当前用户信息（`GET /user`）。
    async fn fetch_user(&self, access_token: &str) -> Result<User> {
        // API 数据请求走 api.github.com（OAuth 端点才走 github.com）
        let api_base = if self.config.host == "github.com" {
            "https://api.github.com".to_string()
        } else {
            format!("https://{}/api/v3", self.config.host)
        };
        let endpoint = format!("{api_base}/user");
        let client = oauth_http();
        let resp = client
            .get(&endpoint)
            .header("Authorization", format!("token {access_token}"))
            .header("Accept", "application/json")
            .header("User-Agent", "Branchbase/0.1")
            .send()
            .await?;

        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            // 401/403 = 令牌无效或没权限（去重新登录）；其余状态是服务端问题
            let code = if status.as_u16() == 401 || status.as_u16() == 403 {
                "AUTH_FAILED"
            } else {
                "AUTH_GITHUB_ERROR"
            };
            return Err(CoreError::coded(
                code,
                format!("获取用户失败 ({status}): {text}"),
            ));
        }

        let user: User = serde_json::from_str(&text)?;
        Ok(user)
    }

    /// 用 refresh token 刷新 access token（滚动续期，返回新 token 含新 refresh token）。
    ///
    /// **不带 `client_secret`**：Device Flow 签发的 refresh token 不要求它（GitHub 文档：
    /// 「Required unless the token was generated using the device flow」）。旧授权码流程
    /// 留下的 refresh token 会在升级后第一次续期时失败 —— 结论是「需要重新登录」，
    /// 而不是静默把旧令牌继续用下去。
    pub async fn refresh_token(&self, refresh_token: &str) -> Result<Token> {
        let endpoint = format!("https://{}/login/oauth/access_token", self.config.host);
        let client = oauth_http();
        let resp = client
            .post(&endpoint)
            .header("Accept", "application/json")
            .header("User-Agent", "Branchbase/2.0")
            .form(&[
                ("client_id", self.config.client_id.as_str()),
                ("grant_type", "refresh_token"),
                ("refresh_token", refresh_token),
            ])
            .send()
            .await?;

        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() || text.contains("\"error\"") {
            // 续期失败对用户只有一条出路：重新登录（refresh token 过期/被撤销都归这里）
            return Err(CoreError::coded(
                "AUTH_REFRESH_FAILED",
                format!("刷新失败 ({status}): {text}"),
            ));
        }

        let token: Token = serde_json::from_str(&text)?;
        Ok(token)
    }
}

#[cfg(test)]
mod tests {
    use super::{device_error_code, device_failure};
    use crate::models::{Session, Token};
    use reqwest::StatusCode;

    #[test]
    fn device_errors_are_mapped_to_stable_codes() {
        // GitHub 的四种轮询状态 + 两种配置错误；正文形态按官方示例
        let cases = [
            (r#"{"error":"authorization_pending"}"#, "AUTH_DEVICE_PENDING"),
            (r#"{"error":"slow_down","interval":10}"#, "AUTH_DEVICE_SLOW_DOWN"),
            (r#"{"error":"expired_token"}"#, "AUTH_DEVICE_EXPIRED"),
            (r#"{"error":"token_expired"}"#, "AUTH_DEVICE_EXPIRED"),
            (r#"{"error":"access_denied"}"#, "AUTH_DEVICE_DENIED"),
            (
                r#"{"error":"device_flow_disabled"}"#,
                "AUTH_DEVICE_FLOW_DISABLED",
            ),
            (
                r#"{"error":"incorrect_client_credentials"}"#,
                "AUTH_CLIENT_CREDENTIALS",
            ),
        ];
        for (body, code) in cases {
            assert_eq!(device_error_code(body), Some(code), "body={body}");
        }
        // 认不出的不硬塞一个设备流码：交给 device_failure 按状态码再分一次
        assert_eq!(device_error_code(r#"{"error":"boom"}"#), None);
    }

    #[test]
    fn authorization_pending_is_not_classified_as_expired() {
        // 曾经把 pending 与 expired 混在一条正则里，结果第 2 秒就把用户踢回登录页
        assert_ne!(
            device_error_code("authorization_pending"),
            device_error_code("expired_token")
        );
    }

    /// 429 / 5xx 是「GitHub 或链路暂时不可用」：必须带 `HTTP_<status>` 码（Kotlin 侧按可重试处理），
    /// 不能落进终态的 `AUTH_GITHUB_ERROR` —— 那会把一轮还没过期的设备流直接判死，用户只能重走一遍。
    #[test]
    fn 限流与服务端错误走可重试的_http_码() {
        for status in [
            StatusCode::TOO_MANY_REQUESTS,
            StatusCode::INTERNAL_SERVER_ERROR,
            StatusCode::BAD_GATEWAY,
            StatusCode::SERVICE_UNAVAILABLE,
        ] {
            let expected = format!("HTTP_{}", status.as_u16());
            let e = device_failure(status, "<html>upstream</html>");
            assert_eq!(Some(expected.as_str()), e.code(), "status={status}");
        }
        // 认得出的设备流错误优先，哪怕状态码是 5xx
        assert_eq!(
            Some("AUTH_DEVICE_SLOW_DOWN"),
            device_failure(StatusCode::SERVICE_UNAVAILABLE, r#"{"error":"slow_down"}"#).code()
        );
        // 其余 4xx 与「200 + 未知 error」仍是终态
        assert_eq!(
            Some("AUTH_GITHUB_ERROR"),
            device_failure(StatusCode::BAD_REQUEST, r#"{"error":"boom"}"#).code()
        );
        assert_eq!(
            Some("AUTH_GITHUB_ERROR"),
            device_failure(StatusCode::OK, r#"{"error":"boom"}"#).code()
        );
    }

    /// 换令牌成功后拉 `/user` 失败时，会话里 `user` 缺失但**令牌必须留下**（设备码已被消费）。
    /// 钉住序列化形状：Kotlin 的 `optJSONObject("user")` 读成 null，`token.access_token` 照常可取。
    #[test]
    fn 会话缺用户时令牌仍在_且能反序列化回来() {
        let session = Session {
            token: Token {
                access_token: "ghu_x".into(),
                token_type: "bearer".into(),
                scope: Some("repo".into()),
                refresh_token: None,
                expires_in: None,
            },
            user: None,
            host: "github.com".into(),
        };
        let json = serde_json::to_value(&session).expect("序列化失败");
        assert!(json["user"].is_null(), "user 应为 null：{json}");
        assert_eq!("ghu_x", json["token"]["access_token"]);
        assert_eq!("repo", json["token"]["scope"]);

        // 反序列化（TokenStore::from_json 的路径）：没有 user 键也要能读回来
        let back: Session = serde_json::from_value(serde_json::json!({
            "token": {"access_token": "ghu_x", "token_type": "bearer", "scope": "repo"},
            "host": "github.com"
        }))
        .expect("反序列化失败");
        assert!(back.user.is_none());
        assert_eq!("ghu_x", back.token.access_token);
    }
}
