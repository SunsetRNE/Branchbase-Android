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

## 其他

- 接手工作台：`.local-plan/HANDOFF.md`（本机，不入库）；排单与裁决：`.local-plan/BACKLOG.md`（不入库）。
- 构建只走单槽（`android-build` / `mcp__android__android_build`），不要在 bash 里直接跑 gradle。
