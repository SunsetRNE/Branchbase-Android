# 功能规格（用户可见行为与判定）

> **这份文档是什么**：根 `README.md`「🚀 功能特性」一节的**正文迁出与补全**（2026-09 拆分）——
> 那里只留一行一条的「功能一览」，**判定规则、边界、为什么这么定**都收在这里。
>
> **分工**：模块内部的装配与取舍见 [`modules-design.md`](modules-design.md)；界面的配色与动效见
> [`ui-design.md`](ui-design.md)；页面重绘见 [`screens-design.md`](screens-design.md)；设置项见
> [`settings-design.md`](settings-design.md)；本地 Git 能力见 [`local-git-engine-design.md`](local-git-engine-design.md)；
> 决策页面见 [`decision-pages-design.md`](decision-pages-design.md)；返回键见 [`NAVIGATION-NOTES.md`](NAVIGATION-NOTES.md)。
> **本文不重复它们的正文，只写「用户看到什么」这一层。**

---

## 1. 登录与账号

| 方式 | 怎么走 | 边界 |
|---|---|---|
| **OAuth 授权登录** | GitHub **Device Flow**（`POST /login/device/code` → 网页输入 8 位设备码 → 后台轮询）；只需要公开的 `client_id` | 安装包里**没有也不该有** `client_secret`；自己出包要启用自己 OAuth App 的 Device Flow |
| **访问密钥（PAT）** | `GET /user` **先校验再落库**（无效 / 权限不足挡在登录前）；支持一键跳网页端并**预填所需权限** | 登录时无需数字口令；账号管理里标记为「PAT 令牌」 |

- **新设备首次登录**要过一次验证：开了双重验证是 6 位口令（或 GitHub Mobile 确认）；
  没开则走**设备验证**（验证码发邮箱；装了 GitHub Mobile 会收到两位数口令在手机上确认）。
  两种都**只在新设备首次登录**出现。
- **权限清单是契约**：密钥页预填的权限必须与 OAuth 申请的 scopes 一致（`ui/auth/KeyLogin.kt:19`，钉子 `KeyLoginTest`）。
- **会话 JSON 的字段名也是契约**：必须与 `sessionInfo()` / `AccountStore.accessTokenOf()` 对得上（`ui/auth/KeyLogin.kt:38`）；
  换字段名 = 全员掉线。会话 / 账号表 / Cookie / 仓库凭据 / 翻译 Key / 代理密码统一走
  `core/CredentialVault.kt`（AndroidKeyStore AES-GCM），不再明文落 `branchbase.xml`。
- **OAuth 没有回调深链**：Device Flow 的授权在浏览器里完成、结果由 App 后台轮询，
  因此 `MainActivity` 不再注册 `branchbase://oauth/callback`，也不再接收授权码。
  流程事务（设备码 / TTL / 单次消费 / 意图）收在 `ui/auth/OAuthStateMachine.kt`，
  钉子 `OAuthStateMachineTest`。
  > 2.0.0 / versionCode 397 之前走的是「授权码 + PKCE + 深链回调」；GitHub 的 token 端点
  > 即使在 S256 PKCE 下仍要求 `client_secret`（官方文档 step 2 参数表），而这个 secret
  > 一旦编进 APK 就等于公开 —— 所以改成 Device Flow，不再携带 secret。
- 两种登录方式在欢迎页各有一个入口，点进去各有一页**带渲染动画的流程要点介绍**
  （授权登录：数字口令格依次点亮；密钥登录：权限清单逐个打勾 + 「无需口令验证」卖点呼吸高亮）。

**登录链路的「等结果」与「没成」也都要有出口（1.2.5）**：

| 时刻 | 用户看到 | 可点的东西 |
|---|---|---|
| 发起授权（申请设备码） | 按钮变成「正在打开授权页…」，不可再点 | —— |
| 等待授权（浏览器输入设备码） | 应用图标 + 8 位设备码 + 转圈 + 「在 GitHub 输入此设备码」 | **复制设备码**（点码卡）、**重新打开授权页**（浏览器被回收 / 没弹出来）、**返回上一页**（放弃本轮，停轮询、清设备码） |
| 轮询到令牌 | 「正在校验授权…」，无按钮（自动完成） | —— |
| 失败 | 失败页：标题 + 失败原因 + 「怎么重试」的说明 | **重试**（重新发起一轮设备流）、**返回**（换一种登录方式） |
| 成功 | 未配置过提交模式时先进引导页，确定 / 跳过之后进主界面 | 两段之间是淡化过渡（不再硬切） |

