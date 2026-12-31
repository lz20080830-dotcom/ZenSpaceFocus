package com.zenspace.focus.ui.components.vault

import android.content.Context
import android.net.Uri
import android.util.Xml
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.zenspace.focus.domain.model.VaultProgress
import com.zenspace.focus.domain.model.VaultResourceItem
import com.zenspace.focus.ui.theme.ZenTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URLDecoder
import java.util.zip.ZipFile

private const val EPUB_LOCAL_HOST = "local.epub.zenspace"
private const val EPUB_BASE_PREFIX = "https://$EPUB_LOCAL_HOST/"

private data class EpubChapter(
    val title: String,
    val zipEntryPath: String,
)

private data class ParsedEpub(
    val zipFile: ZipFile,
    val chapters: List<EpubChapter>,
)

@Composable
fun EpubVaultViewer(
    item: VaultResourceItem,
    initialProgress: VaultProgress,
    onUpdateProgress: (VaultProgress) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val colors = ZenTheme.colors

    var parsedEpub by remember(item.uriString) { mutableStateOf<ParsedEpub?>(null) }
    var currentChapterIndex by remember(item.uriString) {
        mutableIntStateOf(initialProgress.epubChapterIndex.coerceAtLeast(0))
    }
    var chapterHtml by remember(item.uriString) { mutableStateOf<String?>(null) }
    var loading by remember(item.uriString) { mutableStateOf(true) }
    var errorMsg by remember(item.uriString) { mutableStateOf<String?>(null) }
    var showTocDialog by remember { mutableStateOf(false) }

    LaunchedEffect(item.uriString) {
        loading = true
        errorMsg = null
        val loaded = withContext(Dispatchers.IO) {
            runCatching { loadEpubFromUri(context, item) }
        }
        loaded.onSuccess { epub ->
            parsedEpub = epub
            if (epub.chapters.isEmpty()) {
                errorMsg = "未在 EPUB 中解析到可阅读章节"
                loading = false
            } else if (currentChapterIndex >= epub.chapters.size) {
                currentChapterIndex = 0
            }
        }.onFailure {
            errorMsg = "无法打开 EPUB 文件：${it.localizedMessage ?: "格式异常"}"
            loading = false
        }
    }

    DisposableEffect(item.uriString) {
        onDispose {
            runCatching { parsedEpub?.zipFile?.close() }
        }
    }

    val bgHex = remember(colors.background) { String.format("#%06X", 0xFFFFFF and colors.background.toArgb()) }
    val textHex = remember(colors.textPrimary) { String.format("#%06X", 0xFFFFFF and colors.textPrimary.toArgb()) }
    val accentHex = remember(colors.accentStrong) { String.format("#%06X", 0xFFFFFF and colors.accentStrong.toArgb()) }

    LaunchedEffect(parsedEpub, currentChapterIndex, bgHex, textHex, accentHex) {
        val epub = parsedEpub ?: return@LaunchedEffect
        if (epub.chapters.isEmpty()) return@LaunchedEffect
        val safeIdx = currentChapterIndex.coerceIn(0, epub.chapters.lastIndex)
        loading = true
        val html = withContext(Dispatchers.IO) {
            val chapterPath = epub.chapters[safeIdx].zipEntryPath
            val raw = epub.zipFile.getEntry(chapterPath)?.let { entry ->
                epub.zipFile.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.orEmpty()
            injectOfflineReaderStyle(raw, bgHex, textHex, accentHex)
        }
        chapterHtml = html
        loading = false
        onUpdateProgress(initialProgress.copy(epubChapterIndex = safeIdx))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 顶部栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceSolid)
                .padding(horizontal = 8.dp, vertical = 6.dp),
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
                val titleText = parsedEpub?.chapters?.getOrNull(currentChapterIndex)?.title ?: item.displayName
                Text(
                    text = titleText,
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { showTocDialog = true }) {
                Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "目录", tint = colors.textPrimary)
            }
        }

        // 严格离线 WebView 内容区
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                errorMsg != null -> {
                    Text(
                        text = errorMsg ?: "",
                        color = colors.danger,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                    )
                }
                loading && chapterHtml == null -> {
                    CircularProgressIndicator(
                        color = colors.accent,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                chapterHtml != null && parsedEpub != null -> {
                    val epub = parsedEpub!!
                    val safeIdx = currentChapterIndex.coerceIn(0, epub.chapters.lastIndex)
                    val chapterPath = epub.chapters[safeIdx].zipEntryPath
                    val chapterDir = chapterPath.substringBeforeLast('/', "").let {
                        if (it.isEmpty()) "" else "$it/"
                    }
                    val baseUrl = "$EPUB_BASE_PREFIX$chapterDir"

                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                setBackgroundColor(colors.background.toArgb())
                                settings.apply {
                                    blockNetworkLoads = true
                                    javaScriptEnabled = false
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    loadsImagesAutomatically = true
                                    setSupportZoom(true)
                                    builtInZoomControls = true
                                    displayZoomControls = false
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        val reqUri = request?.url ?: return true
                                        if (reqUri.host == EPUB_LOCAL_HOST) {
                                            val targetPath = reqUri.path?.trimStart('/') ?: return true
                                            val matchedIdx = epub.chapters.indexOfFirst {
                                                it.zipEntryPath.equals(targetPath, ignoreCase = true)
                                            }
                                            if (matchedIdx >= 0) {
                                                currentChapterIndex = matchedIdx
                                            }
                                        }
                                        // 拦截一切外部链接与跳转
                                        return true
                                    }

                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): WebResourceResponse {
                                        val reqUri = request?.url
                                        if (reqUri != null && reqUri.host == EPUB_LOCAL_HOST) {
                                            val rawPath = reqUri.path?.trimStart('/') ?: ""
                                            val normalized = normalizeZipPath(rawPath)
                                            val entry = epub.zipFile.getEntry(normalized)
                                                ?: epub.zipFile.getEntry(decodePathSafe(normalized))
                                            if (entry != null && !entry.isDirectory) {
                                                val bytes = runCatching {
                                                    epub.zipFile.getInputStream(entry).use { it.readBytes() }
                                                }.getOrNull()
                                                if (bytes != null) {
                                                    return WebResourceResponse(
                                                        guessMimeType(normalized),
                                                        "UTF-8",
                                                        ByteArrayInputStream(bytes),
                                                    )
                                                }
                                            }
                                        }
                                        // 拦截任何非本地解压资源请求
                                        return WebResourceResponse(
                                            "text/plain",
                                            "utf-8",
                                            ByteArrayInputStream(ByteArray(0)),
                                        )
                                    }
                                }
                            }
                        },
                        update = { webView ->
                            webView.setBackgroundColor(colors.background.toArgb())
                            val tag = "$safeIdx|$bgHex|$textHex"
                            if (webView.tag != tag) {
                                webView.tag = tag
                                webView.loadDataWithBaseURL(baseUrl, chapterHtml ?: "", "text/html", "UTF-8", null)
                            }
                        },
                    )
                }
            }
        }

        // 底部章切换
        val totalChapters = parsedEpub?.chapters?.size ?: 0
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
                onClick = { if (currentChapterIndex > 0) currentChapterIndex-- },
                enabled = currentChapterIndex > 0,
                shape = CircleShape,
            ) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "上一章")
                Text("上一章")
            }

            Text(
                text = if (totalChapters > 0) "${currentChapterIndex + 1} / $totalChapters" else "0 / 0",
                color = colors.accentStrong,
                fontWeight = FontWeight.SemiBold,
            )

            OutlinedButton(
                onClick = { if (currentChapterIndex < totalChapters - 1) currentChapterIndex++ },
                enabled = currentChapterIndex < totalChapters - 1,
                shape = CircleShape,
            ) {
                Text("下一章")
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "下一章")
            }
        }
    }

    if (showTocDialog) {
        val chapters = parsedEpub?.chapters.orEmpty()
        AlertDialog(
            onDismissRequest = { showTocDialog = false },
            containerColor = colors.surfaceSolid,
            title = { Text("目录（${chapters.size}）", color = colors.textBright) },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(chapters) { index, ch ->
                        val selected = index == currentChapterIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) colors.accent.copy(alpha = 0.16f) else colors.surfaceElevated)
                                .clickable {
                                    currentChapterIndex = index
                                    showTocDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = ch.title,
                                color = if (selected) colors.accentStrong else colors.textPrimary,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTocDialog = false }) {
                    Text("关闭", color = colors.accent)
                }
            },
        )
    }
}

