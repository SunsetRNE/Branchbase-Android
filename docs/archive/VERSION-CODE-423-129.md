<!-- 归档自 `docs/specs/VERSION-NOTES.md` §三（2026-12-05 重梳时搬出，正文逐字未改）。
     现行规则见 `docs/specs/VERSION-NOTES.md` §一.4；本文件只作历史查阅。
     文中的旧规则表述（「有多少次提交变更多少次版本码」）以现行 §一.4 为准。 -->
# 归档 · `versionCode` 流水 423 → 129

> 424 起的流水在 [`docs/specs/VERSION-NOTES.md`](../specs/VERSION-NOTES.md) §三。
> 流水行尾的「上面 §二 X」指对应 `versionName` 条目：2.0.0 在
> [`VERSION-NOTES-2.0.0.md`](VERSION-NOTES-2.0.0.md)，1.x 在 [`VERSION-NOTES-1.x.md`](VERSION-NOTES-1.x.md)。

- **423**：`v2.0.1` 全量签收归档与 `PLAN.md` 重启：382–422 的能验项在 Android 16 / 120Hz 上逐条签收（413 的 30 / 半年 / 一年视图、421 传统底栏的深色像素、417 的英文界面与 `Follow system`、Issue open pill、任务 / 消息页英文）；`:appLite` / `:theme-api` 按「重定范围」解冻（PLAN 写迁移步骤，不新建模块）；未验项逐条写明原因（贡献墙 P95、通知链路、动效逐帧、大字体、not_planned pill、凭据横幅、Git 抽屉、419 TTL、381 直升）。无 Kotlin / Rust 源码变化（2.0.0）
  —— 上面 ⓬（M2 418，一次提交，故 +1；工单号沿用外部计划，真实 versionCode 以 `version.properties` 为准）。
- **422**：动效残留三处接 `MotionRuntime`（玻璃栏面板回位 / 未读角标 `duration` / 指针高光 `motionSpec`，并把 ζ=0.40 / 25% 的过期注释改成 0.72 / 4%）、大字体只给内容容器 `heightIn(min)`（分段控件胶囊改 `matchParentSize()` 与文字行同高，10 处按钮/输入/筛选/多选条/统计卡）、深色反色角色（`Gray900` 上的白字改 `OnEmphasis`，新增 `InverseAccent`；白色当底改主题表面角色）、语言入口改 `LocaleManager.systemLocales` 并抽出 25 条上屏中文（2.0.0）
  —— 上面 ⓫（M2 417，一次提交，故 +1）。
- **421**：隐藏 Tab 隔离（`hiddenLayerIsolation`：`clearAndSetSemantics` + `PointerEventPass.Initial` 消费 + `focusProperties { canFocus = false }`，`KeepAliveTab` 与 `CoverLayer` 共用）、凭据横幅移到内容区上一层、传统底栏不再套悬浮槽位留白、Git 抽屉按 `LocalFloatingBarReservedHeight` 让位、360dp 多选条去掉重复计数（2.0.0）
  —— 上面 ⓾（M2 416，一次提交，故 +1）。
- **420**：重组与后台唤醒：通知列表虚拟化（组头 / 每行各自一条 LazyColumn item + 稳定 key；可见列表 / 搜索 / 分类与关注点计数改 `derivedStateOf`，分组结构 `remember(rows, layout)`）、22 处调用时新建的 `Regex` 提到顶层、README WebView 接前后台（`WebViewRunGate`：在窗口上 且 ≥ STARTED 才 `onResume`）并补全 `release()`（摘三个 JS 桥 + 摘视图 + destroy）、`HangWatch` 退后台阻塞等待探针、任务中心 2 秒 / 运行详情 1 秒计时包进 `repeatOnLifecycle(STARTED)`、`LocalFloatingBarReservedHeight` 改 `compositionLocalOf` 不再第 2 帧全树重组（2.0.0）
  —— 上面 ⓽（M2 415，一次提交，故 +1）。
- **419**：缓存与 IO：6 个仓库列表在 TTL 内不再回源（`getCached` 返回新鲜度、`fresh` 提前返回；`ListForceGate` 把自增计数器翻译成一次性 force；发布 latest 与列表同 TTL 缓存）、草稿 `walkTopDown` 与多文件草稿扫描移 IO、`search_cache` 补 `expireAt`/`createdAt` 索引并走显式 2→3 迁移、写入 + LRU 淘汰合并为 `@Transaction`、`NotifPrMetaStore`/`ProfileCache`/`NotifSnapshot.previews` 补上限与串行化、`CardSurface` 去掉重复裁剪（2.0.0）
  —— 上面 ⓼（M2 414，一次提交，故 +1）。
- **418**：贡献墙日期算术一次算完（`cutoffDate` + `yyyy-MM-dd` 字典序判定，筛选 7/30/365 时不再逐格 `parse`、压暗色阶也不再逐格 `copy`）、`ProvideShimmer` 增 `active` 且动态页只在骨架在场时创建动画、`FrameWatch` 接生命周期（`install` 换窗口先 `detach`、`onDestroy` 注销）并把每帧回调移到 `HandlerThread("FrameWatch")`（分段缓冲复用）（2.0.0）
  —— 上面 ⓻（M2 413，一次提交，故 +1）。
- **417**：设置文件拆分 + 冷启动解绑：`ui_settings.xml` 只留纯标量、首页 283 KB 大 JSON 迁 `PrefsJsonCache`（5 分钟 TTL + 账号隔离）、通知状态迁 `notif_state.xml`、`.so` / CA / 代理改 `RustRuntime` 后台单飞并给 git 网络入口加 `awaitReady` 门闩、`ExitWatch` 异步且先筛后读栈、`DeviceProfile` 异步并缓存硬件档位、5 条裸线程收进首帧后 `StartupWork`、`AvatarMemory.loadOrNull` 补 IO（2.0.0）
  —— 上面 ⓺（M2 412，一次提交，故 +1）。
- **416**：路由返回栈 / 重建恢复 / 草稿防丢：`configChanges` 补 `orientation|screenSize|uiMode`（转屏不再重建 Activity）、新增 `BackStackController`（仓库 A→B 返回回 A、提交模式→Git 代理返回回提交模式）、`PageSwitcher` 接 `SaveableStateHolder` 且仓库路由状态改 `rememberSaveable`、文件草稿输入后 500ms 防抖落 IO（2.0.0）
  —— 上面 ⓹（M2 411，一次提交，故 +1）。
- **415**：日志第一行剥 UTF-8 BOM：GitHub 日志文件以 `\uFEFF` 开头，BOM 挡在时间戳前导致第一行原样显示时间戳；解析前逐行 `removePrefix("\uFEFF")`（2.0.0）
  —— 上面 ⓸（414 真机验收发现，一次提交，故 +1）。
- **414**：Actions / 日志 / 下载器 / 翻译 / 多媒体：重跑改运行级端点（failure → `rerun-failed-jobs`，其余 → `rerun`）、run 详情回前台静默刷新、日志折叠按值判定 + ANSI 剥离 + 跳到最新 / 浏览器打开 / 失败态、产物安装补 `<cache-path>` 且解压下 IO、下载器 `.part` 按任务隔离 + FGS 保护、MyMemory 只对外部模型要求模型名、`SvgDecoder`、看图缩放锚点与下拉回弹、死按钮收口（2.0.0）
  —— 上面 ⓷（M2 410，一次提交，故 +1）。
- **413**：编辑器 / 通知：文件编辑按分支读写（`?ref=` / 提交回写 `sha`，二次编辑不再 409）、28 处 `feedback` 接通界面、`.base`/`.remote` 旁挂文件不进提交清单、Sora `release()` 与输入法吞字、0 未读不再误清全站、左滑丢弃撤销恢复 items/snapshot/参与（2.0.0）
  —— 上面 ⓶（M2 409，一次提交，故 +1）。
- **412**：搜索 / 分页 / PR 详情 / Diff key：代码搜索 `owner/owner/repo` 404、翻页失败清空结果、12+ 列表补分页（服务端原始条数判到底）、仓库 PR 已合并不再标红、PR 详情补文件 diff / 评论 / 评审、`LocalDiffScreen` 多 hunk 重复 key 崩（2.0.0）
  —— 上面 ⓵（M2 408，一次提交，故 +1）。
- **411**：README 主文档被 `shouldInterceptRequest` 拦成 204 → 正文空白；放行主文档（`isForMainFrame` / `documentUrl`）+ CI R8 门禁改用实测下限 1536m（2.0.0）
  —— 上面 ㊿（407 真机冒烟发现）；CI 门禁从证伪的 640m 改为 `r8-floor`。
- **410**：CI 的 `r8-1gb` 门禁修正：`-XX:MaxMetaspaceSize` 192m → 512m（192m 下 R8 29 秒 OOM Metaspace）；只有 workflow 变化，APK 代码同 409（2.0.0）
  —— 工单 407 的 CI 收尾，一次提交，故 +1。
- **409**：R8 开启（`release` / `perfBeta` 的 minify + shrinkResources + 带理由的 keep 规则）+ 自建 baseline profile（`app/src/main/baseline-prof.txt`，40 条 `HSPL` 规则）+ `mapping.txt` CI 归档 + `apk-stats.py` 固定口径（2.0.0）
  —— 上面 ㊾（工单 407，一次提交，故 +1）。
- **408**：字体按需下载（25MB 移出基础包，GitHub Release 资产 + SHA-256 + 四类失败回落）+ 图标裁剪（119 个本地 ImageVector 替掉 `material-icons-extended`，`icons` 类 296 → 0）（2.0.0）
  —— 上面 ㊽（issue #4 P0-1 的 (b)(d)，一次提交，故 +1）。


- **407**：IME 收口的口径修正（163 行 → `navigationBarsPadding()` 61 处 / `statusBarsPadding()` 49 处）+ 真机验收记录（2.0.0）
  —— 上面 ㊼（406 收尾文档，一次提交，故 +1）。


- **406**：IME 全仓收口：`adjustResize` + 根宿主统一 `imePadding()` / 键盘可见时消费 navigationBars + 键盘弹起收底栏（22 个输入框文件按窗口归属分类）（2.0.0）
  —— 上面 ㊻（issue #3 P0-3，一次提交，故 +1）。


- **405**：玻璃底栏收口（选中槽位保留 -1、录制层 `LocalIsBackdropCapture` 不接交互/不建 Popup、未读角标）+ 仓库设置页去嵌套决策壳（2.0.0）
  —— 上面 ㊺（issue #3 P0-1 / P0-2 / P1-1 / P0-7b，一次提交，故 +1）。


- **404**：本地仓库目录补 owner 维度（`repos/{login}/{owner}/{repo}`，带一次性迁移）+ picker 按全名判「已在本地」+ 跨复刻合并不再删基础仓分支 + 合并闸 `try/finally` 与预解析窄竞态（2.0.0）
  —— 上面 ㊹（issue #2 P0-3 的 LocalRepos / 跨 Fork / MergeFlow / MergePreparse，一次提交，故 +1）。


- **403**：Git 引擎收口：revert 状态清理（新码 `REVERT_CONFLICT`）+ 代理走 ProxyOptions + 彻底移除 set_var + push 拒收归一（2.0.0）
  —— 上面 ㊸（issue #2 P0-3 的 revert / proxy / set_var 与拒推，一次提交，故 +1）。


- **402**：多账号单一真源（SessionRepository）+ 单飞续签 + 缓存按号隔离（2.0.0）
  —— 上面 ㊷（issue #2 B-2 与 P1-1 并发续签，一次提交，故 +1）。


- **401**：M0 收尾：JNI 104 个导出补 panic 边界 + JSON `"null"` 收口到 `optNonNullString`（2.0.0）
  —— 上面 ㊶（issue #2 P0-4 的 UTF-8/JNI 与 P1-13 的 `optString "null"`，一次提交，故 +1）。


- **400**：WebView 虚拟源 + CSP + 子资源代取；外跳只放行 http(s)；鉴权头强制 HTTPS/受控域名与跨域剥离（2.0.0）
  —— 上面 ㊵（M0 安全单收口，内部一次提交，故 +1）。


- **399**：日志落内部 + 全链路脱敏 + 导出只进应用缓存（2.0.0）
  —— 上面 ㊴（安全加固，内部一次提交，故 +1）。


- **398**：凭据进 AndroidKeyStore 密文库 + 备份严格白名单（2.0.0）
  —— 上面 ㊳（安全加固，内部一次提交，故 +1）。


- **397**：OAuth 改用 Device Flow：移除内置 secret + 流程事务 + 超时（2.0.0）
  —— 上面 ㊲（安全加固，内部一次提交，故 +1）。


