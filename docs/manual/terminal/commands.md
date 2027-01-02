# 终端 · 指令手册（实验性）

> 三份手册之一：[指令](commands.md) · [环境](environment.md) · [对照](comparison.md)。
> 状态：首批七条命令已实现（2027-01-01，versionCode 854），真机已验；A 档能力（`toast` / `vibrate` / `share` 等）尚未实现。
> 适用：带终端的 Beta 类包（debug / dev / trial / perfBeta）；正式版没有这些命令。
>
> 本文是命令面的**使用说明**：怎么用、输出长什么样、出错了怎么办。
> 设计与实现背景在 [`terminal-design.md`](../../specs/terminal-design.md) §5.8（能力桥）与 §7（已知边界）；
> 真源是实现 —— `terminal/src/main/java/com/branchbase/terminal/TerminalBridge*.kt` 与接线
> `app/src/terminal/java/com/branchbase/terminal/TerminalBridgeGlue.kt`。
> **命令名、选项、JSON 字段、错误码或退出码一改，就要回头改本文**；`bridge help` 与本文是同一份内容的两种形态，
> §4 的命令一览由 `TerminalManualCommandsTest` 与 `bridge help --json` 逐条核对。

## 1. 这是什么

Branchbase 的终端页里，除了系统自带的命令，还有一组**桥命令**：把 App 自己的能力（仓库、议题、拉取请求、任务记录、剪贴板、通知、打开链接）交给 shell 用。

- 全部是**只读或本机动作**：没有任何一条会改 GitHub 上的数据。
- 两种输出：默认是给人看的文本；加 `--json` 是给脚本看的。
- 命令行的文案是英文，不随界面语言变。

## 2. 三步用起来

1. 装带终端的 Beta 包，并登录账号（`repo` / `issue` / `pr` / `task` 要用）。
2. 首页顶栏点命令行图标（头像左边）打开终端页。第一次打开会问通知权限：`notify` 和会话的常驻通知都要它。
3. 敲 `bridge help`。

## 3. 一分钟上手

```sh
bridge help                          # 命令清单
repo list --limit 5                  # 我的仓库
repo view owner/name                 # 仓库详情
issue list owner/name --state all    # 议题（默认只看 open）
pr view owner/name 12                # 拉取请求详情
task list                            # 任务记录
clip get                             # 读剪贴板
echo "hello" | clip set              # 写剪贴板
notify --title 构建 构建完成          # 发一条通知
open https://example.com             # 交给系统打开
```

## 4. 命令一览

| 命令 | 做什么 | 前提 |
|---|---|---|
| `bridge help [--json]` | 命令清单（`bridge` 不带参数也是它） | — |
| `repo list [--limit N] [--json]` | 当前账号的仓库 | 登录 |
| `repo view <owner/name> [--json]` | 仓库详情 | 登录 |
| `issue list <owner/name> [--state open\|closed\|all] [--limit N] [--json]` | 议题列表 | 登录 |
| `issue view <owner/name> <number> [--json]` | 议题详情 | 登录 |
| `pr list <owner/name> [--state open\|closed\|all] [--limit N] [--json]` | 拉取请求列表 | 登录 |
| `pr view <owner/name> <number> [--json]` | 拉取请求详情 | 登录 |
| `task list [--json]` | 当前账号的任务记录 | 登录 |
| `clip get [--json]` | 读剪贴板里的文本 | 应用在前台 |
| `clip set <text> [--json]` | 写剪贴板；不带文本时读标准输入 | — |
| `notify [--title T] <text…> [--json]` | 发一条通知，点开回到终端页 | 通知权限 |
| `open <url> [--json]` | 交给系统打开链接（只放行 `http(s)`） | 应用在前台 |

## 5. 通用规则

- **选项**：每条命令只认自己那几枚（见上表），不认识的 `--xxx` 是用法错。
  - `--json`：输出 JSON。
  - `--help`：打印这条命令的用法后退出。
  - `--state open|closed|all`：`issue list` / `pr list` 用，默认 `open`。
  - `--limit N`：`repo list` / `issue list` / `pr list` 用，1 到 100，默认 30。
  - `--title T`：`notify` 用。
  - 带值的选项写成 `--state open` 或 `--state=open` 都行。
  - `--` 之后全部按位置参数算（给以 `-` 开头的值用）。
- **位置参数**：
  - 仓库名必须是 `owner/name`（字母、数字与 `._-`）。
  - 编号是正整数。
  - 除 `notify`（多个词用空格连成一句）外，每条子命令的位置参数个数是固定的，多给会报用法错。
- **成功**：数据走标准输出，退出码 0。`clip set` / `notify` / `open` 在文本模式下**不打印任何东西**（没有输出就是成功），`--json` 模式下给 `{"ok":true}`。
- **失败**：错误体走标准错误，退出码非 0（见 §8）。

