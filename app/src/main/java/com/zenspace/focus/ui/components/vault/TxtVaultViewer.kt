package com.zenspace.focus.ui.components.vault

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenspace.focus.domain.model.VaultCodec
import com.zenspace.focus.domain.model.VaultProgress
import com.zenspace.focus.domain.model.VaultResourceItem
import com.zenspace.focus.ui.theme.ZenTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale
import kotlin.math.min

internal data class TxtChapter(
    val title: String,
    val byteOffset: Long,
)

private const val TXT_CHUNK_BYTES = 5120
private val TXT_CHAPTER_PATTERN = Regex(
    """^\s*(第[零一二三四五六七八九十百千万0-9]+[章节回卷集部篇].{0,32}|Chapter\s+\d+.*)$""",
    RegexOption.IGNORE_CASE,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TxtVaultViewer(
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

    val latestProgress by rememberUpdatedState(initialProgress)
    val latestOnUpdateProgress by rememberUpdatedState(onUpdateProgress)

    var cachedFile by remember(item.uriString) { mutableStateOf<File?>(null) }
    var fileSize by remember(item.uriString) { mutableLongStateOf(0L) }
    var charsetName by remember(item.uriString) {
        mutableStateOf(initialProgress.txtCharset.takeIf { it.isNotBlank() } ?: "UTF-8")
    }
    var charsetInitialized by remember(item.uriString) { mutableStateOf(false) }
    var chapters by remember(item.uriString) { mutableStateOf<List<TxtChapter>>(emptyList()) }
    var chaptersLoading by remember(item.uriString) { mutableStateOf(true) }

    var currentOffset by remember(item.uriString) { mutableLongStateOf(initialProgress.txtByteOffset.coerceAtLeast(0L)) }
    var nextOffset by remember(item.uriString) { mutableLongStateOf(0L) }
    var prevOffsetsStack by remember(item.uriString) { mutableStateOf<List<Long>>(emptyList()) }
    var fontSizeSp by remember(item.uriString) { mutableFloatStateOf(initialProgress.txtFontSizeSp.coerceIn(14f, 26f)) }
    var chunkText by remember(item.uriString) { mutableStateOf("") }
    var loading by remember(item.uriString) { mutableStateOf(true) }
    var errorMsg by remember(item.uriString) { mutableStateOf<String?>(null) }
    var showChaptersSheet by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()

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

    // 复用或流式复制到本地缓存，自动识别 UTF-8 / UTF-16 / GB18030 编码，绝不将整本大文件读入内存
    LaunchedEffect(item.uriString) {
        loading = true
        errorMsg = null
        val prepared = withContext(Dispatchers.IO) {
            runCatching {
                val target = VaultCodec.prepareCachedVaultFile(context, "vault_txt", "txt", item)
                val size = target.length()
                val detected = if (initialProgress.txtCharset.isNotBlank()) {
                    initialProgress.txtCharset
                } else {
                    detectTxtCharset(target)
                }
                Triple(target, detected, size)
            }
        }
        prepared.onSuccess { (target, detected, size) ->
            cachedFile = target
            charsetName = detected
            fileSize = size
            charsetInitialized = true
            if (currentOffset >= size) currentOffset = 0L
        }.onFailure {
            errorMsg = "无法读取 TXT 文件：${it.localizedMessage ?: "权限或格式异常"}"
            loading = false
            chaptersLoading = false
        }
    }

    // 编码初始化完成或用户手动切换编码时，按真实字节偏移重新扫描章节目录（修复 \r\n 漂移问题）
    LaunchedEffect(cachedFile, charsetName, charsetInitialized) {
        val file = cachedFile ?: return@LaunchedEffect
        if (!charsetInitialized) return@LaunchedEffect
        chaptersLoading = true
        val scanned = withContext(Dispatchers.IO) {
            runCatching {
                scanChaptersByteAccurate(file, safeCharset(charsetName))
            }.getOrDefault(emptyList())
        }
        chapters = scanned
        chaptersLoading = false
    }

    // 分块读取当前偏移量对应的文本片段
    LaunchedEffect(cachedFile, currentOffset, charsetName, charsetInitialized) {
        val file = cachedFile ?: return@LaunchedEffect
        if (!charsetInitialized) return@LaunchedEffect
        loading = true
        val result = withContext(Dispatchers.IO) {
            readTxtChunk(file, currentOffset, safeCharset(charsetName))
        }
        chunkText = result.first
        nextOffset = result.second
        loading = false
        scrollState.scrollTo(0)
        latestOnUpdateProgress(
            latestProgress.copy(
                txtByteOffset = currentOffset,
                txtFontSizeSp = fontSizeSp,
                txtCharset = charsetName,
            )
        )
    }

    val goPrevPage: () -> Unit = {
        if (prevOffsetsStack.isNotEmpty()) {
            val last = prevOffsetsStack.last()
            prevOffsetsStack = prevOffsetsStack.dropLast(1)
            currentOffset = last
        } else if (currentOffset > 0L) {
            currentOffset = (currentOffset - TXT_CHUNK_BYTES).coerceAtLeast(0L)
        }
    }

    val goNextPage: () -> Unit = {
        if (nextOffset < fileSize && nextOffset > currentOffset) {
            prevOffsetsStack = (prevOffsetsStack + currentOffset).takeLast(50)
            currentOffset = nextOffset
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 顶部栏：返回 + 文件名 + 速记便签 + 编码切换 + 字号 + 目录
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
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "关闭阅读器", tint = colors.textPrimary)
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
                TextButton(
                    onClick = {
                        val nextCharset = when (charsetName.uppercase(Locale.US)) {
                            "UTF-8" -> "GB18030"
                            "GB18030", "GBK" -> "UTF-8"
                            else -> "UTF-8"
                        }
                        charsetName = nextCharset
                        latestOnUpdateProgress(
                            latestProgress.copy(
                                txtByteOffset = currentOffset,
                                txtFontSizeSp = fontSizeSp,
                                txtCharset = nextCharset,
                            )
                        )
                    },
                ) {
                    val label = if (charsetName.equals("GB18030", ignoreCase = true)) "GBK" else charsetName
                    Text(label, color = colors.accentStrong, fontSize = 12.sp)
                }
                IconButton(
                    onClick = {
                        fontSizeSp = (fontSizeSp - 1.5f).coerceAtLeast(14f)
                        latestOnUpdateProgress(
                            latestProgress.copy(
                                txtByteOffset = currentOffset,
                                txtFontSizeSp = fontSizeSp,
                                txtCharset = charsetName,
                            )
                        )
                    },
                ) {
                    Icon(Icons.Rounded.TextDecrease, contentDescription = "缩小字号", tint = colors.textSecondary)
                }
                IconButton(
                    onClick = {
                        fontSizeSp = (fontSizeSp + 1.5f).coerceAtMost(26f)
                        latestOnUpdateProgress(
                            latestProgress.copy(
                                txtByteOffset = currentOffset,
                                txtFontSizeSp = fontSizeSp,
                                txtCharset = charsetName,
                            )
                        )
                    },
                ) {
                    Icon(Icons.Rounded.TextIncrease, contentDescription = "增大字号", tint = colors.textSecondary)
                }
                IconButton(onClick = { showChaptersSheet = true }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        contentDescription = "章节目录",
                        tint = if (chapters.isNotEmpty()) colors.accentStrong else colors.textPrimary,
                    )
                }
            }
        }

        // 正文区：支持上下滚动阅读 + 左右滑动快捷翻页
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(currentOffset, nextOffset, fileSize) {
                    var dragSum = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragSum = 0f },
                        onHorizontalDrag = { _, dragAmount -> dragSum += dragAmount },
                        onDragEnd = {
                            if (dragSum < -96f) {
                                goNextPage()
                            } else if (dragSum > 96f) {
                                goPrevPage()
                            }
                            dragSum = 0f
                        },
                        onDragCancel = { dragSum = 0f },
                    )
                }
                .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            when {
                errorMsg != null -> {
                    Text(errorMsg ?: "", color = colors.danger, modifier = Modifier.align(Alignment.Center))
                }
                loading && chunkText.isEmpty() -> {
                    CircularProgressIndicator(color = colors.accent, modifier = Modifier.align(Alignment.Center))
                }
                else -> {
                    Text(
                        text = chunkText,
                        color = colors.textPrimary,
                        fontSize = fontSizeSp.sp,
                        lineHeight = (fontSizeSp * 1.65f).sp,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState),
                    )
                }
            }
        }

        // 底部翻页与进度（点击进度也可快速打开章节与进度拖动面板）
        val progressPercent = if (fileSize > 0L) {
            ((currentOffset.toDouble() / fileSize.toDouble()) * 100.0).coerceIn(0.0, 100.0)
        } else {
            0.0
        }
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
                onClick = goPrevPage,
                enabled = currentOffset > 0L || prevOffsetsStack.isNotEmpty(),
                shape = CircleShape,
            ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "上一页")
                Text("上一页")
            }

            TextButton(onClick = { showChaptersSheet = true }) {
                Text(
                    text = String.format(Locale.US, "%.1f%%", progressPercent),
                    color = colors.accentStrong,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
            }

            OutlinedButton(
                onClick = goNextPage,
                enabled = nextOffset in (currentOffset + 1)..fileSize && nextOffset < fileSize,
                shape = CircleShape,
            ) {
                Text("下一页")
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "下一页")
            }
        }
    }

    if (showChaptersSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var sliderRatio by remember(currentOffset, fileSize) {
            mutableFloatStateOf(
                if (fileSize > 0L) (currentOffset.toFloat() / fileSize.toFloat()).coerceIn(0f, 1f) else 0f
            )
        }
        val activeChapterIndex = remember(chapters, currentOffset) {
            chapters.indexOfLast { it.byteOffset <= currentOffset }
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
                Text(
                    text = if (chapters.isNotEmpty()) "章节目录（${chapters.size}）" else "章节与进度跳转",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textBright,
                )

                if (fileSize > TXT_CHUNK_BYTES) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "快速拖动进度",
                            fontSize = 12.sp,
                            color = colors.textSecondary,
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f%%", sliderRatio * 100f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accentStrong,
                        )
                    }
                    Slider(
                        value = sliderRatio,
                        onValueChange = { sliderRatio = it },
                        onValueChangeFinished = {
                            val maxStart = (fileSize - 1L).coerceAtLeast(0L)
                            val targetOffset = (sliderRatio * maxStart).toLong().coerceIn(0L, maxStart)
                            prevOffsetsStack = (prevOffsetsStack + currentOffset).takeLast(50)
                            currentOffset = targetOffset
                        },
                        valueRange = 0f..1f,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                when {
                    chaptersLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = colors.accent)
                        }
                    }
                    chapters.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.borderSoft, RoundedCornerShape(12.dp))
                                .padding(16.dp),
                        ) {
                            Text(
                                text = "未识别到明显章节标题，可直接拖动上方进度条或左右滑动正文翻页。",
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
                            itemsIndexed(chapters) { index, ch ->
                                val isCurrent = index == activeChapterIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isCurrent) colors.accent.copy(alpha = 0.16f) else colors.surfaceElevated)
                                        .clickable {
                                            prevOffsetsStack = (prevOffsetsStack + currentOffset).takeLast(50)
                                            currentOffset = ch.byteOffset
                                            showChaptersSheet = false
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = ch.title,
                                        color = if (isCurrent) colors.accentStrong else colors.textPrimary,
                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                        fontSize = 13.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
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
}

private fun safeCharset(name: String): Charset {
    return runCatching { Charset.forName(name) }.getOrElse { Charsets.UTF_8 }
}

internal fun detectTxtCharset(file: File): String {
    val len = file.length()
    if (len <= 0L) return "UTF-8"
    val sampleLen = min(16384L, len).toInt()
    val sample = ByteArray(sampleLen)
    RandomAccessFile(file, "r").use { raf ->
        raf.readFully(sample)
    }
    if (sample.size >= 3 &&
        sample[0] == 0xEF.toByte() &&
        sample[1] == 0xBB.toByte() &&
        sample[2] == 0xBF.toByte()
    ) {
        return "UTF-8"
    }
    if (sample.size >= 2 &&
        sample[0] == 0xFF.toByte() &&
        sample[1] == 0xFE.toByte()
    ) {
        return "UTF-16LE"
    }
    if (sample.size >= 2 &&
        sample[0] == 0xFE.toByte() &&
        sample[1] == 0xFF.toByte()
    ) {
        return "UTF-16BE"
    }

    // 截断样本尾部可能不完整的 UTF-8 多字节序列，防止将合法 UTF-8 大文件误判为 GB18030
    var validEnd = sample.size
    if (sampleLen.toLong() < len) {
        var tail = validEnd - 1
        var contCount = 0
        while (tail >= 0 && contCount < 4 && (sample[tail].toInt() and 0xC0) == 0x80) {
            tail--
            contCount++
        }
        if (tail >= 0) {
            val lead = sample[tail].toInt() and 0xFF
            val expectedLen = when {
                (lead and 0x80) == 0 -> 1
                (lead and 0xE0) == 0xC0 -> 2
                (lead and 0xF0) == 0xE0 -> 3
                (lead and 0xF8) == 0xF0 -> 4
                else -> 1
            }
            if (tail + expectedLen > validEnd) {
                validEnd = tail
            }
        }
    }

    return try {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        decoder.decode(ByteBuffer.wrap(sample, 0, validEnd))
        "UTF-8"
    } catch (_: Exception) {
        "GB18030"
    }
}

/**
 * 基于原始文件字节流的精确行偏移章节扫描：
 * 彻底修复 Windows `\r\n` 换行导致的行偏移累计漂移，同时兼容 UTF-16LE / UTF-16BE。
 */
internal fun scanChaptersByteAccurate(file: File, charset: Charset): List<TxtChapter> {
    val name = charset.name().uppercase(Locale.US)
    if (name == "UTF-16LE" || name == "UTF-16BE") {
        return scanChaptersUtf16(file, charset, isLittleEndian = (name == "UTF-16LE"))
    }

    val result = ArrayList<TxtChapter>()
    val buf = ByteArray(64 * 1024)
    val lineBuf = ByteArrayOutputStream(256)
    var filePos = 0L
    var lineStartOffset = 0L
    var lineOverflow = false

    BufferedInputStream(file.inputStream(), 64 * 1024).use { input ->
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            for (i in 0 until read) {
                val b = buf[i]
                if (b == '\n'.code.toByte()) {
                    if (!lineOverflow && lineBuf.size() in 2..192) {
                        val rawBytes = lineBuf.toByteArray()
                        val end = if (rawBytes.isNotEmpty() && rawBytes.last() == '\r'.code.toByte()) {
                            rawBytes.size - 1
                        } else {
                            rawBytes.size
                        }
                        if (end > 0) {
                            val trimmed = String(rawBytes, 0, end, charset).removePrefix("\uFEFF").trim()
                            if (trimmed.length in 2..48 && TXT_CHAPTER_PATTERN.matches(trimmed)) {
                                result.add(TxtChapter(title = trimmed, byteOffset = lineStartOffset))
                                if (result.size >= 2000) return result
                            }
                        }
                    }
                    lineBuf.reset()
                    lineOverflow = false
                    lineStartOffset = filePos + 1L
                } else {
                    if (lineBuf.size() < 256) {
                        lineBuf.write(b.toInt() and 0xFF)
                    } else {
                        lineOverflow = true
                    }
                }
                filePos++
            }
        }
    }

    // 处理文件末尾无换行符的最后一行
    if (!lineOverflow && lineBuf.size() in 2..192 && result.size < 2000) {
        val rawBytes = lineBuf.toByteArray()
        val end = if (rawBytes.isNotEmpty() && rawBytes.last() == '\r'.code.toByte()) rawBytes.size - 1 else rawBytes.size
        if (end > 0) {
            val trimmed = String(rawBytes, 0, end, charset).removePrefix("\uFEFF").trim()
            if (trimmed.length in 2..48 && TXT_CHAPTER_PATTERN.matches(trimmed)) {
                result.add(TxtChapter(title = trimmed, byteOffset = lineStartOffset))
            }
        }
    }
    return result
}

