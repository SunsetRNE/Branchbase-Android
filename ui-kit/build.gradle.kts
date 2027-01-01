plugins {
    // AGP 9 内置 Kotlin 支持 + Compose 编译器插件（与 :imageviewer / :editor / :theme-api 同款组合，不需要再写 buildFeatures.compose）
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

/**
 * :ui-kit —— 共享 UI 底座（`:feature-browse` / `:appLite` 与 `:app` 共用），本批是 **B2b**（B2a 之上）。
 *
 * ## 为什么独立成模块
 *
 * 1. `:feature-browse`（只读浏览页）不能反过来依赖 `:app`，而页面里到处在用
 *    `BranchbaseIcons.*`（53 处 import）、`TintChip` / `TintTag` / `LoadState` / `LocalizedText`；
 *    这些必须先成为**不依赖 `:app` 的模块**；
 * 2. 依赖方向单向：`:app → :ui-kit → :theme-api`；
 * 3. 移除步骤：删本目录 + settings.gradle.kts 的 include + :app 的依赖，
 *    再把 11 个文件移回 `app/src/main/java/com/branchbase/ui/`（含 `icons/` 与 `theme/`）。
 *
 * ## B2a 搬了什么（6 个文件 / 4,008 行，全部 public、无 `internal`、无 `R`）
 *
 * - `icons/BranchbaseIcons.kt`（3,714 行）：本地 119 个 `ImageVector` 清单，只依赖 Compose vector API；
 * - `TintChip.kt`（67）/ `TintTag.kt`（81）：只依赖 `:theme-api` 的 `TintRole` / `color()` / `textColor()` + material3；
 * - `LoadState.kt`（42）：三态判定的纯函数，无任何 import；
 * - `LocalizedText.kt`（77）/ `LocalizedTextCompose.kt`（27）：资源 ID + 参数的文案模型与解析
 *   （`R.string` / `R.plurals` 只出现在 KDoc 示例里，模块不引用任何 `R`）。
 *
 * ## B2b 搬了什么（4 个文件 / 691 行 + 1 个新声明文件，行为零变化）
 *
 * - `theme/CardShadow.kt`（210）：`ShadowLayer` / `ShadowRule` / `CardShadowLevel` / `ShadowTint` /
 *   `LocalShadowTint` —— 档位与规则，**全部 public**；
 * - `theme/CardShadowModifier.kt`（334）：`Modifier.cardShadow` + 一批 `internal` 辅助
 *   （`ShadowLayerPx` / `toPx` / `paintShadow` / `shadowPath` / `ShadowCache` 保持 `internal`），
 *   只有 `sigmaToMaskFilterRadius` 转 public（`:app` 的 `CardShadowSpecTest` 引用它）；
 * - `CardSurface.kt`（56）：唯一的 `cardSurface()` + `CardShape` / `CardElevation`；
 * - `DrawerOptionRow.kt`（91）：`internal` → **public**（`:app` 有 8 处调用点，跨模块看不到 `internal`）。
 *
 * **新增 `theme/IsDarkTheme.kt`**：`LocalIsDarkTheme` 的**声明**从 `:app` 的 `Theme.kt` 搬过来 ——
 * 阴影引擎要读它（深色下换 `ShadowTintDark` 并按 `DARK_ALPHA_SCALE` 压一档），
 * 跨模块读不到 `:app` 的声明。包名 / 默认值 / FQN 都没变（B2b 当时；B7c 起包名收敛到
 * `com.branchbase.uikit.theme`），`:app` 的 provide 点与 8 处引用一行未改，
 * `:app` 侧只删掉那一行声明（**这是本批唯一一处 `:app` 源码改动**；434 / 436 的「零耦合」审计漏了它）。
 *
 * **本批改变了模块 ABI**：新增两个公开符号（`sigmaToMaskFilterRadius`、`DrawerOptionRow`）+
 * 一个公开 CompositionLocal（`LocalIsDarkTheme`），
 * 口径见 `docs/specs/feature-browse-extraction.md` §4.3（拆模块的收益只在公开 API 稳定时兑现）。
 *
 * ## B4c1 搬了什么（5 个文件 / 1,216 行 + 1 个函数级拆出 + 1 个注入接口，行为零变化）
 *
 * - `FloatingCard.kt`（108）/ `CardSegments.kt`（113）/ `CardDrawer.kt`（167）：读设置的 3 个组件
 *   （B7c 起包名是 `com.branchbase.uikit`）；`CardDrawer` 读的 `rememberImeVisible` 从 `:app` 的
 *   `ImeInsets.kt` **函数级拆出**到 `navigation/ImeVisibility.kt`（同包同签名、换了文件名）。
 * - `theme/Motion.kt`（629）：元素级动效规格（`ElementMotion` / `selectionColor` / `revealEnter` …），
 *   零 `:app` import；它读的 `MotionRuntime.animates` / `duration()` 8 处。
 * - `theme/MotionLevel.kt`（199）：`MotionLevel` 枚举 + `resolveMotionLevel` + `MotionRuntime`。
 *   **两处解耦**：① 枚举不再带 `@StringRes labelRes`（模块不引用 `R`），显示名由壳侧扩展属性
 *   `MotionLevel.labelRes` 映射；② 档位落盘读写改成注入接口 `MotionSettings`
 *   （`:app` 的 `AppMotionSettings` 走 `AppPrefs`；没装壳时是内存兜底）。
 * - 依赖新增 `kotlinx-coroutines`（`delay` / `StateFlow`）与 `testImplementation(junit)`。
 *
 * **本批改变了模块 ABI**（规格 §4.3）：新增 `MotionSettings`（公开接口）+ `MotionLevel` 少一个属性；
 * `MotionRuntime.settings` 是新的公开可写属性。`:app` 的 import 一行未改（B4c1 当时；B7c 起包名收敛）。
 *
 * ## B4c2 搬了什么（2 个文件 / 281 行 + 1 个函数级拆出 + 2 个注入接口，行为零变化）
 *
 * - `theme/Theme.kt`（240）：`ThemeMode` 枚举（**不再带 `@StringRes labelRes`** —— 模块不引用 `R`，
 *   显示名由壳侧扩展属性 `ThemeMode.labelRes` 映射）+ `LocalThemeMode` + `BranchbaseTheme` +
 *   M3 角色映射；新增两个注入接口 `ThemeSettings`（档位落盘）与 `ThemeFonts`（原生树字体家族）。
 *   **`BranchbaseTheme` 不再 provide 模块的文案入口** —— 那是上层模块的接口，provide 已挑到 `:app` 根。
 * - `theme/ThemeRuntime.kt`（41 → 78）：`ThemeRuntime` + 两个注入点（`settings` / `fonts`）与内存兜底；
 *   `init` / `set` / `cycle` 的签名不变，`:app` 的调用点零改动。
 * - `theme/TypographyFamily.kt`（新）：`Typography.withFamily` 从 `:app` 的 `BranchbaseFonts.kt`
 *   **函数级拆出**（纯 Compose；「档位 → 家族」的解析那一半要读字体文件，留在 `:app`）。
 *   换了文件名 —— 两个模块里同包同名文件会各生成一个同 FQN 的 facade 类。
 * - 依赖新增 `androidx.core`（`WindowCompat`：状态栏 / 导航栏图标与窗口底色）。
 *
 * **本批改变了模块 ABI**（规格 §4.3）：新增公开接口 `ThemeSettings` / `ThemeFonts` +
 * `ThemeRuntime.settings` / `ThemeRuntime.fonts`（公开可写属性）+ 公开扩展 `Typography.withFamily`；
 * `ThemeMode` 少一个属性（`labelRes` 改壳侧扩展）。`:app` 的 import 一行未改（B4c2 当时；B7c 起包名收敛）。
 *
 * ## 明确不搬（后续批次，理由写在 docs/specs/feature-browse-extraction.md §5）
 *
 * - 目标页独占的 271 个字符串：页面 B5 / B6 才搬，现在搬会让 `:app` 页面混用两套 R 类；
 * - 「字体档位 → 家族」的解析（`BranchbaseFonts.kt`）与字体字节：留 `:app`，经 `ThemeFonts` 注入；
 * - 主题档位的落盘键与存储：留 `:app`，经 `ThemeSettings` 注入。
 *
 * ## 包名口径（B7c 已收敛）
 *
 * Kotlin 包名已收敛到 `com.branchbase.uikit` / `com.branchbase.uikit.icons` /
 * `com.branchbase.uikit.theme` / `com.branchbase.uikit.navigation` /
 * `com.branchbase.uikit.theme.morph`：B2a ~ B7b 期间借 `:app` 的 `com.branchbase.ui*`
 * （跨模块 split package），B7c 按符号改写 import 后**不再与 `:app` 同包**；
 * `:theme-api` 同步收敛到 `com.branchbase.theme`。
 * 模块 `namespace = "com.branchbase.uikit"`，与 Kotlin 包名一致。
 *
 * ## 481 新增 `rail/`：三段式侧边工作栏的容器（6 个文件 / 2 个纯函数钉子）
 *
 * - `rail/RailStage.kt`：四档状态（收起 / 展开 / 组件页 / 子页）+ 全部纯函数
 *   （`railDepth` / `railBack` / `railCollapse` / `railSelect` / `railOpenSub` / `railCloseSheet` /
 *   `railAfterDeclarationChange` / `selectedComponentOf` / `railDirection` / `railStageLogName`）+
 *   停靠（`RailSide` / `RailDock` / `railSideAfterDrag` / `clampRailHandleY`）—— **零 import**；
 * - `rail/RailRegistry.kt`：注册项（`RailFixedItem.Switch/Capsule` / `RailComponent` / `RailSubPage` /
 *   `RailSheetScope` / `RailAction` / `RailMoreEntry` / `RailBadge` / `RailContribution`）+
 *   泛型合并与槽位纯函数（`mergeRailItems` / `layoutRailActions` / `railComponentsNeedScroll`）+
 *   `RailLogEvent` / `RailEvent`；
 * - `rail/SideRail.kt`：容器 composable（状态上提、无返回键代码、无日志、无资源类）；
 * - `rail/RailSheet.kt`：组件页 + 子页 + 遮罩（**不是** `Dialog` / `Popup`）；
 * - `rail/RailMotion.kt`：错峰入场 / 本体与组件页的位移（走 `MotionRuntime` 与 `ElementMotion`）；
 * - `rail/RailSemantics.kt`：读屏语义入口。
 *
 * **本批改变了模块 ABI**：新增 `com.branchbase.uikit.rail` 包与其中的全部公开符号
 * （容器不认识翻译与 Git，不 import 上层模块、不碰资源类、不接返回键、不打日志）。
 * 依赖不变：`foundation` 仍由 `material3` 传递（`CardDrawer` 已是先例），不需要新加依赖。
 * 口径见 `docs/specs/side-rail-design.md` §6.2.1。
 *
 * **492 改了容器签名**：`SideRail` 加两个参数 `moreOpen: Boolean` / `onMoreOpenChange: (Boolean) -> Unit` ——
 * 「更多」浮层是根层自绘的一层（不是独立窗口，返回键到不了它），开合状态因此上提到宿主。
 * 调用点只有 `:app` 的根层宿主一处，同单跟着改。
 *
 * ## 659 新增 `adaptive/`：自适应布局引擎（4 个文件 / 332 行 + 1 个单测，从 `:app` 整搬）
 *
 * - `adaptive/WindowSpec.kt`（40）：窗口尺寸快照 + 宽 / 高档位枚举；
 * - `adaptive/LayoutPlan.kt`（67）：`LayoutPlan` / `NavPlan` / `ContentPlan` / `NavMetrics`；
 * - `adaptive/AdaptiveLayoutPolicy.kt`（121）：栏高 / 内边距 / 内容宽度 / 图标压缩的**唯一真源**（纯函数）；
 * - `adaptive/AdaptiveLayout.kt`（104）：`LocalLayoutPlan` + `rememberWindowSpec` + `ProvideAdaptiveLayout` + `AdaptiveContent`。
 *
 * 原包名 `com.branchbase.ui.adaptive` → `com.branchbase.uikit.adaptive`（B7c 的包名口径）；`:app` 6 个文件的
 * 10 处 import 与 `Backdrop.kt` 的 2 处 KDoc 全限定名跟着改。对 `:app` 零耦合（只 import Compose），所以整搬即可；
 * 依赖不变（`foundation` 由 `material3` 传递，`androidx.ui` 已有）。
 * **本批改变了模块 ABI**：新增 `com.branchbase.uikit.adaptive` 包与其中的全部公开符号。
 *
 * ## 新增 `loading/`：分支字形与两个加载指示（2 个文件 / 2 个单测）
 *
 * - `loading/BranchGlyph.kt`：`GlyphPaint` / `BranchGlyph` / `WaitingGlyph` 从 `:app` 的
 *   `ui/auth/LoginComponents.kt` 整组搬来（行为零变化；登录引导与品牌时刻的调用点只改 import），
 *   新增 `pullPaint` / `waitingPaint` 两个纯函数（单测 `BranchGlyphPaintTest`）。
 * - `loading/BranchPullToRefresh.kt`：下拉刷新容器 `BranchPullToRefresh` 与它的默认指示器
 *   `BranchRefreshIndicator`（单测 `BranchPullToRefreshTest`）。**不挂在 Material 3 `PullToRefreshBox` 上** ——
 *   它的指示器是盖在列表上的浮层，且 `distanceFraction` 回推时不更新、松手后会被刷新开关带着跳
 *   （2026-12-22 真机录屏逐帧核对）；这里自己算间隙：列表被间隙推开，1:1 跟手。
 * - 搬的理由：加载指示是**全 App 的通用件**（强刷新 / 部分页面加载），而 `:messages` / `:feature-browse`
 *   不能反过来依赖 `:app`。
 * - **本批改变了模块 ABI**：新增 `com.branchbase.uikit.loading` 包与其中的全部公开符号。
 *   依赖不变（只用 `foundation` / `material3` 已有的能力）。
 */
android {
    namespace = "com.branchbase.uikit"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        minSdk = 24
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // 主题令牌（`TintRole` / `color()` / `textColor()`）：`:app` 与未来的 `:feature-browse` 也各自直接依赖它
    implementation(project(":theme-api"))

    implementation(platform(libs.androidx.compose.bom))
    // Modifier / Alignment / clip / ImageVector / LocalContext / dp·sp
    implementation(libs.androidx.ui)
    // Icon / Text（foundation 的 background / layout / shape 由它传递）
    implementation(libs.androidx.material3)
    // B4c1 起：`Motion.kt` 的 `delay`、`MotionLevel.kt` 的 `StateFlow`（Compose 只传递依赖，按仓库规矩显式声明）
    implementation(libs.kotlinx.coroutines.android)
    // B4c2 起：`Theme.kt` 的 `WindowCompat`（状态栏 / 导航栏图标与窗口底色）
    implementation(libs.androidx.core.ktx)

    // B4c1 起：`MotionLevel` 的纯函数判定（`resolveMotionLevel` 是 `internal`，测试必须在模块内）
    testImplementation(libs.junit)
}
