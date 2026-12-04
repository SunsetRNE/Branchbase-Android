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
| [`app-monitor/index.html`](app-monitor/index.html) | [`docs/specs/app-monitor-design.md`](../docs/specs/app-monitor-design.md) | 设置「关于与诊断」组新增**应用监控**入口（诊断组首行）；面板为**帧主卡 + 2×3 方块 + 出口**：帧（超预算 / 最慢帧 / 8 段堆叠条）、内存 / 主线程 / 线程 / 错误 / 首帧 / 刷新率、日志与复制诊断摘要；浅 / 深两套，可切三态与场景。三方向对照见 [`app-monitor/variants.html`](app-monitor/variants.html)：**三方向已出，推荐方案 A，待用户拍板；代码待落地** |
| [`app-monitor/runtime-panel.html`](app-monitor/runtime-panel.html) | [`docs/specs/app-monitor-design.md`](../docs/specs/app-monitor-design.md) §11 | **方向 D · 运行面板**：借 dir-2（Rams 仪器）的语言 —— 8 路通道条（帧的 8 段）、60 秒超预算柱 + 10% 阈值线、方块内 sparkline + 增量、事件列表、卡片四态；深 / 浅两套：**试做稿，与方案 A 二选一** |
| [`profile-activity-redesign/index.html`](profile-activity-redesign/index.html) | [`docs/specs/prototypes/profile-activity-redesign.md`](../docs/specs/prototypes/profile-activity-redesign.md) | 动态页：浮层卡 + 语义图标牌（纯色图标 / 同色 12% 方块底）+ 概览卡范围开关 / 类型联动 / 贡献墙半年视图 / 筛选抽屉 / 行展开，深浅两套：**待确认** |
| （待补） | | 历史原型尚未迁入 |
