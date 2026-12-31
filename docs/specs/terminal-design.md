# 终端命令行模拟（实验性）

> 状态：批次 2（前台服务 / 多会话 / 任务页集成 / 空闲自动结束）已实现（2026-12-31，versionCode 851），真机已验；
> 批次 3（能力桥首批）已实现（2027-01-01，versionCode 854），见 §5.8。
> 本文件是设计与进度的唯一真源。
>
> 真源 / 引用者：`terminal/`（模块）、`core/src/pty/`（原生）、
> `app/src/main/java/com/branchbase/ui/home/HomeScreen.kt` 的 `openTerminal`（入口）、
> `app/build.gradle.kts` 的 `terminalInRelease`（通道开关）与 `src/terminal/java`（任务页与能力桥的接线源集）、
> `app/src/test/java/com/branchbase/terminal/`（钉子：JNI 签名 / 提示符补画 / 按键行排布与键码 / 粘滞修饰键 /
> 输出闸门 / 空闲判定 / 能力桥的协议、命令、脚本与接线 / 壳与模块的约定）。

## 1. 定位

一个真 shell 的终端页，作为后续各类行为与操作的底座：目标不是「又一个 Termux」，
而是让 App 的每个能力同时有**界面**和**命令**两种入口。原则：地基先厚（会话生命周期 / 兼容性 / 扩展接缝），功能后铺。

## 2. 用户裁决（2026-12-31）

| 项 | 裁决 |
|---|---|
| 形态 | 独立页面，全屏覆盖，不进 App 的页栈 |
| 入口 | 主页顶栏；图标用常见的命令行组合图标（`BranchbaseIcons.Filled.Terminal`） |
| 通道 | 只有 Beta 类包持有；正式包要带须改编译链参数 |
| 随包 git | 暂时不管，后面完整替换 libgit2 |
| 后续 | 相应能力收进「开发者模式」（临时性决定） |
| 其余 | 按推荐：特权模式默认关 + 显式开启 + 留痕；包仓库先做手动安装 |

### 2.1 批次 2 的裁决（2026-12-31）

| 项 | 裁决 |
|---|---|
| 前台服务 | 页面关掉后会话继续跑；每条会话一条常驻通知（点开回到终端、带「结束会话」）；shell 退出或手动结束才停 |
| 空闲自动结束 | 会话连续 30 分钟没有输入也没有输出就自动结束，并在通知里说明；**并且 shell 前面没有命令在跑**（用户补充裁决：只看输入输出会把 `sleep 3600`、静默传输当成忘了关的会话杀掉） |
| 任务页 | 会话即任务：每条会话一条记录（运行中 / 已退出及退出码），点开回到终端，可结束；在任务页清掉运行中的记录不会杀掉 shell |
| 多会话 | 终端页顶栏可新建与切换会话 |
| 能力桥 | 首批只读 + 本机动作：`repo` / `issue` / `pr` 的 list 与 view、`task list`、`clip` 读写、`notify`、`open`；全部支持 `--json`；不改远端数据 |
| 转屏敲字 | 真实软键盘在转屏后不用先点终端（上一轮悬着的问题，用户确认正常，不用再查） |

## 3. 安卓约束（真机探针）

环境：OnePlus PJD110 / Android 16（SDK 36）/ ColorOS；应用 targetSdk 35（`untrusted_app` 域，Seccomp 2，无 capability）。

| 项 | 结论 |
|---|---|
| PTY | `/dev/ptmx` 可用；fork + setsid + exec `/system/bin/sh` 正常；`stty size` 生效 |
| 执行路线 | `nativeLibraryDir` 里的 `lib*.so` 可直接执行（须 `useLegacyPackaging=true`）；数据目录直接执行被拒（errno 13），经 `/system/bin/linker64 <elf>` 可执行；脚本 `sh <脚本>` 可执行 |
| `LD_PRELOAD` | 对 `/system/bin` 的系统命令生效 |
| 应用 uid 下失效 | `am` `pm` `cmd` `settings` `input` `dumpsys` `run-as`；`ls /`、`/proc/net`、`netstat`、`ip`；`ps` / `top` 只见自己 |
| 应用 uid 下可用 | toybox 211 个 applet、`getprop`、本应用的 `logcat`、`ping`、`nc`、`curl 8.12`、`vi`、`file`、`xxd`、`base64`、md5 / sha256、`df`、`mount`、`/proc/self/*` |
| seccomp | 与 targetSdk 无关；不在白名单的系统调用直接 SIGSYS（退出码 159）。glibc 链接的程序起不来（`rseq`），只认 bionic / musl |
| 幽灵进程 | Android 12+ 全局上限 32（本机已关，不代表默认） |

推论：经典安卓 shell 命令在应用 uid 下基本失效，所以「可玩性」主要来自 **App 能力桥**与**可选的特权模式**（§4 的 L3 / L4），不是把系统命令搬进来。

## 4. 能力分层与批次

| 层 | 内容 |
|---|---|
| L0 能跑 | PTY + 模拟器 + mksh + toybox；会话生命周期 |
| L1 够用 | 随包工具（`nativeLibraryDir` 里的 `lib*.so`） |
| L2 能扩展 | 用户往数据目录装动态 ELF / 脚本；`pkg install <url>` |
| L3 能管 App | 能力桥：`repo` `issue` `pr` `task` `download` `notify` `open` `clip`… 复用界面背后的同一套实现，支持 `--json` |
| L4 特权模式 | 可选的 shell uid（2000）会话（Shizuku）；默认关、显式开、有留痕 |
| L5 可自动化 | 脚本、钩子、任务页集成（会话即任务） |
| L6 手感 | 额外按键行、选区复制粘贴、字体缩放、主题、横竖屏 |

| 批次 | 内容 | 状态 |
|---|---|---|
| 0 | 调研 + 真机探针 | 完成 |
| 1a | Compose BOM 2026.01.01 → 2026.05.01（1.10.2 → 1.11.2）：termlib 0.1.0 的 POM 里 import 的正是这个 BOM；升 Kotlin 2.5 要把 Room 从 KSP 换 KAPT（KSP 没有 2.4 / 2.5 版本），不在本批 | 门禁已过 |
| 1 | 地基：`:terminal` 模块 + termlib + Rust PTY + 单会话 + 页面 + 首页入口（不含前台服务、不带工具） | 进行中 |
| 2a | 额外按键行（Esc / Tab / Ctrl / Alt / 方向 / Home / End / PgUp / PgDn / `-` `/` `|` `~`） | 完成（versionCode 847） |
| 2 | 前台服务（切后台继续跑）/ 多会话 / 任务页集成 / 空闲自动结束 | 已实现（851），真机冒烟待做 |
| 2c | 字体档位与主题跟随 App 设置、粗斜体合成 | 未开工（用户 2026-12-31：跟着批次 2、3 一起做） |
| 3 | App 能力桥首批命令 + `--json`（只读 + 本机动作） | 已实现（854），见 §5.8 |
| 4 | 随包工具 + `pkg` 手动安装（linker64 + preload） | 未开工 |
| 5 | 特权模式 | 未开工 |
| 6 | 脚本化 / 钩子 / 自动化 | 未开工 |

