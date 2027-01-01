package com.zenspace.focus

import com.zenspace.focus.ui.components.vault.detectTxtCharset
import com.zenspace.focus.ui.components.vault.readTxtChunk
import com.zenspace.focus.ui.components.vault.scanChaptersByteAccurate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.charset.Charset

class TxtVaultReaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun crlfUtf8_scanOffsetsMatchExactBytes() {
        val file = tempFolder.newFile("novel_utf8.txt")
        val content = "序言内容\r\n第一章 初逢\r\n青石巷口雨初歇。\r\n第二章 远行\r\n山高路远。"
        file.writeBytes(content.toByteArray(Charsets.UTF_8))

        assertEquals("UTF-8", detectTxtCharset(file))
        val chapters = scanChaptersByteAccurate(file, Charsets.UTF_8)
        assertEquals(2, chapters.size)
        assertEquals("第一章 初逢", chapters[0].title)
        assertEquals("第二章 远行", chapters[1].title)

        val (ch2Text, _) = readTxtChunk(file, chapters[1].byteOffset, Charsets.UTF_8)
        assertTrue("Chapter 2 offset should start at 第二章, got: $ch2Text", ch2Text.startsWith("第二章 远行"))
    }

    @Test
    fun utf16Le_trailingChapterWithoutNewline_isDetected() {
        val file = tempFolder.newFile("novel_utf16le.txt")
        val bom = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
        val body = "第一章 起点\r\n正文内容\r\n第二章 终章".toByteArray(Charsets.UTF_16LE)
        file.writeBytes(bom + body)

        assertEquals("UTF-16LE", detectTxtCharset(file))
        val chapters = scanChaptersByteAccurate(file, Charsets.UTF_16LE)
        assertEquals(2, chapters.size)
        assertEquals("第二章 终章", chapters[1].title)
    }

    @Test
    fun gb18030_longLineWithoutNewlines_neverSplitsMultibyteChar() {
        val gb = Charset.forName("GB18030")
        val file = tempFolder.newFile("novel_gb18030.txt")
        // 制造超 5120 字节、单行无换行的纯中文文本，测试奇数偏移边界截断
        val rawText = "A" + "禅静空间专注读书".repeat(800)
        file.writeBytes(rawText.toByteArray(gb))

        assertEquals("GB18030", detectTxtCharset(file))
        val (chunk1, next1) = readTxtChunk(file, 0L, gb)
        val (chunk2, _) = readTxtChunk(file, next1, gb)
        assertFalse("Chunk 1 should not contain replacement char", chunk1.contains('\uFFFD'))
        assertFalse("Chunk 2 should not contain replacement char", chunk2.contains('\uFFFD'))
        assertTrue("Combined chunks should preserve exact text", (chunk1 + chunk2).startsWith(rawText.take(chunk1.length + 50)))
    }
}
