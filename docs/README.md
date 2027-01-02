# 设计文档（`/docs/`）· 收纳规则与索引

> **给后来者的第一页。** 这里回答三件事：**该往哪放、什么该入库、过程材料放哪。**
>
> 判断只需要问一句：**「这个结论，半年后还有效吗？」**
> 有效 → 写进 `docs/specs/`（结论，**权威**）；只在这一次改动的这几天有用 → 那是**草图 / 过程材料**，
> 放 `/design/` 或 `/review/` —— **2026-11-24 起它们也入库**。反转的理由见 §三：
> 「注释指向一个不存在的文件，比没有注释更坏」。

---

## 一、走哪：一眼地图

```
/docs/                            ← 结论类文档，**全部入库**（这个目录不再整体忽略）
├── README.md                     ← 本文件：收纳规则 + 索引（**唯一的文档索引**）
├── specs/                        ← 「详细重点文档」都放这儿
    ├── features-design.md        ← **功能规格**（用户可见行为与判定：登录 / 搜索 / 提交 / 关于页）
    ├── modules-design.md         ← **功能模块族**（沉浸式翻译 / 内建下载 / 图片查看器 / 编辑器 / 作业日志与运行轮询）
    ├── decision-pages-design.md  ← **决策页面**（14 页体系 / 事实区 / 本地支持 API / 执行层 API / 已知缺口）
    ├── local-git-engine-design.md← **本地 Git 引擎**（libgit2 稳定接口 / `nff:` 错误归一 / 证书与代理 / 边界）
    ├── html-parser-design.md     ← HTML 链接解析与跳转导航的设计契约（规则表 + 已知边界）
    ├── NAVIGATION-NOTES.md       ← 返回键与导航（反复踩坑后定下的两条硬规则）
    ├── BUILD-NOTES.md            ← 构建环境、AGP 9.0 API、版本号体系、JNI 契约、CI 流水线
    ├── settings-design.md        ← **设置页设计规范**（信息架构 / 6 种行型 / 控件选型 / 用语表 / 危险操作）
    ├── settings-compact-redesign.md ← **设置主页压密**（入口索引化 / 密度表 / 逐行压前压后 / 其他页排单）
    ├── ui-design.md              ← **界面规格**（配色与弹层（单一真源）/ 深色主题 / 动效）
    ├── frame-perf-design.md      ← **帧率基线**（页面重建：口径 / 取数通道 / 归因四类 / 验收清单）
    ├── morph-design.md           ← **图标形变规格**（术语表 / 六步管线与失真点 / 六类成因 / 验收清单 / 极端组合台账）
    ├── screens-design.md         ← **页面重绘**（运行详情卡片流 / 发布三档性质 / 消息卡片流与多选）
    ├── reachability-design.md    ← **远端可达性判定**（三档口径 / 四种跃迁 / 跃迁时丢连接池并重探）
    ├── i18n-migration.md         ← **界面语言（i18n）**（语言体系 / A′·C′ 范式 / `LocalizedText` / 术语约定 / 刻意不译 / 剩余工作）
    ├── VERSION-NOTES.md          ← **版本号规则 + 当前版本记录**（§一 规则 / §二 当前版本条目 / §三 versionCode 流水 / §四 归档索引）
    └── prototypes/               ← 原型**说明文档**的入库副本（原型本体不在这里）
        ├── log-redesign.md
        ├── messages-redesign.md
        ├── workflow-redesign.md
        ├── release-redesign.md
        ├── settings-redesign.md
        ├── theme-neutral-preview.md
        └── home-todo-empty.md
└── archive/                      ← **版本历史归档**（只搬不改：2.0.0 条目 / 1.x 条目 / 旧 versionCode 流水；见其 README）

/design/<原型名>/                  ← 原型**草图本体**（HTML/CSS/JS）：**入库**（逐步补全，见其 README）
/review/                           ← 审计 / 评审**过程材料**：**入库**（逐步补全，见其 README）
README.md                          ← 项目门面（**英文**，供外部阅读）
README.zh.md                       ← 项目门面（中文原文；**中文内容仍是权威**，优先维护）
```

### 按角色找（先看这张表，再看 §五 全量索引）

| 你是 | 从哪开始 |
|---|---|
| **用户**（装 / 用 / 反馈） | 根 [`README.md`](../README.md)：下载与安装 · 快速上手 · 反馈渠道 |
| **开发者**（改某块实现） | `specs/features-design.md`（用户可见行为）→ 对应专题文档 → 代码里的真源注释；改动前先读该专题的「已知边界」 |
| **设计 / 文案**（改界面观感） | `specs/ui-design.md`（配色 / 深色 / 动效）· `specs/settings-design.md`（设置页规范）· `specs/screens-design.md`（页面重绘） |
| **要动原型** | 草图建在 `/design/<原型名>/`（**入库**），说明与落实方案抽一份进 `specs/prototypes/` |

> **从根 README 迁出的正文**（2026-09 第一轮：`modules-design.md` / `ui-design.md` / `screens-design.md`）
> 同样属于结论类。头部都标了来源与「正文未删改」，区别只有三点：标题去 emoji、加**章节编号**；
> 空行规整（合并多余空行）；正文里的**仓库根相对链接改成相对本文件的链接**。
> **第二轮（2026-09）**：根 README 进一步瘦身成「门面 + 下载 + 上手 + 一行制功能一览」，
> 功能特性正文迁进 `specs/features-design.md`，分支同步与星标/关注/复刻正文迁进 `specs/decision-pages-design.md`。
> 两轮都遵守同一条：**别在两处各写一份正文** —— 一处写，另一处只留一行与指针。

