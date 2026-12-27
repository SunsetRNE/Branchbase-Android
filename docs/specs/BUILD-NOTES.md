# Branchbase 构建与版本笔记

> 记录 AGP 9.0 API 变更与当前的命名体系，供后续修改时参考，避免再次翻找。

---

## 一、AGP 9.0 API 变更（APK 重命名）

AGP 9.0 **移除了旧版 `VariantOutput.outputFileName`**（以及旧版 `applicationVariants` 的该属性），改由内部实现类 `VariantOutputImpl` 提供。

### 旧版写法（AGP 7.x 及更早，已废弃/移除）

```kotlin
android {
    applicationVariants.all { variant ->
        variant.outputs.all { output ->
            output.outputFileName = "xxx.apk"   // ❌ AGP 9.0 已不可用
        }
    }
}
```

### 新版写法（AGP 8.0+ / 9.0，当前采用）

```kotlin
import com.android.build.api.variant.impl.VariantOutputImpl

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            // 必须强转为内部实现类 VariantOutputImpl，接口 VariantOutput 上已无 outputFileName
            (output as VariantOutputImpl).outputFileName.set("xxx.apk")
        }
    }
}
```

### 关键点备忘

| 项 | 说明 |
|----|------|
| `androidComponents.onVariants { variant -> }` | AGP 8.0+ 推荐的变体 API（替代旧 `applicationVariants`） |
| `variant.outputs` | `List<VariantOutput>` |
| `VariantOutput`（接口） | 仅有 `versionCode` / `versionName` / `enabled`，**无 `outputFileName`** |
| `VariantOutputImpl`（内部实现） | 包名 `com.android.build.api.variant.impl.VariantOutputImpl`，有 `outputFileName: Property<String>` |
| 赋值方式 | `.outputFileName.set(...)`（Property 类型，用 `set` 而非 `=`） |
| `variant.buildType` | buildType 名称（`"debug"` / `"release"`） |
| `variant.name` | 变体名（`"debug"` / `"release"`） |

> 说明：`VariantOutputImpl` 是 AGP 内部实现类（非公开 API），官方未在文档明示，故此处专门记录，防止后续升级 AGP 时再次踩坑。

---

## 二、当前命名体系

### 1. 版本号（`version.properties`，手动维护）

下面这段（以及本节其余示例）是**格式示例** —— 示例值 `1.0.3` / `103`，**不是当前值**；
当前值一律以 `version.properties` 为准（截至 1.0.75 为 `1.0.75` / `177`），版本号逐版变化、不属于本节的契约。

```properties
versionName=1.0.3   # 工程版本号（semver：主.次.修订）
versionCode=103      # 工程版本码（整数，每次发布递增）
```

> **版本号规则与逐版记录在 [`VERSION-NOTES.md`](VERSION-NOTES.md)**：§一 是规则（唯一正文），§二 / §三 是当前版本的
> 条目与 `versionCode` 流水，更早的版本在 [`docs/archive/`](../archive/README.md)。
> `version.properties` 本体只留两个值 + 指路注释，**不再堆变更记录**；新增一版时先去那份文档加条目与流水。
> 文件里除 `versionName=` / `versionCode=` 两行外都是 `#` 注释 —— `app/build.gradle.kts` 用
> `Properties.load()`、`tools/build/assemble.sh` 用 `grep '^versionName='`，两者都只看键值行。

### 2. 标准版本号（构建时自动生成）

在 `app/build.gradle.kts` 中计算，注入 `BuildConfig`：

```
标准版本号 = 工程版本号-年月日-时分-七位哈希
示例：1.0.3-20260902-2226-a1b2c3d
```

| BuildConfig 字段 | 含义 | 示例 |
|------------------|------|------|
| `ENGINEERING_VERSION` | 工程版本号 | `1.0.3` |
| `STANDARD_VERSION` | 标准版本号 | `1.0.3-20260902-2226-a1b2c3d` |
| `BUILD_TIME` | **HEAD 的提交时间**（年月日-时分，Asia/Shanghai；versionCode 535 起，不再取运行时刻） | `20260902-2226` |
| `GIT_HASH` | 七位 git 哈希 | `a1b2c3d` |

- 时间格式：`yyyyMMdd-HHmm`（固定 Asia/Shanghai 时区，避免本地与 CI 差异）
- 时间戳由 `tools/build/build-stamp.sh --time` 给出（`TZ=UTC-8 git log -1 --format=%cd --date=format-local:…`）；
  `assemble.sh` 与三条 workflow 的版本参数步骤都走它。**为什么不是运行时刻**：这三个字段进 `BuildConfig`，
  而 BuildConfig 是 `:app` Kotlin 编译与 R8 的输入 —— 运行时刻每次都变，这三步每次必然重跑
  （2026-12-14 lab 实测，缓存全在的热跑里 `2 int` 仍执行 generateBuildConfig → ksp → compile）。
  局限：`GIT_HASH` 仍是提交哈希，换一个提交（哪怕只改文档）BuildConfig 照样变，跨提交复用要另做决定。
- 哈希：`git rev-parse --short=7 HEAD`（失败回退 `unknown`）

### 3. Android `versionName` / `versionCode`

```kotlin
defaultConfig {
    versionCode = engineeringVersionCode   // 103
    versionName = standardVersion          // 1.0.3-20260902-2226-a1b2c3d
}
buildTypes {
    debug { versionNameSuffix = "-Beta" }  // debug 的 versionName = standardVersion + "-Beta"
}
```

### 4. APK 产物命名

```
Branchbase-{标准版本号}[<edition 段>][-debug|-perfBeta].apk
```

| 类型 | 产物名 |
|------|--------|
| Beta（内部 build type 是 `debug`） | `Branchbase-1.0.3-20260902-2226-a1b2c3d-debug.apk` |
| Perf（`perfBeta`：release 的性能特征 + beta 签名） | `Branchbase-1.0.3-20260902-2226-a1b2c3d-perfBeta.apk` |
| Dev | `Branchbase-1.0.3-20260902-2226-a1b2c3d-dev.apk` |
| Test（内部 build type 是 `trial`） | `Branchbase-1.0.3-20260902-2226-a1b2c3d-test.apk` |
| Release | `Branchbase-1.0.3-20260902-2226-a1b2c3d.apk` |

> 文件名后缀 = **edition 段 + 渠道段**，与 `versionNameSuffix` 无关：`debug` 与 `perfBeta`
> 的 `versionName` 都带 `-Beta`（`app/build.gradle.kts:128`、`:159`），但产物名里分别是 `-debug` /
> `-perfBeta`，release 不带后缀。`perfBeta` 是「非 debuggable + 入库 beta 钥匙、可覆盖安装」那一档，
> 定位见 `app/build.gradle.kts:142-155`。
>
> **edition 段**（B1 起的 `edition` flavor 维度）：standard 为空，所以上表五个
> 产物名与加 flavor 之前**逐字相同**；其余 edition 取 `-<flavor 名>` —— `onnx`（B3 第二刀，versionCode 547）是
> `…-onnx-debug-<abi>.apk`（Beta）/ `…-onnx-<abi>.apk`（正式版）。命名总表与派生规则见
> [`local-translation-editions-design.md`](local-translation-editions-design.md) §2。

实现（`app/build.gradle.kts`）：

```kotlin
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val channelSuffix = when (variant.buildType) {
                "debug" -> "-debug"
                "perfBeta" -> "-perfBeta"
                else -> ""
            }
            // standard 不带 edition 段；其余 edition 取 `-<flavor 名>`
            val editionSuffix = variant.flavorName?.takeIf { it != "standard" }?.let { "-$it" } ?: ""
            (output as VariantOutputImpl).outputFileName.set(
                "Branchbase-${standardVersion}${editionSuffix}${channelSuffix}.apk"
            )
        }
    }
}
```

> 目的：让每次构建的 APK 名唯一（含时间戳 + 哈希），避免下载器出现 `app-debug (27).apk` 这种无法区分代际的问题。

### 5. 渠道与 applicationId（全面测试矩阵，2026-11-24 起）

| 渠道 | 内部 build type | applicationId | 签名 | 版本名后缀 |
|---|---|---|---|---|
| 正式版 | `release` | `com.branchbase` | 正式钥匙 | — |
| Beta | `debug` | `com.branchbase.beta` | beta 钥匙 | `-Beta` |
| Perf | `perfBeta` | `com.branchbase.perf` | beta 钥匙 | `-Beta` |
| Dev | `dev` | `com.branchbase.dev` | beta 钥匙 | `-dev` |
| Test | `trial` | `com.branchbase.test` | beta 钥匙 | `-test` |

- **五个包名互相独立 → 可并排安装**，数据 / 登录态 / 通知各自隔离。
  2026-11-24 之前 Beta 与正式版共用 `com.branchbase`，切换必须卸载；现在不用了。
- 桌面标签 = `${appLabel}${channelLabel}`（manifest 两处 `android:label`，B1 起拆成两个占位符）：
  `appLabel` 归 edition flavor（standard 不覆盖，用 `defaultConfig` 的 `Branchbase`），
  `channelLabel` 归 build type（` beta` / ` perf` / ` dev` / ` test`；正式版为空）。
- 正式版**保留** `com.branchbase`：改掉它等于把稳定版用户换成「另一个应用」，升级断档。
- `debug` → `.beta` 是一次**有意的断档**：旧 Beta（`com.branchbase`）不会被新 Beta 覆盖，
  两个应用可同时存在；旧的可手动卸载。
- 依赖的 library 模块只有 debug/release 两套变体：`dev`/`trial` 的 `matchingFallbacks` 指回
  `debug`，`perfBeta` 指回 `release`。
- 流水线：**正式版流水线跑全矩阵 5 条腿**；Beta 流水线跑 4 条（不含 stable —— 正式钥匙只在
  正式版流水线的 secret 里）。CI 的变体矩阵同样覆盖 5 个变体（debug 在 `android` job 里带单测）。

---

## 三、AGP 9 / Kotlin 2.3 新建模块的三个坑（:`translate` 落地时踩到）

### 1. Kotlin 插件不用（也不能）自己加

AGP 9.0 起**内置 Kotlin 支持**：library 模块只 apply `com.android.library`，`src/main/java` 下的 `.kt`
就会被编译。显式加 `alias(libs.plugins.kotlin.android)` 会直接失败：

```
The 'org.jetbrains.kotlin.android' plugin is no longer required for Kotlin support since AGP 9.0.
```

只有需要 Compose 的模块才额外 apply `org.jetbrains.kotlin.plugin.compose`（`:app` / `:editor` 即如此；
纯 Kotlin 的 `:translate` 只 apply `android.library`）。

### 2. Kotlin 块注释是**可嵌套**的：注释里别出现 `/*`

在 KDoc 里写 `` `assets/translate/*` `` 会开始一个**嵌套注释**，把后面的 `android { }` 整段吞掉。
报错完全指不到真正原因：

```
Android Gradle Plugin: project ':translate' does not specify `compileSdk` in build.gradle.kts
```

同一坑还会以 `Syntax error: ... Expecting a top level declaration`（文件末尾）的形式出现。
规则：注释文本里不要出现 `/*`（写目录就写 `translate/`）。

### 3. 中文命名的测试方法 + lambda 需要 UTF-8 locale

形如 `` fun `磁盘缓存跨实例命中`() { runBlocking { … } } `` 的测试会生成
`TranslateCacheTest$磁盘缓存跨实例命中$1.class`。若 JVM 的 `sun.jnu.encoding` 不是 UTF-8
（proot / 精简容器里 locale 常是 POSIX），写盘直接失败：

```
java.nio.file.InvalidPathException: Malformed input or input contains unmappable characters
→ Internal compiler error
```

`-Dsun.jnu.encoding=UTF-8` **无法覆盖**（该属性由 JVM 启动时的 locale 决定），
所以 `tools/env/env.rc` 里导出了 `LANG/LC_ALL=C.UTF-8`；已有的 Gradle 守护进程要用
`./gradlew --stop` 重启一次才会生效。

---

## 四、Rust ↔ Kotlin 的 JNI 契约（改了就要重建 `.so`）

JNI 导出函数是**按名字 + 形参个数**硬匹配的：`RustBridge.nativeTranslate(text, from, to, optionsJson)`
对应 `Java_com_branchbase_core_RustBridge_nativeTranslate`。两边不同步时的表现是
`UnsatisfiedLinkError`（被 `RustBridge` 的 `runCatching` 兜住，表现为「翻译服务无响应」，
**不会崩**），但功能是哑的，所以：

| 场景 | 要做的事 |
|------|---------|
| 给某个 JNI 函数加/改形参（如接入 DeepSeek 时 `nativeTranslate` 由 3 参改 4 参） | 改完必须重建 `.so`：`tools/build/build-core.sh --mode=local`（ARM64 本机约 18 分钟） |
| 只是加字段（不想动签名，也不想让旧 `.so` 报错） | 优先**传 JSON 参数**（如 `optionsJson`），Rust 侧 `serde` 解析、字段缺失走默认值 |
| CI | `build-core.sh --mode=ci` 用 cargo-ndk 交叉编译，产物提交到 `beta` 分支；`main` 不留 `.so` |
| 只想打 UI 包、不想编 Rust | `tools/build/fetch-core.sh`：按 HEAD 的七位哈希找同名 Beta APK、解出 `.so` 并校验 AArch64 + JNI 符号；找不到时退到 `origin/beta`，但**先算 `core/` 与 `RustBridge.kt` 的差异**，对不上就拒绝写入（`--from-beta` 可显式接受风险，`--commit <hash>` 可指定已发布版本，显式指定时**不会**退回别的版本） |

> 本地验证顺序建议：`cargo test --lib`（纯逻辑）→ `cargo test --test deepseek_http`
> （回环服务验证真实 HTTP 请求形状，不联网、不需要 Key）→ 重建 `.so` → `assembleDebug`。

