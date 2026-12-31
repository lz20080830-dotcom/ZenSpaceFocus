package com.zenspace.focus.ui.components.vault

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Contrast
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenspace.focus.domain.model.VaultProgress
import com.zenspace.focus.domain.model.VaultResourceItem
import com.zenspace.focus.ui.theme.ZenTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfVaultViewer(
    item: VaultResourceItem,
    initialProgress: VaultProgress,
    onUpdateProgress: (VaultProgress) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val colors = ZenTheme.colors
    val isDark = ZenTheme.isDark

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

    var scale by remember(currentPage) { mutableFloatStateOf(1f) }
    var offset by remember(currentPage) { mutableStateOf(Offset.Zero) }
    var swipeDragX by remember(currentPage) { mutableFloatStateOf(0f) }

    val rendererHolder = remember(item.uriString) {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        runCatching {
            pfd = context.contentResolver.openFileDescriptor(item.uri, "r")
            if (pfd != null) {
                renderer = PdfRenderer(pfd!!)
            }
        }.onFailure {
            errorMsg = "无法打开 PDF 文件：${it.localizedMessage ?: "权限或格式异常"}"
        }
        pfd to renderer
    }

    DisposableEffect(item.uriString) {
        val renderer = rendererHolder.second
        if (renderer != null) {
            pageCount = renderer.pageCount
            if (currentPage >= pageCount && pageCount > 0) {
                currentPage = pageCount - 1
            }
        } else if (errorMsg == null) {
            errorMsg = "无法读取该 PDF 文件"
        }
        onDispose {
            runCatching { rendererHolder.second?.close() }
            runCatching { rendererHolder.first?.close() }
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

    LaunchedEffect(item.uriString, currentPage, pageCount) {
        val renderer = rendererHolder.second ?: return@LaunchedEffect
        if (pageCount <= 0) {
            loading = false
            return@LaunchedEffect
        }
        val safePage = currentPage.coerceIn(0, pageCount - 1)
        loading = true
        val rendered = withContext(Dispatchers.IO) {
            runCatching {
                renderer.openPage(safePage).use { page ->
                    val targetWidth = 1440
                    val targetHeight = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetWidth)
                        .roundToInt()
                        .coerceIn(200, 2880)
                    val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }.getOrNull()
        }
        bitmap = rendered
        loading = false
        if (rendered == null) {
            errorMsg = "第 ${safePage + 1} 页渲染失败"
        } else {
            onUpdateProgress(initialProgress.copy(pdfPage = safePage))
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
        // 顶部栏：返回 + 书名 + 章节目录 + 护眼反色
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

        // 内容画布：未放大时支持单指左右滑动跟手翻页；双指缩放 + 放大后自由平移 + 双击缩放/还原
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(currentPage, pageCount) {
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
                                offset = if (newScale > 1.01f) offset + pan else Offset.Zero
                                event.changes.forEach { it.consume() }
                            } else if (pressedCount == 1 && !didMultiTouch) {
                                val pan = event.calculatePan()
                                if (scale > 1.05f) {
                                    offset += pan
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
                .pointerInput(currentPage) {
                    detectTapGestures(
                        onDoubleTap = {
                            scale = if (scale > 1.2f) 1f else 2.2f
                            offset = Offset.Zero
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
                            items(outlines) { entry ->
                                val isCurrent = outlines.indexOf(entry) == activeOutlineIndex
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
