package com.saveeditor.app

import kotlin.math.ln

// Peninjau read-only untuk file yang dipilih di penjelajah. Dipakai untuk menjawab
// "apa format save game ini?" sebelum ada profil, tanpa mengubah apa pun.
object FileInfo {
    private val SQLITE_MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.ISO_8859_1)

    fun kind(b: ByteArray): String {
        if (b.isEmpty()) return "Kosong"
        if (b.size >= SQLITE_MAGIC.size && b.copyOfRange(0, SQLITE_MAGIC.size).contentEquals(SQLITE_MAGIC)) {
            return "Database SQLite (tidak terenkripsi)"
        }
        if (b.size >= 4 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte() &&
            b[2] == 3.toByte() && b[3] == 4.toByte()
        ) {
            return "ZIP"
        }
        if (b.size >= 7 && String(b, 0, 7, Charsets.ISO_8859_1) == "UnityFS") return "Bundel Unity"
        if (printableRatio(b) >= 0.95) {
            val head = String(b, 0, minOf(b.size, 64), Charsets.UTF_8).trimStart('﻿', ' ', '\n', '\r', '\t')
            return when {
                head.startsWith("{") || head.startsWith("[") -> "JSON"
                head.startsWith("<") -> "XML"
                else -> "Teks"
            }
        }
        if (b.size >= 64 && entropy(b) >= 7.5) {
            return "Biner acak (kemungkinan terenkripsi atau terkompresi)"
        }
        return if (b.size >= 16) "Biner" else "Biner pendek"
    }

    fun describe(b: ByteArray): String {
        val sb = StringBuilder()
        sb.append("Ukuran: ").append(formatSize(b.size.toLong())).append('\n')
        sb.append("Jenis: ").append(kind(b)).append("\n\n")
        if (printableRatio(b) >= 0.95) {
            val text = String(b, 0, minOf(b.size, 1500), Charsets.UTF_8)
            sb.append(text)
            if (b.size > 1500) sb.append("\n...")
        } else {
            sb.append("64 byte pertama (hex):\n")
            sb.append(b.take(64).joinToString(" ") { "%02x".format(it.toInt() and 0xff) })
        }
        return sb.toString()
    }

    private fun printableRatio(b: ByteArray): Double {
        if (b.isEmpty()) return 1.0
        val n = minOf(b.size, 4096)
        var ok = 0
        for (i in 0 until n) {
            val v = b[i].toInt() and 0xff
            // Byte >= 0x80 dihitung wajar karena bisa bagian dari UTF-8.
            if (v == 9 || v == 10 || v == 13 || (v in 32..126) || v >= 0x80) ok++
        }
        return ok.toDouble() / n
    }

    private fun entropy(b: ByteArray): Double {
        val n = minOf(b.size, 4096)
        val counts = IntArray(256)
        for (i in 0 until n) counts[b[i].toInt() and 0xff]++
        var h = 0.0
        for (c in counts) {
            if (c == 0) continue
            val p = c.toDouble() / n
            h -= p * (ln(p) / ln(2.0))
        }
        return h
    }
}
