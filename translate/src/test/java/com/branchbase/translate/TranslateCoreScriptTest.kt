package com.branchbase.translate

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页面核心脚本（`01-core.js`）与语言模型的**跨语言钉子**。
 *
 * 模块里没有 JS 运行时，所以这里钉源码里的那张表：页面脚本的「哪些目标语言有自己的文字」
 * 必须与 Kotlin 的 [TranslateLang] 逐项一致 —— 两边对不上的坏法是「页面筛掉了原生其实想翻的段落」，
 * 页面上看不出任何报错。
 */
class TranslateCoreScriptTest {

    private fun coreScript(): String {
        val file = File("src/main/assets/translate/01-core.js")
        assertTrue(
            "找不到页面脚本：${file.absolutePath}（单测工作目录应为 translate 模块根）",
            file.exists(),
        )
        return file.readText()
    }

    @Test
    fun `页面脚本的目标文字表与语言模型一致`() {
        val js = coreScript()
        val table = Regex("""var TARGET_SCRIPT = \{([^}]*)\};""").find(js)
        assertTrue("01-core.js 里找不到 TARGET_SCRIPT 表", table != null)
        val keys = Regex("""['"]?([A-Za-z-]+)['"]?\s*:""").findAll(table!!.groupValues[1]).map { it.groupValues[1] }.toSet()
        val expected = TranslateLang.entries
            .filter { it.detectsSource && it.script != LangScript.NONE }
            .map { it.code }
            .toSet()
        assertEquals("页面脚本与 TranslateLang 的「有自己文字的目标语言」对不上", expected, keys)
    }

    /**
     * 565：「重试」必须真的重翻**失败过的那几段**。
     *
     * 失败过的元素已经在 `seen` 里，扫描会直接跳过 —— 不先摘掉就永远不会被重翻。
     * 模块里没有 JS 运行时，这里钉源码结构；行为另用一次性 node 夹具验过（不进仓库）。
     */
    @Test
    fun `重试会重新收集失败过的段落`() {
        val js = coreScript()
        assertTrue("失败段要记进 failedEls", js.contains("state.failedEls.push(batch[i].el)"))
        assertTrue("重收前要先从 seen 里摘掉", js.contains("state.seen.delete(el)"))
        assertTrue(
            "重试先重收失败段、再扫当前视口",
            js.contains("enqueue(collectFailed().concat(IT.dom.scan(true)))"),
        )
        val boot = File("src/main/assets/translate/03-boot.js").readText()
        assertEquals(
            "关翻译 / 清空 / 换语言三处都要忘掉失败段（否则再次打开时它们被当成「已经翻过」）",
            3,
            Regex("""IT\.forgetFailed\(\)""").findAll(boot).count(),
        )
        val dom = File("src/main/assets/translate/02-dom.js").readText()
        assertTrue("02-dom.js 要导出 collect（核心层重收失败段用）", dom.contains("collect: collect,"))
    }

    /**
     * 582：关翻译 / 清空 / 换目标语言后，在途那一批回来时整批丢弃。
     *
     * 否则：清空后译文又长回来、换语言后插进旧语言的译文、关掉后还冒译文。
     * 模块里没有 JS 运行时，这里钉源码结构；行为另用一次性 node 夹具验过（不进仓库）。
     */
    @Test
    fun `换代后在途批次整批丢弃`() {
        val js = coreScript()
        assertTrue("脚本记着代数", js.contains("gen: 0,"))
        assertTrue("发批时记下当时的代数", js.contains("var gen = state.gen;"))
        assertTrue("回来时对不上就整批丢弃", js.contains("if (gen !== state.gen) return;"))
        assertTrue(
            "换代清队列与在途标记",
            js.contains("function bumpGen() {") &&
                js.contains("state.gen++;") &&
                js.contains("state.queue = [];") &&
                js.contains("state.inflight = false;"),
        )
        val boot = File("src/main/assets/translate/03-boot.js").readText()
        assertEquals(
            "关翻译 / 清空 / 换语言三处都要换代",
            3,
            Regex("""IT\.bumpGen\(\)""").findAll(boot).count(),
        )
    }

    /**
     * 583：批次间隙不许闪「已完成」。
     *
     * 两批之间（`BATCH_GAP_MS`）`inflight` 与 `busy` 都是 false，但队列还压着下一批 ——
     * `deriveStatus` 不看队列就会报 `done`，侧栏的「翻译中」闪一下。
     */
    @Test
    fun `批次间隙不闪已完成`() {
        val js = coreScript()
        val at = js.indexOf("function deriveStatus()")
        assertTrue("找不到 deriveStatus", at >= 0)
        val body = js.substring(at, js.indexOf("\n  }", at))
        assertTrue(
            "「翻译中」的条件要带上队列非空",
            body.contains("state.busy || state.inflight || (state.queue && state.queue.length)"),
        )
        assertTrue(
            "「翻译中」排在失败态之后、done 之前",
            body.indexOf("return 'translating'") > body.indexOf("if (state.failed)"),
        )
    }

    @Test
    fun `中英两向仍走原判定`() {
        val js = coreScript()
        assertTrue(
            "zh-CN / en 必须仍走 2026-11 起的原判定（'legacy'），否则已有用户的判定结果会变",
            js.contains("if (to === 'zh-CN' || to === 'en') return 'legacy';"),
        )
    }
}
