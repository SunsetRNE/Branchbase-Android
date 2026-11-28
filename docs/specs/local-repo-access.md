# 本地仓库：仓库来源分类与过滤规则

> 适用：设置 → 本地仓库 →「拉取仓库」选择列表（`RepoPickerSheet`）。
> 数据源：`GET /user/repos?per_page=100&affiliation=owner,collaborator,organization_member&sort=pushed&direction=desc`
> 实现：`RepoItem.access` + `repoAccessKindOf()`（`ui/repository/RepoAccessKind.kt`，纯函数）
> 状态：2026-11-28 落地

## 一、为什么列表里会有「别人的私有复刻」

`/user/repos` 返回的不是「我的仓库」，而是**我能访问的仓库**，来源只有三种（`affiliation`）：

| affiliation | 含义 |
|---|---|
| `owner` | 仓库的 owner 就是我（个人或我拥有的组织？不，组织仓库归 `organization_member`） |
| `collaborator` | 我被邀请协作，或对仓库有显式权限 |
| `organization_member` | 仓库属于我加入的组织（含**团队授权**得到的权限） |

GitHub 的 **fork 不会继承父仓库的协作者列表**。因此：

> 「我是私有仓库 A 的协助者，别人 fork 了 A，我却在列表里看到那个 fork」
> 不等于「fork 继承了 A 的协作关系」。它出现在列表里，说明**我对 fork 本身也有访问权**：
> fork 属于我加入的组织、或我被加为该 fork 的协作者、或它是公开 fork。

当前实现没有隐藏这类仓库，而是把它们标成「复刻」，并提供「不含复刻」过滤；
默认仍展示，因为「我能访问」是事实，隐藏会让人以为没权限。

## 二、来源分类矩阵（`repoAccessKindOf`）

| 条件（按优先级） | 分类 | 说明 |
|---|---|---|
| `owner.login == 我` | **账号持有** `OWNER` | 个人账号或我拥有的仓库 |
| 不是 owner，`permissions.push == true`，`owner.type == User` | **协助者** `COLLABORATOR` | 被邀请协作的个人仓库 |
| 不是 owner，`permissions.push == true`，`owner.type == Organization` | **团队** `TEAM` | 组织成员 / 团队授权（也包含组织仓库的外部协作者，见 §四） |
| 其余（能读、不能写） | **只读** `READ_ONLY` | 公开仓库；只有 read 权限的私有仓库 |

派生字段：`RepoItem.access`（新）、`ownerType`、`isFork`、`pushedAt`、`isPrivate`。
`RepoRelation`（写权限判定）不变，两者职责分开：**分类只用于展示/筛选，不参与门控**。

## 三、分组与过滤矩阵

### 分组（「全部」视图）

1. **已在本地**（按目录名匹配，置顶；同一个仓库不再出现在下面各组）
2. **账号持有仓库**
3. **协助者身份仓库**
4. **团队身份仓库**
5. **只读可访问**

组内按 `pushedAt` 倒序（服务端已排，客户端做稳定兜底）。

### 过滤

| 控件 | 行为 |
|---|---|
| 全部 / 账号 / 协助 / 团队 / 只读 | 按 `access` 过滤；非「全部」时保留组头，本地仓库仍带「已在本地」徽标 |
| 搜索 | `owner/repo` 子串，大小写不敏感 |
| 不含复刻 | 过滤 `fork == true`；默认关（保留可见性） |
| 数量 | 无过滤时「共 N 个 · 按最近推送排序」；有过滤时「N 个匹配」 |

## 四、已知边界

1. **组织成员 vs 组织仓库的外部协作者**：仅凭仓库 JSON 分不出（都表现为
   `owner.type=Organization` + `permissions.push`）。要精确区分需要 `read:org` +
   `/user/orgs`（或 `/orgs/{org}/members/{login}`），当前统一归入「团队」。
2. **100 条上限**：`per_page=100` 且无翻页；第 101 个仓库不会出现。
3. **私有复刻**只靠 `fork` 标记；父仓库关系（`parent`）没有取，暂不做「来源父仓库」展示。
4. **排序依赖服务端**：Rust 的 `Repository` 模型不带 `pushed_at`，选择列表改用
   `RustBridge.getJson(MY_REPOS_PATH)` 的原始 JSON 解析，避免客户端排序拿到空串。

## 五、后续精确化（待做）

- 取 `/user/orgs`（或缓存 org 列表）后，把「团队」拆成「组织成员 / 团队授权 / 外部协作者」；
- 超过 100 条时按 `Link` 头翻页；
- 若产品决定默认隐藏「他人复刻」，把「不含复刻」改成默认开启并记住选择（`SettingsKeys`）。
