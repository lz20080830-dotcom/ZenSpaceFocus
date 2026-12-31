package com.zenspace.focus.ui.components.vault

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zenspace.focus.domain.model.VaultProgress
import com.zenspace.focus.domain.model.VaultResourceItem
import com.zenspace.focus.ui.theme.ZenTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale
import kotlin.math.min

private data class TxtChapter(
    val title: String,
    val byteOffset: Long,
)

private const val TXT_CHUNK_BYTES = 5120

@Composable
fun TxtVaultViewer(
    item: VaultResourceItem,
    initialProgress: VaultProgress,
    onUpdateProgress: (VaultProgress) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val colors = ZenTheme.colors

    var cachedFile by remember(item.uriString) { mutableStateOf<File?>(null) }
    var fileSize by remember(item.uriString) { mutableLongStateOf(0L) }
    var charsetName by remember(item.uriString) { mutableStateOf("UTF-8") }
    var chapters by remember(item.uriString) { mutableStateOf<List<TxtChapter>>(emptyList()) }

    var currentOffset by remember(item.uriString) { mutableLongStateOf(initialProgress.txtByteOffset.coerceAtLeast(0L)) }
    var nextOffset by remember(item.uriString) { mutableLongStateOf(0L) }
    var prevOffsetsStack by remember(item.uriString) { mutableStateOf<List<Long>>(emptyList()) }
    var fontSizeSp by remember(item.uriString) { mutableFloatStateOf(initialProgress.txtFontSizeSp.coerceIn(14f, 26f)) }
    var chunkText by remember(item.uriString) { mutableStateOf("") }
    var loading by remember(item.uriString) { mutableStateOf(true) }
    var errorMsg by remember(item.uriString) { mutableStateOf<String?>(null) }
    var showChaptersDialog by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()

    // 流式复制到本地缓存并自动识别 UTF-8 / GBK 编码与章节，绝不将整本大文件读入内存
    LaunchedEffect(item.uriString) {
        loading = true
        errorMsg = null
        val prepared = withContext(Dispatchers.IO) {
            runCatching {
                val target = prepareCachedTxtFile(context, item)
                val size = target.length()
                val detectedCharset = detectTxtCharset(target)
                val chapterList = scanChaptersStreaming(target, Charset.forName(detectedCharset))
                Triple(target, detectedCharset, chapterList) to size
            }
        }
        prepared.onSuccess { (triple, size) ->
            cachedFile = triple.first
            charsetName = triple.second
            chapters = triple.third
            fileSize = size
            if (currentOffset >= size) currentOffset = 0L
        }.onFailure {
            errorMsg = "无法读取 TXT 文件：${it.localizedMessage ?: "权限或格式异常"}"
            loading = false
        }
    }

    // 分块读取当前偏移量对应的文本片段
    LaunchedEffect(cachedFile, currentOffset, charsetName) {
        val file = cachedFile ?: return@LaunchedEffect
        loading = true
        val result = withContext(Dispatchers.IO) {
            readTxtChunk(file, currentOffset, Charset.forName(charsetName))
        }
        chunkText = result.first
        nextOffset = result.second
        loading = false
        scrollState.scrollTo(0)
        onUpdateProgress(
            initialProgress.copy(
                txtByteOffset = currentOffset,
                txtFontSizeSp = fontSizeSp,
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 顶部栏：返回 + 文件名 + 编码切换 + 字号 + 目录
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
                TextButton(
                    onClick = {
                        charsetName = if (charsetName == "UTF-8") "GBK" else "UTF-8"
                    },
                ) {
                    Text(charsetName, color = colors.accentStrong, fontSize = 12.sp)
                }
                IconButton(
                    onClick = {
                        fontSizeSp = (fontSizeSp - 1.5f).coerceAtLeast(14f)
                        onUpdateProgress(initialProgress.copy(txtByteOffset = currentOffset, txtFontSizeSp = fontSizeSp))
                    },
                ) {
                    Icon(Icons.Rounded.TextDecrease, contentDescription = "缩小字号", tint = colors.textSecondary)
                }
                IconButton(
                    onClick = {
                        fontSizeSp = (fontSizeSp + 1.5f).coerceAtMost(26f)
                        onUpdateProgress(initialProgress.copy(txtByteOffset = currentOffset, txtFontSizeSp = fontSizeSp))
                    },
                ) {
                    Icon(Icons.Rounded.TextIncrease, contentDescription = "增大字号", tint = colors.textSecondary)
                }
                IconButton(onClick = { showChaptersDialog = true }) {
                    Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "章节目录", tint = colors.textPrimary)
                }
            }
        }

        // 正文区
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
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

        // 底部翻页与进度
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
                onClick = {
                    if (prevOffsetsStack.isNotEmpty()) {
                        val last = prevOffsetsStack.last()
                        prevOffsetsStack = prevOffsetsStack.dropLast(1)
                        currentOffset = last
                    } else if (currentOffset > 0L) {
                        currentOffset = (currentOffset - TXT_CHUNK_BYTES).coerceAtLeast(0L)
                    }
                },
                enabled = currentOffset > 0L || prevOffsetsStack.isNotEmpty(),
                shape = CircleShape,
            ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "上一页")
                Text("上一页")
            }

            Text(
                text = String.format(Locale.US, "%.1f%%", progressPercent),
                color = colors.accentStrong,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
            )

            OutlinedButton(
                onClick = {
                    if (nextOffset < fileSize && nextOffset > currentOffset) {
                        prevOffsetsStack = (prevOffsetsStack + currentOffset).takeLast(50)
                        currentOffset = nextOffset
                    }
                },
                enabled = nextOffset in (currentOffset + 1)..fileSize && nextOffset < fileSize,
                shape = CircleShape,
            ) {
                Text("下一页")
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "下一页")
            }
        }
    }

    if (showChaptersDialog) {
        AlertDialog(
            onDismissRequest = { showChaptersDialog = false },
            containerColor = colors.surfaceSolid,
            title = { Text("章节目录（${chapters.size}）", color = colors.textBright) },
            text = {
                if (chapters.isEmpty()) {
                    Text("未识别到明显章节标题，可直接通过底部翻页阅读。", color = colors.textSecondary)
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(chapters) { ch ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceElevated)
                                    .clickable {
                                        prevOffsetsStack = (prevOffsetsStack + currentOffset).takeLast(50)
                                        currentOffset = ch.byteOffset
                                        showChaptersDialog = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = ch.title,
                                    color = colors.textPrimary,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showChaptersDialog = false }) {
                    Text("关闭", color = colors.accent)
                }
            },
        )
    }
}

