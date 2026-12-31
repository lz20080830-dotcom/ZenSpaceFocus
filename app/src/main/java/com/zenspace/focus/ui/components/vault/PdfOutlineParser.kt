package com.zenspace.focus.ui.components.vault

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

data class PdfOutlineItem(
    val title: String,
    val pageIndex: Int,
    val depth: Int,
)

/**
 * 零第三方依赖的轻量级 PDF 目录（Outlines / 书签）解析器：
 * - 流式扫描 PDF 对象字典并跳过 `stream ... endstream` 二进制图像块，
 *   即使是上百 MB 的扫描版 PDF 也仅占用极少内存，不会 OOM
 * - 支持 UTF-16BE (`<FEFF...>`, `(\376\377...)`)、UTF-8 与标准 PDF 字符串解码
 * - 自动将 `/Dest` 或 `/A << /S /GoTo /D ... >>` 中的页面对象号映射为 0-based 页码
 */
object PdfOutlineParser {

    private data class RawObj(
        val objNum: Int,
        val dict: String,
    )

    fun extractOutlines(context: Context, uri: Uri, pageCount: Int): List<PdfOutlineItem> {
        if (pageCount <= 0) return emptyList()
        return runCatching {
            val objects = scanRelevantObjects(context, uri)
            if (objects.isEmpty()) return emptyList()

            val pageObjToIndex = buildPageIndexMap(objects, pageCount)
            val outlineRootObjNum = findOutlineRootObjNum(objects) ?: return emptyList()
            val rootObj = objects[outlineRootObjNum] ?: return emptyList()
            val firstChild = extractRef(rootObj.dict, "/First") ?: return emptyList()

            val result = ArrayList<PdfOutlineItem>()
            val visited = HashSet<Int>()
            traverseOutline(
                startObjNum = firstChild,
                depth = 0,
                objects = objects,
                pageObjToIndex = pageObjToIndex,
                pageCount = pageCount,
                visited = visited,
                out = result,
            )
            result
        }.getOrDefault(emptyList())
    }

    /**
     * 顺序流式读取 PDF，只保留可能包含 Catalog / Pages / Page / Outline 的非流对象字典，
     * 跳过 `stream ... endstream` 二进制数据块。
     */
    private fun scanRelevantObjects(context: Context, uri: Uri): Map<Int, RawObj> {
        val objects = LinkedHashMap<Int, RawObj>()
        val input = context.contentResolver.openInputStream(uri) ?: return emptyMap()
        BufferedInputStream(input, 64 * 1024).use { bis ->
            val lineBuf = ByteArrayOutputStream(256)
            var currentObjNum: Int? = null
            val objText = StringBuilder()
            var inStream = false

            while (true) {
                lineBuf.reset()
                var b = bis.read()
                if (b == -1) break
                while (b != -1 && b != '\n'.code && b != '\r'.code) {
                    if (lineBuf.size() < 8192) {
                        lineBuf.write(b)
                    }
                    b = bis.read()
                }
                if (b == '\r'.code) {
                    bis.mark(1)
                    val next = bis.read()
                    if (next != '\n'.code && next != -1) {
                        bis.reset()
                    }
                }
                val line = lineBuf.toString(StandardCharsets.ISO_8859_1.name())

                if (inStream) {
                    if (line.contains("endstream")) {
                        inStream = false
                    }
                    continue
                }

                if (currentObjNum == null) {
                    val trimmed = line.trim()
                    if (trimmed.endsWith(" obj") || trimmed.contains(" obj ")) {
                        val parsed = parseObjHeader(trimmed)
                        if (parsed != null) {
                            currentObjNum = parsed
                            objText.setLength(0)
                            val afterObj = trimmed.substringAfter("obj", "")
                            if (afterObj.contains("endobj")) {
                                maybeStoreObj(parsed, afterObj.substringBefore("endobj"), objects)
                                currentObjNum = null
                            } else {
                                objText.append(afterObj).append('\n')
                            }
                        }
                    }
                } else {
                    if (line.trim() == "stream" || line.contains(">>stream") || line.endsWith(" stream")) {
                        if (line.contains(">>stream")) {
                            objText.append(line.substringBefore("stream")).append('\n')
                        }
                        inStream = true
                        continue
                    }
                    if (line.contains("endobj")) {
                        objText.append(line.substringBefore("endobj"))
                        maybeStoreObj(currentObjNum, objText.toString(), objects)
                        currentObjNum = null
                        objText.setLength(0)
                    } else if (objText.length < 16_384) {
                        objText.append(line).append('\n')
                    }
                }
            }
        }
        return objects
    }

    private fun parseObjHeader(line: String): Int? {
        val parts = line.split(' ', '\t').filter { it.isNotEmpty() }
        if (parts.size < 3 || parts[2] != "obj") return null
        val objNum = parts[0].toIntOrNull() ?: return null
        parts[1].toIntOrNull() ?: return null
        return objNum
    }

