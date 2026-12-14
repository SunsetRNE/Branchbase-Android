package com.branchbase.translate.rail

import com.branchbase.translate.TranslatePageSnapshot

// ───────────────────────── 稳定标识（与界面语言无关，可进日志） ─────────────────────────

/** 这个宿主在 `RailContribution.hostId` 里的名字。 */
const val TRANSLATE_HOST_ID = "translate"

/** 页面身份（壳侧 `TranslateBubbleSession.pageKey` 的取值；`null` = 未知页面）。 */
const val PAGE_README = "README"
const val PAGE_ISSUE = "ISSUE"
const val PAGE_PULL = "PULL"
const val PAGE_RELEASE = "RELEASE"
const val PAGE_RELEASE_PREVIEW = "RELEASE_PREVIEW"

/** ② 组件段的组件 id。 */
const val COMPONENT_DATA = "translate.data"
const val COMPONENT_SETTINGS = "translate.settings"
const val COMPONENT_ACTIONS = "translate.actions"
const val COMPONENT_IMAGES = "translate.images"
const val COMPONENT_CODE_GUARD = "translate.code-guard"
const val COMPONENT_SHARDS = "translate.shards"

/** 组件页里的子页 id（「设置」组件页 → 目标语言十档，563）。 */
const val SUB_TARGET_LANGUAGE = "translate.settings.target-language"

/** ③ 动作段的动作 id（日志 key）。 */
const val ACTION_RETRY = "retry"
const val ACTION_CLEAR = "clear"

/** ① 握柄段的固定件 id。 */
const val FIXED_TRANSLATE_THIS_PAGE = "translate.this-page"

/** 收起态握柄上的失败徽标 id。 */
const val BADGE_FAILED = "translate.failed"

/**
 * 「代码块多」的判据：候选文本里代码与链接的字符占比达到这个值才声明「代码保护」。
 *
 * 0.3 是「代码块明显占版面」的经验起点（README 的安装段落通常在 0.2–0.5 之间）；
 * 纯文字页几乎为 0。写在这里而不是调用处，是为了让 [translateRailComponentIds] 保持纯函数可单测。
 */
const val CODE_GUARD_RATIO = 0.3f

/**
 * 这一页声明哪些组件（**纯函数**，JVM 可单测）。
 *
 * 起步集按页面类型（`docs/specs/side-rail-design.md` §3.2）：概览 / Issue / PR 三组全在；
 * 发布说明（含预览）只留「数据」—— 短页上「设置 / 操作」没有收益。`null`（宿主没实现
 * `pageKey`）按「不按页面类型增减」处理，给全三组。
 *
 * 条件件按页面推上来的快照增减（§3.3）：有图片 → 看图；代码 / 链接占比高 → 代码保护；
 * 长文 → 分片进度。**条件不成立就不声明**（缺席不留痕，§3.5）。
 */
fun translateRailComponentIds(pageKey: String?, snapshot: TranslatePageSnapshot): List<String> {
    val base = when (pageKey) {
        PAGE_RELEASE, PAGE_RELEASE_PREVIEW -> listOf(COMPONENT_DATA)
        else -> listOf(COMPONENT_DATA, COMPONENT_SETTINGS, COMPONENT_ACTIONS)
    }
    return buildList {
        addAll(base)
        if (snapshot.images > 0) add(COMPONENT_IMAGES)
        if (snapshot.codeRatio >= CODE_GUARD_RATIO) add(COMPONENT_CODE_GUARD)
        if (snapshot.longPage) add(COMPONENT_SHARDS)
    }
}