> **缺整个 `.so` 与「符号对不上」是两回事**（2026-11-24 的真机现场）：单个 native 调用找不到符号，
> 会被 `RustBridge` 的 `runCatching` 兜成「引擎不可用」（功能哑、不崩）；而 `RustBridge` 的
> **类初始化**里那行 `System.loadLibrary("branchbase_core")` 没有被兜 —— 缺文件时在
> `MainActivity.onCreate`（`setContent` **之前**）直接抛 `UnsatisfiedLinkError`，**启动即闪退**，
> 连应用内的日志页都起不来（现场只能靠 `adb logcat -b crash`）。而 `assembleDebug` 当时是**全绿**的：
> 构建成功不等于产物可运行。
>
> 所以 `app/build.gradle.kts` 加了两道**互补**的护栏：
>
> 1. **硬保证**：把 `app/src/main/jniLibs/arm64-v8a/libbranchbase_core.so` 声明成打包任务
>    （`packageDebug` / `packageRelease` / `packagePerfBeta`）的**输入文件** —— 缺文件时 Gradle
>    在执行前的输入校验就会失败，configuration cache 命中时也拦得住；
> 2. **可操作的提示**：配置期检查「本次调用是否会产出 APK」，是的话直接抛出中文错误，
>    给出两条恢复路径（取上一个 Beta 的产物 / `tools/build/build-core.sh` 重编），
>    并写明「拿旧 `.so` 顶替只会把崩点推到更晚」。
>
> ⚠️ **别改回 `doFirst {}`**：Kotlin DSL 脚本里的任务动作会被 configuration cache 序列化，
> 抓到的脚本对象不可序列化，Gradle 9 直接报 `cannot serialize Gradle script object references`（实测）。
> 编译与单测**不受影响** —— 改 UI 不该被迫先编 18 分钟 Rust，但产出一个装不上的 APK 必须当场拦下。

---

## 五、相关文件索引

| 文件 | 作用 |
|------|------|
| `version.properties` | 工程版本号 / 版本码（手动维护） |
| `app/build.gradle.kts` | 版本号标准化（优先读环境变量注入）+ APK 命名 + 签名配置 |
| `translate/build.gradle.kts` | 沉浸式翻译模块（纯 Kotlin library，无 Compose；模块边界与移除步骤写在文件头注释） |
| `joblogs/build.gradle.kts` | 作业日志模块（纯逻辑，无 Compose / 无 Android API；取数单飞合并 + 切段 + 缓存） |
| `core/src/translate/` | 翻译后端（`mod.rs` 选后端 + `mymemory.rs` / `deepseek.rs`），改这里要重建 `.so` |
| `core/tests/deepseek_http.rs` | 回环服务验证 DeepSeek 请求形状的集成测试（不联网、不需要 Key） |
| `gradle/libs.versions.toml` | AGP / Kotlin / Compose 等依赖版本 |
| `gradle/wrapper/gradle-wrapper.properties` | Gradle 9.1.0（distributionUrl 固定腾讯云镜像） |
| `gradle.properties` | 构建开关（build cache / 配置缓存 / proot 下关闭 aapt2 daemon） |
| `setup_android_env.sh` | 本地环境一键入口（委托 tools/env/ 三脚本，无镜像测速） |
| `tools/env/env-detect.sh` | 环境判定（纯判定，JSON 输出，零副作用） |
| `tools/env/env-prepare.sh` | 环境准备（预存资产 + 固定镜像，缺失才下载） |
| `tools/env/env-prepare-arm64-patches.sh` | ARM64(proot) 补充准备（lld / cargo-ndk / 自包含 aarch64 aapt2 + 全局 Gradle 绑定；非 aarch64 自动跳过，幂等） |
| `tools/env/env-persist.sh` | 环境持久化（~/.bashrc 追加一行 source env.rc） |
| `tools/env/env.rc` | 环境变量（进仓库） |
| `tools/env/mirrors.conf` | 固定镜像源 + cargo-ndk 锁定版本 |
| `tools/gradle/` | Gradle 发行版 zip 预存目录（工作流检索·预存·命中，zip 不入库） |
| `.gitignore` | 不入库的构建资产（`/tools/aapt2/`、`/tools/gradle/*.zip`） |
| `tools/build/build-core.sh` | 编译 Rust `.so`（本地 clang / CI cargo-ndk 自动切换） |
| `tools/build/assemble.sh` | gradlew assemble，注入关键版本参数 |
| `tools/build/warmup-aapt2.sh` | ARM64 AAPT2 替换后预热 |
| `tools/build/release-notes.sh` | 发布页正文（完整双语 + 两类引用；`EN:` 抽取与门禁） |
| `tools/build/check-commit-en.sh` | 提交说明门禁（`--since` 之后的提交必须有 `EN:`） |
| `tools/build/release-notes-test.sh` | 上面两支脚本的行为钉子（临时仓库，不碰本仓库历史） |
| `tools/build/check-commit-signoff.sh` | 提交署名门禁（`--since` 之后的提交不许带 `Co-Authored-By: …claude`；含合并提交） |
| `tools/build/check-commit-signoff-test.sh` | 上面这支脚本的行为钉子（临时仓库，不碰本仓库历史） |
| `tools/build/check-commit-version.sh` | 提交契约版本号门禁（`--since` 之后的提交：标题带 `（<versionName> / versionCode N）` 且等于该提交的 `version.properties`、`N` 比上一条 +1、`VERSION-NOTES` §二 / §三 回写、正文 ①②③ 分点；合并提交不查） |
| `tools/build/check-commit-version-test.sh` | 上面这支脚本的行为钉子（临时仓库，不碰本仓库历史） |
| `tools/build/release-en-summaries.tsv` | 旧提交的英文摘要补录表（SHA → English summary） |
| `tools/build/release-authors.tsv` | 发布页作者署名表（邮箱 → `@login`；noreply 邮箱可省） |
| `tools/build/ci-timing-report.py` | workflow run 的节点级耗时汇总（写 `GITHUB_STEP_SUMMARY`） |
| `tools/build/variants.json` | 变体注册表（包名 / 签名 / 后缀 / 发布目标 / 模块清单） |
| `tools/build/variant-matrix.py` | 从注册表生成 `compile` / `package` / `publish` 矩阵 |
| `tools/build/variants-test.sh` | 注册表 / 矩阵生成器的行为钉子（5 / 4 / 签名探针 / 输出目录） |
| `.github/actions/setup-branchbase-env/` | 远程 CI 环境准备 composite action |
| `.github/workflows/build-beta.yml` | Beta 三步骤流水线（prepare→build→publish） |
| `.github/workflows/build-release.yml` | 正式版三步骤流水线 |
| `.github/workflows/ci.yml` | 每次 push/PR 的编译与单测（i18n / commit-msg 门禁 + Android 全渠道编译 + JVM 单测 + Rust check/test/clippy；原 `build-core.yml` 已并入） |

---

## 六、编译流水线三步骤与环境脚本解耦（为什么这么定）

> 本节承接 `setup_android_env.sh:4` 提到的 `docs/build-optimization-proposal.md`：那份文档**从未进过
> 版本库**（`git log --all -- docs/build-optimization-proposal.md` 0 条），而它要讲的事实已散在
> README 构建 / CI 章节与各脚本头部，这里只补「为什么」，不重复那些清单。

**1. 两条运行面，一套契约。** 本地 proot（aarch64）与远程 CI（x86_64）的差异集中在两处：`.so` 怎么编
（本地走「系统 clang + NDK sysroot」`tools/build/build-core.sh:4-5`，CI 走 cargo-ndk `:6`，模式判定在 `:20-26`）、
环境怎么备（本地 `setup_android_env.sh:1`，CI `.github/actions/setup-branchbase-env/action.yml:2`）。
其余必须完全一致：版本真源只有 `version.properties`（`app/build.gradle.kts:26-32`）、标准版本号只由
`tools/build/assemble.sh:26-33` 算一次、产物名只由 `app/build.gradle.kts:185-198` 决定 —— 两个 workflow
调的是同一个 `assemble.sh`（`build-beta.yml:59`、`build-release.yml:51`）；运行面差异本身只收在两处判定里
（`build-core.sh:20-26` 的模式判定、`env-prepare-arm64-patches.sh:40-43` 的架构守卫）。

**2. 为什么删掉 ping 与分段测速。** 重构前的 `setup_android_env.sh` 有 636 行（`8c10ae7` 一次删掉 626 行，
提交后只剩 35 行）：`select_download_url()` 先给每个镜像**各下 512KB** 比速度（`curl --range 0-524287`），
全失败再退回 `ping -c 1 -W 2`。删它的三条理由 —— 探测本身要付流量与时间（下完即丢到 `/dev/null`）；
ping 通 ≠ HTTP 能下（ICMP 被禁或走 CDN 的镜像上两者没有稳定关系）；选路不确定 = 构建不可复现
（同一份代码两次准备可能走不同镜像，失败时归因不到具体哪条路）。现在镜像地址是仓库里的常量
（`tools/env/mirrors.conf:5-9`、`:11-15`），主镜像失败只退兜底、不再做任何探测
（`tools/env/env-prepare.sh:107-110`、`:79-80`），本地预存资产命中时完全不联网（`:99-105`）。

**3. 三脚本的边界、幂等与退出码。** 边界各管一段：只判定（`tools/env/env-detect.sh:2`「零副作用，不下载、
不写文件」）→ 只准备（`tools/env/env-prepare.sh:4`「与编译解耦，不含任何编译预热」）→ 只持久化
（`tools/env/env-persist.sh:2-4`），入口按序调（`setup_android_env.sh:24-36`）、② 可跳过（`:25-29`）。退出码就是契约：
判定用 0 / 1 / 2 表达三态（`env-detect.sh:5`、`:64-65`），入口只做**二元决策** —— 0 跳过准备，1 与 2 都去准备
（`setup_android_env.sh:25-29`）；JSON 明细只给人看，不参与分支（`env-detect.sh:50-62`）。幂等是「无条件
调用」的前提：准备命中即跳过（`env-prepare.sh:99-105`）、持久化按 marker 去重（`env-persist.sh:16-26`）。

**4. Gradle zip 为什么预存、为什么不入库。** `env-prepare.sh:99-114` 的优先级是「`tools/gradle/` 预存 →
本机 `$GRADLE_ROOT` 已有 → 固定镜像下载并**回存**」：回存让下一次与 CI 的 `actions/cache`
（`action.yml:93-101`）能命中，省掉重下 130MB；不入库是因为体积 —— `tools/gradle/.gitkeep:1-3` 写明 zip
约 130MB、走 git 会把仓库和克隆一起拖垮，故 `.gitignore:44` 只忽略 `/tools/gradle/*.zip`、留 `.gitkeep` 占位。

**5. ARM64 补充准备与 AAPT2 预热为什么各自剥离。** ARM64 补丁不能并进 `env-prepare.sh`：入口对它是
**无条件调用**的（`setup_android_env.sh:32-33`，「环境已就绪」只跳过 ②），所以「非 aarch64 直接退出 0」
这道守卫得它自己扛 —— `env-prepare-arm64-patches.sh:34-43` 写明：否则会在 x86_64 上装一堆用不上的包，
还把 aarch64 的 aapt2 写进全局 `~/.gradle/gradle.properties`；它的性质仍是幂等补缺（`:18`）。预热则是
「编译动作」不是「环境动作」：要真跑一次 `:app:processDebugResources`、失败只提示不影响后续
（`tools/build/warmup-aapt2.sh:18-21`），留在 setup 里会让「环境就绪」变成「必须先编译一次」，
而 `env-detect.sh` 的 7 项判定里根本没有它。同一支 aapt2 两边配置还相反：本地 `gradle.properties:31`
关掉 daemon（proot 起不来），CI 由 `assemble.sh:58-62` 显式打开。

**6. 版本参数注入与产物命名的衔接。** `assemble.sh:26-33` 算出唯一的 `standardVersion`（`TZ=Asia/Shanghai`；
时间戳取 HEAD 提交时间，见 §二 的 `BUILD_TIME` 行），
`:35-40` 导出、`:43-51` 写 `$GITHUB_OUTPUT`。Gradle 侧只消费其中两个 —— `BRANCHBASE_BUILD_TIME`
（`app/build.gradle.kts:36-37`）与 `BRANCHBASE_GIT_HASH`（`:46-47`）；**必须由脚本注入**是因为配置阶段
不能起外部进程（`gradle.properties:17` 开着配置缓存），`git rev-parse` 会直接打挂它，IDE 直连构建只能
退化成 `unknown`（`app/build.gradle.kts:41-45`）；工程版本号 / 版本码始终直接读文件（`:26-32`）。
这个 `standardVersion` 同时进 `BuildConfig`（`:89-92`）与 APK 文件名（`:185-198`）；publish 阶段
**不重算**版本号，直接用 version / prepare job 的 output（`build-beta.yml` 的 `version` job、`build-release.yml` 的 `prepare` job）—— 所以 tag、APK 名、
发布页里的版本信息永远同源，不会出现「三个地方三个版本」。

---

## 七、流水线节点化：五段 + 矩阵合并打包（2026-11-24）

原先发版是一条 `build` 腿里的 `assembleX` **黑盒**：Kotlin 编译、资源合并、dex、签名、出 APK 全在一起，
失败时只能从一行 `FAILURE:` 猜是哪一段。现在拆成五段（beta 与 release 同一形状）：

| 段 | 做什么 | 交接物 |
|---|---|---|
| `version` / `prepare` | i18n 门禁 + **钉住**版本参数（时间戳 / 短哈希 / standardVersion） | job outputs |
| `core` | Rust 核心 `.so`（`core/**` 未改则命中缓存） | artifact |
| `compile` | 矩阵：`compileXKotlin` + `mergeXResources` + `mergeXJniLibFolders` | Gradle 构建缓存 |
| `package` | 矩阵：`assembleX`（dex / 资源链接 / 签名 / 出 APK） | APK + `signature*.txt` |
| `publish` | 汇总产物 / 发布页 / 代码变更整合 | Release |

**为什么这么拆：**