## 6. 每条命令

### 6.1 `repo`

`repo list` 按 App 仓库列表的顺序给出当前账号的仓库，一次最多 100 个，不翻页。

```sh
repo list
repo list --limit 100 --json
```

- 文本：每行一个仓库，列依次是 `全名  可见性  星数  语言  描述`。
- JSON（每行一个对象）：`full_name` `description` `private` `language` `stargazers_count` `forks_count`。
- 没有推送时间、没有 `fork` 标记 —— 引擎的仓库模型里没有这两个字段。

`repo view <owner/name>` 给一个仓库的详情。

- 文本：多行，`owner` / `visibility` / `default branch` / `license` / `stars` / `push access` / 链接。
- JSON（一个对象）：`full_name` `description` `owner` `owner_type` `private` `fork` `archived` `parent` `default_branch` `license` `stargazers_count` `forks_count` `watchers_count` `push` `url`。

### 6.2 `issue`

`issue list <owner/name> [--state …] [--limit N]`

- 文本：每行一条，列依次是 `编号  状态  作者  日期  标题`。
- JSON（每行一个对象）：`number` `title` `state` `user` `created_at` `labels`。
- **条数可能少于 `--limit`**：列表走的是 GitHub 的 `/issues` 端点，混在里面的 PR 会被滤掉。

`issue view <owner/name> <number>`

- 文本：标题、状态、作者、创建时间、标签、指派人、里程碑、评论数、链接，空一行后是正文。
- JSON（一个对象）：`number` `title` `state` `state_reason` `user` `created_at` `labels` `assignees` `milestone` `comments` `url` `body`。
- 不含评论正文与时间线。

### 6.3 `pr`

`pr list <owner/name> [--state …] [--limit N]`

- 文本与 JSON 的形状同 `issue list`；JSON 字段是 `number` `title` `state` `user` `created_at`。
- 已合并的 PR，`state` 是 `merged`（`--state closed` 与 `--state all` 里能看到）。

`pr view <owner/name> <number>`

- JSON（一个对象）：`number` `title` `state` `merged` `mergeable` `user` `created_at` `base` `head` `head_repo` `url` `body`。
- `mergeable` 可能是 `null`：GitHub 还在算，不是出错。
- 不含评论与时间线。

### 6.4 `task`

`task list` 给当前账号的任务记录（拉取、推送、终端会话等）。

- 文本：每行一条，列依次是 `编号  状态  类型  标题  详情`。
- JSON（每行一个对象）：`id` `title` `kind` `status` `created_at` `updated_at` `finished_at` `progress` `detail`。
  - `kind`：`CLONE` / `PULL` / `PUSH` / `COMMIT` / `PR` / `MERGE` / `SYNC` / `TERMINAL` 等。
  - `status`：`RUNNING` / `SUCCESS` / `FAILED` / `CANCELED`。
  - `created_at` / `updated_at` / `finished_at`：毫秒时间戳；没结束的任务 `finished_at` 是 `null`。
  - `progress`：0 到 100；`-1` 表示进度不确定。

### 6.5 `clip`

```sh
clip get                       # 打印剪贴板里的文本
clip get --json                # {"text":"…"}
clip set "一段文字"             # 写进剪贴板（会覆盖原有内容）
clip set < notes.txt           # 不带文本时读标准输入
clip set -- "-n"               # 以 - 开头的文本：先写 --
```

- `clip get` 只认文本类型的剪贴板内容（图片等读不到），并且**要求应用在前台**（Android 只让有焦点的应用读剪贴板）。
- `clip set` 多个词要加引号；不给文本时读标准输入（这时别加 `--json`：脚本层只在参数恰好是 `set` 时才读标准输入，`clip set --json` 会报「缺文本」）。

### 6.6 `notify`

```sh
notify 构建完成
notify --title 构建 "三处警告，零个错误"
make; notify --title 构建 构建完成     # 长任务跑完提醒
```

- 多个词用空格连成一句。
- 通知走独立频道，点开回到终端页；没给通知权限时回 `NOTIFICATION_DENIED`（退出码 5）。

### 6.7 `open`

```sh
open https://example.com
```

- 交给系统处理（一般是浏览器）。
- 只放行 `http` / `https` 且带主机名的链接；`intent:` / `file:` / `content:` / `javascript:` / `branchbase:` 等一律拒绝（`UNSAFE_URL`，退出码 2）。
- **要求应用在前台**：后台发起会被系统静默拦下，所以页面关掉后用不了，会如实报 `NOT_FOREGROUND`（退出码 5）。

### 6.8 `bridge`

- `bridge help`（或 `bridge`）：英文帮助文本。
- `bridge help --json`：`{"commands":[{"name":"repo","usage":"…"}, …]}`。

## 7. 输出约定