- **396**：自建证书链校验：签名结果与有效期改为严判（2.0.0）
  —— 上面 ㊱（安全加固，内部一次提交，故 +1）。


- **395**：本地 git 三处「静默丢数据 / 假成功」收口（2.0.0）
  —— 上面 ㉟（issue #2 P0-3，一次提交，故 +1）。


- **394**：桥接层错误归一化收口：删掉按「空串」判失败的私有副本（2.0.0）
  —— 上面 ㉞（issue #2 P0-1，一次提交，故 +1）。


- **393**：消息卡滑动底色收束到卡面（2.0.0）—— 上面 ㉝（一次提交，故 +1）。


- **392**：预测性返回：层级页侧滑跟手（2.0.0）—— 上面 ㉜（一次提交，故 +1）。


- **391**：动效可关（标准/减弱/关闭）+ 设置返回与连点不再抖（2.0.0）—— 上面 ㉛（一次提交，故 +1）。


- **390**：后续计划整合为根 `PLAN.md`（2.0.0）—— 上面 ㉛（文档提交，故 +1）。


- **389**：accessible profile 第三刀：`iconTap` 48dp 触控目标（2.0.0）
  —— 上面 ㉚（实验切片，未发版，故 +1）。


- **388**：字体预览二级页 + `.zip` 分发包 + 格式规范（2.0.0）—— 上面 ㉙（一次提交，故 +1）。


- **387**：字体导入：SAF + 结构校验 + 预览确认（2.0.0）—— 上面 ㉘（一次提交，故 +1）。


- **386**：默认字体的构建期开关 + 中英声明（2.0.0）—— 上面 ㉗（一次提交，故 +1）。


- **385**：内置字体：霞鹜文楷屏幕阅读版 + 语言页字体卡（2.0.0）—— 上面 ㉖（一次提交，故 +1）。


- **384**：accessible profile 第二刀：高对比色板 + 关动效（2.0.0）
  —— 上面 ㉕（实验切片，未发版，故 +1）。


- **383**：accessible UI profile 第一刀：构建期字体缩放 + UiProfile 令牌（2.0.0）
  —— 上面 ㉔（实验切片，未发版，故 +1）。


- **382**：矩阵 job 显示名缩短 + timing 报表兜底（2.0.0）—— 上面 ㉓（发布后修显示，故 +1）。


- **381**：发版工程与规则：双语发布页 / EN 门禁 / 作者与类型 / UTC+8 / 节点耗时 / 变体注册表
  （2.0.0）—— 上面 ㉒（一次提交，故 +1）。


- **380**：帧口径跟随刷新率 + 设备显示配置进日志与导出包（2.0.0）
  —— 上面 ㉑（120Hz 真机误判驱动，故 +1）。


- **379**：页面重新可见改 `PageResumeEffect`（不再下发组合期 tick）（2.0.0）
  —— 上面 ⑳（探针读数的最后一笔，故 +1）。


- **378**：动态页首屏：整页改 LazyColumn（只组合可见分区）+ 解析/折叠/日历解析下移后台 + 贡献墙只画可见列
  （2.0.0）—— 上面 ⑲（日志驱动的第三刀，故 +1）。


- **377**：事件流连列表缓存 + 起播门控 33ms + 可见性改 State 下发（三件同批，探针读数驱动）
  （2.0.0）—— 上面 ⑱（故 +1）。


- **376**：事件流 TTL 改进程级记忆（`ActivityMemory`）+ 临时重组探针（`ComposeProbe`）
  （2.0.0）—— 上面 ⑰（修 375 的寿命错误，故 +1）。


- **375**：动态页事件流加进程内 TTL（切 Tab 不再每次重拉）+ 贡献日历日志不再谎称回源
  （2.0.0）—— 上面 ⑯（日志驱动的第二刀，故 +1）。


- **374**：覆盖过渡去掉「全层重组」+ 真机日志解析入库（`review/log-2026-11-29-perf.md`）
  （2.0.0）—— 上面 ⑮（日志驱动的一次修正，故 +1）。


> **371–373、375–377 各是同一轮真机迭代的三档**（各自合并为**一个提交**）：每个号都对应一个装到
> 真机上验过的包，所以编号照旧保留、不往回合并；下面各行里的「一次提交，故 +1」按**迭代次数**记，
> 与提交次数不必一一对应。

- **373**：个人主页三枚 Tab 跟进弹簧覆盖；`SpringCoverSwitcher` 支持多枚 Tab（精确 underlay）
  （2.0.0）—— 上面 ⑭（一次提交，故 +1）。

- **372**：「默认行为管理」补二级页层级登记 + `SettingsSpecTest` 改成从路由反推
  （2.0.0）—— 上面 ⑬（一次提交，故 +1）。

- **371**：层级页（`PageSwitcher`）跟进弹簧覆盖，与顶层 Tab 共用 `CoverMotion`
  （2.0.0）—— 上面 ⑫（一次提交，故 +1）。

- **370**：首页 ⇄ 消息改「弹簧覆盖」过渡 + 抽出公共组件 `SpringCoverSwitcher`
  （2.0.0）—— 上面 ⑪（一次提交，故 +1）。

- **369**：个人页「动态」重绘（范围卡 / 类型筛选 / 半年贡献墙 / 事件与汇总徽标 / 筛选抽屉）
  （2.0.0）—— 上面 ⑩（一次提交，故 +1）。

- **365–368**：同一轮「动态」真机迭代的中间安装包（概览卡、汇总徽标、事件徽标、星期刻度等
  逐项回改），最终合并进 369，不单独成提交。

- **364**：日志页紧凑浮层化 + 正文解析 + 关键数据彩色标签；退出上报区分 WebView 渲染进程（2.0.0）
  —— 上面 ⑨（一次提交，故 +1）。

- **363**：关于页紧凑浮层列表（三颜色语义图标）+ Git 配置包版本变量化（2.0.0）—— 上面 ⑧
  （一次提交，故 +1）。

- **362**：账号管理页「单行浮层卡 + 三语义底色 + 动作抽屉」（2.0.0）—— 上面 ⑦；
  相对时间资源化（i18n 100%）（一次提交，故 +1）。

- **361**：Git 工作台贴底抽屉 + 提交模式浮层卡（2.0.0）—— 上面 ①～④（一次提交，故 +1）。

- **360**：消息页「专精查看」闭环（1.4.100）—— PR 评审状态轴（`stageOf` 七态 + 富化接线）、
  「待我审批」关注点与行内徽标、未解决讨论按需扫描、标签 / 里程碑筛选、「等我审批优先」排序；
  修「已读后残留 ✓ 已读色块」；i18n 门禁回 100%（一次提交，故 +1）。

- **359**：消息页风格统一（1.4.99）—— 悬浮球 + 锚定弹窗换成三语义动作条 + `CardDrawer` 抽屉
  （`CardSegments` 分段 + 搜索卡 + 方块标签 + 高密度浮层行）；消息行为浮层卡、分组头变卡、
  `×N` 移出图标；左滑丢弃全分类可用；新增「关注点」六组（`NotifFocus`）与「保存视图」；
  筛选与视图按 `host|login` 分桶持久化（`NotifFilterStore`）；修分组视图缺 key 导致的红条残留、
  已读卡 0 未读时的静默禁用、折叠行本地已读/丢弃未展开（一次提交，故 +1）。

- **358**：本地仓库改版（1.4.98）—— 浮层卡列表、操作弹窗、曲线 Git 基础（首次自动弹）、
  整高选择抽屉（访问身份分组 + 复刻过滤 + 服务端推送排序）、推送预览页、撤销涉及文件、
  owner 头像缓存；「回退 Git 化」下线（页 + 工作台出口 + 两宿主路由）；
  新增 `RepoAccessKindTest`、`OwnerAvatarCache`（一次提交，故 +1）。

- **357**：分支管理 / 分支对比浮层卡 + 三语义图标（1.4.97）—— 分支行 38dp、对比选择器 48dp、
  摘要 58dp + 三语义统计、提交与文件差异上卡、diff 紧凑档；选择器字段常驻 ACCENT、
  「切换」按钮、共用 `CardDrawer` + `CardSegments` 分支选择、0 文件提示加「提交模式 / 本地仓库」入口；
  新增 `TintTag`（一次提交，故 +1）。

- **356**：修「自述文件滚到底再往上滚白屏」（1.4.96）—— 复用 WebView 重新挂回窗口时
  `post { invalidate() }` + 120ms 补一次（Chromium HWUI 在 detach 时塞入的白色 DisplayList
  不会被重放之外的东西清掉）；新增 `ReadmeReattachTest` 源码级钉子（一次提交，故 +1）。

- **355**：仓库概览页「三语义图标 + 浮层卡」（1.4.95）—— 身份卡（头像 26dp + 名称 20sp + 描述）、
  三张 36dp 动作卡（`WARNING` / `DONE` / `SUCCESS`，状态靠图标与文案）、三张 `SectionCard`
  （许可证 / 贡献者 / 语言，中性图标牌）；README 保持文档面、只加区块标题；贡献者卡封顶 8 位 +
  新的全屏列表页（行卡）；`FloatingCardButton` 补 `onLongClick`；`RepoInfo` 多解 `owner.avatar_url`
  （一次提交，故 +1）。

- **354**：搜索列表三处决策（1.4.94）—— 计数行 → 3dp 语义色细条（类型语义色 12%，
  读屏文案不变）；仓库 / 用户 / issue 行卡换 `cardSurface()`
  浮层（仓库 / 用户放头像、其余类型走语义图标牌，行高约 90 → 55dp），PR / 提交 / 主题复用；
  代码结果卡重做成浮层卡（两头行 + 贴底代码块，去掉假折叠箭头，胶囊改中性填充）；
  新增 `SearchTypeRoleTest` 钉住类型 → 语义色映射（一次提交，故 +1）。

- **353**：搜索页四维选项抽屉（1.4.93）—— 抽出 `FloatingCard` / `CardDrawer` / `CardSegments`
  三份共享件（个人页抽屉与搜索页抽屉同源）；选项按账号落盘记忆（`SearchOptionStore`），
  搜索框浮层卡化并在关键词下回显条件徽标（目标蓝 / 倾向紫 / 语言绿 / 高级橙）；
  `versionCode` 一次提交 +1。

- **352**：筛选抽屉换自绘面板（1.4.92）—— M3 `ModalBottomSheet` → `Dialog` 全屏容器 +
  遮罩 + `AnimatedVisibility`（`slideIn/OutVertically`，`SHEET_MS = 240`）；
  退场 `isIdle` 后才摘对话框（一次提交，故 +1）。

- **351**：抽屉收起动画修复（1.4.91）—— `onDismissRequest` 不再当帧摘除 sheet；
  统一 `close()`：`hide()` → `snapshotFlow { currentValue }.first { it == Hidden }` → 摘除。
  根因是 Material3 1.4 的 Dialog 实现在 target 变 Hidden 时就回调（一次提交，故 +1）。

- **350**：仓库页头部改浮层（1.4.90）—— `Column { 头部; 列表 }` → `Box { 列表铺满; 头部最后画 }`，
  列表 `contentPadding.top = 44dp`，修掉滚动时第一张卡被视口硬切出的「硬白底」；
  骨架与空态让开同一高度（一次提交，故 +1）。

- **349**：仓库页两处真机反馈（1.4.89）—— 选语言后走 `sheetState.hide()` 播收起动画再摘除；
  头部两枚小卡 3dp → `CardElevation`（4dp）、头部↔列表 8 → 6dp，修掉接缝处悬空的灰带与
  2dp 光晕台阶（一次提交，故 +1）。

- **348**：仓库页搜索框浮层卡化 + 语言筛选收进抽屉（1.4.88）—— 32dp 搜索卡接
  `BasicTextField`（本地过滤纯函数 + 10 例钉子）、筛选入口卡、抽屉内弹力滑动的浮层卡分段
  （`全部 / 应用 / 脚本 / 底层`）与浮层语言行；中文两串改文案（去 emoji）+ 新增 9 串
  （一次提交，故 +1）。

- **347**：编辑资料页第三轮（1.4.87）—— 头像块与底部说明各收一张浮层卡（五卡统一）；
  标签 10sp/12sp 行高、卡内边距 12/6dp、单行框 34dp、简介 50dp、行距 6dp；
  整页 640 → 599dp（本轮第 3 版，随真机交付 +1）。

