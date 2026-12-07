package com.branchbase.ui.repository

import com.branchbase.ui.profile.CommitMode

/**
 * Git 侧栏该不该在场。**只有一条规则**：提交模式是「本地仓库（Git）」（§5.3 / §7.8 第 1 条）。
 *
 * ## 与旧判定的差别（第三 + 第四轮裁决）
 *
 * 原来这里是「模式 **且** 账号可写」两个条件 ——
 * **无写权限时整枚球不出现**，把只读能力（提交图 / 引用树 / 文件历史 / 工作区的只读视图）
 * 一起藏掉了，而想写的人只看到「什么都没有」，既不知道原因也没有出路。
 *
 * 现在：**权限不再决定侧栏是否存在**。[relation] 只用于「写动作给不给提示」
 * （[GitRailHost.requireWrite]），**参数仍然没有默认值** —— 宿主漏传要编不过，
 * 不是静默降级成「可写」。
 *
 * 抽成纯函数是为了能单测（真机上要看「切模式 / 换仓库后侧栏有没有立刻消失」，
 * 光靠肉眼回归很容易漏）。
 */
@Suppress("UNUSED_PARAMETER")
internal fun showGitRail(mode: CommitMode?, relation: RepoRelation): Boolean =
    mode == CommitMode.LOCAL_REPO
