package com.branchbase.translate.rail

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.branchbase.translate.TranslatePageSnapshot
import java.util.WeakHashMap

/**
 * 沉浸式翻译的**侧栏宿主状态**（原生 Compose 侧；481 起取代「悬浮球 + 工具面板」）。
 *
 * ## 为什么状态在原生、界面也在原生
 *
 * 正文页的 WebView 高度 = 整篇内容高度（滚动由外层原生列表负责），页面里 `position: fixed`
 * 钉的是整篇文章、绝对定位又会被 WebView 的边界裁掉 —— 侧栏与组件页只能画在原生层。
 * 代价是一条状态同步通道：页面脚本用 `BBTranslate.report(json)` 推状态上来
 * （[TranslatePageSnapshot]），原生用 `window.__bbIT.command(name, arg)` 下发开关与操作
 * （`TranslatePageCommands`）。页面因此**没有任何写设置的通道**，凭据更安全。
 *
 * ## 存在条件（`docs/specs/side-rail-design.md` §2.1）
 *
 * 侧栏那部分只在**两条同时成立**时出现：绑着正文页（[pageBound]）、**当前页活跃**
 * （[pageActive]，保活 Tab 下 `bind` / `unbind` 不随可见性变，必须单独跟踪）。
 * 本页翻译关掉时（`snapshot.on = false`）翻译的固定件 / 组件 / 动作**照样声明、置灰 + 给原因**（484），
 * 不是整体消失。
 *
 * ## 沿用旧宿主的行为（一个字不改的语义）
 *
 * - `owner` 用 WebView 实例：多页面切换时旧页面迟到的上报会被丢掉，不会污染新页面；
 * - `unbind` 只有当前 owner 能解绑，避免误清掉新页面的绑定；
 * - 页面没绑定时命令静默丢弃。
 */
@Stable
class TranslateRailHost {

    /** 当前绑定的正文页（WebView 实例，用来忽略旧页面迟到的上报）。 */
    private var owner: Any? = null

    /** 向页面下发命令的通道（`evaluateJavascript`）。 */
    private var sender: ((command: String, arg: String) -> Unit)? = null

    /**
     * 每个 WebView 实例最后一次上报的快照（弱引用，570）。
     *
     * WebView 被摘下来再挂回去（`AndroidView` 的 `onRelease`，不 destroy）时，模块会重新 `bind` 同一个实例；
     * 而页面脚本既没有 `visibilitychange` 重报、也没有周期上报 —— 不补回去的话，侧栏会显示成「本页翻译关」。
     * 实例真正销毁后这一条随它被回收。
     */
    private val lastSnapshots = WeakHashMap<Any, TranslatePageSnapshot>()

    /** 有没有正文页绑在上面（离开正文页即 false）。 */
    var pageBound by mutableStateOf(false)
        private set

    /** 当前绑定的那一页是不是**可见页**（保活 Tab 下 `bind` / `unbind` 不随可见性变）。 */
    var pageActive by mutableStateOf(false)
        private set

    /** 当前绑定页的页面身份（`TranslateBubbleSession.pageKey`；`null` = 未知页面）。 */
    var pageKey by mutableStateOf<String?>(null)
        private set

    /** 页面最新推上来的状态（[TranslatePageSnapshot]）。 */
    var snapshot by mutableStateOf(TranslatePageSnapshot())
        private set

    /** 正文页绑定（WebView 创建时调）。owner 用于多页面切换时的迟到上报去重。 */
    fun bind(owner: Any, pageKey: String?, send: (command: String, arg: String) -> Unit) {
        this.owner = owner
        this.sender = send
        this.pageKey = pageKey
        // 同一个实例重新绑定：恢复它最后一次上报的快照；新的一页没有记录，用默认
        this.snapshot = lastSnapshots[owner] ?: TranslatePageSnapshot()
        this.pageBound = true
    }

    /** 正文页销毁（离开页面 / 重建）。只有当前 owner 能解绑，避免误清掉新页面的绑定。 */
    fun unbind(owner: Any) {
        if (this.owner !== owner) return
        this.owner = null
        this.sender = null
        this.pageKey = null
        this.snapshot = TranslatePageSnapshot()
        this.pageBound = false
        this.pageActive = false
    }

    /** 页面状态上报（非当前 owner 的一律丢弃）。 */
    fun update(owner: Any, snapshot: TranslatePageSnapshot) {
        if (this.owner !== owner) return
        this.snapshot = snapshot
        lastSnapshots[owner] = snapshot
    }

    /**
     * 页面可见性上报（保活 Tab：这一页从隐藏变成可见时要**重新接管**绑定）。
     *
     * `active = true` 且当前 owner 不是它 → 重新绑定（上一任 owner 的页面已经解绑或被盖住）；
     * `active = false` 只翻 [pageActive]，绑定不动（那一页的 WebView 还在组合树里）。
     */
    fun setPageActive(
        owner: Any,
        active: Boolean,
        pageKey: String?,
        send: (command: String, arg: String) -> Unit,
    ) {
        if (active && this.owner !== owner) {
            bind(owner, pageKey, send)
        }
        if (this.owner !== owner) return
        this.pageActive = active
    }

    /** 下发一条命令（页面没绑定时静默丢弃）。 */
    fun command(command: String, arg: String = "") {
        sender?.invoke(command, arg)
    }
}

/** 会话（单例式）随组合树向下传：`MainActivity` 建，`ReadmeWebView` 绑，侧栏宿主读。 */
val LocalTranslateRailHost = staticCompositionLocalOf<TranslateRailHost?> { null }
