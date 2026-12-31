package com.branchbase.terminal

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle

/**
 * 本机动作的实现（剪贴板 / 通知 / 前台状态）。
 *
 * ## 前台状态为什么要自己数
 *
 * Android 10+ 只让**有焦点**的应用读剪贴板；应用在后台时 `startActivity` 会被系统静默拦下（不抛异常，
 * 什么也没发生）。桥在后台线程上跑，不知道界面在不在，所以挂一组 `ActivityLifecycleCallbacks` 数
 * 「有几个 Activity 拿到焦点」（并记下是哪一个），让 `clip get` 与 `open` 在做不了时如实报错，而不是假装成功。
 *
 * 必须在主线程构造（[Application.registerActivityLifecycleCallbacks]）。
 */
internal class TerminalBridgeLocal(private val app: Application) :
    TerminalBridgeLocalActions,
    Application.ActivityLifecycleCallbacks {

    private var resumed = 0

    /** 此刻拿到焦点的 Activity（`open` 借它的上下文发起启动）；没有时为 `null`。 */
    @Volatile
    private var focused: Activity? = null

    init {
        app.registerActivityLifecycleCallbacks(this)
    }

    @Synchronized
    override fun isFocused(): Boolean = resumed > 0

    override fun focusedActivity(): Activity? = focused

    /**
     * 剪贴板里的文本；空剪贴板或里面不是文本时返回 `null`。
     *
     * 只认文本类型（MIME 以 `text/` 开头）：图片之类的条目带的是 `content://` URI，交给 `coerceToText` 会去把它当文本读出来。
     * 富文本（`text/html`）取的是纯文本那一版，不是 HTML 源码。
     */
    override fun clipGet(): String? {
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = clipboard.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        if (!clip.description.hasMimeType("text/*")) return null
        return clip.getItemAt(0).coerceToText(app)?.toString()
    }

    override fun clipSet(text: String) {
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: throw TerminalBridgeException(
                TerminalBridgeErrorCode.UNAVAILABLE,
                "the clipboard service is not available",
                TerminalBridgeExit.UNAVAILABLE,
            )
        clipboard.setPrimaryClip(ClipData.newPlainText(null, text))
    }

    override fun notify(title: String?, text: String): Boolean =
        TerminalNotifications.postBridge(app, title ?: app.getString(R.string.terminal_title), text)

    override fun onActivityStarted(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) = Unit

    override fun onActivityResumed(activity: Activity) {
        focused = activity
        synchronized(this) { resumed++ }
    }

    override fun onActivityPaused(activity: Activity) {
        if (focused === activity) focused = null
        synchronized(this) { resumed-- }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
