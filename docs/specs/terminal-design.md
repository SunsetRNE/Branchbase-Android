# 终端命令行模拟（实验性）

> 状态：批次 2 进行中（2026-12-31）。本文件是设计与进度的唯一真源。
>
> 真源 / 引用者：`terminal/`（模块）、`core/src/pty/`（原生）、
> `app/src/main/java/com/branchbase/ui/home/HomeScreen.kt` 的 `openTerminal`（入口）、
> `app/build.gradle.kts` 的 `terminalInRelease`（通道开关）、
> `app/src/test/java/com/branchbase/terminal/`（四份钉子：JNI 签名 / 提示符补画 / 按键行排布与键码 / 粘滞修饰键）。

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
| 2 | 前台服务（切后台继续跑）/ 多会话 / 字体与主题 / 任务页集成 | 未开工 |
| 3 | App 能力桥首批命令 + `--json` | 未开工 |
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

子进程的环境**只有**这十一条，不继承 App 进程的：`HOME`（`<files>/home`）、`PWD`、`PATH`（`/system/bin:/system/xbin`）、
`TERM=xterm-256color`、`COLORTERM`、`LANG`、`TMPDIR`、`ANDROID_ROOT`、`ANDROID_DATA`、`ANDROID_STORAGE`、`EXTERNAL_STORAGE`。
`TERM` 必须给：Android 的 `/system/etc/mkshrc` 在它缺失时会补成 `vt102`。

### 5.5 权限

地基批**不申请任何权限**。批次 2 的前台服务再按需申请 `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` /
`POST_NOTIFICATIONS`（会话在页面关闭后继续活）。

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

## 7. 已知边界

- 会话随页面生灭：旋转与键盘变化不丢（`configChanges`），但页面被系统回收后 shell 不保留（批次 2 的前台服务解决）。
- 这台机器 `Typeface.MONOSPACE` 不等宽，终端按文件加载 `/system/fonts/DroidSansMono.ttf`，失败回落系统等宽；粗体 / 斜体的合成留到批次 2。
- 字体档位、主题色不跟 App 的设置（终端页恒为深色底）。
- mksh 在提示符宽度超过「列数 − 10」时会在提示符后**强制换行**（源码 `x_init_prompt`）：55 列下阈值是 45，
  而本应用的提示符（`:<files>/home $ `）宽 47，所以每条命令之后提示符在上一行、输入在下一行 —— shell 的正常行为。
- 旋转（列数变化）后 mksh 会重画提示符：竖屏下提示符过宽、mksh 自己印的那条留在上一行，转横屏后它在输入行再画一条
  （真实终端里同样如此）。850 起补画器会把上一行那条多余的删掉，横竖屏都只剩一条提示符；
  已知第一圈转屏后屏幕顶部会多一条空行（被删的那行擦空后进了回滚缓冲、行数变多时取回），之后不再增加。
- 选区界面（两个白色手柄 + 两枚白色浮钮）是 termlib 0.1.0 写死的样式，改不了配色；文案已用同名资源覆盖成十种语言；
  手柄落在第 0 列时会被屏幕左缘裁掉一半。彻底改样式要 fork termlib 或等工具链能升到更新的版本（待裁决）。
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
