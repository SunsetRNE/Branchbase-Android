package com.branchbase

import android.app.Activity
import android.content.Context
import android.view.Choreographer
import com.branchbase.cache.PrefsJsonCache
import com.branchbase.core.AccountChecks
import com.branchbase.core.AccountStore
import com.branchbase.core.AppPrefs
import com.branchbase.core.AvatarCache
import com.branchbase.core.LocalPrefs
import com.branchbase.core.LocalRepos
import com.branchbase.core.SessionRepository
import com.branchbase.core.fonts.BuiltinFont
import com.branchbase.ui.log.DeviceProfile
import com.branchbase.ui.log.LogCategory
import com.branchbase.ui.log.Logger
import com.branchbase.ui.notification.NotifPrefs
import com.branchbase.ui.settings.FontPick
import com.branchbase.ui.settings.FontRuntime
import com.branchbase.ui.settings.HighlightCrashWatch
import com.branchbase.ui.settings.HighlightPrefs
import com.branchbase.ui.settings.fontPreference
import com.branchbase.ui.task.TaskStore
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext

/**
 * **首帧后**的启动后台工作：把「启动路径上的裸 `Thread { runBlocking }`」收进一个结构化协程。
 *
 * ## 为什么是「首帧后」
 *
 * 416 的 `MainActivity.onCreate` 在 `setContent` 之前起了 5 个裸线程（任务清理 / 本地仓库迁移 /
 * 账号检查 / 头像预热 / 字体预取），外加 `Application` 里的凭据预热。它们各自 `runBlocking`、
 * 没有父子关系、异常无处可去，而且和首屏取数抢同一个 IO 池。现在：
 * - `Choreographer.postFrameCallback` 在首帧绘制那一拍之后启动；
 * - 一个 `SupervisorJob + Dispatchers.IO` 的 scope 统一持有，单个任务失败不影响其它任务；
 * - 每个任务用 `step` 包住：失败只记一条日志（步骤名 + 异常类型），不会把整个 App 带走。
 *
 * ## 迁移放在这一阶段的最前面
 *
 * [migrateLegacyPrefs] 把 416 及以前混在 `branchbase.xml` 里的四类数据搬走：
 * 大 JSON → `PrefsJsonCache`；通知状态 → `notif_state.xml`；头像地址 → `local_cache.xml`；
 * 我的反应 → `local_state.xml`。全部在 IO，旧键最后**一次 commit** 清掉
 * （逐键删除会让 283 KB 的旧 XML 反复重写）。失败不丢数据：读路径仍可从旧文件降级读取，
 * 下一次启动重试。
 *
 * ## 哪些**没有**搬到这里
 *
 * - `CredentialVault.warmUp`：登录态恢复会**先于**首帧读账号表（`LoginViewModel.init`），
 *   凭据预热必须继续在 `Application.onCreate` 的后台线程里抢跑，否则主线程会自己做
 *   KeyStore 迁移；它已经在后台，不属于本单要解绑的主线程链。
 * - `LogManager.init` / `CrashCapture.install` / `NetworkWatch.install`：日志与崩溃现场必须
 *   在最早时刻就绪，且都是轻量初始化（日志写盘在专用线程）。
 */
object StartupWork {

