//! 数据模型（对齐 GitHub REST API 响应结构，字段为 snake_case）

use serde::{Deserialize, Serialize};

/// 用户信息（对应 `GET /user`）
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct User {
    pub login: String,
    pub id: i64,
    pub avatar_url: String,
    pub name: Option<String>,
    pub email: Option<String>,
    pub bio: Option<String>,
    pub company: Option<String>,
    pub location: Option<String>,
    pub public_repos: i64,
    pub followers: i64,
    pub following: i64,
}

/// 仓库信息（对应 `GET /user/repos` 元素）
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Repository {
    pub id: i64,
    pub name: String,
    pub full_name: String,
    pub private: bool,
    pub description: Option<String>,
    pub html_url: String,
    pub language: Option<String>,
    pub stargazers_count: i64,
    pub forks_count: i64,
}

/// 分支信息（对应 `GET /repos/{owner}/{repo}/branches` 元素）
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Branch {
    pub name: String,
    #[serde(default)]
    pub protected: bool,
}

/// 软件包信息（对应 `GET /user/packages` 元素）
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Package {
    pub id: i64,
    pub name: String,
    pub package_type: String,
    #[serde(default)]
    pub visibility: Option<String>,
    #[serde(default)]
    pub version_count: Option<i64>,
}

/// 项目信息（对应 `GET /user/projects` 元素，Projects classic）
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Project {
    pub id: i64,
    pub name: String,
    #[serde(default)]
    pub body: Option<String>,
    pub number: i64,
    #[serde(default)]
    pub state: Option<String>,
    #[serde(default)]
    pub updated_at: Option<String>,
}

/// OAuth 令牌
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Token {
    pub access_token: String,
    pub token_type: String,
    pub scope: Option<String>,
    /// 刷新令牌（expiring tokens 时返回，用于续期）
    #[serde(default)]
    pub refresh_token: Option<String>,
    /// 过期时间（秒）
    #[serde(default)]
    pub expires_in: Option<i64>,
}

/// 登录会话（持久化到本地加密存储）
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Session {
    pub token: Token,
    /// 当前用户。**可能缺失**（2.1.5 / 552）：换令牌成功后拉 `/user` 失败时，令牌必须先留下 ——
    /// 设备码此刻已被 GitHub 消费，丢进错误里等于让用户重走一整轮。缺失时序列化出来是
    /// `"user": null`，Kotlin 的 `optJSONObject("user")` 正好读成「没有」，由 `persistAccount` 事后补全。
    pub user: Option<User>,
    /// 登录的主机（github.com 或 GHE 域名）
    pub host: String,
}

/// 2FA 验证请求
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct TwoFactorRequest {
    pub code: String,
    /// "app"（TOTP）或 "sms"
    pub factor_type: String,
}

/// OAuth 配置（Device Flow：只有公开信息，**没有 `client_secret`**）
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct OAuthConfig {
    pub client_id: String,
    /// github.com 或 GHE 域名
    pub host: String,
    pub scopes: Vec<String>,
}

/// Device Flow 的设备码响应（`POST /login/device/code`）
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DeviceCode {
    /// 内部设备码：轮询 token 时用，**不展示给用户、不进日志**
    pub device_code: String,
    /// 展示给用户的 8 位码（形如 `WDJB-MJHT`）
    pub user_code: String,
    /// 用户输入设备码的页面（`https://github.com/login/device`）
    pub verification_uri: String,
    /// 设备码有效期（秒）
    pub expires_in: i64,
    /// 两次轮询之间的最小间隔（秒）
    pub interval: i64,
}