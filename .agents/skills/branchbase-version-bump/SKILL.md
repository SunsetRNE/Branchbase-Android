---
name: branchbase-version-bump
description: 在 Branchbase 里改版本号、补版本记录、写提交信息或准备发版时使用。给出 versionName / versionCode / 标准版本号三个号的规则、一次提交要做的五件事、提交信息契约（含 EN 行门禁）与发版动作，并指向 docs/specs/VERSION-NOTES.md §一（唯一正文）与 docs/archive/（旧版本）。
whenToUse: 要动 version.properties、VERSION-NOTES、提交标题里的「（x.y.z / versionCode N）」，或要发 beta / 正式版时。
---

# 版本号变更（Branchbase）

规则正文只有一处：[`docs/specs/VERSION-NOTES.md`](../../../docs/specs/VERSION-NOTES.md) §一。
本 skill 是速查；与那份冲突时以那份为准。

## 三个号

| 号 | 写在哪 | 谁维护 | 是什么 |
|---|---|---|---|
| `versionName` | `version.properties` | 手动 | 对外发布代际（`2.0.1`）：tag、发布页、用户看到的都是它 |
| `versionCode` | `version.properties` | 手动 | 单调递增整数（`449`），Android 用它判新旧 |
| 标准版本号 | 构建期注入 `BuildConfig` | **自动** | `versionName-yyyyMMdd-HHmm-七位哈希`；APK 名与 Android `versionName` 都用它，**不要手写** |

## 一次提交的五件事（按这个顺序）

1. **定版**：普通提交还是发版准备 → 决定 `versionName` 动不动。
2. **`versionCode` +1**。
3. **写记录**：`VERSION-NOTES.md` §二 当前版本条目加一条（改了什么 + **为什么**）；§三 顶部加一行，末尾写「为什么只 +1」。
4. **改 `version.properties`** 的两个值。
5. **提交**：
   - 标题 `type(scope): 中文一句话 —— 补充（<versionName> / versionCode N）`；
   - 正文中文 `①②③` 分点，带实测数字（ms / dp / 条 / 对比度）、端点、钉子测试名；
   - **必须有一行 `EN: <English summary>`**（2026-11-30 起）：CI 的 `commit-msg` 门禁会拦
     （`tools/build/check-commit-en.sh`）；已推送的提交**不改写历史**，在
     `tools/build/release-en-summaries.tsv` 按完整 SHA 补录；`[bot]` 作者跳过。

先文档、后值：文档写错还能改，`version.properties` 推上去就是别人眼里的既成事实。

## `versionName` 什么时候动（判断口径，不是死规则）

| 问自己 | 是 → |
|---|---|
| 用户能不能一眼看出这是新一代（整体风格 / 交互范式换掉了）？ | 抬主版本（先例：2.0.0 = 整体风格更新） |
| 是不是一批能单独对外讲的新能力（成体系，不是零散修复）？ | 抬次版本（先例：1.2 / 1.3 / 1.4） |
| 只是把已发的一版修好 / 收尾 / 发正式版？ | 抬修订位（先例：2.0.0 → 2.0.1） |
| 都不是 | 不动，`versionCode` +1 就够 |

- 拿不准就**不动**：抬早了比抬晚了贵（抬了就得发版，发版就要签收）。
- 一个版本号里攒到「自己讲不清这一版是什么」就该发一版（2.0.1 已 25 单，在该切的边缘）。
- 1.0.x–1.4.x 的旧用法（次版本 = 特性批次、修订位 = 发布序号，到过 1.4.100）**不回头改**。

## `versionCode` 规则

- **只涨不退**、不复用。
- **进 `main` 的每个提交 +1**：纯文档、只改版本号、修复提交都算（447 修 446 就是 +1），一次发布也算一次。
- **手动维护，不与 commit 数对齐**（现在 462 个提交 / 449），别去「修正」它。
- **跳号要写原因**；并发会话撞号时取更大的那个，并在提交正文说明。
- 外部计划 / 工单里的 `VC 418`、`M2 418` **不是** versionCode。

## 发版

- Beta：`build-beta.yml` → tag `v<标准版本号>-beta`；正式版：`build-release.yml` → tag `v<versionName>`。
- 发布页完整双语，英文逐条取自提交 `EN:`（不机翻）；附件清单读 `tools/build/variants.json`；时间基准 UTC+8。
  细节见 [`docs/specs/BUILD-NOTES.md`](../../../docs/specs/BUILD-NOTES.md) §八 / §十。
- 发版后把上一版的条目与它的 versionCode 流水挪进 `docs/archive/`（**只搬不改**），并在 §四 索引加一行。

## 查旧版本

| 找什么 | 在哪 |
|---|---|
| 当前版本（2.0.1） | `docs/specs/VERSION-NOTES.md` §二 / §三（424 → 449） |
| 2.0.0 条目 | `docs/archive/VERSION-NOTES-2.0.0.md` |
| 1.4.100 → 1.0.22 条目 | `docs/archive/VERSION-NOTES-1.x.md` |
| versionCode 423 → 129 | `docs/archive/VERSION-CODE-423-129.md` |
| 129 之前 | `git log -p version.properties` |

引用旧条目时写**归档路径 + 版本号**（`docs/archive/VERSION-NOTES-1.x.md` 的 `### 1.0.76`），
不要写「`VERSION-NOTES.md` 1.0.76」—— 条目已不在那里，后来的人 grep 不到。

## 拿不准时

- 不确定该不该抬 `versionName` → **不抬**，只 +1 `versionCode`，提交正文写一句「待裁决：是否抬版本」。
- 不确定该不该 +1 `versionCode` → **+1**（每个进 main 的提交都 +1 最不容易撞号）。
- 不确定条目怎么写 → 照 §二 最近一条的写法；三个经典样板在 §一.9（分点式 / 功能型 / 工程治理型）。
- 同一工作区有别的会话在提交 → 开工前 `git log --oneline -5` + 看 §三 最新一行；只 `git add` 自己的文件。
