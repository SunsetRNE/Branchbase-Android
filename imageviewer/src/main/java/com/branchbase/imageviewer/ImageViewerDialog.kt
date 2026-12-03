package com.branchbase.imageviewer

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 全屏图片查看器：双指缩放 / 双击放大 / 拖动平移 / 下拉关闭。
 *
 * ## 为什么是 Dialog 而不是页面
 * 它由正文页（WebView）里的图片点击触发，而 WebView 宿主可能嵌在列表 item 里 ——
 * 走导航栈要宿主页面参与（4 个正文页都得加状态），走 `Dialog` 则「谁点谁弹」，
 * 正文渲染器自己就能兜住。
 *
 * ## 鉴权
 * 私有仓库的图片需要 Token：由调用方按域名决定要不要带（[headers]）。
 * 模块既不认识 GitHub、也不自己拼任何凭据。
 *
 * ## 文案
 * 加载失败只显示模块自己的两条文案（`imageviewer_load_failed` / `imageviewer_tap_to_retry`），
 * 不把 `UnknownHostException: Unable to resolve host …` 这类英文异常抛给用户。
 * 文案住在模块自己的 `strings.xml`（带 `imageviewer_` 前缀，理由见那里的注释）。
 */
@Composable
fun ImageViewerDialog(
    url: String,
    title: String? = null,
    headers: Map<String, String> = emptyMap(),
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current

    Dialog(
        onDismissRequest = onDismissRequest,
        // 占满整窗；点图外不关闭（用户是在看细节，误触关闭很恼人）。
        // 不额外加 statusBars/navigationBars padding：Dialog 窗口默认的 decor 已经让内容避开系统栏，
        // 再补一次会白多出一条状态栏高度的空隙。
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        // 手势状态放进持有对象：pointerInput 的 lambda 只在 key 变化时重建，
        // 直接捕获局部变量会一直读到「创建那一刻」的旧值（缩放会越缩越怪）。
        val viewer = remember(url) { ViewerState() }
        val context2 = context
        val scope = rememberCoroutineScope()

        val dismissProgress = ImageViewerMath.dismissProgress(
            viewer.dragY,
            viewer.container.height.toFloat(),
        )

        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 1f - dismissProgress * 0.75f)),
        ) {
            Column(Modifier.fillMaxSize()) {
                ViewerTopBar(
                    title = title,
                    onOpenInBrowser = { openInBrowser(context2, url) },
                    onClose = onDismissRequest,
                )

                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .onSizeChanged { viewer.container = it }
                        // 双击：以点击点为锚在 1x / 2.5x 之间切换
                        .pointerInput(url) {
                            detectTapGestures(
                                onDoubleTap = { position ->
                                    val target = ImageViewerMath.doubleTapTarget(viewer.scale)
                                    val factor = if (viewer.scale <= 0f) 1f else target / viewer.scale
                                    // 缩放原点是容器中心：以点击点为锚，内容不在指下漂移
                                    val (x, y) = ImageViewerMath.zoomOffset(
                                        offsetX = viewer.offset.x,
                                        offsetY = viewer.offset.y,
                                        panX = 0f,
                                        panY = 0f,
                                        centroidX = position.x,
                                        centroidY = position.y,
                                        containerWidth = viewer.container.width.toFloat(),
                                        containerHeight = viewer.container.height.toFloat(),
                                        factor = factor,
                                    )
                                    viewer.offset = viewer.clamp(Offset(x, y), target)
                                    viewer.scale = target
                                    viewer.dragY = 0f
                                },
                            )
                        }
                        // 捏合 + 拖动（未放大时的下拉 = 关闭手势）
                        .pointerInput(url) {
                            detectTransformGestures { centroid, pan, zoom, _ ->
                                viewer.cancelDragReset()
                                if (zoom == 1f && ImageViewerMath.isAtUnitScale(viewer.scale)) {
                                    viewer.dragY = (viewer.dragY + pan.y).coerceAtLeast(0f)
                                    if (ImageViewerMath.shouldDismissByDrag(
                                            viewer.dragY,
                                            viewer.scale,
                                            viewer.container.height.toFloat(),
                                        )
                                    ) {
                                        onDismissRequest()
                                        return@detectTransformGestures
                                    }
                                }
                                val nextScale = ImageViewerMath.clampScale(viewer.scale * zoom)
                                val factor = if (viewer.scale <= 0f) 1f else nextScale / viewer.scale
                                // 以捏合中心为锚点（缩放原点是容器中心，见 ImageViewerMath.zoomOffset）
                                val (x, y) = ImageViewerMath.zoomOffset(
                                    offsetX = viewer.offset.x,
                                    offsetY = viewer.offset.y,
                                    panX = pan.x,
                                    panY = pan.y,
                                    centroidX = centroid.x,
                                    centroidY = centroid.y,
                                    containerWidth = viewer.container.width.toFloat(),
                                    containerHeight = viewer.container.height.toFloat(),
                                    factor = factor,
                                )
                                viewer.scale = nextScale
                                viewer.offset = viewer.clamp(Offset(x, y), nextScale)
                            }
                        }
                        // 手势结束：下拉没到阈值就弹回 0（旧实现把 dragY 停在半路，
                        // 图片永远歪着、背景也一直半透明）
                        .pointerInput(url) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                viewer.cancelDragReset()
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.changes.none { it.pressed }) break
                                }
                                val threshold = ImageViewerMath.DISMISS_DRAG_RATIO * viewer.container.height
                                if (viewer.dragY > 0f && viewer.dragY < threshold) {
                                    viewer.dragReset = scope.launch {
                                        animate(viewer.dragY, 0f, animationSpec = tween(160)) { value, _ ->
                                            viewer.dragY = value
                                        }
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // attempt 变化 = 用户点了重试：换 key 重建 painter，强制重新请求
                    key(viewer.attempt) {
                        AsyncImage(
                            model = ImageRequest.Builder(context2)
                                .data(url)
                                .apply { headers.forEach { (name, value) -> addHeader(name, value) } }
                                .crossfade(true)
                                .build(),
                            contentDescription = title ?: stringResource(R.string.imageviewer_image),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = viewer.scale
                                    scaleY = viewer.scale
                                    translationX = viewer.offset.x
                                    // 未放大时图片跟着手指走一半，给「松手就关」的反馈
                                    translationY = viewer.offset.y + viewer.dragY * 0.5f
                                },
                            onState = { state -> viewer.onImageState(state) },
                        )
                    }
                    viewer.state?.let { state -> ViewerOverlay(state, onRetry = { viewer.attempt++ }) }
                }

                Text(
                    stringResource(R.string.imageviewer_hint),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 11.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                )
            }
        }
    }
}

