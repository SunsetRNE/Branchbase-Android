//! 底层 HTTP 客户端（封装 reqwest，统一注入 token 与请求头）

use crate::error::{CoreError, Result};
use std::path::Path;
use std::sync::RwLock;
use std::time::Duration;

/// 单个附件的上限。
///
/// GitHub 自己的上限是 2GiB，但本实现是把文件读进内存再发（原因见 [ApiClient::post_binary]），
/// 移动端一次分配 2GB 必被 OOM 杀掉。超过这个值宁可明确报错，让用户去网页端传。
const MAX_UPLOAD_BYTES: u64 = 256 * 1024 * 1024;

/// 上传专用的 HTTP 客户端。
///
/// **为什么不复用 [shared_http]**：那个客户端带 15s **总**超时（对 JSON 请求是必要的兜底），
/// 而一个几十 MB 的 APK 上传经常要跑十几秒到几分钟 —— 用同一个客户端会把正常上传掐断在
/// 15 秒处，且报错长得像网络故障。这里只保留连接超时。
fn upload_http() -> reqwest::Client {
    get_or_build(&UPLOAD_HTTP, || {
        reqwest::Client::builder()
            .connect_timeout(Duration::from_secs(20))
            .tcp_nodelay(true)
            // 只跟 https；重定向到非同源时 reqwest 会移除 Authorization/Cookie（见 redirect.rs），
            // 这里再挡住明文降级。上限 5 跳，避免环。
            .redirect(reqwest::redirect::Policy::custom(|attempt| {
                if attempt.url().scheme() != "https" || attempt.previous().len() >= 5 {
                    attempt.stop()
                } else {
                    attempt.follow()
                }
            }))
            .build()
            .expect("构建上传客户端失败")
    })
}

/// 进程内共享的 HTTP 客户端。
///
/// **为什么必须共享**：每个 JNI 调用各自 `reqwest::Client::builder().build()` 会拿到
/// 全新的连接池与 TLS 会话 —— 实测一次冷连接比复用连接多约 **390ms**
/// （DNS 48ms + TCP 159ms + TLS 296ms，本机到 api.github.com）。仓库页一次要发 4 个请求，
/// 串行 + 每次重建连接 ≈ 3.4s，共享连接池后握手只付一次。
///
/// 同时启用 HTTP/2（Cargo 的 `http2` feature）—— 多个并行请求可复用一个连接多路复用。
///
/// **为什么是可丢弃的**（不是 `OnceLock<Client>`）：池里的连接是在**建池那一刻的网络**上
/// 握手完成的。手机切换网络（最典型的是「App 先开着、之后才接入 VPN」）后，这些连接既不可用
/// 也不会自己消失 —— 后续请求继续复用它们只会一路超时，「换了网络还是打不开远端」的
/// 一半成因就在这里。所以池子放在 [RwLock] 里，网络跃迁时由 [reset_http_client] 整个丢掉，
/// 下一次请求重新建连（见 Kotlin 侧 `NetworkWatch`）。
///
/// 返回值是 `Client` 而非引用：`reqwest::Client` 内部是 `Arc`，clone 只加引用计数、不复制连接池。
/// 在途请求各自持有引用，重置不会把它们掐断 —— 丢掉的只是「以后新建请求要用的那一份」。
pub(crate) fn shared_http() -> reqwest::Client {
    get_or_build(&SHARED_HTTP, build_shared_http)
}

/// 丢弃进程内共享的 HTTP 客户端（含上传专用那一份）：连接池与 TLS 会话随之释放，
/// 下一次取用时重建。
///
/// 只在网络路径发生变化时调用（VPN 接入 / 断开、换网）。调用本身不做 IO，
/// 在途请求各自持有引用计数、不受影响。
pub fn reset_http_client() {
    *lock_mut(&SHARED_HTTP) = None;
    *lock_mut(&UPLOAD_HTTP) = None;
    *lock_mut(&WEB_FORM_HTTP) = None;
    // 登录轮询用的那一份同样绑在「建池那一刻的网络」上：换网后继续复用旧连接只会一路超时，
    // 而轮询一次失败就可能把一轮设备流判死（2.1.5 / 552 起它也是共享的）。
    *lock_mut(&OAUTH_HTTP) = None;
}

