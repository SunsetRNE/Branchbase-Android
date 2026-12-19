<!-- 状态：批次 1–6 已落地并推送；D12（前台弹详情 / 后台发通知）已推送（versionCode 620）；D13 / D14（事件 level 与 HIGH 渠道、独立的「检查重大事件」）已落地（待提交、真机验收）。2026-12-16 口头裁决已齐，见 §1。 -->

# 更新清单（feed）· 设计说明

> 更新弹窗 / 通道 / 维护公告 / 自动更新 / 重大事件推送 —— 五件事是**一套机制、五个出口**：
> 一份远端清单（feed）+ 一个纯函数判定 + 五个渲染出口（弹窗 / 公告条 / 系统通知 / 设置页 / 引导页）。
>
> 清单仓库 `SunsetRNE/branchbase-feed` 已建，发布流水线在写。批次进度见 §11。

## 1. 裁决台账

| # | 事项 | 裁决 |
|---|---|---|
| D1 | 形态 | 合并成一套机制，不做五个功能 |
| D2 | 通道 | 按**包名锁死**（界面带小锁图标）；切换通道 = **并排安装** |
| D3 | 通道页露出 | 正式 + Beta 两个包；dev / test / perf 不露出 |
| D4 | 「正式发布下的测试版」 | **不新增包名**；测试包内加「更新节奏」偏好：跟随每次提交（默认）/ 跟随正式发布 |
| D5 | 自动更新 | 默认**拉起系统安装器**；「静默安装」借 Shizuku / Stellar，按 Shizuku API 接一次 |
| D6 | 清单存放 | 独立公开仓库 `SunsetRNE/branchbase-feed`；`builds` 由发版流水线**即时**写入 |
| D7 | 推送 | 定时拉取 + 本地通知，不做实时推送 |
| D8 | 定时 | 正式版默认 6 小时、测试版默认 1 小时；9 档可选（§7） |
| D9 | 强制更新 | `minSupported` 字段保留（不填 = 不强制） |
| D10 | 维护公告 | 不设总开关；阻断级不可关闭 |
| D11 | 引导页 | 登录成功后的 `LoggedInGate` 加一格「是否追更」 |
| D12 | 重大事件怎么送达 | **前台（界面可见）检查到直接弹详情；后台（界面不可见）才发系统通知**（2026-12-16 真机验收后口头裁决：通知栏链路有效，但用户正看着界面时不该先收一条通知） |
| D13 | 事件的重要度 | 清单 `events[].level`：`critical` 走 **HIGH** 渠道（横幅弹出），其余走 DEFAULT；缺省 `info`（2026-12-16 口头裁决） |
| D14 | 手动查事件 | 设置页加**独立的「检查重大事件」**按钮：只查事件，有就直接弹详情；「检查更新」不再弹事件（2026-12-16 口头裁决） |

待确认（不阻塞前几批）：

| # | 事项 | 建议 |
|---|---|---|
| O1 | 老用户升级后要不要补弹追更引导 | 不补：默认不追更，设置里可开（§5.5） |
| O2 | 自动更新默认档 | 关（只在用户点「立即更新」时下载） |

## 2. 现状：能复用什么、什么不能改

### 2.1 积木

| 能力 | 位置 | 怎么用 |
|---|---|---|
| 下载 + 进度通知 + 装 APK | `:downloader`（`DownloaderRuntime` / `DownloadActions`） | `enqueue(DownloadRequest(… sha256 = …))`；引擎按 `sha256` 校验，不符 = `CHECKSUM_MISMATCH`；`installApk()` 拉起系统安装器 |
| 签名指纹 | `ui/profile/SigningVerify.kt` | 两把钥匙的指纹已钉死（`RELEASE_FINGERPRINT` / `BETA_FINGERPRINT`）；`signatureFingerprint(context)` 读本机 |
| 根层提示宿主 | `MainActivity.kt` 的 `HighlightCrashNoticeHost()` | 更新弹窗照它挂（`LoggedInGate` 整层）；公告条要占位，挂在门里切换器之上 |
| 登录后引导门 | `ui/auth/CommitModeGuide.kt` 的 `LoggedInGate` / `GateRoute` | 加一格 `UpdateGuide` |
| 设置树 | `SettingsKeys.kt` + `SettingsRow.kt` 六种行型 + `SubPage` 枚举 | 加键、加 L2 页 |
| 变体注册表 | `tools/build/variants.json` + `variant-matrix.py` | 生成清单里的包名 / 文件名 |
| 本地登记 | `core/LocalPrefs.kt` 的 `STATE_FILE` | 「已推过的事件」「不再显示的公告」等去重状态 |

### 2.2 硬约束

1. **通道 = 包名 + 签名**。正式版 `com.branchbase`（release 钥匙），Beta `com.branchbase.beta`（beta 钥匙）。跨通道不能覆盖安装，只能并排装。
2. **Beta 每次 push `main` 都发一版**，而 versionCode 是每个提交 +1。测试包的更新提示不能弹窗，只能发通知，且由拉取间隔限频。
3. **没有推送服务，也不保证有 GMS**。「推送」只能是定时拉取 + 本地通知。
4. **普通应用不能静默安装**。`PackageInstaller` 每次提交都要用户确认；免确认的只有系统 / 特权安装器（shell）。所以「静默安装」必须借 Shizuku / Stellar 的 shell 身份。
5. **设置只有两级**（L1 → L2），L2 不能再挂 L3。9 档间隔这类长枚举用抽屉承载（落地为底部面板 `ModalBottomSheet`）。
6. **i18n 门禁 100%**（默认中文 + 9 种语言）。新文案必须同批补齐。
7. **设置文件只放纯设置小标量**（`core/AppPrefs.kt`）。清单缓存与去重状态不进 `ui_settings.xml`。

## 3. 清单（feed）

### 3.1 仓库与发布

- 仓库：`SunsetRNE/branchbase-feed`（公开）。根目录 `feed.json` 是**唯一真源**。
- 发布：GitHub Pages（仓库自带 `pages.yml`，把 `feed.json` 放进 `_site/` 部署）。
- App 取：`https://sunsetrne.github.io/branchbase-feed/feed.json`（CDN、带 ETag）。
- 仓库 README 写清 schema 与「怎么发一条公告」。

### 3.2 结构