- **文本**：列表一行一条、按列对齐（中文按两列宽算）；标题与描述折成一行，超过 120 列截断并加 `…`。
- **`--json`**：
  - 列表 = **每行一个对象**（JSON Lines），方便 `grep` / `awk` / `wc -l`。
  - 单条（`view` / `clip get`）= 一个两格缩进的对象。
  - 做完了没东西可说的动作 = `{"ok":true}`。
- **错误**：永远是 `{"error":{"code":"…","message":"…"}}`，走标准错误。脚本按 `code` 分支，不要按 `message`（文案会改）。

```sh
repo list --json | grep '"private":true'                        # 私有仓库
issue list owner/name --state all --limit 100 --json | wc -l    # 议题条数
```

## 8. 出错了怎么办

### 8.1 退出码

| 退出码 | 含义 | 会带哪些 `code` |
|---|---|---|
| 0 | 成功 | — |
| 1 | 其它失败（远端 / 引擎 / 未知） | `FORBIDDEN` `RATE_LIMITED` `NETWORK` `ENGINE` `CLIPBOARD_EMPTY` `INTERNAL` |
| 2 | 用法错 | `USAGE` `UNSAFE_URL` |
| 3 | 找不到 | `NOT_FOUND` |
| 4 | 要登录或令牌失效 | `NOT_SIGNED_IN` `UNAUTHORIZED` |
| 5 | 本机动作此刻做不了 | `NOT_FOREGROUND` `NOTIFICATION_DENIED` `BRIDGE_UNAVAILABLE`（设备上没有应用能打开这个链接） |
| 6 | 桥本身不可用 | `BRIDGE_UNAVAILABLE` `BUSY` `BAD_REQUEST` `UNAUTHORIZED_PEER` |

### 8.2 常见问题

| 症状 | 原因 | 怎么办 |
|---|---|---|
| `repo: not found` / `bridge: not found` | 当前 shell 不是 mksh | 桥命令是 mksh 的自动装载函数。别的 shell 里写成 `sh "$HOME/.branchbase/bridge" repo list` |
| 等了约 60 秒才报 `BRIDGE_UNAVAILABLE`（`cannot reach the app bridge`） | 应用进程在后台被系统冻结，没人应答 | 把 Branchbase 的耗电管理设成「完全允许」。冻结期间发出的请求不会补做，要重敲 |
| `NOT_FOREGROUND` | `clip get` / `open` 要求应用在前台且有焦点 | 把终端页切到前台再敲 |
| `NOTIFICATION_DENIED` | 没给通知权限 | 第一次打开终端时会问；拒绝过就去系统设置里开 |
| `NOT_SIGNED_IN` / `UNAUTHORIZED` | 没登录，或令牌失效 | 回 App 登录 |
| `Permission denied`、退出码 126 | 想去直接执行 `$HOME/.branchbase/` 里的脚本 | 应用的数据目录不可执行，脚本只能经 `sh` 跑（桥命令已经替你做了） |
| `CLIPBOARD_EMPTY` | 剪贴板是空的，或里面不是文本 | — |
| `BUSY` | 同时有 4 条桥请求在跑 | 等一下重敲 |
| 个别中文字显示成方框 | 终端字体缺字形（已观察到，原因未查） | 暂不影响命令本身 |

## 9. 已知边界

- **只在 Beta 类包里有**：正式版不带终端模块，也就没有这些命令。
- **只在 mksh（`/system/bin/sh`）里有**；传输靠系统自带的 `nc -U`（toybox），个别 ROM 上可能连不上。
- `repo list` 一次最多 100 个、不翻页，顺序跟随 App。
- `issue view` / `pr view` 不含评论与时间线；`issue list` 的条数可能少于 `--limit`。
- `clip get` 与 `open` 要求应用在前台：页面关掉后靠前台服务保活的会话里用不了。
- 后台被冻结时桥不应答：60 秒后报 `BRIDGE_UNAVAILABLE`，请求不补做。
- 上限：参数 64 个、单个参数 2 MiB、同时 4 条连接、服务端读请求超时 10 秒。
- `$HOME/.branchbase/` 下的脚本由应用在每条会话启动前重写，手改会被覆盖（要改就复制到别处）。
- 首批没有写远端的命令。

## 10. 写脚本时该依赖什么

这一节是对外口径（2027-01-02 用户裁决）。

- **当作稳定的**：命令名与子命令、选项名、JSON 字段名、错误码 `code`、退出码。
- **不当作稳定的**：文本输出的列与格式、`message` 文案、帮助文本、列表顺序（跟随 App）。

推论：写脚本一律加 `--json`，按 `code` 分支，不解析文本。

---

想自己写客户端（不经过 `nc`）的看 [`terminal-design.md`](../../specs/terminal-design.md) §5.8 的协议一段。
