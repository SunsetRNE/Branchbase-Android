# issue #2 / #3 / #4 核验记录（2026-11-30）

> 过程材料（供后续 Agent 接手，**不是**结论文件）。三份 issue 由外部提交，均指向
> `8073150`（390 beta）。本文件是**逐条对源码复核**的记录：哪条成立、哪条机理不准、
> 哪条已在 391/392/393 修掉。
>
> - 核验基线：`8073150`（报告所指）→ `2daf5ab`（393，核验时 HEAD）
> - 三份报告的基线已落后 3 个版本；`8073150..2daf5ab` 只动了 4 个业务文件
>   （`NavigationShell.kt`、`PageTransitions.kt`、`SpringCover.kt`、`NotificationScreen.kt`）
>   + 动效/文档，所以绝大多数行号仍精确，个别文件零漂移。
> - 方法：逐条 `file:line` 对照源码 + 调用链 + 全仓 grep；libgit2 语义用仓库自带
>   vendored 1.7.2 编 C 程序实测；org.json 语义对 AOSP 源码；Compose 命中测试对
>   `androidx.compose.ui` 1.10.2 字节码。**未**跑构建、**未**做真机复现。
> - 统计：**70 条可核验断言**（#2 38 / #3 19 / #4 13，另 #4 P2 三条未展开）。
>   完全成立 51 条（73%），部分成立/机理偏差 17 条（24%），不成立 1 条，
>   已被 391 修掉 1 条。

---

## 一、issue #2（写操作假报错 / 多账号 / 本地 Git / 必崩）

### P0-1 `RustBridge.err()` 误判成功为失败 —— **成立，且比报告更严重**

| 项 | 结论 |
|---|---|
| `err()` 实现 | 成立。`RustBridge.kt:1339-1340` `if (r.isBlank()) null else r.removePrefix("ERROR:").take(160)` |
| Rust 侧成功返回非空 | 成立。`jni.rs:45-49` 成功原样返回响应体；`client.rs:184-201/282-321` 成功 `Ok(text)` |
| 12 处调用 | 逐一核对：**11 处真误判**；674 为条件性（星标空体 204 无影响、REST Watch 订阅 200 JSON 必误判）；775/791/1436/1548/1656/1692 等 DELETE/派发成功是 204 空体，无影响 |
| 已有正确实现 | **成立，且报告未指出**：`RustBridge.kt:25-26` `engineErrorOrNull()` 就是正确口径（300 字符），并有 `GitErrorConventionTest` 钉住「不是 ERROR 开头按成功处理」。`err()` 是绕开该约定的私有副本 |
| 后果 | 评论后不清草稿 → 重发产生重复评论；「关闭并评论」评论与关闭都成功、界面全报失败 |

补充偏差：`updateIssue`（调用点 1591）在 `app/src/main` 无调用者，该处误判目前是死代码。

### P0-2 多账号脑裂 & 删号复活 —— **成立，且比报告更彻底**

- 报告说「全都停在 A」，实际是**一半已切到 B、一半还是 A**：`switchTo` 后
  `AccountStore.current` 立刻是 B，被下载器凭据、TaskStore、`LocalRepos.dirOf`、
  头像预热读取；而页面 token 全部来自 `LoginState.LoggedIn` 的 A。
- `recreate()` 只重建 Composition（`AccountsScreen.kt:299-303`），`LoginViewModel`
  是 Activity 级无 key ViewModel（`LoginFlow.kt:35`），`init` 不再跑。
- 另有一条**能当场生效**的换号路径：`addAccount()` 直接置 `LoggedIn(新会话)`；
  抽屉「切换」缺的是走状态机，不是缺能力。
- 删当前账号不登出，同进程仍持有被删 token；冷启 `persistAccount` 会把账号写回
  且 `makeCurrent` 默认 true，覆盖 `remove()` 的回落意图。
- `NotifSnapshot.clear()` 存在（`NotifSnapshot.kt:119-122`）但全仓 0 调用；
  PageCache 落盘，**跨冷启也会串号**（报告未区分进程内存与落盘）。

### P0-3 本地 Git —— 7 条中 6 条成立、1 条部分

