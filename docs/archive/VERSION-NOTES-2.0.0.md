<!-- 归档自 `docs/specs/VERSION-NOTES.md` §二（2026-12-05 重梳时搬出，正文逐字未改）。
     现行规则见 `docs/specs/VERSION-NOTES.md` §一；本文件只作历史查阅。
     条目内的「§二 X」指同批归档的条目：`2.0.0` 在本文件，`1.4.100`–`1.0.22` 在 `VERSION-NOTES-1.x.md`。 -->
# 归档 · `versionName` 2.0.0 条目

> 2.0.0 是「整体风格更新」那一版（versionCode 129–423 的主体）。上一版 2.0.1 的条目在
> [`docs/specs/VERSION-NOTES.md`](../specs/VERSION-NOTES.md) §二；更早的 1.x 在
> [`VERSION-NOTES-1.x.md`](VERSION-NOTES-1.x.md)；versionCode 流水在
> [`VERSION-CODE-423-129.md`](VERSION-CODE-423-129.md)。

### 2.0.0

APK **整体风格更新**（Git 工作台 / 提交模式 / 编辑态三处重绘），故主版本号抬到 2.0.0。

① **Git 工作台改贴底抽屉**（D-s / D-u）：气泡球 → 收起态胶囊（分支 · 改动数）+ 抽屉；
   抽屉两档（70% / 94%）、头部模式徽标、状态卡（分支 / ↑ / ↓ / 改动 / 上游 / 刷新）、
   四段分段、底部 4 枚动作条（第 4 枚固定「更多」）。`GitPanelStage` 从三档收到两态
   （`Collapsed / Expanded(kind)`），旧气泡 UI 下线（-580 行）；代码页让开悬浮玻璃底栏 72dp，
   否则动作条被压在栏下（真机截图暴露的第一个问题）。

② **提交模式浮层卡**（D-t）：三行单选改卡面（12dp 圆角 + 2dp 阴影 + 16dp 边距），
   选中 = 该档色 1.5dp 描边（单次蓝 / 缓存紫 / 本地绿），单选点同色；
   原来那条「绿色高亮在行间滑动」下线。`ModeOptionRow` 新增 `selectedDot` 参数（默认仍是全 App 的绿，
   翻译页 7 处调用不受影响）。

③ **返回键与门控**：`panelBack` 只剩「展开 → 收起」；文件页编辑态不渲染抽屉（D-v 的前半）；
   `showGitBubble` 的两重门控（模式 + 账号写权限）一个字没动。

④ 新增 `git_workbench_title` 一条资源（中 / 英），面板源码表与日志锚点钉子指到 `GitWorkbenchSheet.kt`。

> ⑤ **编辑态改「保存 + 返回守卫 + 提交页」**（D-v）：底部「提交信息 + 取消/存草稿/提交」整块下线，
> 顶栏右上只剩「保存」；返回 = 取消，有改动才拦一次（文案随模式：还没保存到 GitHub / 还没进暂存区 /
> 还没提交到本地）；「保存」进既有的 `StageCommitScreen`（三模式各一套）。`FilePage.Stage` 增加
> `fromEditor`：这条路的 LOCAL 要先把草稿写进工作树再提交。
>
> ⑥ **行密度统一（12 / 16）**：预览与编辑同一个字号与行高（此前 12sp vs 13sp，切换时字与行一起跳）。
> 预览显式 `lineHeight = 16.sp`、行号列 34 → 30dp；编辑侧 `TEXT_SIZE_SP = 12f` +
> `setLineSpacing(0, 1.15)`（倍数跟字体走，≈16dp）。

> ⑦ **账号管理页压密 + 三语义底色 + 动作抽屉**（2026-11-29）：一页里三个旧问题一起收 ——
>   「上次检查」是硬编码中文（英文界面会突然冒中文）、四枚徽标常驻占一行（约 88dp/账号）、
>   三个动作塞在 `⋮` 气泡里。现在行卡改 `cardSurface(10dp, 2dp)`、卡距 4dp、头像 26dp、
>   默认域名不占副行（企业版才多一行），≈44dp/账号；卡底直接取三语义面
>   （`SuccessSurface` / `WarningSurface` / `DangerSurface`），文字走对应文字角色，未检查保持中性；
>   点卡开 `CardDrawer`（登录方式 / 仓库数 / 检查时间各一枚方角语义徽章 + 检查 / 切换 / 删除），
>   页头计数徽标开汇总抽屉（全部检查 + 隔离说明）。相对时间改 `label_checked_*` 复数资源（中 / 英）。
>
> ⑧ **关于页改紧凑浮层列表 + Git 配置包版本变量化**（2026-11-29）：原来「描边大卡 + 1dp 分隔线」
>   的行（行高 33dp、外框承担唯一的分组信号）换成**一行一张浮层小卡**（`cardSurface(10dp, 2dp)`、
>   行内 h10·v5、卡距 4dp、图标牌 18dp），组与组之间补 10dp；四个大卡压成「版本 / 校验 / 声明 / 入口」
>   四组，行数一项没少（13 行 + 1 行结论说明）。图标只用三套语义色：**中性灰**=只读事实
>   （版本号 / 构建时间 / libgit2…）、**绿 / 琥珀 / 红**=校验结论（与右上角胶囊同一套
>   `BuildVerifyState` 判定）、**蓝**=可点入口 —— 首版把事实也染成蓝，14 枚蓝牌等于没有颜色，
>   分组也读不出来（真机目视后改回中性）。
>   同时把「Git 配置包」那行写死的 `"libgit2 1.7.2"` 换成构建期注入的 `BuildConfig.LIBGIT2_VERSION`
>   （真源 `core/Cargo.toml` 的 `git2 = "0.18"`，可用 `-Pbranchbase.libgit2Version=x.y.z` 覆盖）——
>   旧写法在依赖升级后会让关于页悄悄说谎。真机目视后补：校验说明（指纹对照 / 失败原因）
>   改为**默认收起的折叠卡**——它自己也是一张 28dp 浮层卡（`Info` 图标牌 + 右侧旋转箭头），
>   展开体在**同一张卡内**向下长：`expandVertically(spring(0.55, 420))` + 120ms 淡入、
>   收起 260ms tween，箭头同 spring 转 180°。首版把它做成卡片外的一行小字（左缘内缩 10dp、
>   上下悬在留白里），全页只有它不是卡 —— 读作「一条走丢的链接」。
>   另：「项目主页（仅 Android）」的标签缩成「项目主页」，让 `SunsetRNE/Branchbase-Android`
>   单行放下（首版折成两行，那一行因此比所有行都高）。

> ⑨ **日志页紧凑浮层化 + 正文解析 + 关键数据彩色标签**（2026-11-29）：旧页从进页到第一条日志
>   约 200dp（顶栏两颗文字按钮 + 48dp 搜索框 + 死的统计徽章行 + 42dp 双档切换），颜色还写死成深色。
>   现在：标题行（日志 + 总数胶囊）+ 三语义图标动作条（筛选 / 搜索 / 导出，`FloatCardShape` + `TintChip`）
>   + 按需展开的搜索卡 + 弹簧分段控件（时间流 / 原始日志）；类别 / 级别 / tag 三维收进 `CardDrawer`
>   （`CardSegments` + 浮层选项行），清空列表放抽屉底部并就地二次确认。日志行改为浮层卡，左侧
>   永远同色的级别竖条换成**类别语义图标**；新增 `LogBody` 解析器，把慢帧明细 / 每分钟小结 / HTTP
>   请求 / 账号复核 / 校验拉取五种形状拆成结构化输出（慢帧带分段比例条与最长段占比；请求行是
>   `[GET] [path] [200]`），认不出来的一律退回原文。时间 / 类别 / 级别 / tag / 路径 / 状态码改成
>   各自语义色的 14% 浅底方块（tag 可点即筛），WARN / ERROR 整卡换语义底色。列表逐行
>   `AnimatedVisibility` 错峰进出场（首屏 12 行 × 16ms；退场 170ms 后摘数据），滚回来不重播。
>   原始日志改为逐行渲染 + 自动换行（不再裁成「…」）。同一提交把 `DrawerOptionRow` 从消息页抽成
>   共用组件；`ExitWatch` 新增宿主 / 渲染进程判定：WebView 的 isolated 渲染进程**正常回收**从
>   WARN「上次进程结束」改为 INFO `[渲染进程]`「上次 WebView 渲染进程结束」，渲染进程自己的崩溃
>   仍记 ERROR「异常退出」。`LogBodyTest` 13 例、`ExitReportTest` 新增 3 例；导出锚点表补
>   「渲染进程 / 进程结束」。

> ⑩ **个人页「动态」重绘**（2026-11-29，versionCode 369）：概览三卡换成三语义图标卡
>   （`TintChip` + 7 / 30 / 365 天 sparkline），点卡切换范围 —— 贡献墙对应区间压暗、时间线按范围
>   收窄，选中卡用语义浅底 + 描边；下方摘要从一行文字改成三枚小 `TintTag`（天数 / 贡献 / 峰值）。
>   贡献墙加「一年 / 半年」分段：半年 26 列按卡片宽度等比铺满、不横滑；年份视图末尾补 0~11dp，
>   让滚动上限落在整列边界（去掉左侧半截格子），并移除「一 / 三 / 五」星期刻度（紧凑卡片里
>   被读成一列残留物）。
>   类型分布改「100% 堆叠条 + 行内条」：点色段 / 行筛选，热力与时间线联动；长尾类型与三处汇总
>   （贡献墙 / 热力 / 其余类型）都改成 9sp `TintTag`，放不下时横向滚动。最近活动的事件详情改徽标：
>   Push 行是「分支 / N 次推送 / 最新 sha」三枚不同色小标（sha 等宽），其他类型用语义色整条填充；
>   行可展开看分支 / 提交 / sha。新增 `CardDrawer` 筛选抽屉（7 / 30 / 365 天 + 8 类多选）。
>   原型：`design/profile-activity-redesign/`；设计说明与落地清单：
>   `docs/specs/prototypes/profile-activity-redesign.md`。文案中 / 英同步（`check-i18n.py` 通过）。

> ⑪ **首页 ⇄ 消息改「弹簧覆盖」过渡**（2026-11-29，versionCode 370）：这两枚顶层 Tab 原来走
>   `TabSwitcher` 的 fade-through —— 旧页 110ms 淡净、中段有一瞬空白，读起来是「内容被换掉了」，
>   而它们其实是**左右并列的两个世界**。现在换成新抽出的公共动画组件 `SpringCoverSwitcher`
>   （`ui/navigation/SpringCover.kt`）：新页**整页从侧面盖上来**（弹簧 ζ=0.78 / 刚度 230，
>   过冲约 2% 屏宽 ≈ 8dp、约 390ms 落定），旧页**零位移、原地不动**，落定后停止绘制；
>   方向由 `NavDestination` 的声明次序给出（首页左 / 消息右），页面自己不需要判断「我是往前还是往后」。
>   三条工程取舍写在源文件头：① **覆盖进度对象跟着 `state` 重建**
>   （`remember(state) { Animatable(...) }`，冷启动例外给 1）—— 直觉写法
>   （`remember { Animatable(1f) }` + effect 里 `snapTo(0f)`）会让换页第一帧先看到目标页在原位，
>   因为动画协程要到下一帧才被调度，表现为「闪一下 → 跳回侧边 → 滑进来」；
>   ② 位移走 `graphicsLayer.translationX`（只改层变换矩阵，不重新布局、不重新记录内容），
>   且**只有一页在动** —— 两页同时动会让相对速度一直在变，正是「过度抖动感」的来源；
>   ③ 保活 / `SaveableStateHolder` / `LocalPageActive` 三条契约与 `TabSwitcher` 完全一致，
>   被盖住的旧页照样放手返回键。已知边界（快速折返时被放弃的那一页当帧归位；
>   N>3 时过渡期会把多枚保活层都画一次）写在源文件头，是显式取舍不是待修。
>   新增 `SpringCoverTest` **9 例**（方向纯函数 + 源码级钉子：只有一页位移 / 首帧从侧边外开始 /
>   覆盖期间继续画、落定后停画 / 必须恰好一处下发 `LocalPageActive` / 主界面不许退回 `TabSwitcher`）。
>   规格：`docs/specs/ui-design.md` §3（弹簧出现的**第三处**，也是页面级唯一的例外）。

> ⑫ **层级页跟进弹簧覆盖**（2026-11-29，versionCode 371）：⑪ 落地后把「覆盖」下放到层级页 ——
>   `PageSwitcher` 内部从「新页滑入 1/10 屏 + 淡入、旧页反向淡出（两页各动一半）」换成
>   **前进 = 新页整页从右侧盖上来 / 返回 = 旧页整页向右滑走**，与两枚顶层 Tab 共用同一套
>   `CoverMotion`（ζ=0.78 / 刚度 230）。6 处调用点（主界面 6 条路由、仓库页十几个子页、
>   个人页子页、登录与提交模式引导、任务页）**一行都没改** —— 这正是把动效收在切换器里的收益。
>   三个实现要点：① 覆盖是两层同时在场，**谁在上面不能靠组合顺序**（`AnimatedContent` 的内部
>   次序是实现细节，升级 Compose 就可能反过来），抽成纯函数 `coverLayerZ`：当前页 0.5、旧页在
>   前进时 0、返回时 1，单测钉住「前进新页在上 / 返回旧页在上」；② 前进档旧页用**延迟 1ms 的
>   淡化**（`CoverMotion.HOLD_MS` ≈ 落定 400ms）而不是 `ExitTransition.None` —— `None` 会当帧把
>   旧页移出组合树，新页还没盖满，左边那条缝就露出底色；③ 返回档是 `EnterTransition.None` +
>   `slideOutHorizontally(spring)`，新页当帧就在下面就位。起播门控（`ENTER_DELAY_MS`）在覆盖档
>   不再需要：新页第一帧在**侧边外**，首帧重活本来就发生在看不见的地方；真重的页仍有
>   `heavyFirstFrame` 降级兜底。`pageTransform` 随之删除（`pageEnterTransition` /
>   `pageExitTransition` 留给浮层面板 `PanelSwitcher`）。`PageTransitionsTest` +2 例
>   （层次纯函数、层级页必须走覆盖且「两页各动一半」的老写法不许回来）。

> ⑬ **「默认行为管理」修层级漏登记**（2026-11-29，versionCode 372，用户报）：设置 → 默认行为管理，
>   进出**没有位移动画**，而且**系统返回直接跳回个人主页**（跳过设置）。根因是 `subPageDepth` 的
>   `else -> 1`：这一页是后来新加的二级页，路由与返回目标都写对了
>   （`SubPage.DefaultBehavior -> DefaultBehaviorScreen(onBack = { subPage = SubPage.Settings })`），
>   但**没登记进 depth = 2 那一组** —— 于是 ① 层级差为 0，被当成同级切换（fade-through，没有位移）；
>   ② `profileBackTarget` 判成一级页（只有 `depth >= 2` 才回设置页）→ 回个人主页。
>   修法两件：补登记 `SubPage.DefaultBehavior`；把钉子从「手写清单」改成**从路由反推** ——
>   `SettingsSpecTest` 新增「凡是回设置主页的子页，层级都必须登记成 2」（扫 `ProfileScreen.kt` 里
>   `SubPage.X -> … onBack = { subPage = SubPage.Settings }` 的行，逐个要求在 `subPageDepth` 里出现），
>   下次新增二级页漏登记会直接红，报错文案直接写清这两个后果。
>   **边界（不是 bug）**：设置页自身标着 `heavyFirstFrame`（7 条慢帧 / 最慢 118.2ms，绘制主导），
>   所以**回到设置页**那一档仍是 fade-through —— 那是重页降级，与本次漏登记无关。

> ⑭ **个人主页三枚 Tab 跟进弹簧覆盖 + 组件支持多枚 Tab**（2026-11-29，versionCode 373，用户报）：
>   个人主页底部三枚 Tab（概览 / 仓库 / 动态）原来是 `TabSwitcher` 的 fade-through，中段那 110ms
>   空白读作「卡了一下」，用户的原话是「三个页面切换动画比较生硬」。现在换成与首页 ⇄ 消息同一个
>   `SpringCoverSwitcher`（`order = { it.ordinal }`，方向 = 底部栏的左右次序）。三处配套：
>   ① **每一层自己铺不透明底**（`Box(background(Primer.BackgroundPrimary))`）—— 这三页原本都没背景
>   （底是外层 Column 画的），覆盖时下面那页会从上层卡片之间的空隙里透出来；
>   ② 组件补上**「谁在下面」的精确判据**：原来只有「进度 < 1 就画」，两枚 Tab 时恰好正确，
>   三枚时第三页也会被画出来、且层次由 `visited` 顺序决定（观感是「切到动态时底下闪了一下仓库」）。
>   现在 `underlay = running ?: switchFrom`：`running` 由 effect 在动画开始 / 结束时维护，
>   `switchFrom`（`previous != state`）负责换页那一帧（此时 effect 还没跑）；
>   ③ 同一轮里切回原页（A→B→A 打断在 effect 之前）会把进度直接 `snapTo(1)` ——
>   否则 `remember(state)` 新建的 Animatable 停在 0，当前页被推到屏幕外、整屏空白。
>   `SpringCoverTest` 由 9 例变 10 例（旧门控那条改成「只画被盖住的那一页」+ 新增个人页接线钉子）。
>   台账：**底部导航**的 Tab 组走覆盖；**页内 Tab 行**（仓库页）仍 fade-through —— 判据写进 `ui-design.md` §3。

> ⑮ **覆盖过渡省掉「全层重组」+ 真机日志解析留档**（2026-11-29，versionCode 374，日志驱动）：
>   373 的日志包解析（`review/log-2026-11-29-perf.md`）显示：**覆盖本身不贵**（切 Tab 的稳态帧
>   33–57ms，动画段中位 13.6ms，与旧淡化档 8.9–15ms 同档），但有一处**组件自伤** ——
>   第一版把 `enter`（每页新建的 `Animatable`）与 `dir` 当普通参数下发给每一层，保活层都在同一棵树里，
>   于是**切一次 Tab 把三个页面全量重组**：真机「切回概览」那一帧 **191.5ms 全在动画（=重组）段**，
>   而旧 `TabSwitcher`（只让参与切换的两层重组）同类帧只要 9–15ms。
>   修法（行为零变化）：方向收进 `@Stable CoverRun`（`remember` 一次、绘制期读）、`enter` 只发给当前页
>   （其余恒 `null`）、每层一条 `remember(target)` 的稳定内容 lambda（调用方的 lambda 走
>   `rememberUpdatedState`）、`visible` 保持参数（只有被盖住那页会变）。
>   钉子：`SpringCoverTest` +1 例（未参与切换的层必须能被整层跳过重组）。
>   同包的其余结论（不属于动效，未改）：动态/仓库首帧绘制 180–186ms、首次进动态的主线程等待 629ms、
>   设置页/日志页 156–221ms 证明 `heavyFirstFrame` 的降级该保留；这一程刷新率锁 60Hz（32ms 预算）。

> ⑯ **动态页事件流加「进程内 TTL」，切 Tab 不再每次重拉**（2026-11-29，versionCode 375，日志驱动）：
>   374 的日志（`review/log-2026-11-29-perf.md` 的续篇）显示：每次切回「动态」都会重打
>   `/users/{login}/events`（3 页、300 条）并重新解析 —— 34 秒的会话里切了 3 次动态就 3 次，
>   对应帧是 **等待 296.4ms**（主线程解析/落盘）+ **动画 148.7ms**（300 条重新落进列表）。
>   同一页的贡献日历走 `PageCache`（10 分钟 TTL + 直出），所以只有事件流这条腿在空转。
>   现在给它一个**进程内 TTL**（2 分钟，与通知页同一档）：`shouldReloadEvents(now, lastSuccessAt, existing)`
>   是纯函数 —— 没数据必拉、TTL 内且已有数据不拉、TTL 到期才拉。不落盘（冷启动列表本来就空，必然拉一次）。
>   **顺带修一条会误导人的日志**：贡献日历原来不管有没有真的发请求都写「POST /graphql …」，
>   读日志的人（含这次慢帧分析本身）会以为每次切 Tab 都在打 GraphQL。现在用一个
>   `wentToNetwork` 标志区分：真回源写 `POST /graphql …`，命中缓存写 DEBUG「贡献日历命中缓存」。
>   钉子：`EventsReloadTest` 4 例（TTL 内不拉 / 到期拉 / 无数据必拉 / 从没成功过必拉）。

> ⑰ **事件流 TTL 改进程级记忆 + 临时重组探针**（2026-11-29，versionCode 376，日志驱动）：
>   ⑯ 的 TTL 有一个**寿命错误**，374→375 的复测日志立刻打脸：一程里切到动态 **25 次**，
>   仍然打了 **6 次** `/users/{login}/events`（300 条 × 3 页）。原因不在判据（`shouldReloadEvents`
>   完全正确），而在**记忆放的层级**：375 把时间戳放在 `ProfileActivity` 的 `remember` 里，
>   只要**离开个人页**（进设置 / 项目 / 星标 / 任务），`PageSwitcher` 就把整棵个人页子树移出组合树，
>   时间戳连同页面一起没了，回来又当「从没拉过」。现在改到进程级 `ActivityMemory`
>   （类 + 单例 + 可注入时钟，与 `EventSourceMemory` 同一套路），**按 login 分桶**（多账号不串）。
>   TTL 内的收益恢复成设计值：连续切 Tab 零请求（日志里 23:17:42–23:17:49 四次切换 0 次请求）。
>   同包还有一件**临时诊断**：`ui/log/ComposeProbe.kt` 的 `RecomposeProbe(tag)` 在页面体首行
>   （概览 / 仓库 / 动态）与覆盖切换器体各记一条 `[重组] X 第 N 次`。要解决的是 373 起一直没结清的那个
>   问号：切 Tab 时**动画段（= 重组）100–200ms 到底是谁在重组** —— 帧日志只能给「段 + 页面标签」，
>   而页面标签取的是最近一条 UI 日志，分不清进入页 / 被盖住的页 / 切换器本身。
>   探针必须是 `@NonRestartableComposable`：普通 composable 在参数不变时会被跳过，读数会假性为 0。
>   诊断包用，收尾时把 `ComposeProbe.ENABLED` 置 `false`（或整文件删除）。
>   钉子：`ActivityMemoryTest` 4 例（没记过返回 0 / 按 login 分桶 / 只留最近一次 / 跨页面销毁仍有效）。