## 5. 架构

### 5.1 模块与依赖

- `:terminal`（`com.branchbase.terminal`）：Compose 页面 + 会话；不 import `:app` 任何类型，不认识 GitHub / Token。
  依赖方向 `:app → :terminal → :ui-kit → :theme-api`（`modules-design.md` §0.3 的表）。
- 模拟器与视图：`org.connectbot:termlib` 0.1.0（Apache-2.0，libvterm 内核）。停在 0.1.0 是因为它的 POM 里 import 的正是本工程的
  Compose BOM；0.2.1 起 import 的是 2026.09.00 的 BOM（Compose 1.12.1，要 AGP ≥ 9.1.0 + compileSdk 37），
  0.6.0 要 Kotlin 2.5.0 + Compose 1.13.1 —— 都等 KSP 跟上再升。
- 伪终端与子进程：Rust，并进现有的 `libbranchbase_core.so`（`core/src/pty/`，不新增第二个 `.so`，发布链路不动）；
  JNI 类 `com.branchbase.terminal.PtyNative`（9 个导出，签名由 `PtyNativeSignatureTest` 钉住）。
- 壳只按**类名**启动 `TerminalActivity`（`exported=false`），编译期不依赖 `:terminal`。

### 5.2 通道开关

`app/build.gradle.kts`：`debug` / `dev` / `trial` / `perfBeta` 四个通道依赖 `:terminal` 且 `TERMINAL_ENABLED = true`；
`release` 两者都默认关，传 `-Pbranchbase.terminal=true` 才带。入口图标与模块同进同出 —— 能力缺席不留痕。

### 5.3 会话模型（`TerminalSession`）

- 读线程：`poll(PTY 主端, 唤醒管道)` → 可读才 `read` → 自己把字节分小块喂给模拟器，但只在主线程空闲时（见下）；读到 EOF 后 `waitpid` 取退出码，最后由它自己关主端 fd。
- 写线程：键盘 / 粘贴的字节排队写进 PTY（主线程不被大段粘贴阻塞）。
- 主线程：模拟器回调（按键 / 尺寸 / OSC 52 剪贴板）、尺寸变化与按键都挂在主 Looper 上；开始处理每条消息前等读线程把手上的那一小块喂完。
- 输出只在主线程空闲时喂（`OutputGate` 轮次闸门 + `MainDispatchMonitor`，纯 Kotlin 部分 20 条单测）：termlib 0.1.0 的模拟器不是线程安全的 ——
  读线程写输出、主线程 `resize`、生成快照时读单元格，三者并发会把屏幕写坏（真机：`yes hello` 持续输出时收起键盘或转屏，
  屏幕整片空白、或每行只剩前几个字符）。做法：
  - `MainDispatchMonitor` 给主 Looper 装一个 `Printer`（`Looper.setMessageLogging`）观测每条消息的起止，转达给闸门；装完连发三条消息自检，之后不再卸。
  - 读线程只在两条消息之间的空档里喂，一块一轮；`FeedChunkSizer` 按上一块的耗时自适应小块大小（8 字节 ~ 4096 字节，慢了减半、快了加倍），目标每块 1 ms 以内。
  - 主线程开始处理消息前等读线程喂完手上这一块（上限 250 ms，超时记日志并继续）。模拟器同一时刻只有一个线程在碰。
  - 读线程等空档时不读 PTY，PTY 缓冲写满后 shell 自然阻塞（背压）；会话结束后闸门关掉，读线程立刻返回。
  - 自检不通过（观测不到消息起止）就退回「主线程喂」：动作投到主线程执行，一次消息一小块。真机（Android 16）自检通过，走的是空档喂；兜底只有单测。
  - 试过把喂输出整个搬到主线程（有界队列）：画面能修好，但主线程每秒约 1000 ms 花在喂输出上，按键与界面慢半拍，所以弃用。
- 三条收尾纪律（错了会串会话）：
  1. 关页不能靠「关 fd」（另一个线程 `close` 唤不醒阻塞在 `read` 上的线程）→ `finish()` 杀进程组后往唤醒管道写一个字节；
  2. 主端 fd 只由读线程关，写与改尺寸先在锁里看「还开着吗」→ 排队中的按键不会在 fd 号被新会话复用后写进别人的终端；
  3. 回收之后不再按 pid 发信号（pid 号可能被复用）。
- 子进程：fork → 重置全部信号处置与屏蔽字 → setsid → 从端 dup2 到 0/1/2 → 关 3 以上的 fd → chdir → execve；
  任何一步失败都往终端写一行 `what: errno=N` 后 `_exit(127)`。fork 与 exec 之间只做异步信号安全的系统调用。
- 提示符补画（`PromptEraseRestorer`，纯 Kotlin，28 条单测）：mksh 在**列数变化**（改窗口尺寸 → SIGWINCH）时会把提示符那一行
  擦掉却不重画，首屏与每次旋转后终端都空着。读线程认出擦除序列后，把擦除前那一行的原始字节再经闸门喂给模拟器一次
  （只给模拟器，不回写 PTY）。三条保守规则：只在改过列数后的 500 ms 窗口里认；擦除后 40 ms 内没有新输出才补；
  整行放得进当前列数才补。mksh 发的其实有两种：**纯擦除**（`\r` + 空格 + 同样多的退格，整行擦空）才补画；
  **先重画行尾再擦**（`\r` + 行尾 + 空格 + 退格，行尾留在屏幕上、光标停在行尾末尾）不补画，只把行跟踪记成重画的那截。
  补画写进模拟器后也要同步行跟踪（`onRestored`）：否则下一次擦除时「擦除前那一行」记的是上一段序列本身，会被判成放不进当前列数 ——
  用户录屏的回归：竖屏 → 横屏 → 再转回竖屏，提示符就没了。
  849 两处修正（真机验证）：
  1. 纯擦除说明「提示符比新宽度宽」（`> 列数 − 10`，mksh 源码 `x_init_prompt`），这时补画字节末尾带一个换行 —— 提示符独占一行、
     光标落在下一行行首，与 shell 心里想的位置一致。846 的补画把提示符印回光标处，光标比 shell 想的超前了一整个提示符，
     敲到第 54 个字符 mksh 开始单行横向滚动，重画落在下一行，看上去像错位。
  2. 补画带换行前先看上一行（上一个换行结束的那一行，按字节相同）：已经是同一条提示符就不补。横屏时 mksh 会在输入行
     自己重画提示符，转回竖屏再擦掉，上一行那条还在；不看这一眼就会叠成两条。
  3. 850：认出「先重画再擦」、且重画的那截以上一行开头时，把上一行整行删掉（光标上移一行 → 擦空该行 → 删除该行，
     下面的行整体上移一行；光标落在重画的那一行上、列不变）。横竖屏都只剩一条提示符。
     先擦空再删：被删的那一行正好是屏幕第 0 行时 libvterm 会把它推进回滚缓冲，行数变多（转回竖屏）时又取回屏幕顶部。
     没能删掉上一行时（序列断在退格中间、确认窗口里又来了输出）退回第 2 条的保守做法。