- **346**：编辑资料页真机二轮收敛（1.4.86）—— 整页 739 → 640dp（一屏）；输入框描边
  `BorderControl` → `Border`（聚焦才蓝）；保存浮层 57×28 → 42×24dp、阴影 3→2dp；
  卡片图标统一 `Outlined`（本轮第 2 版，随真机交付 +1）。

- **345**：编辑资料页卡片化（1.4.85）—— 三张浮层卡（基本资料 / 工作与位置 / 链接）+
  36dp 自绘字段框；页脚取消/保存下线，返回统一走未保存确认；头顶保存改白字蓝底浮层小卡；
  `changedProfileFields` 纯函数 + `ProfileEditChangesTest` 5 例（本轮第 1 版，随真机交付 +1）。

- **344**：个人页概览改浮层卡（1.4.84）—— 编辑资料挪右上角小卡 + 关注者 / 正在关注 / 仓库
  拆三张可点统计卡（36dp 单行、基线对齐），新增 `UserPeopleScreen` 两页与失败文案；
  按压反馈复用 `rememberPressFeedback`（一次提交，故 +1）。


- **343**：Actions 分段加弹性滑动、状态提到页面级（1.4.83）—— 选中块弹簧位移 +
  文字色过渡；`workflowHistorySegment` 从 Tab 提到仓库页，返回不再掉回默认段（一次提交，故 +1）。


- **342**：Actions 页「历史 / 工作流」浮层卡分段（1.4.82）—— 新增仓库级全部运行列表
  （`/actions/runs`）、`cardSurface()` 分段卡、初始段读设置项（一次提交，故 +1）。


- **341**：设置页新增「默认行为管理」（1.4.81）—— 独立卡片入口 + `DefaultBehaviorScreen`
  （工作流页默认打开运行历史，默认开）+ 落盘键 + 中英文案（一次提交，故 +1）。


- **340**：修 CI —— 设置规范钉子从旧写法（Gray100 / 黑 40%）改钉 `cardSurface()` 与
  `Primer.Border`（一次提交，故 +1）。


- **339**：代码列表路径行套卡片（1.4.79）—— `BreadcrumbBar` 裸文字 → `cardSurface()` 包裹，
  与列表行同高同左缘（一次提交，故 +1）。


- **338**：代码列表对齐补完（1.4.78）—— 面包屑左缘对到卡片内容 28dp；`ParentFolderRow` 裸行 →
  `cardSurface()` + 22dp `NEUTRAL` 牌（一次提交，故 +1）。


- **337**：代码列表面包屑对齐 + Actions 工作流行卡片化（1.4.77）—— 面包屑左缘 12→16dp、
  上下留白 12→2/4dp；`WorkflowRow` 裸文本 → `cardSurface()` + 22dp 牌（一次提交，故 +1）。


- **336**：代码浏览行换卡片面 + 类型图标牌、再紧一档（1.4.76）—— 16dp 裸图标 → 22dp 牌、
  行内竖向 9 → 5dp、卡片外距 2dp（一次提交，故 +1）。


- **335**：提交列表换卡片面 + `Commit` 图标牌（1.4.75）—— 24dp 字母圆 → 22dp 牌、裸行 →
  `cardSurface()`（一次提交，故 +1）。


- **334**：拉取请求列表换卡片面 + 状态图标牌（1.4.74）—— 裸文本行 → `cardSurface()` + 22dp 牌
  （open/merged/closed 三档）（一次提交，故 +1）。


- **333**：项目列表按原型落地（1.4.73）—— `ProjectCard` 裸文字 → `cardSurface()` + `DONE` 图标牌；
  无描述给灰字占位，不省行（一次提交，故 +1）。


- **332**：Releases 列表换卡片面 + 语义图标牌（1.4.72）—— 裸内容行 + 底部分隔线 →
  `cardSurface()` + 22dp 牌（草稿/预发布/最新/其余四档取色）（一次提交，故 +1）。


- **331**：Actions 运行列表换卡片面 + 状态图标牌（1.4.71）—— 裸文本行 → `cardSurface()`、
  14dp 圆点 → 22dp 牌（与任务页同一套状态映射）（一次提交，故 +1）。


- **330**：仓库 Issues 列表换卡片面 + 状态图标牌（1.4.70）—— 裸文本行 → `cardSurface()`、
  16dp 圆点 → 22dp 牌（open/closed 沿用 stateColor 语义）（一次提交，故 +1）。


- **329**：项目列表交互原型（1.4.69）—— 账号没建过项目，实机只有空态；先用原型覆盖
  有项目 / 空态 / 加载三态 × 浅深，待确认（一次提交，故 +1）。


- **328**：任务列表换卡片面 + 状态图标牌、收紧密度（1.4.68）—— 描边卡 → `cardSurface()`、
  9dp 圆点 → 22dp 状态牌（四档语义色）、行内留白 11→8 等（一次提交，故 +1）。


- **327**：设置列表换卡片面 + 图标三色（1.4.67）—— `SettingsSection` 走 `cardSurface()`、
  `SettingsDivider` 换 `Border`、行首图标加可选 `tint`（22dp 牌）；主页 11 行按用途分色，
  `TintChip` 增 `contentDescription` 保设置树的图标名语义（一次提交，故 +1）。


- **326**：星标页仓库卡重排（1.4.66）—— 砍掉「已星标」恒真胶囊与蓝色字母圆，描述收 2 行，
  与另外两处仓库卡逐项对齐（一次提交，故 +1）。


- **325**：管理页抽屉已置顶行接卡片面（1.4.65）—— `Gray100` + 8dp → `cardSurface(10dp, 2dp)`；
  抽屉里行距 3dp，用页面那档会糊成一片（一次提交，故 +1）。


- **324**：个人页热门仓库 / 仓库页卡片接到同一套（1.4.64）—— `RepoCard` 与 `RepoCardSkeleton`
  的 `Gray100` → `cardSurface()`（白面 + 4dp 阴影、圆角 12）；两页共用同一份卡片，改一处生效两处
  （一次提交，故 +1）。


- **323**：活动项 + 管理页置顶行接到同一套卡片（1.4.63）—— 抽 `ui/CardSurface.kt`（形状 / 阴影 /
  `Modifier.cardSurface()` 三处共用）；`ActivityItem` 白圆黑图标 → 28dp 语义色图标牌 + 卡片面；
  可置顶行未选中 `Gray100` → 白面 + 阴影、圆角 12；`Activity` 模型 +`tint`（一次提交，故 +1）。


- **322**：首页图标牌 + 卡片白面浮起（1.4.62）—— `SectionHeader` / `TodoHead` 换 `TintChip`
  （22/7/13、同色 12%），卡片 `Gray100` → `BackgroundSecondary` + 4dp 阴影 + 圆角 12，
  卡内分割线 `BorderEmphasis 40%` → `Primer.Border`（真机反馈抢眼）；原型 `design/home-tint-chips`
  与说明文档同批入库（一次提交，故 +1）。


- **321**：设置主页分组标题下线（1.4.61）—— 五张卡不再画 12sp 组名（「通知」1.4.38 起就没有），
  组靠卡片边界 + 组内分隔线 + 8dp 间距区分，省 ≈90dp；五个 `label_*_group` 资源随调用点删除
  （中英 + `strings.tsv` 同步）；钉子 +1（一次提交，故 +1）。


- **320**：抽屉代理行去掉行内长说明（1.4.60）—— 半行宽把 60 来字挤成十几行；
  释义留在代理页。钉子 +1（一次提交，故 +1）。


- **319**：本地仓库入口重排（1.4.59）—— 设置主页判定式出现（禁用行下线）、提交模式页第三档
  行尾快捷按钮（纯函数条件）、Git 代理搬进提交模式抽屉、「网络」组下线；钉子改 2 增 2、
  单测新增 3 例（一次提交，故 +1）。


- **318**：自定义值提示升级（1.4.58）—— 带色状态徽章（将生效 / 等同关闭 / 可能被拒）、
  保存前拦截一次、自定义档不再显示「推荐最低档」；钉子加 3 条（一次提交，故 +1）。

- **317**：思维深度自定义值即时校验（1.4.57）—— 七类判定（空 / 数字被忽略 / 词被忽略 / 预算过小过大 /
  未知 effort），绿灰红三色当场提示；钉子新增 1、单测新增 5（一次提交，故 +1）。

- **316**：DeepSeek 收进 OpenAI Responses 地址列表（1.4.56）—— 真机实测 `/v1/responses` 与
  `reasoning.effort` 均可用，文档去掉「需自测」注解（一次提交，故 +1）。

- **315**：思维深度（1.4.55）—— 四档 + 自定义、单独一行、两套探测（响应 / 翻译）、
  400 时去掉字段重试一次且不改档位、四协议的字段映射；钉子新增 1、单测新增 5（一次提交，故 +1）。

- **314**：协议与厂商拆开（1.4.54）—— 四档协议、地址列表与自定义输入、服务商改名「外部模型接入」、
  模型列表按协议 + 地址分桶、404 单独收敛、保存前兼容性提醒、Rust 拆 `openai_chat`/`prompt`；
  钉子新增 1、单测新增 3（一次提交，故 +1）。

- **313**：协议说明收口 A 版 + 「自带 Key」改「需填写密钥」（1.4.53）—— 三档协议说明改成协议性质口径、
  服务商与说明弹窗同一口径；中英同步（一次提交，故 +1）。

- **312**：协议弹窗两条说明改口径（1.4.52）—— OpenAI Chat 从「原生端点」改为「通用响应协议」、
  OpenAI Responses 从「新端点」改为「官版响应协议」；中英同步（一次提交，故 +1）。

- **311**：翻译页加协议单选 + 请求头 / 响应头自动补全（1.4.51）—— 五档方言表、`x-api-key` /
  `anthropic-version` / `x-goog-api-key` 自动补、`Retry-After` 与额度头解读、探测按协议发、
  地址与模型默认值接力；钉子新增 1、单测新增 16（一次提交，故 +1）。

- **310**：保存成功覆盖弹窗（1.4.50）—— 弹簧曲线进场、绿色勾 + 本地保存文案、约 1.8s 自动消失；
  钉子新增 1（一次提交，故 +1）。

- **309**：模型选择 UX + 保存 / 测试拆分 + 密钥框等高（1.4.49）—— 默认模型预填、保存列表取首个、
  芯片选中底色与逐字输入、绿色当前徽标、测试只探端点；钉子新增 1（一次提交，故 +1）。

- **308**：输入框再砍到 28dp + 修光标错位（1.4.48）—— 占位符与输入行统一 16sp 行盒、
  内层 Box 居中、聚焦隐藏占位符；标签仍在框上方，框高 34 → 28dp（一次提交，故 +1）。

- **307**：回滚标签压边框（1.4.47）—— 常规「标签一行 + 34dp 框」，徽章回标签行；
  整块比 1.4.45 约 −15%；1.4.46 的 −1/3 形态被真机否决（一次提交，故 +1）。

- **306**：翻译页凭据块第二压（1.4.46）—— 标签压到输入框上边框、输入框 40 → 34dp、
  徽章与「显示」移进框内、芯片 / 按钮 / 说明再收一号，整块约 −1/3（一次提交，故 +1）。

- **305**：翻译页第二改（1.4.45）—— 说明弹窗可拖滚动条、凭据块弹簧折叠 + 40dp 输入框、
  模型列表探测 + 弹性勾选 + 二次隐私确认后本地保存；钉子新增 2、单测新增 7（一次提交，故 +1）。

- **304**：翻译页压密 + 长说明弹窗 + 页头「!」徽标（1.4.44）—— 主页删自动翻译开关（总开关只在翻译页，
  13 → 12 行）、八组卡片化 + `Compact` + 行内文案 ≤22 字、`SettingsNotesDialog`、删除
  `SettingsSectionTitle`、UI 文案移出 `:translate`；钉子改 1 新增 3（一次提交，故 +1）。

- **303**：玻璃导航栏说明按状态说话（1.4.43）—— 关/开两句（16 / 15 字），回到 12sp；
  钉子改为两句都 ≤22 字 + 状态驱动取文案（一次提交，故 +1）。

- **302**（未出包，与 303 同一次提交）：玻璃导航栏说明 24 → 21 字（1.4.42）—— 真机上 24 字贴边被省略；文案收短 + 语义写明
  「任意主题均生效」；钉子改为 ≤22 字（一次提交，故 +1）。

- **301**（真机中间包，与 303 同一次提交）：玻璃导航栏说明压成一行（1.4.41）—— 文案改 24 字、字号 12→10sp、`maxLines = 1`；
  `SwitchRow` / `SettingsText` 加说明覆盖参数；钉子新增 3 条（一次提交，故 +1）。