/// 网页写请求（`api/web.rs` 的 `post_form`）专用客户端：**不跟随重定向**。
///
/// 为什么必须单独一个：[shared_http] 会自动跟随 https 重定向（最多 5 跳），
/// 于是 `web.rs` 里那句 `status.is_redirection()` 从引入起就是**死分支** ——
/// 会话过期时 GitHub 把内部 POST 302 到 `/login`，客户端跟过去拿到 200 登录页，
/// `post_form` 把登录页当成功返回，调用方再对一段 HTML 做 JSON 解析。
/// `Policy::none()` 让 3xx 留在响应里，那条分支才第一次活得起来。
///
/// 语义上这也更对：`POST` 被 302 成 `GET /login` 不该算「写成功」。
/// 入口只有一个（仓库自定义通知），连接池仍走同一套槽位、换网时一起丢掉。
pub(crate) fn web_form_http() -> reqwest::Client {
    get_or_build(&WEB_FORM_HTTP, build_web_form_http)
}

fn build_web_form_http() -> reqwest::Client {
    reqwest::Client::builder()
        // 与 shared_http 同口径的超时，避免登录页 302 挂住
        .timeout(Duration::from_secs(15))
        .tcp_nodelay(true)
        // 关键：不跟跳转。3xx 原样交回 web.rs，由它判「会话已失效」。
        .redirect(reqwest::redirect::Policy::none())
        .build()
        .expect("构建网页写请求客户端失败")
}

/// OAuth 专用客户端（Device Flow 的三个端点共用一个连接池）：10s 连接 / 20s 整体超时。
///
/// **为什么单独一份而不是并进 [shared_http]**：GitHub API 的大部分请求可以慢慢等（15s 总超时兜底），
/// 而登录是用户盯着按钮的那一刻 —— 超时策略必须更短、可预期。
///
/// **为什么必须共享实例**（2.1.5 / 552）：原来每个请求都 `Client::builder().build()` 一次，
/// 轮询每 5 秒一轮、每轮都是全新的 DNS + TCP + TLS 冷连接 —— 授权时 App 在后台，
/// 冷连接正是最容易失败的那一环（实测一次冷连接比复用多约 390ms，见 [shared_http]）。
/// 改成进程级单例后只有第一次付握手成本。
///
/// 与 [shared_http] 一样是**可丢弃的**：网络跃迁时由 [reset_http_client] 一起丢掉。
pub(crate) fn oauth_http() -> reqwest::Client {
    get_or_build(&OAUTH_HTTP, build_oauth_http)
}

fn build_oauth_http() -> reqwest::Client {
    #[cfg(test)]
    {
        OAUTH_BUILDS.fetch_add(1, std::sync::atomic::Ordering::SeqCst);
    }
    reqwest::Client::builder()
        .connect_timeout(Duration::from_secs(10))
        .timeout(Duration::from_secs(20))
        .build()
        .expect("构建 OAuth 客户端失败")
}

fn build_shared_http() -> reqwest::Client {
    #[cfg(test)]
    {
        BUILDS.fetch_add(1, std::sync::atomic::Ordering::SeqCst);
    }
    reqwest::Client::builder()
        // 超时兜底：避免请求永久挂起（README/列表加载卡死根因）
        .timeout(Duration::from_secs(15))
        // 连接池：并行加载最多同时用到 4~6 个连接，留出余量
        .pool_max_idle_per_host(8)
        // 空闲连接保留 90s：列表→详情→切 tab 的连续操作都能命中同一连接
        .pool_idle_timeout(Duration::from_secs(90))
        .tcp_nodelay(true)
        .tcp_keepalive(Duration::from_secs(60))
        // 鉴权头只在受控 host 上发；跨域 302（GitHub 附件 → 对象存储）由 reqwest 自动剥掉
        // Authorization/Cookie，这里额外禁掉明文降级与过长跳转链。
        .redirect(reqwest::redirect::Policy::custom(|attempt| {
            if attempt.url().scheme() != "https" || attempt.previous().len() >= 5 {
                attempt.stop()
            } else {
                attempt.follow()
            }
        }))
        .build()
        .expect("构建 reqwest 客户端失败")
}