### 5.4 环境

子进程的环境**只有**这十三条，不继承 App 进程的：`HOME`（`<files>/home`）、`PWD`、`PATH`（`/system/bin:/system/xbin`）、
`FPATH`（`<home>/.branchbase/bin`，能力桥的命令函数）、`BRANCHBASE_BRIDGE`（能力桥的 socket 路径）、
`TERM=xterm-256color`、`COLORTERM`、`LANG`、`TMPDIR`、`ANDROID_ROOT`、`ANDROID_DATA`、`ANDROID_STORAGE`、`EXTERNAL_STORAGE`。
`TERM` 必须给：Android 的 `/system/etc/mkshrc` 在它缺失时会补成 `vt102`。
`FPATH` 与 `BRANCHBASE_BRIDGE` 是批次 3 能力桥带来的（见 §5.8）；`PATH` 不变 —— 数据目录不可执行，桥命令不能放进 `PATH`。

### 5.5 权限

地基批不申请任何权限。批次 2 起声明 `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` / `POST_NOTIFICATIONS`
（会话在页面关闭后继续活）：前两条是普通权限（装机即授），第三条在 API 33+ 是运行时权限（第一次打开终端时问一次，见 §5.7）。

### 5.6 额外按键行

软键盘只有字符：停不掉命令（Ctrl-C）、用不了补全（Tab）、调不出历史（↑）、退不出程序（Ctrl-D）。按键行补这些。

- **键与排布**（`ExtraKeys.kt`，纯数据）：两行各八键 —— `Esc Tab Ctrl Alt Home ↑ End PgUp` / `- / | ~ ← ↓ → PgDn`；
  方向键在两行里排成倒 T（`↑` 在 `↓` 正上方，`←` `→` 夹着 `↓`）。三种排布：
  - 竖屏：两行八键贴底铺满；
  - 横屏、软键盘停靠（有输入法边距）：纵向只剩一条缝，一行十六键贴底铺满；
  - 横屏、软键盘悬浮（输入法边距为 0）：**可拖动的面板** —— 两行八键、左侧一个六点把手、占宽度的 57%，默认在左下角。
    为什么不做成固定位置：这台机的悬浮键盘默认在右侧，铺满会被它盖住右半边（真机首板）；而且悬浮键盘能随手拖、随手缩，
    公开 API 只给「停靠时占了多高」、拿不到它的边界，任何固定位置都可能被盖住。所以按键行也做成能拖的：拖到哪儿算哪儿，
    位置按「可用范围里的比例」记进模块私有的 `terminal` SharedPreferences（换屏幕尺寸、开关输入法都还落在界内）。
    终端区下面留出面板默认位置的高度，终端内容不被盖住；面板拖到别处时盖住的是终端内容。
- **粘滞修饰键**（`StickyModifiers.kt`，纯 Kotlin）：点一下 = 只对下一次按键生效（发完自动清）；长按 = 锁定；再点一下关掉。
  修饰位按 libvterm（Ctrl = 4、Alt = 2）。经 `StickyModifierManager` 接到 termlib 的 `Terminal(modifierManager = …)`，
  所以软键盘与外接键盘的每一次按键都读它。termlib 在首次组合时把 `modifierManager` 存进它的键盘处理、之后不再换，所以传进去的必须是稳定的实例。
- **发键路径**（`TerminalKeyRow.kt` 的 `ExtraKeySender`）：
  - 主路径：在视图树里找到 termlib 的隐形输入视图（`ImeInputView`，按类名认），给它投一个合成的 `KeyEvent` ——
    与外接键盘走同一条路。功能键是 `ACTION_DOWN` + keyCode；字符键是 `ACTION_MULTIPLE` + characters
    （`|` 与 `~` 的 KEYCODE 是隐藏常量、不在公开 SDK 里，编译期就找不到，所以四个字符键统一走「一批字符」）。
    这样选区激活时方向键移选区、发完键视口滚回底部、粘滞修饰位由 termlib 带上并发完清掉，都不用自己重做。
    **不靠焦点找它**：横屏（悬浮键盘）时那个视图没有 Android 焦点（输入法仍由它服务，软键盘照样能敲），
    按「谁有焦点」去找会扑空、退到兜底（真机首板）。
  - 兜底：视图树里找不到它（termlib 换了类名）或事件没人接时，直接 `dispatchKey` / `dispatchCharacter`。
- **手势**：功能键 / 字符键按下就发，按住 400 ms 后每 50 ms 重复一次；修饰键点按、长按 400 ms。
  手势被系统或父级取消不算点按。整行从系统手势区排除（最左 / 最右两枚键贴着屏幕边缘，从它们上面起手横滑会被当成「返回」）。
  键不抢焦点（没有 `focusable`），点它不会收起软键盘。shell 退出后整行变灰、不响应。
- **颜色**：中性色用深色色板的固定值（终端页恒为深色底），强调色取主题的 `primary`（锁定）/ `primaryContainer`（生效一次）。
- **点终端呼出软键盘**（`showSoftKeyboard`）：termlib 点按终端时只把焦点还回隐形输入视图、不叫键盘 ——
  键盘被用户收起过之后（返回手势、键盘上的收起键），焦点变化不会让它自己弹回来（真机：点光标位置呼不起键盘）。
  页面接 `onTerminalTap` 显式 `showSoftInput(SHOW_FORCED)`（与 termlib 自己启动时同款）。
- **终端区裁剪**：终端区被压到 0 高时（横屏把软键盘停靠后，这台机的键盘占了八成高度）模拟器仍会往下画，
  文字漏到按键行和键盘底下；终端区加 `clipToBounds`（放在 24dp 留白之外，选区手柄照常可见）。

### 5.7 会话管理、后台运行与空闲自动结束（批次 2）

- **归属**：会话归进程级的 `TerminalSessionManager` 所有，页面只是挂上去看。页面关掉后会话继续跑；再打开时接回最近一条活着的会话
  （Intent 指定了会话编号就用它），把同一个模拟器挂回 `Terminal` 组件 —— 模拟器自带回滚缓冲，后台期间的输出还在。
  会话表里每行是「会话 + 此刻的结束状态」（`TerminalSessionState`），新建 / 结束 / 移除都发一份全新的列表。
  页面选中的会话不在表里时（刚打开还没指定、被移除、被收掉）退到最近一条还活着的，没有活着的退到最近一条已结束的 ——
  这是纯推导、不回写状态（第一版用副作用回写，读到的是组合当时的旧表，页面一直黑着，见 §6）。
