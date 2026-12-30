# Git TLS / CA 初始化 · 根因与官方资料（Android `no-stdio`）

> **这份文档是什么**：`git TLS 证书初始化失败`（`RustBridge.gitInitSsl` 的 store 状态）的**根因与证据链**、
> 为什么旧的 `SSL_CERT_FILE` 写法「看起来成功」、影响面、修复记录与官方资料。
> 本节是唯一正文；`local-git-engine-design.md` §2 只留指针。
>
> **谁该读**：改 `core/src/git/mod.rs`（`init_ssl_certs` / `ca_certs` / `check_cert`）、
> `app/src/main/java/com/branchbase/core/{RustRuntime,RustBridge,GitSslInit}.kt`、CI `.so` 构建的人。
>
> **状态（2026-12-06）**：**已修（代码）· v2.0.2 正式包已真机复验（§10.5：TLS 三态如实、clone / push 通过）**；
> 剩余 B（中间证书管理 / `SSL_VERIFY_PEER`）与 §5.2 的 `Passthrough` 缺口未闭环。
> D（取证）+ A（三态）+ E（E36 显式回退）已落地（见 §11「修复记录」）；
> §5.2 的 `Passthrough` 安全缺口**未闭环**，单独立项（本单只复核了 GitHub 链、没有改放行语义）。
> Android 上的 store 失败仍是**预期行为**（不是 bug），host `cargo test` 复现不了。
>
> **2026-12-31 升级复核（libgit2 1.7.2 → 1.9.8）**：本文结论基于 1.7.2 的源码核对；升级后按 §2 的调用链复核过 ——
> §3 的 `no-stdio` 根因未变（`openssl-src` 版本没动）；§5.2 的 `Passthrough` 放行语义**未变**（1.9.8 同样是
> `SSL_VERIFY_NONE` + `Passthrough` 只在 `is_valid == false` 时拒绝），缺口仍未闭环；§6 B 所需的
> `GIT_OPT_ADD_SSL_X509_CERT` 1.9.8 已有。真机自签复现仍未做。

---

## 0. 一句话

Android 上 vendored OpenSSL 由 `openssl-src` 强制以 **`no-stdio`** 编译；
`SSL_CTX_load_verify_locations(文件, …)` 因此必然失败 → libgit2 的
`GIT_OPT_SET_SSL_CERT_LOCATIONS` 在 Android 上恒返回失败。**与路径、文件内容、权限、SELinux 都无关。**

---

## 1. 现象与旧账

启动日志（`RustRuntime.init`，2026-12-04 的 428 / 429 真机）：

```text
17:47:56.653 [SSL] git TLS 证书初始化失败
17:47:56.809 [SSL] 本次进程的 HTTPS clone/pull/push 可能失败（CA 目录 ca-v1）
```

对照（同一台设备、同一份数据）：

| 包 / `.so` | 结果 | 说明 |
|---|---|---|
| 427 本地 debug 包装的**过期 `.so`**（缺设备流符号，早于 403 的证书改动） | `git TLS 证书初始化完成` | 走旧写法：写 `SSL_CERT_FILE` 环境变量，**没有任何会失败的调用** |
| 403 之后的 CI `.so`（428 / 429 / 424 正式版） | `git TLS 证书初始化失败` | 走新写法：`git2::opts::set_ssl_cert_file` → `GIT_OPT_SET_SSL_CERT_LOCATIONS` |
| `com.branchbase.perf` 的旧 `.so` | 完成 | 同上，旧写法 |

旧账出处：

- `.local-plan/BACKLOG.md` 二十一节「真机冒烟发现的两个问题」#2：`git TLS 证书初始化失败` 是 408 就有的
  旧账，不是 R8 回归，留给后续单查。
- 2026-12-04 会话（`0341362d`）：427 旧 `.so` 成功 / 428、429 失败；当时结论是
  「`init_ssl_certs` 走 `GIT_OPT_SET_SSL_CERT_LOCATIONS` 这条新路径在 Android 上失败」，
  影响面记为「clone / pull / push 的 HTTPS 证书校验，OAuth 与 API 不受影响」。

**注意一个容易误判的点**：这行日志变红**不等于** HTTPS 操作一定失败。当前真正做链校验的是
Rust 侧的 `check_cert` 回调（用内存里的内置 bundle，见 §4）；失败的是「把 CA 装进 libgit2 的
OpenSSL store」这一步。

---

## 2. 版本与调用链（源码坐标）

版本锁（`core/Cargo.lock`，2026-12-06）：

| crate | 版本 |
|---|---|
| `git2` | 0.18.3 |
| `libgit2-sys` | 0.16.2+1.7.2（libgit2 **1.7.2**） |
| `openssl` / `openssl-sys` | 0.10.81 / 0.9.117 |
| `openssl-src` | 300.6.1+3.6.3（OpenSSL **3.6.3**） |
| `openssl-probe` | 0.1.6 |

构建特性（`core/Cargo.toml`）：`openssl = { version = "0.10", features = ["vendored"] }`、
`git2 = { version = "0.18", default-features = false, features = ["https", "vendored-libgit2", "vendored-openssl"] }`
→ Android 上的 OpenSSL 是 **源码内置构建**，不是系统库。

