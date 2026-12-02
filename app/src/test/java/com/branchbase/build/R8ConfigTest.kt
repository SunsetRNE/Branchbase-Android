package com.branchbase.build

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R8 构建契约的**源码级钉子**（2026-12-02 / 工单 407 / versionCode 409）。
 *
 * 为什么用源码扫描而不是「跑一次构建」：`assemblePerfBeta` 要 R8 + 打包，分钟级；而这里
 * 守的是三条「改了就静默失效」的接线：
 *  1. `release` / `perfBeta` 必须开 minify + shrinkResources，`debug` 不许开；
 *  2. `proguard-rules.pro` 里必须留着 JNI / JS 桥 / Room / TextMate 的 keep —— 删掉任何一组
 *     都不会让编译失败，只会在真机上表现为 `UnsatisfiedLinkError`、JS 桥不回调、语法高亮消失；
 *  3. 不许为了「编过」而写 `-dontobfuscate`。
 *
 * 与 `BaselineProfileTest` 分工：那边钉 profile 文件本身，这边钉 Gradle 与规则文件。
 */
class R8ConfigTest {

    private val buildScript = File("build.gradle.kts").readText()
    private val rules = File("proguard-rules.pro").readText()

    /** 去掉 `//` 行注释后的代码行 —— 注释里出现关键字不算配置。 */
    private fun buildCode(): List<String> =
        buildScript.lines().map { it.substringBefore("//") }

    /** 去掉 ProGuard `#` 注释后的规则行。 */
    private fun ruleCode(): List<String> =
        rules.lines().filterNot { it.trimStart().startsWith("#") }

    // ── 一、build.gradle.kts ────────────────────────────────────────────────

    @Test
    fun `release 与 perfBeta 都开 minify 与 shrinkResources`() {
        // `initWith(release)` 会复制一遍，但 perfBeta 里仍显式写两个 true（见构建脚本注释），
        // 所以这里按出现次数断言，避免有人只改 release、以为 perfBeta 会跟着变。
        val code = buildCode()
        assertEquals(
            "isMinifyEnabled = true 应出现 2 次（release + perfBeta）",
            2,
            code.count { Regex("""isMinifyEnabled\s*=\s*true""").containsMatchIn(it) },
        )
        assertEquals(
            "isShrinkResources = true 应出现 2 次（release + perfBeta）",
            2,
            code.count { Regex("""isShrinkResources\s*=\s*true""").containsMatchIn(it) },
        )
    }

    @Test
    fun `debug 变体不开启 minify`() {
        assertEquals(
            "只允许 release 与 perfBeta 两处把 minify 打开",
            2,
            buildCode().count { Regex("""isMinifyEnabled\s*=\s*true""").containsMatchIn(it) },
        )
        // 显式确认 debug 块里没有 true：没有写就是 AGP 默认 false，比写 false 更稳。
        val debugBlock = blockAfter("debug {")
        assertFalse("debug 块里不应开 minify", debugBlock.contains("isMinifyEnabled = true"))
        assertFalse("debug 块里不应开 shrinkResources", debugBlock.contains("isShrinkResources = true"))
    }

    @Test
    fun `proguardFiles 仍包含优化基线文件`() {
        assertTrue(
            "必须继续使用 proguard-android-optimize.txt（否则会退回不优化的默认文件）",
            buildScript.contains("getDefaultProguardFile(\"proguard-android-optimize.txt\")"),
        )
        assertTrue(
            "项目规则文件必须挂在 proguardFiles 里",
            buildScript.contains("\"proguard-rules.pro\""),
        )
    }

    // ── 二、proguard-rules.pro ─────────────────────────────────────────────

    @Test
    fun `JNI native 方法名必须保留`() {
        assertContains(
            "Rust 导出符号 = Java_com_branchbase_core_RustBridge_<方法名>；改名即 UnsatisfiedLinkError",
            "native <methods>",
        )
        assertTrue(
            "includedescriptorclasses 连参数类型一起保（重载/签名匹配）",
            rules.contains("includedescriptorclasses"),
        )
    }

    @Test
    fun `WebView 的 JavascriptInterface 必须保留`() {
        assertContains(
            "README 三个桥按方法名从 JS 回调；注解/方法名被删就静默失败",
            "@android.webkit.JavascriptInterface <methods>",
        )
    }

    @Test
    fun `Room 数据库实现类必须保留`() {
        assertContains(
            "Room.databaseBuilder 用 Class.forName(\"<库类名>_Impl\") 找实现",
            "extends androidx.room.RoomDatabase",
        )
    }

    @Test
    fun `TextMate 与 Gson 模型必须保留`() {
        assertContains("tm4e 模型由 Gson 按字段名反射赋值", "org.eclipse.tm4e.**")
        assertContains("sora 自己的 Gson 模型/读取器", "io.github.rosemoe.sora.langs.textmate")
    }

    @Test
    fun `JCodings 反射与 Joni 缺失类警告`() {
        assertContains("Encoding 按类名反射加载 Transcoder", "org.jcodings.**")
        assertContains("joni 引用 JCodings 的可选实现", "-dontwarn org.joni.**")
    }

    @Test
    fun `不许用 dontobfuscate 换编译通过`() {
        assertFalse(
            "开 R8 的一半价值在混淆；遇到反射问题要精准 keep，不许关掉整个 App 的混淆",
            ruleCode().any { it.contains("-dontobfuscate") },
        )
    }

    @Test
    fun `每条 keep 规则都带理由注释`() {
        // 仓库风格：规则不是咒语。至少要求文件里出现「为什么」段落，且关键规则前有解释。
        assertTrue("规则文件应说明 JNI 为什么必须 keep", rules.contains("UnsatisfiedLinkError"))
        assertTrue("规则文件应说明 Gson 按字段名反射", rules.contains("Gson 按**字段名**反射"))
        assertTrue("规则文件应说明 JS 桥静默失败", rules.contains("静默失败"))
    }

    // ── 辅助 ────────────────────────────────────────────────────────────────

    private fun assertContains(reason: String, needle: String) {
        assertTrue("缺少规则 `$needle` —— $reason", rules.contains(needle))
    }

    /** 取 `debug {` 之后配对花括号内的文本；找不到就失败。 */
    private fun blockAfter(marker: String): String {
        val start = buildScript.indexOf(marker)
        assertTrue("build.gradle.kts 里找不到 `$marker`", start >= 0)
        var depth = 0
        var seen = false
        val sb = StringBuilder()
        for (i in start until buildScript.length) {
            val c = buildScript[i]
            sb.append(c)
            when (c) {
                '{' -> { depth++; seen = true }
                '}' -> {
                    depth--
                    if (seen && depth == 0) return sb.toString()
                }
            }
        }
        return sb.toString()
    }
}