- **前台服务**（`TerminalService`，`specialUse`）：每条活着的会话一条常驻通知（点开回到终端、带「结束会话」）。
  前台通知绑在第一条活着的会话上，它结束时换绑到下一条；没有活着的会话就撤通知并停掉自己
  （`START_NOT_STICKY`：进程被杀后不重启空服务）。进不了前台（清单缺类型 / 系统拒绝）时记日志并停掉服务，不让异常把整个应用带崩。
- **通知权限**（API 33+）：第一次打开终端时弹一次说明；选「暂不」后不再问，浮窗里留「开启通知」（跳系统设置）。
  没授权时前台服务照常跑（系统「运行中的应用」里可见），只是通知发不出去；授权后立刻补发。
- **空闲自动结束**（`TerminalIdlePolicy`，纯 Kotlin）：30 分钟没有输入也没有输出，**并且** shell 前面没有命令在跑
  （读 `/proc/<pid>/stat`：前台进程组 `tpgid` 不是 shell 自己的进程组）才结束；每条会话每分钟查一次。
  - 「前面有命令在跑不算空闲」是用户裁决（2026-12-31）：实现时按「可能影响数据完整性 → 优先保护数据」先这样做，随后报用户确认。
    只看输入输出会把 `sleep 3600`、不带进度的大文件传输、安静编译当成忘了关的会话杀掉。
    后台命令（`cmd &`）不在保护范围内；读不到 `/proc/<pid>/stat` 时不结束（宁可多留一条）。
  - 结束时发一条说明通知（`会话 N · 空闲 30 分钟没有输入和输出，已自动结束。`），任务记录收成「已取消」。
  - 真机验证用的后门：可调试的包里 `TerminalActivity` 认 Intent 额外键 `com.branchbase.terminal.extra.IDLE_TIMEOUT_MS`（毫秒），正式包忽略。
- **多会话**：终端页顶栏右端的命令行图标打开浮窗 —— 全部会话（点一行切过去；活着的带「结束」并二次确认，已结束的带「移除」）、
  新建会话、「开启通知」。别的会话还活着时图标右上角有一个点。同时活着的上限 8 条；已结束的只留最近 3 条。
  换会话时整棵终端子树重建：termlib 的隐形输入视图（`AndroidView`）只在首次组合时创建，不跟着模拟器换。
- **任务页**（`:app`）：新增 `TaskKind.TERMINAL`，每条会话一条记录。运行中的记录点开直接回到那条会话，卡片上多一个「结束」（二次确认）；
  「删除」与「清除未完成」仍只删记录、不杀 shell。记录按任务 id 映射到会话编号（进程内 `ConcurrentHashMap`）；
  进程重启后上次留下的「运行中」终端记录收成失败。
  接线类 `TerminalTaskGlue` 住在 `app/src/terminal/java`（只加进带 `:terminal` 的通道），`BranchbaseApp` 按类名装配；
  壳与 `:terminal` 的类名 / Intent 额外键 / 接线类名由 `TerminalContractTest` 逐字核对，
  「类确实编进了变体、`install` 是静态方法」由 `TerminalGlueCompiledTest` 钉住。
  源集目录要同时挂到 `java` 与 `kotlin` 两侧：只挂 `java` 时 AGP 9 的内置 Kotlin 编译器不认，接线类不进包、装配静默跳过（真机首板）。

### 5.8 能力桥（批次 3）

让 App 的能力在终端里有命令入口。首批**只读 + 本机动作**（用户裁决）：`repo` / `issue` / `pr` 的 list 与 view、`task list`、
`clip` 读写、`notify`、`open`；全部支持 `--json`；不改远端数据。

- **传输**：文件系统上的 unix socket（`<files>/bridge.sock`），会话环境 `BRANCHBASE_BRIDGE` 指着它；客户端经系统自带的
  `nc -U` 连它（toybox 0.8.12-android，真机验过）。选文件系统而不是抽象命名空间：`nc` 的命令行传不进 NUL 开头的地址。
  不往包里塞第二个可执行文件：发布链路不动（PTY 已经并进现有 `.so`）。socket 在应用私有目录（0700）里，别的应用进不来；
  服务端再用 `SO_PEERCRED`（`LocalSocket.getPeerCredentials`）核对对端 uid 必须是本应用 —— 两道门。
  文件系统 socket 的建法：`LocalServerSocket(String)` 只建**抽象命名空间**的 socket，所以先拿一个 `LocalSocket`
  绑到带 `Namespace.FILESYSTEM` 的地址上（`bind` 之后 `Os.listen`），再用 `LocalServerSocket(FileDescriptor)`
  把同一个 fd 包成监听端；绑地址的那个 `LocalSocket` 要一直拿着引用（`LocalSocketImpl` 的 finalizer 会关掉没人引用的 fd）。
- **客户端是 mksh 函数，不是 `PATH` 里的脚本**（`TerminalBridgeScripts`）：数据目录对应用自己**不可执行**
  （targetSdk ≥ 29 的 W^X；真机首板把脚本放进 `PATH` 后 `bridge help` 报 `Permission denied`、退出码 126）。
  所以命令经 `FPATH` 自动装载：`$HOME/.branchbase/bin/<名字>` 里是一条完整的函数定义
  （`repo() { sh "$HOME/.branchbase/bridge" repo "$@"; }`），mksh 在 `PATH` 里找不到这个名字时到 `FPATH` 找同名文件、装载并执行；
  `$HOME/.branchbase/bridge` 是分发器，永远经 `sh` 读着跑。`FPATH` 是环境变量，所以交互式会话、`sh -c`、会话里跑的脚本都能用。
  mksh 要求文件里是完整的函数定义；只写函数体会被判成「没定义出这个函数」（真机验过）。
- **协议**（`TerminalBridgeProtocol`，纯 Kotlin）：请求 = 一行头 `BB1 <命令> <参数个数>\n` + 每个参数以 NUL 结尾；
  响应 = 一行退出码 + 正文，写完关连接。参数不用转义（shell 的 `printf '%s\0' "$@"` 直接发），个数写在头里
  （不靠 EOF —— `nc` 读完标准输入未必半关连接）。上限：头 256 字节、参数 64 个、单个参数 2 MiB、同时 4 条连接、读超时 10 秒。
  客户端 `nc -w 5 -W 60`：60 秒没有任何应答就放弃（应用进程被系统冻结时没人应答，见 §7）。
