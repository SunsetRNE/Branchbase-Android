# 终端 · 对照手册（实验性）

> 三份手册之一：[指令](commands.md) · [环境](environment.md) · [对照](comparison.md)。
> 状态：2027-01-02。Branchbase 一栏只写已实现并验过的；没做的按裁决标「A 档 / B 档 / 不做 / 未裁决」，不是承诺。
> 适用：带终端的 Beta 类包（debug / dev / trial / perfBeta）；正式版没有终端。
>
> 本文回答三个问题：这里能做什么、不能做什么、为什么。参照物是 Termux（应用 uid 下最成熟的终端模拟器）
> 与 root 类应用（能拿到 root 或 shell 身份的终端）。
> 依据：Branchbase 侧来自真机探针与实现（[`terminal-design.md`](../../specs/terminal-design.md) §3、§4、§7）；
> Termux 侧来自 2026-12-31 对 Termux 应用源码（master `e61a5bec`，0.118.0，targetSdk 28）、官方 wiki 与 termux-packages 的调研，材料不在仓库里；
> Termux:API 的命令名取自 termux-api-package 仓库的 `scripts/` 目录（提交日期 2026-11-30）。

## 1. 总体对照

| 能力 | Branchbase 终端 | Termux | root 类应用 |
|---|---|---|---|
| 身份 | 应用自己的 uid（`untrusted_app`，无 capability） | 应用自己的 uid | root（uid 0）或 shell（uid 2000） |
| shell | 系统 mksh + toybox | 自带完整的 Linux 用户环境（bash、zsh 等可装） | 同 Termux，或系统 shell |
| 包管理 | 没有 | `pkg` / `apt`，2264 个包（2026-12-31 调研时） | 同 Termux，root 下更多 |
| 编译器与语言运行时 | 没有 | gcc、clang、python、node、rust、go 等 | 同 Termux |
| Git 命令行 | 没有；经能力桥 `repo` / `issue` / `pr` 走 App 自己的引擎 | `git` 包 | 同 Termux |
| ssh 客户端 | 不在计划内 | `openssh` 包 | 同 Termux |
| 系统命令（`pm` `settings` `dumpsys` `input` 等） | 应用 uid 下失效；L4 特权模式未开工 | 同样受安卓权限限制，要 shell 身份的用不了 | 可用 |
| 文件系统 | 只有应用私有目录（`$HOME`、`$TMPDIR`） | 私有目录 + 共享存储（`termux-setup-storage`） | 全盘 |
| App 能力（剪贴板、通知、打开链接、分享、震动、设备信息等） | 能力桥：已有 `clip` `notify` `open`，其余在 A 档 | Termux:API 插件 | 各自实现 |
| 后台运行 | 前台服务 + 常驻通知；受厂商耗电管理冻结影响 | 前台服务 + 唤醒锁；同样受厂商限制 | 同 Termux |
| 多会话 | 有（最多 8 条活着的） | 有 | 取决于应用 |
| 提示符 | 自带约定（退出码、路径、分支、语义色） | 默认提示符，可自己改 `PS1` | 自定义 |
| 额外按键行 | 有（16 键、粘滞 Ctrl / Alt、横屏可拖） | 有，可自定义 | 有 |
| 选区复制粘贴 | 有 | 有 | 有 |
| root（`su`） | 没有 | 设备 root 后可用（`tsu`、`sudo`） | 有 |

## 2. 为什么这里没有包管理

- 安卓从 Android 10 起禁止 targetSdk ≥ 29 的应用执行自己数据目录里的文件（W^X）。Termux 停在 targetSdk 28 来绕过，代价是上不了 Play。
- Branchbase 的 targetSdk 是 35，不走这条路。包管理、用户自装程序、ssh 客户端都不在计划内。
- 所以这里的「可玩性」来自**能力桥**：把 App 自己的能力交给 shell 用，而不是把系统命令搬进来。

## 3. App 能力：Termux:API 逐条对照

Termux:API 是 Termux 的插件，把安卓 API 以 `termux-*` 命令暴露给 shell。Branchbase 的能力桥是同一个范式。

状态含义：

| 状态 | 含义 |
|---|---|
| 有 | 已实现并验过 |
| A 档 | 已裁决先做，尚未实现 |
| B 档 | 要运行时权限或写远端，按口径归入，单独立项 |
| 不做 | 属于 root 类能力（改系统设置等），已裁决不做 |
| 未裁决 | 还没定 |

