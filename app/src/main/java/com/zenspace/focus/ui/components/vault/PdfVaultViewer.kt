package com.zenspace.focus.ui.components.vault

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposeColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenspace.focus.domain.model.VaultProgress
import com.zenspace.focus.domain.model.VaultResourceItem
import com.zenspace.focus.ui.theme.ZenTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 线程安全的 PdfRenderer 封装：
 * 通过互斥锁串行化 openPage 渲染与 close 释放，避免退出阅读器时与后台 IO 渲染线程竞争崩溃。
 */
private class SafePdfRenderer(
    private val pfd: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
) {
    private val lock = Any()

    @Volatile
    private var closed = false

    val pageCount: Int = renderer.pageCount

    fun renderPage(pageIndex: Int, targetWidth: Int): Bitmap? = synchronized(lock) {
        if (closed || pageIndex !in 0 until pageCount) return null
        runCatching {
            renderer.openPage(pageIndex).use { page ->
                val safeWidth = targetWidth.coerceIn(720, 1440)
                val targetHeight = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * safeWidth)
                    .roundToInt()
                    .coerceIn(200, 2880)
                val bmp = Bitmap.createBitmap(safeWidth, targetHeight, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(android.graphics.Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bmp
            }
        }.getOrNull()
    }

    fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            runCatching { renderer.close() }
            runCatching { pfd.close() }
        }
    }
}