- **失败不会把用户扔回欢迎页**：失败步骤进 `LoginState.Error.failedAt`（`LoginFailStep`，必填），
  「重试」= **重新发起一轮设备流**（新设备码）—— 旧设备码要么过期、要么已被成功消费，
  复用它必然失败。
- **不自动判定「用户取消了授权」**：切回前台不等于没授权（用户可能只是切出去看一眼）；
  真正的过期由 `OAuthStateMachine` 的 10 分钟 TTL 收口，界面给「设备码已过期」。
- **连点「开始授权登录」不会申请两个设备码**：挂起态与按钮可用性一起变（`oauthBusy`）。

### 同一账号的两种登录方式**可以共存**（1.0.78 修）

账号身份 = **host + login + 登录方式**（`AccountStore.indexOfSameIdentity`，纯函数有单测）。
所以「已经用 OAuth 登录过，再用密钥登录同一个账号」会**新增一条记录**，而不是覆盖旧的那条：

| | 旧行为（≤1.0.76） | 现在 |
|---|---|---|
| 匹配键 | `login + host` | `login + host + **auth**` |
| 用户看到 | 账号列表里 OAuth 那条消失，只剩「PAT 令牌」 | 两条独立记录，各自带方式徽标（`OAuth 授权` / `PAT 令牌`） |
| 旧凭据 | 被静默丢弃，**且不可逆** —— 下次覆盖会把新的那条也换掉 | 保留，可在账号页切换或单独删除 |
| 本地数据 | —— | 不受影响：仓库与任务按 **login** 隔离（`repos/{login}/…`），两条指向同一份 |

两条兜底规则（都是为「不让用户的凭据被静默丢掉」服务的）：

- **老记录（`auth` 缺失 → `UNKNOWN`）是通配，但精确优先**：先找同 host + 同 login + 同 auth 的
  精确匹配，找不到才退回 UNKNOWN 那条并就地升级 auth。否则老记录只要排在前面，就会抢走本该
  命中具体方式那条的机会；
- **登录不再重置检查结果**：`AccountStore.add` 原来每次都把 `lastCheck = 0 / status = UNKNOWN`
  写死，于是启动时那次账号检查（`MainActivity` 后台线程写同一个 store）**到设置页就被当成
  「没查过」**，必然重探一遍 —— 用户看到的就是「老是报失效」+「设置页还要再查一次」。
  现在保留原有 `lastCheck` / `status`，重探时机只由 `AccountChecks.isStale`（5 分钟窗口）决定。

> 删除确认框会点名是**哪一种**登录方式，并在同一账号还有其它记录时说明「这次只删这一条」。

### 「添加账号」是**子流程**，不是登出（1.0.79 修）

账号页的「添加账号」原先直接接 `onLogout` —— 点一下等于把自己登出：
`LoginViewModel.logout()` 删掉全局 `session` 键、状态回欢迎页。两个后果用户都撞上了：

| 后果 | 为什么 |
|---|---|
| **回不去账号页** | 欢迎页刻意不拦截返回键（未登录时是「再按一次退出 App」），所以从账号页进来的人既回不到列表，按返回还可能直接退出应用 |
| **凭据被误删** | 只想再登一个号，当前账号的 `session` 却已被清掉 |

现在走 `AddAccountFlow`（进程内瞬时标记，与 `ThemeRuntime` / `NotifSnapshot` 同一模式）：
账号页 `begin()` → 登录界面接管整屏（`LoginFlow` 把 `LoggedIn` 那一格换成欢迎页，
因此主界面根本不组合）→ 登录成功或用户返回时 `finish()`。

两条收尾路径（外加一条兜底过期）：

1. 登录成功（`LaunchedEffect` 观察到 `LoginState.LoggedIn`）；
2. 在欢迎页按返回（`PageBackHandler`，仅新增流程中启用）→ 回账号列表；
3. **兜底过期**：进了流程又中途离开（切 Tab / 返回设置）会留下标记，账号页**进入时**
   调 `dropIfStale()` 丢掉超过 2 分钟的残留。