1. **定位**：编译错与打包错的 annotation 标题分别是 `compile::` / `package::`，不必再猜。
2. **签名材料范围最小化**：release 的 keystore 只在 `package(release)` 注入 ——
   `compile` 节点完全不接触签名材料。`app/build.gradle.kts` 的 release signingConfig 本就是
   「提供 `KEYSTORE_BASE64` 才创建」，所以 `compileReleaseKotlin` 不带 secret 也能跑。
3. **每段单独限时**：compile / package 各自 30 分钟，不会出现「整个 build 40 分钟超时、卡在哪不知道」。
4. **矩阵更完整**：CI 补上 `compileReleaseKotlin`（此前 release 变体只有发正式版时才第一次被编译）。

**三个必须知道的实现约束：**

- **跨 job 的交接靠 artifact 传「编译元数据 + 各模块 build/」**（`compiled-<channel>.tgz`）。
  只传 `app/build` 不够：Gradle 的「这个任务上次跑过」记在**项目级 `.gradle/`** 的
  executionHistory / fileHashes 里，缺了它仍会按 out-of-date 重编。所以 tar 里必须同时有
  `.gradle` 与 `app/build`（以及 `downloader/build` 等模块产物）。
  ⚠️ 这是 1.4.7 实测补上的：第一版只靠 `setup-gradle` 的依赖缓存，`package` 里
  `:app:compileDebugKotlin` 仍重跑（日志里不是 `FROM-CACHE`），墙钟 6m55s → 12m02s。
  `publish` 只下载 `Branchbase-*` / `signature*` / `libbranchbase_core.so`，不会把
  `compiled-*` 中间包也拖下来。
- `mergeXJniLibFolders` 依赖 `.so`，所以 **compile 节点也必须先下载 core 产物**，不能只放在 package。
- 任务名必须真实存在。改任务列表前先 dry-run 一次：
  `./gradlew --dry-run :app:compileXKotlin :app:mergeXResources :app:mergeXJniLibFolders`
  （release 变体同理，`:app:mergeReleaseResources` 等）。

**怎么验证这条流水线**：「测试性发版」—— push 到 `main` 触发 `build-beta.yml`，看五个 job 的
依赖关系与 annotation 标题是否符合预期；正式版再手动 `workflow_dispatch` 跑一次 `build-release.yml`。

---

## 八、发布页（Release）生成契约：完整双语 + 两类引用（2026-11-30）

发布页正文只由 [`tools/build/release-notes.sh`](../../tools/build/release-notes.sh) 生成；
`build-beta.yml` 与 `build-release.yml` 调的是同一支脚本。正式版与 Beta 的差别只有
tag 锚点、附件清单与签名那一行 —— **正文规则完全相同**。

### 8.1 版式：两个区各自完整

| 区 | 顺序 | 内容 |
|---|---|---|
| `## English` | ① 渠道表 ② `### Code change references` ③ `### Changes by type` ④ `### Commit description references` ⑤ `### Contributors` | 对比链接 / 变更范围 / 上一发布 / 变更文件（折叠）/ 类型计数 / 逐条提交（sha 链接 + 英文摘要 + 作者）/ 贡献者 |
| `## 中文（权威）` | ① 渠道表 ② `### 代码变更引用` ③ `### 按类型分组` ④ `### 代码提交描述引用` ⑤ `### 贡献者` | 同上，逐条提交用中文标题 |
| 页尾 | `### Version info / 版本信息` | 由工作流在发布后用 `gh release edit` 追加，双语表头 |

「各自完整」不是把两段并成一段再各翻一半：**英文读者只看上半页**也能拿到对比链接、文件清单与
逐条提交；中文读者同理。中文仍是权威正文，两区由同一份数据生成，不会出现「英文说 3 个提交、
中文说 4 个」。

### 8.2 英文从哪来：提交正文的 `EN:` 行

2026-11-30 起，每个非机器人提交的正文必须有一行：

```
EN: Add spring cover transitions
```

- 脚本取**第一行** `EN:`（大小写不敏感），英文区的逐条提交描述直接引用它；
  中文区仍用提交标题（`%s`），两边不是互译，而是同一件事的两种语言表述。
- **不做机器翻译**。1.2.11 的结论仍然成立：逐条机翻既不可维护也失真；提交作者最清楚
  一句话英文该怎么写，成本只有一行。
- 规则生效日之前的提交无法改写：英文区如实标 `[zh]` 并引用中文标题，**不伪造英文**。
- 确实要让某条旧提交进英文区：在
  [`tools/build/release-en-summaries.tsv`](../../tools/build/release-en-summaries.tsv)
  里按完整 SHA 补一行，脚本会自动读取。**不要为了补一行去 amend / rebase 已推送的历史**
  （仓库的 D11 边界仍然有效）。

### 8.2.1 作者：每条提交后面的 `@名字` + 贡献者

脚本对区间内每条提交解析作者，输出两处：

- 提交行尾：`` - [`af6e696`](…) perf(...) … — @SunsetRNE ``
- 各区末尾：`### Contributors` / `### 贡献者`，按人聚合，带提交数

解析优先级（越靠前越可信）：

| 顺序 | 来源 | 说明 |
|---|---|---|
| 1 | [`tools/build/release-authors.tsv`](../../tools/build/release-authors.tsv) | 邮箱 → `@login` 的显式映射；普通邮箱在这里登记一次即可，邮箱不区分大小写 |
| 2 | `*@users.noreply.github.com` | 邮箱自带用户名（`12345+login@...` → `@login`），**自动**，无需登记 |
| 3 | GitHub API | 发布 workflow 传 `--resolve-authors` + `GITHUB_TOKEN`；只对前两步解析不出来的邮箱调用，按邮箱缓存 |
| 4 | 提交作者名 | 兜底，不带 `@`（例如 API 也查不到的非 GitHub 邮箱） |

新增作者：用 noreply 邮箱的什么都不用做；用普通邮箱的在映射表补一行。**署名以提交的
`author` 为准**，不要用 committer 或伪造的 `--author`。

### 8.3 门禁与失败方式

| 位置 | 命令 | 不合规时 |
|---|---|---|
| CI（`ci.yml` 的 `commit-msg` job） | `tools/build/check-commit-en.sh --since 2026-11-30` | 缺 `EN:` → job 失败（红），在 push / PR 阶段就拦 |
| CI（`ci.yml` 的 `commit-msg` job） | `tools/build/check-commit-signoff.sh --since 2026-12-14` | 带 `Co-Authored-By: …claude` → job 失败（红）；本机提交时由 `.git/hooks/commit-msg` 拦（钩子不入库） |
| CI（`ci.yml` 的 `commit-msg` job） | `tools/build/check-commit-version.sh --since 2026-12-28` | 标题没带版本号或与 `version.properties` 不一致 / `versionCode` 没 +1（跳号没在 §三 那一行写「跳号」）/ `VERSION-NOTES` §二 或 §三 没回写 / 正文没有 ①②③ → job 失败（红）；合并提交不查 |
| 发布（两个 workflow） | `release-notes.sh … --require-en-since 2026-11-30` | 缺 `EN:` → `exit 3`，`publish` 不产出 Release |

三支门禁都只拦「规则生效日之后」的提交；历史提交豁免，避免第一次启用就把整段旧区间判红。
CI 的 `commit-msg` job 必须 `fetch-depth: 0` —— `--since` 要看见当前 ref 上的全部提交。
两支脚本读**同一张补录表**（`tools/build/release-en-summaries.tsv`）：补录之后发布页与 CI
一起放行，不会出现「发布页能过、CI 永久红」。

> 若要把标准提高到「**区间内任何一条提交**没英文摘要就不许发版」，把两个 workflow 的
> `--require-en-since 2026-11-30` 换成 `--require-en` 即可；代价是下一次发布前必须把
> 历史区间（当前 beta 约 84 条、正式版约 113 条）全部补进补录表。默认不这么做：
> 先让结构完整，再逐步补历史。

### 8.4 为什么关掉 GitHub 官方自动说明

`generate_release_notes: true` 生成的那段**只有英文**，`action-gh-release` 会把它追加在
`body_path` 之后，于是发布页尾部出现一块单语英文，正好破坏「完整双语」。现在两个 workflow
都显式设 `generate_release_notes: false`；PR 分组的价值由脚本的提交清单覆盖（本项目多数改动
直接推 `main`，官方那段本来就常常为空）。[`.github/release.yml`](../../.github/release.yml)
保留但**当前不启用**，恢复步骤写在文件头，避免变成「指向不存在机制」的死配置。

### 8.5 本地验证

```bash
# ① 提交说明门禁：应输出 ✅（规则生效日之后没有提交时检查 0 个）
bash tools/build/check-commit-en.sh --since 2026-11-30

# ② 发布页生成器的行为钉子（临时仓库，双区 / EN / 缺 EN / 补录表）
bash tools/build/release-notes-test.sh

# ②b 提交署名门禁：应输出 ✅；行为钉子（临时仓库，干净 / 带署名 / 变体 / 旧提交 / 合并提交）
bash tools/build/check-commit-signoff.sh --since 2026-12-14
bash tools/build/check-commit-signoff-test.sh

# ②c 提交契约版本号门禁：应输出 ✅；行为钉子（临时仓库，合规 / 标题四种 / 没涨 / 回退 / 跳号 / 回写 / 正文 / 合并提交 / 旧提交）
bash tools/build/check-commit-version.sh --since 2026-12-28
bash tools/build/check-commit-version-test.sh

# ③ 正文：应能 grep 到两个区、各三个标题
bash tools/build/release-notes.sh \
  --repo SunsetRNE/Branchbase-Android \
  --tag v9.9.9-test \
  --previous-pattern 'v*' \
  --exclude-substring '-beta' \
  --require-en-since 2026-11-30 \
  --out /tmp/notes.md
grep -n '^## \|^### ' /tmp/notes.md
```

边界：`--max 100` 之后只列前 100 条并在脚注写剩余数量；变更文件只列 25 个最大的（折叠）；
首次发布没有上一个标签时退回「最近 N 个提交」；fork 使用自己的 `--require-en-since` 起点。

### 8.6 时间基准：UTC+8（2026-11-30）

所有工作流与发布脚本里的「某日」一律按 **UTC+8**，不跟随 runner（默认 UTC）或提交者本地时区：

| 位置 | 做法 |
|---|---|
| 四个 workflow（build / beta / ci / pages） | 顶层 `env: TZ: Asia/Shanghai` |
| 版本时间戳 / 构建时间 | `tools/build/assemble.sh` 的 `TZ=Asia/Shanghai date`；Gradle 侧 `ZoneId.of("Asia/Shanghai")` |
| 提交日期截止线（`--require-en-since` / `check-commit-en.sh --since`） | `git … --date=format-local:%Y-%m-%d` + `TZ=Asia/Shanghai`，**不用 `%cs`**（`%cs` 是提交者本地时区） |
| 发布页里的版本信息 | 直接复用上面的 `buildTime`，不另算一次 |

**为什么**：runner 是 UTC，作者可能在任何时区。同一个「+08:00 凌晨」的提交，在 UTC 或提交者本地时区
可能还是前一天 —— 不统一基准，EN 门禁与发布门禁会对同一条提交给出不同结论。

**复用**：脚本里默认 `TZ=Asia/Shanghai`，其他项目可用 `RELEASE_TZ` 覆盖。`Asia/Shanghai`
需要 tzdata；精简容器（本项目本地 proot 就没有）里 `date +%z` 不会是 `+0800`，脚本会退回
POSIX 的 `TZ=UTC-8`（符号相反：UTC-8 就是 UTC+08:00），**不会静默变成 UTC**。workflow 里的
版本时间戳直接用 `TZ=UTC-8`，不依赖 runner 是否装了 tzdata。

**钉子**：`tools/build/release-notes-test.sh` 第 ⑦ 段用一个
`2026-11-29T20:00:00-05:00`（= +08:00 的 11-30 09:00）且缺 `EN:` 的提交，验证两支脚本都按
UTC+8 把它算进 2026-11-30 的截止线。

### 8.7 复用：哪些是机制，哪些是项目策略

这套规则里有一半可以直接搬走，另一半是 Branchbase 自己的产品决定。分清楚再抽：

| 类别 | 内容 | 复用方式 |
|---|---|---|
| **机制**（通用） | 双区完整结构；`EN:` 摘要来源与「不机翻」；`--en-map` 补录；作者解析（映射表 > noreply > API > 作者名）；类型分组；贡献者聚合；UTC+8 基准；`commit-msg` 门禁；临时仓库行为钉子 | 原样复用 |
| **策略**（每个项目不同） | tag 命名与上一个 tag 的匹配规则；渠道表；文档 / 许可证链接；版本号体系与构建时间；发布页标题与签名行；`--max` / 文件清单上限 | 抽成配置或调用参数 |

**当前已经抽出来的接口**：

- `--root <repo-dir>`：脚本默认在自己所在仓库跑；composite action 里传
  `--root "$GITHUB_WORKSPACE"` 就能对调用方仓库工作。
- `RELEASE_TZ`：时间基准，默认 `Asia/Shanghai`。
- tag 规则、`--en-map`、`--author-map`、`--max` 都已是参数。
- `--channels-registry <variants.json>`：发布页渠道表的数据源（默认
  `tools/build/variants.json`）。渠道表由 `variant-matrix.py --target channels` 生成，
  脚本里不再手写行 —— 复用时要连 `variant-matrix.py` 与注册表一起带走。
- 还没抽的：文档 / 许可证链接、发布页标题、签名行、双语小节标题。

**推荐的三种落地形态**：

1. **少量项目（2–3 个）**：直接复制 `tools/build/release-notes*.sh` 与两个 TSV 模板，再加一份
   `release-kit.conf`（shell 变量：渠道表 / 链接 / 标题 / 时区）；成本最低，但升级要手动同步。