    private fun maybeStoreObj(objNum: Int, body: String, out: MutableMap<Int, RawObj>) {
        if (body.contains("/Outlines") ||
            body.contains("/Title") ||
            body.contains("/First") ||
            body.contains("/Next") ||
            body.contains("/Type /Pages") ||
            body.contains("/Type/Pages") ||
            body.contains("/Type /Page") ||
            body.contains("/Type/Page") ||
            body.contains("/Type /Catalog") ||
            body.contains("/Type/Catalog") ||
            body.contains("/GoTo")
        ) {
            out[objNum] = RawObj(objNum, body)
        }
    }

    private fun findOutlineRootObjNum(objects: Map<Int, RawObj>): Int? {
        for (obj in objects.values) {
            if (obj.dict.contains("/Outlines")) {
                val ref = extractRef(obj.dict, "/Outlines")
                if (ref != null) return ref
            }
        }
        for (obj in objects.values) {
            if ((obj.dict.contains("/Type /Outlines") || obj.dict.contains("/Type/Outlines")) &&
                obj.dict.contains("/First")
            ) {
                return obj.objNum
            }
        }
        return null
    }

    private fun buildPageIndexMap(objects: Map<Int, RawObj>, pageCount: Int): Map<Int, Int> {
        val catalog = objects.values.firstOrNull {
            it.dict.contains("/Type /Catalog") || it.dict.contains("/Type/Catalog") || it.dict.contains("/Pages ")
        }
        val rootPagesObj = catalog?.let { extractRef(it.dict, "/Pages") }
        val orderedPageObjs = ArrayList<Int>(pageCount)
        if (rootPagesObj != null) {
            collectPagesFromTree(rootPagesObj, objects, HashSet(), orderedPageObjs)
        }
        if (orderedPageObjs.isEmpty()) {
            // 兜底：按对象出现顺序收集所有 /Type /Page（排除 /Pages）
            for (obj in objects.values) {
                val isPages = obj.dict.contains("/Type /Pages") || obj.dict.contains("/Type/Pages")
                val isPage = !isPages && (obj.dict.contains("/Type /Page") || obj.dict.contains("/Type/Page"))
                if (isPage) {
                    orderedPageObjs.add(obj.objNum)
                }
            }
        }
        val map = HashMap<Int, Int>(orderedPageObjs.size)
        orderedPageObjs.forEachIndexed { index, objNum ->
            map[objNum] = index
        }
        return map
    }

    private fun collectPagesFromTree(
        nodeObjNum: Int,
        objects: Map<Int, RawObj>,
        visited: MutableSet<Int>,
        out: MutableList<Int>,
    ) {
        if (!visited.add(nodeObjNum)) return
        val obj = objects[nodeObjNum] ?: return
        val kidsIdx = obj.dict.indexOf("/Kids")
        if (kidsIdx >= 0) {
            val openBracket = obj.dict.indexOf('[', kidsIdx)
            val closeBracket = if (openBracket >= 0) obj.dict.indexOf(']', openBracket) else -1
            if (openBracket >= 0 && closeBracket > openBracket) {
                val kidsContent = obj.dict.substring(openBracket + 1, closeBracket)
                val refRegex = Regex("""(\d+)\s+\d+\s+R""")
                refRegex.findAll(kidsContent).forEach { m ->
                    val childObj = m.groupValues[1].toIntOrNull() ?: return@forEach
                    val child = objects[childObj]
                    if (child != null && child.dict.contains("/Kids")) {
                        collectPagesFromTree(childObj, objects, visited, out)
                    } else {
                        out.add(childObj)
                    }
                }
                return
            }
        }
        val isPages = obj.dict.contains("/Type /Pages") || obj.dict.contains("/Type/Pages")
        if (!isPages) {
            out.add(nodeObjNum)
        }
    }

    private fun traverseOutline(
        startObjNum: Int,
        depth: Int,
        objects: Map<Int, RawObj>,
        pageObjToIndex: Map<Int, Int>,
        pageCount: Int,
        visited: MutableSet<Int>,
        out: MutableList<PdfOutlineItem>,
    ) {
        var current: Int? = startObjNum
        while (current != null && out.size < 2000) {
            if (!visited.add(current)) break
            val obj = objects[current] ?: break
            val title = extractTitle(obj.dict)?.trim().orEmpty()
            val pageIdx = resolveDestPageIndex(obj.dict, objects, pageObjToIndex, pageCount)
            if (title.isNotBlank() && pageIdx != null) {
                out.add(
                    PdfOutlineItem(
                        title = title,
                        pageIndex = pageIdx.coerceIn(0, pageCount - 1),
                        depth = depth.coerceAtMost(3),
                    )
                )
            }
            val firstChild = extractRef(obj.dict, "/First")
            if (firstChild != null) {
                traverseOutline(
                    startObjNum = firstChild,
                    depth = depth + 1,
                    objects = objects,
                    pageObjToIndex = pageObjToIndex,
                    pageCount = pageCount,
                    visited = visited,
                    out = out,
                )
            }
            current = extractRef(obj.dict, "/Next")
        }
    }