- **命令层**（`TerminalBridgeCommands`，纯 Kotlin）：认参数、调端口、出文案。默认给人看的文本，`--json` 给脚本
  （列表 = 每行一个对象，好用 grep / awk 处理；单条 = 两格缩进的一个对象）。错误永远是
  `{"error":{"code":…,"message":…}}`、走标准错误、退出码非 0：2 用法 / 3 找不到 / 4 要登录 / 5 本机动作当前做不了 /
  6 桥不可用 / 1 其它。命令行的文案**不本地化**（终端里 `LANG` 恒为 `en_US.UTF-8`，输出主要给脚本与 Agent 消费）；
  只有 `notify` 的频道名是界面文案，走十种语言。
- **端口**（`TerminalBridgeHost`）：`:terminal` 不认识 GitHub / Token，壳在 `app/src/terminal/java` 的 `TerminalBridgeGlue`
  里把界面背后的同一套实现接上 —— `RustBridge`（同一条通道，含 401 续期）+ 同一批解析器（`parseRepos` / `parseRepoInfo` /
  `parseIssues` / `parseIssueDetail` / `parsePulls` / `parsePullDetail`）、`TaskStore.list`、外跳守卫 `isSafeExternalUrl`。
  令牌只在内存里传给引擎，不进环境变量、不进日志、不进响应。引擎失败串按 `engineErrorStatus` 认状态码，
  映射成桥的错误码（404 → `NOT_FOUND`、401 → `UNAUTHORIZED`、403 → `FORBIDDEN`、429 → `RATE_LIMITED`、其余 `ENGINE`）。
- **本机动作**（`TerminalBridgeLocal`）：`clip` / `notify` 由模块自己用系统服务做；`open` 交给壳（守卫在壳里），
  由拿到焦点的 Activity 发起。`clip get` 与 `open` 都要求应用**拿到焦点**（Android 10+ 只让有焦点的应用读剪贴板；
  后台 `startActivity` 会被系统静默拦下；被别的窗口盖住时这台机会弹「应用启动确认」而命令以为成功了）—— 做不到时如实报错。
  前台状态靠 `ActivityLifecycleCallbacks` 数，所以它必须在**应用启动时**挂上（`BranchbaseApp.onCreate` → 壳接线 `install`）：
  第一条会话是在终端页首帧里建的，那时页面早已 `onResume`，会话起来时才挂的话这一页永远数不到，`clip get` 会一直误报
  「应用不在前台」（真机踩过）。`notify` 走独立频道 `terminal_bridge`（默认重要度）；通知权限没给时回 `NOTIFICATION_DENIED`。
  剪贴板只认文本类型（`text/` 前缀），富文本取纯文本那一版。
- **生命周期**：每条会话起来前 `TerminalBridge.onSessionCreated` 重写脚本（内容没变不重写）、起监听（幂等）；
  监听起不来只记日志，会话照常可用。进程被杀后 socket 文件留在盘上（文件系统 socket 不会自动清），下次起监听前先删。
  脚本由应用维护，**用户改了下次会被覆盖** —— 要改就复制一份到别处。

| 命令 | 作用 |
|---|---|
| `repo list [--limit N] [--json]` | 当前账号的仓库（引擎一次给 100 个，顺序同界面；`--limit` 1..100，默认 30） |
| `repo view <owner/name> [--json]` | 仓库详情 |
| `issue list <owner/name> [--state open\|closed\|all] [--limit N] [--json]` | 议题列表（默认 `open`） |
| `issue view <owner/name> <number> [--json]` | 议题详情（不含评论与时间线） |
| `pr list <owner/name> [--state …] [--limit N] [--json]` | 拉取请求列表；已合并的 `state` 是 `merged` |
| `pr view <owner/name> <number> [--json]` | 拉取请求详情；`mergeable` 可能是 `null`（GitHub 还在算） |
| `task list [--json]` | 当前账号的任务记录 |
| `clip get [--json]` / `clip set <text> [--json]` | 读 / 写剪贴板；`clip set` 不带文本时读标准输入 |
| `notify [--title T] <text…> [--json]` | 发一条通知（点开回到终端页） |
| `open <url> [--json]` | 交给系统打开（只放行 `http(s)`；应用要在前台） |
| `bridge help [--json]` | 命令清单 |

### 5.9 顶部留白的触摸转发

选区手柄的命中是 termlib 写死的几何：按下的位置离手柄圆心 80 px 以内才算按在手柄上，圆心在行顶上方
0.4 × 行高（起点）或行底下方 0.4 × 行高（终点），圆盘（24dp）画在圆心那一侧。起点在第 0 行的选区，
起点手柄的圆盘因此整个落在网格上方 —— 页面给终端留的 24dp 顶部留白（§5.3 的 `padding(top = 24.dp)`）里，
而 termlib 的触摸节点（内层 `fillMaxSize()` + `pointerInput`）从网格顶边才开始：落在留白里的触摸它收不到，
按圆盘没有任何反应（2027-01-01 用户录屏 + 真机复现：按圆盘没反应，按圆盘正下方的文字能拖）。

- **转发**（`TerminalActivity.dispatchTouchEvent` + 纯几何的 `TerminalStripForward`）：一次手势的落点要是在留白里，
  就把这根手指的纵坐标**夹在网格顶边**（`max(y, 网格顶边)`），其余触摸原样交给系统。留白里的每个位置都落在
  第 0 行顶边那一线上，离手柄圆心最近，整段圆盘都在命中范围里；网格顶边以下原样不动，手指进了网格行列照实际位置算，
  越往上（进了顶栏）也停在顶边。映射连续、没有跳变：留白里起手的滚动手势只是前 24dp 的竖向位移不起作用。
- **留白的位置**由组合在布局时写入（终端 `modifier` 上的 `onGloballyPositioned`，取 `padding` 之前的窗口坐标与
  `TerminalTopInset`）；终端离开页面时清空，此时不转发。
- **不改 termlib**：0.2.1 的命中逻辑与 0.1.0 逐字相同，不 fork（§2）。
- 同一几何的另一面没有处理：**终点在最后一行的选区，终点手柄画在网格下方（按键行上面）**，那里的触摸归按键行。

## 6. 门禁与验收

- Rust：`cargo test --offline --lib pty`（5 条：PTY 与退出码 / 环境变量 / exec 失败 / fd 不泄漏 / poll 与唤醒管道）。
- Kotlin：`:app:testStandardDebugUnitTest`（含 `PtyNativeSignatureTest` 4 条、`PromptEraseRestorerTest` 18 条、
  `ExtraKeysTest` 7 条、`StickyModifiersTest` 8 条、`ModuleDependencyPinTest`、`SilentCatchRatchetTest`）；
  `:app:compileStandardDebugKotlin`；`assembleStandardDebug`。