> ⚠️ **整屏接管会销毁主界面子树，返回落点要寄存。** 新增登录页接管时 `MainScreen` 被销毁，
> `selected` / `showProfile` / `subPage` 全部回初始值 —— 用户从「设置 → 账号管理」进去、
> 返回却落在个人页主页。落点寄存在 `MainNavMemory`（进程内，不受销毁影响），
> `MainScreen` 返回时**消费一次**恢复（读走就清空，否则下次启动会被拽回旧页面）。
> 注意 `rememberSaveable` **救不了**这种情形：值存在所在那层的 `SaveableStateRegistry`，
> 那层销毁注册表就注销了 —— 它保的是「保活的兄弟页之间切换」，不是「整棵子树被换掉」。

> ⚠️ **页面切换一律交给登录状态机（`LoginState.AddAccountWelcome`），不要在根布局里做条件替换整屏。**
> 1.0.79–1.0.82 连栽四次，形式各不相同但根因同一个：**都在假设「某个状态变了，根布局就会按我
> 想的方式重渲染」**。三种形式分别败于 `onDispose` 自取消、`AnimatedContent` 的 contentKey
> 不变、旁路状态没被订阅。现在状态一变 `PageSwitcher` 必然换页 —— 那是本文件里唯一一处被
> 反复验证过的换页机制，不需要对组合行为做任何假设。
>
> ⚠️ **（历史）根布局曾必须收集 `LoginViewModel.addingAccount`**，而不要直接读 `AddAccountFlow` 的 Compose 状态。
> 1.0.81 的真机日志证明了这一点：标记确实置上了（`新增流程标记 = true`），但根布局
> **一次都没重组**（它那条诊断从未重放）。而根布局对 `LoginState` 的变化是确定会重组的，
> 所以把同一事实经 `LoginViewModel` 的 StateFlow 转发一次 —— 真源仍只有 `AddAccountFlow`
> 一处，是换通道而不是双写。`AddAccountFlowTest` 有两条**源码级**断言钉住它。

> ⚠️ **不要在账号页的 `onDispose` 里清这个标记**。第一版正是这么写的，结果
> 「添加账号」**完全没反应**：`begin()` 置位后根布局不再组合主界面（这是刻意的，
> 否则账号页与登录界面叠两层），主界面一撤账号页立刻 dispose → `onDispose` 马上
> `finish()` → 标记被清 → 又渲染主界面。**那个清理的对象恰恰是它自己触发的**。
> 这个坑写在 `AddAccountFlow.begin` 的注释里，不要在重构时“顺手加回一个 DisposableEffect”。

配套的「谁该成为当前账号」规则收在 `AccountStore.planUpsert`（纯函数有单测）：

- **首登态**（`makeCurrent = true`）→ 登完成为当前账号，进主界面；
- **刷新态**（账号页新增，`makeCurrent = false`）→ 新号**不夺**当前账号，用户还在原来那个号上；
- 两种情形下，若命中的是**当前那条记录**，一律不切换 —— 否则「只是重新授权一下」会被切走。

**登录方式由用户主动选，不做自动择优**（产品决定）：账号页每条记录一行、各带方式徽标，
点「切换」即把那条记录的凭据同步到全局 `session` 键并重建 Activity —— 全 App 随即改用该凭据。
不实现「两种方式自动挑一个」（例如优先 OAuth、失败回落 PAT）：那会让「当前用的是什么身份」
变得不可预期，而提交 / 开 PR 这类写操作的身份必须一眼可辨。

## 2. 个人主页

- 概览 / 仓库 / 动态三栏 + 气泡导航；软件包 / 项目 / 设置子页（星标不再是子页：并进主界面「仓库」Tab 的来源切换槽）。
- **动态页的 payload 映射是外部契约**：`GET /users/{login}/events/public` 的字段解释与官方文档**不完全一致**，
  实测为准（`ui/profile/ProfileScreen.kt:602`，钉子 `ActivityFeedTest`；踩坑记录见 `docs/archive/VERSION-NOTES-1.x.md` 的 1.0.65 条目）。
- 贡献日历的区间计算收在纯函数里（`ContributionRangeTest`）。
- `/user/events` 这个端点**不存在**（404）—— 动态页必须走 `/users/{login}/events/public`。

## 3. 仓库浏览

列表 / 详情 / README 渲染 / 语言统计 / 贡献者 / 分支同步（**服务端合并**，入口收在 `⋮` 气泡，见
`docs/specs/prototypes/` 与 `screens-design.md`）。