/** 查看器的可变状态（手势状态 + 图片状态 + 容器/图片尺寸）。 */
private class ViewerState {
    var scale by mutableFloatStateOf(ImageViewerMath.MIN_SCALE)
    var offset by mutableStateOf(Offset.Zero)
    var dragY by mutableFloatStateOf(0f)
    var container by mutableStateOf(IntSize.Zero)
    var fitted by mutableStateOf(Size.Zero)
    var attempt by mutableIntStateOf(0)
    var state by mutableStateOf<AsyncImagePainter.State?>(null)

    /** 松手回弹的协程；新手势开始 / 动画结束时取消，避免两个写入源抢同一个 dragY。 */
    var dragReset: Job? = null

    fun cancelDragReset() {
        dragReset?.cancel()
        dragReset = null
    }

    fun maxOverflowX(scale: Float = this.scale): Float =
        ImageViewerMath.maxOverflow(container.width.toFloat(), fitted.width, scale)

    fun maxOverflowY(scale: Float = this.scale): Float =
        ImageViewerMath.maxOverflow(container.height.toFloat(), fitted.height, scale)

    fun clamp(offset: Offset, scale: Float = this.scale): Offset = Offset(
        ImageViewerMath.clampTranslation(offset.x, maxOverflowX(scale)),
        ImageViewerMath.clampTranslation(offset.y, maxOverflowY(scale)),
    )

    fun onImageState(next: AsyncImagePainter.State) {
        state = next
        if (next is AsyncImagePainter.State.Success) {
            val drawable = next.result.drawable
            val (w, h) = ImageViewerMath.fitSize(
                imageWidth = drawable.intrinsicWidth.toFloat(),
                imageHeight = drawable.intrinsicHeight.toFloat(),
                containerWidth = container.width.toFloat(),
                containerHeight = container.height.toFloat(),
            )
            fitted = Size(w, h)
        }
    }
}

/** 顶栏：标题 + 用浏览器打开 + 关闭。 */
@Composable
private fun ViewerTopBar(title: String?, onOpenInBrowser: () -> Unit, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.imageviewer_image),
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(R.string.imageviewer_open_in_browser),
            color = Color(0xFF8AB4F8),
            fontSize = 12.5.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable { onOpenInBrowser() }
                .padding(horizontal = 6.dp, vertical = 4.dp),
        )
        Spacer(Modifier.width(10.dp))
        Icon(
            ImageViewerCloseIcon,
            contentDescription = stringResource(R.string.imageviewer_close),
            tint = Color.White,
            modifier = Modifier.size(22.dp).clickable { onClose() },
        )
    }
}

/**
 * 加载中 / 失败遮罩。
 *
 * 失败后整块可点重试：移动端网络抖动很常见，「请检查网络 + 只能关闭」是很糟的体验。
 * 只给中文结论，技术细节（异常类型 / 主机名）不进用户视野。
 */
@Composable
private fun ViewerOverlay(state: AsyncImagePainter.State, onRetry: () -> Unit) {
    val failed = state is AsyncImagePainter.State.Error
    val loading = state is AsyncImagePainter.State.Loading
    if (!failed && !loading) return

    Box(
        Modifier
            .fillMaxSize()
            .then(if (failed) Modifier.clickable { onRetry() } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (failed) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.imageviewer_load_failed), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.size(6.dp))
                Text(stringResource(R.string.imageviewer_tap_to_retry), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
            }
        } else {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
        }
    }
}

/** 「用浏览器打开」：模块不引 :app / :downloader 的任何东西，直接用系统 Intent。 */
private fun openInBrowser(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
