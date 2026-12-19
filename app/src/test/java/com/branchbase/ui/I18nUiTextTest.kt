package com.branchbase.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「界面文案必须跟语言走」的钉子（英文模式下翻译不完全的那一类 bug）。
 *
 * 背景（2026-09 真机，界面语言 = English）：设置页里 Theme / Language / Commit mode 的名字与说明
 * 都已经是英文，**只有下面这些还是中文**：
 *
 * | 位置 | 当时的写法 | 为什么切不过去 |
 * |---|---|---|
 * | 外观 → 主题三档 | `ThemeMode.SYSTEM("system", "跟随系统")` | 枚举不是 `@Composable`，写死的中文没有解析点 |
 * | 代码与提交 → 提交模式 | `CommitMode.SINGLE_FILE("单个文件", …)` | 同上；状态位 / 卡片标题 / 说明三处共用 |
 * | 通知 → 状态与说明 | `SystemNotificationState.label = "已开启"` | 同上（在 `get()` 里拼中文） |
 * | 代码与提交 → 本地仓库的按钮 | `DisabledNavRow(fixLabel = "去设置")` | **参数默认值**里的中文字面量 |
 * | 底部导航 | `NavDestination.Home("首页")` | 同上（枚举） |
 * | 危险确认卡标题 | `DangerConfirmCard(title = "二次确认 · 不可恢复")` | 参数默认值，且 8 个调用点全都不传 |
 * | 应用图标无障碍名 | `AppIcon(contentDescription = "应用图标")` | 参数默认值，且 4 个调用点全都不传 |
 *
 * 共同点：**都不在 `@Composable` 函数体里**，所以 `tools/i18n/extract.py` 一条也抽不到
 * （它只动组合体内的字面量），只能按 `docs/specs/i18n-migration.md` §5.1 路径 A′ 手工改：
 * 模型只带 `@StringRes`，解析留给调用方。
 *
 * 这个类钉两件事：
 * 1. **改过的文件不许退回中文**（`logLabel` 那类日志专用名除外 —— 日志按约定固定中文，见规范 §7）；
 * 2. **英文资源里不许出现中文**，且这一批新键在中英两边都存在、值不同（漏译 / 复制中文后忘改）。
 */
class I18nUiTextTest {

    private fun source(path: String) = File(path).readText()

    /**
     * 去掉 Kotlin 注释后的源码。
     *
     * 要钉的是**代码里**的中文，不是注释：这些文件的注释大量用中文解释「为什么」，
     * 而那正是留给后来者的信息。扫原文会让「把坑写下来」变成假红 ——
     * 假红比没有检查更坏（同 `SettingsSpecTest.stripComments` 的理由）。
     * 字符串字面量原样保留（`"http://…"` 里的 `//` 不是注释）。
     */
    private fun stripComments(src: String): String {
        val out = StringBuilder(src.length)
        var i = 0
        while (i < src.length) {
            val c = src[i]
            when {
                c == '/' && src.startsWith("//", i) -> while (i < src.length && src[i] != '\n') i++
                c == '/' && src.startsWith("/*", i) -> {
                    var depth = 1
                    i += 2
                    while (i < src.length && depth > 0) {
                        when {
                            src.startsWith("/*", i) -> { depth++; i += 2 }
                            src.startsWith("*/", i) -> { depth--; i += 2 }
                            else -> i++
                        }
                    }
                }
                c == '"' -> {
                    out.append(c); i++
                    while (i < src.length && src[i] != '"') {
                        if (src[i] == '\\') { out.append(src[i]); i++ }
                        if (i < src.length) { out.append(src[i]); i++ }
                    }
                    if (i < src.length) { out.append(src[i]); i++ }
                }
                else -> { out.append(c); i++ }
            }
        }
        return out.toString()
    }

    private val cjk = Regex("[\u4e00-\u9fff\u3400-\u4dbf]")

    /** 去注释后仍含中文的代码行（行号 + 原文），按 [allow] 过滤掉约定保留的行。 */
    private fun chineseCodeLines(path: String, allow: (String) -> Boolean = { false }): List<Pair<Int, String>> =
        stripComments(source(path)).lines().withIndex()
            .filter { (_, line) -> cjk.containsMatchIn(line) && !allow(line) }
            .map { (idx, line) -> (idx + 1) to line.trim() }

