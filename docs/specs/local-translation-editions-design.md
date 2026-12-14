<!-- 状态：规格，**B1 已落地**（2026-12-14 / versionCode 532：`edition` flavor 维度 + 只有 `standard` 一个 flavor +
     注册表 `gradleVariant` / `outputSubdir`，包名 / APK 名 / 桌面标签 / 附件清单逐字不变）、
     **B2 已落地**（2026-12-14 / versionCode 542：`:translate` 的 `TranslateBackend` 注册表 + `RoutingTranslateEngine` +
     `NOT_READY` / `model` 状态字 + 探测经路由 + 侧栏与设置页按注册表渲染；标准版仍只有网络两档）、
     **B3 第一刀已落地**（2026-12-14 / versionCode 543：`:translate-onnx` 模块核心 —— 分词 / 解码 / 推理 / 模型仓库 / 后端条目；
     flavor、源集、注册表与 CI 腿是第二刀）、
     **B3 第二刀已落地**（2026-12-14 / versionCode 547：`onnx` flavor + `abiFilters` + `app/src/onnx/` 源集（后端注册 / 模型管理块 / 中英文案）
     + 设置页渲染 `configBlock` + 注册表两条（`publish` 全 false）+ 矩阵条目带 `buildType` + CI 两条新腿）、
     **B3 收尾第一段已落地**（2026-12-14 / versionCode 548：`tools/models/export-opus-mt.py` 在本机导出两个方向的 int8 权重并校验，
     清单 / `NOTICE` / 导出记录入库；**权重上传到 Release `models-onnx-v1`、真机验收与打开 `publish` 还没做**）；
     B4–B5 未落地。
     落地按 §6 的批次推进，每批回写进度。
     本文是「本地机器翻译三 edition」的唯一正文；BUILD-NOTES.md §十（变体注册表）与
     modules-design.md §0（模块化基线）只在落地时各加一行指针。 -->

# 本地机器翻译三 edition 规格

给「沉浸式翻译」加**端侧机器翻译**，并把它做成三套**编译期 edition**：不带本地翻译（现状）、
① ONNX Runtime + opus-mt、② ML Kit Translate。三套共用同一个壳、同一套翻译策略（分片 / 占位符保护 /
缓存 / 调度 / 页面脚本），差别只在「编译进哪个本地引擎模块」。

**为什么按 edition 拆、而不是做成设置里的一个开关**：本地引擎要带几十到上百 MB 的推理库与模型，
放进一个 APK 就所有人都背着它；按编译期模块集合拆开，不带本地翻译的版本**不留入口、不留开关、
不留空态**（`modules-design.md` §0 第 6 条）。这也是 §0 第 9 条「可选模块不进门牌」三种接法里的
「edition flavor 的变体依赖」—— 本文把它定为本地翻译的接法。

## 1. 裁决（2026-12-13）

| # | 裁决 | 理由 |
|---|---|---|
| D1 | 正式版三个 edition 共用 `com.branchbase` + release 钥匙，**允许互相覆盖安装** | 三套是同一个 App 的三种构建，用户三选一；共用包名才能保留登录态与设置 |
| D2 | 注册表 `id` 保持不变（`release` / `debug` / `dev` / `trial` / `perfBeta`），新增 `gradleVariant` 表达真实 Gradle 变体名 | 两个发版 workflow 的 `--only` / `--exclude` 与 `matrix.id` 判断都不用改（`BUILD-NOTES.md` §10.6 预留的字段） |
| D3 | Beta 页发 `onnxDebug` / `mlkitDebug` | 真机验收要三套并排对比 |
| D4 | 模块名 `:translate-onnx` / `:translate-mlkit` | 与 flavor 一一对应 |
| D5 | `onnxDebug` / `mlkitDebug` **两个发布页都上**（正式版 + Beta） | 与 `debug` / `dev` / `trial` / `perfBeta` 的现有口径一致 |
| D6 | `onnx` / `mlkit` **只做 stable + Beta** 两个变体 | dev / trial / perfBeta 对本地引擎没有独立用途；变体数不乘开 |
| D7 | 三个 edition 的译文缓存**不跨 edition 共享** | 换 edition 等于换后端；缓存变体里带后端码与模型指纹，键空间天然不同 |
| D8 | 本地引擎进「测试翻译」，**经路由**（不直连 Rust） | 设置页的探测必须与真实链路一致 |
| D9 | 模型下载**不做前台服务**，靠断点续传 | 113 MB 级文件、设置页可见进度；被杀后下次续传即可 |
| D10 | 模型托管在**本仓库的 GitHub Releases**（独立 tag，不标 latest）；权重**自己从 Helsinki-NLP 基座导出**，不转发 Xenova 的文件；清单带镜像列表，**首版只有主地址** | 可达性与安装包一致，不需要新账号或基础设施；自导出让许可链停在基座自己的声明上 —— **两个方向许可不同**（en→zh 是 Apache-2.0，zh→en 是 CC-BY-4.0，§5.3） |
| D11 | ML Kit 版定位为「**有 GMS 且能访问 Google**」的一档：发布页与 README 写清前提，**默认推荐 ONNX 版给国内用户** | 国内不开代理的用户下不了 ML Kit 模型（§5.2） |

