package com.branchbase.downloader

import android.content.Context
import android.os.Process

/**
 * ColorOS 按应用的通知开关（`android.app.OplusNotificationManager`：公开类、公开方法，但不是 SDK）。
 *
 * ## 为什么敢读（2026-12-18 真机实测，一次性探测包，targetSdk 36 的普通 App）
 *
 * - 四个读法都能反射调到，**值反映真实状态**：用特权身份把探测包自己的开关翻面之后，
 *   普通 App 读到的新值跟着变（横幅 true → false、锁屏 1 → 2、铃声 / 振动 false → true）；
 * - 对应的写接口对普通 App 是**空操作**（不抛异常也不生效）—— 它是用户的开关，App 本来就不该改；
 * - 渠道上的 ColorOS 私有字段（`mShowBanner` 等）从 `NotificationChannel` 上读不到（没有那些方法 / 字段），
 *   也不需要：按应用的那几个开关才是用户真正在「应用通知管理」里拨的；
 * - 两个「读全部应用」的接口对普通 App 直接抛 `SecurityException`，不碰。
 *
 * ## 边界
 *
 * 不是 OPPO 系（[IslandVendor.OPPO]）、或类 / 方法不在（以后的系统改了），整组返回 null，
 * 探测退回公开 API —— 读不到就是读不到，不猜。
 */
internal object OplusAppSwitches {

    /** 一次读数；`null` 字段 = 那一项没读到。 */
    data class Reading(
        /** 按应用的「横幅通知」开关。 */
        val banner: Boolean?,
        /**
         * 按应用的「锁屏通知」档位（原始 int）。与 `Notification` 的三个可见性常量同值：
         * `1` = 显示通知、`0` = 隐藏通知内容、`-1` = 不显示。
         * （厂商自己的通知中心应用里：`canShowAppLockScreen` 只在 `-1` 时为 false；
         * 「隐藏详情」开关在 `1` 与 `0` 之间切换。）
         */
        val lockScreenVisibility: Int?,
        /** 按应用的「铃声」是否放行；false = 不响。 */
        val ringtone: Boolean?,
        /** 按应用的「振动」是否放行；false = 不震。 */
        val vibration: Boolean?,
    )

    /** 读一次；不是 OPPO 系或读不到任何一项时返回 null。 */
    fun read(context: Context): Reading? {
        if (IslandVendor.ofDevice() != IslandVendor.OPPO) return null
        return runCatching {
            val cls = Class.forName(CLASS)
            val mgr = cls.getDeclaredConstructor().newInstance()
            val pkg = context.packageName
            // `UserHandle.myUserId()` 不在公开 SDK 里；每个用户 10 万个 uid
            val user = Process.myUid() / PER_USER_RANGE
            val reading = Reading(
                banner = bool(cls, mgr, "getAppBanner", pkg, user),
                lockScreenVisibility = int(cls, mgr, "getAppVisibility", pkg, user),
                ringtone = bool(cls, mgr, "isAppRingtonePermissionGranted", pkg, user),
                vibration = bool(cls, mgr, "isAppVibrationPermissionGranted", pkg, user),
            )
            // 一项都没读到（类还在、方法全没了）等于没有这层信息
            if (reading.banner == null && reading.lockScreenVisibility == null &&
                reading.ringtone == null && reading.vibration == null
            ) {
                null
            } else {
                reading
            }
        }.getOrNull()
    }

    private fun bool(cls: Class<*>, mgr: Any, name: String, pkg: String, user: Int): Boolean? =
        runCatching {
            cls.getMethod(name, String::class.java, Int::class.javaPrimitiveType).invoke(mgr, pkg, user) as? Boolean
        }.getOrNull()

    private fun int(cls: Class<*>, mgr: Any, name: String, pkg: String, user: Int): Int? =
        runCatching {
            cls.getMethod(name, String::class.java, Int::class.javaPrimitiveType).invoke(mgr, pkg, user) as? Int
        }.getOrNull()

    private const val CLASS = "android.app.OplusNotificationManager"
    private const val PER_USER_RANGE = 100000
}