## 二、存什么 / 不存什么

| 判据 | ✅ 结论：`docs/specs/`（**权威**） | ✅ 草图 / 过程：`design/` 或 `review/`（**也入库**，逐步补全） |
|---|---|---|
| **时效** | 结论跨版本有效，半年后还会来查 | 跟本次实现绑死，看完就过期 |
| **形态** | 契约 / 规范 / 规则表 / 「为什么这么定」/ 踩过的坑 | 能跑的 HTML 草图、一次性配色对比页、审计过程记录 |
| **谁会用** | 代码注释、README、后来改这块的人会指向它 | 复查取证、对照历史原型 |
| **反例** | —— | 「调这个色值试试」的临时预览页（**也别乱放**：要么进 `design/`，要么别写） |

对号入座：

- 「HTML 链接怎么分类、§3 的规则表是什么」→ **入库**，`specs/html-parser-design.md`。
- 「返回键为什么必须走 `PageBackHandler`」→ **入库**，`specs/NAVIGATION-NOTES.md`。
- 「消息页重做长什么样」的**可点原型** → **入库**，放 `design/messages-redesign/index.html`。
- 同一件事的**说明与落实方案**（现状测绘 / 取舍论证 / 落地清单）→ **入库副本**，
  `specs/prototypes/messages-redesign.md`。

### 为什么原型也入库、但它的说明文档仍要抽一份进 `specs/`

2026-11-24 之前，`/design/` 是**永久不入库**的（理由见 §三）。政策反转之后，
草图也进版本库，但**分工不变** —— 两个东西的寿命仍然不一样：

- **原型 HTML/CSS/JS** 是一次性草图 —— 拿来看观感、比方案，落地后就没人再打开；
  它跟具体实现绑死，留着还会被误当成「现状」。
- **说明文档里的现状测绘、取舍论证、落地清单**是**结论** —— 代码注释会直接引用它
  （例如 `NotificationScreen.kt` 就引用了 `design/messages-redesign` 的状态机描述）。

所以：**草图放 `/design/`（现在也入库、DSH 侧边栏「原型预览」能扫到），
文档抽一份进 `specs/prototypes/`。** 原型再改时请把副本一并更新，别让两边分叉；
副本头部都标了来源与「正文未做删改」。

## 三、黑名单现状（`.gitignore`）

**`/design/` 与 `/review/` 在 2026-11-24 已移出黑名单**（此前分别是「原型永久不入库」
「审计件整体忽略」）。现在的黑名单只剩构建资产（`/tools/aapt2/`、`/tools/gradle/*.zip` 等），
见 `.gitignore` 的注释。

反转的理由与 `/docs/` 当年那次一致：**注释指向一个不存在的文件，比没有注释更坏**。
实测踩过两次 —— `core/src/html/mod.rs` 长年引用一份从未入库的 `html-parser-design.md`；
`features-design.md` 引用过 `review/01-契约审计.md`，而 `/review/` 当时整体被忽略。
**结论类文档必须入库，过程材料与草图也不该丢**，否则引用它的人迟早踩空。

落点不变，只是不再被忽略：新原型建在 `/design/<原型名>/`，审计/评审件放 `/review/`，
不要另起顶层目录，也不要往 `/docs/` 里放草图。

## 四、新增一份文档

1. **判定**：过一遍 §二的四条判据。有一条落在右边 → 别写进 `/docs/`。
2. **放哪**：`docs/specs/` 根下平铺（不建子目录，除非像 `prototypes/` 那样成组）。
3. **命名**：
   - 设计契约 / 规格 → `<主题>-design.md`（kebab-case，如 `html-parser-design.md`）；
   - 踩坑型笔记 → `<主题>-NOTES.md`（沿用 `NAVIGATION-NOTES.md` / `BUILD-NOTES.md` 的历史写法）；
   - 原型说明副本 → `prototypes/<原型名>.md`，且**必须**带上来源头（见 §二）。
4. **被代码引用时**：注释里写**仓库相对路径**（如 `docs/specs/html-parser-design.md §3`）。
   引用到**章节号**的，重排章节时必须回头改注释 —— `matcher.rs` 钉着 §3、
   `ReadmeWebView.kt` 钉着 §5.1，就是既有的两个锚点。
   **引用优先级**：能指 `docs/specs/` 里的规格就别指草图；确实要指 `/design/` 或 `/review/`
   里的文件时，写**仓库相对路径**（它们自 2026-11-24 起已入库，路径不会再凭空消失）。
5. **顺手做**：在 §五 的索引里加一行（**这是唯一的文档清单**）——
   根 `README.md` 不再逐份列文档（两处各列一份必然分叉：实测 `morph-design.md` 曾在两边同时漏掉），
   它只保留「按角色去哪里找」的入口。

## 五、索引