2. **多项目（推荐）**：独立 `release-kit` 仓库 + **composite GitHub Action**：
   ```
   release-kit/
     action.yml                 # inputs: root / repo / tag / previous-pattern / config / token
     scripts/release-notes.sh
     scripts/check-commit-en.sh
     scripts/release-notes-test.sh
     templates/release-authors.tsv
     templates/release-en-summaries.tsv
     docs/RULES.md
   ```
   调用方只写一个 step：
   ```yaml
   - uses: SunsetRNE/release-kit@v1
     with:
       tag: v${{ needs.prepare.outputs.versionName }}
       previous-pattern: 'v*'
       config: .release-kit.yml
       token: ${{ github.token }}
   ```
   脚本统一从 `$GITHUB_WORKSPACE` 读调用方仓库（`--root`），配置只放策略（渠道表 / 链接 / 标题）。
3. **模板仓库**：`gh repo create --template` 生成一套 `tools/build/` 与 workflow 骨架；适合新项目
   起步，不适合已有多项目的持续升级。

**不要长期在各项目里各存一份脚本**：`EN:` 门禁、UTC+8、作者解析这些一旦分叉，发布页就会
出现「这个仓库是双语、那个仓库是半截中文」的漂移。抽成 action 或至少抽成一个共享目录，比复制安全。

---

## 九、构建耗时观测与编译块粒度（2026-11-30）

目标：**一眼看出哪个节点慢**，而不是点开每个节点读日志、手动对时间。

### 9.1 节点级：`timing` job + `$GITHUB_STEP_SUMMARY`

两个发布 workflow 末尾都有 `timing` job（`if: always()`）：

- [`tools/build/ci-timing-report.py`](../../tools/build/ci-timing-report.py) 调
  `GET /repos/{repo}/actions/runs/{run_id}/jobs`，按**运行时长**排序；
- 写到 run 首页的 Summary（`$GITHUB_STEP_SUMMARY`），字段：
  `节点 / 排队 / 运行 / 结论 / 占墙钟`（条形长度相对最慢节点）；
- 排队 = 创建到开始（runner 调度），运行 = 开始到结束；最慢节点单独点名；
- 它是**观测不是门禁**：API 抖动或没 token 只打印提示，不让发布变红。

这样不用展开节点：run 首页直接看到「`compile (release)` 6m28s、`package (release)` 20s」，
以及谁在排队等 runner。

### 9.2 任务级：Gradle `--profile` / build scan

节点级只能回答「哪个 job 慢」；要知道「哪个 Gradle task 慢」，在对应 step 加
`--profile`（产出 `build/reports/profile/*.html`）并作为 artifact 上传，或接 build scan。
**不要**为了看 task 耗时把每个 task 拆成一个 CI job —— 那会把 9.3 的固定开销乘上 task 数。

### 9.3 编译块：按 variant × stage 拆，不按 module 拆

当前矩阵已经是「一个 variant 一个 Gradle 进程」：

| 段 | 粒度 | 为什么 |
|---|---|---|
| `compile` | 5 个 channel（release / debug / dev / trial / perfBeta） | 每个 job 只编一个变体，峰值内存回到单变体水平（2026-11-24 的 OOM 教训） |
| `package` | 同上 | dex / 资源链接 / 签名 / 出 APK 各自独立，失败隔离 |
| `core` | 单独 Rust job | 产出 `.so` artifact，Kotlin 侧不重复编 Rust |

**不建议**再按 module 拆成独立 job（`:app` / `:translate` / `:downloader` / …），原因：

1. **固定开销乘法**：每个 job 都要 checkout + setup JDK/Gradle + 配置；5 个 module × 5 个
   channel = 25 个 job，配置开销很可能大于并行收益。
2. **Gradle 的增量状态是项目级的**：execution history / fileHashes 记在项目 `.gradle/`，
   跨 job 拆 module 后要么丢增量、要么合并多份 `.gradle`（现在的 `compiled-<channel>.tgz`
   已经必须带 `.gradle` + 各模块 `build/`，再拆会更脆）。
3. **`:app` 依赖所有 module**：拆了 module job，package 仍要等全部产物，链路没变短，
   只是多了 artifact 上传/下载。
4. **调试变难**：跨 module 的编译错误会从「一个 job 的日志」变成「多个 job 的 artifact 对不上」。

**什么时候才值得拆**：某个节点**持续** > 10 分钟且能独立构建/缓存；或内存是硬约束；
或一个模块的失败/重跑频率远高于其它。拆分顺序是**按依赖层**（叶子库一组、`:app` 一组）
或**按 stage**（compile / package / sign），不是「一个 module 一个节点」。

**配置维度**（channel / build type）已经是矩阵；不要把「配置」再单独做成一个 job，
除非它是共享产物（如 `prepare` 的版本参数）。

### 9.4 代价清单

拆得越细，墙钟不一定越短，但以下成本一定上升：

- runner 分钟数（每个 job 的固定开销）；
- artifact 上传/下载（APK、`compiled-*.tgz`、`.so`）；
- 缓存碎片化（每个 job 的 Gradle 缓存命中率下降）；
- 失败定位成本（跨 job 的产物/元数据不一致）。

所以顺序是：**先加 `timing` 报表 → 找到持续最慢的节点 → 只拆那一个**，而不是先拆后量。

### 9.5 实验：拆节点的 `compile-lab.yml`（2026-12-14）

§9.3 的结论是「按 variant × stage 拆，不按 module 拆」。2026-12-14 加了一条**实验性、非发布**的流水线
`.github/workflows/compile-lab.yml`（手动触发或 push 到 `lab/**`；**push `main` 不跑它**），
把「编译 → 打包」拆成四波，量「再拆细会怎样」，不预设结论：

| 波 | 节点 | 做什么 |
|---|---|---|
| 1 | `1 meta` / `1 core` / `1 mod dbg` / `1 mod rel` | 版本参数 / Rust `.so` / 库模块层（每 build type **一个**节点，任务清单从 `settings.gradle.kts` 推导） |
| 2 | `2 int <变体>` | 集成：只编 `:app`（模块产物已就位，库任务应 `UP-TO-DATE`） |
| 3 | `3 pkg <变体>` | 打包：dex / R8 / 资源链接 / 签名 / 出 APK（最重的一段，单独成节点） |
| 4 | `4 verify` | 尾部：apk-stats / mapping 在场 / 耗时报表（失败只重跑这一段，不重跑 R8） |

- 交接物仍是 `.gradle` + 各模块 `build/` 的 tar（`tools/build/pack-build-state.sh`），与现行 compile → package 同一套；
  节点体抽成复合动作 `.github/actions/lab-node`（还原交接物 → 备环境 → 下载 `.so` → Gradle → 打包上传）。
- 它**不发版、不碰 `beta` 分支、不用 secret**：`release` 变体只做无签名打包。
- **图上好点**（手机网页）的三条约束 —— GitHub 的图按宽度自适应缩放，列越多、名字越长，节点越小，
  「拆节点」与「图上好点」本来冲突：① 列数压到 4（meta / core / mod 互不依赖，放同一波）；② 不用矩阵，
  每个变体是独立 job、名字短而唯一（`3 pkg perf`）；③ 没有破坏性动作。代价是变体子集要手写 `if:`。
- **已踩到的四个坑**（试跑实测）：
  - 本地 action 要先 `actions/checkout@v5`（`uses: ./…` 相对**工作区**解析，不能只写在复合动作里面）；
  - 新 job id 没有历史缓存 —— setup-gradle 的缓存键带 job id，非默认分支又只读 —— 两条模块层节点同时冷缓存下依赖时
    Maven Central 回 **429 Too Many Requests**。**拆节点会把「第一次冷启动」乘以节点数**，这是拆细的真实代价之一；
    `lab-node` 现在只对「看着像网络 / 依赖下载」的失败重试（最多两次）；
  - 模块层不能用库模块的 `assemble<BT>`：`:app` 的 `.so` 打包护栏按**任务名**判断「这次是不是要出 APK」
    （`app/build.gradle.kts` 的 `requestsApkPackaging`，任何 `assemble*` 都命中），模块层节点手里没有 `.so` →
    配置期直接报错。模块层只编 `compile<BT>Kotlin`，库模块的 jar / 资源 / manifest 由集成节点顺手做完；
  - 两处粗心：交接物输出目录要先建（没有 `restore` 的节点没人建 `/tmp/node`）；任务名大小写要写对
    （`compilereleaseKotlin` 被 Gradle 的大小写不敏感匹配救回来一次，但不该留）。
- **首轮实测**（`lab/compile-lab` 分支试跑，versionCode 534，debug + perfBeta，新 job id 冷缓存）：
  整轮 **8m35s** —— `1 meta` 9s ｜ `1 core` 59s ｜ `1 mod dbg` 1m17s ｜ `1 mod rel` 1m11s ｜ `2 int dbg` 2m17s ｜
  `2 int perf` 2m47s ｜ `3 pkg dbg` 2m12s ｜ `3 pkg perf` 4m03s ｜ `4 verify` 24s。
  对照 533 Build Beta 同样两条腿的关键路径（version 9s → core 43s → compile 约 3m03s → package-perf 4m34s → publish-perf 8s）
  约 8m46s：**拆细没有让墙钟变短**（多出三段 job 启动 + tar 交接；`core` 与模块层并行抵掉一部分），
  换来的是失败隔离（`3 pkg` / `4 verify` 单独重跑，不重跑上游）和图上好点。
- **R8 变体的打包腿里有一道从没记过的 `lintVital`，已挪出关键路径**（2026-12-14 实测 → versionCode 536 处理）：
  `assembleStandardPerfBeta` / `assembleStandardRelease` 会带上 `lintVital<变体>`（AGP 默认 `lint.checkReleaseBuilds = true`），
  debug / dev / trial 不带。实测 lab 的 `3 pkg perf` 里约 2 分钟（`lintVitalAnalyzeStandardPerfBeta` 56s +
  `lintVitalStandardPerfBeta` 31s + 库模块的 `lintVitalAnalyzeRelease` 30s）；**发版 workflow 的 `package-perf` 腿同样有**
  （Beta 534：81s + 41s + 30s + 13s ≈ 2.7 分钟）。仓库里没有任何 lint 配置（无 `lint { }`、无 baseline、CI 无 lint job），
  所以它原本是唯一一道 lint 门禁，而且只挂在发版路径上。
  **处理**（versionCode 536 / 537）：打包腿用 `-x lintVital<变体>` 排除它（`-x` 同时排除它独占的分析任务）；两条发版 workflow
  各加一个 `lint-gate` job 显式跑同一条任务（beta：`lintVitalStandardPerfBeta`；正式版：`lintVitalStandardRelease` +
  `lintVitalStandardPerfBeta`），与 compile / package 并行。**只有 `publish` 等它**（536 时 `package-perf` 也等，实测
  lint-gate 231s 比 compile·perfBeta 的 160s 慢，等它多花约 70s；537 起打包腿不等）—— **门禁语义不变**（lint 红 → 不发版），
  lint 真正出了关键路径。
  实测（Beta 536，run 49163027511）：lint-gate 231s；package-perf 217s、255 个任务、无任何 lintVital（535 带 lint 时 371s）；
  整条 run 480s（535：643s，且 535 当时与一轮 lab 并行跑，负载不同，只作参考）。lab 独立腿 `2 lint perf` 288s / 298s
  （冷 / 热编译缓存差不多：这段耗时主要是 lint 分析本身要的编译与扫描，不是缓存冷不冷）。
  ⚠️ 先试的是 `lint { checkReleaseBuilds = false }`：**不行** —— AGP 那样根本不创建 `lintVital<变体>` 任务
  （lab 实测：`task 'lintVitalStandardPerfBeta' not found in project ':app'`），独立 job 没东西可跑。构建逻辑保持默认。
- **发版 workflow 换成波次图**（versionCode 538，用户裁决「Compile Lab 合进 Beta 和正式版」）：`build-beta.yml` 的节点改成
  `1 meta` / `1 core` / `1 mod dbg` / `1 mod rel` / `1 lint` → `2 int ×4` → `3 pkg ×4` → `4 publish`，与 compile-lab 同一套。
  三处与 lab 不同、是有意的：① 门禁（apk-stats / 签名 / mapping）留在每条 pkg 腿里，不另加 `verify` 节点（省 30–60s）；
  ② 两段式发布合成一段 —— 4 个 APK 一次发，不再有 `package-perf` / `publish-perf`；③ `1 meta` 仍是 i18n 门禁排最前，
  mod / lint 都等它。`modLayer`（R8 变体 `rel`、其余 `dbg`）由 `variant-matrix.py` 生成，int 腿按它取模块层交接物，
  不在 YAML 里手写变体名；两个模块层 tgz 都带项目级 `.gradle`，**不能叠着解包**（会互相覆盖执行历史）。
  换图前的原样副本留在 `build-beta-legacy.yml`（仅 workflow_dispatch），新图连续绿 2–3 次后删。
  **实测**（同一提交 `bf323d8` 连跑两次，run 49167535019 attempt 1 / 2）：首轮 541s（`1 lint` 196s、`2 int` 156–184s、
  `3 pkg perfBeta` 215s、`4 publish` 33s），4 个 APK + 签名一次发布；重跑 `2 int` 72–89s（`:app` 的 ksp + compile 命中缓存）、
  `3 pkg perfBeta` 64s、`1 lint` 64s，关键路径约 4 分钟 —— 535 的时间戳改动让「同一提交重跑」快了一倍左右，
  换一个提交仍要从头编译。首轮墙钟与换图前同一档（480–586s）：换图买的是直观与隔离，不是速度。
  正式版 `build-release.yml` 在 Beta 连续两轮绿之后照搬（versionCode 539）：同样加模块层、int 腿取模块层交接物、
  `1 lint` 跑 release 与 perfBeta 两条；正式版特有的 keystore 注入 / 签名文件 / 源码包 / 改动记录一律没动。
  它要正式密钥、只能手动触发，**这次只做了静态校验**，第一次正式发版才算实跑；回退副本 `build-release-legacy.yml`
  留到那次之后删。
