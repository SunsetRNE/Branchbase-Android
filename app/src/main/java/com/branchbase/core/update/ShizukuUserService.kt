package com.branchbase.core.update

import android.content.Context
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import androidx.annotation.Keep
import java.io.File
import kotlin.system.exitProcess

/**
 * 静默安装的用户服务（规格 `docs/specs/update-feed-design.md` §6.1）。
 *
 * 这个类由 Shizuku / Stellar 按**类名**从 APK 里加载，在独立进程里以 shell（uid 2000）或 root 身份运行。
 * 它不是普通的 App 进程：`Application` 不会创建，[Context] 的很多 API（`registerReceiver` 等）也不工作，
 * 所以这里只做一件不依赖它们的事 —— 调 `pm install`，与 `adb install` 走的是同一条路。
 *
 * 为什么不用 `PackageInstaller` 会话：会话提交后的结果要靠 `IntentSender` 送回来，
 * 而用户服务进程里收不到广播（见上）；`pm install` 是同步的，原话直接是返回值。
 *
 * 不要在这里碰 App 的单例（日志、偏好存储等）—— 那个进程里它们都没有初始化。
 */
@Keep
class ShizukuUserService() : Binder(), IUpdateInstaller {

    init {
        attachInterface(this, IUpdateInstaller.DESCRIPTOR)
    }

    /** 带 [Context] 的构造只有 Shizuku API v13 才会用；无参的是主构造 —— 服务端先找带 Context 的，找不到再用无参的，两个都要留着。 */
    @Keep
    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : this()

    override fun asBinder(): IBinder = this

    override fun install(apkPath: String): String {
        // 跑的是与 root 档**同一条命令**（`silentInstallCommand`）：固定 `--user 0`（只装到 0 号用户，
        // 不装到 999 / 998 / 997 等分身用户目录，用户裁决 2026-12-17），包经**管道**交给 `pm`。
        //
        // 为什么不是把安装包直接重定向成标准输入：下载落在 `getExternalFilesDir`（FUSE，
        // `u:object_r:fuse:s0`），那个 fd 经 binder 交给 system_server 时内核按 SELinux 拒掉整笔事务
        // （2026-12-19 真机日志：`cmd: Failure calling service package: Failed transaction (2147483646)`）。
        // 管道没有文件标签；路径只由本进程（shell / root）打开。
        val apk = File(apkPath)
        val process = ProcessBuilder("/system/bin/sh", "-c", silentInstallCommand(apkPath, apk.length()))
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        process.waitFor()
        return output.trim()
    }

    /**
     * 收事务（与 AIDL 生成的 Stub 同一套）：
     *
     * - 安装：校验接口令牌，回包写「无异常 + 字符串」；
     * - 销毁：服务端解绑并要求销毁时发的单向事务。文档写的事务码是 16777115、aidl 里写 16777114 —— 两个都认，
     *   且不校验令牌（对不上也照退，否则用户服务会一直留着）；
     * - 其余交给 [Binder.onTransact]（含 `INTERFACE_TRANSACTION`，它回的就是 [IUpdateInstaller.DESCRIPTOR]）。
     */
    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean = when (code) {
        IUpdateInstaller.TRANSACTION_install -> {
            data.enforceInterface(IUpdateInstaller.DESCRIPTOR)
            val output = install(data.readString().orEmpty())
            reply?.writeNoException()
            reply?.writeString(output)
            true
        }

        TRANSACTION_DESTROY_AIDL, TRANSACTION_DESTROY_SERVER -> {
            exitProcess(0)
        }

        else -> super.onTransact(code, data, reply, flags)
    }

    private companion object {
        const val TRANSACTION_DESTROY_AIDL = 16777114
        const val TRANSACTION_DESTROY_SERVER = 16777115
    }
}
