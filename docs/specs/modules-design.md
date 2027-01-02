<!-- 来源：根 `README.md`（2026-09 拆分）。正文未做删改，仅规整标题（去 emoji 前缀、加章节编号）与空行；
     正文里出现的「见上文 / 见下文」都指向本文档内的对应小节。 -->
# 功能模块设计（模块化实现与已知边界）

Branchbase 把「自成一体、可整体换掉」的能力都收进独立模块：`:translate` / `:downloader` /
`:imageviewer` / `:editor` / `:joblogs` / `:fonts`。依赖方向单向、不成环：`:app` 依赖各能力模块，底座模块之间只有向下的边（全部清单见 §0.3），
模块内不引用任何 App 类型 —— App 只注入「只有它才知道的东西」（凭据、小图标、缓存实现、取数实现）。

每个模块的装配点、关键设计决策与**已知边界**见下。改某个模块之前，先读它那一节的「已知边界」。

---

## 0. 模块化基线（2026-12-06 定）

**为什么**：模块化不是为了编译速度，是为了让一个能力可以被整体关掉、换掉、以后变成插件。
只有「可整体移除」的单元才可能插件化。Gradle 模块化只是插件化的**必要条件** —— 壳仍然在编译期依赖模块，
真插件还要注册表、ABI 与资源稳定、动态加载。

1. **纵向切**：同一能力的界面、状态、逻辑、数据在同一个模块；不为同一能力建「逻辑模块 + UI 模块」两层。
2. **横向只留给底座**：主题令牌、共享 UI、纯逻辑真源可以单独成模块，但不得含业务。
3. **跨模块只走接口**：模块不 import `:app`、不碰 `R`、不读设置、不出现实现符号；
   壳注入只有它才知道的东西（凭据、缓存、取数、字符串资源、导航落点）。
4. **可移除**：删掉 `settings.gradle.kts` 的 `include` 与壳接线，其余部分照常编译运行；
   移除步骤写在 `include` 注释里。
5. **条目由能力声明**：导航入口与设置行都由能力注册，壳只渲染注册表 —— 不手写清单、不写枚举分支。
6. **能力缺席是 edition 的事**：哪些能力存在由编译期模块集合决定（见 [`BUILD-NOTES.md`](BUILD-NOTES.md) §10.6）；
   不注册的能力不留入口、不留开关、不留空态、不留「已关闭」占位。
7. **行为开关 ≠ 能力移除**：开关只调行为（关掉后入口消失、开关行留着是正常的）；
   要去掉开关本身，走能力缺席。
8. **本体与落点分开**：能力本体常驻；落点（入口）可以由可选模块提供。
   同一能力只在一处出现，落点由注册表解析，壳不写 `if (模块在不在)`。
9. **可选模块不进门牌**：壳不 import 可选模块的任何类型，否则「不带这个模块」编不过；
   它只通过常驻模块里的接口注册自己。满足这条的接法有三种 —— 接口 + 运行时注册 /
   变体源集放空实现 / edition flavor 的变体依赖 —— **选哪种待定**。

**不适用**：抽取过程中的临时状态（按 [`feature-browse-extraction.md`](feature-browse-extraction.md) 的批次表与回滚走）；
不为模块化预先发明没有调用方的 API。

### 0.1 范例：仓库列表搬到主 Tab（已按运行期开关落地）

- 性质是**搬迁**：默认形态里列表从个人主页移到主 Tab 单列。**已落地**（先在 `:app` 内，未抽模块）：
  - **本体**是 `ProfileRepositories`（`app/src/main/java/com/branchbase/ui/profile/ProfileScreen.kt`），
    个人页 Tab 与主界面 Tab（`app/src/main/java/com/branchbase/ui/profile/MyReposTab.kt`）**共用这一份**；
    取数仍是 `/user/repos`（当前登录账号），缓存键与个人页同一份（`profile:<login>:repos`）。
  - **落点开关**「主 Tab 显示仓库列表」在**设置 → 默认行为管理**，默认**开**；
    关掉 = 恢复原状：主底栏没有「仓库」Tab，列表回到个人页的「仓库」Tab（不做两处并存）。
  - 开关的运行时单一真源是 `ReposTabRuntime`（`app/src/main/java/com/branchbase/ui/settings/SettingsKeys.kt`），
    主界面底栏与个人页底栏都订阅它 —— 在设置里改完退回，两处栏形立刻跟着换。
- **长期方向不变**：本体抽常驻模块、主 Tab 落点由可选模块提供（§0 第 8 / 9 条）；
  届时这行开关从「默认行为管理」迁到「模块 / 插件」分组，模块缺席则开关也不出现。

### 0.2 现状与缺口

- 第 5 条还没做到：「默认行为管理」是手写的两行 `SwitchRow`（`DefaultBehaviorScreen.kt`），
  主 Tab 是 `MainNavMemory.MainTab` 枚举 + `onProfile` 布尔。
- 第 9 条没有先例：现有的是反方向 —— 能力模块缺席时壳给常驻接口传 `null`（lite 的 `TranslateHost` / `ImageHost`）。
- `:translate` 的界面还在 `:app`（悬浮球），待替换为**三段式侧边工作栏**（正文在
  [`side-rail-design.md`](side-rail-design.md)，指针见 §1）。

### 0.3 模块依赖边（单一真源，versionCode 790 起）

下表是模块之间**允许的依赖边**的全部清单（`依赖方 → 被依赖方`）。`ModuleDependencyPinTest` 把它与各模块
`build.gradle.kts` 的 `dependencies { … }` 里的 `project(":x")` 逐条核对：多一条、少一条、重复一条都红。

- 「单向」的含义是**不成环**；除 `:app` 外没有模块依赖 `:app`（§0 第 3 条）。
- 要新增一条边：同时改这张表与 `build.gradle.kts`，表里写一句为什么；只改一处测试会红。
- 这张表管的是**模块之间**的边；模块对第三方库（Compose / coroutines / coil …）的依赖不在表里。
- `settings.gradle.kts` 的 `include` 注释、`.agents/skills/branchbase-modules` 的模块表都只是说明，滞后时以本表为准。

| 依赖方 | 被依赖方 | 为什么 |
|---|---|---|
| `:app` | `:editor` | 文件页与合并冲突页用编辑器的公开组件（`BranchbaseCodeEditor`） |
| `:app` | `:translate` | 翻译运行时安装、后端注入与侧栏宿主接线 |
| `:app` | `:downloader` | 下载服务、凭据与小图标注入 |
| `:app` | `:imageviewer` | 正文页点图放大 |
| `:app` | `:joblogs` | Actions 作业日志的取数与缓存注入 |
| `:app` | `:fonts` | 字体档位接线（语言页的字体卡留在壳） |
| `:app` | `:theme-api` | 壳直接用主题令牌 |
| `:app` | `:ui-kit` | 壳直接用共享 UI 底座 |
| `:app` | `:feature-browse` | 只读浏览页面与注入接口的实现 |
| `:app` | `:core-json` | `optNonNullString` / 认码 / URL 编码的单一真源 |
| `:app` | `:messages` | 消息页面与端口实现（网络 / 缓存 / 凭据 / 偏好由壳注入） |
| `:app` | `:translate-onnx` | 仅 `onnx` flavor（`onnxImplementation`），标准版不带 |
| `:app` | `:terminal` | 首页顶栏的终端入口（仅 Beta 类通道；正式版须 `-Pbranchbase.terminal=true`） |
| `:translate` | `:ui-kit` | 侧边工作栏的翻译宿主段内容用底座容器 |
| `:translate` | `:theme-api` | 主题令牌 |
| `:translate-onnx` | `:translate` | 复用翻译模块的接口与约定 |
| `:imageviewer` | `:ui-kit` | 顶栏用全 App 统一的浮层小卡 |
| `:terminal` | `:ui-kit` | 顶栏用全 App 统一的浮层小卡与深色主题包装 |
| `:terminal` | `:termlib` | 终端模拟器与 Compose 视图（ConnectBot termlib 0.6.0 的 fork，源码进仓） |
| `:ui-kit` | `:theme-api` | 底座用主题令牌 |
| `:feature-browse` | `:core-json` | `optNonNullString` / 认码 / URL 编码 |
| `:feature-browse` | `:theme-api` | 主题令牌 |
| `:feature-browse` | `:ui-kit` | 共享 UI 底座 |
| `:messages` | `:core-json` | `optNonNullString` / 认码 / 信封解析 |
| `:messages` | `:theme-api` | 主题令牌 |
| `:messages` | `:ui-kit` | 共享 UI 底座 |