| 子条 | 判定 | 关键更正 |
|---|---|---|
| `pull_repo` 覆盖未提交改动 | 成立 | **实测**：force 是「整棵工作树回到 HEAD」，连上游没碰的脏文件也被回滚；`worktree_dirty` 全仓只在 `merge_branch:1733` 用过一次 |
| 只把 force 改 safe 不够 | — | **实测**：当前顺序（先移 ref 再 checkout）下 safe 返回 0 → 变成「假成功 + 目录树与 HEAD 不一致」，更糟。真正的护栏是 dirty 预检 + `merge_branch:1772-1785` 的「先 checkout_tree 再改 ref」顺序 |
| push 被拒仍报成功 | 成立 | **实测**：不注册 `push_update_reference` 时服务端 `pre-receive` 拒收，`git_remote_push` 返回 0；普通 non-fast-forward 反而会报错（libgit2 前置检查） |
| 补 `map_push_error` 就够了 | **不成立** | 两个入口都缺回调，且 `map_push_error` 只匹配 `non-fast-forward`，libgit2 实际吐 `non-fastforwardable`；`ERROR:NFF` 在 push 路径基本不出现 |
| 「撤销提交并丢弃」清空全部未推送 | 成立 | 确认页只披露最新一条，`reset --hard origin/<branch>` 丢掉 HEAD..origin 全部（上限 50 条）；`hardBlock` 不校验「未推送数 == 1」 |
| `getString(…,"") ?: "Branchbase"` | 成立（机理更正） | 用的是 `SharedPreferences.getString`（可 null），死代码来源是 `defValue=""`；空名 → `Signature::now` 失败（实测 `Signature cannot have an empty name or email`），**可见失败**而非静默 |
| 目录缺 owner | 成立 | 不丢数据（`prepare_clone_target` 拒非空目录），但上游 + fork 无法共存，且 picker 按 name 判「已在本地」，fork 被误标 |
| 跨 Fork 默认删基础仓分支 | 成立 | 多数情况 base 仓 404 → `partial=true`（诚实）；仅当 base 仓存在同名非默认分支时才真删；fork 的 head 分支永远删不掉 |
| 合并中止自取消 / Preparse 卡死 | **部分** | 中止与 `flow.running` 无 try/finally 成立；预解析不「卡死」——`runCatching` 吞取消落成 `Failed` 并给重试，只有「cancel 早于首次派发」的窄竞态停在 `Loading`（该分支确实无重试） |
| amend 必败 | 成立 | **实测** `-15 current tip is not the first parent`；无单测覆盖 |
| 代理不生效 | 成立（更彻底） | 不是「没开 auto」，而是 libgit2 `lookup_proxy` 对 `GIT_PROXY_NONE` 直接 `return 0`，`[http] proxy` 永不被读；`GIT_CONFIG_GLOBAL` 本身有效（`sslCAInfo` 那条路没事） |
| `set_var` 数据竞争 | 成立但严重度低 | 按 Rust 合约属 UB，无实证崩溃 |

### P0-4 必崩 / 开箱即坏 —— 14 个子项中 11 成立、3 部分

| 子项 | 判定 | 更正 |
|---|---|---|
| A `LocalDiffScreen` 多 hunk 重复 key | **部分** | 重复 key 100%；但需两个 hunk 头同处一次组合/测量窗口，「任意文件必崩」过强 |
| B UTF-8 截断 → SIGABRT | **部分** | 需多字节字符恰好跨 `idx+400`；实测 3 张真实 GitHub 页面都是 ASCII 边界。abort 成因是 `extern "system"` 非 unwind ABI（Cargo 无 `panic=abort`），这条判断正确 |
| C-1 代码搜索 404 | 成立 | `full_name` 直接当 `repo` |
| C-2 搜索 PR 全标「已合并」 | 成立 | org.json 对 JSON null 返回字符串 `"null"`（AOSP `JSONObject.NULL.toString()`），`isNotBlank()` 拦不住 |
| D 文件编辑器 6 小项 | 全部成立 | 写死 main / 漏 `?ref=` / 未回写 sha / feedback 30 写 0 读 / `.base` 未过滤 / 冲突「保留本地」死循环 |
| E MyMemory 开箱即坏 | 成立 | 客户端过度拦截：Rust 侧 MyMemory 分支只收 `(text, from, to)` |
| F 长 README 限流失效 | **部分** | 视口失效必现；`inflight` 卡死需回收瞬间有在途批次；空批分支正常页面不可达（JS 先挡空数组），「必崩」无依据 |
| G 工作流 ZIP 装不上 | 成立 | 全仓无 `<cache-path>`；异常被 `runCatching` 吞成「无法读取安装包」，非闪退；现用 `archive: false` 上传裸 APK，旧式 zip 才踩 |
| H SVG 全失败 | 成立 | Coil 2.7.0 不自动注册解码器 |
| I CI 日志折叠展不开 | 成立 | 用键集合表达折叠、用值表达状态，`false` 仍命中 |
| J 0 未读仍清全站 | 成立 | 请求在 `return` 前已 launch |