    /**
     * 这一批**已经改完**的界面文件：代码里不许再有中文。
     *
     * `logLabel = "…"` 是日志专用名（固定中文，见 i18n 规范 §7），是本清单唯一的例外。
     * 往清单里加文件 = 承诺「这个文件的用户可见文案已经全部资源化」，
     * 所以一个一个加，不要图省事整目录扫。
     */
    private val localizedFiles = listOf(
        // B4c2：主题层搬进 `:ui-kit`（B7c 起包名收敛到 `com.branchbase.uikit.theme`），路径跟着搬 ——
        // 承诺不变：这个文件里不许再有界面中文。
        "../ui-kit/src/main/java/com/branchbase/uikit/theme/Theme.kt",
        "src/main/java/com/branchbase/ui/theme/AppIcon.kt",
        "src/main/java/com/branchbase/ui/navigation/NavDestination.kt",
        "src/main/java/com/branchbase/ui/navigation/CountBadge.kt",
        "src/main/java/com/branchbase/ui/navigation/EdgeNavigationBar.kt",
        "src/main/java/com/branchbase/ui/navigation/GlassNavigationBar.kt",
        // 2026-12-06：底栏全局统一为悬浮形态 —— 实心悬浮栏与它的主界面薄包装。
        "src/main/java/com/branchbase/ui/navigation/FloatingBar.kt",
        "src/main/java/com/branchbase/ui/navigation/FloatingNavigationBar.kt",
        "src/main/java/com/branchbase/ui/navigation/TopLevelBack.kt",
        "src/main/java/com/branchbase/ui/notification/SystemNotificationPermission.kt",
        "src/main/java/com/branchbase/ui/decision/DecisionComponents.kt",
        "src/main/java/com/branchbase/ui/settings/SettingsRow.kt",
        "src/main/java/com/branchbase/ui/task/TaskDatabase.kt",
        "src/main/java/com/branchbase/ui/repository/RepoRelation.kt",
        // 482：Git 侧栏宿主 / 推送链路 / A 链路运行器（用户可见文案全部走资源；日志串是固定中文，不在这份清单里）
        "src/main/java/com/branchbase/ui/repository/GitRailContribution.kt",
        // 556：根层覆盖物（提示条 + 弹窗）从贡献声明里拆出来单独一个文件。
        "src/main/java/com/branchbase/ui/repository/GitRailOverlays.kt",
        "src/main/java/com/branchbase/ui/repository/GitRailHost.kt",
        "src/main/java/com/branchbase/ui/repository/GitRailPushFlow.kt",
        "src/main/java/com/branchbase/ui/repository/LocalRepoPushPull.kt",
        // 登录链路（2026-11-24）：介绍页的步骤 / 权限说明此前写死中文，英文界面整页是中文。
        // 现在全部走 @StringRes（AuthFlowStep.titleRes / descRes + keyScopeCopyRes），
        // 加进清单 = 承诺这个文件不再出现界面中文。
        "src/main/java/com/branchbase/ui/auth/LoginScreens.kt",
        // 登录引导重构（2026-12-05）：共享组件 / 欢迎页 / 品牌时刻 / 权限判定 / 两个权限页。
        "src/main/java/com/branchbase/ui/auth/LoginComponents.kt",
        "src/main/java/com/branchbase/ui/auth/WelcomeScreen.kt",
        "src/main/java/com/branchbase/ui/auth/BrandMoment.kt",
        "src/main/java/com/branchbase/ui/auth/ScopeCheck.kt",
        "src/main/java/com/branchbase/ui/auth/ScopeScreens.kt",
        // 481 / 侧边工作栏：这四个文件里没有界面中文（文案全部走资源或经 key 映射）。
        // `SideRailHost.kt` **不在**这份清单里 —— 它带固定中文的
        // 日志（tag 与日志正文按约定固定中文，见规范 §7），登记进来要先放宽 `logLabel` 那个例外。
        "../translate/src/main/java/com/branchbase/translate/rail/TranslateRailHost.kt",
        "src/main/java/com/branchbase/ui/translate/TranslateRailStrings.kt",
        "src/main/java/com/branchbase/ui/rail/FloatingBarReservedRuntime.kt",
        "src/main/java/com/branchbase/ui/rail/SideRailDock.kt",
    )