- **门禁节点 `4 verify` + CI 按波次拆 + lab 停掉 push 触发**（versionCode 540，用户裁决三项一起做）：
  ① Beta / 正式版新增 `4 verify`：apk-stats（体积 / 类数 / baseline + R8 断言）、mapping 在场、签名指纹现算
  从每条 pkg 腿挪到这里，逻辑共用 `tools/build/verify-apks.sh`（变体清单 / apkSuffix / signatureProbe 都取自注册表；
  找不到 apksigner 时用 sdkmanager 现装 build-tools）。`publish` 改名 `5 publish` 并等 verify。门禁口径不变，
  门禁红只重跑这一段、不必重跑 R8。
  ② `ci.yml` 同一套波次：`1 changes` / `1 i18n` / `1 commit-msg` / `1 mod dbg` / `1 mod rel` → `2 int debug` +
  `2 int <渠道> ×4` → `3 test`（单测单独一波）；`2 int debug` 与 `3 test` 的版本参数按提交派生，两次 Gradle 调用里
  BuildConfig 逐字相同，test 段不必重编 `:app`。代价：CI 关键路径比拆之前长约 1–1.5 分钟。
  ③ `compile-lab.yml` 不再对 `lab/**` 的 push 自动跑，只留手动触发。
- **正式版波次图第一次实跑红了两处（v2.2.0，run 49332454559）→ versionCode 589 修**：
  ① `1 lint`：正式版的 lint 门禁一次 Gradle 调用跑三条 `lintVital<变体>`（standardRelease / standardPerfBeta / onnxRelease），
     三个 `:app:compile<变体>Kotlin` 在同一个 Kotlin daemon（`kotlin.daemon.jvmargs=-Xmx2048m`）里并发，
     `compileStandardPerfBetaKotlin` 报 `OutOfMemoryError: GC overhead limit exceeded`（另两个编译完成）。
     Beta 的 `1 lint` 只跑 perfBeta 一条、每次 push 都绿，所以这条只在正式版暴露。改为矩阵三条各占一个 job
     （`1 lint · <变体>`），内存画像与 Beta 完全一致；`publish` / `timing` 的 `needs: lint-gate` 仍等三条全绿，门禁语义不变。
  ② `4 verify`：`upload-artifact@v7` 的 `archive: false` 只收**单个**文件，`dist/signature*.txt` 同时命中
     `signature.txt` + `signature-beta.txt` 被直接判错（`only a single file can be uploaded`）。Beta 只有
     `signature-beta.txt` 一个所以不暴露。拆成两步各传一个文件，artifact 名仍是文件名，`5 publish` 的
     `pattern: 'signature*'` 不用改。
  其余节点（`2 int` ×7 / `3 pkg` ×7 / `4 verify` 的 apk-stats 与签名核对）全部通过；`5 publish` 被 lint 红拦住未执行，
  tag `v2.2.0` 未创建。回退副本 `build-release-legacy.yml` 仍是 539 的原样内容（lint 门禁同样是一条调用跑两条变体），未动。

---

## 十、变体注册表与未来安装包（2026-11-30，铺路）

目标：以后加一个安装包（新渠道 / 新 edition / 带差异模块）时，**只改变体注册表与 Gradle 配置，
不改两个发版 workflow 的矩阵**。

> 已落地的一条 edition 线：**本地机器翻译三 edition**（B1 变体骨架，`edition` flavor 维度 + 注册表
> `gradleVariant`），正文在 [`local-translation-editions-design.md`](local-translation-editions-design.md)。

### 10.1 单一真源：`tools/build/variants.json`

当前 7 个变体（standard × 5 个 build type + `onnx` × {release, debug}，versionCode 547 起）已经收进
[`tools/build/variants.json`](../../tools/build/variants.json)：

```json
{
  "id": "release",
  "channel": "stable",
  "edition": "standard",
  "buildType": "release",
  "gradleVariant": "standardRelease",
  "outputSubdir": "standard/release",
  "applicationId": "com.branchbase",
  "signing": "release",
  "apkSuffix": "",
  "publish": { "stable": true, "beta": false },
  "workflows": ["stable"],
  "signatureProbe": "release",
  "modules": [":editor", ":translate", ":downloader", ":imageviewer", ":theme-api",
              ":ui-kit", ":feature-browse", ":core-json", ":joblogs", ":messages"],
  "engine": "rust-core"
}
```

| 字段 | 用途 |
|---|---|
| `id` | 注册表主键；发版 workflow 的 `--only` / `--exclude` 与 `matrix.id` 判断都用它。**不是任务词干**（B1 起任务词干用 `gradleVariant`） |
| `gradleVariant` | 真实 Gradle 变体名（缺省 = `id`），任务词干：`compile<GradleVariant>Kotlin` / `assemble<GradleVariant>`。五条 standard 变体是 `standardRelease` / `standardDebug` / `standardDev` / `standardTrial` / `standardPerfBeta`；`--check` 校验它是字母开头的字母数字。它也是 R8 mapping 的输出目录名（`app/build/outputs/mapping/<gradleVariant>/mapping.txt`），package 腿按它取 mapping |
| `channel` | 人读渠道（stable / beta / dev / test / perf） |
| `edition` | 产品版本（standard / onnx / mlkit …）；必须在顶层 `editions` 里（`--check` 会拦）。它也决定 APK 名里的 edition 段与 `<edition>/<buildType>` 输出目录 |
| `buildType` | debug / release / dev / trial / perfBeta；它也进 compile / package 矩阵条目（versionCode 547 起），workflow 按它判断这条腿开没开 R8（`lintVital` 排除、mapping 归档、`4 verify` 的 R8 断言），不手写变体 id |
| `outputSubdir` | APK 输出目录（`app/build/outputs/apk/<outputSubdir>`）；B1 起有 edition flavor，形如 `standard/release`（`<edition>/<buildType>`） |
| `applicationId` | 包名；同包名必须同签名（注册表校验会拦） |
| `signing` | 签名组：release / beta / enterprise…；workflow 据此注入 secrets |
| `apkSuffix` | APK 名后缀（`""` / `-debug` / `-dev` / `-test` / `-perfBeta`）；后面还跟着顶层 `abi` 段 |
| `abi`（顶层） | APK 的 CPU ABI 段（`arm64-v8a`）：APK 名 `Branchbase-<标准版本号><apkSuffix>-<abi>.apk` 的最后一段；`app/build.gradle.kts` 的 `outputFileName`、发布附件清单、`4 verify` 的产物定位与 ABI 真实性核对读同一份（versionCode 544） |
| `publish` | 是否进正式版 / Beta 发布页 |
| `workflows` | 哪些发版 workflow 会编它（`release` 只进正式版；其余进稳定 + Beta） |
| `signatureProbe` | 哪个变体负责生成签名指纹文件（`release` / `beta` / 空）；避免同签名组多条腿重复上传同名文件 |
| `modules` | 该变体包含的 Gradle 模块（未来条件依赖的清单） |
| `engine` | 引擎实现；目前只有 `rust-core` |
| `localMt` | 可选：端侧翻译引擎（`none` / `onnx-opus` / `mlkit`）；`--check` 只校验取值 |

`tools/build/variant-matrix.py` 从它生成 GitHub Actions 矩阵：

```bash
python3 tools/build/variant-matrix.py --check
python3 tools/build/variant-matrix.py --target compile --workflow stable   # 7 个（onnx 的两条也在：onnxDebug 两个 workflow 都跑）
python3 tools/build/variant-matrix.py --target compile --workflow beta     # 5 个
python3 tools/build/variant-matrix.py --target package --workflow beta
python3 tools/build/variant-matrix.py --target publish --release beta
python3 tools/build/variant-matrix.py --target publish --release stable --format files \
  --standard-version "$S" --version-name "$V"   # 发布附件清单，一行一个
python3 tools/build/variant-matrix.py --target channels --lang zh          # 发布页渠道表
```

输出是标准的 `{"include":[...]}`（`--format files` 除外：一行一个附件路径，
直接喂给 `action-gh-release` 的 `files:`），可直接喂给
`strategy.matrix: ${{ fromJSON(...) }}`。CI 的 `commit-msg` job 已加 `--check`，
加变体时字段漏了 / 包名签名冲突 / 渠道缺目录 / 签名附件缺映射都会当场红。

**发布页配置**（顶层，和 `variants` 同级；2026-12-04 起）：

| 字段 | 用途 |
|---|---|
| `channels` | 渠道目录：`label` / `signing` / `notes`（各含 `en` / `zh`）+ `releaseNotes`。渠道表按注册表顺序出表，`releaseNotes=false` 的渠道（如 `perf`）不上表；**同一渠道的同一 edition** 的变体必须同 `applicationId` / `signing`（一行只能写一个包名；versionCode 547 起校验键带 edition）。渠道表加 Edition 列是 B5 收口的事 |
| `editions` | edition 目录：`label` / `notes`（各含 `en` / `zh`）；每条变体的 `edition` 必须在里面（versionCode 547 起） |
| `signatureFiles` | `{发布页: {签名探针: 路径}}`。正式版发 `signature.txt` + `signature-beta.txt`，Beta 发 `verify/signature.txt`（beta 分支上提交的就是这个路径） |
| `sourceArchive` | `{发布页: 文件名模板}`，模板含 `{versionName}`；没有该键 = 该发布页不带源码包（当前只有正式版带） |

### 10.2 workflow 的最终形状

```text
prepare/version ──┬─► matrix 输出 compileMatrix / packageMatrix / publishMatrix / publishFiles
                  ├─► core（Rust .so）
                  └─► compile[fromJSON(compileMatrix)]
                          └─► package[fromJSON(packageMatrix)]
                                  └─► publish（files: 用 publishFiles；发布页渠道表读注册表）
                                          └─► timing（节点耗时汇总）
```

**Phase 1（已落地）**：`compile` / `package` 的 `matrix.include` 已换成
`fromJSON(needs.prepare.outputs.compileMatrix / packageMatrix)`；矩阵由注册表生成，
`compiled-<id>.tgz` 与 APK 名保持原样。`signatureProbe` 决定哪条腿生成签名指纹文件
（内容：头部说明 + 探针变体的 key=value + 同一签名组的全部 APK，见 `tools/build/verify-apks.sh`；versionCode 545 起），
`outputSubdir` 决定 APK 输出目录（flavor 变体用 `standard/release` 这种子目录）。
**Phase 2（已落地，2026-12-04 / versionCode 426）**：
- `prepare`（Beta 是 `version`）多输出一份 `publishFiles`，由
  `variant-matrix.py --target publish --release stable|beta --format files` 生成 ——
  APK 名 `Branchbase-<标准版本号><apkSuffix>-<abi>.apk`，随后是 `signatureFiles` 里的签名指纹，
  最后是 `sourceArchive` 里的源码包（只有正式版）。`publish` 的 `files:` 直接用它，
  不再手写行。
- 发布前多一道「核对发布附件」：逐个 `test -s`。`fail_on_unmatched_files` 要到发布页
  已经建出来之后才失败，这一道会先拦住、连发布页都不会建。
- 附件数核对不再写死 8 / 5，期望值 = `publishFiles` 的行数。
- 发布页渠道表由 `--target channels --lang en|zh` 生成，`release-notes.sh` 通过
  `--channels-registry` 读注册表（正文其余部分逐字节不变）。
- 现在加一个变体：Gradle 加变体 + 注册表加条目（`publish` / `signatureProbe` 决定它进哪个
  发布页、发不发签名文件）即可，两个 workflow 不用改。

### 10.3 Gradle 侧怎么承载“差异模块”

按差异的性质选，不要一律上 flavor：

| 差异 | 推荐做法 | 代价 |
|---|---|---|
| 只是包名 / 签名 / 标签 / 版本后缀 | 继续用 **build type**（现状） | 无 |
| 少量 edition，功能模块不同 | **product flavor**（`edition` 维度）+ flavor 专属依赖：`"enterpriseImplementation"(project(":feature-enterprise"))`；source set 放 manifest / res | 变体数 = edition × buildType，需要矩阵只列有意义的组合 |
| edition 差异很大（独立入口 / 不同权限 / 不同发布节奏） | **独立 app 模块**（`:app`、`:appEnterprise`）共享 `:feature-*` 与 `:core`，用 convention plugin 复用配置 | 多一个 app 壳；但边界最干净 |
| 按需下发某个功能（Play 动态交付） | **dynamic feature module** | 只适合 AAB/Play；本项目用 GitHub Releases 直接发 APK，需 bundletool 生成多 APK，不建议 |

**关键**：`modules` 列表是给人看的清单，真正的依赖关系仍写在 Gradle（`enterpriseImplementation` 等）。
CI 不需要为每个模块单开 job：编 `:app` 的变体时，Gradle 会按依赖把该变体包含的模块一起编。
只有模块**独立测试**才值得单独跑（并且只跑一次，不按变体重复）。

### 10.4 不要做的事

- **不要一个变体一个 workflow**：矩阵 + 注册表足够；每加一个包复制一份 YAML 必然分叉。
- **不要按 module 拆 CI job**：见 §9.3（固定开销、`.gradle` 增量、`:app` 依赖所有模块）。
- **不要用 flavor 把 channel × edition × buildType 全乘开**：只列真实存在的组合；
  注册表就是“只列有意义组合”的地方。
- **不要把签名/包名差异散落在 `if:` 里**：用 `signing` / `applicationId` 字段，workflow 只做映射。
- **不要用 dynamic feature 解决“不同安装包”**：那是 Play 的交付模型，不是 GitHub APK 的。

### 10.5 添加一个变体的检查清单

1. Gradle：加 build type / flavor / 独立 app 模块，确认 `assemble<GradleVariant>` 能出 APK；
2. 注册表：加一条 `variants.json`，填 `id / gradleVariant / applicationId / signing / apkSuffix / outputSubdir / publish / workflows / signatureProbe / modules`；
3. 跑 `python3 tools/build/variant-matrix.py --check`；
4. 跑 `python3 tools/build/variant-matrix.py --target compile|package|publish`，确认条目数；
5. 如果签名组是新的：在 workflow 里补该组的 secrets 映射（不要动态拼 secret 名），
   并在 `signatureFiles` 里补「发布页 → 新签名组 → 附件路径」；