裁决到此完毕；已知缺口见 §8。

## 2. 命名总表

| | 不带本地翻译 | ① ONNX + opus-mt | ② ML Kit |
|---|---|---|---|
| flavor（`edition` 维度） | `standard` | `onnx` | `mlkit` |
| Gradle 变体 | `standardDebug` / `standardRelease` / `standardDev` / `standardTrial` / `standardPerfBeta` | `onnxDebug` / `onnxRelease` | `mlkitDebug` / `mlkitRelease` |
| 模块 | — | `:translate-onnx` | `:translate-mlkit` |
| 注册表 `edition` | `standard` | `onnx` | `mlkit` |
| 正式版包名 | `com.branchbase` | `com.branchbase` | `com.branchbase` |
| Beta 包名 | `com.branchbase.beta` | `com.branchbase.onnx.beta` | `com.branchbase.mlkit.beta` |
| versionName 后缀 | 不变 | `-onnx` | `-mlkit` |
| APK 后缀 | 不变 | `-onnx` / `-onnx-debug` | `-mlkit` / `-mlkit-debug` |
| 桌面标签 | 不变 | `Branchbase onnx` / `Branchbase onnx beta` | `Branchbase mlkit` / `Branchbase mlkit beta` |

派生规则（钉子见 §3.3）：

- 包名 = `com.branchbase` + [非 release：`.` + edition] + [build type 现有后缀]；
- versionName = 工程版本号 + edition 后缀 + build type 现有后缀（`2.1.5-onnx-Beta`）；
- APK 名 = `Branchbase-<标准版本号><edition 后缀><渠道后缀>.apk`，与注册表 `apkSuffix` 逐字一致；
- 桌面标签 = `${appLabel}${channelLabel}`：flavor 给 `appLabel`（`Branchbase onnx`），build type 给 `channelLabel`（` beta` / ` dev` …），`defaultConfig` 给 `Branchbase`；
- flavor 名不与现有 build type 名（`debug` / `release` / `dev` / `trial` / `perfBeta`）撞名，也避开 AGP 保留的 `test` 前缀。

**命名口径：按引擎命名，不按「本地」命名** —— 两套都是「本地」，能力名区分不开；将来加 Bergamot 就多一个 `bergamot`，不用改名。

## 3. 变体与注册表

### 3.1 Gradle 侧（`app/build.gradle.kts`）

1. `flavorDimensions += "edition"` + 三个 flavor。
2. 依赖只挂对应 flavor：`"onnxImplementation"(project(":translate-onnx"))`、`"mlkitImplementation"(project(":translate-mlkit"))`。
3. **包名**（B0 已实测）：flavor 不设 `applicationIdSuffix`；在 `androidComponents.onVariants` 里对非 `release` 的变体写 `variant.applicationId.set("$base.$edition$btSuffix")`（D1）。`beforeVariants` 的 `ApplicationVariantBuilder` **没有 `applicationIdSuffix` 这个 API**（AGP 9.0.0 编译失败，8.7.3 也一样）；`variant.applicationId` 是 `Property<String>`，实测对 merged manifest、`BuildConfig`、APK 真实包名三处都生效，且与配置缓存兼容。`variant.buildType` 在 AGP 9 是 `String?`。
4. **白名单**：`beforeVariants { it.enable = … }`，只留 9 个真实组合（standard × 5、onnx × {Debug, Release}、mlkit × {Debug, Release}）。
5. **标签**：按 §2 拆成两个占位符，manifest 两处 `android:label` 改成 `${appLabel}${channelLabel}`。
6. **APK 名**：`onVariants` 的后缀从「只看 `variant.buildType`」改成「edition 后缀 + 渠道后缀」。
7. **`.so` 打包护栏**：`apkPackagingTaskNames` 的三个硬编码名换成按启用变体推导的 `package<Edition><BuildType>`。
8. **flavor 源集**：`app/src/standard/`（空实现）、`app/src/onnx/`、`app/src/mlkit/` 各提供一份「本地后端注册」实现与本 edition 专属文案（§4.1、§4.5）。

任务改名是这一批最广的改动面：

| 现在 | 改后 |
|---|---|
| `assembleDebug` / `assemblePerfBeta` | `assembleStandardDebug` / `assembleStandardPerfBeta` |
| `:app:compileDebugKotlin` | `:app:compileStandardDebugKotlin` |
| `:app:testDebugUnitTest` | `:app:testStandardDebugUnitTest` |
| `packageDebug` / `packageRelease` / `packagePerfBeta` | `packageStandardDebug` / `packageStandardRelease` / `packageStandardPerfBeta` |

库模块不带 flavor 维度，仍按 build type 匹配（现有 `matchingFallbacks` 不变），所以 `:translate:testDebugUnitTest` 这类任务名不变；新增两个模块的单测任务是 `:translate-onnx:testDebugUnitTest` / `:translate-mlkit:testDebugUnitTest`（新模块单测不进 CI，见 §7）。