### P1（13 条）：10 成立、3 部分

- 成立：1 并发消耗一次性 refresh_token（GitHub App，8h AT / 一次性 RT；不会自动登出，
  最坏本进程用旧 AT + 账号页误报失效）、2 改资料不回写 session、4 伪造评论 id、
  5 缺分页（约 15 处，30 条硬顶）、6 PR 无 diff/评论、7 重跑错调 dispatch、
  10 图片缩放锚点、11 ANSI + 主线程搜索 + 落库上限、12 死按钮、13 `optString` "null"。
- 部分：3 README 错误态**刷新后可达**（应改「首次不可达」）；8 下载器（`.part` 撞名与
  私有库 404 确定，`startForeground` 不是死锁根因）；9 编辑器（反向 `setText` 只在
  `latestText` 落后时发生，非每次按键）。

---

## 二、issue #3（UX）

| 条 | 判定 | 说明 |
|---|---|---|
| P0-1 玻璃栏进 ⋮ 页点不回概览 | 成立 | 主因比报告更靠前：滑块 `currentSlot` 已是 0，`snapshotFlow{currentSlot}.drop(1)` 不发射，`onClick` 根本到不了守卫；不是整条栏锁死，槽位 1-4 仍可切 |
| P0-2 录制层重复挂 MoreBubbleHandle | 成立 | 成因是 `trailing` 被组合两次（两个 stateful 实例 ⇒ 两个 focusable Popup），不是「alpha 抢点击」；后者是另一条后果（按下反馈画进不可见层）。个人页同构 |
| P0-3 全仓 0 处 `imePadding` + 无 `adjustResize` | 成立 | 全仓 `imePadding`/`WindowInsets.ime` 0 处、`windowSoftInputMode` 0 处、targetSdk 35；23 个含输入框文件 / 63 处调用。`CardDrawer.kt` 本身只是容器，真实输入在调用方 |
| P0-4 转屏回首页 | **部分** | 缺的是 `orientation|screenSize|uiMode`（`configChanges` 有 `locale|layoutDirection`，是应用内语言刻意加的）；**应用内**切深色只重组不重建 |
| P0-5 动效 | 成立，**391 已修大部分** | 见下节 |
| P0-6 个人页 ⋯ 信息架构 | 部分 | 「零确认」成立（More 气泡登出不弹框、设置页那条弹）；「紧贴」已被分隔线与 danger 排序缓解；引用行号对不上 |
| P0-7a RunDetail 重跑不可达 | 成立 | 路由表顺序 + `onReRun` 只设 dispatchTarget 不清 runDetailPage |
| P0-7b 仓库设置嵌套 DecisionScreenShell | 成立 | 双顶栏 + 玻璃栏盖住确认键 + `ui/decision/` 零 `PageBackHandler`（系统返回直接踢掉整个仓库） |
| P1-1 玻璃栏无未读角标 | 成立 | `GlassBarItem` 无 count 字段 |
| P1-2 凭据横幅被遮死 | 成立 | 同 Box 后绘制；用户看不到「正在用独立凭据」 |
| P1-3 左滑撤销不恢复 | 成立 | 「全部/未读/参与」三个分类不回写 items/snapshot；DONE 分类例外（archive 仍存） |
| P1-4 传统底栏多悬浮边距 | 成立 | 真实 padding 在 183-193，不是 162-175 |
| P1-5 玻璃栏压 Git 抽屉 / 多选条挤 | 成立 | 硬编码 72dp vs 实际预留约 88dp；360dp 屏计数区 54dp |
| P1-6 待审/指派空搜索页 | 成立 | 只恢复类型/排序，queryState 恒空；无 PullToRefresh |
| P1-7 翻页错误清空结果 | 成立 | `searchError` 渲染分支在结果之前 |
| P1-8 iconTap 89 处 18-24dp | **不成立** | 「89」是 grep 把 30 行 import 算进去（真实 57 调用 / 32 文件）；Compose 1.10.2 对小目标自动扩到 48dp `minimumTouchTargetSize`；min-size 本来就在 `.size()` 之前，不存在「顺序失效」。真实剩余问题是视觉密度，不是 P1 触控缺陷 |
| P1-9 隐藏 Tab 透传触摸/焦点 | 成立 | 只跳过绘制，无 `pointerInput` 拦截、无 `clearAndSetSemantics` |
| P1-10 固定高度裁切 + 多语言 | **部分** | 写死高度、`AppLanguage` 读覆盖后 Locale、硬编码中文、`Color.White` 均成立；`ProfileEditScreen.kt:252` 不是固定高度+maxLines（只是字号/行高） |
| P1-11 二级路由返回断层 | **部分** | a 仓库 A→B 返回退到首页、b CommitMode→GitProxy 跳层成立；c `mergePreselect` 两入口都会显式覆盖，d `codePath` 被「换仓库必重建」掩盖，均无可复现影响 |

