package com.branchbase.core.update

import android.os.IBinder
import android.os.IInterface
import android.os.Parcel

/**
 * 静默安装用户服务的 Binder 接口（规格 `docs/specs/update-feed-design.md` §6.1）—— 手写，不是 AIDL 生成的。
 *
 * ## 为什么不用 AIDL
 *
 * SDK 里的 `aidl` 是 x86-64 的 Linux 二进制，本机（arm64）跑不了（aapt2 有原生 arm64 的覆盖，aidl 没有），
 * 一开 `buildFeatures.aidl` 本机就编不过。这里只有两个方法，协议与 AIDL 生成的 Stub / Proxy 相同：
 * 客户端写接口令牌 + `transact`，服务端 `enforceInterface` + 回包。
 *
 * ## 服务端（Shizuku / Stellar）的要求
 *
 * 用户服务只要实现 [IInterface]：服务端取 [IInterface.asBinder] 交给 App，
 * 解绑并要求销毁时按事务码发一次单向调用（见 [ShizukuUserService.onTransact]）。
 */
interface IUpdateInstaller : IInterface {

    /** 以 shell / root 身份安装一个 APK；返回 `pm` 的原话（成功时有一行 `Success`）。 */
    fun install(apkPath: String): String

    companion object {

        const val DESCRIPTOR = "com.branchbase.core.update.IUpdateInstaller"

        const val TRANSACTION_install = IBinder.FIRST_CALL_TRANSACTION + 1

        /** App 侧的代理：用户服务在另一个进程里，本地拿不到实现，只能 transact。 */
        fun asInterface(binder: IBinder): IUpdateInstaller =
            binder.queryLocalInterface(DESCRIPTOR) as? IUpdateInstaller ?: Proxy(binder)

        private class Proxy(private val remote: IBinder) : IUpdateInstaller {

            override fun asBinder(): IBinder = remote

            override fun install(apkPath: String): String {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    data.writeString(apkPath)
                    remote.transact(TRANSACTION_install, data, reply, 0)
                    reply.readException()
                    return reply.readString().orEmpty()
                } finally {
                    data.recycle()
                    reply.recycle()
                }
            }
        }
    }
}