```json
{
  "schema": 1,
  "updatedAt": "2026-12-16T02:30:00+08:00",
  "releases": {
    "v2.2.8": {
      "publishedAt": "2026-12-16T02:30:00+08:00",
      "notes": { "zh": "…", "en": "…" },
      "url": "https://github.com/SunsetRNE/Branchbase-Android/releases/tag/v2.2.8"
    },
    "v2.2.7-20261216-0130-80d6834-beta": { "…": "…" }
  },
  "builds": {
    "com.branchbase": {
      "channel": "stable",
      "tracks": {
        "stable": {
          "versionCode": 612,
          "versionName": "2.2.8",
          "minSupported": 0,
          "release": "v2.2.8",
          "url": "https://github.com/SunsetRNE/Branchbase-Android/releases/download/v2.2.8/Branchbase-2.2.8-20261216-0230-abc1234-arm64-v8a.apk",
          "size": 34567890,
          "sha256": "…"
        }
      }
    },
    "com.branchbase.beta": {
      "channel": "beta",
      "tracks": {
        "prerelease": { "versionCode": 609, "release": "v2.2.7-20261216-0130-80d6834-beta", "…": "…" },
        "stable": { "versionCode": 606, "release": "v2.2.8", "…": "…" }
      }
    }
  },
  "announcements": [
    {
      "id": "maint-20261216",
      "level": "maintenance",
      "block": false,
      "title": { "zh": "…", "en": "…" },
      "body": { "zh": "…", "en": "…" },
      "from": "2026-12-16T22:00:00+08:00",
      "until": "2026-12-17T02:00:00+08:00",
      "packages": ["com.branchbase", "com.branchbase.beta"],
      "url": "https://…"
    }
  ],
  "events": [
    {
      "id": "event-20261220",
      "level": "critical",
      "title": { "zh": "…", "en": "…" },
      "body": { "zh": "…", "en": "…" },
      "at": "2026-12-20T10:00:00+08:00",
      "until": "2026-12-27T10:00:00+08:00",
      "packages": ["com.branchbase"],
      "url": "https://…"
    }
  ]
}
```

| 字段 | 语义 |
|---|---|
| `builds.<包名>.channel` | `stable` / `beta` / `dev` / `test` / `perf`，只作展示；查找一律按**包名** |
| `builds.<包名>.tracks.<轨道>` | `stable` = 正式发布里的那个 APK；`prerelease` = Beta 预发布里的那个。正式包只有 `stable`，四个测试包两条都有 |
| `versionCode` / `versionName` | 与 `BuildConfig` 同口径 |
| `minSupported` | 本包、所选轨道里低于它的构建**必须**更新；0 或缺省 = 不强制 |
| `release` | 这条轨道出自哪场发布（`releases` 的键，= 发布页 tag） |
| `url` / `size` / `sha256` | release 附件的下载地址、字节数、小写 hex 摘要 |
| `releases.<tag>.notes.zh` / `.en` | 发布页正文按 `## English` 与 `## 中文（权威）` 切开；切不开时整页正文存两份 |
| `releases.<tag>.url` | 发布页，弹窗里「查看完整说明」用 |
| `releases.<tag>.publishedAt` | 发布页的发布时间 |
| `announcements[].level` | `info` / `maintenance` / `critical`，只影响语气 |
| `announcements[].block` | true = 不可关闭、不看追更开关 |
| `from` / `until` | 展示时间窗（ISO-8601 带时区）；`until` 缺省 = 长期 |
| `events[].at` / `until` | 到 `at` 才推；过 `until` 不再补推（缺省 = 一直可推） |
| `events[].level` | `critical` = 紧急事件，通知走 HIGH 渠道（横幅弹出）；缺省或别的值 = 普通事件，走 DEFAULT（D13） |
| `packages` | 目标包名数组；缺省 = 全部 |
| `{zh, en}` | App 按界面语言取（`zh*` → zh，其余 → en），缺一个回落到另一个 |

### 3.3 轨道

测试包同时出现在正式发布（5 条腿）和 Beta 预发布（4 条腿）里，「更新节奏」偏好决定看哪条轨道：

| 偏好 | 轨道 | 节奏 |
|---|---|---|
| 跟随每次提交（默认） | `prerelease`，没有则回落 `stable` | 每次 push `main` 一版 |
| 跟随正式发布 | `stable` | 只在正式发版时更新 |

正式包只有 `stable` 一条，不显示这个偏好。

### 3.4 容错

- 解析失败、缺 `builds`、字段类型不对 → **保留上一份好清单**，不清空、不抛异常。
- 未知字段忽略；`schema` 比 App 认识的大时仍按已知字段解析。
- 清单是**不可信输入**：只当数据用。更新包的信任锚是 App 里钉死的签名指纹（§6）；公告 / 事件的 `url` 一律交给系统浏览器打开，不在应用内打开。

### 3.5 谁写

- 机器（§8）只改 `builds` / `releases` 与顶层 `updatedAt`，读改写、按 sha 重试，绝不碰别的键。
- `releases` 按 tag 存发布页正文：同一场发布的所有包共用一份，写入时只留 `builds` 里引用到的 tag（不按包复制、不堆积）。
- 人（GitHub 网页编辑器或 git）写 `announcements` / `events` / `minSupported`。

## 4. App 侧

### 4.1 归属：先在 `:app`

按 `modules-design.md` §0.1 的先例（仓库列表搬主 Tab 先在 `:app` 内落地）。理由：判定要读 `BuildConfig`、签名指纹、设置 prefs、`LoggedInGate`，全是壳才知道的东西；现在抽模块得先发明一排注入端口，没有第二个调用方。

边界仍按可抽模块的形状留：

- 判定层（`core/update/`）是纯 Kotlin：不 import Compose、不碰 `Context`、不读 `R`、不读 prefs；
- 渲染层（`ui/update/`）只用设置树既有的六种行型与 `Primer`；
- 壳只接线：主界面宿主、`SubPage` 枚举加一项、`LoggedInGate` 加一格、`BranchbaseApp` 排周期任务。

将来要做「不带自更新的 edition」，再抽 `:update`。

### 4.2 文件