private fun loadEpubFromUri(context: Context, item: VaultResourceItem): ParsedEpub {
    val dir = File(context.cacheDir, "vault_epub").apply { mkdirs() }
    val target = File(dir, "${item.uriString.hashCode()}.epub")
    context.contentResolver.openInputStream(item.uri)?.use { input ->
        target.outputStream().use { output ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
            }
        }
    } ?: error("无法打开 EPUB 文件流")

    val zip = ZipFile(target)
    val opfPath = parseContainerOpfPath(zip) ?: error("找不到 META-INF/container.xml 中的 OPF 路径")
    val opfDir = opfPath.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
    val chapters = parseOpfChapters(zip, opfPath, opfDir)
    return ParsedEpub(zipFile = zip, chapters = chapters)
}

private fun parseContainerOpfPath(zip: ZipFile): String? {
    val entry = zip.getEntry("META-INF/container.xml") ?: return null
    zip.getInputStream(entry).use { input ->
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.equals("rootfile", ignoreCase = true)) {
                val fullPath = parser.getAttributeValue(null, "full-path")
                if (!fullPath.isNullOrBlank()) return normalizeZipPath(fullPath)
            }
            event = parser.next()
        }
    }
    return null
}

private fun parseOpfChapters(zip: ZipFile, opfPath: String, opfDir: String): List<EpubChapter> {
    val manifestHrefs = LinkedHashMap<String, String>()
    val manifestMediaTypes = LinkedHashMap<String, String>()
    val spineIds = ArrayList<String>()
    var ncxId: String? = null

    val opfEntry = zip.getEntry(opfPath) ?: return emptyList()
    zip.getInputStream(opfEntry).use { input ->
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name.lowercase()) {
                    "item" -> {
                        val id = parser.getAttributeValue(null, "id")
                        val href = parser.getAttributeValue(null, "href")
                        val mediaType = parser.getAttributeValue(null, "media-type") ?: ""
                        if (!id.isNullOrBlank() && !href.isNullOrBlank()) {
                            val resolved = normalizeZipPath(opfDir + decodePathSafe(href))
                            manifestHrefs[id] = resolved
                            manifestMediaTypes[id] = mediaType
                            if (mediaType.contains("dtbncx", ignoreCase = true)) {
                                ncxId = id
                            }
                        }
                    }
                    "itemref" -> {
                        val idref = parser.getAttributeValue(null, "idref")
                        if (!idref.isNullOrBlank()) {
                            spineIds.add(idref)
                        }
                    }
                    "spine" -> {
                        val tocAttr = parser.getAttributeValue(null, "toc")
                        if (!tocAttr.isNullOrBlank()) ncxId = tocAttr
                    }
                }
            }
            event = parser.next()
        }
    }

    val ncxTitles = ncxId?.let { manifestHrefs[it] }?.let { ncxPath ->
        parseNcxTitles(zip, ncxPath, ncxPath.substringBeforeLast('/', "").let { d -> if (d.isEmpty()) "" else "$d/" })
    }.orEmpty()

    return spineIds.mapIndexedNotNull { index, idref ->
        val path = manifestHrefs[idref] ?: return@mapIndexedNotNull null
        val title = ncxTitles[path]
            ?: "第 ${index + 1} 节"
        EpubChapter(title = title, zipEntryPath = path)
    }
}