/// 客户端存放槽。`RwLock<Option<..>>` 而不是 `OnceLock`：值必须能被换掉（见 [shared_http]）。
type ClientSlot = RwLock<Option<reqwest::Client>>;

static SHARED_HTTP: ClientSlot = RwLock::new(None);
static UPLOAD_HTTP: ClientSlot = RwLock::new(None);

/// 网页写请求专用客户端槽（不跟重定向，见 [web_form_http]）。
static WEB_FORM_HTTP: ClientSlot = RwLock::new(None);

/// OAuth 专用客户端槽（独立超时口径，见 [oauth_http]）。
static OAUTH_HTTP: ClientSlot = RwLock::new(None);

/// 取槽里的客户端（没有则返回 None）。
fn current(slot: &'static ClientSlot) -> Option<reqwest::Client> {
    slot.read().unwrap_or_else(|e| e.into_inner()).as_ref().cloned()
}

/// 双重检查地取用：并发首次取用时 [build] 只跑一次。
fn get_or_build(slot: &'static ClientSlot, build: fn() -> reqwest::Client) -> reqwest::Client {
    if let Some(client) = current(slot) {
        return client;
    }
    let mut guard = lock_mut(slot);
    if let Some(client) = guard.as_ref() {
        return client.clone();
    }
    let built = build();
    *guard = Some(built.clone());
    built
}