    @Test
    fun `已资源化的界面文件里没有中文`() {
        val logName = { line: String -> line.contains("logLabel") }
        localizedFiles.forEach { path ->
            val hits = chineseCodeLines(path, logName)
            assertTrue(
                "$path 里还有中文（界面切英文后这几行不跟着变）：" +
                    hits.joinToString { "第 ${it.first} 行 ${it.second}" } +
                    "。改法见 docs/specs/i18n-migration.md §5.1 路径 A′：模型只带 @StringRes，解析放调用方",
                hits.isEmpty(),
            )
        }
    }

    @Test
    fun `提交模式的三档名字与说明都是资源`() {
        val path = "src/main/java/com/branchbase/ui/profile/SubPageScreens.kt"
        // 整条判据都在**去注释后**的源码上取：`stripComments` 不保留块注释里的换行，
        // 所以它的行号比原文少（上方每多一段多行 KDoc 就错位几行）—— 拿它的行号去比对原文的行，
        // 改一次注释就会假红（2.2.1 / 594 踩过：设置页多一段 KDoc，logLabel 那一行被算到 SINGLE_FILE 头上）。
        val page = stripComments(source(path))
        val at = page.indexOf("internal enum class CommitMode(")
        assertTrue("找不到 CommitMode 定义", at >= 0)
        val block = page.substring(at).substringBefore("\n}")
        listOf("labelRes: Int", "titleRes: Int", "descRes: Int", "logLabel: String").forEach {
            assertTrue("CommitMode 缺少 $it", block.contains(it))
        }
        // 三个界面字段都是资源 ID 之后，枚举里只剩 logLabel 允许是中文：
        // 每档恰好一行中文（logLabel 那个字面量），且四个界面字段全是 R.string。
        val cjkLines = block.lines().filter { cjk.containsMatchIn(it) }
        assertEquals(
            "CommitMode 里含中文的代码行应只有三档的 logLabel 各一行（界面字段写死中文会多出来）：" +
                cjkLines.joinToString { it.trim() },
            3,
            cjkLines.size,
        )
        cjkLines.forEach {
            assertTrue("含中文的行不是 logLabel 字面量：${it.trim()}", Regex("""^\s*"[^"]*",?\s*$""").containsMatchIn(it))
        }
        val entries = Regex("""(SINGLE_FILE|MULTI_FILE|LOCAL_REPO)\(([^)]*)\)""").findAll(block).toList()
        assertEquals("CommitMode 应有三档", 3, entries.size)
        entries.forEach { m ->
            val args = m.groupValues[2].split(",").map { it.trim() }.filter { it.isNotEmpty() }
            assertEquals("${m.groupValues[1]} 应有 5 个参数（4 个资源 + logLabel）", 5, args.size)
            args.take(4).forEach {
                assertTrue("${m.groupValues[1]} 的界面字段不是资源（界面切英文后仍是中文）：$it", it.startsWith("R.string."))
            }
        }
    }

    @Test
    fun `英文资源里没有中文`() {
        val path = "src/main/res/values-en/strings.xml"
        // 去 XML 注释：这份文件的**头部注释与条目注释**是中文写的（给人看的说明），
        // 要钉的是「条目值」不许是中文
        val values = source(path).replace(Regex("<!--[\\s\\S]*?-->"), "")
        val hits = values.lines().withIndex().filter { (_, line) -> cjk.containsMatchIn(line) }
        assertTrue(
            "values-en/strings.xml 里出现了中文（漏译，或复制中文后忘了改）：" +
                hits.joinToString { "第 ${it.index + 1} 行" },
            hits.isEmpty(),
        )
    }

