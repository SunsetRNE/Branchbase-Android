# 返回键与导航（返回键只有一条链路，别再各写各的）

> 这份文档存在的理由：返回键的 bug **反复出现**（同一个位置改过三次，每次都能"修好"又复发）。
> 根因不是某处写错，而是**判定散落在每一页里**。这里把整条链路写清楚，改之前先读完。

## 一、谁在管返回键

| 层 | 位置 | 职责 |
|----|------|------|
| 顶层策略 | `LoginFlow` | 登录流程中间态 → 回欢迎页；**欢迎页不拦截** → 系统默认退出 App |
| 已登录顶层 | `MainScreen` / `LoggedInGate`（引导页） | 顶层 → **再按一次退出应用**（`rememberTopLevelBackAction`）；更深路由 → 关掉当前页 |
| 页面内部 | `ProfileScreen` / `RepositoryScreen` / `NotificationScreen` / `TaskScreen` / `RepositoryFileViewer` / `IssueDetailScreen` / `LocalRepoScreen`（`SubPageScreens.kt`） | 子页 / 多选态 / 面板 / 决策页 / 编辑态：关掉自己那一层 |
| 统一入口 | `PageBackHandler`（`ui/navigation/PageTransitions.kt`） | **所有页面级返回键都走它**，不要裸用 `BackHandler` |
| 切换器兜底 | `PredictivePageBackHandler`（`ui/navigation/PredictiveBack.kt`） | `PageSwitcher` 给每一格子页注册；**iOS 式侧滑跟手**（Android 14+），低版本 / 关闭动效退回 `BackHandler` |
| 顶层动作 | `rememberTopLevelBackAction`（`ui/navigation/TopLevelBack.kt`） | 双击窗口（2s）+ Toast 提示 + `finish()`；纯函数 `shouldExitOnBack` 有单测 |

## 二、两条必须遵守的规则

### 规则 1：只有当前页能抢返回键

Compose 的返回键是「**最后注册且启用者胜**」。`PageSwitcher` 仍是 `AnimatedContent`，
会把**旧页继续留在组合树里**播完退场动画（220ms），旧页的 `BackHandler` 在此期间仍然注册且启用；
`TabSwitcher` 则**自 1.0.57 起改成保活**（`PageTransitions.kt` 的 `KeepAliveTab`），
隐藏的 Tab 不再销毁、长期留在组合树里 —— 见下方说明。

> **1.0.57 起 `TabSwitcher` 改成保活**：隐藏的 Tab **不再销毁**，会一直留在组合树里
> （只是透明度为 0、且不再绘制）。这让这条规则从「动画期间的 220ms」变成**长期成立** ——
> 切走的 Tab 只要没拿到 `LocalPageActive=false`，它的 `BackHandler` 就会长期抢着返回键，
> 而且用户完全看不出为什么。两个切换器仍然都下发（判定是同一个纯函数
> `pageIsCurrent(target, state)`），这条钉子在 `PageTransitionsTest` 里（断言全文件**两处**
> `LocalPageActive provides`，且都由 `pageIsCurrent` 判定）。

于是出现最典型的现场：

```
主界面顶层按返回 → 触发顶层动作（外层 PageSwitcher 开始播动画）
用户在动画没播完时再按一次 → 这一下被「退场中的 MainScreen」吃掉 → App 没退出
用户感受：说好的「再按一次退出」，按了两次都没退出
```

`PageSwitcher` / `TabSwitcher` 会给内容下发 `LocalPageActive`（目标页 = true，退场 / 隐藏中的旧页 = false），
`PageBackHandler` 把它与页面自身条件取与。**两个切换器都必须下发**（判定是同一个纯函数
`pageIsCurrent(target, state)`）—— 曾经只有 `TabSwitcher` 下发、`PageSwitcher` 漏了，
于是这条机制在主界面 / 仓库页 / 个人页 / 登录流程这些最常用的路径上其实没生效。
判定提成纯函数 `shouldHandleBack(enabled, pageActive)` 并有单测。
`LocalPageActive` 同时也是页面「**我当前可见**」的信号：保活之后页面靠它做「重新可见即重新校验」。
但**页面不要直接读它**（组合期读值 = 切页必整页重组）；统一用 `PageResumeEffect`
（组合期只取 `LocalPageActiveState` 对象、effect 里 `snapshotFlow` 观察值）。379 之前是
`rememberPageResumeTick()` 返回一个自增 `Int` 当 `LaunchedEffect` 的键 —— 那个 `Int` 是组合期状态，
可见性一翻转页面就必须重组一次（377 探针：切一次 Tab 两页各 50–70ms 重组的一部分）。
`PageTransitionsTest` 有一条源码级钉子扫全 App，禁止再把 tick 拼回页面。