private fun parseNcxTitles(zip: ZipFile, ncxPath: String, ncxDir: String): Map<String, String> {
    val entry = zip.getEntry(ncxPath) ?: return emptyMap()
    val titles = LinkedHashMap<String, String>()
    runCatching {
        zip.getInputStream(entry).use { input ->
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(input, "UTF-8")
            var currentLabel: String? = null
            var inNavLabel = false
            var inText = false
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name.lowercase()) {
                        "navlabel" -> inNavLabel = true
                        "text" -> if (inNavLabel) inText = true
                        "content" -> {
                            val src = parser.getAttributeValue(null, "src")?.substringBefore('#')
                            if (!src.isNullOrBlank() && !currentLabel.isNullOrBlank()) {
                                val resolved = normalizeZipPath(ncxDir + decodePathSafe(src))
                                titles.putIfAbsent(resolved, currentLabel!!.trim())
                            }
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inText) {
                            currentLabel = (currentLabel ?: "") + parser.text
                        }
                    }
                    XmlPullParser.END_TAG -> when (parser.name.lowercase()) {
                        "text" -> inText = false
                        "navlabel" -> inNavLabel = false
                        "navpoint" -> currentLabel = null
                    }
                }
                event = parser.next()
            }
        }
    }
    return titles
}

private fun injectOfflineReaderStyle(rawHtml: String, bgHex: String, textHex: String, accentHex: String): String {
    val styleBlock = """
        <style>
        html, body {
            background-color: $bgHex !important;
            color: $textHex !important;
            font-size: 17px !important;
            line-height: 1.72 !important;
            padding: 12px 14px !important;
            margin: 0 !important;
            word-wrap: break-word !important;
        }
        a { color: $accentHex !important; text-decoration: none !important; }
        img, svg { max-width: 100% !important; height: auto !important; }
        </style>
    """.trimIndent()
    return if (rawHtml.contains("</head>", ignoreCase = true)) {
        rawHtml.replaceFirst(Regex("</head>", RegexOption.IGNORE_CASE), "$styleBlock</head>")
    } else {
        "<html><head><meta charset=\"UTF-8\">$styleBlock</head><body>$rawHtml</body></html>"
    }
}

private fun normalizeZipPath(path: String): String {
    val parts = ArrayList<String>()
    path.split('/').forEach { segment ->
        when (segment) {
            "", "." -> {}
            ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
            else -> parts.add(segment)
        }
    }
    return parts.joinToString("/")
}

private fun decodePathSafe(path: String): String {
    return runCatching { URLDecoder.decode(path, "UTF-8") }.getOrDefault(path)
}

private fun guessMimeType(path: String): String {
    return when (path.substringAfterLast('.', "").lowercase()) {
        "xhtml", "html", "htm" -> "application/xhtml+xml"
        "css" -> "text/css"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "svg" -> "image/svg+xml"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        "woff" -> "font/woff"
        else -> "application/octet-stream"
    }
}
