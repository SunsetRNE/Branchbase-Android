package com.branchbase.translate

import android.content.Context
import androidx.compose.runtime.Composable
import com.branchbase.translate.onnx.ModelStore
import com.branchbase.translate.onnx.OnnxBackend
import com.branchbase.translate.onnx.OnnxTranslateEngine
import java.io.File

/**
 * `onnx` edition 的**端侧后端**（B3 第二刀；规格 `docs/specs/local-translation-editions-design.md` §4.1 / §4.5）。
 *
 * 标准版的同名函数（`app/src/standard/`）返回空表 —— 少了这个文件编译不过，标准版也就不会渲染出
 * 一行点了没反应的后端（能力缺席不留痕，`docs/specs/modules-design.md` §0 第 5 / 6 条）。
 *
 * 壳只认 `:translate` 的 [TranslateBackend]：`:translate-onnx` 的类型只出现在这个 flavor 源集里，
 * 主源集不 import 它的任何东西。
 */
fun localTranslateBackends(context: Context): List<TranslateBackend> {
    val app = context.applicationContext
    // 模型不进 APK：运行时从本仓库 GitHub Releases 的独立 tag 下载（D9 / D10）。
    val store = ModelStore(File(app.filesDir, "translate/models/onnx"), MANIFEST_URL)
    val backend = OnnxBackend(store)
    val engine = backend.engine as OnnxTranslateEngine
    return listOf(
        object : TranslateBackend by backend {
            // 选中后的展开块：模型管理（状态 + 下载 / 取消 / 删除）。模块不建 `res`、不碰 `R`，
            // 所以这个槽由壳在这里给。
            override val configBlock: (@Composable () -> Unit)? = { OnnxModelPanel(store, engine) }
        },
    )
}

/**
 * 模型清单地址（D10：托管在本仓库 GitHub Releases 的独立 tag，不标 latest；首版只有主地址）。
 *
 * 权重与清单**尚未发布**（导出要 torch + optimum，见规格 §5.3）—— 在那之前下载会失败并如实显示原因，
 * 注册表里两条 `onnxRelease` / `onnxDebug` 的 `publish` 也保持全 false。
 */
private const val MANIFEST_URL =
    "https://github.com/SunsetRNE/Branchbase-Android/releases/download/models-onnx-v1/models.json"