### 规则 2：页面状态要收敛成一条路由，且返回键按路由分派

不要写 `if (x != null) { 页面(); return }`：那样状态一清空，退场中的页面会先变空白再淡出（闪烁），
而且返回键无处安放。用 `PageSwitcher(state = route)`，路由**携带页面数据**
（如 `RepoRoute.Issue(number)`），退场期间退场格拿的是上一刻的路由原样。

### 规则 3：侧滑跟手由切换器负责，页面不要自己接

预测性返回（Android 14+ 的侧滑手势）分两半：系统给**手势进度**，动画由应用自己画。
`PageSwitcher` 每格一份 `PredictiveBackPreview`，把 `progress` 映射成屏宽 0.45 的位移，
只走 `graphicsLayer`（与覆盖过渡同一条：不重排、不重组）：

| 时刻 | 发生什么 |
|---|---|
| 手势进行中 | 页面横向跟手，左缘阴影画在层外；页面内部更深的 `PageBackHandler` 若启用，事件归它（**不预览**） |
| 取消 | `NonCancellable` 里用同一套弹簧把位移归零 |
| 提交 | 直接 `onBack()` —— 新页在旧页**底下**就位（`coverLayerZ` 把退场页压在 1），旧页带着手势位移滑完（位移 = 手势 + 退场，同一个值）。**不许先补完位移**：补到出屏的那一段屏幕只剩底色，新页下一帧才组合，2026-12-18 真机确认会空白一两秒 |

两条不能改的判据：
1. **低版本 / 关闭动效必须退回当帧 `BackHandler`** —— API < 34 没有进度回调，页面不会跟手；
2. **只平移、不缩放** —— 2026-09 的「缩放 + 视差」已经因为全屏内容重采样（文字发虚）退回过一次。

手势后面露出的是**上一页**（708 起）：返回缓存把「按返回会落到的那一页」一直留在组合里（`PageBackCache.kt`），
手势第一帧它就在；被拖走的那一格露出身后的缓存页（`BackReveal`），壳子的底栏按同一份预览只画没被盖住的那一条。
708 之前这里露出的是壳子底色 —— 那时切换器同一时刻只组合当前页，现场组合上一页正好是「手势第一帧掉帧」。

### 规则 4：每个 `PageSwitcher` 都要给返回缓存（`backCache`）

`backCache: (S) -> List<S>` 是**必填**的：当前页按返回会依次落到的页，**近的在前**（`first()` 就是按返回会落到的那一页）。
切换器把它们留在组合里（封顶 3 层、内存吃紧时只留紧邻上一页），返回时当帧就位、不再从零组合。

| 宿主 | 链从哪来 |
|------|----------|
| 有 `BackStackController` 的（个人页子页栈 / 主界面仓库栈） | 栈里当前页下面的那些层 |
| 「一串条件谁先成立谁赢」的优先级路由（仓库页 / 主界面） | 关掉当前页那一层之后仍然成立的层（`layeredBelow`） |
| 状态机（登录流程） | 它的 `back` 目标（`backChain` 逐级往下问） |

三条不能改的判据：

1. **链按真实返回栈给，不按时间顺序** —— 时间顺序在返回之后就不知道「下面是谁」了（669 的 `trackPreviousPage` 因此删掉）；
2. **格的身份是 `saveableKey`** —— 两格并存时 `SaveableStateProvider` 不允许重 key（会抛「Key … was used multiple times」），
   所以 payload 变了但 key 没变算同一页（只换内容），缓存链也按它去重；
3. **底栏不在切换器里** —— 手势预览时由 `NavigationShell` 按 `barVisibleBelow` 把栏露出来，别把栏塞回切换器。

## 三、已踩过的坑（改之前先看这里）

