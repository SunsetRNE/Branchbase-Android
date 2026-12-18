package com.branchbase.downloader

import android.app.Notification
import android.app.NotificationManager
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 五项通知能力的判定规则（纯函数）。
 *
 * 重点钉住两件容易画错的事：
 * 1. **「读不到」不是「没开」**：渠道还没建、锁屏值是「未设置」、厂商没公开读取方式 —— 都是 UNKNOWN；
 * 2. **只有通知栏能「申请」**：权限被拒（还能弹框）与总开关被关（只能去设置）必须分开。
 */
class NotificationCapabilitiesTest {

    private fun channel(
        id: String,
        importance: Int = NotificationManager.IMPORTANCE_DEFAULT,
        lockscreen: Int = NotificationChannelReading.LOCKSCREEN_UNSET,
        sound: Boolean = true,
        vibration: Boolean = false,
    ) = NotificationChannelReading(
        id = id,
        exists = true,
        importance = importance,
        lockscreenVisibility = lockscreen,
        hasSound = sound,
        vibrationEnabled = vibration,
    )

    private fun stateOf(
        statuses: List<NotificationCapabilityStatus>,
        capability: NotificationCapability,
    ): NotificationCapabilityState = statuses.first { it.capability == capability }.state

    // ── 通知栏 ──

    @Test
    fun `通知栏_权限被拒还能弹授权框`() {
        val status = NotificationCapabilityRules.shade(NotificationPermission.Status.DENIED, notificationsEnabled = true)
        assertEquals(NotificationCapabilityState.REQUESTABLE, status.state)
        assertEquals(NotificationCapabilityGrant.RUNTIME_PERMISSION, status.grant)
        assertEquals(true, status.canRequest)
    }

    @Test
    fun `通知栏_权限给了但总开关被关_只能去设置`() {
        val status = NotificationCapabilityRules.shade(NotificationPermission.Status.GRANTED, notificationsEnabled = false)
        assertEquals(NotificationCapabilityState.BLOCKED, status.state)
        assertEquals(false, status.canRequest)
    }

    @Test
    fun `通知栏_权限与总开关都放行才算开`() {
        val status = NotificationCapabilityRules.shade(NotificationPermission.Status.GRANTED, notificationsEnabled = true)
        assertEquals(NotificationCapabilityState.GRANTED, status.state)
        // API 33 以下没有运行时权限这一层
        assertEquals(
            NotificationCapabilityState.GRANTED,
            NotificationCapabilityRules.shade(NotificationPermission.Status.NOT_REQUIRED, notificationsEnabled = true).state,
        )
    }

    // ── 锁屏 ──

    @Test
    fun `锁屏_公开与隐藏内容都算放行_私密算被关`() {
        assertEquals(
            NotificationCapabilityState.GRANTED,
            NotificationCapabilityRules.lockscreen(listOf(channel("a", lockscreen = Notification.VISIBILITY_PUBLIC))).state,
        )
        assertEquals(
            NotificationCapabilityState.GRANTED,
            NotificationCapabilityRules.lockscreen(listOf(channel("a", lockscreen = Notification.VISIBILITY_PRIVATE))).state,
        )
        // SECRET = -1，与已隐藏的 NO_LOCKSCREEN 同值：锁屏上不显示内容
        assertEquals(
            NotificationCapabilityState.BLOCKED,
            NotificationCapabilityRules.lockscreen(listOf(channel("a", lockscreen = Notification.VISIBILITY_SECRET))).state,
        )
    }

    @Test
    fun `锁屏_未设置是未知而不是被关`() {
        // 实机 ColorOS 16 上新建渠道就是这个值：渠道没就锁屏表过态，显不显示由系统说了算。
        val status = NotificationCapabilityRules.lockscreen(listOf(channel("a")))
        assertEquals(NotificationCapabilityState.UNKNOWN, status.state)
        assertEquals(NotificationCapabilityGrant.CHANNEL_SETTING, status.grant)
    }

