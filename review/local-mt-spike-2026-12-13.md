<!-- 过程材料（B0 预研，2026-12-13）。结论已回写 docs/specs/local-translation-editions-design.md；
     本文只留实测数据与踩坑过程，按 docs/README.md §二 放 review/。 -->

# 本地机器翻译 B0 预研记录（2026-12-13）

对应规格：`docs/specs/local-translation-editions-design.md` §6 的 **B0**。全部实验在临时工作区
`/root/b0-scratch/`（不入库）：`agp-probe/`（AGP 行为）、`mt-probe/`（真机探针 App `probe.mt`）、
`aar/`、`models/`、`venv/`，脚本 `variant.py` / `opusmt.py` / `make_corpus.py` / `mymemory*.py`。
设备：OnePlus PJD110 / Android 16 / arm64-v8a；容器 aarch64 proot；AGP 9.0.0 / Gradle 9.1.0 / JDK 21。
**`/root/Branchbase` 的代码、注册表、构建配置未改。**

## 1. AGP 9.0.0 的三件行为（实测）

| 行为 | 结论 | 证据 |
|---|---|---|
| `beforeVariants` 里设 `applicationIdSuffix` | ❌ **API 不存在，脚本编译失败**（不是不生效） | `Unresolved reference 'applicationIdSuffix'`；`javap` 查 `gradle-api-9.0.0.jar`：`ApplicationVariantBuilder` 只有 `debuggable / profileable / dependenciesInfo / androidResources`，8.7.3 也一样 |
| 替代：`onVariants { variant.applicationId.set("$base.$edition$btSuffix") }` | ✅ 对 merged manifest、`BuildConfig.APPLICATION_ID`、`aapt2 dump packagename` 三处都生效；`--configuration-cache` 可用 | `probe.app.onnx.beta` / `probe.app.beta` / `probe.app.dev` / `probe.app`（release） |
| 标签占位符 `${appLabel}${channelLabel}` | ✅ 两方拼接，不互相覆盖 | `Probe onnx beta` / `Probe onnx` / `Probe beta` / `Probe dev` |
| versionName | ✅ flavor 后缀在前、build type 后缀在后 | `1.0-onnx-Beta` / `1.0-onnx` / `1.0-mlkit-Beta` |
| `beforeVariants { enable = false }` 白名单 | ✅ 被关掉的组合任务不存在；聚合任务只编留下的组合 | `Task 'processOnnxDevManifest' not found`；`:app:assembleDev` 只有 `standardDev` |
| flavor 专属依赖配无 flavor 库模块 | ✅ 正反两面都成立 | `compileStandard/Onnx/MlkitDebugKotlin` 全过；`main` 引用 `:lib` 时 standard 报 `Unresolved reference`；解包 dex：`LibMarker` 只在 onnx APK 里 |
| APK 路径与文件名 | ✅ | `app/build/outputs/apk/<flavor>/<buildType>/`，`outputFileName` 生效 |

坑：`variant.buildType` 在 AGP 9 是 `String?`；flavor 后缀 + build type 后缀是 AGP 原生顺序，但 DSL 写法**不能按 build type 条件化**，所以「正式版三个 edition 共用包名」只能靠 `onVariants` 覆盖；`initWith(debug)` 会把 `versionNameSuffix` 一起复制（Branchbase 的 `dev` 自己写了 `-dev`，不受影响）；玩具工程的 `applicationId` 至少要一个 `.`，否则 release 在 manifest merger 阶段失败。

## 2. 两个 AAR 的 minSdk 与体积（实测解包）

| AAR | minSdk | arm64 `.so` | 四个 ABI 合计 |
|---|---|---|---|
| `com.microsoft.onnxruntime:onnxruntime-android:1.32.0` | **24**（= 工程 `minSdk`，不用抬） | 36.31 MB | 150.4 MB |
| `com.google.mlkit:translate:17.0.3` | 21 | 16.36 MB | 62.6 MB |
| ML Kit 传递依赖（play-services-base / basement / tasks、mlkit common、firebase-components、transport-runtime） | ≤ 21 | 无 `.so` | — |

onnxruntime 的 POM **没有传递依赖**；ML Kit 的 POM 带 `play-services-base:18.5.0`、`okhttp:3.0.0` 等。

**必须 `abiFilters "arm64-v8a"`**：不筛 ABI 时探针 APK 的原生库有 213 MB（只留 arm64 是 52.8 MB）。

