# 终端命令行模拟（实验性）

> 状态：地基批进行中（2026-12-31）。本文件是设计与进度的唯一真源。
>
> 真源 / 引用者：`terminal/`（模块）、`core/src/pty/`（原生）、
> `app/src/main/java/com/branchbase/ui/home/HomeScreen.kt` 的 `openTerminal`（入口）、
> `app/build.gradle.kts` 的 `terminalInRelease`（通道开关）、
> `app/src/test/java/com/branchbase/terminal/PtyNativeSignatureTest.kt`（JNI 签名钉子）。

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
| 2 | 前台服务（切后台继续跑）/ 多会话 / 额外按键行 / 字体与主题 / 任务页集成 | 未开工 |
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

- 读线程：`poll(PTY 主端, 唤醒管道)` → 可读才 `read` → 喂给模拟器；读到 EOF 后 `waitpid` 取退出码，最后由它自己关主端 fd。
- 写线程：键盘 / 粘贴的字节排队写进 PTY（主线程不被大段粘贴阻塞）。
- 主线程：模拟器回调（按键 / 尺寸 / OSC 52 剪贴板）挂在主 Looper 上。
- 三条收尾纪律（错了会串会话）：
  1. 关页不能靠「关 fd」（另一个线程 `close` 唤不醒阻塞在 `read` 上的线程）→ `finish()` 杀进程组后往唤醒管道写一个字节；
  2. 主端 fd 只由读线程关，写与改尺寸先在锁里看「还开着吗」→ 排队中的按键不会在 fd 号被新会话复用后写进别人的终端；
  3. 回收之后不再按 pid 发信号（pid 号可能被复用）。
- 子进程：fork → 重置全部信号处置与屏蔽字 → setsid → 从端 dup2 到 0/1/2 → 关 3 以上的 fd → chdir → execve；
  任何一步失败都往终端写一行 `what: errno=N` 后 `_exit(127)`。fork 与 exec 之间只做异步信号安全的系统调用。
- 提示符补画（`PromptEraseRestorer`，纯 Kotlin，18 条单测）：mksh 在**列数变化**（改窗口尺寸 → SIGWINCH）时会把提示符那一行
  擦掉却不重画，首屏与每次旋转后终端都空着。读线程认出擦除序列后，把擦除前那一行的原始字节再喂给模拟器一次
  （只给模拟器，不回写 PTY）。三条保守规则：只在改过列数后的 500 ms 窗口里认；擦除后 40 ms 内没有新输出才补；
  整行放得进当前列数才补。mksh 发的其实有两种：**纯擦除**（`\r` + 空格 + 同样多的退格，整行擦空）才补画；
  **先重画行尾再擦**（`\r` + 行尾 + 空格 + 退格，行尾留在屏幕上、光标停在行尾末尾）不补画，只把行跟踪记成重画的那截。
  补画写进模拟器后也要同步行跟踪（`onRestored`）：否则下一次擦除时「擦除前那一行」记的是上一段序列本身，会被判成放不进当前列数 ——
  用户录屏的回归：竖屏 → 横屏 → 再转回竖屏，提示符就没了。

### 5.4 环境

子进程的环境**只有**这十一条，不继承 App 进程的：`HOME`（`<files>/home`）、`PWD`、`PATH`（`/system/bin:/system/xbin`）、
`TERM=xterm-256color`、`COLORTERM`、`LANG`、`TMPDIR`、`ANDROID_ROOT`、`ANDROID_DATA`、`ANDROID_STORAGE`、`EXTERNAL_STORAGE`。
`TERM` 必须给：Android 的 `/system/etc/mkshrc` 在它缺失时会补成 `vt102`。

### 5.5 权限

地基批**不申请任何权限**。批次 2 的前台服务再按需申请 `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` /
`POST_NOTIFICATIONS`（会话在页面关闭后继续活）。

## 6. 门禁与验收

- Rust：`cargo test --offline --lib pty`（5 条：PTY 与退出码 / 环境变量 / exec 失败 / fd 不泄漏 / poll 与唤醒管道）。
- Kotlin：`:app:testStandardDebugUnitTest`（含 `PtyNativeSignatureTest` 4 条、`PromptEraseRestorerTest` 18 条、
  `ModuleDependencyPinTest`、`SilentCatchRatchetTest`）；`:app:compileStandardDebugKotlin`；`assembleStandardDebug`。
- i18n：`tools/i18n/check-i18n.py`（模块自带十种语言，与 `:app` 的语言目录一一对应）。
- 真机冒烟（versionCode 846，`2.3.7-20261231-0446`，本机内核）：首页顶栏命令行图标 → 点开全屏终端 → 首屏提示符可见 →
  `echo hello` 回显与输出正常 → `exit` 后顶栏显示退出码、返回后 shell 被回收 → 长按选中文字（蓝色高亮 +「复制」浮钮）→
  旋转前后内容完整。

## 7. 已知边界

- 会话随页面生灭：旋转与键盘变化不丢（`configChanges`），但页面被系统回收后 shell 不保留（批次 2 的前台服务解决）。
- 这台机器 `Typeface.MONOSPACE` 不等宽，终端按文件加载 `/system/fonts/DroidSansMono.ttf`，失败回落系统等宽；粗体 / 斜体的合成留到批次 2。
- 字体档位、主题色不跟 App 的设置（终端页恒为深色底）。
- mksh 在提示符宽度超过「列数 − 10」时会在提示符后**强制换行**（源码 `x_init_prompt`）：55 列下阈值是 45，
  而本应用的提示符（`:<files>/home $ `）宽 47，所以每条命令之后提示符在上一行、输入在下一行 —— shell 的正常行为。
- 旋转（列数变化）后 mksh 会重画提示符，可能短暂出现两行提示符；再敲一条命令即恢复。补画器不介入这种情况。
- 选区界面（两个白色手柄 + 两枚白色浮钮）是 termlib 0.1.0 写死的样式，改不了配色；文案已用同名资源覆盖成十种语言；
  手柄落在第 0 列时会被屏幕左缘裁掉一半。彻底改样式要 fork termlib 或等工具链能升到更新的版本（待裁决）。
- 未核验：shell 域（uid 2000）能否执行应用 `nativeLibraryDir` 里的二进制；`app_process` 补上 `ANDROID_DATA` 后能否作为 JVM 工具入口。