private fun scanChaptersUtf16(file: File, charset: Charset, isLittleEndian: Boolean): List<TxtChapter> {
    val result = ArrayList<TxtChapter>()
    val buf = ByteArray(64 * 1024)
    val lineBuf = ByteArrayOutputStream(256)
    var filePos = 0L
    var lineStartOffset = 0L
    var lineOverflow = false
    var pendingByte: Int = -1

    BufferedInputStream(file.inputStream(), 64 * 1024).use { input ->
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            var i = 0
            while (i < read) {
                val b0: Int
                val b1: Int
                if (pendingByte >= 0) {
                    b0 = pendingByte
                    b1 = buf[i].toInt() and 0xFF
                    pendingByte = -1
                    i++
                } else if (i + 1 < read) {
                    b0 = buf[i].toInt() and 0xFF
                    b1 = buf[i + 1].toInt() and 0xFF
                    i += 2
                } else {
                    pendingByte = buf[i].toInt() and 0xFF
                    break
                }

                val codeUnit = if (isLittleEndian) (b1 shl 8) or b0 else (b0 shl 8) or b1
                if (codeUnit == 0x000A) {
                    if (!lineOverflow && lineBuf.size() in 4..256) {
                        val trimmed = String(lineBuf.toByteArray(), charset).removePrefix("\uFEFF").trim()
                        if (trimmed.length in 2..48 && TXT_CHAPTER_PATTERN.matches(trimmed)) {
                            result.add(TxtChapter(title = trimmed, byteOffset = lineStartOffset))
                            if (result.size >= 2000) return result
                        }
                    }
                    lineBuf.reset()
                    lineOverflow = false
                    lineStartOffset = filePos + 2L
                } else if (codeUnit != 0x000D) {
                    if (lineBuf.size() < 256) {
                        lineBuf.write(b0)
                        lineBuf.write(b1)
                    } else {
                        lineOverflow = true
                    }
                }
                filePos += 2L
            }
        }
    }
    // 处理 UTF-16 文件末尾无换行符的最后一行
    if (!lineOverflow && lineBuf.size() in 4..256 && result.size < 2000) {
        val trimmed = String(lineBuf.toByteArray(), charset).removePrefix("\uFEFF").trim()
        if (trimmed.length in 2..48 && TXT_CHAPTER_PATTERN.matches(trimmed)) {
            result.add(TxtChapter(title = trimmed, byteOffset = lineStartOffset))
        }
    }
    return result
}

