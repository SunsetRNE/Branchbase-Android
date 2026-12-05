---
name: branchbase-core-rust
description: 在 Branchbase 里改 core/（Rust 业务核心）、JNI 桥接、GitHub REST / 本地 Git 引擎 / HTML 解析 / 翻译协议时使用。给出模块地图、JNI 契约与 panic 边界、本机不能编 .so 的约束、CI 门禁与真源文档。
whenToUse: 要动 core/src/**、core/tests/**、app/src/main/java/com/branchbase/core/RustBridge.kt 或 EngineError.kt，或排查「引擎不可用 / UnsatisfiedLinkError」时。
---

# Rust core（Branchbase）

一句话：`core/` 是 crate `branchbase-core`（`core/Cargo.toml`），编成 `libbranchbase_core.so`，
由 Kotlin `object RustBridge` 的 `System.loadLibrary("branchbase_core")` 加载；
**唯一调用面**是 `RustBridge.kt` 的 `private external fun` ↔ `core/src/bridge/jni.rs` 的
`#[no_mangle] pub extern "system" fn`（符号名 `Java_com_branchbase_core_RustBridge_native*`）。

## 边界

core 不做 UI、不做 token 加密落盘（Keystore 在 Android 侧）、不做翻译分片 / 去重 / 缓存（策略在 `:translate`）、
不管远端仓库管理（走 REST）。其余模块（`:translate` / `:editor` / `:feature-browse`）都只经 `RustBridge` 间接调用。

## 模块地图

| 路径 | 职责 |
|---|---|
| `core/src/lib.rs` | 模块声明 + `CORE_VERSION` + 统一 `CoreError`（`Http` / `Json` / `Auth` / `InvalidArgument` / `Coded{code,message}` / `Other`）与 `code()` |
| `core/src/bridge/jni.rs` | JNI 导出（~2,700 行）+ 错误归一 + panic 边界宏 |
| `core/src/api/` | `client.rs`（reqwest 封装、进程级共享客户端、`reset_http_client()`）、`github.rs`（REST 门面）、`graphql.rs`、`web.rs` |
| `core/src/auth/` | `oauth.rs`（Device Flow）、`token.rs`（内存态）、`twofactor.rs` |
| `core/src/git/` | libgit2 本地工作树：`mod.rs`（clone / pull 仅 ff / commit / push / merge / `fetch_deepen` / 证书代理）、`progress.rs` |
| `core/src/html/` | `matcher.rs`（`resolve_link → Destination`）、`mod.rs` |
| `core/src/translate/` | 后端选择 + 四档协议载荷（`openai_chat` / `responses` / `anthropic` / `gemini`）+ `mymemory` + `prompt` |
| `core/src/workflow/`、`models/`、`certs/` | Actions YAML 最小解析、REST 模型、内置 CA |
| `core/tests/` | 集成测试（回环 HTTP / 临时 git 仓库），共 7 个文件 |

## JNI 契约（改桥接前必读）

- **只靠名字关联**：Kotlin `external fun` 与 Rust 导出函数名必须逐字对应；**签名错了两侧都能编译**，真机才
  `UnsatisfiedLinkError`（被 `runCatching` 兜成「引擎不可用」）。钉子：`app/src/test/.../core/JniSignatureTest.kt`。
- **返回 `jstring`（JSON 串）**，无返回值返回空串；复合入参走 JSON 字符串。**要加参数优先加 JSON 字段，不要改签名**
  （改形参个数 = ABI 变更，旧 `.so` 必炸）。
- **错误归一**：失败吐 `ERROR:<CODE>:<message>`（旧的无码错误 `ERROR:<message>` 迁移期双读）；
  码来自 `CoreError::code()`；Kotlin 侧解析在 `core/EngineError.kt`（`parseEngineError` / `engineErrorText` /
  `engineErrorStatus`）。契约真源 `docs/specs/i18n-migration.md` §14。
- **panic 边界**：`extern "system"` 不 unwind → 每个导出函数体**必须**是 `jni_guard_string!` /
  `jni_guard_boolean!` 一次宏调用，panic 折成 `ERROR:INTERNAL_PANIC:<payload>`。
  钉子：`core/tests/jni_panic_boundary.rs`（扫源码，漏套宏即红）。
- 调用方必须在 IO 线程（Rust 内用全局 tokio runtime `block_on`）。
- **整个 `.so` 缺失** = `MainActivity.onCreate` 启动即闪退，而 `assembleDebug` 全绿 —— 别把「构建通过」当「能跑」。

## 改 core 的约束与流程

- **本机没有 NDK / clang**：`.so` 只能由 CI 交叉编译。本地 `assembleDebug` 打出的包是**旧 `.so`**，
  点了新 JNI 符号会 `UnsatisfiedLinkError` → **真机验收一律装 CI 的 beta 包**。
- 取同代 `.so`：`tools/build/fetch-core.sh`（按 HEAD 哈希找 Beta 产物，校验 AArch64 + JNI 符号，对不上拒绝写入）；
  CI 重建：`tools/build/build-core.sh --mode=ci`（`cargo ndk -t arm64-v8a`）→ 产物提交到 `beta` 分支，`main` 不留。
- Gradle 有 `.so` 打包护栏（缺 `.so` 时 `assemble*` 在配置期直接报错，`app/build.gradle.kts`）。
- 改了 Rust ⇒ 记得 `.so` 要重建；版本号与 core 无关（`version.properties`）。

## 验证

- Rust（`cd core`）：`cargo check --all-targets`（CI 阻塞）· `cargo test`（CI 阻塞）·
  `cargo test --test jni_panic_boundary`（panic 边界钉子）· `cargo clippy --all-targets -- -D warnings`
  （**CI 里 `continue-on-error`，不阻塞**）。
- CI `rust` job 触发条件：`core/**` / `Cargo.toml` / `Cargo.lock` / `RustBridge.kt` / `build-core.sh` /
  `ci.yml` / `setup-branchbase-env` 变化，或每日定时 / 手动 —— **纯 Kotlin 改动不会跑 Rust 门禁**。
- Kotlin 侧钉子：`JniSignatureTest`、`GitErrorConventionTest`、`EngineErrorTest`、`CloneProgressTest`、`DecisionModelsTest`
  （走单槽 `android-test` / `mcp__android__android_test`，不要在 bash 里裸跑 gradle）。

## 真源文档

| 想改 | 看 |
|---|---|
| `core/src/git/` | `docs/specs/local-git-engine-design.md`（§3 稳定接口、§4 `nff:` 错误归一、§5 D11、§6 证书代理、§7 边界） |
| `core/src/html/` | `docs/specs/html-parser-design.md`（§3 规则表、§5.1 末尾斜杠判目录 —— Rust 与 `ReadmeWebView.toNavigationUrl` 必须一致） |
| `core/src/translate/` | `docs/specs/protocol-matrix.md`（两侧实现必须逐字一致） |
| `core/src/api/client.rs` 连接池 | `docs/specs/reachability-design.md` §三 / §五.4 |
| 决策页用到的接口 | `docs/specs/decision-pages-design.md` §6 / §7 / §8.4 |
| 错误码 / 本地化 | `docs/specs/i18n-migration.md` §14–§16 |
| 构建 / JNI 契约 | `docs/specs/BUILD-NOTES.md` §四 / §五 / §七 |

## 已知漂移（别被文档带偏）

- 文档里的**行号**已漂（`jni.rs` 等）→ 引用一律用**函数名**，以 grep 为准。
- `local-git-engine-design.md` §8 与 `BUILD-NOTES.md` 提到的 `deepseek.rs` / `deepseek_http.rs` **已不存在**
  （被 `openai_chat_http` / `protocol_http` / `thinking_http` 取代）；git `pub fn` 数量文档写 36 / 20，实测 39。
- `core/src/certs/sectigo-e36.pem` 全仓无引用（是否死文件未核实）。
- git 集成测试依赖本机 `git` CLI（无 git 时 `git_available()` 跳过）；HTTP 集成测试用回环服务、不联网。
