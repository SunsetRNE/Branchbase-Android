---
name: branchbase-docs
description: 在 Branchbase 里新增、修改或归档文档、给代码注释加文档引用、或判断一份材料该放 docs/specs、docs/archive、design、review 还是 .local-plan 时使用。给出收纳判据、命名与引用锚点规则、唯一索引要求与维护顺序。
whenToUse: 要写或改 docs/**、design/**、review/**、根 README，或在代码 / 文档里引用某份规格的章节时。
---

# 文档收纳与引用（Branchbase）

## 一句判据

**「这个结论，半年后还有效吗？」**

| 答案 | 放哪 | 入库 |
|---|---|---|
| 有效 —— 契约 / 规范 / 规则表 / 「为什么这么定」/ 踩过的坑 | `docs/specs/`（**权威**） | ✅ |
| 只在这次改动的这几天有用 —— HTML 草图、一次性对比页、审计过程 | `design/<原型名>/` 或 `review/` | ✅（2026-11-24 起也入库） |
| 已经不再指导当前工作、但还会被引用的历史（如旧版本记录） | `docs/archive/`（**只搬不改**） | ✅ |
| 本机排单 / 外部计划 / 交接单 | `.local-plan/` | ❌（`.gitignore` 排除） |

反转理由（`docs/README.md` §三）：**注释指向一个不存在的文件，比没有注释更坏** —— 实测踩过两次。

## 落点与命名

- `docs/specs/` 根下平铺，不建子目录（除非像 `prototypes/` 那样成组）。
- 设计契约 / 规格 → `<主题>-design.md`（kebab-case，如 `html-parser-design.md`）。
- 踩坑型笔记 → `<主题>-NOTES.md`（沿用 `NAVIGATION-NOTES.md` / `BUILD-NOTES.md`）。
- 原型**说明与落实方案** → `docs/specs/prototypes/<原型名>.md`，**必须带来源头**；草图本体放 `design/<原型名>/`，
  两边别分叉。
- 审计 / 评审过程材料 → `review/`（结论仍以 `docs/specs/` 为准）。

## 引用锚点（最容易踩的地方）

- 注释里写**仓库相对路径 + §章节号**（如 `docs/specs/html-parser-design.md §3`）。
- **引用到章节号的，重排章节时必须回头改注释** —— 既有锚点：`matcher.rs` 钉 §3、`ReadmeWebView.kt` 钉 §5.1。
- **能指 `docs/specs/` 就别指草图**；确实要指 `design/` / `review/` 时写仓库相对路径（它们已入库）。
- **引用旧版本条目**写归档路径 + 版本号：`docs/archive/VERSION-NOTES-1.x.md` 的 `### 1.0.76`；
  不要写「`VERSION-NOTES.md` 1.0.76」（条目已不在那里）。
- 文档里的**行号引用会漂**（`ui-design.md`、`local-git-engine-design.md` 等已漂移）→ 优先用函数名 / 章节号，
  用行号前先 grep 核对。

## 唯一索引

- `docs/README.md` §五 是**唯一**的文档清单；根 `README.md` 只留「按角色去哪里找」。
- **别在两处各写一份正文**：一处写正文，另一处只留一行与指针（实测 `morph-design.md` 曾在两边同时漏掉）。
- 新增文档后**顺手在 §五 加一行**（写清「真源 / 引用者」，改了要回头改这些地方）。
- 已知缺口：9 份 specs 还没进索引（`app-monitor-design.md`、`card-shadow-baseline.md`、`exit-report-design.md`、
  `feature-browse-extraction.md`、`font-formats-and-packages.md`、`hang-watch-design.md`、`liquid-glass-nav-design.md`、
  `local-repo-access.md`、`notification-review-state.md`）—— 顺手补。

## 维护顺序

发现「注释在引用、文件不存在」时：**先把文档补回来**（信息从代码与 commit message 里捞），
**再改 `.gitignore`** —— 顺序反了会继续丢。

## 版本类文档的分工

- `docs/specs/VERSION-NOTES.md` = 版本号规则（§一，唯一正文）+ 当前版本条目（§二）+ 当前 versionCode 流水（§三）+ 归档索引（§四）。
- `docs/archive/` = 旧版本条目与旧流水（`VERSION-NOTES-2.0.0.md` / `VERSION-NOTES-1.x.md` / `VERSION-CODE-423-129.md`），
  说明见 `docs/archive/README.md`；**每发一版把上一版挪进去**。
- `docs/specs/BUILD-NOTES.md` = 构建 / 命名 / 流水线 / 发布页双语 / 变体注册表 / R8 与内存口径。
