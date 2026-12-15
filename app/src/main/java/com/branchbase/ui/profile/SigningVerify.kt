package com.branchbase.ui.profile

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import com.branchbase.R
import com.branchbase.uikit.LocalizedText
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.LogLevel
import com.branchbase.ui.log.Logger
import com.branchbase.core.optNonNullString

/**
 * 发布版本（按安装包签名证书指纹区分）。
 *
 * - RELEASE：正式版签名（release keystore）
 * - BETA：测试版签名（debug keystore）
 * - UNKNOWN：未知签名 → 报异常
 */
enum class ReleaseVariant(@StringRes val labelRes: Int) {
    RELEASE(R.string.release_variant_release),
    BETA(R.string.release_variant_beta),
    UNKNOWN(R.string.release_variant_abnormal),
}

// 内置签名指纹（SHA-256，对应 keystore 证书指纹，大写 hex + 冒号分隔）
private const val RELEASE_FINGERPRINT =
    "B3:72:AB:52:EE:47:A0:8E:45:26:6F:1C:11:E0:75:6D:86:E3:83:A0:74:BE:EB:A3:77:FD:3E:BA:7C:F7:99:94"
private const val BETA_FINGERPRINT =
    "AC:AB:BC:09:9F:91:81:8B:58:C5:45:DD:7F:D6:4D:E5:E2:8D:13:31:9E:63:E6:E3:73:02:2B:BB:90:19:F3:DD"

/**
 * 构建校验的**五种终态**（关于页末尾横幅的状态来源）。
 *
 * 为什么要有这个类型：此前那段横幅是写死的绿底文案（「✓ 当前为标准版本号对应的最新构建」），
 * 无论校验成功、失败、还在请求中、还是根本取不到远端文件，都显示同一句话 ——
 * 等于把一个**结论**渲染成了装饰。结论必须由数据推导，且每种失败都要能说清原因。
 */
sealed interface BuildVerifyState {
    /** 正在读取本地签名 / 拉取远端校验文件 */
    data object Checking : BuildVerifyState

    /** 本地编译版本（签名不在正式版/测试版之列）：远端校验文件只覆盖官方发布，本态不参与校验 */
    data object LocalBuild : BuildVerifyState

    /** 远端校验文件取不到（网络不可达 / 该分支尚未发布校验文件）*/
    data object RemoteUnavailable : BuildVerifyState

    /** 本地指纹与远端一致 */
    data object Matched : BuildVerifyState

    /** 本地指纹与远端不一致（可能是被重新打包的 APK）*/
    data object Mismatched : BuildVerifyState
}

/**
 * 由「发布类型 + 本地指纹 + 远端指纹 + 是否请求中」推导校验状态（纯函数，可 JVM 单测）。
 *
 * 判定顺序即优先级：请求中 > 本地编译版本 > 远端不可用 > 一致 / 不一致。
 * 「本地编译版本」优先于「远端不可用」的原因：debug/自签包本来就不该有远端校验文件，
 * 报「无法获取」会让人误以为网络出了问题。
 */
fun buildVerifyState(
    variant: ReleaseVariant,
    localFingerprint: String,
    remoteFingerprint: String?,
    checking: Boolean,
): BuildVerifyState = when {
    checking -> BuildVerifyState.Checking
    variant == ReleaseVariant.UNKNOWN -> BuildVerifyState.LocalBuild
    localFingerprint.isBlank() -> BuildVerifyState.LocalBuild
    remoteFingerprint.isNullOrBlank() -> BuildVerifyState.RemoteUnavailable
    remoteFingerprint.equals(localFingerprint, ignoreCase = true) -> BuildVerifyState.Matched
    else -> BuildVerifyState.Mismatched
}

/**
 * 指纹短显（默认前 4 组，如 `B3:72:AB:52…`）：横幅只用来给人眼做粗略比对，不必铺满 32 组。
 *
 * 读不到指纹时返回**资源**而不是中文常量：这个值是 `verifyCopy` 的参数之一，
 * 纯函数里不能有界面文案（§5.4 C′）。
 */
fun fingerprintShort(fingerprint: String, groups: Int = 4): LocalizedText {
    if (fingerprint.isBlank()) return LocalizedText(R.string.verify_fingerprint_unreadable)
    val parts = fingerprint.split(':')
    if (parts.size <= groups) return LocalizedText(raw = fingerprint)
    return LocalizedText(raw = parts.take(groups).joinToString(":") + "…")
}