- **300**（真机中间包，与 303 同一次提交）：主题单开一页（1.4.40）—— 新增 `ThemeScreen`（三档单选 + 玻璃导航开关）、
  主页「外观」组改成主题入口行；规范新增 §十七「外观类只在主题页」；钉子新增 2 / 改 2（一次提交，故 +1）。

- **299**：设置卡片去黑边（1.4.39）—— 去掉 `BorderEmphasis` 1dp 描边、分隔线降为 40%、
  卡片底两档统一 `Gray100`、删除 `SettingsDensity.filledCard`；钉子新增 2 / 改 1（一次提交，故 +1）。

- **298**（未单独提交，与 299 同一次提交）：设置主页压密（1.4.38）—— 说明文字 206 字下线、账户卡改「账号管理」入口、
  `SettingsDensity.Comfort/Compact` 密度外参（主页 44dp/18dp/`Gray100`）、整页约 956→680dp；
  钉子新增 2 / 反转 1 / 更新 3 / 删除 1；新增单文件交互原型与排单板（一次提交，故 +1）。

- **297**：「更多」面板重做 —— 手柄去 chrome（常态透明 / 按下 `Gray150` / 展开 `Blue500` 实心 +
  白 `✕`，高亮改图标转蓝）、展开字形进形变台账 `MoreOpen`（降级：3 子路径 vs 1，实测吻合）、
  弹层改通宽抽屉（左右 12dp / 行高 44dp / 底边贴手柄上方 8dp）、进场换 `morePanelEnter()`
  （行程 = 内容高 + 8dp，`spring ζ0.40 / 560`，退场 160ms 不过冲）、面板外任意处点按收起
  （窗口内新增透明点击层，面板本体吞点击）（一次提交，故 +1）。

- **296**：常用仓库管理页的体感收尾 —— 卡片参数与首页/个人页仓库卡对齐（10dp 圆角 / 6dp 卡距 /
  h14·v8 / 名字 14sp / 描述 12sp·15sp 限 2 行 / 空描述占位，一行约省 22dp）、滚动边缘反馈
  （顶部 1dp 淡入 + 底部 28dp 渐隐，`derivedStateOf` + 绘制期读 alpha）、选中反馈（底色 180ms 渐变 +
  对勾槽位常驻 + 220ms 缩放淡入 + 徽标轻弹；顺带修掉勾选时文字重排）（一次提交，故 +1）。

- **295**：常用仓库管理页 —— 选中态改卡片底色（`InfoSurfaceStrong` + `Blue500` 环，未选中去掉 1dp
  `Border` 黑框）、右上角计数改可点徽标 → 已置顶抽屉（两枚分色徽标 + 顺序说明块 + 浅灰底条目 +
  单个移除 / 全部取消）、文案统一为「置顶」并删掉列表上方那行说明（一次提交，故 +1）。

- **294**：`git_shallow_repair` 的 6 个用例串行化（`static SERIAL: Mutex<()>` + `serial()`）——
  修「`free_port()` 先 bind 再关、`git daemon` 随后 bind」被并行用例抢同一号端口的 flake；
  cargo 无 per-target 测试参数，故用文件级锁等价于 `--test-threads=1`（一次提交，故 +1）。

- **293**：个人页「热门仓库」卡复用首页参数 —— 去 1dp `BorderEmphasis` 描边、`Gray100` 底 +
  10dp 圆角、内边距 h14·v8、卡距 6dp、名字 14sp、描述 12sp/15sp 限 2 行、空描述占位；
  星数与复刻数进元信息行（语言可空，行不再整行消失，卡高一致）；骨架屏同步（一次提交，故 +1）。

- **292**：首页常用仓库卡片压密 + 可见底色 + 空描述占位，修 Android 上描述印出 `null` ——
  节距 ≈122→94dp（内边距 v14→8、卡间距 10→6、描述 13→12sp/15sp 限 2 行、名字 15→14sp），
  卡底 `BackgroundSecondary`（==canvas）→ `Gray100` + 圆角 10dp（与 HomeGroupCard 统一），
  空描述改居中 11sp 灰字占位；`MyReposSourceTest` 既有用例保持通过（一次提交，故 +1）。

- **291**：首页「待处理」无框折叠（四态 + 按账号折叠记忆 + spring 回弹）—— 计数 `Int?`
  （失败不再静默为 0）、行 56→44dp 单行、去描边、空态＝折叠态，整块展开 ≈213→179dp；
  `TodoStateTest` 10 例（一次提交，故 +1）。

- **290**：启动图标占位图修复 —— `mipmap-*/ic_launcher{,_round}.webp`（Studio 绿机器人）换成按 adaptive
  icon 矢量光栅化的 PNG，字形按画布 70%（可视区 72/108 的比例）还原，覆盖 API 24/25 的回退路径；
  `aapt2 compile` 10 个文件全部通过（一次提交，故 +1）。

- **289**：落地页重构 —— 流体首屏（vendored，剥 demo 外壳 + pause/resume）+ 五渠道矩阵 + 中英切换
  （`data-lang` + CSS 显隐，两语言字号/行高/字距完全一致）+ 内嵌 Outfit latin 子集 32 KB（OFL 1.1，
  越过设备「按 lang 挑字体」的行为）；字号 11→5 档、间距→4px 基数、圆角 8→3 档；首屏 108 KB /
  gzip 51 KB；`pages.yml` 未改（一次提交，故 +1）。

- **288**：底栏按压反馈对齐主界面 —— 个人页 / 仓库页的整格 ripple（48dp 下是一块灰色方块）
  改为只画在 44×30 图标胶囊里；点击目标不变（一次提交，故 +1）。

- **287**：底栏整体比例 —— 原生栏 80→48（−2/5）、玻璃栏 64→48（−1/4，滑块 42、内边距 3）、
  个人页 60 / 仓库页 56 → 48；四类底栏去文字只留图标；宽度引擎压缩原生栏间距；
  「更多」手柄 + 气泡合并为 `MoreBubble.kt`（个人页自研 Popup + 仓库页 DropdownMenu → 一份）
  （一次提交，故 +1）。

- **286**：稳定码体系按「实验性」定稿 —— `i18n-migration.md` §16（风险面 / 回退路径 / 未验收清单）、
  取消「删除双读」、`EngineError` KDoc 标注；零行为改动（一次提交，故 +1）。

- **285**：补进度记录（1.4.23/1.4.24 交接：多 UI 文档入库边界、翻译上屏文案剥码、
  403/QUERY LENGTH LIMIT 的归类口径）（一次提交，故 +1）。

- **284**：auth / translate 换码 —— OAuth 五种原因码（客户端凭据 / 无效 code / 回调地址 / GitHub 错误 /
  续期失败）、翻译七种类别码 + `:translate` 码优先分类与 `splitErrorCode`（上屏文案剥码）
  （一次提交，故 +1）。

- **283**：收录 COUI / 多 UI 体系评估与决策记录（并行会话的规划文档，仅入库）+ `docs/README.md`
  索引一行（一次提交，故 +1）。

- **282**：git 内部失败按原因补 7 个场景码（`SIGNATURE_MISSING` / `UNMERGED_INDEX` / `REMOTE_MISSING` /
  `EMPTY_REPO` / `REPO_WRITE_FAILED` / `REPO_CORRUPT` / `CANCELLED`）+ 归类优先级；修
  `gitCommit`/`gitRevert` 丢错误、若干失败路径不落日志；Pages artifact 升 v5 清掉最后一条 Node 提示
  （一次提交，故 +1）。

- **281**：CI 的七个 action 切到 Node 24 版本（各自停在不夹带行为变化的那一档；setup-android 的
  cmdline-tools 钉回旧版本）+ i18n 文档新增 §15「git 内部失败语义 / 场景 / 组合」方案（一次提交，故 +1）。

- **280**：git 层换码第一批 —— 19 个稳定码（`NFF` / `AUTH_FAILED` / `LOCKED` / `BRANCH_*` /
  `MERGE_IN_PROGRESS` …）+ `classify_git_error`；修「`startsWith("ERROR:nff")` 从来没匹配上」的分叉
  判定 bug（改看 `ERROR:NFF`，三态收口到 `gitTriState`）（一次提交，故 +1）。

- **279**：Rust `api` 层换码 —— `CoreError::Coded` + `HTTP_<status>`（client 12 处 / web 2 处）、
  传输失败映射 `NETWORK`、JNI 输出 `ERROR:<CODE>:<message>`（换行压平）；Kotlin 零改动
  （一次提交，故 +1）。

- **278**：清理 `cargo clippy` 的 15 条报错（等价改写 / 关掉风格 lint），CI 的 rust 作业不再留
  failure 注解；工作流与行为不变（一次提交，故 +1）。

- **277**：引擎错误本地化第一步 —— 新增 `core/EngineError.kt`（`ERROR:<CODE>[:<detail>]` 解析 + 渲染边界，
  迁移期双读旧文案）；`RustBridge` 哨兵改 `ERROR:ENGINE_UNAVAILABLE`；约 40 处提示点接线；
  状态码解析收口到 `engineErrorStatus`（6 处各自的正则/contains 删除）；仓库访问解释与 scope 判读改
  `LocalizedText`（一次提交，故 +1）。

- **247**：平板验证包（悬浮栏底部清障）—— 新增 `BranchbaseLazyColumn` 与 `FloatingBarAwareLists` 规则，全项目 28 处列表接入（分支验证包，随本版并入主线）。

- **246**：平板验证包（横竖屏内容宽度）—— `AdaptiveContent` 840/760dp 内容居中 + 横屏手机栏高与滑块压缩（分支验证包）。

- **245**：平板验证包（自适应布局第一步 + 安装基线）—— `ui/adaptive/` 引擎、`NavMetrics` 栏宽封顶；分支上为覆盖用户平板上已装的 244 而取 245（236–244 无对应提交，不在本流水内）。

- **276**：修滑动高亮停错行（测量 modifier 挂到内层 Row，三行都量到 y=0）→ 挂到最外层 Column；补进场动画（高度 0→行高 + 淡入）（一次提交，故 +1）。

- **275**：快速连切仍闪 → 选中底色改为「一条高亮在行间滑动」（实测行坐标 + 弹簧，行不再各自淡入淡出）；`ModeOptionRow` 增加三个可选参数（一次提交，故 +1）。

- **274**：按压反馈收尾 —— 选中行不再叠按压色、未选中行改用与选中同色的 `SuccessSurface`、徽标去涟漪改 0.96 弹簧缩放（一次提交，故 +1）。

- **273**：修模式切换「阴影闪烁」—— 灰色 Material 涟漪改成 `SuccessSurfaceSoft` 的按压颜色动画（按下 90ms / 抬起 220ms），与选中底色同配色同时间轴（一次提交，故 +1）。

- **272**：提交模式页第二版 —— 三档短名（单次提交 / 缓存提交 / 本地管理 · git本地）、徽标按档配色 + 颜色弹簧、圆点弹簧切换（`bouncySelection` 仅本页）（一次提交，故 +1）。

- **271**：提交模式页 —— 当前模式改头部状态徽标 + 内容抽屉（原说明搬入并扩写），徽标/圆点/抽屉三层动画；`CommitMode` 增加 `drawerBodyRes`（一次提交，故 +1）。

- **270**：全面测试矩阵 —— debug→`.beta`、perfBeta→`.perf`（dev/test 原后缀），正式版保留 `com.branchbase`；5 个包名互相独立可并排安装；README 中英 + Pages + BUILD-NOTES 同步（一次提交，故 +1）。

- **269**：修 1.4.8 的交接 —— `archive: false` 时 artifact 名取文件名（`name:` 被忽略），改为 `compiled-<channel>.tgz` 且不写 `name:`（一次提交，故 +1）。

- **268**：compile → package 改用 artifact 交接（`.gradle` + 各模块 build/ 打 tgz），让 package 直接 UP-TO-DATE；publish 下载收窄为 APK / signature / .so 三类（一次提交，故 +1）。

- **267**：编译流水线节点化 —— beta/release 均拆成 `version/prepare → core → compile(矩阵) → package(矩阵) → publish`；release 签名材料只在 package(release) 注入；版本参数统一在 version/prepare 钉住；CI 的 i18n 独立成节点、变体矩阵补 release（一次提交，故 +1）。

- **266**：中文界面里的英文硬编码第一批（`RepoRelationSheets` 的关注设置标题 / 复刻对话框 6 处）；`i18n-migration.md` 新增 §十四 Rust 结构化错误方案（`ERROR:<CODE>[:detail]` + `EngineError` 边界，未实施）（一次提交，故 +1）。