调用链（Kotlin → JNI → Rust → libgit2 → OpenSSL）：

```text
RustRuntime.init(app)                                  app/.../core/RustRuntime.kt
  └─ RustBridge.gitInitSsl(dir): GitSslInit            app/.../core/RustBridge.kt
       └─ nativeGitInitSsl(dir): String                core/src/bridge/jni.rs
            └─ git::init_ssl_certs(dir)                core/src/git/mod.rs
                 ├─ 写 {dir}/branchbase-cacert.pem（include_bytes! 内置 bundle，内容幂等）
                 │    └─ 写失败 → Err（真失败）
                 └─ git2::opts::set_ssl_cert_file(path)   git2 0.18.3 `src/opts.rs`
                      └─ git_libgit2_opts(GIT_OPT_SET_SSL_CERT_LOCATIONS, file, NULL)
                           └─ git_openssl__set_cert_location(file, NULL)   libgit2 1.7.2 `src/libgit2/streams/openssl.c`
                                └─ SSL_CTX_load_verify_locations(git__ssl_ctx, file, NULL)   OpenSSL 3.6.3
                      ├─ Ok  → CertStoreState::StoreApplied            → JNI 状态串 ""
                      └─ Err → CertStoreState::StoreUnavailable(原文)  → JNI 状态串 "callback-only:<原文>"
```

失败时：libgit2 `git_error_set(GIT_ERROR_SSL, "OpenSSL error: failed to load certificates: …")` → 返回 -1
→ `git2` 返回 `Err` → **旧代码只取了 `.is_ok()`，把错误文本丢掉了**（本单已修，见 §11 D）；
`init_ssl_certs` 当年因此返回 `CoreError::Other("加载内置 CA 证书失败")` → JNI 变成
`ERROR:加载内置 CA 证书失败` → Kotlin 只判 `startsWith("ERROR:")` → 记录「失败」。
现在同一处失败是 `StoreUnavailable(<libgit2 原文>)`，经 JNI 变成 `callback-only:<原文>`，
Kotlin 记 WARN 而不是 ERROR —— **store 装不上不等于 HTTPS 不可用**。

> 真正做链校验的是 §5.2 里的 `check_cert`：`ca_certs()` 用**内存**解析
> 内置 bundle（Mozilla **根** 121 张 + 中间证书 E36；E36 自 `b26d684`（2026-09-08）起已追加进
> `cacert.pem`，本单再把独立文件 `sectigo-e36.pem` 接成显式回退，见 §11.E），
> 不依赖文件 BIO，因此在 `no-stdio` 下照常工作。

---

## 3. 根因链（5 步）

1. `core/Cargo.toml` 用 `vendored-openssl` → OpenSSL 由 `openssl-src` 从源码构建。
2. `openssl-src 300.6.1+3.6.3` 的 `src/lib.rs`：

   ```rust
   // On Android it looks like not passing no-stdio may cause a build
   // failure (#13), but most other platforms need it for things like
   // loading system certificates so only disable it on Android.
   if target.contains("android") {
       configure.arg("no-stdio");
   }
   ```

   即 **Android 目标强制 `OPENSSL_NO_STDIO`**（其他平台通常不关，正是为了能读系统证书）。
3. `OPENSSL_NO_STDIO` 下，文件 BIO 是桩：`BIO_new_file()` 直接返回 `NULL`，
   `BIO_read_filename()` 走桩返回 `≤ 0`（OpenSSL `crypto/bio/bss_file.c` 的 `#else` 分支）。
4. OpenSSL 3.6.3 的 `X509_load_cert_file_ex()`（`crypto/x509/by_file.c`）读文件用的正是
   `BIO_new(BIO_s_file())` + `BIO_read_filename()` → 一张证书都读不到 → 返回 0。
5. `SSL_CTX_load_verify_locations()` 因此返回 0（官方 man：0 = 「某个位置处理失败」，见 §7 #3）
   → libgit2 `git_openssl__set_cert_location` 返回 -1 → `git2` `Err` → 我们记「失败」。

**推论**：这个问题**只在 Android 上出现**（host 构建没有 `no-stdio`，`cargo test` 跑不出来）；
换 CA 文件、换目录、改权限都不会好。

补充区分：libgit2 1.7.2 在这条路径上有**两个**失败点：

- `openssl_ensure_initialized()`（只在 `GIT_OPENSSL_DYNAMIC` 构建里才可能失败；我们的构建是静态链接，不走这里）；
- `SSL_CTX_load_verify_locations()`（**本问题就死在这里**）。

如果 `openssl_init()`（`git_libgit2_init` 的全局回调）本身失败，`git2` 的 `raw::init()` 会 **panic**
（`libgit2-sys` 的 `init()`），被 JNI 的 `catch_unwind` 兜成 `ERROR:INTERNAL_PANIC:…`，之后所有 git 调用都会失败。
现有现象是「只有这一行 SSL 日志、其它 git 路径没有异常」——与「全局初始化成功、只有装载 CA 失败」一致。