    @Test
    fun `锁屏_跟随全局的渠道_全局开着就是放行_全局关着就是被关`() {
        assertEquals(
            NotificationCapabilityState.GRANTED,
            NotificationCapabilityRules.lockscreen(listOf(channel("a")), globalShow = 1).state,
        )
        assertEquals(
            NotificationCapabilityState.BLOCKED,
            NotificationCapabilityRules.lockscreen(listOf(channel("a")), globalShow = 0).state,
        )
        // 全局读不到：还是未知
        assertEquals(
            NotificationCapabilityState.UNKNOWN,
            NotificationCapabilityRules.lockscreen(listOf(channel("a")), globalShow = null).state,
        )
    }

    @Test
    fun `锁屏_全局关着时_渠道怎么设都没用`() {
        val status = NotificationCapabilityRules.lockscreen(
            listOf(channel("a", lockscreen = Notification.VISIBILITY_PUBLIC)),
            globalShow = 0,
        )
        assertEquals(NotificationCapabilityState.BLOCKED, status.state)
        assertEquals(true, status.evidence.startsWith("global=0 "))
    }

    @Test
    fun `锁屏_厂商按应用关掉时直接算被关`() {
        val channels = listOf(channel("a", lockscreen = Notification.VISIBILITY_PUBLIC))
        assertEquals(
            NotificationCapabilityState.BLOCKED,
            NotificationCapabilityRules.lockscreen(channels, globalShow = 1, vendorVisibility = -1).state,
        )
        // 1 = 显示、0 = 隐藏内容：都算放行，剩下看渠道与全局
        assertEquals(
            NotificationCapabilityState.GRANTED,
            NotificationCapabilityRules.lockscreen(channels, globalShow = 1, vendorVisibility = 1).state,
        )
        assertEquals(
            NotificationCapabilityState.GRANTED,
            NotificationCapabilityRules.lockscreen(channels, globalShow = 1, vendorVisibility = 0).state,
        )
    }

    // ── 横幅 ──

    @Test
    fun `横幅_只有高重要度的渠道会弹`() {
        assertEquals(
            NotificationCapabilityState.GRANTED,
            NotificationCapabilityRules.banner(listOf(channel("a", importance = NotificationManager.IMPORTANCE_HIGH))).state,
        )
        assertEquals(
            NotificationCapabilityState.BLOCKED,
            NotificationCapabilityRules.banner(listOf(channel("a", importance = NotificationManager.IMPORTANCE_DEFAULT))).state,
        )
        assertEquals(
            NotificationCapabilityState.BLOCKED,
            NotificationCapabilityRules.banner(listOf(channel("a", importance = NotificationManager.IMPORTANCE_LOW))).state,
        )
    }

