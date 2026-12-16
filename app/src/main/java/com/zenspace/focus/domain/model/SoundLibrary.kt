package com.zenspace.focus.domain.model

import android.content.Context
import androidx.annotation.RawRes
import com.zenspace.focus.R

enum class SoundCategory(val displayName: String) {
    NATURE("自然声"),
    MEDITATION("冥想音乐"),
}

data class SoundItem(
    val id: String,
    val displayName: String,
    val subtitle: String,
    @RawRes val rawResId: Int,
    val category: SoundCategory,
)

private data class MusicCreditMeta(
    val order: Int,
    val chineseName: String,
    val originalTitle: String,
    val author: String,
)

/**
 * 统一音源目录：
 * - 「自然声」来自 AmbientTrack 枚举（保持既有 11 首 id 与资源名不变）
 * - 「冥想音乐」在运行时自动扫描 R.raw 中以 music_ 开头的音频资源，
 *   并结合 assets/MUSIC_CREDITS.md（或 AUDIO_CREDITS.md）自动匹配中文名与作者信息，
 *   不写死曲目数量。
 */
object SoundLibrary {

    @Volatile
    private var cachedMeditation: List<SoundItem>? = null

    @Volatile
    private var cachedCreditsText: String? = null

    fun natureItems(): List<SoundItem> = AmbientTrack.entries.map { track ->
        SoundItem(
            id = track.id,
            displayName = track.displayName,
            subtitle = track.subtitle,
            rawResId = track.rawResId,
            category = SoundCategory.NATURE,
        )
    }

    fun meditationItems(context: Context): List<SoundItem> {
        cachedMeditation?.let { return it }
        val parsed = discoverMeditationItems(context.applicationContext)
        cachedMeditation = parsed
        return parsed
    }

    fun allItems(context: Context): List<SoundItem> {
        return natureItems() + meditationItems(context)
    }

    fun findByIdOrDefault(context: Context, id: String?): SoundItem {
        if (!id.isNullOrBlank()) {
            natureItems().firstOrNull { it.id == id }?.let { return it }
            meditationItems(context).firstOrNull { it.id == id }?.let { return it }
        }
        val fallback = AmbientTrack.RAIN
        return SoundItem(
            id = fallback.id,
            displayName = fallback.displayName,
            subtitle = fallback.subtitle,
            rawResId = fallback.rawResId,
            category = SoundCategory.NATURE,
        )
    }

    fun loadCreditsText(context: Context): String {
        cachedCreditsText?.let { return it }
        val text = runCatching {
            context.applicationContext.assets.open("AUDIO_CREDITS.md").bufferedReader().use { it.readText() }
        }.getOrElse {
            "音频来源说明文档未打包，请查看仓库根目录 AUDIO_CREDITS.md。"
        }
        cachedCreditsText = text
        return text
    }

    private fun discoverMeditationItems(context: Context): List<SoundItem> {
        val creditsByRawName = parseMusicCredits(context)
        val discovered = mutableListOf<Pair<Int, SoundItem>>()

        val rawFields = runCatching { R.raw::class.java.fields }.getOrDefault(emptyArray())
        for (field in rawFields) {
            val resName = field.name
            if (!resName.startsWith("music_")) continue
            val resId = runCatching { field.getInt(null) }.getOrDefault(0)
            if (resId == 0) continue

            val meta = creditsByRawName[resName]
            val title = meta?.chineseName?.takeIf { it.isNotBlank() } ?: formatFallbackTitle(resName)
            val subtitle = buildSubtitle(meta)
            val sortOrder = meta?.order ?: Int.MAX_VALUE
            discovered.add(
                sortOrder to SoundItem(
                    id = resName,
                    displayName = title,
                    subtitle = subtitle,
                    rawResId = resId,
                    category = SoundCategory.MEDITATION,
                )
            )
        }

        return discovered
            .sortedWith(compareBy<Pair<Int, SoundItem>> { it.first }.thenBy { it.second.id })
            .map { it.second }
    }

    private fun parseMusicCredits(context: Context): Map<String, MusicCreditMeta> {
        val rawText = runCatching {
            context.assets.open("MUSIC_CREDITS.md").bufferedReader().use { it.readText() }
        }.getOrElse {
            runCatching {
                context.assets.open("AUDIO_CREDITS.md").bufferedReader().use { it.readText() }
            }.getOrDefault("")
        }
        if (rawText.isBlank()) return emptyMap()

        val result = LinkedHashMap<String, MusicCreditMeta>()
        var order = 0
        rawText.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (!trimmed.startsWith("|")) return@forEach
            val cells = trimmed.trim('|').split("|").map { it.trim() }
            if (cells.size < 5) return@forEach
            // 匹配形如：| 暖流 | music_warm_drone.ogg | 144.0 s | 原曲名 | 作者 | ...
            val fileCell = cells[1]
            if (!fileCell.startsWith("music_")) return@forEach
            val rawName = fileCell.substringBeforeLast('.')
            val chineseName = cells[0]
            val originalTitle = cells.getOrNull(3).orEmpty()
            val author = cells.getOrNull(4).orEmpty()
            result[rawName] = MusicCreditMeta(
                order = order++,
                chineseName = chineseName,
                originalTitle = originalTitle,
                author = author,
            )
        }
        return result
    }

    private fun buildSubtitle(meta: MusicCreditMeta?): String {
        if (meta == null) return "冥想电子纯音乐 · 无缝循环"
        val parts = buildList {
            if (meta.author.isNotBlank()) add(meta.author)
            if (meta.originalTitle.isNotBlank()) add(meta.originalTitle)
        }
        return if (parts.isEmpty()) "冥想电子纯音乐" else parts.joinToString(" · ")
    }

    private fun formatFallbackTitle(rawName: String): String {
        return rawName.removePrefix("music_")
            .split('_')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part ->
                part.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
            .ifBlank { rawName }
    }
}