fn lock_mut(slot: &'static ClientSlot) -> std::sync::RwLockWriteGuard<'static, Option<reqwest::Client>> {
    // 毒化（持锁线程 panic）时照常取用：这里没有会被写坏的不变量，
    // 宁可继续用也不能让一次 panic 永久废掉整个客户端的重建能力。
    slot.write().unwrap_or_else(|e| e.into_inner())
}

/// 客户端被真实构建的次数。只给单测用：证明 [reset_http_client] 之后确实重建了。
#[cfg(test)]
static BUILDS: std::sync::atomic::AtomicU64 = std::sync::atomic::AtomicU64::new(0);

#[cfg(test)]
static OAUTH_BUILDS: std::sync::atomic::AtomicU64 = std::sync::atomic::AtomicU64::new(0);

#[cfg(test)]
fn build_count() -> u64 {
    BUILDS.load(std::sync::atomic::Ordering::SeqCst)
}

#[cfg(test)]
fn oauth_build_count() -> u64 {
    OAUTH_BUILDS.load(std::sync::atomic::Ordering::SeqCst)
}

/// API 客户端：持有 base host 与 access token（HTTP 连接由 [shared_http] 复用）
#[derive(Debug, Clone)]
pub struct ApiClient {
    pub host: String,
    pub token: String,
    http: reqwest::Client,
}

impl ApiClient {
    pub fn new(host: impl Into<String>, token: impl Into<String>) -> Self {
        Self {
            host: host.into(),
            token: token.into(),
            // reqwest::Client 内部是 Arc，clone 只增加引用计数，不会新建连接池
            http: shared_http(),
        }
    }

    /// 构造 API 基础 URL（数据请求走 api.github.com，OAuth 端点才走 github.com）
    pub fn base_url(&self) -> String {
        if self.host == "github.com" {
            "https://api.github.com/".to_string()
        } else {
            format!("https://{}/api/v3/", self.host)
        }
    }

    /// 带鉴权的 GET 请求，返回 JSON 字符串
    pub async fn get_json(&self, path: &str) -> Result<String> {
        let url = format!("{}{}", self.base_url(), path.trim_start_matches('/'));
        let resp = self
            .http
            .get(&url)
            .header("Authorization", format!("token {}", self.token))
            .header("Accept", "application/json")
            .header("User-Agent", "Branchbase/0.1")
            .send()
            .await?;
        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            return Err(CoreError::http(status.as_u16(), &text));
        }
        Ok(text)
    }

    /// 带鉴权的 GET 请求（自定义 Accept），返回 JSON 字符串
    pub async fn get_json_with_accept(&self, path: &str, accept: &str) -> Result<String> {
        let url = format!("{}{}", self.base_url(), path.trim_start_matches('/'));
        let resp = self
            .http
            .get(&url)
            .header("Authorization", format!("token {}", self.token))
            .header("Accept", accept)
            .header("User-Agent", "Branchbase/0.1")
            .send()
            .await?;
        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            return Err(CoreError::http(status.as_u16(), &text));
        }
        Ok(text)
    }

    /// 带**响应头元数据**与条件请求的 GET（`docs/specs/github-api-ports.md` §2.1）。
    ///
    /// 与 [get_json](Self::get_json) 的差别（老函数一个字节都不改）：
    /// - 4xx / 5xx / **304** 都算 `Ok`（带状态码与响应头），只有传输层失败才是 `Err`；
    /// - 可带 `If-None-Match` / `If-Modified-Since`：命中 304 时零 body。
    pub async fn get_with_meta(
        &self,
        path: &str,
        if_none_match: Option<&str>,
        if_modified_since: Option<&str>,
        accept: Option<&str>,
    ) -> Result<crate::api::meta::HttpMeta> {
        let url = format!("{}{}", self.base_url(), path.trim_start_matches('/'));
        let mut req = self
            .http
            .get(&url)
            .header("Authorization", format!("token {}", self.token))
            .header("Accept", accept.unwrap_or("application/json"))
            .header("User-Agent", "Branchbase/0.1");
        if let Some(v) = if_none_match {
            req = req.header("If-None-Match", v);
        }
        if let Some(v) = if_modified_since {
            req = req.header("If-Modified-Since", v);
        }
        let resp = req.send().await?;
        let status = resp.status();
        // 必须先读头再消费 body：`text()` 会吃掉整个响应，之后就拿不到头了（同 [oauth_scopes]）
        let headers = resp.headers().clone();
        let text = resp.text().await?;
        Ok(crate::api::meta::HttpMeta::from_response(
            status, &headers, text,
        ))
    }

    /// 带鉴权的 POST 请求，返回 JSON 字符串
    pub async fn post_json(&self, path: &str, body: &str) -> Result<String> {
        let url = format!("{}{}", self.base_url(), path.trim_start_matches('/'));
        let resp = self
            .http
            .post(&url)
            .header("Authorization", format!("token {}", self.token))
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("User-Agent", "Branchbase/0.1")
            .body(body.to_string())
            .send()
            .await?;
        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            return Err(CoreError::http(status.as_u16(), &text));
        }
        Ok(text)
    }

    /// 把本地文件作为请求体 POST 到一个**绝对 URL**，返回响应体。
    ///
    /// 与 [post_json] 的三点不同：
    /// 1. **不同源**：release 附件走 `uploads.github.com`，`base_url()` 拼不出来，所以收绝对 URL；
    /// 2. **请求体是二进制**，`Content-Type` 由调用方按扩展名给；
    /// 3. 走 [upload_http]（没有总超时），见那个函数的注释。
    ///
    /// ## 关于「一次性读进内存」
    ///
    /// 本仓库的 reqwest 只开了 `json / rustls-tls / http2`，流式 body（`Body::wrap_stream`）
    /// 挂在 `stream` feature 下，而该 feature 会连带 `wasm-streams`（离线环境取不到，交叉编译也不需要）。
    /// 所以这里在 `spawn_blocking` 里读成 `Vec<u8>` 再发，并用 [MAX_UPLOAD_BYTES] 兜住上限。
    /// 要升级成真正的流式：给 reqwest 开 `stream`，把 body 换成
    /// `Body::wrap_stream(tokio_util::io::ReaderStream::new(tokio::fs::File::open(path).await?))`。
    pub async fn post_binary(&self, url: &str, file: &Path, content_type: &str) -> Result<String> {
        let path = file.to_path_buf();
        // 文件 IO 是阻塞的：放到阻塞线程池，别把 runtime 的工作线程占住
        let bytes = tokio::task::spawn_blocking(move || -> Result<Vec<u8>> {
            let len = std::fs::metadata(&path)
                .map_err(|e| CoreError::Other(format!("读取附件失败: {e}")))?
                .len();
            if len == 0 {
                return Err(CoreError::Other("附件是空文件".to_string()));
            }
            if len > MAX_UPLOAD_BYTES {
                return Err(CoreError::Other(format!(
                    "附件超过 {} MB 上限，请改用网页端上传",
                    MAX_UPLOAD_BYTES / 1024 / 1024
                )));
            }
            std::fs::read(&path).map_err(|e| CoreError::Other(format!("读取附件失败: {e}")))
        })
        .await
        .map_err(|e| CoreError::Other(format!("上传任务异常: {e}")))??;

        let len = bytes.len();
        let resp = upload_http()
            .post(url)
            .header("Authorization", format!("token {}", self.token))
            .header("Accept", "application/vnd.github+json")
            .header("Content-Type", content_type)
            .header("Content-Length", len.to_string())
            .header("User-Agent", "Branchbase/0.1")
            .body(bytes)
            .send()
            .await?;
        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            return Err(CoreError::http(status.as_u16(), &text));
        }
        Ok(text)
    }

    /// 带鉴权的 POST（`Authorization: bearer`，用于 GraphQL v4 端点）
    ///
    /// 与 [post_json] 只差鉴权前缀：REST 用 `token`，GraphQL 文档要求 `bearer`。
    pub async fn post_bearer_json(&self, path: &str, body: &str) -> Result<String> {
        let url = format!("{}{}", self.base_url(), path.trim_start_matches('/'));
        let resp = self
            .http
            .post(&url)
            .header("Authorization", format!("bearer {}", self.token))
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("User-Agent", "Branchbase/0.1")
            .body(body.to_string())
            .send()
            .await?;
        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            return Err(CoreError::http(status.as_u16(), &text));
        }
        Ok(text)
    }

    /// 带鉴权的 PUT 请求，返回 JSON 字符串（用于更新/新建文件）
    pub async fn put_json(&self, path: &str, body: &str) -> Result<String> {
        let url = format!("{}{}", self.base_url(), path.trim_start_matches('/'));
        let resp = self
            .http
            .put(&url)
            .header("Authorization", format!("token {}", self.token))
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("User-Agent", "Branchbase/0.1")
            .body(body.to_string())
            .send()
            .await?;
        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            return Err(CoreError::http(status.as_u16(), &text));
        }
        Ok(text)
    }

    /// 带鉴权的 PATCH 请求，返回 JSON 字符串（用于标记通知已读等）
    pub async fn patch_json(&self, path: &str, body: &str) -> Result<String> {
        let url = format!("{}{}", self.base_url(), path.trim_start_matches('/'));
        let resp = self
            .http
            .patch(&url)
            .header("Authorization", format!("token {}", self.token))
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .header("User-Agent", "Branchbase/0.1")
            .body(body.to_string())
            .send()
            .await?;
        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            return Err(CoreError::http(status.as_u16(), &text));
        }
        Ok(text)
    }

    /// 带鉴权的 PUT 请求（无 body，用于标记全部通知已读等），返回 JSON 字符串
    pub async fn put_empty(&self, path: &str) -> Result<String> {
        let url = format!("{}{}", self.base_url(), path.trim_start_matches('/'));
        let resp = self
            .http
            .put(&url)
            .header("Authorization", format!("token {}", self.token))
            .header("Accept", "application/json")
            .header("User-Agent", "Branchbase/0.1")
            .send()
            .await?;
        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            return Err(CoreError::http(status.as_u16(), &text));
        }
        Ok(text)
    }

    /// 带鉴权的 PATCH 请求（无 body，用于标记单条通知已读等），返回 JSON 字符串
    pub async fn patch_empty(&self, path: &str) -> Result<String> {
        let url = format!("{}{}", self.base_url(), path.trim_start_matches('/'));
        let resp = self
            .http
            .patch(&url)
            .header("Authorization", format!("token {}", self.token))
            .header("Accept", "application/json")
            .header("User-Agent", "Branchbase/0.1")
            .send()
            .await?;
        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            return Err(CoreError::http(status.as_u16(), &text));
        }
        Ok(text)
    }

    /// 读取当前令牌**已被授予**的 scopes（响应头 `x-oauth-scopes`）。
    ///
    /// 为什么单独一个请求：它是**响应头**，而 `get_json` 只带 body 回来。
    /// 判定「私有仓库打不开是不是权限不够」只能靠它 —— 404 本身有歧义（不存在 / 无权限）。
    ///
    /// 返回：逗号分隔的 scopes 原文（已 normalize）。**空串** = 响应头缺失或为空
    /// （细粒度 PAT 不报这个头，OAuth / 经典 PAT 会报）。
    ///
    /// 这条路径**只能真机验证**：头是 GitHub 按令牌类型在服务端发的，本机单测既没有
    /// 真令牌、也没有能回这个头的服务端；单测只覆盖下面 [normalize_scopes] 的纯逻辑。
    /// GHE 上若网关或反向代理把该头滤掉，同样只会拿到空串（表现为「拿不到 scope」而非报错）。
    pub async fn oauth_scopes(&self) -> Result<String> {
        let url = format!("{}user", self.base_url());
        let resp = self
            .http
            .get(&url)
            .header("Authorization", format!("token {}", self.token))
            .header("Accept", "application/json")
            .header("User-Agent", "Branchbase/0.1")
            .send()
            .await?;
        // 必须先读头再消费 body：`text()` 会吃掉整个响应，之后就拿不到头了
        let raw = resp
            .headers()
            .get("x-oauth-scopes")
            .and_then(|v| v.to_str().ok())
            .unwrap_or_default()
            .to_string();
        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            return Err(CoreError::http(status.as_u16(), &text));
        }
        Ok(normalize_scopes(&raw))
    }

    /// 下载任意 URL 的文本内容（公开资源，不带鉴权，如 release 附件）
    /// 带鉴权的 DELETE 请求（删除分支/仓库等），返回 JSON 字符串或空串
    pub async fn delete_json(&self, path: &str) -> Result<String> {
        let url = format!("{}{}", self.base_url(), path.trim_start_matches('/'));
        let resp = self
            .http
            .delete(&url)
            .header("Authorization", format!("token {}", self.token))
            .header("Accept", "application/json")
            .header("User-Agent", "Branchbase/0.1")
            .send()
            .await?;
        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            return Err(CoreError::http(status.as_u16(), &text));
        }
        Ok(text)
    }

    pub async fn get_raw_text(&self, url: &str) -> Result<String> {
        let resp = self
            .http
            .get(url)
            .header("User-Agent", "Branchbase/0.1")
            .send()
            .await?;
        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            return Err(CoreError::http(status.as_u16(), &text));
        }
        Ok(text)
    }
}