| 坑 | 现象 | 正确做法 |
|----|------|---------|
| 顶层写 `enabled = route.depth > 0` | 顶层整个关掉 handler，把「顶层按返回」让给外层兜底 → 中间多一层门（如提交模式引导页）就**直接退出 App** | 顶层也显式分派（见 `backDisposition`） |
| 顶层改成 `enabled = true` | 退场动画期间仍然启用 → **吃掉第二次返回键**，「再按一次退出」失灵 | 一律用 `PageBackHandler`（叠加 `LocalPageActive`） |
| **只在 `TabSwitcher` 里下发 `LocalPageActive`** | 机制「看着有」，但走 `PageSwitcher` 的页面（主界面路由 / 仓库十几个子页 / 个人页子页 / 登录流程）拿到的恒为 `true` → 退场旧页照样抢返回键 | **两个切换器都下发**；`PageTransitionsTest` 有源码级钉子数下发次数（必须是 2） |
| 页面里有自己的下一层（决策页 / 详情页 / 编辑态）却不挂 `PageBackHandler` | 页面内返回箭头是「回上一层」，系统返回键却直接跳出去（整页连同已填内容一起丢） | 每个「下一层」都收敛成一条路由/状态，并由这一页自己消费返回键（如 `LocalRepoScreen` 的 `LocalPage`、`TaskScreen.detail`、`RepositoryFileViewer.page`、`IssueDetailScreen.editing`、`RepositoryScreen` 的 `codePath` 文件树目录层级） |
| **下一层住在 Tab 内部**（文件树目录 / Git 面板档位），状态却 `remember` 在内容组件里 | ① 返回键看不到这一层，直接跳出整个仓库页（用户原话：「点击任意项目文件夹，没有返回上一层文件夹的功能设计」）；② 打开文件会切到全屏文件页、Tab 那一支离开组合，**目录层级被静默重置回根** | 状态上提到**页面级**（`RepositoryScreen` 的 `codePath` / `gitPanelStage`），返回键据此分派；「上一层」还要有一个**看得见的整行入口**，渲染走**文件管理器那套 `..`**（与目录行同一个文件夹图标 + `..`，a11y 标签 `nav_up_one_level`）—— 不能只靠面包屑那截 24dp 宽的蓝字，也别另造一个只在这里出现的上箭头 |
| 返回键写死回到最外层（如个人页子页一律 `subPage = null`） | 在「设置 → 关于」按返回直接跳回个人主页，而页面左上角是回设置 → 两条路径两个结果 | 按层级分派（`profileBackTarget` / `subPageDepth` / `codeFolderBackTarget`，有单测） |
| 每个页面各挂一个裸 `BackHandler` | 谁赢取决于注册顺序，动画期间新旧两页会抢同一个事件 | 全部换成 `PageBackHandler`；多层页面用嵌套 `PageSwitcher` 各自下发 active |
| **根层拦截器用 `PageBackHandler`**（侧边工作栏，2026-12-07 真机复验） | 根层在**应用启动那一帧**就组合完了，它的回调从此排在 `OnBackPressedDispatcher` 最底下；页面自己的处理器是之后（进页面那一帧）注册的，排在后面、优先级更高 → 侧轨展开着按返回键**直接回上一页**，侧轨没机会逐档退。「把 handler 挪到 `content()` 之后组合」救不了：组合顺序只在**同一次组合**里等于注册顺序，而那一刻 `content()` 里只有首页 | 根层拦截器用 `InterceptingBackHandler`（`PageTransitions.kt`）：`handle` 由 false 翻成 true 的那一帧**才** `addOnBackPressedCallback`（此刻排在最后 = 优先级最高），翻回 false 时 `remove`；`reRegisterKey` 变化时重新注册一次。侧轨开着时**后出现**的处理器（浮层 / 菜单 / 弹窗）仍然优先 —— 先关自己，正是想要的 |
| 把 busy/error 塞进页面状态（如密钥填写页） | 状态值一变就被当成换页：多播一次动画 + 重建内容丢输入 | 页面身份与请求态分开（页面态存 `data object`，请求态用独立 `StateFlow`） |
| **把 Tab 目的地塞进外层路由**（`MainRoute.Tabs(selected)` / `RepoRoute.Tab(page)` / `ProfileRoute.Main(tab)`） | 切一次 Tab 就等于换一次路由 → 外层 `PageSwitcher` 把整块内容播同级动效（淡入淡出 + 2% 垂直位移），**底部导航栏跟着一起上移/上浮、两栏错位叠着**（用户反馈「切页面时导航栏上下跳」）；内层 `TabSwitcher` 还会再播一次，位移叠加成 4% | Tab 是**内容区自己的维度**，不进外层路由（三个路由都改成 `data object`）；切 Tab 由内容区自己的 `TabSwitcher` 负责；导航栏归 `NavigationShell`（在 `PageSwitcher` 外面），`barVisible` 由路由决定 |
| **一行里塞一组数量可变的短文本**（面包屑 / 路径 / 标签条）而容器是 `Row` | `Row` 既不换行也不报错，只把每个 `Text` 压到最窄的一列：仓库页的面包屑把 `Branchbase` 竖排成 `bra`/`nch`/`bas`/`e`，且**它自己的上级还会把整条 `owner/repo` 画进路径里**，长仓库名一占满，真正要看的目录链直接挤出屏幕 | 显示的是**相对仓库根的目录链**（根 = `/`，仓库名归顶栏），并把「哪几段落在第几行」交给纯函数（`breadcrumbLayers` / `wrapCrumbs` / `crumbRows`，`RepositoryModels.kt:501,528,568`）+ 自定义 `Layout`（`CrumbFlow`，`RepositoryListScreens.kt:474`）：**整层**折行、折行处行尾挂 `…`、每枚 `Text` 都 `maxLines = 1`，且**每个可能的折行点各备一枚 `…`**（`breaks = layers.size - 1` 枚，用不到的不摆、不上屏、不进读屏 —— 一枚 `Placeable` 只有一个摆放位置，摆第二次是把它从上一行**挪走**，共用一枚的话多行折行时只有最后一行还留着 `…`）。只用 `FlowRow` 不够 —— 它换行但补不出那枚 `…`，看不出「这是上一行接着排的」。**versionCode 494 起**代码页那条路径行已改成可编辑的输入框（`PathFilterBar`），面包屑与它的折行纯函数（`breadcrumbLayers` / `wrapCrumbs` / `crumbRows` / `CrumbFlow`）随之下线；这条教训本身仍成立 —— 一行里塞数量可变的短文本别用 `Row` |

