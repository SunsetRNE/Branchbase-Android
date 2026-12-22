# 归档（`/docs/archive/`）

> **只搬不改的历史。** 这里放「结论已经不再指导当前工作、但还会被引用」的版本记录。
> 判断口径与 `docs/README.md` 一致：**这个结论半年后还会来查吗？** —— 会，但查的是「当时为什么这么定」，
> 而不是「现在该怎么做」。现在的做法在 `docs/specs/`。

## 为什么要有这个目录

`docs/specs/VERSION-NOTES.md` 原本把**规则**和**全部逐版历史**（228 个版本条目 / 9,654 行）放在一个文件里：
改版本号的人要在近万行里找「规则在哪一节」，查历史的人要忍受规则被淹没。2026-12-05 重梳后：

- `docs/specs/VERSION-NOTES.md` = **规则（§一）+ 当前版本（§二 / §三）+ 归档索引（§四）**；
- 历史按版本搬到这里，**正文逐字未改**（条目标题 `### <版本号>`、条目内编号 ①②③、versionCode 流水都原样保留）。

## 现有归档

| 文件 | 内容 | 行数 |
|---|---|---|
| [`VERSION-NOTES-2.0.0.md`](VERSION-NOTES-2.0.0.md) | `versionName` 2.0.0 条目（versionCode 129–423 的主体） | 1,492 |
| [`VERSION-NOTES-1.x.md`](VERSION-NOTES-1.x.md) | `versionName` 1.4.100 → 1.0.22 条目 | 6,309 |
| [`VERSION-CODE-423-129.md`](VERSION-CODE-423-129.md) | `versionCode` 423 → 129 流水（含当时的规则注记与写法样板） | 960 |
| [`VERSION-CODE-540-451.md`](VERSION-CODE-540-451.md) | `version.properties` 注释块里的逐版注记 540 → 451（2026-12-14 压缩该文件时搬出，含行首 `# `） | 170 |

## 怎么查

- 条目按版本**从新到旧**排列，标题就是 `### <版本号>`，直接 `grep -n "^### 1.0.76"`；
- versionCode 流水按码**从大到小**排列，每行以 `- **<码>**：` 开头；
- 流水行尾的「上面 §二 X」指对应的 `versionName` 条目：2.0.0 在本目录的 `VERSION-NOTES-2.0.0.md`，
  1.x 在 `VERSION-NOTES-1.x.md`。
- 归档正文里的相对链接（`xxx-design.md`、`app/src/…`）是按搬出前的位置写的，现在要指 `docs/specs/` 或仓库根，
  点不开；归档不改写，按文件名 grep。

## 引用时怎么写

注释 / 文档要指某个旧版本条目时，写**仓库相对路径 + 版本号**：

- ✅ `docs/archive/VERSION-NOTES-1.x.md` 的 `### 1.0.76`
- ❌ `docs/specs/VERSION-NOTES.md` 1.0.76（条目已不在那里，后来的人 grep 不到）

## 维护

- **每发一版**：把上一版的条目与它的 versionCode 流水挪进这里（只搬不改），并在
  `docs/specs/VERSION-NOTES.md` §四 的索引里加一行。
- 归档文件**不重排、不精简、不改写**：它是历史，改了会让既有引用与 git 历史对不上。
- 归档里的旧规则表述（如「有多少次提交变更多少次版本码」）以现行 `VERSION-NOTES.md` §一 为准。