## 3. opus-mt ONNX 在容器里跑通（同一颗 CPU）

模型：`Xenova/opus-mt-{en-zh,zh-en}` 的 `encoder_model_int8.onnx` + `decoder_model_merged_int8.onnx`（约 113 MB / 方向）。
**这是 B0 的实验对象，不是最终分发物**（D10：正式权重自己从 Helsinki-NLP 基座导出）。

分词口径踩了两个坑：

1. **不能用 `source.spm` 自己的 id**。源 / 目标 SPM 的 id→piece 几乎全不同（32000 条里 31996 条不一致），模型用的是 `vocab.json`（65001 条）。正确口径：`source.spm` 出 piece → `vocab.json` 查 id（编码）；`vocab.json` 反查 piece（解码）。用错时 int8 与 fp32 都输出乱码，看起来像「量化坏了」。
2. **`tokenizer.json` 不能当实现依据**。它是 Unigram 模型，且 `normalizer.precompiled_charsmap = null`，HF `tokenizers` 0.23 加载时直接 panic（`Precompiled: Error("invalid type: null, expected a borrowed string")`）。Kotlin 侧要自己解析 `source.spm`（SentencePiece BPE 的 piece + score）+ `vocab.json`。

解码：merged decoder + `use_cache_branch`（第一步 `false`、past 全空，模型自己算 encoder 的 K/V；之后 `true`，decoder KV 用上一步的 `present`、encoder KV 用第一步的 `present`），贪心并屏蔽 pad。

量化档对比（同一句 35 token 输入 / 29 token 输出，4 线程）：

| 档 | 体积（enc+dec） | ms/token | 峰值 RSS | 备注 |
|---|---|---|---|---|
| int8 | 113 MB | 23.3（槽位空闲）/ 46–53（与构建并行） | 578 MB | 译文与 fp32 基本一致 |
| quantized | 113 MB | 45.9（与构建并行） | 569 MB | 与 int8 同源，输出一致 |
| uint8 | 113 MB | 48.0（与构建并行） | 569 MB | 术语更差（「安格丽特客户端」） |
| q4f16 | 160 MB | 39.5（与构建并行） | 664 MB | 术语更差 |
| fp16 | 223 MB | 64.0（与构建并行） | 1194 MB | 译文同 fp32 |
| fp32 | 446 MB | **9.1**（槽位空闲） | 1113 MB | 基准 |

只有 int8 与 fp32 在槽位空闲时重测过；其余档位是在 Gradle 构建并行时测的，只能横向看。**fp32 每 token 快约 2.5 倍，但体积 4 倍、内存 2 倍**。

20 段语料（14 段英→中、6 段中→英）走 int8：容器内 15–46 ms/token，单段估算 1.1–6.3 s（平均 2.9 s）；
**代码段落会进重复循环**（`en08`、`en11` 顶到 200 token 上限）。

## 4. 真机探针 `probe.mt`

| 项 | 结果 |
|---|---|
| GMS | `isGooglePlayServicesAvailable` = 0（可用） |
| ML Kit 模型 | `downloadModelIfNeeded` en↔zh 都成功；首轮下载耗时**没取到**（日志被 logcat 环形缓冲冲掉），模型落盘后再启动是 54 / 19 ms |
| ML Kit 翻译 20 段 | 全部成功，单段 24–330 ms，平均 137 ms |
| ORT（int8，AAR） | encoder 7.2 ms；decoder 30 步 776.9 ms → **25.9 ms/token**；native heap 558 MB、Java heap 33 MB |
| ORT 输出 | 与容器内 Python 差 1 个 token（「读问题 调出请求」vs「读问题和调出请求」，近似平局），译文有效 |
| 设备侧下载 | HF 的 60 MB decoder 用时 16.8 s（约 3.6 MB/s，走 VPN） |

logcat 经验：这台机的 main 缓冲被定位日志刷得很快，隔几十秒再读就丢了。要么边跑边落盘
（`timeout 75 logcat -s TAG > /sdcard/Download/x.log`），要么让 App 自己写文件；`/app/launch` 对已在运行的
Activity 只是恢复，不会重跑 `onCreate`，要 `am force-stop` 后再启动。

## 5. 质量对比（20 段）

**MyMemory 本次没取到**：容器出口 429；设备侧返回「YOU USED ALL AVAILABLE FREE TRANSLATIONS FOR TODAY」。
它是现状默认后端，按既有口径（句子库匹配、质量一般）看待，下表只比 ML Kit 与 opus-mt。