> ⑱ **探针读数落地：事件流连列表一起缓存 + 起播门控 + 可见性改 State 下发**（2026-11-29，versionCode 377）：
>   376 的 `[重组]` 探针（334 条，与帧时间线逐毫秒对齐）回答了 373 起没结清的问题：
>   **切 Tab 最贵的那帧不是「切换器多做了事」**，而是「进入页首次组合 124.9ms + 首次绘制 200.5ms」
>   （漏采 18 帧）；稳态每次切换 40–130ms = **两页各自重组 50–70ms** + 绘制 20–90ms。
>   据此三件一起收：
>   ① **事件流连列表一起缓存**（`ActivityMemory` 存 `List<ActivityEvent>` + 时间戳，按 login 分桶；
>   `ProfileActivity` 初值从记忆**同帧直出**）。376 只记时间戳时，重进个人页 `events` 是空的，
>   `shouldReloadEvents` 第一条（`existing <= 0`）直接命中 —— 真机 19 次切动态仍打 4 次、
>   相隔只有 5~12 秒。现在 TTL 内的收益才是设计值。
>   ② **起播门控 `CoverMotion.GATE_MS`（33ms）**：换页后先 `delay` 再起播，把目标页首帧的组合 /
>   首次绘制挪到位移开始之前 —— 门控期屏幕上只有静止的旧页（新页还在侧边外），看不出差别，
>   但弹簧从此从 0 开始走、第一段是连续帧。与 `PageMotion.ENTER_DELAY_MS` 同一思路。
>   ③ **可见性改 State 下发**（`LocalPageActiveState` + `rememberPageActiveState`）：
>   `PageBackHandler` 仍读布尔版（返回键要在组合期判），但**页面体**改用 State 版 ——
>   `rememberPageResumeTick` 现在只在 `snapshotFlow` 里读 `.value`，于是「我是不是当前页」翻转
>   不再让整页重组。四个下发点（PageSwitcher / TabSwitcher 保活层 / PanelSwitcher / 覆盖层）都补了这一份。
>   钉子：`PageTransitionsTest` +1（可见性必须 State 下发、resume tick 必须在 effect 里读）、
>   `SpringCoverTest` +1（必须过门控、必须下发 State 版）、`ActivityMemoryTest` 扩到 6 例（含「列表也记住」）。

> ⑲ **动态页首屏 600ms：整页改 LazyColumn（只组合可见分区）+ 解析/折叠/日历解析下移后台 + 贡献墙只画可见列**（2026-11-30，versionCode 378，日志驱动）：
>   377 的复测日志（`branchbase-logs-20261130-002450.zip`，00:24:06）里，300 条事件到达那一帧是
>   **592.6ms（动画 238.7 / 绘制 321.2）**，下一帧因为主线程被占满 **610.9ms（等待 594.8）**；
>   第二次进同一页（数据已在 `ActivityMemory` 里、零请求）仍是 **535.1 + 537.8ms**。
>   第一版只改了两件事：① `parseEvents` 与分页排序挪 `Dispatchers.Default`（纯函数，与通知页
>   `parseAndApply` 同套路）；② 无筛选时的 `collapsePushes` 在 effect 里后台算好、与 `events`
>   **同一次**写回，并把折叠结果一起记进 `ActivityMemory`。真机复测（`branchbase-logs-20261130-005831.zip`）
>   显示这一版把「第 1 页解析」的等待从 **338.4ms → 183.1ms**（后者已是贡献日历解析），但事件首屏
>   仍有 **298.5 + 309.3ms**（动画 136.0 / 绘制 149.9）；把首屏活动行压到 8 条后帧仍是同一量级 ——
>   说明**成本在「整页铺开」而不是「条数」**：`Column(verticalScroll)` 会把屏幕外的类型分布 / 热力 /
>   最近活动一起组合、一起绘制。
>   第二版据此收三处：① 动态页根容器改 `BranchbaseLazyColumn`，首屏只组合可见分区（概览卡 + 贡献墙），
>   屏幕外分区在数据到达时不再参与首屏组合/绘制；② 活动行逐行 `items`（滚动到才组合），因此不再需要
>   手工「首屏 8 条 + 加载更多」，条数仍由 `ACTIVITY_FEED_MAX = 30` 封顶；③ 贡献墙只画**视口内**的列
>   （53 列 → 约 30 列，滚动时按需重画当前可见列），连同贡献日历的 371 天 JSON 解析一起挪后台
>   （消掉 183.1ms 那一帧等待）。
>   **真机验收**（`branchbase-logs-20261130-013423.zip`，0125 构建）：300 条事件到达那一帧
>   **132.6ms（动画 55.7 / 绘制 56.2）**，同一路径再没有 ≥200ms 的帧——第二次切回动态 54.7ms、
>   滚动到「最近活动」32–68ms，也没有「等待 >300ms」的帧（377 的 592.6 + 610.9 与 535.1 + 537.8 一并消失；
>   整个会话唯一的 403.7ms 等待属于冷启动首帧，独立线）。
>   钉子：`ActivityFeedLazyTest` 3 例（根容器必须是 LazyColumn / 活动行必须逐行 `items` / 上限 30 条夹逼）、
>   `ActivityMemoryTest` +1（折叠结果也记住）；`CrossfadeLayoutTest` 的调用点预期从 1 改为 0
>   （活动区不再整块 Crossfade，规则本身保留）。结论进 `frame-perf-design.md` §10，过程材料进
>   `review/log-2026-11-30-perf.md`。

> ⑳ **页面重新可见不再下发组合期 tick：`PageResumeEffect`**（2026-11-30，versionCode 379）：
>   377 的探针读数（`[重组] X 第 N 次`）量到：切一次 Tab，进入页与离开页都会重跑页面体
>   （合 50–70ms 重组）。到 378 为止还剩一条**结构性**原因：`rememberPageResumeTick()` 返回一个
>   自增 `Int`，页面把它加进 `LaunchedEffect` 的键 —— 于是「我是不是当前页」一变，页面为了读
>   新的键**必须重组**。这次把「什么时候重新跑」整个搬进 effect：新增
>   `PageResumeEffect(vararg keys, skipInitial = false) { … }` ——
>   组合期只取 `LocalPageActiveState` 这个**对象**（引用不变 ⇒ 无组合期依赖），
>   effect 里 `snapshotFlow { active.value }`：首值决定首轮要不要跑（当前页 ⇒ 立即跑，等价旧 tick=1；
>   组合出来时不可见 ⇒ 等第一次可见），之后只在「隐藏 → 可见」边沿跑；
>   切走**不取消**在飞的那一轮（保活页允许后台跑完，与旧 tick 的取舍一致）；
>   `block` 经 `rememberUpdatedState` 取最新闭包。
>   覆盖 11 处取数 effect（首页 / 消息页 / 个人页 3 处 / 仓库页 6 个列表）+ 待提交草稿清单
>   （`skipInitial`：初值仍在组合期算一次，之后由 effect 驱动）+ 仓库文件页
>   （`rememberLocalRepoGitState` 自己在 `produceState` 里观察可见性，两处调用点去掉
>   `gitTick + resumeTick`；Git 面板的 3 个取数 effect 一并换掉）。
>   `rememberPageResumeTick()` 删除。钉子：`PageTransitionsTest` +1（全 App 主源码不许出现
>   `rememberPageResumeTick(` / `+ resumeTick`）、原有「可见性必须 State 下发」与「三个切换器都下发」
>   两条保持；`NAVIGATION-NOTES` 的可见性小节同步改写。
>   **真机复测**（`branchbase-logs-20261130-020231.zip`，0151 构建，同一台 OnePlus PJD110 · 锁 60Hz）：
>   个人页 Tab 切 19 次，0.6s 内**完全没有慢帧** 9 次、首帧动画段中位 **6.4ms**（378 同组 8 次 / 2 次 / 12.5ms）；
>   仓库页子 Tab 切 16 次，13 次无慢帧、有帧的 3 次动画段 **2–4ms**；首页 ↔ 消息连续切 6 次，
>   动画段 **2.2–2.7ms**（首访消息页的 102.9ms 是首次组合 + 50 条数据到达，不是切换）。
>   刷新行为无回归：切回动态 / 个人页 / 消息页都是 `L1 直出 + TTL 命中`（日志里那行
>   `GET /user/repos → 200`、`GET /notifications → 200` 是旧文案，实际 L1 命中后未联网，见 review §5）。

> ㉑ **帧口径跟随刷新率 + 设备显示配置进日志与导出包**（2026-11-30，versionCode 380，真机误判驱动）：
>   这一轮真机一直按 **60Hz** 攒基线（`FrameWatch` 的 16ms 预算 / 32ms 慢帧）。用户指出机器支持 120Hz，
>   一查：`settings get system peak_refresh_rate` = 60、`settings get secure oplus_customize_screen_refresh_rate`
>   = 2（ColorOS 的「标准/60Hz」档），`dumpsys display` 的 `primary / appRequest` 都是 60 —— 是**系统设置**
>   锁的，与 App 无关（代码里没有任何 `setFrameRate`）。切到 120 后再导出，又暴露两个日志层面的问题：
>   ① 设备档案只在 `App 启动` 记一次，整份包仍写着 60Hz；② 阈值写死 60Hz，120Hz 下 16–32ms 的帧
>   **一条都不进日志**（看起来「变干净」，实则仪表失灵）。
>   收法：① 预算 = `floor(1000/Hz)`、慢帧 = 2×预算（60Hz → 16/32，输出与旧口径**逐字一致**；
>   120Hz → 8/16，小结末尾带「（120Hz）」）；② `FrameWatch` 注册 `DisplayManager.DisplayListener`，
>   运行中切刷新率记一条 `[设备] 刷新率变化 60.0Hz → 120.0Hz（预算 8.0ms / 慢帧 16.0ms）`；
>   ③ 设备档案在「面板支持高刷、系统锁在 60」时直接写明，并附 ColorOS 私有键的档位含义；
>   ④ 导出包 `report.md` 的「设备档案」改为**最近一次启动的整块** + 一行**导出时（live）**的显示配置；
>   ⑤ `tools/perf/frame-baseline.py` 解析小结里的预算 / Hz，报表不再写死「超 16ms」。
>   钉子：`FrameWatchFormatTest` +1（120Hz 小结 / 60Hz 逐字不变）、`FrameWatchThrottleTest` +1
>   （120Hz 下 20ms 的帧必须记）、`DeviceProfileFormatTest` +2（预算与 ColorOS 键）、
>   `LogExporterTest` +4（最近一块档案 / 最新在前的缓冲 / 时间范围正序 / 导出时配置）。
>   **真机验证**（`branchbase-logs-20261130-030401.zip`，0256 构建）：启动档案是
>   `刷新率 60Hz（…面板支持 120Hz，系统当前锁在 60Hz）· ColorOS 刷新率键 2（标准/60Hz）`，
>   导出时 live 是 `120.0Hz（峰值 120.0Hz）· ColorOS 刷新率键 3（最高）` —— 一眼就能看出
>   「启动时 60、导出时 120」，不必再猜；期间 `[设备] 刷新率变化 60→120 / 120→60` 各若干条。
>   120Hz 窗口小结为 `超 8ms 231/1109 帧（120Hz）`，20.2 / 25.4ms 这类帧开始出现（旧 32ms 口径会漏）。
>   **验证时还抓到并修掉一个 bug**：`LogManager.all()` 是「最新在前」，§5 最初只摘到 1 行「机型」；
>   现在按条目时间判断方向，两个方向都有钉子。

> ㉒ **发版工程与规则：双语发布页 + EN 门禁 + 作者/类型/贡献者 + UTC+8 + 节点耗时 + 变体注册表**（2026-11-30，versionCode 381）：
>   ① **发布页完整双语**：`release-notes.sh` 输出英文区 + 中文区，各自含「代码变更引用」与
>   「提交描述引用」；英文的逐条描述取自提交正文 `EN:` 行（**不机翻**），规则生效前的历史提交
>   用 `release-en-summaries.tsv` 按 SHA 补录；作者 `@` 走 `release-authors.tsv` > noreply >
>   GitHub API；另加 `Changes by type` 与 `Contributors`。官方那段只有英文的自动说明关闭，
>   避免页尾出现单语英文。
>   ② **EN 门禁与 UTC+8**：`check-commit-en.sh` 进 CI `commit-msg`，发布脚本
>   `--require-en-since 2026-11-30`；时间基准固定 +08:00（workflow `TZ`、`assemble.sh`、
>   脚本 `%cd` + `date=format-local`；容器无 tzdata 时退回 POSIX `UTC-8`）。
>   ③ **节点耗时**：`ci-timing-report.py` + `timing` job 调 jobs API，把每个节点的排队 / 运行 /
>   结论 / 占墙钟写进 run Summary；不阻断发布。
>   ④ **变体注册表**：`variants.json` + `variant-matrix.py`，compile/package 矩阵由
>   `fromJSON` 生成；`signatureProbe` / `outputSubdir` 为 future edition 铺路；
>   `variants-test.sh` 钉 5 / 4、签名探针、输出目录。
>   ⑤ **文档**：README 中英双语加 Roadmap（标准 / 企业 / 轻量 / custom / theme）；
>   BUILD-NOTES §8–§10 记录规则、复用方向与变体规划。
>   验证：`variants-test.sh` / `release-notes-test.sh` / 四个 workflow YAML 解析；本次正式版
>   流水线作为矩阵接线的首次实跑。

> ㉓ **矩阵 job 名可读性 + timing 报表兜底**（2026-11-30，versionCode 382，发布后发现的显示问题）：
>   动态矩阵的自动 job 名会把**全部 matrix 值**拼进去（`compile (trial, test, standard, beta,
>   com.branchbase.test, -test, :app:compileTrialKotlin …)`），Actions 图和 timing 表都读不清。
>   给 compile / package 加显式 `name: compile · ${{ matrix.id }}` / `package · …`；
>   `ci-timing-report.py` 再加一层兜底：job 名匹配 `compile|package (...)` 时只保留前缀 + 第一个值。
>   不影响 381 的产物；下次发版生效。

> ㉔ **accessible UI profile 第一刀：构建期字体缩放 + UiProfile 令牌**（2026-11-30，versionCode 383，实验）：
>   `-PuiProfile=accessible` → `BuildConfig.UI_PROFILE`；`UiProfile` 令牌（字体 ×1.25 / 高对比 /
>   减动效 / 触控 48dp），`MainActivity` 在 `setContent` 前 `UiProfileRuntime.init`，根组合用
>   `LocalDensity` 在系统 fontScale 之上再乘一档，并下发 `LocalUiProfile`。
>   **只接了字体缩放**：高对比色板、动效关闭、`iconTap` 的 48dp 触控目标仍是标记位，后续切片。
>   不传 `-PuiProfile` 时 `standard`，`fontScaleMultiplier=1f`，根 density 与改动前一致；
>   `UiProfileTest` 5 例 + `UiProfileWiringTest` 1 例，默认与 accessible 两种构建都通过。
>   没进注册表、没发版；`BUILD-NOTES.md` §10.7 记录边界与下一步。

> ㉛ **后续计划整合为根 `PLAN.md`**（2026-11-30，versionCode 390）：
>   把 382–389 的现状、accessible / 字体 / 变体注册表、lite / enterprise / custom / theme 的路线、
>   发版与验收待办、并发 / 构建 / UTC+8 / EN 规则收进一份根 [`PLAN.md`](../../PLAN.md)，
>   供后续 Agent 直接扫描；不改变代码与产物。

> ㉜ **预测性返回：层级页侧滑跟手**（2026-11-30，versionCode 392）：
>   用户反馈「侧滑返回没接预测性返回、不跟手」的落地。**系统侧**：`activity-compose` 1.8.0 → **1.9.3**
>   （`PredictiveBackHandler` 自 1.9.0 起提供；停在 1.9.x 是因为 1.10+ 会把 lifecycle / core 一起抬两代，
>   不是这一刀要付的代价）+ 清单显式 `android:enableOnBackInvokedCallback="true"`
>   （不开系统根本不会发手势进度）。全仓无 `onBackPressed()` 覆写、无 `KEYCODE_BACK` 拦截，
>   切到 OnBackInvoked 不影响既有链路。
>   **应用侧**：新 [`PredictiveBack.kt`](../../app/src/main/java/com/branchbase/ui/navigation/PredictiveBack.kt)：
>   ① `progress`（系统归一化的 0..1）按 **0.45 屏宽**映射 —— 1:1 的话系统阈值刚过半页面就整个消失，
>   看着像「页面没了」而不是「跟着拖」；
>   ② `PageSwitcher` **每格一份** `PredictiveBackPreview`，位移只走 `graphicsLayer`（不重排、不重组），
>   左缘阴影画在层外（只在该页被拖时画）；
>   ③ **提交先补完位移再 `onBack`**：不然手势停在 45% 就切状态，旧页会先「跳回 0」再滑出去；
>   补完之后旧页在屏外播退场（看不见），新页由 `coverBack` 的 `EnterTransition.None` 当帧就位；
>   ④ **取消**用 `withContext(NonCancellable)` + 同一个弹簧复位（被取消的协程里直接 `animateTo` 会立刻抛）；
>   ⑤ **非手势返回**（返回键 / TalkBack / 遥控器）在 activity 1.9.x 里是「建实例 → 关 channel」、
>   `Flow` 一个事件都不发 —— 所以只有真收到过 `progress > 0`（跟手指走过）才补位移，
>   否则当帧 `onBack()`，不给返回键加延迟。
>   **降级**：API < 34（没有 `onBackStarted/Progressed`）与关闭动效档 → 当帧 `BackHandler`，
>   不多等 180ms 收尾；页面自己的 `PageBackHandler`（编辑态 / 多选态）后注册、优先生效，那里不预览 ——
>   「退出编辑态」不是一次页面切换，把整页滑走是错的。
>   **显式取舍**：手势后面露出的是壳子底色、不是上一页 —— `PageSwitcher` 同一时刻只组合当前页
>   （377 那一轮的性能结论），现场组合上一页正好是「手势第一帧掉帧」。预览的是**位置**，不是内容。
>   新增 `PredictiveBackTest` 8（映射 + 接线 + 清单 + 依赖版本）；同步 `BackConsumptionTest`
>   （裸 `BackHandler` 白名单加 `PredictiveBack.kt` 的降级分支、注册必须早于 `content(target)`）。
>   **仍需真机验收**：Android 14+ 手势导航下，进入仓库详情 / 设置二级页后侧滑 —— 跟手、取消回弹、
>   提交不闪白；关闭动效档下确认是当帧返回。

> ㉝ **消息卡滑动底色收束到卡面**（2026-11-30，versionCode 393）：
>   用户截图反馈：消息列表里「红色 / 蓝色的底色没有收束到卡片底」。**两处叠加**：
>   ① `SwipeToReadRow` 的 `backgroundContent` 用 `fillMaxSize()` 铺满**整个滑动盒**，而 1.4.99
>   改浮层卡时把「左右 12dp、上下 3dp」的留白从容器挪进了滑动盒内部、圆角 8 → 12dp —— 色块
>   于是比卡面左右各宽 12dp、上下各高 3dp，圆角还是旧的 8dp，卡底漏出一条红/蓝，四角露出
>   「方一点的角」。
>   ② 绘制条件是 `currentValue == Settled`：它表示「没有停在已滑出的锚点上」，**静止时同样是
>   `Settled`**，等于每时每刻都在画。1.4.99 之前内容正好铺满滑动盒、被不透明卡面挡住，写错也
>   看不出来（1.0.86 复查还留下「圆角两边都是 8dp，吻合」这句，1.4.99 起过期）。所以静止的列表里
>   每张卡四周都有一圈极浅蓝，**已读行也有** —— 这是它与「未读」语义无关的旁证。
>   修法：判据换成 `dismissDirection != Settled`（material3 1.4.0 里它就是 offset 的符号，
>   offset == 0 ⇔ Settled，真滑动与回弹期间都为真）；底色戴上同一份留白与圆角 —— 三个值抽成
>   文件级 `NotifRowPadH` / `NotifRowPadV` / `NotifRowShape`，卡面与滑动底色**同源**，不再各写一份数字。
>   像素核对（真机截图 1380×3036，3.75 px/dp）：静止时卡周的 `#E1EDFB` = `Blue500(#0969DA)`@12%
>   压白，右滑的 `#F3E3E4` = `DangerText(#9E1C24)`@12%；色块比卡面左右各宽 45px、上下各高 11~12px，
>   与上面两条一一对上。
>   顺带：`丢弃 / ✓ 已读` 的图标文字由「距屏边 16dp」变为「距卡片边 16dp」（同一条 padding 的结果）。
>   `assembleDebug` 通过；已覆盖安装到 `com.branchbase.beta`（与 392 同号）真机确认。

> ㉞ **桥接层错误归一化收口：删掉按「空串」判失败的私有副本**（2026-12-01，versionCode 394，issue #2 P0-1）：
>   `engineErrorOrNull()`（按 `ERROR:` **前缀**判定，截断 300）早就是桥接层的约定，并有
>   `GitErrorConventionTest` 钉住「不是 ERROR 开头按成功处理」；但「协作与仓库管理」那一节另起了
>   私有副本 `err()`，写成「空串即成功、非空即失败」—— 而 GitHub 的 POST/PATCH **成功时返回
>   JSON 响应体**。于是建分支 / 开 PR / 合并 PR / 发表与编辑评论 / 关闭重开 issue / 更新 ref /
>   改默认分支 / 改个人资料 / REST Watch 订阅这 11 个写操作**服务端已成功、界面却弹被截断的
>   原始 JSON**（`{"url":"https://api.github.com/…`）：评论草稿不清空、重试会重复发送；
>   「关闭并评论」还会两件事都执行成功、界面全报失败。DELETE 与 workflow dispatch 成功是
>   204 空体，原来就没受影响（报告列的 12 处里有 1 处属于此；`674` 星标空体没事、REST Watch
>   订阅必中）。
>   修法：删 `err()`，18 个调用点 + 5 处同形状内联判定（`fetchRemote` / `checkoutBranch` /
>   `createBranchLocal` / `deleteBranchLocal` / `discardAllChanges`）统一走 `engineErrorOrNull`，
>   截断口径回到约定的 300 字符。
>   钉子：`GitErrorConventionTest` 补「成功的 JSON 响应体不是错误」（就是这次的回归形状）与一条
>   源码级检查（`RustBridge` 不得再出现按空串判失败的形状、不得再有 `private fun err(`、
>   不得再用 160 截断）。`:app:testDebugUnitTest` 1407 通过 / 0 失败。

