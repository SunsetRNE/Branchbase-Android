# 原型草图（`/design/`）

> **2026-11-24 起入库**（此前按 `docs/README.md` 的政策是「永久不入库」）。
> 目录内容**逐步补全** —— 历史原型还没有迁进来，新建的原型请直接建在这里。

## 放什么

- 每个原型一个目录：`design/<原型名>/`（HTML / CSS / JS，可直接在 DSH 侧边栏的「原型预览」打开）。
- 同一原型的**说明与落实方案**（现状测绘 / 取舍论证 / 落地清单）仍然抽一份进
  [`docs/specs/prototypes/`](../docs/specs/prototypes/) —— 分工不变：**草图看观感、文档下结论**。

## 规则

1. **原型不是现状**：落地之后代码才是真源，原型只作历史参考，不要拿它当验收依据；
2. **别在两处各写一份正文**：说明写在 `docs/specs/prototypes/<原型名>.md`，草图目录里不再重复；
3. 新建原型后在下面这张表补一行，方便查找。

## 现有原型

| 原型 | 说明文档 | 状态 |
|---|---|---|
| [`home-todo-empty/index.html`](home-todo-empty/index.html) | [`docs/specs/prototypes/home-todo-empty.md`](../docs/specs/prototypes/home-todo-empty.md) | 首页「待处理」：无框分组 + 可折叠（含空态/三态）：**已落地（1.4.31）** |
| [`home-tint-chips/index.html`](home-tint-chips/index.html) | [`docs/specs/prototypes/home-tint-chips.md`](../docs/specs/prototypes/home-tint-chips.md) | 首页区块图标 → tint 图标牌（22dp / 7dp / 13dp / 同色 12% 底）+ 卡片白面浮起；浅色 / 深色双屏常驻，卡片四档与配色两档两屏同步：**已落地（1.4.62）** |
| [`projects-tint-cards/index.html`](projects-tint-cards/index.html) | [`docs/specs/prototypes/projects-tint-cards.md`](../docs/specs/prototypes/projects-tint-cards.md) | 项目列表：卡片面 + 图标牌（含空态 / 加载态）：**待确认** |
| [`branch-pages-redesign/index.html`](branch-pages-redesign/index.html) | [`docs/specs/prototypes/branch-pages-redesign.md`](../docs/specs/prototypes/branch-pages-redesign.md) | 分支管理 / 分支对比：浮层卡 + 压密 + 三语义图标；浅 / 深四屏：**已落地（1.4.97）** |
| [`local-repo-redesign/index.html`](local-repo-redesign/index.html) | [`docs/specs/prototypes/local-repo-redesign.md`](../docs/specs/prototypes/local-repo-redesign.md) | 本地仓库：拉取仓库浮层卡 + 仓库卡（方块头像，owner 头像按需拉取并落盘）+ 操作弹窗 + 曲线知识弹窗（首次进入自动弹一次，每卡带推荐做法）+ 工作台草稿（推荐下一步 / 反向提交 / 合并远端分支）+ 选择仓库整高抽屉（搜索 / 筛选 / 已拉取标记）+ 删「回退 Git 化」并入删除；六屏：**已拍板（2026-11-28），代码待落地** |
| [`git-workbench-redesign/index.html`](git-workbench-redesign/index.html) | [`docs/specs/prototypes/git-workbench-redesign.md`](../docs/specs/prototypes/git-workbench-redesign.md) | Git 工作台：气泡球 → 贴底抽屉（收起态胶囊 + 状态条 + 四段内容 + 常驻动作条）；提交模式收成一个组件三形态（页面行 / 提交时 compact 行 / 抽屉徽标）；收起 / 展开浅色 / 展开深色 / 未拉取 / 提交模式 / 提交模式说明 / 提交时；v2 按真机重画背景页，v3 提交模式按源码重做（真文案三行 + 说明抽屉），v3.1 改浮层卡、抽屉可拖两档、动作条 4 枚（含「更多」）、新增预览态/编辑态行密度对照（三档可切）；v3.2 编辑态改顶栏「保存」+ 返回守卫 + 独立提交页（三模式各一套）；行密度 12/16：**已落地（2.0.0 / 361）** |
| [`card-shadow-baseline/index.html`](card-shadow-baseline/index.html) | [`docs/specs/card-shadow-baseline.md`](../docs/specs/card-shadow-baseline.md) | 卡片阴影四参数（偏移 / 模糊 / 扩散 / 颜色）+ 五档（Flat / Subtle / Card / Float / Sheet）：旧 vs 新、五档并排、四参数滑杆实时判违规，浅 / 深两套：**待发版** |
| [`app-monitor/index.html`](app-monitor/index.html) | [`docs/specs/app-monitor-design.md`](../docs/specs/app-monitor-design.md) | 设置「关于与诊断」组新增**应用监控**入口（诊断组首行）；面板为**帧主卡 + 2×3 方块 + 出口**：帧（超预算 / 最慢帧 / 8 段堆叠条）、内存 / 主线程 / 线程 / 错误 / 首帧 / 刷新率、日志与复制诊断摘要；浅 / 深两套，可切三态与场景。三方向对照见 [`app-monitor/variants.html`](app-monitor/variants.html)：**已落地（427）—— 入口用 A（诊断组首行）、面板用 D 骨架；本图是方案 A 的面板形态，保留作对照** |
| [`app-monitor/runtime-panel.html`](app-monitor/runtime-panel.html) | [`docs/specs/app-monitor-design.md`](../docs/specs/app-monitor-design.md) §11 | **方向 D · 运行面板**：借 dir-2（Rams 仪器）的语言 —— 8 路通道条（帧的 8 段）、60 秒超预算柱 + 10% 阈值线、方块内 sparkline + 增量、事件列表、卡片四态；深 / 浅两套：**已落地（427）的面板骨架**（8 段通道条 / 60s 柱 / sparkline 方块 / 事件） |
| [`profile-activity-redesign/index.html`](profile-activity-redesign/index.html) | [`docs/specs/prototypes/profile-activity-redesign.md`](../docs/specs/prototypes/profile-activity-redesign.md) | 动态页：浮层卡 + 语义图标牌（纯色图标 / 同色 12% 方块底）+ 概览卡范围开关 / 类型联动 / 贡献墙半年视图 / 筛选抽屉 / 行展开，深浅两套：**待确认** |
| [`home-redesign/index.html`](home-redesign/index.html) | [`docs/specs/prototypes/home-redesign.md`](../docs/specs/prototypes/home-redesign.md) | 首页重设计第一板：现状 + A 收敛 / B 以仓库为骨架 / C 启动台；浅深双主题 + 「截图原样 / 满载」两档数据 |
| [`home-redesign/more-directions.html`](home-redesign/more-directions.html) | 同上 | 首页重设计第二板：D 要做的三件事 / E 仓库动态 / F 搜索优先 |
| [`home-redesign/selected/index.html`](home-redesign/selected/index.html) | 同上 | **选定方向的单版原型**（用户拍板）：GitHub 首页骨架 + 收件箱式待处理 + 本地仓库 / 工作台两行；浅深两套、待处理四态、真实数据。**待验收，代码未落地** |
| `home-redesign/references/index.html` | 同上 | **参考板（不是设计稿）**：按「仪表 / 桌面 / 摘要」三种设定给真实 App 的首页截图，每张写清可借的规则；**第三方 App Store 截图，仅本地参考，不入库** |
| [`home-redesign/flashy.html`](home-redesign/flashy.html) | 同上 | 首页重设计第三板（离开克制基线）：G 绿墙主视觉 / H 大字报 / I 霓虹终端 —— **已被用户否决（2026-12-06）**，只作历史对照；拍板记录见 [`home-redesign/direction-approved.md`](home-redesign/direction-approved.md) |
| [`login-onboarding/design-demos/branchbase-login-onboarding.html`](login-onboarding/design-demos/branchbase-login-onboarding.html) | [`docs/specs/login-onboarding-design.md`](../docs/specs/login-onboarding-design.md) | 登录引导（方向「暗场点亮」）：15 状态完整原型（欢迎 / 介绍 / 设备码 / 密钥 / 失败 / 权限核对）+ 浅深两套；**已落地（441 / 442 / 449）**，原型只作历史对照 |
| [`arch-viz/design-demos/dir-1.html`](arch-viz/design-demos/dir-1.html) | 三方向见 [`arch-viz/directions.md`](arch-viz/directions.md)（无 specs 文档） | 架构可视图三方向：剖面图 / 系统牌 + 矩阵 / 滚动 diff（2026-12-01）；**未采用、无拍板记录** —— 按用户 2026-12-06 的决定作为历史原型入库，不发布 |
| [`side-rail/index.html`](side-rail/index.html) | [`docs/specs/side-rail-design.md`](../docs/specs/side-rail-design.md)（正文在 specs，**不在 `prototypes/`**：它已经是一份规格，不是「说明副本」） | 三段式侧边工作栏（① 握柄段 / ② 组件段 / ③ 动作段）：翻译悬浮球与 Git 贴底抽屉都换成侧栏；**覆盖（已裁决 2026-12-07）/ 推挤（备选，不采用）两档仍可切换**（推挤只用于对照观感）、组件页覆盖 + 遮罩、组件段错峰入场、状态机四档、翻译与 Git 两个宿主的映射（Git 动作段 = 拉取 / 推送 / 提交 / 更多）：**设计原型，代码未落地**。`side-rail/references/` 是**第三方 App 的真机参考帧，仅本地参考、不入库**（提交时不要 `git add`） |
| [`landing-redesign/`](landing-redesign/) | [`landing-redesign/spec.md`](landing-redesign/spec.md) · [`directions.md`](landing-redesign/directions.md) · [`direction-approved.md`](landing-redesign/direction-approved.md) | **落地页**（`site/index.html`）重设计：三方向（提交图 / 规格书 / 撞色模块），用户拍板「撞色模块」，**已落到 `site/`**（2026-12-08）；旧版 WebGL 流体背景 `site/fluid.js` 随之删除（`THIRD-PARTY-NOTICES.md` §一 对应行已删） |
| [`notif-filter-rail/index.html`](notif-filter-rail/index.html) | （无） | 消息页筛选：抽屉 → 侧轨（SideRail 的第三个宿主）+ 留缝胶囊值条。**已作废（2026-12-11，用户裁决「那个原型作废」），方向由下面的 `notif-list-rail` 取代**；文件留作历史对照 |
| [`notif-list-rail/index.html`](notif-list-rail/index.html) | [`docs/specs/prototypes/notif-list-rail.md`](../docs/specs/prototypes/notif-list-rail.md) | 消息页筛选：抽屉四段 → **顶栏扩展常驻槽（横轨）+ 抽屉三段（上段分类 / 下段参数 / 呈现）**；轨道列表自带判定、与抽屉参数两层叠加；溢出横向滚动 + 渐隐；设备预设 小屏 360 / 手机 / 折叠 / 平板 / 三折叠，浅深两套。拍板记录见 [`notif-list-rail/direction-approved.md`](notif-list-rail/direction-approved.md)：**已落地（2.1.2 / 505）**，原型只作历史对照 |
| [`local-repo-page-redesign/index.html`](local-repo-page-redesign/index.html) | [`docs/specs/prototypes/local-repo-page-redesign.md`](../docs/specs/prototypes/local-repo-page-redesign.md) | 本地仓库：仓库操作抽屉 → 独立页面，按分支管理页版式重绘（状态卡 / 操作四行卡 / 分支 / 推荐 / 危险区；「进入 Git 工作台」已砍、头像刷新进顶栏 ⋮、状态不用「·」连接）；四屏（有待办 / 全部干净 / 边界态 / 深色）：**已拍板（2026-12-24），代码已写、待真机验收** |
| （待补） | | 历史原型尚未迁入 |
