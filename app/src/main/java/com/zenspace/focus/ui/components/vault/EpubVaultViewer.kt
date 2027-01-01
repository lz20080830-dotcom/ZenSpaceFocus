package com.zenspace.focus.ui.components.vault

import android.app.Activity
import android.content.Context
import android.util.Xml
import android.view.WindowManager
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.zenspace.focus.domain.model.VaultCodec
import com.zenspace.focus.domain.model.VaultProgress
import com.zenspace.focus.domain.model.VaultResourceItem
import com.zenspace.focus.ui.theme.ZenTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.net.URLDecoder
import java.util.zip.ZipFile
import kotlin.math.roundToInt

private const val EPUB_LOCAL_HOST = "local.epub.zenspace"
private const val EPUB_BASE_PREFIX = "https://$EPUB_LOCAL_HOST/"

private data class EpubChapter(
    val title: String,
    val zipEntryPath: String,
)

private class SafeEpubZip(private val zip: ZipFile) {
    private val lock = Any()
    @Volatile
    private var closed = false

    fun readEntryText(path: String): String = synchronized(lock) {
        if (closed) return ""
        runCatching {
            zip.getEntry(path)?.let { entry ->
                zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.orEmpty()
        }.getOrDefault("")
    }

    fun readEntryBytes(normalized: String, decodedFallback: String): ByteArray? = synchronized(lock) {
        if (closed) return null
        runCatching {
            val entry = zip.getEntry(normalized) ?: zip.getEntry(decodedFallback)
            if (entry != null && !entry.isDirectory) {
                zip.getInputStream(entry).use { it.readBytes() }
            } else {
                null
            }
        }.getOrNull()
    }

    fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            runCatching { zip.close() }
        }
    }
}

private data class ParsedEpub(
    val zip: SafeEpubZip,
    val chapters: List<EpubChapter>,
)