- **265**：日志导出失败提示 9 条资源化（`context.getString`，执行层解析）；`report.md` 正文约 32 条**按约定不译**并写入 i18n 规范 §7（类别名/锚点词本身固定中文，翻译会打断锚点词典与 grep 示例）（一次提交，故 +1）。

- **264**：搜索提示与结果计数、翻译「测试连接」结论资源化 —— `friendlySearchError` 六条 / `resultCountText` 单位嵌套参数 / `loadMoreText`；`TestOutcome(LocalizedText, ok)` 修掉「用文案猜语气」与「remember 存字符串」两个老坑；删除失去引用的 `translate_test_ok`（含翻译表一行）（一次提交，故 +1）。

- **263**：纯函数界面文案第三批 —— 关于页构建校验（`VerifyCopy` 改 `LocalizedText`，两个指纹作嵌套参数）、本地仓库面板摘要（6 条资源 + 位置参数）、分支对比状态与本地分支同步状态（`LocalizedText` / `labelRes`）；三份单测改断言资源 ID + 参数，`I18nUiTextTest` 新增 27 条键（一次提交，故 +1）。

- **262**：其余页面硬编码中文第二批 —— 搜索（排序/高级筛选/仓库 meta，显示名与 ASCII 稳定 key 分离）、PR 一条龙与仓库设置页判据（`LocalizedText` + 五个 `<plurals>`）、同步回退决策页（预检原因与失败文案整句资源化，日志改记布尔并删除 7 条死资源）、星标/关注/复刻列表与写入失败提示（嵌套参数 + 产生方解析）；`I18nUiTextTest` 新增复数钉子，三份单测改断言资源 ID（一次提交，故 +1）。

- **261**：新增 `review/progress-2026-11-24.md`（本轮进度、决策、踩坑、缺口与真源指路），并在 `VERSION-NOTES` 记录下一批 i18n 的准确口径（717 条含中文的字面量、按界面区域分布）（一次提交，故 +1）。

- **260**：编译提速（`.so` 缓存 key=core 哈希、各 job 超时、矩阵已拆）+ Pages 落地页（`site/` + `pages.yml`，已启用）+ 正式版带四渠道（channels 矩阵，5 APK + 双签名 + 源码）+ 深色冷启动（values-night + 启动窗口底色）+ 日志退出场景判定（`ExitScenario`/`classifyExit`，o-kill 不再算异常退出）+ 修 `build-core.yml` 悬空引用（一次提交，故 +1）。

- **259**：修 1.3.2 的两条 CI 红灯 —— 删掉 Rust 侧遗留的 `nativeValidateTwoFactor` JNI 导出（Kotlin 已在 1.2.10 删除声明，双向契约测试据此变红）；`ReleaseBranchTargetTest` 对未迁入的历史原型改用 `Assume` 跳过（一次提交，故 +1）。

- **258**：按渠道拆编译节点 —— Beta 改为 version/core/build(矩阵)/publish 四段（`assemble.sh` 支持钉住版本参数，避免各 leg 时间戳不一致）；CI 拆成 android（debug+单测）与 android-variants 矩阵（dev/trial/perfBeta 只编译）；解决四渠道同进程编译的 OOM（一次提交，故 +1）。

- **257**：修 1.3.0 的 Beta 失败 —— 四渠道一次编译时 Kotlin/Compose `OutOfMemoryError: GC overhead limit exceeded`；`org.gradle.jvmargs` 2048m→3072m（+Metaspace 768m）、显式 `kotlin.daemon.jvmargs=-Xmx2048m`（一次提交，故 +1）。

- **256**：渠道拆分 —— 新增 `dev`（`com.branchbase.dev`）/ `test`（`com.branchbase.test`）两个 build type，统一 beta 签名、独立标签与 APK 后缀，可与 beta 并排安装；新增 `ci.yml`（四渠道编译 + :app/:translate 单测 + core check/test/clippy），原 `build-core.yml` 并入后删除；`build-beta.yml` 一次编译四渠道并发布 5 个附件；`release-notes.sh` 增加固定英文段（英文在前、中文权威）；`README.md` 压缩为英文展示页并加八枚徽章，`README.zh.md` 下载表补渠道（一次提交，故 +1）。

- **255**：修 1.2.11 的 CI 签名步骤失败 —— 不再把 apksigner 输出直接吞进 sed：先落 `RAW`（`2>&1 || true`）并打印前 8 行，再用 `grep -oE '[0-9a-fA-F]{64}'` 抽证书 SHA-256；apksigner 路径一并打印（一次提交，故 +1）。

- **254**：发布链路 `signature.txt` 改为 build 阶段用 `apksigner` 从实际 APK 现算（作为 artifact 传给 publish，不再写死指纹）；文档政策反转 —— `/design/` 与 `/review/` 移出 `.gitignore` 并入库（新增两个目录 README，`docs/README.md` 收纳规则与各原型说明同步）；README 英文化（`README.md` 英文门面、`README.zh.md` 中文权威）；工作流 YAML 解析校验通过（一次提交，故 +1）。

- **253**：死代码清收（行为不变）—— 删除不可达的 2FA 链路（`NeedTwoFactor` / `TwoFactorScreen` / `verifyTwoFactor` / `validateTwoFactor` 包装 / `LoginFailStep.TWO_FACTOR` / `LoginRetry` / `retryFor`）、无人引用的 `LoggedInScreen.kt`、无调用点的 `cancel()` / `dismissError()`；`retry()` 直接重新发起授权；`NAVIGATION-NOTES.md` §四 与 features/ui 文档同步；`KeyLoginTest` 去掉对应用例（一次提交，故 +1）。

- **252**：授权进度页「取消 → 返回上一页」（回授权介绍页）且两个动作各占一半；密钥校验改整屏覆盖加载态（`LoginBusyOverlay`）；`startOAuth` 在没注入 `client_secret` 时直接给可行动失败页（`oauthConfigured`），换 token 失败按 `classifyOAuthFailure` 折成三类人话；半宽按钮加 `contentPadding` 防 320dp 换行；`KeyLoginTest` +2、`LoginIntroLayoutTest` +1（一次提交，故 +1）。

- **251**：介绍页三条设计决策 —— 底部两个动作改 `Row` + 双 `weight(1f)`（切换在左、主操作在右，切换标签收敛成「改用密钥 / 改用授权」）；副标题与脚注不再渲染（资源保留）；文档引导换成 GitHub 图标按钮（`ic_github_mark` + 按压反馈）并加中英双语 `ModalBottomSheet`（五段整理自官方文档）；新增 `LoginIntroLayoutTest` 3 例（一次提交，故 +1）。

- **250**：欢迎页隐藏两句定位说明（`login_oauth_hint` / `login_key_hint`，资源保留、只不渲染，按钮间距 14→12dp）；决策页 `FeedbackLine` 改为 `AnimatedVisibility` + `revealEnter()` 出现（14 处共用），新增 `DecisionFeedbackMotionTest` 3 条源码级断言；修掉文案评估的第一批（一次提交，故 +1）。

- **249**：登录介绍页 i18n —— `AuthFlowStep` 的标题/说明改 `@StringRes`、权限说明改资源（中英各 20 条），`LoginScreens.kt` 加入 `I18nUiTextTest` 的「已资源化」清单；顺带修掉 `features-design.md` 对不入库的 `review/` 的悬空引用与「OAuth 深链无单测」的过期说法（`OAuthDeepLinkTest` 早已存在）；`check-i18n.py --min-coverage 100` 通过（一次提交，故 +1）。

- **248**：首次访问链路的异步行为补全 —— 新增元素级原语 `AsyncActionLabel`（旧标签先退 80ms、新标签延迟 80ms 进 160ms，替掉按钮里 `if (busy)` 的硬换字）；欢迎页三段错峰入场 + 两个入口接 `rememberPressFeedback`；`startOAuth` 增加独立挂起态 `oauthBusy`（连点不再生成两组 PKCE / 开两个浏览器标签页）；`Authorizing` 增加「重新打开授权页 / 取消」两个出口，与换 token 屏合并为 `LoginWaitingScreen`；`LoginState.Error` 增加必填 `failedAt`（`LoginFailStep`）与失败页（重试按 `retryFor` 重跑失败的那一步 + 返回），替代原来一行居中红字；密钥页按钮走 `AsyncActionLabel`、失败原因走 `revealEnter` 且输入框 `isError`；`LoggedInGate` 改为嵌套 `PageSwitcher`（`GateRoute`，主界面标 `heavyFirstFrame` 降级 fade-through），顺带让退场中的引导页放手返回键；新增**打包护栏**（`libbranchbase_core.so` 声明为打包任务输入 + 配置期中文提示；新增 `tools/build/fetch-core.sh` 按 commit 取产物、JNI 面不符就拒绝）—— 当天本地打出的 APK 因缺 `.so` 启动即闪退，构建却是全绿的；**同版并入平板自适应布局线**（`feat/adaptive-layout-engine` 6 个提交：`ui/adaptive/` 引擎、横竖屏内容宽度、悬浮栏底部清障，分支上的 245–247 验证包随本版进主线）；顺手把 `GlassBackdropTest` 的过期字面量钉子改成按括号配对判调用段（加参数不再假红）；`KeyLoginTest` 8 例 → 10 例（一次提交，故 +1）。

- **235**：运动物理层移植 —— 选中态从「两档模糊」改成「有没有颜色」：栏改为**三层刚性结构**（① 可见 `Row` + `drawBackdrop(vibrancy → blur → lens)`；② `alpha(0f)` + `layerBackdrop` + `ColorFilter.tint(Blue500)` 的染色录制层；③ 采 `rememberCombinedBackdrop(页面, ②)` 的滑块，于是滑块内透出强调色图标、滑块外仍灰）；新增 `ui/navigation/LiquidGlassDrag.kt`（370 行）承载四个弹簧（位移 / 按下进度 / 按压拉伸 / 拖动速度）与不走 `touchSlop` 的拖动识别器，指针高光画在表面、`gestureModifier` 挂滑块；参数全部收进 `Backdrop.kt` 的 `GlassBackdrop` 单点真源；上游 `InteractiveHighlight` 的 AGSL 路径因锁定的 `backdrop` 1.0.6 未导出 `RuntimeShader`（`javap` 实测）降级为 `radialGradient` + `BlendMode.Plus`（仅衰减曲线由 `smoothstep` 变线性），降级理由写在文件头并被钉子钉住；装机实测三缺陷一并修复 —— 录制层 `sampled=false` 导致静止滑块是纯蓝方块（改 `sampled=true`）、`LaunchedEffect` 闭包读快照导致点回原 Tab 被吞（改读 `rememberUpdatedState`）、`remember(selectedSlot)` 把外部选中项当 key 导致 state 对象被换掉、`snapshotFlow` 盯旧对象、滑块停在原格并吃掉那一格点按（改 `remember { mutableIntStateOf(selectedSlot) }`）；新增消息页覆盖层契约第三段 —— `NavigationShell` 用 `onSizeChanged` **量**出栏占掉的高度并经 `LocalFloatingBarReservedHeight` 下发（占位形态恒 0、栏收起回落 0），消息页筛选球 / 面板 / 多选条 / 撤销条一起让位；`GlassBackdropTest` 11 例扩到 13 例（一次提交，故 +1）。

- **234**：真玻璃落地 —— `NavigationShell` 新增 `floating` 悬浮形态（内容铺满 + 栏覆盖，内容侧内边距**刻意回 0**，否则页面被顶到栏上方就没有背景可采）并用 `GraphicsLayer` 录下整页内容，经新增的 `LocalBackdrop` / `BackdropState` 把「图层 + 录制原点」下发给玻璃栏；`GlassNavigationBar` 按原点平移回放图层，底面 `Modifier.blur(24dp)` 做磨砂、选中项压一块 `2dp` 的透明液态滑块（弹簧驱动、滑动中在两项之间拉长），有背景可采时底色压到 55%、选中态不再叠实心胶囊，API 31 以下不采；占位形态不再叠系统栏内边距；新增 `GlassBackdropTest` 8 例（一次提交，故 +1）。

- **233**：玻璃导航栏稳定性收口 —— 删除 `LiquidGlassSurface` 上从未被赋值的 `blurRadiusPx` / `RenderEffect` 死路径与强制 `LAYER_TYPE_SOFTWARE`（前者一次都没执行过，后者把这一层的合成从 GPU 挪回 CPU）；玻璃色组改为 `Tint` 由 `GlassNavigationBar` 按 `LocalIsDarkTheme` + `Primer.BackgroundSecondary` / `Primer.TextPrimary` 下发，替掉 `onDraw` 里写死的白/冷灰 `Color.argb` 渐变；新增 `GlassNavigationSurfaceTest` 3 例钉住这三件事（一次提交，故 +1）。