**391/392 已解决的 #3 条目**：运行时动效三档 + 系统 `ANIMATOR_DURATION_SCALE`（391）、
ζ 0.78/230 → 0.88/480、`HOLD_MS` 由解析解求、底栏进出改 graphicsLayer 不重排、
进出过渡双参对称、`PANEL_SPRING_ZETA` 0.40 → 0.72、连点打断加 `interruptedHere` 门控。
**仍未解决**：`GlassBar.kt:223` 与 `NavigationBar.kt:126-129`、`LiquidGlassDrag.kt:323-324`
几处动画未接 `MotionRuntime`；零 `touchSlop` 是**有意保留**（注释明说按下即形变），
只能算设计取舍。另注意注释与常量已脱节（多处仍写 ζ=0.40 / 过冲 25%）。

---

## 三、issue #4（性能）

| 条 | 判定 | 说明 |
|---|---|---|
| P0-1 Beta=debug / 无 R8 / 无 profile / 26MB 字体 | **部分** | (a) 成立：真机日志自报「debug 包：性能不代表正式版」；(b) 成立：两个 APK dex 各 10,660 个 icon 类；(d) 成立：字体 26,095,590 B，`compress_type=0`（stored）进所有渠道基础包；(c) **措辞错**：`profileinstaller:1.4.0` 经传递依赖在，依赖自带 profile 被合并 4,975 行，perfBeta 有 `baseline.prof`；准确说法是「无自建 baseline profile」 |
| P0-2 冷启动主线程串行链 | **部分** | 主线程同步点成立（`LogManager.init` 17ms / `ExitWatch` 27ms / `gitInitSsl` 19-29ms，`.so` 10.74MiB + CA 186KiB）；但 `MainActivity.kt:78-125` 是后台线程，真正主线程的是 126 行；`LoginViewModel` 网络在 IO。大头是「首次 prefs 整份 XML → JNI」344-613ms 段 |
| P0-3 prefs 塞大 JSON + 无 TTL 主线程解析 | 成立 | `HomeScreen` 缓存无 TTL，解析在 Main；`OwnerAvatarCache` 有 6h TTL（不属此问题）；`NotifArchive` 按原串记忆化 |
| P0-4 AvatarMemory 漏切 IO | 成立 | KDoc 称 IO，函数体无 `withContext(IO)`，两次 `decodeFile` 在主线程 `LaunchedEffect` |
| P0-5 ContributionWall 每帧 parse | **部分** | 确实在 draw lambda 里，但 `highlightDays == null`（默认）时首行就 return ⇒ **默认 0 次**；只在 7/30/365 筛选时每帧 210（可见列）～371（整墙）次 |
| P0-6 ProvideShimmer 整页包裹 | **部分** | 整页包裹成立（`ProfileScreen.kt:1789`），无限动画也不受「动效关闭」门控；但「60-120FPS 空转」过强：加载完无骨架块就不重绘，只剩动画时钟回调 |
| P0-7 FrameWatch 泄漏 | 成立 | 无 `removeOnFrameMetricsAvailableListener`/`unregisterDisplayListener`；Handler 在主 Looper；每帧 `DoubleArray(9)`（仅 enabled 时）。附带功能缺陷：旋转后新窗口永不监听，慢帧日志静默停摆 |
| P1-8 主线程 JSON/FUSE | **部分** | 草稿 `walkTopDown()` 组合期成立；Regex 是 15 个不是 16；Profile 事件解析**已**下移 `Dispatchers.Default` |
| P1-9 通知页重组风暴 | **部分** | (a) 成立：`now`/过滤/排序/折叠全在组合体现算；(b) 成立：分组塞单个 `item{Column}`；(c) **393 已修**（静止行不再画隐藏背景层） |
| P1-10 TabSwitcher 重组 + README 不暂停 | 成立 | 隐藏 Tab 每次宿主重组都跟着重组（只跳过绘制）；全仓无 `webView.onPause()`；`release()` 缺 `removeJavascriptInterface`/`removeView` |
| P1-11 绕过 ListCache TTL + 无 ETag | 成立 | 6 个 `PageResumeEffect` 先 `readStale` 再无条件下发；`core/src` 全目录 `etag|If-None-Match` 零命中，限流只做 403 文案 |
| P1-12 后台 1Hz / 每秒全屏重组 | 成立 | 1 秒计时器无 `repeatOnLifecycle`，`nowMs` 在根组合读；`HangWatch` 常驻 1Hz 探针无前后台判断；`TaskScreen` DB 在 IO，成本是 2 秒一次重组 |
| P1-13 staticCompositionLocalOf 第 2 帧全树重组 | 成立 | 值变一次 ⇒ Provider 下全树重组；读者只有 2 处，收益低代价高 |

