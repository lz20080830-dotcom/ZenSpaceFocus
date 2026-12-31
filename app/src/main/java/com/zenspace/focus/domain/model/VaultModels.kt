package com.zenspace.focus.domain.model

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class VaultFileType(val displayName: String) {
    PDF("PDF"),
    TXT("TXT"),
    EPUB("EPUB"),
    VIDEO("视频"),
    ;

    val isVideo: Boolean
        get() = this == VIDEO
}

data class VaultResourceItem(
    val uriString: String,
    val displayName: String,
    val mimeType: String,
    val fileType: VaultFileType,
    val sizeBytes: Long = 0L,
) {
    val uri: Uri
        get() = Uri.parse(uriString)
}

data class VaultProgress(
    val pdfPage: Int = 0,
    val txtByteOffset: Long = 0L,
    val txtFontSizeSp: Float = 17f,
    val txtCharset: String = "",
    val epubChapterIndex: Int = 0,
    val epubScrollY: Int = 0,
    val epubScrollFraction: Float = 0f,
    val epubFontSizePx: Int = 17,
    val videoPositionMs: Long = 0L,
    val videoSpeed: Float = 1.0f,
)

object VaultCodec {

    private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "m4v", "avi", "3gp", "ts")

    fun detectFileType(displayName: String, mimeType: String?): VaultFileType? {
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val mime = mimeType?.lowercase().orEmpty()
        return when {
            ext == "pdf" || mime == "application/pdf" -> VaultFileType.PDF
            ext == "txt" || mime.startsWith("text/plain") -> VaultFileType.TXT
            ext == "epub" || mime == "application/epub+zip" -> VaultFileType.EPUB
            ext in VIDEO_EXTENSIONS || mime.startsWith("video/") -> VaultFileType.VIDEO
            else -> null
        }
    }

    fun queryMeta(context: Context, uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "未命名资料"
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
            }
        }
        return name to size
    }

    /** 复用或按需流式拷贝资料到本地缓存，避免重复全量复制大书 */
    fun prepareCachedVaultFile(
        context: Context,
        subDir: String,
        extension: String,
        item: VaultResourceItem,
    ): File {
        val dir = File(context.cacheDir, subDir).apply { mkdirs() }
        val key = "${item.uriString.hashCode().toUInt().toString(16)}_${item.sizeBytes}"
        val target = File(dir, "$key.$extension")
        if (target.exists() && target.length() > 0L && (item.sizeBytes <= 0L || target.length() == item.sizeBytes)) {
            return target
        }
        val tmp = File(dir, "$key.$extension.tmp")
        context.contentResolver.openInputStream(item.uri)?.use { input ->
            tmp.outputStream().use { output ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                }
            }
        } ?: error("无法打开文件流")
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        return target
    }

    /** 专注结束后自动清理资料匣本地临时缓存，防止长期累积占满存储 */
    fun cleanVaultCaches(context: Context) {
        listOf("vault_txt", "vault_epub").forEach { subDir ->
            runCatching {
                val dir = File(context.cacheDir, subDir)
                if (dir.exists()) {
                    dir.listFiles()?.forEach { file -> runCatching { file.delete() } }
                }
            }
        }
    }

    fun encodeItems(items: List<VaultResourceItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            val obj = JSONObject()
            obj.put("uri", item.uriString)
            obj.put("name", item.displayName)
            obj.put("mime", item.mimeType)
            obj.put("type", item.fileType.name)
            obj.put("size", item.sizeBytes)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeItems(raw: String?): List<VaultResourceItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val uri = obj.optString("uri").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name").ifBlank { "未命名资料" }
                    val mime = obj.optString("mime")
                    val type = runCatching { VaultFileType.valueOf(obj.optString("type")) }.getOrNull() ?: continue
                    val size = obj.optLong("size", 0L)
                    add(
                        VaultResourceItem(
                            uriString = uri,
                            displayName = name,
                            mimeType = mime,
                            fileType = type,
                            sizeBytes = size,
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeProgressMap(map: Map<String, VaultProgress>): String {
        val root = JSONObject()
        map.forEach { (uri, p) ->
            val obj = JSONObject()
            obj.put("pdfPage", p.pdfPage)
            obj.put("txtByteOffset", p.txtByteOffset)
            obj.put("txtFontSizeSp", p.txtFontSizeSp.toDouble())
            if (p.txtCharset.isNotBlank()) obj.put("txtCharset", p.txtCharset)
            obj.put("epubChapterIndex", p.epubChapterIndex)
            obj.put("epubScrollY", p.epubScrollY)
            obj.put("epubScrollFraction", p.epubScrollFraction.toDouble())
            obj.put("epubFontSizePx", p.epubFontSizePx)
            obj.put("videoPositionMs", p.videoPositionMs)
            obj.put("videoSpeed", p.videoSpeed.toDouble())
            root.put(uri, obj)
        }
        return root.toString()
    }

    fun decodeProgressMap(raw: String?): Map<String, VaultProgress> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = LinkedHashMap<String, VaultProgress>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val uri = keys.next()
                val obj = root.optJSONObject(uri) ?: continue
                result[uri] = VaultProgress(
                    pdfPage = obj.optInt("pdfPage", 0).coerceAtLeast(0),
                    txtByteOffset = obj.optLong("txtByteOffset", 0L).coerceAtLeast(0L),
                    txtFontSizeSp = obj.optDouble("txtFontSizeSp", 17.0).toFloat().coerceIn(13f, 28f),
                    txtCharset = obj.optString("txtCharset", ""),
                    epubChapterIndex = obj.optInt("epubChapterIndex", 0).coerceAtLeast(0),
                    epubScrollY = obj.optInt("epubScrollY", 0).coerceAtLeast(0),
                    epubScrollFraction = obj.optDouble("epubScrollFraction", 0.0).toFloat().coerceIn(0f, 1f),
                    epubFontSizePx = obj.optInt("epubFontSizePx", 17).coerceIn(14, 26),
                    videoPositionMs = obj.optLong("videoPositionMs", 0L).coerceAtLeast(0L),
                    videoSpeed = obj.optDouble("videoSpeed", 1.0).toFloat().coerceIn(0.5f, 2.0f),
                )
            }
            result
        }.getOrDefault(emptyMap())
    }
}
