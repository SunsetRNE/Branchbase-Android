---
name: branchbase-build-release
description: 在 Branchbase 里本地构建 / 跑单测、改变体或渠道、动 CI 工作流、准备或排查 beta / 正式版发布时使用。给出渠道矩阵、单槽构建纪律与常见坑、CI 门禁清单、发布链路与工具脚本速查。
whenToUse: 要跑所在环境的单槽构建包装（如 android-build）、改 app/build.gradle.kts 或 tools/build/variants.json、动 .github/workflows/*、或发版 / 查 CI 为什么红时。
---

# 构建 / 变体 / CI / 发布（Branchbase）

## 渠道矩阵（真源 `tools/build/variants.json` + `app/build.gradle.kts`）

| 渠道 | build type | applicationId | 签名 | APK 后缀 | R8 |
|---|---|---|---|---|---|
| 正式版 stable | `release` | `com.branchbase` | release 钥匙（CI secrets） | 无 | on |
| Beta | `debug` | `com.branchbase.beta` | beta 钥匙（入库 `app/debug.keystore`） | `-debug` | off |
| Perf | `perfBeta` | `com.branchbase.perf` | beta 钥匙（`initWith(release)` 后覆盖） | `-perfBeta` | on |
| Dev | `dev` | `com.branchbase.dev` | beta（继承 debug） | `-dev` | off |
| Test | `trial` | `com.branchbase.test` | beta（继承 debug） | `-test` | off |

- 五个包名互相独立 → 可并排安装；`trial` 不能叫 `test`（AGP 保留 `test` 前缀）。
- Gradle 变体名 = `<edition><BuildType>`（B1 起有 `edition` flavor 维度，目前只有 `standard`）：
  `standardDebug` / `standardRelease` / `standardDev` / `standardTrial` / `standardPerfBeta` —— **任务名都带这一段**
  （`assembleStandardDebug`、`:app:compileStandardDebugKotlin`、`:app:testStandardDebugUnitTest`、
  `packageStandardDebug`）；库模块不带 flavor 维度，仍是 `:translate:testDebugUnitTest`。
  注册表里任务词干取 `gradleVariant`（缺省 = `id`），APK 输出目录是 `outputs/apk/<edition>/<buildType>/`。
- APK 名 = `Branchbase-{标准版本号}{edition 段}{suffix}.apk`；standard 的 edition 段为空，所以后缀现在仍**只看 `variant.buildType`**。
- **加 / 改变体只改 `variants.json` + `app/build.gradle.kts`**，不要改两个发版 workflow 的矩阵
  （矩阵由 `tools/build/variant-matrix.py` 生成）。

## 本地构建与测试

- **只走单槽**：用所在环境的构建包装（`android-build`，或它提供的等价单槽工具），语法以该环境的本地说明为准。
  **不要在 bash 里裸跑 `gradle` / `gradlew`**（绕过单槽与 aapt2 覆盖；内存小的机器还会 OOM）。
- 本地快循环：`tools/build/fast-check.sh [--tests] [--apk] [--perf] [--all] [--print]`
  （默认只 `:app:compileStandardDebugKotlin`；`--tests` 按 `git diff` 推导受影响模块；
  脚本里调包装的那一行按写它时的环境写，换环境先核对语法）。
- 坑：
  - **打 APK 必须 `--no-configuration-cache`**，否则 APK 名里的时间戳不刷新；`assembleStandardDebug` 与
    `assembleStandardPerfBeta` 要**分两次**调用（同一个 Gradle 进程里塞两个变体会在 Compose 代码生成 / R8 阶段 OOM）。
  - 配置缓存开启 → 配置期不能起外部进程；`BRANCHBASE_BUILD_TIME` / `BRANCHBASE_GIT_HASH` 由
    `tools/build/assemble.sh` 注入，IDE 直连构建会退化成 `unknown`。
  - 缺 `app/src/main/jniLibs/arm64-v8a/libbranchbase_core.so` 时 `assemble*` 在配置期直接报错 →
    `tools/build/fetch-core.sh` 取同代 `.so`（本地编 `.so` 要 NDK，没有就取 CI 的）。
  - R8 实测下限 = 1536m 堆 + 512m 元空间（低于它 Kotlin 编译先 OOM）；工程 `gradle.properties` 写的是 `-Xmx3072m`，
    环境另给了 `GRADLE_USER_HOME` 时以环境为准。
- `-P` 参数：`-PuiProfile=standard|accessible`、`-PdefaultFont=system|wenkai`（408 起只改首启默认，不改包体）、
  `-Pbranchbase.libgit2Version`；拼错直接 `require` 失败。
- 单测任务：`:app:testStandardDebugUnitTest`、`:translate:testDebugUnitTest`、`:editor:test`、`:joblogs:test`、
  `:downloader:test`、`:imageviewer:test`（**新模块的单测目前不进 CI**，要本地显式跑）。
- 本地钉子（秒级，不需 Gradle）：`bash tools/build/variants-test.sh`、`bash tools/build/release-notes-test.sh`、
  `python3 tools/build/variant-matrix.py --check`、`python3 tools/build/apk-stats.py --self-test`、
  `python3 tools/i18n/check-i18n.py --min-coverage 100`。

## CI 门禁（`.github/workflows/ci.yml`）

| 门禁 | 拦什么 | 失败怎么办 |
|---|---|---|
| i18n | 键集合 / 占位符 / 覆盖率 < 100 | 补 `values-*/`（纯 XML 解析，不需 Gradle） |
| commit-msg | 2026-11-30 起的提交正文缺 `EN:` 行 | 新提交补 `EN:`；已推送的**不要 amend**，在 `tools/build/release-en-summaries.tsv` 按 SHA 补录 |
| 发布页脚本自检 | 双语结构 / EN 抽取 / 作者 / 类型 | 修 `tools/build/release-notes.sh` |
| 变体注册表 | 漏字段 / 同包名不同签名 / 渠道缺目录 | 修 `variants.json` |
| android / android-variants | debug 编译 + JVM 单测；release / dev / trial / perfBeta 各自只编译 | 看日志；`dev`/`trial` 只读缓存，`release`/`perfBeta` 必须可写 |
| r8-floor | R8 输入类图在实测下限内能过 | 只在 R8 输入变化 / 每日 03:00 / 手动时触发 |
| rust | `cargo check` / `cargo test`（clippy 不阻塞） | 只在 `core/**` 等变化 / 定时 / 手动时触发 |
| 发版腿 | APK 体积与类数断言、签名指纹现算、附件逐个 `test -s` | 防「R8 把 App 删空」「配错钥匙」「发空附件」 |

时间基准：四个 workflow 顶层 `TZ=Asia/Shanghai`（UTC+8）。

## 发布

- **Beta**（`build-beta.yml`，push `main` 或手动）：`version → core → compile（4 条）→ package（3 条）+ package-perf（perfBeta）→ publish → publish-perf → timing`；
  tag `v<标准版本号>-beta`，5 个附件（4 APK + `verify/signature.txt`），并把 `.so` + 签名 force-push 到 `beta` 分支。
- **正式版**（`build-release.yml`，仅手动）：5 条 package 腿；tag `v<versionName>`，`make_latest: true`；
  8 个附件（5 APK + `signature.txt` + `signature-beta.txt` + `source-<versionName>.tar.gz`）。
- 发布页**完整双语**（`## English` 与 `## 中文（权威）` 各自完整），英文逐条取自提交 `EN:`、不机翻；
  `generate_release_notes: false`；缺 `EN:` 时 `release-notes.sh` exit 3、**不产出 Release**。
- 附件清单与渠道表读 `tools/build/variants.json`（`BUILD-NOTES.md` §十）。

## 工具脚本速查

| 脚本 | 用途 |
|---|---|
| `tools/build/assemble.sh` | 读 `version.properties` → 算标准版本号 → 注入 env → 跑 gradle |
| `tools/build/fast-check.sh` | 本地快循环（只走单槽） |
| `tools/build/variant-matrix.py` / `variants.json` / `variants-test.sh` | 变体注册表、矩阵与附件清单生成、行为钉子 |
| `tools/build/release-notes.sh` / `release-notes-test.sh` | 发布页双语正文生成与自检 |
| `tools/build/check-commit-en.sh` | `EN:` 门禁 |
| `tools/build/release-en-summaries.tsv` / `release-authors.tsv` | 旧提交英文摘要补录 / 邮箱 → `@login` 映射 |
| `tools/build/apk-stats.py` | APK 体积、DEX 类数、baseline.prof 与阈值断言 |
| `tools/build/build-core.sh` / `fetch-core.sh` | 编 / 取 Rust `.so` |
| `tools/build/ci-timing-report.py` | 节点耗时报表（观测，不是门禁） |

## 真源与已知漂移

- 构建与发布正文：`docs/specs/BUILD-NOTES.md`（§一 AGP 9 `outputFileName`、§二 命名与标准版本号、§六 / §七 流水线分段、
  §八 发布页双语契约、§九 耗时观测、§十 变体注册表、§十一 R8 / 内存口径）。
- `BUILD-NOTES.md` §二 的命名代码片段只列 `debug` / `perfBeta`，实际还有 `dev` / `trial`（同节表格是对的）。
- `variants.json` 每条的 `modules` 是给人看的清单（B1 起补上 `:messages`，与 `settings.gradle.kts` 的 10 个模块一致）；
  compile→package 的交接清单从 `settings.gradle.kts` 动态推导，不受影响。
- Beta 两段式：`package` 与 `package-perf` 步骤逐字相同、无 YAML 锚点 —— 改步骤要两处都改。