### 3.2 注册表（`tools/build/variants.json`）

现有 5 条只加 `gradleVariant`、把 `outputSubdir` 改成 `standard/<buildType>`，其余字段不动（D2）。新增 4 条：

| id | channel | buildType | gradleVariant | outputSubdir | applicationId | signing | apkSuffix | publish | workflows | signatureProbe | localMt |
|---|---|---|---|---|---|---|---|---|---|---|---|
| `onnxRelease` | stable | release | `onnxRelease` | `onnx/release` | `com.branchbase` | release | `-onnx` | stable | stable | `""` | `onnx-opus` |
| `onnxDebug` | beta | debug | `onnxDebug` | `onnx/debug` | `com.branchbase.onnx.beta` | beta | `-onnx-debug` | stable + beta | stable + beta | `""` | `onnx-opus` |
| `mlkitRelease` | stable | release | `mlkitRelease` | `mlkit/release` | `com.branchbase` | release | `-mlkit` | stable | stable | `""` | `mlkit` |
| `mlkitDebug` | beta | debug | `mlkitDebug` | `mlkit/debug` | `com.branchbase.mlkit.beta` | beta | `-mlkit-debug` | stable + beta | stable + beta | `""` | `mlkit` |

- 现有 5 条的 `gradleVariant` 分别是 `standardRelease` / `standardDebug` / `standardDev` / `standardTrial` / `standardPerfBeta`。
- **顶层新增 `editions`**：三档各有双语 `label` / `notes`（如「标准版（仅联网翻译）」/「离线版 · ONNX（opus-mt）」/「离线版 · ML Kit」）。
- **`signatureProbe`**：三个正式版共用 release 钥匙 → 只有 `release` 那一腿生成 `signature.txt`；`onnxDebug` / `mlkitDebug` 与 `debug` 共用 beta 钥匙 → 只有 `debug` 生成。
- **`modules`**：现有清单 + `:translate-onnx` / `:translate-mlkit`；顺手补上已滞后的 `:messages`。
- **`engine`** 保持 `rust-core`（Rust 核心仍是 MyMemory / 外部模型的后端，两条新路都不碰它）；新增可选字段 **`localMt`**：`none` / `onnx-opus` / `mlkit`。

### 3.3 生成器与门禁

`tools/build/variant-matrix.py`：

- `compile_entry` / `package_entry` 的任务词干改用 `gradleVariant`（缺省 = `id`）；条目带 `buildType`（B3 第二刀）—— workflow 按它判断「这条腿开没开 R8」，不再手写变体 id；
- 校验：每条变体的 `edition` 必须在顶层 `editions` 里；同一发布页内 `apkSuffix` 唯一；`localMt` 只认 `none` / `onnx-opus` / `mlkit`（B3 第二刀已落地）；
- 渠道校验的键从 `channel` 改成 `(channel, edition)` —— 原来的「同渠道必须同包名」是因为渠道表一行只写一个包名；加了 edition 列之后，规则变成「同一渠道的同一 edition 必须同包名同签名」（B3 第二刀已落地：`onnxDebug` 的 `com.branchbase.onnx.beta` 与 `debug` 的 `com.branchbase.beta` 本来就该不同）；
- `--target channels` 多一列 Edition，按注册表顺序出 (channel, edition) —— **B5 收口时做**；现在渠道表仍是每个渠道一行（取注册表里排第一的 standard）。

`tools/build/variants-test.sh` 的断言要跟着改：

| 断言 | 现在 | 改后 |
|---|---|---|
| stable compile / package / publish | 5 | 7 |
| beta compile / package / publish | 4 | 6 |
| 正式版附件 | 8（5 APK + 2 签名 + 源码） | 10（7 APK + 2 签名 + 源码） |
| Beta 附件 | 5（4 APK + 1 签名） | 7（6 APK + 1 签名） |
| Beta 第一段 package | 3 | 5 |
| outDir | `release` / `perfBeta` | `standard/release` / `standard/perfBeta` / `onnx/debug` … |
| 渠道表 | 4 行 | 8 行（Stable ×3、Beta ×3、Dev、Test） |

再加一条**注册表 ↔ Gradle 文本一致性**钉子：`variants-test.sh` grep `app/build.gradle.kts`，确认三个 flavor 名与 `-onnx` / `-mlkit` 后缀字面量都在（注册表改了、Gradle 没改时当场红；不跑 Gradle，秒级）。

### 3.4 CI 与发布页

- **`ci.yml`**：android job 改 `:app:compileStandardDebugKotlin` + `:app:testStandardDebugUnitTest`；`android-variants` 的四条手写腿改成 `compileStandard{Release,Dev,Trial,PerfBeta}Kotlin`，再加 `compileOnnx{Release,Debug}Kotlin`、`compileMlkit{Release,Debug}Kotlin` —— 四条新腿的 `cacheReadOnly` 必须是 `false`：`:translate-onnx` / `:translate-mlkit` 的模块产物只有它们自己产出。
- **发版 workflow 不用改矩阵**：`build-beta.yml` 的两段式（`--exclude perfBeta` / `--only perfBeta`）与 `matrix.id == 'perfBeta'` 判断在 D2 之后原样成立。
- **`build-release.yml`** 的「R8 产物断言」条件要加上 `onnxRelease` / `mlkitRelease`（它们同样开 R8）。
- **发布页**（D5）：正式版 7 个 APK，其中三个同包名 —— 渠道表的 Edition 列与备注要写清「三选一，可互相覆盖」；`onnxDebug` / `mlkitDebug` 正式版页与 Beta 页都上。