private fun clampPdfOffset(raw: Offset, scale: Float, viewport: IntSize): Offset {
    if (scale <= 1.01f || viewport.width <= 0 || viewport.height <= 0) return Offset.Zero
    val maxX = ((scale - 1f) * viewport.width) / 2f
    val maxY = ((scale - 1f) * viewport.height) / 2f
    return Offset(
        x = raw.x.coerceIn(-maxX, maxX),
        y = raw.y.coerceIn(-maxY, maxY),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfVaultViewer(
    item: VaultResourceItem,
    initialProgress: VaultProgress,
    keepScreenOn: Boolean = true,
    onUpdateProgress: (VaultProgress) -> Unit,
    onOpenQuickNote: (() -> Unit)? = null,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val colors = ZenTheme.colors
    val isDark = ZenTheme.isDark

    val latestProgress by rememberUpdatedState(initialProgress)
    val latestOnUpdateProgress by rememberUpdatedState(onUpdateProgress)

    val renderTargetWidth = remember(context) {
        val screenPx = context.resources.displayMetrics.widthPixels.coerceAtLeast(720)
        min(1440, (screenPx * 1.35f).roundToInt())
    }

    var safeRenderer by remember(item.uriString) { mutableStateOf<SafePdfRenderer?>(null) }
    var pageCount by remember(item.uriString) { mutableIntStateOf(0) }
    var currentPage by remember(item.uriString) { mutableIntStateOf(initialProgress.pdfPage.coerceAtLeast(0)) }
    var bitmap by remember(item.uriString) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(item.uriString) { mutableStateOf(true) }
    var errorMsg by remember(item.uriString) { mutableStateOf<String?>(null) }
    var eyeCareInvert by remember { mutableStateOf(isDark) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var showChaptersSheet by remember { mutableStateOf(false) }
    var outlines by remember(item.uriString) { mutableStateOf<List<PdfOutlineItem>>(emptyList()) }
    var outlinesLoaded by remember(item.uriString) { mutableStateOf(false) }

    // 3 页窗口缓存（上一页 / 当前页 / 下一页），既实现瞬间翻页又严格限制内存占用
    val pageCache = remember(item.uriString) { LinkedHashMap<Int, Bitmap>() }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember(currentPage) { mutableFloatStateOf(1f) }
    var offset by remember(currentPage) { mutableStateOf(Offset.Zero) }
    var swipeDragX by remember(currentPage) { mutableFloatStateOf(0f) }

    // 阅读时可选保持屏幕常亮
    DisposableEffect(activity, keepScreenOn) {
        val window = activity?.window
        if (keepScreenOn && window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (keepScreenOn && window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    // 在 IO 线程打开 PDF 文件描述符与渲染器，避免打开大 PDF 阻塞主线程
    LaunchedEffect(item.uriString) {
        loading = true
        errorMsg = null
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = context.contentResolver.openFileDescriptor(item.uri, "r")
                    ?: error("无法读取该 PDF 文件")
                val renderer = try {
                    PdfRenderer(pfd)
                } catch (e: Throwable) {
                    runCatching { pfd.close() }
                    throw e
                }
                SafePdfRenderer(pfd, renderer)
            }
        }
        opened.onSuccess { holder ->
            if (!isActive) {
                withContext(Dispatchers.IO) { holder.close() }
                return@LaunchedEffect
            }
            safeRenderer = holder
            pageCount = holder.pageCount
            if (currentPage >= holder.pageCount && holder.pageCount > 0) {
                currentPage = holder.pageCount - 1
            }
            if (holder.pageCount <= 0) {
                errorMsg = "该 PDF 文件为空"
                loading = false
            }
        }.onFailure {
            errorMsg = "无法打开 PDF 文件：${it.localizedMessage ?: "权限或格式异常"}"
            loading = false
        }
    }

    DisposableEffect(item.uriString) {
        onDispose {
            val holder = safeRenderer
            safeRenderer = null
            pageCache.clear()
            bitmap = null
            if (holder != null) {
                CoroutineScope(Dispatchers.IO).launch { holder.close() }
            }
        }
    }

    // 后台流式解析 PDF 内置目录（书签），不阻塞首屏渲染
    LaunchedEffect(item.uriString, pageCount) {
        if (pageCount <= 0) return@LaunchedEffect
        val parsed = withContext(Dispatchers.IO) {
            PdfOutlineParser.extractOutlines(context, item.uri, pageCount)
        }
        outlines = parsed
        outlinesLoaded = true
    }

    // 当前页渲染 + 相邻 ±1 页后台预渲染
    LaunchedEffect(safeRenderer, currentPage, pageCount) {
        val holder = safeRenderer ?: return@LaunchedEffect
        if (pageCount <= 0) {
            loading = false
            return@LaunchedEffect
        }
        val safePage = currentPage.coerceIn(0, pageCount - 1)

        // 先命中的缓存页直接零延迟上屏
        val cached = pageCache[safePage]
        if (cached != null) {
            errorMsg = null
            bitmap = cached
            loading = false
            latestOnUpdateProgress(latestProgress.copy(pdfPage = safePage))
        } else {
            loading = true
            val rendered = withContext(Dispatchers.IO) {
                holder.renderPage(safePage, renderTargetWidth)
            }
            if (rendered != null) {
                errorMsg = null
                pageCache[safePage] = rendered
                bitmap = rendered
                loading = false
                latestOnUpdateProgress(latestProgress.copy(pdfPage = safePage))
            } else {
                loading = false
                errorMsg = "第 ${safePage + 1} 页渲染失败"
                return@LaunchedEffect
            }
        }

        // 清理窗口外缓存，严格控制在 ±1 页以内
        val staleKeys = pageCache.keys.filter { abs(it - safePage) > 1 }
        staleKeys.forEach { pageCache.remove(it) }

        // 后台静默预渲染下一页与上一页
        val preloadTargets = listOf(safePage + 1, safePage - 1).filter {
            it in 0 until pageCount && !pageCache.containsKey(it)
        }
        for (targetPage in preloadTargets) {
            val preBmp = withContext(Dispatchers.IO) {
                holder.renderPage(targetPage, renderTargetWidth)
            }
            if (preBmp != null && abs(targetPage - currentPage) <= 1) {
                pageCache[targetPage] = preBmp
            }
        }
    }

    val invertColorFilter = remember {
        val matrix = ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 245f,
                0f, -1f, 0f, 0f, 242f,
                0f, 0f, -1f, 0f, 236f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        ColorMatrixColorFilter(matrix).asComposeColorFilter()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 顶部栏：返回 + 书名 + 速记便签 + 章节目录 + 护眼反色
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceSolid)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "关闭阅读器",
                        tint = colors.textPrimary,
                    )
                }
                Text(
                    text = item.displayName,
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onOpenQuickNote != null) {
                    IconButton(onClick = onOpenQuickNote) {
                        Icon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = "速记便签",
                            tint = colors.accentStrong,
                        )
                    }
                }
                IconButton(onClick = { showChaptersSheet = true }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        contentDescription = "章节目录",
                        tint = if (outlines.isNotEmpty()) colors.accentStrong else colors.textPrimary,
                    )
                }
                IconButton(onClick = { eyeCareInvert = !eyeCareInvert }) {
                    Icon(
                        imageVector = Icons.Rounded.Contrast,
                        contentDescription = "护眼反色",
                        tint = if (eyeCareInvert) colors.accentStrong else colors.textSecondary,
                    )
                }
            }
        }

        // 内容画布：未放大时支持单指左右滑动跟手翻页；双指缩放 + 边界钳制平移 + 双击定点缩放
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged { viewportSize = it }
                .pointerInput(currentPage, pageCount, viewportSize) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var totalDragX = 0f
                        var didMultiTouch = false
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                didMultiTouch = true
                                swipeDragX = 0f
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val newScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = newScale
                                offset = clampPdfOffset(offset + pan, newScale, viewportSize)
                                event.changes.forEach { it.consume() }
                            } else if (pressedCount == 1 && !didMultiTouch) {
                                val pan = event.calculatePan()
                                if (scale > 1.05f) {
                                    offset = clampPdfOffset(offset + pan, scale, viewportSize)
                                    event.changes.forEach { it.consume() }
                                } else if (abs(pan.x) > 0.5f || abs(totalDragX) > 4f) {
                                    val atEdge = (totalDragX + pan.x > 0f && currentPage <= 0) ||
                                        (totalDragX + pan.x < 0f && currentPage >= pageCount - 1)
                                    val dampedX = if (atEdge) pan.x * 0.28f else pan.x
                                    totalDragX += dampedX
                                    swipeDragX = totalDragX.coerceIn(-260f, 260f)
                                    if (abs(totalDragX) > 10f) {
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (!didMultiTouch && scale <= 1.05f) {
                            val thresholdPx = 96f
                            if (totalDragX < -thresholdPx && currentPage < pageCount - 1) {
                                currentPage++
                            } else if (totalDragX > thresholdPx && currentPage > 0) {
                                currentPage--
                            }
                            swipeDragX = 0f
                        }
                    }
                }
                .pointerInput(currentPage, viewportSize) {
                    detectTapGestures(
                        onDoubleTap = { tapOffset ->
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                val newScale = 2.2f
                                val centerX = viewportSize.width / 2f
                                val centerY = viewportSize.height / 2f
                                val desired = Offset(
                                    x = (centerX - tapOffset.x) * (newScale - 1f),
                                    y = (centerY - tapOffset.y) * (newScale - 1f),
                                )
                                scale = newScale
                                offset = clampPdfOffset(desired, newScale, viewportSize)
                            }
                            swipeDragX = 0f
                        }
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            when {
                errorMsg != null -> {
                    Text(
                        text = errorMsg ?: "",
                        color = colors.danger,
                        modifier = Modifier.padding(24.dp),
                    )
                }
                loading && bitmap == null -> {
                    CircularProgressIndicator(color = colors.accent)
                }
                bitmap != null -> {
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = "PDF 第 ${currentPage + 1} 页",
                        contentScale = ContentScale.Fit,
                        colorFilter = if (eyeCareInvert) invertColorFilter else null,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x + swipeDragX,
                                translationY = offset.y,
                            ),
                    )
                }
            }
        }

        // 底部翻页与跳页控制栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceSolid)
                .border(1.dp, colors.borderSoft)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = { if (currentPage > 0) currentPage-- },
                enabled = currentPage > 0,
                shape = CircleShape,
            ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "上一页")
                Text("上一页")
            }

            TextButton(onClick = { if (pageCount > 0) showJumpDialog = true }) {
                Text(
                    text = if (pageCount > 0) "${currentPage + 1} / $pageCount" else "0 / 0",
                    color = colors.accentStrong,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            OutlinedButton(
                onClick = { if (currentPage < pageCount - 1) currentPage++ },
                enabled = currentPage < pageCount - 1,
                shape = CircleShape,
            ) {
                Text("下一页")
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "下一页")
            }
        }
    }

    // 章节目录 + 快速进度跳转面板
    if (showChaptersSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var sliderPage by remember(currentPage, pageCount) {
            mutableFloatStateOf((currentPage + 1).coerceIn(1, pageCount.coerceAtLeast(1)).toFloat())
        }
        val activeOutlineIndex = remember(outlines, currentPage) {
            outlines.indexOfLast { it.pageIndex <= currentPage }
        }

        ModalBottomSheet(
            onDismissRequest = { showChaptersSheet = false },
            sheetState = sheetState,
            containerColor = colors.surfaceSolid,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (outlines.isNotEmpty()) "章节目录（${outlines.size}）" else "章节与进度跳转",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textBright,
                    )
                    if (pageCount > 0) {
                        TextButton(
                            onClick = {
                                showChaptersSheet = false
                                showJumpDialog = true
                            },
                        ) {
                            Text("输入页码", color = colors.accentStrong, fontSize = 13.sp)
                        }
                    }
                }

                if (pageCount > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "快速拖动跳页",
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                        )
                        Text(
                            text = "第 ${sliderPage.roundToInt()} / $pageCount 页",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accentStrong,
                        )
                    }
                    Slider(
                        value = sliderPage,
                        onValueChange = { sliderPage = it },
                        onValueChangeFinished = {
                            currentPage = (sliderPage.roundToInt() - 1).coerceIn(0, pageCount - 1)
                        },
                        valueRange = 1f..pageCount.toFloat(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                when {
                    !outlinesLoaded -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = colors.accent)
                        }
                    }
                    outlines.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.borderSoft, RoundedCornerShape(12.dp))
                                .padding(16.dp),
                        ) {
                            Text(
                                text = "当前 PDF 未包含内置书签目录，可直接拖动上方进度条或点击「输入页码」快速定位章节。",
                                fontSize = 12.5.sp,
                                color = colors.textSecondary,
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            itemsIndexed(outlines) { index, entry ->
                                val isCurrent = index == activeOutlineIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isCurrent) colors.accent.copy(alpha = 0.16f) else colors.surfaceElevated)
                                        .clickable {
                                            currentPage = entry.pageIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                                            showChaptersSheet = false
                                        }
                                        .padding(
                                            start = (12 + entry.depth * 14).dp,
                                            end = 12.dp,
                                            top = 10.dp,
                                            bottom = 10.dp,
                                        ),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = entry.title,
                                        color = if (isCurrent) colors.accentStrong else colors.textPrimary,
                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                        fontSize = 13.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "P.${entry.pageIndex + 1}",
                                        color = colors.textSecondary,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showJumpDialog && pageCount > 0) {
        var pageInput by remember(currentPage) { mutableStateOf((currentPage + 1).toString()) }
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            containerColor = colors.surfaceSolid,
            title = { Text("跳转页码", color = colors.textBright) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("请输入 1 – $pageCount 之间的页码：", color = colors.textSecondary, fontSize = 13.sp)
                    OutlinedTextField(
                        value = pageInput,
                        onValueChange = { pageInput = it.filter(Char::isDigit) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = pageInput.toIntOrNull()
                        if (target != null) {
                            currentPage = (target - 1).coerceIn(0, pageCount - 1)
                        }
                        showJumpDialog = false
                    },
                ) {
                    Text("跳转", color = colors.accentStrong)
                }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) {
                    Text("取消", color = colors.textSecondary)
                }
            },
        )
    }
}
