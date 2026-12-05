package com.branchbase.ui.auth

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 权限两屏（`ScopeScreens.kt`）的源码级钉子。
 *
 * Compose 运行时在 JVM 单测里没有，所以按仓库既有套路钉源码（与 [LoginIntroLayoutTest] 同一写法）。
 * 钉的是**三条不能悄悄变掉的意图**，不是版式的字面量：
 *
 * 1. **两屏共用同一张八项清单**（[ScopeList]）：介绍页的示意动画、登录后的核对、账号页的常驻展示
 *    是同一个组件，状态来源不同而已。哪一屏自己再画一份清单，三处就会各自漂移。
 * 2. **拦截页只在缺必需项时出现，而且判定不在屏幕里做**：屏幕只负责把调用方判好的
 *    [ScopeCheck] 画出来；`needsGate` 的判断留在状态机那一侧（`LoginViewModel`）。
 * 3. **拿不到 scope ≠ 未授予**：查回来之前、以及细粒度密钥永远拿不到时，摘要与清单都用
 *    「无法核对」，绝不显示成「未授予」—— 把「不知道」说成「没权限」会让人去重新授权一个
 *    本来没问题的令牌。
 */
class ScopeScreensTest {

    private val path = "src/main/java/com/branchbase/ui/auth/ScopeScreens.kt"
    private val componentsPath = "src/main/java/com/branchbase/ui/auth/LoginComponents.kt"
    private val viewModelPath = "src/main/java/com/branchbase/ui/auth/LoginViewModel.kt"

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 app 模块根）", file.exists())
        return file.readText()
    }

    /**
     * 截出 `fun name(` 到下一个顶层声明之前的整段（函数体）。
     *
     * 下一个顶层声明可能是 KDoc、注解或函数 —— 都要切断：否则下一段的 KDoc 里提到的
     * 标识符（例如 `checkLoginScopes`）会被算进这一段的函数体，「屏幕自己不做判定」那条就假红。
     */
    private fun body(src: String, name: String): String {
        val at = src.indexOf("fun $name(")
        assertTrue("找不到 $name（被改名或搬走了？）", at >= 0)
        val rest = src.substring(at)
        val end = listOf("\n/**", "\n@Composable", "\nprivate fun ", "\ninternal fun ", "\nfun ")
            .mapNotNull { marker -> rest.indexOf(marker).takeIf { it > 0 } }
            .minOrNull() ?: rest.length
        return rest.substring(0, end)
    }

    @Test
    fun `拦截页与账号子页共用同一个 ScopeList`() {
        val src = source(path)
        listOf("ScopeGateScreen" to body(src, "ScopeGateScreen"), "AccountScopesScreen" to body(src, "AccountScopesScreen"))
            .forEach { (name, b) ->
                assertEquals(
                    "$name 里应恰好调用一次 ScopeList —— 八项清单只有这一份",
                    1,
                    Regex("\\bScopeList\\s*\\{").findAll(b).count(),
                )
                assertTrue(
                    "$name 的清单状态必须来自判好的 ScopeCheck（check.states）",
                    b.contains("ScopeList { check.states[it] }"),
                )
                assertEquals(
                    "$name 的清单应放在中性细条卡里（语义色细条只给摘要）",
                    1,
                    Regex("SemanticCard\\(\\s*role = null").findAll(b).count(),
                )
            }
        assertFalse("ScopeScreens.kt 不该自己再定义一份 ScopeList", src.contains("fun ScopeList("))
        assertTrue(
            "清单组件仍只有 LoginComponents.kt 那一份定义",
            source(componentsPath).contains("fun ScopeList("),
        )
    }

    @Test
    fun `拦截页只在缺必需项时由调用方进入`() {
        val gate = body(source(path), "ScopeGateScreen")
        assertFalse("拦截页自己不做判定：不读 needsGate", gate.contains("needsGate"))
        assertFalse("拦截页自己不做判定：不重算 checkLoginScopes", gate.contains("checkLoginScopes"))

        val vm = source(viewModelPath)
        assertTrue(
            "「缺必需项才拦」的判定必须留在状态机里（LoginViewModel 读 check.needsGate）",
            Regex("if \\(check\\.needsGate\\)").containsMatchIn(vm),
        )
        assertTrue(
            "ScopeGate 状态要带着判好的 check 交给屏幕",
            vm.contains("data class ScopeGate(") && vm.contains("val check: ScopeCheck"),
        )
    }

    @Test
    fun `拿不到 scope 时用的是无法核对而不是未授予`() {
        val account = body(source(path), "AccountScopesScreen")
        assertTrue(
            "探测回来之前先按「无法核对」画（checkLoginScopes(null)），页面不空白",
            account.contains("checkLoginScopes(null)"),
        )
        assertTrue(
            "探测结果交给同一个判定函数（RustBridge.oauthScopes → checkLoginScopes）",
            Regex("checkLoginScopes\\(RustBridge\\.oauthScopes\\(").containsMatchIn(account),
        )
        assertTrue("摘要标题用「无法核对」", account.contains("R.string.login_scopes_unknown"))
        assertTrue("拿不到时给出原因", account.contains("R.string.login_scopes_unknown_note"))
        assertTrue(
            "拿不到时摘要细条不染色（null = 中性）",
            Regex("check\\.unknown -> null").containsMatchIn(account),
        )

        val unknownAt = account.indexOf("check.unknown ->")
        val missingAt = account.indexOf("R.plurals.login_scope_missing_required")
        assertTrue(
            "「无法核对」分支必须排在两个「未授予」分支之前 —— 否则拿不到时会被判成缺权限",
            unknownAt >= 0 && missingAt > unknownAt,
        )
        assertFalse(
            "这两屏不该借用仓库失败卡的 scopeVerdict（那只认 repo，服务于另一处）",
            account.contains("scopeVerdict"),
        )
    }

    @Test
    fun `拦截页两个出口各占一半且继续使用在左`() {
        val gate = body(source(path), "ScopeGateScreen")
        val outline = Regex("OutlineButton\\(").findAll(gate).count()
        val primary = Regex("PrimaryButton\\(").findAll(gate).count()
        assertEquals("拦截页应恰好一个描边按钮（「继续使用」）", 1, outline)
        assertEquals("拦截页应恰好一个主按钮（重新授权 / 更换密钥）", 1, primary)
        assertTrue(
            "「继续使用」必须与主按钮各占一半 —— 尺寸不对等就等于把不想给权限的人往外推",
            Regex("OutlineButton\\([\\s\\S]{0,400}?Modifier\\.weight\\(1f\\)").containsMatchIn(gate) &&
                Regex("PrimaryButton\\([\\s\\S]{0,400}?Modifier\\.weight\\(1f\\)").containsMatchIn(gate),
        )
        assertTrue(
            "描边按钮必须排在主按钮之前（左 = 继续使用，右 = 去补权限）",
            gate.indexOf("OutlineButton(") < gate.indexOf("PrimaryButton("),
        )
        assertTrue("描边按钮的文案是「继续使用」", gate.contains("R.string.action_continue_anyway"))
        assertTrue(
            "主按钮按登录方式取文案：密钥是「更换密钥」，授权是「重新授权」",
            gate.contains("R.string.action_replace_key") && gate.contains("R.string.action_reauthorize"),
        )
    }

    @Test
    fun `账号子页底部是整宽描边按钮`() {
        val account = body(source(path), "AccountScopesScreen")
        assertEquals("账号子页底部应恰好一个描边按钮", 1, Regex("OutlineButton\\(").findAll(account).count())
        assertEquals("账号子页不该有主按钮（补权限不是这里的主操作）", 0, Regex("PrimaryButton\\(").findAll(account).count())
    }

    @Test
    fun `两屏的根都消费系统栏内边距`() {
        val src = source(path)
        listOf("ScopeGateScreen" to body(src, "ScopeGateScreen"), "AccountScopesScreen" to body(src, "AccountScopesScreen"))
            .forEach { (name, b) ->
                assertTrue(
                    "$name 的根必须自己取状态栏 + 导航栏内边距（edge-to-edge 下否则压状态栏与手势条）",
                    b.contains("statusBarsPadding()") && b.contains("navigationBarsPadding()"),
                )
            }
    }
}