## 四、当前行为（用户可见的契约）

1. 已登录时主界面**顶层 Tab** 按返回 → 弹出「再按一次返回退出应用」，**留在主界面**；
2. 2 秒内再按一次 → **彻底退出 App**（超时则重新从第 1 条开始）；
3. 主界面内的子页 / 详情 / 多选态按返回 → 逐层关闭，**不会**跳到登录页；
4. 页面内部还有下一层时，按返回**只关这一层**（与页面左上角的返回箭头一致）：
   个人页「设置 → 关于 / 本地仓库 / 提交模式…」先回设置页；
   本地仓库页的决策页（分叉 / 撤销 / 上游 / 回退 / 删除警告 / 暂存提交 / 身份 / 分支 / 同步）回本地仓库列表；
   任务中心详情页回任务列表；文件页的决策页（敏感内容 / 暂存提交 / 身份 / 草稿恢复 / 离线冲突）回编辑态、
   编辑态再按一次才退出文件页；Issue 评论编辑态按返回 = 取消编辑（不清空整页）；
5. 登录流程中间态按返回 → 回上一页：授权中 / 换 token → **授权登录的流程要点页**；
   模式介绍页 / 出错页 → 欢迎页（新增账号流程一律回新增欢迎页）；
6. 密钥填写页按返回 → 回密钥介绍页（不是直接跳出流程）；
7. 未登录（欢迎页）按返回 → 直接退出 App（没有会话可保，不需要二次确认）；
8. 登录后的提交模式引导页 → 与主界面顶层同一条规则（第 1、2 条）。

> **为什么不再「回登录首页」**（2026-09 用户反馈修掉）：会话是持久化的，被丢回登录页后重启应用又直接回主界面，
> 于是登录页成了一个与真实登录状态不符的死状态，用户以为自己被登出了。
> 现在顶层只做「退出」，防误触退出由**双击确认**承担 —— 两个意图都不丢。
> 想改成「顶层直接退出」（不要二次确认），把 `MainScreen` / `LoggedInGate` 里的
> `rememberTopLevelBackAction()` 换成直接 `finish()` 即可，其余层不用动。

## 五、改动清单（自检）

- [ ] 新页面用了 `PageBackHandler` 而不是裸 `BackHandler`？（切换器自己的兜底是
      `PredictivePageBackHandler`，它内部才允许出现裸 `BackHandler` —— 且只在降级分支）