## 4. 翻译侧：`:translate` 的常驻接口

现状是「一个 `TranslateEngine` 由 `:app` 注入」+「`TranslateProvider` 枚举由设置页遍历」。加可选后端要改成**注册表**，否则标准版会渲染出一行点了没反应的后端（`modules-design.md` §0 第 5 / 6 条）。

### 4.1 后端描述（新增，`TranslateBackend.kt`）

```kotlin
interface TranslateBackend {
    val code: String              // 落盘键 translate.provider 的取值；也是缓存变体的一段
    val kind: Kind                // NETWORK / LOCAL
    val requiresKey: Boolean      // 设置页凭据块是否展开（外部模型接入 = true）
    val requiresModel: Boolean    // 是否要求模型名
    val label: TranslateTextKey   // 单选行名称（新增的键类型；壳侧穷尽 when 映射到 R.string）
    val desc: TranslateTextKey    // 单选行说明（≤22 字，settings-design.md §十八）
    val engine: TranslateEngine
    @Composable fun ConfigBlock(/* … */)   // 选中后的展开块：网络后端是凭据表单，本地后端是模型管理；可为空
}
```

- **落地口径（B2）**：`configBlock` 默认 `null`（网络后端的凭据表单留在设置页，按 `requiresKey` 展开 —— 标准版行为逐字不变；
  本地后端的模型管理块在 B3 / B4 落这个槽）；`label` / `desc` 是 `TranslateTextKey`，壳侧
  `app/.../ui/translate/TranslateBackendText.kt` 穷尽 `when` 映射（现在只有网络两档的四个键，本地键随 flavor 源集加）；
  `TranslateEngine.translate` 多一个 `config: TranslateConfig?` 参数（探测要测草稿），并新增默认实现的 `probe(...)`。
- 网络两档（MyMemory / 外部模型接入）由壳注册，`engine` 仍是 `RustTranslateEngine`（`app/.../translate/TranslateBackends.kt`）。
- 本地一档由 flavor 源集注册（`app/src/onnx/`、`app/src/mlkit/`），`app/src/standard/` 给空实现。壳只调 `TranslateRuntime.install(context, backends)`，**不 import 两个可选模块的任何类型**。
- `TranslateProvider` 枚举保留为「网络后端的落盘码」或整体并入注册表，两种写法都要保证 **未知码回落 MyMemory**：用户在三个 edition 之间覆盖安装后，旧设置里的 `onnx` / `mlkit` 码必须安静降级，而不是卡死。

### 4.2 路由与「绝不进 Rust」护栏

- `TranslateRuntime` 用一个 `RoutingTranslateEngine` 包住所有后端：每次调用读最新设置、按 `code` 选后端。
- **本地码绝不能进 `RustBridge.translateOrError`**：Rust 的 `Provider::from_code` 对未知码**回落到 MyMemory 并真的发网络**（`core/src/translate/mod.rs` 的 `from_code`）。两道护栏：① 路由层只把网络码交给 `RustTranslateEngine`；② `RustTranslateEngine.translate` 开头判 `kind == NETWORK`，否则返回 `Fail(NOT_READY, …)` 而不是发请求。
- 设置页的「测试翻译」原先硬编码 `provider = EXTERNAL` 并**直连 Rust**（`TranslateSettingsScreen.kt` 的 `probeTranslation`），B2 已改成经路由：
  `Translator.probe(text, from, to, config = 草稿, strictThinking)` → 调度器 → `RoutingTranslateEngine` → 注册表选后端
  （**不叫 `selfTest`**：`SettingsSpecTest` 有钉子断言它不出现）。

### 4.3 失败类别与状态字

`FailKind` 加 `NOT_READY`（模型未下载 / 下载中 / 存储不足 / 引擎不可用）。调度器里它按 `AUTH` 的方式处理（停发、不累计连续失败），但状态字单独一个 `model`：

| 层 | 要加什么 |
|---|---|
| `TranslateScheduler` | `notReady` 标志；`pageStatus()` 多一个 `model`；就绪事件（模型下载完成）触发 `reset()`，不必等用户点重试 |
| `TranslatePageProtocol` | 状态字集合加 `model`（进 `BLOCKED_STATUSES`） |
| 侧栏 | `TranslateRailText` 加 `STATE_MODEL_MISSING`，壳侧穷尽 `when`（`TranslateRailStrings.kt`）跟着加；`statusText()` 加一支 |
| 设置页 | `statusNote()` 的三态（auth / quota / paused）加第四态 |
| 文案 | `state_model_missing` 中英各一条 |

### 4.4 缓存变体