    private fun resolveDestPageIndex(
        dict: String,
        objects: Map<Int, RawObj>,
        pageObjToIndex: Map<Int, Int>,
        pageCount: Int,
    ): Int? {
        // 1. 直接 /Dest [pageObj 0 R ...] 或 /D [pageObj 0 R ...]
        extractDestArrayPageIndex(dict, "/Dest", pageObjToIndex, pageCount)?.let { return it }
        extractDestArrayPageIndex(dict, "/D", pageObjToIndex, pageCount)?.let { return it }

        // 2. /A 间接引用 GoTo Action 对象
        val actionRef = extractRef(dict, "/A")
        if (actionRef != null) {
            val actionObj = objects[actionRef]
            if (actionObj != null) {
                extractDestArrayPageIndex(actionObj.dict, "/D", pageObjToIndex, pageCount)?.let { return it }
            }
        }
        return null
    }

    private fun extractDestArrayPageIndex(
        dict: String,
        key: String,
        pageObjToIndex: Map<Int, Int>,
        pageCount: Int,
    ): Int? {
        val idx = dict.indexOf(key)
        if (idx < 0) return null
        val after = dict.substring(idx + key.length).trimStart()
        if (!after.startsWith("[")) return null
        val close = after.indexOf(']')
        if (close <= 1) return null
        val inner = after.substring(1, close).trim()
        val refMatch = Regex("""^(\d+)\s+\d+\s+R""").find(inner)
        if (refMatch != null) {
            val pageObjNum = refMatch.groupValues[1].toIntOrNull() ?: return null
            return pageObjToIndex[pageObjNum]
        }
        val directPage = Regex("""^(\d+)""").find(inner)?.groupValues?.get(1)?.toIntOrNull()
        if (directPage != null && directPage in 0 until pageCount) {
            return directPage
        }
        return null
    }

    private fun extractRef(dict: String, key: String): Int? {
        val pattern = Regex("""${Regex.escape(key)}\s+(\d+)\s+\d+\s+R""")
        return pattern.find(dict)?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun extractTitle(dict: String): String? {
        val idx = dict.indexOf("/Title")
        if (idx < 0) return null
        var pos = idx + "/Title".length
        while (pos < dict.length && dict[pos].isWhitespace()) pos++
        if (pos >= dict.length) return null

        return when (dict[pos]) {
            '<' -> {
                val end = dict.indexOf('>', pos + 1)
                if (end <= pos + 1) null else decodeHexPdfString(dict.substring(pos + 1, end))
            }
            '(' -> decodeLiteralPdfString(dict, pos + 1)
            else -> null
        }
    }

    private fun decodeHexPdfString(hexRaw: String): String {
        val cleaned = hexRaw.filter { !it.isWhitespace() }
        val padded = if (cleaned.length % 2 == 1) "${cleaned}0" else cleaned
        val bytes = ByteArray(padded.length / 2) { i ->
            padded.substring(i * 2, i * 2 + 2).toIntOrNull(16)?.toByte() ?: 0
        }
        return decodePdfBytes(bytes)
    }

    private fun decodeLiteralPdfString(dict: String, start: Int): String {
        val out = ByteArrayOutputStream()
        var i = start
        var parenDepth = 1
        while (i < dict.length && parenDepth > 0) {
            val c = dict[i]
            when (c) {
                '\\' -> {
                    if (i + 1 >= dict.length) break
                    val next = dict[i + 1]
                    when (next) {
                        'n' -> { out.write('\n'.code); i += 2 }
                        'r' -> { out.write('\r'.code); i += 2 }
                        't' -> { out.write('\t'.code); i += 2 }
                        'b' -> { out.write('\b'.code); i += 2 }
                        'f' -> { out.write(0x0C); i += 2 }
                        '(', ')', '\\' -> { out.write(next.code); i += 2 }
                        '\r', '\n' -> {
                            i += 2
                            if (next == '\r' && i < dict.length && dict[i] == '\n') i++
                        }
                        in '0'..'7' -> {
                            var oct = 0
                            var digits = 0
                            var j = i + 1
                            while (j < dict.length && digits < 3 && dict[j] in '0'..'7') {
                                oct = (oct shl 3) + (dict[j] - '0')
                                j++
                                digits++
                            }
                            out.write(oct and 0xFF)
                            i = j
                        }
                        else -> { out.write(next.code); i += 2 }
                    }
                }
                '(' -> {
                    parenDepth++
                    out.write('('.code)
                    i++
                }
                ')' -> {
                    parenDepth--
                    if (parenDepth > 0) out.write(')'.code)
                    i++
                }
                else -> {
                    out.write(c.code and 0xFF)
                    i++
                }
            }
        }
        return decodePdfBytes(out.toByteArray())
    }

    private fun decodePdfBytes(bytes: ByteArray): String {
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
        }
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
        }
        return String(bytes, StandardCharsets.UTF_8)
    }
}