| 文档 | 一句话 | 真源 / 引用者（改了要回头改这些地方） |
|---|---|---|
| [`specs/features-design.md`](specs/features-design.md) | **功能规格**：登录与账号 / 个人主页 / 仓库浏览 / 搜索 / 提交与本地仓库 / 关于页 / 首页仪表盘 | 根 `README.md`「功能一览」、`ui/search/SearchQuery.kt` |
| [`specs/modules-design.md`](specs/modules-design.md) | **功能模块族**：§0 模块化基线（能力成模块 / 条目由能力声明 / 缺席不留痕 / 本体与落点分开 / 可选模块不进门牌）+ §0.3 模块依赖边（单一真源，`ModuleDependencyPinTest` 核对）+ §1 沉浸式翻译 / §2 内建下载 / §3 图片查看器 / §4 代码编辑器 / §5 作业日志 / §6 运行中的工作流轮询，各带「已知边界」 | 根 `AGENTS.md`「改模块 / 加功能之前」、`.agents/skills/branchbase-modules/SKILL.md`、`BUILD-NOTES.md` §10.6、`ui/repository/ReadmeWebView.kt:57,455`、根 `README.md` |
| [`specs/terminal-design.md`](specs/terminal-design.md) | **终端命令行模拟（实验性）**：用户裁决 / 真机探针结论 / 能力分层 L0–L6 与批次 / 模块与通道开关 / 会话模型与三条收尾纪律 / 环境与权限 / 门禁 / 已知边界 | `terminal/`、`core/src/pty/`、`ui/home/HomeScreen.kt` 的 `openTerminal`、`app/build.gradle.kts` 的 `terminalInRelease`、`PtyNativeSignatureTest` |
| [`manual/terminal/commands.md`](manual/terminal/commands.md) | **终端 · 指令手册（实验性）**：七条桥命令的用法 / 输出约定 / 错误码与退出码 / 写脚本时该依赖什么 / 已知边界；命令面一改就要回头改这份（`TerminalManualCommandsTest` 逐条核对命令一览） | `terminal/src/main/java/com/branchbase/terminal/TerminalBridge*.kt`、`app/src/terminal/java/com/branchbase/terminal/TerminalBridgeGlue.kt` |
| [`manual/terminal/environment.md`](manual/terminal/environment.md) | **终端 · 环境手册（实验性）**：shell 与十四条环境变量 / 应用 uid 下能用与不能用的命令 / 提示符约定与用的字符 / 按键行与选区 / 会话、后台与耗电管理 | [`specs/terminal-design.md`](specs/terminal-design.md) §3、§5.4–§5.10、§7 |
| [`manual/terminal/comparison.md`](manual/terminal/comparison.md) | **终端 · 对照手册（实验性）**：与 Termux、root 类应用的总体对照 / 为什么不做包管理 / Termux:API 逐条对照 / 已裁决的能力分档（A 档 → B 档 → root） | [`specs/terminal-design.md`](specs/terminal-design.md) §3、§4；用户 2027-01-02 的裁决 |
| [`specs/decision-pages-design.md`](specs/decision-pages-design.md) | **决策页面**：14 页体系 / 四要素组件 / §4.5 PR 一条龙 / §6 本地支持 API / §8.4 执行层 / 已知缺口 | `ui/decision/*.kt`、`core/src/git/mod.rs:582`、`core/src/bridge/jni.rs:1285`、`core/src/api/github.rs:678` |
| [`specs/local-git-engine-design.md`](specs/local-git-engine-design.md) | **本地 Git 引擎**：§3 稳定接口（35 个 `pub fn`，含阶段 3 的 5 个只读接口、阶段 4 的 `fetch_deepen`、阶段 5 的合并与冲突七条）/ §4 `nff:` 错误归一 / §5 D11 拆分（merge 允许、rebase 仍禁）/ 证书与代理 / 已知边界 | `core/src/git/mod.rs:3` |
| [`specs/git-tls-ca-NOTES.md`](specs/git-tls-ca-NOTES.md) | **Git TLS / CA 初始化根因（2026-12-06）**：Android `openssl-src` 强制 `no-stdio` → `GIT_OPT_SET_SSL_CERT_LOCATIONS` 恒失败；旧 `SSL_CERT_FILE` 只是「不报错」；`check_cert` 才是实际校验路径；含独立 `Passthrough` 缺陷、修复候选与官方资料 | `core/src/git/mod.rs`（`init_ssl_certs` / `ca_certs` / `check_cert`）、`app/src/main/java/com/branchbase/core/{RustRuntime,RustBridge}.kt`、`local-git-engine-design.md` §2 |
| [`specs/html-parser-design.md`](specs/html-parser-design.md) | 链接如何归一化成跳转目标：§3 规则表、§5.1 末尾斜杠判目录、§6 已知边界 | `core/src/html/mod.rs:6`、`matcher.rs:6`、`ui/repository/ReadmeWebView.kt:534` |
| [`specs/git-mode-design.md`](specs/git-mode-design.md) | **仓库内 Git 模式（进行中）· 唯一进度与设计文档**：产品判断 / 现状（已落地 vs 待落地）/ 气泡三档与四档视图（工作区 · 提交图 · 引用树 · 文件历史）/ 框换框动效规格 / 提交图（泳道 · 虚节点 · 未推送段）/ 深链接入口 / 决策台账（生效 + 已废弃）/ 引擎缺口 / 路线图 0–6 / 登记清单 / 未决 | 真源：`ui/repository/GitPanelStage.kt`、`GitWorkspacePanel.kt`、`CommitGraphModels.kt`、`CommitGraphPanel.kt`、`LocalRepoDeepen.kt`、`LocalDiffScreen.kt`、`GitRefsModels.kt`、`GitRefsPanel.kt`、`ui/navigation/PageTransitions.kt`（`PanelSwitcher`） |
| [`specs/git-version-tree-design.md`](specs/git-version-tree-design.md) | **已并入上一条**的指针页（保留以免旧链接变死链）；内容全部在 `git-mode-design.md` | 新内容写进 `git-mode-design.md` |
| [`specs/NAVIGATION-NOTES.md`](specs/NAVIGATION-NOTES.md) | 返回键只有一条链路：`PageBackHandler` + 两个切换器都下发 `LocalPageActive` | 根 `README.md`、`ui/navigation/` 各页、`BackConsumptionTest` |
| [`specs/BUILD-NOTES.md`](specs/BUILD-NOTES.md) | AGP 9.0 的 `VariantOutputImpl` 坑 + 版本号体系 + JNI 签名与 locale + §六 编译流水线为什么这么定 + §八 发布页完整双语契约（`EN:` 摘要门禁 / 作者 `@` / 类型分组 / UTC+8；§8.7 复用）+ §九 构建耗时观测与编译块粒度 + §十 变体注册表与未来安装包 | 根 `README.md` 构建一节、`tools/env/*`、`tools/build/release-notes.sh`、`tools/build/check-commit-en.sh`、`.github/workflows/*` |
| [`specs/settings-design.md`](specs/settings-design.md) | **设置页设计规范**：两级 IA、6 种行型的封闭集合、控件选型决策树、用语表、危险操作规格、§十六 主页压密 | `ui/settings/SettingsRow.kt:44`、`SettingsKeys.kt:8`、`GitProxyScreen.kt:34`、`ui/theme/ThemePalette.kt:81`、`SubPageScreens.kt` / `TranslateSettingsScreen.kt`（按「规范 §N」引用）、`SettingsSpecTest` |
| [`specs/settings-compact-redesign.md`](specs/settings-compact-redesign.md) | **设置主页压密（2026-11）**：L1 入口索引化 / 说明文字下线 / `SettingsDensity` / 逐行压前压后（约 −29%）/ 其他页排单与交接 | `ui/settings/SettingsRow.kt`（`SettingsDensity`）、`ui/profile/SubPageScreens.kt`（`SettingsScreen`）、`SettingsSpecTest` |
| [`specs/ui-design.md`](specs/ui-design.md) | **界面规格**：§1 配色与弹层（单一真源）/ §2 深色主题（色板 + 角色、对比度、已知取舍）/ §3 动效（页面级 + 元素级） | `ui/theme/morph/MorphSpring.kt:25`、根 `README.md` |
| [`specs/login-onboarding-design.md`](specs/login-onboarding-design.md) | **登录引导重构**（方向「暗场点亮」，2026-12-05）：首次启动的品牌时刻（与系统启动画面的交接帧、时间表、首启键、动效档位）/ 欢迎页 / 两个介绍页 / 设备码 / 密钥填写 / 失败页 / 权限核对（判定、拦截页、账号子页）/ 钉子与待验证项 | `ui/auth/{BrandMoment,WelcomeScreen,LoginComponents,LoginScreens,ScopeCheck,ScopeScreens}.kt`、`ui/profile/AccountsScreen.kt`、`specs/ui-design.md` §3「品牌时刻」 |
| [`specs/auth-chain-design.md`](specs/auth-chain-design.md) | **令牌校验链路（2.2.8 / 636–642）**：分层（引擎 / 会话真源 / 单飞续期 / 401 闸门 / 账号分类 / 网页 Cookie）/ 会话 JSON 契约（`expires_at` 三态）/ 写入纪律（比较后写入）/ 主动续期（按到期时间）/ 被动自愈（闸门判据与边界）/ 账号状态表 / 网页会话读路径校验 / 稳定码 / 已知边界 / 钉子 | `core/{AccountStore,AccountRenewal,AuthGate,AccountChecks,ApiEvidence,SessionRepository,RustBridge}.kt`、`ui/auth/LoginViewModel.kt`、`ui/repository/RepoActions.kt`、`core/src/api/web.rs`、`messages/source/RequestRenewal.kt` |
| [`specs/bottom-bar-design.md`](specs/bottom-bar-design.md) | **底栏规格**：四类底栏同高 48dp（原生 −2/5、玻璃 −1/4）/ 只留图标 / 宽度引擎压缩间距 / 「更多」页（仓库页第五格） / 已知边界 | `ui-kit` 的 `adaptive/AdaptiveLayoutPolicy.kt`、`ui/navigation/{NavigationBar,GlassBar}.kt`、`ui/repository/RepositoryMoreContent.kt`、`AdaptiveLayoutPolicyTest`、`GlassBackdropTest` |
| [`specs/coui-adoption-design.md`](specs/coui-adoption-design.md) | **COUI 风格 + 多 UI 体系（评估与决策记录）**：§2–§10 引库的成本与风险基线（Kotlin 2.4.10 / Compose 1.11 版本链、1747 处 Primer、液态玻璃与测试钉子）；**§11 决策 D1/D2**：多皮肤体系 + 设置入口行（非开关）+ 独立配置页；切换必须「动效 + 过渡 + 过渡壁纸动画，不生切/不硬切/不立刻替换」，演示仅在配置页 | 实施时：`ui/settings/SettingsRow.kt`、`ui/navigation/Backdrop.kt`、`ui/theme/ThemePalette.kt`、`settings-design.md` §4/§9、`ui-design.md` §2/§3 |
| [`specs/frame-perf-design.md`](specs/frame-perf-design.md) | **帧率基线（页面重建）**：为什么只能走 `FrameWatch`（dumpsys 被守护拦）/ 口径（32ms 慢帧、16ms 预算、8 分段）/ 归因三类 / 基线与验收清单 | `ui/navigation/PageTransitions.kt:69,115,525`、`BranchbaseApp.kt:55`、`ui/home/HomeScreen.kt:170`、`specs/ui-design.md` §3 |
| [`specs/morph-design.md`](specs/morph-design.md) | **图标形变规格**：术语表 / 六步管线与失真点 / 六类成因 / 验收清单 / 极端组合台账 | `ui/theme/morph/MorphGeometry.kt`、根 `README.md`（2026-09 补登记） |
| [`specs/screens-design.md`](specs/screens-design.md) | **页面重绘**：§1 运行详情卡片流 / §2 发布（三档性质 + 三个页面）/ §3 消息卡片流与多选 | `ui/repository/ReleaseNotesEditor.kt:57`、`ReleaseEditParts.kt:70`、`specs/prototypes/*` |
| [`specs/reachability-design.md`](specs/reachability-design.md) | **远端可达性判定**：三档（离线 / 直连 / VPN）、四种跃迁才重探、跃迁时三件事（丢连接池 / 清去重窗口 / 重探账号），含已知边界 | 实现位置 `app/src/main/java/com/branchbase/core/NetworkWatch.kt`、`ReachabilityPolicy.kt`；引用者 `docs/archive/VERSION-NOTES-1.x.md` 的 1.0.47 条目 |
| [`specs/message-guardian-design.md`](specs/message-guardian-design.md) | **消息守护（478 / 479）**：消息首屏取数的唯一入口 —— 口径（只看预加载开关、不看计费）/ 窗口与退避（成功 45s、失败 5s）/ 401 单飞续期重试一次 / 过期缓存兜底 / 九种结局与日志锚点 `消息守护`；§7 首页另两路（待我审查 / 分配给我）479 起同口径；§8 已知缺口（含消息页失败态走查结论） | 实现 `app/src/main/java/com/branchbase/ui/notification/MessageGuardian.kt`、钉子 `MessageGuardianTest` / `NotificationFailureStateTest` / `HomeTodoGuardianWiringTest`；引用者 `specs/features-design.md` §9、`specs/reachability-design.md` §三、`cache/PrefetchPolicy.kt`、`ui/home/HomeScreen.kt`、`ui/log/Logging.kt`（`LOG_ANCHORS`） |
| [`specs/messages-module-design.md`](specs/messages-module-design.md) | **消息模块 `:messages`（规格，未落地）**：六类数据源（列表 / 预览 / 评审富化 / 安全告警 / run 解析 / 写操作）收成权威源；五个注入端口（`MessageHttp` / `MessageRemoteWrites` / `MessageCache` / `MessageSession` / `MessagePrefs` / `MessageEnv`）；L1 内部 API 能力 id 表；重试口径（401 / 403·429 退避 / 5xx / 304 / 单飞 / 兜底 / 日志）；M1–M7 批次表；能力字段 `MessageCapabilities`；L2 插件面只留形状约束 | 承接 `specs/message-guardian-design.md`；依赖 `specs/github-api-ports.md`（端口字段）与 `specs/modules-design.md` §0（基线）；落地时引用者：`ui/notification/*`、`ui/home/HomeScreen.kt`、`ui/main/MainScreen.kt`、`core/NetworkWatch.kt`、`core/SessionRepository.kt`、`ui/log/Logging.kt` |
| [`specs/github-api-ports.md`](specs/github-api-ports.md) | **GitHub API 端口与字段暴露（M1 已落地，未提交 / 未真机验）**：引擎现状（`get_json` 丢响应头、304 被折成错误、scopes 要单独发一次 `GET /user`）；新增 `nativeGetJsonWithMeta` 的 JNI 契约草案（JSON 信封 / 头白名单 / 老导出零改动 / 老 `.so` 兼容）；十个响应头的字段表；条件请求与 304 语义；令牌能力字段；L1 字段级暴露清单；L2 预留 | 对应 `specs/messages-module-design.md` §5 的 M1；落地时引用者：`core/src/api/client.rs`、`core/src/bridge/jni.rs`、`core/src/lib.rs`、`core-json/.../EngineErrorCode.kt`、`core/RustBridge.kt`、`cache/SearchCacheEntity.kt` / `SearchCacheDatabase.kt` |
| [`specs/protocol-matrix.md`](specs/protocol-matrix.md) | **翻译协议矩阵**：五档方言（DeepSeek / OpenAI Chat / OpenAI Responses / Anthropic / Gemini）的端点、鉴权头、必填版本头、请求体与响应体差异；请求头自动补全的「补什么 / 不补什么」、只读的两个响应头、端点拼接六条规则、本轮边界（Rust 下一轮） | `translate/src/main/java/com/branchbase/translate/TranslateProtocol.kt`、`ModelProbe.kt`、`settings-design.md` §二十一、`TranslateProtocolTest` / `ModelProbeTest` |
| [`specs/local-translation-editions-design.md`](specs/local-translation-editions-design.md) | **本地机器翻译三 edition（规格；B1 变体骨架已落地 2026-12-14 / versionCode 532，B2–B5 未落地）**：不带本地翻译 / ① `:translate-onnx`（ONNX Runtime + opus-mt）/ ② `:translate-mlkit`（ML Kit Translate）三套编译期 edition；flavor 命名（`standard` / `onnx` / `mlkit`）与包名 / versionName / APK / 标签派生规则、注册表 `gradleVariant` 与 `editions`、`:translate` 的后端注册表与 `NOT_READY`、两个引擎模块的组成、批次 B0–B5 与风险门禁 | 落地时引用者：`app/build.gradle.kts`、`tools/build/variants.json`、`tools/build/variant-matrix.py`、`tools/build/variants-test.sh`、`.github/workflows/{ci,build-beta,build-release}.yml`、`translate/src/main/java/com/branchbase/translate/*`、`app/src/main/java/com/branchbase/ui/profile/TranslateSettingsScreen.kt`、`app/src/main/java/com/branchbase/ui/rail/SideRailHost.kt`、`BUILD-NOTES.md` §10.6、`modules-design.md` §0.9 |
| [`specs/VERSION-NOTES.md`](specs/VERSION-NOTES.md) | **版本号规则 + 当前版本记录**：§一 规则（三个号 / 五件事 / `versionName` 何时动 / `versionCode` 规则 / 提交契约 / 发版）/ §二 当前 `versionName` 条目 / §三 当前 `versionCode` 流水 / §四 归档索引 | `version.properties`（只留两个值并指向它）、`BUILD-NOTES.md` §二、`.agents/skills/branchbase-version-bump/SKILL.md` |
| [`specs/side-rail-design.md`](specs/side-rail-design.md) | **三段式侧边工作栏（2026-12-07 设计 · 六轮裁决共 27 条 + 484 重设计七条已拍板 · 481 容器 + 翻译宿主与 482 Git 宿主均已落地，484 / 485 未落）**：§1 三段式定义（固定件 / 组件段 / 动作段，**484 起版式 = 两区 + 居中握柄**；两个宿主的落点；**同一页两个宿主共存 = 注册表合并**；为什么不复刻「主页 / 返回」；动作段准入判据「不直接改变状态」+ 二级展开 + 不可用不许静默）/ §2 形态与让位（收起态不占位、展开态**覆盖**（已裁决；推挤备选不采用）、组件页覆盖 + 遮罩（已裁决）、停靠默认右（**484：纵向位置取消**）、**§2.5 尺寸取值（52 / 44 / 16 / 28 dp）**、**§2.6 挂载层 = 根层**（遮罩盖住悬浮底栏；Provider 提到根）、**§2.7 两区 + 居中握柄**）/ §3 组件声明（注册表不是枚举 + **跨宿主去重与合并顺序** / 起步按页面类型（翻译 + Git 两列）/ 模块内按快照增减 / 终态能力注册 / **§3.5 缺席语义拆两支：内容条件件「缺席不留痕」、功能开关「置灰 + 原因不撤声明」**（含共存下怎么算））/ §4 十二条交互口径 + 状态机表（**§4.1 图标牌三态**、**§4.4 握柄：固定中线 / 点按逐档退 / 横向换边 / `systemGestureExclusion` / 触觉**、错峰按合并后序号并**封顶第 5 枚**、渐隐 20 dp 挂 `verticalScroll` 外层）/ §5 翻译与 Git 两个宿主的逐项映射（§5.1 含 484 宿主适配表 / §5.2.1 动作段四枚逐枚口径、「推送」二级展开、「更多」是宿主级的一枚 / §5.2.2 抽屉徽标归宿（**484：状态牌浮层里的主动作**）/ **§5.3 无写权限：拉取照常 · 本地提交照常 · 推送二次判定 → 确认弹窗默认创建 fork**（§5.3.2 三个动作 / §5.3.3 推送时序：二次判定 → 确认弹窗 → **先判同名 → 改名弹窗** → 建 fork → **`origin` 自动改指向** → 推送 / §5.3.4 其它写出口）/ **§5.4 全轨图标与功能固定色（484 唯一表）**/ §6 落地清单（拆四单 + **484 / 485 两单** / 模块归属 / **§6.2.1 容器契约（`Switch(tone)` / `Status` / `tone` / `RailDock(side)` / `handleLabel` / `railHandleTap`）** / 钉子 / `LOG_ANCHORS` / `baseline-prof.txt`）/ §7.1 第一轮六条裁决 / §7.2 上一版待裁决项的索引（已全部裁决）/ **§7.3 第二轮裁决 16 条** + §7.3.1 观感两处（**已被 §7.9 取代，保留作历史**）+ §7.3.2 留给落地单的三个问题 / **§7.4 第三轮裁决**（无写权限 → 提示 + 复刻补全）+ §7.4.1 留给落地单的五条 / **§7.5 第四轮裁决**（推送二次判定 → 确认弹窗默认创建 fork，**修正第三轮的一处**）+ §7.5.1（**只剩第 3 条待答**）/ **§7.6 第五轮裁决**（同一页两个宿主 → 共存 · 注册表合并）+ §7.6.1 留给落地单的三条 / **§7.7 第六轮裁决**（fork 之后 `origin` 自动改指向 / 同名非 fork → 改名弹窗）+ §7.7.1 留给落地单的三条 / **§7.9 484 重设计裁决七条 + lead 的落地选择 + 契约 / 钉子汇总 + §7.9.4 口径里待 lead 再裁决的 11 条** / §8 已知缺口 | 真源：本文。引用者：`specs/modules-design.md` §1（指针 + 2026-12-06 已定结论的承接表 + 第二 / 三 / 四 / 五 / 六轮指针 + **484 的 ⑨–⑫**）、`specs/git-mode-design.md` §3.1 指针 / §6.1 的 **D-s′ / D-t / D-u′**（及 D-o 的第三 / 第四轮增补与 **484 修订**）/ §9 门控登记行 / §12、`../design/README.md`「现有原型」表（`side-rail/index.html`）、原型 `design/side-rail/index.html`、审计 `review/side-rail-interaction-audit-2026-12-07.md`（结论以本文为准） |
| [`archive/README.md`](archive/README.md) | **版本历史归档**（只搬不改）：`VERSION-NOTES-2.0.0.md` / `VERSION-NOTES-1.x.md`（1.4.100 → 1.0.22）/ `VERSION-CODE-423-129.md` / `VERSION-CODE-540-451.md`（`version.properties` 搬出的逐版注记） | `specs/VERSION-NOTES.md` §四；引用旧版本条目的注释一律指这里的文件 |
| [`specs/prototypes/release-redesign.md`](specs/prototypes/release-redesign.md) | 发布三页重绘原型：三档性质 / 垂直预算 694→360dp / 生成说明不覆盖手写行 | `specs/screens-design.md:78,251`、`ui/repository/ReleaseScreens.kt` |
| [`specs/prototypes/messages-redesign.md`](specs/prototypes/messages-redesign.md) | 消息页重做：右下弹窗面板 / 长按状态机 / 预渲染 / Issue 单消息页 | `specs/screens-design.md` §3、`design/messages-redesign/`（草图本体） |
| [`specs/prototypes/workflow-redesign.md`](specs/prototypes/workflow-redesign.md) | Run 详情卡片流 + 作业日志页合并 | `specs/screens-design.md:14,250` |
| [`specs/prototypes/log-redesign.md`](specs/prototypes/log-redesign.md) | 日志页重设计原型：chrome 196→110dp、单行网格、9 个写死色值→主题角色 | `specs/settings-design.md:76,194,365` |
| [`specs/prototypes/settings-redesign.md`](specs/prototypes/settings-redesign.md) | 设置页重设计原型：8 套行组件 → 6 种行型、主题去循环化、禁用行给出路、3 个对比度修正 | `specs/settings-design.md` §一 / §十四 |
| [`specs/prototypes/settings-compact.html`](specs/prototypes/settings-compact.html) | **设置主页压密可交互原型（单文件，直接打开）**：压前/压后双机实时对比、5 个尺寸旋钮 + 4 预设、高度实测、Compose 片段、其他页排单板（A/B/C，可导出 Markdown） | `specs/settings-compact-redesign.md`、`ui/settings/SettingsRow.kt` |
| [`specs/prototypes/theme-neutral-preview.md`](specs/prototypes/theme-neutral-preview.md) | 中性色「去灰」三个方案的取值与结论 | `specs/settings-design.md` §九（令牌取舍）、`ui/theme/ThemePalette.kt`（消费方） |
| [`specs/prototypes/branch-pages-redesign.md`](specs/prototypes/branch-pages-redesign.md) | 分支管理 / 分支对比重绘：浮层卡 / 压密 / 三语义图标（已落地 1.4.97） | `BranchManageScreen.kt`、`BranchCompareScreen.kt`、`TintTag.kt`、`DiffLines.kt` |
| [`specs/prototypes/home-todo-empty.md`](specs/prototypes/home-todo-empty.md) | 首页「待处理」：无框分组 + 可折叠（已落地 1.4.31）：44dp 折叠头 / 摘要承担四态 / 空态即折叠态 / 0 行去箭头 | `ui/home/HomeScreen.kt`（`TodoGroup` / `TodoState`）、`design/home-todo-empty/`（草图本体） |
| [`specs/prototypes/home-redesign.md`](specs/prototypes/home-redesign.md) | 首页重设计：九个方向里 **G / H / I 被否决**，**选定方向已拍板**（GitHub 骨架 + 收件箱式待处理 + 本地仓库 / 工作台，删问候语与最近活动），落地清单见 §〇；九个方向：A 收敛 / B 以仓库为骨架 / C 启动台 / D 要做的三件事 / E 仓库动态 / F 搜索优先（守现有基线）；G 绿墙主视觉 / H 大字报 / I 霓虹终端（离开基线，已否决）；**方向已拍板（2026-12-06），原型待验收，代码未落地** | `ui/home/HomeScreen.kt`、`design/home-redesign/`（三块草图板） |
| [`specs/prototypes/notif-list-rail.md`](specs/prototypes/notif-list-rail.md) | 消息页筛选重设计：顶栏扩展常驻槽（横轨）+ 抽屉三段（上段分类 / 下段参数 / 呈现）；轨道列表自带判定、与抽屉参数两层；**已落地（2.1.2 / 505）** | `ui/notification/NotifListRail.kt`、`NotificationPanel.kt`、`design/notif-list-rail/`（草图本体） |
| [`../design/README.md`](../design/README.md) | **原型草图目录（入库）**：放什么 / 命名 / 与 specs/prototypes 的分工 / 现有清单 | 各原型的说明文档按约定抽进 `specs/prototypes/` |
| [`../review/README.md`](../review/README.md) | **审计与评审件（入库）**：过程材料放什么 / 与 specs 的分工 / 索引 | 结论仍以 `docs/specs/` 为准 |
| [`specs/app-monitor-design.md`](specs/app-monitor-design.md) | **应用监控（入口 + 只读现场仪表）—— 已移除（2.3.1 / versionCode 648）**，本文与原型留作历史对照：原为设置「关于与诊断」多一行入口，面板四张卡（帧 / 内存 / 运行 / 日志）全部取自既有守望（`FrameWatch` / `HangWatch` / `LogManager` / `DeviceProfile`），不新增线程、不上报、不落盘；含取数口径与空态出路 | `design/app-monitor/` |
| [`specs/card-shadow-baseline.md`](specs/card-shadow-baseline.md) | **卡片阴影底线（唯一正文）**：四参数 + 层数（偏移只有 y、模糊 ≥ 1.5× 偏移、扩散 ≤ 0、每层 α ≤ 20%、2 层）+ 五档档位表；`ui-design.md` §1 与 `CardSurface.kt` 都只指到这里 | `ui-kit/.../theme/CardShadow*.kt`、`ui-kit/.../CardSurface.kt`、`CardShadowSpecTest` / `CardShadowSourceTest`、根 `AGENTS.md`、`.agents/skills/branchbase-{ui,style}/SKILL.md` |
| [`specs/exit-report-design.md`](specs/exit-report-design.md) | **异常退出上报**（「上一程是怎么结束的」，1.1.12 / 218）：起因、判定口径、落盘与展示 | `ui/log/ExitReport.kt`、`ExitReportTest`、`Logging.kt` 的 `LOG_ANCHORS`（`异常退出`）、`hang-watch-design.md` |
| [`specs/feature-browse-extraction.md`](specs/feature-browse-extraction.md) | **`:feature-browse` 抽取规格**（`:appLite` 的第一步，434 起）：能不能抽 / 按什么边界抽 / 每批怎么验收；B1 `:theme-api`、B2 `:ui-kit`、B3… 的进度在本文回写 | `modules-design.md`、`PLAN.md`、`BUILD-NOTES.md`、`.agents/skills/branchbase-modules/SKILL.md` |
| [`specs/font-formats-and-packages.md`](specs/font-formats-and-packages.md) | **字体格式与分发包规范（normative）**：设置 → 语言 → 字体的导入路径（裸字体与 `.zip` 分发包）；实现与本文不一致即视为 bug | `:fonts` 模块的 `FontPackage.kt`、`FontWiringTest`、`BuiltinFontPackagingTest`、根 `README.md` / `README.zh.md` |
| [`specs/hang-watch-design.md`](specs/hang-watch-design.md) | **主线程卡顿守望 HangWatch**（1.1.13 / 219）：慢帧日志在「卡死」面前是瞎的；判定、恢复时补真实时长与落盘 | `ui/log/HangWatch.kt`、`exit-report-design.md` |
| [`specs/liquid-glass-nav-design.md`](specs/liquid-glass-nav-design.md) | **液态玻璃导航栏**（移植 Kyant0/AndroidLiquidGlass，Apache-2.0，固定 commit）：三层结构 + 四个弹簧 + 参数唯一真源 + 降级与已知边界 | `ui/navigation/{GlassBar,LiquidGlassDrag,Backdrop,NavigationShell}.kt`、`GlassBackdropTest`、`bottom-bar-design.md` |
| [`specs/local-repo-access.md`](specs/local-repo-access.md) | **本地仓库来源分类与过滤**：「拉取仓库」列表里为什么会有「别人的私有复刻」、怎么分类与过滤（2026-11-28 落地） | `ui/repository/RepoAccessKind.kt`（`repoAccessKindOf()` 纯函数）、`RepoItem.access` |
| [`specs/notification-review-state.md`](specs/notification-review-state.md) | **消息页「我的评审」状态轴**：「待我审批」不是一种状态而是多条轴；怎么派生「我的下一步」、分几期落地 | 落地分期见本文；旧版本条目见 `docs/archive/VERSION-NOTES-1.x.md` |
| [`specs/update-feed-design.md`](specs/update-feed-design.md) | **更新清单（feed）**：更新弹窗 / 通道 / 维护公告 / 自动更新 / 重大事件推送 —— 一份远端清单 + 纯函数判定 + 五个渲染出口；含清单 schema、发版流水线写清单、Shizuku·Stellar 静默安装（规格，未落地） | 落地时引用者：`core/update/*`、`ui/update/*`、`ui/auth/CommitModeGuide.kt`、`ui/profile/SubPageScreens.kt`、`MainActivity.kt`、`BranchbaseApp.kt`、`tools/build/{variant-matrix.py,feed-update.py,variants-test.sh}`、`.github/workflows/{build-beta,build-release,feed-sync}.yml`、`gradle/libs.versions.toml` |
| [`../AGENT_CONSTRAINTS.md`](../AGENT_CONSTRAINTS.md) | **Agent 工程约束（英文原文，Version 1.0.0，Experimental）**：项目级、技术无关；逐字不动 | 根 `AGENTS.md`「工程约束」、`specs/agent-constraints.md`（落地说明） |
| [`specs/agent-constraints.md`](specs/agent-constraints.md) | **Agent 工程约束 · 本项目落地说明**：怎么发现 / 权威模型（P0–P4 怎么落地）/ 各节落点与四档状态 / 兜底留痕 / 提交契约映射 / EXEMPTED 登记 / 裁决记录 / 已知缺口 | 真源：本文（原文在根目录）。引用者：根 `AGENTS.md`、`AgentConstraintsWiringTest` |
| [`specs/editor-feature-list.md`](specs/editor-feature-list.md) | **文本编辑器功能清单（M1 / M2 与高亮引擎已实现，M3–M5 未排期）**：内核裁决（原生 Kotlin、EditText 打底、给现有编辑界面用）/ `:editor` 现状 / 候选功能（文档与文件 · 顶栏与状态 · 主菜单 · 编辑工具菜单 · 快捷功能栏 · 浮动菜单 · 31 项设置 · 显示与输入细节 · 大文件）按【实拍 / 推断 / 猜测】分级 / EditText 打底的实现要点 / 提议阶段与待裁决 | 真源：本文。落地时引用者：`editor/src/main/java/com/branchbase/editor/BranchbaseCodeEditor.kt`、`ui/repository/RepositoryFileViewer.kt`、`specs/modules-design.md` §4 |

---

> **维护这条规则本身**：如果你发现某份该在 `specs/` 里的文档又变成「注释在引用、文件不存在」，
> 先把文档补回来（信息从代码与 commit message 里捞），再改 `.gitignore` —— 顺序反了会继续丢。