> ㉟ **本地 git 三处「静默丢数据 / 假成功」收口**（2026-12-01，versionCode 395，issue #2 P0-3）：
>   ① `pull_repo` 快进时**先移 ref、再 `checkout_head(force)`**：`force` 是「整棵工作树回到
>   HEAD」，实测连上游根本没碰过的脏文件也会被回滚（`worktree_dirty` 全仓只在 `merge_branch`
>   用过一次）。改成「先 `checkout_tree`（safe）再移 ref」—— 与 `merge_branch` 和 git 同序；
>   检出被挡时给 `DIRTY_WORKTREE`（这个码本来就在码表里，`i18n-migration.md` 的「拉取」行也
>   列了它，只是引擎从没产出过）。实测：上游只动 `b.txt` 时本地 `a.txt` 的改动原样保留；
>   上游动 `a.txt` 时拒绝，HEAD 与工作区一个字不动。
>   ② 撤销页「撤销最近一次提交并丢弃改动」错调 `reset --hard origin/<branch>`：确认卡只披露
>   **一个**提交，实际把 HEAD..origin 之间**全部未推送提交**一起删掉。新增
>   `reset_hard_to_parent`（`reset --hard HEAD~1`）与 `nativeGitResetHardPrevious`；预检从
>   「hasParent && hasRemoteRef」收到只看 `hasParent` —— 撤销最近一次提交与远端无关，本地没有
>   `refs/remotes/origin/*` 也该能用。
>   ③ `amend_message` 用 `repo.commit()` 传 HEAD 的父提交，libgit2 必拒
>   （实测 `-15 current tip is not the first parent`，根提交同样失败）。改 `Commit::amend` ——
>   注意 git2 0.18 的第四个参数是 **message_encoding**、不是 parents：写错位会「sha 变了、
>   信息却没变」，比直接报错更难发现。这一版的自测就是这么抓出来的。
>   ④ push 被服务端拒收仍报成功：补 `push_update_reference` 回调（libgit2 只把传输 / 解包失败
>   报 `Err`，逐 ref 拒收走 `push->status`；不注册回调时 `git_remote_push` 返回 0）；
>   `push_set_upstream` 改完 URL 后重新 `find_remote`（旧 handle 仍会推到旧仓库）。
>   钉子：新增 `core/tests/git_safety.rs` 5 例 —— 拉取保留脏文件 / 拉取拒绝覆盖脏文件 /
>   撤销只退一个提交 / 初始提交拒绝撤销 / amend 改写而非新建。`cargo test` **164 通过**；
>   `:app:testDebugUnitTest` 相关三组 29 例通过（含 `JniSignatureTest` 对新符号的对齐）。
>   ⚠️ **本版改了 Rust，`.so` 必须由 CI 用 cargo-ndk 重建**：本机没有 NDK/clang，
>   本地 `assembleDebug` 打出的包仍是旧 `.so`，撤销页会 `UnsatisfiedLinkError`。

> ㊱ **自建证书链校验：签名结果与有效期改为严判**（2026-12-01，versionCode 396，安全加固）：
>   `core/src/git/mod.rs` 的 `verify_cert_chain` 用 `verify(...).is_err()` 判签名 —— 而 OpenSSL 的
>   `X509_verify` 在「签名不匹配」时返回的是 **`Ok(false)`**，只有内部错误才返回 `Err`。于是
>   「issuer 名对得上可信根、签名却对不上」的证书会被判成链走通 —— 自建校验一旦判「通过」，
>   它自己就是最终判定，`check_cert` 返回 `CertificateOk` 之后 libgit2 不再复核，底层全部检查
>   被这一句绕过。
>   另一处：链走通不看 `not_before` / `not_after`，过期证书同样放行。
>   修法：签名判 `matches!(verify(...), Ok(true))`；新增 `cert_is_currently_valid()` 逐级查有效期。
>   整体结构不变 —— 自建校验**只用于「乐观接受」**，判不过就 `CertificatePassthrough`
>   交回 libgit2 内置校验（fail-closed）。
>   钉子：`forged_issuer_name_is_not_a_valid_chain`（用真实 OpenSSL 造一张「冒用可信根 DN、
>   自己签自己」的证书，先把洞打穿再钉住）与 `expired_certificate_is_not_accepted`。
>   `cargo test` 166 通过。
>   注：按 M0 纪律本单**暂不单独推送**，与 397–400 一起发。

> ⓵ **搜索 / 分页 / PR 详情 / Diff key：12+ 列表可翻页，PR 详情能看 diff / 评论 / 评审，多 hunk 不再崩**（2026-12-02，versionCode 412，M2 408）：
>   ① **代码搜索点击不再 404**：`/search/code` 的 `repository.full_name` 是 `owner/repo` 两段，
>   改造前直接把它当 `repo` 传给 `SearchTarget.File`，深链接拼成 `/repos/owner/owner/repo/...`
>   （issue #2 P0-4 C-1）。新增纯函数 `codeFileTarget`，先用 `ownerRepoOf` 拆开再拼目标，
>   卡片展示仍补回 `owner/`。钉子 `SearchTargetTest`。
>   ② **翻页失败不再清空结果**：搜索页把首屏错误与翻页错误拆成两个状态；翻页失败只进页脚
>   （说明 + 重试），已有结果留在屏幕上；整屏错误只在「一条结果都没有」时出现
>   （issue #2 P1-7：原来 `searchError` 分支排在所有结果之前）。
>   ③ **12+ 列表补齐分页**：新增共用纯逻辑 `ListPaging.kt`（`pagedPath` / `pageItemCount` /
>   `pageMayHaveNext` / `appendUnique` / `ListPagingFooter`），接到仓库 issue / PR / 提交 / 发布 /
>   工作流 / 工作流运行 / 仓库级全部运行 / 分支 / 贡献者、PR 文件与评论、run 产物。
>   **「到底」按服务端原始条数判**，不是按过滤后的条数 —— `/issues` 会混进 PR，上层过滤后
>   可能一页 0 条；按解析条数判会把真正的 issue 永远关在第二页之外（issue 里「Issues 被 PR
>   占满、首屏显示 0 议题」）。issue 页在「本页全是 PR」时给一句说明并保留「加载更多」。
>   ④ **仓库 PR 列表已合并不再标红**：`/pulls` 对已合并 PR 返回 `state=closed` + `merged_at`，
>   改造前只解析 `state`，已合并全画成「已关闭」红色。`PullItem` 补 `merged` 与 `displayState`
>   （`merged_at` 走 `optNonNullString`；JSON null 不会变成字符串 `"null"`）。
>   ⑤ **PR 详情能看 diff / 评论 / Review**：`PullFile` 补 `patch`（之前解析层直接丢掉），
>   每个文件可展开，复用 `parseUnifiedDiff` + `DiffLineRow`；新增 `PullReview` 与
>   `parsePullReviews`，详情页并行拉 `/issues/{n}/comments` 与 `/pulls/{n}/reviews` 并渲染
>   （`CommentCard` 从死代码变成真实路径）；文件 / 评论各自分页。
>   ⑥ **`LocalDiffScreen` 多 hunk 重复 key 崩**：所有 hunk 头的 `oldLine` / `newLine` 都是 null，
>   同一文件两个 hunk 会拼出相同 key，`LazyColumn` 直接抛 `IllegalArgumentException`
>   （issue #2 P0-4 A）。`LocalDiffRow.Line` 补文件内下标 `ordinal`，key 抽成纯函数
>   `localDiffRowKey`（文件路径 + 下标）；钉子用「同一文件多 hunk」的 fixture 钉住唯一性。
>   ⑦ **C-2 复核**：搜索 PR 的 `merged` 判定已在 401（395-余）改为 `isPullMerged`
>   （`optNonNullString`），本单复核仍成立，并随仓库 PR 列表一起覆盖。
>   验证：`:app:testDebugUnitTest` **1578 通过 / 0 失败 / 1 skipped**（基线 1567 + 11 条新钉子）；
>   `cargo test` 183（未改 Rust）；`assembleDebug` / `assemblePerfBeta` 成功（versionCode 412，
>   `aapt2 dump badging` 核对）；perfBeta **17,377,640 B**（比 411 的 17,355,148 B +22.5 KB），
>   `class_defs` 6,051，icons 类 0，`baseline.prof` 仍在；i18n 与 EN 门禁通过。
>   未做（归 409 起）：文件编辑器的 6 小项（硬编码 `main` / 漏 `?ref=` / 未回写 sha /
>   feedback 只写不读 / `.base` 未过滤 / 离线冲突「保留本地」死循环）本单只复核**仍成立**，不提前修。

> ⓶ **编辑器 / 通知：文件编辑按分支读写且二次编辑不再 409，反馈不再静默，撤销丢弃真的恢复**（2026-12-03，versionCode 413，M2 409）：
>   ① **文件编辑器 6 小项（issue #2 P0-4 D 组）**：读、写、缓存键三处共用页面上的 `ref`
>   （`defaultBranch`）。改造前内容 GET **不带 `?ref=`**（拿到的是仓库默认分支）、`putContents` /
>   `commitFiles` 硬编码 `"main"` —— 非 main 仓库「看的是 A 分支、提交到 B 分支」，目标分支没有
>   该文件时直接 404。单文件提交成功后从 PUT 响应回写**新 blob sha**（`content.sha`，解析失败
>   退回一次只读 GET），批量提交按 ref 重读一次 —— 不回写的话第二次编辑保存必 409。离线冲突
>   「保留本地」除更新内存 sha 外，还改写草稿基准文件（`saveDraftBaseSha`）：只改内存会让紧接着的
>   `detectRemoteChange()` 再判一次冲突，同一个弹窗原地复活。
>   ② **草稿旁挂文件不再混进提交清单**：`.base`（草稿基准 sha）与 `.remote`（冲突另存的远端版本）
>   是紧挨草稿的元数据，原先被整目录 walk 一起列进待提交清单（批量模式会把一段 sha 文本提交成
>   `Foo.kt.base`）。纯函数 `stagedDraftPaths` 按「成对出现」识别 —— 仓库里真叫 `Foo.base` 的文件
>   不会被后缀一刀切误杀；`.base` 再兜一层「内容是 40 位 hex」的判据，旧版本留下的孤儿也能认出来。
>   批量提交成功时连同旁挂文件一起删。
>   ③ **28 处 `feedback` 写入接通界面**：文件页原先只写不读（提交成功/失败、草稿保存、模式切换、
>   冲突另存、工作台动作……全部静默）。新增底部反馈条，语气取自产生方的 `ok`（不按文案猜颜色，
>   文案切英文后 `contains("失败")` 不成立），点按收起、6 秒自动收起。
>   ④ **Sora 编辑器释放 + 输入法吞字**：`CodeEditor.release()` 以前从未被调用
>   （`onDetachedFromWindow` 只停光标闪烁，language / 内容监听 / 输入连接都还挂着）。改用
>   `AndroidView(onRelease = …)` 释放并撤销 `subscribeEvent` 凭据。文本回灌改由调用方显式
>   声明（新增 `textRevision`：只有恢复草稿 / 放弃草稿回到原文才 +1），**不再按「与 `text`
>   不一致」比较** —— 真机 `adb shell input text` 连打复现了反向 `setText` 把已输入字符
>   抹掉并打乱顺序（`t－tdesdraft-test`）：输入法合成 / 快速连打时 `text` 会暂时落后于编辑器
>   内部文本，任何一次无关重组按文本比较回灌都会吞字。
>   ⑤ **0 未读不再误清全站**：`mark-all-read` 是服务端整表清空，作用范围是**整个收件箱**。
>   改造前按当前视图 `rows` 算目标：视图 0 未读（被分类 / 关注点 / 类型 / 时间筛掉）也照样发请求，
>   用户没看见的未读被清掉且无回滚依据（issue #2 P0-4 J）。现在目标取
>   `markAllReadTargets(liveItems)`；为空时只做一次**只读**刷新（`load(force = true)`），
>   一次远端写都不发。撤销回滚覆盖整批目标。
>   ⑥ **左滑丢弃的撤销真的恢复**：`discardLocal` 会把行从 `items` / 快照删掉，而撤销只把 id 从
>   「丢弃集合」去掉 —— 「全部 / 未读 / 参与」三个分类都不恢复（只有「已完成」因行源是归档
>   看起来有效，issue #3 P1-3）。撤销现在按原下标把行插回 `items`、`NotifSnapshot` 与
>   `participatingItems`（纯函数 `restoreDiscardedRows`，刷新后下标变化也不会越界）。
>   验证：`:app:testDebugUnitTest` **1599 通过 / 0 失败 / 1 skipped**（412 基线 1578 + 21 条新钉子：
>   `FileEditorDraftTest` 13、`NotificationUndoAndMarkAllTest` 8），`:editor:testDebugUnitTest`
>   **17 通过 / 0 失败**（+3，`EditorLifecycleTest`）；`cargo test` 183（未改 Rust）；
>   `assembleDebug` / `assemblePerfBeta` 成功，`aapt2 dump badging` 核对 **versionCode 413**；
>   perfBeta **17,394,024 B**（比 412 的 17,377,640 B +16.1 KB），`class_defs` **6,062**
>   （412 是 6,051），icons 类 **0**，`baseline.prof` 5,990 B 仍在；i18n 与 EN 门禁通过。

> ⓷ **Actions / 日志 / 下载器 / 翻译 / 多媒体：重跑走运行级端点，CI 日志能折叠能去色，产物安装与 SVG 修好**（2026-12-03，versionCode 414，M2 410）：
>   ① **重跑改调运行级端点**：旧实现 `onReRun = { dispatchTarget = it }` 把「重新运行」送进
>   dispatch（新建运行）表单；路由表里 `runDetailPage` 又排在 `dispatchTarget` 之前，于是点击
>   什么都不发生（issue #3 P0-7a + issue #2 P1-7）。新增 `WorkflowRerun.kt`：`conclusion == failure`
>   走 `POST /actions/runs/{id}/rerun-failed-jobs`（只重跑失败任务），`cancelled` / `timed_out` 等
>   其余结论走 `POST /actions/runs/{id}/rerun`（整跑）。运行详情菜单直接调用、受理后 toast 并静默
>   刷新；`onReRun` 透传链一并删除。路径选择是纯函数，钉子 `WorkflowRerunTest` 3 例。
>   ② **回前台不再清空运行详情**：改造前 `LaunchedEffect` 无条件 `loading = true` 并清空
>   run/jobs/artifacts/注解/展开态，切回前台先闪一次骨架。现在只有**换了一条运行**才清状态，
>   刷新与回前台都是静默回源（旧内容留在屏幕上，失败也不覆盖）。
>   ③ **日志折叠按「值为真」判定**：原实现用 `collapsed.keys` 当折叠集合、用值表达展开状态，
>   `collapsed[idx] = false` 后键仍在集合里，**折叠后永远展不开**（issue #2 P0-4 I）。改取
>   `filterValues { it }.keys`，展开时直接 `remove` 键；`remember` 的 key 也换成这个集合，
>   值变化会真正触发重算。
>   ④ **ANSI 转义剥离**：`:joblogs` 新增 `stripAnsi`（CSI 颜色 / 光标、OSC 超链接、单字符 ESC），
>   先剥 ANSI 再剥行首时间戳，group 标题同样处理。彩色日志不再把不可见控制码带进搜索与
>   「仅看错误」过滤；钉子 `AnsiStripperTest` 5 例。
>   ⑤ **日志页三处死按钮 / 死状态**：`在浏览器打开` 原来是空 `onClick`，现在接 job 详情的
>   `html_url`（同一请求顺带解析，缺失时整项不显示）；`跳到最新` 错绑到「搜索命中跳转」，
>   改为滚到最后一行；`failed` 从未置 `true`，现在「取不到日志且 job 不在运行中」会进失败态并
>   给重试（旧实现把网络失败渲染成「此 job 没有输出」）。
>   ⑥ **工作流产物安装**：`downloader_file_paths.xml` 补 `<cache-path name="wf-artifact"
>   path="wf-artifact/"/>` —— 解压在 `cacheDir/wf-artifact`，缺这条 `FileProvider.getUriForFile`
>   抛异常、被吞成「无法读取安装包」（issue #2 P0-4 G）。顺带把解压从点击回调（主线程）移到
>   `Dispatchers.IO`。钉子 `FileProviderPathsTest` 读 XML 钉住两端。
>   ⑦ **下载器**：`.part` 文件名带任务 id 指纹（`release.apk.<8hex>.part`），两个仓库的同名 APK
>   不再共用一个临时文件互相拼坏；同一任务重试 id 不变，断点续传仍成立。`startForeground` 被系统
>   拒绝时落成失败（新稳定码 `FOREGROUND_DENIED` + 中英文案）而不是崩进程；收尾改
>   `stopSelfResult(lastStartId)`，新任务刚入队时不再被 `stopSelf()` 一起停掉（任务永远 QUEUED）。
>   钉子 `DownloadPathsTest` 增 2 例。
>   ⑧ **MyMemory 开箱即坏**：`RustTranslateEngine` 的「未配置模型」检查对**所有**后端生效，
>   而默认免费后端 MyMemory 根本没有模型行 —— 一上来就被判 AUTH 并熔断（issue #2 P0-4 E）。
>   判据补 `requiresKey`（抽成 `TranslateConfig.requiresModel`，纯逻辑可单测）：只有外部模型接入
>   才要求模型名。未改 Rust，`cargo test` 183 不变。
>   ⑨ **SVG 图片**：`coil-svg` 依赖一直在，但 `newImageLoader()` 没注册解码器，`.svg` 一律失败
>   （issue #2 P0-4 H）。补 `components { add(SvgDecoder.Factory()) }`。
>   ⑩ **看图缩放锚点**：`graphicsLayer` 的缩放原点是容器中心，旧公式 `(offset + pan) * factor +
>   centroid * (1 - factor)` 却把左上角当原点 —— 双击/捏合放大时内容朝左上猛飞，倍率越大偏得越远
>   （issue #2 P1-10）。新增纯函数 `ImageViewerMath.zoomOffset`（带中心项），双击与捏合都走它；
>   钉子钉住「手指下的点在缩放前后不漂移」。另：下拉未达关闭阈值松手时 `dragY` 停在半路，
>   现在用 160ms 动画回弹到 0（新手势会取消回弹，不与拖动抢同一个值）。
>   ⑪ **死按钮收口**（issue #2 P1-12）：Projects 页「+ 新建」原本只有背景没有 `clickable`，
>   接 GitHub 网页的 Projects 页；`PatInputScreen` 里两行 `DecisionOptionRow`（验证并继续 /
>   重新 OAuth 授权）回调都是空 lambda，直接删除 —— 真正的动作在底部按钮。
>   验证：`:app:testDebugUnitTest` **1602 通过 / 0 失败 / 1 skipped**（413 基线 1599 + 3 条
>   `WorkflowRerunTest`）；`:joblogs` / `:downloader` / `:imageviewer` 新增用例通过（`:translate`
>   本机仍是已知 9 条中文测试方法名的 `NoClassDefFoundError`，CI 干净）；`:editor:testDebugUnitTest`
>   **17 通过**；`cargo test` 183（未改 Rust）；`assembleDebug` **34,222,789 B** /
>   `assemblePerfBeta` **17,444,064 B**（`aapt2 dump badging` 核对 **versionCode 414**）；
>   perfBeta `class_defs` **6,157**、icons 类 **0**、`baseline.prof` **5,978 B**；i18n 与 EN 门禁通过。
>   另：本单同时把 UI 基线强化补进 [`ui-design.md`](ui-design.md) §0 与仓库根 `AGENTS.md`
>   （不为版式加辅助标签与说明，让布局自释；接手 UI 的改动专注于界面与交互）。

> ⓸ **日志第一行不再带 BOM + 时间戳**（2026-12-03，versionCode 415，414 真机验收发现）：
>   真机打开 job 日志时，第一行显示成 `﻿2026-12-03T05:15:38.9254119Z Current runner version: '2.338.2'`
>   —— GitHub 的日志文件以 **UTF-8 BOM**（`\uFEFF`）开头，BOM 挂在时间戳之前，行首 `^` 锚点对不上，
>   于是第一行的时间戳没被剥掉（其余行正常）。`splitJobLogBySteps` 在对每行剥 ANSI / 时间戳之前先
>   `removePrefix("\uFEFF")`；钉子 `AnsiStripperTest` 增 1 例（BOM + 时间戳 → 只剩正文）。
>   验证：`:joblogs:testDebugUnitTest` 通过（1869 → 1870）；`:app` / `:editor` 基线不变；
>   `assembleDebug` / `assemblePerfBeta` 重新产出（versionCode 415，本机 perfBeta **17,444,064 B**、
>   `class_defs` 6,157、icons 0、`baseline.prof` 5,977 B）。