| 文件 | 负责 |
|---|---|
| `core/update/UpdateFeed.kt` | 清单模型 + `org.json` 解析（容错） |
| `core/update/UpdateDecide.kt` | 纯函数 `decide(feed, local, now, manual)` |
| `core/update/UpdateStore.kt` | 拉取（ETag / 代理 / 超时）、缓存落盘、读写设置与本地登记 |
| `core/update/UpdateRuntime.kt` | 进程内单一真源（`StateFlow`），设置页与宿主共用 |
| `core/update/UpdateInstall.kt` | 下载（`:downloader`）、安装前包名与签名校验、拉起系统安装器 |
| `core/update/UpdateChannel.kt` | 通道：当前通道、面板两行（纯函数） |
| `core/update/UpdateNotes.kt` | 弹窗正文取提交列表、链接文字规整、发布时间格式化（纯函数） |
| `core/update/ShizukuInstaller.kt` + `UpdateInstallerBinder.kt`（手写 Binder，不是 AIDL） | 静默安装（UserService） |
| `core/update/UpdateWorker.kt` | WorkManager 周期拉取 + 发通知 |
| `ui/update/UpdateHost.kt` | 宿主：阻断公告 / 更新弹窗（`LoggedInGate` 整层）+ 公告条（门里切换器之上占一格） |
| `ui/update/UpdateSettingsScreen.kt` | 设置 L2 页「更新」 |
| `ui/update/UpdateGuideScreen.kt` | 引导页 |
| `ui/update/UpdateNotifications.kt` | 系统通知 |

### 4.3 拉取与缓存

- `HttpURLConnection`（与 `SigningVerify.kt` 同一套）：`If-None-Match` 命中 304 即用缓存；超时 10s；UA `Branchbase/<versionCode>`。
- 代理：走 `gitProxy(context)`（与 Rust 侧同一份设置）；未设置走系统默认。
- 缓存：清单原文落 `filesDir/update_feed.json`；etag / 上次拉取时间 / 去重集合落 `LocalPrefs.STATE_FILE`。
- 前台节流：距上次拉取不足所选间隔就不拉。**但进程刚起、还没判定过时，先按缓存算一遍**：后台周期任务可能刚拉过，强制更新 / 公告 / 事件的结论不能因为「间隔内不重复拉」而丢掉；已经判定过就不再按缓存重算（否则刚关掉的阻断公告会被缓存复活）。
- 失败：记日志，不动缓存，不打扰用户。

### 4.4 判定

```kotlin
fun decide(feed: UpdateFeed?, local: UpdateLocal, nowMs: Long, manual: Boolean = false): List<UpdateSurface>
```

`UpdateLocal` = 本包名、versionCode、追更、节奏、间隔、自动更新、安装方式、事件推送、「稍后」过的版本码、不再显示的公告 id、已推过的事件 id。`UpdateSurface` 是密封接口：`BlockingAnnouncement` / `Announcement` / `UpdatePrompt`（`forced = true` 即强制更新）/ `UpdateNotice` / `EventPush`。

按顺序：

1. **阻断公告**：`block == true`、在时间窗内、命中包名 → 出。不看追更。
2. **强制更新**：本包、所选轨道 `minSupported > versionCode` → 出。不看追更。
3. **普通更新**：本包、所选轨道 `versionCode > versionCode`，且（追更开 或 `manual`），且没对这个版本点过「稍后」：
   - 正式包 → `UpdatePrompt`；
   - 测试包 → `UpdateNotice`（通知，不弹窗）。
4. **公告**：非阻断、在时间窗内、命中包名、没被「不再显示」→ 出。不看追更。
5. **事件**：追更开、事件推送开、`now >= at`、未过 `until`、没推过、命中包名 → 出。「追更」关掉后不推事件（那一行写的是「关闭后不弹更新、不推事件」，事件推送的开关只在追更开着时出现）。

同屏只出一个对话框（取上面顺序里的第一个）；公告条可以与对话框并存。`manual = true`（「检查更新」）：第 3 条忽略追更与「稍后」记忆，测试包也弹对话框；宿主只取 `UpdatePrompt`。**「检查更新」不推事件**（D14）：事件由独立的按钮（纯函数 `activeEvents`：到点、没过期、命中包名，不看开关与「已推过」）或自动检查 / 后台推送触发。

自动更新开着且网络满足时，第 3 条不弹窗，直接下载（§6.6）。

### 4.5 出口总表

| 出口 | 触发 | 形态 | 用户能做什么 |
|---|---|---|---|
| 阻断公告 | 拉取后 | 对话框，不可关 | 「知道了」「了解更多」 |
| 公告条 | 拉取后 | 主界面顶部细条 | 点开看全文 / 「不再显示」 |
| 强制更新 | 拉取后 | 对话框，不可关 | 「立即更新」「去下载页」 |
| 更新弹窗 | 拉取后（仅正式包） | 对话框 | 「稍后」「立即更新」「查看完整说明」 |
| 事件详情 | 前台拉取（界面可见）、手动「检查重大事件」、点事件通知 | 对话框 | 「知道了」「了解更多」 |
| 系统通知 | 测试版更新：后台或前台拉取；重大事件：仅后台拉取（界面不可见） | 通知栏 | 点开进 App |
| 设置页 | 用户 | L2 | §5.4 |
| 引导页 | 首次登录后 | 一屏两卡 | 「追更」「以后再说」 |

## 5. 各出口

### 5.1 更新弹窗

- 标题「发现新版本 2.2.8」，下面两行小字：工程码「当前 → 新」与新版本的发布时间（设备时区，取 `releases[…].publishedAt`）—— 同一个版本号底下有好几个构建，只写版本号分不清新旧（2026-12-16 真机验收，用户裁决）。
- 正文取 `releases[轨道.release].notes.<语言>` 里的**提交列表**一节（`### 代码提交描述引用` / `### Commit description references` 之后、贡献者之前），用 `MarkdownBody` 渲染，限高可滚；找不到这一节就整段原样显示。清单里的 `notes` 仍是发布页正文的一整区，弹窗不显示开头的说明与渠道表（渲染器不认表格）。
- 提交列表的链接文字带反引号（`` [`哈希`](提交页) ``），`MarkdownBody` 把反引号之间的内容一律当代码、整段不再解析，链接会漏成原文；渲染前先去掉链接文字里的反引号（`plainLinkLabels`）。`MarkdownBody` 本身不认表格、`<details>` 与链接文字里的行内代码，Issue 评论等处共用，另行处理。
- 「稍后」记下这个版本码，同一版本不再弹。
- 「立即更新」→ §6。
- 「查看完整说明」→ 系统浏览器打开 `releases[轨道.release].url`。
- 只在**已进入主界面**之后弹（不打断登录与引导）；阻断公告与强制更新不受此限。
- 强制更新没有「稍后」，但**必须**留「去下载页」（系统浏览器打开 `releases[轨道.release].url`）—— 验签不过或装不上的用户不能被卡死。

### 5.2 维护公告