- **代码页文件树的排序对齐 GitHub 网页版**（2026-09-26 用户拍板）：**文件夹优先、文件其次**；
  同类型内 **`.` 开头的排最前**（对齐性规则：`.github` / `.gitignore` 永远在最上面）；其余按名字
  **A→Z**（大小写敏感、字节序 —— GitHub 就是大写在前：`AGENTS.md` 在 `bootstrap.toml` 之前）。
  **必须在客户端排**：GitHub contents API 返回的是**混着的纯名字序**（实测 `rust-lang/rust` 根目录：
  `.clang-format` `.github` `.gitignore` `AGENTS.md` `LICENSES` `compiler` …，目录不提前），
  只有网页版那一列才是「目录全在前 → 文件按名字」。
  **一个真源**：`sortFileTree`（`ui/repository/RepositoryModels.kt`），由 `parseFileTree` 收口 ——
  缓存直出与回源两条路径都经过它，渲染层不许再排一遍（否则两条路径会排出两种顺序）。
  `symlink` / `submodule` 归**文件**侧（与点击行为一致：只有 `type == "dir"` 才进目录）。
  钉子 `FileTreeOrderTest`（11 例：三条规则 + 解析即排好 + 「只有一个真源」+ 插桩）；
  插桩锚点 `代码页文件树`（每次列目录记项数、目录数与前 6 项名字 —— 顺序只看得见，
  设备上 grep 这一条就能验收）。
- **README 渲染**：WebView 高度 = 整篇内容高度，滚动交给外层原生列表；
  页面级持有者让 WebView 活过 LazyColumn 的回收（`ui/repository/ReadmeWebView.kt`）。
- **正文页隔离**（2.0.0 / 400）：文档挂虚拟源 `https://readme.branchbase.local/`（不可路由），
  相对 `src`/`href`/`srcset` 先按 README 的 raw 目录绝对化；CSP 只允许本次加载的 script nonce
  与 https 图片 / 字体（`connect-src`/`object-src`/`frame-src`/`base-uri` 全关）。所有子资源由
  `shouldInterceptRequest` 代取：字体走虚拟 host，图片自己拉（GitHub 按每一跳判鉴权、外部图片
  不带凭据），其它子资源返回空响应；WebView 本身不发子资源请求、不收第三方 Cookie、禁混合内容。
  外跳只放行 `http(s)`（`intent:`/`javascript:`/`file:`/`content:`/`branchbase:`/`mailto:` 拦截）。
- **WebView 复用有身份**：`readmeDocKey(html, host, owner, repo, …)`（`ReadmeWebView.kt:410`）——
  换分支/换仓库就是另一篇，**不许复用**（钉子 `ReadmeDocKeyTest`）。
- 正文链接的归一化与跳转规则见 [`html-parser-design.md`](html-parser-design.md)。
- **仓库级凭据**（给「当前账号打不开的私有仓库」单独配一条令牌）：规则是
  **① 账号优先** —— 账号能打开就一律用账号；**② 打不开时自动回退**到该仓库的凭据；
  **③ 回退后读与写都用它**（提交 / 开 PR / 合并也走这条令牌，因此**操作身份可能与当前账号不同**，
  页面顶部有横幅明示并给「改用账号」的退路）。
  添加入口在失败卡的「用访问令牌打开」（可勾选记住），**管理入口在 设置 → 仓库凭据**，
  且**只在令牌登录模式（PAT）下显示**；凭据走 `CredentialVault`（AndroidKeyStore AES-GCM
  密文库，旧 `repo_credentials` 明文首启迁移后删除），备份规则是只含 `ui_settings.xml`
  的严格白名单。
- **打不开某个仓库时不再只给一句原始错误**（404/403）：会说明「GitHub 对无权限的私有仓库也返回 404」这层歧义，
  并给出三条出路 —— **用访问令牌打开**（PAT 只在本次会话内覆盖，不落盘、不进日志）、
  **建一个带 `repo` 权限的令牌**、**在浏览器打开**；同时用 `x-oauth-scopes` 探测当前令牌**已授予**的权限，
  能确定时说清「有 repo 权限，所以多半不是权限问题」或「没有 repo 权限，私有仓库必然看不到」。
  仓库页概览此前遇到失败是**静默**的（信息卡缺字段、不报错），现在与各 Tab 一样走这张失败卡。

## 4. 搜索

**七类**：代码 / 仓库 / 议题 / 拉取请求 / 用户 / 提交 / 主题（`ui/search/SearchScreen.kt:1460`；
议题与拉取请求共用 `searchIssues` 端点、分别解析 —— `:222`）。