> ⓹ **路由返回栈 + 重建恢复 + 草稿防丢：仓库 A→B 返回不再回首页，提交模式→Git 代理不再跳设置，文件草稿 500ms 落盘**（2026-12-03，versionCode 416，M2 411）：
>   ① **转屏 / 分屏 / 系统深色不再重建 Activity**：`MainActivity` 的 `configChanges` 从
>   `locale|layoutDirection` 补成 `locale|layoutDirection|orientation|screenSize|uiMode`。原来转一次屏
>   Activity 重建，`MainScreen` 的 `remember` 路由状态全丢 —— 在仓库页转屏就回首页。补上后框架只更新
>   `Resources`，Compose 的 `LocalConfiguration` 跟着更新，`ProvideAdaptiveLayout` 与
>   `isSystemInDarkTheme()` 正常重组；语言那条（应用内语言刻意声明）保留。
>   ② **`BackStackController`：返回栈成为唯一真源**：新增 `ui/navigation/BackStackController.kt`
>   （push / pop / resetTo / clear / popUntil + `Saver`）。主界面用 `BackStackController<RepoDeepLink>`
>   替换单个 `showRepo`：仓库 A 里点开仓库 B（README 链接 / 复刻结果）是 **push**，返回先回 A；
>   从首页 / 搜索 / 通知打开仓库是 `resetTo`（换根，返回回宿主）。个人页子页同样改成栈：
>   设置 → 提交模式 → Git 代理，Git 代理返回弹回提交模式，而不是写死回设置；其余二级页
>   （从设置进）返回仍是设置。`RepoDeepLink` 用 `listSaver` 存 owner/repo/深链接字段，
>   进程被回收后栈还能恢复。
>   ③ **`PageSwitcher` 接 `SaveableStateHolder`**：每个页面按 `saveableKey` 保存 `rememberSaveable`
>   状态，从 B 返回 A 时 A 的 tab / 子页 / 滚动位置回来。仓库页的路由选择状态（tab、文件页、
>   issue / PR / commit、运行详情、分支对比、四个写出口…）从 `remember` 改成 `rememberSaveable`
>   （对象型页面数据仍留在内存）。`RepoRoute.saveableKey()` 只取身份字段（发布 id / issue 号 /
>   文件路径…），不把发布正文这类整段数据拼进 key。个人页路由深度改用栈深：同为语义第二层的
>   「提交模式 → Git 代理」也有前进 / 返回方向。
>   ④ **文件草稿 500ms 防抖落盘**：编辑期间每次输入后等 500ms 写一次草稿（新输入重置计时），
>   写盘在 `Dispatchers.IO`；提交页叠上来后停写（避免提交成功清掉草稿后又被迟到写入重建）。
>   「放弃」会清掉自动写下的草稿。**413 契约不变**：`draftRevision` /
>   `BranchbaseCodeEditor.textRevision` 仍只在「恢复草稿 / 放弃草稿」两处 +1，用户输入不触发回灌
>   （输入法合成与连打不吞字）。
>   验证：`:app:testDebugUnitTest` **1618 通过 / 0 失败 / 1 skipped**（415 基线 1602 + 16 条新钉子：
>   `BackStackControllerTest` 9、`PageTransitionsTest` +1、`ImeInsetsTest` +1、`ProfileBackTargetTest` +1、
>   `FileEditorDraftTest` +3、`SettingsSpecTest` 重组 +1）；`:editor` **17 / 0**；`:joblogs` **22 / 0**
>   （交接单写的 1870 与模块实际用例数不符，本次 `--rerun-tasks` 确认 22）；`cargo test` 183（未改 Rust）；
>   `assembleDebug` **34,239,177 B** / `assemblePerfBeta` **17,444,068 B**（`aapt2 dump badging` 核对
>   **versionCode 416**）；perfBeta `class_defs` **6,166**、icons 0、`baseline.prof` **6,016 B**；
>   i18n 与 EN 门禁通过。

> ⓺ **设置文件拆分 + 冷启动解绑：`ui_settings.xml` 只留纯标量，首页 283 KB 大 JSON 迁出，`.so` / CA / 退出上报全部离开首帧路径**（2026-12-03，versionCode 417，M2 412）：
>   ① **设置不再和大 JSON 挤在一个文件**：416 真机 `shared_prefs/branchbase.xml` **283,492 B**，其中
>   `starred_repos` 一项 **282,914 B**（首页「常用仓库」的 `/user/starred?per_page=100` 原始 JSON），
>   其余 6 个键合计 **< 600 B**。现在设置 / 标量 / commit author 走 `ui_settings.xml`
>   （`core/AppPrefs.kt`）：首次取用把旧文件里的非凭据、非大对象键复制过来（已存在不覆盖；
>   复制与 `prefs_split_v1` 标记一起 `commit`）。凭据键（`accounts` / `session` / `git_proxy` /
>   `web_cookie:*`）**永不复制、永不清理**，仍由 `CredentialVault` 懒迁移。`ui_settings.xml`
>   正好接上 398 起就写在备份白名单里的那个文件名。
>   ② **首页大 JSON 改异步文件缓存**：新增 `cache/PrefsJsonCache.kt`，落
>   `filesDir/prefs_cache/<account>/<key>.<hash>.json`（首行 `v1 <时间戳>` + 原始 JSON），
>   `Dispatchers.IO` 读写、`.tmp` + rename 原子落盘、**5 分钟 TTL**、账号目录复用
>   `SessionRepository.cacheScope()`（不碰 401 的缓存库 v2）。星标 / 我的仓库 / 最近活动三份缓存
>   从 `SharedPreferences` 迁出；解析改 `Dispatchers.Default`；缓存新鲜就跳过网络，过期先直出再回源。
>   通知已读 / 归档 / 已丢弃迁独立 `notif_state.xml`（不备份、不进设置、冷启动不打开；本单按现状
>   **不迁 Room** —— 416 真机这四把键一个都不存在，上限归档 300 条、已读/丢弃各 500 个 id，
>   收益不抵 Room schema 迁移的风险）。owner 头像地址与我的 reaction 分别迁
>   `local_cache.xml` / `local_state.xml`。
>   ③ **`.so` / CA / 代理改后台单飞**：新增 `core/RustRuntime.kt`，在 `Application.onCreate` 用
>   IO 协程做一次 `gitInitSsl`（CA 落 `cacheDir/ca-v1` 版本目录）+ 从密文库重放代理，结果是一个
>   `Deferred<Boolean>`。8 个 git 网络入口（clone / pull / push / unshallow / pull 三态 / push 三态 /
>   merge / 首次 push）在调 native 前 `RustBridge.awaitReady()`；`RustBridge.init` 的
>   `System.loadLibrary` 保留作硬保险，从未启动时门闩立即放行，单测与旧入口不受影响。
>   `ExitWatch` 改为 IO 协程：先按时间戳 / 原因筛最多 3 条（**不读栈**），再只为挑中的回读 trace；
>   `DeviceProfile` 改 `logAsync`（主线程只捕获 Display，其余在 IO）并把采集结果 / 硬件档位
>   （LOW / MID / HIGH）缓存在内存。
>   ④ **首帧后的结构化协程**：`MainActivity` 里 5 条裸线程（任务清理 / 本地仓库迁移 / 账号检查 /
>   头像预热 / 字体预取，其中 4 条 `runBlocking`）收进 `StartupWork.kt`：`Choreographer.postFrameCallback`
>   之后用一个 `SupervisorJob + IO` 启动，单任务失败只记日志；最前面跑 `migrateLegacyPrefs()` 把旧文件
>   四类数据搬走，每项「写成功才删旧键」，最后**一次 commit** 清理（逐键删会让 283 KB 的旧 XML
>   反复重写）。`AvatarMemory.loadOrNull` 补 `withContext(Dispatchers.IO)`（issue #4 P0-4：KDoc 写了
>   IO，函数体没有），同步 `get()` 保留首帧直出，不改 Coil（头像本来就不走 Coil，改回 Coil 会重新
>   引入「重建闪蓝底」）。
>   验证：`:app:testDebugUnitTest` **1631 通过 / 0 失败 / 1 skipped**（416 基线 1618 + 13 条新钉子：
>   `PrefsSplitTest` 13 例）；`:editor` **17 / 0**；`:joblogs` **22 / 0**；`cargo test`
>   **183 / 0 / 1 ignored**（未改 Rust）；`assembleDebug` **34,271,945 B**（`aapt2 dump badging`
>   核对 **versionCode 417**）；`assemblePerfBeta` **17,460,448 B**、`class_defs` **6,179**、icons **0**、
>   `baseline.prof` **5,991 B**（`apk-stats` 四项断言通过）；i18n 与 EN 门禁通过。
>   真机（Android 16，417 perfBeta）：升级首启 `ui_settings.xml` **628 B**、`branchbase.xml` 只剩
>   空 map **65 B**、`starred_repos` 落 `files/prefs_cache/…` **210,821 B**；首帧 **168.1ms**，
>   二次冷启 **101.5ms**（416 同机 **305.1 / 289.8ms**）。通知 / 头像 / reaction 本机无旧数据，
>   只验空态迁移标记；行为细节见 `BACKLOG.md` 第二十六节。

> ⓻ **贡献墙的日期算术离开绘制期、骨架微光只在骨架在场时转、慢帧守望接生命周期并移出主线程**（2026-12-03，versionCode 418，M2 413）：
>   ① **贡献墙不再逐格解析日期**：`ContributionWall` 原在 Canvas 的 draw lambda 里对每格
>   `SimpleDateFormat.parse` + `copy(alpha)` —— review #4 P0-5 指出**只在 7/30/365 筛选时**发生
>  （每帧 210 视口内列～371 整面墙次）；默认 `highlightDays == null` 时首行就返回，是 **0 次**，
>   不是「默认每帧 210 次」。现在截止日期在组合期算**一次**（`cutoffDate`），判定退化成
>   `yyyy-MM-dd` 的字典序比较（`isOutsideDate`：同定宽格式下字典序 = 时间序，与原式
>   `(now - t) / DAY_MS >= days` 逐日等价，边界含截止日）；压暗色阶也从每格一次 `copy`
>   改成 5 个色阶预算一次。
>   ② **`ProvideShimmer` 只在骨架在场时起动画**：个人页动态 Tab 用它把**整页**包住，数据到齐、
>   骨架消失后 `rememberInfiniteTransition` 仍在每帧向 choreographer 要回调（review #4 P0-6；
>   「60–120FPS 空转」过强 —— 没有骨架块就没有绘制失效，剩的是动画时钟）。`ProvideShimmer`
>   增 `active` 参数，动态页传 `loading || calLoading`（三处骨架由这两个状态驱动）；不活跃时
>   只下发常量 `1f`，**一条动画都不创建**。搜索页 / 通知页 / 个人页两个仓库骨架本来就在
>   `if (loading)` / `LoadState.Loading` 分支里，分支消失整条动画一起离开组合，保持无参。
>   **微光仍不接「动效关闭」**：`MotionLevel.OFF` 的既定契约是「加载 / 进度」这类信息性动画
>   不关（关掉会让加载看起来像卡死），本单不改这条契约；空转是「没有骨架还在转」的问题，
>   不是「动效没门控」。
>   ③ **`FrameWatch` 接生命周期 + 后台线程**：原先只有 `addOnFrameMetricsAvailableListener` /
>   `registerDisplayListener`，没有注销 —— 进程级单例持有旧 Activity 的 `window` 与
>   `DisplayManager` 回调；窗口被系统重建（改显示密度 / 字体缩放等 `configChanges` 未覆盖的
>   配置）后 `installed` 挡住重挂，新窗口的帧再也不进日志（review #4 P0-7）。现在 `install`
>   发现窗口变了先 `detach()` 再重挂，`MainActivity.onDestroy` 调 `FrameWatch.detach()`
>   （摘两个监听 + `quitSafely` 专属线程）；回调从主 Looper 移到 `HandlerThread("FrameWatch")`，
>   小结计数随该线程独占，分段缓冲复用（不再每帧 `DoubleArray(9)`）；注册 / 注销仍在主线程
>   （`Window` 是 UI 线程对象）。
>   验证：`:app:testDebugUnitTest` **1643 通过 / 0 失败 / 1 skipped**（417 基线 1631 + 12 条新钉子：
>   `ContributionHighlightTest` 4、`FrameWatchLifecycleTest` 5、`ShimmerLazyStartTest` 3）；
>   `:editor` **17 / 0**；`:joblogs` **22 / 0**；`cargo test` **183 / 0 / 1 ignored**（未改 Rust）；
>   `assembleDebug` **34,271,945 B**（`aapt2 dump badging` 核对 **versionCode 418**）；
>   `assemblePerfBeta` **17,460,452 B**、`class_defs` **6,180**、icons **0**、`baseline.prof`
>   **4,898 B** / `baseline.profm` **722 B**（`apk-stats` 四项断言通过）；i18n 与 EN 门禁通过。
>   真机（Android 16，418 perfBeta）：覆盖安装后 `versionCode=418` 且登录态/缓存保留；慢帧日志按
>   **120Hz 口径（预算 8ms / 慢帧 16ms）**正常产出 8 分段明细与设备档案（含刷新率）；`ps -T` 可见独立的
>   `FrameWatch` 线程；用 `wm density 640→560→640` 触发**两次 Activity 重建**，两次之后慢帧日志
>   都继续产出（旧实现会在第一次重建后静默停摆）。贡献墙数据加载后点「近 7 天」：概览卡进入
>   高亮态（`天 · 已高亮` / 90 次 / 峰值 20）、整面墙按新截止日期压暗，末列仍是原色阶。
>   **未验**：30 天 / 一年 / 半年视图（操作途中用户切到其他应用，未继续点）；微光动画时钟
>   是否停止没有用 profiler / 帧回调计数对照（只有源码与 `ShimmerLazyStartTest`）；
>   旧窗口监听是否真的摘掉没有直接观测（重建后没有重复日志可作间接证据）。

> ⓼ **列表缓存 TTL 命中不再回源、草稿目录遍历离开组合期 / 主线程、缓存库补索引与单事务**（2026-12-03，versionCode 419，M2 414）：
>   ① **6 个仓库列表在 TTL 内零网络**：代码树 / Issue / PR / 提交 / 工作流 / 发布此前只做
>   `readStale`，随后**无条件** `RustBridge.getJson`（issue #4 P1-11；`core` 全目录
>   `etag|If-None-Match` 零命中）。本单选「按页面 TTL」而不是 ETag/304：`RustBridge.getJson`
>   没有响应头 / 状态码通道，补 `If-None-Match` 要同时改 JNI 与 Rust HTTP 层，而 414 未动 Rust。
>   417 的首页 `PrefsJsonCache` 是另一套 5 分钟文件 TTL，两者不混用。
>   实现：`SearchCacheManager.getCached` 返回 `CachedValue(data, fresh)`（一次查找同时给内容与
>   是否还在 TTL 内），`ListCache.readCached` 供 6 个列表使用；**新鲜即直出并提前返回**，
>   过期仍先直出再回源，`fresh` 不命中才写回。手动刷新 / 重试改由 `ListForceGate` 翻译成
>   **一次性** force —— 旧 `refreshTick == 0` 在第一次写操作后就永久为 force，列表再也不直出缓存。
>   发布页把 `/releases/latest` 的结果与列表同 TTL 落一份缓存，TTL 内连 latest 端点也不打。
>   ② **草稿 / 仓库目录遍历离开组合期与主线程**：`pendingDraftPaths` 原来在 `remember` 初值里
>   同步 `walkTopDown()`（组合期走 FUSE 目录），改为 `suspend` + `Dispatchers.IO`、由
>   `PageResumeEffect` 驱动；`collectStagedFiles()`（多文件 / 本地仓库提交页）也在主线程遍历
>   草稿根目录，改 `suspend + IO`，调用点在 `scope.launch` 里拿到结果再切页，不再卡住点击。
>   ③ **Room 索引与单事务**：`search_cache` 补 `expireAt` / `createdAt` 索引
>   （`deleteExpired` / `deleteOldest` 不再全表扫），缓存库 v2→v3 走显式 `Migration(2, 3)`
>   建索引、**不清库**、不动 401 的 `<accountId>:` 账号命名空间；`put()` 的 insert + count +
>   deleteOldest 合并为 DAO 的 `@Transaction insertAndTrim`（KSP 生成
>   `performInTransactionSuspending`，一次事务完成）。
>   ④ **issue #4 P2 三条**：`NotifPrMetaStore`（200 条上限 + 全部读写串行化）、`ProfileCache`
>   （32 条 LRU + 串行化）、`NotifSnapshot.previews`（200 条上限 + `putPreview` 串行化）；
>   `CardSurface` 去掉 `cardShadow` 已裁切之后的第二次 `.clip(shape)`。
>   未做（如实记）：ETag/304（需要 Rust 通道）；README 图片缓存每次命中 `dir.listFiles()`
>   全目录扫描、组合期反复 `JSONObject(sessionJson)` / `SimpleDateFormat`、部分 LazyColumn
>   缺稳定 key —— 同属 #4 P2 的其它小项，留给后续单。
>   验证：`:app:testDebugUnitTest` **1655 通过 / 0 失败 / 1 skipped**（418 基线 1643 + 12 条：
>   `CacheIoSourceTest` 8、`SearchCacheManagerTest` +2、`ProfileCacheCapTest` 1、
>   `NotifSnapshotCapTest` 1）；`:editor` **17 / 0**；`:joblogs` **22 / 0**；`cargo test`
>   **183 / 0 / 1 ignored**（未改 Rust）；`assembleDebug` **34,288,329 B**（`aapt2 dump badging`
>   核对 **versionCode 419**）；`assemblePerfBeta` **17,460,448 B**、`class_defs` **6,188**、
>   icons **0**、`baseline.prof` **6,040 B**（`apk-stats` 四项断言通过）；i18n 与 EN 门禁通过。
>   真机（Android 16，419 perfBeta）：覆盖安装 418→419 后 `dumpsys package` 为 **versionCode 419**、登录态与缓存保留（常用仓库仍显示缓存数据；当次蜂窝网络请求失败，首页「待处理」显示取不到）。冷启 App 自报「首帧已上屏（含建窗）164.7ms」—— 不是系统 TotalTime，M2 的 ≤650ms 门禁未按系统口径复量。缓存库文件头 `user_version=3`，`sqlite_master` 中可见 `CREATE INDEX index_search_cache_expireAt/createdAt`（2→3 迁移生效、库未清、401 的账号前缀仍在）。`ps -T` 仍可见独立 `FrameWatch` 线程。**未验**：6 个列表「TTL 内零网络」的真机路径 —— 开机后只到首页，操作途中用户切到 DSHA 前台，按约定没有抢前台；本轮日志 `直出（新鲜）` 计数为 0（该路径只有单测与源码钉子覆盖）。贡献墙 >500ms 冻帧 0 / P95 ≤16.6ms 同样未量（未进个人页筛选）；413 遗留的 30 天 / 一年 / 半年视图与微光时钟仍未验。