6. 如果渠道是新的：在 `channels` 里补 `label` / `signing` / `notes`（双语）与 `releaseNotes`；
   发布页渠道表与附件清单会自动跟着变（Phase 2 之后不再手工补 §8.7 的清单）。
   注意 `apkSuffix` 与 `app/build.gradle.kts` 里 `outputFileName` 的后缀映射要一致（ABI 段则两边都读注册表顶层的 `abi`，不用手抄）。

### 10.6 已定的 edition 方向（2026-11-30）

先把五件事分到不同维度，避免把它们都做成 flavor 后乘爆：

| 需求 | 维度 | 推荐承载 | 关键点 |
|---|---|---|---|
| **标准** | edition | 现有 `:app`（standard） | 不动；作为其它 edition 的基线 |
| **企业** | edition | `:app` + flavor `enterprise` + `:feature-enterprise` | 同壳、加模块；MDM/AppConfig、审计、策略走能力接口，不在 UI 里散 `if (enterprise)` |
| **最小轻量** | edition + UI shell | **独立 app 模块 `:appLite`**，共享 `:feature-browse` / `:core` | 以可访问为准：大触控、高对比、TalkBack 语义、减少动效、去掉编辑器/下载/Git/翻译等重功能；UI 差异大到不适合用 flavor 塞回 `:app`。抽取边界、lite 能力范围与 B1–B7 批次见 [`feature-browse-extraction.md`](feature-browse-extraction.md)（434） |
| **自定义功能扩展** | customer profile | 一个 `custom` edition + `config/customers/<id>.json` + `-Pcustomer=<id>` | 不是“每个客户一个 flavor”；客户差异是**参数**（功能开关 / UI 参数 / 品牌），由生成代码或资源注入 |
| **UI 主题更换** | theme module | `:theme-api` + `:theme-*` 或 flavor 资源覆盖 | 主题是“怎么显示”，不是 edition；默认每个 edition 一套主题，只有需要独立 APK 的品牌才拆 theme 维度 |
| **入口落点（可选）** | edition（模块集合） | 常驻的能力本体模块 + 可选的落点模块 | 本体常驻、落点可选；壳不 import 落点模块的任何类型，落点由注册表解析；落点模块缺席时回到默认落点，且不留开关 |

**三条边界**：

1. **edition 决定“有哪些功能”**（编译期模块集合）；theme 决定“长什么样”；customer 决定“参数值”。
   三者不要混成一个 flavor 维度。
2. **lite 不走 `:app` 的 flavor**：它的导航、可访问性、屏幕集合都和标准版不同，塞进 `:app` 会变成
   满屏 `if (lite)`。独立 `:appLite` + 共享 feature 模块更干净。
3. **custom 不按客户乘 channel**：一个 `customRelease` 变体，靠 `-Pcustomer` 生成不同 APK；
   注册表里用 `id` 区分客户（`customReleaseAcme`），`gradleVariant` 仍指向 `customRelease`。

**落点模块**：一个能力可以「本体常驻 + 落点可选」—— 不带落点模块的 edition 里能力回到默认落点，
不留入口也不留开关；接法（接口 + 运行时注册 / 变体源集 / edition flavor 的变体依赖）待定，
基线见 [`modules-design.md`](modules-design.md) §0。

**注册表未来要加的字段**（当前 5 个 standard 变体不需要）：

| 字段 | 用途 |
|---|---|
| `theme` | 该变体默认主题（`standard` / `enterprise` / `lite` / 品牌名） |
| `appModule` | 该变体的 app 模块；默认 `:app`，lite 用 `:appLite`（compile/package 的 `:app:` 前缀与 APK 路径跟着换） |
| `gradleArgs` | 额外 Gradle 参数（如 `-Pcustomer=acme`），矩阵生成时拼成空格串 |
| `customer` / `uiProfile` | 自定义客户的标识与 UI 参数档（生成 `UiProfile` 用） |

> `gradleVariant` 原先也在这张表里，**B1 已加进注册表**（字段说明见 §10.1）：任务词干取它，缺省 = `id`。

**矩阵策略**：注册表是**白名单**，只列真实组合——标准 5 个 channel；企业 / 轻量各 stable + Beta；
custom 按客户数；theme 只有“需要独立 APK”时才加变体。不要用 Cartesian product 自动展开。

**外部环境依赖**（决定现在能不能验收）：

| 能力 | 需要企业账号 / 环境？ |
|---|---|
| 企业包名 / 签名 / 独立 APK / 空 `:feature-enterprise` | 不需要；普通 GitHub 账号即可编译 |
| MDM / AppConfig / 策略下发 | 需要 MDM 测试环境（可先用本地 mock） |
| 企业 SSO（SAML / OIDC） | 需要 IdP（可本地 Keycloak） |
| GitHub Enterprise Server（GHES）适配 | 需要一台 GHES 或对应 mock；现有 Rust/JNI 接口已带 `host` |
| 企业客户验收 | 需要真实客户 |

**建议落地顺序**：有真实企业客户/环境时，企业优先（同壳、风险最低）；**没有就后置**，先做
轻量（无外部账号、可访问性目标明确）或主题资源覆盖（最小验证）；custom 至少需要一个示例
profile。企业不是必做项：注册表是 allowlist，等有客户再加一条即可，不会因为现在不做而返工。
每一步只加一条注册表条目，跑一次矩阵 + 一次 CI dry-run。

### 10.7 accessible UI profile（实验，2026-11-30）

这是「以可访问为准」的第一刀，**不改默认产物**：

```bash
./gradlew assembleDebug -PuiProfile=accessible   # 默认 standard
```

| 项 | 内容 |
|---|---|
| 注入 | `app/build.gradle.kts` 的 `uiProfile` → `BuildConfig.UI_PROFILE`（只认 `standard` / `accessible`） |
| 令牌 | `UiProfile`：fontScale ×1.25、高对比、减动效、触控目标 48dp |
| 已接线 | ① 根组合 `LocalDensity` 字体缩放 + `LocalUiProfile`；② `BranchbaseTheme` 选 `Light/DarkHighContrastPalette`；③ `CoverMotion` 在 accessible 下返回 0ms tween / 0 门控 / 0 旧页保持；④ `iconTap` 在 accessible 下于链首补 `minimumInteractiveComponentSize()`（48dp 命中区，视觉尺寸仍由调用点决定） |
| 仍需真机确认 | 触控目标抬高后顶栏 / 列表行 / 弹窗标题栏的间距会变；标准档逐像素不变，但 accessible 要逐页看有没有挤压 |
| 钉子 | `UiProfileTest` 5 + `UiProfileWiringTest` 3 + `CoverMotionProfileTest` 2 + `HighContrastPaletteTest` 3；默认与 `-PuiProfile=accessible` 两种构建都通过 |
| 还不是 variant | 没有进 `variants.json`；这是 `-P` 构建参数，供实验/真机验收，不参与发布矩阵 |

**为什么按这个顺序**：字体缩放不动版式、立刻可感知；高对比只换「读」的角色，不动品牌/语义色；
减动效收在 `CoverMotion` 一个对象里；触控目标集中在 `iconTap` 一个入口，**标准档不加**、
accessible 才在链首补 min-size。四件都不需要改调用点。等这四项稳定，再决定轻量版是独立
`:appLite` 还是继续复用标准壳。

**默认安全**：不传 `-PuiProfile` 时 `UI_PROFILE=standard`，`fontScaleMultiplier=1f`，
`LocalDensity` 的取值与改动前一致；`UiProfileWiringTest` 钉住 `MainActivity` 必须在
`setContent` 前初始化、并在根组合下发。

### 10.8 正文字体：霞鹜文楷屏幕阅读版（2026-11-30；versionCode 408 起改为按需下载）

| 项 | 内容 |
|---|---|
| 下载资产 | GitHub Release `font-lxgw-wenkai-v1.530`：`LXGWWenKaiScreen.ttf`，**26,095,590 B**（26095590），sha256 `abd13364163e3cd84372b333f2fdcee9efb848634668f1c0ce5788dcd059ee61`（+ `OFL.txt` 许可原文） |
| 下载地址 | `https://github.com/SunsetRNE/Branchbase-Android/releases/download/font-lxgw-wenkai-v1.530/LXGWWenKaiScreen.ttf`（真源：`:fonts` 模块 `core/fonts/BuiltinFont.kt` 的 `DOWNLOAD_URL` / `BYTES` / `SHA256`） |
| 落盘 | `filesDir/fonts/builtin/LXGWWenKaiScreen.ttf`；「已安装」判据 = 文件存在且字节数相符（下载时已完整校验 SHA-256） |
| 随包内容 | **0 字节字体**；仍保留 `assets/fonts/OFL.txt`（许可原文随包，OFL 义务） |
| 档位 | `FontChoice.SYSTEM`（默认）/ `WENKAI`；落盘键 `font_choice`，存枚举 `name` |
| 原生接入 | `BranchbaseTheme` → `Typography.withFamily(font)`：15 个 M3 角色逐个 `copy(fontFamily=…)`；家族来自 `Font(file)` |
| 正文接入 | `wenkaiFontCss()` 注入（排在 GitHub markdown CSS **之后**）+ `shouldInterceptRequest` 从下载后的文件直出字节 |
| 入口 | 设置 → 语言 → 字体卡（`LanguageScreen`）：未下载时行尾有「下载」按钮、描述写明体积；下载中显示百分比；失败弹重试 |
| 体积 | 基础包 **−24.9MB**（此前 debug 40.6MB → 约 65MB 就是因为这份 `stored` 的 TTF） |

**为什么选屏幕阅读版**：主版是按印刷观感调的（字距偏紧），屏幕阅读版抬高 x-height、放宽字距，
小字号长文更清楚 —— 这个 App 的正文是 README / Issue / PR / 发布说明的长文阅读。
用户在本机字体管理里导入的也是同一份（`LXGWWenKaiScreen.ttf` v1.530）。

#### 为什么 2.0.0 打包、408 又改成下载

2.0.0 时的三条理由（同期写在这里）：两个渲染器都要喂、正文是离线渲染器不想要异步换字、
「一个打包好的档位」失败面为零。这三条在**功能**上仍然成立 —— 但它们没有算进**每个用户**
的代价：99% 的用户从不打开这一档，却都要多下载、多安装 25MB。M1 的门禁是「APK 比 393
小 ≥ 32MB」，字体与图标两刀各占一半，这条代价终于被摆到台面上。

改成按需下载后，上面三条被逐条接住：

1. **两个渲染器**读的是同一个 `File`（`Font(file)` + `shouldInterceptRequest`），不存在两份字节；
2. **离线首启不异步换字**：未安装时 `FontPick` 的解析把 `Wenkai` 降级成 `System`（与默认档
   逐像素一致的渲染路径），首屏按系统字体出图；下载完成后才切过去 —— 不会出现
   「先画系统字体、半秒后整屏重排」。构建期默认（`-PdefaultFont=wenkai`）的验证包在启动后
   **后台**补下载，同样不阻塞首帧；
3. **失败面**不再为零，但被收成「一行可重试的错误」：下载/校验/落盘的四种失败各有稳定原因码
   （`BuiltinFont.Reason`），界面文案在 `LanguageScreen`；正文回落系统字体，不崩、不方块。

**为什么字节放 `filesDir` 而不是 `assets/` / `res/font/`**：`res/font` 只能给 Compose 用；
`assets/` 会让 25MB 进每个用户的安装包。下载后放 `filesDir/fonts/builtin/`，两个消费者都读文件，
`androidResources.noCompress += "ttf"` 这条也随之**下线** —— APK 里已经没有 ttf 资产了。

> **为什么当初要 `noCompress`（历史，别照抄）**：字体以 `stored` 方式进包时，`Typeface` 与
> WebView 都直接 mmap 同一份文件页；压缩后每次读都要先解出 25MB 临时缓冲区。
> 现在字体不在包里，这条取舍只在「用户导入的字体」上存在 —— 那是 `filesDir` 里的普通文件，
> 本来就不经过 APK 压缩。

**下载协议（`BuiltinFont.installFromStream`）**：流式写 `cacheDir/builtin-font/*.part` 并同步算
SHA-256 → 字节数与摘要都对上才 `rename` 到目标位置 → 任何失败都删掉临时文件。
**先写临时文件再改名**是关键：中途被杀 / 断网不会留下半截文件被下次启动当成「已安装」。
判据只查字节数（每次启动重算 25MB 摘要会拖慢冷启动），完整性由下载时那一次校验保证。

**下载宿主为什么是 GitHub Release**：与 Beta / Release 产物同源、无需额外服务；
tag `font-lxgw-wenkai-v1.530` 是**长期地址**，不要删除或改名（URL 编在 `BuiltinFont.DOWNLOAD_URL`）。
资产里同时放 `OFL.txt`，方便离线核对许可；App 内仍随包带一份。

**正文 WebView 的四个坑**（任何一条错了都**不报错**，字体就是不生效；408 起唯一变化是字节来源）：

1. **CSS 顺序**：GitHub 的 markdown CSS 给 `.markdown-body` 显式设了系统字体栈；我们的规则
   必须排在它**之后**（同等特异性下后写者胜），否则只声明 `@font-face` 等于没写。
2. **CORS**：跨源字体请求是 CORS 模式。`shouldInterceptRequest` 造的 `WebResourceResponse`
   必须带 `Access-Control-Allow-Origin: *`，否则 Chromium 丢掉已下载的字节，日志里什么都没有。
3. **URL 形态**：正文页 `settings.allowFileAccess = false`，且文档基准是
   `raw.githubusercontent.com` —— `file:///android_asset/…` / `file:///data/…` 子资源会被直接拦掉。
   仍用 `https://appassets.androidplatform.net/fonts/…` + 精确「主机 + 路径」拦截，
   只是响应体改为读 `filesDir` 下的下载文件（文件不存在时回 **404**，让 `@font-face` 自己失败，
   而不是 200 空体假装加载成功）。
