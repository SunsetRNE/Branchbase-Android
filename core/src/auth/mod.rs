//! 认证模块：OAuth Device Flow、2FA 验证
//!
//! 会话与令牌的**存储、续期、校验**都在 Android 侧（`AccountStore` / `AccountRenewal` /
//! `AccountChecks`）：加密落盘要 AndroidKeyStore，而「什么时候该续期」要账号表与网络状态。
//! 本模块只保留与这两样无关的部分。

pub mod oauth;
pub mod twofactor;

pub use oauth::OAuthClient;
pub use twofactor::TwoFactorVerifier;