> ⓽ **消息页列表虚拟化、正则提到顶层、README WebView 接前后台、后台不再有 1Hz / 2s / 1s 周期唤醒、第 2 帧不再全树重组**（2026-12-03，versionCode 420，M2 415）：
>   ① **通知列表虚拟化 + 组合期计算收进 `derivedStateOf`**：分组布局（按仓库 / 按主题 / 两级）
>   原来把**整组**塞进一个 `item { CollapsibleGroup { for (…) } }` —— 一个 item 至少要组合一次，
>   组内所有行就跟着一起组合、离屏行也要付钱；`now` / 过滤 / 排序 / 折叠又都是组合体里的普通 val，
>   预览到达、勾选、展开任意一次重组都要把整份列表重算一遍（review #4 P1-9a/b）。
>   现在组头是独立 item（`repo:` / `thread:` / `l2repo:` / `l2thread:` 稳定 key）、每行是
>   `items(list, key = { it.id })`；可见列表的每一段（分类基准 / 五条轴过滤 / 排序 / 折叠 /
>   搜索 / 分类计数 / 关注点计数）都改成 `remember { derivedStateOf { … } }`，分组结构
>   `remember(rows, layout)` 算一次。行的出现 / 消失动画从 `AnimatedVisibility` 换成
>   `animateItem()`；多选区间 / 刷选的 key 映射跟着改成「行 key = id、组头 key = 整组」。
>   顺带修掉一个真 bug：分类计数的 `remember` key 里没有 `focus` / 标签 / 里程碑，切换关注点后
>   面板数字不刷新；现在列表与计数共用 `matchesFilters` 一个判定。393 已修的
>   「静止行不再画隐藏背景层」(P1-9c) 未动。
>   ② **正则提到顶层**：全仓 68 处 `Regex(` 逐一核过，**22 处是调用时新建**（`previewText` 的
>   15 条 markdown 折叠规则、`extractNumber`/`extractSha` 2 条、文件名校验 2 条、
>   `needsRichRenderer`、`dropGeneratedNotes`、复刻 422 的 `message` 提取各 1 条），全部提成
>   顶层 `private val`（`Regex` 不可变、线程安全；没有一条依赖动态输入）。新增
>   `RegexHoistTest`：非注释代码里的 `Regex(` 只允许声明形式，防止下次又写回函数体。
>   ③ **README WebView 接前后台**：全仓此前**没有** `webView.onPause()`。新增 `WebViewRunGate`：
>   「视图在窗口上」且「Activity ≥ STARTED」都成立才 `onResume()`，否则 `onPause()` ——
>   LazyColumn 回收与退后台两条路径都覆盖；恢复只按「与」判断，滚出视口的正文不会在回前台后
>   被叫醒。`ReadmeViewHolder.release()` 从一句 `destroy()` 补成「停加载 → 摘三个
>   `@JavascriptInterface` → 摘视图 → `destroy()` → 清引用」。400/411 的
>   `shouldInterceptRequest` 主文档放行与 CSP 契约未动。
>   ④ **后台唤醒收口（M2 门禁的直接目标）**：`HangWatch` 的 1Hz 探针在 `MainActivity.onStop`
>   之后**阻塞等待**（条件变量，不是 `sleep` 轮询 —— 轮询本身仍是周期唤醒），`onStart` 唤回，
>   进出各记一行日志（真机验收据此确认探针停了）；任务中心的 2 秒刷新、运行详情页的 1 秒耗时都
>   包进 `repeatOnLifecycle(STARTED)`，后者的 `nowMs` 从根组合下移到头部卡的 `item {}`
>   （每秒只重组那一张卡，不再整页）。
>   ⑤ **第 2 帧不再全树重组**：`LocalFloatingBarReservedHeight` 是 `onSizeChanged` 量出来的
>   真实栏高，第 2 帧从名义值变成实测值时，`staticCompositionLocalOf` 会让 Provider 下**整棵子树**
>   重组，而读者只有 3 处（贴底列表让位 / 消息页筛选条 / 决策页贴底按钮）。改成
>   `compositionLocalOf` 后，只有真正读它的组合作用域重组。
>   未做（如实记）：416 的隐藏 Tab `clearAndSetSemantics` / 指针拦截、浮层层级、凭据横幅、
>   传统底栏边距都不在本单；`LazyColumn` 其它缺稳定 key 的位置（414 留的 P2）仍然照旧。
>   验证：`:app:testDebugUnitTest` **1668 例 / 1667 通过 / 0 失败 / 1 skipped**（419 基线 1655 通过；
>   净 +12 条新钉子：`RegexHoistTest` 2、`NotificationVirtualizedListTest` 4、`BackstageWakeSourceTest` 4、
>   `ReadmeLifecycleTest` 3，`NotificationRenderOrderTest` 按新 key 契约重写仍 6 例）；本机 `:translate`
>   的 9 条中文方法名 `NoClassDefFoundError` 为**已知偶发**（本轮未复现；见交接单）；`:editor` **17 / 0**、
>   `:joblogs` **22 / 0**、`:downloader` 47 / 0、`:imageviewer` 10 / 0；`cargo test`
>   **183 / 0 / 1 ignored**（未改 Rust）；`assembleDebug` **34,914,317 B**（`aapt2 dump badging`
>   核对 **versionCode 420**）；`assemblePerfBeta` **17,460,452 B**、`class_defs` **6,195**、
>   icons **0**、`baseline.prof` **6,052 B** / `baseline.profm` 721 B（`apk-stats` 四项断言通过）；
>   i18n 与 EN 门禁通过。
>   真机（Android 16 / 120Hz，420 perfBeta，覆盖安装 419→420 后 `dumpsys package` 为 **versionCode 420**）：
>   ① **冷启按系统口径**：`am force-stop` 后启动，`ActivityTaskManager: Displayed … +250ms`（这是系统
>   TotalTime 口径，不是 App 自报的首帧；≤650ms 门禁达标；最终安装包上复测过一次）；
>   ② **M2 门禁「退桌面静置 60s 零周期唤醒」**：HOME 后 62s 采样，`/proc/<pid>/stat` 的
>   utime 122→123 jiffies（+10ms）、stime 67→67；主线程 `voluntary_ctxt_switches` 693→693、
>   `bb-main-watch` 线程 58→58（探针阻塞在条件变量上，没有每秒唤醒）；应用日志零新增
>   （只有一行「主线程守望暂停」）。回前台后日志出现「主线程守望恢复」；
>   ③ **README WebView 接前后台**：仓库页建 WebView（`WebView 首次创建 124ms`，正文 34,065 B 完整渲染，
>   无障碍树里能看到 README 正文节点）→ HOME 后日志 `正文退后台：WebView onPause（JS 计时器停止）`，
>   此后没有任何高度上报日志 → 回前台 `正文回前台：WebView onResume（JS 计时器恢复）`；
>   ④ **一次「一重试就闪退」的误报**：实为本轮验收自己 `am force-stop`（冷启测量）与 HOME 键
>   （后台测量）把正在使用的 App 切走；`dumpsys activity exit-info` 里只有
>   `reason=10 USER REQUESTED / FORCE STOP`，没有 CRASH 记录，崩溃日志与 `Fatal signal` 均为空 —— 不是回归。
>   **未验**：通知页虚拟化的真机表现（本机 perf 包的 `/notifications` 拉取失败，疑似 PAT scope；
>   分组滚动时的节点数对照无从做起）、`TabSwitcher` 宿主重组不再带隐藏 Tab（无直接观测手段）、
>   贡献墙 >500ms 冻帧 0 / P95 ≤16.6ms 与 413 的 30 天 / 一年 / 半年视图（当时外部网络不通，
>   进度数据取不到）、419 遗留的「6 列表 TTL 内零网络」（同因网络不通）。

> ⓬ **`v2.0.1` 全量签收归档、`PLAN.md` 重启、`:appLite` / `:theme-api` 解冻为「重定范围」**（2026-12-04，versionCode 423，M3 418）：
>   ① **真机签收（382–422 的能验项，Android 16 / 120Hz，本机 422 perfBeta）**：
>      - **413 的 30 天 / 半年 / 一年视图（欠了三轮）**：个人页「动态」加载出 79 / 561 / 1872；点
>        「近 30 天」后概览卡切到「30 天 · 已高亮」（561 次贡献、峰值 83 次/天），贡献墙区间收窄；
>        「半年」26 列按卡宽等比铺满、不横滑；「一年」可横向滚动（末尾 0–11dp 让滚动上限落在整列边界）；
>        「共 1872 次贡献 / 活跃 365 天 / 最深 83 次/天」与类型分布（Push 220 / Create 31 / Issues 25）同屏。
>      - **421 的传统底栏 12dp 余量**：深色下截图取样，页面底 `#0D1116`（=`#0D1117`）、栏底
>        `#161C23`（=`#161B22`）；`x=8 / 20 / 48 / 60 / 100 / 1430` 与 `y=2980 / 3000 / 3160` 全是栏色
>        —— 占位形态的栏铺满整宽、贴到屏幕底，没有悬浮形态的 8/12dp 缝（像素差只来自 webp 取样）。
>      - **417 的语言入口**：设置页整页英文（Accounts / Default behavior / Theme / Language /
>        Notifications / Immersive translation / Commit mode / Slow-frame log / Logs / About）；
>        沉浸式翻译的 `Translation style`（Card / Underline / Subtle grey）与 Git 代理页的空值与
>        坏协议提示（`Leave blank…` / `The address must start with http://…`）都是英文；`Follow system`
>        说明在英文界面下仍显示 `System language: Chinese (Simplified Han,China)`（系统实为中文）——
>        422 的 `LocaleManager.systemLocales` 修复在最终包上复验成立。
>      - **417 的深色反色**：Issue #2 详情的「开启」状态 pill 是 `Green500` 底 + `OnEmphasis` 字/图标，
>        深色下清晰可读（`Gray900` 分支的 not_planned 见未验）。
>      - **任务页 / 消息页的英文**：任务页 `Tasks / All 0 / Running 0 / Completed 0 / Failed 0 /
>        No task records yet`；消息页 `Failed to load messages`（本机 PAT 仍无通知权限，见未验）。
>      验完已把主题 / 语言 / 动效 / 玻璃导航栏恢复为用户原值（跟随系统 / 中文 / 标准 / 原生栏）。
>   ② **回写 `PLAN.md`**：状态从「暂缓（最后更新 392）」改为「已解除」；`main` 到 423、正式版仍是
>      381 的 `v2.0.0`、`v2.0.1` 已签收但**未执行发版**；§二 按优先级重排（发版 / Phase 2 /
>      `:appLite` / `:theme-api` / custom / enterprise），§五 未决问题按已有事实收敛。
>   ③ **`:appLite` / `:theme-api` 的解冻按「重定范围」处理，不新建模块**：外部计划写的是「冻结，延后至
>      `v2.0.1` 后重新评估范围 / 重新立项规格」，不是立即开工；当前 `settings.gradle.kts` 只有
>      `:app / :editor / :translate / :downloader / :imageviewer / :joblogs`，没有 `:feature-browse` /
>      `:appLite` 目录。PLAN §2.3 给出迁移顺序（先抽 `:feature-browse`，再建壳、再进注册表），
>      §2.4 给出主题第一步（令牌审计），两处都注明本单不写业务代码。
>   验证：本单只改 `PLAN.md` / `version.properties` / 本文档，无 Kotlin / Rust 源码变化；
>   `:app:testDebugUnitTest` **1692 例 / 0 失败 / 1 skipped**（与 422 基线一致）、`:editor` **17 / 0**、
>   `:joblogs` **22 / 0**、`:downloader` **47 / 0**、`:imageviewer` **10 / 0**；`cargo test`
>   **183 / 0 / 1 ignored**；`assembleDebug` **34,315,885 B**、`assemblePerfBeta` **17,471,448 B**
>   （422 同机 17,471,448，0 B 变化）、class_defs **6,201**、icons **0**、`baseline.prof` **4,986 B** /
>   `baseline.profm` 722 B（422：4,987 / 722；`baseline-prof.txt` 未改，R8 输出差 1 B）；
>   两个包 `aapt2 dump badging` 均为 **versionCode 423**（debug `…-1407-unknown-Beta`、
>   perfBeta `…-1416-unknown-Beta`）；`apk-stats` 四项断言通过；i18n 与 EN 门禁通过。
>   **未验（逐条写原因，不当作已验）**：
>   - **贡献墙 >500ms 冻帧 0 / P95 ≤16.6ms（M2 门禁唯一欠项）**：本轮动态数据已出，但没有对
>     FrameWatch 的慢帧序列做统计采样（日志页可看慢帧明细，但没有 P95 汇总口径）；未量。
>   - **通知链路**：`/notifications` 仍返回失败（本机 PAT 疑似缺 `notifications` scope），消息页只有
>     `Failed to load messages`；通知虚拟化节点数、多选条、撤销条、CI 折叠文案都进不去。
>   - **动效逐帧 / 系统「移除动画」**：无录屏 / 帧级对照；`ANIMATOR_DURATION_SCALE` 属开发者选项，
>     设备策略不允许脚本改（`settings put` 被禁）。
>   - **大字体 130%–200%**：用户已明确跳过；不通过改系统 `font_scale` 绕过。
>   - **Issue `not_planned` 的 `Gray900` 翻转底**：测试仓库 3 条 issue 全是 OPEN，未构造出
>     `state_reason=not_planned`；只验到 open pill。
>   - **文件查看器反馈条**：需要一次会触发 `feedback` 的文件动作；本轮没有为验颜色去写远端文件，
>     只保留 `EmphasisSurfaceColorTest` 的源码 / WCAG 钉子。
>   - **421 的凭据横幅 / Git 抽屉**：前者需私有仓 + 仓库凭据 + access-denied 回退，后者需本地仓库
>     Git 模式；本机都没有。
>   - **419 的 6 列表 TTL 真机路径 / `insertAndTrim` 杀进程 / `release()` 销毁**：没有独立网络计数器
>     或可观测入口；本轮只走到首页 / 个人页 / 消息页。
>   - **381 → 423 直升迁移**：本机只装了 422，只能验 422 → 423 覆盖安装（数据与登录态保留）。

> ⓫ **动效残留三处接运行时档位、大字体只给内容容器定下限、深色反色角色、语言入口与 25 条上屏文案**（2026-12-04，versionCode 422，M2 417）：
>   ① **动效（issue #3 P0-5 最后三处）**：391 把页面级 / 元素级动效收进 `MotionRuntime` 时漏了三处
>   不在切页链上的动画 —— 玻璃栏松手后的面板回位（`panelShiftAnimation.animateTo(0f, spring(1f, 300f, 0.5f))`）、
>   未读角标的缩放淡入淡出（四处 `tween(ElementMotion.BADGE_MS)`）、指针高光的按压淡入与位置跟随
>   （`InteractiveHighlight` 两个裸 `spring(0.5f, 300f, …)`）。前两处现在分别按
>   `MotionRuntime.animates` / `duration(BADGE_MS)` 二选一；高光两个规格改成
>   `get() = motionSpec(spring(…))`（getter 而不是构造期缓存：切档后下一次按下就生效）。
>   顺手把 `MoreBubble` 两处与 `Motion.morePanelEnter` KDoc 的「ζ=0.40 / 过冲约 25%」改成
>   当前事实 0.72 / 约 4%（30% 留白保留，写明是给弹簧参数留的余量）。**零 `touchSlop` 没动** ——
>   「按下即形变」是有意保留的设计取舍，不是缺陷。钉子：`ResidualMotionRuntimeTest` 3 例。
>   ② **大字体（P1-10「固定高度裁切」）**：全仓 477 处 `.height(N.dp)` 里大部分是 `Spacer`、骨架、
>   图标与发丝线 —— 跟着字体长高只会把密度一起放大。本单只改「内容容器」：`CardSegments` 与
>   `WorkflowTabSwitch` 的滑动胶囊原来和文字行各自写死 30 / 34dp，现在胶囊放进
>   `matchParentSize()` 包裹层、文字行 `heightIn(min=…)`（胶囊拿最终高度，字体放大时一起长）；
>   登录按钮 44、首页搜索框 40、消息页多选条 54、个人页统计卡 36、Issue 底部动作 34、
>   本地仓库两个按钮 34、日志搜索 / 完成 34 / 28、搜索页输入 / 完成 34 / 28 改 `heightIn(min=…)`。
>   `ProfileEditScreen.kt:252`（现 243 行）按 review 不动：那是头像字号 + 行高，不是固定高度 + maxLines。
>   钉子：`LargeTextLayoutTest` 3 例（含「头像/图标牌保持定高」的反向钉子）。真机 fontScale 未验（用户选择跳过）。
>   ③ **深色（P1-10 的 `Color.White`）**：两处页内浮层（消息页撤销条、文件查看器状态条）用
>   `Primer.Gray900` 当底、`Color.White` 当字 —— `Gray900` 是**会翻转**的强调填充：浅色 `#17181C`
>   （白字 16:1），深色 `#E6EDF3`，同一处白色文字只剩约 **1.1:1**，等于看不见。字改
>   `Primer.OnEmphasis`；浮层动作色新增成对的 `Primer.InverseAccent`（浅 `#2188FF` / 深 `#0550AE`，
>   两边都 ≥4.5）—— `accent` / `link` / `accentSoft` 任何一支都会有一边掉到 4.5 以下。
>   Issue 筛选 chip 的选中态、Issue 状态 pill（含图标）同一条。白色**当底色**的两处
>   （登录页进度格、任务页筛选 chip）改 `Primer.BackgroundPrimary` / `Gray100` —— 深色下原本是一块白斑。
>   压在品牌填充上的白（按钮 / 角标）与物理白（玻璃高光、开关滑块、头像字母）沿用既有约定，未改色板。
>   钉子：`EmphasisSurfaceColorTest` 3 例（含 `inverseAccent` 在两套板下的 WCAG 计算）。
>   ④ **语言（P1-10 多语言）**：`systemLanguage` 原来读 `context.resources.configuration.locales`，
>   那是 per-app locale 覆盖后的值 —— 应用切成英文后，「跟随系统」那行说明写成
>   `System language: English`，而系统是中文。**第一次改用 `Resources.getSystem()` 在真机上仍然返回
>   English**（per-app locale 连系统 Resources 的 Configuration 一起改），最终改用 API 33+ public 的
>   `LocaleManager.systemLocales`（`android.jar` 里确认 public），33 以下退回 `Resources`
>   （那时没有 per-app locale，两者等价）。硬编码中文按「用户可见 / 日志诊断」分类收口：
>   登录三条错误、Issue 四个状态 pill、翻译样式三条、任务默认详情三条、贡献墙月份（改
>   `DateFormatSymbols` 短名，跟随界面语言）、通知折叠汇总 / 「无标题」（改渲染层资源）、
>   Git 代理四条校验提示（纯函数改返回 `ProxyCheck` 码，界面层 `stringResource`）、翻译引擎三条预检、
>   安装提示三条 —— 共 25 条 zh + en；`LoginViewModel` / `RustTranslateEngine` 改 `context.getString`。
>   日志 / 缓存键 / 正则 / 断言消息**按 i18n 规范 §7 保持固定中文**，没有为了让扫描器归零去翻它们。
>   钉子：`UiTextResourcesTest` 6 例 + `AppLanguageTest` 1 例（`GitProxyTest` 断言从文案改成结论码）。
>   验证：`:app:testDebugUnitTest` **1692 例 / 1691 通过 / 0 失败 / 1 skipped**（421 基线 1676 / 1675 / 1；
>   净 +16）；`:editor` **17 / 0**、`:joblogs` **22 / 0**、`:downloader` **47 / 0**、`:imageviewer` **10 / 0**；
>   `cargo test` **183 / 0 / 1 ignored**（未改 Rust）；`assembleDebug` **34,315,881 B**、
>   `assemblePerfBeta` **17,471,448 B**（421 本机 17,460,332，+11,116）、`class_defs` **6,201**、
>   icons **0**、`baseline.prof` **4,987 B** / `baseline.profm` 722 B（第一次构建报 6,101 B；两包总体积
>   相同、`baseline-prof.txt` 未改，属 R8 输出/编码差；`apk-stats` 四项断言通过）；
>   两个包 `aapt2 dump badging` 均为 **versionCode 422**；i18n 与 EN 门禁通过。
>   真机（Android 16 / 120Hz，422 perfBeta，覆盖安装 421→422 后 `dumpsys package` 为 **versionCode 422**）：
>   ① **深色**：主题页切「深色」后整棵树切换，设置 / 主题 / 任务页无白底白字；任务页四个未选中筛选
>   chip 是深色 chip（`Gray100`），不再是白斑（本单 `background(Color.White)` 的直接对照）。
>   ② **语言**：语言页切 `English` 后整树立刻变英文（首页 `Search GitHub` / `Good afternoon` /
>   `To do` / `Can't load` / `Retry` / `Frequent repositories` / `Recent activity` / `Home` /
>   `Messages`，语言页 `Follow system` / `Font` / `System default` / `Import font…`），不重建、不丢导航。
>   ③ **动效档位**：主题页切「关闭」并启用悬浮玻璃导航栏，玻璃栏正常出现 / 切换 / 拖动、无崩溃。
>   **未验（写明）**：动效的「当帧到位」没有录屏 / 帧级对照（只有源码钉子 + 肉眼无可见回弹）；
>   系统「移除动画」未单独验（要改开发者选项）；大字体 fontScale 130%–200% 用户选择跳过；
>   Issue 状态 pill / 文件查看器状态条 / 消息页撤销条需要具体数据，没进入；
>   「跟随系统」说明已在最终包（13:15）复测：英文界面下显示
>   **`System language: Chinese (Simplified Han,China)`**，系统实为中文 —— 修复成立。验完已把主题 / 语言 /
>   动效 / 玻璃导航栏恢复为用户原值。

> ⓾ **隐藏 Tab 的三路隔离（语义 / 指针 / 焦点）、凭据横幅移出内容层、传统底栏去掉悬浮留白、Git 抽屉按实测让位**（2026-12-04，versionCode 421，M2 416）：
>   ① **隐藏 Tab 隔离（issue #3 P1-9，本单主项）**：`TabSwitcher` 的 `KeepAliveTab` 与
>   `SpringCoverSwitcher` 的 `CoverLayer` 原来只按透明度跳过**绘制** —— 隐藏页仍然留在**无障碍树**
>   （读屏读出别的 Tab 的按钮与标题）、**命中测试**（当前页在那一点的子树上没有触碰节点时，
>   事件落到下面的隐藏页：点到别的 Tab 的按钮、滑到别的 Tab 的列表）与**焦点遍历**里
>   （切走时输入框还持有焦点，键盘留在没有内容的页面上）。新增
>   [`ui/navigation/HiddenLayer.kt`](../../app/src/main/java/com/branchbase/ui/navigation/HiddenLayer.kt) 的
>   `Modifier.hiddenLayerIsolation(isCurrent)`，三条通道各一条：
>   `clearAndSetSemantics { }`（整棵子树的语义清掉，读屏读到「这里什么都没有」）；
>   `pointerInput` 在 **`PointerEventPass.Initial`**（根 → 叶，先于任何子节点识别器）把每个
>   `change` 标记为已消费 —— `clickable` / `detectTapGestures` 的
>   `awaitFirstDown(requireUnconsumed = true)` 会跳过、`scrollable` / `draggable` 的
>   `awaitPointerSlopOrCancellation` 看到 `isConsumed` 直接取消（**只拦按下是不够的**：
>   拖动识别器不看按下、只看位移有没有被消费）；
>   `focusProperties { canFocus = false }`（Compose 的焦点目标沿祖先链收集 `FocusProperties`，
>   直到最近的 `focusTarget` —— 这层里的每个焦点目标都拿不到新焦点，已在焦点上的也会被清掉）。
>   当前层**原样返回**、不引入任何额外节点。**没有**改成「隐藏就 uncompose」：保活的全部价值
>   就是组合 / `remember` / 滚动位置原地留着，`if (active) content()` 会把它们一起丢掉。
>   `LocalPageActive` / `LocalPageActiveState` 两条通道、`PageResumeEffect` 的「隐藏不取消在飞请求」、
>   `rememberSaveableStateHolder` 四项契约一个字没动。
>   真机（Android 16 / 120Hz，421 perfBeta，覆盖安装 420→421 后 `dumpsys package` 为 **versionCode 421**）：
>   首页 ⇄ 消息两个方向切换后 `android_get_state` 的树里都只剩当前页节点（切到消息后没有
>   「常用仓库 / 待处理 / 仓库卡片」；切回首页后没有「消息加载失败 / 筛选 / 刷新」）；
>   在消息页（错误态、页内不可滚动）上用同一段 `700,2400 → 700,900` 的上滑，隐藏的首页列表
>   **没有**滚动（切回首页首条仍是「夜深了，SunsetRNE」在 y=424），而同一手势在首页自己身上
>   正常滚动（正向对照：`USER_SCROLL`、首条上移）—— 指针通道的隔离直接量到。
>   ② **凭据横幅（P1-2）**：`RepoCredentialBanner` 与 `TabSwitcher` 原先是同一个 `Box` 的同级兄弟，
>   `fillMaxSize()` 的页后画、把先画的横幅整条盖住（用户看不到「正在用独立凭据」＝静默换身份）。
>   现在横幅是 `Column` 的直接子项（顶部栏与内容区之间），页内容从它下面开始 —— 不是浮窗、
>   不遮内容；文案与「改用账号」动作未动。
>   ③ **传统底栏边距（P1-4）**：`NavigationShell` 的**非悬浮**分支原先也套着悬浮槽位的
>   `padding(horizontal = 12dp, vertical = 8dp)`，整宽栏因此四周多一圈只有悬浮胶囊才该有的缝。
>   占位分支的槽位留白归零（栏自己铺满整宽、底色到屏幕边缘）；悬浮分支的 12dp /
>   `navPlan.verticalSlot` 一处没少。`navigationBarsPadding()` 仍只由栏自己承担一次
>   （`GlassBackdropTest` 第四条继续钉着壳子不许补）。
>   ④ **工作台避让（P1-5）**：Git 抽屉的 `bottomInset` 从写死 `if (floatingBar) 72.dp else 8.dp`
>   改成读 `LocalFloatingBarReservedHeight.current`（415 起是动态 local、栏实测高度含手势条与
>   上下留白，360dp 机上 ≈88dp）；占位形态下发 0 时退回具名的 `NonFloatingSheetGap = 8.dp`。
>   与消息页多选条 / 撤销条、决策页贴底按钮同一个数。
>   ⑤ **360dp 多选条计数区（P1-5 附带）**：`NotifSelectionBar` 左侧「已选 N / 共 M」在 360dp 上
>   只剩 **54dp**（360 − 左右各 8dp − 5 枚动作各 58dp），而同一屏的顶部多选栏已经各显示
>   「已选 N」「/ 共 M」；底部这条只留**动作**，5 枚动作拿整行（剩余宽度由 `weight` 吸收、仍靠右）。
>   资源 `label_selected_of_visible` 因此不再被引用（`isShrinkResources` 会裁掉）。
>   未做（如实记）：417 的动效残留（`GlassBar` / `NavigationBar` / `LiquidGlassDrag` 未接
>   `MotionRuntime`）、`.height` → `.heightIn(min)`、`systemLocales`、硬编码中文与 `Color.White`
>   都不在本单；页面保活策略与动效时长未动。
>   验证：`:app:testDebugUnitTest` **1676 例 / 1675 通过 / 0 失败 / 1 skipped**（420 基线 1668；
>   净 +8：`HiddenLayerIsolationTest` 4、`FloatingLayeringTest` 4）；`:editor` **17 / 0**、
>   `:joblogs` **22 / 0**、`:downloader` 47 / 0、`:imageviewer` 10 / 0；本机 `:translate` 的 9 条
>   中文方法名 `NoClassDefFoundError` 为**已知偶发**（本轮复现，app 模块全绿）；`cargo test`
>   **183 / 0 / 1 ignored**（未改 Rust）；`assembleDebug` **34,288,329 B**（增量产物；
>   `aapt2 dump badging` 核对 **versionCode 421**）；`assemblePerfBeta` **17,460,332 B**、
>   `class_defs` **6,200**、icons **0**、`baseline.prof` **6,078 B** / `baseline.profm` 718 B
>   （`apk-stats` 四项断言通过）；i18n 与 EN 门禁通过。APK 在最后一次主源码改动之后构建，
>   之后只新增测试文件（不进包）。
>   **真机未验（写明，不当作已验）**：② 凭据横幅与 ④ Git 抽屉让位需要「私有仓库 + 仓库凭据 +
>   打开代码页的 Git 模式」，本机 perf 包网络不通、也没有可用的仓库凭据，未进入这两个状态；
>   ③ 传统底栏的像素余量在**浅色**主题下栏底色与页面底色都是纯白、量不出 12dp 差（深色下
>   `#161B22` vs `#0D1117` 可量），换主题途中用户开始使用手机（前台为系统翻译工具），按约定
>   没有抢前台 —— 这三项只有源码钉子（`FloatingLayeringTest` 4 例）与结构性结论。