---

## 4. 为什么旧写法「看起来成功」

403 之前（旧 `.so`）的写法：写 `{dir}/branchbase-gitconfig` 的 `[http] sslCAInfo` +
设 `GIT_CONFIG_GLOBAL` 与 `SSL_CERT_FILE`。它**没有任何会返回失败的调用**，所以 `init_ssl_certs`
恒返回 `Ok`。

但那时候 CA 真的进了 OpenSSL 的信任库吗？**没有**：

- `SSL_CTX_set_default_verify_paths()` 的官方语义是「默认位置缺失仍算成功」
  （man：「A missing default location is still treated as a success」，见 §7 #3）；
- 而在 `no-stdio` 下，它同样读不了 `SSL_CERT_FILE` 指向的文件。

也就是说：旧日志的「完成」只表示「环境变量设上了、初始化没报错」，**不表示信任库已装载**。
真正让 HTTPS 通过的是 `check_cert` 回调：`ca_certs()` 用
`X509::stack_from_pem(include_bytes!("../certs/cacert.pem"))` 在**内存**里解析 bundle，
`check_cert` 自己做链验证（逐级找 issuer、验签名、验有效期）。这条路径**不依赖文件 BIO**，
所以在 `no-stdio` 下照常工作——这也解释了为什么「初始化失败」但用户侧没出现大面积 clone 失败。

---

## 5. 影响面 + 一个独立安全缺陷（重要）

### 5.1 影响面

- **功能**：`clone / pull / push` 的证书链校验实际由 `check_cert` 完成；`init_ssl_certs` 失败
  ≠ HTTPS 一定失败。但这行日志不可信，且**任何依赖 libgit2 内置 store 的路径都没有信任锚**
  （例如回调返回 `Passthrough` 的回退路径，见 5.2）。
- **可观测性**：旧 `RustBridge.gitInitSsl` 只返回 `Boolean`，调用方拿不到原因；Rust 侧又把
  libgit2 原文丢了，所以这条旧账多年来只能看到「失败」两个字。**本单已改为三态**
  （`StoreApplied` / `CallbackOnly(detail)` / `Failed`，见 §11 D/A），日志能带出 libgit2 原文。

### 5.2 已确认的安全缺口：`Passthrough` + `SSL_VERIFY_NONE` 会放行不可信证书

> **结论（2026-12-06，源码 + 真链离线核对）**：这是**已确认**的行为，不是「可能」。
> **本单未闭环**：保留了 `Passthrough`（不改放行语义），只做了「GitHub 链可验证」的复核/加固
> （§11 E）并把缺口如实记录；全量修复单独立项。

**真链事实**（2026-12-06 用真 GitHub 链离线核对）：leaf `github.com` → 中间
`Sectigo Public Server Authentication CA DV E36` → 根 `Sectigo Public Server Authentication Root E46`
（根在 bundle 里）。**关键更正**：`cacert.pem` 不是「122 张纯根」——它是 121 张 Mozilla 根
**加上**追加在末尾的 E36（`b26d684`「内置 bundle 补齐 GitHub 中间 CA（Sectigo E36）」，2026-09-08）。
所以**当前基线**上 `verify_cert_chain(github.com leaf)` 走 `leaf → E36 → E46 自签名根` 是**验得通的**
（`openssl verify` + 按本仓库算法逐步复算，均通过）。

真正的问题在「**bundle 里没有的链**」：`Passthrough` 在 libgit2 1.7.2 下**等于放行**（下面源码），
自签 / 企业 CA / 换了中间证书的站点即使链不可信也会连上；而 `sectigo-e36.pem` 这份独立文件
此前**全仓无引用**（内容与 `cacert.pem` 末尾那张逐字节相同）。本单把它接成**显式回退**
（去重后当前不改变行为，但 Mozilla bundle 重新生成时不会静默丢掉中间证书），并加钉子测试。

libgit2 1.7.2 的 OpenSSL 后端：

- `openssl_init()` 里 `SSL_CTX_set_verify(git__ssl_ctx, SSL_VERIFY_NONE, NULL)` —— **不做自动链验证**；
- `verify_server_cert()`（`openssl_connect` 收尾）只查 `SSL_get_verify_result()`（`VERIFY_NONE` 下恒
  `X509_V_OK`）+ 主机名；
- `transports/httpclient.c` 的 `check_certificate()`：当回调返回 `GIT_PASSTHROUGH` 时，
  **只有 `is_valid == false` 才拒**；`is_valid == true` 直接 `error = 0`（放行）。

本仓库的 `check_cert`（`core/src/git/mod.rs`）只对「主机名匹配 + 链验证通过」返回
`CertificateOk`；`is_valid` 在「握手成功 + 主机名匹配」时就是 `true`。于是：**主机名匹配、但链
不在内置 bundle 里（例如自签、不在 bundle 内的企业 CA、换了中间证书的站点）的证书会被放行**。

这与 `local-git-engine-design.md` §2「验证失败不静默放行」的旧写法**不符**（那段假设是错的）。