| id | 方向 | 原文（前 50 字） | ML Kit（ms） | opus-mt 估算（ms） | ML Kit 译文（前 70 字） | opus-mt 译文（前 70 字） |
|---|---|---|---|---|---|---|
| en00 | en→zh | A third-party GitHub client for Android. Jetpack C… | 330 | 2594 | 适用于Android的第三方GitHub客户端。 Jetpack在JNI上的生锈核心（OAuth，Github API，Libgit2，HT… | 由第三方 GitHub 客户端为 Android 。 Jetpack Compide UI 位于 JNI 之上的 Rust 核心( OAut… |
| en01 | en→zh | Chinese is the authoritative language. The full do… | 110 | 2941 | 中文是权威语言。 完整的文档 - > Readme.zh.md和Docs / Specs /  - 的所有内容都是用>中文编写的，首先维护，… | 中文是权威语言。完整的文件(>README.zh.md)和文件/图集/图集下的所有文件都用中文写成,首先保存,然后在两者不同时取胜。本页是外… |
| en02 | en→zh | Full test matrix (since 2026-11-24): five channels… | 172 | 3980 | 完整的测试矩阵（自2026-11-24以来）：五个频道，五个独立的应用程序ID，所以它们所有>它们都依靠数据，登录状态和通知停留隔离。 稳定… | 完整的测试矩阵(自2026-11-24年起):五个频道,五个独立的应用程序代号,因此所有 > 它们都同时安装—— 数据、 签名状态和通知保持… |
| en03 | en→zh | Platform: Android 7.0+ (minSdk 24), phones and tab… | 130 | 3343 | 平台：Android 7.0+（Minsdk 24），手机和平板电脑。  - 自动构建的Apks需要您自己的GitHub OAuth应用程序… | 平台:7.0+(minSdk 24)、电话和平板电脑。 自建APK需要您自己的GitHub OAUT App, 设备流启动(应用程序只使用公… |
| en04 | en→zh | Directions, not release commitments. The detailed … | 83 | 1293 | 方向，不是释放承诺。 详细的中文规范是Docs / Specs /Build-notes.md§10.6（中文是权威的）。 | 中国的详细规格载于文件/规格/BUILD-NOTES.md §10.6(中文本具有权威性)。 |
| en05 | en→zh | The variant registry (tools/build/variants.json) k… | 118 | 1310 | 变体注册表（Tools / Build / Variants.json）将其视为矩阵爆炸：仅列出了实际组合，并在稍后添加版本不重写释放工作流… | 变式登记册(工具/建造/变体.json)使这一数据不成为矩阵爆炸:只列出实际组合,以后再加一个版本不会改写发布工作流程。 |
| en06 | en→zh | main does not keep libbranchbase_core.so; packagin… | 210 | 6304 | 主要不保持libbranchbase_core.so; 丢失时，包装任务快速失败，并且错误消息指向工具/构建/ fetch-core.sh（… | 主控器不保持 libbranchbase_core. so; 包装任务丢失时会快速失败, 错误信息指向工具/ 建设/ 获取核心. sh (获… |
| en07 | en→zh | MIT — see LICENSE. Third-party components are decl… | 90 | 2414 | MIT  - 见许可证。 第三方组成部分在第三名 - 诺特州宣布.MD; 其中两个不是MIT：Sora编辑器（LGPL-2.1）和Libgi… | 第三方部件在第三-巴黎-诺特基斯.md中申报;其中两个不是麻省理工学院:Sora编辑(LGPL-2.1)和libgit2(GPL-2.0,但… |
| en08 | en→zh | pub mod anthropic; pub mod gemini; pub mod mymemor… | 24 | 5920（顶到 200 token 上限） | 酒吧Mod人类; 酒吧Mod Gemini; PUB Mod MyMemory; Pub mod Openai_chat; PUB MOD提… | 酒馆:人类学的现代;宝石的现代;药店:现代的古代古代古代古代古代古代古代古代古代古代古代古代古代古代古代古代古代古代古代古代古代古代古代古代… |
| en09 | en→zh | pub fn code(self) -> &'static str { match self { P… | 88 | 2282 | PUB FN码（SELE） - >＆'静态str {patment self {provider :: mymemory =>“myMemo… | otherfn code(self) - > &'static str { 匹配自我 { 提供者: 我的记忆 {} @ "mymemory"… |
| en10 | en→zh | pub fn code(self) -> &'static str { match self { P… | 198 | 1870 | PUB FN代码（SELE） - >＆'静态str {patment self {protocol :: Openaichat =>“Ope… | 规程: OpenAiResponses {proficial-responses} 协议: 人类的讯息 协议: 基因 |
| en11 | en→zh | let broken = Options::parse("not json at all"); as… | 80 | 5900（顶到 200 token 上限） | 假装=选项::解析（“根本不是JSON”）; assert_eq！（backne.provider（），提供者:: mymemory）; | let broken = option::parse ("not json at all"); resp_eq! (broken. supp… |
| en12 | en→zh | use crate::error::{CoreError, Result}; use std::pa… | 66 | 1565 | 使用crate ::错误:: {coreError，结果}; 使用std ::路径::路径; 使用std :: sync :: rwlock… | 使用板箱:{CoreError, 结果}; 使用标准标准: path: Path; 使用标准标准:: sync: RwLock; 使用标准:… |
| en13 | en→zh | static SHARED_HTTP: ClientSlot = RwLock::new(None)… | 65 | 1696 | static shared_http：clientslot = rwlock :: new（无）; 静态upload_http：client… | 静态 SHARED_HTTP:客户端Slot = RwLock: New( 零); 静态 UPLAD_ HTTP: 客户端Slot = Rw… |
| zh00 | zh→en | 中文原版（权威）：英文 README.md 是面向外部读者的译本。 > 两版不一致时，以本文件与 d… | 151 | 3024 | Chinese original (authority): English readme.md is a translation of ex… | Original in Chinese (Authority): English README.md is a translation fo… |
| zh01 | zh→en | 第三方内容单独声明：非本项目自研的内容（vendored 文件与构建依赖）允许随仓库分发， 但必须在… | 179 | 2648 | Third-party content separately state: Non-this project self-research c… | Third party content separate declaration: Non-project self-researched … |
| zh02 | zh→en | 两者的当前用法（未修改 + 动态链接）、合规依据与「换用法时要重新判什么」都写在 THIRD-PAR… | 86 | 2277 | The current usage (not modified + dynamic link), the compliance basis … | The current usage of both (without changing + dynamic links), the basi… |
| zh03 | zh→en | 关于「Branchbase」这个名字与图标：名称与图标是本项目的标识，不在 MIT 授权范围内 > … | 183 | 2360 | About "Branchbase" name and icon: Name and icon are identified by this… | The name and icon for "Branchbase" is: name and icon are the identifie… |
| zh04 | zh→en | 基线见 docs/specs/modules-design.md §0：能力成模块 —— 一个用户可… | 172 | 2153 | Baseline see DOCS / SPECS / MODULES-Design.md §0: Ability to become a … | The baseline is found in docs/specs/modules-design.md §0: Capability t… |
| zh05 | zh→en | 为什么：模块化不是为了编译速度，是为了让一个能力可以被整体关掉、换掉、以后变成插件。 只有「可整体移… | 203 | 2348 | Why: Modularization is not for compilation speed, in order to make one… | Why: modularization is not about the speed of compilation, but about t… |

小结：

- **ML Kit 明显更好**：句子通顺、术语基本对（偶有「rust core → 生锈核心」这类错）；中→英可读但有硬伤（「随仓库分发」→「allows the warehouse to be divided」）。
- **opus-mt 可用但弱**：英→中术语错得多（Branchbase→分公司、pull requests→调出请求、releases→释放、MIT→麻省理工学院），代码段落会重复循环；中→英逐字但可读。
- 两套对**代码段落**都不行；应用侧靠占位符保护与判定引擎（代码块不进候选）兜住，不靠引擎。

## 6. 回写规格的内容

1. §3.1：包名改用 `onVariants { variant.applicationId.set(...) }`（`beforeVariants` 无此 API）；其余 Gradle 行为按上表落地。
2. §5.1：分词器改为解析 `source.spm` + `vocab.json`（不是 `tokenizer.json`）；补 merged decoder 的 `use_cache_branch` 解码口径；补 `abiFilters "arm64-v8a"`。
3. §7：包体与运行期内存两行换成实测数；新增「fp32 档取舍待裁决」。

## 7. 遗留

- MyMemory 的 20 段对比（等当日额度恢复）。
- ML Kit 首轮下载耗时与落盘体积（要测得先 `deleteDownloadedModel`）。
- NNAPI / GPU 加速未测。
- fp32 档（9 ms/token、446 MB、1.1 GB RSS）是否值得作为可选档位，需要产品裁决。
