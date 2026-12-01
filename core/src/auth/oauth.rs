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

use crate::error::{CoreError, Result};
use crate::models::{DeviceCode, OAuthConfig, Session, Token, User};
use std::time::Duration;

/// 连接超时：OAuth 端点都是小报文，卡住时宁可让用户重试，也不要把协程挂在那里。
const CONNECT_TIMEOUT: Duration = Duration::from_secs(10);

/// 整体超时（含读响应）。轮询请求之间由调用方按 `interval` 间隔，不会叠在一起。
const REQUEST_TIMEOUT: Duration = Duration::from_secs(20);

/// Device Flow 轮询用的 `grant_type`（RFC 8628 / GitHub 文档逐字值）。
const DEVICE_GRANT: &str = "urn:ietf:params:oauth:grant-type:device_code";

/// OAuth 专用 HTTP 客户端：10s 连接 / 20s 整体超时。
///
/// 不复用 `api::client` 的全局客户端：GitHub API 的大部分请求可以慢慢等，而登录是用户
/// 盯着按钮的那一刻 —— 超时策略必须更短、可预期。
fn oauth_http() -> Result<reqwest::Client> {
    reqwest::Client::builder()
        .connect_timeout(CONNECT_TIMEOUT)
        .timeout(REQUEST_TIMEOUT)
        .build()
        .map_err(|e| CoreError::Other(format!("OAuth HTTP 客户端初始化失败: {e}")))
}

/// 把设备码 / token 端点的错误体归到稳定码（界面据此给结论，正文只进日志）。
///
/// 只认 GitHub 文档里列出的原因；其余归 `AUTH_GITHUB_ERROR`。`authorization_pending`
/// 与 `slow_down` 不是失败，是轮询协议的一部分 —— 但这里仍用 `CoreError` 表达，
/// 让 Kotlin 只有一条「看码决定下一步」的通道。
fn device_error_code(text: &str) -> &'static str {
    if text.contains("authorization_pending") {
        "AUTH_DEVICE_PENDING"
    } else if text.contains("slow_down") {
        "AUTH_DEVICE_SLOW_DOWN"
    } else if text.contains("expired_token") || text.contains("token_expired") {
        "AUTH_DEVICE_EXPIRED"
    } else if text.contains("access_denied") {
        "AUTH_DEVICE_DENIED"
    } else if text.contains("device_flow_disabled") {
        "AUTH_DEVICE_FLOW_DISABLED"
    } else if text.contains("incorrect_client_credentials") {
        "AUTH_CLIENT_CREDENTIALS"
    } else {
        "AUTH_GITHUB_ERROR"
    }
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
        let client = oauth_http()?;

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
            return Err(CoreError::coded(
                device_error_code(&text),
                format!("GitHub 设备码错误 ({status}): {text}"),
            ));
        }

        let code: DeviceCode = serde_json::from_str(&text)?;
        Ok(code)
    }

    /// 轮询一次设备授权结果（`POST /login/oauth/access_token`）。
    ///
    /// - 用户还没授权：`AUTH_DEVICE_PENDING`；
    /// - 轮询太快：`AUTH_DEVICE_SLOW_DOWN`（调用方把间隔 +5s）；
    /// - 成功：拉一次 `/user` 组装会话返回（与旧授权码流程的返回形状一致）。
    pub async fn poll_device_token(&self, device_code: &str) -> Result<Session> {
        let endpoint = format!("https://{}/login/oauth/access_token", self.config.host);
        let client = oauth_http()?;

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
            return Err(CoreError::coded(
                device_error_code(&text),
                format!("GitHub 设备授权错误 ({status}): {text}"),
            ));
        }

        let token: Token = serde_json::from_str(&text)?;
        let user = self.fetch_user(&token.access_token).await?;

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
        let client = oauth_http()?;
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
        let client = oauth_http()?;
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
    use super::device_error_code;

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
            (r#"{"error":"boom"}"#, "AUTH_GITHUB_ERROR"),
        ];
        for (body, code) in cases {
            assert_eq!(device_error_code(body), code, "body={body}");
        }
    }

    #[test]
    fn authorization_pending_is_not_classified_as_expired() {
        // 曾经把 pending 与 expired 混在一条正则里，结果第 2 秒就把用户踢回登录页
        assert_ne!(
            device_error_code("authorization_pending"),
            device_error_code("expired_token")
        );
    }
}