**为什么本单不直接把失败改成 `Err`（重要）**：真链的中间证书一旦不在 bundle 里（GitHub 换中间
证书、其他站点的中间证书、企业 CA），一刀切拒绝会把对应的 HTTPS clone/pull/push 全部打断；
而「收紧」还要同时解决中间证书轮换 / 企业 CA / `SSL_VERIFY_PEER` 的配套设计，不能靠一次 `Err` 收尾。
（2026-12-06 曾短暂按「失败即拒绝」实现过，因这一点撤回。）

**行为变化（本单）**：`check_cert` 的放行/交还语义**没有改**；新增的是
「`ca_certs()` 显式引用 `sectigo-e36.pem`（去重）+ 钉住 GitHub 中间段的测试」。
**自签 / 不在内置 bundle 里的链仍然会被放行**——这是已知缺口，不是已修。

**全量修法方向（单独立项，不在本单）**：中间证书管理（bundle 与中间证书的来源、更新与验证）+
升级 libgit2 后用 `GIT_OPT_ADD_SSL_X509_CERT` + `SSL_VERIFY_PEER`，或换信任源；需要钉子测试 +
真机自签复现。详见 §6 B。

---

## 6. 修复候选（按推荐顺序）

> 2026-12-06 落地情况：**D ✅ · A ✅ · E ✅（配套，§11 E）· B ❌（长期未做）· C ❌（不推荐）**。
> A 的前置「先修 §5.2」调整为「先让 GitHub 真链验通（E）」，全量收紧另立单（见 §5.2 末）。

**A（推荐，最小改动）✅ 已落地**：承认「Android 上装不进 OpenSSL store」这件事。
`init_ssl_certs` 不再把 `set_ssl_cert_file` 的失败当失败：返回三态
`Ok(StoreApplied)` / `Ok(StoreUnavailable(detail))` / `Err`（仅证书文件写失败），
`detail` 保留 libgit2 原文；JNI 状态串 `""` / `callback-only:<原文>` / `ERROR:...`；启动日志如实。
**注意**：A 的前提是「回调自验」这条防线真的能覆盖常用站点。GitHub 链在**基线**上就能验通
（E36 已由 `b26d684` 并入 bundle）；E 只是把它变成显式回退，补的是「bundle 重新生成时别丢」。

**B（官方长期路线）❌ 未做**：升级 libgit2（`git2` 相应升级）到带 **`GIT_OPT_ADD_SSL_X509_CERT`** 的版本，
把 bundle 里的证书**逐张从内存**加入 store——不经过文件 BIO，因此不受 `no-stdio` 影响。
libgit2 官方文档已列出该选项（§7 #6）；**1.7.2 没有**这个选项（本仓库锁的版本枚举里没有它），**1.9.8 已有**（2026-12-31 升级后）。
代价：重建 `.so` + 回归 clone/pull/push + 检查 `git2` API 变化。全量修复 §5.2 还要配
`SSL_VERIFY_PEER` 与中间证书管理，需单独立项。

**C（不推荐）**：给 `openssl-src` 打补丁，去掉 Android 的 `no-stdio`（fork / `[patch.crates-io]`）。
`no-stdio` 正是为了绕开 issue #13 的构建失败（§7 #1/#2），等于把构建坑请回来。

**D（取证，必做）✅ 已落地**：
1. `init_ssl_certs` 在 `set_ssl_cert_file` 失败时捕获 `git2::Error::to_string()`（不再 `.is_ok()` 丢弃）；
2. JNI 签名不变（`(dir) -> String`），返回值改为状态串；Kotlin 侧 `GitSslInit` 三态解析，
   `RustRuntime` 把 libgit2 原文写进 WARN；
3. CI 重建 `.so` → 真机启动，预期日志：
   `CA 存储不可用，改用证书回调校验（OpenSSL error: failed to load certificates: …）`（待复验）。

**E（本单新增，配套）✅ 已落地**：把 `core/src/certs/sectigo-e36.pem`（Sectigo E36 **中间证书**）
接进 `ca_certs()`（与 bundle 一起在内存解析，按 subject+issuer 去重）。
**事实更正**：`cacert.pem` 在基线里**已经**包含 E36（`b26d684`，2026-09-08，追加在末尾），
所以 GitHub 链 `leaf → E36 → E46 根` 在基线上**本来就验得通**（本单用真链离线核对确认）；
`sectigo-e36.pem` 与 bundle 末尾那张逐字节相同，此前只是**未被代码引用**。
这次接入的作用是把它变成**显式回退**：Mozilla bundle 未来重新生成、忘掉追加的中间证书时，
`ca_certs()` 仍会补上 E36；单测钉住「E36 在列表里 + 能按 issuer 找到 E46 根 + `verify_cert_chain(E36)` 为真」。
**边界**：这只是一张当前 GitHub 链的中间证书；中间证书轮换 / 其他站点的中间证书仍会退回
`Passthrough`（§5.2 缺口），全量方案见 B。

---

## 7. 官方资料（检索结果，2026-12-06）