`cacheVariant()` 追加本地模型指纹（模型 id + 量化档 + 权重 SHA-256 前 8 位），**只对本地后端追加**，网络后端的键空间保持原样（否则标准版升级后整库译文失效）。落盘键 `translate.local.model` 由模型管理器在下载校验通过后写入。

### 4.5 设置页与侧栏

- 设置页「翻译服务」从遍历枚举改成遍历注册表；本地后端选中后展开**模型管理块**（状态行 + 动作行：下载 / 取消 / 删除），不写功能说明（`ui-design.md` §0）。
- 侧栏服务名从 `SideRailHost.kt` 的 `if (EXTERNAL) … else MyMemory`（**漏枚举不报错、会静默显示成 MyMemory**）改成由注册表给显示名。
- 本地后端的名称 / 说明 / 模型管理文案放 **flavor 源集**（`app/src/<edition>/res/values{,-en}/strings.xml`），标准版不带这些字符串。`tools/i18n/check-i18n.py` 与 `I18nUiTextTest` / `UiTextResourcesTest` 现在只扫 `app/src/main/res`，要扩到 flavor 源集。

### 4.6 不改的东西（及理由）

| 不改 | 为什么 |
|---|---|
| 全局串行闸门 | 本地引擎是 CPU 密集型，串行 + 推理库自己的多线程就是对的；并发只会抢核 |
| 450 字符分片 | opus-mt 上下文 512 token，450 字符远在范围内；ML Kit 也不限 |
| `MAX_PARAGRAPH = 1800` 截断 | 动机是「省额度」，本地无额度，但保留无害 |
| `pageConfigJson` / 页面脚本 / `TranslateBridge` / `TranslateCache` | 后端选择不进页面；缓存键是纯字符串拼接 |
| Rust core | 两条路都在 Kotlin 侧，`.so` 不变 —— 本机 `assembleStandardDebug` 就能真机验，不用等 CI beta 包 |

## 5. 两个引擎模块

### 5.1 `:translate-onnx`（ONNX Runtime + opus-mt）

- 依赖：`com.microsoft.onnxruntime:onnxruntime-android:1.32.0`（AAR 自带 arm64 预编译 `libonnxruntime.so`，**不编 .so**；MIT）。
- 组成：`OnnxTranslateEngine`（`TranslateEngine` 实现）/ `BpeTokenizer`（纯 Kotlin，可 JVM 单测）/ `OpusMtModel`（encoder + merged decoder int8，贪心或小 beam，上限 512 token）/ `ModelStore`（`filesDir/translate/models/onnx/`，SHA-256 校验、断点续传）/ `OnnxBackend`（`TranslateBackend` 实现 + 模型管理块）。
- **分词口径**（B0 实测，踩过两个坑）：`source.spm` 出 piece → **`vocab.json`（65001 条）查 id**；解码用 `vocab.json` 反查。不能用 `source.spm` 自己的 id（源 / 目标 SPM 的 id→piece 有 31996/32000 条不一致，用错时所有量化档都输出乱码）。`tokenizer.json` **不能当实现依据**：它是 Unigram 模型且 `normalizer.precompiled_charsmap = null`，HF `tokenizers` 加载时直接 panic。模型文件清单因此是 `encoder_model_int8.onnx` + `decoder_model_merged_int8.onnx` + `source.spm` + `vocab.json`。
- **解码口径**：merged decoder + `use_cache_branch` —— 第一步 `false`、past 全空（模型自己算 encoder 的 K/V 并吐出来）；之后 `true`，decoder KV 用上一步的 `present`、encoder KV 用第一步的 `present`；贪心并屏蔽 pad。
- **只留 arm64**：`abiFilters "arm64-v8a"`。不筛 ABI 时 AAR 会带四个 ABI 共 213 MB（只留 arm64 是 52.8 MB）。
- 模型：`opus-mt-en-zh`、`opus-mt-zh-en` 的 int8 ONNX，各约 148 MB（encoder 52.7 MB + decoder 93.2 MB + 分词文件 2.4 MB；B3 收尾实测，见 §5.3），**运行时下载、不进 assets**。
- 推理在 `Dispatchers.Default`；先 CPU，NNAPI / GPU 加速不进第一版。
- **方向判定**（573）：`ModelDirection.of` 的源语言按前缀匹配（`zh` / `zh-CN` / `zh-TW` / `zh-Hans` 都算中文），**目标语言精确匹配**（不分大小写）—— 模型只会输出 `zh-CN`，选「繁体中文（`zh-TW`）」时端侧不接（`FailKind.UNSUPPORTED`，不熔断）；此前目标也按前缀匹配，会把英文翻成简体给用户。

### 5.2 `:translate-mlkit`（ML Kit Translate）