| 议题 | 结论 | 真源 |
|---|---|---|
| 结果可点进站内 | 仓库 → 仓库页；issue/PR → 详情；提交 → 提交详情；代码 → 文件页（解析阶段就带出 `SearchTarget`，走与通知深链接同一条路由）；**用户主页 / 主题页交给浏览器** | `ui/search/SearchTarget.kt` |
| 缓存**按账号隔离** | 缓存键里带 login：`searchCacheKey(type, query, sortKey, login)` —— 搜索结果含私有仓库/私有代码，跨账号命中既是错误结果也是权限泄漏 | `ui/search/SearchQuery.kt:50-51` |
| 只有**第一页**进缓存 | 首页结果写 `cacheManager.put(...)`（`SearchScreen.kt:235`）；翻页结果不写 | `SearchScreen.kt:207,235` |
| 翻页用**显式按钮** | 「加载更多（已显示 N / 共 M）」（`SearchQuery.kt:149`）—— 不做滚到底自动翻页：搜索类接口限额很紧（代码搜索约 10 次/分钟、其它约 30 次/分钟） | `SearchQuery.kt:67,149` |
| 翻页按 **key 去重** | key 用定位信息（`searchItemKey(target, title)`），不用标题 —— 否则不同仓库里的同名 issue 会被悄悄合并 | `SearchScreen.kt:298-299` |
| 页码只在**真拿到数据**时推进 | 空页 / 限流不推进，避免跳到拿不到的页码 | `SearchQuery.kt:143` |
| 限流**按状态码给话** | 「被 GitHub 限流了…等 1 分钟再试」；语法错误 / 未登录 / 网络问题各自的文案 | `SearchQuery.kt:56-67` |
| 到 **1000 条上限**单独判 | 「已到 GitHub 的搜索上限（只提供前 1000 条结果）…」并**收掉按钮**（不再当成语法错误） | `SearchQuery.kt:69-72`、`SearchScreen.kt:345` |
| 仓库项标注存取关系 | `RepoRelation`：账号仓库 / 协作仓库 / 非账号仓库 / 非协作仓库 | `ui/repository/RepoRelation.kt` |

## 5. 提交与本地仓库

- **三种提交模式**：单文件 / 多文件 / 本地仓库（对齐 GitHub 官方行为）。
- **Git 侧栏只在「本地仓库（Git）」模式出现**（482 起载体换成三段式侧边工作栏）：判定收在 `showGitRail(mode, relation)`（`ui/repository/GitBubblePanel.kt`，**只模式**；`relation` 只用于「写动作给不给提示」），
  三种模式都有单测 —— 另外两种直接调远端 API、本地没有工作树，球不显示。
  **【484 修订（2026-12-07）：在场条件改成 `host.page != null && page.active`，不再要求本地仓库模式 —— 不是本地仓库模式时侧栏仍然出现、全部条目置灰 + 原因（`rail_git_mode_off`），而不是不出现；见 [`side-rail-design.md`](side-rail-design.md) §2.1 / §5.2 / §7.9 第 5 条】**
- 本地仓库模式下，球里给的是：就地切换提交模式、分支管理 / 对比、本地分支同步与刷新；
  徽标是本地工作树的**改动数 / 领先落后**。**【484：切换提交模式改成状态牌浮层里的主动作，状态牌取代状态胶囊】**
- **能力边界**（libgit2 浅 clone / pull（fast-forward）/ commit / push / **三方 merge（1.0.102 起允许，
  只新增提交、不改写已推送历史）**）与「不 rebase / 不强推、不隐式 stash」等
  硬边界见 [`local-git-engine-design.md`](local-git-engine-design.md) §1 / §7。
- 有后果的动作走**决策页面**（分叉 / 撤销 / 上游 / 回退 / 删除警告 / 暂存提交 / 身份 / 敏感信息 / 草稿恢复 / 离线冲突 …），
  见 [`decision-pages-design.md`](decision-pages-design.md)。
- **提交前会扫一遍敏感信息**（PAT / 私钥 / `key=value` 形式的口令），命中就先给警告页；
  **扫描能力不可用时直接拦下**并说明原因（宁可不让提交，也不让「以为扫过了」）。
- **PR 行为流程**：一条龙向导（命名分支 → 确认变更文件与提交信息 → 开 PR，**三步都真执行**；
  待提交内容取文件页保存过的草稿，没有待提交改动时**不放行**，不会开出「与 base 相同、diff 为空」的 PR），
  加上六个独立入口（草稿箱 / 新建分支 / 提交到已有分支 / 分支对比 / 为已有分支开 PR / PR 列表）——
  697 起每个环节都有两条路，向导中途失败或退出后可以从对应的那一步接着做。
