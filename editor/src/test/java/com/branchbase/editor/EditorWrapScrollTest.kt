package com.branchbase.editor

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 换行档滑动手势的钉子（versionCode 748）。
 *
 * 747 真机录屏：斜着划的时候内容跟手走了几帧后骤停，而手指还在走 —— 外层的横向滚动容器
 * （`HorizontalScrollView`）只看手指横向漂没漂过触摸容差，漂过了就把手势接走，输入框收到
 * `ACTION_CANCEL`。换行档没有横向可滚，不该被抢。JVM 单测里没有 Android 运行时，按源码钉。
 */
class EditorWrapScrollTest {

    private fun editText(): String {
        val file = File("src/main/java/com/branchbase/editor/CodeEditText.kt")
        assertTrue("找不到源文件：${file.absolutePath}（单测工作目录应为 editor 模块根）", file.exists())
        return file.readText().lines()
            .filterNot { it.trimStart().startsWith("import") }
            .joinToString("\n")
    }

    @Test
    fun `换行档按下时不让外层抢手势`() {
        val text = editText()
        assertTrue(
            "ACTION_DOWN 里缺「换行档不让外层抢」",
            Regex(
                """MotionEvent\.ACTION_DOWN -> \{[\s\S]{0,400}?if \(wrapWidth > 0\) parent\?\.requestDisallowInterceptTouchEvent\(true\)""",
            ).containsMatchIn(text),
        )
    }

    @Test
    fun `只在按下那一下拦且卡在换行档`() {
        val text = editText()
        // 整份源码里只此一处：移动 / 抬手时不拦，不换行档（wrapWidth == 0）不拦
        assertEquals(1, Regex("""requestDisallowInterceptTouchEvent\(true\)""").findAll(text).count())
        assertTrue(text.contains("if (wrapWidth > 0) parent?.requestDisallowInterceptTouchEvent(true)"))
    }
}