---

## 1. 沉浸式翻译（`:translate`）

在**正文页**（自述文件 README、Issue / PR 主帖、发布说明 —— 即 WebView 渲染的那些页面）把每个段落
翻成目标语言、插在原文下方，形成「原文 + 译文」对照。

**开启入口只有一个**：设置 → 沉浸式翻译 →「沉浸式翻译总开关」（总开关），开了之后正文页会自动开始翻译，
并在屏幕右下角（底部导航条之上）出现一枚**可移动悬浮球** —— 这是「翻译模式」下的唯一控件。
**翻译关掉（面板里的「本页翻译」开关）球立刻收起**，屏幕上不留任何东西。
整页可见文本 ≤ 5000 字符时一次翻完，更长则按视口滚动逐段翻译。

设计对齐网页版[沉浸式翻译](https://github.com/immersive-translate/immersive-translate)
（可读源码的开源旧版：[old-immersive-translate](https://github.com/immersive-translate/old-immersive-translate)）：
沿用「独立译文容器 + 视口优先 + 持久缓存 + 请求限流 + 占位符保护」的思路，落成 Android 侧的分层实现。

### 悬浮球与翻译工具菜单（原生 Compose 覆盖层）

> **已被取代（481）**：悬浮球与工具面板已换成「**三段式侧边工作栏**」（481 容器 + 翻译宿主、482 Git 宿主均已落地），
> 正文见 [`side-rail-design.md`](side-rail-design.md)，指针与承接关系见下文
> 「界面形态（已定，待落地）：三段式侧边工作栏」。本节描述的是当前实现。

| 交互 | 行为 |
|------|------|
| 位置 | 窗口右下角、底部导航条之上；**面板展开时用满屏幕高度**（内容超出才在面板内部滚动） |
| 出现条件 | 只在**翻译模式**下出现：关掉本页翻译（面板里的开关）球立刻收起；重新开启走设置里的「沉浸式翻译总开关」 |
| 单击悬浮球 | 悬浮球让位，展开工具菜单（球与面板**不会同时出现**） |
| × / 点面板外任意位置 | 收起面板、变回悬浮球；覆盖全屏的透明遮罩同时挡住正文，不会顺手点开链接 |
| 拖动悬浮球 | 跟着手指走，钳制在窗口内；偏移记在会话里（离开正文页再回来仍是原位） |
| 菜单 → 数据 | 已译 / 候选段数 + 进度条、候选字符数、翻译服务（MyMemory / DeepSeek）、目标语言与样式、实时状态 |
| 菜单 → 快捷设置 | **本页翻译开关（悬浮球的存在与否由它决定）**、显示方式（对照 / 仅译文）、译文样式（卡片 / 下划线 / 淡灰）、目标语言（十档）、沉浸式翻译总开关、本地缓存、保护代码与链接 |
| 菜单 → 操作 | 重试（失败时出现）、翻译当前视口、翻译全文、清空本页译文、重置悬浮球位置 |

**界面为什么在原生层**（`app/src/main/java/com/branchbase/ui/translate/TranslateBubble.kt`）：正文 WebView 的高度等于整篇内容高度
（滚动由外层原生列表负责），页面里的 `position: fixed` 钉的是**整篇文章**的右下角，绝对定位又会被
WebView 的边界裁掉 —— 结果是「正文比屏幕短时，面板永远长不过正文，只能一直往下滑」。
搬到原生 Compose 层后，位置锚定**窗口**、面板高度由窗口决定，正文长短与滚动都不再影响它；
代价是页面要把状态推上来（`BBTranslate.report` → `TranslatePageSnapshot`），并接受原生下发的命令
（`window.__bbIT.command` → `TranslatePageCommands`）。

**快捷设置是「真设置」**：面板本身就是原生界面，改动直接落 SharedPreferences（不再需要
「页面 → 设置」的白名单写入口），因此与「设置 → 沉浸式翻译」永远是同一份配置。
页面脚本因此**没有任何写设置的通道**，凭据只走 JNI（有单测钉住）。

**总开关只有一个**（设置里的「沉浸式翻译总开关」）：

- 进入正文页时是否自动开始翻译，**只看这一个开关**；
- 页内开关（面板里的「本页翻译」）只作用于当前页面，**不写 localStorage** ——
  一旦持久化，「设置里关掉」之后上次留下的标记会把翻译重新拉起来，
  表现为「设置里关了，仓库页的悬浮球还在」（用户反馈修掉，`TranslateBootScriptTest` 钉住）；
- 面板里的总开关改动会**立刻**下发到当前页（开 → 开始翻、关 → 本页翻译与悬浮球一起收起）。

### 界面形态：三段式侧边工作栏（481 / 482 已落地；**484 重设计待落**）

上一节的悬浮球与工具面板是**已替换掉的旧形态**。新形态是**三段式侧边工作栏**（① 固定件 / ② 组件段 /
③ 动作段；**484 起版式是「两区 + 居中握柄」**，见下文 ⑨–⑫）。**正文在 [`side-rail-design.md`](side-rail-design.md)，本节只留指针与承接关系** ——
不在两处各写一份（`docs/README.md` §三）。

**设计来源**：Material Design 3 的 [Navigation rail](https://m3.material.io/components/navigation-rail/guidelines) /
[Navigation drawer](https://m3.material.io/components/navigation-drawer/guidelines) /
[Side sheets](https://m3.material.io/components/side-sheets/guidelines)；
「三段式」的口径由用户提供的真机参考帧给出（参考实测与本规格取值分开标注，见该文件 §0.3）。

2026-12-06 定下的结论**全部承接**在 [`side-rail-design.md`](side-rail-design.md)，逐条位置：

| 2026-12-06 已定的结论 | 承接在 |
|---|---|
| 组件段是页面声明的组件；**注册表，不是枚举**（起步按页面类型填、模块内读 `TranslatePageSnapshot` 增减、终态能力 / 插件注册） | §3（§3.1–§3.4），含**缺席不留痕**（§3.5） |
| 组件页**覆盖正文**、可再开子页；**有遮罩**（用户 2026-12-06 裁决 —— 上一版这里写的「有无遮罩待定、倾向无遮罩」**已过期**） | §2.3 |
| 返回顺序：子页 → 组件页 → 侧栏收起 → 页面返回 | §4.2 + §4.13 状态机表 |
| 选中态**混合**：组件页型有、动作型无、「本页翻译」是开关；外部关闭必须同步清掉；子页打开时父组件保持选中 | §4.1 |
| 现有工具面板三组落成三个组件（数据 / 设置 / 操作）；「本页翻译」开关上到**握柄段** | §5.1（逐项映射） |
| 宿主缝 `TranslateHost.bubble: TranslateBubbleSession?`（`bind` / `unbind` / `update`）**签名不动、只换实现**；落地时改两处 KDoc 里的「悬浮球 / 工具面板」 | §6.2 |
| 落地在原生 Compose、随 `:translate`；`:app` 的 `ui/translate/TranslateBubble.kt` **整块替换（不是搬）** | §6.1 单 1 / §6.2 |
| **为什么仍在原生层**：「关键设计决策」第 9 条对侧栏同样成立（`position: fixed` 钉的是整篇文章、会被 WebView 边界裁掉）；第 11 / 13 条的「球与面板互斥」「开关在面板内部」被侧栏取代；第 10 条（状态单向流）不变 | §5.1 末 + §6.2 |
| **`:translate` 的依赖要升级**：挂 Compose 并依赖 `:ui-kit` / `:theme-api`；方向 `:app → :translate → :ui-kit → :theme-api` 仍单向；`translate/build.gradle.kts` 文件头与 `settings.gradle.kts` 的 `include` 注释要记「从纯逻辑变成带界面」 | §6.2 |
| 备选、不采用：五种转场洗牌（圆形揭幕 / 对开 / 斜擦 / 变焦 / 推入）—— 记录在此，当前不做 | 本节（不进新规格：它是被否掉的方案，不是契约） |

**与 2026-12-06 那一版不同、已按 2026-12-07 裁决更新的三处**（理由与代价见该文件 §7.1）：
① 停靠**默认边**由「默认左」改为**默认右**（避开左缘的系统预测性返回手势）；② 组件页宽度带**下限 268 dp**
（简报的「≤ 屏宽 2/3」在 360 dp 屏上比现状两个面板都窄）；③ 侧栏容器抽到 `:ui-kit`，**翻译与 Git 两个宿主共用**
（Git 工作台本轮同批换载体，见 [`git-mode-design.md`](git-mode-design.md) §12 / D-s′ / D-u′）。**481 / 482 均已落地。**

**2026-12-07 第二 / 第三 / 第四 / 第五轮裁决追加的指针**（逐条裁决与代价见该文件 §7.3 / §7.4 / §7.5 / §7.6，本节不重复）：
④ 侧栏**挂根层**（组件页遮罩盖住悬浮底栏；让位值经进程级 `FloatingBarReservedRuntime` 送到根层再下发一份同名 local —— 声明与壳内 `provides` 不动，§2.6）；
⑤ **宿主落点**：翻译仍只在正文页；Git 只在「本地仓库（Git）」模式、但**页面维度扩到所有仓库页**，非 Git 模式侧栏整体不出现（§3.2）。**【484 修订：Git 在场条件改成 `host.page != null && page.active`，不再要求本地仓库模式；不是本地仓库模式时侧栏仍然出现、全部条目置灰 + 原因 `rail_git_mode_off` —— 见该文件 §2.1 / §3.2 / §7.9 第 5 条】**；
⑥ **无写权限不再让侧栏消失**：侧栏仍然出现、② 段只读，**拉取与本地提交照常**，**只有「推送」走二次判定 → 确认弹窗（默认创建 fork）→ 执行、不做静默自动 fork**；fork 之后本地 **`origin` 自动改指向**自己的复刻（原远端不删、沿用现有远端约定），**同名但非 fork → 改名弹窗**（确认按钮只在名称可用时可点）；其它写出口给提示 +「复刻到自己的仓库」出口（§5.3）；
⑦ 「抽屉徽标」进 ① 段（**484 起是状态牌浮层里的主动作**）、「推送」二级展开、组件页开关行不带副作用说明、删掉「重置悬浮球」（§5.1 / §5.2.1 / §5.2.2）；
⑧ **同一页两个宿主共存**（概览 / Issue / PR / 发布说明在 Git 模式下同时是翻译与 Git 的落点）：**一条侧栏、按注册表合并** —— 固定件按注册顺序（翻译在前、Git 在后）、② 段跨宿主去重且合并后可滚动、③ 段合并且超过 4 枚时低频动作进「宿主级的一枚『更多』」、两个宿主共用一套选中态（§1 / §3.1 / §3.5 / §4.1 / §4.3 / §7.6）。

**484 重设计裁决追加的指针**（2026-12-07，用户看过真机截图后七条裁决；逐条原话与落地见该文件 **§7.9**，本节不重复）：
⑨ **版式砍小**：本体 52 dp / 格高 44 dp / 图标 16 dp / 每格一枚 28 dp 图标牌；**两区 + 居中握柄**（② 上区顶对齐、③ 下区底对齐、中间握柄保留带）—— 该文件 §2.5 / §2.7；
⑩ **握柄固定在可用区的垂直中线**（取消纵向拖动与 `yFraction`），点按改成**逐档退**（`railHandleTap`），**① 段那枚「收起」叉删除** —— 该文件 §2.4 / §4.2 / §4.4 / §4.13；
⑪ **功能关掉 → 条目置灰 + 原因，不撤声明**（覆盖旧「缺席不留痕」在**功能开关**这一支的口径；**内容条件件仍可不声明**）：翻译在场条件改成 `pageBound && pageActive`、Git 改成 `host.page != null && page.active` —— 该文件 §2.1 / §3.5 / §5.1 / §5.2；
⑫ **状态牌（`RailFixedItem.Status`）取代状态胶囊 `Capsule`**，点按弹 `DropdownMenu` 浮层；配色改**功能固定色**（`tone: TintRole`，不再传裸 `Color`），全轨**图标唯一** —— 该文件 §4.1 / §5.2.2 / §5.4 / §6.2.1。
**上面 ①–⑧ 里与 484 冲突的旧口径**（状态胶囊、① 段「收起」、「关掉本页翻译 → 整体消失」、Git 模式门控）**以 ⑨–⑫ 为准**；
被取代的历史裁决在该文件原处标了「已被 §7.9 第 N 条取代」，不删。

### 译文怎么「拼」进正文（结构兼容性）

译文插入按宿主结构分两种，**不能一刀切**：

| 宿主 | 插法 | 为什么 |
|------|------|--------|
| 段落 / 标题 / 引用块 / 定义列表 | 插成原文的**兄弟节点** | 原文一个字不动，删掉容器即完全还原（幂等） |
| **列表项 `<li>`**、**表格单元格 `<td>/<th>`** | 插成元素的**子节点** | `<ul>/<ol>` 里只允许 `<li>`、`<tr>` 里只允许 `<td>/<th>`；插兄弟节点是**非法 HTML**，浏览器按匿名内容处理 → 列表缩进/编号乱、表格被撑开列错位 |

内部插入时原文会被包进 `<span class="bb-tr-src" data-bb-wrap>`：这样「仅译文」模式仍然只藏原文
（直接藏整个 `<td>` 会让表格塌一列），「清空本页译文」再把包裹层拆掉还原。表格表头 `<th>` 也在
候选里（表头是正文）。译文块的排版属性（字重 / 斜体 / 对齐 / 行高）全部显式声明、不继承宿主
——落在 `<th>`（粗体）或单元格（可能居中）里不会「换个结构就变样」。下划线样式用
`text-decoration`（逐行下划线）而不是 `border-bottom`（整块下面一条线，换行后像分隔线）。

### 模块划分（`:translate`）

依赖方向单向：`:app → :translate`，模块内不引用任何 App 类型；翻译**后端由 App 注入**
（`RustTranslateEngine` → `core/src/translate/`，默认 MyMemory 匿名接口）。

| 文件 | 职责 |
|------|------|
| `TranslateLanguages.kt` | 语言模型（中英两向）+ 页面判定参数 `PageRules`（含注入 JS 的 JSON） |
| `TranslateProvider.kt` | 可选后端：MyMemory（免费）/ DeepSeek（自带 API Key，OpenAI 兼容） |
| `TranslateDecision.kt` | **判定引擎**：一致即跳过 / 外语为主整段翻 / 目标文字为主只翻片段（纯函数，可单测） |
| `TranslateTextPolicy.kt` | 文本原语（归一化 / 字符分类）+ `needsTranslation` 入口（判定引擎的布尔形态） |
| `TextSegmenter.kt` | 长文本分片：段落 → 句末 → 空格 → 硬切（后端 500 字符硬上限） |
| `PlaceholderGuard.kt` | 占位符保护：URL / `@提及` / `#编号` / 邮箱 / 模板变量 / 提交 SHA |
| `TranslateCache.kt` | 进程内 LRU + 磁盘追加日志缓存（跨进程复用） |
| `TranslateEngine.kt` | 后端接口 + 失败分类（`QUOTA` / `NETWORK` / `UNSUPPORTED` / `UNKNOWN`） |
| `TranslateScheduler.kt` | 全局串行闸门 + 指数退避重试 + 两级熔断 |
| `Translator.kt` | 门面：判定 → 缓存 → 保护 → 分片 → 调度 → 还原 → 回写缓存（含译后一致校验与判定缓存） |
| `TranslateConfig.kt` | 用户设置与读写（自动翻译 / 目标语言 / 显示方式 / 样式 / 本地缓存 / 保护） |
| `TranslatePageProtocol.kt` | 页面 ↔ 原生的协议：状态快照 `TranslatePageSnapshot` + 命令 `TranslatePageCommands` |
| `TranslatePage.kt` | 页面资产装载：`assets/translate/*` 的 CSS 与三个脚本按序拼接 |
| `TranslateBridge.kt` | WebView JS 桥（`request` / `retry` / `state` / `report`，异步回调 + 状态上报） |
| `TranslateRuntime.kt` | 装配点：`Application.onCreate` 里 `install(this, RustTranslateEngine())` |

### 判定引擎：要不要翻 → 翻哪一部分 → 怎么展示（1.0.89）

`TranslateDecision.kt` 是**唯一**的判定实现，`TranslateTextPolicy.needsTranslation` 只是它的布尔入口。
判定按顺序走三条规则，前一条成立就不再往下：

| # | 条件 | 结论 |
|---|------|------|
| ① | 段内没有需要翻的内容（没有外语字母，或只有 `CI` / `a` / `3D` 这种零碎外语） | **一致 → 跳过**，页面上什么都不插 |
| ② | 外语为主（目标文字占比 ≤ `hanRatioMax`，含整段外语） | **整段翻**（一直以来的行为；英文段落里夹一句中文引文也读得通） |
| ③ | 目标文字为主、段内确有需要翻的片段 | **匹配性翻译**：只把片段送去翻译，按「片段 → 译文」配对展示 |

**「一致」有两层，两层都要判**：

- **事前**：段内没有外语内容 —— 它本来就是目标文字（`这是一段中文说明，里面有 CI 字样。`）；
- **事后**：译文与原文归一化后逐字相同（大小写 / 全角半角 / 零宽字符 / 首尾标点都不算差异）——
  服务端把原文原样还回来（没翻、专有名词、from/to 写反）时，插一张与原文逐字相同的卡片
  只会让用户以为「翻译坏了」。这类段落会被记进**判定缓存**，**下次连请求都不发**；
  少了这一步，每次重开页面都要再问一遍，问回来还是同一份原文（`Translator` 的不变式 3）。

**判定在「占位符保护视角」下做**，与设置里的「保护代码与链接」开关无关：
URL / 行内代码 / `@提及` / 提交 SHA 在判定眼里是中性字符。少了这一层，
`详见 https://example.com/docs 的说明` 会被判成「有需要翻的内容」，片段是 `https`。
那个开关只决定**送出去的时候**是否把标记换成占位符。

**匹配片段怎么切**：连续外语字母，吸收**夹在中间**的空格 / 标点 / 数字 ——
`npm run dev` 是一个片段而不是三个词（逐词送翻会得到三份互相不知道上下文的译文，
拼起来是「npm 运行 开发」）。按出现顺序去重；片段与原文一致时（产品名、专有名词）不成对
（`Docker → Docker` 没有信息量）；片段数超过 `maxMatchParts`（默认 6）说明这段其实以外语为主，
回退成整段翻。每个片段各自进缓存 —— 同一片段全站只翻一次。

**使用规则**（设置 → 沉浸式翻译 → 中英混排，落盘键 `translate.matchPolicy`）：
只翻外语片段（默认）/ 整段一起翻（旧行为，用于对照）/ 中英混排不翻（最省额度）。
规则真源仍是 Kotlin 的 `PageRules`，随设置注入 `window.__bbTranslate.rules`；
页面脚本（`01-core.js` 的 `analyze()` / `needsTranslation()`）用同一套阈值做**粗筛**
（省一次往返、省一次额度），权威判定在原生侧 —— 脚本漂移时最坏是多送一段。

**展示**：`data-bb-mode="match"` 的译文容器里是一组「原文片段 → 译文片段」，
箭头与间隔号由 CSS 画（DOM 里只有两个 span，清空 / 重填都不必管分隔符）；
对照模式给配对、仅译文模式由 CSS 藏掉原文片段只留译文；换目标语言 / 重扫是**覆盖**而非追加。

页面脚本按职责拆分（`translate/src/main/assets/translate/`）：
`01-core.js`（配置 / 状态机 / 批量队列 / 状态上报）、
`02-dom.js`（段落收集 / 跳过 / 插入 / 视口观察 / 候选统计与清空）、
`03-boot.js`（启动与命令入口：开关、显示方式/样式/目标语言、滚动兜底）、
`translate.css`（译文样式与显示模式）。

界面侧：设置页（设置 → 沉浸式翻译）负责完整设置与**总开关**；悬浮球与工具面板是 `:app` 的原生
Compose 覆盖层（`ui/translate/TranslateBubble.kt`，在 `MainActivity` 根部渲染），正文页通过
`LocalTranslateBubbleHost` 绑定会话、上报状态并接收命令；翻译本身的判定/缓存/调度仍全在 Kotlin。
控件只在**正文页绑着且翻译开着**时出现 —— 关掉翻译就整层收起。

### 翻译服务：可以自带 DeepSeek API Key

默认用 **MyMemory**（公开匿名接口，零配置，额度约 5000 词/天，本质是句子库匹配）。
想要更好的长句 / 术语一致性时，在**设置 → 沉浸式翻译 → 翻译服务**里切到 **DeepSeek** 并填入自己的 Key：

- 走 OpenAI 兼容的 `POST /chat/completions`（`Authorization: Bearer <key>`），
  **模型名与接入地址都可改**——官方模型名会随版本调整，接口兼容又意味着可以接中转 / 自建网关；
- 请求体只带 `model` / `messages` / `stream:false`：**不传 temperature**，
  官方对「翻译推荐温度」的说法变过，与其钉死一个可能被弃用的参数，不如用服务端默认；
- 系统提示词里唯一承担职责的一条是「`⟦n⟧` 占位符必须原样保留」（配合下面的占位符保护），
  另外要求「只输出译文、不加引号/前缀」，Rust 侧还会兜底清理模型爱加的外壳（`译文：`、包裹引号）；
- Key 只存在 `CredentialVault`（AndroidKeyStore 密文库；`:translate` 只定义读写接口，
  由 `:app` 注入实现）、**绝不注入网页**（有单测钉住这条边界）；设置页把
  「保存」与「测试响应」拆开：保存只写配置，测试只探 `GET {baseUrl}/models`（**不做真实翻译、
  不消耗 token**），失败原因会区分「Key 无效 / 网络不可达 / 超时 / HTTP 状态」；
- 模型名留空时由 Rust 的 `Options::model_or_default()` 回落到 `deepseek-flash`；设置页从
  1.4.49 起会把这个**当前生效值预填**进输入框（空模型不再藏在代码背后）；
- 实现落在 `core/src/translate/`（`mod.rs` 选后端 + 2 个 provider），Kotlin 侧只是换一个后端选项，
  分片、缓存、串行、熔断全部复用同一套。

### 关键设计决策

1. **译文是原文的兄弟节点，原文一个字都不改** —— 网页版旧实现把译文写回原文本节点、再靠隐藏副本
   实现双语，导致「切回原文 / 切换对照」都依赖额外状态并互相打架；独立容器天然幂等（有容器=已翻译）。
2. **判定规则只有一个真源** —— 阈值、跳过正则与混排规则定义在 Kotlin 的 `PageRules`，
   随设置注入 `window.__bbTranslate.rules`，JS 只使用不定义；原生侧仍做权威判定
   （`TranslateDecisionEngine`），防止脚本版本漂移。页面脚本里那份镜像宁可宽松
   （多送一段由原生侧判掉），也不要漏送原生侧想翻的段落。
3. **占位符保护** —— 待译文本里的 URL / `@提及` / `#编号` / 提交 SHA 等先换成 `⟦n⟧`，
   译后还原；任一占位符丢失即判失败，并**不加保护地重翻一次**（对齐网页版「还原失败就重译该段」）。
4. **三种熔断** —— 额度用尽（余额/限流）与 API Key 无效都立刻停发请求（继续发只是浪费额度、
   或被 401 刷屏），二者状态分开，页面分别提示「稍后再试」与「去设置检查 Key」；
   连续 3 次其它失败也暂停。状态回推页面，按钮变成「可重试」，而不是「点了没反应」。
5. **缓存两层** —— 内存 LRU（512 条）+ 磁盘追加日志（2000 条，`filesDir/translate/cache.tsv`），
   **键 = (源语言, 目标语言, 变体, 归一化原文)**；磁盘坏行跳过而不是让缓存整体失效。
   **变体是「谁翻的 + 怎么翻的」**：后端 / 模型 / 接入地址 / 占位符保护开关（**不含 API Key** ——
   同一后端同一模型换 Key 不改变译文）。键少了变体维度时不会报错，只会让用户觉得
   「换成 DeepSeek 没什么变化」「关掉保护对比一下结果一样」——旧后端的译文被继续命中，
   新后端一次都不会被调用（1.0.58 修的就是这条）。各字段用**长度前缀**拼接
   （`3:en|2:zh|8:mymemory||5:hello|`），因为原文里出现分隔符时裸拼会撞键，而撞键的后果是
   **返回另一段的译文**（不是慢，是错）。命中率（`TranslateStats.hitRate`）与每批一行汇总
   （`Translator` 的 `log` 回调 → :app 接到日志）是判断「缓存有没有在干活」的唯一指标。
6. **短页一次翻完、长页视口优先** —— 候选文本 ≤ 5000 字符直接全翻；超过则按 `IntersectionObserver`
   滚动逐段，避免一次几百个请求烧光额度、卡住首屏。
7. **译文样式只改一个根属性** —— `body[data-bb-style]`（卡片 / 下划线 / 淡灰），切换不重翻、不重建 WebView。
8. **JS 只做 DOM** —— 网络、缓存、串行与重试全在 Kotlin，桥上一次只传一批（≤3 段）文本，
   避免把整页内容或配置在 JS ↔ Native 之间来回搬。[#3262](https://github.com/immersive-translate/immersive-translate/issues/3262)
   的 OOM 正是「大对象过桥」造成的。
9. **悬浮控件必须是原生 Compose** —— 试过两版页面内实现都不成立：`position: fixed` 钉的是
   **整篇文章**的右下角（长 README 里球会跑到文末），改成「原生推可见带 + 页面绝对定位」之后，
   可见带只能取「正文框 ∩ 屏幕」，于是**正文比屏幕短时面板永远长不过正文**、只能一直往下滑。
   把球与面板搬到窗口层（`MainActivity` 根部的覆盖层）是唯一能让面板用满屏幕高度的做法。
10. **状态单向流** —— 页面只上报状态快照（`report`）、只接受命令（`command`），**没有写设置的通道**；
    设置由原生的面板/设置页直接落盘。少一条信任通道，凭据更安全，也不会出现双真源。
11. **球与面板互斥** —— 展开面板时球隐藏、收起时球回来（「点球 = 变成菜单」）；
    点面板之外的那一下被全屏遮罩吃掉，避免收起面板的同时误开正文里的链接。
12. **拼接按结构分两种，不用一套规则硬套** —— 普通块插兄弟节点（幂等、可完全还原），
    列表项与表格单元格插子节点（兄弟节点在那儿是非法 HTML，会破坏列表/表格排版，见上文）；
    统计与判定用 `sourceText()` 排除已插入的译文，否则候选数会虚高、同一段还会被重复翻译。
13. **开关搬进面板、页面只在翻译模式下有控件** —— 悬浮球不再是「开关」，只是面板入口；
    本页翻译的开关在面板内部，关掉即球与面板一起收起。开启入口收进设置页的总开关，
    代价是「关掉后不能在页面上重新打开」（这是刻意的：不翻译时屏幕不留控件），
    设置页的说明里写明了这条路径。

### 已知边界

- 生效范围是 **WebView 渲染的正文页**；评论区由 Compose 原生渲染（`MarkdownBody`），暂不在范围内；
- 后端支持 MyMemory 与「任意 OpenAI 兼容服务」（DeepSeek 官方 / 中转 / 自建）两种态；
  再加一家（DeepL 等）只需在 `core/src/translate/` 加一个 provider + 设置页加一项；
- 判定引擎的字符分类**只认两类文字**：汉字与「拉丁 / 希腊 / 西里尔 / 假名 / 谚文」
  （`isLatinLetter` 的区间是写死的，为的是和页面脚本的镜像逐区间对齐，见 `TranslateTextPolicy.kt`）。
  其余文字（阿拉伯文、天城文、emoji）一律算**中性**：既不当作目标文字，也不当作外语片段；
- 匹配性翻译的片段是**逐段独立**翻译的：跨片段的一致性靠缓存（同一片段全站只翻一次），
  但拿不到整段的上下文 —— 需要上下文时把「中英混排」切成「整段一起翻」；
- 术语库 / 自定义提示词 / 悬停看原文等网页版高级能力未实现
  （`TranslateEngine` 的 options JSON 与提示词构建是预留的落点，
  `translate/build.gradle.kts` 里写了移除步骤）。

参考：[主仓库](https://github.com/immersive-translate/immersive-translate) ·
[开源旧版源码](https://github.com/immersive-translate/old-immersive-translate) ·
[官网文档](https://immersivetranslate.com/docs/usage/)

---

## 2. 内建下载（`:downloader`）

发布页附件（APK / 压缩包 / 任意产物）走**应用内下载器**：前台服务保活、通知栏进度条、
断点续传、完成后直接拉起系统安装器或交给其他应用打开。实现全在 `:downloader` 模块里，
`:app` 只注入两样只有它才知道的东西（凭据与小图标）：

```kotlin
DownloaderRuntime.install(
    this,
    DownloaderConfig(smallIconRes = R.drawable.ic_stat_download, auth = AuthProvider { url -> ... }),
)
```

### 模块划分（`:downloader`）

依赖方向单向：`:app → :downloader`，模块内不引用任何 App 类型。

| 文件 | 职责 |
|------|------|
| `DownloadModels.kt` | `DownloadRequest` / `DownloadStatus` / `DownloadTask`（含进度派生，纯数据） |
| `DownloadStore.kt` | 进程内任务表（`StateFlow<List<DownloadTask>>`）+ 取消信号表 |
| `DownloadEngine.kt` | `AuthProvider` 接口 + `HttpURLConnection` 引擎（手动跟随重定向 / Range 续传 / 进度节流） |
| `DownloadService.kt` | `dataSync` 前台服务：串行执行队列、刷新进度通知、收尾（含 Android 15 超时兜底） |
| `DownloadNotifications.kt` | 通知渠道 + 一条常驻进度通知 + 每条任务的完成/失败通知（进度通知上叠三层：标准进度 / Hook 载荷 / 厂商「上岛」） |
| `DownloadNotificationState.kt` | 一帧通知态快照（百分比 / 不确定态 / 字节文案 / 状态键，纯数据可单测）—— 通知栏与各厂商岛共用同一份语义 |
| `DownloadNotificationHook.kt` | 给第三方 Hook 读的稳定 extras（`com.branchbase.download.*`，键名即对外契约） |
| `DownloadIslandExtension.kt` | 「上岛」扩展点接口 + 注册表（派发全程 `runCatching`，厂商 SDK 崩了也不能影响下载） |
| `VendorIslandExtensions.kt` | 三家内置实现：小米超级岛（extras）、Android 16 实时更新（直接调用 Core 1.17 公开 API；36.0 要 `colorized`、36.1 起不得带，见 `LiveUpdateRules`）、OPPO（基线形态 + 官方 SDK 注入点） |
| `NotificationPermission.kt` | 系统通知权限与总开关状态、申请与跳设置（**通知板块也复用它**） |
| `NotificationCapabilities.kt` | 系统通知五项能力（通知栏 / 锁屏 / 横幅 / 静默 / 灵动岛）的字段、探测与出路：只有通知栏是真权限，其余是渠道属性或系统开关，「申请」= 去对应的系统设置页；另带 App 偏好 `NotificationPolicy` 与探测用的三组渠道 `NotificationChannels`（判定规则是纯函数，可单测） |
| `DownloadPaths.kt` | 落盘目录、文件名净化、`.part` 原子改名、sha256 校验（纯函数可单测） |
| `DownloadActions.kt` | 安装 APK / 打开 / 分享 / 在文件管理器里显示（FileProvider + 逐级兜底） |
| `DownloaderRuntime.kt` | 装配点与门面：`install` / `enqueue` / `cancel` / `retry` / `tasks` / `registerIslandExtension` |

### 关键设计决策

1. **通知与下载解耦** —— `POST_NOTIFICATIONS` 被拒时前台服务照常运行、下载照常完成
   （只是没有通知）。因此权限申请不进下载主链路：它只在**通知板块**里提示
   （消息页顶部横幅 + 设置 → 通知里的状态行），被拒也不会让下载失败。
2. **凭据按「每一跳」重新决策** —— `AuthProvider` 拿到的是**当前这一跳**的 URL，
   于是「GitHub 附件 302 到对象存储」时 token 不会跟着过去；策略放在 provider 而不是
   引擎里，就不会漏掉任何一条重定向链路。
3. **`Accept-Encoding: identity`** —— 默认的透明 gzip 会让 `Content-Length`（压缩后长度）
   与实际落盘字节数对不上：进度条冲到 100% 再回退，Range 偏移也全错。
4. **先 `.part` 再改名** —— 失败/取消留下的是可续传的临时文件，最终文件名要么完整要么不存在；
   文件名来自网络，落盘前净化（去路径分隔符 / 控制字符 / `..`）。
5. **串行下载** —— 同一条链路上并发多个大文件只会互相抢带宽，进度条也失去意义。
6. **状态只有一个真源** —— 应用内 UI 与系统通知都读 `DownloaderRuntime.tasks`，
   不存在两套进度；退出页面再回来、应用退到后台，进度都还在。
7. **进度通知本身是可扩展的** —— 同一条通知上按顺序叠三层：标准进度（`setProgress` + 文案）、
   Hook 载荷（`com.branchbase.download.*` 稳定 extras，给第三方模块读）、厂商「上岛」。
   厂商能力只作用于**这一条**通知，不另发一条（否则通知栏会出现两条重复的下载）。
   装配见 `DownloaderConfig.islandExtensions` / `DownloaderRuntime.registerIslandExtension`。
8. **通知能力是五项，不是一个布尔** —— 通知栏（真权限）/ 锁屏、横幅、静默（渠道属性，建后只有用户能改）/
   灵动岛（系统开关，Android 16 起是「实时更新」提升位）。探测只纳入**实测读得到、且值会跟着真实状态变**的读数：
   公开 API、AOSP 隐藏但可读的全局锁屏键、ColorOS 按应用的横幅 / 锁屏 / 铃声 / 振动（`OplusAppSwitches`，
   2026-12-18 一次性探测包实测）；其余读不到就是「未知」，不猜。出路只有通知栏能弹系统授权框，其余是跳到对应的系统设置页。
   见 `NotificationCapabilities.kt`（设置页的五行与下载诊断日志读的是同一份）。
9. **App 偏好与系统状态分开存**（2026-12-18 用户裁决）—— 锁屏 / 横幅 / 上岛 / 静默四个开关落 `notif_*` 四键
   （`SettingsKeys` 唯一声明，运行时真源 `NotificationPrefsRuntime`），存的是**意愿**；
   系统那边放不放行由第 8 条探测。锁屏、静默、上岛逐条通知生效（`setVisibility` / `setSilent` /
   提升请求与厂商扩展）；横幅因为重要度归渠道，只能另起 HIGH 渠道按开关路由（下载完成提醒、更新提醒）。
   渠道在启动时就建好（建渠道不发通知），用户在系统设置里一上来就能看到并调它们。
10. **上岛的 `colorized` 按实测分叉，不看版本号** —— AOSP 36.0 要「请求了 colorized」才可被提升，
   36.1 起带 `setRequestPromotedOngoing` 的通知不得请求它；而 ColorOS 16.1 报的是 36.0、行为却按 36.1 的规则
   （真机实测：不带 `colorized` 可提升，带上反而不可）。所以 `GoogleLiveUpdateExtension` 现搭一条最小进度通知
   问一次 `hasPromotableCharacteristics()`（`LiveUpdateRules`）。判反的后果是静默的：通知照常显示，只是不上岛。

### 灵动岛 / 实时活动（`上岛`）

下载进度尝试请求实时更新；用户设置、通知资格和系统策略决定最终展示，不能把未显示统一归因为白名单。
Android 16 使用公开 API，低版本保持普通进度通知：

| 厂商 | 形态 | 本项目怎么接 | 前置条件 |
|------|------|-------------|---------|
| 谷歌 | Android 16 Live Updates（promoted ongoing） | Core 1.17 公开 `ProgressStyle` + `setRequestPromotedOngoing` + `setColorized(true)` | `POST_PROMOTED_NOTIFICATIONS`（已声明）+ 系统 16 |
| 小米 | 超级岛 / 焦点通知 | 通知 extras 里挂 `miui.focus.param`（JSON，`XiaomiIslandPayload`） | 焦点通知权限（`notification_focus_protocol ≥ 2`） |
| OPPO | ColorOS 实况通知（流体云） | 把通知规范成常驻 + 进度 + 不重复提醒；官方 SDK 走 `OppoLiveAlertExtension(attacher = …)` 注入 | 开放平台白名单 / 官方 SDK |

通知发布诊断通过 `DownloaderConfig.notificationLog` 接入现有中文日志（本地任务 / 下载通知）。
后台有界队列串行处理，系统查询最多每两秒一次，只记录状态变化；区分请求、资格、用户允许与系统返回的提升标志。
提交成功与返回提升标志均不保证具体流体云视觉形态。进度通知还固定带一份
`com.branchbase.download.*` 的 extras（任务 id / 标题 / 状态 / 已下载 / 总量 / 百分比 / 是否常驻），
键名一经发布不再改（见 `DownloadNotificationHook`）。

### 已知边界

- 任务表在**进程内存**里：进程被杀就重来（没有「重启后继续」的语义，也没有落盘恢复）；
- 前台服务类型是 `dataSync`：Android 15 起有累计时长上限，超时回调里落成「可重试的失败态」；
- 「打开所在文件夹」没有统一契约，只能尽力而为（DocumentsUI 根 URI → 常见文件管理器包名探测）；
  失败时由调用方降级成「分享」（`ACTION_SEND` 是人人都有实现的那条路）；
- 需要用户能在系统文件管理器里直接看到文件时另走「导出」（MediaStore / SAF），
  下载主链路不申请存储权限；
- 失败文案**只出中文**：网络栈的原始异常（`Unable to resolve host …`）不进通知栏，
  统一在 `DownloadErrors` 里归到「网络 / 超时 / 证书 / 权限 / 服务端」几类结论上。

---

## 3. 图片查看器（`:imageviewer`）

正文页（README / issue 主帖）里的图片点一下就能放大看：双指缩放 / 双击放大 / 拖动平移 /
下拉关闭，全屏 `Dialog` 弹出，不进导航栈。实现收在 `:imageviewer`：

| 文件 | 职责 |
|------|------|
| `ImageViewerDialog.kt` | 全屏 Dialog：手势、加载/失败态、「用浏览器打开」、顶栏 |
| `ImageViewerMath.kt` | 纯计算：缩放钳制（1×–8×）、双击目标、平移边界、下拉关闭判定（可 JVM 单测） |

顶栏自 2026-12-08 起走全 App 统一的那一份浮层小卡（`:ui-kit` 的 `PageHeaderCards`），
所以本模块多一条依赖 `implementation(project(":ui-kit"))`；方向仍单向
（`:app → :imageviewer → :ui-kit → :theme-api`），模块内仍不引用任何 App 类型、不碰 `R`。

两条入口，覆盖两种标记方式：

- **图片没被链接包住** → 注入脚本的点击监听调用 `BBImage.openImage()` 桥（< 240×120 的小图不弹，
  徽章/图标弹出来只是一张糊图）；
- **图片被 `<a>` 包住**（README 里点截图最常见）→ 不动链接语义，改由 `shouldOverrideUrlLoading`
  判断目标是不是图片：是图片（`camo.githubusercontent.com` 无扩展名 / 常见图片后缀）就弹查看器，
  否则照旧交给浏览器 —— 所以「点徽章去仓库页」仍然正常。

取图凭据沿用与 WebView 拦截同一条策略：**只给 GitHub 自有域名带 Token**；
camo 是签名地址、第三方图床（shields.io 等）一律不带。

---

## 4. 代码编辑器（`:editor`）

原生 Kotlin + EditText 打底的独立模块（换内核只动这个模块）。
versionCode 728 起不再依赖 Sora Editor，模块里没有第三方运行时依赖。

对外三样：代码编辑器 `BranchbaseCodeEditor`、符号栏 `BranchbaseSymbolBar`，
以及页面拿在手里的句柄 `EditorController`（撤销 / 重做、行操作、符号键、光标行列）。
页面不碰编辑器内部的任何 View。

结构：`BranchbaseEditorView`（`ViewGroup`，自绘背景、行号栏与滚动条滑块）→ `HorizontalScrollView`
（只管横向滚动）→ `CodeEditText`（文本、选区、输入法、光标）。选区手柄、放大镜、输入法（含合成）、
剪贴板、滚动都是 EditText 自带的。

### 符号栏（versionCode 734）

`BranchbaseSymbolBar` 是贴着键盘上沿的一栏符号键，两档：收起态一排 7 个键，展开态标签栏 + 三排 18 个键。
栏本体是 `SymbolBarView`（`ViewGroup`，带 18 个键视图与一个标签视图）；触摸全部由它拦下，交给纯状态机
`SymbolBarGesture` 判「点按 / 上下拖 / 作废」，命中测试与两档高度走纯计算 `SymbolBarGeometry`。
栏顶跟手、夹在两档之间；拖动期间按键有按下高亮但不插入字符。

栏高由它自己写进一个 Compose `State`，页面按这个高度给它定高 —— 栏长高时上面的编辑器跟着让位。
按键经句柄的 `insertSymbol` 插进正文：成对键一次插一对、光标落中间，有选区时把选区包起来。

### 缩进（versionCode 735）

三项固定值（清单 §3.7）：自动缩进开、不用制表符缩进、制表符大小 4。算法是纯函数 `EditorIndent`：
回车后补上上一行行首的空白（那一行只有空白时不补）；Tab / Shift+Tab 加 / 减一档缩进，跨行选区按行处理。
软键盘递进来的换行符在输入连接外包的一层里换成「换行符 + 缩进」，实体键盘与 `sendKeyEvent` 发来的回车 / Tab 由输入框的
`onKeyDown` 拦下 —— 两条路都是一次替换，回车连同它的缩进在编辑栈里只记一条。

### 语法高亮的设置与失败上报（versionCode 782）

高亮是可选增强，模块自己不留设置：语种与开关都存在 App 侧（`HighlightPrefs`，prefs 名 `syntax_highlight`）。
模块只给三样东西：

- `BranchbaseCodeEditor` 的 `onHighlightAttached` / `onHighlightFailure` 两个回调（都在主线程）；
- `EditorHighlightFailure`（哪一步 `EditorHighlightStage`、哪个语种、什么错）；
- `EditorSyntaxCache.warm`（设置页的「语法高亮预缓存」按最近打开过的语种预热；阻塞，后台线程）。

三类失败会报上来：加载时的 `Error`（内存不够 / 栈溢出；普通的加载失败只退回无高亮，不报）、
渲染期出错（分词或挂颜色时抛了任何异常）、后台分词卡死（780 的看门狗踩了）。
App 侧据此提示用户、按开关自动关掉出事的语种；上一程闪退的归因靠面包屑加系统退出记录里的栈。


### 接在哪：文件页的**编辑态**与只读的代码 / 纯文本视图、合并冲突页的手动编辑

602 时这份组件在 App 里**一次都没被调用**（`:editor` 只在关于页留了一行痕迹），
文件页编辑态仍用 Material 的 `OutlinedTextField`：四周一圈方框、没有行号，
观感反而比同一页的只读预览还差。602 起编辑态走这个组件，外观契约是
**等宽 + 行号 + 无边框 + 与调用方同一块底色**：

| 观感项 | 约定 | 落点 |
|--------|------|------|
| 行号 | 开、右对齐、左侧留白 8dp；**不画行号栏竖线**（竖线等于又加一圈边框） | `BranchbaseEditorView.onDraw` |
| 字体 | 代码：正文与行号都用等宽，12sp、行距 ×1.15；纯文本：比例字体，14sp、行距 ×1.35 | `BranchbaseEditorView.applyAppearance` |
| 换行 | 代码不换行（横向滚动）、纯文本自动换行 | `BranchbaseEditorView.applyWrap` |
| 底色 | 调用方把页面的代码表面色传进来（`backgroundColor`），画布与行号栏同色 | `backgroundColor = CodeSyntax.CodeBg.toArgb()` |
| 明暗 | 传 App 的生效值（三档主题），不用 `isSystemInDarkTheme()` | `darkTheme = LocalIsDarkTheme.current` |
| 括号配对 | 代码排版开、纯文本关；光标紧挨括号时这一对着色 | `CodeEditText`（`BracketMatcher` 算位置） |

`FileEditorWiringTest` 把这条接线钉在源码上（文件页必须调用组件、正文不得回退成带方框的输入框、
必须传主题与底色）—— 「模块写了却没人接」编译不报、单测不红，只能这样拦。

### 配色：纯数据，且**编辑态与只读预览态共用同一份**

换内核前 Sora 默认色板的 `TEXT_NORMAL = #FF333333` 且**不随明暗切换** —— 亮色下是深灰不是纯黑，
深色下背景变深后几乎看不见。`EditorPalette` 把这条契约留了下来：

| 约束 | 说明 |
|------|------|
| 正文 / 行号 | **浅色纯黑 `#000000`、深色纯白 `#FFFFFF`** |
| 底色 | 不透明，浅色白底、深色 `#0D1117`；与正文分属明暗两端 |
| 行号栏 | **不单独给底色**：它与画布是同一块背景（`BranchbaseEditorView` 一次画完），不会出现色带 |
| 选中 / 括号配对 / 滚动条滑块 | 半透明（压在文字上，不盖住字） |
| 光标 / 选区手柄 | 不透明；API 29 起显式设色，更早的版本走系统主题的强调色 |

文字颜色一旦写错，编译不报、运行不崩、单测不测就**只有真机上肉眼能发现** ——
这就是 `EditorPaletteTest` 存在的原因（配色是纯数据，可在 JVM 上直接断言）。

---

## 5. 作业日志（`:joblogs`）

GitHub Actions 的 job 日志（运行详情页按步骤看、Job 详情页整段看）以前在 `:app` 里
**写了两遍**：各自的地址、各自的失败判定、各自的分段。现在取数收进 `:joblogs`：

| 文件 | 职责 |
|------|------|
| `JobLogStore.kt` | 入口：内存 LRU → 缓存直出 → 回源；**同一 jobId 的并发调用合并成一次下载** |
| `JobLogParser.kt` | 纯逻辑：剥掉行首 ISO 时间戳、按 `##[group]` 切段（可 JVM 单测） |
| `JobLogCache.kt` | 缓存**窄接口**（先直出 / 回源两段式），由 `:app` 用 `PageCache` 实现 |
| `JobLogSource` | 日志来源，「jobId → 日志原文」，由 `:app` 用 `RustBridge` 实现 |

模块只认这两样注入，**不认识** GitHub / Token / RustBridge / Room / PageCache。
接线全在 `:app` 的 `ui/repository/JobLogWiring.kt` 一个文件里，删模块时连它一起删。

三条设计约束：

- **单飞（single-flight）而不是「多线程」**：日志的可感开销是「下载整份日志 + 逐行切段」，
  前者是网络等待、后者已经在 `Dispatchers.Default` 上，加线程数不会更快。真正省时间的是
  同一 jobId 的并发请求只发一次 —— 例如运行详情页与 Job 详情页来回切、或手快点两个步骤。
  模块不创建线程、也不持有自己的作用域，全部跑在调用方的协程里；
- **页面之间共用一份 store**：`JobLogStore` 在 `RepositoryScreen` 层建一个，两个详情页共用，
  于是已切好的分段与在飞请求表都是同一份；`rememberJobLogStore` 放在页面里会让内存缓存
  随页面销毁而白建；
- **失败就是 null**：`:app` 把 `RustBridge` 的两种失败（null / `ERROR:` 前缀）折叠成 null，
  模块不解析任何错误字符串。取不到时**不写缓存**，下次调用会重新发起（可重试）。

`WorkflowLogThemeTest` 钉住两条源码级约束：工作流这条链路上参与渲染的文件都不得出现
浅色主题的写死取值（日志块用 `CodeSyntax.CodeBg` + `Primer.TextPrimary`），
且作业日志地址**只允许出现在接线层一处**（扫整个 `ui/` 目录，不是写死几个文件名）。

---

## 6. 运行中的工作流：轮询的是**状态**，不是日志

这条约束**必须写进代码注释之外的地方**，否则很容易被「顺手改成边跑边拉日志」：

| 事实 | 依据 |
|------|------|
| 逐 job 日志是**纯文本**（不是 zip）：`GET /actions/jobs/{job_id}/logs` 返回 302，`Location:` 是签名 URL、**1 分钟过期** | REST 文档 / OpenAPI：*"a redirect URL to download a plain text file of logs for a workflow job"* |
| **job 结束前日志 blob 不存在**（404），所以运行中**拉不到**日志 | [community #154834](https://github.com/orgs/community/discussions/154834)（*API No Longer Returns Logs in Real-Time, Only After Job Completion*）、[#75518](https://github.com/orgs/community/discussions/75518) |
| GitHub **没有**长轮询 / SSE：挂住连接不会等到新内容。网页版能实时滚动，走的是**未公开**的内部 websocket（`pipelines.actions.githubusercontent.com`） | [逆向记录](https://github.com/Hacksore/github-websocket-pipeline-api) |

由此定下三条：

1. **持续获取的对象是 `GET /actions/runs/{id}/jobs`**（几 KB JSON，带每个 job / step 的状态与时间戳）；
   日志只在**某个 job 的 status 变成 `completed`** 的那一刻抓一次（`newlyCompletedJobIds` 差分决定），
   之后该 job 永不重抓；
2. **不在后台轮询**：`WorkManager` 的周期任务有 [15 分钟硬下限](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/work/work-runtime/src/main/java/androidx/work/PeriodicWorkRequest.kt)，
   要更快就得常驻前台服务（常驻通知是**用户可见的代价**）。而「跑完知道」这件事
   已经由 GitHub 的服务端 webhook 通知兜住了（`WorkflowRun` 通知可直达 Run 详情），
   所以只需要**回到前台时强制对齐一次**；
3. **「还没生成」不是「失败」**：job 没结束时取不到日志是**正常状态**，界面显示
   「任务运行中，日志将在该任务结束后自动出现」，**不给「重试」按钮**。

策略本身是纯逻辑，在 `ui/repository/RunPollPolicy.kt`（间隔阶梯 5s→15s→30s、
计费网络只降速不停止、失败指数退避封顶 60s、`shouldPoll` 要求「运行中 + 前台」），
由 `RunPollPolicyTest` 逐条钉住；取数与切片继续走 `:joblogs`（单飞 + 缓存 + 分段）。

---

> **相关文档**：[`ui-design.md`](ui-design.md)（模块里的界面规格）·
> [`screens-design.md`](screens-design.md)（运行详情页的卡片流重绘）·
> 模块的构建坑（`:translate` 落地时踩到的三个）见 [`BUILD-NOTES.md`](BUILD-NOTES.md) §三。