- 依赖：`com.google.mlkit:translate:17.0.3`（Google Maven；模型**只能动态下载**，走 Play 服务；ML Kit ToS，非 OSI）。
- 组成：`MlKitTranslateEngine` / `MlKitModelStore`（`RemoteModelManager` + `DownloadConditions`）/ `MlKitBackend`。
- 失败口径：无 GMS / 模型下载失败 / Google 不可达一律 `NOT_READY` + 一句能照着做的提示（设置页给「重试下载」）。
- **真机已验（B0）**：GMS 可用（`isGooglePlayServicesAvailable` = 0），en↔zh 模型 `downloadModelIfNeeded` 成功，20 段语料全部翻译成功，单段 24–330 ms（平均 137 ms）。首轮下载耗时未取到（日志被冲掉），模型落盘后再启动是 54 / 19 ms。

**Google 可达性怎么处理**（2026-12-13 在这台机上实测）：

| 探测 | 结果 |
|---|---|
| `pm list packages` | 有 `com.google.android.gms` 与 `com.android.vending` |
| `curl https://www.google.com/generate_204` | 204，0.26 s |
| `curl https://connectivitycheck.gstatic.com/generate_204` | 204，0.35 s |
| `curl https://dl.google.com/dl/android/maven2/` | 404（域名可达），0.34 s |
| `curl https://play.googleapis.com/` | 404（域名可达），0.38 s |
| `ping www.google.com` | 100% 丢包 |

结论：**之前的「ping 100% 丢包」是 ICMP 被 fake-ip / tun 丢掉，不是 TCP 不通** —— 这台机当前网络下 Google 的 HTTPS 可达，ML Kit 下载模型的前提成立，可以在这台机上验收。但这是**开着 VPN** 的网络；对国内不开代理的用户，ML Kit 版仍然下不了模型，所以：

1. 发布页给 ML Kit 版写清前提：**需要 Google Play 服务且能访问 Google 服务器**（国内通常要代理）；需要「不依赖 Google」的选 ONNX 版。
2. 应用内不做静默重试：下载前查 GMS 是否可用（`GoogleApiAvailability`），不可用直接 `NOT_READY` 并说明；下载失败按原因分类（服务缺失 / 服务被停 / 超时 / 网络），设置页给「重试下载」。
3. 验收时在**关掉 VPN** 的网络下再走一遍，确认失败路径的提示是对的（不是转圈到天荒地老）。
4. 不在 ML Kit 版里兜底到 ONNX —— 两个引擎是编译期二选一，混进一个 APK 就回到「所有人都背着推理库」。

### 5.3 模型分发（D10）

**托管点：GitHub Releases（本仓库，独立 tag 如 `models-onnx-v1`，不标 latest）**

- 用户本来就从 GitHub Releases 下 APK，模型的可达性与安装包一致，不需要新的账号或基础设施；单文件上限 2 GB，148 MB × 2 远在范围内。
- 清单文件 `models.json` 给出每个模型的 id、URL、字节数、SHA-256、量化档；引擎按清单里的**镜像列表**依次尝试（主地址失败换镜像），以后加 ModelScope / OSS 镜像不改代码。
- 不用 `hf-mirror.com` 这类第三方镜像当主地址（可用性无保证）。**首版只有主地址**；ModelScope 上有没有现成的 opus-mt 仓库没查到（API 404），以后要上镜像得自己上传。
- 清单与权重在同一次导出里生成：解码器的导出**不是逐字节可复现**（同一基座连导两次，encoder 的 sha256 相同、decoder 的不同）。

**权重来源：自己从 Helsinki-NLP 基座导出，不转发 Xenova 的文件**