- 阻断（`block`）：对话框，只有「知道了」（和可选的「了解更多」），点外面不关闭；「知道了」只关这一次，下次拉取时它还在时间窗内会再出。
- 非阻断：主界面顶部细条（`LoggedInGate` 里切换器**之上**占一格，把主界面顶下去，不盖页面自己的顶栏）；点开看全文（对话框：「知道了」/「不再显示」，有 `url` 再给「了解更多」）；「不再显示」把 id 记进本地登记。
- 语气：`level` = `critical` 红、`maintenance` 橙、其余蓝（细条上的图标颜色）。
- 阻断公告与强制更新在登录后的引导期间也出；普通公告条等进了主界面（`visibleSurfaces(surfaces, mainActive)`）。同屏只出一个对话框，公告条可以与对话框并存。

### 5.3 系统通知

- 四条 channel：`branchbase_updates`（更新，DEFAULT）、`branchbase_updates_alert`（更新横幅提醒，HIGH）、`branchbase_events`（普通重大事件，DEFAULT）、`branchbase_events_urgent`（紧急事件，HIGH，横幅弹出）。
- **App 偏好落在通知上**（2026-12-18 用户裁决，字段见 `SettingsKeys` 的 `notif_*` 四键）：横幅开 → 测试版更新走 `branchbase_updates_alert`，关 → 走 `branchbase_updates`；锁屏与静默逐条通知生效（`setVisibility` / `setSilent`），测试版更新与两类事件都跟着走。静默开着时即使渠道是 HIGH 也不响不震不弹（`setSilent` 的官方语义是「不管渠道的重要度、声音、振动」）。
- **重要度跟着事件的 `level` 走**（D13）：`level = critical` → `branchbase_events_urgent`；其余 → `branchbase_events`。紧急事件另起一条渠道而不是把老渠道抬上去 —— 渠道的重要度只在首次创建时定下，之后重建同名渠道改不了（系统只接受用户自己改），已装的包要立刻生效只能换 id。API 26 以下没有渠道，紧急事件用单条通知的 `PRIORITY_HIGH` 兜底。
- 测试版更新：标题「测试版有新版本」，点开进 App。
- 事件：标题 = `title.<语言>`，正文 = `body.<语言>`；点开进 App 看详情，有 `url` 再给「了解更多」。
- 权限：API 33+ 要 `POST_NOTIFICATIONS`，复用 `:downloader` 的 `NotificationPermission`。未授权就不发，也不弹权限请求；只在引导页选了「追更」或设置里打开事件推送时请求一次。
- 去重（纯函数 `pendingPushes`）：事件 id 没推过、测试版更新的版本码高于已通知过的那个。**发不出去的不记「已推过」**（没授权、渠道被用户在系统设置里关掉、`notify` 抛异常），授权之后下一次拉取还会再出。
- **重大事件按界面可见性分流**（D12）：
  - 「界面可见」= 进程里有已经 `onStart` 的 Activity（`BranchbaseApp` 的生命周期回调数个数；周期任务单独把进程拉起来时没有 Activity，自然算后台）。
  - 可见：事件不进通知，直接排进 `UpdateRuntime.openedEvents` 详情队列，宿主一次弹队头一条；**真的画出来那一刻才记「已推过」**（`markEventShown`）—— 排了队没画出来（进程被杀）的事件下次拉取还会再出。测试版更新的通知不受影响，照发。
  - 不可见：发通知，记「已推过」（与原来一致）。
  - 队列只在内存里；同一条事件只排一次（`withQueuedEvent`），点通知进来走的也是这个队列 —— 前台排了队还没弹、后台又发了通知，再点通知不会弹两遍。后台已经发过通知的事件记了「已推过」，前台检查不会再排一遍。
- 事件通知带事件 id（`EXTRA_EVENT_ID`）拉起 App，`MainActivity` 交给 `UpdateRuntime.openEvent`，宿主画详情对话框（与公告详情同一套）；有 `url` 再给「了解更多」，只认 `https://`，交给系统浏览器。
- 测试版更新一条通知整条替换（不按版本堆）；事件一条事件一条。渠道每次发之前都重写名称与描述（与下载通知同一条理由：渠道名要跟界面语言走）。

### 5.4 设置页「更新」

L1 在「关于与诊断」组加一行 `NavRow`「更新」（`SubPage.Update`）。L2 页三组：

| 行 | 行型 | 键 | 默认 | 出现条件 |
|---|---|---|---|---|
| 追更 | `SwitchRow` | `update_follow` | 关 | 始终 |
| 更新节奏 | `ChoiceRow` | `update_track` | `EVERY_COMMIT` | 追更开 且 测试包 |
| 定时检查 | `NavRow` → 底部面板（9 行 `ModeOptionRow`） | `update_check_interval` | 正式 `HOUR_6` / 测试 `HOUR_1` | 追更开 |
| 重大事件推送 | `SwitchRow` | `update_events_push` | 关 | 追更开 |
| 检查重大事件 | `ActionRow` | — | — | 追更开 |
| 自动更新 | `ChoiceRow`（关 / 仅 Wi-Fi / 始终） | `update_auto` | `OFF`（O2） | 追更开 |
| 静默安装 | `SwitchRow` / `DisabledNavRow`（共用组件 `SilentInstallRow`） | `update_silent_install` | 关 | 更新页：追更开 且 自动更新 ≠ 关；设备特权页：始终（自动更新关着时画成禁用行） |
| 通道 | `NavRow`（`statusChip` = 锁图标 + 通道名）→ 底部面板 | 不落盘 | 本包 | 始终 |
| 检查更新 | `ActionRow` | — | — | 始终 |
| 当前版本 | `InfoRow` | — | `BuildConfig.STANDARD_VERSION` | 始终 |

- 追更关 → 依赖它的行**不出现**（不是置灰）：关掉后入口消失、开关行留着是正常的（`modules-design.md` §0.7）。
- 静默安装：`Shizuku.pingBinder()` 通且已授权才给开关；服务没运行 → `DisabledNavRow`，原因「Shizuku / Stellar 未运行」，出路是打开管理器（Stellar 与 Shizuku 都装了就把选择交给系统）；运行但未授权 → 出路是 `Shizuku.requestPermission()`。状态跟着 Binder 生死与授权结果自己刷新，用户从管理器回来不用重进页面。
- 2026-12-17（[`settings-design.md`](settings-design.md) §二十七）：这一行抽成共用组件 `SilentInstallRow`，在「更新」与「设备特权」两页各画一次 ——
  看似两个开关，实际是同一个：读写都走运行时真源 `UpdateInstallRuntime`，落盘键只有 `update_silent_install` 一个。
  自动更新关着时静默安装不生效：更新页那一行照旧不出现；设备特权页画成禁用行（原因 + 「去设置」跳更新页）。
  「自动更新」也收进同一个运行时真源 —— 在更新页关掉它时，设备特权页那一行要立刻变成不可用。
