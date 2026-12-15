package com.branchbase.ui.update

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.R
import com.branchbase.theme.Primer
import com.branchbase.theme.TintRole
import com.branchbase.ui.auth.LoginEntryCard
import com.branchbase.uikit.icons.BranchbaseIcons
import java.time.Instant

/**
 * 追更引导页（规格 `docs/specs/update-feed-design.md` §5.5）：登录后、第一次进主界面之前问一次。
 *
 * 两张入口卡，「点哪张就是哪张」—— 与提交模式引导同一套 [LoginEntryCard]，不预勾任何东西。
 * 落盘由门来做（`update_follow` + `update_follow_asked`），这一页只管画。
 */
@Composable
fun UpdateGuideScreen(onFollow: () -> Unit, onLater: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Primer.BackgroundPrimary)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(48.dp))
        Text(
            stringResource(R.string.title_update_guide),
            modifier = Modifier.fillMaxWidth(),
            fontSize = 22.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.Bold,
            color = Primer.TextPrimary,
            textAlign = TextAlign.Center,
            style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.note_update_guide),
            modifier = Modifier.fillMaxWidth(),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = Primer.TextTertiary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LoginEntryCard(
                role = TintRole.ACCENT,
                icon = BranchbaseIcons.Filled.NewReleases,
                title = stringResource(R.string.label_update_guide_follow),
                subtitle = stringResource(R.string.note_update_guide_follow),
                onClick = onFollow,
            )
            LoginEntryCard(
                role = TintRole.NEUTRAL,
                icon = BranchbaseIcons.Filled.Schedule,
                title = stringResource(R.string.label_update_guide_later),
                subtitle = stringResource(R.string.note_update_guide_later),
                onClick = onLater,
            )
        }
    }
}

/** 追更引导上线的时间（北京时间 2026-12-16 零点）。 */
private val UPDATE_GUIDE_SHIPPED_AT: Long = Instant.parse("2026-12-15T16:00:00Z").toEpochMilli()

/**
 * 这个包装得比追更引导上线早 = 老用户：更新到带引导的版本时不补问（O1）。
 *
 * 不能拿「品牌时刻播过」当判据：品牌时刻在首次安装的第一次启动就播完了，新用户登录时它已经是真
 * （规格 §5.5 原来写的就是它，落地时改掉）。
 */
internal fun installedBeforeUpdateGuide(context: Context): Boolean = runCatching {
    @Suppress("DEPRECATION")
    context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime < UPDATE_GUIDE_SHIPPED_AT
}.getOrDefault(false)