**实测数据核对**：`877ms / 1474ms` 与真机日志逐 0.1ms 一致；「动态页 535-593ms」
**掐掉了上界**——四条实测是 610.9 / 592.6 / 537.8 / 535.1ms。且该日志通道栏为
「Debug（Beta）」，不能当正式版指标。

---

## 四、这些报告共同的病根（比单条 bug 更值得处理）

1. **同一约定有多个实现，测试只钉住一个**。`engineErrorOrNull` 正确且有单测，
   `err()` 另起一套且无测试 → 11 个写操作假报错。`optString` 的 `"null"` 也是手工约定：
   全仓已有 15+ 处 `takeIf { it != "null" }` 补丁，仍漏 6 处。
2. **状态没有单一真源，也没有集中的失效点**。账号（`AccountStore.current` vs
   `LoginState.LoggedIn`）、路由（`remember` vs `SavedStateHandle`）、缓存键
   （缺 account/owner 维度）。`NotifSnapshot.clear()` 写了却 0 调用 —— 有清除函数
   但没有调用者，是「失效路径」而不是「清除能力」缺失。
3. **把 libgit2 的 `Ok(())` 当业务成功**。push 缺 `push_update_reference`、pull 缺
   dirty 预检、`reset --hard` 范围与文案不符、amend 用错 API。仓库里已有正确样例
   （`merge_branch` 的「先 checkout_tree 再改 ref」）没被复用。
4. **UI 层零自动化验证**。`androidTest` 只有 1 个文件；所有「必崩/必坏」都是编译器
   和单测都管不到的类型：重复 key、FileProvider 根、SVG 解码器、折叠 map 语义、
   IME insets。
5. **性能基线不可信**。Beta 默认发 debug 包、无自建 baseline profile、全变体不开
   R8、10,660 个 icon 类、26MB 字体 stored 进基础包。在改这些之前，任何性能优化
   都无法验收；perfBeta 已经存在，但默认 Beta 渠道不用它。