> ㊿ **README 主文档不再被拦成 204：空白正文修复**（2026-12-02，versionCode 411，407 真机冒烟发现）：
>   `ReadmeWebView` 用 `loadDataWithBaseURL` 把 GitHub 已渲染的 HTML 交给 WebView；但
>   `ReadmeWebViewClient.shouldInterceptRequest` 的兜底分支会对**所有**非图片子资源返回
>   `blockedResponse(204)`。Android 16 / WebView 157 实测：这条回调会以
>   `isForMainFrame=true` 收到主文档 `https://readme.branchbase.local/`，于是正文被替换成
>   空 204 —— `document.body.innerHTML` 长度 **0**、高度只剩 1dp/8px，界面表现为
>   「自述文件 README 标题下一片空白」。README 本身已成功取回并缓存（31,806B），
>   与 token、R8、网络都无关；408 同样会中，只是此前令牌失效一直没暴露。
>   修法：`shouldInterceptRequest` 开头放行 `request.isForMainFrame` 与主文档 URL
>   （`return null` 交回 WebView 解析）；子资源仍按原策略代取/拦截。
>   实测修复后正文完整渲染（螃蟹 logo、徽章、标题、正文），WebView 高度由 JS 桥正常上报。
>   钉子 `ReadmeInterceptGuardTest` 2 例（放行判断必须在 `blockedResponse(204)` 之前且 `return null`）。

> ㊾ **R8 真正开启 + 自建 baseline profile：perfBeta 再少 9.0 MiB（总 −37.9 MiB vs 393），icons 类保持 0**（2026-12-02，versionCode 409，M1 407）：
>   ① **`release` / `perfBeta` 开 `isMinifyEnabled = true` + `isShrinkResources = true`**：
>   406/408 已把 25MB 字体与 11,105 个图标类移出输入类图，R8 才有条件在本机跑完。
>   `debug` / `dev` / `trial` 保持 debug 变体、不开 R8（它们的用途是可调试；性能结论只在
>   perfBeta / release 上取）。`proguard-rules.pro` 从模板原样改成带理由的规则集：JNI native
>   名（`Java_com_branchbase_core_RustBridge_*`）、WebView `@JavascriptInterface`（README 三个桥）、
>   Room（`Class.forName("<库类名>_Impl")`）、sora-editor / TextMate / Gson 模型（按字段名反射赋值）、
>   JCodings（`Encoding` 反射加载 Transcoder）、栈行号。**没有 `-dontobfuscate`**：
>   反射问题按面精准 keep，不关整个 App 的混淆。钉子 `R8ConfigTest` 10 例。
>   ② **自建 baseline profile 落地**：计划写的 `app/src/main/baselineProf/baseline-prof.txt`
>   **不被 AGP 9.0.0 识别**；marker 实测只有 `app/src/main/baseline-prof.txt` 与
>   `app/src/main/baselineProfiles/baseline-prof.txt` 会进合并产物。采用前者，写 40 条
>   `HSPL` 类级规则（冷启入口、根导航、首页/通知/个人页、仓库/搜索/设置、缓存与 JNI 桥），
>   编译后 `assets/dexopt/baseline.prof` 5,969 B + `baseline.profm` 729 B。
>   以前 perfBeta 里的 `baseline.prof` 全部来自 `profileinstaller` 传递依赖合并，**本单起才有
>   「自建」**。钉子 `BaselineProfileTest` 5 例。
>   ③ **1GB 内存口径的实测结论**：计划给的 `-Xmx640m -XX:+UseSerialGC -XX:MaxMetaspaceSize=192m`
>   + `--no-daemon --max-workers=1` **在本机跑不通** —— 先 OOM 的是 Kotlin 编译器
>   （in-process，跑在 Gradle daemon 里），不是 R8；元空间抬到 512m 仍 OOM。本机实测下限是
>   **1,536m 堆 + 512m 元空间**（工具链默认值），完整 `assemblePerfBeta` 11m44s 零 OOM。
>   没有把 640m 写成假门禁：**两边都证伪了** —— 本机 640m 先 OOM 在 Kotlin（in-process），
>   CI 把元空间抬到 512m 后 R8 又在 2 分 44 秒时被 Gradle 的 426.6 MiB 健康阈值掐掉
>   （`Could not receive a message from the daemon`）。最终 CI 门禁改名 `r8-floor`，
>   用**实测下限 1536m 堆 + 512m 元空间**从干净缓存跑 R8 + baseline profile
>   （`--no-build-cache` 防 FROM-CACHE 假绿）。口径见 BUILD-NOTES §十一。
>   ④ **体积/类数**（`tools/build/apk-stats.py`，CI 与本地同一份）：
>   perfBeta 26,768,199 → **17,355,148 B**（−9,413,051 B ≈ −8.98 MiB）；`class_defs` 25,451 → **6,032**；
>   `androidx.compose.material.icons.*` **0**（408 已做到）；对 393 CI 产物 57,066,962 B 为
>   **−39,711,814 B ≈ −37.9 MiB**，M1 的「≥32 MB」由 408 的 −30.23 MB + 本单 R8 补齐。
>   混淆后 `Lcom/branchbase/*` 只剩 11 个（manifest 组件 / 三个 Room 库 / `RustBridge`），
>   `apk-stats` 用 `--min-app-classes 8` 防「R8 把 App 删空」。
>   ⑤ **`mapping.txt` 归档**：R8 后崩溃栈是混淆名，`package` job 把
>   `app/build/outputs/mapping/<outDir>/mapping.txt` 复制成 `dist/mapping-<渠道>.txt` 上传
>   Actions artifact（perfBeta 约 89 MB，含行号映射；不进发布页附件）。
>   ⑥ 顺带修掉的构建口径：`gradle.properties` 的 3072m 实际会被
>   `GRADLE_USER_HOME/gradle.properties` 的 1536m 覆盖（daemon 日志可证），文档里写清，
>   不再让「项目里写 3G」误以为生效。

> ㊽ **字体按需下载 + 图标裁剪：基础包少 31.7 MB（debug）/ 30.3 MB（perfBeta），icons 类 296 → 0**（2026-12-02，versionCode 408，M1 406）：
>   ① **25MB 字体移出基础包**：内置霞鹜文楷（屏幕阅读版 v1.530，26,095,590 B）此前以 `stored`
>   方式进所有渠道 —— 一份多数用户不会打开的可选字体，却要每个用户付 25MB 安装体积。
>   现改为 GitHub Release 资产按需下载（`font-lxgw-wenkai-v1.530`；URL / 字节数 / SHA-256 的
>   单一真源是 `core/fonts/BuiltinFont.kt` 的 `DOWNLOAD_URL` / `BYTES` / `SHA256`），
>   首次选择该档时由设置页**显式**触发（行尾「下载」+ 体积说明），下载中显示百分比。
>   流式写 `cacheDir` 的 `.part` 并同步算 SHA-256，**字节数与摘要都对上才 rename** 到
>   `filesDir/fonts/builtin/`；任何一步失败都删临时文件，正文回落系统字体，按
>   `NETWORK / SIZE / CHECKSUM / STORAGE` 四类稳定原因给重试。
>   `FontPick` 因此拆成「偏好」与「生效」两层：选了文楷但字节没到 → 渲染走 System、
>   **不写回**偏好（写回会把用户的选择弄丢），下载完成自动生效。
>   `-PdefaultFont=wenkai` 的语义随之从「该变体内置」改成「首启后台预取」：
>   包体与普通包**完全一致**，离线 / 失败时首启仍然按系统字体渲染、不卡启动也不闪字。
>   `androidResources.noCompress += "ttf"` 随资产一起下线；`assets/fonts/OFL.txt` 仍随包。
>   ② **图标全家桶下线**：`material-icons-extended` 为 11,105 个图标各生成一个类，
>   debug 包一个都裁不掉（R8 之外），而 app 实际只用到 119 个 `(档位, 名字)`。
>   改为本地集中表 `ui/icons/BranchbaseIcons.kt`：几何逐字取自 AndroidX 1.7.8 的**同一份源码**
>   （不是按截图重画），结构照抄 `Filled` / `Outlined` / `AutoMirrored.Filled`，
>   调用点只换接收者；`by lazy` 保留上游的进程级缓存语义。搬迁时做过一次 119 项**逐字段
>   parity 对照**（name / viewport / autoMirror / 每个 PathNode 全等），对照通过后即删。
>   `tools/icons/generate.py` 可重新生成（数据源是上游 sources jar，版本随 Compose BOM）。
>   ③ **`material-icons-core` 也清了**：`:imageviewer` 只用过 `Icons.Filled.Close`，
>   但 `implementation` 依赖会把 core 整包（296 个类）带进 dex。照主模块的做法就地搬一份
>   （`ImageViewerIcons.kt`，几何同为 AndroidX 1.7.8 的 `filled/Close.kt`），
>   依赖与版本目录条目一起删。**两个模块都不再有任何 `androidx.compose.material.icons.*` 类。**
>   钉子：新增 `BuiltinFontTest` 13 例（下载规格 / 落盘协议四失败面 / 基础包 0 字体字节 /
>   许可 / 与 BUILD-NOTES 的规格一致）与 `BranchbaseIconsInventoryTest` 6 例（119 项冻结名单 /
>   24×24 与 PathNode 数 / AutoMirrored 的 `autoMirror` 必须为真 / 依赖与源码扫描 /
>   引用的封闭性）；删掉 3 条「字体资产在 assets 里」的旧钉子（前提没了，
>   由「基础包里没有字体字节」反向钉住）。
>   实测（对照 393 beta 的同变体产物）：debug **66,987,904 → 35,252,554 B**
>   （−31,735,350 B = **31.74 MB / 30.27 MiB**）；perfBeta **57,066,962 → 26,768,199 B**
>   （−30,298,763 B = **30.30 MB / 28.89 MiB**）—— 两块靶子（25MB 字体 + 11,105 个图标类）
>   合计约 30.3 MB；M1 的「≥32 MB」还差约 1.7 MB，由下一单 VC 409 的 R8 补
>   （M1 门禁本来就含 407，那条单的验收才要求 strip 后的 release/perfBeta 达标）。
>   `androidx.compose.material.icons.*` 类数 **296 → 0**（< 100 的门禁）；APK 内
>   `assets/dexopt/baseline.prof` 仍在。
>   `cargo test` 183（本单未改 Rust）；`:app:testDebugUnitTest` **1550（1549 通过 / 0 失败 /
>   1 skipped）**（基线 1534 → +16）；i18n 与 EN 门禁通过。
>   ⚠️ 真机待验：全新安装后文楷的下载 / 校验 / 切换、断网与下载失败的回落、README 正文的
>   WebView 字体、外置字体导入仍可用；图标逐页目视（主页 / 消息 / 仓库 / 个人 / 设置 / 代码）。

> ㊼ **IME 收口的口径修正 + 真机验收记录**（2026-12-02，versionCode 407，M1 406 收尾）：
>   ① **计数修正**：㊻ 把「163 处 `navigationBarsPadding()`」写错了 —— 163 是
>   `statusBarsPadding` / `navigationBarsPadding` / `WindowInsets.*` 三类 inset 相关**行**的总数
>   （还含 import）。实际调用点是 `navigationBarsPadding()` **61 处**、`statusBarsPadding()` **49 处**。
>   根宿主的理由一个字不用改：这 61 处里任何一处在键盘可见时再补一次，键盘上方就会多一条
>   手势条高度的空白；已经按「全仓 grep 到调用点再逐个分类」复核过一遍。
>   ② **真机验收**（beta `v2.0.0-20261202-1058-ef4104e-beta`，Android 16 / targetSdk 35；
>   这台 ROM 是实体屏无障碍）：
>   - **占位栏**（个人页 →「仓库」Tab 搜索框）：键盘弹起后整页内容抬到键盘上沿、底栏当帧收起；
>     收起键盘后底栏滑回、搜索框与列表位置恢复。
>   - **悬浮玻璃栏**（设置 → 主题 →「悬浮玻璃导航栏」，验完已关回）：同一路径，
>     玻璃胶囊与录制层一起收起、无残影；收键盘后恢复。
>   - **`CardDrawer`**（消息 →「筛选」）：抽屉面板抬到键盘上沿，搜索框、筛选行、「完成」都在
>     键盘上方；收键盘后回到底部原位。
>   - **`AlertDialog` 的边界**（代码页 → 分支 chip →「切换分支」）：系统 pan 只保证**聚焦框**可见 ——
>     标题、搜索框、候选分支都在键盘上方，但「关闭」按钮落在键盘后面，需要先收键盘。
>     这正是 ㊻ 白名单里「系统自动 resize/pan、不叠 `imePadding()`」的既定行为；
>     要让按钮也同屏，得把这两个对话框改成自绘窗口（本单不做，已记在 BACKLOG）。
>   - **未覆盖**：决策页贴底按钮（没有造提交 / 冲突现场）、复刻 `ModalBottomSheet`
>     （会在用户账号下真建复刻）、翻译设置与新建分支 `AlertDialog`（同「切换分支」形态）。
>   本单只改注释与文档：`cargo test` 183（未改 Rust）；`:app:testDebugUnitTest` 1533 / 0 / 1；
>   `assembleDebug` 成功；i18n 与 EN 门禁通过。

> ㊻ **IME 全仓收口：adjustResize + 根宿主 imePadding + 键盘弹起收底栏**（2026-12-02，versionCode 406，M1）：
>   ① **问题**（issue #3 P0-3）：全仓 `imePadding` / `WindowInsets.ime` **0 处**、
>   `windowSoftInputMode` **0 处**，而 targetSdk 35 在 Android 15+ 被系统强制走 edge-to-edge ——
>   窗口不再给键盘让位，应用又没有任何一处消费 IME insets。输入框一聚焦，键盘直接盖住页面下半，
>   底部动作按钮（确认 / 保存 / 继续）与输入框本身都可能落在键盘后面。
>   核准后的准确计数：**22 个源文件 / 35 个输入框调用点**（grep 36 命中，其中 1 处是
>   `innerTextField()` 回调、不是输入框；review 里的「23 文件 / 63 处」是含 import 与回调的宽松计数）。
>   ② **`adjustResize`**：`MainActivity` 补 `android:windowSoftInputMode="adjustResize"`
>   （此前整个 manifest 没有这个属性）。没有它时 Android 15+ 上窗口不会为键盘让位。
>   ③ **根宿主一处收**（`ui/navigation/ImeInsets.kt` 的 `ImeContentHost`，在 `ProvideAdaptiveLayout`
>   之内、全部页面之外）：`imePadding()` 把整窗内容抬到键盘上沿；键盘可见时同时
>   `consumeWindowInsets(WindowInsets.navigationBars)` —— IME 高度从屏幕底算起、已含手势条那块，
>   全仓 61 处 `navigationBarsPadding()`（另有 49 处 `statusBarsPadding()`）若再补一次，键盘上方会多出一条手势条高的空白。
>   键盘收起时这条消费撤销。**不在每个输入页各写一遍**：22 个文件要各自答对「页面根是谁 /
>   有没有 nav padding 会叠加 / 底栏让位高度」三个问题，答错一处就是一页多一截空白或仍被盖住。
>   IME padding 由 `imePadding()` 在**布局期**读取（`windowInsetsPadding` 只读 snapshot state，
>   不触发组合）；唯一进组合的是可见性布尔：`rememberImeVisible()` 用 `derivedStateOf` 把依赖
>   收窄成「底边 > 0」，键盘升降动画期间只在翻转时重组一次（直接写
>   `WindowInsets.ime.getBottom() > 0` 会每帧重组整棵树）。
>   ④ **键盘弹起收底栏**：`NavigationShell` 不再直接用调用方的 `barVisible`，而是
>   `navigationBarVisible(barVisible, imeVisible)`（纯函数，四行真值表有钉子）。底栏与键盘都在底部，
>   叠着就挡住最后一行输入框与页面按钮。悬浮玻璃形态多一步：栏是覆盖层，收起它不会把内容区抬高，
>   页面贴底浮动件仍按 `LocalFloatingBarReservedHeight` 让位 —— 键盘可见时这个值下发 **0**
>   （底部已经是键盘，没有栏需要躲），决策页的确认按钮因此正好落在键盘上沿、未被顶掉。
>   ⑤ **对话框是独立窗口**，拿不到 Activity 根的 padding：`CardDrawer`（通知筛选抽屉 / 搜索选项抽屉
>   里的搜索与命名框）与 `RepoRelationSheets.ForkSheet`（M3 `ModalBottomSheet` 的复刻名称）
>   在各自窗口里补 `imePadding()`；键盘可见时同时收掉自己的 `navigationBarsPadding`。
>   两处 Material `AlertDialog`（新建分支 / 切换分支的搜索）保持原样：窗口
>   `decorFitsSystemWindows = true`，由系统 resize/pan 保证聚焦框可见，再叠 `imePadding()`
>   只会与系统位移重复 —— 归类与理由写进钉子的白名单。
>   钉子：新增 `ImeInsetsTest` **8 例** —— manifest 的 `adjustResize` 源码扫描；底栏可见性真值表；
>   `derivedStateOf` + 「全仓只有 `ImeInsets.kt` 读 `WindowInsets.ime`」扫描；根宿主
>   `imePadding()` / `consumeWindowInsets` 接线；壳子用纯函数并把悬浮让位高度归零；
>   两个自绘对话框窗口自己补 padding；**22 个输入框文件的 IME 归属扫描**（宿主页面 / 自绘对话框 /
>   系统 AlertDialog 三张名单，新增输入文件不表态就红）。
>   验证：`:app:testDebugUnitTest` **1533 通过 / 0 失败 / 1 skipped**（基线 1525 + 新增 8）；
>   `cargo test` 183（本单未改 Rust）；`assembleDebug` 成功（versionCode 406）；i18n 与 EN 门禁通过。
>   ⚠️ **真机待验**（本机只能用 CI 的 beta 包）：至少逐页冒烟 5 个输入形态 —— 登录密钥页 /
>   决策页（提交、撤销、推送）/ 仓库页搜索与分支管理 / 个人页仓库搜索与翻译设置 / 通知筛选抽屉；
>   每页确认键盘不遮输入框与底部按钮、底栏在键盘弹起时收起、收起后回来；玻璃栏与整宽栏各一次。
>   ① **「点不回概览」**（issue #3 P0-1）：`GlassBar` 把「哪一格选中」算成
>   `items.indexOfFirst { it.selected }.coerceAtLeast(0)` —— 而仓库页的 ⋮ 子页（设置 / PR / 提交）
>   不属于底栏任何一格，`indexOfFirst` 回 **-1**、被 coerce 成 0 之后，**滑块就停在第 0 格上**；
>   滑块带着 `pointerInput` 压在那一格上，点按被它吃掉 → 「进了 ⋮ 页点不回概览/第一个 Tab」
>   （真机上只有第 0 格失灵，其它格都正常，正是这个成因）。现在 `selectedBarSlot()` 保留 -1 的语义，
>   无选中时**不画滑块**，滑块位置另用 `sliderSlotOf()` 兜到 0（`DampedDragAnimation` 不能从 -1 起）。
>   ② **⋮ 菜单被组合了两份**（P0-2）：玻璃栏的**录制层**（`alpha(0f)`，为了给滑块采样）与可见层
>   用同一份 `trailing`，于是 `MoreBubbleHandle` 有两个实例、各持一份 `expanded` /
>   `MutableTransitionState`；展开时各建一个 `focusable` 的 `Popup` —— 用户点的是可见层，
>   弹出来的可能是录制层那个**看不见的窗口**：它抢焦点、吃点击，表现是「点 ⋮ 没反应」
>   「菜单开着时点不回原来的 Tab」，按下反馈也被画进了不可见层。
>   新增 `LocalIsBackdropCapture`：录制层下发 `true`，会弹 `Popup` / 需要点击的组件读到它就只画
>   **静态像素**（`MoreBubbleHandle` 只画一个 `MoreVert` 图标；`GlassBarCell` 不挂 `clickable`）。
>   ③ **玻璃栏没有未读角标**（P1-1）：`GlassBarItem` 缺 `count` 字段，于是开了玻璃栏的用户
>   永远看不到未读数（整宽栏有、玻璃栏没有）。补 `badgeCount` + 复用已有的 `CountBadge`，
>   主界面两种栏都从 `NotifSnapshot.unreadFlow` 取同一个数；`99+` 的写法抽成
>   `countBadgeLabel()` 单一真源（两处各写一份迟早一个 `99+`、一个 `100+`）。
>   ④ **仓库设置页套了第二层决策壳**（P0-7b）：`RepoSettingScreen` / `PrOnestopScreen` 住在
>   仓库页「设置」Tab 里，却各自套了一整个 `DecisionScreenShell` —— 那一页因此有**两条顶栏**，
>   壳子贴底的确认按钮又被仓库页的**悬浮玻璃栏盖住**（栏是覆盖层）。`DecisionScreenShell` 加
>   `embedded`：不画顶栏、不补状态栏/手势条内边距，按钮区按 `LocalFloatingBarReservedHeight`
>   让开悬浮栏（占位形态下是 0）。`ui/decision/` 仍然不放返回键（它们不知道自己第几层），
>   改由宿主 `RepositorySettingsContent` 加 `PageBackHandler(subPage != 0)` ——
>   此前系统返回会**直接踢掉整个仓库**。
>   钉子：新增 `GlassBarWiringTest` 10 例（槽位 -1 / 真实下标 / 滑块兜底 + 源码扫描：不许再
>   `coerce 0`、录制层下发 capture 且不挂 clickable、More 手柄在录制层分支里不许出现 `Popup(`、
>   两种栏都拿到未读数、99+ 收口、`embedded = true` 与返回键接线、角标不参与槽位判定）；
>   `GlassBackdropTest` 那条 `currentSlot` 的钉子改为钉 `sliderSlot`（语义变了，钉的东西不变：
>   `remember` 不许带 key）。
>   验证：`:app:testDebugUnitTest` **1525 通过 / 0 失败**；`assembleDebug` 成功；i18n 与 EN 门禁通过。
>   ⚠️ **真机待验**：仓库页进 ⋮ 子页后点第一个 Tab 能回概览；开玻璃栏 + 个人页 ⋮ 菜单只弹一层、
>   点栏上其它 Tab 能切；消息 Tab 在玻璃栏下也出未读角标；仓库设置页只有一条顶栏、
>   确认按钮不被底栏挡住、系统返回回入口列表。

