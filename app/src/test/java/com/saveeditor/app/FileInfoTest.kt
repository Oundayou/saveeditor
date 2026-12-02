package com.saveeditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class FileInfoTest {
    @Test
    fun detectsJsonXmlAndText() {
        assertEquals("JSON", FileInfo.kind("{\"a\":1}".toByteArray()))
        assertEquals("JSON", FileInfo.kind("﻿ [1,2]".toByteArray()))
        assertEquals("XML", FileInfo.kind("<?xml version=\"1.0\"?><SaveGame/>".toByteArray()))
        assertEquals("Teks", FileInfo.kind("halo dunia".toByteArray()))
        assertEquals("Kosong", FileInfo.kind(ByteArray(0)))
    }

    @Test
    fun detectsSqliteAndZip() {
        val sqlite = "SQLite format 3\u0000".toByteArray(Charsets.ISO_8859_1) + ByteArray(100)
        assertTrue(FileInfo.kind(sqlite).startsWith("Database SQLite"))
        assertEquals("ZIP", FileInfo.kind(byteArrayOf(0x50, 0x4b, 3, 4, 0, 0, 0, 0)))
    }

    @Test
    fun randomBytesLookEncrypted() {
        val b = ByteArray(2048)
        Random(42).nextBytes(b)
        assertTrue(FileInfo.kind(b).contains("terenkripsi"))
    }

    @Test
    fun describeShowsSizeAndHexForBinary() {
        val b = ByteArray(200) { (it + 128).toByte() }
        val text = FileInfo.describe(b)
        assertTrue(text.contains("200 B"))
        assertTrue(text.contains("hex"))
    }

    @Test
    fun describeTruncatesLongText() {
        val text = FileInfo.describe("a".repeat(5000).toByteArray())
        assertTrue(text.endsWith("..."))
    }
}