/// 归一 `x-oauth-scopes` 的值：去空白、丢掉空项、用 `,` 连接（缺头时传空串 → 返回空串）。
///
/// GitHub 给的原文形如 `"repo, read:user"`（逗号 + 空格），也可能带前导/尾随空白，
/// 甚至出现连续逗号（空项）。这里统一成**无空格**的 `"repo,read:user"`：
/// 调用方按 `,` 切分即可，不必各自再 trim；空项一并丢掉，避免「空 scope」被当成一项有效权限。
///
/// 单独提成纯函数是为了能单测 —— [ApiClient::oauth_scopes] 那条路要真令牌才能验（见该方法注释）。
pub(crate) fn normalize_scopes(raw: &str) -> String {
    raw.split(',')
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .collect::<Vec<_>>()
        .join(",")
}

#[cfg(test)]
mod tests {
    use super::{build_count, normalize_scopes, oauth_build_count, oauth_http, reset_http_client, shared_http};
    use std::io::{Read, Write};
    use std::net::TcpListener;

    /// 起一个只回 `200 {}` 的回环服务，接受 [times] 次连接后退出。
    fn spawn_server(times: usize) -> (String, std::thread::JoinHandle<()>) {
        let listener = TcpListener::bind("127.0.0.1:0").expect("绑定回环端口失败");
        let addr = listener.local_addr().unwrap();
        let handle = std::thread::spawn(move || {
            for _ in 0..times {
                let Ok((mut stream, _)) = listener.accept() else { return };
                // GET 没有正文，读一次请求头就够（回环上一次 read 就能拿全）
                let mut buf = [0u8; 1024];
                let _ = stream.read(&mut buf);
                let body = "{}";
                let response = format!(
                    "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",
                    body.len(),
                    body
                );
                let _ = stream.write_all(response.as_bytes());
                let _ = stream.flush();
            }
        });
        (format!("http://{addr}"), handle)
    }