- [ ] 侧滑返回：新子页在 `PageSwitcher` 里、`onBack` 真的会改路由？预测性返回会在提交时
      **先把页面滑出屏幕**再调用它 —— `onBack` 若不改变状态（例如只弹确认框），页面会停在屏外。
- [ ] **子页的返回交给 `PageSwitcher(onBack = …)` 兜底了吗？**（这个参数是**必填**的，编译器会拦；
      宿主的 `leavePage()` 是穷尽 `when`，新增路由同样会被编译器拦。页面自己那一层
      —— 编辑态 / 多选态 / 决策页 —— 才需要额外挂 `PageBackHandler`，它后注册、优先级更高）
- [ ] 新页面在 `PageSwitcher` / `TabSwitcher` 里（能拿到 `LocalPageActive`）？
- [ ] 新写的 `PageSwitcher` 给了 `backCache`（按真实返回栈，近的在前）？带底栏的壳给了 `barVisibleBelow`？
- [ ] 改了切换器？确认 `PageSwitcher` **和** `TabSwitcher` 都下发了 `LocalPageActive`？
- [ ] 新页面自己有下一层（决策页 / 详情 / 编辑态）时，挂 `PageBackHandler` 了吗？目标与页面内返回箭头一致吗？
- [ ] 多一层可返回的页面时，用的是嵌套 `PageSwitcher`，而不是在同一层堆 `if`？
- [ ] 页面里的「下一层」是**Tab 内部**的一层（文件树目录 / Git 面板档位）？状态要住在**页面级**
      （`RepositoryScreen` 的 `codePath` / `gitPanelStage`），返回键走纯函数（`codeFolderBackTarget`）——
      住在内容组件内部的话，一进全屏子页（打开文件、进决策页）那一支就离开组合，层级会被静默重置；
      「上一层」还要有看得见的整行入口，别只留面包屑上那截蓝字；渲染**别另造图标** ——
      列表里的「上一层」用文件管理器那套 `..`（文件夹图标 + `..`，a11y 标签兜底含义）。
- [ ] Tab 内的标签条在**英文界面**下装得下吗？（`Row` 会在词内折行：`File history` 折成 `File`/`hist`/`ory`
      三行 —— 268dp 的面板可用 248dp，英文四档约 273dp；这种条用 `FlowRow`）
- [ ] 新增/改动的一行里是**一组数量可变的短文本**（面包屑 / 路径 / 标签条）吗？`Row` 会把它压成竖排窄列
      （`Branchbase` → `bra`/`nch`/`bas`/`e`）—— 换行要**整段挪行**（不裁切、不省略任何一段），
      折行处行尾补一枚 `…`（`breadcrumbLayers` / `wrapCrumbs` 有单测），每枚 `Text` 都 `maxLines = 1`；
      **写自定义 `Layout` 时记住一枚 `Placeable` 只能摆一次** —— 摆第二次是把它挪到新位置，不是再画一份。
      （仓库页那条面包屑已在 versionCode 494 换成可编辑的路径输入框，`breadcrumbLayers` / `wrapCrumbs` 不再存在；这里的判据照旧适用于别的「数量可变的短文本」一行。）
- [ ] 新页面**消费了系统栏内边距**？（edge-to-edge 是强制的：要么自己 `statusBarsPadding()` +
      `navigationBarsPadding()`，要么走 `DetailScaffold` / `FullScreen` / `DecisionScreenShell` 这些已经取过的壳。
      仓库树里进详情页时底部导航栏会收起（`barVisible = route is RepoRoute.Tab`），**没有人为子页兜底底部**）
      —— 并在 `SystemBarInsetsTest` 的清单里登记，否则这条规则不会替你执法？
- [ ] 新加/搬迁的**底部导航栏**挂在 `NavigationShell` 的 `bar` 槽位里（不是 `PageSwitcher` 里面）？
      栏自己带系统手势条内边距（M3 `NavigationBar` 自带 / 自定义栏自己 `navigationBarsPadding()`）？
      Tab 维度没被塞进外层路由？
- [ ] 跑过 `PageTransitionsTest` / `TopLevelBackTest` / `BackConsumptionTest`（方向 + 返回键规则 + 双击退出窗口 + 消费覆盖）？
