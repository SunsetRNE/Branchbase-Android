<!-- 归档自 `version.properties` 的注释块（2026-12-14 压缩该文件时搬出，逐字未改、含行首的 `# `）。
     现行规则见 `docs/specs/VERSION-NOTES.md` §一；逐版流水见其 §三（540 → 424）。
     本块是当时写在 `version.properties` 里的「逐版一句话」，比 §三 的流水更口语，含跳号原因（450 空号等）。 -->
# 归档 · `version.properties` 里的逐版注记 540 → 451

> 搬出原因：`version.properties` 的文件头写着「**这个文件只有下面两个值**」，注释里却攒了 159 行逐版注记
> （22,184 B / 176 行）。2026-12-14 搬到这里后，该文件只剩两个值与指路注释。
> 之后的逐版记录只写 [`docs/specs/VERSION-NOTES.md`](../specs/VERSION-NOTES.md) §三，**不要再往 `version.properties` 里堆注释**。

```properties
# 451 是并发会话的版本规则重梳（它把 450 留给 B4c1）；版本码只涨不退，所以 B4c1 取 452、
# 450 成空号（原因见 VERSION-NOTES §三 452）；B4c2 顺延取 453；B5a 取 454；B5b 取 455；B5c 取 456；
# B6a 取 457。B6 按用户 2026-12-05 的授权由本会话自行拆成 B6a–B6e（458–461），B7 顺延到 462。
# B7 按本会话的授权拆成 B7a–B7c：462 = B7a（模块不再向壳要它自己已经有的东西 + 模块内删重复）、
# 463 = B7b（`ui/theme/morph/` 搬进 `:ui-kit` + 收回 `toggleIcon` 插槽）、464 = B7c（包名收敛）。
# 本单（B7c）取 464 —— B7 三单到此收尾，之后才谈 `:appLite`。
# 465 = 底栏全局统一为悬浮形态（实心悬浮胶囊 + 凸起滑块包裹选中项；三处整宽栏删除；宽距按真机反馈
# 从 96/120 收到 72/96、滑块 56 → 48）—— B7c 之后的下一单，原计划的 `:appLite` 顺延到 467（466 已被本会话的清理单占用）。
# 466 = 删掉 §4.1 的零调用方接口（`BrowseContracts` 整文件 / 5 个公开类型）—— 465 被并发会话的
# 底栏统一占走，本单按「撞号取更大的」取 466；`:appLite` 顺延到 467。
# 467 = 正文页鉴权委派自我递归：`ReadmeShell.kt` 的 `AppBrowseServices.authorizationFor` 改成限定名
# `com.branchbase.core.authorizationFor(...)` + 行为钉子 / 自我委派拦截（448 引入，VC 464 真机 StackOverflowError）。
# 468 = TLS 证书初始化三态 + 保留 libgit2 原文 + GitHub 中间证书显式回退（`init_ssl_certs` 返回
# `CertStoreState`；Android no-stdio 降级为 callback-only；`sectigo-e36.pem` 接成显式回退）。
# 469 = v2.0.2 发版准备（versionName 2.0.1 → 2.0.2；把 v2.0.1 之后 425–468 的 beta 线收束为正式版；
# 只改版本与文档，无 Kotlin / Rust 源码变化）。
# 470 = v2.0.2 正式包真机复验记录（TLS 三态 + clone + push + 正文页）；只改文档，无源码变化。
# 471 = 排单与计划回写（PLAN 头 / §二.3 补 467–470；冷启动四项与搜索预填登记在本地排单）；只改文档。
# 472 = 设计原型与核验件收编（design/ 四套 + prototypes + review 70 条 + 模块化文档；video 只收报告）；只改文档。
# 473 = baseline 悬空规则 + 卫生三件（skill 口径 / tools / KDoc 与未使用 import）；无业务行为变化。
# 474 = 冷启动 A/B：应用级夜间模式（启动窗口按 App 档位）+ 交接帧品牌名遮罩不再覆盖图标。
# 475 = 冷启动 C/D：欢迎页→主界面首跳瞬切；首页首轮取数用骨架，不再写假空态；搜索页支持预填。
# 476 = 475 真机复验后的三处修复：「待我审查」改搜 PR（SearchType.PULLS）；取数失败不再冒充空态
#       （homeListStateOf + 失败行）；首页搜索条进空搜索页（startNewSession + freshEntry，预填不落盘）。
# 477 = 首页重设计落地：大标题 + 整行搜索 + 待处理条目（三路合并取前 3，其余收成一行）+ 我的工作三行 +
#       本机两行（单独一块）+ 常用仓库清单；删问候语与最近活动；模块删活动模型 / 解析 / 行卡（零调用方）。
# 478 = 消息守护模块 MessageGuardian（消息首屏取数的唯一入口）：口径只看预加载开关 / 窗口成功 45s 失败 5s /
#       401 按账号单飞续期后重试一次 / 回源失败用过期缓存兜底 / 九种结局各一行日志；NotificationPrefetcher 删除。
# 479 = 守护的缺口 + 消息欠账：首页另两路（待我审查 / 分配给我）接进 MessageGuardian（fetchSearch，同口径的
#       401 自愈 / 过期兜底 / 结局日志；「重试」传 force 真的回源、仍兜底 —— 与通知那一路同口径）；凭据不全的早退也记一行；
#       消息页失败态走查四修（手动刷新失败给提示 / 200 日志只在真回源时打 / 分页失败不收 footer /
#       三个加载指示器 finally 复位）+ 删掉已无人读的 home:unread 失效。
# 480 = 三段式侧边工作栏的设计与规格（代码未落地）：翻译悬浮球与 Git 贴底抽屉都重绘为 ① 握柄段 / ② 组件段 /
#       ③ 动作段；六条裁决（覆盖 / 组件页宽 max(268, min(360, 屏宽×2/3)) / Git 本轮就换载体 / 容器共用放 :ui-kit /
#       动作段改 拉取·推送·提交·更多 / 停靠默认右）；新增 side-rail-design.md、design/side-rail/index.html、
#       review/side-rail-interaction-audit-2026-12-07.md；无源码改动。
# 485 = 484 第二版真机复验的修复：侧轨返回键优先级 —— 根层改用 InterceptingBackHandler（启用那一刻才注册），
#       484 的「把 PageBackHandler 挪到 content() 之后组合」真机证明无效（根层在启动那一帧就组合完了）。
# 484 = 侧轨重设计（用户判 481 / 482「设计上的失败」后的七条裁决）：两区 + 居中握柄、点按逐档退、版式砍小、
#       功能固定色 + 全轨图标唯一、功能关掉置灰不消失、状态牌 + 浮层；组件页内容的 M3 化原定 485，
#       因 485 被返回键修复占用而顺延到 486。
# 486 = 组件页内容 M3 化（用户裁决范围：翻译侧 + Git 两处点名缺陷，Git 四档面板不动）：翻译组件页的行换 M3 ListItem、
#       分段换单选 SegmentedButton、进度换 LinearProgressIndicator、开关轨道色与设置页同一份、操作行加 TintChip、
#       状态行进错误态；CardSegments 全局改命中区 30 → 48 dp + 选中文字走 Primer.Gray000；
#       Git 改名弹窗提示文字改 SuccessText / DangerText；真机未验。
# 487 = 486 真机走查后的修正：数据页的键值行退回紧凑 Row（ListItem 的 16dp 左右内边距 + trailing 前 16dp 间距
#       把「名称 + 值」两段挤到省略，「服务：MyMemory（免费）」变成「服务：MyM…」）；
#       状态 / 开关 / 操作三类行仍是 M3 ListItem。
# 488 = 风格 skill `branchbase-style` 落地 + 色板收口：深色危险按钮底 `Color(0xFFDA3633)` 收进色板
#       （新角色 `dangerEmphasis`，浅 #D73A49 / 深 #DA3633，白字两套都 ≥ 4.6；此前深色 Red500 上压白字只有 3.37）；
#       `ThemeConvergenceTest` 补「色板外写死色值」白名单、`ThemeContrastTest` 补两条；ui-design.md §2 更正
#       「原始日志卡固定深色」（日志页 2.0.0 已重写）。
# 489 = 文档欠账收口 + TintRole 对比度钉子落地：.gitignore 忽略三个第三方参考素材目录（7.2 MB）；
#       docs/README.md §五 补 9 行索引；ui-design.md §2 的「约 30 处 Red500」更正为 23 处；
#       TintRole.kt 引用多年的 TintRoleContrastTest 补成真的（两个 when 覆盖全部角色 / textColor 压 canvas ≥ 4.5 /
#       color 压 canvas ≥ 3.0，浅深两套），并按可复算口径重列 KDoc 数字 —— 新发现浅色下 LINK 4.38 / SUCCESS 4.30 /
#       NEUTRAL_SUBTLE 4.39 压自己 12% 底低于 4.5，待裁决。
# 490 = 侧轨本体容器圆角按停靠边镜像（贴屏幕边一侧直角、朝正文一侧上下两角 14 dp；新增 `SideRailShapeTest` 两条）。
# 491 = 规格同步：side-rail-design.md 补上 490 的本体容器圆角（§2.7 / §2.5 / §6.2.1 ⑥ / §6.3）；只改文档。
# 492 = 「更多」浮层：贴侧轨内侧、底对齐让位线、无大白底、带底色图标牌（Material DropdownMenu 会把 ③ 段与握柄全盖住）；
#       开合状态上提到宿主，返回键先收浮层再退侧轨；SideRailWiringTest 改 1 条 + 新增 4 条；真机已验（停右 / 停左镜像）。
# 493 = 消息页顶栏收成一行：筛选 / 刷新 / 已读压成纯图标按钮挪到右上角（长按出气泡提示、点击做动作或召唤抽屉）、
#       消息数量提示与底栏角标改圆（1~2 位正圆、`99+` 胶囊，数字按墨迹居中）、计数做图标右上角角标；
#       新增 :ui-kit 的 RoundCountBadge / HintTooltip 与 NotificationHeaderWiringTest 9 条 / RoundCountBadgeTest 4 条；真机已验。
# 495 = 仓库页顶栏：通栏白底砍掉，返回与仓库名各自做成浮层小卡（仓库名只显示仓库名、暂不可点）；
#       顶栏的分支切换与刷新挪进侧轨 ③ 动作段（刷新接管「先清缓存再重载」的原语义，「更多」里的刷新条目删除），
#       动作位上限 4 → 6；真机截图发现「刷新」与翻译宿主「重试」图标撞脸 → 改 Filled.Sync；
#       新增 RepoTopBarTest 3 条；真机已验（浅色 + 深色）。文档里先写的「488」已被并发会话占用，按撞号取更大的改为 495。
# 496 = 落地页重设计（「撞色模块」：首屏五渠道色块并排 + 模块化网格，英文优先 / 中文切换，删 site/fluid.js）
#       + pages.yml 部署前「等产物可见」（gh api 轮询 30 × 2 秒，认纯数字 id，补 actions: read）；
#       无 Kotlin / Rust 源码变化。
# 497 = v2.1.0 发版准备（versionName 2.0.2 → 2.1.0，用户 2026-12-08 裁决按次版本发；把 v2.0.2 之后的
#       470–496 收束为正式版；只改版本与文档，无 Kotlin / Rust 源码变化）。
# 498 = 仓库列表搬到主 Tab（主底栏新增「仓库」Tab：首页 / 仓库 / 消息；数据 = 当前登录账号 /user/repos）
#       + 「设置 → 默认行为管理」新增落点开关「主 Tab 显示仓库列表」（默认开；关掉恢复原状：列表回个人页）。
#       列表本体由个人页与主界面共用（ui/profile/MyReposTab.kt）；两处底栏读同一份 ReposTabRuntime。
# 499 = 提交模式引导页重绘为登录页的入口卡（ui/auth/CommitModeGuide.kt：三档各一张 LoginEntryCard，
#       牌色与提交模式页徽标同源）+ 标题 22sp 居中 + 删「确定」点卡片即生效、底部只留文字按钮「跳过」；
#       versionName 2.1.0 → 2.1.2（用户 2026-12-08 指定直接取 2.1.2，2.1.1 空号）。真机已验。
# 500 = 全 App 顶栏收口成一种写法（返回小卡 + 标题小卡）：真源收进 :ui-kit 的 PageHeaderCards，
#       落地 25 处（三个顶栏函数 + RepoHeaderCards + 约 16 处手抄行 + 主界面三格 + 形态不同的四类）；
#       :imageviewer 因此新增 :ui-kit 依赖。首页大标题降级为标题小卡。真机已验（浅色 9 页 + 深色 2 页）。
# 501 = 首页整行搜索随内容上抬收进顶栏：折叠量由手势位移 1:1 驱动（行程 58dp = 10dp 顶距 + 48dp 卡高），
#       收起态是顶栏那一行里的 32dp 小搜索卡（吃满「首页」小卡与头像之间的空位）；
#       PageHeaderCards 新增可选 center 槽（空槽 0×0，其余顶栏不变）。真机已验（两版）。
# 502 = 主界面「仓库」Tab 的搜索行随内容上抬收进顶栏，过程中同一组节点连续形变到与「仓库」标题卡平齐：
#       折叠量由手势位移 1:1 驱动（行程 46dp = 顶栏实测高 48dp + 6dp − 8dp）；只插值搜索卡左边距（14dp → 标题卡右缘 + 8dp）、
#       右边距（14dp → 12dp）、卡距（6dp → 8dp）与纵向位置，卡高 / 圆角 / 阴影不变（自绘 Layout，滚动零重组）。
#       整行不占 center 槽（展开态比槽宽）、画在顶栏之上，收起态左边距按 PageHeaderCards 新增的可选 onTitleWidth 算；
#       顶栏由 ProfileRepositories 的新 header 槽来画。个人页那一格行程为 0。真机已验（用户「符合预期」）。
# 503 = 规格索引补一行：features-design.md 新增 §10「主界面「仓库」Tab」（共用列表本体 + 落点开关、形变口径指向 ui-design.md §3 / §4）；
#       只改文档，无源码变化。
# 504 = 长按提示气泡自适应 + 移到根层宿主：气泡由 `BubbleHost` 画（MainActivity 包在 SideRailHost 外面），
#       落位走 bubbleSide / bubbleX / bubbleY 三个纯函数（上方放不下翻下方 / 横向夹进窗口 / 纵向夹回窗口），
#       尺寸不再被锚点 34dp 夹住；宿主缺失、跨窗口、提示比窗口宽都当场报错。
#       新增 :ui-kit 的 BubblePlacementTest 7 条；NotificationHeaderWiringTest 改 2 条。
# 505 = 消息页筛选重设计：顶栏扩展常驻槽（横轨）+ 三段抽屉（上段分类 / 下段参数 / 呈现）；三个自带判定的列表
#       （PR 列表 / 订阅通知 / 被分派给我的议题）作为第 0 条轴与抽屉参数叠加；真机（360×792dp）量出并修掉
#       展开方向反了、轨道按钮 ↔ 筛选多 8dp、360dp 上「已完成」胶囊换行三处。新增 NotificationListTest 5 条。
# 506 = 图标清单同步：505 把「存为视图」入口移走后 Filled.Bookmark 失去最后一个引用（CI 的 BranchbaseIconsInventoryTest 拦住），
#       用 tools/icons/generate.py 重新生成 BranchbaseIcons.kt（116 → 115 个）并同步 inventory / expectedNodes / 冻结数。
# 507 = 扩展常驻槽补上「过往 Issue」与「存为待办任务」：抽屉右上角书签按钮把当前手动参数存成任务（轨道上是名字首字的
#       文字牌，长按出改名 / 删除）；「过往 Issue」应用后主列表直接列出归档的 Issue / PR（打开 / 恢复未读）。
#       钉子：NotificationListTest +1、图标清单回到 116 个、ImeInsetsTest 的输入框文件清单 +1。
#       真机复验发现轨道一展开图标闪一下就整条空白（渐隐写在 horizontalScroll 里面 + 两端端点色写反，505 放得下所以从未触发），
#       已修并新增 NotifListRailFadeTest 3 条；轨道名由「过往讨论」改成「过往 Issue」。
# 508 = 消息权威源 M1：引擎侧响应头透出与条件请求 —— 新增 nativeGetJsonWithMeta（JSON 信封：状态码 / body / 十个响应头白名单 / 稳定码；
#       304 是正常结局，不再被折成 HTTP_304 错误），老导出一个字节未改、不改任何调用点；:core-json 信封解析 + RustBridge.getJsonWithMeta
#       （老 .so 缺符号 → null）+ search_cache 3→4 加 etag / lastModified 两列（显式迁移，不清库）。
#       规格见 docs/specs/messages-module-design.md 与 docs/specs/github-api-ports.md；真机未验（本机不能编 .so）。
# 510 = 消息权威源 M3：搬逻辑层 —— 守护 / 快照 / 模型 / 本地状态（已读·丢弃·归档）/ 富化 / 预览搬进 `:messages`，IO 改端口注入；
#       展示类型换成模块内枚举 key 由壳映射（用户裁决，模块仍无 Compose）；壳留同名薄封装让页面调用点零改动。
# 509 = 消息权威源 M2：`:messages` 模块骨架 —— include + build.gradle.kts + 规格 §2 的六个端口接口与数据类
#       （MessageHttp / MessageRemoteWrites / MessageCache / MessageSession / MessagePrefs / MessageEnv）+ MessageSources 空实现
#       （零业务方法，不预先发明没有调用方的 API）+ 壳装配 app/src/main/java/com/branchbase/messages/MessageShell.kt；
#       :app 行为零变化（不接任何页面、不改任何现有调用点）。顺带修掉 M1 落在 :core-json 的 4 处裸 optString
#       （JsonNullConventionTest 扫到的红灯）。新增 :messages 的 MessagePortsTest 4 条 + MessageModuleBoundaryTest 3 条。
# 511 = 消息权威源 M4：安全告警取数 / run 解析 / 四种写操作搬进 :messages（401 自愈与消息守护日志对六类数据源都成立）。
# 512 = 消息权威源 M5：重试强化 + 能力字段 —— 403/429 限流退避（全读路，用户 2026-12-12 裁决）/ 5xx 有限重试（仅幂等 GET）/
#       304 条件请求与缓存续期 / 按 key 单飞 / 轮询间隔 / MessageCapabilities（按账号降级与恢复）。
# 513 = 消息权威源 M6：UI 搬入 —— 三件页面 / 六个 UI 枚举 / NotifFilterStore 进 :messages（模块第一次带 Compose 与自己的 res）；
#       161 个键分 114 独占（进模块 res）/ 47 共享（key + 壳 NotifTextShell.kt 一处映射）；壳留页面薄封装 NotificationScreenShell.kt。
# 514 = 消息权威源 M6 后清理：删掉五个零调用方的壳薄封装（NotifStateFacade / NotifReviewFacade / NotifMutationFacade /
#       NotificationPreviewFacade / WorkflowRunFacade）；模块侧一个字没改，键名与落库口径未动。
# 515 = 代码页「在当前目录新建」：本地工作树里建文件 / 文件夹（入口在顶栏右缘，与返回卡同一套浮层小卡）；
#       空文件夹默认不上传，提交页与「提交」出口如实提示；弹窗按用户参考图简化为「名字 + 底部两枚动作」。
# 516 = 消息页图标角标中心压在牌的角上：原先写死 (22 − 14) / 2 = 4dp 往牌里缩了 3dp（与图标滑块连成「对话气泡」），
#       改为 TopEnd 对齐后往外挪角标自己的半径。
# 517 = 圆形计数徽标的数字不再被裁：行高不再继承 LocalTextStyle 的 24sp，文字按自然尺寸量（unbounded）。
# 518 = 丢弃同步到 GitHub：撤销窗口结束后把 thread 标记为 done（不可逆，所以不在丢弃当下写）；失败不回滚本地隐藏。
# 519 = 筛选角标改报当前筛选下的结果条数（listRows.size，含搜索词）；原先报的是生效的筛选维度数。
# 520 = v2.1.3 发版准备：versionName 2.1.2 → 2.1.3（用户 2026-12-12 裁决「按正式版 2.1.3 推送」）；只改版本与文档。
# 521 = 仓库概览贡献者 / 语言默认各 5 条（语言其余条目原地展开）+ 自述文件挂回窗口白屏复发修复；
#       versionName 2.1.3 → 2.1.4（用户 2026-12-12 裁决「版本号 2.1.4、测试版推送」）。真机已验。
# 522 = 八种语言界面语料落地（fr / es / ru / ar / ja / ko / id / zh-Hant，5 个模块各 100% 覆盖，
#       AGP 自动生成的 locale 清单实测 10 个）+ README 互引语料仓库 SunsetRNE/Branchbase-i18n；
#       versionName 2.1.4 → 2.1.5（用户 2026-12-12 裁决「以正式版 2.1.5 版本发布」）。无 Kotlin / Rust 源码改动。
# 523 = 轨道新增「待我审查 PR」列表（收件箱里现在还等我审批的 PR；富化的底改用 matchesEnrichBase 解死锁），
#       首页「我的工作 · 待我审查的 PR」跳进消息页应用这一枚，不再落到预填搜索页。
# 524 = 轨道新增「过往 PR」列表（搜索源 involves:@me type:pr is:closed）；轨道列表分三路数据源
#       （NotifListSource：收件箱 / 本地归档 / 搜索），搜索源走 fetchSearch + notifications:search:<查询串> 键。
# 525 = 轨道新增「过往历史 Issue」列表（搜索源 involves:@me type:issue：我创建 / 被指派 / 被提及 / 我评论过的），
#       与本地归档那一枚「过往 Issue」分属 SEARCH / ARCHIVE 两路。
# 526 = 轨道上的「PR 列表」改名「所有 PR 列表」（与「待我审查 PR」「过往 PR」区分）；只改文案，键与枚举名不动。
# 527 = 首页「我的工作 · 分配给我的议题」跳进消息页并应用轨道上的「被分派给我的议题」列表，不再落到预填搜索页。
# 528 = 轨道「被分派给我的议题」改搜索源（assignee:@me type:issue state:open）：不再按收件箱的 reason == assign 判定。
# 529 = 轨道「过往 Issue」改远端搜索源（involves:@me is:closed）：不再读本地归档（新装机 / 换设备必然为空）。
# 530 = 首页「待处理」有内容时默认折叠（失败态仍强制展开；折叠记忆照旧）。
# 531 = 首页移除「工作台」入口（「本机」块两行变一行，只留「本地仓库」）。
# 532 = 本地机器翻译三 edition · B1 变体骨架（edition flavor 维度 + 注册表 gradleVariant + 任务改名；规格与 B0 记录同批入库；
#       行为零变化，见 docs/specs/VERSION-NOTES.md §二 2.1.5 ⑭）。
# 533 = 修 532 的 R8 mapping 归档路径（发版 workflow 改按 gradleVariant 取 outputs/mapping/<变体名>/mapping.txt）。
# 534 = 实验性拆节点流水线 compile-lab.yml（模块层 → 集成 → 打包 → 核对；非发布，push main 不跑它）。
# 535 = 构建时间戳改取 HEAD 提交时间（tools/build/build-stamp.sh；assemble.sh 与三条 workflow 统一走它）。
# 536 = lint 门禁挪出打包腿（打包腿 -x lintVital<变体> + 两条发版 workflow 各加 lint-gate 并行 job）。
# 537 = lint-gate 只卡发版、不卡打包腿（package-perf / package 的 needs 去掉 lint-gate，publish 仍等）。
# 538 = Beta 发版流水线换成波次图（1 meta/core/mod/lint → 2 int → 3 pkg → 4 publish；留 build-beta-legacy.yml 作回退）。
# 539 = 正式版流水线换成波次图（与 Beta 同构；留 build-release-legacy.yml 作手动回退；只做了静态校验）。
# 540 = 门禁节点 4 verify（Beta / 正式版）+ ci.yml 按波次拆 + compile-lab 只留手动触发。
```
