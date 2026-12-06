package com.branchbase.uikit.theme

import android.content.Context
import android.provider.Settings
import com.branchbase.theme.UiProfile
import com.branchbase.theme.UiProfileRuntime
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 用户可选的**动效档位**（运行时设置，设置 → 主题 → 动效）。
 *
 * ## 与 `UiProfile.motionEnabled` 的分工（两者不是一回事）
 *
 * | 来源 | 谁决定 | 作用 |
 * |------|--------|------|
 * | [UiProfile.Tokens.motionEnabled] | **构建期**（`-PuiProfile=accessible`） | 这个 APK 是不是「以可访问为准」的包 |
 * | [MotionLevel] | **运行时**（设置页，存 `SharedPreferences`） | 用户在同一个包里自己选 |
 * | 系统「动画缩放 / 移除动画」 | 系统设置 | 用户在系统层面的统一偏好，App 必须跟随 |
 *
 * 三者是**取最严**的关系（见 [MotionRuntime.effective]）：accessible 包恒为 [OFF]；
 * 系统把动画缩放调成 0 也恒为 [OFF]；运行时档位只在这个上限之内再收紧。
 *
 * ## 为什么不是「动效开关」一个布尔
 *
 * 「关掉」和「减弱」是两件不同的事：前者是**不要等待**（晕动 / 省电 / 追求干脆），
 * 后者是**要位移但不要回弹**（保留方向感，去掉「冲过头再弹回来」）。
 * 合成一个开关就只能二选一，而反馈里恰好两种诉求都出现了。
 *
 * ## 存 `storageKey` 而不是 `ordinal`
 *
 * 与 `ThemeMode` 同一条（`SettingsKeys` 文件头 §8.2）：枚举顺序一变，`ordinal` 就会串档。
 * 键名与读写口在壳侧（`:app` 的 `SettingsKeys` 是设置项落盘键的唯一声明处），经
 * [MotionSettings] 注入进来 —— 模块不碰资源类、也不碰偏好存储。
 *
 * ## 显示名不在枚举上（B4c1）
 *
 * 档位名是资源（`motion_level_*`，中英各一份），模块不引用 `R`：壳侧用扩展属性
 * `MotionLevel.labelRes` 映射（与 B3 的 `RepoPage.labelRes` 同一口径）。
 */
enum class MotionLevel(val storageKey: String) {
    /** 默认：弹簧覆盖 + 底栏升降 + 面板弹起，全按各处规格播。 */
    STANDARD("standard"),

    /**
     * 减弱：**保留位移与层级感，去掉回弹**（弹簧改成接近临界的阻尼、时长更短、门控为 0）。
     *
     * 这是给「动效太多会晕 / 觉得拖沓」但又不想完全失去方向感的人准备的中间档。
     */
    REDUCED("reduced"),

    /**
     * 关闭：`0ms` 落定。页面切换、底栏升降、面板弹起、按压反馈都**当帧到位**。
     *
     * 注意：它不会关掉「加载 / 进度」这类**信息性**动画（转圈、骨架微光）——
     * 那些不是装饰，关掉会让「正在加载」看起来像「卡死」。
     */
    OFF("off"),
    ;

    companion object {
        val default: MotionLevel = STANDARD

        /** 容错解析：缺失 / 手改过的值一律回落到 [default]（与 `ThemeMode.fromKey` 同形）。 */
        fun fromKey(key: String?): MotionLevel =
            entries.firstOrNull { it.storageKey == key?.trim()?.lowercase(Locale.ROOT) } ?: default
    }
}

/**
 * 动效档位的**落盘读写**（设置注入接口，B4c1）。
 *
 * 档位是运行时设置，键与存储由壳决定：`:app` 走自己的偏好存储（设置键的唯一声明处），
 * `:appLite` 可以走别的。模块只认这个接口。
 */
interface MotionSettings {
    fun read(context: Context): MotionLevel
    fun write(context: Context, level: MotionLevel)
}

/** 没装壳时的兜底（单测 / 预览）：只在内存里记一份，进程内有效。 */
private object InMemoryMotionSettings : MotionSettings {
    @Volatile
    private var level: MotionLevel = MotionLevel.default
    override fun read(context: Context): MotionLevel = level
    override fun write(context: Context, level: MotionLevel) {
        this.level = level
    }
}

/**
 * 「实际生效的档位」的**唯一判定**（纯函数，便于单测：三个来源取最严）。
 *
 * | profile 允许 | 系统缩放 | 用户选的 | 生效 |
 * |---|---|---|---|
 * | false | 任意 | 任意 | [MotionLevel.OFF]（accessible 包不因用户选择而解除） |
 * | true | 0 | 任意 | [MotionLevel.OFF]（跟随系统「移除动画」） |
 * | true | 0<x<1 | 任意 | [MotionLevel.REDUCED]（系统在减速，我们不比它快） |
 * | true | 1 | OFF / REDUCED | 同用户选择 |
 * | true | 1 | STANDARD | [MotionLevel.STANDARD] |
 *
 * 放在 `object` 外面是刻意的：JVM 单测没有 `Context`，`MotionRuntime.init` 调不了，
 * 而这条判定正是「三源取最严」的全部逻辑 —— 把它测住，接线只靠源码级钉子。
 */