| # | 资料 | 与本文的关系 |
|---|---|---|
| 1 | openssl-src `src/lib.rs`（crate 300.6.1+3.6.3，Android 分支加 `no-stdio`）—— 本地：`~/.cargo/registry/.../openssl-src-300.6.1+3.6.3/src/lib.rs`；镜像：[Android toolchain/rustc vendored openssl-src](https://android.googlesource.com/toolchain/rustc/+/2ccedcd84dbe286b5a9f67f36b53f5c76d289644/vendor/openssl-src/src/lib.rs) | 根因第 2 步：`if target.contains("android") { configure.arg("no-stdio") }` |
| 2 | [openssl-src-rs issue #13](https://github.com/alexcrichton/openssl-src-rs/issues/13) | 为什么必须 `no-stdio`：不加会在 Android 上构建失败 |
| 3 | [OpenSSL man：`SSL_CTX_load_verify_locations`](https://docs.openssl.org/master/man3/SSL_CTX_load_verify_locations/) | 返回值 0 = 某个位置处理失败；`SSL_CTX_set_default_verify_paths`「默认位置缺失仍算成功」 |
| 4 | [OpenSSL man：`BIO_s_file`](https://docs.openssl.org/master/man3/BIO_s_file/) | 文件 BIO 走 stdio；`BIO_new_file` 出错返回 `NULL`；`BIO_read_filename` 出错返回 `≤0` |
| 5 | [OpenSSL users 邮件列表：UWP + `no-stdio` 下 `SSL_CTX_load_verify_locations` 不可用](https://mta.openssl.org/pipermail/openssl-users/2020-June/012509.html) | 同一机制的旁证（UWP 关掉 stdio 后同样只能走内存/BIO） |
| 6 | [libgit2 官方文档：`git_libgit2_opts`](https://libgit2.org/docs/reference/main/common/git_libgit2_opts.html) | `GIT_OPT_SET_SSL_CERT_LOCATIONS(file, path)` 的语义；新版另有 `GIT_OPT_ADD_SSL_X509_CERT`（内存加证，修复候选 B） |
| 7 | libgit2 1.7.2 源码：`src/libgit2/streams/openssl.c` 的 `openssl_init` / `git_openssl__set_cert_location` / `verify_server_cert` | `SSL_VERIFY_NONE`、`SSL_CTX_set_default_verify_paths`、`SSL_CTX_load_verify_locations` 三处关键行为 |
| 8 | libgit2 1.7.2 源码：`src/libgit2/transports/httpclient.c` 的 `check_certificate` | §5.2 的 `Passthrough` 放行语义 |
| 9 | [git2 crate docs：`opts::set_ssl_cert_file`](https://docs.rs/git2/latest/git2/opts/fn.set_ssl_cert_file.html) | 映射到 `GIT_OPT_SET_SSL_CERT_LOCATIONS`；`unsafe`、全局状态；unix + `https` 下 `init()` 还会先跑 `openssl_probe` 的 env 探测 |
| 10 | [openssl-probe 0.1.6](https://github.com/rustls/openssl-probe) | git2 `init()` 在 unix+https 会调它；Android 候选目录（`/etc/ssl` 等）通常不存在，探测不到也不影响本文结论 |
| 11 | [Android：Security configuration / 系统信任锚](https://developer.android.com/privacy-and-security/security-config) | Android 的 CA 走系统 store，路径不是 OpenSSL 的默认目录；所以「自备 bundle」是既定前提 |

> 版本相关：`openssl-src` 的 Android `no-stdio` 分支来自 issue #13（为绕开构建失败），本仓库锁定的版本里仍在；
> 结论对 `libgit2 1.7.2` + `OpenSSL 3.6.3` 成立。
> 升级任一依赖后按 §2 的调用链复核一次。

---

## 8. 复验步骤（代码已修，等 CI `.so`）

> 修复前取证已完成（§10）。以下是**修复后**的复验清单，顺序不能反：先看 D 的原文，再看日志语义。

1. CI 重建 `.so`（本机无 NDK，**不要**拿 host 构建的 `.so` 装机）→ 装 beta。
2. 真机启动，日志预期（`RustRuntime.init`）：
   - `[UI] [SSL] INFO git TLS 证书初始化完成（CA 存储不可用，改用证书回调校验）`；
   - `[本地] [SSL] WARN CA 存储不可用，改用证书回调校验（OpenSSL error: failed to load certificates: …）`
     —— 原文里应含 `SSL_CTX_load_verify_locations` / `BIO` 一类字样；
   - **不再出现**旧的两条「初始化失败 / 本次进程的 HTTPS clone/pull/push 可能失败」。
   只有证书文件写不进（`ERROR:...`）才应出现 `ERROR`。
3. **host `cargo test` 不能复现 `no-stdio`**：host 上 `set_ssl_cert_file` 大概率成功（`StoreApplied`），
   不要拿 host 绿当「真机已修」。
4. 回归：GitHub HTTPS clone / pull / push（应 `CertificateOk` 真验通）、代理、明文 HTTP；
   §5.2 的自签放行用例**仍是放行**（缺口未闭环，复验时别把它当回归）。
5. 若真机日志显示 `callback-only:` 前缀**没有被** Kotlin 正确识别（例如旧 `.so` + 新 Kotlin 的错配），
   先确认安装包里的 `.so` 与 Kotlin 同代（`tools/build/fetch-core.sh`）。

---

## 9. 已知边界

- 结论基于 `libgit2 1.7.2` + `OpenSSL 3.6.3` + `openssl-src 300.6.1+3.6.3`；升级后必须复核。
- `no-stdio` 是 `openssl-src` 的**构建设定**，不是本仓库能通过代码开关的；要改只能改构建（候选 C）。
- §5.2 的 `Passthrough` 放行是**已确认**的行为（源码 + 真链离线核对），**本单未闭环**；
  不要把「GitHub 链验通」当成「所有链都验通」。自签 / 不在 bundle 内的链仍会放行。
- `ca_certs()` 里的 E36 是**当前** GitHub 链的中间证书；GitHub 换中间证书后会退回 `Passthrough`
  （仍是放行，不会断连），但也就退回「没有真校验」。中间证书管理是 §5.2 / B 的一部分。
- 本文不重复 `local-git-engine-design.md` 的接口与错误码表；那里只留指向本文的指针。

---

## 10. 真机验证（2026-12-06，日志包 + 安装包 `.so`）

> 结论：**机制在真机二进制上闭合** —— 安装包里那个 OpenSSL 的文件 BIO 就是 `no-stdio` 桩。
> v2.0.2 正式包上已复验 TLS 三态与 clone / push（§10.5）。

### 10.1 日志包（`/data/data/com.branchbase.beta/cache/log-export/`）

| 包 | 构建 | 结论 |
|---|---|---|
| `branchbase-logs-20261205-212111.zip` | 2.0.1 / VC 452（`7a6f570`，B4c1） | 20:40–21:17 共 5 次启动，**每次都失败** |
| `branchbase-logs-20261206-153534.zip` | 2.0.1 / VC 464（本地构建，commit unknown） | 01:12 / 14:47 / 15:11 三次启动，**每次都失败** |
| `branchbase-logs-20261206-155021.zip` | 同上（最新） | 同上 + 15:37 的 README 闪退（见 10.4） |

失败行固定为两条（`RustRuntime.init`）：

```text
[UI] [SSL] INFO git TLS 证书初始化失败
[本地] [SSL] ERROR git TLS 证书初始化失败：本次进程的 HTTPS clone/pull/push 可能失败（CA 目录 ca-v1）
```

注意：VC 452 就已经失败 → **不是今天的构建引入的**，与「403 之后（`GIT_OPT_SET_SSL_CERT_LOCATIONS`）开始失败」的旧账一致。

### 10.2 CA 文件

设备上的 `…/cache/ca-v1/branchbase-cacert.pem`：**190,130 B**，
sha256 `3ce5d198fca35a1f233ea24f14432245a4fb313533382cc233bd927659aea8dd` —— 与仓库
`core/src/certs/cacert.pem` **逐字节一致**。

→ 排除了「文件没写进去 / 内容不对 / 路径不对」这类解释。

### 10.3 安装包里的 `.so`（决定性证据）

从 `pm path com.branchbase.beta` 的 `base.apk` 取出 `lib/arm64-v8a/libbranchbase_core.so`
（11,325,936 B，sha256 前 16 位 `fabfbee1e694df47`），检查结果：

| 检查 | 结果 | 含义 |
|---|---|---|
| `readelf -d` NEEDED | 只有 `libz / libdl / libm / libc` | `libcrypto` / `libssl` 是**静态链接**，没有动态 OpenSSL 可换 |
| 版本串 | `OpenSSL 3.6.3 9 Jun 2026` | 与 `openssl-src 300.6.1+3.6.3` 一致 |
| `BIO_s_file` 方法表 | 由 `"FILE pointer"` 字符串定位到结构体（type `0x402` = `BIO_TYPE_FILE`\|`SOURCE_SINK`） | 找对了表 |
| 表中 `file_ctrl`（偏移 +64） | 指向 `0x820cd8`：`mov x0, xzr; ret` —— **两指令的桩，永远返回 0** | 文件 BIO 的 `ctrl` 不可用 |
| 表中 `file_write` / `file_read` / `file_puts` / `file_gets` / `file_new` / `file_free` | 全是 `mov …; ret` 小桩 | 与 OpenSSL `bss_file.c` 的 `#else`（`OPENSSL_NO_STDIO`）分支逐项对应 |
| `BIO_new_file` | 同源码分支：返回 `NULL` | 按路径建文件 BIO 直接失败 |

对照 OpenSSL 3.6.3 源码：`no-stdio` 的 `#else` 分支里 `file_new() / file_free()` 返回 0、
`BIO_new_file()` 返回 `NULL`、`BIO_s_file()` 返回同一张 `methods_filep` 桩表；反汇编与源码**完全对应**。

**因此**：`SSL_CTX_load_verify_locations(git__ssl_ctx, 文件, NULL)`
→ `X509_STORE_load_locations` → `by_file_ctrl` → `X509_load_cert_file_ex` → `BIO_read_filename`
→ `file_ctrl` 桩返回 0 → **加载 0 张证书 → 返回 0**。这与 §3 的根因链一致，且在**实际安装的 `.so`** 上成立。

### 10.5 v2.0.2 正式包复验（2026-12-06 18:40–18:53）

安装包：`com.branchbase` **v2.0.2 正式版**（Release；标准版本 `2.0.2-20261206-1816-7b82744`，tag `v2.0.2`）。
日志包：`branchbase-logs-20261206-185335.zip`（18:53:35 导出）；18:40–18:53 这段 251 行，**ERROR 0**、WARN 2。

**TLS 三态（预期行为落地）**：

```text
18:40:03.313 [UI] [SSL] INFO git TLS 证书初始化完成（CA 存储不可用，改用证书回调校验）
18:40:03.313 [本地] [SSL] WARN CA 存储不可用，改用证书回调校验
     （OpenSSL error: failed to load certificates:
      error:05880020:x509 certificate routines::BIO lib; class=Ssl (16)）
```

- libgit2 原文里的 `BIO lib` 与 §10.3 的 `no-stdio` 文件 BIO 桩直接对应 ——
  **根因、取证、语义三件事在同一份真机日志里闭合**；
- 旧的 `git TLS 证书初始化失败` /「HTTPS 可能失败」两条只出现在 01:12 / 15:00 的**升级前历史会话**，
  新会话不再出现。

**真实 git 操作（上次缺的那块）**：

| 时间 | 事件 |
|---|---|
| 18:43:45 | `git clone SunsetRNE/Branchbase-Android 完成`（HTTPS） |
| 18:43:51 | `git clone SunsetRNE/auto-green 完成`（HTTPS） |
| 18:43:56 | Git 工作台 设置列表进入 + 深链接进入（面板开 Workspace） |
| 18:44:45 / 18:50:09 | 提交图 `auto-green@main` 100 条（来源 REST；浅克隆下的预期口径） |
| 18:49:16 | 敏感扫描未命中，继续提交（`REFACTOR.md`） |
| **18:50:33** | **`git push main (SunsetRNE/auto-green) → 成功`** |
| 18:40:08 | 正文页 README 装载 53,905 B、高度 16,935，**无 StackOverflowError** |

结论：**CA store 装不上不妨碍 HTTPS** —— 证书回调自验这条路在正式包上跑通了 clone 与 push；
正文页闪退也已在同一正式包上复验不再出现。没单独跑的是 `pull` / `fetch`（clone 覆盖取数、
push 覆盖鉴权 + TLS），之后再补一条即可。

### 10.4 顺带发现（独立缺陷，已另记排单）

同一日志包里有一个**与本问题无关的闪退**：15:37:22 进入 `SunsetRNE/Branchbase-Android` 仓库详情页、
正文装载后 `main` 线程 `StackOverflowError`，栈是
`com.branchbase.ui.repository.AppBrowseServices.authorizationFor(ReadmeShell.kt:107)` 的无限自我递归。
这是已提交代码（B4b / 448 引入）里的一个**真 bug**，不是 TLS 问题；已记入 `.local-plan/BACKLOG.md` §六十四。

---

## 11. 修复记录（2026-12-06，代码已落地 · v2.0.2 正式包已真机复验）

> 范围：D（取证）+ A（三态/日志）+ E（E36 显式回退）+ §5.2 的定性（不改放行语义）。
> **不包含**：B（升 libgit2 用 `GIT_OPT_ADD_SSL_X509_CERT` + `SSL_VERIFY_PEER`，中间证书管理）——
> 长期方案仍未做；本机无 NDK，`.so` 只能由 CI 重建。

### 11.D 取证：不再丢 libgit2 原文

| 改动 | 位置 | 意图 |
|---|---|---|
| `set_ssl_cert_file` 失败时保留 `git2::Error::to_string()` | `core/src/git/mod.rs` 的 `cert_store_state_from` | 旧实现 `.is_ok()` 把唯一能说出根因的句子丢了；现在进 `StoreUnavailable(detail)` |
| `init_ssl_certs` 返回 `Result<CertStoreState>` | 同上（`CertStoreState` / `ensure_bundle_file`） | 三态：`StoreApplied` / `StoreUnavailable(detail)` / `Err`（仅证书文件写失败） |
| JNI 状态串（签名不变，仍 `(dir) -> String`） | `core/src/bridge/jni.rs` 的 `nativeGitInitSsl` | `""` / `callback-only:<原文>` / `ERROR:<CODE>:<message>`（既有约定） |
| Kotlin 三态解析 + 启动日志 | `GitSslInit.kt`、`RustBridge.gitInitSsl`、`RustRuntime.init` | store 应用 → INFO「完成」；callback-only → INFO + WARN 带原文；真失败才 ERROR |

`.so` 未重建/加载失败时 `gitInitSsl` 返回 `Failed(...)`，`awaitReady()` 仍是 `false`；
callback-only **是成功**，`awaitReady()` 返回 `true`（网络操作照常等它完成）。

### 11.A 语义：Android store 失败不是「初始化失败」

- 写 `{dir}/branchbase-cacert.pem` 保留，内容幂等；**写失败仍是真错误**（`ensure_bundle_file` 的 `Err`）。
- Android `no-stdio` 下 `GIT_OPT_SET_SSL_CERT_LOCATIONS` 必然失败 → 记 `StoreUnavailable`，
  信任走 `check_cert` 回调；不再打「本次进程的 HTTPS clone/pull/push 可能失败」（旧误报）。
- 旧的两条日志（`git TLS 证书初始化失败` + `…可能失败`）**预期消失**；替代的是
  `git TLS 证书初始化完成（CA 存储不可用，改用证书回调校验）` + 一条带 libgit2 原文的 WARN。

### 11.E §5.2：GitHub 链可验证（复核 + 显式回退），缺口未闭环（本单不做全局 reject）

**改动**：`ca_certs()`（`core/src/git/mod.rs`）在解析 `cacert.pem` 之后，用 `X509::from_pem`
把 `core/src/certs/sectigo-e36.pem`（Sectigo E36 **中间**证书）补进同一个内存列表
（按 subject+issuer 去重）。

**事实更正（重要，本单复核发现）**：任务书的前提「`cacert.pem` 是 122 张纯根、E36 不在 bundle 里、
GitHub 链必然验不通」**不成立**。`cacert.pem` 实际是 **121 张 Mozilla 根 + 追加在末尾的 E36**：
`b26d684`「内置 bundle 补齐 GitHub 中间 CA（Sectigo E36）」（2026-09-08）已经把 E36 并进 bundle，
`core/src/certs/sectigo-e36.pem` 与 bundle 末尾那张**逐字节相同**，只是代码里没有引用那个独立文件。
本单用真 GitHub 链（`openssl s_client` 抓取，未入库）离线核对：`leaf → E36 → E46 自签名根`
**在基线上就验得通**（`openssl verify` OK，且按 `verify_cert_chain` 的算法逐步复算通过）。

因此这次接入的**实际作用**是把独立文件接成**显式回退**：Mozilla bundle 将来重新生成、
忘掉追加的 E36 时，`ca_certs()` 仍会补上；**当前行为不变**（去重后列表长度仍 122）。
本单没有、也不会声称「GitHub 链由不能验变为能验」——它在基线就能验。

**没做什么（有意）**：**没有**把 `check_cert` 的失败改成 `Err`/拒绝。原因：任何「中间证书不在
bundle 里」的站点（GitHub 换中间证书、其他站点、企业 CA）都会被一刀切打断；中间证书轮换 /
企业 CA / `SSL_VERIFY_PEER` 需要配套设计。因此：

- `Passthrough` 的放行语义**保持原样**（已知安全缺口，§5.2）；
- 自签 / 不在 bundle 内的链**仍会被放行**——不算「已修」；
- 全量修复 = B（`GIT_OPT_ADD_SSL_X509_CERT` + `SSL_VERIFY_PEER`）+ 中间证书管理/信任源设计，**单独立项**。

**验证（离线，不联网）**：单测 `ca_certs_includes_sectigo_e36_intermediate_chaining_to_root`
钉住「E36 在 `ca_certs()` 里、issuer 是 bundle 内自签名根 E46、`verify_cert_chain(E36)` 为真」；
另加 `certificate_decision_accepts_only_when_both_checks_pass` 钉判定矩阵
（`(主机名, 链)` 四格：只有 `(true, true)` 是 `Accept`，其余 `Passthrough`）。
真 GitHub 链用本机 `openssl s_client` 抓链离线核对过（动态证书**没有**写进仓库）。
**host 验证的边界**：host 上 `X509`/OpenSSL 与真机相同，但 `init_ssl_certs` 的 store 路径不同
（host 没有 `no-stdio`），真机仍以 CI `.so` + beta 日志为准（§8）。

### 11.剩余

1. **~~CI 重建 `.so` → beta 真机复验~~ 已做**（§10.5，v2.0.2 正式包）：TLS 三态 + clone + push 均通过；
   `pull` / `fetch` 未单独跑（clone 覆盖取数、push 覆盖鉴权 + TLS）。
2. **B 未做**：升 libgit2 / `GIT_OPT_ADD_SSL_X509_CERT` / `SSL_VERIFY_PEER` / 中间证书管理，
   全量收紧 §5.2 的 `Passthrough` 放行。
3. bundle 里只有 E36 这一张中间证书（`b26d684` 追加）：GitHub 轮换或换站点后会退回 `Passthrough`（放行，不断连），
   但「真校验」也就消失 —— 属于 B 的设计范围。
4. 调用方：`RustBridge.gitInitSsl` 的返回类型由 `Boolean` 改为 `GitSslInit`；
   仓库内唯一调用方是 `RustRuntime.init`（`PrefsSplitTest` 只钉「MainActivity 不直接调」）。
   旧 `.so`（返回空串/`ERROR:`）仍能被 `GitSslInit.parse` 兼容。