4. **等宽排除 + `font-display: swap`**：`code / pre / kbd / samp / tt` 回落到系统等宽栈
   （字形宽度参与代码块 / diff 的对齐）；`swap` 让正文先用系统字体画出来，换字体重排由
   `README_ENHANCE_JS` 的 `document.fonts.ready` 触发高度重测兜住。

**为什么是「逐角色换 typography」而不是「根组合换 LocalTextStyle」**：Material3 的
`MaterialTheme` 会把 `LocalTextStyle` 重新设成 `typography.bodyLarge`，外层换的会被盖掉；
按钮 / 菜单 / 对话框又走 `ProvideTextStyle(typography.labelLarge)` 这类**角色样式**。
逐个角色 `copy` 之后「正文 + 控件」一次收口，调用点零改动。字号 / 行高 / 字重一概不动。

**覆盖边界（明确不跟字体走的东西）**：

| 不跟 | 为什么 |
|---|---|
| 15 处显式 `TextStyle(fontFamily = FontFamily.Monospace, …)`（编辑器 / 差异 / 提交哈希） | 它们是**代码字形**语义，不是阅读文本 |
| 正文里的 `code / pre / kbd` | 同上，等宽宽度参与对齐 |
| `:editor`（EditText 打底的代码编辑器） | 编辑器自己设字体（等宽 / 比例），不在本刀范围 |
| 图片 / Canvas 绘制 / 图表 | 不经过文本排版 |

**许可**：SIL OFL 1.1，保留字体名（霞鹜 / 霞鶩 / 落霞孤鹜 / 落霞孤鶩 / LXGW），**原样分发**、
未子集化，不触发改名义务；许可证原文随 APK（`assets/fonts/OFL.txt`）并附在下载 release 里，
声明在 `THIRD-PARTY-NOTICES.md` §一。将来若做子集化，必须按 OFL 的保留字体名条款改名，
并且 `fonttools` 产物的度量差异要重新验收一遍。

**测试**：`FontChoiceTest`（解析 / 落盘 kebab 键）4 + `BuiltinFontTest`（下载规格 / 落盘协议四
失败面 / 基础包 0 字体字节 / 许可 / 文档一致）10 + `WenkaiFontCssTest` 3 + `FontWiringTest`
（接线 + 按需下载链路）9。都是纯 JVM，不需要设备、不发网络请求。

**构建期默认（2026-11-30 补；408 更新语义）**：

| 环节 | 落点 |
|---|---|
| 参数 | `-PdefaultFont=system` / `-PdefaultFont=wenkai`（默认 `system`，拼错直接构建失败，见 `app/build.gradle.kts` 的 `require`） |
| 注入 | `BuildConfig.DEFAULT_FONT` |
| 生效 | `FontRuntime.init` → `fontPreference(context)`：**只在 `font_choice` 缺键时**用构建默认；用户选过一次就以用户为准 |
| 包体 | **不再有差异**：`wenkai` 不再把字体打进包，只把「首启默认档」设成文楷 |
| 预取 | `MainActivity` 启动后**后台**调一次 `BuiltinFont.ensure`：已安装直接返回（0 请求），未安装则下载 + 校验；失败 / 离线时渲染回落系统字体，设置页可重试 |
| CI | 两个 workflow 的 `workflow_dispatch` 仍有 `default_font` 入参 → `BRANCHBASE_DEFAULT_FONT` → `assemble.sh` 统一转 `-PdefaultFont=`（compile 与 package 两段都传：只给一段会让 `BuildConfig` 与产物不一致） |

**为什么默认仍是 system**：声明与行为必须一致 —— 「可选但默认关闭，选择权在用户」。
`wenkai` 只服务于「想验证默认效果」的验证包，普通用户的产物与首启行为都不变。

**下一步（未做）**：字号档（与 accessible profile 的 1.25× 是两个正交维度，别互相乘出不可控倍数）；
下载支持断点续传 / 可配置镜像（当前 25MB 一次直连，失败整份重下）。

### 10.9 字体导入（2026-11-30）

| 项 | 内容 |
|---|---|
| 入口 | 设置 → 语言 → 字体卡 →「导入字体…」；列表里每项可删（行尾独立命中区） |
| 选择 | SAF `ActivityResultContracts.OpenDocument()`，MIME 用 `*/*`（各 ROM 对字体的声明五花八门：`font/ttf`、`application/x-font-ttf`、`octet-stream`），**内容校验兜底** |
| 校验 | `:fonts` 模块 `core/fonts/FontInspector`（纯 Kotlin）：sfnt 容器、表目录边界、必需表、字形数、`name`/`cmap` 元数据；明确拒绝 WOFF/WOFF2/TTC |
| 确认 | 落盘前弹浮层：字体名（`name` 表）/ 体积 / 许可 / 中英混排样例 / 图标字体警告；取消即删临时文件 |
| 存储 | `filesDir/fonts/<sha256 前 12>.ttf` + `index.json`（行式文本，`\t` 分隔 + 反斜杠转义） |
| 上限 | 单文件 **60MB**、总量 **120MB**、最多 **5 个**（内置文楷不占额度） |
| 去重 | 内容哈希：重复导入直接选中已有项，不存第二份 |
| 生效 | Compose：`FontFamily(Font(file))`（按 id 缓存）；正文：`https://appassets.androidplatform.net/userfonts/<id>.ttf?v=<size>` 拦截直出 |
| 自愈 | 文件缺失 → 启动 / 进语言页时回落系统字体并清掉死引用（`FontRuntime.init`、`LanguageScreen`） |
| 备份 | 云备份**排除** `fonts/`（Android 自动备份默认 25MB 额度，一份中文字体就能撑爆、连带其它数据丢失）；设备迁移保留 |
| 测试 | `FontInspectorTest` 11 + `FontIndexTest` 4 + `FontPickTest` 7 + `FontWiringTest` 9 |

**为什么是「复制导入」而不是长期持有 SAF 的 URI**：字体是设置里**长期引用**的东西，而
`content://` 的读权限会随授权失效、源文件会被移动或删除。读不到时整屏文字回落系统字体，
用户只会觉得「我导入的字体自己没了」。复制进私有目录之后，字体与源文件彻底解耦。

**为什么两段式（stage → commit）**：选错文件的代价是**整屏文字变形/变方块**，而用户往往只记得
文件名是 `font.ttf`。stage 只做「拷到 cache + 校验 + 算哈希」，确认浮层把字体自称的名字、
体积、许可和真字形样例摆出来之后才 commit 进 `filesDir`。取消 = 删临时文件，磁盘上不留痕迹，
也不会有「导入了但没选中」的半成品。

**为什么索引不用 JSON**：`org.json` 在 JVM 单测里是桩实现（调用即抛），而索引的读写恰恰是要
用单测钉住的部分（它决定「用户的字体还在不在列表里」）。行式文本 + 转义足够表达六个字段，
纯 Kotlin 编解码，`FontIndexTest` 直接跑临时目录。

**安全边界**：字体是 Skia/HarfBuzz 的**原生解析面**，恶意/畸形字体历史上出过渲染进程崩溃。
所以：只从系统选择器拿（不提供 URL 导入）、边读边卡大小上限、进 Skia 之前先做结构校验
（`FontInspector`）、导入后再 `Typeface.createFromFile` 真解析一次。`shouldInterceptRequest`
只认 `/userfonts/<12 位小写十六进制>.ttf` 这一种形状，再校验文件存在 —— 路径穿越在第一道被拒。

**覆盖边界**：变量字体可用，但 v1 只按单字重使用（卡片上不承诺字重跟随）；TTC/WOFF 明确拒绝
并给出「先转换」的提示；图标字体只**警告**不拒绝（用户可能就是想要装饰性字体，最终由他决定）。
判据是 `cmap` 里**同时**有 `A` 与 `a`：正文是大小写混排的，缺任一种就会出方块 ——
用「或」会把 Material Icons 这类只映射小写的图标字体放过去（实测：它 `A` 缺失、`a` 存在）。

**测试**：`FontInspectorTest` 用合成 sfnt 覆盖「正常 / 缺 cmap / 截断 / 零字形 / WOFF / TTC /
非字体 / 无拉丁 / CFF」九类；`FontIndexTest` 覆盖特殊字符往返、坏行忽略、无临时文件残留；
`FontPickTest` 覆盖旧值兼容、`IMPORTED:` 形状、构建期默认；`FontWiringTest` 钉住
SAF → stage/commit/remove → 两处渲染的整条链。

### 10.10 字体预览二级页 + `.zip` 分发包（2026-11-30）

| 项 | 内容 |
|---|---|
| 卡片收敛 | 字体行只留**一行**说明（`ModeOptionRow.descMaxLines = 1`）；许可不再进列表 |
| 预览二级页 | 「预览与详情」→ `FontPreviewPage`：样例（两档字号）/ 详情（名称·体积·来源·版本·许可·指纹）/ 许可全文 / 分发包预览图 |
| 分发包 | `.zip`：`manifest.json` + `font/<name>.ttf|otf` + 可选 `LICENSE.txt` + 可选 `preview/*`（≤6 张） |
| 识别 | 按**内容魔数** `PK\x03\x04` 判定，不看扩展名 |
| 静态检查 | 白名单条目（其余整包拒绝）、路径穿越、条目数/大小/总量、`schema` 版本门、`sha256` 对账、图片按魔数、许可限 256 KiB |
| 存储 | 新布局 `filesDir/fonts/<id>/font.ttf` + `LICENSE.txt` + `preview/`；旧 `<id>.ttf` 仍可读（`file()` 双查） |
| 索引 | v2 行式（id/size/importedAt/name/version/source/licenseId/licenseUrl/licenseText），v1 可读 |
| 规范 | `docs/specs/font-formats-and-packages.md`《Branchbase 支持格式与分发包规范权威性声明》 |
| 生成器 | `tools/fonts/pack.py`（写完后按规范重开产物自检，不允许产出会被 App 拒绝的包） |
| 测试 | `JsonTest` 6 + `FontPackageTest` 11 + `FontIndexTest` 6 + `FontWiringTest` 10 |

**为什么把预览搬进二级页**：字体自带的许可在 `name` 表 ID 13 里常常是整段 OFL 全文，
铺在列表里会把一行撑成十几行；而样例/来源/许可是**核对**时才看的信息，不该占据日常列表。
卡片只回答「现在用哪一档」，二级页回答「这一档是什么」。

**为什么分发包是 zip 且靠内容嗅探**：扩展名可以随便改，内容不能；zip 又是系统选择器、
传输、体积核算都直接支持的容器。包里只允许四类条目，出现 `.html/.js/.svg` 之类
**可解释内容**时整包拒绝 —— 不是「忽略这一条」，而是让「以后某处顺手渲染了它」这条路径不存在。

**安全边界（与规范 §3 一致）**：分发包是**数据盒**，不是应用容器。实现里不加载
HTML/CSS/JS/SVG、不解析 XML/plist、不反射、不 `dlopen`、不起进程；包内文本只作纯文本，
预览图只按魔数解码为位图（有字节/像素/采样上限），绝不进 WebView。`FontPackage` 本身
不碰 WebView，`FontWiringTest` 里有一条断言钉住这一点。

**为什么 manifest 不用 `org.json`**：`org.json` 在 JVM 单测里是桩实现，而 manifest 解析
正是必须被单测覆盖的安全边界。`Json.kt` 是严格子集解析器（禁尾逗号/单引号/重复键/裸控制字符，
深度 ≤ 32），解析失败一律按 `MANIFEST_INVALID` 拒绝。

**兼容**：旧索引（v1）与旧目录（`<id>.ttf`）都能读；新导入一律写 v2 + 目录布局。
删除时两种布局都清。

**已知边界**：不支持 WOFF/WOFF2/TTC（提示先转换）；变量字体按单字重；分发包里的预览图
只做静态展示，不能当正文背景或 UI 素材；`schema > 1` 直接拒绝并提示升级 App。

## 十一、R8、baseline profile 与 1GB 构建口径（2026-12-02，versionCode 409）

> 工单 407。目标是把 M1 最后一段体积差收掉、把 R8 真正开起来，并落地**自建** baseline
> profile。前置条件已由 406/408 满足：25MB 字体移出基础包，`material-icons-extended` 的
> 11,105 个类清零，输入 R8 的类图才降到本机跑得动的规模。

### 11.1 变体开关

| 变体 | `isMinifyEnabled` | `isShrinkResources` | 为什么 |
|---|---|---|---|
| `release` | **true** | **true** | 正式版首次真正走 R8 + 资源收缩 |
| `perfBeta` | **true** | **true** | `initWith(release)` 已带回，仍显式写一遍：性能包 = release 的优化面 |
| `debug` / `dev` / `trial` | false（AGP 默认） | false | 都是 debug 变体，存在意义是可调试；性能结论只在 perfBeta / release 上取 |

`proguard-rules.pro` 从模板原样改成**带理由**的规则集（JNI / `@JavascriptInterface` / Room /
栈行号；sora-editor + TextMate + Gson / JCodings 那一组随 versionCode 728 换内核删掉了）。
**没有 `-dontobfuscate`** —— 遇到反射
问题按面精准 keep，不关整个 App 的混淆。源码级钉子：`R8ConfigTest`（9 例）。

### 11.2 baseline profile 的路径：AGP 9.0.0 认哪一个

计划写的是 `app/src/main/baselineProf/baseline-prof.txt`，**实测不被 AGP 识别**。
2026-12-02 在 AGP 9.0.0 / Gradle 9.1.0 上做了 marker 实验（同一批 3 个文件，各写一条
不同类的方法规则，跑 `:app:mergePerfBetaArtProfile` 后看合并产物）：

