//! 认证模块：OAuth Device Flow、token 管理、2FA 验证

pub mod oauth;
pub mod token;
pub mod twofactor;

pub use oauth::OAuthClient;
pub use token::TokenStore;
pub use twofactor::TwoFactorVerifier;

use crate::error::Result;
use crate::models::{DeviceCode, OAuthConfig, Session, Token};

/// 认证门面：对外暴露统一的认证流程入口
pub struct AuthManager {
    pub oauth: OAuthClient,
    pub tokens: TokenStore,
    pub twofactor: TwoFactorVerifier,
}

impl AuthManager {
    /// 用默认配置构造（github.com 宿主）
    pub fn github(config: OAuthConfig) -> Self {
        Self {
            oauth: OAuthClient::new(config),
            tokens: TokenStore::default(),
            twofactor: TwoFactorVerifier,
        }
    }

    /// 申请设备码（Device Flow 第一步）
    pub async fn request_device_code(&self) -> Result<DeviceCode> {
        self.oauth.request_device_code().await
    }

    /// 轮询设备授权结果，成功后返回会话
    pub async fn poll_device_token(&self, device_code: &str) -> Result<Session> {
        self.oauth.poll_device_token(device_code).await
    }

    /// 用 refresh token 续期
    pub async fn refresh_token(&self, refresh_token: &str) -> Result<Token> {
        self.oauth.refresh_token(refresh_token).await
    }
}