- **PR 合并**：PR 详情页可直接合并（squash / merge / rebase，可勾选合并后删分支）——
  之前这条只能去网页；`mergeable == false` 时入口置灰并说明，GitHub 仍在计算时给提醒而不是替你下结论。

## 6. 独立模块入口

| 模块 | 用户可见的一句话 | 细节 |
|---|---|---|
| `:translate` | 正文页「原文 + 译文」对照；悬浮球 + 工具面板 | [`modules-design.md`](modules-design.md) §1 |
| `:downloader` | 发布页附件应用内下载（前台服务、通知进度、断点续传、装/开/分享） | §2 |
| `:imageviewer` | 正文页点图放大（缩放 / 拖动 / 下拉关闭） | §3 |
| `:editor` | 文件页**编辑态**的代码编辑器（等宽 + 行号 + 无边框） | §4 |
| `:joblogs` | 作业日志（分组切段 + 两段式缓存） | §5 |

## 7. 关于页

紧凑单屏浮层列表：图标 52dp（`ui/profile/SubPageScreens.kt` 的 `AboutIdentityRow`）与名称同行
+ 右侧校验结论胶囊 + 四组「一行一张浮层小卡」（`cardSurface(10dp, 2dp)`、卡距 4dp、
图标牌 18dp；`AboutRow` / `AboutRowGroup`）。

- **三套语义图标**：中性灰（`NEUTRAL`）= 只读事实（版本号 / 构建时间 / libgit2…）、
  绿 / 琥珀 / 红（`SUCCESS` / `WARNING` / `DANGER`）= 校验结论（与右上角结论胶囊同一套
  `BuildVerifyState` 判定）、蓝（`LINK`）= 可点入口。事实不染色 —— 首版全蓝时 14 枚牌
  等于没有颜色，分组也读不出来。
- **版本号标准化展示**：工程版本 / 标准版本号 / 构建时间 / 七位哈希 / Git 配置包 / 代码编辑器；
  命名体系见 [`BUILD-NOTES.md`](BUILD-NOTES.md) §二。**Git 配置包版本不写死在 UI**：
  `BuildConfig.LIBGIT2_VERSION` 由 `app/build.gradle.kts` 注入（真源 `core/Cargo.toml` 的 `git2 = "0.18"`，
  `-Pbranchbase.libgit2Version=x.y.z` 可覆盖）；编辑器版本同理走 `EditorModuleInfo.VERSION`。
- **校验说明可折叠**：结论之外的依据（指纹对照 / 取不到远端的原因）默认收起在「校验说明」
  折叠卡里（`AboutVerifyNote`：一行 28dp 浮层卡 + 旋转箭头，展开体在同一张卡内向下长，
  `expandVertically(spring)`）；读屏给动作 + 已展开 / 已折叠。
- **构建校验五态**（发布版本 / 签名校验 / 远程校验 + 一行结论说明）由纯函数 `verifyCopy` 产出
  （`ui/profile/SigningVerify.kt`）：`校验中…` / `本地编译` / `无法校验` / `✓ 签名一致` / `签名不一致`
  （状态枚举 `BuildVerifyState`，钉子 `SigningVerifyTest`）。
- 末尾是开源协议 / 第三方声明、项目主页与开发交流群入口。

## 8. 返回键

顶层「再按一次退出」、页面内逐层关闭、页面内返回箭头与系统返回键**同一条路径** ——
完整链路与两条硬规则见 [`NAVIGATION-NOTES.md`](NAVIGATION-NOTES.md)，本文不重复。

## 9. 首页

大标题 + 头像 / 整行搜索 / 待处理（条目）/ 进行中 / 我的工作 / 本机 / 常用仓库（清单）（`ui/home/HomeScreen.kt`）。
477 重设计：删掉问候语与最近活动；规格与原型见 [`prototypes/home-redesign.md`](prototypes/home-redesign.md) §〇。

- **整行搜索随内容上抬收进顶栏**（501）：搜索行在列表外，折叠量由手势位移 1:1 驱动
  （[`ui-design.md`](ui-design.md) §3「滚动驱动的折叠」）：上滑先收搜索行、收完列表才滚，下滑反过来。
  收起态是顶栏那一行里的一枚 32dp 小搜索卡（与「首页」小卡、头像同行，吃满两者之间的空位），
  走 `PageHeaderCards` 的 `center` 槽；两处点击进同一个搜索入口。