| 路径 | 是否进 `merged_art_profile/.../baseline-prof.txt` |
|---|---|
| `app/src/main/baseline-prof.txt` | ✅（最终采用） |
| `app/src/main/baselineProfiles/baseline-prof.txt` | ✅（AGP 的 `baselineProfiles` source set 默认目录） |
| `app/src/main/baselineProf/baseline-prof.txt` | ❌（计划的拼写，AGP 不认） |

两种可用路径里选前者：它是 Android 官方文档写的 app 模块位置，也和依赖 AAR 的
`baseline-prof.txt` 同名，少一层「source set 目录」概念。**不要**为了这个去建
`baselineProf/` 目录。

内容：48 条 `HSPL` 类级规则（`**(**)`；473 删掉 1 条指向已删类的悬空规则后），覆盖 Application/Activity、根组合与主题、根导航、
首页/通知/个人页三个顶层列表、仓库概览/提交图/README/代码页、搜索/设置、任务页，以及
`PageCache` / `SearchCacheManager` / `RustBridge`。没有 Macrobenchmark 模块，本单**不硬造**
（计划也没要求）。

`assets/dexopt/baseline.prof` 的编译链：`mergePerfBetaArtProfile` → `compilePerfBetaArtProfile`
（R8 重写成人读文本）→ `expandPerfBetaArtProfileWildcards`。真实产物里
`baseline.prof` 5,969 B + `baseline.profm` 729 B（perfBeta）。钉子：`BaselineProfileTest`（5 例）
钉路径/入口/条数；CI 的 `apk-stats --require-baseline-profile` 钉产物。

**悬空规则不会让构建失败（2026-12-06 核实，versionCode 473）**：`**(**)` 通配规则由
`expand*ArtProfileWildcards` 对着实际编译出的 class 文件展开（AGP 9.0.0 内置的
`com.android.tools.profgen.HumanReadableProfile.expandWildcards`）；类不存在时匹配 0 个方法，
整条规则被**静默丢弃**，既不报错也不告警 —— 两个任务里唯一的失败分支是 `baseline-prof.txt`
**语法解析错误**。465 删掉 `NavigationBar.kt` 后，`baseline-prof.txt`
里那条 `NavigationBarKt` 规则一直没让 CI 变红，就是这条行为。所以别把「构建绿」当成「规则有效」；
删类时顺手删规则（473 已删）。

### 11.3 1GB JVM 参数：实测下限不是 640m

计划给的组合是 `-Xmx640m -XX:+UseSerialGC -XX:MaxMetaspaceSize=192m` +
`--no-daemon --max-workers=1`。本机实测（2026-12-02，aarch64 proot，Android 16）：

| 配置 | 结果 |
|---|---|
| `-Xmx640m -XX:+UseSerialGC -XX:MaxMetaspaceSize=192m`，`--no-daemon --max-workers=1` | `:app:compilePerfBetaKotlin` 失败：`OOMErrorException: Not enough memory to run compilation`（约 4 分钟） |
| `-Xmx640m -XX:+UseSerialGC -XX:MaxMetaspaceSize=512m`，同上 | 仍在 Kotlin 编译阶段 OOM（约 25 分钟；元空间不是主因） |
| `-Xmx640m -XX:+UseSerialGC -XX:MaxMetaspaceSize=512m`，Kotlin 已 UP-TO-DATE，只跑 `assemblePerfBeta` | `minifyPerfBetaWithR8` 25 分钟未完成（工具超时，不是 OOM） |
| **工具链默认** `-Xmx1536m -XX:MaxMetaspaceSize=512m`（`GRADLE_USER_HOME`） | **完整 `:app:assemblePerfBeta` 11m44s 成功** |

结论：

1. **640m 在本机不可用**。它不是 R8 不够，而是 Kotlin 编译器（`kotlin.compiler.execution.strategy=in-process`，
   编译器跑在 Gradle daemon 里）先 OOM；把元空间抬到 512m 也没用。计划把「1GB 容器」
   等同于「640m 堆」，忽略了 in-process Kotlin 编译器的常驻占用。
2. **本机实测下限 = 1,536m 堆 + 512m 元空间**（工具链默认值），完整 perfBeta 构建零 OOM。
   显式传 `-Dorg.gradle.jvmargs="..."` 是有效的（daemon 日志会打印实际 JVM opts），
   但**项目 `gradle.properties` 的 3072m 会被 `GRADLE_USER_HOME/gradle.properties` 的 1536m 覆盖** ——
   这也是此前日志里一直显示 1.5 GiB 的原因。
3. **元空间 192m 也不行**：CI 第一次跑 R8 门禁（`-Xmx640m -XX:MaxMetaspaceSize=192m`）在
   29 秒时 `java.lang.OutOfMemoryError: Metaspace`，R8 连类图都没处理完。
4. **640m 堆也不行**：把元空间抬到 512m 后，R8 跑到约 2 分 44 秒时 Gradle daemon 以
   「heap space 426.6 MiB」健康阈值自尽（`Could not receive a message from the daemon`）——
   426.6 MiB 是 Gradle 对 640m 堆的**健康阈值**（约 2/3），不是另一份配置。
   先按默认内存编 Kotlin、再用 640m 只跑 R8 也一样。**640m 这条计划参数在本机与 CI 都被证伪。**
5. **最终口径：实测下限 1536m 堆 + 512m 元空间**（工具链默认值；完整 perfBeta 11m44s 成功）。
   CI 的 R8 门禁因此改名为 `r8-floor`，用该下限 + `--no-daemon --max-workers=1` +
   `--no-build-cache` 从干净缓存跑 `minifyPerfBetaWithR8` + `compilePerfBetaArtProfile`。
   它钉的是「R8 输入类图在实测下限内能过」，不是假装 1GB 能过。
6. **`r8-floor` 的触发口径（versionCode 437 起）**：它原本是 CI 的关键路径（实测 5.2 分钟），
   而 Beta 的 `package · perfBeta` 每次 push 都会真跑一次 R8。改为
   **「R8 相关输入变了才跑」+ 每天 03:00（UTC+8）定时 + 手动触发**：
   触发路径 = `gradle/**`、`gradle.properties`、`settings.gradle.kts`、任意 `build.gradle.kts`、
   `app/proguard-rules.pro`、`app/src/main/baseline-prof.txt`、`app/src/main/baselineProfiles/**`；
   拿不到 base（首推 / force-push）时一律跑。判定在新增的 `changes` job 里做（`git diff --name-only`）。
   **纯 Kotlin 改动不再触发它** —— 理由：把 R8 内存撑爆的是「加依赖 / 改 keep 规则 / 改 R8 配置」这类变化，
   源码改动由 Beta 的 `package · perfBeta`（每次 push）与每日定时兜住；
   定时触发时 workflow 的其它 job 全部跳过（`if: github.event_name != 'schedule'`）。
   口径变化后 **实测**（437 的 run）：`r8-floor` skipped，最长的腿是 `rust` 3.9m /
   `android-variants(trial)` 3.3m / `android` 2.3m，CI 首轮约 4 分钟（436 是 5.2m）。
7. **`rust` 门禁也改路径触发（versionCode 438）**：`changes` job 增加 `rust` 判定
   （`core/**`、`Cargo.toml` / `Cargo.lock`、`app/src/main/java/com/branchbase/core/RustBridge.kt`、
   `tools/build/build-core.sh`、`ci.yml` 自身、`setup-branchbase-env`），变了才跑，外加每天 03:00 定时与手动触发。
   **后果**：纯 Kotlin / 文档 push 不再跑 `cargo check / test / clippy`；Rust **编译**错误仍由 Beta 的
   `core` job 每次 push 抓（它每次都编 `.so`），**测试**回归由每日定时与下一次碰 Rust 的 push 兜。
8. **CI 的 `dev` / `trial` 编译腿改 `gradle-cache-read-only: true`（438）**：省掉每条腿末尾 1–2.7 分钟的
   `~/.gradle` 上传。**边界**：`dev` / `trial` 是 `initWith(debug)`，模块产物（debug 变体）由 `android` 腿写，
   可以只读；`release` / `perfBeta` **必须保留写权限** —— 它们拥有 release 变体的模块产物，改成只读就没人写那份缓存。
9. **Beta 的 `package · perfBeta` 抬 JVM 内存（438，实验）**：这条腿的时间几乎全在 R8（实测 `Package perf` 4.5m），
   CI runner 有 16 GB，把 daemon 堆从项目默认 3072m 抬到 6g（只 perfBeta 那条腿）。
   **后果**：CI 不再代表**本机**下限（本机仍是 1536m）—— 本机下限继续由 `r8-floor` 钉。
   没有明显收益就在下一单撤掉。**438 实测**：`Package perf` 4.5m → 3.9m，保留。
10. **Beta 两段式发布（439）**：`publish` 原本要等全部 4 条 package 腿，而最慢的是 `package · perfBeta`
    （5.1m，其中 R8 3.9m），于是三个常用渠道被迫陪跑。改为：
    `package` 矩阵 = 除 perfBeta 外的三条腿；新增 `package-perf` 只跑 perfBeta（步骤与 `package`
    **逐字相同**，YAML 无锚点，改步骤要两处都改）；`publish` 第一段只发三个渠道 + 签名；
    新增 `publish-perf` 用 `gh release upload --clobber` 把 perfBeta 追加到**同一个 release**
    （不重写正文、不碰 beta 分支）。
    **边界**：最终附件数仍是注册表清单的 5 个（8 / 5 契约不变），但发布页会短暂只有 4 个；
    `package-perf` 失败时发布页停在 4/5；正式版 workflow 未改（仍单段）。
    两条腿与两段清单仍由注册表推导（`variant-matrix.py` 新增 `--only` / `--exclude`，未知 id 直接失败）。
11. **`package-perf` 只读构建缓存（440）**：439 实测这条腿的 `Package perf`（R8 本体）4.1m 与 438 持平，
    但腿尾的 `Post Run setup-branchbase-env`（`~/.gradle` 上传）要 **2.2m**（其它腿 0.3m），
    而 `publish-perf` 要等整条腿结束 —— 整条 Beta 因此从 9.8m 变成 12.3m。改 `gradle-cache-read-only: true`。
    **为什么可以只读**：编译阶段缓存由 `compile · perfBeta`（可写）与 CI 的 `android-variants (release / perfBeta)`
    写入；这条腿只产出打包阶段产物（dex / R8 / 资源压缩 / art profile / mapping），输入每次 commit 都变、
    几乎不会命中。**后果**：未变模块的 dex / merge 任务失去跨 run 命中（很小）。无收益就撤掉。

> `-Xmx640m` 那几次实测里，Gradle 报的「configured max heap space is '426.6 MiB'」是
> daemon 的估算值，实际 daemon 启动参数（`daemon-*.out.log`）确实是 `-Xmx640m`；不要拿
> 这条日志去判断参数没生效。

### 11.4 `isShrinkResources` 之前扫过的动态资源

开资源收缩前全仓扫了三类「运行期按名找资源」的写法：

| 检查 | 结果 |
|---|---|
| `getIdentifier(` / `resources.getIdentifier` | **0 处** |
| 按名字拼 drawable/string（`getResourceEntryName`、`getResourceName`） | **0 处** |
| `res/raw` 动态读取 | 无 `res/raw` 目录 |
| `locales_config` | AGP 由 `values-*` 翻译目录生成，不按运行期名字查；收缩不影响 |

因此**没有新增 `keep.xml`**。资源收缩由 `convertShrunkResourcesToBinaryPerfBeta` /
`optimizePerfBetaResources` 执行，构建后 `apk-stats` 与真机冒烟兜底。

### 11.5 体积 / 类数（同一口径，`tools/build/apk-stats.py`）

| 指标 | 408（本机） | 409（本机 R8） | 变化 |
|---|---|---|---|
| perfBeta APK | 26,768,199 B | **17,355,148 B** | **−9,413,051 B（−8.98 MiB）** |
| `class_defs` | 25,451（debug 口径） | **6,032** | −76% |
| `androidx.compose.material.icons.*` | 0 | **0** | 持平（408 已清零） |
| `baseline.prof` | 存在（依赖合并） | **存在（自建 + 依赖）** 5,969 B | 本单起是「自建」 |
| `Lcom/branchbase/*` 类型 | 6,479（debug） | **11** | 混淆后只保 manifest 组件 / Room 库 / RustBridge |

对 393 CI 产物（perfBeta 57,066,962 B）：**−39,711,814 B ≈ −37.9 MiB**，
M1 的「≥32 MB」由 408 的 −30.23 MB + 本单 R8 补齐。

`apk-stats.py` 的固定断言（CI 每条腿都跑）：`icons < 100`、`class_defs ≥ 3000`、
`Lcom/branchbase/* ≥ 8`（防「R8 把 App 删空」）、R8 变体 `baseline.prof` 必须存在。
脚本自带 `--self-test`（手工造最小 DEX 钉三个偏移），CI 的 `commit-msg` job 跑它。

### 11.6 `mapping.txt` 归档

R8 之后崩溃栈是混淆名。`package` job 把
`app/build/outputs/mapping/<outDir>/mapping.txt` 复制成 `dist/mapping-<渠道>.txt`，
以 `archive: false` 上传（artifact 名 = 文件名，互不覆盖；perfBeta 的 mapping 约 89 MB，
含行号映射）。`debug` / `dev` / `trial` 不开 minify，没有 mapping，收集步骤用 `|| true` 跳过。
发布页附件仍只有 APK + `signature.txt`，**mapping 只进 Actions artifact，不公开**。

### 11.7 真机冒烟的反射重灾区

R8 的失败模式大多是「编译过、运行期才炸」。perfBeta 真机清单（写进 BACKLOG §二十一）：

- **JNI**：本地仓库 `checkout / commit / push`（至少走到「推送 0 条」）、`gitInitSsl`；
- **JS 桥**：README 高度测量、点图、翻译桥（账号令牌失效时只能验前两项）；
- **Room**：搜索缓存 / PR 记忆 / 任务三张表的读写与冷启；
- **编辑器**：代码页打开、切文件、语法高亮、编辑保存；
- **玻璃栏**：开 `glass_navigation=true` 看一眼，验完**关回 false**。