- i18n：`tools/i18n/check-i18n.py`（模块自带十种语言，与 `:app` 的语言目录一一对应）。
- 真机冒烟（versionCode 846，`2.3.7-20261231-0446`，本机内核）：首页顶栏命令行图标 → 点开全屏终端 → 首屏提示符可见 →
  `echo hello` 回显与输出正常 → `exit` 后顶栏显示退出码、返回后 shell 被回收 → 长按选中文字（蓝色高亮 +「复制」浮钮）→
  旋转前后内容完整。

- 真机冒烟（versionCode 847，本机内核的 Beta 包 0648）：按键行 —— Ctrl 点一下 + 软键盘 `c` 打断 `sleep 100`；软键盘敲 `ech` + Tab 补全成 `echo`；
  ↑ ↑ ↓ 调历史；14 枚键的原始字节与预期逐字节一致（32 字节）；Alt 点一下 + `h` → `ESC h`；按住 ← 一秒发 11 次；
  长按 Ctrl 锁定后 `c` → `^C`、`d` → `^D`，shell 退出后按键行变灰；收起键盘后点终端能呼回键盘；
  横屏悬浮面板默认在左下角、拖动后按键照常；键盘停靠后是一行十六键。
- 真机冒烟（versionCode 847，最终包 `2.3.7-20261231-0701`，只比 0648 多一行终端区 `clipToBounds`）：
  竖屏 —— Ctrl 点一下 + `c` 打断 `sleep 100`（`^C`、退出码 130）；`ech` + Tab 补全成 `echo`；14 枚键的原始字节与预期逐字节一致（32 字节）；
  长按 Ctrl 锁定（键帽变蓝）后 `c` → `^C`、`d` → `^D`，shell 退出后按键行变灰；收起键盘后点终端能呼回键盘。
  横屏 —— 收起键盘后把悬浮面板拖到上方、再拖回左下角，位置落盘；拖动后点 ↑ 召回上一条命令；
  键盘停靠后是一行十六键，顶栏与按键行上没有终端文字漏出。
  ↑ ↑ ↓ 调历史、Alt + `h`、按住 ← 重复、拖动后点字符键这四项只在 0648 上验过，最终包未重跑。

- 批次 2（versionCode 851）：`TerminalIdlePolicyTest` 8 条、`TerminalContractTest` 4 条、`TerminalGlueCompiledTest` 1 条；
  全量 `:app:testStandardDebugUnitTest` 2109 条 0 失败 1 跳过；i18n 门禁通过。
- 真机首板（versionCode 851，`basic` 段的第一轮）：通知权限已授时页面直接可用；撤掉权限后「说明弹窗 → 系统弹窗 → 授权」走通；
  授权后 `dumpsys activity services` 显示 `TerminalService` `isForeground=true`、前台通知 id 7001、类型 `0x40000000`（specialUse）、
  通知带一个动作。**发现并修掉一处**：页面打开后终端区一直黑着（顶栏会话图标的蓝点说明会话在表里且活着，页面却没选中它）——
  根因是「当前会话不在表里就回写 `currentId`」的副作用读到了组合当时的空表，把刚建好的会话编号清成「没有」；改成纯推导。
  另一处：任务页里没有终端记录 —— 导出的任务库只有旧记录。根因是接线源集只挂到了源集的 `java` 一侧，
  AGP 9 的内置 Kotlin 编译器不认，接线类没进包（APK 里只有 `Class.forName` 的字符串字面量），按类名装配静默跳过；
  `java` 与 `kotlin` 两侧都挂，并加 `TerminalGlueCompiledTest` 钉住。
- 真机复验（versionCode 851，两处修复后）：
  - `basic`：撤掉通知权限后「说明弹窗 → 系统弹窗 → 授权」走通；敲 `sleep 15; echo awake` 后按返回两次关掉页面
    （软键盘弹着时第一次返回只收键盘）；`dumpsys activity services` 显示 `TerminalService` `isForeground=true`、前台通知 id 7001、
    类型 `0x40000000`；`dumpsys notification` 里 `id=7001`、频道 `terminal_sessions`、带一个动作；18 秒后重开终端页，
    同一条会话里 `awake` 已输出；任务库里有 `终端会话 1 / TERMINAL / RUNNING / 已开始`。
  - `multi`：浮窗里一条会话 → 新建后两条（当前那条标蓝、入口图标右上角出现蓝点）→ 切回会话 1 看到 `echo one` →
    结束会话 2 弹二次确认 → 结束后显示「已手动结束 / 移除」→ 移除后只剩一条；前台通知只剩会话 1 的 7001；
    任务库里会话 1 `RUNNING`、会话 2 `CANCELED / 已手动结束`，上一段被强杀进程留下的会话记录在下次启动时收成 `FAILED / 已结束`。
  - 空闲自动结束（`idle1` / `idle2`，把空闲时长调到 60 秒）：`sleep 600` 在前台跑着时 75 秒后会话没结束；`^C` 打断后约一分钟自动结束 ——
    顶栏副标题「空闲 1 分钟自动结束」、按键行变灰、`TerminalService` 已停、通知里有一条 `id=7101` 的说明、
    任务记录 `CANCELED / 空闲 1 分钟自动结束`。
  - 任务页界面（`taskui`）：任务页「全部」里终端记录带 `TERMINAL` 标签，运行中的卡片有「结束 / 删除」，已结束的只有「删除」并显示结束原因
    （空闲 1 分钟自动结束 / 已手动结束 / 已结束）；首页「进行中」区也列出运行中的会话；在任务页点运行中的记录、
    或按会话编号发 Intent 打开终端页，都回到那条会话。
- 真机冒烟（versionCode 851）：**还剩一项** —— 通知上的「结束会话」动作与点通知本身没验：自动化打不开通知栏
  （`cmd statusbar expand-notifications` 在这台机上没反应，随后屏幕锁了）。背后的两条路径已分别验过：
  结束走会话的 `finish()`（浮窗里的「结束」），按编号打开走 `TerminalActivity` 的 Intent 额外键。
  脚本在 `/data/user/0/cc.codroid/files/home/workspace/terminal-fgs-verify.sh`（不入库）。
  验证时 `priv` 时通时断（cccodroid 不在前台 / 有待确认项时被拒），所以分了几轮跑。
- 852（首页「进行中」跟着任务库走）：851 复验后用户报「首页列表数据疑似虚假」—— 两条会话 20:06 已空闲自动结束，
  20:58 的首页仍写着「运行中」。根因是首页只在「重新可见」时读一次任务库；改成 `TaskStore.observeRunning`（Room Flow）
  在 `STARTED` 期间收集。真机复验（用户手动装 852 后授权核验）四段都过：新建后返回多一条、结束后返回少一条、
  停在首页时自动结束后卡片自己消失、退到后台再回前台不再显示已结束的会话；每段都与任务库一致。

