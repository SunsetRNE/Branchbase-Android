package com.branchbase.terminal

import android.content.Context
import com.branchbase.BuildConfig
import com.branchbase.ui.task.TerminalContract
import java.lang.reflect.Modifier
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 接线类必须真的编进带 `:terminal` 的变体，且 `install` 是静态方法（`BranchbaseApp` 按类名反射调用）。
 *
 * ## 为什么需要它
 *
 * 接线类住在 `app/src/terminal/java`，只加进带 `:terminal` 的通道。它没被编进去时，`Class.forName` 抛
 * `ClassNotFoundException`，装配**静默跳过** —— 终端照常能用，只是任务页里永远没有终端记录，没有任何报错。
 * 真机首板就是这样：构建脚本只把目录挂到了源集的 `java` 一侧，AGP 9 的内置 Kotlin 编译器不认。
 * [TerminalContractTest] 只读源码文本，拦不住这类「文件在、类不在」的问题。
 *
 * 不带终端的变体（`TERMINAL_ENABLED` 为假）里这个类本来就不该存在，跳过。
 */
class TerminalGlueCompiledTest {

    @Test
    fun glueIsCompiledWithStaticInstall() {
        if (!BuildConfig.TERMINAL_ENABLED) return
        val clazz = Class.forName(TerminalContract.GLUE_CLASS, false, javaClass.classLoader)
        val install = clazz.getMethod("install", Context::class.java)
        assertTrue("install 必须是静态方法（invoke(null, context) 才找得到）", Modifier.isStatic(install.modifiers))
    }
}