6. **合成层与交互层混用**。玻璃栏录制层挂真实交互组件（双 Popup、alpha(0f) 仍命中），
   隐藏 Tab 只跳过绘制不屏蔽输入与语义 —— 都是「视觉隐藏 ≠ 交互隐藏」。

## 五、报告本身的问题（引用时要注意）

- 约 1/5 断言把「可能」写成「100% / 必崩 / 永久」：重复 key 需两 hunk 同窗口、
  UTF-8 需多字节跨边界、README 错误态刷新后可达、Preparse 会落 Failed 有重试、
  ProvideShimmer 不重绘、AccountChecks 的 CCE 被 catch（探针失效而非崩溃）。
- 1 条完全不成立：#3 P1-8（`iconTap`）。
- 已过时：#3 P0-5 大部分已被 391 修；#4 P1-9(c) 已被 393 修。
- 少量行号对不上：#3 P0-6（404-411/530）、#3 P1-4（162-175）、#3 P1-9（375-388/663-675）。
- 三份报告都基于 390，而 main 已到 393 —— 接手时**先重新对基线**，不要照抄「未修」。

## 六、建议处理顺序

| 批次 | 内容 | 理由 |
|---|---|---|
| 1 | #2 P0-1 一行修 + 删 `err()` + 把约定钉子扩到所有 wrapper | 改动最小、收益最大（11 个写操作） |
| 2 | #2 P0-3 的 pull dirty 预检 / reset 范围 / push 回调 / amend | 会**静默毁掉用户未提交工作**，且已有正确样例可抄 |
| 3 | #2 P0-2 账号状态机 + 删号清 session | 换号后一半 B 一半 A，用户不可预期 |
| 4 | #2 P0-4 的 C-1/C-2/D/H/G/I/J | 必现的功能性坏点，多数是几行改动 |
| 5 | #4 P0-1 构建基线（Beta 用 perfBeta、R8、自建 profile、字体按需） | 决定后续所有性能结论是否可信 |
| 6 | #3 P0-3 IME insets、P0-4 路由进 ViewModel、P0-1/P0-7 玻璃栏与嵌套页 | 阻断日常输入与导航 |

P2 类（#4 的索引/上限/重复 `.clip()`）留到最后，先不动。

---

## 七、基线对齐（2026-12-01）

三份 issue 都写着「测试版本 `v2.0.0-20261130-0842-8073150-Beta`」，即 390。
对齐后的参考点是 **beta 包 `v2.0.0-20261130-2038-2daf5ab-beta`**（versionCode 393，
commit `2daf5ab`），理由：它是**已发布的 Pre-release**，报告者能直接装上复验；
正式版仍是 `v2.0.0`（381）。所以本文件所有「已修」都可以在 393 beta 上验，不存在
「已修但拿不到」的条目。

### 钉死基线的证据

| 项 | 值 |
|---|---|
| `origin/main` | `2daf5ab` — 与核验时 HEAD 同一提交（`git rev-list --count HEAD..origin/main` = 0） |
| 393 beta | 已发布 Pre-release `v2.0.0-20261130-2038-2daf5ab-beta`（2026-11-30T12:45Z） |
| 开放 PR / 在途修复 | 无（`gh pr list --state open` 为空） |
| `8073150..393` 业务文件改动 | **仅 12 个**：`MainActivity.kt`、`NavigationShell.kt`、`PageTransitions.kt`、`PredictiveBack.kt`(新增)、`SpringCover.kt`、`Backdrop.kt`、`LiquidGlassDrag.kt`、`NotificationScreen.kt`、`SettingsKeys.kt`、`ThemeScreen.kt`、`Motion.kt`、`MotionLevel.kt`(新增) — 821+/137-，全部落在导航/通知/设置/主题 |
| 报告涉及的关键修复点是否被顺手改过 | **全部 0 次**：`imePadding`、`adjustResize`、`windowSoftInputMode`、`push_update_reference`、`engineErrorOrNull`、`err(`、`SvgDecoder`、`cache-path`、`isNull`、`snapshotFlow` 在 diff 里均无增删 |