    @Test
    fun `横幅_有弹有不弹算部分`() {
        val status = NotificationCapabilityRules.banner(
            listOf(
                channel("urgent", importance = NotificationManager.IMPORTANCE_HIGH),
                channel("normal", importance = NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
        assertEquals(NotificationCapabilityState.PARTIAL, status.state)
    }

    // ── 静默 ──

    @Test
    fun `静默_低重要度或无声无震都算静`() {
        assertEquals(
            NotificationCapabilityState.GRANTED,
            NotificationCapabilityRules.silent(listOf(channel("a", importance = NotificationManager.IMPORTANCE_LOW))).state,
        )
        assertEquals(
            NotificationCapabilityState.GRANTED,
            NotificationCapabilityRules.silent(listOf(channel("a", sound = false, vibration = false))).state,
        )
        assertEquals(
            NotificationCapabilityState.BLOCKED,
            NotificationCapabilityRules.silent(listOf(channel("a", sound = true))).state,
        )
        // 只关了声音、振动还开着 —— 仍然会震，不算静默
        assertEquals(
            NotificationCapabilityState.BLOCKED,
            NotificationCapabilityRules.silent(listOf(channel("a", sound = false, vibration = true))).state,
        )
    }

    // ── 灵动岛 ──

    @Test
    fun `灵动岛_低于安卓16是不支持而不是没开`() {
        val status = NotificationCapabilityRules.island(
            promotedSupported = false,
            promotedAllowed = null,
            vendor = IslandVendor.OPPO,
        )
        assertEquals(NotificationCapabilityState.UNSUPPORTED, status.state)
        assertEquals(NotificationCapabilityGrant.SYSTEM_SWITCH, status.grant)
    }

    @Test
    fun `灵动岛_安卓16读系统的提升位`() {
        assertEquals(
            NotificationCapabilityState.GRANTED,
            NotificationCapabilityRules.island(true, true, IslandVendor.OPPO).state,
        )
        assertEquals(
            NotificationCapabilityState.BLOCKED,
            NotificationCapabilityRules.island(true, false, IslandVendor.XIAOMI).state,
        )
        assertEquals(
            NotificationCapabilityState.UNKNOWN,
            NotificationCapabilityRules.island(true, null, IslandVendor.VIVO).state,
        )
    }

    // ── 汇总 ──

    @Test
    fun `汇总_读不到的渠道不参与表决`() {
        // 一条还没建的渠道 + 一条已知放行的渠道 = 放行（不是「部分」）
        val absent = NotificationChannelReading("absent")
        val status = NotificationCapabilityRules.banner(
            listOf(channel("urgent", importance = NotificationManager.IMPORTANCE_HIGH), absent),
        )
        assertEquals(NotificationCapabilityState.GRANTED, status.state)
        assertEquals(true, status.evidence.contains("absent: absent"))
    }

    @Test
    fun `汇总_一个读得到的都没有才是未知`() {
        val status = NotificationCapabilityRules.banner(
            listOf(NotificationChannelReading("a"), NotificationChannelReading("b")),
        )
        assertEquals(NotificationCapabilityState.UNKNOWN, status.state)
        assertEquals("no channels", NotificationCapabilityRules.banner(emptyList()).evidence)
    }

    @Test
    fun `快照_五项按界面顺序各出现一次`() {
        val statuses = NotificationCapabilityRules.snapshot(
            permission = NotificationPermission.Status.GRANTED,
            notificationsEnabled = true,
            all = listOf(channel("a")),
            banner = listOf(channel("a")),
            audible = listOf(channel("a")),
            lockScreenGlobal = null,
            vendor = null,
            promotedSupported = true,
            promotedAllowed = true,
            islandVendor = IslandVendor.OPPO,
        )
        assertEquals(
            listOf(
                NotificationCapability.SHADE,
                NotificationCapability.LOCKSCREEN,
                NotificationCapability.BANNER,
                NotificationCapability.SILENT,
                NotificationCapability.ISLAND,
            ),
            statuses.map { it.capability },
        )
        assertEquals(NotificationCapabilityState.GRANTED, stateOf(statuses, NotificationCapability.SHADE))
        assertEquals(NotificationCapabilityState.UNKNOWN, stateOf(statuses, NotificationCapability.LOCKSCREEN))
        assertEquals(NotificationCapabilityState.BLOCKED, stateOf(statuses, NotificationCapability.BANNER))
        assertEquals(NotificationCapabilityState.BLOCKED, stateOf(statuses, NotificationCapability.SILENT))
        assertEquals(NotificationCapabilityState.GRANTED, stateOf(statuses, NotificationCapability.ISLAND))
    }

    @Test
    fun `快照_横幅与静默只看提醒渠道_进度渠道不参与`() {
        // 进度渠道按设计就是 LOW、不弹不响：算进「横幅 / 静默」会把「本来就是这个重要度」画成「被系统关了」。
        val statuses = NotificationCapabilityRules.snapshot(
            permission = NotificationPermission.Status.GRANTED,
            notificationsEnabled = true,
            all = listOf(
                channel("progress", importance = NotificationManager.IMPORTANCE_LOW),
                channel("done", importance = NotificationManager.IMPORTANCE_HIGH),
            ),
            banner = listOf(channel("done", importance = NotificationManager.IMPORTANCE_HIGH)),
            audible = listOf(channel("done", importance = NotificationManager.IMPORTANCE_HIGH)),
            lockScreenGlobal = null,
            vendor = null,
            promotedSupported = true,
            promotedAllowed = true,
            islandVendor = IslandVendor.OPPO,
        )
        assertEquals(NotificationCapabilityState.GRANTED, stateOf(statuses, NotificationCapability.BANNER))
        assertEquals(NotificationCapabilityState.BLOCKED, stateOf(statuses, NotificationCapability.SILENT))
        assertEquals(NotificationCapabilityState.UNKNOWN, stateOf(statuses, NotificationCapability.LOCKSCREEN))
    }

    @Test
    fun `厂商按应用的横幅关掉时_渠道再高也不弹`() {
        val channels = listOf(channel("urgent", importance = NotificationManager.IMPORTANCE_HIGH))
        assertEquals(
            NotificationCapabilityState.GRANTED,
            NotificationCapabilityRules.banner(channels, vendorBanner = true).state,
        )
        val off = NotificationCapabilityRules.banner(channels, vendorBanner = false)
        assertEquals(NotificationCapabilityState.BLOCKED, off.state)
        assertEquals(true, off.evidence.startsWith("vendorBanner=false;"))
        // 读不到厂商开关：只看渠道
        assertEquals(NotificationCapabilityState.GRANTED, NotificationCapabilityRules.banner(channels).state)
    }

    @Test
    fun `厂商按应用把铃声与振动都关掉时_渠道带着声音也是静的`() {
        val channels = listOf(channel("urgent", importance = NotificationManager.IMPORTANCE_HIGH, sound = true))
        val muted = OplusAppSwitches.Reading(banner = true, lockScreenVisibility = 1, ringtone = false, vibration = false)
        assertEquals(
            NotificationCapabilityState.GRANTED,
            NotificationCapabilityRules.silent(channels, vendor = muted).state,
        )
        // 只关了铃声、振动还开着：不算静默
        val vibrateOnly = muted.copy(vibration = true)
        assertEquals(
            NotificationCapabilityState.BLOCKED,
            NotificationCapabilityRules.silent(channels, vendor = vibrateOnly).state,
        )
        // 没有厂商读数：只看渠道
        assertEquals(NotificationCapabilityState.BLOCKED, NotificationCapabilityRules.silent(channels).state)
    }

    @Test
    fun `偏好默认值_锁屏横幅上岛开_静默关`() {
        val policy = NotificationPolicy()
        assertEquals(true, policy.lockscreen)
        assertEquals(true, policy.banner)
        assertEquals(true, policy.island)
        assertEquals(false, policy.silent)
    }

    // ── 各家岛的归属 ──

    @Test
    fun `岛的归属_认品牌而不只是厂商`() {
        assertEquals(IslandVendor.OPPO, IslandVendor.of("OnePlus", "OnePlus"))
        assertEquals(IslandVendor.OPPO, IslandVendor.of("realme", "realme"))
        assertEquals(IslandVendor.XIAOMI, IslandVendor.of("Redmi", "Xiaomi"))
        assertEquals(IslandVendor.XIAOMI, IslandVendor.of("POCO", "Xiaomi"))
        assertEquals(IslandVendor.VIVO, IslandVendor.of("iQOO", "vivo"))
        // 品牌认不到时看厂商
        assertEquals(IslandVendor.XIAOMI, IslandVendor.of("unknown", "Xiaomi"))
        // 两样都认不到 = 通用叫法
        assertEquals(IslandVendor.CUSTOM, IslandVendor.of("google", "Google"))
    }
}