> ㊹ **本地仓库补上 owner 维度（带迁移）+ 跨复刻合并不再误删基础仓分支 + 合并闸收尾**（2026-12-01，versionCode 404，M1）：
>   ① **目录布局**：`repos/{login}/{repo}` → `repos/{login}/{owner}/{repo}`（issue #2 P0-3「目录缺 owner」）。
>   上游与自己的 fork **同名**，平铺布局里只能存在一个：先拉的会挡住后拉的（引擎 clone 预检
>   拒非空目录，不丢数据但用户被挡在外面），而且列表 / picker 只按仓库名判「已在本地」，
>   fork 会被标成「上游已拉过」——点下去进的是上游那份。现在目录键就是 `owner/repo`
>   （键即相对账号根的路径，`File(root, key)` 在新旧两种布局下都指对目录）。
>   ② **一次性迁移**（`LocalRepos.migrateOwnerLayout`，标记 `.layout-owner` 写在**账号目录**里）：
>   owner 从仓库自己的 `.git/config` 里 `remote "origin"` 的 URL 反推（https 与 ssh 两种写法），
>   不按目录名猜 —— 猜错就是把上游的提交记到 fork 名下。三条失败处理都不动用户数据：
>   读不出 owner → 原地不动；目标已存在 → 不覆盖、两边都留着；搬运失败 → 走
>   `moveTree` 的「先复制成功再删源」。有失败就不写标记，下次 `rootFor` 再扫一遍。
>   ③ **picker 按 `owner/repo` 判**「已在本地」：`owner` 相同、仓库名相同的复刻与上游现在是
>   两条独立记录，可以各拉一份、各进各的工作台。
>   ④ **跨复刻合并不再删基础仓分支**：此前 `PrMergeScreen` 合并完就
>   `DELETE /repos/{base}/git/refs/heads/{headRef}`，不区分 head 在哪 —— 多数情况基础仓里
>   没有这条分支（404，页面报「合并成功但删分支失败」），而基础仓里**恰好有同名非默认分支时
>   是真删**，删掉的是别人的工作。现在落点由纯函数 `headBranchDeleteTarget` 判定：跨复刻
>   （`head.repo.full_name` 与基础仓不同）返回 `isFork = true`，界面把开关换成一句说明
>   （「head 分支在复刻仓 X 里，本页不删」），**一个删除请求都不发**；来源仓库未知（响应没带）
>   按同仓库处理（与「拉到本地解决」对 `headRepoFullName` 的口径一致），但非空却解析不出
>   `owner/repo` 时返回 null 而不是回落到基础仓 —— 回落正是「删错仓库」那条路。
>   ⑤ **合并闸收尾**：`runMerge` 的 `flow.running` 移进 `try/finally`（抽成 `runMergeGuarded`）。
>   旧实现在协程被取消时执行不到末尾那一行，`running` 永远是 `true`：分叉页合并按钮全灰、
>   仓库明明停在合并中却点什么都没反应，只能杀进程。
>   ⑥ **预解析的窄竞态**：`MergePreparse.start` 在 `launch` 之前就把状态写成 `Loading`，
>   而 `start` 又把 `Loading` 当「正在算」直接返回 —— 「取消早于首次派发」（宿主 scope 已销毁）
>   时正文一次都不跑，状态停在一个没人再写的 `Loading` 上：详情页永远显示骨架、连「重试」
>   都出不来。现在每次 `start` 带一个令牌，`invokeOnCompletion` 发现「收尾时看到的仍是自己
>   写的那份 Loading」就补成 `Failed`（可重试）；`clear()` 先撤令牌再取消，清掉的不会被复活。
>   钉子：`LocalReposMigrationTest` 15 例（新增 10：owner 迁移 https/ssh、只认 origin、
>   无 origin 原地不动、目标已存在不覆盖、幂等且不叠层、有失败不写标记、新旧两种键、
>   键的 trim、URL 反推）+ `PullDetailModelsTest` 新增 4 例（同仓库落点 / 大小写与未知来源 /
>   跨复刻落在复刻仓 / 拼不出落点时不删）+ `MergeFlowGuardTest` 3 例（正文期间 running、
>   第二次被忽略、取消与抛异常都复位）+ `MergePreparseTest` 新增 3 例（取消早于派发、
>   取数途中取消、clear 之后旧一次不复活）。
>   验证：`cargo test` **183 通过 / 0 失败**（本单未改 Rust）；`:app:testDebugUnitTest`
>   **1515 通过 / 0 失败**；`assembleDebug` 成功；i18n 与 EN 门禁通过。
>   ⚠️ **真机待验**（本机无真机）：升级安装后「设置 → 本地仓库」里原有的副本应自动收进
>   `{owner}/` 子目录且仍能进入 / 更新 / 推送；同一仓库的上游与 fork 各拉一份后都在列表里；
>   跨复刻 PR 合并后基础仓的同名分支必须还在。

> ㊸ **Git 引擎收口：revert 不再卡住仓库、代理终于生效、push 拒收归一**（2026-12-01，versionCode 403，M1）：
>   ① **revert 冲突 / 成功都要收状态**：`git_revert` 会写 `.git/REVERT_HEAD`，而 libgit2 的
>   `commit` **不会**替你清它（CLI 的 `git commit` 会）。旧实现成功路径也不清 → 下一次
>   commit / merge 被当成「revert 进行中」；冲突路径则连索引里的冲突标记一起留着。
>   现在：冲突时 `cleanup_state()` + hard reset 回 HEAD（revert 前已用 `DIRTY_WORKTREE`
>   预检过工作区，硬重置不会丢任何用户改动），成功时同样 `cleanup_state()`。冲突返回新稳定码
>   `REVERT_CONFLICT`（界面说「会产生冲突，已还原到操作前」，而不是一句 `push/撤销失败`）。
>   ② **代理终于生效**：旧实现把代理写进 `{dir}/branchbase-gitconfig` 的 `[http] proxy` 并设
>   `GIT_CONFIG_GLOBAL` —— 但 libgit2 只在 `GIT_PROXY_AUTO` 时查 `http.proxy`，而 git2-rs 不给
>   `ProxyOptions` 时默认 `GIT_PROXY_NONE`，`lookup_proxy` 第一行就 `return 0`（vendored
>   `transports/http.c`）。现在每次 fetch / push / clone 都显式挂 `proxy_options()`：
>   配置了就用 `url()`（`GIT_PROXY_SPECIFIED`），没配置用 `auto()`。只接受 http(s) 代理
>   （libgit2 1.7.2 没有 SOCKS 实现；`socks5://` 按「未配置」处理，避免把原本能直连的用户
>   变成连不上）。代理值**不落盘**：由 Kotlin 密文库持有，App 启动时重放一次 ——
>   顺带消除旧版把 `user:pass@` 明文写进 cacheDir 的问题。
>   ③ **不再改环境变量**：CA bundle 改用 `GIT_OPT_SET_SSL_CERT_LOCATIONS`
>   （`git2::opts::set_ssl_cert_file`，进程内一次性）。查 vendored libgit2 1.7.2 源码后确认：
>   它**完全不读 `http.sslCAInfo`**，旧写法里真正生效的只有 `SSL_CERT_FILE`；而多线程下
>   `setenv` 是 UB。全仓 Rust 已 0 处 `set_var`/`remove_var`（有源码扫描钉子）。
>   ④ **push 拒收归一**：`non-fast-forward` / `non-fastforwardable` / `not present locally`
>   三种拼法 + 结构化 `ErrorCode::NotFastForward` 都归 `NFF`；`push_update_reference` 回调里
>   服务端说非快进的同样进分叉决策页，pre-receive 钩子 / 分支保护等其它拒收保留服务端原文
>   （那才是唯一可行动的线索）。401 之前只认第一种拼法，真机上「拒推 → 分叉页」几乎走不到。
>   钉子：新增 `core/tests/git_ops_safety.rs` 6 例（**真 git 仓库**造 revert 冲突 / 成功路径、
>   本地裸仓库制造的**真非快进推送**、代理槽位与旧文件清理、socks5 不交给 libgit2、
>   两项源码扫描）+ `mod tests` 3 例（三种拼法、错误码优先、服务端拒收原文保留）。
>   验证：`cargo test` **183 通过 / 0 失败**；`:app:testDebugUnitTest` **1495 通过 / 0 失败**；
>   `assembleDebug` 成功；i18n 门禁通过。
>   ⚠️ **真机待验**（本机无 NDK/真机）：HTTPS clone/pull/push 在 CI beta 包上冒烟一次
>   （CA 走新入口 + 代理填 `http://127.0.0.1:7890` 验证流量确实经过代理）；
>   GitHub 线上「非快进推 → 分叉决策页」一次。本地裸仓库那条非快进用例已覆盖归类逻辑。

> ㊷ **多账号单一真源 + 单飞续签 + 缓存按号隔离**（2026-12-01，versionCode 402，M1 起手）：
>   ① 新增 [SessionRepository](app/src/main/java/com/branchbase/core/SessionRepository.kt)：
>   账号表是持久化真源，`StateFlow<ActiveSession?>` 是它在进程内的唯一投影。
>   `LoginViewModel` 从「各自持有一份会话快照」改成观察者；根组合在 `LoggedIn` 格子套
>   `key(accountId)`，切号按新账号重建整棵 UI 树 —— **不再 `Activity.recreate()`**。
>   ② **删号复活**（issue #2 B-2）：旧单账号键 `CredentialVault.ID_SESSION` 退役为
>   「只读迁移源 + 清理入口」：`AccountStore.remove()` 清它、`signOut()` 清它、
>   升级首启（账号表已存在时）读到就删；`LoginViewModel` 不再读它。否则删号后冷启动
>   会从旧键恢复登录态、再把账号加回去（真机现象：「删了，重启自己回来了」）。
>   ③ **续签单飞**：GitHub 的 refresh token 是一次性的，而旧实现有两条续期入口
>   （启动时一条、`AccountChecks` 401 后一条）各拿一份快照 —— 并发时同一枚 token 被
>   POST 两次，失败方后写还会把旧会话写回去。现在 `AccountRenewal.renewWith` 按
>   `accountId` 加锁 + **双重检查**：排队者拿到锁先看令牌有没有已被换新，换了就直接返回
>   （零请求、不消耗第二枚 refresh token）；不同账号各一把锁。续期也从主线程挪进
>   `Dispatchers.IO`（旧代码在 `viewModelScope` 里直接发网络）。
>   ④ **缓存按账号隔离**：`SearchCacheManager` 的读写统一加 `<accountId>:` 前缀
>   （`SessionRepository.cacheScope()`，未登录 = `guest`）—— `PageCache` / `ListCache` /
>   `PreloadStore` 的几十处 key 生成点一行不用改，也不可能漏拼。缓存库抬到版本 2 +
>   `fallbackToDestructiveMigration(dropAllTables = true)`：旧的无前缀行一次性丢弃。
>   切号 / 删号 / 登出时联动 `NotifSnapshot.clear()`（此前 0 调用）、L1 缓存与网页 Cookie。
>   ⑤ 账号「没有登录态」的两种空值分开：`current_account` 缺失 = 老数据回落第一条；
>   空串 = **显式登出**（账号还在列表里，但不再被当成登录态）。
>   钉子：`MultiAccountSessionTest` 14 例（选号 / 切号 / 删号 / 显式登出 / 缓存命名空间隔离 /
>   旧键写入的源码扫描）、`SingleFlightRefreshTest` 8 例（4 并发只发 1 个请求、快照过期零请求、
>   不同账号互不阻塞、失败不写回、PAT 不发请求）；`CredentialMigrationTest` 同步改口径。
>   验证：`:app:testDebugUnitTest` **1494 通过 / 0 失败**；`assembleDebug` 成功；i18n 门禁通过。

> ㊶ **M0 收尾：JNI panic 边界 + JSON `"null"` 单一真源**（2026-12-01，versionCode 401，M0 收口）：
>   ① `core/src/bridge/jni.rs` 的 **104 个** `extern "system"` 导出**全部**套上 `catch_unwind`
>   （此前 **0 处**）：`extern "system"` 不是 unwind ABI，panic 跨边界就是 abort ——
>   一次 `unwrap()` / 越界切片就够把整个进程变成 SIGABRT，Kotlin 侧拿不到任何错误串。
>   现在折成 `ERROR:INTERNAL_PANIC:<payload>`（按普通引擎错误处理，日志保留原文），
>   唯一返回 `jboolean` 的入口折成 `JNI_FALSE`。钉子：`core/tests/jni_panic_boundary.rs`
>   —— 源码级扫描，逐个函数检查「函数体就是一次守卫宏调用」，并检查宏里真的调了
>   `catch_unwind`（防止守卫被改成直通仍有测试绿）。
>   ② `core/src/api/web.rs`：`extract_meta` 的 400 字节窗口会切在多字节字符中间，旧实现直接
>   `&html[idx..end]` → panic（真机 SIGABRT 的另一半）。改为先退到 char 边界。
>   同时把 `post_form` 换成**不跟随重定向**的客户端（`client.rs::web_form_http`）：
>   `shared_http` 会自动跟 https 跳转，于是 `status.is_redirection()` 从引入起就是**死分支** ——
>   会话过期时 GitHub 把内部 POST 302 到 `/login`，客户端跟过去拿到 200 登录页，
>   写操作被当成成功、调用方再去解析一段 HTML。不跟跳转后 302 才第一次成为可判信号。
>   钉子：`meta_window_does_not_split_multibyte_chars`、`floor_char_boundary_is_safe`。
>   ③ 新增 `app/.../core/JsonExt.kt` 的 `optNonNullString`（`JSONObject` / `JSONArray` 各一份）：
>   `org.json` 对 **JSON `null`** 返回的是**字符串 `"null"`**（`JSONObject.NULL.toString()`），
>   `isNotBlank()` 拦不住 —— 搜索结果的 PR 因此**全标 Merged**（整列紫色徽章），
>   界面还会把字面量 `null` 当内容印出来。全仓 **53 个文件、456 处**裸 `optString` 一次性收口；
>   原先 15+ 处 `takeIf { it != "null" }` 补丁随之下线（`isNull` 判定前移到唯一入口，
>   真实内容为 `"null"` 的字符串不再被误吞）。`:translate` 是独立模块，有一份同表的镜像
>   `translate/.../JsonExt.kt`（模块内不引用 `:app` 类型）。
>   钉子：`JsonNullConventionTest` 11 例（口径表 / PR 合并判定 / **源码里 0 处裸 `optString`** 的扫描）、
>   `:translate` 的同名 `JsonNullConventionTest` 5 例。
>   ④ 验证：`cargo test` **173 通过 / 0 失败**（基线 168 + 5）；`:app:testDebugUnitTest`
>   **1472 通过 / 0 失败**（基线 1461 + 11）；`assembleDebug` 成功；i18n / EN 门禁通过。
>   注：本单做完 **M0 才完整**；`.so` 必须由 CI 重建（本机无 NDK，本地 debug 包仍是旧 JNI）。

> ㊵ **WebView 隔离 + 鉴权头 HTTPS/跨域守卫**（2026-12-01，versionCode 400，M0 安全单收口）：
>   ① README 文档挂**虚拟源** `https://readme.branchbase.local/`（不可路由）。正文里的相对
>   `src`/`href`/`srcset` 先按 README 所在目录的 raw 形态绝对化（`absolutizeHtmlUrls`），
>   再加载；CSP：`default-src 'none'`、`script-src 'nonce-…'`（每次加载换 nonce，只有拼进去的
>   四段脚本能执行）、`img-src https: data:`、`font-src https: data:`、`style-src 'unsafe-inline'`，
>   `connect-src`/`object-src`/`frame-src`/`base-uri`/`form-action` 全关。
>   ② 子资源全部由 `shouldInterceptRequest` 代取：字体走虚拟 host；图片自己拉（GitHub 逐跳判
>   鉴权、外部图片不带凭据），其余（外部脚本 / CSS / iframe / XHR）一律空响应 —— WebView 自己
>   不发子资源请求，因此不会把 GitHub Cookie 带给站外；同时关第三方 Cookie、禁混合内容与弹窗。
>   ③ 外跳守卫 `isSafeExternalUrl` **只放行 http(s)**：`intent:`（可拉起任意 Activity）、
>   `javascript:`（在正文 WebView 执行）、`file:`/`content:`（读本机文件）、`branchbase:`（自己的
>   深链）、`mailto:` 一律拦下。
>   ④ 鉴权头统一到 `core/AuthHeaders.kt` 的 `authorizationFor`：**强制 https + 受控域名**
>   （github.com 及其子域、raw.githubusercontent.com、当前账号 host 及其子域；camo 是签名地址，
>   不带凭据）。下载引擎（每跳重新问）、README 图片缓存（手动逐跳跟 302）、查看器、账号探针
>   全部走它；Rust `reqwest` 增加 HTTPS-only / 最多 5 跳的 redirect policy（跨域由 reqwest 剥
>   `Authorization`/`Cookie`，见其 `redirect.rs`）。
>   ⑤ `GithubWebSession.clear()` 保持为 401 切号的公开入口。
>   钉子：`UriSchemeGuardTest` 6 例、`AuthHeaderRedirectTest` 9 例；`:app:testDebugUnitTest`
>   **1461 通过 / 0 失败**；`cargo test` **168 通过**；`assembleDebug` 成功。
>   注：M0 的 **396–400** 到此收口，按 D2 一次性推送；`395-余`（JNI `catch_unwind` / JSON
>   `"null"`）仍是独立一单，不在这批里。