    @Test
    fun `这一批新键在中英两边都存在且值不同`() {
        val zh = source("src/main/res/values/strings.xml")
        val en = source("src/main/res/values-en/strings.xml")

        fun value(xml: String, name: String): String? =
            Regex("""<string name="$name"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
                .find(xml)?.groupValues?.get(1)

        listOf(
            "theme_mode_system", "theme_mode_light", "theme_mode_dark",
            "commit_mode_single_file_label", "commit_mode_single_file_title", "commit_mode_single_file_desc",
            "commit_mode_multi_file_label", "commit_mode_local_repo_label",
            "state_notifications_on", "state_notifications_off_short",
            "note_notifications_on", "note_notifications_need_grant", "note_notifications_blocked",
            "action_open_settings", "nav_home", "nav_messages",
            "account_status_ok", "account_status_token_invalid", "auth_kind_oauth",
            "release_variant_release", "confirm_default_title", "label_app_icon",
            "action_discard",
            // M6（versionCode 513）起消息页独占的键搬进了 `:messages` 的 res（hint_discard_hidden 等），不再钉 :app 的两份；
            // 模块那一份由 `:messages` 的 NotifOwnedTextTest 钉。
            // 2026-11-24 这一批：星标 / 关注 / 复刻的写入失败提示（RepoActions 直接解析）
            "error_web_no_response", "error_write_failed", "error_fork_no_response",
            "watch_error_custom_needs_web_login", "watch_error_limit_exceeded", "watch_error_forbidden",
            // B6c（versionCode 459）起搜索页排序 / 高级筛选的显示名与 `search_repo_meta` 是模块的
            // 独占键（字符串搬进 :feature-browse 的 res），不再钉 :app 的两份。
            // 星标者 / 关注者 / 复刻列表的四类失败
            "label_fork_list", "error_people_list_restricted",
            "error_repo_not_found_or_forbidden", "error_rate_limited",
            "error_people_list_load_failed",
            // PR 行为流程与仓库设置页的纯判据（模型只带 LocalizedText）
            "hint_no_changes", "error_branch_name_empty", "error_branch_name_has_space",
            "error_branch_name_exists", "error_commit_message_required",
            "merge_state_unchecked", "merge_state_merged", "merge_state_unknown",
            // 「为已有分支开 PR」的准入判据（697）
            "error_pr_flow_pick_head", "error_pr_title_required", "error_pr_flow_branch_no_commits",
            // 向导提交成功后清草稿：草稿已清掉后换分支名的拦截原因（698）
            "error_drafts_already_committed",
            // 同步 / 回退决策页：选项被拦下的原因与失败文案
            "undo_blocked_initial", "undo_blocked_initial_and_no_ref", "undo_blocked_initial_only",
            "undo_blocked_no_remote_ref", "discard_blocked_no_remote_ref",
            "merge_blocked_merging", "merge_blocked_dirty", "merge_blocked_shallow",
            "error_action_failed", "error_action_failed_reason",
            "revert_title_status_unknown", "revert_title_no_upstream", "revert_title_pushed",
            // 关于页构建校验横幅：五态各一句胶囊 + 一句依据，指纹读不到时也有资源
            "verify_chip_checking", "verify_detail_checking",
            "verify_chip_local_build", "verify_detail_local_build",
            "verify_chip_unavailable", "verify_detail_unavailable",
            "verify_chip_matched", "verify_detail_matched",
            "verify_chip_mismatched", "verify_detail_mismatched",
            "verify_fingerprint_unreadable",
            // 本地仓库摘要 / 分支对比状态 / 本地分支同步状态（三个纯函数标签映射）
            "local_repo_summary_missing", "local_repo_summary_diverged",
            "local_repo_summary_ahead", "local_repo_summary_behind",
            "local_repo_summary_dirty", "local_repo_summary_synced",
            "compare_status_added", "compare_status_removed", "compare_status_renamed",
            "compare_status_modified", "compare_status_changed",
            "sync_state_synced", "sync_state_ahead", "sync_state_behind",
            "sync_state_diverged", "sync_state_untracked",
            // 搜索失败的可行动提示（纯函数返回 LocalizedText；仍是共享键，由壳映射）
            "search_error_rate_limited", "search_error_cap_reached", "search_error_validation",
            "search_error_unauthorized", "search_error_no_response", "search_error_raw",
            // B6c 起结果计数两条与「加载更多」进度是模块的独占键，不再钉 :app 的两份。
            // 沉浸式翻译缓存行的熔断说明（「测试响应」不再出译文，原 test_* 结论键已删除）
            "translate_status_auth_failed", "translate_status_quota_blocked", "translate_status_paused",
            "translate_probe_response", "translate_probe_ok", "translate_model_current",
            // 日志导出失败提示（report.md 正文按约定保持中文，不在此列）
            "log_export_empty", "log_export_cache_location",
            "log_export_io_failed", "log_export_io_unknown", "log_export_failed",
            // 关注设置抽屉 / 复刻对话框（此前写死英文，中文界面下显示英文）
            "watch_sheet_title", "fork_sheet_title", "fork_sheet_owner",
            "fork_sheet_name", "fork_sheet_default_only", "fork_sheet_create",
            // 提交模式页：头部状态徽标 + 内容抽屉（原页首说明搬入并扩写）
            "commit_mode_badge_unset", "commit_mode_badge_a11y",
            "commit_mode_drawer_title", "commit_mode_drawer_current",
            "commit_mode_drawer_body_single_file", "commit_mode_drawer_body_multi_file",
            "commit_mode_drawer_body_local_repo", "commit_mode_drawer_footnote",
            // 引擎错误的稳定码文案（`core/EngineError.kt`；detail 原文只进日志、不上屏）
            "engine_error_unavailable", "engine_error_network",
            "engine_error_http_401", "engine_error_http_403", "engine_error_http_404",
            "engine_error_http_409", "engine_error_http_422", "engine_error_http_429",
            "engine_error_http_server", "engine_error_http",
            // git 层稳定码（1.4.20：只给「用户能据此行动」的情况配码）
            "engine_error_nff", "engine_error_auth_failed", "engine_error_locked",
            "engine_error_not_git_repo", "engine_error_repo_open_failed",
            "engine_error_clone_target_not_empty", "engine_error_dirty_worktree",
            "engine_error_checkout_blocked", "engine_error_branch_exists",
            "engine_error_branch_not_found", "engine_error_current_branch",
            "engine_error_merge_in_progress", "engine_error_no_merge_in_progress",
            "engine_error_conflicts_remain", "engine_error_no_parent_commit",
            "engine_error_remote_ref_missing", "engine_error_shallow_clone",
            "engine_error_no_common_ancestor", "engine_error_not_in_conflict",
            // git 内部失败的原因码（§15：不归通用码）+ revert 失败带原因
            "engine_error_signature_missing", "engine_error_unmerged_index",
            "engine_error_remote_missing", "engine_error_empty_repo",
            "engine_error_repo_write_failed", "engine_error_repo_corrupt",
            "engine_error_cancelled", "error_revert_failed_reason",
            // auth 层的两种「非本 App 能修」的失败
            "engine_error_auth_github", "engine_error_auth_refresh",
            // 仓库打不开的解释（404 歧义 / 403 权限与限流 / 令牌 scope 判读）
            "repo_access_hint_404", "repo_access_hint_403",
            "repo_scope_has_repo", "repo_scope_missing_repo",
        ).forEach { key ->
            val z = value(zh, key)
            val e = value(en, key)
            assertTrue("$key 在 values/ 里不存在", z != null)
            assertTrue("$key 在 values-en/ 里不存在 —— 英文界面会回落成中文", e != null)
            assertFalse("$key 的中英值相同，八成是漏译", z == e)
        }
    }

    /**
     * 这一批新增的 `<plurals>`：中英都存在、英文必须有 `one` + `other` 两个形态。
     *
     * 中文只有 `other`，所以「英文漏了 one」在中文下完全看不出来 ——
     * 界面切英文时 `1 commits` 这种错法不会崩，只会一直错下去。
     */
    @Test
    fun `这一批新复数在中英两边都存在且有英文单数形`() {
        val zh = source("src/main/res/values/strings.xml")
        val en = source("src/main/res/values-en/strings.xml")

        fun forms(xml: String, name: String): Map<String, String> =
            Regex("""<plurals name="$name">([\s\S]*?)</plurals>""")
                .find(xml)?.groupValues?.get(1)
                ?.let { block ->
                    Regex("""<item quantity="(\w+)">(.*?)</item>""", RegexOption.DOT_MATCHES_ALL)
                        .findAll(block)
                        .associate { it.groupValues[1] to it.groupValues[2] }
                }.orEmpty()

        pluralsForThisBatch().forEach { name ->
            val z = forms(zh, name)
            val e = forms(en, name)
            assertTrue("$name 在 values/ 里不存在", z.isNotEmpty())
            assertTrue("$name 的中文缺少 other 形态（Android 强制要求）", z.containsKey("other"))
            assertTrue("$name 在 values-en/ 里不存在", e.isNotEmpty())
            assertTrue("$name 的英文缺少 one 形态（会写出 1 commits）", e.containsKey("one"))
            assertTrue("$name 的英文缺少 other 形态", e.containsKey("other"))
            assertFalse("$name 的中英值相同，八成是漏译", z["other"] == e["other"])
        }
    }

    private fun pluralsForThisBatch() = listOf(
        "merge_ahead_commits",
        "stat_stars", "stat_forks", "stat_commits", "stat_contributors",
    )
}