    /// 网络跃迁后调 [reset_http_client]，下一次必须**真的重建**客户端 ——
    /// 不重建就等于池子里还留着切换前那条网络上的连接，症状原样存在。
    #[test]
    fn 重置之后共享客户端会重建() {
        let _ = shared_http(); // 先确保已经建过一份
        let before = build_count();
        reset_http_client();
        let _ = shared_http();
        assert!(
            build_count() > before,
            "reset_http_client 之后应重新构建客户端（before={before}, after={}）",
            build_count()
        );
    }

    /// OAuth 客户端必须是**进程级单例**：反复取用不重建（否则又回到「每轮轮询一次冷连接」）。
    /// 丢掉旧路径上的连接要靠 [reset_http_client]，与共享客户端同一条纪律。
    #[test]
    fn oauth_客户端复用同一个实例_重置后才重建() {
        let _ = oauth_http();
        let before = oauth_build_count();
        let _ = oauth_http();
        let _ = oauth_http();
        assert_eq!(
            before,
            oauth_build_count(),
            "重复取用 OAuth 客户端不应重建（before={before}, after={}）",
            oauth_build_count()
        );

        reset_http_client();
        let _ = oauth_http();
        assert!(
            oauth_build_count() > before,
            "reset_http_client 之后应重新构建 OAuth 客户端（before={before}, after={}）",
            oauth_build_count()
        );
    }