private fun prepareCachedTxtFile(context: Context, item: VaultResourceItem): File {
    val dir = File(context.cacheDir, "vault_txt").apply { mkdirs() }
    val target = File(dir, "${item.uriString.hashCode()}.txt")
    context.contentResolver.openInputStream(item.uri)?.use { input ->
        target.outputStream().use { output ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
            }
        }
    } ?: error("无法打开文件流")
    return target
}

private fun detectTxtCharset(file: File): String {
    val sample = ByteArray(min(16384L, file.length()).toInt())
    if (sample.isEmpty()) return "UTF-8"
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
    return try {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        decoder.decode(ByteBuffer.wrap(sample))
        "UTF-8"
    } catch (_: Exception) {
        "GBK"
    }
}

private fun scanChaptersStreaming(file: File, charset: Charset): List<TxtChapter> {
    val result = ArrayList<TxtChapter>()
    val pattern = Regex("""^\s*(第[零一二三四五六七八九十百千万0-9]+[章节回卷集部篇].{0,32}|Chapter\s+\d+.*)$""")
    var offset = 0L
    file.inputStream().buffered(64 * 1024).use { input ->
        val reader = input.bufferedReader(charset)
        var line: String?
        while (reader.readLine().also { line = it } != null) {
            val currentLine = line ?: break
            val trimmed = currentLine.trim()
            if (trimmed.length in 2..48 && pattern.matches(trimmed)) {
                result.add(TxtChapter(title = trimmed, byteOffset = offset))
                if (result.size >= 2000) break
            }
            offset += (currentLine.toByteArray(charset).size + 1).toLong()
        }
    }
    return result
}

private fun readTxtChunk(file: File, offset: Long, charset: Charset): Pair<String, Long> {
    val total = file.length()
    if (total <= 0L || offset >= total) return "" to total
    val readLen = min(TXT_CHUNK_BYTES.toLong(), total - offset).toInt()
    val raw = ByteArray(readLen)
    RandomAccessFile(file, "r").use { raf ->
        raf.seek(offset)
        raf.readFully(raw)
    }
    // 尽量在换行处断句，避免截断多字节字符或行尾
    var endByte = raw.size
    if (offset + endByte < total) {
        val lastNewline = raw.lastIndexOf('\n'.code.toByte())
        if (lastNewline > raw.size / 2) {
            endByte = lastNewline + 1
        }
    }
    val text = String(raw, 0, endByte, charset).removePrefix("\uFEFF")
    return text to (offset + endByte)
}