- **待处理是三路条目**（通知 / 待我审查的 PR / 分配给我的议题）：合并后按时间倒序取前 3 条，
  其余按路计数收成 44dp 一行「还有 N 个…」。三路取数都交给 `MessageGuardian`（479 起）：
  通知那一路是消息首屏取数的唯一入口（478：只看「预加载」开关、401 单飞续期重试一次、失败用过期缓存兜底），
  待审 / 指派走 `fetchSearch`（同口径的 401 自愈 / 过期兜底 / 结局日志；键与 TTL 不变），
  见 [`message-guardian-design.md`](message-guardian-design.md) §5 / §7；两路在
  同一个 `PageCache` JSON 里多解析 `items`（**不新增请求**，计数与条目同源同 TTL）。
  四态与合并都是模块里的纯函数（`ui/home/TodoState.kt` / `TodoItems.kt`）：
  `null` = 这一路没取到（失败且手里没有已知条目）；三路都明确为空才是空态；失败但手里有条目算就绪。

- **「待处理」是四态 + 可折叠**（钉子 `TodoStateTest`）：三路各自失败互不影响；任一路没取到且手里
  一条都没有 → 失败态（展开给「重试」，只重跑三路、不连带重拉常用仓库）。
  **空态 = 折叠态**：默认收起成 44dp 一句「都处理完了」，展开仍是三行（0 行灰、无 `›`）；空 / 加载中 /
  有内容**默认折叠**（530 起有内容也默认收起：首页只留 44dp 一行「N 项待办」，用户 2026-12-13 裁决），
  失败态**强制展开**（重试是唯一的恢复入口）。折叠记忆按账号
  （`home_todo_collapsed` / `TodoFoldStore`，缺省 = 没切过 → 走状态默认），失败态临时覆盖记忆。
  形态：无描边 + `neutralFill` 浅底，条目行 = 22dp 图标牌 + 标题（最多两行）+ 预览行，与 44dp 折叠头同容器；
  头与展开体之间、行与行之间是同一条 1dp 40% 分隔线。展开/收起用 `expandVertically(spring)`
  （有过冲），收起 260ms tween。**「进行中」共用同一容器**（`HomeGroupCard`：头 44dp 不可点、
  无箭头，最多 3 条；行高由进度条与详情决定），两块之间 10dp。读屏：`stateDescription`
  （已折叠 / 已展开）+ `expand` / `collapse` 动作（Compose 1.10.3 没有 `expanded` 语义）。
  设计稿与可切原型见 [`prototypes/home-todo-empty.md`](prototypes/home-todo-empty.md)。

- **这一栏有两个数据源，选谁只看「有没有置顶」**（纯函数 `FrequentRepoSource`，`ui/home/FrequentRepoStore.kt`）：
  - **没置顶过**（键不存在，或把置顶全部取消）→ 默认态：收藏（星标）仓库，服务端按最近星标倒序取前 5 ——
    `/user/starred?per_page=100&sort=created&direction=desc`（常量 `STARRED_RECENT_PATH`），
    与 1.1.8 及以前一致；缓存键刻意**沿用 1.1.8 的 `starred_repos`**，升级上来的用户首帧零闪动。
  - **置顶过** → 只显示常用仓库：候选集 = 我能用的仓库
    `/user/repos?per_page=100&affiliation=owner,collaborator,organization_member&sort=pushed&direction=desc`
    （常量 `MY_REPOS_PATH`）—— 账号自身持有的 + 被协作/有权限的 + 所属组织与团队里的仓库。
  两个源的查询串都**显式写全**参数（GitHub 的默认值恰好就是这些，靠默认值过日子的话默认一变就静默变少/取错序）。
  **排序必须留在服务端**：`per_page=100` 只取第一页，客户端排序会退化成「先按仓库名取一页再排序」，
  名字靠后的活跃仓库根本进不了这一页。两个源各有缓存键（`my_repos` / `starred_repos`），
  共用会让切源后的第一帧拿另一份 JSON 渲染（都是「闪一下又变」，且顺序来源都不对）。
- **私有 / 复刻徽标**：仓库名右侧的描边小标签（`RepoBadges`，首页卡片与管理页列表行共用）。
  候选集里混着组织仓库、别人的协作仓库与复刻，用户需要一眼看出「这条链接谁能打开」「最近推送是不是上游的」。
  用描边 + 次级文字而不是彩底：这是仓库的**属性**、不是状态，彩底会和真正表示状态的色块抢读法。