- **232**：修复悬浮玻璃导航栏背景 `AndroidView` 使用 `fillMaxSize()` 导致父级导航槽位被撑满的问题，改为固定 104dp × 56dp 的背景层尺寸（一次提交，故 +1）。

- **231**：接入 Android 16 通用实时更新下载通知与中文发布诊断；增加通知构造、诊断状态测试，并修复 `GlassNavigationBar` 的 `matchParentSize` 编译错误（一次提交，故 +1）。

- **230**：参考 DouyinLiquidGlass 的 MIT 液态玻璃视觉管线，新增 `LiquidGlassSurface` 并将其嵌入 `GlassNavigationBar` 的 AndroidView 背景层；保留 Compose 导航交互，API 31+ 使用 `RenderEffect` 增强，低版本保留渐变、高光和描边（一次提交，故 +1）。

- **229**：修复悬浮玻璃导航栏开关只写入本地、未驱动主界面切换的问题；新增 `GlassNavigationRuntime` 状态流并接入启动初始化、设置页发布和主界面订阅（一次提交，故 +1）。

- **228**：设置页新增悬浮玻璃导航栏开关，使用 `SettingsKeys.GLASS_NAVIGATION` 持久化，主界面按偏好在传统底栏与玻璃导航栏之间切换；补齐中英文文案和设置结构测试（一次提交，故 +1）。

- **227**：玻璃悬浮导航栏接入：`NavigationShell` 统一承载槽增加间距，`GlassNavigationBar` 使用主题化半透明表面与描边；补充无新增第三方依赖的声明；同时将本地 `i18n-audit/` 输出目录加入 `.gitignore`（一次提交，故 +1）。

`versionCode` 每次提交前递增：**有多少次提交变更多少次版本码**（一次发布也算一次提交）。

> 更早的版本码没有逐条留存，流水从 **129** 开始。
>
> 写法样板（原先在 `version.properties` 里，1.1.1 搬来）——一行 = 版本码 + 这一版改了什么，
> 末尾带上「为什么只 +1」：
>
> - **129**：主题彻底收敛（A+B+C 全量收角色 + 两道源码级钉子）（一次提交，故 +1）
> - **142**：慢帧守望（帧级定位）+ 日志追加写修复 + 设置行图标居中（一次发布，故 +1）
> - **146**：设置页账户卡头像改走统一 Avatar（真实图标 + 圆形裁切）+ 账号头像地址回落会话（一次提交，故 +1）

- **226**：慢帧 / 卡顿页脚的「页面」名不再被仪表自己的日志顶掉 —— `LogManager.lastUiMessage` 取的是「最近一条 UI 类日志」，原先只有 `FrameWatch` / `HangWatch` 在各自调用点用 `excludeTag` 点名排除，第三个写 UI 类日志的仪表（为核验接线临时插入的探针）没有位置，真机上慢帧注脚整窗失效（同一日志文件 `页面「接线探针` 命中 12 次）；改为 `Logging.kt` 内 `instrumentTags` 登记表 + `LogManager.registerInstrumentTag(tag)`，仪表在类初始化处自己登记、`lastUiMessage` 跳过全部已登记仪表 tag；刻意不改 `vararg`（`FrameWatch.kt:176/184`、`HangWatch.kt:131/139`、`FrameWatchFormatTest.kt:86` 用的都是具名参数 `excludeTag = …`）；真机闭环：修复前窗口 12 次 / 修复后窗口 0 次，汇总行页面名恢复为启动标记；`125 suites / 1110 tests / 0 failures`（一次提交，故 +1）
- **225**：分组头定高行的第三半 —— `height(20.dp)` → `heightIn(min = 20.dp)`，动作标签 `lineHeight = 14.sp`
+ 上下内边距 3dp → 2dp（不折行也放不下：22.7dp 塞进 20dp 的行约束，`.clip()` 把字形顶端削掉 3px，
真机 1x 下就可见，同尺寸标题 10px / 动作 7px）；顺带把行尾分支 chip 从只读标记做成可选目标分支的按钮
（`ReleaseBranchPickerSheet` + 与分支管理页同源同缓存的 `listBranches`）、图标换成设计稿的
`ReleaseBranchIcon`；`ReleaseHeaderLayoutTest` 改造 +1 例 + `ReleaseBranchTargetTest` 4 例（一次提交，故 +1）
- **224**：草稿自动保存的提示只在内容真的变了时出现且 2.5 秒自走 + 发布 Tab / 仓库页的写权限判定
先吃 `PreloadStore` 缓存并与列表并行（改前它排在取数链最后一步，白等 2~4 次串行往返）；
`ReleaseDraftAutosaveTest` 3 例 + `ReleasePermissionFastPathTest` 3 例 + `RepoOverviewLoadTest` +1 例（一次提交，故 +1）
- **223**：分组头定高行的另一半 —— `ReleaseHeaderAction` 的标签加 `maxLines = 1` + Ellipsis
（1.1.15 只把标题 / 计数单行化了，动作标签还是裸 `Text`：大字体 / 长标签下它折成两行、溢出 20dp 定高行）；
`ReleaseHeaderLayoutTest` +1 例（一次提交，故 +1）
- **222**：修掉必崩的下标越界 —— `ReleaseNotesEditor.lineHeightOf` 取最后一条逻辑行的底边时
写的是 `getLineTop(lineCount)`（合法下标只到 `lineCount - 1`），改成 `getLineBottom(lastLineIndex(lineCount))`；
1.1.14 真机 `闪退` 栈（`ReleaseNotesEditor.kt:274` ← `drawBehind` `:172`）一次定位 = 发布编辑页每次必崩；
`ReleaseNotesMarkingTest` +2 例（一次提交，故 +1）
- **221**：发布页分组头（`ReleaseGroupHeader`）不再重叠 —— 标题 + 计数包进 `weight(1f)` 内层 Row 并
`maxLines = 1` + Ellipsis（原来窄屏 / 大字体下计数折成两行，溢出 20dp 定高盒子、画到下一个分组上）；
`ReleaseHeaderLayoutTest` 3 例（一次提交，故 +1）
- **220**：闪退现场 —— 装 `Thread.setDefaultUncaughtExceptionHandler`，在崩溃线程上**同步**写下栈
（`闪退 ▸ <线程> 线程未捕获异常` + 本进程现场，上限 80 层）+ 链式转交上一个 handler + `flush(1.5s)`；
`LogManager.flush` 加 `timeoutMs` 参数；起因是 1.1.12 真机日志的「原因码 4 但系统没有留下栈」；
`CrashCaptureTest` 12 例 + 锚点表新增 `闪退`（一次提交，故 +1）
- **219**：主线程卡顿守望（`HangWatch.kt`）—— 后台探针每秒量一次主线程延迟，卡住时从守望线程写下
「主线程卡住 ≥Nms + 当时页面 + 主线程调用栈」，恢复时补真实时长；解掉「慢帧日志看不到没过完的那一帧」
这个盲区（两次闪退的 4.9 秒空白全落在这里）；纯函数 4 个 + `HangWatchTest` 13 例 + 锚点表新增 `主线程`
（一次提交，故 +1）
- **218**：异常退出上报 —— 启动时读系统留的上一程退出记录（`ActivityManager.getHistoricalProcessExitReasons`，
API 30+），把原因 / 时间 / 进程与内存 / 系统留下的栈（文本栈或 native tombstone 的可打印串）写进
`branchbase.log`（新文件 `ExitReport.kt` + 纯函数 `exitReasonLabel`/`isAbnormalExit`/`pickExitFacts`/
`exitTraceLines`/`exitReportMessage`；独立 prefs `log_runtime` 记「报到哪一刻」，**装新包杀旧进程不挤掉真闪退**；
多行正文逐行补表头，`logFileLines` 把写盘 / 点行复制 / 导出兜底三处行格式收敛成一处；
`ExitReportTest` 24 例 + 设计稿 `exit-report-design.md`）（一次提交，故 +1）

- **217**：代码页路径显示面板（面包屑）返工 —— 根 = `/`、不再画 `owner/repo`，路径长时整层折行、
折行处行尾挂 `…` 续排（拆层 `breadcrumbLayers` / 折行 `wrapCrumbs` / 落位表 `crumbRows` 三个纯函数 + `CrumbFlow` 自定义 Layout，
折行点各备一枚「…」—— 一枚 `Placeable` 摆第二次是把它挪走；`BreadcrumbPathTest` 18 例）（一次提交，故 +1）

- **216**：个人页「热门仓库」移除占位「自定义置顶」（`ProfileScreen.kt` 的 `SectionTitle` 调用回到单参数，
`label_custom_pins` 中英资源与 `tools/i18n/strings.tsv` 对应行一并删除；`SectionTitle` 的 `sub` 参数保留，
动态概览 / 活动热力两处仍在用）（一次提交，故 +1）

- **215**：首页「常用仓库」换数据源（星标仓库 → 我能用的仓库：`/user/repos?per_page=100&affiliation=owner,collaborator,organization_member&sort=pushed&direction=desc`；
缓存键 `starred_repos` → `my_repos`，`parseStarredRepos`/`StarredRepo` → `parseRepoList`/`RepoSummary`，
标题图标 `Star` → `Folder`，钉子 `MyReposSourceTest` 4 例）（一次提交，故 +1）

- **214**：首页「常用仓库」可自定义置顶（长按标题进 `FrequentReposScreen`，选中态由边框颜色表达，
本地按账号持久化 `FrequentRepoStore` / 规则纯函数 `FrequentRepoRules` + `FrequentRepoRulesTest` 8 例；
顺带把该区块的刷新图标换成管理图标、`loadStarred` 去掉已无调用方的 `refresh` 参数）（一次提交，故 +1）

- **213**：Git 工作台三处收口 —— 没有上游就不画那行「未设置上游」（`showsUpstreamLine`）+
提交图 REST 首页进 `PageCache` 并在浅克隆时预热（`CommitGraphCache`）+
点一条提交读不出本地 diff 时换远端详情（`CommitDetailScreen`）（一次提交，故 +1）

- **212**：1.1.4–1.1.6 三件事（浅克隆 fetch 自愈 / 上游自动探测 / 令牌结论作废与就地域期）**已压成一个提交**；
版本码不回收 —— **211** 已随 beta 构建发布过（`verify/signature.txt` 上写着 v1.1.5），回收会让升级变成降级。
三次变更各自的现场、根因与钉子见 §二 的 1.1.4 / 1.1.5 / 1.1.6 条目（三个提交 → 一个，故只 +1 次）

- **209**：代码页文件树补上「返回上一层」—— 目录状态上提到页面级（`RepositoryScreen.codePath`）+
`codeFolderBackTarget` / `parentPath` 纯函数 + 列表首行 `..` 入口（文件夹图标 + `..`，
a11y 标签 `nav_up_one_level`），返回键与左上角箭头同源；顺带把 Git 面板分档标签条 `Row`
换成 `FlowRow`（英文 `File history` 词内折三行）+ `CodeFolderBackTest` 8 例；Git 工具气泡球补上
账号门控（非团队 / 非协同 / 非仓库管理员在该仓库下不显示，`showGitBubble(mode, relation)` +
`GitBubbleModeTest` 7 例，D-o）；文件树排序对齐 GitHub 网页版（文件夹优先 / `.` 开头最前 / A→Z，
真源 `sortFileTree` + 日志插桩锚点 `代码页文件树` + `FileTreeOrderTest` 11 例）（969 例）（一次提交，故 +1）

- **208**：阶段 2 剩余 —— Git 面板四枚写出口（提交/撤销/上游/回退 Git 化）+ 「后果弹窗」
（`GitOutletFlow.kt`）+ 决策页宿主扩到代码页五支与文件页五支（含删仓出路）+ 面板档位上提到页面级
+ 工作区档 280→340dp、`PanelChip` 收紧、删 `note_git_views_pending` + 本地仓库档的提交不再给勾选框
（引擎整树 `add_all(["."])`）+ 设置列表删「同步」入口（「分支」按 §5 例外保留）；
`GitWorkbenchWiringTest` +4 例（947 例）（一次提交，故 +1）