/**
 * 校验态的**紧凑文案**：胶囊短标签 + 一行说明（纯函数，可 JVM 单测）。
 *
 * 关于页要在一屏内说清「这个包是不是官方的」，所以结论拆成两级：
 * 胶囊给结论（一致 / 不一致 / 本地编译 / 无法校验 / 校验中），说明给依据（指针对照、失败原因）。
 * 颜色不在这里取 —— `Primer` 是 `@Composable` 色板，配色留在 composable 里按状态取。
 */
data class VerifyCopy(val chip: LocalizedText, val detail: LocalizedText)

/** 由校验状态与指纹推导文案（判定本身见 [buildVerifyState]）。 */
fun verifyCopy(
    state: BuildVerifyState,
    /** 变体的**当前语言**名称（本函数是纯函数，拿不到资源，由调用方解析后传进来）。 */
    variantLabel: String,
    localFingerprint: String,
    remoteFingerprint: String?,
): VerifyCopy = when (state) {
    BuildVerifyState.Checking -> VerifyCopy(
        LocalizedText(R.string.verify_chip_checking),
        LocalizedText(R.string.verify_detail_checking),
    )
    BuildVerifyState.LocalBuild -> VerifyCopy(
        LocalizedText(R.string.verify_chip_local_build),
        LocalizedText(R.string.verify_detail_local_build),
    )
    BuildVerifyState.RemoteUnavailable -> VerifyCopy(
        LocalizedText(R.string.verify_chip_unavailable),
        LocalizedText(R.string.verify_detail_unavailable),
    )
    BuildVerifyState.Matched -> VerifyCopy(
        LocalizedText(R.string.verify_chip_matched),
        // variantLabel 由调用方按当前语言解析后传进来；指纹作为嵌套参数（句子里只有一个位置）
        LocalizedText(
            R.string.verify_detail_matched,
            listOf(variantLabel, fingerprintShort(localFingerprint)),
        ),
    )
    BuildVerifyState.Mismatched -> VerifyCopy(
        LocalizedText(R.string.verify_chip_mismatched),
        LocalizedText(
            R.string.verify_detail_mismatched,
            listOf(fingerprintShort(localFingerprint), fingerprintShort(remoteFingerprint.orEmpty())),
        ),
    )
}

/**
 * 读取当前 APK 的签名证书 SHA-256 指纹（大写 hex + 冒号分隔）。
 * 失败返回空串。
 */
fun signatureFingerprint(context: Context): String = try {
    val pm = context.packageManager
    val pkgInfo = if (Build.VERSION.SDK_INT >= 28) {
        pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
    }
    val cert = if (Build.VERSION.SDK_INT >= 28) {
        pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()
    } else {
        @Suppress("DEPRECATION")
        pkgInfo.signatures?.firstOrNull()
    } ?: return ""

    val fp = fingerprintOf(cert)
    Logger.debug(LogCategory.LOCAL_TASK, "SigningVerify", "读取签名指纹 ${fp.take(23)}…")
    fp
} catch (e: Exception) {
    ""
}

private fun fingerprintOf(cert: android.content.pm.Signature): String {
    val md = MessageDigest.getInstance("SHA-256")
    return md.digest(cert.toByteArray()).joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
}

/** 通道包应有的签名指纹：正式包用 release 钥匙，其余（beta / dev / test / perf）用 beta 钥匙。 */
fun channelFingerprint(applicationId: String): String =
    if (applicationId == "com.branchbase") RELEASE_FINGERPRINT else BETA_FINGERPRINT

/** 一个 APK 文件的包名与签名证书 SHA-256 指纹。 */
data class ArchiveIdentity(val packageName: String, val fingerprint: String)

/**
 * 读取一个 APK **文件**的包名与签名证书指纹；读不到（不是 APK / 损坏 / 没签名）返回 null。
 *
 * 更新包安装前再查一遍（规格 `docs/specs/update-feed-design.md` §6.2）：清单是不可信输入，
 * 信任锚是这里钉死的两把钥匙。
 */
