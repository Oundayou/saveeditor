package com.saveeditor.app

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

enum class RootState { UNKNOWN, READY, DENIED, UNAVAILABLE }

// Jalur root lewat `su -c`. Dipakai untuk /data/data. Di vphonegaga perilakunya belum terbukti
// (T6): `probe()` melaporkan apa adanya supaya hasil tes di HP jelas.
class RootFs : RemoteFs {
    private class Out(val code: Int, val out: ByteArray, val err: String)

    private fun run(cmd: String, input: ByteArray? = null, timeoutSec: Long = 30): Out {
        val p = ProcessBuilder("su", "-c", cmd).start()
        val outBuf = ByteArrayOutputStream()
        val errBuf = ByteArrayOutputStream()
        val tOut = thread { try { p.inputStream.copyTo(outBuf) } catch (_: IOException) { } }
        val tErr = thread { try { p.errorStream.copyTo(errBuf) } catch (_: IOException) { } }
        try {
            if (input != null) p.outputStream.write(input)
        } catch (_: IOException) {
        }
        try {
            p.outputStream.close()
        } catch (_: IOException) {
        }
        if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) {
            p.destroy()
            ioFail("Perintah root kehabisan waktu")
        }
        tOut.join()
        tErr.join()
        return Out(p.exitValue(), outBuf.toByteArray(), errBuf.toString("UTF-8"))
    }

    private fun q(s: String) = PathPolicy.shQuote(s)

    override fun list(path: String): List<FileEntry> {
        val r = run("ls -1Ap -- " + q(path))
        if (r.code != 0) ioFail("Tidak bisa membuka folder: " + r.err.trim())
        return PathPolicy.parseLs(String(r.out, Charsets.UTF_8))
    }

    override fun read(path: String): ByteArray {
        val r = run("cat -- " + q(path))
        if (r.code != 0) ioFail("Tidak bisa membaca file: " + r.err.trim())
        return r.out
    }

    override fun write(path: String, bytes: ByteArray) {
        val file = q(path)
        val tmp = q(path + ".saveeditor.tmp")

        // Pemilik dan izin file asli dicatat dulu, supaya game tetap bisa membaca hasil tulis.
        val st = run("stat -c '%u:%g %a' -- $file")
        if (st.code != 0) ioFail("File asli tidak ditemukan: " + st.err.trim())
        val meta = String(st.out, Charsets.UTF_8).trim()
        if (!Regex("^\\d+:\\d+ [0-7]{3,4}$").matches(meta)) ioFail("Pemilik file tidak terbaca: $meta")
        val owner = meta.substringBefore(' ')
        val mode = meta.substringAfter(' ')

        val w = run("cat > $tmp", bytes)
        if (w.code != 0) {
            run("rm -f -- $tmp")
            ioFail("Gagal menulis salinan: " + w.err.trim())
        }
        val back = run("cat -- $tmp")
        if (back.code != 0 || !back.out.contentEquals(bytes)) {
            run("rm -f -- $tmp")
            ioFail("Verifikasi salinan gagal. File asli tidak diubah.")
        }
        val fin = run("chown $owner $tmp && chmod $mode $tmp && mv -f -- $tmp $file")
        if (fin.code != 0) {
            run("rm -f -- $tmp")
            ioFail("Gagal menimpa file asli: " + fin.err.trim())
        }
        // Label SELinux dikembalikan ke aslinya. Kalau perintahnya tidak ada, abaikan.
        run("restorecon -- $file")
    }

    companion object {
        fun probe(): RootState {
            return try {
                val p = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
                p.outputStream.close()
                val out = p.inputStream.readBytes().toString(Charsets.UTF_8)
                if (!p.waitFor(20, TimeUnit.SECONDS)) {
                    p.destroy()
                    RootState.DENIED
                } else if (out.contains("uid=0")) {
                    RootState.READY
                } else {
                    RootState.DENIED
                }
            } catch (e: IOException) {
                RootState.UNAVAILABLE
            }
        }
    }
}
