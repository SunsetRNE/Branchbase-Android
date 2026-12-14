package com.branchbase.core

import com.branchbase.translate.BackendKind
import com.branchbase.translate.TranslateBackend
import com.branchbase.translate.TranslateEngine
import com.branchbase.translate.TranslateTextKey
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * B2：「本地码绝不进 Rust」的第二道护栏（规格 `docs/specs/local-translation-editions-design.md` §4.2）。
 *
 * 第一道在路由层（`:translate` 的 `TranslateBackendRegistryTest`：本地码只交给本地后端）。
 * 这一份钉第二道 —— 就算有人绕过路由直连 `RustTranslateEngine`，本地码也只会拿到
 * `NOT_READY`，而不是被 Rust 的 `Provider::from_code` 悄悄回落成 MyMemory 并真的发网络。
 *
 * 引擎本身要 `Context` 才能取文案，所以这里测的是抽出来的纯判据 + 源码里的先后顺序。
 */
class RustTranslateEngineGuardTest {

    private fun backend(code: String, kind: BackendKind) = object : TranslateBackend {
        override val code = code
        override val kind = kind
        override val requiresKey = false
        override val requiresModel = false
        override val label = TranslateTextKey.PROVIDER_MYMEMORY_LABEL
        override val desc = TranslateTextKey.PROVIDER_MYMEMORY_DESC
        override val engine: TranslateEngine = TranslateEngine.NONE
    }

    private val mymemory = backend("mymemory", BackendKind.NETWORK)
    private val external = backend("deepseek", BackendKind.NETWORK)
    private val onnx = backend("onnx", BackendKind.LOCAL)

    @Test
    fun `本地码被拦下`() {
        assertTrue(rejectsLocalBackend(listOf(mymemory, external, onnx), "onnx"))
        assertTrue(rejectsLocalBackend(listOf(onnx), "ONNX"))
    }

    @Test
    fun `网络码与未知码不拦_未知码回落 MyMemory`() {
        assertFalse(rejectsLocalBackend(listOf(mymemory, external, onnx), "mymemory"))
        assertFalse(rejectsLocalBackend(listOf(mymemory, external, onnx), "deepseek"))
        // 标准版里没有 onnx：覆盖安装回来后旧设置必须安静降级成 MyMemory，而不是被拦死
        assertFalse(rejectsLocalBackend(listOf(mymemory, external), "onnx"))
        assertFalse(rejectsLocalBackend(listOf(mymemory, external, onnx), "mlkit"))
        // 未装配 / 单测：空注册表按网络后端处理，行为与 B2 之前一致
        assertFalse(rejectsLocalBackend(emptyList(), "onnx"))
    }

    @Test
    fun `护栏在发请求之前_且返回 NOT_READY`() {
        val src = File("src/main/java/com/branchbase/core/RustTranslateEngine.kt").readText()
        val guard = src.indexOf("if (rejectsLocalBackend(backends(), current.provider))")
        val call = src.indexOf("val raw = call(text, from, to, current.engineOptionsJson(strictThinking))")
        assertTrue("护栏判据要在引擎源码里", guard > 0)
        assertTrue("护栏必须先于真正发请求的那一行", call > guard)
        val block = src.substring(guard, call)
        assertTrue("被拦下时返回 NOT_READY", block.contains("FailKind.NOT_READY"))
        assertTrue("本地码不碰 JNI 出口", !block.contains("RustBridge.translateOrError"))
    }

    @Test
    fun `没填模型名归 NOT_READY_不归 AUTH`() {
        // 585：归 AUTH 时侧栏显示「Key 无效」—— 用户去查 Key，其实缺的是模型名
        val src = File("src/main/java/com/branchbase/core/RustTranslateEngine.kt").readText()
        val at = src.indexOf("if (needsModel && current.model.isBlank())")
        assertTrue("找不到「没填模型名」那道拦截", at > 0)
        val block = src.substring(at, src.indexOf("val raw = call(", at))
        assertTrue(
            "没填模型名要归 NOT_READY（状态字 model，侧栏显示「模型未就绪」）",
            block.contains("FailKind.NOT_READY"),
        )
        assertFalse("不许归 AUTH（侧栏会显示「Key 无效」）", block.contains("FailKind.AUTH"))
        // 「没填 Key」那一道仍是 AUTH
        val keyAt = src.indexOf("if (needsKey && current.apiKey.isBlank())")
        assertTrue("找不到「没填 Key」那道拦截", keyAt > 0)
        assertTrue(
            "没填 Key 仍归 AUTH",
            src.substring(keyAt, src.indexOf("if (needsModel", keyAt)).contains("FailKind.AUTH"),
        )
    }
}