- 批次 3（versionCode 854，能力桥首批）：
  - 钉子（70 条）：`TerminalBridgeProtocolTest`（12 条：请求头 / NUL framing / 截断与超长 / 响应）、
    `TerminalBridgeJsonTest`（7 条：转义、键序、空值、缩进、JSON Lines）、
    `TerminalBridgeCommandsTest`（35 条：七条命令的文本与 JSON、参数校验、退出码、端口缺席）、
    `TerminalBridgeScriptsTest`（6 条：装进 `$HOME`、重复安装、脚本里的协议字节、函数定义、`sh -n` 语法检查）、
    `TerminalBridgeGlueTest`（10 条：引擎失败串 → 错误码、界面模型 → 桥的行、接线类编进变体）。
  - 全量 `:app:testStandardDebugUnitTest` 2182 条 0 失败 1 跳过（276 个测试类）；i18n 门禁通过（新增一条频道名，十种语言）。
  - **单测抓到一个真 bug**：`issue view` / `pr view` 的「多余参数」检查按 `list` 的参数个数算，把编号本身当成了多余参数
    （`issue view o/a 12` 直接报用法错）；改成按每条子命令实际吃掉的参数个数判。
  - 真机验收（versionCode 854 的 Beta 包 `2.3.7-20270101-0138`，本机内核；脚本 `bridge-854-verify.sh`，不入库）：
    - **真会话里敲**（键盘事件驱动）：`bridge help` 打出帮助；`clip get` 打出 `typed in session`；`task list` 列出任务记录（紧凑表格）。
    - **逐条命令**（`run-as` 以应用 uid 跑同一条路径，输出与退出码逐条核对）：`bridge help` / `bridge` / `bridge help --json`；
      用法错（`bridge foo`、`repo`、`repo list --limit 0`、`repo view x`）都是退出码 2 + `USAGE`；`repo --help` 打出用法行。
      `repo list --limit 3`（文本 / `--json` 每行一个对象）、`repo view <本仓库>`（文本 / `--json`）、
      `repo view <不存在的仓库>` → 退出码 3 + `NOT_FOUND`；
      `issue list --state all` / `issue view 4`（文本 / `--json`）/ `issue view 999999` → 3；
      `pr list`（已合并显示 `merged`）/ `pr view 1`（`mergeable` 为 `null` 时文本写 `unknown`）；
      `task list`（文本 / `--json`）；`clip set 'hello 桥'` → `clip get` 原样读回（含中文，NUL framing 没截断）、
      `printf … | clip set` 读标准输入；`notify --title 桥 'bridge test 854'` → 通知栏里出现频道 `terminal_bridge`（id 7200）；
      `open https://example.com` → 浏览器（Via）直接打开页面。
    - **应用不在前台**（被系统弹窗盖住时）`clip get` 与 `open` 都回 `NOT_FOREGROUND`、退出码 5；回到终端页后 `clip get` 恢复。
    - 会话 shell 的环境里 `FPATH` / `BRANCHBASE_BRIDGE` 都在；socket 是 `srwx------` 的文件；进程强杀重启后监听能重新起来（先删旧 socket 文件）。
    - 真机才暴露、已修的三处：① 脚本放进 `PATH` 直接执行被拒（改 `FPATH` 函数 + `sh`）；② `clip get` 在终端页里误报
      「不在前台」（前台状态改在应用启动时挂）；③ 应用被冻结在后台时桥请求没人应答、客户端干等（`nc -W` 从 300 秒降到 60 秒）。
    - 验证陷阱：`run-as` 跑在特权域里，数据目录里的脚本在它下面**能**直接执行、在真会话里**不能**（同一份脚本两种结果）——
      脚本能不能跑要以真会话为准。
    - 没验到：非 mksh 的 shell 里没有这些命令（见 §7）；用法错的输出只在 `run-as` 下核对过。
- 顶部留白的触摸转发（§5.9）：
  - 单测：`TerminalStripForwardTest` 4 条（落点判定 / 网格顶边以上一律夹到顶边 / 顶边以下不动 / 空留白无效）。
  - 真机复现（修复前，versionCode 854 的 Beta 包；脚本 `bug-0239-repro.sh`，不入库）：长按提示符行 → 单格选区 + 手柄 + 浮钮；
    内容区点一下 → 选区清掉；从圆盘中心往左拖 → 没反应；从圆盘正下方往左拖 → 起点手柄从第 15 列拖到第 3 列；内容区滑动 → 选区清掉。
    设备像素 1440×3168（1dp = 4px）：第 0 行 y 448–500，留白 y 352–448；`input` 用设备像素，录屏是 1080×2376（乘 4/3）。
  - 真机复验（修复后，带本机内核的 Beta 包；脚本 `bug-0239-verify.sh`、`bug-0239-verify2.sh`，不入库）：
    长按提示符行 → 单格选区；从圆盘中心 / 顶边 / 底边往左拖 → 起点手柄都从第 15 列拖到第 3 列；
    从圆盘中心往下拖到第 4 行 → 起点手柄留在第 0 行、终点手柄跟到第 4 行（跨行选区）；
    没有选区时在留白里长按 → 在第 0 行对应列起选；从留白里把手柄往左拖 → 选区跟着扩；
    内容区点一下（避开浮钮）→ 选区清掉；没有菜单挡着时点返回键 → 终端页正常关闭；logcat 无崩溃、无 ANR。
    验证陷阱：选区变成跨行后浮钮跟着移到终点手柄下方，脚本里「点内容区清选区」的落点会正好点在「⋮」上
    （弹出菜单，随后第一次点返回键只关菜单、页面不关）—— 不是缺陷，落点要避开浮钮。

## 7. 已知边界

- 能力桥（§5.8）的边界：
  - `repo list` 只有引擎仓库模型带得回来的字段：没有推送时间、没有 `fork` 标记，顺序就是引擎返回的顺序（界面的仓库列表同样如此）；一次只给 100 个，不翻页。
  - `issue view` / `pr view` 只取详情那一个端点，不含评论与时间线；`issue list` 走 `/issues` 端点，GitHub 把 PR 也混在里面时会被解析器滤掉，所以条数可能少于 `--limit`。
  - `clip get` 与 `open` 要求应用拿到焦点：页面关掉之后靠前台服务保活的会话里用不了（会如实报错）。
  - 应用进程被系统冻结在后台时（见上面耗电管理那条），桥请求没有人应答：客户端等 60 秒后报 `BRIDGE_UNAVAILABLE`；冻结期间发出去的请求不会补做。
  - 命令只在 mksh（`/system/bin/sh`）里有：`FPATH` 自动装载是 mksh 的特性，别的 shell 里要写成 `sh "$HOME/.branchbase/bridge" <命令> …`。
  - 客户端靠系统的 `nc -U`（toybox）：没有 `nc`、或它的 `-U` 不可用的 ROM 上，桥命令会报连不上；协议本身不依赖它，换成别的客户端也能连。
  - 脚本由应用在每条会话启动前重写，用户改过的会被覆盖。
  - 命令行文案不本地化（英文）；错误体里的 `code` 是稳定的，`message` 只是给人看的。
  - 上限：参数 64 个、单个参数 2 MiB、同时 4 条连接、读超时 10 秒；命令没有翻页（`--limit` 最大 100）。
  - 桥只在带 `:terminal` 的通道里存在；正式版不带这个模块，也就没有这些命令。