- 锁图标用 `BranchbaseIcons.Filled.Lock`。
- 定时检查 9 档：半小时 / 1 / 3 / 6 / 12 / 24 / 72 小时 / 一周（7 天）/ 一个月（30 天）。
- 手动检查的结果贴着这一行反馈：有更新 → 走 §5.1 弹窗；没有 → 「已是最新版本」；拉不到 → 「获取失败」（用语按 `settings-design.md` §6.1）。
- 「检查重大事件」（D14）：忽略间隔、追更与事件推送开关、「已推过」登记 —— 只看事件此刻是否到点、没过期、命中本包。有事件 → 直接弹详情（画出来照常记「已推过」）；没有 → 那一行提示「暂无重大事件」；拉不到 → 「获取失败」。「检查更新」不推事件；进主界面时的自动检查与后台周期任务照旧。
- 键在 `SettingsKeys.kt` 集中声明，枚举落盘存 `name`；「已推过」「不再显示」「稍后」等状态进 `LocalPrefs.STATE_FILE`。
- 这一页**不画行间分隔线**：整页是一张不带线的卡（2026-12-16 真机验收，用户裁决「干脆保持第二张图」）。

### 5.5 引导页「是否追更」

`LoggedInGate` 从两格变三格：`Guide`（提交模式）→ `UpdateGuide` → `Main`（`GateRoute` 深度 0 / 1 / 2，`Main` 保持 `heavyFirstFrame`）。

- 触发：`update_follow_asked` 缺键。
- 形态：标题 + 两张入口卡（「追更」/「以后再说」），与提交模式引导同一套 `LoginEntryCard`。不预勾任何东西。
- 「追更」：写 `update_follow = true`、`update_follow_asked = true`、排上周期任务；通知未授权就申请一次。
- 「以后再说」：写 `update_follow = false`、`update_follow_asked = true`。
- 返回键与提交模式引导一致（「再按一次退出」）。
- 新增账号流程不到这里，键已落盘也不会再问。
- 老用户（**这个包装得比追更引导上线早**而 `update_follow_asked` 缺键）：不弹，写成「已问过、不追更」（O1）。判据不能用 `brand_moment_played`：品牌时刻在首次安装的第一次启动就播完了，新用户登录时它已经是真（落地时改掉）。

### 5.6 通道

- 当前通道 = 清单里 `builds.<本包名>.channel`；取不到按包名后缀兜底，再取不到显示「未知通道」。**不落盘**。
- 通道面板固定两行（正式 + Beta，D3）：
  - 本包那一行：选中 + 锁图标，说明「随安装包锁定」。
  - 另一行：说明「并排安装 · 版本（工程码）」，点它 = 取 `builds.<另一个包名>` 的对应轨道（正式那一行取 `stable`，Beta 那一行取 `prerelease`）→ §6。
  - dev / test / perf 包：两行都不是当前通道，都可点。
  - 另一个通道在本机已装的版本码不低于清单里的版本：不下载，只提示「已装的是最新版本」。
- 装完两个 App 并存；新 App 首次启动走它自己的引导。

## 6. 下载、校验与安装

1. **下载**：`:downloader`。`DownloadRequest(id = "update:<包名>:<versionCode>", url, fileName, title, mimeType = "application/vnd.android.package-archive", sizeHint = size, sha256 = sha256)`。引擎已按 `sha256` 校验，不符 = `CHECKSUM_MISMATCH`。落点是 `getExternalFilesDir(null)/downloads`。
   下载行为逐环节写日志，tag `[下载]`（2026-12-19 用户裁决，versionCode 703）：入队 / 重复入队 / 开始（从头还是续传）/ 每 10% 一行进度（已下、总量、用时、均速）/
   跳转（只记 host）/ 响应（HTTP 状态码、总量）/ 完成（用时、均速、sha256 有没有校验、落盘位置）/ 失败（分类码、已下、用时）/ 取消 / 重试。
   模块不能反过来依赖 `:app` 的 Logger，所以由 `DownloaderConfig.downloadLog` 注入；日志里不写整条地址与异常原文（地址可能带签名参数）。
   原先这个模块一条日志都不写 —— 38 MB 的更新包下了 11 分钟，是网络慢还是应用慢，日志里无从判断（2026-12-19 日志）。
2. **签名校验**（安装前 App 再查一遍）：`PackageManager.getPackageArchiveInfo(file, GET_SIGNING_CERTIFICATES)` 取指纹：
   - 同包更新：必须等于本机指纹；
   - 跨通道并排安装：必须等于目标通道那把（stable → `RELEASE_FINGERPRINT`，其余 → `BETA_FINGERPRINT`）。

   不符 → 删包、记日志、告诉用户「安装包校验失败」。
3. **系统安装器**（默认）：走 App 现有的 `installDownloadedApk`（里面是 `DownloadActions.installApk`；没授「安装未知应用」就先跳 `unknownSourcesSettingsIntent`）—— 授权引导全 App 只有一份。
   三种结局（已交给系统安装器 / 拉起失败 / 没有「安装未知应用」授权）各写一行日志，tag `[SystemInstaller]`（2026-12-19 用户裁决，versionCode 702）——
   原先这一段整个是静默的：静默安装两档都失败之后，日志里只剩「改用系统安装器」，交给安装器了没有、为什么没交到，一行都查不到。
   授权页从 Activity 拉时不带 `NEW_TASK`（设置页叠在本应用的任务上，按返回直接回到这里）；拿不到 Activity 时（更新链路传的是 application context）
   补上 `FLAG_ACTIVITY_NEW_TASK` —— 不带的话 `startActivity` 当场抛 `AndroidRuntimeException`，授权页在更新链路里从来没开过
   （2026-12-19 用户裁决，versionCode 705）。日志写「已请求拉起授权页」而不是「已拉起」：不抛异常 ≠ 页面出来了，
   应用在后台时系统（API 29+）会静默拦下这次拉起 —— 这一条没修。
