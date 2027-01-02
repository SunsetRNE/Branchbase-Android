package com.branchbase.terminal

import android.content.Context
import java.io.File

/**
 * 提示符的 rc：`terminal/src/main/assets/terminal_mkshrc` 原样装进会话的 `$HOME`，
 * 会话环境里的 `ENV` 指着它 —— mksh 只在**交互式** shell 里读 `$ENV`（`sh -c`、脚本里的 shell 都不读）。
 *
 * 为什么是资产文件而不是 Kotlin 字符串：它整篇都是 shell 语法，原样存着才能直接被 shell 读、
 * 也能被工作区的对照实验（`mksh-lab.py`）原样拿去跑；规则说明在文件头部。
 *
 * 内容没变就不重写（不碰 mtime）；用户手改过的会在下一条会话启动时被应用收回。
 */
object TerminalPromptScripts {

    /** `:terminal` 的资产名。 */
    const val ASSET_NAME = "terminal_mkshrc"

    /** 相对 `$HOME` 的路径。 */
    const val RC_PATH = ".branchbase/mkshrc"

    /**
     * 把 rc 装进 [home]，返回它的绝对路径。读写失败抛 [java.io.IOException]，由调用方决定要不要只记日志。
     */
    fun install(context: Context, home: File): File {
        val content = context.assets.open(ASSET_NAME).use { it.readBytes().toString(Charsets.UTF_8) }
        val target = File(home, RC_PATH)
        target.parentFile?.mkdirs()
        if (!target.isFile || target.readText() != content) target.writeText(content)
        return target
    }
}