internal fun resolveMotionLevel(
    profileAllowsMotion: Boolean,
    saved: MotionLevel,
    systemScale: Float,
): MotionLevel = when {
    !profileAllowsMotion -> MotionLevel.OFF
    systemScale <= 0f -> MotionLevel.OFF
    saved == MotionLevel.OFF -> MotionLevel.OFF
    saved == MotionLevel.REDUCED || systemScale < 1f -> MotionLevel.REDUCED
    else -> MotionLevel.STANDARD
}

/**
 * 动效档位的**运行时状态**（进程级，唯一真源）。
 *
 * ## 为什么是进程级而不是 CompositionLocal
 *
 * 消费方不全是 @Composable：过渡规格在 `AnimatedContent` 的 `transitionSpec` 里算，
 * 拖拽动画在协程里读，`Modifier` 扩展也不在组合作用域内。与 `UiProfileRuntime` 同一条理由：
 * 收成一个进程内状态，任何一层都能读到「此刻该不该动」。
 *
 * ## 系统动画缩放（跟随系统）
 *
 * Android 的 `Settings.Global.ANIMATOR_DURATION_SCALE` 在**系统设置 → 无障碍 → 移除动画**
 * 或开发者选项「动画程序时长缩放」里被改。Compose 的 `tween` / `spring` **不会**自动读它
 * （只有 `ValueAnimator` 那条路会），所以必须显式接：0 = 不动画、< 1 = 减弱并按时长缩放、
 * 1 = 正常。数值 > 1（某些 ROM 允许 2×/10×）被**夹到 1**：把整页位移拉长到几秒不是「跟随用户」，
 * 是让 App 看起来坏了。
 *
 * ## 何时读
 *
 * 每次用到的时候现读（`effective` / `duration()` 是 getter，不是缓存的组合期值）：
 * 用户在系统设置里改完回到 App，下一次切换就生效，不需要重建 Activity。
 * 设置页里选档位那一处会**立刻**重组（它订阅 [level]），因为要立刻看到选中项。
 */
object MotionRuntime {

    /** 用户在设置里选的档位（**不含**系统与构建期的收紧，UI 展示用的是它）。 */
    private val _level = MutableStateFlow(MotionLevel.default)
    val level: StateFlow<MotionLevel> = _level.asStateFlow()

    @Volatile
    private var saved: MotionLevel = MotionLevel.default

    /** 系统 `ANIMATOR_DURATION_SCALE`，夹在 `0f..1f`。启动时读一次、回前台再刷新。 */
    @Volatile
    private var systemScale: Float = 1f

    /**
     * 档位的落盘读写（壳在 `init` 之前装上；没装时走内存兜底）。
     *
     * `:app` 在 `MainActivity` 里装 `AppMotionSettings`（偏好存储），所以设置页的写入口
     * `set(context, level)` 与启动时的 `init(context)` 用的是同一份存储。
     */
    @Volatile
    var settings: MotionSettings = InMemoryMotionSettings

    /** 启动时同步一次持久化档位与系统缩放（由 `MainActivity` 在 `setContent` 之前调用）。 */
    fun init(context: Context) {
        saved = settings.read(context)
        systemScale = readSystemScale(context)
        _level.value = saved
    }

    fun set(context: Context, level: MotionLevel) {
        settings.write(context, level)
        saved = level
        _level.value = level
    }

    /**
     * 回到前台时刷新系统缩放（`MainActivity.onResume`）。
     *
     * 不写 `_level`：设置页要展示的是**用户自己选的**档位；系统那一层只改「实际怎么播」，
     * 由 [effective] 现算。若用户刚在系统里关掉动画，返回后第一次切换就是硬切。
     */
    fun refreshSystemScale(context: Context) {
        systemScale = readSystemScale(context)
    }

    /**
     * **此刻实际生效**的档位 = 构建期 profile、系统缩放、运行时档位三者取最严。
     */
    val effective: MotionLevel
        get() = resolveMotionLevel(
            profileAllowsMotion = UiProfileRuntime.current.tokens.motionEnabled,
            saved = saved,
            systemScale = systemScale,
        )

    /** 是否还有任何位移 / 回弹（关闭档下各规格应返回 0ms / 立即落定）。 */
    val animates: Boolean get() = effective != MotionLevel.OFF

    /**
     * 系统是不是把动画整个关掉了（设置 → 无障碍 → 移除动画 / 开发者选项里缩放调 0）。
     *
     * 设置页用它给「关闭」那一行补一句**增量说明**：用户自己没选关闭、但实际不动画时，
     * 必须说清楚「不是你选错了，是系统关了」，否则他会以为开关没生效。
     */
    val systemRemovedAnimations: Boolean get() = systemScale <= 0f

    /**
     * 把一个**时长**规格换算成实际要播的毫秒：关闭档 0；系统缩放 < 1 时按比例缩短（至少 1ms）。
     *
     * 弹簧不经过这里（弹簧没有时长参数，改的是 ζ / 刚度，见 `CoverMotion`）。
     */
    fun duration(baseMs: Int): Int {
        if (!animates) return 0
        val scale = systemScale.coerceIn(0f, 1f)
        if (scale >= 1f) return baseMs
        return (baseMs * scale).roundToInt().coerceAtLeast(1)
    }

    private fun readSystemScale(context: Context): Float = try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ).coerceIn(0f, 1f)
    } catch (e: Exception) {
        // 少数 ROM / 受限 profile 会拒读 Global（SecurityException）；
        // 读不到就按系统默认（1f）走，不因为一次读失败把全 App 动效灭掉。
        1f
    }
}
