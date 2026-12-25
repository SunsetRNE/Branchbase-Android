package com.branchbase.ui.debug

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.branchbase.editor.EditorSelfCheck
import com.branchbase.theme.Primer
import com.branchbase.ui.profile.SubPageScaffold
import com.branchbase.ui.repository.DebugOnlyEditorSection
import com.branchbase.ui.settings.SettingsDivider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 高亮自检（versionCode 771，只在调试包里）：编辑器设置页「语法与补全」里多一行「高亮自检」。
 *
 * 点进去就在这台设备上把 24 个语种跑一遍：全部译文在设备的正则引擎（ICU）上编一遍、样本分词、逐行与 JVM 上
 * 录下来的摘要比对、量每行耗时。正式包里没有这个类，设置页那一行也就不存在。
 *
 * 文案直接写在这里（调试工具，不进正式包的字符串资源）。
 */
internal class HighlightSelfCheckSection : DebugOnlyEditorSection {

    @Composable
    override fun Row(onClick: () -> Unit) {
        Column(Modifier.fillMaxWidth()) {
            SettingsDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClick() }
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("高亮自检", fontSize = 15.sp, color = Primer.TextPrimary, modifier = Modifier.weight(1f))
                Text("仅调试包", fontSize = 13.sp, color = Primer.TextTertiary)
            }
        }
    }

    @Composable
    override fun Page(onBack: () -> Unit) {
        val context = LocalContext.current
        var runId by remember { mutableIntStateOf(0) }
        var running by remember { mutableStateOf(false) }
        var progress by remember { mutableStateOf("") }
        var report by remember { mutableStateOf<String?>(null) }
        var failure by remember { mutableStateOf<String?>(null) }

        // 设置页自己也拦返回键（回到文件页）；这一页后注册，优先级更高：先回到设置页
        BackHandler { onBack() }

        LaunchedEffect(runId) {
            running = true
            progress = ""
            report = null
            failure = null
            try {
                val text = withContext(Dispatchers.Default) {
                    EditorSelfCheck.run(
                        readAsset = { path -> context.assets.open(path).use { it.readBytes().toString(Charsets.UTF_8) } },
                        // 进度是在后台线程上回调的：写 Compose 状态要自己开一个可写快照
                        onProgress = { label -> Snapshot.withMutableSnapshot { progress = label } },
                    ).render()
                }
                report = text
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = "${e.javaClass.simpleName}: ${e.message}"
            } finally {
                running = false
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Primer.BackgroundPrimary)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            SubPageScaffold(
                title = "高亮自检",
                onBack = onBack,
                trailing = {
                    TextButton(onClick = { runId++ }, enabled = !running) { Text("重跑") }
                },
            ) { pv ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(pv)
                        .padding(horizontal = 12.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    when {
                        running -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("正在跑：$progress …", fontSize = 14.sp, color = Primer.TextSecondary)
                        }
                        failure != null -> Text("跑失败了：$failure", fontSize = 14.sp, color = Primer.TextPrimary)
                        report != null -> {
                            val text = report!!
                            TextButton(
                                onClick = {
                                    context.getSystemService(ClipboardManager::class.java)
                                        .setPrimaryClip(ClipData.newPlainText("高亮自检", text))
                                    Toast.makeText(context, "报告已复制", Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                            ) { Text("复制报告") }
                            SelectionContainer {
                                Text(text, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Primer.TextPrimary)
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}