- **207**：弹窗与面板的占位返工 —— 立刻现身（浮层不用 120ms 延迟）+ 内容区固定高 +
`LoadState` 三态判定；顺带修掉提交图「先白取一次 REST」（`LocalRepoGitState.loaded`）
+ `SkeletonRows` / `skeletonRowsFor` 收成共用原语（5 例单测）+ 空/失败态居中
+ `LoadStateTest` 3 例、`GitWorkbenchWiringTest` +1 例；删掉 2 条无人用的「加载中」文案（一次提交，故 +1）

- **206**：Git 模式阶段 5 收口 —— 分叉页第三条「合并远端」+ PR 冲突「拉到本地解决」
+ 引擎 `merge_branch` 认显式远端名 `origin/x`（裸名会解析成本地同名分支 = HEAD 自己）
+ `合并` 日志锚点补登记 + `LogAnchorsTest` 改双向 + 分叉页三条过期文案（「App 不做 merge」）
+ `extract.py` 恢复可用（`strings.tsv` 7 个字面量重复并掉）+ `version.properties` 收瘦
+ 对账修账：`GitRefsModelsTest` 5→8、`GitWorkbenchWiringTest` 14、写方法表 15 条
+ `SyncDecisionPrecheckTest` +5、`PullDetailModelsTest` +5、`MergeModelsTest` +3（一次提交，故 +1）

- **205**：Git 模式阶段 5（UI 主干）—— 合并决策页 + 冲突弹窗（出现即预解析 + 进程内缓存）
+ 冲突详情页（逐文件 ours↔theirs diff / 用我方 / 用对方 / :editor 手工 / 提交合并 / 放弃合并）
+ 面板的合并中状态条与三枚出口 + 两宿主接线 + 提交前敏感扫描
+ `analyze_conflicts` 补三方内容字段 + 提交身份 helper 收成一份
+ `MergeModelsTest` 6 例、`MergePreparseTest` 5 例、`GitWorkbenchWiringTest` +3 例
+ 新字符串 66 条（一次提交，故 +1）

- **204**：Git 模式阶段 5（引擎那半）—— 合并与冲突七条接口（`merge_branch` / `merge_state` /
`analyze_conflicts` / `resolve_conflict` / `write_resolved` / `merge_continue` / `merge_abort`）
+ JNI 导出 + 重建 `.so` + `repo_status` 只增 `merging` + 三条前置（浅克隆 / 已在合并中 / 工作区脏）
与路径收口 + 网络回调 / fetch refspec / patch 截断三处收成一份
+ cargo +13 例（一次提交，故 +1）

- **203**：提交图的「未推送段」（引擎 `log_graph` 逐条带 `unpushed`，与 `repo_status` 的 `ahead`
同口径、没有上游一条都不标 + 重建 `.so`；行尾「未推送」小字 + 只数这一屏的脚注；REST 来源不标）
+ §7/§9 两处旧账对齐 + `CommitGraphSourceTest` +3 例、cargo +2 例（一次提交，故 +1）

- **202**：「文件历史」档落地（本地 `log_file` 优先 / REST `?path=` 兜底；浅克隆时的加深入口
与提交图共用运行器；REST 来源的行不可点）+ `available` 四档全开 + 提交图标题兜底文案资源化
+ `FileHistoryModelsTest` 9 例、`GitWorkbenchWiringTest` +1 例（一次提交，故 +1）

- **201**：本地 diff 页（工作区改动行 / 提交图提交行 → `diff_worktree` / `diff_commit`）
+ 引擎 `show_untracked_content`（未跟踪文件带内容 + 两段按下标对齐的 cargo 钉子）
+ 共享 `DiffLineRow`（从 BranchCompareScreen 抽出）+ 新全屏页登记
+ `LocalDiffModelsTest` 12 例、`GitWorkbenchWiringTest` +1 例（一次提交，故 +1）

- **200**：Git 模式阶段 4（前半）—— 引擎 `fetch_deepen`（unshallow，复用 clone 的进度 / 取消通道）
+ JNI 导出 + 重建 `.so` + 提交图**双来源**（本地 `log_graph` 优先、浅克隆排除、REST 兜底 + 分页键分家）
+ 面板「加深历史」出口（`TaskKind.DEEPEN` + 复用 clone 的进度弹窗，两个宿主各接一次）
+ `CommitGraphSourceTest` 11 例、`GitWorkbenchWiringTest` +2 例（一次提交，故 +1）

- **199**：Git 模式阶段 3（引擎那半）—— 五个本地只读接口（`log_graph` / `list_tags` / `log_file` /
`diff_worktree` / `diff_commit`）+ JNI 导出 + 重建 `.so`（`nm -D` 确认符号）+ 引用树档接上 tag
（annotated 全字段、轻量留空不编值）+ 删掉「按阶段接入」占位串（一次提交，故 +1）

- **198**：Git 工作台接线收口（两档接上分支管理出口 + 胶囊行改 FlowRow、设置列表加统筹说明；
「改动清单点开看文件」试过又退回并登记 —— 查看器只有远端来源）
+ 日志插桩（新锚点「Git工作台」：动作按 key、档位按枚举名、返回退档、两条进入、三档取数）
+ 标准回归插桩（`GitWorkbenchWiringTest` 5 例：面板内零 git 写操作、两宿主出口、进入必带
`openGitPanel`、锚点四入口、图形档取数留痕）（一次提交，故 +1）

- **197**：Git 模式阶段 2（前半）——「引用树」档（`GitRefsModels` 视图模型 + `GitRefsPanel` 只读列表，
本地 `local_branches` / `remote_branches`，tags 占位）+ 设置列表「进入」深链接
（`RepoDeepLink.openGitPanel`：隐式带代码页、直接落视图档、owner/repo 从 origin 反推）
+ 修掉三处账目不符（`GitPanelKind.Graph.available` 漏翻、代码/资源里的旧章节号、
§三 缺 195 与 §二 1.0.94 的箭头）（一次提交，故 +1）

- **196**：Git 模式阶段 1 落地（`CommitGraphModels` 解析 + 泳道布局、`CommitGraphPanel` 提交图档、
未提交虚节点、分档标签条）+ 文档收束（`git-mode-design.md` 成为唯一进度与设计文档，
`git-version-tree-design.md` 收敛成指针，落后决策丢弃）（一次提交，故 +1）

- **195**：Git 模式阶段 0 落地（面板三档 `GitPanelStage` + `PanelSwitcher` 框换框 + 「工作区」档）
+ 三轮设计决策落账（数据面三条 / 虚节点方案 A / 形态拍板不做全屏页 / D11 拆 merge 与 rebase /
缓存不另建）（一次提交，故 +1）

- **194**：分叉决策页文案修正（去掉「引导桌面」四处 + 两条重写；仓库在内部存储，承诺不可兑现）
+ 新增《仓库内 Git 模式》设计稿（IA 重定 / 四档视图 / 冲突解决 / 引擎缺口 8 项 / 六阶段；
`git-version-tree-design.md` 降为可视化子设计）（一次提交，故 +1）

- **193**：本地仓库搬到内部存储（外部存储那棵 FUSE 子树对 git 锁文件语义不兼容 ——
`.git/HEAD.lock`；`LocalRepos` 内部存储 + 启动一次性搬迁 `migrateFromExternal`）
+ clone 锁文件失败现场取证（`clear_stale_locks`，清单为空 = 文件系统假象）
（一次提交，故 +1）

- **192**：拉取仓库的进度弹窗（引擎侧进度快照 + `nativeGitCloneProgress` / `nativeGitCloneCancel`、
模态弹窗、可取消、失败停在原地给原因与重试）+ clone 目标目录预检与失败清场（含 `.git` 拒绝、
半成品删除）+ 失败原因截断 120 → 300（`CloneErrorDiagnosticsTest`）（一次提交，故 +1）

- **191**：沉浸式翻译判定引擎 —— 一致即跳过（译后一致校验 + 判定缓存，不再插与原文逐字相同的卡片）
+ 混排段落匹配性翻译（只翻段内片段、按「片段 → 译文」配对展示，`TranslateDecision.kt` 新文件）
+ 混排使用规则进设置页（只翻片段 / 整段翻 / 不翻，`translate.matchPolicy`）
+ 协议元素细分（`""` 判定跳过 vs `null` 失败，页面不再把「跳过」误报成「翻译失败」）
（一次提交，故 +1）

- **190**：项目声明改为 MIT —— 新增 `LICENSE`（MIT 全文）与 `THIRD-PARTY-NOTICES.md`
（非自研内容分「vendored 文件 / 构建依赖」两类逐条声明来源；其中 Sora Editor 为 LGPL-2.1、
libgit2 为 GPL-2.0 + 链接例外，是仅有的两处非 MIT，合规姿势与取证口径一并写下）；
README「许可证」补齐；关于页新增「开源协议 / 第三方声明」两个入口（一次提交，故 +1）

- **189**：设置页行尾控件贴右（`weight(1f, fill = false)` 让主轴盒子缩到文字宽度、空白留行尾 ——
四处改 `weight(1f)`）+ 消息页显示模式单一真源（两个入口各持一份 `remember`，导致「选了平铺仍按仓库分组」；
新增 `NotifLayoutRuntime`，`MainActivity` 在建 Content 前 init；分类过滤收成纯函数 `notifCategoryBase`，
`NotificationCategoryTest` 6 例）+「已完成」新增「丢弃」与左滑丢弃（`NotifDiscard`：远端不动、归档保留、
四个分类都消失、5 秒可撤销）+ 英文模式翻译收口（枚举与参数默认值里的写死中文全量改走资源，
`I18nUiTextTest` 4 例；中英 1432/1432）（一次提交，故 +1）

- **188**：修消息列表「已读」常驻透出 —— `SwipeToDismissBox` 的滑动提示画在内容**之下**，
而 `NotificationRow` 的底色是 `Color.Transparent`（前一轮「未读不铺底」把原本挡着的底色
一并去掉），于是「✓ 已读」常驻透出来、与标题和图标叠在一起。在选中色之前先铺一层不透明的
页面底色：视觉不变，把提示挡回内容下面。顺带核过三个可能露出下层的口子 ——
FLAT 行间无间隙、分组那 2dp 间距在滑动容器之外、按压缩放 0.985（约 1dp），都不成立
（一次提交，故 +1）

- **187**：界面语言体系落地 —— 中英双语（默认 `zh-Hans` + `values-en/`，覆盖率 **100%**）
+ 语言切换页（`LocaleManager`，API 33+；切换靠 `configChanges` 不重建 Activity，导航与取数状态不丢）
+ 硬编码中文全量资源化（`:app` 1384 / `:downloader` 27 / `:imageviewer` 6 条，后者从零建 `res/`）。
`LocalizedText` 统一承载「资源 ID + 参数 + 嵌套 + 复数（`@PluralsRes` 工厂入口）」；
`Feedback` 修掉「用文案猜语气」的静默错色（顺带修好一条**中文下就已错色**的
`state_default_branch_changed`）；中文侧 `issue` → 「讨论」21 条，保留 GitHub 权限名与搜索语法。
`StateLabelTest` 3 例、`AppLanguageTest` 6 例，`NotificationModelsTest` 的相对时间断言改钉
`res` + `quantity` + `args`（一次提交，故 +1）

- **186**：修「添加账号」返回落点 —— 整屏接管会销毁 `MainScreen` 子树、导航状态全丢，
新增 `MainNavMemory` 寄存并**消费一次**恢复（所在 Tab / 是否在个人页 / 子页名）。
`MainNavMemoryTest` 8 例（一次提交，故 +1）

- **185**：「添加账号」第四次 —— 不再假设「状态变了根布局就会重渲染」，改由**状态机换页**：
`LoginState` 新增 `AddAccountWelcome`，状态一变 `PageSwitcher` 必然换页；根布局那套条件
替换整屏整段删除。顺带修「新增流程里从介绍页返回会掉到未登录欢迎页」（`loginBackTarget`
加 `addingAccount` 入参）。`KeyLoginTest` 补一例（一次提交，故 +1）

- **184**：「添加账号」第三次仍无响应 —— 诊断证明「标记置上了但根布局没重组」，
改用已验证会重组的通道（`LoginViewModel.addingAccount` 转发，根布局收集它）；
诊断加厚到三处；`AddAccountFlowTest` 补两条源码级断言钉住这条通道
（一次提交，故 +1）

- **183**：「添加账号」仍无响应 —— `PageSwitcher`（`AnimatedContent`）的 `contentKey`
取 `state::class`，而新增流程中 state 仍是 `LoggedIn`、key 没变，内容不重放。
改为在 `PageSwitcher` **之前**直接渲染欢迎页并 return；补两句只在值变化时记录的诊断日志
（根布局有没有读到标记 / 标记有没有被置上）（一次提交，故 +1）

