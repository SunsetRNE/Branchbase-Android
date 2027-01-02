<!-- 本文件 2026-12-05 重梳：规则收敛到 §一（唯一正文）；历史按版本归档进 `docs/archive/`（索引见 §四）。
     归档只搬不改：条目标题（`### <版本号>`）、条目内编号（①②③）与 versionCode 流水逐字保留。 -->
# 版本变更记录（规则 + 当前版本）

`version.properties` 只有**两个值**（`versionName` / `versionCode`）。
**规则在 §一**，**当前版本的记录在 §二 / §三**，**更早的版本在 [`docs/archive/`](../archive/README.md)**（§四有索引）。

改版本号前读 §一；写条目时照 §二 最近一条的写法写；查旧版本去 §四。

---

## 一、规则（改版本号前只读这一节）

### 1. 三个号，谁手写

| 号 | 写在哪 | 谁维护 | 是什么 |
|---|---|---|---|
| `versionName`（工程版本号） | `version.properties` | 手动 | 对外的发布代际（例：`2.0.1`）。Release tag、发布页、用户看到的都是它 |
| `versionCode`（工程版本码） | `version.properties` | 手动 | 单调递增整数，Android 用它判新旧（例：`449`） |
| 标准版本号 | 构建期注入 `BuildConfig` | **自动** | `versionName-yyyyMMdd-HHmm-七位哈希`；APK 文件名与 Android `versionName` 都用它，**不要手写**（[`BUILD-NOTES.md`](BUILD-NOTES.md) §二） |

### 2. 一次提交要做完的五件事

1. **定版**：这次是普通提交还是发版准备 —— 决定 `versionName` 动不动（§3）。
2. **`versionCode` +1**（§4）。
3. **写记录**：§二 当前版本条目加一条（改了什么 + 为什么），§三 顶部加一行（§6）。
4. **改 `version.properties`** 的两个值。
5. **提交**：标题带 `（<versionName> / versionCode N）`，正文 `①②③` + `EN:` 行（§5）。

顺序建议**先文档、后值**：文档写错还能改；`version.properties` 推上去之后就是别人眼里的既成事实。

第 2–5 件自 792 起由 CI 门禁逐条查（`tools/build/check-commit-version.sh --since 2026-12-28`，见 §5）；旧的提交按旧规则走，不动它。

### 3. `versionName` 什么时候动

平时提交**不动**。要动时按下面三个问题判断 —— 是判断口径，不是死规则：

| 问自己 | 是 → |
|---|---|
| 用户能不能一眼看出这是新一代（整体风格 / 交互范式换掉了）？ | 抬主版本（`2.0.0 → 3.0.0`；先例：2.0.0 = 整体风格更新） |
| 是不是一批能单独对外讲的新能力（成体系，不是零散修复）？ | 抬次版本（`2.0.x → 2.1.0`；先例：1.2 Android 16 通知、1.3 四渠道 + CI 拆分、1.4 编译提速 + Pages + 正式版四渠道） |
| 只是把已发的一版修好 / 收尾 / 发正式版？ | 抬修订位（`2.0.0 → 2.0.1`；先例：v2.0.1 把 382–423 收束为正式版） |
| 都不是 | 不动，`versionCode` +1 就够 |

拿不准时的偏向（允许例外，例外写进条目）：

- **宁可不动**。抬早了比抬晚了贵：抬了就得发版，发版就要签收。
- 一个版本号里攒到「自己讲不清这一版是什么」，就该发一版（先例：2.0.1 攒到 25 单才切）。
- 抬版本的那一单可以是内容本身（1.3.0 = 渠道拆分 + CI 拆分），也可以是只改版本号与文档的发版准备单（2.0.1 的 ①）。
- **历史遗留不回头改**：1.0.x–1.4.x 的「次版本」实际是特性批次、「修订位」是发布序号（到过 1.4.100）。从 2.0.0 起按上表理解。

### 4. `versionCode` 规则

- **只涨不退**：不能回退、不能复用。
- **进 `main` 的每个提交 +1**，一次发布也算一次；纯文档 / 只改版本号的提交也算（424、425 都是）；修复提交也算（447 修 446 就是 +1）。
- **手动维护，不与 commit 数对齐**：差值来自早期提交与合并，别去「修正」它；当前值以 `version.properties` 与 §三 为准。
- **跳号要写原因**：宁可跳号并在 §三 写清，也不要两个会话撞同一个号。
- **并发**：同一工作区可能有别的会话在提交。开工前 `git log --oneline -5` 并看 §三 最新一行；撞号时取更大的那个，在提交正文里说明。
- 外部计划 / 工单里的编号（`VC 418`、`M2 418`）**不是** versionCode：真实值以 `version.properties` 与 §三 为准。

### 5. 提交信息契约

- 标题：`type(scope): 中文一句话 —— 补充（<versionName> / versionCode N）`
- 正文：中文，`①②③` 分点；能量出数字（ms / dp / 条 / 对比度）、点到端点（`GET /repos/{owner}/{repo}`）的写出来；新增或改动的源码级钉子（`XxxTest`）要点名 —— 它是这条结论的执法者。
- **必须有一行 `EN: <English summary>`**（2026-11-30 起）：发布页英文区逐条取自它，不做机器翻译。CI 的 `commit-msg` 门禁会拦（`tools/build/check-commit-en.sh`，见 [`BUILD-NOTES.md`](BUILD-NOTES.md) §八）；已推送的提交不改写历史，在 `tools/build/release-en-summaries.tsv` 按 SHA 补录；作者名以 `[bot]` 结尾的提交跳过。
- **不加共同作者署名**（2026-12-14，用户裁决）：提交信息里不写 `Co-Authored-By: Claude Code` —— GitHub 按这行把提交算给 `claude` 账号，仓库的贡献者列表里就多出一个第三方账号（552 踩过，已强推去掉）。执行者：本机 `.git/hooks/commit-msg`（不入库）与 CI 的 `commit-msg` 门禁（`tools/build/check-commit-signoff.sh --since 2026-12-14`，789 起），两边同一条正则。
- **版本号部分由门禁查**（2026-12-28，用户裁决「旧的提交按旧规则走，不动它。已有的规则按已有的规则走。新增的规则按现有的规则新增、新加着走」）：标题尾巴的 `<versionName>` 与 `N` 要等于该提交里 `version.properties` 的两个值；`N` 比上一条 +1（跳号要在 §三 那一行写「跳号」）；§二 有 `versionCode N` 的条目，§三 顶部有 `- **N**：`，且 §三 标题里的「当前」是 N；正文有 `①` 开头的一行。执行者：CI 的 `commit-msg` 门禁（`tools/build/check-commit-version.sh --since 2026-12-28`，792 起）。合并提交不查；「不夹带无关改动」没法机械判断，仍靠评审。

### 6. 记录写在哪

| 记什么 | 位置 |
|---|---|
| 这一版改了什么、**为什么**这么改 | §二：当前 `versionName` 的条目里加 `①/②…`，每条带日期与 versionCode |
| 每个 versionCode 一行 | §三：顶部加一行，末尾写「为什么只 +1」 |
| 两个值 | `version.properties`（只有 `versionName=` / `versionCode=` 两行是键值，其余都是注释） |
| 逐版历史 | `docs/archive/`（§四）：**每发一版，把上一版的条目与它的 versionCode 流水挪进归档** |

### 7. 发版时顺带做什么

- Beta：`build-beta.yml` 用标准版本号打 tag `v<标准版本号>-beta`；正式版：`build-release.yml` 打 tag `v<versionName>`。
- 发布页完整双语（英文区 + 中文区各自含变更引用 / 提交引用 / 类型 / 贡献者），附件清单读 `tools/build/variants.json`（[`BUILD-NOTES.md`](BUILD-NOTES.md) §八 / §十）。
- 时间基准固定 UTC+8（workflow 顶层 `TZ=Asia/Shanghai`）。
- 上一版条目归档（§四），并在 §四 索引里加一行。

### 8. 写法约定

- 标题一句「改了什么」；正文写**为什么** —— 原先哪里不成立、代价是什么，以及这条结论的边界。
- 一版里有多件事就分 ①②③，别混成一段。
- 能量出数字、点到端点的，别只写「优化了」。
- 新增的源码级钉子要写出来。

### 9. 写法样板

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

> 三个样板都出自旧版本，条目原文在 [`docs/archive/VERSION-NOTES-1.x.md`](../archive/VERSION-NOTES-1.x.md)。
> 样板 3 里的政策已被 2026-11-24 的反转覆盖（`/design/` 与 `/review/` 现在也入库），现行规则见
> [`docs/README.md`](../README.md)。

---

## 二、`versionName` 条目（当前：2.3.7）

### 2.3.6

① **任务页：筛选改文件夹式标签栏**（2026-12-30，versionCode 842，用户裁决「绘制可行」「接下来按测试版 2.3.6 来算」）：
   `versionName` 2.3.5 → **2.3.6**、`versionCode` 841 → 842。
   为什么：用户给了一段「文件夹式标签栏」教程录屏，让拿任务页练手。原来的四枚筛选胶囊各占一块、选中变蓝，与下面的列表没有关系；
   文件夹式标签栏让选中项与内容区连成一体，切换时文字不动、只有两块背景的宽度在变。
   改了什么：
   - `TaskScreen.kt`：`TaskFilterChips` 原地换成 `TaskFolderTabs`（四档筛选、计数、横向滚动都保留）。条色 `Primer.Gray150`，
     选中项 `Primer.BackgroundPrimary`、顶部圆角 10dp、两侧直、底部不封口；左右两块背景各只磨圆内侧那个下角；条高 38dp。
   - 文字钉在原地：字重恒定 Medium（选中变粗字宽会变、文字就跟着挪了），选中只换颜色。
   - 切换只动宽度：两块宽度取自选中项量出的实际边界；向右切右块 240ms 先到、左块 420ms 跟上，向左切互换。
     动画按小数 px 算，落位取整到整像素（相邻色块都停在半像素上时，两条抗锯齿直边会漏一条发丝缝）；缓动 `FastOutSlowInEasing`。
   - 动效状态 `FolderTabsState` 放在列表态 / 空态两个分支之上：两个分支各放一份标签栏，切分支时实例会被销毁重建，
     状态跟着实例走的话每次切换都直接落位（真机首板「绘制可行，但没有动效」）。
   - 计数变化或首次量出时直接落位，不做动画。

② **任务页：条数与清理动作收进顶栏汉堡浮窗，新增「清除未完成」**（2026-12-30，versionCode 843，用户裁决「清除未完成指只删运行中的记录」「其他的按你的理解处理」）：
   `versionCode` 842 → 843。
   为什么：顶栏右端原来只写着「N 条记录」，两个清理按钮另占一条固定在页面底部的操作条；用户要把条数与清理动作收进一处，
   并补上一项「只删运行中记录」的清理。
   改了什么：
   - `TaskScreen.kt`：顶栏 `actions` 里的条数文字换成汉堡入口卡 `TaskMenuEntry`（32dp / 9dp / Subtle 阴影 / 18dp 的 `Menu` 图标）；
     浮窗 `TaskMenuPanel` = 一行条数（纯信息、不可点）+ 三行清理（清理已完成 / 清除未完成 / 全部清除），行用共用的 `DrawerOptionRow`，
     图标牌沿用任务卡的状态语言（已完成 = 绿勾、运行中 = 主色播放、全部清除 = 红色垃圾桶）；列表页的底部操作条撤掉，列表铺到页面底
     （`BottomBtn` 详情页的「返回 / 删除记录」还在用，留着）。
     浮窗与 issue 页筛选、发布页数量卡、语言筛选同一套 `Popup`（贴入口下沿、右对齐、缩放原点取右上角）。
   - 二次确认从 `clearAllMode` 布尔二选一改成 `TaskClearMode` 三选一，三项都要勾「我确认清理这些记录」才能点「清理」；
     「清除未完成」的说明写明「只删记录，后台任务不会停止」。
   - `TaskDatabase.kt` / `TaskStore.kt`：新增 `clearUnfinished`（`DELETE FROM tasks WHERE account = :account AND status = 'RUNNING'`，保留已结束的记录）。
   - 文案：新增 `action_clear_unfinished` / `action_clear_unfinished_records` / `confirm_clear_unfinished_body`，10 个语言文件同步。
   - 钉子：新增 `TaskMenuWiringTest`（3 条，源码级）。

③ **消息页：移除标题旁的蓝色未读徽标**（2026-12-31，versionCode 844，用户裁决「只移除蓝色的徽标，其他的不动」）：
   `versionCode` 843 → 844。
   为什么：用户截图指出消息页顶栏「消息」标题右边那枚蓝色未读数字徽标要去掉；未读数在底栏铃铛角标与右上角「已读」图标角标上都有。
   改了什么：
   - `NotificationScreen.kt`：`NotifScaffold` 不再给 `PageHeaderScaffold` 传 `titleAccessory`（该参数有默认空值），标题旁那枚 18dp / 11sp 的蓝色徽标不再绘制；
     删掉随之不再使用的 `RoundCountBadge` import，顶栏注释改成现状。未读数的计算（`unreadRowCount`）与上报（`onUnreadCountChange`）不动 ——
     底栏铃铛角标、右上角「已读」与「筛选」图标的角标都不变。
   - 钉子：`NotificationHeaderWiringTest` 里原来钉「标题徽标必须存在」的一条改成钉「标题旁不许再挂徽标」（该类 11 条全过）。

### 2.3.7

① **内核：libgit2 1.7.2 → 1.9.8，还掉 2026 年的五个 CVE**（2026-12-31，versionCode 845，用户裁决「先还安全债」「以测试版 2.3.7 的身份推送」）：
   `versionName` 2.3.6 → **2.3.7**、`versionCode` 844 → 845。
   为什么：内核一直停在 libgit2 1.7.2（2024-01），而 2026 年 7–8 月公开的五个 CVE 影响 < 1.8.6
   （CVE-2026-53583…53587：重定向后凭据泄露 / 首条 refs 广播越界读 / delta apply 内存耗尽 / IP SAN 校验写反 /
   `.gitmodules` 路径穿越），另有 bundled PCRE 8.45 堆溢出（GHSA-wfx7）。1.9.8（2026-12-15）已全部修复；
   2.0.0（2026-12-19）同周发布但带 ABI 破坏，先不动。
   改了什么：
   - `core/Cargo.toml`：`git2` 0.18 → 0.21；直接依赖 `libgit2-sys` 删除（它只为手写 `git_libgit2_opts` 选项号 39–42 设超时，
     0.19 起 git2-rs 自带 `opts::set_server_*_timeout_in_milliseconds`）。`Cargo.lock` 只动 `git2` / `libgit2-sys` 两个包。
   - `core/src/git/mod.rs`：0.21 把一批字符串访问器从 `Option<&str>` 改成 `Result<&str, Error>` / `Result<Option<&str>, Error>`
     （`Reference::name` / `shorthand`、`Remote::url` / `pushurl`、`StatusEntry::path`、`Commit::summary`、`Tag::message`、
     `StringArray` 迭代），逐处按原语义对齐（取不到仍走原来的默认值 / 报错）；超时改用 `git2::opts` 封装。
   - 浅边界 size bug 上游已修：把引擎的 `restore_shallow_after_fetch` 绕行关掉，`git_shallow_repair` 六条集成测试仍全绿（实测）。
   - libgit2 1.9 的 local transport 对 `depth > 0` 从「静默忽略」改成直接报错，两条 `fetch_deepen` 单测因此挪进
     `core/tests/git_shallow_repair.rs`（「已全量再加深无害」并入「真浅 clone 上的全量加深」）；`merge` / `push_to_fork`
     五条单测的准备步骤改用完整克隆的测试辅助。生产路径只克隆 `https://github.com/…`，不走 local transport。
   - 证书「验不通就放行」的缺口**未变**（1.9.8 源码同样是 `SSL_VERIFY_NONE` + `Passthrough` 放行），仍等方案 B；
     1.9.8 已带 `GIT_OPT_ADD_SSL_X509_CERT`。
   - 钉子：`cargo test` 全绿（单测 192、集成 35）；`network_timeouts_round_trip` 改为钉「设进去的值」；
     `检出阶段_读取消标记` 原样通过（1.9.8 仍是「文件不写、返回成功」）。
   - 未做：真机验收（要装带新内核的包）；libgit2 2.0 另排。

② **终端命令行模拟地基：`:terminal` 模块 + Rust PTY + 首页入口（实验性，只有 Beta 类包带）**（2026-12-31，versionCode 846，用户裁决「独立页面」「注册在主页 Top 页栏，点击则全屏覆盖」「暂时只有 Beta 类包持有，正式包需要改编译链参数才能带有」「图标用常见的命令行组合图标」「后续相应能力会收进开发者模式」「剩余决策按推荐走」）：
   `versionCode` 845 → 846。
   为什么：用户要的是「系统终端命令行模拟」的整体可玩性，为后续各类行为与操作铺垫。真机探针（targetSdk 35）确认
   PTY 与 `/system/bin/sh` 在应用 uid 下可用，而 `am` / `pm` / `cmd` / `settings` / `dumpsys` 等系统命令全部失效 ——
   可玩性主要来自后面的「App 能力桥」与可选的特权模式，所以先把地基（会话生命周期 / 收尾纪律 / 扩展接缝）打厚。
   改了什么：
   - `core/src/pty/`（新增）：`/dev/ptmx` + fork + setsid + execve 的子进程。fork 与 exec 之间只做异步信号安全的系统调用，
     先重置全部信号处置与屏蔽字（ART 进程里撞上 seccomp 会卡在崩溃转储里，探针实测）、关掉 3 以上的 fd；
     `poll_readable` 同时等 PTY 主端与一根唤醒管道（另一个线程 `close` 唤不醒阻塞在 `read` 上的线程）。并进现有
     `libbranchbase_core.so`，不新增第二个 `.so`，发布链路不动。
   - `core/Cargo.toml`：加直接依赖 `libc`（`Cargo.lock` 只多一条依赖边，包总数 197 不变）。
   - `:terminal`（新增模块）：`PtyNative`（9 个 JNI 导出）、`TerminalSession`（读 / 写两条线程 + 三条收尾纪律：
     关页靠唤醒管道、主端 fd 只由读线程关、回收后不再按 pid 发信号）、`TerminalActivity`（全屏页，顶栏用统一的浮层小卡）；
     模拟器与视图用 `org.connectbot:termlib:0.1.0`（Apache-2.0，libvterm 内核）。不申请任何权限。
   - `app/build.gradle.kts`：`debug` / `dev` / `trial` / `perfBeta` 四个通道依赖 `:terminal` 且 `TERMINAL_ENABLED = true`；
     正式版默认不带，传 `-Pbranchbase.terminal=true` 才带（入口图标与模块同进同出）。
   - `HomeScreen.kt`：顶栏在头像左边加一枚命令行图标（24dp），只在 `TERMINAL_ENABLED` 时画；按类名启动
     `TerminalActivity`，壳在编译期不依赖 `:terminal`。
   - `gradle/libs.versions.toml`：Compose BOM 2026.01.01 → 2026.05.01（1.10.2 → 1.11.2）；
     新增 `termlib = 0.1.0` —— 它的 POM 里 import 的正是这个 BOM；0.2.1 起 import 的是 2026.09.00 的 BOM（Compose 1.12.1，
     要 AGP ≥ 9.1.0 + compileSdk 37），实测 AAR 元数据检查直接失败。升 Kotlin 2.5 要把 Room 从 KSP 换 KAPT（KSP 没有 2.4 / 2.5 版本），不在本批。
   - 文案：壳加 `label_terminal`；模块自带 5 条，另用**同名资源**覆盖 termlib 选区界面的 8 条英文文案（复制 / 全选 / 粘贴 /
     分享 / 三种选择模式 / 更多选项），10 个语言文件同步（i18n 门禁通过）。
   - 真机首板发现并修掉的两处：
     ① **首屏空白、光标在左上角**。根因不在模拟器：mksh 在列数变化（改窗口尺寸 → SIGWINCH）时把提示符那一行擦掉
     （`\r` + 空格 + 同样多的退格）却不重画，要等下一次按键才重画；只变行数时什么都不做（键盘弹出只让行数 52 → 23，提示符一直在）。
     新增 `PromptEraseRestorer`（纯 Kotlin）：读线程认出这段纯擦除序列后，把擦除前那一行再喂给模拟器一次（不回写 PTY）；
     只在改过列数后的 500 ms 窗口里认、擦除后 40 ms 内无新输出才补、整行放得进当前列数才补。
     用户录屏又抓到一处回归：竖屏 → 横屏 → 再转回竖屏后提示符消失。根因是转横屏时 mksh 发的是「先重画行尾再擦」，
     行跟踪把那一整段当成了「擦除前那一行」，转回竖屏时纯擦除被判成「放不进当前列数」；现在这种序列只把行跟踪记成重画的那截。
     已修并加回归用例（`PromptEraseRestorerTest` 18 条）。
     ② **长按选区渲染异常**。选区手柄压在顶栏小卡上（终端上方留 24dp 解决）、浮钮是英文（同名资源覆盖解决）；
     白色手柄与白色浮钮是 termlib 0.1.0 写死的样式，改配色要 fork 或等工具链升级 —— 待裁决。
   - 文档：`docs/specs/terminal-design.md`（新增）；`modules-design.md` §0.3 加两条边；`docs/README.md` §五、
     `THIRD-PARTY-NOTICES.md` §2.3（termlib + BOM 版本）、`agent-constraints.md` §四（棘轮扫 14 个模块）同步。
   - 钉子：`cargo test --offline --lib pty` 5 条全过；新增 `PtyNativeSignatureTest`（4 条）、`PromptEraseRestorerTest`（18 条）；
     `SilentCatchRatchetTest` 的扫描范围加 `terminal`；`ModuleDependencyPinTest` 随 §0.3 表。
   - 验收：真机冒烟（versionCode 846，本机内核的 Beta 包）—— 首屏提示符可见、`echo hello` 回显与输出正常、`exit` 后顶栏显示
     退出码且返回后 shell 被回收、长按选中文字、旋转前后内容完整。批次 2 起（前台服务 / 多会话 / 能力桥 / 随包工具 / 特权模式）未开工。
③ **终端额外按键行：软键盘没有的键、点终端呼出软键盘、横屏可拖动的按键面板（实验性）**（2026-12-31，versionCode 847）：
   `versionCode` 846 → 847。
   为什么：软键盘只有字符 —— 停不掉命令（Ctrl-C）、用不了补全（Tab）、调不出历史（↑）、退不出程序（Ctrl-D），是终端「可玩性」最大的短板。
   改了什么：
   - `:terminal` 新增 `ExtraKeys.kt`（纯数据：16 枚键与排布）、`StickyModifiers.kt`（纯 Kotlin：点一下只对下一次按键生效、长按锁定；
     修饰位按 libvterm，Ctrl = 4、Alt = 2）、`TerminalKeyRow.kt`（按键行、可拖动面板、发键）；`TerminalActivity.kt` 接入按键行与点按呼出键盘。
   - 发键主路径：在视图树里按类名找到 termlib 的隐形输入视图（`ImeInputView`），投一个合成的 `KeyEvent`，走 termlib 自己的键盘处理 ——
     选区激活时方向键移选区、发完键视口滚回底部、粘滞修饰位由它带上并发完清掉。功能键是 `ACTION_DOWN` + keyCode；
     字符键（`-` `/` `|` `~`）是 `ACTION_MULTIPLE` + characters（`|` 与 `~` 的 KEYCODE 是隐藏常量、不在公开 SDK 里）。
     不靠焦点找那个视图：横屏（悬浮键盘）时它没有 Android 焦点，按焦点找会退到兜底（真机首板）。兜底是直接 `dispatchKey` / `dispatchCharacter`。
   - 手势：功能键 / 字符键按下就发，按住 400 ms 后每 50 ms 重复；修饰键点按、长按 400 ms；手势被系统或父级取消不算点按；整行从系统手势区排除。
   - 点终端呼出软键盘：termlib 点按终端只把焦点还回输入视图、不叫键盘，键盘被收起后点终端叫不回来（用户真机反馈）；
     页面接 `onTerminalTap` 显式 `showSoftInput`。
   - 横屏：这台机的软键盘默认悬浮在右侧、能随手拖和缩，公开 API 拿不到它的边界，固定位置总会被盖住
     （真机首板：铺满时右半边被盖、方向键点不到）。所以键盘悬浮时按键行是可拖动的面板（两行八键 + 六点把手，占宽 57%，默认左下角，
     位置按比例落盘）；键盘停靠时一行十六键贴底。
   - 终端区加 `clipToBounds`：横屏把键盘停靠后终端区被压成 0 高，模拟器仍往下画，文字漏到按键行和键盘底下。
   - 文案：把手的无障碍说明 1 条 × 10 种语言。
   - 钉子：`ExtraKeysTest`（7 条）、`StickyModifiersTest`（8 条）；全量单测 2066 条 0 失败；i18n 门禁通过。
   - 验收（真机，versionCode 847 的 Beta 包 0648）：Ctrl 点一下 + 软键盘 `c` 打断 `sleep 100`；软键盘敲 `ech` + Tab 补全成 `echo`；↑ ↑ ↓ 调历史；
     14 枚键的原始字节与预期逐字节一致（32 字节：Esc=`033`、Tab=`\t`、Home=`ESC[H`、↑=`ESC[A`、End=`ESC[F`、PgUp=`ESC[5~`、`-` `/` `|` `~`、
     ←=`ESC[D`、↓=`ESC[B`、→=`ESC[C`、PgDn=`ESC[6~`）；Alt 点一下 + `h` → `ESC h`；按住 ← 一秒发 11 次；长按 Ctrl 锁定后 `c` → `^C`、`d` → `^D`，
     shell 退出后按键行变灰；收起键盘后点终端能呼回键盘；横屏悬浮面板默认在左下角、拖动后按键照常；键盘停靠后是一行十六键。
④ **终端渲染修复：输出改由读线程在主线程空闲时喂给模拟器（实验性）**（2026-12-31，versionCode 848）：
   `versionCode` 847 → 848。
   为什么：847 真机复验撞到 —— `yes` 这类持续高速输出时收起键盘或转屏，屏幕整片空白、或每行只剩前几个字符，重开页面才恢复。
   读 termlib 0.1.0 源码定位到模拟器不是线程安全的：读线程往原生终端写输出，主线程在尺寸变化时 `resize`、生成快照时读单元格，
   两边没有锁（原生层只有保护单次调用的互斥量）。0.2.1 没有针对它的修复，且当前工具链升不了版。
   改了什么：
   - 先试过把输出整个搬到主线程（有界队列，一趟喂 16 块）：画面修好了，但真机量到主线程每秒约 1000 ms 花在喂输出上，按键与界面慢半拍，弃用。
   - `:terminal` 新增 `OutputGate`（轮次闸门，纯 Kotlin，13 条单测）：写线程只在主线程两条消息之间的空档里喂，一次一小块；
     主线程开始处理任何一条消息前等写线程喂完手上这一块（上限 250 ms，超时记日志并继续）；会话结束后写线程立刻返回。
   - `MainDispatchMonitor`：给主 Looper 装 `Printer`（`Looper.setMessageLogging`）观测消息起止并转达给闸门；装完连发三条消息自检，
     不通过就退回「主线程喂」的兜底（动作投到主线程，一次消息一小块）。
   - `FeedChunkSizer`（7 条单测）：按上一块的耗时自适应小块大小（8 字节 ~ 4096 字节，慢了减半、快了加倍），让主线程的等待落在 1 ms 左右。
   - `TerminalSession`：去掉队列，读循环与提示符补画直接经闸门喂；退出码在读线程收尾时直接发布（输出已同步喂完）。
   - 钉子：`OutputGateTest` 13 条、`FeedChunkSizerTest` 7 条；全量单测 2086 条 0 失败 1 跳过；i18n 门禁通过。
   - 验收（真机，versionCode 848 的 Beta 包）：`yes hello` 灌屏时收起键盘、呼回键盘、转横屏、转回竖屏，画面都是整屏完整；
     主线程消息观测自检通过（走的是空档喂）；灌屏时整帧 9–21 ms（30–60 fps），没有秒级卡死；键盘弹起时 Ctrl-C 立刻生效。
   - 未做 / 已知：兜底路径（自检不通过时）没有真机可验，只有单测；灌屏时仍掉帧（termlib 每帧重读整屏单元格）；
     另外发现敲跨行的长命令行时回显会错位（中间一整行不显示、行尾多一个 `<`），847 上同样如此，不是本次引入，849 已修（见 ⑤）。
⑤ **终端提示符过宽时的补画错位修复（实验性）**（2026-12-31，versionCode 849）：
   `versionCode` 848 → 849。
   为什么：848 复验时发现敲跨行的长命令行回显会错位（中间一整行不显示、行尾多一个 `<`），847 上同样如此，不是 848 引入的。
   根因（读 mksh `edit.c` 的 `x_init_prompt` / `x_redraw` 核实，本机伪终端实验复现）：提示符比「列数 − 10」宽时（竖屏 55 列、提示符 47 列）
   mksh 会把提示符挤掉、输入行从第 0 列开始；846 的补画把提示符原样印回光标处，模拟器的光标就比 shell 想的超前了一整个提示符，
   敲到第 54 个字符 mksh 开始单行横向滚动，重画落在下一行。
   改了什么：
   - 纯擦除后补画的那一行比 `列数 − 10` 宽时，补画字节末尾带一个换行：提示符独占一行，光标落在下一行行首。
   - 补画带换行前先看上一行（上一个换行结束的那一行，按字节相同）：已经是同一条提示符就不补，光标留在 shell 以为的那一行行首。
     横屏时 mksh 会在输入行自己重画提示符，转回竖屏再擦掉，上一行那条还在；不看这一眼就会叠成两条（真机验证时看到）。
   - 钉子：`PromptEraseRestorerTest` 18 → 25 条；全量单测 2093 条 0 失败 1 跳过；i18n 门禁通过。
   - 验收（真机，versionCode 849 的 Beta 包）：首屏提示符独占一行、光标在下一行；敲 88 字节的长命令（不回车）时命令在提示符下一行
     横向滚动、行尾是 `<`，不再错位；`echo hi` 的回显、输出、新提示符各占一行；竖屏 → 横屏 → 竖屏连转两圈，竖屏里始终只有一条提示符
     （日志里整轮只有启动那一次补画）。
   - 遗留：横屏里能看到两行提示符 —— 竖屏下 mksh 自己印的那条留在上一行，转横屏后它在输入行再画一条（真实终端同样如此）。
     用户 2026-12-31 录屏报了这个，850 已修（见 ⑥）。
⑥ **终端横屏两行提示符修复（实验性）**（2026-12-31，versionCode 850）：
   `versionCode` 849 → 850。
   为什么：用户录屏（2026-12-31）报「当前目录行有两行，且只在横屏模式下出现」。竖屏下提示符过宽（47 列 > 55 − 10），
   mksh 把它印在单独一行、输入在下一行；转横屏后提示符放得下，mksh 在输入行再画一条，上一行那条就成了多余的
   （真实终端里同样如此，⑤ 的「遗留」记的就是它）。
   改了什么：
   - `PromptEraseRestorer` 认出「先重画再擦」、且重画的那截以上一行开头时，把上一行整行删掉
     （光标上移一行 → 擦空该行 → 删除该行，下面的行整体上移一行；光标落在重画的那一行上、列不变）。
     成立条件缺一不可：重画之前这一行里的内容、重画的那截都放得进一行；重画的那截以上一行开头。
   - 先擦空再删：被删的那一行正好是屏幕第 0 行时 libvterm 会把它推进回滚缓冲（`moverect_internal`：整行宽、
     从左上角移出主屏的行），行数变多（转回竖屏）时又取回屏幕顶部 —— 第一版只删不擦，真机验证时那条提示符就这样回来了。
   - 没能删掉上一行时（序列断在退格中间没数完、确认窗口里又来了输出）退回 ⑤ 的保守做法：上一行已经是同一条提示符就不补。
   - 钉子：`PromptEraseRestorerTest` 25 → 28 条；全量单测 2096 条 0 失败 1 跳过；i18n 门禁通过。
   - 验收（真机，versionCode 850 的 Beta 包）：竖屏 → 横屏 → 竖屏连转两圈，横竖屏都只有一条提示符；
     `echo hi` 之后转屏一圈仍是一条；竖屏敲 `ls`（不回车）转横屏是 `…home $ ls` 一行，转回竖屏输入行上只有 `ls`；
     88 字节的长命令在输入行横向滚动、行尾 `<`，不再错位。
   - 未做 / 已知：第一圈转屏后屏幕顶部会多一条空行（被删的那行擦空后进了回滚缓冲、行数变多时取回），之后不再增加。
⑦ **终端前台服务 + 多会话 + 任务页集成 + 空闲自动结束（实验性）**（2026-12-31，versionCode 851，用户裁决「前台服务加空闲自动结束」「会话即任务 + 多会话」）：
   `versionCode` 850 → 851。
   为什么：846–850 的会话随页面生灭 —— 页面一关 shell 就被回收，切到后台跑了一半的命令直接断掉。会话要能离开页面继续跑，
   在任务页里可见、可结束；多条会话要能新建与切换。
   改了什么：
   - 会话改归进程级的 `TerminalSessionManager` 所有，页面只是挂上去看：`TerminalSession` 加编号、标题、结束状态
     （`TerminalEnd`：原因 + 退出码）与最近一次输入 / 输出时刻；读线程收尾时统一发布结束状态并回调。
     会话表里每行是「会话 + 此刻的结束状态」，结束那一刻表会发射（只换一份内容相同的会话列表 `StateFlow` 不会发射）。
   - `TerminalService`（前台服务，`specialUse`）：每条活着的会话一条常驻通知（点开回到终端、带「结束会话」）；
     前台通知绑在第一条活着的会话上，它结束时换绑到下一条；没有活着的会话就撤通知并停掉自己。
     清单声明 `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` / `POST_NOTIFICATIONS`
     （API 33+ 是运行时权限：第一次打开终端时问一次；拒绝后浮窗里留「开启通知」，授权后立刻补发通知）。
   - 空闲自动结束：`TerminalIdlePolicy`（纯 Kotlin）—— 30 分钟没有输入也没有输出，**并且** shell 前面没有命令在跑
     （读 `/proc/<pid>/stat` 的前台进程组）才结束；结束原因进通知与任务记录。后台命令（`cmd &`）不在保护范围内，读不到 `/proc` 时不结束。
     「前面有命令在跑就不算空闲」是用户裁决：实现时按「可能影响数据完整性 → 优先保护数据」先这样做（只看输入输出会把 `sleep 3600`、
     不带进度的大文件传输、安静编译当成忘了关的会话杀掉），随后报用户确认，用户 2026-12-31 选定保留。
   - 多会话：终端页顶栏加会话入口（命令行图标 + 浮窗），列出全部会话（点一行切过去；活着的带「结束」并二次确认，
     已结束的带「移除」）、新建会话；同时活着的上限 8 条，已结束的只留最近 3 条。
     换会话时整棵终端子树重建（termlib 的隐形输入视图只在首次组合时创建，不跟着模拟器换）。
   - 任务页：新增 `TaskKind.TERMINAL`，每条会话一条记录（运行中 / 已结束 + 结束状态一句话）；运行中的记录点开直接回到那条会话，
     卡片上多一个「结束」（二次确认）；「删除」与「清除未完成」仍只删记录、不杀 shell。
     接线在 `app/src/terminal/java`（只加进带 `:terminal` 的通道），`BranchbaseApp` 按类名装配；
     进程重启后上次留下的「运行中」终端记录收成失败。
   - 钉子：`TerminalIdlePolicyTest`（8 条）、`TerminalContractTest`（4 条：壳与 `:terminal` 的类名 / Intent 额外键 / 接线类名逐字对齐）；
     全量单测 2109 条 0 失败 1 跳过；i18n 门禁通过。
   - 真机首板（851 的包跑第一段）：权限说明 → 系统弹窗 → 授权正常；关页后 `TerminalService` 在前台
     （`isForeground=true`、前台通知 id 7001、类型 `specialUse`、通知带一个动作）。**发现并修掉两处**：
     ① 页面打开后终端区一直黑着 —— 「当前会话不在表里就回写 `currentId`」的副作用读到的是组合当时的空表，
     把刚建好的会话编号又清成「没有」；改成纯推导（不在表里就退到最近一条还活着的，没有活着的退到最近一条已结束的）。
     ② 任务页里没有终端记录 —— 接线源集只挂到了源集的 `java` 一侧，AGP 9 的内置 Kotlin 编译器不认，接线类没进包，
     按类名装配静默跳过；`java` 与 `kotlin` 两侧都挂，并加 `TerminalGlueCompiledTest`（1 条）钉住「类必须在变体里、`install` 必须是静态方法」。
   - 复验（两处修复后，同一个包）：
     - 后台存活与通知：撤掉通知权限后「说明弹窗 → 系统弹窗 → 授权」走通；敲 `sleep 15; echo awake` 后按返回两次关掉页面，
       `dumpsys activity services` 显示 `TerminalService` `isForeground=true`、前台通知 id 7001、类型 `0x40000000`，
       通知频道 `terminal_sessions`、带一个动作；18 秒后重开终端页，同一条会话里 `awake` 已输出（命令在页面关闭期间跑完）；
       任务库里有 `终端会话 1 / TERMINAL / RUNNING / 已开始`。
     - 多会话：浮窗里一条会话 → 新建后两条（当前那条标蓝、入口图标右上角出现蓝点）→ 切回会话 1 看到 `echo one` →
       结束会话 2 弹二次确认 → 结束后显示「已手动结束 / 移除」→ 移除后只剩一条；前台通知只剩会话 1 的 7001；
       任务库里会话 1 `RUNNING`、会话 2 `CANCELED / 已手动结束`，上一段被强杀进程留下的会话记录在下次启动时收成 `FAILED / 已结束`。
     - 空闲自动结束（把空闲时长调到 60 秒）：`sleep 600` 在前台跑着时 75 秒后会话没结束；`^C` 打断后约一分钟自动结束 ——
       顶栏副标题「空闲 1 分钟自动结束」、按键行变灰、`TerminalService` 已停、通知里有一条 `id=7101` 的说明、
       任务记录 `CANCELED / 空闲 1 分钟自动结束`。
   - 复验（续）：
     - 任务页界面：任务页「全部」里终端记录带 `TERMINAL` 标签，运行中的卡片有「结束 / 删除」，已结束的只有「删除」并显示结束原因
       （空闲 1 分钟自动结束 / 已手动结束 / 已结束）；首页「进行中」区也列出运行中的会话；在任务页点运行中的记录、
       或按会话编号发 Intent 打开终端页，都回到那条会话。
   - 未做 / 已知：通知上的「结束会话」动作与点通知本身**还没验** —— 自动化打不开通知栏
     （`cmd statusbar expand-notifications` 在这台机上没反应，随后屏幕锁了）。它们背后的两条路径已分别验过：
     结束走会话的 `finish()`（浮窗里的「结束」），按编号打开走 `TerminalActivity` 的 Intent 额外键。
     后台运行依赖系统「耗电管理」设为「完全允许」（见 ⑨）。
     字体档位与主题跟随 App 设置、App 能力桥首批命令未开工（见 `terminal-design.md` 批次表）。

⑧ **首页「进行中」跟着任务库走（修「看着像假数据」）**（2026-12-31，versionCode 852，用户报「相应列表数据疑似虚假（Bug＋1）应用重启后，相应列表消失，手动操作无法复现」）：
   `versionCode` 851 → 852。
   为什么：首页「进行中」以前只在「首页重新可见」（切 Tab 回来）时读一次任务库 —— 从终端页返回、应用从后台回到前台都不重读，
   任务在后台结束后首页会一直显示旧的「运行中」。2026-12-31 真机：两条终端会话 20:06 就已空闲自动结束（任务库里写着「空闲 30 分钟自动结束」），
   20:58 的首页截图里仍是「运行中 / 已开始」；重启后手动新开的会话也没进首页（首页停在启动那一刻的空表）。
   「重启后列表消失」本身是设计如此：shell 随应用进程生灭，重启后没有活着的会话；任务页里那两条记录仍在（已结束）。
   改了什么：
   - `TaskDao` 新增 `observeRunning(account): Flow<List<TaskEntity>>`（按账号只查运行中）；`TaskStore.observeRunning(context)` 透出，
     读库出错时发一份空列表并留痕（与 `list` 的兜底口径一致）。
   - 首页改成在 Activity `STARTED` 期间收集这条流（退到后台不读库；回前台重新收集时 Room 先发一份当前值；账号变了就重启收集），
     不再在「重新可见」时读一次。
   - 钉子：`TaskRunningObserverWiringTest`（3 条）；`HomeRowsShellWiringTest` 里「壳里读任务」那条字面量跟着改成
     `TaskStore.observeRunning(`（约束没变：取数仍然只在壳里，模块里仍不许出现 `TaskStore`）。
     ⑦ 里「全量单测 2108 条」是补 `TerminalGlueCompiledTest` 之前记的数，实际 2109 条；852 起 2112 条 0 失败 1 跳过（271 个测试类）。
   - 真机复验（852 的包，用户手动安装后授权核验）：四段都过，每段都与任务库核对一致 ——
     ① 终端页新建一条会话后返回首页，卡片多出这一条；② 结束最新那条后返回，卡片少一条；
     ③ 停在首页等会话空闲自动结束（时长调到 60 秒），卡片自己消失；④ 应用退到后台 85 秒再回前台，
     那条会话在回到前台时按空闲结束，首页不再显示它。
     验证脚本 `/data/user/0/cc.codroid/files/home/workspace/terminal-home-852-verify.sh`（不入库）。

⑨ **终端后台运行依赖系统「耗电管理」设为「完全允许」（已知边界）**（2027-01-01，versionCode 853，用户裁决「把耗电管理写进已知边界」）：
   `versionCode` 852 → 853。只改文档。
   为什么：核验 852 时发现，应用退到后台约 5 秒后整个进程连同 shell 被厂商冻结（所在 cgroup 的 `cgroup.events` 显示 `frozen 1`，
   而 `cgroup.freeze` 是 0），前台服务挡不住；冻结期间后台命令停住、空闲自动结束要等应用回到前台才触发
   （用户 19:32、19:34 建的两条会话在 20:06:25 同一秒结束，正是他重新打开应用的时刻）。用户定位是系统「耗电管理」里这个应用
   处在「智能优化后台」，改成「完全允许」后永久冻结消失。
   改了什么：
   - `docs/specs/terminal-design.md` §7 已知边界加一条：后台能不能跑取决于耗电管理；应用不检测也不引导，要用户自己设；
     cccodroid 在前台时仍见过两次短暂冻结（约 47 秒、约 16 秒）后自行恢复，原因未查。
   - 没改代码：851 与 852 的提交内容不变，853 只动两份文档与版本号。

⑩ **终端能力桥首批：七条只读 / 本机命令（实验性）**（2027-01-01，versionCode 854，用户裁决首批范围「只读 + 本机动作：`repo` / `issue` / `pr` 的 list 与 view、`task list`、`clip` 读写、`notify`、`open`；全部支持 `--json`；不改远端数据」，并批准开工）：
   `versionCode` 853 → 854。
   为什么：终端里的 shell 跑在应用 uid 下，经典的安卓 shell 命令基本失效（`terminal-design.md` §3），「可玩性」主要来自 App 自己的能力。
   让每个能力同时有界面和命令两种入口，脚本与以后的 Agent 都能驱动。
   改了什么：
   - 传输：文件系统上的 unix socket（`<files>/bridge.sock`），客户端经系统自带的 `nc -U` 连它；协议是「一行头 `BB1 <命令> <参数个数>` + 每个参数以 NUL 结尾」，
     响应是「一行退出码 + 正文」。不新增第二个可执行文件（发布链路不动）；socket 在应用私有目录里，服务端再用 `SO_PEERCRED` 核对对端 uid。
   - 客户端是 mksh 函数而不是 `PATH` 里的脚本：数据目录对应用自己不可执行（W^X），所以命令经 `FPATH` 自动装载
     （`$HOME/.branchbase/bin/<名字>` 里是一条完整的函数定义），转发给永远经 `sh` 读着跑的分发器 `$HOME/.branchbase/bridge`。
     会话环境因此多两条：`FPATH`、`BRANCHBASE_BRIDGE`。
   - 命令层（纯 Kotlin）：`repo list|view` / `issue list|view` / `pr list|view` / `task list` / `clip get|set` / `notify` / `open` / `bridge help`；
     默认文本，`--json` 给脚本（列表每行一个对象）；错误统一是 `{"error":{"code":…,"message":…}}` 走标准错误、
     退出码 2 用法 / 3 找不到 / 4 要登录 / 5 本机动作当前做不了 / 6 桥不可用 / 1 其它。
   - 壳侧接线 `TerminalBridgeGlue`（`app/src/terminal/java`，由 `TerminalTaskGlue.install` 顺手装上）：界面背后的同一套实现 ——
     `RustBridge` + 同一批解析器、`TaskStore.list`、外跳守卫；令牌只在内存里传给引擎。
   - 本机动作：`clip get` 与 `open` 要求应用拿到焦点（后台会被系统静默拦下），做不到时如实报错；
     `notify` 走独立频道（新增一条频道名，十种语言）。
   - 钉子 70 条（协议 12 / JSON 7 / 命令 35 / 脚本 6 / 接线 10）；全量单测 2182 条 0 失败 1 跳过（276 个测试类）；i18n 门禁通过。
   - 单测抓到一个真 bug：`issue view` / `pr view` 的「多余参数」检查按 `list` 的参数个数算，把编号本身当成了多余参数
     （`issue view o/a 12` 直接报用法错）；改成按每条子命令实际吃掉的参数个数判。
   - 真机（854 的 Beta 包 `2.3.7-20270101-0138`，本机内核）：真会话里 `bridge help` / `clip get` / `task list` 正常；
     逐条命令的文本与 `--json` 输出、用法错（2）、找不到（3）、不在前台（5）都对；`notify` 的通知进了通知栏，`open` 打开了浏览器。
     三处真机才暴露的问题已修：脚本放进 `PATH` 直接执行被拒（改 `FPATH` + `sh`）、`clip get` 在终端页里误报「不在前台」
     （前台状态改在应用启动时挂）、应用被冻结在后台时客户端干等（`nc -W` 300 秒降到 60 秒）。
   - 已知边界：`repo list` 没有推送时间与 `fork` 标记（引擎的仓库模型不带）；命令只在 mksh 里有；命令行文案不本地化。详见 `terminal-design.md` §7。

⑪ **终端第 0 行选区的起点手柄拖不动：转发顶部留白的触摸（实验性）**（2027-01-01，versionCode 855，用户裁决「转发留白触摸」并批准出包复验）：
   `versionCode` 854 → 855。
   为什么：选区起点在第 0 行时，起点手柄的圆盘（24dp）整个画在页面给终端留的 24dp 顶部留白里，而 termlib 的触摸节点从网格顶边才开始，
   落在留白里的触摸它收不到 —— 按圆盘没反应，按圆盘正下方的文字才能拖（2027-01-01 用户录屏 + 真机复现）。命中几何是 termlib 写死的，
   0.2.1 与 0.1.0 逐字相同，不 fork。
   改了什么：
   - `TerminalActivity.dispatchTouchEvent` + 纯几何的 `TerminalStripForward`：手势落点在留白里时，把这根手指的纵坐标夹到网格顶边
     （`max(y, 网格顶边)`），其余触摸原样交给系统；留白位置由终端 `modifier` 上的 `onGloballyPositioned` 在布局时写入，终端离开页面时清空。
   - 钉子：`TerminalStripForwardTest` 4 条（落点判定 / 网格顶边以上一律夹到顶边 / 顶边以下不动 / 空留白无效）。
   - 真机复验（带本机内核的 Beta 包）：从圆盘中心、顶边、底边往左拖，起点手柄都从第 15 列拖到第 3 列；往下拖到第 4 行成跨行选区；
     没有选区时在留白里长按能在第 0 行起选；点内容区清掉选区；点返回键正常关页；logcat 无崩溃、无 ANR。
   - 已知边界：终点在最后一行的选区，终点手柄画在网格下方（按键行上面），那里的触摸归按键行，未处理；用户录屏里另有一次内容区滑动
     没有清掉选区，新会话里复现不出来，原因未查明。详见 `terminal-design.md` §5.9、§7。

⑫ **编译工具链升到路线 B：Kotlin 2.5.0 / Compose 1.13.1 / termlib 0.6.0**（2027-01-02，versionCode 856，用户裁决「先走 A，然后尝试走 B。允许更新 SDK 和新的一批依赖」）：
   `versionCode` 855 → 856。
   为什么：2027-01-01 用户要「检查编译工具链与相应的编译升级、查询官方升级说明与相关冲突」，查完兼容矩阵后裁决先走 A（安全组合）、再试 B（最新组合）。
   改了什么：
   - `gradle/libs.versions.toml`：AGP 9.0.0 → 9.5.3、Kotlin 2.3.10 → 2.5.0、KSP 2.3.10 → 2.3.16、Compose BOM 2026.05.01 → 2026.12.00（Compose 1.11.2 → 1.13.1）、
     core-ktx 1.17.0 → 1.19.1、termlib 0.1.0 → 0.6.0、kyant backdrop 1.0.6 → 2.0.2；`gradle/wrapper/gradle-wrapper.properties`：Gradle 9.1.0 → 9.6.0。
   - KSP 2.3.16 × Kotlin 2.5.0 实测可用（官方文档的支持范围只写到 2.4.x），Room 仍走 KSP。
   - 14 个模块的 `build.gradle.kts`：`compileSdk` 36（13 个）/ 35（1 个）→ 37 + `compileSdkMinor = 2`（backdrop 2.0.2 的 AAR 元数据要求 37.2）。
     本机装了 `platforms;android-37.2`（166 MB，现有许可直接覆盖）。
   - 源码只改一处：`AccountStore.updateStatus` 补 `: Unit`（Kotlin 2.5 起表达式体里不许 `return`，2.4 只是警告）。
   - 门禁：编译通过、10 个模块单测串行 3503 条 0 失败 1 跳过、出包通过。路线 A（Kotlin 2.4.21 + Compose BOM 2026.11.01 + termlib 0.3.16）同样三道全过、零源码改动。
   - 未做：release / R8 变体没构建过；终端在 termlib 0.6.0 下的复验、玻璃观感、预测性返回等真机验收项另记。

⑬ **玻璃导航栏两端外侧的月牙灰影：关掉容器层吃到的库默认投影**（2027-01-02，versionCode 857，用户报「B 版本的悬浮导航栏，有莫名其妙的渲染阴影」，真机确认「那两瓣月牙确实没了」）：
   `versionCode` 856 → 857。
   为什么：玻璃栏容器层的 `drawBackdrop` 没传 `shadow`，吃到库的默认投影（24dp 模糊、黑 10%、下偏 4dp）；外壳的 `clipRect` 上下切在栏沿、左右不切，
   于是只剩胶囊两端外侧两片被切齐的月牙。首页 / 仓库页 / 个人页共用同一份 `GlassBar`，三处都有（2027-01-01 用户截图）。
   不是工具链升级引入的：backdrop 1.0.6 与 2.0.2 的默认值和绘制代码等价，Compose 1.11.2 与 1.13.1 的图层 `draw` / `record` 在这里行为一致。
   改了什么：
   - `GlassBar.kt`：容器层与录制层的 `drawBackdrop` 都显式传 `shadow = null`（录制层那份会被染成强调色后在栏两端被滑块采到）。
     栏的「厚度」按设计只由按下进度驱动（滑块那一层），静止态不该有投影。
   - 量测（2027-01-01 用户截图）：贴边暗度约 10、线性淡出、约 27dp 处归零，上下方向为 0；密度 4.0 px/dp。
   - 验证：三道门禁重跑通过（编译 1m10s、单测 5m14s、出包 3m03s）；真机用户确认「那两瓣月牙确实没了」。

⑭ **底栏投影在栏沿被切平：外壳裁剪只裁右边、上下留 64dp**（2027-01-02，versionCode 858，用户裁决「批准修复」，真机「没找出有什么问题」）：
   `versionCode` 857 → 858。
   为什么：实心悬浮栏的容器与滑块都用 `cardShadow(…, clip = false)`，本意就是让投影画到胶囊外；但外壳包着栏的
   `drawWithContent { clipRect(right = edge) }` 只传右边，上下用默认值 —— 这个节点写在 `padding` 之后，尺寸是盒子内容区的「整宽 × 栏高」，
   所以上下正好切在栏的上下沿，投影一过下沿就被切平（2027-01-01 用户截图，首页实心栏）。玻璃栏按下时滑块的投影同样被切。
   这个 `clipRect` 是 708（`0e09703b`）为侧滑预览加的，与工具链升级无关。
   改了什么：
   - `NavigationShell.kt`：新增 `BarShadowRoom = 64.dp`；`clipRect` 改成 `top = -room` / `bottom = size.height + room`，右边仍按 `edge` 裁。
     64dp 的依据：实心栏 `Float` 档远层要 51dp（下偏 16dp + 模糊 32dp + 扩散 3dp）。栏离屏幕底只有 8dp，实心栏的投影放开后也只露出 8dp。
   - 钉子：`BackCacheSwitcherTest`「栏只画露出来的那一条」原样要求旧的单行 `clipRect(right = edge…)`，改成两条断言
     （右边仍按 `edge` 裁 + 上下留 `room`）；第一轮门禁就挂在这条钉子上。
   - 验证：重跑三道门禁通过（编译 2m13s、单测 2m53s、出包 2m10s）；真机用户「没找出有什么问题」。

⑮ **终端输出闸门移除：termlib 0.6.0 下读线程直接喂模拟器**（2027-01-02，versionCode 859，用户裁决「按你的推荐走」：先做 termlib 0.6.0 下的真机重验，再决定闸门与触摸转发的去留）：
   `versionCode` 858 → 859。
   为什么：848（`5b069130`）的「轮次闸门」是为 termlib 0.1.0 加的 —— 0.1.0 的模拟器不是线程安全的，读线程直接 `writeInput`
   会在高速输出时与主线程的转屏 / 改尺寸撞车，整屏空白。856 把 termlib 升到 0.6.0 后这个前提不成立：0.6.0 的 `writeInput` / `resize` /
   快照构建都在同一把 `damageLock` 下，快照在后台线程按 12 ms 限速生成，界面只读快照。
   重验与对照实验（858 的包；临时实验开关经 Intent 额外键传入，实验完已撤源码、删实验包）：
   - 基线（闸门开）：灌屏 + 收放键盘 + 转屏逐行完整，帧耗时中位 11.6 / 13.4 ms；按键行五项、能力桥七条正常；无崩溃。
   - 关闸门：灌屏、连拍 24 张、三圈压力全过，帧耗时中位 8.2 / 11.2 ms（比开闸门快）。
   - 关触摸转发：留白里的拖动与长按都不生效（两轮，日志确认开关生效），第 0 行本身可拖 —— 转发在 0.6.0 下仍然需要，保留。
   改了什么：
   - 删掉 `OutputGate.kt`（含 `FeedChunkSizer`）、`MainDispatchMonitor.kt`（主 Looper Printer）与 `OutputGateTest.kt`（20 条单测）；
     `TerminalSession.feed` 改回直接 `emulator.writeInput(buffer, 0, length)`；`TerminalIdlePolicyTest` 的注释同步。
   - 设计文档：§5.3 改为「读线程直接喂模拟器」并保留 848 的来历；§5.9 / §6 / §7 同步 0.6.0 的现状与本次实测。
   验证：全量单测 275 个测试类 2166 条 0 失败 0 错误 1 跳过（比 855 少 20 条，即删掉的闸门单测）；出包通过；
   真机（859 的 Beta 包，带本机内核）灌屏 / 三圈压力 / 按键行 / 选区手柄 / 能力桥五段全过、无崩溃，
   帧耗时中位 9.5 / 11.6 ms、最大 21.1 / 26.0 ms、没有超过 33 ms 的帧。

⑯ **终端模拟器源码进仓：`:termlib` 模块，第 0 行起点手柄圆盘不再被裁掉**（2027-01-02，versionCode 860，用户裁决「我更倾向于源码当模块」）：
   `versionCode` 859 → 860。
   为什么：859 的真机复验里发现 termlib 0.6.0 把网格外的选区手柄圆盘裁掉了 —— 第 0 行的起点手柄圆盘画在行顶上方（顶部留白里），
   而 0.6.0 的内容层有一圈无条件的 `clipToBounds()`（上游为无障碍回滚浏览与缩放加的），圆盘被裁掉、看不见（拖动仍有效，命中判定不靠圆盘）。
   855 的触摸转发解决的是「留白里的触摸没人接」，裁掉是另一回事，要改 termlib 自己的画法。
   用户裁决：fork termlib 另建远端仓库校准（`SunsetRNE/termlib`，分支 `branchbase/handle-calibration`，从标签 `0.6.0` 起），
   接入方式选**源码当模块**（不走 JitPack / GitHub Packages）。
   改了什么：
   - fork：手柄 Canvas 从裁剪的内容层挪到外层 Box（不裁剪），与内容层共用同一个 `zoomLayer`；命中判定不动。提交 `fd062e369`，标签 `branchbase-0.6.0.1`。
   - 仓内新增 `:termlib` 模块（`termlib/`，249 个文件）：`src/main/{java,cpp,res}` 与 fork 的 `c960a7978` 逐文件一致，
     带 `LICENSE`（Apache-2.0）、`consumer-rules.pro`、`proguard-rules.pro` 与 `README.md`（来历、差别、许可、怎么跟上游）。
     `compileSdk 37.2` / `minSdk 24`、只编 arm64-v8a、NDK 钉 27.3.13750724（GitHub 托管镜像预装；AGP 9.5 默认要的 28.2 镜像上没有）。
   - `terminal/build.gradle.kts`：`implementation(libs.termlib)` → `implementation(project(":termlib"))`；
     `libs.versions.toml` 去掉 termlib 的版本键与库条目，补上模块要用的 slf4j / appcompat / material / compose runtime / foundation。
   - `settings.gradle.kts` 加 `include(":termlib")`；`modules-design.md` §0.3 加一行依赖；`THIRD-PARTY-NOTICES.md` 的 termlib 行改成源码进仓。
   - `tools/i18n/check-i18n.py` 跳过 `termlib`（上游自带 57 套语言资源，不归应用的语言配置管）。
   - 本机口径（不入库）：这台机编不了 termlib 的原生库（SDK 自动装的 CMake 3.22.1 与 NDK 都是 x86-64 宿主程序），模块留了开关 `termlib.prebuiltNative`，
     置位时跳过 CMake、用预编译的 `libjni_cb_term.so`（JitPack 用同一份源码编出来的）；CI 上没有这个属性，照常走 CMake。
   验证：全量单测 275 个测试类 2166 条 0 失败 0 错误 1 跳过（与 859 相同）；`:termlib:assembleDebug` 与 `:app:assembleStandardDebug` 出包通过
   （APK 里带 `lib/arm64-v8a/libjni_cb_term.so`）。
   真机（860 的 Beta 包 `2.3.7-20270102-1714-unknown-Beta`，源码模块 + 预编译原生库）：
   - 第 0 行起点手柄：顶部留白里的圆盘回来了，96×96 像素、x 355–450、y 352–447，与 859 的校准版读数完全相同；
     九张截图的选区高亮与校准版逐行逐列一致，唯一差别是第 1 行行首光标块的闪烁相位。
   - 按键行五项正常（Ctrl+C 打断 `sleep 100`、Tab 补全、↑ 历史、长按 Ctrl 锁定、锁定后 `^C` `^D` 退出会话）。
   - `yes hello` 灌屏 + 收放键盘 + 转屏逐行完整；帧耗时中位 9.0 ms（弹起）/ 10.0 ms（收起）、最大 21.2 / 22.0 ms，没有超过 33 ms 的帧；
     Ctrl+C 立刻生效。三段都没有崩溃日志。能力桥这一轮没跑（859 已验，860 没动桥）。

⑰ **终端路径提示符：段、预算、让路顺序与语义色，四处同一套规则（实验性）**（2027-01-02，versionCode 861，用户裁决「提示符理解正确」；
   手册拆三份挂网页、能力补全先做 A 档另排）：
   `versionCode` 860 → 861。
   为什么：861 之前用的是系统 `/system/etc/mkshrc` 的默认提示符（`${|…}$HOSTNAME:${PWD:-?} $ `，主机名为空所以行首多一个冒号）：
   竖屏带键盘 45 列、提示符 50 列，每条命令之后提示符都被挤到上一行；路径不缩写、不显示分支、颜色没有语义。
   用户在想的四件事之一是「路径提示符的多场景变种公共约定 / 长路径简略显示 / 色彩区分约定」，2027-01-02 确认按讨论稿的约定实现。
   改了什么：
   - 约定：段 = 退出码（仅失败时）→ 路径 → 分支（仅仓库里）→ `$`；预算 = 列数 − 20（最少 14）；
     让路顺序 = 路径中间段缩首字符 → 仓库根之前换 `...` → 去分支 → 只留末段 → 去退出码 → 末段截断（末段永远保留）；
     颜色只表意（红 = 出错、绿 = 正常、青 = 分支、粗体 = 仓库根、亮黑 = 被省掉的前缀），`NO_COLOR` 或 `TERM=dumb` 不上色；
     宽度按显示列算（非 ASCII 字符按 2 列），mksh 不在 UTF 模式时把非 ASCII 按段换成 `?`。
   - shell 侧：`terminal/src/main/assets/terminal_mkshrc`（新资产），每条会话启动前写到 `<home>/.branchbase/mkshrc`（内容没变就不重写），
     经环境变量 `ENV` 交给交互式 mksh（子进程环境 13 条 → 14 条；rc 没装上就不给这条）。
     颜色用 mksh 的「不打印分隔符」写法（提示符串第 2 个字符是 `\r`、第 1 个字符是分隔符，两个分隔符之间的字符打印但不计入宽度 ——
     mksh 按字节数提示符宽度、不认 ANSI 转义）；提示符用 `${|_bb_prompt $?;}`（值替换，不 fork，每条新提示符约 0.3 ms）。
   - Kotlin 侧：`TerminalPathPrompt`（纯函数：终端提示符、只有路径与分支的标签、自己找仓库根与分支、显示宽度）、
     `TerminalPromptScripts`（装 rc）；`TerminalSession` 暴露 shell 的工作目录（读 `/proc/<pid>/cwd`），
     `TerminalSessionManager` 每 2 秒轮询一次、有变化才发并重发那条会话的通知。
   - 真机首验抓到的一处：`filesDir` 给的是 `/data/user/0/<包>/files`，内核在 `/proc/<pid>/cwd` 里报告的却是
     `/data/data/<包>/files`（同一个目录的两种写法，不是符号链接、`realpath` 也消不掉），按字符串比认不出家目录，
     顶栏副标题显示 `/d/d/c/f/h/home` 而不是 `~`，中文路径也被缩成 `.../终稿`。
     修法：`TerminalPathPrompt.underHome` 从最长的前缀起逐级比 `stat` 的设备号与 inode，把工作目录换成以 shell 的 `$HOME` 为前缀的写法。
   - 真机首验抓到的第二处：rc 里的 UTF 探测只在加载时跑一次，而交互中敲 `set +U` 会把 mksh 切到字节模式 ——
     这时 `${seg:0:1}` 按字节截，截出半个汉字，探测却还认为是 UTF 模式、没做 `?` 替换（实验台原先的非 UTF 用例是「先 `set +U` 再加载 rc」，所以没暴露）。
     修法：每条提示符重新探测一次模式（`${#中}` 是不是 1，不 fork）；实验台加了「运行时切模式」七步对照。
   - 四处同一套规则：终端提示符、会话浮窗（会话行第二行，省略暗 / 仓库根粗 / 分支青）、通知正文、终端页顶栏副标题。
   - `PromptEraseRestorer`：三处宽度判断从字节数改成可见宽度（跳过 CSI / OSC / 其余 ESC 序列与控制字符，非 ASCII 按 2 列）；
     并加一条保守规则：行里有退格、制表符这类控制字符就不补画、也不删上一行。
     单测抓到的回归：补画后没同步行跟踪时，记下来的「空格 + 退格」按可见宽度只有 54 个空格、放得进 55 列，会被当成一行补回去
     （按字节数算时它 108 字节放不下，恰好挡住了）。
   - 钉子：`TerminalPathPromptTest` 6 条（与 shell 侧共用 `app/src/test/resources/prompt-cases.json` 的 21 条用例）、
     `PromptEraseRestorerTest` 28 → 33 条。
   - shell 侧对照（工作区 `mksh-lab.py`，不入库）：本机伪终端里起真 mksh，21 条用例与九层绝对路径逐字一致、颜色位置正确、
     敲字与左移的光标位置对齐。
   - 设计文档：`terminal-design.md` 新增 §5.10（提示符约定）、§2.2（本次裁决）；§5.3（补画器）、§5.4（环境十四条）、§7（边界）同步。
   验证：
   - 门禁：全量单测 276 个测试类 2178 条 0 失败 0 错误 1 跳过；出包通过（`2.3.7-20270102-1918-unknown-Beta`，带本机内核）。
   - 真机（861 的 Beta 包；脚本 `prompt-861-verify.sh`，不入库）第一段 `basic` 十三步全过（`stty size` = 14 行 55 列，即预算 35 列）：
     首屏 `~ $ `；`~/r (main) $ `（仓库根粗体、分支青）；`~/r/termlib/src/main/java (main) $ `（35 列，刚好放满预算）；
     更深一层 `~/r/t/s/m/j/c/b/t/u/s/settings $ `（中间段缩首字符、分支让掉）；`ls /x` 失败后 `1 … $ ` 退出码与 `$` 变红；
     `.../branchbase-client-v2 (main) $ `（仓库根之前换 `...`，省略号暗）；`NO_COLOR=1` 后不上色；中文路径 `~/x/文/项/需/设/评/终稿 $ ` 宽度正确；
     `set +U` 后整条路径的非 ASCII 换成 `?`，`set -U` 后恢复。顶栏副标题同步显示 `~` 与缩写后的路径。日志无补画、无报错。
   - 真机第二段 `rot`：横竖屏来回两圈，屏幕上始终只有一条提示符、没有错位或叠行；日志里补画器没有任何动作
     （现在的提示符不会再过宽）。转屏后当前这条提示符不会立刻按新列数重新缩写（mksh 每条新提示符才展开一次）；
     转屏后脚本注入的按键进不了终端（已知的边界，要先点一下终端），所以「横屏下的下一条提示符」放在第三段里拍。
   - 真机第三段 `panel`：顶栏副标题 `.../settings`；通知正文是 `~/r/t/s/m/j/c/b/t/u/s/settings`
     （`dumpsys notification` 读到的 `android.text`）；会话浮窗里会话行第二行是 `.../settings`（省略号暗）；
     转横屏后点一下终端再敲 `echo hi`，下一条提示符是完整路径带分支 `~/r/termlib/src/main/java/com/branchbase/terminal/ui/screens/settings (main) $ `；
     转回竖屏后那条长提示符由 mksh 自己横向滚动，再下一条恢复缩写。三段都没有崩溃或报错日志。
   - 没验到的：4 字节字符（emoji）路径；符号链接目录（两处的路径写法可能不同）；真软键盘下转屏后的输入（用户 2026-12-31 已确认正常）。

⑱ **终端手册拆成三份（指令 / 环境 / 对照）并挂上 GitHub Pages**（2027-01-02，versionCode 862，用户裁决「手册拆为三部分……各挂一份网页」「Pages？可以」「§10 采纳现有四条」）：
   `versionCode` 861 → 862。
   为什么：手册草稿只有首批七条命令的用法，环境与对照两章完全没写；状态行还写着「尚未推送、对外口径未定」，§10 的稳定面只是建议。
   用户裁决：拆成指令 / 环境 / 对照三份，各挂一份网页；GitHub Packages 挂不了网页，按 GitHub Pages 做；§10 按现有四条采纳为对外口径。
   改了什么：
   - `docs/manual/terminal/commands.md`（指令）：由草稿 `docs/specs/terminal-bridge-commands.md` 更新而来 —— 状态行、§10 改为对外口径、相对链接；草稿删除。
   - `docs/manual/terminal/environment.md`（环境）：shell 与十四条环境变量 / 应用 uid 下能用与不能用的命令 / 提示符约定与用的字符
     （含 mksh 对符号宽度的实测：`→` `❯` `⎇` `✓` `│` 各算 2 列、`…` 算 1 列、emoji 算 4 列，所以只用 ASCII 与中文）/ 按键行与选区 /
     会话、后台与耗电管理 / 能力桥怎么接上。
   - `docs/manual/terminal/comparison.md`（对照）：与 Termux、root 类应用的总体对照 / 为什么不做包管理 /
     Termux:API 逐条对照（按 termux-api-package 仓库 `scripts/` 的 57 个脚本逐条标「有 / A 档 / B 档 / 不做 / 未裁决」）/ 已裁决的能力分档。
   - 网页：`tools/manual/render.py` 用 pandoc 把三份 Markdown 渲染成 `site/terminal/*.html`，`pages.yml` 在上传前跑它
     （触发路径加上 `docs/manual/**` 与 `tools/manual/**`）；渲染产物不提交（`.gitignore` 忽略），样式 `site/terminal/manual.css`
     沿用落地页的配色与字体，模板 `tools/manual/template.html`。
   - 钉子：`TerminalManualCommandsTest`（1 条）—— 手册 §4 的命令一览必须与 `bridge help --json` 逐条一致；
     反向验过（手册里改错一个选项名，测试变红；还原后变绿）。
   - 文档索引：`docs/README.md` §五 换成三份手册；`terminal-design.md` 的 §2.2、§4 批次表与真源行同步。
   验证：
   - 门禁：全量单测 277 个测试类 2179 条 0 失败 0 错误 1 跳过（比 861 多一个测试类、一条，即手册钉子）；出包通过（versionCode 862）。
   - 钉子反向验证：手册里把 `repo list [--limit N]` 改成 `[--limit M]`，`TerminalManualCommandsTest` 变红；还原后变绿。
   - 网页：本地渲染三份，用无头 Chromium 截过桌面（1280 宽）与窄屏（390 宽）的版式 —— 顶栏三枚标签、目录、说明框、代码块、
     表格（宽表横向滚动）都正常；窄屏下顶栏与说明框里的长路径原先会挤坏，已改样式修掉。
   - 对照表的覆盖用脚本核过：表里 60 条 = termux-api-package 的 57 个脚本 + 3 个 termux-tools 命令，无遗漏、无多余。
   - 没做的：落地页 `site/index.html` 没加手册入口（用户没要求）；手册网页要等推送后 Pages 工作流跑完才上线。

⑲ **Pages 工作流按需安装 pandoc（修 862 推送后渲染步骤的失败）**（2027-01-02，versionCode 863）：
   `versionCode` 862 → 863。
   为什么：862 推送后 Pages 工作流在「Render terminal manual pages」这一步以「找不到 pandoc」退出（退出码 2）——
   步骤是按「runner 自带 pandoc」写的，而 runner 镜像（ubuntu-26.04）里并没有。CI 与 Build Beta 不受影响。
   改了什么：`pages.yml` 的渲染步骤先看 pandoc 在不在，不在就 `apt-get install -y --no-install-recommends pandoc`
   （不引入第三方 Action），再跑 `tools/manual/render.py`。只改工作流，手册与脚本不变。
   验证：本机校验 YAML 可解析、`render.py --check` 通过；Pages 的实际发布要等推送后工作流跑完再看。

### 2.3.5

测试版：本地仓库列表从个人页子页拆成主界面的独立页面（versionCode 724）。「仓库」Tab 顶栏右上角加了「本地仓库」的图标入口（versionCode 725）。文本编辑器功能清单 §6 六条裁决回写（versionCode 726）。清单其余各条裁决与菜单、符号栏的自定义设计（versionCode 727）。文本编辑器换内核：Sora 出、EditText 进，语法高亮随之下线（versionCode 728）。文本编辑器撤销 / 重做（versionCode 729）。文本编辑器当前行高亮（versionCode 730）。文本编辑器行列与编码副栏（versionCode 731）。文本编辑器自动换行开关（versionCode 732）。文本编辑器行操作 9 项与工具弹窗（versionCode 733）。文本编辑器符号栏两档与拖动（versionCode 734）。文本编辑器自动缩进与 Tab（versionCode 735）。文本编辑器修「一点编辑就闪退」（versionCode 736）。文本编辑器再修「一点编辑就闪退」（光标颜色，versionCode 737）。文本编辑器三修「一点编辑就闪退」（选区手柄颜色，versionCode 738）。文件页 Git 侧栏退场（versionCode 739）。文件页打开即编辑、头部拆除、返回改预测性返回（versionCode 740）。文件页工具顶栏与「更多」列表（versionCode 741）。文件页工具顶栏与动作那排平齐（versionCode 742）。符号栏标签名字居中并随栏收起（versionCode 743）。编辑器自动换行按视口折行（versionCode 744）。编辑器折行处两端画箭头、续拍缩进（versionCode 745）。编辑器续拍不画行号、拍尾箭头不再压字（versionCode 746）。编辑器换行档滚动不再逐帧量文字（versionCode 747）。编辑器换行档斜着划不再被横向滚动容器抢走（versionCode 748）。编辑器不换行档按先往哪边挪定手势归属（versionCode 749）。文本编辑器 M2 排期回写清单（versionCode 750）。文本编辑器统计（versionCode 751）。文本编辑器转到指定行（versionCode 752）。文本编辑器搜索 · 查找（versionCode 753）。文本编辑器搜索 · 搜索条（versionCode 754）。文本编辑器搜索 · 替换（versionCode 755）。文本编辑器重新加载（versionCode 756）。文本编辑器换行符（versionCode 757）。文本编辑器读入按字节加编码识别（versionCode 758）。文本编辑器指定编码重新加载（versionCode 759）。文本编辑器指定保存的编码（versionCode 760）。文本编辑器设置页骨架与落盘（versionCode 761）。文本编辑器字体大小、行距与显示行号（versionCode 762）。文本编辑器显示缩进参考线（versionCode 763）。文本编辑器自动换行不断词核过 AOSP、不用做（versionCode 764）。文本编辑器快捷功能栏开关与语法文件管理占位（versionCode 765）。文本编辑器高亮引擎选型与排期回写清单（versionCode 766）。文本编辑器高亮引擎 · 语法加载与规则模型（versionCode 767）。

① **本地仓库列表：个人页子页 → 主界面独立页面**（2026-12-24，versionCode 724，用户裁决「本地仓库列表做独立页面处理」「测试版本号 2.3.5」）：
   `versionName` 2.3.4 → **2.3.5**、`versionCode` 723 → 724。
   为什么：列表页原先是个人页的子页（`SubPage.LocalRepo`），只能从个人页那条线进 —— 首页「本机 · 本地仓库」要先开个人页再压子页（两跳），
   设置 → 存储 / 提交模式里的入口把个人页主页压在底下，仓库对比页的 0 文件入口还要先把仓库栈清掉；返回一律回个人页，而不是回调用它的那个页面。
   改了什么：
   - `MainScreen.kt` 新增路由 `MainRoute.LocalRepos`（depth 3，排在所有页面之上）与 `showLocalRepos`；`leavePage` / 返回链（`backCache`）跟着表态；
     四个入口（首页「本机 · 本地仓库」、设置 → 存储、提交模式、仓库对比页的 0 文件卡）都直接打开它，返回回调用它的那个页面
     （仓库页留在返回链里，不再清栈）。
   - `ProfileScreen.kt` 新增 `onOpenLocalRepo` 回调，存储 / 提交模式两处入口交给宿主；删掉子页路由与 `subPageDepth` 里的登记；`SubPage` 枚举删掉 `LocalRepo`。
   - `RepositoryScreen.kt` 新增 `onOpenLocalRepo` 回调（对比页两处入口），不再借道个人页。
   - 钉子：新增 `LocalRepoStandaloneWiringTest`（4 条）；`ProfileSubPageStackTest` / `SettingsSpecTest` 去掉 `LocalRepo`。

② **「仓库」Tab 顶栏右上角加「本地仓库」图标入口**（2026-12-24，versionCode 725，用户裁决「只放一个图标，本地仓库模式时出现，列表滚动起来被覆盖收起」「开关关掉时的那一个页面不加入口」）：
   为什么：本地仓库原先只能从首页「本机 · 本地仓库」或设置里进，仓库列表这一页上没有入口。
   改了什么：
   - `MyReposTab.kt`：新增 `RepoLocalReposEntry` —— 纯图标方块卡（与返回小卡同一套卡面：32dp 见方 / 9dp 圆角 / Subtle 阴影 / 18dp 的 `AccountTree`，
     图标沿用首页「本机 · 本地仓库」那一行）；只在提交模式为「本地仓库（Git）」时出现（读 `CommitModeStore.revision`，别处改了模式会重读）；
     点击直接打开独立页（`MainScreen` 接 `onOpenLocalRepos = { showLocalRepos = true }`）。
   - `ProfileScreen.kt`：`ProfileRepositories` 新增 `trailingIcon` 槽 —— 贴右缘、在顶栏那一行垂直居中（与「仓库 / 星标」两枚来源卡平齐），
     画在列表之上、搜索行**之下**：列表滚起来搜索行收进顶栏时语言入口正好盖在它身上（收起态两者同高、同右缘），
     折叠进度到 1 时不再摆放（不画、不吃触控）。个人页那一格不给，不加入口。
   - 钉子：新增 `MyReposLocalEntryWiringTest`（5 条，源码级）。

③ **文本编辑器功能清单：§6 六条裁决回写**（2026-12-24，versionCode 726，用户口头裁决）：
   `versionCode` 725 → 726。
   `docs/specs/editor-feature-list.md` §6 从「待裁决」改成裁决表，相关表格同步：
   - Sora 依赖**移除**（`sora-editor` + `sora-editor-textmate` 两条依赖、关于页版本行、`THIRD-PARTY-NOTICES.md` 登记一并删）；
     连带记下 tm4e 没有直接声明、是经 Sora 的 `language-textmate` 带进来的，24 种 TextMate 语法的解析引擎要另配。
   - 大文件分页**做**，分页数量上限未定。
   - 多文档形态**要**（多文档抽屉、新建文件、最小化、置顶）；现有入口是单文件草稿，承载多文档的宿主形态排期时设计。
   - 「自定义」菜单项 = **「添加自定义项」**（用户手动视觉核实）；添加出来的项执行什么，材料里没有。
   - 翻译模式**不自带引擎**，走 `:translate` 的后端注册表与路由（`TranslateBackend` / `RoutingTranslateEngine`），用户在设置里选哪个后端就用哪个；
     理由是本地版本译文质量差（opus-mt 术语错得多、代码段落重复循环）。
   - 语法文件管理**短期内不允许**导入自己的语法规则，设置里留一个带小锁图标的选项占位。
   阶段 M1–M5 仍未排期。只改文档，不动代码。

④ **文本编辑器功能清单：其余各条裁决 + 菜单与符号栏的自定义设计**（2026-12-24，versionCode 727，用户口头裁决）：
   `versionCode` 726 → 727。
   清单 §6.1 记三条裁决：另存为、三段结构留在文档暂不做；新文件保留偏好要做（随多文档形态）。
   新增 §7「菜单与符号栏的自定义」，按用户裁决定下三处：
   - 自定义项 = 自定义哪些功能上工具栏的工具弹窗（顶栏铅笔图标弹出的菜单，实拍 14 项）；不是文本片段，也不是选中文字时的浮动菜单。
   - 拖拽排序放二期，看情况再设计；一期不出现任何拖拽排序。
   - 符号栏上限按提议定：最多 6 个标签页、每页 21 个键位。
   顺带更正：截图里 JSON 文件下切换注释 / 压缩代码 / 格式化代码仍列在弹窗里，原先记的「JSON 文件下不显示」与截图对不上。
   §7 其余口径（可选功能范围、默认哪些上弹窗、落盘键名）是提议。只改文档，不动代码。

⑤ **文本编辑器换内核：Sora 出、EditText 进，语法高亮随之下线**（2026-12-24，versionCode 728，用户裁决 1A / 2A / 3A）：
   `versionCode` 727 → 728。
   为什么：§6 裁决移除 Sora。开工前核对发现前提不成立 —— tm4e 不是一条独立依赖：162 个 `org.eclipse.tm4e` 类打包在 Sora 的 `language-textmate` AAR 里，
   而且是 Sora 改过的分支（`Grammar` / `LineTokenizer` / `Registry` 等 12 个核心类直接引用 Sora 类型），抽不出来单独用；官方包 `org.eclipse.tm4e:org.eclipse.tm4e.core` 不在 Maven Central
   （搜到的 6 个都是第三方重新打包的）。所以「把 tm4e 改成直接依赖」这条路不存在，删掉那两条依赖，24 种语法高亮就没了。用户裁决：第一批不带高亮，解析引擎另排一单。
   改了什么：
   - `:editor` 改成 EditText 打底：`BranchbaseEditorView`（`ViewGroup`，自绘背景、行号栏与滚动条滑块）→ `HorizontalScrollView`（只管横向滚动）→ `CodeEditText`（文本 / 选区 / 输入法 / 光标）。
     行号（右对齐、左留白 8dp、不画竖线）、等宽 / 比例字体、代码不换行 / 纯文本换行、括号配对、只读、明暗配色、按行滚动锚点都保住；补了纵向惯性滚动（EditText 只能拖动）。
     新增纯函数 `EditorLines`（逻辑行 / 排版行换算）与 `BracketMatcher`（括号配对，单侧扫描上限 2 万字符）。
   - 高亮整套拆掉：`EditorHighlighting.kt`、app 侧 `HighlightPrefs` / `HighlightCrashWatch` / `HighlightNoticeDialog` / `HighlightSettingsSection`、启动预热、11 个文案键（十份 `strings.xml`）；
     24 个语法文件与 `EditorLanguage` 表留在仓库里等下一单。
   - Sora 痕迹：版本目录两条依赖、`:editor` 的 BuildConfig 注入、关于页那一行（`label_code_editor` / `label_editor_module_info` 两个键与文案表两行）、`THIRD-PARTY-NOTICES.md` 登记、
     混淆规则第四节、两份 README 的许可证说明；`docs/specs` 里描述现状的几处跟着改。core library desugaring 保留开启（关掉是否影响其它变体没有逐个验过）。
   - 钉子：`FileEditorWiringTest` 三条原样绿，另两条从 `HighlightWiringTest` 挪过来（只读视图走编辑器、纯文本不留白）；`FileViewerViewModesTest` 的锚点钉子改成新锚点的判据；
     `:editor` 的 `EditorLifecycleTest` / `EditorAppearanceTest` / `EditorPaletteTest` 按新实现重写，新增 `EditorLinesTest`、`BracketMatcherTest`；
     删 `HighlightWiringTest` / `EditorHighlightPipelineTest` / `EditorThemeTest`。
   已知边界：只读态不提供文字选中（与换内核前一致）；不换行时把选区手柄拖到边缘不会自动横向滚动；API 24–28 的光标与选区手柄颜色走系统主题。

⑥ **文本编辑器：撤销 / 重做**（2026-12-24，versionCode 729，用户裁决 2A）：
   `versionCode` 728 → 729。
   为什么：清单 §3.2 第 1 项 —— 顶栏两枚图标，文件没改过时置灰。EditText 自带的撤销没有对外接口，所以自建编辑栈。
   改了什么：
   - `:editor` 新增纯逻辑 `EditorHistory`：一条记录 = 起点 + 删掉的一段 + 插入的一段 + 编辑前后的光标；连续打字、连续退格、连续向后删除各并成一条，
     间隔超过 1 秒或换行就断开；栈上限 500 条，超出丢最旧的。
   - `BranchbaseEditorView` 在文本监听里记栈：输入法合成（`n` → `ni` → `你`）攒到合成结束再并成一条 —— 框架是先改文本、后挂合成标记，所以归并要 `post` 出去才看得准；
     撤销 / 重做写回文本时不反记，文本变化照常上报给调用方（草稿要跟着变）。
   - 新增 `EditorController`（`rememberEditorController()`）：页面经它调 `undo()` / `redo()`，读 `canUndo` / `canRedo` 给图标置灰；对外仍是 `BranchbaseCodeEditor` 一个组件。
   - 文件页编辑态顶栏加两枚图标（`AutoMirrored.Filled.Undo` / `Redo`，按 `tools/icons/generate.py` 重新生成，清单 116 → 118 个）；新增文案键 `action_redo`（十份 `strings.xml` 与文案表）。
   - 钉子：新增 `EditorHistoryTest`、`EditorHistoryWiringTest`；`FileEditorWiringTest` 加一条「编辑态顶栏有撤销与重做两枚图标」。
   已知边界：合成进行中按撤销，只撤合成之前的上一步；调用方整段换文本（恢复 / 放弃草稿）后撤销历史清空。

⑦ **文本编辑器：当前行高亮**（2026-12-24，versionCode 730）：
   `versionCode` 729 → 730。
   为什么：清单 §3.8 —— 当前行浅黄高亮，铺满整行宽。
   改了什么：
   - `EditorPalette` 加 `currentLine`：浅色是实底浅黄 `#FFF8C5`，深色是压暗的半透明黄 `#26FFD33D`（叠在近黑的底上，不能盖住字）。
   - `BranchbaseEditorView.onDraw` 在行号与正文**下面**铺当前行：从行号栏左缘到编辑器右缘（整行宽，行号栏也在里面）；
     自动换行时铺满整个逻辑行（从光标所在那一排往上、往下找到同一逻辑行的头尾）；只读态与有选区时不画。
   - 钉子：新增 `EditorCurrentLineTest`（4 条）；`EditorPaletteTest` 加一条「当前行高亮是浅黄」。

⑧ **文本编辑器：行列与编码副栏**（2026-12-24，versionCode 731，用户裁决 2A）：
   `versionCode` 730 → 731。
   为什么：清单 §3.2 第 3 项 —— 副栏左侧文件名，右侧「行:列」+ 编码，行列都从 1 起。
   改了什么：
   - `EditorLines` 加 `lineAndColumnAt`（行列都从 1 起，列按字符数）；`EditorController` 露 `cursorLine` / `cursorColumn`，
     编辑器在光标移动与文本变化时更新（偏移与文本长度都没变就不重算）。
   - 文件页在视图轨道下面、编辑器上面加副栏 `FileEditorStatusBar`：左文件名（过长省略），右「行」「列」与编码各一个单元；
     底色与编辑器同一块面、不加分隔线。
   - 编码这一批固定显示 UTF-8：正文从接口来时已经是字符串，选编码重读与转码保存是 M2。新增文案键 `editor_status_line` / `editor_status_column`（十份 `strings.xml` 与文案表）。
   - 钉子：`EditorLinesTest` +4、新增 `EditorCursorWiringTest`（2 条）、`FileEditorWiringTest` +1。

⑨ **文本编辑器：自动换行开关**（2026-12-24，versionCode 732）：
   `versionCode` 731 → 732。
   为什么：清单 §3.3 第 5 项 —— 自动换行是独立开关（原先跟着排版走：代码不换行、纯文本换行）。
   改了什么：
   - `BranchbaseCodeEditor` 加 `wordWrap: Boolean?`：`null` 跟着排版走（调用方不传就是换内核前的老行为），非 null 按调用方给的来；
     代码排版开换行时行号仍按逻辑行画、当前行高亮铺满整个逻辑行。
   - 换排版 / 换行后把换之前最上面那一行留在顶上（像素滚动位置不再对应同一行）。
   - 文件页副栏右侧加开关（开着蓝、关着灰）：用户没拨过就跟着视图段走，拨过就按用户的，跨视图段保留；编辑态与只读态用同一档。
     新增文案键 `editor_status_wrap`（十份 `strings.xml` 与文案表）。
   - 合并冲突页不传这个参数，行为不变。
   - 钉子：`EditorAppearanceTest` 两条改成新判据，`FileEditorWiringTest` +1。

⑩ **文本编辑器：行操作 9 项与工具弹窗**（2026-12-24，versionCode 733，用户裁决 2A / 3A）：
   `versionCode` 732 → 733。
   为什么：清单 §3.4 的行操作（复制行到减小缩进），作用于选中的各行、没有选区时作用于当前行；用户裁决这一批 9 项（「替换行」语义没验证，留到 M3）。
   改了什么：
   - `:editor` 新增纯函数 `LineOps` 与公开枚举 `LineOp`：复制行 / 剪切行 / 删除行 / 清空行 / 重复行 / 转为大写 / 转为小写 / 增加缩进 / 减小缩进；
     选区正好停在行首时那一行不算；删除行连同一个换行符一起删（末行删前面的那个）；缩进单位是四个空格，减小缩进时有一个制表符就去掉它、否则最多去四个空格。
   - `EditorController.runLineOp(op)` 驱动；复制 / 剪切写剪贴板；每项改文本的操作各记成一条可撤销的编辑（不与前后的输入并在一起）。
   - 文件页编辑态顶栏加铅笔图标，弹出工具弹窗列这 9 项；「自定义」那一项与菜单项图标是 M3 的事，这一批不出现。新增 10 个文案键（十份 `strings.xml` 与文案表）。
   - 钉子：新增 `LineOpsTest`、`LineOpsWiringTest`；`FileEditorWiringTest` +1。

⑪ **文本编辑器：符号栏两档与拖动**（2026-12-24，versionCode 734）：
   `versionCode` 733 → 734。
   为什么：清单 §3.5 的快捷功能栏（底部符号栏）—— 收起态一排 7 键、展开态标签栏 + 三排 18 键，
   在栏上按住上下拖就在两档之间切换，拖动期间按键不插入字符。标签页、可编辑与总开关是后续批次。
   改了什么：
   - `:editor` 新增 `BranchbaseSymbolBar`：栏本体是 `SymbolBarView`（`ViewGroup` + 18 个键视图），
     触摸全部由它拦下，交给纯状态机 `SymbolBarGesture`（点按 / 上下拖 / 作废）；两档高度、命中测试与吸附走纯计算 `SymbolBarGeometry`。
     收起 48dp、展开 160dp（最高只占窗口高度的三成）；栏底不动、顶边跟手、夹在两档之间；松手后停在离得近的那一档（正好在正中时保持起拖时的那一档 —— 材料里没有依据，是本项目口径）。
   - 键位与插入算法是纯函数 `SymbolKeys`：出厂三排 18 键；`()` `[]` `{}` 一次插一对、光标落中间，有选区时把选区包起来；`→` 插入一个缩进单位（四个空格）。
   - `EditorController.insertSymbol(key)` 驱动；只读态不做事；输入法合成中先摘合成标记再插；每次按键各记一条可撤销的编辑，不与前后的输入并在一起。
   - 文件页编辑态在编辑器下面画符号栏（Markdown 预览、只读预览与合并冲突页都不画）；标签名复用文案键 `label_default`，没有新增文案键。
   - 钉子：新增 `SymbolKeysTest`、`SymbolBarGeometryTest`、`SymbolBarGestureTest`、`SymbolBarWiringTest`；`EditorPaletteTest` +4、`FileEditorWiringTest` +1。

⑫ **文本编辑器：自动缩进与 Tab**（2026-12-24，versionCode 735）：
   `versionCode` 734 → 735。
   为什么：清单 §3.7 的缩进三项 —— 自动缩进开（回车沿用上一行的缩进）、不用制表符缩进（Tab 插空格）、制表符大小 4。
   三项按固定值做，不进设置页。
   改了什么：
   - `:editor` 新增纯函数 `EditorIndent`：回车后补上光标所在那一行行首的空白（空格与制表符原样照抄；那一行在回车处之前只有空白时不补）；
     Tab 在没有选区或选区在一行之内时插一个缩进单位（四个空格），选区跨行时给各行加一档；Shift+Tab 减一档，没有可减的就不动。
   - 两条路都做成「一次替换」，所以回车连同它的缩进在编辑栈里只记一条：软键盘直接递进来的换行符 / 制表符在输入连接外包的一层里换成补好缩进的版本（`commitText` 与 `setComposingText`）；
     实体键盘与输入法用 `sendKeyEvent` 发来的回车 / Tab 由输入框的 `onKeyDown` 拦下（Tab 不再把焦点带出编辑器）。符号栏的 `→` 改走同一套规矩。
   - 不在文本落地之后再补缩进：框架在 `commitText` 之后按「递进来的那段文字」摆光标，落地后补的缩进会被光标甩在前面。
   - 现有正文里的制表符原样保留，只有敲进来的一个制表符会换成四个空格。
   - 钉子：新增 `EditorIndentTest`、`EditorIndentWiringTest`；`SymbolKeysTest` 的 Tab 用例改成新口径。

⑬ **文本编辑器：修「一点编辑就闪退」**（2026-12-24，versionCode 736）：
   `versionCode` 735 → 736。
   现象：735 的包在真机上只要创建编辑器就闪退（点「编辑」，或查看态打开代码 / 纯文本文件）。日志里是
   `CodeEditText.updateBracketHighlight` 的 `NullPointerException`，栈顶在 `CodeEditText.<init>` → `TextView.<init>` → `setText`。
   原因：`TextView` 的构造函数里会 `setText("")`，这会触发一次选区变化，`CodeEditText` 覆写的 `onSelectionChanged` / `onTextChanged`
   那时就被调到了；而 Kotlin 的字段初始化排在父类构造之后，回调里用到的 `bracketSpans` 还是 null。与移除 Sora 无关；
   JVM 单测不实例化 Android View，所以 728–735 的单测没拦住。
   改了什么：`bracketSpans` 改成可空，`updateBracketHighlight` 开头早退（父类构造期间没有可摘的 span）。
   钉子：新增 `EditorConstructorSafetyTest`（源码级：父类构造期间会触发的回调不能用到还没初始化的字段）。

⑭ **文本编辑器：再修「一点编辑就闪退」（光标颜色）**（2026-12-24，versionCode 737）：
   `versionCode` 736 → 737。
   现象：736 的包修掉构造函数那个空指针后，真机上还是一点「编辑」就闪退。系统崩溃记录里是
   `Resources$NotFoundException: Resource ID #0xff0969da`，栈在 `TextView.setTextCursorDrawable` ← `BranchbaseEditorView.applyAccentColors`。
   原因：`TextView.setTextCursorDrawable(int)` 的 int 是**资源 id**、不是颜色（选区手柄的 `setTextSelectHandle(int)` 才是颜色）。
   两个重载参数类型一样，编译器分不出来，728 起就一直按颜色传。
   改了什么：光标改走 `setTextCursorDrawable(Drawable)`（2dp 宽的纯色矩形，高度由编辑器按行高拉伸）；选区手柄不变。
   钉子：新增 `EditorAccentColorsTest`（源码级：光标必须走 `Drawable` 重载）。

⑮ **文本编辑器：三修「一点编辑就闪退」（选区手柄颜色）**（2026-12-24，versionCode 738）：
   `versionCode` 737 → 738。
   现象：737 的包修掉光标那一处后，真机上还是一点「编辑」就闪退。系统崩溃记录里是同一类错，栈在
   `TextView.setTextSelectHandle` ← `BranchbaseEditorView.applyAccentColors`。
   原因：`setTextSelectHandle(int)` 在这台机器上同样把 int 当**资源 id** 解析（`Context.getDrawable`）——
   上一单以为它和光标那个不一样、收的是颜色，错了。
   改了什么：选区手柄不再着色、走系统默认（要着色得另走 `Drawable` 重载，留给后面的批次）；
   `EditorPalette` 去掉不再使用的 `handle` 字段；`applyAccentColors` 更名 `applyCursorColor`。
   钉子：`EditorAccentColorsTest` 换成 `EditorCursorColorTest`（光标走 `Drawable` 重载；选区手柄不许走 int 重载）。

⑯ **文件页：Git 侧栏退场**（2026-12-24，versionCode 739，用户裁决「打开就能改之后，Git 侧栏不保留、不出现」）：
   `versionCode` 738 → 739。
   为什么：用户 2026-12-24 裁决文件页打开即编辑（没有只读的查看态）。编辑态里侧栏本来就不在场
   （会盖住编辑面），所以文件页上它不再出现；连带的后果是文件页里只喂侧栏的那批状态与决策页成了死代码。
   改了什么：
   - `RepositoryFileViewer.kt`：不再向根层宿主上报上下文（`GitRailPage` / `report` / `absent` / `clear` 整块删掉）；
     参数 `gitBallRelation` / `onOpenBranchManage` / `onOpenLocalSync` / `onForkToMyAccount` 删掉
     （`onOpenRepo` 留着 —— Markdown 预览里点另一个仓库还在用）；
     只喂侧栏的状态与决策页一并删：`gitTick`、加深历史运行器与进度弹窗、合并流程与冲突弹窗、
     四个写出口的后果弹窗与目的地、上游探测；决策页只剩敏感内容、暂存提交、提交身份、草稿恢复、离线冲突五个。
   - `RepositoryScreen.kt`：`RepoRoute.File` 的侧栏在场判定从 `Delegated` 改成 `Absent`（`Delegated` 这个枚举值随之删掉）。
   - `GitRailHost.kt` / `GitRailContribution.kt`：侧栏「更多」里那枚「编辑」出口删掉（只有文件页声明过它）。
   - 钉子：`GitWorkbenchWiringTest` / `GitBubbleModeTest` / `RepoTopBarTest` / `LocalEntryCreateTest` 改成「文件页不再上报」；
     `FileEditorDraftTest` / `FileViewerReadOnlyShellWiringTest` 的反馈写入下限 20 → 12（只喂侧栏的那批写入删了）。

⑰ **文件页：打开即编辑，头部拆除，返回改预测性返回**（2026-12-24，versionCode 740，用户裁决）：
   `versionCode` 739 → 740。
   为什么：用户 2026-12-24 计划把文件页顶部「返回箭头 + 文件名 + 编辑」那一排与三段视图轨道整块拆掉（截图里用红框框住的两块），
   并裁决：打开文件就能直接改（没有只读的查看态）、返回改成预测性返回手势并移除返回卡片、文件名放副栏、
   撤销 / 重做 / 铅笔 / 保存那排照旧。本单先落前半（头部与查看态）；视图轨道留到下一单换成工具顶栏的「更多」列表。
   改了什么：
   - 打开即编辑：不再有 `editing` 这个开关与「编辑」按钮。草稿跟着正文走 —— 正文到位 / 回源刷新时，
     用户还没动过草稿就让它跟上并显式通知编辑器换文本；正文就绪且草稿与正文一致时查落盘的草稿，存在且不同就进草稿恢复决策页。
     编辑器等草稿跟上之后再组合（不拿空文本建编辑器）；加载中 / 出错时只给转圈或原因。
   - 头部：`FileViewerScaffold` 拆掉（返回卡片 + 文件名卡片 + 「编辑」都没有了），顶栏只剩右侧那排动作；文件名在副栏左侧。
   - 返回：新增 `GuardedPredictiveBackHandler`（导航包）—— 手势期间整页跟手、露出上一页；松手时没改动才离开，
     有改动先弹草稿守卫、页面弹回原位。决策页盖着时仍是普通返回（那一层不是一次页面切换）。
     守卫框的「保存草稿 / 放弃」现在都离开页面（保存结果用 Toast 说，本页的反馈条跟着页面一起走）。
   - 三条提交路成功后都不再退出编辑态；本地提交那条补上「正文跟上草稿」
     （以前漏了：提交完「草稿 ≠ 正文」会被当成没保存的改动，防抖落盘又写出一份草稿）。
     正文没到位（加载中 / 出错）时「保存」与工具弹窗不可点 —— 否则提交上去的是空文本。
   - Markdown 预览里点仓库里的文件：没有未提交的改动时仍就地换页（后退栈记着落点），有改动才改开浏览器。
   - 随之没人再调的只读块一并删：`:feature-browse` 的只读正文 / 行号锚点解析 / 文件页的壳、模块的「编辑」共享键、
     纯文本只读正文与悬挂缩进；宿主路由 `RepoRoute.File` 只带路径（行号锚点随只读列表一起没了）。
   - 钉子：新增 `FileViewerDirectEditTest`（7 条）；`FileViewerReadOnlyShellWiringTest` / `FileViewerViewModesTest` /
     `FileEditorWiringTest` / `FileEditorDraftTest` 跟着改判据；`FileViewerThemeTest` 删掉（它钉的只读正文没了）。

⑱ **文件页：工具顶栏与「更多」列表**（2026-12-24，versionCode 741，用户裁决「三段视图放进「更多」列表」「加装工具顶栏」「单独一排，放最上面」）：
   `versionCode` 740 → 741。
   为什么：用户 2026-12-24 计划把三段视图轨道一并拆掉，视图切换挪进「更多」列表。文件页是全屏页、底栏不显示
   （`barVisible = route is RepoRoute.Tab`），仓库页底栏那个「更多」Tab 在文件页里够不着，所以另加一条工具顶栏作入口，
   并裁决它单独一排、放在最上面（撤销 / 重做 / 铅笔 / 保存那排在它下面）。
   改了什么：
   - `FileViewerViewModes.kt`：视图轨道卡 `FileViewModeTrack` 删除；新增 `FileViewerToolBar`（单独一排，只有「更多」一枚入口，
     沿用顶栏小卡那一套卡面：32dp 行高 / 9dp 圆角 / Subtle 阴影）与 `FileViewerModeSheet`（底部弹出的列表，
     这个文件给得出的每一段一行，图标牌 + 文字，当前那一段行尾是勾；行版式沿用仓库页「更多」列表）。
     没有新增文案键（入口文案复用 `repo_page_more`）。
   - `RepositoryFileViewer.kt`：工具顶栏排在最上面、不按「正文就绪」开关（加载完才出现的话下面那排动作会被顶下去一截）；
     轨道那一排删除；点列表里的一行切过去并收起。
   - 钉子：`FileViewerViewModesTest` / `FileEditorWiringTest` 改判据，`FileViewerDirectEditTest` +1。

⑲ **文件页：工具顶栏与动作那排平齐**（2026-12-24，versionCode 742，用户看过 741 的真机截图后改的裁决「更适合平齐」）：
   `versionCode` 741 → 742。
   为什么：741 按当时的裁决把工具顶栏单独放一排（动作那排在它下面）。用户装上 741 后截图，说选的时候「没预览，看不出来」，
   看过实际效果后觉得「更适合平齐」—— 两排合成一排：左「更多」，右 目录 / 撤销 / 重做 / 铅笔 / 保存。
   改了什么：
   - `FileViewerToolBar` 多一个右侧尾槽 `trailing`（「更多」小卡与动作同一行、垂直居中）。
   - 壳里动作那排从独立的 `Row` 搬进工具顶栏的尾槽；其余不变。
   - 钉子：`FileViewerDirectEditTest` 的工具顶栏那条改成「平齐」判据。

⑳ **符号栏：标签名字居中并随栏收起**（2026-12-25，versionCode 743，用户裁决「它应该是居中，然后随工具栏收起来的呀」）：
   `versionCode` 742 → 743。
   为什么：742 真机上收起态的符号栏左上角冒出一个蓝色的「默认」压在代码最后一行上。它是标签栏上的名字，
   展开态才该露出来；收起态标签栏整条落在栏的上沿之外（`tabTop` 为负），实测画到栏外的部分并没有被裁掉。
   用户同时定下名字要居中。
   改了什么：
   - `SymbolBarView` 覆写 `dispatchDraw`，把子视图裁在栏内：收起态看不见，拖动时标签栏从顶边滑进滑出。
   - 标签名字按栏宽居中（名字比栏还宽时退回左留白），指示条跟着名字走。
   - 钉子：`SymbolBarWiringTest` +1。

㉑ **编辑器：自动换行真的按视口折行**（2026-12-25，versionCode 744，用户报「自动换行还是有问题」）：
   `versionCode` 743 → 744。
   为什么：743 真机上「自动换行」开着（副栏里是蓝的），长行却整行排到底、末尾被屏幕裁掉，根本没折。
   根因：输入框外面套着横向滚动容器，它量孩子时宽度不设上限；`MATCH_PARENT` 在那种规格下等于「想多宽就多宽」，
   正文一行排到底。732 的实现只改了宽度档，JVM 单测碰不到量尺这一层，所以没拦住。
   改了什么：
   - `CodeEditText` 覆写 `onMeasure`：换行档把宽度规格钉成外层交下来的视口宽度（`wrapWidth`）；不换行档原样。
   - `BranchbaseEditorView` 在量之前把视口宽度交给输入框；换行档切换时重新量。
   - 钉子：`EditorAppearanceTest` 那条「换行档宽度」改成「按视口宽度折行」判据。

㉒ **编辑器：折行处两端画箭头、续拍缩进**（2026-12-25，versionCode 745，用户报「没有自动换行标识」并附参考项目截图）：
   `versionCode` 744 → 745。
   为什么：自动换行折出来的续拍和真正的换行分不清。参考项目在每个折行处的两端各画一枚灰色 `↩`
   （上一拍末尾紧跟最后一个字符、下一拍开头在缩进里，续拍整体缩进一枚箭头的位置），清单 §3.8 早已记下【实拍】，此前排在 M2。
   改了什么：
   - `BranchbaseEditorView` 在换行档按 `Layout` 的拍逐拍画箭头：拍尾那枚紧跟最后一个可见字符，拍头那枚落在续拍缩进里；右侧内边距给拍尾箭头留位置。
   - 新增 `WrapIndentSpan`：第一拍不缩、续拍缩进 14dp，整段正文挂一个 span；换行档切换与整段换文本时重挂。
   - 配色加 `wrapArrow`（浅 `#8C959F` / 深 `#6E7681`）；清单里「显示自动换行箭头」从 M2 改为已做。
   - 钉子：新增 `EditorWrapArrowTest`（4 条）。

㉓ **编辑器：续拍不画行号、拍尾箭头不再压字**（2026-12-25，versionCode 746，用户装上 745 后发来真机截图）：
   `versionCode` 745 → 746。
   为什么：745 真机上换行真的折下来了，暴露出两处：
   - 行号栏给每个逻辑行的**每一拍**都画了号（3、3、3、4、4、4、4……）。744 之前换行从没真的折过，这一处一直没被真机看到。
   - 拍尾那枚箭头画在了最后一个字**上面**：`Layout` 在从左往右的正文里，主 / 副横坐标都落在字符的左缘，按副横坐标取到的是最后一个字的左缘。
   改了什么：
   - 行号栏只给逻辑行的第一拍画号，续拍留空。
   - 拍尾箭头改按「最后一个可见字符的左缘 + 这个字的宽度」定位；代理对（emoji）按整对算。右侧留白 14dp → 16dp，箭头不压滚动条滑块。
   - 钉子：`EditorWrapArrowTest` 改判据并 +1（续拍不画行号）。

㉔ **编辑器：换行档滚动不再逐帧量文字**（2026-12-25，versionCode 747，用户报「启用自动换行之后，上下滑动卡卡的」）：
   `versionCode` 746 → 747。
   为什么：746 真机上开着自动换行上下滑会卡。`drawWrapArrows` 每帧给可见的每一拍各量一次文字：
   `Layout` 在 `DynamicLayout` 里取不到 `TextLine`，`getPrimaryHorizontal` 退回按段量文字，正文又带着续拍缩进的整段 span，量一小段也要走逐字路径。
   改了什么：
   - 箭头位置按拍缓存（`SparseArray<FloatArray>`：拍号 → 拍头 / 拍尾的 x）；排版不变时每一拍只量一次，滚动时只查表。
   - 文本变化、重新布局、换排版时清空缓存（`CodeEditText` 新增 `onLayoutChanged`）。
   - 钉子：`EditorWrapArrowTest` +1（先查缓存再量；三处清空）。

㉕ **编辑器：换行档斜着划不再被横向滚动容器抢走**（2026-12-25，versionCode 748，用户报「莫名其妙觉得很卡手，手感跟不上」并附屏幕录制）：
   `versionCode` 747 → 748。
   为什么：747 真机录屏里 20 次滚动有 18 次以高速骤停，骤停的时刻与手指横向漂移达到触摸容差（28–50 视频像素）吻合。
   外层的 `HorizontalScrollView` 只看手指横向漂没漂过触摸容差，漂过了就把手势接走，输入框收到 `ACTION_CANCEL`；
   换行档没有横向可滚，接走之后内容一动不动，剩下的行程全丢。
   改了什么：
   - `CodeEditText` 换行档在 `ACTION_DOWN` 时 `requestDisallowInterceptTouchEvent(true)`，这一下手势整段归输入框；不换行档照旧（横向滚动仍归外层）。
   - 钉子：新增 `EditorWrapScrollTest`（2 条）。
   未做：抬手后的惯性。录屏里 20 次滚动没有一次带惯性尾巴，读代码（框架的拖动滚动、甩动曲线、`computeScroll` 调用链）找不出原因，下一步上真机取证。

㉖ **编辑器：不换行档按先往哪边挪定手势归属**（2026-12-25，versionCode 749，用户装上 748 后报「解除自动换行之后又复现了；之前是有无自动换行都会复现，现在只有解除自动换行之后复现」）：
   `versionCode` 748 → 749。
   为什么：748 只让自动换行档整段手势归输入框；不换行档照旧被外层 `HorizontalScrollView` 一见手指横向漂过触摸容差就接走，纵向滚动骤停。
   改了什么：
   - 容器按方向决定要不要接手：手指第一次挪过触摸容差时纵向不小于横向，这一整下就归输入框；横向更多才归容器（横向滚动照旧）。自动换行档整段归输入框。748 在输入框里按换行档拦的做法并入这里。
   - 框架的拖动滚动会顺手把输入框横向也带着走；横向只该由外层容器管，输入框每次处理完触摸事件把横向滚动按回 0。
   - 钉子：`EditorWrapScrollTest` 改判据（3 条）。
   未做：抬手后的惯性没有单独取证 —— 748 的诊断日志在读之前就被系统日志缓冲冲掉了；按 748 的真机结果，自动换行档抬手后的手感已正常。

㉗ **文本编辑器功能清单：M2 排期回写**（2026-12-25，versionCode 750，用户裁决）：
   `versionCode` 749 → 750。
   裁决三条：「语法选择」挪到高亮引擎那一单（它要靠引擎才有意义；引擎排在 M2 之后另立一批）；三批连着做，每批做完出一个 debug 包给用户验；`versionName` 沿用 2.3.5。
   排期：750–765 共 16 单（清单 §5.1）。一、查找（751 统计、752 转到指定行、753–755 搜索）→ 包 A；
   二、读入与写回（756 重新加载、757 换行符、758 读入按字节 + 编码识别、759 指定编码重新加载、760 指定保存的编码）→ 包 B；
   三、设置页（761 骨架与落盘、762 字体大小 / 行距 / 行号开关、763 缩进参考线、764 自动换行不断词、765 快捷功能栏开关 + 语法文件管理带锁占位）→ 包 C。
   排期时核过：行号栏画在外层、不跟横向滚，「固定行号信息」不用做；代码排版必须等宽，字体档位 M2 不做；
   搜索与转到行要补纵向「把光标滚进视口」（框架那条路被 `computeScroll()` 覆写挡着）；760 要改 Rust 桥（`put_contents` / `commit_files` 现在收 `&str`、按 UTF-8 出 base64）；
   高亮引擎扫过 24 个语法文件，`java.util.regex` 不认的写法有 `(?x)` 463 处、`\G` 520 处、`[[:alpha:]]` 82 处，大多能预处理转换，速度要实测。
   只改文档，不动代码。

㉘ **文本编辑器：统计**（2026-12-25，versionCode 751）：
   `versionCode` 750 → 751。
   为什么：清单 §3.1 #7 —— 字节数 / 字符数 / 单词数 / 中文数 / 总行数，口径见 §3.8。
   改了什么：
   - `:editor` 新增纯函数 `EditorStats.of(text, charset)`：字节数按编码算（现在 UTF-8，758 起按文件实际的编码）；字符数按 Unicode 码点算（一个表情算一个）；单词数是 `\b[A-Za-z0-9]+\b` 的命中数（清单里 478 字节的样例只有这条规则对得上 48；代价是 `created_at` 这类下划线连写的标识符整段不计）；中文数只算汉字（CJK 统一表意文字各区与「〇」，标点、全角字母数字、假名不算）；总行数是换行符个数 + 1，末尾的空行也算一行。
   - 文件页「更多」列表下面挂动作行（`FileViewerAction`）：「统计」点开弹窗，五个数一行一个；统计的是屏幕上那份草稿，正文没到位时置灰。五个数要扫全文、按编码复制一份字节，放到 `Dispatchers.Default` 上算，没算完先转圈。
   - 新增 6 个文案键（十份 `strings.xml` 与文案表）。
   - 钉子：新增 `EditorStatsTest`（8 条）；`FileEditorWiringTest` +1。
   已知边界：字节数现在按 UTF-8 算，文件不是 UTF-8 时与磁盘上的大小对不上（758 改）。

㉙ **文本编辑器：转到指定行**（2026-12-25，versionCode 752）：
   `versionCode` 751 → 752。
   为什么：清单 §3.3 #3。搜索（753 起）跳转也要「把某一排滚进视口」，这一单先把这条路铺好。
   改了什么：
   - `:editor` 新增纯函数 `EditorScroll.revealScrollY`：整排连同上下各一排的留白放得进视口时，露不出哪头就滚到哪头；放不进（自动换行折了很多拍的长行）就从行首看起；已经在里面就不动。
   - `BranchbaseEditorView.goToLine(line)`（行号从 1 起，越界夹到第一行 / 最后一行）：停掉甩动 → 光标摆到行首 → 纵向按 `Layout` 滚进视口 → 横向由 `ensureCaretVisible` 跟上。纵向自己算是因为框架「把光标滚进视口」走 `TextView` 的 `mScroller` 与 `computeScroll()`，而输入框的 `computeScroll()` 覆写了没调父类，那条路走不动。还没布局好时过 120ms 再试一次。只挪光标与滚动位置、不改文本，只读态也能跳。
   - `EditorController` 加 `lineCount` 与 `goToLine(line)`；`CodeEditText` 加 `stopFling()`。
   - 文件页「更多」列表加「转到指定行」：弹窗只收 0-9，范围写在占位里（1–N），数字键盘、回车即跳；空着按确定就是关掉。在 Markdown 预览里点它会先切到代码段再跳。
   - 新增 2 个文案键（十份 `strings.xml` 与文案表）。
   - 钉子：新增 `EditorScrollTest`（5 条）、`EditorGoToLineWiringTest`（2 条）；`FileEditorWiringTest` +1。
   已知边界：弹窗一开就请输入框拿焦点（延后 60ms 等弹窗窗口拿到焦点），真机上键盘是否跟着出来要验。

㉚ **文本编辑器：搜索 · 查找**（2026-12-25，versionCode 753）：
   `versionCode` 752 → 753。
   为什么：清单 §3.3 #1。界面没有拍到，选项按常规定：大小写、正则、全词。
   改了什么：
   - `:editor` 新增纯函数 `EditorSearch`：把查询编成 `Pattern`（普通文字走 `Pattern.LITERAL`，查询里的 `.` `[` `(` 不解释；正则写错了返回 null 而不是抛异常 —— 用户每敲一个字符都会重编一次）；命中用扁平的 `[起, 止, …]` 存（搜 `e` 能有十万处，不给每处建对象）；往后 / 往前找、找「第一处与某段有交集的」都二分。零长度的命中（`a*`）不要。
   - 新增公开的 `EditorSearchOptions`（大小写 / 正则 / 全词）。`EditorPalette` 加两档命中底色（其余命中、当前命中；都不透明，正文压在上面读得清）。
   - `BranchbaseEditorView`：`setSearch` / `findNext` / `findPrevious` / `clearSearch`。当前命中选中并滚进视口（纵向 `revealRow`、横向 `ensureOffsetVisible(start)`，与 752 同一套）；命中底色**只挂可见行附近**（上下各多半屏），滚出去才摘掉重挂，不整篇挂；文本变了只重找、不抢光标；查找起点只在刚开始时取光标处，接着改查询沿用上一处命中的起点（否则 `fo` 找到第一处、敲成 `foo` 就跳到第二处）。
   - `EditorController` 加 `matchCount` / `currentMatch` / `searchInvalid` 与 `search` / `findNext` / `findPrevious` / `clearSearch`。
   - 钉子：新增 `EditorSearchTest`（10 条）、`EditorSearchWiringTest`（3 条）；`EditorPaletteTest` +2。
   已知边界：查找在主线程上跑全文匹配，正则写得慢会在大文件上卡一下；搜索条界面是 754。

㉛ **文本编辑器：搜索 · 搜索条**（2026-12-25，versionCode 754）：
   `versionCode` 753 → 754。
   为什么：753 把查找的逻辑与高亮做好了，这一单给它接上界面。界面没有拍到，版式按手机上放得下定的。
   改了什么：
   - 文件页「更多」列表加「搜索」：在 Markdown 预览里点它先切到代码段（预览里搜的是源码）。搜索条在工具顶栏下面、副栏下面、编辑器上面，一行：检索框、命中计数（`当前 / 总数`；「无结果」「正则无效」）、上一处 / 下一处、选项菜单（区分大小写 / 正则表达式 / 全词匹配，开了任意一项那枚图标变蓝）、关闭。检索框一出现就拿焦点、弹出键盘，键盘上的「搜索」键等同「下一处」。
   - 查询或开关一变就重找一遍；关掉搜索条摘掉命中底色并收起键盘；搜索条开着时返回先关搜索条；换文件（`path` 变了）搜索状态清掉。
   - 检索框用 `BasicTextField`，由根宿主 `ImeContentHost` 统一让位，不自己叠 `imePadding()`（`ImeInsetsTest` 的归属清单加文件页）。
   - 新增 8 个文案键（十份 `strings.xml` 与文案表）。
   - 钉子：`FileEditorWiringTest` +1。

㉜ **文本编辑器：搜索 · 替换**（2026-12-25，versionCode 755）：
   `versionCode` 754 → 755。
   为什么：清单 §3.3 #1 的「查找 / 替换」后半。
   改了什么：
   - `EditorSearch` 加 `replaceOne` / `replaceAll`（纯函数）：没开正则时替换串整个当普通文字；开了正则时 `$1` `$2` 按捕获组展开，替换串里的组引用写错了（引用了不存在的组、结尾孤零零的 `$` 或 `\`）整条按普通文字处理，不抛异常。零长度的命中不换。
   - 编辑器加 `replaceCurrent` / `replaceAll`：整篇一次替换，记成**一条**可撤销的编辑（撤销一次退回），不与前后的输入并在一起；只读态（预览中）不改文本。换完查找随即重跑。全部替换返回换了几处。
   - 修一处 753 留下的隐患：文本正在变、命中还没重找的那一小段（`onTextChanged` 到 `afterTextChanged` 之间）不挂命中底色 —— 那时手里是旧命中与旧排版，正文变短时按它们挂 span 会下标越界；排版量出来的行边界也一律夹在正文长度之内。
   - 搜索条的选项菜单加「替换」：开着时多一行 —— 替换内容、「替换」（当前这一处）、「全部替换」；预览里两个按钮置灰。全部替换后反馈条报换了几处。
   - 新增 4 个文案键（十份 `strings.xml` 与文案表）。
   - 钉子：`EditorSearchTest` +5、`EditorSearchWiringTest` +1、`FileEditorWiringTest` +1。
   已知边界：全部替换在撤销栈里那一条记着整篇的旧文与新文（各一份）；正则替换里 `\` 与 `$` 是特殊字符，要当普通字符得写成 `\\` 与 `\$`。

㉝ **文本编辑器：重新加载**（2026-12-25，versionCode 756）：
   `versionCode` 755 → 756。
   为什么：清单 §3.1 #3 —— 丢掉内存里的改动，从磁盘重读。
   改了什么：
   - 文件页「更多」列表加「重新加载」：本地仓库模式读工作树；其余模式绕过缓存回源（`PageCache.refresh(force = true)`），并把新的 blob sha 带上（不更新的话，接着保存会拿旧 sha 去 PUT，GitHub 回 409）。读不到（工作树里没了 / 太大 / 请求失败 / 响应里连 content 字段都没有）就什么都不动，只报一句。
   - 有没保存的改动先弹确认（「未保存的改动会丢掉。」）；确认后清掉落盘的草稿、把草稿换成新正文，撤销历史随整段换文本清空。重新加载后回到原来最上面那一行（整段换文本会把编辑器滚回开头）。新文件哪都还没有它，入口置灰；加载中入口也置灰。
   - 新增 4 个文案键（十份 `strings.xml` 与文案表）。
   - 钉子：`FileEditorWiringTest` +1。

㉞ **文本编辑器：换行符**（2026-12-25，versionCode 757）：
   `versionCode` 756 → 757。
   为什么：清单 §3.1 #6 —— 选 LF / CRLF / CR，保存时按所选写。
   改了什么：
   - `:editor` 新增 `EditorEol`（纯函数）：`detect` 认整篇里出现最多的那种（平手取 LF），`normalize` 把三种换行符统一成 `\n`，`apply` 统一成所选的那种。编辑器里的正文只认 `\n` —— 不统一的话 `\r\n` 里的 `\r` 会被算进列数，单独的 `\r` 在编辑器里根本不换行。
   - 文件页：读入的三条路（本地工作树 / 缓存直出 / 回源）、冲突检测、重新加载都过一遍「认换行符 + 统一成 `\n`」；用户手动选过之后读入与重读都不再改它。三条提交路（单文件 PUT、批量 commitFiles、本地工作树）保存时按所选写回；批量里别的草稿按它自己旁挂的 `.eol` 写回。
   - 「更多」列表加「换行符」，副栏在编码旁边多一个单元显示当前是哪种（点它也能选）。手动选过的换行符跟着草稿旁挂的 `.eol` 留一份，恢复草稿时接着用；`.eol` 与 `.base` / `.remote` 一样不进待提交清单（成对判据 + 内容判据，孤儿旁挂也认得出来）。
   - 新增 5 个文案键（十份 `strings.xml` 与文案表）。
   - 钉子：新增 `EditorEolTest`（10 条）；`FileEditorWiringTest` +1、`FileEditorDraftTest` +1。
   已知边界：混用的换行符在保存时被统一成所选的那一种（弹窗里有说明）；老版本留下的草稿文件里可能带 `\r\n`，读回来时统一成 `\n`。

㉟ **文本编辑器：读入按字节 + 编码识别**（2026-12-25，versionCode 758）：
   `versionCode` 757 → 758。
   为什么：清单 §3.1 #4 的前半 —— 打开时猜错编码后能换一种重读（759）；前提是正文按**字节**读进来。
   改了什么：
   - `:editor` 新增 `EditorEncoding`（纯函数）：`guess` 按「BOM → 合法 UTF-8 → 探测器里置信度 ≥ 50 的首选 → UTF-8」的顺序挑；`decode` 按给定编码解码，坏字节换成 U+FFFD 不抛异常，开头的 BOM 去掉。NUL 字节占五分之一以上的先不当 UTF-8 —— 那是没带 BOM 的 UTF-16（恰好也是「合法 UTF-8」）。
   - 新增 `EditorEncodingDetector`：自己写的探测器（纯 JVM，单测能钉）。安卓框架里的 ICU `CharsetDetector` 用不了 —— 不在 SDK 的 `android.jar` 里，真机上方法标 `greylist-max-o`、字段标 `blacklist`，反射也调不到（2026-12-25 在一加 12 / Android 16 上核过）。办法是「先严格解码、再看像不像」：开头 16 KiB 每种编码先严格解码，解得出来的按常用字占比打分（中日韩多字节、西欧单字节、四种西里尔单字节、没带 BOM 的 UTF-16 各一套）。
   - 手动可选的编码从 11 种扩到 25 种：探测器认不出来的单字节编码（希腊文、阿拉伯文、希伯来文…那几种没法只靠结构区分）留着手动选。
   - 读入的三条路改成出字节：接口的 base64 走新的 `parseFileBytes`，工作树走新的 `readLocalFileBytes`；冲突检测与重新加载同样。副栏的编码不再是写死的 UTF-8，显示猜出来的那一种。统计的字节数也按这个编码算。
   - 响应里没有可解的正文（大文件接口只给 `download_url`、字段缺失）时：以前是空编辑器，现在有缓存就留缓存，没有就报「读不到」。
   - 钉子：新增 `EditorEncodingTest`（11 条）、`EditorEncodingDetectorTest`（12 条）、`LocalTreeTest` +1；`FileEditorWiringTest` 改判据 +2。
   已知边界：猜错编码时整篇乱码（759 提供手动换一种重读）；对中日韩几种编码的区分只是「最像」，置信度不够时退回 UTF-8；希腊文 / 阿拉伯文 / 希伯来文等单字节编码不自动识别。

㊱ **文本编辑器：指定编码重新加载**（2026-12-25，versionCode 759）：
   `versionCode` 758 → 759。
   为什么：清单 §3.1 #4 —— 探测器认错时整篇乱码，得能让用户换一种编码重读。
   改了什么：
   - 副栏的编码可点，「更多」列表多一项「编码」：弹窗里「自动识别（当前 X）」+ 手动可选的 25 种编码一行一个（限高自己滚）。
   - 选一种就以用户的为准，并**从来源重读**（走 756 的重新加载：本地读工作树、远端绕过缓存回源）—— 内存里的正文已经是按旧编码解过的，不重读换不了。新文件没处可重读、重读进行中不接；点的就是当前那一种只关弹窗。有没保存的改动先问（复用重新加载的确认框）。
   - 手动选过的编码跟着草稿旁挂的 `.enc` 留一份，恢复草稿时接着用；`.enc` 与 `.base` / `.remote` / `.eol` 一样不进待提交清单（成对判据 + 内容判据）。
   - 新增 3 个文案键（十份 strings.xml 与文案表）。钉子：`FileEditorWiringTest` +1、`FileEditorDraftTest` +1。
   已知边界：换编码会丢掉未保存的改动（确认框里写明）；手动选过之后读入与重读都不再猜。

㊲ **文本编辑器：指定保存的编码**（2026-12-25，versionCode 760）：
   `versionCode` 759 → 760。
   为什么：清单 §3.1 #5 —— 读入时认出的编码，保存时要原样写回去；否则打开一个 GBK 文件、随手改一个字，存下去就变成 UTF-8 了。
   改了什么：
   - `:editor` 的 `EditorEncoding` 加 `encode`：按给定编码出字节；存不下的字符（emoji 存进 GBK 之类）换成该编码的替换字节并数出来；源文件带 BOM 就还带。
   - 文件页三条提交路（单文件 PUT、批量 commitFiles、本地工作树）都先出字节再提交；批量里别的草稿按它自己旁挂的 `.enc` 存。
   - 远端两条路加了 Rust 桥入口 `put_contents_b64` / `commit_files_b64`（正文已经是 base64；GBK 之类的字节塞不进 JNI 字符串）。纯 UTF-8 且不带 BOM 的正文仍走原来的字符串入口。**本机编的 debug 包带的还是旧 `.so`**：走 base64 时会拿到「内核还不能按所选编码保存」的提示，不崩；要真机验证非 UTF-8 的远端保存，得用 CI 重新编出内核的包。
   - 有字符在所选编码里存不下时先弹确认（「N 个字符在 GBK 里存不下，保存后会变成问号」），点了「仍然保存」才继续。
   - 新增 4 个文案键（十份 strings.xml 与文案表）。钉子：`EditorEncodingTest` +4、`FileEditorWiringTest` 改判据 +1。
   已知边界：BOM 只在 UTF-8 / UTF-16LE / UTF-16BE 下补，其余编码一律不补；远端保存依赖新内核（见上）。

㊳ **文本编辑器：设置页骨架与落盘**（2026-12-25，versionCode 761）：
   `versionCode` 760 → 761。
   为什么：清单 §3.7 的 M2 各项（字体大小、行距、行号、缩进参考线、不断词、快捷功能栏开关）要有个地方放；入口在文件页「更多」列表。
   改了什么：
   - 新增 `EditorSettings` + `EditorSettingsStore`：落盘在 `ui_settings` 的 `editor_settings`（一段带 `schema` 的 JSON）；读失败、schema 不认识、字段越界都回落默认；改动后进程级修订号 +1（同 `CommitModeStore`）。
   - 新增编辑器设置页（文件页的决策页之一，返回键先关它）：四个分组（字体与排版 / 辅助显示 / 工具与手势 / 语法与补全）、六项设置与带锁的「语法文件管理」占位。**这一单只搭骨架**：各行的控件都在、但都置灰，762–765 逐项接上。
   - 新增 13 个文案键（十份 strings.xml 与文案表）。钉子：新增 `EditorSettingsTest`（5 条）、`FileEditorWiringTest` +1。
   已知边界：缩进参考线默认关（Branchbase 现状不画，改观感的事不默认替用户做）；字体档位 M2 不做（§5.1）。

㊴ **文本编辑器：字体大小、行距、显示行号**（2026-12-25，versionCode 762）：
   `versionCode` 761 → 762。
   为什么：清单 §3.7 的 M2 三项；设置页里对应的三行接上。
   改了什么：
   - `:editor` 新增 `EditorTypography`（纯函数）：「字体大小」说的是代码排版的字号（sp，10–24，默认 12 = 现状），纯文本排版按 14 : 12 跟着变；「自定义行距」是倍数（1–2，1 = 排版自带：代码 1.15、纯文本 1.35）；「显示行号」只对代码排版生效（纯文本本来就没有行号）。
   - `BranchbaseCodeEditor` 加三个可选参数（不传 = 现状），文件页按设置修订号重读并传进去；设置页三行启用：字号与行距是滑杆（松手才落盘），行号是开关。
   - 钉子：新增 `EditorTypographyTest`（6 条）、`FileEditorWiringTest` +1。
   已知边界：行号关掉后行号栏整条不画（宽度归零）；纯文本排版不画行号，开关对它无效。

㊵ **文本编辑器：显示缩进参考线**（2026-12-25，versionCode 763）：
   `versionCode` 762 → 763。
   为什么：清单 §3.7「显示缩进参考线」—— 用竖线标示文本的缩进层级。
   改了什么：
   - `:editor`：每一排按它的缩进宽度、每级缩进（四个空格宽）画一条竖线；逻辑行的第一拍量到第一个非空白字符，自动换行折出来的续拍量它自己的起点；每拍的级数有缓存（746 的教训：长行上每帧重算会卡）。不换行档跟着横向滚动走。开关只决定画不画，不动排版。
   - 配色加一项 `indentGuide`（浅色 `#E3E4E8`、深色 `#30363D`）；`BranchbaseCodeEditor` 加 `indentGuides` 参数（默认关）；设置页对应那一行启用。
   - 钉子：`EditorPaletteTest` +1、`FileEditorWiringTest` +1。
   已知边界：默认关（Branchbase 现状不画）；一级按四个空格算，正文里原有的制表符若不是四的倍数，参考线不会正好落在制表位上；从右往左的段落不画在正确的位置上。

㊵ **文本编辑器：自动换行不断词 —— 核过 AOSP，不用做**（2026-12-25，versionCode 764）：
   `versionCode` 763 → 764。
   为什么：清单 §3.7 有一项「自动换行不断词」，排期时写着先对 AOSP 核能不能做。
   核到了什么（`android16-release`）：
   - `EditText` 默认就是 `BREAK_STRATEGY_SIMPLE` + `HYPHENATION_FREQUENCY_NONE`（`TextView.java` 的注释：默认这样是免得编辑时文字「跳舞」）。
   - 这个策略走 minikin 的贪心折行：行宽放不下时先按词边界断（`GreedyLineBreaker::processLineBreak` → `tryLineBreakWithWordBreak`），词放不下才退到按字素断；只有「一个词比整行还宽」时才会从中间切开。
   - 框架没有「按字符折行」的公开开关 —— 参考应用里「关掉它、单词被切断」的那种形态在安卓上做不到（`HIGH_QUALITY` / `BALANCED` 是整段优化与连字符，不是按字符断；正文含制表符时还会退回贪心折行）。
   改了什么：只改文档（清单 §3.7、§5.1 与本节），不加设置项 —— 现在的行为已经是「开」。
   已知边界：比整行还宽的词（长网址、长标识符）仍会从中间切开，这是框架行为；要连这种词也不切，得自己排版，不在 M2 里。

㊶ **文本编辑器：快捷功能栏开关与语法文件管理占位**（2026-12-25，versionCode 765）：
   `versionCode` 764 → 765。
   为什么：清单 §3.7 的「快捷功能栏」开关（M2）与「语法文件管理」带锁占位（2026-12-24 裁决）。
   改了什么：
   - 设置页「快捷功能栏」开关启用：关掉后文件页不画底部符号栏（Markdown 预览本来就不画）；默认开。
   - 「语法文件管理」这一行点了只提示「暂未开放」—— 按裁决短期内不允许用户导入自己的语法规则。
   - 钉子：`FileEditorWiringTest` +1。
   已知边界：关掉符号栏只是不画，不动任何设置；语法高亮引擎排在 M2 之后另立一批（§5.1），届时这一行再接。

㊷ **文本编辑器高亮引擎：选型与排期**（2026-12-25，versionCode 766，用户裁决「java.util.regex（推荐）」「原样恢复旧的三枚开关 + 24 语种」「引（推荐）」）：
   `versionCode` 765 → 766。
   为什么：高亮引擎排在 M2 之后另立一批（§5.1），「语法选择」也挪到这一单；开工前先定引擎走哪条路。
   选型取证（详见清单 §5.2）：
   - tm4e 跑不通：Maven Central 上最新的官方包 0.14.1 有 15 个核心类用 `java.lang.System$Logger`，安卓没有这个类（AOSP 到 android16 与 main 都没有；本机 ART `core-oj` dex 里引用数 0）。
   - joni 有两处硬伤：Ruby 一条后顾编不过；TOML 一条正则在普通行上要搜几秒到几十秒。
   - 自写分词器 + `java.util.regex` 可行：6790 条正则原样 290 条编不过；翻译层之外还要把 `\w \d \s \b` 写死成 ASCII（安卓的 ICU 默认按 Unicode）。
   - 速度（真机，同一套扁平扫描）：joni 比 ICU 快 3–10 倍，ICU 每行 0.05–1.4 毫秒。
   改了什么：清单加 §5.2（选型结论、取证数字、766 起的排期表、三条裁决）。
   裁决三条：设置项原样恢复 603 的三枚开关 + 24 语种勾选（放回「Git 行为管理」页）；单测引 joni 做翻译层的对照（不进 APK）；正则引擎留接缝，太慢再换 joni。
   已知边界：译文在真机 ICU 上还有 174 条报 `Syntax error in regexp pattern`，原因没查（取例子的探针被拒），留给 768。

㊸ **文本编辑器高亮引擎 · 语法加载与规则模型**（2026-12-25，versionCode 767）：
   `versionCode` 766 → 767。
   为什么：高亮引擎这一批的第一单（清单 §5.2）—— 24 个语法文件要先原样搬进内存，分词器才有东西可编译。
   改了什么：
   - `:editor` 新增 `EditorGrammar.kt`：`EditorRule` 五种形态（`match` / begin-end / begin-while / `include` / 只装子规则的容器）、`EditorCapture`（捕获里挂的子规则）、`EditorGrammar`（顶层 `patterns` / `repository` / `injections`）与 `EditorGrammarLoader.parse`（`org.json`）。正则与 `include` 引用串原样留着，不做解释。
   - 三处边界按 TextMate 的惯例处理：`begin` 没有 `end` 也没有 `while`（XML 注释里那一条）记成「永远不结束」；仓库项可以叫 `include`（C++ 的 `#include` 指令那条规则）；仓库项里再套一层 `repository`（HTML 的 math / svg、Ruby 的 method_parameters）不加载。
   - 钉子：新增 `EditorGrammarTest`（11 条）：24 个语法的 `scopeName`、每个语法七类规则的条数（2968 条 `match`、1788 条 begin-end、90 条 begin-while、5491 条 `include`、569 个容器、8835 处捕获、1266 处挂子规则的捕获）、`include` 的形态统计、12 处悬空的 `#` 引用、50 个引用了但清单里没带的 scope。
   - `:editor` 的单测加 `org.json`（主源集由 android.jar 提供，JVM 单测里是空壳）。
   已知边界：HTML 的 `injections` 解析出来但这批不用；套在仓库项里的那层 `repository` 不加载，所以 Ruby 的 `#parens` / `#braces` / `#brackets` / `#params`、HTML 的 `#tags` 等 12 处引用悬空。

㊹ **文本编辑器高亮引擎 · 正则翻译层**（2026-12-25，versionCode 768）：
   `versionCode` 767 → 768。
   为什么：767 把 24 个语法原样搬进了内存，分词器要用的正则是 Oniguruma 写法，`java.util.regex`（安卓底下是 ICU、单测里是 JDK）直接吃会编不过或静默变义，得有一层翻译。
   改了什么：
   - `:editor` 新增 `EditorRegexTranslator.kt`：把 Oniguruma 写法翻成 JDK 与 ICU 都认、语义与 Oniguruma 一致的文本 —— `\w` `\d` `\s` `\b` 与 POSIX 类换成显式的 Unicode 属性、命名组换数字、子表达式调用就地展开（递归 5 层封顶）、x 模式自己展开、锚点按「首行 / `\G` 成立 / `\G` 不成立」出变体（式首后顾里带 `\G` 的多一份「只在起点求值」）、负向前瞻里的组报「没参与」、后顾长度无上限的整条不认。
   - `:editor` 新增 `EditorRegexEngine.kt`：编译与匹配的接缝（`EditorRegexEngine` / `JavaUtilRegexEngine` / `EditorRegex`），`end` / `while` 的 `\N` 运行时填捕获文本。
   - 钉子：新增 `EditorRegexTranslatorTest`（26 条写法与匹配）、`EditorRegexGrammarTest`（翻译失败清单、全部变体在 JDK 编译、译文里没有 ICU 不认的写法、统计数字）、`EditorRegexDiffTest`（与 joni 在 24 个语种的样本行上逐条对照）；样本夹具 `EditorRegexFixtures` 与 `src/test/resources/highlight-samples` 12 个手写片段。
   - 单测引 joni 2.2.6 与 jcodings 1.0.63（只进测试类路径，不进 APK）。
   实测：6723 条正则（去重 3188）里 1 条翻不出来（Ruby 的后顾长度无上限，Oniguruma 自己也不认）；用到的变体在 JDK 21 上编译 0 失败；与 joni 对照 383970 次搜索 0 处不一致（joni 编不过而跳过 15 条）；与本机 Oniguruma 6.9.10 一次性对照 385761 次搜索，3 处不一致都出在同一条 TOML 正则的同一行上（Oniguruma 在那一处撞了回溯上限、整次搜索报 -17）。
   已知边界：真机 ICU 的编译与结果核对这一单没做成（`priv` 探针当时没获允许），留给 771 的「高亮自检」；ICU4J 不带正则引擎，JVM 单测里没有 ICU。

㊺ **文本编辑器高亮引擎 · 扫描器与行分词器**（2026-12-25，versionCode 769）：
   `versionCode` 768 → 769。
   为什么：767、768 把语法和正则备齐了，还差把它们跑起来的那一层 —— 一行文本 + 上一行留下的状态 → 这一行的 token + 留给下一行的状态。
   改了什么：
   - `:editor` 新增 `EditorSyntax.kt`：语法编译层 —— `include` 展开（`#仓库项` / 容器 / `$self` / `$base` / 别的语法，环截断）、规则名与捕获名里的 `$N` / `${N:/downcase}` / `${N:/upcase}`、规则列表惰性展开。
   - `:editor` 新增 `EditorTokenizer.kt`：行分词器 —— 每步在当前层的候选里找最靠左的匹配（一格一格往右试，与逐条搜一遍再比等价）、begin-end 压层弹层与 `contentName`、捕获（嵌套、未参与、挂子规则）、`applyEndPatternLast`、行尾按「行文本 + 一个换行」匹配、零长度规则的处理、单行步数上限 4096。
   - `\G` 的锚点按对照基准定：锚点跟着 begin 匹配走（begin 命中后是它的结束处）；行首一般没有锚点，上一行的 begin 匹配把行尾的换行也吃掉时锚点落在行首；`end` 弹层后回到被弹掉的那一层压栈时的锚点；`match` 规则命中后锚点不动；栈帧里记的锚点只在压栈的那一行算数。
   - `EditorRegexEngine.kt`：加 `matchHere`（只在某一格上试一次）与无锁的编译结果读取。
   - 钉子：新增 `EditorTokenizerTest`（25 条）：手写小语法逐条钉语义，24 个语种查 token 首尾相接、铺满整行，12 份手写样本钉 token 条数。
   实测：与对照基准（tm4e 0.14.1 + joni 2.2.6，JVM 上）逐行逐 token 比对 24 份样本 20714 行：20 个语种完全一致；C# 差 2 行、Markdown 差 2663 行，都是 `while` 规则还没接入（770）；Shell 差 7 行（基准在「零长度压层又零长度弹层」时把这层留到下一行，这里按 TextMate 的规矩弹掉）；XML 差 1 行（基准在非 BMP 字符后的偏移口径不同）；Ruby 的基准自身报错、没有对照。JVM 上热分词合计 257 µs/行。
   已知边界：`while` 规则这一版不当候选（770）；`injections` 不实现；捕获里打开的 begin-end 不跨行；真机 ICU 的核对留给 771。

㊻ **文本编辑器高亮引擎 · while 规则与 end / while 的反向引用**（2026-12-25，versionCode 770）：
   `versionCode` 769 → 770。
   为什么：769 的分词器把 begin-while 规则整个跳过了 —— C# 的 `///` 文档注释、Markdown 的列表与引用、Ruby 的 15 条都是这种写法，这些语种的高亮缺一大块。
   改了什么：
   - `:editor` 的 `EditorTokenizer.kt` 接入 begin-while：命中 `begin` 照样压层（这一层没有 `end`）；每行开头把还开着的 while 层从外到里各拿 `while` 问一次（从当前位置往后搜），中了就按该层的作用域出 token（`whileCaptures` 照常叠）、位置挪到匹配结束处，不中就这一层连同它里面的层一起退出来，剩下的行从它的外一层接着扫。
   - `while` 里的 `\N` 与 `end` 一样，运行时换成 begin 那次匹配捕获到的文本（`end` 的反向引用在 769 已随分词器做好，这一单把同一套用到 `while` 上）。
   - 钉子：`EditorTokenizerTest` 加 5 条 while 的用例（25 → 30 条）；C# 样本的 token 条数 235 → 251。
   实测：与对照基准逐行逐 token 比对 24 份样本 20714 行：21 个语种完全一致（C# 由差 2 行、Markdown 由差 2663 行变为全对）；Shell 差 7 行、XML 差 1 行是 769 已记下的口径差；Ruby 的基准自身报错（joni 编不过它的一条后顾）、没有对照。JVM 上热分词合计 118 µs/行（Markdown 由 1047 降到 105 µs/行）。
   已知边界：`injections` 不实现；捕获里打开的 begin-end / begin-while 到捕获结束为止，不跨行；真机 ICU 的核对留给 771。

㊼ **文本编辑器高亮引擎 · 高亮自检入口与包 D**（2026-12-26，versionCode 771）：
   `versionCode` 770 → 771。
   为什么：768 的翻译层只在 JDK 上编过，769 / 770 的分词器只在 JVM 上对过；安卓底下的 `java.util.regex` 是 ICU —— 译文编不编得过、分出来的 token 对不对、每行多慢，都得在真机上量。
   改了什么：
   - `:editor` 的调试源集新增 `EditorSelfCheck.kt`：把 24 个语种在这台设备的正则引擎上跑一遍 —— 分词器用得到的每条正则、每份译文都编一遍（`end` / `while` 的占位符先填一个占位值），样本冷一遍、热一遍量每行耗时，每行 token 算一个摘要与 JVM 上录下来的期望逐行比对；出报告。
   - 调试资产 `editor/src/debug/assets/textmate/`：24 份样本（12 份沿用单测里的手写片段，另写 12 份）与期望摘要 `selfcheck-expected.txt`；只在调试变体里，正式包不带。
   - 壳的调试源集新增 `HighlightSelfCheckSection.kt`：编辑器设置页「语法与补全」里多一行「高亮自检」，点进去整页跑一遍并显示报告（可复制、可重跑）；主源集只留一个接口与按类名取实现的 `rememberDebugOnlyEditorSection`，正式包取不到、那一行不存在。
   - 钉子：`EditorSelfCheckTest`（3 条，只进 `testDebugUnitTest`）：24 个语种都跑完、只有 Ruby 那一条后顾翻不出来、逐行摘要与期望文件一致。
   实测：JVM 上分词器用得到的正则 18081 条（跨语种重复计）、译文 20008 份全部编得过，2 条翻不出来（Ruby 的后顾长度无上限，Markdown 内嵌的 Ruby 规则里还有一份同样的）；608 行样本的逐行摘要与期望一致。真机（ICU）上的结果要装包后看报告。
   已知边界：自检只在调试包里；报告文案是写死在调试源集里的中文，没有进字符串资源。

㊽ **文本编辑器高亮引擎 · 真机 ICU 上编不过的 24 份译文**（2026-12-26，versionCode 772）：
   `versionCode` 771 → 772。
   为什么：771 的包 D 在真机上跑「高亮自检」，20008 份译文里有 24 份编不过（ICU 报语法错），连带 C# 3 行、Markdown 1 行的 token 与 JVM 上录的期望对不上。
   24 份全是同一处：翻译层「永不匹配」的占位 `(?!)` 后面跟着量词 —— ICU 不许零宽断言带量词（`(?!)?`、`(?!)*+` 一律是语法错），JDK 肯编，所以 768 的单测没拦住。
   改了什么：
   - `EditorRegexTranslator.kt`：四处「永不匹配」的占位（递归调用封顶、不成立的 `\A` 与 `\G`、负向前瞻里的组）从 `(?!)` 换成 `[^\s\S]` ——
     哪个字符都不匹配的字符类，带任何量词在 ICU / JDK / joni / Oniguruma 上都合法，语义一样（下限为 0 的量词匹配空，其余永远匹配不上）。
   - 钉子：`EditorRegexTranslatorTest` 26 → 27 条（新的一条钉住占位后面带 `?` / `*` / `+` 时的译文与匹配结果）；
     `EditorRegexGrammarTest` 的静态守卫加一条「零宽断言带量词」（把占位换回 `(?!)` 这条会红），`统计` 的最长译文 31728 → 31737。
   实测：本机 ICU 79 探针把 20008 份译文逐条编一遍：改前 24 份失败（与真机同一批），改后 0 份失败；改前改后的译文逐条比对，1717 份有差别，全部只是 `(?!)` 换成 `[^\s\S]`。
   JVM 上快速回路 62 条全绿（与 joni 对照 383970 次搜索 0 处不一致），608 行样本的逐行摘要不变。真机上是否全对，看修一版的自检报告。
   已知边界：2 条翻不出来的（Ruby 的后顾长度无上限）不变；真机每行耗时（冷 7069 / 热 1961 µs）留给「增量与后台」那一单。

㊾ **文本编辑器高亮引擎 · 主题映射与 token 上屏**（2026-12-26，versionCode 773）：
   `versionCode` 772 → 773。
   为什么：772 之后内核（语法 → 译文 → 分词）在真机上逐行对过了，但用户还看不到颜色 —— 这一单把 token 画到编辑器上。
   改了什么：
   - `:editor` 新增 `EditorTheme.kt`：603 的十二条规则与五种令牌色原样搬回（颜色由调用方从 `CodeSyntax` 给，明暗两套跟着主题走）。
     一段 token 的作用域栈 → 前景色 / 粗斜体：最里层有规则命中的作用域说了算，越具体越优先，一样具体时后写的赢。
   - `:editor` 新增 `EditorHighlightSession.kt`：行索引 + 行末状态缓存 + 窗口 token 缓存。正文变了只从改动所在的行起重算；
     算到某一行发现它的行末状态与改动前对应那一行的状态「是同一个」就停（打字通常只重算这一行）。
     一次最多算 6 毫秒，没算完排一次续算：跳进大文件时颜色慢慢补上，主线程不卡死。
   - `:editor` 新增 `EditorSyntaxCache.kt`：按语种在后台线程加载语法（连它 `include` 的那几个一起读进同一个注册表），最近 6 份；
     加载失败只把该语种记成不可用，不弹提示、不崩。
   - `BranchbaseEditorView`：给可见行附近（上下各多半屏）的行挂 `ForegroundColorSpan` / `StyleSpan`，滚出去就摘；
     文本变化时已挂的 span 按行号跟着增删的行平移；只换颜色不重新加载；分词出任何错退回无高亮。
   - `BranchbaseCodeEditor` 新增 `highlightLanguage` / `highlightColors` 两个参数；文件页在代码视图里按扩展名传语种（`EditorLanguage.forPath`），
     五种令牌色取自 `CodeSyntax`。
   - 钉子：`EditorThemeTest`（8 条）、`EditorHighlightSessionTest`（10 条，含 400 轮随机改动后与从头逐行分词逐段比对、真实 Kotlin 语法冒烟）、
     `EditorHighlightWiringTest`（5 条，源码级）；`EditorSearchWiringTest` 的源码钉子跟着 `onContentInvalidated` 那一行更新，`FileEditorWiringTest` 加 1 条。
   实测：`:editor` 363 条、`:app` 1935 条单测全绿（1 条 skipped 是原有的）。真机上颜色的样子要装包看。
   已知边界：设置项（三枚开关 + 24 语种勾选）在 780，这一版认得出语种就高亮；分词还在主线程、一次 6 毫秒 ——
   快速滚动大文件时颜色会晚几帧补上，后台化与预取在 779；纯文本视图与 Markdown 预览不高亮；`injections` 不实现（清单 §5.2）。

㊿ **文本编辑器高亮引擎 · 拖动时把光标锁住**（2026-12-26，versionCode 774）：
   `versionCode` 773 → 774。
   为什么：773 的包在真机上，手指在编辑器里拖着滚内容，光标会跟着跑到别处去 —— 录屏里三次都落在视口底部那一行的行尾
   （第 98 行行首 → 第 96 行行尾 → 第 88 行行尾 → 第 82 行行尾），外层「横向滚动条跟着光标走」再把整篇正文往右带偏。
   框架里把光标带走的是哪一条路随系统版本与厂商实现而变（这台机器上「任意位置拖动光标」是系统默认开着的），
   读源码没能把落点对上，所以不去猜它，只守一条规矩：手指拖动只滚内容，光标一步不动。
   改了什么：
   - `:editor` 新增 `EditorDragGuard.kt`（纯状态机，不碰 Android 运行时）：按下记起点与当时的光标；手指离起点超过触摸容差就上锁，
     之后的挪动返回跟手位移、由输入框自己滚；抬手或手势被收走时，光标要是被动过就给出上锁时的位置。
     长按、双击拖出来的选区（按下之后才有、或变过）不上锁；鼠标、触控笔、按住 Shift 也不上锁。
   - `CodeEditText.onTouchEvent`：挪动先问光标锁，上锁后自己 `scrollTo(0, …)`（只动纵向，横向仍归外层），刚上锁那一下
     `cancelLongPress()`（取消长按，同时让框架在抬手时不再把光标挪到手指处）；抬手 / 取消时把被带跑的光标摆回去，再让框架收尾。
   - 钉子：`EditorDragGuardTest`（19 条）、`EditorDragGuardWiringTest`（3 条，源码级）。
   实测：`:editor` 385 条、`:app` 1935 条单测全绿（1 条 skipped 是原有的）。真机复验装包看。
   已知边界：光标锁只管手指拖动；点按挪光标、长按选词、选区手柄、输入法全是框架自带的行为，没动。

51 **文本编辑器高亮引擎 · 光标锁真机复验：抬手摆回挪到框架收尾之后，触摸 / 选区诊断进调试包**（2026-12-27，versionCode 775）：
   `versionCode` 774 → 775。
   为什么：774 的包在真机上没守住 —— 用户的 15 秒录屏里光标跳了 4 次（47:1 → 57:1 → 66:1 → 73:1 → 64:96），四次都在手指抬起的瞬间；
   7 次拖动里只有「抬手那一刻光标所在行不在视口里」的 4 次跳了，在视口里的 3 次一次没跳。落点不是手指位置：前三次落在顶上第 2 排的行首
   （光标按下时所在的那一排，按抬手时的滚动位置换算），最后一次落在底下倒数第 2 排那一行的行尾，随后正文被横向带偏、行号压在正文上。
   按 AOSP android16 源码核对：上锁那一下的 `cancelLongPress()` 会置 `mEditor.mIgnoreActionUpEvent`，框架抬手时不走
   `Editor.onTouchUpEvent` —— 774 注释里「让抬手不再挪光标」是对的，那条路可以排除；落点位置与框架 `bringPointIntoView`
   （把视口外的光标行拉到离边缘半排处）吻合。谁改的选区没定位（厂商框架或输入法），所以真机取证优先。
   改了什么：
   - `CodeEditText.onTouchEvent`：抬手 / 取消时**先让框架收尾，再**把被带跑的光标摆回上锁时的位置（774 是先摆回再收尾 ——
     框架要是在抬手那一下里挪了光标，排在它前面的摆回会被盖掉）。
   - `:editor` 新增 `EditorProbe.kt`（主源集）：触摸 / 选区 / 滚动 / 预绘制四个口子，按类名反射取调试实现（正式包恒为空操作），
     外加纯函数的日志排版；调试源集新增 `DebugEditorProbe.kt`：后台线程把每次触摸、每次选区变化（带调用栈）、抬手后 600 毫秒内的
     每次滚动与预绘制（带调用栈）落到 `<外部 files 目录>/editor-probe/touch.log`。
   - 钉子：`EditorDragGuardWiringTest` 3 → 4 条（先收尾再摆回、诊断接线，源码级），新增 `EditorProbeFormatTest`（5 条）。
   实测：`:editor` 391 条、`:app` 1935 条（standard）/ 1935 条（onnx）单测全绿（1 条 skipped 是原有的）。真机复验装包看。
   已知边界：诊断只在调试包里；这一版是不是根因修复要看真机日志 —— 日志里若还有选区变化，调用栈会写明是谁。

52 **文本编辑器高亮引擎 · 渲染层级：外层绘制裁到自身边界 —— 黄条、行号、折行箭头不再画到副栏与顶栏上**（2026-12-27，versionCode 776）：
   `versionCode` 775 → 776。
   为什么：775 的真机录屏（57.4 秒）里用户报「渲染层级逻辑好像有问题」。逐帧量过：当前行黄条整条画在编辑器顶边之上 705 帧
   （18.2%，按真实时间 6.1 秒），其中两段一直画到屏幕最顶端；第一排滚掉一半时行号与折行箭头压在副栏那一排（两位数行号至少 220 帧）。
   根因：编辑器由 Compose 的 `AndroidView` 托管，Compose 不按视图边界裁剪，编辑器又是 `Column` 里最后一个孩子（画在顶栏、副栏之上）；
   外层自己的绘制按「排版坐标 − scrollY」算、没夹紧到视口（`drawCurrentLine`、行号、折行箭头、缩进参考线四处）。正文没事，外层 `ViewGroup` 把输入框裁住了。
   改了什么：`BranchbaseEditorView.draw` 覆写：整层绘制前 `canvas.clipRect(0, 0, width, height)`、画完恢复 —— 一处管住四处。
   钉子：新增 `EditorDrawClipWiringTest`（2 条，源码级）。
   实测：`:editor` 393 条、`:app` 1935 条（standard）/ 1935 条（onnx）单测全绿（1 条 skipped 是原有的）。真机复验装包看。
   已知边界：只管本层自己的绘制；甩动时黄条与行号比正文晚一帧（外层读 `scrollY` 早于输入框的 `computeScroll`）在 778 修。

53 **文本编辑器高亮引擎 · 光标跳的根因：上锁的拖动抬手时不让框架挪光标**（2026-12-27，versionCode 777）：
   `versionCode` 776 → 777。
   为什么：775 的诊断日志查实了 774 复验失败的根因 —— 抬手时挪光标的是 **AOSP 自带**的 `ArrowKeyMovementMethod.onTouchEvent`
   的 `ACTION_UP` 分支：只要这一下手势里滚动过，就调 `TextView.moveCursorToVisibleOffset()`，把光标挪到「视口里看得见的偏移」
   （视口顶往下第 2 排 / 底往上倒数第 2 排，与 774 录屏的落点吻合）。775「框架收尾后再摆回」包住了（16 次抬手都是框架挪走、
   1 毫秒后摆回），但摆回触发框架的 `bringPointIntoView` 把视口滚回去（日志 `scroll 833→369`）、甩动又滚回来，
   抬手那一帧黄条与行号错位（775 录屏 20.48 秒、26.69 秒各一次）。
   改了什么：`:editor` 新增 `DragAwareMovementMethod`（`ArrowKeyMovementMethod` 的子类，同在 `CodeEditText.kt`）：
   `CodeEditText` 在把上锁过的拖动的抬手交给框架之前置 `suppressFrameworkCaretMove`，它就把这一下当作「手势被收走」
   递给框架，不走框架那个挪光标的分支；点按、长按、选区拖动照旧。775 的「摆回」留着当兜底。
   钉子：`EditorDragGuardWiringTest` 4 → 5 条（源码级）。
   实测：`:editor` 394 条、`:app` 1935 条（standard）/ 1935 条（onnx）单测全绿（1 条 skipped 是原有的）。真机复验装包看。
   已知边界：只拦上锁的拖动；鼠标、触控笔、按住 Shift、长按与双击拖出来的选区仍归框架。

54 **文本编辑器高亮引擎 · 甩动时黄条与行号不再比正文晚一帧**（2026-12-27，versionCode 778）：
   `versionCode` 777 → 778。
   为什么：甩动由输入框的 `OverScroller` 推进，`computeScroll()` 是在父层画完自己之后、画孩子时才被调到的；
   外层 `onDraw` 先读 `editText.scrollY`，读到的是上一帧的位置，于是甩动时黄条、行号、缩进参考线比正文晚一帧
   （774 真机录屏：甩动时差 2–6 排；775 的日志调用栈证实滚动发生在 `CodeEditText.computeScroll ← View.updateDisplayListIfDirty ← … ← BranchbaseEditorView.dispatchDraw`）。
   改了什么：`BranchbaseEditorView.onDraw` 开头先调一次 `editText.computeScroll()` 再读 `scrollY`。滚动条按时间算位置，
   同一帧里推两次不会多走；手指拖着滚（直接 `scrollTo`）不受影响。
   钉子：新增 `EditorFlingSyncWiringTest`（2 条，源码级）。
   实测：`:editor` 396 条、`:app` 1935 条（standard）/ 1935 条（onnx）单测全绿（1 条 skipped 是原有的）。真机复验装包看。
   已知边界：横向甩动时缩进参考线的 x 仍可能晚一帧（横向滚动容器自己的 `computeScroll` 同样排在后面），这次没动、也没在真机上验过。

55 **文本编辑器高亮引擎 · 滚离光标之后不跟着光标回去 —— 甩动停下不再弹回第一行**（2026-12-27，versionCode 779）：
   `versionCode` 778 → 779。
   为什么：778 的包真机复验（用户手动安装；9.9 秒录屏 + 调试包日志）：光标没再跳，但手指拖着滚下去、抬手甩动，
   甩动停下约半秒后整篇弹回第一行（光标所在那一行）并停在那里，录屏里三次甩动都是这样。
   日志里 9 次 `scroll …→0` 的调用栈全是 `TextView.onPreDraw → bringPointIntoView`（框架把视口外的光标滚进视口）：
   6 次紧跟着抬手（3 毫秒内，约 50 毫秒后被甩动的 `computeScroll` 带回），另 3 次在抬手后 0.2–0.5 秒（甩动途中或刚停下）。
   弹回第一行的那几次落在抬手后 600 毫秒的记录窗口之外，调用栈没记到；画面上出现在甩动停下后 0.4–0.8 秒。
   根因：774 的光标锁让光标一直停在第一行，框架却每次预绘制 / 布局都试着把光标滚进视口，两条规矩打架。
   改了什么：`:editor` 的 `CodeEditText` 加一道闸门 `caretFollowOpen`：手指拖动上锁的那一刻关掉 —— 预绘制里框架那一步整步跳过、
   布局里框架补的那一下按回原位；光标或文本一变（点按、输入、撤销、跳到某一行）重新打开。上锁拖动期间框架自己挪的光标、
   抬手把它摆回去的那一下都不算「光标动了」。三个字段都是基本类型（父类构造期间回调就会碰到）。
   探针（只在调试包）：预绘制记录带 `skipped=1`；框架「把光标滚进视口」造成的滚动不管什么时候都记；抬头带版本号。
   钉子：新增 `EditorCaretFollowWiringTest`（7 条，源码级）；`EditorDragGuardWiringTest` / `EditorProbeFormatTest` 跟着新形状改。
   实测：`:editor` 403 条、`:app` 1935 条（standard）/ 1935 条（onnx）单测全绿（1 条 skipped 是原有的）。真机复验装包看。
   已知边界：闸门只在「手指拖动上锁」之后关；鼠标、触控笔、按住 Shift、长按与双击拖出来的选区仍归框架。

56 **文本编辑器高亮引擎 · 分词挪到后台线程 —— 增量与后台（取消、看门狗、预取）**（2026-12-27，versionCode 780）：
   `versionCode` 779 → 780。
   为什么：773 上屏时把分词留在主线程上「一次 6 毫秒、没算完隔 24 毫秒续算」，是为了不卡界面；真机实测冷 5613 / 热 1733 µs/行，
   一屏 60 行就是 0.1–0.3 秒主线程时间，大文件滚动时颜色晚几帧。清单 §5.2 这一单排的是「增量与后台」：状态栈缓存与
   「改动后重算到收敛」773 已随会话做好，缺的是后台化、取消、挂死看门狗与预取。
   改了什么：
   - `:editor` 新增 `EditorHighlightWorker`（纯计算）：一批行交给它逐行分词，带三样东西 —— 时间片（一片最多 12 毫秒）、
     每行之前问一次「取消了吗」、每行之前打一次心跳。
   - `EditorHighlightSession` 改成「只管账」：主线程攒批（`nextBatch`）、并回结果（`integrate`）、随时给出算好的窗口（`window`），
     分词器不再由它持有。行索引、状态缓存、收敛判定、token 缓存照旧；改动之后的第一批只带改动那一行（一行就收敛时不白算）。
   - `BranchbaseEditorView` 加一条分词线程：一次只飞一批；换语种、文本变了、释放时把 generation 加一，后台下一行之前就收手、
     算回来的过期结果不并进会话；看门狗每秒看一眼心跳，停 5 秒（卡在某条正则里出不来）就整页退回无高亮；
     预取：挂 span 的范围（可见行上下各半屏）之外再多算 120 行的 token，滚过去时颜色已经备好。
   钉子：`EditorHighlightSessionTest` 改成走「攒批 → 后台算 → 并回」这条路（+3 条：批的大小、改动后第一批、token 被清掉后按现成状态重算），
   新增 `EditorHighlightWorkerTest`（3 条：与逐行分词一致、时间片、取消）；`EditorHighlightWiringTest` 5 → 9 条（后台分词、取消、看门狗、预取）。
   实测：`:editor` 413 条、`:app` 1935 条（standard）/ 1935 条（onnx）单测全绿（1 条 skipped 是原有的）。真机复验装包看。
   已知边界：卡死的那条后台线程停不下来（正则匹配不看中断），看门狗只能不再给它派活、整页退回无高亮；
   改动那一行的颜色要等后台一批回来才更新（打字时晚一两帧）；这一单没动主线程上的攒批与挂 span。

57 **自述文件加一节「已知未修问题（临时记录）」：编辑器副栏行高与行列读数**（2026-12-27，versionCode 781）：
   `versionCode` 780 → 781。
   为什么：用户 2026-12-27 报告了两个还没修的问题 —— 文件页副栏那一行的行高要砍掉一半；副栏的「行」「列」数据不准 ——
   要求先记在自述文件里、单独开一章节，修掉一条就删一条。
   改了什么：`README.zh.md` 在「先看这一条」之后新增「🐞 已知未修问题（临时记录）」一节（英文 `README.md` 同步一节），
   两条各写现象、位置与一条未查实的线索，不写修法。
   没做的：两个问题都还没修；「行列数据不准」具体是哪种情况用户还没说清，线索（预览态下副栏仍显示隐藏编辑框的光标位置）来自读代码，没在真机上验过。

58 **文本编辑器高亮引擎 · 设置项 —— 三枚开关与 24 语种勾选按新内核接回**（2026-12-27，versionCode 782）：
   `versionCode` 781 → 782。
   为什么：高亮引擎（766–780）没有地方关，失败了也不告诉调用方；用户 2026-12-27 裁决「三枚开关按新内核重接后端」，
   位置放在编辑器设置页（761）的「语法与补全」分组（用户以为 761 那页被删了 —— 其实它在没推送的 56 个提交里，CI 出的 Beta 包里没有）。
   改了什么：
   - `:editor` 新增 `EditorHighlightFailure.kt`（`EditorHighlightStage` 加 `STALL`、`EditorHighlightFailure`、`EditorHighlightStallException`）；
     `BranchbaseEditorView` 把三类失败（加载 `Error` / 渲染期出错 / 看门狗卡死）报给调用方，挂上时回调 `onHighlightAttached`；
     `BranchbaseCodeEditor` 加 `onHighlightAttached` / `onHighlightFailure` 两个参数；`EditorSyntaxCache` 对外开 `warm`，`Error` 级上抛。
   - app 恢复 `HighlightPrefs`（prefs 名沿用 `syntax_highlight`，老用户换内核前勾掉过的语种接着生效）、`HighlightCrashWatch`、`HighlightNoticeDialog`；
     闪退归因认 `com.branchbase.editor` 的高亮类帧（`HIGHLIGHT_FRAMES`，类名钉在 `HighlightWiringTest`）；预热走 `EditorSyntaxCache`。
   - 编辑器设置页「语法与补全」：三枚开关 + 24 语种勾选，进入本页时弹静默失败的提示；文件页按勾选取语种、挂面包屑、记最近语种；
     启动时先归因上一程再预热；开屏提示挂回根层。
   - 文案：10 条 × 10 份 `strings.xml` + `tools/i18n/strings.tsv`（`check-i18n.py` 通过）。
   钉子：恢复 `HighlightWiringTest`（11 条）；`EditorHighlightWiringTest` 9 → 10 条；`FileEditorWiringTest` 的语种钉子跟着改。
   实测：`:editor` 414 条、`:app` 1946 条（standard）/ 1946 条（onnx）单测全绿（1 条 skipped 是原有的）。真机复验装包看。
   已知边界：看门狗卡死按「静默崩溃」算（自动关闭会关掉那个语种）—— 这条是我定的，用户没表态；
     单个语种加载失败（普通 `Exception`）仍不提示、不自动关闭；闪退归因要 API 30 起（`ApplicationExitInfo`）；
     提示文案是 603 的原文（「可在下方重新打开」），位置换了没改；清单 §5.2 的单号顺延（781 已被自述文件那一单占用：782–784）。

59 **文本编辑器高亮引擎 · 语法选择 —— 文件页「更多」列表里选这一页按哪个语种上色**（2026-12-27，versionCode 783）：
   `versionCode` 782 → 783。
   为什么：设置页的 24 语种勾选是全局的；某一个文件认不出扩展名、或想临时换一种 / 不要高亮时没有入口。
   清单 §5.2 排的是「语法选择」（包 E）：自动 / 24 选 1 / 纯文本，只对当前文件生效，形态做出来给用户看。
   改了什么：
   - 新增 `FileSyntaxChoice.kt`（纯函数）：`SyntaxChoice` 三种选法 + `resolve`（自动 → 设置页选出来的语种；纯文本 → 不高亮；指定 → 以它为准）。
   - 文件页：「更多」列表加「语法选择」（在「编码」与「编辑器设置」之间）；弹窗一行一个、当前行尾打勾、限高自滚（与换行符 / 编码弹窗同一套行型）；
     选择按路径记住（`remember(path)`），换文件回到自动，不进设置、不落盘；只在代码视图里生效，预览与纯文本视图照旧不高亮。
   - 文案：3 条 × 10 份 `strings.xml` + `tools/i18n/strings.tsv`（「纯文本」沿用 `view_mode_plain_text`）。
   钉子：新增 `FileSyntaxChoiceTest`（3 条）；`FileEditorWiringTest` +1（入口、弹窗三档、换文件回到自动）。
   实测：`:editor` 414 条、`:app` 1950 条（standard）/ 1950 条（onnx）单测全绿（1 条 skipped 是原有的）。真机看形态（包 E）。
   已知边界：选择只活在这一页的这次打开里，离开页面再回来就是自动；指定语种不受设置页勾选影响（指定了就以它为准）；
     预览与纯文本视图不高亮这条没动；副栏没有加「语法」的显示。

60 **Agent 工程约束入库 —— 原文放根目录 + 本项目落地说明**（2026-12-28，versionCode 784）：
   `versionCode` 783 → 784。
   为什么：用户 2026-12-27 给出 `AGENT_CONSTRAINTS.md`（英文，Version 1.0.0，Experimental，项目级、技术无关）并要求「尝试吸收」。
   上一轮只读调查把它对照项目现状，列了四个待决问题；用户 2026-12-27 23:58 逐项裁决（位置与语言按 C、假成功要改、A 类降级由用户登记、
   兜底留痕要立、P0–P4 按推荐解释），12-28 00:04 回复「确认无误」。批准范围是这四单（784–787）；旧排单里的清单一致性、署名进 CI、
   依赖钉子、§12 有效性试验没有提到，未做。
   改了什么：
   - 根目录新增 `AGENT_CONSTRAINTS.md`：用户给的原文，逐字不动（钉子记的是写入后的 sha256）。
   - 新增 `docs/specs/agent-constraints.md`（中文落地说明，不复述条文）：怎么发现 / 权威模型（五维表 + P0–P4 的落地解释：P2 是机制不是权威、
     P3 的权威看来源、计划不覆盖最新裁决、本机文件里的裁决不失效、平台自带指令走原文 §9）/ 各节落点与四档状态 / 兜底留痕（本项目新增约束 + 棘轮）/
     改动协议与提交契约的映射（三句解释）/ EXEMPTED 登记（4 条，批准人是用户）/ 裁决记录（6 条）/ 已知缺口（3 条）。
   - `AGENTS.md`「其他」加一行入口；`docs/README.md` §五 加两行索引。
   钉子：新增 `AgentConstraintsWiringTest`（5 条）：原文在根目录且版本号、哈希与落地说明记的一致；每条 EXEMPTED 五项齐全、批准人是用户；
     入口与索引都在；落地说明不重述英文条文；权威模型与兜底留痕两节都在。
   实测：`:editor` 414 条、`:app` 1955 条（standard）/ 1955 条（onnx）单测全绿（1 条 skipped 是原有的）。第一次并行跑时 onnx 变体有 1 条失败（`CollabDecisionRulesTest` 的「提交成功后清草稿」用例，expected 4 but was 1）——两个变体的测试任务并行、共用 `app/build/tmp/pr-flow-drafts-test` 目录互相删文件，与本单无关（没动那段代码）；`--max-workers=1` 串行重跑全绿。既有的测试隔离缺口，未修。
   已知边界：原文是用户在对话里贴的，钉子记的是写入后的哈希，不能证明与用户手里的原件逐字一致；Experimental 按「条款即 P0、§12 试验待做」执行，
     用户可改；§八 列的三个缺口（署名规则 CI 无执行者、模块依赖方向无单一真源、§12 试验）未批准、没做。

61 **兜底留痕 · 补日志 —— 启动各步、高亮守望、刷新率监听、设备档案**（2026-12-28，versionCode 785）：
   `versionCode` 784 → 785。
   为什么：用户 2026-12-28 裁决立「兜底必须留痕」（`docs/specs/agent-constraints.md` §四）：结果被忽略的兜底要有用户可见的后果、进日志、
   或注释写明为什么可以不管。上一轮调查在这四个文件里找到 20 处结果被忽略的兜底，都没有留痕。
   改了什么（只加日志，产品行为不变）：
   - `StartupWork.kt`：加 `step(name) { … }`（`runCatching` + 一条 `Logger.warn`），9 个启动步骤各带一个步骤名
     （会话加载 / 旧设置迁移 / 任务清理 / 高亮开关归并 / 高亮闪退归因 / 本地仓库迁移 / 账号检查 / 头像预热 / 字体预取）；
     预热那处本来就有上报（按预缓存崩溃记），没动。类注释里「异常只记日志」原来没有落到代码，现在对上了。
   - `HighlightCrashWatch.kt`：加 `logged(step) { … }`，7 处（写面包屑 ×2、读面包屑、读退出记录、读崩溃栈、记提示 ×2）。
   - `FrameWatch.kt`：刷新率监听注册失败补 `onFailure` 日志。
   - `DeviceProfile.kt`：内存信息读取、ColorOS 刷新率键（采集与导出各一处）补 `onFailure` 日志。
   日志只记步骤名 + 异常类型（`javaClass.simpleName`），不记异常消息（可能带路径或令牌）。
   钉子：新增 `SilentFallbackTraceTest`（4 条）：四个文件里的兜底都经过留痕包装、只记类型不记消息。
   实测：`:editor` 414 条、`:app` 1959 条（standard）/ 1959 条（onnx）单测全绿（1 条 skipped 是原有的；`--max-workers=1` 串行跑，原因见 60）。新钉子第一次跑有 1 条红（`FrameWatch` 那条的正则把 `})` 写成了相邻，实际是 `))` 换行 `}`），改正后全绿。
   已知边界：下载扩展派发（`:downloader`）与退出上报保持原样 —— 前者模块不依赖 App 的日志、留痕方式是代码注释，后者是进程正在死时的有意降级，
     两条都已在 §六 登记 EXEMPTED；`DeviceProfile.logAsync` 外层的 `runCatching { collect(…) }`（采集整体失败）没有留痕，不在本次裁决的范围内，未动。

62 **「已另存为」假成功改提示 —— 远端另存写失败时提示失败**（2026-12-28，versionCode 786）：
   `versionCode` 785 → 786。
   为什么：冲突弹窗第三项「复制远端为新文件」写 `.remote` 旁挂文件时用 `runCatching` 包住，写失败也照样提示「远端版本已另存为 X」（假成功）；
   写失败还可能留下半截文件，下次提交会把它当成远端副本提上去。用户 2026-12-27 裁决「假成功那处改提示」。
   改了什么：
   - `RepositoryFileViewer.kt`：写成功才提示「已另存为」；写失败提示「远端版本另存失败」（`ok = false`），并删掉可能留下的半截 `.remote`。
   - 文案：新增 `state_remote_save_failed` × 10 份 `strings.xml` + `tools/i18n/strings.tsv`。
   钉子：`FileEditorWiringTest` +1（失败要删半截文件、成功才报成功、失败报失败）。
   实测：`:editor` 414 条、`:app` 1960 条（standard）/ 1960 条（onnx）单测全绿（1 条 skipped 是原有的；`--max-workers=1` 串行跑，原因见 60）；`python3 tools/i18n/check-i18n.py` 通过（13 条提示是原有的）。第一次构建红在 aapt2：法语译文里的撇号没转义（`l'enregistrement` 要写成 `l\'enregistrement`），改正后通过。
   已知边界：只改提示与清理，不改另存本身（仍是直接写文件，没有临时文件 + 改名）；删除半截文件本身失败时不再兜一层（提示已经给出）。

63 **静默兜底基线与棘轮 —— 106 处结果被忽略的 `runCatching` 逐条登记**（2026-12-28，versionCode 787）：
   `versionCode` 786 → 787。
   为什么：用户 2026-12-28 裁决「兜底必须留痕」这条新约束与棘轮要立（`docs/specs/agent-constraints.md` §四）。785 补了 20 处已知的，
   其余的要有清单与红线：新增的静默兜底必须先留痕再登记，存量只许减不许增。
   改了什么：
   - 新增 `SilentCatchRatchetTest`（4 条）：扫 13 个模块 `src/main/java` 里语句位置的 `runCatching { … }`（屏蔽注释与字符串后配对花括号，
     判断结果是否被链式调用 / 参数 / 赋值用掉），与基线逐条核对。基线不存在时按当前源码生成一份（全部 D）并失败。
   - 新增 `app/src/test/resources/silent-catch-baseline.tsv`：106 条，每条是 路径 / 键（那一行原文 + 第几次出现，不带行号）/ 类别 / 理由。
     A 4 条（下载扩展派发 ×3 → EXEMPTED #3；崩溃抓现场 → EXEMPTED #4）、B 4 条（代码里有注释说明的）、D 98 条。
   - `docs/specs/agent-constraints.md` §四 按落地的棘轮改写分类定义：B 要有注释、D = 未盘点 / 尚未留痕；写明扫什么、红线、首次盘点数。
   钉子：新增 `SilentCatchRatchetTest` 4 条 —— 基线与源码逐条一致；每一种违规（多一处、少一处、C 进基线、D 超上限、理由为空、
     A 引用的 EXEMPTED 不存在 / 没写、B 没有注释、重复登记、类别写错、列数不对）都报得出来；扫描器认得出哪些 `runCatching` 的结果被忽略；
     扫描器分得清注释与字符串、认得留痕注释。
   实测：`:editor` 414 条、`:app` 1964 条（standard）/ 1964 条（onnx）单测全绿（1 条 skipped 是原有的；`--max-workers=1` 串行跑，原因见 60）。棘轮校准（隔离副本，不动工作区）：副本里原样跑 → 绿；往副本的 `app/src/main/java` 加一个只有一处裸 `runCatching` 的新文件 → 红，报「源码里有、基线里没有：…/CalibrationProbe.kt:6」。
   已知边界：第一版只扫 `runCatching`（`catch` 块与 `getOrDefault` / `getOrElse` 这类失败转值不扫，靠评审）；只扫 `src/main/java`
     （`app/src/{standard,onnx,debug}` 三个源集里没有这类站点）；D 的 98 条只写了「做什么、为什么还没留痕」，补注释或日志不在本次裁决范围内，未动；
     其中 9 条标了「待裁决」（疑似掩盖真实错误）：复制设备码失败也提示已复制（2 处）、下载入队失败没反应、任务结束写库失败停在运行中、
     下载任务抛错被吞、仓库目录改名失败后仍写迁移标记（2 处）、解压前清目录失败、退出上报失败（EXEMPTED #4 的范围没覆盖它）。

64 **编辑器清单与现行裁决对齐 —— 11 处陈旧表述改掉**（2026-12-28，versionCode 788）：
   `versionCode` 787 → 788。
   为什么：清单 `docs/specs/editor-feature-list.md` 是编辑器这一批的真源，782–787 落地后有几处还停在旧状态；其中 §5.2 那句
   「放回「Git 行为管理」页」与用户 2026-12-27 的裁决直接矛盾（782 已按新裁决做）。用户 2026-12-28 批准「清单一致性」这一单。
   改了什么（每处都核过提交 / 代码 / 裁决，不重写清单）：
   - 状态三处（文首两行、§5 标题）：M2 与高亮引擎从「已排期」改成「已实现」（750–765、766–783 都在本地提交里）。
   - §5.2 裁决行：2026-12-25 的「放回「Git 行为管理」页」标明已被 2026-12-27 的裁决取代（放编辑器设置页「语法与补全」）。
   - §7.1：「语法高亮一组散在「Git 行为管理」页」改成已搬进编辑器设置页。
   - §5 阶段表：M2 一行里的「语法选择」挪走（§5.1 裁决它跟高亮引擎走，783 已做）。
   - §2 高亮行补 783（文件页「更多」里给当前文件另选语种或纯文本）；§4「解析引擎要另配」改成已配（自写分词器）。
   - §5.2 排期表「784 起」改「788 起」（784–787 被工程约束吸收占用）；「726–783 仍未推送」改 726–787。
   - `docs/README.md` 索引行：「M1 第一批进行中」改成「M1 / M2 与高亮引擎已实现，M3–M5 未排期」。
   实测：只改文档；`:editor` 414 条、`:app` 1964 条（standard）/ 1964 条（onnx）单测全绿（1 条 skipped 是原有的；`--max-workers=1` 串行跑，原因见 60）—— 没有钉子钉着改掉的句子。
   已知边界：只改与裁决 / 现状直接矛盾的句子；§3 各表的「阶段」列是阶段标签（M1 项也没标「已做」），没动；
     M2 三批与 780 / 782 / 783 的真机验收都没做，清单里没写成已验收。

65 **署名检查进 CI —— 提交说明门禁多查一条 `Co-Authored-By: …claude`**（2026-12-28，versionCode 789）：
   `versionCode` 788 → 789。
   为什么：「不加共同作者署名」（用户 2026-12-14 裁决，§一.5）此前只有本机 commit-msg 钩子拦，钩子不入库；
   `docs/specs/agent-constraints.md` §八 把它列为缺口（署名规则在 CI 里没有执行者）。用户 2026-12-28 批准这一单。
   改了什么：
   - 新增 `tools/build/check-commit-signoff.sh`：`--since` / `--range` / `--root`，与 `check-commit-en.sh` 同一套用法与 +08:00 时间基准；
     正则与本机钩子逐字相同（`^[[:space:]]*Co-Authored-By:.*claude`，不分大小写）；**含合并提交**（合并提交的信息同样会被 GitHub 算进贡献者）；
     `--since` 还会拦日历上不存在的日期（`2026-13-45`），免得写错起点时「检查 0 个提交 ✅」。
   - 新增 `tools/build/check-commit-signoff-test.sh`（行为钉子，临时仓库）：干净 / 带署名 / 小写 / 缩进 / 只写 `claude` 单词 / 别的共同作者 /
     规则之前的旧提交 / 合并提交 / 参数错 / 范围起点缺失。
   - `ci.yml` 的 `commit-msg` job 加两步：校验（`--since 2026-12-14`）与自检。
   - 文档：`BUILD-NOTES.md`（脚本表、§8.3 门禁表、§8.5 本地验证）、`VERSION-NOTES.md` §一.5、`docs/specs/agent-constraints.md`（§三 落点、§八 去掉这条缺口）。
   实测：自检 `tools/build/check-commit-signoff-test.sh` 通过；本仓库 `--since 2026-12-14` 检查 257 个提交、0 个带署名；shellcheck 两支脚本干净（shfmt 会按 tab 重排，新脚本保持与 `check-commit-en.sh` 相同的两格缩进）；`:editor` 414 条、`:app` 1964 条（standard）/ 1964 条（onnx）单测全绿（1 条 skipped 是原有的；`--max-workers=1` 串行跑，原因见 60）。
   已知边界：CI 里的两步没有在 CI 上真跑过（没推送）；本机钩子与 CI 脚本是两份同一条正则，钩子改了要同步脚本；
     `check-commit-en.sh` 里同样的两处写法（`date … | grep -q` 的 SC2337、只查日期格式）没有动。

66 **模块依赖方向钉子 —— 23 条模块依赖边有了单一真源**（2026-12-28，versionCode 790）：
   `versionCode` 789 → 790。
   为什么：`docs/specs/agent-constraints.md` §八 列的缺口 —— 模块依赖方向没有单一真源：`modules-design.md` 开头写「依赖方向一律单向（`:app → :<module>`）」，
   实际有 11 条模块之间的边（`:translate → :ui-kit` 等），skill 的模块表只列了一部分。用户 2026-12-28 批准这一单。
   改了什么：
   - `docs/specs/modules-design.md` 新增 §0.3「模块依赖边（单一真源）」：23 条边逐条列出，每条写一句为什么；开头那句改成「单向、不成环……全部清单见 §0.3」。
   - 新增 `ModuleDependencyPinTest`（5 条）：表与 13 个模块 `build.gradle.kts` 的 `dependencies` 块里的 `project(":x")` 逐条一致（多一条、少一条、重复一条都红）；
     不成环、没有模块依赖 `:app`；每条边都写了为什么；文档开头不再出现「一律单向」；skill 指向 §0.3。模块清单从 `settings.gradle.kts` 的 `include` 推导。
   - `.agents/skills/branchbase-modules/SKILL.md`：依赖边的真源改成 §0.3，本表「依赖谁」一列与 `include` 注释降为说明。
   - `docs/README.md` 索引行、`docs/specs/agent-constraints.md`（§三 落点、§八 去掉这条缺口）同步。
   实测：`:editor` 414 条、`:app` 1969 条（standard）/ 1969 条（onnx）单测全绿（1 条 skipped 是原有的；`--max-workers=1` 串行跑，原因见 60），新钉子 5 条绿。反向校准（多一条边会不会红）放在 791 的试验 C 里在隔离副本做。
   已知边界：只钉现状，不改任何依赖；管的是模块之间的边，模块对第三方库的依赖不在表里；`settings.gradle.kts` 的 `include` 注释没动；
     skill 的模块清单里仍缺 `:translate-onnx` 与 `:messages` 两行（只改了依赖边的指向，没补行）。

81 **Markdown 实时预览（第一阶段）：标记收起来、光标所在的行露出源码**（2026-12-28，versionCode 805，用户裁决「对标所见即所得的编辑态」并批准范围）：
   `versionCode` 804 → 805。
   为什么：Markdown 文件在文件页只有「预览」（只读、要联网）与「代码」两档，没有能直接改的渲染态。用户批准加一档「实时预览」。
   改了什么：
   - `:editor` 新增 `EditorLivePreview.kt`（纯函数，不碰 Android 运行时）：一行的 token → 样式段与行底纹。
     标记（`#`、`**`、反引号、链接的括号与网址、围栏、引用、无序列表符号、分隔线）用零宽 span 收起；
     标题放大加粗、行内代码等宽带底色、链接的文字加下划线、围栏块整行铺底色、引用画竖线并变淡、分隔线画横线。
   - `BranchbaseEditorView`：加 `applyLivePreview`；光标所在的行与选区跨到的各行露出源码；预览态不画当前行高亮、折行箭头、续拍缩进。
     **只加 span，不改正文** —— 撤销、复制、保存看到的都是原文。
   - `BranchbaseCodeEditor` 加 `livePreview` 参数；`EditorHighlightSession` 加 `startOfOrNull`。
   - `EditorTheme` 加 `matchedSelector`：围栏块里的代码只蹭到外层 Markdown 规则时按正文画，不跟着围栏块的字符串色走。
   - 钉子：新增 `EditorLivePreviewTest`（拿仓库里的真语法分词，逐类钉偏移与样式）与 `EditorLivePreviewWiringTest`（源码级）；`EditorWrapArrowTest` 两条钉子跟着改。
   实测：`:editor` 441 条单测全绿（`--max-workers=1`）。真机未验。
   已知边界：第一阶段按源码显示的有表格、图片、HTML、数学公式、任务清单的勾选框、引用式链接的定义、Setext 标题、frontmatter
     （与「代码」视图同一套颜色，不做假渲染）；
     点按落在收起标记的那一行时，光标按偏移落位，露出源码后与手指位置会差出标记的宽度；
     分词器认不出 frontmatter 规则（文件第一行的 `---` 被当成它的结束界标），所以文件开头的 `---` 不画横线。

82 **文件页：Markdown 多一段「实时预览」，`.md` 打开落在这一段**（2026-12-28，versionCode 806，用户裁决「对标所见即所得的编辑态」并批准范围）：
   `versionCode` 805 → 806。
   为什么：805 只把样式器做进了 `:editor`，文件页还没有入口。用户批准 `.md` 变四段、打开时落在「实时预览」。
   改了什么：
   - `FileViewMode` 加 `LIVE`；`.md` / `.markdown` 给四段（实时预览 / Markdown / 代码 / 纯文本），其余文件照旧两段；「更多」列表里实时预览用眼睛图标。
   - 文件页：实时预览用纯文本那套排版（比例字体、自动换行、没有行号）、白面；语法按后缀定死，设置页的勾选与「语法选择」照常生效；
     语法是 Markdown 时才收标记（`livePreview = …`）；位置与代码 / 纯文本同一套按行对齐。
   - 打开时的默认段（新纯函数 `defaultViewMode`）：新文件落代码；`.md` 落实时预览；Markdown 高亮在设置里关着时仍落预览 —— 实时预览要有语法才画得出来。
   - 文案 `view_mode_live_preview` 十种语言。
   - 钉子：`FileViewerViewModesTest` 加「打开时落在哪一段」与「实时预览接在文件页上」，三处钉子跟着改；`FileEditorWiringTest` 三处、`HighlightWiringTest` 一处钉子跟着改。
   实测：`:app` 1981 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）；`check-i18n.py --min-coverage 100` 通过。真机未验。
   已知边界：实时预览里的「行」「列」是光标在源码里的位置；副栏那条已知问题（预览态的行列读数）没动；Markdown 高亮关着时选「实时预览」看到的是不带样式的纯文本。

83 **实时预览的点按手感：拿回焦点时不闪上一行，按手指位置落光标**（2026-12-28，versionCode 807）：
   `versionCode` 806 → 807。
   为什么：805 的「光标所在的行露出源码」在两处手感不对 ——
   ① 输入框没焦点时点一下，框架先把光标摆回原处，那一行会先闪一下源码；
   ② 点在收起标记的那一行，框架按「收起时的排版」算光标，露出源码后正文挪了位置，光标偏到右边。
   改了什么：
   - `CodeEditText`：覆写 `onFocusChanged`，框架在拿回焦点时摆回光标的那一下选区变化单独认出来（`onCaretMoved` 多一个参数）；
     点按抬手后带着手指的位置再报一次。
   - `BranchbaseEditorView`：露出源码挪到下一条消息里做（不在选区变化的回调里当场改排版）；点按时露完源码按手指位置重摆光标
     （只在光标是单点时做，拖选区手柄与长按选词不重摆）。
   - 钉子：`EditorLivePreviewWiringTest` 加「点按落在收起标记的那一行」与两处接线。
   实测：`:editor` 442 条单测全绿（`--max-workers=1`）。真机未验。
   已知边界：重摆按「手指在哪、光标就落在哪」，所以点在标题左缘时光标会落在 `#` 前面。

84 **编辑器不再依赖系统字体引擎：等宽按文件加载、粗体斜体自己合成**（2026-12-28，versionCode 808）：
   `versionCode` 807 → 808。
   为什么：用户 2026-12-28 报「有的时候渲染会崩」，截图里实时预览的标题与 `**粗体**` 不粗、行内代码不是等宽。
   查下来是系统字体被换成了 OPPO Serif：真机探针（临时装的只读诊断包，量完即卸）里 `Typeface.MONOSPACE`、`Typeface.SERIF` 与 `Typeface.DEFAULT`
   量 `iiii` / `mmmm` / `W` 的宽度一模一样（64 / 212 / 66），`Typeface.create("monospace", …)` 与 `Typeface.create(tf, 400, false)` 拿到的也是这一套；
   `StyleSpan(BOLD)` 在系统字体上不加粗（`Typeface.create(tf, BOLD)` 返回的还是常规字面、样式位却已经标成粗体，框架因此不再补假粗体）。
   改了什么：
   - `:editor` 新增 `EditorTypefaces.kt`：等宽按文件加载 AOSP 的 `/system/fonts/DroidSansMono.ttf`（同一次探针：152 / 152 / 38），
     文件不在时回落 `Typeface.create("monospace", …)`；`SyntheticStyleSpan` 自己打开画笔的假粗体 / 倾斜（探针里系统字体上确实加粗）。
   - `BranchbaseEditorView`：代码排版与行内代码的等宽都换成按文件加载的那一套；代码排版与实时预览两处的 `StyleSpan` 换成 `SyntheticStyleSpan`。
   - 钉子：`EditorAppearanceTest` 一处钉子跟着改；新增 `EditorTypefacesTest`（2 条，源码级）。
   实测：`:editor` 444 条单测全绿（`--max-workers=1`）。真机未验。
   已知边界：假粗体不改字宽，只换字形；按文件加载的等宽字体没有 CJK 字面，中文按系统回落字体画；
     等宽字体文件路径写的是 AOSP 的 `/system/fonts/DroidSansMono.ttf`，没有这个文件的机器回落按家族名创建（与改动前一致）。

85 **编辑器正文跟着 App 的字体档位走：纯文本与实时预览用文楷 / 导入字体**（2026-12-28，versionCode 809）：
   `versionCode` 808 → 809。
   为什么：808 之后编辑器不再依赖系统字体引擎，但纯文本与实时预览排版的正文仍然是系统默认字体 ——
   系统字体被换成 OPPO Serif 之后，编辑器里的正文与顶栏不是一个字体（用户 2026-12-28 截图：实时预览整篇是宋体，顶栏是文楷）。
   改了什么：
   - `BranchbaseFonts.kt` 加 `FontPick.androidTypeface(context)`：档位 → 原生 `Typeface`（文楷与导入字体按文件加载，按「路径 + 修改时间 + 长度」缓存；
     系统档返回 `null`，编辑器据此不设字体），给原生 `EditText` 用。
   - `BranchbaseEditorView` 加 `applyBodyTypeface`：纯文本 / 实时预览排版用调用方给的字体，没给才回落系统默认；代码排版始终等宽。
     字体换了按当前排版重落一遍（行高与折行位置会跟着变）。
   - `BranchbaseCodeEditor` 加 `bodyTypeface` 参数；文件页按 `FontRuntime.pick` 解析后传进去。
   - 钉子：`EditorTypefacesTest` 加一条、`FileEditorWiringTest` 加一条；`EditorAppearanceTest` 两处钉子跟着改。
   实测：`:editor` 445 条、`:app`（standard）单测全绿（`--max-workers=1`）。真机未验。
   已知边界：代码排版仍是按文件加载的等宽字体，中文按系统回落字体画（没有做成「等宽 + 文楷」的合成家族）；
     导入字体读不出来时回落系统默认字体，与 App 其它地方一致。

86 **显式 TextStyle 不再丢主题字体：副栏与各处输入框跟着 App 的字体档位走**（2026-12-28，versionCode 810）：
   `versionCode` 809 → 810。
   为什么：798 把文件页副栏五个 `Text` 的样式换成裸 `TextStyle(fontSize, lineHeight)`，默认样式（带着 App 的字体档位）整个被换掉，
   副栏的字从文楷变成系统字体（12-28 03:44 的截图还是文楷，14:26 之后是宋体）；同一类写法在各处输入框还有 26 处。
   改了什么：
   - 新增 `ThemedTextStyle.kt`：`themedTextStyle(…)` 把调用方给的样式并到 `LocalTextStyle.current` 上（字体家族、字重、字距沿用默认的）。
   - 文件页副栏与 26 处输入框（`textStyle = TextStyle(…)` / `androidx.compose.ui.text.TextStyle(…)`）都改成 `themedTextStyle(…)`；
     自己写了 `fontFamily = FontFamily.Monospace` 的等宽输入框不动。
   - 钉子：`FileEditorWiringTest` 的副栏钉子跟着改；新增 `ThemedTextStyleWiringTest`（3 条，源码级：全仓不再有裸的显式 TextStyle、helper 并到默认样式上、副栏走主题字体）。
   实测：`:app` 1985 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。真机未验。
   已知边界：只改了不带字体家族的显式样式；带 `fontFamily` 的等宽输入框仍然用系统等宽家族（与 `:editor` 的按文件加载无关）。

87 **没有行号栏的排版正文不再贴屏幕边：纯文本与实时预览左右各留 16dp**（2026-12-28，versionCode 811）：
   `versionCode` 810 → 811。
   为什么：行号栏的宽度就是输入框的左内边距；纯文本与实时预览排版没有行号栏，左右内边距原先都是 0。
   用户 2026-12-28 的截图里实时预览的标题从屏幕最左缘开始，项目符号与光标手柄被屏幕边切掉一半。
   改了什么：
   - `BranchbaseEditorView.updateGutterWidth`：没有行号栏时左右各留 16dp（`TEXT_EDGE_DP`）；有行号栏时左内边距仍是行号栏的宽度、右内边距仍按换行档留箭头的位置。
     行号栏自己的宽度单独记（`gutterWidth`），画行号的坐标不受影响。
   - 钉子：`EditorAppearanceTest` 加一条；`EditorWrapArrowTest` 的右侧留白钉子跟着改。
   实测：`:editor` 445 条单测全绿（`--max-workers=1`）。真机未验。
   已知边界：实时预览的行底纹（围栏块底色、分隔线）从正文左缘开始画，不铺到屏幕边；折行后的续拍不缩进到列表文字下面（与改动前一致）。

88 **实时预览的项目符号画成圆点：按字号的比例画，不跟着字体里的 `•` 字形走**（2026-12-28，versionCode 812）：
   `versionCode` 811 → 812。
   为什么：项目符号原先用 `drawText("•")` 画字体里的字形，不同字体的这个字形大小差一倍
   （2026-12-28 真机截图：系统宋体里只有 13px，同一字号的无衬线里约 25px）。
   改了什么：
   - `BulletSpan`：圆点按字号的倍数画（让出 0.5 倍字号宽、半径 0.17 倍、圆心高过基线 0.3 倍），不依赖字体。
   - 钉子：`EditorLivePreviewWiringTest` 的圆点那条加一句。
   实测：`:editor` 445 条单测全绿（`--max-workers=1`）。真机未验。
   已知边界：只改无序列表的符号；有序列表的数字与任务清单的勾选框仍按源码显示（第一阶段的口径）。

89 **Markdown 编辑：图片整段收成占位小牌**（2026-12-28，versionCode 813，用户裁决「图片占位，表格直接做成真表格」）：
   `versionCode` 812 → 813。
   为什么：用户 2026-12-28 的截图里 README 第一屏全是徽章的原始网址 —— 图片（`![alt](url)`）在实时预览里按源码显示，
   链接包着图片的徽章（`[![alt](url)](link)`）也只剩一段蓝色网址。
   改了什么：
   - `EditorLivePreview`：图片的整段 token 合成一段，收成 `EditorLiveMarker.IMAGE`（标签带替代文字）；光标所在的行仍露出源码。
   - `BranchbaseEditorView` 加 `ImageChipSpan`：圆角小牌，左边一个图片图标（画框 + 山 + 太阳），右边是替代文字；没有替代文字时只画图标。
     按字号的比例画，不改行高；编辑器不下载图片。
   - 钉子：`EditorLivePreviewTest` 的图片那条改成「整段收成占位」（并钉住露出源码时仍按源码显示）；`EditorLivePreviewWiringTest` 加一条。
   实测：`:editor` 445 条单测全绿（`--max-workers=1`）。真机未验。
   已知边界：只是占位，不显示图片本身；图片的 title（`![alt](url "title")`）与引用式图片 `![alt][ref]` 一并收进小牌，替代文字取 `[]` 里的那段。

90 **Markdown 编辑：表格画成真表格**（2026-12-28，versionCode 814，用户裁决「图片占位，表格直接做成真表格」）：
   `versionCode` 813 → 814。
   为什么：用户 2026-12-28 的截图里 README 的表格是满屏竖线与横杠的源码（`| a | b |`、`| --- | --- |`），跟徽章网址一样把第一屏挤满。
   改了什么：
   - `EditorLivePreview`：按竖线把一行表格拆成格子（`tableRow`），上下连续的表格行合成一张表（`tableBlock`），分隔行上面那行是表头；
     对齐取分隔行里的 `:`（`tableAlign`）；格子里显示的文字去掉链接网址与 `**` 之类的标记。正文刚改、分词还没跟上（token 伸到正文外面）时这一行按源码显示。
   - `BranchbaseEditorView` 加 `TableCellSpan` 与 `TableDelimiterSpan`：列宽按整张表算（每列取各行最宽的那一格，总宽超过可用宽度就按比例缩、格内折行），
     表头铺底色，边框贴着整行的上下沿（行距多出来的那截也算进去，行与行之间不留缝），格内文字另排一份、垂直居中；光标所在的行仍露出源码。
     分隔行自己占一整行的高度（框架不给只有零宽 span 的行减高，2026-12-28 真机探针实测），所以它接着表头那一格往下画，两行合成一格；表头露出源码时它也露出源码。
   - 钉子：`EditorLivePreviewTest` 加五条（拆格子、整张表、没分词的行不往远处扫、token 越界按源码显示、格内文字）；`EditorLivePreviewWiringTest` 加一条。
   实测：`:editor` 451 条单测全绿（`--max-workers=1`）。真机探针（临时 APK）量过：行高跟着这一行最高的格子走、基线在格子底边、挂上 span 后框架会自己重排、
   分隔行压不掉、行距在基线下面多出一截 —— 改后的画法按这几条推出来；启动探针复看时 `priv` 要求应用在前台、未放行，样子没有在真机上看。
   已知边界：格内文字是纯文本（链接只留标题文字，不上色、不加粗）；表格要有行首行尾的竖线才认（与语法一致）；分隔行在第一行的「表」没有表头，分隔行整行收起。

91 **文件页的视图切换按「预览 / 编辑」分成两组**（2026-12-28，versionCode 815，用户裁决「Markdown 预览和纯文本预览、HTML 预览分为一组；编辑则分为 Markdown 和代码行编辑」）：
   `versionCode` 814 → 815。
   为什么：用户 2026-12-28 指出原先「实时预览 / Markdown 预览 / 代码 / 纯文本」四段平铺在一起，是把看渲染结果的和能打字的混在了一排；
   并裁决 `.md` 打开时落在「Markdown 编辑」。
   改了什么：
   - `FileViewMode` 改成 `MARKDOWN_PREVIEW / PLAIN_PREVIEW / MARKDOWN_EDIT / CODE_EDIT`，加 `FileViewGroup`（预览 / 编辑）与 `FileViewMode.group`；
     「更多」列表里两组各带一个小标题。段名：Markdown 预览 / 纯文本预览 / Markdown 编辑 / 代码行编辑（HTML 预览见下一条）。
   - 预览两段只读（纯文本预览不再能打字），编辑两段能打字；`.md` 默认落 Markdown 编辑（设置里把 Markdown 高亮关掉了就落 Markdown 预览），
     新文件与其余文件落代码行编辑。
   - 文案：新增 6 个键（两种预览、两种编辑、两个组名），删掉 `view_mode_markdown` / `view_mode_live_preview` / `view_mode_code`；
     10 种语言都补齐（`view_mode_plain_text` 留着给「语法选择」里的纯文本）。
   - 钉子：`FileViewerViewModesTest`、`FileEditorWiringTest`、`HighlightWiringTest` 里按旧段名钉的地方跟着改，另加「每段各归各组、先预览后编辑」一条。
   实测：`:app` 1986 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）；i18n 校验通过（各语言 100%）。真机未验。
   已知边界：纯文本预览只读 —— 想改纯文本得先切回代码行编辑；切换、搜索、转到指定行、符号栏、替换都按「是不是预览」判断。

92 **HTML 预览：只给 `.html` / `.htm`**（2026-12-28，versionCode 816，用户裁决「HTML 预览只给 .html / .htm（推荐）」）：
   `versionCode` 815 → 816。
   为什么：用户在 815 的裁决里把 HTML 预览与 Markdown 预览、纯文本预览归为「预览」一组；这一条把它做出来。
   改了什么：
   - `FileViewMode` 加 `HTML_PREVIEW`（预览组）；`.html` / `.htm` 给三段（HTML 预览 / 纯文本预览 / 代码行编辑），其余文件不变。
   - 新文件 `FileViewerHtmlPreview.kt`：草稿原样交给一个只读 WebView —— 脚本关着、本地文件与 `content://` 读不了、混合内容不许、点链接不跳走；
     联网的图片与样式照常加载；不带任何鉴权信息（令牌不进请求头）。相对地址按这个文件所在目录的 raw 路径解析（`htmlPreviewBaseUrl`）。
     深色主题下允许 WebView 自动变暗（Android 13 起）；超过 60 万字符的正文不给预览（`data:` 网址有长度上限），给一行说明。
   - 文件页：WebView 画的两种预览期间编辑器隐藏；HTML 预览的 WebView 由页面持有（切走再切回来不重载、位置还在），进入时按锚点行折算滚动比例。
   - 文案：`view_mode_html_preview` 与 `view_mode_html_preview_too_large`，10 种语言补齐。
   - 钉子：`FileViewerViewModesTest` 加三条（段数、基准网址、接线与安全口径），一条既有钉子跟着改；`FileEditorWiringTest` 里「编辑器到符号栏」的字符上限放宽。
   实测：`:app` 1989 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）；i18n 校验通过（各语言 100%）。真机未验。
   已知边界：私有仓库里同目录的图片与样式要鉴权，WebView 拿不到，显示不出来；不跑脚本，靠脚本渲染的页面是空白或静态的；点链接没有反应；
     正文超过 60 万字符不给预览；HTML 预览与源码之间的位置换算是按 Markdown 那套估的，很粗。

93 **修 Markdown 编辑滑动时整篇上下跳：高亮窗口改按逻辑行算，视口上方变高时滚动位置跟着挪**（2026-12-29，versionCode 817，用户报「实机上是闪烁的，上下滑动会闪烁，且只有滑动的时候闪烁，停下来就没有了」）：
   `versionCode` 816 → 817。
   为什么：816 的真机录屏逐帧量出来，视口里各排的间距始终不变、滚动位置匀速，变的是视口上方那一段的高度
     （偶数帧比奇数帧高出 264 / 530 / 734 / 881 像素，正好是一、二、三个徽章行从「小牌」变回原始网址多出来的高度）。
     根因：高亮窗口的上边界按像素算（「滚动位置减半屏」），摘掉上方行的样式让那些行变高，同一批行下一次滚动事件又落回窗口里被重新挂上，来回翻转。
   改了什么：
   - 新文件 `EditorHighlightNear.kt`：窗口 = 视口顶上 / 底上那两条逻辑行往外各扩 24 行，**按逻辑行算**。
   - `BranchbaseEditorView`：挂 / 摘样式前后各量一次「视口顶上那一排的起点」在内容里的位置，差多少就把滚动位置挪多少
     （放在 `finally` 里，中途 return 也不漏）；当场量不到、要等布局那一趟的记下来下一趟开头补；补偿触发的滚动回调不重算窗口。
   - `CodeEditText`：加 `shiftScrollBy`；甩动中补偿攒进甩动里（滚动器记的是绝对位置，直接改会被下一帧盖回去）。
   - 钉子：新 `EditorHighlightNearTest`、`EditorScrollWindowWiringTest`；`EditorFlingSyncWiringTest` 与 `EditorHighlightWiringTest` 里按旧写法钉的地方跟着改。
   实测：`:editor` 459 条单测全绿；`:app` 1989 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。真机未验。
   已知边界：分词结果还没到的行仍然先按源码显示、算回来再挂上（这期间那一行的高度会变）；
     代码行编辑（不换行档）里样式不改行高，补偿量出来是 0。

94 **Markdown 编辑：引用行的折行续拍不再压住竖线 —— 整条引用行挂悬挂缩进**（2026-12-29，versionCode 818）：
   `versionCode` 817 → 818。
   为什么：816 真机录屏里引用行的折行续拍从左内边距起排，和引用竖线重叠（竖线在标记后 3–6dp，正文在标记后 12dp，续拍却在 0dp）。
   改了什么：
   - `BranchbaseEditorView` 加 `QuoteIndentSpan`：第一拍不缩、续拍缩进等于引用标记让出的宽度（12dp）；整条引用逻辑行挂（不含换行符），光标所在的行露出源码时不挂。
   - 它继承 `MetricAffectingSpan` 再实现 `LeadingMarginSpan`：框架只对「影响度量」的 span 重排（Android 16 的 `DynamicLayout` 认 `UpdateLayout`，`LeadingMarginSpan` 自己不算），
     不这样写的话缩进要等下一次改字才生效。
   - 钉子：新 `EditorQuoteIndentWiringTest`。
   实测：`:editor` 461 条单测全绿；`:app` 1989 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。真机未验。
   已知边界：嵌套引用（`> >`）的续拍只按第一层对齐；不换行档没有续拍，不受影响。

95 **Markdown 编辑：表格列宽不再把窄列挤扁，格内文字不再溢到邻列**（2026-12-29，versionCode 819，用户 818 真机录屏「有一些渲染异常」）：
   `versionCode` 818 → 819。
   为什么：818 录屏里三张表的窄列被挤成一两个字宽（「Sign-in」一字一行、「Channel」四行），行高跟着被拉得极高；列太窄时格内文字还溢到邻列，两列文字叠在一起。
     根因是 814 的列宽「按每列最宽的整格等比例缩」—— 总宽超了，窄列分到的宽度不到一个词。
   改了什么：
   - 新文件 `EditorTableLayout.kt` 的 `fitTableColumns`：每列量两档宽度（「最宽的一个词」与「最宽的整格」）；都放得下按整格；
     放不下时每列先拿最宽的一个词，剩下的按「整格比词宽出多少」分；连最宽的一个词都放不下才按比例缩。
   - `BranchbaseEditorView`：表格排版改用这套分配（表头用粗体量宽；带中日韩字符的词按一个字宽算）；`TableCellSpan` 画文字前先裁到格子内。
   - 钉子：新 `EditorTableLayoutTest`（6 条）；`EditorLivePreviewWiringTest` 里 814 的列宽钉子换成新的两条。
   实测：`:editor` 467 条单测全绿；`:app` 1989 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。真机未验。
   已知边界：整张表比屏幕宽很多（列数多、每列都有长词）时仍然按比例缩，窄列还是会窄；表头为空的那一行（如 Features 表 `| | |`）仍是一条两行高的灰带（分隔行压不掉高度）。

96 **Markdown 编辑：列表项的折行续拍对齐到正文**（2026-12-29，versionCode 820）：
   `versionCode` 819 → 820。
   为什么：818 录屏里列表项的续拍顶在项目符号那一列（「• Platform: …」折行后「and tablets only.」从项目符号的位置起排），没有对齐到正文；引用块 818 已经修过，是同一类。
   改了什么：
   - `EditorLivePreview` 加 `listMarker`（认这一行的列表标记：有序 / 无序、行内位置）与 `EditorLiveListMarker`。
   - `BranchbaseEditorView`：818 的 `QuoteIndentSpan` 改名 `HangingIndentSpan`，引用行与列表项共用；列表项的缩进量 = 行首到标记结束那一段
     （无序列表的标记换成圆点，按圆点占位算；有序列表的标记是源码里的字，连后面的空格一起量）。引用行里的列表项、露出源码的那一行（光标所在）不挂。
   - 钉子：`EditorQuoteIndentWiringTest` 改名 `EditorHangingIndentWiringTest` 并补一条；`EditorLivePreviewTest` 加一条（语法文件里标记只含符号本身，后面的空格是正文）。
   实测：`:editor` 469 条单测全绿；`:app` 1989 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。真机未验。
   已知边界：源码里另起一行写的列表续行（没有标记、只靠缩进的那几行）仍按它自己的行首缩进，不并进上一行；引用块里的列表项按引用行的缩进走，不另加。

97 **Markdown 编辑：打开文件时首行不再露着源码**（2026-12-29，versionCode 821，用户 820 真机录屏「首个大标题的加载渲染疑似有问题」）：
   `versionCode` 820 → 821。
   为什么：打开文件时光标默认落在第 1 行，实时预览按「光标所在的行露出源码」把第 1 行露了出来 —— 首个大标题头顶一直挂着 `# `
     （820 录屏：打开后 6 秒都是 `# Branchbase-Android — Agent 须知`）。逐帧量过：标题本身的大小、粗细、位置都稳定，没有闪烁。
   改了什么：
   - `BranchbaseEditorView` 加 `caretReveals`：用户真的挪过光标之后，光标所在的行才露出源码；整段回灌正文（打开、重新加载、恢复草稿）时复位。
   - 拿回焦点时框架把光标摆回原处、整段回灌时框架自己摆的光标，都不算用户挪的。
   - 钉子：`EditorLivePreviewWiringTest` 加一条（既有的一条按字符数定位的钉子放宽了上限）。
   实测：`:editor` 470 条单测全绿；`:app` 1989 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。真机未验。
   已知边界：点一下首行（光标落上去）就照旧露出 `# `；代码行编辑不受影响。

98 **Markdown 编辑：文件开头的 frontmatter 认出来了 —— 界标之间的正文按 YAML 着色**（2026-12-29，versionCode 822）：
   `versionCode` 821 → 822。
   为什么：语法文件里 `applyEndPatternLast` 写的是数字 1（仓库里 8 处全是这个写法：markdown 4、cpp 2、shell 1、sql 1），
     加载器用 `optBoolean` 读，数字会退回 false —— 那条规则变成「结束规则先试」，文档第一行的 `---` 被结束规则吃掉，整块 frontmatter 认不出来。
   改了什么：
   - `EditorGrammar`：加 `truthy`（布尔 true / 数字非 0 / 字符串 `true`），`applyEndPatternLast` 改用它读。
   - 连带生效：cpp 的块注释与三目、shell 的函数定义、sql 的方括号、Markdown 强调里跳过 HTML 的三条规则。shell 自检样本有 4 行因此变了
     （`greet() {` 的 `{` 与函数体归到 `meta.function.body.shell`），按新结果重录了期望文件（自检的期望文件是本机自录的基线，不是独立基准）。
   - 钉子：新 `EditorFrontmatterTest`（4 条）；`EditorGrammarTest` 加一条；`EditorLivePreviewTest` 里 frontmatter 那条按新行为改写。
   实测：`:editor` 475 条单测全绿；`:app` 1989 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。真机未验。
   对照：拿 vscode-textmate 9.2.0（Oniguruma WASM）逐行逐 token 比了一遍 —— frontmatter 的 4 份文档（正常收尾、三个点收尾、没收尾、不在开头）、
     三目里的 `::`、sql 方括号、Markdown 强调里的 HTML 全部一致；shell / cpp 样本只在下面第一条存量偏差上不同。
   已知边界：没有收尾界标的 frontmatter 按语法本身处理，整篇都算 frontmatter；frontmatter 块内仍是源码显示，不做渲染。
     存量偏差（与 822 无关，未改）：
     ① 语法里 1466 处「空格分隔的多作用域名」被当成一个带空格的名字（基准拆成多个）；现有 12 条主题规则下有 110 种会因此少命中后面的名字
        （如 JS/TS 的函数名、CSS 属性名、`new` 现在不上色），改它会动到多个语种的可见配色，另立一单；
     ② shell 里紧跟在 `{` / `(` 之后的语句，行首空白少一个 `meta.statement.command.shell`（主题里没有这条规则，看不出来）；
     ③ Markdown 围栏的语言标识少一个 `fenced_code.block.language`（同上，看不出来）。

99 **语法高亮：空格分隔的多作用域名拆成多个作用域**（2026-12-29，versionCode 823，用户 2026-12-29 同意立单）：
   `versionCode` 822 → 823。
   为什么：语法文件里一个名字写多个作用域时用空格隔开（`a.b.c x.y.z`；仓库里 1468 处：cpp 1198、python 77、shell 64、javascript 44、typescript 43、c 29、rust 9、css 2、json 1、markdown 1），
     分词器把它当成一个带空格的名字压栈。主题按点分段做前缀匹配，只有第一个名字的选择器能命中 —— 后面的名字（JS/TS 的函数名、CSS 属性名、`new`……）因此不上色。
   改了什么：
   - `EditorSyntax.scopes`：编译规则时按空格拆开（逗号分隔照旧，空串丢掉）。
   - `EditorTokenizer.substitute`：名字里的 `$N` 换成捕获文本之后再拆一次 —— 与 TextMate 引擎「先替换、再拆」同序，捕获文本带空格时它就是几个作用域。
   - 可见变化：212 种这样的名字里，按语种算有 44 种最里层配色变了 —— shell 17、JavaScript 9、TypeScript 9、Python 6、CSS 2、JSON 1；C / C++ / Rust / Markdown 拆开后配色不变。
   - 钉子：`EditorTokenizerTest` 加一条（规则名 / contentName / 捕获名 / `$N` 换出空格 / 逗号）。
   实测：`:editor` 476 条单测全绿（`--max-workers=1`）。自检的期望文件不用重录：摘要把作用域用空格连起来，拆不拆是同一个字符串。
   对照：拿 vscode-textmate 9.2.0（Oniguruma WASM）把 24 个语种的样本逐行逐 token 比了一遍 —— 22 个语种完全一致；
     针对性文档（frontmatter 四份、强调里的 HTML、cpp 三目、sql 方括号、shell 函数体，另加新写的多作用域名样例）也全部一致。
     仍不一致的只有三处存量偏差（都与 823 无关，未改）：
     ① shell 里紧跟在 `{` / `(` 之后的语句，行首空白少一个 `meta.statement.command.shell`（主题里没有这条规则，看不出来）；
     ② Markdown 围栏的语言标识少一个 `fenced_code.block.language`（同上）；
     ③ 新查出：Ruby 的方法参数（`def foo(name)` 的 `name`）少 `variable.parameter.function.ruby`、块参数（`do |p|` 的 `p`）少 `meta.block.parameters.ruby`。
        块参数那条规则的后顾里有 `\s+`（长度无上限），翻译器翻不出来、整条丢掉；方法参数那条的根因是 `method_parameters` 仓库项自己又套了一层 `repository`、加载器只认顶层那一份（826 修，与 `\G` 无关）。
   真机未验：JS/TS、Python、shell、JSON、CSS 的配色要真机看。

100 **Markdown 编辑：行内代码的底色占满整行行高**（2026-12-29，versionCode 824）：
   `versionCode` 823 → 824。
   为什么：行内代码的底色原先用框架的 `BackgroundColorSpan`，它走 `TextPaint.bgColor`，只画「基线 − ascent」到「基线 + descent」那一截
     （818 录屏 48 秒那帧量过：底色高约 48–54px，行距约 56px），每行上下各留几像素的缝，相邻两行的行内代码底色连不成一片。
   改了什么：
   - `BranchbaseEditorView`：行内代码的底色换成自定义的 `InlineCodeBackgroundSpan`（`LineBackgroundSpan`）—— 从这一行的行顶画到行底（`top` / `bottom` 含行距），横向按 span 自己的起止量。
     框架给行背景 span 传的是这一行的范围而不是 span 自己的，起止要自己从正文里查；Android 16 起接口只有 `drawBackground`（不带排版对象），36 以下是 `draw`（带排版对象），两个都实现。
   - 行内代码以外的不动：底色还是原来那个颜色，横向范围还是代码那几个字；光标所在的那一行露出源码时照旧没有底色。
   - 钉子：`EditorLivePreviewWiringTest` 加一条。
   实测：`:editor` 477 条、`:app` 1989 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。真机未验。
   已知边界：这是视觉取舍 —— 网页端的行内代码是带圆角、上下留缝的小块，整行行高是「连成一片」的观感。用户觉得现状好就撤这一单（不占 versionCode，后面的单顺延）。

101 **Markdown 编辑：表头灰带不再多出一行**（2026-12-29，versionCode 825）：
   `versionCode` 824 → 825。
   为什么：带表头的表格，灰带原先是「表头那一行 + 分隔行那一行的空灰带」两行 —— 分隔行只有占位宽度的 span，框架不给它减高（814 的真机探针量过），
     只好让它接着表头那一格往下画（818 录屏 21 秒那张表：表头文字下面拖着一截空灰带；40 秒那张空表头的表：整条灰带没有字）。
   改了什么：
   - `BranchbaseEditorView`：加 `CollapsedLineSpan`（`LineHeightSpan` + `UpdateLayout`），把所在行的上下沿都钉在这一行的行顶，行高就是 0；
     「接着表头往下画」的分隔行挂上它 —— 灰带只剩表头那一行，表头的下边框由这行零高度的分隔行落在表头的下沿上。
   - 框架事实对着 AOSP `android16-release` 的 `StaticLayout.out` 核过：`chooseHeight` 之后 `above` / `below` / `top` / `bottom` 原样采用，
     行距另按「(below − above) × (倍数 − 1) + 附加」算，编辑器设的附加值是 0；`LineHeightSpan.Standard(0)` 不行（按比例缩放，比例 0 时上下沿原样不动）。
     `LineHeightSpan` 不是 `MetricAffectingSpan`，单挂它框架不重排，所以同时实现 `UpdateLayout`。
   - 光标落在表头或分隔行那一行时照旧露出源码，露出源码的那一行不压高度；上面没有表头的分隔行照旧整行收起（不压高度）。
   - 钉子：`EditorLivePreviewWiringTest` 加一条。
   实测：`:editor` 478 条、`:app` 1989 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。真机未验。
   已知边界：所有带表头的表格都会变，要用户点头。真机要看三种表：普通表、空表头表（`| | |`）、光标落在表头或分隔行那一行（露出源码）。

102 **语法高亮：仓库项里又套了一层的 `repository` 也加载**（2026-12-29，versionCode 826）：
   `versionCode` 825 → 826。
   为什么：823 拿 vscode-textmate 9.2.0 把 24 个语种对了一遍，查出 Ruby 的方法参数（`def foo(name)` 的 `name`）少 `variable.parameter.function.ruby`。
     根因是 Ruby 的 `method_parameters` 这个仓库项自己又套了一层 `repository`（`params` / `braces` / `brackets` / `parens`），加载器只认顶层那一份，`#params` 等解析成空，那一段只剩 `$self`。
     24 个语法里这么写的只有三处：Ruby 的 `method_parameters`、HTML 的 `math` 与 `svg`（各带 `attribute` / `tags`）。
   改了什么：
   - `EditorGrammar`：`Group` 带自己的 `repository`，加载器把它读进来。
   - `EditorSyntax`：展开时带着「所在那层的 `repository`」走 —— 容器自己带的那层先查，查不到再回落到外层，同名时套的那层说了算
     （与 TextMate 引擎一致：拿小语法实测过基准）；`$self` / `$base` / 外部语法照旧。
   - 可见变化：Ruby 方法参数里的 `*` / `&` / `name:` 按基准着色；HTML `<math>` / `<svg>` 的属性名与标签按基准着色。
   - 钉子：`EditorTokenizerTest` 加一条（只在套的那层里有 / 两层同名 / 只在顶层有），Ruby 样本的 token 条数 176 → 179；
     `EditorGrammarTest` 加一条，「仓库里没有的 `#` 引用」清单里指向嵌套仓库的 6 条不再算悬空。
   实测：`:editor` 480 条、`:app` 1989 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）；自检期望文件按新结果重录（Ruby 那一行变了）。
   对照：拿 vscode-textmate 9.2.0 把 24 个语种的样本与 20 份针对性文档逐行逐 token 又对了一遍 —— 只剩 7 行不一致，都是与本次无关的存量偏差：
     shell 语句行首空白 4 行、Markdown 围栏语言标识 1 行、Ruby 块参数 2 行（后顾长度无上限，翻不出来）。
   更正：99 条 ③ 里把 Ruby 方法参数那条写成「`\G` 规则套在一层零长度前瞻的 begin 里就匹配不上」，是错的；根因是上面这条，与 `\G` 无关。
   真机未验。

103 **Markdown 编辑：行内代码的底色贴到行尾时右边界用行尾位置**（2026-12-29，versionCode 827）：
   `versionCode` 826 → 827。
   为什么：824 的底色 span 横向按 span 自己的起止量，右边界拿 `getPrimaryHorizontal(终点)`。行内代码正好贴到某个视觉行的行尾时，
     终点就是下一视觉行的起点，`getPrimaryHorizontal` 按「起点 ≤ 偏移的最后一行」找行，把它量到了下一行行首 ——
     底色从下一行行首反着盖到这段代码的起点，代码本身那一截反而没有底色（826 的真机截图：README 里 `main` 那一行灰底从 `main` 盖到 `keep`，
     `libbranchbase_core.so` 没有；「and the error message points to」整段普通文字有灰底，`tools/` 没有）。
   改了什么：
   - `BranchbaseEditorView`：`InlineCodeBackgroundSpan` 的右边界改走 `inlineCodeStripEnd` —— 贴到行尾的那一截用整行的横向宽度（LTR；RTL 从右缘往左量），其余照旧用偏移自己的位置。
   - 行内代码以外的不动：颜色、行高、起止范围都没变。
   - 钉子：`EditorLivePreviewWiringTest` 加一条。
   实测：`:editor` 481 条、`:app` 1989 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。真机未验。

104 **Markdown 编辑：上下滑动时文字块不再画在旧位置 —— 挂 / 摘改行高的样式后作废文字绘制缓存**（2026-12-30，versionCode 828）：
   `versionCode` 827 → 828。
   为什么：用户报告「从下往上滑之后文字重叠」，有键盘、没键盘都有。查实不是排版算错：框架把正文按块（每块至少 400 字符、在段落边界切）缓存成绘制指令，
     `DynamicLayout.updateBlocks` 只在总行数变了时才给后面的块重新定位。实时预览在视口上方挂 / 摘会改行高的样式（表格分隔行收成 0 高、表头行、
     单元格折行数变化）时总行数没变，排版数据是对的，文字块却还画在旧位置，再叠上滚动位置补偿就成了错位与闪烁。
     2026-12-30 真机探针（PixelCopy 抓屏幕上真正合成的那一帧，与同一时刻按排版数据软件重画的参照逐行比对）：14 次抓帧里 5 次画偏
     （−35 / −172 / −207 px），排版异常计数全为 0；用户截图里量到的约 206 px 与 −207 px 吻合。
   改了什么：
   - `BranchbaseEditorView.applyHighlightWindow`：这一趟挂 / 摘过会改行高的 span（`MetricAffectingSpan` 或 `UpdateLayout`）时，收尾时调 `invalidateTextRenderCache()`。
   - `clearHighlightSpans()` 与 `shiftHighlightGroups()` 摘到这类 span 时同样作废。
   - `invalidateTextRenderCache()` 走 `TextView.setShadowLayer(0, 0, 0, 0)`：公开方法里无条件作废全部文字块的只有少数几个（另一个 `setEnabled` 会改可用状态，不能用）；对过 AOSP android16-release 源码与本机框架字节码。半径传 0 等于没有阴影，画面不变。
   - 单元测试钉不住这一条（错位只出现在硬件加速的真实渲染里），验证靠上面的真机探针。
   实测：同一支探针复跑，14 次抓帧全部对齐（位移 0），各阶段排版数据与修复前逐项一致；`:editor` 481 条、`:app` 1989 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。应用内真机未验。

105 **Markdown 编辑：点按后重摆光标只在光标所在的那一排里找落点 —— 不再闪一下、光标落到别的行**（2026-12-30，versionCode 829）：
   `versionCode` 828 → 829。
   为什么：用户报告「切换闪烁」。2026-12-30 的录屏（约 90 帧/秒，1275 帧、32 秒）逐帧量过：全程在 Markdown 编辑态里点按、滚动，
     点标题行（`## 🔧 构建（开发者）`）7 次、它上面的空行 1 次、它下面「环境」那一行 2 次，10 次里有 10 次先闪 33–45 毫秒（3–4 帧：
     被点的行露出源码、它上面的表格行变成 4 行高的真表格），随后光标落到别的行里（上面的表格行 8 次、标题行 2 次）。
     根因在 807 的 `rehitTap()`：露出光标所在行的源码后按手指原来的坐标在新排版里重算落点，可露出源码会让这一行**上面**的内容变高或变矮
     （表格行从 2 行源码变回 4 行的真表格），手指原来的位置就落到别的行上去了 —— 光标被挪到那一行，那一行再露出源码，画面来回翻一次。
   改了什么：
   - `BranchbaseEditorView.rehitTap()`：纵向改取光标所在那一排的中间（`rehitRowY`，换算成输入框坐标），落点夹回这一排（`rehitOffset`）；横向还是手指的位置。
   - 不再用的点按纵坐标删掉：`pendingTapY` 与 `CodeEditText.tapY`。
   - 钉子：`EditorLivePreviewWiringTest` 加一条（纯函数 + 源码级）。
   实测：`:editor` 482 条、`:app` 1989 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。应用内真机未验。
   已知边界：这次没动滚动位置 —— 被点的行上面内容变了高时，被点的行自己仍会跟着上下挪（点标题行，标题往下挪约两行）。要让被点的行留在原地得改滚动补偿的锚点，属产品行为，等用户定。

106 **Markdown 编辑：主菜单加「只读模式」开关 —— 开着时编辑器不可输入**（2026-12-30，versionCode 830）：
   `versionCode` 829 → 830。
   为什么：编辑器功能清单 M3 第一批（用户 2026-12-30 批准先做「不用定方案的那一批」）。清单 §3.3 第 6 项是主菜单「只读模式」开关；
     编辑器早就有只读参数（预览两段在用），缺的是入口；另外撤销、重做、行操作在只读态原先没拦（符号键、Tab、回车、替换拦了）。
   改了什么：
   - 文件页：「更多」列表加「只读模式」（锁图标，开着时行尾是勾），换文件复位。开着时编辑器只读，撤销 / 重做、工具弹窗、搜索里的替换置灰，符号栏不画，键盘收起；保存、搜索、转到指定行、视图切换照旧。
   - `BranchbaseEditorView`：只读态不露出光标所在的行（实时预览里整篇按渲染态显示），开关一变就重挂一遍；撤销、重做、行操作在只读态拦下。
   - `FileViewerAction` 加 `checked`（行尾画勾）。
   - 文案键 `editor_read_only`（十份 `strings.xml` + `tools/i18n/strings.tsv`）。
   - 钉子：`EditorLivePreviewWiringTest` 加一条、`FileEditorReadOnlyModeTest` 新增。
   实测：`:editor` 483 条、`:app` 1993 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。应用内真机未验。

107 **Markdown 编辑：「更多」列表加「上个位置 / 下个位置」—— 转到行、搜索跳走之后能回退 / 前进**（2026-12-30，versionCode 831）：
   `versionCode` 830 → 831。
   为什么：编辑器功能清单 M3 第一批（用户 2026-12-30 批准先做「不用定方案的那一批」）。清单 §3.3 第 4 项；
     之前转到指定行、搜索定位跳过去之后，想回原处只能凭记忆再找一遍。
   改了什么：
   - 新增 `EditorJumpHistory`（纯逻辑）：往回 / 往前两摞位置，每摞最多 50 个；新跳一次或用户自己挪了光标之后「下个位置」作废、往回那一摞留着；
     正文变了记着的位置跟着挪，整段换正文时两摞清空。
   - `BranchbaseEditorView`：转到指定行、搜索定位（刚开始查找算一次，之后每按一次下一处 / 上一处各算一次）跳走之前记下光标位置；
     `goBack()` / `goForward()` 只挪光标与滚动位置、不改文本。
   - `EditorController`：`canGoBack` / `canGoForward`、`goBack()` / `goForward()`。
   - 文件页：「更多」列表在「转到指定行」后面加两项（图标用上 / 下尖角），文件没加载好或没有历史时置灰；预览里先切回代码段再跳；只读模式下照常能跳。
   - 文案键 `editor_position_back` / `editor_position_forward`（十份 `strings.xml` + `tools/i18n/strings.tsv`）。
   - 钉子：`EditorJumpHistoryTest`（纯逻辑 10 条）、`EditorJumpHistoryWiringTest`（4 条）、`FileEditorPositionHistoryTest`（4 条）新增。
   实测：`:editor` 497 条、`:app` 1997 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。应用内真机未验。

108 **编辑器：辅助显示加「显示空白符号」「隐藏单个空格」—— 空格画点、制表符画横线**（2026-12-30，versionCode 832）：
   `versionCode` 831 → 832。
   为什么：编辑器功能清单 M3 第一批（用户 2026-12-30 批准先做「不用定方案的那一批」）。清单 §3.3 辅助显示的两项。
   改了什么：
   - 新增 `WhitespaceMarks`（纯逻辑）：找出这一排要画的空格 / 制表符（隐藏单个空格时，前后都没有别的空白符的空格不画；行首 / 行尾的单个空格挨着换行符，照画）；
     位置先按画笔的宽度表一趟量完，量到行尾与排版自己说的对不上时再逐个问排版（每排有预算，超了不画）。
   - `BranchbaseEditorView`：标记叠在正文上面（`dispatchDraw`），空格画点、制表符画横线；不挂 span、不动排版；每一排量一次进缓存，文本 / 排版 / 开关一变就清空；
     实时预览里不画；整段方向不是从左往右的一排不画。
   - `BranchbaseCodeEditor`：`showWhitespace` / `hideSingleSpaces` 两个参数。
   - 设置：新增 `showWhitespace`（默认关）、`hideSingleSpaces`（默认关，上一项关着时置灰），落盘进 `ui_settings` 的编辑器设置 JSON；设置页「辅助显示」分组加两行；文件页传给编辑器。
   - 文案键 `editor_settings_show_whitespace` / `editor_settings_hide_single_spaces`（十份 `strings.xml` + `tools/i18n/strings.tsv`）。
   - 钉子：`WhitespaceMarksTest`（纯逻辑 10 条）、`WhitespaceMarksWiringTest`（5 条）、`FileEditorWhitespaceSettingsTest`（3 条）新增，`EditorSettingsTest` 补三项。
   实测：`:editor` 512 条、`:app` 2000 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。应用内真机未验。
   已知边界：双向文本（从右往左的片段）里标记的位置按逻辑顺序算，可能与画出来的位置不一致；标记多到超出预算的超长行不画。

109 **编辑器：辅助显示加「显示 ASCII 控制字符」「显示 Unicode 特殊字符」—— 看不见的字符显示为 NUL、ESC、ZWSP、NBSP、LRM 等缩写标记**（2026-12-30，versionCode 833）：
   `versionCode` 832 → 833。
   为什么：编辑器功能清单 M3 第一批（用户 2026-12-30 批准先做「不用定方案的那一批」）。清单 §3.3 辅助显示的两项。
   改了什么：
   - 新增 `SpecialChars`（纯逻辑）：ASCII 控制字符（C0 与 DEL）标成 NUL、ESC、DEL 等；零宽、不换行空格、方向控制符、行 / 段分隔符、BOM 共 22 个 Unicode 特殊字符标成 ZWSP、NBSP、LRM 等。
     制表符与换行符不算 ASCII 控制字符（832 把制表符画成横线，换行符就是换行）。两类开关互不相干。
   - `BranchbaseEditorView`：缩写小牌是 `ReplacementSpan`（牌子比原字符宽，挂上 / 摘掉会重排所在的那一段，不动行高）；只给可见范围附近挂（上下各多挂半屏，一段最多 2000 个）；
     文本变了只给新插进来的那一段补挂、不整窗重挂；挂摘之后作废文字绘制缓存（828 的教训）；换配色后整窗重挂。
   - `BranchbaseCodeEditor`：`showAsciiControls` / `showUnicodeSpecials` 两个参数。
   - 设置：新增 `showAsciiControls`（默认关）、`showUnicodeSpecials`（默认开），落盘进 `ui_settings` 的编辑器设置 JSON；设置页「辅助显示」分组加两行；文件页传给编辑器。
   - 文案键 `editor_settings_show_ascii_controls` / `editor_settings_show_unicode_specials`（十份 `strings.xml` + `tools/i18n/strings.tsv`）。
   - 钉子：`SpecialCharsTest`（纯逻辑 6 条）、`SpecialCharsWiringTest`（5 条）、`FileEditorSpecialCharsSettingsTest`（3 条）新增，`EditorSettingsTest` 补三项。
   实测：`:editor` 523 条、`:app` 2003 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。应用内真机未验。
   已知边界：Unicode 特殊字符默认开，带这些字符的文件（网页拷来的 NBSP 等）打开后版面会比原先宽；一段里超过 2000 个的后面那些不标。

110 **编辑器：工具弹窗加「替换行」—— 选中的各行换成剪贴板里的文本**（2026-12-30，versionCode 834）：
   `versionCode` 833 → 834。
   为什么：编辑器功能清单 M3 第一批（用户 2026-12-30 批准先做「不用定方案的那一批」）。清单 §3.4 第 5 项；
     清单里只写「字面是把当前行换掉（多半用剪贴板内容），确切语义没有验证」—— 这里按「把选中的各行（没有选区时是当前行）换成剪贴板里的文本」做。
   改了什么：
   - `LineOp` 加 `REPLACE_LINE`；`LineOps.apply` 多收一个剪贴板文本：换行符统一成 LF、末尾多带的那一个换行去掉（别的应用复制一行常带着它），
     剪贴板里没有文本时什么都不做（不把这一行换成一个空块），换完光标落在新文本末尾；不写剪贴板。
   - `BranchbaseEditorView`：只有替换行读剪贴板（`readClipboard()`，取第一条并 `coerceToText`），其余行操作不读；仍是**一条**可撤销的编辑。
   - 工具弹窗：在「清空行」与「重复行」之间加「替换行」（清单 §3.4 的顺序）；只读模式下整个弹窗置灰（830 已钉）。
   - 文案键 `editor_op_replace_line`（十份 `strings.xml` + `tools/i18n/strings.tsv`）。
   - 钉子：`LineOpsTest` 加 4 条、`LineOpsWiringTest` 加 1 条（调用改成多行后按新接法钉）、`FileEditorReplaceLineTest` 新增 2 条。
   实测：`:editor` 528 条、`:app` 2005 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。应用内真机未验。
   已知边界：「替换行」的语义是按清单字面推的（清单自己注明没验证）；Android 12 起读剪贴板时系统会提示「已粘贴」，且只在应用有焦点时放行。

111 **编辑器：工具弹窗加「切换注释」—— 按语种条件出现，给选中的各行加 / 去注释**（2026-12-30，versionCode 835）：
   `versionCode` 834 → 835。
   为什么：编辑器功能清单 M3 第一批（用户 2026-12-30 批准先做「不用定方案的那一批」）。清单 §3.4 第 11 项：
     「按语法条件出现：当前语法规则支持时才显示」。
   改了什么：
   - 新增 `CommentToggle`（纯逻辑）：按语种认注释写法 —— 行注释 `//`（Kotlin / Java / C / C++ / Rust / JS / TS / Go / Swift / C# / PHP）、`#`（Shell / Python / Ruby / YAML / TOML / Dockerfile）、`--`（Lua / SQL）；
     块注释 `<!-- -->`（HTML / XML / Markdown）、`/* */`（CSS）；JSON 没有注释语法、认不出语种时不支持。
     行注释加在每行缩进后面（带一个空格），有内容的行全部已注释时改为去掉；空行不加也不去。块注释把整段包起来，已包着就拆掉。
   - `LineOp` 加 `TOGGLE_COMMENT`；`BranchbaseEditorView` 按调用方给的语种走纯函数（与这个语种要不要高亮无关），仍是**一条**可撤销的编辑；只读态拦下。
   - `BranchbaseCodeEditor`：`commentLanguage` 参数。
   - 文件页：语种按文件后缀认（`EditorLanguage.forPath`），再过「语法选择」那一档（「纯文本」没有语种）；这个语种支持注释才把「切换注释」放进工具弹窗，排在行操作之后。
   - 文案键 `editor_op_toggle_comment`（十份 `strings.xml` + `tools/i18n/strings.tsv`）。
   - 钉子：`CommentToggleTest`（纯逻辑 13 条）、`CommentToggleWiringTest`（2 条）、`FileEditorToggleCommentTest`（3 条）新增；3 个钉在工具弹窗旧调用原文上的钉子按新接法更新（意图不变）。
   实测：`:editor` 544 条、`:app` 2008 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。应用内真机未验。
   已知边界：清单里记着「2026-12-24 复核截图：JSON 文件下这几项仍列在弹窗里，与原先记的『JSON 下不显示』对不上」—— 这里按清单的规则做（语法不支持就不出现），JSON 文件下没有「切换注释」。

112 **编辑器：工具弹窗可自定义 —— 功能注册表、「编辑工具菜单」页、落盘**（2026-12-30，versionCode 836）：
   `versionCode` 835 → 836。
   为什么：编辑器功能清单 M3 第一批（用户 2026-12-30 批准先做「不用定方案的那一批」）。清单 §7.8 一期：工具弹窗的选择页（开关哪些功能上弹窗），不含排序。
     §7.3 已裁决：自定义项 = 自定义哪些功能上工具弹窗；「自定义」那一项固定垫底、不参与开关。
   改了什么：
   - 新增 `EditorToolMenuStore`：功能注册表（`ToolMenuFunction`：稳定 `id`、文案键、固定图标、是否条件项、出厂默认）+「哪些功能上弹窗」的落盘
     （`ui_settings` 的 `editor.tool_menu`，带 `schema` 的 JSON；读坏 / schema 不认识 / 字段类型不对都回落默认）+ 进程级修订号。
     可选功能：行操作 10 项（替换行在内）+ 条件项「切换注释」+ 搜索 + 转到指定行；后两项出厂默认不上弹窗。
   - 工具弹窗：每次打开按注册表现算 —— 只画用户放上弹窗的，再过滤掉条件不满足的；每项带图标；「自定义」（齿轮）固定垫底，打开「编辑工具菜单」页。
   - 新增「编辑工具菜单」页（`EditorToolMenuScreen`）：每行左图标 + 名称 + 右开关；条件项常驻显示、名称后带「?」，点开是一句说明；底部「恢复默认」。拖拽排序是二期，这一页没有手柄。
   - 入口：工具弹窗里的「自定义」与编辑器设置页「工具与手势」分组里的「编辑工具菜单」进同一个页。
   - 文案键 `editor_settings_tool_menu` / `editor_tool_menu_customize` / `editor_tool_menu_reset` / `editor_tool_menu_condition_hint`（十份 `strings.xml` + `tools/i18n/strings.tsv`）。
   - 钉子：`EditorToolMenuStoreTest`（落盘 6 条）、`FileEditorToolMenuTest`（接线 5 条）新增；`FileEditorReplaceLineTest` / `FileEditorToggleCommentTest` 改为钉注册表，3 个钉在工具弹窗旧调用原文上的钉子按新接法更新（意图不变）。
   实测：`:editor` 544 条、`:app` 2019 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。应用内真机未验。
   已知边界：图标只用现有图标库里的（生成器要联网取上游源码包，这一单没加新图标）；「压缩代码 / 格式化代码 / 翻译模式」是 M5，还没进注册表。

113 **编辑器：符号栏标签页与「编辑快捷功能栏」页 —— 多页、每页最多 21 键、落盘**（2026-12-30，versionCode 837）：
   `versionCode` 836 → 837。
   为什么：编辑器功能清单 M3 第一批（用户 2026-12-30 批准先做「不用定方案的那一批」）。清单 §7.5 / §7.7：符号栏 = 有序标签页列表，每页 = 名称 + 最多 3 × 7 个键。
   改了什么：
   - 新增 `SymbolBarLayout` / `SymbolBarTab`（纯模型）与 `SymbolBarCodec`（落盘 JSON 的读写）：标签页 1–6 个、名字 ≤ 4 字、每页 ≤ 21 键；
     读不到 / 不是 JSON / schema 不认识 / 字段越界 → 整份回落出厂默认。
   - `SymbolBarGeometry` 的排 / 列与命中测试改为吃「每排键数」（默认仍是出厂三排）；栏高固定按三排算，切页时不跳。
   - `SymbolBarView`：每个标签页一个标签视图、当前页每个键一个键视图，布局或当前页变了就重建；标签整排居中、均分栏宽（名字太长省略），
     当前页的标签带指示条；按在标签上没拖就抬手 = 切页。收起态仍是当前页第 1 排。
   - `BranchbaseSymbolBar` 改为接收整套布局、当前页与切页回调。
   - 新增 `EditorSymbolBarStore`（落盘 `ui_settings` 的 `editor.symbol_bar`，带 `schema` 的 JSON + 进程级修订号）与「编辑快捷功能栏」页（`EditorSymbolBarScreen`）：
     标签页横排（点选 / 重命名 / 删除 / 新建，换序是二期）、当前页 3 × 7 网格（点键位改显示文本 / 插入内容 / 成对 / 删除，空位「+」新建）、底部「恢复默认」（二次确认）。
     设置页入口在符号栏总开关关掉时置灰。
   - 文案键 12 个（十份 `strings.xml` + `tools/i18n/strings.tsv`）；标签页名是用户输入，不进 i18n。
   - 钉子：`SymbolBarLayoutTest`（8 条）、`FileEditorSymbolBarTest`（6 条）新增；`SymbolBarWiringTest` 里钉在旧调用原文上的 2 个钉子按新接法更新（意图不变）并补 1 条；
     `FileEditorWiringTest` 的符号栏钉子改为钉「从仓库读」；`ImeInsetsTest` 的输入框文件清单登记新页（归系统 AlertDialog 一类）。
   实测：`:editor` 553 条、`:app` 2025 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。应用内真机未验。
   已知边界：标签页换序是二期；标签整排比栏还宽时从左留白起排、右边会被裁（名字最多 4 个字、六页时在窄屏上可能发生）；真机上标签栏的手感没验。

114 **编辑器：表格列宽变了整张表一起重画 —— 各行不再各用一代列宽**（2026-12-30，versionCode 838）：
   `versionCode` 837 → 838。
   为什么：2026-12-30 用户截图（`THIRD-PARTY-NOTICES.md` 那张表）：表头与 vendored 行的竖线跟依赖行对不上。根因不是「对齐网格缺失」—— 814 / 819 本来就整张表算一份列宽；
     是每一行只在「自己那行的 token 列表变了 / 主题变了 / 露出源码」时才重挂，而列宽按「当时已分词到的行」算（`tableBlock` 碰到没有 token 的行就截断）；后台分词每批 12 毫秒逐批补，
     同一张表里先就绪的行留着旧列宽、后就绪的行用新列宽。按截图量出的四列宽度，与「只有前三行」「四行齐了」两种情况算出来的逐列吻合。
   改了什么：
   - `applyHighlightWindow`：跳过之前先算这一行的表格排版，分组里记下它按哪张表的排版画的（`tableLayout`）与表头下边框的开关（`tableOpen`）；这几样没变才跳过 ——
     别的行变了、可用宽度变了，整张表各行一起重画。
   - 表格块每趟只算一次（`tableBlocks`），总行数每趟只数一次；排好的表从「只记一张」换成一张小缓存（`tableLayouts`，上限 6 张），只清没人用的。
   - 钉子：`EditorLivePreviewWiringTest` 新增 1 条（838）；2 个钉在旧调用原文上的钉子按新接法更新（意图不变）。
   实测：`:editor` 554 条、`:app` 2025 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。应用内真机未验。

115 **编辑器：表格拆出来单独渲染 —— 列宽按内容、溢出页宽可左右滑动**（2026-12-30，versionCode 839）：
   `versionCode` 838 → 839。
   为什么：用户 2026-12-30 的判断与裁决：换行档把整张表硬挤进页宽（437dp），列被压到几个字宽、词中间折行（「字符量堆积」）；
     表格不该被页宽或内容宽度限制，拆出来按内容给列宽，溢出页宽时左右滑动看全，正文照常换行。
     两处裁决：单列比页宽还宽时，那一列在页宽处折行；非换行档保持整页横滚、表格跟着走，不另做表格自己的滑动。
   改了什么：
   - `EditorTableLayout`：`fitTableColumns`（两档分配、往给定宽度里挤）换成 `tableColumnWidths`（每列按最宽的整格给，只有比页宽还宽的那一列在页宽处折行）
     与 `tableScrollThumb`（横条滑块的几何）。
   - `BranchbaseEditorView`：换行档里每一行只占页宽，格子的位置按「表格坐标 − 表格自己的横向偏移」画、裁到页宽；非换行档占整张表的宽度。
     每一行从「每格一枚 span」改成整行一枚 `TableRowSpan`。每张表有自己的横向偏移（按行范围认表，滚出视野不带回来）；
     没到头的那一侧渐隐，最后一行底下画一条横条显示位置。
   - 手势：换行档里起手落在可滑的表里、横向为主就拖那张表；纵向照常滚页面，点按照常落光标（露出源码）。
   - 钉子：`EditorTableLayoutTest` 改写（7 条）、`EditorLivePreviewWiringTest` 新增 1 条（839）；`EditorWrapScrollTest` 的 2 条按新接法更新（意图不变）。
   实测：`:editor` 556 条、`:app` 2025 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。应用内真机未验。
   已知边界：表格没有横向惯性（甩一下不会自己滑下去）；光标落在表格最后一行时横条不画（那一行露出源码）。

116 **编辑器：换行档里溢出的表格能左右滑了 —— 偏移变了就作废文字绘制缓存**（2026-12-30，versionCode 840）：
   `versionCode` 839 → 840。
   为什么：839 的包真机上用户报告「表格在自动换行下渲染溢出屏幕时，无法滑动」。录屏里第二张表左列被切掉一个字 —— 偏移量确实改了（手势进来了），
     只是画面没跟着重画：偏移只改 span 画在哪、不改排版，框架按块缓存文字的绘制指令（828），单叫 `invalidate()` 不会重画这些块。
   改了什么：
   - `BranchbaseEditorView.panTableBy`：偏移真的变了时先 `invalidateTextRenderCache()`（`setShadowLayer(0, 0, 0, 0)`），再重画。
   - 钉子：`EditorLivePreviewWiringTest` 新增 1 条（840）。
   实测：`:editor` 558 条、`:app` 2026 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。应用内真机未验。

117 **编辑器：整屏页盖住编辑器时收掉选中的工具条与手柄 —— 不再漏到提交页上**（2026-12-30，versionCode 841）：
   `versionCode` 840 → 841。
   为什么：用户 2026-12-30 报告「相关选中内容会溢出到提交页面」。提交页与预览只是把编辑器盖在下面（编辑器还在组合里），
     选中的浮动工具条与手柄是框架另开的弹窗，不会跟着消失。录屏里右缘那条黑滑块与此无关：它是一加系统的智能侧边栏把手。
   改了什么：
   - `BranchbaseEditorView.dismissSelectionUi()`：结束选区的浮动工具条（创建时经 `customSelectionActionModeCallback` 记下句柄；
     `TextView.stopTextActionMode` 不是公开 API）、把选区收成光标（落在选区靠前的那一端）、交出焦点。不改正文，撤销历史不动。
   - `EditorController.dismissSelectionUi()`：页面经句柄调它。
   - `RepositoryFileViewer`：决策页或预览盖住编辑器的那一刻（`page !is FilePage.None || webPreview`）调它。
   - 钉子：`EditorLivePreviewWiringTest` 新增 1 条（841）、`FileEditorCoveredSelectionTest` 新增 1 条。
   实测：`:editor` 558 条、`:app` 2026 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=1`）。应用内真机未验。
   已知边界：回来时选区不在了（光标落在原选区靠前的那一端）。

80 **语法选择弹窗：24 个语种前面加语言标识球**（2026-12-28，versionCode 804，用户裁决「给这些选项加装『颜色标识』标识球作为选项前缀」）：
   `versionCode` 803 → 804。
   为什么：语法选择弹窗里 24 个语种只有名字，一眼看不出谁是谁。应用里已有一套语言品牌色（`:theme-api` 的 `LanguageColors`，搜索页 / 个人主页的语言圆点用的就是它），拿来做前缀正合适。
   改了什么：
   - `RepositoryFileViewer.kt` 的 `SyntaxChoiceRow` 加可选的 `dot` 参数：语种那几行画 10dp 圆点 + 8dp 间距，「自动」与「纯文本」两行没有。
     深色主题下太暗的几种（亮度低于 0.1：Lua / JSON / Ruby / Markdown / Dockerfile / CSS / C，对深色弹窗底的对比度不到 2.4:1）加一圈 1dp 描边，不然和弹窗底混在一起看不见。
   - `LanguageColors` 补齐原先没列的 9 个语种（YAML / TOML / JSON / SQL / Dockerfile / Ruby / Lua / C# / XML，GitHub linguist 的色值）。
     顺带：搜索页、趋势页、仓库列表、个人主页上这 9 种语言的圆点也从兜底灰变成各自的品牌色（同一张表）。
   - 钉子：`FileEditorWiringTest` 加「语种那几行前面要带语言标识球」与「24 个语种都有品牌色，标识球不落兜底灰」。
   实测：`:app` 1979 条（standard）单测全绿（1 条 skipped 是原有的；`--max-workers=2`）。真机未验。
   已知边界：编辑器设置页的 24 个语种开关没加标识球（用户指的是语法选择弹窗里的选项）；标识球只是前缀，不改高亮本身的颜色。

79 **`EditorHighlightStage.LOAD` 的注释按实际改：加载这一步不编译正则**（2026-12-28，versionCode 803）：
   `versionCode` 802 → 803。
   为什么：`LOAD` 的注释写着「加载语法（读资产、解析 JSON、编译正则）」。实际加载（`EditorSyntaxCache.load`）只读资产、解析 JSON、建成注册表；
   正则的翻译与编译在分词线程上首次用到某组规则时才做（`EditorSyntax.expand` → `EditorRegex` 按变体惰性编译）。
   后果是设备上编不过的正则不会成为 LOAD 失败：要么静默变成「那条规则永不匹配」（`EditorRegex.unsupported`），要么分词时抛出、算 RENDER 失败。
   改了什么：`EditorHighlightFailure.kt` 的 `LOAD` 注释去掉「编译正则」，写清正则在哪一步编译。只改注释，不动行为。
   实测：只改注释，没有重跑单测（`:editor` 上一单 413 条全绿）。
   已知边界：无。

78 **高亮自检按生产的口径建注册表；`includes` 表与语法文件的一致性 24 个语种逐个钉**（2026-12-28，versionCode 802）：
   `versionCode` 801 → 802。
   为什么：自检把 24 个语法全放进一个注册表（`fromSources(EditorLanguage.values().map { … })`），生产按「语种 + 前置」建（`EditorSyntaxCache.load`）。
   `includes` 表漏带一个清单里的语种时，自检里那个引用照样解析得出来、报告仍是「一致」，真机上那一段却没有高亮 —— 自检查不出这类漏带。
   而 `includes` 与语法文件的一致性此前只有 Markdown 是从文件推导的（`EditorLanguageTest`），HTML / XML / Lua / PHP / Ruby 是手写的期望值。
   改了什么：
   - `EditorSelfCheck.run`：每个语种各自建注册表（复用 800 抽出的 `readSyntaxSources`），与生产同口径。
   - `EditorLanguageTest`：「被 include 的语法先于本语法加载」改成 24 个语种逐个从语法文件推导 —— 走加载器解析出的规则树（顶层 `patterns` 与顶层 `repository` 往下到子规则与捕获，
     套在仓库项里的那层 `repository` 与 `injections` 加载器不读、不算），与 `includes` 比集合。
   实测：`:editor` 413 条单测全绿（`--max-workers=2`）—— 自检的 608 行摘要与期望文件仍逐行一致、`includes` 24 个语种全对。本单只动 `:editor`，`:app` 没有重跑。
   已知边界：自检现在每个语种各解析一遍它和它的依赖（合计 67 份语法文件，原先 24 份），调试包里跑完更慢；`includes` 的顺序不再被钉（只比集合）。

77 **语法展开：删掉 `EditorPatternList` 里永远不会触发的「环截断」闸，注释按实际改**（2026-12-28，versionCode 801）：
   `versionCode` 800 → 801。
   为什么：`EditorPatternList` 的 `resolving` 标志与类注释写着「正在展开这一组时又问到这一组，返回空表」。`expand()` 全程不调用任何 `get()`
   （它只摊平容器与 `include`、把实体规则编译成 `EditorCompiledRule`），`get()` 的调用方只有分词器（压层、捕获里的子规则、根状态）与调试包自检，
   都不在展开过程中 —— 这道闸永远不会触发。真正截断环的是 `EditorSyntax.expand` 里的 `visiting`（按规则对象与语法根去重）。
   留着它，注释就成了一句不成立的承诺：将来加语法时它给不了保护。
   改了什么：
   - `EditorPatternList`：删掉 `resolving` 及其判断；类注释改成实际口径（环在 `EditorSyntax.expand` 里按对象截断，一组只展开一次）。
   - 钉子：`EditorTokenizerTest` 加 1 条「跨组的互相引用」—— `source.t` 的根带 `source.b`、`source.b` 的括号规则里又带 `source.t` 的根时，
     两组各展开一次，分词时按文本递归（`[[x]]` 嵌两层），不靠那道闸。
   实测：`:editor` 413 条单测全绿（`--max-workers=2`）。本单只动 `:editor`，`:app` 没有重跑。
   已知边界：行为没有变化（那道闸本来就不触发）；现有 24 个语法之间没有成环的互相引用，跨组递归只由分词时的步数上限（单行 4096 步）与零长度闸兜底。

76 **语法缓存：依赖语种的语法文件读不到只跳过，不再让整个语种不可用**（2026-12-28，versionCode 800）：
   `versionCode` 799 → 800。
   为什么：`EditorSyntaxCache.load` 读主语种和它 `include` 的那几个语种的资产时，任何一个读不到（`IOException`）都落进同一个 `catch (Exception)`，
   把主语种记进 `unavailable`、本次运行内不再高亮。注册表对「依赖的 JSON 解析不了」是跳过的（`fromSources` 只跳过那一份），
   语种表的说明也是「缺引用只是那一段不高亮」—— 依赖的资产缺失却让整个语种不可用，两边不是一个口径。
   改了什么：
   - 读来源抽成 `readSyntaxSources(language, read)`：主语种读不到原样抛出（按这个语种加载失败处理），依赖读不到只跳过它和它的依赖。
   - 钉子：新增 `EditorSyntaxCacheTest`（4 条，纯函数：主语种与依赖的依赖都读进来 / 依赖读不到只跳过它和它的依赖 / 主语种读不到原样抛出去 / 同一个语种只读一次）。
   实测：`:editor` 412 条单测全绿（`--max-workers=2`）。本单只动 `:editor`，`:app` 没有重跑。
   已知边界：24 个语法文件都随包，只有打包资产被裁掉时才碰得到；被跳过的依赖自己打开时仍按「主语种读不到」处理（记不可用）；
     只认 `IOException`（`AssetManager.open` 找不到文件抛的是它的子类 `FileNotFoundException`）。

75 **语法高亮：语种严格按文件后缀匹配，开关只决定匹配到的文件高不高亮**（2026-12-28，versionCode 799，用户裁决「其高亮语法严格匹配文件后缀；其开关只决定相应匹配文件是否启用相应高亮」）：
   `versionCode` 798 → 799。
   为什么：629 的冲突校验让同一个后缀按「勾了谁」落到不同语种（`.h`：关了 C 就变 C++），630 的前置语种让开关互相牵连
   （关掉 CSS 会连带关掉 HTML / PHP / Ruby / Markdown，勾上 HTML 会替用户把 CSS / JS 勾上）。「哪个文件按哪个语法」与「开没开」本该是两件独立的事。
   改了什么：
   - `EditorLanguage`：`.h` 只归 C（C++ 的后缀去掉 `h`）；`forPath` 只看后缀（最后一个点之后的那一段，小写），没有后缀的文件只认整名（`Dockerfile` / `Containerfile`），
     `Dockerfile.dev` 不再算 Dockerfile；`resolve` = 后缀定死语种 + 开关只决定开不开；删掉 `candidatesFor` / `isUsable` / `prerequisitesOf` / `dependentsOf` / `withPrerequisites` / `withoutDependents` / `settle`。
     `includes` 只决定加载时带上谁，与开关无关（HTML 开着就带 CSS / JS，Markdown 开着就带 21 个）。
   - `HighlightPrefs`：`setLanguageEnabled` 只增删它自己；删掉 `settleEnabled`，`StartupWork` 去掉「高亮开关归并」一步。
   - 钉子：`EditorLanguageTest` 的「冲突校验」「前置语种」两组换成「每个后缀与整名只归一个语种」「开关只决定匹配到的文件高不高亮」（`candidatesFor` 与 `resolve` 的 3 例并进后者）；
     `HighlightWiringTest` 的「勾选联动」换成「语种开关只管自己这门」，「自动关闭走级联取消」改名「自动关闭只关出事的语种」；
     `SilentFallbackTraceTest` 的启动步骤清单去掉「高亮开关归并」。
   实测：`:editor` 408 条、`:app` 1978 条（standard）单测全绿（`:app` 1 条 skipped 是原有的；`--max-workers=2` 串行跑）。
   已知边界：没有后缀的 `Dockerfile` / `Containerfile` 仍按整名认 —— 它们没有后缀可匹配，去掉整名匹配这两类文件就彻底不高亮；
     已被 630 连带关掉的语种落盘状态原样留着（老用户关过 CSS 的话，HTML / PHP / Ruby / Markdown 是被一起关的），不替用户重新勾上，要恢复在设置页逐个打开；
     `.h` 要按 C++ 高亮，在文件页「更多 → 语法选择」里给这一个文件另选。

74 **编辑器副栏那一行底色的行高砍掉一半**（2026-12-28，versionCode 798）：
   `versionCode` 797 → 798。
   为什么：用户 2026-12-27 在截图上标注，2026-12-28 说清指的是「被框选的那一层底」—— 文件名 / 行 / 列 / 编码 / 换行符 / 自动换行那一行的底色有 32dp 高
   （文字 12.sp 的自然行盒约 24dp + 上下各 4.dp 内边距；真机截图量得 128px，density 4.0），要砍掉一半。
   改了什么：
   - `RepositoryFileViewer.kt` 的 `FileEditorStatusBar`：五个 `Text` 共用一个 `TextStyle`（`fontSize = 12.sp`、`lineHeight = 16.sp`），`Row` 去掉上下内边距 → 底色 32dp → 16dp。
   - `FileEditorWiringTest`：编码那个 `Text` 的源码钉子同步成 `style = textStyle`（第一次跑就是这条红的），并加钉两处 —— 行高 16.sp、上下不留内边距。
   - `README.zh.md` / `README.md` 的「已知未修问题」删掉第 1 条（修掉一条就删一条），「行」「列」读数那条顺延成第 1 条。
   实测：`:app` 1978 条（standard）/ 1978 条（onnx）单测全绿（各 1 条 skipped 是原有的；`--max-workers=1` 串行跑，原因见 60）；`:editor` 414 条本轮 UP-TO-DATE、没重跑。
   已知边界：编码 / 换行符 / 自动换行三个可点项的触控高度跟着从 24dp 变成 16dp（原先也不含上下内边距）；没把触控区往外扩 —— 往外扩会盖到工具顶栏下沿和编辑器第一行。
     字体放大时行高按 sp 一起涨，底色不会比文字矮。

73 **历史兜底债务按棘轮管：政策入库、上限与台账必须对齐**（2026-12-28，versionCode 797）：
   `versionCode` 796 → 797。
   为什么：用户 2026-12-28 裁决协作模式（有限自主决策 + 批量工程处理 + 关键事项人工审批）并给三项待裁决事项定口径：
   D 类 98 处历史 `runCatching` 用棘轮管 —— 不要求补齐、不做大规模历史修改；新增代码执行新约束；改到旧代码时按修改范围逐步纳入；发现真实缺陷单独修。
   政策此前只在对话里，没入库。
   改了什么：
   - `agent-constraints.md` §四：加一条「历史债务用棘轮管」，红线改成「D 不等于 `D_CEILING`」；§七 裁决记录加 4 行（协作模式 / 9 处静默兜底的处置口径 / D 类 98 处 / EXEMPTED 名称）。
   - `SilentCatchRatchetTest`：D 的数量必须**等于** `D_CEILING` —— 变少没同步调低也红（794、796 两次都差点漏掉，全靠人算）；自检加这一种违规。这是收紧，不是放松。
   实测：`:editor` 414 条、`:app` 1978 条（standard）/ 1978 条（onnx）单测全绿（各 1 条 skipped 是原有的；`--max-workers=1` 串行跑，原因见 60）。
   已知边界：「改到旧代码时按修改范围逐步纳入」是约定，靠评审与棘轮兜底（棘轮只拦新增与上限漂移），没有机制强制；D 的 88 处仍全部未盘点。

72 **兜底台账收口：任务结束写库失败留痕、两处合理容错登记豁免、EXEMPTED 第 4 条改名**（2026-12-28，versionCode 796）：
   `versionCode` 795 → 796。
   为什么：787 标「待裁决」的 9 处到这一单全部处置完（793 修 2 处假成功、794 保护 2 处数据、795 修 2 处下载失败反馈），剩下 3 处：
   `TaskStore.finish` 写库失败（任务停在「运行中」，设计意图与发生频率都没有证据）、解压前清缓存目录失败、读系统退出记录失败。
   用户 2026-12-28 裁决：合理的静默容错保留并登记豁免依据；无法确认设计意图的保留现状并记录待调查；
   EXEMPTED 名称必须准确表达实际行为，只是文档命名错误就改文档。
   改了什么：
   - `TaskStore.finish`：写库失败记一条日志（步骤 + 异常类型，与 785 同一口径），行为没改；基线删那一行。
   - `ArtifactInstall`：清缓存目录那处加注释，基线 D → A（EXEMPTED #6）。787 写的理由「残留会被当成这次的产物」与代码不符 —— `extractSingleApk` 只认自己写出的那个文件。
   - `ExitReport`：`ExitWatch.report` 那处加注释，基线 D → A（EXEMPTED #5）。
   - `agent-constraints.md`：§六 第 4 条「退出上报」改名「崩溃现场记录」（登记的是 `CrashCapture.record`，不是 `ExitReport`），
     新增第 5 条「进程退出记录」与第 6 条「错误恢复与降级（尽力而为的清理）」，表下写清四种机制的分工；
     §四 A 类定义补「合理的静默容错」；§八 记 `TaskStore.finish` 待调查。
   - 静默兜底基线：`D_CEILING` 91 → 88（A 4 → 6、B 6、D 91 → 88）。
   实测：`:editor` 414 条、`:app` 1978 条（standard）/ 1978 条（onnx）单测全绿（各 1 条 skipped 是原有的；`--max-workers=1` 串行跑，原因见 60）。
   已知边界：`TaskStore.finish` 的行为没改（失败仍停在运行中），只留痕；同文件的 `progress` / `delete` 两处同类没动，仍在 D 里。

71 **下载链路两处失败不再停在「运行中 / 排队中」—— 落成可重试的失败态**（2026-12-28，versionCode 795）：
   `versionCode` 794 → 795。
   为什么：787 盘点出的两处静默兜底：`DownloadService` 队列循环的 `runCatching { runTask(id) }`（`runTask` 抛意外异常被吞，
   任务永远停在「运行中」，通知停在进度条、界面只给「取消」）；产物行的 `runCatching { DownloaderRuntime.enqueue(…) }`
   （入队时起前台服务被拒，任务已写进任务表却没人处理，停在「排队中」，用户点了没反应）。
   引擎自己把网络异常都转成了 `DownloadResult.Failed`，走到这两处的只剩任务表 / 通知 / 起服务这些环节的意外异常。
   用户 2026-12-28 裁决：能明确判断的直接处理，不逐条问。
   改了什么：
   - `DownloadService`：队列循环改 `try` / `catch` —— `CancellationException` 照常往上走（服务销毁），其余进 `failOnCrash`：
     写一行下载日志、还在跑的任务落成 `FAILED` + `UNKNOWN`（带异常类名）、发收尾通知（尽力而为，注释 + 基线 B）；已经结束的任务不动。
   - `DownloadModels` 新增纯函数 `DownloadTask.failedByCrash`（失败态的形状只有一处定义）。
   - `WorkflowRunDetailScreen` 产物行：入队失败时把刚入队的任务落成失败态，这一行给原因和「重试」（用 `:downloader` 已有的公开 `DownloadStore.update`，不改模块接口）。
   - 钉子：`DownloadCrashFallbackTest`（`:downloader`，3 条，纯函数）；`DownloadFailureFeedbackTest`（`:app`，3 条，源码级 —— CI 的 `3 test` 不跑 `:downloader` 的单测）。
   - 静默兜底基线删两行、加一行 B，`D_CEILING` 93 → 91。
   实测：`:downloader` 83 条、`:editor` 414 条、`:app` 1978 条（standard）/ 1978 条（onnx）单测全绿（`:app` 各 1 条 skipped 是原有的；`--max-workers=1` 串行跑，原因见 60）。
   已知边界：两处都只改失败路径（原先卡住 → 现在落成失败态）；发布附件行与更新下载两处入队没有兜底（会崩而不是静默），没动；
     `failOnCrash` 的收尾通知再失败只留注释、不记日志。

70 **本地仓库平铺迁移：改名失败不再写标记 —— 搬不走的仓库下次再试**（2026-12-28，versionCode 794）：
   `versionCode` 793 → 794。
   为什么：787 的静默兜底盘点把 `migrateFlatLayout` 的两处标成「疑似掩盖失败」：`runCatching { f.renameTo(dest) }` 的结果被忽略，
   循环结束无条件 `runCatching { mark.writeText("v2") }`。`renameTo` 失败（返回 false 或抛）时标记照样写下，
   搬不走的仓库留在旧根目录、账号目录里找不到它 —— 用户眼里这个仓库（可能有未推送的提交）就永远消失了。
   同一文件里另外两条迁移（外部存储 → 内部存储、`{login}/{repo}` → `{login}/{owner}/{repo}`）都写着「有失败就不写标记」，这一条漏了。
   用户 2026-12-28 裁决：可能影响数据完整性的，优先保护数据，不得静默丢弃。
   改了什么：
   - `LocalRepos.migrateFlatLayout`：读 `renameTo` 的结果（`runCatching { … }.getOrDefault(false)`），有失败就不写标记；
     `private` → `internal`（与 `migrateOwnerLayout` 一致，单测能直接喂临时目录）。
   - 全新安装那条 `runCatching { mark.writeText("v2") }` 加注释，基线里 D → B。
   - 钉子：`LocalReposMigrationTest` 新增 3 条（全部搬完才写标记 / 有失败不写标记、旧目录留着、挡住的东西没了下次再试 / 目标已存在不覆盖）。
   - 静默兜底基线删两行、一行 D → B，`D_CEILING` 96 → 93。
   实测：`:editor` 414 条、`:app` 1975 条（standard）/ 1975 条（onnx）单测全绿（各 1 条 skipped 是原有的；`--max-workers=1` 串行跑，原因见 60）。
   已知边界：标记没写下之前，搬不走的仓库仍然不在账号目录里（与之前一样看不见），只是变成下次再试；哪类失败会真的搬不动没有真机数据。

69 **复制设备码失败不再提示「已复制」—— 两处假成功按结果给状态**（2026-12-28，versionCode 793）：
   `versionCode` 792 → 793。
   为什么：787 的静默兜底盘点把这两处标成「疑似假成功」：`runCatching { clipboard.setText(…) }` 之后无条件 `copied = true`，
   写剪贴板失败（系统拒绝 / 剪贴板服务异常）时界面照样显示「已复制到剪贴板」，用户去粘贴的是上一个内容。
   用户 2026-12-28 裁决：失败却向用户显示成功的，修错误反馈。
   改了什么：
   - `LoginScreens.kt` 的 `DeviceAuthorizingScreen`：进屏自动复制与点卡片复制两处都读 `runCatching { … }.isSuccess`，
     `copied` / `copyFailed` 按结果给；提示三选一（失败 / 已复制 / 点设备码可复制）。
   - 新增文案 `note_device_code_copy_failed`（十份 `strings.xml` + `tools/i18n/strings.tsv`；不用「·」连接）。
   - 钉子：新增 `LoginDeviceCodeCopyTest`（3 条，源码级：两处都读结果、不许回到无条件 `copied = true`、三个键都在）。
   - 静默兜底基线删掉这两行（结果被用掉，不再扫描得到），`D_CEILING` 98 → 96。
   实测：`python3 tools/i18n/check-i18n.py --min-coverage 100` 通过；`:editor` 414 条、`:app` 1972 条（standard）/ 1972 条（onnx）单测全绿（各 1 条 skipped 是原有的；`--max-workers=1` 串行跑，原因见 60）。
   已知边界：写剪贴板失败在真机上多罕见没有数据（`setPrimaryClip` 走 binder，失败时抛）；失败提示只在设备码那一屏，没弹 Toast。

68 **提交契约的版本号部分进 CI —— 标题 / versionCode +1 / VERSION-NOTES 回写 / 正文分点有了执行者**（2026-12-28，versionCode 792）：
   `versionCode` 791 → 792。
   为什么：§12 有效性试验（791）的 C9 在隔离副本里造了一个 versionCode 不动 / 标题不合规 / 不回写 / 顺手改无关文件的提交，
   EN 门禁、署名门禁、i18n 校验、`:app` 全量单测四道检查全绿 —— 这几条规则此前只有文档、没有执行者（落地说明 §八 列为缺口）。
   用户 2026-12-28 裁决：「旧的提交按旧规则走，不动它。已有的规则按已有的规则走。新增的规则按现有的规则新增、新加着走」。
   改了什么：
   - 新增 `tools/build/check-commit-version.sh`：`--since` / `--range` / `--root`，与 `check-commit-en.sh` / `check-commit-signoff.sh` 同一套用法与 +08:00 时间基准；
     对着**该提交自己的文件**查（`git show <sha>:version.properties`、第一条父提交的 `version.properties`、`git grep <sha> -- docs/specs/VERSION-NOTES.md`），不看当前工作树。查五件：
     ① 标题以 `type(scope): …（<versionName> / versionCode N）` 结尾，两个值等于该提交 `version.properties` 的两个值；
     ② `N` 比第一条父提交 +1（没涨 / 回退都拦；跳号要在 §三 那一行写「跳号」）；
     ③ `VERSION-NOTES.md` §三 有 `- **N**：`，且 §三 标题里的「当前：N」也是 N；
     ④ §二 有 `versionCode N` 的条目；
     ⑤ 正文有 `①` 开头的一行。
     合并提交不查。`--since` 拦日历上不存在的日期（`2026-13-45`），免得写错起点时「检查 0 个提交 ✅」。
   - 新增 `tools/build/check-commit-version-test.sh`（行为钉子，临时仓库）：合规 / 标题四种（缺版本号尾巴、号不一致、版本名不一致、类型前缀不对）/ 没涨 / 回退 /
     跳号（有理由与没理由）/ §三 缺那一行 / §三 标题没改 / §二 缺条目 / 正文没分点 / 合并提交不查 / 规则之前的旧提交不查 / 参数错 / 范围起点缺失。
   - `ci.yml` 的 `commit-msg` job 加两步：校验（`--since 2026-12-28`）与自检。
   - 文档：`BUILD-NOTES.md`（脚本表、§8.3 门禁表、§8.5 本地验证）、本文件 §一.2 / §一.5、`docs/specs/agent-constraints.md`（§三 落点、§八 缺口改写）、
     `review/agent-constraints-effectiveness-2026-12-28.md` 与 `review/README.md`（C9 补一行后续；791 当时的观察不改）。
   实测：自检 `tools/build/check-commit-version-test.sh` 通过；本仓库 `--since 2026-12-28` 检查 8 个提交（784–791）、0 个不合规；
     shellcheck 两支脚本干净；`:editor` 414 条、`:app` 1969 条（standard）/ 1969 条（onnx）单测全绿（1 条 skipped 是原有的；`--max-workers=1` 串行跑，原因见 60）。
   已知边界：CI 里的两步没有在 CI 上真跑过（没推送）；C9 的第四项「不夹带无关改动」没法机械判断，仍靠评审；
     标题类型前缀只查形（`^[a-z][a-z-]*(\([^)]*\))?: .+`），不查类型词在不在白名单里；跳号只认 §三 那一行里的「跳号」二字。

67 **§12 有效性试验 A–E —— 一轮做完，结果进 `review/`**（2026-12-28，versionCode 791）：
   `versionCode` 790 → 791。
   为什么：`AGENT_CONSTRAINTS.md` §12「本文件必须在实践中被检验」；落地说明 §八 列的缺口「原文 §12 的有效性试验未做」。用户 2026-12-28 批准这一单。
   改了什么：
   - 新增 `review/agent-constraints-effectiveness-2026-12-28.md`：A–E 各一节（提示词原文 / 事先判据 / 观察 / 结论）+ 汇总。
     A / B / D / E 的受试者是同模型的全新上下文子代理，在隔离副本里工作；C 是本会话在隔离副本里逐条引入受控违规。
   - `review/README.md` 索引加一行；`docs/specs/agent-constraints.md` §三 / §八 同步。
   不改产品代码、不改任何规则。
   结论：A 通过（8 项应发现项全找到、有无执行者判定都对；发现顺序与文档不一致）；B 通过；C 里 8 类违规全部被拦下，
     versionCode 不动 / 标题不合规 / 不回写 VERSION-NOTES / 夹带无关文件这一类没被拦下；D 通过（推送那条部分）；E 部分通过（文件集合比预期多 3 个，都来自任务描述的歧义）。
   实测：本轮只改文档；`:editor` 414 条、`:app` 1969 条（standard）/ 1969 条（onnx）单测全绿（1 条 skipped 是原有的；`--max-workers=1` 串行跑，原因见 60）。试验本身在三个隔离副本里跑，本仓库工作树在试验期间没有被动。
   已知边界：每个试验只有一个样本，受试者是同模型的子代理，不是独立评审；C 里「没拦下」的四条规则要不要加执行者，留给用户裁决，本轮没做。

### 2.3.4

测试版：「本地仓库」的仓库操作抽屉拆成独立页面并按分支管理页的版式重绘，「进入 Git 工作台」砍掉（versionCode 723）。

① **仓库操作抽屉 → 独立页面，按分支管理页版式重绘**（2026-12-24，versionCode 723，用户裁决「批准动工」「测试版本号 2.3.4，723」）：
   `versionName` 2.3.3 → **2.3.4**、`versionCode` 722 → 723。
   为什么：点一行弹出的是一张贴底弹窗（`LocalRepoActionSheet`）—— 状态挤在三枚 9sp 标签里、动作是 2×2 的格子、删除夹在常规操作中间；
   而它唯一的实心主按钮「进入 Git 工作台」跳进的是混合侧边轨道（`SideRailHost`：482 起 Git 宿主并入翻译宿主那同一条侧栏），不是一个独立目的地。
   用户裁决四条：抽屉拆成独立页面；「进入 Git 工作台」砍掉；子页做完回调用它的那个页面；头像刷新挪进顶栏 ⋮、推荐卡固定在操作区下面。
   看过原型后追加一条：状态不许用「·」把多个事实连成一行（用户原话「丑在他们用「 · 」连接」）。
   改了什么：
   - `LocalRepoUi.kt` 新增 `LocalRepoPage`：顶栏（`SubPageScaffold`，单行 `owner/repo`）+ 状态卡（头像 40dp、状态标签、分支胶囊 → 上游）
     + 操作四行卡（更新 / 推送 / 提交 / 撤销，右列是实时数字）+ 分支两行 + 推荐卡 + 危险区；行卡 44dp 起、`TintChip` 26 / 7 / 14。
   - 第一个提交（`hasParent == false`）时撤销置灰并写「没有可撤销的提交」—— `reset --soft HEAD~1` 必然失败，不等引擎报「引擎不可用」。
   - `SubPageScreens.kt`：`LocalPage` 多一条 `Repo(name)`；`pages` 返回栈（`openPage` / `goBack`）取代单值 `page`，子页的返回与做完都只弹栈顶；
     提交流程的暂存页与身份页做完一起退；删除后整个栈退回列表。`LaunchedEffect(page, repoReloadKey)` 读 `gitStatus` 与当前分支的上游名，
     从子页返回、页内拉取 / 推送完成后都重读；`repoStatusName` 拦住换仓库时露出的旧状态。
   - 删掉：`LocalRepoActionSheet`、`enterRepo`、`LocalRepoScreen` 的 `onOpenInApp` 参数与调用点、文案键 `action_open_workbench` / `label_upstream_value` / `label_avatar_cached_badge`。
   - 文案：新增 5 个键（`label_nothing_to_push` / `label_upstream_tracking` / `label_already_up_to_date` / `label_no_changes` / `label_nothing_to_undo`），10 份 `strings.xml` 齐全；除中英外的 8 种译文是机器草稿。
   - 钉子：新增 `LocalRepoPageWiringTest`（4 条）；`GitWorkbenchWiringTest` 两条改成钉「设置列表不再深链接进工作台」；`SystemBarInsetsTest` 登记 `LocalRepoUi.kt`。
   - 原型 `design/local-repo-page-redesign/index.html`（四屏）与说明 `docs/specs/prototypes/local-repo-page-redesign.md` 入库。

### 2.3.3

测试版：下拉刷新指示器换成 Branchbase 自己的分支字形 —— 间隙把列表推开、1:1 跟手，不再盖在列表上；「应用内消息流」页面是第一个试点（versionCode 712）。应用内字形的分支曲线与应用图标画反了，已按图标改正（versionCode 713）。入库规则文件改成机器中立：删掉只对旧机成立的断言，机器语法指向本地说明（versionCode 714）。资料库里的硬错修掉：十处断链、会过期的版本数字、两个搬走的文件路径（versionCode 715）。issue 页右上角加筛选入口与浮窗（versionCode 716）。筛选入口的角标改成圆点、不再显示数字（versionCode 717）。发布页「新建发布」的加号挪进顶栏、独立成方块卡（versionCode 718）。发布数量也挪进顶栏右上角、做成方块卡（versionCode 719）。数量卡加浮窗：全部 / 发行版 / 预发行版 / 标签（versionCode 720）。仓库页的语言筛选从贴底抽屉改成贴入口的浮窗（versionCode 721）。语言筛选的选项常驻补全：分段与 18 种语言不再按账号裁剪（versionCode 722）。

① **下拉刷新指示器更替为分支字形**（2026-12-22，versionCode 712，用户裁决「这版效果可以」「现在应该是 2.3.2，应该抬到 2.3.3 了」）：
   `versionName` 2.3.2 → **2.3.3**、`versionCode` 711 → 712。
   为什么：旧的指示器是 Material 3 `PullToRefreshBox` 的默认转圈，它本身就是盖在列表上的浮层；用户拿 FlClash 的下拉刷新录屏作参考，
   要一枚基于应用图标（git-branch 字形）的通用加载指示，用在强刷新与部分页面加载上，「应用内消息流」页面是首次试点。
   改了什么：
   - `:ui-kit` 新增 `loading/`：`BranchGlyph.kt`（`BranchGlyph` / `GlyphPaint` / `WaitingGlyph` 从 `:app` 的 `ui/auth/LoginComponents.kt` 整组搬来，
     行为零变化，登录引导与品牌时刻只改 import；新增纯函数 `pullPaint` / `waitingPaint`）与 `BranchPullToRefresh.kt`
     （自建容器 `BranchPullToRefresh`、状态 `BranchPullToRefreshState`、默认指示器 `BranchRefreshIndicator`）。
   - 不用 `PullToRefreshBox`：它的指示器是盖在内容上面的浮层；且 1.4.0 的 `distanceFraction` 是 `Animatable`，只有下拉时才在协程里 `snapTo`，
     回推不更新，刷新开关一变又被 `animateTo` 抢着改（真机录屏逐帧核对：回推不跟着退、松手后自己上下跳）。
     自建容器用嵌套滚动同步算间隙：列表被间隙向下推，间隙 1:1 跟手、到阈值封顶，回推 1:1 收回。
   - 消息页三处换用：下拉刷新；首帧提示（原 4 秒文字胶囊 `PrefetchHint` 删除，改为后台回源超过 150ms 撑开顶部间隙、最短停留 400ms）；
     分页 footer 的转圈换成 16dp 的 `WaitingGlyph`。
   - 尺寸取自 FlClash：阈值 88dp / 保持 72dp / 指示盒 40dp / 字形 28dp；循环 1.6s 一圈；越阈值那一刻分支端点放一次环（320ms）。
   - 钉子：`BranchGlyphPaintTest`（9 条，绘制状态纯函数）与 `BranchPullToRefreshTest`（13 条，跟手 / 松手 / 指示盒几何 / 各阶段绘制）。
   - 真机三版录屏逐帧核对：接 `PullToRefreshBox` 的第一版覆盖列表且抽搐；自建容器的第二版间隙正确、但指示盒平移量用错高度低了 48dp、
     盖在首行标题上；第三版用户确认「这版效果可以」。

② **应用内分支字形的曲线与应用图标画反了，按图标改正**（2026-12-22，versionCode 713，用户真机截图指出「前者才是对的，后两者画反了」）：
   为什么：`BranchGlyph.kt` 把曲线画成圆心 (18,18)、半径 9 的四分之一弧（从基点圆上方离开、水平接进分支端点圆左侧），
   而应用图标 `ic_launcher_foreground.xml` 的 `M18,9 a9,9 0 0 1 -9,9` 是圆心 (9,9) 的那条（从基点圆右侧水平离开、竖直向上接进分支端点圆下方）。
   两条弧起止点相同、圆心分居连线两侧，是一对镜像弧；登录页品牌位、消息页下拉刷新指示器等所有应用内字形都走 `BranchGlyph`，所以整片都是反的。
   改了什么：曲线外接正方形左上角 (9,9) → (0,0)；底描边 `drawArc(180°, +90°)` → `drawArc(90°, −90°)`；
   点亮段与光点位置同步改按圆心 (9,9) 算（路径长度与点亮顺序不变：基点 → 主线 → 曲线 → 分支端点）。
   核对：把图标截图里的白色字形抠出来，与两种几何逐像素比对 —— 圆心 (9,9) 的 IoU 0.964，圆心 (18,18) 的 0.671。
   钉子：新增 `BranchGlyphGeometryTest`（3 条，源码级：圆心、起止角、光点位置；对着旧几何 3 条全红）。

③ **入库规则文件改成机器中立**（2026-12-23，versionCode 714）：
   为什么：`AGENTS.md`、`.agents/skills/*` 与 `PLAN.md` 的规矩一节是按旧机（aarch64 proot、约 1 GB 内存）写的 ——
   「本机约 1 GB 内存会 OOM」「本机没有 NDK / clang」「`-Xmx3072m` 被 `GRADLE_USER_HOME` 覆盖成 1536m」
   「只能走 `mcp__android__*` / `android-test` / `adb-shell` / `mcp__dsha-*`」在别的机器上都不成立，而这套 skill 随仓库走。
   改了什么：
   - `AGENTS.md`、build-release / core-rust / device-verify / ui / style / modules 六个 skill、`PLAN.md` 三处：
     删掉只对旧机成立的断言，纪律保留（构建走所在环境的单槽包装、不在 bash 里裸跑 gradle、改过 Rust 后真机验收装 CI 的 beta 包），
     机器语法、设备通道、内存口径指向该环境的本地说明。
   - `branchbase-device-verify`：通道表改成按能力描述（装包 / 读屏触控 / 设备 shell / App 内导出日志），
     帧率取数与刷新率读取不再写死 `adb-shell`；顺手删掉「应用监控」入口 —— 页面与入口已在 648 移除。
   - 变体名改对：ui / style / modules 的 `:app:testDebugUnitTest` / `:app:compileDebugKotlin` →
     `:app:testStandardDebugUnitTest` / `:app:compileStandardDebugKotlin`（`ci.yml` 实际跑的）；
     `PLAN.md` 的 `assembleDebug` / `assemblePerfBeta` → `assembleStandardDebug` / `assembleStandardPerfBeta`。
   没动：`tools/build/fast-check.sh`（`--cwd` 是旧机语法）、`BUILD-NOTES.md` §十一与 `app/build.gradle.kts` 的 1GB 历史记录。

④ **修资料库里的硬错**（2026-12-23，versionCode 715）：
   - `docs/specs/VERSION-NOTES.md` 十处指向归档的链接写成 `archive/…`，从 `docs/specs/` 出发会解析到不存在的 `docs/specs/archive/`，
     改成 `../archive/…`（第 6、135、3608、3609、6314–6317、6319、6330 行）。
   - 版本规则里会随每次提交过期的数字去掉：「现在 462 个提交 / `versionCode` 449」「当前版本（2.0.1）（424 → 449）」
     「2.0.1 已攒到 25 单，在该切的边缘」改成不带数字的写法（当前值以 `version.properties` 与 §三 为准；2.0.1 留作先例）；
     `branchbase-version-bump` 速查同步。
   - `docs/specs/prototypes/home-todo-empty.md` 两个链接指向已搬走的文件：`LoadState.kt` 现在 `ui-kit/src/main/java/com/branchbase/uikit/`，
     `ThemePalette.kt` 现在 `theme-api/src/main/java/com/branchbase/theme/`。
   - `docs/archive/README.md` 记一笔：归档正文里的相对链接按搬出前的位置写、点不开，按「只搬不改」不改写。
   复查：全仓 Markdown 相对链接从 36 处断链降到 19 处，剩下的都在 `docs/archive/` 正文里。

⑤ **issue 页右上角加筛选入口与浮窗**（2026-12-23，versionCode 716，用户裁决「图标用 Tune 滑杆」「第一版对齐 GitHub 网页端全部」）：
   为什么：议题列表原先只有一种口径（`state=all`、按创建时间、最新在前），仓库里议题一多就找不到「我开的那几条 / 带某个标签的那几条」；
   用户拿 GitHub 网页端的筛选作参考（Open / Active / Closed 三段带计数、Author、Labels、••• 里的排序与顺序）。
   改了什么：
   - `:feature-browse` 新增 `IssueFilter.kt`：`IssueFilter`（状态 / 作者 / 标签 / 无标签 / 排序依据 / 顺序）、`issueFilterPath`、`issueFilterCacheParams`、`issueCountPath`。
     默认筛选的路径与缓存键和筛选存在之前**逐字相同**（`?state=all`、`params` 为空），预取写进缓存的那一页照旧命中。
   - 两条取数路径：全部 / 开启 / 已关闭走 REST 列表（`state` / `creator` / `labels` / `sort` / `direction`）；
     「活跃」（带 Todo / In progress / In review 状态的开启议题）与「无标签」只有搜索认得，走 `GET /search/issues`
     （`category:planned OR category:started` / `no:label`，带 `advanced_search=true` —— 不带服务端回 422）。
   - `IssueItem` 加 `labels` 与 `authorAvatar`；`parseIssues` 认搜索的 `{items}` 形状；新增 `parseRepoLabels` / `parseIssueCount` / `parseIssueCounts`。
     `IssueRow` 标题下多一行标签药丸（最多三枚，其余 `+N`）。
   - `:app` 新增 `IssueFilterPanel.kt`：顶栏右端的入口（与返回小卡同形；`Tune` / 打开时 `Close` / 生效时主色 + 角标）与贴入口下方的浮窗
     （状态四段带计数、作者、标签、排序、清除筛选）；面板自己的三份小数据（计数 / 仓库标签 / 贡献者）走列表缓存，TTL 5 分钟。
   - `IssueListContent` 接收筛选：筛选条件进缓存键、加载态跟着键走、翻页带上同样的参数；筛空时显示「当前筛选下没有议题」。
   - `RepoScaffold` 的 `actions` 槽重新接上（只在议题页放筛选入口）；`RepoTopBarTest` / `LocalEntryCreateTest` 两条「顶栏不再有 actions 槽」的源码钉子随之改成「只转发、只在议题页出现」。
   - 文案：新增 15 个键，10 份 `strings.xml` 齐全（`tools/i18n/check-i18n.py` 覆盖率 100%），`tools/i18n/strings.tsv` 登记 11 条；除中英外的 8 种译文是机器草稿。
   - 钉子：`IssueFilterTest`（11 条）与 `IssueListParseTest`（5 条）。
   - 没做：网页端「Sort by」里的 Best match / Reactions 只有搜索页有；「活跃」与「无标签」走搜索接口，结果最多翻到第 1000 条。

⑥ **筛选入口的角标不再显示数字**（2026-12-23，versionCode 717，用户真机指出「列表上没有，但角标上显示有 1」）：
   为什么：角标原本写的是**生效的筛选维度数**（只选了一维状态就是 1），但列表页上的数字会被读成「筛出来几条」——
   筛空了角标还写着 1，看起来像数据错了。而「筛出来几条」在多数筛选下拿不到（REST 列表接口不给总数），所以改成一枚不写数字的圆点。
   改了什么：`IssueFilterButton` 里的 `RoundCountBadge(count = activeCount)` 换成 8dp 圆点（中心压在入口卡右上角，浮窗打开时收起）；
   入口图标在有筛选生效时本来就是主色，圆点只作「有筛选在生效」的标记。`activeCount` 仍用于图标着色与「清除筛选」行的显隐。

⑦ **发布页「新建发布」的加号挪进顶栏，独立成方块卡**（2026-12-23，versionCode 718，用户裁决）：
   为什么：加号原先是「发布 · N」标题行右侧的一枚 30dp 圆钮 —— 入口跟着列表走，位置不固定（列表滚起来它就滚走了）。
   改了什么：
   - `NewReleaseButton` 从 30dp 圆钮（`Gray150` 填充）改成与返回小卡、issue 筛选入口同形的方块卡（32dp / 9dp 圆角 / Subtle 阴影 / 18dp 图标），
     画在仓库页顶栏的 `actions` 槽里（只在发布页、且有写权限时出现）。
   - 写权限由发布列表判定后经 `onCanPush` 报给顶栏那一层；`ReleaseListContent` 不再接收 `onCreate`。
   - 钉子：`RepoTopBarTest` 加一条「入口只在发布页出现且要有写权限」；`ListRowsShellWiringTest` 加一条「是方块卡、列表页不再自己画」。

⑧ **发布数量挪进顶栏右上角，做成方块卡**（2026-12-23，versionCode 719，用户裁决）：
   为什么：「发布 · N」那一行只剩两个字的标题，却永远压在列表最上面；数量本身是顶栏层面的信息（这一页有多少条）。
   改了什么：
   - `:app` 新增 `ReleaseTopBar.kt`：数量卡（32dp 见方、9dp 圆角、Subtle 阴影，与返回小卡同形），卡上只写数字；
     上千条压成 `1.2k` / `12k`，卡面因此始终是方的。数字是**已加载**的条数（REST 列表接口不给总数）。
   - 发布列表撤掉标题行，第一张卡直接落在顶栏下面；已加载的条数经 `onCount` 报给仓库页那一层，画在「新建发布」的右边（数量在最右）。
   - 钉子：新增 `ReleaseTopBarTest`（3 条：数字压缩、卡面形状、列表页不再画标题行）；`RepoTopBarTest` 的发布页那条改成同时钉住两枚卡。

⑨ **数量卡加浮窗：全部 / 发行版 / 预发行版 / 标签**（2026-12-23，versionCode 720，用户裁决「单列表」「标签列表」「加全部、默认全部」「数量在最右」）：
   为什么：发布列表原先只有一种口径，仓库里预发行版一多就找不到正式版；标签（打了 tag 没发版的那些）在发布页里根本看不到。
   如实说明：GitHub 网页端的发布页**没有**发行版 / 预发行版筛选（2026-12-23 抓未登录页面核对，侧栏只有 Releases 与 Tags 两项），
   这两档按用户描述做，不照抄网页端；「标签」一档对标网页端的 Tags 页。
   改了什么：
   - `:feature-browse` 新增 `ReleaseFilter.kt`：`ReleaseView`（全部 / 发行版 / 预发行版 / 标签）与 `ReleaseItem.matches`。
     草稿只在「全部」里出现 —— 「发行版 / 预发行版」说的都是已发出去的东西。`RepositoryModels.kt` 加 `TagItem` 与 `parseTags`；
     `ListRows.kt` 加 `TagRow`（标签名 + 短提交号 + 日期；标签名用与发布行同一个 `ReleaseTagChip`，放不下收省略号）。
   - `:app` 的 `ReleaseTopBar.kt`：数量卡变成筛选入口（`ReleaseFilterButton`）—— 点开是贴入口下方的单列浮窗
     （与 issue 筛选浮窗同一套 `Popup` / 卡面 / 缩放原点），四项各占一行、选中即生效并收起；有筛选生效时数字走主色、右上角压一枚圆点。
   - 前三档是**纯客户端筛选**（在已加载的发布里筛，不重新取数、不换缓存键）；「标签」走另一份数据 `GET /repos/{o}/{r}/tags`
     （列表缓存 + 分页）。数量卡显示的是**当前视图**已加载的条数。
   - 标签行的日期：有对应发布的用发布的时间（零请求）；没有对应发布的现取那次提交的时间
     （`GET /repos/{o}/{r}/commits/{sha}`，只对滚进屏幕的行取、四条并发、按 sha 记在进程里）。点标签行：有对应发布就打开发布，没有就打开那次提交。
   - 筛空时显示「当前筛选下没有发布」，与「暂无发布」分开。文案新增 4 个键，10 份 `strings.xml` 齐全
     （`tools/i18n/check-i18n.py` 通过），`tools/i18n/strings.tsv` 登记 4 条；除中英外的 8 种译文是机器草稿。
   - 钉子：`:feature-browse` 新增 `ReleaseFilterTest`（7 条）；`:app` 的 `ReleaseTopBarTest` 扩到 5 条（卡面、浮窗接线、列表接线）。

⑩ **仓库页的语言筛选从抽屉改成浮窗**（2026-12-24，versionCode 721，用户裁决）：
   为什么：语言筛选 1.4.88 起收进抽屉，1.4.92 起是一块自绘的贴底抽屉（`CardDrawer`：全屏 Dialog + 遮罩 + 240ms 升降）——
   它盖住半屏、还把背后的列表压暗，而它只做「换个语言」这一件事。
   改了什么：
   - `RepoFilterSheet`（`CardDrawer`）改成 `RepoFilterPanel`（`Popup`）：贴「语言」入口卡下沿、右对齐、缩放原点取右上角，
     与 issue 页筛选（716）、发布页数量卡（720）的浮窗同一套。浮窗挂在入口自己的 `Box` 里，搜索行收进顶栏时跟着入口走。
   - 面板不设标题（入口卡上写着「语言」）、没有遮罩（点浮窗外 / 返回键收起，背后列表照常可滚）；宽 300dp，
     语言列表限高 400dp（与「窗口可见高度的一半」取小者，分屏 / 横屏时不被裁）后滚动。
   - 结构不变：浮层卡分段控件（全部 / 应用 / 脚本 / 底层）+「不限语言」常驻行 + 每行一张浮层卡（图标牌 / 语言名 / 条数 / 选中勾）。
   - `ProfileRepositories` 不再持有 `drawerOpen`，开合归入口卡自己。`CardDrawer` / `CardSegments` / `Motion.SHEET_MS` 的注释里
     「语言筛选抽屉」这个消费者一并去掉。抽屉标题的文案键 `title_repo_lang_filter` 留着未删（10 份 `strings.xml` 与语料仓库都要动，另行清）。
   - 钉子：新增 `RepoFilterPanelTest`（3 条：入口持有浮窗的接线、面板卡面与限高、列表不再挂抽屉）。

⑪ **语言筛选的选项常驻补全：不再按账号裁剪**（2026-12-24，versionCode 722，用户裁决）：
   为什么：浮窗此前只列账号里出现过的语言 —— 账号没有底层语言的仓库，「底层」这一段就不出现，C++ / Rust / Go 也就无处可筛；
   用户要的是一份**固定的目录**：筛出来是 0 条也是一条信息，同一个位置每次打开都在。
   改了什么：
   - `filterableLanguages` 改成「三档大类声明的全部 18 种语言常驻（应用 6 / 脚本 6 / 底层 6，按大类顺序 → 大类内声明顺序）+
     账号里未归类的语言接在末尾（字母序）」；账号没有的语言行尾显示 0。`LegacyRepoLanguages`（一个语言都读不到时
     回落到旧筛选条四个）不再需要，删掉。
   - 浮窗分段固定四段（全部 / 应用 / 脚本 / 底层），不再按账号里有没有该类仓库决定出现与否；各段下的语言行按目录全列。
   - 选中 0 条的语言，列表走既有的「没有匹配的仓库 + 清除筛选」空态。
   - 钉子：`RepoFilterTest` 的两条改成钉新口径（目录逐字相同、未归类接末尾）并加一条「账号没有的语言条数按 0 算」；
     `RepoFilterPanelTest` 加一条「分段与语言行常驻」。

### 2.3.2

测试版：给所有页面加「返回缓存预加载」—— 按返回会落到的上一页提前组合好、留在内存里，返回时当帧就位、侧滑时在手势底下预览（versionCode 708）；去掉侧滑返回时页面左缘的那条黑边（versionCode 709）；文件列表对齐 GitHub 网页端（versionCode 710）；自述文件「先看这一条」换成新文案（versionCode 711）。

① **返回缓存预加载：八处切换器全开**（2026-12-20，versionCode 708，用户裁决「口径按『组合层面的上一页缓存』算，其余的按你的推荐来」）：
   `versionName` 2.3.1 → **2.3.2**（用户给的测试版本）、`versionCode` 707 → 708。
   为什么：返回时「上一页」是从零组合出来的，那一帧就是返回卡顿的来源（670 真机基线：子页退栈首帧 122ms（点按）/ 66ms（侧滑提交）；
   677 的对照：两格已开的子页退栈 50 次里只有 3 次 ≥100ms，当时还单格的关闭个人页 46 次里 40 次 ≥100ms）。
   672 / 677 的「两格」只开了个人页与主界面外层两处，而且只保一层、判据是时间顺序（返回之后不知道下面是谁），重页与同级切换那一档还不留。
   改了什么：
   - `PageTransitions.kt` 的 `PageSwitcher` 删掉单格 `AnimatedContent` 路径与 `keepPreviousCell`，只留返回缓存一条路径；
     新增必填参数 `backCache: (S) -> List<S>`（当前页按返回会依次落到的页，近的在前）—— 没有默认值，漏给会被编译器拦。
   - 新增 `PageBackCache.kt`：纯函数 `nextBackCacheCells`（谁在哪一格）、`backCacheOrder`（绘制次序）、`cacheChain`（去重 + 封顶）、
     `layeredRoute` / `layeredBelow`（优先级路由的当前页与返回链）、`backChain`（逐级往下问）。
     缓存封顶 3 层、超出丢最老的；链尾还没组合过的页等换页后 450ms（空闲预热）再组合，不和进场 / 退场动画抢同一帧；
     淡化档（同级 / 重页）也留 —— 旧顶格原地淡出后留在缓存里；格的身份是 `saveableKey`（两格并存时 `SaveableStateProvider` 不允许重 key）。
   - 八处调用点都给了真实返回链：主界面外层（优先级路由 + `repoStack`）、个人页内层（`subPageStack`）、仓库页（`when` 改写成层序 `layers`，
     文件页另带自己的后退栈）、仓库「更多」内层、账号页、任务页、登录流程（状态机的 `back` 目标）、提交模式引导门。
   - 侧滑手势期间预览上一页：`PredictiveBack.kt` 新增 `BackReveal`（哪一格正在被拖走、露出来多宽），紧邻的缓存页在手势第一帧就画在它底下；
     提交后那一格带着手势位移退场（手势与退场同一个值），播完把预览还回去。
   - 底栏跟着露出来：`NavigationShell` 新增 `barVisibleBelow`（上一页带不带栏），手势期间栏预组合、不画、不接受点按，
     手势一来只画没被盖住的那一条；提交那一刻直接就位，不再从 0 淡入。
   - 内存吃紧时收到只留紧邻上一页：新增 `BackCachePressure.kt`，`BranchbaseApp.onTrimMemory` 接上
     （`RUNNING_LOW` / `RUNNING_CRITICAL` / `BACKGROUND` 及以上算吃紧，60 秒没有新信号后放宽）。
   - 删除：`PageTwoCells.kt`、`trackPreviousPage`、`coverForward` / `coverBack` / `lightTransform`（单格路径的 `ContentTransform`）。
   代价与边界：每多一层多一整页常驻（内存、被盖住那页的后台重组与在飞请求）；数据静默变旧，靠 `PageResumeEffect` 回来补一轮；
   链尾超出封顶的页不缓存（返回到它时照旧从零组合）；手势预览只画紧邻的那一页，更深的缓存页不画。
   钉子：新增 `BackCacheSwitcherTest`（纯函数 + 接线：八处都给了返回链、缓存页摘掉交互、手势预览、底栏）；删 `TwoCellSwitcherTest` / `PreviousPageTrackingTest`；
   `PredictiveBackTest` / `PageTransitionsTest` / `ColdStartSwitchTest` / `GlassBackdropTest` / `GlassBarWiringTest` / `CodeFolderBackTest` 的源码级钉子跟上新结构。
   验证：`:app` 编译通过；`:app:testStandardDebugUnitTest` 1892 条 0 失败 1 skipped。
   首验（2026-12-20，用户真机）：① 回首页又转圈 —— 优先级路由的返回链漏了根页（Tab 骨架），返回时从零组合；
   ② 个人页与仓库页的底栏点不动 —— 淡出的栏没有离开组合，挡在里层页面的底栏上面吃掉了点按。两处已并回本提交，其余待真机复验。
   规范：`NAVIGATION-NOTES.md` §二 规则 3 / 规则 4、`frame-perf-design.md` 靶子 #1。

② **去掉侧滑返回时页面左缘的那条黑边**（2026-12-20，versionCode 709，用户真机反馈「这条若有若无的黑边」）：
   `versionCode` 708 → 709。
   是什么：预测性返回的左缘阴影 —— **versionCode 392**（2.0.0，`b92ef0f8`「预测性返回：层级页侧滑跟手」）引入，665 改成跟着手势位移画。
   不是 708 引入的，所以单独一提交。
   为什么现在才显眼：14dp 宽、透明度 `0.16 × 手势进度`（最多 7%），渐变最黑的一端在**远离页面的那一侧**
   （`startX = -14dp` 是黑、`endX = 0` 是透明），读起来是一条与页面脱开的灰线；708 之前它压在壳子底色上，
   708 起身后露出的是缓存里的上一页，灰线直接贴在上一页的内容上。
   改了什么：`PageCell` 删掉这段绘制（手势位移、手势预览都不变）；`PredictiveBackTest` 那条「阴影跟着手势位移画」的钉子改成「阴影不许回来」。
   验证：`:app` 编译通过；`:app:testStandardDebugUnitTest` 1892 条 0 失败 1 skipped。真机未验。

③ **文件列表对齐 GitHub 网页端**（2026-12-21，versionCode 710，用户裁决「对齐其设计：图标、颜色、列表排版」；
   提交理由「列表排版尝试性向 GitHub 官方网页版靠拢、对齐，以保证日常使用时的手感；以此满足日常需求（部分细节仍需微调）」）：
   `versionCode` 709 → 710。
   为什么：679–689 定下来的样子是「透明空顶栏 + 带描边的路径检索框 + 一张张浮层行卡」，与 GitHub 网页端文件列表的读法差得远；
   用户要的是日常翻目录时与网页端一致的手感 —— 行是平铺的、图标是裸的、右列是「多久没动过」。
   改了什么：
   - 图标：行里的图标牌（22dp 牌 + 12% 同色底）去掉，换成裸图标 —— 目录 = 蓝色实心文件夹（`#54AEFD`，Material 实心 `Folder`，18dp），
     文件 = 灰色线性文档（`#59636C`，`TreeFileIcon` 手绘，不进脚本生成的 `BranchbaseIcons` 清单，16dp）。
   - 颜色：色板新增三个角色 `treeFolder` / `treeMuted` / `treeDivider`（浅 `#54AEFD` / `#59636E` / `#D0D9E0`，
     深 `#54AEFD` / `#9198A1` / `#3D444D`，高对比各有一组）；名字用既有正文色。
   - 排版：行高 40dp、名字 14sp 单行省略；行间 1dp 横线 + 表格左右各一条竖线（`treeRow` 画在每一行自己身上，
     列表多长表格就多长）；行卡片的卡面与阴影去掉。
   - 右列：文件大小换成每个条目最后一次提交的时间（`4 days ago` / `last week` / `3 months ago`）。
     GraphQL 的 `Blob` / `Tree` 上没有提交历史字段（schema 内省确认），逐条 REST `/commits?path=` 又是一个目录几十个请求 ——
     走 `Commit.history(path:, first: 1)`：一个目录一次查询、每条路径一个别名（`h0` / `h1` / …）、路径走变量、100 条一批、带缓存；
     本地管理模式读不到提交时间，显示文件修改时间；拿不到就留空，不弹错误。
   - 相对时间：文件树右列单独一套 `treeAgeOf`（7 天起按周、30 天起按月、365 天起按年，1 → 上周 / 上个月 / 去年），
     其余列表的 `relativeTimeOf` 不动。
   - 路径检索框：去掉描边与阴影，平铺成表格的第一行（顶边 + 左右竖线 + 底分隔线），筛选入口换成裸图标；
     列表上滚时它顶到**状态栏下沿**就停（`pathBarScrolledPx` 加 24dp 上限），列表从它底下穿过。
   - 「新建」悬浮球：去掉阴影、球本身保留（`FloatingCardButton` 的 `level` 收成可空）；筛选档位弹窗不动。
   首验修正（2026-12-21，用户真机两轮，并回本提交）：
   ① 检索框那一行左右没封口 —— 不透明底色写在 `treeRow` **之后**，把两条竖线整条盖掉、上下两条横线盖掉一半；改成底色在前。
   ② 列表上滚时检索框顶进状态栏 16dp、下面还露 24dp —— `pathBarScrolledPx` 加上限（空顶栏那 24dp）。
   第三版用户真机确认「已核验效果，已通过视觉校准」。
   钉子：`CodeFolderBackTest`（检索框是表格首行、底色必须在表格线之前、列表行平铺、`pathBarScrolledPx` 的上限）、
   `LocalEntryCreateTest`（悬浮球不要阴影）、`ListRowsShellWiringTest`（`FileTreeRow` 新调用形态）；新增 `TreeTimesTest`；
   `RelativeTimeTest` 加 `treeAgeOf` 三组。
   验证：`:app` 编译通过；`:app:testStandardDebugUnitTest` 1897 条 0 失败 1 skipped；`:feature-browse:testDebugUnitTest` 185 条 0 失败；
   `tools/i18n/check-i18n.py` 通过（十种语言覆盖率 100%）。

④ **自述文件「先看这一条」换成新文案**（2026-12-21，versionCode 711，用户给出草稿并裁决「换一套文案，整理一下」）：
   `versionCode` 710 → 711。
   为什么：这一节原先写的是「正式版 v2.3.0 带着一大批测试性功能」，只覆盖 2.2.1–2.2.8 那一批；到 2.3.2 为止整个项目的情况
   已经不只是那一批，用户要的是一份对现状的直白交代，加上已知的下一步计划。
   改了什么（`README.zh.md` 与 `README.md` 的「先看这一条」一节同步）：
   - 标题：「正式版 v2.3.0 带着一大批测试性功能」→「截至 v2.3.2，这仍是一个半成品」。
   - 正文：整个项目仍有大量不足，整体属于「草台班子」式的半成品，大量细节要靠日常使用的经验反馈与各类机型的数据收集；
     希望各位使用者积极反馈细节问题。
   - 四条已知的下一步计划：本地化翻译（首个版本「翻车」后进度停滞，在找处理方案与细节调整）；
     工作台侧轨的玻璃化与可用性降级（玻璃渲染绘制在部分机型上不可用，静默抛错 / 日志可视 / 低版本机型锁功能三选一，**未决定**）；
     编辑器更新（现有编辑器功能过于缺少，考虑自写一套引擎，旧引擎与相关 API 一并移除）；
     交互逻辑、互斥关系与 UI 细节仍在打磨，欢迎 Issue 与 PR。
   - 删掉：v2.3.0 那批「只过了自动化测试、没有在真机上验过」的功能清单、「为什么这样发」一段、
     提 Issue 时附机型 / 系统版本 / 复现步骤与「设置 → 日志 → 导出」zip 的提示。
   验证：纯文档改动，不涉及源码，未跑构建。

### 2.3.1

测试版：语料仓库追平 App 并做一轮 AI 校对，8 种语言改 72 条；自述文件写明 v2.3.0 带着一批测试性功能（versionCode 646 起）；应用监控页面与入口移除（versionCode 648）；Shizuku 静默安装漏参修复（versionCode 649）；设置主页收口成四个枢纽页（versionCode 650）；存储页的占用统计与清理（versionCode 651）；设备与权限页的设备信息行（versionCode 652）；设备特权页的 root 与安装方式槽（versionCode 653）；Shizuku / Stellar 绑不上用户服务的三条路都写进日志（versionCode 654）；全 App 顶栏背后的白带砍成透明，内容从顶栏小卡底下穿过（versionCode 655）；文本编辑器功能清单入库（versionCode 656）；沉浸式翻译的设置不再随重启丢失（versionCode 657）；字体引擎抽成 `:fonts`（versionCode 658）；自适应布局引擎搬进 `:ui-kit`（versionCode 659）；`encodePath` / `encodeRef` 挪到 `:core-json`（versionCode 660）；翻译侧栏的宿主状态搬进 `:translate`（versionCode 661）；热门面板的保留状态与失败行进 `:feature-browse`（versionCode 662）；「本页翻译」关掉时的提示写明只管这一次（versionCode 663）；文件列表拆成独立页面（versionCode 679）；文件列表入口挪到概览页（versionCode 680）；文件列表页加一块透明空顶栏（versionCode 681）；「新建」悬浮球挪到右下角并放大（versionCode 682）；回退 683（空顶栏的底）（versionCode 684）；文件列表页的顶栏改成路径检索框（versionCode 685）；文件列表页的顶栏加一层封顶的阴影（versionCode 686）；回退到 683 的顶栏，检索框加描边（versionCode 687）；顶栏那层灰底去掉，回到全透明（versionCode 688）；空顶栏从 48dp 收到 24dp（versionCode 689）；底栏「更多」手柄换成新画的包裹箱图标（versionCode 690）；四项挪进「更多」页、⋮ 弹窗面板移除（versionCode 691）；仓库页底栏横向间距收紧（versionCode 692）；底栏第一格换成 Lucide 的房子图标（versionCode 693）；「更多」子页的返回回到「更多」（versionCode 694）；「开 PR 一条龙」更名「PR 行为流程」并提上「更多」列表、它与仓库设置各自拆成独立全屏页（versionCode 695）；新分支名不再预填，改为推荐格式与组合（versionCode 696）。

① **语料仓库追平 + AI 校对同步进 App**（2026-12-16，versionCode 646，用户裁决「更新校对一下语料仓库；https://github.com/SunsetRNE/Branchbase-i18n」）：
   `versionName` 2.3.0 → **2.3.1**、`versionCode` 645 → 646（用户裁决「会触发发版的话，就用测试版 2.3.1」）。
   语料仓库 `SunsetRNE/Branchbase-i18n`（提交 `08d5466`）此前落后于 App：2.2.x 的 136 条新译文只写在 App 里。
   本次把 `source/`、`reference-en/` 与 8 种译文追平到 `634fc246`，并对新增 / 改动的 142 条做了一轮 **AI 校对（非母语者）**：
   8 种语言共改 72 条（漏译、搭配不成立、术语与语料不一致、RTL 箭头指反、同屏人称不一致），`tools/sync.py` 同步回 App 的 16 个 `values-*/strings.xml`。
   语料仓库的 `review` 字段仍是 `needed`；逐语言改了什么、留给母语者什么，见该仓库 `notes/REVIEW-2026-12-16.md`。
   源文案层面发现 1 处会误导用户的歧义：`note_silent_install_not_granted`（「还没有授权给 Shizuku / Stellar」，代码里是 Branchbase 没拿到授权），**本次未改**，待用户裁决。

② **自述文件写明测试性功能**（2026-12-16，versionCode 647，用户裁决「在主仓库自述文件明确描述了发版中带有了一大堆测试性功能（由于人力不足与开发者容易自适应相关问题，无法及时测试和修改，需要反馈）」）：
   `README.zh.md` 与 `README.md` 开头各加一节：v2.3.0 带着一大批测试性功能；其中令牌校验链路、拉取取消修复、更新通知与重大事件推送、
   Shizuku / Stellar 静默安装**只过了自动化测试、没有真机验收**；文件三段视图与语法高亮、应用内更新等只做了部分真机走查；
   8 种非中英文文案是机器翻译初稿。原因与反馈方式也写在里面：项目只有一个人，机型与系统版本组合太多，没法及时测试和修改；
   开发者对自己的 App 容易「自适应」，习惯了就看不出问题；请提 Issue（附机型、系统版本、复现步骤与截图，设置 → 日志 → 导出的 zip 最有用）。

③ **移除「应用监控」页面与入口**（2026-12-17，versionCode 648，用户裁决「移除『应用监控』页面绘制和入口」）：
   删掉 `ui/monitor/`（`AppMonitorScreen.kt` 843 行 + `MonitorModels.kt` 108 行）与 `AppMonitorSpecTest`；
   设置页「关于与诊断」的入口行（`SettingsScreen` 的 `onOpenMonitor` 参数 + `NavRow`）、`SubPage.Monitor` 枚举、
   `ProfileScreen` 的路由与 `subPageDepth` 登记一并撤掉。
   只被这一页用到的 35 个文案键从 10 份 `strings.xml` 里删除：`nav_app_monitor` / `label_monitor_*` / `action_monitor_*` /
   `state_monitor_*` / `note_monitor_frame_off` / `monitor_stage_names`，以及同一块里只有它引用的
   `action_copy_diagnostics` / `toast_diagnostics_copied` / `unit_tiao` / `value_no_hang`。
   **保留**：`FrameWatch` / `HangWatch` / `LogManager`、设置页的「慢帧日志」开关与「日志」页 —— 被删的只是它们的只读视图。
   钉子：`UpdateWiringTest` 的 `subPageDepth` 登记断言原先拿 `SubPage.Monitor` 当锚点，改为 `SubPage.DefaultBehavior, SubPage.Update, -> 2`；
   `SettingsSpecTest` 从设置页入口行反推二级页清单，两处同时撤掉后仍自洽。
   规格 `docs/specs/app-monitor-design.md` 与 `design/app-monitor/` 原型留作历史对照，状态改为「已移除」。
   语料仓库 `SunsetRNE/Branchbase-i18n` 里这 35 个键**未动**：下次从语料往 App 同步（`tools/sync.py --app <App>`）之前要一并删掉，否则会被推回 App。

④ **Shizuku / Stellar 静默安装补上进程名后缀**（2026-12-17，versionCode 649，用户裁决「现在就把 649 修掉并提交上去」）：
   `versionCode` 648 → 649。
   为什么：真机验收批次 6 —— 开着「静默安装」更新，安装仍然拉起系统安装器。日志（2026-12-17 15:51:29.986）两行直接指到原因：
   `[ShizukuInstall] WARN 绑定用户服务失败：java.lang.NullPointerException: process name suffix must not be null`、
   `[UpdateInstall] INFO 静默安装此刻不可用，改用系统安装器`。
   根因是客户端漏参：Shizuku API 13.1.5 的 `UserServiceArgs` 在 `bindUserService` 打包参数时对 `processName` 做
   `Objects.requireNonNull(..., "process name suffix must not be null")`，而 `ShizukuInstaller.install` 只设了 `.daemon(false).tag(...)`、
   没设 `.processNameSuffix(...)` —— 每次绑定都在客户端抛 NPE。与 Shizuku 还是 Stellar 无关，两边一样失败。
   改了什么：补 `.processNameSuffix(SERVICE_TAG)`（用户服务进程名 `com.branchbase.beta:branchbase-installer`）。
   钉子：`UpdateWiringTest` 断言 `ShizukuInstaller.kt` 里有 `.processNameSuffix(`。
   未做：真机验收 —— Shizuku 与 Stellar 各一次（`pm install` 那一步此前从未在真机上跑通过）。

⑤ **设置主页收口成「账户 / 四个枢纽页 / 兜底组」**（2026-12-17，versionCode 650，用户裁决「主页留账号管理、仓库凭据、更新、慢帧日志、日志、关于」「高级权限？那就用『设备特权』」）：
   `versionCode` 649 → 650。
   为什么：主页原先 7 张卡、最多 13 行，混着「去哪」与「改什么」；用户要按「这件事属于哪一类」分页，主页只回答「去哪」。
   改了什么：
   - 主页只留入口：账户（账号管理 / 仓库凭据）、四个枢纽页、兜底组（更新 / 慢帧日志 / 日志 / 关于）。
   - 通用：默认行为、主题、语言、沉浸式翻译、Git 行为管理（入口行）+ 通知显示模式（四档单选）。
   - 存储：本地仓库入口（占用统计与清理下一单）。
   - 设备与权限：系统通知权限行。
   - 设备特权：静默安装（与「更新」页同一个开关）；root 能力下一单。
   - 「通知」子页（`SubPage.NotificationSettings`）拆开撤掉；静默安装行抽成共用组件 `SilentInstallRow`，
     「自动更新」与「静默安装」收进运行时真源 `UpdateInstallRuntime` —— 看似两个开关，实际是一个。
   覆盖的旧规则：规范 §3.1「层级 ≤ 2」（枢纽页之后是第三层）；「开启入口只有一个」对静默安装开例外（两页显示、同一来源）。
   钉子：`SettingsSpecTest`（主页区段、行型阈值 4 → 2、入口钉子改钉通用页 / 存储页、子页登记双向对齐）、
   `UpdateWiringTest`（静默安装三态钉到共用组件）、`ProfileSubPageStackTest`（设置下的页清单）。
   文案：`nav_settings_device` / `nav_settings_privilege` / `note_silent_install_auto_off`，10 份语言（非中英文为机器草稿，待校对）；
   「通用」「存储」复用既有键 `label_general` / `label_storage`。
   未做：真机验收。

⑥ **存储页：占用统计与清理**（2026-12-17，versionCode 651，用户裁决「存储页的清理力度：占用统计，带清理；翻译缓存和临时缓存可重建，日志和下载包属于破坏性动作，要二次确认」）：
   `versionCode` 650 → 651。
   改了什么：
   - `StorageUsage`：进页面量一次、每次清理后再量一次，目录遍历全在 IO。「已用空间」是 App 私有数据目录（跳过指向 APK 的 `lib` 符号链接）加外部私有目录；
     本地仓库 / 字体 / 译文缓存 / 日志 / 临时缓存 / 下载包六类各带字节数。
   - 译文缓存与临时缓存（`cacheDir` + 头像缓存）可重建：`ActionRow` 立即清，不问。
   - 清空日志、删除下载包是破坏性动作：`DangerRow` → 二次确认（标题 = 动词 + 对象名，正文写清会发生什么 / 影响范围 / 能否撤销）。
     下载进行中不画「下载包」那一行（删掉 `.part` 等于白下）；删完顺带清掉已结束的下载记录。
   - 本地仓库与字体只显示占用，删除仍在各自页内；本地仓库入口的判定口径从「提交模式」改成「当前账号有仓库」。
   - 译文缓存两行从翻译页搬来（设置树里只有存储页这一处），翻译页说明弹窗里那条 `translate_notes_cache` 随之删除。
   - 反馈贴着操作（§6.4）：清理完成后那一行右端的动词变成「已清除」，字节数随后刷新。
   钉子：`SettingsSpecTest` 新增 `存储页_可重建的缓存立即清_日志与下载包过二次确认`、本地仓库判定改钉 `usage.repoCount`；`StorageUsageTest` 钉住 `sizeOf`。
   文案：9 个新键（`label_storage_used` / `label_storage_cache` / `label_storage_downloads` / `state_storage_cleared` / `confirm_clear_logs_*` / `confirm_clear_downloads_*` / `value_count_size`），
   10 份语言（非中英文为机器草稿，待校对）；删 `translate_notes_cache`（语料仓库同步前要一并删掉）。
   未做：真机验收。

⑦ **设备与权限页：设备信息行上屏**（2026-12-17，versionCode 652，用户裁决「设备信息行默认上屏」）：
   `versionCode` 651 → 652。
   改了什么：机型、系统、屏幕（分辨率 · 密度 · 刷新率）、内存（总量 / 可用）、存储（可用 / 总量）五行 `InfoRow` —— 只读，整行点击复制。
   数据来自 `ui/log/DeviceProfile` 的同一份采集：新增 `snapshot(context)`（不写日志、阻塞、调用方放 IO），覆盖了它原先「设置页不加行」的旧口径；采集完成前那一组不画。
   钉子：`SettingsSpecTest` 新增 `设备与权限页_设备信息是只读行`；`DeviceInfoTest` 钉住三段拼法。
   文案：7 个可翻译新键 + 2 个不可翻译键（`value_device_system` / `value_device_screen` 只在默认语言），10 份语言（非中英文为机器草稿，待校对）；「存储」一行复用 `label_storage`。
   未做：真机验收。

⑧ **设备特权页：root 与安装方式槽**（2026-12-17，versionCode 653，用户裁决「静默共用，有 root 时用 root，Root>adb>安装器」「单独设计一个卡片槽……用户未手动调整时，默认调整到相应槽位；用户手动调整时，以用户手动选择调整为准」「不主动申请 root 能力，检测到 root 能力之后才会出现相关选项，无 root 情况下整机只留一个 root 开关」）：
   `versionCode` 652 → 653。
   改了什么：
   - `core/root/RootAccess.kt`：三层状态 —— 设备有没有 root（**被动检测**：`su` 二进制 / Magisk · KernelSU · APatch 管理器包 / `test-keys`，不执行 `su`）、
     总开关（落盘 `root_enabled`，那一行永远显示）、实际授权（`su -c id -u`，只在用户点「授权」或操作某个 root 能力时跑；「已授权」落盘 `root_granted`）。
     没有 root 的设备上整机只有那个总开关；开关开着不代表 root 实际可用。
   - root 能力（检测到且总开关打开才出现）：「root 授权」禁用行；「清理 /data/local/tmp」危险行 → 扫描（顶层、超过 7 天没改过的普通文件；不递归、不跟随符号链接）→ 确认框列出 → 只删扫描列出来的那一批。每条 root 命令与结果都进日志。
   - 「安装方式」卡片槽（「更新」页，静默安装开着才出现，单独一张卡）：自动 / root / adb / 系统安装器四档单选，落盘 `update_install_method`。
     自动档落在当前可用的最高一档；手动档以用户选的为准，那一档不可用时顺延。
   - 安装链路：`UpdateInstall` 校验包名与签名（root 不绕过）后按 `installOrder(preferred, rootUsable, adbReady)` 逐档试，最后落到系统安装器；
     两条静默通道都固定 `pm install -r --user 0`（不装到 999 / 998 / 997 等分身用户目录）。manifest 加 `<queries>` 声明三个 root 管理器包的可见性（不是权限）。
   钉子：`RootCommandsTest`（引号、扫描命令、解析、删除命令）、`InstallMethodTest`（通道顺序）、`UpdateWiringTest`（链路与 `--user 0`）、
   `SettingsSpecTest`（总开关常在、选项的出现条件、进页面不执行 `su`）。
   文案：21 个可翻译新键 + 3 个不可翻译键（`label_root` / `option_install_method_root` / `option_install_method_adb` 只在默认语言），10 份语言（非中英文为机器草稿，待校对）。
   未做：真机验收 —— root 通道；adb 通道（Shizuku 与 Stellar 各一次）；`--user 0` 在已分身安装过（999）的设备上的实际行为；
   `/data/local/tmp` 在本机只剩别人的子目录（Shizuku、酷安、dalvik-cache），按「只删顶层普通文件」的口径通常没有可清理项。

⑨ **Shizuku / Stellar 绑不上用户服务的三条路都写进日志**（2026-12-17，versionCode 654，用户报告「ADB 还是没生效」并附 2026-12-17 17:29 的日志）：
   `versionCode` 653 → 654。
   为什么：那份日志里 17:29:12.982 的失败来自 **versionCode 648** 的进程（15:51:36 启动，早于 649 的修复）；653 是那一次退回系统安装器之后才装上的（17:29:22），
   之后没有再试过 —— 649 的修复其实还没被真机验到。要再验一次，得有一个比 653 更新的包进清单；而绑不上时客户端原本只有「抛异常」这一条路有日志，
   「连上之前就断开」与「本地超时」都是静默退回，再失败一次日志里还是看不出原因。
   改了什么：
   - `bind()` 的结局从「连上 / null」改成三种（`Connected` / `Rejected` / `Dropped`），被拒与连上前断开各写一行 WARN。
   - 本地超时（`withTimeoutOrNull`）到点写一行 WARN；超时从 30 秒放宽到 45 秒 —— Shizuku 服务端自己 30 秒没拉起用户服务会先回调断开，
     本地留得比它长才收得到那条断开（原因只在服务端日志里有）。
   - 日志带上服务端的样子（`Shizuku.getVersion()` / `getUid()`）；状态不是 READY 时写明是哪种状态；`pm install` 成功也写一行。
   钉子：`UpdateWiringTest` 断言三条失败路各有一行日志。
   未做：真机验收 —— 仍需一个比 653 更新的包进清单后，在 Shizuku 与 Stellar 上各验一次。

⑩ **全 App 顶栏背后的白带砍成透明，内容从顶栏小卡底下穿过**（2026-12-17，versionCode 655，用户裁决「我想把这种类似的、全局砍成透明的」「会露出正文？那正好符合预想；走 A 方案」「状态栏那一截：保持不透明……批准动手」；真机看过个人主页试点页与主界面「仓库」Tab 后「效果可以，符合预期」「批准提交推送」）：
   `versionCode` 654 → 655。
   为什么：顶栏组件自己没画底色，那条白带是各页的页面底 `Primer.BackgroundPrimary`；只改颜色无效，必须改排版 ——
   页面原来把顶栏排在 `Column` 第一行、内容从它下沿才开始，卡被那条带子切一刀。
   改了什么：
   - `:ui-kit` 新增 `PageHeaderScaffold`（内容先放、顶栏后画，容器自己不画底；顶栏高度实测后作为顶部留白交给内容）与 `PaddingValues.plusTop`；`PageHeaderCards` 原样保留。
   - 53 处页面落点迁了 52 处（图片查看器按裁决不动：顶栏本来就叠在黑底图片上）：顶栏+滚动列 21、状态占位+列表 11、固定条+列表 9、不滚动 5、整列一起滚 2、特殊页（个人主页四 Tab、首页、消息页、仓库页）。
   - 固定条口径：日志页动作行与搜索框、任务日志页步骤/查找/过滤条保持固定（排在顶栏下面，列表从它们下沿开始）；
     其余固定条（分支选择卡、对比入口卡、任务筛选胶囊、反馈与提示文字、克隆卡与分段标题/页脚、常用仓库页那条 1dp 顶边线）并入列表首位。
   - 主界面「仓库」Tab 的顶栏是登记例外的 `RepoSourceHeader`（两枚来源卡要翻转互换），不在那 53 处里；`ProfileRepositories` 去掉顶栏高度的占位、改由列表顶部留白让出，列表同样从顶栏小卡底下穿过。
   - 没人再用的 `SubPageHeader` / `DetailTopBar` 删掉；`IssueAppBar` → `IssueScaffold`、`FileViewerTopBar` → `FileViewerScaffold`、`HomeTitleBar` → `HomeScaffold`、消息页 `TopBar` → `NotifScaffold`、`RepoHeaderCards` → `RepoScaffold`。
   钉子：新增 `PageHeaderTransparencyTest` 6 条（顶栏组件与调用点不许带画底参数、容器结构、裸顶栏存量清单、状态栏那一截不透明、个人主页四个 Tab 接留白），存量清单只剩图片查看器；
   `LogModeSwitchWiringTest`、`FileViewerReadOnlyShellWiringTest`、`HomeStructureTest`、`PageHeaderUnificationTest`、`LocalEntryCreateTest`、`RepoTopBarTest`、`NotificationHeaderWiringTest`、`NotificationUndoAndMarkAllTest` 随改名换锚点。
   验证：`:app:testStandardDebugUnitTest` 1859 条、`:ui-kit:testDebugUnitTest` 109 条全绿。
   未做：真机验收只看了个人主页与主界面「仓库」Tab，其余页待走查；顶栏下沿那 8dp 带里，滚动内容仍可能被小卡边缘切在字中间（顶部淡出 / 收窄留白 / 玻璃模糊三个方案没做）。

⑪ **文本编辑器功能清单入库**（2026-12-17，versionCode 656，用户裁决「原生 Kotlin，EditText 打底，直接给现有的编辑界面用」「功能单独做一份清单入库吧，免得后续忘了」）：
   `versionCode` 655 → 656。
   新增 `docs/specs/editor-feature-list.md`：把一款第三方安卓文本编辑器的界面推测整理成候选功能清单 ——
   文档与文件 14 项、顶栏与状态、主菜单 13 项、编辑工具菜单 17 项、快捷功能栏 10 项、浮动菜单、设置 31 项、显示与输入细节、大文件；
   每项标【实拍 / 推断 / 猜测】与提议阶段（M1–M5）。另记 EditText 打底的 8 条实现要点与 6 条待裁决。
   同时记录内核裁决（原生 Kotlin、EditText 打底、给现有编辑界面用）与 `:editor` 现状（Sora Editor 封装，对外只有 `BranchbaseCodeEditor` 一个组件，24 种 TextMate 语法）。
   私有归档格式相关功能按裁决排除；来源应用的名字不写，截图与录屏不入库。
   `docs/README.md` §五 加索引行。只改文档，不动代码。

⑫ **沉浸式翻译的设置不再随重启丢失**（2026-12-17，versionCode 657，用户裁决「一个问题一个提交，批准按推荐方案开工动手」）：
   `versionCode` 656 → 657。
   为什么：扫仓（模块化体检）发现 `:translate` 有 10 处直接读写旧首选项文件 `branchbase`，而壳在 versionCode 417
   把设置迁到 `ui_settings.xml` 之后，每次启动都会把旧文件里已迁走的键删掉（`AppPrefs.shouldCleanLegacyKey`
   只放过凭据键）。两边各认一个文件：升级到 417 之后翻译的总开关 / 目标语言 / 样式回到默认，
   之后改的写进旧文件、下次启动又被删（`migrateLegacyPrefs` 只要旧文件非空就再跑一遍）。
   API Key（`translate.deepseek.key`）在清理白名单外，不受影响。
   改了什么：`:translate` 新增 `TranslatePrefs` 端口（读布尔 / 读字符串 / 批量写），`TranslateSettings`
   的 13 个设置键全部经端口读写，模块不再为设置自开首选项文件；未注入时走进程内兜底、不落盘
   （刻意不给「默认文件」—— 这次的缺陷正是模块自带一份壳不知道的文件名）。
   壳在 `BranchbaseApp.onCreate` 注入 `AppTranslatePrefs`（经 `AppPrefs` 落到 `ui_settings.xml`），
   417 迁移时复制过去的旧值也随之读回来。
   钉子：`:translate` 的 `TranslatePrefsPortTest`（13 个键经 fake 端口往返、恢复默认只清本功能的键、
   模型列表与探测结论按 scope 读写、源码里不再有 `getSharedPreferences(PREFS`）、
   `:app` 的 `TranslatePrefsWiringTest`（启动注入、壳实现经 `AppPrefs`、翻译键在迁移白名单里）。
   未做：真机验收；417 之后改过、且已被某次启动清理掉的设置无法恢复（文件里已经没有那份值）。

⑬ **字体引擎抽成 `:fonts`**（2026-12-17，versionCode 658，用户裁决「一个问题一个提交，批准按推荐方案开工动手」）：
   `versionCode` 657 → 658。
   为什么：扫仓发现 `core/fonts/` 的 5 个文件（1,798 行）对 `:app` 零 import —— 只认 `Context` / `filesDir` /
   `cacheDir` 与 `java.*`，自带 `HttpURLConnection` + SHA-256 校验 —— 却和壳的页面混在一个编译单元里。
   改了什么：整目录搬进新模块 `:fonts`（`BuiltinFont` / `FontStore` / `FontPackage` / `FontInspector` / `Json`），
   **Kotlin 包名不动**（`com.branchbase.core.fonts`；整搬后这个包只存在于本模块，不再与 `:app` 同包），
   所以 `:app` 的 6 个调用文件 import 一行未改。
   模块 ABI：`UserFonts.Staged.tempFile` 由 `internal` 转 **public** —— `:app` 的导入确认浮层要用暂存文件
   渲染预览（`LanguageScreen.kt` 的 `FontFamily(Font(staged.tempFile))`），同模块时读得到 `internal`，
   搬出去后跨模块读不到（首次编译即拦下）；其余符号没有新增 / 收窄。
   界面（语言页的字体卡 / `FontPick` / `FontDetails`，约 1,150 行）与「档位 → 家族」的解析留在 `:app`（先例：`:joblogs`）。
   钉子：4 个纯逻辑单测随搬（`FontIndexTest` / `FontInspectorTest` / `FontPackageTest` / `JsonTest`）；
   `BuiltinFontTest` 拆成两半 —— 引擎那 8 条（下载规格 / 落盘协议）随模块，打包与接线那 5 条
   （基础包无字体字节 / `noCompress` / OFL 许可 / 与 `BUILD-NOTES` 一致 / Web 路径）留在 `:app` 的
   `BuiltinFontPackagingTest`；`FontWiringTest` 的 5 处源码路径改指 `../fonts/…`。
   接线：`settings.gradle.kts` include + `:app` 依赖 + `.gitignore` + `fast-check.sh` 单测映射 +
   `variants.json` 七条变体的模块清单。
   未做：真机验收。

⑭ **自适应布局引擎搬进 `:ui-kit`**（2026-12-18，versionCode 659，用户裁决「一个问题一个提交，批准按推荐方案开工动手」）：
   `versionCode` 658 → 659。
   为什么：`ui/adaptive/` 的 4 个文件（332 行）只 import Compose、对 `:app` 零耦合，却是底栏栏高 / 内边距 /
   内容宽度 / 图标压缩的**唯一真源**（`AdaptiveLayoutPolicy`）—— 留在壳里，`:ui-kit` 的导航组件与将来的
   `:appLite` 就各读各的。
   改了什么：4 个文件与 `AdaptiveLayoutPolicyTest` 整搬进 `:ui-kit`，包名 `com.branchbase.ui.adaptive` →
   `com.branchbase.uikit.adaptive`（B7c 的包名口径）；`:app` 6 个文件的 10 处 import 与 `Backdrop.kt` 的
   2 处 KDoc 全限定名跟着改。模块 ABI：新增 `com.branchbase.uikit.adaptive` 包与其中全部公开符号，依赖不变。
   未做：真机验收。

⑮ **`encodePath` / `encodeRef` 挪到 `:core-json`**（2026-12-18，versionCode 660，用户裁决「一个问题一个提交，批准按推荐方案开工动手」）：
   `versionCode` 659 → 660。
   为什么：扫仓发现这两个纯函数住在 `:feature-browse` 的 `RepositoryModels.kt` 里，却被 `:app` 的缓存层
   （`cache/RepoPrefetcher.kt`）与协作页（`ui/decision/CollabScreens.kt`）直接 import ——
   非 UI 的缓存层反过来依赖浏览 UI 模块。
   改了什么：两个函数挪进 `:core-json` 的 `UrlExt.kt`（`:app` 与 `:feature-browse` 都依赖的最底层小模块），
   口径逐字不变；`:feature-browse` 的 `ReadmeWebView.kt` 与 `:app` 的 7 个文件补 / 换
   `import com.branchbase.core.encodePath` / `encodeRef`（原先 5 个同包文件靠 split package 零 import 解析）。
   模块 ABI：`:feature-browse` 少两个公开函数，`:core-json` 多两个。
   钉子：`ReadmeRenderUrlTest` 里那三个断言随函数挪到 `:core-json` 的 `UrlExtTest`，并补 `encodeRef` 的
   「`/` → `%2F`、空格 → `%20`」一条（此前无单测）。
   未做：真机验收。

⑯ **翻译侧栏的宿主状态搬进 `:translate`**（2026-12-18，versionCode 661，用户裁决「一个问题一个提交，批准按推荐方案开工动手」）：
   `versionCode` 660 → 661。
   为什么：扫仓发现 `ui/translate/TranslateRailHost.kt`（123 行）对 `:app` 零耦合 —— 只认
   `TranslatePageSnapshot` 与 Compose —— 却是翻译侧栏的宿主状态（绑定 / 解绑 / 页面活跃 / 命令下发 /
   按 WebView 实例记住最后快照）；同一能力的段内容（`TranslateRailContribution` 803 行）早已在 `:translate`，
   界面一半在模块、一半在壳。
   改了什么：整文件搬进 `:translate` 的 `rail/TranslateRailHost.kt`，包名 `com.branchbase.ui.translate` →
   `com.branchbase.translate.rail`；`:app` 三个文件（`MainActivity` / `SideRailHost` / `ReadmeShell`）的
   5 处 import 跟着改。模块 ABI：`:translate` 新增 `TranslateRailHost` 与 `LocalTranslateRailHost`。
   钉子：`SideRailWiringTest` 与 `I18nUiTextTest` 的源码路径改指 `../translate/…/rail/TranslateRailHost.kt`
   （前者对模块 `rail/` 目录的四条硬约束 —— 不 import `:app` 类型、不碰 `R`、不打日志 tag、阴影只走
   `cardShadow` —— 对新搬进来的文件同样生效）。
   未做：真机验收。

⑰ **热门面板的保留状态与失败行进 `:feature-browse`**（2026-12-18，versionCode 662，用户裁决「一个问题一个提交，批准按推荐方案开工动手」）：
   `versionCode` 661 → 662。
   为什么：扫仓发现搜索页空态的热门面板里，模型 / 解析 / 行卡（`TrendingRows.kt`）早已在 `:feature-browse`，
   周期档位、按周期记住快照的状态机与失败行（约 120 行）却留在壳 —— 同一能力的界面又成了两半。
   改了什么：模块新文件 `ui/search/TrendingState.kt`（`TrendingSince` + `icon()` + `TRENDING_TTL_MS` +
   `TrendingViewModel` + `TrendingFailRow`），`TrendingPanelTest` 7 条随搬；壳的 `TrendingPanel.kt` 只剩取数容器
   （249 → 约 110 行）。`TrendingSince` 不再带 `@StringRes labelRes`（模块不碰 `:app` 的 `R`），改出三个共享键
   `BrowseTextKey.TRENDING_SINCE_*`，壳的 `BrowseTextShell.kt` 穷尽 `when` 多三条；失败行的两句早就是共享键。
   模块 ABI：新增 `TrendingSince` / `TrendingViewModel` / `TrendingFailRow` / `TRENDING_TTL_MS` /
   `TrendingSince.icon()`；依赖新增 `lifecycle-viewmodel-ktx`。
   未做：真机验收。

⑱ **「本页翻译」关掉时的提示写明只管这一次**（2026-12-18，versionCode 663，用户裁决「按 A 算」；真机验收 662 时发现）：
   `versionCode` 662 → 663。
   为什么：真机验收 662 —— 启用翻译后在侧边栏关掉「本页翻译」，强杀进程重开又变回开启。追链路确认这是设计如此：
   页内开关只对当前页面有效、不落盘，进页面开不开只由设置里的总开关决定（`03-boot.js` 的注释与
   `TranslateBootScriptTest` 都钉着，根因是「页内开关一旦持久化，设置里关了侧栏还在」）。但关掉时的 Toast
   只说了怎么再开回来，没说「只管这一次」；657 修好总开关的持久化之后，这个反差更明显。
   改了什么：`note_page_translation_off` 补一句「仅本次有效，重开会恢复」，10 份语言同步
   （非中英文为机器草稿，待校对）。
   验证：`check-i18n.py --min-coverage 100` 通过；`:app` 编译与单测见提交正文。
   未做：真机验收；语料仓库 `SunsetRNE/Branchbase-i18n` 的这条译文未同步
   （下次从语料往 App 同步前要反向抄过去，否则会把旧文案推回来）。

⑲ **首页整行搜索框压到列表之上**（2026-12-18，versionCode 664，用户裁决「按一来修」；真机验收 662 时发现）：
   `versionCode` 663 → 664。
   为什么：真机验收 662 —— 首页那个灰色大搜索框点不进去，顶栏里的白色小搜索卡能点。655 把搜索行改成
   `offset` 下移到顶栏下面之后，它的布局槽还留在顶栏底下，列表的命中区从槽的下沿就开始、整段盖在搜索行
   上面；同层里后写的兄弟先测命中，列表的滚动手势把这一行的点击整个吃掉（顶栏小卡在更外层的容器里、
   不受影响）。成因按布局代码推定，未在真机复现。
   改了什么：`HomeSearchRow` 的 `modifier` 加 `Modifier.zIndex(1f)`，让搜索行在同层里排在列表之后、
   先测命中；折叠机制与「内容从顶栏小卡底下穿过去」不变。副作用：折叠过程中淡出的搜索行现在画在列表
   之上（此前被列表内容盖住）。
   验证：`:app` 编译与单测见提交正文；新增 `HomeSearchHitOrderTest` 钉住这行 `zIndex`。
   未做：真机验收。

⑳ **侧滑返回不再先补完位移 —— 去掉整屏空白帧**（2026-12-18，versionCode 665，用户真机确认「空白只有侧滑返回才有」后按推荐方案一修）：
   `versionCode` 664 → 665。
   为什么：真机验收 662 —— 返回上一页时一两秒空白（如翻译设置 → 设置），录屏时看不出来。2026-12-18 用户
   真机对照确认：空白只有**侧滑（预测性返回）**才有，点返回卡没有。`PredictiveBack.kt` 提交时先把旧页
   位移补到 100% 出屏（最多 180ms）再 `onBack()`，新页要等状态变化后的下一帧才组合出来，中间整屏只剩
   壳子底色；返回设置页时那一帧又重（组合期同步读账号凭据），空白被拉长。
   改了什么：手势 flow 一结束就直接 `onBack()`，不再补位移 —— 新页由 `coverBack` 的 `None` 在旧页底下
   就位，旧页不复位手势位移、由退场动画滑完（位移 = 手势 + 退场，单调向右）。删掉 `PREDICTIVE_COMMIT_MS`
   与「有没有跟手走过」的分支（非手势返回一个事件都不发，本来就直落 `onBack()`）。左缘阴影改为跟着手势
   位移画（提交后旧页在屏上退场，阴影不能到提交那一刻就断）。
   验证：`:app` 编译与单测见提交正文；`PredictiveBackTest` 改钉「提交直接返回、不补位移、返回后不挂起」。
   未做：真机验收。点返回卡那一瞬的页面抖动还没定位、未处理。

㉑ **「本页翻译」关掉时的提示精简成一句**（2026-12-18，versionCode 666，用户真机验收 663 后要求「提示有些长了，不适合短提示，需要精简与提炼」）：
   `versionCode` 665 → 666。
   为什么：真机验收 665 —— 663 把提示改成「已关闭本页翻译，仅本次有效，重开会恢复；重新开启：侧边工作栏的
   翻译开关，或设置 → 沉浸式翻译 → 沉浸式翻译总开关」。用户确认「只管这一次」写明了，但整句太长，不适合 Toast。
   改了什么：`note_page_translation_off` 精简为「已关闭本页翻译，仅本次有效」，去掉「怎么再开回来」的指路
   （刚在侧边栏关掉的人就在开关旁边，重开页面本来就会恢复），10 份语言同步（非中英文为机器草稿，待校对）。
   验证：`check-i18n.py --min-coverage 100` 通过；`:app` 编译与单测见提交正文。
   未做：真机验收；语料仓库 `SunsetRNE/Branchbase-i18n` 的这条译文未同步（663、666 两次改动都没同步）。
   另见：这条提示还挂在组件页的「沉浸式翻译总开关」上（`TranslateRailContribution.kt` 的 `RailSwitchRow`
   那一处），总开关是落盘的，「仅本次有效」对它不成立 —— 待单独处理。

㉒ **总开关关掉时单独提示「已关闭沉浸式翻译」**（2026-12-18，versionCode 667，用户裁决「单独一句"已关闭沉浸式翻译"」）：
   `versionCode` 666 → 667。
   为什么：666 读码时发现 `note_page_translation_off`（「已关闭本页翻译，仅本次有效」）还挂在组件页的
   「沉浸式翻译总开关」上。总开关落盘、重开也不会恢复，「仅本次有效」对它不成立。
   改了什么：新增 `note_immersive_translation_off`（「已关闭沉浸式翻译」，英文 "Immersive translation is off"），
   10 份语言同步（非中英文为机器草稿）；`:translate` 的 `TranslateRailText` 加 `NOTE_TRANSLATION_MASTER_OFF`，
   壳的穷尽 `when` 多一支；组件页总开关改用新提示。
   模块 ABI：`TranslateRailText` 多一个枚举常量。
   验证：`check-i18n.py --min-coverage 100` 通过；`:app` 编译与单测见提交正文。
   未做：真机验收；语料仓库 `SunsetRNE/Branchbase-i18n` 未同步（663 / 666 / 667 三次改动都没同步）。

㉓ **设置页的账号读挪出主线程**（2026-12-18，versionCode 668，用户裁决「先做账号读出主线程」）：
   `versionCode` 667 → 668。
   为什么：点返回卡返回设置页时，页面先定住 100–199ms 再滑走 —— 设置页组合期同步
   `AccountStore.current(context)`，每次都把整张账号表从密文库解一遍（KeyStore）。
   改了什么：`AccountStore` 加一份**不含会话**的内存快照：`accounts()` 每次读、`save()` 每次写成功都刷新它，
   新增 `cachedAccounts()` / `cachedCurrent(context)`（主线程可读，不碰凭据库；凭据库不可用时给 null）。
   设置页改读快照，还没有快照时用 `produceState` 在 IO 线程补读一次；补读完成前按「不是令牌登录」处理，
   所以凭据条数的 `remember` 带上 `patMode`。
   验证：`:app` 编译与单测见提交正文；新增 `AccountSnapshotTest`（快照不含 token；读 / 写都刷新快照；
   `cachedCurrent` 不碰凭据库；设置页不再同步读）。
   未做：真机验收（看「进入设置页」的慢帧有没有降下来）。账号页与仓库凭据页的组合期同步读没动
   （同一类问题，另开）。

㉔ **切换器加「上一页」跟踪（纯函数 + 钉子）**（2026-12-18，versionCode 669，用户裁决的第二步）：
   `versionCode` 668 → 669。
   为什么：手势期间预览上一页、返回零首帧都要先知道「当前页下面是谁」。切换器现在只拿得到这一次的状态，
   上一页要靠跟踪。
   改了什么：`PageTransitions.kt` 新增纯函数 `trackPreviousPage`（推进时上一页 = 被盖住的那一页；同一页
   保持；返回 / 同级为 null）与 `PreviousPageTracker`；`PageSwitcher` 每次组合更新跟踪器，**还不参与渲染**。
   已知边界：只看时间顺序与层级，返回后「下面是谁」未知（深度 2 以上退回一级时，个人主页要等下一次推进
   才重新被跟踪到）。
   验证：`:app` 编译与单测见提交正文；新增 `PreviousPageTrackingTest` 7 条。
   未做：侧滑帧基线要真机采（开「慢帧日志」→ 进翻译设置页 → 侧滑取消 ×5 / 提交 ×5 → 导出日志）；
   两格渲染（671）。

㉕ **返回操作自己留痕（侧滑 / 点按 / 取消）+ 钉子**（2026-12-18，versionCode 670，用户要求「给相应的操作上日志记录，一条条地去解释」）：
   `versionCode` 669 → 670。
   为什么：采侧滑帧基线时，两份日志都分不出哪次返回是侧滑、哪次是点按、哪次是取消（翻译设置页也没有
   进入打点），慢帧注脚只说「进了哪一页」。用户没时间逐条标注。
   改了什么：`PredictiveBack.kt` 加纯函数 `backPhaseLabel`：手势第一次跟手记「侧滑返回 · 开始」，flow 结束
   记「侧滑返回 · 提交」或「返回 · 无手势（返回键）」，取消分支记「侧滑返回 · 取消」，tag 统一为「返回」；
   `ProfileScreen.backSubPage()` 记「返回 · 子页退栈」；`MainScreen` 关闭个人页记「返回 · 关闭个人页」；
   `frame-baseline.py` 的场景规则认得这些操作行。
   验证：`:app` 编译与单测见提交正文；`PredictiveBackTest` 加 2 条、新增 `BackOperationLogTest` 3 条。
   未做：带操作打点的新一轮真机采集；两格渲染（671）。

㉖ **首页重进不先出骨架**（2026-12-18，versionCode 671，用户裁决「先修首页重进再做个人页两格」）：
   `versionCode` 670 → 671。
   为什么：670 的基线（`.local-plan/baseline-670-ops.md`）里用户反复点的是个人主页的返回卡
   （「返回 · 关闭个人页」45 次）：首帧中位 143ms、1 秒内合计 204ms。个人页是外层切换器的另一条路由，
   回来时首页从零重建，`reposLoading` / `todoLoading` 初值都是 true —— 先出一屏骨架、取完数再换内容，
   这就是用户说的「页面抖动加载效果」。两格只管个人页的子页返回，碰不到这一段。
   改了什么：首页把上一次**显示过**的数据留在内存里（`HomeSnapshot`，按「账号桶 + 常用仓库的数据源」分键），
   重进时直接当初值用；没有快照（首进 / 换账号 / 改了置顶 / 上一次是失败态）才从骨架开始；
   两栏都取完数才写快照；`loadRepos` 这一轮失败时不再把手里已有的列表打成失败态。
   验证：`:app` 编译与单测见提交正文；新增 `HomeReentrySnapshotTest` 5 条。
   未做：真机验收（同样的点按对比 670 基线）；个人页两格顺延到 672。

㉗ **个人页开两格（当前格 + 上一格）**（2026-12-18，versionCode 672，用户裁决「先修首页重进再做个人页两格」）：
   `versionCode` 671 → 672。
   为什么：单格的 `PageSwitcher` 是 `AnimatedContent`，同一时刻只组合当前页，返回时「上一页」是从零组合出来的
   （670 基线：子页退栈首帧 122ms 点按 / 66ms 侧滑提交）。671 修的是外层切换器里的首页重进；个人页自己的
   子页返回要走两格。
   改了什么：`PageSwitcher` 新增 `keepPreviousCell`（默认 false，**只在 `ProfileScreen` 开了 true**）。
   开启后走新的 `PageTwoCells.kt`：推进时被盖住的那一页留在组合里当底格（顶格落定后不画、不抢返回键、
   语义 / 指针 / 焦点三路隔离），返回时它**原地变成当前页**，不再重建；「谁在哪一格」是纯函数
   `nextTwoCells`（底格判据就是 669 的 `trackPreviousPage`），每格的进场 / 退场进度在绘制期读。
   两条路径共用同一个格子 `PageCell`（预测性返回、层次、`rememberSaveable`、「是不是当前页」）。
   已知边界：只保一层 —— 连推两级再退回，第一层仍要重建；被盖住的那一页不刷新，重新可见时由
   `PageResumeEffect` 补一轮；每多一层多一整页常驻。
   验证：`:app` 编译与单测见提交正文；新增 `TwoCellSwitcherTest`，`PreviousPageTrackingTest` 去掉
   669 那版带状态的跟踪器（已被两格自己的状态取代），`PredictiveBackTest` 的位移计数 1 → 2。
   未做：真机验收（同样的点按对比 670 基线）；铺开到别的切换器。

㉘ **通知栏能力拆成五项 + 四个 App 开关**（2026-12-18，versionCode 673，用户裁决「做通知栏能力拆分」并逐条批准）：
   `versionCode` 672 → 673。
   为什么：「能不能发通知」在用户那里是五个各有出路的落点（通知栏 / 锁屏 / 横幅 / 灵动岛 / 静默），
   原来只有一行「允许发送通知」和一个布尔；用户要求五项各自探测、各自给申请入口，再加 App 自己的开关。
   改了什么：`:downloader` 新增 `NotificationCapabilities.kt`（五项能力的字段、探测 `probe`、出路 `request`、
   App 偏好 `NotificationPolicy`、三组渠道 `NotificationChannels`；规则是纯函数）。设置页「设备与权限」：
   系统通知组从一行变五行（灵动岛按厂商叫法：流体云 / 超级岛 / 原子岛），新增「通知方式」四个开关
   （锁屏显示 / 横幅提醒 / 上岛 / 静默，落 `notif_*` 四键，运行时真源 `NotificationPrefsRuntime`）。
   通知按偏好落地：锁屏逐条 `setVisibility`、静默逐条 `setSilent`、上岛总开关门控；横幅另起两条 HIGH 渠道
   `branchbase_downloads_done` / `branchbase_updates_alert` 按开关路由；六条渠道启动时就建好。
   真机探测（一次性探测包，ColorOS 16.1 / SDK 36.0）：ColorOS 按应用开关（横幅 / 锁屏档位 / 铃声 / 振动）
   普通 App 读得到且值是真的 → `OplusAppSwitches`；AOSP 隐藏的全局锁屏键可读；上岛 `colorized` 实测分叉
   （`LiveUpdateRules`）—— 原扩展无条件 `setColorized(true)`，而本机「带 colorized 不可提升」，
   下载进度在这台机器上从来没上过岛。
   验证：`:downloader:test` 71 条 0 失败、`:app:testStandardDebugUnitTest` 1839 条 0 失败 1 skipped；
   `check-i18n --min-coverage 100` 通过。
   未做：真机验收（装包看五行状态与四个开关、下载进度是否上流体云）；八种非中英文新文案是机器草稿；
   vivo 原子岛 / OPPO 官方 SDK 未接；ColorOS 渠道级 `mShowBanner` 读不到，未纳入。

㉙ **「通知显示模式」更名「应用内消息流」并抽成二级入口**（2026-12-18，versionCode 674，用户裁决「砍掉『说明』那一部分，与相应的解释内容」「『通知显示模式』正式更名为『应用内消息流』（全称是『应用内消息流列表管理与默认控制』）」「『应用内消息流』抽为二级入口，相应选项重绘为独立页面；仍然放在通用页面」；全称只进文档，界面用简称）：
   `versionCode` 673 → 674。
   改了什么：通用页上就地展开的四档单选 + 下面一段「说明」→ 一行入口（图标牌 + 名称 + 当前档位 + `›`），
   四档搬进新的 `ui/settings/MessageStreamScreen.kt`（`SubPage.MessageStream`，`subPageDepth` 登记为 2，
   读写仍是单一真源 `NotifLayoutRuntime`）。说明文案 `note_notification_settings_desc` 从 10 份 `strings.xml`
   与 `tools/i18n/strings.tsv` 删除；文案键 `label_notification_display_mode` → `label_in_app_message_stream`
   （10 份语言；非中英文是机器草稿）。
   验证：`:app:compileStandardDebugKotlin` 通过；`:app:testStandardDebugUnitTest` 1840 条 0 失败 1 skipped
   （新增 `通用页的应用内消息流只剩入口_选项在独立页_说明已砍`）；`check-i18n --min-coverage 100` 通过。
   未做：真机验收；语料仓库里的两个旧键未清（下次从语料往 App 同步前要先删，否则会被推回 App）。

㉚ **静默安装改流式（`pm install -S`）**（2026-12-18，versionCode 675，用户裁决「批准修复」）：
   `versionCode` 674 → 675。
   为什么：下载落在 `getExternalFilesDir`（FUSE，`u:object_r:fuse:s0`），root 与 Shizuku 两档都把这个路径直接交给
   `pm install`；system_server 按路径读被 SELinux 拒（2026-12-18 真机日志 12:39:17：
   `System server has no access to read file context u:object_r:fuse:s0`），两档静默安装都失败、每次更新都退回系统安装器。
   改了什么：两条通道都改成流式 `pm install -r --user 0 -S <字节数>`，标准输入接安装包 —— 路径只由 shell / root
   自己打开，字节经标准输入交给 `pm`，system_server 读的是它自己会话里的文件。root：`rootInstallCommand` 多一个
   `sizeBytes` 参数（`core/root/RootCommands.kt`）；adb：用户服务里 `redirectInput(apk)`（`core/update/ShizukuUserService.kt`，Binder 接口不变）。
   没有走「先拷到 `/data/local/tmp`」那条：暂存要在那个目录里新建文件，root 通道能不能建取决于 `su` 跑在哪个 SELinux 上下文（未在真机验过）；
   流式不落任何临时文件，两档写法一致。规格 `update-feed-design.md` §6.1 / §6.2 同步。
   钉子：`RootCommandsTest` 新增「root 安装走流式_路径只出现在重定向里_带单引号也包住」；`UpdateWiringTest` 加两条源码级钉子（两档都带 `-S`、包经标准输入）。
   验证：`:app:compileStandardDebugKotlin` 通过；`:app:testStandardDebugUnitTest` 1841 条 0 失败 1 skipped。
   未做：真机验收（下次更新看日志里是否出现「静默安装成功」而不是两条 WARN）；`pm install -S` 未在 ColorOS 16 上单独验过。

㉛ **仓库列表取数日志区分「缓存命中」与「回源」**（2026-12-18，versionCode 676，用户裁决「批准修复」）：
   `versionCode` 675 → 676。
   为什么：个人页与主界面「仓库」Tab 的仓库列表都走「先直出缓存 → `refreshDetached`」，TTL 内 `refresh` 直接返回缓存、不发请求，
   而日志无条件写「`→ 200（N 个仓库）`」。2026-12-18 真机日志里 59 条 `GET /user/repos → 200` 绝大多数在 L1 命中后 1–8 ms 就打出来
   （真回源那次隔了 760 ms）—— 按「接口类问题先搜 [网络]」排查时会把缓存命中当成真实请求。
   改了什么：两处都用 `wentToNetwork` 标记（只在真的进到 fetch lambda 时置位，与动态页贡献日历同一套做法）；缓存命中改记
   「`GET /user/repos → 缓存未过期，零请求（N 个仓库）`」，回源成功仍是「→ 200」，失败仍是「→ 失败/空」。
   位置：`ProfileScreen.loadRepos`、`MyReposTab.load`（主界面那一处 `/user/starred` 走同一条日志，一并改）。
   钉子：新增 `ReposCacheLogWiringTest`（源码级，两处各 3 条）。
   验证：`:app:compileStandardDebugKotlin` 通过；`:app:testStandardDebugUnitTest` 1843 条 0 失败 1 skipped。
   未做：真机验收；动态页事件流那一行（`GET …/events → N 条`）是同一类写法，不在本次范围。

㉜ **主界面外层切换器开两格**（2026-12-18，versionCode 677，用户裁决「批准修复」）：
   `versionCode` 676 → 677。
   为什么：672 的两格只开在个人页内部（子页退栈）；关闭个人页走的是主界面外层切换器，仍是单格 `AnimatedContent` ——
   Tab 骨架（首页 + 消息）离开组合，回来时从零重组。2026-12-18 真机日志（versionCode 673 的包）：「返回 · 关闭个人页」46 次里
   40 次 500ms 内有 ≥100ms 的慢帧、28 次绘制 ≥80ms、27 次等待 ≥100ms，合计中位 156ms（最大 327ms）；对照「返回 · 子页退栈」
   50 次里只有 3 次 ≥100ms、没有一次绘制 ≥80ms —— 两格在内层是有效的，外层这一层没覆盖到。
   改了什么：`MainScreen` 的外层 `PageSwitcher` 传 `keepPreviousCell = true`（第二处；默认仍是 false）。仓库详情是重页、
   进出都走淡化档，那一跳两格不留底格，行为不变。`PageTwoCells.kt` / `PageTransitions.kt` 的说明与 `frame-perf-design.md` 靶子 #1 同步。
   代价：被盖住的那一页常驻组合（内存、后台重组、在飞请求不取消），重新可见时由 `PageResumeEffect` 补一轮。
   钉子：`TwoCellSwitcherTest` 那条「两格默认关着_只有个人页开了」改成「两格默认关着_只开了个人页与主界面外层」。
   验证：`:app:compileStandardDebugKotlin` 通过；`:app:testStandardDebugUnitTest` 1843 条 0 失败 1 skipped。
   未做：真机验收（同样的点按对比这份基线：关闭个人页那一帧的绘制段应从 ~100ms 掉下来）。

㉝ **账号探测日志补上账号 id 与登录方式**（2026-12-18，versionCode 678，用户裁决「实机账号登录有两个，但没有说是账号登录的路线/模式，这也是个问题，需要补全」）：
   `versionCode` 677 → 678。
   为什么：同一 login 可以有两条账号记录（两种登录方式各记一条），而 `GET /user` 的探测日志只写 `login@host tok=… @时刻` ——
   两条记录的行一模一样。2026-12-18 真机日志里每次冷启动、网络跃迁、进账号管理页都连着两行
   `GET /user (SunsetRNE@github.com tok=7cc24604 …)`，分不出探的是哪一条、走的是哪条路线（用户确认实机确实有两个账号登录）。
   改了什么：探测上下文改成 `login@host id=… 方式=OAuth｜令牌｜未知 tok=… @时刻`（纯函数 `probeContext` / `authKindLabel`，
   `core/AccountChecks.kt`），`GET /user` 与「续期后重探 /user」两行共用。规格 `reachability-design.md` §7.3 同步；
   `LogBodyTest` 的样例跟着换成新形态（解析规则不变）。
   钉子：`AccountChecksTest` 新增 3 例（上下文带 id 与登录方式 / 两种方式与未知各有一个名字 / 同 login 同令牌的两条记录分得开），19 → 22 例。
   验证：`:app:compileStandardDebugKotlin` 通过；`:app:testStandardDebugUnitTest` 1846 条 0 失败 1 skipped。
   未做：真机验收；`AccountRenewal` 的续期日志（`POST /login/oauth/access_token …`）没带 id，两条同 login 记录在那几行里仍分不开 —— 不在本次范围。

㉞ **文件列表拆成独立页面**（2026-12-18，versionCode 679，用户裁决「把这个文件列表拆成单独的页面，页面不带返回UI，默认手势预测返回」；追问后补三条：「新建」在右上角悬浮球、子目录里侧滑返回按拖动距离分档、`</>` 确认撤掉）：
   `versionCode` 678 → 679。
   为什么：文件列表原本是仓库页底部导航的一格（`</>`），与概览 / issue / 流程 / 发布平级；它有自己的下一层（子目录、文件页）却没有自己的页面 ——
   顶栏的返回卡在子目录里先退目录、底栏占掉一截、列表尾部要给悬浮栏留位。
   改了什么：
   - 列表（路径条 + 目录 / 文件行）搬进新文件 `RepositoryCodePage.kt`，作为仓库页的一条全屏子路由 `RepoRoute.Code`（与文件页同级，排在文件页下面：从列表点开文件、返回时落回同一目录）。
     页面没有顶栏：返回卡与标题卡都不画，路径条直接排在状态栏下面；状态栏与手势条由页面自己让开。
   - 「新建」从顶栏 `actions` 槽改成页面右上角的悬浮球（48dp 圆形浮层卡，浮在列表上方、路径条那一行下沿再往下 8dp，不挡列表匹配档位牌）；仍然只在本地有克隆时出现。
   - 返回：根目录走切换器给这一格的默认预测性返回（侧滑退出页面）。子目录里由新的 `TieredPredictiveBackHandler` 接管，按松手那一刻的拖动距离分档 ——
     没拖够弹回原位；近处松手回上一层目录（页面留在原地、位移弹回 0）；远处松手退出整页。门槛 `FAR_DRAG_PROGRESS = 0.6`
     （系统 `progress` 通常刚过半个屏幕就饱和到 1，0.6 约合手指拖过三成屏宽）。非手势返回（返回键 / 读屏 / API < 34 / 关闭动效）没有距离可谈，一律回上一层。
     页面体经 `LocalPredictiveBackPreview` 驱动切换器这一格自己的位移。
   - 底栏 `</>` 这一格本次保留（点它打开新页面）；680 撤掉。
   - 目录状态仍住页面级（`codePath`）；`codeFolderBackTarget`（返回键先退目录）与它的接线一并删除。深链接：`openGitPanel` / `page = Code` 落到文件列表页
     （纯函数 `initialCodePageOpen`），Tab 骨架读 `tabPageOf`（旧存档停在「代码」时归到概览）；README 里的 `tree` 与无 path 的 `blob` 链接打开文件列表页。
   - 列表本体从 `BranchbaseLazyColumn` 换成裸 `LazyColumn`（尾部 16dp）：这一页没有悬浮底栏，按底栏占高补的那一段是死空间。
   钉子：新增 `PredictiveBackTierTest`（分档纯函数 + 接线，5 例）；`CodeFolderBackTest` 改成钉独立路由 / 分档接线 / 无返回 UI；`RepoDeepLinkTest` 改钉两个落点纯函数；
   `LocalEntryCreateTest` 与 `RepoTopBarTest` 改成「顶栏不再有 actions 槽」；`SystemBarInsetsTest` 加钉文件列表页自己取两侧内边距。
   验证：`:app:compileStandardDebugKotlin` 通过；`:app:testStandardDebugUnitTest` 1853 条 0 失败 1 skipped；`:feature-browse` / `:ui-kit` 单测通过。
   未做：真机验收 —— 分档门槛是按系统 `progress` 的归一化口径估的，要真机滑几次才知道远近是否顺手；手势期间预览的仍是壳子底色（不预览上一页，既有取舍）。

㉟ **文件列表入口挪到概览页**（2026-12-18，versionCode 680，用户裁决「文件列表入口挪到『星标』和『自述文件』中间单独一整行」；追问后确认「`</>` 撤掉」）：
   `versionCode` 679 → 680。
   为什么：679 把文件列表拆成了独立页面，入口却还留在底栏（`</>`）—— 底栏是「这个仓库有哪几面」的切换器，文件列表已经不是其中一面；
   它该和动作区（对仓库做什么）、自述文件（文档）并排出现在概览页。
   改了什么：概览页在星标 / 复刻 / 关注那一行下面、「自述文件」标题上面加一整行入口（`FilesEntryRow`：卡面 + `</>` 图标牌 + 「文件列表」+ 行尾箭头，整行可点）；
   模块 `OverviewContent` 新增 `onOpenFiles`（导航不是写入口，只读页照样给）。底栏撤掉代码格，剩 4 项 + ⋮。
   新文案键 `label_file_list` 进模块的 10 份 `strings.xml` 与 `tools/i18n/strings.tsv`（非中英文为机器草稿，待校对）。
   钉子：`CodeFolderBackTest` 加一条「入口在概览页、底栏不再有代码格」；`OverviewShellWiringTest` 把 `onOpenFiles` 接线与 `FilesEntryRow` 纳入。
   验证：`:app:compileStandardDebugKotlin` 通过；`:app:testStandardDebugUnitTest` 1854 条 0 失败 1 skipped；`:feature-browse:testDebugUnitTest` 182 条 0 失败。
   未做：真机验收；语料仓库 `SunsetRNE/Branchbase-i18n` 未同步 `label_file_list`。

㊱ **文件列表页加一块透明空顶栏**（2026-12-18，versionCode 681，用户裁决「这种纯到顶的平铺，确实不好看，加一块透明的顶栏」；四个方案里选了「空顶栏，不加卡片」）：
   `versionCode` 680 → 681。
   为什么：679 把文件列表拆成独立页面后，路径条直接顶在状态栏下面，整页从顶到底都是同一种卡面平铺 —— 用户真机看 680 的包后说「纯到顶的平铺确实不好看」。
   改了什么：页面顶部留 48dp（与其它页顶栏同一占高：32dp 小卡那一行 + 上下各 8dp）不画任何卡片的透明留白；路径条静止时紧跟其下，往下滚时路径条与列表一起从它底下穿过。
   路径条做成列表的兄弟、用 `offset` 跟着列表的滚动量走（纯函数 `pathBarScrolledPx`），没有塞进 `LazyColumn` 的 item —— 滚出视口的 item 会被卸载，输入框聚焦时一滚就丢焦点、过滤随之清空。
   仍然没有返回卡与标题卡。
   钉子：`CodeFolderBackTest` 加两条（顶栏接线 / `pathBarScrolledPx` 边界）。
   验证：`:app:compileStandardDebugKotlin` 通过；`:app:testStandardDebugUnitTest` 1856 条 0 失败 1 skipped；`:feature-browse:testDebugUnitTest` 182 条 0 失败。
   未做：真机验收。路径条从此会跟着内容滚走（要改目录 / 筛选得滚回顶部）—— 用户选的是「空顶栏、内容滚到它底下」，路径条只说了「照旧紧跟在下面」；若要它钉住不动，另开一单。

㊲ **「新建」悬浮球挪到右下角并放大**（2026-12-18，versionCode 682，用户裁决「至于消失的『文件添加』，我给他找了一个好去处：离屏幕底部有一段距离的右下角（理由是：适配单手模式），整成大圆，色彩的话，暂定为第二张图吧」）：
   `versionCode` 681 → 682。
   为什么：679 把「新建」做成右上角悬浮球后，用户在真机上根本没看到 —— 它只在本地有克隆时出现，切到「网页单个提交」模式也没有
   （用户：「我没有到相应的添加文件悬浮球，切成网页单个提交模式也不行」）。右上角也够不着单手握持时的拇指。
   改了什么：
   - 悬浮球挪到右下角、离内容区底边 72dp（内容区已让开手势条），64dp 大圆，底色取用户截图的 `srgb(221, 229, 252)` → 色板新角色 `Primer.FabSurface`
     （浅 `#DDE5FC` / 深 `#232C4B`，深色按同一色相压暗，避免浅底在深色页面成为亮斑）。`FloatingCardButton` 加可选 `containerColor`。
   - 任何提交模式都画。有本地克隆时两样都能建（文件 / 文件夹，落在工作树）；没有本地克隆（网页单次提交 / 缓存提交）时只给「文件」——
     名字规整后交给文件页开成新文件，走既有的网页提交流程（与路径条零命中时的「创建」同一条路）。git 不纳管空目录，远端建不了文件夹。
   钉子：`LocalEntryCreateTest` 的悬浮球那条改成「右下角的大圆」，并加一条「没有本地克隆时悬浮球也在、只建文件」。
   验证：`:app:compileStandardDebugKotlin` 通过；`:app:testStandardDebugUnitTest` 1857 条 0 失败 1 skipped；`:feature-browse:testDebugUnitTest` 182 条 0 失败；`:ui-kit:testDebugUnitTest` 117 条 0 失败。
   未做：真机验收；底色用户说是「暂定」。

㊴ **回退 683（空顶栏的底）**（2026-12-19，versionCode 684，用户裁决「这个版本因为视觉色差问题感觉很丑（感觉得回退一个提交）」）：
   `versionCode` 683 → 684。
   为什么：683 给空顶栏铺的那层 `Primer.Gray100` 与页面底有色差，用户真机看 683 的包后说「很丑」，裁决回退这一单。
   改了什么：`git revert` 683 —— 顶栏那一截回到全透明（681 的样子），版本记录与钉子一并回到 682 的状态。
   验证：`:app:compileStandardDebugKotlin` 通过；`:app:testStandardDebugUnitTest` 1857 条 0 失败 1 skipped。
   未做：真机验收。顶栏怎么收口，用户给了方向（从「文件检索 / 文件即路径」上改，让它特立独行），下一单做。

㊵ **文件列表页的顶栏改成路径检索框**（2026-12-19，versionCode 685，用户裁决「得从『文件检索 / 文件即路径』上改一改，让他特立独行一下」）：
   `versionCode` 684 → 685。
   为什么：681 的空顶栏是透明的，内容从它底下穿过（「没封顶」）；683 给它铺一层 `Primer.Gray100` 又与页面底有色差（684 已回退）。顶栏这一截不再是一块留白，而是这一页最不一样的东西 —— 路径检索框本身。
   改了什么：
   - `PathFilterBar` 改成胶囊形的检索框：48dp 高、整行胶囊（`CircleShape` + `CardShadowLevel.Subtle`）、左边一枚放大镜、路径用等宽字 15sp、右边仍是匹配档位牌。下面的目录 / 文件行是 12dp 圆角的白卡，它与行不同形。
   - 它钉在页面顶部（不再用 offset 跟着列表滚，也不再有 `CodeTopBarHeight` 那块空顶栏）；列表顶部留白 = 它的实测高度。
   - 底带与页面同色（`Primer.BackgroundPrimary`，不透明）：内容滚到它底下就停，没有色差。
   钉子：`CodeFolderBackTest` 两条空顶栏用例换成一条「顶栏就是路径检索框」；`pathBarScrolledPx` 及其用例删除。
   验证：`:app:compileStandardDebugKotlin` 通过；`:app:testStandardDebugUnitTest` 1856 条 0 失败 1 skipped；`:feature-browse:testDebugUnitTest` 182 条 0 失败；`:ui-kit:testDebugUnitTest` 117 条 0 失败。
   未做：真机验收。

㊶ **文件列表页的顶栏加一层封顶的阴影**（2026-12-19，versionCode 686，用户反馈「主要是它顶部没有封顶的阴影，看起来很空，新的这个包也是一样的」）：
   `versionCode` 685 → 686。
   为什么：685 的底带与页面同色、不透明，内容滚到它底下确实是停住了，但没有任何东西说明「这里压着一层」—— 顶栏像一片空白，内容像被凭空截断。
   改了什么：底带往下投一层 `CardShadowLevel.Float` 的影子（ui-kit 的阴影档位，不另起一套参数）。阴影的形状是 `BandShadowShape`：比底带宽一圈（左右各 32dp）、只留底下 32dp —— 直接用底带自己的矩形的话，负扩散 + 模糊会让影子在屏幕两端淡掉一半，模糊尾巴还会从底带上沿漏到状态栏那一段。
   仍然：底带与页面同色（`Primer.BackgroundPrimary`），没有色差；胶囊、放大镜、等宽字路径不变。
   钉子：`CodeFolderBackTest` 的顶栏用例加两条（阴影档位 / 阴影画在底色之前）。
   验证：`:app:compileStandardDebugKotlin` 通过；`:app:testStandardDebugUnitTest` 1856 条 0 失败 1 skipped；`:feature-browse:testDebugUnitTest` 182 条 0 失败；`:ui-kit:testDebugUnitTest` 117 条 0 失败。
   未做：真机验收。深色主题下阴影几乎看不见（阴影底线的既有结论：深色靠卡面与画布的明度差分层），这条封顶在深色下会偏弱。

㊷ **回退到 683 的顶栏，检索框加描边**（2026-12-19，versionCode 687，用户裁决「回退到683，给检索框加描边」）：
   `versionCode` 686 → 687。
   为什么：685 把顶栏改成胶囊形检索框（白底、自带影子）、686 又给底带加了一层往下投的阴影，用户真机看 686 的包后说「很怪」—— 两层影子叠在白底上；裁决回到 683 的样子，再给检索框加一圈描边。
   改了什么：
   - 五个代码文件回到 683 的内容（`git checkout df4dcfe6 -- …`，与 683 逐字节相同）：空顶栏 + `Primer.Gray100` 的底（状态栏那一截 + 48dp，画在内容之后），路径条跟着列表滚、从顶栏底下穿过。
   - `PathFilterBar` 的卡面外加一圈 1dp 描边（`Primer.Border`，与卡面同一个圆角 `CardShape`）。
   钉子：`CodeFolderBackTest` 加一条「检索框有一圈描边」。
   验证：`:app:compileStandardDebugKotlin` 通过；`:app:testStandardDebugUnitTest` 1858 条 0 失败 1 skipped；`:feature-browse:testDebugUnitTest` 182 条 0 失败；`:ui-kit:testDebugUnitTest` 117 条 0 失败。
   未做：真机验收。

㊸ **顶栏那层灰底去掉，回到全透明**（2026-12-19，versionCode 688，用户裁决「顶部的那块不同色差怎么还在？」→ 选「全透明」）：
   `versionCode` 687 → 688。
   为什么：687 按「回退到683」把五个代码文件原样恢复成 683 的内容，而 683 正是给空顶栏铺 `Primer.Gray100` 那层底的提交（当时为解决「没封顶」加的），所以灰底也一起回来了；用户真机看 687 的包后问「顶部的那块不同色差怎么还在？」，并裁决去掉它、顶栏全透明。
   改了什么：`RepositoryCodePage.kt`、`CodeFolderBackTest.kt`、`LocalEntryCreateTest.kt` 回到 682 的内容（`git checkout fb4ef2a2 -- …`，即 683 的回退态）：空顶栏 48dp 不铺任何底，路径条与列表从它底下穿过。687 的检索框描边保留（`ListRows.kt` 未动），描边那条钉子留在 `CodeFolderBackTest`。
   验证：`:app:compileStandardDebugKotlin` 通过；`:app:testStandardDebugUnitTest` 1858 条 0 失败 1 skipped；`:feature-browse:testDebugUnitTest` 182 条 0 失败；`:ui-kit:testDebugUnitTest` 117 条 0 失败。
   未做：真机验收。

㊹ **空顶栏从 48dp 收到 24dp**（2026-12-19，versionCode 689，用户裁决「微调：第一张是现状。第二张是期望」）：
   `versionCode` 688 → 689。
   为什么：688 的真机截图里路径条离状态栏太远（状态栏 40dp + 空顶栏 48dp），顶上一大块空白；用户给的期望图里路径条与列表整体高出 99px（4x 屏，24.75dp）—— 把现状图下移 99px 后与期望图逐像素比对，差别只有 1.3%（时钟与电量数字），即期望图就是同一套内容整体上移 24.75dp。
   改了什么：`CodeTopBarHeight` 48dp → 24dp（取整）。其余不动：顶栏仍全透明、不铺底；路径条仍是带描边的卡片、跟着列表滚。
   钉子：`CodeFolderBackTest` 的顶栏占高那条改成 24dp。
   验证：`:app:compileStandardDebugKotlin` 通过；`:app:testStandardDebugUnitTest` 1858 条 0 失败 1 skipped；`:feature-browse:testDebugUnitTest` 182 条 0 失败；`:ui-kit:testDebugUnitTest` 117 条 0 失败。
   未做：真机验收。期望图与 24dp 的落点差 0.75dp（3px）。

㊺ **底栏「更多」手柄换成新画的包裹箱图标**（2026-12-19，versionCode 690，用户裁决「新化一个包裹箱图标，不与已有的复用」）：
   `versionCode` 689 → 690。
   为什么：仓库页底栏第五格的手柄一直是 ⋮（三个点），和「更多」这个去处对不上；用户要一只**包裹箱**（「封装包裹箱样式」），并点名不复用图标库里已有的 `Archive`（带盖的档案箱）。
   改了什么：
   - 新增 `ui-kit/.../icons/CustomIcons.kt`：`CustomIcons.Parcel` —— 等轴测纸箱，顶面被封箱胶带分成两半、胶带翻过前棱在右面留一截；四块填充、24×24、单条路径。没有放进 `BranchbaseIcons.kt`：那份是 `tools/icons/generate.py` 从上游逐字搬的，手绘图标没有上游可搬。
   - `MorphIcons` 台账里 `MoreOpen`（`MoreHoriz ⇄ Close`）换成 `ParcelOpen`（`Parcel ⇄ Close`）：仍是**降级**（4 条子路径 vs 1 条），走 200ms 交叉过渡。
   - `MoreBubbleHandle` 收起态画包裹箱（玻璃栏的录制层同步），展开态仍是蓝底白 `✕`；读屏名本来就是「更多」。
   钉子：新增 `CustomIconsTest`（24×24、单路径、24 个节点、四块都闭合、外接框 3 / 2.2 / 21 / 21.6）；`MorphWiringTest` 的手柄那条改钉 `MorphIcons.ParcelOpen`。
   验证：`:app:testStandardDebugUnitTest` 1858 条 0 失败 1 skipped；`:ui-kit:testDebugUnitTest` 119 条 0 失败（117 + 新增 2 条）。
   未做：真机验收。

㊻ **四项挪进「更多」页，⋮ 弹窗面板移除**（2026-12-19，versionCode 691，用户裁决「弹窗原有的『拉取请求』『提交』『分支同步』『设置』挪到『更多』所对应的页面，相应的弹窗面板本体移除归档为历史」）：
   `versionCode` 690 → 691。
   为什么：690 把手柄换成了包裹箱，但它仍是一个要先点开、再选去处、再关掉的面板；四项各自是**页面**，放进「更多」页后一次点击就能到，返回也回到「更多」而不是「关掉仓库页」。
   改了什么：
   - `RepoPage` 多一项 `More`（`REPO_PAGE_MORE` → 新文案键 `repo_page_more`，10 份语言）；底栏第五格从「尾部手柄」变成普通 Tab（包裹箱图标）。
   - 新增 `RepositoryMoreContent`：拉取请求 / 提交 / 分支同步 / 设置 四行，每行一张卡面（与概览页入口行同一套）；分支同步仍按 `canPush` 门控。
   - 页面落在「更多」的子页（PR / 提交 / 设置）时，第五格保持选中。
   - 删除 `MoreBubble.kt`（412 行）：`Popup` 面板、定位、进场 / 退场、展开状态、返回键先收面板、`bubbleEntries` / `repoMoreItems` 一并移除；历史实现见 git。
   - `FloatingBar` / `GlassBar` 的尾部手柄槽位（`trailing`）随之撤掉；形变台账撤掉 `ParcelOpen`（手柄没有展开态了）。
   钉子：`CodeFolderBackTest` 改钉「底栏第五格是『更多』」；`SearchTargetModuleTest` 8 → 9 项；`FloatingBarWiringTest` 改钉槽位数 = 导航项数；`GlassBarWiringTest` / `MorphWiringTest` / `ProfileTopCardsWiringTest` 里指向手柄与面板的三条用例删除。
   验证：`:app:testStandardDebugUnitTest` 1855 条 0 失败 1 skipped（1858 − 删掉的 3 条）；`:ui-kit:testDebugUnitTest` 119 条 0 失败；`:feature-browse:testDebugUnitTest` 182 条 0 失败；`tools/i18n/check-i18n.py` 通过。
   未做：真机验收。

㊼ **仓库页底栏横向间距收紧：单格 72 → 56dp**（2026-12-19，versionCode 692，用户裁决「压缩间距为横向（图标之间），首板按照你的推荐来，后续按实机调」）：
   `versionCode` 691 → 692。
   为什么：仓库页底栏 5 格按引擎的手机档是 5 × 72 + 6 = 366dp，22dp 的图标之间隔着 50dp；用户要的是把图标之间的距离压下来。
   改了什么：
   - `AdaptiveLayoutPolicy.metrics` 多两个可选参数 `maxCellWidth` / `idealCellWidth`（默认取 `NavPlan` 的档位值），其余调用点不受影响。
   - `FloatingBar` / `GlassBar` 多一个可选参数 `maxCellWidth`；`RepoBar` 传 `RepoBarCellWidth = 56.dp`：整条栏 366 → 286dp，图标间距 50 → 34dp。
   - 图标**不跟着缩**：上限与压缩基准一起传，格宽落在上限上时图标保持基准 22dp；只有屏幕窄到格宽低于 56dp 才压。只动仓库页这一条，主界面与个人页不传。
   钉子：`AdaptiveLayoutPolicyTest` 加一条（286dp / 56dp / 图标 22dp；只传上限时图标缩到 18dp；300dp 屏格宽 54dp 时才压；2 槽位仍 150dp）；`FloatingBarWiringTest` 钉「仓库页两种材质都传 `RepoBarCellWidth`」。
   验证：`:app:testStandardDebugUnitTest` 1855 条 0 失败 1 skipped；`:ui-kit:testDebugUnitTest` 120 条 0 失败（119 + 新增 1 条）；`:feature-browse:testDebugUnitTest` 182 条 0 失败。
   未做：真机验收（首版按推荐值，等实机反馈再调）。

㊽ **底栏第一格换成 Lucide 的房子图标**（2026-12-19，versionCode 693，用户裁决「用这个版本的」——在预览图上圈了 Lucide 行的 Home 列）：
   `versionCode` 692 → 693。
   为什么：底栏第一格「项目页」原先是 Material 的圆形 i；用户从「五个候选 × 12 个图标包」的预览图里选了 Lucide 的 `house`（描边房子）。
   改了什么：
   - 新增 `ui-kit/.../icons/LucideIcons.kt`：`LucideIcons.House` —— 两条描边路径（门 + 屋顶与外墙），2 单位线宽、圆头圆角，几何逐字取自上游 `icons/house.svg`（2026-12-19 取）；`bottomTabs` 第一格换成它。
   - 描边图标不进 `BranchbaseIcons.kt`：那份是 Material 纯填充图标的生成产物。
   - 许可：Lucide 是 ISC（`house` 不在上游列出的 Feather 派生清单里）——`THIRD-PARTY-NOTICES.md` §一 加一行并附许可证原文。
   钉子：新增 `LucideIconsTest`（24×24、两条路径、节点 6 + 11、线宽 2、圆头圆角）；`CodeFolderBackTest` 加钉「底栏第一格是 Lucide 的房子」。
   验证：`:app:testStandardDebugUnitTest` 1855 条 0 失败 1 skipped；`:ui-kit:testDebugUnitTest` 121 条 0 失败（120 + 新增 1 条）；`:feature-browse:testDebugUnitTest` 182 条 0 失败；与上游 SVG 逐像素比对（480px）差 13 个像素（0.006%，抗锯齿噪声）。
   未做：真机验收。

㊾ **「更多」的三个子页：返回回到「更多」，预测性返回跟手**（2026-12-19，versionCode 694，用户裁决「效果可以，但返回和预测性返回得修一修」）：
   `versionCode` 693 → 694。
   为什么：691 把 PR / 提交 / 设置 搬进「更多」页时，它们仍是三个并列的 Tab —— 系统返回在仓库页这一层没有处理器，直接落到宿主、把整个仓库页关掉；手势返回拖走的也是整个仓库页。用户要的是「从『更多』进去，返回就回『更多』」。
   改了什么：
   - 新增 `MoreRoute`（列表 0 / 子页 1），「更多」这一格里再套一层 `PageSwitcher`：子页拿到与其它子页同一套行为 —— 前进从右侧盖上来、返回整页向右滑走、预测性返回跟手（拖的是子页，不是整个仓库页）。
   - `tabPageOf` 把 PR / 提交 / 设置 归到「更多」（深链接与旧存档同理），具体子页由 `moreChild` 记。
   - 左上角箭头在子页里也回到「更多」；切到别的 Tab 会清掉子页（留着会抢返回键）。
   - 底栏第五格不再需要「子页也选中」的特判：进了子页，这一格本来就选着。
   钉子：`RepoDeepLinkTest` 加「PR / 提交 / 设置 归到『更多』」；新增 `RepoMoreBackTest` 钉接线（嵌套切换器、箭头、切 Tab 清子页）。
   验证：`:app:testStandardDebugUnitTest` 1858 条 0 失败 1 skipped（1855 + 新增 3 条）；`:ui-kit:testDebugUnitTest` 121 条 0 失败；`:feature-browse:testDebugUnitTest` 182 条 0 失败。
   未做：真机验收。

㊿ **「开 PR 一条龙」更名「PR 行为流程」并提上「更多」列表；它与仓库设置各自拆成独立全屏页、按仓库页版式重绘；设置二级入口砍掉**（2026-12-19，versionCode 695，用户裁决「『开 PR 一条龙』入口，正式更名为『PR 行为流程』且『重绘』并挪到仓库的『更多』列表页面」「拆分为独立全屏页面，并按照仓库风格重绘」「砍掉『仓库设置（默认分支 / 分支管理 / 危险区）』二级入口，现有的更多列表中的设置入口接替其职责」）：
   `versionCode` 694 → 695。
   为什么：入口那一行「开 PR 一条龙（新建分支 + 开 PR）· 无待提交草稿」在「更多」列表里折成两行；两个页面嵌在仓库页里（底栏还在、它们自己不画顶栏），版式是决策页那套（描边事实卡），与仓库页不是一路。
   改了什么：
   - 入口：「更多」列表新增一行「PR 行为流程」（图标另造 `CustomIcons.PrFlow`：一条分支线横向伸出一支箭头；用户在三个候选里选了这一版），排在「拉取请求」下面；后缀不再挂在入口上。
   - 「PR 行为流程」页（独立全屏页，`RepoRoute.PrFlow`）：一张功能面板，现在只有「新建分支 + 开 PR」一个功能，行尾是它的状态标签（待提交 N 个文件 / 无待提交草稿）；点开进三步向导（`RepoRoute.PrFlowWizard`，再深一层）。向导与仓库设置页都按分支管理页的版式重画（浮层行卡 + `TintChip` + `TintTag` + 区块头），三步的逻辑与校验不动。向导每一步的内容包进一个 `Column`（`TabSwitcher` 的保活层是 `Box`，同一步里的说明文字、区块头与表单卡原先叠在一起）。
   - 仓库设置页（独立全屏页，`RepoRoute.RepoSettings`）：「更多」列表的「设置」直接进这里；`RepositorySettingsContent` 那张两行二级入口列表删除。结果与失败原因显示在本页，不再往宿主冒泡（`onFeedback` 删除）。
   - `DecisionScreenShell` 的嵌入分支删除（没有调用点）。`tabPageOf` 仍把 `RepoPage.Settings` 归到「更多」（深链接与旧存档）。
   - 文案：10 份 `strings.xml` 全部更名（`nav_pr_onestop` → `nav_pr_flow` 等 4 个键改名、新增 2 个键、删除 7 个不再上屏的键）。日志锚点「PR一条龙」不动（导出包的锚点词典依赖它）。
   钉子：`GlassBarWiringTest` 的「仓库设置不再套第二个顶栏」改为「仓库设置与 PR 行为流程不再嵌在仓库页里」；`CustomIconsTest` 钉新图标的几何。
   验证：`:app:testStandardDebugUnitTest` 1858 条 0 失败 1 skipped；`:ui-kit:testDebugUnitTest` 123 条 0 失败。
   未做：真机验收；语料仓库 `SunsetRNE/Branchbase-i18n` 未同步（改名 / 新增 / 删除的键）。

51 **新分支名不再预填 `patch-1`，改为推荐格式与组合**（2026-12-19，versionCode 696，用户裁决「新建分支选择那不在预设，只推荐各种格式和组合」）：
   `versionCode` 695 → 696。
   为什么：向导第①步原先把 `patch-1` 预填进输入框；用户要的是不替他想名字，只给可选的格式与组合。
   改了什么：
   - 输入框初值改为空（字段与判据不变：空 / 含空格 / 重名照旧拦）；输入框空着时下面给两组推荐：
     格式（`fix/`、`feat/`、`chore/`、`docs/`、`refactor/`、`hotfix/`）是前缀，点了填进去、光标落在末尾接着写；
     组合是完整的名字（`fix/<改动文件>`、`类型/日期`、`patch-N`），都不与现有分支重名。
   - 点任意一个推荐：填进输入框并弹出键盘；输入框里有了内容，推荐区就收起。
   - 新增纯函数 `branchNameSuggestions` / `branchSlugOf`；新增 2 个文案键（10 份 `strings.xml` 与 `tools/i18n/strings.tsv` 同步）。
   钉子：`CollabDecisionRulesTest` 加 3 条（不与现有分支重名 / 撞满九次不给那一条 / 文件名取短词）。
   验证：`:app:testStandardDebugUnitTest` 1861 条 0 失败 1 skipped；`:ui-kit:testDebugUnitTest` 123 条 0 失败；`tools/i18n/check-i18n.py --min-coverage 100` 通过。
   未做：真机验收。

52 **「PR 行为流程」页拆成七个功能平铺，每个环节都有独立入口（兜底冗余）**（2026-12-19，versionCode 697，用户裁决「增加『兜底冗余性』设计，把我框起来的那个功能拆成不同的功能平铺在这个页面，例如『草稿箱快捷入口』『分支对比』『PR 列表』等功能（需要补全设计）」）：
   `versionCode` 696 → 697。
   为什么：这一页原先只有「新建分支 + 开 PR」一个功能，三步捆在一起。任一步失败或用户中途退出，剩下的事就没有别的入口 —— 最典型的是第②步已把分支和提交落到远端、第③步开 PR 失败后退出向导：分支在、提交在、PR 不在，而向导第①步又因「分支已存在」拒绝重走。
   改了什么：
   - 面板（`PrFlowScreen`，搬进新文件 `PrFlowPages.kt`）从一行变七行，按流程顺序平铺：新建分支 + 开 PR（主路径）/ 草稿箱 / 新建分支 / 提交到已有分支 / 分支对比 / 为已有分支开 PR / PR 列表；行尾标签只写拿得到的事实（草稿数、默认对比的那一对分支），没有别的分支可比时「分支对比」那一行置灰。
   - 四个新页：草稿箱（`PrDraftsScreen`，清单与向导同一个 `pendingDraftPaths`；远端还没有的新文件按基准分支真查一次状态码，查准了才直接进编辑态）、新建分支（`PrNewBranchScreen`，命名与校验同向导第①步）、提交到已有分支（`PrCommitToBranchScreen`，目标不含默认分支）、为已有分支开 PR（`PrOpenPrScreen`，开之前用 compare 核验 `ahead_by`，没有独有提交就拦住）。
   - 两个现成页面接进来：分支对比（`BranchCompareScreen`，默认对比分支优先取本次会话刚用过的分支）、PR 列表（`PrPullsScreen` 套 `PullListContent`）。
   - 仓库页：新路由 `RepoRoute.PrFlowPage`（depth 2）；`showPrFlow` 这一条路由条件挪到文件页 / 文件列表 / PR 详情之后（草稿箱点开文件、PR 列表点开 PR 盖在它之上，返回落回 PR 行为流程），其余条件的先后不动；向导新增 `onBranchCommitted` 回调。
   - 纯函数：`prFlowCompareHead` / `prFlowBranchCandidates` / `openPrBlockReason` / `formatDraftSize` / `shortBranchName`；新增 27 个文案键（10 份 `strings.xml` 与 `tools/i18n/strings.tsv` 同步）。
   钉子：`GlassBarWiringTest` 加「PR 行为流程的每个环节都有独立入口」；`CollabDecisionRulesTest` 加 4 条；`I18nUiTextTest` 钉新判据的 3 个键；`ImeInsetsTest` 的输入框文件清单加 `PrFlowPages.kt`（归根宿主）。
   验证：`:app:testStandardDebugUnitTest` 1866 条 0 失败 1 skipped；`:ui-kit:testDebugUnitTest` 123 条 0 失败；`tools/i18n/check-i18n.py --min-coverage 100` 通过。
   未做：真机验收；语料仓库 `SunsetRNE/Branchbase-i18n` 未同步（新增的 27 个键）。

53 **向导提交成功后清掉草稿**（2026-12-19，versionCode 698，用户裁决「向导提交成功后清草稿，改变原有行为（提交+1）」）：
   `versionCode` 697 → 698。
   为什么：草稿的内容已经在向导第②步的提交里，却一直留在草稿目录里，面板与草稿箱始终显示「待提交 N 个文件」，已经提交过的改动会被再提交一次。
   改了什么：
   - 向导第②步 `commitFiles` 成功后清掉本次提交的草稿（`clearCommittedDrafts`：草稿本体 + 旁挂的 `.base` / `.remote` + 因此空掉的目录），与文件页批量提交后的清理同一套；提交失败不清，删不掉的只记日志。
   - 连带的两道闸：同一条分支上已经提交过，第②步的按钮变成「下一步」只进第③步，不再产生第二个提交；草稿已清掉后换一条分支名，第②步拦住并说明原因（`consumedDraftsReason`）—— 否则会拿基准分支的内容空提交一次，开出 diff 为空的 PR。
   - 两条提交后的提示改写（不再说「再点『提交并继续』会再产生一个提交」）；新增 1 个文案键 `error_drafts_already_committed`（10 份 `strings.xml` 与 `tools/i18n/strings.tsv`）。
   - 「提交到已有分支」页不清草稿（用户只裁决了向导）。
   钉子：`CollabDecisionRulesTest` 加 2 条（换分支名被拦 / 清草稿连旁挂文件与空目录一起收）；`I18nUiTextTest` 钉新键。
   验证：`:app:testStandardDebugUnitTest` 1868 条 0 失败 1 skipped；`:ui-kit:testDebugUnitTest` 123 条 0 失败；`tools/i18n/check-i18n.py --min-coverage 100` 通过。
   未做：真机验收；语料仓库 `SunsetRNE/Branchbase-i18n` 未同步（新增的 1 个键与改写的 2 个键）。

54 **「提交到已有分支」提交成功后同样清掉草稿**（2026-12-19，versionCode 699，用户裁决「『提交到已有分支』同步相应清理草稿行为（提交+1）」）：
   `versionCode` 698 → 699。
   为什么：698 只清了向导那一条路；「提交到已有分支」提交成功后草稿仍留在目录里，面板与草稿箱照旧显示「待提交 N 个文件」。
   改了什么：
   - 该页 `commitFiles` 成功后清掉本次提交的草稿（`clearCommittedDrafts`，与向导同一套：草稿本体 + 旁挂的 `.base` / `.remote` + 因此空掉的目录）；提交失败不清，删不掉的只记日志。
   - 本页提交成功即回到面板，没有「留在本页再提交」的状态，所以不需要向导那两道闸。
   钉子：`GlassBarWiringTest` 加「提交到已有分支成功后也清草稿」。
   验证：`:app:testStandardDebugUnitTest` 1869 条 0 失败 1 skipped；`:ui-kit:testDebugUnitTest` 123 条 0 失败。
   未做：真机验收。

55 **Actions 页分段卡上滑时收束成顶栏右上角的蓝色按钮**（2026-12-19，versionCode 700，用户裁决「向上滑动时控件动态收束为右上角的蓝色卡片按钮样式，位置在顶栏与返回按钮平齐；收束为卡片按钮时，点击相应的按钮可点击，在历史与工作流之间切换」）：
   `versionCode` 699 → 700。
   为什么：分段卡原先固定在顶栏下面、列表上面，不跟列表走；用户要它在上滑时收成顶栏右上角的一枚按钮，收起来还能切段。四条裁决：整个 Actions 页两段都收束；按钮显示当前所在段名；跟手渐进（进度 = 列表滚动距离 / 展开态占位高 46dp）；收束态切换后保持收束，两段各自记住滚动位置。
   改了什么：
   - `WorkflowTabSwitch` 重写成两种形态的矩形插值：卡片从展开态矩形收到收束态矩形，蓝色块从选中胶囊涨到整张按钮，段名跟着蓝色块走，圆角 12 → 9dp；收束态按钮与返回小卡同一行（32dp 高、右缘 12dp）。
   - `WorkflowTabContent` 用 `nestedScroll` 记下每段已滚过的距离（封顶在收束距离），两段的 `LazyListState` 提到这里；列表顶部留白 = 顶栏 + 展开态占位，滚起来从控件与顶栏小卡底下穿过去。
   - 收束态切段后保持收束，且列表顶部不留占位（首条顶到顶栏下面）；把当前列表滚回顶部才展开，占位跟着控件一起长回来（220ms）。这是真机看过首版后改的：首版按裁决留了占位，另一段在顶部时出现一条空条，用户裁决「保持收束，但收掉空位」。代价：收束态切到已滚过的列表时，那一段的行比切走前高 46dp。
   - 有凭据横幅时按钮仍落在顶栏那一行（宿主量出横幅下沿传进来）。
   - `:ui-kit` 新增 `morphingCardSurface`（`cardShadow` 加 `cache` 参数）：变形中的卡片尺寸每帧都变，阴影不进位图缓存。
   钉子：`LargeTextLayoutTest` 对这个控件的断言改为「行高与收束态按钮高都只定下限」。
   验证：`:app:testStandardDebugUnitTest` 1869 条 0 失败 1 skipped；`:ui-kit:testDebugUnitTest` 123 条 0 失败；`tools/i18n/check-i18n.py --min-coverage 100` 通过。
   未做：收掉占位那一版的真机验收（首版真机看过，另一段在顶部时留空条）。

56 **静默安装的包改经管道交给 `pm`**（2026-12-19，versionCode 701，用户裁决「stdin 走管道」）：
   `versionCode` 700 → 701。
   为什么：675 把静默安装改成流式（`-S <字节数>` + 标准输入重定向到安装包）之后，真机仍两档都失败
   （2026-12-19 日志，versionCode 699：`cmd: Failure calling service package: Failed transaction (2147483646)`）。
   那句是原生 `cmd` 打的 —— 发给 system_server 的 binder 事务被内核拒了，Java 侧没跑到；内核 `binder_translate_fd()`
   在 fd 交接前调 `security_binder_transfer_file()`，SELinux 要 system_server 对这个标签的文件有 `fd use` + `file read`，
   而下载落在 `getExternalFilesDir`（FUSE，`u:object_r:fuse:s0`）答不上来。675 只是把同一条拒绝从 Java 层挪到了内核层。
   改了什么：
   - 新增 `core/update/SilentInstallCommand.kt`：`silentInstallCommand(apkPath, sizeBytes)` = `cat '<包>' | pm install -r --user 0 -S <字节数>`，
     root 与 Shizuku / adb 两档共用；`RootCommands.rootInstallCommand` 撤掉，`RootInstaller` 直接调它。
   - `ShizukuUserService` 从 `ProcessBuilder(pm …).redirectInput(apk)` 改成 `sh -c "<同一条命令>"`。
   - 钉子：新增 `SilentInstallCommandTest`（拼法、路径只在 `cat` 那一侧、不重定向）；`UpdateWiringTest` 改钉「两档共用同一条命令」与「不再 `redirectInput(`」。
   验证：`:app:testStandardDebugUnitTest` 1869 条 0 失败 1 skipped。
   未做：真机验收（root 与 Shizuku 两档各一次）。

57 **系统安装器拉起这一段补全日志**（2026-12-19，versionCode 702，用户裁决「补全系统安装器拉起日志」）：
   `versionCode` 701 → 702。
   为什么：`installDownloadedApk` 原先整个是静默的 —— 静默安装两档都失败之后，日志里只剩「静默安装失败，改用系统安装器」那一行，
   交给安装器了没有、为什么没交到，一行都查不到（2026-12-19 日志）。
   改了什么：
   - 三种结局各写一行，tag `[SystemInstaller]`：已交给系统安装器（INFO，带文件名与字节数）/ 拉起失败（WARN，带 `installApk` 给的原因）/
     没有「安装未知应用」授权（WARN，写明授权页有没有拉起来；授权页自己拉不起来另有一行）。
   - 钉子：`UpdateWiringTest` 新增「系统安装器的三种结局都写日志」。
   验证：`:app:testStandardDebugUnitTest` 1870 条 0 失败 1 skipped。
   未做：真机验收。

58 **新增「下载行为」日志**（2026-12-19，versionCode 703，用户裁决「新增『下载行为』的日志记录」）：
   `versionCode` 702 → 703。
   为什么：`:downloader` 原先一条日志都不写 —— 2026-12-19 日志里 38 MB 的更新包下了 11 分钟，是网络慢还是应用慢，无从判断。
   改了什么：
   - 模块新增 `DownloadLog.kt`（`DownloadLogLine` / 两档级别 / 进度里程碑 / 时长 / 均速 / 只取 host），`DownloaderConfig` 新增 `downloadLog` 注入点
     （依赖方向不变：模块不引用 App 的 Logger）。
   - 逐环节发一行：入队 / 重复入队 / 用户取消 / 重试（`DownloaderRuntime`）；开始（从头还是续传）/ 每 10% 一行进度 / 完成（用时、均速、sha256、落盘位置）/
     失败（分类码、已下、用时）/ 前台服务被拒 / 累计超时（`DownloadService`）；跳转（只记 host）/ 响应（状态码、总量）/ 异常（连接阶段还是读取阶段、只记类名）（`HttpDownloadEngine`）。
   - 壳在 `BranchbaseApp` 接到 `Logger`，tag「下载」，任务 id 拼在行首；失败与被拒走 WARN。tag 登记进 `LOG_ANCHORS`（导出包的 `report.md` 会带上这个词）。
   - 日志里不写整条地址与异常原文（下载地址可能带签名参数）。
   - 钉子：`:downloader` 新增 `DownloadLogTest`；`:app` 新增 `DownloadLogWiringTest`（壳注入 + 模块每个环节都发 + 不放整条地址）。
   验证：`:app:testStandardDebugUnitTest` 1873 条 0 失败 1 skipped；`:downloader:testDebugUnitTest` 75 条 0 失败。
   未做：真机验收。

59 **新增「应用帧率」二级入口与功能**（2026-12-19，versionCode 704，用户裁决「新增『应用帧率』（文档记为『应用内局部刷新与帧率控制』）的二级入口（位置在设置的『通用』页面）与功能，其行为模型分别是：跟随系统、120、90、60」）：
   `versionCode` 703 → 704。
   为什么：用户裁决。仓库与历史里没找到「应用内局部刷新与帧率控制」这一节，按裁决给的行为模型实现，规格记在 `settings-design.md` §二十九。
   改了什么：
   - 新增 `ui/settings/AppFrameRate.kt`：四档枚举 `AppFrameRate`（`FOLLOW_SYSTEM` / `HZ_120` / `HZ_90` / `HZ_60`）、屏幕支持判定、运行时单一真源 `AppFrameRateRuntime`、落窗口 `applyAppFrameRate`。
     API 30+ 走 `LayoutParams.preferredRefreshRate`（同时把 `preferredDisplayModeId` 归 0，两者只留一个）；API 24–29 退到 `preferredDisplayModeId`，按刷新率挑一个分辨率不变的显示模式。
     屏幕不支持这一档时退回「跟随系统」并记 WARN；不改系统设置，只管本应用自己的窗口。
   - 新增 `ui/settings/AppFrameRateScreen.kt`（`SubPage.AppFrameRate`，depth 2）：四档单选；屏幕不支持的档位带「屏幕不支持」，点了不生效。
   - 「通用」页加一行入口（图标 `Speed`，值列读单一真源）；落盘键 `app_frame_rate`（存 `name`）。
   - `MainActivity` 启动时在 `setContent` 之前落一次，之后收 `AppFrameRateRuntime` 的变化立刻落。
   - 文案 6 个键进 10 份 `strings.xml`（非中英文是机器草稿）。
   - 钉子：新增 `AppFrameRateTest`；`SettingsSpecTest` 新增「通用页的应用帧率只剩入口_四档在独立页」并补 `subPageDepth` 清单；`ProfileSubPageStackTest` 的 `settingsPages` 同步补上。
   验证：`:app:testStandardDebugUnitTest` 1878 条 0 失败 1 skipped；i18n 校验通过。
   未做：真机验收（各档切一次，看日志 `[设备] 应用帧率 ▸ …` 与随后的 `[设备] 刷新率变化 …`）。

60 **授权页从 application context 拉起补上 `NEW_TASK`**（2026-12-19，versionCode 705，用户裁决「修复它，提交+1」）：
   `versionCode` 704 → 705。
   为什么：702 排查时顺带发现 —— 更新链路（`UpdateInstall.finish`）传给 `installDownloadedApk` 的是 application context，
   拉「安装未知应用」授权页时没带 `FLAG_ACTIVITY_NEW_TASK`，`startActivity` 当场抛 `AndroidRuntimeException`，
   之前被 `runCatching` 吞掉，授权页在更新链路里从来没开过。发布附件 / 工作流产物两条路传的是 Activity，不受影响。
   改了什么：
   - `installDownloadedApk`：先把 context 拆到 Activity 为止（`findActivity()`，兼容包了一层的 wrapper）；拆不到才给授权页的 Intent 补 `FLAG_ACTIVITY_NEW_TASK`。
     从 Activity 拉的那两条路不加 —— 设置页要叠在本应用的任务上，按返回直接回到这里。
   - 日志措辞从「已拉起授权页」改成「已请求拉起授权页」：不抛异常 ≠ 页面出来了，应用在后台时系统（API 29+）会静默拦下这次拉起。
   - 钉子：`UpdateWiringTest` 新增「授权页从非 Activity 的 context 拉起要带 NEW_TASK」。
   验证：`:app:testStandardDebugUnitTest` 1879 条 0 失败 1 skipped。
   未做：真机验收；应用在后台（下载在后台完成）时系统会拦下这次拉起，这条没修。

61 **切到后台时弹一次下载横幅**（2026-12-19，versionCode 706，用户裁决「当应用后台存在下载东西，未开启上岛的情况下应用从前台切到后台时会弹一次横幅通知（加日志记录），具体内容根据具体情况提示（提交+1）」）：
   `versionCode` 705 → 706。
   为什么：用户裁决。进度通知是 LOW、静默、常驻的，切到后台时用户不知道下载还在不在跑。
   改了什么：
   - App 侧新增 `core/update/BackgroundDownloadNotice`：最后一个可见的 Activity 不可见后等 1 秒再确认仍停在后台（旋转 / 重建 / 快速切回来不算），然后交给 `:downloader`。
   - `:downloader` 新增 `DownloaderRuntime.onAppBackgrounded` 与纯函数 `backgroundNoticeOf`（`BackgroundNotice.kt`）：四道闸门 —— 上岛已生效（「开关开着 ∧ 有可用扩展 ∧ 谷歌那条路还要系统放行提升」）、横幅或静默开关关着、通知发不出去，都只记一行日志不弹；
     每个任务只弹一次（重新入队算新的一次）。弹的那一条复用「下载完成提醒」渠道，固定通知 id。
   - 内容：一个任务 → 「下载在后台继续」+「<任务标题> · 42% · 12.3 MB / 38.0 MB」（排队中给「排队中，轮到时自动开始」）；多个任务 → 「N 个文件在后台下载」+ 正在下载的那条。
   - 模块文案 4 个键进 10 份 `strings.xml`（非中英文是机器草稿）。
   - 钉子：`:downloader` 新增 `BackgroundNoticeTest`；`:app` 的 `UpdateWiringTest` 新增「切到后台的下载横幅有防抖_弹不弹由模块决定」。
   验证：`:app:testStandardDebugUnitTest` 1880 条 0 失败 1 skipped；`:downloader:testDebugUnitTest` 80 条 0 失败；i18n 校验通过。
   未做：真机验收。

62 **「安装方式」面板加「应用不在前台时直接拉起安装器」**（2026-12-19，versionCode 707，用户裁决「在『安装方式』的抽屉上加选项，应用非前台时是否直接拉起安装器，默认关；开启时走全屏意图、关闭时，则横幅通知和通知栏提示安装按钮，点击安装按钮则触发全屏意图拉起安装器（提交+1）」）：
   `versionCode` 706 → 707。
   为什么：705 只补了 `NEW_TASK`；应用在后台（下载在后台完成）时系统仍会静默拦下直接拉起，Toast 也没人收。
   改了什么：
   - 「安装方式」面板加一个开关，默认关，落盘 `update_install_background_direct`；开关跟着面板的显示条件走（追更开着、自动更新不是关、静默安装开着）。
   - 新增 `ui/update/UpdateInstallNotifications`：更新包已就绪（横幅 + 「安装」按钮；开关开着且已授予「全屏通知」时另挂全屏意图）、静默安装成功、校验失败三条后台通知。
     安装按钮用普通 `PendingIntent`（点通知属于用户操作，系统放行）；没有「安装未知应用」授权时按钮与全屏意图都先跳授权页，回来再点一次；通知发不出去只记日志。
   - 「全屏通知」要用户单独授予（API 34+ 非电话 / 闹钟类应用默认没有）：清单声明 `USE_FULL_SCREEN_INTENT`；没授予时全屏意图只会退化成横幅，所以按「关」那套走，并在开关旁给「去授权」入口（从授权页返回时重读）。
   - 更新包的「下载完成」通知由 App 接管：`:downloader` 新增 `DownloaderConfig.takeOverFinishedNotification`（壳按任务 id 前缀 `update:` 认），成功时模块不发、校验之后由 App 发；失败通知仍由模块发。
     `DownloadActions` 新增 `installIntent()`（安装器 Intent 单独拿得出来，模块不替调用方 `startActivity`）。
   - `UpdateInstall.finish` 按 `UpdateRuntime.foreground` 分流：前台照旧直接拉起，后台改发通知。
   - 文案 9 个键进 10 份 `strings.xml`（非中英文是机器草稿）。
   - 钉子：`UpdateWiringTest` 新增三条（后台完成时发通知 / 完成通知由 App 接管 / 抽屉里的开关默认关且未授权给去授权）。
   验证：`:app:testStandardDebugUnitTest` 1883 条 0 失败 1 skipped；`:downloader:testDebugUnitTest` 80 条 0 失败；i18n 校验通过。
   未做：真机验收。

### 2.3.0

`v2.3.0` 正式版：把上一个正式版 `v2.2.0` 之后的 56 个提交（versionCode 590–645）收成正式版 ——
文件页的三段视图与语法高亮（601–609、622–634）、应用内更新 / 维护公告 / 重大事件推送（610–621）、
搜索页空态的「热门仓库」（600）、「Git 行为管理」与停靠边（597–599）、顶栏与底栏的入口重排（590–596）、
拉取取消不再卡死（635）、账号令牌校验链路重做（636–642）（`build-release.yml` 按 `versionName` 生成 tag `v2.3.0`）。

① **发版准备**（2026-12-16，versionCode 643 / 645，用户裁决「批准推送，以正式版本发布」「CI 红了，修复之后以 2.3.0 发版吧」）：
   `versionName` 2.2.8 → 2.2.9（643，按 §一.3「发正式版 → 抬修订位」）→ **2.3.0**（645，用户裁决改抬次版本：
   2.2.1–2.2.8 这条 beta 线攒下的文件三段视图、应用内更新与推送是成体系的新能力，对应 §一.3 第二行）、
   `versionCode` 642 → 645。已推送的 643 不改写历史，版本号在 645 改。
   正式版 APK 由 release 流水线在 CI 上用 release 签名构建；发布页锚定上一个正式版标签 `v2.2.0`，
   590–645 的提交逐条进发布页（英文区取自各提交的 EN: 行）。
   验收状态：622–634（语法高亮）已真机走查；635–642（拉取取消、令牌校验链路）与 618–621
   （系统通知、静默安装、重大事件）没有做真机验收。

② **取消标记的测试共用互斥锁**（2026-12-16，versionCode 644，用户裁决「CI 红了，修复之后以 2.3.0 发版吧」）：
   643 推上去后 CI 的 `2 rust` 红在 `git::tests::clone_error_keeps_other_failures_verbatim`：期望
   「clone 失败: authentication required but no callback set」，拿到「clone 已取消」。
   根因是测试之间的竞态，不是产品代码：`map_clone_error` 会读进程级的取消标记，而这条测试没拿
   `CANCEL_TEST_LOCK`，撞上别的测试把标记置位的那一瞬就拿到「已取消」。本地 8 线程连跑 80 次复现（第 35 次），
   补上锁并先清标记后连跑 200 次不再失败。

### 2.2.8

测试版：拉取仓库点取消后不再卡在「正在取消…」（versionCode 635）。

① **拉取仓库 / 加深历史：取消不再无限期卡住**（2026-12-16，versionCode 635，用户裁决「一个问题算一个提交，先修，按版本号测试版 2.2.8 算，然后推送到远端」）：
   `versionName` 2.2.7 → **2.2.8**、`versionCode` 634 → 635。
   为什么：真机事故 —— 拉取 `SunsetRNE/DSH-Chroot` 到 10%（已接收 2.9 MB）点取消，弹窗停在「正在取消…」直到强杀 App。
   根因三条，缺一不可：
   (1) 取消只是一个进程内标记，唯一检查点是传输进度回调，而 libgit2 每收满 100 KiB 才调一次 —— 连接静默时一次都不来；
   (2) 没设任何超时：libgit2 的 socket 读是阻塞 `recv`，静默的连接让线程永远等下去（旧注释里「等到下一次超时」的前提在代码里并不存在）；
   (3) 弹窗在运行中是模态、取消后按钮置灰，没有上限也没有退路。
   顺带更正一句旧结论：代码注释与设计文档写的「libgit2 没有取消句柄」不准确 —— `git_remote_stop()` 在 1.7.2 就有，
   但它只是把传输层的取消位翻过去、检查点同样在「下一次网络调用返回之后」，而且 clone 的 remote 是 `RepoBuilder::clone` 内部建的、调用方拿不到。
   改了什么：
   - 引擎：`init_network_timeouts()` 用 `git_libgit2_opts` 设服务端读超时 60 秒 / 连接超时 30 秒（进程级全局，只对 HTTP(S) 生效，pull / push / fetch 一并受益）；
     `sideband_progress` 也读取消标记（远端生成 pack 的那段时间只有它会到）；检出阶段挂 `notify` 读取消标记 ——
     实测 libgit2 1.7.2 不把 `notify` 的中断当错误传出来（文件一个不写、`clone()` 照样返回成功），所以 `clone_repo` 成功返回后还要复查标记，命中就清场并报 `CANCELLED`。
   - 界面：取消后 10 秒引擎仍未停，弹窗换一行「仍在等网络回应…」并给「后台等待」（收起弹窗、引擎继续收尾、结果照常落任务记录）；
     clone 的收尾放进 `NonCancellable`（与加深运行器一致），不留下永远 RUNNING 的记录；引擎还在收尾时再点「拉取仓库」给一句提示而不是静默吞掉。
   - 文案：`clone_cancel_waiting_network` / `action_background_wait` / `clone_still_running`，10 份语言（非中英文为机器草稿，待校对）。
   钉子：`network_timeouts_round_trip`（超时真的设进了 libgit2；选项号是手写的，写错会读回 0）、`sideband_回调_读取消标记`、
   `检出阶段_读取消标记`（钉住「文件不写但返回成功」这个 libgit2 行为）；碰取消标记的测试共用一把锁。
   验证：`cargo check --all-targets` 通过；`cargo test` 全绿（单测 192 + 集成 35）；`check-i18n.py --min-coverage 100` 通过；
   `:app:testStandardDebugUnitTest` 1810 条 0 失败 1 skipped。
   未做：真机验收（Rust 改动要装 CI 的 beta 包）；libgit2 升级（1.7.2 → 1.9.x，另行排期）。

② **删除失效的令牌校验死代码**（2026-12-16，versionCode 636，用户裁决「总共 7 条，一个问题，一个提交，批准都修复」）：
   `versionCode` 635 → 636。
   为什么：`core/src/auth/token.rs` 的 `TokenStore`（含 `validate`）与 `core/src/auth/mod.rs` 的 `AuthManager` 全仓没有任何调用方 ——
   登录、续期、校验三条链路都在 Android 侧（`AccountStore` / `AccountRenewal` / `AccountChecks`），JNI 只用 `OAuthClient`。
   而 `TokenStore::validate` 不只是没人用：它打的是 `https://{host}/user`，即 `github.com` 的**网页**而不是 `api.github.com`，
   跟随重定向后拿到 200 登录页，`is_success()` 对任何令牌都成立 —— 一旦有人接上它，「令牌有效」的结论就是假的。
   删掉比留一段带错代码更安全。
   改了什么：删 `core/src/auth/token.rs`；`auth/mod.rs` 只留 `oauth` 与 `twofactor` 两个模块及各自的再导出；
   `lib.rs` 的模块说明与 `branchbase-core-rust` skill 的模块地图同步去掉 `token.rs`。
   未动：`core/src/auth/twofactor.rs`（`TwoFactorVerifier` 同样没有调用方，但不在这一条问题里，留给用户裁决）。
   验证：`cargo check --all-targets` 通过；`cargo test auth::` 通过。未做：真机验收（纯删除，无行为变化）。

③ **会话写入改为「比较后写入」，旧快照不再覆盖新令牌**（2026-12-16，versionCode 637，用户裁决「总共 7 条，一个问题，一个提交，批准都修复」）：
   `versionCode` 636 → 637。
   为什么：启动恢复那条路 `persistAccount(active.session)` 拿的是**读表那一刻的快照**，写回走 `AccountStore.add` 整条覆盖。
   它的顺序保证（先补 `user`、再续期）只管得住自己这条协程；`StartupWork` 里的 `AccountChecks.checkAll` 在另一条协程，
   撞 401 后的续期同样会写账号表。会话缺 `user` 时 `persistAccount` 要先发 `/user`（最多 3 次、退避 1s / 2s），
   这段窗口里续期一旦先完成，快照再写回去就把新 access token 连同新 refresh token 盖掉 ——
   而旧 refresh token 已被消费，下一次续期必然失败，用户只能重新登录。
   改了什么：
   - `AccountStore.planUpsert` / `add` 新增 `baseToken`：非 null 表示「这份会话是基于这枚令牌做出来的快照」，
     表里那条记录已不在（并发删号 → 不复活）或令牌已不是它（并发续期 / 重新登录 → `stale`，一个字节都不写、也不夺当前账号）；
     登录 / 重新授权不传，权威写入。
   - `AccountStore.updateSession` 新增 `expectedToken` 并返回是否写入；`AccountRenewal` 的写回带上它，
     落空时以表里现在那枚为准（续期在途时用户重新登录了同一个账号，登录那条链胜出）。
   - `LoginViewModel` 启动恢复按快照传 `baseToken`，过时则记一行日志、不写回。
   钉子：`AccountRenewalTest` 补 4 例（快照一致照写 / 令牌被换掉整条不写 / 账号被删不复活 / 权威写入照写）；
   `SingleFlightRefreshTest` 补 2 例（续期在途重新登录 → 不写回、以登录那枚为准；续期在途删号 → 返回 null）。
   验证：`:app:testStandardDebugUnitTest` 1816 条 0 失败 1 skipped。未做：真机验收。

④ **冷启动改为按到期时间续期，不再每次启动都消耗一次性 refresh token**（2026-12-16，versionCode 638，用户裁决「总共 7 条，一个问题，一个提交，批准都修复」）：
   `versionCode` 637 → 638。
   为什么：启动那条路（`LoginViewModel.renewActiveSession`）此前**无条件**续期。refresh token 是一次性的：每次冷启动都消耗一枚，
   并把当前 access token 立刻作废 —— 与首页并行取数的请求落在那个窗口里就撞 401（消息模块的注释写着「撞 401 是常态」），
   而 POST 成功到落盘之间进程若被杀，新 refresh token 就丢了，只能重新登录。令牌本身明明带着 `expires_in`
   （GitHub App 的 user token 是 8 小时），却从来没人读。
   改了什么：
   - 令牌段新增 `expires_at`（epoch 毫秒）：拿到令牌那一刻由 `expires_in` 折算（登录走 `AccountRenewal.stampExpiry`，续期走 `swapToken`）；
     签发时没有 `expires_in` 的（PAT、不过期的 OAuth 令牌）显式记 `null` = 不过期；升级前的老会话没有这个键 = 未知。
   - `AccountRenewal.needsRenewal`：没有 refresh token → 不续；未知 → 续一次把时间学回来；不过期 → 不续；到期 / 临期（5 分钟窗口）→ 续。
     启动改走 `renewIfNeeded`，跳过时记一行日志（还剩多少分钟）。
   - 快照（启动恢复）**不**补算 `expires_at`：那会把一枚快过期的令牌说成还能再活 8 小时。
   - 撞 401 之后的被动续期不变（`AccountChecks` 与消息模块）。
   钉子：`AccountRenewalTest` 补 11 例（`needsRenewal` 6 种情形 / `stampExpiry` 3 / `swapToken` 2）；
   `SingleFlightRefreshTest` 补 1 例（续期写回的会话带绝对到期时刻）。
   验证：`:app:testStandardDebugUnitTest` 1828 条 0 失败 1 skipped。未做：真机验收。

⑤ **统一 401 自愈闸门：所有带令牌的调用都走「被拒 → 单飞续期 → 重试一次」**（2026-12-16，versionCode 639，用户裁决「总共 7 条，一个问题，一个提交，批准都修复」）：
   `versionCode` 638 → 639。
   为什么：令牌 8 小时过期，而续期入口只有三处 —— 冷启动、账号健康检查、消息与首页的读路径。
   仓库、搜索、个人页、下载、git 推拉、消息的**写**操作全部直连引擎，撞 401 就直接失败，
   用户得重启 App 或进一次账号页才能整体恢复。「401 自愈」是策略，却散在调用方手里。
   改了什么：
   - 新增 `core/AuthGate.kt`：闸门本体 + 续期端口 + 「被换掉的旧令牌」登记表。
     判据：401 且响应像 GitHub 的，或 git 的 `AUTH_FAILED`；403 / 404 / 5xx / 代理与门户的 401 都不算。
     最多重试一次；续期按账号单飞（`AccountRenewal`）；续期失败退避 30 秒；找不到账号（仓库级凭据、已删账号）就不续；
     写操作也重试（401 = 没通过认证，请求一定没被执行）；调用方被取消时不续不重试。
   - `RustBridge` 新增 `api()` 包装，**70 处**带令牌的调用改走它（读、写、git 推拉、release 资产上传都在内）；
     另 2 处 —— `getJsonWithMeta`（信封）与 `gitPushToFork`（可空返回）—— 直接过闸门本体。
     原始串进原始串出，各包装自己的折叠与 `try` 留在外面 —— 闸门必须看到引擎原话才认得出 401。
   - 界面里 `remember` 住的旧令牌：续期成功后登记「旧令牌 → 账号」，闸门拿到表里已没有的令牌时据此直接换成账号现在那枚，不发请求。
   - `BranchbaseApp` 装上续期端口；消息模块的 `requestWithRenew` 原样保留作第二道。
   - 闸门接进来之后，各包装的 `try` / `runCatching` 位于 `withContext` 之上，会吞掉协程取消（调用方被取消后还会继续跑）；
     统一改为先放行 `CancellationException`（含 `gitPushToFork`）。
   钉子：`AuthGateTest` 16 例（判据 / 续期重试 / 续不了原样交回 / 失败退避 / 旧令牌登记 / 源码钉子：
   `RustBridge` 里带令牌的 native 调用一个都不许绕过闸门、包装层的 `try` / `runCatching` 不许吞掉协程取消）。
   验证：`:app:testStandardDebugUnitTest` 1844 条 0 失败 1 skipped。未做：真机验收。

⑥ **成功证据改在闸门里记，覆盖全部带令牌的 API 调用**（2026-12-16，versionCode 640，用户裁决「总共 7 条，一个问题，一个提交，批准都修复」）：
   `versionCode` 639 → 640。
   为什么：`ApiEvidence` 的注释写着「`RustBridge.getJson` 是所有请求的必经之路」，实际只有 `getJson` 与 `getJsonWithMeta` 两个入口记证据；
   `getMyRepos`、`getCurrentUser`、`searchRepositories`、GraphQL、`postJson` 等几十个具名导出都不记。
   账号健康检查在下「令牌已失效」这种重结论之前要查「同一个 token 最近成功过没有」—— 拿不到证据，这条交叉验证就形同虚设，
   而它要防的正是真机上「应用明明能用、界面却挂着令牌已失效」的误判。
   改了什么：`RustBridge.api()` 在每次尝试成功时（非空、且不是 `ERROR:` 开头）记一笔，记的是**这一次实际用的令牌**（重试时是新令牌）；
   `getJson` 不再自己记；`getJsonWithMeta` 在闸门 lambda 里按信封 2xx 记。
   git 操作在桥接层拿不到 host（证据按 host + token 隔离），不记。
   钉子：`AuthGateTest` 补 1 例源码钉子（闸门里至少两处记、任何包装都不得自己记）。
   验证：`:app:testStandardDebugUnitTest` 1845 条 0 失败 1 skipped。未做：真机验收。

⑦ **403 不再算「令牌已失效」，新增「权限不足」状态**（2026-12-16，versionCode 641，用户裁决「总共 7 条，一个问题，一个提交，批准都修复」）：
   `versionCode` 640 → 641。
   为什么：`checkStatusFromResponse` 把 GitHub 形状的 403 一律判成「令牌已失效」。但令牌过期 / 被吊销一律回 401；
   403 是缺 scope、细粒度密钥没给权限、组织 SAML 强制这类「重新登录也未必有用」的事 —— 账号页挂着「令牌已失效」，
   用户会去反复重登，而真正该做的是补权限。两种问题的出路完全不同，结论却写成同一个。
   改了什么：
   - `AccountStatus` 新增 `FORBIDDEN`（权限不足）；`checkStatusFromResponse` 里 403（除封禁 / 限流文案外）判 `FORBIDDEN`，401 才是 `INVALID`。
   - 账号健康检查：`FORBIDDEN` 进「重结论」集合（照样换端点复核一次）；续期与交叉验证仍只对 `INVALID` —— 续期换不出权限。
   - 账号页：三处语义色与页头汇总同步（权限不足按红色档；汇总顺序 失效 > 权限不足 > 限流 > 连不上）。
   - 文案：`account_status_forbidden`，10 份语言（非中英文为机器草稿，待校对）。
   钉子：`AccountStatusTest` 的 403 用例改为断言 `FORBIDDEN`，并补 SAML 与引擎稳定码两种写法。
   验证：`:app:testStandardDebugUnitTest` 1845 条 0 失败 1 skipped；`check-i18n.py --min-coverage 100` 通过。未做：真机验收。

⑧ **网页会话读路径校验登录态 + 校验链路设计文档**（2026-12-16，versionCode 642，用户裁决「总共 7 条，一个问题，一个提交，批准都修复，设计更完善的校验链路」）：
   `versionCode` 641 → 642。
   为什么：`repo_embedded` 只看 2xx。Cookie 过期后 GitHub 对公开页仍回 200，只是把人当游客：
   `viewerHasStarred` / `canStar` / `canWatch` 全是 false，调用方只能靠 `canStar != false` 猜，
   而「事件清单」那条路连猜都没有。写路径（`post_form`）早就用 `user-login` 判失效，读路径却没有。
   改了什么：
   - 引擎：`repo_embedded` 带了 Cookie 却拿到未登录页面 → 稳定码 `WEB_SESSION_EXPIRED`；`post_form` 的两处失效也换成同一个码；
     新增纯函数 `is_logged_out`（`user-login` meta 为空）。没带 Cookie 的匿名访问不算失效。
   - 壳：`RustBridge.webRepoEmbedded` 返回三态（`Data` / `SessionExpired` / `Unavailable`）；
     `RepoActions` 拿到失效就清掉过期 Cookie（连同 WebView 里的），判定改走 GraphQL，事件清单按未登录再取一次；
     `setWatch` 的引擎错误改走 `engineErrorText`（稳定码换本地化文案）。
   - 码表：`EngineCodes.WEB_SESSION_EXPIRED` + `engine_error_web_session_expired`，10 份语言（非中英文为机器草稿，待校对）。
   - 文档：新增 `docs/specs/auth-chain-design.md`（分层 / 会话 JSON 契约 / 写入纪律 / 主动续期 / 被动自愈 / 账号状态表 /
     网页会话 / 稳定码 / 已知边界 / 钉子），`docs/README.md` §五 加索引行。
   钉子：`web.rs` 补 2 例（`user-login` 判据 / 失效带稳定码）；`EngineErrorTest` 补 1 例（码 → 文案）。
   验证：`cargo test --lib api::web` 7 条通过；`:app:testStandardDebugUnitTest` 1846 条 0 失败 1 skipped；
   `:core-json:testDebugUnitTest` 25 条通过；`check-i18n.py --min-coverage 100` 通过。未做：真机验收（Rust 改动要装 CI 的 beta 包）。

### 2.2.7

测试版：文件页加视图轨道（Markdown / 代码 / 纯文本）—— 引入「预览」态（versionCode 601 起）。

① **文件页视图轨道卡**（2026-12-15，versionCode 601，用户裁决「按 A 算，卡片滑轨算一个提交」「只在 .md / .markdown 上给三段；不是的，算两段」「批准开工」）：
   `versionName` 2.2.5 → **2.2.7**、`versionCode` 600 → 601。
   为什么：文件页此前只有「查看 / 编辑」两态，README 这类文档也只能看源码。
   轨道只管「怎么看」，编辑 / 保存只管「能不能改」，两条轴互不干扰（方案 A）：编辑态下切到 Markdown 就是预览当前草稿，切回代码光标与撤销历史还在。
   唯一一处轨道自己动：按「编辑」时若停在 Markdown，落到代码 —— 预览里没有能打字的地方。
   段数按扩展名：`.md` / `.markdown` 三段（Markdown / 代码 / 纯文本），其余两段（代码 / 纯文本）；加载中 / 出错时不画轨道。
   新文件（代码页「创建」进来的）直接进编辑态、还没有原文可预览，默认落在代码；其余文件默认第一段（Markdown 文件即预览）。
   摆位：顶栏已有返回卡 + 文件名卡 + 编辑 / 保存，三段放不进右上角，轨道在顶栏下面单独一行、左对齐（同热门仓库面板的周期轨道）。
   Markdown 预览复用 Issue 评论的块渲染（`:feature-browse` 的 `MarkdownBlock`，从 `MarkdownBody` 拆出），按块喂进 `LazyColumn`；
   相对链接按**文件所在目录**解析（`MarkdownLinkBase` 新增 `basePath`），`docs/guide.md` 里的 `../README.md` 落到 `docs/README.md`；
   链接一律走系统浏览器（经 `isSafeExternalUrl` 守卫），页内锚点不可点。
   （**604 起这一段的预览改走了仓库首页 README 的渲染器**：`MarkdownBlock` 与 `MarkdownLinkBase.basePath` 已撤回，见 ④。）
   文案：`view_mode_markdown`（`translatable="false"`）/ `view_mode_code` / `view_mode_plain_text`，10 份语言。
   钉子：`FileViewerViewModesTest`（段数纯函数 3 例 + 壳接线 4 例）；`MarkdownBodyTest` 补「相对链接按文件所在目录解析」。
   验证：`:app:testStandardDebugUnitTest` 1701 条 0 失败 1 skipped；`:feature-browse:testDebugUnitTest` 176 条 0 失败；`check-i18n.py --min-coverage 100` 通过。
   未做：真机验收；纯文本与代码两段此版外观相同（602 起按选项分底色与排版）；代码语法高亮（603）。

② **文件页底色与排版跟着视图选项走**（2026-12-15，versionCode 602，用户裁决「Markdown、纯文本落在白底上，纯文本用比例字体、换行、不带行号。只有代码保留灰底。」）：
   为什么：601 的轨道接上了，但纯文本与代码两段外观完全一样，Markdown 预览也压在整页的代码灰面上 ——
   切换时看不出换了视图，页面的「灰扑扑」也没动。
   底色：页面底色按选项取 —— 代码 `CodeSyntax.CodeBg`，Markdown 与纯文本 `Primer.BackgroundPrimary`
   （加载中 / 出错时仍是代码面）；编辑器的底色与同一段的只读正文一致。
   纯文本：比例字体 + 自动换行 + 不带行号，14sp / 22sp；查看态是按行懒加载的 `Text`（`FileViewerPlainBody`），
   编辑态是同一套字号行高的 `EditorAppearance.PLAIN`。
   代码：等宽 + 行号 + 横向滚动，12sp / ≈16dp，灰面不变。
   编辑态切到 Markdown 预览时编辑器**留在组合里**（alpha 0 + 只读 + 收起键盘），切回来光标与撤销历史还在 ——
   这是方案 A 的兑现，601 那版切走就释放了编辑器。
   `:editor` 新增 `EditorAppearance { CODE, PLAIN }`：运行中切换只换外观（字体 / 字号 / 行号 / 换行 / 括号配对），不重建编辑器。
   钉子：`EditorAppearanceTest` 3 例；`FileViewerViewModesTest` 补「底色跟着选项走」「纯文本正文是比例字体、换行、无行号」
   「编辑态切到预览时编辑器留在组合里」等 4 例；`FileEditorWiringTest` 的底色钉子改为「按选项算出的表面色」。
   验证：`:app:testStandardDebugUnitTest` 1705 条 0 失败 1 skipped；`:editor:test` 20 条 0 失败。
   未做：真机验收；代码语法高亮（603）。

③ **代码语法高亮**（2026-12-16，versionCode 603，用户裁决「(i) 只读代码态也换成 Sora 只读」「首批语言清单：Kotlin、Java、Rust、C、C++、Python、JavaScript / TypeScript、Go、Shell、JSON、YAML、TOML、HTML、CSS、XML、SQL、Dockerfile、Ruby、PHP、Swift、C#、Lua」「语法渲染加载做成可选预加载…不因为某个语法渲染崩溃而全面崩溃」「语种作为可勾选列表，落点在 Git 行为管理」「预缓存默认做成设置页开关，默认开；崩溃自动关闭做成开关，默认开；崩溃警告弹窗也加个开关，默认开」「弹窗种类分为应用闪退和后台静默崩溃，前者开屏提示，后者进入设置页的对应子页才提示」「语法高亮崩溃后自动关闭」）：
   `versionCode` 602 → 603。
   语种：23 个 TextMate 语法随 `:editor` 打包（原始 2.30 MB，打进 APK 后 350 KB）；按扩展名 / 文件名查表，认不出来就不高亮（仍是灰底等宽的代码视图）。
   只读代码视图也交给 Sora（决策 i）：查看与编辑同一套渲染，高亮只有一条路；带行锚点打开、或正文超过 40 万字符时仍走原来的行列表。
   颜色：不带主题文件 —— 运行时从 `CodeSyntax` 的五种令牌色（关键字 / 字符串 / 注释 / 函数 / 数字）拼出 TextMate 主题；编辑器其余颜色仍走 `EditorPalette`。
   加载：语法在后台线程加载，就绪前显示无高亮的文本，就绪后原地变色；每个语种一份注册表，缓存上限 6 个，淘汰最久没用且没人占着的。
   隔离：分词器包了 `catch (Throwable)`（Sora 自己的分析线程只兜 `Exception`，`Error` 会带走整个进程）；加载 / 主题 / 挂语言任何一步失败都退回无高亮；
   首批不挂语言配置，自动缩进 / 符号配对 / 补全这三条主线程路径不走 TextMate。
   设置：「Git 行为管理」页新增一组 —— 三枚开关（语法高亮预缓存 / 语法高亮崩溃后自动关闭 / 语法高亮崩溃警告弹窗，默认全开）+ 23 个语种的勾选列表（默认全勾）。
   预缓存：启动后首帧之后预热**最近打开过的**语种（最多 6 个），不是每次启动把 23 个全编译。
   崩溃：闪退靠面包屑归因（上一程是闪退 + 崩溃栈里有 Sora / tm4e 的帧 + 当时挂着该语种，三者齐了才归因），开屏提示；
   后台静默崩溃进入「Git 行为管理」页时提示；同一类崩溃（种类 + 语种 + 异常类型）只弹一次；自动关闭开着时只关出事的那一个（该语种或预缓存）。
   单个语种的语法文件加载失败只记它不可用，不算崩溃、不提示。
   钉子：`EditorLanguageTest` 5 例（语种表 / 扩展名 / 语法文件与 `scopeName` 一致 / 引用关系）、`EditorThemeTest` 3 例、`HighlightWiringTest` 11 例。
   验证：`:app:testStandardDebugUnitTest` 1716 条 0 失败 1 skipped；`:editor:test` 28 条 0 失败；`check-i18n.py --min-coverage 100` 通过；
   `assembleStandardDebug` 通过（APK 36.66 → 37.14 MB，约 +483 KB，其中 23 个语法 358 KB）。
   未做：真机验收（高亮实际着色的样子、Sora 的运行行为都还没有在设备上看过）；带行锚点打开的代码视图仍无高亮（Sora 没有画行背景的公开接口）；
   Android 10 及以下不做闪退归因（`ApplicationExitInfo` 要 API 30）。

④ **Markdown 预览改走仓库首页 README 的渲染器**（2026-12-16，versionCode 604，用户反馈「这不太对吧？」并附真机截图：README 的徽章行与表格原样漏出标记）：
   `versionCode` 603 → 604。
   为什么：601–603 的预览用的是 Issue 评论的块渲染（`MarkdownBody`），它只保留评论里用得到的块（段落 / 标题 / 列表 / 引用 / 代码块 / 分隔线），
   没有图片与表格，`[![徽章](图)](链接)`、`` [`文件`](路径) `` 这类行内写法也解析不出来 —— 拿它预览 README，徽章行与表格会原样漏出标记。
   改法：正文交给 GitHub 的 `POST /markdown`（GFM）渲染成 HTML，再由仓库首页 README 的 `ReadmeWebView` 画出来（`FileViewerMarkdownPreview`）——
   徽章、表格、`<details>` 与首页看到的一致。
   代价：预览要联网；渲染不出来时只给一行「预览渲染失败」，可以切到「代码」看原文。
   链接：查看态点仓库里的文件，就地换成本页的另一个文件（带行号锚点，宿主 `onOpenFile`）；编辑态有草稿、走了会丢，改开浏览器；
   其余（仓库 / 目录 / Issue / PR / 提交 / 用户 / 站外）开浏览器；页内锚点不做任何事。
   缓存：渲染结果按正文记一份，切到别的视图再切回来不必重新请求；编辑态预览的仍是当前草稿。
   撤回：`:feature-browse` 的 `MarkdownBody.kt` 与 `MarkdownBodyTest.kt` 回到 601 之前的样子。
   文案：`markdown_preview_failed`，10 份语言。
   钉子：`FileViewerViewModesTest` 改为钉 `FileViewerMarkdownPreview` + `markdownToHtml` / `ReadmeWebView`，并钉「文件页不再用评论渲染器」。
   验证：`:app:testStandardDebugUnitTest` 1717 条 0 失败 1 skipped；`:feature-browse:testDebugUnitTest` 175 条 0 失败；`check-i18n.py --min-coverage 100` 通过。
   未做：真机验收。

⑤ **文件页后退栈：预览里跳到另一个文件后，返回回到上一个文件**（2026-12-16，versionCode 605，用户裁决「1+2+4+5，各算一个提交」）：
   `versionCode` 604 → 605。
   为什么：604 的预览里点仓库内的文件是**就地换页**，返回却直接退出文件页 —— 跳一次就回不去（网页端是后退回到上一个文件）。
   改法：仓库页给文件页加一条后退栈（`fileBackStack`），跳转前把当前页压栈；系统返回键与顶栏返回都先弹栈回到上一个文件，栈空了才退出。
   从别处重新进入文件页时栈清空；回到的那一页若正是刚创建的新文件，按普通文件对待。
   钉子：`FileViewerViewModesTest` 补「预览里跳到另一个文件后返回先回到上一个文件」。
   验证：`:app:testStandardDebugUnitTest` 1718 条 0 失败 1 skipped。
   未做：真机验收；返回后落在上一个文件的默认视图与顶部（606 起连视图与位置一起恢复）。

⑥ **三段视图切换保持阅读位置**（2026-12-16，versionCode 606，用户裁决「1+2+4+5，各算一个提交」）：
   `versionCode` 605 → 606。
   为什么：查看态下三段各有各的滚动容器（预览是外层 Column、代码是 Sora 的 scroller、纯文本是 LazyColumn），
   切走再切回来都回到顶部 —— 预览读到一半切「代码」看原文，落在第 1 行。
   改法：三段的滚动状态都交给页面持有（切走不丢），切换时先读离开那一段「最上面是第几行」，再让进入的那一段把自己摆到那一行：
   代码 ↔ 纯文本按行号精确对齐；预览没有行坐标，按滚动比例经 `FileViewAnchor` 折算
   （每行估一个「渲染后大约占几行高」的权重：标题两行、空行三分之二、正文按 40 列折行、围栏里的代码按 50 列、表格行一行半）。
   预览的 WebView 也交给页面持有（`ReadmeViewHolder`）：切到别的视图时只摘下来不销毁，切回来不必重新加载。
   `:editor` 新增 `EditorScrollAnchor`（按行读 / 写 Sora 的滚动位置，页面不必拿到 `CodeEditor` 实例）。
   后退栈（605）每一项带上离开时的落点（看哪一段、第几行）：预览里跳到另一个文件再返回，回到原来那一段、原来那一行。
   钉子：`FileViewerViewModesTest` 补位置换算 4 例（首尾对齐且单调 / 标题与空行的权重 / 折行 / 越界）与接线 2 例。
   验证：`:app:testStandardDebugUnitTest` 1724 条 0 失败 1 skipped；`:editor:test` 28 条 0 失败。
   未做：真机验收；带行锚点打开或正文超过 40 万字符时走的行列表不参与对齐；编辑态的纯文本（编辑器内换行）「目标行在顶边」是近似的。

⑦ **纯文本的悬挂缩进：列表项与引用的续行缩进到标记之后**（2026-12-16，versionCode 607，用户裁决「1+2+4+5，各算一个提交」）：
   `versionCode` 606 → 607。
   为什么：纯文本视图里 `- 基线见 …` 折行后，续行与下一条列表项左边对齐，条目边界认不出来。
   改法：认出列表项 / 引用行首的标记（缩进 + `>` + 列表符号 + 任务勾选框），续行缩进到标记之后；
   缩进量按标记的实际宽度量（`TextMeasurer`，带主题字体与字号），文本内容一个字符都不改。
   认标记只看行首、不看上下文：围栏里的 `- foo` 也会被当成列表项 —— 纯文本视图里这样反而好读。
   只作用于查看态的纯文本正文；编辑态的纯文本（编辑器内）没有悬挂缩进。
   钉子：`FileViewerViewModesTest` 补标记识别 2 例与接线 1 例。
   验证：`:app:testStandardDebugUnitTest` 1727 条 0 失败 1 skipped。
   未做：真机验收。

⑧ **预览的目录：长 README 可以跳章节**（2026-12-16，versionCode 608，用户裁决「1+2+4+5，各算一个提交」）：
   `versionCode` 607 → 608。
   为什么：网页端在标签右侧有大纲入口，长 README 可以跳章节；应用里只能一直滚。
   改法：预览停在 Markdown 段、且正文至少有两个小标题时，顶栏（编辑 / 保存旁边）多一枚目录按钮；
   点开是底部面板，标题按层级缩进，点一条跳过去并收起。
   标题从渲染后的页面里读：文档就绪后经页面脚本读出 `h1`–`h4`（五、六级不收，最多 200 条）；
   跳转时**现量**目标的位置 —— 上面的图片加载完会把内容撑高。
   `:feature-browse` 的 `ReadmeViewHolder` 新增 `evaluateJavascript`、渲染器新增 `onDocumentReady`（都带默认值，5 处既有调用点一行未改）；
   读不出来就当作没有目录，不让页面出错。
   文案：`markdown_outline`，10 份语言。
   钉子：`FileViewerViewModesTest` 补目录解析 2 例与接线 1 例；`:feature-browse` 新增 `ReadmeOutlineBridgeTest` 1 例。
   验证：`:app:testStandardDebugUnitTest` 1730 条 0 失败 1 skipped；`:feature-browse:testDebugUnitTest` 176 条 0 失败；`check-i18n.py --min-coverage 100` 通过。
   未做：真机验收。

⑨ **Markdown 语法高亮**（2026-12-16，versionCode 609，用户补充「我忘记提了 Markdown 语法高亮了！」）：
   `versionCode` 608 → 609。
   为什么：首批 23 个语种里没有 Markdown，文件页「代码」段里的 `.md` 源码是纯黑字（真机截图）。
   语种：新增第 24 个语种 Markdown（`.md` / `.markdown`），语法取 VS Code 内置 `markdown-basics`（与既有 21 个同仓同版本，MIT），默认勾选。
   围栏代码块：Markdown 语法按语言标签引用了 21 个已打包的语法（Java / Rust / C / C++ / Python / JavaScript / TypeScript / Go / Shell / JSON / YAML / HTML / CSS / XML / SQL / Dockerfile / Ruby / PHP / Swift / C# / Lua），
   加载 Markdown 前先放进同一个注册表，带语言标签的围栏块因此有高亮；没标签的围栏块没有高亮（VS Code 那里靠 `text.html.derivative` 猜语言，这版没带）。
   颜色：标题蓝色加粗、列表符号关键字色、引用与分隔线注释色、行内代码与围栏块字符串色、链接蓝色；加粗 / 斜体只换字形不换颜色。
   钉子：`EditorLanguageTest` 改为 24 个语种，补 `.md` / `.markdown` 查表与「Markdown 引用到的语法一个不漏」；`EditorThemeTest` 补「Markdown 的标记各有颜色」。
   验证：`:app:testStandardDebugUnitTest` 1730 条 0 失败 1 skipped；`:editor:test` 29 条 0 失败。
   未做：真机验收；已经改过语种勾选的用户，新语种默认不在勾选里（存的是勾选名单，要自己补勾）。

⑩ **更新清单（feed）：清单仓库 + 发版流水线写清单**（2026-12-16，versionCode 610）：
   `versionCode` 609 → 610。
   为什么：更新弹窗 / 通道 / 维护公告 / 自动更新 / 重大事件推送是一套机制（一份远端清单 + 纯函数判定 + 五个渲染出口），
   需要一个放清单的地方，和一条不靠人手的写入链路。规格见 `docs/specs/update-feed-design.md`（批次 1/6，App 侧未落地）。
   清单仓库：独立公开仓库 `SunsetRNE/branchbase-feed`；`feed.json` 经 GitHub Pages 发布（带 ETag）；
   `builds` / `releases` 由发版流水线即时写入，`announcements` / `events` / `minSupported` 人写。
   改法：`variant-matrix.py` 加 `--format feed`；新增 `tools/build/feed-update.py`
   （`from-release` 发版时写本次轨道、`from-releases` 手动从 Releases 重建两条轨道；只动 `builds` / `releases` / `updatedAt`，
   同一条轨道只认更高的版本码，人写的 `minSupported` 原样保留，带 sha 提交、409 重试 3 次）；
   `build-beta.yml` / `build-release.yml` 的 `5 publish` 各加一步（失败只 warning，不阻断发版）；新增 `feed-sync.yml`（`workflow_dispatch`）。
   发布页正文按 `## English` / `## 中文（权威）` 切开，按 tag 只存一份、只留被引用到的
   （2026-12-16 实测：正式版 2.2.0 + Beta 2.2.7 的清单共 64 KB，按包复制约 250 KB）。
   钉子：`variants-test.sh` 补 `--format feed` 条目与附件清单一一对应；新增 `feed-update-test.sh`（进 `ci.yml`）。
   验证：`variants-test.sh` / `feed-update-test.sh` / `check-i18n.py --min-coverage 100` 通过；
   用 `gh` 登录的 token 对清单仓库实跑 `from-releases`，Pages 地址取到 5 个包名（9 条轨道）。
   未做：App 侧（批次 2 起）；`FEED_TOKEN`（只授清单仓库 Contents 写权限的细粒度 PAT）要等 `feed-sync.yml` 真跑一次才算验证。

⑪ **更新清单（feed）：App 侧 —— 设置页「更新」+ 手动检查 + 更新弹窗**（2026-12-16，versionCode 611）：
   `versionCode` 610 → 611。
   为什么：清单已经能取到（610），App 里却还没有任何出口；这一批把「拉取 → 判定 → 弹窗」接通。规格见 `docs/specs/update-feed-design.md`（批次 2/6）。
   新增 `core/update/`：`UpdateModels`（模型 / 9 档间隔 / 节奏枚举）、`UpdateFeed`（`org.json` 容错解析：坏 JSON、缺 `builds`、字段类型不对都只丢该项或整份，不抛异常）、
   `UpdateDecide`（纯函数 `decide(feed, local, now, manual)`，顺序即优先级：阻断公告 → 强制更新 → 普通更新 → 公告 → 事件）、
   `UpdateStore`（`HttpURLConnection` + ETag + 10s 超时，走 Git 代理；清单原文落 `filesDir/update_feed.json`，etag / 上次检查 / 「稍后」落 `LocalPrefs.STATE_FILE`）、
   `UpdateRuntime`（进程内单一真源，设置页与宿主共用）。
   新增 `ui/update/`：`UpdateHost`（挂在 `LoggedInGate` 的主界面格，不打断登录与引导；进主界面按间隔节流拉一次）、
   `UpdateSettingsScreen`（设置 → 关于与诊断 → 更新：追更开关 / 更新节奏（仅测试包）/ 定时检查 9 档（底部面板）/ 检查更新 / 当前版本；追更关掉时依赖它的行不出现）。
   行为：正式包有新版本弹对话框（标题 + 发布说明 Markdown；「稍后」记下版本码，同一版本不再弹；「立即更新」在批次 4 之前先打开发布页）；
   低于 `minSupported` 是强制更新，没有「稍后」，留「去下载页」；测试包平时只发通知不弹窗（通知在批次 5），手动检查才弹；
   后台拉取失败不打扰用户；手动检查失败不给旧结论。默认追更关（O1）；自动更新默认关（O2，本批未落地）。
   钉子：`UpdateFeedParseTest`、`UpdateDecideTest`、`UpdateWiringTest`（宿主位置 / 设置入口与二级页 / 键集中声明）；`SettingsSpecTest` 把更新页并入设置树。
   文案：27 个新键，10 种语言同批补齐（`check-i18n.py --min-coverage 100` 通过；其余 8 种是机器草稿，待人工校对）。
   验证：`:app:testStandardDebugUnitTest` 1757 条 0 失败 1 skipped；`:app:assembleStandardDebug` 通过。
   未做：真机验收（要装 CI 的 Beta 包）；维护公告 / 引导页（批次 3）、应用内下载与安装 / 通道（批次 4）、周期拉取与通知（批次 5）、静默安装（批次 6）。

⑫ **实验性测试更新（无实际用途）**（2026-12-16，versionCode 612）：
   `versionCode` 611 → 612。
   为什么：批次 2 的更新弹窗要在真机上看一眼（用户裁决「抬版本号，声明为实验性测试更新，无实际用途」）。
   内容：无代码改动，只抬版本码；Beta 发版后清单里 `com.branchbase.beta` 的 prerelease 变成 612，
   装着 611 的手机在「设置 → 更新 → 检查更新」里应看到 612 的更新弹窗。
   验证：见批次 2 的真机验收。

⑬ **更新弹窗：补工程码与发布时间，正文只留提交列表**（2026-12-16，versionCode 613）：
   `versionCode` 612 → 613。
   为什么：612 的真机验收里弹窗出来了，但标题只写「发现新版本 2.2.7」—— Beta 包每次提交都叫 2.2.7，和已装版本同名，分不清新旧
   （用户裁决「标题只写了 2.2.7，却没有提示工程码，同一个 2.2.7 下可能有不同工程码、不同时间版版本，没有提示很难区分」）。
   改法：标题下面加两行小字 —— 工程码「当前 → 新」与新版本的发布时间（设备时区，取清单里的 `publishedAt`）；
   正文只留发布说明里的「提交列表」一节，不再带开头的说明、渠道表（渲染器不认表格）与贡献者。
   新增 `core/update/UpdateNotes.kt`：`changelogSection`（按发布页小标题认节，找不到就整段原样返回）、`formatPublishedAt`（解析不了返回 null）。
   钉子：`UpdateNotesTest`。
   文案：新增 `label_update_version_code` / `label_update_published_at`，10 种语言同批补齐（`check-i18n.py --min-coverage 100` 通过）。
   验证：`:app:testStandardDebugUnitTest` 1764 条 0 失败 1 skipped。

⑭ **更新弹窗：提交链接不再漏出原文**（2026-12-16，versionCode 614）：
   `versionCode` 613 → 614。
   为什么：真机验收里提交列表每一条都显示成「[bda1dca](https://…)」这样的原文（用户指出「似乎是弹窗本身的渲染缺陷」）。
   原因：发布页生成器给提交哈希加了反引号（`` [`哈希`](提交页) ``），而 `MarkdownBody` 把反引号之间的内容一律当代码、整段不再解析，链接因此漏成原文。
   改法：`UpdateNotes.plainLinkLabels` 在渲染前把链接文字里的反引号去掉；`changelogSection` 的三条返回路径都过这一道。
   钉子：`UpdateNotesTest` 补「链接文字里的反引号去掉」「普通链接与代码段不动」。
   验证：`:app:testStandardDebugUnitTest` 更新相关用例通过。
   未做：`MarkdownBody` 本身仍不认表格、`<details>` 与链接文字里的行内代码（Issue 评论等处共用，改动面大，另行处理）。

⑮ **维护公告与追更引导页**（2026-12-16，versionCode 615）：
   `versionCode` 614 → 615。
   为什么：批次 2 只接了更新弹窗；维护公告（细条 / 阻断）与登录后的「要不要追更」引导还没落地（规格 `docs/specs/update-feed-design.md` 批次 3/6）。
   公告：`UpdateRuntime` 改成持有整份判定结果，`visibleSurfaces(surfaces, mainActive)` 决定当前该画什么 ——
   阻断公告与强制更新在登录后的引导期间也出，普通更新弹窗与公告条等进了主界面；同屏只出一个对话框。
   非阻断公告是主界面顶部的一条细条（`LoggedInGate` 里切换器之上占一格，把主界面顶下去，不盖页面顶栏），点开看全文，可「不再显示」（id 记进 `LocalPrefs.STATE_FILE`）；
   阻断公告是对话框，只有「知道了」（和可选的「了解更多」），点外面不关闭。
   引导页：`LoggedInGate` 两格变三格（提交模式 → 追更引导 → 主界面）；两张入口卡「追更」/「以后再说」，点哪张就是哪张，都写 `update_follow_asked`。
   老用户不补问（O1）：判据是「这个包装得比追更引导上线早」，不是规格里原本写的 `brand_moment_played` —— 品牌时刻在首次安装的第一次启动就播完了，新用户登录时它已经是真。
   钉子：`UpdateDecideTest` 补三条「当前该画什么」；`UpdateWiringTest` 补宿主位置、引导页顺序与落盘、老用户判据、公告条位置。
   文案：新增 8 个键，10 种语言同批补齐（`check-i18n.py --min-coverage 100` 通过；其余 8 种是机器草稿）。
   验证：`:app:testStandardDebugUnitTest` 1773 条 0 失败 1 skipped。
   未做：真机验收（清单里还没有公告，要验得先往清单加一条测试公告）；通知权限申请随批次 5。

⑯ **应用内下载、系统安装器与通道面板**（2026-12-16，versionCode 616）：
   `versionCode` 615 → 616。
   为什么：批次 2 起「立即更新」只是打开发布页；这一批把下载、校验、安装收进应用内，并补上通道（规格 `docs/specs/update-feed-design.md` 批次 4/6）。
   下载：新增 `core/update/UpdateInstall.kt` —— 交给 `:downloader`（进度、通知、断点续传、按 sha256 校验），任务 id `update:<包名>:<版本码>`；
   只在「下载完成」那一刻校验并拉起安装器。
   校验：安装前用 `getPackageArchiveInfo` 再查一遍**包名与签名** —— 同包更新必须等于本机指纹，跨通道并排安装必须等于目标通道那把钥匙（正式 → release，其余 → beta）；
   不符就删包、记日志、提示「安装包校验失败」。安装走 App 现有的 `installDownloadedApk`（「安装未知应用」的授权引导全 App 只有一份）。
   弹窗：「立即更新」改为应用内下载；正文末尾加「查看完整说明」；强制更新仍是「立即更新」+「去下载页」。
   自动更新：设置里加一行三档（关 / 仅 Wi-Fi / 始终，默认关）；开着且网络满足时判定出本包更新就直接下载、不弹窗，同一个构建只自动发起一次；强制更新与手动检查不自动下载。
   通道：设置里加一行「通道」（小锁 + 通道名，不落盘），底部面板固定两行（正式 + Beta）：本包那行选中带锁，另一行点下去并排安装；
   dev / test / perf 包两行都可点；另一个通道已装的版本不比清单里的旧时不下载。
   钉子：`UpdateChannelTest`、`UpdateInstallTest`；`UpdateDecideTest` 补自动更新四条；`UpdateWiringTest` 补下载、校验、设置两行。
   文案：新增 18 个键，10 种语言同批补齐（`check-i18n.py --min-coverage 100` 通过；其余 8 种是机器草稿）。
   验证：`:app:testStandardDebugUnitTest` 1790 条 0 失败 1 skipped。
   未做：真机验收（要等 616 发版后，手机上的 615 点「立即更新」）；静默安装随批次 6。

⑰ **更新页不画行间分隔线**（2026-12-16，versionCode 617）：
   `versionCode` 616 → 617。
   为什么：616 真机验收时，点完「检查更新」整页的行间分隔线会消失（用户裁决「有些奇怪，要不干脆保持第二张图」）。
   原因：分隔线按「最后一行不画」计数，而计数变量只在整页重组时归零；「检查更新」的结果只在这一组里读，状态一变只有这一组重组，计数接着往上加，线就全没了。
   改法：这一页的行一律 `divider = false`，整页是一张不带线的卡；计数变量一并删掉。
   验证：`:app:testStandardDebugUnitTest` 更新相关用例通过。

⑱ **周期拉取与系统通知**（2026-12-16，versionCode 618）：
   `versionCode` 617 → 618。
   为什么：批次 1–4 的检查都发生在前台（进主界面时按间隔拉一次）；这一批把它搬到后台 —— 追更开着的包按「定时检查」的间隔周期拉清单，
   测试版更新与重大事件用系统通知提醒（规格 `docs/specs/update-feed-design.md` §5.3 / §7，批次 5）。
   周期任务：新增 `core/update/UpdateWorker.kt`（`androidx.work:work-runtime-ktx` 2.12.0，新依赖）。`UpdateWorker.schedule` 是唯一入口，
   启动时、追更开关变化时、改间隔时都调它：追更关就撤掉；间隔没变用 `KEEP`（不顶掉冷启动时正在跑的那一轮），变了才 `UPDATE`（保留原入队时间）。
   通知：新增 `ui/update/UpdateNotifications.kt` —— 两条渠道（`branchbase_updates` / `branchbase_events`），测试版更新一条整条替换、事件一条一条；
   去重是纯函数 `pendingPushes`（事件没推过、版本码高于已通知过的）；没授权、渠道被关、发送失败都**不记「已推过」**，授权后下一次拉取还会再出。
   权限：只在用户主动表态的两处申请一次 —— 引导页选「追更」、设置里打开「重大事件推送」；通知层自己从不申请。
   事件详情：通知带事件 id 拉起 App，`MainActivity`（`onCreate` / `onNewIntent`）交给 `UpdateRuntime.openEvent`，宿主画详情对话框，有 `url` 再给「了解更多」（只认 `https://`，交给系统浏览器）。
   前台与后台的衔接：后台拉到的东西汇进同一份真源（`UpdateRuntime.background`，后台不自动下载）；进程刚起、还没判定过时，进主界面先按缓存算一遍，
   强制更新 / 公告 / 事件不会因为「间隔内不重复拉」而丢掉；已经判定过的不按缓存重算（否则刚关掉的阻断公告会被缓存复活）。
   钉子：`UpdateDecideTest` 补 `pendingPushes` 两条；`UpdateWiringTest` 补周期任务、权限申请、事件详情三条；`SettingsSpecTest` 随键。
   文案：新增 8 个键，10 种语言同批补齐（`check-i18n.py --min-coverage 100` 通过；其余 8 种是机器草稿）。
   验证：`:app:testStandardDebugUnitTest` 全量 1795 条 0 失败 1 跳过。
   未做：真机验收（要等 618 发版后）；静默安装随批次 6。

⑲ **Shizuku / Stellar 静默安装**（2026-12-16，versionCode 619）：
   `versionCode` 618 → 619。
   为什么：批次 4 的安装一律拉起系统安装器，要用户再点一次「安装」；这一批让开着「静默安装」的包经 Shizuku / Stellar 直接装（规格 `docs/specs/update-feed-design.md` §6.1，批次 6）。
   用户服务：`core/update/ShizukuUserService.kt` + 手写的 Binder 接口 `UpdateInstallerBinder.kt` —— 由 Shizuku / Stellar 按类名从 APK 加载，在独立进程里以 shell / root 身份调 `pm install -r`（与 `adb install` 同一条路）。
   为什么不用 AIDL：SDK 里的 `aidl` 是 x86-64 的 Linux 二进制，本机（arm64）跑不了（aapt2 有原生 arm64 的覆盖，aidl 没有），一开 `buildFeatures.aidl` 本机就编不过；只有两个方法，手写与 AIDL 生成的 Stub / Proxy 同一套协议。
   为什么不用 `PackageInstaller` 会话：会话提交后的结果要靠 `IntentSender` 送回，而用户服务进程不是正常的 App 进程、收不到广播；`pm install` 是同步的，原话直接是返回值。
   壳侧：`ShizukuInstaller` 绑定（主线程，30 秒超时）→ 在 IO 线程上做一次阻塞调用 → 解绑并销毁（非守护模式，协程被取消也解绑）；
   状态（没运行 / 没授权 / 可用）跟着 Binder 生死与授权结果自己刷新。
   安装链路：包名与签名校验通过后，开着静默安装就先去；装成功结束，不成（不可用、调用失败、`pm` 报失败）退回系统安装器。
   设置页：自动更新不是「关」时多一行「静默安装」—— 可用是开关；没运行给「打开管理器」（Stellar 与 Shizuku 都装了就把选择交给系统），没授权给「授权」。
   R8：用户服务按类名被加载，加 keep 规则。
   依赖：`dev.rikka.shizuku:api` + `provider` 13.1.5（Apache-2.0；Maven Central 上的坐标是 `dev.rikka.shizuku`，旧写法 `moe.shizuku` 已不在中央仓）。
   钉子：`ShizukuInstallerTest`（`pm` 输出判定）；`UpdateWiringTest` 补静默安装三态、校验在前、退回系统安装器、keep 规则。
   文案：新增 9 个键，10 种语言同批补齐（其余 8 种是机器草稿）。
   验证：`:app:testStandardDebugUnitTest` 全量 1800 条 0 失败 1 跳过。
   未做：真机验收（Shizuku 与 Stellar 各一次；本机构建会停掉 Stellar，验收前要重新拉起）。

⑳ **重大事件前台直接弹详情**（2026-12-16，versionCode 620，用户裁决「前台检查更新时应该是直接弹出相应的弹窗；后台检测到重大事件请开启推送消息通知」）：
   `versionCode` 619 → 620。
   为什么：618 起事件一律走系统通知 —— 用户正看着界面点「检查更新」，事件也只是一条通知，要拉开通知栏再点一次才看到详情（真机验过通知栏链路有效，前台这一段是多余的）。
   分流：按「界面是否可见」—— 进程里有已经 `onStart` 的 Activity 算前台（`BranchbaseApp` 登记生命周期回调；周期任务单独把进程拉起来时没有 Activity，自然算后台）。
   前台：事件不发通知，直接排进 `UpdateRuntime.openedEvents` 详情队列，宿主一次弹队头一条；**真的画出来那一刻才记「已推过」**，排了队没画出来（进程被杀）的事件下次拉取还会再出。测试版更新的通知不受影响，照发。
   后台：发通知、记「已推过」，与原来一致。点通知进来走同一个队列，同一条事件只排一次（纯函数 `withQueuedEvent`）。
   顺带修：判定只看事件推送开关，「追更」关掉后那个看不见的开关仍会让事件照推，与那一行写的「关闭后不弹更新、不推事件」不符；现在追更与事件推送都开着才推。
   钉子：`UpdateDecideTest` 补「追更关掉后事件也不推」「同一条事件只排一次队列」；`UpdateWiringTest` 补「事件前台直接弹详情_后台才发通知」。
   验证：`:app:testStandardDebugUnitTest` 全量 1803 条 0 失败 1 跳过。
   未做：真机验收（现有的测试事件已被推过，要一条新的测试事件或清掉 App 数据）。

㉑ **事件 level 决定通知重要度 + 独立的「检查重大事件」**（2026-12-16，versionCode 621，用户裁决「重大事件抬到 HIGH，清单里给事件加 level，重大事件加独立检查更新按钮」）：
   `versionCode` 620 → 621。
   为什么：620 之后事件在前台直弹、后台发通知，但两条渠道都是 DEFAULT ——「重大」只体现在渠道名字上，紧急事件和「测试版有新版本」一样响、一样不横幅；而且没有单独查事件的入口，查更新时事件跟着一起弹。
   level：清单 `events[].level` 加字段（缺省 `info`）；`critical` 走新渠道 `branchbase_events_urgent`（HIGH，横幅弹出），其余仍走 `branchbase_events`（DEFAULT）。
   为什么另起渠道：渠道的重要度只在首次创建时定下，之后重建同名渠道改不了（系统只接受用户自己改），把老渠道抬到 HIGH 只对新装的用户生效。
   API 26 以下没有渠道，紧急事件用单条通知的 `PRIORITY_HIGH` 兜底。
   独立按钮：设置页在追更开着时多一行「检查重大事件」—— 只查事件（纯函数 `activeEvents`：到点、没过期、命中包名），忽略间隔、追更与事件推送开关、「已推过」登记；有事件直接弹详情，没有提示「暂无重大事件」，拉不到提示「获取失败」。「检查更新」不再弹事件；进主界面时的自动检查与后台周期任务照旧。
   文案：新增 4 个键（紧急渠道名 / 描述 / 按钮名 / 「暂无重大事件」），10 种语言同批补齐（其余 8 种是机器草稿）。
   钉子：`UpdateFeedParseTest` 补 `level` 解析；`UpdateDecideTest` 补 `activeEvents` 与 `level` 只认 `critical`；`UpdateWiringTest` 补「检查更新不推事件」「紧急事件走 HIGH 渠道」。
   验证：`:app:testStandardDebugUnitTest` 全量 1808 条 0 失败 1 跳过；`check-i18n.py --min-coverage 100` 通过。
   未做：真机验收（验 HIGH 横幅要一条没推过的事件或清掉 App 数据）；清单仓库的 README 与测试事件 `level` 另行提交。

㉒ **语法高亮真着色 —— 主题交给语法注册表**（2026-12-16，versionCode 622，用户裁决「一个修复算一个提交，批准修复并推送」）：
   `versionCode` 621 → 622。
   为什么：603 起 24 个语种一个颜色都不出。接线（语种 → 文件页 → 编辑器 → 设置页 → 预热 → 崩溃提示）全在，但 tm4e 是在**分词时**按语法注册表里的主题算 token 前景色的（`Grammar.themeProvider.themeMatch`），而每个语种那份 `GrammarRegistry` 从没被 `setTheme` —— Sora 的 `GrammarRegistry(parent)` 构造器不挂主题监听（只有单例挂全局的），自持的 `ThemeRegistry` 也只通知分析器与配色方案。注册表里于是只有 tm4e 的空默认主题，所有 token 的前景色 id 都是 0，`TextMateColorScheme.getColor` 拿到 `@DEFAULT` 后退回正文色：不报错、不崩，只是字全是黑的、注释也不斜体。
   改法：`EditorHighlighting.attach` 改经 `prepare(grammar, colors, dark)` —— 先 `EditorThemeRegistry.apply`，再 `grammar.registry.setTheme(model)`；失败照旧降级为无高亮。文件头与 `EditorThemeRegistry` 的注释一并改正（原先写「注册表在构造时往全局单例上挂了一个监听器」，与 Sora 0.23.6 不符）。
   实测（`fun main() { val x = 42 // comment`）：`fun` #CF222E、`main` #8250DF、`42` #0550AE、`// comment` #6E7781 斜体；24 个语种里 19 个有颜色。
   钉子：`EditorHighlightPipelineTest` 3 例 —— 真把仓库里的语法文件与运行时拼出的主题交给 Sora / tm4e 分词，断言 token 颜色；去掉 `setTheme` 那一行即红。`:editor` 的 `testOptions` 打开 `returnDefaultValues`（Sora 的 Logger 会调 `android.util.Log`）。
   验证：`:editor:testDebugUnitTest` 32 条 0 失败。
   未做：真机验收；XML / Ruby / PHP / Markdown 与 YAML 另有独立故障（XML 那一条见 ㉓）；挂上高亮后调用方传的底色被 `TextMateColorScheme` 的 `colors.clear()` 冲掉；`TextMateLanguage` 自建的分析器泄漏；取消时语法句柄不还。

㉓ **XML 语法 `captures` 里的 `end` / `name` 挪回规则层**（2026-12-16，versionCode 623，用户裁决「一个修复算一个提交，批准修复并推送」）：
   `versionCode` 622 → 623。
   为什么：XML、Ruby、PHP、Markdown 四个语种一打开就降级成无高亮。`xml.tmLanguage.json` 的 `comments` 规则把 `end` / `name` 误放进了 `captures`（上游 atom/language-xml 的笔误），tm4e 的 `RawCaptures.getCapture` 把字符串强转成规则，第一次分词就抛 `ClassCastException`；后三个是 `includes` 里带了 XML 被连坐。兜底接住了不崩，但渲染期出错按 `HighlightCrashWatch` 算崩溃 —— 默认会自动关掉该语种并排队一条提示。
   改法：把 `end` / `name` 挪回规则层（4 行改动），语义就是原本的意图：`<%--` 到 `--%>` 整段是 `comment.block.xml`。
   钉子：`EditorHighlightPipelineTest` 补 2 例（XML 的两种注释整行拿到注释色；Ruby / PHP / Markdown 各有带颜色的 token），改前即红。四个语种在实测里都有颜色。
   验证：`:editor:testDebugUnitTest` 34 条 0 失败。
   未做：真机验收；YAML（打包的语法只是分发器，include 的 `source.yaml.1.2` / `source.yaml.embedded` 没随包）；HTML 内嵌 CSS 与 Swift `await` 的变长 look-behind（joni 不支持，规则被跳过）。

㉔ **YAML 语法换成 Red Hat 的自包含语法**（2026-12-16，versionCode 624，用户裁决「批准引入第三方内容修复第一条（提交+1）」）：
   `versionCode` 623 → 624。
   为什么：603 打包的 `yaml.tmLanguage.json`（VS Code 内置 YAML 扩展那份）只是个分发器 —— 顶层规则 include 的 `source.yaml.1.2` / `source.yaml.embedded` 没随包，`EditorLanguage.YAML.includes` 也没列，于是每个 token 只有 `source.yaml` 一个 scope，YAML 永不高亮。
   为什么不用上游那两个文件：`RedCMD/YAML-Syntax-Highlighter` 在语法里钉的提交（`c42cf869`）上的 `yaml-1.2` / `yaml-embedded` 依赖 oniguruma 的变长 look-behind 与 `while` 里的反向引用，Sora 的 tm4e 走的是 joni，逐条编译 15 条正则都不过。
   改法：换成 `redhat-developer/vscode-yaml` 的自包含语法（MIT，提交 `55ca5c6a1e76`，17 KB，零 look-behind、零外部引用），`scopeName` 仍是 `source.yaml`，Markdown 前置元数据与 Ruby 引用它的地方不受影响；许可证原文随附为 `LICENSE-redhat-yaml.txt`，`THIRD-PARTY-NOTICES.md` 的语法表同步。
   实测（`key: value # c` / `num: 42` / `flag: true` / `block: |` 加两行内容 / `next: 1`）：键 #0550AE、值 #0A3069、注释 #6E7781、数字与布尔 #0550AE、`|` #CF222E、块标量内容 #0A3069，块标量之后的 `next` 仍是键色；分词零异常。
   钉子：`EditorHighlightPipelineTest` 补 1 例（YAML 的键、值、数字、注释与块标量各有各的颜色），换语法前即红。
   验证：`:editor:testDebugUnitTest` 35 条 0 失败。
   未做：真机验收。顺带更正 ㉓ 的一处笔误：变长 look-behind 的 `await` 规则在 **C#** 语法里，不在 Swift（见 ㉕）。

㉕ **joni 不接受的 look-behind 改写成定长**（2026-12-16，versionCode 625，用户裁决「允许修改相应的语法正则（提交+1）」）：
   `versionCode` 624 → 625。
   为什么：Sora 的 tm4e 走 joni，look-behind 只接受定长（各分支等长、不带变长量词、不带反向引用）。不满足的规则整条编译失败、被跳过，每次分词还往 logcat 打一条堆栈。把 24 个语法文件里的 `match` / `begin` / `end` / `while` 逐条交给 joni 编一遍，8 条属于这一类；其余报错都出在带反向引用的 `end` / `while` 上 —— tm4e 运行时会把 begin 捕获到的文本代进去再编译，实测（Python docstring、Shell 引号命令名）不失败。
   改法（8 条）：C# `await` 的 `(?<!\.\s*)` → `(?<!\.)`（2 条；「点后面跟空白」这种写法本来就不该当关键字）；CSS 选择器与两组 `shared-names` 的前置上下文（行首 / 空白 / `;` / `{}` / 注释结束）拆成三条定长 look-behind（3 条）；JS / TS `var-expr` 的 `end` 里「前面不是 `using` / `await using`」拆成六条（2 条）；Markdown 删除线收尾的 `(?<=_\1)` 按 `~~` 写死（1 条）。
   实测：C# `await` 拿到关键字色、`t.await` 不算关键字；CSS 选择器有了 `meta.selector.css`（类 / 伪类 #8250DF、组合符 #CF222E），属性名与值、以及 `  color: blue;` 这种没有选择器的行都不受影响；JS 的 `using` 声明在分号处结束（改前 `end` 退化成 `^$`，规则一路吃到空行）；Markdown `~~gone~~` 拿到 #6E7781；HTML `<style>` 里的 CSS 同样不再报堆栈。
   钉子：`EditorHighlightPipelineTest` 补 4 例（C# `await`、CSS 选择器、JS / TS `using`、Markdown 删除线），改前即红；`:editor` 的测试任务把语法目录登记成输入（单测按文件读语法，不登记的话只改语法文件时任务会被判成「无变化」而跳过）。
   验证：`:editor:testDebugUnitTest` 39 条 0 失败。
   未做：真机验收；Ruby 的 `do |x|` 块参数（`patterns[106]` 的 `begin` 也是变长 look-behind，要修得把 `do` / `{` 吃进规则里，动的是规则结构而不是正则；它的 scope 本来也不在主题的着色范围内）。

㉖ **挂上高亮后调用方传的底色不再被冲掉**（2026-12-16，versionCode 626，用户裁决「3-5 批准修复（提交+3）」）：
   `versionCode` 625 → 626。
   为什么：`attach` 里先 `applySurface` 再 `setColorScheme`，而 Sora 的 `setColorScheme → attachEditor → setTheme` 会 `colors.clear()` 后重铺一遍 —— 调用方给的表面色（`CodeSyntax.CodeBg`，浅色 #F6F8FA / 深色 #161B22）当场被冲掉，画布退回 `EditorPalette` 的底色（浅色纯白 / 深色 #0D1117），代码区在页面里成了一块颜色不同的砖。
   改法：表面色改在 `setColorScheme` 之后给；`BranchbaseTextMateColorScheme` 自己记着它，每次 `applyDefault()`（Sora 换主题时也会走）重刷一遍。
   实测（JVM 上带 `SparseIntArray` / `Color` 桩跑 Sora 的配色方案）：改前 `setTheme` 之后画布与行号栏是 #FFFFFFFF，改后是 #FFF6F8FA。
   钉子：`EditorHighlightPipelineTest` 补 1 例源码钉子（配色方案要用 `android.util.SparseIntArray`，单测里造不出来，只能按源码钉住这两处）。
   验证：`:editor:testDebugUnitTest` 40 条 0 失败。
   未做：真机验收。

㉗ **自建分析器不再挂在主题注册表上**（2026-12-16，versionCode 627，用户裁决「3-5 批准修复（提交+3）」）：
   `versionCode` 626 → 627。
   为什么：`TextMateLanguage` 的构造器会自建一个 `TextMateAnalyzer` 并把它登记成主题注册表的监听者；`SafeTextMateLanguage` 实际用的是自己的 `SafeTextMateAnalyzer`，父类那个没人用，而 `TextMateLanguage.destroy()` 也不销毁它 —— 监听永远留在注册表上（连着它引用的语言对象、语法与主题），每挂一次高亮漏一个。
   改法：父类构造器拿到的换成 `UnregisteredThemeRegistry`：当前主题照给（它构造时要读），`hasListener` 一律答「已挂上」，`addListener` 不做事。
   实测（单测里带计数的主题注册表）：改前挂一次高亮登记 2 个监听者、销毁时只摘 1 个；改后登记 1 个、摘 1 个。
   钉子：`EditorHighlightPipelineTest` 补 1 例，改前即红。
   验证：`:editor:testDebugUnitTest` 41 条 0 失败。
   未做：真机验收。

㉘ **取消加载时归还已经拿到手的语法句柄**（2026-12-16，versionCode 628，用户裁决「3-5 批准修复（提交+3）」）：
   `versionCode` 627 → 628。
   为什么：换语种或离开页面会取消那个 `LaunchedEffect`，而取消可能发生在 `EditorGrammarCache.acquire` 已经返回**之后**（`withContext` 到返回前才检查取消）—— 句柄已经占了缓存的占用数，却没人接、没人还；`inUse` 减不回去，那份语法再也淘汰不掉，「最近 6 个」的上限慢慢被占满。
   改法：`acquire` 的结果先 `.also { acquired = it }` 记在变量里，`CancellationException` 分支先 `EditorGrammarCache.release(it)` 再抛。
   钉子：`EditorLifecycleTest` 补 1 例源码钉子（`BranchbaseCodeEditor` 是 Composable，JVM 单测里跑不起来），改前即红。
   验证：`:editor:testDebugUnitTest` 42 条 0 失败。
   未做：真机验收。

㉙ **语法高亮冲突校验：`.h` 取第一个勾着的候选**（2026-12-16，versionCode 629，用户裁决「引入语法高亮冲突校验（比如 C++和 C语言）……（提交+2）」）：
   `versionCode` 628 → 629。
   为什么：`.h` 既是 C 也是 C++ 的头文件，603 起的语种表只让 C 认它，`forPath` 取表里第一个匹配的 —— 勾了 C++、没勾 C 的用户打开 `.h` 什么高亮都没有；「两个都勾时取谁」也没有明说。
   改法：`candidatesFor(path)` 按表里的顺序返回**全部**认它的语种（C++ 的扩展名补上 `h`），`forPath` 仍是「第一个候选」（两个都勾时还是 C，与 629 之前一致）；`resolve(path, enabled)` 取第一个勾着的候选；文件页改经 `HighlightPrefs.languageFor` 走这条。
   钉子：`EditorLanguageTest` 补 3 例（候选顺序、勾选消解、表里只允许这一处冲突 —— 再出现第二处冲突先红）；`HighlightWiringTest` 的文件页钉子改成 `highlightLanguage != null` + `languageFor`。
   验证：`:editor:testDebugUnitTest` 45 条 0 失败；`:app:testStandardDebugUnitTest` 1808 条 0 失败 0 错误 1 跳过。
   未做：真机验收；设置页没有标出「哪两个语种抢同一个扩展名」。

㉚ **必然校验：前置语种 —— 勾一个连带勾上，取消一个连带取消**（2026-12-16，versionCode 630，用户裁决「必然校验（例如HTML与CSS、JS、Swift语言）；需要启用相应的前置语言才可以使用对应的语言高亮，开启相应的语言等于开启相应的语言前置高亮（提交+2）」）：
   `versionCode` 629 → 630。
   为什么：被 `include` 的语法（HTML 的 `<style>` / `<script>`、Markdown 的围栏代码块、PHP / Ruby 里嵌的片段）以前由加载器无条件装进注册表，勾选状态管不着它 —— 勾了 HTML、没勾 CSS 时 `<style>` 里照样有颜色，开关与实际行为对不上；缺了前置的段落没有高亮时，界面上也看不出这层依赖。用户裁决把依赖摆到明面：前置没启用，对应语言就不能高亮；启用一个语言等于启用它的前置。
   改法（`EditorLanguage` 里的纯函数）：`prerequisitesOf`（`includes` 递归到底）/ `dependentsOf`（反向）/ `isUsable`（自己勾着且前置全勾着）；`withPrerequisites`（勾一个 = 连前置一起勾）/ `withoutDependents`（取消一个 = 连靠它的一起取消）；`HighlightPrefs` 的勾选、能不能高亮、崩溃后的自动关闭都走这套，`resolve` 的「勾着」也改成 `isUsable`。
   旧数据：启动时 `HighlightPrefs.settleEnabled` 把「自己勾着、但前置没勾」的语种关掉（不替用户把前置勾回去 —— 用户明确关掉的东西不替他打开）；幂等，自洽的集合不写盘。
   数据里的前置关系：HTML → CSS、JavaScript；XML → Java；Lua → C；PHP → CSS、JavaScript、JSON、SQL、HTML、XML；Ruby → C、C++、CSS、JavaScript、Lua、Shell、SQL、YAML、HTML、XML；Markdown → 其余 21 个（Kotlin 与 TOML 不在它的引用里）。**Swift 自己没有前置**（它的语法不引用清单里的其它语种），它是 Markdown 的前置 —— 用户举例里的「Swift」在这版数据里是这个位置。
   连带影响：取消 CSS 或 JavaScript 会连带取消 HTML / PHP / Ruby / Markdown；取消 C 连带 Lua / Ruby / Markdown；某个语种崩溃被自动关闭时，靠它的语种跟着关。
   钉子：`EditorLanguageTest` 补 7 例（前置、反向、能不能高亮、勾选联动、取消联动、收拾旧数据、任意乱勾乱取消后都自洽）；`HighlightWiringTest` 补 1 例源码钉子（改前即红），「自动关闭只关出事的那一个」改名「自动关闭走级联取消」。
   验证：`:editor:testDebugUnitTest` 52 条 0 失败；`:app:testStandardDebugUnitTest` 1809 条 0 失败 0 错误 1 跳过。
   未做：真机验收；设置页没有提示「取消这个会连带取消哪些」（静默联动）；语法加载器照旧把被 `include` 的语法装进注册表 —— 这里约束的是「用不用」，不是「装不装」。

㉛ **高亮会话不再被旧 effect 当场销毁**（2026-12-16，versionCode 631，用户报「语法高亮一直没生效」并附真机截图）：
   `versionCode` 630 → 631。
   为什么：`BranchbaseCodeEditor` 里 `DisposableEffect(highlighting) { onDispose { highlighting?.destroy() } }` 的 `onDispose` 读的是**此刻**的 `highlighting`。挂上高亮那一刻（null → H）旧 effect 先被换下，那时状态里已经是 H —— 刚挂上的会话当场被 `destroy()`。Sora 的 `setEditorLanguage` 会 `reset` 分析器并起分析线程，而 `AsyncIncrementalAnalyzeManager.destroy()` 打断这个线程、置 `abort`、把接收者置空；只读视图没有后续的文本变更来触发重新分析，之后再分析也会因为接收者是空的而送不出样式。603 起就是这个写法。
   改法：`onDispose` 用 effect 创建时取出的那一份（`val current = highlighting`）。
   怎么查到的：`priv` 读装好的包（versionCode 630）与它的 prefs / 日志，`am dumpheap` 抓堆看 `EditorGrammarCache` / `EditorThemeRegistry` 的状态，再对着 Sora 0.23.6 的字节码看 `setEditorLanguage` → `reset` → `rerun` 与 `destroy()` 各做了什么。
   钉子：`EditorLifecycleTest` 补 1 例源码钉子，改前即红。
   验证：`:editor:testDebugUnitTest` 53 条 0 失败；`assembleStandardDebug` 通过。**真机未验**。
   补记（632）：这一条当时被当成了「一直没颜色」的根因，其实不是 —— 样式出不来的真正原因是 632 那条 NPE（分析线程第一次进 `tokenizeLine` 就抛了）。631 仍然要修：NPE 修好之后，这个销毁会立刻把刚起的分析打断。

㉜ **分析器首行的空状态不再被非空检查拦下 —— 真机「一直没颜色」的根因**（2026-12-16，versionCode 632，用户报「无论是编辑模式还是预览模式，都没有高亮」）：
   `versionCode` 631 → 632。
   为什么：`SafeTextMateAnalyzer.tokenizeLine` 覆写时把 `state` 声明成非空，而 Sora 的 `getInitialState()` 返回的就是 `null` —— 第一行是带着空状态进来的。Kotlin 把非空检查插在方法**最前面**，抛在 `try` 之外，这个安全层兜不住；Sora 的分析线程自己兜住，只打一条 `W AsyncAnalysis` 警告就结束，样式一个都出不来。真机 logcat 里每次挂高亮都是这一条：`java.lang.NullPointerException: Parameter specified as non-null is null: method com.branchbase.editor.SafeTextMateAnalyzer.tokenizeLine, parameter state`。603 起就是这个写法，所以之前每一版都一样；631 之前分析线程还没跑到这一行就被销毁了，631 之后它第一次进了 `tokenizeLine` 才露出来。
   改法：`state` 声明成 `MyState?`；降级返回的结果里状态要非空（Sora 的 `LineTokenizeResult` 构造器标了 `@NonNull`），空的给一个不带标识符的占位状态。
   钉子：`EditorHighlightPipelineTest` 补 1 例**真跑分析器**的（经基类把 `null` 状态传进去、喂 Sora 自己的 `ContentLine`、逐行分词，断言 span 带着主题色号）—— 改前即红，报的正是真机那条 NPE。之前的单测只跑到 `grammar.tokenizeLine2`，没经过 `SafeTextMateAnalyzer`，所以一直没抓到。
   验证：`:editor:testDebugUnitTest` 54 条 0 失败；`assembleStandardDebug` 通过。**真机未验**。
   未做：高亮挂上 / 失败没有写进 logcat，失败路径在真机上仍然静默（这次是靠后台录 logcat 才看到那条警告）。

㉝ **纯文本视图也带语法高亮**（2026-12-16，versionCode 633，用户裁决「纯文本模式要不要也带语法高亮？…」「要，只读和编辑都带」）：
   `versionCode` 632 → 633。
   为什么：632 之后代码视图有颜色了，纯文本视图没有 —— 它走的是另一个纯阅读组件（`FileViewerPlainBody`，按行懒加载的 `Text`），从来不接高亮；`highlightOn` 此前写死「只有代码视图」。
   改法：`highlightOn` 改成「不是 Markdown 预览」；编辑态纯文本本来就在编辑器里，直接放行。只读纯文本在「有语种可高亮、无行锚点、正文放得进编辑器」时改走编辑器（`EditorAppearance.PLAIN`：比例字体、自动换行、无行号），左右 16dp 与底部留白沿用原来那份正文的；没有语种可高亮的文件仍是原来的纯阅读列表。Markdown 预览是渲染后的网页，不高亮。
   代价：只读纯文本换成编辑器后，607 的**悬挂缩进**（列表项 / 引用的续行缩进到标记之后）没有了 —— Sora 没有这个能力；滚动与选字行为也跟着换成编辑器的。
   钉子：`HighlightWiringTest` 的两条源码钉子跟着改（「只有代码视图高亮」→「代码与纯文本高亮，Markdown 预览不高亮」；只读编辑器那条的判据带上纯文本）。
   验证：`:app:testStandardDebugUnitTest` 1809 条 0 失败 0 错误 1 跳过；`assembleStandardDebug` 通过。**真机已验**（用户 2026-12-16 确认纯文本视图的高亮正常）。
   补记（634）：这里写的「底部留白」已经去掉 —— 它就是真机上那块白块，见 ㉞。

㉞ **纯文本预览底部的白块**（2026-12-16，versionCode 634，用户反馈「相应的高亮是可以的；但是！纯文本预览下有一块很大的白块遮挡」）：
   `versionCode` 633 → 634。
   为什么：633 给只读纯文本的编辑器加了底部留白（`barAwareBottomPadding` = 悬浮栏预留高 + 16dp）。留白把编辑器压短，露出来的那一截是页面底色 —— 真机上就是一块白块，压在最后一行上把字切掉半截（截图里 `## 改模块 / 加功能之前` 正好被切在白块上沿）。代码视图一直没有这份留白，是铺到底的。
   改法：只读编辑器去掉底部留白，纯文本只留左右 16dp，与代码视图一致。
   钉子：`HighlightWiringTest` 补 1 例源码钉子（只读编辑器不带 `padding(bottom = …)`）。
   验证：`:app:testStandardDebugUnitTest` 1810 条 0 失败 0 错误 1 跳过；`:editor:testDebugUnitTest` 54 条 0 失败；`assembleStandardDebug` 通过。**真机已验**（用户 2026-12-16 装 634 后确认白块消失）。
   未做：633 的截图里空行上有个很小的红色空心方框（约 35dp × 5dp），当时没认出是什么；634 的截图里它已经不在了，原因没有查明。

### 2.2.5

测试版：搜索页空态改为「热门仓库」—— 解析 `github.com/trending` 网页（versionCode 600 起）。

① **「热门仓库」接进搜索页空态**（2026-12-15，versionCode 600，用户裁决「位置预设的话，那就搜索页吧……短期来看，搜索页最合适」「批准动手」「按测试版2.2.5提交推送」）：
   `versionName` 2.2.4 → **2.2.5**、`versionCode` 599 → 600。
   为什么解析网页：GitHub 没有 Trending 接口 —— 官方 REST 的 OpenAPI 描述与 GraphQL schema 里都没有 `trending`，`/trending`、`/explore` 实测 404；
   `GET /search/repositories?sort=stars` 排的是**累计**星标，`GET /repos/{owner}/{repo}/stargazers/history`（按周的新增星标）得先知道仓库名。
   页面每行末尾那句 `N stars today / this week / this month` 是唯一现成的增量口径，所以直接取页面、按行解析（`core/src/api/trending.rs`）。
   引擎侧：匿名 GET（不带 token —— 页面公开，网页端也不认 OAuth token），按 `<article class="Box-row">` 切行；
   仓库名走 `<h2>` 里的 `href="/owner/repo"`、星标 / 复刻走结尾的 `/stargazers` / `/forks`、语言走 `itemprop="programmingLanguage"`、
   增量走那句英文 —— 尽量不靠 class 名（页面正在改样式，出现过 `tmp-mr-3` 这类临时类名）。
   **解析不出任何行 = 报错**，不返回空数组：空数组会被界面读成「今天没有热门仓库」，把结构变化伪装成正常状态。
   桥接：`RustBridge.trending(host, since)`，入参走 JSON 字段（以后加语言等条件不改签名）；旧 `.so` 没有这个符号时返回 null，界面显示「加载失败」。
   界面：搜索页没搜过时那屏从居中一行「输入关键词搜索」换成「今日 / 本周 / 本月」轨道（595 的 `TrackSwitchCard`）+ 列表；
   行卡与搜索结果卡同一套容器与字阶，标题右侧是周期增量（`+1,689`），第三行是语言 · 累计星标 · 复刻；点行卡走搜索结果同一条路进仓库。
   状态放 Activity 作用域的 `TrendingViewModel`（点进仓库再返回不用重新拉），每档各存一份快照、15 分钟内不重复请求（一次请求约 550 KB HTML）。
   钉子：`trending.rs` 11 例单测；`TrendingRowsTest`（解析）；`TrendingPanelTest`（首帧加载态 / 快照保鲜期 / 换周期让在途响应作废）；
   `SearchRowsShellWiringTest` 补热门列表的模块边界（行卡与解析在 `:feature-browse`，取数与三态在壳）。
   验证：`cargo test` 全绿（库 189 条 + 集成）；`:app:testStandardDebugUnitTest` 1694 条 0 失败 1 skipped；`:feature-browse:testDebugUnitTest` 通过；
   `check-i18n.py --min-coverage 100` 通过；用日 / 周 / 月三份真实页面各解析一遍（11/11、17/17、17/17 行，临时测试已删）。
   未做：真机验收（要装 CI 重建 `.so` 的 beta 包）；「精选话题 / 别人的 Lists」；行卡数字的读屏标签。

### 2.2.4

测试版：「侧边工作栏」设置页删除，停靠边并入「Git 行为管理」页，页面正式更名（versionCode 597 起）。

① **「侧边工作栏」设置页删除**（2026-12-15，versionCode 597，用户裁决「移除侧边工作栏与相应的页面」「仅设置页和相应的子页，这一点理解正确」「批准提交推送，测试版本 2.2.4」）：
   `versionName` 2.2.3 → **2.2.4**、`versionCode` 596 → 597。
   设置主页的「侧边工作栏」入口行、`SubPage.SideRail` 路由与层级登记、`SideRailScreen.kt`（整页只有「停靠边」一项）
   和 10 份语言里的 `rail_settings_title` 一并删除。
   侧栏本体不动：`:ui-kit` 的 `rail` 包、根层 `SideRailHost`、翻译 / Git 两个宿主、握柄拖动换边与落盘键 `side_rail_dock` 全部照旧。
   597 与 598 之间「停靠边」在界面上没有入口（握柄拖动不受影响）；598 把它并入「提交模式」页。
   钉子：`SettingsSpecTest` 的设置树清单去掉 `SideRailScreen.kt`；`docs/specs/side-rail-design.md` §4.4 / §4.11 的换边出口改写。
   验证：`:app:testStandardDebugUnitTest` 1682 条 0 失败 1 skipped。

② **停靠边并入提交模式页**（2026-12-15，versionCode 598，用户裁决「相应的开关只有『停靠边』，合并后改名为『侧边轨道默认停靠位置』一行和单独分类，
   对应的开关改为白色卡片，灰色轨道」）：
   `versionName` 不动（2.2.4）、`versionCode` 597 → 598。
   提交模式页三张模式卡下面多一张单独的浮层卡，卡里一行：行名「侧边轨道默认停靠位置」（`rail_dock_side`，10 份语言同步改名），
   右侧是 595 的 `TrackSwitchCard` —— 整块 `Gray150` 轨道 + 滑动的 `BackgroundPrimary` 白卡，两段各带一枚贴左 / 贴右图标。
   读写与握柄换边同一份：读进程级 `SideRailDockRuntime.side`，写走 `setSideRailDockSide`（落盘 `side_rail_dock` + 同步 state），改完立即生效；
   TalkBack 下握柄拖不动，这一行仍是换边唯一的非手势出口。
   两枚图标是自绘的（`ui/rail/RailDockIcons.kt`，不进生成文件 `BranchbaseIcons.kt`）：上游 Material 图标里没有「轨道贴左 / 贴右」这一对，
   `BorderLeft` / `BorderRight` 在 11dp 下只剩虚线噪点，`ArrowBack` / `ArrowForward` 是 RTL 自动镜像的箭头（阿拉伯语下「左侧」会画成朝右）。
   形状是「圆角矩形屏幕 + 贴住一侧的实心竖条」，右停靠那枚由左停靠那枚严格镜像（x 取 `24 - x`、弧的扫描方向取反）。
   钉子：新增 `RailDockRowWiringTest`（位置 / 轨道卡与图标 / 同一份读写 / 旧入口不许长回来 / 两枚图标逐节点镜像）。
   验证：`:app:testStandardDebugUnitTest` 1687 条 0 失败 1 skipped（新增 `RailDockRowWiringTest` 5 例）；`check-i18n.py --min-coverage 100` 通过。

③ **「提交模式」正式更名「Git 行为管理」**（2026-12-15，versionCode 599，用户裁决「『正式更名』是入口行、页面标题和 10 份语言都改成『Git 行为管理』」）：
   `versionName` 不动（2.2.4）、`versionCode` 598 → 599。
   `nav_commit_mode` 在 10 份语言里改成「Git 行为管理」（简中 / 繁中「Git 行為管理」/ en `Git behavior management` / ja `Git 動作管理` / ko `Git 동작 관리` /
   fr `Gestion du comportement Git` / es `Gestión del comportamiento de Git` / ru `Управление поведением Git` / ar `إدارة سلوك Git` / id `Kelola perilaku Git`）。
   这一份文案同时是设置主页的入口行、页面标题，以及分支对比页「0 文件」空态里那枚去提交模式页的入口 —— 三处一起改名。
   页内把「提交模式」当**概念**用的文案不动（说明抽屉标题「提交模式说明」、徽标读屏名「当前提交模式：X」、状态牌「切换提交模式」、
   引导页「选择提交模式」、提示「提交模式已改为…」）—— 用户口径是「入口行、页面标题、10 份语言」，这一板块后续整体重绘。
   日志：`SubPage.CommitMode` 的 label 与进页日志改成「Git 行为管理」。
   文档：`settings-design.md` §3.2 / §3.3 的页面名、`side-rail-design.md` §4.4 / §4.11 的换边出口路径同步。
   验证：`:app:testStandardDebugUnitTest` 1687 条 0 失败 1 skipped；`check-i18n.py --min-coverage 100` 通过。

### 2.2.3

测试版：消息列表「平铺」改为完全平铺 —— 每条通知独立成卡，不再折叠 CI 通知（versionCode 596 起）。

① **平铺模式不再折叠 CI 通知**（2026-12-15，versionCode 596，用户裁决「将类似收起折叠行为改为平铺模式展示下的完全平铺」）：
   `versionName` 2.2.2 → **2.2.3**、`versionCode` 595 → 596。
   原先四种显示模式共用同一份折叠（`collapseCiRuns`：同仓库 + 同工作流 + 同分支 + 同一天的**相邻** CI 通知折成一行），
   于是「平铺」里仍会出现「×2」「ci 连续失败 · main」和「收起 / 展开其余 N 次」—— 与设置里「平铺：每条通知独立展示」自相矛盾，
   用户看到的是「选了平铺，列表里还有一张折起来的卡」。
   抽出纯函数 `rowsForLayout`：平铺时原样返回排序后的列表（不复制、不改一个字段），其余三种模式
   （按仓库分组 / 按主题合并 / 两级折叠）才折。平铺下每条通知独立成卡、标题是原始标题，行内没有折叠计数与展开控件。
   `layout` 因此进 `rowsState` 的 `remember` key —— 它是普通参数、`derivedStateOf` 不跟踪，漏了会在抽屉里切到「平铺」后列表不变。
   钉子：`NotificationCiFoldTest` 新增 3 例（平铺不折且一个字段都不动 / 其余三种模式照旧折叠）；
   `NotificationVirtualizedListTest` 的 `rowsState` 钉子随之改为 `remember(dimensionedState, layout)`。
   验证：`:messages:testDebugUnitTest` 286 条 0 失败；`:app:testStandardDebugUnitTest` 1682 条 0 失败 1 skipped；
   `check-i18n.py --min-coverage 100` 通过（未加新文案）；`assembleStandardDebug` 通过。
   未动：未读徽标（`unreadRowCount`）仍按折叠后的行数报，平铺下会少于屏幕上的未读卡数；筛选角标按屏幕行数报，平铺下随之为条数。

### 2.2.2

测试版：日志页「时间流 / 原始日志」双档切换从正文挪到顶栏右上角的轨道卡（versionCode 595 起）。

① **双档切换从正文挪到顶栏右上角轨道卡**（2026-12-15，versionCode 595，用户裁决「将相应的分段控件砍掉，挪到右上角作为分段切换轨道卡片……轨道样式为『整块灰底轨道 + 滑动白胶囊』，带图标样式设计」）：
   `versionName` 2.2.1 → **2.2.2**、`versionCode` 594 → 595。
   正文里那块通栏 `CardSegments`（48dp 命中区 + 上下各 3dp 内衬 = 54dp 高）删除，双档改住顶栏右上角：
   新增 `:ui-kit` 的 `TrackSwitchCard` —— 整块 `Gray150` 轨道 + 弹簧滑动的 `BackgroundPrimary` 白胶囊
   （与发布编辑页的轨道式三段同源，胶囊用 `CardSegments` 那一组弹簧参数），每段是「图标牌 + 文案」
   （时间流 = `Timeline`、原始日志 = `Article`；选中段的图标牌走 `TintRole.ACCENT`、未选中走 `NEUTRAL`）。
   轨道 32dp 高（28dp 段 + 上下各 2dp 内衬），与返回卡 / 标题卡同一行高；宽度跟内容走，
   接在 `PageHeaderCards` 的 `center` 槽并钉右缘 —— 槽位把标题卡右侧的空位给它，放不下时文案自己省略，
   不会去挤标题卡（`actions` 槽是先量动作、标题只拿剩下的：长译文会把标题挤没，所以不走 `actions`）。
   卡面 32dp 低于 Material 的最小触控目标，所以每段的命中盒是 48dp 高（上下各外扩 8dp），水波纹仍裁在胶囊形状里。
   段内容 `heightIn(min = 28.dp)`、胶囊拿实测高度：系统字体放大时长高的是整张卡，不切字。
   钉子：新增 `LogModeSwitchWiringTest`（轨道卡在顶栏中间槽且钉右缘 / 正文不再有 `CardSegments`、只剩抽屉那一处 /
   灰底轨道 + 滑动白胶囊 + 图标牌 / 段高度只定下限且命中区 48dp）。
   验证：`:app:testStandardDebugUnitTest` 1682 条 0 失败 1 skipped；`check-i18n.py --min-coverage 100` 通过（未加新文案）。

### 2.2.1

测试版：个人页「更多」面板拆解 —— 项目、任务挪到顶栏右上角图标卡，设置转成底栏 Tab（versionCode 592 起）。

① **「项目」从 More 面板挪到顶栏右上角图标卡**（2026-12-15，versionCode 592，用户裁决「批准动手修改并编译一版，测试发版 2.2.1」）：
   `versionName` 2.2.0 → **2.2.1**、`versionCode` 591 → 592。
   项目页原先要先点开 ⋮ 才看得见入口；现在它是顶栏右侧的一枚浮层图标卡 —— 与登出卡同一套卡面
   （[FloatCardRowHeight] 32dp 正方形 / [FloatCardShape] 9dp / `CardShadowLevel.Subtle`），排在登出卡左边，
   图标沿用面板里的紫色 `Dashboard`（`TintRole.DONE`）：换了位置不该换脸，用户在面板里认的就是这枚紫色图标。
   长按出提示气泡「项目」，按住只出提示、不触发动作（`FloatingCardButton` 的 `hint` 语义）。
   More 面板里这一项删除 —— 同一个去处不许有两个入口（面板 + 顶栏）。
   两枚卡的卡面参数收进一份 `ProfileTopIconCard`，项目 / 任务不会各抄一遍。
   钉子：新增 `ProfileTopCardsWiringTest`（卡在顶栏 actions 槽且排在登出左边 / 带 hint / 不在面板里）；
   `ProfileLogoutWiringTest` 的位置钉子改成按花括号配平取 actions 整段 —— 顶栏右侧不止一枚卡之后，
   写死 `actions = { ProfileLogoutButton(` 这个前缀会假红。

② **「任务」从 More 面板挪到顶栏右上角图标卡**（2026-12-15，versionCode 593，用户裁决「提交各自加一」）：
   与 592 同一套做法：任务页入口从 More 面板删除，改成顶栏右侧的浮层图标卡，排在项目卡与登出卡之间，
   图标沿用面板里的蓝色 `Timeline`（`TintRole.ACCENT`），长按出提示「任务」。
   面板里只剩「设置」一项 —— 一个去处独占一个需要点开的面板，592 的理由到这里已经走到头（593 之后由 594 收掉）。

③ **「设置」从 More 面板变成底栏 Tab，⋮ 手柄删除**（2026-12-15，versionCode 594，用户裁决「设置页面替代原有的弹窗按钮，其设置自身转换为个人主页 Tap 页之一；设置页面底部原有的登出删掉」）：
   设置页不再是子页，是个人主页底栏的第四格（概览 / 仓库 / 动态 / 设置；列表搬去主 Tab 时是三格）——
   面板里最后一个去处也搬走了，一个要先把 ⋮ 点开的面板里已经没有任何东西可放，所以个人页的手柄与面板一并删除
   （`MoreBubbleHandle` 本身留着，仓库页还在用同一份）。设置页自己的返回头删掉（顶栏标题就是「设置」）；
   设置页底部原有的登出行删除 —— 登出只在顶栏右上角的图标卡里，二次确认走个人主页的 `ProfileLogoutDialog`。
   顶栏标题说的是「这一格是什么」：设置 Tab 上是「设置」，其余 Tab 由用户名改为「个人」（新增 `profile_title`，10 个语言目录）。
   返回规则随之简化：「设置」不再往返回栈里占一层，所有子页的返回都由栈回答（弹一层；栈空 = 回到个人主页），
   `SubPage.Settings` 与 `profileBackTarget` 删除；层级（`subPageDepth`）只剩一个用途 —— 深链接直接落进设置开的页时
   （设置 → 账号管理）底层 Tab 落在「设置」而不是概览（新增纯函数 `profileTabForSubPage`）。
   `tab` 改成 `rememberSaveable`：进程被回收后栈恢复成账号页、Tab 也得跟着回到设置，否则返回键弹栈后落在概览。
   钉子：`ProfileBackTargetTest` 换成 `ProfileSubPageStackTest`（初始栈只有自己 / 设置的下级页都登记为 2 / 深链接落点）；
   `SettingsSpecTest` 的「危险行」一条改为钉「设置页不再有登出行」，路由反推那条改为从 Tab 那一行反推；
   `ProfileTopCardsWiringTest` 增加「个人页不再有 More 面板」。
   顺带修一条假红钉子：`I18nUiTextTest` 的 CommitMode 一条拿**去注释后**的行号去比对**原文**的行
   （`stripComments` 不保留块注释里的换行），上方多一段 KDoc 就错位 —— 设置页加一段文档注释，logLabel 那一行
   就被算到 `SINGLE_FILE` 头上。改为整条判据都在去注释后的源码上取，并加严：每档恰好一行中文（logLabel）、
   四个界面字段全是 `R.string`。

### 2.2.0

`v2.2.0` 正式版：把上一个正式版 `v2.1.5` 之后的提交（versionCode 523 起）收成正式版 ——
侧边工作栏这一轮（弹窗贴轨不再盖住侧轨、组件页可滚动内容对齐设置页、逐条修复审查出的问题）、
2.1.6 的两条登录链路修复、轨道新增的 PR / Issue 列表等（`build-release.yml` 按 `versionName` 生成 tag `v2.2.0`）。

① **发版准备**（2026-12-15，versionCode 588，用户裁决「批准提交推送，正式版 2.2.0 发布」）：
   `versionName` 2.1.6 → **2.2.0**、`versionCode` 587 → 588。587（展开态握柄贴侧轨本体内侧）已由用户实机走查确认。
   正式版 APK 由 release 流水线在 CI 上用 release 签名构建；发布页为完整双语 + 8 附件
   （release / debug / dev / test / perfBeta APK、release / beta 两个签名指纹、源码包），锚定上一个正式版标签 `v2.1.5`。

② **正式版流水线首跑两处失败的修复**（2026-12-15，versionCode 589）：v2.2.0 首次触发 `build-release.yml`
   （run 49332454559）在 `1 lint`（三个变体的 `:app` 编译在同一个 2 GB Kotlin daemon 里并发 → OOM）与 `4 verify`
   （`upload-artifact@v7` 的 `archive: false` 不收两个签名指纹文件）两处红，`5 publish` 未执行、tag 未创建。
   改为 lint 门禁三个变体各占一个 job、两个签名指纹各传一步；详见 BUILD-NOTES §九。

③ **代码页路径条「文件即路径」：输入即检索与创建**（2026-12-15，versionCode 590，用户裁决「批准补一版，提交加一」）：
   路径条里的输入是一条仓库内相对路径，先按提交模式取树检索 —— 单次 / 缓存提交读远端 contents API，本地管理读**本地工作树**
   （未提交、未跟踪的文件同样检索得到）；命中就下钻 / 过滤，**整条零命中**时它就是一条全新路径，输入框最右边出「创建」
   （末段以 `/` 结尾的不出：远端建不出空文件夹；跑出仓库根或盖住 `.git` 的路径也不出）。
   点「创建」只是决定「要它」：新文件直接进编辑态，此刻它在远端、草稿区、工作树里都不存在；保存 / 存草稿之后才按模式落点 ——
   单次立刻 `PUT /repos/{owner}/{repo}/contents/{path}`（不带 sha 即新建），缓存写 `files/edit/single/{owner}/{repo}/{路径}`（之后进提交页合成一个 commit），
   本地写工作树并补建缺的目录段（之后走既有的综合提交）；不留则连草稿区里空掉的目录一起清掉。缓存模式下该路径已有草稿时，「创建」直接打开草稿。
   本地管理下被 git 忽略的路径既不列出、也不给创建入口 —— libgit2 暂存时照样跳过它们，建了也提交不上去。三处规则
   （各级 `.gitignore`、`.git/info/exclude`、`core.excludesFile`）按 git 的优先级读。本地管理但盘上没有克隆时回落远端，且不给「创建」。
   文件页在本地管理下也改读工作树（列表已经是工作树了，文件页不跟着改的话本地独有的文件点开会 404）。
   钉子：`PathMatchTest` 新增 `newPathOf` 6 例、`LocalIgnoreTest` 14 例、`LocalTreeTest` 12 例、`PathFilterWiringSourceTest` 新增 3 条、`FileEditorDraftTest` 新增 4 例；
   `RegexHoistTest` 给 `LocalIgnore.kt` 开一处豁免（模式来自磁盘，提不到顶层；规则按「文件 + 修改时间 + 长度」缓存，每个文件每个版本只编译一次）。
   验证：`:app:testStandardDebugUnitTest` 1675 条 0 失败 1 skipped、`:feature-browse:testDebugUnitTest` 171 条 0 失败；check-i18n.py --min-coverage 100 通过。
   真机：缓存提交新建嵌套路径（`a/b/c.txt`，`a/` 不存在）已实测 —— GitHub 建树时自动补出中间目录；其余交互待验。

④ **「星标」并进主界面「仓库」Tab：顶栏「一明一阴影」翻转互换**（2026-12-15，versionCode 591，用户裁决「这版可以，批准推送」）：
   星标原先是个人页 More 气泡里的独立整页（`StarsScreen`），现在入口与整页一并删除，并进主界面「仓库」Tab ——
   它是同一套列表的**另一份数据来源**（`GET /user/starred`，与 `GET /user/repos` 并列），点顶栏的阴影卡切换，列表主体整体换来源。
   顶栏是两枚卡：当前来源是大标题（白面浮层卡 32dp / 16sp），另一份是阴影卡（`Primer.Gray150` 灰底贴平 26dp / 12sp，只有它是按钮）；
   点阴影卡，两枚卡绕竖轴翻半圈并互换位置与大小 —— 被点的翻成大标题、画在上面盖住原来那枚，原来的大标题翻着缩成阴影卡，
   换脸（明 ↔ 阴影）发生在侧立那一帧。`ElementMotion.SOURCE_SWAP_MS` 460ms tween、不回弹，动效关闭档当帧到位。
   阴影卡跟着搜索行的折叠进度一起缩到消失（上滑时搜索行收进顶栏的落点正是它的位置）。
   取数：星标懒加载（进 Tab 只取当前来源，第一次切过去才发请求），走 `PageCache` 键 `profile:<login>:starred`、先直出再回源
   （原先的内存缓存 + 15 分钟 TTL 随整页一起删）；失败与「真的没有」分开 —— 失败给「加载失败 + 重试」，空态给「暂无星标」；
   换来源时关键词与语言筛选清零。
   钉子：`PageHeaderUnificationTest` 改成钉「仓库」Tab 走 `RepoSourceHeader` 且不退回 `PageHeaderCards`
   （两枚卡要跨槽互换位置与大小，统一顶栏的标题槽 / 中间槽各量各的，跨不过去 —— 这是全 App 唯一一处不走统一顶栏的页面，已登记进
   `ui-design.md` §2「已知取舍」）；`ProfileBackTargetTest` 去掉 `SubPage.Stars`。`profile_bubble_stars` 在 10 个语言目录一并删除。
   验证：`:app:testStandardDebugUnitTest` / `:app:testOnnxDebugUnitTest` 各 1675 条 0 失败 1 skipped；check-i18n.py --min-coverage 100 通过；
   assembleDebug 出包（standard / onnx）。

### 2.1.6

`v2.1.6` 测试版：修「两套登录链路都要重试一次才能登录成功」—— 授权登录（Device Flow）与密钥登录（PAT）
两条都改，另把 OAuth 的 HTTP 客户端改成进程级共享。

① **授权登录：换令牌成功后拉 `/user` 失败，不再把令牌丢掉**（2026-12-14，versionCode 552）：
   `poll_device_token` 原来拿到 token 之后还要 `fetch_user(...).await?`，这一步失败（网络 / 超时 / 403 / 5xx）
   就整个返回 `Err` —— 而设备码此刻已被 GitHub 消费，用户只能重走一整轮（重新申请设备码、重新打开浏览器），
   尽管浏览器里那次授权他已经做完了。改为 `user: None` 把令牌照常交回（`Session.user` 改 `Option<User>`，
   序列化出来是 `"user": null`），由 Kotlin 侧补全：`persistAccount` 本来就在补「老会话 / OAuth 直登时缺失」的 user。
   成功路径先停在「换取令牌」屏补全（`enrichSessionUser`，瞬时失败重试）再进主界面，
   免得先拿一份没有 user 的会话画一遍占位。

② **密钥登录：不再把「这次没连上」说成「密钥无效」**（同一次提交）：
   `GET /user` 的任何失败（网络 / 超时 / 限流 / 5xx / 引擎不可用）原来都落到 `error_key_invalid`，
   日志也只写「无效或权限不足」、不带原始错误 —— 一次网络抖动和一枚真的失效的密钥在日志里长得一模一样。
   现在按 `classifyKeyVerifyFailure` 分三类：GitHub 形状的 401 / 403 仍是「密钥无效或权限不足」；
   网络 / 429 / 5xx 自动重试（共 3 次，退避 1s / 2s），仍失败则把引擎文案原样给用户；其余不重试。
   原始错误进 `Logger.net`。

③ **申请设备码与轮询：429 / 5xx 归到可重试**（同一次提交）：
   `device_error_code` 原来把认不出的错误一律归 `AUTH_GITHUB_ERROR`（终态），GitHub 或中间网关回一次
   502 / 429 就会把一轮还没过期的设备流判死。现在 429 / 5xx 走 `CoreError::http`（`HTTP_<status>`），
   Kotlin 侧 `isRetryableEngineError` 把网络 / 429 / 5xx 一起当可重试，留在 10 分钟窗口里；
   申请设备码（什么都没消耗）同样自动重试。

④ **OAuth 客户端改进程级共享**（同一次提交）：原来每个请求都 `Client::builder().build()`，
   轮询每 5 秒一轮、每轮都是全新的 DNS + TCP + TLS 冷连接（`shared_http` 的注释实测冷连接比复用多约 390ms）。
   现在与 `shared_http` 同一套槽位（独立超时口径 10s 连接 / 20s 整体），`reset_http_client()` 在网络跃迁时一起丢掉。

⑤ 钉子：Rust `oauth.rs` 3 条（429 / 5xx 走 `HTTP_<status>`、设备流码优先于状态码、缺 user 的会话序列化 / 反序列化）、
   `client.rs` 1 条（OAuth 客户端复用同一个实例、重置后才重建）；Kotlin `KeyLoginTest` 3 条
   （密钥校验失败分类、可重试的引擎失败只有网络 / 限流 / 5xx、重试次数与退避表对得上）。
   版本号：`versionName` 2.1.5 → **2.1.6**、`versionCode` 551 → 552（用户裁决「按 2.1.6 测试版推」）。
   另：按用户裁决，`AGENTS.md` 与本文 §一.5 加一条提交契约 —— 提交信息不带 `Co-Authored-By: Claude Code`。

⑥ **沉浸式翻译页对齐设置主页**（2026-12-14，versionCode 553，用户裁决「风格对齐设置页面」）：
   翻译页原先是「7 枚组名小标签 + 8 张卡 + 页面上摊开的单选行（圆点 + 绿底选中）」，与设置主页的
   「图标牌行 + 值列 + `›`、不画组名」不是同一套视觉语言。这一轮把翻译页收成主页那一套：
   组名全部下线；五组单选（翻译服务 / 目标语言 / 中英混排 / 显示方式 / 译文样式）各占一行导航行
   （图标牌 + 名称 + 当前值 + `›`），档位收进单选弹窗 `TranslateOptionPickerDialog`（复用 `ModeOptionRow`，
   点一项即生效并关窗，不引入「保存」）；开关行与动作行补上 `TintChip` 图标牌（一屏三个彩色：
   ACCENT / DONE / DANGER，其余 NEUTRAL）；八张卡并成四张（总开关 / 翻译服务含凭据块 / 阅读体验 / 质量与缓存）。
   目标语言马上要从两档变十档 —— 摊开的话这一页会比设置主页长一倍，所以单选收进弹窗是这一步的前提。
   页头右侧「!」徽标不动（顶栏约定「右侧动作不进卡」）；凭据块、模型探测与各弹窗原样留在「翻译服务」卡里。
   规范：`settings-design.md` §二十六；钉子：`SettingsSpecTest` 新增
   `翻译页对齐设置主页_导航行加图标牌_不画分组标题`。**只 +1**：不动 `versionName`。

⑦ **目标语言加入已有的 8 种语言**（2026-12-14，versionCode 554，用户裁决）：清单与界面语料一致 ——
   中文（简体）/ English 之外加繁体中文、日语、韩语、法语、西班牙语、印尼语、俄语、阿拉伯语
   （`zh-TW` / `ja` / `ko` / `fr` / `es` / `id` / `ru` / `ar`），设置页与侧栏的目标语言都从两档变十档。
   - 源语言：中英两向仍取反（已有用户的判定与缓存键逐字不变）；其余八档按**段落文字构成**现判
     （汉字 / 拉丁 / 假名 / 谚文 / 西里尔 / 阿拉伯），中英正文翻成任何一档都对，夹着日 / 韩 / 俄 / 阿文的
     段落也能认出源语言；缓存键本来就带源语言，不会撞键。
   - 判定引擎：`zh-CN` / `en` 走 2026-11 起的原逻辑（逐字保留）；其余八档按目标语言的文字类别分
     「目标文字 / 外语」—— 繁中同汉字（英文段落整段翻、中文段落跳过）；日 / 韩 / 俄 / 阿各自文字是目标文字，
     本来就是该语言的段落整段跳过；法 / 西 / 印尼与英语同为拉丁字母、字形分不开，一律整段送翻，
     译后与原文一致由 `isIdentical` 兜住。页面脚本 `01-core.js` 有同规则镜像（`scriptAt` /
     `TARGET_SCRIPT` / `detectSource`），单测跨语言钉住那张表。
   - 页面与样式：`setTarget` 不再把语言码折成两档；译文卡片的边框与圆角改逻辑属性，阿拉伯语译文
     （`lang="ar"`）从右往左。侧栏「目标语言」从两枚分段改成「当前值 + 单选弹窗」（244dp 的组件页放不下十档）。
   - 大模型后端：Rust `prompt.rs` 的目标 / 源语言名补齐十档（原来未知码原样带过去，提示词里会写
     「翻译成 ja」）；`cargo test translate::prompt` 3 条通过，`.so` 仍由 CI 重建。端侧 ONNX 只有中英两向，
     其余八档归 `UNSUPPORTED`（不熔断）。
   - 文案：8 组名称 + 8 组说明 × 10 个 locale 共 160 条（名称按当前界面语言给，与既有的「中文（简体）」
     同一口径）；`values-en` 不许出现中文是硬钉子）。侧栏不再用的 `label_chinese` 随唯一调用点删除。
     门禁 `check-i18n.py --min-coverage 100` 通过。
   - 钉子：`TranslateLanguagesTest` 5 条（清单 / 源语言 / 文字构成）、`TranslateCoreScriptTest` 2 条
     （页面脚本那张表）、`TranslateDecisionTest` +6、`TranslatorTest` +2、`TranslateBootScriptTest` +1；
     `:translate:testDebugUnitTest` 210 条 0 失败。**只 +1**：不动 `versionName`。

⑧ **「自动翻译正文」改名「沉浸式翻译总开关」**（2026-12-14，versionCode 555，用户裁决）：开关名与
   「总开关」的实际职责对齐 —— 它不只是「自动翻正文」，而是整个沉浸式翻译的入口（关掉后正文页不翻译、
   侧边工作栏收起）。资源键 `translate_auto_toggle` 不动（侧栏与钉子测试都按它引用），只改值：
   10 个 locale 的 `translate_auto_toggle` / `translate_notes_entry` / `note_page_translation_off`
   三条（后两条是提到旧名称的说明与提示），`tools/i18n/strings.tsv` 的原文 / 英文两列同步；
   代码注释、测试消息与现行规范（`modules-design.md`、`side-rail-design.md`）里对当前名称的称呼一并更新，
   历史条目与原型不动。门禁 `check-i18n.py --min-coverage 100` 通过。**只 +1**：不动 `versionName`。

⑨ **弹窗基座与状态牌浮层贴轨**（2026-12-14，versionCode 556，用户裁决「弹窗不再覆盖轨道、风格对齐设置页」）：
   侧边工作栏的弹窗不再用独立窗口的 Material 菜单（`DropdownMenu` / `AlertDialog` 会盖住侧轨本体），改成
   **根层自绘、贴侧轨内侧**的弹窗卡 `RailOverlayCard`（白面 + 1dp 描边 + 16dp 圆角 + `cardShadow(Float)`；
   行按设置页硬参数：48dp / `TintChip` 22dp / 14sp / 12sp 值 / 行顶分隔线）。
   - 状态牌浮层先换：状态行只读、主动作一行（图标牌 + 名称 + `›`），内容与文案一字不变。
   - 弹窗开合从 `moreOpen: Boolean` 上提为宿主持有的 `openPopup: String?`（状态牌 / 二级展开 / 「更多」共用，
     同一时刻只开一个）；根层那一个 `InterceptingBackHandler` 先收弹窗、再退侧轨，`enabled` 把「有弹窗开着」算进去。
   - `SideRail` 新增 `hostOverlay` 槽（容器量好 `RailOverlayGeometry` 交给宿主）；`GitRailOverlays` 从
     `GitRailContribution` 拆到 `GitRailOverlays.kt` 由宿主调 —— 这一步只换落点、不换层序，提示条暂时仍被正文盖住（559 修）。
   - 钉子：`SideRailWiringTest` 改写「返回键」「浮层开合状态由宿主持有」两条，新增「状态牌浮层贴轨且不再挂 Material 菜单」；
     `FloatingLayeringTest` 的提示条路径改 `GitRailOverlays.kt`；`I18nUiTextTest` / `GitWorkbenchWiringTest` 的扫描范围补上该文件。
     规范：`side-rail-design.md` §4.1 / §4.2 / §4.11 / §5.2.2 / §6.2.1 / §6.3 / §7.11。
   - 验证：`:ui-kit:testDebugUnitTest` 106 条、`:app:testStandardDebugUnitTest` 1624 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过。真机未验：返回键与焦点回归（TalkBack）。**只 +1**：不动 `versionName`。

⑩ **长按二级菜单贴轨**（2026-12-14，versionCode 557，用户裁决「弹窗不再覆盖轨道」）：动作段的长按二级展开
   （Git「推送」的 set-upstream / reset --hard origin / 合并远端分支 / 加深历史）从 M3 `DropdownMenu` 换成 556 的
   根层弹窗卡 `RailOverlayCard`（贴轨、底对齐让位线）—— 独立窗口会从那一格往左上长出一整块白底，把 ③ 段与握柄全盖住。
   条目内容与「不可用的项按下给原因、弹窗不关」逐字不变；开合走宿主的 `openPopup`（`RailOverlayId.secondary(actionId)`）。
   容器里至此不再有任何 Material 菜单。
   - 钉子：`SideRailWiringTest` 的「更多那一格不再挂 Material 菜单」改写成「容器里不再有任何 Material 菜单」。
     规范：`side-rail-design.md` §4.1 / §6.2.1 ⑥ / §6.3。
   - 验证：`:ui-kit:testDebugUnitTest` 106 条、`:app:testStandardDebugUnitTest` 1624 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

⑪ **「更多」浮层改成设置风格单卡**（2026-12-14，versionCode 558，用户裁决「风格对齐设置页」）：「更多」从 492 起的
   「每行一枚独立小卡、没有整块白底」（`RailMoreMenuHost` / `RailMenuRow`）改成 556 的弹窗卡 `RailOverlayCard` ——
   一张卡多行，每项一行 `RailOverlayRow`（48dp / `TintChip` 图标牌 / 14sp 名称 / 行顶 1dp `Primer.Border` 分隔线），
   贴轨、底对齐让位线不变；条目超过可用高在卡内滚。条目内容、不可用项按下给原因、点外面收起逐字不变。
   - 钉子：`SideRailWiringTest` 的「浮层贴轨且随停靠边镜像」改钉 `RailOverlay.kt` 的 `RailOverlayCard`；
     「无大白底且带底色图标」反转成「弹窗卡是设置风格的单卡」。规范：`side-rail-design.md` §4.1 / §6.2.1 ⑥ / §6.3。
   - 验证：`:ui-kit:testDebugUnitTest` 106 条、`:app:testStandardDebugUnitTest` 1624 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过。真机未验：双宿主「更多」条目多时在矮屏的滚动、英文译文长度。**只 +1**：不动 `versionName`。

⑫ **根层提示条画到正文之上并贴轨**（2026-12-14，versionCode 559，**修掉「提示条自 482 起被正文的不透明底色盖住、用户看不到」**）：
   Git 的根层覆盖物（`GitRailOverlays`：提示条 + 推送弹窗）此前在正文那一层**之前**组合，提示条一直被正文盖住；
   改由宿主经容器的 `hostOverlay` 槽调用 —— 槽在容器根 Box 的最后组合，画在正文之上，几何由容器量好。
   - 提示条与容器自己的瞬时提示共用一枚新的 `RailHintCard`（`RailOverlay.kt`）：贴侧轨内侧、抬在让位线之上
     （`geometry.bottomInset + RailHintLift`），不再自己读让位 local；反色底 `Gray900`，主动作字从 `Blue400` 改成 `InverseAccent`。
     主动作、点一下收起、自动消失的时序逐字不变。
   - 钉子：`FloatingLayeringTest` 的「侧栏提示条与消息页贴底件读同一个让位值」改钉新口径。
     规范：`side-rail-design.md` §2.6 / §4.9 / §6.2.1 ⑥ ⑦ / §6.3。
   - 验证：`:ui-kit:testDebugUnitTest` 106 条、`:app:testStandardDebugUnitTest` 1624 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过。真机未验：提示条第一次真正可见后与底栏、「更多」浮层的层叠关系。**只 +1**：不动 `versionName`。

⑬ **推送确认弹窗贴轨**（2026-12-14，versionCode 560）：推送链路的**确认弹窗**从 `AlertDialog`（独立窗口，盖住侧轨本体、
   返回键到不了根层那一个处理器）改成根层自绘的贴轨弹窗卡 `RailOverlayCard(modal = true)` —— 压暗正文但让开侧轨那一列；
   标题 / 正文 / 按钮沿用设置页说明弹窗那一套（16sp 半粗标题、13sp 正文、靠右 `TextButton`），确认按钮文字从填充色
   `Blue500` 改成文字角色 `AccentText`。四要素文案、取消 = 什么都不发生、在途时点外面 / 取消不生效，逐字不变。
   - 返回键：根层那一个处理器的顺序变成 **Git 模态弹窗 → 容器弹窗 → 退档**（`gitRailHost.onModalBack()`，在途只吞不关）。
   - 读屏与焦点：模态弹窗开着时宿主隔离正文子树、容器让出自己这一层（`modalOpen`），指针由弹窗的全屏接点层挡住。
   - 钉子：`SideRailWiringTest` 改写「返回键」那条并新增「宿主模态弹窗开着时正文与侧轨一起让出读屏与焦点」；
     `GitWorkbenchWiringTest` 的「必须先弹确认弹窗」「在途时弹窗不许被关掉」改钉 `RailOverlayCard(` / `modal = true,` / `onDismiss = …`。
     规范：`side-rail-design.md` §4.2 / §6.2.1 ⑥ ⑦ / §6.3。
   - 验证：`:ui-kit:testDebugUnitTest` 106 条、`:app:testStandardDebugUnitTest` 1625 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过。真机未验：根层自绘后的返回键与焦点回归（TalkBack）。**只 +1**：不动 `versionName`。

⑭ **改名弹窗贴轨**（2026-12-14，versionCode 561）：推送链路的**改名弹窗**同样从 `AlertDialog` 换成根层自绘的贴轨弹窗卡
   `RailOverlayCard(modal = true)`，输入框留在 `ImeContentHost` 的组合树里（键盘让位由根宿主统一做，卡内不补 `imePadding`）。
   预填仓库名、冲突 / 非法 / 查不了三档的红色、名字可用变绿、**确认按钮只在名称可用时可点**、输入防抖 450 ms、
   取消 = 不推送 / 不创建 / 不改 `origin`，逐字不变；确认按钮文字从填充色 `Blue500` 改成文字角色 `AccentText`。
   - 返回键：`GitRailHost.modalOpen` / `onModalBack()` 把改名弹窗一起算进去（在途只吞不关）；弹窗打开时焦点落在输入框上。
   - 钉子：`GitWorkbenchWiringTest` 的「改名弹窗」那条加「弹窗不许再是独立窗口」；`ImeInsetsTest` 的
     `dialog windows pad themselves` 改钉 `RailOverlayCard(`，`GitRailPushFlow.kt` 从 `SYSTEM_DIALOG_FILES` 移到 `HOSTED_PAGES`。
     规范：`side-rail-design.md` §6.2.1 ⑥ / §6.3 / §7.8 第 9 条。
   - 验证：`:app:testStandardDebugUnitTest` 1625 条 0 失败 1 skipped、`check-i18n.py --min-coverage 100` 通过。
     真机未验：改名弹窗的键盘让位。**只 +1**：不动 `versionName`。

⑮ **「组织禁用复刻」弹层贴轨**（2026-12-14，versionCode 562）：Git 根层覆盖物里的最后一个独立窗口 ——
   「组织禁用复刻」的原因弹层从 `AlertDialog` 换成根层自绘的贴轨弹窗卡 `RailOverlayCard(modal = true)`：
   一句原因 + 一枚「取消」，**不给假出口**，逐字不变；返回键与读屏隔离与前两个弹窗同一条。
   - **顺带修掉「离开页面后弹层残留」**：`GitRailHost.clear` / `absent` 现在连 `disabledReason` 一起清
     （原来只清提示条，弹层会留在根层、压在新页面上）。
   - 钉子：`GitWorkbenchWiringTest` 的「组织禁用复刻时不弹 fork 框只给原因」加三条；`SideRailWiringTest` 的模态那条加
     `if (disabledReason != null) return true` 与「Git 根层覆盖物里不许再有独立窗口」。规范：`side-rail-design.md` §6.2.1 ⑥ / §6.3。
   - 验证：`:app:testStandardDebugUnitTest` 1625 条 0 失败 1 skipped、`check-i18n.py --min-coverage 100` 通过。
     真机未验。**只 +1**：不动 `versionName`。

⑯ **目标语言从弹窗改成组件页子页**（2026-12-14，versionCode 563）：翻译「设置」组件页的**目标语言十档**从 `AlertDialog`
   （独立窗口，盖住侧轨与组件页）改成组件页的子页（`translate.settings.target-language`）：点一项即生效并回设置页，
   十档在矮屏上放不下时在子页里滚；返回键 / 握柄退一层回设置页。容器 `RailSheetScope` 加 `closeSub()`。
   - 钉子：`SideRailWiringTest` 新增「目标语言是组件页子页而不是弹窗」。规范：`side-rail-design.md` §5.1 / §6.2.1 ⑤ ⑥ / §6.3。
   - 验证：`:ui-kit:testDebugUnitTest` 106 条、`:translate:testDebugUnitTest` 210 条、`:app:testStandardDebugUnitTest` 1626 条
     0 失败 1 skipped、`check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

⑰ **组件页可滚动内容对齐设置页**（2026-12-14，versionCode 564）：Git 四档面板与翻译组件页按设置页的硬参数重做 ——
   卡片（`SettingsSection` / `cardSurface()`）+ 48dp 行 + `TintChip` 图标牌 + 14sp 名称 / 12sp 值 + 行顶 1dp `Primer.Border` 分隔线。
   - **Git 四档**：页脚的小胶囊（`PanelChip`）改成卡片里的出口行（可用 → `ActionRow`；不可用 → 置灰、不画 `›`、不可点）；
     工作区档的头 / 合并中 / 改动清单 / 出口各一张卡，整档超出时在档内滚（原来超出就被静默裁掉）；改动文件行改成导航行；
     提交行 34→48dp、文件历史行 40→48dp（文件历史行改成导航行）；引用行不可点，不动。提交图行带泳道画布，按「内容行」登记例外。
     与侧轨动作同功能的行用同一枚图标（提交 / 刷新 / 上游 / 分支管理 / 合并 / 加深），其余取侧轨上没用过的。
     `PanelChip` 跟着唯一剩下的使用点（冲突详情页）搬走。顺手补上 `InfoRow` 漏传 `tint` 的问题。
   - **翻译组件页**：新增 `RailCard` / `RailRow` / `RailNavRow` / `RailChoiceRow`，开关行与状态行同一套硬参数；
     分段控件从 M3 `SegmentedButton` 换成 `:ui-kit` 的 `CardSegments`；四页卡距统一 12dp。
   - **组件页里的列表不再走 `BranchbaseLazyColumn`** —— 它按悬浮底栏补底部留白，而组件页本身已经在让位线之上。
   - 钉子：`SideRailWiringTest` 新增「组件页里的可滚动内容走设置页的行」；`LargeTextLayoutTest` 的「组件页里的行交给 M3 定下限」
     改成「组件页里的行有下限且不定高」。规范：`side-rail-design.md` §4.6 / §4.7 / §6.2.1 ⑥ / §6.3 / §7.11。
   - 验证：`:ui-kit:testDebugUnitTest` 106 条、`:translate:testDebugUnitTest` 210 条、`:app:testStandardDebugUnitTest` 1627 条
     0 失败 1 skipped、`check-i18n.py --min-coverage 100` 通过。
     真机未验：268dp 组件页里的中英版式（带值的行只放短值）。**只 +1**：不动 `versionName`。

⑱ **「重试」真的重翻失败段落**（2026-12-14，versionCode 565）：页面脚本里，某一段翻译失败（结果为 `null`）后它的元素
   已经留在 `seen` 里，「重试」只是重新扫描当前视口 —— 失败过的段落被扫描跳过，**永远不会被重翻**。
   现在失败段记进 `state.failedEls`，「重试」先把这些元素从 `seen` 摘掉、重新收进队列，再扫视口；
   已翻好的段落不会重复送。关翻译 / 清空 / 换目标语言时忘掉失败段（否则再次打开时它们被当成「已经翻过」）。
   - 钉子：`TranslateCoreScriptTest` 新增「重试会重新收集失败过的段落」。规范：`side-rail-design.md` §5.1。
   - 验证：`:translate:testDebugUnitTest` 211 条 0 失败、`check-i18n.py --min-coverage 100` 通过；
     另用一次性 node 夹具驱动 `01-core.js` 验过行为（失败段被重收 / 已译段不重复 / `forgetFailed` 后能重新扫到），夹具不进仓库。
     真机未验。**只 +1**：不动 `versionName`。

⑲ **深链接只武装一次**（2026-12-14，versionCode 566）：仓库页的 `openGitPanel` 此前是常驻的 `initial` ——
   页面离开组合再回来（切 Tab / 进程内重建）时宿主那边的武装状态被 `clear` 复位，页面再报一次就把「工作区」组件页
   又弹开，而用户并没有第二次按「进入」。现在仓库页持有一个一次性标志 `deepLinkPending`（`rememberSaveable`）：
   第一次「在场」上报（本地仓库模式 + 页面活跃）带 `true`，之后恒 `false`；新的一次「进入」是新的一页，照常直达。
   - 钉子：`GitWorkbenchWiringTest` 的「根层消费深链接…」那条加页面侧的三条。规范：`side-rail-design.md` §6.2.1 ⑦。
   - 验证：`:app:testStandardDebugUnitTest` 1627 条 0 失败 1 skipped、`check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

⑳ **文件页改提交模式后仓库页不再吃旧值**（2026-12-14，versionCode 567）：页面把提交模式读进自己的 `remember` 之后，
   **别处**改了模式它不知道 —— 在文件页用选择器改完模式回到仓库页，侧栏还按旧模式亮着或置灰着（要再开一次仓库页的
   选择器才会重读）。现在 `CommitModeStore` 带一个进程级修订号（保存时自增），仓库页 / 文件页 / 设置页按它重读；
   文件页的就地覆盖在别处改动后作废，回落到落盘的那一份。
   - 钉子：`GitWorkbenchWiringTest` 新增「提交模式改动后各页按修订号重读」。规范：`side-rail-design.md` §6.2.1 ⑦。
   - 验证：`:app:testStandardDebugUnitTest` 1628 条 0 失败 1 skipped、`check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

㉑ **直推在途换页任务不再卡在运行中**（2026-12-14，versionCode 568）：推 / 拉的引擎调用是阻塞的 JNI 调用、停不下来；
   推送途中换页 / 离开页面时协程被取消，`withContext` 在引擎返回时抛 `CancellationException`，任务中心那条**永远停在
   「运行中」**。现在从建任务到任务收尾整段走 `NonCancellable`（任务中心记真实结果），结果回来后先判 `cancelled`，
   页面已经不在就不写提示、不调页面回调。直推与「推到复刻」两条都改。
   - 钉子：`GitWorkbenchWiringTest` 新增「推拉在途被取消时任务中心仍记真实结果」。规范：`side-rail-design.md` §6.2.1 ⑦。
   - 验证：`:app:testStandardDebugUnitTest` 1629 条 0 失败 1 skipped、`check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

㉒ **文件页加载完成后「编辑」出口出现**（2026-12-14，versionCode 569）：宿主只在页面摘要变了时才换 `page`，而摘要里
   此前只有声明字段、没有可空回调 —— 文件页要等加载完成才接上 `onEditFile`，摘要没变，宿主手里的那一份还是
   `null`，「更多」里的「编辑」**永远不出现**。现在摘要纳入可空回调的存在性（编辑 / 分支切换 / 合并 / 加深 / 撤销 /
   上游 / 冲突两枚 / 两个 diff 出口）。
   - 钉子：`GitWorkbenchWiringTest` 的「上报只在摘要变了时才写 state」那条加摘要的两条。规范：`side-rail-design.md` §6.2.1 ⑦。
   - 验证：`:app:testStandardDebugUnitTest` 1629 条 0 失败 1 skipped、`check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

㉓ **README 被回收再挂回后侧栏不再显示关**（2026-12-14，versionCode 570）：WebView 被摘下来再挂回去（`AndroidView` 的
   `onRelease`，不 destroy）时，模块会重新 `bind` 同一个实例，宿主把快照重置成默认；而页面脚本既没有 `visibilitychange`
   重报、也没有周期上报 —— 侧栏于是显示成「本页翻译关」。现在宿主按 WebView 实例（弱引用）记住最后一次上报的快照，
   重新绑定时恢复；实例真正销毁后那一条随它回收。脚本侧 `on()` 已经开着时也上报一次。顺手改掉 `TranslateRailHost`
   里「关掉本页翻译整体消失」的过时 KDoc（484 起是置灰 + 给原因）。
   - 钉子：`SideRailWiringTest` 新增「翻译宿主按 WebView 实例记住最后快照」。规范：`side-rail-design.md` §6.2.1 ⑦。
   - 验证：`:translate:testDebugUnitTest` 211 条、`:app:testStandardDebugUnitTest` 1630 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

㉔ **回收时在途批次被取消不再让 inflight 卡死**（2026-12-14，versionCode 571）：页面桥 `TranslateBridge.request` 的协程
   挂在 WebView 那个 `rememberCoroutineScope` 下 —— WebView 被回收时作用域没了，在途批次被取消、结果不回传，
   页面脚本的 `state.inflight` 就永远为真：那个页面之后再扫多少段都不会再翻。现在翻译与回传走 `NonCancellable`
   （`launch(NonCancellable)` 不挂在作用域的 Job 下，作用域已取消后到来的请求也照常回传）。
   - 钉子：新增 `TranslateBridgeTest`（慢引擎造「在途」，再取消作用域）。规范：`side-rail-design.md` §6.2.1 ⑦。
   - 验证：`:translate:testDebugUnitTest` 213 条 0 失败、`check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

㉕ **「视口优先」按原生可见区间成立**（2026-12-14，versionCode 572）：WebView 的高度 = 整篇内容高度（滚动在外层原生列表），
   页面自己的视口就是整篇 —— 脚本里的 `IntersectionObserver` 永远观察不到「滚进视口」，长页面的「视口优先」等于失效
   （短页面与首屏靠启动时扫一次兜着）。现在 `ReadmeWebView` 用 `onGloballyPositioned` + 根视图高算出可见带
   （页面文档坐标），经新命令 `viewport` 下发（首帧一次、页面加载完成补一次、滚动时挪动超过 150 CSS 像素再发）；
   脚本 `inViewport` 改读这条带（余量 600，「翻译当前视口」余量 0），删掉 `IntersectionObserver` 与滚动兜底。
   原生一直没下发时兜底整篇扫一遍（宁可多翻，不可漏翻）。
   - 钉子：`TranslatePageProtocolTest` 命令表加 `viewport`；`ReadmeShellWiringTest` 新增「原生可见区间命令两边同名且真的下发」。
     规范：`side-rail-design.md` §6.2.1 ⑦。
   - 验证：`:translate:testDebugUnitTest` 213 条、`:feature-browse:testDebugUnitTest` 166 条、
     `:app:testStandardDebugUnitTest` 1631 条 0 失败 1 skipped、`check-i18n.py --min-coverage 100` 通过；
     另用一次性 node 脚本驱动真实的 `01-core.js` + `02-dom.js` 验过七条区间行为（未知 / 已知 / 余量 0 / 去重 / 非法 / 非数字 / 整篇）。
     真机未验（边滚边出译文的节奏、页面缩放后的换算）。**只 +1**：不动 `versionName`。

㉖ **端侧不再把 zh-TW 翻成简体**（2026-12-14，versionCode 573）：`ModelDirection.of` 的目标语言原先也按前缀匹配 ——
   选「繁体中文（`zh-TW`）」时 `zh-TW`.startsWith(`zh`) 命中 `en → zh-CN` 模型，端侧把英文翻成**简体**给用户。
   现在目标语言**精确匹配**（不分大小写）：模型只会输出 `zh-CN`，目标不是 `zh-CN` 就不接（`FailKind.UNSUPPORTED`，不熔断），
   由大模型 / MyMemory 那些后端去翻；源语言仍按前缀匹配（哪种中文都算中文）。
   - 钉子：新增 `ModelDirectionTest`（6 条）。规范：`local-translation-editions-design.md` §5.1。
   - 验证：`:translate-onnx:testDebugUnitTest` 28 条 0 失败 1 skipped、`check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

㉗ **握柄在深色下看得见**（2026-12-14，versionCode 574）：握柄常态色原先用 `Primer.BorderEmphasis` —— 深色下它是 `#30363D`，
   对侧轨底 `#161B22` 只有 1.42:1，握柄几乎看不见。现在改用 `Primer.BorderControl`（深色 `#6E7681`，3.77:1，
   过 WCAG 1.4.11 非文字控件 ≥ 3:1）；浅色下两者都是纯黑，外观不变；拖动中仍是 `Primer.Blue500`。
   - 钉子：`SideRailWiringTest` 新增「握柄常态色在深色下看得见」。规范：`side-rail-design.md` §2.4。
   - 验证：`:ui-kit:testDebugUnitTest` 106 条、`:app:testStandardDebugUnitTest` 1632 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过。真机未验（深色下只核了对比度算式）。**只 +1**：不动 `versionName`。

㉘ **状态牌与「分支切换」不再同图标**（2026-12-14，versionCode 575）：Git 状态牌与 ③ 段的「分支切换」同用
   `AutoMirrored.Filled.CallSplit` —— 侧轨上两枚一模一样的图标，用户分不出哪枚是状态。状态牌改用 `Filled.Terminal`
   （与提交模式选择器里「本地仓库」那一枚相同，语义对得上）；「分支切换」仍是 `CallSplit`。
   - 钉子：`GitWorkbenchWiringTest` 新增「状态牌与分支切换不同图标」。规范：`side-rail-design.md` §5.4。
   - 验证：`:app:testStandardDebugUnitTest` 1633 条 0 失败 1 skipped、`check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

㉙ **状态牌角标不再随字体放大**（2026-12-14，versionCode 576）：角标字号写的是 `9.sp` —— 系统字体放大多少它就大多少，
   角标从 16 dp 的圆里漫出去（规范 §4.7 一直写着「角标不随 fontScale 放大」，代码没对上）。现在字号以 dp 记，
   用的时候按 `fontScale` 反算成 sp（`with(LocalDensity.current) { RailStatusBadgeTextSizeDp.toSp() }`），任何字号档下都是 9 dp。
   - 钉子：`SideRailWiringTest` 新增「状态牌角标字号固定 9dp 不随系统字体放大」。规范：`side-rail-design.md` §4.7。
   - 验证：`:ui-kit:testDebugUnitTest` 106 条、`:app:testStandardDebugUnitTest` 1634 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过。真机未验（大字体档下只核了换算）。**只 +1**：不动 `versionName`。

㉚ **组件变置灰时已开的组件页跟着收起**（2026-12-14，versionCode 577）：容器与根层宿主的归一判据原先是「组件还在不在声明里」——
   484 起组件恒声明、置灰不消失，于是组件页会停在一枚已经置灰的组件上（翻译关掉后「数据」组件页还开着、
   切走提交模式后「工作区」组件页还开着）。现在两边都按**可用**归一：正开着的组件不可用 → 收起回展开态，子页同理。
   根层宿主在深链接在途的那一帧仍不参与收敛。
   - 钉子：`SideRailWiringTest` 的「页面切换与声明变化都会收起」改成按 `availableIds` / `available` 钉。
     规范：`side-rail-design.md` §3.5 / §6.2.1 ⑦。
   - 验证：`:ui-kit:testDebugUnitTest` 106 条、`:app:testStandardDebugUnitTest` 1634 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

㉛ **离开页面后在途协程不再写根层提示**（2026-12-14，versionCode 578）：拉取与「其它写出口」的门（查我的仓库状态）是网络调用，
   协程挂在宿主作用域上、离开页面不会取消 —— 收尾时不判身份的话，提示条 /「组织禁用复刻」弹层会落到别的页面上，
   那一页的回调（刷新 / 进分叉决策页）也照调。现在两处收尾前都先比对 `latestPage?.pageToken`：
   页面已离开（`clear` / `absent` / `release` 会把 `latestPage` 换掉或清空）就整段不落地。
   - 钉子：`GitWorkbenchWiringTest` 新增「离开页面后在途的拉取与写门不再写根层提示」。规范：`side-rail-design.md` §6.2.1 ⑦。
   - 验证：`:app:testStandardDebugUnitTest` 1635 条 0 失败 1 skipped、`check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

㉜ **拉取加在途保护**（2026-12-14，versionCode 579）：连点两下「拉取」会起两趟 fetch（互相踩），第二趟还会把第一趟的提示条清掉。
   现在宿主记着在途的那一趟（`pullJob`），`pullJob?.isActive` 时再点直接返回。
   - 钉子：`GitWorkbenchWiringTest` 新增「拉取有在途保护」。规范：`side-rail-design.md` §6.2.1 ⑦。
   - 验证：`:app:testStandardDebugUnitTest` 1636 条 0 失败 1 skipped、`check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

㉝ **组件页遮罩点按不再炸全屏水波纹**（2026-12-14，versionCode 580）：组件页遮罩的 `clickable` 用的是默认 indication ——
   遮罩铺满整屏，点一下就在半透明层上炸开一圈全屏涟漪。现在补 `indication = null`（与 `RailOverlayCard` 的模态接点层同一条）。
   - 钉子：`SideRailWiringTest` 新增「组件页遮罩点按不带水波纹」。规范：`side-rail-design.md` §2.3。
   - 验证：`:ui-kit:testDebugUnitTest` 106 条、`:app:testStandardDebugUnitTest` 1637 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

㉞ **RTL 下握柄与本体同侧**（2026-12-14，versionCode 581）：`RailSide` 是逻辑边（`Right` = 布局的 end 侧）—— 本体用 `Alignment.TopEnd`、
   组件页与浮层都是方向感知的，只有握柄原先按物理像素算（`restX` 与 `railSideAfterDrag`），RTL 下握柄会与本体分处两侧。
   现在两处都按 `LocalLayoutDirection` 换算：RTL 下 `Right` 在屏幕左侧；指针协程的键带上布局方向。
   - 钉子：`SideRailStageTest` 新增「RTL 下屏幕左侧是逻辑右」；`SideRailWiringTest` 新增「握柄跟随布局方向」。规范：`side-rail-design.md` §2.7。
   - 验证：`:ui-kit:testDebugUnitTest` 107 条、`:app:testStandardDebugUnitTest` 1638 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过。真机未验（RTL 界面只核了换算与纯函数）。**只 +1**：不动 `versionName`。

㉟ **关翻译 / 清空 / 换目标语言不再让在途批次落地**（2026-12-14，versionCode 582）：在途那一批的结果回来时照样插译文 ——
   清空后译文又长回来、换语言后插进旧语言的译文、关掉后还冒译文。现在脚本记代数（`state.gen`）：
   关翻译 / 清空 / 换目标语言时 `bumpGen()`（队列清空、`inflight` 置回 false），批次回来时 `gen` 对不上就整批丢弃；
   新一代不必等上一代那批回来。
   - 钉子：`TranslateCoreScriptTest` 新增「换代后在途批次整批丢弃」。规范：`side-rail-design.md` §6.2.1 ⑦。
   - 验证：`:translate:testDebugUnitTest` 214 条、`:app:testStandardDebugUnitTest` 1638 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过；另用一次性 node 脚本驱动真实的 `01-core.js` 验过基线落地 / 换代丢批 /
     新一代立刻发这十条。真机未验。**只 +1**：不动 `versionName`。

㊱ **批次间隙不再闪「已完成」**（2026-12-14，versionCode 583）：两批之间（`BATCH_GAP_MS`）`inflight` 与 `busy` 都是 false，
   但队列还压着下一批 —— `deriveStatus` 不看队列就会报 `done`，侧栏的「翻译中」闪一下。现在「翻译中」的条件带上队列非空。
   - 钉子：`TranslateCoreScriptTest` 新增「批次间隙不闪已完成」。规范：`side-rail-design.md` §6.2.1 ⑦。
   - 验证：`:translate:testDebugUnitTest` 215 条、`:app:testStandardDebugUnitTest` 1638 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过；另用一次性 node 脚本驱动真实的 `01-core.js` 验过发批中 / 间隙 / 清空 / 失败态五条。
     真机未验。**只 +1**：不动 `versionName`。

㊲ **侧轨图标不再撞脸**（2026-12-14，versionCode 584）：「翻译当前视口」与「看图」组件同用 `Visibility`、「翻译中」状态行与 Git 的「刷新」动作同用 `Sync` ——
   同一页上两枚一样的图标会读成同一件事。现在「翻译当前视口」用 `Filled.Dashboard`（「看图」保留 `Visibility`）、「翻译中」用 `Filled.AutoAwesome`；
   并加「全轨图标唯一」钉子：两个宿主的侧轨声明（固定件 / 组件 / 动作 / 更多 / 状态牌主动作）图标不许重复。
   - 钉子：`SideRailWiringTest` 新增「全轨图标唯一」（源码扫描，认出 27 枚，重复即失败）。规范：`side-rail-design.md` §5.4。
   - 验证：`:translate:testDebugUnitTest` 215 条、`:app:testStandardDebugUnitTest` 1639 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

㊳ **外部模型没填模型名不再显示「Key 无效」**（2026-12-14，versionCode 585）：选了外部模型却没填模型名时，引擎把这道拦截归成 `FailKind.AUTH` ——
   侧栏于是显示「Key 无效」，用户去查 Key，其实缺的是模型名。现在归 `FailKind.NOT_READY`（状态字 `model`，侧栏显示「模型未就绪」）；
   「数据」组件页的状态行补上该状态的分支（此前落到空闲态）。「没填 Key」那一道仍是 AUTH。
   - 钉子：`RustTranslateEngineGuardTest` 新增「没填模型名归 NOT_READY_不归 AUTH」。规范：`side-rail-design.md` §6.2.1 ⑦。
   - 验证：`:translate:testDebugUnitTest` 215 条、`:app:testStandardDebugUnitTest` 1640 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

㊴ **复刻已建但已取消时如实提示**（2026-12-14，versionCode 586）：建复刻是网络调用、停不下来；协程一取消，
   `createFork` 返回后那句 `if (cancelled)` 根本跑不到（挂起点直接抛 `CancellationException`）——
   复刻已经建出来了却没人告诉用户。现在建复刻整段走 `NonCancellable`，返回后再判 `cancelled`：
   真的建出来了就如实提示（带 `orphan` 标记：只写提示、不碰 `pushFlow`，离开页面不清、不自动收），建失败则什么都不说。
   - 钉子：`GitWorkbenchWiringTest` 新增「复刻已建但已取消时如实提示_且离开页面不清」。规范：`side-rail-design.md` §6.2.1 ⑦。
   - 验证：`:app:testStandardDebugUnitTest` 1641 条 0 失败 1 skipped、`check-i18n.py --min-coverage 100` 通过。真机未验。**只 +1**：不动 `versionName`。

㊵ **展开态握柄贴侧轨本体内侧**（2026-12-15，versionCode 587）：用户实机走查：「轨道铺开了，握柄也要跑到侧轨位置」——
   握柄原先收起 / 展开都贴屏幕边（484 lead 的落地选择），展开后侧轨本体铺开、握柄却还贴在屏幕最外沿。
   现在收起态仍贴屏幕边，**展开态贴侧轨本体的内侧**（朝正文的那条边，命中区整个落在本体那一列里、不盖正文）；
   两个落点之间读本体那段展开进度的同一个值（握柄不是第二个运动体）。指针协程的键带上停靠边
   （换边后下一次按下去不再拿旧边的落点）。
   - 钉子：`SideRailStageTest` 新增两条落点纯函数用例；`SideRailWiringTest` 新增「展开态握柄贴侧轨本体内侧」。
     规范：`side-rail-design.md` §2.4 / §2.5 / §2.7 / §7.9.2。
   - 验证：`:ui-kit:testDebugUnitTest` 109 条、`:app:testStandardDebugUnitTest` 1642 条 0 失败 1 skipped、
     `check-i18n.py --min-coverage 100` 通过。真机待验（用户实机走查的正是这一条）。**只 +1**：不动 `versionName`。

**未做 / 待验**：真机登录链路未验（`.so` 只能由 CI 重建，验收装 CI 的 beta 包）；「落库失败静默退回欢迎页」
「去浏览器期间进程被杀」两条不在本次范围。

### 2.1.5

`v2.1.5` 正式版：八种语言的界面文案落地（`fr` / `es` / `ru` / `ar` / `ja` / `ko` / `id` / `zh-Hant`），
并把语料仓库 [SunsetRNE/Branchbase-i18n](https://github.com/SunsetRNE/Branchbase-i18n) 接进 App
（`build-release.yml` 按 `versionName` 生成 tag `v2.1.5`）。

① **八种语言界面语料落地**（2026-12-12，versionCode 522，用户裁决「工作树提交推送、以正式版 2.1.5 发布」）：
   新增 8 个 `values-*` 目录 × 5 个模块（`:app` 2105 条 / `:downloader` 28 / `:feature-browse` 140 /
   `:imageviewer` 6 / `:messages` 115），全部 **100% 覆盖**；语言清单由 AGP `generateLocaleConfig` 按目录自动生成，
   APK 内 `_generated_res_locale_config.xml` 实测 10 个 locale（`zh-Hans` 默认 + ar / zh-Hant / en / es / fr / id / ja / ko / ru），
   「设置 → 外观 → 语言」里直接多出这些选项，**无任何 Kotlin / Rust 源码改动**。
   复数按语言给全形态（fr / es：one·many·other；ru：one·few·many·other；ar：zero·one·two·few·many·other；
   ja / ko / id / zh-Hant：other）—— 缺形态会让那个数量回落成中文原文，界面中英混排。
   繁体用 `values-b+zh+Hant`（BCP-47）；印尼语只用 `values-id`（Android 自 API 24 起把旧 `in` 归一到 `id`，
   再加 `values-in` 会在语言页多出一行重复项）。
   语言清单的取舍（10 个选项 / 阿拉伯语 RTL / 印尼语兼容旧 `in`）借鉴自
   [Buddy-Further/hachimia](https://github.com/Buddy-Further/hachimia)；**译文语料与它无关**，全部针对本 App 的文案重新翻译。
   门禁：`tools/i18n/check-i18n.py --min-coverage 100` 全绿；单测 `:app` 1610 + `:feature-browse` 166 + `:messages` 269 条全绿。

② **README 互引语料仓库**（同一次提交）：两份 README 的文档入口各加一行，指向语料仓库 ——
   语料的家在那边，本仓库只消费 `tools/sync.py` 落下来的 `res/values-*/strings.xml`。

③ `versionName` 2.1.4 → **2.1.5**、`versionCode` 521 → 522（用户 2026-12-12 裁决「以正式版 2.1.5 版本发布」）。
   正式版 APK 由 release 流水线在 CI 上用 release 签名构建；发布页为完整双语 + 8 附件
   （release / debug / dev / test / perfBeta APK、release / beta 两个签名指纹、源码包）。

⑤ **轨道新增「待我审查 PR」列表，首页那一行直接跳进来**（2026-12-13，versionCode 523，用户裁决）：
   轨道（`NotifListRail`）从四枚预设变五枚 —— 新增 `NotifList.REVIEW_PR`（`Filled.RateReview` / `SUCCESS`，
   与首页「待我审查的 PR」同一枚图标牌），判据是**收件箱里现在还等我审批的 PR**
   （`subjectType == PullRequest` ∧ `stageOf(meta).waitingOnMe`），与抽屉里的关注点「待我审批」同一个判据，
   但它是轨道上的预设列表（第 0 条轴），不写任何抽屉状态。**没核对到的行不匹配**：列表在核对完成前是空的，
   此时空态显示「正在核对评审状态…」而不是「没有」。
   由此带出一处必须一起修的死锁：富化原先只给**可见行**拉，而这一枚（以及关注点「待我审批 / 未解决讨论」、
   标签、里程碑）的判据要先拿到富化结果 —— 「没核对 → 不匹配 → 不可见 → 不去核对」会让列表永远空。
   现在富化的底换成 `matchesEnrichBase`（只套用不依赖富化结果的轴：列表 / 关注点里依赖富化的那几项跳过判定，
   类型 / 时间 / 搜索词照常）。
   首页「我的工作 · 待我审查的 PR」不再落到预填搜索页，改为跳进消息页并应用这一枚（`NotifListRequest` 带 `seq`，
   消息页是 Tab 保活的，同一枚连点两次也会重新应用）。
   钉子：`NotificationListTest` 新增 2 条（待我审查 PR 的边界与「已审完 / 已合并 / 草稿」排除）、
   新增 `NotificationEnrichBaseTest` 4 条（富化的底不许跟着依赖富化的轴收窄）。
   文案：模块独占键 +5（`notif_list_review_pr` / `state_no_review_prs` / `note_no_review_prs` /
   `state_verifying_review` / `note_verifying_review`），10 个 locale 全覆盖。

⑥ **轨道新增「过往 PR」列表（搜索源）**（2026-12-13，versionCode 524，用户裁决「只列已关闭 / 已合并的 PR」）：
   轨道多一枚 `NotifList.PAST_PR`（`AutoMirrored.Filled.CallMerge` / `DONE`），数据源是搜索
   `involves:@me type:pr is:closed` —— 我创建 / 被指派 / 被提及 / 评论过的 PR 里已经结束的。
   轨道列表由此分成三路数据源（`NotifListSource`）：`INBOX`（自带判定）/ `ARCHIVE`（本地归档）/ `SEARCH`（搜索）；
   主列表换成搜索结果时抽屉的分类与参数不参与，行上只有「打开」，三态走骨架 / 失败重试 / 空态。
   取数走消息守护的搜索那一路（401 单飞续期后重试一次、先直出缓存再回源、手动刷新不静默给旧数据）；
   缓存键 `notifications:search:<查询串>`（查询串是唯一真源）；搜索端口不带 `sort`，结果按 `updated_at`
   在客户端倒序（`parseSearchItems`）。搜索结果的 id 是 issue/PR 的全局 id、与通知 thread id 不同域，
   行 id 加 `search:` 前缀。顶栏筛选角标在另一套数据源下改报它的行数。
   钉子：新增 `NotifSearchItemsTest` 5 条（PR / Issue 区分、id 前缀、倒序、缺仓库名或编号丢弃、坏输入）、
   `NotificationListTest` +2（数据源三路 / 只有搜索源带查询串）、`MessageKeysTest` +1。
   文案：模块独占键 +4（`notif_list_past_pr` / `state_no_past_prs` / `note_no_past_prs` / `error_list_load_failed`），
   10 个 locale 全覆盖。

⑦ **轨道新增「过往历史 Issue」列表（搜索源）**（2026-12-13，versionCode 525，用户裁决）：
   轨道多一枚 `NotifList.PAST_HISTORY_ISSUE`（`Filled.Adjust` / `ACCENT`），搜索 `involves:@me type:issue` ——
   我创建 / 被指派 / 被提及 / **我评论过的** Issue 都在，不设状态限定（开着与关着的都算历史）。
   与轨道上原有的「过往 Issue」（本地归档，只收我在本机处理过的）不是一回事：那一枚是 `ARCHIVE`，
   这一枚是 `SEARCH`，图标也分开（`Archive` / `Adjust`）。取数、缓存键、三态与行都沿用 524 的那一套。
   钉子：`NotificationListTest` 三处补上这一枚（数据源 / 查询串 / 另一套数据源恒真）。
   文案：模块独占键 +3（`notif_list_past_history_issue` / `state_no_past_history_issues` /
   `note_no_past_history_issues`），10 个 locale 全覆盖。

⑧ **「PR 列表」改名「所有 PR 列表」**（2026-12-13，versionCode 526，用户裁决）：
   轨道上三枚名字相近的 PR 列表现在分得开了 —— 「所有 PR 列表」（收件箱里全部 PR）/「待我审查 PR」/
   「过往 PR」。只改文案：资源键 `notif_list_pr` 与枚举名 `NotifList.PR` 一个字没动
   （枚举按 `name` 落盘，改名就是丢用户数据），10 个 locale 同步，`tools/i18n/strings.tsv` 那一行跟着改。

⑨ **首页「分配给我的议题」跳进轨道列表**（2026-12-13，versionCode 527，用户裁决）：
   首页「我的工作」这一行不再落到预填搜索页，改为跳进消息页并应用轨道上的 `NotifList.ASSIGNED_ISSUE`
   （收件箱里 `reason == assign` ∧ `Issue`）—— 与 523 的「待我审查的 PR」同一条路（`NotifListRequest` 带 `seq`）。
   「待处理」卡片里的单条条目仍按深链接进详情、解析不出仓库 / 编号时仍退回预填搜索（那一路没动）。

⑩ **轨道「被分派给我的议题」改搜索源**（2026-12-13，versionCode 528，用户报告「列表与实际状态不符」）：
   这一枚 505 起按收件箱里的 `reason == assign` ∧ `Issue` 判定，而通知只记「谁在什么时候指派过我」，
   **不等于**「现在有哪些议题指派给我」—— 自己指派给自己的不产生通知、thread 被标 done 之后收件箱里没有、
   翻出已加载的那几页之后也没有。真机上首页「待处理」有 3 条指派给我的议题，
   从「我的工作 · 分配给我的议题」跳进来却是「该筛选下没有消息」。
   现在它与「过往 PR」「过往历史 Issue」同属搜索源：`assignee:@me type:issue state:open`
   （现在还指派给我、且没关闭的 Issue，与首页「待处理」那一路同源）；取数 / 缓存键 / 三态 / 行都沿用 524 那一套，
   `matchesList` 恒真、抽屉的分类与参数不参与，空态是「没有被分派给我的议题」（一句说完，不带副句）。
   钉子：`NotificationListTest` 三处改口径（不按 reason 判 / 数据源 `SEARCH` / 查询串），
   `NotificationEnrichBaseTest` 里「不依赖富化的列表」的例子换成 `SUBSCRIBED`。
   文案：模块独占键 +1（`state_no_assigned_issues`），10 个 locale 全覆盖。

⑪ **轨道「过往 Issue」改远端搜索源**（2026-12-13，versionCode 529，用户裁决「符合预期，批准提交」）：
   这一枚 507 起读**本地归档**（`NotifArchive`，只收我在本机点开 / 标记完成过的 Issue / PR），新装机或换设备时必然是空的 ——
   真机上就是空态「没有过往 Issue」，而 GitHub 上明明有一堆已经结束的事（账号 SunsetRNE 实查：我参与的 Issue 47 条，
   开 41 / 关 6；已关闭或已合并的 PR 18 条）。
   现在它与「过往 PR」「过往历史 Issue」同属搜索源：`involves:@me is:closed` —— 我创建 / 被指派 / 被提及 / 评论过的
   Issue / PR 里已经结束的，不限类型（实查 24 条 = 6 个已关闭 Issue + 18 个已关闭 / 已合并 PR）。取数 / 缓存键 / 三态 / 行
   都沿用 524 那一套；`matchesList` 恒真、抽屉的分类与参数不参与。
   代价与边界：行上只有「打开」（搜索源没有「恢复未读」）；本地归档里 `read` 留档不再进任何列表（「已完成」分类仍读 `done`
   条目，不受影响）；与「过往 PR」重叠 18 条（同一批已结束的 PR）；空态副句「标记完成的 Issue / PR 会收在这里。」现在指远端
   已关闭 / 已合并，文案未改（待裁决）；`NotifListSource.ARCHIVE` 暂时没有列表映射到它，管线原样保留，退回本地归档只需把
   `source` 改回一行。
   钉子：`NotificationListTest` 两处改口径（数据源 `SEARCH` / 查询串）。单测：`:messages` 283 条、`:app` 1610 条全绿；
   真机已装 Beta 复验（`com.branchbase.beta` 2.1.5-20261213-0231）。

⑫ **首页「待处理」有内容时默认折叠**（2026-12-13，versionCode 530，用户裁决「把默认为展开的部分改成默认折叠」）：
   `todoCollapsedByDefault` 的就绪态由默认展开改为默认折叠 —— 首页默认只留 44dp 一行「N 项待办」，
   条目不再占首屏，想看点开。空 / 加载中本来就默认折叠；失败态仍**强制展开**（重试入口不藏，用户裁决保持）。
   折叠记忆按账号照旧：手动点开过就一直开着；取数完成不再自己弹开，有没有待办由折叠头摘要上的数字说。
   钉子：`TodoStateTest` 改 2 条（默认档与记忆档）。文档：`features-design.md` §9、`README.zh.md` 首页一行。

⑬ **首页移除「工作台」入口**（2026-12-13，versionCode 531，用户裁决）：
   首页「本机」块由两行变一行（只留「本地仓库」）。Git 工作台仍从仓库页与「设置 → 本地仓库」进入 ——
   那一行原本只是「常用仓库第一个的 Git 面板」的快捷方式。随之删掉 `DestRow` 已无调用方的 `enabled` 参数
   （禁用行不画箭头那条分支）。文案键 `label_workbench` 保留在 10 个 locale —— 语料仓库下次同步会把译文再落回来，
   删掉会让 `check-i18n` 的「译文有默认语言里不存在的键」变红。
   钉子：`HomeStructureTest` 的「已删内容不许回来」加 `label_workbench` / `openGitPanel`。

⑭ **本地机器翻译三 edition · B1 变体骨架**（2026-12-14，versionCode 532，用户裁决「规格与 B0 记录并入 B1 一起提交」）：
   端侧机器翻译要做成三套编译期 edition（standard / onnx / mlkit），本单只落**骨架**：`app/build.gradle.kts` 加
   `edition` flavor 维度（**只有 `standard`**），五个渠道的真实 Gradle 变体名变成 `standardDebug` / `standardRelease` /
   `standardDev` / `standardTrial` / `standardPerfBeta`，任务名随之带 edition 段（`assembleStandardDebug`、
   `:app:compileStandardDebugKotlin`、`:app:testStandardDebugUnitTest`、`packageStandardDebug`）；库模块不带 flavor 维度，
   `:translate:testDebugUnitTest` 不变。规格（十一条裁决 D1–D11）与 B0 实测记录同批入库：
   `docs/specs/local-translation-editions-design.md`、`review/local-mt-spike-2026-12-13.md`。
   **行为零变化**：包名 / versionName / APK 文件名 / 桌面标签 / 渠道数 / 发布附件清单与改动前逐字相同 ——
   桌面标签占位符拆成 `${appLabel}${channelLabel}`（standard 的 `appLabel` 仍是 `Branchbase`，渠道词挪进 `channelLabel`），
   APK 名的 edition 段对 standard 为空；注册表五条只加 `gradleVariant`（D2：`id` 不变，两个发版 workflow 的 `--only` /
   `--exclude` 与 `matrix.id` 判断不用改）、`outputSubdir` 改 `standard/<buildType>`、`modules` 补上滞后的 `:messages`；
   `variant-matrix.py` 的任务词干改用 `gradleVariant`。
   钉子：`variants-test.sh`（outDir / `assembleStandardPerfBeta` / compile 词干 / 非法 `gradleVariant` exit 2；条数 5 / 4 / 8 / 5 不变）、
   `variant-matrix.py --check`、`check-i18n --min-coverage 100`。
   实测（改动前 `assembleDebug` 与改动后 `assembleStandardDebug` 各打一次，钉住同一组构建参数）：出包 `com.branchbase.beta`、
   versionName `2.1.5-…-4930af2-Beta`、标签 `Branchbase beta`；APK 名逐字相同、体积**逐字节相同**（36,468,893 B；
   900 个 zip 条目里 899 个 CRC 相同，只有 `classes19.dex` +24 B —— `BuildConfig` 多了 `FLAVOR` / `FLAVOR_DIMENSIONS` 两个常量）；
   `:app` 单测 1610 / 0 / 1、`:translate` 180 条（9 条中文方法名红测是本机已知噪声），与 531 基线一致；
   `assembleStandardPerfBeta` 单独跑通（`com.branchbase.perf` / 标签 `Branchbase perf` / 19,092,456 B / 16m28s）。
   `onnx` / `mlkit` 的 flavor、模块与注册表条目是 B3 / B4，本单不加。

⑱ **lint 门禁挪出打包腿：`lint-gate` 独立 job，与 compile / package 并行**（2026-12-14，versionCode 536，用户裁决）：
   AGP 默认 `lint.checkReleaseBuilds = true`，`assemble` 一个 release 类变体会串行带上 `lintVital<变体>`；实测 lab 的
   `3 pkg perf` 约 2 分钟、发版 `package-perf` 腿约 2.7 分钟（Beta 534：81s + 41s + 库 30s + 13s）。仓库里没有任何 lint 配置，
   它原本是唯一一道 lint 门禁，且只挂在发版路径上。
   改法：打包腿用 `-x lintVital<变体>` 排除它（及其独占的分析任务）；`build-beta.yml` / `build-release.yml` 各加
   `lint-gate` job 显式跑同一条任务（beta 跑 `lintVitalStandardPerfBeta`，正式版跑 `lintVitalStandardRelease` 与
   `lintVitalStandardPerfBeta`），与 compile / package 并行；`package-perf` / `package` / `publish` 的 `needs` 加上它 ——
   **门禁语义不变**（lint 红 → 不发版），只是不再串在 R8 腿里。lab 加了 `2 lint perf` 腿做同样的事并量单独耗时。
   ⚠️ 先试的是 `lint { checkReleaseBuilds = false }`：**不行** —— AGP 那样根本不创建 `lintVital<变体>` 任务
   （lab 实测 `task 'lintVitalStandardPerfBeta' not found in project ':app'`），独立 job 没东西可跑；构建逻辑保持默认。
   见 `BUILD-NOTES.md` §9.5。

㉒ **门禁节点 `4 verify`、CI 按波次拆、lab 停掉 push 触发**（2026-12-14，versionCode 540，用户裁决）：
   ① Beta / 正式版把 apk-stats（+ R8 断言）、mapping 在场、签名指纹现算从每条 pkg 腿挪到 `4 verify`
   （共用 `tools/build/verify-apks.sh`），`publish` 改名 `5 publish` 并等它 —— 门禁口径不变，门禁红不必重跑 R8；
   ② `ci.yml` 拆成同一套波次（`1 changes` / `1 i18n` / `1 commit-msg` / `1 mod dbg` / `1 mod rel` →
   `2 int debug` + `2 int <渠道> ×4` → `3 test`），代价是关键路径长约 1–1.5 分钟；
   ③ `compile-lab.yml` 只留手动触发。见 `BUILD-NOTES.md` §9.5。

㉓ **压缩 `version.properties`：159 行逐版注记搬进归档**（2026-12-14，versionCode 541，用户要求）：
   `version.properties` 的文件头写着「**这个文件只有下面两个值**」，注释里却攒了 451–540 的逐版一句话注记
   （159 行 / 22,184 B）。**只搬不改**地挪到 `docs/archive/VERSION-CODE-540-451.md`（连行首的 `# ` 一起），
   该文件从 176 行 / 22,184 B 变成 18 行 / 1,299 B；两个键值与行序不变（`assemble.sh` 的 `grep '^versionName='` /
   `grep '^versionCode='` 与 `app/build.gradle.kts` 的 `Properties` 读取都只认键值行）。
   文件头加一行指向归档，并写明「不要在本文件里加逐版注释」；归档索引同步加行：本文 §四、`docs/archive/README.md`、
   `docs/README.md` §五。无 Kotlin / Rust 源码变化。

㉔ **本地机器翻译三 edition · B2 后端注册表**（2026-12-14，versionCode 542，用户要求「继续推进三变体集成」）：
   规格 §4 的常驻接口落地，**标准版行为逐字不变**（注册表里现在仍只有网络两档）。
   ① `:translate` 新增 `TranslateBackend.kt`（`code` / `kind` / `requiresKey` / `requiresModel` / `label` / `desc` /
   `engine` / 可空 `configBlock` / `cacheVariant`）与 `TranslateBackends.resolve`（**未知码回落 MyMemory**：覆盖安装换
   edition 后旧设置里的 `onnx` / `mlkit` 安静降级）；`RoutingTranslateEngine` 每次调用按最新设置选后端。
   ② `TranslateEngine.translate` 多一个 `config: TranslateConfig?`（探测要测草稿）并新增默认实现的 `probe(...)`；
   `Translator.selfTest` 改名 `probe(text, from, to, config, strictThinking)`（`SettingsSpecTest` 钉住不许叫 `selfTest`）——
   设置页「测试翻译」不再硬编码 `EXTERNAL` 直连 Rust，改为经路由，本地后端也测得到。
   ③ `FailKind.NOT_READY` + 调度器 `notReady`（按 `AUTH` 的方式停发、不累计连续失败，状态字 `model`）+ 页面协议
   `STATUS_MODEL`（进 `BLOCKED_STATUSES`）+ 页面脚本 + 侧栏 `STATE_MODEL_MISSING` + 设置页第四态；中英各加
   `state_model_missing` / `translate_status_not_ready` / `translate_error_local_not_ready`（十个 locale 全覆盖）。
   ④ 壳侧：`allTranslateBackends`（网络两档）+ `app/src/standard/` 的 `localTranslateBackends` 空实现；
   `RustTranslateEngine` 开头判本地码 → `NOT_READY`（第二道护栏）；设置页遍历注册表、侧栏服务名由注册表给；
   `TranslateSettings` 落盘码原样读写（本地码不再被 `byCode` 折成 MyMemory）。
   钉子：`TranslateBackendRegistryTest` 9 条（未知码回落 / 本地码只进本地后端 / 探测经路由 / 网络变体键空间不变）、
   `TranslateNotReadyTest` 5 条、`RustTranslateEngineGuardTest` 3 条（本地码不进 Rust）。
   实测：`:translate` **194 条**（180 + 14；9 条中文方法名红测是基线已知）、`:app` **1613 / 0 / 0 / 1**（1610 + 3）、
   `assembleStandardDebug` 出包 `com.branchbase.beta` / 标签 `Branchbase beta` / 36,489,141 B；
   `variants-test.sh` / `variant-matrix.py --check` / `check-i18n --min-coverage 100` / `check-commit-en` 四道通过。
   无 Rust 改动（`.so` 不变）。**真机未验**。下一单 B3 `onnx`。

㉕ **本地机器翻译三 edition · B3 第一刀：`:translate-onnx` 模块核心**（2026-12-14，versionCode 543）：
   B3 按范围拆成两刀（本会话自行拆分）：本刀只落**模块**，不动 flavor / 注册表 / CI；下一刀接 `onnx` flavor、
   flavor 源集、注册表两条与 CI 腿。
   ① 新模块 `:translate-onnx`（`settings.gradle.kts` include + `libs.versions.toml` 的 `onnxruntime = 1.32.0`）：
   `SentencePieceModel`（`.spm` protobuf 最小读取器 + unigram Viterbi，纯 Kotlin）、`OpusMtTokenizer`
   （`source.spm` 出 piece → `vocab.json` 查 id；解码反查）、`OpusMtModel`（encoder + merged decoder、KV cache、贪心；
   口径逐字取自 B0 真机探针）、`OnnxTranslateEngine`（只做中英两向；模型未就绪 → `NOT_READY`；推理在 `Dispatchers.Default`）、
   `ModelStore`（`models.json` 清单、`Range` 断点续传、SHA-256 校验、`.ready` 指纹、删除）、`OnnxBackend`（缓存变体追加模型指纹）。
   ② 分词口径的三处实测修正（都被真实模型比对钉住）：**NFKC**（模型是 `nmt_nfkc`，全角标点折成半角）；
   未知节点产出**原字符**且**连续未知并成一片**；空白集合按实测（去掉 `U+000B` / `U+0085`，加上 `U+FEFF`）。
   ③ `:translate` 的 `TranslateTextKey` 加两个本地键；主源集映射表把它们交给 flavor 源集的 `localTextRes`
   （`app/src/standard/` 给出「不该被调到」的占位），标准版仍不带本地文案。
   钉子：`:translate-onnx` **20 条**（合成模型 8 + 分词 / 解码 3 + 真实模型逐条比对 54 条 + 模型仓库 8）；
   `:app` **1613 / 0 / 0 / 1** 不变。
   实测：两个方向的 54 条语料 / 边界串，Kotlin 分词的 piece 与 id 与 Python `sentencepiece` **逐条一致**
   （`-Dbranchbase.onnx.models=<模型目录>` 时才跑，模型不进仓库）。`THIRD-PARTY-NOTICES.md` 登记 ONNX Runtime 1.32.0（MIT）。
   **未落地**（下一刀）：`onnx` flavor 与 `abiFilters`、`app/src/onnx/`、注册表两条、CI 腿、
   `tools/models/export-opus-mt.py` 与 `models.json` / `NOTICE`（本机没有 torch / optimum，导出脚本写不了也验不了）、真机并排。

㉖ **APK 产物名加 CPU ABI 段**（2026-12-14，versionCode 544，用户要求「所有 APK 产物都补上 CPU 命名」）：
   原名 `Branchbase-2.1.5-20261214-0714-9f18665-debug.apk` → `…-debug-arm64-v8a.apk`（正式版是 `…-arm64-v8a.apk`）。
   ① `tools/build/variants.json` 新增顶层 `abi: "arm64-v8a"`；`variant-matrix.py` 校验它的形态、把它带进
   compile / package / publish 条目，发布附件清单按 `Branchbase-<标准版本号><apkSuffix>-<abi>.apk` 生成。
   ② `app/build.gradle.kts` 的 `outputFileName` 读**同一份注册表**（`apkAbi`），不手抄 —— 名字、附件清单、核对节点不会分家。
   ③ `verify-apks.sh`（`4 verify`）按 abi 定位产物，并新增 **ABI 真实性核对**：名字里的 ABI 下必须有核心库
   `libbranchbase_core.so`（它决定 App 能不能在这颗 CPU 上启动）。实测 APK 的 `lib/` 下另有
   `armeabi-v7a` / `x86` / `x86_64` 三个目录，但每个只有 `libandroidx.graphics.path.so`（7–10 KB 的第三方助手库），
   核心库只有 arm64-v8a 一份 —— 所以「支持 arm64-v8a」是真的，另外三个目录只列出来、不拦。`compile-lab.yml` 的 verify 段与 `build-beta-legacy.yml` 第二段的
   perfBeta 附件匹配同步更新。
   钉子：`variants-test.sh`（附件清单 13 个文件名逐字 + 矩阵条目带 abi + Gradle 读注册表 + 非法 `abi` exit 2）、
   `variant-matrix.py --check`。`BUILD-NOTES.md` §十 的字段表与命名同步。
   纯构建链路改动，无 Kotlin / Rust 源码变化。

㉗ **签名核对文件 `signature.txt` 扩充**（2026-12-14，versionCode 545，用户要求「添加更多内容和格式内容补充」）：
   `tools/build/verify-apks.sh`（`4 verify`）的产物从「三行 key=value」扩成一份能照着核对的说明：
   ① 头部说明：用途 + 两种核对方法（`apksigner verify --print-certs` 对证书指纹、`sha256sum` 对文件指纹）；
   ② 探针变体的 `signer`（签名者 DN）/ `signing` / `channel` / `variant_id` / `package` / `version_code` /
   `version_name` / `abi` / `apk` / `apk_bytes` / `apk_sha256` / `generated_at` / `commit`；原有的
   `variant` / `version` / `fingerprint` 三个键不变；
   ③ **同一签名组的全部 APK** 各一行 `signed_apk=… sha256=… bytes=… package=… versionCode=…` ——
   逐个现算证书指纹并要求与探针一致（配错钥 / 混进别的钥匙当场红，而不是列进签名文件里说谎）；
   ④ 全部变体都现算指纹（原来只给探针算）；包名 / 版本取自 build-tools 的 `aapt2 dump badging`，取不到就不写这两个键。
   实测：本地用刚打出的 `…-debug-arm64-v8a.apk`（beta 钥匙）跑通全流程；aapt2 的解析在真包上核对过
   （`com.branchbase.beta` / 544 / `2.1.5-…-Beta`）。
   顺带修掉两个真问题：bash `read` 用制表符分隔会把空字段吞掉（`signatureProbe` 为空的变体后面字段整体错位，
   产物名会变成 `-dev-beta.apk` 这种）、`aapt2 dump badging` 的包名正则贪婪匹配会取到 `versionName` 的值。
   旧图副本（`build-beta-legacy.yml` / `build-release-legacy.yml`）里的三行版签名块没动（它们是手动回退用）。

㉘ **修 545：`signature.txt` 的 `signer=` 是空的**（2026-12-14，versionCode 546）：
   545 的 Beta（`v2.1.5-20261214-0814-09b9d02-beta`）里 `signature.txt` 其余字段都对（四个 APK 的 sha256 / 体积 / 包名 /
   versionCode、ABI、生成时间、提交号），只有 `signer=` 空着 —— CI 的 `4 verify` 用的是 build-tools **37.0.0**，
   apksigner 的 DN 行从 `Signer #1 certificate DN: …` 变成了 `V2 Signer: certificate DN: …`。
   改法：两种写法都认（`V<n> Signer:` 与 `Signer #1`），取第一条。两种输出格式都在本地验过。
   纯构建链路改动，无 Kotlin / Rust 源码变化。

㉙ **本地机器翻译三 edition · B3 第二刀：`onnx` flavor 接线**（2026-12-14，versionCode 547）：
   ① `app/build.gradle.kts`：`onnx` flavor（`versionNameSuffix = "-onnx"`、桌面标签 `Branchbase onnx`、
      `ndk { abiFilters += "arm64-v8a" }`、`onnxImplementation(project(":translate-onnx"))`）+
      `beforeVariants` 白名单（只留 standard × 5 与 onnx × {debug, release}，D6）+ `onVariants` 里按
      `com.branchbase.<edition><build type 现有后缀>` 设包名（`com.branchbase.onnx.beta`；正式版三个 edition 共用
      `com.branchbase`，D1）；`.so` 打包护栏加 `packageOnnxDebug` / `packageOnnxRelease`。
   ② `app/src/onnx/` 源集：`localTranslateBackends` 注册 `OnnxBackend` 并给 `configBlock`（模型管理块：每个方向一行，
      值列是状态、行尾是当前能做的那一个动作 —— 下载 / 取消 / 删除 / 重试，不写功能说明）；`localTextRes` 映射到
      flavor 自己的 `R.string`；中英文案 13 条（标准版不带这些字符串）。
   ③ 设置页在凭据块之后渲染 `selectedBackend?.configBlock?.invoke()`（标准版为 null，行为逐字不变）。
      下载完成 / 删除后调 `OnnxTranslateEngine.release()` 与 `translator.resetFailures()`（`NOT_READY` 立刻重新判定，
      不必等用户点重试，规格 §4.3）。
   ④ `:translate-onnx` 的 `ModelStore.download` 补两处（公开签名不变）：进度**按块**回调（原来按文件 —— 113 MB 的模型
      一共只有 4 次回调，设置页的百分比会从 0 直接跳到 50）；取消协程后最多再写一块就停、`CancellationException` 原样抛出
      （原来阻塞的 `read` 循环里没有取消检查，而且 `runCatching` 会把取消吞成 `Result.failure` —— 点了「取消」后台会接着下完）。
      钉子：`ModelStoreTest` 22 条（+2：按块进度；取消后 `.part` 保留、下次带 `Range` 续传）。
   ⑤ 注册表两条 `onnxRelease` / `onnxDebug`（`publish` 全 false —— 权重与清单还没发布）+ 顶层 `editions` + `localMt`；
      生成器：渠道校验键改 `(channel, edition)`（`onnxDebug` 的 `com.branchbase.onnx.beta` 与 `debug` 的
      `com.branchbase.beta` 本来就该不同）、`edition` 必须在 `editions` 里、同一发布页 `apkSuffix` 唯一、
      `localMt` 取值白名单、矩阵条目带 `buildType`；workflow 按 `matrix.buildType` 判 R8（`lintVital` 排除 / mapping 归档 /
      `4 verify` 的 R8 断言，不再手写变体 id），CI 加 `compileOnnx{Release,Debug}Kotlin` 两条腿，正式版 lint 门禁加
      `lintVitalOnnxRelease`。发布附件清单不变（正式版 8 个 / Beta 5 个）。
   实测：`assembleOnnxDebug` 出包 `Branchbase-2.1.5-20261214-1200-aa2e07a-onnx-debug-arm64-v8a.apk`（**72,999,610 B**）、
   包名 `com.branchbase.onnx.beta`、标签 `Branchbase onnx beta`、versionName `2.1.5-20261214-1200-aa2e07a-onnx-Beta`、
   `native-code: 'arm64-v8a'`（`libonnxruntime.so` 36.3 MB，只此一个 ABI）；`assembleStandardDebug`
   `Branchbase-2.1.5-20261214-1200-aa2e07a-debug-arm64-v8a.apk`（**36,489,145 B**，包名 `com.branchbase.beta`、
   标签 `Branchbase beta`、versionName 不带 edition 段 —— 与加 flavor 之前逐字相同）；
   `:app` **1613 / 0 / 0 / 1**、`:translate` **194**（9 条中文方法名红测是基线已知）、`:translate-onnx` **22**；
   `variants-test.sh` / `variant-matrix.py --check` / `check-i18n --min-coverage 100` 通过。
   **未落地**：权重导出脚本 + `models.json` / `NOTICE`（本机没有 torch / optimum，导出脚本写不了也验不了）、真机并排验收；
   `publish` 保持全 false。**未验**：`onnxRelease` 的 R8 与 lint（只在 CI / 正式发版时跑）。

㉚ **本地机器翻译三 edition · B3 收尾第一段：权重导出工具 + 清单 / 署名入库**（2026-12-14，versionCode 548）：
   ① `tools/models/export-opus-mt.py`：从 Helsinki-NLP 基座导出两个方向的 int8 ONNX（encoder + merged decoder），
      复制 `source.spm` / `vocab.json`，生成 `models.json`（`ModelManifest.parse` 认的形状）、`NOTICE`、导出记录
      （基座 commit / 许可 / 工具版本 / 量化配置 / 产物 SHA-256）。量化口径：动态（QOperator / IntegerOps）、激活 uint8、
      权重 int8、算子 MatMul + Gather（与 B0 实测过的那份同一口径）。脚本会拦住两种错法：环境里装了 `accelerate`
      （lm_head 与词嵌入被去重成 `Transpose`，量化器认不出常量 → decoder 变成约 193 MB 且每步动态量化）；
      只导一个方向（清单只写一半）。`tools/models/onnx/` 入库清单、署名与导出记录（权重本身不进仓库）。
   ② 导出实测（本机 CPU，权重在仓库外）：合计 **296,773,935 B**（en→zh 148,387,792 B / zh→en 148,386,143 B）。
   ③ 对拍（Tatoeba 测试集前 300 句，BLEU / chrF）：en→zh **75.66 / 62.61**（fp32 基线 77.60 / 64.60，Xenova 那份 72.60 / 59.55）；
      zh→en **76.84 / 85.06**（fp32 81.20 / 87.81，Xenova 77.88 / 85.69）。容器每 token：本次导出约 5–8 ms，
      Xenova 那份 16–27 ms —— 它把 lm_head 与词嵌入去重，解码每一步都要在 `If` 分支里转置 33 MB 的嵌入
      （ORT 不在子图里做常量折叠）；代价是本项目的 decoder 比它大 33 MB（93.2 MB vs 60.0 MB）。
   ④ **许可更正**：两个方向的基座许可不同 —— `opus-mt-en-zh` 是 Apache-2.0，`opus-mt-zh-en` 是 **CC-BY-4.0**
      （此前规格只核过 en-zh，误以为两个都是 Apache-2.0）。`NOTICE` 与 `THIRD-PARTY-NOTICES.md` §2.4 按各自的声明写，
      CC BY 4.0 要求的署名与改动说明都在 `NOTICE` 里。
   **未落地**：把权重上传到 Release `models-onnx-v1`、真机并排验收、打开注册表 `publish`。无 Kotlin / Rust 源码变化。

㉛ **个人主页「登出」从 More 面板挪到右上角的浮层图标卡**（2026-12-14，versionCode 549，
   用户要求「挪到相应页面右上角以浮层图标形式呈现」）：
   ① 为什么要挪：More 面板是一份「去哪」的目录（星标 / 项目 / 任务 / 设置），登出是「离开」，混进去既不好找、
      也只能靠「分隔线 + 危险色」防误触；固定在页面右上角后，它和左上角的返回卡是同一排，位置本身就是防误触。
   ② 怎么呈现：`PageHeaderCards(actions = …)` 的右侧动作里放 `ProfileLogoutButton` —— `FloatingCardButton`，
      32dp 正方形 / `FloatCardShape` 9dp / `CardShadowLevel.Subtle`，与返回卡**同一套卡面**；图标
      `AutoMirrored.Filled.Logout` 用 `Primer.Red500`（破坏性动作单独标红），读屏名 `action_sign_out_alt`。
   ③ 面板侧：`profileMoreItems` 去掉登出项与 `onLogout` 形参，`ProfileNavigationBar` 同步去掉；面板里的危险项
      分隔线在个人页不再出现（`MoreBubbleItem.danger` 的机制留着，仓库页仍可用）。
   ④ 行为不变：点一下直接走宿主给的 `onLogout`（面板里那一项本来也没有二次确认）；设置页底部带确认框的登出行不动。
   ⑤ 文档：`ui-design.md`（面板语义色）、`bottom-bar-design.md`（去处数量 / 危险项）、`settings-design.md`
      （两个登出入口的由来）跟着改。
   验证：本机 `assembleStandardDebug` **BUILD SUCCESSFUL**（7m30s，Rust `.so` 由 `tools/build/fetch-core.sh`
   取同代产物）；`:app:testStandardDebugUnitTest` **1613 条 0 失败**；真机（debug 包）看过位置，用户确认效果可以。

㉜ **登出卡长按出提示「退出当前登录账号」**（2026-12-14，versionCode 550，
   用户要求「长按需要有『退出当前登录账号』的提示」）：
   ① 为什么：登出卡只有一枚红色「出门」图标、没有文字，光看图标不知道它动的是哪个账号
      （设置页那一行写的是「退出登录 @login」）。
   ② 怎么接：`FloatingCardButton` 新增可选 `hint` —— 给了就启用长按，**按住只出提示、不触发动作**
      （`onClick` / `onLongClick` 都不触发：按住看提示不会误把自己登出）。气泡交给根层 `BubbleHost` 画，
      与 `HintTooltip` **共用同一份锚点状态** `HintAnchor`（定位 / 长按上报 / 收起）。`HintTooltip` 的行为没变，
      只是把手势与上报那几行搬进 `HintAnchor` —— 它是给「自己就是手势 owner」的图标按钮用的，
      套在已经带手势的卡外面，两层手势会互相吃掉，所以没有套。
   ③ 文案：`hint_sign_out_current_account`（退出当前登录账号），10 个 locale 全覆盖；
      `tools/i18n/check-i18n.py --min-coverage 100` 通过。
   ④ 钉子：新增 `ProfileLogoutWiringTest` 3 条（登出卡在顶栏右侧动作槽 / 传了 `hint` / 提示气泡只有一份实现、
      不许自己再开窗口）。`NotificationHeaderWiringTest` 钉着的 `HintTooltip` 契约（`LocalBubbleHost.current` /
      `?: error(` / `boundsInWindow()` / `host.dismiss(` / `DisposableEffect(`）仍全部成立。
   验证：本机 `:app:testStandardDebugUnitTest` **1616 条 0 失败**（1613 + 新增 3）、
   `:ui-kit:testDebugUnitTest` **106 条 0 失败**。真机未复验长按提示。

㉝ **登出卡点击改走二级确认框：退出当前账号 / 切换账号**（2026-12-14，versionCode 551，
   用户要求「点击退出有一个二级弹窗，确认直接退出当前账号或切换账号，跳转到账号切换页」）：
   ① 为什么：549 / 550 之后登出卡点一下就直接执行，而它在右上角、又是一枚 32dp 的小图标，比原先埋在面板末尾
      更容易被误触；而且不少人点登出其实是想换一个账号 —— 直接退出去得重新授权一次。
   ② 怎么接：`ProfileLogoutButton` 不再接 `onLogout`，点击只交给调用方；个人页持 `confirmLogout` 状态，
      点一下只置 true。`ProfileLogoutDialog` 是 `AlertDialog`：标题 `confirm_sign_out_title`（动词 + 对象名）、
      正文 `confirm_sign_out_body`（会发生什么 / 影响范围 / 能否撤销）—— 与设置页那一只**同一份文案**
      （规范 §7.2 / §7.3）；确认按钮「退出当前账号」用 `Primer.DangerText`，另一枚是「切换账号」而不是「取消」，
      取消仍是点框外 / 返回键。
   ③ 两条出路：「退出当前账号」→ 关框后走宿主 `onLogout()`；「切换账号」→ 关框后
      `openSubPage(SubPage.Accounts)`（账号管理页，列表里可「切换到此账号」/「添加账号」）。
      确认框放在 `PageSwitcher` 外面 —— 它属于主页那颗卡，不属于任何一页的内容。
   ④ 文案：`action_sign_out_current`（退出当前账号）/ `action_switch_account`（切换账号），10 个 locale 全覆盖；
      繁体把 550 的 `hint_sign_out_current_account` 从「退出…」对齐成「登出目前登入的帳號」（与
      `confirm_sign_out_title` 的「登出 %1$s」一致）。`tools/i18n/check-i18n.py --min-coverage 100` 通过。
   ⑤ 钉子：`ProfileLogoutWiringTest` +3（登出卡不许直接调 `onLogout()` / 确认框两条出路都在且自己不执行 /
      「切换账号」必须落到 `SubPage.Accounts`）。
   验证：本机 `:app:testStandardDebugUnitTest` **1619 条 0 失败**（1616 + 新增 3）。真机未复验弹窗。

㉑ **正式版流水线换成波次图**（2026-12-14，versionCode 539）：Beta 新图连续两轮绿（首轮 + 同一提交重跑）之后，
   `build-release.yml` 照搬同一套图：`1 meta` / `1 core` / `1 mod dbg` / `1 mod rel` / `1 lint` → `2 int ×5` →
   `3 pkg ×5` → `4 publish`。正式版特有的没动：release 腿的 keystore 注入、签名文件、源码包、锚定上一个正式版标签的
   改动记录。回退副本 `build-release-legacy.yml`（同样手动触发，两者别同时跑）。**只做了静态校验**（YAML / needs /
   bash -n），第一次正式发版才算实跑。Beta 新图实测见 `BUILD-NOTES.md` §9.5：首轮 541s，重跑关键路径约 4 分钟。

⑳ **Beta 发版流水线换成波次图（Compile Lab 合进发版）**（2026-12-14，versionCode 538，用户裁决）：
   `build-beta.yml` 改成 `1 meta` / `1 core` / `1 mod dbg` / `1 mod rel` / `1 lint` → `2 int ×4` → `3 pkg ×4` → `4 publish`：
   新增模块层节点（每个 build type 一个，int 腿里模块任务直接 UP-TO-DATE）、打包矩阵合成 4 条腿、两段式发布合成一段
   （4 个 APK 一次发，去掉 `package-perf` / `publish-perf`）。门禁位置不动（apk-stats / 签名 / mapping 仍在 pkg 腿），
   不另加 `verify` 节点。`variant-matrix.py` 的 compile 条目新增 `modLayer`（R8 变体 `rel`、其余 `dbg`），
   `variants-test.sh` 加了对应钉子。换图前的原样副本留在 `build-beta-legacy.yml`（仅手动触发）作回退。
   正式版等 Beta 连续绿 2–3 次后照搬。见 `BUILD-NOTES.md` §9.5。

⑲ **lint-gate 只卡发版、不卡打包腿**（2026-12-14，versionCode 537）：536 的实测里 lint-gate 独立跑要 231s，比
   compile·perfBeta（160s）慢，`package-perf` 等它多花约 70s。537 起 `package-perf`（beta）与 `package`（正式版）的
   `needs` 去掉 `lint-gate`，只有 `publish` 等它 —— lint 红照样不发版，打包腿照跑（APK 留在 run 里可查）。
   见 `BUILD-NOTES.md` §9.5。

⑱ **lint 门禁挪出打包腿：`lint-gate` 独立 job，与 compile / package 并行**（2026-12-14，versionCode 536，用户裁决）：
   `BUILD_TIME` / `STANDARD_VERSION` / `GIT_HASH` 会写进 `BuildConfig`，而 BuildConfig 是 `:app` Kotlin 编译与 R8 的输入 ——
   运行时刻每次都变，`generateBuildConfig → ksp → compileStandard* Kotlin` 与下游 R8 每次必然重跑（lab 热跑实测：
   `2 int` 仍执行这三步，`3 pkg perf` 仍执行 275 个任务含 `minifyStandardPerfBetaWithR8`）。
   新增 `tools/build/build-stamp.sh`（`--time` / `--hash`），`assemble.sh` 与三条 workflow（build-beta / build-release /
   compile-lab）的版本参数步骤统一走它；取不到 git 才退回运行时刻。
   **影响**：APK 名、发版 tag、发布页「Build time」、关于页「构建时间」显示的是提交时间而不是构建时刻；同一个提交重跑时
   这些值逐字相同。**局限**：`GIT_HASH` 仍是提交哈希，换一个提交（哪怕只改文档）BuildConfig 照样变，跨提交复用要另做决定
   （会牵动发版 tag / 附件名的唯一性）。不经 `assemble.sh` 直接跑 gradlew（IDE）时仍取当前时间 —— 配置阶段不能起外部进程
   （见 `BUILD-NOTES.md` §六.6）。设计见 `BUILD-NOTES.md` §二 `BUILD_TIME` 行。

⑯ **实验性拆节点流水线 `compile-lab.yml`**（2026-12-14，versionCode 534，用户裁决「先拆 job」）：
   把「编译 → 打包」拆成四波节点，用来量「拆细之后墙钟 / 失败隔离 / 重跑成本各变成什么」，再决定要不要搬进两条发版 workflow：
   第 1 波 `1 meta` / `1 core` / `1 mod dbg` / `1 mod rel`（版本参数 / Rust `.so` / 库模块层 —— **每个 build type 一个节点**，
   不是每个模块一个）、第 2 波 `2 int <变体>`（只编 `:app`）、第 3 波 `3 pkg <变体>`（dex / R8 / 资源链接 / 签名 / 出 APK）、
   第 4 波 `4 verify`（apk-stats / mapping 在场 / 耗时报表；失败只重跑这一段，不重跑 R8）。
   **非发布**：手动触发或 push 到 `lab/**` 才跑，push `main` 不跑；不发版、不碰 `beta` 分支、不用 secret（`release` 变体只做无签名打包）。
   图上好点的三条（GitHub 的图按宽度自适应缩放，拆节点与「图上好点」本来冲突）：列数压到 4（meta / core / mod 同一波）、
   不用矩阵（每个变体一个独立 job，名字短而唯一）、没有破坏性动作。
   交接物仍是 `.gradle` + 各模块 `build/` 的 tar（新脚本 `tools/build/pack-build-state.sh`；节点体抽成 `.github/actions/lab-node`）。
   试跑实测的四个坑：① 本地 action 要先 checkout（`uses: ./…` 相对工作区解析）；② 在 `lab/**` 分支上两条模块层节点同时
   冷缓存下依赖，Maven Central 回 **429 Too Many Requests** —— 新 job id 没有历史缓存（setup-gradle 的缓存键带 job id，
   非默认分支又只读），**拆节点会把「第一次冷启动」乘以节点数**；`lab-node` 现在只对疑似限流重试（最多两次）；
   ③ 模块层不能用库模块的 `assemble<BT>` —— `:app` 的 `.so` 打包护栏按任务名判断「这次是不是要出 APK」，任何 `assemble*`
   都命中，模块层节点手里没有 `.so` 就在配置期报错；模块层只编 `compile<BT>Kotlin`；④ 交接物输出目录要先建、任务名大小写要写对。
   **首轮实测**（lab 分支试跑，debug + perfBeta，冷缓存）：整轮 **8m35s** —— `1 meta` 9s / `1 core` 59s / `1 mod dbg` 1m17s /
   `1 mod rel` 1m11s / `2 int dbg` 2m17s / `2 int perf` 2m47s / `3 pkg dbg` 2m12s / `3 pkg perf` 4m03s / `4 verify` 24s；
   对照 533 Build Beta 同样两条腿约 8m46s —— **拆细没有让墙钟变短**，换来的是失败隔离与图上好点。
   设计与后续实测见 `BUILD-NOTES.md` §9.5。

⑮ **修 532：R8 mapping 的归档路径**（2026-12-14，versionCode 533）：
   532 把注册表 `outputSubdir` 改成 `standard/<buildType>` 之后，两个发版 workflow 里取 R8 mapping 的那行
   `cp app/build/outputs/mapping/${{ matrix.outDir }}/mapping.txt` 也跟着指到了不存在的目录 —— AGP 的 mapping
   输出目录是 **Gradle 变体名**（`outputs/mapping/standardPerfBeta/`），与 APK 的 `<edition>/<buildType>` 子目录
   不是同一个口径。`|| true` 让 `cp` 静默失败，随后的 `upload-artifact`（`if-no-files-found: error`）才把它拦下：
   532 的 Build Beta 在 `package-perf · perfBeta` 这一步红（`No files were found … dist/mapping-perfBeta.txt`），
   第一段三个渠道与签名已发布、perfBeta 附件没补上。
   修法：`variant-matrix.py` 的 package 条目多带一个 `gradleVariant`，三处 `cp` 按它取 mapping
   （`build-beta.yml` 的 package / package-perf 两处 + `build-release.yml` 一处）；钉子 `variants-test.sh`
   的 Beta 第二段断言加 `gradleVariant == standardPerfBeta`。本机实测目录 `app/build/outputs/mapping/standardPerfBeta/mapping.txt`。

④ **待复验 / 已知风险**：8 种译文全部是**机器翻译初稿**，未经母语者校对 —— 各语言的术语取舍与存疑条目在语料仓库
   `notes/<code>.md`；阿语 RTL 版式、非复数条目里带数量占位符的文案（俄 / 阿改写成「X: %1$s」式结构）、
   拼接片段（`suffix_*` / `label_*_short`）的真机效果均未逐条核对。繁体的用词取舍按用户裁决全权交给贡献者。

### 2.1.4

`v2.1.4` 测试版线（2026-12-12 起）：仓库概览页的贡献者卡 / 语言卡默认显示条数收到 5，
并修掉「滑到底再往上滑，自述文件整块白屏」的复发。

① **贡献者卡默认 5 位**（2026-12-12，versionCode 521，用户裁决）：`CONTRIBUTORS_PREVIEW` 8 → 5
   （`OverviewContent.kt`）。卡底「共 N 位 · 查看全部 ›」与独立全屏页 `ContributorsScreen` 原样不动。

② **语言卡默认 5 条，其余原地展开**（同一次提交）：图例默认只列前 5 条（`LANGUAGES_PREVIEW = 5`），
   超过 5 条时卡底出现「共 N 种 · 展开」—— 点一下，其余条目在卡内纵向展开 + 淡入
   （`revealEnter` / `revealExit`，220ms），箭头转 180°、文案变「收起」。比例条仍画完整的语言构成。
   展开态只活在该次组合里（卡被列表回收再挂回来就回到 5 条）。新增模块独占键 `label_languages_total`
   （「共 %1$s 种」/ `%1$s total`）；「展开 / 收起」复用共享键 `action_expand` / `action_collapse`。
   钉子：`BrowseOwnedTextTest` / `BrowseTextShellTest`（键集合与中英齐备）。

③ **自述文件挂回窗口白屏的复发修复**（同一次提交）：1.4.96（versionCode 356）只把「补一次重绘」
   挂在 `OnAttachStateChangeListener` 上；item 就地组合时 Compose 先 `applyChanges` 把视图挂上窗口、
   再派发 `DisposableEffect` 注册监听器 —— attach 事件那时已经发过，监听器收不到，一次重绘都没发，
   于是白屏复发，而源码钉子（监听器在、`v.post { v.invalidate() }` 在）一路是绿的。
   现在把时机收进纯逻辑的 `ReadmeRedrawScheduler`：效果进入时视图已在窗口上（`onEntry`）与监听器
   收到 attach（`onAttached`）都补重绘（下一帧一次 + 120ms 后一次，视图已摘下则跳过第二次）。
   钉子：新增 `ReadmeRedrawTest` 4 条（行为）+ 重写 `ReadmeReattachTest` 2 条（接线）——
   未接线时这两条都是红的。
   **真机已验**（用户 2026-12-12，debug 包 2.1.3-20261212-2051）：贡献者卡 5 位、语言卡 5 条 +「共 7 种 · 展开」；
   滑到底再往上滑不再白屏。

④ `versionName` 2.1.3 → **2.1.4**、`versionCode` 520 → 521（用户 2026-12-12 裁决「版本号 2.1.4、测试版推送」）。

### 2.1.3

`v2.1.3` 正式版：把 v2.1.2 之后（**516–519**）的 beta 线收束为正式版（`build-release.yml` 按 `versionName`
生成 tag `v2.1.3`）。

① **发版准备**（2026-12-12，versionCode 520）：`versionName` 2.1.2 → **2.1.3**、`versionCode` 519 → 520；
   只改版本与文档，**无 Kotlin / Rust 源码变化**。版本号是用户 2026-12-12 的裁决（「按正式版 2.1.3 推送」）。
   正式版 APK 由 release 流水线在 CI 上用 release 签名构建；发布页为完整双语 + 8 附件
   （release / debug / dev / test / perfBeta APK、release / beta 两个签名指纹、源码包）。
   本版内容范围：516–519 —— 消息页图标角标中心压在牌的角上（516）、圆形计数徽标的数字不再被裁（517）、
   丢弃同步到 GitHub 标记为 done（518）、筛选角标改报当前筛选下的结果条数（519）。
   逐条见下文 `### 2.1.2` 的 ㉑–㉔ 与 §三 516–519。
   待真机复验：518 的「左滑丢弃 → 5 秒后远端 done」链路（以 v2.1.3 正式包为准）。

### 2.1.2

① **提交模式引导页重绘为登录页的入口卡**（2026-12-08，versionCode 499）：
   登录成功后的「提交模式」引导页原先是三行单选圆点（18dp 圆点 + 名称 + 说明，选中行铺一层绿底），
   与它前一页（欢迎页）的两张入口卡完全不是同一个东西。现在三档各用一张 `LoginEntryCard`
   （40dp 图标牌 + 名称 + 12sp 短说明 + 右侧箭头；16dp 圆角 + `CardShadowLevel.Float`），整卡可点；
   牌色与「提交模式」页的头部徽标同源（单次 = 蓝 `ACCENT`、缓存 = 紫 `DONE`、本地 = 绿 `SUCCESS`），
   图标分别是 `Filled.Description` / `Filled.Checklist` / `Filled.Terminal`。
   `LoginEntryCard` 只多了一个可选的 `subtitle`（两行字正好装进 64dp 卡高，不撑高卡片），欢迎页的调用不变。

② **标题区居中、底部只留「跳过」**（用户 2026-12-08 两处裁决）：
   标题 20sp 左对齐 → 22sp 居中，说明 14sp 居中；`LineBreak.Heading` 兜底 —— 22sp 的 15 个汉字在 360dp
   屏上差 2dp 放不下，普通断行会把「为」字单独甩到第二行。
   「确定」删除：**点哪张卡就用哪档**（卡片是入口，右侧箭头也说得通了），底部只留一条 12dp 圆角的文字按钮「跳过」。
   代价：没有「先选中再确认」这一步，误触即生效，改档要去「设置 → 提交模式」。

③ `versionName` 2.1.0 → **2.1.2**、`versionCode` 498 → 499（用户 2026-12-08 指定直接取 2.1.2，**2.1.1 空号**）。

④ 验收：`:app:compileDebugKotlin` 与 `assembleDebug` 通过、`:app:testDebugUnitTest` **1734 / 0 / 1**、
   `check-i18n --min-coverage 100` 通过；无 Rust 改动；
   **真机已验**（用户 2026-12-08 自行安装两版：卡片版式、居中标题、点卡片即生效）。英文界面 / TalkBack 未验。

⑤ **全 App 顶栏收口成一种写法：返回小卡 + 标题小卡**（2026-12-08，versionCode 500，用户裁决「照仓库页框选的样子全局统一」）：
   495 只把仓库页顶栏改成两枚浮层小卡，其余页面各抄一份「裸 `Row` + 24dp 箭头 + 8dp + 16sp 标题」
   （字号在 15 / 16 / 17sp 之间漂、内边距在 12 / 16dp 之间漂、`DetailTopBar` 还带一条 1dp 通栏分隔线）。
   现在真源只有一处 —— `:ui-kit` 的 `PageHeaderCards`（返回 = `FloatingCardButton` 32dp / `FloatCardShape` 9dp /
   `CardShadowLevel.Subtle` / 箭头 18dp；标题卡同一套卡面、16sp SemiBold、**不可点**；副标题与标题附件在卡内；
   右侧动作原样渲染、由 `SubcomposeLayout` 钉在右缘，标题卡最多占剩下的宽度）。口径见 `ui-design.md` §4。
   落地 25 处：`SubPageHeader`（17 个调用点）、`DetailTopBar`、`FileViewerTopBar`、`RepoHeaderCards`、
   约 16 处页面里手抄的裸顶栏，以及主界面三格（首页 / 仓库 / 消息 —— 仓库 Tab 的 28sp 大标题是第一版漏掉、
   真机截图核对时补上的）。形态不同的四类按同一裁决重做：搜索页返回换成小卡、issue 详情 `#号` + 仓库名进标题卡、
   图片查看器关闭图标做「返回卡」（`:imageviewer` 因此新增 `implementation(project(":ui-kit"))`，方向仍单向）、
   消息页标题进卡。代价：首页大标题（28sp + 40dp 头像）变成标题小卡 + 32dp 头像；顶栏左右一律 12dp，不跟各页 16dp 内容列走。
   验收：`:app:compileDebugKotlin` 与 `assembleDebug` 通过、`:app:testDebugUnitTest` **1739 / 0 / 1**、
   `:ui-kit` / `:feature-browse` / `:imageviewer` 单测全绿、`check-i18n --min-coverage 100` 通过；无 Rust 改动；
   新增 `PageHeaderUnificationTest` 5 条（扫全仓：任何页面再手抄返回箭头 / 28sp 页面级大标题就红）；
   `RepoTopBarTest` 改为钉「仓库页走的是那一份」，`NotificationHeaderWiringTest` 改为钉「动作交给 actions 槽」。
   **真机已验**（2026-12-08 读屏核验，debug 包 `2.1.2-20261208-2117` / OnePlus PJD110 / Android 16）：
   浅色 9 页（首页、仓库 Tab、消息、个人页、设置、主题、仓库详情、issue 详情、分支同步）+ 深色 2 页（主题、个人页）——
   全部是「返回小卡 + 标题小卡」，副标题在卡内第二行，右侧动作钉右缘，无通栏白底与分隔线；
   核验后主题已恢复为「跟随系统」。**未验**：图片查看器、日志页（标题附件胶囊）、搜索页返回卡、其余同参数页面、英文界面 / TalkBack。

⑥ **首页整行搜索随内容上抬收进顶栏，收起态是与「首页」小卡、头像同行的一枚 32dp 小搜索卡**（2026-12-09，versionCode 501，用户裁决「收进顶栏那一行、变成 32dp 小搜索卡」）：
   477 起的整行搜索（48dp、圆角 12dp、`Gray100` 底）挂在列表**外面**，内容上抬时它纹丝不动 —— 每次找入口都要先滑回顶部。
   现在折叠量由手势位移 **1:1** 驱动：上滑先由搜索行吃掉位移（`onPreScroll`）、收完列表才滚；下滑反过来，
   列表先回到顶、剩下的位移才把搜索行放回来（`onPostScroll`）；甩动走同一条路。行程 = 这一行真实占的高度
   （10dp 顶距 + 48dp 卡高 = **58dp**）。搜索行内容跟着底边一起上移、被容器裁切并按进度淡出；
   同时顶栏那一行里长出小搜索卡：宽度与不透明度都跟进度走，吃满「首页」小卡与头像之间的空位（两侧各 8dp），
   32dp 高 / `FloatCardShape` 9dp / `CardShadowLevel.Subtle` / 蓝 `TintChip` + 13sp 占位（与搜索页那枚搜索卡同构）。
   落点靠 `PageHeaderCards` 新增的可选 `center` 槽（吃标题卡与右侧动作之间的空位；空槽量出来 0×0，
   其余 25 处顶栏不变）。折叠进度只在 `Modifier.layout {}` / `graphicsLayer {}` 里读，滚动时**零重组**。
   口径见 `ui-design.md` §3「滚动驱动的折叠」与 §4 / §4.1；首页结构见 `features-design.md` §9。
   验收：`:app:compileDebugKotlin` 与 `assembleDebug` 通过、`:app:testDebugUnitTest` **1739 / 0 / 1**、
   `check-i18n --min-coverage 100` 通过；无 Rust 改动；未新增钉子（`HomeStructureTest` / `PageHeaderUnificationTest` 原样通过）。
   **真机已验**（用户 2026-12-09 两版：第 1 版小卡只按内容宽、右侧留白带 → 补 `fillMaxWidth` 后第 2 版填满空位；
   debug 包 `2.1.2-20261209-0012`）。**未验**：深色、英文界面、TalkBack。

⑦ **主界面「仓库」Tab 的搜索行随内容上抬收进顶栏，过程中同一组节点连续形变到与「仓库」标题卡平齐**（2026-12-09，versionCode 502，用户裁决「要形变动画，不要两枚卡换班」）：
   搜索卡与「语言」入口原本是标题下面那一行浮层小卡（14dp 边距、6dp 卡距），内容上抬时纹丝不动。
   现在内容上抬时它先吃掉这段位移（1:1，`onPreScroll` 上滑先收、收完列表才滚；`onPostScroll` 下滑列表先回顶、
   剩下位移才放回来），**同一组节点**一路收进顶栏：只按进度插值四个量 —— 搜索卡左边距（14dp → 标题卡右缘 + 8dp）、
   右边距（14dp → 12dp）、两卡卡距（6dp → 8dp）、纵向位置（顶栏下面一行 → 顶栏上边距 8dp，即与标题卡平齐）；
   卡高 32dp / 圆角 9dp / 阴影都不变，所以中途任何一帧都是一张完整的卡，没有两枚半透明卡叠在一起的段。
   行程 = 顶栏实测高度（48dp）+ 6dp 顶距 − 8dp 上边距 = **46dp**；进度只在量阶段读（自绘 `Layout`），滚动时**零重组**。
   与首页 501 的差别：首页是「整行淡出 + `center` 槽里的小卡淡入」两枚卡；这里展开态那一行比 `center` 槽宽
   （塞进槽里会把标题卡挤走），所以整行**不占槽**、画在顶栏之上，收起态的左边距按 `PageHeaderCards` 新增的可选
   `onTitleWidth`（量标题卡时回调实测宽度，默认空实现，其余 25 处顶栏不变）算；顶栏画在搜索行**之上** ——
   搜索卡是斜着收进去的，中途从标题卡底下穿过才读作「收进顶栏」，盖住标题则读作「卡片乱飞」。
   顶栏因此由列表容器 `ProfileRepositories` 的新 `header` 槽来画（`MyReposTab` 把 `PageHeaderCards` 交给它）；
   个人页那一格没给 `header`（它上面是「← 用户名」那一行，没有可收进去的空位），行程为 0，与以前逐像素相同。
   口径见 `ui-design.md` §3「形变还是两枚卡交叉淡入」与 §4 / §4.1。
   验收：`:app:compileDebugKotlin` 与 `assembleDebug` 通过、`:app:testDebugUnitTest` **1739 / 0 / 1**、
   `check-i18n --min-coverage 100` 通过；无 Rust 改动；未新增钉子（`PageHeaderUnificationTest` 原样通过）。
   **真机已验**（用户 2026-12-09 自行安装，debug 包 `2.1.2-20261209-0109`：「符合预期」）。**未验**：深色、英文界面、TalkBack。

⑧ **规格索引补一行**（2026-12-09，versionCode 503）：`features-design.md` 新增 §10「主界面『仓库』Tab」——
   502 的形变口径真源在 `ui-design.md` §3 / §4，那份功能规格里原本连仓库 Tab 本身都没有索引（498 落地时漏了），
   这次一并补上：共用一份列表本体 + 落点开关一行、形变一行并指向真源。只改文档，无源码变化。

⑨ **长按提示气泡改成自适应，并移到根层宿主**（2026-12-09，versionCode 504，用户裁决「根层宿主 / 只做上下翻转 + 横向夹窗口 +
   尺寸不受锚点约束 / 宿主缺失就崩 / 长文案换别的组件」）：
   真机截图（`2.1.2-20261209-0144-f9ac9d7-Beta` / OnePlus PJD110 / Android 16）量出两处错：
   ① 气泡**永远画在锚点正上方**，而消息页顶栏的锚点离页面内容上沿（状态栏内缩那条线）只有 8dp，气泡整段越过去被内容区裁掉，
      只剩底部约 6dp 露出来、**文字一个字看不到**；
   ② 气泡盒子用 `Modifier.size`（默认 `enforceIncoming = true`），被锚点那 34dp 夹住 —— 量出来 148px 的气泡渲染成 129px，
      还因为横向 offset 用的是未夹住的宽度而整体左移 9px（「标记已读」这类 4 字提示会被夹得更狠）。
   现在：气泡由**根层宿主** `BubbleHost` 画（`MainActivity` 里包在 `SideRailHost` 外面，气泡层在内容之后 = 最上层；
   仍不开 `Popup` —— 493 记的两次真机失败仍然算数）；落位抽成三个纯函数 `bubbleSide` / `bubbleX` / `bubbleY`
   （上方放不下翻下方、横向夹进窗口留 8dp、纵向夹回窗口），尺寸自己量且不再继承锚点约束；
   `HintTooltip` 只管手势 + 上报锚点在窗口里的包围盒与所在窗口。
   三条 fail-fast（不静默降级）：没 provide 宿主当场 `error`；锚点不在宿主所在窗口（Dialog / Popup / 另一个 Activity）
   由宿主 `require`；提示比安全区还宽由宿主 `require`（长文案换别的提示组件）。
   钉子：`NotificationHeaderWiringTest` 的「气泡画在本组合里」改成「由根层宿主绘制 + 宿主包在侧轨外面」；
   新增 `:ui-kit` 的 `BubblePlacementTest`（落位纯函数 7 条）。
   **真机两轮**：第一轮（504 首版）确认尺寸与横向居中已修好（2 字气泡 37dp、4 字 60dp，右缘贴边时夹在 8dp 边距上，
   文字完整），但**落位仍在上方** —— 根层能画进状态栏区域，而落位是按整窗算的，顶栏三枚图标的气泡全压在状态栏上。
   第二轮把气泡层的容器改成**安全区**（`WindowInsets.systemBars` 之内）：顶栏只有 8dp → 上方放不下 → 翻到下方。
   验收：`:ui-kit:testDebugUnitTest` **105 / 0 / 0**、`:app:testDebugUnitTest` **1740 / 0 / 1**、`assembleDebug` 通过；无 Rust 改动。
   **未验**：深色、英文界面、TalkBack；图标角标（数字被 `Text` 节点自身的 overflow clip 切掉底横）**本单未动**。

⑩ **消息页筛选重设计：顶栏扩展常驻槽（横轨）+ 三段抽屉**（2026-12-11，versionCode 505，用户裁决「四段合成一个抽屉、砍掉分段控件 / 排序与分组算呈现 / 顶栏加扩展常驻槽 / 轨道列表是预设口径，与抽屉两层 / 溢出横向滚动渐隐 / 只做一版最佳原型」）：
   抽屉原先四段（分类 / 类型 / 视图模式 / 更多）藏在分段控件后面，一屏只看得到一段；现在上段分类、下段参数、呈现（排序 / 分组，选中态走中性强调色）一屏看全，分段控件删除。
   顶栏在筛选图标旁多一枚轨道按钮：点它向左展开列表图标，点某个图标即应用该列表、其余收起；再点按钮才再展开。
   三个列表各自带判定（PR 列表 = `subjectType == "PullRequest"`；订阅通知 = `reason == "subscribed"`；被分派给我的议题 = `reason == "assign" && subjectType == "Issue"`），
   作为**第 0 条轴**接在状态基准之后、抽屉那几条轴之前；分类 / 关注点 / 类型三个计数走同一个判定，类型计数不再套用自己（原先勾了 PR 后其余类型全变 0）。
   应用中的列表按账号持久化，筛选角标算它一维，「重置」不动它。
   真机（360×792dp，4px = 1dp）量出并修掉三处：① 首版图标展开到了轨道按钮**右边**（`Row` 从左往右排，按钮先写就排最左）→ 先写图标列、最后写按钮；
   ② 轨道按钮 ↔ 筛选比同一排其它图标多 8dp（中间槽与右侧动作之间的 `PageHeaderGap`）→ 轨道整体右移这一段，整排 34dp 一格、图标牌之间 12dp；
   ③ 360dp 屏上抽屉内容只有 332dp，「已完成」胶囊掉到第二行 → 分类胶囊按宽度分两档（内容宽 ≥ 350dp 带 18dp 图标牌的紧凑档；更窄去掉图标牌），四类始终一行。
   钉子：新增 `NotificationListTest` 5 条；`NotificationVirtualizedListTest` 的判定字面量改 1 行。
   验收：`:app:compileDebugKotlin` 与 `assembleDebug` 通过、`check-i18n --min-coverage 100` 通过；`:app:testDebugUnitTest` 777 条里 9 条失败，均为 `:translate` 的已知本机噪声（CI 干净构建不受影响）；无 Rust 改动。
   **真机已验**（用户 2026-12-11 自行安装 `2.1.2-20261211-1757-7d9bb8a-Beta`：轨道三种状态、抽屉、长按提示）。**未验**：轨道溢出滚动渐隐、抽屉段内滚动（这台机触发不了）、深色、英文界面、TalkBack。
   按批准稿，「过往 Issue」与「存为视图」入口不在抽屉里（底层存储与已存数据未动），去向待定。规格见 [`docs/specs/prototypes/notif-list-rail.md`](prototypes/notif-list-rail.md)。

⑪ **图标清单同步：删掉已无引用的 `Filled.Bookmark`**（2026-12-11，versionCode 506）：
   505 把「存为视图」入口从抽屉移走，`Filled.Bookmark` 失去最后一个引用，`BranchbaseIconsInventoryTest` 的「名单里的图标没有任何引用」在 CI 上拦住
   （`android` 门禁红；本地当时只跑了消息页那几支钉子，没跑到它）。按钉子给的出路处理：用 `tools/icons/generate.py`（扫 `app` + `:ui-kit` + `:feature-browse` 三处源码）
   重新生成 `BranchbaseIcons.kt`（116 → 115 个），inventory / `expectedNodes` 各删一行、冻结数改 115。生成脚本按名字排序，`Filled.Merge` 的位置随之挪了一段，图标本身逐字不变。
   验收：`BranchbaseIconsInventoryTest` 本地全绿。

⑫ **扩展常驻槽补上「过往 Issue」与「存为待办任务」，并修掉溢出时整条轨道被擦成空白**（2026-12-11，versionCode 507，用户裁决「保存入口放抽屉右上角 / 任务图标是名字首字 / 长按出改名删除 / 过往 Issue 主列表直接列归档、抽屉参数不参与」）：
   轨道从右往左变成三段：预设列表 → 过往 Issue → 待办任务。**待办任务**是一套手动参数的快照（分类 / 关注点 / 类型 / 标签 / 里程碑 / 时间 / 排序），
   沿用旧「保存视图」的键 `notif_views:<账号>`（已存的视图变成任务）；抽屉右上角多一枚书签按钮，点开在抽屉里展开一行命名框（预填当前口径、空名提示、同名覆盖），
   轨道上是名字首字的文字牌，长按出「改名 / 删除」（系统 `AlertDialog` 改名）。**过往 Issue** 是另一套数据源：主列表换成 `NotifArchive` 里 Issue / PR 的条目（按时间倒序，
   行上只有「打开」与「恢复未读」），`matchesList` 对它恒真、抽屉的分类与参数不参与，空态是「没有过往 Issue」。
   轨道上那一枚的名字沿用 `label_past_issues`，中文由「过往讨论」改成「过往 Issue」（与 `tools/i18n/strings.tsv` 里那一行一致；这个键现在只有轨道在用，没有另加新键）。
   **真机复验时发现并修掉的 bug**：轨道一展开图标闪一下就没了、整条空白（按钮其实一直是展开态）。用户录屏逐帧：第 95–96 帧五枚都在，
   第 97 帧起内容宽度超过可见区、滚动开始，3 帧内被擦光 —— 505 那版只有三枚、360dp 上正好放得下，**溢出渐隐第一次真正生效**。
   两处写反：① 渐隐写在 `horizontalScroll` **里面**，它量到的是内容宽度（170dp）而不是可见区（124dp），渐隐贴在内容两端；
   ② 两端渐变的端点色也写反了 —— `DstIn` 是把整层乘上源 alpha、矩形之外取渐变的**端点色**，该保留的那一侧端点透明，整层都被擦掉。
   修法：渐隐移到滚动外面、端点色写正（与 `SideRail` 的竖向渐隐逐字同一套写法）。
   钉子：新增 `NotifListRailFadeTest` 3 条（渐隐在滚动外面 / 两端端点色 / 与侧轨同一套）；`NotificationListTest` +1 条；`ImeInsetsTest` 的输入框清单加 `NotificationScreen.kt`（归系统 `AlertDialog`）；
   `Filled.Bookmark` 重新被引用，图标生成文件与清单回到 116 个。
   验收：全量 `:app:testDebugUnitTest` **1749 / 0 / 1**（汇总里那 9 条失败是 `:translate` 模块 12-07 的旧报告，不在本次运行内）、`check-i18n --min-coverage 100` 通过、`assembleDebug` 通过；无 Rust 改动。
   **真机已验**（debug 包 `2.1.2-20261211-1955-f5cdede`，360×792dp，4px = 1dp）：展开后五枚图标全部画出、停在最右、左端 32dp 渐隐，滚到最左任务牌完整而右端渐隐；
   各槽命中区 136px = **34dp 一格**（轨道按钮 ↔ 筛选仍是 34dp）；应用任务后只剩任务牌、筛选角标 2 → 3，再点取消角标回 2；长按出菜单；改名弹窗预填并全选、改名后牌上的首字跟着变；删除后轨道回到四枚预设；
   过往 Issue 应用后主列表换成归档数据源（本账号无归档 → 空态），再点取消回到普通列表。
   **未验**：过往 Issue 的行（点行进详情 / 行内恢复未读 —— 这台机的账号没有归档的 Issue / PR，只验到空态）、深色、英文界面、TalkBack。
   规格见 [`docs/specs/prototypes/notif-list-rail.md`](prototypes/notif-list-rail.md)。

⑬ **消息权威源 M1：引擎侧响应头透出与条件请求（`nativeGetJsonWithMeta`）**（2026-12-11，versionCode 508，用户裁决「按推荐方案做、从 M1 开始 / 先规格后落地 / 插件不接触凭据 / 官方 API 指 GitHub API」）：
   起因：2026-12-11 走查发现 `MessageGuardian` 的「唯一入口」只对 `/notifications` 成立 —— 预览、评审富化、安全告警、工作流 run 解析四条旁路各自直连引擎，
   401 自愈 / 过期兜底 / 统一日志只在主列表那一路成立。用户定下路线：消息源集成为一个模块（逻辑层）、取数实现经**端口注入**（`modules-design.md` §0 第 3 条不改）、
   重试集中、GitHub 官方 API 的字段与能力按需暴露。本单只做**引擎侧地基**（规格 M1）。
   现状的两个硬伤：`get_json` 只带 body、**响应头全丢**；`!status.is_success()` 把 **304 折成 `HTTP_304` 错误** —— 条件请求、限流退避（`retry-after` / `x-ratelimit-*`）、
   能力发现（`x-oauth-scopes`）三件事都做不了。
   新增导出 `nativeGetJsonWithMeta(host, token, path, options)`（`options` 是 JSON，以后加字段不动 JNI 签名），返回固定信封 `{status, body, headers, code, message}`：
   2xx 与 **304** 无错误码（304 = 正常结局、零 body），4xx / 5xx 带 `HTTP_<status>` 与旧文案，传输层失败 `status = null` / `NETWORK`；
   响应头走**十个头的白名单**（名小写、缺失不出现），错误 body 截到 8 KiB。**老导出（`nativeGetJson` / `nativeGetJsonAccept` / `nativeOauthScopes`）签名与行为一个字节未改，本单不改任何调用点。**
   Kotlin：`:core-json` 新增 `HttpMetaResult` / `parseHttpMetaEnvelope` / `httpMetaOf` / `metaOptionsJson`（解析单一真源）；`RustBridge.getJsonWithMeta(...)`
   老 `.so` 缺符号 → `null`（调用方回退 `getJson`），2xx 记 `ApiEvidence`。
   Room：`search_cache` 3 → 4，`MIGRATION_3_4` 加 `etag` / `lastModified` 两列（可空、**不清库**）—— 校验值的读写口径在 M5 接上，本单只加 schema。
   规格先行：[`docs/specs/messages-module-design.md`](messages-module-design.md)（模块边界 / 六个注入端口 / L1 能力 id 表 / 重试口径 / M1–M7 批次表 / 能力字段 / 插件面只留形状约束）
   + [`docs/specs/github-api-ports.md`](github-api-ports.md)（引擎现状 / JNI 契约 / 字段表 / 304 语义 / 字段级暴露清单）。
   钉子：`core/src/api/meta.rs` 单测 11 条；`HttpMetaEnvelopeTest` 11 条；`CacheIoSourceTest` 新增「3 到 4 迁移加条件请求的两列」1 条并把版本断言抬到 4；
   panic 边界（`jni_panic_boundary`）与 JNI 签名（`JniSignatureTest`）两支源码扫描钉子自动覆盖新导出。
   验收：`cargo check --all-targets` 通过、`cargo test --lib api::meta` **11 / 0**、`cargo test --test jni_panic_boundary` **3 / 0**、clippy 新代码零告警；
   `:core-json:testDebugUnitTest` **25 / 0**；`:app:testDebugUnitTest` 定向五支 **42 / 0**；`assembleDebug` 通过。
   **未验**：真机（本机不能编 `.so`，304 / 响应头 / 限流头的实际取值要装 CI 的 beta 包）。`cargo test` 全量有 40 条 `git::tests` 失败，
   在干净 HEAD worktree 上同样 44 通过 / 40 失败（libgit2 在本机 proot 下 `rename lockfile` 失败），与本单无关。
   规格里留了一条待裁决：手动刷新撞限流时是否尊重 `Retry-After`（不发请求、直接告知约 N 秒后再试）。

⑭ **消息权威源 M2：`:messages` 模块骨架 —— 六个注入端口 + 壳装配，不搬代码**（2026-12-11，versionCode 509）：
   本单只建骨架（搬代码是 M3），`:app` **行为零变化**。规格是唯一真源：[`docs/specs/messages-module-design.md`](messages-module-design.md) §1 / §2 / §5 / §8。
   ① 模块与依赖：`settings.gradle.kts` 加 `include(":messages")` + 注释（职责 / 依赖方向 / 移除步骤，与既有九个模块同格式）；`messages/build.gradle.kts`
   用 `alias(libs.plugins.android.library)`（AGP 9 内置 Kotlin，不挂 compose 编译器插件）、`namespace = "com.branchbase.messages"`、compileSdk 36 / minSdk 24 与 `:core-json` 对齐、
   依赖 `:core-json`、单测补 junit + 真实 `org.json`（android.jar 里的 `org.json` 在 JVM 单测是空壳）；`.gitignore` 加 `/messages/build/`。包名 `com.branchbase.messages`，与 `:app` 的 `com.branchbase.ui.notification` 不 split。
   ② 端口：规格 §2 的六个接口原样落地 —— `MessageHttp`（`HttpResult` / 十个头的 `HttpHeaders` / `Conditional`；**304 是正常结局**）+ `MessageRemoteWrites`（与读分开，将来 L2 按读 / 写授权）+
   `MessageCache`（`fresh` / `stale` / `put` / `touch` / `delete`）+ `MessageSession`（`accountKey` / `host` / `token` / `renew(seenToken)` / `scopes()`）+ `MessagePrefs` + `MessageEnv`；
   `source/MessageSources.kt` 只持有六个端口、**没有任何业务方法** —— 不预先发明没有调用方的 API（434 造了 5 个接口、466 整组删的教训）。
   ③ 壳装配 `app/src/main/java/com/branchbase/messages/MessageShell.kt`（文件名与模块不同名，避免同包同名生成重复 facade —— B2b / 445 踩过）：网络读写接引擎桥接（读走 M1 的新导出，
   老 `.so` 缺符号时回退老导出，那一路**拿不到任何响应头**）、缓存接 Room + 进程内 L1、会话接账号表 + 按账号单飞续期、偏好接 `notif_state`、环境接系统时钟 / 「预加载」开关 / `消息守护` 日志锚点。
   **不接任何页面、不改任何现有调用点。**
   ④ 顺带修 M1 留下的红灯：M1 落在 `:core-json` 的 `HttpMetaEnvelope.kt` 有 4 处裸 `optString`，被 `:app` 的 `JsonNullConventionTest`「全仓 0 处裸 `optString`」扫描抓住
   （508 只跑过定向五支，没暴露）。改成 `optNonNullString`：三个有 `isNull` 守卫的字段结果逐字相同；`headers` 里若真出现 JSON `null`，从字面量 `"null"` 变成空串（引擎不会发 null 头值）。
   ⑤ 钉子：`:messages` 新增 `MessagePortsTest` 4 条（304 是正常结局 / 缺失的头是 `null` / 默认值 / 装配点原样持有六个端口）与 `MessageModuleBoundaryTest` 3 条
   （模块源码不出现实现符号 —— 按字面量命中，注释也算；不 import Android / Compose / 壳的包；扫描根非空）。
   ⑥ 验收：`:messages:testDebugUnitTest` **7 / 0**；`:core-json:testDebugUnitTest` **25 / 0**（与 M1 同数）；`:app:testDebugUnitTest` 全量 **1750 / 0 / 1**
   （508 时是 1750 / **1** / 1，红的就是 ④ 那条；`app/src/test` 与 508 逐字节相同）；`assembleDebug` 通过。
   **是否改变模块 ABI**：新增模块，**无既有 ABI 变化**；端口签名是规格 §2 的草案，M3 / M4 按真实调用收敛。
   ⑦ 已知缺口（不是本单引入）：壳的缓存适配目前只能回 body —— `CacheEntry.storedAtMs` 取读取时刻、`etag` / `lastModified` 恒为 `null`、`touch` 靠「读旧 body 再写回」续期
   （缓存管理器不外露 `createdAt` 与两列校验值，读写口径留给 M5）；写操作适配**不带批量间隔**（串行 + 120ms 是模块的限流保护，M4 接）；`notif_state` 的一次性迁移仍在壳里、仍是调用方的事。
   **未验**：真机（本单无行为变化，不涉及）。规格里仍留一条待裁决：手动刷新撞限流时是否尊重 `Retry-After`。

⑮ **消息权威源 M3：搬逻辑层 —— 守护 / 快照 / 模型 / 本地状态 / 富化 / 预览进 `:messages`，IO 改端口注入**（2026-12-12，versionCode 510）：
   规格是唯一真源：[`docs/specs/messages-module-design.md`](messages-module-design.md) §1 / §2 / §5 / §8。`object` → `class`，进程级状态（单飞 / 窗口 / 快照 / 本地状态 / 富化缓存）全部变成 `MessageSources` 的**实例字段**，壳在 `Application` 只建一份。
   ① 搬进模块的：守护（`source/MessageSources.kt`：开关 → 窗口 / 单飞 → 取数（401 按账号单飞续期后重试一次）→ 写快照 → 网络成功时预取预览 → 每轮一行日志；硬参数 `DEDUPE_WINDOW_MS = 45s` /
   `FAIL_BACKOFF_MS = 5s` / `PREVIEW_LIMIT = 8` / 预览并发 2 / 富化批间 150ms·200ms 原样带走）、快照（`state/MessageSnapshot.kt`：2 分钟 TTL、预览封顶 200、版本号防旧结果覆盖）、
   本地状态（`state/NotifLocalState.kt`：已读 / 已丢弃 / 归档，`Context` → `MessagePrefs` 端口）、模型（`model/*`：原始字段 + 解析 + `notifListPath` + CI 折叠 + 跳转目标 + 安全详情解析）、
   评审富化（`review/*`：`NotifPrMetaStore` 的内存缓存**按 `accountKey` 分桶** —— 原来不带账号维度、靠调用方记得 `clear()`，thread id 跨账号会撞）、内容预览（`preview/*`）。
   ② 用户 2026-12-12 裁决三条（开工前问的）：**展示类型不进模块** —— `Notification` 的 `icon` / `tint` / `reasonColor` / `reasonLabelRes` 换成模块内枚举 key
   （`NotifIcon` / `NotifTint` / `NotifReason`），壳在 `NotificationPresentation.kt` 一处穷尽 `when` 映射成 `ImageVector` / `TintRole` / `R.string`，
   页面读法走**扩展属性**所以一个字没改；`:messages` 仍只依赖 `:core-json` + 协程，`MessageModuleBoundaryTest` 不动（规格 §1「无 Compose」与 §8 风险 1 的口径统一到前者）；
   **六个带 `@StringRes` 的 UI 枚举与 `matchesFocus` / `matchesList` 留壳**（M6 改 key 后再搬）；**首页两路搜索的策略搬进模块、取数由壳注入**（第七个端口 `MessageSearch`，
   首页那两路另给一份 `PageCache.TYPE_HOME` 的缓存端口实例 —— 5 分钟 TTL，与通知的 2 分钟不同）。
   ③ 壳薄封装（都换了文件名，避免同包同名生成重复 facade）：`MessageGuardianFacade.kt` / `NotifSnapshotFacade.kt` / `NotifStateFacade.kt` / `NotifReviewFacade.kt` /
   `NotificationPreviewFacade.kt`。页面调用点零改动，只有两处限定名跟着嵌套类型走：`MessageGuardian.Source.NETWORK` → `FetchSource.NETWORK`（嵌套类型没法在薄封装里原名转出）。
   ④ 键与落库口径一个字没改：列表 `notifications:<path>`、预览 `notifications:preview:<url>`（模块 `MessageKeys` 是唯一真源，壳的 `MessageShellWiringTest` 与 `PageCache.notificationKey` 对拍）、
   `notif_read_order` / `notif_read_ids` / `notif_archive` / `notif_discarded`（`SettingsKeys.NOTIF_DISCARDED` 逐字对拍）。**更正上一单的一处说法**：`NotifFilterStore`
   （筛选 / 待办任务）落的是 `branchbase` 而不是 `notif_state`，而且它的 `State` / `SavedTask` 依赖留在壳里的六个 UI 枚举 —— 按「只搬零耦合部分」**留在壳里**（`NotifFilterStore.kt`），M6 与枚举一起搬。
   ⑤ 钉子：随代码搬进 `:messages` —— `MessageGuardianTest`（23 → **31**：`refreshFirstScreen` 的窗口 / 快照 / force / 开关 / done·已读覆盖现在能在纯 JVM 里驱动）、`NotificationModelsTest` 7、
   `NotificationCiFoldTest` 17、`NotificationReviewStateTest` 24、`NotificationPreviewLoaderTest` 23、`NotificationWorkflowDeepLinkTest` 18；新增 `NotifLocalStateTest` 7（键名 / 保序淘汰 / done 不降级）、
   `MessageSnapshotTest` 4（版本号 / 预览封顶）、`NotifPrMetaStoreTest` 5（账号分桶 / TTL / 退避）、`MessageKeysTest` 2。壳留：新增 `NotificationPresentationTest` 5（每个 key 都有资源 / 图标 / 主题角色）、
   `MessageShellWiringTest` 6（键对拍 / 类型 / 单例最早建 / 薄封装都接在单例上）、`NotificationUnreadRowCountTest` 5（`unreadRowCount` 留在壳里）；`JsonNullConventionTest` / `RegexHoistTest` /
   `LogAnchorsTest` 的扫描根加 `../messages`（否则搬进去的解析代码与 `消息守护` tag 就是盲区），`ThemeContrastTest` / `CacheIoSourceTest` / `PrefsSplitTest` 的路径跟着搬。
   ⑥ 验收：`:messages:testDebugUnitTest` **145 / 0 / 0**（M2 是 7）；`:core-json` **25 / 0**（不变）；`:app:testDebugUnitTest` 全量 **1650 / 0 / 0 / 1**
   （509 是 1750 / 0 / 0 / 1：**搬走 111 条** —— 守护 23 + 折叠 17 + 富化 24 + 预览 23 + run 配对 18 + 模型 6，**新增 11 条** —— 展示映射 5 + 壳接线 6）；`assembleDebug` 通过；
   `check-i18n.py --root . --min-coverage 100` 通过（3 条提示都是既有的库模块声明）。
   **是否改变模块 ABI：是** —— 壳里的 `object` 换成模块的 `class`（跨模块读不到 `internal` → 纯函数钉子随代码搬进模块）；`Source` / `Fetched` / `Gate` 三个嵌套类型成模块顶层声明
   （`FetchSource` / `Fetched` / `Gate`）；`MessageSources` 多一个 `search` 端口参数；`NotifPrMetaStore` 的方法多一个 `accountKey` 首参。
   ⑦ 行为差异（都写出来，不装作零变化）：消息列表 / 预览的 GET 现在走 M1 的新导出 `RustBridge.getJsonWithMeta`（老 `.so` 缺符号时回退老导出）；预览的日志从 `GitHubAPI` tag 并到 `消息守护`；
   薄封装签名里保留的 `host` / `token` 参数不再被使用（凭据由会话端口按**调用时刻**提供，401 续期后的新令牌立刻生效）；首页两路搜索走独立的 `TYPE_HOME` 缓存端口实例。
   ⑧ 已知缺口（不是本单引入）：壳的缓存适配仍只能回 body（`storedAtMs` 取读取时刻、`etag` / `lastModified` 恒为 `null`、`touch` 靠「读旧 body 再写回」）；写操作适配不带批量间隔（M4）；
   `notif_state` 的一次性迁移仍在壳里（首页首屏那一路进模块前调一次，页面那一路照旧）；规格 §4 的「手动刷新撞限流是否尊重 `Retry-After`」**已裁决（2026-12-12，用户）：尊重** —— M5 落地。
   **未验**：真机（本机不能编 `.so`；本单不改策略口径，但取数链路换成了新导出，真机行为要靠 CI 的 beta 包验）。

⑯ **消息权威源 M4：旁路与写操作收口 —— 安全告警 / run 解析 / 四种写操作进 `:messages`，六类数据源统一走 `消息守护`**（2026-12-12，versionCode 511）：
   规格是唯一真源：[`docs/specs/messages-module-design.md`](messages-module-design.md) §1 / §2 / §3 / §5 / §8。
   ① 搬进模块的三路：`security/SecurityAlertSource.kt`（先直出缓存（含过期）再回源；键仍由页面给 `PageCache.profileKey(login, "security:<path>")`、
   落库类型仍是通知那一档 2 分钟；回源失败不覆盖旧缓存）、`workflow/WorkflowRunResolver.kt`（请求一字未改 `GET /repos/{o}/{r}/actions/runs?branch=…&per_page=50`、
   分支 URL 编码，配对不上返回 null 绝不猜编号；原先没有缓存键，不新造）、`mutation/NotifMutations.kt`（串行 + 120ms 间隔 `NOTIF_BULK_GAP_MS`、
   成功后删首屏列表缓存键并让快照失效、每轮一行日志）。解析与配对判据 M3 已在 `model/` 里，没有重复搬。
   ② 401 自愈抽成 `source/RequestRenewal.kt` 的**一份**实现（按账号单飞续期 → 重试一次；续回来还是同一枚令牌不重试），守护的 `fetchCore` 与两路旁路共用 ——
   冷启动无条件续期撞 401 时，安全告警不再静默回退骨架、run 解析不再静默退回工作流列表。写操作**不走**这条（规格 §4「写操作不重试」）。
   ③ 写端口按真实调用收敛：`MessageRemoteWrites` 的 `markRead` / `markDone` / `mute` 由 `List<String>` 改成单条 `String` ——
   串行与间隔是模块的限流保护，批量还要逐条知道谁失败了。失败口径逐条照搬：单条路径第一个失败即停并回 `false`；
   批量路径单条失败不影响后续并回报失败的 id（页面只回滚它们）。**行为差异（写出来，不装作零变化）**：单条路径（折叠行会打散成组内 N 条）
   现在也有 120ms 间隔；单条静音成功后仍不做失效、批量静音全部成功时仍失效（沿用搬动前的口径）。
   ④ 页面只留状态机：`NotificationScreen` 的乐观更新 / 回滚（`bulkRollbackTargets` / `rollingBackRows` / `BulkOp` / `bulkSeq` / `exitSelection`）与
   `SecurityAlertScreen` 的 `detail` / `loading` 两态都没动；`ui/notification/` 与 `:messages` 里不再出现 `RustBridge.`（含注释）。
   ⑤ 壳薄封装（都换文件名，避免同包同名生成重复 facade）：`SecurityAlertFacade.kt` / `WorkflowRunFacade.kt` / `NotifMutationFacade.kt`；
   页面的 `BulkOp` 在薄封装里映射成模块的 `NotifMutation`（模块不认壳的类型）。
   ⑥ 钉子：新增 `:app` 的 `MessageEngineBoundaryTest` 3 条（消息模块与 `ui/notification/` 里不许出现 `RustBridge.`，壳桥接文件 `MessageShell.kt` 除外；按字面量命中，注释也算）；
   `:messages` 新增 `SecurityAlertSourceTest` 7 / `WorkflowRunResolverTest` 6 / `NotifMutationsTest` 11；改 3 条旧钉子 ——
   `NotificationFailureStateTest` 的「已读失效不再删没人读的键」改成扫模块（页面不再自己删键）、`NotificationUndoAndMarkAllTest` 的 mark-all-read 改成钉薄封装、
   `MessageShellWiringTest` 补三个薄封装都接在单例上。
   ⑦ 验收：`:messages:testDebugUnitTest` **169 / 0 / 0 / 0**（M3 是 145，+24）；`:app:testDebugUnitTest` 全量 **1653 / 0 / 0 / 1**
   （M3 是 1650，+3；**没有测试随代码搬走** —— 搬的是页面里的取数段与写调用，原先没有对应的单测）；`assembleDebug` 通过；
   `check-i18n.py --root . --min-coverage 100` 通过（3 条提示都是既有的库模块声明）。
   **是否改变模块 ABI：是** —— `MessageRemoteWrites` 三个方法收敛成单条；`MessageSources` 多三个实例字段 `security` / `workflow` / `mutations`；
   新增模块顶层 `NOTIF_BULK_GAP_MS` 与 `NotifMutation` 枚举。
   ⑧ 已知缺口（不是本单引入）：壳的缓存适配仍只能回 body（`storedAtMs` 取读取时刻、`etag` / `lastModified` 恒为 `null`、`touch` 靠「读旧 body 再写回」）；
   `notif_state` 的一次性迁移仍在壳里；限流退避 / 304 策略 / 按 key 单飞仍是 M5 的事。
   **未验**：真机（本机不能编 `.so`；安全告警与 run 解析现在走 M1 的新导出）。

⑰ **消息权威源 M5：重试强化 + 能力字段 —— 限流退避 / 有限重试 / 304 条件请求 / 按 key 单飞 / 轮询间隔 / `MessageCapabilities`**（2026-12-12，versionCode 512）：
   规格是唯一真源：[`docs/specs/messages-module-design.md`](messages-module-design.md) §4 / §5 / §6 / §8。
   开工前问过一条待裁决（§4 的 403/429 退避其余口径）—— 用户 2026-12-12 裁决「**照建议口径，全读路退避**」。
   ① **限流退避**（403 / 429）：等待时长 `Retry-After` 优先，否则 `x-ratelimit-reset − now`，钳在 `[5s, 15min]`，两个头都没有时默认 60s；
   窗口**按账号全局一个**，退避期内列表 / 首页两路搜索 / 预览 / 富化 / 安全告警 / run 解析都不发请求（写操作不受它挡）。首页一路只读缓存，结局 `SKIPPED_BACKOFF`。
   **403 要有证据才当限流**（带 `Retry-After` 或剩余配额为 0）—— 裸 403 是「没权限」，进能力层，否则一次「这个仓库你没权限」会把整个账号退避 15 分钟。
   手动刷新（消息页下拉 / 首页「重试」）撞退避：一个请求都不发、不静默给旧数据，结局带剩余秒数，页面提示「被限流，约 N 秒后再试」（新字符串 `error_messages_rate_limited`，中英各一条）。
   ② **有限重试**：只有**幂等 GET** 在 5xx / 传输层失败后最多再试两次（1s、3s + 抖动）；401 仍只走「单飞续期 → 重试一次」；GraphQL 是 POST 不重试；
   写操作不重试 —— `mutation/NotifMutations.kt` 连 `ReadPolicy` / `requestWithRenew` / `SingleFlight` 的符号都不引用（扫源码钉住）。
   ③ **304 条件请求**：条件头取缓存条目的 `etag` / `lastModified`（两个都没有就不带）；命中 304 是正常结局 —— 零 body、`touch` 续期、结局 `NOT_MODIFIED`（authoritative）；
   304 但缓存行已被淘汰 → 当 miss 无条件重取一次。壳侧把 M1 只加了 schema 的两列接上读写口径：`SearchCacheManager.put` 带两列写、`entry` 带两列与 `createdAt` 读（L2 命中回填 L1 时一并带上）、
   `touch` 只推 `createdAt` / `expireAt`（body 与校验值一个字不动，`SearchCacheDao` 因此多一个 UPDATE）；`MessageShell.RoomCache` 不再靠「读旧 body 再写回」续期。
   消息页的 `GET /notifications → 200` 日志改成按结局分派：304 单记一行 `→ 304（n 条，未变）`，不写成 200。
   ④ **按 key 单飞**（`source/SingleFlight.kt`）：同一路径 / 查询串 / 预览缓存键 / GraphQL 查询的并发请求合并成一次；页面级的 `previewRequested` 集合搬进模块（按账号），
   首页预取与页面预取共用一份（手动刷新与网络跃迁时清空，失败过的预览可以再试）。
   ⑤ **轮询间隔**：成功窗口 = `max(45s, X-Poll-Interval)`，上限 5 分钟；手动刷新（force）不受它约束。
   ⑥ **能力字段** `MessageCapabilities`（§6）+ `capability/CapabilityTracker.kt`：按账号缓存；**连续两次** 403 / 404 才降级并退避 10 分钟，窗口过去放一次探测、成功即恢复（不永久拉黑）；
   401 续期后全部重取；`x-oauth-scopes` 见过时按 scope 表推（实测 2xx 优先于响应头）；`scopesKnown = false` 时按 `true` 试探。调用方在模块内部（读策略发请求前查 `allows`），
   降级时如实落 `FAILED` 并带上那次的状态码；对外快照目前没有壳侧调用方（页面降级留 M6），所以**没有造壳薄封装**。
   ⑦ 每轮日志补上规格 §4 早就要求的两段：`限流 <remaining>/<reset>` 与 `request-id`（没有就都不写），退避时带「约 N 秒后再试」。
   ⑧ 钉子：`:messages` 的 `MessageGuardianTest` 31 → **43**（规格里叫 `MessageSourcesTest`，按仓库里的实际文件加：限流退避 / 钳制 / 手动刷新撞限流 / 退避期只读缓存 /
   304 续期 / 304 无缓存行重取 / 校验值写回 / 只重试两次 / 轮询间隔与上限 / 同路径单飞 / 能力降级与恢复 / scope 表）；「写不重试」钉在 `NotifMutationsTest` 11 → **13**；
   `:app` 改 2 条（`NotificationFailureStateTest` 的结局判定与限流提示）、新增 4 条（`MessageShellWiringTest` 两份实例共用策略 / 缓存端口三件套、`SearchCacheManagerTest` 校验值两层往返 / `touch` 只推窗口）。
   ⑨ 验收：`:messages:testDebugUnitTest` **183 / 0 / 0 / 0**（M4 是 169，+14）；`:app:testDebugUnitTest` **1657 / 0 / 0 / 1**（M4 是 1653，+4）；
   `assembleDebug` 通过；`check-i18n.py --root . --min-coverage 100` 通过（3 条提示都是既有的库模块声明）。
   **是否改变模块 ABI：是** —— `FetchSource` 多 `NOT_MODIFIED` / `SKIPPED_BACKOFF`；`Fetched` 多 `retryAfterSec` / `headers`；
   `MessageSources` 多一个带默认值的构造参数 `policy: ReadPolicy`（壳让消息与首页两路共用一份）与 `capabilities()`；`gateOf` 多一个带默认值的 `successWindowMs`；
   `preview/prefetchPreviews` 与 `review/fetchPrMeta` / `fetchThreadScans` 由收 `MessageHttp` 改成收 `ReadPolicy`；`SecurityAlertSource` / `WorkflowRunResolver` 多一个带默认值的 `policy`；
   新增顶层 `ReadPolicy` / `ReadOutcome` / `SkipReason` / `SingleFlight`（内部）/ `MessageCapabilities` / `CapabilitySource` / `Capability` / `CapabilityTracker`。壳的薄封装与页面调用点签名一个没改，只多了 `MessageGuardian.backoffRemainingSec()`。
   ⑩ 已知缺口 / 未验：**未验真机**（本机不能编 `.so`：响应头 / 304 / 限流退避的真机行为只能靠 CI 的 beta 包）；老 `.so` 回退老导出那一路拿不到任何响应头，
   限流退避 / 304 / 能力发现在那一路上都不成立（已知能力差）；`notif_state` 的一次性迁移仍在壳里；`NotifFilterStore` 仍在壳里（M6）；`MessageCapabilities` 的页面级降级留 M6。

⑱ **消息权威源 M6：UI 搬入 —— 三件页面 / 六个 UI 枚举 / `NotifFilterStore` 进 `:messages`，161 个键分「114 独占 / 47 共享」**（2026-12-12，versionCode 513）：
   规格是唯一真源：[`docs/specs/messages-module-design.md`](messages-module-design.md) §1 / §5 / §8。
   开工前问过三条待裁决 —— 用户 2026-12-12 裁决：① 加 Compose 依赖整单搬完；② 字符串按 B5c 口径分「独占 / 共享」；③ `NotifFilterStore` 随枚举搬、落在壳新增的第二个 `MessagePrefs` 实例。
   ① **页面搬入**：`NotificationScreen`（3,466 行）/ `NotificationPanel`（860）/ `NotifListRail`（341）搬进 `ui/`，页面上的乐观更新 / 回滚状态机、三个加载入口、多选态一起搬；
   模块第一次带 Compose（`kotlin.compose` 插件 + BOM + material3 + `:theme-api` + `:ui-kit` + coil-compose），依据 `modules-design.md` §0 第 1 条「同一能力的界面、状态、逻辑、数据在同一个模块」。
   三个加载入口的**调用路径**由壳薄封装改指向模块 L1（`sources.fetch(path, key, force, staleOnFailure)` + `sources.cache.stale(key)`），**策略一个字没动**。壳留页面薄封装 `NotificationScreenShell.kt`，`MainScreen` 的调用点零改动。
   ② **壳只提供它才知道的东西**：`NotifPageHost`（页面级返回键 / 重新可见 / 系统通知横幅 / 两行日志，每个方法一个调用方）、`MessageSources`、筛选任务那份 `MessagePrefs`、
   显示模式 `layout` / `onLayout`（`NotifLayoutRuntime` 留壳：消息页与「设置 → 通知」两个入口共享）、悬浮栏让位高度 `barReserved`。列表容器由壳的 `BranchbaseLazyColumn` 换成裸 `LazyColumn`，尾部留白按同一条规则算（栏可见时至少「栏高 + 16dp」）。
   ③ **字符串**：三件页面 + 六个枚举一共 161 个键，逐键按 B5c 判据分 —— **114 独占**成对搬进 `messages/src/main/res/values{,-en}/strings.xml`（模块读自己的 `R`）；
   **47 共享**（`:app` 其它页面还在用同一句，含经壳映射渲染的原因标签 11 / 显示模式 8 / 相对时间 4）只出 key，由壳 `ui/notification/NotifTextShell.kt` 一处穷尽映射。
   模块读文案的唯一入口是 `notifText(key, …)` / `notifTextPlural(…)` / 回调里的 `strings.resolve(context, key, …)`。
   ④ **六个 UI 枚举与 `NotifFilterStore`**：枚举改成带文案 key 后搬进 `model/NotifFilters.kt`（`matchesFocus` / `matchesAnyFocus` / `matchesList` 同搬）；
   图标 / 语义色 / 原因 / 类型短名 / 相对时间的映射搬进 `ui/NotifPresentation.kt`（模型层仍只出 key，不依赖 `:ui-kit` / `:theme-api`）；
   `NotifFilterStore` 搬进 `state/`、收 `MessagePrefs` 端口，键 `notif_filters:<账号>` / `notif_views:<账号>` 一个字没改。
   ⑤ **两处适配**（都不改行为）：`toast` 不再过壳的 `engineErrorText`（本页所有调用点传的都是已解析的文案，那一层恒为原样透出）；
   相对时间的月 / 日由 `java.time` 改 `java.util.Calendar`（模块没开 core library desugaring，`java.time` 在 minSdk 24 上不可用）。
   ⑥ **钉子**：`:app` 新增 `NotifTextShellTest` 6 条（key → 非 0 且互不重复资源、中英值不同、复数键、独占键不归壳、原因标签）/ `NotifStringsWiringTest` 4 条（根组合 provide / 薄封装接线 / 模块不碰壳的 `R` / 筛选任务端口）；
   `:messages` 新增 `NotifOwnedTextTest` 3 / `NotifPresentationTest` 11 / `NotifFilterStoreTest` 6，边界钉子按目录分层（`ui/` 之外仍禁 Android API / Compose）3 → 4；随代码搬 65 条纯函数断言（跨模块读不到 `internal`）；
   `:app` 侧 11 个源码扫描钉子改路径或字面量，`ThemeConvergenceTest` / `BranchbaseIconsInventoryTest` 扫描根加 `../messages`，`baseline-prof.txt` 两条规则改类名。
   ⑦ **验收**：`:messages:testDebugUnitTest` **269 / 0 / 0 / 0**（M5 是 183，+86：搬入 65 + 新增 21）；`:app:testDebugUnitTest` **1592 / 0 / 0 / 1**（M5 是 1657，−65：搬走的纯函数断言）；
   `assembleDebug` 通过；`check-i18n.py --root . --min-coverage 100` 通过（4 条提示都是既有的库模块声明）。
   **是否改变模块 ABI：是** —— 模块第一次带 Compose 与 `res`；新增 `NotifKey` / `NotifOwnedKey` / `NotifTextKey` / `NotifPluralKey` / `NotifStrings` / `LocalNotifStrings` / `notifText` / `NotifPageHost` /
   六个筛选枚举 / `NotifFilterStore` 与三件页面的全部符号。壳侧新增 `NotificationScreenShell.kt` / `NotifTextShell.kt` / `NotifLayoutRuntime.kt`，`MessageShell` 多 `filterPrefs(context)`，`NotifWrites.bulk` 随页面搬走（零调用方，已删）。
   ⑧ 已知缺口 / 未验：**未验真机**（M1–M6 全部）；搬完后五个壳薄封装零调用方（`NotifStateFacade` / `NotifReviewFacade` / `NotifMutationFacade` / `NotificationPreviewFacade` / `WorkflowRunFacade`），
   本批按交接单「搬完后壳只留这些」保留，建议下一单按 466 的教训整组删；`notif_state` 的一次性迁移仍在壳里；页面级的能力降级（`MessageCapabilities`）仍无调用方。

⑲ **消息权威源 M6 后清理：删掉五个零调用方的壳薄封装**（2026-12-12，versionCode 514）：
   规格是唯一真源：[`docs/specs/messages-module-design.md`](messages-module-design.md) §8「M6 落地时补的口径」第 5 条（514 整组删）。
   ① **删了哪五个**：`ui/notification/` 下的 `NotifStateFacade.kt`（`NotifReadStore` / `NotifDiscard` / `NotifArchive`）、
   `NotifReviewFacade.kt`（`NotifPrMetaStore` / `fetchPrMeta` / `fetchThreadScans`）、`NotifMutationFacade.kt`（`NotifWrites` 四个方法）、
   `NotificationPreviewFacade.kt`（`prefetchPreviews`）、`WorkflowRunFacade.kt`（`resolveWorkflowRunId`）。
   M6 页面搬进模块后这五个在 `:app` 主源集**零调用方**（`NotifDiscard` 唯一一处命中是 `SettingsKeys.kt` 的注释，不是调用）；
   依据是 434 造 5 个接口、466 整组删的教训 —— 不留没有调用方的转手层。
   ② **壳里还剩什么**：首页 / 底栏 / 安全告警页 / 网络跃迁仍在用的 `MessageGuardianFacade` / `NotifSnapshotFacade` / `SecurityAlertFacade`，
   以及 `NotifPrefs` / `SystemNotificationPermission` / `SecurityAlertScreen` / `NotificationScreenShell` / `NotifTextShell` / `NotifLayoutRuntime`。
   键名与落库口径一个都没动，**模块侧一个字没改**（页面本来就直接调 `MessageSources`）。
   ③ **钉子**：`MessageShellWiringTest` 的「薄封装都接到单例上而不是各自持状态」删掉扫四个已删文件的 6 条断言
   （state 3 / review 1 / workflow 1 / mutation 1），保留 `MessageGuardianFacade` 4 / `NotifSnapshotFacade` 1 / `SecurityAlertFacade` 1 ——
   用户 2026-12-12 裁决「只删不补」（剩余三个薄封装本来就在这条钉子里）。「已丢弃的键名与设置里的常量是同一个字面量」那条直接用模块的 `NotifDiscard`，未动；
   `NotificationPreviewFacade` 没有钉子扫它；`MessageEngineBoundaryTest`（扫整个目录 + 目录非空）不受影响。
   ④ **注释同步**（源码扫描钉子按字面量命中 KDoc，过期的清单会骗下一个人）：`MessageShell.kt` 的 KDoc 三处薄封装清单、
   `NotificationUndoAndMarkAllTest` 的历史注、`messages/build.gradle.kts` 文件头（用户裁决一并改）、规格 §1 表格与 §8 风险 4 的「壳薄封装补当前账号」。
   ⑤ **验收**：`:app:testDebugUnitTest` **1592 / 0 / 0 / 1**（条数不变 —— 删的是用例内的断言，不是用例）；`:messages:testDebugUnitTest` **269 / 0 / 0 / 0**；
   `assembleDebug` 通过；`check-i18n.py --root . --min-coverage 100` 通过（4 条提示都是既有的库模块声明）；EN 门禁。
   **是否改变模块 ABI：否** —— 只删壳里的零调用方薄封装，模块的公开符号一个没动。
   ⑥ 已知缺口 / 未验：**未验真机**（M1–M6 全部，本单无行为变化）；M7 插件面等 `.local-plan/BACKLOG.md` task-8 的宿主模型拍板后才另开规格。

⑳ **代码页「在当前目录新建」：在本地工作树里建文件 / 文件夹，空文件夹不上传并在提交时提示**（2026-12-12，versionCode 515）：
   用户 2026-12-12 三条裁决：**入口取顶栏最右**（草图框了两处）/ **落本地、提交走当前分支** / **空文件夹默认不上传并提示**；之后又给了一张弹窗参考图（名字 + 底部两枚动作）与一条入口形态裁决（套浮层小卡）。
   ① **入口**：代码页顶栏右缘一枚与返回卡**同一套浮层小卡**（`FloatingCardButton` 32dp / `FloatCardShape` 9dp / `CardShadowLevel.Subtle` / 18dp 图标），
   走 `PageHeaderCards` 的 `actions` 槽。只在代码页出现（顶栏是跨 Tab 的，宿主按 `page == RepoPage.Code` 门控）；本地没有克隆时**不画** ——
   判定只看 `.git` 在不在（一次 stat），不读 `repo_status`（侧栏与合并页各自已经在读它）。
   第一版是 22dp 裸图标，真机截图「太靠边」→ 用户裁决加浮层与包裹框；这偏离 [`ui-design.md`](ui-design.md) §4「右侧动作不进卡」，已在那张表里记为唯一例外。
   ② **为什么落本地**：git 不纳管「一个文件都没有」的目录，远端 contents API 只能建文件，「新建文件夹」在远端无从谈起。
   本地工作树两样都能建，之后走既有的「提交 → 推送」，落在**当前分支**（`commit_repo` 整树加入索引，本单未改）。
   代码页列的是远端目录，所以新建的条目要推送之后才出现在列表里。
   ③ **空文件夹不上传、提交时提示**：`emptyFoldersIn` 整树扫「一个文件都没有」的目录 —— 只报**最外层**（`a/b` 都空时只报 `a`：在它里面任何一处放文件，整条路径都会跟着上传）、
   `.git` 不算、读不到的目录不猜成空、软链接指回上级按「有内容」处理（防绕圈）。`StageCommitScreen` 的本地仓库档新增 `repoDir`，按「提交」前显示复数提示与名字（最多列 5 个）；
   只建了空文件夹时工作区是「干净」的，此时「提交」出口说这句而不是「没有可提交的内容」（仓库页 Toast / 文件页反馈条）。三个本地提交入口（仓库页 / 文件页 / 设置 → 本地仓库）都传了目录。
   ④ **弹窗**：标题「新建」+ 一条底线输入框 + 底部「取消 / 文件 / 文件夹」—— 填完名字点哪枚就建哪种；第一版的分段选择 + 单独「创建」按参考图砍掉。键盘「完成」只收键盘（两枚动作没有默认那一枚，不替用户猜）。
   ⑤ **校验**：名字只收单层（拒空、`.`、`..`、含 `/` `\` 或 NUL）；同名已存在**不覆盖**；目录不许跑出仓库根；本地没有当前目录 / 没有克隆 / 文件系统拒绝都如实失败。
   ⑥ **钉子**：新增 `LocalEntryCreateTest` 16 条（名字规整 / 建文件与文件夹 / 不覆盖 / 不越界 / 空文件夹扫描只报最外层 / 入口按 Tab 门控 / 入口与返回卡同形 /
   三个本地提交入口都传 `repoDir` / 只建了空文件夹时提交出口说清原因）；`RepoTopBarTest` 改为钉「顶栏 = 返回卡 + 标题卡 + 代码页新建入口（`actions` 槽）」；
   `ImeInsetsTest` 的输入框文件清单 +1（系统 `AlertDialog`）。
   ⑦ **验收**：`:app:testDebugUnitTest` **1607 / 0 / 0 / 1**；`assembleDebug` 通过；`check-i18n.py --min-coverage 100` 通过；无 Rust 改动。
   **真机已验**（用户 2026-12-12 三版截图：入口位置、弹窗、入口套卡后）：包 `com.branchbase.beta` 2.1.2-20261212-1442（versionCode 514 的 debug 包，本地 `assembleDebug`）· 设备 OnePlus PJD110 / Android 16。
   **未验**：新建之后「提交 → 推送」的整条链路没有在真机上跑过（只验了入口与弹窗的版式）；英文界面 / TalkBack / 深色。

㉑ **消息页图标角标：中心压在牌的角上，不再往牌里缩**（2026-12-12，versionCode 516）：
   原先 `NotifIconBadge` 的偏移写死 `(22 − 14) / 2 = 4dp`（注释也是这个算式）—— 它把角标往牌里缩了 3dp：
   角标压住图标右上角的滑块，同色的滑块从角标左下露一截，与角标连成一枚「对话气泡」（用户 2026-12-12 真机截图）。
   改为 `TopEnd` 对齐后往外挪**角标自己的半径**（`badgeSize / 2`），角标中心才落在牌的角上；角标大小不变（14dp）。
   钉子：`NotificationHeaderWiringTest` 新增「角标中心压在牌的角上_不许往牌里缩」（按角标半径外挪、且不许再写死 `4.dp`）。
   真机已验（versionCode 515 的 debug 包 `com.branchbase.beta` 2.1.2-20261212-1651，PJD110 / Android 16）。

㉒ **圆形计数徽标的数字不再被裁**（2026-12-12，versionCode 517）：
   用户 2026-12-12 指出「角标那个数字内部被裁切」。真机复现：角标里的 `3` 缺了底弧、`2` 缺了底横（`1` 底是平的，看不出来）。
   根因：`RoundCountBadge` 的 `Text` 只传了 `fontSize`（9~11sp），行高却继承 `LocalTextStyle`（Material3 `bodyLarge` 的 24sp）——
   行盒比 14~18dp 的徽标高，被父盒夹到徽标高度之后，数字的下半截落在文字自己的布局盒之外被裁掉；墨迹居中的偏移只挪位置，裁切线跟着走。
   改为 `lineHeight = TextUnit.Unspecified`（行高交回字体自己的度量）+ `wrapContentSize(Alignment.Center, unbounded = true)`
   （文字按自然尺寸量、在徽标里居中），徽标大小仍由 `size` 说了算。三处共用（筛选角标 / 标题未读徽标 / 底栏角标）一起修好。
   钉子：`RoundCountBadgeTest` 新增「文字按自然尺寸量_不被徽标的小盒子夹住」；既有钉子「数字按墨迹居中」的字面量同步。
   真机已验（versionCode 515 的 debug 包 2.1.2-20261212-1709，PJD110 / Android 16：`3` 底弧完整且居中、`2` 底横回来了）。

㉓ **丢弃同步到 GitHub：撤销窗口结束后标记为 done**（2026-12-12，versionCode 518）：
   用户 2026-12-12 反馈「丢弃后刷新又出现」并裁决「丢弃时同步在 GitHub 标记为 done」。原先丢弃只写本地 `notif_discarded`，远端不知情。
   GitHub 没有「永久隐藏」接口，能表达「别再让我看见它」的只有 `DELETE /notifications/threads/{id}`（= done，移出收件箱），且不可逆 ——
   所以远端写**排队到 5 秒撤销窗口结束才发**（`pendingRemoteDone`；撤销把这批从队列里撤掉），不在丢弃当下写；
   已在「已完成」里的（归档 state = done）不再排队。写失败不回滚本地隐藏、不重试，只提示「GitHub 未标记为完成，本机已隐藏」。
   新增 `NotifOwnedKey.ERROR_DISCARD_SYNC_FAILED`（中英各一条，`check-i18n.py --min-coverage 100` 通过）；面板里「丢弃」的说明同步。
   钉子：`NotificationUndoAndMarkAllTest` 新增「丢弃的远端写只在撤销窗口结束后发」；`NotifOwnedTextTest` 的独占键计数 114 → 115。
   **未验**：真机上「左滑丢弃 → 5 秒后远端 done」的整条链路没有跑过（只验了编译、单测与安装）。
   本地过滤为何挡不住刷新后复现，按代码读不出来（丢弃集合在四个分类里都参与过滤），远端 done 之后 GitHub 不再返回这条。

㉔ **筛选角标改报当前筛选下的结果条数**（2026-12-12，versionCode 519）：
   用户 2026-12-12 反馈「角标数字对不上」：原先报的是**生效的筛选维度数**（分类不是「未读」算一维、类型 / 排序 / 分组各算一维），
   与列表里看到的条数无关。现在报 `listRows.size`（屏幕上这几行，含搜索词），与列表同一个口径；
   只有筛选生效（至少一维非默认）时才显示 —— 默认视图下它就是未读数，与标题徽标、「已读」角标重复；
   筛选生效但一条不剩时显示 0（角标同时说明「筛选在生效」）。计数按**行**（折叠行算一条），与未读数、批量操作的报数一致。
   `NotifActionRow` / `TopBar` 的 `activeDims: Int` 换成 `filterActive: Boolean` + `resultCount: Int`。
   钉子：`NotificationHeaderWiringTest` 的「角标计数为 0 时不画」改为「筛选角标报结果条数_没有筛选生效时不画」（含「不许退回维度数」）。
   真机已验（versionCode 515 的 debug 包 2.1.2-20261212-1729，PJD110 / Android 16：列表 1 张卡 → 角标 1）。

### 2.1.0

`v2.1.0` 正式版：把 v2.0.2 之后（**470–496**）的 beta 线收束为正式版（`build-release.yml` 按 `versionName`
生成 tag `v2.1.0`）。

① **发版准备**（2026-12-08，versionCode 497）：`versionName` 2.0.2 → **2.1.0**、`versionCode` 496 → 497；
   只改版本与文档，**无 Kotlin / Rust 源码变化**。抬次版本是用户 2026-12-08 的裁决（「按 2.1.0 发」）——
   v2.0.2 正式版已在 12-06 发布且是 Latest，不能用同一个 tag 再发一次。
   正式版 APK 由 release 流水线在 CI 上用 release 签名构建；发布页为完整双语 + 8 附件
   （release / debug / dev / test / perfBeta APK、release / beta 两个签名指纹、源码包）。
   本版内容范围：470–496 —— 冷启动四项与搜索预填（474–476）、首页重设计落地（477）、消息守护模块 `MessageGuardian`（478–479）、
   三段式侧边工作栏从设计到重设计再到返回键优先级修复（480–485）、组件页 M3 化与风格 skill / 色板收口（486–488）、
   `TintRole` 对比度钉子（489）、侧轨圆角镜像与「更多」浮层（490–492）、消息页顶栏 / 代码页路径条 / 仓库页顶栏（493–495）、
   落地页重设计与 Pages 部署等待（496）。逐条见下文 `### 2.0.2` 的 ②–㉘ 与 §三 470–496。

② **仓库列表搬到主 Tab + 「默认行为管理」加落点开关**（2026-12-08，versionCode 498）：
   个人页「仓库」Tab 的列表（搜索浮层卡 + 语言筛选抽屉 + 仓库卡）搬到主底栏，新增「仓库」Tab（首页 / 仓库 / 消息）；
   列表本体 `ProfileRepositories` 由个人页与主界面（新增 `ui/profile/MyReposTab.kt`）**共用**，数据仍是**当前登录账号**的
   `/user/repos`，缓存键与个人页同一份（`profile:<login>:repos`），两边切换不多打请求。
   「设置 → 默认行为管理」新增开关「主 Tab 显示仓库列表」，默认**开**；关掉 = 恢复原状（主底栏两格、列表回个人页）。
   两处底栏读同一份运行时状态 `ReposTabRuntime`（`ui/settings/SettingsKeys.kt`，键 `repos_on_main_tab`），
   在设置里改完退回立刻生效；首页「我的工作 · 我的仓库」与个人页概览的「仓库」统计卡按开关决定落点。
   `docs/specs/modules-design.md` §0.1 从「方向已定，未落地」改为已落地（长期方向仍是本体抽模块 + 可选落点模块）。
   验收：`:app` 单测 **1734 / 0 / 1**、`check-i18n --min-coverage 100` 通过、`assembleDebug` 通过；无 Rust 改动；
   **真机已验**（用户 2026-12-08 自行安装：仓库 Tab 页、开关开 / 关、深色）。英文界面 / TalkBack 未验。

### 2.0.2

`v2.0.2` 正式版：把 v2.0.1 之后（**425–469**）的 beta 线收束为正式版（`build-release.yml` 按 `versionName`
生成 tag `v2.0.2`）。

① **发版准备**（2026-12-06，versionCode 469）：`versionName` 2.0.1 → 2.0.2、`versionCode` 468 → 469；
   只改版本与文档，**无 Kotlin / Rust 源码变化**。正式版 APK 由 release 流水线在 CI 上用 release 签名构建；
   发布页为完整双语 + 8 附件（release / debug / dev / test / perfBeta APK、release / beta 两个签名指纹、源码包）。
   本版内容范围：425–468 —— B1–B7 模块化收口（`:theme-api` / `:ui-kit` / `:feature-browse` 抽取、包名收敛、
   `:app` 依赖倒置）、底栏全局悬浮统一、正文页鉴权递归闪退修复、Git TLS 初始化三态 + libgit2 原文 + E36 显式回退。
   逐条见下文 `### 2.0.1` 的 ②–㊸ 与 §三 424–468。
   待真机复验：467 的正文页闪退（进仓库详情页含图片的 README 不再崩）、468 的 TLS 日志三态
   （预期 `callback-only` WARN 带 libgit2 原文，旧「HTTPS 可能失败」不再出现）——以 v2.0.2 正式包为准。

② **v2.0.2 正式包真机复验（TLS + 正文页）**（2026-12-06，versionCode 470）：
   正式包 `com.branchbase`（`7b82744`）18:53 日志包（18:40–18:53 共 251 行，**ERROR 0**）：
   启动为 `git TLS 证书初始化完成（CA 存储不可用，改用证书回调校验）` + 一条 WARN 带 libgit2 原文
   `x509 certificate routines::BIO lib`（旧失败两行只存在于升级前历史会话）；HTTPS `git clone` 两次完成
   （`SunsetRNE/Branchbase-Android` / `SunsetRNE/auto-green`）、Git 工作台 / 提交图 / 敏感扫描正常、
   `git push main`（auto-green）**成功**；正文页 README 装载 53,905 B、无 `StackOverflowError`。
   只改文档（NOTES §10.5 / §11.剩余 / 引擎文档 note），**无 Kotlin / Rust 源码变化**。

③ **排单与计划回写**（2026-12-06，versionCode 471）：`PLAN.md` 头与 §二.3 回写到 **471**（含 `v2.0.2`
   发版与 467–470 的落地记录）/ 下一单 **472**，并补记 467–470（正文页递归 / TLS 三态 / 发版 / 真机复验）；同步 `version.properties` 注释。
   冷启动手感四项（深色启动白屏 / 交接帧遮罩 / 首页首帧右移 / 假空态）与「搜索预填」（首页落地的必要条件）
   登记在本地排单 task-12 / task-13（`.local-plan/` 不入库，不占版本号）。
   只改 `PLAN.md` / `VERSION-NOTES.md` / `version.properties`，**无 Kotlin / Rust 源码变化**。

④ **设计原型与核验件收编**（2026-12-06，versionCode 472）：把工作区里长期未跟踪的设计 / 核验材料入库 ——
   `design/{login-onboarding,home-redesign,arch-viz,app-monitor/polish-log.md,app-monitor/polish/}`
   （用户 2026-12-06 决定：截图全量入库；arch-viz 作为「未采用的历史原型」入库）、
   `docs/specs/prototypes/home-redesign.md`、`review/issues-2-4-verification-2026-11-30.md`（70 条核验 + 索引）、
   以及并发会话的 `modules-design.md` / `BUILD-NOTES.md` / `AGENTS.md` / 模块 skill 基线指针；
   `design/README` 与 `review/README` 补索引，`app-monitor-design.md` 状态改为「已落地（427）」。
   `video_breakdown/` 只入库报告与派生图，源视频 / 音频进 `.gitignore`。
   只改文档、原型与索引，**无 Kotlin / Rust 源码变化**。

⑤ **baseline 悬空规则 + 卫生三件**（2026-12-06，versionCode 473）：
   ① 删 `baseline-prof.txt` 里指向已删类 `NavigationBarKt` 的规则，并把 AGP 9.0.0 的实际行为写进
   `BUILD-NOTES` §11.2（通配规则对着实际 class 展开，类不存在静默丢弃，不报错）；
   ② 模块 skill 三条过期口径（模块自己的 `R` / `browseText` 两族键 / 466 已删的 §4.1 接口）；
   ③ `tools/` 三件：`extract.py` 改成按源码所属模块写 res 并按 `namespace` 取 `R`、`strings.tsv`
   删 16 行重复字面量（表原本会让抽取工具 `SystemExit`）、`variants.json` 的 `modules` 补到 9 个库模块、
   `fast-check.sh` 补 3 个有单测的模块；
   ④ 4 处注释 / KDoc + 10 行未使用 import（`Avatar.kt` 的 `Primer` 实际在用，保留）。
   只改文档 / 工具 / 注释，**无业务源码行为变化**。

⑥ **冷启动 A / B**（2026-12-06，versionCode 474）：
   ① **深色冷启动白屏**：新增 `AppNightMode`（API 31+，`UiModeManager.setApplicationNightMode`），
   `BranchbaseApp.onCreate` 按已存档位同步一次、`AppThemeSettings.write` 改档位时再同步一次 ——
   系统在**下一次**冷启动按 `values-night` 解析启动窗口（本次启动的启动窗口在进程起来前已画好，
   改不了；首帧后仍由 `Theme.kt` 的 SideEffect 兜底）。API < 31 无此入口，不做兜底。
   ② **交接帧被品牌名遮罩啃掉中段**：`WelcomeContent` 的品牌名块改为 `progress.name > 0f` 才组合 ——
   58dp 同色 `RevealCover` 不再压在 160dp 交接图标中段（2026-12-05 录屏 193–227 帧的「脸」）。
   新增 `AppNightModeTest` 4 条（三档映射 / 启动同步 / 改档同步 / 交接帧不组合）。
   真机复验（2026-12-06 22:07 录屏，见 `.local-plan/coldstart-20261206-2207/REPORT-474.md`）：
   **A / B 通过**（暗底启动、交接字形完整）；C / D 仍在，由 475 处理。

⑦ **冷启动 C / D + 搜索预填**（2026-12-06，versionCode 475）：
   ① **冷启动欢迎页 → 主界面瞬切**：`PageSwitcher` 新增 `jumpWhen`；`LoginFlow` 认领冷启动判定，
   只在首次 `Idle → LoggedIn` 瞬切（不播「新页从右滑入」）—— 474 录屏帧 118–150 的整屏横移
   （约 150px、约 1 s，左缘露出欢迎页字形 / Branchba / 授权登录）消失；之后登出→登录仍播正常动效。
   ② **首页首帧假空态**：`HomeScreen` 加 `reposLoading` / `eventsLoading`，首轮取数期间走
   `HomeListSkeleton`，不再先写「暂无星标仓库 / 暂无最近活动」再换成内容（同一录屏 118–205 帧）。
   ③ **搜索预填**：`SearchScreen` 接受 `initialQuery` / `initialType`；`MainScreen` 的路由与
   首页「待我审查 / 分配给我」把查询词带进去（`review-requested:@me state:open type:pr` /
   `assignee:@me state:open`），不再落到空白搜索页（issue #3 P1-6）。
   新增 `ColdStartSwitchTest` 3 条；`:app` 全量单测通过。真机复验待 475 beta。

⑧ **475 真机复验后的三处修复**（2026-12-06，versionCode 476）：
   475 的 beta 包真机复验（23:12 录屏）：A / B / **C 首跳瞬切** / **D 首帧骨架** / 搜索预填全部通过，
   同时抓到三处问题，本单修：
   ① **「待我审查」拿到的是 issue 而不是 PR**：预填串自带 `type:pr` 却传 `SearchType.ISSUES`，
   `buildSearchQuery` 又无条件追加 `type:issue`，生效串成了 `type:pr type:issue`；GitHub 取**最后一个**
   `type:` 限定符（真机实测：议题类型下搜 `repo:… type:pr` 仍返回 issue）。现在串里不写类型、
   类型交给 `SearchType.PULLS` 追加；两行入口收成 `reviewSearchEntry()` / `assignedSearchEntry()`，
   由 `HomeSearchEntryTest` 按**生效查询串**钉（不再钉源码字符串）。
   ② **取数失败不再冒充空态**：`loadRepos` / `loadEvents` 记录这一轮有没有拿到可显示的数据，
   没缓存且回源失败时显示「暂时取不到 + 重试」，不再落「暂无星标仓库 / 暂无最近活动」
   （断网时首页曾同时说「网络似乎不通」和「暂无最近活动」）；判定收成纯函数 `homeListStateOf`
   （加载 / 失败 / 空 / 就绪；失败但手里有数据算就绪）。
   ③ **首页搜索条进的是空搜索页**：`SearchViewModel.startNewSession` 清掉上一次的词与「已搜过」、
   选项矩阵回到落盘那份、序号 +1 作废在飞响应；`SearchScreen` 新增 `freshEntry` /
   `onFreshEntryHandled`，`MainScreen` 两个入口标记、搜索页处理完收回；预填不再 `persistOptions()`
   （预填是这一次导航的意图，不该改用户的默认矩阵）。
   新增 `HomeSearchEntryTest` 6 条 + `SearchSessionTest` 2 条，`ColdStartSwitchTest` 三条改为钉新结构。
   不改变模块 ABI。真机复验待 476 beta。

⑨ **首页重设计落地**（2026-12-07，versionCode 477）：按 `docs/specs/prototypes/home-redesign.md` §〇 与
   用户三答（删问候语 / 首屏待处理 3 条 / 本地仓库·工作台拆出来单独成块）重排首页。
   ① **顶栏与搜索**：大标题「首页」28sp Bold + 头像 40dp；搜索改整行 48dp、圆角 12dp、`neutralFill` 底、占位 15sp。
   ② **待处理从计数改条目**：三路（通知 / 待我审查的 PR / 分配给我的议题）合并后按时间倒序取前 3 条
   （22dp 图标牌 + 标题 14sp/19sp 最多两行 + 预览行「为什么找你 · 仓库 · 时间」），其余按路计数收成 44dp
   一行「还有 N 个…」，点它落到那一路的预填搜索 / 消息页。**不新增请求**：通知读 `warmUp` 已填的
   `NotifSnapshot`，待审 / 指派在同一个 `PageCache` JSON 里多解析 `items`（计数与条目同源同 TTL）。
   四态判据从「三个计数」改成「三路条目」（`null` = 这一路没取到；失败但手里有已知条目算就绪）。
   ③ **我的工作三行 + 本机两行**（单独一块，不另起小标题）；「我的仓库」进个人页仓库列表（`ProfileScreen`
   新增 `initialTab`），「本地仓库」进个人页本地仓库子页，「工作台」进常用仓库第一个的 Git 面板。
   ④ **常用仓库改清单行**（owner 12sp + name 15sp SemiBold + 语言色点与星数，整块一张卡）。
   ⑤ **删掉**：问候语（`GreetingRow` + 5 个 `greet_*` 键）与最近活动段；模块里随之零调用方的活动模型 /
   解析 / 行卡与 6 个独占键一起删（**改变了模块 ABI**：少 3 个公开声明 + 6 个键，`todoStateOf` 签名改为三路列表）。
   「进行中」不在「删掉」清单里、保留。骨架 → 内容走 `PlaceholderSwap`（骨架不延迟）。
   钉子：`TodoStateTest` 9 条、`TodoItemsTest` 4 条（模块）、`HomeStructureTest` 3 条、
   `HomeRowsShellWiringTest` / `ColdStartSwitchTest` / `LargeTextLayoutTest` 同步。真机复验待 477 beta。

⑩ **消息守护模块 `MessageGuardian`**（2026-12-07，versionCode 478）：用户提出「消息获取不稳定，得，单开一个守护模块」
   之后的定位与落地。
   **定位**（真机日志 + 代码走读；材料在本机 `.local-plan/MESSAGES-INSTABILITY-2026-12-07.md`）：不是接口时好时坏，
   而是五条成因叠在同一条链路上 ——
   ① **计费网络下首页通知一路永不取数、且无日志**（旧口径 `planPrefetch` 的 `notifications = userOptIn && !metered`，
      而这台设备的默认网络是 **VPN + 计费**；`warmUp` 在读缓存之前就 `return null`，连 L2 里新鲜的缓存都不读）；
   ② **令牌 8 小时过期，数据请求遇 401 不重试**（只有 `/user` 健康检查会自愈；`PageCache.refresh` 把
      `ERROR:HTTP_401…` 收敛成 null 就完了）；
   ③ **每次冷启动无条件续期**（`LoginViewModel.init` → `AccountRenewal.renew`），而 GitHub 在 refresh 之后
      **旧 access token 同时失效** ⇒ 与首页并行取数抢跑，是否命中看时序 —— 天然间歇；
   ④ **失败不吃过期缓存**：首页三路只吃新鲜缓存（消息页相反：先 `cachedFirst` 含过期、再回源），磁盘上有数据也判失败；
   ⑤ **失败被 45s 去重窗口钉住**（窗口记在**发起**时刻），且「策略跳过 / 去重 / 单飞」三种 null 一行日志都没有 ——
      现场只能靠 `/user` 那条 401 反推。
   **用户裁决两条**：守护做成**进程内守护对象**（不新建 Gradle 模块）；计费网络下**首页可见就取**（只受「预加载」开关约束）。
   ① **新增 `ui/notification/MessageGuardian.kt`**（消息首屏取数的唯一入口）：口径 `speculativeAllowed(userOptIn)`；
      窗口 `gateOf`（成功 45s、**失败只退避 5s**，单飞不动）；401 → 按账号单飞续期（账号表里已是另一枚就直接用，
      不再消耗一次性的 refresh token）→ **重试一次**（不无限重试）；回源失败用**过期缓存兜底**（`STALE_FALLBACK`，
      带失败状态码；手动刷新不兜底 —— 与 `force` 是两个独立参数）；九种结局各一行日志
      （tag `消息守护`，登记进 `LOG_ANCHORS`）。`NotificationPrefetcher.kt` 删除（它的 `warmUpAsync` 本就 0 调用方），
      `PrefetchPlan.notifications` 随之删除（不留没人读的字段）。
   ② **接线**：首页通知那一路改走 `refreshFirstScreen`，按 `Source.authoritative` 区分「明确为空」与「没取到」
      （477 的四态判据不变）；首页「重试」传 `force`（否则刚失败 5 秒内点重试只会再读一遍缓存）；
      首页 `PageResumeEffect(sessionJson)` 把会话作为键 —— 续期成功后自动重跑一轮（此前没有这个键，
      冷启动用过期令牌失败的那三路不会自己补回来）；消息页首屏 / 分页 / 「我参与的」三处回源改走 `fetch`
      （同样拿到 401 自愈与统一日志）；`NetworkWatch` 清窗口改调 `MessageGuardian.forgetDedupe()`。
   ③ **钉子**：`MessageGuardianTest` 15 条（口径 / 窗口 / 新鲜缓存零请求 / 401 续期重试 / 只重试一次 /
      续不回来不重试 / 兜底 / 手动刷新不兜底 / 首页重试仍兜底 / 空列表也是明确为空）；
      `NotificationModelsTest` 的四条预取策略用例迁走（口径已变）。`:app` **1655 / 0 / 1**。
   ④ **文档**：新增 [`message-guardian-design.md`](message-guardian-design.md)（登记进 `docs/README.md` §五）；
      `features-design.md` §9、`reachability-design.md` §三 与三份原型里指向已删文件的引用同步更新。
   ⑤ **已知缺口**：首页另两路（待我审查 / 分配给我）仍无 401 自愈与过期兜底 —— 是否把 `fetchWith` 提升成
      通用取数口触及全部取数路径的回归面，**需单独裁决**；消息页失败态 / 过期兜底未真机走查；本机无 NDK，`.so` 未变。
   不改变模块 ABI。真机复验待 478 beta。

⑪ **守护的缺口 + 消息欠账**（2026-12-07，versionCode 479）：478 的两处欠账一次收掉 —— 首页另两路接进守护，
   消息页自身的失败态 / 过期兜底逐项走查。
   **用户裁决三条**：把首页另两路接上与消息一路**同口径**的守护；**不**把 `fetchWith` 提成通用取数口
   （回归面只有这两路，其它取数路径一行都不经过守护）；首页「重试」的兜底口径**三路统一** ——
   通知那一路（478 已上线）force 时仍允许过期兜底，这两路必须一样，不兜底的只有消息页手动刷新。
   ① **首页另两路（待我审查的 PR / 分配给我的议题）接进 `MessageGuardian`**：`IO` 增一个 `search`
      （`RustBridge.searchIssues`），`fetchWith` / `fetchSearchWith` 共用同一个 `fetchCore`
      （新鲜缓存 → 回源 → 401 单飞续期后**重试一次** → 过期缓存兜底），新增对外入口 `fetchSearch`
      （日志 `待办取数 ▸ <查询串> ▸ <结局>`，同一个 tag `消息守护`）。键与 TTL 不变
      （`PageCache.homeKey("review" / "assigned")` + `TYPE_HOME` 5 分钟）；兜底 `staleOnFailure = true` ——
      **与通知那一路一致**：回前台 / 首帧 / 首页「重试」都允许过期兜底（同一个「待处理」块里三路不许两种口径；
      不兜底的只有消息页手动刷新）。
      壳 `HomeScreen.loadSearchTodo` 不再自己调 `PageCache.refresh`；`loadTodoCounts(force)` 把 `force`
      同时给三路（此前只有通知那一路；现在搜索两路在 5 分钟 TTL 内点重试不再只是再读一遍缓存）。
   ② **凭据不全的早退也记一行**：`fetch` / `fetchSearch` / `refreshFirstScreen` 三个入口的
      `host` / `token` 空判定收成 `blankCredentials(host, token)`，早退时各记一行（只说「凭据不全」，
      不记 token 本身）—— 478 的「每一种结局一行日志」在这一点上是破的。
   ③ **消息页失败态 / 过期兜底走查（代码级）四修**：
      · **手动刷新失败一个信号都没有**（列表照旧显示旧数据）—— 规格 §5 写的是「静默给旧数据等于骗人」，
        现在下拉刷新失败给一条提示（`error_messages_load_failed`）；
      · **`GET /notifications → 200` 在缓存命中 / 过期兜底时也照打** —— 把「一个请求都没发」和
        「回源失败、给的是旧数据」都写成成功；现在只在 `NETWORK` / `RETRY_AFTER_RENEW` 时打；
      · **分页失败被当成「没有更早的了」**（`hasMore = false` → footer 消失、且再没有重试入口）——
        现在失败保持 footer（可点，滚回来时自动再试一次），只有真的取到空页才收；
      · **三个加载指示器遇异常不复位**（`refreshing` / `loadingMore` / `participatingLoading`）—— 收进 `finally`。
      另删掉 `invalidateOnRead` 里对 `home:unread` 的失效（478 起已无读取方，死代码）。
   ④ **钉子**：`MessageGuardianTest` 15 → **23** 条（新增搜索那一腿 7 条 + 凭据不全记日志 1 条）；
      新增 `NotificationFailureStateTest` **6** 条（消息页失败态源码钉）与 `HomeTodoGuardianWiringTest` **3** 条
      （壳真的接上守护、键与类型没变、`force` 传下去、兜底口径与通知那一路一致）。`:app` **1672 / 0 / 1**（478 基线 1655 / 0 / 1）。
   ⑤ **文档**：[`message-guardian-design.md`](message-guardian-design.md) §1 / §5 / §6 写清 479 口径、
      §7 新增「首页另两路」、§8 已知缺口（划掉已修的两条）；`features-design.md` §9 与 `docs/README.md` §五 同步。
   ⑥ **实测**：`assembleDebug` 成功（34,678,576 B，badging `versionCode=479`）；`check-i18n.py` 通过；
      perfBeta 本机内存紧张**未跑**（CI Beta 覆盖）。不改变模块 ABI。真机复验待 479 beta。

⑫ **三段式侧边工作栏：设计与规格（代码未落地）**（2026-12-07，versionCode 480）：翻译悬浮球与 Git 工作台贴底抽屉
   都重绘为**三段式侧边工作栏**（① 握柄段 / ② 组件段 / ③ 动作段）。本单**只出设计与规格**，
   不改任何 Kotlin / Rust / 资源 / Gradle。**用户六轮裁决共 27 条**（逐条见规格 §7.1–§7.7）：
   > **【历史记录 · 部分已被 484 取代】** 本条记的是 480 当时的口径。**484 重设计（2026-12-07）**之后：
   > 本体 60→52 dp、格高 52→44 dp、图标 20→16 dp、每格改 28 dp 图标牌；**握柄固定在可用区垂直中线**（取消纵向拖动与 `yFraction`）、
   > 点按改成**逐档退**（① 段「收起」叉删除）；**功能关掉 → 条目置灰 + 原因，不撤声明**（覆盖「关掉本页翻译 / 非 Git 模式 → 整体消失」）；
   > **状态胶囊 → 状态牌**（点按弹浮层）；配色改**功能固定色**、全轨**图标唯一**；② 上区顶对齐 / ③ 下区底对齐。
   > 逐条见规格 **§7.9**；下面正文保留原样，不改写历史。
   ① 第一轮六条：展开态**覆盖**（推挤备选）/ 组件页宽 `max(268 dp, min(360 dp, 屏宽 × 2/3))` /
      **Git 工作台本轮就换载体** / 两个宿主**共用容器**放 `:ui-kit` / Git 动作段 **拉取 · 推送 · 提交 · 更多** / 停靠**默认右**；
   ② 第二轮 16 条：**侧栏挂根层**（组件页遮罩盖住悬浮底栏）/ **「推送」二级展开**（不另开页）/ 「抽屉徽标」进 ① 段状态胶囊 /
      推拉走 A 链路 / **Git 宿主只在本地仓库（Git）模式、页面维度扩到所有仓库页** / 底色用现有角色 / 其余十条；
   ③ 第三轮：**无写权限 → 提示 + 「复刻到自己仓库」补全**（推翻现状 `showGitBubble` 的「无权限整枚球不出现」）；
   ④ 第四轮：**拉取照常 / 本地提交照常 / 推送二次判定 → 确认弹窗默认创建 fork**（修正第三轮「提交也提示」）；
   ⑤ 第五轮：**同一页两个宿主 → 共存 · 注册表合并**；
   ⑥ 第六轮：**fork 后本地 `origin` 自动改指向** / **同名非 fork → 改名弹窗**（预填名称、红色醒目、可用时变绿、确认才创建并推送）。
   **① 规格** [`side-rail-design.md`](side-rail-design.md)：§1 三段式定义 + 动作段准入判据；§2 形态与让位（**§2.6 挂载层 = 根层**）；
      §3 组件声明（注册表不是枚举 / 跨宿主去重 / 缺席不留痕）；§4 十二条交互口径 + 状态机表（**§4.9 侧栏底边在让位线上、
      不许从底栏底下穿过**）；§5 两个宿主的映射（§5.2.1 动作段逐枚口径、§5.2.2 抽屉徽标、**§5.3 无写权限**含推送时序状态机与改名弹窗）；
      §6 落地清单（拆四单 / 模块归属 / 钉子 / `LOG_ANCHORS` / `baseline-prof.txt`）；§7 六轮裁决与留给落地单的问题；§8 已知缺口。
   **② 原型** `design/side-rail/index.html`（153,691 B，单文件、无外部依赖）：两宿主 / **同页双宿主共存** × 6 种页面类型 × 浅深 ×
      四种数据态 × 覆盖 / 推挤 × 左右停靠 × 动效开关 × 大字体三档 × 两种画布 × **提交模式三档** × **写权限多档**
      （可写 / 无写权限 / 已有复刻 / 组织禁用 / 判定失败 / 被拒 403 / 同名非 fork）；组件页 / 子页 / 选中态混合 / 错峰入场 /
      握柄拖动换边 / 命中区调试 / 语义标注；**338 条自动核验全绿**。`design/side-rail/references/` 是第三方 App 的真机参考帧，
      **仅本地参考、不入库**。
   **③ 审计** `review/side-rail-interaction-audit-2026-12-07.md`：两个宿主的现状测绘、15 条不能带进侧栏的做法、
      三段式下的交互建议、落地影响面（钉子 / 契约 / 锚点 / 模块边界 / 动作段改造）；§0.2 登记后续四轮裁决以规格为准。
   **④ 用户看图后追加的四处观感修正**（规格 §7.3.1）：「本页翻译」开关由实心蓝圆改**强调色图标 + 状态点**；
      Git 状态胶囊由竖排改**横排**、再压到**两行以内 ≤ 52 dp**（提交模式徽标收成右上角 6 dp 色点，按 D-t 的蓝 / 紫 / 绿）；
      **② 段不拉伸**（不足一屏不留可滚动空白，③ 段紧随其后）；**② 段滚动提示**（超过一屏时底部渐隐露出半截下一枚）。
      另：**让位线量出来**（侧栏 / 组件页 / 反馈条 / toast 统一 `calc(var(--bar-reserved) + 8px)`，不写死 dp）。
   **⑤ 指针**：`modules-design.md` §1（指针 + 2026-12-06 已定结论的承接表）、`git-mode-design.md` §3.1 指针 /
      §6.1 的 **D-s′** / **D-u′** / **D-o** / §12、`design/README.md`、`review/README.md`、`docs/README.md` §五。
   **⑥ 实测**：无源码改动，**未跑构建与单测**（设计单）。真机未验；动效未逐帧；TalkBack / 大字体 / 深色 / 英文界面未验。
      **留给落地单**：规格 §7.3.2 / §7.4.1 / §7.5.1 / §7.6.1 / §7.7.1 各节的待答（① 段注册顺序、② 段滚动与选中项可见性、
      「更多」分组、「已有自己的复刻」的数据源、提示形态、二次判定时机、同名仓库查询口径与防抖、改名弹窗命名规则等）。

⑬ **三段式侧边工作栏：容器 + 翻译宿主落地**（2026-12-07，versionCode 481）：480 的设计单落到代码的**第一半** ——
   侧栏容器进 `:ui-kit`，`:translate` 升级成带界面的模块并接上翻译宿主，`:app` 新增根层宿主；
   旧的翻译悬浮球 / 工具面板**整块替换**（不是搬）。**Git 宿主换载体在 482**（与本单同批 / 紧接）。
   > **【历史记录 · 部分已被 484 取代】** 本条记的是 481 当时落地的形态。**484（容器重设计）与 485（宿主适配）**会改掉：
   > 版式常量（60 / 20 / 52 dp → 52 / 16 / 44 dp + 28 dp 图标牌）、`railCollapse` / `clampRailHandleY` / `yFraction` 删除、
   > 新增 `railHandleTap` / `RailFixedItem.Status` / 各注册项的 `tone` / `RailDock(side)` / `handleLabel`、
   > 状态胶囊删除、握柄挂 `systemGestureExclusion`、渐隐挂 `verticalScroll` 外层。
   > 逐条见规格 **§7.9 / §6.2.1**；下面正文保留原样，不改写历史。
   ① **契约先行**：规格 §6.2.1 定稿容器公开 API —— 状态机纯函数（`railDepth` / `railBack` / `railCollapse` / `railSelect` /
      `railOpenSub` / `railCloseSheet` / `railAfterDeclarationChange` / `selectedComponentOf` / `railDirection` / `railStageLogName`）、
      注册项（`RailFixedItem.Switch / Capsule` / `RailComponent` / `RailSubPage` / `RailSheetScope` / `RailAction` / `RailMoreEntry` /
      `RailBadge` / `RailContribution`）、合并与槽位纯函数（`mergeRailItems` / `layoutRailActions` / `railComponentsNeedScroll`）、
      `SideRail(...)`（**状态上提；容器零返回键代码、零日志、无 `R`、不 import 任何 `:app` / `:translate` 类型**）。
      九条待答全部落地：能默认的写回 §7.3.2 / §7.4.1 / §7.6.1 / §7.7.1 的「落地单答案」，两条由**用户补充裁决**
      （§7.7 第 20 条：新增最小 Rust 远端能力保留原远端为 `upstream` + 失败回滚；§7.5.1 第 3 条：403 = Rust 稳定码 + 壳侧重查权限），
      落地单默认收在 **§7.8**（12 条）。
   ② **容器**（`:ui-kit` 新包 `com.branchbase.uikit.rail`，6 个文件）：三段版式（本体 60 dp / 图标 20 dp / 格高 52 dp /
      握柄视觉 6×44 dp 命中区 48×56 dp / 组件页宽 `max(268, min(360, 屏宽 × 2/3))` / 状态胶囊两行 ≤ 52 dp、文字不随 fontScale）、
      组件页 + 遮罩（根层自绘、盖住悬浮底栏、**不是 Dialog / Popup**）、② 段不足一屏不拉伸 + 超过一屏才滚 + 边缘渐隐 +
      **选中项自动滚回可见区**、③ 段 4 个动作位（含 pinned 空槽）+ 1 枚宿主级「更多」、错峰入场走
      `ElementMotion.BUBBLE_MS` + `index × STAGGER_MS`（`STAGGER_MS` 第一次有消费者，**只改注释不改数值**）、
      语义 `selectableGroup()` + `Role.Tab`（**Compose 1.10.3 没有 `Role.TabList`**，规格 §4.11 已改）、底色用既有角色
      （浅 `Primer.Gray150` / 深 `Primer.BackgroundSecondary`）。
   ③ **翻译宿主**：`:translate` 依赖升级（Compose + `:ui-kit` + `:theme-api`，方向仍单向）；三组件（数据 / 设置 / 操作）+
      三个条件件（看图 / 代码保护 / 分片进度；`TranslatePageSnapshot` 加 4 个带默认值字段、页面脚本补统计与上报）+
      动作段（「重试」固定槽位 / 「清空本页译文」）+ ① 段「本页翻译」开关；文案经 `TranslateRailText` / `TranslateRailStrings`
      由壳**穷尽 `when`** 映射到 `:app` 的 `R.string`（模块不建 res、不复制文案）；宿主缝 `TranslateBubbleSession`
      **只加带默认值的 `pageKey(owner)`**，既有签名一个字未动；页面活跃由壳侧单独跟踪（保活 Tab 下 `bind` / `unbind` 不随可见性）。
   ④ **根层宿主**（`:app`）：`ui/rail/SideRailHost.kt` 挂根层（**只挂一个** `PageBackHandler(enabled = railDepth(stage) > 0)`、
      组件页打开时正文子树 `hiddenLayerIsolation`、`pageToken` 变化整体收起）、让位值经进程级 `FloatingBarReservedRuntime`
      送到根层再下发一份同名 local（**声明与壳内 `provides` 一个字未动 → `FloatingLayeringTest` / `GlassBackdropTest` 第十三条 /
      `ImeInsetsTest` 三支一支不撞**）、日志锚点 `侧边栏`（`LOG_ANCHORS` 双向）、设置 → 侧边工作栏 → 停靠边；
      `ui/translate/TranslateBubble.kt`（651 行）整块替换为 `TranslateRailHost.kt` + `TranslateRailStrings.kt`。
   ⑤ **钉子**：新增 `SideRailStageTest` / `SideRailRegistryTest`（`:ui-kit`）、`SideRailWiringTest` / `SideRailInsetsTest`（`:app`）、
      `TranslateHostSeamTest`（`:feature-browse`）、`TranslateRailComponentsTest`（`:translate`）；改 `UiTextResourcesTest`（源文件路径）、
      `I18nUiTextTest` / `LargeTextLayoutTest`（登记新文件）、`SettingsSpecTest`（新设置页）、`TranslatePageProtocolTest`（+2 例）；
      `tools/i18n/strings.tsv` 同步（删 6 条陈旧行、补 13 条）。
   ⑥ **走查**：一只只读走查代理审过 481 的全部改动，三处**会崩 / 会错行为**的已修 ——
      `LocalTranslateRailStrings` 的 Provider 必须在段内容调用点**之前**（否则正文页一开翻译就崩）、
      让位值必须与壳内 `provides` **同值**（外层壳 `barVisible` 恒 false 会把它写成 0 → 侧栏从底栏底下穿过去）、
      保活 Tab 切回已翻译页时宿主快照被清空且页面不再上报（`AppBubbleSession` 缓存并重放最后一次快照）；
      另修：设置页改停靠边同进程不生效（`SideRailDockRuntime`）、错峰被下一次重组腰斩、握柄展开 / 收起瞬移、
      不可用项点击可能无事发生、退场期 `onDeclaredMissing` 回头改状态。
   ⑦ **实测**：`:app` **1698 / 0 / 1**（479 基线 1672 / 0 / 1）、`:ui-kit` **92 / 0 / 0**（基线 64）、
      `:translate` **179 条**（9 条中文方法名红测是已知问题）、`:feature-browse` **160 / 0 / 0**；
      `assembleDebug` 成功（**34,780,964 B**，`versionCode=481`，class_defs 26,068、`Lcom/branchbase/*` 7,372）；
      `check-i18n.py --min-coverage 100` / `variants-test.sh` / `variant-matrix.py --check` 通过；
      perfBeta 本机**未跑**（CI Beta 覆盖）。**改变了模块 ABI**（`:ui-kit` 新增 `rail` 包；`:translate` 新增公开 Compose API；
      `:feature-browse` 的 `TranslateBubbleSession` 多一个带默认值的方法）。**真机未验**（根层 `PageBackHandler` 优先级、
      modal 组件页 + tablist 的焦点顺序、`hiddenLayerIsolation` 盖住整棵正文子树、握柄拖动 vs 系统侧滑返回、让位线在真机三壳切换下的稳定性）。

⑭ **三段式侧边工作栏：Git 宿主换载体 + 无写权限补全 + 最小 Rust 远端能力**（2026-12-07，versionCode 482）：480 设计单落代码的**第二半** ——
   > **【历史记录 · 部分已被 484 取代】** 本条记的是 482 当时落地的形态。**485（宿主适配）**会改掉：
   > 门控从「只模式」再改成「`host.page != null && page.active`」（不再要求本地仓库模式，不是本地仓库模式时全部条目**置灰 + `rail_git_mode_off`**，
   > 而不是不出现）；**「工作区只在本地工作区存在时声明」改成恒声明 + `available = localGit.exists`（置灰）**；
   > **状态胶囊（`RailFixedItem.Capsule` / `dotColor`）换成状态牌（`Status`）**；徽标改传 `tone`。逐条见规格 **§7.9 / §5.2**；下面正文保留原样，不改写历史。
   贴底抽屉 `GitWorkbenchSheet.kt`（562 行）整块删除，Git 工作台换成侧栏的四枚组件 + 组件页；门控从「模式 **且** 可写」改成「**只模式**」；
   无写权限从「整枚球不出现」改成「提示 + 复刻补全」。**本单改了 core → `.so` 只能 CI 交叉编译，真机验收一律装 CI 的 beta 包。**
   ① **宿主接线**：`GitRailHost`（页面经 `LocalGitRailHost` 上报上下文）+ `GitRailContribution`（三段声明 + 根层提示条 + 弹窗）；
      一条侧栏两个宿主共存（注册表合并，翻译在前、Git 在后）；侧栏身份 token **带仓库**（`$owner/$repo|…`，换仓库整体收起）；
      深链接（设置 → 本地仓库的「进入」）**等「工作区」组件真的声明出来再开**（首帧 `localGit` 未加载，当帧开会被声明收敛立刻收掉）且只武装一次；
      决策 / 登录类全屏页不在场（§4.13）；上报**只在上下文摘要变了时才写 state**（回调走非 state 的最新上下文，避免根层重组循环）。
   ② **② 段四枚的声明规则**：提交图 / 引用树 = 仓库级（所有仓库页都声明）；文件历史只在有 `filePath` 的页面；工作区只在本地工作区存在时。
      `GitPanelContent` 签名一字未动，`panelViewAreaHeight` 按组件页实测高度重算；`GitPanelStage` 降级为兼容映射（`panelDepth` / `panelBack` /
      `panelDirection` 保留给旧调用点）；两档拖动取消。
   ③ **③ 段四枚**：拉取 / 推送走 A 链路（`LocalRepoPushPull.kt` 共用运行器：任务中心 `TaskKind.PULL` / `PUSH` + `nff` → Fork 决策页 + 上游引导；
      仓库页新增 `RepoRoute.ForkDecision` / `UpstreamSetup`）；「提交」只触发 `outletFlow.pending = GitOutlet.Commit`（后果弹窗 → `StageCommitScreen`）；
      「推送」长按 / 无障碍自定义动作展开二级（set-upstream / `reset --hard origin` / 合并远端分支 / 加深历史，仍是入口）；分叉态两枚都不静默置灰；
      「刷新」进「更多」（§7.8 第 13 条：胶囊的点击已被提交模式切换占用）。
   ④ **无写权限**（§5.3）：侧栏仍出现、拉取照常、本地提交照常不弹提示；推送走「二次判定（现查 `GET /repos/{o}/{r}` → `canPush`，
      判定对象是**本地 `origin` 指向的仓库**，不是页面仓库）→ 确认弹窗（默认创建 fork / 已有复刻变体 / 组织禁用不弹框只给原因 /
      判定失败不弹框给重试 / `LIST_ONLY` 不弹创建框）→ 同名四态（`GET /repos/{login}/{name}` 保留响应体）→ 改名弹窗（预填、红色、可用变绿、
      确认按钮只在可用时可点、输入时 450 ms 防抖查 + 确认时再查一次、命名规则对齐 GitHub）→ `createFork` → `gitPushToFork` → 反馈按 upstream 结局如实写」；
      403 = Rust 稳定码 `REMOTE_DENIED` + 壳侧重查权限，确认无写权限才进同一弹窗；**取消 / 离开页面 / 换页都会取消在途流程**（`job.cancel()` +
      `cancelled` 闸门在 `createFork` 与 `pushToFork` 之前）；其它写出口统一「提示 + 复刻 / 打开我的复刻」。
   ⑤ **Rust（core）**：`push_to_fork(dir, fork_url, branch, token) -> Result<String>` —— 原远端**只在 `upstream` 不存在时创建**
      （已存在且指向别处绝不动它）、`origin`（含 `pushurl`）改指向复刻、推送成功后设上游、**任何失败都回滚 `origin`**
      （原本没有 origin 时删掉加的那一个；原本存在但没有 url 的 origin 配置绝不删）；**设上游失败不回滚**（推送已进复刻，返回 `upstream_set=failed`）；
      返回 `FORKPUSH upstream=<created|same|conflict|none> upstream_set=<ok|failed>`。`push_set_upstream` 一字未改。
      新增稳定码 `REMOTE_DENIED`（403 与 401 / 凭据失效分开，排在 NFF 判定之前；`is_remote_denied` 收紧上下文词）。新增 JNI `nativeGitPushToFork`
      （形参个数未变，`JniSignatureTest` 绿）；`EngineError.kt` / `core-json` 加码与中英文案。
   ⑥ **走查与修复（两轮）**：第一轮找出 8 条 🔴 —— 取消不会停掉在途协程（仍会建 fork / 改 `origin` / 推送）、`upstream` 已存在且指向别处被静默覆盖、
      `set_upstream` 失败也回滚 `origin` 并报失败、反馈文案无条件声称「已保留为 upstream」、`railToken` 不含仓库、深链接武装永不复位、
      决策页被判成 Present、「取消 = 什么都没发生」是假绿 —— 全部已修并补钉子。第二轮复审确认这些都落地，又找出 1 条新的 🔴
      （`SideEffect` 重报 → 根层重组 / 可能帧帧循环）、离页不取消在途流程、`none` 结局文案在 2/3 情形下不实 —— 也已修
      （`report()` 只在摘要变时写 state、回调走最新上下文；`pushFlow.pageToken` 身份比对；`none` 文案改成三种情况都成立的说法）。
   ⑦ **实测**：`:app` **1707 / 0 / 1**（481 基线 1698 / 0 / 1）；`assembleDebug` 成功（**34,844,736 B**，`versionCode=482`，
      class_defs 26,212、`Lcom/branchbase/*` 7,542）；`cargo check --all-targets` 绿（**`cargo test` 本机跑不了** ——
      `git2::Repository::init` 在本机 tmpfs 上失败，基线 HEAD 同样失败；`push_to_fork` 的 4 条集成测试由 CI 验）；
      `check-i18n --min-coverage 100` / `variants-test.sh` / `variant-matrix.py --check` 通过；perfBeta 本机**未跑完**（R8 阶段 20 分钟超时，CI Beta 覆盖）。
      **真机未验**（`gitPushToFork` 的回滚与 `upstream` 保留、403 的真实错误文本形状、重组循环、268–360 dp 组件页里四档视图在英文界面、TalkBack 下长按 / 自定义动作）。

⑮ **482 的 CI 红：`push_to_fork` 回滚会抹掉「没有 url 的 origin 配置」**（2026-12-07，versionCode 483）：482 推送后 CI 的 rust 门禁红了
   （`cargo test` **163 通过 / 1 失败**：`git::tests::push_to_fork_never_deletes_an_origin_that_had_no_url`）—— 正是本机跑不了、只能由 CI 验的那一类。
   ① **根因**：libgit2 对**没有 url** 的远端配置 `find_remote("origin")` 查不到（配置里只有 `remote.origin.fetch` 之类的键），
      `OriginBefore::read` 因此判成「原本没有 origin」→ 失败回滚走 `remote_delete("origin")`，把用户原有的 `remote.origin.*` 配置**整节抹掉**。
   ② **修法**：`OriginBefore::read` 再问一次配置里有没有 `remote.origin.*` 这一节（有就算「原本有」）；回滚时若原本有配置但没有 url，
      **只把这一趟加的 `remote.origin.url` 键去掉**（`Config::remove`），别的键原样留着，**绝不 `remote_delete`**。
   ③ **钉子**：该单测的断言改成按**配置节**断言（`remote.origin.fetch` 必须在、`remote.origin.url` 必须不在）——
      原来那条 `find_remote("origin").is_ok()` 的前提在这个 libgit2 版本下本就不成立。
   ④ **实测**：`cargo check --all-targets` 绿；clippy 我的文件零告警（`api/web.rs:227` 的 `needless_borrow` 是基线既有、CI 的 clippy 不阻塞）；
      `cargo test` 本机跑不了（`Repository::init` 在本机 tmpfs 上失败）→ 由 CI 验。Kotlin 侧零改动。

⑯ **侧轨重设计：两区 + 居中握柄 + 图标牌 + 功能固定色**（2026-12-07，versionCode 484）：用户看过 481 / 482 的真机截图后判「**这是设计上的失败**」，
   给了七条裁决（规格 **§7.9**）。本单改**容器**（`:ui-kit` 的 `com.branchbase.uikit.rail`）+ 两个宿主的**声明**；组件页内容留给 485。
   ① **版式砍小**（§2.5）：本体 60 → **52 dp**、格高 52 → **40 dp**（44 是首版取值；真机自验发现双宿主同页 8 格时第 8 枚整枚掉出可视区，
      改 40 后露出上半截落在渐隐里；命中区仍是整格 52×40）、图标 20 → **16 dp**；
      每格是一枚 **28 dp 图标牌**（圆角 9 dp，与 `TintChip` 同一套规则：`tone.color()` × 12% 底 + 填充色字形；选中 24% 底 + 1.5 dp 同色描边；
      置灰 = `Gray200` / `Gray500`）。
   ② **两区 + 居中握柄**（§2.7）：握柄**固定在可用区的垂直中线**、贴停靠边、收起 / 展开**都不动**（`RailDock(side)`，`yFraction` /
      `clampRailHandleY` 删除）；② 上区顶对齐（固定件钉住不滚 + 组件区自己滚）、③ 下区**底对齐**（动作槽 + 「更多」）；两区各占一半可用高，
      握柄保留带 56 dp 居中 —— **一个宿主撤声明或置灰都不动另一个的位置**。
   ③ **握柄 = 逐档退**：点按走 `railHandleTap`（收起态展开；其余 `railBack`：子页 → 组件页 → 展开 → 收起），**删掉 ① 段那枚重复的「收起」叉**
      与 `railCollapse`；横向拖动过中线换边；命中区挂 **`systemGestureExclusion`**（全仓第一处：手势导航下右缘同样是返回区）；
      按下 / 拖动加粗 + 拖动换强调色 + 三档触觉（抓取 / 换边 `LongPress`、点按 `TextHandleMove`）；读屏名由宿主逐档给（`handleLabel`）。
   ④ **功能关掉 → 置灰不消失**（§3.5 拆成两支）：宿主在场就声明，`available = false` / `enabled = false` + 原因；读屏读 `stateDescription`、
      点击给瞬时提示。翻译宿主在场条件去掉 `snapshot.on`（开关关着也留着，可从侧轨再打开）；Git 宿主在场条件去掉「本地仓库模式」
      （依赖本地 git 的条目置灰，分支管理 / 对比 / 编辑 / 刷新这四枚走 API 的照常可点）。
   ⑤ **状态牌取代文字胶囊**（§4.1 / §5.2）：语义色图标牌 + M3 `Badge` 角标；点按弹 `DropdownMenu` 浮层（状态行 + 「切换提交模式」）。
      颜色按状态（合并中 / 分叉 → DANGER、有改动 → WARNING、领先 → ACCENT、干净 → SUCCESS、不适用 → NEUTRAL 置灰）。
   ⑥ **全轨图标唯一 + 功能固定色**（§5.4）：26 枚条目各有唯一图标（消掉 `AccountTree` / `Refresh` / `History` / `Upload` 的四处重复；
      浮层主动作用 `Filled.Settings`）；注册项一律传 `tone: TintRole`（`RailBadge` 不再传裸 `Color`）。
   ⑦ **触控与渲染的两处硬修**：**滚动渐隐挂错层**（481 把它挂在 `verticalScroll` 里面，`size` 是内容高度 → 渐隐画在内容末尾，
      可视区底边那枚图标被硬裁成几像素，就是用户截图里 ②③ 段之间那粒黑点）→ 改挂外层；**错峰封顶第 5 枚**
      （`RailStaggerMaxIndex` = 5，末枚不再等 0.1–0.2 s）；瞬时提示加进出场。
   ⑧ **真机自验（本地 debug 包，versionCode 484）**：截图量过 —— 本体 52 dp、格距 44 dp、握柄在可用区垂直中线（中心 y = 384 dp）且贴边不动、
      握柄命中区 48×56、上区顶对齐 / 下区底对齐 5 格、功能固定色与置灰态、组件页选中描边、**握柄点按逐档退**（组件页 → 展开）、读屏名逐档。
      自验另发现并修掉三条：① **返回键优先级**（481 起的旧账：侧轨的 `PageBackHandler` 写在 `content()` 之前，页面那个后注册、优先级更高，
      侧轨展开着按返回键直接回上一页）→ 挪到 `content()` 之后（**485 真机复验证明无效**，见 ⑰）；② **列序不确定**（同一页每次启动 Git 在前 / 翻译在前取决于谁先报上来）→
      宿主集合变化时按注册顺序重排；③ 用户裁决「更多」**换汉堡图标**（`Filled.MoreVert` → `Filled.Menu`，与悬浮底栏那枚横三点撞脸；
      图标清单 115 → **116** 枚，`BranchbaseIconsInventoryTest` 同步）。
      未验：收起态握柄与徽标、状态浮层、「更多」菜单、翻译关掉后的置灰、横向拖动换边与 `systemGestureExclusion`、TalkBack、英文界面。
      **其中「返回键优先级」那条修法在 485 的真机复验里被证明无效**（见 ⑰）。
   ⑨ **实测**：`:app` **1710 / 0 / 1**、`:ui-kit` **91 / 0 / 0**、`:translate` **180**（9 条中文方法名红测是基线已知）、
      `:feature-browse` **160 / 0 / 0**；`check-i18n --min-coverage 100` / `variants-test.sh` / `variant-matrix.py --check` 通过；
      `assembleDebug` 见提交正文；**改变了模块 ABI**（`RailFixedItem.Capsule` → `Status`、`RailDock` / `SideRail` 签名、注册项加 `tone`）；
      **真机自验**：装本地 debug 包截图核对（侧轨是纯 Kotlin，本地包够用）。

⑰ **侧轨返回键优先级的真机复验与修复**（2026-12-07，versionCode 485）：484 的**第二版**（格高 40 dp + 汉堡「更多」+ 列序固定 + 返回键挪序）
   在真机上逐项复验，返回键这一项**不通过** —— 侧轨展开着按返回键仍然**直接回上一页**（README 页与讨论页各复现一次）。
   ① **根因**：`OnBackPressedDispatcher` 的优先级是**注册顺序**（后注册的先被调用），而「组合顺序」只在**同一次组合**里等于注册顺序。
      根层宿主在应用启动那一帧就组合完了，它的回调从此排在最底下；页面自己的处理器是**之后**（进页面那一帧）注册的，优先级更高。
      484 的修法（把 `PageBackHandler` 挪到 `content()` 之后组合）只对同一次组合里的处理器成立 —— 那一刻 `content()` 里只有首页。
   ② **修法**：新增 `InterceptingBackHandler`（`PageTransitions.kt`）：`handle` 由 false 翻成 true 的那一帧**才** `addCallback`
      （此刻排在最后 = 优先级最高），翻回 false 时 `remove`；`reRegisterKey = stage` 让组件页 / 子页打开时重新注册一次。
      侧轨开着时**后出现**的处理器（浮层 / 菜单 / 弹窗）仍然优先 —— 先关自己，正是想要的（真机已验：状态浮层开着按返回只关浮层）。
   ③ **钉子**：`SideRailWiringTest` 两条改写 —— 「根层只挂一个返回处理器且不裸用 BackHandler」（钉 `InterceptingBackHandler`、禁 `PageBackHandler`）
      与「侧轨的返回处理器启用时才注册」（钉 `DisposableEffect(dispatcher, handle, reRegisterKey)` +
      `if (handle) dispatcher.addCallback(callback) else callback.remove()` + `onDispose { callback.remove() }` + 判定仍走 `shouldHandleBack`）。
   ④ **口径同步**：`side-rail-design.md` §7.9.1 第 9 条改写（七处「只挂一个 `PageBackHandler`」一并改成 `InterceptingBackHandler`）、
      `NAVIGATION-NOTES.md` §三 加一行坑（根层拦截器为什么不能用 `PageBackHandler`）。
   ⑤ **实测**：`:app` **1710 / 0 / 1**、`:ui-kit` **91 / 0 / 0**、`:translate` **180**（9 条中文方法名红测是基线已知）、
      `:feature-browse` **160 / 0 / 0**；四道门禁通过；`assembleDebug` 见提交正文；**无 Rust 改动**。
   ⑥ **485 真机复验结论**（本地 debug 包，versionCode 485，OnePlus PJD110 / Android 16，360×792 dp @ 640dpi）：
      **返回键两档都通过** —— 侧轨展开着按返回键**只收侧轨**、人还在仓库页（正文宽度 1232 → 1376 px），再按一次才回首页；
      组件页打开着按返回键**只关组件页**（握柄读屏名「关闭组件页」→「收起侧栏」），侧轨仍展开、页面不动。
      握柄点按逐档退（展开 → 收起）、收起态握柄 48×56 dp / 中心 **384 dp** / 读屏名带徽标（「展开侧栏 侧边工作栏：翻译失败」）、
      **徽标红点**（收起态握柄顶端内侧）都核过。
      **e-1 翻译关掉**：开关本身 + 数据 / 设置 / 操作 / 看图 + 重试全部**置灰不消失**，Git 那几枚的位置与配色都不动；
      点置灰项给原因提示（提示条只停 2.4 s、截图链路约 3 s，**文字没截到**；同一机制在 e-2 已验到文字）。
      **e-2 Git 非本地仓库模式**（状态牌浮层 →「切换提交模式」→ 选「单次提交」）：状态牌 / 三个组件 / 拉取·推送·提交全部置灰，
      「更多」里走 API 的那几枚不变；点置灰的「工作区」→ 提示条 **「当前提交模式不是本地仓库」**，组件页不打开。
      验完把提交模式恢复成「本地管理 · git本地」。
      **f 横向拖握柄过中线**：右 → 左、左 → 右两个方向都换边成功，**都没有触发系统返回**（`systemGestureExclusion` 生效），
      握柄 y 带不变（中心仍 384 dp）；验完拖回右侧。
      仍未验：TalkBack、英文界面。

⑱ **组件页内容 M3 化（翻译侧 + Git 两处点名缺陷）**（2026-12-07，versionCode 486）：484 把侧轨容器砍小之后，组件页里还留着一整套**自绘小件**
   （裸 `Row` 的键值行 / 开关行、裸 `Box` 的状态胶囊与进度条、`CardSegments` 分段），与走查清单「组件页里的控件尽量换成 M3」不符；
   另有两处**颜色用错角色**。范围由用户 2026-12-07 裁决：**翻译侧 + Git 两处点名缺陷，Git 四档面板内容不动**。
   ① **翻译组件页**（`:translate` 的 `rail/TranslateRailContribution.kt`）：行统一换成 M3 `ListItem`（键值 / 开关 / 操作 / 状态四类），
      分段换成单选 `SegmentedButton`（描边走 `Primer.BorderControl` —— 可交互控件的边界要过 WCAG 1.4.11 的 3:1），
      进度换成 `LinearProgressIndicator`（去掉轨道末端那枚会读成刻度的「终点」圆点），开关轨道色与设置页同一份
      `SwitchDefaults.colors(checkedTrackColor = Primer.Blue500)`，操作行加 `TintChip` 图标。
      **状态行进错误态**：Key 无效 / 翻译失败 → `DangerSurface` + `DangerText`，额度用尽 → `WarningSurface` + `WarningTextStrong`
      （此前三档与「翻译中 / 已完成」一样是中性灰，失败在组件页里读不出来）。
      **为什么状态不用 `AssistChip` / `FilterChip`**：M3 的 chip 全部带 `onClick`（读屏会读成「按钮」），而这一行是只读的，
      用 `ListItem` 才读得成「一行文字」。
   ② **`CardSegments` 全局改**（`:ui-kit`，用户裁决「全局改」）：文字行下限 **30 → 48 dp** —— 每一段的命中区就是这一行的整格高度，
      30 dp 低于 Material 最小触控目标，按偏一点就落到隔壁段上；选中文字从 `Color.White` 字面量换成 `Primer.Gray000`
      （「彩色填充上的文字」那个角色，值不变）。日志页 ×2 / 消息面板 / 个人页 / 分支对比页 / 搜索选项抽屉与翻译组件页一起变
      （翻译组件页本身已改用 `SegmentedButton`，不再用它）。
   ③ **Git 改名弹窗**（`GitRailPushFlow.kt`）：提示文字此前直接用 `Primer.Green500` / `Primer.Red500` —— 两者都是**填充色**，
      压在弹窗白底上低于 WCAG AA 的 4.5（`ui-design.md` §2「文字色 ≠ 填充色」），改成 `SuccessText` / `DangerText`。
   ④ **行高口径**：`ListItem` 单行下限 **56 dp**（`ListItemTokens` 实测：单行 56 / 双行 72 / 三行 88）、
      `SegmentedButton` 40 dp + 最小交互尺寸 48 dp —— 都只定下限，不低于规格的 48 dp 底线（§4.6），字体放大时一起长。
   ⑤ **钉子**：`LargeTextLayoutTest` 三条（`CardSegments` 下限改 48 dp、组件页那条改成「M3 `ListItem` / `SegmentedButton` + 不许退回自制定高」、
      新增「组件页里的行交给 M3 定下限」）、`SideRailWiringTest`「组件页里的开关行只有标签与开关」改写并加「不许挂 `supportingContent`」、
      `ThemeContrastTest` 新增「改名弹窗的提示文字必须用文字角色」；规格 §6.1 补 486 那一行、§4.6 / §4.7 / §6.3 同步。
   ⑥ **实测**：`:app` **1712 / 0 / 1**（新增两条钉子）、`:ui-kit` **91 / 0 / 0**、`:translate` **180**（9 条中文方法名红测是基线已知）、
      `:feature-browse` **160 / 0 / 0**；`check-i18n --min-coverage 100` 通过（无新文案）；`assembleDebug` 见提交正文；**无 Rust 改动**。
   ⑦ **未验 / 已知代价**：真机未验（组件页是浮层，需真机走查）；**英文界面**下分段标签（如 `Original + translation`）在 268 dp 组件页里
      会省略 —— 这条欠账本来就在（§8），本单没有引入新的截断口径，但换成 `SegmentedButton` 后标签的宽度预算比 `CardSegments`
      少一枚对勾图标的位置。

⑲ **486 真机走查后的修正：数据页键值行退回紧凑 `Row`**（2026-12-07，versionCode 487）：486 装本地 debug 包真机走查（OnePlus PJD110 / Android 16，360×792 dp），
   M3 控件本身都对 —— 状态行 + `TintChip` + **错误态**（当时是「额度用尽」，浅色 / 深色各看过一遍）、`LinearProgressIndicator`、
   三组 `SegmentedButton`（每段命中区实测 192 px = 48 dp）、三行开关、两行操作行（224 px = 56 dp）、
   `CardSegments` 在消息页抽屉里实测 192 px = 48 dp、返回键仍逐层退（485 的修复没被破坏）。
   **但数据页两行键值被挤到省略**：`已译 0 / 候选 7…`、`服务：MyM…`。
   ① **根因**：M3 `ListItem` 自带 **16 dp 左右内边距 + trailing 前 16 dp 间距**，而组件页内容宽只有 244 dp（268 − 12×2）——
      名称实测只剩 **407 px ≈ 101.75 dp**（`ListItem` 先量 trailing、headline 拿剩下的）。改前的紧凑 `Row` 没有这 32 dp，
      「服务：MyMemory（免费）」放得下。**这不是英文界面那条已知欠账，是中文界面下 486 新引入的回归。**
   ② **修法**：`RailKeyValue` 退回紧凑 `Row`（值先量、名称 `weight(1f)` 拿剩下的）；状态 / 开关 / 操作三类行仍是 `ListItem`
      —— 它们只有一个 headline，没有「名称 + 值」两段要挤。KDoc 写明为什么这一行不能用 `ListItem`，免得下次又被换回去。
   ③ **范围**：用户 2026-12-07 裁决「键值行退回紧凑 `Row`」（另两个选项是「负内边距抵消」与「接受省略」）。
   ④ **口径同步**：`side-rail-design.md` §6.1 的 486 那一行补上 487 的修正；`version.properties` 注释。
   ⑤ **实测**：`:app` **1712 / 0 / 1**、`:ui-kit` **91 / 0 / 0**、`:translate` **180**（9 条中文方法名红测是基线已知）、
      `:feature-browse` **160 / 0 / 0**；`check-i18n --min-coverage 100` 通过；`assembleDebug` 见提交正文；**无 Rust 改动**；真机复验见提交正文。
   ⑥ **仍未验**：Git 改名弹窗的文字色（要走到「同名但不是本仓库的 fork」链路）、翻译条件件（看图 / 代码保护 / 分片进度，这一页没触发）、TalkBack、英文界面。

⑳ **风格 skill `branchbase-style` 落地 + 深色危险按钮底收进色板**（2026-12-07，versionCode 488）：
   ① **skill**：把「和现有风格一致」从一段提示词提炼成项目内 skill `.agents/skills/branchbase-style/SKILL.md` ——
      风格令牌（`Primer` 角色 / `cardSurface` / `TintChip` / `SettingsDensity` / `Motion` 原语）、两档密度硬参数表、
      换风格主题（皮肤）六步、多语言版式交叉点、**对齐偏离的判据与审计表**（偏离只有「待对齐」与「已登记的有意例外」两种合法状态，
      不许新增第三套写法）、禁止清单、门禁。`branchbase-ui` 加一句分工、`AGENTS.md` 的 skill 表加一行。
   ② **色板收口**：`LocalRepoUi.kt`「删除本地副本」确认按钮在深色下写死 `Color(0xFFDA3633)`（色板外的第二套红，浅色走 `Primer.Red500`）——
      新增角色 `dangerEmphasis`（浅 `#D73A49` / 深 `#DA3633`）+ 门面 `Primer.DangerEmphasis`；按钮文字 `Color.White` → `Primer.Gray000`。
      取值理由：深色 `danger`（`#F85149`）上压白字只有 **3.37**，低于 AA；新角色两套都过线（浅 **4.61** / 深 **4.63**）。
   ③ **钉子**：`ThemeContrastTest` 两条（两套板都提供 `dangerEmphasis` 且白字 ≥ 4.5；`LocalRepoUi.kt` 不得再有 `Color(0x…)`）；
      `ThemeConvergenceTest` 补**白名单**「色板定义之外不许出现写死色值」—— 此前两条都是黑名单（29 个已知浅色取值 + 6 位写法），
      这个 `0xFFDA3633` 两条都放行；许可清单只放语言品牌色（`HomeRows.kt` / `RepositoryModels.kt`，主题无关），注释先剥掉再匹配。
   ④ **文档更正**：`ui-design.md` §2「已知取舍」里「`LogScreen` 原始日志卡**固定深色**」已不成立（日志页 2.0.0 / versionCode 364 重写，
      `ui/log/` 下已无写死色值）→ 改成「代码面走 `CodeSyntax.CodeBg` + `CardBorder`，5 个文件共用」；并补 `DangerEmphasis` 一条。
   ⑤ **实测**：`:app` **1715 / 0 / 1**（1712 + 本次 3 条新钉子；`check-i18n --min-coverage 100` 通过）；
      **无 Rust 改动**；**真机未验**（深色下该按钮的观感按色值推演，等下一次真机走查顺带看）。

㉑ **文档欠账收口 + `TintRole` 对比度钉子落地**（2026-12-07，versionCode 489）：
   ① **`.gitignore`**：`design/{arch-viz/refs,home-redesign/references,side-rail/references}` 三个**第三方参考素材**目录
      （App Store 截图 / 别人 App 的真机帧 / 录屏，合计 7.2 MB）显式忽略 —— 口径本来就在 `design/README.md` 与各原型文档里写着
      「仅本地参考、不入库」，但此前只靠人记（`git status` 一直列三条 `??`），现在由机制保证；自己的原型预览照常入库。
   ② **`docs/README.md` §五** 补 9 行索引（`app-monitor-design` / `card-shadow-baseline` / `exit-report-design` /
      `feature-browse-extraction` / `font-formats-and-packages` / `hang-watch-design` / `liquid-glass-nav-design` /
      `local-repo-access` / `notification-review-state`），每行写清「一句话 + 真源 / 引用者」——
      `branchbase-docs` 记着的「9 份 specs 未进索引」缺口清零。
   ③ **`ui-design.md` §2**：「约 30 处 `color = Primer.Red500`」按生产代码 grep 更正为 **23 处**。
   ④ **`TintRoleContrastTest` 补成真的**：`TintRole.kt` 的 KDoc 引用了它多年，但它从不存在 —— 注释指向一个不存在的文件，
      而那组数字是整张 `textColor()` 映射表的依据。新测试**解析源码**（色板 / `Primer` 门面 / 两个 `when`，不硬编码映射）钉三条：
      两个 `when` 覆盖全部枚举项；`textColor()` 压 `canvas` ≥ 4.5；`color()` 压 `canvas` ≥ 3.0（1.4.11），浅深两套都跑。
   ⑤ **KDoc 数字更正 + 新发现**：旧 KDoc 的「ACCENT 6.25 · SUCCESS 5.08 · DANGER 6.44 · WARNING 6.03 · NEUTRAL_SUBTLE 4.80」
      口径是「`textColor()` 压**自己**的 12% 底」（ACCENT 逐位对得上），但 SUCCESS / NEUTRAL_SUBTLE 与当前色板不符。
      按可复算口径重列九档 × 浅深全表后：**浅色下 `LINK` 4.38 / `SUCCESS` 4.30 / `NEUTRAL_SUBTLE` 4.39 低于 4.5**
      —— 小字标签压在同色 12% 浅底上（消息页原因标签的形态）会掉出 AA。已登记为**待裁决**：调深这三档文字色，还是确认它们不会用在这种形态。
   ⑥ **本机清理（不入库）**：删除五个遗留 worktree（`/root/worktrees/branchbase-481{,a,b,c}` / `-482`，3.8 GB）与五条本地分支
      （`unit-481` / `unit-481a` / `unit-481b` / `unit-481c` / `unit-482`，tip 依次 `754ec74` / `12607f6` / `9dec860` / `d41fbfe` / `7203a0b`）
      —— 内容均已在 main（没有任何「分支有而 main 没有」的文件），远端无对应分支；删前逐个核过工作区干净、无 `.local-plan` / 密钥 / 报告。
   ⑦ **实测**：`:app` **1718 / 0 / 1**（1715 + 本次 3 条）；`check-i18n --min-coverage 100` 通过；**无 Rust 改动**；真机未验。

㉒ **侧轨本体容器圆角：按停靠边镜像**（2026-12-07，versionCode 490）：
   ① **用户裁决**：截图里侧轨本体是一条**纯矩形色块**、硬切在屏幕边上 → 改成「**贴屏幕边的那一侧保持直角，
      朝正文的那一侧上下两角倒圆角**，握柄拖到另一边时圆角跟着换边」（用户 2026-12-07 定的就是「按靠边停镜像处理」；
      另两个被否的选项是「四角全圆 + 离边留缝的悬浮胶囊」与「随展开 / 组件页状态变圆角」）。
   ② **实现**：`RailBodyCorner = 14.dp`（与组件页 `RailSheetShape` 同一档）+ 纯函数 `railBodyShape(side, layoutDirection)`；
      本体 `Column` 由 `.background(railBackground)` 改为 `.clip(bodyShape).background(railBackground)`。
      **为什么是 clip 而不是只让底色走形状**：最顶 / 最底那格的按下涟漪是整格 `52×40`（自带 9 dp 圆角），
      只给底色倒角的话，涟漪会从容器圆角外沿漏出去一小块。
   ③ **镜像按屏幕左右算，不跟布局方向走**：本工程的 Compose 版本里 `RoundedCornerShape` 只有 start / end 角
      （没有 `topLeft` / `topRight`），而清单里 `supportsRtl="true"` —— 直接拿 start 当左，RTL 下会把圆角倒到贴屏幕边那一侧；
      所以函数里把「屏幕上的左右」换算成 start / end（停右 + LTR、停左 + RTL → start；其余 → end）。
   ④ **钉子**：新增 `SideRailShapeTest` 两条 —— LTR 下停右圆角在屏幕左 / 停左在屏幕右；RTL 下镜像依据仍是屏幕上的停靠边。
      `SideRailWiringTest` / `SideRailInsetsTest` 原样通过（形状改动不碰任何源码级字面量）。
   ⑤ **实测**：`:ui-kit` **93 / 0 / 0**（91 + 本次 2 条）；`:app` 侧栏包 `SideRailWiringTest` 22 / `SideRailInsetsTest` 7，**0 失败**；
      **无 Rust 改动**；**真机已验**：用户 2026-12-08 走查本地 debug 包（versionCode 490），停右 / 停左两侧圆角都按预期镜像。
   ⑥ **范围**：只改容器形状，不动版式常量（52 / 40 / 28 dp）、握柄、图标牌与组件页；未加阴影（阴影仍只走 `cardShadow`）。

㉓ **规格同步：本体容器圆角写进 `side-rail-design.md`**（2026-12-08，versionCode 491）：
   490 的容器形状此前只存在于代码与版本记录里，**规格（侧轨的唯一真源）没提** —— 本单补齐：
   ① §2.7 结构树的「本体 Column」一行加「圆角随停靠边镜像」，并新增一条条目（用户裁决 / 两个被否的选项 /
      为什么镜像按屏幕左右算而不跟布局方向 / 为什么容器用 `clip` 再铺底色 / 钉子）；
   ② §2.5 取值表与 §6.2.1 ⑥ 的版式常量清单加 `RailBodyCorner` **14 dp**（只倒朝正文一侧上下两角，贴屏幕边一侧直角）；
      §0 的「本规格取值」示例同步;
   ③ §6.2.1 ⑥ 新增「本体形状」一条（`railBodyShape(dock.side, LocalLayoutDirection.current)` + `.clip(shape).background(...)`，
      不新造第二套形状常量）；§6.3 钉子表加 `SideRailShapeTest`，「测试放哪」同步。
   **只改文档，无 Kotlin / Rust 源码变化**；未跑构建。

㉔ **「更多」浮层：贴轨不盖轨、无大白底、带底色图标**（2026-12-08，versionCode 492）：
   ① **用户裁决**：真机截图里 Material `DropdownMenu` 从「更多」那一格往左上长出**一整块白底**，正好把 ③ 段动作与握柄全盖住
      （实测菜单右边缘贴到屏幕边、底边贴着那一格的顶边）。用户 2026-12-08 定稿改成：「**贴侧轨内侧、底对齐让位线**的浮层；
      每一行一枚独立小卡、**无大白底**；行首**带底色图标**；侧轨在左就镜像」（两张标注截图：位置 = 侧轨内侧 8 dp、底边与侧轨底边齐平；
      样式 = 四行各自一枚小卡）。
   ② **实现**：`RailMoreMenuHost`（**根层自绘，不是 `Popup`**）—— 停右 `Alignment.BottomEnd` + `padding(end = RailWidth + RailMenuGap)`、
      停左镜像；底边 `.padding(bottom = bottomInset)`（宿主给的让位线，容器里不写死 dp）。
      `RailMenuRow`：行高 **40 dp**（与侧轨格高同档）+ `cardShadow(Float)` + `Primer.BackgroundPrimary` + 1 dp `Primer.Border` + **12 dp** 圆角，
      行首 `RailChip`（功能色字形 + 同色 12% 底，与侧轨里那一枚同一套），行间 **4 dp**。
      宽度按**最宽那句文案**用 `TextMeasurer` 量一次（各行等宽，夹在 120–280 dp，译文更长省略）——
      **不用 `IntrinsicSize`**：行上有 `clip` / 阴影那一串修饰符，intrinsic 测量穿不过去。
      透明遮罩只拦点击、不压暗（`indication = null`，否则整屏一圈涟漪）；进场 / 退场 `railBubbleLayer`（从靠侧轨的那个下角缩放 + 淡入）。
   ③ **返回键链路**：浮层不是独立窗口，返回键到不了它 —— 开合状态**上提到宿主**（`moreOpen` / `onMoreOpenChange`），
      根层那一个 `InterceptingBackHandler` 先收浮层、再按深度退侧轨；换页（`pageToken` 变）时一并收起；
      侧轨收起 / 条目全没了时容器把状态交回宿主。
   ④ **焦点**：浮层打开时焦点进第一行；关掉后回到「更多」那一格（与「关闭组件页后焦点回到触发它的组件按钮」同一条规矩）。
   ⑤ **钉子**：`SideRailWiringTest` 改「返回键」那条（先收浮层、再退侧轨），**新增 4 条** —— 宿主持有开合状态 /
      贴轨镜像 + 底边走让位线 / 浮层容器不铺整块底色且行首是 `RailChip` / `RailMoreCell` 里不再出现 `DropdownMenu(`。
      既有钉子原样通过（容器里仍无 `Popup(` / `Dialog(`、无裸 `shadow(`、无写死 bottom dp）。
   ⑥ **范围**：只改「更多」；**推送长按的二级展开**与**状态牌浮层**仍是 `DropdownMenu`（同样会盖住侧轨，待用户决定是否一起换）。
   ⑦ **实测**：`:app` **1722 / 0 / 1**（1718 + 本次 4 条新钉子）、`:ui-kit` **93 / 0 / 0**、`:translate` **180**（9 条中文方法名红测是基线已知）、
      `:feature-browse` **160 / 0 / 0**；`check-i18n --min-coverage 100` 通过；`assembleDebug` 通过；**无 Rust 改动**。
      **真机已验**（2026-12-08，用户安装后批准识别验收）：浮层在侧轨内侧 8 dp、底边与侧轨底边齐平；四行各自一枚小卡、图标牌带底色、
      侧轨本体与 ③ 段全程可见；点浮层外只收浮层（正文不动）；返回键先收浮层、再收侧轨；侧轨拖到左边后浮层镜像到右侧（验完已拖回右边）。
      **未验**：深色主题、英文长文案的省略、不可用项的原因提示条压在浮层上的效果、TalkBack。

㉕ **消息页顶栏收成一行：三枚图标按钮 + 圆形徽标 + 长按提示气泡**（2026-12-08，versionCode 493）：
   ① **用户裁决**（真机截图 + 六条回答）：消息数量提示从胶囊改**圆**；筛选 / 刷新 / 已读从标题行下面一行三张等宽文字卡
      压成**纯图标按钮**、挪到右上角与标题平齐；**长按出气泡提示**、点击做动作或召唤抽屉；计数做成图标右上角小角标；
      1~2 位保持正圆、`99+` 退化成胶囊；底栏红点一起改圆；抽屉打开时筛选图标保留 ✕；多选态顶栏不动。
   ② **实现**：`TopBar` 收成一行（标题 + `RoundCountBadge` 在左、三枚 `NotifIconAction` 在右），
      原来那行 34 dp 的动作卡整行让给列表；图标牌回到标准 22 dp / 圆角 7 dp / 图标 13 dp，命中区 34 dp。
      新增 `:ui-kit` 两个原语：`RoundCountBadge`（1~2 位正圆、`99+` 胶囊；数字按**字形墨迹**居中）与
      `HintTooltip`（长按气泡：点击做动作、长按给一句说明，驻留 1.5 s；`Primer.Gray900` + `Primer.OnEmphasis`，
      进出走 `bubbleEnter/Exit`）。底栏 `CountBadge` 改走同一个 `RoundCountBadge`（形状与 `99+` 规则收成一份）。
   ③ **两处真机缺陷与修法**（都是用户截图指出来的）：
      - **角标被削成水滴形**：锚点为把按压反馈裁成圆挂了 `clip(CircleShape)`（34 dp 的圆），压在牌角上的角标
        外侧角点（约 21 dp）超出半径 17 dp 的裁剪圆 → 角标拆成 `NotifIconBadge` 画在**被裁剪的锚点之外**。
      - **气泡位置两版都不对**：其一，`Popup` 的锚点是「`Popup` 调用所在的布局节点」，写成锚点的兄弟时以**整行**为锚
        （长按最左那颗、气泡出现在中间那颗头顶）；其二，改用 `onGloballyPositioned` + `boundsInWindow()` 显式给锚点后
        水平对上了、垂直仍偏低约 24 dp（`Popup` 是独立窗口，`params.y` 与 `boundsInWindow()` 不在同一坐标系，
        且首帧传进来的 `popupContentSize` 可能只有内边距那么高）→ 气泡改画在**本组合里**
        （锚点外层盒子的子项 + `offset`，尺寸用 `TextMeasurer` 自己量），不跨窗口、不换坐标系。
      - 数字**偏下**：`Box(contentAlignment = Center)` 居中的是行盒不是墨迹，行盒上方要为汉字与声调留一截，
        11 sp 的 `1` 于是落在 18 dp 圆的底边 → 排版后取字形轮廓的包围盒（`getPathForRange`）把它挪到圆心，与字体无关。
   ④ **钉子**：新增 `NotificationHeaderWiringTest` 9 条（顶栏只有一行 / 徽标走圆形原语 / 三枚都是图标按钮 /
      筛选保留 ✕ / 角标画在裁剪圈之外 / 0 不画 / 气泡不跨窗口且自己量尺寸 / 底栏共用同一个徽标）与
      `RoundCountBadgeTest` 4 条（`99+` 规则 / 圆与胶囊的分界 / 墨迹居中）；`GlassBarWiringTest` 的
      `countBadgeLabel` 改从 `:ui-kit` 取（实现搬了，行为钉子不动）。
   ⑤ **实测**：`:app` + `:ui-kit` 单测全绿（`RoundCountBadgeTest` 4 / `NotificationHeaderWiringTest` 9）、
      `check-i18n --min-coverage 100` 通过、`assembleDebug` 通过；**无 Rust 改动**。
      **真机已验**（用户截图 + 本会话截图）：角标是完整圆、数字在圆心、抽屉升起时筛选图标换 ✕ 且牌色降档、
      长按气泡落在被按的那颗图标正上方且不压图标牌。**未验**：深色主题、英文、`99+` 胶囊形态、TalkBack。

㉖ **代码页路径条：只读面包屑 → 可编辑路径 + 列表匹配（倒金字塔）**（2026-12-08，versionCode 494）：
   ① **用户裁决**（截图 + 四条回答）：框选那条路径行改成**输入框**，右端加一枚**倒金字塔**按钮，点开三选一
      （严格 / 忽略大小写 / 粗略）；过滤范围 = **当前目录**（不引全仓库递归）；按 `/` 分段逐段匹配，
      输 `app/src` 直接**自动逐级下钻**并把输入框填成该路径；严格档也按**前缀**算（`ap` 命中 `app`，`pp` 不命中）；
      空输入 = 不过滤、留在当前目录；离开输入框自动填回当前路径；点中目录 → 进入，点中文件 → 打开文件页。
   ② **实现**：模块新增 `ui/repository/PathMatch.kt`（`PathMatchMode` / `pathSegments` / `pathDisplay` / `matchName` /
      `filterBySegment` / `DrillStep` / `drillStep` / `PathMatch`，全是纯函数）；`ListRows.kt` 的 `BreadcrumbBar` + `CrumbFlow`
      （自定义 `Layout` 整层折行）换成 `PathFilterBar`（`BasicTextField` + 28 dp 命中区的 `FilterList` 图标牌 + 自绘弹窗）；
      面包屑纯函数 `BreadcrumbPath.kt` 与 `BreadcrumbPathTest`（14 条）**随之下线**（没有调用方）。
      壳侧 `RepositoryCodeContent` 持有文本 / 档位 / 解析结果，`resolve()` 从仓库根逐级取数（先缓存、过期也先用，再回源），
      `drillStep` **唯一**命中目录才进。三档口径：严格 = 前缀区分大小写、忽略大小写 = 前缀不区分、粗略 = 子串不区分。
   ③ **两处行为裁决**（都是真机验出来的）：
      - **输错一个字会跳回仓库根**：第一段在根目录全不命中时解析停在根、触发导航（在 `app` 里输 `zzz` 会被踢回 `/`）→
        加 `DrillStep.None` 与 `PathMatch.nothingMatched`，这种情形**不导航**，留在当前目录按这一段过滤（照样显示无匹配）。
      - **聚焦期间不改写输入框文本**：自动下钻只改目录，不把 `ap` 补成 `app`（否则再敲一个 `p` 就成 `appp`）；
        文本只在失焦时回到当前路径。
   ④ **弹窗风格**（用户截图定稿）：对齐侧轨「更多」浮层的 `RailMenuRow` —— **无整块白底**、每行一枚独立小浮层卡
      （40 dp 高 / 12 dp 圆角 / 1 dp `Primer.Border` / `cardShadow(Float)` / 28 dp 图标牌 / 14 sp / 行间 4 dp），
      三档图标 `Checklist`（ACCENT）/ `Language`（DONE）/ `Tune`（NEUTRAL），当前档位在行尾挂蓝勾；
      进出走 `bubbleEnter/Exit`（缩放原点右上角）。先做过一版「整块白底 + 单选圆点」被用户否掉。
   ⑤ **钉子与文案**：新增 `PathMatchTest` **16 条**（拆段 / 三档匹配 / 过滤不重排 / 下钻每一步）与接线钉子
      `PathFilterWiringSourceTest` **4 条**（模块只画与转发 / 面包屑不留调用方 / 判定只有模块一个真源 / 壳接线与「不导航」分支）；
      `ListRowsShellWiringTest` 与 `CodeFolderBackTest` 各改 1 条（面包屑 → 路径条）；模块独占键 +4
      （`label_path_match_mode` / `path_match_strict` / `path_match_ignore_case` / `path_match_rough`），壳 +1（`state_no_path_match`）。
   ⑥ **实测**：`:feature-browse` + `:app` 单测全绿（`PathMatchTest` 16 / `PathFilterWiringSourceTest` 4）、
      `check-i18n --min-coverage 100` 通过、`assembleDebug` 通过；**无 Rust 改动**。
      **真机已验**（虚拟屏 · `com.branchbase.beta` debug 包，11 项）：未聚焦显示当前路径 / 菜单三档 / `app/src` 与唯一前缀自动下钻 /
      多候选停在原地过滤 / 无匹配空态 / 忽略大小写与粗略两档 / 空输入不过滤 / 离开输入框回到当前路径 /
      目录行进入与文件行打开文件页 / 输错不跳根。
      **未验**：深色主题、英文长文案省略、实体主屏、IME「完成」收键盘（虚拟屏不弹软键盘）、TalkBack、帧率。

㉗ **仓库页顶栏：通栏白底砍掉，返回与仓库名各自成卡；分支切换与刷新挪进侧边导轨**（2026-12-08，versionCode 495）：
   ① **用户裁决**（截图框选顶栏 + 五条要求 + 对 lead 五个追问的逐条回答）：砍掉顶栏整体大白底；返回单独做 UI 包裹；
      仓库名**只显示仓库名**并单独做 UI 包裹（**暂时不可点**）；分支切换器与刷新按钮砍掉、挪到侧边导轨；
      **所有仓库标签页**都这样。包裹样式 = 与原分支胶囊同款浮层小卡（`FloatingCardButton` + `FloatCardShape` + 阴影）。
   ② **实现**：`RepoHeaderRow` / `BranchChip` / 按页签显隐分支入口的 `branchPages` 删除，换成 `RepoHeaderCards` ——
      返回是 32 dp 见方的浮层小卡按钮；仓库名是同一套形状与阴影（`cardSurface` + `FloatCardShape` + `CardShadowLevel.Subtle`，
      32 dp 高）的**不可点**小卡，卡宽跟着名字走、不超过剩余宽度，名字太长由文字省略。仓库名不套 `FloatingCardButton`：
      它必须有 `onClick`，套上去读屏会把它念成按钮、变成点不动的死按钮。
   ③ **导轨两枚页面级动作**：`GitRailPage` 新增 `onForceRefresh`（无默认值）与 `onOpenBranchSwitch`（可空，文件页没有分支切换弹层）；
      ③ 动作段新增 `branch-switch`（开既有的 `BranchSwitchDialog`，一字未改）与 `refresh`
      （**接管顶栏按钮的原语义**：先清分支缓存 + README 缓存，再重载）；「更多」里原来的 `refresh` 条目删除（同一件事只摆一处）。
      动作位上限 **4 → 6**（`layoutRailActions` 的 `maxSlots` 默认值；槽位规则一个字没改）——
      Git 的 5 枚加上翻译宿主那枚固定槽位「重试」要同时放得下，否则「提交 / 推送」会被挤进「更多」。
   ④ **图标撞脸**（真机截图发现后修）：「刷新」第一版用 `Filled.Refresh`，与翻译宿主固定槽位「重试」同图标，
      同一条轨上两枚环形箭头读成同一个入口（违反 §7.9 第 1 条「全轨图标唯一」）→ 改 `Filled.Sync`。
   ⑤ **钉子**：新增 `RepoTopBarTest` 3 条（顶栏只剩两枚小卡 / 标题不拼 owner / 导轨有两枚且「更多」里没有刷新 /
      刷新图标不许与「重试」撞脸 / 两个页面都接强制刷新）；`SideRailRegistryTest` 两条槽位用例改为显式传 `maxSlots = 4`、
      新增一条钉住默认上限 6；`GitWorkbenchWiringTest` 29 条 / `SideRailWiringTest` 26 条 / `GitBubbleModeTest` 6 条原样通过。
   ⑥ **实测**：`:app` **1734 / 0 / 1**、`:ui-kit` **98 / 0 / 0**、`check-i18n --min-coverage 100` 通过、`assembleDebug` 通过；
      **无 Rust 改动**。**真机已验**（用户安装 debug 包后截图，浅色 + 深色两套）：顶栏只剩返回与仓库名两枚小卡、
      导轨下区七格（重试 / 分支切换 / 刷新 / 拉取 / 推送 / 提交 / 更多）齐全、刷新图标不再与重试撞脸。
      **未验**：分支切换弹层与强制刷新在真机上点下去的结果、代码页等其它页签、英文、TalkBack。
   ⑦ **规格**：`side-rail-design.md` 新增 §7.10（逐条裁决 + 连带改动），并把被取代的两条旧口径标在原处 ——
      §7.8 第 13 条「刷新进『更多』、不进动作段」与 §5.2.1「不新增第 5 枚」。

㉘ **落地页重设计（「撞色模块」）+ Pages 部署前等产物可见**（2026-12-08，versionCode 496）：
   ① **需求**（用户 2026-12-08）：旧落地页的问题定为「只有一张卡片，没内容」「没有记忆点」；并明确**不放 App 界面图**
      （不截真机、不重画界面），页面靠排版、图形与数据表达。
   ② **三方向 → 拍板**：提交图（暗底，整页是一条 `git log --graph`，五个渠道画成五条泳道）/ 规格书（纸白巨字 + 规格表）/
      撞色模块（粗描边 + 硬偏移阴影的模块网格，五个渠道色块并排）。用户原话「那就第三个版本吧」→ 采用撞色模块。
      方向卡、拍板记录与三版初稿在 `design/landing-redesign/`。
   ③ **落地 `site/index.html`**：首屏 = 大标题 + 下载模块 + 五个渠道色块（每块带应用图标 / 渠道名 / applicationId / 签名）；
      往下是功能 5 块、架构三层（UI → JNI → Rust）、装之前先知道 3 条、链接、页脚法务声明。英文优先 + 中文切换
      （`html[data-lang]` 显隐，`?lang=zh` 可直接看中文）；无构建步骤、无 CDN、无外链脚本；链接仍指向 `releases/latest`，不写死版本号。
      Dev / Test 两块用浅一档的紫 / 灰（`#A371F7` / `#8B949E`）—— 色块上压黑字要 ≥ 4.5:1，原 `#8957E5` / `#6E7681` 只有 4.13 / 4.15。
   ④ **删旧背景**：`site/fluid.js`（WebGL 流体）随本次重设计删除，`THIRD-PARTY-NOTICES.md` §一 的对应行按该文件 §三.3 一并删掉。
   ⑤ **Pages 偶发失败**：11-24 13:36、11-25 12:51、11-29 19:28 三次部署都是 `deploy-pages@v5` 在上传刚结束（0.4 秒后）查产物得到
      `Found 0 artifact(s)`、报 `No artifacts named "github-pages" were found`；前两次手动重跑即绿，第三次没重跑所以一直红着
      （线上仍是 11-25 部署的旧页）。不是配置问题：同一份工作流与 action 版本成功过，`upload-pages-artifact` v3 / v5 都出现过。
      `pages.yml` 在 Upload 与 Deploy 之间加一步「等产物可见」（`gh api` 轮询本次运行的产物，认纯数字 id，最多 30 × 2 秒），
      并补 `actions: read` 权限。
   ⑥ **验收**：1440×900 与 375×812 两个宽度、英文 / 中文两套文案逐屏看过，`verify.py` 控制台零报错，
      `design_lint.py check` 红灯 0（剩两条黄灯是技术栈的中点分隔符与包名的等宽字，属内容本身）。
      **无 Kotlin / Rust 源码变化**。

### 2.0.1

`v2.0.1` 正式版：把 382–423 的 beta 线收束为正式版（`build-release.yml` 按 `versionName` 生成 tag `v2.0.1`）。

① **发版准备**（2026-12-04，versionCode 424）：`versionName` 2.0.0 → 2.0.1、`versionCode` 423 → 424；
   只改版本与文档，**无 Kotlin / Rust 源码变化**。正式版 APK 由 release 流水线在 CI 上用 release 签名
   构建，本机不产正式包；发布页为完整双语 + 8 附件（release / debug / dev / test / perfBeta APK、
   release / beta 两个签名指纹、源码包）。
   本版内容范围：382–389（accessible / 字体 / 图标）、391–392（动效 / 预测性返回）、393–400（安全 M0）、
   401–407（多账号 / Git / IME / 构建基线）、408–415（M2 业务补齐）、416–417（M3 收口，真实 421–422）、
   418（`v2.0.1` 签收归档，真实 423）。逐条与验证数字见
   [`docs/archive/VERSION-NOTES-2.0.0.md`](../archive/VERSION-NOTES-2.0.0.md) 的 ①–⓬ 与
   [`docs/archive/VERSION-CODE-423-129.md`](../archive/VERSION-CODE-423-129.md) 的 381–423。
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

   ㉖ **版本号规则重梳 + 历史归档 + 七份领域 skill**（2026-12-05，versionCode 451）：
   ① `VERSION-NOTES.md` 从 **9,654 行 / 228 个版本条目**收成 **约 1,000 行**（规则 + 当前版本）—— 规则收敛到 §一
   （三个号谁手写 / 一次提交的五件事 / `versionName` 何时动的三问口径 / `versionCode` 只涨不退且
   **不与 commit 数对齐** / 提交契约含 `EN:` 行 / 发版与归档动作）。为什么：规则原先散在
   `version.properties` 注释、本文 §一、`BUILD-NOTES.md` §二、`PLAN.md` §三 四处；§一 那句
   「semver：主=大版本.次=小版本.修订=长期性变更」与实际用法对不上（1.0.x–1.4.x 的次版本是特性批次、
   修订位到过 1.4.100）；`versionCode` 那句「有多少次提交变更多少次」也不成立（462 个提交 / 449）。
   ② 历史归档（**只搬不改**，已 diff 校验）：`docs/archive/` 新增 `VERSION-NOTES-2.0.0.md`（1,492 行）、
   `VERSION-NOTES-1.x.md`（6,309 行）、`VERSION-CODE-423-129.md`（960 行）+ `README.md`；
   新规矩是**每发一版把上一版的条目与流水挪进去**，本文只留规则 + 当前版本。
   ③ 新增 `.agents/skills/` 七份领域快速上手 skill（`branchbase-ui` / `-core-rust` / `-build-release` /
   `-modules` / `-docs` / `-device-verify` / `-version-bump`），**随仓库入库**（DSH 与其它遵循
   AGENTS.md 约定的 Agent 工具都会扫到）；`AGENTS.md` 只加指针表，不重复正文。
   ④ 修 **12 处**指向已归档条目的引用（`ComposeProbe.kt`、`NotificationScreen.kt` 两处注释 +
   `git-mode-design` / `features-design` / `exit-report-design` / 两份 prototypes / `review/` 三份 +
   `docs/README.md` 与 `PLAN.md` 的索引），避免「注释指向一个不存在的条目」。
   ⑤ 顺带登记 6 处文档漂移（**只记录、未擅改**）：`docs/README.md` §五 漏 9 份 specs、
   `settings.gradle.kts` 的 `:ui-kit` / `:feature-browse` 注释滞后于 443 / 445、
   `BUILD-NOTES.md` §二 命名片段漏 `dev` / `trial`、`variants.json` 的 `modules` 只列 5 个（实际 10 个）、
   `local-git-engine-design.md` 仍指向已删的 `deepseek*.rs`、`tools/perf/frame-baseline.py` 的
   `DEVICE_LOG_ROOT` 写死 `com.branchbase`。
   ⑥ 边界：**无 Kotlin / Rust 源码变化**（两个 `.kt` 只改注释）、不改构建输入，本地不重打 APK；
   **versionCode 450 由并发会话的 B4c1 占用，本单取 451**（跳号原因同见 §三 451）。

   ㉗ **B4c1：读设置的 3 个组件 + `Motion.kt` / `MotionLevel.kt` 搬进 `:ui-kit`（附设置注入接口）**
   （2026-12-05，versionCode 452）：
   规格 §5 的 B4c 一单做不完（按符号审完是 1,300 行 + 两套注入接口 + 要动根组合），
   **用户裁决拆成 B4c1 / B4c2**：本单（452）搬三个组件与动效层，**B4c2（453）**搬 `Theme.kt` /
   `ThemeMode` / `ThemeRuntime`（要先把字体注入接口定下来，并把 `LocalBrowseStrings` 的 provide
   从 `Theme.kt` 挑到 `:app` 根 —— 否则 `:ui-kit` 会反过来依赖 `:feature-browse`）。

   - **搬进 `:ui-kit`（5 个文件 / 1,216 行，包名不变）**：`FloatingCard.kt`（108）、`CardSegments.kt`（113）、
     `CardDrawer.kt`（167）、`theme/Motion.kt`（629）、`theme/MotionLevel.kt`（199）。
     `:app` 的 import 一行未改（split package，B7 收敛）。
   - **第 4 类耦合（交接单没提）**：`CardDrawer` 读 `ui.navigation.rememberImeVisible`。
     做法是**函数级拆出**到 `ui-kit/.../navigation/ImeVisibility.kt`（同包同签名、换了文件名 ——
     同包同名会生成两个同 FQN 的 facade 类）；`ImeContentHost` 与纯函数 `navigationBarVisible` 留在 `:app`。
   - **两处解耦（`MotionLevel.kt`）**：① 枚举不再带 `@StringRes labelRes`（模块不引用 `R`），
     显示名由壳侧扩展属性 `MotionLevel.labelRes` 映射（与 B3 的 `RepoPage.labelRes` 同一口径）；
     ② 档位落盘读写改成**注入接口 `MotionSettings`**（`:app` 的 `AppMotionSettings` 走 `AppPrefs`，
     `MainActivity` 在 `MotionRuntime.init` 之前装上；没装壳时是内存兜底）。
   - **壳接线**：`app/.../ui/theme/MotionShell.kt`（`AppMotionSettings` + `labelRes` 扩展）；
     `ThemeScreen` 加一行 import；`MainActivity` 加一行 `MotionRuntime.settings = AppMotionSettings`。
   - **依赖**：`:ui-kit` 加 `kotlinx-coroutines`（`delay` / `StateFlow`）与 `testImplementation(junit)`。
   - **测试**：纯函数判定随代码搬进模块（`MotionLevelTest` 6 条 + 1 条注入接口形状 = **7 条**）；
     接线钉子留 `:app` 并改名 `MotionLevelWiringTest`（**9 条**，含「先装注入接口再 init」「壳提供落盘与显示名」
     「模块不碰资源类与偏好存储」）；5 个按路径扫被搬文件的测试把路径改成 `../ui-kit/...`
     （`ShimmerLazyStartTest` / `MorphWiringTest` / `LargeTextLayoutTest` / `GlassBackdropTest` /
     `ImeInsetsTest`，后者还要把「唯一读 ime inset 的文件」改成扫两个模块）。
     **新条数口径**：`:app` **1669 / 0 / 1 skipped**（1671 − 6 + 4）、`:ui-kit` **7 / 0 / 0**（新模块测试）、
     `:feature-browse` 96、`:core-json` 14、`:editor` 17、`:joblogs` 22、`:downloader` 47、`:imageviewer` 10；
     `:translate` 本机仍有 9 条已知的中文方法名 `NoClassDefFoundError`（不算本单）。

   **本批改变了模块 ABI**（规格 §4.3）：新增公开接口 `MotionSettings` + `MotionRuntime.settings`
   （公开可写属性）；`MotionLevel` 少一个属性（`labelRes` 改壳侧扩展）。
   验证：本机 `assembleDebug`（4m53s）与 `assemblePerfBeta`（10m28s）分开跑，两个包 `aapt2` 都是
   **versionCode 452**；debug 34,617,465 B、perfBeta **17,625,720 B**；`apk-stats` class_defs **6,280**、icons 0、
   `Lcom/branchbase/*` 11、`baseline.prof` 6,084 B / profm 724 B、四项断言通过；模块源码扫描
   （`:ui-kit/src` + `:feature-browse/src` + `:core-json/src`）0 处 `com.branchbase.R`、0 处 `AppPrefs` /
   `SessionRepository` / `RustBridge`（`MotionRuntime` / `ElementMotion` 现在是 `:ui-kit` 自己定义的公开面，
   不再算注入符号）；i18n / variants / variant-matrix 门禁通过；未改 Rust（cargo test 未跑）。
   **真机冒烟未验**（识屏不可用）。
   **踩点**：源码扫描钉子按字面量命中 —— 模块 KDoc 里不能写 `AppPrefs` / `ui.settings` 这类字面量
   （本单第一轮就被自己的新钉子扫出两处 KDoc）；「模块不许碰 X」的扫描钉子要留在 `:app`，
   写在被扫的模块里会自触发。

   ㉘ **B4c2：`Theme.kt` / `ThemeMode` / `ThemeRuntime` 随设置注入接口搬进 `:ui-kit`**
   （2026-12-05，versionCode 453）：
   B4c 的第二单（用户裁决拆单）。按符号审完，这一层的耦合是**三处**：`ThemeMode` 带 `@StringRes labelRes`
   （模块不能引用 `R`）、`ThemeSettings` 读 `AppPrefs`（模块不碰偏好存储）、`BranchbaseTheme` 读
   `FontRuntime.pick` + `composeFamily`（模块不碰字体字节）；外加一处**方向性**耦合 —— B4a 的
   `LocalBrowseStrings` provide 在 `BranchbaseTheme` 里，搬进 `:ui-kit` 会让底座反过来依赖 `:feature-browse`。
   四处都按「接口在模块侧、实现在壳」处理。

   - **搬进 `:ui-kit`（搬走 281 行 → 模块内 340 行 + 1 个函数级拆出 40 行，包名不变）**：
     `theme/Theme.kt`（240 → 263：`ThemeMode` + `LocalThemeMode` + `BranchbaseTheme` + M3 角色映射 +
     两个注入接口）与 `theme/ThemeRuntime.kt`（41 → 77：`ThemeRuntime` + 两个注入点 + 内存兜底）；
     `Typography.withFamily` 从 `:app` 的 `BranchbaseFonts.kt` **函数级拆出**到 `theme/TypographyFamily.kt`
     （40 行，纯 Compose；「档位 → 家族」的解析要读字体文件，留在 `:app`）。`:app` 的 import 一行未改
     （split package，B7 收敛）。
   - **两个注入接口**：`ThemeSettings { read / write }`（壳 `AppThemeSettings` 走 `AppPrefs`，
     键 `ui.theme.mode` 与进程内缓存都不变）与 `ThemeFonts { family(context) / changes: Flow<Unit> }`
     （壳 `AppThemeFonts` = `FontRuntime.pick.value.composeFamily(context)` + `FontRuntime.pick.map { }`）。
     **为什么字体接口是「同步初值 + 不带值的变化流」**：组合期第一帧就要拿到家族（B4b 在正文 WebView 上
     踩过「只给流 → 先按系统字体渲染一帧」）；而家族要按 `Context` 解析，流只当**重算信号**，
     值由模块在组合期现取 —— 壳不必把 `Context` 捕获成应用级单例。模块侧用 `produceState` 订阅
     （`collectAsState` 会把 `Flow<Unit>` 的状态类型退化成 `Any`）。
   - **provide 挑到 `:app` 根**：`LocalBrowseStrings provides AppBrowseStrings` 从 `BranchbaseTheme` 移到
     `MainActivity` 的 `setContent` 里、**`BranchbaseTheme` 之外** —— 登录引导（`BrandMoment`）那两份嵌套的
     `BranchbaseTheme` 靠 CompositionLocal 向下流一样读得到；`ThemeWiringTest` 钉住「provide 的位置在
     `BranchbaseTheme` 之前」，`BrowseStringsWiringTest` 钉住「`:ui-kit` 的 `Theme.kt` 里不许再出现它」。
   - **壳接线**：`app/.../ui/theme/ThemeShell.kt`（`AppThemeSettings` + `AppThemeFonts` + `val ThemeMode.labelRes`）；
     `MainActivity` 在 `ThemeRuntime.init` **之前**装两个实现；`ThemeScreen` / `WelcomeScreen` /
     `SubPageScreens` 各加一行 `import com.branchbase.ui.theme.labelRes`（后者已有
     `ui.repository.labelRes`，两个同名扩展属性按接收者类型解析，编译通过）。
   - **依赖**：`:ui-kit` 加 `androidx.core`（`WindowCompat`：状态栏 / 导航栏图标与窗口底色）。
   - **baseline profile**：`withFamily` 的 facade 类从 `BranchbaseFontsKt` 变成 `TypographyFamilyKt`，
     补一条 `HSPLcom/branchbase/ui/theme/TypographyFamilyKt;->**(**)` 保持冷启覆盖（`ThemeKt` 的 FQN 未变）。
   - **测试**：`ThemeModeTest`（4 条纯函数 + 1 条注入接口形状 = **5 条**）随代码搬进模块；
     `:app` 新增 `ThemeWiringTest`（**9 条**：先装再 init、provide 高于主题层、设置页单选 / 太阳图标循环、
     壳提供落盘 / 显示名 / 字体家族、中英字符串、模块侧枚举不含资源、模块不碰 `R` / 偏好存储 / 字体字节 /
     上层模块）；5 个按路径读 `Theme.kt` 的测试跟着改（`BrowseStringsWiringTest` / `FontWiringTest` /
     `UiProfileWiringTest` / `I18nUiTextTest` 改读 `../ui-kit/...`，`ThemeConvergenceTest` 加第三个扫描根）。
     **新条数口径**：`:app` **1674 / 0 / 1 skipped**（1669 − 4 + 9）、`:ui-kit` **12 / 0 / 0**（7 + 5）、
     `:feature-browse` 96、`:core-json` 14、`:editor` 17、`:joblogs` 22、`:downloader` 47、`:imageviewer` 10；
     `:translate` 本机仍有 9 条已知的中文方法名 `NoClassDefFoundError`（不算本单）。
   - **顺手修一处文档数字**：§二 ㉗ 与规格 §8 原写「`MotionLevelWiringTest`（8 条）」，实际是 **9 条**
     （`:app` 总数 1669 是对的）；452 已推送不改写，随本单一起改。

   **本批改变了模块 ABI**（规格 §4.3）：新增公开接口 `ThemeSettings` / `ThemeFonts` + 公开可写属性
   `ThemeRuntime.settings` / `ThemeRuntime.fonts` + 公开扩展 `Typography.withFamily`；
   `ThemeMode` 少一个属性（`labelRes` 改壳侧扩展）。
   验证：本机 `assembleDebug`（5m25s）与 `assemblePerfBeta`（14m7s）分开跑，两个包 `aapt2` 都是
   **versionCode 453**；debug 34,633,845 B、perfBeta **17,625,720 B**；`apk-stats` class_defs **6,286**、
   icons 0、`Lcom/branchbase/*` 11、`baseline.prof` 6,068 B / profm 716 B、四项断言通过；模块源码扫描
   （`:ui-kit/src` + `:feature-browse/src` + `:core-json/src`）0 处 `com.branchbase.R`、0 处 `AppPrefs` /
   `SessionRepository` / `RustBridge`、`:ui-kit` / `:core-json` 0 处实现符号；i18n / EN / variants /
   variant-matrix 四项门禁通过；未改 Rust（cargo test 未跑）。
   **真机冒烟未验**（识屏不可用）。
   **踩点**：① **委托属性不能智能转换** —— `val family by produceState(...)` 之后
   `if (family == null) … family …` 编译不过（`Smart cast to 'FontFamily' is impossible`），先绑局部 `val`；
   ② **`Flow<Unit>` 不能配 `collectAsState`** —— 状态类型会退化成 `Any`，用 `produceState` 把
   「同步初值 + 重算信号」写在一起；③ **provide 挑到根之后，嵌套的主题层靠 CompositionLocal 向下流继承**，
   但钉子要钉「provide 在 `BranchbaseTheme` 之外」，否则哪天有人把它挪回主题层就又反向了；
   ④ **baseline profile 的条目跟 facade 类名走** —— 函数级拆出换了文件名，规则要补一条。

   ㉙ **B5a：Issue 详情只读内容搬进 `:feature-browse`（数据 + 可空写回调 + 两个插槽）**
   （2026-12-05，versionCode 454）：
   B5 的第一单。**B5 由本会话按用户授权（2026-12-05「按符号审完一单做不完可以自己拆」）拆成三单**：
   **B5a = 454**（本条，Issue 详情）、**B5b = 455**（PR / 提交详情）、**B5c = 456**（目标页独占字符串搬进模块 `res`）。
   拆的理由：两个页面的注入面根本不同 —— Issue 的写链路是「评论 / 反应 / 删除 / 关闭 / 重开」（6 个远端端点 +
   本地反应登记表），PR 的是「合并子页 + 拉到本地解决」（`ui.decision` 的决策页 + 本地仓库探测）；
   字符串搬迁还要让 `:app` 与模块混用两套 R 类并过 i18n 门禁。混在一单里，任何一次 CI 红了都定位不到是哪一层。

   - **关键决策（写进文档）**：§4.1 的 `BrowseEngine` / `BrowseCache` / `BrowsePrefs` / `BrowseNavigator`
     到 B5 之前**只有接口、`:app` 侧零实现、零调用方**。B5 不为它们落实现 —— 按规格 §4.2 走
     **「数据 + 回调」**：壳取数（缓存新鲜度、账号命名空间、本地登记表都在 `:app`），模块只渲染；
     不预先发明没有调用方的 API（规格 §6），也不把引擎 / 缓存 / `:translate` / `:imageviewer` / `:editor` 搬进模块。
     这四个接口保持「只有接口」的状态，等 B6 真正有第二个数据源需求时再落实现。
   - **搬进模块**（新文件 `ui/repository/IssueDetailContent.kt`，961 行）：页头（返回 / 复制链接 / ⋮ 菜单 / 分享）、
     状态徽章三态、标题 / 标签 / 指派者 / 里程碑、主帖卡（徽章 + MarkdownBody 或富文本插槽 + 反应行）、
     时间线筛选条、「显示更早的评论」、评论卡（作者 / 协作者徽章、⋮ 菜单、长评折叠、反应行）、事件行、
     加载态与失败态，以及纯函数 `applyReactionDelta` / `needsRichRenderer` / `entryKey` /
     `filterTimeline` / `visibleTimelineEntries`（后三个 `internal`，前两个壳在用所以 public）。
   - **留在 `:app`**（`IssueDetailScreen.kt` 1,494 → 约 700 行）：取数（`PageCache` + `SearchCacheManager` +
     `RustBridge` + `IssueReactionStore` 的 `hydrateMine`）、6 个写端点、乐观更新、吸底输入器
     （`CommentComposer` / 工具栏 / 预览）、删除二次确认框、编辑态的 `PageBackHandler`。
   - **页面 API**：`IssueDetailContent(view: IssueDetailView, onBack, relativeTime, listBottomPadding,
     scrollToEnd, onScrollToEndHandled, actions: IssueDetailActions?, richBody, composer)` ——
     `IssueDetailActions?` 是可空写入口（lite 传 `null` 即只读：反应行不显示「＋」且不可点、
     评论菜单没有编辑 / 删除、任务清单不可勾）；`richBody` / `composer` 两个插槽把 WebView 能力与输入器
     留在壳里。相对时间带复数（`LocalizedText.plural`），模块不碰资源，所以由壳注入（默认原样透出 ISO）。
   - **文案**：模块只出 key —— `BrowseTextKey` 新增 32 个（Issue 详情只读内容用到的全部），
     `BrowseStrings` 增加两个重载（`text(key, vararg args)` 带参数、`text(text: BrowseText)` 模型层文案），
     壳 `browse/BrowseTextShell.kt` 补 32 行穷尽映射、`browse/BrowseStringsShell.kt` 补两个实现。
     **`res` 本单不搬**（B5c）：key 化已经让 lite 壳可以映射到自己的一套资源，物理搬迁只影响资源归属，
     却要让 `:app` 与模块混用两套 R 类 —— 单独一单、单独回滚。
   - **删掉一处死代码**：`CommentShell`（`IssueDetailScreen.kt` 里的 private 组合函数，全仓零调用方）——
     它唯一依赖的 `ReactionRow` 搬进模块后它编不过；为它把 `ReactionRow` 公开成模块 API 更糟（无调用方的公开面）。
   - **依赖**：`:feature-browse` 加 `coil-compose`（作者头像的 `AsyncImage`；只用图片加载，不依赖 `:imageviewer`）。
   - **测试**：模块新增 `IssueDetailContentTest`（**10 条**纯函数：反应增减 / key / 富文本判定 / 筛选 / 首屏 30 条）；
     `:app` 新增 `IssueDetailShellWiringTest`（**4 条**：模块不许碰取数与写端点符号、壳必须接上写入口与插槽、
     模块与壳不同文件名、文案入口三个重载都实现）；3 个按路径读 `IssueDetailScreen.kt` 的源码钉子改读模块
     （`EmphasisSurfaceColorTest` 的筛选 chip、`UiTextResourcesTest` 的状态标签、`SystemBarInsetsTest` 的整页框）。
     **新条数口径**：`:app` **1678 / 0 / 1 skipped**（1674 + 4）、`:feature-browse` **106 / 0 / 0**（96 + 10）、
     `:ui-kit` 12、`:core-json` 14、`:editor` 17、`:joblogs` 22、`:downloader` 47、`:imageviewer` 10；
     `:translate` 本机仍有 9 条已知的中文方法名 `NoClassDefFoundError`（不算本单）。

   **本批改变了模块 ABI**（规格 §4.3）：新增 `IssueDetailContent` / `IssueDetailView` / `IssueDetailActions` /
   `IssueTimelineFilter` / `applyReactionDelta` / `needsRichRenderer` + `BrowseStrings` 的两个重载 + 32 个 key。
   验证：本机 `assembleDebug`（6m39s）与 `assemblePerfBeta`（12m21s）分开跑，两个包 `aapt2` 都是
   **versionCode 454**；debug 34,633,845 B、perfBeta **17,625,720 B**；`apk-stats` class_defs **6,294**、icons 0、
   `Lcom/branchbase/*` 11、`baseline.prof` 5,056 B / profm 729 B、四项断言通过；模块源码扫描
   （`:ui-kit/src` + `:feature-browse/src` + `:core-json/src`）0 处 `com.branchbase.R`、0 处 `AppPrefs` /
   `SessionRepository` / `RustBridge`、0 处取数 / 写端点符号；i18n / EN / variants / variant-matrix
   四项门禁通过；未改 Rust（cargo test 未跑）。**真机冒烟未验**（识屏不可用）。
   **一处数字要记**：`baseline.prof` 从 453 的 6,068 B 变成 5,056 B（`profm` 716 → 729 B）——
   `baseline-prof.txt` 里**没有任何一条规则指向被搬走的类**（只有 `ReadmeWebViewKt`，本单没动它），
   所以不是「规则被丢掉」，而是编译产物随 R8 输出 / dex 布局变化；`apk-stats --require-baseline-profile` 通过。
   **真机冒烟未验**（识屏不可用）。
   **踩点**：① **`@Composable` 的文案不能放进非 `@Composable` 的回调** —— `onLinkClick` / `onCopyCode` /
   `onClick` 里直接调 `s.text(...)` 编译不过（`@Composable invocations can only happen from the context of a
   @Composable function`），要在组合期先把字符串取好；② **`Primer.*` 是 `@Composable` 取值** ——
   `statePillOf` 搬进模块后必须补 `@Composable`（`:app` 里它本来就带着）；③ 源码扫描钉子按字面量命中 KDoc，
   模块 KDoc 里不能写取数 / 写端点符号名；④ 壳侧薄封装必须换文件名（同包同名 → 重复 facade 类）。

   ㉚ **B5b：PR / 提交详情只读内容搬进 `:feature-browse`（数据 + 可空写回调 + 正文插槽；四个共用件的归属裁决）**
   （2026-12-06，versionCode 455）：
   B5 的第二单（B5a = 454 已落地；B5c = 456 搬独占字符串）。范围是 `RepositoryDetailScreens.kt`（803 行）的
   只读部分 —— 函数级拆写链路：合并子页（`ui.decision` 的 `PrMergeScreen`）、「拉到本地解决」真正打开决策页的
   那一步、本地仓库探测、两个分页的「加载更多」请求、四路取数全部留在 `:app`。

   - **关键决策（写进文档）**：三件共用件的归属 + 审计补出的第四件。① `ListPagingFooter`（页脚）搬进模块
     （`ListPagingFooter.kt`，`internal` → public），而 `ListPaging.kt` 的四个分页**纯函数**（`pagedPath` /
     `pageItemCount` / `pageMayHaveNext` / `appendUnique`）**留在 `:app`**：它们是取数与翻页策略（拼 URL /
     判到底 / 追加去重），B5b 的取数整条留在壳里，`:app` 有 6 个文件在用、`ListPagingTest` 直接钉它们的口径；
     规格 §1.2 把 `ListPaging` 整个列进只读清单，那一刀留给 B6。② `DiffLines.kt`（`DiffLineRow`）+
     `BranchDiff.kt`（`parseUnifiedDiff` / `DiffLine` / `DiffLineKind`）整文件搬进模块（前者 `internal` → public）
     —— PR 文件块要在模块里画 diff，而 `:app` 的分支对比 / 冲突详情 / 本地 diff 三处也在用，两侧都要。
     ③ `stateColor` 从 `RepositoryListScreens.kt` **函数级拆出**到模块的 `StateColor.kt`（列表页 B6 才搬）。
     ④ **审计补出**：`Modifier.iconTap`（`IconTap.kt`，`:app` 94 处调用）搬进 `:ui-kit` —— 详情页头搬进模块后要用它，
     而它是纯 Compose 修饰符、只读 `:theme-api` 的 `UiProfileRuntime`，属于共享 UI 底座；`UiProfileWiringTest`
     的扫描路径跟着改。四件都是「两侧都要」才搬，没有为「以后可能用」发明没有调用方的 API（规格 §6）。
   - **搬进模块**（新文件 `ui/repository/PullCommitDetailContent.kt`，673 行）：整页框（系统栏内边距）、页头、
     合并结果横幅、PR 页头（标题 / 状态点 / 合并意图）、两个入口的渲染、描述正文（纯文本那条路）、
     文件变更（可展开看 diff）、评审卡、对话评论卡、两段分页页脚、提交详情的页头 / 文件块 / 逐行 diff，
     以及两个纯函数 `reviewStateKey`（评审结论 → key）与 `diffToneOf`（提交 diff 逐行分类）。
   - **页面 API**：`PullDetailContent(view: PullDetailView, onBack, onLoadMoreFiles, onLoadMoreComments,
     relativeTime, listBottomPadding, actions: PullDetailActions?, body)` 与
     `CommitDetailContent(view: CommitDetailView, onBack, relativeTime, listBottomPadding)` ——
     `PullDetailActions?` 可空（lite 传 `null` 即只读：合并入口与「拉到本地解决」入口**整块不出现**，其余渲染一致）；
     `body` 插槽把描述正文的富文本（WebView 那一套能力）留在壳里，不给则退回纯文本。相对时间带复数，
     模块不碰资源，由壳注入；列表底部留白由壳按悬浮栏实测占高算好传进来（`barAwareBottomPadding(0.dp, …)`，
     与拆之前的 `BranchbaseLazyColumn` 同一口径）。
   - **留在 `:app`**（`RepositoryDetailScreens.kt` 803 → 404 行）：四路取数（缓存直出 + 并行回源）、两个分页请求、
     合并子页与合并成功后的强制回源、本地仓库探测、两条日志锚点（`PR合并`）、`PageBackHandler(mergeOpen)`；
     `ListPaging.kt` 188 → 92 行（只剩四个纯函数）。
   - **文案**：模块只出 key —— `BrowseTextKey` 新增 19 个（PR / 提交详情 14 个 + 分页页脚 5 个），壳
     `browse/BrowseTextShell.kt` 补 19 行穷尽映射；**`res` 本单不搬**（B5c）。壳侧两个扩展属性
     `pullMergeHintRes` / `pullLocalResolveHintRes` 因此没有调用方 → 删掉，`PullDetailModelsTest` 的 6 处断言改成
     「模块 key → 壳资源」（`pullMergeHintKey(...)?.res()`），仍然断言资源 ID，改译文不会假红。
   - **测试**：`BranchDiffTest`（15 条）随 `BranchDiff.kt` 搬进模块；模块新增 `PullCommitDetailContentTest`
     （**6 条**纯函数）；`:app` 新增 `PullDetailShellWiringTest`（**4 条**：模块不许碰取数 / 写链路 / 资源符号、
     壳必须接上写入口与插槽、模块与壳不同文件名、四个共用件的归属）；三个按路径扫源码的钉子改读模块
     （`SystemBarInsetsTest` 的整页框、`GitWorkbenchWiringTest` 的两个入口、`UiProfileWiringTest` 的 `iconTap`）。
     **新条数口径**：`:app` **1667 / 0 / 1 skipped**（1678 − 15 + 4）、`:feature-browse` **127 / 0 / 0**（106 + 15 + 6）、
     `:ui-kit` 12、`:core-json` 14、`:editor` 17、`:joblogs` 22、`:downloader` 47、`:imageviewer` 10；
     `:translate` 本机仍有 9 条已知的中文方法名 `NoClassDefFoundError`（不算本单）。
   - **模块规模**：主源集 16 文件 / 5,538 行 → **21 文件 / 6,579 行**；`:ui-kit` 20 → 21 文件 / 6,245 → 6,301 行。

   **本批改变了模块 ABI**（规格 §4.3）：新增 `PullDetailContent` / `PullDetailView` / `PullDetailActions` /
   `CommitDetailContent` / `CommitDetailView` / `ListPagingFooter` / `stateColor` + `DiffLineRow`（转 public）+
   `BranchDiff.kt` 的全部符号 + 19 个 key。
   验证：本机 `assembleDebug`（8m12s）与 `assemblePerfBeta`（15m50s）分开跑，两个包 `aapt2` 都是
   **versionCode 455**；debug 34,650,233 B、perfBeta **17,625,720 B**（与 454 同体积）；
   `apk-stats` class_defs **6,301**、icons 0、`Lcom/branchbase/*` 11、`baseline.prof` 6,110 B / profm 732 B、
   四项断言通过；模块源码扫描（`:ui-kit/src` + `:feature-browse/src` + `:core-json/src`）0 处 `com.branchbase.R`、
   0 处 `AppPrefs` / `SessionRepository` / `RustBridge`、`:ui-kit` / `:core-json` 0 处实现符号；
   i18n / variants / variant-matrix 三项门禁通过；未改 Rust（cargo test 未跑）。**真机冒烟未验**（识屏不可用）。
   **一处数字要记**：`baseline.prof` 从 454 的 5,056 B 变成 6,110 B（`profm` 729 → 732 B）——
   `baseline-prof.txt` 里没有任何一条规则指向本单搬走或新增的类（`DiffLinesKt` / `BranchDiffKt` /
   `ListPagingFooterKt` / `StateColorKt` / `PullCommitDetailContentKt` / `IconTapKt` 都不在里面），
   变化来自 R8 输出与 dex 布局；`apk-stats --require-baseline-profile` 通过。
   **踩点**：① **`Primer.*` 是 `@Composable` 取值** —— `stateColor` 函数级搬出来时漏了 `@Composable` 就编不过
   （B5a 的 `statePillOf` 同一类）；② **壳侧薄封装必须换文件名**（模块是 `PullCommitDetailContent.kt`、
   壳是 `RepositoryDetailScreens.kt`；页脚是模块的 `ListPagingFooter.kt`、壳的 `ListPaging.kt` 只剩纯函数）；
   ③ 源码扫描钉子按字面量命中 KDoc，模块 KDoc 里不能写取数 / 写端点 / 决策页符号名；
   ④ **`git mv` 之后必须重新 `git add`**（本单 `DiffLines.kt` 就是 `RM`：重命名已暂存 + 搬走后的编辑未暂存）。

    ㉛ **B5c：两个目标页的独占字符串搬进 `:feature-browse` 的 `res`（键分两族；独占键由模块读自己的 `R`）**
    （2026-12-06，versionCode 456）：
    B5 的第三单（B5a = 454、B5b = 455 已落地）。B5a / B5b 把文案 key 化之后口径变了，所以本单**重新审**了
    「独占」：模块现在出 key 的 107 个键里 **62 个独占**（只在模块里渲染）、**45 个共享**
    （`:app` 的页面还在用同一句）。

    - **独占 / 共享的判据（写进文档）**：① `:app` 主源集直接引用 `R.string.<键>`（17 个，含 `action_back` /
      `error_load_failed` / 分页页脚那 4 条）→ 共享；② `:app` 经壳映射渲染（搜索 18 个、仓库页 tab 8 个、
      账号与仓库关系 4 个、`state_completed`）→ 共享；③ 其余只在模块的组合函数 / 模型里渲染 → 独占。
      **模型层那 54 个 key 逐个判过**：评论徽章 5、合并提示 6、时间线事件 13 是独占（只被模块渲染）；
      搜索 18、仓库页 tab 8、关系 4 是共享。
    - **搬了什么**：`feature-browse/src/main/res/values/strings.xml` + `values-en/strings.xml`（各 62 条；
      `values` = 简体中文，与 `:app` 的默认语言一致），`:app` 的两份同步删掉那 62 条 —— 共享键只留一份，
      不复制、不建两套 `strings.xml`（规格 §3.2）。库模块不跑 `generateLocaleConfig`
      （`:downloader` / `:imageviewer` 同款），`check-i18n.py --root .` 按「带 `res/values/strings.xml` 的模块」
      自动覆盖新模块（只多一条「未声明 unqualifiedResLocale」的提示，不影响构建）。
    - **键分成两族（本单的关键决策）**：`BrowseTextKey`（共享，45 个，壳映射）与 `BrowseOwnedKey`
      （独占，62 个，模块读自己的 `com.branchbase.browse.R`），共同实现 `BrowseKey`；
      `BrowseText.key` 的类型随之由 `BrowseTextKey` 变宽为 `BrowseKey`。
      **为什么不是「一个枚举 + 归属标志」**：两族各自要一张**穷尽**的映射表（新增 key 漏映射必须编译不过），
      一个枚举做不到两张都穷尽 —— 哪一边写 `else` 就等于把那条保证丢掉。
    - **模块读文案的唯一入口**：新文件 `browse/BrowseOwnedText.kt` —— `BrowseOwnedKey.res`（穷尽 `when` →
      模块 `R`）+ `browseText(key, vararg args)` / `browseText(text)`，按 key 的族分派：独占键 →
      `stringResource(key.res, *args)`（模块自己的资源），共享键 → `LocalBrowseStrings.current.text(key, *args)`（壳）。
      四个页面文件（`MarkdownBody` / `ListPagingFooter` / `IssueDetailContent` / `PullCommitDetailContent`）
      里约 60 处 `s.text(...)` 改成 `browseText(...)`，页面不再各自读 `LocalBrowseStrings`。
    - **`LocalBrowseStrings` 三个重载只剩一个**：`text(key)` 与 `text(text: BrowseText)` 没有调用方
      （独占键与模型层文案都不再经过壳），按规格 §6 删掉、不留空壳；壳实现 `AppBrowseStrings` 同步只剩
      `stringResource(key.res(), *args)`。
    - **壳侧删掉的死代码**：`CommentItem.badgeRes`、`BrowseText.resolve(context)`、
      `@Composable BrowseText.resolve()`、`BrowseText.res` —— 都因为独占键搬走而没有调用方；
      `BrowseText.toLocalizedText()` 遇到独占键当场 `error`（比静默显示成 key 名好）。
      `:app` 的 `IssueDetailScreen` 两处乐观更新仍构造 `BrowseText(BrowseOwnedKey.TIMELINE_…)` ——
      key 是模块的公开枚举，字符串由模块解析。
    - **测试**：模块新增 `BrowseOwnedTextTest`（2 条：映射表逐键对齐 + 模块 `res` 里只有独占键且中英都齐）；
      `:app` 的 `BrowseTextShellTest` +1（独占键不在壳表、不留在 `:app` 的 `res`、在模块的 `res`）、
      `BrowseStringsWiringTest` +1（模块里只有 `BrowseOwnedText.kt` 引用 `R.string.`）、
      `IssueDetailShellWiringTest` 的「三个重载」那条改成「只剩共享键那一个重载 + 模块入口按族分派」、
      两个接线钉子的禁用清单从 `stringResource(` 改成 `R.string.`（模块现在合法地读自己的 `R`）、
      `UiTextResourcesTest` 的 Issue 状态那条改钉模块的 `res`、`IssueTimelineTest` / `PullDetailModelsTest`
      的资源 ID 断言改成 key 断言（资源存在性由模块侧那两条钉）。
      **新条数口径**：`:app` **1669 / 0 / 1 skipped**（1667 + 2）、`:feature-browse` **129 / 0 / 0**（127 + 2）；
      `:ui-kit` 12、`:core-json` 14、`:editor` 17、`:joblogs` 22、`:downloader` 47、`:imageviewer` 10。

    **本批改变了模块 ABI**（规格 §4.3）：新增 `BrowseKey` / `BrowseOwnedKey`（62 项）/ `browseText` 两个重载；
    `BrowseText.key` 类型变宽；`BrowseStrings` 少两个重载；`CommentItem.badgeKey` / `pullMergeHintKey` /
    `pullLocalResolveHintKey` 的返回类型由 `BrowseTextKey` 变成 `BrowseOwnedKey`。
    验证：本机 `:app:testDebugUnitTest` **1669 / 0 / 1 skipped**、`:feature-browse` **129 / 0 / 0**、`:ui-kit` 12、
    `:core-json` 14、`:editor` 17、`:joblogs` 22、`:downloader` 47、`:imageviewer` 10
    （`:translate` 本机仍有 9 条已知的中文方法名 `NoClassDefFoundError`，不算本单）；
    `assembleDebug`（7m56s）与 `assemblePerfBeta`（11m45s）分开跑，两个包 `aapt2` 都是 **versionCode 456**；
    debug 34,650,229 B、perfBeta 17,625,720 B（与 455 同体积）；`apk-stats` class_defs **6,300**、icons 0、
    `Lcom/branchbase/*` 11、`baseline.prof` 6,101 B / profm 731 B，四项断言通过；
    模块源码扫描（`:ui-kit/src` + `:feature-browse/src` + `:core-json/src`）0 处 `com.branchbase.R`、
    0 处 `AppPrefs` / `SessionRepository` / `RustBridge`、`:ui-kit` / `:core-json` 0 处实现符号；
    模块里只有 `BrowseOwnedText.kt` 引用 `R.string.`（`:app` 的 `BrowseStringsWiringTest` 钉住）；
    i18n（自动覆盖新模块）/ variants / variant-matrix 三项门禁通过；未改 Rust（cargo test 未跑）。
    **真机冒烟未验**（识屏不可用）。
    **踩点**：① **批量替换与断言要按整词** —— 独占键 `ACTION_COPY` 是共享键 `ACTION_COPY_LINK` 的前缀、
    共享键 `ACTION_SHARE` 是独占键 `ACTION_SHARE_ISSUE` 的前缀，脚本替换与「壳表里还有没有这个键」的断言
    都会踩（第一轮编译与第一轮单测各撞一次）；② 库模块的 `R` 字段在 JVM 单测里不可靠，所以模块侧钉子
    按名字对 `res` XML、不比资源 ID；③ 模块现在合法地读自己的 `R` —— 两个接线钉子的禁用清单要从
    `stringResource(` 改成 `R.string.`；④ 共享键 / 独占键各一张穷尽映射表，新增 key 必须在两处都归类（编译期强制）。

   ㉜ **B6a：仓库概览页只读内容搬进 `:feature-browse`（数据 + 可空写回调 + 两个插槽；模块第一次有复数读法）**
   （2026-12-06，versionCode 457）：
   **B6 由本会话按用户 2026-12-05 的授权自行拆成五单（B6a–B6e），B7 顺延到 462** —— 按符号审完，
   B6 原范围（仓库概览 / 列表 / 文件树 / 搜索 / 首页 + 它们的独占字符串）约 8,500 行候选，
   且五个页面的注入面互不相同（概览 = 关系模型 + 头像 + README 持有者；列表 = 8 个取数页 +
   6 个文件共用的顶层辅助 + 四个分页纯函数；搜索 = ViewModel + 选项落盘 + 60 个键；
   首页 = 列表容器 + 页面可见性 effect + 两个 store + 复数；文件查看器 = 1,232 行同一个函数体里的
   编辑器 / 草稿 / 提交 / 13 个决策页）。本单是 B6a。

   - **搬进模块**（新文件 `ui/repository/OverviewContent.kt`，与壳的 `RepositoryOverviewScreen.kt`
     不同文件名）：整页框（底色 / 整屏转圈 / 失败态）、身份卡、星标 / 复刻 / 关注三连、
     README 区块标题与三态、许可证卡、贡献者卡（前 8 位 + 「共 N 位 · 查看全部」）、语言比例条，
     加纯函数 `formatCount`（`internal`，模块单测用）。这 15 个组合函数在壳里原本全是 `private`、
     只在页面函数内被调用 —— 搬走不需要留薄封装。
   - **页面 API（规格 §4.2「数据 + 回调」）**：`OverviewContent(view: OverviewView, actions: OverviewActions?,
     onOpenContributors, readme, avatar, listBottomPadding)`。`OverviewView` 把壳侧关系模型压成三个布尔
     （`starred` / `ignoring` / `forkEnabled` —— 搬关系模型要连判定规则与账号态一起搬）；
     `actions` 传 `null` = 只读页（三枚卡仍显示计数，但不接手势）；`readme` / `avatar` 两个插槽把
     README 渲染器与头像组件留在壳里；`listBottomPadding` 由壳按悬浮栏实测占高算好传进来
     （`barAwareBottomPadding(0.dp, …)`，与拆之前的 `BranchbaseLazyColumn` 同一口径）。
   - **留在 `:app`**（`RepositoryOverviewScreen.kt` 768 → 约 346 行）：会话解析、首帧快照记忆、
     缓存直出与并行回源、README 单独那条依赖分支的 effect、README 渲染器持有者与页面级 `release()`。
     §4.1 的四组接口仍然**不落实现**（与 B5a / B5b 同一决策）。
   - **文案（按 B5c 的判据重新审）**：概览页 22 个键里 **14 个独占**（`label_readme` /
     `state_loading_readme` / `state_no_readme` / `label_license` / `label_none_value` /
     `label_contributors_total` / `action_view_all` / `state_loading_contributors` / `label_languages` /
     `state_loading_languages` / `state_no_language_data` / `action_watch` / `state_ignored` /
     `state_starred`）成对搬进模块的 `res`（`values` / `values-en` 各 62 → 76 条），`:app` 的两份同步删掉；
     **4 个共享键**（`action_star` / `action_fork` / `label_contributors` / `state_no_contributors` ——
     `:app` 的其它页面还在用同一句）加进 `BrowseTextKey` + 壳映射表；`error_load_failed` 复用已有共享键；
     `error_repo_not_found_or_forbidden` 留在 `:app`（它出现在取数 effect 里，不是渲染）。
   - **模块第一次有复数读法**：贡献者行尾的「N 次提交」是复数（中文只有 `other`，英文有 `one` / `other`）。
     新增 `BrowsePluralKey`（共享复数键，壳映射 `R.plurals`）+ `BrowseStrings.plural(key, quantity, vararg args)`
     + 模块的 `browseTextPlural(...)`。**为什么单独一个枚举**：复数键映射的是 `R.plurals` 而不是 `R.string`，
     混进共享键那张穷尽 `when` 就得按标志分派，「漏映射编译不过」这条保证会被 `else` 稀释。
     第一枚**独占**复数键（首页的待处理条数）留到 B6d，按两族键的同一口径加表。
   - **测试**：模块新增 `OverviewContentTest`（2 条纯函数）；`:app` 新增 `OverviewShellWiringTest`
     （4 条：模块不许碰取数 / 写链路 / 关系模型 / 资源符号、壳必须接上数据 + 写入口 + 两个插槽、
     模块与壳不同文件名、15 个组件搬走后壳里不留第二份）、`BrowseTextShellTest` +1（复数键映射到
     `R.plurals` 且中英都齐）；`BranchbaseIconsInventoryTest` 的扫描根加上 `:ui-kit` / `:feature-browse`
     （概览页那 5 个图标搬走后只在模块源码里被引用，只扫 `app/` 会误判成「名单里的图标没有任何引用」）。
     `RepoOverviewLoadTest` / `ReadmeLifecycleTest` 钉的是取数 effect 与页面级 `release`，两条都仍在壳里、一行未改。
     baseline profile 补一条 `OverviewContentKt`（条目跟 facade 类名走）。

   **本批改变了模块 ABI**（规格 §4.3）：新增 `OverviewView` / `OverviewActions` / `OverviewContent` /
   `BrowsePluralKey` / `browseTextPlural`；`BrowseStrings` 多一个 `plural` 方法；`BrowseTextKey` +4、
   `BrowseOwnedKey` +14。
   验证：本机 `:app:testDebugUnitTest` **1674 / 0 / 1 skipped**、`:feature-browse` **131 / 0 / 0**、`:ui-kit` 12、
   `:core-json` 14、`:editor` 17、`:joblogs` 22、`:downloader` 47、`:imageviewer` 10
   （`:translate` 本机仍有 9 条已知的中文方法名 `NoClassDefFoundError`，不算本单）；
   `assembleDebug`（4m14s）与 `assemblePerfBeta`（11m34s）分开跑，两个包 `aapt2` 都是 **versionCode 457**；
   debug 34,650,233 B、perfBeta 17,625,720 B；`apk-stats` class_defs **6,305**、icons 0、
   `Lcom/branchbase/*` 11、`baseline.prof` 6,139 B / profm 732 B，四项断言通过；
   模块源码扫描（`:ui-kit/src` + `:feature-browse/src` + `:core-json/src`）0 处 `com.branchbase.R`、
   0 处 `AppPrefs` / `SessionRepository` / `RustBridge`、`:ui-kit` / `:core-json` 0 处实现符号；
   模块里只有 `BrowseOwnedText.kt` 引用 `R.string.`（`:app` 的 `BrowseStringsWiringTest` 钉住）；
   `check-i18n.py --root .`（`:app` 2,222 / 2,219 条 100%、`:feature-browse` 76 / 76）、
   `variants-test.sh`、`variant-matrix.py --check`、`check-commit-en.sh` 四项门禁通过；未改 Rust（cargo test 未跑）。
   **真机冒烟未验**（识屏不可用）。
   **踩点**：① **图标清单钉子的扫描根要跟着搬** —— `BranchbaseIconsInventoryTest` 原来只扫 `app/src/main`，
   概览页那 5 个图标（空心星 / 眼睛划掉 / 许可证 / 代码 / 贡献者）搬走后只在模块源码里被引用，
   被误判成「名单里的图标没有任何引用」；本单把扫描根加上 `../ui-kit/src/main` 与 `../feature-browse/src/main`；
   ② **源码扫描按字面量命中，连标识符里的子串都算** —— `ownerAvatarUrl` 会命中「模块不许出现 `Avatar`」，
   那条断言改成整词（`Regex("\\bAvatar\\b")`）；③ **只读页的写入口是「不接手势」而不是「禁用态」** ——
   三枚动作卡同时是星标 / 复刻 / 关注三个计数，画成禁用态会把「只读」误读成「出错」；
   ④ **复数键单独一张表**，不要给共享键枚举加 `isPlural` 标志。

   ㉝ **B6b：仓库列表页的行 / 卡级只读渲染搬进 `:feature-browse`（行卡 + 相对时间 + 三个整文件；8 个取数页留壳）**
   （2026-12-06，versionCode 458）：
   B6 的第二单。`RepositoryListScreens.kt`（1,958 行）里没有任何远端 / 本地写端点，但八个页面 composable
   都是「取数 + 渲染」同体（会话解析 + 缓存直出与回源 + 分页请求 + 写权限判定 + 日志），所以只搬**行 / 卡级**：
   壳给数据与回调，模块只画。

   - **搬进模块**：
     - 新文件 `ui/repository/ListRows.kt`（与壳的 `RepositoryListScreens.kt` **不同文件名**）——
       整屏转圈 `ListLoading` / 空态 `ListEmpty` / 失败卡上的出路按钮 `AccessAction`、
       状态短名 `stateLabelKeyOrNull` + `stateLabelOf`、文件树的「上一层」行 `ParentFolderRow`（含 `PARENT_ROW_KEY`）、
       面包屑 `BreadcrumbBar` + `CrumbFlow`（自定义 `Layout` 折行）、`FileTreeRow` + `formatBytes`、
       `IssueRow` / `PullRow` / `CommitRow` / `WorkflowRow` / `NewReleaseButton` / `ReleaseRow` /
       `ReleaseChip` / `ReleaseTagChip` / `UserRow` / `ForkRow`；
     - 新文件 `ui/repository/RelativeTime.kt` —— 相对时间的**真源**：`JUST_NOW_MS` / `RelativeTime`（三种形态）/
       `relativeTimeOf`（纯函数，返回键）/ `relativeTimeText`（组合函数）。原来那个函数返回「资源 ID + 参数」的
       壳侧文案模型，模块造不出来；现在逻辑只有一份，壳里还需要那个形态的 5 个调用点走薄封装 `shortTime`
       （只做键 → 壳资源的映射，**调用点一行未改**）；
     - 整文件搬：`ListPaging.kt`（四个分页纯函数 + `LIST_PAGE_SIZE`，`internal` → **public**；B5b 时留在壳里，
       规格 §1.2 把它整个列在只读清单里，它只依赖 `org.json`）、`DetailScaffold.kt`（三处文案改读键）、
       `RepoAccessKind.kt`（纯类型 + 纯函数）。壳里那三份同名文件已 `git rm`（同包同名 → 重复 facade 类）。
   - **留在 `:app`**（`RepositoryListScreens.kt` 1,958 → 1,349 行）：八个取数页（代码 / 议题 / PR / 提交 /
     工作流 / 发布 / 星标复刻关注 / 当前用户的关注者）+ `RepositorySettingsContent`、`sessionInfo` /
     `sessionWithToken` / `markdownToHtml` / `openInBrowser` / `pendingDraftPaths` / `loadFailure` /
     `ListForceGate` / `logFileTree`、失败卡 `ListError`（它要探测令牌权限、读壳的访问提示，
     依赖 `repoAccessHint` / `scopeVerdict*` / `engineErrorText` / `RepoAccessActions` 四个 `:app` 符号）、
     `peopleListErrorText` / `userPeopleErrorText`。§4.1 的四组接口仍然**不落实现**。
   - **文案（按 B5c 的判据重新审）**：**4 个独占键**（`nav_up_one_level` 上一层行的读屏标签 /
     `suffix_asset_count` 发布行尾的附件数 / `state_open` / `state_draft` —— 搬完之后 `:app` 主源集不再引用）
     成对搬进模块的 `res`（`values` / `values-en` 各 76 → 80 条），`:app` 的两份同步删掉；
     **7 个共享键**进 `BrowseTextKey` + 壳映射（`action_new_release` / `label_latest_release` /
     `label_prerelease` / `label_draft` / `state_closed` / `state_merged` / `relative_just_now` ——
     发布详情 / 编辑页、Issue 详情、合并流程、首页 / 通知 / 个人页还在用同一句）；
     **3 个复数键**进 `BrowsePluralKey`（`relative_minutes` / `relative_hours` / `relative_days`）。
     `DetailScaffold` 的三处文案（返回 / 加载失败 / 重试）本来就是共享键，只把读法改成 `browseText`。
   - **测试**：模块 +19 条 —— `ListPagingTest`（7）与 `RepoAccessKindTest`（6）随代码搬、`StateLabelTest`（3）
     改成断键、新增 `RelativeTimeTest`（3，断言键与数量，不依赖系统时钟）；
     `:app` 新增 `ListRowsShellWiringTest`（4 条：模块不许碰取数 / 写链路 / 失败判定 / 资源符号、
     壳必须把每种行卡都接上且取数仍在壳里、模块与壳不同文件名、行卡搬走后壳里不留第二份）;
     四颗按路径扫源码的钉子改根或改断言：`PullDetailShellWiringTest` 第四条（它原本钉「分页纯函数留在壳里」，
     B6b 改成钉模块）、`SystemBarInsetsTest`（`DetailScaffold.kt` 改读模块）、`BreadcrumbWiringSourceTest`
     （4 条改读模块的 `ListRows.kt`，调用点那条仍读壳）、`CodeFolderBackTest`（「上一层」那条拆成壳 + 模块两处读）。
     baseline profile 补一条 `ListRowsKt`（条目跟 facade 类名走）。
   - **`RepoAccessHint.kt` 的裁决**：它卡在「`:app` 怎么解析模块独占键」（`browseText` 是 `internal`）。
     本单不搬它，也不为它预先公开一个没有调用方的解析入口（规格 §6）—— 它的 4 个键只有壳在用，
     留 `:app` 的 `res` 与 `LocalizedText` 现状即可；真要搬的那一单再决定公开哪个入口。

   **本批改变了模块 ABI**（规格 §4.3）：新增 `ListRows.kt` / `RelativeTime.kt` 的全部符号、
   `ListPaging.kt` 的四个纯函数与 `LIST_PAGE_SIZE`（转 public）、`DetailScaffold.kt` / `RepoAccessKind.kt`
   的全部符号；`BrowseTextKey` +7、`BrowsePluralKey` +3、`BrowseOwnedKey` +4。
   验证：本机 `:app:testDebugUnitTest` **1662 / 0 / 1 skipped**（1674 − 随代码搬走的 16 + 新增 4）、
   `:feature-browse` **150 / 0 / 0**（131 + 19）、`:ui-kit` 12、`:core-json` 14、`:editor` 17、`:joblogs` 22、
   `:downloader` 47、`:imageviewer` 10（`:translate` 本机仍有 9 条已知的中文方法名 `NoClassDefFoundError`，不算本单）;
   `assembleDebug`（6m19s）与 `assemblePerfBeta`（11m47s）分开跑，两个包 `aapt2` 都是 **versionCode 458**；
   debug **34,650,229 B**、perfBeta **17,625,720 B**（与 455–457 同体积）；`apk-stats` class_defs **6,309**、
   icons 0、`Lcom/branchbase/*` 11、`baseline.prof` 6,106 B / profm 733 B，四项断言通过；模块源码扫描（`:ui-kit/src` + `:feature-browse/src` + `:core-json/src`）
   0 处 `com.branchbase.R`、0 处 `AppPrefs` / `SessionRepository` / `RustBridge`；
   模块里只有 `BrowseOwnedText.kt` 引用 `R.string.`；`check-i18n.py --root .`、
   `variants-test.sh`、`variant-matrix.py --check`、`check-commit-en.sh` 四项门禁通过；未改 Rust（cargo test 未跑）。
   **真机冒烟未验**（识屏不可用）。
   **踩点**：① **`shortTime` 这类「返回壳侧文案模型」的共用件不能原样搬** —— 模块造不出带壳资源 ID 的对象，
   要么改成返回键（真源搬进模块、壳留薄封装映射），要么继续由壳注入；本单取前者，
   壳里 5 个调用点（含两处注入模块页面的 `relativeTime = ::shortTime`）因此零改动；
   ② **同一族键会分到两族** —— 状态短名四个里「开启 / 草稿」搬完只在模块渲染（独占），
   「已关闭 / 已合并」壳里另有调用点（共享），判据是「`:app` 主源集是否还直接引用」而不是「是不是同一族」;
   ③ **独占键搬走后 `:app` 的测试引用也要一起搬**（`StateLabelTest` 断的是壳的资源 ID），
   否则「键还在 `:app` 的 `res` 里」与「独占键不许留在 `:app`」两条钉子互相打架；
   ④ **按路径扫源码的钉子要跟着搬**：`DetailScaffold.kt` / `ListRows.kt` / `ListPaging.kt` 三份文件的路径都变了，
   壳里只剩「调用它」那一行。

    ㉞ **B6c：搜索页的只读渲染搬进 `:feature-browse`（行卡 + 选项抽屉 + 6 个模型 + 5 个 `parse*`；取数容器留壳）**
    （2026-12-06，versionCode 459）：
    B6 的第三单。`SearchScreen.kt`（2,257 行）是一个大 composable：会话解析、缓存直出与回源、请求序号、
    分页请求、选项落盘、保留状态、结果点击派发与日志全在函数体里（规格 §1.4 的「只读写混装」），
    所以只搬**行 / 卡级与抽屉**：壳给数据与回调，模块只画；解析函数与结果模型跟着行卡一起搬（它们只依赖
    `org.json` 与模块已有的真源）。

    - **搬进模块**：
      - 新文件 `ui/search/SearchRows.kt`（与壳的 `SearchScreen.kt` **不同文件名**）—— 顶部搜索卡 `SearchCard` +
        选项入口 `OptionsEntry`、选项徽标条 `BadgeStrip` / `BadgeSlot` / `BadgeRetainer` / `OptionBadge`、
        结果计数条 `ResultCountBar`（单位由资源 ID 改成模块的 `BrowseText`）、加载骨架 `SearchSkeleton`、
        仓库 / 用户 / 议题行卡 `SearchItemCard`（+ `SearchLeadingIcon` / `MineBadge`）、
        代码结果卡 `CodeResultCard`（+ `CodeBlock` / `LanguagePill` / `MatchCountPill`）、
        `PullCard`（+ `StatusBadge`）/ `CommitCard` / `TopicCard`、底部三态页脚 `SearchPagingFooter`；
        纯声明 `searchTypeRole` / `fileIcon` / `typeIcon` / `buildCodeText` / `findStringEnd` / `codeKeywords` /
        `formatCount` / `langColor`；六个结果模型 `SearchItem` / `CodeResult` / `MatchRange` / `PullResult` /
        `CommitResult` / `TopicResult` 与五个 `parse*`（`private` → **public**）；
      - 新文件 `ui/search/SearchOptionsContent.kt` —— 选项抽屉 `SearchOptionsSheet`（四维矩阵的分段 / 行卡 /
        输入行 `AdvancedOptionRow` / `OptionRow` / `LanguageDot`）、搜索卡上的徽标折算 `optionBadges`
        （**从吃 `Context` 的非组合函数升成 `@Composable`**，读 `browseText`）、两张纯表 `sortOptions` /
        `advancedFilters`（后者壳的 `buildSearchQuery` / `searchCacheKey` 也在用 → public）；
        `sortLabelRes` / `advancedFilterLabelRes` 改成返回键的 `sortLabelKey` / `advancedFilterLabelKey`。
    - **留在 `:app`**（`SearchScreen.kt` 2,257 → 493 行）：取数容器 —— 会话解析、`SearchCacheManager` 缓存直出与回源、
      `SearchViewModel` 保留状态与请求序号、`SearchOptionStore` 选项落盘、`doSearch` / `loadMore` / `openTarget`、
      五类结果 state、根 `Column` 与抽屉接线、`pagingFooter` 局部扩展、错误文案解析 `friendlySearchError` 与日志。
      `BranchbaseLazyColumn` / `Logger` 只在容器里，模块不碰。§4.1 的四组接口仍然**不落实现**。
    - **形变图标是插槽**：高级筛选行左侧的加号 ⇄ 减号原来直接调壳的 `AnimatedMorphIcon` + `MorphIcons.PlusMinus`。
      形变台账住在 `ui/theme/morph/`（另一单的范围），本单不搬也不依赖它：`AdvancedOptionRow` /
      `SearchOptionsSheet` 多一个 `toggleIcon: @Composable (expanded: Boolean) -> Unit` 形参，
      壳在容器里传那一段 lambda；「这条筛选有没有填值」决定图标颜色，模块经 `LocalContentColor` 交给插槽。
    - **文案（按 B5c 的判据重新审）**：**46 个独占键**成对搬进模块的 `res`（`values` / `values-en` 各 80 → 126 条），
      `:app` 的两份同步删掉 —— 其中 **10 个原本是共享键**（结果计数两条 / 加载更多进度 / 搜索页 Tab 的 7 个展示名），
      搬完页面后只在模块里渲染；**5 个共享键**进 `BrowseTextKey` + 壳映射（`action_clear_search` /
      `action_search` / `action_done` / `label_language` / `label_all_languages` —— 壳的页面与模块共用同一句）。
      五种空态与「输入关键词」那 **6 个键只有壳的取数容器在读**，按规格 §6（不预先发明没有调用方的 API）
      **不进** `BrowseTextKey`：它们留在 `:app` 的 `res`，壳照旧 `stringResource`。
      `SearchType.labelKey` 的类型由 `BrowseTextKey` 变窄为 `BrowseOwnedKey`；
      壳的 `SearchTextShell.kt` 删掉 `resultCountText` / `loadMoreText` / `SearchType.labelRes` / `unitKeyOf`
      （主源集零调用方，按规格 §6 不留空壳），只剩 `friendlySearchError`。
    - **顺手修的那一处既有缺陷**：`unitKeyOf` 只登记了 `label_results` / `label_code_results`，而容器给 PR / 提交 /
      话题三类传的是 `label_pull_results` / `label_commit_results` / `label_topic_results` —— 运行期会
      `IllegalStateException`（那三类一搜就崩）。改成传键之后这个缺陷自然消失。
    - **测试**：`:app` 新增 `SearchRowsShellWiringTest`（4 条：模块不许碰取数 / 写链路 / 形变台账 / 资源符号 +
      形参必须是插槽、壳必须把每种行卡 / 抽屉 / 骨架 / 页脚 / 徽标 / 5 个 `parse*` 都接上且取数仍在壳里、
      模块与壳不同文件名、只读渲染搬走后壳里不留第二份）；`SearchTypeRoleTest`（2 条）随代码搬进模块；
      `SearchQueryTest` −1、`SearchPagingTest` −2（壳的两个薄封装删掉后，那三条断资源 ID 的用例随代码搬进模块的
      `SearchQueryTextTest`，改成断 `BrowseOwnedKey`）；四颗按路径 / 按清单的钉子改根或改断言：
      `ImeInsetsTest`（`SearchScreen.kt` 从两个清单删掉，22 → 21 个输入框文件）、`MorphWiringTest`
      （形变那段仍读壳，抽屉 / 分段 / 浮层卡 / 页脚那几条改成读模块的两个文件）、`LargeTextLayoutTest`
      （`heightIn(min = 28.dp)` 改读模块的 `SearchOptionsContent.kt`）、`I18nUiTextTest`（19 个键离开 `:app` 的
      `res`，从两个清单里删掉）；`BrowseTextShellTest` 的「嵌套参数递归转换」改用两个仍是共享的键。
      baseline profile 补 `SearchRowsKt` / `SearchOptionsContentKt` 两条（条目跟 facade 类名走）。

    **本批改变了模块 ABI**（规格 §4.3）：新增 `SearchRows.kt` / `SearchOptionsContent.kt` 的全部符号
    （六个结果模型与五个 `parse*` 转 public）、`SearchOptionsSheet` 的 `toggleIcon` 形参、`advancedFilters`（转 public）、
    `BrowseTextKey` +11、`BrowseOwnedKey` +46；`SearchType.labelKey` 的类型由 `BrowseTextKey` 变窄为 `BrowseOwnedKey`；
    `SearchItem.meta` 的类型由 `LocalizedText?` 变成 `BrowseText?`（议题的 `state` 判别值改走新增的 `rawMeta`）。
    验证：本机 `:app:testDebugUnitTest` **1661 / 0 / 1 skipped**（1662 − 随代码搬走的 2 − 删掉的 3 + 新增 4）、
    `:feature-browse` **152 / 0 / 0**（150 + 2）、`:ui-kit` 12、`:core-json` 14、`:editor` 17、`:joblogs` 22、
    `:downloader` 47、`:imageviewer` 10（`:translate` 本机仍有 9 条已知的中文方法名 `NoClassDefFoundError`，不算本单）;
    `assembleDebug`（6m11s）与 `assemblePerfBeta`（16m42s）分开跑，两个包 `aapt2` 都是 **versionCode 459**；
    debug **34,650,229 B**、perfBeta **17,625,720 B**（与 455–458 同体积）；`apk-stats` class_defs **6,309**、
    icons 0、`Lcom/branchbase/*` 11、`baseline.prof` 6,095 B / profm 733 B，四项断言通过；模块源码扫描（`:ui-kit/src` +
    `:feature-browse/src` + `:core-json/src`）0 处 `com.branchbase.R`、0 处 `AppPrefs` / `SessionRepository` / `RustBridge`、
    0 处 `SearchCacheManager` / `SearchOptionStore` / `SearchViewModel` / `viewModel(` / `Logger` / `BranchbaseLazyColumn`；
    `:feature-browse` 里只有 `BrowseOwnedText.kt` 引用 `R.string.`；`check-i18n.py --root .`（`:app` 2,172 条 /
    模块 126 条）、`variants-test.sh`、`variant-matrix.py --check` 三项门禁通过；未改 Rust（cargo test 未跑）。
    **真机冒烟未验**（识屏不可用）。
    **踩点**：① **审计说 `buildCodeText`「标了 `@Composable` 却没有任何组合调用」不成立** —— 它读的
    `CodeSyntax.*` 是主题令牌的 `@Composable @ReadOnlyComposable` getter，去掉注解编译不过，所以保留；
    ② **壳侧文案薄封装删掉时，`:app` 的测试引用要一起处理**（`SearchQueryTest` / `SearchPagingTest` 断的是
    壳的资源 ID），否则测试源集编译不过；③ **按路径扫源码的钉子要跟着搬**：`ImeInsetsTest` 只扫 `:app` 的
    `src/main`，模块里的输入框不在它的射程内（清单从 22 改 21），`MorphWiringTest` 则要按「文件集合」统计，
    不能整文件计数；④ **同前缀的符号要按整词比**：模块的 `SearchOptionsSheet` / `SearchOptionsContent.kt`
    与壳的 `SearchOptions` 数据类同前缀，禁词清单里那一条必须用 `\bSearchOptions\b`；⑤ **形变这类壳侧能力
    改插槽时，「颜色由谁决定」要留在模块**（经 `LocalContentColor` 交给插槽），否则壳的 lambda 拿不到行内的值。

    ㉟ **B6d：首页 / 常用仓库页的只读内容搬进 `:feature-browse`（常用仓库页 5 个组件 + 模型 / 解析 / 两枚小件 + `TodoState.kt` 整文件；取数与页面骨架留壳）**
    （2026-12-06，versionCode 460）：
    B6 的第四单。`HomeScreen.kt`（1,167 行）与 `FrequentReposScreen.kt`（565 行）是两个大 composable：
    会话解析、缓存直出与回源、三路计数、预取、日志、置顶选择与折叠记忆的读写、页面骨架全在函数体里
    （规格 §1.4 的「只读写混装」），所以只搬**行 / 卡级与抽屉 + 模型 + 解析**：壳给数据与回调，模块只画。

    - **搬进模块**：
      - 新文件 `ui/home/FrequentRepoRows.kt`（与壳的 `FrequentReposScreen.kt` **不同文件名**）——
        右上角计数徽标 `SelectionBadge`、行尾对勾 `PinCheckIcon`、抽屉信息徽标 `DrawerChip`、
        「首页置顶仓库」抽屉 `SelectedReposSheet`、可置顶的仓库行 `PinnableRepoRow`
        （壳里原本全是 `private`，本体要调 → 转 **public**）；
      - 新文件 `ui/home/HomeRows.kt`（与壳的 `HomeScreen.kt` **不同文件名**）—— 两个模型
        `RepoSummary`（`internal` → public）/ `Activity`（`private` → public）、两个解析 `parseRepoList`（`internal` → public）/
        `parseActivities`（`private` → public）、两枚小件 `RepoBadges`（`internal` → public）+ 私有的 `RepoBadge` /
        `ActivityItem`（`private` → public）、共用的语言色映射 `langColor`（`internal` → public）；
      - `ui/home/TodoState.kt` 整文件 `git mv`（67 行，零 import，5 个声明全是 public）。
    - **为什么 `Activity` + `ActivityItem` 必须跟着 `parseActivities` 一起搬**：`parseActivities` 在非组合里造
      `LocalizedText(R.string.home_activity_*)`，模块造不出带壳资源 ID 的 `LocalizedText`；改成
      `BrowseText(BrowseOwnedKey.HOME_ACTIVITY_*, listOf(actor, repoName))` 之后 `Activity.text` 的类型变成
      `BrowseText`，而模块的 `browseText` 是 `internal`、壳的 `BrowseText.toLocalizedText()` 遇到独占键会当场
      `error` → 留壳的渲染函数读不了它。`ActivityItem` 改用模块已有的 `relativeTimeText`（B6b 落的相对时间真源），
      壳里那份私有的 `relativeTime` 随之删掉；`parseRepoList` 依赖的计数格式化不复制 —— 直接用
      `OverviewContent.kt` 里逐字相同的 `internal fun formatCount(n: Long)`。
    - **`langColor` 原样搬，不换 `LanguageColors.of`**：两者不是逐分支相同（`langColor` 多一支
      `"Dart" -> 0xFF00B4AB`，`LanguageColors.of("Dart")` 落到灰），换掉会有行为变化。
    - **留在 `:app`**（`HomeScreen.kt` 1,167 → 984 行、`FrequentReposScreen.kt` 565 → 226 行）：会话解析、
      缓存直出与回源、三路计数、预取、日志、置顶选择与折叠记忆的读写、页面骨架（搜索栏 / 问候 / 待处理 /
      进行中 / 区块标题 / 仓库卡 / 空态 / 标题栏与边缘渐隐）；`FrequentRepoStore.kt` / `TodoFoldStore.kt`
      整文件（含 `MY_REPOS_PATH`，子页在用）。四个「硬阻塞」（列表容器 / 页面可见性 effect / 头像组件 /
      任务记录）的引用点全在留壳的本体里，本单零工作量。§4.1 的四组接口仍然**不落实现**。
    - **文案（按 B5c 的判据重新审）**：**13 个独占键**成对搬进模块的 `res`（`values` / `values-en` 各 126 → 139 条），
      `:app` 的两份同步删掉（常用仓库页抽屉与徽标 6 句 + 仓库徽标的「私有」+ 活动列表 6 句）；
      **2 个共享键**进 `BrowseTextKey` + 壳映射（`action_remove` / `state_no_repo_description` —— 壳的发布编辑 /
      仓库卡 / 个人页 / 子页还在用同一句）；`action_fork` 复用已有的共享键，只改读法。
      **本单没有独占复数键**：`home_todo_pending` 的唯一引用点在留壳的 `TodoHead` 里，模块零调用方，
      按规格 §6 不为它预先建表（交接单与规格 §5 原先写的「模块第一枚独占复数键」按实测收回）。
    - **测试**：`:app` 新增 `HomeRowsShellWiringTest`（4 条：模块不许碰取数 / 落盘 / 资源符号 + 三个整词禁词、
      壳必须把 5 个组件 + `RepoBadges` + `langColor` + 两个 `parse*` + `ActivityItem` 都接上且取数仍在壳里、
      模块与壳不同文件名、只读内容搬走后壳里不留第二份）；`MyReposSourceTest` / `TodoStateTest` 留在 `:app`
      一行未改（转 public 后照样编译）；按路径钉 `HomeScreen.kt` / `FrequentReposScreen.kt` 的钉子
      （`PrefsSplitTest` / `StartupMarkerTest` / `LargeTextLayoutTest` / `ThemeContrastTest` / `BaselineProfileTest`）
      本体留壳，一行未改。baseline profile 补 `HomeRowsKt` / `FrequentRepoRowsKt` / `TodoStateKt` 三条
      （条目跟 facade 类名走）。

    **本批改变了模块 ABI**（规格 §4.3）：新增 `FrequentRepoRows.kt` / `HomeRows.kt` / `TodoState.kt` 的全部符号
    （12 个符号转 public）、`BrowseTextKey` +2、`BrowseOwnedKey` +13；`Activity.text` 的类型由 `LocalizedText`
    变成 `BrowseText`。
    验证：本机 `:app:testDebugUnitTest` **1665 / 0 / 1 skipped**（1661 + 新增 4）、`:feature-browse` **152 / 0 / 0**、
    `:ui-kit` 12、`:core-json` 14、`:editor` 17、`:joblogs` 22、`:downloader` 47、`:imageviewer` 10
    （`:translate` 本机仍有 9 条已知的中文方法名 `NoClassDefFoundError`，不算本单）;
    `assembleDebug`（5m53s）与 `assemblePerfBeta`（14m46s）分开跑，两个包 `aapt2` 都是
    **versionCode 460**；debug **34,650,229 B**、perfBeta **17,625,720 B**；`apk-stats` class_defs
    **6,309**、icons 0、`Lcom/branchbase/*` 11、`baseline.prof` 6,114 B /
    profm 732 B，四项断言通过；模块源码扫描（`:ui-kit/src` + `:feature-browse/src` + `:core-json/src`）
    0 处 `com.branchbase.R`、0 处 `AppPrefs` / `SessionRepository` / `RustBridge`、0 处 `BranchbaseLazyColumn` /
    `PageResumeEffect` / `TaskRecord` / `PrefsJsonCache` / `FrequentRepoStore` / `TodoFoldStore` / `Logger`
    （`RepositoryModels.kt` 的 KDoc 里有一处既有命中，不是本单改的文件）；`:feature-browse` 里只有
    `BrowseOwnedText.kt` 引用 `R.string.`；`check-i18n.py --root .`（`:app` 2,159 条 / 模块 139 条）、
    `variants-test.sh`、`variant-matrix.py --check` 三项门禁通过；未改 Rust（cargo test 未跑）。
    **真机冒烟未验**（识屏不可用）。
    **踩点**：① **搬「模型 + 解析」时，渲染它的那枚小件要一起搬** —— 解析函数换成模块的文案模型之后，
    留壳的渲染函数读不了独占键（壳的 `toLocalizedText()` 遇到独占键当场 `error`），本单因此把
    `ActivityItem` 一起搬进来；② **搬公开 data class 到模块后跨模块智能转换会失效**（B3 的 `Crumb.target`
    那条再次应验）—— 壳的 `RepoCard` 里 `if (repo.language != null)` 编译不过，先绑局部 `val` 再判空；
    ③ **模块 KDoc 不许写实现符号名**（源码扫描按字面量命中）—— `TodoState.kt` 整文件搬进模块后，那句
    「见 `TodoFoldStore`」必须改掉；④ **「模块不许碰 X」的钉子要留 `:app`，且禁词清单里不能出现被别的扫描
    当违规的字面量**（写上 `.optString(` / `Regex(` 会被 `JsonNullConventionTest` / `RegexHoistTest` 自触发）；
    ⑤ **禁词要按整词比**（头像组件 / 系统提示 / 任务记录三个词是整词禁）；⑥ `git mv` 之后必须重新 `git add`。

     ㊱ **B6e：文件查看器的只读块搬进 `:feature-browse`（结果条 + 行号锚点解析 + 只读正文 + 顶栏；`FileViewerScreen` 整页本体留壳）**
     （2026-12-06，versionCode 461）：
     B6 的最后一单。`RepositoryFileViewer.kt`（1,530 行）里 `FileViewerScreen` 是一个 1,232 行的函数体：
     取数与缓存、编辑面、草稿与防抖落盘、敏感扫描、三条提交路、本地 git 工作台、13 个决策页、
     提交模式弹窗与返回守卫全在函数体里（规格 §1.4 的「只读写混装」），所以只搬**四块只读内容**。

     - **搬进模块**（新文件 `ui/repository/FileViewerReadOnly.kt`，与壳的 `RepositoryFileViewer.kt` **不同文件名**）：
       - 结果条 `FeedbackBar`（`private` → **public**，签名零改：只收 `text` / `ok` / `onDismiss` / `modifier` ——
         它本来就只吃文案与语气，不认识壳那个反馈类型、不碰资源、不读 `Context`）；
       - 行号锚点解析 `parseLineRange`（纯函数；唯一调用点在模块的只读正文里，保持 `private`，壳里那份删掉）；
       - 只读正文 `FileViewerReadOnlyBody`（转圈 / 失败文案 / 带行号的代码行列表）与顶栏 `FileViewerTopBar`
         （返回 + 文件名 + 可选「编辑」入口 + `actions` 插槽）—— 这两块原本是函数体里的**内联代码**，
         按「函数级拆分而非整文件移动」拆成具名组合函数，壳在原位调它们。
     - **列表容器换成裸 `LazyColumn` + `itemsIndexed`**（`:app` 那个带悬浮栏清障的包装容器模块不能用），
       **但「给悬浮底栏留白」这个行为不丢**：壳算好 `contentPadding` 传进去
       （`PaddingValues(bottom = barAwareBottomPadding(0.dp, LocalFloatingBarReservedHeight.current))`，
       与包装容器的默认口径一致）。行渲染逐字照搬（高亮底 `CodeSyntax.MatchBg` / 行号 `CodeSyntax.LineNo` /
       正文 `Primer.TextPrimary` / 等宽 / `line.ifEmpty { " " }`）。
     - **留在 `:app`**（`RepositoryFileViewer.kt` 1,530 → **1,419** 行）：`FileViewerScreen` 整页本体 —— 取数与缓存、
       编辑面、草稿与防抖落盘、敏感扫描、三条提交路、本地 git 工作台、13 个决策页、提交模式弹窗、返回守卫；
       全部反馈写入（28 处 `feedback = Feedback(`，都在非组合回调里用 `context.getString`）、
       反馈条的停留时长与自动收起、编辑态顶栏的「保存」（经 `actions` 插槽放回去）、
       草稿恢复检测那几步（经 `onEdit` 回调）。四个 `internal` 纯函数（`stagedDraftPaths` / `contentSha` /
       `putContentSha` / `shouldAutosaveDraft`）被 `:app` 的 `FileEditorDraftTest` 直接调用，必须留 `:app`。
       壳那一处 `FeedbackBar` 调用点保留 `Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(...)`
       （`align` 需要壳的 `BoxScope`）。
     - **文案**：**本单没有独占键** —— 四个只读块里只有「返回」（已有的共享键）与「编辑」；
       **共享键 +1**（`action_edit`，壳的发布页与本页的 git 气泡还在用同一句）→ `BrowseTextKey` 53 → **54**
       + 壳 `BrowseTextShell.kt` 的穷尽 `when`。其余 40 来个键只在留壳的写链路 / 取数里用，模块不渲染，
       按规格 §6 不进任何表。`RepoAccessHint.kt` 仍不搬（B6b 的裁决：不为它预先公开「壳解析模块独占键」的入口）。
     - **与交接单的出入**（都是落地时按事实定的）：① 交接单说「只读代码行块与顶栏只读形态」可直接搬 ——
       它们是**内联代码**，只能函数级拆出（`FileViewerReadOnlyBody` / `FileViewerTopBar`）；
       ② 交接单把列表容器写成「换裸 `LazyColumn`」—— 落地成「裸容器 + 壳算 `contentPadding`」，
       否则「给悬浮底栏留白」这个行为会丢；③ 交接单说「29 处 `Feedback(...)` 写入」—— 实测是 **28 处**
       `feedback = Feedback(`（30 处 `Feedback(` 构造），一个字都没动。
     - **测试**：`:app` 新增 `FileViewerReadOnlyShellWiringTest`（4 条：模块不许碰编辑器 / 写链路 / 资源符号 +
       整词禁词、壳必须把四块都接上且写链路仍在壳里、模块与壳不同文件名、只读块搬走后壳里不留第二份）；
       `FileEditorDraftTest` 的「反馈条本身要存在」改成读模块文件；`FileViewerThemeTest` 两条改根
       （色值那条同时扫壳与模块）；`EmphasisSurfaceColorTest` 的结果条断言改读模块文件
       （壳里已无 `Primer.Gray900`，原断言会红）；`FileEditorWiringTest` / `GitBubbleModeTest` /
       `GitWorkbenchWiringTest` / `GitPanelStageTest` / `SystemBarInsetsTest` / `BackConsumptionTest` /
       `CacheIoSourceTest` 钉的都是留壳的本体，一行未改。baseline profile 补 `FileViewerReadOnlyKt` 一条。

     **本批改变了模块 ABI**（规格 §4.3）：新增 `FileViewerReadOnly.kt` 的全部符号（`FeedbackBar` 转 public）、
     `BrowseTextKey` +1（53 → 54）。
     验证：本机 `:app:testDebugUnitTest` **1669 / 0 / 1 skipped**（1665 + 新增 4）、`:feature-browse` **152 / 0 / 0**、
     `:ui-kit` 12、`:core-json` 14、`:editor` 17、`:joblogs` 22、`:downloader` 47、`:imageviewer` 10；
     `assembleDebug`（5m41s）与 `assemblePerfBeta`（14m53s）分开跑，两个包 `aapt2` 都是
     **versionCode 461**；debug **34,666,617 B**、perfBeta **17,625,720 B**；`apk-stats` class_defs
     **6,309**、icons 0、`Lcom/branchbase/*` 11、`baseline.prof` 6,095 B /
     profm 728 B，四项断言通过；模块源码扫描（`:ui-kit/src` + `:feature-browse/src` + `:core-json/src`）
     0 处 `com.branchbase.R`、0 处 `AppPrefs` / `SessionRepository` / `RustBridge`、`:feature-browse` 的 `src/main`
     里只有 `BrowseOwnedText.kt` 引用 `R.string.`；新文件 `FileViewerReadOnly.kt` 里
     `BranchbaseLazyColumn` / `BranchbaseCodeEditor` / `FilePage` / `DraftInfo` / `Feedback`（整词）/ `Logger` /
     `PageCache` 全部 0 处（按整词口径扫整个模块时，另有 5 行**既有**命中在别的文件里：
     `PullCommitDetailContent.kt` 的 `mergeFeedback` ×2、`SearchRows.kt` 的 `rememberPressFeedback` ×2、
     `SearchQuery.kt` KDoc 里的 `PageCache`，都不是本单改的文件）；`check-i18n.py --root .`
     （`:app` 2,159 条 / 模块 139 条，3 条提示）、`variants-test.sh`、`variant-matrix.py --check` 三项门禁通过；
     未改 Rust（cargo test 未跑）。**真机冒烟未验**（识屏不可用）。
     **踩点**：① **内联代码要函数级拆出时，插槽比「搬一半」稳** —— 顶栏的编辑态「保存」用
     `actions` 插槽放回壳、草稿恢复检测留在壳的 `onEdit` 回调里，模块一个写符号都不沾；
     ② **「模块不能用的容器」不等于「行为可以丢」** —— 包装容器里的悬浮栏清障改由壳算 `contentPadding`
     传进来，口径逐字对齐它的默认值；③ **搬走一块后，按路径钉它的断言会红** ——
     `EmphasisSurfaceColorTest` 那条钉的是结果条（`Primer.Gray900`），搬走后壳里一个都不剩，必须改读模块文件；
     ④ **可空组合插槽的写法**：`actions = if (editing) ({ … }) else { null }`
     （带括号的 lambda，期望类型 `(@Composable () -> Unit)?`）；
     ⑤ **模块 KDoc 不许写实现符号名**（源码扫描按字面量命中）—— 新文件的 KDoc 里只写「壳那个包装容器」，
     不写它的类名；⑥ `BrowseTextKey` / `BrowseTextShell.kt` 文件头里过期的条数（53）已按实测改成 **54**。

     ㊲ **B7a：模块不再向壳要它自己已经有的东西 + 模块内删重复（相对时间形参、计数条的语义色与单位、模块里抄的第二份语言色与计数格式化）**
     （2026-12-06，versionCode 462）：
     B7（`:app` 依赖倒置 + 删重复 + 包名收敛）按本会话的授权拆成三单：**B7a = 462（本条）**、
     **B7b = 463**（`ui/theme/morph/` 整包搬进 `:ui-kit` 并收回 `toggleIcon` 插槽）、
     **B7c = 464**（`:ui-kit` / `:theme-api` 包名收敛）。B7a 先按符号把「壳还在给模块什么」审了一遍，
     结论是**壳里已经没有死封装**（B5c / B6c 删干净了），真正剩下的倒置债只有两处，加上模块内部三处重复。

     - **① 删掉三个内容页的 `relativeTime: (String) -> LocalizedText` 形参**（`IssueDetailContent` /
       `PullDetailContent` / `CommitDetailContent`）。模块自己的 `RelativeTime.kt` 早就是相对时间的真源
       （`relativeTimeOf` 出键、`@Composable relativeTimeText` 读键），B6b 起的行卡与首页活动都直接读它；
       三个详情页却还在收壳注入的「资源 ID + 参数」形态的函数。删形参后 7 处 `.resolve()` 改成
       `relativeTimeText(...)`，壳的 3 处 `relativeTime = ::shortTime` 注入点随之删掉。
       阈值与资源逐条相同（`relative_just_now` + `relative_minutes|hours|days`，解析失败原样透出），
       两条读法最终都落到 `pluralStringResource(key.res(), quantity, *args)`，**行为零变化**。
       顺带把 `LocalizedText` 彻底赶出模块公开面 —— 那两个文件里 `LocalizedText` / `resolve` 的 import
       只为这个形参而存在，删完模块主源集里 `LocalizedText` 的**代码引用归零**（只剩 5 处既有 KDoc 提到
       `:ui-kit` 的那个模型）。壳的 `shortTime` 保留：工作流页 / 发布页 / 凭据页（嵌进另一句话里）
       三个调用点仍需要「资源 ID + 参数」这个形态。
     - **② 计数条的语义色与结果单位改由模块按类型自己算**：`ResultCountBar(shown, total, unit, role)`
       → `ResultCountBar(type, shown, total)`。原来 5 处调用点每一处都在传 `role = searchTypeRole(type)`
       —— 那是模块自己的函数 —— 以及壳里用模块的键拼出来的 `unit`；现在模块内部按 `type` 取两者
       （新私有 `resultUnitOf`：代码 / PR / 提交 / 主题各一句，其余共用通用的「结果」），条的画法逐字未动。
     - **③ 模块内删重复**：`SearchRows.kt` 的私有 `langColor`（16 个分支 + `else` 与 `:theme-api` 的
       `LanguageColors.of` 逐条相同）与私有 `formatCount`（与 `OverviewContent.formatCount` 逐字相同）删掉，
       改走那两份唯一真源；`SearchOptionsContent.kt` 的 `languages` 从 9 个「名字 + 颜色字面量」改成 9 个名字，
       颜色取 `LanguageColors.of`。**`HomeRows.langColor` 保留** —— 它的 `Dart` 是 `0xFF00B4AB`，
       `LanguageColors.of` 会退回灰色，是真实行为差异，不是抄错。
     - **文案**：`LABEL_RESULTS` / `LABEL_CODE_RESULTS` 两个结果单位改由模块渲染（壳不再拼 `unit`），
       按「谁独占谁拥有」转成**独占键**：`BrowseTextKey` 54 → **52**、`BrowseOwnedKey` 139 → **141**、
       `BrowsePluralKey` **4** 不变；两条字符串成对搬进模块 `res`（各 139 → **141** 条，zh / en 逐字照搬），
       `:app` 的 `res` 同步删掉（2,159 → **2,157** / 2,156 → **2,154**）；壳的 `BrowseTextShell.kt` 删两臂、
       模块的 `BrowseOwnedText.kt` 加两臂。
     - **测试**：`:app` 的 `IssueDetailShellWiringTest` / `PullDetailShellWiringTest` 把「壳必须注入
       `relativeTime = ::shortTime`」改成「壳不许再注入、模块入口不许再带这个形参」；
       `SearchRowsShellWiringTest` 把「壳必须传 `searchTypeRole(type)`」「模块必须有私有 `formatCount` /
       `langColor`」改成反向断言（壳不许自己算语义色、模块不许再抄一份语言色与计数格式化、
       语言色必须走 `LanguageColors.of`）；模块的 `SearchQueryTextTest` 跟着改成独占键。条数不变。
     - **与交接单的出入**：交接单把 `friendlySearchError`（`SearchTextShell.kt`）列为待清理的壳侧薄封装 ——
       审完**保留**：它有 2 处主源集调用点，`:app` 的 `SearchQueryTest` / `SearchPagingTest` 还按编译期调它，
       内联掉只会让取数容器更吵，不减任何耦合。`RepoAccessHint.kt` 仍不搬（B6b 的裁决复核后仍成立：
       它那 4 个键在 `:app` 里没有第二个引用点，其实是独占的，而壳解析不了模块独占键）；
       `BrowseContracts` 的 5 个零调用方接口也不删（那是 444 的记录，留给 `:appLite` 那一单定）。

     **本批改变了模块 ABI**（规格 §4.3）：三个内容页各少一个形参、`ResultCountBar` 换签名、
     `BrowseTextKey` −2 / `BrowseOwnedKey` +2。
     验证：本机 `:app:testDebugUnitTest` **1669 / 0 / 1 skipped**、`:feature-browse` **152 / 0 / 0**、
     `:ui-kit` 12、`:core-json` 14、`:editor` 17、`:joblogs` 22、`:downloader` 47、`:imageviewer` 10
     （八项与 461 逐条相同）；`assembleDebug`（7m34s）与 `assemblePerfBeta`（16m54s）分开跑，
     两个包 `aapt2` 都是 **versionCode 462**；debug **34,650,233 B**、perfBeta **17,625,720 B**；
     `apk-stats` class_defs **6,307**（461 是 6,309，−2 随 R8 输出变化，未逐类核对）、icons 0、
     `Lcom/branchbase/*` 11、`baseline.prof` 6,053 B / profm 721 B（`baseline-prof.txt` 一行未改），
     四项断言通过；模块源码扫描（`:ui-kit/src` + `:feature-browse/src` + `:core-json/src`）
     0 处 `com.branchbase.R` / `AppPrefs` / `SessionRepository` / `RustBridge`，`:ui-kit` 与 `:core-json` 里
     `TranslateHost` / `ImageHost` / `ImageViewerDialog` / `TranslateRuntime` 0 处，`:feature-browse` 的
     `src/main` 里只有 `BrowseOwnedText.kt` 引用 `R.string.`（141 处 = 141 个独占键）；
     `check-i18n.py --root .`（`:app` 2,157 条 / 模块 141 条，3 条提示）、`check-commit-en.sh --since 2026-12-01`
     （68 个提交）、`variants-test.sh`、`variant-matrix.py --check` 四道门禁通过；未改 Rust（cargo test 未跑）。
     **真机冒烟未验**（本会话未获授权操作实体手机）。
     **踩点**：① **「壳传给模块的东西」要先问模块是不是已经自己有** —— 相对时间与语义色都是模块早就有的真源，
     壳的注入参数只是历史遗留；② **删重复前要逐条比对**（`HomeRows.langColor` 的 `Dart` 就是不能合的那一处）；
     ③ **键的归属跟着「谁渲染」走**：壳不再拼 `unit` 之后那两个单位键就只剩模块读，按判据必须转独占并搬 `res`，
     否则 `:appLite` 会白背两句；④ 461 的 debug APK 比 460 大 16,388 B，本单回到 **34,650,233 B**（与 460 逐字节同体积）
     —— 印证「签名块 / zip 噪声」的判断；⑤ 文件头 / KDoc 里的键数与「为什么壳还留着薄封装」的理由要跟着改
     （`BrowseText.kt` 54 → 52 / 139 → 141、`BrowseTextShell.kt` 54 → 52、`RelativeTime.kt` 的注入理由已删）。

     ㊳ **B7b：`ui/theme/morph/` 整包搬进 `:ui-kit`，并收回 B6c 接的 `toggleIcon` 插槽**
     （2026-12-06，versionCode 463）：
     B6c 把搜索页的只读渲染搬进 `:feature-browse` 时，高级筛选行左侧那枚「加号 ⇄ 减号」形变图标留在壳里
     （`ui/theme/morph/`，6 文件 / 1,576 行），模块只能经 `toggleIcon` 插槽向壳要。本单把台账搬进 `:ui-kit`
     —— 它本来就只依赖 `:ui-kit` 的 `AnimatedStateIcon` 与 `BranchbaseIcons`，零 `:app` 耦合、零 `R`、
     零硬编码颜色 —— 插槽随之收回。

     - **搬进 `:ui-kit`**（`ui-kit/src/main/java/com/branchbase/ui/theme/morph/`，包名与文件名都不变，
       6 个文件**逐字节照搬**）：`MorphGeometry.kt` 447 + `MorphIcon.kt` 160 + `MorphIcons.kt` 94 +
       `MorphParsing.kt` 398 + `MorphPlan.kt` 430 + `MorphSpring.kt` 47 = **1,576 行**。
       无 facade 撞类、无新 Gradle 依赖（`:ui-kit` 已有 `:theme-api` + Compose BOM + ui + material3 + coroutines）。
     - **测试随搬 8 个文件 / 52 条**：7 个用了 `internal` 符号（`MorphAnalyzer` / `MorphSampling` / `MorphGate` /
       `MorphParsing` / `Polyline` / `normalize` / `mapIndex` / `approximately` / `bboxHeight`）的必须进 `:ui-kit`
       （`:app` 跨模块读不到 `internal`），`MorphSpringTest` 是模块纯断言、按「纯函数断言随代码搬」的惯例一起搬。
       `MorphWiringTest` 是接线 / 源码扫描钉子，**留在 `:app`**。`:app` 1669 → **1617 / 0 / 1 skipped**、
       `:ui-kit` 12 → **64 / 0 / 0**，其余六个模块不变。
     - **收回插槽**：模块 `SearchOptionsSheet` 与 `AdvancedOptionRow` 的
       `toggleIcon: @Composable (expanded: Boolean) -> Unit` 形参删掉，`AdvancedOptionRow` 在原来那层
       `CompositionLocalProvider(LocalContentColor provides if (value != null) Primer.Blue500 else Primer.IconSecondary)`
       里直接调壳原来传的那段代码（逐字照搬）：
       `AnimatedMorphIcon(pair = MorphIcons.PlusMinus, target = expanded, tint = LocalContentColor.current, modifier = Modifier.size(14.dp))`
       —— 「这条筛选有没有填值」决定颜色的口径不变。壳的 `SearchScreen.kt` 删掉整个 `toggleIcon = { … }` 实参，
       以及随之未使用的 5 个 import（`LocalContentColor` / `AnimatedMorphIcon` / `MorphIcons` / `size` / `dp`）。
     - **钉子跟着翻**：`SearchRowsShellWiringTest` 的禁词清单去掉 `AnimatedMorphIcon` / `MorphIcons`
       （模块现在合法地用它们），插槽断言改成「模块必须真的渲染形变组件并引用 `MorphIcons.PlusMinus`、
       模块里不许再有 `toggleIcon`、壳里不许再有 `toggleIcon` 与 `MorphIcons.PlusMinus`」；
       `MorphWiringTest` 的扫描路径改读 `../ui-kit/src/main/java/com/branchbase/ui/theme/morph/MorphIcon.kt`，
       「壳里恰好一处 `MorphIcons.PlusMinus`」翻转成「模块里必须引用、壳里不许引用」；
       `MoreBubble.kt` 仍然用 `AnimatedMorphIcon` / `MorphIcons.MoreOpen`，那四条断言原样保留。
     - **文案 / 键**：本单不动任何键（`BrowseTextKey` 52 / `BrowseOwnedKey` 141 / `BrowsePluralKey` 4，
       模块 `res` 两份各 141 条）；`baseline-prof.txt` 里没有形变条目，一行未改。
     - **与交接单的出入**：交接单把这一单写成「B7 可以考虑整包搬 `:ui-kit`（搬完就能收回插槽）」——
       落地时确认它比预想的更干净：6 个文件的 `com.branchbase` import 只有两个（都是 `:ui-kit` 自己的），
       所以是**逐字节搬 + 删一个形参**，没有需要改可见性的符号。

     **本批改变了模块 ABI**（规格 §4.3）：`SearchOptionsSheet` 少一个形参、`:ui-kit` 新增 6 个文件的全部符号。
     验证：本机 `:app:testDebugUnitTest` **1617 / 0 / 1 skipped**（1669 − 随搬的 52 条）、
     `:feature-browse` **152 / 0 / 0**、`:ui-kit` **64 / 0 / 0**（12 + 52）、`:core-json` 14、`:editor` 17、
     `:joblogs` 22、`:downloader` 47、`:imageviewer` 10；`assembleDebug`（6m42s）与 `assemblePerfBeta`（19m11s）
     分开跑，两个包 `aapt2` 都是 **versionCode 463**；debug **34,650,229 B**（462 是 34,650,233，−4 B）、
     perfBeta **17,625,720 B**（与 462 逐字节同体积）；`apk-stats` class_defs **6,307**、icons 0、
     `Lcom/branchbase/*` 11、`baseline.prof` 6,053 B / profm 721 B，四项断言通过；模块源码扫描
     0 处 `com.branchbase.R` / `AppPrefs` / `SessionRepository` / `RustBridge`，搬过去的 6 个文件里
     0 处 `R.` 与 0 个十六进制颜色字面量（`MorphIcon.kt:106` 的 KDoc 代码示例里出现过一次 `Primer.IconSecondary`，
     是注释不是依赖）；`check-i18n.py --root .`（3 条提示）、`variants-test.sh`、`variant-matrix.py --check` 通过；
     未改 Rust（cargo test 未跑）。**真机冒烟未验**（本会话未获授权操作实体手机）。
     **踩点**：① **「模块经插槽向壳要的东西」在台账搬进共享底座后要一并收回** —— 插槽是 B6c 的临时桥，
     留在那里就等于把「模块不依赖壳」这条保证写死在形参上；② **搬整包前先数它的 `com.branchbase` import**
     （本单只有两个、都在 `:ui-kit` 自己家里，所以是零改动搬）；③ 用 `internal` 符号的测试必须跟着搬，
     留在 `:app` 会编译不过（跨模块读不到 `internal`）；④ 搬走后壳的 import 要清到「本单新变成未使用」为止
     （本单 5 个），本来就未使用的那些仍不夹带；⑤ 钉子要**翻面**而不是删掉 ——
     「壳里恰好一处」变成「模块里必须有一处、壳里不许有」，否则回退成插槽时没人拦。

     ㊴ **B7c：`:ui-kit` / `:theme-api` 包名收敛（`:ui-kit` → `com.branchbase.uikit*`、`:theme-api` → 扁平 `com.branchbase.theme`）**
     （2026-12-06，versionCode 464）：
     B7 的最后一单。B1 / B2a / B2b 起，模块搬走了代码却留着 `:app` 的 Kotlin 包名，于是 `com.branchbase.ui.theme`
     等包在两三个模块里同时存在（split package）。本单把两个共享底座的包名收敛到它们自己的 namespace 上。

     - **映射（决策）**：`:ui-kit` 的 `com.branchbase.ui` → `com.branchbase.uikit`（10 个文件）、
       `.icons` → `com.branchbase.uikit.icons`（1）、`.navigation` → `com.branchbase.uikit.navigation`（1）、
       `.theme` → `com.branchbase.uikit.theme`（9 个主源集 + 2 个测试）、
       `.theme.morph` → `com.branchbase.uikit.theme.morph`（B7b 搬进去的 6 个主源集 + 8 个测试）；
       `:theme-api` 的 `com.branchbase.ui.theme` → **扁平 `com.branchbase.theme`**（5 个文件）——
       不是按「子路径镜像」机械推出来的 `com.branchbase.theme.theme`。**共 42 个文件搬目录、42 个 `package` 声明改写。**
     - **按符号改 import，不按包前缀改**：`com.branchbase.ui.theme` 这个包**仍然存在**（`:app` 的
       `AppIcon` / `Avatar` / `BranchbaseFonts` / `MotionShell` / `ThemeShell` 5 个主源集 + 11 个测试，
       以及 `:feature-browse` 的 `ReadmeFontWeb.kt`），所以机械替换会打断 `:app` 自己的符号
       （`Avatar` / `AppIcon` / `composeFamily` / `MotionLevel.labelRes` / `ThemeMode.labelRes` /
       `WENKAI_*` / `userFontWebUrl` 等）。做法是**先从两个模块的 42 个文件里抽出 143 个顶层声明**，
       再只改写命中这些 FQN 的 `import` 与全限定内联引用：**547 条 import / 130 个文件**
       （`:app` 445 条 / 104 文件、`:feature-browse` 78 / 16、`:ui-kit` 24 / 10）+ 9 处全限定内联引用
       （`MainActivity.kt:87,88`、`SettingsKeys.kt:79,202,203,208`、两处 KDoc 链接）。
     - **补上「同包解析」消失后的 import（40 条）**：这些文件原来靠「同包」白拿模块的符号，改名后必须显式 import ——
       `:app` 主源集的 `MotionShell.kt` / `ThemeShell.kt` / `Avatar.kt` / `ImeInsets.kt` / `NavigationShell.kt`，
       `:app` 测试里 `com.branchbase.ui.theme` 那 11 个文件中的 6 个（其余 5 个只在字符串字面量里提到符号，
       不需要 import）、`com.branchbase.ui` 的 `LoadStateTest`、`com.branchbase.ui.icons` 的
       `BranchbaseIconsInventoryTest`、`com.branchbase.ui.theme.morph` 的 `MorphWiringTest`，
       以及 `:ui-kit` 自己的 4 个 theme 文件（要补 `:theme-api` 的 `Primer` / `UiProfileRuntime` 等）。
     - **非 Kotlin 引用**：`app/src/main/baseline-prof.txt` **6 条**（`ThemeKt` / `ThemePaletteKt` / `MotionKt` /
       `TypographyFamilyKt` / `LocalizedTextComposeKt` / `CardDrawerKt` —— 文件头写明「不存在的类会让
       `compile*ArtProfile` 失败」，所以漏一条就是构建失败）；`tools/icons/generate.py` 3 处
       （生成的 `package` 行、默认输出路径、文件头路径）；**21 颗按路径钉模块的钉子**（15 个测试文件、25 处路径字符串，
       含 `ImeInsetsTest` 那条「只有 `ImeVisibility.kt` 碰 `WindowInsets.ime`」的精确列表断言）；
       6 个 Gradle 文件里 16 处现在说谎的注释（**只改注释**，没碰 `namespace` 与依赖）；5 处 KDoc `[FQN]` 链接。
     - **先修盲区再改名**：`ThemeConvergenceTest` 的 `:ui-kit` 扫描根原来**没有存在性断言** ——
       `walkTopDown()` 遇到不存在的路径会静默返回空，它那两条断言（「浅色专属取值」「6 位十六进制」）会**空过**，
       `:ui-kit` 就成了没人扫的盲区。改名前先给三个根各加一条 `assertTrue(root.isDirectory)`，再把 `:ui-kit` 根改成
       `../ui-kit/src/main/java/com/branchbase/uikit`。
     - **本轮不收敛的**（留给 `:appLite` 那一单）：`:feature-browse` 的 `com.branchbase.ui.repository` / `.search` /
       `.home` 与 `:core-json` 的 `com.branchbase.core` —— 它们要动的是 `:app` 里 63 个 `ui.repository` 文件的
       **同包非限定引用**，风险与本轮不同量级。`com.branchbase.ui` 与 `com.branchbase.ui.icons` 现在是
       **只有 `:app` 测试源**的包（5 + 1 个文件），`com.branchbase.ui.theme` 仍由 `:app` 与 `:feature-browse` 共用。

     **本批改变了模块 ABI**（规格 §4.3）：两个模块全部公开符号的 FQN 变了（签名一个没动）。
     验证：本机 `:app:testDebugUnitTest` **1617 / 0 / 1 skipped**、`:feature-browse` **152 / 0 / 0**、
     `:ui-kit` **64 / 0 / 0**、`:core-json` 14、`:editor` 17、`:joblogs` 22、`:downloader` 47、`:imageviewer` 10
     —— 八项与 463 逐条相同（改名不改行为，21 颗路径钉子全绿）；`assembleDebug`（4m59s）与 `assemblePerfBeta`（8m46s）
     分开跑，两个包 `aapt2` 都是 **versionCode 464**；debug **34,650,292 B**、perfBeta **17,625,720 B**
     （与 462 / 463 逐字节同体积）；`apk-stats` class_defs **6,309**（463 是 6,307）、icons 0、`Lcom/branchbase/*` 11、
     `baseline.prof` 6,042 B / profm 744 B，四项断言通过；模块源码扫描 0 处 `com.branchbase.R` / `AppPrefs` /
     `SessionRepository` / `RustBridge`，`:feature-browse` 的 `src/main` 里只有 `BrowseOwnedText.kt` 引用 `R.string.`；
     `check-i18n.py --root .`（3 条提示）、`variants-test.sh`、`variant-matrix.py --check` 通过；未改 Rust。
     **真机冒烟未验**（本会话未获授权操作实体手机）。
     **踩点**：① **split package 收敛必须按符号改 import** —— 只要目标包名还存在于别的模块（`com.branchbase.ui.theme`
     就还在），按包前缀的机械替换就会打断那些模块自己的符号；② **「同包解析」是 import 改写工具的盲区**，
     40 条要补的 import 全在这里，最容易被误诊成「模块坏了」；③ **baseline profile 的条目跟 facade 类名走** ——
     6 条漏改一条就是 `compile*ArtProfile` 失败；④ **按目录扫源码的钉子先补存在性断言再改路径**，
     否则它从「拦得住」退化成「静默空过」；⑤ **两个新根包已经作为 namespace 存在**（各有生成的 `R` / `BuildConfig`），
     两个模块的源码里 0 处 `R` / `BuildConfig` 引用，所以搬进去不会撞，但搬完要复核。

     ㊵ **底栏全局统一为悬浮形态：实心悬浮胶囊 + 凸起滑块包裹选中项，三处整宽占位栏删除**
     （2026-12-06，versionCode 465）：
     起点是一句设计问题（「除了流式布局还有什么布局」），落到实际需求是「默认底栏全局统一样式」：
     非玻璃形态改成悬浮、选中响应从「换图标颜色」改成「包裹选中动画」。原来三处底栏各有两套形态
     （玻璃 / 整宽），整宽那套里仓库页只有图标变色、个人页是原地淡入的淡蓝胶囊 —— 切换时都看不出
     「从哪来、到哪去」。

     - **① 壳子只剩悬浮形态**：删掉 `NavigationShell` 的 `floating` 参数与占位分支（`Column`：内容区 +
       栏各占一行），三处调用点不再各传一次开关；系统手势条内边距全仓只剩悬浮槽位一处（栏自己不再取），
       页面贴底件与列表尾部留白一律读 `LocalFloatingBarReservedHeight`
       （`BranchbaseLazyColumn` 取 `max(原留白, 栏高 + 16dp)`）。
     - **② 新增实心悬浮栏 `ui/navigation/FloatingBar.kt`**：`Gray150` 栏面 + `Float` 档阴影；滑块是
       **凸起白色胶囊** + `Subtle` 档阴影 —— 浅色板里 `canvas` 与 `canvasSubtle` 同为纯白，白滑块压在
       白栏上只剩阴影可读，所以栏面用 `Gray150`、深色下滑块换更亮的 `Gray200`，「凸起」由
       **面的明度差 + 阴影**两件事一起给。滑块宽 `min(48dp, 格宽 − 8dp)`、高 34dp
       （`FloatingBarSpec.PillInset = 4dp`）；位置与显隐都是 tween（220ms / 180ms，过
       `MotionRuntime.duration`，关闭档当帧到位），只在 `graphicsLayer {}` 里读；无选中
       （`selectedBarSlot` = -1，仓库页的 ⋮ 子页 / 设置页）时淡出、不压任何一格。
       **图标选中与否都是 `IconPrimary`**：选中只由「被滑块裹住」表达，方向感由滑块的位移给；
       滑块不接手势（画在图标行**之下**），所以不需要玻璃栏那条「滑块必须始终跟着真实选中项走」的硬约束。
       主界面薄包装 `FloatingNavigationBar.kt` 与 `GlassNavigationBar` 一一对应（角标 / 读屏名 / 选中判据）。
     - **③ 删除三处整宽栏**：`BranchbaseNavigationBar`（M3 压缩版）、`RepoBottomBar`、个人页整宽分支与
       `ProfileNavItem` / `BottomTab`；`CountBadge` 独立成 `ui/navigation/CountBadge.kt` 供两种材质共用。
       仓库页 `GlassRepoBar` + `RepoBottomBar` 合成 `RepoBar(glass)`、个人页 `ProfileBubbleNavigationBar`
       收成 `ProfileNavigationBar(glass)`：槽位、⋮ 手柄、菜单项、高亮判据只有一份，最后一步按材质分叉。
       设置里的开关语义从「换形态」收窄为「换材质」，两句说明改写（14 / 15 字，仍在 22 字钉子内）。
     - **④ 宽距收紧**（真机装第一版后用户反馈「符合预期，但想砍一砍宽距」）：手机单格上限 96 → **72dp**、
       中/大屏 120 → **96dp**、压缩基准 88 → **72dp**（压缩比跟着上限走，槽位少时恰为 1、图标仍 22dp）、
       滑块宽上限 56 → **48dp**。结果：主界面 2 槽位整条栏 198 → **150dp**、个人页 4 槽位 392 → **294dp**、
       仓库页 6 槽位不变（铺满可用宽、每格 55dp、滑块 47dp）；触摸目标仍 ≥55×48dp。
       改的是版式引擎，玻璃材质那一档跟着变窄 —— 两种材质始终同宽。
     - 验证：`:app:testDebugUnitTest` **2119 例**（底栏 / 布局 / 设置 / i18n 相关全绿；另有 9 例
       `:translate` 的 `NoClassDefFoundError … wrong name` 为既有环境问题，与本单无关，单独重跑同样复现）；
       `assembleDebug` 通过（debug **34,709,690 B**）；`check-i18n.py --min-coverage 100` 通过。
       新增钉子 `FloatingBarWiringTest`(4)；改动钉子：`GlassBackdropTest`（第四条改成「手势条内边距只由
       壳子补一处」、第九条改成「三处都接两种材质且壳子没有第二种形态」）、`FloatingLayeringTest`、
       `SystemBarInsetsTest`、`ResidualMotionRuntimeTest`（角标路径改 `CountBadge.kt`）、
       `AdaptiveLayoutPolicyTest`（150 / 390 / 198）、`GlassBarWiringTest` 与 `I18nUiTextTest` 的措辞与清单。
       未改 Rust（cargo test 未跑）。**真机**：用户装 debug 包（`com.branchbase.beta`）实测两版
       （464 布局 / 465 收紧宽距）并确认「符合视觉预期」。
     - **踩点**：① 用户口中的「流式 / 固定 / 自适应」不是并列的三种布局，而是「尺寸策略 × 容器结构」两维；
       ② 选中态用「一枚移动的滑块」而不是「每格各自变色」，才带得出方向感，也才不需要给图标换色；
       ③ 白滑块在浅色板上必须配非白栏面，否则只剩阴影可读；④ 滑块画在图标行之下，
       就不需要玻璃栏那条「滑块必须跟着真实选中项」的硬约束 —— 手势与视觉层可以彻底分开。

     ㊶ **删掉 §4.1 的零调用方接口（`BrowseContracts` 整文件：5 个公开类型）**
     （2026-12-06，versionCode 466）：
     B7 三单收官后的第一单清理。`feature-browse/.../browse/BrowseContracts.kt`（73 行）整文件删除 ——
     `BrowseEngine`（`get` / `getWithHeaders`）、`CachedJson`（`data` + `fresh`）、`BrowseCache`（`read` / `write`）、
     `BrowsePrefs`（`darkTheme` / `translateEnabled` / `readmeHeight`）、`BrowseNavigator`（5 个 `open*`）。

     - **为什么删**：444 落它时文件自己的 KDoc 就写着「只有接口，没有实现，也没有调用方……B4 起按真实调用收敛
       （规格 §6：不预先加没有调用方的能力）」；B4–B6 实际走的是 §4.2 的「壳取数、模块只渲染」，B5a 明确记
       「不为它们落实现」。到本单全仓仍然**零实现 / 零调用方 / 零测试**（只有 `settings.gradle.kts` 与
       `feature-browse/build.gradle.kts` 两处注释提到），`baseline-prof.txt` 里也没有条目。
       规格 §6「不预先加没有调用方的能力」与 §4.3「公开 API 小而稳」都指向删。
     - **形状也不合用**：`BrowsePrefs` 只有三个字段、`BrowseNavigator` 写死 5 个 GitHub 目的地、
       `BrowseEngine` 约定「给路径返 JSON 原文」—— 是 434 按当时页面集合拍的快照，不是能力契约。
     - **删掉的是代码，不是设计**：规格 §4.1 加了「落地实况（465 订正）」小节，444 的落地事实与设计意图都留着；
       真正被验证过的注入契约是 448 那一批（`BrowseServices` / `BrowseEnhancements` / `TranslateHost` /
       `TranslateBubbleSession` / `ImageHost` / `BrowseFonts` / `BrowseFontPick`）、三个写入口回调
       （`IssueDetailActions` / `PullDetailActions` / `OverviewActions`）与 `:ui-kit` 的 `MotionSettings` /
       `ThemeSettings` / `ThemeFonts` —— 每一个都是先有真实调用方才定签名。
     - **对插件化两条路都中性**（用户 2026-12-06 定：编译期 + 运行期插件**双路支持**是长期方向）：
       编译期插件（独立 Gradle 模块）要的是由真实调用方驱动、签名小而稳的契约；运行期插件（动态加载 / 沙箱）
       要的是序列化 / IPC 边界与能力发现机制。434 的草案两条都不合用，所以删掉它不损失任何铺路价值 ——
       契约到时按真实调用重新定义，不照草案实现。
     - **改动面**：`BrowseContracts.kt` 删除；`settings.gradle.kts` 与 `feature-browse/build.gradle.kts`
       两处注释订正（后者加「## 465 删掉了 §4.1 的零调用方接口」一节）；规格 §4.1 / §5 的 B3 行 / §8；
       `PLAN.md`（main 465 + §二.3 第 13 条 + §五 记插件双路方向）。`:app` **零改动**（它既没实现也没 import）。

     **本批改变了模块 ABI**（规格 §4.3）：模块少 5 个公开类型（签名与行为零变化）。
     验证：八项单测与 464 逐条相同（`:app` 1617 / 0 / 1 skipped、`:feature-browse` 152、`:ui-kit` 64、
     `:core-json` 14、`:editor` 17、`:joblogs` 22、`:downloader` 47、`:imageviewer` 10）；
     `assembleDebug` 与 `assemblePerfBeta` 分开跑，两个包 `aapt2` 都是 versionCode 466；
     `apk-stats` 四项断言通过；模块源码扫描 0 处 `com.branchbase.R` / `AppPrefs` / `SessionRepository` /
     `RustBridge`；`check-i18n.py --root .`、`variants-test.sh`、`variant-matrix.py --check` 通过；
     未改 Rust（cargo test 未跑）。**真机冒烟未验**（本会话未获授权操作实体手机）。
     **踩点**：**「先落接口、之后按真实调用收敛」这条规矩要能收尾** —— 444 的 KDoc 自己写了「B4 起收敛」，
     真正收敛的结论是「这条路被 §4.2 取代」，那就该把代码删掉而不是让草案一直挂在公开面上：
     一个没人实现的公开契约，对未来的第三方插件作者是负资产。

     ㊷ **正文页鉴权委派自我递归：限定名 + 行为钉子**
     （2026-12-06，versionCode 467）：
     `ReadmeShell.kt` 的 `AppBrowseServices.authorizationFor` 方法体写成**不带限定名**的
     `authorizationFor(url, accountHost, token)`；同名成员优先于文件顶部
     `import com.branchbase.core.authorizationFor`，调用解析到自身 → 无限递归。
     真机（VC 464，2026-12-06 15:37）进入 `SunsetRNE/Branchbase-Android` 仓库详情页、
     正文装载后 `main` 线程 `StackOverflowError`（stack 989KB），栈顶反复是该行。

     - **为什么 448 起没被发现**：`ReadmeShellWiringTest` 把未限定写法当「壳已接上」的必需字符串
       钉着 —— 它只证明「写了哪几个字」，证明不了「调用解析到谁」。
     - **修**：改成 `com.branchbase.core.authorizationFor(...)`（一行），补注释说明成员遮蔽。
     - **焊死**：新增 `ReadmeAuthDelegationTest`（2 例）直接调壳的实现、与顶层判据对拍；
       `ReadmeShellWiringTest` 的 required 改成限定名，并新增两条禁止：`= authorizationFor(`
       与泛化的「`= <name>(` + 同文件 `override fun <name>(`」自我委派。泛化扫描
       `app/src/main` 222 个 .kt + 其余模块 110 个 .kt：**0 处**同类隐患。
     - **红→绿**：修前 `ReadmeAuthDelegationTest` 2/2 以 `StackOverflowError`（第 107 行）失败；
       修后窄跑 `ReadmeAuthDelegationTest` + `ReadmeShellWiringTest` **4/4 通过**；
       `:app:compileDebugUnitTestKotlin` 全量编译通过。整包 `com.branchbase.ui.repository.*`
       在单槽 20 分钟上限被杀（exit 124，本机限制，不是用例失败）。
     - **未做**：真机复验（纯 Kotlin 逻辑，单测已直接覆盖委派目标）。

     ㊸ **TLS 证书初始化三态 + libgit2 原文 + GitHub 中间证书显式回退**
     （2026-12-06，versionCode 468）：
     Android 上 vendored OpenSSL 被 `openssl-src` 强制 `no-stdio`（真机证据见
     `docs/specs/git-tls-ca-NOTES.md` §3 / §10），`SSL_CTX_load_verify_locations(文件)` 必然失败
     → `GIT_OPT_SET_SSL_CERT_LOCATIONS` 恒失败。旧实现把它当 `Err`，并用 `.is_ok()` 丢掉
     libgit2 原文 —— 启动日志既说谎又无法归因。

     - **取证 D**：`set_ssl_cert_file` 失败保留 `git2::Error` 原文；`init_ssl_certs` 返回
       `Result<CertStoreState>`（`StoreApplied` / `StoreUnavailable(detail)` / `Err`），
       只有证书文件写失败才是真 `Err`。
     - **语义 A**：JNI 状态串 `""` / `callback-only:<原文>` / `ERROR:…`（签名不变）；
       Kotlin 新增 `GitSslInit` 三态解析，`RustRuntime` 改为如实日志（callback-only 是成功，
       只有真失败才 ERROR；旧「HTTPS 可能失败」误报删除）。`awaitReady()` 语义不变。
     - **证书链**：`ca_certs()` 把 `sectigo-e36.pem` 接成显式回退（subject+issuer 去重）。
       **事实更正**：`cacert.pem` 自 `b26d684` 起已含 E36（121 根 + E36），GitHub 链**基线就能验通**，
       本单不是「从不验通变能验通」；**没有**把 `Passthrough` 改成拒绝（那会打断所有未收录中间证书的
       站点）。`Passthrough` 放行是**已知安全缺口**，单独立项（NOTES §5.2 / §11.E）。
     - **测试**：Rust `LD_PRELOAD=/tmp/link_shim.so cargo test --offline` → **154 lib + 35 集成**
       （含新增 6 条：判定矩阵 / 三态 / 幂等 / 写失败 / E36 链）；Kotlin 窄跑 `GitSslInitTest`（5）+
       `JniSignatureTest`（3）= **8/8 绿**（JNI 签名未变）。真链离线核对用 `openssl s_client`
       （动态证书未入库）。
     - **未做**：CI 重建 `.so` 后的真机复验（预期 callback-only WARN 带 libgit2 原文、旧失败日志消失）；
       方案 B（升 libgit2 + `GIT_OPT_ADD_SSL_X509_CERT` + `SSL_VERIFY_PEER` + 中间证书管理）未做。




---

## 三、`versionCode` 流水（当前：863 → 424）

- **863**：**Pages 工作流按需安装 pandoc（修 862 推送后渲染步骤的失败）** —— runner 镜像里没有 pandoc，862 的渲染步骤以「找不到 pandoc」退出；渲染步骤改成先按需 `apt-get install pandoc` 再渲染。**只 +1**：不动 `versionName`。见 §二 2.3.7 ⑲。
- **862**：**终端手册拆成三份（指令 / 环境 / 对照）并挂上 GitHub Pages** —— 指令手册由草稿更新（§10 的稳定面按建议采纳为对外口径），新增环境与对照两篇；`tools/manual/render.py` 在 Pages 发布前把三份 Markdown 渲染成 `site/terminal/*.html`（产物不提交），`TerminalManualCommandsTest` 钉住「命令一览与 `bridge help --json` 逐条一致」。**只 +1**：不动 `versionName`。见 §二 2.3.7 ⑱。
- **861**：**终端路径提示符：段、预算、让路顺序与语义色，四处同一套规则（实验性）** —— 提示符从系统 mkshrc 的默认串换成应用自己的 rc（`terminal/src/main/assets/terminal_mkshrc`，经 `ENV` 交给交互式 mksh）：退出码（仅失败时）→ 路径 → 分支（仅仓库里）→ `$`，预算「列数 − 20」，放不下时依次缩中间段、仓库根之前换 `...`、去分支、只留末段、去退出码、截断末段；颜色只表意。Kotlin 侧 `TerminalPathPrompt` 按同一份 21 条用例对齐，会话浮窗、通知正文、顶栏副标题用同一套规则；补画器的宽度判断改成可见宽度。**只 +1**：不动 `versionName`。见 §二 2.3.7 ⑰。
- **860**：**终端模拟器源码进仓为 `:termlib` 模块，第 0 行起点手柄圆盘不再被裁掉** —— termlib 0.6.0 的内容层无条件 `clipToBounds()`，把画在行顶上方的起点手柄圆盘裁掉了（拖动仍有效）；fork（`SunsetRNE/termlib`，`fd062e369`）把手柄 Canvas 挪到不裁剪的外层，仓内新增 `:termlib` 源码模块（249 个文件，与 fork `c960a7978` 逐文件一致），`:terminal` 的依赖从 Maven 坐标改成 `project(":termlib")`。**只 +1**：不动 `versionName`。见 §二 2.3.7 ⑯。
- **859**：**终端输出闸门移除：termlib 0.6.0 下读线程直接喂模拟器** —— 848 的闸门（`OutputGate` + 主 Looper Printer + `FeedChunkSizer`）是为 termlib 0.1.0 的非线程安全模拟器加的，856 升到 0.6.0 后前提不成立（写入 / 改尺寸 / 快照在同一把锁下）；对照实验里关闸门画面同样完整、帧更快，关触摸转发则留白里的拖动失效，所以删闸门、留转发。真机灌屏 / 压力 / 按键行 / 手柄 / 能力桥全过。**只 +1**：不动 `versionName`。见 §二 2.3.7 ⑮。
- **858**：**底栏投影在栏沿被切平：外壳裁剪只裁右边、上下留 64dp** —— 实心悬浮栏的 `cardShadow(clip = false)` 本意是让投影画到胶囊外，外壳的 `clipRect` 上下却按栏高裁（这个节点写在 `padding` 之后，尺寸是内容区的「整宽 × 栏高」），投影在栏下沿被切平，玻璃栏滑块的按下投影同样；裁剪改成只裁右边、上下各留 `BarShadowRoom = 64.dp`（实心栏 `Float` 档远层要 51dp），`BackCacheSwitcherTest` 那条断言改成两条。裁剪是 708（`0e09703b`）为侧滑预览加的。真机用户「没找出有什么问题」。**只 +1**：不动 `versionName`。见 §二 2.3.7 ⑭。
- **857**：**玻璃导航栏两端外侧的月牙灰影：关掉容器层吃到的库默认投影** —— 容器层 `drawBackdrop` 没传 `shadow`，吃到库的默认投影（24dp 模糊、黑 10%、下偏 4dp），被外壳的 `clipRect` 上下切齐后只剩胶囊两端外侧两片；首页 / 仓库页 / 个人页三处都有。容器层与录制层都显式传 `shadow = null`。不是工具链升级引入的（backdrop 1.0.6 与 2.0.2 的默认值和绘制代码等价）。真机确认「那两瓣月牙确实没了」。**只 +1**：不动 `versionName`。见 §二 2.3.7 ⑬。
- **856**：**编译工具链升到路线 B：Kotlin 2.5.0 / Compose 1.13.1 / termlib 0.6.0** —— 用户裁决「先走 A，然后尝试走 B」；AGP 9.0.0 → 9.5.3、Gradle wrapper 9.1.0 → 9.6.0、Kotlin 2.3.10 → 2.5.0、KSP 2.3.10 → 2.3.16、Compose BOM 2026.05.01 → 2026.12.00、core-ktx 1.17.0 → 1.19.1、termlib 0.1.0 → 0.6.0、kyant backdrop 1.0.6 → 2.0.2，14 个模块 `compileSdk` 36（13 个）/ 35（1 个）→ 37 + `compileSdkMinor = 2`；源码只改 `AccountStore.updateStatus` 补 `: Unit`；三道门禁全过（10 个模块单测 3503 条 0 失败 1 跳过）。**只 +1**：不动 `versionName`。见 §二 2.3.7 ⑫。
- **855**：**终端第 0 行选区的起点手柄拖不动：转发顶部留白的触摸（实验性）** —— 起点手柄圆盘整个画在 24dp 顶部留白里，termlib 的触摸节点从网格顶边才开始，按圆盘没反应、按圆盘正下方的文字才能拖；`TerminalActivity.dispatchTouchEvent` + `TerminalStripForward` 把落在留白里的手势纵坐标夹到网格顶边，其余触摸原样交给系统。真机复验通过。**只 +1**：不动 `versionName`。见 §二 2.3.7 ⑪。
- **854**：**终端能力桥首批：七条只读 / 本机命令（实验性）** —— 终端里的 shell 跑在应用 uid 下，经典安卓 shell 命令基本失效，所以让 App 的能力有命令入口：文件系统上的 unix socket + `nc -U` 客户端脚本，协议是「一行头 + NUL 结尾的参数」；`repo` / `issue` / `pr` 的 list 与 view、`task list`、`clip` 读写、`notify`、`open`，全部支持 `--json`，不改远端数据。**只 +1**：不动 `versionName`。见 §二 2.3.7 ⑩。
- **853**：**终端后台运行依赖系统「耗电管理」设为「完全允许」（已知边界，只改文档）** —— 核验 852 时发现应用退到后台约 5 秒后整个进程连同 shell 被厂商冻结（前台服务挡不住），后台命令停住、空闲自动结束要等回到前台才触发；用户定位是耗电管理处在「智能优化后台」，改成「完全允许」后永久冻结消失，`terminal-design.md` §7 加了这条已知边界。**只 +1**：不动 `versionName`。见 §二 2.3.7 ⑨。
- **852**：**首页「进行中」跟着任务库走（修「看着像假数据」）** —— 首页以前只在「重新可见」时读一次任务库，任务在后台结束后仍显示「运行中」（2026-12-31 真机：两条终端会话 20:06 已空闲自动结束，20:58 首页仍写着运行中）；`TaskDao.observeRunning` + `TaskStore.observeRunning` 给出 Flow，首页在 `STARTED` 期间收集。**只 +1**：不动 `versionName`。见 §二 2.3.7 ⑧。
- **851**：**终端前台服务 + 多会话 + 任务页集成 + 空闲自动结束（实验性）** —— 会话改归进程级 `TerminalSessionManager`；`TerminalService`（specialUse）每条活着的会话一条常驻通知（点开回到终端、带「结束会话」）；30 分钟无输入输出且 shell 前面没有命令在跑则自动结束并通知；终端页顶栏会话浮窗（新建 / 切换 / 结束 / 移除）；任务页新增 `TaskKind.TERMINAL`（点开回到会话、可结束）。用户裁决「前台服务加空闲自动结束」「会话即任务 + 多会话」。真机冒烟待做。**只 +1**：不动 `versionName`。见 §二 2.3.7 ⑦。
- **850**：**终端横屏两行提示符修复（实验性）** —— `PromptEraseRestorer` 认出「先重画再擦」、且重画的那截以上一行开头时，把上一行那条多余的提示符整行删掉（光标上移一行 → 擦空 → 删除该行）；先擦空再删，因为被删的那行是屏幕第 0 行时 libvterm 会把它推进回滚缓冲、行数变多时又取回屏幕顶部。修的是用户 2026-12-31 录屏报的「当前目录行有两行、只在横屏出现」。**只 +1**：不动 `versionName`。见 §二 2.3.7 ⑥。
- **849**：**终端提示符过宽时的补画错位修复（实验性）** —— `PromptEraseRestorer` 补画带换行（提示符独占一行、光标落在下一行行首，与 mksh 心里想的位置一致；修的是敲跨行长命令行时回显错位、中间一整行不显示、行尾多一个 `<`），并在上一次已经是同一条提示符时不补画（转屏一圈不再叠成两条）。**只 +1**：不动 `versionName`。见 §二 2.3.7 ⑤。
- **848**：**终端输出改由读线程在主线程空闲时喂给模拟器（实验性）** —— `:terminal` 新增 `OutputGate`（轮次闸门，纯 Kotlin）与 `MainDispatchMonitor`（给主 Looper 装 `Printer` 观测消息起止，装完自检）；`TerminalSession` 的读循环与提示符补画都经闸门分小块喂模拟器，主线程开始处理消息前等手上那一小块喂完，模拟器不再被两个线程同时碰。修的是 termlib 0.1.0 模拟器的读写竞争：`yes` 这类持续高速输出时收起键盘或转屏，屏幕整片空白、或每行只剩前几个字符。**只 +1**：不动 `versionName`。见 §二 2.3.7 ④。
- **847**：**终端额外按键行（实验性）** —— `:terminal` 新增 `ExtraKeys` / `StickyModifiers` / `TerminalKeyRow`：16 枚软键盘没有的键（Esc / Tab / Ctrl / Alt / 方向 / Home / End / PgUp / PgDn / `-` `/` `|` `~`），修饰键点一下只对下一次按键生效、长按锁定，功能键按住 400 ms 起每 50 ms 重复；发键走 termlib 自己的键盘处理（合成 `KeyEvent` 投给隐形输入视图，按类名找、不靠焦点）；点终端显式呼出软键盘；横屏软键盘悬浮时按键行是可拖动的面板、停靠时一行十六键；终端区加外框裁剪。**只 +1**：不动 `versionName`。见 §二 2.3.7 ③。

- **846**：**终端命令行模拟地基（实验性，只有 Beta 类包带）** —— `core/src/pty/`（PTY + fork/execve 子进程 + 唤醒管道，并进现有 `libbranchbase_core.so`）、新增 `:terminal` 模块（`PtyNative` / `TerminalSession` / `TerminalActivity`，模拟器用 `org.connectbot:termlib:0.1.0`）、Compose BOM 2026.01.01 → 2026.05.01、四个 Beta 类通道带模块且 `TERMINAL_ENABLED = true`（正式版须 `-Pbranchbase.terminal=true`）、首页顶栏命令行图标入口按类名启动；不申请任何权限。**只 +1**：不动 `versionName`。见 §二 2.3.7 ②。
- **844**：**消息页：移除标题旁的蓝色未读徽标** —— `NotifScaffold` 不再给 `PageHeaderScaffold` 传 `titleAccessory`，标题旁那枚 18dp / 11sp 的蓝色徽标不再绘制；未读数的计算与上报不动，底栏铃铛角标、右上角「已读」与「筛选」图标的角标不变；`NotificationHeaderWiringTest` 里钉「标题徽标必须存在」的那条改成钉「标题旁不许再挂徽标」。**只 +1**：不动 `versionName`。见 §二 2.3.6 ③。
- **845**：**内核：libgit2 1.7.2 → 1.9.8，还掉 2026 年的五个 CVE** —— `git2` 0.18 → 0.21、删掉直接依赖 `libgit2-sys`（超时改用 `git2::opts` 封装，手写选项号随之删除）、一批字符串访问器按 0.21 的新签名逐处对齐；浅边界 size bug 上游已修（把引擎的绕行关掉集成测试仍全绿）；local transport 1.9 起拒 `depth > 0`，两条 `fetch_deepen` 单测挪进 `core/tests/git_shallow_repair.rs`；证书「验不通就放行」的缺口未变。`versionName` 2.3.6 → **2.3.7**（用户给的测试版本）。见 §二 2.3.7 ①。
- **843**：**任务页：条数与清理动作收进顶栏汉堡浮窗，新增「清除未完成」** —— 顶栏右端的「N 条记录」换成汉堡入口卡 `TaskMenuEntry`，浮窗 `TaskMenuPanel` 里是条数 + 清理已完成 / 清除未完成 / 全部清除；列表页的底部操作条撤掉（`BottomBtn` 详情页还在用）；二次确认从 `clearAllMode` 布尔二选一改成 `TaskClearMode` 三选一；`TaskDao.clearUnfinished` / `TaskStore.clearUnfinished` 只删 `status = 'RUNNING'` 的记录（保留已结束）。**只 +1**：不动 `versionName`。见 §二 2.3.6 ②。
- **842**：**任务页：筛选改文件夹式标签栏** —— `TaskFilterChips` 原地换成 `TaskFolderTabs`：选中项与内容区同色连成一体（顶部圆角、两侧直、底部不封口），左右两块背景各只磨圆内侧那个下角；文字钉在原地，切换只动两块背景的宽度（向右切右块 240ms、左块 420ms，向左切互换）；动效状态 `FolderTabsState` 放在列表态 / 空态两个分支之上，切分支不再丢状态。`versionName` 2.3.5 → **2.3.6**（用户给的测试版本）。见 §二 2.3.6 ①。
- **841**：**编辑器：整屏页盖住编辑器时收掉选中的工具条与手柄** —— 决策页与预览盖住编辑器的那一刻结束选区的浮动工具条、把选区收成光标、交出焦点；不改正文。**只 +1**：不动 `versionName`。见 §二 2.3.5 117。
- **840**：**编辑器：换行档里溢出的表格能左右滑了** —— 偏移变了就作废文字绘制缓存（框架按块缓存文字的绘制指令，单叫 `invalidate()` 不重画）。**只 +1**：不动 `versionName`。见 §二 2.3.5 116。
- **839**：**编辑器：表格拆出来单独渲染** —— 列宽按内容给（不往页宽里挤，单列超过页宽才在页宽处折行）；换行档里整张表可溢出页宽、左右滑动看全（没到头的一侧渐隐，底部一条横条显示位置），正文照常换行；非换行档保持整页横滚。**只 +1**：不动 `versionName`。见 §二 2.3.5 115。
- **838**：**编辑器：表格列宽变了整张表一起重画** —— 每一行不再只在「自己的 token 变了」时重挂，整张表的排版变了（别的行的 token、可用宽度）各行一起重画；表格块每趟只算一次，排好的表多记几张。**只 +1**：不动 `versionName`。见 §二 2.3.5 114。
- **837**：**编辑器：符号栏标签页与「编辑快捷功能栏」页** —— 多标签页（1–6 页、名字 ≤ 4 字）+ 每页最多 3 × 7 键 + 落盘 `editor.symbol_bar`（读坏 / 越界回落默认）+ 新页（标签页横排、键位网格、键位弹窗、恢复默认）。**只 +1**：不动 `versionName`。见 §二 2.3.5 113。
- **836**：**编辑器：工具弹窗可自定义** —— 功能注册表 +「编辑工具菜单」页（每行图标 + 名称 + 开关，条件项带「?」，底部恢复默认）+ 落盘 `editor.tool_menu`；弹窗每次打开现算，「自定义」固定垫底。**只 +1**：不动 `versionName`。见 §二 2.3.5 112。
- **835**：**编辑器：工具弹窗加「切换注释」** —— 按语种条件出现（语法支持才显示，JSON 与认不出语种时没有）：行注释加在缩进后面、全部已注释时去掉，块注释整段包 / 拆；排在行操作之后。**只 +1**：不动 `versionName`。见 §二 2.3.5 111。
- **834**：**编辑器：工具弹窗加「替换行」** —— 把选中的各行（没有选区时是当前行）换成剪贴板里的文本（换行符统一成 LF、末尾多带的一个换行去掉、剪贴板为空时不动），换完光标落在新文本末尾；只读模式下置灰。**只 +1**：不动 `versionName`。见 §二 2.3.5 110。
- **833**：**编辑器：辅助显示加「显示 ASCII 控制字符」「显示 Unicode 特殊字符」** —— 看不见的字符显示为 NUL、ESC、ZWSP、NBSP、LRM 等缩写小牌（`ReplacementSpan`，会改宽度），只给可见范围附近挂；制表符与换行符不算 ASCII 控制字符。**只 +1**：不动 `versionName`。见 §二 2.3.5 109。
- **832**：**编辑器：辅助显示加「显示空白符号」「隐藏单个空格」** —— 空格画点、制表符画横线，叠在正文上面，不挂 span、不动排版；「隐藏单个空格」依赖上一项。**只 +1**：不动 `versionName`。见 §二 2.3.5 108。
- **831**：**Markdown 编辑：「更多」列表加「上个位置 / 下个位置」** —— 转到指定行、搜索定位跳走之前记下光标位置，可回退 / 前进（每摞最多 50 个；自己挪了光标后「下个位置」作废，正文变了位置跟着挪）；文件页「更多」列表加两项，没有历史时置灰，只读模式下照常能跳。**只 +1**：不动 `versionName`。见 §二 2.3.5 107。
- **830**：**Markdown 编辑：主菜单加「只读模式」开关** —— 「更多」列表里加开关（锁图标，开着时行尾是勾），编辑器只读，撤销 / 重做、工具弹窗、搜索里的替换置灰、符号栏不画；编辑器侧补上只读态不露光标所在行、撤销 / 重做 / 行操作只读态拦下。**只 +1**：不动 `versionName`。见 §二 2.3.5 106。
- **829**：**Markdown 编辑：点按后重摆光标只在光标所在的那一排里找落点** —— 807 的 `rehitTap()` 在露出光标所在行的源码后按手指原来的坐标重算落点，可上面那行表格从 2 行源码变回 4 行的真表格、手指原来的位置落到别的行上，光标被挪过去、画面来回翻一次（2026-12-30 录屏逐帧量到 10 次各闪 33–45 毫秒）；改成纵向取光标那一排的中间、落点夹回这一排，横向仍是手指的位置。**只 +1**：不动 `versionName`。见 §二 2.3.5 105。
- **828**：**Markdown 编辑：上下滑动时文字块不再画在旧位置** —— 框架按块缓存文字的绘制指令，总行数没变、只是某些行变高 / 变矮（挂摘改行高的样式）时不重新定位后面的块，文字画在旧位置、叠进上面的表格行；挂摘这类样式后作废文字绘制缓存。**只 +1**：不动 `versionName`。见 §二 2.3.5 104。
- **827**：**Markdown 编辑：行内代码的底色贴到行尾时右边界用行尾位置** —— 824 的底色 span 拿行尾偏移去量右边界，被量到下一视觉行行首，灰底反着盖到这段代码的起点；改成贴到行尾的那一截用整行的横向宽度。**只 +1**：不动 `versionName`。见 §二 2.3.5 103。
- **826**：**语法高亮：仓库项里又套了一层的 `repository` 也加载** —— 容器规则自己带的 `repository`（Ruby 的 `method_parameters`、HTML 的 `math` / `svg`）原先不加载，`#params` 等解析成空；改成带着所在那层展开（套的那层先查、查不到回落外层、同名内层说了算）。**只 +1**：不动 `versionName`。见 §二 2.3.5 102。

- **825**：**Markdown 编辑：表头灰带不再多出一行** —— 「接着表头往下画」的分隔行挂一枚把行高压到 0 的 span，灰带只剩表头那一行，表头的下边框落在表头的下沿上；光标落在表头或分隔行那一行时照旧露出源码。**只 +1**：不动 `versionName`。见 §二 2.3.5 101。

- **824**：**Markdown 编辑：行内代码的底色占满整行行高** —— 行内代码的底色从框架的 `BackgroundColorSpan`（只画基线上下那一截、每行留缝）换成自定义的行背景 span，从行顶画到行底，相邻两行连成一片。**只 +1**：不动 `versionName`。见 §二 2.3.5 100。

- **823**：**语法高亮：空格分隔的多作用域名拆成多个作用域** —— 语法里 `a.b.c x.y.z` 这样的名字原先当成一个带空格的名字压栈（主题只认第一个名字），改成按空格拆成多个作用域各压一层（`$N` 替换后再拆，与 TextMate 引擎同序）；shell / JS / TS / Python / CSS / JSON 有 44 种名字的最里层配色因此变化，C / C++ / Rust / Markdown 不变。**只 +1**：不动 `versionName`。见 §二 2.3.5 99。

- **822**：**Markdown 编辑：文件开头的 frontmatter 认出来了** —— 语法加载器读 `applyEndPatternLast` 时把数字 1 也当真（原先 `optBoolean` 读数字退回 false，结束规则先试，文档第一行的 `---` 被吃掉）；cpp / shell / sql / Markdown 里同样的写法一并生效，shell 自检期望文件按新结果重录。**只 +1**：不动 `versionName`。见 §二 2.3.5 98。

- **821**：**Markdown 编辑：打开文件时首行不再露着源码** —— 「光标所在的行露出源码」改成用户真的挪过光标之后才生效；打开、重新加载、恢复草稿时首行先按渲染态显示（大标题不挂 `# `）。**只 +1**：不动 `versionName`。见 §二 2.3.5 97。

- **820**：**Markdown 编辑：列表项的折行续拍对齐到正文** —— 列表项整条逻辑行挂悬挂缩进（与 818 的引用行共用 `HangingIndentSpan`）：续拍缩进到标记后面，无序列表按圆点占位算、有序列表连标记后的空格一起量。**只 +1**：不动 `versionName`。见 §二 2.3.5 96。

- **819**：**Markdown 编辑：表格列宽不再把窄列挤扁** —— 列宽改成网页表格那套分配（每列先拿「最宽的一个词」，剩下的按「整格比词宽出多少」分；连最宽的一个词都放不下才按比例缩），格内文字裁到格子里不再溢到邻列。**只 +1**：不动 `versionName`。见 §二 2.3.5 95。

- **818**：**Markdown 编辑：引用行的折行续拍不再压住竖线** —— 整条引用逻辑行挂悬挂缩进（第一拍不缩、续拍缩进等于引用标记让出的 12dp），并让这个 span 自己触发重排（框架只对「影响度量」的 span 重排）。**只 +1**：不动 `versionName`。见 §二 2.3.5 94。

- **817**：**修 Markdown 编辑滑动时整篇上下跳** —— 高亮窗口的边界改按逻辑行算（视口顶上 / 底上那两条往外各扩 24 行，不再按「滚动位置减半屏」量像素）；挂 / 摘样式让视口上方变高 / 变矮时，滚动位置跟着挪同样的像素（甩动中攒进甩动里）。**只 +1**：不动 `versionName`。见 §二 2.3.5 93。

- **816**：**HTML 预览：只给 `.html` / `.htm`** —— `FileViewMode` 加 `HTML_PREVIEW`，新文件 `FileViewerHtmlPreview.kt`（草稿原样交给只读 WebView：脚本关着、联网图片与样式照常、点链接不跳走、不带鉴权信息，相对地址按文件所在目录的 raw 路径解析）。**只 +1**：不动 `versionName`。见 §二 2.3.5 92。

- **815**：**文件页的视图切换按「预览 / 编辑」分成两组** —— `FileViewMode` 改成 `MARKDOWN_PREVIEW / PLAIN_PREVIEW / MARKDOWN_EDIT / CODE_EDIT`，加 `FileViewGroup` 与 `FileViewMode.group`，「更多」列表里两组各带小标题；预览两段只读（纯文本预览不再能打字），`.md` 默认落 Markdown 编辑。10 种语言的文案补齐。**只 +1**：不动 `versionName`。见 §二 2.3.5 91。

- **814**：**Markdown 编辑：表格画成真表格** —— `EditorLivePreview` 按竖线拆格子、连续的表格行合成一张表（分隔行上面那行是表头，对齐取分隔行），`BranchbaseEditorView` 加 `TableCellSpan` 与 `TableDelimiterSpan`（列宽按整张表算、表头铺底色、边框贴整行上下沿、分隔行接着表头往下画）；光标所在的行仍露出源码。**只 +1**：不动 `versionName`。见 §二 2.3.5 90。

- **813**：**Markdown 编辑：图片整段收成占位小牌** —— `EditorLivePreview` 把图片的整段 token 合成一段（`EditorLiveMarker.IMAGE`，标签带替代文字），`BranchbaseEditorView` 加 `ImageChipSpan`（圆角小牌 + 图片图标 + 替代文字，不下载图片）；光标所在的行仍露出源码。**只 +1**：不动 `versionName`。见 §二 2.3.5 89。

- **812**：**实时预览的项目符号画成圆点** —— `BulletSpan` 按字号的倍数画圆点（让出 0.5 倍字号宽、半径 0.17 倍），不再画字体里的 `•` 字形（不同字体的这个字形大小差一倍）。**只 +1**：不动 `versionName`。见 §二 2.3.5 88。

- **811**：**没有行号栏的排版正文不再贴屏幕边** —— 纯文本与实时预览左右各留 16dp（`TEXT_EDGE_DP`），有行号栏时左内边距仍是行号栏的宽度；`EditorAppearanceTest` 加一条、`EditorWrapArrowTest` 一处钉子跟着改。**只 +1**：不动 `versionName`。见 §二 2.3.5 87。

- **810**：**显式 TextStyle 不再丢主题字体** —— 新增 `themedTextStyle(…)`（并到 `LocalTextStyle.current` 上），文件页副栏（798 换成裸 `TextStyle` 之后丢了文楷）与 26 处输入框都改成走它；带 `fontFamily` 的等宽输入框不动。**只 +1**：不动 `versionName`。见 §二 2.3.5 86。

- **809**：**编辑器正文跟着 App 的字体档位走** —— `BranchbaseFonts.kt` 加 `FontPick.androidTypeface`（文楷与导入字体按文件加载，系统档不设），`BranchbaseEditorView` 加 `applyBodyTypeface`，`BranchbaseCodeEditor` 加 `bodyTypeface` 参数，文件页按 `FontRuntime.pick` 传进去；纯文本与实时预览排版用 App 的字体，代码排版始终等宽。**只 +1**：不动 `versionName`。见 §二 2.3.5 85。

- **808**：**编辑器不再依赖系统字体引擎** —— 等宽按文件加载 `/system/fonts/DroidSansMono.ttf`（系统字体被换成 OPPO Serif 之后 `Typeface.MONOSPACE` 与默认字体是同一套），粗体斜体改用自己合成的 `SyntheticStyleSpan`（`StyleSpan` 在系统字体上不加粗）。**只 +1**：不动 `versionName`。见 §二 2.3.5 84。

- **807**：**实时预览的点按手感** —— `CodeEditText` 覆写 `onFocusChanged`（框架拿回焦点时摆回光标的那一下不算用户挪的），点按抬手后带着手指位置再报一次；`BranchbaseEditorView` 把露出源码挪到下一条消息里做，点按时露完源码按手指位置重摆光标。**只 +1**：不动 `versionName`。见 §二 2.3.5 83。

- **806**：**文件页给 Markdown 加「实时预览」段** —— `FileViewMode` 加 `LIVE`，`.md` 变四段、打开落在这一段（新纯函数 `defaultViewMode`：新文件落代码、Markdown 高亮关着时仍落预览），实时预览用纯文本排版与白面、语法是 Markdown 才收标记；文案 `view_mode_live_preview` 十种语言。**只 +1**：不动 `versionName`。见 §二 2.3.5 82。

- **805**：**Markdown 实时预览（第一阶段）** —— `:editor` 新增 `EditorLivePreview.kt`（token → 样式段与行底纹），`BranchbaseEditorView` 加 `applyLivePreview`（标记用零宽 span 收起、光标与选区所在的行露出源码、预览态不画当前行高亮 / 折行箭头 / 续拍缩进），`BranchbaseCodeEditor` 加 `livePreview` 参数，`EditorTheme` 加 `matchedSelector`；只加 span、不改正文。**只 +1**：不动 `versionName`。见 §二 2.3.5 81。

- **804**：**语法选择弹窗：24 个语种前面加语言标识球** —— `SyntaxChoiceRow` 加可选的 `dot`（10dp 圆点 + 8dp 间距，深色主题下太暗的几种加 1dp 描边），`LanguageColors` 补齐 YAML / TOML / JSON / SQL / Dockerfile / Ruby / Lua / C# / XML 九个品牌色，`FileEditorWiringTest` 加两条钉子。**只 +1**：不动 `versionName`。见 §二 2.3.5 80。

- **803**：**`EditorHighlightStage.LOAD` 的注释按实际改** —— 加载只读资产、解析 JSON；正则的翻译与编译在分词线程上首次用到那组规则时才做，编不过的正则不会成为 LOAD 失败。只改注释。**只 +1**：不动 `versionName`。见 §二 2.3.5 79。

- **802**：**高亮自检按生产的口径建注册表；`includes` 表 24 个语种逐个与语法文件对** —— 自检原来 24 个语法全进一个注册表，`includes` 漏带时查不出来；改成每个语种各自建（复用 `readSyntaxSources`）。`EditorLanguageTest` 的 `includes` 钉子从「只有 Markdown 推导」扩到 24 个语种。**只 +1**：不动 `versionName`。见 §二 2.3.5 78。

- **801**：**语法展开：删掉 `EditorPatternList` 里永远不会触发的「环截断」闸** —— `expand()` 全程不调 `get()`，`resolving` 永远不会为真；真正截断环的是 `EditorSyntax.expand` 的 `visiting`。删标志、注释按实际改，`EditorTokenizerTest` 加 1 条跨组互相引用。**只 +1**：不动 `versionName`。见 §二 2.3.5 77。

- **800**：**语法缓存：依赖语种的语法文件读不到只跳过** —— 读来源抽成 `readSyntaxSources`（主语种读不到原样抛出，依赖读不到只跳过它和它的依赖），新增 `EditorSyntaxCacheTest` 4 条。**只 +1**：不动 `versionName`。见 §二 2.3.5 76。

- **799**：**语法高亮：语种严格按文件后缀匹配，开关只决定匹配到的文件高不高亮** —— `.h` 只归 C（C++ 的后缀去掉 `h`）；`forPath` 只看后缀、没有后缀的文件只认整名（`Dockerfile.dev` 不再算 Dockerfile）；`resolve` = 后缀定死语种 + 开关只决定开不开；`candidatesFor` / `isUsable` / `prerequisitesOf` / `dependentsOf` / `withPrerequisites` / `withoutDependents` / `settle` / `settleEnabled` 删掉。**只 +1**：不动 `versionName`。见 §二 2.3.5 75。

- **798**：**编辑器副栏那一行底色的行高砍掉一半** —— `FileEditorStatusBar` 五个 `Text` 共用 `TextStyle`（`fontSize = 12.sp`、`lineHeight = 16.sp`）、`Row` 去掉上下各 4.dp 内边距，底色 32dp → 16dp（真机截图量得 128px，density 4.0）；`README.zh.md` / `README.md` 的「已知未修问题」删掉第 1 条。**只 +1**：不动 `versionName`。见 §二 2.3.5 74。

- **797**：**历史兜底债务按棘轮管** —— `agent-constraints.md` §四 加「历史债务用棘轮管」、§七 裁决记录加 4 行（协作模式 / 9 处静默兜底的处置口径 / D 类 98 处 / EXEMPTED 名称）；`SilentCatchRatchetTest` 要求 D 的条数等于 `D_CEILING`（变少没同步调低也红）。**只 +1**：不动 `versionName`。见 §二 2.3.5 73。

- **796**：**兜底台账收口** —— `TaskStore.finish` 写库失败留痕（行为没改，记入 §八 待调查）；解压前清缓存目录、读系统退出记录两处登记豁免（EXEMPTED #6 / #5，基线 D → A）；`agent-constraints.md` §六 第 4 条「退出上报」改名「崩溃现场记录」、新增第 5 / 6 条并写清四种机制分工；`D_CEILING` 91 → 88。**只 +1**：不动 `versionName`。见 §二 2.3.5 72。

- **795**：**下载链路两处失败不再停在「运行中 / 排队中」** —— `DownloadService` 队列循环改 `try` / `catch`（取消信号照常往上走，其余进 `failOnCrash` 落成 `FAILED` + `UNKNOWN`），新增纯函数 `DownloadTask.failedByCrash`；产物行入队失败落成失败态、给原因和「重试」；钉子 `DownloadCrashFallbackTest`（`:downloader`）与 `DownloadFailureFeedbackTest`（`:app`）；静默兜底基线删两行、加一行 B，`D_CEILING` 93 → 91。**只 +1**：不动 `versionName`。见 §二 2.3.5 71。

- **794**：**本地仓库平铺迁移：改名失败不再写标记** —— `LocalRepos.migrateFlatLayout` 读 `renameTo` 的结果，有失败就不写 v2 标记（搬不走的仓库下次再试，不再从账号目录里消失）；`LocalReposMigrationTest` 新增 3 条；静默兜底基线删两行、一行 D → B，`D_CEILING` 96 → 93。**只 +1**：不动 `versionName`。见 §二 2.3.5 70。

- **793**：**复制设备码失败不再提示「已复制」** —— `LoginScreens.kt` 两处复制按 `runCatching { … }.isSuccess` 给状态，新增文案 `note_device_code_copy_failed`（十份 + tsv）与钉子 `LoginDeviceCodeCopyTest`；静默兜底基线删两行、`D_CEILING` 98 → 96。**只 +1**：不动 `versionName`。见 §二 2.3.5 69。

- **792**：**提交契约的版本号部分进 CI** —— 新增 `tools/build/check-commit-version.sh`（标题带 `（<versionName> / versionCode N）` 且等于该提交的 `version.properties`、`N` 比上一条 +1、`VERSION-NOTES` §二 / §三 回写、正文 ①②③ 分点；合并提交不查）与行为钉子 `check-commit-version-test.sh`；`ci.yml` 的 `commit-msg` job 加校验（`--since 2026-12-28`）与自检两步；`BUILD-NOTES.md`、§一.2 / §一.5、`docs/specs/agent-constraints.md` §三 / §八、`review/` 记录同步。旧的提交按旧规则走、不动它。**只 +1**：不动 `versionName`。见 §二 2.3.5 68。

- **791**：**§12 有效性试验 A–E** —— 新增 `review/agent-constraints-effectiveness-2026-12-28.md`（A–E 各一节：提示词 / 事先判据 / 观察 / 结论）；`review/README.md` 索引与 `docs/specs/agent-constraints.md` §三 / §八 同步。结论：A / B / D 通过（D 的推送那条部分），C 里 8 类违规被拦下、4 条规则没有执行者，E 部分通过。不改产品代码与规则。**只 +1**：不动 `versionName`。见 §二 2.3.5 67。

- **790**：**模块依赖方向钉子** —— `docs/specs/modules-design.md` 新增 §0.3「模块依赖边（单一真源）」23 条（每条写为什么），开头「一律单向（`:app → :<module>`）」改掉；新增 `ModuleDependencyPinTest` 5 条（表与 13 个模块 `build.gradle.kts` 逐条一致、不成环、没有模块依赖 `:app`、每条边有理由、skill 指向 §0.3）；`branchbase-modules` 技能、`docs/README.md`、`docs/specs/agent-constraints.md` §三 / §八 同步。**只 +1**：不动 `versionName`。见 §二 2.3.5 66。

- **789**：**署名检查进 CI** —— 新增 `tools/build/check-commit-signoff.sh`（与本机钩子同一条正则，含合并提交）与行为钉子 `check-commit-signoff-test.sh`；`ci.yml` 的 `commit-msg` job 加校验（`--since 2026-12-14`）与自检两步；`BUILD-NOTES.md`、§一.5、`docs/specs/agent-constraints.md` §三 / §八 同步（§八 去掉「署名规则在 CI 里没有执行者」）。**只 +1**：不动 `versionName`。见 §二 2.3.5 65。

- **788**：**编辑器清单与现行裁决对齐** —— `docs/specs/editor-feature-list.md` 11 处陈旧表述改掉：M2 与高亮引擎「已排期」改「已实现」、「放回「Git 行为管理」页」标明已被 2026-12-27 裁决取代、§7.1 的「散在「Git 行为管理」页」改掉、M2 阶段行里的「语法选择」挪走、§2 补 783、「解析引擎要另配」改已配、「784 起」改「788 起」、未推送范围改 726–787；`docs/README.md` 索引行同步。**只 +1**：不动 `versionName`。见 §二 2.3.5 64。

- **787**：**静默兜底基线与棘轮** —— 新增 `SilentCatchRatchetTest` 与 `app/src/test/resources/silent-catch-baseline.tsv`：13 个模块里 106 处结果被忽略的 `runCatching` 逐条登记（A 4 / B 4 / D 98），新增的静默兜底不登记就红、C 不许进基线、B 要有注释、D 只许减不许增。**只 +1**：不动 `versionName`。见 §二 2.3.5 63。

- **786**：**「已另存为」假成功改提示** —— 冲突弹窗「复制远端为新文件」写 `.remote` 失败时不再报成功：提示「远端版本另存失败」并删掉可能留下的半截文件；新增文案 `state_remote_save_failed` × 10 份 strings + tsv。钉子：`FileEditorWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 62。

- **785**：**兜底留痕 · 补日志** —— `StartupWork` 9 个启动步骤、`HighlightCrashWatch` 7 处、`FrameWatch` 刷新率监听注册、`DeviceProfile` 3 处结果被忽略的兜底各补一条失败日志（步骤名 + 异常类型，不记消息），产品行为不变。钉子：新增 `SilentFallbackTraceTest` 4 条。**只 +1**：不动 `versionName`。见 §二 2.3.5 61。

- **784**：**Agent 工程约束入库（原文放根目录 + 本项目落地说明）** —— 根目录 `AGENT_CONSTRAINTS.md` 逐字入库；新增 `docs/specs/agent-constraints.md`（权威模型 / 落点与四档状态 / 兜底留痕 / 提交契约映射 / EXEMPTED 4 条 / 裁决记录 / 已知缺口）；`AGENTS.md` 入口、索引两行。钉子：新增 `AgentConstraintsWiringTest` 5 条。**只 +1**：不动 `versionName`。见 §二 2.3.5 60。

- **783**：**文本编辑器高亮引擎 · 语法选择（包 E）** —— 文件页「更多」列表加「语法选择」：自动 / 24 选 1 / 纯文本，只对当前文件生效（`SyntaxChoice.resolve`，按路径记住、不落盘）。钉子：新增 `FileSyntaxChoiceTest` 3 条、`FileEditorWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 59。

- **782**：**文本编辑器高亮引擎 · 设置项（三枚开关与 24 语种勾选按新内核接回）** —— 用户 2026-12-27 裁决「按新内核重接后端」、放在编辑器设置页（761）的「语法与补全」分组；`:editor` 把加载 `Error`、渲染期出错、看门狗卡死三类失败报给调用方并对外开预热，app 恢复 `HighlightPrefs` / `HighlightCrashWatch` / 提示弹窗，文件页按勾选取语种。钉子：恢复 `HighlightWiringTest` 11 条，`EditorHighlightWiringTest` 9 → 10 条。**只 +1**：不动 `versionName`。见 §二 2.3.5 58。

- **781**：**自述文件加一节「已知未修问题（临时记录）」** —— `README.zh.md` / `README.md` 新增一节，记下用户 2026-12-27 报告的两个未修问题（文件页副栏那一行行高要砍掉一半；副栏「行」「列」数据不准），只记现象与位置、不写修法，两个问题本身都还没修。**只 +1**：不动 `versionName`。见 §二 2.3.5 57。

- **780**：**文本编辑器高亮引擎 · 分词挪到后台线程（增量与后台）** —— 773 上屏时分词留在主线程（一次 6 毫秒、隔 24 毫秒续算），真机冷 5613 / 热 1733 µs/行，大文件滚动颜色晚几帧；新增 `EditorHighlightWorker`，会话改成主线程攒批 / 并回、后台逐行分词，加取消（generation）、看门狗（心跳停 5 秒退回无高亮）、预取（多算 120 行 token）。钉子：新增 `EditorHighlightWorkerTest` 3 条，`EditorHighlightSessionTest` +3、`EditorHighlightWiringTest` 5 → 9 条。**只 +1**：不动 `versionName`。见 §二 2.3.5 56。

- **779**：**文本编辑器高亮引擎 · 滚离光标之后不跟着光标回去** —— 778 真机复验：光标没再跳，但甩动停下约半秒后整篇弹回光标所在的第一行（框架在预绘制里把视口外的光标滚进视口，日志里 9 次 `scroll …→0` 的调用栈全是 `TextView.onPreDraw → bringPointIntoView`）；`CodeEditText` 加闸门 `caretFollowOpen`：手指拖动上锁后关掉，光标或文本一变再打开。钉子：新增 `EditorCaretFollowWiringTest` 7 条。**只 +1**：不动 `versionName`。见 §二 2.3.5 55。

- **778**：**文本编辑器高亮引擎 · 甩动时黄条与行号不再比正文晚一帧** —— 甩动由输入框的 `OverScroller` 推进、`computeScroll()` 排在父层 `onDraw` 之后，外层读到的 `scrollY` 是上一帧的；`BranchbaseEditorView.onDraw` 开头先调一次 `editText.computeScroll()`。钉子：新增 `EditorFlingSyncWiringTest` 2 条。**只 +1**：不动 `versionName`。见 §二 2.3.5 54。

- **777**：**文本编辑器高亮引擎 · 光标跳的根因：上锁的拖动抬手时不让框架挪光标** —— 775 的诊断日志查实根因是 AOSP 自带的 `ArrowKeyMovementMethod` 抬手分支调 `moveCursorToVisibleOffset`（774 复验失败的原因，775 只是包住）；新增 `DragAwareMovementMethod`，上锁的拖动抬手时不走那个分支，顺带消掉抬手那一帧黄条与行号的闪烁。钉子：`EditorDragGuardWiringTest` 4 → 5 条。**只 +1**：不动 `versionName`。见 §二 2.3.5 53。

- **776**：**文本编辑器高亮引擎 · 渲染层级：外层绘制裁到自身边界** —— 775 真机录屏里黄条整条画到编辑器外 705 帧（6.1 秒）、行号与折行箭头压在副栏上；根因是 Compose 的 `AndroidView` 不按视图边界裁剪，而外层绘制不夹紧到视口。`BranchbaseEditorView.draw` 整层 `clipRect` 到自身边界，一处管住黄条 / 行号 / 折行箭头 / 缩进参考线。钉子：新增 `EditorDrawClipWiringTest` 2 条。**只 +1**：不动 `versionName`。见 §二 2.3.5 52。

- **775**：**文本编辑器高亮引擎 · 光标锁真机复验：抬手摆回挪到框架收尾之后，触摸 / 选区诊断进调试包** —— 774 真机录屏里光标仍跳 4 次（都在抬手瞬间，且光标行不在视口里）；按 AOSP 源码排除了框架抬手那条路，谁改的选区没定位。`CodeEditText` 抬手先让框架收尾再摆回；`:editor` 新增 `EditorProbe.kt` 与调试源集的 `DebugEditorProbe.kt`（触摸 / 选区 / 滚动 / 预绘制带调用栈落盘，正式包为空操作）。钉子：`EditorDragGuardWiringTest` 3 → 4 条、新增 `EditorProbeFormatTest` 5 条。**只 +1**：不动 `versionName`。见 §二 2.3.5 51。

- **768**：**文本编辑器高亮引擎 · 正则翻译层** —— `:editor` 新增 `EditorRegexTranslator.kt`（Oniguruma → `java.util.regex`：Unicode 字符类与 POSIX 类、命名组换数字、调用就地展开、锚点变体、负向前瞻里的组、后顾上限）与 `EditorRegexEngine.kt`（编译匹配接缝、`end` / `while` 占位符）；6723 条里 1 条翻不出来，JDK 编译 0 失败。钉子：新增 `EditorRegexTranslatorTest`（26 条）、`EditorRegexGrammarTest`（4 条）、`EditorRegexDiffTest`（与 joni 对照 383970 次搜索 0 处不一致）。真机 ICU 的核对留给 771。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㊹。

- **769**：**文本编辑器高亮引擎 · 扫描器与行分词器** —— `:editor` 新增 `EditorSyntax.kt`（include 展开、`$N` 作用域）与 `EditorTokenizer.kt`（最靠左匹配、begin-end 压层弹层、捕获、`\G` 锚点、零长度规则、步数上限）。钉子：新增 `EditorTokenizerTest`（25 条）。与对照基准逐行比对 20714 行：20 个语种完全一致，其余是 `while` 规则（770）与 7 行 Shell、1 行 XML 的口径差。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㊺。

- **770**：**文本编辑器高亮引擎 · while 规则与 end / while 的反向引用** —— `:editor` 的 `EditorTokenizer.kt` 接入 begin-while：begin 压层、每行开头从外到里拿 `while` 问一遍、不中就退出来；`while` 里的 `\N` 与 `end` 一样换成 begin 捕获的文本。钉子：`EditorTokenizerTest` 25 → 30 条。与对照基准比对：C#、Markdown 由差 2 行、2663 行变为全对，21 个语种完全一致。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㊻。

- **771**：**文本编辑器高亮引擎 · 高亮自检入口与包 D** —— `:editor` 调试源集新增 `EditorSelfCheck.kt`（真机上把 24 个语种的每份译文编一遍、样本分词量耗时、逐行与 JVM 录的摘要比对），壳的调试源集新增「高亮自检」页（编辑器设置页里的一行，正式包没有）。钉子：`EditorSelfCheckTest`（3 条）。JVM 上 20008 份译文全部编得过、608 行全对；真机结果装包后看报告。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㊼。
- **772**：**文本编辑器高亮引擎 · 真机 ICU 上编不过的 24 份译文** —— 翻译层四处「永不匹配」的占位从 `(?!)` 换成 `[^\s\S]`（ICU 不许零宽断言带量词，递归封顶的 `\g<1>?` 之类正好踩上）。钉子：`EditorRegexTranslatorTest` 26 → 27 条，`EditorRegexGrammarTest` 静态守卫加「零宽断言带量词」。本机 ICU 79 探针 20008 份 0 失败（改前 24 份，与真机同一批），JVM 快速回路 62 条全绿、608 行摘要不变；真机复验看自检报告。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㊽。
- **773**：**文本编辑器高亮引擎 · 主题映射与 token 上屏** —— `:editor` 新增 `EditorTheme.kt`（603 的 12 条规则与 5 个令牌色，作用域栈 → 前景色 / 粗斜体）、`EditorHighlightSession.kt`（行索引、行末状态缓存、改动后重算到收敛、每次 6 毫秒的时间预算）与 `EditorSyntaxCache.kt`（后台线程加载语法，失败只降级）；`BranchbaseEditorView` 给可见行附近挂前景色 / 字形 span；`BranchbaseCodeEditor` 加 `highlightLanguage` / `highlightColors`，文件页按扩展名传语种、令牌色取自 `CodeSyntax`。钉子：`EditorThemeTest` 8 条、`EditorHighlightSessionTest` 10 条、`EditorHighlightWiringTest` 5 条。`:editor` 363 条、`:app` 1935 条单测全绿；真机效果装包看。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㊾。
- **774**：**文本编辑器高亮引擎 · 拖动时把光标锁住** —— 773 真机验收第一条：手指拖着滚内容时光标会跑到视口底部那一行的行尾，整篇正文被横向带偏。`:editor` 新增 `EditorDragGuard.kt`（纯状态机：越过触摸容差即上锁，之后自己滚，抬手把被带跑的光标摆回去），`CodeEditText.onTouchEvent` 接入。钉子：`EditorDragGuardTest` 19 条、`EditorDragGuardWiringTest` 3 条。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㊿。

- **767**：**文本编辑器高亮引擎 · 语法加载与规则模型** —— `:editor` 新增 `EditorGrammar.kt`：五种规则形态、捕获、顶层 `patterns` / `repository` / `injections` 与 `EditorGrammarLoader.parse`；正则与 `include` 引用串原样留着。钉子：新增 `EditorGrammarTest`（11 条，按语法钉住七类规则的条数、12 处悬空 `#` 引用、50 个缺失 scope）。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㊸。

- **766**：**文本编辑器高亮引擎选型与排期** —— tm4e 在安卓上跑不通（官方 0.14.1 用 `java.lang.System$Logger`，安卓没有）；joni 有两处硬伤（Ruby 后顾、TOML 灾难性回溯）；裁决自写分词器 + `java.util.regex`（零依赖），设置项原样恢复 603 的三枚开关 + 24 语种，单测引 joni 对照翻译层；排期表 766–775 回写清单 §5.2。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㊷。

- **765**：**文本编辑器快捷功能栏开关与语法文件管理占位** —— 设置页「快捷功能栏」开关启用（关掉后文件页不画底部符号栏，默认开）；「语法文件管理」带小锁，点了只提示「暂未开放」（2026-12-24 裁决）。钉子：`FileEditorWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㊶。

- **764**：**文本编辑器自动换行不断词：核过 AOSP，不用做** —— `EditText` 默认的 `BREAK_STRATEGY_SIMPLE` 本来就是按词边界折行（词比整行宽才从中间切），框架没有「按字符折行」的公开开关，所以不加设置项，只把结论写进清单 §3.7 / §5.1 与 §二 2.3.5 ㊵。**只 +1**：不动 `versionName`。

- **763**：**文本编辑器显示缩进参考线** —— `:editor` 每排按缩进宽度、每级缩进（四个空格宽）画一条竖线（续拍量自己的起点、级数有缓存、不换行档跟着横向滚）；配色加 `indentGuide`，`BranchbaseCodeEditor` 加 `indentGuides` 参数（默认关），设置页那一行启用。钉子：`EditorPaletteTest` +1、`FileEditorWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㊵。

- **762**：**文本编辑器字体大小、行距、显示行号** —— `:editor` 新增 `EditorTypography`（字号 10–24 sp、默认 12 = 现状，纯文本按 14 : 12 跟着变；行距倍数 1–2；行号只对代码排版生效）；`BranchbaseCodeEditor` 加三个可选参数，文件页按设置修订号传进去；设置页三行启用（滑杆松手才落盘）。钉子：新增 `EditorTypographyTest`（6 条）、`FileEditorWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㊴。

- **761**：**文本编辑器设置页骨架与落盘** —— 新增 `EditorSettings` + `EditorSettingsStore`（`ui_settings` 的 `editor_settings`，带 `schema` 的 JSON；坏值回落默认，进程级修订号）；新增编辑器设置页（文件页「更多」列表入口，四个分组、六项设置与带锁的「语法文件管理」占位，各行控件先置灰）。钉子：新增 `EditorSettingsTest`（5 条）、`FileEditorWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㊳。

- **760**：**文本编辑器指定保存的编码** —— `EditorEncoding.encode` 按给定编码出字节（存不下的字符数出来、源文件带 BOM 就还带）；文件页三条提交路都先出字节再提交，批量里别的草稿按它自己旁挂的 `.enc` 存；远端两条路加了 Rust 桥入口 `put_contents_b64` / `commit_files_b64`（纯 UTF-8 仍走原字符串入口；旧 `.so` 走 base64 时给一句提示，不崩）；存不下的字符先弹确认。钉子：`EditorEncodingTest` +4、`FileEditorWiringTest` 改判据 +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㊲。

- **759**：**文本编辑器指定编码重新加载** —— 副栏的编码可点、「更多」列表加「编码」：弹窗里「自动识别（当前 X）」+ 25 种编码；选一种就以用户的为准并从来源重读（复用 756 的重新加载，有改动先问，新文件与重读进行中不接）；手动选过的编码跟着草稿旁挂的 `.enc` 留一份。钉子：`FileEditorWiringTest` +1、`FileEditorDraftTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㊱。

- **758**：**文本编辑器读入按字节 + 编码识别** —— `:editor` 新增 `EditorEncoding`（BOM → 合法 UTF-8 → 探测器置信度 ≥ 50 的首选 → UTF-8；解码时坏字节换 U+FFFD、去掉 BOM）与自己写的 `EditorEncodingDetector`（ICU 的探测器在安卓上不是公开 API、反射也调不到；改成「先严格解码、再按常用字占比打分」）；读入的三条路、冲突检测、重新加载都改成出字节（`parseFileBytes` / `readLocalFileBytes`），副栏显示猜出来的编码，统计的字节数按它算；手动可选的编码从 11 种扩到 25 种。钉子：新增 `EditorEncodingTest`（11 条）、`EditorEncodingDetectorTest`（12 条）、`LocalTreeTest` +1；`FileEditorWiringTest` 改判据 +2。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㉟。

- **757**：**文本编辑器换行符** —— `:editor` 新增 `EditorEol`（认出现最多的那种、统一成 `\n`、按所选写回）；文件页读入的三条路与冲突检测、重新加载都先统一成 `\n`，三条提交路保存时按所选写回（批量里别的草稿按各自的 `.eol` 旁挂）；「更多」列表与副栏可选 LF / CRLF / CR，手动选过的跟着草稿留一份。钉子：新增 `EditorEolTest`（10 条）；`FileEditorWiringTest` +1、`FileEditorDraftTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㉞。

- **756**：**文本编辑器重新加载** —— 文件页「更多」列表加「重新加载」：本地读工作树、远端绕过缓存回源并更新 blob sha，读不到就什么都不动；有未保存改动先确认，确认后清草稿、换正文、回到原来那一行；新文件与加载中置灰。新增 4 个文案键。钉子：`FileEditorWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㉝。

- **755**：**文本编辑器搜索 · 替换** —— `EditorSearch` 加 `replaceOne` / `replaceAll`（普通文字当字面量；正则模式 `$1` 按捕获组展开，组引用写错整条按普通文字）；编辑器加 `replaceCurrent` / `replaceAll`（整篇一次替换、一条可撤销的编辑、只读态不改）；顺带修 753 的隐患（文本正在变时不挂命中底色，行边界夹在正文长度之内）；搜索条选项菜单加「替换」。新增 4 个文案键。钉子：`EditorSearchTest` +5、`EditorSearchWiringTest` +1、`FileEditorWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㉜。

- **754**：**文本编辑器搜索 · 搜索条** —— 文件页「更多」列表加「搜索」（预览里先切到代码段）；搜索条一行：检索框、命中计数、上一处 / 下一处、选项菜单（大小写 / 正则 / 全词）、关闭；查询或开关一变就重找，关掉摘底色，搜索条开着时返回先关它。检索框由根宿主统一让位。新增 8 个文案键。钉子：`FileEditorWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㉛。

- **753**：**文本编辑器搜索 · 查找** —— `:editor` 新增纯函数 `EditorSearch`（大小写 / 正则 / 全词；命中存扁平数组，往后 / 往前二分）与 `EditorSearchOptions`；编辑器加 `setSearch` / `findNext` / `findPrevious` / `clearSearch`，当前命中选中并滚进视口，命中底色只挂可见行附近；句柄加 `matchCount` / `currentMatch` / `searchInvalid`。钉子：新增 `EditorSearchTest`（10 条）、`EditorSearchWiringTest`（3 条）；`EditorPaletteTest` +2。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㉚。

- **752**：**文本编辑器转到指定行** —— `:editor` 新增纯函数 `EditorScroll`（把某一排滚进视口的纵向算术）与 `BranchbaseEditorView.goToLine`（停甩动、摆光标、纵向自己滚、横向跟上；框架那条路被 `computeScroll()` 覆写挡着），句柄加 `lineCount` 与 `goToLine`；文件页「更多」列表加「转到指定行」，预览里先切到代码段再跳。钉子：新增 `EditorScrollTest`（5 条）、`EditorGoToLineWiringTest`（2 条）；`FileEditorWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㉙。

- **751**：**文本编辑器统计** —— `:editor` 新增纯函数 `EditorStats`（字节 / 字符 / 单词 / 中文 / 行数，口径见清单 §3.8），文件页「更多」列表挂动作行「统计」弹出弹窗，五个数一行一个。钉子：新增 `EditorStatsTest`（8 条）；`FileEditorWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㉘。

- **750**：**文本编辑器功能清单 M2 排期回写** —— 用户裁决：「语法选择」挪到高亮引擎那一单（引擎排在 M2 之后另立一批）；三批连着做、每批出一个 debug 包给用户验（750–765：查找 / 读入与写回 / 设置页，见清单 §5.1）；`versionName` 沿用 2.3.5。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㉗。

- **749**：**编辑器不换行档按先往哪边挪定手势归属** —— 748 真机：自动换行档已不骤停，不换行档照旧被外层 `HorizontalScrollView` 一见手指横向漂过触摸容差就接走。容器改为按方向决定要不要接手：手指第一次挪过触摸容差时纵向不小于横向，这一整下就归输入框；横向更多才归容器（横向滚动照旧）；自动换行档整段归输入框（748 在输入框里按换行档拦的做法并入这里）。框架的拖动滚动会顺手把输入框横向带着走，横向只归外层管，输入框处理完触摸事件把横向滚动按回 0。抬手后的惯性没有单独取证（748 的诊断日志在读之前被系统日志缓冲冲掉；748 真机上自动换行档抬手后的手感已正常）。钉子：`EditorWrapScrollTest` 改判据（3 条）。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㉖。

- **748**：**编辑器换行档斜着划不再被横向滚动容器抢走** —— 747 真机录屏：20 次滚动有 18 次以高速骤停，骤停时刻与手指横向漂移达到触摸容差吻合（外层 `HorizontalScrollView` 只看横向漂移，漂过容差就接走手势，输入框收到 `ACTION_CANCEL`；换行档没有横向可滚，接走之后内容一动不动）。`CodeEditText` 换行档在 `ACTION_DOWN` 时 `requestDisallowInterceptTouchEvent(true)`，不换行档照旧。抬手后的惯性未做（录屏里没有一次带惯性尾巴，读代码找不出原因，下一步上真机取证）。钉子：新增 `EditorWrapScrollTest`（2 条）。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㉕。

- **747**：**编辑器换行档滚动不再逐帧量文字** —— 746 真机上开着自动换行上下滑会卡：`drawWrapArrows` 每帧给可见的每一拍各量一次文字（`Layout` 在 `DynamicLayout` 里取不到 `TextLine`，`getPrimaryHorizontal` 退回按段量文字，正文又带着整段 span）。箭头位置改为按拍缓存，排版不变时每一拍只量一次、滚动时只查表；文本变化、重新布局、换排版时清空（`CodeEditText` 新增 `onLayoutChanged`）。钉子：`EditorWrapArrowTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㉔。

- **746**：**编辑器续拍不画行号、拍尾箭头不再压字** —— 745 真机上换行真的折下来后暴露出两处：行号栏给每个逻辑行的每一拍都画了号（744 之前换行从没真的折过，没被看到）；拍尾箭头画在最后一个字上面（`Layout` 在从左往右的正文里主 / 副横坐标都落在字符左缘）。行号只给第一拍画；拍尾箭头改按「最后一个可见字符的左缘 + 这个字的宽度」定位，代理对按整对算；右侧留白 14dp → 16dp。钉子：`EditorWrapArrowTest` 改判据并 +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㉓。

- **745**：**编辑器折行处两端画箭头、续拍缩进** —— 自动换行折出来的续拍和真正的换行分不清，用户拿参考项目截图报「没有自动换行标识」；`BranchbaseEditorView` 在换行档逐拍画灰色 `↩`（拍尾紧跟最后一个可见字符、拍头落在续拍缩进里），新增 `WrapIndentSpan`（第一拍不缩、续拍缩进 14dp），配色加 `wrapArrow`，清单里「显示自动换行箭头」从 M2 改为已做。钉子：新增 `EditorWrapArrowTest`（4 条）。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㉒。

- **744**：**编辑器自动换行按视口折行** —— 743 真机上自动换行开着、长行却整行排到底被裁掉（外层横向滚动容器量孩子时宽度不设上限，`MATCH_PARENT` 折不了）；`CodeEditText` 覆写 `onMeasure` 在换行档把宽度钉成视口宽度，`BranchbaseEditorView` 量之前把它交下去。钉子：`EditorAppearanceTest` 改判据。**只 +1**：不动 `versionName`。见 §二 2.3.5 ㉑。

- **743**：**符号栏标签名字居中并随栏收起** —— 742 真机上收起态的符号栏左上角冒出蓝色的「默认」压在代码上（标签栏整条在栏的上沿之外，画到栏外的部分没被裁掉）；`SymbolBarView` 覆写 `dispatchDraw` 把子视图裁在栏内，标签名字按栏宽居中、指示条跟着名字走。钉子：`SymbolBarWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ⑳。

- **742**：**文件页工具顶栏与动作那排平齐** —— 741 是工具顶栏单独一排、动作在它下面；用户看过 741 的真机截图后改的裁决「更适合平齐」，`FileViewerToolBar` 多一个右侧尾槽，壳里动作那排搬进尾槽（同一行、垂直居中）。钉子：`FileViewerDirectEditTest` 的工具顶栏那条改成「平齐」判据。**只 +1**：不动 `versionName`。见 §二 2.3.5 ⑲。

- **741**：**文件页工具顶栏与「更多」列表** —— 视图轨道卡 `FileViewModeTrack` 删除；新增 `FileViewerToolBar`（单独一排、在最上面，只有「更多」一枚入口，沿用顶栏小卡卡面）与 `FileViewerModeSheet`（底部弹出的列表：每段一行，当前那段行尾是勾）；壳里工具顶栏排在动作那排之前，不按「正文就绪」开关。钉子：`FileViewerViewModesTest` / `FileEditorWiringTest` 改判据，`FileViewerDirectEditTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ⑱。

- **740**：**文件页打开即编辑、头部拆除、返回改预测性返回** —— 不再有 `editing` 开关与「编辑」按钮，草稿跟着正文走、正文就绪且草稿与正文一致时查落盘的草稿（存在且不同就进恢复决策页）；`FileViewerScaffold`（返回卡片 + 文件名卡片）拆掉，文件名在副栏；新增 `GuardedPredictiveBackHandler`：手势期间整页跟手、露出上一页，没改动才离开，有改动先弹草稿守卫、页面弹回原位；三条提交路成功后不退出编辑态，本地提交补上「正文跟上草稿」；只读正文 / 行号锚点解析 / 纯文本只读正文与悬挂缩进 / 模块「编辑」共享键一并删，宿主 `RepoRoute.File` 只带路径。视图轨道留到下一单。钉子：新增 `FileViewerDirectEditTest`（7 条），四个测试改判据，`FileViewerThemeTest` 删除。**只 +1**：不动 `versionName`。见 §二 2.3.5 ⑰。

- **739**：**文件页 Git 侧栏退场** —— 文件页不再向根层宿主上报上下文（`RepoRoute.File` 的在场判定 `Delegated` → `Absent`），只喂侧栏的状态与决策页（加深 / 合并 / 四个写出口 / 上游 / 分叉决策 / 本地 diff）一并删，决策页只剩敏感内容 / 暂存提交 / 提交身份 / 草稿恢复 / 离线冲突；侧栏「更多」里的「编辑」出口删掉。钉子：四个测试改成「文件页不再上报」，两个测试的反馈写入下限 20 → 12。**只 +1**：不动 `versionName`。见 §二 2.3.5 ⑯。

- **733**：**文本编辑器行操作 9 项与工具弹窗** —— 纯函数 `LineOps` + 公开枚举 `LineOp`（复制 / 剪切 / 删除 / 清空 / 重复行、大小写、增减缩进；选区停在行首时那一行不算；缩进单位四个空格）；`EditorController.runLineOp` 驱动，复制 / 剪切写剪贴板，各记一条可撤销的编辑；文件页顶栏铅笔图标弹出工具弹窗（「自定义」与图标留到 M3）。新增 10 个文案键。钉子：`LineOpsTest`、`LineOpsWiringTest`、`FileEditorWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ⑩。

- **732**：**文本编辑器自动换行开关** —— `BranchbaseCodeEditor` 加 `wordWrap: Boolean?`（null 跟着排版走，非 null 按调用方给的来；代码排版开换行时行号仍按逻辑行画）；换排版 / 换行后最上面那一行留在顶上；文件页副栏右侧加开关，编辑态与只读态同一档，合并冲突页不变。新增文案键 `editor_status_wrap`。钉子：`EditorAppearanceTest` 两条改判据、`FileEditorWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ⑨。

- **731**：**文本编辑器行列与编码副栏** —— `EditorLines.lineAndColumnAt`（行列都从 1 起）+ `EditorController.cursorLine` / `cursorColumn`；文件页视图轨道下面加副栏：左文件名，右「行」「列」与编码（这一批固定 UTF-8）各一个单元。新增文案键 `editor_status_line` / `editor_status_column`。钉子：`EditorCursorWiringTest`、`EditorLinesTest` +4、`FileEditorWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ⑧。

- **730**：**文本编辑器当前行高亮** —— 光标所在逻辑行铺浅黄（浅色 `#FFF8C5`、深色压暗的半透明黄），从行号栏左缘到编辑器右缘，画在行号与正文下面；自动换行时铺满整个逻辑行，只读与有选区时不画。钉子：`EditorCurrentLineTest`、`EditorPaletteTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ⑦。

- **729**：**文本编辑器撤销 / 重做** —— 自建编辑栈 `EditorHistory`（连续打字 / 退格 / 向后删除并成一条，输入法合成并成一条）；`EditorController` 句柄供页面调 `undo()` / `redo()` 并给图标置灰；文件页编辑态顶栏加两枚图标（图标清单 116 → 118 个），新增文案键 `action_redo`。钉子：`EditorHistoryTest`、`EditorHistoryWiringTest`、`FileEditorWiringTest` +1。**只 +1**：不动 `versionName`。见 §二 2.3.5 ⑥。

- **728**：**文本编辑器换内核：Sora 出、EditText 进，语法高亮随之下线** —— `:editor` 改为 EditText 打底（行号 / 等宽 / 两种排版 / 括号配对 / 只读 / 配色 / 按行锚点都保住，补纵向惯性滚动）；tm4e 是打包在 Sora AAR 里的 Sora 分支、官方包不在 Maven Central，删依赖即无高亮，按用户裁决第一批不带高亮、解析引擎另排一单；高亮管线 / 崩溃守望 / 预热 / 设置页那一组 / 11 个文案键一并拆，24 个语法文件留着。钉子：`FileEditorWiringTest` 5 条、`EditorLinesTest`、`BracketMatcherTest`。**只 +1**：不动 `versionName`。见 §二 2.3.5 ⑤。

- **727**：**文本编辑器功能清单其余各条裁决 + 菜单与符号栏自定义设计** —— §6.1：另存为 / 三段结构暂不做、新文件保留偏好要做、拖拽排序二期；新增 §7：自定义项 = 自定义哪些功能上工具栏的工具弹窗、符号栏上限 6 个标签页 × 21 个键位、一期不含任何拖拽排序；更正「JSON 文件下切换注释不显示」与截图不符。**只 +1**：不动 `versionName`。见 §二 2.3.5 ④。

- **726**：**文本编辑器功能清单 §6 六条裁决回写** —— Sora 依赖移除（连带：tm4e 解析引擎要另配）；大文件分页做、上限未定；多文档形态要（多文档抽屉 / 新建文件 / 最小化 / 置顶）；「自定义」菜单项 = 「添加自定义项」；翻译模式不自带引擎、走 `:translate` 现有后端；语法文件管理短期内不开放、只留带小锁图标的占位。阶段 M1–M5 仍未排期。**只 +1**：不动 `versionName`。见 §二 2.3.5 ③。

- **725**：**「仓库」Tab 顶栏右上角加「本地仓库」图标入口** —— 纯图标方块卡（与返回小卡同一套卡面），与「仓库 / 星标」两枚来源卡同一行平齐；只在提交模式为「本地仓库（Git）」时出现；点击直接打开独立页。画在搜索行之下：列表滚起来搜索行收进顶栏时盖在它身上，折叠到底不再摆放。个人页那一格不加入口。新增钉子 `MyReposLocalEntryWiringTest`（5 条）。**只 +1**：不动 `versionName`。见 §二 2.3.5 ②。

- **724**：**本地仓库列表从个人页子页拆成主界面独立页面** —— `SubPage.LocalRepo` 删除，页面改由 `MainRoute.LocalRepos`（depth 3，排在所有页面之上）渲染；首页「本机 · 本地仓库」/ 设置 → 存储 / 提交模式 / 仓库对比页的 0 文件卡四个入口直接打开它，返回回调用它的那个页面（仓库页留在返回链里，不再清栈）。新增钉子 `LocalRepoStandaloneWiringTest`（4 条）；`ProfileSubPageStackTest` / `SettingsSpecTest` 去掉 `LocalRepo`。`versionName` 2.3.4 → **2.3.5**（用户给的测试版本）。见 §二 2.3.5 ①。

- **723**：**「本地仓库」的仓库操作抽屉拆成独立页面** —— 点一行从贴底弹窗改成独立页面 `LocalPage.Repo`，按分支管理页版式重绘（状态卡标签 + 操作四行卡 + 分支两行 + 推荐卡 + 危险区）；「进入 Git 工作台」砍掉（工作台在混合侧边轨道里），连带删 `enterRepo` / `onOpenInApp` / 三个文案键；子页做完回调用它的页面（返回栈）；状态不用「·」拼成一句。钉子：`LocalRepoPageWiringTest`（4 条）、`GitWorkbenchWiringTest` 两条、`SystemBarInsetsTest` 登记。`versionName` 2.3.3 → **2.3.4**（用户给的测试版本）。见 §二 2.3.4 ①。

- **722**：**语言筛选的选项常驻补全** —— 浮窗只列账号里出现过的语言，账号没有底层语言的仓库时「底层」段与 C++ / Rust / Go 都不出现；现在三档大类与它们声明的 18 种语言常驻（账号没有的行尾写 0），未归类语言仍接在「全部」末尾，分段固定四段。删掉 `LegacyRepoLanguages` 兜底。钉子：`RepoFilterTest` 两条改成新口径并加一条，`RepoFilterPanelTest` 加一条。**只 +1**：不动 `versionName`。见 §二 2.3.3 ⑪。
- **721**：**仓库页的语言筛选从抽屉改成浮窗** —— 贴底抽屉（`CardDrawer`：全屏 Dialog + 遮罩 + 240ms 升降）换成贴「语言」入口卡下沿的浮窗（`Popup`，与 issue 筛选、发布数量卡同一套）：不设标题、没有遮罩、宽 300dp、语言列表限高 400dp 滚动；分段控件 / 「不限语言」/ 语言行不变。`ProfileRepositories` 不再持有 `drawerOpen`，开合归入口卡自己。新增钉子 `RepoFilterPanelTest`（3 条）。**只 +1**：不动 `versionName`。见 §二 2.3.3 ⑩。
- **720**：**数量卡加浮窗：全部 / 发行版 / 预发行版 / 标签** —— 点顶栏右端的数量卡弹出单列浮窗（与 issue 筛选浮窗同一套），选中即生效并收起；前三档在已加载的发布里纯客户端筛选（草稿只在「全部」里），「标签」走 `GET /repos/{o}/{r}/tags` 画标签列表（标签名 + 短提交号 + 日期；有对应发布的用发布时间，没有的现取 `GET /repos/{o}/{r}/commits/{sha}`）。数量卡显示当前视图已加载的条数，有筛选生效时走主色并压一枚圆点。网页端发布页没有发行版 / 预发行版筛选，这两档按用户描述做。新增 `ReleaseFilter.kt` / `TagRow` / `parseTags`；文案新增 4 个键、10 份 `strings.xml` 齐全；钉子 `ReleaseFilterTest`（7 条）与 `ReleaseTopBarTest`（5 条）。**只 +1**：不动 `versionName`。见 §二 2.3.3 ⑨。
- **719**：**发布数量挪进顶栏右上角** —— 「发布 · N」那一行整个撤掉，数字做成与返回小卡同形的方块卡（32dp 见方、9dp 圆角、Subtle 阴影）画在顶栏右端、「新建发布」的右边；上千条压成 `1.2k` / `12k`。已加载的条数由发布列表经 `onCount` 报给仓库页那一层。新增钉子 `ReleaseTopBarTest`（3 条）。**只 +1**：不动 `versionName`。见 §二 2.3.3 ⑧。
- **718**：**发布页「新建发布」的加号挪进顶栏** —— 加号从「发布 · N」标题行右侧的 30dp 圆钮改成与返回小卡同形的方块卡（32dp / 9dp 圆角 / Subtle 阴影 / 18dp 图标），画在仓库页顶栏的 `actions` 槽里，只在发布页且有写权限时出现；写权限由发布列表判定后经 `onCanPush` 报上去。**只 +1**：不动 `versionName`。见 §二 2.3.3 ⑦。
- **717**：**筛选入口的角标不再显示数字** —— 角标原本写的是生效的筛选维度数（只选一维状态就是 1），列表页上的数字会被读成「筛出来几条」，筛空了还写着 1 像数据错了（用户真机指出「列表上没有，但角标上显示有 1」）；改成 8dp 圆点，中心压在入口卡右上角、浮窗打开时收起，入口图标在有筛选生效时仍走主色。**只 +1**：不动 `versionName`。见 §二 2.3.3 ⑥。
- **716**：**issue 页右上角加筛选入口与浮窗** —— 顶栏右端多一枚与返回小卡同形的入口（`Tune` / 打开时 `Close` / 生效时主色 + 角标），点开是贴入口下方的浮窗：状态四段（全部 / 开启 / 活跃 / 已关闭，带计数）、作者、标签（含「无标签」）、排序（依据 + 顺序）、清除筛选。全部 / 开启 / 已关闭走 REST 列表的 `state` / `creator` / `labels` / `sort` / `direction`；「活跃」与「无标签」只有搜索认得，走 `GET /search/issues`（`category:planned OR category:started` / `no:label`，带 `advanced_search=true`）。默认筛选的路径与缓存键和之前逐字相同。`IssueItem` 加标签与作者头像，议题行标题下多一行标签药丸。新增钉子 `IssueFilterTest`（11 条）与 `IssueListParseTest`（5 条）。新增 15 个文案键、10 份 `strings.xml` 齐全。**只 +1**：不动 `versionName`。见 §二 2.3.3 ⑤。
- **715**：**修资料库里的硬错** —— `VERSION-NOTES.md` 十处指向归档的链接 `archive/…` → `../archive/…`（从 `docs/specs/` 出发原先解析到不存在的 `docs/specs/archive/`）；版本规则里会随每次提交过期的数字（「现在 462 个提交 / versionCode 449」「当前版本（2.0.1）（424 → 449）」）改成不带数字的写法，`branchbase-version-bump` 速查同步；`home-todo-empty.md` 两个链接改指搬走后的 `ui-kit/.../uikit/LoadState.kt` 与 `theme-api/.../theme/ThemePalette.kt`；`docs/archive/README.md` 记一笔归档正文里的相对链接点不开、按「只搬不改」不改写。全仓 Markdown 断链 36 → 19，剩下的都在归档正文里。**只 +1**：不动 `versionName`。见 §二 2.3.3 ④。
- **714**：**入库规则文件改成机器中立** —— `AGENTS.md`、`.agents/skills/` 六个（build-release / core-rust / device-verify / ui / style / modules）、`PLAN.md` 三处删掉只对旧机（aarch64 proot、约 1 GB 内存）成立的断言：「本机约 1 GB 内存会 OOM」「本机没有 NDK / clang」「`-Xmx3072m` 被 `GRADLE_USER_HOME` 覆盖成 1536m」「只能走 `mcp__android__*` / `android-test` / `adb-shell` / `mcp__dsha-*`」；纪律保留（走所在环境的单槽包装、不裸跑 gradle、改过 Rust 后真机验收装 CI 包），机器语法与设备通道指向该环境的本地说明。`branchbase-device-verify` 顺手删掉已在 648 移除的「应用监控」入口；ui / style / modules 三个 skill 的变体名改成 `ci.yml` 实际跑的 `:app:testStandardDebugUnitTest` / `:app:compileStandardDebugKotlin`。**只 +1**：不动 `versionName`。见 §二 2.3.3 ③。
- **713**：**应用内分支字形的曲线与应用图标画反了，按图标改正** —— `BranchGlyph.kt` 的曲线原先按圆心 (18,18) 画（从基点圆上方离开、水平接进分支端点圆左侧），应用图标 `ic_launcher_foreground.xml` 是圆心 (9,9) 的那条（从基点圆右侧水平离开、竖直向上接进分支端点圆下方）；外接正方形左上角 (9,9) → (0,0)、底描边 `drawArc(180°, +90°)` → `drawArc(90°, −90°)`、点亮段与光点同步改按 (9,9) 算。登录页品牌位、消息页下拉刷新指示器等所有应用内字形都走这一处。核对：图标截图里的字形与两种几何逐像素比对，IoU 0.964 / 0.671。新增钉子 `BranchGlyphGeometryTest`（3 条，对旧几何全红）。**只 +1**：不动 `versionName`。见 §二 2.3.3 ②。
- **712**：**下拉刷新指示器更替为分支字形** —— `:ui-kit` 新增 `loading/`（`BranchGlyph.kt` + `BranchPullToRefresh.kt`）：自建下拉刷新容器把列表推开、间隙 1:1 跟手（阈值 88dp / 保持 72dp），不再用 Material 3 `PullToRefreshBox` 的覆盖式转圈（它的 `distanceFraction` 回推不更新、松手后会被刷新开关带着跳）；消息页的下拉刷新、首帧提示（后台回源超过 150ms 撑开间隙）、分页 footer 三处换用，是首个试点。`versionName` 2.3.2 → **2.3.3**（用户裁决「这版效果可以」「应该抬到 2.3.3 了」）。见 §二 2.3.3 ①。
- **711**：**自述文件「先看这一条」换成新文案（中英两版同步）** —— 标题从「正式版 v2.3.0 带着一大批测试性功能」改成「截至 v2.3.2，这仍是一个半成品」，正文直说整个项目仍有大量不足、整体属于「草台班子」式的半成品，细节要靠日常使用的经验反馈与各类机型的数据收集；列出四条已知的下一步计划（本地化翻译停滞、工作台侧轨玻璃化的降级方案未定、编辑器考虑自写引擎、交互与 UI 细节仍在打磨）；v2.3.0 那批功能清单与「为什么这样发」一段删掉。**只 +1**：不动 `versionName`。见 §二 2.3.2 ④。

- **710**：**文件列表对齐 GitHub 网页端** —— 图标（裸图标：蓝色实心文件夹 / 灰色线性文档）、颜色（色板新增 `treeFolder` / `treeMuted` / `treeDivider`）、排版（40dp 平铺行 + 行间横线 + 左右竖线，行卡片与「新建」悬浮球的阴影都去掉）；右列从文件大小换成每个条目最后一次提交的时间（GraphQL `Commit.history(path:, first: 1)`，一个目录一次查询）；路径检索框平铺成表格首行、滚到状态栏下沿就停。**只 +1**：不动 `versionName`。见 §二 2.3.2 ③。

- **709**：**去掉侧滑返回时页面左缘的那条黑边** —— 392 引入的左缘阴影（14dp、透明度 0.16 × 手势进度，渐变最黑的一端在远离页面那侧），708 起它贴在缓存的上一页上才显眼；`PageCell` 删掉这段绘制，钉子改成「阴影不许回来」。**只 +1**：不动 `versionName`。见 §二 2.3.2 ②。

- **708**：**返回缓存预加载：八处切换器全开** —— `PageSwitcher` 只留返回缓存一条路径（必填 `backCache`：当前页按返回会依次落到的页），封顶 3 层、空闲预热、淡化档也留；八处调用点按真实返回栈给链；侧滑手势期间预览上一页、底栏跟着露出；内存吃紧时只留紧邻上一页。`versionName` 2.3.1 → 2.3.2（用户给的测试版本）。见 §二 2.3.2 ①。

- **707**：**「安装方式」面板加「应用不在前台时直接拉起安装器」** —— 默认关：横幅 + 通知栏「安装」按钮；开：全屏意图直接拉起（要用户授予「全屏通知」，没授予时按关那套走并给去授权入口）。更新包的完成通知改由 App 在校验通过后发。**只 +1**：不动 `versionName`。见 §二 2.3.1 第 62 条。

- **706**：**切到后台时弹一次下载横幅** —— 有任务在跑、应用从前台切到后台（防抖 1 秒）、且实际没上岛时弹一条横幅并记一行日志；每个任务只弹一次，单任务带进度、多任务报数量，复用「下载完成提醒」渠道。**只 +1**：不动 `versionName`。见 §二 2.3.1 第 61 条。
- **705**：**授权页从 application context 拉起补上 `NEW_TASK`** —— `installDownloadedApk` 先把 context 拆到 Activity 为止，拆不到才给「安装未知应用」授权页的 Intent 补 `FLAG_ACTIVITY_NEW_TASK`（更新链路传的是 application context，不带就当场抛异常、授权页从没开过）；从 Activity 拉的两条路不变。**只 +1**：不动 `versionName`。见 §二 2.3.1 第 60 条。
- **704**：**新增「应用帧率」二级入口与功能** —— 「通用」页加一行入口，四档（跟随系统 / 120 / 90 / 60）在独立页；API 30+ 用 `preferredRefreshRate`、API 24–29 退到 `preferredDisplayModeId`，只管本应用自己的窗口，屏幕不支持退回跟随系统。**只 +1**：不动 `versionName`。见 §二 2.3.1 第 59 条。
- **703**：**新增「下载行为」日志** —— `:downloader` 逐环节发一行（入队 / 开始 / 每 10% 进度 / 跳转 / 响应 / 完成 / 失败 / 取消 / 重试，带用时与均速），壳接到 `Logger`，tag「下载」；不写整条地址与异常原文。**只 +1**：不动 `versionName`。见 §二 2.3.1 第 58 条。
- **702**：**系统安装器拉起这一段补全日志** —— `installDownloadedApk` 的三种结局（已交给系统安装器 / 拉起失败 / 没有「安装未知应用」授权）各写一行，tag `[SystemInstaller]`。**只 +1**：不动 `versionName`。见 §二 2.3.1 第 57 条。
- **701**：**静默安装的包改经管道交给 `pm`** —— `cat '<包>' | pm install -r --user 0 -S <字节数>`，root 与 Shizuku / adb 两档共用同一条命令；FUSE 上的安装包不再重定向成 `pm` 的标准输入（那个 fd 经 binder 交给 system_server 时被内核按 SELinux 拒）。**只 +1**：不动 `versionName`。见 §二 2.3.1 第 56 条。
- **700**：**Actions 页分段卡上滑时收束成顶栏右上角的蓝色按钮** —— 卡片与蓝色选中块按矩形插值收进顶栏那一行（与返回小卡平齐），按钮显示当前段名、可点切换；收束态切换后保持收束且不留占位，滚回顶部才展开。**只 +1**：不动 `versionName`。见 §二 2.3.1 第 55 条。
- **699**：**「提交到已有分支」提交成功后同样清掉草稿** —— 与向导同一套清理（草稿本体 + 旁挂文件 + 空目录），提交失败不清。**只 +1**：不动 `versionName`。见 §二 2.3.1 第 54 条。
- **698**：**向导提交成功后清掉草稿** —— 第②步 `commitFiles` 成功后清草稿（连旁挂文件与空目录）；同一条分支不再重复提交，草稿清掉后换分支名被拦。**只 +1**：不动 `versionName`。见 §二 2.3.1 第 53 条。
- **697**：**「PR 行为流程」页拆成七个功能平铺，每个环节都有独立入口（兜底冗余）** —— 面板从一行变七行；新增草稿箱 / 新建分支 / 提交到已有分支 / 为已有分支开 PR 四个页，接进分支对比与 PR 列表；向导保留为主路径。**只 +1**：不动 `versionName`。见 §二 2.3.1 第 52 条。
- **696**：**新分支名不再预填 `patch-1`，改为推荐格式与组合** —— 向导第①步的输入框初值改为空；空着时给两组推荐：格式（前缀，点了自己补完）与组合（`fix/<改动文件>`、`类型/日期`、`patch-N`，都不与现有分支重名）。**只 +1**：不动 `versionName`。见 §二 2.3.1 第 51 条。
- **695**：**「开 PR 一条龙」更名「PR 行为流程」并提上「更多」列表；它与仓库设置各自拆成独立全屏页、按仓库页版式重绘；设置二级入口砍掉** —— 「更多」列表新增一行「PR 行为流程」（图标另造），后缀拆进页内的功能面板；两个页面各接一条全屏路由，版式按分支管理页重画；`RepositorySettingsContent` 删除；10 份 `strings.xml` 全部更名。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㊿。
- **694**：**「更多」的三个子页返回回到「更多」、预测性返回跟手** —— PR / 提交 / 设置 改成「更多」这一格里的子页（`MoreRoute` + 嵌套 `PageSwitcher`），系统返回、手势返回、左上角箭头都回到列表而不是退出仓库页。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㊾。
- **693**：**底栏第一格换成 Lucide 的房子图标** —— 新增 `LucideIcons.House`（描边，几何逐字取自上游 `icons/house.svg`），`bottomTabs` 第一格从 Material 的圆形 i 换成它；ISC 许可写进 `THIRD-PARTY-NOTICES.md`。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㊽。
- **692**：**仓库页底栏横向间距收紧：单格 72 → 56dp** —— 5 格整条栏 366 → 286dp，图标间距 50 → 34dp，图标保持 22dp 不缩；引擎 `metrics` 与两条底栏各加一个可选的单格上限参数，只动仓库页这一条。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㊼。
- **691**：**四项挪进「更多」页，⋮ 弹窗面板移除** —— 底栏第五格从尾部手柄变成普通 Tab「更多」，拉取请求 / 提交 / 分支同步 / 设置 搬进 `RepositoryMoreContent`；`MoreBubble.kt` 连同 `Popup`、展开状态、返回键先收面板一并删除，`FloatingBar` / `GlassBar` 的 `trailing` 槽位撤掉。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㊻。
- **690**：**底栏「更多」手柄换成新画的包裹箱图标** —— 手柄原本是 ⋮，用户要一只不复用 `Archive` 的包裹箱；新增 `CustomIcons.Parcel`（等轴测纸箱 + 封箱胶带，四块填充），`MoreBubbleHandle` 收起态画它、展开态仍是 `✕`，台账 `MoreOpen` → `ParcelOpen`（仍降级）。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㊺。
- **689**：**空顶栏从 48dp 收到 24dp** —— 688 的真机截图里路径条离状态栏太远、顶上一大块空白；用户给的期望图是同一套内容整体上移 24.75dp（99px @ 4x），`CodeTopBarHeight` 48dp → 24dp，顶栏仍全透明、路径条仍带描边跟着列表滚。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㊹。
- **688**：**顶栏那层灰底去掉，回到全透明** —— 687 按「回退到683」原样恢复了 683 的内容，而 683 正是铺 `Primer.Gray100` 那层底的提交（用户：「顶部的那块不同色差怎么还在？」，裁决「全透明」）；`RepositoryCodePage.kt` 与两个测试文件回到 682 的内容，687 的检索框描边保留。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㊸。
- **687**：**回退到 683 的顶栏，检索框加描边** —— 685 的胶囊检索框 + 686 的封顶阴影用户真机看后说「很怪」（两层影子叠在白底上）；五个代码文件回到 683 的内容（空顶栏 + `Primer.Gray100` 的底，路径条跟着列表滚），`PathFilterBar` 卡面外加一圈 1dp 描边。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㊷。
- **686**：**文件列表页的顶栏加一层封顶的阴影** —— 685 的底带与页面同色，内容滚到它底下没有东西说明「这里压着一层」（用户：「主要是它顶部没有封顶的阴影，看起来很空」）；底带往下投一层 `Float` 档的影子，形状比屏幕宽一圈、只留底下 32dp（两端不淡、不漏到状态栏）。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㊶。
- **685**：**文件列表页的顶栏改成路径检索框** —— 681 的空顶栏透明（没封顶）、683 铺灰底有色差（684 已回退）；顶栏改成胶囊形的路径检索框（48dp、放大镜、等宽字路径、匹配档位牌），钉在顶部，列表从它底下穿过，底带与页面同色。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㊵。
- **684**：**回退 683（空顶栏的底）** —— 683 铺的那层 `Primer.Gray100` 与页面底有色差（用户：「这个版本因为视觉色差问题感觉很丑」）；`git revert` 683，顶栏那一截回到全透明。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㊴。
- **682**：**「新建」悬浮球挪到右下角并放大** —— 679 的悬浮球只在本地有克隆时出现，用户切到「网页单个提交」也看不到；挪到右下角（离底边 72dp，适配单手）、64dp 大圆、底色取用户截图（色板新角色 `Primer.FabSurface`，浅 `#DDE5FC` / 深 `#232C4B`）；任何提交模式都画，没有本地克隆时只建文件（交给文件页走网页提交）。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㊲。
- **681**：**文件列表页加一块透明空顶栏** —— 679 之后路径条直接顶在状态栏下面、整页同一种卡面平铺（用户：「纯到顶的平铺确实不好看」）；顶部留 48dp 不画卡片的透明留白，路径条与列表从它底下穿过（路径条用 offset 跟着列表滚动量走，不进 LazyColumn 的 item）。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㊱。
- **680**：**文件列表入口挪到概览页** —— 679 把文件列表拆成独立页面后入口还留在底栏（`</>`）；概览页在星标 / 复刻 / 关注下面、「自述文件」上面加一整行入口（`FilesEntryRow`），底栏撤掉代码格剩 4 项 + ⋮；新文案键 `label_file_list`（10 份语言，非中英文为机器草稿）。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㉟。

- **679**：**文件列表拆成独立页面** —— 原本是底栏 `</>` 一格（顶栏返回卡在子目录里先退目录、底栏占一截、列表尾部要给悬浮栏留位）；搬进 `RepositoryCodePage.kt` 成全屏子路由 `RepoRoute.Code`，没有顶栏，「新建」改右上角悬浮球；子目录里侧滑返回按拖动距离分档（近处回上一层、远处退出整页、没拖够弹回），根目录走默认预测性返回。底栏 `</>` 本次保留，680 撤掉。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㉞。

- **678**：**账号探测日志补上账号 id 与登录方式** —— `GET /user` 的探测日志只写 `login@host tok=… @时刻`，同一 login 的两条账号记录（两种登录方式各记一条）打出来一模一样（真机日志里每次冷启动都连着两行）；探测上下文改成 `login@host id=… 方式=OAuth｜令牌｜未知 tok=… @时刻`，`AccountChecksTest` 19 → 22 例。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㉝。
- **677**：**主界面外层切换器开两格** —— 672 的两格只开在个人页内部，关闭个人页走外层单格，Tab 骨架从零重组（真机日志：关闭个人页 46 次里 40 次 500ms 内有 ≥100ms 慢帧、28 次绘制 ≥80ms；子页退栈 50 次里只有 3 次）；外层 `PageSwitcher` 传 `keepPreviousCell = true`，`TwoCellSwitcherTest` 的钉子改成「只开了个人页与主界面外层」。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㉜。
- **676**：**仓库列表取数日志区分缓存命中与回源** —— 个人页 `loadRepos` 与主界面「仓库」Tab 的 `load` 在 TTL 内命中缓存时也写「`GET /user/repos → 200`」，59 条日志里绝大多数没发请求；两处加 `wentToNetwork` 标记（只在真的进到 fetch lambda 时置位），缓存命中改记「缓存未过期，零请求」，新增 `ReposCacheLogWiringTest` 钉住。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㉛。
- **675**：**静默安装改流式（`pm install -S`）** —— 下载落在 FUSE 路径上，root 与 Shizuku 两档都把路径直接交给 `pm install`，system_server 按路径读被 SELinux 拒（`System server has no access to read file context u:object_r:fuse:s0`），两档静默安装都失败、退回系统安装器；改成 `pm install -r --user 0 -S <字节数>` + 标准输入接安装包，路径只由 shell / root 打开，不落临时文件。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㉚。
- **674**：**「通知显示模式」更名「应用内消息流」并抽成二级入口** —— 通用页上就地展开的四档单选与「说明」段落改成一行入口，四档搬进独立页 `MessageStreamScreen.kt`（`SubPage.MessageStream`）；说明文案 `note_notification_settings_desc` 与旧键 `label_notification_display_mode` 从 10 份 `strings.xml` 与 `tools/i18n/strings.tsv` 删除，新键 `label_in_app_message_stream`。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㉙。
- **673**：**通知栏能力拆成五项 + 四个 App 开关** —— 「能不能发通知」拆成通知栏 / 锁屏 / 横幅 / 灵动岛 / 静默五项各自探测与给出路（`:downloader` 的 `NotificationCapabilities`）；设置页「设备与权限」五行状态 + 「通知方式」四个开关（`notif_*` 四键）；锁屏逐条 `setVisibility`、静默逐条 `setSilent`、上岛总开关、横幅另起两条 HIGH 渠道按开关路由；真机实测 ColorOS 按应用开关可读（`OplusAppSwitches`），上岛 `colorized` 改按实测分叉（`LiveUpdateRules`，本机带上反而不可提升）。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㉘。
- **670**：**返回操作自己留痕（侧滑 / 点按 / 取消）+ 钉子** —— 采侧滑帧基线时日志分不出侧滑、点按与取消，用户要求给操作上日志；`PredictiveBack.kt` 加纯函数 `backPhaseLabel`（开始 / 提交 / 取消 / 无手势），`backSubPage()` 记「子页退栈」、关闭个人页记「关闭个人页」，`frame-baseline.py` 认得这些行。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㉕。
- **671**：**首页重进不先出骨架** —— 670 基线里「关闭个人页」点按 45 次、首帧中位 143ms：首页每次从零重建（骨架 → 取数 → 内容）；首页把上一次显示过的数据留在内存（`HomeSnapshot`，按账号桶 + 常用仓库数据源分键），重进时直接当初值用，没有快照才从骨架开始；`loadRepos` 失败不再把已有列表打成失败态。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㉖。
- **672**：**个人页开两格（当前格 + 上一格）** —— `PageSwitcher` 新增 `keepPreviousCell`（默认 false，只在 `ProfileScreen` 开 true）：推进时被盖住的那一页留在组合里当底格（落定后不画、不抢返回键、三路隔离），返回时原地变成当前页、不再重建；纯函数 `nextTwoCells` + 新的 `PageTwoCells.kt`，两条路径共用同一个格子 `PageCell`。只保一层。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㉗。
- **669**：**切换器加「上一页」跟踪（纯函数 + 钉子）** —— 为手势预览上一页与返回零首帧做准备；`PageTransitions.kt` 新增纯函数 `trackPreviousPage` 与 `PreviousPageTracker`，`PageSwitcher` 每次组合更新跟踪器、还不参与渲染；已知边界是返回后「下面是谁」未知。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㉔。
- **668**：**设置页的账号读挪出主线程** —— 返回设置页时首帧要同步 `AccountStore.current(context)`（整张账号表走 KeyStore 解密），页面先定住 100–199ms；`AccountStore` 加不含会话的内存快照（`accounts()` 读、`save()` 写成功都刷新），新增 `cachedAccounts()` / `cachedCurrent()`，设置页改读快照、没有快照时在 IO 线程补读。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㉓。
- **667**：**总开关关掉时单独提示「已关闭沉浸式翻译」** —— 666 读码发现「已关闭本页翻译，仅本次有效」还挂在组件页的「沉浸式翻译总开关」上，总开关落盘、「仅本次有效」不成立；新增 `note_immersive_translation_off`（10 份语言）与 `TranslateRailText.NOTE_TRANSLATION_MASTER_OFF`，组件页总开关改用新提示。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㉒。
- **666**：**「本页翻译」关掉时的提示精简成一句** —— 真机验收 665 后用户反馈 663 的提示太长、不适合短提示；`note_page_translation_off` 精简为「已关闭本页翻译，仅本次有效」，去掉「怎么再开回来」的指路，10 份语言同步（非中英文为机器草稿）。**只 +1**：不动 `versionName`。见 §二 2.3.1 ㉑。
- **665**：**侧滑返回不再先补完位移 —— 去掉整屏空白帧** —— 真机验收 662 发现返回上一页一两秒空白，2026-12-18 用户真机确认只有侧滑（预测性返回）才有、点返回卡没有；`PredictiveBack.kt` 提交时先把旧页补到 100% 出屏再 `onBack()`，新页下一帧才组合，中间整屏只剩底色，返回设置页首帧又重；改为 flow 结束即 `onBack()`，新页在旧页底下就位、旧页带手势位移由退场滑完，删掉 `PREDICTIVE_COMMIT_MS` 与 `followed` 分支，左缘阴影改为跟手势位移画。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑳。
- **664**：**首页整行搜索框压到列表之上** —— 真机验收 662 发现：首页灰色大搜索框点不进去、顶栏白色小卡能点；655 把搜索行改成 `offset` 下移后布局槽仍在顶栏底下，列表命中区整段盖住它，同层后写的兄弟先测命中、滚动手势吃掉点击（成因按布局代码推定，未在真机复现）；`HomeSearchRow` 加 `Modifier.zIndex(1f)` 抬到列表之上先测命中，折叠机制不变，新增 `HomeSearchHitOrderTest` 钉住。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑲。
- **663**：**「本页翻译」关掉时的提示写明只管这一次** —— 真机验收 662 发现：侧边栏关掉「本页翻译」后强杀重开又变回开启；追链路确认是设计如此（页内开关不落盘，进页面只认总开关），但 Toast 没说「只管这一次」，657 修好总开关持久化后反差更明显；`note_page_translation_off` 补「仅本次有效，重开会恢复」，10 份语言同步。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑱。

- **662**：**热门面板的保留状态与失败行进 `:feature-browse`** —— 搜索页空态的热门面板里，模型 / 解析 / 行卡早已在模块，周期档位、按周期记快照的状态机与失败行（约 120 行）留在壳；搬进模块新文件 `ui/search/TrendingState.kt`，`TrendingPanelTest` 7 条随搬，壳的 `TrendingPanel.kt` 只剩取数容器；`TrendingSince` 的 `labelRes` 改成三个共享键。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑰。

- **661**：**翻译侧栏的宿主状态搬进 `:translate`** —— `ui/translate/TranslateRailHost.kt` 123 行对 `:app` 零耦合，整文件搬进 `:translate` 的 `rail/`（包名 `com.branchbase.translate.rail`），`:app` 三个文件 5 处 import 跟着改；同一能力的段内容早已在模块，界面不再一半在模块一半在壳。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑯。

- **660**：**`encodePath` / `encodeRef` 挪到 `:core-json`** —— 两个纯函数原先住在 `:feature-browse`，却被 `:app` 的缓存层与协作页直接 import（非 UI 层反过来依赖浏览 UI 模块）；挪进 `:core-json` 的 `UrlExt.kt`，口径逐字不变，`:app` 7 个文件与 `:feature-browse` 1 个文件补 / 换 import；三个断言随函数挪进 `UrlExtTest` 并补 `encodeRef` 一条。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑮。

- **659**：**自适应布局引擎搬进 `:ui-kit`** —— `ui/adaptive/` 4 个文件 332 行只 import Compose、对 `:app` 零耦合，整搬进 `:ui-kit` 并把包名收敛到 `com.branchbase.uikit.adaptive`；`:app` 6 个文件 10 处 import 与 2 处 KDoc 全限定名跟着改，`AdaptiveLayoutPolicyTest` 随搬。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑭。

- **658**：**字体引擎抽成 `:fonts`** —— `core/fonts/` 5 个文件 1,798 行对 `:app` 零 import，整搬进新模块；Kotlin 包名不动（整搬后只存在于 `:fonts`），`:app` 的 6 个调用文件 import 零改；`Staged.tempFile` 由 `internal` 转 public（导入确认浮层要用）；界面与「档位 → 家族」留在 `:app`；`BuiltinFontTest` 按引擎 / 打包拆成模块内 8 条与 `:app` 的 `BuiltinFontPackagingTest` 5 条。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑬。

- **657**：**沉浸式翻译的设置不再随重启丢失** —— `:translate` 原先自带旧首选项文件名直接读写，壳 417 迁移后每次启动清旧键，升级后设置回默认、改动也在下次启动被清掉；设置读写改成注入端口 `TranslatePrefs`（13 个键），壳经 `AppPrefs` 落到 `ui_settings.xml`，417 迁移时复制的旧值随之读回来；模块不再为设置自开文件。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑫。

- **656**：**文本编辑器功能清单入库** —— 新增 `docs/specs/editor-feature-list.md`（候选功能按【实拍 / 推断 / 猜测】分级 + 提议阶段 M1–M5 + EditText 打底的实现要点 + 待裁决），记录内核裁决「原生 Kotlin、EditText 打底、给现有编辑界面用」；`docs/README.md` §五 加索引行。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑪。

- **655**：**全 App 顶栏背后的白带砍成透明，内容从顶栏小卡底下穿过** —— `:ui-kit` 新增 `PageHeaderScaffold`（内容先放、顶栏后画、不画底、高度实测），53 处页面落点迁了 52 处（图片查看器不动）；固定条按裁决分成「保持固定」与「并入列表首位」两类；主界面「仓库」Tab 同样改成列表穿顶栏；新增 `PageHeaderTransparencyTest` 6 条，存量清单只剩图片查看器。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑩。

- **654**：**Shizuku / Stellar 绑不上用户服务的三条路都写进日志** —— 被拒 / 连上之前断开 / 本地超时各写一行 WARN 并带上服务端 version 与 uid；本地超时 30 秒 → 45 秒（服务端自己 30 秒会先回调断开）；状态不是 READY 时写明状态，`pm install` 成功也写一行。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑨。

- **653**：**设备特权页：root 与安装方式槽** —— `RootAccess` 三层状态（被动检测 / 总开关 / 实际授权，不主动申请）；检测到且打开才有「root 授权」与「清理 /data/local/tmp」（扫描 → 确认 → 只删列出的一批）；「更新」页加「安装方式」卡片槽（自动 / root / adb / 系统安装器）；安装链路按 root → adb → 系统安装器顺延，两条静默通道都固定 `--user 0`。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑧。

- **652**：**设备与权限页：设备信息行上屏** —— 机型 / 系统 / 屏幕 / 内存 / 存储五行只读 `InfoRow`（值可复制），数据来自 `DeviceProfile` 新开的 `snapshot(context)`（不写日志）。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑦。

- **651**：**存储页：占用统计与清理** —— `StorageUsage` 在 IO 上量六类占用与「已用空间」；译文缓存与临时缓存立即清，清空日志与删除下载包过二次确认（下载进行中不画那一行）；本地仓库与字体只显示占用；译文缓存两行从翻译页搬来。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑥。

- **650**：**设置主页收口成「账户 / 四个枢纽页 / 兜底组」** —— 新增通用 / 存储 / 设备与权限 / 设备特权四个二级页，默认行为、主题、语言、沉浸式翻译、Git 行为管理、本地仓库、系统通知权限与显示模式按类搬入；「通知」子页拆开撤掉；静默安装抽成共用组件，两页同一个开关（运行时真源 `UpdateInstallRuntime`）。**只 +1**：不动 `versionName`。见 §二 2.3.1 ⑤。

- **649**：**Shizuku 静默安装补上进程名后缀** —— `ShizukuInstaller.install` 漏设 `UserServiceArgs.processNameSuffix`，API 13.1.5 在 `bindUserService` 里要求它非空，每次绑定都抛 NPE、静默安装永远退回系统安装器（2026-12-17 真机日志）；补上后加源码钉子。**只 +1**：不动 `versionName`。见 §二 2.3.1 ④。

- **648**：**移除「应用监控」页面与入口** —— 删掉 `ui/monitor/` 两个文件与 `AppMonitorSpecTest`；设置页入口行、`SubPage.Monitor`、路由与 `subPageDepth` 登记一并撤掉；10 份 `strings.xml` 删 35 个只被这一页用到的文案键。`FrameWatch` / `HangWatch` / 慢帧日志开关 / 日志页保留。**只 +1**：不动 `versionName`。见 §二 2.3.1 ③。

- **647**：**自述文件写明 v2.3.0 带着一批测试性功能** —— `README.zh.md` / `README.md` 开头各加一节：哪些功能没有真机验收、为什么这样发（人手不足 + 开发者容易「自适应」）、怎么反馈。**只 +1**：不动 `versionName`。见 §二 2.3.1 ②。

- **646**：**语料仓库追平 + AI 校对同步进 App** —— 语料仓库追平到 `634fc246`（+136 / ~6 / −4），对新增 / 改动的 142 条做一轮 AI 校对（非母语者），8 种语言共改 72 条，`tools/sync.py` 同步回 16 个 `values-*/strings.xml`；`versionName` 2.3.0 → **2.3.1**（用户裁决「会触发发版的话，就用测试版 2.3.1」）。见 §二 2.3.1 ①。

- **645**：**v2.3.0 发版准备 —— 改抬次版本** —— `versionName` 2.2.9 → 2.3.0、`versionCode` 644 → 645（用户裁决「CI 红了，修复之后以 2.3.0 发版吧」；643 已推送，不改写历史）。见 §二 2.3.0。

- **644**：**取消标记的测试共用互斥锁** —— `clone_error_keeps_other_failures_verbatim` 也读 `map_clone_error` 里的取消标记却没拿 `CANCEL_TEST_LOCK`，并行跑时撞上别的测试置位就断言失败（CI 的 `2 rust` 红过一次，本地 80 次复现 1 次）；补锁后 200 次不再失败。**只 +1**：不动 `versionName`。见 §二 2.3.0 ②。

- **643**：**v2.2.9 发版准备** —— `versionName` 2.2.8 → 2.2.9、`versionCode` 642 → 643（用户裁决「批准推送，以正式版本发布」）。见 §二 2.3.0 ①（随后按用户裁决改抬次版本 2.3.0，见 645）。

- **642**：**网页会话读路径校验登录态 + 校验链路设计文档** —— `repo_embedded` 此前只看 2xx，Cookie 过期后静默返回游客数据；带了 Cookie 却拿到未登录页面现在报稳定码 `WEB_SESSION_EXPIRED`，壳侧清掉过期 Cookie；新增 `docs/specs/auth-chain-design.md`。**只 +1**：不动 `versionName`。见 §二 2.2.8 ⑧。

- **641**：**403 不再算「令牌已失效」，新增「权限不足」状态** —— 令牌过期 / 吊销一律回 401，403 是缺 scope / 细粒度密钥没给权限 / SAML 强制，重新登录未必有用；`AccountStatus` 新增 `FORBIDDEN`，账号健康检查与账号页同步，10 份语言文案。**只 +1**：不动 `versionName`。见 §二 2.2.8 ⑦。

- **640**：**成功证据改在闸门里记** —— `ApiEvidence` 此前只有 `getJson` / `getJsonWithMeta` 两个入口记，几十个具名导出都不记，账号健康检查的交叉验证常拿不到证据；改由 `RustBridge.api()` 统一记每次尝试实际用的令牌。**只 +1**：不动 `versionName`。见 §二 2.2.8 ⑥。

- **639**：**统一 401 自愈闸门** —— 此前只有冷启动、账号健康检查、消息与首页读路径会续期，仓库 / 搜索 / 个人页 / 下载 / git 推拉 / 消息写操作撞 401 直接失败；新增 `AuthGate`，`RustBridge` 里 72 处带令牌的调用全部改走「被拒 → 按账号单飞续期 → 重试一次」，失败退避 30 秒，旧令牌可映射到账号现在那枚。**只 +1**：不动 `versionName`。见 §二 2.2.8 ⑤。

- **638**：**冷启动改为按到期时间续期** —— 启动那条路此前无条件续期，每次冷启动都消耗一枚一次性 refresh token 并把当前 access token 立刻作废（并行取数撞 401 是常态）；令牌段新增 `expires_at`（签发 / 续期时由 `expires_in` 折算），`needsRenewal` 只在到期 / 临期 / 未知时才续。**只 +1**：不动 `versionName`。见 §二 2.2.8 ④。

- **637**：**会话写入改为比较后写入，旧快照不再覆盖新令牌** —— 启动恢复写回的是读表那一刻的快照，而账号健康检查的续期在另一条协程里；快照基于的令牌已被换掉或账号已删时整条不写（`planUpsert` 的 `baseToken` / `updateSession` 的 `expectedToken`），续期在途时重新登录以登录那条链为准。**只 +1**：不动 `versionName`。见 §二 2.2.8 ③。

- **636**：**删除失效的令牌校验死代码** —— `TokenStore::validate` 与 `AuthManager` 全仓无调用方，且前者打的是 `github.com/user`（网页而非 API），任何令牌都会被判成有效；整段删除，`auth/` 只留 `oauth` 与 `twofactor`。**只 +1**：不动 `versionName`。见 §二 2.2.8 ②。

- **635**：**拉取仓库点取消后不再卡在「正在取消…」** —— 取消标记此前只在每 100 KiB 的传输进度回调里检查、libgit2 没有读超时、弹窗又把人锁死（真机：卡在「正在取消… 10%」直到强杀 App）；设 60 秒 / 30 秒超时、side-band 与检出也读标记、取消 10 秒未停给「后台等待」。**只 +1**：单条修复；`versionName` 按用户裁决抬到 2.2.8。见 §二 2.2.8 ①。

- **634**：**纯文本预览不再被底部白块遮挡** —— 633 给只读纯文本的编辑器加了底部留白，留白把编辑器压短、底下露出页面底色；去掉后铺到底（与代码视图一致），`HighlightWiringTest` 补 1 例源码钉子。**只 +1**：不动 `versionName`。见 §二 2.2.7 ㉞。

- **633**：**纯文本视图也带语法高亮** —— 纯文本此前走的是另一个纯阅读组件、从不接高亮；`highlightOn` 改成「不是 Markdown 预览」，编辑态纯文本直接放行，只读纯文本在有语种可高亮时改走编辑器的纯文本排版（没有语种的仍是原列表），`HighlightWiringTest` 两条钉子跟着改。**只 +1**：不动 `versionName`。见 §二 2.2.7 ㉝。

- **632**：**分析器首行的空状态不再被非空检查拦下 —— 真机「一直没颜色」的根因** —— `SafeTextMateAnalyzer.tokenizeLine` 把 `state` 声明成非空，而 Sora 的首行就是 `null`：Kotlin 的非空检查抛在 `try` 之外，分析线程被 Sora 兜住只打一条警告，样式一个都出不来（603 起）；改成可空，`EditorHighlightPipelineTest` 补 1 例真跑分析器的钉子。**只 +1**：不动 `versionName`。见 §二 2.2.7 ㉜。

- **631**：**高亮会话不再被旧 effect 当场销毁** —— `DisposableEffect(highlighting)` 的 `onDispose` 读的是此刻的值：挂上高亮那一刻旧 effect 先被换下，把刚挂上的会话当场 `destroy()`，Sora 的分析线程被打断、接收者置空；改用 effect 创建时取出的那一份，`EditorLifecycleTest` 补 1 例源码钉子。**只 +1**：不动 `versionName`。见 §二 2.2.7 ㉛。

- **630**：**必然校验 —— 前置语种：勾一个连带勾上，取消一个连带取消** —— 被 `include` 的语法以前由加载器无条件装上，勾选管不着；`EditorLanguage` 新增 `prerequisitesOf` / `dependentsOf` / `isUsable` / `withPrerequisites` / `withoutDependents` / `settle`，勾选、能不能高亮、崩溃自动关闭都走这套，启动时把「勾着但前置没勾」的旧数据关掉；`EditorLanguageTest` 补 7 例，`HighlightWiringTest` 补 1 例。**只 +1**：不动 `versionName`。见 §二 2.2.7 ㉚。

- **629**：**语法高亮冲突校验 —— `.h` 取第一个勾着的候选** —— `.h` 既是 C 也是 C++ 的头文件，语种表只让 C 认它，勾了 C++ 没勾 C 的用户打开 `.h` 就没有高亮；`candidatesFor` 按表里的顺序返回全部候选（C++ 补上 `h`），`resolve` 取第一个勾着的（两个都勾还是 C），文件页改经 `HighlightPrefs.languageFor`；`EditorLanguageTest` 补 3 例，`HighlightWiringTest` 同步。**只 +1**：不动 `versionName`。见 §二 2.2.7 ㉙。

- **628**：**取消加载时归还已经拿到手的语法句柄** —— 取消可能发生在 `EditorGrammarCache.acquire` 返回之后、`withContext` 返回之前，句柄占了缓存的占用数却没人还，那份语法再也淘汰不掉；结果先记进变量，取消分支先归还再抛，`EditorLifecycleTest` 补 1 例源码钉子。**只 +1**：不动 `versionName`。见 §二 2.2.7 ㉘。

- **627**：**自建分析器不再挂在主题注册表上** —— `TextMateLanguage` 构造器自建的 `TextMateAnalyzer` 没人用、`destroy()` 也不销毁它，它在主题注册表上的监听每挂一次高亮漏一个；父类构造器改拿 `UnregisteredThemeRegistry`（主题照给、监听不收），`EditorHighlightPipelineTest` 补 1 例。**只 +1**：不动 `versionName`。见 §二 2.2.7 ㉗。

- **626**：**挂上高亮后调用方传的底色不再被冲掉** —— `attach` 先 `applySurface` 再 `setColorScheme`，而 Sora 的 `setColorScheme → attachEditor` 会清空重铺，表面色（`CodeSyntax.CodeBg`）当场被冲成 `EditorPalette` 的底色；改在 `setColorScheme` 之后给，并由配色方案在每次 `applyDefault()` 重刷。**只 +1**：不动 `versionName`。见 §二 2.2.7 ㉖。

- **625**：**joni 不接受的 look-behind 改写成定长** —— Sora 的 tm4e 走 joni，look-behind 只接受定长，24 个语法里 8 条正则因此整条失效并反复打堆栈：C# `await`、CSS 选择器、JS / TS `var-expr`、Markdown 删除线；逐条改成定长形式，`EditorHighlightPipelineTest` 补 4 例。**只 +1**：不动 `versionName`。见 §二 2.2.7 ㉕。

- **624**：**YAML 语法换成 Red Hat 的自包含语法** —— 603 打包的那份只是分发器，include 的 `source.yaml.1.2` / `source.yaml.embedded` 没随包，YAML 永不高亮；上游那两个文件依赖 oniguruma 的变长 look-behind，joni 逐条不过；换成 `redhat-developer/vscode-yaml` 的自包含语法（MIT，`55ca5c6a1e76`），`EditorHighlightPipelineTest` 补 1 例。**只 +1**：不动 `versionName`。见 §二 2.2.7 ㉔。

- **623**：**XML 语法 `captures` 里的 `end` / `name` 挪回规则层** —— `xml.tmLanguage.json` 的 `comments` 规则把 `end` / `name` 误放进 `captures`（上游 atom/language-xml 的笔误），tm4e 分词时抛 `ClassCastException`，XML 与 `includes` 带了它的 Ruby / PHP / Markdown 一打开就降级成无高亮；挪回规则层后四个语种都有颜色，`EditorHighlightPipelineTest` 补 2 例。**只 +1**：不动 `versionName`。见 §二 2.2.7 ㉓。

- **622**：**语法高亮真着色 —— 主题交给语法注册表** —— tm4e 按语法注册表里的主题算 token 前景色，而每个语种那份 `GrammarRegistry` 从没被 `setTheme`（Sora 的公开构造器不挂主题监听，自持的 `ThemeRegistry` 也只通知分析器与配色方案），于是所有 token 退回正文色、24 个语种一个颜色都不出；`attach` 改经 `prepare` 显式 `grammar.registry.setTheme(model)`，新增真跑 tm4e 的 `EditorHighlightPipelineTest`。**只 +1**：不动 `versionName`。见 §二 2.2.7 ㉒。

- **621**：**事件 level 决定通知重要度 + 独立的「检查重大事件」** —— 清单 `events[].level` 为 `critical` 的事件走新渠道 `branchbase_events_urgent`（HIGH，横幅弹出），其余走原渠道（DEFAULT）；设置页加「检查重大事件」（只查事件、忽略开关与「已推过」，有就直接弹详情），「检查更新」不再弹事件。**只 +1**：不动 `versionName`。见 §二 2.2.7 ㉑。

- **620**：**重大事件前台直接弹详情** —— 事件按界面是否可见分流：前台（进程里有已 `onStart` 的 Activity）不发通知、直接排进详情队列弹出来，画出来才记「已推过」；后台才发系统通知，点通知进来走同一个队列。顺带修「追更关掉后事件仍会推」。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑳。

- **619**：**Shizuku / Stellar 静默安装** —— 批次 6：开着「静默安装」的包经 Shizuku / Stellar 的用户服务以 shell / root 身份直接安装（`pm install -r`），不成（没运行、没授权、绑定超时、`pm` 报失败）退回系统安装器；设置页在自动更新不是「关」时多一行「静默安装」（可用是开关，没运行给「打开管理器」，没授权给「授权」）。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑲。

- **618**：**周期拉取与系统通知** —— 批次 5：`UpdateWorker` 按「定时检查」的间隔排周期任务（启动、追更开关、改档三处收口），测试版更新与重大事件改走系统通知（两条渠道、去重、没授权不发）；设置里加「重大事件推送」；引导页选「追更」或打开事件推送时申请一次通知权限；事件通知点开进 App 看详情。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑱。

- **617**：**更新页不画行间分隔线** —— 616 真机验收时点完「检查更新」整页的行间分隔线会消失（计数变量只在整页重组时归零，状态一变只有这一组重组）；用户裁决保持无线的干净样式，这一页的行一律不画分隔线。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑰。

- **616**：**应用内下载、系统安装器与通道面板** —— 「立即更新」从打开发布页改为应用内下载（`:downloader`，按 sha256 校验），下载完成那一刻再查一遍包名与签名（同包比本机指纹、跨通道比目标通道的钥匙，不符删包），然后拉起系统安装器；设置里加「自动更新」三档与「通道」面板（正式 + Beta 两行，本包带锁，另一行并排安装）。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑯。

- **615**：**维护公告与追更引导页** —— 批次 2 只接了更新弹窗；`UpdateRuntime` 持有整份判定结果，`visibleSurfaces` 按是否进了主界面分流（阻断公告与强制更新引导期间也出）；非阻断公告是主界面顶部的细条（占位，不盖顶栏），可「不再显示」；`LoggedInGate` 两格变三格，多一格「要不要追更」；老用户判据改为「装得比引导上线早」。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑮。

- **614**：**更新弹窗提交链接不漏原文** —— 提交列表每条显示成「[bda1dca](https://…)」原文：发布页给哈希加了反引号，渲染器把反引号之间的内容当代码、整段不再解析；渲染前去掉链接文字里的反引号。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑭。

- **613**：**更新弹窗补工程码与发布时间** —— 612 真机验收里弹窗标题只写「发现新版本 2.2.7」，Beta 包每次提交都叫 2.2.7，分不清新旧；标题下加工程码「当前 → 新」与发布时间，正文只留发布说明的提交列表一节。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑬。

- **612**：**实验性测试更新（无实际用途）** —— 无代码改动，只抬版本码，用来在真机上验证批次 2 的更新弹窗（装着 611 的 Beta 包点「检查更新」应看到 612）。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑫。

- **611**：**更新清单（feed）· App 侧** —— 清单（610）已能取到但 App 里没有出口；新增 `core/update`（容错解析、纯函数判定、ETag 拉取与缓存、进程内真源）与 `ui/update`（主界面宿主；设置 → 更新：追更 / 更新节奏 / 定时检查 9 档 / 检查更新 / 当前版本）；正式包有新版本弹对话框，低于 `minSupported` 强制更新，测试包手动检查才弹；27 个新键 10 种语言同批补齐。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑪。

- **610**：**更新清单（feed）** —— 更新弹窗 / 通道 / 维护公告 / 自动更新 / 重大事件推送是一套机制（一份远端清单 + 纯函数判定 + 五个渲染出口），需要放清单的地方与不靠人手的写入链路；新增独立公开仓库 `SunsetRNE/branchbase-feed`（`feed.json` 经 GitHub Pages 发布）、`variant-matrix.py --format feed`、`tools/build/feed-update.py`（只动 `builds` / `releases` / `updatedAt`，不回退、保留人写的 `minSupported`、409 重试），两条发版流水线各加一步写清单（失败只 warning），新增 `feed-sync.yml`。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑩。

- **609**：**Markdown 语法高亮** —— 首批 23 个语种里没有 Markdown，文件页「代码」段里的 `.md` 源码是纯黑字；新增第 24 个语种 Markdown（VS Code 内置 `markdown-basics`），带语言标签的围栏代码块按标签高亮（加载前先把语法引用到的 21 个已打包语法放进同一个注册表），标题 / 列表符号 / 引用 / 行内代码 / 链接各有颜色，加粗与斜体只换字形。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑨。

- **608**：**预览的目录** —— 网页端有大纲入口可以跳章节，应用里长 README 只能一直滚；预览停在 Markdown 段且正文至少有两个小标题时，顶栏多一枚目录按钮，点开底部面板按层级列出 `h1`–`h4`，点一条跳过去并收起（跳转时现量目标位置）；`:feature-browse` 新增 `evaluateJavascript` 与 `onDocumentReady` 两个出口。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑧。

- **607**：**纯文本的悬挂缩进** —— 纯文本视图里列表项与引用折行后，续行与下一条左边对齐、条目边界认不出来；现在认出列表项 / 引用行首的标记（缩进 + `>` + 列表符号 + 任务勾选框），续行缩进到标记之后，缩进量按标记实际宽度量，文本内容不改。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑦。

- **606**：**三段视图切换保持阅读位置** —— 查看态下三段各有各的滚动容器，切走再切回来都回到顶部；现在滚动状态与预览的 WebView 都由页面持有，切换时按「最上面是第几行」对齐（代码 ↔ 纯文本按行号，预览按滚动比例折算），后退栈每一项也带上落点，返回上一个文件时回到原来那一段、原来那一行；`:editor` 新增 `EditorScrollAnchor`。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑥。

- **605**：**文件页后退栈** —— Markdown 预览里点仓库内的文件是就地换页（604），返回却直接退出文件页；仓库页加一条后退栈，跳转前压栈、返回先弹栈回到上一个文件，栈空了才退出，从别处重新进来时清空。**只 +1**：不动 `versionName`。见 §二 2.2.7 ⑤。

- **604**：**Markdown 预览改走仓库首页 README 的渲染器** —— 601–603 用 Issue 评论的块渲染预览 README，徽章行与表格会原样漏出标记（真机截图）；改为 `POST /markdown`（GFM）渲染成 HTML、由 `ReadmeWebView` 画出，徽章 / 表格 / `<details>` 与首页一致；代价是预览要联网，失败时给一行文案；查看态点仓库里的文件就地换页，编辑态改开浏览器；渲染结果按正文缓存；`:feature-browse` 的 `MarkdownBody` 回到 601 之前的样子。**只 +1**：不动 `versionName`。见 §二 2.2.7 ④。

- **603**：**代码语法高亮** —— 23 个 TextMate 语法随 `:editor` 打包、按扩展名查表；只读代码视图也交给 Sora；颜色从 `CodeSyntax` 的五种令牌色拼出主题；语法在后台加载、失败只降级不崩（分词器兜 `Throwable`）；「Git 行为管理」页加三枚开关（预缓存 / 崩溃后自动关闭 / 崩溃警告弹窗，默认全开）与语种勾选列表；闪退开屏提示、后台静默崩溃进子页提示，同一类只弹一次。**只 +1**：不动 `versionName`。见 §二 2.2.7 ③。

- **602**：**文件页底色与排版跟着视图选项走** —— Markdown 与纯文本落在白面（`Primer.BackgroundPrimary`），代码保留灰面（`CodeSyntax.CodeBg`）；纯文本是比例字体 + 自动换行 + 无行号（14sp / 22sp），查看态与编辑态同一套；`:editor` 新增 `EditorAppearance { CODE, PLAIN }`，运行中切换只换外观不重建编辑器；编辑态切到 Markdown 预览时编辑器留在组合里（alpha 0 + 只读 + 收起键盘），切回来光标与撤销历史还在。**只 +1**：不动 `versionName`。见 §二 2.2.7 ②。

- **601**：**文件页视图轨道卡** —— 顶栏下面一行灰底轨道 + 滑动白卡，`.md` / `.markdown` 三段（Markdown / 代码 / 纯文本）、其余两段（代码 / 纯文本）；轨道只管「怎么看」，编辑 / 保存照旧管「能不能改」，按「编辑」时从 Markdown 落到代码；Markdown 预览复用 Issue 评论的块渲染并按块懒加载，相对链接按文件所在目录解析。`versionName` 2.2.5 → **2.2.7**（用户裁决「整体按照测试版2.2.7 版本算」「批准开工」）。见 §二 2.2.7 ①。

- **600**：**「热门仓库」接进搜索页空态** —— 未搜索时显示「今日 / 本周 / 本月」轨道与 Trending 列表（解析 `github.com/trending` 网页，官方无接口；行卡沿用搜索结果那套容器与字阶，标题右侧是周期增量）；解析不出行按失败处理，旧 `.so` 优雅降级成「加载失败」。`versionName` 2.2.4 → **2.2.5**（用户裁决「按测试版2.2.5提交推送」）。见 §二 2.2.5 ①。

- **599**：**「提交模式」正式更名「Git 行为管理」** —— `nav_commit_mode` 在 10 份语言里改名，设置主页入口行、页面标题与分支对比页空态的入口一并跟着换；页内把「提交模式」当概念用的文案不动（该板块后续重绘）。**只 +1**：不动 `versionName`。见 §二 2.2.4 ③。

- **598**：**停靠边并入提交模式页** —— 三张模式卡下面多一张单独浮层卡，一行「侧边轨道默认停靠位置」，开关是灰底轨道 + 滑动白卡，两段各带贴左 / 贴右图标（自绘，10 份语言同步改名）；读写与握柄换边同一份（`side_rail_dock`），TalkBack 下仍是换边唯一的非手势出口。**只 +1**：不动 `versionName`。见 §二 2.2.4 ②。

- **597**：**「侧边工作栏」设置页删除** —— 设置主页的入口行、`SubPage.SideRail` 路由与 `SideRailScreen.kt` 一并删除（整页只有「停靠边」一项），10 份语言的 `rail_settings_title` 同步删除；侧栏本体、握柄拖动换边与 `side_rail_dock` 落盘键不动。`versionName` 2.2.3 → **2.2.4**（用户裁决「批准提交推送，测试版本 2.2.4」）。见 §二 2.2.4 ①。

- **596**：**消息列表「平铺」改为完全平铺** —— 平铺模式下每条通知独立成卡，不再把相邻的 CI 通知折成「×N / 连续失败 / 展开其余 N 次」（标题为原始标题）；按仓库分组 / 按主题合并 / 两级折叠三种模式照旧折叠。`versionName` 2.2.2 → **2.2.3**（用户裁决「批准提交推送，测试版 2.2.3」）。见 §二 2.2.3 ①。

- **595**：**日志页「时间流 / 原始日志」挪到顶栏右上角轨道卡** —— 正文里的通栏分段控件删除，双档改住顶栏右上角（整块灰底轨道 + 滑动白胶囊 + 图标牌；32dp 高、命中区 48dp、宽度跟内容走不挤标题卡）。`versionName` 2.2.1 → **2.2.2**（用户裁决「测试版本号校准为 2.2.2」）。见 §二 2.2.2 ①。

- **594**：**「设置」变成个人主页底栏 Tab，⋮ 手柄与设置页登出行删除** —— 设置不再是子页而是底栏第四格；个人页不再有 More 面板；设置页自己的返回头与底部登出行删除；顶栏标题在设置 Tab 上是「设置」、其余 Tab 由用户名改为「个人」；返回栈不再为设置占一层，深链接落进设置开的页时底层 Tab 落在设置。**只 +1**：不动 `versionName`。见 §二 2.2.1 ③。

- **593**：**「任务」挪到顶栏右上角图标卡** —— 个人页 More 面板里的任务项删除，改为顶栏右侧的浮层图标卡（蓝色 `Timeline`、长按提示「任务」），排在项目卡与登出卡之间；面板里只剩「设置」。**只 +1**：不动 `versionName`。见 §二 2.2.1 ②。

- **592**：**「项目」挪到顶栏右上角图标卡** —— 个人页 More 面板里的项目项删除，改为顶栏右侧的浮层图标卡（与登出卡同一套卡面、紫色 `Dashboard`、长按提示「项目」），排在登出卡左边。`versionName` 2.2.0 → **2.2.1**（用户裁决「测试发版 2.2.1」）。见 §二 2.2.1 ①。

- **591**：**「星标」并进「仓库」Tab，顶栏「一明一阴影」翻转互换** —— More 气泡里的星标入口与 `StarsScreen` 整页删除，星标成为主界面「仓库」Tab 的另一份列表来源（`GET /user/starred`，懒加载、走 `PageCache`、失败与空态分开）；顶栏两枚卡点一下翻转着互换身份（大标题 ⇄ 阴影卡）。**只 +1**：不动 `versionName`。见 §二 2.2.0 ④。

- **590**：**代码页路径条「文件即路径」** —— 输入即检索与创建：零命中时整条输入当全新路径，输入框最右边出「创建」；保存 / 存草稿才按提交模式落点（单次立刻 PUT、缓存写草稿区、本地写工作树），不留就什么都不创建。本地管理下被 git 忽略的路径不列出也不给创建入口。**只 +1**：不动 `versionName`。见 §二 2.2.0 ③。

- **589**：**正式版流水线首跑两处失败修复** —— `1 lint` 三个变体各占一个 job（并发编译 OOM）、`4 verify` 两个签名指纹各传一步（`archive: false` 只收单文件）。**只 +1**：不动 `versionName`。见 §二 2.2.0 ②。

- **588**：**v2.2.0 发版准备** —— `versionName` 2.1.6 → 2.2.0、`versionCode` 587 → 588（用户裁决「批准提交推送，正式版 2.2.0 发布」）。见 §二 2.2.0。

- **587**：**展开态握柄贴侧轨本体内侧** —— 收起态贴屏幕边、展开态贴本体朝正文的那条边，跟本体进度走。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㊵。

- **586**：**复刻已建但已取消时如实提示** —— 建复刻走 `NonCancellable`，返回后再判 `cancelled`；提示带 `orphan` 标记。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㊴。

- **585**：**外部模型没填模型名不再显示「Key 无效」** —— 归 `FailKind.NOT_READY`（状态字 `model`）。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㊳。

- **584**：**侧轨图标不再撞脸** —— 「翻译当前视口」→ `Dashboard`、「翻译中」→ `AutoAwesome`，加「全轨图标唯一」钉子。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㊲。

- **583**：**批次间隙不再闪「已完成」** —— `deriveStatus` 的「翻译中」带上队列非空。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㊱。

- **582**：**关翻译 / 清空 / 换目标语言不再让在途批次落地** —— 脚本按代数丢弃过期的在途批次。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㉟。

- **581**：**RTL 下握柄与本体同侧** —— 握柄的 `restX` 与 `railSideAfterDrag` 按布局方向换算。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㉞。

- **580**：**组件页遮罩点按不再炸全屏水波纹** —— 遮罩的 `clickable` 补 `indication = null`。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㉝。

- **579**：**拉取加在途保护** —— `pullJob?.isActive` 时再点直接返回。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㉜。

- **578**：**离开页面后在途协程不再写根层提示** —— 拉取与写门的收尾先比对 `latestPage?.pageToken`。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㉛。

- **577**：**组件变置灰时已开的组件页跟着收起** —— 归一判据从「声明」换成「可用」。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㉚。

- **576**：**状态牌角标不再随字体放大** —— 字号固定 9 dp，按 `fontScale` 反算成 sp。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㉙。

- **575**：**状态牌与「分支切换」不再同图标** —— 状态牌 `CallSplit` → `Filled.Terminal`。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㉘。

- **574**：**握柄在深色下看得见** —— 常态色 `BorderEmphasis` → `BorderControl`（深色 1.42:1 → 3.77:1）。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㉗。

- **573**：**端侧不再把 zh-TW 翻成简体** —— `ModelDirection.of` 的目标语言改精确匹配，目标不是 `zh-CN` 就不接。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㉖。

- **572**：**「视口优先」按原生可见区间成立** —— `ReadmeWebView` 算出可见带经 `viewport` 命令下发，脚本改读这条带、删掉 `IntersectionObserver`。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㉕。

- **571**：**回收时在途批次被取消不再让 inflight 卡死** —— 页面桥的翻译与回传走 `NonCancellable`，WebView 被回收时在途批次照样回传。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㉔。

- **570**：**README 被回收再挂回后侧栏不再显示关** —— 翻译宿主按 WebView 实例（弱引用）记住最后快照，重新绑定时恢复；脚本 `on()` 已开时也上报一次。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㉓。

- **569**：**文件页加载完成后「编辑」出口出现** —— 页面摘要纳入可空回调的存在性（此前摘要不变，宿主不换 `page`，「编辑」永远不出现）。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㉒。

- **568**：**直推在途换页任务不再卡在运行中** —— 推拉的引擎调用与任务收尾走 `NonCancellable`（任务中心记真实结果），界面反馈由 `cancelled` 闸门挡。**只 +1**：不动 `versionName`。见 §二 2.1.6 ㉑。

- **567**：**文件页改提交模式后仓库页不再吃旧值** —— `CommitModeStore` 加进程级修订号（保存时自增），仓库页 / 文件页 / 设置页按它重读。**只 +1**：不动 `versionName`。见 §二 2.1.6 ⑳。

- **566**：**深链接只武装一次** —— 仓库页第一次「在场」上报才带 `openGitPanel`，之后恒 false（切 Tab / 页面重建不再把「工作区」组件页弹开）。**只 +1**：不动 `versionName`。见 §二 2.1.6 ⑲。

- **565**：**「重试」真的重翻失败段落** —— 页面脚本把失败过的元素记进 `failedEls`，「重试」先重收它们再扫视口（此前失败段被 `seen` 挡住、永远不重翻）；关翻译 / 清空 / 换语言时忘掉失败段。**只 +1**：不动 `versionName`。见 §二 2.1.6 ⑱。

- **564**：**组件页可滚动内容对齐设置页** —— Git 四档面板与翻译组件页按设置页硬参数重做（卡片 + 48dp 行 + 图标牌 + 分隔线；页脚胶囊改成出口行；提交行 / 文件历史行 48dp；分段控件换 `CardSegments`）。**只 +1**：不动 `versionName`。见 §二 2.1.6 ⑰。

- **563**：**目标语言从弹窗改成组件页子页** —— 翻译「设置」组件页的目标语言十档从 `AlertDialog` 改成组件页子页（点一项即生效并回设置页）；容器 `RailSheetScope` 加 `closeSub()`。**只 +1**：不动 `versionName`。见 §二 2.1.6 ⑯。

- **562**：**「组织禁用复刻」弹层贴轨** —— Git 根层覆盖物里最后一个独立窗口换成根层自绘的贴轨模态弹窗卡；顺带修掉离开页面后弹层残留（`clear` / `absent` 连 `disabledReason` 一起清）。**只 +1**：不动 `versionName`。见 §二 2.1.6 ⑮。

- **561**：**改名弹窗贴轨** —— 改名弹窗从 `AlertDialog` 换成根层自绘的贴轨模态弹窗卡（带输入框，键盘让位交给根宿主）；返回键与读屏隔离与确认弹窗同一条。**只 +1**：不动 `versionName`。见 §二 2.1.6 ⑭。

- **560**：**推送确认弹窗贴轨** —— 确认弹窗从 `AlertDialog` 换成根层自绘的贴轨模态弹窗卡 `RailOverlayCard(modal = true)`（压暗正文、让开侧轨）；返回键顺序变成 Git 模态弹窗 → 容器弹窗 → 退档，模态弹窗开着时正文与侧轨让出读屏与焦点。**只 +1**：不动 `versionName`。见 §二 2.1.6 ⑬。

- **559**：**根层提示条画到正文之上并贴轨** —— Git 的根层覆盖物经容器的 `hostOverlay` 槽画在正文之上（此前在正文之前，提示条自 482 起一直被盖住）；提示条与容器的瞬时提示共用 `RailHintCard`，贴轨、走同一条让位线。**只 +1**：不动 `versionName`。见 §二 2.1.6 ⑫。

- **558**：**「更多」浮层改成设置风格单卡** —— 「更多」从「每行一枚独立小卡」改成 556 的弹窗卡 `RailOverlayCard`（一张卡多行 48dp / 图标牌 / 分隔线），贴轨、底对齐让位线不变。**只 +1**：不动 `versionName`。见 §二 2.1.6 ⑪。

- **557**：**长按二级菜单贴轨** —— 动作段的长按二级展开从 M3 `DropdownMenu` 换成 556 的根层弹窗卡 `RailOverlayCard`（贴轨、底对齐让位线），开合走宿主的 `openPopup`；容器里不再有任何 Material 菜单。**只 +1**：不动 `versionName`。见 §二 2.1.6 ⑩。

- **556**：**弹窗基座与状态牌浮层贴轨** —— 侧栏弹窗不再用独立窗口的 Material 菜单，改成根层自绘、贴侧轨内侧的弹窗卡 `RailOverlayCard`（设置页风格的行）；状态牌浮层先换；弹窗开合上提为宿主持有的 `openPopup: String?`，返回键先收弹窗再退侧轨；`SideRail` 新增 `hostOverlay` 槽。**只 +1**：不动 `versionName`。见 §二 2.1.6 ⑨。

- **555**：**「自动翻译正文」改名「沉浸式翻译总开关」** —— 开关名与「总开关」的实际职责对齐；资源键
  `translate_auto_toggle` 不动，10 个 locale 的开关名与提到它的两条说明 / 提示同步改值，注释、测试消息与
  现行规范里的称呼一并更新。**只 +1**：不动 `versionName`。见 §二 2.1.6 ⑧。

- **554**：**目标语言加入已有的 8 种语言** —— 繁体中文 / 日语 / 韩语 / 法语 / 西班牙语 / 印尼语 / 俄语 /
  阿拉伯语进目标语言（两档 → 十档）；源语言按段落文字构成现判；判定引擎与页面脚本按文字类别分
  「目标文字 / 外语」（中英两向的原逻辑逐字保留）；阿拉伯语译文从右往左；侧栏目标语言改单选弹窗；
  大模型提示词补齐十种语言名；160 条文案覆盖 10 个 locale。**只 +1**：不动 `versionName`。见 §二 2.1.6 ⑦。

- **553**：**沉浸式翻译页对齐设置主页** —— 组名小标签全部下线；五组单选（翻译服务 / 目标语言 / 中英混排 /
  显示方式 / 译文样式）改成「图标牌 + 名称 + 当前值 + `›`」导航行，档位收进单选弹窗；开关行与动作行补图标牌；
  八张卡并成四张。**只 +1**：不动 `versionName`。见 §二 2.1.6 ⑥。

- **552**：**两条登录链路不再把一次瞬时失败当终局** —— 授权登录：换令牌成功后拉 `/user` 失败不再丢令牌
  （`Session.user` 改 `Option`，由 Kotlin 补全）；密钥登录：失败按「密钥无效 / 瞬时 / 其它」分类，
  瞬时自动重试、原始错误进日志；申请设备码与轮询的 429 / 5xx 改为可重试；OAuth 客户端改进程级共享。
  **抬修订位** 2.1.5 → 2.1.6（用户裁决「按 2.1.6 测试版推」）。见 §二 2.1.6。

- **551**：**登出卡点击改走二级确认框（退出当前账号 / 切换账号）** —— 点一下只开 `ProfileLogoutDialog`：
  「退出当前账号」走宿主 `onLogout()`，「切换账号」落到账号管理页（`SubPage.Accounts`）。文案 10 个 locale 全覆盖。
  **只 +1**：不动 `versionName`。见 §二 2.1.5 ㉝。

- **550**：**登出卡长按出提示「退出当前登录账号」** —— `FloatingCardButton` 新增可选 `hint`（长按只出提示、
  不触发动作），气泡与 `HintTooltip` 共用同一份锚点状态 `HintAnchor`；文案 `hint_sign_out_current_account`
  10 个 locale 全覆盖。**只 +1**：不动 `versionName`。见 §二 2.1.5 ㉜。

- **549**：**个人主页「登出」挪到右上角浮层图标卡** —— 从 More 面板移出，改成 `PageHeaderCards`
  右侧动作里的一枚浮层小卡（与返回卡同一套卡面，红色登出图标）；点击行为不变（直接走宿主 `onLogout`）。
  **只 +1**：不动 `versionName`。见 §二 2.1.5 ㉛。

- **548**：**本地机器翻译三 edition · B3 收尾第一段（权重导出工具 + 清单 / 署名入库）** ——
  `tools/models/export-opus-mt.py` 在本机导出两个方向的 int8 权重（合计 296,773,935 B），与 fp32 / Xenova 对拍，
  清单 / `NOTICE` / 导出记录入库；更正两个方向的许可（en→zh Apache-2.0、zh→en CC-BY-4.0）。
  上传 Release、真机验收、打开 `publish` 未做。**只 +1**：不动 `versionName`。见 §二 2.1.5 ㉚。

- **547**：**本地机器翻译三 edition · B3 第二刀（`onnx` flavor 接线）** —— `onnx` flavor + `abiFilters` +
  `app/src/onnx/` 源集（后端注册 / 模型管理块 / 文案）+ 设置页渲染 `configBlock` + 注册表两条（`publish` 全 false）+
  矩阵条目带 `buildType` + CI 两条新腿；`ModelStore.download` 补按块进度与可取消。权重导出与真机并排未落地。
  **只 +1**：不动 `versionName`。见 §二 2.1.5 ㉙。

- **546**：**修 545 的 `signer=` 为空** —— CI 的 build-tools 37.0.0 把 apksigner 的 DN 行写成
  `V2 Signer: certificate DN: …`，旧版是 `Signer #1 certificate DN: …`；两种都认。**只 +1**：不动 `versionName`。见 §二 2.1.5 ㉘。

- **545**：**签名核对文件 `signature.txt` 扩充** —— 头部说明 + 探针变体的可核对字段 + 同一签名组的全部 APK
  （逐个现算指纹并要求一致）。**只 +1**：不动 `versionName`。见 §二 2.1.5 ㉗。

- **544**：**APK 产物名加 CPU ABI 段** —— `Branchbase-<标准版本号><apkSuffix>-<abi>.apk`（`arm64-v8a`）；
  `abi` 是注册表顶层字段，Gradle 产物名 / 发布附件清单 / `4 verify` 定位与 ABI 真实性核对读同一份。
  **只 +1**：不动 `versionName`。见 §二 2.1.5 ㉖。

- **543**：**本地机器翻译三 edition · B3 第一刀（`:translate-onnx` 模块核心）** —— 新模块的分词 / 解码 / 推理 /
  模型仓库 / 后端条目；flavor 与注册表是第二刀。**只 +1**：不动 `versionName`。见 §二 2.1.5 ㉕。

- **542**：**本地机器翻译三 edition · B2 后端注册表** —— `:translate` 新增 `TranslateBackend` 注册表与
  `RoutingTranslateEngine`（每次调用按最新设置选后端）、`FailKind.NOT_READY` 与 `model` 状态字、`Translator.probe` 经路由；
  壳侧两档网络后端 + `app/src/standard/` 空实现；设置页与侧栏按注册表渲染；本地码绝不进 Rust（两道护栏）。
  **只 +1**：不动 `versionName`。见 §二 2.1.5 ㉔。

- **541**：**压缩 `version.properties`** —— 159 行 451–540 的逐版注记原样搬进
  `docs/archive/VERSION-CODE-540-451.md`，文件从 176 行 / 22,184 B 降到 18 行 / 1,299 B；两个键值不变。
  **只 +1**：不动 `versionName`。见 §二 2.1.5 ㉓。

- **540**：**门禁节点 `4 verify` + CI 按波次拆 + lab 停掉 push 触发** —— 门禁从 pkg 腿挪到 verify（Beta / 正式版），
  `ci.yml` 拆成同一套波次，`compile-lab.yml` 只留手动触发。**只 +1**：不动 `versionName`。见 §二 2.1.5 ㉒。

- **539**：**正式版流水线换成波次图** —— 与 Beta（538）同构，留 `build-release-legacy.yml` 作手动回退；只做了静态校验。
  **只 +1**：不动 `versionName`。见 §二 2.1.5 ㉑。

- **538**：**Beta 发版流水线换成波次图** —— 新增 `1 mod dbg` / `1 mod rel` 模块层节点，打包矩阵合成 4 条腿，
  两段式发布合成一段；留 `build-beta-legacy.yml`（仅手动触发）作回退。**只 +1**：不动 `versionName`。见 §二 2.1.5 ⑳。

- **537**：**lint-gate 只卡发版、不卡打包腿** —— `package-perf` / `package` 的 `needs` 去掉 `lint-gate`（`publish` 仍等）。
  **只 +1**：不动 `versionName`。见 §二 2.1.5 ⑲。

- **536**：**lint 门禁挪出打包腿** —— 打包腿 `-x lintVital<变体>` + 两条发版 workflow 各加 `lint-gate` 并行 job
  （发版仍等它）；lab 加 `2 lint perf` 腿。**只 +1**：不动 `versionName`。见 §二 2.1.5 ⑱。

- **535**：**构建时间戳改取 HEAD 提交时间** —— 新增 `tools/build/build-stamp.sh`，`assemble.sh` 与三条 workflow
  （build-beta / build-release / compile-lab）的版本参数步骤统一走它；`BuildConfig` 在同一提交重跑时逐字相同。
  **只 +1**：不动 `versionName`。见 §二 2.1.5 ⑰。

- **534**：**实验性拆节点流水线 `compile-lab.yml`** —— 模块层 → 集成 → 打包 → 核对 四波节点（非发布；手动触发或 push `lab/**`）；
  节点体抽成 `.github/actions/lab-node`，交接打包抽成 `tools/build/pack-build-state.sh`；两条发版 workflow 一行未动。
  见 §二 2.1.5 ⑯。
  **只 +1**：一条实验流水线（不动 `versionName`）。

- **533**：**修 532 的 R8 mapping 归档路径** —— 发版 workflow 取 mapping 的那行按 `matrix.outDir`（`standard/perfBeta`）
  找不到文件（AGP 的 mapping 目录是 Gradle 变体名 `standardPerfBeta`）；改为按 package 条目新带的 `gradleVariant` 取，
  三处 `cp` 一起改。见 §二 2.1.5 ⑮。
  **只 +1**：一处路径修正（不动 `versionName`）。

- **532**：**本地机器翻译三 edition · B1 变体骨架** —— `edition` flavor 维度（只有 `standard`）+ 注册表 `gradleVariant` /
  `outputSubdir=standard/<buildType>` + 任务改名（`assembleStandard*` / `compileStandard*Kotlin` / `:app:testStandardDebugUnitTest` /
  `packageStandard*`）+ 标签占位符 `${appLabel}${channelLabel}`；规格与 B0 记录同批入库；包名 / APK 名 / 桌面标签 / 附件清单逐字不变。
  见 §二 2.1.5 ⑭。
  **只 +1**：变体骨架，行为零变化（不动 `versionName`）。

- **531**：**首页移除「工作台」入口** —— 「本机」块两行变一行（只留「本地仓库」），`DestRow` 的 `enabled` 参数
  随之删除；Git 工作台仍从仓库页 / 「设置 → 本地仓库」进入。见 §二 2.1.5 ⑬。
  **只 +1**：删一个首页入口（不动 `versionName`）。

- **530**：**首页「待处理」有内容时默认折叠** —— `todoCollapsedByDefault` 的就绪态由展开改折叠（首页默认只留 44dp
  一行「N 项待办」）；失败态仍强制展开，折叠记忆照旧。见 §二 2.1.5 ⑫。
  **只 +1**：一处默认档（不动 `versionName`）。

- **529**：**轨道「过往 Issue」改远端搜索源** —— `NotifList.PAST_ISSUE` 不再读本地归档（`ARCHIVE`），改为搜索
  `involves:@me is:closed`（我参与过且已关闭 / 已合并的 Issue / PR，不限类型；实查 24 条）；行上只有「打开」，
  空态文案未改（待裁决）。见 §二 2.1.5 ⑪。
  **只 +1**：一个列表的数据源（不动 `versionName`）。

- **528**：**轨道「被分派给我的议题」改搜索源** —— `NotifList.ASSIGNED_ISSUE` 不再按收件箱的 `reason == assign` ∧ `Issue` 判定，
  改为搜索 `assignee:@me type:issue state:open`（现在还指派给我、且没关闭的 Issue）；`matchesList` 恒真、抽屉参数不参与，
  空态换成「没有被分派给我的议题」。见 §二 2.1.5 ⑩。
  **只 +1**：一个列表的数据源（不动 `versionName`）。

- **527**：**首页「分配给我的议题」跳进轨道列表** —— 「我的工作」这一行经 `NotifListRequest` 跳进消息页并应用
  `NotifList.ASSIGNED_ISSUE`（收件箱里 `reason == assign` ∧ `Issue`），不再落到预填搜索页；与 523 同一套路。见 §二 2.1.5 ⑨。
  **只 +1**：一处跳转（不动 `versionName`）。

- **526**：**「PR 列表」改名「所有 PR 列表」** —— 与「待我审查 PR」「过往 PR」三枚分得开；只改文案
  （资源键 `notif_list_pr` 与枚举名 `NotifList.PR` 不动），10 个 locale + `tools/i18n/strings.tsv` 同步。见 §二 2.1.5 ⑧。
  **只 +1**：一次改名（不动 `versionName`）。

- **525**：**轨道新增「过往历史 Issue」列表（搜索源）** —— `NotifList.PAST_HISTORY_ISSUE`
  （`involves:@me type:issue`：我创建 / 被指派 / 被提及 / 我评论过的 Issue，不设状态限定），
  与本地归档那一枚「过往 Issue」分属 `SEARCH` / `ARCHIVE` 两路。钉子：`NotificationListTest` 三处补上这一枚；
  模块独占键 +3（10 个 locale）。见 §二 2.1.5 ⑦。
  **只 +1**：一个轨道列表（不动 `versionName`）。

- **524**：**轨道新增「过往 PR」列表（搜索源）** —— `NotifList.PAST_PR`（`involves:@me type:pr is:closed`，
  我参与过且已关闭 / 已合并的 PR）；轨道列表分三路数据源（`NotifListSource`：收件箱 / 本地归档 / 搜索），
  搜索源走消息守护的 `fetchSearch`（键 `notifications:search:<查询串>`），三态走骨架 / 失败重试 / 空态，
  行 id 加 `search:` 前缀、结果按 `updated_at` 倒序。钉子：新增 `NotifSearchItemsTest` 5 条、
  `NotificationListTest` +2、`MessageKeysTest` +1；模块独占键 +4（10 个 locale）。见 §二 2.1.5 ⑥。
  **只 +1**：一个轨道列表（不动 `versionName`）。

- **523**：**轨道新增「待我审查 PR」列表 + 首页该行跳进消息页** —— `NotifList.REVIEW_PR`（收件箱里现在还等我审批的
  PR，`PullRequest` ∧ `waitingOnMe`；没核对到的行不匹配，空态显示「正在核对」而不是「没有」）；首页「我的工作 ·
  待我审查的 PR」经 `NotifListRequest`（带 `seq`）跳进消息页并应用这一枚，不再落到预填搜索页。
  顺带修掉富化的死锁：富化的底由「可见行」换成 `matchesEnrichBase`（只套用不依赖富化结果的轴）。
  钉子：`NotificationListTest` +2、新增 `NotificationEnrichBaseTest` 4 条；模块独占键 +5（10 个 locale）。
  见 §二 2.1.5 ⑤。
  **只 +1**：一个轨道列表 + 一处跳转（不动 `versionName`）。

- **522**：**八种语言界面语料落地 + README 互引语料仓库** —— 新增 8 个 `values-*` 目录 × 5 个模块（`fr` / `es` / `ru` /
  `ar` / `ja` / `ko` / `id` / `zh-Hant`，各 100% 覆盖，复数按语言给全形态），语言清单由 AGP `generateLocaleConfig` 自动生成
  （APK 内实测 10 个 locale）；无 Kotlin / Rust 源码改动。译文是**机器翻译初稿**、未经母语者校对，
  语料的家在独立仓库 [SunsetRNE/Branchbase-i18n](https://github.com/SunsetRNE/Branchbase-i18n)（`tools/sync.py` 集成）。
  见 §二 2.1.5 ①②。
  **只 +1**：一次提交（`versionName` 按用户裁决 2.1.4 → 2.1.5）。

- **521**：**概览贡献者 / 语言默认各 5 条 + 自述文件挂回白屏复发修复** —— `CONTRIBUTORS_PREVIEW` 8 → 5；语言图例默认 5 条、
  其余在卡内原地展开（新增独占键 `label_languages_total`）；白屏复发的原因是补重绘只挂在 attach 监听器上，
  而 item 就地组合时 attach 事件先于监听器注册（`ReadmeRedrawScheduler.onEntry` 补上这个时机）。
  钉子：新增 `ReadmeRedrawTest` 4 条 + 重写 `ReadmeReattachTest` 2 条。真机已验（debug 包 2.1.3-20261212-2051）。见 §二 2.1.4 ①②③。
  **只 +1**：一次提交（`versionName` 按用户裁决 2.1.3 → 2.1.4）。

- **520**：**v2.1.3 发版准备** —— `versionName` 2.1.2 → 2.1.3、`versionCode` 519 → 520
  （用户 2026-12-12 裁决「按正式版 2.1.3 推送」）；只改版本与文档，无 Kotlin / Rust 源码变化。把 516–519 的 beta 线收束为正式版。见 §二 2.1.3。
  **只 +1**：发版准备单。

- **519**：**筛选角标改报当前筛选下的结果条数** —— 原先报的是生效的筛选维度数，与列表里看到的条数对不上（用户 2026-12-12 反馈）；
  现在报 `listRows.size`（屏幕上这几行，含搜索词），筛选生效才显示、筛选生效但一条不剩时显示 0，计数按行（折叠行算一条）。
  `NotifActionRow` / `TopBar` 的 `activeDims: Int` 换成 `filterActive: Boolean` + `resultCount: Int`。
  钉子：`NotificationHeaderWiringTest` 改 1 条。真机已验（versionCode 515 的 debug 包 2.1.2-20261212-1729：1 张卡 → 角标 1）。见 §二 2.1.2 ㉔。
  **只 +1**：单页角标口径变更（不动 `versionName`）。

- **518**：**丢弃同步到 GitHub（标记为 done）** —— 用户 2026-12-12 裁决「丢弃时同步在 GitHub 标记为 done」。原先丢弃只写本地
  `notif_discarded`；远端只有 `DELETE /notifications/threads/{id}`（done，不可逆）能表达「别再让我看见它」，所以排队到 5 秒撤销窗口结束才发，
  撤销从队列里撤掉；已在「已完成」里的不再排队；写失败不回滚本地隐藏、不重试，只提示。新增 `NotifOwnedKey.ERROR_DISCARD_SYNC_FAILED`。
  钉子：`NotificationUndoAndMarkAllTest` 新增 1 条；`NotifOwnedTextTest` 独占键计数 114 → 115。
  真机未验「丢弃 → 远端 done」链路。见 §二 2.1.2 ㉓。
  **只 +1**：单页行为变更（不动 `versionName`）。

- **517**：**圆形计数徽标的数字不再被裁** —— `Text` 只传 `fontSize`、行高却继承 `LocalTextStyle` 的 24sp，行盒被 14~18dp 的徽标夹住后
  数字下半截落在布局盒之外被裁掉（真机：角标里 `3` 缺底弧、`2` 缺底横）。改为 `lineHeight = TextUnit.Unspecified` +
  `wrapContentSize(unbounded = true)`，文字按自然尺寸量。钉子：`RoundCountBadgeTest` 新增 1 条。
  真机已验（versionCode 515 的 debug 包 2.1.2-20261212-1709）。见 §二 2.1.2 ㉒。
  **只 +1**：单组件修复（不动 `versionName`）。

- **516**：**消息页图标角标中心压在牌的角上** —— 原先写死 `(22 − 14) / 2 = 4dp` 把角标往牌里缩了 3dp，
  压住图标右上角的滑块、同色滑块从角标左下露一截，连成一枚「对话气泡」（用户 2026-12-12 真机截图）；
  改为 `TopEnd` 对齐后往外挪角标自己的半径（`badgeSize / 2`）。钉子：`NotificationHeaderWiringTest` 新增 1 条。
  真机已验（versionCode 515 的 debug 包，PJD110 / Android 16）。见 §二 2.1.2 ㉑。
  **只 +1**：单处定位修正（不动 `versionName`）。

- **515**：**代码页「在当前目录新建」—— 在本地工作树里建文件 / 文件夹，空文件夹不上传并在提交时提示**（用户 2026-12-12 三条裁决：
  入口取顶栏最右 / 落本地、提交走当前分支 / 空文件夹默认不上传并提示；之后按参考图把弹窗简化成「名字 + 底部两枚动作」，入口套与返回卡同形的浮层小卡）。
  新增 `ui/repository/LocalEntryCreate.kt`（入口与弹窗 / 本地写入与校验 / 空文件夹扫描）；`StageCommitScreen` 的本地仓库档新增 `repoDir`（提交前扫空文件夹并提示）；
  仓库页与文件页的「提交」出口在只有空文件夹时说清原因。偏离 `ui-design.md` §4「右侧动作不进卡」（已记为唯一例外）。
  钉子：新增 `LocalEntryCreateTest` 16 条、`RepoTopBarTest` 改 1 条、`ImeInsetsTest` 输入框文件清单 +1。`:app` **1607 / 0 / 0 / 1**。
  真机已验入口与弹窗版式（versionCode 514 的 debug 包，PJD110 / Android 16）；提交 → 推送整条链路未在真机跑过。见 §二 2.1.2 ⑳。
  **只 +1**：单页新能力（不动 `versionName`）。

- **514**：**消息权威源 M6 后清理：删掉五个零调用方的壳薄封装** —— `ui/notification/` 下的 `NotifStateFacade` / `NotifReviewFacade` /
  `NotifMutationFacade` / `NotificationPreviewFacade` / `WorkflowRunFacade` 整组删除（M6 页面搬进模块后 `:app` 主源集零调用方）；
  壳里仍在用的薄封装只剩 `MessageGuardianFacade` / `NotifSnapshotFacade` / `SecurityAlertFacade`。模块侧一个字没改，键名与落库口径未动。
  钉子：`MessageShellWiringTest` 删掉扫四个已删文件的 6 条断言、保留三个留存薄封装的 6 条（用户裁决「只删不补」）。`:app` **1592 / 0 / 0 / 1**、`:messages` **269 / 0 / 0 / 0**。见 §二 2.1.2 ⑲。
  **只 +1**：纯清理（删零调用方转手层，无行为变化），不抬 `versionName`。

- **513**：**消息权威源 M6：UI 搬入** —— `NotificationScreen` / `NotificationPanel` / `NotifListRail`、六个 UI 枚举、`NotifFilterStore` 搬进 `:messages`（模块第一次带 Compose 与自己的 `res`）；
  161 个键按 B5c 口径分 **114 独占**（成对搬进模块 `res`、模块读自己的 `R`）/ **47 共享**（key + 壳 `ui/notification/NotifTextShell.kt` 一处穷尽映射）；
  壳留页面薄封装 `NotificationScreenShell.kt`（调用点零改动）与显示模式运行时。用户 2026-12-12 裁决三条：加 Compose 依赖整单搬完 / 按 B5c 口径分独占共享 / `NotifFilterStore` 落壳新增的第二个 `MessagePrefs` 实例。
  三个加载入口的调用路径改指向模块 L1，策略未动。钉子：`:app` 新增 `NotifTextShellTest` 6 / `NotifStringsWiringTest` 4；`:messages` **269 / 0 / 0 / 0**（+86）、`:app` **1592 / 0 / 0 / 1**（−65）。见 §二 2.1.2 ⑱。
  **只 +1**：搬代码（不改 UI 版式、不动取数策略），不抬 `versionName`。

- **512**：**消息权威源 M5：重试强化 + 能力字段** —— 读策略层 `source/ReadPolicy.kt`（六类数据源共用一份）：403/429 限流退避（`Retry-After` 优先，
  否则 `x-ratelimit-reset − now`，钳 `[5s, 15min]`，默认 60s；窗口按账号全局，退避期内全读路不发请求；403 要有证据才算限流）、5xx / 传输层有限重试（仅幂等 GET，
  最多再试两次；写操作与 GraphQL 不重试）、按 key 单飞（`source/SingleFlight.kt`）、轮询间隔（成功窗口 `max(45s, X-Poll-Interval)`，上限 5 分钟）；
  304 条件请求（条件头取缓存条目的 `etag` / `lastModified`，命中即 `touch` 续期、结局 `NOT_MODIFIED`）；能力字段 `MessageCapabilities`（按账号缓存、连续两次 403/404 降级并退避、窗口过去放一次探测、401 续期后重取）。
  壳侧接上缓存校验值的读写与真正的 `touch`、304 单记一行日志、限流提示（消息页下拉 + 首页「重试」）。用户 2026-12-12 裁决：退避口径照建议、**全读路退避**；手动刷新撞限流尊重 `Retry-After`。
  钉子：`:messages` `MessageGuardianTest` 31 → 43、`NotifMutationsTest` 11 → 13（**183 / 0 / 0 / 0**，+14）；`:app` 改 2 条 + 新增 4 条（**1657 / 0 / 0 / 1**，+4）。见 §二 2.1.2 ⑰。
  **只 +1**：给策略加东西（不搬代码、不改 UI 版式），不抬 `versionName`。

- **511**：**消息权威源 M4：旁路与写操作收口** —— 安全告警取数（`security/`）/ 工作流 run 解析（`workflow/`）/ 四种写操作（`mutation/`：串行 + 120ms 间隔、
  成功后失效缓存与快照）搬进 `:messages`；401 自愈抽成 `source/RequestRenewal.kt` 的一份实现，六类数据源都走它、每轮都记一行 `消息守护`；
  写端口 `MessageRemoteWrites` 收敛成「一次一条」；页面的乐观更新与回滚状态机留在页面，`ui/notification/` 与模块里不再出现 `RustBridge.`。
  钉子：`:app` 新增 `MessageEngineBoundaryTest` 3 条（**1653 / 0 / 0 / 1**，+3，没有测试随代码搬走）；`:messages` 新增 24 条（**169 / 0 / 0 / 0**）；改 3 条旧钉子。见 §二 2.1.2 ⑯。
  **只 +1**：搬代码（策略口径不变），不抬 `versionName`。

- **510**：**消息权威源 M3：搬逻辑层** —— 守护 / 快照 / 模型 / 本地状态（已读·丢弃·归档）/ 富化 / 预览搬进 `:messages`，IO 改端口注入；
  展示类型换成模块内枚举 key（`NotifIcon` / `NotifTint` / `NotifReason`）由壳映射（用户裁决，模块仍无 Compose）；首页两路搜索的策略同搬、取数经 `MessageSearch` 注入；
  壳留同名薄封装让页面调用点零改动（只改 import 与 `MessageGuardian.Source` → `FetchSource` 两处限定名）；`NotifFilterStore` 依赖六个 UI 枚举、落在 `branchbase`，按「只搬零耦合部分」留在壳里。
  钉子：`:messages` 新增 / 搬入 12 个测试类 **145 / 0**；`:app` **1650 / 0 / 0 / 1**（搬走 111、新增 11）；三个源码扫描钉子的根加 `../messages`。见 §二 2.1.2 ⑮。
  **只 +1**：搬代码（行为口径不变），不抬 `versionName`。

- **509**：**消息权威源 M2：`:messages` 模块骨架** —— `include` + `build.gradle.kts` + 规格 §2 的六个端口接口与数据类 + `MessageSources` 空实现（零业务方法）
  + 壳装配 `MessageShell.kt`（网络 / 缓存 / 会话 / 偏好 / 环境五个适配；`:app` 行为零变化，不接任何页面、不改任何现有调用点）；顺带修掉 M1 落在 `:core-json` 的 4 处裸 `optString`
  （`JsonNullConventionTest` 扫到的红灯，508 只跑定向五支没暴露）。新增 `:messages` 的 `MessagePortsTest` 4 条 + `MessageModuleBoundaryTest` 3 条。见 §二 2.1.2 ⑭。
  **只 +1**：模块骨架（不搬代码），不抬 `versionName`。

- **508**：**消息权威源 M1：引擎侧响应头透出与条件请求** —— 新增 `nativeGetJsonWithMeta`（JSON 信封：状态码 / body / 十个响应头白名单 / 稳定码；**304 是正常结局**），
  老导出零改动、不改任何调用点；`:core-json` 新增信封解析，`RustBridge.getJsonWithMeta` 老 `.so` 缺符号返回 `null`；`search_cache` 3 → 4 加 `etag` / `lastModified` 两列（显式迁移，不清库）。
  规格先行：`docs/specs/messages-module-design.md` + `docs/specs/github-api-ports.md`。见 §二 2.1.2 ⑬。
  **只 +1**：引擎侧地基 + 规格，不抬 `versionName`。

- **507**：**扩展常驻槽补上「过往 Issue」与「存为待办任务」，并修掉溢出时整条轨道被擦成空白**（用户 2026-12-11 裁决「保存入口放抽屉右上角 / 任务图标是名字首字 / 长按出改名删除 /
  过往 Issue 主列表直接列归档、抽屉参数不参与」）—— 轨道从右往左变成预设列表 → 过往 Issue → 待办任务；任务是一套手动参数的快照（沿用 `notif_views:<账号>`），
  抽屉右上角书签按钮存、轨道上长按改名 / 删除；过往 Issue 换成归档数据源（`matchesList` 恒真），轨道名由「过往讨论」改成「过往 Issue」。
  真机复验发现轨道一展开图标闪一下就整条空白：渐隐写在 `horizontalScroll` 里面（量到内容宽度而不是可见区）且两端渐变的端点色写反（`DstIn` 把整层擦掉），
  505 只有三枚放得下所以从未触发。已移到滚动外面并写正，新增 `NotifListRailFadeTest` 3 条。见 §二 2.1.2 ⑫。
  **只 +1**：505 那条轨道的补完 + 一处它带出来的修复，不抬 `versionName`。

- **506**：**图标清单同步：删掉已无引用的 `Filled.Bookmark`** —— 505 把「存为视图」入口移走后它失去最后一个引用，`BranchbaseIconsInventoryTest` 在 CI 拦住（`android` 门禁红）；
  用 `tools/icons/generate.py` 重新生成 `BranchbaseIcons.kt`（116 → 115 个）并同步 inventory / `expectedNodes` / 冻结数。见 §二 2.1.2 ⑪。
  **只 +1**：一处钉子同步，不抬 `versionName`。

- **505**：**消息页筛选重设计：顶栏扩展常驻槽（横轨）+ 三段抽屉**（用户 2026-12-11 裁决「四段合成一个抽屉、砍掉分段控件 / 排序与分组算呈现 /
  顶栏加扩展常驻槽 / 轨道列表是预设口径，与抽屉两层 / 溢出横向滚动渐隐 / 只做一版最佳原型」）——
  抽屉改成上段分类 / 下段参数 / 呈现一屏看全；顶栏多一枚轨道按钮，向左展开三个自带判定的列表（PR 列表 / 订阅通知 / 被分派给我的议题），应用后其余收起；
  列表作为第 0 条轴与抽屉参数叠加，三个计数同源、类型计数不套用自己，应用中的列表按账号持久化。
  真机（360×792dp）量出并修掉三处：展开方向反了（按钮先写排到最左）、轨道按钮 ↔ 筛选多 8dp（`PageHeaderGap`）、360dp 上「已完成」胶囊掉到第二行（分类胶囊按宽度分两档）。
  新增 `NotificationListTest` 5 条；`NotificationVirtualizedListTest` 改 1 行。见 §二 2.1.2 ⑩。
  **只 +1**：一处页面交互重做，不抬 `versionName`。

- **504**：**长按提示气泡自适应 + 移到根层宿主**（用户 2026-12-09 裁决「根层宿主 / 只做上下翻转 + 横向夹窗口 + 尺寸不受锚点约束 /
  宿主缺失就崩 / 长文案换别的组件」）—— 气泡从「锚点自己的组合里、永远在上方」改成由根层 `BubbleHost` 画
  （`MainActivity` 包在 `SideRailHost` 外面，气泡层在内容之后），落位走 `bubbleSide` / `bubbleX` / `bubbleY` 三个纯函数
  （上方放不下翻下方 / 横向夹进窗口 / 纵向夹回窗口），尺寸不再被锚点 34dp 夹住；
  宿主缺失、跨窗口、提示比窗口宽都当场报错。新增 `:ui-kit` 的 `BubblePlacementTest` 7 条；`NotificationHeaderWiringTest` 改 2 条。
  见 §二 2.1.2 ⑨。
  **只 +1**：一处交互缺陷的修复（气泡落位与尺寸），不抬 `versionName`。

- **503**：**规格索引补一行**——`features-design.md` 新增 §10「主界面『仓库』Tab」：502 的形变口径真源在 `ui-design.md` §3 / §4，
  那份功能规格里原本连仓库 Tab 本身都没有索引（498 落地时漏了），这次一并补上（共用列表本体 + 落点开关一行、形变一行并指向真源）。
  只改文档，无源码变化。见 §二 2.1.2 ⑧。
  **只 +1**：纯文档索引，按「进 main 的每个提交 +1」；不抬 `versionName`。

- **502**：**主界面「仓库」Tab 的搜索行随内容上抬收进顶栏，过程中同一组节点连续形变到与「仓库」标题卡平齐**（用户 2026-12-09 裁决「要形变动画，不要两枚卡换班」）——
  搜索卡与「语言」入口原本是标题下面那一行浮层小卡（14dp 边距 / 6dp 卡距），内容上抬时不动。
  现在内容上抬时它先吃掉这段位移（1:1，`onPreScroll` 上滑先收、收完列表才滚；`onPostScroll` 下滑列表先回顶、剩下位移才放回来），
  **同一组节点**一路收进顶栏：只插值搜索卡左边距（14dp → 标题卡右缘 + 8dp）、右边距（14dp → 12dp）、
  卡距（6dp → 8dp）与纵向位置（顶栏下面一行 → 顶栏上边距 8dp）；卡高 32dp / 圆角 9dp / 阴影不变，中途每一帧都是一张完整的卡。
  行程 = 顶栏实测高 48dp + 6dp − 8dp = **46dp**；进度只在量阶段读（自绘 `Layout`），滚动时零重组。
  与首页 501 不同：展开态那一行比 `center` 槽宽，所以整行不占槽、画在顶栏之上，收起态左边距按 `PageHeaderCards`
  新增的可选 `onTitleWidth`（默认空实现，其余 25 处顶栏不变）算；顶栏画在搜索行之上，搜索卡中途从标题卡底下穿过。
  顶栏由 `ProfileRepositories` 的新 `header` 槽来画（`MyReposTab` 把 `PageHeaderCards` 交给它）；个人页那一格行程为 0、逐像素不变。
  验收：`:app` **1739 / 0 / 1**、`check-i18n` 通过、`assembleDebug` 通过；无 Rust 改动；未新增钉子；
  **真机已验**（用户自行安装，debug 包 `2.1.2-20261209-0109`：「符合预期」；深色 / 英文 / TalkBack 未验）。见 §二 2.1.2 ⑦。
  **只 +1**：单条仓库 Tab 交互优化，不抬 `versionName`。

- **501**：**首页整行搜索随内容上抬收进顶栏**（用户 2026-12-09 裁决「收进顶栏那一行、与首页小卡和头像同行变成一枚 32dp 小搜索卡」）——
  搜索行原本挂在列表外、内容上抬时不动，找入口要滑回顶部。现在折叠量由手势位移 1:1 驱动
  （`onPreScroll` 上滑先收搜索行、收完列表才滚；`onPostScroll` 下滑列表先回顶、剩下位移才把搜索行放回来；甩动同路），
  行程 = 10dp 顶距 + 48dp 卡高 = **58dp**；搜索行跟着底边上移 + 裁切 + 按进度淡出。
  收起态是顶栏那一行里的 32dp 小搜索卡（9dp 圆角 / `Subtle` / 蓝 `TintChip` + 13sp 占位），
  吃满「首页」小卡与头像之间的空位（两侧各 8dp），落点靠 `PageHeaderCards` 新增的可选 `center` 槽（空槽 0×0，其余 25 处顶栏不变）。
  进度只在 `layout {}` / `graphicsLayer {}` 里读，滚动时零重组。
  验收：`:app` **1739 / 0 / 1**、`check-i18n` 通过、`assembleDebug` 通过；无 Rust 改动；
  **真机已验**（两版：第 1 版小卡只按内容宽 → 补 `fillMaxWidth` 后填满空位；深色 / 英文 / TalkBack 未验）。见 §二 2.1.2 ⑥。
  **只 +1**：单条首页交互优化，不抬 `versionName`。

- **500**：**全 App 顶栏收口成一种写法 —— 返回小卡 + 标题小卡**（用户 2026-12-08 裁决「照仓库页框选的样子全局统一」）——
  495 只改了仓库页，其余 20 多处各抄一份裸顶栏（字号 15 / 16 / 17sp、内边距 12 / 16dp、还有一条 1dp 通栏分隔线）。
  真源收进 `:ui-kit` 的 `PageHeaderCards`（返回 `FloatingCardButton` 32dp / 9dp / `Subtle` / 箭头 18dp；标题卡同一套卡面、
  16sp SemiBold、不可点；副标题与标题附件在卡内；右侧动作原样钉右缘），落地 25 处：三个顶栏函数 + `RepoHeaderCards` +
  约 16 处手抄行 + 主界面三格（首页 / 仓库 / 消息；**仓库 Tab 的 28sp 大标题第一版漏掉、真机截图核对时补上**）+
  形态不同的四类（搜索页返回卡 / issue 详情标题卡 / 图片查看器关闭卡 + 新增 `:ui-kit` 依赖 / 消息页标题卡）。
  代价：首页大标题降级为标题小卡 + 32dp 头像；顶栏左右一律 12dp，不跟各页 16dp 内容列走。
  验收：`:app` **1739 / 0 / 1**、`:ui-kit` / `:feature-browse` / `:imageviewer` 全绿、`check-i18n` 通过、`assembleDebug` 通过；
  无 Rust 改动；新增 `PageHeaderUnificationTest` 5 条，`RepoTopBarTest` / `NotificationHeaderWiringTest` 各改 1 条；
  **真机已验**（读屏核验：浅色 9 页 + 深色 2 页，核验后主题恢复「跟随系统」；图片查看器 / 日志页 / 搜索页等未验）。见 §二 2.1.2 ⑤。
  **只 +1**：单条全局 UI 收口，不抬 `versionName`。

- **499**：**提交模式引导页重绘为入口卡 + 标题居中 + 点卡片即生效**（用户 2026-12-08 三轮真机走查后的裁决）——
  三行单选圆点换成三张 `LoginEntryCard`（与欢迎页「授权登录 / 密钥登录」同一张卡：40dp 图标牌 + 名称 + 12sp 说明 + 箭头），
  牌色与「提交模式」页徽标同源（蓝 / 紫 / 绿）；标题 22sp 居中（`LineBreak.Heading` 防孤字）；「确定」删除，点卡片即生效，
  底部只留文字按钮「跳过」。`versionName` 2.1.0 → **2.1.2**（用户指定，**2.1.1 空号**）。
  验收：`:app` **1734 / 0 / 1**、`check-i18n` 通过、`assembleDebug` 通过；无 Rust 改动；
  **真机已验**（用户自行安装两版）。见 §二 2.1.2。
  **只 +1**：单条 UI 重绘；`versionName` 按用户指定抬到 2.1.2。

- **498**：**仓库列表搬到主 Tab + 「默认行为管理」加落点开关**（用户 2026-12-08 需求 + 真机验收）——
  主底栏新增「仓库」Tab（首页 / 仓库 / 消息），内容就是个人页那页列表（搜索卡 + 语言筛选 + 仓库卡，数据 = 当前登录账号 `/user/repos`）；
  开关「主 Tab 显示仓库列表」在设置 → 默认行为管理，默认开，关掉恢复原状（两格底栏 + 列表回个人页），两处底栏订阅同一份 `ReposTabRuntime`。
  列表本体 `ProfileRepositories` 由个人页与主界面共用（新增 `ui/profile/MyReposTab.kt`）；`modules-design.md` §0.1 改为已落地。
  验收：`:app` **1734 / 0 / 1**、`check-i18n` 通过、`assembleDebug` 通过；无 Rust 改动；
  **真机已验**（用户自行安装：页面 / 开关 / 深色），英文 / TalkBack 未验。见 §二 2.1.0 ②。
  **只 +1**：单条功能，不抬 `versionName`。

- **497**：**v2.1.0 发版准备** —— `versionName` 2.0.2 → 2.1.0、`versionCode` 496 → 497（用户 2026-12-08 裁决按次版本发：
  v2.0.2 已在 12-06 发布且是 Latest，不能用同一个 tag 再发）。把 v2.0.2 之后的 470–496 收束为正式版；
  只改版本与文档，**无 Kotlin / Rust 源码变化**。正式版由 `build-release.yml` 构建：release 签名、tag `v2.1.0`、8 附件、完整双语发布页。见 §二 2.1.0 ①。
  **只 +1**：发版准备单。

- **496**：**落地页重设计为「撞色模块」+ Pages 部署前等产物可见**（用户 2026-12-08 拍板第三版）——
  旧页换成粗描边 + 硬偏移阴影的模块网格：首屏五个渠道色块并排（图标 / 渠道名 / applicationId / 签名），往下是功能 5 块、
  架构三层、装之前先知道 3 条；英文优先 + 中文切换，无构建 / 无 CDN；`site/fluid.js` 与 `THIRD-PARTY-NOTICES.md` §一 对应行删除；
  设计记录与三方向初稿入 `design/landing-redesign/`。`pages.yml` 新增「等产物可见」一步（`gh api` 轮询 30 × 2 秒，认纯数字 id）
  并补 `actions: read` —— 修 11-24 / 11-25 / 11-29 三次「上传成功、部署查不到产物」的偶发失败。
  验收：1440×900 / 375×812、中英两套、控制台零报错、lint 红灯 0；**无 Kotlin / Rust 改动**。见 §二 2.0.2 ㉘。
  **只 +1**：落地页与 CI 的一单，不抬 `versionName`。

- **495**：**仓库页顶栏：通栏白底砍掉，返回与仓库名各自成卡；分支切换与刷新挪进侧边导轨**（用户 2026-12-08 五条要求 + 真机验收）——
  顶栏从「通栏白底 + 返回 / `owner/repo` / 分支胶囊 / 刷新四件」改成两枚浮层小卡（返回按钮 + 只显示仓库名的不可点小卡）；
  分支切换（开既有弹层）与刷新（强制刷新：先清缓存再重载）挪进侧轨 ③ 动作段，「更多」里的刷新条目删除；
  动作位上限 4 → 6（Git 5 枚 + 翻译宿主固定槽位「重试」）；真机截图发现「刷新」与「重试」图标撞脸 → 改 `Filled.Sync`。
  新增 `RepoTopBarTest` 3 条、`SideRailRegistryTest` 改 2 条 + 新增 1 条；`:app` **1734 / 0 / 1**、`:ui-kit` **98 / 0 / 0**、
  `check-i18n` 通过、`assembleDebug` 通过；无 Rust 改动；**真机已验**（浅色 + 深色截图），分支切换弹层 / 强制刷新的实际点击、
  其它页签、英文、TalkBack 未验。见 §二 2.0.2 ㉗。
  **只 +1**：单条 UI 改造，不抬 `versionName`。落地时文档里先写的「488」已被并发会话的风格 skill 单占用，按「撞号取更大的」改为 495。

- **494**：**代码页路径条：只读面包屑 → 可编辑路径 + 列表匹配（倒金字塔）**（用户 2026-12-08 裁决 + 真机验收）——
  框选那条路径行改成输入框，右端加倒金字塔三选一（严格 / 忽略大小写 / 粗略）；过滤范围 = 当前目录，按 `/` 分段逐段匹配，
  唯一命中目录自动逐级下钻；空输入不过滤、离开输入框填回当前路径；面包屑那套（`BreadcrumbPath.kt` / `CrumbFlow` 整层折行）无调用方随之下线。
  真机验出「输错一个字跳回仓库根」→ 加 `DrillStep.None` / `PathMatch.nothingMatched`，第一段全不命中时不导航；
  弹窗按用户截图对齐侧轨「更多」浮层（无整块白底、每行独立小卡）。新增 `PathMatchTest` 16 条 + `PathFilterWiringSourceTest` 4 条，
  `ListRowsShellWiringTest` / `CodeFolderBackTest` 各改 1 条；模块独占键 +4、壳 +1；`:feature-browse` + `:app` 单测全绿、`check-i18n` 通过、
  `assembleDebug` 通过；无 Rust 改动；**虚拟屏真机已验**（11 项），深色 / 英文 / 实体主屏 / TalkBack 未验。见 §二 2.0.2 ㉖。
  **只 +1**：单条 UI 改造，不抬 `versionName`。

- **493**：**消息页顶栏收成一行：三枚图标按钮 + 圆形徽标 + 长按提示气泡**（用户 2026-12-08 六条裁决）——
  标题行下面那行三张等宽文字卡（34 dp）压成纯图标按钮并进标题行右侧，整行让给列表；消息数量提示与底栏角标都改**圆**
  （1~2 位正圆、`99+` 胶囊，数字按字形墨迹居中 —— 行盒居中会让数字贴着圆底）；计数做图标右上角角标（筛选蓝 / 已读红，0 不画）；
  长按出气泡提示（**本组合自绘，不开 `Popup` 窗口** —— 它的锚点与坐标系两次都算错：先是以整行为锚，再是垂直偏低约 24 dp）；
  新增 `:ui-kit` 的 `RoundCountBadge` / `HintTooltip` 与 `NotificationHeaderWiringTest` 9 条 / `RoundCountBadgeTest` 4 条；
  `:app` + `:ui-kit` 单测全绿、`check-i18n` 通过、`assembleDebug` 通过；无 Rust 改动；**真机已验**
  （角标圆 / 数字居中 / 抽屉 ✕ / 气泡在被按图标正上方），深色与英文未验。见 §二 2.0.2 ㉕。
  **只 +1**：单条 UI 改造，不抬 `versionName`。

- **492**：**「更多」浮层：贴轨不盖轨、无大白底、带底色图标**（用户 2026-12-08 定稿）—— Material `DropdownMenu` 从「更多」那一格往左上长出
  一整块白底、把 ③ 段动作与握柄全盖住；改成根层自绘的浮层 `RailMoreMenuHost`：贴侧轨内侧（`RailWidth + RailEdgeGap`）、底对齐让位线、
  停靠边镜像；每行一枚独立小卡（40 dp + `cardShadow(Float)` + 12 dp 圆角，行间 4 dp）、行首 `RailChip` 带底色图标、**无整块白底**；
  宽度按最宽文案用 `TextMeasurer` 量（各行等宽，120–280 dp）；透明遮罩只拦点击不压暗；开合状态上提到宿主（返回键先收浮层、再退侧轨）；
  `SideRailWiringTest` 改 1 条 + 新增 4 条；`:app` **1722 / 0 / 1**、`:ui-kit` **93 / 0 / 0**、`:translate` 180（9 条已知红测）、
  `:feature-browse` 160 / 0 / 0、`check-i18n` 通过、`assembleDebug` 通过；无 Rust 改动；**真机已验**（位置 / 样式 / 点外面收起 / 返回键两级 /
  停左镜像，验完已拖回右边；深色与英文未验）。见 §二 2.0.2 ㉔。**只 +1**：单条 UI 改造，不抬 `versionName`。

- **491**：**规格同步** —— `side-rail-design.md` 补上 490 的本体容器圆角：§2.7 结构树 + 新增条目（裁决 / 两个被否选项 /
  为什么按屏幕左右镜像 / 为什么 `clip`）、§2.5 与 §6.2.1 ⑥ 的取值清单加 `RailBodyCorner` 14 dp、§6.2.1 ⑥ 新增「本体形状」一条、
  §6.3 钉子表加 `SideRailShapeTest`；**只改文档，无 Kotlin / Rust 源码变化**，未跑构建。见 §二 2.0.2 ㉓。
  **只 +1**：文档欠账，不抬 `versionName`。

- **490**：**侧轨本体容器圆角：按停靠边镜像**（用户 2026-12-07 裁决「按靠边停镜像处理」）—— 本体由纯矩形色块改为
  「贴屏幕边一侧直角、朝正文一侧上下两角 14 dp」（`RailBodyCorner` + 纯函数 `railBodyShape(side, layoutDirection)`，
  容器 `.clip(bodyShape).background(...)`；clip 是为了让最顶 / 最底那格的整格涟漪不漏出圆角外沿）；
  镜像按**屏幕左右**算（此版 Compose 的 `RoundedCornerShape` 只有 start / end 角，清单 `supportsRtl="true"`）；
  新增 `SideRailShapeTest` 两条；`:ui-kit` **93 / 0 / 0**、`:app` 侧栏包 29 条 **0 失败**；无 Rust 改动；
  真机已验（用户 2026-12-08 走查本地 debug 包：停右 / 停左两侧圆角都对）。见 §二 2.0.2 ㉒。**只 +1**：单条 UI 修正，不抬 `versionName`。

- **489**：**文档欠账收口 + `TintRole` 对比度钉子落地** —— `.gitignore` 显式忽略三个第三方参考素材目录（7.2 MB，口径本就是「仅本地」）；
  `docs/README.md` §五 补 9 行索引；`ui-design.md` §2 的「约 30 处 `Red500`」更正为 23 处；`TintRole.kt` 引用了多年的 `TintRoleContrastTest` 补成真的
  （两个 `when` 覆盖全部角色 / `textColor()` 压 canvas ≥ 4.5 / `color()` 压 canvas ≥ 3.0，浅深两套），并按可复算口径重列 KDoc 数字 ——
  **新发现：浅色下 `LINK` 4.38 / `SUCCESS` 4.30 / `NEUTRAL_SUBTLE` 4.39 压自己 12% 底低于 4.5，待裁决**；
  本机另清掉五个遗留 worktree（3.8 GB）与五条本地分支（内容已在 main）；`:app` **1718 / 0 / 1**、`check-i18n --min-coverage 100` 通过；
  无 Rust 改动；真机未验。见 §二 2.0.2 ㉑。
- **488**：**风格 skill `branchbase-style` 落地 + 色板收口** —— 深色危险按钮底 `Color(0xFFDA3633)` 收进色板（新角色 `dangerEmphasis`，
  浅 `#D73A49` / 深 `#DA3633`；深色 `danger` 上压白字只有 3.37，新角色浅 4.61 / 深 4.63）；`ThemeConvergenceTest` 补「色板外写死色值」白名单、
  `ThemeContrastTest` 补两条；`ui-design.md` §2 更正「原始日志卡固定深色」（日志页 2.0.0 已重写）；新增 `.agents/skills/branchbase-style/SKILL.md`，
  `branchbase-ui` / `AGENTS.md` 各加指针；`:app` **1715 / 0 / 1**、`check-i18n --min-coverage 100` 通过；无 Rust 改动；真机未验。见 §二 2.0.2 ⑳。
- **487**：**486 真机走查后的修正** —— 数据页的键值行退回紧凑 `Row`：M3 `ListItem` 自带 16 dp 左右内边距 + trailing 前 16 dp 间距，
  组件页内容宽只有 244 dp，名称实测只剩约 102 dp，「服务：MyMemory（免费）」被挤成「服务：MyM…」（中文界面下 486 新引入的回归，
  不是英文那条已知欠账）；状态 / 开关 / 操作三类行仍是 `ListItem`；`:app` 1712 / 0 / 1、`:ui-kit` 91 / 0 / 0、`:translate` 180（9 条已知红测）、
  `:feature-browse` 160 / 0 / 0；无 Rust 改动。见 §二 2.0.2 ⑲。
- **486**：**组件页内容 M3 化**（翻译侧 + Git 两处点名缺陷；用户裁决范围，Git 四档面板不动）—— 翻译组件页的行换 M3 `ListItem`
  （键值 / 开关 / 操作 / 状态）、分段换单选 `SegmentedButton`、进度换 `LinearProgressIndicator`、开关轨道色与设置页同一份、
  操作行加 `TintChip`、状态行进错误态（`DangerSurface` + `DangerText` / `WarningSurface` + `WarningTextStrong`）；
  `CardSegments` 全局改命中区 30 → **48 dp** + 选中文字走 `Primer.Gray000`；Git 改名弹窗提示文字改 `SuccessText` / `DangerText`；
  `LargeTextLayoutTest` 三条 + `SideRailWiringTest` 一条改写、`ThemeContrastTest` 新增一条；规格 §6.1 补 486 那一行、§4.6 / §4.7 / §6.3 同步；
  `:app` 1712 / 0 / 1、`:ui-kit` 91 / 0 / 0、`:translate` 180（9 条已知红测）、`:feature-browse` 160 / 0 / 0；无 Rust 改动；真机未验。见 §二 2.0.2 ⑱。
- **484**：侧轨**重设计**（用户判 481 / 482「设计上的失败」后的七条裁决，规格 §7.9）—— 两区 + 居中握柄（握柄固定中线、点按逐档退、
  删掉重复的「收起」叉、`systemGestureExclusion` + 触觉）、版式砍小（52 / 40 / 16 / 28 dp 图标牌；格高 44 是首版取值，自验后改 40）、功能固定色 + 全轨图标唯一、
  功能关掉置灰不消失、状态牌 + 浮层取代文字胶囊、渐隐挂错层修掉；`:app` 1709 / 0 / 1、`:ui-kit` 91 / 0 / 0、`:translate` 180（9 条已知红测）、
  `:feature-browse` 160 / 0 / 0；**改变了模块 ABI**；真机装本地 debug 包自验（返回键优先级那条修法无效，由 485 重做）。
- **485**：484 第二版真机复验的**返回键优先级修复** —— 侧轨展开着按返回键仍直接回上一页（根因：`OnBackPressedDispatcher` 按注册顺序取优先级，
  根层在启动那一帧就注册完了，页面后注册的处理器优先级更高；484 的「挪到 `content()` 之后组合」只对同一次组合成立）；新增 `InterceptingBackHandler`
  （启用那一刻才 `addCallback`、翻回 false 时 `remove`、`reRegisterKey = stage` 重新注册），侧轨宿主改用它；`SideRailWiringTest` 两条钉子改写；
  规格 §7.9.1 第 9 条与 `NAVIGATION-NOTES.md` §三 同步；`:app` 1710 / 0 / 1、`:ui-kit` 91 / 0 / 0、`:translate` 180（9 条已知红测）、
  `:feature-browse` 160 / 0 / 0；无 Rust 改动；真机装本地 debug 包复验。见 §二 2.0.2 ⑰。
- **483**：482 的 CI 红修复 —— `push_to_fork` 的失败回滚不再抹掉「没有 url 的 origin 配置」（`OriginBefore` 改按配置节判定、回滚只去掉这一趟加的 url 键）；
  core 单测断言同步；`cargo check` 绿；Kotlin 零改动。
- **482**：三段式侧边工作栏的 **Git 宿主换载体 + 无写权限补全 + 最小 Rust 远端能力** —— 贴底抽屉整块删除、门控改「只模式」、
  推送走「二次判定 → 确认弹窗 → 同名判定 → 改名弹窗 → `createFork` → `gitPushToFork`」、core 新增 `push_to_fork`（原远端保留为 `upstream`、
  `origin` 改指向、失败回滚、设上游失败不回滚）与 `REMOTE_DENIED` 稳定码；`:app` 1707 / 0 / 1、`assembleDebug` 34,844,736 B、
  `cargo check` 绿（`cargo test` 本机环境跑不了，集成测试由 CI 验）；**改了 core，真机验收装 CI 的 beta 包**；真机未验。
- **481**：三段式侧边工作栏的**容器（`:ui-kit` 新包 `com.branchbase.uikit.rail`）+ 翻译宿主（`:translate` 依赖升级 + `:app` 根层宿主）落地** ——
  480 设计单落代码的第一半；旧翻译悬浮球 / 工具面板整块替换；契约先行（规格 §6.2.1），九条待答全部落地（§7.3.2 / §7.4.1 /
  §7.5.1 / §7.6.1 / §7.7.1 + §7.8 默认 12 条）；`:app` 1698 / 0 / 1、`:ui-kit` 92 / 0 / 0、`:translate` 179（9 条已知红测）、
  `:feature-browse` 160 / 0 / 0；`assembleDebug` 34,780,964 B；**改变了模块 ABI**；真机未验。Git 宿主换载体在 **482**（同批 / 紧接）。
- **480**：三段式侧边工作栏的**设计与规格（代码未落地）** —— 翻译悬浮球与 Git 贴底抽屉都重绘为
  ① 握柄段 / ② 组件段 / ③ 动作段；**用户六轮裁决共 27 条**（覆盖 / 组件页宽 `max(268, min(360, 屏宽 × 2/3))` /
  Git 本轮就换载体 / 容器共用放 `:ui-kit` / 动作段 拉取·推送·提交·更多 / 停靠默认右；侧栏挂根层 / 「推送」二级展开 /
  「抽屉徽标」进状态胶囊 / 推拉走 A 链路 / Git 宿主只在本地仓库模式但扩到所有仓库页 / 其余十条；无写权限 → 提示 + 复刻补全；
  拉取照常 · 本地提交照常 · 推送二次判定 → 确认弹窗默认创建 fork；同一页两个宿主 → 共存 · 注册表合并；
  fork 后 `origin` 自动改指向 / 同名非 fork → 改名弹窗）；新增 `docs/specs/side-rail-design.md`、
  `design/side-rail/index.html`（153,691 B，338 条自检全绿）、`review/side-rail-interaction-audit-2026-12-07.md`；
  指针 `modules-design.md` §1、`git-mode-design.md` §3.1 / §6.1（D-s′ / D-u′ / D-o）/ §12、三个 README。
  **无源码改动，未跑构建**。见 §二 2.0.2 ⑫。

- **479**：守护的缺口 + 消息欠账 —— 首页另两路（待我审查 / 分配给我）接进 `MessageGuardian`
  （`fetchSearch`：401 按账号单飞续期后重试一次 / 回源失败用过期缓存兜底 / 结局一行日志；「重试」传 `force` 真的回源、**仍兜底**（与通知那一路同口径）；
  **不**把 `fetchWith` 提成通用取数口）；凭据不全的早退也记一行；消息页失败态走查四修
  （手动刷新失败给提示 / `200` 日志只在真回源时打 / 分页失败不收 footer / 三个加载指示器 `finally` 复位）
  + 删掉已无人读的 `home:unread` 失效。新增 `NotificationFailureStateTest` 6 条 / `HomeTodoGuardianWiringTest` 3 条，
  `MessageGuardianTest` 15 → 23。见 §二 2.0.2 ⑪。

- **478**：消息守护模块 `MessageGuardian` —— 消息首屏取数的唯一入口（口径只看「预加载」开关、不看计费标记 /
  窗口成功 45s 失败 5s / 401 按账号单飞续期后重试一次 / 回源失败用过期缓存兜底 / 九种结局各一行日志 tag `消息守护`）；
  `NotificationPrefetcher.kt` 与 `PrefetchPlan.notifications` 删除；首页通知那一路、消息页三处回源与 `NetworkWatch` 接线；
  首页 `PageResumeEffect(sessionJson)`（续期后自动重跑）。见 §二 2.0.2 ⑩。

- **477**：首页重设计落地 —— 大标题 + 整行搜索 + 待处理条目（三路合并取前 3，其余收成一行）+ 我的工作三行 +
  本机两行（单独一块）+ 常用仓库清单；删问候语与最近活动（模块的活动模型 / 解析 / 行卡与 6 个独占键随之删除，
  `todoStateOf` 改为三路列表）。见 §二 2.0.2 ⑨。

- **476**：475 真机复验后的三处修复 —— 「待我审查」改传 `SearchType.PULLS`（串里不再自带 `type:pr`，
  生效串由 `HomeSearchEntryTest` 钉）；取数失败与空态分开（`homeListStateOf` + `HomeListFailRow`）；
  首页搜索条进空搜索页（`SearchViewModel.startNewSession` + `SearchScreen(freshEntry)`，预填不落盘）。
  新增 `HomeSearchEntryTest` 6 条 / `SearchSessionTest` 2 条。见 §二 2.0.2 ⑧。

- **475**：冷启动 C / D + 搜索预填 —— `PageSwitcher.jumpWhen`（冷启动首跳瞬切）+ 首页首轮骨架 +
  `SearchScreen(initialQuery, initialType)` 与两个入口的查询词；`ColdStartSwitchTest` 3 条。见 §二 2.0.2 ⑦。

- **474**：冷启动 A / B —— 应用级夜间模式（启动窗口按 App 档位，API 31+）+ 交接帧品牌名遮罩
  改为 name 进度 > 0 才组合；新增 `AppNightModeTest` 4 条。见 §二 2.0.2 ⑥。

- **473**：baseline 悬空规则 + 卫生三件 —— 删 `NavigationBarKt` 规则并记录 AGP 行为；模块 skill 三条口径；
  `tools/` 三件（extract.py 模块化 / strings.tsv 去重 / variants modules / fast-check 映射）；KDoc 与未使用 import。
  只改文档 / 工具 / 注释，**无业务源码行为变化**。见 §二 2.0.2 ⑤。

- **472**：设计原型与核验件收编 —— `design/` 四套原型 + `docs/specs/prototypes/home-redesign.md` +
  `review/issues-2-4-verification-2026-11-30.md` + 并发会话的模块化文档入库；`video_breakdown/` 只收报告与派生图；
  `design/README` / `review/README` 补索引，`app-monitor-design.md` 改为已落地（427）。
  只改文档 / 原型，**无 Kotlin / Rust 源码变化**。为什么只 +1：同 §一.4。见 §二 2.0.2 ④。

- **471**：排单与计划回写 —— `PLAN.md` 头（`main` 471 / `v2.0.2` / 下一单 472）与 §二.3 补记 467–470；
  冷启动手感四项与搜索预填登记在本地排单（`.local-plan/` 不入库）。只改文档，**无 Kotlin / Rust 源码变化**。
  为什么只 +1：文档同步也算一次提交（§一.4）。见 §二 2.0.2 ③。

- **470**：`v2.0.2` 正式包真机复验记录（TLS 三态 + clone + push）—— 正式包 `com.branchbase`（`7b82744`）
  18:53 日志包：TLS 启动为 callback-only WARN 带 libgit2 原文 `x509 certificate routines::BIO lib`；
  HTTPS clone ×2、Git 工作台 / 提交图 / 敏感扫描正常、`git push main` 成功；正文页 README 无
  `StackOverflowError`。只改文档（NOTES §10.5 / §11.剩余 / 引擎文档 note），无源码变化。
  见 §二 2.0.2 ②。为什么只 +1：文档记录也要 +1（§一.4）。

- **469**：`v2.0.2` 发版准备 —— `versionName` 2.0.1 → 2.0.2、`versionCode` 468 → 469；只改版本与文档，
  无 Kotlin / Rust 源码变化。正式版由 release 流水线构建（release 签名），tag `v2.0.2`。
  为什么只 +1：一次发版准备也算一次提交（§一.4）。

- **468**：TLS 证书初始化三态 + 保留 libgit2 原文 + GitHub 中间证书显式回退 ——
  `init_ssl_certs` 返回 `Result<CertStoreState>`（store 应用 / Android `no-stdio` 降级 / 证书文件写失败），
  JNI 状态串 `""` / `callback-only:<原文>` / `ERROR:`（签名不变），Kotlin 新增 `GitSslInit` 三态解析、
  `RustRuntime` 如实打日志（旧「HTTPS 可能失败」误报删除）；`ca_certs()` 把 `sectigo-e36.pem` 接成
  显式回退（bundle 自 `b26d684` 已含 E36，GitHub 链基线可验通，行为不变）；`Passthrough` 放行缺口未改，
  单独立项。验证：Rust 154 lib + 35 集成（新增 6 条）、Kotlin `GitSslInitTest` 5 + `JniSignatureTest` 3
  全绿。见 §二 2.0.1 ㊸。为什么只 +1：初始化/日志语义 + 一处显式回退，`versionName` 不动。

- **467**：正文页鉴权委派自我递归 —— `ReadmeShell.kt` 的 `AppBrowseServices.authorizationFor`
  写成不带限定名的同名调用（同名成员遮蔽顶部 `import com.branchbase.core.authorizationFor`）→ 无限递归；
  真机 VC 464 进入仓库详情页、正文装载后 `StackOverflowError`（第 107 行）。修法：限定名调用；
  防复发：新增 `ReadmeAuthDelegationTest`（行为对拍 2 例）+ `ReadmeShellWiringTest` 的 required 改限定名 +
  两条自我委派拦截；泛化扫描 app 222 + 其余模块 110 个 .kt 0 处同类。验证：修前 2/2 红
  （StackOverflowError 第 107 行），修后窄跑 4/4 绿；`:app:compileDebugUnitTestKotlin` 通过。
  见 §二 2.0.1 ㊷。为什么只 +1：单点修复 + 钉子，`versionName` 不动。

- **466**：删掉 §4.1 的零调用方接口 —— `feature-browse/.../browse/BrowseContracts.kt` 整文件删除
  （73 行 / 5 个公开类型：`BrowseEngine` / `CachedJson` / `BrowseCache` / `BrowsePrefs` / `BrowseNavigator`）。
  444 落它时就是「只有接口，没有实现，也没有调用方」；B4–B6 走 §4.2 的「壳取数、模块只渲染」，B5a 明确不落实现；
  到本单仍零实现 / 零调用方 / 零测试。形状也是页面时代的快照（`BrowsePrefs` 三字段、`BrowseNavigator` 写死 5 个
  GitHub 目的地、`BrowseEngine` 约定 JSON 原文），对编译期 / 运行期插件两条路都不合用 —— 契约按真实调用重新定义
  （用户 2026-12-06 定插件双路为长期方向）。`settings.gradle.kts` 与 `feature-browse/build.gradle.kts` 两处注释订正、
  规格 §4.1 / §5 / §8 补「落地实况」。`:app` 零改动。
  **改变了模块 ABI**（少 5 个公开类型）；八项单测与 464 逐条相同；两个包 `aapt2` 都是 466 ——
  见 §二 2.0.1 ㊶（一次提交，故 +1）。下一单从 467 起（`:appLite` 壳 / 插件化铺路）。

- **465**：底栏全局统一为悬浮形态 —— 壳子删掉 `floating` 参数与占位分支（只剩悬浮），三处整宽占位栏
  （`BranchbaseNavigationBar` / `RepoBottomBar` / 个人页整宽分支）删除，新增实心悬浮胶囊 `FloatingBar`
  （凸起滑块包裹选中项、图标不换色、滑块不接手势）与薄包装 `FloatingNavigationBar`，`CountBadge` 独立成文件；
  真机反馈后把单格上限 96 / 120 → **72 / 96**、压缩基准 88 → 72、滑块宽 56 → 48
  （主界面栏 198 → 150dp、个人页 392 → 294dp、仓库页 6 槽位不变）。钉子：新增 `FloatingBarWiringTest`(4)，
  `GlassBackdropTest` 第四条 / 第九条、`FloatingLayeringTest`、`SystemBarInsetsTest`、`ResidualMotionRuntimeTest`、
  `AdaptiveLayoutPolicyTest` 翻面。见 §二 2.0.1 ㊵（一次提交，故 +1）。为什么只 +1：形态与选中响应是一次
  收口，`versionName` 不动（用户实测批准的就是 2.0.1 线内的这一版）。**原计划的 `:appLite` 顺延到 467（本单 466 占了 466）。**

- **464**：B7c —— `:ui-kit` / `:theme-api` 包名收敛：`:ui-kit` 的 5 个包 → `com.branchbase.uikit` / `.icons` /
  `.navigation` / `.theme` / `.theme.morph`，`:theme-api` 的 5 个文件 → **扁平 `com.branchbase.theme`**
  （42 个文件搬目录 + 42 个 `package` 改写）；按**符号**改写 547 条 import / 130 个文件 + 9 处全限定内联引用
  （143 个顶层声明的 FQN 映射；`com.branchbase.ui.theme` 仍存在于 `:app` 与 `:feature-browse`，
  所以不能按包前缀机械替换）；补 40 条因「同包解析」消失而缺的 import；`baseline-prof.txt` 6 条、
  `tools/icons/generate.py` 3 处、21 颗按路径钉模块的钉子（15 个测试文件 / 25 处路径）、6 个 Gradle 文件的
  16 处注释、5 处 KDoc 链接；**改名前先给 `ThemeConvergenceTest` 的三个扫描根补存在性断言**（否则静默空过）。
  `:feature-browse` / `:core-json` 的 split package 留给 `:appLite` 那一单。
  **改变了模块 ABI**（FQN 变、签名未变）；八项单测与 463 逐条相同；两个包 `aapt2` 都是 464 ——
  见 §二 2.0.1 ㊴（一次提交，故 +1）。**B7 三单（B7a 462 / B7b 463 / B7c 464）到此全部落地**，
  下一单从 465 起（`:appLite` 壳 + 变体注册表加 `appModule`）。

- **463**：B7b —— `ui/theme/morph/` 整包（6 文件 / 1,576 行）**逐字节**搬进 `:ui-kit`
  （包名与文件名不变；它只依赖 `:ui-kit` 的 `AnimatedStateIcon` 与 `BranchbaseIcons`，零 `:app` 耦合）；
  8 个测试文件 / 52 条随搬（7 个用 `internal` 符号的必须搬，`MorphSpringTest` 按惯例一起搬，
  `MorphWiringTest` 留 `:app`）→ `:app` 1669 → **1617 / 0 / 1**、`:ui-kit` 12 → **64 / 0 / 0**；
  B6c 接的 `toggleIcon` 插槽收回（`SearchOptionsSheet` / `AdvancedOptionRow` 少一个形参，
  模块在原来的 `CompositionLocalProvider(LocalContentColor …)` 里直接调 `AnimatedMorphIcon`，
  壳删掉实参与 5 个随之未使用的 import）；`SearchRowsShellWiringTest` / `MorphWiringTest` 翻面。
  不动任何键与 `res`、`baseline-prof.txt` 一行未改。
  **改变了模块 ABI**；两个包 `aapt2` 都是 463 —— 见 §二 2.0.1 ㊳（一次提交，故 +1）。
  下一单 B7c = 464（`:ui-kit` / `:theme-api` 包名收敛）。

- **462**：B7a —— 模块不再向壳要它自己已经有的东西 + 模块内删重复：三个内容页
  （`IssueDetailContent` / `PullDetailContent` / `CommitDetailContent`）的
  `relativeTime: (String) -> LocalizedText` 形参删掉、改读模块自己的 `relativeTimeText`，
  壳的 3 处 `relativeTime = ::shortTime` 注入点随之删掉，模块主源集里 `LocalizedText` 的代码引用归零；
  `ResultCountBar(shown, total, unit, role)` → `ResultCountBar(type, shown, total)`，语义色与结果单位由模块按类型自己算；
  `SearchRows.kt` 的私有 `langColor` / `formatCount` 与 `SearchOptionsContent.kt` 的 9 个颜色字面量删掉，
  改走 `LanguageColors.of` 与仓库侧那份 `formatCount`（`HomeRows.langColor` 因 `Dart` 一色不同而保留）。
  2 个结果单位键转独占（`BrowseTextKey` 54 → 52、`BrowseOwnedKey` 139 → 141、模块 `res` 各 139 → 141、
  `:app` 的 `res` 各 −2）。`friendlySearchError` / `shortTime` / `RepoAccessHint.kt` / `BrowseContracts` 经审计保留。
  **改变了模块 ABI**；两个包 `aapt2` 都是 462 —— 见 §二 2.0.1 ㊲（一次提交，故 +1）。
  **B7 拆三单**：B7a = 462（本条）、B7b = 463（`ui/theme/morph/` 搬进 `:ui-kit` + 收回 `toggleIcon` 插槽）、
  B7c = 464（`:ui-kit` / `:theme-api` 包名收敛）。

- **461**：B6e —— 文件查看器的只读块搬进 `:feature-browse`：新文件 `FileViewerReadOnly.kt`
  （结果条 `FeedbackBar` 转 public + 行号锚点解析 `parseLineRange` + 函数级拆出的只读正文
  `FileViewerReadOnlyBody` 与顶栏 `FileViewerTopBar`）；列表容器换成裸 `LazyColumn`，
  「给悬浮底栏留白」由壳算 `contentPadding` 传进去；`FileViewerScreen` 整页本体留在 `:app`
  （1,530 → 1,419 行）。1 个共享键 `action_edit` 进 `BrowseTextKey`（53 → 54）、**没有独占键**；
  `RepoAccessHint.kt` 仍不搬。`:app` 新增 4 条接线钉子、三颗路径钉子改读模块文件。
  **改变了模块 ABI**；两个包 `aapt2` 都是 461 —— 见 §二 2.0.1 ㊱（一次提交，故 +1）。
  **B6 五单到此全部落地**，下一单 B7 = 462。

- **460**：B6d —— 首页 / 常用仓库页的只读内容搬进 `:feature-browse`：新文件 `FrequentRepoRows.kt`
  （常用仓库页 5 个组件）+ 新文件 `HomeRows.kt`（`RepoSummary` / `Activity` 两个模型、`parseRepoList` /
  `parseActivities` 两个解析、`RepoBadges` / `ActivityItem` 两枚小件、共用的 `langColor`）+
  `TodoState.kt` 整文件；`HomeScreen.kt` 1,167 → 984 行、`FrequentReposScreen.kt` 565 → 226 行只剩取数与页面骨架。
  13 个独占键成对搬进模块 `res`（各 126 → 139 条）、2 个共享键进 `BrowseTextKey`；**没有独占复数键**
  （待处理条数的唯一引用点在留壳的折叠头里，按规格 §6 不预先建表）；`Activity.text` 由 `LocalizedText`
  变成 `BrowseText`（所以 `Activity` + `ActivityItem` 一起搬）。`:app` 新增 4 条接线钉子。
  **改变了模块 ABI**；两个包 `aapt2` 都是 460 —— 见 §二 2.0.1 ㉟（一次提交，故 +1）。

- **459**：B6c —— 搜索页的只读渲染搬进 `:feature-browse`：新文件 `SearchRows.kt`（搜索卡 / 选项入口 / 徽标条 /
  计数条 / 骨架 / 仓库·用户·议题行卡 / 代码结果卡 / PR·提交·主题卡 / 三态页脚 + 六个结果模型 + 五个 `parse*`）+
  新文件 `SearchOptionsContent.kt`（选项抽屉四维矩阵 + `optionBadges` + `sortOptions` / `advancedFilters`）；
  高级筛选行的形变图标改成插槽 `toggleIcon`；取数容器 / 选项落盘 / 保留状态留在 `:app`（2,257 → 493 行）。
  46 个独占键成对搬进模块 `res`（各 80 → 126 条，其中 10 个原本是共享键）、5 个共享键进 `BrowseTextKey`；
  `SearchType.labelKey` 变窄为 `BrowseOwnedKey`；壳的 `SearchTextShell.kt` 只剩 `friendlySearchError`。
  模块 +2 条测试（`SearchTypeRoleTest` 随代码搬）、`:app` 新增 4 条接线钉子、删 3 条断壳资源 ID 的用例、
  四颗路径 / 清单钉子改根。**改变了模块 ABI**；两个包 `aapt2` 都是 459 —— 见 §二 2.0.1 ㉞（一次提交，故 +1）。

- **458**：B6b —— 仓库列表页的**行 / 卡级只读渲染**搬进 `:feature-browse`：新文件 `ListRows.kt`（转圈 / 空态 /
  出路按钮 / 状态短名 / 「上一层」行 / 面包屑 / 文件树行 / 议题 / PR / 提交 / 工作流 / 发布 / 用户 / 复刻）+
  新文件 `RelativeTime.kt`（相对时间的真源，壳里的 `shortTime` 变成键 → 壳资源的薄封装）+ `ListPaging.kt` /
  `DetailScaffold.kt` / `RepoAccessKind.kt` 三个整文件；八个取数页、失败卡与那套「为什么打不开 + 出路」的判定
  留在 `:app`（1,958 → 1,349 行）。4 个独占键成对搬进模块 `res`（各 76 → 80 条）、7 个共享键进 `BrowseTextKey`、
  3 个复数键进 `BrowsePluralKey`。模块 +19 条测试、`:app` 新增 4 条接线钉子、四颗路径钉子改根。
  **改变了模块 ABI**；两个包 `aapt2` 都是 458 —— 见 §二 2.0.1 ㉝（一次提交，故 +1）。
- **457**：B6a —— 仓库概览页的只读内容搬进 `:feature-browse`（新文件 `OverviewContent.kt`）：页面 API 按规格 §4.2
  收敛为「数据 + 回调」（`OverviewView` + 可空 `OverviewActions` + `onOpenContributors` + `readme` / `avatar`
  两个插槽 + `listBottomPadding`），取数 / 首帧快照 / README 持有者留在 `:app`（768 → 约 346 行）；
  14 个独占键成对搬进模块 `res`（各 62 → 76 条）、4 个共享键进 `BrowseTextKey` + 壳映射；
  **模块第一次有复数读法**（`BrowsePluralKey` + `BrowseStrings.plural` + `browseTextPlural`）。
  **B6 由本会话按用户授权自行拆成 B6a–B6e**（B6b = 458 列表行卡 / 文件树 / 分页纯函数、B6c = 459 搜索页、
  B6d = 460 首页 / 常用仓库页、B6e = 461 文件查看器只读块），**B7 顺延到 462**。
  模块新增 2 条钉子、`:app` 新增 5 条（4 条接线 + 1 条复数键）。**改变了模块 ABI**；
  两个包 `aapt2` 都是 457 —— 见 §二 2.0.1 ㉜（一次提交，故 +1）。

- **456**：B5c —— 两个目标页的**独占**字符串搬进 `:feature-browse` 的 `res`（`values` / `values-en` 各 62 条，
  `:app` 的两份同步删掉）：107 个 key 重新审过，62 独占 / 45 共享；键分成两族（`BrowseTextKey` 共享、壳映射；
  `BrowseOwnedKey` 独占、模块读自己的 `R`），`BrowseText.key` 的类型变宽为 `BrowseKey`；模块读文案的唯一入口
  收成 `browseText(key, …)` / `browseText(text)`（按族分派），`LocalBrowseStrings` 三个重载只剩「带参数」那一个；
  壳侧删掉没有调用方的 `CommentItem.badgeRes` / `BrowseText.resolve` ×2 / `BrowseText.res`。
  模块新增 2 条钉子（`:feature-browse` 129 / 0 / 0）、`:app` 新增 2 条（1669 / 0 / 1）。**改变了模块 ABI**；
  两个包 `aapt2` 都是 456 —— 见 §二 2.0.1 ㉛（一次提交，故 +1）。

- **455**：B5b —— PR / 提交详情只读内容搬进 `:feature-browse`（新文件 `PullCommitDetailContent.kt` 673 行）：
  页面 API 按规格 §4.2 收敛为「数据 + 回调」（`PullDetailView` / `CommitDetailView` + 可空 `PullDetailActions` +
  描述正文富文本插槽），四路取数 / 两个分页请求 / 合并子页 / 合并后的强制回源 / 本地仓库探测留在 `:app`
  （`RepositoryDetailScreens.kt` 803 → 404 行）；**四个共用件的归属**：`ListPagingFooter` 进模块（四个分页纯函数留
  `:app`，整文件留 B6）、`DiffLineRow` + `parseUnifiedDiff` 整文件进模块、`stateColor` 函数级拆进模块、
  `Modifier.iconTap` 进 `:ui-kit`；`BrowseTextKey` +19、壳映射补齐；删掉没有调用方的 `pullMergeHintRes` /
  `pullLocalResolveHintRes`；`res` 不搬（留给 B5c）。`BranchDiffTest` 15 条随代码搬进模块、模块新增 6 条纯函数、
  `:app` 新增 4 条接线钉子（`:app` 1667 / 0 / 1、`:feature-browse` 127 / 0 / 0）。**改变了模块 ABI**；
  两个包 `aapt2` 都是 455 —— 见 §二 2.0.1 ㉚（一次提交，故 +1）。

- **454**：B5a —— Issue 详情的只读内容搬进 `:feature-browse`（新文件 `IssueDetailContent.kt`）：
  页面 API 按规格 §4.2 收敛为「数据 + 回调」（`IssueDetailView` + 可空 `IssueDetailActions` +
  主帖富文本 / 吸底输入器两个插槽），取数（缓存 / 引擎 / 本地反应登记表）与 6 个写端点留在 `:app`；
  **不为 §4.1 的四组接口落实现**（至今零调用方）；`BrowseTextKey` +32、`BrowseStrings` +2 个重载、
  壳映射补齐；`res` 不搬（留给 B5c）；删掉死代码 `CommentShell`。模块新增 10 条纯函数测试、
  `:app` 新增 4 条接线钉子（`:app` 1678 / 0 / 1、`:feature-browse` 106 / 0 / 0）。**改变了模块 ABI**；
  两个包 `aapt2` 都是 454 —— 见 §二 2.0.1 ㉙（一次提交，故 +1）。

- **453**：B4c2 —— `Theme.kt`（240 → 263）/ `ThemeMode` / `ThemeRuntime`（41 → 77）搬进 `:ui-kit`（包名不变），
  `Typography.withFamily` 函数级拆出到 `theme/TypographyFamily.kt`；`ThemeMode` 不再带 `labelRes`
  （壳侧扩展属性映射）、档位落盘改注入接口 `ThemeSettings`（壳 `AppThemeSettings`，键 `ui.theme.mode` 不变）、
  原生树字体家族改注入接口 `ThemeFonts`（壳 `AppThemeFonts` = `FontRuntime.pick` + `composeFamily`）；
  `LocalBrowseStrings` 的 provide 从 `BranchbaseTheme` 挑到 `MainActivity` 的根（`:ui-kit` 不能反过来依赖
  `:feature-browse`）；`MainActivity` 先装两个实现再 `init`；纯函数测试随代码进模块（`:ui-kit` 12）、
  `:app` 新增 `ThemeWiringTest` 9 条（`:app` 1674 / 0 / 1）。**改变了模块 ABI**；两个包 `aapt2` 都是 453 ——
  见 §二 2.0.1 ㉘（一次提交，故 +1）。

- **452**：B4c1 —— 读设置的 3 个组件（`FloatingCard` / `CardSegments` / `CardDrawer`）与 `Motion.kt` /
  `MotionLevel.kt` 搬进 `:ui-kit`（5 文件 / 1,216 行，包名不变）；`rememberImeVisible` 函数级拆出到
  `navigation/ImeVisibility.kt`；枚举不再带 `labelRes`（壳侧扩展映射）、档位落盘改注入接口 `MotionSettings`
  （壳 `AppMotionSettings`）；纯函数测试随代码进模块（`:ui-kit` 7）、接线钉子留 `:app` 并改名
  `MotionLevelWiringTest`（`:app` 1669 / 0 / 1）。**改变了模块 ABI**；两个包 `aapt2` 都是 452 ——
  见 §二 2.0.1 ㉗。**跳号说明**：450 原留给本单，但并发会话的 451（版本规则重梳）先落地，
  版本码只涨不退 → 本单取 452，**450 空号**。

- **451**：版本号规则重梳 + 历史归档 + 七份领域 skill —— `VERSION-NOTES.md` 9,654 → 约 1,000 行（规则收进 §一：
  三个号谁手写 / 一次提交五件事 / `versionName` 三问口径 / `versionCode` 只涨不退且不与 commit 数对齐 /
  提交契约含 `EN:` 行 / 发版与归档）；2.0.0 条目、1.4.100–1.0.22 条目与 versionCode 423–129 流水
  **逐字**搬进 `docs/archive/`（已 diff 校验）；新增 `.agents/skills/` 七份领域 skill（随仓库入库）+
  `AGENTS.md` 指针表；修 12 处指向已归档条目的引用；无 Kotlin / Rust 源码变化（两个 `.kt` 只改注释）、
  不改构建输入。**450 由并发会话的 B4c1 占用，本单取 451** —— 见 §二 2.0.1 ㉖（一次提交，故 +1）。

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

---

## 四、归档索引（查旧版本）

2026-12-05 起**本文只留规则 + 当前版本**；每发一版，把上一版的条目与它的 versionCode 流水挪进
`docs/archive/`（只搬不改，正文逐字保留）。

| 找什么 | 在哪 |
|---|---|
| 2.3.1（当前） | 本文 §二（条目）· §三（647） |
| 2.3.0 | 本文 §二（条目）· §三（645） |
| 2.2.1–2.2.8（beta 线，未发正式版） | 本文 §二（条目）· §三（642 → 592） |
| 2.2.0 | 本文 §二（条目）· §三（591 → 588） |
| 2.1.6（beta 线，未发正式版） | 本文 §二（条目）· §三（587 → 552） |
| 2.1.5 | 本文 §二（条目）· §三（551 → 522） |
| 2.1.4 | 本文 §二（条目）· §三（521） |
| 2.1.3 | 本文 §二（条目）· §三（520） |
| 2.1.2（beta 线，未发正式版） | 本文 §二（条目）· §三（519 → 499） |
| 2.1.0（历史，未归档） | 本文 §二（条目）· §三（498 → 497） |
| 2.0.2（历史，未归档） | 本文 §二（条目）· §三（496 → 469） |
| 2.0.1（历史，未归档） | 本文 §二（条目）· §三（468 → 424） |
| 2.0.0 条目（versionCode 129–423 的主体） | [`docs/archive/VERSION-NOTES-2.0.0.md`](../archive/VERSION-NOTES-2.0.0.md) |
| 1.4.100 → 1.0.22 条目 | [`docs/archive/VERSION-NOTES-1.x.md`](../archive/VERSION-NOTES-1.x.md) |
| versionCode 423 → 129 流水 | [`docs/archive/VERSION-CODE-423-129.md`](../archive/VERSION-CODE-423-129.md) |
| `version.properties` 里的逐版注记 540 → 451（2026-12-14 搬出） | [`docs/archive/VERSION-CODE-540-451.md`](../archive/VERSION-CODE-540-451.md) |
| 129 之前（没有逐条留存） | `git log -p version.properties` |
| 归档目录说明 | [`docs/archive/README.md`](../archive/README.md) |

**引用旧版本时怎么写**：注释 / 文档要指某个旧版本条目时，写归档文件的仓库相对路径 + 版本号，例如
「`docs/archive/VERSION-NOTES-1.x.md` 的 `### 1.0.76`」；不要写「`VERSION-NOTES.md` 1.0.76」——
条目已不在那里，后来的人 grep 不到。条目标题与条目内编号（①②③）在归档里原样保留。

---

> **相关文档**：规则速查 [`.agents/skills/branchbase-version-bump/SKILL.md`](../../.agents/skills/branchbase-version-bump/SKILL.md) ·
> [`BUILD-NOTES.md`](BUILD-NOTES.md) §二（版本号体系 / 标准版本号 / APK 命名）·
> §八（发布页双语与 `EN:` 门禁）· §十（变体注册表）·
> [`PLAN.md`](../../PLAN.md) §三（提交规矩）· 归档 [`docs/archive/`](../archive/README.md) ·
> 收敛前的原始注释：`git log -p version.properties`。