结论：**70 条判定的「未修」在 393 上原样成立**，无障碍地不重做核验。

### 393 上的三处「已修」（都能在这个 beta 包上复验）

| 条目 | 修于 | 说明 |
|---|---|---|
| #3 P0-5 动效缺开关 / 过冲 / 连点闪屏 | `19dd7bf`(391) | 三档运行时开关 + 系统动画倍率、ζ 0.78→0.88、`HOLD_MS` 改解析解、栏进出不重排、过渡双参对称、`PANEL_ZETA` 0.40→0.72、连点加 `interruptedHere` 门控 |
| #3 P0-5 残留 | — | `GlassBar.kt:223`、`NavigationBar.kt:126-129`、`LiquidGlassDrag.kt:323-324` 仍未接 `MotionRuntime`；零 `touchSlop` 为有意保留 |
| #4 P1-9(c) 通知静止行画隐藏背景层 | `2daf5ab`(393) | `SwipeToDismissBox` 改按 `dismissDirection != Settled` 收束 |

### 393 现状计数（可直接用于排期）

| issue | 断言 | 仍存在 | 已修 | 判不成立 |
|---|---|---|---|---|
| #2 | 38 | **38** | 0 | 0 |
| #3 | 19 | 17 | 1（P0-5） | 1（P1-8 iconTap） |
| #4 | 13 | 12（其中 6 条部分） | 1（P1-9c） | 0 |
| 合计 | 70 | **67** | 2 | 1 |

说明：#2 一条都还没修；#3 唯一修掉的是动效那一大条；#4 只被 393 顺手修掉一个子项。
所以「基线过时」对**排期**影响很小（只影响 2 条），对**复验**影响是必须换安装包。

### 对外落地（2026-12-01）

三个 issue 均已认领给 `SunsetRNE`，并各贴一条基线对齐说明：

- #2 → https://github.com/SunsetRNE/Branchbase-Android/issues/2#issuecomment-7294116242
- #3 → https://github.com/SunsetRNE/Branchbase-Android/issues/3#issuecomment-7294117667
- #4 → https://github.com/SunsetRNE/Branchbase-Android/issues/4#issuecomment-7294118944

评论只陈述「参考点已换成 393 beta / 哪几条已修 / 哪条不成立 / 哪些不要照报告改」，
不含任何修复承诺。

---

## 八、落地进度（2026-12-01）

| 批次 | 内容 | 提交 | 状态 |
|---|---|---|---|
| 1 | #2 P0-1 错误归一化收口：删 `err()`，18 个调用点 + 5 处内联判定统一走 `engineErrorOrNull`，截断回到 300 | `e5b2021`（394） | 已推送 |
| 2 | #2 P0-3：拉取改「先 safe 检出再移 ref」、撤销改 `HEAD~1`、`amend` 用 `Commit::amend`、push 补 `push_update_reference` 并重取 remote | `a07fbea`（395） | 已推送，**需 CI 重建 `.so` 后真机验收** |

第二批改了 Rust，`.so` 由 CI 的 `tools/build/build-core.sh --mode=ci`（cargo-ndk，x86_64）重建。
本机没有 NDK 也没有 clang，本地 `assembleDebug` 打出的包仍是 `11-23` 的旧 `.so`，
点「撤销并丢弃改动」会 `UnsatisfiedLinkError` —— 所以第二批不能靠本地包验收。

### 还没动的

- **#2**：P0-2（多账号脑裂 / 删号复活）、P0-3 剩下的代理与 `set_var`、P0-4 的 11 个必坏点、P1 13 条。
- **#3**：P0-1/2/3/4/6/7（玻璃栏锁死、双 Popup、IME、路由保存、信息架构、嵌套页）。
- **#4**：P0-1（构建基线，建议先于其余性能项）、P0-2 起各条。

### 验收提示

- 第一批：创建一个 issue 评论、关一个 issue、建一个分支 —— 都不该再弹 JSON 报错。
- 第二批：本地改一个文件（上游不动它）后拉取，改动应保留；撤销页「丢弃改动」只该退一个提交。