fun archiveIdentity(context: Context, file: java.io.File): ArchiveIdentity? = try {
    val pm = context.packageManager
    val pkgInfo = if (Build.VERSION.SDK_INT >= 28) {
        pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNATURES)
    } ?: return null
    val cert = if (Build.VERSION.SDK_INT >= 28) {
        pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()
    } else {
        @Suppress("DEPRECATION")
        pkgInfo.signatures?.firstOrNull()
    } ?: return null
    ArchiveIdentity(pkgInfo.packageName, fingerprintOf(cert))
} catch (e: Exception) {
    null
}

/**
 * 按签名指纹判定发布版本。非测试版/正式版签名时返回 UNKNOWN（异常）。
 */
fun resolveReleaseVariant(context: Context): ReleaseVariant {
    val fp = signatureFingerprint(context)
    return when (fp) {
        RELEASE_FINGERPRINT -> ReleaseVariant.RELEASE
        BETA_FINGERPRINT -> ReleaseVariant.BETA
        else -> ReleaseVariant.UNKNOWN
    }
}

/** 解析 signature.txt 的 fingerprint 行（`fingerprint=...`），返回指纹或空串。 */
fun parseSignatureFingerprint(signatureContent: String): String =
    signatureContent
        .lineSequence()
        .firstOrNull { it.startsWith("fingerprint=") }
        ?.removePrefix("fingerprint=")
        ?.trim()
        .orEmpty()

/** 拉取远端校验文件内容（公开仓库 raw URL），失败返回 null。 */
fun fetchRemoteSignature(owner: String, repo: String, branch: String, path: String): String? = try {
    val url = URL("https://raw.githubusercontent.com/$owner/$repo/$branch/$path")
    val conn = url.openConnection() as HttpURLConnection
    conn.connectTimeout = 10_000
    conn.readTimeout = 10_000
    conn.requestMethod = "GET"
    if (conn.responseCode == 200) {
        Logger.remote("拉取校验文件 $path → 200", "SigningVerify")
        conn.inputStream.bufferedReader().use { it.readText() }
    } else {
        Logger.warn(LogCategory.REMOTE_EXEC, "SigningVerify", "拉取校验文件失败 HTTP ${conn.responseCode}")
        null
    }
} catch (e: Exception) {
    Logger.warn(LogCategory.REMOTE_EXEC, "SigningVerify", "拉取校验文件异常：$e")
    null
}

/** 拉取 latest release 的 signature.txt 附件内容（GitHub API），失败返回 null。 */
fun fetchLatestReleaseSignature(owner: String, repo: String): String? = try {
    // 1. 拉 latest release JSON，找 signature.txt 的 browser_download_url
    val apiUrl = URL("https://api.github.com/repos/$owner/$repo/releases/latest")
    val apiConn = apiUrl.openConnection() as HttpURLConnection
    apiConn.connectTimeout = 10_000
    apiConn.readTimeout = 10_000
    apiConn.requestMethod = "GET"
    apiConn.setRequestProperty("Accept", "application/vnd.github+json")
    apiConn.setRequestProperty("User-Agent", "Branchbase")
    val releaseJson = apiConn.inputStream.bufferedReader().use { it.readText() }
    val assetsArr = JSONObject(releaseJson).optJSONArray("assets")
    val downloadUrl = (0 until (assetsArr?.length() ?: 0))
        .map { assetsArr!!.getJSONObject(it) }
        .firstOrNull { it.optNonNullString("name") == "signature.txt" }
        ?.optNonNullString("browser_download_url")
        ?: return null
    // 2. 下载 signature.txt 附件
    val dlConn = URL(downloadUrl).openConnection() as HttpURLConnection
    dlConn.connectTimeout = 10_000
    dlConn.readTimeout = 10_000
    dlConn.requestMethod = "GET"
    if (dlConn.responseCode == 200) {
        Logger.remote("拉取 latest release signature.txt → 200", "SigningVerify")
        dlConn.inputStream.bufferedReader().use { it.readText() }
    } else {
        Logger.warn(LogCategory.REMOTE_EXEC, "SigningVerify", "拉取 latest release 校验文件失败 HTTP ${dlConn.responseCode}")
        null
    }
} catch (e: Exception) {
    Logger.warn(LogCategory.REMOTE_EXEC, "SigningVerify", "拉取 latest release 校验文件异常：$e")
    null
}