- 会话不再随页面生灭（批次 2 起归进程级的 `TerminalSessionManager`，见 §5.7）：旋转与键盘变化不丢；页面关掉后继续跑；
  进程被系统杀掉时会话一起没（伪终端主端关闭，shell 收到 SIGHUP），不留存。
- 后台能不能跑取决于系统的「耗电管理」：这台机默认把应用放在「智能优化后台」，应用退到后台约 5 秒后整个进程连同 shell
  被厂商冻结（所在 cgroup 的 `cgroup.events` 显示 `frozen 1`，而 `cgroup.freeze` 是 0），前台服务挡不住；冻结期间后台命令停住、
  空闲自动结束要等应用回到前台才触发。把它改成「完全允许」后永久冻结消失（cccodroid 在前台时仍见过两次十几到几十秒的
  短暂冻结后自行恢复，原因未查）。应用不检测也不引导，要用户自己设。851 的「后台存活」复验只覆盖了页面关掉、应用还在前台。
- 这台机器 `Typeface.MONOSPACE` 不等宽，终端按文件加载 `/system/fonts/DroidSansMono.ttf`，失败回落系统等宽；粗体 / 斜体的合成留到批次 2。
- 字体档位、主题色不跟 App 的设置（终端页恒为深色底）。
- mksh 在提示符宽度超过「列数 − 10」时会在提示符后**强制换行**（源码 `x_init_prompt`）：55 列下阈值是 45，
  而本应用的提示符（`:<files>/home $ `）宽 47，所以每条命令之后提示符在上一行、输入在下一行 —— shell 的正常行为。
- 旋转（列数变化）后 mksh 会重画提示符：竖屏下提示符过宽、mksh 自己印的那条留在上一行，转横屏后它在输入行再画一条
  （真实终端里同样如此）。850 起补画器会把上一行那条多余的删掉，横竖屏都只剩一条提示符；
  已知第一圈转屏后屏幕顶部会多一条空行（被删的那行擦空后进了回滚缓冲、行数变多时取回），之后不再增加。
- 选区界面（两个白色手柄 + 两枚白色浮钮）是 termlib 0.1.0 写死的样式，改不了配色；文案已用同名资源覆盖成十种语言；
  手柄落在第 0 列时会被屏幕左缘裁掉一半。彻底改样式要 fork termlib 或等工具链能升到更新的版本（待裁决）。
  - 手柄的命中几何也是 termlib 写死的（§5.9）：起点在第 0 行的选区，起点手柄画在网格上方的留白里，
    触摸节点收不到，按 §5.9 转发后才拖得动。终点在最后一行的选区，终点手柄画在网格下方（按键行上面），
    那里的触摸归按键行 —— 手柄按不动、还可能误触按键；未处理。
  - 选区激活时滑动会滚动并清掉选区、点一下也清掉；手柄按下即拖，不需要长按；双击选词（都是 termlib 的既定行为）。
  - 空白行上的选区只亮第 0 列那一格（termlib 对空白行取「最后一格有内容的列」得到 0），跨行选区里空行看上去只有左缘一条。
  - 2027-01-01 用户录屏里有一次内容区滑动没有清掉选区（按上一条应该清掉），新会话里复现不出来，原因未查明。
- 按键行的兜底路径不认选区：选区激活时方向键直接发给 shell（主路径会移选区）。字符键走的是 termlib 的文本输入路径，
  选区激活时不会先清掉选区（功能键会）。
- 竖屏把软键盘切成悬浮时，按键行仍贴底铺满、不是面板（面板只做在横屏）；被悬浮键盘盖住的话只能挪键盘或把它停靠回去。
- 横屏把软键盘停靠后，这台机的键盘占了八成高度，终端区被压成 0 高（只剩顶栏和一行按键行）；把键盘缩矮或改回悬浮才有终端可看。
- 悬浮面板拖到终端内容上方时会盖住终端内容；终端区下面留的仍是默认位置的高度（面板拖走后那里空着）。
- 按键行没有做「软键盘收起就隐藏」：竖屏收起键盘后两行仍贴底。
- 终端在持续高速输出（如 `yes`）时转屏或收放软键盘，屏幕会变空白、或每行只画出前几个字符 —— 847 复验时发现，848 已修
  （输出改由读线程在主线程空闲时喂模拟器，见 §5.3）。根因是 termlib 0.1.0 的模拟器不是线程安全的；0.2.1 没有针对它的修复，且当前工具链升不了版。
  灌屏时仍会掉帧（真机整帧 9–21 ms，30–60 fps；没有秒级卡死）：termlib 每帧都要重读整屏单元格，这部分没动。
- 敲跨行的长命令行时回显会错位：中间一整行不显示，行尾多一个 `<`。847、848 主线程喂法、848 闸门三个包上表现完全一致，
  不是 848 引入的；849 已修 —— 根因是 846 的提示符补画把提示符印回光标处，而提示符过宽时 mksh 心里想的输入行是第 0 列起的那一行，
  光标比 shell 想的超前了一整个提示符，敲到第 54 个字符 mksh 开始单行横向滚动，重画落在下一行。849 起补画带换行（见 §5.3）。
- 悬浮键盘切到停靠后，应用不一定收到输入法边距（`WindowInsets.ime` 仍为 0），面板会被停靠的键盘盖住；只见过一次，未复现，不确定是不是这台机输入法的行为。
- 未核验：shell 域（uid 2000）能否执行应用 `nativeLibraryDir` 里的二进制；`app_process` 补上 `ANDROID_DATA` 后能否作为 JVM 工具入口。
- 空闲判定按用户裁决取「shell 前面有命令在跑不算空闲」；后台命令（`cmd &`）不阻止空闲结束：shell 没在等它，半小时没输入输出照样结束。
- `/proc/<pid>/stat` 读不到时不做空闲判定（每条会话只记一条日志）—— 某些 ROM 上若一直读不到，空闲自动结束等于不生效。
- 通知权限没给时前台服务照常跑，但通知发不出去（系统「运行中的应用」里仍可见），空闲自动结束也就没有说明通知。
- 任务记录按当前账号隔离：切换账号后，另一账号下开的终端会话记录不在列表里（会话本身不受影响）。
- 会话标题在创建时取当前语言，切换语言后旧会话的标题与通知不跟着变。
