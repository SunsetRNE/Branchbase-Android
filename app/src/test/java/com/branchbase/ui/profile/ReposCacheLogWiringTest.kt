package com.branchbase.ui.profile

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 仓库列表取数日志的**结构性钉子**（源码级，套路同 `ProfileLogoutWiringTest`）。
 *
 * 两条取数路径（个人页 `loadRepos`、主界面「仓库」Tab 的 `load`）都走「先直出缓存 → `refreshDetached`」。
 * TTL 内 `refresh` 直接返回缓存、**不发请求**，而日志原先无条件写「→ 200（N 个仓库）」——
 * 读日志的人会把缓存命中当成一次真实请求（2026-12-18 真机日志：59 条里绝大多数在 L1 命中后
 * 1–8ms 就出「200」；真回源那次隔了 760ms）。
 *
 * | # | 钉子 | 为什么 |
 * |---|---|---|
 * | 1 | 两处都在 fetch lambda 里置 `wentToNetwork` | 只有真发请求才算回源 |
 * | 2 | 两处的日志都有「缓存未过期，零请求」那一档 | 缓存命中不许再写 200 |
 * | 3 | 两处都不再是无条件的 `else "200（` | 旧写法一回来，日志又开始谎报 |
 */
class ReposCacheLogWiringTest {

    private fun source(path: String) = File(path).readText()

    private val profilePath = "src/main/java/com/branchbase/ui/profile/ProfileScreen.kt"
    private val myReposPath = "src/main/java/com/branchbase/ui/profile/MyReposTab.kt"

    /** `anchor` 之后到**配平**的右花括号为止的那一段（锚点末尾的 `{` 算第一个）。 */
    private fun blockAfter(src: String, anchor: String): String {
        val start = src.indexOf(anchor)
        assertTrue("找不到 $anchor（锚点写歪了）", start >= 0)
        var depth = 0
        var i = start + anchor.length - 1
        while (i < src.length) {
            when (src[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return src.substring(start, i + 1)
                }
            }
            i++
        }
        throw AssertionError("$anchor 没有配平的右花括号")
    }

    @Test
    fun `个人页 loadRepos 缓存命中不写 200`() {
        val body = blockAfter(source(profilePath), "suspend fun loadRepos() {")
        assertTrue("回源标记只在 fetch lambda 里置位", Regex("""refreshDetached\([\s\S]{0,80}?\)\s*\{\s*wentToNetwork = true""").containsMatchIn(body))
        assertTrue("缓存命中有一档自己的说法", body.contains("缓存未过期，零请求"))
        assertFalse("200 只能是回源那一档", body.contains("else \"200（"))
    }

    @Test
    fun `主界面仓库 Tab 的 load 缓存命中不写 200`() {
        val body = blockAfter(source(myReposPath), "suspend fun load(target: RepoSource) {")
        assertTrue("回源标记只在 fetch lambda 里置位", Regex("""refreshDetached\([\s\S]{0,80}?\)\s*\{\s*wentToNetwork = true\s*fetch\(target\)""").containsMatchIn(body))
        assertTrue("缓存命中有一档自己的说法", body.contains("缓存未过期，零请求"))
        assertFalse("200 只能是回源那一档", Regex("""Logger\.net\("GET \$\{target\.path\} → 200""").containsMatchIn(body))
    }
}