- **182**：修「添加账号没反应」—— 1.0.79 在账号页挂的 `onDispose { finish() }` 与
「登录界面接管整屏」结构互斥（主界面一撤就 dispose，标记当场被清），改用兜底过期
`dropIfStale`（2 分钟）；状态徽标检查时不再改变布局（固定转圈槽位），徽标行可横滚；
新增流程起止各记一行日志。`AddAccountFlowTest` 7 → 12 例（一次提交，故 +1）

- **181**：「添加账号」改子流程（`AddAccountFlow`），不再接 `onLogout` —— 修「点添加账号
回不去账号页」（欢迎页不拦返回）与「当前账号凭据被误删」。三条收尾路径：登录成功 /
欢迎页返回 / 离开账号页。`planUpsert` 补「首登态夺权、刷新态不夺权」规则。
`AddAccountFlowTest` 7 例，`AccountStoreIdentityTest` 24 → 29 例（一次提交，故 +1）

- **180**：账号身份加「登录方式」维度 —— 密钥登录不再伪覆盖 OAuth 记录（两种方式可共存）；
`add` 不再重置 `lastCheck`/`status`（启动检查的结果到设置页就作废、必然重探的根因）；
老记录 `UNKNOWN` 走两轮匹配（精确优先）；账号 id 避让。`AccountStoreIdentityTest` 24 例
（一次提交，故 +1）

- **179**：账号探测补「为什么失效」—— 独立 `HEAD /` 探针读
`GitHub-Authentication-Token-Expiration`（响应头此前被整条链路丢掉），产出
「已过期 / 未到期 / 可能被吊销」三态白话；进账号页的重探加 5 分钟最小间隔
（结论不再每次重报）；日志补 host + token 指纹 + 探测时刻。`AccountChecksTest` 19 例
（一次提交，故 +1）

- **178**：消息列表重绘 —— CI 通知折叠（`collapseCiRuns`，口径照抄动态页 `collapsePushes`）
+ 卡片盒改行形态 + 原因标签只留高信号 + `TintRole.textColor()`。
折叠行代表 N 条，所有写远端路径（已读 / 完成 / 静音 / 复制链接 / 全部已读）都要打散成
`allIds`，回滚一律整行。新增 `NotificationCiFoldTest` 22 例，
`NotificationBulkRollbackTest` 6 → 10，`ThemeContrastTest` 5 → 8（一次提交，故 +1）

- **177**：产物不再打包 —— `actions/upload-artifact` `@v4` → **`@v7` + `archive: false`**
（GitHub 2026-02-26 上线；v7 之前一律 zip），publish 侧 `download-artifact` `@v4` → **`@v8`**，
下载 pattern 改 `*`。App 侧跟着改：不再给产物拼 `.zip` 后缀；`extractSingleApk` 两种形态都认
（裸 APK 靠根目录 `AndroidManifest.xml` 判定，否则按「装着唯一 APK 的 zip」解出）。
更正 1.0.74 里「产物下载永远是 zip」的错误结论。`ArtifactInstallTest` 11 → 13
（一次提交，故 +1）

- **176**：「刚发布的版本在 App 里看不到附件」—— 补两条断点。①App 读的列表接口对刚发布的
release 会返回空 `assets`（**当时误记为「窗口约 1.5~2.6 小时」，实为 GitHub 多副本数据不一致，
见 §二 1.0.74 的更正说明**；单体接口与网页始终正确），改在报空时回源单体
接口补齐（`releasesNeedingAssetBackfill`，只挑空的最多 3 条）；②CI 产物原本下载的是 zip 而
App 无法解压（三个模块 `ZipFile` 零命中），产物拆成「一个 APK 一个 artifact」+ 保留期 30 天 +
`if-no-files-found: error`，App 侧新增解压安装（只在恰好一个 APK 时动手，两个以上不猜，
zip-slip 靠不采纳条目路径天然不成立）。新增 17 例钉子（`ReleaseAssetBackfillTest` 6 +
`ArtifactInstallTest` 11）（一次提交，故 +1）

- **175**：首页 / 个人页三 Tab / 设置页的描边改为纯黑（**仅浅色**）—— 新增 `Primer.BorderEmphasis`
角色（浅 `#000000` / 深 `#30363D`）承接 17 处引用（首页 4 / 个人页 11 / 设置页 2，设置页原为 `Gray200`）；
`Primer.BorderControl` 浅色 `#8B8E99`→`#000000`（深色仍 `#6E7681`）；**深色板逐位未变**
（纯黑压深色底约 1.1:1 会消失）；文档追平三处（settings-design §九/§十三/§十四末、ui-design 边界说明、
原型「落地偏离」）；未新增钉子（`SettingsSpecTest` 的「无写死色值」已覆盖，描边取值目前无自动化守卫）
（一次提交，故 +1）

- **174**：文档按代码纠偏（35 处断言 / 11 处悬空引用 / 6 处幽灵路径）+ 根 README 瘦身 417→110 行、
迁出三份新规格；决策页与仓库页的演示数据换真值（PR 一条龙真提交、合并入口接线、预检与文案诚实化、
敏感扫描不可用改为拦下）；私有仓库 scope 探测 + 失败卡三出路 + 仓库级凭据（独立 prefs、排除备份、
设置页仅 PAT 模式）；日志导出包补 `report.md` 索引与锚点词典；新增 9 个测试类、修掉一个 34.9% 失败率的
flaky 断言（一次提交，故 +1）

- **173**：修日志页闪退 —— LazyColumn 的 key 用了 `时间戳 + 文案`（同毫秒同文案即撞车 ⇒ `IllegalArgumentException: Key … was already used`，自 1.0.42 起），改用 `LogEntry.seq`（进程内单调递增）（一次提交，故 +1）

- **172**：系统返回键的消费改成「默认」—— `PageSwitcher(onBack = …)` 必填 + 每格自动注册兜底，宿主一条穷尽 `when`（仓库页 15 个分支收成 1 个函数，顺带补上漏登记的网页登录页）（一次提交，故 +1）

- **171**：系统栏内边距审计 —— 补上 `JobLogScreen`（唯一漏掉的全屏页）+ 清掉两处误导性的 unused import + `SystemBarInsetsTest` 把「全屏页必须消费系统栏」钉成规则（一次提交，故 +1）

- **170**：修「重进已渲染过的仓库页会闪」—— 首帧快照 `RepoOverviewMemory`（数据本来就全命中，缺的是首帧有没有内容）+ 参与者头像走统一 `Avatar`（首帧同步直出，不再「蓝底→真图」）+ 启动标记改成进程级闸门（`resumeTick == 1` 拦不住页面重建）（一次提交，故 +1）

- **169**：`/user/events` 是 404（端点不存在）⇒ 事件源只留 `/users/{login}/events` 一条腿 + 修 1.0.65 自己引入的假启动标记（首页标记门控在 `resumeTick == 1`）+ WebView 首次创建计时可归因（一次提交，故 +1）

- **168**：修仓库页「一次进入跑三遍」（加载 effect 的键带了分支 ⇒ 数据发 3 次、骨架闪 3 次）+ 关系态先直出再复核（判定冷启 ~800ms 期间按钮不再空着）（一次提交，故 +1）

- **167**：修「失败留痕是死代码」（refresh 吞 ERROR → `?: break` 静默）+ 个人主页取数随页面取消（`refreshDetached`）+ 清扫不再删「刚过期」的行（`STALE_GRACE_MS`）+ 自述文件活过 LazyColumn 回收（`ReadmeViewHolder`）+ 启动段可归因（`LogManager` 落盘边界 + 7 个阶段标记 + 脚本 `^启动` 桶）（一次提交，故 +1）

- **166**：修「正在跑的工作流被判失败」（org.json 的 "null" 伪值：解析归一 + 判定改白名单 + 多状态显示）（一次提交，故 +1）

- **165**：日志页导出改成「打包 zip → Download/Branchbase → 系统分享」（含权限与失败弹窗）（一次提交，故 +1）

- **164**：修仓库页闪现性重建（默认分支未知时不再猜 main 取数）+ 头像首帧同步直出（进程内解码缓存）（一次提交，故 +1）

- **163**：账号探测防误判（只信 GitHub 形状的 401/403 + 复核一次 + 成功证据交叉验证）+ 原始响应入日志（一次提交，故 +1）

- **162**：设备档案进日志（机型 / 刷新率 / 动画缩放 / 不保留活动 / 省电模式 / debuggable）（一次提交，故 +1）

- **161**：翻译缓存键补变体维度（后端 / 模型 / 网关 / 占位符保护）+ 长度前缀防撞键 + 命中率可观测（一次提交，故 +1）

- **160**：修缓存键带秒级时间戳（日历永远 miss）与「失败源不留痕」（每次先等一次死请求）（一次提交，故 +1）

- **159**：`TabSwitcher` 改保活（切 Tab 零重建）+ `rememberPageResumeTick` 重新校验（一次提交，故 +1）

- **158**：本地缓存加进程内 L1（`MemoryCache`）+ 读路径不再写库 + 四种命中结果可观测（一次提交，故 +1）

- **157**：骨架 → 内容的替换收口成 `PlaceholderSwap`（延迟现身 + 骨架先退 / 内容再进 + 尺寸动画）（一次提交，故 +1）

- **156**：页面切换去抖（曲线换成两端零速 S 曲线 + 只让一页动 + 起播门控）+ 重页过渡台账 + 帧率基线设施（一次提交，故 +1）

- **155**：新增 `CrossfadeLayoutTest`（Crossfade 的 lambda 体必须是 Column）+ 统一活动区形状（一次提交，故 +1）

- **154**：修 Crossfade（Box）多子元素互叠导致的动态页错版（三处各套一层 Column）（一次提交，故 +1）

- **153**：修概览三卡因包进 Crossfade 而失去 weight 撑满的静默版式回退（一次提交，故 +1）

- **152**：修 events 接口顺序不可信导致的乱序显示与折叠被切段（解析出口 + 分页拼接后按时间倒序）（一次提交，故 +1）

- **151**：动态页「最近活动」接真 + 连续推送折叠 + 加载态收敛为分区骨架就地填充（一次提交，故 +1）

- **150**：个人主页三处骨架屏（热门仓库区 / 仓库页 / 动态页）（一次提交，故 +1）

- **149**：远端可达性判定完善（共享连接池可丢弃 + VPN 接入 / 断开与换网跃迁重探）（一次提交，故 +1）

- **148**：README 高度上限 20k→200k（长文被截断的修复）（一次提交，故 +1）

- **147**：自述文件拆分（README 1154→405 行，三篇入库）+ 版本注释收敛成 VERSION-NOTES.md（一次提交，故 +1）

- **146**：设置页账户卡头像改走统一 Avatar（真实图标 + 圆形裁切）+ 账号头像地址回落会话（一次提交，故 +1）
- **145**：星标/关注/复刻三按钮的判定规则 + 网页会话通道（Custom 通知）（一次提交，故 +1）
- **144**：旧版日志兼容清理 + 译文标题插入 / 语言切换行跳过（一次发布，故 +1）
- **143**：慢帧开关（通道默认值）+ 日志按天轮转 + 设置页/日志页首帧惰性化（一次发布，故 +1）
- **142**：慢帧守望（帧级定位）+ 日志追加写修复 + 设置行图标居中（一次发布，故 +1）
- **141**：发布页重排（694→360dp）+ 附件导入落盘/上传资产（一次提交，故 +1）
- **140**：设计文档重组：/docs/ 入库、/design/ 只放草图 + 补回丢失的 html-parser-design（一次提交，故 +1）
- **139**：分支同步入口收进 ⋮ 气泡 + 模式按预览结论禁用（一次提交，故 +1）
- **138**：工作流通知深链到具体 run（一次提交，故 +1）
- **137**：左右滑已读（一次提交，故 +1）
- **136**：长按状态机接线修复 + 批量失败回滚范围修正（一次提交，故 +1）
- **135**：消息卡片信息顺序对齐 DioHub（一次提交，故 +1）
- **134**：发布（Releases）三档性质与三个页面重绘（一次提交，故 +1）
- **133**：常态图标去灰（一次提交，故 +1）
- **132**：运行详情卡片流重绘（一次提交，故 +1）
- **131**：运行中改为轮询状态 + 定稿抓日志 + 回前台对齐（一次提交，故 +1）
- **130**：补 dangerText + 修回 5 处对比度回退（一次提交，故 +1）
- **129**：主题彻底收敛（A+B+C 全量收角色 + 两道源码级钉子）（一次提交，故 +1）

