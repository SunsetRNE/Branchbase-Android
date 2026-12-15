//! API 模块：GitHub API 客户端（REST + GraphQL 双通道）

pub mod client;
pub mod github;
pub mod graphql;
pub mod meta;
pub mod trending;
pub mod web;

pub use client::ApiClient;
pub use github::GitHubApi;
pub use graphql::GraphQLApi;
pub use meta::HttpMeta;
pub use web::WebSession;
