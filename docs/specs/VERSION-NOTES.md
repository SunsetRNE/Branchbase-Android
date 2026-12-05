<!-- 来源：根 `version.properties` 的注释块（2026-09 收敛）。注释正文逐字保留，只做了三件事：
     去掉行首的 `#` 注释前缀与对齐缩进、每版提成 `### <版本号>`、按版本从新到旧重排
     （原文件是追加写，1.0.40–1.0.44 排在 1.0.22 之后；1.0.45 起按新流程直接加在顶部）。 -->
# 版本变更记录（`versionName` / `versionCode` 逐版说明）

`version.properties` 现在只有**两个值**（`versionName` / `versionCode`）+ 一句指路；
**每一版改了什么、为什么这么改**都在这份文档里 —— §二 `versionName` 条目（**1.4.61** → 1.0.22）
与 §三 `versionCode` 流水（129 → **321**）。写法样板也在下面（1.1.1 从那个文件搬进来的）。

---

## 一、新增一版时怎么做

1. **先在本文档加条目**：在 §二 顶部加 `### <新版本号>` 与正文（写法见下）；
2. **再记版本码**：在 §三 顶部加一行 —— `versionCode` **有多少次提交变更多少次 +1**，一次发布也算一次提交；
3. **最后改 `version.properties`**：只改 `versionName=` / `versionCode=` 两个值。

> `version.properties` 在 1.1.1 收瘦过一次：它原来还留着三个写法样板（约 40 行）与三条
> versionCode 样板，现在**全部搬到这里** —— 那个文件的职责只剩「两个值 + 指路」，
> 改版本号时不必在一堆历史注释里找那两行。

> **提交正文必须有 `EN: <English summary>` 一行**（2026-11-30 起）：发布页英文区的逐条提交
> 描述取自它，**不做机器翻译**；缺了这一行，CI 的 `commit-msg` 门禁与发版都会失败。
> 规则、版式（含作者 `@` 与类型分组）与旧提交的补录方式见 [`BUILD-NOTES.md`](BUILD-NOTES.md) §八。

### 写法约定（从 1.0.22–1.0.44 那批条目里长出来的）

- 标题一句「改了什么」；正文写**为什么** —— 原先哪里不成立、代价是什么，以及这条结论的边界；
- 一版里有多件事就分 ①②③，别混成一段；
- 能量出数字（帧耗时 / dp / 对比度 / 条数）、点到端点（`GET /actions/runs/{id}/jobs`）的，别只写「优化了」；
- 新增的源码级钉子（`XxxTest`）要写出来 —— 它是这条结论的执法者。

### 写法样板（原先在 `version.properties` 里，1.1.1 搬来）

**样板 1（分点式：一版多件修复，接线缺陷类）—— 1.0.34：消息页「长按 → 单条动作面板」状态机修复 + 批量失败回滚范围修正**

① 接线缺陷：`NotificationList` 的 `onLongClick` 一直传 `enterSelection`，而 `sheetTarget` 只有
多选条「更多」会赋值 —— 快捷动作面板的非多选分支从引入起就是死代码，长按退化成「进多选」，
README 与 `design/messages-redesign` 原型描述的「长按出单条动作」从未生效。改为
`onLongClick = { sheetTarget = it }`，多选回到它该在的位置（面板末尾的选项）。
② 修好接线后暴露：面板里的单条「标记完成」只写本地、从不调 `markNotificationDone`（该接口此前
只在批量路径里用过），刷新后条目原样回来。抽出 `markDoneRemote`（本地乐观归档 → 远端 DELETE →
失败按 id 回滚）并接到单条路径上。
③ 批量失败改为**只回滚失败的条目**：整批回滚会把远端已改成功的条目在本地撤回，用户看到
「批量失败」、刷新后一部分又自己变已读，而这正是「回滚为了跟远端一致」的反面。规则抽成纯函数
`bulkRollbackTargets`，新增 `NotificationBulkRollbackTest` 6 例。失败项保留选中以便直接重试；
静音不回滚也不给撤销（本地无可见状态可退）。
④ 退出多选不再重置 `bulkRunning`：批量是仍在跑的远端长任务，旧实现把两者绑定，退出后能再触发
一批（两批并发打远端，120ms 限流间隔失效），且旧批次收尾的 `exitSelection()` 会清掉用户新选的
一批。现按 `bulkSeq` + 选择是否被改过决定收尾。
⑤ 点击已读消息不再重复发远端写请求（GitHub 同秒写请求有二级限流）。

**样板 2（功能型：先讲为什么，再给实测数字，末尾带顺带修的）—— 1.0.40：慢帧守望（帧级定位）**

「切页那一下卡了多少毫秒、卡在哪一段」原先只能靠开发者选项 + `adb shell dumpsys gfxinfo <pkg>
framestats`，而那条路有三个绕不开的硬伤：只保留最近 ~120 帧（90Hz 约 1.3 秒，人去点永远慢半拍）、
dump 自身跑在被测量进程的主线程（测一次就自己造一根柱子）、取数要另开终端/分屏且还得防着被测
App 被 cached app freezer 冻住。现在把测量搬进 App 自己：
`Window.addOnFrameMetricsAvailableListener` 取每帧分段（等待/输入/动画/布局/绘制/上传/下发/交换，
与 framestats 同源），≥32ms 记一条明细、每 60s 记一条小结，页面归属取「最近一条 UI 日志」
（不另造「当前页面」状态）。首轮实测已能直接定位：进设置页 95.9ms（动画 43.7 / 绘制 45.5）、
进日志页 113.8ms、仓库详情页数据到达后一帧 198.1ms（动画 129.0）—— 而布局恒 0~2ms、输入恒 0，
说明瓶颈在「首次组合 + 首次绘制」，不在布局。顺带修掉两处：日志写盘其实是**覆盖写**
（`FileAppender` 用了截断模式，磁盘上永远只剩最近一批，而「设置 → 日志 → 导出 .log」读的正是
这个文件）；慢帧日志把自己当成了「页面」，日志里套了五层。设置页：行首图标与右端的值改按整行
垂直居中（它们被内层 `Row` 的默认 Top 对齐顶到行顶，说明折行后尤其明显）。

**样板 3（工程/文档治理型：改的是政策与仓库结构）—— 1.0.38：设计文档重组：草图与结论分家**

原先 `.gitignore` 里 `/design/`（草图）与 `/docs/`（文档）是**一起忽略**的，代价是
`core/src/html/mod.rs` 长年引用一份 `docs/html-parser-design.md`，而它从未进过版本库、丢失后
无从找回（注释指向不存在的文件比没有注释更坏）。现在按「这个结论半年后还有效吗」一刀切：
`/docs/` 入库（README 收纳规则 + `specs/` 重点文档），`/design/` 仍只放草图、永久不入库。补回
`html-parser-design.md`（按 `matcher.rs` 实际行为与 16 个单测写，章节号对齐代码里既有的
§3 / §5.1 两处锚点）；`NAVIGATION-NOTES` 与 `BUILD-NOTES` 从根目录移入 `specs/`；三份原型
「说明与落实方案」抽入库副本到 `specs/prototypes/`（草图本体仍不入库，另加互指）。README 项目
结构块与文档政策随之重写。

---

## 二、`versionName` 流水（2.0.1 → 1.0.22）

### 2.0.1

`v2.0.1` 正式版：把 382–423 的 beta 线收束为正式版（`build-release.yml` 按 `versionName` 生成 tag `v2.0.1`）。

① **发版准备**（2026-12-04，versionCode 424）：`versionName` 2.0.0 → 2.0.1、`versionCode` 423 → 424；
   只改版本与文档，**无 Kotlin / Rust 源码变化**。正式版 APK 由 release 流水线在 CI 上用 release 签名
   构建，本机不产正式包；发布页为完整双语 + 8 附件（release / debug / dev / test / perfBeta APK、
   release / beta 两个签名指纹、源码包）。
   本版内容范围：382–389（accessible / 字体 / 图标）、391–392（动效 / 预测性返回）、393–400（安全 M0）、
   401–407（多账号 / Git / IME / 构建基线）、408–415（M2 业务补齐）、416–417（M3 收口，真实 421–422）、
   418（`v2.0.1` 签收归档，真实 423）。逐条与验证数字见 §二 2.0.0 的 ①–⓬ 与 §三 381–423。
   发布结果（2026-12-04 14:50，run `47284429356`）：tag **`v2.0.1`** 已发布并设为 latest，8 个附件 ——
   release APK **17,536,968 B**、perfBeta **17,536,988 B**、debug **34,381,425 B**、dev / test 各
   **33,509,974 B**、`signature.txt` / `signature-beta.txt`、`source-2.0.1.tar.gz` 3,555,356 B；
   target commit `980ca58`（424）。

② **发布链路读变体注册表**（2026-12-04，versionCode 426）：Phase 2 落地 —— `publish` 的附件清单
   与发布页渠道表不再手写，都从 `tools/build/variants.json` 生成（BUILD-NOTES §10.2）。
   `variant-matrix.py` 新增 `--target publish --format files`（APK 名
   `Branchbase-<标准版本号><apkSuffix>.apk`，再加签名指纹与源码包）与
   `--target channels --lang en|zh`（双语渠道表）；`--check` 增加渠道目录、签名附件映射、
   源码包模板的校验（渠道缺目录 / 签名组缺附件 / 同渠道包名不一致都当场 exit 2）。
   两个 workflow 的 `files:` 改接 `publishFiles` step output，并在 `action-gh-release`
   之前逐个 `test -s`（`fail_on_unmatched_files` 要到发布页已经建出来之后才失败）；
   附件数核对不再写死 8 / 5，期望值 = 清单行数。`release-notes.sh` 的渠道表改读注册表
   （`--channels-registry` 可指定），正文其余部分逐字节不变。正式版仍 8 附件、Beta 仍 5 附件；
   唯一可见变化是渠道表 Beta 行的包名从 `com.branchbase` 纠正为 `com.branchbase.beta`
   （BUILD-NOTES §二.5 自 Beta 拆分起就是独立包名，旧表是拆分前的文案）。未改 Kotlin / Rust 源码。

③ **应用监控入口与面板**（2026-12-04，versionCode 427）：设置 → 关于与诊断首行新增「应用监控」
   （`NavRow` + `Dashboard`；值列 = 当前窗口超预算比例，未开启 / 未攒够帧写「未检查」），
   二级页 `SubPage.Monitor`（depth 2，返回弹设置，与其它二级页同一规则）。
   面板按方向 D（`design/app-monitor/runtime-panel.html`）落地：8 段通道条（帧的 8 个阶段，
   最大段琥珀）、60 秒超预算比例柱 + 10% 阈值线、2×2 指标方块（内存 / 主线程 / 线程 / 错误，
   各带 sparkline 与增量）、最近 5 条 WARN/ERROR 事件、暂停采样、复制四行诊断摘要。
   取数：`FrameWatch` 新增 60 点每秒桶 + `snapshot()`（锁内复制、首帧耗时、最慢帧分段副本）；
   `HangWatch` 新增 `snapshot()`（恢复后的真实时长 + 次数）；`LogManager.count(ERROR)`；
   PSS / 线程在面板内 IO 读。约束：只在 `RESUMED` 采样（1 Hz，退后台即停，不给 420 的
   「零周期唤醒」门禁添账），60 点序列是面板会话数据（离开即丢、不落盘、不新增 SettingsKeys）。
   钉子：`AppMonitorSpecTest`（比例 / 色调 / 主段 / 内存单位 / 方块断点 / 摘要四行 / 空值）；
   `SettingsSpecTest` 既有的「从路由反推层级」钉子覆盖入口返回目标。未改 Rust。

④ **紧急修复：OAuth 登录闪退 / 续期 JNI 崩溃**（2026-12-04，versionCode 428）：427 的本地 debug 包
   打的是仓库里**过期的 `jniLibs`**（`app/src/main/jniLibs/arm64-v8a/libbranchbase_core.so`，11,266,176 B，
   缺 `nativeRequestDeviceCode` / `nativePollDeviceToken`），清数据后走设备流登录会抛
   `UnsatisfiedLinkError` 直接闪退；同一份旧库的 `nativeRefreshToken` 在账号 401 续期时被 CheckJNI
   判成 `invalid jobject` 后 SIGABRT。428 换成 CI 构建的 arm64 库（11,325,936 B，含设备流两个符号），
   并在 debug 包暂时停用自动续期（`AccountRenewal.doRenew` 早退 + 日志），登录 native 调用缺符号时
   返回 `ERROR:ENGINE_UNAVAILABLE` 而不是崩进程；`AppMonitorSpecTest` 等不受影响。

⑤ **登录轮询网络错误可重试**（2026-12-04，versionCode 429）：428 已能发起设备流（`POST /login/device/code → 200`），
   但浏览器在前台授权时 App 进入后台，5 秒后的 `POST /login/oauth/access_token` 偶发
   `NETWORK:HTTP 请求失败`；旧实现把这个错误当**终态**，取消设备流并显示「连不上服务器」，
   用户从浏览器授权完成回来只能重来。改为：`NETWORK` 可重试，留在 10 分钟设备流窗口内，
   回前台后的下一轮就能拿到 token；日志每 6 次失败记一条，避免刷屏。
   只改 Kotlin，未动 `.so`。

⑥ **应用监控首帧越界修复**（2026-12-04，versionCode 430）：点开「应用监控」在 `FrameCard` 抛
   `ArrayIndexOutOfBoundsException: length=8; index=8`。`FrameWatch` 的分段数组是 **9 项**
   （8 段 + `TOTAL_DURATION`），面板只定义了 8 个阶段名；`dominantPartIndex` 把 TOTAL 选成主段后
   `names[8]` 越界。修复：快照只保留前 8 段；纯函数最多只看前 8 段（防御）；补一条 9 项数组回归用例。

⑦ **应用监控刷新开销**（2026-12-04，versionCode 431）：面板 1Hz 刷新时实测每秒一条 20–40ms 慢帧
   （日志 18:12:00–07，主段绘制）。根因是 `snapshot` / `live` / 四条 series 都在屏幕顶层 state，
   每秒整页重组（含事件与出口）。修复：① 快照与四组序列改为 `State`，只传给帧卡 / 通道条 / 方块，
   父级不读值；② 方块每 2 秒一刷（帧卡仍 1Hz），内存/线程本来就是 2 秒口径；③ 60 秒柱与 sparkline
   在 `Canvas` 的绘制阶段读 state，只重绘不重组。摘要第一行的版本号改为只写 `STANDARD_VERSION`
   （原先 `2.0.1 (2.0.1-…)` 重复）。验收仍以 perfBeta（非 debuggable）的面板停留 30 秒为准。

⑧ **撤销 debug 包暂停续期的临时护栏**（2026-12-04，versionCode 432）：428 为绕开过期 `jniLibs`
   的 JNI 崩溃，让 debug / dev / trial 的 `doRenew` 直接早退、不再自动续期。代价有两层：一是
   `SingleFlightRefreshTest` 的 4 条（并发单飞 / 网络失败保留旧会话 / 不同账号各自续期 / 同令牌
   仍触发一次）在 debug 变体下全部变成 0 请求 —— 428–431 只跑了子集与 `assembleDebug`，直到 432
   跑全量 `:app` 才暴露；二是护栏只覆盖 debug，release / perfBeta 一直在自动续期，真正的修复是
   428 换回 CI 的 `.so`。现撤掉早退，只保留 `RustBridge` 的
   `UnsatisfiedLinkError → ENGINE_UNAVAILABLE` 护栏。`:app` **1703 / 0 / 1 skipped**。

⑨ **补齐 OAuth / 密钥申请的 scope**（2026-12-04，versionCode 433）：`OAuthCredentials.scopes` 与
   `KEY_LOGIN_SCOPES` 原先只有 4 项（`repo` / `read:user` / `read:org` / `notifications`），
   但四个已实现功能需要它们没申请的 scope —— `PATCH /user`（编辑资料）要 **`user`**、
   `GET /user/projects`（个人页「项目」）要 **`read:project`**、`DELETE /repos/…`（删除仓库）要
   **`delete_repo`**、提交 `.github/workflows/*` 的编辑器改动要 **`workflow`**（否则 GitHub 拒绝 push）。
   两处清单同步补成 8 项；登录页权限清单、密钥创建链接的预填参数、中英双语文案一起更新
   （`login_scope_user` / `_read_project` / `_delete_repo` / `_workflow`）。
   **代价**：GitHub 授权页会出现「New access」，已登录的包必须重新登录一次才会拿到新 scope
   （旧 token 的 scope 在签发时固定，续期也不会补）；密钥登录用户重开一次「新建密钥」链接即可。
   未改 Rust（cargo 183 / 0 / 1 ignored）。

⑩ **`:feature-browse` 抽取规格（`:appLite` 第一步）**（2026-12-04，versionCode 434）：
   `PLAN.md` §五 的两个未决问题（lite 范围、主题 / 资源归属）先按代码事实回答，再排迁移批次。
   核验（`HEAD c9e34d0`）：只读目标页 24 个文件 / 15,435 行（首页 2,054、搜索 2,767、
   仓库只读 10,614），依赖 13 个 `:app` 内部包（`ui.theme` / `ui` 公共件 / `ui.icons` /
   `ui.navigation` / `ui.settings` / `ui.log` / `ui.decision` / `ui.profile` / `ui.auth` /
   `ui.adaptive` / `ui.translate` / `core` / `cache`）以及 `R`；只读子集里 5 个文件同时含写链路
   （`RepositoryFileViewer` 的编辑器 / 草稿 / 提交、
   `RepositoryDetailScreens` 的 PR 合并、`IssueDetailScreen` 的评论 / reaction、
   `RepositoryOverviewScreen` 的 star、`RepositoryListScreens` 的推任务；另有不在子集的
   `RepositoryScreen` 整文件是 Git 工作台），所以**只能函数级拆分**，
   整文件搬会把写链路带进 lite。资源侧：2,287 条资源（2,266 `string` + 20 组 `plurals` + 1 个 `string-array`）全在 `:app`，
   `nonTransitiveRClass=true`、105 个文件直接 `import com.branchbase.R`；目标页用到的 338 个键里
   271 个是页面独占、67 个与非目标页共享。
   裁决：lite 保留浏览 / 搜索 / README / Issue / PR 只读，去掉编辑器 / 下载 / Git，翻译关闭
   （接口保留）、图片降级外开、通知不进第一刀；共享 UI 选模块抽取（`:theme-api` 纯令牌 745 行 →
   `:ui-kit` 公共件 + 图标 + 字符串），保持 `nonTransitiveRClass=true`，共享键只留一份；
   `:feature-browse` 通过 `BrowseEngine` / `BrowseCache` / `BrowsePrefs` / `BrowseNavigator` /
   `BrowseEnhancements` 五组接口由壳注入，模块不 import 任何 `:app` 类型。
   迁移分 B1–B7（`:theme-api` → `:ui-kit` → `:feature-browse` 数据层 → README → Issue / PR →
   搜索 / 首页 → `:app` 倒置），每批一个 versionCode、可独立回滚。
   规格：[`docs/specs/feature-browse-extraction.md`](feature-browse-extraction.md)。
   **本轮只改文档与版本号，无 Kotlin / Rust 源码变化**（cargo 183 / 0 / 1 ignored）。

⑪ **B1：抽 `:theme-api` 纯令牌模块**（2026-12-05，versionCode 435）：按 434 规格 §3.2 / §5 的第一批，
   新建 Android library 模块 `:theme-api`，把 `Color.kt`（186 行，Primer / CodeSyntax / ProfileColors /
   LanguageColors）、`ThemePalette.kt`（337 行，PrimerPalette / Light·DarkPrimerPalette /
   LocalPrimerPalette）、`HighContrastPalettes.kt`（51）、`UiProfile.kt`（75，UiProfileTokens / UiProfile /
   UiProfileRuntime / LocalUiProfile）、`TintRole.kt`（96，TintRole + `color()` / `textColor()`）
   **共 745 行从 `app/src/main/java/com/branchbase/ui/theme/` 搬到
   `theme-api/src/main/java/com/branchbase/ui/theme/`**，`:app` 改为 `implementation(project(":theme-api"))`。
   **行为零变化**：五个文件全部 public（无 `internal`），`UiProfileRuntime.init(BuildConfig.UI_PROFILE)`
   的调用方仍在 `:app` 的 `MainActivity`（模块只暴露对象、不引 BuildConfig）。
   口径与坑：① **Kotlin 包名保持 `com.branchbase.ui.theme` 不变**（95 个文件 import 这些符号，
   改包名会一次性动上千处调用点，留到 B2 / B7 统一做）；模块 `namespace = "com.branchbase.theme"`，
   与 Kotlin 包名不同是允许的，当前是**跨模块 split package**，B1 接受这个临时状态，
   模块 KDoc 里写明「B2 起把包名收敛到 `com.branchbase.theme`」；② 模块构建按 `:imageviewer` 的范式
   （`android.library` + `kotlin.compose`、compileSdk 36 / minSdk 24 / Java 17），
   **依赖只有** `platform(libs.androidx.compose.bom)` + `libs.androidx.ui`（`Color` 与 compose runtime 由它传递），
   不加 core-ktx / material3 / Room / R；③ 读设置 / 窗口 / 头像 / 资源的 `Theme.kt` / `Motion.kt` /
   `MotionLevel.kt` / `ThemeRuntime.kt` / `BranchbaseFonts.kt` / `Avatar.kt` / `AppIcon.kt` /
   `CardShadow*` / `IconTap.kt` **不搬**（留 B2 与 `:ui-kit`）。
   钉子调整：两个**源码扫描**测试留在 `:app`（单测工作目录仍是 app 模块根），路径改读模块源码
   `../theme-api/src/main/java/com/branchbase/ui/theme/…` —— `ThemeContrastTest`（色板 + 颜色门面）与
   `EmphasisSurfaceColorTest`（inverseSurface / inverseAccent 反色钉子）；测试类不搬、不删，条数不变。
   baseline profile 的 `com/branchbase/ui/theme/ThemePaletteKt;` 条目**不用改**
   （FQN 未变，只是类改由模块产出）。
   不新增资源、不新增 R 引用、不改 baseline profile、不改变体注册表 / workflow。
   验证：`:app:testDebugUnitTest` **1703 / 0 / 1 skipped**，`:editor` 17、`:joblogs` 22、`:downloader` 47、
   `:imageviewer` 10（均 0 失败）；本机 APK：debug **34,464,920 B**、perfBeta **17,587,568 B**
   （`aapt2` 两个都是 **versionCode 435**），`apk-stats` class_defs **6,212**、icons 0、
   `baseline.prof` 5,991 B / profm 715 B、四项断言通过；模块源码扫描 0 处 `com.branchbase.R`、
   0 处 `AppPrefs` / `SessionRepository` / `RustBridge`；i18n 与 EN 门禁通过；未改 Rust（cargo 183 / 0 / 1 ignored）。
   **真机冒烟未验**（DSHA 无障碍桥 `NOT_CONNECTED`，按规矩不换通道、不重试）。

⑫ **B2a：抽 `:ui-kit` 共享 UI 底座（图标清单 + 5 个零耦合组件）**（2026-12-05，versionCode 436）：
   按 434 规格 §5 的第二批，但**只搬对 `:app` 零耦合的那部分**（审计结论见下）。
   新建 Android library 模块 `:ui-kit`（namespace `com.branchbase.uikit`、compileSdk 36 / minSdk 24 / Java 17），
   把 6 个文件共 **4,008 行**从 `app/src/main/java/com/branchbase/ui/` 搬到 `ui-kit/src/main/java/com/branchbase/ui/`：
   `icons/BranchbaseIcons.kt`（3,714 行，本地 119 个 `ImageVector` 清单，只依赖 Compose vector API）、
   `TintChip.kt`（67）、`TintTag.kt`（81）、`LoadState.kt`（42，三态判定纯函数）、
   `LocalizedText.kt`（77）+ `LocalizedTextCompose.kt`（27，资源 ID + 参数的文案模型与解析）。
   `:app` 改为 `implementation(project(":ui-kit"))`，依赖方向 `:app → :ui-kit → :theme-api`；
   **`:app` 源码零改动**（Kotlin 包名仍是 `com.branchbase.ui` / `com.branchbase.ui.icons`，
   与 `:app` 里剩下的 `CardDrawer` / `CardSegments` / `CardSurface` / `DrawerOptionRow` / `FloatingCard`
   同包 —— 跨模块 split package，与 B1 同口径；**包名收敛统一放到 B7（`:app` 依赖倒置）**）。
   模块依赖：`platform(libs.androidx.compose.bom)` + `libs.androidx.ui` + `libs.androidx.material3` +
   `project(":theme-api")`；6 个文件全部 public、无 `internal`、无 `R` 引用（`LocalizedText` 里的
   `R.string` / `R.plurals` 只出现在 KDoc 示例）、不读设置。
   配套：`tools/icons/generate.py` 的 `--out` 默认路径改到 `ui-kit/…/BranchbaseIcons.kt`
   （否则重新生成会在 `:app` 里再造一份同名类）；`.gitignore` 补 `/ui-kit/build/`。
   **本批不搬（与规格 §5 的 B2 字面范围有出入，理由记在规格 §5 / §8）**：
   ① `CardSurface` / `DrawerOptionRow` 依赖 `CardShadow.kt` / `CardShadowModifier.kt`，其中
   `sigmaToMaskFilterRadius` 是 `internal` 且被 `:app` 测试引用，另有两个测试按路径扫这两个文件；
   ② `FloatingCard` / `CardSegments` / `CardDrawer` 依赖 `Motion.kt` 的 `ElementMotion` /
   `rememberPressFeedback` → `MotionRuntime`（`MotionLevel.kt` 里 `import com.branchbase.R` 与
   `ui.settings.motionLevel`），要先定设置注入接口（与 B3 的五组接口一起定，不在本批临时发明）；
   ③ 目标页独占的 271 个字符串：页面 B5 / B6 才搬，现在搬会让 `:app` 页面混用两套 R 类。
   baseline profile 的 `com/branchbase/ui/LocalizedTextComposeKt;` 条目不用改（FQN 未变，类改由模块产出）。
   验证：`:app:testDebugUnitTest` **1703 / 0 / 1 skipped**，`:editor` 17、`:joblogs` 22、`:downloader` 47、
   `:imageviewer` 10（均 0 失败）；本机 APK：debug **34,481,418 B**、perfBeta **17,587,568 B**
   （`aapt2` 两个都是 **versionCode 436**），`apk-stats` class_defs **6,212**、icons 0、
   `baseline.prof` 5,990 B / profm 715 B、四项断言通过；模块源码扫描 0 处 `com.branchbase.R`、
   0 处 `AppPrefs` / `SessionRepository` / `RustBridge` / `MotionRuntime` / `ElementMotion` / `cardShadow`、
   0 处 `internal`；i18n 与 EN 门禁通过；未改 Rust（cargo 183 / 0 / 1 ignored）。
   **真机冒烟未验**（识屏 / 无障碍当前不可用）。

⑳ **B3（可落地子集）：新建 `:feature-browse` —— 外跳守卫 + 面包屑纯函数 + §4.1 的四组接口**（2026-12-05，versionCode 444）：
   规格 §5 的 B3 行按字面做不了（三个阻塞见下），本单只搬真正零耦合的两块并落接口。
   新建 Android library 模块 `:feature-browse`（namespace `com.branchbase.browse`、compileSdk 36 / minSdk 24 /
   Java 17，**主源集零依赖** —— 两块纯件只用 Kotlin 标准库，接口只有 `suspend`）：
   - `ui/repository/UriSchemeGuard.kt`（19 行）：外跳守卫 `isSafeExternalUrl`，`internal` → **public**
     （`:app` 的 `ReadmeWebView` 两处调用点跨模块读不到 `internal`）；
   - `ui/repository/BreadcrumbPath.kt`（109 行）：`Crumb` / `CrumbLayer` / `breadcrumbLayers` / `CrumbLine` /
     `wrapCrumbs` / `CrumbRow` / `crumbRows` —— 从 `RepositoryModels.kt`（1,383 → 1,280 行）**函数级**拆出，
     无 `R` / 无 `Context` / 无 core 收口函数；
   - `browse/BrowseContracts.kt`：规格 §4.1 的 `BrowseEngine` / `BrowseCache` / `BrowsePrefs` /
     `BrowseNavigator` + `CachedJson` —— 接口在模块侧、实现由壳注入（与 `:joblogs` / `:imageviewer` 同做法），
     **本批只有接口，没有实现也没有调用方**（页面 B4–B6 才搬）。
   依赖方向 `:app → :feature-browse`（B4 起才会真依赖 `:ui-kit` / `:theme-api`）；437 的交接清单从
   `settings.gradle.kts` 推导，新模块自动进 compile→package 清单，**workflow 未改**；`.gitignore` 补
   `/feature-browse/build/`；baseline profile 无相关条目。

   **规格 B3 行做不了的三处（待裁决，不是「以后再说」）**：
   ① `SearchQuery.kt`（198 行）：`R.string` ×9 + `engineErrorStatus` + `optNonNullString`；
   ② `SearchTarget.kt`（110 行）：`RepoDeepLink` 定义在 2,582 行的 `RepositoryScreen.kt`（仓库壳，不搬），
      且 `toRepoDeepLink` 是 `internal`、`:app` 在用；
   ③ `RepositoryModels.kt` 其余（1,280 行）：`R.string` ×29 + `Context` ×2 + `optNonNullString`。
   三者是同一类问题：**模块怎么拿字符串**（`LocalizedText` 携带 `@StringRes Int`，构造方必须有 `R`；
   字符串按规格 B5 / B6 才搬）、**`optNonNullString`（517 处 / 49 文件）与 `engineErrorStatus`
   （23 处 / 9 文件）是 401 的单一真源**（搬进模块要么重复一份、要么给它们找共享位置）、
   **`RepoDeepLink`（52 处 / 8 文件）的归属**。规格 §6 明确「不在本批临时发明」，所以本批不碰它们。
   `BrowseEnhancements` + `TranslateHost` / `ImageHost` 留到 B4：草案里这两个类型**没有定义**，
   现在落它等于凭空发明没有调用方的 API，而 B4 一定会改它们的签名（§4.3：公开签名一变，依赖链全部重编）。

   **测试随代码搬（`:app` 1733 → 1718，新模块 15）**：两个原测试都是「纯函数断言 + 按路径扫 `:app` 源码」
   的混合体，按职责拆开 —— 纯函数断言搬进模块（`UriSchemeGuardTest` 1 条、`BreadcrumbPathTest` 14 条），
   接线扫描留在 `:app` 并改名（`ReadmeWebViewGuardSourceTest` 5 条、`BreadcrumbWiringSourceTest` 4 条，
   其中读模块源码的那条路径改 `../feature-browse/...`）。

   **`:app` 源码改动 1 处**（搬文件避免不了）：`RepositoryListScreens.kt` 的 `CrumbFlow` 把
   `crumb.target` 绑到局部 `val target` —— **跨模块后 Kotlin 不对别模块的公开属性做智能转换**
   （属性可能带自定义 getter），原 `if (crumb.target != null) { … onNavigate(crumb.target) }` 编译不过；
   接线测试的两条断言随之改成 `onNavigate(target)` / `target == null`。行为零变化。

   **本批改变了模块 ABI**：新建模块；`isSafeExternalUrl` 由 `internal` 转 public。
   验证：`:app:testDebugUnitTest` **1718 / 0 / 1 skipped**（1733 − 15 条搬进模块）、
   `:feature-browse:testDebugUnitTest` **15 / 0 / 0**、`:editor` 17、`:joblogs` 22、`:downloader` 47、
   `:imageviewer` 10；本机 `assembleDebug` 与 `assemblePerfBeta` 分开跑，两个包 `aapt2` 都是
   **versionCode 444**；`apk-stats` 体积 17,608,916 B、class_defs **6,255**、icons 0、`Lcom/branchbase/*` 11、
   `baseline.prof` 5,976 B / profm 723 B、四项断言通过；模块源码扫描 0 处 `com.branchbase.R`、
   0 处 `AppPrefs` / `SessionRepository` / `RustBridge` / `MotionRuntime` / `ElementMotion`、
   0 处 `Context` / `LocalizedText` / `optNonNullString` / `engineErrorStatus`；
   i18n / EN / variants / variant-matrix 门禁通过；未改 Rust（cargo test 未跑）。
   **真机冒烟未验**（识屏不可用）。

㉑ **B3 余下：D6 三件事裁决 + 新模块 `:core-json` + 模型层字符串改 key**（2026-12-05，versionCode 445）：
   444 留下的三个阻塞由用户一次性裁决，本单按裁决补完 B3 余下（**一单做完**）：

   - **① 模块怎么拿字符串 → 模块只返回 key，壳映射成 `R`**。模块侧新增 `browse/BrowseText.kt`：
     `enum BrowseTextKey`（54 个 key，命名口径 = 资源键大写）+ `data class BrowseText(key, args)`
     （参数可嵌套 `BrowseText`）；壳侧唯一映射点 `:app` 的 `browse/BrowseTextShell.kt` 用穷尽 `when`
     把 key 映射成 `R.string`（漏一个 key 编译不过），`toLocalizedText()` 递归转成 `LocalizedText`。
     模型层因此改名的符号（`:app` 侧全部有**同名薄封装 / 扩展属性，调用点一行未改**）：
     `SearchType.labelRes` → `labelKey`、`CommentItem.badgeRes` → `badgeKey`、`RepoRelation.labelRes` →
     `labelKey`、`RepoPage.labelRes` → `labelKey`、`TimelineEntry.Event.text: LocalizedText` → `BrowseText`、
     `pullMergeHintRes` → `pullMergeHintKey`、`pullLocalResolveHintRes` → `pullLocalResolveHintKey`、
     `friendlySearchError` → `searchErrorText`、`resultCountText` → `searchResultCountText`、
     `loadMoreText` → `searchLoadMoreText`。
   - **② `optNonNullString` / `engineErrorStatus` 的单一真源 → 新建 `:core-json`**（Android library，
     namespace `com.branchbase.corejson`，**Kotlin 包名仍是 `com.branchbase.core`**）：`JsonExt.kt` 整文件搬入
     + 新增 `EngineErrorCode.kt`（`EngineCodes` 由 `internal` 转 public、`EngineErrorCode` 认码结果、
     `parseEngineErrorCode`、`engineErrorStatus`）。`:app` 的 507 处 `import com.branchbase.core.optNonNullString`
     与 23 处 `engineErrorStatus` 一行未改；`EngineError.kt`（342 → 205 行）只留 `EngineError` 类型、
     `CODE_TABLE`（50 处 `R.string`）与渲染（`engineErrorText` / `Context` 扩展），`parseEngineError` 改为委托。
     baseline profile 的 `Lcom/branchbase/core/JsonExtKt;` 条目仍然有效（FQN 未变）。
   - **③ `RepoDeepLink` 的归属 → 从仓库壳拆出搬进模块**：`RepoPage`（8 项，`labelKey` + 日志用中文
     `logLabel`）与 `RepoDeepLink`（9 字段）从 2,582 行的 `RepositoryScreen.kt` 搬进模块的
     `ui/repository/RepoDeepLink.kt`；`SearchTarget.toRepoDeepLink()` 随之由 `internal` 转 public。
     `RepoDeepLinkSaver`（Compose `Saver`）、`initialRepoPage`、`codeFolderBackTarget` 留在 `:app`；
     仓库壳 KDoc 里那段「仓库详情页容器」说明原先挂在 `RepoPage` 上，本单归位到 `RepositoryScreen`。

   **搬进 `:feature-browse` 的文件**：`ui/search/SearchQuery.kt`（204 行，全部 `internal` → public）、
   `ui/search/SearchType.kt`（54 行）、`ui/search/SearchTarget.kt`（110 行，`toRepoDeepLink` 转 public）、
   `ui/repository/RepositoryModels.kt`（1,287 行，`parseDestination` 转 public，R → key）。
   模块依赖从「主源集零依赖」变为 `:core-json` + Compose BOM + `androidx.compose.ui`
   （`LabelChip.onColor` / `color` 用 `androidx.compose.ui.graphics.Color` —— 纯值类、不带 `@Composable`，
   **不需要** compose 编译器插件；B4 搬 README 渲染器时再连插件一起加）。

   **`:app` 源码改动**（搬文件避免不了）：① 跨模块智能转换失效 —— `IssueDetailScreen.kt` 的
   `d.milestone` 绑局部 `val`（444 的 `Crumb.target` 同一类）；② 同文件两处乐观更新构造
   `TimelineEntry.Event` 的 `text` 由 `LocalizedText(R.string…)` 改成 `BrowseText(BrowseTextKey…)`；
   ③ `SubPageScreens.kt` 加一行 `import com.branchbase.ui.repository.labelRes`（扩展属性要显式 import）。
   行为零变化。

   **测试**：`:app:testDebugUnitTest` **1721 / 0 / 1 skipped**（1718 + `BrowseTextShellTest` 3 条：
   每个 key 映射到非 0 且互不重复的资源 / 按命名口径在 `values` 与 `values-en` 都存在且中英值不同 /
   嵌套参数递归转换）；`:feature-browse` **39 / 0 / 0**（15 + `SearchQueryTextTest` 9 +
   `SearchTargetModuleTest` 6 + `RepositoryModelsModuleTest` 9）；`:core-json` **14 / 0 / 0**
   （`EngineErrorCodeTest` 9 + `JsonExtTest` 5）；`:editor` 17、`:joblogs` 22、`:downloader` 47、
   `:imageviewer` 10（均 0 失败）；`:translate` 本机仍有 9 条已知的中文方法名 `NoClassDefFoundError`（不算本单）。
   四个源码扫描测试的路径跟着搬：`JsonNullConventionTest`（扫描根加 `:core-json` / `:feature-browse`，
   `JsonExt.kt` 路径改模块）、`RegexHoistTest`（三个根）、`ThemeConvergenceTest`（两个 `ui` 根）、
   `FileTreeOrderTest`（读模块里的 `RepositoryModels.kt`）。

   **本批改变了模块 ABI**（规格 §4.3）：新模块 `:core-json`；`:feature-browse` 新增公开面
   （`BrowseTextKey` / `BrowseText`、`SearchQuery` / `SearchType` / `SearchTarget` / `RepositoryModels`
   的全部符号、`RepoPage` / `RepoDeepLink`、`toRepoDeepLink`）；`EngineCodes` 由 `internal` 转 public。
   验证：本机 `assembleDebug` 与 `assemblePerfBeta` 分开跑，两个包 `aapt2` 都是 **versionCode 445**；
   debug 34,601,140 B、perfBeta **17,609,336 B**；`apk-stats` class_defs **6,262**、icons 0、
   `Lcom/branchbase/*` 11、`baseline.prof` 6,105 B / profm 728 B、四项断言通过；模块源码扫描
   （`:feature-browse/src` + `:core-json/src`）0 处 `com.branchbase.R`、0 处 `AppPrefs` /
   `SessionRepository` / `RustBridge` / `MotionRuntime` / `ElementMotion`；i18n / EN / variants /
   variant-matrix 门禁通过；未改 Rust（cargo test 未跑）。**真机冒烟未验**（识屏不可用）。

   **踩点（给下一单）**：① **`SearchType` 也带 `R.string`** —— `SearchQuery` 依赖它，搬 `SearchQuery`
   时必须一起搬（否则模块编译不过：`Unresolved reference 'SearchType'`）；② 单独写
   `implementation(libs.androidx.ui)` 不带 `platform(libs.androidx.compose.bom)` 会解析不出版本
   （`Could not find androidx.compose.ui:ui:`）；③ 打 APK 的腿**不要**加 `--no-configuration-cache` ——
   本机 `assemblePerfBeta` 带它冷跑撞了单槽 20 分钟上限（exit 124，无产物），去掉后 17m52s 成功；
   ④ 模块里的 `internal` 扩展（`optNullableString` / `optText`）只有模块自己用，保持 `internal` 即可，
   不必为「以后可能要用」提前公开（§4.3：公开面越小越稳）。

㉒ **B4a：`MarkdownBody` 纯渲染搬进 `:feature-browse`**（2026-12-05，versionCode 446）：
   B4 原范围（README 渲染器 + 读设置的 3 个组件 + `Theme.kt` / `Motion.kt`，约 3,550 行 / 2 个模块 / 8 类注入）
   一单做不完，由用户裁决拆成三单：**B4a = 446（本单）**、B4b = 448（`ReadmeWebView` 能力注入 + 首次定义
   `BrowseEnhancements` / `TranslateHost` / `ImageHost`）、B4c = 449（读设置的 3 个组件 + `Theme.kt` / `Motion.kt`
   随设置注入接口）。
   ⚠️ **本条（446）有缺陷**：`git mv` 之后对模块文件的两处编辑**没有重新暂存**，提交里模块仍
   `import com.branchbase.R` + `stringResource(R.string.…)` → CI `47500646543` 四条编译腿与 `r8-floor` 全红
   （`Unresolved reference 'R'` ×3）。**已推送的提交不改写**，由 §二 ㉓（versionCode 447）补上；
   446 因此**没有 beta tag**。

   - **模块侧**：`feature-browse/build.gradle.kts` 挂上 compose 编译器插件（`libs.plugins.kotlin.compose`，
     与 `:ui-kit` 同款组合），并新增 `implementation(project(":theme-api"))` / `implementation(project(":ui-kit"))` /
     `implementation(libs.androidx.material3)` —— B3 / B3 余下只用到 `Color` 这个值类，所以当时没挂插件。
   - **搬入 `ui/repository/MarkdownBody.kt`（604 → 609 行）**：评论正文的块级解析 `parseMarkdownBlocks` /
     `toggleTaskLine`、行内 `inlineMarkdown`、`@Composable MarkdownBody`、`MdBlock`、`MarkdownLinkBase`。
     **只改两行**：原来两处直接读 `:app` 资源 ID 的写法改成
     `LocalBrowseStrings.current.text(BrowseTextKey.STATE_COMPLETED / ACTION_COPY)` —— 模块只出 key，壳映射成自己的资源。
   - **新增 `browse/BrowseStrings.kt`**：`BrowseStrings` 接口（`@Composable fun text(key: BrowseTextKey): String`）+
     `LocalBrowseStrings`（`staticCompositionLocalOf`，默认值是 `error(...)`：漏 provide 宁可当场崩，也不要静默显示成 key 名）。
     为什么是 CompositionLocal 而不是给组合函数加参数：加参数要改 `MarkdownBody` 的公开签名、还要每个调用点**记得传**，
     忘了就是运行期少一句话；放进根组合 provide 一次，模块里所有组合函数都能读到。
   - `BrowseTextKey` 新增 2 个 key（`STATE_COMPLETED` / `ACTION_COPY`），壳侧唯一映射点 `browse/BrowseTextShell.kt` 补 2 行；
     壳侧新增 `browse/BrowseStringsShell.kt`（`AppBrowseStrings`：`stringResource(key.res())`），
     根组合 `BranchbaseTheme` provide 一次（`Theme.kt` 加 1 行 + 2 个 import）。
   - **`:app` 调用点零改动**（同包 split package，`:app` 的 5 处 `MarkdownBody(...)` 一行未改）。

   **测试**：`MarkdownBodyTest`（20 条纯函数断言）随代码搬进模块；`:app` 新增 `BrowseStringsWiringTest` 2 条
   （根组合必须 provide `LocalBrowseStrings` + 模块的 `MarkdownBody.kt` 不许再出现 `R` / `stringResource`）。
   **新条数口径**：`:app` **1703 / 0 / 1 skipped**（1721 − 20 + 2）、`:feature-browse` **59 / 0 / 0**（39 + 20）、
   `:core-json` 14、`:editor` 17、`:joblogs` 22、`:downloader` 47、`:imageviewer` 10；
   `:translate` 本机仍有 9 条已知的中文方法名 `NoClassDefFoundError`（不算本单）。
   两个源码扫描测试的根本来就已经覆盖模块（`RegexHoistTest` 三个根、`ThemeConvergenceTest` 两个 `ui` 根），本单无需改。

   **本批改变了模块 ABI**（规格 §4.3）：新增 `BrowseStrings` / `LocalBrowseStrings` / 2 个 key + `MarkdownBody` 的全部符号。
   验证：本机 `assembleDebug`（12m04s）与 `assemblePerfBeta`（15m47s）分开跑，两个包 `aapt2` 都是 **versionCode 446**；
   debug 34,617,520 B、perfBeta **17,609,336 B**；`apk-stats` class_defs **6,264**、icons 0、`Lcom/branchbase/*` 11、
   `baseline.prof` 6,085 B / profm 729 B、四项断言通过；模块源码扫描（`:feature-browse/src` + `:core-json/src`）
   0 处 `com.branchbase.R`、0 处 `AppPrefs` / `SessionRepository` / `RustBridge` / `MotionRuntime` / `ElementMotion`、
   0 处 `ImageViewerDialog` / `TranslateRuntime` / `TranslateBridge` / `TranslatePage` / `TranslateSettings` /
   `LocalTranslateBubbleHost` / `LiveBackdropGate` / `Logger` / `FontRuntime` / `BuiltinFont` / `UserFonts`；
   i18n / EN / variants / variant-matrix 门禁通过；未改 Rust（cargo test 未跑）。**真机冒烟未验**（识屏不可用）。

   **踩点（给 B4b）**：① `ReadmeWebView`（1,599 行）的注入面是 **8 类** —— 引擎 `resolveLink`（1 处）、看图（1 处）、
   日志（10 处）、玻璃栏安全阀（1 处）、字体三件套（`BuiltinFont` / `UserFonts` / `FontRuntime.pick` + `FontPick` 类型本身）、
   7 个字体 Web 常量（只有它用，可函数级拆出）、`:translate` 的 7 个符号 + `:app` 的 `LocalTranslateBubbleHost`、
   正文 CSS 资产 `assets/github-markdown-light.css`；`TranslateHost` 要包住 `@JavascriptInterface` 的 `TranslateBridge`、
   `TranslatePage.Assets`、`TranslatePageSnapshot` / `TranslatePageCommands` / `TranslatePagePayload` 与悬浮球宿主的
   `bind` / `unbind` / `update`。② 模块与 `:app` **同包同名**的顶层声明会撞 facade 类（`XxxKt`）——
   壳侧薄封装必须放在**另一个文件名**里（445 的 `RepositoryTextShell.kt` 就是这个口径）。
   ③ 模块组合函数读文案一律走 `LocalBrowseStrings`（本单立的规矩），不要再把 `R` 写回模块。

㉓ **B4a 修复：补上 446 漏暂存的模块文件改动**（2026-12-05，versionCode 447）：
   446 的提交（`8045950`）是在 `git mv` 之后做的两处编辑**没有重新暂存**就提交的 —— 提交里
   `feature-browse/src/main/java/com/branchbase/ui/repository/MarkdownBody.kt` 仍是搬走时的原文
   （`import com.branchbase.R` + 两处 `stringResource(R.string.…)`），模块没有 `com.branchbase.R`，
   于是 CI `47500646543` 的 `android` / 四条 `android-variants` 编译腿 / `r8-floor` 全红
   （`Unresolved reference 'R'` ×3），Beta `47500646523` 已取消（本来也不会产出 tag）。
   **已推送的提交不改写、不 force-push**，所以按规矩补一个提交（`versionCode` +1 → 447）：

   - 模块文件补上那两处改动（`LocalBrowseStrings.current.text(BrowseTextKey.STATE_COMPLETED / ACTION_COPY)`，
     去掉 `com.branchbase.R` / `stringResource` 的 import，KDoc 同步）—— 与本地已验收的内容逐字一致；
   - 顺延后续批次：**B4b = 448**、**B4c = 449**（PLAN / 规格 §5 / §8 / BACKLOG / HANDOFF 同步改号）；
   - 版本号 447；本条与 ㉒ 的验收数字（`:app` 1703 / 0 / 1、`:feature-browse` 59 / 0 / 0、本机两个包
     体积与 `apk-stats`）除 `versionCode` 外不变 —— 446 那一版本地验收跑的就是这份内容。

   **踩点（本单最贵的一条）**：`git mv` 只暂存**搬走那一刻**的内容，之后对被搬文件的编辑**不会**自动进暂存区；
   提交前必须看 `git status --short` 的**第一列**（`R` / `M` / `A`）之外，还要看第二列 ——
   `RM` 表示「重命名已暂存、但还有未暂存的修改」，这时直接 `git commit` 会把旧内容提交出去。
   搬文件后一律 `git add <新路径>` 再提交。

EN: B4a fix — commit 8045950 (versionCode 446) staged the moved MarkdownBody.kt before its two edits were
staged, so the module still imported com.branchbase.R and CI 47500646543 failed to compile. This commit
(versionCode 447) adds exactly those edits (LocalBrowseStrings + the two BrowseTextKey lookups), which is
the content already verified locally; B4b / B4c shift to 448 / 449.

㉔ **B4b：`ReadmeWebView` 能力注入（`BrowseEnhancements` + `TranslateHost` / `ImageHost` 首次定义）**
   （2026-12-05，versionCode 448）：
   B4a 把 `MarkdownBody` 搬进模块后，本单搬**正文渲染器本体**（1,599 行）+ 它的 CSS 资产 + 字体 Web 常量，
   并把渲染器原本直接用的 **9 类 `:app` / `:translate` / `:imageviewer` 能力**全部改成注入
   （交接单列了 8 类，审计时补出第 9 类：鉴权头发放策略 `core/AuthHeaders.kt` 的 `authorizationFor`）。

   - **搬进 `:feature-browse`**：`ui/repository/ReadmeWebView.kt`（1,599 → 1,603 行）；
     `assets/github-markdown-light.css`（库模块 assets 会并进 APK —— 已用 `zipfile` 核过包里确有
     `assets/github-markdown-light.css`）；7 个字体 Web 常量（`WENKAI_*` / `USER_FONT_*` / `userFontWebUrl`，
     只有渲染器在用）拆进新文件 `ui/theme/ReadmeFontWeb.kt`，**包名保持 `com.branchbase.ui.theme`**
     （split package，B7 收敛），所以 `:app` 的字体单测 import 一行未改。
   - **首次定义（规格 §4.1 草案只有名字）**：`browse/BrowseEnhancements.kt` ——
     `BrowseEnhancements { translate: TranslateHost?, images: ImageHost? }`、
     `TranslateHost`（资产装载 / `@JavascriptInterface` 桥 / 命令 JS / 悬浮球会话）、
     `TranslateBubbleSession`（`bind` / `unbind` / `update`，快照按不可信输入由壳解析）、
     `ImageHost`（`@Composable Viewer`）；`browse/BrowseServices.kt` ——
     `BrowseServices`（引擎链接分类 / 鉴权策略 / 日志 / 玻璃栏安全阀 / 字体）、`BrowseFonts`、
     `BrowseFontPick`。
     **为什么必需能力合成一组**：拆成 5 个参数的话组合函数多 5 个必填参数、`:app` 的 5 处调用点逐个都要传；
     可选增强另走 `BrowseEnhancements`（lite 传 `null`）。
   - **lite 的退化路径**：`enhancements == null` 时翻译资产为空（页面没有译文脚本），
     点图退化成「外开浏览器」且仍走 `isSafeExternalUrl` 守卫 —— 规格 §2 的裁决落地。
   - **壳接线** `ui/repository/ReadmeShell.kt`（**必须与模块入口不同文件名** —— 同包同名文件会生成两个同 FQN
     的 facade 类 `ReadmeWebViewKt` = 重复类）：同名同签名的薄封装把旧 8 个参数原样转发，
     `:app` 的 5 处调用点**零改动**；`AppBrowseServices` / `AppBrowseFonts` / `AppBrowseEnhancements` /
     `AppTranslateHost` / `AppBubbleSession` / `AppImageHost` 逐项接上。
   - **`:app` 删除**：`ui/repository/ReadmeWebView.kt`（整文件搬走）、`ui/theme/BranchbaseFonts.kt` 里那 7 个常量。
   - 模块依赖新增 `androidx.lifecycle`（WebView 的暂停 / 恢复门控）与 `kotlinx-coroutines`（后台组装 / 翻译桥作用域）。

   **测试（按职责拆）**：4 个测试文件随代码搬进模块 —— `ReadmeDocKeyTest` 7 条、`ReadmeRenderUrlTest` 24 条、
   `ReadmeInterceptGuardTest` 2 条（规格 §5 点名迁入）、`WenkaiFontCssTest` 3 条（`wenkaiFontCss` 变模块 `internal`）；
   另有 1 条纯函数断言（「相对 url 按 README 所在目录绝对化」，直接调模块 `internal` 的 `absolutizeHtmlUrls`）
   从 `:app` 的 `ReadmeWebViewGuardSourceTest` 搬进模块（该文件剩 4 条接线钉子）。
   `:app` 新增 `ReadmeShellWiringTest` 2 条（模块不碰实现符号 + 壳每一项都接上）。
   7 个源码扫描测试的路径 / 断言跟着改：`FontWiringTest`（字体字节改走注入，壳侧钉 `BuiltinFont.file`）、
   `GlassBackdropTest`（安全阀改走注入，壳侧钉 `LiveBackdropGate.enter/exit`）、
   `AuthHeaderRedirectTest` / `ReadmeLifecycleTest` / `ReadmeReattachTest` / `ReadmeRenderAssetTest` /
   `ReadmeWebViewGuardSourceTest`（路径改 `../feature-browse/...`）。
   **新条数口径**：`:app` **1668 / 0 / 1 skipped**（1703 − 37 + 2）、`:feature-browse` **96 / 0 / 0**（59 + 37）、
   `:core-json` 14、`:editor` 17、`:joblogs` 22、`:downloader` 47、`:imageviewer` 10；
   `:translate` 本机仍有 9 条已知的中文方法名 `NoClassDefFoundError`（不算本单）。

   **本批改变了模块 ABI**（规格 §4.3）：新增 `BrowseEnhancements` / `TranslateHost` / `TranslateBubbleSession` /
   `TranslateAssets` / `ImageHost` / `BrowseServices` / `BrowseFonts` / `BrowseFontPick` + `ReadmeWebView` 的
   新签名（多两个参数）与 `ReadmeViewHolder`、全部 URL / 文档纯函数。
   验证：本机 `assembleDebug`（10m23s）与 `assemblePerfBeta`（16m42s）分开跑，两个包 `aapt2` 都是
   **versionCode 448**；debug 34,617,524 B、perfBeta **17,609,336 B**；`apk-stats` class_defs **6,277**、icons 0、
   `Lcom/branchbase/*` 11、`baseline.prof` 6,075 B / profm 727 B、四项断言通过；模块源码扫描
   （`:feature-browse/src` + `:core-json/src`）0 处 `com.branchbase.R`、0 处 `AppPrefs` / `SessionRepository` /
   `RustBridge` / `MotionRuntime` / `ElementMotion`、0 处 `ImageViewerDialog` / `TranslateRuntime` /
   `TranslateBridge` / `TranslatePage` / `TranslateSettings` / `LocalTranslateBubbleHost` / `LiveBackdropGate` /
   `Logger` / `FontRuntime` / `BuiltinFont` / `UserFonts` / `com.branchbase.core.authorizationFor`
   （`:core-json` 的 `optNonNullString` / `engineErrorStatus` 是 D6 ② 的单一真源，合法）；
   i18n / EN / variants / variant-matrix 门禁通过；未改 Rust（cargo test 未跑）。**真机冒烟未验**（识屏不可用）。

   **踩点（给 B4c 与后续）**：① **`collectAsState()` 对普通 `Flow` 必须给初值** —— 字体档位接口因此同时给
   `current()`（同步初值）+ `pick`（变化流）；只给流的话装了文楷的用户进正文页会先按系统字体渲染一帧、
   下一帧档位才到 → `loadKey` 变 → WebView 多重载一次（一次可见的字体闪）；
   ② **壳侧薄封装必须换文件名**（同包同名 → 两个 `ReadmeWebViewKt` → 重复类）；
   ③ **源码扫描钉子按字面量命中 KDoc** —— 模块 KDoc 里不能写 `RustBridge` / `TranslatePage` 这类实现符号名
   （443 就提醒过，本单又踩了一遍才清干净）；④ **安全策略注入而不是搬**：`authorizationFor` 留在壳的
   `core/AuthHeaders.kt`（下载器 / 账号检查共用同一份判据），搬进模块会复制一份策略。

㉕ **登录引导真机修复二：冷启动逆向揭示 / 切主题两次闪 / 交接帧形状**（2026-12-05，versionCode 449）：
   442 的 dev 包在真机上录了一段屏（`Record_2026-12-05-15-02-00_…mp4`，11.9s / 460 帧，冷启动 + 5 次点主题开关），
   逐帧量过（圆弧拟合误差 0.1–0.2px）解析出三处，都在 `ui/auth/BrandMoment.kt`。

   - **冷启动逆向揭示**：浅色冷启动会先整屏变暗约 0.12s，再有一枚暗圆缩回右上角开关（0.38s 里只有 6 个不同半径）。
     根因：`ThemeRevealHost` 的 `LaunchedEffect` **首次运行时 `state.claimed` 已经是 1** ——
     欢迎页的 `DisposableEffect` 在 apply 阶段同步认领，早于效果下一帧才跑 —— 于是 `claimed == 0` 那条兜底失效；
     `currentDark == outsideDark` + `r = 1` 落进「往回收」的动画，而那一刻被圆裁剪的是**反面主题**那份
     （`insideIsCurrent = false`）。浅色 = 整屏变暗再缩回开关，**深色冷启动 = 整屏白闪**。
     修法：补上落定护栏 `target == 0f && (r == 0f || r == 1f)` 直接返回（已落定就没有要动的）。
   - **切主题两次闪**：点一下先整屏变成新主题 0.12–0.17s → 闪回旧主题 1–2 帧 → 才从开关圆心扩散。
     根因：主题一变 `r` 还是 1 → 新主题整屏先画出来；效果晚一帧把 `r` 置 0，而
     `revealing = r > 0f && r < 1f` 把 `r == 0` 排除在外 → 仍是新主题整屏；动画第一帧 `r ≈ 0.005`
     才让旧主题铺底。修法：组合里把「主题已变、效果还没起跑」按 `r = 0` 画（`pending` / `rEff`），
     `r == 0` 也算「揭示中」。
   - **交接帧形状与圆心**：真机（OnePlus PJD110 / Android 16，640dpi）系统启动图标是 160dp 的**圆角方形**
     （圆角≈69dp，面积与圆角矩形拟合差 0.02%），App 画的是正圆 → 交接处「方 → 圆」跳一下
     （ROM 在两个窗口间做约 0.2s 交叉淡入，于是图标处出现一团灰色溶解）；且头几帧内容区比屏幕高约 12dp，
     圆心比系统图标低 6–18px（y 从 1206 漂到 1188）。修法：`HandoffIconCorner` 按厂商分档
     （ColorOS / OxygenOS 69dp，其余按圆）+ `iconShape` 圆角方形裁剪（扩成全屏时圆角等比放大到圆）+
     圆心取屏幕高度的中点（走 `LocalLayoutPlan.current.window.heightDp`，不自己读 `LocalConfiguration`）。
   - **测试**：`BrandMomentTest` 新增 3 条源码级钉子（落定护栏 / 主题已变而未起跑按 r=0 画 / 交接帧形状与圆心）。
     **新条数口径**：`:app` **1671 / 0 / 1 skipped**（1668 + 3）；其余模块不变。

   **未改变模块 ABI**（只改 `:app` 的 `BrandMoment.kt` 与它的钉子测试）。验证：本机
   `:app:testDebugUnitTest` 1671 / 0 / 1、`assembleDebug`（4m24s）通过；未改 Rust（cargo test 未跑）。
   **真机冒烟未验**（识屏不可用；本机不打 dev 包，三处只能靠 CI 的 beta 包复验）。
   **B4c 因此顺延到 450**（449 插了这一单）。

⑲ **B2b：阴影对 + `CardSurface` / `DrawerOptionRow` 搬进 `:ui-kit`**（2026-12-05，versionCode 443）：
   按 434 规格 §5 的 B2b，把 4 个文件共 **691 行**从 `app/src/main/java/com/branchbase/ui/` 搬到
   `ui-kit/src/main/java/com/branchbase/ui/`：`theme/CardShadow.kt`（210，`ShadowLayer` / `ShadowRule` /
   `CardShadowLevel` / `ShadowTint` / `LocalShadowTint`，全部 public）、`theme/CardShadowModifier.kt`
   （334，`Modifier.cardShadow` + 一批 `internal` 辅助 `ShadowLayerPx` / `toPx` / `paintShadow` /
   `shadowPath` / `ShadowCache`）、`CardSurface.kt`（56，唯一的 `cardSurface()` + `CardShape` /
   `CardElevation`）、`DrawerOptionRow.kt`（91）。行为零变化；Kotlin 包名不变（跨模块 split package，
   B7 收敛），`:app` 的 import 一行未改。

   **三颗可见性钉子（比 434 / 436 的审计多一颗）**：
   ① `sigmaToMaskFilterRadius` 由 `internal` 转 **public** —— `:app` 的 `CardShadowSpecTest`
      （「模糊半径与 sigma 的换算是 CSS 语义」）引用它，跨模块读不到 `internal`；它是纯数值换算
      （无状态、不读设置、不碰 `R`、不碰动效运行时），公开它不产生第二套模糊语义
      （`BlurMaskFilter` 仍只出现在 `CardShadowModifier.kt` 一处）。
   ② `DrawerOptionRow` 由 `internal` 转 **public** —— `:app` 有 8 处调用点（`log/LogScreen.kt` 6 处、
      `notification/NotificationPanel.kt` 2 处），跨模块读不到 `internal`，而本批要求 `:app` 源码不动；
      它本来就是两页共用的组件，参数里没有 `R`、设置或动效运行时。
   ③ **`LocalIsDarkTheme` 的声明从 `:app` 的 `Theme.kt` 搬进 `:ui-kit`（新增 `theme/IsDarkTheme.kt`）**
      —— 434 / 436 的「`CardShadow*.kt` 对 `:app` 零耦合」审计**漏了它**：阴影引擎要读它（深色下换
      `ShadowTintDark` 并按 `CardShadowLevel.DARK_ALPHA_SCALE` 压一档不透明度），跨模块读不到 `:app`
      的声明。包名 / 默认值（`false`）/ FQN 都没变，所以 `:app` 的 provide 点（`Theme.kt` 的
      `LocalIsDarkTheme provides dark`）、6 个 `:app` 文件与 2 个测试的引用一行未改；**`:app` 侧只删掉
      `Theme.kt` 里那一行声明**（`staticCompositionLocalOf` 的 import 仍被 `LocalThemeMode` 用着）——
      这是本批唯一一处 `:app` 源码改动。

   **两个源码扫描测试留在 `:app`，路径改读模块（条数不变）**：
   - `CardShadowSourceTest`：改成同时扫 `app/src/main/java` 与 `../ui-kit/src/main/java` **两个根** ——
     只扫 `app/` 的话「模糊只有一个出口」会直接变成「一个都没有」（`BlurMaskFilter` 归零），
     而 `:ui-kit` 会成为「绕过四参数」的盲区；扫两个根后该断言仍钉住 `["CardShadowModifier.kt"]`，
     裸 `shadow(` 仍是 0 处。
   - `CacheIoSourceTest`：「卡片面不再重复 clip」改读
     `../ui-kit/src/main/java/com/branchbase/ui/CardSurface.kt`。

   **本批改变了模块 ABI**（规格 §4.3 的口径）：`:ui-kit` 新增三个公开符号 ——
   `sigmaToMaskFilterRadius`、`DrawerOptionRow`、`LocalIsDarkTheme`。
   baseline profile 无 `CardShadow*Kt` / `CardSurfaceKt` 条目，不用改。
   验证：`:app:testDebugUnitTest` **1733 / 0 / 1 skipped**（条数未变），`:editor` 17、`:joblogs` 22、
   `:downloader` 47、`:imageviewer` 10（均 0 失败）；本机 `assembleDebug` 与 `assemblePerfBeta` 分开跑，
   两个包 `aapt2` 都是 **versionCode 443**；`apk-stats` class_defs **6,255**、icons 0、
   `Lcom/branchbase/*` 11、`baseline.prof` 5,983 B / profm 721 B、四项断言通过；模块源码扫描
   0 处 `com.branchbase.R`、0 处 `AppPrefs` / `SessionRepository` / `RustBridge` / `MotionRuntime` /
   `ElementMotion`；i18n / EN / variants / variant-matrix 门禁通过；未改 Rust。
   **真机冒烟未验**（识屏不可用）。

⑰ **登录引导重构（方向「暗场点亮」）+ 权限核对**（2026-12-05，versionCode 441）：未登录那条链路整条重做 ——
   启动 → 欢迎页 → 两种登录方式各自的介绍页 → 设备码等待 / 密钥填写 → 换取令牌 → 主界面，外加失败页与
   GitHub 文档弹层。

   **品牌时刻**（只在首次安装完整播放，2170ms）：t=0 画的就是系统启动画面（Android 12+ 每次冷启动都有、
   不可关闭）—— 窗口底色（运行时读 manifest 的 `windowBackground`）+ 160dp 图标圆 + 112dp 白色字形；
   随后图标圆扩张成全屏暗场 `#0D1117`、同一个字形 112→168dp 移到品牌位；一道光沿「基点 → 主线 → 曲线」
   点亮；分支端点放环；（仅 App 浅色）以端点为圆心揭示成亮场；名称 / 标语 / 两张入口卡 / 主题开关依次显现。
   所有量都是时钟 `t` 的纯函数（`withFrameMillis` 推进，不用 `Animatable`）—— 截帧 / 打断都从当前 `t` 续着画。
   之后的冷启动只播「交接帧 120ms → 两张卡错峰」；首启键 `brand_moment_played` 播完才落盘（中途被杀下次重播）。
   160 / 112 两个数按启动画面规范推出来，**未在真机上量过**（量到不同值只改那两个常量）。

   **权限核对**：登录成功只说明「令牌有效」、不说明「权限给全了」—— 授权登录的换令牌响应本来就带 `scope`
   （此前只被解析、没人读），经典密钥的权限是用户在网页端自己勾的（App 只是预填八项），漏勾很常见；
   而缺了权限不会立刻报错，要等用到那个功能才撞 403 / 404。新增纯函数 `checkLoginScopes`（必需 4 项
   `repo` / `read:user` / `read:org` / `notifications`，其余 4 项可选；`null` / 空串一律判「无法核对」、
   绝不判缺失；`public_repo` 不算 `repo`）+ `LoginState.ScopeGate`（缺必需项时拦截，**会话尚未落库**，
   `继续使用` 才落库）+ 拦截页 + 账号抽屉里的「已授予的权限」子页。授权登录读令牌响应自带的 `scope`
   （**零额外请求**），密钥登录读 `x-oauth-scopes` 头。

   **其余**：等待态不用 Material 转圈，统一成 `WaitingGlyph`（30% 描边的分支字形 + 沿「主线 → 曲线」循环走的
   光点，1.6s；信息性动画，不随动效档位关）；主题切换在欢迎页做圆形揭示（圆心 = 主题开关中心）；
   新增 5 个源文件 2,030 行（`BrandMoment` 713 / `LoginComponents` 596 / `ScopeScreens` 303 / `WelcomeScreen` 314 /
   `ScopeCheck` 104）+ 3 个钉子测试 523 行；步骤图标取消后 `ContentPaste` / `OpenInBrowser` / `Password` /
   `Shield` 无人引用，按流程重新生成图标清单 119 → 115；12 条中英文案 + `tools/i18n/strings.tsv` 同步。
   规格：`docs/specs/login-onboarding-design.md`（168 行）；动效上相对 `ui-design.md` §3 的例外写在那份文档的
   「品牌时刻」一节。
   验证：`:app:testDebugUnitTest` 全量 1732 条（0 失败 / 1 既有 skipped）；真机 dev 渠道（`com.branchbase.dev`，
   独立包名，不碰正式版 / beta / perf）反馈「首次启动动画丝滑、UI 符合预期」。未改 Rust。

⑱ **登录引导真机修复八处**（2026-12-05，versionCode 442）：441 的 dev 包在真机上跑出来的八个问题，按发现顺序 ——
   ① 欢迎页内容被同色遮罩盖住：`RevealCover` 的 `graphicsLayer { alpha }` 写在 `background()` 之后，
      alpha 只作用在遮罩自己的（空）内容上，底色永远不透明 —— 名称、标语与入口卡全被盖没。改成 alpha 在前、
      底色在后。
   ② 权限误判：GitHub 发令牌时会把被其它 scope 隐含的那些归一掉（请求 `user,gist,user:email` 只拿回 `user`
      与 `gist`），八项都申请了却被判缺 `read:user`。按 GitHub 文档补覆盖关系：`user`→`read:user`、
      `admin:org` / `write:org`→`read:org`、`project`→`read:project`、`repo`→`notifications`（`public_repo`
      仍不覆盖 `repo`），+4 条单测。
   ③ 再次启动字形「出现后立马展开」：冷启动原本是交接帧停 120ms 直接跳终态，像掉帧。改成字形从交接位滑到
      品牌位（260ms）；App 深色时暗场从图标圆扩开盖住浅色底（否则深色用户每次冷启动先白一下），App 浅色时
      图标圆原地淡出。
   ④ 从介绍页返回 / 主题切换时重播交接帧（闪一下启动图标）：加进程级 `BrandSession`，只有本进程第一次组合
      欢迎页才算冷启动。
   ⑤ 主题切换连点像闪屏：揭示改成可打断的连续揭示（连点时圆往回收 / 继续扩，而不是「落定再重开」），整段
      520→700ms。
   ⑥ 切页闪白（深色下刺眼）：登录流程与账号页的切换器外垫一层随主题走的画布底色 —— 同级切换走 fade-through，
      中间有意留一段空白，那一刻露出的是窗口底色（由 manifest 主题决定、不跟 App 主题走）。
      **闪白是真机上看到的；成因是按切换器推的，未在真机上直接确认是哪一层**，待复验。
   ⑦ 宽屏入口卡铺满整屏：`fillMaxWidth().widthIn(max = 360.dp)` 顺序反了，上限被 `constrainWidth` 夹回父宽。
   ⑧ 终态帧在 App 浅色下铺满暗场层（黑底 + 白卡 + 黑字形，从介绍页返回或主题切换后出现）：暗场层的绘制条件
      从 `!darkCovered` 换成 `darkAlpha > 0f` 时，`brandFinalFrame` 的 `darkAlpha` 仍写死 1f，而终态的亮场层是
      **透明**的。改成按主题分档（浅色 0f），+1 条钉子。
   验证：`:app:testDebugUnitTest` 全量 1733 条（0 失败 / 1 既有 skipped）；`:app:assembleDev` 通过，dev 包已装真机
   复验 ⑧。①–⑤⑦⑧ 有真机现象；⑥ 待复验。

⑯ **`package-perf` 腿改只读构建缓存（砍掉腿尾 2.2m 的缓存上传）**（2026-12-05，versionCode 440）：
   439 的实测暴露了一个尾巴：`package-perf` 的 APK 早就打好了（`Package perf` 4.1m，与 438 的 3.9m 持平），
   腿尾却挂着一次 `~/.gradle` 上传（`Post Run setup-branchbase-env` **2.2m**，其它腿只有 0.3m），
   而 `publish-perf` 要等整条腿结束 —— 于是整条 Beta 从 9.8m 变成 12.3m。
   改法：`package-perf` 的 `setup-branchbase-env` 用 `gradle-cache-read-only: true`。
   **为什么可以只读**：**编译阶段**的缓存已由 `compile · perfBeta`（仍可写）写入，CI 的
   `android-variants (release / perfBeta)` 也仍可写；这条腿只产出**打包阶段**（dex / R8 / 资源压缩 /
   art profile / mapping）的产物，而这些任务的输入每次 commit 都变、几乎不会命中。
   **后果**：未变模块（`:theme-api` / `:ui-kit` / `:editor` 等）的 dex / merge 任务会失去跨 run 命中机会
   （这些任务本身很快）；perfBeta 附件预计早约 2 分钟补上，Beta 墙钟预计回到 ~10m。
   **若实测没有收益就在下一单撤掉。**
   验证：YAML 解析通过（`package` 仍可写、`package-perf` 只读，两条腿各 13 步）；i18n 与 EN 门禁通过；
   `variants-test.sh` / `variant-matrix.py --check` 全绿（未动注册表）。本单无 Kotlin / 资源 /
   Gradle 构建输入改动，本地不重打 APK；真机冒烟未验（识屏不可用）。

⑮ **Beta 两段式发布（先发三个渠道，perfBeta 好了再补）**（2026-12-05，versionCode 439）：
   438 之后 Beta 的关键路径仍是「`publish` 要等全部 4 条 package 腿，而最慢的是 `package · perfBeta`
   （5.1m，其中 R8 段 3.9m）」—— 三个常用渠道早就跑完，却要陪 perfBeta 等到最后。
   本单把发布拆成两段：
   ① `package` 矩阵改为**除 perfBeta 外的三条腿**（debug / dev / trial），新增 `package-perf`
      只跑 perfBeta 那一条（步骤与 `package` **逐字相同**；YAML 不支持锚点，抽 reusable workflow 会把
      发版链路拆到两个文件，风险大于收益 —— 以后改 package 步骤要两处都改）；
   ② `publish`（第一段）只发三个渠道 + 签名指纹；新增 `publish-perf`（第二段）只把 perfBeta 的 APK
      **追加到同一个 release**（`gh release upload --clobber`），不重写发布页正文、不碰 beta 分支
      （避免与第一段抢 —— 第一段已经提交 `.so` + `verify/signature.txt` 到 beta 分支）；
   ③ 两条腿与两段清单**仍由变体注册表推导**：`variant-matrix.py` 新增 `--only` / `--exclude`
      （未知 id 直接失败，避免拼错时悄悄少发一个渠道）；`variants-test.sh` 钉住两条 package 矩阵
      （3 + 1）与两段附件清单（4 + 1），以及「未知 id 必须失败」。
   **后果与边界**：
   - 拿到 debug / dev / test 三个渠道的时间从 ~9.8m 降到约 6.9m；
   - **最终附件数仍是注册表清单的 5 个**（8 / 5 契约不变），但发布页会**短暂只有 4 个**；
   - `package-perf` 失败时 `publish-perf` 被跳过，发布页停在 4/5（需要重跑或人工补）；
   - 正式版 `build-release.yml` **未改**（仍是单段发布）；
   - 回滚：删 `package-perf` / `publish-perf` 两个 job、把 `package` 矩阵的 `--exclude perfBeta` 去掉、
     `publish` 的三处清单改回 `publishFiles` 即可。
   验证：三个 workflow 过 YAML 解析器；`package` 与 `package-perf` 的 13 个步骤逐字一致（脚本比对）；
   生成器两段清单与矩阵输出核对（3 腿 / 1 腿；4 行 / 1 行）；`variants-test.sh` 与
   `variant-matrix.py --check` 全绿；i18n 与 EN 门禁通过。本单无 Kotlin / 资源 / Gradle 构建输入改动，
   本地不重打 APK；真机冒烟未验（识屏不可用）。

⑭ **构建提速第二单（rust 门禁路径触发 / dev·trial 只读缓存 / perfBeta 抬内存实验）**（2026-12-05，versionCode 438）：
   437 之后 CI 的关键路径变成 `rust` 3.9m，Beta 仍是 10.3m。本单再削三处，**每处都写清后果**：
   ① **CI 的 `rust` job 改路径触发**：`changes` job 增加 `rust` 判定（`core/**`、`Cargo.toml` /
      `Cargo.lock`、`app/src/main/java/com/branchbase/core/RustBridge.kt`（JNI 签名契约）、
      `tools/build/build-core.sh`、`ci.yml` 自身、`setup-branchbase-env`），变了才跑，外加每天 03:00 定时
      与手动触发；拿不到 base 一律跑。**后果**：纯 Kotlin / 文档 push 不再跑 `cargo check / test / clippy`；
      Rust **编译**错误仍由 Beta 的 `core` job 每次 push 抓（它每次都编 `.so`），**测试**回归由每日定时
      与下一次碰 Rust 的 push 兜。判定逻辑本地 14/14 用例验证。
   ② **CI 的 `dev` / `trial` 编译腿改 `gradle-cache-read-only: true`**：省掉每条腿末尾 1–2.7 分钟的
      `~/.gradle` 上传。**后果与边界**：`dev` / `trial` 是 `initWith(debug)`，它们的模块产物（debug 变体）
      由 `android`（debug）腿写，所以可以只读；**`release` / `perfBeta` 保留写权限** ——
      它们拥有 **release 变体**的模块产物，改成只读就没人写那份缓存，以后每次都要重编模块。
   ③ **Beta 的 `package · perfBeta` 抬 JVM 内存（实验）**：这条腿的时间几乎全在 R8
      （436 / 437 实测 `Package perf` 4.5m），而 CI runner 有 16 GB；把 daemon 堆从项目默认 3072m 抬到 6g
      （`GRADLE_OPTS=-Dorg.gradle.jvmargs=-Xmx6g -XX:MaxMetaspaceSize=1g`，只 perfBeta 那条腿）。
      **后果**：CI 不再代表**本机**下限（本机仍是工具链默认 1536m）—— 本机下限继续由 `r8-floor` 门禁钉
      （R8 输入变化 + 每天 03:00 定时）。**没有明显收益就在下一单撤掉。**
   **本单不做**（覆盖面 / 结构取舍，另议）：砍 CI 的 `dev` / `trial` 编译腿（PR 上会失去这两条腿的编译覆盖，
   Beta 只在 push main 时跑）；Beta 的 `compile` 与 `package` 合并成一个 job（省约 0.5m，代价是失去
   「只编译」的快速失败段）；Beta 的 `compile` 拆成 4 个具名 job 让 `package` 只等自己那条（省约 0.4m，
   YAML 与注册表复杂度上升）。
   验证：三个 workflow 过 YAML 解析器；`rust` 判定 14/14 用例通过；`variant-matrix.py --check` 与
   `variants-test.sh` 全绿（未动注册表）；i18n 与 EN 门禁通过。本单无 Kotlin / 资源 / Gradle 构建输入改动，
   本地不重打 APK；真机冒烟未验（识屏不可用）。

⑬ **构建提速单（本地快循环 + CI / Beta 流水线）**（2026-12-05，versionCode 437）：
   用户提出「本地 10 分钟编译嫌慢、远端 CI 每次 10 分钟」，本单按实测数据砍三处，**不改任何 JVM 参数、
   不碰 1 GB 内存纪律**。实测基线（436 的两个 run，`gh run view --json jobs`）：
   CI `r8-floor` **5.2m**（关键路径）/ `android-variants(perfBeta)` 4.7m / `android` 4.0m / `rust` 3.8m；
   Beta 关键路径 = `core` 1.0 + 最慢 `compile` 3.3 + 最慢 `package` 5.5（perfBeta，R8 + 资源压缩 +
   baseline profile 4.5m）+ `publish` ≈ 10m，且 `package` 要等**全部** `compile` 腿。
   落地：
   ① **修 compile→package 交接清单的漏**（B1 / B2a 留下的口子）：两个发版 workflow 的交接 tar
      逐模块硬编码，缺 `theme-api/build` / `ui-kit/build`（4,753 行），package 节点拿不到产物只能重编。
      改为**从 `settings.gradle.kts` 的 `include(":x")` 推导模块清单**（本地干跑验证：10 个路径，
      含两个新模块），以后加模块不会再漏；`.gradle` 与根 `build` 仍强制带上，解析不到模块时直接报错退出。
   ② **`r8-floor` 改条件触发**：新增 `changes` job 用 `git diff --name-only` 判定
      「R8 相关输入」（`gradle/**`、`gradle.properties`、`settings.gradle.kts`、任意 `build.gradle.kts`、
      `app/proguard-rules.pro`、两处 baseline profile）是否变化；变了才跑，外加**每天 03:00（UTC+8）定时**
      与手动触发，拿不到 base（首推 / force-push）一律跑。定时触发时其它 job 全部跳过。
      纯 Kotlin 改动不再每次跑它（真跑 R8 的覆盖没丢：Beta 的 `package · perfBeta` 每次 push 都跑）。
      判定逻辑本地 16/16 用例验证；三个 workflow 用 YAML 解析器校验通过。口径同步 `BUILD-NOTES` §11.3。
   ③ **本地快循环** `tools/build/fast-check.sh`：只走单槽 `android-build`（绝不裸跑 gradle）；
      默认只 `:app:compileDebugKotlin`（保留配置缓存），`--tests` 按 `git diff` 推导受影响模块的单测，
      `--apk` / `--perf` / `--all` 才打包（两个 APK 分开两次调用，APK 才加 `--no-configuration-cache`）。
   ④ **定位并修掉本地慢的真因**：实测一次「什么都没改」的 `:app:compileDebugKotlin`（75 个任务里 72 个
      up-to-date）仍要 **4m44s–5m31s**，真正执行的 3 个任务是 `:app:generateDebugBuildConfig` →
      `:app:kspDebugKotlin` → `:app:compileDebugKotlin`。根因：`app/build.gradle.kts` 的
      `buildTimestamp()` 默认取**当前时间**注入 `BuildConfig.STANDARD_VERSION`，而 BuildConfig 是
      Kotlin 编译的输入 —— **每次构建都重生成 BuildConfig，连带 KSP + `:app` 全量重编**。
      修法：`fast-check.sh` 在「编译 / 单测」那几次把 `BRANCHBASE_BUILD_TIME` / `BRANCHBASE_GIT_HASH`
      **钉在 HEAD 的提交时间 / 哈希**上（打 APK 的那几次不钉，时间戳必须刷新）。
      对照实测（同一台机、参数完全相同）：钉住后第 1 次 3m16s（时间戳换过一次），
      **第 2 次 51s、75 / 75 全部 UP-TO-DATE、配置缓存复用** —— 迭代从 5m31s 降到 51s。
      另：`Starting a Gradle Daemon, 3 busy and 2 stopped Daemons could not be reused` 说明 daemon
      也在反复冷启（并发会话 + 1 GB 内存）。**没有动任何 JVM 参数**
      （`BUILD-NOTES` §11.3 已证伪 640m；1536m/512m 是实测下限）。
   ⑤ **模块契约加 ABI 口径**（规格新增 §4.3）：拆模块的收益只在「改动不改变模块公开 API」时兑现
      （依赖方 UP-TO-DATE / FROM-CACHE）；R8 / dex 是 whole-program，不会因为拆模块变短。
      每批验收另记两项：本批是否改了 ABI、CI / Beta 关键路径耗时。
   验证：三个 workflow YAML 解析通过；交接脚本与 r8 判定逻辑本地干跑通过；`fast-check.sh`
   `--print` / 改动模块推导（含临时探针，已清理）验证通过；`variants-test.sh` /
   `variant-matrix.py --check` 不变（未动注册表）；i18n 与 EN 门禁通过。
   **本单不含 Kotlin / 资源 / Gradle 构建输入改动**，因此本地不重打 APK（体积与类数以 CI 为准），
   真机冒烟未验（识屏不可用）。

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

### 1.4.100

**消息页「专精查看」闭环：PR 评审状态轴（待我审批 / 待复审）、未解决讨论、标签 / 里程碑、等我审批优先。**

① **评审状态轴（P1 纯逻辑）**：「待我审批」不是一个状态 —— 首次待审 / 已打回 / 批准后作者又推了
提交（审批过期）/ 草稿 / 已合并 / 已关闭，分属**四条独立轴**（生命周期 / CI / 我的评审 / 整体结论）。
新增 `NotifReviewStage` 七态与 `stageOf()`，优先级即产品决策（关闭 > 草稿 > 我打回 > 我批准 >
被请求未审 > 未知）；CI 刻意**不参与派生**（它是并列信息，只用于排序与角标）；
`staleAfterPush` 留 1 秒余量（`submittedAt` / `committedDate` 是秒级 ISO，严格大于会把「刚审完」
误判成过期）。

② **富化接线（P2）**：只对**当前可见的 PR 行**批量取数（每批 20 个别名，每 PR 约 2 点），
内存缓存 TTL 90 秒、失败退避 5 分钟、解析在后台、批间 150ms；换账号先清缓存（store 不带账号维度）。
关注点新增「待我审批」= `waitingOnMe`（首次 + 复审），**不退回** `reason == review_requested` 的近似；
行内徽标只表达「我的下一步」（待审批 / 待复审 / 等作者），整体结论不上行。

③ **标签 / 里程碑 + 排序（P3）**：候选值取自当前已富化的 PR（标签取前 12、里程碑前 8），
放在抽屉「更多」段；没有富化结果时整段不出现。这两维只存会话（候选集随滚动变化，持久化会指向
一个还没核对到的标签）。新增 `NotifSort.REVIEW_FIRST`（等我审批优先），没有 meta 的行排在后面
而不是被藏起来。

④ **未解决讨论（P4）**：`reviewThreads(first:50) { nodes{isResolved} pageInfo{hasNextPage} }`，
**按需**扫描（选中该关注点才发请求）、TTL 5 分钟、失败退避 10 分钟、每批 10 个 PR；
超过一页时行内显示「未解决 N+」（下界不当确数）。

⑤ **贯穿 P1~P4 的一条口径：不知道 ≠ 没有。** 富化 / 扫描未完成时，计数不显示数字、
空列表显示「正在核对未解决讨论…」、缺节点不补默认值、拿不到的条目不出现在结果里。

⑥ **修掉的真机问题**：
- **已读后残留「✓ 已读」色块**：`SwipeToDismissBox` 停在 `EndToStart` 时行被标已读，
  `enabled` 变 false 而状态还是「已滑出」→ 屏幕上只剩一块无内容的背景。改为
  `key(enabled) { rememberSwipeToDismissBoxState() }`，并让背景**只在 `Settled` 时绘制**；
- **i18n 门禁**：补齐消息页新文案的 17 条英文（含「发布」复用 `nav_releases` 的重复字面量处理）
  与保存视图的空名提示，`check-i18n.py --min-coverage 100` 回到通过。

**验证**：`assembleDebug` 通过；`:app:testDebugUnitTest` 1421 tests / 0 failures / 1 skipped；
新增 `NotificationReviewStateTest`（优先级表 / 过期余量 / 团队 reviewer / CI 归一化 / 批量切分与转义 /
节点缺失 / 三态计数 / 未解决下界）与 `NotificationFocusTest` 的「待我审批只认富化、不认 reason」5 例；
i18n 100%。设计与分期见 `docs/specs/notification-review-state.md`（末尾列了 8 条暂存的后续优化）。

### 1.4.99

**消息页风格统一：悬浮球 + 锚定弹窗换成「三语义动作条 + `CardDrawer` 抽屉 + 高密度浮层卡」，并新增「关注点」轴与「保存视图」。**

① **入口层**：右下角悬浮球（Tune ✕ 两态 + 维度角标）与自绘锚定面板（遮罩 + 圆角卡片 + 45° 指示箭头）
一起删除，改成标题行下面一行**三张语义图标小卡**（筛选 / 刷新 / 已读，`FloatingCardButton` + `TintChip`，
与仓库页「星标 / 复刻 / 关注」同构）；筛选升起 `CardDrawer` 抽屉，内含 `CardSegments` 分段弹簧控件
（分类 / 类型 / 视图 / 更多）、搜索卡（标题 / 仓库 / 编号本地过滤）与方块标签。
旧面板里那套 `CategorySegment` / `PanelChip` / `PanelSection` / `LayoutOption` / `NotifScrim` /
`NotifPanelAnimated` 全部下线 —— 它们与全 App 已经收敛的原语重复，且面板靠箭头与球互相指认、
反复遮挡列表。

② **列表形态**：「行 + 1dp 分隔线」改成**浮层卡**（`cardSurface`，12dp 圆角 / 3dp 卡距 / h12·v9）；
分组布局的**分组头也变成浮层卡**（此前是 8dp 圆角 + 纯底色，浅色下白压白、读作「一串裸文字 + ›」），
组内行不再额外缩进一圈。保留用户明确要求的两个识别特征：左侧 4dp 未读滑块（overlay 绘制）、
右滑「✓ 已读」。折叠计数 `×N` 从图标右下角挪到标题行句末（原来压住图标下半个圆角）。

③ **手势语义**：左滑**丢弃**对所有分类开放（带 5 秒撤销；以前只在「已完成」接线），右滑仍为标记已读 ——
卡片化之后，「在全部 / 参与里右滑」只是去掉未读标记、行不消失，读起来像「滑了没用」。

④ **「关注点」轴（新）**：[`NotifFocus`] 六组与状态轴**正交** —— 待我处理（review_requested /
assign / mention / team_mention）、有人回复（comment）、CI（ci_activity）、发布（Release）、
安全（security_alert / 两种漏洞类型）、我创建的（author）；多选并集、空集不筛、未知 reason 不落进待办。
计数口径刻意分开：分类计数**套用**关注点，关注点计数**不套用自己**（否则勾选 CI 后其余五个瞬间变 0）。

⑤ **保存视图（新）**：把分类 + 关注点 + 类型 + 时间 + 排序五维整套存成命名视图，搜索卡下面一排标签
一点即切、✕ 删除；命名用抽屉内联输入（不叠第二个 Dialog）；同名覆盖。默认名自动拼（`未读 · 待我处理`）。

⑥ **按账号持久化**：[`NotifFilterStore`] 以 `host|login` 分桶存筛选口径与保存视图 ——
换账号 / 换 host / 杀进程重进各用各的，不再出现「切到 B 号被 A 号的类型筛选清空列表」。
显示模式仍归 `NotifLayoutRuntime`（全局真源，设置页同写），搜索词不存（临时动作）。

⑦ **修掉的真机问题**：
- **已读卡点了没反应**：未读为 0 时按钮禁用且无任何解释 → 改为始终可点、计数恒显示（含 0），
  无未读时 toast 并顺带拉一次服务端 `mark-all-read` 自愈本地/远端不同步；
- **分组视图丢弃后残留一条红底**：分组内的行由普通 `for` 产出、没有 `key`，丢弃首行后
  后续行按位置复用组合槽，把上一行「已滑出」的 `SwipeToDismissBoxState` 继承了下来 →
  四处行产出点全部 `key(n.id) { rowContent(n) }`；
- 折叠行的本地已读 / 丢弃按 `allIds` 展开（以前只动代表那条，刷新后组内剩余的重新冒出来）；
- 搜索无结果时不再误报「你已看完所有消息」，改为「没有匹配的消息」；
- **分页 footer 不再撒谎**：原先非加载态画一行**不可点**的「加载更多」（自动触发一失效就永久停在那儿，
  读起来是「还有更多，点我」，点下去毫无反应）→ 现在加载中写「正在加载更早的消息…」，
  非加载态是一个**真的能点**的「加载更早的消息」按钮。

**验证**：`assembleDebug` 通过；`:app:testDebugUnitTest` 全绿；新增 `NotificationFocusTest`（7 例，
钉住六个关注点的边界、并集/空集语义、未知 reason 不误判）；`GlassBackdropTest`
「消息页贴底浮动件必须让开悬浮栏」按新结构改写 —— 除了继续钉多选条/撤销条让位，现在还会拦住
「悬浮球与锚定面板悄悄回来」。

### 1.4.98

**本地仓库改版：浮层卡列表 + 仓库操作弹窗 + 曲线 Git 基础 + 可搜索选择抽屉；「回退 Git 化」下线。**

① **列表页**：绿色整条「＋拉取仓库」换成 60dp 浮层卡（`TintChip(ACCENT)` + 说明 + 箭头）；
描边行换成 38dp 浮层卡（owner 方块头像 / 名称 / 分支胶囊 / 未推送或落后状态 / 更新时间 / `⋯`），
点整卡与 `⋯` 同目标；页头右上 `ⓘ` 打开 Git 基础，说明文案从页内收进弹窗；空态只留「拉取仓库」一条路。

② **仓库操作弹窗**：头像 + 全名 + 分支 + 状态徽标（与「与远端一致」同款带底色徽标，含「头像已缓存 /
刷新头像」）+ 团队开发推荐条 + 「进入 Git 工作台」唯一实心按钮 + 更新/推送/提交/撤销四格 +
删除整行 + 本地分支 / 上游两行；高度封顶 90% 屏高，动作格用独立 `--tile-bg` 令牌（深色 #21262D +
描边），避免深色下与卡面同色糊成一片。

③ **Git 基础弹窗**：曲线升起（振幅 90→26dp，同时收圆角），8 张可展开卡，每卡带「推荐做法」，
分支卡是「团队开发推荐（建分支 → 推送 → 合并进 main）」；首次进入自动弹一次
（`local_repo_basics_seen`）；标题/关闭钮用 `windowInsetsPadding(statusBars)` 避开系统栏。

④ **选择要拉取的仓库**：居中 4 行小窗换成整高抽屉（88%），搜索用通用搜索卡；
分组按访问身份：已在本地 / 账号持有 / 协助者 / 团队 / 只读（`repoAccessKindOf` 纯函数），
组内按推送时间倒序；筛选为小方块标签 + 「不含复刻」；数据源改为
`getJson(MY_REPOS_PATH)`（服务端 `sort=pushed`，此前 Rust 模型无 `pushed_at`，客户端等于没排）；
加载态是圆圈动画并显示「正在读取你的仓库…」。

⑤ **删除与回退**：「回退 Git 化」整页下线（三个选项分别是空操作 / 留下内部存储的孤儿 / 就是删除），
删除确认统一为：未推送提交 + 工作区改动 + 「先推送」出口 + 仍要删除；同时移除工作台里的
`GitOutlet.Rollback` 与两个宿主的 OutletRollback 路由。

⑥ **推送与撤销**：推送改为预览页（目标分支/上游、领先落后、待推送提交、工作区改动不会被推；
无上游→设置上游、远端领先→先更新、无提交→禁用）；撤销页补「涉及的文件」卡（读 HEAD diff，最多 8 条）。

⑦ **owner 头像**：新增 `OwnerAvatarCache`（按 owner 拉一次并落盘，6h TTL 后重取，失败回落首字母），
`Avatar` 增加 `shape` 参数以渲染 10dp 方块；选择抽屉里只读缓存地址，避免逐仓请求。

**验证**：`:app:compileDebugKotlin` / `assembleDebug` 通过；`GitWorkbenchWiringTest` 185 项、
`BackConsumptionTest` / `SettingsSpecTest` 等 231 项全绿；新增 `RepoAccessKindTest` 6 例；
i18n 新增约 100 条中英文资源并同步 `tools/i18n/strings.tsv`（`check-i18n.py` 通过）。

### 1.4.97

**分支管理 / 分支对比改成「浮层卡 + 三语义图标」：分支行 38dp、文件头 36dp、选择器合成一张卡、摘要压到 58dp、diff 走紧凑档；两页都进深色板。**

① **分支管理（决策一/二）**：`BranchManageRow` 从扁平行换成 38dp 浮层卡（`cardSurface()`，卡距 4dp）；
默认 / 受保护 / 普通三档用 `TintChip` 的 `ACCENT` / `WARNING` / `NEUTRAL_SUBTLE`，名称后的
`TintTag` 只留状态文字，不给整行上色；行尾只留「对比」，「设为默认 / 删除」收进 `⋯` 的
`DropdownMenu`（写操作仍按 `canPush` 门控，受保护分支仍无删除入口）。新建分支从整行描边按钮
换成 38dp 卡；对比入口是 48dp 卡。

② **分支对比（决策三）**：选择器合成一张 48dp 卡；摘要 58dp + 三枚语义统计
（`SUCCESS` 领先 / `DANGER` 落后 / `ACCENT` 文件数，分叉 `DONE` 标签）；提交收成一张可折叠卡；
每个文件差异一张浮层卡，文件头 36dp，diff 走 `DiffLineRow(compact = true)`
（25dp 行号列 / 10.5sp / hunk 边距 10dp）—— 仍与本地 diff 页共用同一份渲染，不另画一遍。

③ **共享件**：新增 `TintTag`（9sp / 同色 12% 底 / `TintRole.textColor()`），与 `TintChip` 同一套
语义角色；两页都没有新增硬编码色值，深色模式自动取 `PrimerPalette` 的深色板。

④ **选择器底色与分支抽屉**：两个分支选择器的**整个字段（标签 + 值）**常驻 `ACCENT` 8% 底、
按下 16%（`interactionSource` + `animateColorAsState`，`indication = null`）—— 红框里不再是裸文字；
中间的上下箭头圆钮换成文字「切换」按钮（12% / 按下 20%）。点选择器不再弹 `DropdownMenu`，
两个按钮拉起**同一个**自绘 `CardDrawer`，抽屉内复用 `CardSegments`（比较基准 / 对比分支，
已有滑动胶囊动画）：默认分段落点击的按钮，列表内容相同，切换分段只改「正在改哪一侧」。
列表每行一张 10dp / 2dp 阴影的浮层卡（22dp 语义牌、选中蓝字 + 勾），行高 42dp / 长名两行 52dp，
最多 10 行后在抽屉内滚动。

⑤ **0 文件的出路**：`note_compare_file_limit` 改为「相关分支可能相差 300 个文件以上」；
右侧按 `localCommitMode` 给入口 —— 远端（单文件 / 多文件 / 未配置）是「提交模式」，
本地是「本地仓库」，分别跳到设置里的 `CommitModeScreen` / `LocalRepoScreen`
（`RepositoryScreen → MainScreen` 的 `onOpenProfileSubPage`，复用 `pendingSubPage` 通道）。

⑥ **刻意保留**：分支行整行不做点击（主操作仍是「对比」文字）；长分支名单行省略（`weight(1f, fill = false)`，
短名时默认 / 受保护标签紧跟名字）；diff 长行继续折行，不改成横向滚动；摘要与提交仍是两张卡。

**验证**：`:app:compileDebugKotlin` / `assembleDebug` 通过；`SystemBarInsetsTest` /
`GitWorkbenchWiringTest` 等 188 项单测全绿。

### 1.4.96

**修「仓库页滚到底再往上滚，自述文件整块白屏」：WebView 重新挂回窗口后主动重绘一次。**

现场（真机 2026-11-28，1.4.95）：滚到页面底部（许可证 / 贡献者 / 语言）再往回滚，
README 区域**持久白屏**，不自己恢复；返回上一页再进来反而正常。日志里同一页只有一次
`WebView 首次创建` —— 说明不是重建，是**同一个实例画不出来**。

机制：`ReadmeViewHolder` 让 WebView 活过 LazyColumn 回收（1.0.65 修「重建 + 跳顶」时引入），
但 Chromium HWUI 路径在 **detach** 时 `ReleaseHardware()` 会把「已渲染过帧」置 false，
并把一帧 `drawColor(WHITE)` 塞进 DisplayList；**re-attach 后 compositor 即使交还了新帧，
也没有新的 `OnDrawHardware` 被触发**，那帧白色就一直重放。WebView 内部的修法是在
`ReturnUsedResources` 里 PostInvalidate（openwebview bugfix 114），应用侧只能补一个等价动作。

修法：给复用的 WebView 挂 `OnAttachStateChangeListener`，attach 回调里 `post { invalidate() }`
+ 120ms 后再 invalidate 一次（第一次可能仍早于 compositor 交还资源，白底会被再画一遍）。
新增 `ReadmeReattachTest`（源码级）钉住「必须监听 attach」与「必须 post 到下一帧」。

**没做的**：不改成「重新挂回就 reload」—— 那是把 1.0.65 修掉的「重建 + 跳顶 + 翻译从头来」
再买回来；也不给 WebView 加硬件层（高度可到 20 万 dp，超出 GPU 纹理上限，见 1.2.3 的记账）。

### 1.4.95

**仓库概览页换成「三语义图标 + 浮层卡」：身份卡 / 三张动作卡 / 三张区块卡；README 只给标题、正文留在画布上；贡献者卡封顶 8 位 + 独立完整列表页。**

① **身份卡（决策一）**：`SunsetRNE` / `Branchbase-Android` / 描述原先是一段裸文字，靠字号与颜色
分层；现在收进 `cardSurface()`（白面 + 4dp 阴影 + 12dp 圆角），左端放 owner 头像 26dp
（`RepoInfo` 多解一个 `owner.avatar_url`，与搜索页仓库行卡同一形状，不额外请求 `/users/{login}`）。
顶栏仍保留 `owner/repo` 标题 —— 滚到页尾后那是唯一的定位信息。

② **三语义图标（决策二）**：星标 / 复刻 / 关注从 `Gray150` 胶囊换成三张并排 36dp 浮层卡，
每张一枚 `TintChip`；语义色直接对齐动态流的 `EVENT_VISUALS`：星标 `WARNING`
（= `WatchEvent`）、复刻 `DONE`（= `ForkEvent`）、关注 `SUCCESS`。于是这页点的星与首页
「某人 star 了这个仓库」是同一种橙，不另立色板。**颜色只表类别，状态靠图标变体 + 文案**
（实心/空心星、眼睛/划掉、已星标/星标）；只有「已忽略」与「复刻被禁用」把牌降成
`NEUTRAL_SUBTLE`（绿底配「已忽略」自相矛盾）。`FloatingCardButton` 为此补了可选
`onLongClick`（`combinedClickable`），点击做动作 / 长按看列表的两层交互原样保留。

③ **区块卡（决策三）**：许可证 / 贡献者 / 项目语言各一张 `SectionCard`（卡头一枚
`NEUTRAL_SUBTLE` 图标牌 + 13sp 粗体标题）。内容区四张卡都用中性牌 —— 一屏的彩色块
只留给动作区那三枚，守住 `TintChip` 的「≤3 才读得成目录」。

④ **README 刻意不上卡**：它是 LazyColumn 里一项 4~6 万 dp 高的文档。卡边的 4dp 阴影会沿整页
拉出两条长竖边，而卡内边距会让正文可用宽度少 28dp —— 每一段换行都会重排。所以它只有
一个区块标题（`Article` + `NEUTRAL_SUBTLE`），正文留在画布上：**文档面 ≠ 元数据卡面**。

⑤ **贡献者封顶 8 位**：卡是一个 LazyColumn item，100 位会在同一帧排完（改造前是一行一个懒 item）。
现在卡内只列前 8 位，多出来的由卡底「共 N 位 · 查看全部 ›」进入新的全屏页 `ContributorsScreen`
（`RepoRoute.Contributors`），行同样是浮层卡；失败文案单独一份 `contributorsErrorText`
（`/contributors` 是公开端点，不套「限制为仓库协作者可见」那句）。

顺带：顶栏分支胶囊从灰底胶囊改为 28dp 浮层小卡（9dp / 3dp，与编辑资料页那颗同源 ——
灰底只解决浅色，深色下与卡面同色、读不出边界）。新增两条字符串（`label_contributors_total` /
`action_view_all`），`values` / `values-en` / `tools/i18n/strings.tsv` 同步，`check-i18n.py` 100%。

验证：`assembleDebug` 通过；`testDebugUnitTest`（`RepoOverviewLoadTest` / `RepoOverviewMemoryTest` /
`RepoViewerRelationTest` / `UpstreamRelationTest` 等）全绿。

### 1.4.94

**搜索列表三处决策落地：计数行收成 3dp 语义色细条；仓库 / 用户列表换浮层卡 + 头像 + 高密度；代码结果卡重做为浮层卡。**

① **计数条（决策一）**：原来「已显示前 30 条 · 共 5071 条结果」是列表上方一行 12sp 灰字 ——
既不像标题也不像说明，每换一次类型还要重排一次高度。现在收成 **3dp 极细横条 + 语义色底**：
底色取该类搜索结果的语义色 12%（与 `TintChip`、左侧图标牌同一条「同色 12%」规则），
一眼看出「这一屏是仓库还是代码」，还省下一条结果的高度；读屏仍念原来的整句
（文案照旧由 `resultCountText` 生成，没有另写一套）。数字真要读时看页脚
「加载更多（已显示 30 / 共 196）」，那里保留不变。

② **仓库 / 用户 / issue 行卡（决策二）**：裸文字 → `cardSurface()` 浮层卡（白面 + 4dp 阴影 +
12dp 圆角，与首页仓库卡同一套），卡距 3dp（相邻两卡共 6dp）、内边距 h12·v8、标题 14sp、
说明限 1 行、meta 挂到说明行右侧 —— 每行从约 90dp 压到约 55dp（含卡距），同屏从 3 条上下
变成 5 条上下。左端图标位：**仓库放开发者头像、用户放本人头像**（`owner.avatar_url` /
`avatar_url` 随结果一起解析，不额外打 API），形状跟图标牌走（26dp / 7dp 圆角，不另起一套
圆形头像语言）；其余类型走 `TintChip` 语义色，并**沿用通知列表的 `TypeMeta`**：
issue 绿（`SUCCESS`）、PR 紫（`DONE`）、commit 中性（`NEUTRAL`）、仓库 / 用户 / 代码 / 主题蓝
（`ACCENT`）—— 同一个 issue 在通知页与搜索页因此是同一个颜色。PR / 提交 / 主题三种列表复用
同一套行卡与图标位；提交只取正文首行，避免一条带正文的提交把卡撑到三四行。
issue 副标题由整条 `html_url` 改成 `owner/repo`：URL 一行永远被截在「https://github.com/ow…」，
同一行里换来的仓库名反而读不到。

③ **代码结果卡（决策三）**：8dp 圆角 + 1dp 描边 + 卡内再套描边代码区 → 同样一张
`cardSurface()` 浮层卡。头部压成两行（头像 + `owner/repo` + ›；文件类型图标 + 文件名 +
语言 / 匹配数胶囊），去掉原来「▾ / ▸」两个「点了没反应」的假箭头 —— 这张卡不能折叠，
箭头是空承诺，点下去只会跳到文件页；代码块贴着卡底、行号列 24dp、11.5sp / 15sp 行高，
同 sha 的其它路径与截断提示收进同一块 `CodeBg`，不再一段换一次背景。胶囊从「描边」改
「中性填充」（`Gray150`）：卡面已经是浮层，再叠一圈 1dp 线会显脏。

验证：`assembleDebug` 通过；新增 `SearchTypeRoleTest` 钉住「issue 绿 / PR 紫 / commit 中性、
主干蓝」这张表，`SearchQueryTest` / `SearchPagingTest` / `SearchTargetTest` 全绿。

### 1.4.93

**搜索页收成「一枚入口卡 + 四维抽屉」：目标 / 倾向 / 语言 / 高级筛选可组合，选项落盘记忆，搜索框用徽标回显矩阵。**

改前顶部是「类型下拉 + 排序下拉 + 过滤按钮」三件并排：排序只在仓库类型下出现（改类型时整排重排），
语言与高级筛选又藏在另一个手写板里 —— 要凑一套条件得先开 A 再开 B，而且每次进来都从默认值重拨一遍。
四条决策分别落在：

① 复用「仓库」Tab 的浮层卡体系：抽出 `ui/FloatingCard.kt`（`FloatingCardButton` +
`FloatCardShape` / `FloatCardRowHeight`）、`ui/CardDrawer.kt`（自绘抽屉容器）、
`ui/CardSegments.kt`（滑动胶囊分段）。个人页语言抽屉与搜索页选项抽屉现在共用**同一份**实现
（1.4.92 的那套 Dialog + 遮罩 + `SHEET_MS` 退场原样搬进 CardDrawer），抽屉里按
「目标 / 倾向 / 语言 / 更多」四段归类，行是 10dp / 2dp 浮层卡，与个人页抽屉同密度。

② 搜索框换成 32dp 浮层卡 + `TintChip(Search, ACCENT)` 语义图标牌；右侧保留清除（中性）与执行搜索（蓝）。
三个语义图标（搜索蓝 / 选项紫 / 清除中性）与「仓库」Tab 的搜索卡、筛选入口卡同源。

③ 选项记忆按账号落盘（`SearchOptionStore`：键 `options:<login>`，整份 JSON 一次读写，避免四个键拼出
不存在的组合）。`SearchViewModel` 在**首次创建**时经工厂读一次 —— 首帧就是上次的矩阵，不会先闪默认值；
抽屉里每改一项落一次，进程被杀也不丢。四维同时进查询（`buildSearchQuery` 原本就支持），
关抽屉时若已搜过则按新矩阵重搜（缓存命中即瞬时）。

④ 搜索框内、**关键词同一行**回显「条件徽标」：目标蓝 / 倾向紫（仅仓库类型生效）/ 语言绿 / 高级橙
（多条高级筛选合并成「高级 N」），底色取各自语义色 12%，与 `TintChip` 同一规则；只列真正设了值的维度。
徽标只在**搜过一次之后**出现（未执行的选项是草稿）。第一版把徽标排在关键词下方、用
`expandVertically` 长高，真机上「一搜就撑大一层」读起来很怪，且与「两枚 32dp 浮层卡一排」不同构 ——
现在卡高恒为 32dp：关键词单行内滚动，徽标条钉在右侧图标前、最多占卡宽一半（超出自己横滑），
两者都不换行、不撑高。真机第二版又暴露一处：徽标用 `fill = false` 紧跟原文时，清掉语言徽标会在
「最后一名徽标 ↔ 放大镜」之间留一条空白带（截图可见）。现在输入框吃满剩余宽度、徽标靠右。
徽标条再做一层：**每个语义维度一个常驻槽位**（空槽宽度 0），出现 / 消失分别走
`AnimatedVisibility` 的 `expandHorizontally` / `shrinkHorizontally` + 淡入淡出
（与抽屉分段同一套 ζ=0.72 / stiffness=420 弹簧）。列表一删就摘组合树的话退场根本播不出来，
常驻槽位 + 普通字段留住「最后一次非空徽标」才让正在收窄的那一枚有内容可画；
其余徽标随输入框扩张被推向右，是逐枚收放而不是整条跳变。

⑤ 真机反馈「点放大镜 / 点完成没重搜」：根因在**缓存键**。`searchCacheKey` 之前只吃「原文 + 类型 +
（仓库的）排序」，语言与高级筛选虽然进了 `buildSearchQuery` 的生效查询串，却没进键 —— 改这两维后
键不变，`SearchCacheManager.get` 命中旧行、直出旧结果，读起来就是「根本没重搜」。现在键直接由
生效查询串构成（语言 / 高级 / 类型限定符全在内），任一维变化必换键；并且**显式搜索**（放大镜 / 回车）
跳过缓存回源 —— 缓存留给「返回页面时直出」，显式动作若也吃缓存，界面只会原地不动。抽屉关掉时的
重搜仍可命中缓存（矩阵没变就不白打一次 GitHub）。新增 `SearchQueryTest` 的
「改语言或高级筛选必须换一条缓存键」把这条钉住。

顺带：抽屉里「倾向」段在非仓库类型下显示一句「排序仅对仓库搜索生效」，而不是把整段藏起来 ——
藏起来用户会以为排序丢了；`Icons.Filled.Sort` 弃用警告改用 `AutoMirrored` 版本。

验证：`assembleDebug` 通过；`MorphWiringTest` 6/6、`SearchQueryTest`（含新的缓存键用例）通过；
安装器拉起 1.4.93(353)，设备上已安装的 `base.apk` 与本次产物 sha256 一致。

### 1.4.92

**语言筛选抽屉换成自绘面板：收起 240ms 的 tween，摘对话框的时机归我们。**

1.4.91 的收起「能看到，但太快」—— 快不在曲线，而在**谁决定对话框的生死**：Material3 1.4 的
`ModalBottomSheet` 是 Dialog 实现，`targetValue` 一变 Hidden 就回调 `onDismissRequest`，
我们只能跟在后面「等它到 Hidden 再摘」，时长与曲线都调不动。这一版把它整个换掉：

① **容器**：`Dialog(properties = DialogProperties(usePlatformDefaultWidth = false,
  decorFitsSystemWindows = false))` 只做**全屏容器**（这样才盖得住状态栏与底栏），里面两样东西：
  遮罩（`pointerInput` 收点击、黑 32% × `animateFloatAsState`）+ 一块 `AnimatedVisibility` 面板
  （`slideInVertically` / `slideOutVertically`，行程 = 面板自身高度，顶角 20dp 圆角 + 16dp 阴影 +
  `navigationBarsPadding()`）。

② **时长**：新增 `ElementMotion.SHEET_MS = 240`。为什么不是 `REVEAL_MS` 的 220：抽屉的行程是
  **一整块面板高**（常态 300dp 以上），220ms 读完还剩位移没落定，观感是「被拽下去」；
  为什么不是 More 面板那条 ζ=0.40 的弹簧：回弹是「低频、锚点明确」的显式例外，
  选择型抽屉要的是「落定」，回弹会被读成「没停稳」。

③ **摘除时机**：`LaunchedEffect(state.isIdle) { if (state.isIdle && !state.targetState) onDismiss() }`
  —— 退场真的播完才摘。三条路径（选语言 / 点遮罩 / 返回键）都只做 `state.targetState = false`；
  选语言时先落筛选再收，滑下去的 240ms 里后面的列表已经是新结果。

④ **边界（已知取舍）**：这一版**没有**拖拽收起（M3 自带的下拉手势随之丢失）。面板靠顶角圆角、
  16dp 阴影与遮罩表达「可收起」，出口是遮罩点击 / 返回键 / 选一行。若真机上仍想下拉，
  再加一条 `detectVerticalDragGestures`（行程直接喂同一个 `Animatable` 即可）。

验证：`assembleDebug` 通过；真机安装 1.4.92(352)。（`RepoFilter.kt` 与页面结构未动。）

### 1.4.91

**抽屉收起动画为什么两版都看不到：Material3 1.4 的 ModalBottomSheet 是 Dialog。**

用户反馈「点击语言后抽屉收起动画没有看到」。1.4.89 已经写了 `sheetState.hide()`，1.4.90 也没动它，
于是去翻 `material3-android:1.4.0` 的字节码确认了两件事：

① `SheetState.hide()` 本身没问题（`animateTo(Hidden, hideMotionSpec)`，真的会挂起等动画）；
② 但 1.4.0 的 `ModalBottomSheet` 是 **Dialog 实现**（`ModalBottomSheetDialogWrapper` /
   `ModalBottomSheetDialogLayout`），**target 一变成 Hidden 就会回调 `onDismissRequest`**，
   而 `onDismissRequest` 原来直接挂着 `drawerOpen = false` —— 下滑动画的第一帧，对话框就被
   从组合里摘掉、窗口销毁，所以两版都读作「面板闪一下就没了」。

改法：`onDismissRequest` 也不再直接摘除，统一走 `close()`：

```kotlin
close = { if (!closing) { closing = true; scope.launch {
    sheetState.hide()                                            // ① 播下滑
    snapshotFlow { sheetState.currentValue }.first { it == SheetValue.Hidden }  // ② 等到真的 Hidden
    onDismiss()                                                  // ③ 才摘
} } }
```

② 那一步是必须的：`hide()` 在「已有一处 settle 在跑」时会提前返回（`AnchoredDraggableState`
的动画会被后来者取消），只信它的返回值仍可能在动画中途销毁对话框。行点击、scrim 点击、
返回键三条路径现在共用同一个 `close()`。

验证：`assembleDebug` 通过；真机安装 1.4.91(351)。（本轮只改收起路径，`RepoFilter.kt` 未动。）

### 1.4.90

**仓库页的「硬白底」：头部改成浮层，列表从它底下穿过去。**

真机第三轮（用户 23:12 截图圈出搜索框与第一张卡之间那条切线，原话「搜索框有一层硬白底」）：

① **根因**：1.4.89 是 `Column { 头部; 列表 }` —— 列表在头部**下面另起一段**，于是滚动时第一张卡
  正好在搜索卡下方 6dp 处被 `LazyColumn` 的视口上沿**硬切一刀**：切线上方一整片白（头部区），
  下方是半行被切掉的描述。那道切线与任何阴影、边界都无关，所以读作「搜索框有一层白底，
  内容从下面漏出来」，而不是「内容从搜索框下面经过」。

② **改法**：结构反过来成 `Box { 列表（铺满内容区）; 头部（最后画） }`，列表用
  `contentPadding.top = 6 + 32 + 6 = 44dp` 让出头部高度。分层因此是**真的**：滚动的卡
  从带 4dp 阴影的搜索卡**底下**穿过去，被搜索卡遮住而不是被裁掉；那条「白底」的下沿回到
  标题行的下沿 —— 也就是用户要的「白底只到返回那一行的下面」。

③ **为什么不继续往上抬**：再往上就是标题行本身，滚动内容会从「← 用户名」下面直接穿过 ——
  用户已经预判「那样会很怪」。所以标题行继续做不透明、继续把内容裁在自己下沿；浮层只到它下面。

④ **连带**：骨架屏与空态走同一个 `RepoHeaderContentPadding`（空态是「列表的替身」，
  落点必须和第一张卡一致）；1.4.89 的 4dp / 6dp 保留 —— 它们现在是「浮层与内容之间的真实间隙」，
  不再是那条悬空灰带的来源。

**边界**：滚动时内容会从浮层上下各 6dp 的缝里露出细条（真浮层的固有观感）。若真机上这段
「细条」仍然扎眼，下一步是给浮层加一层 12dp 的白色渐隐遮罩（内容淡进浮层而不是被卡片边缘切）。

验证：`assembleDebug` 通过；`RepoFilterTest` 逻辑未动；真机安装 1.4.90(350)。

### 1.4.89

**仓库页两处真机反馈：选语言后的收起动画，以及头部与列表接缝处那条「悬空灰带」。**

① **收起动画**：1.4.88 的选完语言是 `drawerOpen = false`，sheet 当帧从组合里被摘掉 ——
  没有下滑过渡，真机读作「面板闪了一下就没了」。现在改成**先落筛选 → `sheetState.hide()`
  （Material 3 的下滑收起）→ 动画结束才 `onDismiss()` 摘除**；先落筛选是为了让滑走的那 1/4 秒里
  后面的列表已经是新结果，收完不会再跳一下。

② **接缝断层（用户截图圈出的那一横条）**：问题是**阴影没有被接住**。头部两枚小卡用了 3dp 阴影
  （1.4.84 那颗 28dp 小卡的旧结论），而列表卡是 4dp；于是：
  - 3dp 的阴影尾约 5.5dp，够不到 8dp 外的第一张仓库卡 → 阴影**整条摊在空白上**，下面还剩约 1.5dp 纯白，
    而卡自己的顶边是白压白（看不见）⇒ 全页只有这一处接缝「悬空、没有接住者」，读作断层；
  - 3dp 与 4dp 的光晕半径差约 2dp（实测光晕左边界：头部 36px / 列表 28px，360dp 屏 3.83px·dp⁻¹），
    列表看起来比头部宽一点点，左右各一道台阶；
  - 卡与卡之间之所以读得干净，是因为 4dp 的阴影尾会**被下一张卡盖住一截** —— 接缝有「接住者」。
  
  现在两枚小卡走 `CardElevation`（4dp，与列表卡同层），头部↔列表的间距 8 → 6dp（与卡距同宽）：
  阴影尾被第一张卡盖住，接缝的读法与「卡与卡之间」完全同构；光晕边界也对齐了。

**边界**：抽屉里那几行仍是 2dp 阴影（在面板内、行距 3dp，降两档的结论不变）；空态那颗
「清除筛选」小卡同样是 3dp —— 它是页面中间的孤立按钮，不与任何列表相邻，没有接缝问题。

验证：`assembleDebug` 通过；`check-i18n.py` 100%；真机安装 1.4.89(349)。（本轮只动 UI 结构与动效，
`RepoFilter.kt` 的纯函数未改 —— 它的 10 例在 1.4.88 已全绿；此后单独重跑那个类的那次超时了，未取得结论。）

### 1.4.88

**仓库页：搜索框变成能用的浮层卡，语言筛选收进抽屉（分段控件 + 浮层列表）。**

① **搜索框真的能搜了（决策一 / 六）**：原先是 36dp 的 `Gray150` 方块，里面只有一行占位文字，
  点了没有输入框 —— 这页最显眼的位置摆着一件做不到的事。现在换成 32dp 浮层小卡（9dp 圆角 /
  3dp 阴影 / 横向内边距 12→9dp），左缘一枚 `TintChip`（`Search` / `ACCENT` 蓝），中间
  `BasicTextField`，有内容时右缘出现清除。过滤走**本地纯函数** `filterRepos`：名称 / 全名 /
  描述，大小写不敏感、两端空白吃掉、描述为 null 不拆包；不联网、不动 `repos` 本身，
  清掉关键词原样回到全量（`assertSame` 钉住「空关键词连一次复制都不该发生」）。

② **分类拆除，改为抽屉（决策二）**：`全部 / Kotlin / Shell / Python / C++` 五个平铺胶囊整行下线，
  页面顶部只剩一枚 32dp 筛选入口卡（`FilterList` / `DONE` 紫），显示「语言」或当前选中的语言名。
  语言只是**一个**筛选维度，不该和搜索框平级吃掉一整行；抽屉是低频层，放进去的东西不必
  为「每次进页都看见」付高度。

③ **抽屉里的浮层卡分段（决策三 / 五）**：`全部 / 应用 / 脚本 / 底层` 四段，选中块是**滑动的蓝胶囊**
  （`animateDpAsState` + `spring(ζ=0.72, stiffness=420)`，与仓库页「历史 / 工作流」同一套曲线），
  文字色同步 180ms（`ElementMotion.COLOR_MS`）—— 不写成「换哪段给哪段描边」：那样两段同时变色、
  没有方向感，读起来是「跳了一下」。语言按大类分三档（`RepoFilter.kt` 的 `RepoLangClass`）：
  应用 = `ACCENT` 蓝、脚本 = `WARNING` 橙、底层 = `DONE` 紫，即「图标语义三色」在筛选上的落点；
  颜色编码分类、不跟选中态漂移（选中由文字色 + `✓` 表达）。段数是**数据驱动**的：
  没有脚本类仓库就不出现「脚本」段（给一个点了必然空的分段更糟）。

④ **抽屉内的列表同样是浮层卡（决策四）**：每行一张 10dp 圆角 / 2dp 阴影的卡（比页面卡降两档，
  行距 3dp —— 与「常用仓库管理」抽屉里的置顶行同一套参数，否则相邻阴影糊成一片），
  行内「图标牌 + 语言名 + 该语言仓库条数 + 选中勾」。**不限语言**一行常驻在分段控件下面：
  它是取消筛选的出口，放进「全部」段里的话，选了 Kotlin 之后出口就藏起来了。
  分段之间换内容用 `AnimatedContent`（160ms 淡入 + 1/10 高度纵向位移 / 120ms 淡出），
  与滑动胶囊一起读成「换了一格」，不是「列表被整块替换」。

⑤ **空态**：有筛选条件却一条没匹配上时给一句「没有匹配的仓库」+「清除筛选」浮层小卡，
  一次**同时**清掉关键词与语言（只清一个的话列表还是空的，用户会以为按钮坏了）；
  仓库本来就是空的时候不画这句（那会指向一个用户没做过的动作）。

**边界**：抽屉里的大类只覆盖「应用 / 脚本 / 底层」三档常用的语言，未归类的语言（Vue / HTML…）
仍然列出、可筛，图标走 `NEUTRAL`；`filterableLanguages` 只列**数据里出现过的**语言，
一个语言都读不到时回落到旧四档，避免抽屉是一张空面板。

验证：`assembleDebug` 通过；`RepoFilterTest` 10 例全绿（空关键词 / 大小写 / 描述 /
语言精确相等 / 两条件叠加 / 条数统计 / 排序 / 兜底 / 三档映射）；`check-i18n.py` 100%；
真机安装 1.4.88(348) 人工验收。

### 1.4.87

**编辑资料页第三轮：头像与说明各收一张浮层卡，行高与空白再压一档。**

① **两处裸字收进卡**（用户 21:38 截图圈出的两块）：头像行与「保存后立即对所有人可见…」
   原来直接铺在页面底上，夹在五张卡（算上它们自己）之间读起来像漏做成卡的两块白；
   现在各给一张 `cardSurface()`（头像卡 12/8dp 内边距、头像 40→36dp；说明卡 12/8dp、
   10sp/14sp 行高），整页统一成五张浮层卡，卡边界就是语义边界。

② **密度**：标签 10.5→10sp 并固定 12sp 行高、卡标题 11.5→11sp（13sp 行高）、字段行距 8→6dp、
   标题到字段 6→4dp、卡内边距 10/8→12/6dp、单行框 36→34dp、简介 54→50dp、
   输入行高 16→15sp、说明 10sp/14sp —— **整页 640 → 599dp**（360×792dp 机器可用约 736dp），
   剩约 140dp 余量；字段高宽比 0.11 左右。

③ 为什么不再往下压：34dp 框 + 15sp 行高已贴着「字顶到描边」的临界，再压就是拿可读性换高度；
   剩下那点余量留给系统字体放大（`font_scale` 1.2 时标签/标题会各长 2~3dp）。

### 1.4.86

**编辑资料页真机二轮收敛：整页装进一屏，描边 / 图标 / 保存卡回到「不抢眼」。**

1.4.85 装到 360×792dp 的真机上（用户 21:20 截图）有三处不成立，逐条收：

① **一屏装不下**：按 1.4.85 的尺寸算整页 739dp，而这类机器可用高度只有约 736dp ——
   第三张卡与「保存后立即对所有人可见…」正好卡在屏幕边缘被切掉。逐项压：卡内边距 10→8、
   标题行 8→6、字段行距 9→8、单行框 38→36、简介 62→54、卡间距 10→8、头像 44→40、
   页头 8→6、底部留白 20→14，**整页 739 → 640dp**（剩约 95dp），字段框高度/宽度比仍保持
   0.12 左右，没有靠缩字号换空间。
② **六条 1dp 纯黑框把页面读成线框稿**：1.4.85 用了 `BorderControl`（浅色板里就是 `#000000`），
   而改版前的 `OutlinedTextField` 走 `MaterialColorScheme.outline` = `Primer.Border`（`#BFC1C9`）。
   现在未聚焦用 `Border`、聚焦才变 `Blue500` —— 可输入的第一提示是聚焦态，不是一圈黑边。
   （`BorderControl` 的 3:1 是给「孤立控件」定的；这里字段有标签、占位符与卡片三层定位。）
③ **保存浮层反而比它替代的文字更抢眼**：1.4.85 的 57×28dp 蓝块在 360dp 宽的屏上已经是
   一个主按钮。改为 11sp 字 + 10/4.5dp 内边距 ≈ 42×24dp（原文字按钮约 28×19dp）、
   阴影 3→2dp、圆角 9→8dp，右缘仍与卡片同一条 16dp 竖线。
④ **三个图标粗细打架**：`Filled` 的实心人像、实心包和 `Link` 的细线放一行，像两套图标；
   统一换 `Outlined`（12dp、`IconSecondary`）。

### 1.4.85

**编辑资料页卡片化：三张浮层卡 + 常驻头顶保存，页脚「取消 / 保存」下线。**

① **拆分（决策一）**：六行字段原先各是一个 `OutlinedTextField`（Material 默认 56dp 高、
   16dp 内边距），整页约 780dp；现在按语义分成「基本资料 / 工作与位置 / 链接」三张卡，
   字段框换成 38dp 自绘框（简介 62dp 可换行）—— 字段省 108dp，卡片标题 + 内边距回吃约 45dp，
   页脚 66dp 的按钮行下线，整页 780 → 739dp。
   自绘而不是给 Material 框强塞 `height`：覆盖默认尺寸会把 13sp 的字顶出框外。

② **浮层卡 + 三语义图标（决策二）**：卡面直接用全 App 唯一的 `cardSurface()`（白面 + 4dp 阴影 +
   12dp 圆角），不在本页另立一套底色；每张卡标题左侧一个 13dp 语义图标（人 / 工作 / 链接），
   `contentDescription = null` —— 读屏该念的是字段标签，装饰图标不必出声。

③ **页脚双按钮下线 + 未保存确认（决策三）**：页脚定高的两个按钮既与头顶「保存」重复，
   又白占 42dp 把最后一张卡挤出屏幕。现在离开只剩左上角返回与系统返回键，两条都走同一个
   `attemptBack`：**有改动先弹「未保存的修改」**（放弃修改 / 继续编辑），没改动直接退。
   系统返回挂在 `PageBackHandler` 上 —— 它注册在本页内容里、晚于 `PageSwitcher` 的兜底，
   所以先命中（见 `PageTransitions.kt` 的注册顺序注释）；弹窗开着时返回键只关弹窗，不叠第二问。
   判定与 PATCH body **共用**一个纯函数 `changedProfileFields`（旧写法两处各抄一遍 `if`，
   加弹窗时只改一处就会「改回原值仍拦人」或「未改动的字段被提交」），新增
   `ProfileEditChangesTest` 5 例钉住（含「改回原值不算未保存」与缺键按空串比较）。

④ **保存改浮层小卡（决策四）**：纯文字换成白字蓝底、9dp 圆角、3dp 阴影；12sp 字 +
   12/6dp 内边距 ≈ 57×28dp；右缘与卡片同一条 16dp 竖线、与标题垂直居中对齐。按压反馈复用
   `rememberPressFeedback`，`graphicsLayer` 仍放在 `shadow/clip/background` 之前。
   保存中不可返回（请求已发出，离开就没有落点）。

顺带：新增 7 条界面资源（三张卡标题 + 未保存弹窗三段），`values` / `values-en` /
`tools/i18n/strings.tsv` 同步，`check-i18n.py` 100% 覆盖。

### 1.4.84

**个人页概览改浮层卡：编辑资料挪到右上角，关注数拆成三张可点的统计矮卡。**

四处真机反馈收敛出来的形态：

① **编辑资料**从通宽灰底按钮（32dp、`Gray150` + 描边）挪到头部右上角，缩成一行字高的浮层小卡
   （12sp / 9dp 圆角 / 3dp 阴影）。它只是「改自己」的动作，原文里却占了整行、视觉权重和
   「热门仓库」小标题相当 —— 读起来像这页的主行动，而不是角落里的编辑入口。
② **统计行**（`4 关注者 · 0 正在关注 · 14 仓库` 一行灰字）拆成三张 `cardSurface()` 浮层卡，
   每张一个落点：关注者 / 正在关注各开一页 —— 新增 `UserPeopleScreen`（`/user/followers`、
   `/user/following`，`per_page=100`；失败文案 `userPeopleErrorText` 单独一份，**不复用**
   仓库维度的 `peopleListErrorText`，那句 403 写的是「限制为仓库协作者可见」，会把用户引到
   仓库权限上去排查），仓库卡切到本页「仓库」Tab。卡是**按钮**，三个落点都必须有反应。
③ **按压反馈**复用全 App 唯一的原语 `rememberPressFeedback`（0.94 / 120ms），且 `graphicsLayer`
   必须放在 `cardSurface()` **之前**：只有先缩放整张卡（含阴影）才读作「被按下去」，
   放后面就只缩内容、字往里缩，看起来像内容在抖。
④ **尺寸四轮实机收敛**：56dp 两行 → 48dp → 42dp → **36dp 单行**（`4 关注者` 一行，数字 16sp
   SemiBold / 名称 11sp，`alignByBaseline()` 对齐）。42dp 两行版在真机上读作「奇奇怪怪的细长条」：
   两段字 + 行间空隙要挤进 42dp，留白没有地方去；单行之后卡里只剩一行字的高度，比例才对。
   基线对齐不是洁癖：16sp 与 11sp 垂直居中时小字视觉重心偏高，名称像「浮」在数字上方。

已知取舍：36dp 低于 Android 的 48dp 触控建议（卡宽约 110dp、间距 6dp，落点仍远大于方形 48dp）。
再往下压就该换「一张通栏卡切三段」，而不是继续缩这两行字。

其余接线：新增 `SubPage.Followers` / `SubPage.Following`（depth=1，返回回个人主页，
`profileBackTarget` 未改、`ProfileBackTargetTest` 仍绿）；文案 `label_following_list` 中英同步。

验证：`assembleDebug` 通过；`ProfileBackTargetTest` / `I18nUiTextTest` / `SettingsSpecTest` 全绿（217 例）；
beta 包覆盖安装后在真机逐轮核对观感（56 / 48 / 42 / 36dp 四版）；`check-i18n.py --min-coverage 100` 通过。

### 1.4.83

**Actions 分段：加弹性滑动 + 状态提到页面级（返回不再掉回历史）。**

两个真机问题：

① **没有弹性动画**：原来是「换哪段就给哪段上蓝底」，两块同时变色、没有方向感。现在是一枚
   会滑动的选中块（`animateDpAsState` + `spring(ζ=0.72, stiffness=420)`），文字色同步 180ms 过渡。
② **切换没有记忆**：分段状态原本住在 `WorkflowTabContent` 里，点进运行详情或工作流历史再返回时
   内容重组、状态归位到默认段 —— 于是「工作流 → 返回」会直接掉回历史。现在状态提到仓库页级
   （`remember(owner, repo)`），只在**进入仓库页**时读设置项的默认值。

验证：`assembleDebug` 通过。

### 1.4.82

**Actions 页加「历史 / 工作流」浮层卡分段。**

1.4.81 的设置项在这里生效。三段改动：

① `WorkflowAllRunsContent`：仓库级「全部运行」，走 `GET /repos/{o}/{r}/actions/runs`
   （GitHub 原生 `created_at desc`），带 `?branch=` 与 `per_page=50`；缓存键用 `runsKey(..., -1L, ...)`
   作「仓库级」哨兵（与真实 workflowId 不撞）。列表复用 `WorkflowRunRow`，点进运行详情。
② `WorkflowTabContent`：顶部一张 `cardSurface()` 分段卡（16dp 外距 + 12dp 圆角 + 4dp 阴影 +
   两枚等宽胶囊），初始段读 `workflowDefaultHistory(context)`（缺失 = 历史）。
③ 页内切换**不写盘**：它只管这一次进入；改默认值要去设置「默认行为管理」。

验证：`assembleDebug` 通过；`:app:testDebugUnitTest` 全绿；i18n 100%。

### 1.4.81

**设置页新增「默认行为管理」（第一项：工作流页默认打开运行历史）。**

决策：用户要一个「进某个列表先落在哪一档」的集中开关。第一项是 Actions 页的默认段 ——
默认**开**（落在运行历史，GitHub 原生 `created_at desc`），关掉才默认落「工作流列表」。

- 入口：设置主页在账户卡与外观卡之间**单独一张卡**（用户明确「这一点上不省」），
  行图标 `History` + `NEUTRAL` 牌；
- 页面：新 `DefaultBehaviorScreen`，复用 `SettingsSection` + `SwitchRow`，与其它设置页同形；
- 落盘：`SettingsKeys.WORKFLOW_DEFAULT_HISTORY`，缺失 = `true`；
- 文案三处同步（`values` / `values-en` / `tools/i18n/strings.tsv`），`check-i18n.py --min-coverage 100` 通过。

下一步（1.4.82）：Actions 页的「历史 / 工作流」浮层卡分段控件读这个偏好。

验证：`assembleDebug` 通过；`SettingsSpecTest` 全绿；i18n 100%。

### 1.4.80

**修 CI：设置规范钉子还钉着旧写法（`Gray100` + 黑 40% 分隔线）。**

1.4.67 把设置卡换成 `cardSurface()`、分隔线换成 `Primer.Border`，但 `SettingsSpecTest` 里两条钉子
还断言旧实现，CI 因此爆红（本地 `:app:testDebugUnitTest` 复现：208 例、1 失败）。

钉子本身是对的（它就是防「悄悄撤回设计改动」），这次改的是断言内容：
`SettingsSection` 必须用 `.cardSurface()` 且不许退回 `.background(Primer.Gray100)`；
`SettingsDivider` 必须用 `Primer.Border` 且不许退回 `BorderEmphasis × 40%`。

验证：`:app:testDebugUnitTest --tests SettingsSpecTest` 208 例全绿。

### 1.4.79

**代码列表的路径行也套上卡片。**

用户：「给代表路径的那一行也加上同样的风格浮层包裹框」。`BreadcrumbBar` 原本是一行裸文字，
即使 1.4.78 已对齐到卡片内容左缘，它仍然读作「飘在列表上方的一行注释」。

现在与列表行同形：16dp 外距 + `cardSurface()`（白面 / 12dp 圆角 / 4dp 阴影）+ 12dp 内边距，
竖向 7dp 让整行高度与 22dp 图标牌的行齐平（约 32dp）。路径文字左缘因此落在 28dp，
与下面每一行的图标牌同一条竖线。

验证：`assembleDebug` 通过。

### 1.4.78

**代码列表对齐补完：面包屑对到卡片「内容」左缘，「..」也换成卡片行。**

1.4.77 只把面包屑对到了**卡边**（16dp）——真机一看还是歪的：路径文字比图标列缩进 12dp，
而「..」那一行仍是裸图标 + 裸文字（16dp 图标、9dp 竖向留白），夹在面包屑与卡片列表之间，
三种左缘各走各的。

现在：
1. 面包屑左缘 = 16（卡片外距）+ 12（卡内边距）= **28dp**，与卡片里的图标牌同一条线；
2. `ParentFolderRow` 换成与 `FileTreeRow` 完全同形的卡片行（`cardSurface()`、22dp 牌），
   图标用 `NEUTRAL` 灰（真实目录是 `DONE` 紫），一眼分得出「上一层」不是真目录。

验证：`assembleDebug` 通过。

### 1.4.77

**两处真机细节修正（决策十一 / 决策七 的补充）。**

① **代码列表的面包屑**：根目录只有一枚「/」，却带着上下各 12dp 的留白，第一屏被白白推下去一截；
而且左缘 12dp 比列表卡（16dp）缩进 4dp，看着不齐。改成左缘 16dp、上下 2/4dp，与列表卡同一条线。

② **Actions 的工作流列表**：1.4.71 只改了「运行记录」那一层（`WorkflowRunRow`），工作流本身那层
（`WorkflowRow`）漏了 —— 真机截图里还是裸文本。现在同一套：卡片面 + 22dp 图标牌
（启用 `ACCENT` 蓝 / 禁用 `NEUTRAL`）。

验证：`assembleDebug` 通过。

### 1.4.76

**代码浏览的文件 / 目录行换卡片面 + 类型图标牌，并再紧一档。**

决策十一。这一屏动辄几十行、且是「翻目录」的动作，密度权重高于可读性：
卡片竖向外距 2dp（其它列表 3dp）、行内竖向留白 9 → 5dp，单行净高 32dp 左右；
目录 `Folder`（`DONE` 紫）、文件 `InsertDriveFile`（`NEUTRAL`），颜色只用来分
「能进去 / 是文件」，不做第二层编码。

验证：`assembleDebug` 通过。

### 1.4.75

**提交列表换卡片面 + `Commit` 图标牌。**

决策十。原来左侧是 24dp 蓝色字母圆（作者首字母）—— 字母圆与图标牌不是同一种语言
（圆 vs 方、字母 vs 图标），而作者名下一行就写着。现在换成 `Commit` 图标（`TintRole.ACCENT`，
与 More 菜单「提交」同色），容器 `cardSurface()`，行内竖向留白 16 → 8dp。

验证：`assembleDebug` 通过。

### 1.4.74

**拉取请求列表换卡片面 + 状态图标牌。**

决策九。与 Issues 同一条规则，换 `CallSplit` 图标：开启 `SUCCESS` 绿、已关闭 `DANGER` 红、
已合并 `DONE` 紫（`stateColor` 本来就这么分，没有新造语义）。行内留白竖向 16 → 8dp。

验证：与 1.4.75 同一次构建（`assembleDebug` 通过）。

### 1.4.73

**项目列表按原型落地：卡片面 + `DONE` 图标牌。**

决策五（原型 1.4.69 已确认，浅深两套都看过）。`ProjectCard` 从「裸文字、行距 14dp」换成
`cardSurface()`（白面 + 4dp 阴影、12dp 圆角）、内边距 h12·v8、左侧 22dp `Dashboard` 牌
（`TintRole.DONE`，与 More 菜单「项目」同色）；名字 14sp 单行、描述 12sp·15sp·限 2 行。

无描述时给一行灰字「此项目暂无描述」（复用 `state_no_repo_description`），不省行 ——
否则卡片比邻居矮一截，读起来像被截断。项目卡当前不可点，因此没有 `›`。

验证：`assembleDebug` 通过。

### 1.4.72

**Releases 列表换卡片面 + 语义图标牌。**

决策八。原来是一行裸内容 + 底部 1dp 灰分隔线；现在 `cardSurface()`（卡片之间不再靠线切），
左侧 22dp 图标牌按**发布性质**取色：草稿 `WARNING` 橙、预发布 `ACCENT` 蓝、最新 `SUCCESS` 绿、
其余 `NEUTRAL`。图标沿用 `LocalOffer`（与通知列表里 Release 同一个）。

验证：`assembleDebug` 通过。

### 1.4.71

**Actions 运行列表换卡片面 + 状态图标牌。**

决策七。原来是一行裸文本 + 14dp 状态圆点；现在 `cardSurface()` + 22dp 图标牌：
进行中/排队 `PlayArrow`（`WARNING` 橙，沿用 `runStatusColor` 对 queued/in_progress 的橙）、
成功 `Check`（`SUCCESS`）、失败 `Close`（`DANGER`）、取消/跳过 `Remove`（`NEUTRAL`）——
与任务页同一套映射。

验证：`assembleDebug` 通过。

### 1.4.70

**仓库 Issues 列表换卡片面 + 状态图标牌。**

决策六。原来是一行裸文本 + 16dp 状态圆点；现在 `cardSurface()`（白面 + 4dp 阴影、12dp 圆角）
+ 22dp 图标牌：开启 `ErrorOutline`（`SUCCESS` 绿）、已关闭 `CheckCircle`（`DANGER` 红），
颜色沿用 `stateColor` 原来那套，不另造语义。行内留白 18dp → 14dp（竖 16 → 8）。

验证：`assembleDebug` 通过。

### 1.4.69

**项目列表：先出交互原型，暂不动代码。**

决策五。当前账号没建过项目，实机只能看到空态，问不出两件事：没写描述的项目在卡片里长什么样、
超长描述 2 行截断后卡片高度是否稳定。所以先在 `design/projects-tint-cards/` 里把
「有项目 / 空态 / 加载中」× 浅深两套画出来，提案写在
`docs/specs/prototypes/projects-tint-cards.md`：

- 卡片 `cardSurface()`、卡距 6dp、内边距 h12·v8（比仓库卡紧，只有两行文本）；
- 图标牌 22/7/13、`TintRole.DONE`（与 More 菜单「项目」同色）；
- 名字 14sp、描述 12sp·15sp·限 2 行；无描述给灰字「暂无描述」；
- 项目卡当前不可点，原型刻意不画 `›`。

确认后再落 `ProjectCard` 的代码。

### 1.4.68

**任务列表换卡片面 + 状态图标牌，并收紧一档密度。**

决策四。三件事：

① 卡片：`1dp 描边 + 画布白` → `Modifier.cardSurface()`（白面 + 4dp 阴影、12dp 圆角），卡距 4 → 3dp；
② 状态位：9dp 圆点 → 22dp 图标牌。圆点只说「有状态」，图标能说「什么状态」——运行中 `PlayArrow`
（`ACCENT`）、成功 `Check`（`SUCCESS`）、失败 `Close`（`DANGER`）、已取消 `Remove`（`NEUTRAL`），
颜色沿用原来那四档，语义与别处列表一致；
③ 密度：行内竖向留白 11 → 8dp、结果行间距 5 → 4dp、进度条上间距 9 → 7dp，单卡约省 7dp。

验证：`assembleDebug` 通过。

### 1.4.67

**设置列表换卡片面 + 图标语义三色。**

决策三。三处一起改：

① `SettingsSection` 的 `Gray100` → `Modifier.cardSurface()`（白面 + 4dp 阴影、12dp 圆角）。两档密度
共用同一个面，二级页自动跟着变；
② `SettingsDivider` 的 `BorderEmphasis × 40%` → `Primer.Border`。与首页 `TodoDivider` 同一条真机
结论：纯黑 40% 压灰底刚好，压白面就成了整页最重的线；
③ 行首图标加可选 `tint: TintRole?`：传了就是 22dp 图标牌（同色 12% 底），不传仍是裸灰图标 ——
先把设置主页 11 行按用途分色（账户/翻译/提交 = `ACCENT`、主题/语言/本地仓库 = `DONE`、
通知/仓库凭据 = `WARNING`、诊断与关于 = `NEUTRAL`、退出 = `DANGER`），二级页暂不强制。

为保住设置树原来的无障碍语义（图标名 = 行名），`TintChip` 增加可选 `contentDescription`，
设置行把行名继续传进去。

验证：`assembleDebug` 通过。

### 1.4.66

**星标页的仓库卡按「三处仓库卡同一套」重排。**

决策二（用户原话：「已附截图太丑了」）。原版三件事都不对：

① 描述**不限行**：一条长描述能把卡拉到 200dp，一屏只放得下两条半；
② 右侧「已星标」胶囊在这页是**恒真的**（整页都是星标仓库），逐行挂一枚是纯噪声；
③ 32dp 蓝色字母圆是「仓库首字母」，与别处的图标牌不是同一种语言（圆 vs 方、字母 vs 图标），
   还占掉了描述本该有的横向空间。

现在与首页「常用仓库」/ 个人页「热门仓库」逐项对齐：卡面 + 名字 14sp / 描述 12sp·15sp·限 2 行 /
元信息行 12sp（语言 + 星数都在）/ 卡距 6dp / 内边距 h14·v8。信息一条没少，高度砍掉一半以上。

验证：`assembleDebug` 通过。

### 1.4.65

**管理页抽屉里「已置顶顺序」的行接到卡片面。**

那几行原来是 `Gray100` + 8dp 圆角。用户拍板「一起收掉」。现在走 `cardSurface()`，但**降两档**：
圆角 10dp、阴影 2dp —— 这些行在抽屉里、行间距只有 3dp，用页面的 12dp + 4dp 会让相邻阴影糊成
一片，反而看不出「一条一条」。灰底下线的理由与 1.4.62 同：浅色下靠 5% 明度差硬造分组，
深色下 `Gray100` 正好等于 `canvasSubtle`（等于没换）。

验证：`assembleDebug` 通过。

### 1.4.64

**个人页「热门仓库」与「仓库」页的卡片接到同一套（白面 + 阴影、圆角 12dp）。**

真机确认 1.4.62 / 1.4.63 的观感后，用户点名这两处「可以替换了」。它们本来就是同一个
`RepoCard`（[ProfileScreen] 的 热门仓库区 与 仓库 tab 共用），所以只改一处、两页同时生效；
`RepoCardSkeleton` 跟着换面 —— 骨架与真实卡必须同形，否则数据到达时整段会跳一下。

灰底下线的理由与首页同一条（见 1.4.62）：浅色下灰底是「被染灰的白」，分组靠 5% 明度差硬造；
深色下 `Gray100` 正好等于 `canvasSubtle`，与白面是同一个面。

**边界**：星标页的 `StarredRepoCard`（[SubPageScreens]）这次没动 —— 那是另一页的独立卡片，
等看到实际观感再决定要不要一起换。

验证：`assembleDebug` 通过；安装器已请求 1.4.64(324)，真机确认两页卡片与首页一致。

### 1.4.63

**活动项与常用仓库管理页接到同一套卡片语言（1.4.62 的后续）。**

① **抽出共用卡片面**：`ui/CardSurface.kt` 的 `CardShape` / `CardElevation` / `Modifier.cardSurface()`
—— 1.4.62 在首页里写死的那两个常量，现在三处（首页分组卡、仓库卡、管理页可置顶行）共用一份，
`ActivityItem` 也接进来。以后调阴影力度只改一个数。

② **活动项**：原来是「28dp 白圆 + 16dp 黑图标」，改成 28dp 图标牌（圆角 8dp / 图标 16dp）+ 卡片面。
活动列表是**混类型**的，颜色在这里比在区块标题上更有用：星标 = `WARNING` 橙、复刻 / PR = `DONE` 紫、
议题 = `DANGER` 红、推送 = `ACCENT` 蓝、新建 = `SUCCESS` 绿（与 More 菜单同一套语义）。
`Activity` 模型多带一个 `tint`，由 `parseActivities` 按事件类型给，渲染处不传色值。

③ **可置顶行**：未选中从 `Gray100` 换成 `BackgroundSecondary` + 4dp 阴影、圆角 10 → 12；
选中仍是 `InfoSurfaceStrong` + 1.5dp `Blue500` 环。阴影两态恒定 —— 只在选中时加/收会跳一下，
而边界靠蓝环已经说清楚了。

**边界**：管理页抽屉里那份「已置顶顺序」列表仍是 `Gray100` 行（它在面板里，不是页面卡片，
缩进与高度都按行设计），这次不动；仓库页 / 个人页卡片仍是上一代。

验证：`assembleDebug` 通过；真机安装确认活动项与置顶行的分层与首页一致。

### 1.4.62

**首页图标改 tint 图标牌、卡片换白面浮起，灰底下线。**

真机对照原型（`design/home-tint-chips`，2026-11-27）后拍板「图标语义三色 + 卡片浮起」：

① **图标**：`SectionHeader` 的 18dp 裸图标换成 `TintChip`（22dp 牌 / 7dp 圆角 / 13dp 图标 /
同色 12% 底），三处语义色按「去哪」分配 —— 待处理 `WARNING` 橙、常用仓库 `DONE` 紫、
最近活动 `ACCENT` 蓝；`TodoHead` 的铃铛同法。抽成 `ui/TintChip.kt`：12% 是全局唯一常量
（alpha 合成，换卡片面自动跟着变），图标用 `role.color()` 而不是 `textColor()`
（后者是「压在同色底上的小字」那一档）。

② **卡片**：`HomeGroupCard` / `RepoCard` 的 `Gray100` → `BackgroundSecondary` + 4dp 阴影，
圆角 10 → 12dp。**为什么灰底下线**：浅色下灰底是「一块被染灰的白」，分组靠 5% 明度差硬造，
比同屏的正文与链接都轻；深色下 `Gray100`（`#161B22`）正好等于 `canvasSubtle`，
和「白面卡片」是**同一个面** —— 浅色的问题只在浅色，深色本来就已经是浮起的样子。
`BackgroundSecondary` 一行覆盖两套主题（浅 = 白 / 深 = `#161B22`），不需要主题分支。

③ **分割线**：`TodoDivider` 从 `BorderEmphasis × 40%` 换成 `Primer.Border`。真机反馈
「浅色待处理展开的分割线有点抢眼」—— `BorderEmphasis` 在浅色板里是**纯黑**，40% 压在
原本的灰底上刚好；卡片换白面后同一根线成了整页对比度最高的元素。副作用（已知并接受）：
深色下这根线从 `#30363D × 40%` 变成全量 `#30363D`，略明显但对比度仍约 1.3:1。

**边界**：`ActivityItem`（28dp 白圆）与常用仓库管理页的灰底行留到 1.4.63 单独提交；
仓库页 / 个人页的卡片仍是上一代容器语言，这次不动。

验证：`assembleDebug` 通过；真机安装后确认浅色分割线不再抢眼、深色卡片靠 `#161B22` 分层成立。

### 1.4.61

**设置主页的分组标题全部下线：组改由卡片边界表达，省下 90dp 给行。**

真机截图上圈选的是主页那五个 12sp 分组小标签（账户 / 外观 / 翻译 / 代码与提交 / 关于与诊断），
用户拍板「隐藏 / 砍掉」。这不是给主页开一个变体 —— 1.4.60 的现状恰好是规范 §4.4 明令禁止的
**一半一半**：「通知」那张卡从 1.4.38 起就没有组标签（组名与行名都是「通知」），另外五张还留着。

① **为什么可以没有**：主页是「入口索引」，一屏十几个行。组名在这个尺度上不回答任何问题 ——
「账号管理」下面写「账户」、「沉浸式翻译」下面写「翻译」，信息量为零；组真正起作用的地方是
**「新增一行时先回答它属于哪一组」**（规范 §3.2 的顺序表），那是写代码时的事，不是上屏的事。

② **怎么分组**：卡片边界（`Gray100` 圆角卡）+ 组内分隔线（`BorderEmphasis` 40%）+
卡片间距（`Compact` 档 `sectionPadV = 4dp`，即卡与卡之间 8dp）。**不另加留白**：
8dp 已经够读，再加就把刚省下的空间原样还回去。

③ **省了多少**：5 ×（11sp 标签行 ≈14dp + `labelPadBottom` 4dp）≈ **90dp** ——
主页首屏多露约一行（按 44dp 行高算还能多露两行的一半）。

④ **资源不留死**：`label_account_group` / `label_appearance_group` / `label_translation_group` /
`label_code_commit_group` / `label_about_group` 随唯一调用点一起删除，`values`、`values-en`、
`tools/i18n/strings.tsv` 三处同步（`check-i18n.py` 的键集合仍然 100% 对齐）。

⑤ **边界**：二级页的组名**不动** —— 通知 / 主题 / 沉浸式翻译 / Git 代理 / 提交模式抽屉里
「一页真分了几组」，那种组名是页内导航；主页那种是索引页的分区标记。两者不是同一件事，
所以没有把 `SettingsSection` 的 `label` 参数删掉。

钉子：新增 `设置主页不画分组标题_组靠卡片边界分隔` —— 主页不许出现
`SettingsSection(stringResource…)`，五个组名资源也不许复活（要么五张卡一起恢复）。

### 1.4.60

**抽屉里的 Git 代理行去掉行内长说明：60 来个字被半行宽挤成十几行。**

真机截图（2026-11-27）里，`CommitModeSheet` 底部的「Git 代理」行把
`note_proxy_scope_detail`（两句话、60 来个字）塞进了 `NavRow` 的说明列 —— 而说明列只有
半行宽（值列占着另一半），结果是 10 来个字一行、连排十行，图标吊在行中间，整行 150dp 高。
改成：入口行只回答「在哪、现在是什么」（名称 + 脱敏值 + `›`），详细释义留在
`GitProxyScreen`（同一份 `note_proxy_scope_detail`，点进去就能读到）。

钉子：`Git 代理入口搬进提交模式抽屉_设置主页不再有网络组` 增加一条 —— 提交模式页不许再引用
`note_proxy_scope_detail`。

### 1.4.59

**本地仓库入口重排：设置主页改成判定式出现，提交模式页补快捷入口，Git 代理搬进抽屉。**

① **设置主页的「本地仓库」不再置灰，改成「不出现」**：原先非本地管理模式下渲染
`DisabledNavRow`（写原因 + 「去设置」），这行长期占着一张卡的位置讲「你为什么不能用」，
而它的出路只是上一行的「提交模式」。现在 `if (mode == CommitMode.LOCAL_REPO)` 才渲染 ——
同一个信息在「提交模式」页里回答，主页只保留能用的入口（规范 §6.3 的补丁，见 §二十四）。

② **「提交模式」页第三档行尾新增「本地仓库」胶囊按钮**（`LocalRepoShortcut`）：
选档是整行点击，去仓库列表是行尾这一小块，两个命中区不重叠（嵌套 `clickable` 先消费）。
出现条件收成纯函数 `showLocalRepoShortcut(mode, repoCount)` = **本地管理模式开着，或盘上
还留着仓库**：没开模式也没仓库时不出现（点进去只有空态），开了模式哪怕没拉过仓库也出现
（入口本身就是「去拉一份」的路），关掉模式但仓库还在时仍然出现（关模式不删仓库）。

③ **Git 代理搬进「提交模式」页徽标拉起的抽屉**：设置主页的「网络」组下线。理由：代理只作用于
本地仓库的 clone / pull / push，与三档是同一件事的两半；抽屉里一行 `NavRow`，值仍是脱敏后的
`host:port`（凭据不进列表，规范 §6.5）。

④ **边界**：层级没变 —— 从提交模式进「本地仓库 / Git 代理」仍是二级页、返回落在设置主页
（§3.1 的返回目标规则不变）；`commit_mode` 键与三档语义一字未动；提交时的
`CommitModePickerDialog` 不加这个按钮（那里回答的是「这次提交走哪条路」）。

钉子：`本地仓库禁用时说明原因并给出去开启的路` → `本地仓库是判定式出现_非本地模式整行隐藏`；
新增 `本地仓库快捷入口挂在提交模式页第三档行尾`、`Git 代理入口搬进提交模式抽屉_设置主页不再有网络组`；
`设置页的组合期读盘都要进 remember` 的代理那一半改钉提交模式页；新增 `LocalRepoShortcutTest`（3 例）。

### 1.4.58

**自定义值的提示从「一行小字」升级成「徽章 + 保存拦截」。**

① 真机反馈：1.4.57 的判定只有一行 10sp 灰字，容易漏看，而「自定义值不会被发出去」正是
   「看起来设了、实际没生效」的那类问题。现在标签行右侧加**带色状态徽章**：
   绿「将生效」/ 灰「等同关闭」/ 红「可能被拒」，说明行颜色与徽章同义。

② 保存前拦一次：判定不是「将生效」时弹确认（写明当前值与原因，可「仍要保存」）——
   不是替用户决策，而是让无效配置在**保存**这一步必须被看见。确认后仍会串行走
   「协议变了」的兼容性提醒。

③ 选「自定义」时不再显示「推荐最低档」（那条只对选档位有意义），把三行小字收成两行。

**验证**：`:translate:test` 166 例 0 失败 + `:app:testDebugUnitTest` 1186 例 0 失败（1 跳过，钉子加三条）；
`:app:assembleDebug` 通过；i18n 100%。

### 1.4.57

**思维深度自定义值的即时校验。**

① 自定义是唯一会**静默失效**的一档：填的词与协议不匹配（Anthropic 填词 / OpenAI 填数字）时，
   `effort` 与 `budgetTokens` 同时为空 —— 请求里什么都不加，等同关闭，而用户以为开了。
   现在输入框下面当场给判定：绿 = 会这样发出去；灰 = 会被忽略（等同关闭）；红 = 可能被拒。

② 规则（`TranslateThinking.checkCustom`，纯函数）：空值 / 数字在 effort 系协议 / 词在预算系协议 /
   预算 <1024（Anthropic 下限）/ 预算 >32768（常见上限）/ 未知 effort 词（不在 minimal·low·medium·high·xhigh）。

③ 分类与文案分开：模块只返回 `CustomValueIssue`，句子在 app 层资源里 —— 加协议只改表，不改界面。

**验证**：`:translate:test` 166 例 0 失败（新增 `TranslateThinkingCustomCheckTest` 5 例）；
`:app:testDebugUnitTest` 1186 例 0 失败（1 跳过，钉子加一条）；`:app:assembleDebug` 通过；i18n 100%。

### 1.4.56

**把 DeepSeek 收进 OpenAI Responses 的地址列表（真机实测结论）。**

① 1.4.55 beta 真机验证：协议选 OpenAI Responses、地址 `https://api.deepseek.com/v1`、
   模型 `deepseek-flash`、思维深度「低」，**「测试翻译」通过**（严格模式，无兜底）。
   这证明了两件此前不确定的事：DeepSeek 的 Responses 通道接受 `POST {base}/v1/responses`
   （官方示例走 SDK，路径不直观），且 `reasoning.effort` 被接受。

② 因此把 `deepseek` 这一行收进 `OPENAI_RESPONSES.addresses`（默认模型 `deepseek-flash`、
   候选两个），与 OpenAI 官方并列 —— 用户不必再手抄地址。

③ 文档同步：`protocol-matrix.md` 的 DeepSeek 通道表与地址表删掉「暂不收录、需用户自测」的
   谨慎注解，改为实测结论；协议类注释里「只收文档明示」补上「或真机确认过」。

**验证**：`:translate:test` 161 例 0 失败（地址表断言扩到 Responses 档）；`:app:testDebugUnitTest` 全绿；
`:app:assembleDebug` 通过；i18n 100%。

### 1.4.55

**思维深度：四档 + 自定义、单独一行、两套探测不混用、兜底只丢字段不改档位。**

① 档位 **Off / Low / High / Max / 自定义**（`TranslateThinking`）：默认 **Off**，弹窗里 Low 带「· 推荐」。
   说明如实写代价（High「稍慢、更费 token」，Max「思考更深、翻译更慢，体验可能变差」），
   因为用户口径是「最低档就够日常翻译」。自定义值按「是不是纯数字」分流：数字 → token 预算
   （Anthropic / Gemini），其它 → effort 词（OpenAI 系）。

② **单独一行**：它只影响质量与延迟（还要花 token），不属于「不填就用不了」的字段，所以与协议 / 地址 /
   Key / 模型之间加了一条分隔线；档位选择走弹性弹窗（`ThinkingPickerDialog`）。

③ **两套探测、两个按钮**（用户明确要求不混用）：
   - 「测试响应」仍只探 `GET /models`（可能 404，很多网关没有）；
   - 新增「测试翻译」：真实翻一句。内部先以 **Off** 翻一句证明翻译可用，再以 **严格模式 + 当前档位**
     翻一句判断服务商认不认该字段；结论按「协议 + 地址 + 模型」落盘（`translate.thinking.support`），
     界面据说不支持时标灰提示。按钮旁写明「会真实请求一次，消耗少量 token」。

④ **兜底只丢字段、不改档位**：真实翻译带字段收到 `400 / 422` 时，去掉字段重试一次
   （翻译能成、思维深度不生效）；401 / 429 / 5xx 不重试。**用户选的档位永远不会被自动改低**。
   探测路径带 `strict`，不做兜底 —— 否则「服务商不认字段」会被兜底伪装成成功。

⑤ 各协议的字段与映射：Chat `reasoning_effort`、Responses `reasoning.effort`、
   Anthropic `thinking.budget_tokens`（并把 `max_tokens` 抬到 `budget + 1024`，官方要求
   `budget < max_tokens`）、Gemini `generationConfig.thinkingConfig.thinkingBudget`。

⑥ 边界：档位进缓存变体（换了档位不命中旧译文）；Max 在 OpenAI 系与 High 同值（枚举只到 high），
   要更细的值请用「自定义」；结论按「协议 + 地址 + 模型」记，换模型需重测。

**验证**：`:translate:test` 161 例 0 失败 + `:app:testDebugUnitTest` 1186 例 0 失败（1 跳过）；
`:app:assembleDebug` 通过（`Branchbase-1.4.55-…-debug.apk`）；core：`cargo check --all-targets` +
`cargo test` 158 例 0 失败（新增 `thinking_http` 4 例）；`tools/i18n/check-i18n.py --min-coverage 100` 通过。

### 1.4.54

**协议与厂商拆开：四档协议 + 接口地址列表，「外部模型接入」不再锁死 DeepSeek。**

① **协议只剩四档**（OpenAI Chat Completions / OpenAI Responses / Anthropic Messages / Gemini API），
   默认改为 OpenAI Chat Completions。DeepSeek 不再是协议 —— 它没有私有报文（官方文档把它列在
   「兼容协议」下），三条通道各与一档协议同形，所以它降级成**地址表里的两行**
   （`api.deepseek.com/v1`、`api.deepseek.com/anthropic`）。老配置里的 `protocol = "deepseek"`
   折成 `openai-chat`；地址为空的老配置由 `migrateLegacyBaseUrl` 补成 `https://api.deepseek.com/v1`
   （不补就会变成「DeepSeek 的 Key + OpenAI 的地址」，每次请求 401）。

② **「接口地址」独立成字段**：标签行右侧「官方地址」徽章打开地址弹窗（当前协议的已知地址 +
   自定义地址），下面的输入框仍可自由编辑（中转 / 自建网关）。地址表第一行 = 官方地址，
   也是输入框的占位符。默认模型与已知候选**挂在地址行上**：`api.deepseek.com/v1` 预填
   `deepseek-flash`，`api.openai.com/v1` 不预填（不臆造模型名）。

③ **服务商行改名**：`DeepSeek（需填写密钥）` → **外部模型接入**（说明：任意厂商，按所选协议接入）。
   正文页悬浮球的服务名也改成显示当前地址行（OpenAI 官方 / DeepSeek 官方 / 自定义地址）。

④ **模型列表按「协议 + 地址」分桶**（`translate.deepseek.models` 从数组改成 `{scope: [...]}`）：
   1.4.53 的全局一份会把 DeepSeek 的模型芯片飘到 Anthropic 档（真机截图里那排点不动的芯片），
   现在换协议 / 换地址都看不到上一家的模型。

⑤ **探测更稳**：HTTP 404 / 405 单独收敛成 `NO_MODELS_ENDPOINT`，提示
   「该服务商没有模型列表接口，请手动填写模型名」——不再甩一个 404 让用户以为地址填错。

⑥ **保存前的兼容性提醒**（用户决策）：协议变过才弹一次，写明 Key 格式要准、并非所有厂商都兼容
   所选协议、请自行用「测试响应」验证服务商端口。

⑦ **Rust 侧同步重写**（`core/src/translate/`）：`Protocol` 四档、`deepseek.rs` 拆成
   `openai_chat.rs` + `prompt.rs`（提示词与输出清理**与协议无关**，四档共用）、
   `default_model` 一并删除（默认模型属于地址，不属于协议）；`require_model` 对四档协议统一生效。
   集成测试 `deepseek_http.rs` → `openai_chat_http.rs`（钉通用契约，不再钉某一家）。

⑧ 边界：`.so` 随发版流水线重建后生效；本轮**没有**做「思维深度字段 + 探测按钮」（下一轮，
   各协议的字段形状不同：Chat 是 `reasoning_effort`、Responses 是 `reasoning.effort`、
   Anthropic 是 `thinking.budget_tokens`、Gemini 是 `thinkingConfig.thinkingBudget`，
   还需要先定档位与预算映射）。

**验证**：`:translate:test` 156 例 0 失败 + `:app:testDebugUnitTest` 1185 例 0 失败（1 跳过）；
`:app:assembleDebug` 通过（`Branchbase-1.4.54-…-debug.apk`）；core：`cargo check --all-targets` +
`cargo test` 150 例 0 失败（含 `openai_chat_http` 5 例、`protocol_http` 5 例）；
`tools/i18n/check-i18n.py --min-coverage 100` 通过。

### 1.4.53

**协议说明收口到 A 版；「自带 Key」改成「需填写密钥」。**

① 剩下三档协议的说明按 A 版统一成「协议性质」口径（与 1.4.52 的两条 OpenAI 对齐）：

   | 协议 | 说明 |
   |---|---|
   | DeepSeek 官方默认协议 | `默认协议，OpenAI 兼容方言` |
   | Anthropic Messages | `Claude 官版消息协议` |
   | Gemini API | `Google 官版生成协议` |

   顺带消掉 Anthropic 那行在真机上的**折行**（原文案 24 字 + `x-api-key` 长串，必折成两行）。

② 服务商行的 `DeepSeek（自带 Key）` → `DeepSeek（需填写密钥）`：原文案会被读成「App 自带 / 免费提供 Key」，
   而实际是用户自己的 Key。同一口径在「!」说明弹窗里也改了（`DeepSeek 自带 API Key` → `DeepSeek 需填写密钥`）。
   英文同步：`DeepSeek (own key)` → `DeepSeek (key required)`、`needs your own key` → `requires your key`。

**验证**：`tools/i18n/check-i18n.py --min-coverage 100` 通过；`:app:assembleDebug` 通过；
文案键值不变，逻辑零改动。

### 1.4.52

**协议弹窗两条说明改口径：从「端点」改成「协议性质」。**

① 「OpenAI Chat Completions」的说明：`原生端点 /v1/chat/completions` →
   `通用 OpenAI Chat 响应协议`。它是所有 OpenAI 兼容中转的**通用方言**，不是某一家的原生端点 ——
   把一个 `/v1/chat/completions` 路径写在说明里，等于暗示「只有官方地址才是这条路」。

② 「OpenAI Responses」的说明：`新端点 /v1/responses，请求体是 input` →
   `OpenAI 官版响应协议`。「新 / 旧」是相对时间，会随版本过期；「官版」才是稳定口径。
   请求体用 `input` 属于实现细节，用户选协议时不需要知道。

③ 其余三档（DeepSeek 官方 / Anthropic Messages / Gemini）的说明待定，本轮不动；
   中英同步改（英文：`Generic OpenAI Chat response protocol` / `OpenAI official response protocol`）。

**验证**：`tools/i18n/check-i18n.py --min-coverage 100` 通过；`:app:assembleDebug` 通过；
`:app:testDebugUnitTest` / `:translate:test` 无逻辑改动（文案键值不变，只改内容）。

### 1.4.51

**翻译页加「协议」单选：五档端点方言 + 请求头 / 响应头自动补全。**

① 凭据块第一行新增**协议字段**（与另外三个输入框同形态，自绘 `ProtocolField`），
   点开是**弹性单选弹窗**（`ProtocolPickerDialog`，`scaleIn` spring + 点一项即生效）：
   DeepSeek 官方默认协议 / OpenAI Chat Completions / OpenAI Responses / Anthropic Messages /
   Gemini API。协议是**独立一层**（与「用谁」正交），收在 `:translate` 的方言表
   `TranslateProtocol` 里 —— 换服务商不该被迫换方言，同一个 Key 也能按两种方言说
   （DeepSeek 官方同时提供 `/chat/completions` 与 `/anthropic` 两个入口）。

② **请求头自动补全只有一个真源**：`TranslateProtocol.requestHeaders` 按方言补
   `Accept` / `Content-Type`（仅 POST）/ 鉴权头（`Authorization: Bearer` / `x-api-key` /
   `x-goog-api-key`）/ `anthropic-version`（仅 Anthropic，缺了直接 400）。
   **不补** `User-Agent` / `Content-Length` / `Accept-Encoding`（客户端自己会算）、
   不把 Key 放查询串（Gemini 的 `?key=` 会进 URL 与代理日志）。版本值取 `2023-06-01`
   而不是官方当前推荐的 `2026-10-21`：后者更严（移除 `temperature`），中转/兼容网关对老版本接受度最高。

③ **响应头只读能照做的两条**：`Retry-After`（429/503，只认秒数）与
   `x-ratelimit-remaining` / `anthropic-ratelimit-requests-remaining`（为 0 时提示额度用尽）。
   失败文案因此从「HTTP 429」变成「HTTP 429（Retry-After 12s）」；头名大小写不敏感。
   响应体方言也一并进表：`data[].id`（OpenAI / DeepSeek / Anthropic）与 Gemini 的
   `models[].name`（去 `models/` 前缀，并按 `supportedGenerationMethods` 滤掉只能嵌入的模型）。

④ **探测按协议发**：`DeepSeekModels` 改名并泛化为 `ModelProbe`（`fetch(protocol, baseUrl, key)`），
   「测试响应」与「获取模型列表」仍共用同一次 `GET {base}{modelsPath}`；端点拼接容忍
   「地址里已含 `/v1` 或 `/v1beta`」的写法（不写出 `/v1/v1/`），空地址回落到**该协议自己的**官方地址。

⑤ **默认值接力**（`carryOver`）：换协议时地址与模型只在「空着」或「仍等于上一档默认值」时跟着换，
   用户手填过的值一律不动；换档顺带清掉上一档的探测结果与错误行。协议也进
   `engineOptionsJson()`（`protocol` 键）与 `cacheVariant()`（换方言 = 换缓存键）。

⑥ **Rust 侧同时接上**（同一个提交）：`core/src/translate/mod.rs` 新增 `Protocol` 与
   `auth_headers` / `join_endpoint` / `chat_endpoint` 的方言分派，三个新后端模块
   `responses.rs`（`input` + `instructions`）、`anthropic.rs`（`max_tokens` + 顶层 `system` +
   只取 `text` 块）、`gemini.rs`（模型在路径、`contents`/`systemInstruction`、跳过 `thought` 块）；
   `deepseek.rs` 现在同时服务 DeepSeek 与 OpenAI Chat。模型为空时 Rust 与 Kotlin
   （`requiresExplicitModel` 预检）都直接给「去设置填模型」的 AUTH 错误，不发无意义的请求。
   新增 `core/tests/protocol_http.rs`：回环服务断言四种方言的**真实请求形状**（路径 / 头 / 字段）。
   **`.so` 随发版流水线重建后才生效**（旧 `.so` 忽略 `protocol` 字段，会继续按 chat/completions 跑）。

⑦ 边界：本机没有 NDK（`ANDROID_NDK_HOME` 空、`/root/Android/ndk` 不存在），
   `aarch64-linux-android` 只能在 CI 上交叉编译，所以本轮 Rust 的验证走仓库流水线
   （CI 的 rust 腿：`cargo check --all-targets` / `cargo test` / `clippy`）。
   五档方言的完整对照表（端点 / 头 / 请求体 / 响应体 / 两侧实现）写在
   `docs/specs/protocol-matrix.md`，规范见 §二十一。

**验证**：`:app:testDebugUnitTest` 1184 例 0 失败（1 跳过）+ `:translate:test` 153 例 0 失败；
`:app:assembleDebug` 通过（`Branchbase-1.4.51-…-debug.apk`）；Rust 侧 `cargo test`（CI）+
`core/tests/protocol_http.rs` 5 例；i18n 100%。

### 1.4.50

**保存成功加弹簧曲线覆盖弹窗。**

① 保存是**静默写盘**：按钮点下去没有任何反馈，用户会以为没生效（真机反馈「保存没有看出有响应」）。
新增 `SaveSuccessDialog`：绿色勾 + 「保存成功」+「当前本地已成功保存相应的 Key 配置」，
弹簧缩放过冲 + 轻微上移进场，约 1.8s 自动消失，点遮罩也能关。

② 配色不引入新值：勾放在 `SuccessSurface` 圆底上、`SuccessTextStrong` 绘制（约 5.2:1）；
卡片 `BackgroundPrimary` + 18dp 圆角，标题 `TextPrimary`、正文 `TextSecondary`。

③ 钉子：`翻译页保存成功有弹簧反馈`（必须有 `SaveSuccessDialog(` + `spring(` + 文案原文）。

**验证**：`:app:testDebugUnitTest` 1183 例 0 失败（1 跳过）+ `:translate:test` 136 例 0 失败；
`:app:assembleDebug` 通过；i18n 100%。

### 1.4.49

**模型选择 UX + 保存/测试拆分；密钥框高度对齐。**

① 模型框不再空着：进页时若保存值为空，直接预填当前生效的默认模型（Rust 侧空值 =
   `deepseek-flash`）；保存时若仍为空也写默认值，不再出现「界面空着、背后藏着默认值」。

② 模型列表二次确认保存后：当前模型若不在保存列表里，取**排序后的首个**作为默认，
   并用逐字输入动画填进输入框。

③ 候选芯片改**横向滚动 + 选中底色**：选中蓝底白字、未选中白底深字；点选即切换当前模型，
   并播放逐字输入动画（28ms/字，可被打断）。

④ 模型框内右侧加绿色「当前」徽标（`SuccessTextStrong` 底 + `BackgroundPrimary` 字，
   浅色约 4.9:1、深色约 7:1），高度 16dp，不撑高框。

⑤ **保存 / 测试响应拆开**：保存只写配置；测试只探 `GET {baseUrl}/models`，**不做真实翻译、
   不消耗 token**。两者共用「未填 Key / 空列表 / 网络不可达 / 超时 / HTTP」的失败文案映射。

⑥ 密钥框高度对齐：根因是框内「显示」用 11sp 默认行盒（约 18dp），把 28dp 的框撑到 30dp；
   固定 `lineHeight = 16.sp`，并把三个字段的标签行统一 20dp 后，三框等高、起点对齐。

⑦ 协议列表按 **C** 延后（等 Rust 后端支持多协议那一轮）；本轮的测试响应仍按
   OpenAI 兼容的 `/models` 探测。

**验证**：`:app:testDebugUnitTest` 1182 例 0 失败（1 跳过）+ `:translate:test` 136 例 0 失败；
`:app:assembleDebug` 通过；i18n 100%。

### 1.4.48

**输入框再砍到 28dp + 修「光标上偏」。**

① 真机（1.4.47）反馈输入框里的光标比文字高出一截，且框还可以再矮。框高 34 → **28dp**
   （13sp 行高 + 上下 6dp）；标签仍在框上方（10.5sp + 2dp 间距），不叠框线。

② 光标偏移的根因：占位符（12.5sp）与输入行（13sp）各用默认行盒，外层 Box 取较高者，
   输入行被顶到 Box 顶部，光标就比文字高。现在两者都固定 `lineHeight = 16.sp`、
   内层 Box 用 `CenterStart` 对齐；聚焦后隐藏占位符（否则光标会压住占位符第一个字）。

③ 行高比 1.4.47 再少 6dp/行（含标签与间距约 48dp/行），整块约 240dp；
   28dp 低于 44dp 推荐命中区 —— 输入框不是开关，真机仍觉得难点只改 `minHeight` 一处。

**验证**：`:app:testDebugUnitTest` 1181 例 0 失败（1 跳过）+ `:translate:test` 136 例 0 失败；
`:app:assembleDebug` 通过；i18n 100%。

### 1.4.47

**回滚「标签压边框」，恢复常规紧凑表单：34dp 框高保留，块高比 1.4.45 约 −15%。**

① 1.4.46 的 −1/3 是靠把标签压到输入框上边框换来的；真机读感不对（框线被标签打断、
标签与值贴太近、三个框看起来黏成一块）。这一版**回滚**：标签回到框上方一行（10.5sp），
间距 3dp；框高仍 34dp（13sp + 上下 7dp），框间距 5dp。
② 「获取模型列表」徽章移回**标签行右侧**（决策五的原始形态），框内空间留给模型名；
Key 的「显示 / 隐藏」仍留在框内右侧。
③ 保留上一版的其余收紧：芯片 2dp 纵向、按钮 12sp/10×5、说明 10sp、块内边距 10/8。
整块约 260dp（1.4.45 约 302dp，−14%），比 1.4.45 明显紧凑，但不牺牲「标签 / 值 / 框线」
三者的正常关系。
④ 结论写进规范 §19.4：**密度不能靠破坏输入框的常规形态换**；要再往下压，应换形态
（例如「框内两行：标签小字 + 值」的 filled 字段），而不是把标签叠到框线上。

**验证**：`:app:testDebugUnitTest` 1181 例 0 失败（1 跳过）+ `:translate:test` 136 例 0 失败；
`:app:assembleDebug` 通过；i18n 100%。

### 1.4.46

> **未采用**：只出过一版本地装机包；「标签压到输入框边框」的形态在真机上被否决
> （标签打断框线、与值贴太近、三个框黏在一起），1.4.47 回滚成常规布局。

**翻译页凭据块第二压：标签压到输入框边框上，整块约 −1/3。**

① 真机反馈（1.4.45 截图）红框那一块还是太高。逐行算下来，最大的一截是**独立标签行**：
每行 15dp 文字 + 4dp 间距，三个字段约 57dp。改为标签坐在输入框**上边框**上
（`Gray100` 底盖住一小段框线，outlined 字段的标准做法），每行只剩 34dp 输入 + 6dp 行距。

② 输入框 40 → 34dp（13sp 行高 + 上下 7dp）；「显示 / 隐藏」与「获取模型列表」徽章
移进框内右侧，不再各占一行；芯片纵向 3 → 2dp、按钮 12sp/10×5、说明 10sp/14sp、
块内边距 10/8、行距 6dp。三项合计约 −30%。

③ 边界：34dp 低于 44dp 推荐命中区 —— 输入框不是开关（点进去才聚焦、旁边有卡片留白），
若真机仍觉得难点，只改 `CompactField` 的 `minHeight` 一处即可。

**验证**：`:app:testDebugUnitTest` 1181 例 0 失败（1 跳过）+ `:translate:test` 136 例 0 失败；
`:app:assembleDebug` 通过；i18n 100%。

### 1.4.45

**翻译页第二改：说明弹窗滚动条 / 凭据块弹簧折叠 + 密度再压 / 模型列表探测与二次确认落盘。**

① 说明弹窗右侧加**常驻可拖动滚动条**（20dp 命中区、3dp 条、最小拇指 28dp）：
`AlertDialog` 的滚动区没有系统条，用户看首屏不知道下面还有 11 条。拖拽按
「内容可滚距离 / 轨道可走距离」换算，不是 1:1。

② DeepSeek 凭据块改**可折叠**：折叠态只有一行 `ActionRow(凭据与模型)`，报
「已配置 / 未配置 Key」+「展开 / 收起」；默认 Key 空则展开（引导配置）、已配置则收起（省高度）。
展开 / 收起走 `AnimatedVisibility` + spring（展开 `MediumBouncy` 有过冲、收起 `NoBouncy`），
不是固定铺展；换服务商时清掉上一家的探测结果。

③ 块内密度再压一档：自绘 40dp `CompactField`（Material `OutlinedTextField` 是 56dp）、
标签 11sp、行距 8dp、候选芯片 11sp/7×3、按钮 12.5sp/10×6、隐私说明 10.5sp；
描边仍走 `BorderControl`（1.4.11 的 3:1）。

④ 模型行右侧新增**「获取模型列表」蓝底徽章**：`GET {baseUrl}/models`（Bearer，OpenAI 兼容）；
只填域名时自动补 `https://`；失败在行内按原因提示（未填 Key / 空列表 / 网络不可达 / 超时 /
HTTP 状态），**不写任何配置** —— 探测只读输入框草稿。

⑤ 探测结果进**弹性勾选弹窗**（`scaleIn` spring），勾选后点「保存」再进**二次确认**：
正文是产品给定的安全边界（官方版本不上传含接口地址 / 密钥 / 模型列表的配置、无任何合作、
卸载后无法恢复；任何提供「配置恢复」的版本均视为被篡改的恶意版本）。确认后才写
`translate.deepseek.models`（JSON 数组保序），它只作候选芯片、**不参与翻译请求**。

⑥ 探测逻辑放 `:translate`（`DeepSeekModels`）：一次 GET 不必重建 Rust `.so`；
Key 只进 `Authorization` 头，不写日志 / 不进异常文案。`DeepSeekModelsTest` 7 例钉住
端点拼接（空地址 / 去尾斜杠 / 已带 `/models` / 只填域名补 https）与响应解析（去重排序 / 坏 JSON / 空 Key）。

**验证**：`:app:testDebugUnitTest` 1181 例 0 失败（1 跳过）+ `:translate:test` 136 例 0 失败
（含新增 `DeepSeekModelsTest` 7 例）；`:app:assembleDebug` 通过；i18n 100%。

### 1.4.44

**设置第五轮：翻译页压密 —— 主页删掉总开关、570 字说明收进弹窗、页头加「!」徽标。**

① 主页「翻译」组删掉「自动翻译正文」开关：它与翻译页顶部那个开关读写同一份
`translate.enabled`，而 `modules-design.md` §1 写的是「开启入口只有一个」—— 两处各放一个，
用户改一边后另一边要回主页才看得到。总开关留在翻译页（与它解释的悬浮球同屏），
主页行数 13 → 12，整页再少 76dp（旧行含 2 行说明）。

② 翻译页整页压密：根部 provide `SettingsDensity.Compact`（44dp 行高），八组全部卡片化；
`ModeOptionRow` 不再硬编码 16/12dp 与 18dp 圆点，改读密度表新增的 `optionPadV`（12→8dp）/
`optionDotSize`（18→16dp）；开关本体缩到 0.85。卡片化后 `SettingsSectionTitle`（唯一的
无卡片过渡态、也是规范 §4.4 点名的最后一个例外）删除。

③ 长说明收进弹窗：页尾 571 字的 `translate_notes_body` 整段下线，行内 16 条说明/描述压到
≤22 字（一句放得下），被砍掉的解释按 11 条短句进新的 `SettingsNotesDialog`；页头右上角新增
18dp 红色「!」徽标（40dp 命中区、`DangerText` 底 / `DangerSurface` 字，浅色 7.9:1、深色 5.2:1）
打开它。说明的三种去处（行内副作用 / 弹窗解释 / 删除复述）立成规范 §十八。

④ 顺带把 UI 文案从 `:translate` 模块移出：`TranslateProvider` / `TranslateLang` 只留 `code`，
服务名与语言名走 `R.string` —— 切英文后不再出现「MyMemory（免费）」「中文（简体）」这类中文字面量
（旧代码里它们是模块内的常量字符串，i18n 覆盖不到）。

⑤ 钉子（`SettingsSpecTest`）：`设置主页用紧凑密度且只影响主页` → `设置页的密度只在各自根上
provide 一次`（主页 1 / 翻译页 1 / 其它 0）；新增「主页翻译组只剩入口」「翻译页已卡片化_长说明
收进弹窗」「翻译页行内说明控制在一行」3 条。

**验证**：`:app:testDebugUnitTest` 1308 例 0 失败（1 跳过）；`:app:assembleDebug` 通过；i18n 100%。

### 1.4.43

**玻璃导航栏说明「按状态说话」：关讲现状，开讲已发生。**

① 1.4.42 的静态一句（「默认主题导航栏；开启后任意主题均为悬浮玻璃」）在真机上不再省略，但它仍是
「解释」：用户得先读完一句，再回头对照开关，才知道现在是什么形态。这个开关只有两态，
说明完全可以直说。

② 改为两句、随开关切换：

| 状态 | 文案 | 字数 |
|---|---|---|
| 关 | 当前主题导航栏，玻璃悬浮默认关闭 | 16 |
| 开 | 悬浮玻璃已应用，原生导航已替换 | 15 |

12sp 下约 192 / 180dp，文本区约 272dp —— 余量足够，于是**回到默认 12sp**（不再为省宽度缩字），
仍保留 `subFullWidth` + `subMaxLines = 1` 兜住系统字号放大。

③ 语义没变：底栏形态是全局偏好（`GlassNavigationRuntime.enabled`），与主题模式正交，
浅色 / 深色 / 跟随系统下都生效。

④ 钉子（`SettingsSpecTest`）：`note_glass_navigation_off` / `_on` 两句都必须存在且 ≤22 字；
主题页必须 `subFullWidth = true` + `subMaxLines = 1` + 按 `glassNavigation` 取文案（状态驱动）。

**验证**：`:app:testDebugUnitTest` 全绿；`:app:assembleDebug` 通过；i18n 100%。

### 1.4.42

> **未出包**：21 字文案在下一轮被「按状态说话」替换，`versionCode` 302 只用于区分版本流水。

**玻璃导航栏说明再压：24 → 21 字，并明确「任意主题都生效」。**

① 1.4.41 把说明改成独占整行宽 + 11sp 后，真机截图里仍然省略了尾巴（「…悬浮玻璃…」）：
24 字 × 11sp = 264dp，而文本区只有约 272dp —— 只差 8dp，Compose 的省略号把余量吃掉了。
**贴着上界就是会翻车**，这次不再抠字号，而是收文案。

② 文案收到 **21 字**：「默认主题导航栏；开启后任意主题均为悬浮玻璃」（21 × 11sp ≈ 231dp，
余量约 40dp）。顺带把语义写明：这一项跟主题模式**正交** —— 它是一份全局偏好
（`GlassNavigationRuntime.enabled`），浅色 / 深色 / 跟随系统下都生效，不是「深色专用皮肤」。

③ 钉子：`note_glass_navigation` 文案 ≤ 22 字（272dp 文本区在 11sp 下的上限），
防止下次又有人往这句里加字。

**验证**：`:app:testDebugUnitTest` 全绿；`:app:assembleDebug` 通过；i18n 100%。

### 1.4.41

> 真机中间包：说明仍会省略尾巴，下一轮改为「按状态说话」（`versionCode` 301，与 303 同一次提交）。

**玻璃导航栏说明压成一行：24 字、11sp、独占整行宽。**

① 主题页第二张卡只有一行开关，说明 29 个字在 12sp 下折成两行，把这张卡撑到 76dp ——
上面三档单选是 48dp 一行，节奏对不上。用户决策：文案改成「默认原生主题导航，开启后导航栏
变更为悬浮玻璃样式」（24 字），并压成一行。

② 先量再定字号。设备实测 **360dp × 792dp**（1440×3168 @640dpi，`font_scale = 1.0`），
那一行的文本列 = 360 − 24（分组内边距）− 32（行内边距）− 32（图标 + 间距）− 64（间距 + 开关）
≈ **210dp**。24 个字放进 210dp 要 **8.3sp** —— 低于可读线，所以不是「把字缩到看不见」，
而是把说明**改成独占一行、占满行宽**（约 272dp，左边缘与名称对齐）：11sp × 24 字 ≈ 264dp，正好落下。

③ 实现：`SwitchRow` 新增 `subFullWidth`（默认 false，其余开关行一字未改）+ 说明覆盖参数
（`subFontSize` / `subLineHeight` / `subMaxLines`）。开关本体抽成 `SwitchControl`，两种形态共用。

④ 系统字号再放大时**省略尾巴**而不是折行 —— `maxLines = 1` 是硬约束：一句解释不值得
把卡片重新撑回两行（与 §十七「一行一条」同一条取舍）。

⑤ 钉子（`SettingsSpecTest`）：主题页必须 `subFullWidth = true` + `subMaxLines = 1` +
`subFontSize = 11.sp`，且 `note_glass_navigation` 文案 ≤ 24 字（宽度预算的机械表达）。

**验证**：`:app:testDebugUnitTest` 全绿；`:app:assembleDebug` 通过；i18n 100%。

### 1.4.40

> 与 1.4.41–1.4.43 同属一次提交：这一版是主题页首次真机验证的中间包（`versionCode` 300）。

**主题单开一页：外观类设置收拢到一处，设置主页只留入口。**

① 1.4.38 压密之后，主页还剩两处「外观」：主题三档分段控件、悬浮玻璃导航栏开关。
两者都不是功能，是外观；却分住在主页两行里，而且都在就地展开。用户决策：主题单开一页，
玻璃导航栏作为选项并进去。理由不止「少两行」——外观是一**族**设置，后面还有整套 UI 设计风格 /
皮肤（`coui-adoption-design.md` §11 的 D1/D2）；每加一族成员就让主页多一行，刚压密的主页
会重新长回「设置项容器」。

② 新页 `ui/settings/ThemeScreen.kt`（`SubPage.Theme`，depth 2，返回设置主页）：
「主题模式」三档单选（`ModeOptionRow`：跟随系统 / 浅色 / 深色）+「导航栏」里的悬浮玻璃导航栏开关。
「跟随系统」那行报**增量信息**（`当前系统：浅色`），不是复述档位名；三档之所以不用分段控件，
是因为「跟随系统跟的是什么」需要一个说明位置 —— 分段控件并排放不下（规范 §5.2 / §5.4）。

③ 主页「外观」组只剩两行：`主题 跟随系统 ›`（值列与主题页同源，取 `ThemeMode.labelRes`）、
`语言 跟随系统 ›`。`ChoiceRow` 从主页退出（行型使用数 5 → 4），整页再少一行（约 −44dp），
估算 956 → 640dp（−33%）。玻璃导航的偏好读写也从主页搬走 —— 主页不再订阅它。

④ **规范升级（§十七）**：外观类（主题模式 / 底栏形态 / 后续 UI 风格与皮肤）**只允许**在主题页出现，
别处不再放同类开关；新增一族外观设置 = 在主题页加分组，主页不为它长高。

⑤ 钉子（`SettingsSpecTest`）：新增「主题三档在主题页_主页只留入口」（主题页必须
`ThemeMode.entries` + `ModeOptionRow`，主页不许出现 `ThemeMode.entries` / `ChoiceRow(`，
且必须是带值的入口行）与「悬浮玻璃导航栏开关只在主题页」（主题页有 `SwitchRow` +
`GlassNavigationRuntime.set`，主页不许出现该开关）；二级页清单补 `Theme`；主页行型阈值 5 → 4。

⑥ 交互原型：`docs/specs/prototypes/settings-compact.html` 增加第三台机器「主题页」，
压后那台的「外观」组同步改成两个入口；排单板新增「主题页（新）」一条。

**验证**：`:app:testDebugUnitTest` 1176 例 0 失败（1 跳过）；`:app:assembleDebug` 通过；
i18n 100%（新增 4 条中英文案）。

### 1.4.39

**设置卡片去黑边：边界交给 Gray100 底与 40% 分隔线，不交给纯黑 1dp。**

① 1.4.38 压密后真机截图暴露了一个「压缩反而更重」的问题：七张卡各一圈 `BorderEmphasis`
（浅色板 `#000000`、1dp），加上组内分隔线也是实色黑，整页读成一张线框图 —— 用户反馈原话
「取消掉黑边」。黑线本来是用来替代「卡片与画布同色」的，但压密之后每一行只有 44dp，
**线成了页面上视觉重量最大的东西**，层级正好反了。

② 改法：`SettingsSection` 不再画描边，边界只由 `Gray100` 底 + 10dp 圆角给（与首页 `HomeGroupCard`、
常用仓库卡同一套容器语言）；组内分隔线从实色黑降为 `BorderEmphasis` 的 **40%**（与首页 `TodoDivider`
同一档）—— 只用来断行，不用来框内容。这与 1.4.37「更多手柄去黑边」是同一条结论：
**纯黑线是最后手段，不是默认装饰**。

③ 顺带把卡片底统一成 `Gray100`（两档一起）：原先只有紧凑档换底，因为二级页保留描边还能立住；
描边一去掉，`BackgroundSecondary`（浅色 == 画布纯白）的卡片就没有边界了。`SettingsDensity.filledCard`
因此删除 —— 卡片容器不再分档，密度只管尺寸。

④ **交互控件的边界没动**：分段控件、二级按钮仍走 `BorderControl`（浅色 `#000000`）。
那不是装饰，是 WCAG 1.4.11 要求的 3:1 控件边界；要软化得先算对比度，不能跟着卡片一起删。

⑤ 钉子（`SettingsSpecTest`）：`行高与图标尺寸符合规范` 里「卡片可见底色」由 `filledCard = true`
改为断言 `.background(Primer.Gray100)`，并新增两条 —— 卡片不许出现 `.border(`、分隔线必须是
`Primer.BorderEmphasis.copy(alpha = 0.4f)`。两条都是「看起来像又回去了」的退化，编译与单测都不会报。

**验证**：`:app:testDebugUnitTest` 全绿；`:app:assembleDebug` 通过；交互原型
`docs/specs/prototypes/settings-compact.html` 增加「卡片描边（旧形态）」旋钮，可与压前对照。

### 1.4.38

> 这一版只为真机验证出过包，**未单独提交**：与 1.4.39 合并为一次提交（`versionCode` 298 只用来区分那一版 APK）。

**设置主页压密：从「设置项容器」改成「入口索引」—— 说明文字下线、账户只留入口、卡片先给边界。**

① 主页的垂直成本不在行高，在**说明**。旧版 7 行带解释（主题 30 字 / 玻璃导航 26 字 / 通知 27 字 /
自动翻译 23 字 / 代理 30 字 / 慢帧日志 52 字 / 仓库凭据 18 字，合计 206 字），把 14 行撑到约 922dp；
用户决策是「单一入口条目，不带多余任何描述」，于是这些说明整体下线（归各自二级页），
主页只回答「有哪些入口、现在是什么状态」。估算 956 → 680dp（**−29%**），行数不变（不是靠合并入口）。

② 账户卡删掉。旧卡展示头像 / 登录名 / `github.com` / 状态胶囊，回答的是「我是谁」，
而主页回答不了「怎么换、还有谁、令牌还行不行」—— 那些都在账号管理页（列表 + `⋮` + 删除确认）。
改成一行 `NavRow`「账号管理」（`Icons.Filled.Person`），`AccountRow` 组件随之删除（唯一调用点就是旧主页）。
代价已接受：令牌失效/限流不再在第一屏可见；将来若要恢复，正确形态是**异常才出现的状态胶囊**，不是搬回身份卡。

③ 先给边界，再谈压密。卡片底从 `BackgroundSecondary` 换成 `Gray100` —— 浅色板里前者 == 画布纯白，
说明一删，卡片内留白与卡间间距就并成一片白，压缩只会更糊（同 c77e8fc 常用仓库卡那条结论）。
圆角仍 10dp，与首页 `HomeGroupCard` 同一套容器语言。

④ 尺寸压密做成**密度外参**，不是第二套行组件：`SettingsRow.kt` 新增
`SettingsDensity.Comfort/Compact` + `LocalSettingsDensity`（`staticCompositionLocalOf`，默认 Comfort）。
设置主页在根部 provide 一次 `Compact`：行 48→44dp、左右 16→14dp、图标 20→18dp、图标↔文字 12→10dp、
分组留白 6→4dp、组标签 12→11sp、值列 12→11sp、`›` 20→18dp。**二级页一行都没改**。
行型仍是封闭集合里的那六种 —— 再写一套 `CompactNavRow` 等于把刚收掉的 8 套换成 2 套 × 6 种。

⑤ 顺带修掉两处规范违例：`通知` 组与组内行同名（§3.2）→ 单行卡片去掉组标签；
「关于」行的 23 字版本号值删掉（关于页里更完整）。**保留**的例外：本地仓库禁用行的原因（§6.3 强制，
仍是唯一的两行行）、危险行的「不可撤销」与二次确认（§7.2）。

⑥ 钉子（`SettingsSpecTest`）：新增「主页不展开说明文字」（只扫主页区段，通知页允许保留说明 ——
整段扫会假红）、「主页用紧凑密度且只影响主页」（全文件 `LocalSettingsDensity provides` 只许 1 处）；
**反转**原「设置页必须把 avatarUrl 传给 AccountRow」→「主页不再渲染账号身份，只留账号管理入口」；
更新行组件清单（阈值 6→5）、名称列内边距、行型骨架名单（去 `AccountRow`）；删掉随组件一起消失的
`账户行用统一头像组件` 那条。密度值本身也钉住（`rowMinHeight = 44.dp` / `iconSize = 18.dp` / `filledCard = true`）。

⑦ 交互原型：`docs/specs/prototypes/settings-compact.html`（**单文件、无外部依赖、侧边栏直接打开**）——
压前/压后双机实时对比（`offsetHeight` 实测高度）、5 个尺寸旋钮 + 4 个预设、随旋钮更新的 Compose 片段，
以及其余 10 个设置页的**排单板**（A 只删说明 / B 压密度 / C 重组 IA，可导出 Markdown 交接）。
决策长文与逐行压前压后：`docs/specs/settings-compact-redesign.md`；规范落点：`settings-design.md` §十六。

**验证**：`:app:testDebugUnitTest` 1175 例 0 失败（1 跳过）；`tools/i18n/check-i18n.py` 100%；
`:app:assembleDebug` 通过。**未做真机目测**：本机 debug 包与已装 Beta 签名不同，覆盖安装需要卸载
（会清数据），不在本轮做法内 —— 44dp 命中区与深色下 `Gray100` 层次留给下一轮装机确认。

### 1.4.37

**「更多」手柄去黑边 + 弹层改通宽抽屉 + 回弹进场：把「按钮语言」从一行图标里拿出去。**

① 手柄不再画外框。原先它是 `Gray150` 圆底 + 1dp `BorderEmphasis` 描边，而那个 token 在浅色板是
`#000000`、深色板是 `#30363D` —— 同一个按钮在两种主题下的「按钮感」差 10 倍，说明这圈描边
**不承载信息**，只是牌子的副产物；它坐在一行没有容器的图标里，就成了整条底栏对比度最高的东西
（用户反馈原话：「最后一位带有那个大黑边」）。现在常态透明、按下才浮一层 `Gray150`、展开才是
`Blue500` 实心；高亮态（仓库页落在 PR / 提交 / 设置）从「描边变蓝」改成「图标转蓝」，
与 Tab 选中态同一种语言。

② 展开态不再把 `MoreHoriz` 转 90°。转完就是 `MoreVert`，讲的还是「更多」，而此刻用户需要知道的是
「再点一下关掉」。改白色 `✕`，走 `AnimatedMorphIcon(MorphIcons.MoreOpen)`；台账新增这一对并声明
**降级**（`MoreHoriz` 3 条子路径 vs `Close` 1 条），`MorphPairTest` 照旧校验「声明与实测一致」。
图标统一 17dp：`⋯` 只占 17×4，`✕` 占满 17×17 —— 同尺寸下 `✕` 会明显更重，两者一起收到 17dp
才光学对等。

③ 弹层从 196dp 的锚定气泡改成**贴底栏的通宽抽屉**：左右各 12dp、底边仍落在手柄顶边上方 8dp
（锚定关系没丢）、行高收成固定 44dp（旧版由内容撑出约 46dp）。进场 `morePanelEnter()` =
**整块从栏线以下抬起**（行程 = 内容高 + 8dp）+ `spring(ζ=0.40, stiffness=560)` + 120ms 淡入；
窗口顶部留内容高 30% 的空白吃过冲（ζ=0.40 约 25% 行程，不留会裁掉面板顶部一截）。
退场 160ms、**不过冲**（收回再弹一下会显得没关上）。这是 `ui-design.md` §3「元素级不做回弹」的
**唯一显式例外**，边界（低频、用户主动打开、锚点明确；高频入口不要跟）已写进那份规格。

④ 点击语义收成三层：面板内点行 → 执行并收起；**面板之外** → 收起，其中「窗口内、面板外」的
区域（顶部为过冲预留的透明留白、左右阴影边距、底部 8dp 缝）系统 outside-touch 到不了，新增一层
透明 `pointerInput` 负责；面板本体的空白处（行间隙、内边距）吞掉点击，不关。返回键与再点手柄同样收起。

⑤ 钉子：`MorphWiringTest` 新增「手柄接了台账、源码里不得再出现 `rotationZ`、进场必须走
`morePanelEnter`」—— 这三条都是编译不报、单测不红、只有真机肉眼能发现的退化。

### 1.4.36

**「管理常用仓库」补齐体感：卡片参数与另两处仓库卡对齐 + 滚动边缘反馈 + 选中态动画。**

① 卡片对齐（上一版只改了选中态与文案，尺寸还是上一代规格）：圆角 12 → 10dp、卡距 10 → 6dp、
内边距 14 → `h14·v8`、名字 15 → 14sp、描述 13 → 12sp 并显式 `lineHeight = 15.sp` + 省略号、
名字↔描述 4 → 2dp、描述↔元信息 8 → 6dp。一行约省 22dp，20 行约多半屏。
空描述也补了居中 11sp 占位（`state_no_repo_description`，与另两处同一句）—— 20 行连续列表里
少一行字会读成「被截断」，而不是「这个仓库没描述」。

② 滚动边缘反馈：顶部一条 1dp `Primer.Border` 在离开首项时 140ms 淡入；底部 28dp 渐隐遮罩
（透明 → 页面底色）在还有内容可滚时淡入、到底自动消失。两个判断都走 `derivedStateOf`
（`firstVisibleItemIndex/ScrollOffset`、`layoutInfo` 末项），alpha 只在 `graphicsLayer` 里读 ——
滚动期间零重组，与 `Motion.kt` 对 `skeletonBlock` 的约定一致。
**没做**「标题栏压缩 / 条目随滚动缩放」：前者要把标题栏挪进滚动容器、改整页结构；后者 20 行连续滚、
每一条都在动，与“安静扫读”冲突，且需要在 item 组合期读滚动偏移（正是 `Motion.kt` 禁止的那一类）。

③ 选中反馈（原来三处全是硬切）：卡片底色 `Gray100 ⇄ InfoSurfaceStrong` 走 `animateColorAsState`
180ms（`ElementMotion.COLOR_MS`，与导航栏选中项同一档）；行尾对勾从「`if (selected)` 才加
10dp + 20dp」改成**槽位常驻 + 图标 220ms 缩放淡入**（0.6→1）—— 这同时修掉一个真 bug：
原先每次勾选/取消，整行文字列宽都会变 30dp、描述跟着重排；右上角计数徽标在数字变化时
0.9→1 轻弹 220ms，首次进页不弹。

验证：`assembleDebug` 通过并装机（`com.branchbase.beta` 1.4.35 预览版）真机逐项确认（滚动边缘 /
选中渐变 / 徽标轻弹）；单元测试由 CI 跑全套复核。

### 1.4.35

**「管理常用仓库」收口：选中态从「一圈黑框」改成卡片底色 + 蓝环，右上角计数改成可点的徽标，规则与已置顶清单收进底部抽屉。**

① 选中态原来靠边框：**每一张**未选中的卡都带 1dp `Primer.Border`，选中的只是「1.5dp 蓝框 + 6% 蓝底」——
满屏 20 张都是框，扫视时读不出哪几张已置顶。改为：未选中 `Gray100` 底、**无描边**；选中
`InfoSurfaceStrong`（浅色 #E3F0FF / 深色 #12304F）浅蓝实底 + 1.5dp `Blue500` 蓝环 + 右侧对勾。
底色用实底 token 而不是 `Blue500.copy(alpha = …)`：6% 叠在灰底上几乎看不出来，而实底在深浅两套色板里
都各自定义过，深色板不会随底下那层漂移。

② 列表上方那行（说明 + 清除）整行删掉：说明只在第一次有用、清除只在有选中时有用，却每进一次页都占一行。
改成右上角一粒**可点的蓝底徽标**（`InfoSurface` + `Blue500` 35% 环 + `Blue600` 12sp），点开底部抽屉：
标题 + 「全部取消置顶」、两枚徽标（蓝「已置顶 N / 5」= 状态，灰「共 M 个仓库」= 规模 —— 两类信息，
同色同形会被读成一件事）、一条带底色的顺序说明（「最多 5 个，顺序就是首页的显示顺序」，顺带解释了行首序号）、
已置顶清单（浅灰底条目、序号 = 首页格位、✕ 单个移除）、空态文案。徽标做小的那档（11.5sp / 8×3 内边距）
是为了不压过抽屉里 15sp 的标题。

③ 文案随语义走：页面叫「管理常用仓库」、动作是「置顶到首页」，旧文案一路说「选中 / 已选」。
统一成「置顶」：徽标与抽屉计数都用「已置顶 N / 5」（分母是上限，直接回答「还能放几个」）——
原来的「已选 N / 共 M」是通知页「已选 / 共可见条数」的句式（`NotificationPanel`），拿它扛「上限」是错的。
死掉的 `note_frequent_repos_hint`（中英各一条）删除；新增 `label_frequent_repos_pinned_count`、
`note_frequent_repos_pin_order`、`label_frequent_repos_total_repos`、`action_unpin_all`，
重写 `label_frequent_repos_pinned` / `note_frequent_repos_selected_empty`；
`tools/i18n/check-i18n.py --min-coverage 100` 通过。

验证：`assembleDebug` 通过并装机（`com.branchbase.beta`），真机确认三层（选中底色 / 徽标 / 抽屉）；
本版只改 Compose 与资源，单元测试由 CI 跑全套复核。已知待办：抽屉未做滚动，系统字号 ≥1.3× 时
5 行会偏挤；深色板里提示块（`Gray150`）与行底（`Gray100`）都落在 `#161B22`，需要时改 token 分开。

### 1.4.34

**`core/tests/git_shallow_repair.rs` 的 6 个用例串行跑，修「两个用例抢同一号端口」造成的 CI 偶发红。**

① 现象：1.4.33 首推时 CI 的 `rust` job 红在 `fetch_deepen_在缺对象且无浅边界时自愈并加深`，
报错是一句 `git ["clone", …, "git://127.0.0.1:42287/…"] 失败: fatal: unable to connect …
Connection refused`。同一次提交里其余 6 个 job 全绿、`core/**` 零改动 —— 与本版 UI 改动无关。

② 根因：`free_port()` 先 `bind 127.0.0.1:0` 拿号、再关掉，随后才交给 `git daemon` 去 bind；
并行跑时两个用例可能拿到**同一号端口** —— 先到的 daemon 占住它，后到的撞 `EADDRINUSE` 直接退出。
而 `start_daemon` 的 5 秒就绪循环超时后只是 `break`（不报错），于是失败退化成一句
connection refused，真正的原因（端口被占）留在没人看的 `daemon.log` 里。

③ 修法（用户选定「串行化」而不是「改就绪逻辑」）：加 `static SERIAL: Mutex<()>` + `serial()`，
6 个用例开头各持有一把直到用例结束。cargo 没有「只给某个测试文件传 `--test-threads=1`」的开关
（`cargo test --test <name> -- --test-threads=1` 要显式点名 target，而 CI 跑的是裸 `cargo test`），
把 `RUST_TEST_THREADS=1` 写进 `.cargo/config.toml` 又会把整个 workspace 串行化 ——
这把锁的粒度正好是「一个测试文件」，不改变任何断言。

验证：本机编不了 Rust（缺 `cmake`，`git2` 走 vendored-libgit2 + vendored-openssl），只做了语法校验
（`rustc --emit=metadata` 仅报 4 个 `E0433 找不到 git2`）；通过与否则由 CI 的 `rust` job 判定。

### 1.4.33

**个人页「热门仓库」卡改用首页「常用仓库」的压密参数：去黑框、`Gray100` 底、星数进元信息行。**

① 两处仓库卡参数分叉：首页卡在 1.4.32 已压到 `horizontal = 14 / vertical = 8` 内边距、10dp 圆角、
6dp 卡距、名字 14sp、描述 12sp / `lineHeight = 15.sp` / 限 2 行；个人页这张还是 12dp 内边距、
6dp 圆角 + 1dp `BorderEmphasis` 描边。本次把首页那套数值原样搬过来，并**删掉描边** ——
浅色板上那圈黑线在 6dp 卡距下是相邻两张卡之间最响的东西。空描述同样换成居中 11sp 灰字占位
（`state_no_repo_description`）。个人页「仓库」列表共用同一个 `RepoCard`，因此一并生效。

② 没有语言的仓库会矮一截：元信息行原先只装语言（`/user/repos` 里 `language` 大量为 null），
语言为空时整行消失，卡片比邻居**矮约 22dp**（6dp 行距 + 12sp 文本行高），真机上看像被截断
（`awesome-dsha-plugins`）。留一条等高空行又会被读成「还在加载」，与 1.4.32 空描述
「用占位文字而不是留白」的结论相反；而语言不能编造「未知语言」（1.4.32 ③ 刚修过字面量 `null`）。
改为**星数从名称行搬进元信息行** —— 星数必然有值（最少 0），行因此无条件渲染、卡片等高；
顺带显示 `forks`（`RepoItem` 早已解析，此前没用上）。首页 / 常用仓库页 / 星标页本来就是这套写法，
「热门仓库」是唯一的例外，本版收齐。

③ 骨架屏同步：名称行不再有右侧星块（星数已下移），元信息行补成「语言点 + 语言名 + ★ + 数字」
四个占位，尺寸与真卡对齐 —— 骨架与真卡是同一份约定，不同步的话数据到达时会跳一下。

验证：`:app:testDebugUnitTest` 145 个测试类 1302 例 0 失败（1 跳过）；
`tools/i18n/check-i18n.py --min-coverage 100` 通过；`assembleDebug` 通过并装机（`com.branchbase.beta`），
真机确认四张卡等高、描边已去。

遗留（本版不动）：星数仍印原始值（`3717`），首页卡是 `9.5k` 缩写 —— 该不该抽一份共享
`formatCount`（现有 HomeScreen / RepositoryOverviewScreen / SearchScreen 三份私有实现）待定。

### 1.4.32

**首页「常用仓库」卡片压密 + 让它有边界，修描述在 Android 上印出 `null`。**

① 卡节距 122 → 94dp（一张两行描述的卡）：内边距 14 → `horizontal = 14.dp / vertical = 8.dp`，
卡间距 10 → 6，名字↔描述 4 → 2，描述↔元信息 10 → 6；名字 15 → 14sp，描述 13 → 12sp 并显式
`lineHeight = 15.sp`（12sp 的默认行高 ≈16.2sp，两行白多 2dp），描述限 2 行 + 省略号（描述只是
提示，不值得为第 3 行撑高整张卡）；区块标题上下 4/8 → 2/6。五张卡合计少约 140dp。

② 卡片原先**没有边界**：底色取 `Primer.BackgroundSecondary`，而浅色板里它 == `canvas` ==
`#FFFFFF`（`LightPrimerPalette`），于是卡内留白与卡间间距并成同一片白 —— 压缩只在行距上生效，
间距压到 6dp 也读不出「缝」，只会让相邻仓库贴在一起。改 `Primer.Gray100`（#F7F7F9）+ 圆角
10dp，与首页 `HomeGroupCard`（「待处理」「进行中」）同一套容器语言，首页至此只有一种卡片形态。

③ 真机上描述印出字符串 `null`（见 PUIInstaller 那条）：`org.json` 的 `optString` 对 JSON `null`
的返回**两平台不一致** —— JVM 实现返回 `""`，Android 实现返回 `"null"`。所以
`MyReposSourceTest` 里的 `assertEquals("", repos[0].desc)` 一直是过的，真机却在印 null：
测试替这个 bug 做了无罪证明。改为显式 `isNull` 判据（`JSONObject.stringOrNull` /
`stringOrEmpty` 两个小工具），`language` 同样处理 —— 否则会多出一个叫 "null" 的语言 + 灰圆点。

④ 空描述不再让整行消失：给一行 11sp `TextTertiary` 居中占位「此项目暂无描述」（中英各一条
字符串，`state_no_repo_description`），卡片节奏不断档，也不至于被误读成「还在加载」。

设计稿与可切原型：`docs/specs/prototypes/frequent-repos-card.html` —— 411dp 机身按屏宽缩放、
6 个数值可拖、四个预设（原始 / 上版 / 本轮 / 更激进），实时给出各卡高度与对应 Compose 片段。

验证：`:app:testDebugUnitTest` 136 例 0 失败；`tools/i18n/check-i18n.py` app en 1807/1807 = 100%；
`assembleDebug` 通过并装机（`com.branchbase.beta`）。

### 1.4.31

**首页「待处理」改造成「无框 + 可折叠」的四态容器，顺带修掉「断网也显示没有待办」。**

① 三态压成两态（真 bug）：三个计数是 `Int`，`loadCachedCount` 失败 `?: return 0`，于是
「缓存过期正在回源」「断网 / 401 / 限流」「确实为 0」在界面上完全同帧 —— 首页会断言
「没有待办」，而用户其实什么都不知道（`LoadState.kt` 里「不能从列表空不空反推」那条规矩，
这里正好反着来）。改成 `Int?`（`null` = 这一路没取到，**不是 0**），新增 `TodoState` 四态
（Loading / Empty / Failed / Ready），判空必须**三项都明确为 0**；`TodoStateTest` 11 例钉住，
含「部分未知但已知项非零 → 仍然是有内容」（一路断网不该把整块变成失败）。
`warmUp` 被策略跳过时的 `null` 继续回退，不改预取语义。

② 空态吞掉三个入口：非空时三行是通知 / 待审 PR / 指派三个入口，全 0 时整段消失，
「待我审查」「分配给我」在首页再无入口。现在**空态 = 折叠态**：默认收起成一句「都处理完了」
（44dp），展开仍能看到三行（0 行灰、无箭头）。

③ 形态：去掉 1dp `BorderEmphasis` 描边（浅色板里它是纯黑，是首屏除正文外最重的线，而这块恰恰
可以没有内容，层级正好相反），改 `neutralFill` 浅底 + 圆角；行从 56dp 压到 44dp **单行**
（标题 + 计数靠右），与 44dp 折叠头同高；圆点 26→22。整块展开从 ≈213dp 降到 ≈179dp。

④ 折叠交互：头整行可点，`AnimatedVisibility` + `expandVertically(spring(dampingRatio = 0.55f,
stiffness = 420f))`（有过冲，tween 的等高展开就是「生硬」那一版）+ 箭头
`animateFloatAsState(spring(0.5f / 500f))`；收起 260ms tween（不弹）。读屏用
`stateDescription`（已折叠 / 已展开）+ `expand` / `collapse` 动作 —— Compose 1.10.3 的
`SemanticsProperties` **没有** `expanded`，这组是等价物。

⑤ 折叠记忆按账号（`home_todo_collapsed`，`TodoFoldStore`；键缺省 = 没手动切过 → 走状态默认），
失败态**强制展开**并给「重试」（只重跑计数，不连带重拉星标与活动）—— 把唯一恢复入口藏在折叠里，
等于让用户没有出路。**加载中默认折叠**：首帧还不知道结果，不折叠的话空态用户每次启动都会先看到
一屏骨架弹开、拿到「全 0」再收拢；加载完若确实有待办再带着回弹展开（重试期间则钉住展开，
不能把用户刚点开的「重试」顺手收起来）。

⑥ 视觉语言统一：**「进行中」也换成同一套无框分组**（`HomeGroupCard`，头 44dp、无描边、浅底），
头不可点（最多 3 条，收起没有收益，所以不给箭头），行高由内容决定；两块之间 10dp。同时补上
**头与展开体之间的分隔线** —— 原型里有（`.fold-inner` 的 `border-top`），Compose 侧漏了，
展开后「标题 + 三行」读起来像一段连续文本，而不是一个可折叠的块。

设计稿与可切原型：`docs/specs/prototypes/home-todo-empty.md`（草图在 `design/home-todo-empty/`）。

### 1.4.30

**修 Android 7.0/7.1 的桌面图标是 Android Studio 模板占位图。**

`app/src/main/res/mipmap-*/ic_launcher.webp` 与 `ic_launcher_round.webp`（5 个密度 × 2 形态）从建项目起
一直是 Studio 模板的绿色安卓机器人，从未替换。API 26+ 走 `mipmap-anydpi-v26/` 的 adaptive icon，
所以真机上完全看不出来；但 **`minSdk = 24`**，API 24/25 没有 adaptive icon 回退，**Android 7.0/7.1
用户桌面看到的就是那个绿机器人** —— 而落地页与 README 都写着「Android 7.0+」。

改为按 `ic_launcher_foreground.xml` / `ic_launcher_background.xml` 的矢量定义光栅化的 PNG（方形 + 圆形）。
关键比例：字形按**画布 70%** 还原，不是照搬 108dp 前景层的 `50.4 / 108 = 46.7%`。adaptive icon 的可视区
只有中心 72dp（外圈 18dp 是视差出血），`50.4 / 72 ≈ 70%` 才是 API 26+ 真机上看到的比例；照搬 46.7%
会让 7.x 图标明显偏小，和 8+ 并列时一眼能看出不是同一枚。

验证：`aapt2 compile` 逐个编译 10 个 PNG，退出码 0、10 个 `.flat` 条目、无空条目。

### 1.4.29

**GitHub Pages 落地页重构：流体首屏 + 五渠道矩阵 + 中英切换；字体改为内嵌，绕开「按 `lang` 选字体」的设备行为。**

① 旧页（`site/index.html`，7 KB 单文件）把五个渠道压成一张表、只有两个跳转入口，用户仍得自己认
asset 名；主目标是下载，却和「源码」「文档」视觉权重相等。重构为首屏玻璃卡片（下载是唯一实心按钮）
+ 五渠道卡片矩阵（Stable 进 `releases/latest`，其余四个统一进 `releases`，不写死版本号）。

② 首屏流体背景 vendored 自 [PavelDoGreat/WebGL-Fluid-Simulation](https://github.com/PavelDoGreat/WebGL-Fluid-Simulation)（MIT）：
上游 `script.js` 是 demo 页脚本，硬依赖 `.promo` / `#apple_link` / `dat.GUI` / `ga()`，直接引用即白屏；
剥离这些外壳并加 `pause/resume` 接口，滚出首屏即取消 rAF。恢复安全：`calcDeltaTime()` 有 1/60 s
钳位，长暂停后不会出现物理跳变。色相锁在 0.58–0.74（蓝→紫）贴合品牌色；初始泼溅由 5–25 降到 4–9，
并每 2.4–5.2 s 自动泼 1–2 次 —— 原版染料 1 s 就衰减完，静止页几秒后是一块死黑。

③ 字体是本次最大坑：目标设备（国产 ROM）的浏览器**按 `<html lang>` 挑字体**，`lang="en"` 会命中
被主题替换成宋体的「英文标准字体」，作者 CSS 里 `font-family` 写什么清单都压不住 —— 同一份清单实测
`lang=zh-CN` 得黑体、`lang=en` 得宋体；`Arial` / `system-ui` 在这类映射下也会落到衬线。唯一能越过的是
`@font-face`（同条件实测生效），故自托管 Outfit 可变字体 latin 子集（32 KB，100–900 全字重，SIL OFL 1.1），
CJK 仍走系统中文字体，`lang` 属性保持正确。

④ 双语用 `data-lang` + CSS 显隐，`<head>` 内联脚本在首绘前定语言（无 JS 时回落英文）。
**两语言的字号、行高、字距必须完全一致**，只允许文案不同 —— 任何按语言改 `font-size` 的做法都会在
切换瞬间「变大变小」，这一条在迭代中真实发生过并已回退。

⑤ 样式收敛成体系：字号 11 档 → 5 档、间距 17 个随手值 → 4px 基数 12 档、圆角 8 种 → 3 档；
行高只命名不改值（CJK 字形占满字面，行高宁松勿紧）。首屏载荷 108 KB / gzip 后约 51 KB，
零第三方运行时依赖；`pages.yml` 未改（本来就是 `path: site` 整体上传）。

⑥ 声明口径修正：原「免责声明」式的警示条改为正面合规块（`Not affiliated with GitHub, Inc.` + MIT 范围）；
`THIRD-PARTY-NOTICES.md` 补流体（MIT）与 Outfit（OFL 1.1）两条 vendored 记录。

### 1.4.28

**底栏按压反馈对齐主界面（安装态反馈）。**

个人页 / 仓库页的自定义底栏项原来整格 `clickable(indication = LocalIndication.current)`：
48dp 栏高下 ripple 会铺满整格，看起来是一块「方块阴影」；主界面 M3 的 ripple 被框架限制在
56×32 的指示器里，所以两边手感不一致。现在整格仍是点击目标（点偏也不会落空），
但 indication 置空，ripple 改挂到 **44×30 的图标胶囊** 上（仓库页为透明胶囊、个人页为常驻选中胶囊）；
玻璃栏的按压反馈（滑块透镜 + 指针高光）不变。规格见 [`bottom-bar-design.md`](bottom-bar-design.md) §三。

### 1.4.27

**底栏整体比例：原生栏 −2/5、玻璃栏 −1/4，四类底栏同高 48dp；只留图标；「更多」气泡收成一份。**

用户决策（2026-11-25）：原生底栏砍 2/5、压缩图标间距；悬浮玻璃栏砍 1/4；所有底栏选项只保留图标；
优化「更多」气泡的统一样式与按钮渲染。落地如下：

① **高度收到同一档**：主界面 M3 `NavigationBar` 80dp → 48dp（正好 −2/5）；玻璃栏容器 64dp → 48dp
（正好 −1/4）、内边距 4dp → 3dp、滑块 56 → 42dp。个人页整宽栏 60dp、仓库页 56dp 也一并落到 48dp ——
四档变一档，页面之间切栏不再跳。真源收到 `AdaptiveLayoutPolicy.BottomBarHeight/BottomBarPadding`，
`GlassBackdrop` 直接引用（`FloatingBarReservedHeight` 名义值随之 80 → 64dp）。

② **只留图标**：四类底栏都不再绘制 label；`labelRes` 保留为 `contentDescription`（读屏名与英文界面不丢）。
`AdaptiveLayoutPolicy.metrics()` 删掉 `wantsLabels` / `showLabels` 维度 —— 48dp 里没有文字的位置，
保留一个永远为 false 的开关只会让下一个人以为它还能开。

③ **压缩原生栏图标间距**：原生栏也改走宽度引擎 —— 360dp 手机上 2 个 Tab 收成 198dp 居中
（原来各占 1/4 屏、隔着一整块屏幕），6 个槽位时铺满可用宽，平板封顶 560dp。
M3 的 80dp 下限不能硬压：底色 + `navigationBarsPadding()` 移到外层 `Box`，
`NavigationBar` 设透明 + `tonalElevation = 0` + `windowInsets = 0`，只保留它的选中胶囊与点按态。

④ **「更多」气泡只有一份**：个人页自研 `Popup` 与仓库页 Material `DropdownMenu` 合并为
`ui/navigation/MoreBubble.kt` —— 32dp 圆手柄（展开旋转 90°、当前页落在菜单里时图标主蓝）、
白底 + 1dp `Primer.Border` + 16dp 圆角 + 12dp 阴影的 196dp 弹层、约 46dp 的按钮行（26dp 同色 12% 图标底 +
15dp 图标 + 13.5sp 文案）、危险项过分隔线、逐条 +28ms 错峰入场；弹层右对齐手柄并夹在屏幕 8dp 边距内。
仓库页原来那份读 Material 基线色，这次一并回到 `Primer` 池。

钉子：`AdaptiveLayoutPolicyTest` 更新宽度期望并新增「四档同高 48dp」；`GlassBackdropTest` 的结构钉子
（三层结构 / 3 处 `drawBackdrop` / 滑块跟随）不回归。规格与边界见
[`bottom-bar-design.md`](bottom-bar-design.md)。

### 1.4.26

**收尾：稳定码体系按「实验性」定稿（不删双读、写明风险与回退路径）。**

1.4.17–1.4.24 把传输 / git / auth / translate 四层的稳定码做完了，单测与 CI 覆盖的是
**解析、映射、归类与优先级**；但「制造一个本地故障 → 看界面那句话」这种逐场景真机验收
成本太高 —— 当前 DSHA 的屏幕识别速率很慢，四个场景 × 多次往返，收益抵不上等待。
所以**不宣称已验收**，按实验性定稿：

- `i18n-migration.md` 新增 **§16**：为什么是实验性 / 风险面与各自兜底 / 回退路径（按代价排序）/
  未验收清单（六个场景）/ 结论；
- **回退成本最低的一条**：从 `EngineError.kt` 的 `CODE_TABLE` 删掉某个码 → 该码变成未知 →
  界面回退成原文，**不用动 Rust、不用回滚 `.so`**；
- 原计划的「收尾删除双读分支」**取消**：旧文案双读是这个实验的安全网，永久保留；
- `EngineError` 的 KDoc 同步标注实验性、回退方式与四层码表。

行为零改动（只动文档与 KDoc）。

### 1.4.25

**补进度记录（1.4.23 / 1.4.24 的交接）。**

`review/progress-2026-11-24.md` 第十三节：多 UI 决策文档入库的边界（只入库、不改代码）、
auth / translate 换码的两个易漏点 ——

- 翻译失败文案会**上屏**（「测试连接」的原始原因），所以 `RustTranslateEngine` 必须把稳定码
  前缀剥掉；不剥就会把 `TRANSLATE_AUTH:` 贴到界面上；
- 归类口径必须逐条对齐：403 归 QUOTA（MyMemory 的 403 是额度耗尽）、`QUERY LENGTH LIMIT`
  归 UNKNOWN（我们自己的分片 bug，熔断会把 bug 藏起来）。

只改过程材料，不改代码。

### 1.4.24

**`auth` / `translate` 换码：登录失败与翻译失败也走稳定码（§14.4 第 3 条）。**

① **auth**（`core/src/auth/oauth.rs`）：三种失败带码 ——
- OAuth 交换：`AUTH_CLIENT_CREDENTIALS` / `AUTH_BAD_CODE` / `AUTH_REDIRECT_MISMATCH`
  （GitHub 错误体里的三种原因）+ `AUTH_GITHUB_ERROR`（其余）；
- 拉取用户：401/403 → `AUTH_FAILED`，其余 → `AUTH_GITHUB_ERROR`；
- 续期：`AUTH_REFRESH_FAILED`（refresh token 过期/被撤销都归这里）。
Kotlin 的 `classifyOAuthFailure` 改成**码优先**（正文关键词保留为迁移期兜底），
`LoginViewModel` 的 `Other` 分支改走 `engineErrorText`（原来是原样贴中文）。

② **translate**（`core/src/translate/{deepseek,mymemory}.rs`）：`TRANSLATE_AUTH` / `TRANSLATE_QUOTA` /
`TRANSLATE_NETWORK` / `TRANSLATE_UNSUPPORTED` / `TRANSLATE_EMPTY` / `TRANSLATE_QUERY_LIMIT` /
`TRANSLATE_UNKNOWN`；`:translate` 的 `TranslateEngine.classify` 先认码、再走原来的关键词
（**判定顺序不变**），新增 `splitErrorCode`；`RustTranslateEngine` 把码从**上屏文案**里剥掉
（码只用于分类，用户看到的仍是那句正文）。

行为口径：归类结果与换码前**逐条对齐** —— 403 仍归 QUOTA（MyMemory 的 403 就是额度耗尽，
不是认证），`QUERY LENGTH LIMIT` 仍归 UNKNOWN（那是我们自己的分片 bug，熔断会把 bug 藏起来）。

钉子：`:translate` 2 例（码映射 + 拆码）、`KeyLoginTest` 补 3 例（码优先）、
`EngineErrorTest` 1 例（auth 码 → 登录页文案）、`I18nUiTextTest` 新增 2 键。

### 1.4.23

**收录「COUI 风格 + 多 UI 体系」评估与决策记录（来自并行会话的规划文档）。**

`docs/specs/coui-adoption-design.md`：§2–§10 是引 COUI 2.1.0 的**成本与风险基线** ——
Kotlin 2.4.10 / Compose 1.11 的版本链硬门槛、1747 处 `Primer.` 调用点、液态玻璃导航与
5 个主题/规范测试的冲突面、四条路线的对比；§11 是 2026-11-25 的**决策变更（权威）**：
建立**多 UI 体系**（多套皮肤并存 + 过渡切换），设置里给的是「入口行」而不是开关，
切换必须走「动效 + 过渡 + 过渡壁纸动画」，不生切/不硬切。

`docs/README.md` 索引补一行（含「实施时会影响哪些文件」的指向）。

> 这份文档是**后续开工路线之一，仍在规划中**：本次只入库，未改代码、未加设置入口、
> 未动依赖与构建。实施时另开任务，按 §11.4 的技术底线与 §11.7 的钉子验收。

### 1.4.22

**git 内部失败按「原因」归 7 个场景码 + 补三个信息洞（§15 实施）。**

1.4.20 的 19 个码只覆盖前置条件；写路径里约 93 处 `map_err` 仍是 libgit2 英文套一句中文前缀。
这一版按 `i18n-migration.md` §15 落地 —— **不归通用码**：码只编「原因」（决定用户能做什么），
场景由调用方文案给、对象只进日志。新增 7 个有出路的码：

| 码 | 触发 | 用户看到的 |
|---|---|---|
| `SIGNATURE_MISSING` | `config value 'user.name' was not found` | 还没填提交人姓名或邮箱：去设置 → 代码与提交 → 提交身份填一下 |
| `UNMERGED_INDEX` | `cannot create a tree from a not fully merged index` | 还有没解决的冲突文件：先解决它们再提交 |
| `REMOTE_MISSING` | `remote 'origin' does not exist` | 这个本地仓库还没配远端地址：在设置里补上再试 |
| `EMPTY_REPO` | `reference 'refs/heads/…' not found`（unborn） | 本地仓库还没有任何提交：先提交一次 |
| `REPO_WRITE_FAILED` | `failed to write …` / `Permission denied` / `No space left` | 本地仓库写不进去：磁盘可能满了或没有写入权限，腾出空间后重试 |
| `REPO_CORRUPT` | `object not found - no match for id (…)` / `corrupt` | 本地仓库的数据缺失或损坏：重新拉取一份（浅克隆先加深历史） |
| `CANCELLED` | 用户取消（clone / 加深） | 已取消 |

归类规则（`classify_git_message`，顺序即优先级）：认证 → 锁 → 远端缺失 → 未合并索引 →
签名缺失 → 数据损坏 → 写入失败 → 不是仓库 → 检出被挡；认不出就用调用点的默认码，再认不出保留原文。
**一个失败只出一个码** —— 不再拼 `A+B`，需要两个信息时用「码文案 + 调用方场景前缀」组合。

② **三个信息洞**（不做的话新码全看不到）：
- `gitCommit` / `gitRevert` 以前只回 sha / null，原因直接丢掉（界面只有「引擎没有返回结果」）——
  改成 `GitWriteResult(sha, error)`，四个调用点（仓库列表提交 / 工作台提交 / 文件页提交 / revert）
  都上屏 + 落日志；
- `switchAndPull` / `trackRemote` / 决策页的 amend / reset / revert 失败只弹几秒的 Feedback、
  **不落日志** —— 补 `Logger.net`；
- revert 失败现在带原因（新增 `error_revert_failed_reason`，仍保留旧的「常见原因」兜底）。

③ 顺手清掉 1.4.21 留下的一条 Pages 提示：`upload-pages-artifact` v4 → **v5**
（内部由 `upload-artifact@v4.6.2` 换成 v7，node24）。

钉子：Rust 2 例（7 类原因归类 + 优先级；HEAD 缺失默认 `EMPTY_REPO`）、Kotlin 1 例（7 个码 → 资源）、
`I18nUiTextTest` 新增 8 键。

### 1.4.21

**CI：Actions 全部切到 Node 24 运行时（只换运行时，不换工具版本）+ git 内部失败的码设计定稿。**

① GitHub 的托管 runner 预装 Node 24，`runs.using: node20` 的 action 会被**强制**跑在 24 上，
每次运行每个作业发一条黄色提示。清理它只能升大版本 —— 这版把命中提示的七个 action 升到
「切 Node 24 的那一档」，并**刻意停在那档**，不追最新：

| action | 原 | 现 | 为什么停在这里 |
|---|---|---|---|
| `actions/checkout` | v4（node20） | **v5** | v6 改了凭据持久化（单独文件）、v7 迁 ESM + 拦 fork PR |
| `actions/cache` | v4 | **v5** | v6 迁 ESM + 依赖升级 |
| `gradle/actions/setup-gradle` | v4 | **v5** | **v6 把缓存抽成闭源组件（要接受商用条款）、移除配置缓存支持** |
| `android-actions/setup-android` | v3 | **v4** | 只换运行时；cmdline-tools 默认会从 12266719 变成 15859902，**显式钉回旧版本** |
| `softprops/action-gh-release` | v2 | **v3** | 只换运行时 |
| `actions/deploy-pages` | v4 | **v5** | 只换运行时 |
| `actions/configure-pages` | v5 | **v6** | 依赖升级 |
| `actions/upload-pages-artifact` | v3 | **v4** | 内部 upload-artifact 换代（见下） |

两个残留，都是有意留下的：
- `upload-pages-artifact@v4` 内部仍钉着 `actions/upload-artifact@v4.6.2`（node20），**Pages 作业还会有一条提示** ——
  那是 composite 内部的依赖，除非自己按 Pages 的 artifact 规范手搓打包，否则清不掉；
- Node 24 运行时要求 runner ≥ 2.327.1，GitHub 托管 runner 已满足；自托管才需要关心。

② `i18n-migration.md` 新增 **§15**：git 内部失败的语义 / 场景 / 组合定稿（**方案，未实施**）——
明确「不归通用码」：码只编**原因**，场景由调用方文案给、对象只进日志；新增 7 个有出路的场景码
（`SIGNATURE_MISSING` / `UNMERGED_INDEX` / `REMOTE_MISSING` / `EMPTY_REPO` / `REPO_WRITE_FAILED` /
`REPO_CORRUPT` / `CANCELLED`），并给出多原因命中的优先级表、回退链（具体原因 → 对象族兜底 → 原文）、
以及三条前置修复（`gitCommit`/`gitRevert` 丢错误、两条路径不落日志、clone 锁文件保持原文）。

验证：临时分支跑 CI（新 action 在 ci.yml 上真跑）→ 合入后跑 Beta（build-beta.yml 的 action 也换过）→
手动触发一次 Pages（pages.yml 的三条 action 也换过）。

### 1.4.20

**git 层换码第一批（19 个稳定码）+ 修「分叉决策页从来没被触发」的老 bug。**

`i18n-migration.md` §14.4 第 2 条。git 是最大一块（243 条中文），这一版先给**用户能据此行动**的
情况配码；内部失败（读索引 / 写树 / 签名 / revwalk）暂时保持旧文案 —— 它们对用户没有可行动信息。

① **认法**：`classify_git_error` 把 libgit2 的英文归到四类（认证 / 锁文件 / 不是 git 仓库 /
检出被挡），其余由每个操作在出错那一行贴默认码（`git_error(e, "BRANCH_NOT_FOUND", "找不到分支 …")`）；
认不出的原样透出（`CoreError::Other`），不猜。`message` 一律保留旧中文（日志锚点不动），
界面侧由 `EngineError` 按码换成当前语言。

② **19 个码**：`NFF` / `AUTH_FAILED` / `LOCKED` / `NOT_GIT_REPO` / `REPO_OPEN_FAILED` /
`CLONE_TARGET_NOT_EMPTY` / `DIRTY_WORKTREE` / `CHECKOUT_BLOCKED` / `BRANCH_EXISTS` / `BRANCH_NOT_FOUND` /
`CURRENT_BRANCH` / `MERGE_IN_PROGRESS` / `NO_MERGE_IN_PROGRESS` / `CONFLICTS_REMAIN` / `NO_PARENT_COMMIT` /
`REMOTE_REF_MISSING` / `SHALLOW_CLONE` / `NO_COMMON_ANCESTOR` / `NOT_IN_CONFLICT`。

③ **修掉一个一直没生效的判定**：旧实现判 `startsWith("ERROR:nff")`，而引擎吐的是
`ERROR:未知错误: nff: …`（`CoreError::Other` 的 Display 带「未知错误: 」前缀）—— 前缀永远对不上，
分叉被当成普通失败，**「推送被拒 → 分叉决策页」这条链路从来没走通过**（测试用手写串，所以一直绿）。
现在判定改看码 `ERROR:NFF`，三处 `gitPullDetailed` / `gitPushDetailed` / `gitPushSetUpstream`
收口到纯函数 `gitTriState`（兼容旧 `.so` 的小写写法）。

钉子：Rust 4 例（nff 码 + 文案、认证归类、认不出不塞码、JNI 形状 `ERROR:NFF:`）；
Kotlin 2 例（`gitTriState` 的生产形状、`EngineError` 对 git 码的映射）；`I18nUiTextTest` 新增 19 键。
文档：`local-git-engine-design.md` §4 改成「码触发」，并新增 §4.0 记录上面那个老 bug。

### 1.4.19

**Rust `api` 层换码：真的开始发 `HTTP_<status>` / `NETWORK`（Kotlin 侧零改动）。**

§14.4 第 1 条。1.4.17 已经把 Kotlin 的解析/渲染边界做完（新码与旧文案双读），这一版让引擎真的发码：

- `CoreError` 增加 `Coded { code, message }`：`code` 进 JNI（`ERROR:<CODE>:<message>`），
  `message` 保持**旧文案**（`未知错误: HTTP 404: {body}`）—— 日志锚点、既有测试断言与
  `tools/perf` 的匹配都不动；
- `api/client.rs` 的 12 处、`api/web.rs` 的 2 处 `CoreError::Other(format!("HTTP {status}: …"))`
  改为 `CoreError::http(status, …)` → 码 `HTTP_<status>`；
- `reqwest` 传输失败（没发出去 / 没回来）的 `Http` 变体在边界映射为 `NETWORK` —— Kotlin 只有
  一条「检查网络、代理或证书」的文案，不需要区分底层十几种原因；
- JNI 边界把 `message` 里的换行压成空格（错误串要进一行日志）；还没换码的错误仍按
  `ERROR:<message>` 原样透出（迁移期双读，`CoreError::code()` 返回 `None`）。

Kotlin 侧一行没改：`EngineError` 已经同时认新码与旧文案。`engineErrorStatus` 的六个调用点
（搜索 / 仓库访问 / 人员列表 / 账号健康 / 复刻 / 分支同步）从此走码路径，兜底的正则只在
「还没换码的 git / auth 文案」上生效。

钉子：`core/src/lib.rs` 新增 2 例 —— `HTTP_404` 码 + 文案逐字不变、未换码的错误不许被硬塞码。

### 1.4.18

**清理 `cargo clippy` 的 15 条报错（不改变任何行为）。**

CI 的 `rust` 作业里，`cargo clippy --all-targets -- -D warnings` 一直以退出码 101 收尾。步骤标了
`continue-on-error`，作业仍是绿的，但每次运行都会在检查页留一条 **failure 注解**
（`Process completed with exit code 101`）—— 看起来像 Rust 侧有真问题，实际全是风格 lint。
这次把 15 条清干净：

| 报错 | 位置 | 改法 |
|---|---|---|
| `too_many_arguments`（8/7、10/7）×5 | `api/github.rs` | 加 `#[allow]` + 一行理由：参数与 REST 端点 / JNI 签名一一对应，拆结构体只多一层构造 |
| `default_constructed_unit_structs` | `auth/mod.rs` | `TwoFactorVerifier::default()` → `TwoFactorVerifier` |
| `collapsible_if` | `git/mod.rs`（锁文件清理） | 三层条件并成一条 `else if`（短路顺序不变） |
| `needless_borrow` | `git/mod.rs`（证书链） | `try_cmp(&issuer_name)` → `try_cmp(issuer_name)` |
| `redundant_closure` + `needless_question_mark` | `git/mod.rs`（敏感扫描返回） | `map_err(|e| CoreError::Json(e))?` → `?` |
| `format!` 冗余引用 ×2 | `git/mod.rs`（掩码） | 去掉 `&` |
| `unnecessary_cast` | `git/mod.rs`（日期换算） | `as i64` → 直传（`z` 本就是 `i64`） |
| `manual_strip` ×2 | `html/matcher.rs` | `starts_with("//")` + `&url[2..]` → `strip_prefix("//")` |
| `items_after_test_module` | `api/github.rs` | `url_encode` 移到 `mod tests` 之前 |

行为不变的依据：全部是等价改写或关掉风格 lint；`cargo test` 与之前一致；**工作流一个字节没改**
（clippy 仍不阻塞、`-D warnings` 仍是同一把尺子）。清理后这条步骤不再产生 failure 注解。

### 1.4.17

**引擎错误本地化第一步：稳定码边界 + 一处解析 + 全部提示点接线。**

引擎的失败一直是以**拼好的文案**回到 Kotlin 的：`api` 层给出 `HTTP 404: {"message":"Not Found"}`、
`auth` 层给出「认证失败: GitHub 错误 (400): …」、JNI 调用抛异常时给「引擎不可用」。界面层只能原样透出，
所以英文界面里会看到「未知错误: HTTP 404」这类半中半英的话。更麻烦的是「从文本反推分类」已经散在多处：
`friendlySearchError`、`repoAccessHint`、`peopleListErrorText`、`AccountStore.HTTP_CODE`、
`RepoActions`、`BranchSyncScreen` 各写一份正则 —— 引擎一换写法就**静默判错**（例如账号健康检查会把
401 当成「无法连接」，于是用户被引向错误的出路）。

按 `docs/specs/i18n-migration.md` §14 的迁移顺序做完前两步（Rust 侧换码是第三、四步，另排一版）：

① 新增 `core/EngineError.kt`：`ERROR:<CODE>[:<detail>]` → `EngineError.Coded` / `Raw`；
`parseEngineError`（纯函数）/ `engineErrorText`（渲染）/ `engineErrorStatus`（只回答状态码）。
码表先覆盖传输层：`HTTP_<status>`、`NETWORK`、`ENGINE_UNAVAILABLE`；未知码原样透出，不猜。
**迁移期双读**：新码、`未知错误: HTTP 404 …`、`引擎不可用` 三种写法落到同一结论 —— 所以
Rust 还没换码时界面就已经是本地化后的文案，换码后调用方不用再改。

② `RustBridge` 的哨兵从 `"引擎不可用"` 改成 `ERROR:ENGINE_UNAVAILABLE`（28 处内联字面量收口到常量），
所有上屏的失败原因走 `engineErrorText`：三个 toast 出口（仓库页 / issue 页 / 消息页）、
列表失败态 `ListError`、`Feedback` 与 `TaskStore.fail` 的原因、PR 一条龙 / 同步回退 / 分支同步 /
合并冲突 / 发布 / 工作流触发等约 40 处。`detail`（GitHub 原话、libgit2 英文）只进日志，不上屏 ——
上屏等于把刚翻掉的英文又贴回去。

③ 状态码解析只留一处：`friendlySearchError`、`repoAccessHint`、`peopleListErrorText`、
`AccountStore.statusFromResponse`、`RepoActions`、`BranchSyncScreen` 改调 `engineErrorStatus`。
顺带把仓库打不开的解释与 scope 判读（4 条）改成 `LocalizedText`：那段话会**上屏**，
原来在英文界面下整段是中文，且正文里的 `**强调**` 在普通 `Text` 里会把星号画出来。

钉子：`EngineErrorTest`（10 例：新码 / 旧文案双读 / 5xx 与兜底带状态码 / 未知码透出 / 无错误 /
状态码提取）；`I18nUiTextTest` 新增 14 个键（`engine_error_*` 10 个 + 仓库访问解释 4 个）的中英对照；
`RepoAccessHintTest` 改断言资源 ID 并补一条「换码之后落到同一条」。

### 1.4.16

**修「高亮停在第一行」+ 补进场动画。**

真机截图暴露的 bug：选中第三档（`本地管理 · git本地`，圆点与徽标都是第三档），绿色高亮却
停在第一档。根因不在动画，在**测量锚点**：

- `ModeOptionRow` 内部结构是 `Column { Row(modifier) }`，`onGloballyPositioned` 之前挂在
  `Row` 上 —— `positionInParent()` 量到的是**内层 Column** 的相对坐标，三行全是 `y = 0`，
  高亮自然永远落在 0 位置；
- 修法：把 `modifier` 挂到最外层 `Column`，量到的才是相对页面 Column 的累计纵坐标。
  （`ModeOptionRow` 的注释里写明了这一点，避免以后又把 modifier 挪回去。）

同时按反馈补**进场动画**：首次布局时高亮位置直接对准目标行，高度 `0 → 行高`、透明度 `0 → 1`
（弹簧 + 180ms 淡入）；之后每次换档仍是同一块高亮从旧行滑到新行。

### 1.4.15

**快速连切仍闪 → 选中底色改成「一条高亮在行间滑动」。**

1.4.14 去掉了按压叠色，但**每行各自淡入淡出**这件事本身还在：快速连切时旧行的绿还没褪完、
新行的绿已经开始进，两行同时半绿就闪。这次不再调参数，直接换机制：

- 外层只画**一块**高亮，位置与高度取自每行**实际测量的坐标**（不假设三行等高，
  字体缩放 / 说明换行都安全）；
- 换档时这块高亮用弹簧从旧行滑到新行；行本身不再画选中底色、也不再画按压色；
- 任何时刻屏幕上只有一块绿，连切时它从当前位置接续滑向下一个目标（`Animatable` +
  `LaunchedEffect` 取消旧动画），不会出现「两块绿交叠」；
- 首次布局直接落位（不滑），之后每次换档才滑。

`ModeOptionRow` 为此新增三个可选参数：`drawSelectionBackground`（默认 true）、
`pressFeedback`（默认 true）、`modifier` —— 翻译 / 语言页的默认行为完全不变。

### 1.4.14

**按压时剩下的两处灰：选中行不再叠按压色，徽标去掉灰色涟漪。**

1.4.13 把灰带归因到 Material 涟漪之后，真机上还剩两处：

① **按压「已选中」的那一行会变灰绿**：那一行的绿底上又叠了一层 `SuccessSurfaceSoft`
（比选中色偏灰），而「点已选中的行」本来就是 no-op，叠色没有意义。
现在 `pressTint` 只在 `pressed && !selected` 时生效；未选中行的按压色也从偏灰的
`SuccessSurfaceSoft` 换成**与选中底色完全相同**的 `SuccessSurface` —— 读起来是
「这一行正要被选中」，而不是「蒙了一层灰」。

② **徽标仍有灰色涟漪**：`CurrentModeBadge` 的 `clickable` 用的是默认 indication。
现在改成 `indication = null` + 按压 0.96 的弹簧缩放（`DampingRatioMediumBouncy`），
点击反馈只剩动画。

`SubPageHeader` 的返回箭头仍走 `iconTap`（圆形涟漪）：那是全 App 统一的图标点击反馈，
不属于「选中底色 + 涟漪叠色」这一类问题，保持原样。

### 1.4.13

**修模式切换的「阴影闪烁」：灰色 Material 涟漪换成与选中色同源的按压颜色动画。**

真机现象（1.4.12）：从一档切到另一档时，被点的那一行会闪一层灰带，看起来像阴影。
根因不是阴影 —— `ModeOptionRow` 的 `clickable` 用的是**默认 Material 涟漪**，那层灰色覆盖
与 `selectionColor` 的底色过渡发生在同一段时间里（旧行的绿在淡出、新行的绿在淡入），
灰 + 绿叠在一起就读成「闪一下」。

修法：禁用默认 indication，改用 `collectIsPressedAsState` + `animateColorAsState`：
按下时 `SuccessSurfaceSoft` 以 90ms 进入、抬起后 220ms 退出，与选中底色同一配色、
同一条时间轴。按压反馈因此是**动画**而不是覆盖层，灰带消失。

注意这是共享组件（翻译 / 语言页也用 `ModeOptionRow`），所以这三处一起受益；
`CommitModeScreen` 的弹性圆点不受影响。

### 1.4.12

**提交模式页第二版：三档改短名、徽标按档配色、切换改弹性。**

真机看过 1.4.11 之后的三条决策：

① **短名**：三档从「单个文件更改，单个提交 / 多个文件更改，合并一次提交 / 文件拉取到本地仓库…」
压成 **单次提交 / 缓存提交 / 本地管理 · git本地**。`labelRes` 与 `titleRes` 同步成短名
（列表、设置行、选择弹窗、抽屉统一），`descRes` 缩成一行（编辑即提交 / 暂存区统一提交 /
git 命令行习惯），抽屉正文各压成一句。英文侧：`Single commit` / `Staged commit` / `Local · git`。

② **徽标按档配色**：同一个胶囊形状，换档时三种颜色一起弹过去 ——
单次=蓝（`InfoSurface` / `Blue600` / `Blue500`）、缓存=紫（`PurpleSurface` / `Purple500`）、
本地=绿（`SuccessSurface` / `SuccessTextStrong` / `Green500`）、未设置=灰（`Gray150` / `TextSecondary` / `Gray500`）。
颜色不是装饰：扫一眼就知道当前是哪一档，不必读字。

③ **弹性切换**：单选圆点在**本页**改用 `spring(DampingRatioMediumBouncy, StiffnessMediumLow)`，
选中放大到 1.22x；徽标的标签切换用 slide 的默认弹簧规格，与圆点 / 底色同一节奏。
`ModeOptionRow` 为此新增 `bouncySelection` 开关（默认 false）—— 翻译 / 语言页仍是原来的 160ms tween，
不把「弹」扩散到所有设置页。

### 1.4.11

**提交模式页：当前模式改成头部状态徽标 + 内容抽屉；新增切换与抽屉动画。**

① **结论前移**：页尾那行「当前：本地仓库（Git）」是**滚到底才看得到**的结论。现在改成
`SubPageHeader.trailing` 里的胶囊徽标 —— 绿点 + 当前模式短名 + 下拉箭头，未配置时显示
「未设置」（比空白或默认值更诚实）。徽标同时是抽屉入口，无障碍标签写明「点按查看说明」。

② **说明搬进抽屉并扩写**：原页首那段说明不再常驻（它会把三个选项挤到屏幕外），
但删掉会让「切了会怎样」无处可查。所以做成底部内容抽屉：原文保留为导语，
每个模式再补一段展开说明（**改动去了哪 / 什么时候该用它**），当前模式标「当前使用」，
末尾一句「切换后立即生效；已存在的本地仓库不会被删除或迁移」。抽屉内容可滚动。

③ **动效**：
- 徽标标签切换走 `AnimatedContent`（淡入 + 纵向滑动，180ms 进 / 120ms 出）；
- 选项行单选圆点在选中时 `animateFloatAsState` 轻弹到 1.12x（颜色渐变只说「状态变了」，
  缩放说「刚刚点的就是它」）；
- 抽屉面板滑入由 `ModalBottomSheet` 提供，内容再叠一层 `revealEnter()`（纵向展开 + 淡入），
  两段动作读起来是「面板上来 → 内容展开」而不是整块瞬间贴上。

④ `CommitMode` 增加 `drawerBodyRes`（抽屉长说明）；`settings-design.md` 第 2 行的实现列
同步为「`SubPageHeader` 徽标 + `ModeOptionRow`×3」。8 条新键进 `I18nUiTextTest`。

### 1.4.10

**全面测试矩阵：五个渠道、五个独立 `applicationId`；中英文 README 与 Pages 同步。**

2026-11-24 抓到的根因：发布页上 5 个 APK 里**有 3 个共用 `com.branchbase`**（正式版 / Beta /
Perf）。`aapt2 dump badging` 实测：正式版、debug、perfBeta 都是 `com.branchbase`，只有 dev/test
带后缀。后果：Beta 与 Perf **同 id 同钥匙互相覆盖**；Beta 与正式版**同 id 不同钥匙**，切换必须卸载。

① `app/build.gradle.kts`：`debug` → `applicationIdSuffix = ".beta"`，
`perfBeta` → `".perf"`（`dev` / `trial` 原就有 `.dev` / `.test`）。
**正式版保留 `com.branchbase`** —— 改掉它等于把稳定版用户换成「另一个应用」，升级断档；
其余四个让开即可做到「五个包名互相独立、可并排安装」。
② 标签同步：`Branchbase beta` / `Branchbase perf` / `Branchbase dev` / `Branchbase test`。
③ **有意的断档**：1.4.9 及更早的 Beta 用的是 `com.branchbase`，新 Beta 是 `com.branchbase.beta`
—— 旧 Beta 不会被覆盖，可手动卸载。README 里已写明。
④ 文档：`BUILD-NOTES.md` 新增 §二.5「渠道与 applicationId」矩阵；`README.zh.md` / `README.md`
的下载表与 `site/index.html` 同步为 5 行，并说明「五个独立包名、可并排安装」。
⑤ 流水线口径：**正式版流水线跑全矩阵 5 条腿**；Beta 流水线跑 4 条（不含 stable，正式钥匙只在
正式版 secret 里）；CI 的变体矩阵覆盖 5 个变体。

### 1.4.9

**修 1.4.8 的交接：`archive: false` 时 artifact 名取文件名，`name:` 会被忽略。**

1.4.8 push 后 CI 是绿的，但 Build Beta 的 **四条 package 腿全部失败**，报
`Unable to download artifact(s): Artifact not found for name: compiled-trial`
（四个渠道各报一次）。原因是 `actions/upload-artifact` 在 `archive: false` 下只允许单文件，
**artifact 名直接取文件名** —— 四条腿的 tar 都叫 `compiled.tgz`，按渠道名 `compiled-<channel>`
当然取不到；`name:` 在这个形态下不生效。仓库里早有一条同样的注记（APK 上传那几处
「所以不写 `name:`」），这次是在新加的交接物上又踩了一遍。

修法：tar 文件名带上渠道（`compiled-<channel>.tgz`）、上传不写 `name:`、下载按该文件名取。
行为与既有 APK / `.so` 的交接方式完全一致。

> 这个坑值得单独记一笔：**`archive: false` + 自定义 `name:` 是静默失效**，
> 上传不报错、下载才报「找不到」—— 两次发版才暴露出来。

### 1.4.8

**compile → package 的交接改成 artifact（编译元数据 + build/ 一起传），让最后一段不重编。**

1.4.7 的节点拆分在可观测性上成立，但实测墙钟 6m55s → **12m02s**：`package` 里
`:app:compileDebugKotlin` / `:app:mergeDebugResources` 仍是**重跑**（不是 `FROM-CACHE`），
`setup-gradle` 那次只存了 15MB —— 依赖缓存不是构建缓存，app 的编译产物没跟过去。
再加上 `package` 在矩阵层 `needs: compile` 要等最慢的 compile 腿，两件事叠成两倍时间。

① `compile` 节点结束时把 **`.gradle` + `app/build` + 各模块 `build/`** 打进
`compiled-<channel>.tgz` 作为 artifact（`retention-days: 2`，不参与发布）。
② `package` 节点先解包再 `assembleX`：Gradle 依据恢复出来的 executionHistory 直接判
UP-TO-DATE。**必须同时带 `.gradle`** —— 只带 `app/build` 的话「上次跑过」这条事实不在，
照样重编。
③ `publish` 的下载从 `pattern: '*'` 收窄成 `Branchbase-*` / `signature*` /
`libbranchbase_core.so` 三类，避免把每条腿几百 MB 的 `compiled-*` 又拖一遍。

### 1.4.7

**编译流水线节点化：`version → core → compile(矩阵) → package(矩阵) → publish`。**

① 把原来 `build` 腿里的 `assembleX` 黑盒拆成两段：**compile**（`compileXKotlin` +
`mergeXResources` + `mergeXJniLibFolders`，只编译不打包）与 **package**（`assembleX`：
dex / 资源链接 / 签名 / 出 APK）。失败 annotation 的标题分别是 `compile::` / `package::`，
不必再从一行 `FAILURE:` 里猜卡在哪。

② **签名材料范围最小化**：release 的 keystore 只在 `package(release)` 注入。`compile` 节点
完全不接触签名材料 —— `app/build.gradle.kts` 的 release signingConfig 本就是「提供
`KEYSTORE_BASE64` 才创建」，所以 `compileReleaseKotlin` 不带 secret 也能跑。

③ 版本参数提到 `version` / `prepare` 统一钉住（正式版原来在 `build` 腿里算）：
compile / package 的所有矩阵腿引用同一份 outputs，否则各腿各算一次时间戳，
APK 名会差一分钟、发布页按名字取附件就取不到。

④ **矩阵补齐**：`ci.yml` 把 i18n 门禁独立成一个 job（失败时后面几条腿直接不启动，
也不再每个变体重复解析 XML），`android-variants` 增加 `release` 变体 —— 此前 release
只有发正式版时才第一次被编译。

⑤ 代价与边界写进 `BUILD-NOTES.md` §七：跨 job 交接靠 Gradle 构建缓存，多个矩阵腿写同一键
是「先写者赢」，别的腿**可能重编**（性能问题，不是正确性问题）；`mergeXJniLibFolders` 依赖
`.so`，所以 compile 腿也要先下 core 产物。

### 1.4.6

**中文界面里的英文硬编码（第一批）：关注设置抽屉与复刻对话框；Rust 结构化错误方案定稿。**

① `RepoRelationSheets` 的 6 处写死英文 —— `Notification settings` / `Create a new fork` /
`Owner` / `Repository name` / `Copy the DEFAULT branch only` / `Create fork` —— 改成资源。
这是「界面跟语言走」的**镜像面**：前面几批修的是「英文界面里漏出中文」，这一批是
**中文界面里漏出英文**，成因相同（字面量写死在 `@Composable` 里、没有资源 ID）。
`Owner` 等在英文里原样，所以 `values-en` 与旧行为一致，中文侧才真正可见变化。

② 文档：`i18n-migration.md` 新增 **§十四「Rust 结构化错误：现状与迁移方案」**。
把最后一大块（`:core` Rust 243 条 + `RustBridge` 30 处 `"引擎不可用"`）写成可执行的方案：
Rust 返回 `ERROR:<CODE>[:<detail>]`（CODE 为稳定 ASCII、detail 保留原文），Kotlin 侧
`EngineError` + `parseEngineError` 在**提示边界**统一解析，未知码原样透出；
并说明为什么不能直接翻译 Rust 文案（同一串同时进日志与界面、混着 GitHub 原话、
`tools/perf` 按中文锚点匹配）。这一节是**方案**，尚未实施 —— 落地前扫描器仍会报这些条目。

③ **钉子**：6 条新键加入 `I18nUiTextTest`。

### 1.4.5

**日志导出的失败提示资源化；报告正文按约定保留中文（并写进规范）。**

① `LogExporter.Result.Failed.message` 的 9 条（空日志 / MediaStore 拒写 / 打不开写入流 /
缺存储权限 / 建目录失败 / SecurityException / IOException / 其它）改成 `context.getString(...)`。
这条路线的理由与 1.4.2 的 `RepoActions` 一致：**执行层本来就拿得到 Context**，
不必为了「纯函数」绕一圈枚举再解析；`needsStoragePermission` 仍然独立承担「该不该引导去授权」的判定。

② `buildLogReport` 产出的 `report.md` 正文（约 32 条）**刻意不译**。它不是界面文案，而是
排障产物：正文里引用的类别名（UI / 网络 / 远端 / 本地）与锚点词（慢帧 / 启动 / 设备）本身就是
固定中文（§7），翻译会让同一份包在不同语言下对不上锚点词典，`- 常用检索：\`[网络]\`\`慢帧\``
这类 grep 示例也会跟着失效。该判断已写进 `i18n-migration.md` §7 的表里，
并在 `buildLogReport` 上方留下注释 —— 否则下一轮扫描还会把这 32 条当欠账。

③ **钉子**：9 条新键加入 `I18nUiTextTest` 的「中英都有且不同」清单。

### 1.4.4

**搜索失败提示与结果计数、沉浸式翻译「测试连接」结论资源化；顺带修掉两个 i18n 老坑。**

① **搜索**（`SearchQuery.kt`，§5.4 C′）：`friendlySearchError` 的六条提示
（限流 / 1000 条上限 / 语法 / 登录失效 / 无响应 / 原文透出）改 `LocalizedText`；
`resultCountText` 的**单位**从 `String` 改成 `@StringRes` 并作为嵌套参数传进句子，
`loadMoreText` 同改。原来单位是调用方 `stringResource(...)` 后拼进
`"$total 个$unit"` —— 中文能拼、英文语序拼不出来（`"12 code results"` 需要
`%1$s %2$s`，而 `"Showing the first 30 of 1200 code results"` 是另一条）。

② **沉浸式翻译 → 测试连接**（`TranslateSettingsScreen.kt`）：`describeTestResult` 改返回
`TestOutcome(text: LocalizedText, ok: Boolean)`，`statusSuffix` 改 `LocalizedText?`。
顺手修了两个 §9 里点过名的坑：
- **用文案猜语气**：`TestResultText` 原来用 `result.startsWith(stringResource(translate_test_ok))`
  判颜色 —— 界面切英文后那句永远不成立，**失败会被渲染成绿色**。现在 `ok` 由产生方给出（§5.3）。
- **`remember { mutableStateOf(字符串) }`**：`testResult` 原来存解析好的中文，切语言后停在旧语言；
  现在存 `TestOutcome`（资源 ID + 参数），渲染时才解析。
- 缓存行的熔断说明（Key 无效 / 额度用尽 / 连续失败）也从 `+` 拼接改成整句资源
  `translate_cache_with_status`（标 `translatable="false"`，只放默认语言）。

③ **清收**：`translate_test_ok` 失去引用，连同 `tools/i18n/strings.tsv` 里对应的一行一并删除
（否则 `resync_resources` 会把它重新写回来）。

### 1.4.3

**纯函数里剩下的界面文案（第三批）：关于页构建校验、本地仓库摘要、分支对比 / 同步状态标签。**

① **关于页构建校验**（`SigningVerify.kt`，§5.4 路径 C′）：`verifyCopy` 原来返回
`VerifyCopy(chip: String, detail: String)` —— 五态的中文写死在纯函数里。现在
`VerifyCopy` 的值是 `LocalizedText`，`fingerprintShort` 也改 `LocalizedText`
（截断后的指纹走 `raw`、读不到时才用 `verify_fingerprint_unreadable` 资源）。
一致 / 不一致两条把**两个指纹作为嵌套参数**传进 `%1$s` / `%2$s`，语序交给资源；
`SubPageScreens` 的两处渲染点 `.resolve()`。

② **本地仓库面板摘要**（`LocalRepoGitState.summary`）：`"$branch · 待推送 $ahead"` 这类
拼接改成 6 条资源 + 位置参数（分支名、计数）。注意计数器用的是 `%s` 而不是 `%d`：
计数已经是 `Int`，`getString` 的 `Any` 参数走 `String.format`，`%s` 对数字同样成立，
而这条串在中文里与分支名共用一句话，保持 `%1$s` 形态最省事。

③ **分支对比 / 本地分支同步的状态标签**：`CompareFile.statusLabel` 改 `LocalizedText`
（GitHub 的 `status` 是判别值，**未知取值原样透出**，不吞成「变更」）；
`SyncState.label: String` 改成 `@get:StringRes SyncState.labelRes: Int` —— 这两个映射都是
纯函数，返回值只该是「资源 ID」或「待解析文案」，解析留在渲染层。

④ **钉子**：`SigningVerifyTest` / `BranchCompareModelsTest` / `LocalBranchSyncModelsTest`
从断言中文改成断言**资源 ID + 参数**；`I18nUiTextTest` 的新键清单加入本批 27 条。
其中 `LocalBranchSyncModelsTest` 顺带把「状态标签中文」改成「五态资源互不相同」——
真正会坏的从来不是措辞，是两态共用一句话。

### 1.4.2

**其余页面硬编码中文（第二批）：搜索页、PR 一条龙 / 仓库设置页判据、同步回退决策页、仓库列表失败文案。**

① **搜索页**：排序四档、高级筛选十一项、仓库结果的「语言 · 星数」全部资源化。
关键改动是**显示名与稳定 key 分离** —— `sortOptions` / `advancedFilters` 的第一个元素
从中文显示名改成 ASCII key（`owner` / `stars` / `created`…），显示名走
`sortLabelRes` / `advancedFilterLabelRes`。原因不只是洁癖：`advancedValues` 与
`expandedFilter` 都按这个 key 存，key 若是显示名，切语言后**已填好的筛选值会失配**，
查询串也会跟着显示文案变。`SearchItem.meta` 同时改 `LocalizedText?`：
仓库结果走 `search_repo_meta`，issue 的 `state` 是 GitHub 判别值、没有对应资源，
用 `LocalizedText(raw = …)` 原样透出。`SearchViewModel.sortState` 删除 ——
`sortKeyState` 已是唯一真源，标签由它推出（原来的 `sort` 只用来显示）。

② **PR 一条龙 / 仓库设置页**（`CollabScreens.kt`）：`branchNameError` /
`commitBlockReason` / `mergeStateLabel` / `repoStatsSummary` 从返回中文 `String`
改成返回 `LocalizedText`。统计四个维度（星标 / 复刻 / 提交 / 贡献者）与「N 个独有提交」
走 `<plurals>` —— 中文只有 `other`，英文要分 `1 star` / `2 stars`。
`mergeStateLabel` 拆出 `mergeStateLogLabel`（界面跟语言走、日志固定中文，§5.1 的两个字段），
`NO_CHANGES_HINT` 常量删除。

③ **同步 / 回退决策页**（`SyncDecisionScreens.kt`）：四个「选项被拦下」的预检函数与
`failureMessage` / `revertFormTitle` 全部返回 `LocalizedText`。`failureMessage` 原来在代码里
拼 `"$action失败"` —— 中文拼得出、英文语序拼不出，改成两条整句资源。
决策页的两处日志同时改成**只记布尔**（「被拦下 / 可用」）：日志按约定固定中文，
不能把会随界面语言变的文案解析进去；因此 `state_discard_blocked` 等 **7 条日志专用资源**
失去引用，一并删除（不留死资源）。

④ **星标者 / 关注者 / 复刻列表与写入失败**（`RepositoryListScreens.kt`、`RepoActions.kt`）：
`peopleListErrorText` 改 `LocalizedText`，列表主体（星标者 / 复刻列表 / 关注者）作为
**嵌套参数**传入 —— 「GitHub 已把 X 列表…」在英文里语序不同；403 / 404 / 429 / 其它各一条资源。
`loadFailure` 的兜底「加载失败」改资源。`RepoActions` 的星标 / 关注 / 复刻写入失败提示
**在产生方直接解析**（它本来就拿着 `Context`，不必绕一圈枚举）；`createFork` 因此加 `context` 参数。

⑤ **钉子**：`I18nUiTextTest` 的新键清单加入本批 41 条；并新增
`这一批新复数在中英两边都存在且有英文单数形`（中文只有 `other`，英文漏 `one` 在中文界面下看不出来）。
`CollabDecisionRulesTest` / `SyncDecisionPrecheckTest` / `RepoViewerRelationTest`
从断言中文字面量改成断言**资源 ID + 参数**（i18n-migration §9 的教训：不钉会被搬走的字面量）。

**刻意没做的**：`ProfileScreen` / `SubPageScreens` / `RepositoryScreen` 以及
`CollabScreens` 的 `mergeStateLogLabel` 里剩下的中文全是 `logLabel` / 日志正文（§7 保留），
所以这几个文件**没有**加入 `I18nUiTextTest.localizedFiles` 白名单 —— 那个清单是
「文件里彻底不出现中文」的承诺，靠给日志开例外去凑成员会让钉子失真；
这批的回归保护由上面三份单测（资源 ID + 参数）承担。
`RepoActions` 的 `loadUpstream` 日志块同理。

### 1.4.1

**本地进度记录：把 2026-11-24 这一轮的工作、决策、踩坑与下一步写成一份过程文档。**

- 新增 `review/progress-2026-11-24.md`（按 2026-11-24 的新政策，过程材料放 `/review/` 并入库；
  结论仍以 `docs/specs/` 为准）。内容：版本流水（含三次失败版本的失败原因）、按主题的已完成项、
  环境/工程坑、已知缺口与下一批、真源指路与常用命令。
- 顺带确认了下一批 i18n 的**准确口径**：代码里含中文的字符串字面量 717 条 / 77 个文件，
  其中大量是日志正文（规范固定中文，不改）与内部报错；真正要收的界面文案集中在
  决策页（73 条）、仓库页（63 条）、个人页（46 条）、搜索页（15 条）。

### 1.4.0

**编译链路提速（.so 缓存 + 矩阵 + 超时）、Pages 落地页、正式版带四渠道、深色冷启动修复、日志退出场景判定。**

① **编译提速**：
- Beta 的 `core` job 加了 `.so` **缓存**（key 只含 `core/**` 的哈希）：纯 UI 提交的发版不再跑一轮
  Rust 交叉编译，直接复用上次产物；
- 三个工作流的每个 job 都加了 `timeout-minutes`（version 10 / core 30 / build 40 / publish 20 /
  CI 30）—— 1.3.0 那次编译挂到 20 分钟以上、只能干等，以后会被超时明确掐断；
- 渠道矩阵（1.3.2 起）每条腿一个 Gradle 进程、只编一个变体；`ci.yml` 也拆成主变体 + 其余变体矩阵；
  实测四渠道 Beta 从 ~12 分钟降到 **~6 分钟**。
- 参考了 `DSHA-Sunset-mod` 的「node 图 + 复用工作流」：Branchbase 先用内联 job 图实现
  `version → core → build(矩阵) → publish`；要不要再抽 `workflow_call` 节点（签名/发布也成节点）
  留待单独评估 —— 那会把发布链路拆成更多文件，收益与风险需要实测。

② **GitHub Pages 落地页**：新增 `site/index.html`（English-first、深浅色自适应、渠道表 +
下载/文档/反馈链接）与**独立**工作流 `pages.yml`（只托管静态页，不编译、不签名、不发 APK）。
已通过 API 启用 Pages（`build_type=workflow`）：<https://sunsetrne.github.io/Branchbase-Android/>。

③ **正式版带四渠道**：`build-release.yml` 增加 `channels` 矩阵（debug / dev / trial / perfBeta），
与 release 一起发布：**5 个 APK + `signature.txt`（正式钥）+ `signature-beta.txt`（beta 钥）+ 源码包**，
附件数校验从 3 改为 8。四条渠道腿沿用 beta 签名，与正式包同一页面下载、并排安装。

④ **深色冷启动白闪**：新增 `values-night/themes.xml`（系统深色时启动窗口用深色父主题），
并在 `MainActivity` 的 `ThemeRuntime.init` 之后、`setContent` **之前**按已存档位重设窗口底色。
边界：应用内「浅色偏好 + 系统深色」这一档，系统绘制的启动窗口仍是深色，首帧后由 `Theme.kt` 的
`SideEffect` 校正 —— 这是不用 `core-splashscreen` 时的固有窗口，换来的是零依赖。

⑤ **日志退出场景判定**（真机现场 `原因码 13 + 后台缓存 400 + o-kill(4010)` 被记成 `ERROR 异常退出`）：
新增纯函数 `classifyExit(reason, importance, description)` 与 `ExitScenario`（13 个场景），
级别 / 标签 / 措辞全部跟场景走：
- 闪退 / native 崩溃 / ANR → `ERROR · 异常退出`（唯一算「事故」的三类）；
- 低内存回收 / 被信号杀 / OEM 结束后台 / 占用过高 → `WARN · 进程结束`；
- 冻结回收 / 用户划掉 / 装包更新 / 自己退出 → `INFO · 进程结束`；
- 13 号在**前台态**仍按「系统结束（原因不明）」处理（更可疑）；后台缓存或描述含 kill → `OEM_KILL`。
非崩溃退出不再套用「被 LMK 杀 / 被信号杀这类退出只有原因」那句，改为「非崩溃退出，系统本来就不提供
调用栈：…」。`ExitReportTest` 增 4 例（o-kill 场景、前台 13 号、闪退/ANR、低内存/装包更新）。

⑥ **悬空引用（扫了一半，已修的先修）**：删掉 `build-core.yml` 后，`BUILD-NOTES.md` 的表格与
setup action 注释仍指向它 → 已改为 `ci.yml`。全量扫描发现**大多数是误报**（文档里的路径是按所在目录
或代码简写解析的）；真正的悬空集中在「历史原型尚未迁入」这一类，已在 `specs/prototypes/*` 标注为
「迁入前只有说明文档」。**其余页面硬编码中文**（个人页 / 仓库页 / 决策页）不在本版，下一批继续。

⑦ **验证**：`:app:compileDebugKotlin` ✅；`ExitReportTest` ✅；i18n 100%；四个 workflow YAML 解析通过；
Pages 已启用；本版发版由新流水线实跑验证。

### 1.3.3

**修 1.3.2 的两条 CI 红灯（都是前两批改动的连带）：JNI 契约双向一致、设计稿钉子遇到未迁入原型时跳过。**

① **`JniSignatureTest` 失败**：1.2.10 清死代码时删掉了 Kotlin 的 `nativeValidateTwoFactor` 声明，
但 **Rust 侧的 JNI 导出还留着** —— 而 `JniSignatureTest` 钉的是**双向**一一对应
（Kotlin 声明 ↔ Rust 实现），「Rust 多一个」同样会红。这条钉子的价值正在于此：删一边不删另一边，
运行时未必报错，但契约已经分叉。修法：删掉 Rust 的 `Java_com_branchbase_core_RustBridge_nativeValidateTwoFactor`
导出（以及 `jni.rs` 里不再使用的 `TwoFactorVerifier` 导入）；`.so` 由 CI 从源码重建，Kotlin 侧不再声明，
两边重新对齐。
- **为什么不在测试里放宽成「允许 Rust 多导出」**：那会让「删了 Kotlin 声明、忘了删 Rust」永远静默 ——
  正是这条钉子要防的那类事故。

② **`ReleaseBranchTargetTest` 失败**：这条钉子要逐点比对 `design/release-redesign/app.js` 的图标几何，
而 `/design/` 刚被允许入库、**历史原型还没迁入**。修法：改成 JUnit `Assume` —— 文件在就正常比对，
不在就**跳过并给出原因**；原型迁入后自动生效，不需要再改。把 CI 钉死在「暂时没有素材」上是假红。

③ **验证**：`cargo check --all-targets` 通过；`JniSignatureTest` / `ReleaseBranchTargetTest` 通过
（后者 skip）；CI 全量复验。

### 1.3.2

**按渠道拆编译节点：Beta 流水线改为「版本 → core → 渠道矩阵 → 发布」，CI 也拆成「主变体 + 其余变体」。**

① **1.3.1 仍 OOM**：把堆从 2 GB 提到 3 GB 只推迟了失败 —— 四个渠道的 Compose 编译**在同一个 Gradle
进程里并行**，峰值内存不取决于堆有多大，而取决于同时在编几个变体（`e: OutOfMemoryError: GC overhead
limit exceeded` + `compileDebugKotlin / compileDevKotlin / compileTrialKotlin / compilePerfBetaKotlin` 一起 FAILED）。

② **拆法（Beta）**：
- `version` job：只算一次版本参数（`standardVersion` = 版本 + 时间戳 + 短哈希）并下发；
- `core` job：编一次 `.so`，作为 artifact 下发；
- `build` job：**矩阵** debug / dev / trial / perfBeta，每条腿独立 Gradle 进程、只编一个变体；
- `publish` job：汇总 4 个 APK + signature.txt，双语发布页，提交 `.so` 与校验到 `beta` 分支，发 Pre-release。
- **版本必须钉住**：四个 leg 各自算时间戳会差一分钟、APK 名字对不上，所以 `assemble.sh` 改为尊重
  外部传入的 `BRANCHBASE_GIT_HASH` / `BRANCHBASE_BUILD_TIME` / `BRANCHBASE_STANDARD_VERSION`。
- 收益：峰值内存回到单变体水平（三条腿并行跑，墙钟时间反而更短或持平）。

③ **拆法（CI）**：`android` job 只编 `debug` + 跑 `:app` / `:translate` 单测；新增 `android-variants`
矩阵（dev / trial / perfBeta 各一个 job，只编译）。`rust` job 不变。同一分支连推仍由 `concurrency` 取消旧运行。

④ **边界**：`gradle.properties` 的 3 GB 保留（本地一次编四个渠道仍需要）；若渠道继续增加，
继续拆矩阵而不是继续加堆。发布页附件数校验从 5 个（debug/dev/test/perfBeta + signature）开始。

### 1.3.1

**修 1.3.0 的 Beta 失败：四渠道一次编译时 Kotlin/Compose 撞 `OutOfMemoryError`，统一抬高 Gradle 与 Kotlin 的堆。**

① **现场**：1.3.0 的 `build-beta` 在 Kotlin + Compose 代码生成阶段报
`java.lang.OutOfMemoryError: GC overhead limit exceeded`，随后是一串
`RuntimeException: Exception while generating code for …`（失败的编译单元是 `AdaptiveContent`）。
不是代码问题（本地三渠道实打通过），是 **CI 里 2 GB 的 Gradle 堆装不下四个渠道的 Compose 编译**。

② **改法**：`gradle.properties` 的 `org.gradle.jvmargs` 从 2048m 提到 **3072m**（外加
`-XX:MaxMetaspaceSize=768m`），并显式给 `kotlin.daemon.jvmargs=-Xmx2048m` —— Kotlin 编译器
走独立 daemon 时不再继承一个偏小的默认值。CI runner 16 GB、本机 23 GB，这个量级是安全的。

③ **边界**：这只改构建期内存，产物与运行时行为不变；若以后渠道继续增加（或 Compose 编译更重），
应优先考虑**拆分 Gradle 调用**而不是继续加堆。

### 1.3.0

**渠道拆分（stable / beta / dev / test 四包）＋ CI 拆分合并 ＋ 英文展示页与双语发布页。**

① **渠道矩阵**：新增 `dev` / `trial`（**对外是 test 渠道**）两个 build type（`initWith(debug)`，沿用入库的统一 beta 钥匙）：
- 包名 `com.branchbase.dev` / `com.branchbase.test`（`applicationIdSuffix`），可与 beta / 正式版**并排安装**，
  数据与登录态互相隔离；注意 **test 渠道的内部 build type 叫 `trial`** —— AGP 保留 `test` 前缀给测试组件
  （`BuildType names cannot start with 'test'`），渠道名由包名 / 标签 / APK 后缀表达；
- 桌面标签 `Branchbase dev` / `Branchbase test`（manifest 的 `${appLabel}` 占位符；默认仍是 `Branchbase`）；
- APK 命名加 `-dev` / `-test` 后缀；
- 依赖的 library 模块只有 debug/release 两套变体 → `matchingFallbacks` 指回 debug。
- **为什么用 build type 而不是 product flavor**：渠道差异只有「applicationId / 标签 / 版本后缀」三件事，
  build type 就够了；flavor 会把变体矩阵乘出 4×4，命名、缓存与 CI 都跟着复杂。

② **CI 拆分与合并**：
- 新增 `ci.yml`（push / PR / 手动）：`android` job 跑 **i18n 门禁 + 四个渠道的 Kotlin 编译 +
  `:app` / `:translate` 单测**；`rust` job 跑 core 的 check / test / clippy —— 原 `build-core.yml` 并入后删除；
- 同一分支连推用 `concurrency` 取消旧运行；编译类检查**不打包**（打包要 CI 现编的 `.so`），比发版流水线快；
- `build-beta.yml` 仍是发版：一次 Gradle 调用编 **debug + dev + test + perfBeta**（共享编译缓存，
  比拆成多个 job 各编一遍 Rust 快），上传 4 个 APK + signature，发一个 Pre-release；
- `build-release.yml` 不变（release 签名，稳定 Release）。

③ **发布页双语**：`tools/build/release-notes.sh` 在正文最前输出**固定英文段**（渠道表、文档、许可证、
  以及「中文为权威」的声明），下面仍是中文改动记录（逐条提交 + 对比链接）。**英文在前是排版优先级；
  中文是权威** —— 逐条提交说明不做机器翻译（不可维护且失真）。

④ **英文展示页与徽章**：`README.md` 压缩成读者向展示页（release / CI / license / platform / Kotlin /
  Rust / stars / downloads 八枚徽章；渠道表；功能一览；构建与文档入口），头部明确指向
  `README.zh.md` 与 `docs/specs/` 并说明中文权威性；`README.zh.md` 仍是权威原版，下载表同步补上
  四个渠道与包名。

⑤ **验证**：`assembleDebug / assembleDev / assembleTrial` 三渠道实打（包名、标签、签名、可并排安装；`aapt2 dump badging` 核对过 `com.branchbase` / `.dev` / `.test`）；
  `check-i18n --min-coverage 100` 通过；三个 workflow 用 yaml 解析器校验通过；`release-notes.sh`
  本地跑出双语正文。

⑥ **边界**：正式版 `applicationId` 保持 `com.branchbase` 不变（升级不受影响）；beta 也保持
  `com.branchbase`（与正式版共用包名、签名不同，互斥安装，与以前一致）；dev / test 是**新增**包名。

### 1.2.12

**修 1.2.11 的 CI 失败：指纹现算改成「先落 apksigner 原始输出、再用 64 位十六进制正则抽取」。**

① **1.2.11 的现场**：build 阶段的 `Generate signature file（现算指纹）` 失败，`publish` 被跳过。
本地用同一段脚本 + build-tools 34/35/36 复现都是成功的（输出格式一致），所以是 CI 环境的差异；
而旧写法把 apksigner 的 stdout 直接吞进 `sed`，失败时**看不到任何原始输出** ——
只能看到我们自己那句「无法读出指纹」，等于把排查线索也一起吞了。

② **改法**：
- 取证步骤不再被 `set -e` 包住：`RAW=$(apksigner … 2>&1 || true)` 先落下来，打印前 8 行；
- 指纹用 `grep -oE '[0-9a-fA-F]{64}'` 抽**第一段 64 位十六进制**（证书 SHA-256 的形态），
  不依赖 apksigner 的行前缀 —— 那正是上一版失败的地方；
- `apksigner` 的实际路径也打出来（`command -v` 为空时按 `$ANDROID_HOME/build-tools/*` 兜底）。

③ **本地验证**：用构造的 apksigner 输出（含 WARNING 行）跑抽取逻辑，得到与旧硬编码一致的
`AC:AB:…`；两个 workflow 用 yaml 解析器校验通过。

④ **边界**：若 CI 再失败，日志里会直接有 apksigner 的原始输出，下一次就能定位；本版不改代码。

### 1.2.11

**发布链路：`signature.txt` 的指纹改为从实际 APK 现算；文档政策反转 —— 设计草图与审计件开始入库；README 英文化（中文仍是权威）。**

① **`signature.txt` 的指纹此前是写死的常量**（beta 一条 `AC:AB:…`、release 一条 `B3:72:…`）。它看起来像
「校验」，其实只是把一句话抄进文件：换钥、配错钥、或产物被替换时，它仍会「证明」旧指纹。现在两个流水线都在
**build 阶段**用 `apksigner verify --print-certs` 从**实际 APK** 现算（build-tools 由 AGP 在构建时装好，
找不到时按 `$ANDROID_HOME/build-tools/*/apksigner` 兜底），生成 `dist/signature.txt` 作为产物上传；
publish 阶段只负责把它放进 `verify/`（beta）或根目录（release）。本地对现有 APK 复算过：
管线输出与旧硬编码值**逐字符一致**（`AC:AB:BC:…`），说明换算法前后指纹不变、只是不再靠人抄。
- 为什么放 build 阶段：publish 是独立 job、没有 Android SDK；`archive: false` 的产物只能是单个文件，
  所以 `signature.txt` 单独传一个 artifact；
- 失败可见：读不出指纹时 `::error` 直接失败，不再静默写一个常量。

② **文档政策反转（决策）**：`/design/`（原型草图）与 `/review/`（契约审计 / 文档体检 / 排查记录）
**自 2026-11-24 起入库**，内容逐步补全。
- `.gitignore` 移除两条目录忽略，并写明「再出现即政策回退」；
- 新增 `design/README.md` / `review/README.md`（放什么、命名、与 `docs/specs/` 的分工、现有清单）；
- `docs/README.md` 的收纳规则（§一 地图、§二 判据表、§三 黑名单现状、§四 引用规则）全部改写：
  **结论仍以 `docs/specs/` 为权威**，草图 / 过程材料入库但分工不变（草图看观感、文档下结论）；
- 同步修正 `screens-design.md` / `settings-design.md` / `specs/prototypes/*.md` 里「原型不入库」的表述
  —— 这些地方此前都在给一条已经不再成立的政策作证。

③ **README 英文化（决策）**：`README.md` 改为英文（面向外部读者：下载安装、快速上手、功能一览、
技术栈与目录、构建、文档入口、反馈、许可证与第三方声明），原中文版保留为 `README.zh.md`。
- **中文仍是权威**：两份文件头部互相声明 —— 英文是读者向摘要，`docs/specs/` 与 `README.zh.md` 的中文
  优先维护、冲突以中文为准；
- 目录表已反映新政策（`design/` `review/` 入库）。

④ **验证**：工作流 YAML 用 `yaml` 解析器校验通过（三个文件）；`apksigner` 指纹管线在本地对现有 APK
复算，与旧值逐字符一致；本版**不改代码**，`compileDebugKotlin` / 单测沿用前一版结果；CI 会实际跑一遍
新流水线（beta 发布成功即证明「产物上传 → 移动 → 提交」三段都通）。

⑤ **边界**：历史设计草图与审计文件**尚未迁入**（「逐步补全」）—— 现在入库的是目录说明与政策；
`specs/prototypes/*` 已标注「历史草图迁入前，此处只有说明文档」。

### 1.2.10

**死代码清收（行为不变）：删掉整条不可达的 2FA 链路、无人引用的 `LoggedInScreen`、以及两个没有调用点的 ViewModel API。**

① **2FA 链路是不可达的**：README 与 OAuth 流程都约定「口令 / 设备验证在网页端完成」，
   代码里**没有任何地方**把状态置成 `LoginState.NeedTwoFactor` —— 于是 `TwoFactorScreen`、
   `LoginViewModel.verifyTwoFactor`、`RustBridge.validateTwoFactor`（JNI 包装）整条链只能被理论路径触达。
   本轮删除：状态、屏幕、VM 方法、JNI 包装（**Rust 侧的导出函数保留**：删它要改 `.so`，且不影响行为）。
   连带删掉 `LoginFailStep.TWO_FACTOR`、`LoginRetry` 枚举与 `retryFor()` —— 只剩「重新发起授权」一种重试，
   `retry()` 直接 `startOAuth()`。**行为不变**：失败页的「重试」本来就只做这件事，文案仍按 `failedAt`
   区分（`OAUTH_EXCHANGE` →「重新授权」）。

② **`LoggedInScreen.kt` 无人引用**：1.0.x 的「登录成功页」被 `LoggedInGate`（提交模式引导 → 主界面）
   取代后留下的孤儿文件，删除。

③ **两个没有调用点的 API**：`LoginViewModel.cancel()`（回 Idle）与 `dismissError()`（消费错误回 Idle）——
   都没有调用点，错误页的出口早就统一走 `back()`。删除。

④ **为什么先清这些**：它们属于「看着像有功能」的东西 —— 下一个人（或下一次自查）会把 2FA 当成一条真实链路
   去修，或者以为错误页有两条退出路径。`NAVIGATION-NOTES.md` §四 的返回键契约同步改写
   （授权中 / 换 token → 授权登录的流程要点页；介绍页 / 出错 → 欢迎页）。

⑤ **测试**：`KeyLoginTest` 去掉 2FA 的层级 / 返回用例与 `retryFor` 用例
   （`classifyOAuthFailure` / `oauthConfigured` 用例保留）；其余全绿。

⑥ **边界**：`RustBridge.nativeValidateTwoFactor` 的 Rust 导出保留（二进制里那个符号还在，只是 Kotlin 不再
   声明 / 调用）；OAuth、PAT、错误页等其余登录行为一行未动。

### 1.2.9

**授权进度页与加载态归一化；OAuth 失败不再吐原始报文，没注入 secret 的构建也不会再白跑一趟 GitHub。**

① **授权进度页（决策一）**：「取消」改成「返回上一页」，目标从欢迎页改成**授权登录的流程要点页**
（`loginBackTarget`：`Authorizing` / `ExchangingToken` / `NeedTwoFactor` → `OAuthIntro`；新增账号流程
仍回新增欢迎页）。两个动作换成与介绍页同一套版式 —— 各占一半、等高平齐，**左「返回上一页」、
右「重新打开授权页」**（`LoginIntroLayoutTest` 钉住）。

② **加载态归一化（决策二）**：密钥校验从「只有按钮里那一下转圈」改成**整屏覆盖**（`LoginBusyOverlay`：
应用图标 + 转圈 +「正在校验访问密钥…」+ 一句「只发给 GitHub」的说明），与授权进度页同一观感。
覆盖层同时吃掉点击，校验中不会误触下面的「去网页端生成密钥」。**刻意不换页** —— 换了会丢掉已输入的密钥。

③ **「200 页面已登录成功」的排查结论：不是代码链路错。** 真机现场是：本地构建（没有 `local.properties`）的
`BRANCHBASE_CLIENT_SECRET` 是**空串**，GitHub 对 OAuth 换 token 返回 HTTP 200 +
`{"error":"incorrect_client_credentials"}`；Rust 侧（`core/src/auth/oauth.rs:87`）已经把 `"error"` 判为失败、
**不写会话**，所以那次 OAuth 并没有登录成功 —— 用户看到的「已登录」是**之前就存在的令牌会话**。
两处改进：
- **没配就不发起**：`oauthConfigured()` 在 `startOAuth` 入口检查 `clientId` / `clientSecret`，空的话直接给
  可行动的失败页（「这个安装包没有注入 client_secret…改用密钥登录或安装 CI 构建的 Beta」），
  不再让用户跑完一圈浏览器授权才看到原始报文；
- **失败报文折成人话**：新增纯函数 `classifyOAuthFailure`，把 `incorrect_client_credentials` /
  `bad_verification_code` / `invalid_grant` / `redirect_uri_mismatch` 映射成三条可行动文案
  （中英资源），其余原样保留并记日志（便于贴出来排查）。

④ **顺手修半宽按钮的小屏风险**：`PrimaryButton` / `OutlineButton` 增加 `contentPadding`，介绍页与授权进度页的
两排半宽按钮用 10dp 横向内边距 —— 320dp 屏上「开始授权登录 / 重新打开授权页」不会换行后被 48dp 定高裁掉。

⑤ **测试**：`KeyLoginTest` +2（OAuth 失败分类 4 类 + `oauthConfigured`），返回目标用例按新决策更新；
`LoginIntroLayoutTest` +1（授权进度页两个按钮各占一半、返回在左、不再出现「取消」）；
`check-i18n --min-coverage 100` 通过。`:app:testDebugUnitTest` 全量见「验证」。

⑥ **边界**：**OAuth 只在注入了 secret 的构建里可用**（CI 的 Beta/正式包）；本地 `assembleDebug` 会走
「未配置」提示 —— 这不是新限制，README 早就写明「自己出包需要自己的 GitHub OAuth App」。

### 1.2.8

**介绍页三条设计决策落地：底部两个动作各占一半（切换在左、主操作在右）；副标题与脚注不再渲染；GitHub 文档换成图标 + 就地动效弹层。**

① **决策一 —— 底部双按钮**：此前主按钮（开始授权登录 / 填写密钥）整宽、切换入口是一条整宽文字按钮，
视线会先落在「换一个」上，主操作反而在下面。现在 `Row` 里两个 `Modifier.weight(1f)`：
**左 = 换个方式登录，右 = 主操作**，尺寸对等、基线平齐（都是 48dp 高）。
代价是标签必须够短：`action_switch_to_key` / `action_switch_to_oauth` 从「改用密钥登录（免口令）」
「改用授权登录（一键授权）」收敛成「改用密钥 / 改用授权」，英文同步为 `Use key` / `Use OAuth`，
主操作英文也从 `Start OAuth sign-in` 收到 `Start OAuth`（半宽下长文案会被裁）。

② **决策二 —— 清爽化**：介绍页不再渲染副标题（`login_*_desc`）与脚注（`login_*_fit`：「适合：…」）。
页面只剩「标题 + 四条要点 + 示意图 + 双按钮」。**资源保留** —— 文案是删是留等逐条评估结论；
`LoginIntroLayoutTest` 同时钉「不渲染」与「资源还在」，避免后人当成漏删而顺手清掉。

③ **决策三 —— 文档引导**：原来的「GitHub 文档：登录时验证新设备」是一行**跳浏览器**的文字链接，
而此刻授权流程正在等深链回调，跳出去就回不来。现在：
- **图标**：新增 `res/drawable/ic_github_mark.xml`（octicons `mark-github` 路径），圆形 30dp 按钮、
  16dp 图标；按压有 120ms 形变 + 圆形水波纹（`rememberPressFeedback` + `LocalIndication`，与
  `Motion.kt` 里那条用法一致）；
- **内容**：中/英各一套资源，把官方文档吸收成五段（什么时候出现 / 怎么通过 / 收不到怎么办 /
  能不能跳过 / 安全提醒），跟随界面语言；末尾保留「打开 GitHub 原文」；
- **动效**：M3 `ModalBottomSheet` 滑入 + 可拖拽关闭，长文在弹层里自己滚，不牵动页面。

④ **边界**：弹层内容是对官方文档的**整理**（不是逐字搬运），来源标注与原文链接都在；
GitHub 改文档后需要人工同步（注释里写明）。其余页面（个人页 / 仓库页 / 决策页）的文案取舍不在本版。

⑤ **钉子**：`LoginIntroLayoutTest` 3 例 —— 双按钮各占一半且切换在左、小字不渲染但资源保留、
图标入口必须带按压反馈且点开是弹层（旧 `DocLink` 不许回来）。

### 1.2.7

**欢迎页只留两个入口（隐藏两句定位说明）；决策页的反馈行从「硬插入」改成展开淡入。**

① **文案评估的第一刀**：欢迎页两个按钮下方各有一句小字（`login_oauth_hint` / `login_key_hint`：
「推荐 · 网页点一下授权即可…」「网页端生成密钥并勾选权限…」）。首屏同时承担「选择」与「解释」两件事，
深色下这两行 11.5sp 的灰字更像噪音；而解释在点进去的「流程要点介绍」页里是完整的（还带渲染动画）。
所以**隐藏、不删资源** —— 文案是删是改留待逐条评估；隐藏后两个按钮间距 14→12dp，入场分组不变。
源码注释写清了「资源保留」，避免下一个人以为漏了。

② **`FeedbackLine` 的出现有了过渡**（14 处决策页共用）：此前它就是一个 `Text` —— 运行中 / 失败原因 /
需要处理这些**异步动作的结果**一出现，下面的按钮与说明当帧下移，读起来像「页面跳了一下」。
现在统一走 `revealEnter()`（展开 + 淡入，220ms，与元素级规格同一份参数）。
**退场刻意没做**：调用方是 `if (busy) FeedbackLine(...)`，条件一撤就卸载；要补退场得让调用方常驻并传
`visible`，那是另一件事 —— 这条边界写进了函数注释，别在这里默默假设。

③ **钉子** `DecisionFeedbackMotionTest`：钉住反馈行必须 `AnimatedVisibility` + `revealEnter()` +
首帧翻 true（最后一条是这类动画最常见的空转写法：直接写 true，首帧即终态、动画不播）。

④ **边界**：两句文案的资源仍在 `values/` 与 `values-en/`（`check-i18n.py --min-coverage 100` 不受影响）；
其余页面的文案取舍等逐条评估结论。

### 1.2.6

**登录介绍页的步骤与权限说明改成资源（英文界面不再整页中文），并把「已资源化」钉进测试；顺带修掉文档里两条过期 / 悬空的引用。**

① **现场**：`LoginScreens.kt` 是 1.0.x 时代的骨架（文件头自己写着「骨架」）。`oauthFlowSteps` /
`keyFlowSteps` 的标题与说明、`keyScopeCopy` 的权限解释全是**写死的中文**。界面切英文后，欢迎页、密钥页
都是英文，唯独「流程要点介绍」整页中文 —— 而这一页恰恰是给新用户解释 OAuth / PAT 怎么走的地方。

② **改法**：`AuthFlowStep` 的 `title` / `desc` 换成 `@StringRes titleRes` / `descRes`；权限说明从
`code → 中文` 改成 `code → @StringRes`，`ScopeChecklist` 里按 code 取 `stringResource` ——
**权限 code 仍与 `KEY_LOGIN_SCOPES` 同源**（契约不变），变的只是「说明跟语言走」。中英各 20 条新资源，
`check-i18n.py --min-coverage 100` 通过。

③ **钉子**：把 `LoginScreens.kt` 加进 `I18nUiTextTest.localizedFiles` —— 这个文件从此不许再出现界面中文
（注释不受影响），漏译或退回中文会红。这正是那份测试注释里「往清单里加文件 = 承诺该文件已全部资源化」的用法。

④ **顺带修文档**（两条都属于「注释/文档指向不存在的或已不成立的东西」）：`features-design.md` 说 OAuth 深链
「目前既无单测也无文档（见 `review/01-契约审计.md` B5）」，但两处都过期 —— `OAuthDeepLinkTest` 其实
**已经存在**（同时读清单与 `OAuthDeepLink` 的常量），而 `/review/` 按仓库政策**不入库**，与 `/design/`
是同一类悬空引用（`docs/README.md` §三 专门警告过）。改成把结论直接写在正文里，不再外链。

⑤ **边界**：个人页 / 仓库页 / 决策页仍有写死中文，属于 `i18n-migration.md` 的剩余工作，不在本版范围；
本轮只收登录链路（最老的骨架）这一块。

### 1.2.5

**首次访问链路的异步行为补全：欢迎页分级入场、两个入口接上按下反馈；发起授权有了挂起态（不再连点开两个浏览器标签页）；授权中 / 换 token / 失败三处都有了可见出口（失败页取代原来那一行红字）；密钥页的按钮与失败原因都走过渡；登录成功进主界面不再硬切。**

① **排查结论：这条「需要异步行为」的链路此前只做了一半。** 页面态与请求态分开这条纪律
（`NAVIGATION-NOTES.md` §三）只在**密钥登录**一处置得对（`keyBusy` / `keyError` 是独立 StateFlow）。
链路的其余三处是空的：`startOAuth()` **没有任何挂起态**（生成 PKCE、拼 URL 两次跨 JNI 调用期间
按钮仍可点，连点两次会生成两组 PKCE、开两个浏览器标签页，而 `pkceVerifier` 只有后一组是活的 ——
回调回来必然对不上）；`LoginState.Error` 是一屏居中的**红字**（无标题、无出口、无说明，唯一的出路
是看不见的系统返回键）；`Authorizing` 那一屏在被浏览器盖住之前是静止的，用户取消授权再切回来
看到的还是「正在打开 GitHub 授权页」，**一个可点的东西都没有**。而「完成」这一端在四处都是硬切：
按钮文案（`if (busy) … else …`）、失败原因（当帧插入一行字，下面的说明整体下移）、换页、
以及登录成功后 `LoggedInGate` 里 **引导页 → 主界面**的 `if / else`。

② **新增元素级原语 `AsyncActionLabel`（`ui/theme/Motion.kt`）**：挂起态与常态之间不硬换 ——
旧标签先退 80ms（`ACTION_OUT_MS`）、新标签延迟一个 OUT 再进 160ms（`ACTION_IN_MS`），
与「骨架 → 内容」的 `PlaceholderSwap` 同一个思路：**先退干净，再进**。不用 `Crossfade` 的理由
写进函数注释：两段文字在 48dp 的按钮里同时半透明地叠着淡，中段会糊成一块。规格与两条纪律
（请求态不进页面状态、失败必须有出口）一起写进 `ui-design.md` §3 的新小节。

③ **欢迎页是装完 App 的第一屏，此前是唯一没有入场动画的一屏**（它后面那两页介绍页反而逐条错峰）。
现在按「品牌 → 入口① → 入口②」三段错峰出现（每段 +90ms，与介绍页同一节奏），只做淡入 +
1/6 自身高度的上浮 —— **刻意不用 `expandVertically`**：这一列上下各有一个 `weight(1f)` 居中，
展开会改变列高，整屏会在入场期间上下漂。两个入口同时接上 `rememberPressFeedback()`
（此前只有 Material 水波纹）：这是用户在这个 App 里按下的第一批按钮。

④ **失败端有了出口与「重跑失败的那一步」**：`LoginState.Error` 增加**必填**的 `failedAt`
（`LoginFailStep`，`KeyLogin.kt`），失败页 = 标题 + 原始失败原因（原样保留，便于对日志）+
「重试不会重复授权」的说明 + `重试` / `返回` 两个按钮。重试目标由纯函数 `retryFor` 决定：
两档 OAuth 失败都**从头发起**（`OAUTH_EXCHANGE` 的 code 是一次性的，拿旧 code 重试必然再失败），
2FA 只回到输入页重输。必填是刻意的：给了默认值，新加的失败点就会静默退化成「一律重新授权」。
`KeyLoginTest` 新增 2 例（重试映射 + 返回目标不受失败步骤影响）。

⑤ **授权中那一屏补了「重新打开授权页 / 取消」**：前者兜「浏览器被系统回收 / 没弹出来」，
后者兜「我改主意了」。**刻意不自动判定「用户取消了授权」** —— 切回前台不等于没拿到授权码
（用户可能只是切出去看一眼再回来），误判会把正常等待变成失败页；出口交给用户比猜用户可靠。
两个等待屏（授权中 / 换 token）收进同一个 `LoginWaitingScreen`：内容居中等结果、动作贴底
（用户真正看到它的时刻是切回来之后，动作要落在拇指够得到的地方），入场与欢迎页同节奏。

⑥ **登录成功进主界面改成嵌套 `PageSwitcher`**（`CommitModeGuide.kt` 的 `GateRoute`）：这是首次访问
链路里唯一没有过渡的一步；更要紧的是**返回键** —— 硬切没有「退场中的旧页」这个概念，而引导页
自己挂着顶层返回处理器，那 200ms 里它会吃掉主界面的第一次返回。换成 `PageSwitcher` 后它自动给
退场中的引导页下发 `LocalPageActive = false`（`NAVIGATION-NOTES.md` 规则 1）。主界面首帧要取数 +
组合底部导航，所以 `GateRoute.Main` 标了 `heavyFirstFrame`，过渡自动降级为 fade-through。

⑦ **边界**：`NeedTwoFactor` 页仍是不可达的（口令在网页端完成，README 如此约定），未动它；
入场动画不读系统的「动画缩放」设置（与既有各页一致）；**观感没有真机截图确认** ——
时长与错峰沿用既有节奏（220ms / 每段 90ms），80ms + 160ms 的标签切换是按「先退干净再进」
定的，需要真机看一遍再调。

⑧ **补一道打包护栏（当天那次交付事故的直接产物）**：本轮验证时我从本地打了一枚 debug APK 交出去，
装上去**启动即闪退**。栈是 `UnsatisfiedLinkError: dlopen failed: library "libbranchbase_core.so" not found`
（`RustBridge.<clinit>` → `MainActivity.onCreate`）：`main` 按约定不留 `.so`（CI 编好后只 force-push 到
`beta`），而这台构建机是 aarch64 proot、NDK 的宿主机工具是 x86_64，**交叉编译不了 Android 的 Rust 核心** ——
`assembleDebug` 却照样全绿。现在 `app/build.gradle.kts` 加了两道互补的护栏：① 把
`src/main/jniLibs/arm64-v8a/libbranchbase_core.so` 声明成 `packageDebug` / `packageRelease` /
`packagePerfBeta` 的**输入文件**（缺文件 ⇒ 执行前的输入校验必然失败，configuration cache 命中时也拦得住）；
② 配置期检查「本次调用是否会产出 APK」，是的话抛中文错误，给出两条恢复路径
（`tools/build/fetch-core.sh` 取同 commit 的产物 / `tools/build/build-core.sh` 重编）并注明旧 `.so` 顶替的代价。
新增 `tools/build/fetch-core.sh`：按 HEAD 的哈希找同名 Beta 包并解出 `.so`（校验 AArch64 + JNI 符号），
找不到时退到 `origin/beta`，但**先算 `core/` 与 `RustBridge.kt` 的差异**，对不上就拒绝 —— 显式 `--commit`
时更不会退回别的版本（「取错 `.so`」正是这次事故的形态）。**只拦打包**：`compileDebugKotlin` /
`testDebugUnitTest` 不受影响。第一版写成 `doFirst {}` 时被 configuration cache 顶掉
（`cannot serialize Gradle script object references`），改成「输入 + 配置期检查」后不再进任务动作 ——
这条坑与「缺文件 ≠ 符号不匹配」的区别一起记进 `BUILD-NOTES.md` §四。

⑨ **本版同时并入平板自适应布局线**（`feat/adaptive-layout-engine`，6 个提交，分支上曾以
versionCode 245/246/247 出过三个平板验证包）：① **自适应布局引擎** —— 新增 `ui/adaptive/`
（`WindowSpec` / `LayoutPlan` / 纯函数 `AdaptiveLayoutPolicy` + JVM 矩阵单测），
`ProvideAdaptiveLayout` 在 Activity 根部下发 plan，窗口尺寸变化只重组读取方；`GlassBar` 接入
`NavMetrics`：栏宽与单格宽度封顶、按压缩比驱动图标/标签（手机窄屏维持整条栏可用，槽位过多时隐藏文字）。
② **横竖屏内容宽度** —— `AdaptiveContent`：平板横屏 840dp / 竖屏 760dp 内容居中、紧凑屏保持整宽；
横屏手机（heightClass=Compact）栏高 64→56dp、滑块 56→48dp、上下留白 8→4dp。③ **悬浮栏遮挡内容** ——
新增 `BranchbaseLazyColumn`：只给滚动内容补底部留白、**不缩内容视口**（内容仍可从栏后穿过，玻璃采样
不退化；滚到底时最后一项能滚到栏上方），规则是「栏可见时底部留白 = max(原值, 栏高 + 16dp)，栏不可见
保持原值」；全项目 28 处 LazyColumn 统一接入，个人页「动态」的 `verticalScroll` 同步补齐，
`FloatingBarAwareListsTest` 4 例。合入时还修掉一道**过期的字面量钉子**：`GlassBackdropTest` 原先直接
`contains("GlassBarCells(items, showLabels, sampled = true, trailing = trailing)")`，而平板线给这个调用
加了 `iconSize/labelSize` 并改成跨行 —— 事实（录制层传 `sampled = true`）没变、字面量过期了。改成按
**括号配对**截出调用段再判 `sampled = true` / `sampled = sampled`（新增 `callBlocks` 帮助函数），
以后加参数不会再假红。**版本码为什么是 248**：这条线在分支上占了 245/246/247，而 236–244
没有对应提交（244 是用户平板上已安装的「安装基线」）—— 合入主线后统一取下一个未用值 **248**（见 §三）。

⑩ **验证**：`:app:compileDebugKotlin` ✅；`:app:testDebugUnitTest` → **1136 例 / 1135 通过**。
唯一失败的是 `ReleaseBranchTargetTest` 的「图标几何与设计稿一致」—— 它读 `../design/release-redesign/app.js`，
而 `/design/` 按仓库政策**永久不入库**（`docs/README.md` §三），干净克隆上必然红，与本版无关。
`KeyLoginTest` 8 → 10 例、平板线带来的 `AdaptiveLayoutPolicyTest` / `FloatingBarAwareListsTest` 均全绿。
唯一失败的是 `ReleaseBranchTargetTest` 的「图标几何与设计稿的 ICONS_branch 一致」—— 它读
`../design/release-redesign/app.js`，而 `/design/` 按仓库政策**永久不入库**（`docs/README.md` §三），
干净克隆上必然红，与本版无关。`KeyLoginTest` 8 → 10 例全绿（新增「重试重做失败的那一步」
与「返回目标不受失败步骤影响」两例）。

### 1.2.4

**运动物理层移植：选中态从「两档模糊」改成「有没有颜色」，栏/录制层/滑块三层结构与四个弹簧落地；并修掉装机实测的三个缺陷 —— 静止滑块是纯蓝方块、点回原 Tab 被吞、以及贴底浮动件被悬浮栏压住（1.2.3 留下的三条，这一版还账）。**

① **两档模糊这个前提本身不成立**：1.2.3 的选中态靠 `blur(2dp) + lens(...)` 与底面 `blur(24dp)` 的差别，但浅色背景下两档都是「糊的白」，肉眼分不出 —— 于是必须再叠一层实心色才看得出选中，而那层实心色正好把采进来的背景盖死，「玻璃」和「半透明塑料」就没区别了。改成上游 catalog 的结构：**选中态不再靠模糊档位，改靠「有没有颜色」**（`docs/specs/liquid-glass-nav-design.md` §一）。

② **三层结构是刚性的，换一换就不成立**：① 可见 `Row` + `drawBackdrop(vibrancy → blur → lens)` 是整条栏的玻璃；② `alpha(0f)` + `layerBackdrop(tabsBackdrop)` + `ColorFilter.tint(Primer.Blue500)` 把「染成强调色的内容」录进**第二个**图层，屏幕上看不见；③ 滑块 `drawBackdrop(rememberCombinedBackdrop(页面, ②))` 采样合体，于是滑块里透出**强调色图标 + 边缘色散**，滑块外仍是灰图标。这不是给图标换 tint —— 那只换得了滑块内外其中一边。②的 `alpha(0f)` 是判据所在：录制发生在 `alpha` 图层内层，录到的是不透明内容、屏幕上什么都不显示；删掉它滑块采到空图层，删掉 `ColorFilter.tint(` 滑块透出的和屏幕上一模一样，两次都是白录（钉子第五、六、七条）。

③ **「液态」是四个弹簧，不是一条位移**：`valueAnimation`（停哪个槽）之外还有 `pressProgressAnimation`（按下进度，折射 / 高光 / 阴影 / 图标放大都乘它）、`scaleX/YAnimation`（按下拉伸，X 阻尼 0.6、Y 0.7）、`velocityAnimation`（拖动速度，X 吃三倍于 Y 的压扁量）。只有位移的话滑块只会「滑过去」、不会形变，液态感少一半。拖动识别器**不走 `touchSlop`**（上游 `inspectDragGestures`，按下即形变，框架的 `detectDragGestures` 慢半拍）；指针高光画在**表面**上、`gestureModifier` 挂在**滑块**上 —— 两件都挂滑块，滑块一动高光就跟着自己跑。

④ **参数只有一处真源**：全部收在 `Backdrop.kt` 的 `GlassBackdrop`（容器 64dp / 滑块 56dp / 内边距 4dp、容器 `blur 8dp` + `lens(24dp, 24dp)`、滑块 `lens(10dp×press, 14dp×press, chromaticAberration)`、按压拉伸 `78/56` 与 `16dp`、图标放大 `1.2`、面板位移 `4dp`、内阴影 `8dp`、高光四个 alpha）。钉子第八条同时钉「声明」与「读取」——只钉一边挡不住「定义了没人用」。

⑤ **`InteractiveHighlight` 的 AGSL 路径被迫降级，理由写进文件头**：上游用 `com.kyant.backdrop.RuntimeShader` 写着色器，而本项目锁定的 `backdrop` **1.0.6 没有导出它**（`javap` 实测公开面只有 `RuntimeShaderCache` / `ShadersKt`）。改用 `Brush.radialGradient` + `BlendMode.Plus`：位置、半径、颜色、加色混合、按下同步都一致，只有衰减曲线由 `smoothstep` 变线性（钉子第十一条）。**不静默失效**是这条的重点 —— 降级必须被钉住，而不是编译不报错地什么都不画。

⑥ **装机实测缺陷 1：静止态选中滑块是一块纯蓝方块，里面没有图标**（设备 `LENOVO TB321FU` / Android 16 / SDK 36）。录制层被写成「降级样式」（`sampled = false`）：单元格画实心 `Blue500` 底 + **白色**图标，紧接着外层 `ColorFilter.tint(accentColor)` 整片染色 → 白图标变强调色、压在强调色底上等于消失。修：录制层改传 `sampled = true`，只录图标本身，颜色交给外层 tint。

⑦ **装机实测缺陷 2/3：点回原 Tab 被吞，滑块留在上一格并把那一格的点按吃掉**。缺陷 2 是 `LaunchedEffect(drag)` 闭包读到的是**启动那一刻**的 `selectedSlot`：第 0 → 第 1 项时 `1 != 0` 成立、切换成功；再点回第 0 项算的是 `0 != 0`、不成立，`onClick` 被吞 —— 判据改读 `rememberUpdatedState(selectedSlot).value`。缺陷 3 是**真因**：`remember(selectedSlot) { mutableIntStateOf(…) }` 把外部选中项当成了 `remember` 的 key，选中项一变 **state 对象被换掉**，而长活的 `snapshotFlow { currentSlot }` 观察的是**旧对象** ⇒ 流永不重发 ⇒ `animateToValue` 不被调用 ⇒ 滑块不动；滑块带 `pointerInput`，Compose 命中测试取最上层节点，于是那一格的点按被它吃掉。设备证据：切到消息页后点主 Tab 位置，应用日志**没有产生任何页面切换记录**，同帧栏像素统计显示蓝色仍集中在**左格**。修：`remember { mutableIntStateOf(selectedSlot) }`（state 对象必须稳定）；由此得出一条约束并写进钉子第十二条 —— **手势挂在滑块上，所以滑块必须始终跟住真实选中项**。

⑧ **贴底浮动件必须让开悬浮栏（覆盖层契约补第三段）**：消息页右下的筛选悬浮球（`NotifFilterFab`）被悬浮栏压住 —— 根因不是那个球写错了，而是悬浮形态下壳子回传的内容内边距**刻意是 0**（内容要铺到栏下方，玻璃才有像素可采），于是页面里 `bottom = 18.dp` 正好落在栏后面。契约补成三段：① 壳子用 `onSizeChanged` **量**出栏占掉多高（含 `navigationBarsPadding()` + 上下 8dp + 栏高 64dp）；② 经 `LocalFloatingBarReservedHeight` 下发，**占位形态恒为 0、栏收起也回落 0**；③ 页面读它给所有贴底件让位（筛选球 `18.dp + barReserved`、面板 `78.dp + barReserved`、多选条 `padding(bottom = barReserved)`、撤销条 `barReserved + (inSelection ? 66.dp : 12.dp)`）。**为什么是「量」不是推算**：手势条高度随机型 / 分屏 / 横屏变，`FloatingBarReservedHeight`（= 80dp）只作首帧名义值；页面一律读 CompositionLocal，不许写死 80dp —— 写死的那份迟早与栏对不上（钉子第十三条）。

⑨ **原「悬浮形态不许出现 WindowInsets」的钉子被改写而不是删掉**：它防的是「把内容顶上去」，不是禁止测量；改成「内容内边距必须仍是 0，但让位高度必须量出来」，原意保住、新能力才进得来。

⑩ **三处调用点一行都没动**：`GlassBar(items, showLabels, trailing)` 签名与语义保持不变，`GlassNavigationBar` / `GlassRepoBar` / `ProfileBubbleNavigationBar` 未改 —— 这是这次移植能**整块回退**的前提（回滚只需恢复 4 个文件，见 §六）。

### 1.2.3

**真玻璃落地：`NavigationShell` 增加悬浮形态，玻璃材质与采样改由上游 `io.github.kyant0:backdrop`（Apache-2.0，与酷安 16.6.4 同源）承担；选中项是透明液态玻璃（2dp + 折射）、未选中是磨砂（24dp），滑块弹簧驱动并会拉长 —— 1.2.2 里那条「需要先改布局契约」的边界，这一版还账。**

① **采样是布局问题，不是模糊半径问题**：`RenderEffect` / `Modifier.blur` 作用在**自己的渲染结果**上；给玻璃那一层加半径，糊的是它自己画的渐变，身后有什么它一无所知。唯一可行的路是「先把栏身后的页面像素变成一张可回放的图层，再让栏去采」。所以 `NavigationShell` 新增 `floating` 形态：内容铺满、栏**盖**在底部（占位形态一行未改，三处调用点只有主界面传了 `floating = glassNavigation`）。这是 1.2.2 ⑥ 写下的前置条件，当时刻意不做，本版做掉。

② **第一版自研采样是错的（本版内的第二次返工，值得记下来）**：第一版自己写了「`GraphicsLayer.record` 录整页 → 下发图层与录制原点 → `translate(录制原点 − 自身原点)` 回放 → `Modifier.blur`」。**能出模糊，但出不了玻璃** —— 真正的液态玻璃差在三件事，而三件都要 AGSL `RuntimeShader`：**折射**（按圆角 SDF 把边缘像素位移，`coord + d * grad`）、**边缘高光**（SDF 法线点乘光源、`pow(abs(d), falloff)` 出的一条沿圆角流动的高光带）、**厚度阴影**（内阴影，不是描边）。照着补这三样等于把这套 SDF/着色器管线重写一遍。

③ **于是改依赖上游，理由是「同源」而不是「省事」**：把酷安 16.6.4 的 APK 拆开取证（`/root/Project-Integrated-Workspace/apk-lab/out/酷安-液态玻璃-取证报告.md`）后确认，它的 `com.coolapk.market.widget.compose.liquid` 用的就是 [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（Maven `io.github.kyant0:backdrop`）—— 我们从它 dex 里抠出的两段着色器与上游 `internal/Shaders.kt` 的 `DefaultHighlightShaderString` / `AmbientHighlightShaderString` **逐字相同**，`Glass:backdrop` 的 Kotlin 模块名也直接叫 backdrop。版本选 **1.0.6** 是硬约束：它依赖 `kotlin-stdlib 2.3.10`（= 本工程 Kotlin，元数据同代，不会报 "compiled by a newer Kotlin"）与 `androidx.compose 1.10.3`（本工程 BOM 给 1.10.2，差一个补丁位；2.0.x 换成 kotlin-stdlib 2.4.10 + CMP 1.12，会要求升 Kotlin，属于另一件事）。Apache-2.0，已登记 `THIRD-PARTY-NOTICES.md` §2.2 / §2.3。

④ **`LiquidGlassSurface.kt` 与其钉子 `GlassNavigationSurfaceTest` 一并删除**：那个原生 `View` 只画分层渐变与描边，而这几样上游的 highlight / shadow 更完整；留着就是「一条栏上两套材质」。相应的颜色职责换成 `GlassNavigationBar` 里的 Compose 叠层（`glassTint` / `glassSheen`），色值仍然只从 `Primer` 角色来。

⑤ **录制被 `barVisible` 门控**：录制是一次额外的整页离屏绘制，是全项目最贵的一笔；栏都收了还在录，就是拿滚动帧率换一个没人看的图层。所以 `layerBackdrop` 只在栏可见时挂。

⑥ **悬浮形态刻意不给内容留白（0 内边距）**：三处调用点拿到 `PaddingValues` 后都写成 `Box(Modifier.fillMaxSize().padding(...))`，那是**容器级**内边距 —— 一旦非 0，页面会被整个顶到栏上方，录制图层在栏身后什么都没有，玻璃采到的是一块纯色：花了整页离屏绘制，观感却和「不采样」一模一样。所以内容从栏下方穿过去。「滚到底时最后一条能不能从栏后面滚出来」归**各页自己列表的 `contentPadding`**（滚动容器的尾部留白不改变视口高度），壳子替不了 —— 这是本形态的已知边界。

⑦ **选中项是透明液态玻璃、未选中是模糊态 —— 同一份采样、两档参数**：整条栏的底面 `blur(24dp)`（磨砂），被选中那一项上再压一块 `blur(2dp)` + `lens(refractionHeight = 12dp, refractionAmount = 16dp, depthEffect = true)` 的滑块（几乎不糊、边缘还会折）。这一层对比是这一版的全部意义，两个坑都不会编译报错：滑块与底面用**同一个**半径 ⇒ 分不出选中项、滑块那层白做；滑块下还留着原来那层实心 `Blue500` 胶囊 ⇒ 透明玻璃被盖死，看起来和 1.2.2 的实心胶囊没区别（所以选中态改由滑块自己表达，图标在采样可用时改 `Blue500`，白图标在浅色页面上会直接消失）。

⑧ **「液态」是运动，不是颜色**：滑块位置由 `Animatable` + `spring(阻尼 0.72)` 驱动，滑动途中按「项索引」取 `min/max` 在两项之间**拉长**成胶囊、到站收成圆（`RoundedCornerShape(50%)` 静止即圆）——只做位移的话它只是个会移动的圆圈。

⑨ **底色让位给背景**：有背景可采时 `glassTint(sampled = true)` 把四段底色压到 55%（顶部高光 `glassSheen` **不降** —— 那是玻璃的材质，与身后是什么无关）。底色不降，采进来的背景会被自己盖住，那次整页离屏绘制就白花了。

⑩ **能力分档与酷安同一套**：上游的效果各自带版本门控 —— `blur` 需 API 31、`lens`（AGSL）需 API 33。本版只在 API 31+ 才挂 `drawBackdrop`，更低版本退回「主题色玻璃 + 实心选中胶囊」，观感与 1.2.2 一致。**低版本不采是刻意的**：`Modifier.blur` 在那时是空操作，硬采会透出一张清晰的原图，比不采更糟。

⑪ **顺手修掉一条叠内边距的隐患**：壳子**只在悬浮形态**补 `navigationBarsPadding()`。占位形态一条都不补 —— M3 `NavigationBar` 自带 `NavigationBarDefaults.windowInsets`，`RepoBottomBar` 与 `ProfileBubbleNavigationBar` 也各自取了，壳子再加就是叠两层（栏凭空变高一段）。

⑫ 钉子 `GlassBackdropTest` 重写为 9 例，钉的对象从「我们怎么录」换成「**库有没有接对、两档参数有没有传对、低版本有没有老实降级**」：录/下发两端齐全、栏不可见时不挂录制、**悬浮形态不许把内容挤出栏外**、**占位形态不许补系统栏内边距**、必须 `drawBackdrop` + `lens(` + 判版本、**两档半径必须真的不一样（直接读出数值比大小）且选中项不许被实心色盖死**、滑块必须弹簧驱动并会拉长、颜色只能从主题角色来且折射参数只有一处真源。

⑬ **三处底部导航共用一份实现，且跟随同一个开关**：上一版只有主界面用玻璃（实现就长在 `GlassNavigationBar` 里）。仓库页（5 Tab + ⋮ 手柄）与个人页（3 Tab + ⋮ 手柄）接入时，如果再抄两遍，意味着「两档模糊 / 折射参数 / 透镜拉长 / API 降级」各写三份 —— 改一处观感要改三个文件，而且必然有两份会漏。所以抽出 `ui/navigation/GlassBar.kt`：**按槽位布局**（每个槽位固定 44dp，透镜位置直接由槽位序号算出，不需要测每一项坐标），`GlassNavigationBar` 收敛成薄包装（只把 `NavDestination` 翻译成 `GlassBarItem`）。行为一致性由**运行时开关**保证：三处都订阅 `GlassNavigationRuntime.enabled.collectAsState()`（不是各读各的 `SharedPreferences` —— 那样会重演 1.1.23 修过的「设置页刚改、返回没生效」），开关一动三处同时换栏。

⑭ **两处页面的特有约定各留了一份**：仓库页把「页面落在 ⋮ 菜单里时透镜落到手柄槽」写在 `GlassRepoBar`（PR / 提交 / 设置都从菜单进，不这么办那些页会「一个都不高亮」）；个人页把「整宽栏 / 玻璃胶囊」做成同一个组合函数的两种容器（`glass = true / false`），⋮ 手柄与 More 气泡抽成 `ProfileMoreHandle` **两种容器共用** —— 菜单项与气泡定位写两份迟早分家。

⑮ **修掉「自述文件那一块在闪」（1.2.3 装机现场）**：开了玻璃栏之后，壳子会把整页内容**每帧画两遍**（一遍上屏、一遍录进采样图层给栏当背景）。普通 Compose 内容画两遍是幂等的，无所谓；但 `WebView` 的画面来自 Chromium 的渲染 functor，**一帧只能被消费一次** —— 同一帧里画第二遍时拿到的是空的或上一帧，观感就是「自述文件那一块在闪」。修法是新增 `LiveBackdropGate`：正文 WebView 在挂载期间登记（`DisposableEffect` enter/exit），壳子据此**停掉录制**，并把采样层换成一个画主题底色的**静止底**（`rememberCanvasBackdrop`）—— 栏仍然拿到 `drawBackdrop` 的全部材质（边缘高光、投影、圆角折射、模糊），只是身后不再透出正文；切走 Tab / 离开仓库页时活采样自动回来。这条是**结构性**的（谁用 `ReadmeWebView` 谁被覆盖），不维护「哪些页面有 WebView」的名单 —— 那种名单迟早会漏，而漏掉的表现就是闪。

⑯ **为什么不用 `setLayerType(LAYER_TYPE_HARDWARE)` 顶过去**（记一笔，免得下次又想到它）：给 WebView 加硬件层是「重复绘制」类闪烁的常见解法，但正文 WebView 的高度等于整篇内容高度（`MAX_README_HEIGHT` 允许到 **20 万 dp**），远超 GPU 纹理上限，硬件层会整块渲染不出来 —— 拿「闪」换「白」是更糟的交换。同理，「让壳子只录栏背后那一条」也做不到：上游的录制是**节点级**的，缩小节点救不了子视图被画两遍。

⑪ **边界**：采样只发生在悬浮形态与 API 31+；低版本与占位形态的行为不变。本轮**没有真机截图确认**观感（24dp / 2dp 两档、55% 底色、0.12 的选中色、阻尼 0.72 都是按「看得出是背景但读不出内容 / 看得出选中但别太抢」选的档位），也没有做逐帧性能基线 —— 悬浮形态每帧多一次整页离屏绘制，是否需要在滚动时降级（例如滚动中降半径或退化为纯色）要看真机数据再定。

### 1.2.2

**玻璃导航栏：删掉一条从没接上的模糊路径，并把玻璃颜色交回主题 —— 顺带解掉 `LAYER_TYPE_SOFTWARE` 的性能负担。**

① **`blurRadiusPx` 是个假开关**：`LiquidGlassSurface` 从 1.1.24 起带 `var blurRadiusPx` 与它的 setter 里的 `setRenderEffect(createBlurEffect(...))`，但全工程**没有任何调用点给它赋过值**（源码里只有定义本身命中）。而属性初始化写的是 backing field、不经过 setter —— 所以 `setRenderEffect` 一次都没执行过，运行时模糊半径恒为 0。删掉它，理由是留着比删掉更糟：它让人以为「模糊已经做了」。

② **它本来也做不出 backdrop blur**：`RenderEffect` 作用于**本 View 自己的渲染结果**，看不到身后的 Compose 内容。真正的背景模糊必须采样栏后面的页面像素，而今天 `NavigationShell` 是 `Column` 上下分行（内容区 + 导航槽位），**栏后面根本没有内容可采**。所以「给玻璃层加个模糊半径」这条路无论怎么调都是无效的。要做真玻璃，前置条件是布局改成「内容铺满 + 栏覆盖」，那会动到 `NavigationShell` 与三处调用点的内边距契约 —— **本版刻意不做**。

③ 不再强制 `LAYER_TYPE_SOFTWARE`：本 View 只画渐变与圆角描边，硬件管线完全够用；软件层只是把这一层的合成从 GPU 挪回 CPU，是这个「悬浮 + 半透明」表面上纯粹的负担。

④ **玻璃色组改为主题下发**：原先 `onDraw` 里写死一组 `Color.argb(172,255,255,255)` 之类的白/冷灰渐变，与 `ui/theme/` 的角色脱节 —— 同一个值叠在深色页面上就是一条亮带。现在新增 `LiquidGlassSurface.Tint`（上/中/下/底四段 + 顶部高光 + 上下描边，共 7 个已含 alpha 的 ARGB），由 `GlassNavigationBar` 从 `Primer.BackgroundSecondary` / `Primer.TextPrimary` 按 `LocalIsDarkTheme` 算好后经 `AndroidView.update` 下发；没有主题时的占位值是**全透明**，宁可少画一帧也不闪一帧白。

⑤ 钉子 `GlassNavigationSurfaceTest` 3 例：`LiquidGlassSurface` 不许再出现 `RenderEffect` / `blurRadiusPx` / `LAYER_TYPE_SOFTWARE`；`onDraw` 不许再写死 `Color.argb(`；`GlassNavigationBar` 必须把主题色真的接到玻璃层（`Primer.BackgroundSecondary` + `LocalIsDarkTheme` + `it.tint =`）—— 只钉「有个 Tint 类」挡不住「谁都没给它赋值」，那正是 ① 的翻版，所以「算」和「传」两端都钉。

⑥ **边界（这一版没有主张的部分）**：**玻璃观感本身没有变化主张**。本版只删无效路径、把颜色并回主题，不改栏的尺寸（104dp × 56dp）、圆角、按钮布局、开关行为与默认值；「玻璃质感不对」里属于布局契约的那一半（栏后面没有内容可透出、因此没有背景可模糊）留待后续版本，需要真机截图确认后再动。

### 1.2.1

**修复悬浮玻璃导航栏背景层撑满父布局的问题。**

`GlassNavigationBar` 的背景 `AndroidView` 原先使用 `fillMaxSize()`，会参与父级测量并把导航槽位撑满，导致玻璃背景与按钮层尺寸脱节。现在背景层按两个导航按钮、间距和内边距使用固定尺寸（104dp × 56dp），只承担视觉绘制，不再改变导航栏布局；已通过 `:app:compileDebugKotlin` 验证。

### 1.2.0

**接入 Android 16 通用实时更新下载通知，并补齐中文发布诊断。**

① 下载通知使用 AndroidX Core 1.17 的公开 `ProgressStyle` 与 promoted ongoing API；API 36 设备请求实时更新，低版本继续使用普通进度通知。

② 增加中文诊断日志，记录通知权限、渠道重要度、实时更新提升请求、系统允许状态、通知提升标志、提交失败和通知撤下；诊断状态去重并限制系统查询频率。

③ 增加通知构造与诊断状态测试，并修复液态玻璃导航栏在 AGP/Kotlin 编译中的 `matchParentSize` 无法解析问题。

### 1.1.24

**参考 DouyinLiquidGlass 的液态玻璃渲染管线，升级 Branchbase 悬浮导航栏表面。**

① 新增 `LiquidGlassSurface`，采用分层冷色渐变、顶部高光、渐隐亮边和 API 31+ 的 `RenderEffect` 增强，不引入 LSPosed/Xposed 或抖音专用注入逻辑。

② `GlassNavigationBar` 保留 Compose 按钮与导航语义，将视觉层与交互层分离，低版本退化为渐变、高光和描边。

③ `THIRD-PARTY-NOTICES.md` 登记 [SyntaxJester/DouyinLiquidGlass](https://github.com/SyntaxJester/DouyinLiquidGlass) 的 MIT 参考来源和实际移植边界。

### 1.1.23

**修复设置页悬浮玻璃导航栏开关不驱动主界面切换的问题。**

① 原实现只在主界面进入时读取一次 `SharedPreferences`，设置页点击后虽然写入了 `glass_navigation`，主界面却没有订阅运行时变化，因此返回后仍显示原导航栏。

② 新增 `GlassNavigationRuntime`，以进程内 `StateFlow` 收口持久化设置；`MainActivity` 启动时初始化，设置页通过 `set` 发布变化，`MainScreen` 通过 `collectAsState()` 订阅，在传统底栏和玻璃导航栏之间即时切换。

③ 保留默认关闭和重启恢复行为，避免升级后改变已有用户的导航体验。

### 1.1.22

**设置页补齐悬浮玻璃导航栏开关，并将偏好接入主界面导航切换。**

① 外观设置新增「悬浮玻璃导航栏」开关，默认关闭，升级后保持传统底部导航栏行为；开关状态写入集中管理的 `SettingsKeys.GLASS_NAVIGATION`。

② 主界面读取该偏好，在传统 `BranchbaseNavigationBar` 与 `GlassNavigationBar` 之间切换；玻璃导航栏使用现有主题化半透明表面与描边实现，不新增第三方依赖。

③ 增加中英文设置文案，并扩展 `SettingsSpecTest`，钉住设置键唯一声明和设置树接线。

### 1.1.21

**玻璃悬浮导航栏接入：统一承载槽、主题化半透明表面与第三方声明补齐。**

① `NavigationShell` 的导航栏槽位统一增加横向与纵向间距，为普通底栏、玻璃悬浮栏和气泡栏提供一致的承载边界，不改三处页面调用点与路由切换结构。

② `GlassNavigationBar` 改用主题色板的半透明 `BackgroundSecondary` 与 `Border` 描边，避免固定白色背景破坏深色主题；当前仍是 Compose 原生拟态玻璃，不引入新的运行时库。

③ `THIRD-PARTY-NOTICES.md` 增加玻璃导航栏实现声明，明确当前无新增第三方依赖；若未来接入真实 backdrop blur / RenderEffect 库，需按维护规则登记版本、许可证、上游与引入位置。

④ `.gitignore` 将本地一次性 `i18n-audit/` 输出目录加入黑名单，避免审计生成物再次进入版本状态。

### 1.1.20

**写「页面」的仪表不止一个 —— 前两个靠各自调用点点名排除，第三个没有位置，于是慢帧的注脚被仪表自己的日志顶掉。这一版把「谁算仪表」从调用点的私有约定做成集中登记。**

① 现象与判据（真机日志，不是推测）：慢帧与卡顿的页脚会附一句「页面「<最近一条 UI 类日志>」」，用来回答「刚才卡在哪一屏」。为核验接线临时插入第三个写 UI 类日志的仪表后，真机上读到的注脚变成 `慢帧 523.4ms（…） · 页面「接线探针｜组…`，汇总行的页面名同样被顶：`近 62s 慢帧 84 次（最慢 649.9ms，接线探针｜组件进入组合：ReadmeWebView｜…）`。同一日志文件内 `页面「接线探针` 命中 **12** 次 —— 该时间窗内的慢帧注脚**全部**失效，不是偶发。

② 根因：`LogManager.lastUiMessage(excludeTag)` 取的是缓冲里「最近一条 `UI_RENDER` 类日志」，所以任何写 UI 类日志的仪表都会顶替页面名。当时的排除名单只活在调用点：`FrameWatch.kt:176/184` 传 `FrameWatch.TAG`、`HangWatch.kt:131/139` 传 `MAIN_THREAD_LOG_TAG` —— 两处各自点名的私有约定；再多一个仪表，写调用点的人不会知道要在这里补一笔。

③ 修法：`Logging.kt` 新增 `instrumentTags`（`CopyOnWriteArraySet`）与 `LogManager.registerInstrumentTag(tag)`；`lastUiMessage` 在调用方点名的 `excludeTag` 之外，**再跳过所有登记过的仪表 tag**；仪表在自己的类初始化处登记自己。以后新增仪表是「自己声明一次」，而不是「记得去改别人的调用点」。

④ **刻意没有改成 `vararg excludeTags`**：`FrameWatch.kt:176/184`、`HangWatch.kt:131/139` 与源码级钉 `FrameWatchFormatTest.kt:86` 用的都是具名参数 `excludeTag = …`，换成可变参数要同时改调用形态和那条断言 —— 登记表是加法，不动既有约定。

⑤ 验证（真机闭环）：同一日志文件按时间窗切分后，修复前窗口 `页面「接线探针` **12** 次、修复后窗口 **0** 次；汇总行的页面名恢复成注入的启动标记 —— `近 63s 慢帧 71 次（最慢 535.0ms，启动 ■ 首帧已上屏（含建窗 1018.2ms））`。两包慢帧率（235/1298 → 171/1259）**不可直接对比**：走查路径相近不相同、都是 Debug 冷路径、没有控制变量，这一版只主张「注脚归位」，不主张性能变化。

⑥ 单测：全量 **125 suites / 1110 tests / 0 failures / 0 errors**；编译零新警告。

### 1.1.19

**用户圈出的那两处：不是折行（1.1.15 / 1.1.17 修过了），是「没折行也放不下」—— 动作标签的字形顶端被削掉 3px，在 360dp @ `fontScale` 1x 的默认设置下就看得见。**

① 先说证据是怎么来的：用户给的截图只有 360×792，肉眼分不清「3px 的差」是不是错觉，所以按像素扫了一遍（JDK `ImageIO` 手写的取像素小程序，无第三方依赖；手机端无障碍 / 设备通道都没开，拿不到新截图）。同一行取「纯墨高度」（亮于阈值的行数）：`附件`（标题）**10px** vs `+ 导入`（动作）**7px**；`更新内容`（标题）**10px** vs `预览` / `生成说明`（动作）**7px**。降低阈值差距缩小但方向不变（附件 13 / 导入 10、更新内容 15 / 生成说明 9），**底部行完全对齐、缺的全在顶部**。

② 结论：字形**顶部被裁掉**，不是被谁压暗。用户手绘的标注框确实带半透明红色填充（框内采样偏红：`(320,188)=(32,11,18)`，框外 `(250,300)=(12,17,23)` 偏蓝），但把阈值压到 30 差额还在，说明与压暗无关。

③ 根因：`ReleaseHeaderAction` 的标签是 11.5sp 中文，系统默认行距下内容高 ≈ **16.7dp**，加上下各 3dp 内边距 = **22.7dp**，而分组头是 `height(20.dp)` 的定高行 + `CenterVertically` —— 超出的 2.7dp 被行约束压掉，动作这个 `Row` 自己 `.clip(RoundedCornerShape(6.dp))` 过，于是连 12dp 图标一起被裁顶。**这是同一行的第三半**：1.1.15 解决「标题 / 计数折行」（高度翻倍）、1.1.17 解决「动作折行」（同样翻倍）、这一版解决「不折行也放不下」（高度只差 3dp，肉眼就是字被削了顶）。1.1.17 的 ④ 写「1x 下看不出变化」—— 那说的是**水平**方向（动作拿得到固有宽度、折不了行）；**垂直**方向在 1x 下就已经在切字，所以用户这一版能直接圈出来。

④ 修法：分组头 `height(20.dp)` → `heightIn(min = 20.dp)`（允许长高，不许切字）；动作标签显式 `lineHeight = 14.sp`、上下内边距 3dp → 2dp（内容 14 + 4 = 18dp ≤ 20dp，`fontScale` 1x 下分组头的视觉高度一个像素都不变）。

⑤ 钉子 `ReleaseHeaderLayoutTest` 改造 +1 例：原来那条断言的是**存在** `height(20.dp)`，现在反过来钉「必须是 `heightIn(min = 20.dp)`、且不许再出现 `height(20.dp)`」（旧断言会把这一版修回来的缺陷钉死）；新增那例**真的算预算** —— 从函数体里抓 `lineHeight` 与 `vertical` 两个数字，算「行高 + 2×内边距 ≤ 20dp」。只钉字符串挡不住「下次谁把内边距加回去」。

⑥ **顺带落地用户问的「分支那个标记」**：行尾那枚 chip 以前只是把仓库默认分支显示出来（只读），图标借的是 Material 的 `AccountTree` 占位。现在新建发布时它是**按钮**：点开底部分支列表（`ReleaseBranchPickerSheet`），选中写回 `target`，于是 `target_commitish` 与「生成说明」的基准提交一起变。列表与「分支管理 / 对比 / 同步」三页**同源同缓存**（`RustBridge.listBranches` + `PageCache.branchListKey(owner, repo)`，先直出再回源；`parseBranchNames` 由 `private` 提为 `internal` 复用），点开通常同帧就有内容。编辑已有发布时仍传 `onBranch = null`：`PATCH /releases` 不接受 `target_commitish`，给一个点得动、点完不变的东西比不给更糟。

⑦ 图标换成设计稿那一枚：`design/release-redesign/app.js` 的 `ICONS.branch`（16 网格、1.5 描边、半径 1.7 的两个圆环节点 + 一条竖直连线 + 一条 2.4 圆角支线）逐点照抄进 `ReleaseIcons.kt` 的 `ReleaseBranchIcon`，描边色走 tint。钉子 `ReleaseBranchTargetTest` 4 例：chip 只在 `onBranch != null` 时挂 `clickable` / 不许再出现 `AccountTree` / **图标几何与设计稿双向一致**（设计稿改了而实现没跟上也会红）/ 分支列表必须复用同一接口与缓存键。触控区用 `fillMaxHeight()` 撑到整行 40dp，**不用 vertical padding** —— 定高父行会把「行盒 + 内边距」压回去，那就等于在这枚 chip 上重犯 ③。

⑧ 单测：全量 **125 suites / 1110 tests / 0 failures / 0 errors**（1.1.18 是 124 / 1105）；i18n 100%。

### 1.1.18

**「草稿莫名其妙的自动保存」与「持有者判定为什么那么慢」—— 两个都不是崩溃，是取数与反馈的时机问题。**

① **草稿自动保存**（`ReleaseScreens.kt`）：功能本身没问题，两个「莫名」都来自实现细节 ——
(a) `LaunchedEffect(tag, name, body, target, type, makeLatest, attachments)` **首次组合就会跑**
（它是「键变了就重启」，不是「检测到变更」），所以进编辑页什么都不动、900ms 后照样落盘一次并弹
「草稿已自动保存」；附件状态变化也会反复重启这个倒计时；(b) `savedHint` 只在保存成功那一行被赋值，
**赋值之后再没人清**，于是提示一直挂在「更新内容」上方。修法：留一份「上次落盘的内容指纹」，
只有这次与上次真的不同才提示（保存照旧静默执行 —— 退出再回来不丢是这个功能的全部意义），
并让提示 2.5 秒后自己消失。钉子 `ReleaseDraftAutosaveTest`（3 例：自动保存不许被删 /
进页面没动过就不提示 / 提示会自己消失）。

② **写权限（= 「这个仓库是不是我的」）判定慢**：规则本身零网络（`repoRelationOf`：owner 与本地
登录名一比即出，`permissions.push` 只用来补协同身份），慢的是它的**输入**。发布 Tab 原来是一条串行
链：`L1 直出列表 → GET /releases → GET /releases/latest →（必要时）逐条 GET /releases/{id} 补 assets
→ GET /repos/{owner}/{repo}` —— 写权限排在**最后一步**，而列表有缓存同帧就显示，「+ 新建发布」
却还要再多等 2~4 次串行往返。同一份仓库信息，仓库页刚写进 `PreloadStore` 的 `TYPE_INFO` 缓存。
修法：先 `getStale` 直出（命中就同帧定形）＋ 网络那次 `async` 与列表并行（回来覆盖并顺手写回缓存）。
仓库页那侧同理：两个请求本来就 `async` 并行，但**落地**是顺序 `await`（先分支列表、再仓库信息），
分支慢时写权限白等一次往返 —— 改成分支列表进自己的 `launch` 落地，各等各的。
钉子 `ReleasePermissionFastPathTest`（3 例）＋ `RepoOverviewLoadTest` 新增
`写权限的落地不许排在分支列表后面`（教训：断言要盯嵌套结构，源码文本顺序 ≠ 执行顺序）。

③ 单测：全量 **124 suites / 1105 tests / 0 failures / 0 errors**（1.1.17 是 122 / 1098）；i18n 100%。

### 1.1.17

**分组头定高行里缺陷的另一半：右侧动作的标签也不许折行 —— 文字侧（1.1.15）修过了，动作侧一直漏着。**

① 起因：用户确认 1.1.16 装机后不再闪退（「实锤是 UI 挤占溢出的问题，这一版重新核对运算，大部分修复之后就没有闪退」），并圈出「更新内容」分组头那一行。逐处复核后，这一行的文字侧（标题 + 计数）在 1.1.15 已单行化，**但右侧动作 `ReleaseHeaderAction` 的标签还是裸 `Text`**。

② 为什么它也会叠：动作是外层 Row 的**非加权**子项，正常情况下「先量到固有宽度」不会折行；可一旦动作自己就比这一行宽（长标签 + 大字体，例如 `fontScale` 2.0 下的「生成说明」），Row 给它的约束就会小于文字固有宽度 —— 默认 `softWrap = true` 会把它**折成两行**（约 30dp），而它住在 `height(20.dp)` 的定高行里、`verticalAlignment = CenterVertically`，于是上下各溢出约 5dp，画到相邻发丝线 / 下一个分组上（Compose 不裁剪溢出子项）。与 1.1.15 的计数折行是**同一个缺陷的两半**。

③ 修法：`ReleaseHeaderAction` 的标签加 `maxLines = 1` + `overflow = TextOverflow.Ellipsis` —— 宁可收省略号，不许换行（覆盖动作：「存储位置 / 导入 / 预览 / 生成说明 / 生成中 / 全部保留 / 丢弃生成行」）。钉子 `ReleaseHeaderLayoutTest` +1 例（`右侧动作的标签也必须单行`；与已有 3 例同一源码级套路：取 `ReleaseHeaderAction` 函数体，数 `Text(` 与 `maxLines = 1` / `overflow = TextOverflow.Ellipsis` 必须一一对应 —— `Primer.TextTertiary` 这类标识符不会被 `\bText\s*\(` 误匹配）。

④ 边界要说清楚：在用户当前的 360dp @ `fontScale` 1x 下，这一行**看起来不会有任何变化**（动作本就拿得到固有宽度、在 14dp 内边距处收尾）；这一版修的是「换台设备 / 调大字体就会露出来」的溢出路径，不是肉眼可见的错位。

### 1.1.16

**闪退查明并修好：`TextLayoutResult.getLineTop(lineCount)` 越界 —— 「更新内容」编辑器取最后一条逻辑行的底边时用了越界下标，打开发布编辑页必崩。**

① 证据：用户装上 1.1.14（`1.1.14-20260927-1103-unknown-Beta`，versionCode 220）后复现，日志包里**1.1.12 拿不到的那条栈终于有了**（`闪退` 通道，两段同一签名：`11:08:07.982` 与 `11:19:09.696`）：

```
java.lang.IllegalArgumentException: lineIndex(1) is out of bounds [0, 1)
	at androidx.compose.ui.text.MultiParagraph.requireLineIndexInRange(MultiParagraph.kt:1277)
	at androidx.compose.ui.text.MultiParagraph.getLineTop(MultiParagraph.kt:886)
	at androidx.compose.ui.text.TextLayoutResult.getLineTop(TextLayoutResult.kt:394)
	at com.branchbase.ui.repository.ReleaseNotesEditorKt.lineHeightOf(ReleaseNotesEditor.kt:274)
	at com.branchbase.ui.repository.ReleaseNotesEditorKt.ReleaseNotesEditor$lambda$10$1$0(ReleaseNotesEditor.kt:172)
	at androidx.compose.ui.draw.DrawBackgroundModifier.draw(DrawModifier.kt:126)
```

② 根因：`ReleaseNotesEditor.kt` 的 `lineHeightOf(offset, nextOffset)` 在「这是最后一条逻辑行」（`nextOffset == null`）时写的是 `getLineTop(lineCount)` 想取底边 —— 而 `TextLayoutResult` 的 `getLineTop` / `getLineBottom` 只接受 `0 until lineCount`，传 `lineCount` **必抛**。两个调用点都踩：行号槽每行的 `height = layout?.lineHeightOf(start, lineStarts.getOrNull(index + 1))`（最后一行 `nextOffset = null`），以及 `drawBehind` 里当前行 / 生成行的底色（`:166`、`:172`）。正文空时 `lineStarts = [0]`、`currentLine = 1`、`lineCount = 1` ⇒ 第一次画「当前行」底色就 `getLineTop(1)` 越界 —— 所以「点开仓库 → 发布页 → 点发布加号」**每次必崩**；前三次（1.1.10 / 1.1.11 / 1.1.12）的静默死亡与 `原因码 4` 都是同一件事，**与「UI 堆积 / OOM」无关**（退出时 RSS 228MB、堆上限 256MB，日志里没有 OOM 记录）。

③ 修法：新增 `internal fun lastLineIndex(lineCount: Int): Int = (lineCount - 1).coerceAtLeast(0)`，`lineHeightOf` 的最后一行分支改成 `getLineBottom(lastLineIndex(lineCount))`（纯函数、可单测）。钉子 `ReleaseNotesMarkingTest` +2 例：`最后一行下标不会越界`（1→0、0→0、3→2）与 `最后一条逻辑行的底边不许用 getLineTop 取`（源码级：全文件不许再出现 `getLineTop(lineCount)`、必须有 `getLineBottom(lastLineIndex(lineCount))`；注释里的反例靠过滤注释行排除）。

④ 取证链的收获：这一版验证了 1.1.12 / 1.1.13 / 1.1.14 三条通道的分工 —— `异常退出` 只给「原因码 4 = Java/Kotlin 未捕获异常」，`闪退` 直接给「崩在哪一行」。真机栈与结论写进 `docs/specs/exit-report-design.md` §6.6，几何下标的不变量写进 `docs/specs/screens-design.md`。

### 1.1.15

**发布页分组头不再重叠：定高 20dp 的一行里，文字永远不许折行 —— 用户报「渲染坐标导致 UI 重叠」后逐处核出来的唯一一处真会叠的地方。**

① 起因：用户（`m01300`）要求检查发布页代码，怀疑「部分代码的渲染坐标会导致 UI 重叠」。把发布页三屏（列表 / 详情 / 编辑）里**所有手算坐标**逐处核了一遍，只有三处：`ReleaseTypeRow` 的滑动胶囊 `offset`（`(maxWidth - gap*2)/3` 与 `weight(1f)` 的分配数学相等；`padding(2.dp)` 在 modifier 链最内 ⇒ `BoxWithConstraints.maxWidth` 已是轨道内部宽度）、`MiniSwitch` 的滑块 `offset(x = 16.dp)`（16+16=32 ≤ 34）、行号编辑器的槽高与 `drawBehind` 淡绿行（槽与正文共用 22sp 行高、同一 Row 顶边；`lineStartOffsets(\"\")` / `offset.coerceIn(...)` / `coerceAtLeast(0f)` 三处边界都安全）。**这三处都不算错。**

② 真会叠的是 `app/src/main/java/com/branchbase/ui/repository/ReleaseEditParts.kt` 的 `ReleaseGroupHeader`（「附件」与「更新内容」两个分组头）：原来是 `Text(title) ; Text(\"  ·  $counter\") ; Spacer(Modifier.weight(1f)) ; trailing()`。Row 给**非加权**子项的宽度是「剩余宽度」（逐个子项扣减），而计数是 `label_lines_chars`（「N 行 · M 字符」，随正文变长）——窄屏 / 大字体下它折成两行（约 28dp），却因为 `verticalAlignment = CenterVertically` 被塞进 `height(20.dp)` 的定高盒子：上下各溢出约 4dp，画到相邻发丝线与下一个分组上（Compose 不裁剪溢出子项）。

③ 修法：标题 + 计数包进 `Modifier.weight(1f)` 的**内层 Row**，两者都 `maxLines = 1` + `TextOverflow.Ellipsis`；外层只剩「吃掉剩余宽度的文字 Row + `trailing()`」。顺序是刻意的 —— 右侧动作是非加权子项，先量到固有宽度，剩下的宽度才给文字；放不下就收省略号，永远不会折行，动作也不会被顶出右边界。钉子 `ReleaseHeaderLayoutTest` 3 例，全是源码级（定高行里每个 `Text` 都必须带 `maxLines = 1` + Ellipsis；文字 Row 带 `weight(1f)` 且在 `trailing()` 之前；不许再出现 `Spacer(Modifier.weight(1f))` 顶开动作的写法 —— 注释里的反例靠「过滤注释行」排除）。

④ 与闪退的关系要写清楚：**重叠只是画出来的样子，不会让 Compose 崩**（崩的是组合 / 测量 / 布局期抛出的异常）。这一轮把发布页翻了一遍：没有嵌套惰性滚动（页脚那个 `Spacer(Modifier.weight(1f))` 在 `Row` 的水平轴上）、没有负尺寸、没有 `!!`（详情页 `html = html!!` 外面有 `if (html != null)` 守卫）、没有下标算术（`lineStartOffsets` / `lineOfOffset` / `lineHeightOf` 全部 `coerceIn`；`ReleaseDraftStore.load/save` 全包 `runCatching`）⇒ 发布页的**渲染代码里没有能解释那次必现闪退的抛出点**，栈仍然只能靠 1.1.14 的 `闪退` 通道拿。

### 1.1.14

**闪退现场得自己抓：1.1.12 的上报器确实逮住了闪退，但系统那份记录里没有栈 —— 于是在进程死之前，自己在崩溃线程上把栈写进日志。**

① 用户装上 1.1.12（`1.1.12-20260927-0948-unknown-Beta`，versionCode 218）后按 `点开仓库 → 发布页 → 点发布加号` 复现，两次闪退都被上报器记下了：`10:50:42.507 [本地] [异常退出] ERROR 上次异常退出：2026-09-27 10:50:39.207 · Java/Kotlin 未捕获异常（闪退）（原因码 4）` / `进程 com.branchbase pid 24282 · 退出时 前台（100） / RSS 228MB` / `系统描述 crash` / **`（系统没有留下栈：被 LMK 杀 / 被信号杀这类退出只有原因，没有调用栈）`**（第二次 `10:51:35.210` 同形）。**原因码 4 = Java/Kotlin 未捕获异常** ⇒ 不是 native abort、不是 LMK，范围缩到「Kotlin 抛了个没接住的异常」；但系统在这台 OnePlus / Android 16 上对 Java 崩溃不给 `getTraceInputStream()`（那是 dropbox 的 `crash` 记录，各家 ROM 保留策略不同；`ExitReport.kt` 的读栈路径已复核，代码没问题）——**有原因、没现场，等于修不了**。

② 新增 `app/src/main/java/com/branchbase/ui/log/CrashCapture.kt`：`install()`（`AtomicBoolean` 幂等）把 `Thread.setDefaultUncaughtExceptionHandler` 换成「先 `runCatching { record(thread.name, error) }`，再**链式转交** `previous?.uncaughtException(thread, error)`」——抓现场失败绝不能把崩溃变成另一种崩溃，转交也不能漏（漏了就等于顶掉系统自己的闪退处理）。`record()` 用 `error.printStackTrace(PrintWriter(StringWriter()))` 取栈（`Caused by` / `Suppressed` 链都在里面），上限 `STACK_MAX_LINES = 80`，超了末尾交代「余下 N 行没记」；写一条 **本地类目 / ERROR / tag `闪退`** 的日志，然后 `LogManager.flush(1_500ms)` **同步等落盘** —— 崩溃线程马上要被系统结束，异步队列很可能来不及。首行自解释（这份日志会离开设备）：`闪退 ▸ main 线程未捕获异常（进程即将被系统结束）` + `本进程现场（系统那份退出记录里可能没有栈）：` + 各层栈。

③ `LogManager.flush` 从无参改成 `flush(timeoutMs: Long = 300)`（默认值不变，只有崩溃现场传 1.5s）；装配点在 `BranchbaseApp.onCreate` 的 `LogManager.init(this)` **之后**（写盘线程已就绪；早于它的崩溃救不了）；`闪退` 登记进 `LOG_ANCHORS`，导出包 `report.md` 里有词可 grep。

④ 到这里是**三条互补通道**：`闪退` = 崩在哪一行（本进程现场，进程死之前）/ `异常退出` = 上一程为什么结束（原因码 + 系统 trace）/ `主线程` = 卡在哪一行。同一次 Java 闪退会留下前两条 —— 不是重复：系统那条还能区分被杀 / native，本进程这条才给栈。设计补记写进 `docs/specs/exit-report-design.md` §六（含那四行真机日志与四条边界：只覆盖 Java / 早于 `LogManager.init` 救不了 / 不含线程转储 / flush 只等 1.5s）；钉子 `CrashCaptureTest` 12 例。

### 1.1.13

**主线程卡顿守望：慢帧日志在「卡死」面前是瞎的 —— 补一条不依赖帧完成、也不需要 adb 的现场通道。**

① 两次闪退的日志尾部都是同一形态：`10:29:44.266 切换到「发布」` → `10:29:46.912 慢帧 105.6ms（…）· 页面「切换到「发布」」` → **中间 4.945 秒一条日志都没有** → `10:29:51.857 启动 ▸ 日志初始化`（另一次是 4.685 秒）。这 4.9 秒有两种解释、当时分不出来：① 主线程卡住 —— 那之后的那一帧永远画不完（`FrameWatch` 看不见）；② 进程在 46.912 之后**立刻**就死了，这 4.9 秒只是用户发现闪退后重新点开 App 的时间。**正因为分不出来，才要两条通道一起上**：卡住 → `HangWatch`（≥2s 留下主线程栈）；已经死掉 → 异常退出上报（原因码 + 系统 trace）。而 `FrameWatch` 的数据源（`addOnFrameMetricsAvailableListener`）**一帧画完了才有回调** —— 在解释①下它天然是瞎的。

② 新增 `app/src/main/java/com/branchbase/ui/log/HangWatch.kt`：后台守护线程 `bb-main-watch` 每秒往主线程 `Handler` 投一枚探针，并带 `BLOCK_MS = 2000ms` 超时等回音。卡住时**从守望线程**（主线程正卡着）写下 `主线程卡住 ≥Nms · 页面「…」` + `主线程栈 N 层：`（`Looper.getMainLooper().thread.stackTrace` 现取）；恢复后补一条 `主线程恢复：约卡了 Nms 后继续`，把下界补成真实时长。写盘走 `LogManager` 的异步队列（`FileAppender` 自己的线程），所以**主线程一直卡到被系统杀掉，这几行也已经落在磁盘上** —— 那 4.9 秒空白里缺的正是它。

③ 纯函数与限流：`shouldReport`（距上次 ≥ 10s，**或这一次测到的下界比上次更长** —— 卡得更久不能被限流吞掉，否则日志会留下「只卡了 2 秒」的假象）、`hangMessage`（栈取不到时给一句解释而不是留白；超 40 层末尾交代「余下 K 层没记」）、`recoveredMessage`、`trimStack`。类目刻意用「本地」、级别 WARN：**不能进 UI 类**，否则它会变成 `LogManager.lastUiMessage` 的「页面」注脚，把慢帧归因带偏；`主线程` 登记进 `LOG_ANCHORS`，导出包 `report.md` 里有词可 grep。

④ 挂载点在 `MainActivity` 启动路径里 `FrameWatch.install(this)` 之后（同一段：先有帧数据，再有卡死现场）；**不设开关**（它只在已经出问题时才输出，属于诊断地基而不是可选项 —— 出事那天用户不会先想起去设置里打开它）。设计稿 `docs/specs/hang-watch-design.md`；钉子 `HangWatchTest` 13 例（正文要素 / 必须写明「≥是下界」/ 栈截断与边界 / 限流三向 / 恢复 / 每行带表头 / 源码级接线）。与 1.1.12 的异常退出上报**互补**：一个给现场（卡在哪一行），一个给结论（原因码 + 系统留下的 trace）。

### 1.1.12

**「莫名其妙的闪退」查不出原因 —— 因为 App 从来没记过自己是怎么死的。补上「异常退出上报」：启动时向系统读回上一程的退出记录（原因 / 时间 / 进程与内存 / 系统留下的栈），进 `branchbase.log` 与导出包。**

① 2026-09-27 早上用户反馈闪退并导出日志包（`branchbase-logs-20260927-091250.zip`，1.1.10 / `1a9fad3`）：
包内 39 条日志、`ERROR 0`、`WARN 0`，但原始日志最后一条是 `09:12:24.205 [网络] [缓存] DEBUG L1 直出（含过期）repo-list:releases:SunsetRNE/Branchbase-Android`（前一条是 `09:12:24.179 切换到「发布」`），
下一条已经是 `09:12:28.890 [UI] [启动] INFO 启动 ▸ 日志初始化` —— 中间 **4.685 秒**进程直接没了、一个字都没留。
查清了为什么留不下：被 `SIGKILL`（LMK / 系统杀）时 Java 层没机会执行任何代码；未捕获异常与新装的
native 崩溃也都没人接（App **从未安装** `Thread.setDefaultUncaughtExceptionHandler`，也没有 native 信号处理器）；
ANR 只会进系统那份 traces。取证通道同样不给力：容器里拿不到 logcat / tombstone（设备 shell 通道未授权），
用户也不可能为偶发闪退去抓 bugreport。**结论：唯一的活路是事后问系统。**
（顺带确认这次闪退**不是本仓库当天的面包屑改动引入的**：崩溃的包是 1.1.10 / `1a9fad3`，面包屑提交 `3f9262c` 是 1.1.11、当时还没装到用户机器上。）

② 用 `ActivityManager.getHistoricalProcessExitReasons(pkg, 0, n)`（API 30+，minSdk 24 所以运行时守卫）
读回系统在进程死亡时就写好的记录，落成新文件 `app/src/main/java/com/branchbase/ui/log/ExitReport.kt`
（`ExitWatch.report(context)` 插在 `BranchbaseApp.onCreate` 的 `LogManager.init(this)` 之后 —— 写盘线程已就绪，
是启动路径上唯一稳定早于业务代码的插入点）。三层设计：
- **抄字段**：`ApplicationExitInfo` 是 final 类、单测里造不出来，先抄成纯数据类
  `ExitFacts(timestampMs, reason, importance, pid, processName, description, pssKb, rssKb, trace)`；
  `pss`/`rss` 单位是 **kB**（AOSP 注释原话「in kB」，打印时才换算 MB）。
- **纯函数**（可脱离真机钉死）：`exitReasonLabel(reason)` 把原因码 `0..16` 翻成人话（数值对着
  `platforms/android-35/android.jar` 的 `javap -constants android.app.ApplicationExitInfo` 核过；
  表外落「未知原因码 N」，不崩也不装懂）；`isAbnormalExit(reason)` 排掉 `1` 自己退出、`8` 权限变更、
  `10` 用户划掉、`11` 被强制停止、`12` 依赖被卸载、`14` 被冻结、`15`/`16` 包状态与装新包；
  `exitImportanceLabel(importance)` 说明「在什么处境下被杀的」；`decodeExitTrace` / `printableRuns`
  处理栈；`exitTraceLines` 与 `exitReportMessage` 造正文。
- **去重与回溯**：`pickExitFacts(facts, reportedUpto, limit = 3)` 报**所有**比上次报过的时间戳新的异常退出，
  **刻意不是「只报最新一条」** —— 用户装上新包时旧进程会以 `REASON_PACKAGE_UPDATED(16)` 结束，它才是最新一条，
  只报最新一条会**悄无声息地丢掉真正的闪退**（而且看起来功能还在工作）。「报到哪一刻了」记在**独立的** prefs
  （`log_runtime` / `exit_reported_upto`）里：它是运行时状态不是设置项，塞进 `branchbase` 命名空间会污染
  「设置键只在 `SettingsKeys.kt` 里声明」这条规矩；标记推到「现在」而不是「最后一条记录的时间」，
  这次启动之前的退出都已处理、之后的退出必然带更大时间戳，不会被吞掉。
- **栈的三种形态**：文本（Java 崩溃栈 / ANR traces）直接按 UTF-8 读；API 31+ 的 `REASON_CRASH_NATIVE`
  给的是 **protobuf tombstone**（序列化地址丢进日志就是乱码），检测到 NUL 就改抽 ASCII 可打印串
  （`signal 11 (SIGSEGV)`、崩溃地址、`backtrace:` 后面的符号本来就在可打印段里）；系统也可能压根没留
  （trace 在另一个全局环形缓冲里，会被别家的崩溃覆盖）—— 那时正文明说「系统没有留下栈」，
  而不是让读者以为「这次没崩溃」。三道截断：读文件 64KB、栈 60 行、8000 字，丢掉的量在末尾交代
  （`…（还有 40 行没记：只留前 60 行 / 8000 字）`）。
- 两条刻意的选择：类别用 **`本地`** 而不是 `UI`（`LogManager.lastUiMessage` 拿 UI 类当慢帧的「页面」注脚，
  一条异常退出混进去会让慢帧归因走偏）、级别用 **`ERROR`**（导出的 `report.md` 会统计出「ERROR 1」，
  用户一眼看出这次导出里有事故）；`EXIT_LOG_TAG = "异常退出"` 登记进 `LOG_ANCHORS`，`report.md` 的锚点表
  自动带上它，收到日志的人 grep `异常退出` 即可。

③ 多行正文撞上了「一行一条日志」的格式契约（导出包读法、用户 `grep 慢帧` / `grep [网络]` 全建立在
「每行都以 `HH:mm:ss.SSS [类] [tag] 级别` 开头」上），于是新增 `Logging.kt` 的 `logFileLines(e)`（`:228`，
逐行补表头）并把原先**三处各拼一遍**的行格式收敛成一处真源：写盘（`FileAppender`，`:395`）、
界面点行复制 / RAW 搜索 / 全量复制（`LogScreen.logLine`，现在就是 `logFileLines(e).joinToString("\n")`）、
导出兜底（`LogExporter.currentLogText`）。「点行复制的内容 = `branchbase.log` 的行格式」这条验收项
从此逐字节一致。时间格式也一并收敛为 `Logging.kt` 的 `formatLogTime`（`:215`），`LogScreen.formatTime`
改为委托（`LogScreen.kt` 里原先那份 `DateTimeFormatter` 与三个 `java.time` import 一并删掉）。

④ 新增 `docs/specs/exit-report-design.md`（起因与三行铁证、五档方案对比为何选 `ApplicationExitInfo`、
字段表、原因码表、异常判定、回溯与去重的理由、栈的三种形态与三道截断、格式契约收敛表、插入点与类别选择、
五条已知边界）与 `ExitReportTest` 24 例（`app/src/test/java/com/branchbase/ui/log/ExitReportTest.kt`）：
原因码映射与未知码、异常判定两向、`pickExitFacts` 四例（**装新包杀旧进程不挤掉真闪退** / 上限取最近 3 条 /
全报过就不报）、栈的四种形态与两种截断（含「太短的可打印碎片丢掉」）、正文要素齐全、
**行格式（正文几行文件里就几行、且每行都带表头，`logLine` 与 `logFileLines` 逐字节一致）**、
以及源码级接线（锚点登记 / 独立 prefs 且不碰 `SettingsKeys`（断言前先剥注释，否则把坑写在注释里会变成假红）/
标记必须推进 / API 30 守卫 / 旧的单行拼法已删 / `ExitWatch.report(this)` 在 `LogManager.init(this)` 之后）。
全量 119 suites / 1067 tests 全绿；本版**没有新增字符串键**（正文里的中文都进日志，不进资源表），
i18n 覆盖率仍 100%。**真机未验证**：容器里装不上包、也读不到 logcat / tombstone，
「真的拿到闪退栈」只能靠用户装上这一版后复现（见 `exit-report-design.md` §五：出事后先导出日志包，
卸载重装会连系统那份退出历史一起清掉）。

### 1.1.11

**代码页的路径显示面板（面包屑）返工：根 = `/`，路径长时整层折行、折行处挂 `…` 接着往下排 —— 原先把 `owner/repo` 也画进去，长仓库名把目录链挤出屏幕；路径一长 `Row` 又把目录名压成竖排。**

① 面包屑原先从 `"$owner/$repo"` 起画（旧签名 `BreadcrumbBar(owner, repo, path, onNavigate)`），
仓库名一长（真机上的 `SunsetRNE/Branchbase-Android`）整行几乎被它占满，真正要看的目录链反而看不见。
仓库名在仓库页顶栏已经写着，这一行只该画目录链 —— 现在**默认显示 `/`**（仓库根），点进任意文件夹只长成
`/` → `/app` → `/app/src`。拆层抽成纯函数 `breadcrumbLayers(path)`（`RepositoryModels.kt:501`），返回
`List<CrumbLayer>`，每枚 `Crumb(label, target, current)`（`RepositoryModels.kt:487`）：`target = null` 表示
分隔符不可点，其余每段点回自己那一级（`segs.take(i + 1).joinToString("/")`），最后一段是「当前目录」——
主色加粗，其余链接蓝。**第 0 层刻意把根 `/` 与第一段目录名绑成一层**：根那个 `/` 就是二者之间唯一的分隔符，
拆成两层的话折行后第二行会以 `app` 开头，看起来像丢了斜杠；第 k（k≥1）层则是「`/` + 第 k+1 段」。

② 路径一长就露第二个问题：`Row` 不换行也**不报错**，只是把每个 `Text` 压成最窄的一列，于是
`Branchbase` 竖着排成 `bra`/`nch`/`bas`/`e`（用户 2026-09-27 第二张截图）。改成 `Layout` 自己量、自己摆
（`CrumbFlow`，`RepositoryListScreens.kt:474`），**整层**折行 —— 一层（`/` + 段名）要么一起上屏、
要么一起换行；折行处行尾挂一枚 `…`，下一行从被挪走的那层接着显示。没用 `FlowRow` 的原因是它
能换行、但**没法在被挪上去的那层之前补一枚 `…`**，「上一行还剩着、这是接着排的」就看不出来了。
哪层落在第几行仍交给纯函数 `wrapCrumbs(layerWidths, ellipsisWidth, maxWidth)`（`RepositoryModels.kt:528`）：
贪心装层，`…` 的宽度**参与**装填判断（不参与的话要么把它挤出屏幕、要么反过来把它裁掉）；每行至少装一层
（一层就比整行宽时让它独占、由 `TextOverflow.Ellipsis` 裁切，否则会退化成死循环）；
每枚目录名的 `Text` 都 `maxLines = 1` —— 这是「不再竖排」那条结论的执法者。`…` 是符号不是文案，
中英共用一处、不进资源表（i18n 覆盖率仍 100%）。
**折行的 `…` 是每个可能的折行点各备一枚**（`breaks = layers.size - 1` 枚，用不到的不摆、不上屏、不进读屏）：
Compose 的 `Placeable` 身上只有一个摆放位置，摆第二次是把它从上一行挪走，共用一枚的话多行折行时
就只有最后一行还留着 `…`、前面几行空一块。折行方案到「摆哪些子项、行尾用哪枚 `…`」的翻译也抽成
纯函数 `crumbRows(layerCounts, lines)`（`RepositoryModels.kt:568`，返回 `CrumbRow(children, ellipsisSlot)`，
`RepositoryModels.kt:556`）—— 于是「每个子项恰好摆一次、每个位子至多用一次、`…` 的计数不跨行重复」
这几条都能脱离真机钉死；`CrumbFlow` 里不再自己数位子（源码级钉子禁止它出现 `slot++`）。
同一层的框架细节：一整层就比整行宽时，行尾已经由 `TextOverflow.Ellipsis` 自己裁出一枚「…」，
这时不再叠一枚（否则叠字且必然溢到屏幕右侧）。

③ 新增 `BreadcrumbPathTest` 18 例（`app/src/test/java/com/branchbase/ui/repository/BreadcrumbPathTest.kt`）：
拆层（根只画 `/`、逐段展开且**不再背仓库全名**、每层 target/current、根与第一段同层、含空格与中文的
目录名不被拆开）+ 折行（装得下不折行且不挂 `…`、装不下整层挪行且行尾挂 `…`、多种行宽扫一遍保证
区间首尾相接 / 无空行 / 最后一行不挂 `…` / 断行位置既不早也不晚 / 超长单层独占一行 /
行尾 `…` 的个数不会超过备下的位子）+ 落位表（多种行宽扫一遍：子项按层顺序不重不漏地摆一遍、
续行依次取位子且最后一行不留 `…`、位子不复用、单层时连位子都没有）+ 源码接线
（`BreadcrumbBar` 只收 `path`、不再收 `owner`/`repo`、折行经 `wrapCrumbs`、落位经 `crumbRows`、
`CrumbFlow` 里 `maxLines = 1`、折行点各备一枚「…」且一枚只摆一次、位子计数只许待在纯函数里）。

### 1.1.10

**个人页「热门仓库」右侧的「自定义置顶」是死链仿写，本版删掉 —— 那个位置点下去从来没有反应。**

① 它仿的是 GitHub 网页端「Customize your pins」，但本 App 里**没有**对应的管理页：那一格显示的是
GitHub 服务端返回的置顶项（`pinnedRepos`），本 App 既不能改置顶、也没有第二处入口。它由
`ProfileScreen.kt` 的 `SectionTitle(stringResource(R.string.label_popular_repos),
stringResource(R.string.label_custom_pins))` 画成 —— `SectionTitle` 的 `sub` 只是一段 `Primer.Blue500`
的 12sp 文字，**没有 `clickable`**，颜色却按链接来，于是它看起来像个按钮、点下去什么都不发生。
界面里「长得像能点、点了没反应」比不放更坏：用户会先怀疑是自己没点准，再去怀疑 App 坏了。

② **真正能置顶的地方是首页「常用仓库」**（1.1.8 长按标题进 `FrequentReposScreen`，1.1.9 换过数据源），
那边有完整的 `SectionHeader` + `onAction` / `onLongClick` 接线。本版不把那条路搬到个人页：个人页的
这一格是**别人的**仓库（含协作 / 组织仓库），而首页那 5 格是「我能用的仓库」，两者的候选集不同，
共用一个管理页会把两套语义搅在一起。

③ 删的是引用 + 资源，不是功能：`SectionTitle` 回到单参数调用；`label_custom_pins`
（`values/strings.xml` / `values-en/strings.xml`）与 `tools/i18n/strings.tsv` 里对应那行**随唯一引用
一起删除** —— 留着就是孤儿键，`check-i18n.py` 的键集合比对虽然不报，但下次谁改 `label_custom_pins`
都不会有任何一处界面跟着变。`SectionTitle` 的 `sub` 参数本身保留：`label_by_contribution_calendar`
（动态概览）与 `label_past_90_days`（活动热力）两处还在用它做**说明文字**（那两处是陈述，不是按钮）。

### 1.1.9

**首页「常用仓库」：置顶过只放常用仓库（候选＝自有 · 协作 · 组织与团队仓库），没置顶过回落收藏（星标）仓库最近 5 个；私有 / 复刻加徽标。**

① **默认态仍是收藏仓库的最近 5 个**：没置顶过时这一栏取
`/user/starred?per_page=100&sort=created&direction=desc`（常量 `STARRED_RECENT_PATH`），
服务端按最近星标倒序。「最近 5 个」这个语义完全落在顺序上，所以 `sort` / `direction` 显式写出、
不靠默认值；缓存键刻意**沿用 1.1.8 的 `starred_repos`** —— 升级上来的用户本地已经有这份缓存，
首帧就能渲染出和以前一样的 5 个仓库，而不是先闪一下空态。
进管理页把置顶**全部取消** = 回到这个默认态（用户原话：「若设置常用仓库，则不显示收藏仓库，
只显示常用仓库，除非取消所有常用仓库的选择」）——「清空」不是空态，而是还原默认。

② **置顶过 → 只显示常用仓库**：候选集换成
`/user/repos?per_page=100&affiliation=owner,collaborator,organization_member&sort=pushed&direction=desc`
（常量 `MY_REPOS_PATH`，`ui/home/FrequentRepoStore.kt`）：`owner` = 账号自身持有，
`collaborator` = 被邀请协作、对仓库拥有权限，`organization_member` = 所属组织（含团队授权）里的
仓库。三个值**显式写出** —— GitHub 的默认值恰好就是这三个，靠默认值过日子的话，默认一变用户的
候选集就会静默变少，而且没有任何报错。`sort=pushed` **必须留在服务端**：`per_page=100` 只取
第一页，改成客户端排序就退化成「先按仓库名取一页、再把这一页排序」，名字靠后的活跃仓库进不了
这一页，首页那 5 个会挑错人。

③ 两个源、两套键，选谁只看「有没有置顶」（纯函数 `FrequentRepoSource.pathFor` / `cacheKeyFor`，
`ui/home/FrequentRepoStore.kt`）：`my_repos`（置顶态）与 `starred_repos`（默认态）。
共用一键会让切源后的第一帧拿另一份 JSON 渲染（都是「闪一下又变」，且顺序来源都不对）。
1.1.9 开发途中曾把键统一改成 `my_repos`，本版按①又请回 `starred_repos`。
同包重命名沿用：`parseStarredRepos` → `parseRepoList`、`StarredRepo` → `RepoSummary`，
空态文案 `state_no_starred_repos` → `state_no_my_repos`（「暂无可用的仓库」/ `No repositories available`），
并新增 `state_no_starred_repos`（「暂无星标仓库」/ `No starred repositories yet`）作为默认态的空态
—— 是哪个源空了就说哪个源的话。`FrequentRepoRules` 里「键不存在 / 空数组 / 数组非空」的规则收敛成
一条：前两者都回落该数据源自己的顺序取前 5（`visibleOnHome` 的判据从 `selection == null` 改成
`isNullOrEmpty()`），置顶顺序规则与 1.1.8 完全一致。

④ **私有 / 复刻徽标**：仓库名右侧的描边小标签（`RepoBadges`，`ui/home/HomeScreen.kt`，
首页卡片与管理页列表行共用）。候选集里混着组织仓库、别人的协作仓库与复刻，用户需要一眼看出
「这条链接谁能打开」「最近推送是不是上游的」。样式是「1dp `Primer.Border` 描边 + 10sp 次级文字」
而不是彩底：私有 / 复刻是仓库的**属性**不是状态，彩底会和真正表示状态的色块（成功 / 警告 /
危险 / 选中蓝）抢读法。`RepoSummary` 因此长出 `isPrivate` / `isFork`（`optBoolean`，缺字段即不亮，
不参与任何判断）。

⑤ 标题图标 `Icons.Filled.Star` → `Icons.Filled.Folder`：这一栏现在有两种来源（默认态是收藏仓库、
置顶态是「我能用的仓库」），Star 只在默认态说得通、置顶态就是错的，所以用被整个 App 当作「仓库」
的既有图标（个人页「仓库」tab、仓库列表页同款）。栏目标题「常用仓库」不变 —— 用户视角这一栏
还是「常用仓库」，只是里面放的东西换了。

⑥ **不重建 Rust 层**：`getMyRepos`（`core/src/api/github.rs`）的路径写死为
`/user/repos?per_page=100`（GitHub 默认按仓库名升序），改它需要 NDK + 交叉编译
openssl/libgit2 重出 `libbranchbase_core.so`；本版改走既有的通用桥
`RustBridge.getJson(host, token, path)`（首页「最近活动」早就在用它）。副作用：这一栏的请求
现在会进 `ApiEvidence`（与「最近活动」一致）。

⑦ 钉子：新增 `MyReposSourceTest` 6 例（三类 `affiliation` 显式写出 / 排序在服务端 /
未置顶读收藏、置顶读我能用的仓库且两键不同 / 收藏按最近星标取一页 / 私有与复刻可解析 /
坏 JSON 与缺 private-fork 字段分别退化成空候选集与不亮的徽标）；
`FrequentRepoRulesTest` 8 例（其中「空选择是空态」改成「取消全部置顶后回到默认态」，
「取消星标被过滤」现在的含义是「失去访问权限被过滤」）。

### 1.1.8

**首页「常用仓库」可自定义置顶：长按标题进选择页，选中态由边框颜色表达；选择按账号只存本地。**

① 首页那 5 格原先是「星标接口顺序的前 5 个」，用户没有任何办法改变它 —— 星标一多，最常用的
那个仓库可能永远排在 6 名开外。现在长按「常用仓库」标题（或点右上角管理图标 `Icons.Filled.Tune`）
进 `FrequentReposScreen`：点一条即置顶到首页，**顺序就是点选先后**，最多 5 个；选满后再点第 6 个
给 Toast 说明原因（静默无反应在真机上看起来就是「点击坏了」）。长按**只挂标题行**：卡片区留给
将来的长按快捷操作，现在占掉就是两者手势打架。`SectionHeader` 因此长出
`onAction` / `actionIcon` / `actionLabel` / `onLongClick` 四个参数。

② 选中态按需求「用边框颜色表示」：未选中 1dp `Primer.Border`、选中 1.5dp `Primer.Blue500` +
6% 蓝底 + 右侧对勾。三者同时变，是因为**只靠边框颜色**区分时色弱用户和强光下的屏幕都读不出来
（沿用 `NotificationScreen` 多选行的叠法）；整行 `selectable(role = Role.Checkbox)` 让读屏念
「已选中 / 未选中」，比「一个带边框的按钮」准确。

③ 存储的三种语义（`FrequentRepoStore`，键 `home_frequent_repos`，**按账号分桶**
`{"<login>": ["owner/repo", …]}`）：键**不存在** = 从未自定义 → 首页保持旧行为（升级上来的用户
观感不变）；**空数组** = 用户明确清空 → 首页就该是空的，**不许**回落到接口顺序（那等于
「取消置顶」不生效）；数组非空 = 按用户顺序渲染，其中已被取消星标的条目自动跳过。点一下立刻
`apply()` 落盘、没有保存按钮 —— 多一个保存按钮就多一条「返回时忘了保存」的丢数据路径。
`branchbase` prefs 本就参与云备份与设备迁移（两份 xml 只排除 `repo_credentials.xml`），
所以「更新 / 换机不丢」。规则抽成纯函数 `FrequentRepoRules`（`visibleOnHome` / `canPin` / `toggle`），
新增 `FrequentRepoRulesTest` 8 例钉住以上边界。

④ 顺带：首页「常用仓库」右上角的**刷新**图标换成管理图标 —— 每次回到前台
`LaunchedEffect(resumeTick)` 本来就会重拉星标，那个刷新只让它早 0.1 秒，而管理入口一个都没有；
「最近活动」的刷新图标照旧。`loadStarred` 随之删掉 `refresh` 参数（`refresh = true` 已无调用方，
留着就是死代码）；要强制刷新星标去管理页，那里右上角有刷新按钮。
同包复用：`parseStarredRepos` / `StarredRepo` / `langColor` 由 `private` 改 `internal`，
星标缓存键收成 `STARRED_CACHE_KEY`，首页与管理页共用同一份缓存。

### 1.1.7

**Git 工作台三处收口：没有上游就不画「未设置上游」、提交图的 REST 首页不再白等一次网络、点一条提交读不出本地 diff 时换远端详情。**

① **「未设置上游」跟着上游判定走**（用户报的）：工作区档第二行原本写死「有跟踪写分支名，否则写『未设置上游』」——
自持仓库（本仓库就是复刻网络的源）**没有上游可设**，那句话落在那里是一句永远无法执行的催促。
新增纯函数 `showsUpstreamLine(hasUpstream, upstreamBranch, rel)`：跟踪上了就画（那是「你跟踪的是
`origin/main`」这个事实），没跟踪且判成自持才不画。它与藏「上游…」出口的 `UpstreamRelation.showsEntry`
**同源但不是同一个开关** —— 出口只看「有没有上游」，这一行还要看当前分支有没有跟踪上远端；
`rel` 为 null（还没探到）**不许藏**，拿「不知道」当「没有」会让真有上游的仓库失去那句唯一提示。

② **提交图：REST 首页进缓存 + 浅克隆时预热**（用户报的「本地已有仓库，加载提交图仍然很慢」）：
提交图在浅克隆里注定走 REST（`log_graph` 撞缺掉的父对象，1.1.4 的现场），而此前**没有任何缓存** ——
每次打开这一档、每次换档回来、每次 `refreshTick` 变化都重新发一次 `/commits`。
新增 `ui/repository/CommitGraphCache.kt` 与 `PageCache.graphKey(owner, repo, branch)`
（键 `detail:graph:o/r@branch`）：首页走 `PageCache.refreshDetached`（新鲜直接命中、过期先直出再回源），
宿主在**本地副本是浅克隆**时后台 `warm` 一次（那时注定走 REST，等于把那次网络提前到用户没在等的时刻）。
边界三条写死：**只首页**（翻页的键与首页不同，不缓存）、**只 REST**（本地来源在本机读，
读一次比查缓存快，缓存它反而会把加深前的图留在屏幕上）、**回源失败不换屏**（缓存已出过内容时只记一条日志）。
缓存键与 URL 只在 `CommitGraphCache` 拼一份 —— 面板取数与宿主预热各拼一次，差一个字符就是
「明明暖过还是慢」，而且完全静默。

③ **点一条提交：本地读不出来就换远端详情**（用户报的「加载提交图，无法加载详细的变更内容」）：
点一行走 `RepoRoute.LocalDiff(sha)` → `LocalDiffScreen` → `diff_commit` 要算「这次提交 vs 它的父」，
浅克隆里那个父对象**根本不在本地**，引擎只能报错 —— 屏上就是一句「读取失败」（真机日志里那五条
「本地 diff ▸ 读取失败（2197d5d…）」同根）。现在 `LocalDiffScreen` 在**本地读不出来 + 知道
`owner`/`repo`/`sha`** 时整屏换成 `CommitDetailScreen`（REST 的提交详情，自带 `PageCache` 直出与重试）；
本地**读得出来**时一律用本地那一份（工作区档不受影响）。判定放在**真正失败的那一刻**，
而不是「按图的来源选目的地」：本地图读得出来时照样可能算不出某一次提交的 diff（浅克隆边界那一条），
两头各判一次必然对不上。

④ **钉子**：`UpstreamRelationTest` 新增 5 例（自持 + 没跟踪 → 不画；有上游 / `rel` 为 null / 未知 → 照画；
跟踪上了自持也照画；`hasUpstream=true` 但分支名是空 / 空白不算跟踪）= **26 例**；
新增 `CommitGraphCacheTest`（4 例：首页地址按分支取、翻页按提交 sha 取、空分支不写 `sha=`、
缓存键按仓库与分支分开且不跟提交详情撞键，并把「页大小只有一份」钉成 `GRAPH_PAGE_SIZE == 100`）。
口径补进 `docs/specs/git-mode-design.md` §3.2 / §6.3 与台账 D-i / D-k / D-q / D-r。

### 1.1.6

**修「明确能登录，却报令牌已失效」：结论只对某一枚令牌有效，换了令牌要作废；续期从静默试一次改为探测时就地续。**

① **现场**（第三次真机日志，2026-09-26 11:36–11:37）：同一分钟 8 轮
`GET /user (XK-Pro@github.com tok=da37091e @2026-09-26 11:36:07) → 令牌已失效｜原始 …401 Bad credentials…`，
复核 `/user/repos?per_page=1` 同样 401 —— 判定**没错**，那枚令牌对 github.com 确实死了。
可用户说的是「明确能够登录，但校验令牌异常」：**结论是关于某一枚令牌的，界面却把它当成关于这个账号的。**

② **为什么两件事同时成立**：`AccountStore.planUpsert` 刻意保留 `status` / `lastCheck`（1.0.76 的理由：
重置会让「刚查过」作废），而这条理由只对**同一枚令牌**成立 —— 重新授权、重填 PAT、或续期换到新令牌之后，
账号页仍挂着上一枚死令牌的判决书；`AccountChecks.isStale` 又规定 5 分钟内不自动重探，
用户以为登录没生效，就去反复重新登录。

③ **修法一：结论戴上适用范围**。新增 `AccountStore.tokenChanged(existing, session)`（按 `access_token`
比较的纯函数）：`planUpsert` / `updateSession` 一旦发现令牌变了，就把 `status` 归 `UNKNOWN`、`lastCheck` 归 0
（下次进账号页立刻重探）；令牌没变则一字不动 —— 1.0.76 那条理由照样成立。

④ **修法二：续期不再是黑洞，也不必等进程重启**。新增 `core/AccountRenewal.kt`
（`renew(context, account)` + `swapToken(session, tokenJson)`），`AccountChecks.check` 在「`/user` 401 +
复核也 401」之后**先续期一次再重探**：成功 → 直接判「正常」，并把新会话写回账号行（当前账号同时同步
legacy `session` 键）；失败 → 保持原结论；跳过 / 失败 / 成功三种情形都写日志，且带**新旧令牌指纹**
（此前 `refreshSession` 失败是静默 return，日志里查不到任何人试过续期）。

⑤ **边界**：续期成功但重探仍 401 → 保持「令牌已失效」（原始响应照记）；「账号挂起 / 限流」两条判定不动
（只在 INVALID 分支续期，不会把限流当死令牌去续）；本次**不新增任何界面文案**，也不动登录页。

⑥ **钉子**：`app/src/test/java/com/branchbase/core/AccountRenewalTest.kt`（11 例：换令牌才算换过 /
同一枚令牌只补 `user` 不算 / 换令牌才作废旧结论、且保留账号身份与登录方式 / 同一枚令牌保留「刚查过」/
`swapToken` 把新令牌装回会话且不把空令牌写进账号表 / 坏 JSON 不崩）。判定口径补进
`docs/specs/reachability-design.md` §八（§六 修「结论错了」，§七 修「说不出为什么」，这条修「结论的适用范围」）。

### 1.1.5

**Git 模式的「上游」改为自动探测：六态各给一句话，自持仓库不再显示上游相关选项。**

① **为什么要改**：这一出口此前只有一张手填表（远端地址 + 上游分支名），而其中只有「往哪推」
是用户的自由 —— 「有没有上游、上游是谁、上游还在不在」GitHub 的接口里一直写着。让用户回忆事实的
结果，真机上三种都出现过：填成自己的仓库（推了个寂寞）、填成上游（对别人的仓库没有写权限）、
以及 1.1.3 的默认地址 `https://github.com/<repo>.git` **少了 owner**（本次一并修：宿主把
`owner/repo` 传下来）。1.1.5 起这一页拆成两件事：**上游关系**（自动探测，只用来给一句话）与
**推送远端**（仍然是本仓库自己的地址 —— 复刻推的必须是自己的复刻）。

② **六态与判据**（`ui/repository/UpstreamRelation.kt`，纯函数 + 单测）：自持仓库（`fork=false`
且无 `parent`）／有上游仓库／上游已归档（`archived`）／上游已删除（`fork=true` 但 `parent` 没了）／
上游已私有化（`parent` 还在但 `/repos/{parent}` 回 404）／上游未知。**「已删除」与「已私有化」
分开靠的是 GitHub 的复刻语义，不是猜 404**：父仓库被删、或公共仓库转私有，都会让复刻断开成
独立网络（`parent` 随之消失）；`parent` 还在却读不到，只剩「没权限」这一种解释。所以判定顺序是
**先看复刻关系在不在、再看能不能读到**。**没令牌、或探测请求本身没打通（超时 / 限流）一律落在
「未知」** —— 不拿它去说「已私有化」，那是用户并没有的结论。

③ **界面**：`UpstreamRelation.showsEntry` 为假（只有自持仓库）时，两个宿主给面板的 `onUpstream`
传 `null` —— 面板的约定本就是 `null` = 不画那枚胶囊，于是**整枚出口消失**（用户口径：自持仓库
「不提供上游选项，且不显示相关选项」）。其余五态一律保留出口：探测不到不等于没有上游，
藏功能比多说一句坏得多。状态句出现在两处：「后果弹窗」里（自持仓库只留状态句，不显示
「给当前分支设一个上游」那句已不成立的话）与决策页新增的「上游状态」卡（含上游全名）。
文案六态各一句（`state_upstream_*` / `note_upstream_*`，中英各一套），并钉住「不许两态共用一句」。

④ **接线**：`RepoActions.loadUpstream` 负责取数 —— 宿主已有的仓库详情优先，GraphQL 关系态兜底
（`RELATION_QUERY` 一直在查 `isFork` / `parent{nameWithOwner}`，只是以前解析时被丢掉，本次补进
`RepoViewerRelation` 的 `isFork` / `parentFullName`），两者都没有才多读一次仓库详情。上游那次探测
**必须**用 `RustBridge.getJson`（HTTP 状态留在 `ERROR:HTTP 404: …` 里）而不是 `getRepoInfo`
（失败一律返回 null）—— 这正是「关系还在却读不到」与「网络没打通」唯一的分界。判定结果写
`Logger.net("上游 ▸ owner/repo：<状态> …")`：真机上「界面为什么没画那枚胶囊」靠这一行回答。

⑤ **不动的地方**：设置 →「本地仓库」那一页、以及「分支同步」页未跟踪分支上的「设为上游并推送」
都照旧 —— 本地仓库可能是 `git init` 出来的（根本没有复刻关系），那条推送路径与复刻网络无关。

⑥ **钉子**：`app/src/test/java/com/branchbase/ui/repository/UpstreamRelationTest.kt`（21 例：
六态判定、`resolve` 的两条来源优先级、`splitFullName` 不硬拆坏格式、REST / GraphQL / 缓存三条
通道都带上复刻关系、以及「只有自持仓库藏出口」与「六态文案不重句」）。设计口径记进
`docs/specs/git-mode-design.md` §3.6 的「上游 = 自动探测出来的事实」一段（D-p）。

### 1.1.4

**修「刷新远端」永久失败：libgit2 1.7.2 会把浅克隆的 `.git/shallow` 删掉，此后每一次 fetch 都死在同一个缺对象上。**

用户报错逐字：`刷新远端失败：未知错误：fetch 失败:object not found - no match for id (c8301a5aebf59ef8c8c7a2c7cc071d1f07117c59); class=Odb (9); code=NotFound (-3)`；
同一份日志里并排着「提交图 ▸ 本地 … 读取失败，退回 REST」与五条「本地 diff ▸ 读取失败（2197d5d…）」——
三处症状一个根。

① **根因（vendored libgit2 1.7.2）**：`transports/smart_protocol.c:379 setup_shallow_roots` 用
`git_array_init_to_size(*out, wants->shallow_roots_len)` + `memcpy` 灌浅边界，而 `util/array.h:33`
的宏只把 `size` 置 0、分配 `asize`；`git_smart__shallow_roots`（`:587`）于是在
`fetch.c:210 git_fetch_download_pack` → `repository.c:3742 if (!roots->count) remove(path)` 这一步
**把 `<gitdir>/shallow` 删掉**。加深 fetch（depth > 0）走的是服务端 `shallow` / `unshallow` 包，
`git_oidarray__add` 会正确维护 size，所以**只有普通 fetch 中招**（`!need_pack` 的早退也碰不到）。
删掉之后：仓库自称完整（`is_shallow() == false`）→ `graphSourceOf` 切回本地来源 →
提交图 / 文件历史 / 本地 diff 全读不出来退回 REST → 下一次 fetch 的协商阶段用 `refs/*` 走本地历史，
撞上那条缺掉的父提交 → 整次 fetch 判死，**且此后永不自愈**（每次都在同一对象上死）。

② **修法（事后补回，不是绕开 bug）**：引擎在 fetch 前记下 `repo.is_shallow()`，成功后若发现自己
不再浅就重扫并补写边界（新 `restore_shallow_after_fetch`，接在 `fetch_origin` / `pull_repo` /
`fetch_deepen` 三条路上；`fetch_remote` 与 `merge_branch` 的补拉都走 `fetch_origin`，一并覆盖）。
新增 `pub fn repair_shallow_boundary(dir) -> usize`：从全部 refs + HEAD 做 BFS，凡「父不在本地」
的提交即浅边界，与已有边界取并集后**只增写回**（`.lock` + rename，不动 refs / 对象 / 工作区）。
BFS 读的是**原始提交对象**的 `parent` 行（`raw_parent_ids`），不能用 `Commit::parent_ids()` ——
后者被 grafts 截断成空，而 grafts 是**进程内缓存**（只有 `git_repository__shallow_roots` 会按文件
mtime+size 刷新），fetch 刚删掉文件那一刻缓存里还是旧边界，用它扫一条都扫不出来
（真机上表现为「补了 0 条」、仓库继续自称完整）。

③ **钉子**：单测 2 例（`repair_shallow_boundary_把缺父的提交补成浅边界` —— 删掉根提交的 loose
object 造出「事实浅、声明不浅」；`repair_shallow_boundary_完整仓库不写边界`）；新集成文件
`core/tests/git_shallow_repair.rs` 6 例，起**只监听 127.0.0.1 的 `git daemon`** 造真浅 clone，
复刻用户那条报错（裸 fetch 死在协商阶段）、验自愈、验「普通 fetch 之后浅边界仍在」（事故入口）、
验只补必要边界、验两条 deepen 路。`cargo test`：单测 110 + 集成 10 全绿。

### 1.1.3

**阶段 2 剩余：Git 面板的四个写出口 + 「后果弹窗」，决策页宿主扩到代码页与文件页。**

这一版把「面板只读」这条边界按 D-l 改成了 **面板只画胶囊、宿主持有弹窗与运行器**：
有后果的动作不再一律跳页，而是在面板里先给一枚「后果弹窗」，需要选择或输入时才进决策页。

① **四个写出口**（`GitWorkspacePanel.kt` 的工作区档底部，与既有胶囊同一种 `PanelChip`）：
   `提交…`（`action_commit`）/ `撤销提交…`（`action_undo`）/ `上游…`（`nav_upstream`）/
   `回退 Git 化…`（`nav_revert_gitify`）。置灰口径 `!git.exists`，提交另加
   `git.dirty.isNotEmpty() && !git.merging`（空改动点「提交」只会得到一句「没有可提交的改动」）。
   新文件 `GitOutletFlow.kt` 装着这一族的共用件：`GitOutlet` 枚举、四个出口各自的说明文案
   （`note_outlet_commit` / `_undo` / `_upstream` / `_rollback` —— **撤销与回退不共用一句话**，
   前者退一笔提交、后者连 `.git` 一起撤）、`GitOutletFlowState` / `GitOutletDialog`、
   `commitIdentityReady()` 与运行器 `runLocalRepoCommit()`。
   为什么不在弹窗里就执行完：提交要 message、上游要 token、身份没填过还要补一页 ——
   把决策页掏空搬进 268dp 的浮层等于重写一遍；所以「快捷」的落法是**一步进到已预填好的决策页**
   （`repoName` / `repoDir` / `token` 由宿主直接给）。

② **两个宿主各接一次**：代码页 `RepositoryScreen.kt` 新增五条 `RepoRoute`
   （`OutletCommit` / `OutletIdentity` / `OutletUndo` / `OutletUpstream` / `OutletRollback`
   + `OutletDeleteWarn(unpushed)`，深度 2），文件页 `RepositoryFileViewer.kt` 的 `FilePage`
   同样加五支；`leavePage` 的穷尽 `when` 同步加分支（漏一个的表现是「返回时跳掉一层」，
   网页登录页漏过一版）。**回退也给代码页**：`GitifyRollbackScreen` 的「删除整个本地仓库」
   这条出路在两个宿主里都能走完（删除页 `DeleteRepoWarningScreen` 收尾）。
   身份页的返回**落回提交页**（用户是在补身份的路上被打断的，`outletIdentityMessage` 里存着
   已经写好的提交信息）。

③ **面板档位上提**（阶段 2 剩余 ③）：`stage` 从 `CodePageGitPanel` 内部搬到 `RepositoryScreen`
   页面级。面板长在 `PageSwitcher` 的 Tab 分支里，进决策页时那一支离开组合 —— 档位放在面板
   内部 `remember` 的话，用户从「提交…」回来看到的是收起的球。文件页本来就是这么做的。

④ **密度与占位**：工作区档内容区 **280dp → 340dp**（`panelViewAreaHeight(Workspace)`；
   八枚胶囊 + 英文标签会多折一两行，盒子不长高会被 `clipToBounds()` **静默裁掉** ——
   不报错、不崩溃、单测也不会红）；`PanelChip` 再收一档（内边距 10/6 → 9/5、字号 11.5 → 11sp、
   圆角 9 → 8dp）；删掉 `note_git_views_pending`（三处：zh/en 定义 + 工作区档末尾那行提示）。

⑤ **本地仓库档的提交不再给勾选框**：引擎 `commit_repo` 先 `add_all(["."])` 再 `update_all(["."])`
   ——**整个工作区一起提交**。画勾选框只会得到「取消了勾选、提交照样带上」的静默失效，
   所以这一档的清单只作展示（页面用 `label_changed_files_local`「本次提交会全部带上」说明）。

⑥ **设置列表按序下线（§5 的 ①）**：「同步」这一枚删掉了 —— 面板的「同步」出口进的是**同一个**
   `LocalBranchSyncScreen`，同一件事摆两处；「分支」这一枚**暂时留着**：本地分支的删除
   （`RustBridge.deleteBranchLocal`）全仓库只有设置页那个 `BranchesScreen` 一个落点，
   现在删入口会真丢一个能力（已记进 §5 的例外，等它有了新家再跟删）。②提交/撤销/上游/回退
   与 ③推送按拍板的顺序等这四个出口的设备验收。

⑦ **代码页文件树：返回上一层**（用户报的旧账，「点击任意项目文件夹，没有返回上一层文件夹的功能设计」）。
   根因是设计性的：目录层级 `path` 之前 `remember` 在 `RepositoryCodeContent` 内部 ——
   返回键根本看不到这一层，于是 `core/src` 按返回**直接跳出整个仓库页**；能回上一层的只有面包屑上
   那截 24dp 宽的蓝字（`core` 只占 738→833px），看起来只是标题。顺带修掉同一处的第二个漏洞：
   打开文件会切到全屏文件页、Tab 那一支离开组合，**目录层级被静默重置回根**（返回后回到仓库根）。
   现在按 `NAVIGATION-NOTES.md` 规则 2 收口：目录状态上提到 `RepositoryScreen` 页面级（`codePath`）、
   纯函数 `codeFolderBackTarget(page, tabRoute, path)`（放 `RepositoryScreen.kt`，`parentPath` 放
   `RepositoryModels.kt` 的 `joinPath` 旁）+ `CodeFolderBackTest` 8 例；`PageBackHandler` 与左上角返回箭头
   **共用同一个 `folderUp`**，列表首行还多了一行整行可点的「上一层」—— 不再要求用户去点标题那截蓝字。
   它的渲染是**文件管理器那套 `..`**（`Icons.Filled.Folder` + `PARENT_ENTRY_NAME = ".."`，
   与目录行同高同边距；a11y 标签 `nav_up_one_level`「上一层」/「Up one level」兜底
   —— 屏幕阅读器不会念成「点 点」）：用户拍板把原先的「上箭头 + 一层」文案换掉，理由是
   **`..` 在这一列里本来就长得像一枚目录项**，不用先认一个只在这里出现的图标；文案则是因为
   这一列其余行都是**名字**，混进一句说明会打断扫读。

**同一轮的界面修账**：Git 面板的分档标签条 `GitPanelTabs` 从 `Row` 换成 `FlowRow`。
   268dp 的面板可用宽度只有 248dp，英文四档（`Working tree`/`Commit graph`/`Refs`/`File history`）
   连内边距约 273dp，`Row` 下最后一枚只分到 ~30dp，安卓把 `File history` 在**词内**折成
   `File`/`hist`/`ory` 三行（1.1.3 英文真机截图暴露）。`FlowRow` 下英文折两行、中文仍是一行，
   多出来的高度只影响这一条标签（面板外壳是 wrap-content，不会被 `clipToBounds()` 裁掉）。

⑧ **Git 工具气泡球按账号与仓库的关系门控**（2026-09-26 补充规则）：**非团队、非协同、非仓库管理员**
   身份的账号，在相应的仓库下**不显示这枚球**。球里的每一个动作（提交 / 撤销 / 上游 / 回退 / 分支 /
   合并 / 本地分支同步）都要写权限，只读的外人点下去只会得到一句失败 —— 而这枚球本身就把「这里能做
   版本管理」当成前提告诉用户。判定 = `RepoRelation.canWrite`（账号仓库 owner 或 `permissions.push`；
   受邀协作、组织成员、团队授予的写权限都体现在同一个 `push` 上），**复用** `repoRelationOf`，
   与星标 / 发布页的写权限同一套口径 —— 不新造第二套判定。仓库信息还没到时（`repoInfo` 为 null、
   `canPush` 默认 false）按「无写权限」**保守不显示**，与 `parseRepoInfo` 的既有口径一致。
   实现上把**模式门控与账号门控收进同一个纯函数** `showGitBubble(mode, relation)`（原先只有一个
   `mode` 参数）：调用点少传一个参数就编不过，文件页 `FileViewerScreen` 的 `gitBallRelation`
   也**不给默认值** —— 「代码页改了、文件页忘了」这种一半生效此前正是被用户抓出来的。规格回写
   D-o（[`git-mode-design.md`](git-mode-design.md) §1 第 4 条 / §3.4 / §6.1 / §9）。

⑨ **代码页文件树的排序对齐 GitHub 网页版**（2026-09-26 用户拍板）：**文件夹优先、文件其次**；
   同类型内 **`.` 开头的排最前**（对齐性规则）；其余按名字 **A→Z**（大小写敏感、字节序 ——
   GitHub 就是大写在前）。这条**只能在客户端排**：GitHub contents API 返回的是混着的纯名字序
   （实测 `rust-lang/rust` 根目录：`.clang-format` `.github` `.gitignore` `AGENTS.md` `LICENSES`
   `compiler` …，目录不提前），只有网页版那一列才是目录全在前。排错不会报错、只有真机上肉眼
   能看出来，所以规则收进纯函数 `sortFileTree` 并由 `parseFileTree` 收口（**一个真源**：缓存直出与
   回源两条路径都经过它，渲染层不许再排一遍，否则两条路径会排出两种顺序）；`symlink` / `submodule`
   归**文件**侧（与点击行为一致）。同时按惯例做了**日志插桩**（新锚点 `代码页文件树`：每次列目录记
   项数、目录数与前 6 项名字 —— 顺序是「只看得见」的那类改动，设备上 grep 一条就能验收）与
   **源码级回归钉子** `FileTreeOrderTest`（11 例）。规格回写
   [`features-design.md`](features-design.md) §3 仓库浏览。

验证：`:app:testDebugUnitTest` 943 → **969** 例（`GitWorkbenchWiringTest` +4：四个出口两宿主都接、
弹窗在外层、面板内不含 `GitOutletDialog(`/`runLocalRepoCommit(`；撤销与回退的文案不共用；
本地仓库档不拿「一个都没勾」拦提交 + 引擎 `add_all(["."])` 钉子；面板档位住在页面级。
`CodeFolderBackTest` +8：`parentPath` 边界与 `joinPath` 互逆、`codeFolderBackTarget` 四象限、
两条返回路径同源与首行 `..` 入口（文件夹图标 + `..` + a11y 标签）的源码钉子、标签条不再用 `Row` 容器。
`GitBubbleModeTest` 7 例：两种模式 × 四种关系（OWN/COLLABORATOR 显示、FOREIGN/NOT_COLLABORATOR/null
不显示）、判定实现原文、宿主必须算并传关系态、文件页参数无默认值、「只有这两个调用点」。
`FileTreeOrderTest` 11 例：文件夹优先 / 点开头最前（且不越过目录）/ A→Z / 大小写字节序 /
符号与子模块归文件侧 / 等价键稳定 / 解析出来即排好 / 空目录与坏 JSON / 排序只有一个真源 /
渲染层不自己排 / 插桩锚点与顺序入日志）· `assembleDebug` ·
`check-i18n --min-coverage 100`（新增 9 条、删 1 条；⑧⑨ 不新增字面量）。规格回写：
[`git-mode-design.md`](git-mode-design.md) §3.6（状态块）、§5（① 的实际执行与例外）、
§8 阶段 2 行；[`NAVIGATION-NOTES.md`](NAVIGATION-NOTES.md) §三 坑表 +2 行、§五 自检 +2 条；
[`features-design.md`](features-design.md) §3（⑨ 的排序规则）。

### 1.1.2

**弹窗与面板的占位返工：不许「掉下来 → 填充 → 瞬间撑高」。**

用户的原话是「预加载动画不是很好看……现有的弹窗会掉下来，然后再填充东西，然后瞬间撑高整个弹窗」。
查下来三条根因叠在一起，都不是曲线能调的：

① **延迟现身用错了地方**：`PlaceholderSwap` 的骨架延迟 120ms 是为「页面缓存秒回时别闪一块灰」设的，
   而用户主动点开的浮层取数必然要走一次引擎或网络 —— 这 120ms 只剩一个作用：先画一块**空的**容器。
   现在浮层传 `skeletonDelayMs = 0`，面板这一族干脆直接画 `SkeletonRows`（不再有「独立骨架」那种写法）。

② **占位与内容不同高**：提交图骨架 120dp、内容能到 330dp，于是每次取数都把面板撑开一次。
   现在**内容区固定高度**：`GitPanelViewHost.panelViewAreaHeight` 按档给（工作区 280 / 提交图 330 /
   引用树 280 / 文件历史 260），两个弹窗各有 `PICKER_LIST_HEIGHT`(176) 与 `BRANCH_LIST_HEIGHT`(240)——
   骨架、空态、内容、失败态**都活在这个盒子里**，取数前后面板与弹窗的尺寸一个字都不变。
   代价写进文档：内容很短时会留白（留白稳定，撑高跳动，这次选前者）。

③ **`isEmpty()` 当加载判据**：分支选择弹窗此前用 `branches.isEmpty()` 表示「加载中」——
   一个真的没有分支的空仓库会**永远显示「加载中」**。现在三态显式化：
   `ui/LoadState.kt` 的 `LoadState` / `loadStateOf(loading, count)`（纯函数 + 单测），
   分支弹窗为此加了 `branchesLoaded` 标志，空仓库如实说「这个仓库还没有任何分支」。

**顺带修掉一处白取数**：`LocalRepoGitState` 多了 `loaded` 字段（「这份快照读完了没有」，
与 `exists` 是两件事）。此前首帧 `exists = false` 会被提交图档当成「没有本地副本」去择源 ——
先按 REST 取一次、快照到了再按本地取一次，**图会闪两下**。现在 `loaded` 是闸门。

**占位的形状也照实了**：骨架行数按实测高度算（`skeletonRowsFor(areaDp, rowDp, gapDp)`，
纯函数 5 例单测），行高与真实行同源（`GRAPH_ROW_HEIGHT` / `REF_ROW_HEIGHT` / `HISTORY_ROW_HEIGHT`
都是 internal 常量）；空态与失败态**居中**在固定内容区里 —— 靠上的一行小字会被读成「没加载出来」。

验证：`:app:testDebugUnitTest` 939 → **943** 例（新增 `LoadStateTest` 3 例 + `GitWorkbenchWiringTest`
「占位：立刻现身、与内容等高、三态分明」1 例，钉住 `panelViewAreaHeight` / `!git.loaded` /
`loadStateOf` / 两个弹窗的等高列表区 / 不许再出现 `PlaceholderSwap(loading = true`）·
`assembleDebug` · `check-i18n --min-coverage 100`（新增 1 条、删掉 2 条已无人用的「加载中」文案）。
规格回写：[`git-mode-design.md`](git-mode-design.md) §3.5（新）与 §3.3 的「内容加载」行、
[`ui-design.md`](ui-design.md) §3 元素级表 + 「浮层里的占位」一节。

### 1.1.1

**Git 模式阶段 5 收口：两条入口（分叉页「合并远端」/ PR 冲突「拉到本地解决」）+ 一轮对账修账。**

① **对账先于动手**：这一版开工前把 `git-mode-design.md` 逐条对回代码，捞出四类「文档说行、代码说不行」
   的问题，全部在本轮修掉（不是新增功能，是账没对上）：
   - **引擎并不认远端分支名**（§7 那句「引擎已支持远端分支名」是错的）：`resolve_merge_target` 只认
     **裸分支名**，按 `refs/heads/{x}` → `refs/remotes/origin/{x}` 的顺序找。而「本地与上游分叉」的
     场景里两边**同名**（都叫 `main`）—— 传裸名会解析到本地那条 = HEAD 自己，`merge_analysis` 判
     `up_to_date`，表现是「点了合并，什么都没发生」且**不报错**。现在显式远端名（`origin/x`）先按
     `refs/remotes/{name}` 解析；裸名语义一字未改（带斜杠的本地分支名不会被抢走）。
     仍要重建 `.so`，否则真机跑的还是旧行为；
   - **`合并` 这个日志锚点没登记进 `LOG_ANCHORS`**：`MergeFlow.kt` 的注释写着「已登记」，实际只有
     `PR合并`。而 `LogAnchorsTest` 只做「表 → 源码」单向检查，抓不到漏登记 —— 现在补登记，并把
     钉子做成**双向**（源码里每个 `*LOG_TAG` 常量都必须在表里）；
   - **分叉页文案还写着「App 不做 merge / rebase」**（`note_diverged_explain` /
     `note_keep_local_workspace`）：D-g 在 1.0.102 就放行了 merge，这两句一直没跟着改；
     面板底部那句「提交 / 推送 / **合并**入口按阶段接入」也过期了（合并胶囊 1.0.103 就在）；
   - **`tools/i18n/extract.py` 已经跑不起来**：`strings.tsv` 有 7 个字面量重复（3 条是 1.0.99/1.0.100
     留下的，4 条是 1.0.103 加的），而工具的加载器遇到重复直接 `SystemExit`。`check-i18n` 只校验
     XML 键集合，所以 CI 一直是绿的。现在按「一个官话字面量 = 一个资源」把它们并成 7 条，
     工具恢复可用（本轮所有新字符串都是它抽的）。

② **入口 ①：分叉页第三条「合并远端」**（设置 → 本地仓库 → 更新/推送被判分叉时的那一页）。
   选项从三条变四条：**保留本地（推荐，默认选中）/ 合并远端 / 放弃本地（危险）/ 取消**。
   - 三条前置写成**灰掉那一行的理由**（工作区脏 N 处 / 仓库停在一次合并里 / 浅克隆去加深），
     而不是点下去才看到引擎拒绝；
   - 跑动作的是**宿主**（`MergeFlow.runMerge`）：合并的执行点全仓库只有那一处；
   - 于是设置页成了**第三个合并宿主** —— 冲突弹窗与冲突详情页在这条路上也接通
     （`LocalPage.MergeConflict`），否则「点了合并、弹出冲突」之后无处可去；
   - 顺带把「选项下标」换成语义枚举（`ForkChoice`）：这一页原来是 `option == 1` 的分派，
     中间插一项就得人肉对齐所有下标，错位了不报错、只会让底部按钮做另一件事。

③ **入口 ②：PR 冲突的「拉到本地解决」**（PR 详情页，`mergeable == false` 时的第二枚入口）。
   点开的是**预选了 PR head** 的合并决策页 —— 那个分支常常本地与远端跟踪引用都没有（从没 fetch 过），
   所以合并页新增「预选不在清单里就补一条只在远端的」（引擎本来就会自己 fetch 一次）。
   两条如实置灰的理由：**本地没有这个仓库的副本**；**head 在复刻仓库里**（本地副本的 origin 上没有
   它，引擎只从 origin 拉）—— 判据取自 `head.repo.full_name`，缺键时**不预判**（与 `mergeable == null`
   同一条口径）。「合并此 PR」与「拉到本地解决」视觉上分开：前者是在 GitHub 上合掉，后者是先拉下来
   把冲突解掉，混成一个按钮会让人以为点了就会合并。

④ **`version.properties` 收瘦**：三个写法样板（约 40 行）与三条 versionCode 样板全部搬进本文档，
   那个文件只剩格式契约、指路与两个值 —— 改版本号时不必在历史注释里找那两行。

验证：`cargo test` 108 例（+3 条：显式远端名合的是远端那条 / 带斜杠的本地分支不被抢走 / 拉不到时
说的是远端找不到）· `:app:testDebugUnitTest` 923 → **939** 例（`SyncDecisionPrecheckTest` +6、
`PullDetailModelsTest` +5、`MergeModelsTest` +3、`GitWorkbenchWiringTest` +1、`LogAnchorsTest` +1）
· `assembleDebug` · `check-i18n --min-coverage 100` · **重建 `.so`**。
取证：`extract.py` 的重复字面量是**硬错误**（不是警告），所以「表里多写一条」会让整条抽取链停摆 ——
`check-i18n` 查不出来，只有真去跑一次抽取才会发现。

### 1.0.103

**Git 模式阶段 5（UI 主干）：合并决策页 / 冲突弹窗 / 冲突详情页 / 面板的合并中状态 —— 合并这条路走通了。**

① **入口是决策页，不是浮层里的一枚按钮**：合并在 §6.1 的划分里是「有后果的动作」
（会把对方的内容写进工作区、可能留下一堆冲突标记），所以它和提交 / 撤销 / 分支切换一样走决策页：
面板只多一枚「合并分支…」胶囊（`onMerge` 出口）。分支清单在页上选：**本地分支 + 只在远端的**
（后者引擎会先 fetch 一次 —— 这正是 PR 冲突「拉到本地解决」那条路）。
四条前置写成**灰掉按钮的理由**，而不是点下去才报错：没拉本地 / 已在合并中 / 工作区脏（N 处）/
浅克隆（指出去加深）。

② **冲突不是失败**：`merge_branch` 返回 `conflict` 时立刻弹窗（几个文件 · 哪个分支 · 后果），
**弹窗出现那一刻**就启动预解析（D-h 的契约），结果落**进程内缓存**（`MergePreparse`）——
详情页只读它。两条被点名不许的做法各有一条钉子：页面打开后再从头算（`startTwiceFetchesOnce`）、
把预解析做成页面状态（`stateSurvivesPageReentry`）。

③ **冲突详情页**（新全屏页，登记进 `SystemBarInsetsTest.fullScreenPages`）：逐文件
**ours ↔ theirs 的 patch**（复用 `parseUnifiedDiff` + `DiffLineRow`，与本地 diff 页同一套渲染；
冲突块就是它的 hunk，不再另算一套）+ 三个动作：用我方 / 用对方 / **手工编辑**。
「用某一侧」的内容取自**索引三方条目**（引擎侧保证），不是工作区那份带 `<<<<<<<` 的文本 ——
拿带标记的文本当「我方」等于把标记一起提交上去；手工编辑的初值反过来，正是**工作区那份带标记的**
（git 留给人的就是这个形状）。二进制文件不给 diff，如实说「请选一边」。
全部解决 → 「提交合并」；任何时候 → 「放弃合并」（二次确认，回到合并前）。

④ **提交合并先跑敏感扫描**（风险 ② 的对策）：与文件页提交同一条口径 —— **扫不了就拦下**
（引擎没就绪时「以为扫过了」是最危险的状态），命中先警告、再点一次才提交。

⑤ **「合并到一半被杀」有出路**（风险 ①）：`repo_status` 的 `merging` 让面板知道现在该给的是
「继续 / 放弃」而不是假装一切正常；工作区档最上面那条状态说清「还剩 N 个文件」——
停在合并中时工作区**必然是脏的**，先列改动清单只会让人更糊涂。
同一档的「合并分支…」在合并中置灰（同时开着「再合一次」与「解决这次冲突」会让人以为要先合完）。

⑥ **两个宿主各接一次**（代码页 / 文件页），三枚出口 + 冲突弹窗都在**外层**渲染 ——
合并从全屏决策页发起，那一屏在的时候面板并没有被组合，弹窗放进面板里就会在最需要它的那一刻不出现。
接线与插桩由 `GitWorkbenchWiringTest` 新增的三条钉子盯着（面板里零写操作 / 两宿主出口 /
预解析的触发点）。

**顺带收掉两处**：① 三方内容字段（`ours` / `theirs` / `worktree`）补进 `analyze_conflicts`
（手工编辑要有内容可编辑，单份上限 64 KB + `content_truncated`）；② 提交身份的两个 helper
（`commit.author.*`）从「设置 → 本地仓库」抽到 `LocalRepoGitState.kt` —— 合并提交用的是同一个身份，
两处各写一份键名的话，改了设置里的称呼、合并提交还用旧名字。

**边界（登记，不在本轮）**：阶段 5 还差两条**入口** —— 分叉页第三条（pull 被判 `nff` 时给「合并远端」）
与 PR 冲突的「拉到本地解决」（引擎已支持远端分支名，缺的是 PR 详情页那枚入口）。

验证：`cargo test` 105 例（+1 条内容字段断言）· `:app:testDebugUnitTest` 909 → **923** 例
（`MergeModelsTest` 6 例：四条出口 / 合并状态 / 还剩几个与能不能提交 / 预解析 / 分支清单两条；
`MergePreparseTest` 5 例：Loading→Ready / 不重复启动 / 返回再进仍是那份 / 失败可重试 / 收尾清干净；
`GitWorkbenchWiringTest` 10 → 13 例）· `assembleDebug` · `check-i18n --min-coverage 100`
（新增 66 条中英资源：合并页 / 冲突页 / 弹窗 / 冲突类型五档 / 提示与错误）。
取证：这一轮踩到一个构建环境的坑 —— **suspend lambda 会把外层函数名编进匿名类文件名**
（`MergePreparseTest$<方法名>$1.class`），而构建环境的文件名编码是 POSIX，中文方法名直接报
`Malformed input or input contains unmappable characters`；那个文件的用例名因此是英文的（已在文件头写明理由）。

### 1.0.102

**Git 模式阶段 5（引擎那半）：本地合并与冲突解决 —— 七条接口 + JNI + 重建 `.so`。**

① **D11 的拆分从这一版起是真的**：「不改写已推送历史」原来被写成「不做 merge / rebase」，
   而 merge 只**新增**提交、已有 sha 一字不变 —— 禁止它从来没有技术理由（D-g）。
   现在 `merge_branch` 允许 merge，rebase / amend 已推送 / 强推仍然禁止。

② **七条接口**（都走完 `mod.rs` → `jni.rs` 导出 → `RustBridge` wrapper → `JniSignatureTest` →
   **重建 `.so`** → `cargo test` 这条链）：

| 接口 | 干什么 | 关键约定 |
|---|---|---|
| `merge_branch(dir, branch, token, name, email)` | 三方合并 | 四条出口 `up_to_date` / `fast_forward`（**不产生提交**）/ `merged`（落**两父**提交）/ `conflict` |
| `merge_state(dir)` | 当前合并状态（只读） | `merging` / 待提交信息 / `MERGE_HEAD` / **还没解决**的冲突清单 |
| `analyze_conflicts(dir)` | 预解析（**只读、不落盘**） | 逐文件 `kind` / 三方 sha 与大小 / ours ↔ theirs 的 patch |
| `resolve_conflict(dir, path, side)` · `write_resolved(dir, path, content)` | 逐文件解决 | 内容取自**索引三方条目**，不是带标记的工作区那份 |
| `merge_continue(dir, message, name, email)` · `merge_abort(dir)` | 收尾 | 两父提交并清状态 / hard reset 回合并前 |

③ **冲突不是错误**：`merge_branch` 把「有冲突」如实报成 `outcome = "conflict"` 并返回未解决的清单，
   仓库停在合并中（MERGE_HEAD 在，由 libgit2 自己写）。压成 `Err` 的话上层只剩一句「失败」，
   而这时仓库**确实**在合并中 —— 用户要的是「哪几个文件、现在能做什么」。
   与之配套：`repo_status` 多一个**只增**字段 `merging`（面板据此给「继续 / 放弃」，
   而不是让用户对着一堆 `<<<<<<<` 猜发生了什么）。

④ **三条前置 + 一条路径收口**（每条都对应一次真机上会看到的坏结果）：
   - **浅克隆拒绝合并**：没有共同祖先，libgit2 只会回一句英文 —— 现在提前拦住并写作「先加深历史」
     （风险 ③ 的对策，`is_shallow()`）；
   - **已在合并中拒绝叠加**：MERGE_HEAD 被覆盖后「放弃合并」会回到错的地方；
   - **工作区脏拒绝合并**：`merge_abort` 是一次 hard reset，敢这么做正因为入口要求了工作区干净
     （否则那一下会连用户自己的改动一起抹掉 —— 正是 D11 不许发生的事）；
   - **`write_resolved` 的路径来自上层字符串**：绝对路径 / `..` / `.git` 一律拒绝，否则一个 `../`
     就能写到仓库外面去。

⑤ **目标分支只在远端时引擎自己拉一次**：PR 冲突「拉到本地解决」那条路上，目标分支往往本地从未有过
   （别人的分支 / PR 的 head）。让上层先手动 fetch 是把一件事拆两步，而两步之间用户会看到
   「找不到分支」这种中间态错误。

⑥ **顺带收掉三处重复**：网络回调（证书 + PAT，其中**凭证类型**那三行是踩过坑的）从四处抄一遍
   收成 `net_callbacks` 一份；fetch 的 refspec 收成 `fetch_origin`；patch 的截断规则
   （上限 200 KB、按字符边界切）收成 `truncate_patch` —— 冲突预解析也要渲染 patch，
   第二份截断逻辑就是「两处上限迟早有一处漏改，而表现都是内容少了一截、界面却说这就是全部」。

**边界（登记，UI 那半做）**：分叉页文案由两条变三条（合并 / 保留 / 放弃）；
用户改过合并信息时，提交前对 `message` 跑 `scan_sensitive`（与普通提交同一条口径，不是第二套规则）；
详情对比页是**新全屏页** → `SystemBarInsetsTest.fullScreenPages` 登记。

验证：`cargo test` 92 → **105** 例（13 条：快进不产生提交、干净合并两父且第一父是「合到哪」、
已包含是 up_to_date、冲突停在合并中并列出文件、`analyze_conflicts` 只读且给三方与 patch、
用某一侧解决后索引不再冲突、`merge_continue` 两父并清状态、空信息用 `MERGE_MSG`、
`merge_abort` 回到合并前、工作区脏拒绝且**不覆盖**、浅克隆拒绝并指出去哪加深、
目标分支只在远端时自己拉一次、手工内容与越界路径拒绝）· 重建 `.so` ·
`:app:testDebugUnitTest` **909** 例（本轮无 UI 改动；`JniSignatureTest` 自动覆盖新增的 7 对原生函数，
现共 104 对）· `assembleDebug` · `check-i18n --min-coverage 100`（无新资源）。

### 1.0.101

**Git 模式阶段 4 收尾：提交图的「未推送段」—— 本地那份历史里，哪几条还没推给上游。**

① **原先不成立的地方**：提交图从 1.0.98 起优先走本地 `log_graph`，于是**没推送的本地提交第一次出现在图上**
（REST 看不见它们）—— 但它们和已推送的提交长得一模一样。工作区档写着「待推送 3」，
切到提交图却分不出是哪三条，而这一档存在的理由之一正是「离线也看得见未推送的那一段」。

② **口径与 `repo_status` 的 `ahead` 同源**（引擎里新增 `unpushed_oids`：`revwalk` push HEAD、
hide 上游，就是 `git log @{u}..HEAD`）。两个数字必须相等：面板上同时出现「待推送 3」和一张
一个标记都没有的图，比两边都没有更坏 —— 已有一条 cargo 钉子把 `repo_status.ahead`
与图上标记数按 `assert_eq` 对起来。三种「一条都不标」都是**有意**的：没有上游（分支没有 upstream
配置 / detached HEAD）、revwalk 建不起来（显示用的提示不该让整张图变成错误页）、上游就是 HEAD。
第一种尤其重要：全都标上等于每一行都在喊同一件事，而那时工作区档写的正是「已同步」。

③ **画法只走文字**：未推送的行在行尾多一枚「未推送」小字（`Primer.WarningText`），脚注补一句
「其中 N 条还没推送到上游」。**不去改节点的画法** —— 虚线圈已经是「未提交」虚节点在用的形状语法
（§4.3），再拿空心 / 虚线表示「未推送」就是两件事抢一套画法。脚注只数**已加载的这一屏**：
分页没加载的不在手上，写「一共 N 条」就是编数（全量那个数在工作区档）。

④ **REST 来源一律不标**：那份响应里没有「本地推没推」这件事 —— 不是「都推过了」，是「这一屏答不了」。
解析器上这是**刻意的不对称**（本地解析认 `unpushed`、REST 解析不认），有单测钉着，
免得日后有人「顺手统一」成一张图两种含义。

⑤ **顺带把两处旧账对齐**：§7 的 `log_graph` 还写着「消费者待接」、`diff_*` 还写着「UI 待接」——
1.0.98 / 1.0.99 早就接上了；§9 补一行「引擎接口**输出加字段**（签名不变）」的登记处
（不用动 `JniSignatureTest`，但**仍要重建 `.so`**，否则真机跑的还是旧行为而本地测试全绿）。

边界（登记，不在本轮做）：这一档的标记只回答「相对**上游**」；仓库没有任何远端时，
未推送无从谈起，也就没有标记可画（`hasUpstream = false` 时工作区档同样只显示「未设置上游」）。

验证：`cargo test` 90 → **92** 例（新增两条：有上游时逐条标记并与 `repo_status.ahead` 对账、
没有上游 / 上游就是 HEAD 时一条都不标）· 重建 `.so` · `:app:testDebugUnitTest` 905 → **909** 例
（`CommitGraphSourceTest` +3：本地 JSON 的 `unpushed` 逐条解析与缺键退化、REST 来源一条都不标、
未推送条数只数这一屏；`GitWorkbenchWiringTest` +1：面板必须真的画出来，不是只解析）
· `assembleDebug` · `check-i18n --min-coverage 100`（新增 2 条中英资源）。

### 1.0.100

**Git 模式阶段 4 收口：「文件历史」档落地（`log_file` 的消费者）—— 四个视图档全部落地。**

① **这一档回答什么**：这个文件是谁改的、改了几次。数据两条来源（D-e）：

| 来源 | 取数 | 分页键 | 什么时候用 |
|---|---|---|---|
| 本地 `log_file` | revwalk + 逐提交比对树，**只列真的碰过这个路径的提交** | `skip` | 本地仓库存在**且不是浅克隆** |
| REST `/commits?path=` | 与提交列表同一个接口，多一个 `path` | 窗口内最老 sha | 其余情况（含浅克隆） |

浅克隆走 REST 的理由与提交图一样：本地只有 HEAD 一条提交，走本地会给出「这个文件没有历史」
这种**假话**（文件明明有历史，只是不在本地）—— 所以这一档同样带「加深历史」出口，
与提交图档共用同一个运行器（一份长任务、一只弹窗、一个 `TaskKind.DEEPEN`）。

② **REST 来源的行不可点**：`diff_commit` 读的是本地对象库，浅克隆 / 没拉本地时那些提交
本地根本没有对象，点了只会得到「读取失败」—— 不给注定失败的入口（本仓库的既有口径）。
判据抽成纯函数 `canOpenCommitDiff(source)`，有单测。

③ **代码页没有「当前文件」**：这一档要一个路径。文件页传正在看的那个（所以文件页**必须**
把 `filePath = path` 传进面板，漏了会退化成「请去文件里看」——而这一页就是那个文件页）；
代码页传 null，那时**如实说明去哪看**，而不是显示一个空列表（空列表会被读成「这个文件没有历史」）。
这一条也钉进了 `GitWorkbenchWiringTest`。

④ **顺带**：`available` 机制进入「无用户」状态 —— 四个档都落地了，标签条上那句「待接入」
目前在界面上不会出现（机制留着给下一个档，`GitPanelStageTest` 现在反过来断言「没有任何档是待接入」）。
提交图里那句硬编码的「（无提交信息）」改用资源（英文模式下它一直是中文）。

验证：`cargo test` **90** 例（本轮无引擎改动）· `:app:testDebugUnitTest` 895 → **905** 例
（新增 `FileHistoryModelsTest` 9 例、`GitWorkbenchWiringTest` +1 例「文件页必须把当前文件传进去」、
`GitPanelStageTest` 改为断言四个档全可用）· `assembleDebug` 通过 ·
`check-i18n --min-coverage 100`（新增 5 条中英资源）。versionCode 201 → 202（一次提交 +1）。
**取证**：`log_file` 的三段 fixture（首页 / `skip=2` 的下一页 / 没碰过该路径给 `[]`）由引擎真跑抄回，
钉住「按**命中数**分页」这条容易写错的语义。

### 1.0.99

**Git 模式：本地 diff 页落地 —— 工作区改动清单与提交图的提交行都能点开看「改了什么」
（`diff_worktree` / `diff_commit` 的消费者）+ 引擎修掉「未跟踪文件没有内容」**。

① **为什么是「新开一个只读页」而不是给文件查看器加「本地工作树」来源**（D-k，§11.6 的选型）：

- 1.0.96 那次「点一行 → 打开那个文件」失败的原因是**目的地错**：查看器读的是
  `GET /repos/{o}/{r}/contents/{path}`（远端），而清单列的是本地改动；
- 给查看器加本地来源当然也能修，但那意味着在一个已经背着编辑态 / 草稿 / 草稿基准 sha /
  离线冲突检测 / 三种提交模式的页面上，再回答一遍「本地来源下这些还成不成立」——
  `PageCache` 的键是 `(owner, repo, path, ref)`、策略是「直出过期数据 + 写操作后失效」，
  本地内容随时在变，混进同一套键会让「提交后必须看到新内容」失真；
- 而用户点开脏文件想问的是**「我改了什么」**：diff 一句话回答，原文得自己记得远端长什么样。
  所以走一条独立的只读路：两个数据源输出同一套结构，共用一页与同一份渲染
  （引擎侧 `render_diff` 本来就是共用的）。

② **本地 diff 页**（`LocalDiffScreen` / `LocalDiffModels`）：两个入口 —— 工作区档的改动行
（`diff_worktree`，**只留点开的那一个文件**）与提交图档的提交行（`diff_commit`）。
态齐全：加载 / 失败可重试 / 没有改动 / 截断 / 单文件没有可显示的差异（二进制）——
空白页面在这里是最坏的结果（分不清「没有改动」与「没读出来」）。渲染抽了共享的
`DiffLineRow`（`DiffLines.kt`）：它原本是 `BranchCompareScreen` 的私有函数，
同一个东西两处各画一遍的下场是样式漂。

③ **引擎侧一个真问题（靠现场取证才发现）**：`diff_worktree` 的 `files` 里**有**未跟踪文件
（状态 A），但 patch 里**没有它的那一段** —— libgit2 默认只列 delta、不给内容
（`GIT_DIFF_SHOW_UNTRACKED_CONTENT` 未置位）。后果有两层：① 「新增一个文件」是脏工作区里
最常见的一种，点开就是一片空白；② 更危险的是「按下标对齐」会把**上一个文件的差异画到它名下**
（取证时 files=[bin.dat, mod.txt, new.txt]、patch 只有 mod.txt 一段）。
现在 `show_untracked_content(true)`，并新增 cargo 测试
`diff_worktree_未跟踪文件带内容且两段按下标对齐` 钉住不变量。Kotlin 侧再加一道保险：
两段数量对不上时**不按下标配**（宁可全都不画，不把 A 的差异画到 B 名下）。

④ **两个坑记在这里**：单测的 fixture 是**由引擎真跑出来再抄回来的**（不是手写「我以为它会吐什么」）——
上面第 ③ 条就是这么发现的；二进制文件的那一段没有 hunk（只有一句 `Binary files … differ`），
直接丢给 `parseUnifiedDiff` 会画出一行**假的行号 + 英文提示**，所以判据是「有没有 hunk」而不是
「patch 是否为空」。另外 LazyColumn 的行 key 必须带**文件身份**：两个文件的 hunk 头可能逐字相同
（都是 `@@ -1,2 +1,2 @@`），撞 key 是直接崩、不是画错。

验证：`cargo test` 89 → **90** 例（新增「未跟踪文件带内容且两段按下标对齐」）·
`:app:testDebugUnitTest` 882 → **895** 例（新增 `LocalDiffModelsTest` 12 例、
`GitWorkbenchWiringTest` +1 例「diff 出口两个宿主都要接」、
`SystemBarInsetsTest` 登记新全屏页）· `assembleDebug` 通过 · 重建 `.so` ·
`check-i18n --min-coverage 100`（新增 7 条中英资源）。versionCode 200 → 201（一次提交 +1）。

### 1.0.98

**Git 模式阶段 4（前半）：`fetch_deepen` 全链路（引擎 + JNI + `.so` + 任务中心 + 进度弹窗）
+ 提交图换成本地优先的双来源**。

① **为什么先做加深**：clone 用的是 `depth(1)`（浅 clone 减体积），而 `pull` / `fetch` **不设 depth** ——
在浅仓库上不会撤销浅边界（git 自己也要 `--unshallow`）。于是本地永远只有 HEAD 一条提交，
「提交图走本地来源」「文件历史本地优先」（阶段 3' / 4）全都无从谈起：直接换来源就是把
「一屏 100 条」换成「1 条」。**加深是这两件事的前置条件**，所以它排在这一轮。

- `fetch_deepen(dir, depth, token)`（`core/src/git/mod.rs`）：`depth <= 0` = 全量，
  内部发 `i32::MAX` —— 与 `git fetch --unshallow` 同一条路，libgit2 也拿 `INT_MAX` 当
  「不要浅边界」的哨兵（`fetch.c:65`：`nego.depth != INT_MAX` 才跳过本地已有的对象）；
  `depth > 0` = 加深到该条数（增量档先留着，UI 未用）。**只动对象与 `refs/remotes/origin/*`**：
  不改工作区、不动本地提交，所以是安全动作，失败 / 取消都可以重来；
- 浅边界由 libgit2 自己收尾：浅边界归零时它会**删掉 `.git/shallow`**
  （`repository.c` 的 `git_repository__shallow_roots_write`）—— 界面正是靠这个文件判定
  「加深成功没有」（`isShallowClone`）；
- 进度与取消**复用 clone 那一条通道**（`progress::begin/transfer/complete` + `CANCEL_REQUESTED`）：
  §10 要求「不许出现第二种转圈」，所以弹窗也复用 `CloneProgressDialog`，只把标题参数化。

② **提交图双来源**（`graphSourceOf(本地存在, 本地是浅克隆)`）：

| 来源 | 取数 | 分页键 | 条件 |
|---|---|---|---|
| 本地 `log_graph` | 离线、不消耗限额、**看得见还没推送的本地提交** | `skip` = 已加载条数 | 本地仓库存在**且不是浅克隆** |
| REST `/commits` | 与列表页同一接口（响应本来就带 `parents`） | 窗口内**最老的 sha** | 其余情况（含浅克隆） |

- 分页键两种形状 → 抽成 `GraphPage`（sealed）+ `nextGraphPage`：共用一个 Int 的话，
  表现是「点了『加载更早』没反应」或「反复加载同一页」（前者像网络慢，后者看不出错）；
- 本地读不出来（引擎不可用 / 目录被删）→ **退回 REST 并留一条 warn**：
  否则事后只看到「来源=本地」，没人知道它其实失败过；
- 浅克隆时脚注**如实说明**（「本地是浅克隆，只有最近的历史 · 加深后可离线看图」）
  并给一枚「加深历史」胶囊；加深成功后宿主 `refreshTick++` → 浅克隆判定重算 → 图换回本地来源。
  顺带修掉一处旧的不实文案：REST 取数失败时原先报「本地仓库不存在：请先拉取」——
  来源换成双份之后，这句话按来源分开（本地失败 / 远端读不到）。

③ **加深是一次长任务**（`LocalRepoDeepen.kt`）：任务中心新 kind `TaskKind.DEEPEN`
（借 `PULL` 的话，事后说不清那条记录为什么是几百 MB 的下载）、进度每 200ms 从引擎快照轮询、
失败**停在弹窗里**把引擎原文摊开给「重试」、取消走同一条 `gitCloneCancel`。
运行器只有一份，**代码页与文件页各挂一次** —— 写两遍的代价不是多几行，而是两套轮询节奏 /
两套终态处理，行为会随「从哪个页面点」而不同（Git 球门控那次的教训）。
面板这一族源码里**依旧一个 git 写方法都没有**：面板只拿 `onDeepen` 回调（`GitWorkbenchWiringTest` 扫全表）。

**一个测不到的坑记在这里**：libgit2 的 local transport **不支持 depth**
（`transports/local.c` 的 `local_shallow_roots` 直接返回空、下载时也不看 depth），
所以单测里造不出「真的浅克隆」——`fetch_deepen` 那三条是**手工写下 `.git/shallow`** 再加深，
钉的是界面依赖的性质（边界消失、全史可走）；真浅克隆只能在真机 / HTTP 上验。

验证：`cargo test` 86 → **89** 例（新增 3 条：没有 origin 时如实报错 / 全量之后浅边界消失且历史完整 /
已全量时再跑一次无害）· `:app:testDebugUnitTest` 869 → **882** 例（新增 `CommitGraphSourceTest` 11 例、
`GitWorkbenchWiringTest` +2 例）· `assembleDebug` 通过 · 重建 `.so`（
`core/build-android.sh`，`nm -D` 确认 `nativeGitFetchDeepen` 已导出）·
`check-i18n --min-coverage 100`（新增 6 条中英资源）。versionCode 199 → 200（一次提交 +1）。

### 1.0.97

**Git 模式阶段 3（引擎那半）：五个本地只读接口 `log_graph` / `list_tags` / `log_file` /
`diff_worktree` / `diff_commit` 落地（含 JNI 导出与 `.so` 重建）+ 引用树档接上 tag**。

① **引擎**（`core/src/git/mod.rs`，五条全是只读：不 fetch、不写工作区、不动 ref）：

- `log_graph(dir, limit, skip)`：`TOPOLOGICAL | TIME` 排序的 revwalk（泳道布局假定「父都在子下方」，
  纯时间序在时钟回拨的仓库上不成立）+ `parents` 一定带上（缺了图就退化成一条直线）；
- `list_tags(dir)`：**D-f 全字段** —— annotated 给 `tagger{name,email,time}` 与说明，
  `sha` 是 tag 对象、`target_sha` 是被指的提交；**轻量 tag 的 `tagger` 为 null、说明为空串**
  （给它编一个作者等于在界面上撒谎）；
- `log_file(dir, path, limit, skip)`：libgit2 没有 `log -- path`，只能 revwalk +
  `diff_tree_to_tree`（带 pathspec）逐个提交比对；命中 `limit` 就停，**但没碰过该路径的提交仍要继续走**
  （历史是链式的，提前退出会漏掉更早的那次改动）；根提交用「树里有没有这个路径」判定；
- `diff_worktree(dir)` / `diff_commit(dir, sha)`：同一套输出 `{patch, files, truncated}`，
  上层因此可以共用一份渲染。patch 超 200 KB 截断并**如实置 `truncated`**（悄悄截断会让人以为
  「改动就这么点」），按**字符边界**截断（diff 里有中文时按字节切会切出半个字符）；
- 自己写了一个 `commit_time_iso`（含 Howard Hinnant 的 `civil_from_days`）：只为时间格式引一个
  日期库不值当 —— 这个仓库已经在为 vendored openssl / libgit2 付交叉编译的代价。输出与 REST 那份
  `author.date` 同形，UI 侧不用分辨数据来自哪边。

② **接口链**：`jni.rs` 五个导出（`nativeGitLogGraph` / `nativeGitListTags` / `nativeGitLogFile` /
`nativeGitDiffWorktree` / `nativeGitDiffCommit`）→ `RustBridge` 五个 `suspend` 门面 →
`JniSignatureTest` 逐参数对账 → **重建 `.so`**（`core/build-android.sh`，12 分钟；`nm -D` 已确认五个符号导出）。

③ **引用树档接上 tag**（这个接口的第一个消费者）：annotated 显示说明首行、轻量 tag 右侧标「轻量」并
**不画 tagger / 说明**；没有 tag 时写「还没有 tag」而不是留空区。tag 行**不可点** ——
点开能去哪今天并不存在，画个可点的样子就是假入口。占位串
`note_git_refs_tags_pending` 与它的中英资源、`strings.tsv` 行一并删掉（不留死资源）。

**一个坑记在这里**：`diff_tree_to_workdir_with_index(None, …)` 的 old 侧是**空树**，
于是「改过的已跟踪文件」会被报成 Untracked/新增 —— 必须显式传 HEAD 树才等价于 `git diff HEAD`。
单测直接钉了这个现场（同一个 diff 里：新文件 `A`、已跟踪改动 `M`）。

验证：`cargo test` 86 例（新增 8 例，含建临时仓库跑真 libgit2 的那几条）· `:app:testDebugUnitTest`
866 → 869 例（`GitRefsModelsTest` 新增 tag 解析 3 例）· `assembleDebug` 通过 ·
`check-i18n --min-coverage 100`（删 1 条占位、新增 2 条）。versionCode 198 → 199（一次提交 +1）。

### 1.0.96

**Git 工作台：接线收口（面板只给出口 + 分支管理接进两档）+ 日志插桩（新锚点「Git工作台」四处入口）
+ 标准回归插桩（`GitWorkbenchWiringTest` 5 例，全是源码级钉子）**。

① **接线收口**（三处都是「能力已经有了、路没接上」的口子）：

- **改动清单「点开看文件」：试过又退回**（记下来，免得下次再走一遍）—— 一度接过
  「点一行 → 打开那个文件」，写完才发现**目的地是错的**：文件查看器读的是
  `GET /repos/{o}/{r}/contents/{path}`（**远端**），而这一档列的是**本地改动**，
  点开看到的是没改过的那一份，比点不动更坏。要成立得先给查看器一个「本地工作树」来源，
  或等阶段 3 的 `diff_worktree` 落地后点开看 diff（已登记进设计稿 §11.6）；
- **分支管理出口接进两档**（工作区 / 引用树）：`onOpenBranches` 为 null 的宿主不画那枚胶囊。
  引用树是只读的（D-j），但没有出口的只读列表会让人以为「App 里根本改不了分支」。
  底部胶囊改走 `FlowRow`：英文标签长得多（"Local branch sync" / "Branch management"），
  三枚挤一行会超出 268dp 的面板宽度**被裁掉**（`Row` 不换行、也不报错）；
- **设置 → 本地仓库页头加一句统筹说明**（§5 过渡期要求的「标注真源在 Git 面板」）：
  整页一句、**不动行结构**（行重绘留阶段 6，且「不能硬加边界」是用户明确的要求）。

② **日志插桩**（新锚点 `Git工作台`，已登记进 `LOG_ANCHORS`，导出包的 `report.md` 会带上这张表；
tag 抽成 `GIT_WORKBENCH_LOG_TAG` 常量，避免手写字面量写歪导致「照表 grep 一条都搜不到」）：

| 入口 | 记什么 | 为什么 |
|---|---|---|
| 面板动作 | `action.key`（不是 label） | label 跟随界面语言（英文模式下是 "Branch"/"Sync"），key 是稳定契约，两种语言下都能 grep |
| 档位变化 | `Collapsed → Actions → View(Workspace)`（枚举名） | 标签条上那套中文名会随语言变，日志要固定可检索；「点动作后自动收起」**静默**，否则同一意图在日志里出现两次 |
| 返回退档 | 两个宿主各一条（`panelBack` 前后两个档名） | 只接一边就会出现「代码页有、文件页没有」的半边链路 |
| 深链接进入 / 设置列表进入 | 各一条 | 出「点了没反应」类反馈时，能一眼分清是哪条入口 |
| 三档取数 | 引用树「本地 N · 远端 M（只在远端 K）」· 提交图条数与「加载更多 +N」· 失败各一条 warn | 面板上只有一句「加载失败」，事后判不了是网络 / 限额 / 分支名错 |
| 改动清单不可点 | —— | 入口本身就不成立（上面第 ① 条），所以这里没有可记的动作 |

日志里只放**仓库名**、不放完整路径（路径含账号登录名，没必要进日志包）。

③ **标准回归插桩**（`GitWorkbenchWiringTest`，5 例；这些行为只有真机上才看得出来，只能把规则钉在源码上）：

- **面板里不许出现任何 git 写操作**：14 个写方法（`gitCommit` / `discardAllChanges` / `checkoutBranch`…）
  全表扫描面板这一族的 6 个源文件。§6.1 的三档分档靠它执法 —— 一旦有人图省事在浮层里直接提交或丢弃，
  失效的样子是「误触一下就丢了改动」，不是编译错误；
- **两个宿主的出口不能只接一边**（`onOpenBranches =` 必须两边都有）；
- **设置列表的「进入」必须带 `openGitPanel = true`**（漏了就是「进了仓库，面板却关着」）；
- **新锚点的四个入口都真的打了日志**：`LogAnchorsTest` 只保证「表里的 tag 被用过至少一次」，
  挡不住「只在一个入口打了」；
- **提交图的取数成功与失败都要留痕**。

`tools/i18n/check-i18n.py --min-coverage 100`（新增 1 条中英资源）· `:app:testDebugUnitTest`（861 → 866 例）·
`assembleDebug` 通过。versionCode 197 → 198（一次提交 +1）。

### 1.0.95

**Git 模式阶段 2（前半）：「引用树」档落地（本地 / 远端分支，零 Rust）+ 设置列表「进入」深链接
（`RepoDeepLink.openGitPanel`）+ 收口时修掉三处「文档说已落地、代码说没落地」**。

① **「引用树」档**（`GitPanelKind.Refs` → `available = true`）：

- `ui/repository/GitRefsModels.kt`：一档视图模型 + 两条纯函数 —— `refSyncBadge`（两边都是 0 就
  **不画**「↑0 ↓0」；「未跟踪」走 `tracked = false`，与 0/0 分开表达）与 `refsViewOf`
  （**HEAD 置顶**：面板只有 268dp、分支一多就得滚动，「我现在在哪」不能被滚出屏幕；Kotlin 排序稳定，
  置顶之外保持引擎给的顺序）。数据源是本地仓库的 `local_branches` / `remote_branches`：离线可读、
  与「工作区」档同源、不消耗 API 限额；
- `ui/repository/GitRefsPanel.kt`：本地分支（HEAD 圆点 / 上游 / 领先落后）+ 远端跟踪引用
  （`origin/` 前缀、「只在远端」标出来）+ 标签区**如实写「按阶段 3 接入」**；
  骨架 / 空 / 读不到 / 仓库不存在四态分开（`null` 不折成空列表 —— 「读失败」与「一个引用都没有」
  是两条不同的文案），底部给两个真能用的出口（刷新 / 同步）；
- **这一档刻意只读**：切分支 / 建分支 / 删分支是**有后果的动作**（脏工作区切分支要撤销改动、
  删分支会丢提交），按 §6.1 的分档走决策页，落点在既有的「分支管理」「本地分支同步」——
  把可点分支行放进 268dp 的浮层里，只会把误触变成默认路径；
- **tags 不用 REST 的 `/tags` 顶替**：那会立刻出现第二个数据源与第二套字段口径
  （D-f 要 annotated 的 tagger / 时间 / 说明，REST 那份给不了），阶段 3 落 `list_tags` 时还得拆两遍。

② **设置 → 本地仓库「进入」**（§3.4 的第二个入口）：点**仓库名**打开该仓库代码页并把 Git 面板
**直接开到视图档**（蓝色 = 全 App 一致的链接样式，不加新控件、不动行结构 —— 显式「进入」按钮留给
阶段 6 的行重绘）。三条实现约定：`openGitPanel` **隐式带上代码页**（气泡只长在代码页上，
只传面板而漏 `page` 的表现就是「点了没发生」）；落地档由 `initialGitPanelStage` 给（视图档，
不是先落在动作列表）；owner/repo 从 `origin` URL 反推、**复用列表本来就要跑的那轮 `gitStatus`**
（不额外读第二遍），解析不出时回落到「当前账号 + 目录名」—— 而「解析不出就不给进入」只会让
一个能用的入口凭空消失。

③ **收口时修掉的三处账目不符**（都不是新功能，是账没对上）：

- 阶段 1 把「提交图」渲染接上了，`GitPanelKind.Graph.available` 却留在 `false` —— 标签条标「待接入」、
  点进去却是一张能用的图；而那枚钉子（`GitPanelStageTest`）当时钉的正是这个错值。现在两个方向都有钉子：
  一条查枚举值，一条**对着宿主源码**查「渲染了却没标可用」（限定在 `GitPanelViewHost` 函数体内 ——
  同文件的 `gitPanelKindLabel` 穷尽四档，整文件扫会把「文件历史」也算成已渲染）；
- 代码与资源里指向 `git-mode-design.md` 的章节号还是收束前的旧号（动效 `§3.4` 实为 §3.3、
  阶段表 `§9` 实为 §8、`local-git-engine-design.md` 的 `§10.2` 实为 §6.4），一并改正；
- `VERSION-NOTES` §三 少了 **195** 这一版（阶段 0 那次提交），§二 1.0.94 的箭头也写成了 `194 → 195`
  —— 本轮按 git 历史补回 **1.0.93** 条目并改正（此前阶段 1 的提交把两条并成了一条，
  合并可以，但合并之后版本码就对不上了）。

`tools/i18n/check-i18n.py --min-coverage 100`（新增 9 条中英资源）· `:app:testDebugUnitTest`（861 例；
新增 `GitRefsModelsTest` 5 例、`RepoDeepLinkTest` 4 例，`GitPanelStageTest` 7 → 9 例）·
`assembleDebug` 通过。versionCode 196 → 197（一次提交 +1）。

### 1.0.94

**Git 模式阶段 1 落地（提交图 + 未提交虚节点 + 分档标签条）+ 文档收束（三份并一份、落后决策丢弃）**。

⑦ **阶段 1 落地（代码，仍零 Rust）**：

- `ui/repository/CommitGraphModels.kt`：图的独立解析 `parseGraphCommits`（**保留 `parents`** ——
  不去动提交列表那份 `parseCommits`）+ 泳道布局 `CommitGraphLayout`（第一父继承泳道、汇合时本泳道释放、
  **空位当场压实并把位移画成斜线**、父不在窗口画终止符）+ `GraphRow`（含虚节点档）；
  11 例单测（线性 / 分叉 / 汇合回收 / 悬空父 / 根提交 / octopus / 虚节点出现与消失 / 幂等 / 解析容错）；
- `ui/repository/CommitGraphPanel.kt`：「提交图」档 —— `LazyColumn` + 固定宽 gutter（Canvas 只画本行线段，
  颜色在组合期取好）、短 sha · 标题 · 作者、分页脚注「已加载 N 条 · 更早历史未加载」+「加载更多」、
  骨架 / 空 / 失败三态；
- **虚节点（方案 A）落地**：HEAD 之上虚线圆、无 sha、点它进「工作区」档，不提供任何以 sha 为键的交互；
- `GitPanelViewHost` + 分档标签条：工作区 ✅ / 提交图 ✅ / 引用树·文件历史 标「待接入」，
  点进去是如实说明（不是死按钮）；两个宿主都改用它。

⑧ **文档收束**：`git-mode-design.md` 重写为 **Git 模式唯一的开发进度与设计文档**
（产品判断 / 现状 / 形态与动效 / 可视化 / 决策台账（生效 + **已废弃并丢弃**）/ 引擎缺口 / 路线图 /
登记清单 / 未决）；`git-version-tree-design.md` 收敛成指向它的指针页（旧链接不断）；
`docs/README.md` 索引两行并一行。**丢弃的落后决策**：全屏工作台 + `RepoRoute.GitWorkspace` 那套登记、
虚节点方案 B/C、缓存三选一的对比表、D11「不做 merge/rebase」旧措辞。

`tools/i18n/check-i18n.py --min-coverage 100`（新增 7 条中英资源）· `:app:testDebugUnitTest`（839 → 850 例）·
`assembleDebug` 通过。versionCode **195 → 196**（一次提交 +1）。

### 1.0.93

**Git 模式：设计三轮落账（数据面三条决策 / 虚节点「画」/ 气泡多档面板 + 框换框动效 /
D11 拆 merge 与 rebase / 缓存不另建）+ 阶段 0 落地（面板三档 + `PanelSwitcher` + 「工作区」档）**。

**Git 模式：设计三轮落账（数据面三条决策 / 虚节点「画」/ 气泡多档面板 + 框换框动效 /
D11 拆 merge 与 rebase / 缓存不另建）+ 阶段 0 落地（面板三档 + `PanelSwitcher` + 「工作区」档）**。

产品对设计稿未决问题的三轮答复，逐条折进
[`git-version-tree-design.md`](git-version-tree-design.md) / [`git-mode-design.md`](git-mode-design.md)：

① **数据面三条**：文件历史**要**本地 `log -- path` 兜底（已加深走本地：离线、无 API 限额；REST 兜底；
未加深给「加深克隆」入口）；图谱**不设上限**（head 全取、「加载更早」不限次数）；tag **取全字段**
（`name` + `sha` + annotated 的 `tagger` / 时间 / 说明，非 annotated 留空）。两条口径写死：
**不设上限 ≠ 一次拉完**（分页照旧，尾部必须显示「已加载 N 条 · 更早历史未加载」，不许把截断画成尽头）；
体积可增长但**必须有清理出口**。

② **虚节点拍板「画」（方案 A）**：目标是工作台，多一个浅色节点值得。规格定死 —— HEAD 之上、
虚线 + 半透明、不画 sha；「工作区改动 + 索引已暂存」**合成一个**节点（stash 不进图）；
`dirty` 0 ⇄ N 走元素级淡入淡出（不播换页动画）；点它进「工作区」档；
因无 sha，**详情 / 复制 sha / 对比 / 回滚一律置灰并说明原因**。

③ **Git 模式形态拍板：不做全屏页、不跳页面** —— 现有那枚 Git 气泡的展开面板就是工作台，分三档
（折叠手柄 / 动作列表 / 视图），四档视图在**弹窗内部**换框。设置 → 本地仓库页头新增「管理」入口
（→ 本地仓库内容管理页：**按仓库**看占用并清理）；**登记一条后续问题**：本地仓库列表本身
「没按语义边界区分、太丑」，要重绘，但**不能硬加边界** —— 等动作收敛完再动。

④ **D11 拆开 merge 与 rebase**：merge **只新增提交、不改写历史**，与 D11 不冲突 —— **允许**；
仍禁 rebase / amend 已推送 / 强推。冲突的交互定为**冲突弹窗 → 详情对比页**，
且**弹窗出现的那一刻就开始预解析**（ours / theirs / base 的 diff 与冲突清单），
用户点进去内容是现成的（预解析契约写在 `git-mode-design.md` §6.4）。

⑤ **缓存拍板选 A**：不另建 Room / JSON 缓存 —— 应用本身是本地优先的实现，**本地仓库对象库就是缓存**
（配合 `fetch_deepen`：离线、无 API 限额、git 自己压缩与 gc）；「占用」= 本地仓库本身的体积，
清理走 ③ 的「管理」页。三个选项的对比留在 `git-version-tree-design.md` §4.1，免得以后重新讨论一遍。

⑥ **阶段 0 落地**（代码，零 Rust）：

- `ui/repository/GitPanelStage.kt`：三档一个 sealed 状态（`Collapsed / Actions / View(kind)`），
  不再是两个 Boolean（非法组合与「先设哪个」的时序问题；消息页显示模式两个入口各持一份 `remember`
  的教训）+ 纯函数 `panelDepth` / `panelBack` / `panelDirection`；
- `ui/navigation/PageTransitions.kt` 新增 **`PanelSwitcher`**：进档 / 退档复用
  `pageEnterTransition(±1)`（滑入容器 1/10 + 淡入 220ms、旧内容原地淡出 100ms），
  同层 fade-through（110 → 延迟 → 180，两段不重叠）；容器尺寸
  `animateContentSize(tween(220, EnterEasing))`；与另两个切换器一样下发 `LocalPageActive`
  （`PageTransitionsTest` 的钉子从「两个切换器」扩到「三个」）；
- `ui/repository/GitWorkspacePanel.kt`：「工作区」档 = 分支 / 领先落后 / 上游 / **改动文件清单**
  （`LocalRepoGitState` 现在带 `dirty`，徽标与清单同源）+「刷新」「同步」两个真能用的胶囊；
  提交 / 推送 / 合并入口按阶段接入，**如实写在面板里**，不放点了会跳到别处的假按钮；
  提交图 / 引用树 / 文件历史三档仍是 `available = false` → 渲染成「还没落地」的占位；
- 两个宿主（代码页 `CodePageGitPanel`、文件页）都用 `panelBack` 逐档退（返回键三层：视图 → 动作列表 →
  收起 → 页面），源码级钉子盯着别只改一边。

`tools/i18n/check-i18n.py --min-coverage 100`（新增 8 条中英资源 + `strings.tsv`）·
`:app:testDebugUnitTest`（839 例；新增 `GitPanelStageTest` 7 例、`PageTransitionsTest` 面板过渡 1 例）·
`assembleDebug` 通过。versionCode 194 → 195（一次提交 +1）。

### 1.0.92

**分叉决策页不再承诺「到桌面端解决」；新增《仓库内 Git 模式》设计稿（IA 重定 + 冲突解决 + 引擎缺口）**。

① **文案修正**：仓库在 1.0.91 起位于内部存储（`noBackupFilesDir/repos`），分叉决策页那句
「请复制仓库路径到桌面端解决」**彻底不可兑现**（外部存储时代在 Android 11+ 上其实也访问不到，
只是没人挑明）。四处文案一起改：

| 资源 | 原文案 | 新文案 |
|---|---|---|
| `action_keep_local_for_now`（原 `…_desktop`） | 保留本地提交，引导桌面解决 | 保留本地提交（暂不处理） |
| `note_keep_local_workspace` | …请复制仓库路径到桌面端解决。 | …远端不动，App 也不删除任何数据。App 不做 merge / rebase：这条分叉需要你自己决定怎么合（改动可逐文件查看 / 复制）。 |
| `state_kept_local_for_now`（原 `…_desktop`） | 已保留本地提交 · 引导桌面解决 | 已保留本地提交 · 远端未动 |
| `action_keep_local_only`（原 `…_and_desktop`） | 保留并引导桌面 | 保留本地 |
| `confirm_discard_unpushed_body` | …建议先到桌面端备份。 | …App 不提供导出，请确认这些改动已不再需要。 |

**注意这条修正改变了承诺的口径**：以前是「有出路（桌面端）」，现在是「如实说明没有出路」。
「把仓库整体取走」（导出 zip / 分享）**没有做**，已登记进 `git-mode-design.md` §11 未决问题 ——
要做出路得单独立项，别把它当成漏掉的文案。

② **新增 [`git-mode-design.md`](git-mode-design.md)（草稿 · 未落地）**：把「Git 工作在哪里做」重新定一次。
产品判断（2026-09）：设置里的本地仓库列表只适用于**直观统筹**（拉了哪些、什么状态），
真正的版本管理 / 树可视化 / 协作 / 提交 / 提交合并 / 冲突解决必须回到**仓库内的 Git 模式**里做。
文档给出：三处半成品宿主（代码页 Git 球 / 文件页 Git 球 / 本地仓库页行内动作）收成一个全屏工作台、
四档视图（提交图 / 引用树 / 文件历史 / 工作区）、操作面三档分层（工作台 / 决策页 / 明确不做）、
设置列表的收敛方案与**过渡期双入口**规则、冲突解决的完整路径（今天 App 里**走不到**冲突 ——
pull 只 FF、不做 merge，所以这是**能力缺失**而不是 UI 缺失：一次性列出 6 个合并接口 + 5 个冲突接口）、
引擎缺口表（8 项，含是否要重建 `.so`）、六阶段落地与验收，以及 8 条待拍板问题
（其中 D11 边界「允许 merge、仍不做 rebase」是冲突解决规模的前提）。
同时把 `git-version-tree-design.md` 重新定位为**它的可视化子设计**（图怎么画），
并在 `docs/README.md` §五 索引登记。

`tools/i18n/check-i18n.py --min-coverage 100` + `:app:testDebugUnitTest` 通过。
versionCode 193 → 194（一次提交 +1）。

### 1.0.91

**兼容处理：本地仓库搬到内部存储（绕开外部存储那棵 FUSE 子树的锁文件不兼容）+ 锁文件失败现场取证。1.0.90 留下的「未解」到此闭环**。

① **锁文件名终于露出来了**。1.0.90 的 beta 在真机上复现，失败原因不再被截断，锁文件是
`.git/HEAD.lock`：

```
failed to lock file '…/Android/data/com.branchbase/files/repos/SunsetRNE/Branchbase-Android/.git/HEAD.lock' for writing
```

一次 clone 会把 `HEAD` 写**两次** —— `git_repository_init` 建仓库时写一次（unborn HEAD），
收尾 `git_repository_set_head` 再写一次（libgit2 `clone.c` 的 `update_head_to_new_branch`）——
第二次撞上第一次留下的 `.git/HEAD.lock`。而同一台机器上，ext4（容器里 `/tmp`）与
`/sdcard/Download`（**同一个 FUSE、另一棵策略子树**）用同一份 libgit2 都克隆成功，
只有「App 私有的外部存储目录」必现。结论：**问题在这棵 FUSE 子树对 git 锁文件语义的兼容性**，
不在 libgit2 的用法上。

② **为什么不能只修 clone**：git 的每一次写都是「建 `<path>.lock` → 写完 rename」。
这条路不兼容，坏掉的就不只是 clone —— commit / pull / push 迟早会坏在 `.git/index.lock`、
`.git/refs/…lock` 上。所以把仓库根目录整体换到**内部存储** `noBackupFilesDir/repos`（`/data` 分区，ext4）：
`LocalRepos.base()` 改写 + 启动时**一次性搬迁**外部存储时代的仓库
（`migrateFromExternal`：跨文件系统时递归复制 + 删源，同名目标不覆盖，失败保留原目录、下次启动继续；
全部搬完才写标记）。结果落一行 `[本地] [Repos]` 日志（根目录在哪、这次搬了几个）——
下一份日志包能直接看出仓库落在哪。

用 `noBackupFilesDir` 而不是 `filesDir`：仓库可能几百 MB，而 `filesDir` 会进云备份 / 设备迁移
（`res/xml/backup_rules.xml`）—— 外部存储时代它不参与备份，换过来不该顺手改掉这条语义。
代价：仓库不再落在能用文件管理器翻到的目录里。但在 Android 11+ 上 `Android/data/`
本来就不对文件管理器与 MTP 开放，这条「路径可被桌面端访问」的承诺早就是空的。

③ **引擎侧加现场取证**：clone 失败时先 `clear_stale_locks`（只扫 `.git`、跳过
`objects/`/`modules/`/`lfs/`、只删普通文件），把「清掉了哪几个 `.lock`」写进错误文案。
这一条是给**下一次**用的：清单为空 ⇒ 锁是文件系统层面的假象（重试无用，得换文件系统）；
清单非空 ⇒ 真有残留文件。两种可能的处置完全不同，文案必须能区分。

新增/改动：`core/LocalRepos.kt`（内部存储 + `migrateFromExternal` + `moveTree`/`copyTree`，
5 例单测 `LocalReposMigrationTest`，含**源码级钉子：`base()` 不许改回外部存储**）、
`MainActivity.kt`（启动后台迁移 + `[Repos]` 日志）、`core/src/git/mod.rs`
（`clear_stale_locks` + `map_clone_error` 现场清单，新增 3 例单测）、
`docs/specs/local-git-engine-design.md` §4.2（事故闭环记录）。

`cargo test`（78 单测 + 4 集成）+ `:app:testDebugUnitTest` + `tools/i18n/check-i18n.py --min-coverage 100`
通过。versionCode 192 → 193（一次提交 +1）。

### 1.0.90

**「拉取仓库」从小字提示改成带真实进度的模态弹窗；clone 的目标目录与失败清场收口到引擎；失败原因不再被截断**。

起因是一份真机日志包（1.0.89 / OnePlus PJD110 / Android 16）：两次拉取都失败在同一句话上 ——

```
00:09:39 [远端] [libgit2] git clone SunsetRNE/Branchbase-Android 失败：未知错误: clone 失败:
         failed to lock file '/storage/emulated/0/Android/data/com.branchbase/files/repos/SunsetRNE/Branchbase-An
```

① **进度：从「一行小字」改成模态弹窗**。旧实现在列表上方挂一行「正在克隆…」+ 一闪而过的 Snackbar，
两个后果都很实在：浅 clone 在手机上要几十秒，**正常但慢**与**已经卡死**在界面上长得一模一样；
失败原因活不过三秒，而它恰恰是用户唯一能拿去判断「要不要重试 / 反馈什么」的东西。
现在引擎把 libgit2 的 `transfer_progress` / checkout 回调写成一份进程内快照
（新增 `core/src/git/progress.rs`，阶段契约 `idle/connect/receive/resolve/checkout/finalize/…`），
JNI 加两条只读接口（`nativeGitCloneProgress` / `nativeGitCloneCancel`），Kotlin 每 200ms 轮询一次：

| 弹窗上有什么 | 数据来源 |
|---|---|
| 确定进度条（阶段加权 5% → 70% → 85% → 99% → 100%） | `received/total` → `indexed/total` → `checkoutDone/checkoutTotal` → 收尾 |
| 阶段文案（连接远端 / 接收对象 142/380 / 解析增量 / 检出文件 / 写入引用） | `phase` + 三个计数，唯一真源 `clonePhaseText()` |
| 已接收字节数 | `bytes` |

**分母未知（远端没报总数）时给不确定进度条，不编百分比** —— 真机上「进度条冲到 100% 然后不动」
比没有进度条更让人以为卡死。运行中**不可点外部 / 不可返回键关闭**（关掉不等于停止），
要停只有「取消」：libgit2 没有取消句柄，唯一的中断点是回调返回值，所以先显示「正在取消…」，
等引擎真的停下。失败态**停在原地**把原因整段摊开，并给「重试」。

② **诊断：clone 的失败原因不再被单独截短**。上面那条日志恰好 **120 个字符** ——
`gitCloneDetailed` 当时写的是 `.take(120)`，**切掉的正是锁文件名**（唯一能定位「哪个文件锁上了」的线索）。
现在与其它写操作统一走 `engineErrorOrNull`（300 字符），并由源码级钉子
`CloneErrorDiagnosticsTest` 钉住（谁再把它单独截短，单测就红）。

③ **引擎侧的三条规约**（`core/src/git/mod.rs` 的 `clone_repo` 文档注释里是完整版）：
目录预检（**含 `.git` 的目录拒绝且一个字节都不动**；不含 `.git` 的半成品目录整体删掉重建 ——
旧 UI 用 `target.exists()` 一律回「已存在」，用户除了手动去文件管理器删没有别的出路）；
失败即清场（半个 `.git` 既不能用、又挡住下一次 clone）；锁文件报错保留完整路径并附一句可照做的处置。

**未解（已登记，不许读成已修好）**：`failed to lock file` 的**根因**。
失败后目录被 libgit2 自己删干净、两次尝试都复现，说明锁文件是**同一次 clone 内**留下的、
不是上一次的残留；而容器里按 ext4 / `/sdcard/Download` / 同 uid 三种配置都**复现不出来**
（分别成功），只有 App 自己的 `Android/data/<pkg>/files/repos/…` 会失败 ——
所以这一版给的是「更好的诊断 + 能重试 + 不留半成品」，不是根因修复。
`local-git-engine-design.md` §4.1 / §8 已按这个口径登记；下一次日志会带上完整路径，
届时可以定位到具体是哪个 `.lock`。
→ **已闭环（1.0.91）**：锁文件是 `.git/HEAD.lock`（一次 clone 写 HEAD 两次），
兼容处理是把仓库搬到内部存储 —— 见 1.0.91 条目与 `local-git-engine-design.md` §4.2。

新增/改动：`core/src/git/progress.rs`（新文件，6 例单测）、`core/src/git/mod.rs`（预检 / 清场 / 错误归一 +
8 例单测）、`core/src/bridge/jni.rs`（两条导出）、`CloneProgress.kt`（app 侧进度模型，新，11 例单测）、
`ui/repository/CloneProgressDialog.kt`（新，2 例单测）、`ui/profile/SubPageScreens.kt`（接线）、
`core/RustBridge.kt`（进度 / 取消 / 截断口径）、中英资源 11 条 + `strings.tsv` 同步、
`CloneErrorDiagnosticsTest`（新，2 例）。

`cargo test`（75 单测 + 4 集成）+ `:app:testDebugUnitTest`（826 例，含本次新增 15 例）+
`tools/i18n/check-i18n.py --min-coverage 100` + `assembleDebug` 通过；`.so` 已重建
（`nm` 能看到 `nativeGitCloneProgress` / `nativeGitCloneCancel` 两个新导出）。
versionCode 191 → 192（一次提交 +1）。

### 1.0.89

**沉浸式翻译判定引擎（一致即跳过 / 混排段落匹配性翻译）+ 混排使用规则；Git 操作管理的三处状态缺陷修复 +「版本管理树」设计草稿（未落地）**。

原先的判定只有一条口径：段落里「最长连续拉丁字母 ≥ 3 且汉字占比 ≤ 一半」才翻。它有两个后果：

① **一致的内容会被再翻一遍**。中文段落偶尔漏过阈值，服务端把原文原样还回来（没翻、
专有名词、from/to 写反），页面照样插一张**与原文逐字相同**的卡片 —— 用户看到的是
「翻译坏了」，而且每次重开页面都要把同一段再问一遍。现在译后会做一次**一致校验**
（大小写 / 全角半角 / 零宽字符 / 首尾标点都不算差异），一致的段落不插卡片，
并记进**判定缓存**：同一段在这个进程内**连请求都不发**（`Translator` 的不变式 3）。

② **汉字占比超过一半的段落整段被放弃**，于是段内真正需要翻的东西（`pnpm workspace`、
`pull request`）永远翻不出来。现在判定分三条规则（`TranslateDecision.kt`，
纯函数 + `TranslateDecisionTest` 27 例）：

| 条件 | 结论 |
|------|------|
| 段内没有需要翻的内容（无外语字母，或只有 `CI` / `a` / `3D` 这类零碎外语） | **一致 → 跳过** |
| 外语为主（目标文字占比 ≤ `hanRatioMax`，含整段外语） | **整段翻**（旧行为不变） |
| 目标文字为主、段内确有需要翻的片段 | **匹配性翻译**：只翻片段，按「片段 → 译文」配对展示 |

配套的几处：

- **片段切法**：连续外语字母吸收**夹在中间**的空格/标点/数字 —— `npm run dev` 是一个片段
  而不是三个词（逐词送翻会得到「npm 运行 开发」这种读不通的东西）；按出现顺序去重；
  片段本身与原文一致时不成对（`Docker → Docker` 没有信息量）；片段数 > `maxMatchParts`（6）
  说明这段其实以外语为主，回退整段翻。每个片段各自进缓存（同一片段全站只翻一次）；
- **判定在「占位符保护视角」下做**（与「保护代码与链接」开关无关）：URL / 行内代码 /
  `@提及` / 提交 SHA 在判定眼里是中性字符。少了这一层，`详见 https://… 的说明` 会被判成
  「有需要翻的内容」，片段是 `https`；
- **使用规则进设置页**（设置 → 沉浸式翻译 →「中英混排」，落盘键 `translate.matchPolicy`）：
  只翻外语片段（默认）/ 整段一起翻（旧行为，用于对照）/ 中英混排不翻（最省额度）。
  规则真源仍是 `PageRules`，随设置注入 `window.__bbTranslate.rules`，页面脚本的镜像
  （`01-core.js` 的 `analyze()`）与原生侧逐区间对齐（`isLatinLetter` 的区间是写死的，
  就是为了这份镜像）；
- **展示**：译文容器带 `data-bb-mode="match"`，里面是一组「原文片段 → 译文片段」
  （箭头与间隔号由 CSS 画）；仅译文模式藏掉原文片段只留译文；换目标语言 / 重扫是覆盖而非追加；
- **协议细分**：一批产物的元素变成混合类型 —— `""`（判定跳过）/ 字符串（整段译文）/
  对象（匹配性译文）/ `null`（翻译失败，`TranslatePagePayload`）。**`""` 与 `null` 必须分开**：
  页面靠「一批里一段都没插进去」判断服务不可用，而判定跳过也会「一段都没插进去」——
  混在一起时，一页全是中文的正文会被误报成「翻译失败」（旧脚本只看空串，所以这条同时改了
  `01-core.js` 的 `pump()`）；
- **可观测**：设置页多一行「本次运行判定：跳过 N 段 · 匹配翻译 N 段（N 对片段）」，
  每批的日志汇总也带上「判定跳过」与「匹配段数」（`TranslateStats` 新增 4 个计数）；
- **设置页新增一组三选一**（`ModeOptionRow`×3），中英资源成对新增 8 条（`strings.tsv` 同步）。

模块改动：`TranslateDecision.kt`（新）、`TranslateTextPolicy.kt`（收成文本原语 + 布尔入口）、
`Translator.kt`（`translateOne` / `translateBatch` 返回 `ParagraphTranslation`，
旧的 `translateParagraph` / `translateAll` 一并移除）、`PlaceholderGuard.restorePartial`、
`TranslatePagePayload`（新）、`01-core.js` / `02-dom.js` / `translate.css`；
app 侧 `ReadmeWebView`（编码改走模块）、`TranslateSettingsScreen`。
新增/改写单测：`TranslateDecisionTest` 27 例、`TranslatorTest` 21 例、
`PlaceholderGuardTest` +2、`TranslatePageProtocolTest` +3、`TranslatePageDomTest` +2。

**Git 操作管理（同版第二部分）**。三处缺陷是同一类坏法：**操作成功但界面不跟着变、
失败了却不知道原因**。单看都不致命，但它们会让用户对本地仓库的每一次操作失去信任
（「到底生效没有」），所以排在「版本管理树」面板之前修 —— 面板会把它们从「偶发」
变成「每次操作都看得见」。

① **文件页 Git 徽标提交后不刷新**：`rememberLocalRepoGitState(repo)` 的 tick 恒为 0，
本地提交成功后徽标仍是「待推送 0」（用户看到的是「点了没反应」）。现在 tick 有两个来源 ——
本页本地提交成功后 `gitTick++`，以及从子页（分支同步 / 决策页）回来时由
`rememberPageResumeTick()` 触发重读；后者顺带修掉「在同步页切完分支、回到文件页还是旧状态」。

② **本地仓库页分支胶囊陈旧**：`LaunchedEffect(repos)` 以**目录集合**为键，而 `mutableStateOf`
用结构相等 —— 切过分支再回到列表，目录一个字都没变，胶囊一直是旧分支名。
现在键里带上 `page`（回到列表即重读），并在非列表页提前返回：进子页不再白跑 N 次 `gitStatus`。

③ **Git 写操作的失败原因被吞掉**：`gitResetSoft` / `gitResetHardRemote` / `gitAmend` 返回
`Boolean`，把 native 的 `ERROR:…` 就地丢掉，决策页只能说「XXX 失败（原因见日志）」——
而**日志里没有那条原因**。现在统一成 **`null` = 成功 / 非空 = 原因**
（与 `gitPullDetailed` / `gitPushDetailed` / `gitPushSetUpstream` 同一约定），
5 处调用点把原因透进 `failureMessage(action, reason)`；归一化提成顶层 `engineErrorOrNull`，
新增钉子 **`GitErrorConventionTest`** 4 例（成功折叠成 null / 去 `ERROR:` 前缀 / 300 字截断 /
非 `ERROR:` 前缀按成功 —— 最后一条是为了不让行为相对旧实现漂移）。
`error_reset_hard_failed` 资源加位置参数 `%1$s`（中英 + `strings.tsv` 同步）。

④ **「版本管理树」设计草稿入库**：新增 `docs/specs/git-version-tree-design.md` ——
三个已拍板的决策（提交 DAG 图 / 引用树 / 文件历史树**三视图都要**；可视化 + 操作，
危险动作走决策页；接受为「离线 + 完整历史」做加深克隆）、双源分层（远端 REST / 本地 libgit2）、
三个待新增引擎接口（`log_graph` · `fetch_deepen` · `list_tags`）、分阶段落地计划，
以及那份「漏了不会红」的登记清单；同时登记进 `docs/README.md` §五 索引。
**本文是草稿：代码里没有任何实现**（全仓 grep 版本树 / 图谱零命中）。

### 1.0.88

**项目声明改为 MIT；非 MIT 的第三方内容单独声明来源**（治理，非功能改动）。

原先 README 的「许可证」一节写着「（待补充）」，仓库里既没有 `LICENSE`，也没有任何第三方声明 ——
而这期间已经引入了两处**非 MIT** 的内容，一起打进 APK：`:editor` 封装的 Sora Editor 是
**LGPL-2.1**，Rust 侧 vendored 编译的 libgit2 是 **GPL-2.0（附 LINKING EXCEPTION）**。
没有声明的后果不是「不好看」，而是**义务跟着二进制走、仓库里却查不到任何依据**。

新增两份文件，并把规矩写死：

- **`LICENSE`**：标准 MIT 全文（`Copyright (c) 2026 SunsetRNE`）。
- **`THIRD-PARTY-NOTICES.md`**：分两类列非自研内容 ——
  **§一 vendored**（本体在仓库里的文件：Feather Icons 的 `git-branch` 图标、按 Primer 裁剪重写的
  `github-markdown-light.css`、`README_DARK_CSS`、Primer 令牌、通知小图标的 `file_download` 形状），
  **§二 构建依赖**（会进 APK 的二进制：AndroidX / Compose / Material 3 / Room / Coil / coroutines 为
  Apache-2.0，JUnit 为 EPL-1.0（仅测试），org.json 为 Public Domain，Rust 侧 197 个 crate 为
  MIT 或 Apache-2.0 系）。规则是**每一条都要指到证据**（Gradle 缓存的 POM `<licenses>`、
  crates.io 的 `license` 字段、libgit2 的 `COPYING`、`openssl-src` 的 `LICENSE.txt`），
  取证口径写在该文件 §三。

两处非 MIT 的合规姿势也写进 §2.1，避免后来者「顺手改用法」把它破坏掉：
Sora Editor 以**未修改的库 + 动态链接**使用（第三方库只在 `:editor` 声明，换库/删除只动一个模块）；
libgit2 的**链接例外**明确允许链接进其它程序并分发，本项目未修改其源码。
另加一条维护规则：新增非宽松许可的依赖（GPL/AGPL/SSPL…）必须回该文件单列一行，
不允许用「见 Cargo.lock」含糊带过。

配套（用户可见）：README「许可证」一节补齐（MIT + 两处非 MIT 的表格 + 名称/图标不在授权范围的说明）；
关于页新增「开源协议 MIT」与「第三方声明」两个入口（直达仓库根那两份文件）——
用户装的是 APK 而不是仓库，声明得能在 App 里点到。新增两条资源（中英成对）。

`assembleDebug` + `testDebugUnitTest` + `tools/i18n/check-i18n.py` 通过。versionCode 189 → 190（一次提交 +1）。

---

### 1.0.87

**设置页行尾对齐 + 消息页两处设计修正 + 英文模式翻译收口**（真机截图反馈，四件事一次提交）。

**① 设置页「圈起来的 `›` 每行一个位置」—— 主轴权重盒缩到了文字宽度。**
截图里同一个 `›` 在「日志」行紧跟名称、「语言」行跟在值后，只有说明折行的「Git 代理」才碰巧贴右。
根因是 `Modifier.weight(1f, fill = false)`：`fill = false` 的权重盒只占**文字宽度**，
没花掉的份额变成**行尾空白**（`Arrangement.Start` 把空白留在最后），
于是排在它后面的值列与尾控件（`›` / `Switch` / 分段控件 / 胶囊 / 「去设置」）全部停在文字后面。
`SettingsRow.kt` 四处改 `weight(1f)`（`SettingsText` 名称列、`NavRow` / `DisabledNavRow` 内层 `Row`
与其原因列、`AccountRow` 名称列）。**名称/值的上限、折行宽度、省略阈值都没变** ——
值列右缘落到文本块末尾，尾控件落到行的 16dp 内边距上（截图里已贴右的 `Switch` 右缘就是那一列）。
钉子：`SettingsSpecTest` 新增 ⑬ 三条（扫**去注释**源码，只钉代码不钉「把坑写下来的注释」）。

**② 消息页「选了平铺，列表还是按仓库分组」—— 显示模式有两个入口，各持一份状态。**
`when (layout)` 四档本来就是对的（`FLAT` 走 `items(rows)`），不生效的是**状态**：
消息页右下角面板与「设置 → 通知 → 通知显示模式」各自 `remember { readNotifLayout(context) }`，
谁后改都不通知对方；而且只在「消息页还活着」时复现（切走再切回页面重建又对了），
属于最难查的「偶尔不生效」。新增 `NotifLayoutRuntime`（`StateFlow`，照 `ThemeRuntime` 的形状），
两个入口读写同一份，`MainActivity` 在 `setContent` **之前** `init`（否则存了分组档的用户会先闪一帧平铺）。
顺带把分类过滤收成纯函数 `notifCategoryBase`：计数与列表原先各写一遍过滤，
迟早出现「面板写 12 条、列表 11 行」——`NotificationCategoryTest` 6 例按「分类 × 本地覆盖」矩阵钉住。
（批量操作的目标集合也一并修正：它从 `items` 反查，而「已完成」的行来自本地归档、根本不在 `items` 里，
批量点下去是静默空操作。）

**③「已完成」缺「丢弃」和「向左滑丢弃不再显示」。**
新增 `NotifDiscard`（键 `notif_discarded`，本地覆盖层同 `NotifReadStore` 的口径）：
远端**不动**（GitHub 没有「永久隐藏这一条」的接口 —— `DELETE /threads/{id}` 是「完成」，
`subscription=ignore` 是「整个仓库/会话以后都别通知我」，都不是用户点「丢弃」的意思）、
本地归档**保留**（撤销只需把 id 从集合里去掉；删归档就找不回来了）、
四个分类 + 面板「过往 Issue」里全部消失、5 秒可撤销。
**不能靠删归档实现丢弃**：远端照样返回这条，删了它会掉回收件箱，看起来像「丢弃反而把它叫回来了」。
手势：已完成分类的归档行恒为已读，「左右滑 = 标记已读」在那里是空操作，
所以那个分类改成**只放开左滑 = 丢弃**（右滑没有可执行动作，放开只会滑出空承诺）；
动作面板里它是唯一的危险色动作，且只在「已完成」出现（放收件箱会与「完成」抢语义）。

**④ 英文界面下仍然漏出来的中文（枚举与参数默认值）。**
真机英文截图里 Theme / Language / Commit mode 都已是英文，只有主题三档、提交模式、通知状态与说明、
「去设置」按钮还是中文。共同点是**都不在 `@Composable` 函数体里**，所以 `extract.py` 一条也抽不到：
`ThemeMode` / `CommitMode` / `NavDestination`（底部导航，含侧边与玻璃两套变体 + 「收藏/固定/新建」气泡）/
`AccountStatus` / `AuthKind` / `ReleaseVariant` / `TaskStatus` / `TaskFilter` / `TlFilter` / `ReleaseType` /
`WatchLevel` / 复刻被拒原因，以及**参数默认值**里的 `DisabledNavRow(fixLabel)`、
`DangerConfirmCard(title)`（8 个调用点全不传）、`AppIcon(contentDescription)`（4 个调用点全不传）、
双击退出的 Toast。改法照 i18n 规范 §5.1 路径 A′：模型只带 `@StringRes`，解析留给调用方；
日志专用名另立 `logLabel`（约定固定中文）；未知值原样透出改用 `LocalizedText(raw = …)`。
顺带把设置「通知」行按 §4.3/§6.3 补成**状态胶囊 + 状态驱动的出路按钮**：
能弹授权框是「开启」，被系统关掉是「去设置」（写死「开启」时，系统里已关通知的用户点下去毫无反应）。
中英资源 1432 / 1432（覆盖率 100%）。钉子：`I18nUiTextTest` 4 例
（已资源化的界面文件不许再出现中文、`values-en` 条目值不许是中文、这批新键中英成对且值不同）。

**顺带**：`RepoViewerRelationTest` 的复刻原因断言改钉资源 ID（不再钉中文字面量 ——
后者每抽取一次就假红一次）；`SigningVerifyTest` 适配 `verifyCopy(variantLabel: String)`。
剩余待资源化的界面文案（`category=ui` 75 条 / `error` 36 条）与下一批入口记在
`docs/specs/i18n-migration.md` §十二。

`assembleDebug` 通过。versionCode 188 → 189（一次提交 +1）。

---

### 1.0.86

**修消息列表「已读」常驻透出 —— 滑动提示与标题、图标叠在一起**（真机截图反馈）。

`SwipeToReadRow` 的滑动提示（「✓ 已读」＋ 12% 蓝底）画在 `SwipeToDismissBox` 内容的
**之下**，本该只在左右滑时露出来。它常驻可见的根因是**内容层背景全透明**：
`NotificationRow` 的底色写成 `if (selected) Blue500 6% else Color.Transparent`，
而前一轮「未读不铺底」的修正（原型里给未读行铺 4% 蓝底是净负收益 —— 一屏里未读常是多数，
整片都「被高亮」反而更难分，见该处注释）把原本挡着的底色也一并去掉了。
改前有底色挡着、改后全透，滑动提示就直接透出来，看着像「已读」两个字和标题、图标重叠。

修法：在选中色**之前**先铺一层不透明的页面底色。它视觉上等于没有（与页面同色），
作用只是把滑动提示挡回内容下面；选中色照旧叠在它上面，视觉与改前一致。

**「不铺底」不等于「背景可以透明」** —— 这是这次真正要记住的一条：`SwipeToDismissBox`
的 `backgroundContent` 始终绘制在内容之下，凡是用它的行，内容层必须是**不透明**的。

顺带核过其余三个会「露出下层」的口子，都不成立，无需改：
FLAT 布局行与行之间无间隙（`Column { rowContent(n); RowDivider() }`）；
分组布局那 2dp 间距是**容器级** `Arrangement.spacedBy`、在 `SwipeToDismissBox` 之外；
按压缩放是 0.985（约 1dp，可忽略）。圆角两边都是 8dp，吻合。
`SwipeToDismissBox` 全仓只此一处（其余 `Color.Transparent` 都不在滑动容器里）。

`assembleDebug` 通过。versionCode 187 → 188（一次提交 +1）。

---

### 1.0.85

**界面语言体系落地：中英双语 + 语言切换页；硬编码中文全量资源化**（功能 + 工程治理）。

改造前 `res/values/strings.xml` 里只有 `app_name` 一条，界面文案全部以**中文字面量**写在
Composable 里。代价有两层：加一种语言等于把界面重写一遍；更要命的是**文案改不动**——
一句提示里的错别字要翻遍源码，而「提示语在某个分支下不对」这类问题无法用「换语言试试」定位。
现在支持 **2 种语言**（简体中文为默认、`zh-Hans`；英文 `values-en/`），覆盖率 **100%**。

① **语言清单不在 App 里，在资源目录里**。`app/build.gradle.kts` 开
`androidResources.generateLocaleConfig`，AGP 按 `res/values-*/` 生成 `locales_config.xml` 并挂到
`android:localeConfig`；默认那份是哪种语言由 `res/resources.properties` 的
`unqualifiedResLocale=zh-Hans` 声明（缺了它 `:app:extractDebugSupportedLocales` 直接失败 ——
它只能从目录名看出「有哪些语言」，看不出默认那份）。
于是**加一种语言 ＝ 加一个 `values-xx/` 目录**，语言页自动多一个选项，没有第二处要改的清单。

② **语言存系统里，App 不存**（`ui/settings/AppLanguage.kt`）。没有 prefs 键、没有 DataStore、
没有内存状态，每次现读 `LocaleManager`（API 33+）。收益不是省几行代码，而是**消灭一整类闪烁**：
不存在「异步读出来才知道该用哪种语言」，也就没有「首帧先渲染中文再跳英文」的窗口。
低于 33 没有这个能力，于是语言行**整行不出现**而不是置灰 —— 规范 §3.2.1 对「仓库凭据」用的是同一条
道理：禁用行必须给「怎么才能开」的出路，而这里的出路是换台新手机，不属于设置页能代办的事。
语言行的**名称用母语自称**（`English` 而不是「英语」）：用户在看不懂当前界面语言时也必须能认出
自己那一行；**说明用当前界面语言的他称**，两者相同时不给说明（否则就是用说明复述名称）。
第 2 条同时是**翻译完成度的门控**：`values-en/` 不存在时清单里只有默认语言，入口自动隐藏。

③ **切换不重建 Activity**。`AndroidManifest` 给 `MainActivity` 声明
`configChanges="locale|layoutDirection"`：框架把新 Configuration 应用到 Activity 的 Resources，
Compose 侧 `LocalConfiguration` 跟着更新、`stringResource` 自动取到新文案 ——
导航记忆、各页取数状态、WebView 滚动位置都不丢。

④ **资源化的三件基础设施**：

- `LocalizedText`（`ui/LocalizedText.kt`）—— 模型层与渲染层之间的「资源 ID + 参数」载体，
  支持**参数嵌套**（`LocalizedText(R.string.last_used_at, listOf(shortTime(iso)))`：把一个 helper 的
  结果拼进句子，语序仍由资源的 `%1$s` 决定）、**`raw` 原样透出**（后端新增的事件类型不被吞掉）、
  以及**复数**（`LocalizedText.plural(R.plurals.x, n, …)`）。中文只有 `other`，英文要分
  `one`/`other`（`1 minute ago` / `2 minutes ago`）—— 复数只能靠 `<plurals>` 表达。
  本体**不依赖 Compose**（`resolve(context)` 只认 `Context`），`@Composable` 的便利扩展单独放在
  `LocalizedTextCompose.kt`，这样模型类型才能留在纯 JVM 单测里被断言。
  ⚠️ 复数**只能经工厂入口构造**：`res` 是 `Int`，编译器和 lint 分不出它装的是 `<string>` 还是
  `<plurals>`，直接传 `quantity` 会到运行时才炸（`getQuantityString` 抛
  `Resources$NotFoundException`）。
- `Feedback(text, ok)`（`ui/repository/Feedback.kt`）—— 修掉一类**静默错色**：原先有两处用
  `it.startsWith("已")` 判断操作结果的语气，判据是**文案本身**。文案一旦抽成资源、界面切英文，
  这个判断永不成立，**成功提示会全部渲染成红色**。改用产生方给出的 `ok` 后还顺带修了一个
  **中文下就已经错**的：`state_default_branch_changed` 的文案是「默认分支**已**改为 %1$s」，
  首字是「默」不是「已」，这条成功提示一直被渲染成红色。
- **库模块资源带模块前缀**（`downloader_` / `imageviewer_`）。不是洁癖：库模块资源会与 `:app`
  **合并**，而 `action_close`、`label_image` 这类通用名在 `:app` 里已被占用 ——
  同名会被 `:app` 覆盖，值一旦不同就是「改了库模块却不见效」。
  `:imageviewer` 此前**没有 `res/` 目录**，这次从零建立。

⑤ **术语约定：中文侧 `issue` → 「讨论」**（英文侧保持 `issue`）。共 21 条资源**值**，
不动资源名（改名会连带改所有引用点）。**刻意保留两处**：
`login_key_scopes_bullets` 里的 `Issues` 是 GitHub 细粒度 token 界面上真实存在的**权限名**
（换成中文用户就找不到该勾哪一项）；`type:issue` 是 **GitHub 搜索语法**，不是给人看的文案。
另有一类永远不动：`when (state)` 匹配的是 **API 返回值**（`open`/`closed`/`merged`/`draft`），
与界面语言无关。

⑥ **校验进 CI**。`tools/i18n/check-i18n.py` 跑在两个工作流的**环境准备之前**（只解析 XML，几毫秒），
查结构与覆盖率、占位符一致性与格式串完整性（`%1%1$s` 这种只比集合查不出来）、`translatable` 一致性、
**跨模块语言子集**（库模块的 `values-xx/` 必须是 `:app` 的子集 —— `localeConfig` 按 `:app` 的 res 生成，
只在库模块加语言会「通知是德文、界面是中文、语言列表里还没有德语」）、以及**复数不变量**。

**现状与后续**（体系、范式、纪律、踩过的坑、剩余工作）全部收在
[`i18n-migration.md`](i18n-migration.md) —— 这份版本记录不重复它。

数字：`:app` 资源 **1384** 条（`values-en` 1383/1383 · **100%**，差 1 条是 `app_name` 标了
`translatable="false"`）；`:downloader` 27/27；`:imageviewer` 6/6。
生产代码剩余硬编码中文 **923** 条，其中 **206** 条是日志与设备信息，**按约定保持中文**
（翻译它会让 `tools/perf/frame-baseline.py` 的正则失配），不计入待翻译量；
其余 **717** 条需要接口改造（不在 `@Composable` 内、也拿不到 `Context`）——
**补翻译表推不动它们**，路线见 `i18n-migration.md` §5.1 A′ / §5.4 C′。

钉子：`StateLabelTest` 3 例（「未知状态返回 `null` 原样透出」这条语义，断言的是**资源 ID** 而非文案）；
`AppLanguageTest` 6 例（只钉**关系** —— 名称用母语自称、说明用他称、两者相同时不给说明，
不比对具体译文，避免跟 JDK 的 CLDR 版本一起假红）；
`NotificationModelsTest` 的相对时间断言从钉字面量（`assertEquals("5 分钟前", …)`）改成
钉 `res` + `quantity` + `args` —— 文案搬家不再假红。
app + downloader **835 例全绿**；`assembleDebug` 通过；`check-i18n.py --min-coverage 100` 通过。
versionCode 186 → 187（一次提交 +1）。

---

### 1.0.84

**「添加账号」修好了；返回落点改回你离开的那一页**（用户验证 + 反馈）。

1.0.83 的改法生效了 —— 用户确认「正常弹出相应的添加页面」，真机日志也对上
（`01:20:27 点「添加账号」` 之后新增欢迎页接管）。前四版都栽在同一个假设
（「某个状态变了，根布局会按我想的方式重渲染」）上，改成**状态机换页**之后这个假设不再需要。

用户同时提了一个体验问题，且判断是对的：**返回后落在个人页主页，而不是刚才的账号管理页**。
根因不是渲染，而是这次改动的一个必然副作用：

- 「添加账号」的登录页要整屏接管 ⇒ `state` 从 `LoggedIn` 变成 `AddAccountWelcome` ⇒
  `LoggedInGate → MainScreen` **整棵子树被销毁**；返回时重建，`selected` / `showProfile` /
  `subPage` 全部回到初始值。

修法：新增 `MainNavMemory`（进程内寄存点，与 `AddAccountFlow` 同一模式 —— 不受子树销毁影响）。
账号页在点「添加账号」前寄存「我在哪」，`MainScreen` 返回时**消费一次**并恢复：

| 寄存内容 | 为什么 |
|---|---|
| 所在 Tab | 用户可能从消息 Tab 进来的 |
| 是否停在个人页 | 它是个人页子页路由的入口，只存 Tab 不够 |
| 个人页的子页名（String） | 用名字存，`MainScreen` 不必依赖 `profile` 模块的私有枚举 `SubPage` |

**必须是「消费一次」**：读完即清空。否则用户下次正常启动还会被拽回「账号管理」——
那只是把「落点不对」换了个方向（这条有单测钉住）。

> 顺带确认 `rememberSaveable` **救不了**这种情形：它的值存在所在那层的
> `SaveableStateRegistry`，那层一销毁注册表就注销了。本仓 `PageTransitions.kt` 的
> `rememberSaveableStateHolder` 保住的是「**保活**的兄弟页之间切换」，与「整棵子树被换掉」
> 不是一回事 —— 这个区分值得记住。

新增 `MainNavMemoryTest` 8 例（含「消费一次即清空」「两个 Tab 都能记」）。
app 90 类 / 784 例全绿；`assembleDebug` 通过。versionCode 185 → 186（一次提交 +1）。

---

### 1.0.83

**「添加账号」第四次 —— 不再与渲染机制较劲，改由状态机换页**（用户反馈 + 真机日志）。

1.0.82 让根布局改走 `LoginViewModel.addingAccount` 这条流。用户装上后日志显示**通道通了**：

```
00:50:28.804  点「添加账号」→ 进入新增登录流程
00:50:28.804  新增流程标记 = true
00:50:28.817  登录根布局：新增流程=true 状态=LoggedIn 接管=false   ← 根布局读到了
```

但 `接管=false`，而 `接管 = addingAccount && state !is LoggedIn` —— 同一行里 `新增流程=true`
与 `接管=false` **同时成立**，是个自相矛盾的读数。无论它是 `LaunchedEffect` 取到了旧闭包，
还是那层条件渲染另有隐情，结论都一样：**我一直在假设「某个状态变了，根布局会按我想的方式
重渲染」**，而这个假设在这棵组合树里不成立（三版三种形式都栽在这上面）。

所以第四次换思路：**让登录状态机自己表达「正在新增」**。

- `LoginState` 新增 `AddAccountWelcome`（depth 与 `Idle` 同档）；
- `addAccount()` 直接把 state 置成它 —— **状态一变，`PageSwitcher` 必然换页**，
  这是本文件里唯一一处被反复验证过的换页机制，不再需要对组合行为做任何假设；
- 根布局里那套「条件渲染替换整屏」整段删除（连同它的诊断）。

顺带堵掉一个同类漏洞：**新增流程里从介绍页按返回会掉到「未登录欢迎页」**。
用户本来登录着，却看到一个「去登录」的界面，而 `Idle` 不拦返回键 —— 再按一下直接退出 App。
`loginBackTarget` 因此加了 `addingAccount` 入参：新增流程里的「介绍页 / 授权中 / 换 token /
2FA / 出错」一律回 `AddAccountWelcome`（填写密钥页仍先回介绍页，两级返回不跳级）。

收尾也统一：`finishAddAccount()` 一次清两条通道（`AddAccountFlow` 真源 + `addingAccount` 流），
否则登录成功后前者清了、后者还挂着 true，下次进账号页判定就不一致。

钉子：`KeyLoginTest` 补一例（新增流程里六个中间态的返回目标 + 不跳级）。
app 89 类 / 776 例全绿；`assembleDebug` 通过。versionCode 184 → 185（一次提交 +1）。

---

### 1.0.82

**「添加账号」第三次仍无响应 —— 改用已验证会重组的观察通道**（用户反馈 + 真机日志）。

1.0.81 让新增流程绕过 `PageSwitcher`、直接渲染欢迎页，并加了两句诊断。用户装上后日志给出
**决定性的半边**：

```
00:12:02.250  点「添加账号」→ 进入新增登录流程
00:12:02.250  新增流程标记 = true              ← 标记确实置上了
              （「登录根布局：…」那一行**一次都没重放**）
```

也就是说：**根布局根本没有因这个标记重组**。而根布局对 `LoginState` 的变化是确定会重组的
（冷启动 `Idle → LoggedIn` 每次都会重绘，日志里那条就在）。诊断代码本身也在部署的提交里
（已核对 `git show`），`Logger` 在 Release 下不过滤 —— 排除了「日志没打」的可能。

结论：那个进程内单例的 Compose 状态，在这棵真实组合树里**没有被订阅到**。
不再继续猜它的原因，改走**已经被证明会触发重组的那条通道**：

- `LoginViewModel` 新增 `addingAccount: StateFlow<Boolean>` 与 `addAccount()` / `endAddAccount()`；
  真源仍只有 `AddAccountFlow` 一处，ViewModel 只是把同一事实转发一次（**不是双写**）；
- 根布局由 `AddAccountFlow.activeState` 改为 `viewModel.addingAccount.collectAsState()`
  —— 与 `state` 同一条流；
- 账号页自己 `viewModel()` 取同一实例（Activity 作用域）来触发。

诊断加厚到三处，下次日志能一路定位：`登录根布局：新增流程=… 状态=… 接管=…`、
`新增流程：接管整屏，渲染欢迎页`、`新增流程标记 = …`。

钉子：`AddAccountFlowTest` 补两条**源码级**断言 —— 根布局必须收集 `viewModel.addingAccount`、
**不得**再直接读 `AddAccountFlow.activeState`（防止以后改回那条不可靠的通道）。

> 顺带修一处被自己碰红的既有测试：`SettingsSpecTest` 要求「二级页的返回目标与路由**同一行**」
> （防止返回目标与路由走散）。我把 `SubPage.Accounts` 那行拆成多行时踩了它 —— 已改回单行，
> 并在代码里留了注释说明为什么不能为了排版拆行。

app 89 类 / 775 例全绿；`assembleDebug` 通过。versionCode 183 → 184（一次提交 +1）。

---

### 1.0.81

**「添加账号」仍无页面响应 —— `AnimatedContent` 的 contentKey 没变，内容不重放**（用户反馈）。

1.0.80 修掉了「自己取消自己」，用户确认「UI 不再变形、按钮有反馈」，但**页面依然不动**。
新加的诊断日志给出了决定性证据：`点「添加账号」` 连打 5 次（23:14:59 → 23:15:03），
每次后面**什么都没有**。

根因在渲染层：新增流程中 `state` 仍是 `LoginState.LoggedIn`（用户本来就登录着），
而 [PageSwitcher] 底层是 `AnimatedContent`，它的 `contentKey` 取的是 `state::class` ——
**key 完全没变**。于是「同一格里把 `LoggedInGate` 换成 `WelcomeScreen`」这件事，
`AnimatedContent` 不会重放内容，界面纹丝不动。

改法：新增流程**不再走 `PageSwitcher`**，在它之前直接渲染欢迎页并 return：

```kotlin
if (addingInProgress) {
    WelcomeScreen(onOAuthLogin = …, onKeyLogin = …)
    return
}
```

这一步只需要「显示欢迎页（选登录方式）」这一格，不需要位移动画，直接渲染反而更贴合语义，
也少一层对 `AnimatedContent` 内部行为的依赖。`LoggedIn` 分支恢复成只剩 `LoggedInGate`。

诊断留档（都做了「只在值变化时记」防刷屏）：
`登录根布局：新增流程=… 状态=… 接管=…` 与 `新增流程标记 = …` 两行 ——
前者证明**根布局有没有读到标记**，后者证明**标记有没有被置上**。
这两句是这类「点了没反应」问题的定性工具，上一轮就因为没有它们而只能靠猜。

app 89 类 / 773 例全绿；`assembleDebug` 通过。versionCode 182 → 183（一次提交 +1）。

---

### 1.0.80

**「添加账号」没反应 —— 上一版自己取消了自己**（用户反馈：点添加账号毫无响应）。

1.0.79 把「添加账号」改成子流程（`AddAccountFlow`），但同时在账号页挂了一条
`DisposableEffect { onDispose { finish() } }`，想清「中途离开」的残留。两者**结构上互斥**：

1. `begin()` 置位 → 根 `LoginFlow` 判定「新增流程中」，于是**不再组合主界面**
   （刻意如此：否则账号页会与登录界面叠两层）；
2. 主界面一撤，`AccountsScreen` 立刻被 dispose → `onDispose` 马上调 `finish()`；
3. 标记被清 → 又渲染主界面 → **界面纹丝不动，看起来就是「点了没反应」**。

清理对象恰恰是它自己触发的。残留改用**兜底过期**：`AddAccountFlow.dropIfStale()`
在账号页**进入时**丢掉超过 2 分钟的标记（`STALE_MS`）。

顺带两处（同一轮用户反馈）：

- **账号页的状态徽标不再因「检查中」改变布局**：原来整块换成 `检查中…`（文案 / 配色 / 宽度
  全变），而这一行还有「登录方式 / N 个本地仓库 / X 分钟前检查」几个徽标，宽度一变整行重排，
  窄屏上溢出到行外、卡片高度跳动 —— 用户看到的就是「一检查 UI 就被撑高一下」。
  现在文案与配色**始终是状态本身**，只加一个固定 10dp 的转圈槽位（不检查时用等宽 Spacer 占着），
  于是「检查中」完全不改变布局；附带好处是检查过程中仍能看到**上一次的结论**。
- **徽标行改为横向可滚**：这几个徽标宽度取决于 login 长度 / 仓库数 / 时间文案，
  360dp 屏上本来就会挤出行外，溢出会让整行换行、高度跳动。
- 新增流程的开始/结束各记一行日志 —— 这个功能出过「点了没反应」，而当时日志里
  **查不到任何线索**（没有任何 tag 记录这一步）。

`AddAccountFlowTest` 7 → 12 例（新增兜底过期 5 例：刚进入不过期 / 超窗口丢弃 /
无残留时无操作 / 丢弃后重新计时 / `finish` 复位计时）。顺手把设计收敛了：
`active` 改成**纯标记**（原先写成「标记 && 未过期」，getter 用真实时钟而 `begin` 用可注入时钟，
两者混用导致一 `begin` 就被判过期 —— 测试直接红了）。app 全绿；`assembleDebug` 通过。
versionCode 181 → 182（一次提交 +1）。

---

### 1.0.79

**「添加账号」不再是登出 —— 回不去账号页的根因**（用户反馈）。

账号页那个按钮直接接的是 `onLogout`（`ProfileScreen` 的 `SubPage.Accounts` 那行）：
点一下＝**把自己登出**（`logout()` 删掉全局 `session` 键、状态回欢迎页）。两个后果：

① **回不去**：欢迎页刻意不拦截返回键（未登录时是「再按一次退出 App」），所以从账号页进来的
用户既回不到列表，按返回还可能直接退出应用；
② **凭据被误删**：只想再登一个号，当前账号的 `session` 却已经被清掉了。

改法：新增流程走 `AddAccountFlow`（进程内瞬时标记，与 `ThemeRuntime` / `NotifSnapshot` 同一模式
—— 触发点在 `AccountsScreen`，分流点在根 `LoginFlow`，层层传参会穿过三个签名，其中 `MainScreen`
只是转手）。`LoginFlow` 把 `LoggedIn` 那一格在新增流程中换成欢迎页，**主界面根本不组合**
（否则账号页会叠两层）。三条收尾路径都必须成立，否则用户会被永久留在登录页：

| 路径 | 机制 |
|---|---|
| 登录成功 | `LaunchedEffect` 观察到 `LoginState.LoggedIn` → `finish()` |
| 欢迎页按返回 | `PageBackHandler(enabled = 新增流程中 && Idle)` → 回账号列表 |
| 离开账号页 | `DisposableEffect.onDispose` → 中途切 Tab / 返回设置不会把标记留成 true |

配套的「谁成为当前账号」规则进 `AccountStore.planUpsert`（纯函数）：
**首登态**（`makeCurrent = true`）登完成为当前；**刷新态**（账号页新增）新号**不夺**当前账号；
两种情形下命中**当前那条**记录时一律不切换（否则「只是重新授权一下」会被切走）。

新增 `AddAccountFlowTest` 7 例；`AccountStoreIdentityTest` 24 → 29 例（新增/刷新的夺权规则 5 例）。
app 全绿；`assembleDebug` 通过。规则进 [`features-design.md` §1](features-design.md)。
versionCode 180 → 181（一次提交 +1）。

---

### 1.0.78

**账号身份 = host + login + 登录方式 —— 修掉「密钥登录伪覆盖 OAuth 记录」**（用户反馈）。

用户报了三件相关的事，查下来是**同一段代码**（`AccountStore.add`）：

```
account = all[exist].copy(session = session, auth = auth,
                          lastCheck = 0L, status = AccountStatus.UNKNOWN)
```

① **伪覆盖**：原来只按 `login + host` 匹配已有账号 → 「已经用 OAuth 登录过，再用密钥登录同一个
账号」会**原地覆盖**那一条的 session。用户看到的：账号列表里 OAuth 那条消失、只剩「PAT 令牌」，
像切换了登录方式；实际后果不可逆 —— OAuth 的 token 已被丢掉，下一次覆盖会把密钥那条也换掉，
**两种登录方式无法共存**（`session` 是全局单键，覆盖即永失）。
现在把 `auth` 算进身份（`indexOfSameIdentity`，纯函数 + 13 例钉子）：同方式 = 同一条（重新授权 /
token 刷新），不同方式 = **两条**，各自独立，可在账号页切换或单独删除。
本地数据不受影响 —— 仓库与任务按 **login** 隔离（`repos/{login}/…`），两条指向同一份。

②③ **「启动的检查结果与设置页不共通」+「检测时机」**：原来每次 `add` 都把
`lastCheck = 0 / status = UNKNOWN` 写死，而 `AccountChecks.isStale` 正是以 `lastCheck` 判
「结论是否陈旧」—— 于是**每次登录都让「刚查过」作废**，设置页必然重探一遍。真机日志的形状：
启动探测 20:32:33 → 93 秒后又探一次（同一枚 token，指纹一致）。现在保留原有 `lastCheck` /
`status`：token 若真失效，下一次探测自然会纠偏。

两条兜底规则（都为了「不让凭据被静默丢掉」）：

- **老记录（`auth` 缺失 → `UNKNOWN`）是通配，但精确优先**：先找精确匹配，找不到才退回 UNKNOWN
  那条并就地升级 auth。否则老记录只要排在前面，就会抢走本该命中具体方式那条的机会；
- **账号 id 生成显式避让已占用值**（原先是 `acc-<36进制时间>-<0..999 随机>`，撞了会让
  `current_account` 指不到任何记录）。

另外：删除确认框点名是**哪一种**登录方式，并说明「这次只删这一条」。

新增 `AccountStoreIdentityTest` **24 例**（13 例判据 + 11 例端到端 `planUpsert`：
「已有 OAuth 再用密钥登录 → 变两条且旧 session 不丢」「同方式再登录 → 更新同一条不新增」
「登录不再重置检查结果」「老记录就地升级 auth」「同一毫秒创建的 id 不冲突」）；
`add` 因此瘦成「读 → planUpsert → 写」，决策本体成了不碰 Context 的纯函数。
app 全绿；`assembleDebug` 通过。
规则进 [`features-design.md` §1](features-design.md)。versionCode 179 → 180（一次提交 +1）。

---

### 1.0.77

**账号探测：把「为什么失效」查出来 + 结论不再每次进设置都重报**（第三份真机日志，1.0.75）。
起因是用户反馈「设置页令牌老是报失效，实际有效」。日志给出的答案是**这次不是误判**：
`/user` 与复核端点都回真 GitHub 形状的 401（`Bad credentials`），同场会话没有任何成功请求 ——
1.0.61 的三条防线表现正确。但暴露了两个真问题，且都是「日志/时机」层面的：

① **响应头被整条链路丢掉，答不出「过期还是被吊销」**。`core/src/api/client.rs` 只保留
「状态码 + 响应体」，而 GitHub 在**每一次**认证请求（**包括 401**）上都回
`GitHub-Authentication-Token-Expiration`。新增独立轻量探针：`HEAD https://<host>/`
（HEAD 不计速率限制）读该头，产出白话结论 —— 已过期（去重新生成）/ 未到期（401 是别的原因）/
未回过期头（可能被吊销，或不是该 host 签发的）。**探针不参与判定**，坏了不影响账号页。
坑：GitHub 的时间格式是 `2026-09-30 07:12:34 UTC`（空格分隔、没有 `T`），按 ISO 解析直接抛
`DateTimeParseException`；三种形态都兜，解析失败返回 null（宁可说查不到也不编时间）。

② **「老是报」是时机问题，不是判定问题**。账号页原来对 `status == UNKNOWN` 的账号无条件重探，
而结论一旦写回，用户每次进设置都会被再报一次同样的事 —— 同一件事反复说，主观上就成了
「老是报」。加最小间隔 `AUTO_RECHECK_MS`（5 分钟，纯函数 `isStale` 有单测）：**结论要稳定，
翻案交给「全部检查」**。

③ **日志下次能自证**：补 **host**（多 host 才知探的是哪个端点）、**token 指纹**
（sha256 前 8 位，日志会被导出贴进 issue，**绝不记原文**）、**探测时刻**（设备时钟偏离会让
GitHub 拒收刚生成的 token；本次已用它排除该可能）。响应体截断 160 → 400 字符 ——
160 会把 GitHub 错误体里的 `request_id` 切掉，而那是向 GitHub 追问时唯一的凭据。

新增 `AccountChecksTest` 19 例（三种时间形态解析 / 解析失败返回 null / 三种白话结论 /
无过期头不产噪音 / 边界「正好过期」/ `isStale` 四态 / 指纹稳定且不含原文）。
app 732 例全绿。设计结论进 [`reachability-design.md`](reachability-design.md) §七。
versionCode 178 → 179（一次提交 +1）。

---

### 1.0.76

**消息列表重绘 —— 一屏 8 条一模一样的 CI 通知折成 1 行**（原型 `design/messages-redesign/list-v2.html`）。

① **根因不是卡片难看，是没有层级**。真机截图里连着 8 条 `Build workflow run failed for main
branch`：同仓库、同分支、同一天，标题**逐字相同**。任何单行画得再好，重复 8 次都是噪点 ——
先把重复去掉，再谈好不好看。这与动态页「最近 30 条里 28 条是 PushEvent」是同一个问题。

② **折叠口径照抄动态页的 `collapsePushes`**（`ui/profile/ProfileScreen.kt`，那边有
`ActivityFeedTest` 12 例），新纯函数 `collapseCiRuns`（`ui/notification/NotificationModels.kt`）：

- 折叠键 = **同一仓库 + 同一 subject.type + 同一工作流 + 同一分支 + 同一天（本地时区）**，
  且 reason 必须是 `ci_activity`；
- 只在**相邻**条目之间折叠（输入已按时间倒序），**不跨天** —— 跨天会把「今天 3 次 + 昨天 5 次」
  写成 8 次，那是编造事实；
- 工作流名与分支**从标题解析**（复用 `parseCheckSuiteTitle`，CheckSuite 常没有 `subject.url`）；
  解析不出来就**不参与折叠**，宁可多几行也不猜；
- `updatedAtMs <= 0`（时间未知）一律判为不同天，避免凭空造出「今天连续失败 N 次」；
- 组内保留**最新一次**（组内首条）为行代表，`fold.runs` 保留每一次的原始标题与时间 ——
  行内「展开其余 N 次」可原地铺开，**信息一条不丢**。

③ **折叠行代表 N 条，所有写远端的地方都要打散**（这是本次最容易漏的接线）：

| 路径 | 展开方式 |
|---|---|
| 点击已读 / 长按「标记已读」 | `Notification.allIds` |
| 标记完成 | `allIds`（远端逐条 DELETE） |
| 批量已读 / 完成 / 静音 | `expandFoldIds(selected)` |
| 面板「复制链接」「恢复未读」 | 同上 |
| 顶部「全部已读」 | 端点仍是一次性 `mark-all-read`，但**本地已读集合**要按 id 逐条写全 |

不展开的后果很具体：把一折标为已读后，服务端还剩 7 条未读，刷新回来它们重新组成一个新折叠行
（表现为「标了已读没生效」）。

④ **折叠行要么整行成功、要么整行回滚**（`rollingBackRows` + 4 例钉子）。一折 8 条只失败 1 条时
按条回滚，会让这一行显示成「已读」而其中一条在服务端仍是未读 —— 与 `bulkRollbackTargets`
要解决的「本地与远端不一致」是同一个问题。批量 Toast 与撤销文案一律**按行**计数
（界面上这一折就是一行，报「成功 8 条」而只动了一行会让人以为误伤了别的消息）。

⑤ **列表从「卡片盒」改成「行 + 1dp 分隔线」**。浅色板里 `canvas` 与 `canvasSubtle`
**都是纯白**，卡片一直只靠那圈灰边撑着，一屏十几个盒子正是「空格子」观感的来源；
深色下 `canvasSubtle #161B22` 与页面底本来就有层次差，改成行之后两套都成立。
未读去掉整片浅蓝底，只留 3dp 竖条 + 加粗标题 + 尾点 —— 竖条仍是 `matchParentSize` + `drawBehind`
的 overlay 绘制（**不占布局宽度**，未读与已读行的正文宽度逐像素相同，这条硬约束没动）。
骨架屏同步去掉卡片壳（**骨架与真实行的结构必须一起改**，否则加载完会抖一下）。

⑥ **原因标签只在「需要你动手」时出现**（`Notification.reasonHighSignal`）。保留
提到了你 / 请求你审查 / 分配给了你 / 安全警报；抑制 CI 运行结果 / 你订阅的 / 评论了 /
状态更新 / 你创建的 —— 结论已经在标题里，标签只是重复占位。**文案没丢**：长按动作面板仍读
`reasonLabel`。

⑦ **把「填充色当文字用」这个老错再修一遍**。原因标签原样照抄原型时用了 `TintRole.color()`
（填充色）压 12% 同色底，实测 **WARNING 2.64 / DANGER 3.85 / ACCENT 4.38** —— 三档全在
WCAG AA 以下。新增 `TintRole.textColor()`（`ui/theme/TintRole.kt`）把真源里本就存在的
`AccentText` / `SuccessText` / `DangerText` / `WarningTextStrong` 接进角色系统，实测
**6.25 / 5.08 / 6.44 / 6.03**。`TintRole.DONE` 是唯一直接塌回填充色的一档（真源没有 `doneText`
角色，而 `Purple500` 压 12% 自色底是 5.44，已过线，不为它新造色值）。
行首图标同样改用文字色，并去掉那层 12% 同色底（深色下几乎看不见，白占一层）。

⑧ **未读徽标按行报数**（`unreadRowCount`）：折叠行在屏幕上就是一个未读点，报 8 会让徽标
与眼睛看到的对不上。注意顺序 —— 必须**先折叠再筛未读**；反过来先把未读挑出来的话，组里已读的
那几条被抽走、折叠组不再成立，「8 条折成 1 行」会退回 3 行，徽标报 3 而屏幕上只有一个点。

⑨ **钉子全绿**：`NotificationCiFoldTest`（新，22 例：基本折叠 / 明细留底 / 不跨天 / 不跨仓库 /
不跨分支 / 不跨工作流 / 不跨 run 类型 / 中间夹别的通知即断开 / 标题解析不出不折 /
时间未知不合并 / 重绘后总条数不变 / 单条不呈现折叠 / 未读行数 5 例）、
`NotificationBulkRollbackTest` 6 → 10（折叠行整行回滚）、
`ThemeContrastTest` 5 → 8（原因标签必须用文字角色 + 浅深两套实测对比度 + 低信号原因不得挂标签）。

⑩ **真机复看后的三处修正（未读不铺底 / 展开控件去边框 / 明细从属）**

真机截图给出了原型阶段看不到的结论：**一屏四行几乎同色，「读过」与「没读过」反而更难分**。
三项修正：

| 改前 | 改后 | 为什么 |
|---|---|---|
| 未读行铺 4% 蓝底（`infoSurface`） | **完全不铺底**，未读只由「竖条 + 粗标题 + 圆点」表达 | 未读常是多数，每行都带底色等于整片都「被高亮」—— 高亮失去对比对象就不再是高亮。已读行保持干净白底，有没有未读一眼可数 |
| 未读竖条 3dp | **4dp** | 去掉底色之后它是主要的未读信号，3dp 真机上偏细 |
| 「展开其余 N 次」带 1dp 描边的胶囊 | **无边框**的一行蓝色文字 + 箭头 | 它压在标题下方、每折都出现一次，带边框时读起来像「第二个标题」，把本已收起来的重复又加回来一层。它是动作，不是内容 |
| 展开明细继承父行底色 | 父行不铺底 + 明细用三级文字色 + 左侧导轨 | 父行有底色时明细跟着继承，整块连成一片、层次被抹平；`「1 条汇总 + N 条明细」`的层次现在才真正成立 |
| 选中行 8% 蓝底（无边） | **6% 蓝底 + 1.5dp `BorderControl` 描边** | 只差 6% 的底在浅色屏 / 强光下几乎看不出哪几行被选中；边框提供第二信号 |

> **教训（值得单独记）**：原型的对比度审计**只能证明「每一对前景/背景达标」，证明不了
> 「一屏里有多少行被重复高亮」**。`theme-audit.js` 33 项全过、`ThemeContrastTest` 全绿，
> 但真机观感依然是「一片蓝」—— 审计的口径是像素对，而问题在版面节奏。
> 这类结论只能靠真机截图，原型阶段看不出来。

⑪ **钉子全绿**：`NotificationCiFoldTest`（新，22 例：基本折叠 / 明细留底 / 不跨天 / 不跨仓库 /
不跨分支 / 不跨工作流 / 不跨 run 类型 / 中间夹别的通知即断开 / 标题解析不出不折 /
时间未知不合并 / 重绘后总条数不变 / 单条不呈现折叠 / 未读行数 5 例）、
`NotificationBulkRollbackTest` 6 → 10（折叠行整行回滚）、
`ThemeContrastTest` 5 → 8（原因标签必须用文字角色 + 浅深两套实测对比度 + 低信号原因不得挂标签）。

⑫ **仍未做**：深色主题下的真机复看（本轮截图是浅色）；「未读竖条在圆角行首的裁切」
与「深色下分隔线可见度」两处也只在浅色下看过。
原型页（`design/messages-redesign/list-v2.html`）已同步本轮修正，带烟测与对比度审计两个脚本。

⑬ **顺带修：账号探测「老是报令牌失效」**（第三份真机日志 `2026-09-23 194714`，1.0.75）。
结论先说：那次**不是误判** —— `/user` 与复核端点都回真 GitHub 形状的 401
（`{"message":"Bad credentials","documentation_url":…,"status":"401"}`），
同场会话没有任何成功请求。三条防线（1.0.61 加的）表现正确。但暴露了两个真问题：

- **答不出「为什么失效」**：`core/src/api/client.rs` 只保留「状态码 + 响应体」，把响应头全丢了，
  而 GitHub 在**每一次**认证请求（含 401）上都回 `GitHub-Authentication-Token-Expiration`。
  新增独立轻量探针（`HEAD https://<host>/`，不计速率限制）读它，产出一句白话：
  已过期（去重新生成）/ 未到期（401 是别的原因）/ 未回过期头（可能被吊销）。探针**不参与判定**。
  时间格式的坑：GitHub 回的是 `2026-09-30 07:12:34 UTC`（空格分隔、**没有 `T`**），
  按 ISO 解析直接抛异常，因此三种形态都兜且解析失败返回 null。
- **「老是报」是时机问题**：账号页原来对 `UNKNOWN` 的账号无条件重探，结论写回后
  用户每次进设置都再被报一次同样的事。加最小间隔 `AUTO_RECHECK_MS`（5 分钟）：
  结论要稳定，翻案交给「全部检查」。
- 日志补齐 **host / token 指纹（sha256 前 8 位，绝不记原文）/ 探测时刻**（设备时钟偏离会让
  GitHub 拒收刚生成的 token，本次用它排除了该可能）；响应体截断 160 → 400 字符
  （160 会把 `request_id` 切掉）。新增 `AccountChecksTest` 19 例。详见
  [`reachability-design.md`](reachability-design.md) §七。

---

### 1.0.75

**产物不再打包 —— 浏览器直接下到裸 APK**（1.0.74 的收尾：那条通道原来仍是个装不了的 zip）。

① **为什么还有这一版**。1.0.74 把产物拆成了「一个 APK 一个 artifact」，但**下载下来仍是 zip** ——
我当时按「GitHub Actions 的产物下载永远打包」下的结论，**这个结论是错的**：
`actions/upload-artifact` **v7 起支持 `archive: false`**（GitHub 2026-02-26 上线，
见 [官方 changelog](https://github.blog/changelog/2026-02-26-github-actions-now-supports-uploading-and-downloading-non-zipped-artifacts/)），
浏览器直接下到裸文件。原来用的 `@v4` 属于旧行为。

② **改法**。两个工作流的 `actions/upload-artifact` 由 `@v4` 升到 **`@v7`** 并加 `archive: false`；
publish 侧的 `actions/download-artifact` 由 `@v4` 升到 **`@v8`**（v7 上传的非打包产物只有 v8 能取回）。

`archive: false` 有两条硬约束，写错会直接失败或名字对不上：

- **只能传单个文件** —— 所以仍然一个文件一个 step（这正是 1.0.74 拆产物带来的便利）；
- **产物名直接取文件名，`name:` 参数被忽略** —— 所以两处都删掉了 `name:`（留着也不生效，
  只会误导）。APK 的 `.apk` 后缀因此是必需的，由 `build.gradle.kts` 的 `outputFileName` 保证。

publish 的下载同步改：`pattern: Branchbase-*` → `pattern: '*'`（非打包产物的名字不再带统一前缀，
变成 `Branchbase-<sv>-debug.apk` / `-perfBeta.apk` / `libbranchbase_core.so`），仍配
`merge-multiple: true`。取回来后正好是 `files:` 与 `cp libbranchbase_core.so` 期望的那三个路径。

③ **App 侧跟着改**（这是本版为什么还要 +1 versionCode）：

- 下载文件名不再拼 `.zip`（改成 `fileName = artifact.name`，它已经以 `.apk` 结尾）——
  拼上会让安装器拿到一个 MIME 对不上的文件；
- `extractSingleApk` 改成**两种形态都认**：`looksLikeApk`（根目录有 `AndroidManifest.xml`）→
  原样返回；否则按「装着唯一一个 APK 的 zip」解出来。
  **APK 本身就是 zip，光看魔数分不出这两种**，所以判据取 `AndroidManifest.xml`。
  存量（旧行为上传的）产物同样能装，不必区分版本。
- 钉子 `ArtifactInstallTest` 11 → **13**。

④ **测试**。`:app` 编译通过，`com.branchbase.ui.repository.*` 全绿。

⑤ **上线后实测（决定性验证）**。产物下载回来**确实是裸文件**，三条硬证据：

```
● Branchbase-1.0.75-…-perfBeta.apk   28,626,931 B
    Content-Disposition: attachment; filename="Branchbase-1.0.75-…-perfBeta.apk"
● Branchbase-1.0.75-…-debug.apk      37,887,925 B   同样带 .apk 文件名
● libbranchbase_core.so              11,104,184 B   头 4 字节 7f454c46（ELF 魔数）
```

体积是**未压缩的 APK 原大小**（perfBeta 28.6MB，而 1.0.74 打包后是 21.9MB），
且 `.so` 的头部是 ELF 魔数 —— 裸共享库不可能出现在 zip 容器里。产物名也确认直接取自文件名
（`name:` 参数确实被忽略）。保留期 30 天，publish 的 v8 下载全绿。

**⚠️ 这次上线还撞到一件事**：`v1.0.75-20260923-1755-326e3ab-beta` 那次运行（#35845394990）
**连同它的产物一起从 GitHub 上消失了** —— 运行接口连查三次 404、`head_sha` 查到 0 个运行、
仓库级产物列表里没有任何 1.0.75 条目，而**它产生的 release 活着**（附件完好）。
最后用 `workflow_dispatch` 重跑（同一提交、不新增提交）才拿到上面的验证数据。
判定与那次 `assets` 反复横跳同源：GitHub 侧的数据一致性问题。

---

### 1.0.74

**「刚发布的版本在 App 里看不到附件」—— 补齐第二条取包通道**（发布页那条断点 + CI 产物那条断点）。

① **现场**。v1.0.73 的三个 beta release，在 App 的发布页上全都没有附件，而**附件一直是好的**。
同一个 release 三条取值路径给出两种答案：

| 路径 | 结果 |
|------|------|
| `GET /repos/{o}/{r}/releases`（列表）| `assets: []` ← **App 只读这个** |
| `GET /repos/{o}/{r}/releases/{id}`（单体）| 3 个 |
| `releases/expanded_assets/{tag}`（网页）| 3 行，带 sha256 |

> ⚠️ **「窗口」这个说法是错的，已在后续提交里更正。** 第一版按**单点采样**推出「1.5~2.6 小时」，
> 后来每 4 分钟采一次、采了一小时才看清：**同一个 release、同一个端点，值在 `0` 与 `3` 之间
> 反复横跳**（09:42 恢复 → 09:47 又变回 0 → 10:15 恢复 → 10:20 又全部变 0 → 10:24 起稳定）。
> 这是 GitHub 后端**多副本数据不一致**，不是按 release 年龄过期的缓存。保留原文以便对照。

窗口约 **1.5~2.6 小时**（发布后 1h25m 仍为空、2h38m 已恢复），之后自愈。跨仓库对照佐证不是
GitHub 全局故障：`neovim/neovim` 3.7 小时前的 release（13 个附件）两条路径一致。
网页端也露了同一个馅 —— 发布页标题旁的「Assets **N**」计数显示成 `0 + 2 个自动源码包`，
而**同一页的附件列表本身是完整的**（列表由另一个端点渲染）。这也说明源头在 GitHub 那份
`assets` 元数据，与客户端解析无关。

**代价**：`刚发完版想立刻装` 是最常见的动作，而它恰好落在这段时间里。

② **发布页那条断点**。App 读列表接口，那就在它报空时补一次单体接口：
`parseSingleRelease`（单体返回对象，套层方括号复用 `parseReleases`，同 `parseWorkflowRun` 手法）
+ `releasesNeedingAssetBackfill`（只挑 `assets` 为空的、最多 3 条、`id == 0` 跳过）。
正常仓库**零额外请求**。钉子 `ReleaseAssetBackfillTest`(6)。

③ **CI 产物那条断点**。产物是发布页之外的第二条取包通道，但它原来**走到一半**：

```
发布附件  →  下载 .apk  →  有「安装」
CI 产物   →  下载 .zip  →  结束（`app`/`downloader`/`core` 里 ZipFile 零命中，手机上解不了）
```

> ⚠️ **本条下面这句结论是错的，已在 1.0.75 更正，保留原文以便对照**：
> 「Actions 的产物下载时永远是 zip」—— 那是 `upload-artifact` **v7 之前**的行为；
> v7 起支持 `archive: false`（GitHub 2026-02-26 上线），浏览器直接下到裸文件。见 §二 1.0.75。

Actions 的产物**下载时永远是 zip**，去不掉这层壳。既然去不掉，就把壳做成确定性的：

- **工作流**：产物由「一个 58MB 混装包」拆成**一个 APK 一个 artifact**
  （`Branchbase-<sv>-debug` / `-perfBeta` / `-core-so`，正式版为 `Branchbase-<sv>`），
  保留期 7 → **30 天**，`if-no-files-found: error`（兜底通道不能静默产出空产物）。
  publish 侧改 `pattern: Branchbase-*` + **`merge-multiple: true`** —— 不加会把文件解到
  以 artifact 命名的子目录里，发布步骤与 `cp libbranchbase_core.so` 会一起找不到文件。
- **App**：新增 `ArtifactInstall.kt` —— `pickSingleApkEntry` / `extractSingleApk` /
  `installWorkflowArtifact`；产物行接上与发布附件同一套状态机（下载 → 取消 / 重试 / **安装**），
  失败原因写进行内。`installDownloadedApk` 由 `private` 改 `internal`，
  **「安装未知应用」的授权引导只有一份**。

判断力全在「挑哪个」：**只在恰好一个 APK 时才动手**，两个以上**不猜** —— debug 与 perfBeta
是两个不同签名的变体，装错要卸载重来。zip-slip 靠「输出路径只取条目名最后一段」天然不成立
（不是过滤 `..`，是不采纳）。钉子 `ArtifactInstallTest`(11)：挑选规则 / 混装拒绝 /
带 `../../` 的条目 / 非 zip 不抛。

④ **顺带**：`GET /releases` 对刚发布的 release 返回空 `assets` 这件事**没有自动化守卫** ——
HTML 端点的对照逻辑进了本地排障脚本（`.local-gh/check-releases.py`，不入库），
发布后想核对可以跑一次。

⑤ **测试**。`:app` 编译通过，`com.branchbase.ui.repository.*` 全绿；本轮新增 17 例
（`ReleaseAssetBackfillTest` 6 + `ArtifactInstallTest` 11）。

---

### 1.0.73

**首页 / 个人页三 Tab / 设置页的描边改为纯黑（仅浅色）** —— 新增 `Primer.BorderEmphasis` 角色。

① **为什么要动**。`border` 是**刻意做弱**的装饰描边（浅 `#BFC1C9` **1.80:1** / 深 `#30363D` **1.55:1**，
见 `ui-design.md` 的「图标去灰」节），但首页、个人页三 Tab（概览 · 仓库 · 动态）与设置页的卡片框、
分隔线承担的其实是**卡片边界**这层结构语义 —— 1.80:1 压在纯白卡片底上几乎看不出边界在哪。

② **为什么不直接改 `border`**。它另外还在 **24 个文件**里被引用 **55 处**，并经由
`Theme.kt:145` 的 `outline = p.border` 注入 Material 主题 —— 改它会外溢到全项目与所有
消费 `colorScheme.outline` 的 Material 组件。所以**新增角色**而不是改旧值：
`Primer.BorderEmphasis`（浅 `#000000` / 深 `#30363D`），承接范围明确：
- 首页 `HomeScreen.kt` **4 处**：待办卡外框、进行中任务卡外框、两条行分隔线；
- 个人页 `ProfileScreen.kt` **11 处**：编辑资料按钮、仓库搜索框、语言筛选 chip、
  三张统计卡与其骨架、热力图容器、气泡导航栏（未展开态 + 弹层）、`RepoCard` / `RepoCardSkeleton`；
- 设置页 `SettingsRow.kt` **2 处**：卡片描边与行分隔线（原来是 `Primer.Gray200`）。
合计 **17 处**引用替换。

③ **设置页的可交互控件边界一并拉黑**。`Primer.BorderControl` 浅色由 `#8B8E99`（3.27:1，刚好过
1.4.11）改为 `#000000`（**21:1**）。注意它是共享令牌：`RepoRelationSheets.kt:250`
（仓库关系弹层的复选框）也跟着变了 —— 这是「改令牌」而非「改引用点」的必然外溢，
不是漏改也不是多改。

④ **深色板逐位未变，这是刻意的**。纯黑压在 `#0D1117` / `#161B22` 上只有约 **1.1:1**，
边界会直接消失、等于没画。所以深色下 `BorderEmphasis` 与 `border` 同值（`#30363D`），
`BorderControl` 保持 `#6E7681`（3.77 / 4.12:1，仍满足 WCAG 1.4.11）。
一句话：**「拉黑」只发生在浅色**。

⑤ **一处观感跳变远大于描边，真机走查优先看它**。首页那两条分隔线是
`background(…copy(alpha = 0.4f))` 的**填充**而非 stroke：`#BFC1C9`@40% 在白底上混出约
`#E5E6E9`（几乎看不见），换 `#000000`@40% 后是 `#666666` —— 从隐形变成实打实一条线。

⑥ **文档同步**（这类改动的惯例是「文档追代码」，本版把三处追平）：
`settings-design.md` §九令牌表新增 `BorderEmphasis` 与 `BorderControl` 两行、§十四末的
「新增的令牌」小节改为两个角色并写明浅色调整经过、§十三补 v5 条目；
`ui-design.md` 「图标去灰」节补一段边界说明 —— 原文「拉到纯黑会让浅色退回 wireframe」
约束的是 `border` **本身**，不是「一切描边」，别把 `BorderEmphasis` 的 21:1 套回去；
`specs/prototypes/settings-redesign.md` 加「落地后的偏离」说明（原型 CSS **不回改**：
它记录的是原型当时的设计，不是 App 现状）。

⑦ **测试**。`:app` 编译通过；`ThemeContrastTest`(5) / `ThemeConvergenceTest`(2) /
`SettingsSpecTest`(24) / `ThemeModeTest`(4) 全绿。**本版没有新增钉子**，原因写下来备查：
`SettingsSpecTest` 的「设置树里没有写死色值」已经覆盖本条（改的是**角色引用**，不是字面量）；
`ThemeContrastTest` 只钉「文字角色必须比对应填充色深」，**不校验描边取值** ——
也就是说「描边该多黑」目前**没有**自动化守卫，只有这份文档与规范 §九的令牌表。

---

### 1.0.72

**文档重组收尾 + 三个「说了没做」的功能兑现 + 私有仓库凭据** —— 这一版没有新界面，改的都是
「用户已经能点到、但点到之后不成立」的地方。

① **文档先按代码纠偏，再谈重组**。逐份对照源码复核 `docs/specs/` 全部 17 份文档，改掉 **35 处**
与代码不符的断言（`SettingsSpecTest` 18→24、`JniSignatureTest` 83→88、`frame-perf` 同一基线窗
两套数字、`ui-design` 的「12% 胶囊」实际 18%、「`Gray900` 零调用」实际多处调用…），
修掉 **11 处悬空引用**（3 份从未进过版本库的文档 + 8 个不存在的 `/design/*-prototype.html`）
与 6 处幽灵代码路径。根 `README.md` 从 **417 行瘦到 110 行**（只留门面 / 下载与安装 / 快速上手 /
一行制功能一览 / 技术栈与结构 / 构建 / 文档入口），迁出的正文进了三份新规格：
`features-design.md`（用户可见行为）、`decision-pages-design.md`（14 页决策体系）、
`local-git-engine-design.md`（libgit2 稳定接口与 `nff:` 归一）；`docs/README.md` 成为**唯一**文档索引
（历史上「根 README 与 docs/README 各列一份」已经导致 `morph-design.md` 两边同时漏掉）。

② **决策页/仓库页的「演示数据」全部换成真值**。PR 一条龙的第二步此前是空转（宿主传
`changedFiles = emptyList()`，于是「建分支 → 开 PR」产生的是**与 base 同 sha、diff 为空**的假 PR）——
现在第②步真的调 `commitFiles`（内容草稿优先、读不全整体不提交），空清单**拦住并给引导**；
`PrMergeScreen` 从「零调用点」接进 PR 详情页（`open && !merged` 才露出，`mergeable` 三态分别处理）；
「已合并」不再写死 `setOf("patch-1")`，改按需 `compareBranches`；「挽留 stats」与仓库统计取真值、
取不到就不显示那一行；`DraftInfo.remoteChanged` 接上**已有的**草稿基准 sha（此前恒为 false，
多端编辑提醒从来没亮过）；仓库设置的反馈冒泡到页面。文案层面把「点了必然失败」的两处改成**预先禁用 + 写明原因**
（`has_parent` / `has_remote_ref` 由 `repo_status` 新增下发），「仅本次推送」这个与引擎行为不符的假选择删掉，
「revert 失败（引擎不可用）」这类**编造归因**全部换成中性说法。

③ **私有仓库认证失败有了完整出路**。GitHub 对无权限的私有仓库返回 **404**（与「不存在」同码），
所以先补上唯一能区分的信号：`GET /user` 的 **`x-oauth-scopes`** 响应头（`ApiClient::oauth_scopes`，
探测失败/拿不到一律收敛成 UNKNOWN，绝不误判成「没有权限」）。失败卡据此给出解释 + 三条出路
（用访问令牌打开 / 建一个带 `repo` 的令牌 / 浏览器打开），并新增**仓库级凭据**：
账号优先、账号打不开（404/403）才回退、**回退后读写都用它** —— 因此使用中页面顶部有身份横幅
（写操作会以另一身份执行）+「改用账号」退路；凭据存在独立 prefs 文件并**排除云备份与设备迁移**，
管理入口在 设置 → 仓库凭据，**只在令牌登录模式（PAT）下出现**（规范 `settings-design.md` §3.2.1）。

④ **别人发来的日志包现在自带索引**。导出 zip 从「一份 `branchbase.log`」变成**两份文件**：
`report.md`（版本 / 条数（含 ERROR/WARN）/ 时间范围 / 类别分布 / 设备档案摘要 / **锚点词典**）
+ 原始日志；索引的数字都从同一批日志现算，不可能与原始日志矛盾。配套给关键路径钉了**锚点**
（`LOG_ANCHORS`：`PR一条龙` / `PR合并` / `敏感扫描` / `决策页` / `私有仓库` / `草稿`），
没有真机走查时，「用户说某个操作不对」直接 grep 一个词就能看到整条链路。
另外：提交前敏感扫描**不可用时改为拦下并说明**（此前把 null 折叠成「没命中」直接放行 ——
等于警告在最需要它的时候正好不存在，而用户以为扫过了）。

⑤ **钉子**：新增 `DecisionModelsTest`(8) / `SyncDecisionPrecheckTest`(15) / `CollabDecisionRulesTest`(19) /
`PullDetailModelsTest`(9) / `RepoCredentialStoreTest`(11) / `LogAnchorsTest`(2) / `OAuthDeepLinkTest`(2) /
`DownloadFileProviderAuthorityTest`(2) / `RepoAccessHintTest`(9)；两条此前**既无钉子也无文档**的契约
（OAuth 深链、下载模块 FileProvider authority）补上了源码级钉子；Rust 侧 `repo_status` 补 3 个字段
（`has_parent` / `head_sha` / `has_remote_ref`）与用例。顺带修掉一个**必然 flaky** 的断言：
`MorphPairTest` 拿两次缓存命中的耗时互比（实测失败率 **34.9%**，因为台账是进程级单例、该用例
在类里最后一个跑），改成对**新建 pair** 量真首次（1.34ms vs 0.29µs）。

---

### 1.0.71

**日志页闪退（用户反馈「加载太多日志会闪退」）** —— `LazyColumn` 的 key 撞车，实锤在设备的 crash buffer 里。

① **根因**：日志页两个档位（时间流 / 原始日志）的 item key 都是
`it.time.toString() + it.message`，而**同一毫秒落两条同文案的日志是常态** ——
缓存那几行成串地打，`L1 直出（含过期）repo-info:…` 一次进入仓库页就会打两遍、经常落在同一毫秒。
`LazyColumn` 的 key 必须唯一，撞了就直接抛：

```
java.lang.IllegalArgumentException: Key "1790084432978L1 直出（含过期）repo-info:SunsetRNE/Branchbase-Android"
  was already used. If you are using LazyColumn/Row please make sure you provide a unique key for each item.
  at androidx.compose.ui.layout.LayoutNodeSubcompositionsState.subcompose(SubcomposeLayout.kt:1591)
  at androidx.compose.foundation.lazy.layout.LazyLayoutMeasureScopeImpl.compose(LazyLayoutMeasureScope.kt:94)
```

崩溃发生在**滚到那一项、它被测量组合的那一刻**（外层栈是 fling / overscroll），不在进页面时 ——
所以表现是「日志越攒越多，翻着翻着就闪退」。同一份 crash buffer 里 **09-22 21:45:20**
还有一次一模一样的（那时是 1.0.64），这个 key 从 1.0.42（`1e69c93`，日志页惰性化那一版）就埋下了。

② **修法**：`LogEntry` 加一个**进程内单调递增的序号** `seq`（`LogManager.log` 用 `AtomicLong` 发号），
列表 key 改用它（`items(filtered, key = ::logItemKey)`，两个档位都换）。
时间戳不再参与 key —— 它不唯一，用它就是把这个崩溃请回来。
序号只服务列表身份，不进日志文件、不影响导出格式。

③ **顺带把全仓的列表 key 过了一遍**：其余 20 处都是 id / sha / number / login / name 这类天然唯一值
（`NotificationScreen` 用 `it.id`、`RepositoryListScreens` 用 `number`/`sha`、贡献者用 `login`…），
没有第二处拿时间戳或文案拼 key 的。

**钉子**：`LogListKeyTest` 3 条。第一条是**确定性**的对抗输入 —— 按字面造出「同毫秒 + 同文案、
只有 seq 不同」的两条，钉住 key 必须不同（不依赖「两次取时间戳恰好同毫秒」，那会偶发红）；
另两条钉「序号单调递增、列表最新在前也能当 key」与「key 就是序号本身」。
**把 key 换回旧写法跑一遍，这两条确实变红**（改动前后都验过）。
app+translate 671 条全绿。versionCode 172 → 173（一次提交 +1）。

### 1.0.70

**系统返回键的消费改成「默认」** —— 不再靠每页自己记得挂 handler，改由切换器兜底 + 编译器把关。

① **原来的失败模式是静默的**：每个子页要在自己的路由分支里挂一句
`PageBackHandler { xxx = null }`，漏挂的后果是「按返回**跳掉一层**」——
不崩、不红、只有真机连按才试得出来。仓库页的**网页会话登录页**就这么漏了一版：
在那一页按系统返回会直接退出整个仓库页（上一轮做系统栏审计时才顺手发现）。

② **兜底收进 `PageSwitcher`**：新增**必填**参数 `onBack`（「这一格的默认返回」），
切换器给每一格自动注册一次 `PageBackHandler`。注册位置在 `content(target)` **之前** ⇒
页面自己（或更深一层，例如文件页的编辑态、Issue 评论编辑态）注册的处理器后注册、优先命中；
退场中的旧页照旧由 `LocalPageActive` 自动放手。
**必填**是关键：新写的切换器没法「不表态」（编译器直接报错），
把 `onBack: (() -> Unit)? = null` 加回去就等于让静默缺陷复活 —— 有钉子盯着这一点。

③ **宿主那边只需要一条穷尽 `when`**（`leavePage()`）。`RepoRoute` / `MainRoute` 都是 sealed，
**新增路由时编译器会强制先在这里表态**，而不是像旧写法那样漏一个分支就跳层。
仓库页因此从 **15 个分支各挂一句** 收成 1 个函数（顺带把漏掉的 `WebLogin` 补上）；
主界面同理，并且把「顶层 → 再按一次退出」和「子页 → 退一层」彻底分成两层各管一段。
个人页（`profileBackTarget`）与任务页本来就用的这条模式，这次一并收进切换器。

④ **登录流程是例外，而且是非显然的例外**：`LoggedIn` 的 `depth` 是 3（位移动画靠它），
但它**不是子页** —— 拿默认判据（`depth > 0`）会让登录流程吃掉主界面的返回键，
「再按一次退出」直接失灵。所以切换器还开放 `isSubPage` 谓词，登录流程显式写成
`{ it !is Idle && it !is LoggedIn }`，同时**删掉了那个裸 `BackHandler`**
（`BackConsumptionTest` 的「不许裸用 BackHandler」白名单里也少了一个文件）。

**钉子**：`BackConsumptionTest` 从 2 条加到 4 条 —— 新增「`onBack` 必须是无默认值的必填参数」
（有人加回 `= null` 就红）与「宿主的退一层必须是穷尽 `when` 且显式处理顶层」；
原「有内部层级的页面必须消费返回键」放宽为两种合格写法（自己挂 handler **或** `onBack =`）。
app+translate 668 条全绿。versionCode 171 → 172（一次提交 +1）。

### 1.0.69

**系统栏内边距（edge-to-edge 的「消费」）审计** —— 全仓 30 个全屏根逐个过了一遍，补上漏的那个，并把规则钉住。

① **应用从 Android 15 起就是 edge-to-edge 强制**：窗口铺满整屏，状态栏与系统虚拟导航栏
（手势条 / 三键）都浮在内容之上。谁不消费内边距**不会报错、不会崩、测试也不会红** ——
只是「返回箭头压在状态栏底下」「列表最后一行滚不出手势条」，只有真机看得见。
仓库树那条路由最容易漏：`NavigationShell(barVisible = route is RepoRoute.Tab)` 在进详情页时
把底部导航栏**整个收起**，于是子页必须自己兜底底部内边距。

② **审计结果：只有一个页面真的漏了** —— `JobLogScreen`（工作流作业日志，仓库树里最深的一页）。
它是唯一一个没走 `DetailScaffold` 的详情页（顶栏带搜索框与步骤选择，自己用 `DetailTopBar` 搭根），
而 `DetailTopBar` 自己不取任何内边距 ⇒ 顶栏压状态栏、日志列表压手势条。已补
`statusBarsPadding().navigationBarsPadding()`。
其余 29 个全屏根都合格：要么自己取（`SubPageScreens` / `AccountsScreen` / `LogScreen` /
`SearchScreen` / `TaskScreen` / 登录页 …），要么走已经取过的壳
（`DetailScaffold` 26 处、`FullScreen`（工作流）、`DecisionScreenShell`（决策页））；
主骨架的两个 Tab（首页 / 消息）由 `MainScreen` 取「非底部」系统栏 + M3 `NavigationBar` 取底部，
两处不叠层。顺带清掉 `RepositoryOverviewScreen` 里**两个从没用过的** insets import
（当初想加没加，留着只会误导下一个人：那一页跑在 Tab 骨架里，本来就不该自己取）。

③ **把规则钉在源码上**（`SystemBarInsetsTest` 3 条）：每个全屏页的根要么自己消费、
要么用上面那几个壳；壳本身必须**真的**取了内边距（否则「用壳」就是空头承诺）；
仓库树那条「收起底栏时子页自己兜底」的约定单独一条，连同 `RepoBottomBar` 自己取内边距一起锁住。
清单是**显式**的（不是扫全目录）—— 「哪些是全屏页」只有人知道，而漏登记的后果正是这条钉子要防的。
`docs/specs/NAVIGATION-NOTES.md` §五的自检清单同步加了一条。

**钉子**：`SystemBarInsetsTest` 3 条。app+translate 666 条全绿。versionCode 170 → 171（一次提交 +1）。

### 1.0.68

**「已经渲染过的仓库，再进去会闪」** —— 数据全命中，闪的是**首帧**。

① **仓库页首帧快照**（`RepoOverviewMemory`）。日志里那次重进的缓存全命中，可页面还是从零组合：
```
23:39:12.515 进入仓库详情页 SunsetRNE/Branchbase-Android
23:39:12.516 L1 直出 ×8 / L1 命中 ×4        ← 一个字节都不用等
23:39:12.540 WebView 首次创建 10ms（主线程）  ← 但整页是重新组合出来的
```
`readmeHtml` / `languages` / `contributors` / `repoInfo` 的初始值都是空的，要等一次挂起的缓存读
才填上 ⇒ 每次都重放「正在加载自述文件… → 内容」、骨架 → 内容、README 从 **1dp 撑到几万 dp**。
新增的进程内快照（按 `owner/repo`，LRU 3 条）存**解析后的对象**，重进时每个状态的初始值都从它来，
`ReadmeViewHolder` 的初始高度也取它（上一次测到的高度），测量结果再写回去 —— 于是首帧就是
「同一份内容、同一个高度」，**不闪也不跳**。快照只服务首帧：命中与失效仍完全由 `SearchCacheManager`
的 TTL 决定，它不改变任何取数逻辑。

② **参与者列表的头像改走统一 `Avatar`**（原来是 Coil 的 `AsyncImage`）。`Avatar` 首帧**同步**画
进程内已解码的位图（24 条 LRU），`AsyncImage` 则每次重建都要重放一遍「蓝底 → 真图」——
贡献者一屏十来个，那串 pop-in 就是「参与者列表渲染有点慢」的观感来源。同一条路 1.0.62 已经在
账户头像上走过（`core/AvatarMemory`），顺带还吃到落盘的 200 文件上限。

③ **启动标记改成进程级闸门**（`Logger.startupOnce`）。这件事连着两版都没做对：
1.0.65 无条件打 ⇒ 切回首页就重跑，+20s/+22s/+27s 各一次；1.0.67 门控在 `resumeTick == 1`，
可真机日志里 **+116s 又打了一次** —— `resumeTick` 是 `remember` 出来的，**页面一被重建就从 1 重来**。
两次后果一样：之后几帧的慢帧注脚全变成「启动 ▸ …」，`frame-baseline.py` 的 `^启动` 桶把它们
算成启动帧（报表看着正常、桶是错的）。进程级的「打过没有」是唯一不受页面生命周期影响的判据。

④ **上一版那行猜测被证实了**：`WebView 首次创建 125ms（主线程）`（该进程内第一次进仓库页），
之后的创建是 10~24ms —— 进程级的那 ~100ms 就是 Chromium 初始化。它落在
「进入仓库详情页」那一帧上（1.0.65 日志里对应 `慢帧 272.8ms / 等待 254.2*`）。
**这一版没动它**：预热要在主线程空闲时提前建一个一次性 WebView，属于新的取舍，留到下一轮
（现在至少有数字了）。同一份日志里设置页（绘制 61.3 / 48.1ms）与日志页（143.5ms，动画 63.7 +
绘制 68.1）仍是帧率最低的两处，靶子已记在 `docs/specs/frame-perf-design.md` §5.2。

**钉子**：`RepoOverviewMemoryTest` 5 条（分块落地 / 同名仓库不同 owner 不串 / 后到的块覆盖不丢已有块 /
超上限淘汰最久未用 / 容量必须是个位数）+ `StartupMarksTest` 2 条（同 key 只放行一次、不同 key 互不连坐）；
`StartupMarkerTest` 那条改成钉「必须走进程级闸门」并禁止退回 `resumeTick == 1`。app+translate 663 条全绿。
versionCode 169 → 170（一次提交 +1）。

### 1.0.67

**1.0.65 的失败留痕，上线一小时就答了一个拖了三版的问题** —— 外加修掉 1.0.65 自己引入的一处假标记。

① **`/user/events` 是 404，这个端点根本不存在**。1.0.65 把 `?: break` 的静默失败改成记原始响应之后，
第二次会话立刻打出：

```
23:21:43.053 事件源 /user/events 第 1 页失败：ERROR:未知错误: HTTP 404 Not Found: {"message":"Not Found",…}
```

GitHub 的活动端点里，所谓「List events for the authenticated user」就是
`GET /users/{username}/events`（[认证成该用户时返回里才含私有活动](https://docs.github.com/en/rest/activity/events)），
**没有 `/user/events`**。旧实现是「先试 `/user/events`，空了再回退到 `/users/{login}/events`」——
那条腿不但注定失败（每次进动态页先白等一次往返），回退方向在「看别人的主页」时还写反了
（会去取**你自己**的活动显示在别人的动态里）。现在只留 `/users/{login}/events` 一条腿，
`EventSourceMemory`（网络抖动时 5 分钟内不重复踩）保留。这也解释了 1.0.58 那条
「`/user/events:1` 连续三次未命中」的旧日志：不是权限、不是代理，是端点不存在。

② **修掉 1.0.65 自己引入的假标记**。`HomeScreen` 的「启动 ▸ 首页首帧取数」打在了
`LaunchedEffect(resumeTick)` 里，而 `resumeTick` 每次「切回首页」都会 +1（初值就是 1）——
于是它变成一条常驻标记：第二次会话 28 条慢帧里有 **7 条**挂着它（+20s / +22s / +27s 的切 Tab），
而 `frame-baseline.py` 新增的 `^启动` 桶会把这些帧算成启动帧：**报表看着正常，桶是错的**。
现在门控在 `resumeTick == 1`（首次组合）。启动阶段的标记只该属于启动。

③ **给「WebView 首次创建」加一行可归因的计时**（本地类目，不进慢帧注脚池）。
同一份日志里，进程内第一次进仓库页出现 `慢帧 272.8ms（等待 254.2*）` —— 是本次会话里
最大的非启动帧，怀疑是首次创建 WebView（把 Chromium 拉起来，必须主线程），
但日志里没有任何一行能证实。这行不是修性能，是**让下一次日志能回答它**。

**钉子**：`EventFetchFailureTest` +1（源码级：ProfileScreen 里不许再出现 `/user/events`，
唯一的源必须是 `/users/{login}/events`）、`StartupMarkerTest` +1（首页阶段标记必须门控在
`resumeTick == 1`）。app+translate 656 条全绿。versionCode 168 → 169（一次提交 +1）。

### 1.0.66

**仓库页「很容易重建和重新渲染」** —— 一次进入，整段加载跑三遍；关系态还要空等一次往返。

① **根因：加载 effect 的键里带了分支**。1.0.62 为了让 README 在真实默认分支到手后重取一次，
把 `repoInfo?.defaultBranch` 塞进了 `RepositoryOverviewContent` 那个 effect 的键 —— 于是
**整段加载**（仓库信息 / 语言 / 贡献者 / README）都跟着分支重跑。进一次仓库页，外部
`sharedInfo` 与缓存直出会先后把分支补上，实测 effect 一共跑 **3 遍**（真机日志 22:52:52.538 /
52.629 / 53.019，形状是同一批 `直出 repo-info ×2 / @main / repo-lang / repo-contrib` 连着三轮）。
每遍都做两件坏事：(a) 无条件把语言 / 贡献者重新打回加载态 ⇒ **骨架闪 3 次**；
(b) 换一个 `coroutineScope` ⇒ 上一遍的在途请求被取消，同一份数据**发 3 次、只落最后一份**。
改法是把 README 拆成独立的 effect（它是唯一真正依赖分支的一块，键跟着
`val readmeBranch = branch ?: repoInfo?.defaultBranch` 走，分支未知时直接返回、绝不猜），
与分支无关的那一段只跟 `(owner, repo, refreshTick)` 走；并且**重新打加载态前先看手上有没有数据**
（手动刷新除外）—— 这条是本轮骨架闪烁的直接来源，同一条约定 `ProfileScreen` 早就写了。

② **关系态（星标双向态 / Watch 档位）先直出再复核**。判定要走「网页会话 → GraphQL」两条腿，
冷的一次实测 ~800ms（`22:52:52.519 进入仓库页` → `22:52:53.320 判定`），这段时间按钮是空的 ——
用户看到的就是「先渲染一遍、结论到了再重画一遍」。新增 `RepoActions.cachedRelation`
（只读含过期），进页面当帧把旧值画上，紧接着回源复核覆盖；复核失败保留旧值而不是清空。
TTL 只有 5 分钟且第一版就有「过期会把已星标显示成未星标」的顾虑，所以这个取舍写在函数注释里：
旧值只在**一次往返**的时间窗内可见（1.0.65 起过期行不会被清扫删掉，这条直出才成立）。

**钉子**：新增 `RepoOverviewLoadTest` 4 条（源码级）—— 与分支无关的加载不许带分支键、
README 必须是独立 effect 且分支未知时直接返回、重新打加载态前必须判「手上有没有数据」、
关系态必须「先直出、后复核」且复核失败不清空。app+translate 654 条全绿。
versionCode 167 → 168（一次提交 +1）。

### 1.0.65

**一份真机日志（907 行 / 14 次启动 / 243 条慢帧明细）读出来的五件事**：两处「修了但没生效」，
一处机制互相抵消，一处列表回收导致的重建 + 跳顶，以及启动段第一次变得可归因。

① **事件源的失败留痕是死代码** —— 1.0.58 想修的「失败源不留痕」从来没生效过。
`fetchEventPages` 写的是 `PageCache.refresh(...) ?: break`，紧接着一个
`if (pageJson.startsWith("ERROR:")) Logger.net("事件源 … 失败")`。而 `PageCache.refresh`
按契约把错误响应**吞成 `null`**（`PageCache.kt` 的 `takeIf { !it.startsWith("ERROR:") }`），
所以第二行永远到不了：失败全程静默，调用方只看到「空」，然后照样 `markDead` 5 分钟。
真机证据是数量对不上 —— 3 次 `跳过刚失败过的事件源 /user/events`、**0 次** `事件源 … 第 N 页失败`。
于是「`/user/events` 为什么总是不走」在日志里一个字都没有：是 401（令牌类型不支持）、
404（端点没有）、还是断网？三种原因的处置完全不同。
现在把原始响应截下来，`null` 时补一行，且三种失败**必须分得开**（无响应 / 空响应 / `ERROR:` 原文）；
`markDead` 的判据也从「`isEmpty()`」改成「**一条都没拿到 + 抓取失败**」——
源是好的、只是这段时间没数据，不该被拉黑；回退源同样按这个判据记账。

② **个人主页的仓库列表永远暖不起来** —— 回源跟着页面一起被取消。
`loadRepos` 挂在 `LaunchedEffect` 上，「进主页 → 一眼就点进某个仓库」会在结果回来之前离开，
协程取消 ⇒ **既不写缓存也不打日志**（连 `GET /user/repos → …` 那行都没有）。
真机证据：6 次 `未命中 profile:…:repos` 里有 2 次**之后 30 行内没有任何结果行**，且两次都紧跟
「进入仓库详情页」。新增 `PageCache.refreshDetached`：整段跑在 `NonCancellable` 里 ——
对**渲染**而言取消是对的（结果没用了），对**缓存**而言是反的（用户离开不代表这份数据不要了）。

③ **清扫把「先直出再回源」删没了** —— 两条机制互相抵消。
`getStale`（stale-while-revalidate 的直出）服务的正是 `expireAt <= now` 那批行，
而 `sweepIfDue → deleteExpired(now)` 删的就是它们。于是「直出」只在**上一次清扫之后的 5 分钟内**
成立：隔一会儿再进页面，日志是 `无缓存可直出`（5 次）而不是 `L2 直出（含过期）`，
明明上一场会话写过。现在清扫只删「过期超过 `STALE_GRACE_MS`（24h）」的行 ——
过期不等于没用，过期太久才是；容量另有 `MAX_ENTRIES`（160）的 LRU 兜着。
`sweepIfDue` 拆出可直调的 `sweepNow`（节流是 `shouldSweep` 的事），口径因此测得动。

④ **自述文件：滚到底再往回滚会重建、并跳回整篇描述的最顶部**（用户反馈）。
自述文件是 LazyColumn 里**一项 4~6 万 dp 高的 item**（本仓库自己那份实测 45k~58k px），
滚到页面底部时这一项整体离开视口被回收，而旧的 `DisposableEffect` 会 `webView.destroy()` ——
`remember` 出来的 WebView 与**测量高度**（1dp 起步）一起没了。往回滚时重新组合：
(a) 新 WebView + 重新 `wrapHtml` + `loadDataWithBaseURL`（沉浸式翻译也跟着从头来）；
(b) 在高度测量回来之前这一项只有 **1dp**，4 万多 dp 塌成 1dp ⇒ 外层列表锚点全部错位 ⇒ 跳顶。
新增 `ReadmeViewHolder`（页面级持有者）：`AndroidView` 的 `onRelease` 只把 WebView **摘下来不销毁**，
挂回去还是同一个实例、同一份文档（`readmeDocKey` 指纹）、同一个高度；每次进入组合重新登记
JS 桥（复用时上面挂的是上一轮的桥，闭包指向已回收的组合 ⇒ 点图没反应）。
只保留一份、不做多份 LRU（一个 WebView 是几 MB 到几十 MB）；发布说明等短正文页不传持有者，
行为与原来一致。

⑤ **启动段第一次可归因** —— 顺带修掉「打点落在落盘边界之外」。
真机 14/14 次启动各 1 条启动慢帧（115~266ms，其中**等待段 82~190ms**），
而注脚 14/14 都是「git TLS 证书初始化完成」—— 那只是启动过程中打的一条日志，
后面 1.2~2.9 秒的帧全被归到它头上。两处原因：
- **`LogManager.init` 之前打的日志永远进不了文件**：`appender` 还是 null，导出走「文件优先」。
  铁证：`NetworkWatch.install` 每次启动都打一行基线，整份日志里 `[Reach]` 只出现过 1 次；
  `FileAppender` 构造函数里那句「清理历史日志」同样打在自己被赋值之前。
  现在 `init` 提到 `BranchbaseApp.onCreate`，并在赋值后**把环形缓冲补写一遍**（倒序 = 时间序）；
- 启动路径补 6 个阶段标记（`启动 ▸ 日志初始化 / 应用装配 / 首选项首载 / JNI 与证书 / 首次组合 /
  首页取数`）+ `FrameWatch` 的收尾标记 `启动 ■ 首帧已上屏`（注脚是「最近一条 UI 类日志」，
  没有收尾标记它会**一直粘到交互段**）。`frame-baseline.py` 同步加 `^启动` 桶并排在最前 ——
  此前启动那一帧落在「其它」里，而它恰恰是全场景最慢的一帧。
  标记文案刻意避开 `进入/打开/切换到「` 等既有场景前缀，否则会被算进别的桶、数字看着正常却是错的。

**这一版没做的（已定位，等出包 A/B）**：
- 设置页首帧绘制量的**结构性**解法。归因已经做完：22 条慢帧、绘制累计 893ms，其中 16 条首帧占
  734.6ms（单帧 22~82ms，均值 45.9ms/次；同期等待段只有 33ms）；`PageSwitcher` 是
  `AnimatedContent` 且**不保活**，所以每次进入都是「从零组合 + 从零录显示列表」——
  这是 v1.0.53→v1.0.64 这个数字不动的结构性原因，改过渡形式当然没用。
  本版只做了两处**行为不变**的减法：禁用行的半透明乘进颜色（去掉 `Modifier.alpha` 那一层
  RenderNode）、状态胶囊的圆角交给 `background(color, shape)`（不用 `clip`）；
  以及把 `commitMode` / `gitProxy` 两处**组合期读 prefs** 收进 `remember`。
  真正的三条靶子（`SubPage.Settings` 保活 / 首屏行数瘦身 / 图标与 R8）见
  `docs/specs/frame-perf-design.md` §5。
- 启动段「等待」的**性能**修复（本版只让它可归因）。已经在代码里定位到顺序与证据：
  主线程串行链 = 首选项首载（`branchbase.xml` 实测 32.6KB）→ `System.loadLibrary`（11MB .so）
  ＋ 190KB CA 读写（且与后台 `AccountChecks` 线程**抢同一把类初始化锁**）→
  首次组合里的 `persistAccount`（`Dispatchers.Main.immediate`，与等待段 r=0.957）。
  候选处置按性价比排在同一份文档里。

**钉子**：新增 4 个测试类共 15 条 —— `EventFetchFailureTest`（4：三种失败分得开、`ERROR:` 原文
不许吞、超长截断）、`ReadmeDocKeyTest`（7：换分支/换仓库/换正文/换基准目录/换令牌都必须
**不相等** —— 这个键漏维度不是命中率低，是把另一篇文档当成这一篇）、
`StartupMarkerTest`（4：六个阶段标记都在、收尾标记的 tag 不是「帧」、不许撞上其它场景桶、
脚本里 `^启动` 桶必须排在最前）、以及 `SettingsSpecTest` 补 3 条（禁用行不许 `Modifier.alpha`、
胶囊圆角不许 `clip`、组合期读盘必须进 `remember`）；`SearchCacheManagerTest` 补 2 条
（清扫不许删「刚过期」的行、宽限期至少小时级）、`PageCacheTest` 补 2 条成对用例
（`refreshDetached` 取消后仍落盘 / 普通 `refresh` 取消后什么都不写）。

### 1.0.64

**正在跑的工作流被判成失败**：`org.json` 的 `"null"` 伪值一路传到判定层。

① **根因**：GitHub 对进行中的 run / job / step 返回 `"conclusion": null`，而
`JSONObject.optString` 在值是 JSON `null` 时返回的是**字符串 `"null"`**（不是 null）。
旧的判定是黑名单反推 —— `conclusion != null && conclusion !in setOf("success","skipped","cancelled")`
算失败 ⇒ `"null"` 非空且不在名单里 ⇒ **正在跑的被算成失败**。同一个伪值还波及：
`isFailedConclusion`（详情页「只看失败」能筛出正在跑的）、失败优先排序、
`Text(job.conclusion ?: job.status)`（界面上直接显示 `null`）。

② **三层一起修（防御纵深）**：
- **解析层**：新增 `JSONObject.optNullableString` / `optText`，把「缺省 / 空串 / 字面量 `"null"`」
  统一归一；runs / jobs / steps 的 `conclusion`、`started_at`、`completed_at`、`runner_name`
  等全部改走它；
- **判定层**：`isFailedConclusion` 从黑名单改成**白名单** `{failure, timed_out, startup_failure}` ——
  未知结论、伪值都**不算失败**（少报一个失败，好过把「正在跑」报成失败）；
  `runProgress` 用同一个谓词，并按 `status` 分「运行中 / 排队」；
- **显示层**：`stateTone` / `runStatusLabel` 顶部先把伪值归一（`normalizedConclusion()`），
  不依赖上游是否干净。

③ **多状态显示**：job 行原来是 `conclusion ?: status` 的裸值（会显示 `null`）、
step 行只有色点没有文案 —— 现在两处都走 `runStatusLabel`（进行中 / 排队中 / 已取消 / 已跳过 /
超时 / 成功 / 失败…）+ `stateTone` 的文字色。只有色点的话，「跳过 / 取消 / 失败」在小尺寸或
色觉差异下分不出来。

④ **钉子**：新增 4 条（`WorkflowFormatTest`：字面量 `null` 与未知结论都不算失败、
运行中的 job 在进度里算运行中、状态文案覆盖多状态且伪值不泄漏）+ 1 条
（`WorkflowModelsTest`：`JSON null` 字段解析成 null 而不是字符串 `"null"`，覆盖 runs/jobs/steps 三层）。

### 1.0.63

日志页的「导出 .log」换成**导出日志包**：打包 zip → 落到 `Download/Branchbase/` → 拉起系统分享。

① **为什么换掉旧的**：旧实现是把整份日志塞进剪贴板 —— 长日志又慢又容易被别的输入框截断，
出了 App 就没法用。现在是完整链路：`LogManager.flush()`（写盘是异步的，不刷会少最后几行）
→ 内存里打 zip → 落盘 → 分享。单条复制（点日志行）与过滤面板里的「复制」都没动。

② **落盘按系统分两条**（这不是偷懒，是必需）：

| 系统 | 方式 | 权限 | 目录被删后 |
|---|---|---|---|
| API 29+ | `MediaStore.Downloads` + `RELATIVE_PATH=Download/Branchbase` | **不需要** | 下次写入自动重建 |
| API ≤ 28 | `getExternalStoragePublicDirectory(DOWNLOADS)/Branchbase` + `mkdirs()` | `WRITE_EXTERNAL_STORAGE`（运行时申请） | 下次写入重建 |

MediaStore 那条还顺带解决两件事：写入期间用 `IS_PENDING` 标记（别的应用读不到半截 zip）、
拿到的 `content://` Uri 可直接丢给分享窗口。API ≤ 28 的真文件必须过 FileProvider
（`file://` 从 API 24 起抛 `FileUriExposedException`）。

③ **失败要说清是哪一种**：`Result.Failed` 带 `needsStoragePermission` —— 权限问题弹窗引导去
本应用权限页（一键跳系统设置），其它问题（磁盘满、系统拒绝）只如实说明原因。
两者混成一句「导出失败」会让用户去改一个本来没问题的开关。

④ **两个坑记在这里**：
- Manifest 合并按**类名**判重：`:downloader` 已注册过 `androidx.core.content.FileProvider`，
  再注册同一个类（即使 authority 不同）会冲突 → 新增空子类 `ui/log/LogFileProvider.kt`；
- 日志内容「文件优先、内存环形缓冲兜底」：首次启动后立刻导出时文件可能还没落盘，
  没有兜底就会导出一个空包（而「导出为空」比「导出失败」更难排查）。

⑤ **钉子**：`LogExporterTest` 4 条 —— 压缩包内容一致（中文与换行原样往返 UTF-8）、
多条目各自独立、空内容也能打出合法包、文件名带时间戳（两次导出不互相覆盖、同一时刻同名）。

### 1.0.62

两个真机反馈的修复：**仓库页闪现性重建**、**头像反复蓝底再变真图**。

① **仓库页闪现性重建** —— 根因是「**默认分支未知时猜 `main` 去取数**」。
真机日志里同一份 README 在 1 秒内被取了两次：`@main`（猜的）与 `@master`（真实默认分支）。
机制：`RepositoryOverviewScreen` 的加载 effect 键是 `(owner, repo, branch, refreshTick)`，
`branch` 从 `null` 变 `master` 会让**整段加载重跑**，而第一遍已经用猜的分支取过 README 了；
`RepoPrefetcher` 同样会猜 `main` 预取 —— 那份缓存**永远不会被读取**（页面读的是 `@master`），
白打一次请求、还占 LRU 额度。改法两条：
- **分支未知就不回源**：Overview 的 README 在 `knownBranch == null` 时跳过并保持加载态；
  「猜」只允许用在**读缓存**上（猜错即 miss，无副作用），并抽成具名常量
  `DEFAULT_BRANCH_GUESS` 把这个边界写死；
- **把默认分支纳入 effect 的键**（`repoInfo?.defaultBranch`）：否则分支到手后不会重取 README，
  页面会一直停在使用猜的分支取回来的那一份；
- `RepoPrefetcher` 的 `warmOverview` / `warmTabs` 去掉 `?: "main"`：拿不到默认分支就**整块跳过**
  —— 预取本来就是投机行为，宁可少做一次，也不要写一份永远不会命中的缓存。

② **头像反复蓝底再变真图** —— 真图此前一律交给 Coil **异步**加载，于是**每一次重建都要重放
一遍「蓝底首字母 → 真图」**（切 Tab、进出子页、开 More 菜单……），而头像出现得极频繁，很显眼。
新增 `core/AvatarMemory.kt`：**解码后的 Bitmap 留在进程内**（24 条 LRU，键含账号/像素/version），
`Avatar` 首帧**同步**取内存，命中即同一帧画出来；未命中才走既有的「本地文件 → 下载落盘」并按
目标像素 `inSampleSize` 解码。顺带删掉随之无用的 `avatarUrlSized`（全仓已无引用）。

③ **给头像目录加上界**（我自己引入的风险，一并处理）：贡献者头像现在同样会落盘，
`filesDir/avatars/` 不设限会随浏览无限增长 → 加 `MAX_FILES = 200` 的上限，
超限按**最后修改时间**淘汰最旧的；淘汰顺序抽成纯函数 `evictionVictims`（从旧到新），
单测钉住「保留最新、删最旧」——顺序写反的后果是「头像刚存下就没了，每次重新下载」。

④ **新增 5 条单测**：`core/LruCache` 泛型实现（淘汰顺序、按前缀删除、覆盖写不增条数）
+ 目录淘汰策略（保留最新 / 未超限不删 / 时间相同也不炸）。注意这个 `LruCache` 不用
`android.util.LruCache` 的原因与 `:translate` 那份一致：后者在 JVM 单测里是空壳，测不到淘汰行为。

### 1.0.61

账号探测的**误判**：应用明明能用，界面却挂着「令牌已失效」。

① **现场**（其他用户的真机日志）：同一次会话里 `/user` 报「令牌已失效」，而
`/user/repos`、`/notifications`、GraphQL 全是 200 —— 令牌显然是好的。代价很具体：
用户去重新登录（没用），而且结论**粘住整场会话**（重探只在手动点或网络跃迁时发生，
网络一直没变就没人翻案）。这段判定逻辑此前**一条测试都没有**。

② **只信 GitHub 形状的 401/403**（`AccountStore.looksLikeGitHub`）：真 GitHub 的错误体是
JSON（含 `message`，通常带 `documentation_url`）；代理 / 门户 / 中转站的 HTML 403、空体 403、
自家 JSON 一律判「无法连接」而不是「令牌已失效」—— 后者的误导在于让用户去重新登录，
而真正该检查的是网络/代理。

③ **复核一次**：401/403 类结论（含封禁 / 限流）必须换端点（`/user/repos?per_page=1`）确认，
两个端点都失败才定性；复核成功则推翻并记一行「探测端点或链路上的中间人可疑」。

④ **交叉验证**（新增 `core/ApiEvidence.kt`）：`RustBridge.getJson` 成功时记一笔
（host + token 哈希、进程内、TTL 5 分钟 —— 不把凭据原文当 map 键）。判「失效」前先查：
最近用同一 token 成功过就不可能失效，降级为「无法连接」。

⑤ **证据入日志**：`GET /user (login) → 结论｜原始 <HTTP 码 + 响应体前 160 字符>`。
此前只记结论，误判时无从下手 —— 这条 bug 拖这么久，正是因为日志里只有「令牌已失效」四个字。

⑥ **钉子**：新增 13 条单测 —— `AccountStatusTest`（7 条：GitHub 形状 401/403 才算失效、
门户 HTML 403 / 空体 401 / 中转站自家 JSON 一律算连不上、封禁与限流文案优先于状态码、
形状判据本身）+ `ApiEvidenceTest`（6 条：TTL 过期、按 host 与 token 隔离、空 token 不算证据、
纯函数过期判定）。

### 1.0.60

**设备档案**：每次启动把「这台机器是什么状况」记进日志（隐藏项，只在日志里），让别人发来的
日志第一次具备**设备上下文**。

① **为什么**：别的用户发日志过来时，能看到的只有慢帧分段与缓存命中 —— 但**同样的 120ms 慢帧，
在旗舰机上是我们写得重，在低端机上可能已经是极限**。而下面几项会直接改变结论：
**刷新率**（慢帧阈值按 60Hz 写死，120Hz 上「没超 16ms」其实已经掉了 vsync）、
**动画缩放**（开发者选项把动画调成 0.5x / 关闭时，动效类反馈全部失真）、
**不保留活动**（打开后每次离开页面都销毁重建 —— 正是「每次重进页面都要重建」这类反馈的
头号环境原因）、**省电模式 / 低内存**（限频限刷新率，性能类反馈的头号混淆项）、
**debuggable**（debug 包不做 AOT、含 baseline profile 差异，性能不代表正式版）。

② **做法**：`ui/log/DeviceProfile.kt` 采集 + 纯函数格式化，每次 `App 启动` 记**5 行**
（机型/屏幕/性能/系统开关/App）。刻意只在日志里，设置页不加入口 —— 它不该变成用户要维护的配置。
采集全部 `runCatching` 兜底：读不到的项写 `?`，绝不因为某个 ROM 不给读就让整行消失。
非 60Hz、动画被调小、低内存、debug 包这些情况**行内自带提示**，读到的人不用自己换算。

③ **行式日志的硬约定**：档案拆成单行而不是多行块 —— 日志是「一行一条、按行解析」的
（`logs/<日期>/branchbase.log`，`tools/perf/frame-baseline.py` 也按行解析）。

④ **一处必须避开的坑**：档案走**本地类目**而不是 UI 类目 —— `FrameWatch` 给慢帧加的「页面」
注脚取的是**最近一条 UI 类日志**（`LogManager.lastUiMessage`），档案若按 UI 记，启动那几帧的
注脚会变成「机型 OnePlus PJD110…」，正是它注释里警告过的套娃。

⑤ **钉子**：`DeviceProfileFormatTest` 8 条 —— 固定 5 行且每行不含换行、关键事实都在、
高刷提示换算、动画被调小要标注、不保留活动/省电模式要醒目、debug 包要标注、缺项写 `?` 不写 `null`。

### 1.0.59

翻译模块的缓存键**少了变体维度**：换后端 / 换模型 / 关掉占位符保护之后，旧译文继续命中。

① **问题**：`Translator` 的键是 `(源语言, 目标语言, 归一化原文)`，但译文内容还取决于
**谁翻的**（MyMemory ⇄ DeepSeek、模型名、自定义接入地址）与**怎么翻的**（占位符保护开关）。
于是用户在设置页换到 DeepSeek（期望质量提升）之后，**旧后端的译文照样命中、新后端一次都不会被调用**
—— 用户看到的是「换了没效果」；同理，把「保护代码与链接」关掉做对比排查时，命中的仍是保护版译文。
这与 1.0.58 修的「键里带秒级时间戳（永远 miss）」是同一类错误的反面：**错命中**。

② **做法**：键扩成 `(源语言, 目标语言, 变体, 归一化原文)`，变体 = `provider|model|baseUrl`
＋占位符保护开关（`TranslateConfig.cacheVariant()`，由 `TranslateRuntime` 以取值函数注入，
改完设置下一页即生效、不用重启）。**刻意不含 API Key**：同一后端同一模型，换 Key 不改变译文，
算进去等于「换 Key 就把整库缓存作废」，白白重烧额度。样式 / 对照方式也不进变体 ——
它们只影响页面表现，这正是「切样式不重翻」能成立的原因。

③ **顺带修掉一处撞键风险**：键的各字段改用**长度前缀**拼接（`3:en|2:zh|8:mymemory||5:hello|`）。
裸 `|` 拼接时，原文里出现 `|` 可能让两组不同的 (变体, 原文) 拼出同一个键，
而缓存撞键的后果是**返回另一段的译文**（不是慢，是错）。

④ **可观测**：`TranslateStats` 增加 `hits` / `misses` / `hitRate`；`Translator` 每批记一行汇总
（`一批 12 段：命中 9 / 未命中 3（变体「mymemory||protect=1」）`，经 :app 注入的 `log` 回调进日志）。
此前「翻译缓存有没有在干活」完全不可见 —— 而命中率低说明**键对不上**，不是缓存没生效。

⑤ **钉子**：新增 7 条单测 —— `TranslateCacheTest` 加 3 条（变体隔离 / 跨进程按变体隔离 /
长度前缀防撞键），新增 `TranslatorCacheVariantTest` 4 条（同变体只翻一次 / **换后端必须重新翻**、
换回旧后端仍命中 / 保护开关进键 / 命中率统计）。

### 1.0.58

「缓存命中率低」不是缓存层没生效，而是**两处真 bug** —— 修掉之后动态页不再每次重拉。

① **贡献日历的键里带着秒级的 `now`**：区间 `[now-364 天, now]` **同时是缓存键的一部分**
（`profileKey(login, "calendar:$from:$to")`），于是**永远不可能命中** —— 每进一次动态页都
打一遍 GraphQL，贡献墙只能等网络回来再画（真机 77.6ms 的绘制帧就是这么来的）。
真机日志里三次进页面拿到的键分别是 `…07:04:22Z` / `…07:04:24Z` / `…07:04:29Z`。
改成**按 UTC 天取整**：结束点取「**明天** 00:00Z」（取今天 00:00Z 会把今天那一格排除在区间外，
墙上的「今天」永远是空的），起点 = 结束点 − 365 天。同一天内键稳定 → L1/L2 命中（TTL 10 分钟），
跨零点自然滚动。新增 `ContributionRangeTest`（4 条），钉的就是「**同一天内多次调用必须给出同一个区间**」。

② **失败的源不留痕**：动态页先走 `/user/events`（认证用户自己的活动，含私有仓库），
空了/失败了才回退到 `/users/{login}/events`；而 `PageCache.refresh` 只在拿到有效响应时才写缓存，
于是每进一次动态页都要**先等一次注定失败的往返**（日志：`/user/events:1` 连续三次「未命中」，
同期的 `/users/SunsetRNE/events:1` 在 L1/L2 命中）。新增 `EventSourceMemory`：进程内、
TTL 5 分钟、键带账号（`"$login|$path"`，换账号不连坐）、拿到数据立刻撤销；
同时把失败原因打进日志（原先 `startsWith("ERROR:")` 直接 break，什么都不记，导致
「这条腿为什么总是不走」只能靠猜）。新增 `EventSourceMemoryTest`（6 条）。

③ **两条不是 bug 的 miss，顺便说清**：
- 首页计数（TTL 5 分钟）与通知（TTL 2 分钟）过期后回源是**设计** —— 它们要的是新鲜度，
  而且用户看到的是 `cachedFirst` 直出的旧内容 + 后台刷新，不是空转等待；
- 消息页的预取键与页面键**是一致的**（`notifListPath(participating = false)` 就是页面默认值），
  预取没有白做，15:04 那次 miss 只是距上次预取 6 分钟 > 2 分钟。

### 1.0.57

切 Tab 不再重建页面：`TabSwitcher` 改成**保活**（访问过的目的地留在组合树里），并补上配套的
「重新可见即重新校验」。

① **为什么改**：上一版（1.0.56）把数据层做到了 L1 同帧命中，但**组合本身**仍会被销毁 ——
`AnimatedContent` 在退场动画结束后把旧内容移出组合树，于是「切走再切回」是全新一次组合：
页面 effect 重跑、列表重新构建、`remember` 全部归零。用户的原话是
「每次重进页面都要重建页面，浪费时间」。

② **做法**：访问过的目的地各占一层（顺序由纯函数 `keepAliveVisited` 维护），切换只改透明度
（沿用 fade-through 的时长与曲线），**当前页压在最上面**（zIndex）；
**完全隐藏后不再绘制** —— `drawWithContent` 里判 alpha（阈值 0.004，避开插值尾部的 1e-7 那种值），
组合与状态仍保留。这就是保活的取舍：省下的是组合与重建，付出的是内存与布局。

③ **配套（不做就是静默的数据变旧）**：保活之后页面的 `LaunchedEffect(Unit)` 一辈子只跑一次。
新增 `rememberPageResumeTick()`（首次算 1，之后每次「隐藏 → 可见」+1），页面把它加进 effect 的键，
回来时重新校验一遍（先直出缓存 → 按 TTL 决定是否回源，命中就是同帧、通常零网络）。
已经接上：首页计数、消息页首屏、个人页仓库列表与动态页两路数据、仓库内六个列表页。
两个细节：**重新校验时不再置加载态**（已有数据还显示 loading 会把列表闪一下）；
**tick 而不是直接拿 `LocalPageActive` 当键** —— 后者在「切走时」也会重启 effect，
把正在飞的回源请求取消掉。

④ **钉子**：`PageTransitionsTest` 那条「两个切换器都必须下发 `LocalPageActive`」跟着改了形状 ——
保活把下发点挪进了 `KeepAliveTab`，所以现在钉两件事：全文件有**两处** `LocalPageActive provides`
（一个都不能少），且两处都必须由 `pageIsCurrent` 判定。规则本身比原来更要紧：
`TabSwitcher` 保活后，「隐藏的 Tab」是**长期**留在树里的（不再只是动画那 220ms），
少了 `LocalPageActive=false` 它们会长期抢返回键。

⑤ **没做的**：`PageSwitcher` 不保活（路由 key 带 payload，不适合常驻）。所以「返回上一层再进去」
仍然是重建 —— 那一层的解法是状态保活（ViewModel / 进程级状态），留到下一轮。

### 1.0.56

重进页面不再重新读盘：本地缓存加**进程内一级（L1）**、读路径不再写库、命中情况可见。

① **现状（两笔实打实的浪费）**：`SearchCacheManager` 直连 Room，每次重进页面（切 Tab、
返回再进、重开详情）都要走一遍跨线程调度 + SQL + 游标；而 `get()` 的第一行是
`dao.deleteExpired(now)` —— **每读一次缓存就写一次库**（DELETE 事务）。重进一个页面往往要读
好几个 key，于是「打开页面」这件事在磁盘上平白多出几笔写。

② **做法**：新增 `MemoryCache`（LRU（访问序）+ 两条预算：条数 200 / 12MB —— 只限条数会被
大 README 把堆吃掉）。`SearchCacheManager` 变成两级：**L1 命中同帧返回**、
**L2 命中回填 L1**（下次同页重进就是同帧）、`delete` **两层一起删**（只删 L2 的话
`getStale` 会把 L1 的旧值又直出回来）。过期清理从**读路径**挪到**写入路径**：
进程内一次 + 之后每 5 分钟一次，判定提成纯函数 `shouldSweep` 便于单测。

③ **可观测**：「重进页面到底还付了什么」此前只能猜 —— 页面自己那句 `GET /xxx → 200`
**命中与否都会打**，证明不了任何事。现在四种结果各记一条 DEBUG（`L1 命中` / `L2 命中` /
`直出（含过期）` / `未命中`），跑一轮 S1–S5 就能看出每个页面的数据来自哪一层、
有没有系统性 miss（miss 说明键或 TTL 有问题，而不是缓存层没生效）。

④ **钉子**：新增 10 条单测 —— `MemoryCacheTest`（过期不算新鲜但仍可直出 / 类型不匹配不算命中 /
LRU 淘汰时刚访问过的留得住 / 字节预算 / 覆盖写不重复计字节）+ `SearchCacheManagerTest`
（L2 回填 L1 / 读路径不写库 / 清扫节流纯函数 / 两层同删 / 写入按类型 TTL）。
`SearchCacheDao.deleteExpired` 改为**返回删除条数**（日志要看得见，否则清理路径不可观测）。

⑤ **边界**：L1 只管「同一份 JSON 字符串」，**不做解析结果缓存** —— 解析记忆化留在页面自己手里
（如消息页按原文记忆化）。跨进程（冷启动）仍走 L2。

### 1.0.55

「页面内容从骨架变成真实内容那一刻」不再跳、不再糊：新增元素级原语 `PlaceholderSwap`，
把三处替换收口到一处。

① **先把锅找对**：用户反馈的是「那一刻不舒服」，而不是页面过渡。查下来问题出在替换本身 ——
`Crossfade` 有三个固有行为，全都读成「不舒服」：**容器尺寸在两态之间取大者**（内容一落地，
高度当帧变成内容高度，下方整片被顶下去；骨架 4 行 / 内容 30 行的分区最明显）、
**两态同时半透明重叠着淡**（中段灰块与文字糊在一起）、**骨架无条件立刻显示**
（缓存命中常在 1~3 帧内拿到数据，闪一块灰再立刻换掉 = 「闪了一下」）。

② **做法** `PlaceholderSwap(loading, skeleton, content)`：
骨架**延迟 120ms** 才现身（延迟期内它仍占着高度，版式不会塌一下再撑开）；
替换时**骨架先退干净 120ms、内容延迟同样时长再进 160ms**（与页面级「退场淡出早收」同一个思路）；
容器从 `Crossfade` 换成 `AnimatedContent` —— 它自带 `sizeTransform`，高度变化是**动画**而不是跳变。
微光透明度仍在 `graphicsLayer` 里读（绘制期消费），延迟窗口内不会每帧重组。

③ **收口**：动态页的 `RegionSwap`（统计卡 / 类型分布 / 热力 / 时间线四个分区）与贡献墙的
`Crossfade` 全部改走它，本地那份 `RegionSwap` 实现删除。
`CrossfadeLayoutTest` 的覆盖钉子从「≥3 处」改为「≥1 处」并写明原因：剩下那一处是活动区
「有内容 ↔ 空/失败说明」的整块换，另外两处迁走后由原语自己套 Column，调用方不必再记这条规矩。

④ **边界**：`skeleton` 与 `content` 仍应尽量同尺寸。不同尺寸不会跳了，但会看到一段高度动画 ——
那是兜底，不是许可证（写在原语注释里）。

### 1.0.54

把页面切换的**抖动**当成一条物理问题来修：抖动的定义是**速度突变（急动度）**，
所以两件事一起做 —— 换掉端点速度不连续的曲线，并拿掉第二个运动体。

① **曲线**：进场从 `LinearOutSlowInEasing`（`cubic-bezier(0,0,0.2,1)`）换成
`CubicBezierEasing(0.25, 0, 0.15, 1)`。前者**起步速度是平均速度的 5 倍**（t=0 直接弹射），
位移越短越像「抽一下」—— 用户对它的描述就是「有种过度抖动感」；新曲线两端速度都是 **0**，
且中段比标准 S 曲线（`0.4,0,0.2,1`）更早发力，所以既不弹射也不黏。退场改成 `LinearEasing`：
旧页现在只做淡化，而透明度没有速度感 —— 原先的 `FastOutLinearInEasing`（末帧还在加速）
只会让最后可见的一两帧掉得特别快，看起来像闪一下。

② **只让一页动**：旧页从「反向滑出、滑动走满 180ms」改成「**原地**淡出 100ms」，
位移 1/4 → **1/10 屏**，进场 300 → **220ms**。两页同时动、曲线还一进一退时，
相对速度一直在变，眼睛读到的不是「一页推进」而是「画面在晃」；现在屏幕上只有一个运动体。

③ **起播门控** `PageMotion.ENTER_DELAY_MS = 33`（≈2 帧，**进出两段都延迟**）：
状态一变 `AnimatedContent` 立刻起播，而目标页的首次组合正好压在同一帧（真机 100~240ms，见
`frame-perf-design.md` §5），表现是「刚动一下 → 定住 → 猛地跳过去」。延迟把这段重活挪到动画
开始之前，代价只有 33ms 起播等待。**边界**：它只盖得住「一两帧」级别的首帧开销，
仓库详情那种 200ms+ 的首帧还得靠页面首帧瘦身或预取。

④ **重页过渡台账** `PageLevel.heavyFirstFrame`：首帧重的页放弃方向位移、只做 fade-through。
台账标在路由上（三个路由都是各自文件里的 `private sealed interface`，集中清单拿不到类型、
还会随重构悄悄失效），优先级由纯函数 `transitionKindFor()` 决定 ——
**新增 3 条单测**钉住「重页优先于方向」这条顺序。当前台账两页：仓库详情（244ms，动画主导）、
设置页（一轮 7 条慢帧，绘制主导）。判据写在规格里：**≥3 条慢帧且主段是「动画」或「绘制」**，
「等待」型不标（那是主线程被占，换过渡形式没用）。

⑤ **试过又退回去的，连同理由一起入库**：中间那版给推进加了**整页缩放（94%→100%）+ 视差**
（旧页只走 60% 距离、缩到 96%）。真机观感**更晃** —— 全屏内容在位移中缩放会重采样
（文字发虚、边缘游移），两页速度不同又让相对运动更不稳定。结论「**整页位移期间不要叠加缩放**」
写进 `ui-design.md` §3 的取舍清单，避免以后重走。

⑥ **顺带落地的量尺**（这一版所有取舍的依据）：`tools/perf/frame-baseline.py`（取数 / 聚合 /
改前改后对比）+ `docs/specs/frame-perf-design.md`（口径、四类归因、验收清单）。
取数走 App 自己的 `FrameWatch` 日志 —— 设备命令侧的 `dumpsys gfxinfo` 被守护拦、
`perfetto` 不在放行名单，而 `FrameWatch` 与 `framestats` 同源且带页面注脚。

### 1.0.53

把 1.0.52 那类 bug 钉成**源码级钉子**：`Crossfade` 的 lambda 体必须是一个 `Column`。

① 为什么必须钉在源码上：`Crossfade` 的实现是 `Box { 每个状态各一层 }`，子元素是否重叠是**布局期**的事；
JVM 单测没有 Compose 运行时（渲染不了布局），当时 14 条单测 + `assembleDebug` 全绿，
只有真机截图看得出来 —— 这类规则和 `BackConsumptionTest`（返回键）、`PageTransitionsTest`（切换器）
一样，只能钉形状。

② 做法：新增 `CrossfadeLayoutTest` —— 扫 `src/main/java` 下所有 `.kt`，对每个 `Crossfade(` 调用点断言
「lambda 箭头之后的第一行代码是 `Column(`」（跳过空行与 `//` 注释行，并放行 `) { x -> Column(…) {` 同行写法）；
另有一条**覆盖性**断言（当前全项目 3 处调用点：`RegionSwap`、动态页活动区、贡献墙），
防止规则写错后恰好一条都不匹配而「假绿」。

③ 顺带统一形状：动态页活动区的 Crossfade 原先只把 `Column` 套在 `else` 分支里
（结构上安全 —— `if/else` 是单个语句，但形状与另两处不一致），现在套在最外层，
规则才能用一条覆盖所有调用点。这条也是新钉子自己抓出来的第一处。

④ 边界：若将来把 Crossfade 换成别的切换器（例如 `AnimatedContent`），钉子会报
「Crossfade 之后 12 行内没有 lambda 箭头」并提示同步更新，而不是静默失效。

### 1.0.52

修 1.0.49 引入、**真机截图才暴露**的严重版式 bug：`Crossfade` 的内容落在 **Box** 里，多子元素会互相叠加。

① 现场（真机装 1.0.51 后截图）：动态页「贡献墙」的网格与图例压在同一位置，
「活动类型分布 / 活动热力 / 最近活动」三块整段叠在一起，整页看起来像错版。
根因一句话：`Crossfade` 的实现是 `Box { 每个状态各一层 }`，交给它的多个子元素**不会纵向排列**，
而是在同一坐标上叠着画。而这一版恰好把三处「多子元素」的块塞了进去：

- 贡献墙的非加载分支（网格 Row + 图例 Row 两段）；
- 活动区的三块分区（六个 composable：三个 SectionTitle + 三个 Column）；
- `RegionSwap` 的骨架与内容本身（`repeat(4) { EventRowSkeleton() }`、`forEach { EventRow(...) }`
  本来就是多行）。

② 改法：三处各套一层 `Column(Modifier.fillMaxWidth())`，其中 `RegionSwap` 内部统一套 ——
把「Crossfade 是 Box 不是 Column」这件事在**一处**收口，调用方不必知道。
（`Box` 与 `Column` 的子元素布局差异不报错、不崩溃、单测也照过：这一轮 14 条单测全绿、
`:app:assembleDebug` 也绿，只有真机截图看得出来 —— 这就是「动画 / 版式改动必须在真机上过一眼」的实例。）

③ 复验方式：装完进「动态」页，概览三卡 / 贡献墙 / 类型分布 / 活动热力 / 最近活动 应各占各的位置，
不再互相重叠（上一版的截图正是这里叠成一团）。

### 1.0.51

修 1.0.49 顺手引入的一处**静默版式回退**：动态页「概览」三张统计卡不再等宽铺满。

① 现场（代码层复现，尚未上真机）：1.0.49 把概览卡包进 `RegionSwap` 之后，`Modifier.weight(1f)`
加在了 Crossfade 的**外层容器**上，而 Crossfade 的内容装在一层 **wrap-content** 的内层 `Box` 里 ——
卡片自己不声明撑满，就各自缩到「文字宽」（「7」/「近 7 天」那种）并靠左排，
三张卡从「三等分」退化成「三段左对齐的小盒子」。此前 weight 是直接加在 `StatCard` 上的，
所以这个回退是**改加载态时才引进来的**，不报错、不崩溃，只有看图才发现。

② 改法：`StatCardSkeleton` 与 `StatCard` 都显式传 `Modifier.fillMaxWidth()`
（weight 仍留在 Crossfade 上负责三等分，卡片负责在自己的槽位里撑满），
并把「为什么必须显式声明」写进注释 —— 下次再往 Crossfade / AnimatedContent 里塞带 weight 的卡片，
会踩同一个坑，而这类坑不会有任何编译或运行期提示。

③ 逐条核对过另外三处 `RegionSwap`（类型分布 / 活动热力 / 最近活动）：骨架与内容本来就
`fillMaxWidth`（`TypeBar` 靠内层 Row 撑满、`ActivityHeatmap` 与 `EventRow` 自身 fillMaxWidth），
所以只有概览卡这一处需要显式声明。

### 1.0.50

接上一版（1.0.49）的**真实数据复验缺陷**：events 接口返回的顺序**不是按时间倒序**的。

① 现场：真机截图里「最近活动」前三行是 77d563e / e00b6a6 / 85dc7f9，而它们的 `created_at`
分别是 06:38:39 / 06:31:37 / 06:43:34（UTC）—— 时间忽大忽小。用
`GET /users/{login}/events/public` 抓原始 JSON 复核，同样如此：接口返回的是**按事件 id 倒序**，
`created_at` 只是事件自身的一个字段，两者并不一致。后果都在显示层：

- 相对时间忽大忽小（「4 小时前」下面跟着「1 天前」，再跟回「4 小时前」）——这本身就是
  「不像真实数据」观感的一部分；
- 上一版新增的 `collapsePushes` 口径是「**相邻**条目 + 同仓库 / 同分支 / 同一天」，
  顺序一乱，同一天的推送就被切成好几段。用抓到的 30 条真实事件模拟：不排序是 13 行，
  日期在 09-15 → 09-13 → 09-14 → 09-12 之间来回跳；按 `created_at` 排序后是 9 行、日期单调递减。

② 改法：`parseEvents` 的出口按 `createdAt` 倒序排一次（稳定排序：同一时间保持接口原序），
`fetchEventPages` 在**分页拼接后**再整体排一次 —— 单页排序盖不住分页边界上的乱序。
两处都写明「调用方拿到的一定是有序列表」的契约，避免以后再各自排一遍。

③ 钉子：`ActivityFeedTest` 加 2 例（共 14 例）——「解析后按时间倒序、不沿用接口顺序」
（用真机抓到的三条乱序数据，并断言时间单调不增）、「乱序的事件流折叠后仍聚成一串」
（三条乱序推送 → 1 行、次数 3、保留 06:43 那条的 sha：顺序不同，这三条本来会各自成行）。

### 1.0.49

动态页两件事：**「最近活动」接真 + 连续推送折叠**、**加载态从「整页骨架 + 第二层加载文字」收敛为「分区骨架就地填充」**。

① 症状（真机复现）：进「动态」页看到的是「骨架 → 又一层『加载中…』文字 → 内容」。
根因是**两块数据不是一起到的**：整页的 `loading` 门只代表事件流，而贡献日历走 GraphQL、通常更慢 ——
事件到齐时整页骨架让位，`ContributionWall(loading = calLoading)` 紧接着又渲染一次
`Text("加载中…")`（`ContributionWall.kt` 的加载分支）。同一屏因此叠了两层加载态，就是那一下「闪」。
另外「动态概览」三张卡在日历未到时报的是 `${stats?.week ?: 0}` —— **0 也是内容**，
用户会先读到 0、再看着它跳到真实值，这是第三处小闪。

② 加载态收敛：**取消整页 loading 门**，每一区按**自己的**数据就绪度在原地由骨架淡入内容
（新增 `RegionSwap`：Crossfade + 元素级「出现 / 消失」的 220ms 规格；`ProvideShimmer` 仍是整页一层，
所有骨架共用一条微光）。贡献墙的加载态从一行文字换成**同尺寸骨架网格**
（`ContributionWallSkeleton`，复用活动热力那份 `SkeletonGrid`，两处不会再各改各的）；
概览卡未就绪给骨架值条、**失败给「—」而不是 0**；类型分布 / 活动热力 / 最近活动各自带骨架，不再整块溶解。
「空 / 失败」态也不再整页居中：它只占活动区那三块的位置，概览与贡献墙照常显示 ——
日历明明已经拿到、却因为事件流为空而整屏报错，这个组合是不成立的。

③ 「最近活动」接真：原先 `ActivityEvent` 只有 type / repo / detail / createdAt，`detail` 在解析层就拼好，
显示层拿不到任何**真实对象**。实测 `GET /users/{login}/events/public`：最近 30 条里 **28 条是 `PushEvent`**，
而 events 接口把 PushEvent 的 payload 裁剪到只剩 `repository_id` / `push_id` / `ref` / `head` / `before`
（没有 `size`、没有 `commits` —— 提交数与提交信息**拿不到就是拿不到**），
逐条渲染必然是一屏几乎一样的「推送到 main · \<sha\>」，观感就像占位假数据。现在：
- 事件模型补上 `actor` / `actorAvatar` / `title` / `branch` / `head` / `pushCount`（真实字段能取到的都不再丢）；
- 行渲染改为「actor 真头像 + 右下角事件类型角标（Material 图标 + `TintRole` 语义色，换掉
  `⇧ ＋ − ★ ⑂ ◉ ⇄ ◆` 这些灰 emoji 字形）+ 仓库名（粗体）+ 真实对象标题（PR / issue / 发布 / 复刻 / wiki）
  + 相对时间」，并且**整行可点 → 进对应仓库**（此前这一页只读不跳，「看得到去不了」）；
- **折叠连续推送**：同仓库 + 同分支 + 同一天（本地时区）的相邻 `PushEvent` 合并成一行
  「推送到 main · 8 次推送 · 最新 77d563e」（GitHub 自己的 feed 同样是合并的）。
  只在**相邻**条目之间折叠，不跨天、不跨其它事件 —— 跨天合并会把「今天 3 次 + 昨天 5 次」写成 8 次，
  那是在编造事实；组内保留最新一次的 sha，它是这一组里唯一有定位价值的东西。
  顺带修掉 `IssuesEvent` / `PullRequestEvent` 把 `opened` / `closed` 原样拼进中文句子的问题（走 `eventAction` 映射）。

④ 钉子：`ActivityFeedTest` 12 例 —— 折叠口径 7 条（同天折叠并保留最新 sha / 不跨天 / 不跨分支 / 不跨仓库 /
中间夹其它事件即断开 / 单条原样 / 无分支信息仍按仓库与天折叠）+ payload 映射 5 条
（推送取到 actor·分支·短 sha 且**不编造标题**、PR 取真实标题与编号、星标无标题无分支、按事件 id 去重、
`ERROR:` 与空串 → 空列表）。测试用「本地时区固定时刻」而不是 `now - 24h`，跑在午夜附近也不会随机失败。

⑤ 边界（本轮未做）：切走再切回「动态」Tab 时，`events` / `calendar` 是 `remember`（普通状态，
不进 `TabSwitcher` 的 `rememberSaveable` 槽）—— 页面重建、重新走一次 cache-first，
所以仍会闪过一帧分区骨架（现在是淡入，不再是硬切）。真要「重入零骨架」需把活动状态上提到 `ProfileScreen`
（与仓库列表同样的做法）或加内存快照，属于下一轮。
**未做真机渲染验证**：本轮改的是动画与版式，需真机复验「首次进入只剩一层加载态」与「折叠条数 = 当天推送组数」。

### 1.0.48

个人主页三处加载态从「一行灰字」换成骨架屏：**热门仓库区 / 仓库页 / 动态页**。

① 原先三处都只是 `Text("加载中…")`（热门仓库与动态页是 13sp 的居中/左对齐灰字，仓库页是整屏居中）。
代价有两条：**看起来像卡死** —— 静态文字没有任何进度感，而这恰恰是「加载态该不该动」的差别
（同一段等待，呼吸的占位块与死住的灰块主观时长差很多，这条结论早写在 `ui/theme/Motion.kt`）；
以及**内容到达时整段跳一次** —— 占位是 1 行文字，内容是 N 张带边框的卡片（热门仓库 / 仓库页）
或「概览三卡 + 贡献墙 + 活动热力图 + 事件行」（动态页），两者高度差着几百 dp。
动态页尤其吃亏：首屏要等 `/user/events` 最多 3 页（300 条硬上限）+ GraphQL 贡献日历，
是三个页面里等待最久的，而它此前给出的信息量最少。

② 做法：骨架**照真实结构 1:1 复刻**（同样的圆角 / 边框 / 内边距 / 行高），并复用既有的微光规格 ——
屏幕级 `ProvideShimmer` 只包一层（整屏骨架共用一条动画），占位块用 `skeletonBlock`
（alpha 留到绘制期读，只失效绘制、不触发重组；这两条正是 `Motion.kt` 里点名的两个坑）。
新增 `RepoCardSkeleton`（热门仓库区与仓库页**共用一份**：两处真实卡片本来就是同一个 `RepoCard`，
各写一份的话改卡片尺寸只会改到其中一处，另一处就开始在数据到达时跳）、
`ProfileActivitySkeleton`（顺序与尺寸对齐真实内容：概览三卡 → 贡献墙 → 活动热力 → 最近活动）。
两处刻意的取舍：动态页骨架**不含「活动类型分布」** —— 那一段按数据非空才渲染，
放进骨架就是先给用户一个必然消失的区块；仓库页**保留搜索框与语言筛选**（不依赖数据的静态结构
照常渲染），只把下面的列表换成占位卡。

③ 占位数量取 3（`PROFILE_REPO_SKELETON_COUNT`）而不是「按屏高铺满」：
热门仓库区最多 4 张卡（`take(4)`），占位多于内容会出现「骨架比内容还长、数据回来页面缩短」的反向跳动。

### 1.0.47

远端可达性判定的完善 —— 「先没开 VPN 打开 App、之后再接入 VPN，远端还是打不开」的修复。
① 症状与两条独立成因（各自都能单独造成这个症状）：**连接池绑在切换前的网络上** ——
Rust 侧 `shared_http()` 此前是进程级 `OnceLock<Client>`（换不掉），池里的连接是在旧网络
（没梯子时那张）上握手完成的，默认网络换成 VPN 后它们既不可用也不会自己消失，后续请求继续
复用、一路超时；
以及**启动那次的负面结论被记账** —— 账号健康检查只在 `MainActivity` 启动时跑一次，没有 VPN 时
判出 `UNREACHABLE` 写进本地账号状态后无人复检，两个预取器（通知 45s / 仓库 60s）也把失败那次
记进了去重窗口。
② 判定口径（三档 + 四种跃迁）：`NetworkKind` 取 `OFFLINE / DIRECT / VPN`，档位按固定优先级算 ——
非 VPN 网络用 `NET_CAPABILITY_VALIDATED` 判「出得了网」而不是「有没有网」（Android 的「已连接」
只说明链路在），**VPN 网络则不看 VALIDATED**：真机 `dumpsys connectivity` 取证（OnePlus / Android 16，
FlClash：`NetworkInfo ni{VPN CONNECTED}` + `Transports: CELLULAR|VPN Capabilities: …&VALIDATED` +
`InterfaceName: tun0`）显示它的 VALIDATED 继承自底层网络，刚建链那一小段可能还没写上，
据此判离线会漏掉最该抓的 `VPN_UP`。
只有**网络恢复 / VPN 接入 / VPN 断开 / 换了一张网**四种跃迁才重探，同网的带宽与计费抖动一律忽略
（否则弱网下会反复重置连接池、反复打 `/user`）。VPN 优先于「换网」：挂 VPN 时网络句柄也会变，
原因记错会把「到底走没走 VPN」这条唯一的排障线索埋掉。
③ 改法：跃迁时做三件事 —— 丢共享连接池（新增 `nativeResetHttpClient` → Rust
`reset_http_client()`，两份进程级客户端 —— 共享 + 上传专用 —— 都从 `OnceLock` 改成可丢弃的
`RwLock<Option<Client>>`；在途请求各自持有引用计数，不会被掐断）、清两个预取去重窗口
（窗口在发起时记账，失败那次同样占着它）、重探账号。
监听用 `registerDefaultNetworkCallback`（含 `onCapabilitiesChanged`），350ms 防抖躲开 VPN 建链期
「旧网已断、新网还没 VALIDATED」的中间态，`MainActivity.onResume` 再兜一次（后台回调没投到时不该
带着旧结论）。只用已声明的 `ACCESS_NETWORK_STATE`，不新增权限。
④ 钉子：`ReachabilityPolicyTest`（15 条，逐条锁死四种跃迁与三类不该触发的形状）、
`core/src/api/client.rs` 的两条 Rust 单测（重置后确实重建 / 重建出来的客户端仍能发请求，走回环
服务）、`JniSignatureTest` 自动把新增的原生函数与 Kotlin 声明钉在一起。
⑤ 边界：直连的大陆网络本身是 `VALIDATED` 的（能上国内站点），「这张网到不了 GitHub」没有任何
本地系统事实能表达 —— 所以 `DIRECT` ≠ 远端可达，真正的可达性仍由 `GET /user` 给出，本机制保证的
是**换了路径就重新判定**。设计记录见 `docs/specs/reachability-design.md`。
**未做真机安装验证**（debug 包与已装正式包签名不同），待用真机复验：没开梯子启动 → 接入梯子 →
远端应在一个探测周期内恢复。

### 1.0.46

README 长文被截断的修复 —— 正文高度上限 `20_000` → `200_000`（真机截图：正文停在一张表格中间，
紧接着就是「许可证 License」）。
① 根因：正文 WebView 的高度被钳在 20,000 dp，而那里的注释写着「超出部分由 WebView 内部滚动」——
该前提在 `LazyColumn` 的 item 里不成立（`RepositoryOverviewScreen.kt:240`）：外层列表把这一项滚过去
就直接进下一节，**被钳掉的后 2/3 在 App 里没有任何入口**。这也与架构约定相反 —— 正文 WebView 的
高度就等于整篇内容高度，滚动交给外层原生列表（`docs/specs/modules-design.md` §1）。
② 取证：GitHub 侧返回的是**完整** HTML（旧 README 187,503 字节、结尾就是「（待补充）」）；
截断点落在这份 HTML 的 34.2%（字节 64.1K / 187.5K），且是**竖直切断**（高度被钳的特征；HTML 被截断
会露出未闭合标签的乱码）；按同一套 CSS（16px / 1.5 行高、正文宽 ≈438 CSS px）模型估算该文档高
≈44,700 px，20,000 px 落在 45%，与实测吻合（表格行被挤成单字列后更高，故截断点更靠前）。
顺带排除：首列被挤成每行两三个字不是本 bug，是 GitHub 表格 CSS 在 ~470px 窄视口下的行为
（同一行里有长标识符 `EditorPalette.VisibleSurfaceIds`）。
③ 改法：上限只用于挡「脚本取到离谱的 `body.scrollHeight`」这类异常（200k px ≈ 700KB 级中文正文，
正常 README 碰不到），注释换成真机现象 + 架构约定，免得下一个人又把它当显示上限。
④ 副产物：1.0.45 的自述文件拆分已把本仓库 README 从 ≈44.7k px 降到 ≈14.9k px，落回原上限之下 ——
症状在本仓库先一步消失，但上限本身仍是地雷（别人的长 README 照样在中间被切）。

### 1.0.45

自述文件拆分 + 版本变更记录收敛（纯文档，无代码行为变化）。
① 根 `README.md` 1154 → 405 行：模块族（翻译 / 下载 / 图片查看器 / 编辑器 / 作业日志 + 运行轮询）、
界面规格（配色与弹层 / 深色主题 / 动效）、页面重绘（运行详情 / 发布 / 消息）三类深度设计记录迁入
`docs/specs/modules-design.md`、`ui-design.md`、`screens-design.md` —— 正文逐字搬运，只去 emoji、
加章节号、把仓库根相对链接改成相对本文件的链接；README 每节只留结论摘要 + 指向，并新增
「📚 文档导航」表。
② 失效引用一并改指：`ReleaseNotesEditor.kt` / `ReleaseEditParts.kt` 注释里的 `README.md:804-821`
（拆分前就已指错，它指向的是动效表而不是消息卡片的「行首恒为 32dp 识别槽」）、
`prototypes/release-redesign.md` 的三处行号引用、`settings-design.md` 的两处「见 `README.md` 某板块」。
③ `version.properties` 的逐版注释（1.0.22 ~ 1.0.44 共 23 条）与 `versionCode` 流水（129 ~ 146）
收敛成 `docs/specs/VERSION-NOTES.md`，文件 244 行 / 26.8KB → 66 行 / 6.6KB，只留格式契约 + 指向 +
3 个经典示例（分点式多项修复 / 带实测数字的功能型 / 工程治理型各一）；两个读取方
（`app/build.gradle.kts` 的 `Properties.load()`、`tools/build/assemble.sh` 的 `grep '^versionName='`）
都只看键值行，取值不变。
④ `docs/README.md` 的收纳地图与索引同步，并补登一直漏掉的 `prototypes/release-redesign.md`。

### 1.0.44

设置页账户卡的头像 —— 圈选处只有字母，没有真实图标与圆形裁切。
AccountRow 原来把「写死的灰底首字母 Box」当成了头像实现：它**根本不接头像地址**，
于是 AvatarCache 的本地缓存与账号的 avatar_url 都在，设置页也永远只显示一个字母
（首字母本是 theme/Avatar 内部「图还没到」的兜底层，而不是账户卡的实现）。
现在账户卡改走统一 Avatar：本地缓存优先 → 缺缓存回落 avatar_url 网络图 → 两者都
没有才首字母，并按 CircleShape + ContentScale.Crop 裁切（与首页 / 个人页 / 账号
管理页同一个组件）。
顺带补上「地址从哪来」：新增 Account.avatarUrl —— 快照 avatar 缺失时回落会话里的
user.avatar_url。老版本单会话迁移成的账号只有会话、没有快照，裸 avatar 会让它们
连预热都跳过（MainActivity 同源改用 avatarUrl）。账号管理页也改用同一属性。
SettingsSpecTest 补两条钉子：账户行必须用 Avatar 且不许再写死首字母；设置页必须
把 account.avatarUrl 传给账户行。新增 AccountAvatarTest(6) 钉住回落契约。

### 1.0.43

星标 / 关注 / 复刻三按钮的判定规则 + 网页会话通道 ——
① 判定：这三个按钮此前**没有任何判定**，三个都无条件跳同一个列表页（星标者 / 复刻 /
   关注者），既没有「已星标」的双向态，也不区分仓库是不是自己的。规则现在收进
   RepoRelationRules（纯函数 + 22 条单测，因为每一处误判都有真实后果：复刻判错会对
   别人的仓库弹「不能复刻自己的仓库」，星标判错则是点一下**给别人的仓库取消了收藏**）：
   星标点击 = 收藏 ↔ 取消收藏（乐观更新 + 失败回滚）、长按 = 星标者；
   关注点击 = 四档 Watch 面板（Participating and @mentions / All Activity / Ignore /
   Custom）+ Watch settings、长按 = 关注者；
   复刻按持有者分流 —— 自己的仓库进复刻列表，他人仓库走网页版流程（账户 / 命名 /
   重名校验 / 只复刻默认分支），组织禁用则置灰并说明原因。
   判定输入三档：网页 sidebarAbout（最准，一次拿全，还带回 forkabilityError 与 Custom
   的可勾选项）> GraphQL（一次查询）> 本地 owner==login（**零网络**）。本地那档放在最前，
   所以自持仓库的按钮不会「先错后改」。
② 加载效率：仓库信息原先在仓库页与项目页各取一次 —— 同一个进入动作发两个一模一样的
   GET /repos/{o}/{r}，而头部与三个计数都在等它。现在统一由仓库页取、项目页消费；
   parseRepoInfo 补回一直存在于响应里却被整段丢弃的 allow_forking / fork / parent；
   关系态按账号键缓存 5 分钟（星标/关注成功后立即回写，不留自相矛盾的缓存）。
   刻意**不**进 RepoPrefetcher 的预取包：页面进入时本就会判定，预取只会把它变成两次请求。
③ Custom 通知：仓库级的自定义通知没有公开 API（REST 的 subscription 只有 subscribed /
   ignored 两个布尔，GraphQL 的 SubscriptionState 只有三态，都表达不了「只收 Issues +
   Releases」），网页走内部端点 POST /{o}/{r}/notifications/subscribe。而 OAuth token
   到不了那里 —— 实测 github.com 的 HTML 与内部端点只认浏览器会话 Cookie，带
   token / bearer / Basic 一律 302 到 /login。所以新增嵌入式 WebView 登录一次
   （GithubWebLoginScreen）、导出 Cookie 存本机（GithubWebSession），网页请求交给 Rust 侧
   （core/src/api/web.rs），并照搬网页版的防伪头（X-Fetch-Nonce 每次页面加载都变，
   故每次写入前先取一次页面）。其余能力一律走官方 API —— 只有点 Custom 且没有会话时
   才引导登录。
④ 列表：星标者 / 关注者原先把 403 / 404 / 限流 / 真没人一律折叠成「暂无内容」。GitHub
   2026-07 起已把 /stargazers 与 /subscribers 限制为管理员与协作者可见，这个歧义从
   理论问题变成了常态 —— 现在按状态码分别给话，并补上 per_page=100（此前默认 30 条
   且没有翻页入口）。

### 1.0.42

旧版日志的兼容清理 + 沉浸式翻译的两条渲染规则 ——
① 旧版（≤1.0.40）把日志直接写在 files/ 根下、不带轮转，从旧版升上来的机器上会留一个
   **孤儿文件**：新路径是 logs/<日期>/branchbase.log，而启动清理只扫 logs/ 下的目录，
   扫不到它。现在启动时单独清一次 —— 没有就跳过，删不掉也不抛（几 KB 的残留，
   绝不该影响启动）。
② 沉浸式翻译的渲染规则两处：
   · 标题（h1–h6）的译文原来插成兄弟节点，会落在 markdown `h1 { border-bottom }` 的
     横线**下面**，看着像「引用了下一段」的卡片、跟标题脱开（真机截图就是这样）；
     改成插进标题内部 —— 标题只接受短语内容，所以用 span（`<div>` 进 `<h1>` 与
     `<div>` 进 `<ul>` 是同一类非法结构），并按标题层级缩放字号、去掉卡片底色。
   · 语言切换行（`English | 中文`）不再翻：它是导航不是正文，翻出来是「英文| 中文」
     这种四不像（截图里正有一条）。语言名写成 `[Ee]nglish` 双写而不是加 `(?i)`，
     因为同一条正则要同时在 Kotlin 与页面脚本（`new RegExp` 不带 flags）里跑。

### 1.0.41

慢帧日志的「开关 + 轮转」与两处首帧瘦身 —— 上一版把仪表装上了，这一版让它可以
长期开着、并且开始还债。
① 开关：慢帧日志的默认值改由**编译通道**决定（正式编译默认关、Beta 默认开，
   见 app/build.gradle.kts 的 FRAME_WATCH_DEFAULT），设置页
   「关于与诊断 → 慢帧日志」随时可覆盖 —— 正式版用户要抓一次卡顿也能开。
② 轮转：日志改成 `logs/<北京时间日期>/branchbase.log`，跨过北京时间 00:00:00
   换新目录，**旧目录直接丢弃**（原来磁盘上无上限，log-redesign 文档记着这条）。
③ 仪表漏洞：慢帧明细原来 400ms 限流，把「更慢的那帧」也一起吞了（真机出现
   「小结 240.9ms、明细最大 179.8ms」）—— 现在限流窗口内**只要这一帧更慢就照记**。
④ 首帧瘦身（真机实测「进入设置页」43~89ms、「进入日志页」58~99ms，其中重组≈绘制）：
   设置页 `Column + verticalScroll` → `LazyColumn`（首帧只组合可见的那几组）；
   日志页删掉一次多余的整页重组（`remember` 初始化之后又补拉一次 `LogManager.all()`），
   统计徽章改成一次遍历；「原始日志」从「1000 条 join 成一个大 Text」改成逐行惰性。

### 1.0.40

慢帧守望（帧级定位）—— 「切页那一下卡了多少毫秒、卡在哪一段」原先只能靠开发者选项 +
`adb shell dumpsys gfxinfo <pkg> framestats`，而那条路有三个绕不开的硬伤：只保留最近
~120 帧（90Hz 约 1.3 秒，人去点永远慢半拍）、dump 自身跑在被测量进程的主线程（测一次
就自己造一根柱子）、取数要另开终端/分屏且还得防着被测 App 被 cached app freezer 冻住。
现在把测量搬进 App 自己：Window.addOnFrameMetricsAvailableListener 取每帧分段
（等待/输入/动画/布局/绘制/上传/下发/交换，与 framestats 同源），≥32ms 记一条明细、
每 60s 记一条小结，页面归属取「最近一条 UI 日志」（不另造「当前页面」状态）。
首轮实测已能直接定位：进设置页 95.9ms（动画 43.7 / 绘制 45.5）、进日志页 113.8ms、
仓库详情页数据到达后一帧 198.1ms（动画 129.0）—— 而布局恒 0~2ms、输入恒 0，
说明瓶颈在「首次组合 + 首次绘制」，不在布局。
顺带修掉两处：日志写盘其实是**覆盖写**（FileAppender 用了截断模式，磁盘上永远只剩最近
一批，而「设置 → 日志 → 导出 .log」读的正是这个文件）；慢帧日志把自己当成了「页面」，
日志里套了五层。
设置页：行首图标与右端的值改按整行垂直居中（它们被内层 Row 的默认 Top 对齐顶到行顶，
说明折行后尤其明显）。

### 1.0.39

发布页重排 + 附件（导入即落盘、先建 release 再传资产）—— 编辑页原来是 694dp 的垂直预算
（类型 81 + 三个字段 176 + 固定 200dp 的描边正文盒 233 + 「设为最新」卡片 56 + 间距 112），
一屏装下就没地方放附件，而 release 的一半价值在资产。现在压到 ≈360dp：标签 / 标题 /
目标分支**并成一行**（标签是等宽 chip、分支是行尾只读 chip）、「设为最新」并进类型行、
统计挪进分组头、分组之间改用 1dp 发丝线。「更新内容」去掉包裹框，改用编辑器的**行标识槽**
（无框 + 行号 + 当前行底色 + 定宽标记列，3 行起步自动增高），折行对齐走 TextLayoutResult
（一条逻辑行折成多行时行号只占第一视觉行），「槽宽恒定」连槽内部也遵守。
「生成说明」不再整段覆盖：生成的行在行号槽里带 + 号、行底淡绿，可「全部保留 / 丢弃」，
于是那个「替换现有更新内容？」的确认弹窗也删掉了。
附件走**先落盘再上传**：系统选择器给的 content:// 是临时凭据，拿到就复制进
getExternalFilesDir/release-uploads/{owner}/{repo}/{tag}/（**不用 cacheDir**——系统低存储会清它），
表单与附件清单以 JSON 落在 filesDir/release-drafts/，改字段 900ms 防抖落盘，未发布保留 7 天。
发布是两步（资产必须挂 release 上）：先 create/update 拿 id，再逐个 upload_release_asset 到
uploads.github.com（与 API 不同源，不复用 base_url；name/label 走 URL 编码）；拿到 id 后记下来，
附件失败重试不再 create（同名 tag 会 422 already_exists）。上传目前非流式（reqwest 的 stream
feature 会连带 wasm-streams，离线取不到），改为读进内存 + 256MB 上限，升级路径写在 post_binary 注释里。

### 1.0.38

设计文档重组：草图与结论分家 —— 原先 .gitignore 里 /design/（草图）与 /docs/（文档）
是**一起忽略**的，代价是 core/src/html/mod.rs 长年引用一份 docs/html-parser-design.md，
而它从未进过版本库、丢失后无从找回（注释指向不存在的文件比没有注释更坏）。
现在按「这个结论半年后还有效吗」一刀切：/docs/ 入库（README 收纳规则 + specs/ 重点
文档），/design/ 仍只放草图、永久不入库。补回 html-parser-design.md（按 matcher.rs
实际行为与 16 个单测写，章节号对齐代码里既有的 §3 / §5.1 两处锚点）；NAVIGATION-NOTES
与 BUILD-NOTES 从根目录移入 specs/；三份原型「说明与落实方案」抽入库副本到
specs/prototypes/（草图本体仍不入库，另加互指）。README 项目结构块与文档政策随之重写。

### 1.0.37

分支同步入口从概览页整行收进底部栏 ⋮ 气泡 + 模式按预览结论禁用 —— 原先那条入口是
描边整行（border + 圆角），紧跟在星标/复刻/关注下面、压在 README 之上，信息量为零
（一行字加一个「›」）却和三个主操作同级；而且**不看权限**：别人的仓库也照显示，
点到最后一步才失败。现在收进 bubbleEntries（与 PR/提交/设置同级），只在 canPush 时
出现；它是盖在 Tab 上的全屏页而不是 RepoPage（塞进去会让 when(page) 多一条走不到的
支路），所以气泡项拆成 BubbleEntry.Page / Action 两支。同步页三种模式也不再「永远
可点」：ahead=0（目标已是最新）三种全禁 + 主按钮置灰并改写文案，behind>0（目标有独有
提交）时仅快进必被服务端拒绝（422）故禁掉；判定抽成纯函数 syncModeAvailability
（新增 BranchSyncModeTest 5 例）。主按钮文案带上动作与后果：合并/快进 A → B、
覆盖 B（丢弃 N 个提交），取代笼统的「同步 A → B」。

### 1.0.36

工作流通知点进去能落到「这一次」run 的详情页 —— 此前只落到仓库的「工作流」tab。
根因：GitHub 不在通知里给 run id。CheckSuite 的 subject.url 常常直接是 null
（社区讨论 #158253），有值时也是 .../check-suites/<id> —— check 域编号，当 run id 用
会打开编号巧合的无关 run（1.0.29 修过一次）。唯一能用的是标题：
"<workflow> workflow run[, Attempt #N] <status> for <branch> branch"（与 gitify 从真实
报文反推的正则一致）。点击时补一次 /actions/runs?branch= 配对，用 run 的 updated_at
与通知时间最近来收口；名字/分支/attempt/结论任一不符、或时间偏差超 24h 就退回列表
并 Toast 说明，绝不猜编号开一个「看起来像」的无关 run。三个纯函数有单测（18 例）。

### 1.0.35

消息页左右滑都能标记已读 —— 对齐 DioHub - Dev（basic_notification_card.dart 的
Slidable 左右两个 ActionPane 都是 Mark as read）。此前只放开 StartToEnd（右滑）：
从哪一侧滑纯粹是握持习惯，左滑在单手 / 手小的场景下更顺手，没有理由拒绝。
背景提示按方向贴边 —— M3 1.4 的 backgroundContent 签名是 @Composable RowScope.() -> Unit，
**不带方向参数**，方向从 SwipeToDismissBoxState.dismissDirection 读：从左往右滑时内容右移、
露出的是左边缘，提示就该靠左。多选态仍一律禁用滑动，未读行才可滑。
design/messages-redesign 原型的滑动手势同步支持两个方向（translateX 允许负值 + 贴边镜像）

### 1.0.34

消息页「长按 → 单条动作面板」状态机修复 + 批量失败回滚范围修正
① 接线缺陷：NotificationList 的 onLongClick 一直传 enterSelection，而 sheetTarget 只有
   多选条「更多」会赋值 —— 快捷动作面板的非多选分支从引入起就是死代码，长按退化成
   「进多选」，README 与 design/messages-redesign 原型描述的「长按出单条动作」从未生效。
   改为 onLongClick = { sheetTarget = it }，多选回到它该在的位置（面板末尾的选项）。
② 修好接线后暴露：面板里的单条「标记完成」只写本地、从不调 markNotificationDone
   （该接口此前只在批量路径里用过），刷新后条目原样回来。抽出 markDoneRemote
   （本地乐观归档 → 远端 DELETE → 失败按 id 回滚）并接到单条路径上。
③ 批量失败改为**只回滚失败的条目**：整批回滚会把远端已改成功的条目在本地撤回，
   用户看到「批量失败」、刷新后一部分又自己变已读，而这正是「回滚为了跟远端一致」的
   反面。规则抽成纯函数 bulkRollbackTargets，新增 NotificationBulkRollbackTest 6 例。
   失败项保留选中以便直接重试；静音不回滚也不给撤销（本地无可见状态可退）。
④ 退出多选不再重置 bulkRunning：批量是仍在跑的远端长任务，旧实现把两者绑定，
   退出后能再触发一批（两批并发打远端，120ms 限流间隔失效），且旧批次收尾的
   exitSelection() 会清掉用户新选的一批。现按 bulkSeq + 选择是否被改过决定收尾。
⑤ 点击已读消息不再重复发远端写请求（GitHub 同秒写请求有二级限流）。

### 1.0.33

消息页通知卡片改成「元信息行在上」的信息顺序 —— 参考 DioHub - Dev
（github.com/namanshergill/diohub，view/notifications/widgets/notification_cards/
basic_notification_card.dart）：仓库 #号 · 原因 · 时间提到标题**上方**，标题居中，
评论预览（作者：正文）下移到卡片底部。原顺序是「标题 → 预览 → 元信息」，不看标题就不知道
这条是什么，可看了标题又不知道来自哪个仓库、多久之前 —— 只能一路扫到卡片底部再折回标题；
把定位坐标（哪来的、什么时候）提前后，元信息一行为标题提供了阅读语境。预览仍是「要不要
点进去」的关键依据，只是排在标题之后，标题永远第一眼看到。骨架屏（NotificationSkeleton）
的占位条顺序同步换成「先短后长」；design/messages-redesign 原型（app.js / style.css）
一并同步。未读竖条、识别槽、多选语义一律不动

### 1.0.32

发布（Releases）三档性质与三个页面重绘 —— 对齐官方语义：正式发布 / 预发布 / 草稿
三选一（此前是两个含义重叠、还能同时勾上的开关，「最新发布」在 App 里根本没有概念）；
列表「新建发布」从占满整行的描边空框收成标题行右侧的 30dp 圆形「+」，条目改为
tag 胶囊打头 + 性质徽章 + 名字 + 元信息；「最新发布」走权威端点 /releases/latest 判定
（列表接口每条不带 latest 标记），拿不到才退回近似规则；详情页去掉「一个附件一个框」
改用分隔线分区；编辑页去掉四个 OutlinedTextField 的四边框改「标签在上 + 一条底线」，
只给多行正文保留描边，并补「生成说明」（官方 generate-notes）、补 make_latest 开关。
底层：GitHubApi 的 create/update_release 新增 make_latest，新增 latest_release_id 与
generate_release_notes（各带 JNI 导出）；新增 JniSignatureTest 把 83 对
external fun ↔ Java_* 逐参数逐类型钉住（JNI 签名对不上编译期查不出来）

### 1.0.31

常态图标去灰 —— iconPrimary 浅 #525560→#000000、深 #B1BAC4→#FFFFFF。图标是图形
不是长文本，21:1 的对比不构成阅读负担，而原来的中灰在浅色下有种「发灰、像没加载出
颜色」的观感；只换常态图标：iconSecondary（次要/禁用）留中灰以保留「未选中」语义，
正文与次级文字、border 描边、灰底填充一律不动，52 处 Primer.IconPrimary 调用点未改

### 1.0.30

运行详情页卡片流重绘 —— 三段式头部（补 head_commit.message）+ 进度条；JobRow 改
JobCard（修掉嵌套点击，补 runner 字段显示与步骤相对时长条）；按状态过滤分段控件；
注解按 check-run 名字归回任务卡片；产物行尾下载（新解析 archive_download_url）；
顶栏补刷新/浏览器打开/重新运行/复制链接；JobDetailContent 升级为日志页 JobLogScreen
（步骤 chips + 搜索 + 过滤 + 分组折叠 + LazyColumn），运行详情页删掉 200 行日志小窗；
五件共享小件抽成 DetailScaffold.kt

### 1.0.29

运行中的工作流改为「轮询状态、不轮询日志」—— 新增 RunPollPolicy（间隔阶梯 5s→15s→30s、
计费网络只降速不停止、失败退避封顶 60s、运行中+前台才轮）；运行详情页按
newlyCompletedJobIds 差分在 job 定稿时抓一次日志并自动补进界面；运行历史页与作业详情页
增加「回到前台强制对齐」；修正「任务没结束时取不到日志」被显示成「加载失败」的问题；
顺带修 CheckSuite/CheckRun 通知把 check id 当 run id 深链到无关 run 的 bug

### 1.0.28

修回上一轮收敛造成的对比度回退 —— 色板补 dangerText（浅 #9E1C24 / 深 #F85149，
此前只有 successText/accentText/warningText，红色文字无处可取、只能拿填充色 Red500 顶），
4 处危险文字改用它（账户状态·异常 4.00→6.94、安全警报标题 3.61→6.26、StatusChip D、
决策「危险」标签）；StatusChip A 的 Blue600 改 AccentText（深色 4.02→6.60）；
决策「推荐」标签的文字改 SuccessTextStrong（2.88→5.9）；与 WarningSurface 搭配的
警告文字统一 WarningTextStrong（4.38→5.6）；新增 ThemeContrastTest 钉住
「浅色下文字角色必须比对应填充色更深」等三条

### 1.0.27

主题彻底收敛（第二轮）—— 架构落地时漏掉的 20 余处零散硬编码按「深色下读不读得出来」
清完：差异行未变更正文（分支对比 / 提交差异）、预发布与草稿徽章、账户状态胶囊、
安全警报横幅、工作区提示条、「推荐 / 已星标 / 分配给我」等彩色块；
工作流状态点与搜索页 PR 徽章不再照抄浅色色板的 success/danger/warning；
色板补 doneSurface（Primer.PurpleSurface），胶囊描边统一 Primer.Border；
新增 ThemeConvergenceTest：浅色专属取值只许出现在色板里 + 禁止 6 位十六进制
（抓到决策卡片「推荐」标签 Color(0xEAF9F0) alpha=0 实际透明的写法）

### 1.0.26

作业日志获取抽成独立模块 :joblogs —— 取数（同一 jobId 的并发调用合并成一次下载）/
分组切段/内存与磁盘缓存都收进模块，日志来源与缓存由 :app 注入（JobLogWiring.kt）；
运行详情页与 Job 详情页不再各写一条取日志路径，且在仓库页共用一个 store；
工作流日志块配色改为跟随主题（CodeSyntax.CodeBg + Primer.TextPrimary，
去掉写死的 0xFF24292F / 0xFFF6F8FA）；新增 WorkflowLogThemeTest 钉住这两条

### 1.0.25

文件页只读预览正文色改跟随主题 —— 去掉硬编码的 Color(0xFF24292F)（浅色主题取值，
深色下是「深灰字压深色底」），改用 Primer.TextPrimary（与搜索页代码块同一约定）；
新增 FileViewerThemeTest 钉住本页不得再出现该硬编码

### 1.0.24

文件页编辑态接上 :editor 代码编辑器 —— 去掉 Material 输入框的一圈方框，
改为等宽 + 行号 + 无边框，底色与只读预览同一块（CodeSyntax.CodeBg）；
编辑器外观契约落到 applyEditorAppearance，表面类色板补齐（滚动条轨道 / 行号面板 /
括号配对 / 选中浮窗）；新增 FileEditorWiringTest 把这条接线钉在源码上

### 1.0.23

关于页改紧凑单屏版 —— 图标 52dp 与名称同行 + 右侧校验结论胶囊；
信息行上下留白 12→8dp 并补分隔线，拆成「版本信息 / 构建校验」两张卡片；
原独立校验横幅去重（结论进胶囊、说明并进卡片）；总高约 780→590dp

### 1.0.22

返回键消费链路补全 —— PageSwitcher 补上下发 LocalPageActive（退场旧页不再抢返回键）；
个人页下级页 / 本地仓库决策页 / 任务详情 / 文件页决策页与编辑态 / Issue 评论编辑态
各自消费返回键（与页面内返回箭头同一条路径）；Git 悬浮球绑定「本地仓库（Git）」模式

---

## 三、`versionCode` 流水（449 → 129）

- **449**：登录引导真机修复二 —— 录屏解析出的三处：冷启动逆向揭示（`ThemeRevealHost` 首次运行时 `claimed` 已为 1、
  缺 `target == 0f && r == 1f` 的落定护栏 → 反面主题整屏铺出再缩回开关；深色冷启动是整屏白闪）、
  切主题两次闪（主题已变而效果未起跑的那一帧按 r=0 画；`r == 0` 也算揭示中）、
  交接帧形状与圆心（`HandoffIconCorner` 按厂商分档 + `iconShape` 圆角方形 + 圆心取屏幕中点）；
  `BrandMomentTest` +3 条钉子。**未改变模块 ABI**；`:app` 1671 / 0 / 1 —— 见 §二 2.0.1 ㉕（一次提交，故 +1）。
  **B4c 顺延到 450。**

- **448**：B4b —— `ReadmeWebView`（1,599 行）能力注入：搬入模块 + 正文 CSS 资产 + 7 个字体 Web 常量；
  **首次定义** `BrowseEnhancements` / `TranslateHost` / `TranslateBubbleSession` / `ImageHost` /
  `BrowseServices` / `BrowseFonts` / `BrowseFontPick`；9 类 `:app` / `:translate` / `:imageviewer` 能力全部改注入
  （交接单列 8 类，审计补出第 9 类鉴权策略 `authorizationFor`）；壳 `ui/repository/ReadmeShell.kt` 薄封装 +
  逐项接线，`:app` 的 5 处调用点零改动；4 个测试文件 + 1 条断言随代码搬进模块，`:app` 新增
  `ReadmeShellWiringTest` 2 条。**改变了模块 ABI**；`:app` 1668 / 0 / 1、`:feature-browse` 96 ——
  见 §二 2.0.1 ㉔（一次提交，故 +1）。


- **447**：B4a 修复 —— 446 的提交漏暂存模块文件的两处编辑（模块仍 import `com.branchbase.R`，CI `47500646543`
  编译失败、Beta `47500646523` 已取消）；本单补上那两处改动（与本地已验收内容逐字一致），并把
  **B4b / B4c 顺延到 448 / 449**。见 §二 2.0.1 ㉓（一次提交，故 +1）。

- **446**：B4a —— `MarkdownBody`（604 行）搬进 `:feature-browse`：模块挂 compose 编译器插件 + `:theme-api` /
  `:ui-kit` / material3 依赖；两处文案改成读 `LocalBrowseStrings`（模块只出 key，壳映射成 `R`）；
  新增 `BrowseStrings` 接口 + `LocalBrowseStrings` + 2 个 key（`STATE_COMPLETED` / `ACTION_COPY`），
  壳侧 `browse/BrowseStringsShell.kt` 实现、根组合 `BranchbaseTheme` provide 一次；`:app` 调用点零改动。
  测试随代码搬（`MarkdownBodyTest` 20 条进模块）+ `:app` 新增 `BrowseStringsWiringTest` 2 条。
  **改变了模块 ABI**（`BrowseStrings` / `LocalBrowseStrings` / 2 个 key + `MarkdownBody` 全部符号）；
  `:app` 1703 / 0 / 1、`:feature-browse` 59、`:core-json` 14 —— 见 §二 2.0.1 ㉒（一次提交，故 +1）。
  ⚠️ **这一版有缺陷（漏暂存，CI 编译失败、无 beta tag）**，由 447 修复；B4b / B4c 顺延到 448 / 449。
  **B4 拆三单（用户裁决）**：B4a = 446 + 447 修复、B4b = 448（`ReadmeWebView` 能力注入）、
  B4c = 449（读设置组件 + `Theme.kt` / `Motion.kt`）。

- **445**：B3 余下 —— D6 三件事裁决后补完：新建 `:core-json`（`optNonNullString` + 认码 /
  `engineErrorStatus`，Kotlin 包名仍是 `com.branchbase.core`，`:app` 的 import 零改）；
  `SearchQuery` / `SearchType` / `SearchTarget` / `RepositoryModels` / `RepoPage` + `RepoDeepLink`
  搬进 `:feature-browse`，模型层字符串一律返回 `BrowseTextKey` / `BrowseText`，壳侧
  `browse/BrowseTextShell.kt` 穷尽映射成 `R.string`；`:app` 只留同名薄封装与扩展属性（调用点零改），
  源码改动 3 处（跨模块智能转换 1 处 + 两处 `TimelineEntry.Event` 的 `text` + 1 行 import）。
  **改变了模块 ABI**（新模块 + 一批 `internal` 转 public + `EngineCodes` 转 public）；
  `:app` 1721 / 0 / 1、`:feature-browse` 39、`:core-json` 14 —— 见 §二 2.0.1 ㉑（一次提交，故 +1）。

- **444**：B3 的可落地子集 —— 新建 `:feature-browse`：外跳守卫 `UriSchemeGuard`（19 行，`internal` → public）+
  面包屑纯函数 `BreadcrumbPath`（109 行，从 `RepositoryModels` 函数级拆出）+ §4.1 的四组接口
  `BrowseContracts`（只有接口没有实现）；测试随代码搬（`:app` 1733 → 1718，模块 15），接线扫描留 `:app` 并改名；
  `:app` 源码改动 1 处（跨模块后 Kotlin 不对别模块公开属性做智能转换）。
  **改变了模块 ABI**（新模块 + `isSafeExternalUrl` 转 public）；**B3 余下待裁决**（`SearchQuery` /
  `SearchTarget` / `RepositoryModels` 其余被 `R.string`、core 收口函数、`RepoDeepLink` 三处钉住）——
  见 §二 2.0.1 ⑳（一次提交，故 +1）。

- **443**：B2b —— 阴影对 `CardShadow.kt` / `CardShadowModifier.kt` + `CardSurface` / `DrawerOptionRow`
  （691 行）搬进 `:ui-kit`，行为零变化；三颗可见性钉子（`sigmaToMaskFilterRadius` 与 `DrawerOptionRow`
  转 public、`LocalIsDarkTheme` 的声明搬进 `:ui-kit` —— 后者是 434 / 436 审计漏掉的耦合）；
  两个源码扫描测试留在 `:app` 但改读模块（`CardShadowSourceTest` 扫两个根）。
  **改变了模块 ABI**（新增三个公开符号）；`:app` 源码改动 1 行（删 `Theme.kt` 的声明）——
  见 §二 2.0.1 ⑲（一次提交，故 +1）。

- **442**：登录引导真机修复八处（遮罩 alpha 层级 / scope 覆盖关系 / 冷启动字形滑入 / 进程级冷启动判定 /
  可打断的主题揭示 / 切换器垫随主题走的画布底色 / 入口卡宽度上限顺序 / 终态帧浅色不再铺暗场层）；
  后果与边界（尤其 ⑥ 的成因是推断、⑧ 的回归钉子）见 §二 2.0.1 ⑱（一次提交，故 +1）。

- **441**：登录引导重构（方向「暗场点亮」）+ 权限核对：品牌时刻（首次安装完整播放 2170ms，交接帧与系统
  启动画面逐像素对齐）、欢迎页 / 两个介绍页 / 设备码等待 / 换取令牌 / 密钥填写 / 失败页 / 文档弹层、
  `WaitingGlyph` 等待态、`checkLoginScopes` 纯函数 + `ScopeGate` 拦截页 + 账号「已授予的权限」子页；
  新增 5 个源文件 2,030 行 + 3 个钉子测试 523 行，图标清单 119 → 115。交接帧尺寸 160 / 112 按规范推出、
  未在真机上量过；主题揭示只在欢迎页生效 —— 见 §二 2.0.1 ⑰（一次提交，故 +1）。

- **440**：`package-perf` 腿改只读构建缓存，砍掉腿尾 2.2m 的 `~/.gradle` 上传（439 实测）：
  perfBeta 附件预计早约 2 分钟补上，Beta 墙钟预计回到 ~10m；后果是打包阶段产物不再进跨 run 缓存
  （这些任务输入每次都变，本来几乎不命中）。无 Kotlin / 资源 / Gradle 构建输入改动（2.0.1）
  —— 上面 §二 2.0.1 ⑯（一次提交，故 +1）。

- **439**：Beta 两段式发布：`package` 拆成「三条渠道」+ `package-perf`（perfBeta），`publish` 第一段
  先发三个渠道 + 签名，`publish-perf` 只追加 perfBeta APK 到同一个 release；注册表生成器加
  `--only` / `--exclude`（未知 id 失败），`variants-test.sh` 钉住两段矩阵与清单。
  后果：拿到常用包 ~9.8m → ~6.9m；最终仍 5 附件，但发布页短暂 4 个；perfBeta 失败时停在 4/5。
  正式版 workflow 未改。无 Kotlin / 资源 / Gradle 构建输入改动（2.0.1）
  —— 上面 §二 2.0.1 ⑮（一次提交，故 +1）。

- **438**：构建提速第二单：CI 的 `rust` job 改路径触发（+ 每日定时）、`dev` / `trial` 编译腿改只读缓存、
  Beta 的 `package · perfBeta` 抬 JVM 内存（实验）；三处的后果与边界写进 §二 2.0.1 ⑭；
  顺手把 ⑬ 里的预测数字换成 437 的实测。无 Kotlin / 资源 / Gradle 构建输入改动（2.0.1）
  —— 上面 §二 2.0.1 ⑭（一次提交，故 +1）。

- **437**：构建提速单：两个发版 workflow 的 compile→package 交接清单改为从 `settings.gradle.kts` 推导
  （补上漏掉的 `theme-api/build` / `ui-kit/build`）；CI 的 `r8-floor` 改「R8 相关输入变了才跑 + 每日定时 +
  手动」；新增本地快循环 `tools/build/fast-check.sh`；实测「无改动编译」固定开销 4m44s（未动 JVM 参数）；
  规格新增 §4.3 模块 ABI 口径。无 Kotlin / 资源 / Gradle 构建输入改动（2.0.1）
  —— 上面 §二 2.0.1 ⑬（一次提交，故 +1）。

- **436**：B2a 抽 `:ui-kit` 共享 UI 底座：`BranchbaseIcons` 3,714 行 + `TintChip` / `TintTag` /
  `LoadState` / `LocalizedText`(+Compose) 294 行 = 6 个文件 / 4,008 行搬进新模块，`:app` 改依赖它、
  源码零改动；只搬对 `:app` 零耦合的部分（阴影对与读设置的 3 个组件、271 个字符串留后续批次）；
  图标生成器输出路径同步；`:app` 1703 / 0 / 1 skipped（2.0.1）
  —— 上面 §二 2.0.1 ⑫（一次提交，故 +1）。

- **435**：B1 抽 `:theme-api` 纯令牌模块：`Color` / `ThemePalette` / `HighContrastPalettes` /
  `UiProfile` / `TintRole` 共 745 行搬进新模块，`:app` 改依赖它，行为零变化；Kotlin 包名不变
  （跨模块 split package，B2 起收敛），模块只依赖 Compose BOM + `androidx.compose.ui`；
  两个源码扫描测试的路径改读模块源码；`:app` 1703 / 0 / 1 skipped（2.0.1）
  —— 上面 §二 2.0.1 ⑪（一次提交，故 +1）。

- **434**：`:feature-browse`（`:appLite` 第一步）抽取规格：只读目标页 24 个文件 / 15,435 行依赖
  13 个 `:app` 内部包与整份 `res`，只读子集里 5 个文件含写链路、另有 RepositoryScreen 整文件是 Git 工作台，只能函数级拆分；裁决 lite 能力范围与共享 UI /
  资源归属（`:theme-api` 纯令牌 → `:ui-kit`，保持 `nonTransitiveRClass=true`），排 B1–B7 批次；
  只改文档与版本号，无 Kotlin / Rust 源码变化（2.0.1）
  —— 上面 §二 2.0.1 ⑩（一次提交，故 +1）。

- **433**：OAuth / 密钥申请的 scope 由 4 项补到 8 项（`user` / `read:project` / `delete_repo` /
  `workflow`）：编辑资料、项目页、删除仓库、提交 workflow 文件都需要它们；登录页清单、密钥创建链接
  预填、双语文案同步；旧 token 不自动补 scope，需重新登录（2.0.1）
  —— 上面 §二 2.0.1 ⑨（一次提交，故 +1）。
- **432**：撤销 428 的「debug 包暂停自动续期」临时护栏（根因是过期 `.so`，428 已换回 CI 构建；
  护栏让 `SingleFlightRefreshTest` 的 4 条在 debug 变体下变成 0 请求），保留 `RustBridge`
  缺符号的 `ENGINE_UNAVAILABLE` 兜底；`:app` 1703 / 0 / 1 skipped（2.0.1）
  —— 上面 §二 2.0.1 ⑧（一次提交，故 +1）。
- **431**：应用监控刷新开销：state 下沉到帧卡/方块、方块 2 秒一刷、图表在 draw 阶段读 state，
  避免 1Hz 整页重组；摘要版本号去重（2.0.1）
  —— 上面 §二 2.0.1 ⑦（一次提交，故 +1）。
- **430**：应用监控首帧 `ArrayIndexOutOfBoundsException`：`FrameWatch` 分段数组 9 项（含 TOTAL），
  面板阶段名只有 8 项，`names[8]` 越界；快照截到前 8 段 + 纯函数防御 + 回归用例（2.0.1）
  —— 上面 §二 2.0.1 ⑥（一次提交，故 +1）。
- **429**：设备流轮询的网络错误改为可重试（浏览器授权时 App 在后台，旧实现把一次 `NETWORK`
  当终态取消设备流，用户回来只看到「连不上服务器」）；留在 10 分钟窗口内，回前台下一轮拿 token（2.0.1）
  —— 上面 §二 2.0.1 ⑤（一次提交，故 +1）。
- **428**：紧急修复 OAuth 登录闪退：427 的本地 debug 包用了过期 `jniLibs`（缺设备流符号），
  换成 CI arm64 库；debug 包暂时停用自动续期（nativeRefreshToken 的 JNI SIGABRT），
  登录 native 缺符号时返回 `ERROR:ENGINE_UNAVAILABLE`（2.0.1）
  —— 上面 §二 2.0.1 ④（一次提交，故 +1）。
- **427**：应用监控入口与面板：设置诊断组首行 `应用监控`（值列超预算比例）→ `SubPage.Monitor`；
  面板 = 8 段通道条 + 60s 超预算柱与 10% 阈值 + 2×2 sparkline 方块（内存/主线程/线程/错误）+
  事件（WARN/ERROR 最近 5 条）+ 暂停采样 + 复制摘要；`FrameWatch` 60 点每秒桶与快照、
  `HangWatch` 快照、`LogManager.count`；`RESUMED` 1Hz、离开即停、不落盘（2.0.1）
  —— 上面 §二 2.0.1 ③（一次提交，故 +1）。
- **426**：发布链路读变体注册表（Phase 2）：`publish` 的附件清单与发布页渠道表改由
  `tools/build/variants.json` 生成（`variant-matrix.py --target publish --format files` /
  `--target channels`）；两个 workflow 的 `files:` 接 step output、发布前逐个 `test -s`、
  附件数按清单核对；`release-notes.sh` 渠道表读注册表（`--channels-registry`），正文其余逐字节不变；
  正式版 8 附件 / Beta 5 附件不变（2.0.1）
  —— 上面 §二 2.0.1 ②（一次提交，故 +1）。
- **425**：`v2.0.1` 发布记录：正式版已发布（tag `v2.0.1`，8 个附件，latest；release APK 17,536,968 B、perfBeta 17,536,988 B、debug 34,381,425 B），PLAN 与 VERSION-NOTES 回填；只改版本号与文档，无 Kotlin / Rust 源码变化（2.0.1）
  —— 上面 §二 2.0.1 ① 的发布结果（一次提交，故 +1）。
- **424**：`v2.0.1` 正式版发版准备：`versionName` 2.0.0 → 2.0.1、`versionCode` 423 → 424；只改版本与文档，无 Kotlin / Rust 源码变化；正式包由 `build-release.yml` 在 CI 上用 release 签名构建（2.0.1）
  —— 上面 §二 2.0.1 ①（正式版发布准备，一次提交，故 +1）。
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

---

> **相关文档**：[`BUILD-NOTES.md`](BUILD-NOTES.md) §二（版本号体系 / 标准版本号 / APK 命名）·
> 根 `README.md` 的「🔖 版本号规范」· 收敛前的原始注释：`git log -p version.properties`。