4. **静默安装**（`update_silent_install`）：Shizuku UserService 以 shell 身份安装；这一刻不可用（没运行 / 没授权 / 绑定超时 / 调用失败 / `pm` 报失败）就退回系统安装器。
5. **何时自动拉起安装器**：只在「下载完成」那一刻。App 启动时发现已下载的包**不**自动拉起。
6. **自动更新**：三档 —— 关 / 仅 Wi-Fi（`!networkMetered(context)`）/ 始终；开着且网络满足、判定出本包更新 → 直接下载，不弹窗。同一个构建只自动发起一次（`update_auto_downloaded` 记 `包名:版本码`）；强制更新与手动检查不自动下载。
7. **切到后台时的下载横幅**（2026-12-19 用户裁决，versionCode 706）：有任务在跑、应用从前台切到后台、且**实际没上岛**时弹一次横幅，并记一行日志（tag `[下载通知]`）。
   - 触发：App 侧 `core/update/BackgroundDownloadNotice` 在最后一个可见的 Activity 不可见后等 1 秒再确认（Activity 重建、旋转、快速切回来都会让「可见数」瞬时归零，那一瞬不算切后台）；
     弹不弹由 `:downloader` 的 `DownloaderRuntime.onAppBackgrounded` 判断 —— 依赖方向不变，App 侧不碰通知。
   - 四道闸门（每道都记一行）：没有在跑的任务 → 收手（不记）；**上岛已生效**（`islandEffective`：开关开着、有可用扩展、只有谷歌那条路时还要系统放行提升）→ 不弹；
     「横幅」或「静默」开关关着 → 不弹；通知权限未授予或总开关被关 → 不弹。
   - **每个任务只弹一次**（重新入队 / 重试算新的一次）；同一刻弹一条，固定通知 id，新的一次顶掉上一次。
   - 内容：一个任务 → 标题「下载在后台继续」，正文「<任务标题> · 42% · 12.3 MB / 38.0 MB」（排队中则是「排队中，轮到时自动开始」）；
     多个任务 → 标题「N 个文件在后台下载」，正文给正在下载的那条。
   - 渠道：复用「下载完成提醒」（HIGH），不为它再开第三条用户可见的开关；`onlyAlertOnce` 关掉，否则同 id 替换时第二次不弹。

### 6.1 Shizuku / Stellar

- 依赖 `dev.rikka.shizuku:api` + `dev.rikka.shizuku:provider` 13.1.5（版本进 `libs.versions.toml`；Apache-2.0，登记 `THIRD-PARTY-NOTICES.md`），manifest 配 `ShizukuProvider`。
  Maven Central 上的坐标是 `dev.rikka.shizuku`（包名 `rikka.shizuku`）；旧写法 `moe.shizuku` 已不在中央仓。
- Stellar（`roro2239/Stellar`，MPL-2.0）内置 Shizuku 兼容层且默认开启，同一套代码两边可用；**真机各验一次**（待做）。
- 用 UserService，**不用**已弃用的 `newProcess()`。用户服务按**类名**被加载，R8 要 keep。
- `UserServiceArgs` 必须设 `processNameSuffix`：API 13.1.5 在 `bindUserService` 打包参数时要求它非空
  （`Objects.requireNonNull(processName, "process name suffix must not be null")`）。漏设就在客户端抛 NPE、
  绑定失败、静默安装永远退回系统安装器（2026-12-17 真机日志，versionCode 649 修复）。
- 接口手写（`UpdateInstallerBinder.kt`），不用 AIDL：SDK 里的 `aidl` 是 x86-64 的 Linux 二进制，本机（arm64）跑不了（aapt2 有原生 arm64 的覆盖，aidl 没有），一开 `buildFeatures.aidl` 本机就编不过。只有两个方法，协议与 AIDL 生成的 Stub / Proxy 相同（客户端 `writeInterfaceToken` + `transact`，服务端 `enforceInterface` + 回包）。
- 用户服务里做什么：跑 `core/update/SilentInstallCommand.kt` 的那条命令（root 档同一条），返回原话：
  `cat '<包>' | pm install -r --user 0 -S <字节数>`。
  为什么是**管道**：下载落在 `getExternalFilesDir`（FUSE，`u:object_r:fuse:s0`），system_server 按路径读会被 SELinux 拒
  （2026-12-18 真机日志：`System server has no access to read file context u:object_r:fuse:s0`，root 与 adb 两档都因此退回系统安装器；versionCode 675 改成流式 `-S`）。
  675 不够：标准输入直接重定向到安装包（`< '<包>'`）时，那个 fd 经 binder 交给 system_server 之前，内核 `binder_translate_fd()` 的
  `security_binder_transfer_file()` 先按 SELinux 问「system_server 能不能用 / 读这个标签的文件」，答不上来就整笔事务拒掉
  （2026-12-19 真机日志，versionCode 699：两档都报 `cmd: Failure calling service package: Failed transaction (2147483646)`，Java 侧没跑到；
  versionCode 701 改成管道）。管道没有文件标签，`adb install` 走的就是这条；路径只由 shell / root 自己打开。
  不用 `PackageInstaller` 会话的原因：会话提交后的结果要靠 `IntentSender` 送回，而用户服务进程不是正常的 App 进程、收不到广播；`pm install` 是同步的。
  那个进程里 `Application` 不会创建，App 的单例都没有初始化 —— 用户服务不碰它们。
- 壳侧（`ShizukuInstaller`）：绑定（主线程，本地 45 秒超时）→ 在 IO 线程上做一次阻塞调用 → 解绑并销毁（非守护模式；协程被取消也解绑）。
  可用性：`Shizuku.pingBinder()`；授权：`checkSelfPermission()`；申请：`requestPermission()`；状态由 Binder 生死与授权结果的监听器自己刷新。
- 绑不上有三条路，各自都要留一行日志（versionCode 654）：`bindUserService` 抛异常、连上之前就断开（服务端没把用户服务拉起来，或那个进程起来又退了）、
  本地超时。日志带上服务端 `Shizuku.getVersion()` / `getUid()`；`pm install` 成功也写一行。
  本地超时比服务端的 30 秒长：服务端到点会先回调断开，本地留得长才收得到那条断开。
- APK 落在 `getExternalFilesDir`：shell / root 读得到（真机），但 **system_server 按路径读不到**（FUSE 上下文，2026-12-18 真机）。
  所以不再需要「经 Binder 传 `ParcelFileDescriptor`」那条备选 —— 传 FUSE 上的 fd 本身就会被内核按 SELinux 拒（见上）。

### 6.2 root 静默安装与「安装方式」（2026-12-17 · 用户裁决）

- 通道顺序 **root > adb（Shizuku / Stellar）> 系统安装器**，由纯函数 `installOrder(preferred, rootUsable, adbReady)` 给；
  每一档失败只是顺延到下一档，最后落到系统安装器。