internal fun readTxtChunk(file: File, offset: Long, charset: Charset): Pair<String, Long> {
    val total = file.length()
    if (total <= 0L || offset >= total) return "" to total

    val charsetUpper = charset.name().uppercase(Locale.US)
    val isUtf16 = charsetUpper == "UTF-16LE" || charsetUpper == "UTF-16BE"

    var safeOffset = offset.coerceAtLeast(0L)
    if (isUtf16 && (safeOffset and 1L) != 0L) {
        safeOffset = (safeOffset - 1L).coerceAtLeast(0L)
    }

    val readLen = min(TXT_CHUNK_BYTES.toLong(), total - safeOffset).toInt()
    val raw = ByteArray(readLen)
    RandomAccessFile(file, "r").use { raf ->
        raf.seek(safeOffset)
        raf.readFully(raw)
    }

    // 拖动进度条跳转到任意偏移时，自动跳过开头不完整的 UTF-8 续字节，防止首字乱码
    var startByte = 0
    if (charsetUpper == "UTF-8" && safeOffset > 0L) {
        while (startByte < raw.size && startByte < 4 && (raw[startByte].toInt() and 0xC0) == 0x80) {
            startByte++
        }
    } else if (charsetUpper == "GB18030" && safeOffset > 0L) {
        // 对 GB18030 / GBK 任意拖动跳转，若前 64 字节内有换行则对齐到下一行首，避免半个双字节汉字错位
        val firstNewline = raw.indexOf('\n'.code.toByte())
        if (firstNewline in 0..64 && firstNewline + 1 < raw.size) {
            // 仅在不是章节精准定位时不会误伤：章节起始行通常首字节即为合法字符，若检测到替代符再微调
            val probe = String(raw, 0, min(32, raw.size), charset)
            if (probe.startsWith('\uFFFD')) {
                startByte = firstNewline + 1
            }
        }
    }

    // 尽量在换行处断句，避免截断多字节字符或行尾
    var endByte = raw.size
    if (isUtf16 && (endByte and 1) != 0) {
        endByte--
    }
    if (safeOffset + endByte < total) {
        if (isUtf16) {
            val isLe = charsetUpper == "UTF-16LE"
            var pos = endByte - 2
            while (pos > raw.size / 2) {
                val b0 = raw[pos].toInt() and 0xFF
                val b1 = raw[pos + 1].toInt() and 0xFF
                val unit = if (isLe) (b1 shl 8) or b0 else (b0 shl 8) or b1
                if (unit == 0x000A) {
                    endByte = pos + 2
                    break
                }
                pos -= 2
            }
        } else {
            val lastNewline = raw.lastIndexOf('\n'.code.toByte())
            if (lastNewline > raw.size / 2) {
                endByte = lastNewline + 1
            } else if (charsetUpper == "UTF-8") {
                // 若整块无换行，回退到完整的 UTF-8 字符边界
                var tail = endByte - 1
                var cont = 0
                while (tail > startByte && cont < 4 && (raw[tail].toInt() and 0xC0) == 0x80) {
                    tail--
                    cont++
                }
                if (tail > startByte) {
                    val lead = raw[tail].toInt() and 0xFF
                    val expected = when {
                        (lead and 0x80) == 0 -> 1
                        (lead and 0xE0) == 0xC0 -> 2
                        (lead and 0xF0) == 0xE0 -> 3
                        (lead and 0xF8) == 0xF0 -> 4
                        else -> 1
                    }
                    if (tail + expected > endByte) {
                        endByte = tail
                    }
                }
            } else if (charsetUpper == "GB18030" || charsetUpper == "GBK") {
                // 沿 GB18030 1/2/4 字节边界推进，避免将多字节汉字截断在块尾
                var pos = startByte
                var lastComplete = startByte
                while (pos < endByte) {
                    val b1 = raw[pos].toInt() and 0xFF
                    if (b1 <= 0x7F) {
                        pos += 1
                        lastComplete = pos
                    } else if (b1 in 0x81..0xFE) {
                        if (pos + 1 >= endByte) break
                        val b2 = raw[pos + 1].toInt() and 0xFF
                        if (b2 in 0x40..0xFE && b2 != 0x7F) {
                            pos += 2
                            lastComplete = pos
                        } else if (b2 in 0x30..0x39) {
                            if (pos + 4 > endByte) break
                            pos += 4
                            lastComplete = pos
                        } else {
                            pos += 1
                            lastComplete = pos
                        }
                    } else {
                        pos += 1
                        lastComplete = pos
                    }
                }
                if (lastComplete > startByte) {
                    endByte = lastComplete
                }
            }
        }
    }

    val safeLen = (endByte - startByte).coerceAtLeast(0)
    val text = if (safeLen > 0) {
        String(raw, startByte, safeLen, charset).removePrefix("\uFEFF")
    } else {
        ""
    }
    return text to (safeOffset + endByte)
}