| Termux:API | 做什么 | Branchbase | 说明 |
|---|---|---|---|
| `termux-clipboard-get` / `-set` | 读、写剪贴板 | 有 | `clip get` / `clip set` |
| `termux-notification` | 发通知 | 有 | `notify` |
| `termux-open-url`（termux-tools） | 交给系统打开链接 | 有 | `open`，只放行 `http(s)` |
| `termux-toast` | 浮层提示 | A 档 | `toast` |
| `termux-vibrate` | 震动 | A 档 | `vibrate` |
| `termux-share` | 分享 | A 档 | `share` |
| `termux-battery-status` | 电池状态 | A 档 | `battery` |
| `termux-telephony-deviceinfo` | 设备信息 | A 档 | `device` |
| `termux-wifi-connectioninfo` / `-scaninfo` | 网络信息 | A 档 | `net` |
| `termux-download` | 下载 | A 档 | `download` |
| `termux-notification-list` / `-remove` / `-channel` | 列出、撤掉通知，通知频道 | A 档 | `notify` 扩展 |
| `termux-location` | 定位 | B 档 | 要定位权限 |
| `termux-camera-info` / `-photo` | 相机 | B 档 | 要相机权限 |
| `termux-microphone-record` | 录音 | B 档 | 要麦克风权限 |
| `termux-contact-list` | 通讯录 | B 档 | 要通讯录权限 |
| `termux-call-log` | 通话记录 | B 档 | 要通讯录、通话权限 |
| `termux-sms-inbox` / `-list` / `-send` | 短信 | B 档 | 要短信权限 |
| `termux-fingerprint` | 指纹 | B 档 | 要生物识别权限 |
| `termux-tts-engines` / `-speak` | 语音合成 | B 档 | 语音类 |
| `termux-speech-to-text` | 语音转文字 | B 档 | 要麦克风权限 |
| `termux-telephony-call` | 拨号 | B 档 | 要拨号权限 |
| `termux-telephony-cellinfo` | 基站信息 | B 档 | 要定位权限 |
| `termux-saf-create` / `-dirs` / `-ls` / `-managedir` / `-mkdir` / `-read` / `-rm` / `-stat` / `-write` | 读写用户选定的目录 | B 档 | 要用户选目录 |
| `termux-storage-get`、`termux-setup-storage`（termux-tools） | 共享存储 | B 档 | 要存储权限 |
| `termux-brightness` | 屏幕亮度 | 不做 | 改系统设置 |
| `termux-volume` | 音量 | 不做 | 改系统设置 |
| `termux-wallpaper` | 壁纸 | 不做 | 改系统设置 |
| `termux-wifi-enable` | 开关 Wi-Fi | 不做 | 改系统设置 |
| `termux-api-start` / `-stop` | 起停 API 服务 | 未裁决 | |
| `termux-audio-info` | 音频信息 | 未裁决 | |
| `termux-dialog` | 弹窗 | 未裁决 | |
| `termux-open`（termux-tools） | 交给系统打开文件 | 未裁决 | |
| `termux-infrared-frequencies` / `-transmit` | 红外 | 未裁决 | |
| `termux-job-scheduler` | 定时任务 | 未裁决 | |
| `termux-keystore` | 密钥库 | 未裁决 | |
| `termux-media-player` | 播放媒体 | 未裁决 | |
| `termux-media-scan` | 扫描媒体库 | 未裁决 | |
| `termux-nfc` | NFC | 未裁决 | |
| `termux-sensor` | 传感器 | 未裁决 | |
| `termux-torch` | 手电筒 | 未裁决 | |
| `termux-usb` | USB | 未裁决 | |

A 档里还有几项在 Termux:API 里没有对应命令，它们是 Branchbase 自己的：`go`（打开 App 自己的页面）、`task view`、`task wait`，议题与 PR 的评论和文件列表。

## 4. 已裁决的方向（2027-01-02）

- **顺序**：先做 A 档；A 档稳定后再做 B 档与 root。
- **A 档**：只读或本机动作、不要新权限。包括 `toast` `vibrate` `share` `battery` `device` `net` `download` `go`、
  `notify` 扩展（常驻、进度、动作、list、remove）、`task view` 与 `task wait`、议题与 PR 的评论和文件列表。
- **B 档**：要运行时权限或写远端。包括定位、相机、麦克风、通讯录、短信、指纹、语音；写 GitHub（建议题、评论、建 PR）；读写用户选的目录。每条单独立项。
- **root 类**：`su`、改系统设置、装卸别的应用、截屏、注入按键、读别的应用数据，不做。
  对应方案里的 L4「特权模式」：经 Shizuku 以 shell uid 2000 开会话，`am` `pm` `settings` `dumpsys` `input` `screencap` 都能用；
  默认关、显式开、有留痕。未开工，要用户点头。
- **不在计划内**：包管理、用户自装程序、ssh 客户端。随包 git 另议，之前的裁决是排在终端之后再说。

## 5. 边界与未核验

- Termux 一栏是 2026-12-31 的调研结论，材料不在仓库里；Termux 版本变化可能让它过时。
- Branchbase 的探针只在一台机（OnePlus PJD110 / Android 16 / ColorOS）上做过；别的 ROM 上「能用 / 不能用」的清单可能不同。
- L4 特权模式没有实现，「未开工」不是承诺。
- 表里的 A 档、B 档、未裁决是方向，不是排期。