- **root**：`su -c "cat '<路径>' | pm install -r --user 0 -S <字节数>"`（管道，超时 60 秒）。可用性 = `RootAccess.isUsable()`：
  总开关开 + 被动检测到 root + 管理器已授权（`core/root/RootAccess.kt`，规范 `settings-design.md` §二十七）。
- **adb**：用户服务里 `sh -c "cat '<路径>' | pm install -r --user 0 -S <字节数>"`（管道）。
  两条通道跑的是 `silentInstallCommand()` 的**同一条命令**，都固定 0 号用户 —— 不装到 999 / 998 / 997 等分身用户目录。
- **「安装方式」卡片槽**（「更新」页，静默安装开着才出现）：自动 / root / adb / 系统安装器四档单选，落盘 `update_install_method`。
  没手动调过 = 自动落在当前可用的最高一档；手动调过以用户选的为准，那一档不可用时顺延。
- 「安装方式」面板里另有一个开关「应用不在前台时直接拉起安装器」（§6.3，2026-12-19 用户裁决）：默认关，落盘 `update_install_background_direct`。
- 包名与签名的校验（§6.2 的 `verify`）在两条通道之前，root 不绕过。
- 真机待验：root 通道；adb 通道（Shizuku 与 Stellar 各一次）；`--user 0` 在**已分身安装过（999）**的设备上的实际行为；versionCode 701 的管道改法（两档各一次）。

### 6.3 应用不在前台时怎么拉起安装器（2026-12-19 · 用户裁决）

「安装方式」面板里加一个开关「应用不在前台时直接拉起安装器」，**默认关**，落盘 `update_install_background_direct`。

| 应用此刻 | 开关 | 行为 |
|---|---|---|
| 在前台 | — | 照旧直接拉起（`installDownloadedApk`，授权引导全 App 只有一份） |
| 不在前台 | 关（默认） | 横幅 + 通知栏「安装」按钮；点按钮拉起安装器 |
| 不在前台 | 开 | 全屏意图直接拉起安装器 |
| 不在前台 | 开，但没授予「全屏通知」 | 按「关」那套走；开关旁给「去授权」入口 |

- **为什么后台不能照旧**：API 29+ 起应用在后台时 `startActivity` 会被系统静默拦下（705 只补了 `NEW_TASK`，拦下这条没修）；Toast 也没有人收。
- **更新包的「下载完成」通知由 App 接管**：`:downloader` 的完成通知在服务里立刻发，早于包名与签名校验；安装按钮不能在校验之前出现。
  壳注入 `takeOverFinishedNotification`（按任务 id 前缀 `update:` 认），更新任务成功时模块不发，校验之后由 `UpdateInstallNotifications` 发。
  校验失败、静默安装成功在后台也各发一条（Toast 没人收）。失败通知仍由模块发 —— 原因只有它知道。
- **安装按钮用普通 `PendingIntent`**：点通知属于用户操作，系统放行从后台拉起。全屏意图只在「开」那一档另挂。
- **全屏意图要用户单独授权**：清单声明 `USE_FULL_SCREEN_INTENT`；API 34+ 上非电话 / 闹钟类应用默认不授予，要用户在系统设置里给应用开「全屏通知」。
  没授予时 `setFullScreenIntent` 只会退化成横幅，所以按「关」那套走并给去授权的入口（`ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`）。
- **没有「安装未知应用」授权时**：按钮与全屏意图都先跳授权页，回来再点一次。
- **通知权限被拒 / 总开关被关**：什么都不发，只记一行日志。
- 渠道：横幅开时走 `branchbase_updates_alert`（HIGH），否则 `branchbase_updates`；锁屏 / 静默跟随「设备与权限」里的通知偏好。日志 tag `[SystemInstaller]`。
- 这个开关跟着「安装方式」面板的显示条件走（追更开着、自动更新不是关、静默安装开着）。

## 7. 定时拉取

- WorkManager `PeriodicWorkRequest`（`androidx.work:work-runtime-ktx` 2.12.0，新依赖），约束 `NetworkType.CONNECTED`，`enqueueUniquePeriodicWork("branchbase-feed", …)`。
- 间隔 = `update_check_interval`；WorkManager 下限 15 分钟，最低档半小时没问题。
- `UpdateWorker.schedule(context)` 是唯一入口，启动时（`BranchbaseApp.onCreate`）、追更开关变化时、改间隔时都调它：追更关 → `cancelUniqueWork`；追更开 → 入队。
  间隔没变用 `KEEP`（冷启动时正在跑的那一轮不能被自己顶掉 —— 进程本来就是为跑这一轮才起的）；间隔变了才 `UPDATE`（保留原入队时间，改的是「多久一次」）。
  已排的间隔记在 `LocalPrefs.STATE_FILE`（`update_scheduled_interval`）。
- Worker：拉清单 → `decide` → 发通知（事件、测试版更新）→ 记「已推过」。走 `UpdateRuntime.background` —— 进程里开着界面时，宿主那份状态一并跟上（界面可见时事件直接弹详情，不发通知）；**后台不自动下载**（规格 §6.6 的自动更新只在前台拉取时发起）。
- 拉不到就当这一轮没发生：不拿旧清单发通知，也不重试。
- 前台：进主界面后按同一间隔节流拉一次，供弹窗 / 公告条用。
- 已知：国产 ROM 会压后台周期任务，用户「强制停止」后不再跑。后台通知是尽力而为，可靠的是前台检查。

## 8. 发版流水线

- `tools/build/variant-matrix.py` 加 `--format feed`：从注册表产出每个包名、通道、签名、轨道（`stable` / `prerelease`）与 APK 文件名。
- 新脚本 `tools/build/feed-update.py`：用 Contents API 读改写清单仓库的 `feed.json`，带 sha、409 重试 3 次，只动 `builds` / `releases` 与 `updatedAt`（`releases` 只留被引用到的 tag）。
- 两条流水线的 `5 publish` 在「类型判定发布」之后各加一步（`env: FEED_TOKEN: ${{ secrets.FEED_TOKEN }}`）：Beta 写 `prerelease` 轨道，正式版写 `stable` 轨道。失败 → `::warning`，**不阻断发版**。
- 手动补写：`.github/workflows/feed-sync.yml`（`workflow_dispatch`）从 Releases 重建 `builds` —— 回填历史、换 token 时用。
- 钉子：`tools/build/variants-test.sh` 加断言 —— `--format feed` 的条目与发布附件清单一一对应、轨道名合法。
- token：细粒度 PAT，只授清单仓库 `Contents: Read and write`，存 App 仓库的 Actions secret `FEED_TOKEN`（已存）。过期后 `builds` 停更，公告 / 事件不受影响。