- 基座 [Helsinki-NLP/opus-mt-en-zh](https://huggingface.co/Helsinki-NLP/opus-mt-en-zh) 的 model card 写明 `license: apache-2.0`；
  基座 [Helsinki-NLP/opus-mt-zh-en](https://huggingface.co/Helsinki-NLP/opus-mt-zh-en) 的 model card 写明 `license: cc-by-4.0`
  （2026-12-14 核对。**两个方向许可不同** —— 此前只核过 en-zh，误以为两个都是 Apache-2.0）。训练数据都是 OPUS / Tatoeba-Challenge。
- `Xenova/opus-mt-*` 只是基座的 ONNX 转换与量化，它的[仓库元数据](https://huggingface.co/api/models/Xenova/opus-mt-en-zh)里**没有 license 标签**。转发它的文件会把「许可声明缺失」一起带进来。
- 所以用 `tools/models/export-opus-mt.py`（optimum + onnxruntime 量化）从基座导出 int8 ONNX，并记录：基座 commit、导出工具版本、量化配置、产物 SHA-256（`tools/models/onnx/export-record.json`）。许可按各基座 model card 的声明执行；署名与改动说明写在随权重发布的 `NOTICE`（`tools/models/onnx/NOTICE`）里。

**导出实测（2026-12-14，本机 CPU；权重在仓库外，合计 296,773,935 B）**

| | en→zh | zh→en |
|---|---|---|
| 基座 commit | `408d9bc4` | `cf109095` |
| encoder / decoder | 52,736,544 B / 93,227,022 B | 52,736,543 B / 93,227,021 B |
| 合计（含 `source.spm` + `vocab.json`） | 148,387,792 B | 148,386,143 B |
| Tatoeba 测试集前 300 句 BLEU / chrF（本次 int8） | 75.66 / 62.61 | 76.84 / 85.06 |
| 同上（fp32 基线） | 77.60 / 64.60 | 81.20 / 87.81 |
| 同上（Xenova 那份 int8） | 72.60 / 59.55 | 77.88 / 85.69 |
| 容器每 token（20 段语料，4 线程） | 约 5–8 ms | 约 7 ms |

- decoder 比 Xenova 那份（60 MB）大 33 MB：lm_head 的权重在这里是一份独立的 int8 常量。Xenova 那份把 lm_head 与词嵌入去重，
  解码每一步都要在 `If` 分支里把 33 MB 的嵌入转置一遍（ORT 不在子图里做常量折叠），容器实测慢约 3 倍（en→zh 26.6 ms/token）。
- **导出环境不要装 `accelerate`**：装了它，导出时会把 lm_head 与词嵌入去重成 `Transpose(共享权重)`，量化器认不出这是常量，
  decoder 变成约 193 MB 且每步动态量化。脚本导出后会检查并直接失败。
- 质量与 Xenova 那份互有胜负（en→zh 高 3.1 BLEU，zh→en 低 1.0 BLEU），都在 fp32 基线附近几个 BLEU 内。

**下载**（D9）：`HttpURLConnection` + `Range` 续传（工程没有 Kotlin 侧 HTTP 客户端，不为此新增 OkHttp）；应用内下载、设置页可见进度；不做前台服务。

### 5.4 许可

`THIRD-PARTY-NOTICES.md` 增登：

| 组件 | 许可 | 备注 |
|---|---|---|
| onnxruntime-android 1.32.0 | MIT | AAR 自带预编译 `.so` |
| ML Kit Translate 17.0.3 | ML Kit ToS | 非 OSI；模型走 Play 服务下载 |
| opus-mt 权重 en→zh（基座 `408d9bc4`） | **Apache-2.0**（基座 model card 声明） | 署名 Helsinki-NLP / OPUS / Tatoeba-Challenge；附 `NOTICE` 写明「由本项目导出并量化为 int8 ONNX」 |
| opus-mt 权重 zh→en（基座 `cf109095`） | **CC-BY-4.0**（基座 model card 声明） | 同上；CC BY 4.0 要求**署名并标明改动**，`NOTICE` 两者都写了（[许可全文](https://creativecommons.org/licenses/by/4.0/)） |

OPUS 训练语料本身是混合许可（各语料库不同）；**两个方向的模型发布方声明不同**（Apache-2.0 / CC-BY-4.0），本项目按各基座 model card 的声明执行并保留署名。
若要更严格的立场，替代是 Bergamot 的 MPL-2.0 模型 —— 不在本规格范围内。

## 6. 批次

每批一个提交、`versionCode` +1（规则见 `VERSION-NOTES.md` §一；当前 532，B2 起顺延）。B0 不占号（预研不落 main）。

| 批 | 范围 | 验收钉子 | 回滚 |
|---|---|---|---|
| **B0 预研**（已完成） | 三件 AGP 行为、两个 AAR 的 `minSdk`、ML Kit 真机下载与翻译、ORT 容器 + 真机计时、20 段文本质量对比 | 记录见 [`review/local-mt-spike-2026-12-13.md`](../../review/local-mt-spike-2026-12-13.md)；结论已回写 §3.1 / §5.1 / §5.2 / §7 | 删 `review/` 里的记录（实验工作区在仓库外） |
| **B1 变体骨架** ✅ **已落地（2026-12-14 / versionCode 532）** | flavor 维度 + **只有 `standard`**；注册表 `gradleVariant` / `outputSubdir`；任务改名；CI 腿、`assemble.sh`、`fast-check.sh`、`.so` 护栏、APK 名、标签占位符 | `variants-test.sh` / `variant-matrix.py --check` / i18n 绿；`assembleStandardDebug` 出包，包名与 APK 名与改动前逐字相同 | 删 flavor 块与注册表新字段 |
| **B2 后端注册表** ✅ **已落地（2026-12-14 / versionCode 542）** | `:translate` 的 `TranslateBackend` / 路由 / `NOT_READY` / 缓存变体 / 侧栏与设置页按注册表渲染；**标准版行为逐字不变** | 现有钉子全绿（`SettingsSpecTest` / `TranslateEngineTest` / `TranslateSchedulerTest` / `TranslatorCacheVariantTest` / `SideRailWiringTest`）；新增「本地码不进 Rust」「未知码回落 MyMemory」两条钉子 | 恢复枚举遍历与单引擎 install |
| **B3 `onnx`**（本会话拆成两刀） | **第一刀 ✅ 已落地（543）**：`:translate-onnx` 模块核心（分词 / 解码 / 推理 / 模型仓库 / `OnnxBackend`）；<br>**第二刀 ✅ 已落地（547）**：flavor + `abiFilters` + flavor 源集接线（本地后端注册 / 模型管理块 / 文案）+ 设置页渲染 `configBlock` + 注册表两条（`publish` 全 false）+ CI 腿；<br>**收尾第一段 ✅ 已落地（548）**：导出脚本在本机（CPU）导出两个方向的 int8 权重（合计 296,773,935 B），与 fp32 / Xenova 对拍（§5.3），清单 / `NOTICE` / 导出记录入库；<br>**未落地**：上传到 Release `models-onnx-v1`、真机并排、打开 `publish` | `:translate-onnx` 单测；`assembleOnnxDebug` 出包；真机并排（standard / onnx / mlkit 空壳） | 删 flavor 与模块 |
| **B4 `mlkit`** | 同上，换 ML Kit | 同上 | 同上 |
| **B5 收口** | 注册表 `publish` 打开、渠道表 Edition 列、发布页「三选一」说明、i18n 扫 flavor 源集、`THIRD-PARTY-NOTICES.md`、根 README 下载页、skill 与 `BUILD-NOTES.md` §10.6 / `modules-design.md` §0.9 指针 | `variants-test.sh` 新断言；`check-i18n --min-coverage 100`；CI 全绿 | 逐项回退 |

**B0 已完成（2026-12-13）**，实测数据与踩坑过程在 `review/local-mt-spike-2026-12-13.md`。要点：

- `beforeVariants` **没有** `applicationIdSuffix`（编译失败），改用 `onVariants` 的 `variant.applicationId.set(...)`；其余 Gradle 行为（标签占位符、versionName 顺序、白名单、flavor 专属依赖、APK 路径）都符合预期。
- 两个 AAR 的 `minSdk` 都不高于工程（onnxruntime-android 24、ML Kit 21，传递依赖 ≤ 21），**不用抬 minSdk**。
- ML Kit 在这台机上可用且快：GMS 可用，模型下载成功，20 段平均 137 ms/段。
- opus-mt int8：容器 15–46 ms/token、真机 25.9 ms/token，单段 1–6 s，native heap 约 560 MB；质量明显弱于 ML Kit，代码段落会重复循环。
- MyMemory 当日额度用尽（容器 429、设备侧 quota warning），20 段对比只覆盖 ML Kit 与 opus-mt。

## 7. 风险门禁

| 风险 | 门禁 |
|---|---|
| 单槽 20 分钟上限 | 两个新 release 变体的 R8 只在 CI 验（本地只打 debug 变体）；`assembleStandardDebug` 与 `assembleStandardPerfBeta` 仍分开两次调用 |
| CI 腿数 | compile / package 腿 stable 5→7、beta 4→5（onnx 的两条；mlkit 落地时再各 +1）；每腿一个 job（一个 Gradle 进程编多个变体会 OOM，2026-11-24 的教训） |
| 包体 | `onnx` 约 +36 MB（arm64 `libonnxruntime.so`）、`mlkit` 约 +16 MB（arm64 `libtranslate_jni.so`）；**必须 `abiFilters "arm64-v8a"`**，否则四个 ABI 共 +213 MB。`apk-stats.py` 的类数下限不受影响，体积只记录不设上限 |
| 运行期内存与发热（B0 实测） | B0 量的是 Xenova 那份 int8：真机 25.9 ms/token、容器 15–46 ms/token，单段 1–6 s（平均约 2.9 s），native heap 约 560 MB。本项目导出的权重容器约 5–8 ms/token（Xenova 那份同一台机器 16–27 ms/token，见 §5.3），**真机未重测**；ML Kit 单段 24–330 ms。整页几十段纯 CPU 推理要几分钟 —— 依赖现有的「视口优先 + 分批插入」，必要时再加节流；NNAPI / GPU 加速未测 |
| fp32 档的取舍（待裁决） | fp32 每 token 约 9 ms（比 int8 快约 2.5 倍），但模型 446 MB、峰值 RSS 约 1.1 GB。是否作为可选档位由产品定 |
| 模型可达性 / 许可 | D10：自导出 + GitHub Releases 主地址；导出脚本、清单与 `NOTICE` 已落地（548），**权重上传到 Release `models-onnx-v1` 并真机验收之前不开 `publish`**；两个方向许可不同（Apache-2.0 / CC-BY-4.0，§5.4） |
| ML Kit 的 Google 前提 | 发布页写清；应用内 `NOT_READY` 分类提示；验收时关掉 VPN 走一遍失败路径 |
| 覆盖安装后的残留 | 切回标准版后模型文件留在私有目录（标准版没有入口清理）；设置里的本地码回落 MyMemory，缓存变体换了所以会重翻 —— 行为可接受，验收时确认 |

## 8. 已知缺口

- 镜像列表机制在，首版没有国内镜像；GitHub Release 资产在国内可能慢，验收时记录模型下载耗时。
- `onnx` / `mlkit` 没有 dev / trial / perfBeta 变体（D6）；本地引擎的性能结论只能在 CI 的 release 变体上取。
- 三个 edition 的缓存不共享（D7）：用户覆盖安装换 edition 后会整库重翻一次。
- 切回标准版后模型文件留在私有目录，没有入口清理（标准版「缺席不留痕」）。
- 本地引擎没有术语表；opus-mt 在专业术语上偏弱，占位符保护只挡 URL / `@` / `#` / SHA。
