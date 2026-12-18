# 第三方内容声明 · Third-Party Notices

本项目（Branchbase Android）自身以 **MIT** 发布 —— 见 [`LICENSE`](LICENSE)。

本文件声明**不是本项目自研**的内容。规矩只有一条：

> **非 MIT 的内容允许随仓库分发，但必须在本文件单独声明，并写清来源于哪个仓库。**

分两类列，因为「许可证义务跟着什么走」不一样：

| | 是什么 | 义务跟着谁走 | 在哪一节 |
|---|---|---|---|
| **vendored** | 文件本体就在仓库里（图标、CSS…） | 跟着**仓库**走 | §一 |
| **依赖** | 走 Gradle / Cargo 解析，源码不在仓库里 | 跟着**打进 APK 的二进制**走 | §二 |

> **为什么依赖也要列**：`:editor` 的 Sora Editor 是 **LGPL-2.1**、Rust 侧 vendored 编译的
> libgit2 是 **GPL-2.0（附链接例外）**——两者都会一起进 APK。只声明 vendored 文件、
> 漏掉这两条，等于声明了一半，而且漏掉的恰好是义务最重的那一半。

---

## 一、随仓库分发的第三方文件（vendored）

| 内容 | 许可证 | 上游仓库 | 在本仓库的位置 |
|---|---|---|---|
| `git-branch` 图标（启动图标前景） | MIT | [feathericons/feather](https://github.com/feathericons/feather) | `app/src/main/res/drawable/ic_launcher_foreground.xml`（文件头已注明来源） |
| GitHub Markdown 浅色样式（按 Primer 色板裁剪重写，非逐字拷贝） | MIT | [sindresorhus/github-markdown-css](https://github.com/sindresorhus/github-markdown-css) · [primer/primer](https://github.com/primer/primer) | `app/src/main/assets/github-markdown-light.css` |
| README 深色覆盖 CSS（`.markdown-body` / `.pl-*` 语法令牌等） | MIT | 同上 | `ui/repository/ReadmeWebView.kt` 的 `README_DARK_CSS` |
| Primer 设计令牌（GitHub 的色板与语义角色取值） | MIT | [primer/primer](https://github.com/primer/primer) | `theme-api/src/main/java/com/branchbase/ui/theme/ThemePalette.kt`、`theme-api/src/main/java/com/branchbase/ui/theme/Color.kt`（versionCode 435 起在 `:theme-api` 模块） |
| 通知小图标（下载箭头；形状对齐 Material 的 `file_download`） | Apache-2.0 | [google/material-design-icons](https://github.com/google/material-design-icons) | `app/src/main/res/drawable/ic_stat_download.xml` |
| `Outfit` 可变字体（仅 latin 子集，100–900 字重，32 KB） | SIL OFL 1.1 | [Outfitio/Outfit-Fonts](https://github.com/Outfitio/Outfit-Fonts) | `site/fonts/outfit-latin.woff2`、`site/fonts/OFL.txt`（随附完整许可证） |
| `LXGWWenKaiScreen.ttf`（霞鹜文楷屏幕阅读版 v1.530，26,095,590 B；**versionCode 408 起不随 APK 分发，用户首次使用时下载**） | SIL OFL 1.1（含保留字体名与附加许可） | [lxgw/LxgwWenKai-Screen](https://github.com/lxgw/LxgwWenKai-Screen) · 主仓库 [lxgw/LxgwWenKai](https://github.com/lxgw/LxgwWenKai) | 下载宿主：GitHub Release `font-lxgw-wenkai-v1.530`（[该 release](https://github.com/SunsetRNE/Branchbase-Android/releases/tag/font-lxgw-wenkai-v1.530) 内附 `OFL.txt`）；App 内保留 `app/src/main/assets/fonts/OFL.txt`（随附完整许可证） |
| Material Design 图标几何（119 枚常用图标 + 查看器的 close；逐字取自 AndroidX `material-icons-core` / `material-icons-extended` 1.7.8） | Apache-2.0 | [androidx/androidx](https://github.com/androidx/androidx) · [google/material-design-icons](https://github.com/google/material-design-icons) | `ui-kit/src/main/java/com/branchbase/ui/icons/BranchbaseIcons.kt`（versionCode 436 起在 `:ui-kit` 模块）、`imageviewer/.../ImageViewerIcons.kt`（生成脚本 `tools/icons/generate.py`） |
| `house` 图标（仓库页底栏第一格；描边，2 单位线宽、圆头圆角，几何逐字取自上游 `icons/house.svg`，2026-12-19 取） | ISC | [lucide-icons/lucide](https://github.com/lucide-icons/lucide) | `ui-kit/src/main/java/com/branchbase/uikit/icons/LucideIcons.kt`（文件头已注明来源；许可证原文见本节末尾） |
| TextMate 语法文件 24 个（代码高亮用：Kotlin / Java / Rust / C / C++ / Python / JavaScript / TypeScript / Go / Shell / JSON / YAML / TOML / HTML / CSS / XML / SQL / Dockerfile / Ruby / PHP / Swift / C# / Lua / Markdown；versionCode 603 起，609 补 Markdown；**除下列改动外原样分发**：XML 的 `comments` 规则把误放进 `captures` 的 `end` / `name` 挪回规则层（623）；YAML 换成 Red Hat 的自包含语法（624）；C# `await`、CSS 选择器、JS / TS `var-expr`、Markdown 删除线里的变长 look-behind 改写成定长（625）） | MIT | [microsoft/vscode](https://github.com/microsoft/vscode) `957385e0`（21 个，各内置扩展 `package.json` 的 `license` 字段均为 MIT）· [fwcd/vscode-kotlin](https://github.com/fwcd/vscode-kotlin) `4a7c1538` · [tamasfe/taplo](https://github.com/tamasfe/taplo) `08f343be`（TOML）· [redhat-developer/vscode-yaml](https://github.com/redhat-developer/vscode-yaml) `55ca5c6a1e76`（YAML） | `editor/src/main/assets/textmate/grammars/*.tmLanguage.json`；四份许可证原文随附在同目录（`LICENSE-vscode.txt` / `LICENSE-vscode-kotlin.txt` / `LICENSE-taplo.txt` / `LICENSE-redhat-yaml.txt`） |

> 字体是**原样分发**（未裁剪、未改字形）：OFL 允许随软件一起再分发，保留字体名
> 「霞鹜 / 霞鶩 / 落霞孤鹜 / 落霞孤鶩 / LXGW」只约束**修改版**；本仓库不做子集化，
> 所以不触发改名义务。上游给了一条附加许可（子集/转 WOFF 也可保留字体名），
> 我们这条路用不到，但许可证原文已随附在 `assets/fonts/OFL.txt`。
>
字体**不再内置于 APK**（25MB 移出基础包）：设置 → 语言 里首次选择该档时才下载并校验
SHA-256，失败 / 离线时回落系统字体，可重试。`-PdefaultFont=wenkai`（或 CI 的 `default_font`）
的验证包会在首启后**后台**尝试下载并启用，包体与普通包一致；用户仍可在设置里切回系统字体。
下载规格（URL / 字节数 / SHA-256）见 `docs/specs/BUILD-NOTES.md` §10.8。

> **Lucide（ISC）** —— 上表 `house` 图标的许可证原文（上游 `LICENSE` 的 ISC 部分；`house` 不在上游列出的
> Feather 派生清单里，所以不涉及 Feather 的 MIT）：
>
> ```
> ISC License
>
> Copyright (c) 2026 Lucide Icons and Contributors
>
> Permission to use, copy, modify, and/or distribute this software for any
> purpose with or without fee is hereby granted, provided that the above
> copyright notice and this permission notice appear in all copies.
>
> THE SOFTWARE IS PROVIDED "AS IS" AND THE AUTHOR DISCLAIMS ALL WARRANTIES
> WITH REGARD TO THIS SOFTWARE INCLUDING ALL IMPLIED WARRANTIES OF
> MERCHANTABILITY AND FITNESS. IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR
> ANY SPECIAL, DIRECT, INDIRECT, OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES
> WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN AN
> ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION, ARISING OUT OF
> OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THIS SOFTWARE.
> ```
>
> 判断口径：**只放「能指出上游」的文件**。剩下的图标与图形都是本项目自绘
> （例如 `ic_launcher_background.xml` 就是一个纯色 rect），自绘的不进这张表 ——
> 表里每多一条无法核对的来源，这份声明的可信度就低一分。

## 二、构建依赖（会进 APK 的二进制）

### 2.1 非 MIT 的两条（重点）

| 组件 | 版本 | 许可证 | 上游仓库 | 引入位置 |
|---|---|---|---|---|
| **Sora Editor**（代码编辑器：TextMate 高亮 / 行号 / 折叠） | `0.23.6` | **LGPL-2.1** ⚠️ | [Rosemoe/sora-editor](https://github.com/Rosemoe/sora-editor) | `gradle/libs.versions.toml`（`soraEditor`）→ 只被 `:editor` 模块引用 |
| **libgit2**（clone / pull / commit / push 的 C 库，随 `git2` crate **vendored 编译**） | `1.7.2` | **GPL-2.0（附 LINKING EXCEPTION）** ⚠️ | [libgit2/libgit2](https://github.com/libgit2/libgit2) | `core/Cargo.toml`（`git2` 的 `vendored-libgit2` 特性） |

这两条当前用法为什么成立（合规姿势写下来，换用法时要重新判）：

- **Sora Editor（LGPL-2.1）**：以**未修改的库**形式动态链接（Gradle 依赖，不是把源码拷进仓库），
  因此本项目的 MIT 声明不受影响；只有**修改库本身**才会触发 LGPL 的传染条款。
  封装边界也刻意留好了：第三方编辑器库**只**在 `:editor` 模块声明，主应用不直接依赖它
  （见 `editor/build.gradle.kts` 的文件头），换库或删除时只动这一个模块 + 关于页那一行痕迹。
- **libgit2（GPL-2.0 + 链接例外）**：例外条款原文允许「link the compiled version of this library
  into combinations with other programs, and to distribute those combinations without any
  restriction coming from the use of this file」。本项目通过 `git2` crate 以 `.so` 方式链接、
  **未修改** libgit2 源码 —— 其余 GPL 限制（改库、单独分发库）本项目都不涉及。

### 2.2 玻璃悬浮导航栏实现声明

**液态玻璃的材质与采样来自上游 [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（Apache-2.0）**：库本体 `io.github.kyant0:backdrop` 作为**未修改的 Gradle 依赖**引入（见 §2.3），**栏的结构与运动**则按 §2.2.1 从同一仓库的 catalog 示例**移植进来并做了修改**。

它的选型理由是同源与合规：酷安 `16.6.4`（`com.coolapk.market`）的液态玻璃用的就是这套，AGSL 着色器逐字相同（取证见 `/root/Project-Integrated-Workspace/apk-lab/out/酷安-液态玻璃-取证报告.md`）——折射、边缘高光、厚度阴影三件事都在上游的 `RuntimeShader` 里。**酷安的代码与素材未被复制。**

### 2.2.1 栏的**结构**：上游 catalog 的移植（Apache-2.0，含修改）

上游发布物只有库（采样 + 效果）。**「液态」的另一半 —— 栏的三层结构与运动物理 —— 只存在于上游 catalog 示例工程里**，没有 Maven 坐标，因此按 §2.3 的 Apache-2.0 条款移植，并**固定在上游 commit `65ab177`（tag `2.0.1`）**：

| 本仓库文件 | 上游来源 | 改动 |
|---|---|---|
| `ui/navigation/GlassBar.kt` | `app/src/commonMain/.../catalog/components/LiquidBottomTabs.kt`、`LiquidBottomTab.kt` | 改为按 `GlassBarItem` 列表驱动（上游是索引 + 调用方 `content`）；末尾手柄（⋮）作为额外一格、不是滑块目标；配色改走 Primer 主题角色；无采样层时退回实心胶囊 |
| `ui/navigation/LiquidGlassDrag.kt` | `.../catalog/utils/DampedDragAnimation.kt`、`DragGestureInspector.kt`、`InteractiveHighlight.kt`、`Coroutines.kt` | 速度时间戳改用 `SystemClock.uptimeMillis()`（不引实验性 `kotlin.time.Clock`）；**指针高光的画法降级**（见下） |

指针高光的降级不是选择而是被版本逼的：上游 `InteractiveHighlight` 用 `com.kyant.backdrop.RuntimeShader` 写 AGSL 画高光团，而本项目锁定的 `backdrop` `1.0.6` **没有导出** `RuntimeShader` / `asComposeShader` / `isRuntimeShaderSupported`（`javap` 实测公开面只有 `RuntimeShaderCache`、`ShadersKt`）。故改用 Compose 原生 `Brush.radialGradient` + `BlendMode.Plus` 复现同一件事：位置、半径、颜色、加色混合与按下同步一致，只有衰减曲线由 `smoothstep` 变为线性。降级理由同样写在 `LiquidGlassDrag.kt` 的文件头与 `GlassBackdropTest` 的钉子注释里。

Branchbase 自己的部分只有薄薄一层，落在 `ui/navigation/`：

- `Backdrop.kt`：`LocalBackdrop`（把上游 `LayerBackdrop` 下发给栏）+ 玻璃参数的真源（容器尺寸 / 容器折射 / 滑块折射 / 形变与物理）；
- `NavigationShell.kt`：**悬浮形态** —— 内容铺满、栏覆盖，给内容挂上游的 `layerBackdrop`；栏不可见时不挂（省掉一次整页离屏绘制）；
- `GlassBar.kt`：**三处底部导航共用的玻璃胶囊** —— 三层结构（容器玻璃 / 染色录制层 / 采样合体的液态滑块）、主题色叠层、拖动与按压物理、API 降级（`blur` 31+ / `lens` 33+，更低版本退回主题色胶囊）。主界面 / 仓库页 / 个人页都走它，`GlassNavigationBar` 只是薄包装。

**1.1.24–1.2.2 的 `LiquidGlassSurface.kt` 已删除**：那个原生 `View` 只画分层渐变与描边，而这几样上游的 highlight / shadow 都做得更完整；留着等于一条栏上两套材质。它与 [SyntaxJester/DouyinLiquidGlass](https://github.com/SyntaxJester/DouyinLiquidGlass)（MIT）的关系随文件一并退出历史（当时只移植了「分层渐变 / 顶部高光 / 渐隐描边」，未复制其 LSPosed/Xposed 注入与抖音视图定位）。

### 2.3 其余依赖（均为宽松许可，非 MIT 的照样列）

| 组件 | 版本 | 许可证 | 上游仓库 |
|---|---|---|---|
| AndroidX：core-ktx / activity-compose / lifecycle / Room | `1.10.1` / `1.8.0` / `2.6.1` / `2.8.4` | Apache-2.0 | [androidx/androidx](https://github.com/androidx/androidx) |
| Jetpack Compose（BOM）、Material 3 | `2026.01.01` | Apache-2.0 | 同上 |
| WorkManager（`work-runtime-ktx`：更新清单的周期拉取） | `2.12.0` | Apache-2.0 | 同上 |
| **Backdrop（液态玻璃：backdrop 采样 + AGSL 折射 / 高光）** | `1.0.6` | **Apache-2.0** | [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) |
| shapes（上面的传递依赖：圆角形状） | `1.2.0` | Apache-2.0 | 同上 |
| Coil（图片加载，含 SVG） | `2.7.0` | Apache-2.0 | [coil-kt/coil](https://github.com/coil-kt/coil) |
| **Shizuku API（`api` + `provider`：静默安装的用户服务）** | `13.1.5` | **Apache-2.0** | [RikkaApps/Shizuku-API](https://github.com/RikkaApps/Shizuku-API) |
| kotlinx-coroutines | `1.9.0` | Apache-2.0 | [Kotlin/kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) |
| **ONNX Runtime（`onnxruntime-android`；只进 `onnx` edition 的 APK，标准版不带）** | `1.32.0` | **MIT** | [microsoft/onnxruntime](https://github.com/microsoft/onnxruntime) |
| OpenSSL（随 `openssl` crate vendored 编译，供 HTTPS） | `3.6.3` | Apache-2.0 | [openssl/openssl](https://github.com/openssl/openssl) |
| Rust crates（`core/`，含 git2 / jni / serde / reqwest / tokio / rustls 等，共 **197** 个） | 见 `core/Cargo.lock` | **MIT 或 Apache-2.0**（多数为双许可，rustls 为 `Apache-2.0 OR ISC OR MIT`） | 各自仓库，见 [crates.io](https://crates.io) 与 `core/Cargo.lock` |
| JUnit 4 | `4.13.2` | EPL-1.0（**仅 JVM 单测**） | [junit-team/junit4](https://github.com/junit-team/junit4) |
| org.json（JVM 单测里替代 android.jar 的空壳实现） | `20240303` | Public Domain | [stleary/JSON-java](https://github.com/stleary/JSON-java) |
| Espresso / androidx.test（**仅 instrumented 测试**） | `3.5.1` / `1.1.5` | Apache-2.0 | [androidx/androidx](https://github.com/androidx/androidx) |

> Rust 那 197 个 crate 不逐个抄许可全文：它们**全部**是 MIT / Apache-2.0 系（含双许可），
> 且 `core/Cargo.lock` 是完整清单 —— 声明到「清单在哪、逐个什么许可」即可，
> 抄一遍反而会随依赖升级失真。**新增非宽松许可的 crate（GPL/AGPL/SSPL…）时必须回来单列一行。**

### 2.4 运行时下载的第三方内容（不进仓库、不进 APK）

`onnx` edition 的端侧翻译模型：用户第一次用到时才从本仓库的 GitHub Release `models-onnx-v1` 下载到
`filesDir/translate/models/onnx/`。权重由本项目用 [`tools/models/export-opus-mt.py`](tools/models/export-opus-mt.py)
从 Helsinki-NLP 基座导出并量化为 int8 ONNX（不是转发别人的转换文件）；清单 `tools/models/onnx/models.json`、
署名 `tools/models/onnx/NOTICE`、导出记录 `tools/models/onnx/export-record.json`（2026-12-14 / versionCode 548）。

| 内容 | 许可证 | 上游 | 在本项目的位置 |
|---|---|---|---|
| `opus-mt-en-zh` 权重（基座 commit `408d9bc4`） | **Apache-2.0**（基座 model card 声明） | [Helsinki-NLP/opus-mt-en-zh](https://huggingface.co/Helsinki-NLP/opus-mt-en-zh) | Release `models-onnx-v1` 的 `opus-mt-en-zh-*` 四个资产 |
| `opus-mt-zh-en` 权重（基座 commit `cf109095`） | **CC-BY-4.0**（基座 model card 声明；署名与改动说明见随附 `NOTICE`） | [Helsinki-NLP/opus-mt-zh-en](https://huggingface.co/Helsinki-NLP/opus-mt-zh-en) | Release `models-onnx-v1` 的 `opus-mt-zh-en-*` 四个资产 |

> 两个方向的许可**不同**（2026-12-14 核对两个 model card）：`en-zh` 是 Apache-2.0，`zh-en` 是 CC-BY-4.0。
> CC BY 4.0 要求署名并标明改动 —— 随权重发布的 `NOTICE` 两者都写了。

## 三、维护规则

1. **新增第三方内容 → 本文件必须同步加一行**：组件 / 版本 / 许可证 / 上游仓库 / 在本仓库的位置；
   **非 MIT 的一律单列**（不允许只写「见 Cargo.lock」这类含糊表述）。
2. **三处痕迹必须一致**：本文件 · `EditorModuleInfo`（`:editor`，关于页展示用）· 关于页那一行文案。
   升级 Sora Editor 时三处一起改 —— 版本号的真源是 `gradle/libs.versions.toml` 的 `soraEditor`。
3. **移除组件时删对应行**：`:editor` 的删除步骤写在 `editor/build.gradle.kts` 文件头
   （删模块 + `settings.gradle.kts` 的 include + 关于页那一行）。
4. **核对口径**（本节结论的取证方式，2026-09-24）：
   - Gradle 依赖的许可证：本地 Gradle 缓存里各 POM 的 `<licenses>` 段（例：`io.github.Rosemoe.sora-editor:editor` → `LGPL v2.1`）；
   - Rust crate 的许可证：crates.io registry 中各自 `Cargo.toml` 的 `license` 字段；
   - libgit2：`libgit2/COPYING`（GPL-2.0 + `LINKING EXCEPTION` 段）；
   - OpenSSL：`openssl-src` 内的 `LICENSE.txt`（Apache-2.0）；
   - 依赖清单真源：`gradle/libs.versions.toml`（Android 侧）与 `core/Cargo.lock`（Rust 侧）。

> 这条口径本身也是要求：**声明的每一行都要能指到证据**。指不到证据的，要么补证据，
> 要么按「可能有义务」先声明出来 —— 少声明一条的代价，比多声明一条大得多。