- **「常用仓库」可自定义置顶**：长按标题行（或点右上角 `Tune` 图标）进管理页
  `ui/home/FrequentReposScreen.kt`，点一条 = 置顶到首页，**顺序就是点选的先后**，最多 5 个；
  选满后再点第 6 个给 Toast 说明原因 —— 静默无反应在真机上看起来就是「点击坏了」。
  长按**只挂标题行**：卡片区留给将来的「长按快捷操作」，现在占掉就是两者手势打架。
- **选中态不能只靠颜色**：未选中 1dp `Primer.Border`、选中 1.5dp `Primer.Blue500` + 6% 蓝底 +
  右侧对勾，且整行 `selectable(role = Role.Checkbox)`（读屏念「已选中 / 未选中」）——
  色弱用户与强光下的屏幕读不出纯色差（叠法与消息页多选行同源）。
- **存储的三种语义**（`ui/home/FrequentRepoStore.kt`，键 `home_frequent_repos`，**按账号分桶**）：
  键**不存在** = 从未自定义；**空数组** = 用户明确清空 → 首页**回落默认态**（显示收藏仓库最近 5 个，
  用户原话：「除非取消所有常用仓库的选择」）；数组非空 = 按用户顺序渲染，其中**已不在候选集里**的条目
  自动跳过（被移出协作者、组织权限变更）。两种「空」在**显示**上同义、在**存储**上仍分开
  （管理页要能区分「一个都没勾」和「从没进过这一页」，将来若给「清空过」换行为这信息也现成）。
  点一下立刻落盘、没有保存按钮。
  唯一的例外：用户**确实置顶了**、但那些仓库全都不在候选集里 → 显示「暂无置顶仓库 + 长按标题可重新选择」，
  **不**回落收藏仓库（静默换成另一份列表等于用户的选择被无声覆盖）。
- 首页那块右上角原来的**刷新**图标换成了管理图标：每次回到前台 `LaunchedEffect(resumeTick)`
  都会重拉仓库，刷新只让它早 0.1 秒；要强制刷新去管理页（那里有刷新按钮）。
  标题图标从 `Star` 换成 `Folder` —— 这一栏现在有两种来源（默认态是收藏仓库、置顶态是「我能用的仓库」），
  Star 只在默认态说得通、置顶态就是错的，所以用被整个 App 当作「仓库」的中性图标。
  空态文案也跟着源走：默认态空了说「暂无星标仓库」，置顶态候选集空了说「暂无可用的仓库」。
- 规则收在纯函数里（`FrequentRepoSource` 选源、`FrequentRepoRules` 管显示/上限/点选），钉子
  `FrequentRepoRulesTest`（8 例：缺键取前 5 / 按点选序 / 取消全部置顶回落默认态 / 失去访问权限被过滤 /
  超限截断保留靠前 / 元信息不丢 / 满员仍可取消 / 重勾排到末尾）与 `MyReposSourceTest`
  （6 例：三类 `affiliation` 显式写出 / 排序在服务端 / 未置顶读收藏、置顶读我能用的仓库且两键不同 /
  收藏按最近星标取一页 / 私有与复刻可解析 / 坏 JSON 与缺字段退化成空候选集与不亮的徽标）。

---

## 10. 主界面「仓库」Tab

- 列表本体（搜索卡 + 语言筛选抽屉 + 仓库卡，数据 = 当前登录账号 `GET /user/repos`）由主界面与个人页**共用一份**
  （`ui/profile/MyReposTab.kt` → `ProfileRepositories`）；「设置 → 默认行为管理 → 主 Tab 显示仓库列表」可把它放回个人页。
- **搜索行随内容上抬收进顶栏，过程中同一组节点连续形变到与「仓库」标题卡平齐**（502）：行程 46dp、跟手 1:1、滚动时零重组；
  口径与两条附带规则（整行不占 `center` 槽、顶栏画在搜索行之上）见 [`ui-design.md`](ui-design.md) §3「形变还是两枚卡交叉淡入」与 §4 / §4.1。

---

## 附：这份文档的维护

- 新增一个**用户可见**的功能或判定 → 在这里加一节或一行，并在根 `README.md` 的「功能一览」加一行；
- 只改实现、不改用户可见行为 → 改对应的专题文档，**不要**在这里复述；
- 引用代码请用 `file::symbol` 或 `file:line`（行号会漂，符号名可 grep 自证）。