> ㊴ **日志落内部 + 全链路脱敏 + 导出只进应用缓存**（2026-12-01，versionCode 399，安全加固）：
>   ① 日志根从 `getExternalFilesDir()/logs` 迁到 `filesDir/logs`。升级后首次启动会清掉
>   旧外部目录与根下的 `branchbase.log`（旧日志可能含 token / 私有路径，不能留在外部）。
>   路径变更是为了摆脱外部 FUSE 子树（写日志的 open/write/close 在主线程上曾造成切页巨柱），
>   同时让日志落进「备份严格白名单」覆盖不到的内部目录。
>   ② 新增 `ui/log/LogRedactor.kt`：`LogManager.log` **入队前**脱敏，内存 / 文件 / 导出 /
>   剪贴板四个出口天然共用同一份清洗副本。规则按顺序：`/user` 响应体与 OAuth 刷新失败
>   响应体**整段替换**（保留状态码与错误码）→ GitHub token（`ghp_`/`gho_`/`ghu_`/`ghs_`/
>   `ghr_`/`github_pat_`）→ `Authorization` / `Bearer` / `token <x>` → JSON 凭据字段
>   （access_token / refresh_token / client_secret / password / authorization / cookie /
>   api_key / email）→ query / form 凭据与 `user_session` / `_gh_sess` → `Cookie` 头 →
>   本机绝对路径（`/data/…`、`/storage/…`）→ 标「私有」行里的 `owner/repo` → 搜索词
>   （`?q=` / `"query":` / `搜索「…」`）。普通日志（错误码、状态码、页面名、条数、耗时）
>   一个字不改；有快速判据，普通 UI 日志不付正则成本；重复脱敏幂等。
>   ③ 修 `LogManager.clear()`：旧实现只清内存，磁盘文件原样留着（清空后导出仍能看到全部）。
>   现在内存立即清，当天目录后台递归删（与写盘线程并发安全：删后下一条日志重新建目录）。
>   ④ 导出不再自动写公共 `Download/Branchbase/`（API 29+ MediaStore / ≤28 存储权限）：
>   改为只写 `cacheDir/log-export/` + `FileProvider`，由系统分享窗口决定发给谁；包内
>   `branchbase.log` 与 `report.md` 都跑一遍 `LogRedactor`，缓存只留最近两个包。
>   同时删掉存储权限申请流程与 8 条相关字符串。
>   钉子：`LogRedactorTest` 10 例（token/Authorization、JSON 字段、query/Cookie、`/user`、
>   刷新失败体、绝对路径与私有 slug、搜索词、普通日志零改动、重复脱敏幂等、入队即脱敏）；
>   `:app:testDebugUnitTest` **1446 通过 / 0 失败**；`assembleDebug` 成功。本单未改 Rust。
>   注：按 M0 纪律本单**暂不单独推送**，与 396–398/400 一起发。

> ㊳ **凭据进 AndroidKeyStore 密文库 + 备份严格白名单**（2026-12-01，versionCode 398，安全加固）：
>   ① 新增 `core/CredentialVault.kt`：AndroidKeyStore 生成 256-bit AES-GCM 密钥，
>   密文独立落 `vault_secrets.xml`，格式 `v1:<Base64(12B IV ‖ 密文 ‖ 16B Tag)>`，AAD = 槽位 id
>   （`accounts` / `session` / `repo_credentials:items` / `web_cookie:<host>` /
>   `translate.deepseek.key` / `git_proxy`）。覆盖账号表、单账号会话、仓库凭据、网页 Cookie、
>   翻译 API Key、Git 代理（值里可能带 `user:pass@`）。
>   ② 幂等迁移：密文优先；没有密文时读旧明文 → 加密 → **解密校验** → `commit()` 落盘 →
>   删明文；任一步失败保留明文（读取仍可用），不会因为迁移把用户踢下线。
>   ③ 降级：KeyStore 不可用 / `AEADBadTagException` / `KeyPermanentlyInvalidatedException`
>   （恢复后密钥不在新设备）→ 清空密文库 + 删除主密钥 + 本进程标记不可用，读返回 null
>   （回到登录页），欢迎页提示「下次启动可能需要重新登录」；**严禁冷启崩溃**。
>   ④ 备份规则改**严格白名单**：`backup_rules.xml`（API ≤ 30）与 `data_extraction_rules.xml`
>   （API 31+ 云备份 + 设备迁移）都只 `include` 未来的 `ui_settings.xml`。
>   `branchbase.xml`、`repo_credentials.xml`、`vault_secrets.xml`、WebView Cookie、本地仓库、
>   任务库、日志、导入字体都不再进云备份 / 设备迁移 —— 换机需要重新登录、重新导入字体，
>   这是安全单的**有意取舍**。
>   钉子：`CredentialMigrationTest` 12 例（信封往返 / 坏信封不崩、密文优先、迁移失败保留明文、
>   旧键与旧写入口径逐字一致、登录/账号/仓库/Cookie/代理调用点不再绕过密文库、备份白名单）；
>   `SettingsSpecTest` 新增「代理地址走密文库」一条。`:app:testDebugUnitTest` **1426 通过 / 0 失败**；
>   本单未改 Rust，`cargo test` 仍是 168；但 397 改过 JNI，本机 `assembleDebug` 仍带旧 `.so`，
>   真机验收（尤其 OAuth 登录）一律装 CI 的 beta 包。
>   注：按 M0 纪律本单**暂不单独推送**，与 396/397/399–400 一起发。

> ㊲ **OAuth 改用 Device Flow：流程事务化 + 移除内置 `client_secret` + 10s/20s 超时**
>   （2026-12-01，versionCode 397，安全加固）：
>   先核验外部前提（它决定走边缘函数还是 Device Flow）：① GitHub 官方文档 step 2 的参数表仍把
>   `client_secret` 标为 **Required**，`code_verifier` 只是 Strongly recommended；2025-07-14 的
>   PKCE 公告原文是「GitHub does not distinguish between public and confidential clients」——
>   加了 PKCE 也不改变「token 端点必须带 secret」。secret 编进 APK 等于公开，而本项目没有可
>   部署的兑换网关，所以选 **Device Flow**（官方文档明确 device flow 不需要 `client_secret`）。
>   ② 顺带核正计划里的一句：`git log --all -S` 只找到 CI 的 `${{ secrets.… }}` 引用，
>   **旧 secret 从未进过 Git 历史**；但它编进过已发布 APK，仍应在 GitHub 后台轮换。
>   ③ 实测本 OAuth App 已启用 Device Flow：`POST /login/device/code` 返回 200 +
>   `user_code` / `interval` / `expires_in`（不是 404），不需要维护者再动开关。
>
>   落地：
>   - `core/src/auth/oauth.rs` 重写为 Device Flow：`request_device_code` / `poll_device_token` /
>     `refresh_token`（都不带 secret）；轮询状态映射成稳定码 `AUTH_DEVICE_PENDING` /
>     `AUTH_DEVICE_SLOW_DOWN` / `AUTH_DEVICE_EXPIRED` / `AUTH_DEVICE_DENIED` /
>     `AUTH_DEVICE_FLOW_DISABLED`。OAuth 请求统一 10s 连接 / 20s 整体超时。
>   - 新增 `ui/auth/OAuthStateMachine.kt`：256-bit 本地 `flowId`（它不是 CSRF `state` 的替代品 ——
>     Device Flow 没有回跳）、10 分钟 TTL（取 GitHub `expires_in` 的小值）、单次原子消费、
>     取消 / 过期立即清设备码、已登录时只允许「添加账号」意图开新流程。
>   - 删除 `BuildConfig.BRANCHBASE_CLIENT_SECRET` / `GITHUB_REDIRECT_URI`、CI 的两处
>     `local.properties` 注入、`branchbase://oauth/callback` 深链与 `OAuthDeepLink`；
>     `MainActivity` 不再接收授权码。`PatInputScreen` 的 OAuth 行仍是说明行（未接线，见 BACKLOG）。
>   - 登录页改为设备码等待页：自动复制设备码、拉起 `github.com/login/device?user_code=…`、
>     可点设备码复制、返回即放弃本轮。
>   - 旧授权码流程签发的 refresh token 在升级后第一次续期会失败（GitHub 对非 device-flow
>     token 校验 secret）——结论是「重新登录」，不会静默继续用旧令牌。
>
>   钉子：`OAuthStateMachineTest` 9 例（TTL 边界、单次消费、取消后迟到结果、前缀不匹配、
>   已登录意图）；`KeyLoginTest` 新增设备流失败码分类；Rust `oauth` 单测 2 例（错误码映射、
>   pending ≠ expired）。`:app:testDebugUnitTest` **1413 通过 / 0 失败**；`cargo test` **168 通过**
>   （+2）。⚠️ 改了 Rust：`.so` 必须由 CI 重建，本地 `assembleDebug` 的 JNI 仍是旧的，
>   真机验收一律装 CI 的 beta 包。
>   注：按 M0 纪律本单**暂不单独推送**，与 396/398–400 一起发。

> ㉛ **动效可关（标准 / 减弱 / 关闭）+ 设置返回与连点不再抖**（2026-11-30，versionCode 391）：
>   两份用户反馈（体感 4 条 + 390 beta 日志包）的落地。**先说核实结果**：4 条体感全部对得上代码，
>   但日志包证明它们**不是掉帧**（见 `frame-perf-design.md` §11：156 条慢帧里连点 Tab 期间
>   最慢 68.3ms、主段是「下发」；「进入设置页」才是真重——2 帧 161.5/176.0ms）——所以这一刀
>   动的是**动效状态机与参数**，不是帧预算。
>   ① **运行时档位**：新 `ui/theme/MotionLevel.kt`（`STANDARD` / `REDUCED` / `OFF`，存短名
>   `motion_level`）+ `MotionRuntime`（进程级，`init` 在 `setContent` 之前）。三源**取最严**：
>   accessible profile 恒关、系统 `ANIMATOR_DURATION_SCALE=0` 恒关、`<1` 落减弱档；
>   `duration()` 同时按系统缩放缩短 tween。设置 → 主题多一组「动效」三档单选
>   （说明行只给增量：减弱档说它去掉了什么；关闭档只在系统已关动画时补一句「实际不播放」）。
>   接线：`CoverMotion`（两档 ζ / 刚度）、`PageTransitions`（关闭档 `None togetherWith None`、
>   fade-through 时长走 `duration`）、`NavigationShell` 底栏、`morePanelEnter/Exit`、
>   `bubbleEnter/Exit`、`rememberPressFeedback`、玻璃栏滑块与按压形变。
>   ② **整页覆盖弹簧重调**（用户：「330ms 冲过头 20 多像素再弹回来」「四五百毫秒的尾巴」）：
>   ζ 0.78→**0.88**、刚度 230→**480**（过冲 2%→**0.3%**，1264px 上 25px→4px；落定 ~550→~320ms）；
>   减弱档 ζ=0.95 / 800（~248ms、肉眼不过冲）。**`HOLD_MS` 不再是手写 400**：
>   由 `springSettleMs()` 解析求包络落进 0.5% 的时间（标准档 320ms）——「旧页 400ms 就闪没了、
>   边上还留着十几像素」正是手写常数与弹簧分家的结果。
>   ③ **连点打断 = 当帧落定**（用户：「底下导航栏点几下就一直抖、收不住」）：旧实现被取消时
>   `running` 停在上一轮，新页又从侧边滑一遍，被放弃那页还当帧「归位到 0」。
>   现在组合期 `interrupting = running != null` ⇒ 新页初始进度给 1、`underlay` 强制 `null`、
>   effect 直接 `return`（不 delay、不 animateTo）。硬切胜过「滑一半→弹回→再滑」。
>   起播门控 33ms→**16ms**（1 帧）；减弱 / 关闭档 0。
>   ④ **设置返回不再抖**：① 占位形态底栏槽位**尺寸当帧变**、栏自己的升降只走
>   `slideInVertically + fadeIn`（`graphicsLayer`，不再逐帧重排内容与栏内图标），
>   退场 `ExitTransition.None`；悬浮形态 `LocalFloatingBarReservedHeight` 不再随可见性翻 0。
>   ② `transitionKindFor(heavyFrom, heavyTo, …)` **两边都看**：进设置、出设置、从设置进二级页
>   统一 fade-through（旧判据只看目标 ⇒ 进是淡化、退突然变弹簧，「来回切风格打架」）。
>   ③ 元素级：玻璃栏按下放大 1.39→**1.10**、形变弹簧 ζ 0.6/0.7→**1.0**、刚度 250→**700**
>   （「又大又晃 600ms」）；More 面板 ζ 0.40→**0.72**（过冲 25%→4%，「上下弹好几下」）。
>   ⑤ 新增测试：`MotionLevelTest` 10（存档短名 / 三源取最严 / 接线 / 中英字符串）、
>   `CoverMotionTest` 5（解析落定 vs 数值积分、过冲上限、旧页保持 = 落定、两档相对关系）；
>   同步钉子：`SpringCoverTest`（首帧初值 / underlay / 新增「打断必须当帧落定」）、
>   `PageTransitionsTest`（`transitionKindFor` 双参 + 新增「两边都看」）。
>   `:app:testDebugUnitTest` 只跑新增/改动的 5 个类全绿（253 项；9 条 `:translate` 环境红与本改动无关）。
>   **未做**：预测性返回（`PredictiveBackHandler`）—— 侧滑返回仍不走系统预测动画，已记进 `PLAN.md` 待办。

> ㉚ **accessible profile 第三刀：`iconTap` 48dp 触控目标**（2026-11-30，versionCode 389，实验）：
>   标准档一行不加（逐像素不变）；accessible 档在 `iconTap` 的链首补
>   `minimumInteractiveComponentSize()`，视觉尺寸仍由调用点的 `size` 决定，命中区抬到 48dp。
>   **为什么必须放链首**：调用点普遍是 `Modifier.size(22.dp).iconTap { }`，min-size 若追加在
>   22dp 之后会被外层约束压回去，扩不出来。
>   `UiProfileWiringTest` 钉住这条接线；accessible 的 `:app:testDebugUnitTest` 通过。
>   **仍需真机逐页看**：顶栏 / 列表行 / 弹窗标题栏的间距会变。

> ㉙ **字体预览二级页 + `.zip` 分发包 + 格式规范**（2026-11-30，versionCode 388）：
>   ① **列表收敛**：字体行说明限一行（`descMaxLines = 1`），不再把字体自带的整段 OFL 许可
>   （`name` 表 ID 13）铺开；许可见下一层。
>   ② **预览二级页**：字体卡底部「预览与详情」→ `FontPreviewPage`：两档字号样例、详情
>   （名称/体积/来源/版本/许可/指纹）、许可全文、分发包预览图横向滚动。
>   ③ **`.zip` 分发包**：`manifest.json` + `font/<name>.ttf|otf` + 可选 `LICENSE.txt` + 可选
>   `preview/*`（≤6 张）。按内容魔数 `PK` 识别；静态检查只认白名单条目（其余**整包拒绝**，
>   尤其 `.html/.js/.svg` 这类可解释内容）、拦路径穿越、限条目数/单条/总量、`schema` 版本门、
>   `sha256` 与大小对账、图片按魔数、许可限 256 KiB。**零执行、零包内 UI 渲染**。
>   ④ **存储**：新布局 `filesDir/fonts/<id>/font.ttf` + `LICENSE.txt` + `preview/`；索引升 v2
>   （id/size/importedAt/name/version/source/licenseId/licenseUrl/licenseText），v1 与旧
>   `<id>.ttf` 均可读、删除一并清。
>   ⑤ **规范**：新增 `docs/specs/font-formats-and-packages.md`
>   《Branchbase 支持格式与分发包规范权威性声明》—— 规范性文档，实现与本文不一致即 bug。
>   ⑥ **生成器**：`tools/fonts/pack.py` 从字体生成包，写完按规范重开产物自检（不会产出
>   App 会拒绝的包）。
>   新增测试：`JsonTest` 6（严格 JSON：能读/必须拒绝/空白处理）+ `FontPackageTest` 11（有效包 /
>   schema 门 / 缺 manifest / 白名单 / 路径穿越 / 大小与哈希 / 缺字体 / 假图 / 未列出的图 /
>   语法错误）+ `FontIndexTest` 6（v2 往返 / v1 兼容）+ `FontWiringTest` 10（分发包链路）。

> ㉘ **字体导入：SAF + 结构校验 + 预览确认**（2026-11-30，versionCode 387）：
>   设置 → 语言 → 字体卡从「系统默认 / 内置文楷」扩成「系统 / 内置 / **导入项**」，
>   卡底多一行「导入字体…」。流程：系统文件选择器（`OpenDocument`，`*/*`）→ 限量拷贝到 cache
>   （边读边卡 60MB）→ `FontInspector` 纯 Kotlin 校验（sfnt 容器 / 表目录 / 必需表 / 字形数；
>   明确拒 WOFF、WOFF2、TTC）→ 预览确认浮层（字体自称的名字 / 体积 / 许可 / 中英样例 /
>   图标字体警告，判据是 `cmap` 同时覆盖 `A` 与 `a`）→ 落 `filesDir/fonts/<sha256 前 12>.ttf`
>   并写行式索引 → 同一提交内两处渲染同时生效
>   （Compose 的 `FontFamily(Font(file))` 与正文 WebView 的 `/userfonts/<id>.ttf` 拦截，
>   URL 带内容哈希，换字体天然换缓存）。
>   上限 5 个 / 单文件 60MB / 总量 120MB；重复导入按内容哈希合并；文件缺失时启动/进页自愈回
>   系统字体并清死引用。云备份排除 `fonts/`（自动备份默认 25MB 额度，一份中文字体就会撑爆），
>   设备迁移保留。
>   新增测试：`FontInspectorTest` 11（合成 sfnt：正常/缺表/截断/零字形/WOFF/TTC/非字体/无拉丁/只有大写/CFF）
>   + `FontIndexTest` 4（转义往返/坏行忽略/无残留）+ `FontPickTest` 7（旧值兼容/IMPORTED 形状/构建默认）；
>   `FontWiringTest` 扩到 9，钉住 SAF → stage/commit/remove → 两处渲染整条链。

> ㉗ **默认字体的构建期开关 + 中英声明**（2026-11-30，versionCode 386）：
>   字体本来只有运行时档位（`font_choice`），没有任何「编出来就是文楷」的包。这一刀补上构建期默认：
>   `-PdefaultFont=system|wenkai` → `BuildConfig.DEFAULT_FONT` → `FontRuntime` 初值；
>   用户在设置里选过一次之后，一律以 `font_choice` 为准，构建参数不再影响他。
>   CI 侧把 `assemble.sh` 作为唯一注入口：两个 workflow 的 `workflow_dispatch` 各加一个
>   `default_font` 选择项（system / wenkai），经 `BRANCHBASE_DEFAULT_FONT` 传给
>   `assemble.sh`，再转成 `-PdefaultFont=`（compile 与 package 两段都传 —— 只给一段会让
>   `BuildConfig` 与产物不一致）。不传仍是 system，历史产物的观感不变。
>   同时在**中英两版字体声明**里写明：应用已内置字体，为尊重用户自由选择权默认关闭，
>   需要以它作为默认字体的验证包时，自行通过工作流把 `default_font` 指定为 `wenkai` 编译即可
>   （`THIRD-PARTY-NOTICES.md` §一、`README.md` 的 Type 行、`README.zh.md` 的正文字体行）。
>   钉子：`FontChoiceTest` 6（+2：短名解析、`BuildConfig` 接线）+ `FontWiringTest` 8（+1：链路完整）。

> ㉖ **内置字体：霞鹜文楷屏幕阅读版**（2026-11-30，versionCode 385）：
>   设置 → 语言 新增**字体浮层卡**（系统默认 / 霞鹜文楷屏幕阅读版 v1.530），卡内带混排预览与
>   来源·许可行（`lxgw/LxgwWenKai-Screen` · SIL OFL 1.1）。选中文楷后**原生界面与正文 WebView 同时生效**。
>   原生侧：`BranchbaseTheme` 把 `Typography` 的 15 个角色逐个 `copy(fontFamily=…)` —— M3 会用
>   `typography.bodyLarge` 覆盖 `LocalTextStyle`，只在根组合换 `LocalTextStyle` 会被盖掉；按钮 / 菜单走
>   `ProvideTextStyle(labelLarge)` 这类角色样式，也只有逐角色换族才一起生效（全仓 0 处
>   `MaterialTheme.typography`、1150 处 `fontSize=`，都吃 `LocalTextStyle`）。
>   正文侧：字体 CSS 排在 GitHub markdown CSS **之后**（否则被 `.markdown-body` 的系统字体栈盖掉），
>   字体字节由 `shouldInterceptRequest` 从 `https://appassets.androidplatform.net/fonts/…` 直出并带
>   `Access-Control-Allow-Origin: *` —— 跨源字体是 CORS 模式，缺这条会**静默不生效**；正文页
>   `allowFileAccess=false`，所以不能用 `file://`。`code/pre/kbd/samp/tt` 仍走系统等宽栈（字形宽度参与对齐）。
>   资产：`assets/fonts/LXGWWenKaiScreen.ttf`（v1.530，26,095,590 B，sha256 `abd1336…`）+
>   `assets/fonts/OFL.txt`；`noCompress ttf` 让 `Typeface` 与 WebView mmap 同一份文件页
>   （压缩后每次都要解出 25MB 临时缓冲区）。代价：APK +24.9MB（40.6 → 约 65MB）。
>   **默认仍是系统字体**（`font_choice` 缺键 = `SYSTEM`），不改变现有产物的观感。
>   附带交互变化：设置主页的「语言」行**不再按 LocaleManager 可用性隐藏** —— 旧系统（< API 33）
>   也要能进字体卡，语言组改为页内条件渲染。
>   钉子：`FontChoiceTest` 4 + `WenkaiFontAssetTest` 3 + `WenkaiFontCssTest` 3 + `FontWiringTest` 6。

> ㉕ **accessible profile 第二刀：高对比色板 + 关动效**（2026-11-30，versionCode 384，实验）：
>   `BranchbaseTheme` 按 `UiProfileRuntime.current.tokens.highContrast` 选
>   `Light/DarkHighContrastPalette` —— 只抬 `textSecondary/textTertiary/iconSecondary/border*`
>   与 `neutralText*`，**不动**品牌/语义填充；`HighContrastPaletteTest` 用 WCAG 7:1（文字）/
>   4.5:1（边界）钉住。`CoverMotion` 在 `motionEnabled=false` 时：`spec/slideSpec` 返回 0ms tween、
>   `holdMs/gateMs` 返回 0，页面切换立即落定（不再有 2% 过冲与 33ms 门控）。
>   **触控目标仍未接**：`Modifier.size(22.dp)` 在外层，`iconTap` 内追加的 min-size 无法可靠放大，
>   必须逐处改调用点/版式（下一刀）。
>   验证：`UiProfileTest` 5 + `UiProfileWiringTest` 2 + `CoverMotionProfileTest` 2 +
>   `HighContrastPaletteTest` 3 全绿；`-PuiProfile=accessible` 的 `:app:testDebugUnitTest` 通过。