    private val started = AtomicBoolean(false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * 启动里的一步：失败只记一条日志（785「兜底留痕」），不让它把整个 App 带走。
     *
     * 记步骤名 + 异常类型，不记异常消息（可能带路径或令牌）。
     */
    private inline fun <T> step(name: String, block: () -> T): Result<T> =
        runCatching(block).onFailure {
            Logger.warn(LogCategory.LOCAL_TASK, "启动", "$name 失败：${it.javaClass.simpleName}")
        }

    /** 在**首帧绘制之后**启动全部启动后台工作（主线程调用）。 */
    fun startAfterFirstFrame(activity: Activity) {
        Choreographer.getInstance().postFrameCallback {
            // DeviceProfile 需要 Activity 的 Display（主线程捕获），采集与写日志在 IO。
            DeviceProfile.logAsync(activity)
            start(activity.applicationContext)
        }
    }

    /** 幂等启动（测试 / 其它入口可直接调）。 */
    fun start(context: Context) {
        if (!started.compareAndSet(false, true)) return
        val app = context.applicationContext
        scope.launch {
            // 会话先就位：缓存按账号命名空间隔离，迁移必须落在当前账号的目录里。
            step("会话加载") { SessionRepository.ensureLoaded(app) }
            step("旧设置迁移") { migrateLegacyPrefs(app) }

            supervisorScope {
                launch { step("任务清理") { TaskStore.prune(app) } }

                launch {
                    // 语法高亮（782）：先归因上一程（挂着高亮时闪退 → 自动关掉那个语种），
                    // 再按开关预热最近用过的语种；预缓存整体出事按崩溃记
                    step("高亮开关归并") { HighlightPrefs.settleEnabled(app) }
                    step("高亮闪退归因") { HighlightCrashWatch.checkPreviousCrash(app) }
                    runCatching { HighlightCrashWatch.warm(app) }
                        .onFailure { HighlightCrashWatch.reportPreCacheCrash(app, it) }
                }

                launch {
                    step("本地仓库迁移") {
                        val migration = LocalRepos.migrateFromExternal(app)
                        val root = LocalRepos.base(app).absolutePath
                        Logger.local(
                            when {
                                migration.failed > 0 ->
                                    "本地仓库迁移未完成：成功 ${migration.moved} / 失败 ${migration.failed}（下次启动继续）；根目录 $root"
                                migration.alreadyDone -> "本地仓库根目录 $root（已迁移过）"
                                else -> "本地仓库已迁到内部存储：${migration.moved} 个；根目录 $root"
                            },
                            "Repos",
                        )
                    }
                }

                launch { step("账号检查") { AccountChecks.checkAll(app) } }

                launch {
                    step("头像预热") {
                        val acc = AccountStore.current(app) ?: return@step
                        val url = acc.avatarUrl
                        if (url != null && !AvatarCache.has(app, acc.login)) {
                            AvatarCache.refresh(app, acc.login, url)
                        }
                    }
                }

                launch {
                    step("字体预取") {
                        if (fontPreference(app) == FontPick.Wenkai && !BuiltinFont.isInstalled(app)) {
                            BuiltinFont.ensure(app)
                            // 下载完成且用户没有在这期间改成别的档位 → 立刻生效。
                            if (BuiltinFont.isInstalled(app) && fontPreference(app) == FontPick.Wenkai) {
                                withContext(Dispatchers.Main) { FontRuntime.set(app, FontPick.Wenkai) }
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * 一次性迁移（IO）。
     *
     * 顺序：大 JSON 文件 → 通知状态 → 头像地址 → reaction 登记 → **一次**清理旧键。
     * 每一项都是「写成功（或目标已有）才允许删旧键」；失败时旧键原样留在 `branchbase`，
     * 下次启动重试，任何一步都不会让用户数据消失。
     */
    internal suspend fun migrateLegacyPrefs(context: Context) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val legacy = app.getSharedPreferences(AppPrefs.LEGACY_FILE, Context.MODE_PRIVATE)
        if (legacy.all.isEmpty()) return@withContext

        // ① 首页三份大 JSON：写文件成功后才允许删旧键。
        val jsonKeys = listOf("starred_repos", "my_repos", "recent_events")
        val jsonMoved = jsonKeys.associateWith { key ->
            val raw = legacy.getString(key, null)?.takeIf { it.isNotBlank() } ?: return@associateWith false
            PrefsJsonCache.writeForMigration(app, key, raw)
        }

        // ② 通知本地状态（自带迁移标记；已存在的目标键不覆盖）。
        NotifPrefs.ensureMigrated(app)
        val notifPrefs = NotifPrefs.get(app)
        val notifMoved = NotifPrefs.LEGACY_KEYS.all { notifPrefs.contains(it) || !legacy.contains(it) }

        // ③ owner 头像地址 → local_cache（不带时间戳，网络刷新会重写）。
        val cache = LocalPrefs.cache(app)
        val cacheEditor = cache.edit()
        legacy.all.forEach { (key, value) ->
            if (key.startsWith("avatar.repo.") && !cache.contains(key)) {
                (value as? String)?.let { cacheEditor.putString(key, it) }
            }
        }
        val cacheOk = cacheEditor.commit()
        val avatarMoved = cacheOk && legacy.all.keys
            .filter { it.startsWith("avatar.repo.") }
            .all { cache.contains(it) }

        // ④ 我的 reaction 登记 → local_state。
        val state = LocalPrefs.state(app)
        val reaction = legacy.getString("issue_my_reactions", null)
        val stateOk = reaction == null || state.contains("issue_my_reactions") ||
            state.edit().putString("issue_my_reactions", reaction).commit()
        val reactionMoved = stateOk && (reaction == null || state.contains("issue_my_reactions"))

        // ⑤ 设置键：AppPrefs 已经复制过（这里再取一次，确保标记已落盘）。
        val settings = AppPrefs.get(app)

        val editor = legacy.edit()
        legacy.all.keys.forEach { key ->
            val removable = when {
                !AppPrefs.shouldCleanLegacyKey(key) -> false
                key in jsonKeys -> jsonMoved[key] == true || PrefsJsonCache.fileFor(app, key).isFile
                key in NotifPrefs.LEGACY_KEYS -> notifMoved
                key.startsWith("avatar.repo.") -> avatarMoved
                key == "issue_my_reactions" -> reactionMoved
                else -> settings.contains(key)
            }
            if (removable) editor.remove(key)
        }
        val cleaned = editor.commit()
        if (!cleaned) {
            Logger.warn(LogCategory.LOCAL_TASK, "设置迁移", "旧 prefs 清理失败，下次启动重试（旧值仍在）")
        }
    }
}