    /// [normalize_scopes] 的归一规则：去空白、丢空项、用 `,` 连接。
    ///
    /// 缺头（空串）与「只有空白」都必须回空串 —— 那是「这次拿不到 scope 信息」的信号，
    /// 上层据此判 UNKNOWN；这里若返回别的东西（比如 `" "` 或 `","`），上层就会误判成
    /// 「令牌一个 scope 都没有」，把「不知道」说成「没权限」。
    #[test]
    fn scopes_归一化去掉空白与空项() {
        assert_eq!("repo,read:user", normalize_scopes(" repo , read:user "));
        assert_eq!("repo,gist", normalize_scopes("repo,,gist"));
        assert_eq!("", normalize_scopes(""));
        assert_eq!("", normalize_scopes("   "));
        assert_eq!("repo", normalize_scopes("repo"));
    }

    /// 重置不是「把客户端废掉」：重建出来的那一份仍要能正常发请求。
    /// 两次请求各自建连（服务端接两次），正好覆盖「丢池 → 重建 → 再发」这条路径。
    #[tokio::test]
    async fn 重置之后重建的客户端仍能发请求() {
        let (base, server) = spawn_server(2);
        let first = shared_http().get(&base).send().await.expect("第一次请求失败");
        assert!(first.status().is_success());

        reset_http_client();

        let second = shared_http().get(&base).send().await.expect("重建后请求失败");
        assert!(second.status().is_success());
        let _ = server.join();
    }
}