private data class LoadedEpubChapter(
    val key: String,
    val baseUrl: String,
    val html: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpubVaultViewer(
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

    var parsedEpub by remember(item.uriString) { mutableStateOf<ParsedEpub?>(null) }
    var currentChapterIndex by remember(item.uriString) {
        mutableIntStateOf(initialProgress.epubChapterIndex.coerceAtLeast(0))
    }
    var fontSizePx by remember(item.uriString) {
        mutableIntStateOf(initialProgress.epubFontSizePx.coerceIn(14, 26))
    }
    var pendingRestoreFraction by remember(item.uriString) {
        mutableFloatStateOf(initialProgress.epubScrollFraction.coerceIn(0f, 1f))
    }
    var pendingRestoreScrollY by remember(item.uriString) {
        mutableIntStateOf(initialProgress.epubScrollY.coerceAtLeast(0))
    }
    var loadedChapter by remember(item.uriString) { mutableStateOf<LoadedEpubChapter?>(null) }
    var loading by remember(item.uriString) { mutableStateOf(true) }
    var errorMsg by remember(item.uriString) { mutableStateOf<String?>(null) }
    var showTocSheet by remember { mutableStateOf(false) }

    val webViewHolder = remember(item.uriString) { arrayOfNulls<WebView>(1) }
    val currentChapterPathState = remember(item.uriString) { arrayOf("") }
    val lastSavedState = remember(item.uriString) {
        intArrayOf(initialProgress.epubChapterIndex, initialProgress.epubScrollY, initialProgress.epubFontSizePx)
    }

    fun captureAndSaveScroll(webView: WebView?, chapterIdx: Int, fontPx: Int, force: Boolean = false) {
        val wv = webView ?: return
        val scrollY = wv.scrollY.coerceAtLeast(0)
        if (!force && lastSavedState[0] == chapterIdx && kotlin.math.abs(lastSavedState[1] - scrollY) < 8 && lastSavedState[2] == fontPx) {
            return
        }
        lastSavedState[0] = chapterIdx
        lastSavedState[1] = scrollY
        lastSavedState[2] = fontPx
        @Suppress("DEPRECATION")
        val contentPx = (wv.contentHeight * wv.scale).coerceAtLeast(0f)
        val maxScroll = (contentPx - wv.height).coerceAtLeast(0f)
        val fraction = if (maxScroll > 1f) (scrollY / maxScroll).coerceIn(0f, 1f) else 0f
        latestOnUpdateProgress(
            latestProgress.copy(
                epubChapterIndex = chapterIdx,
                epubScrollY = scrollY,
                epubScrollFraction = fraction,
                epubFontSizePx = fontPx,
            )
        )
    }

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

    LaunchedEffect(item.uriString) {
        loading = true
        errorMsg = null
        val loaded = withContext(Dispatchers.IO) {
            runCatching { loadEpubFromUri(context, item) }
        }
        loaded.onSuccess { epub ->
            if (!isActive) {
                withContext(Dispatchers.IO) { epub.zip.close() }
                return@LaunchedEffect
            }
            parsedEpub = epub
            if (epub.chapters.isEmpty()) {
                errorMsg = "未在 EPUB 中解析到可阅读章节"
                loading = false
            } else if (currentChapterIndex >= epub.chapters.size) {
                currentChapterIndex = 0
                pendingRestoreFraction = 0f
                pendingRestoreScrollY = 0
            }
        }.onFailure {
            errorMsg = "无法打开 EPUB 文件：${it.localizedMessage ?: "格式异常"}"
            loading = false
        }
    }

    // 每 2.5 秒自动记录章内阅读滚动位置
    LaunchedEffect(item.uriString, currentChapterIndex, fontSizePx) {
        while (true) {
            delay(2500L)
            val wv = webViewHolder[0]
            if (wv != null && !loading) {
                captureAndSaveScroll(wv, currentChapterIndex, fontSizePx)
            }
        }
    }

    DisposableEffect(item.uriString) {
        onDispose {
            val wv = webViewHolder[0]
            if (wv != null) {
                captureAndSaveScroll(wv, currentChapterIndex, fontSizePx, force = true)
                runCatching {
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                    wv.clearHistory()
                    wv.removeAllViews()
                    wv.destroy()
                }
                webViewHolder[0] = null
            }
            val zipToClose = parsedEpub?.zip
            parsedEpub = null
            if (zipToClose != null) {
                CoroutineScope(Dispatchers.IO).launch { zipToClose.close() }
            }
        }
    }

    val bgHex = remember(colors.background) { String.format("#%06X", 0xFFFFFF and colors.background.toArgb()) }
    val textHex = remember(colors.textPrimary) { String.format("#%06X", 0xFFFFFF and colors.textPrimary.toArgb()) }
    val accentHex = remember(colors.accentStrong) { String.format("#%06X", 0xFFFFFF and colors.accentStrong.toArgb()) }

    LaunchedEffect(parsedEpub, currentChapterIndex, fontSizePx, bgHex, textHex, accentHex) {
        val epub = parsedEpub ?: return@LaunchedEffect
        if (epub.chapters.isEmpty()) return@LaunchedEffect
        val safeIdx = currentChapterIndex.coerceIn(0, epub.chapters.lastIndex)
        val chapterPath = epub.chapters[safeIdx].zipEntryPath
        val chapterDir = chapterPath.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        val baseUrl = "$EPUB_BASE_PREFIX$chapterDir"
        val renderKey = "$safeIdx|$fontSizePx|$bgHex|$textHex|$accentHex"
        currentChapterPathState[0] = chapterPath
        loading = true
        val html = withContext(Dispatchers.IO) {
            val raw = epub.zip.readEntryText(chapterPath)
            injectOfflineReaderStyle(raw, bgHex, textHex, accentHex, fontSizePx)
        }
        loadedChapter = LoadedEpubChapter(key = renderKey, baseUrl = baseUrl, html = html)
        loading = false
        latestOnUpdateProgress(
            latestProgress.copy(
                epubChapterIndex = safeIdx,
                epubFontSizePx = fontSizePx,
            )
        )
    }

    val switchChapter: (Int) -> Unit = { newIndex ->
        val total = parsedEpub?.chapters?.size ?: 0
        if (total > 0) {
            val safe = newIndex.coerceIn(0, total - 1)
            if (safe != currentChapterIndex) {
                pendingRestoreFraction = 0f
                pendingRestoreScrollY = 0
                currentChapterIndex = safe
            }
        }
    }

    val adjustFontSize: (Int) -> Unit = { delta ->
        val wv = webViewHolder[0]
        if (wv != null) {
            @Suppress("DEPRECATION")
            val contentPx = (wv.contentHeight * wv.scale).coerceAtLeast(0f)
            val maxScroll = (contentPx - wv.height).coerceAtLeast(0f)
            if (maxScroll > 1f) {
                pendingRestoreFraction = (wv.scrollY / maxScroll).coerceIn(0f, 1f)
            }
        }
        fontSizePx = (fontSizePx + delta).coerceIn(14, 26)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // 顶部栏：返回 + 章节名 + 速记便签 + 字号调节 + 目录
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
                IconButton(onClick = { adjustFontSize(-2) }) {
                    Icon(Icons.Rounded.TextDecrease, contentDescription = "缩小字号", tint = colors.textSecondary)
                }
                IconButton(onClick = { adjustFontSize(+2) }) {
                    Icon(Icons.Rounded.TextIncrease, contentDescription = "增大字号", tint = colors.textSecondary)
                }
                IconButton(onClick = { showTocSheet = true }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        contentDescription = "目录",
                        tint = colors.textPrimary,
                    )
                }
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
                loading && loadedChapter == null -> {
                    CircularProgressIndicator(
                        color = colors.accent,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                loadedChapter != null && parsedEpub != null -> {
                    val epub = parsedEpub!!
                    val currentLoaded = loadedChapter!!

                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                webViewHolder[0] = this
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
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        val wv = view ?: return
                                        val frac = pendingRestoreFraction
                                        val savedY = pendingRestoreScrollY
                                        if (frac > 0.005f || savedY > 0) {
                                            pendingRestoreFraction = 0f
                                            pendingRestoreScrollY = 0
                                            wv.postDelayed(
                                                {
                                                    @Suppress("DEPRECATION")
                                                    val contentPx = (wv.contentHeight * wv.scale).coerceAtLeast(0f)
                                                    val maxScroll = (contentPx - wv.height).coerceAtLeast(0f)
                                                    val targetY = if (frac > 0.005f && maxScroll > 1f) {
                                                        (maxScroll * frac).roundToInt()
                                                    } else {
                                                        savedY
                                                    }
                                                    if (targetY > 0) {
                                                        wv.scrollTo(0, targetY)
                                                    }
                                                },
                                                120L,
                                            )
                                        }
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        val reqUri = request?.url ?: return true
                                        if (reqUri.host == EPUB_LOCAL_HOST) {
                                            val targetPath = normalizeZipPath(reqUri.path?.trimStart('/') ?: "")
                                            // 放行当前章节内部的脚注/锚点跳转（如 #note1）
                                            if (targetPath.equals(currentChapterPathState[0], ignoreCase = true) &&
                                                !reqUri.fragment.isNullOrBlank()
                                            ) {
                                                return false
                                            }
                                            val matchedIdx = epub.chapters.indexOfFirst {
                                                it.zipEntryPath.equals(targetPath, ignoreCase = true)
                                            }
                                            if (matchedIdx >= 0) {
                                                switchChapter(matchedIdx)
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
                                            val bytes = epub.zip.readEntryBytes(normalized, decodePathSafe(normalized))
                                            if (bytes != null) {
                                                return WebResourceResponse(
                                                    guessMimeType(normalized),
                                                    "UTF-8",
                                                    ByteArrayInputStream(bytes),
                                                )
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
                            webViewHolder[0] = webView
                            webView.setBackgroundColor(colors.background.toArgb())
                            if (webView.tag != currentLoaded.key) {
                                webView.tag = currentLoaded.key
                                webView.loadDataWithBaseURL(currentLoaded.baseUrl, currentLoaded.html, "text/html", "UTF-8", null)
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
                onClick = { switchChapter(currentChapterIndex - 1) },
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
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { showTocSheet = true }
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )

            OutlinedButton(
                onClick = { switchChapter(currentChapterIndex + 1) },
                enabled = currentChapterIndex < totalChapters - 1,
                shape = CircleShape,
            ) {
                Text("下一章")
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "下一章")
            }
        }
    }

    if (showTocSheet) {
        val chapters = parsedEpub?.chapters.orEmpty()
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTocSheet = false },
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
                    text = "目录（${chapters.size}）",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textBright,
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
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
                                    switchChapter(index)
                                    showTocSheet = false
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
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

private fun loadEpubFromUri(context: Context, item: VaultResourceItem): ParsedEpub {
    val target = VaultCodec.prepareCachedVaultFile(context, "vault_epub", "epub", item)
    val zip = ZipFile(target)
    return try {
        val opfPath = parseContainerOpfPath(zip) ?: error("找不到 META-INF/container.xml 中的 OPF 路径")
        val opfDir = opfPath.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        val chapters = parseOpfChapters(zip, opfPath, opfDir)
        ParsedEpub(zip = SafeEpubZip(zip), chapters = chapters)
    } catch (e: Throwable) {
        runCatching { zip.close() }
        throw e
    }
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
    val spineIds = ArrayList<String>()
    var ncxId: String? = null
    var navPath: String? = null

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
                        val properties = parser.getAttributeValue(null, "properties") ?: ""
                        if (!id.isNullOrBlank() && !href.isNullOrBlank()) {
                            val resolved = normalizeZipPath(opfDir + decodePathSafe(href))
                            manifestHrefs[id] = resolved
                            if (mediaType.contains("dtbncx", ignoreCase = true)) {
                                ncxId = id
                            }
                            if (properties.split(' ').any { it.equals("nav", ignoreCase = true) }) {
                                navPath = resolved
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

    // 同时兼容 EPUB 3 nav.xhtml 目录与 EPUB 2 toc.ncx 目录
    val navTitles = navPath?.let { path ->
        val dir = path.substringBeforeLast('/', "").let { d -> if (d.isEmpty()) "" else "$d/" }
        parseNavTitles(zip, path, dir)
    }.orEmpty()

    val ncxTitles = ncxId?.let { manifestHrefs[it] }?.let { ncxPath ->
        val dir = ncxPath.substringBeforeLast('/', "").let { d -> if (d.isEmpty()) "" else "$d/" }
        parseNcxTitles(zip, ncxPath, dir)
    }.orEmpty()

    return spineIds.mapIndexedNotNull { index, idref ->
        val path = manifestHrefs[idref] ?: return@mapIndexedNotNull null
        val title = navTitles[path]
            ?: ncxTitles[path]
            ?: "第 ${index + 1} 节"
        EpubChapter(title = title, zipEntryPath = path)
    }
}

/** 解析 EPUB 3 标准的 nav.xhtml 目录（`<nav epub:type="toc">` 内的 `<a href="...">`） */
private fun parseNavTitles(zip: ZipFile, navPath: String, navDir: String): Map<String, String> {
    val entry = zip.getEntry(navPath) ?: return emptyMap()
    val titles = LinkedHashMap<String, String>()
    runCatching {
        zip.getInputStream(entry).use { input ->
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(input, "UTF-8")
            var inTocNav = false
            var anyNavCaptured = false
            var currentHref: String? = null
            val textBuf = StringBuilder()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name.lowercase()
                        if (tag == "nav") {
                            val epubType = parser.getAttributeValue(null, "epub:type")
                                ?: parser.getAttributeValue(null, "type")
                                ?: ""
                            if (epubType.contains("toc", ignoreCase = true) || (!anyNavCaptured && epubType.isBlank())) {
                                inTocNav = true
                            }
                        } else if (inTocNav && tag == "a") {
                            currentHref = parser.getAttributeValue(null, "href")?.substringBefore('#')
                            textBuf.setLength(0)
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inTocNav && currentHref != null) {
                            textBuf.append(parser.text)
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = parser.name.lowercase()
                        if (tag == "a" && inTocNav && currentHref != null) {
                            val label = textBuf.toString().replace(Regex("\\s+"), " ").trim()
                            val href = currentHref!!.trim()
                            if (href.isNotBlank() && label.isNotBlank()) {
                                val resolved = normalizeZipPath(navDir + decodePathSafe(href))
                                titles.putIfAbsent(resolved, label)
                            }
                            currentHref = null
                        } else if (tag == "nav" && inTocNav) {
                            inTocNav = false
                            if (titles.isNotEmpty()) {
                                anyNavCaptured = true
                            }
                        }
                    }
                }
                event = parser.next()
            }
        }
    }
    return titles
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

private fun injectOfflineReaderStyle(
    rawHtml: String,
    bgHex: String,
    textHex: String,
    accentHex: String,
    fontSizePx: Int,
): String {
    val safeSize = fontSizePx.coerceIn(14, 26)
    val styleBlock = """
        <style>
        html, body {
            background-color: $bgHex !important;
            color: $textHex !important;
            font-size: ${safeSize}px !important;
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
