# 资产与令牌来源 · home-redesign

这个原型里没有任何外部品牌资产，全部来自仓库与用户截图：

| 项 | 来源 | 备注 |
|---|---|---|
| 色板 | `theme-api/src/main/java/com/branchbase/ui/theme/ThemePalette.kt` 的 `LightPrimerPalette` / `DarkPrimerPalette` | 原型里是 CSS 变量（`html[data-theme]`），调用处不写死色值 |
| 卡片面 / 阴影 | `ui-kit/src/main/java/com/branchbase/ui/CardSurface.kt` + `docs/specs/card-shadow-baseline.md` §3 的 `Card` 档 | 近层 4/6/−1/12%，远层 10/20/−2/7%；深色每层 alpha × 0.55 |
| 图标牌 | `ui-kit/src/main/java/com/branchbase/ui/TintChip.kt` | 22dp / 7dp 圆角 / 13dp 图标 / 同色 12% 底 |
| 仓库与活动数据 | GitHub 公开 API（2026-12-06 取数） | 见 `docs/specs/prototypes/home-redesign.md` §七 |
| 头像 | 用户提供的真机截图裁切（144×144，圆形遮罩，base64 内嵌） | 裁切框 `(1159,161)-(1314,316)`，源图 1380×3036 |
| 图标 | Material 24×24 路径（手写进 HTML） | 只求与产品里的 `BranchbaseIcons` 同形，**不是**产品图标资源 |
| 状态栏 / 底栏 | 按截图重画的 CSS | 不代表真实图标资源 |

没有生成图、没有下载图、没有 CDN 字体：单文件、断网可开。
