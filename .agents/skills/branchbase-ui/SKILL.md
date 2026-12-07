---
name: branchbase-ui
description: 在 Branchbase 里改 Compose 界面、主题、动效、设置页、底栏、图标或界面文案时使用。给出改 UI 前必须遵守的硬规则、真源文档与代码地图、钉子测试与验证方式，以及常见反模式。
whenToUse: 要动 app/src/main/java/com/branchbase/ui/**、theme-api / ui-kit、res/values*/strings.xml，或写 UI 相关单测时。
---

# UI 与交互（Branchbase · Compose）

一句话：**先让布局自释，再考虑补字；颜色 / 阴影 / 动效各有唯一真源，调用处只挑语义、不定参数。**

> 本 skill 管**交互与结构**。视觉令牌与硬参数（色板角色 / 图标牌 / 卡片与浮层 / 两档密度 / 动效原语）、
> 换风格主题（皮肤）、多语言版式、以及把偏离风格的页面往回对齐，见 **`branchbase-style`**。

## 改之前必须知道的硬规则

1. **不为版式加辅助标签与说明文字**（分组小标题、解释性副标题、按钮下功能说明、空态长教程）。
   先改布局；仍有歧义才补一个词 —— [`AGENTS.md`](../../../AGENTS.md) · `docs/specs/ui-design.md` §0。
2. **注意力在 UI 与交互**：信息层级、密度、对齐、三态（加载 / 空 / 就绪）、动效、触控目标、返回与 IME；
   不顺手加文案式标签，不夹带无关重构。
3. **颜色单一真源 = `Primer` 色板**（`theme-api/.../theme/ThemePalette.kt` + `Color.kt`）：
   调用处不写死色值、**禁 6 位十六进制**（Compose 按 ARGB 解释 = 全透明）、文字色 ≠ 填充色
   （文字用 `SuccessText*` / `DangerText` / `WarningText*` / `AccentText`）。`ui-design.md` §1 / §2。
4. **阴影只走 `cardShadow(CardShadowLevel)`**，禁用 `Modifier.shadow(elevation)`；
   唯一正文 `docs/specs/card-shadow-baseline.md`（偏移只有 y、blur ≥ 1.5×offsetY、每层 α ≤ 20%、2 层）。
5. **深色必须一起换**：状态栏 / 窗口底色、WebView `README_DARK_CSS`、`translate.css` 的 `body.bb-dark`、
   `CodeSyntax` / `ProfileColors`。`ui-design.md` §2。
6. **动效三层各一处真源**：页面 `ui/navigation/PageTransitions.kt`、元素 `ui-kit/.../theme/Motion.kt`、
   图标形态 `ui/theme/morph/`。整页位移期间不叠加缩放；只让一页动；动画值在 `graphicsLayer {}` 里读。
   `ui-design.md` §3。
7. **返回键只有一条链路**：页面级一律 `PageBackHandler`（不裸用 `BackHandler`）；
   `PageSwitcher` 与 `TabSwitcher` 都必须下发 `LocalPageActive`。`docs/specs/NAVIGATION-NOTES.md`。
8. **浮层不许「边加载边长高」**：三态走 `LoadState`（禁 `list.isEmpty()` 当加载判据），
   骨架 → 内容用 `PlaceholderSwap` 不用 `Crossfade`；请求态（busy / error）不进页面状态。
9. **设置行型是封闭的 6 种**（`NavRow` / `SwitchRow` / `ChoiceRow` / `ActionRow` / `DangerRow` / `InfoRow`），
   禁裸 `Row{}.clickable` 自制行；48dp（主页 Compact 44dp）；值负责省略；禁用行必须写原因 + 给出路。
   `docs/specs/settings-design.md` §4 / §5 / §16。
10. **文案走资源**：`values/strings.xml`（默认 = 中文）+ `values-en/`；位置参数 `%1$s`、计数用 `<plurals>`、
    品牌名与格式串 `translatable="false"`；模型层用 `LocalizedText`（`ui-kit/.../LocalizedText.kt`）。
    `docs/specs/i18n-migration.md`。

