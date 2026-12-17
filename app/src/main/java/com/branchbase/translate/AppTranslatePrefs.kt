package com.branchbase.translate

import android.content.Context
import android.content.SharedPreferences
import com.branchbase.core.AppPrefs

/**
 * `:translate` 设置端口的壳实现：全部落到 `ui_settings.xml`（[AppPrefs]）。
 *
 * ## 为什么必须经 [AppPrefs] 而不是自己开文件
 *
 * 设置在 versionCode 417 从旧的 `branchbase.xml` 迁到了 `ui_settings.xml`，之后
 * `StartupWork.migrateLegacyPrefs()` 每次启动都会把旧文件里已迁走的键删掉。
 * `:translate` 原先自带旧文件名直接读写，于是升级后读到空文件（设置回默认），
 * 写进去的值也在下次启动被清掉。模块改成注入端口后（见 [TranslatePrefs]），
 * 壳在这里把端口接到唯一的设置文件上 —— 417 迁移时复制过去的旧值也随之读回来。
 *
 * 与 [TranslateSecretStore] 的分工：API Key 走密文库（`CredentialVault`），
 * 其余设置键走这里。
 */
object AppTranslatePrefs : TranslatePrefs {

    override fun getBoolean(context: Context, key: String, default: Boolean): Boolean =
        AppPrefs.get(context).getBoolean(key, default)

    override fun getString(context: Context, key: String, default: String?): String? =
        AppPrefs.get(context).getString(key, default)

    override fun edit(context: Context): TranslatePrefs.Editor = Editor(AppPrefs.get(context).edit())

    private class Editor(private val delegate: SharedPreferences.Editor) : TranslatePrefs.Editor {
        override fun putBoolean(key: String, value: Boolean): TranslatePrefs.Editor =
            apply { delegate.putBoolean(key, value) }

        override fun putString(key: String, value: String): TranslatePrefs.Editor =
            apply { delegate.putString(key, value) }

        override fun remove(key: String): TranslatePrefs.Editor = apply { delegate.remove(key) }

        override fun apply() {
            delegate.apply()
        }
    }
}
