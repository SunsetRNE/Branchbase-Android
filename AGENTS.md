# Branchbase-Android — Agent 须知

只放入口，不重复正文。

## 改 UI 之前

- 基线见 [`docs/specs/ui-design.md`](docs/specs/ui-design.md) §0：**不为版式加辅助标签与说明文字**
  （分组小标题、解释性副标题、按钮下的功能说明、空态长教程），让布局自释 ——
  分组靠留白与顺序、层级靠字号与色阶、状态靠控件本身。
- **注意力放在 UI 与交互上**：信息层级、密度、对齐、三态（加载 / 空 / 就绪）、动效、触控目标、返回与 IME；
  不顺手加文案式标签，不夹带无关重构。确有歧义时先改布局，仍不行才补一个词。
- 颜色 / 深色主题 / 动效：`ui-design.md` §1–§3；卡片阴影唯一正文：`docs/specs/card-shadow-baseline.md`；
  页面结构：`docs/specs/screens-design.md`。
- 要「和现有风格一致」、换风格主题（皮肤）、加语言，或把偏离风格的页面往回对齐：加载 `branchbase-style`
  （风格令牌 + 硬参数表 + 禁止清单 + 门禁）。

## 改模块 / 加功能之前

- 基线见 [`docs/specs/modules-design.md`](docs/specs/modules-design.md) §0：**能力成模块** ——
  一个用户可感知的能力，实现、状态与界面同属一个模块；条目由能力声明、缺席不留痕；
  本体与落点分开、可选模块不进门牌；壳只做接线。

## 快速上手（按领域）

项目内 skill 放在 [`.agents/skills/`](.agents/skills/)，**随仓库走**（换机器 / 换 Agent 工具都在）。按领域加载：

| 领域 | skill |
|---|---|
| 改界面 / 主题 / 动效 / 设置页 / 文案 | `branchbase-ui` |
| 视觉风格一致 / 换皮肤 / 多语言版式 / 对齐偏离 | `branchbase-style` |
| 改 `core/`（Rust）、JNI 桥接 | `branchbase-core-rust` |
| 构建 / 变体 / CI / 发版 | `branchbase-build-release` |
| 模块边界与抽取 | `branchbase-modules` |
| 文档收纳、引用锚点、归档 | `branchbase-docs` |
| 真机验收与取证 | `branchbase-device-verify` |
| 版本号与版本记录 | `branchbase-version-bump` |

## 其他

- **工程约束（Agent 行为）**：[`AGENT_CONSTRAINTS.md`](AGENT_CONSTRAINTS.md)（英文原文，逐字不动）+
  [`docs/specs/agent-constraints.md`](docs/specs/agent-constraints.md)（本项目落地：权威模型 / 落点与执行状态 /
  兜底留痕 / EXEMPTED 登记 / 裁决记录）。
- 接手工作台：`.local-plan/HANDOFF.md`（本机，不入库）；排单与裁决：`.local-plan/BACKLOG.md`（不入库）。
- 构建只走单槽：所在环境的构建包装（如 `android-build`），不要在 bash 里直接跑 gradle；
  包装语法、设备通道、内存口径以该环境的本地说明为准（`.local-plan/`，不入库）。
- **提交署名**：提交信息**不加** `Co-Authored-By: Claude Code` 之类的共同作者署名（用户 2026-12-14 裁决：
  GitHub 会按这行把提交算给第三方账号，贡献者列表里就多出一个人）—— 规则正文在
  [`docs/specs/VERSION-NOTES.md`](docs/specs/VERSION-NOTES.md) §一.5。
- 版本号规则唯一正文：`docs/specs/VERSION-NOTES.md` §一；当前版本条目 / 流水在 §二 / §三；
  旧版本记录已归档到 `docs/archive/`（索引见 §四）。
- 文档索引唯一真源：`docs/README.md` §五。