## 真源地图（想改 X → 看哪）

| 想改 | 文档 | 代码 |
|---|---|---|
| 配色 / 深色 | `ui-design.md` §1 / §2 | `theme-api/.../theme/{ThemePalette,Color,HighContrastPalettes,TintRole}.kt`、`app/.../ui/theme/{Theme,ThemeRuntime}.kt` |
| 动效 / 档位 / 预测性返回 | `ui-design.md` §3 | `ui/navigation/{PageTransitions,SpringCover,PredictiveBack}.kt`、`ui-kit/.../theme/{Motion,MotionLevel}.kt` |
| 设置页 | `settings-design.md`、`settings-compact-redesign.md` | `ui/settings/{SettingsRow,SettingsKeys,ThemeScreen}.kt`、`ui/profile/SubPageScreens.kt` |
| 底栏 | `bottom-bar-design.md` | `ui/adaptive/*`、`ui/navigation/{NavigationBar,GlassBar,MoreBubble,NavigationShell}.kt` |
| 卡片阴影 | `card-shadow-baseline.md` | `ui-kit/.../theme/CardShadow*.kt`、`ui-kit/.../CardSurface.kt` |
| 图标形变 | `morph-design.md` | `ui/theme/morph/*.kt`（新配对先登记 `MorphIcons` 台账） |
| 页面结构 | `screens-design.md`、`login-onboarding-design.md` | `ui/repository/*`、`ui/auth/*` |
| 返回键 / 导航 | `NAVIGATION-NOTES.md` | `PageBackHandler`、`profileBackTarget` / `subPageDepth` |
| 文案 / i18n | `i18n-migration.md` | `res/values*/strings.xml`、`tools/i18n/*` |
| 帧率 | `frame-perf-design.md` | `ui/log/{FrameWatch,DeviceProfile}.kt`、`tools/perf/frame-baseline.py` |

## 验证

- 单测走单槽：`mcp__android__android_test`（`tasks: [":app:testDebugUnitTest", …]`）或 `android-test`；
  **不要在 bash 里直接跑 gradle**（本机约 1 GB 内存）。
- i18n 门禁：`python3 tools/i18n/check-i18n.py --min-coverage 100`（纯 XML 解析，几毫秒）。
- UI 规范多半有**源码级钉子**，改结构要同步改它们并说明为什么：`SettingsSpecTest`（设置树结构）、
  `ThemeContrastTest`（文字角色）、`ThemeConvergenceTest`（禁写死色值 / 6 位十六进制）、
  `CardShadowSpecTest` / `CardShadowSourceTest`（阴影档位与全仓 `Modifier.shadow(` 归零）、
  `PageTransitionsTest` / `BackConsumptionTest` / `NavShellStructureTest` / `SystemBarInsetsTest`、
  `AdaptiveLayoutPolicyTest`（四类底栏同高 48dp）、`I18nUiTextTest` / `UiTextResourcesTest`、
  `LargeTextLayoutTest`、`LoadStateTest`、`morph/Morph*Test`。
- 帧率只认 `FrameWatch` 日志（`frame-perf-design.md` §2）；`dumpsys gfxinfo` / `perfetto` / `logcat` 取不到帧数据。

## 别做

- 加分组小标题 / 解释性副标题 / 按钮下说明 / 空态长教程；把文档结论搬进界面。
- 写死色值、6 位十六进制、拿填充色当文字、白底容器里再放白底元素。
- `Modifier.shadow(elevation)`、单张卡单独调 alpha、斜向阴影。
- 整页位移叠加缩放、新旧两页同时动、骨架 → 内容用 `Crossfade`。
- 导航栏放进 `PageSwitcher`；Tab 维度进外层路由；页面各挂裸 `BackHandler`。
- 设置页自制行、「点一下循环」、开关配「保存」、确认按钮写「确定」、枚举存 `ordinal`。
- 结构差异大的图标配对做形变；在文档或评审里写「插帧」。
- 把文档里的行号当权威（`ui-design.md` 等引用的行号已漂移，以 grep 为准）。