## 9. 文案与 i18n

约 45 个新键：默认 `values/strings.xml`（中文）+ `values-en`，其余 8 种语言（ru / ja / ko / id / fr / es / ar / zh-Hant）**同批补齐**，否则 CI 与两条发版流水线的 i18n 门禁会红。

用语按 `settings-design.md` §6.1（`已开启` / `未开启` / `未设置` / `检查中…` / `获取失败`）。清单里的正文只带 zh / en，不进资源。

## 10. 测试与钉子

| 测试 | 钉住 |
|---|---|
| `UpdateDecideTest` | 表驱动：强制 / 普通 / 测试版安静 / 公告时间窗边界 / 事件去重与过期 / 追更关（含关掉后不推事件）/ `manual` / 轨道缺失回落 / 引导期间只出阻断公告与强制更新 / 自动更新直接下载 / `pendingPushes`（推过的不再推、只推更高的版本码、弹窗与自动下载不发通知）/ 事件详情队列去重 / `activeEvents`（手动检查只看时间窗与包名）/ `level` 只认 `critical` |
| `UpdateFeedParseTest` | 缺字段、类型错、未知字段、`schema` 更大、坏 JSON → 不抛异常、返回 null；事件 `level` 缺省 `info`、只认 `critical` |
| `UpdateNotesTest` | 弹窗正文只留提交列表（中英两区标题、缺节回落整段）、发布时间换算到给定时区、解析失败返回 null |
| `UpdateChannelTest` | 当前通道取清单 / 包名兜底 / 未知；两行里本包锁着、另一个通道取哪条轨道 |
| `UpdateInstallTest` | 任务 id、文件名（必须是 `.apk`，否则兜底）、摘要去前缀 |
| `ShizukuInstallerTest` | `pm install` 的输出怎么判成功（只认单独一行 `Success`） |
| `BackgroundNoticeTest`（`:downloader`） | 切到后台的横幅说什么（无任务不弹 / 单任务带进度 / 多任务报数量）、四道闸门与只弹一次、渠道与 `onlyAlertOnce` |
| `SilentInstallCommandTest` | 两档共用的安装命令拼法（管道：`cat '<路径>' | pm install -r --user 0 -S <字节数>`，路径不作为 `pm` 的参数、也不重定向成它的标准输入） |
| `SettingsSpecTest`（并入） | 键集中声明、枚举存 `name`、无裸行、无写死色值、返回目标唯一 |
| `UpdateWiringTest` | 宿主挂在门的整层并按是否进主界面分流、追更引导夹在两格之间且两张卡都落盘、老用户判据、公告条在切换器之上、设置入口与二级页、键集中声明、周期任务（启动排一次 / 开关与改档重排 / 后台不自动下载）、通知权限只在两处申请、事件通知点开看详情、事件前台直接弹详情 / 后台才发通知（界面可见性、画出来才记已推过、追更关掉不推事件）、「检查更新」不推事件、紧急事件走 HIGH 渠道、系统安装器的三种结局都写日志、授权页从非 Activity 的 context 拉起带 NEW_TASK、切到后台的下载横幅有防抖、更新包在后台完成时发通知、更新包的完成通知由 App 接管、后台直接拉起默认关且未授权给去授权 |
| `tools/build/variants-test.sh`（并入） | `--format feed` 条目与附件清单一一对应、轨道名合法 |
| `tools/build/feed-update-test.sh`（新增，进 CI） | 只动 `builds` / `releases` / `updatedAt`、不回退、保留 `minSupported`、发布页正文不堆积、409 重试、双语切分 |
| 真机 | 弹窗 / 强制更新 / 公告条 / 通知 / 引导页 / 并排安装 / 系统安装器 / Shizuku 静默（Stellar 另验） |

## 11. 落地顺序

| 批 | 内容 | 验收 |
|---|---|---|
| 1 | 清单仓库（`feed.json` 初版 + Pages）+ `--format feed` + `feed-update.py` + 两条流水线步骤 + `feed-sync.yml` | 手动跑 `feed-sync` 后 Pages 地址能取到 5 个包 |
| 2 | App：`core/update`（模型 / 拉取 / 判定）+ 设置页 + 手动「检查更新」+ 更新弹窗 | 单测 + 真机手动检查 |
| 3 | 维护公告（细条 / 阻断）+ 引导页；宿主上移到 `LoggedInGate` 整层（阻断公告与强制更新在登录 / 引导期间也出） | |
| 4 | 自动下载 + 系统安装器 + 通道抽屉（并排安装） | |
| 5 | WorkManager 周期拉取 + 通知（测试版更新 / 事件） | 代码已落地，待提交与真机验收 |
| 6 | Shizuku / Stellar 静默安装 | 代码已落地，待提交；真机（Shizuku 与 Stellar 各一次） |
| 7 | 事件按界面可见性分流（D12）：前台直接弹详情，后台才发通知 | 已推送（versionCode 620）；真机验收要一条新的测试事件 |
| 8 | 事件 `level` 与 HIGH 渠道（D13）、独立的「检查重大事件」（D14） | 单测 + 真机（紧急事件的横幅通知要一条没推过的事件或清数据） |

## 12. 已知边界

- 后台通知受 ROM 后台管控影响，不是实时推送；后台周期任务只发通知，不自动下载。
- 前台排队等弹的事件详情只在内存里（不落盘）：排了队还没画出来时进程被杀，这条事件下次拉取还会再出（前台再弹或后台再通知）。
- 跨通道只能并排安装（包名与签名都不同）。
- 「静默安装」依赖 Shizuku / Stellar 正在运行且已授权；每次开机要重新拉起。本机构建（`cc-mem`）会停掉 Stellar，验收前要重新拉起它。
- 静默安装成功后系统会替换本包并杀掉 App 进程（同包更新时），所以「已安装」那句提示在同包更新时通常看不到；并排安装时看得到。
- Pages CDN 有缓存（分钟级）：发版后清单里的新版本最多晚几分钟可见。
- 清单体积：发布页正文按 tag 只存一份、只留被引用到的，稳态约几十 KB（2026-12-16 实测：正式版 2.2.0 + Beta 2.2.7 共 64 KB）。
- onnx edition 的包 `publish: false`，不会出现在清单里；将来发布时流水线会自动带上。
- 节奏选「跟随正式发布」的测试包，若本机版本码高于正式轨道，不会提示降级。
- 清单在公开仓库：被改的后果是公告说错话、更新包验签不过、外链指到别处。
