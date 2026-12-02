package com.saveeditor.app

import android.content.Context
import android.os.ParcelFileDescriptor
import java.io.File
import kotlin.system.exitProcess

// Berjalan di proses Shizuku, bukan di proses apk. Semua fungsi menelan error dan
// mengembalikan null/false/-1, karena exception biasa tidak sampai rapi ke pemanggil lewat binder.
class FileService() : IFileService.Stub() {
    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : this()

    override fun destroy() {
        exitProcess(0)
    }

    override fun uid(): Int = android.os.Process.myUid()

    override fun list(path: String): Array<String>? {
        return try {
            val items = File(path).listFiles() ?: return null
            items.map { if (it.isDirectory) it.name + "/" else it.name }.toTypedArray()
        } catch (e: Throwable) {
            null
        }
    }

    override fun size(path: String): Long {
        return try {
            val f = File(path)
            if (f.isFile) f.length() else -1L
        } catch (e: Throwable) {
            -1L
        }
    }

    override fun open(path: String, write: Boolean): ParcelFileDescriptor? {
        return try {
            val mode = if (write) {
                ParcelFileDescriptor.MODE_WRITE_ONLY or
                    ParcelFileDescriptor.MODE_CREATE or
                    ParcelFileDescriptor.MODE_TRUNCATE
            } else {
                ParcelFileDescriptor.MODE_READ_ONLY
            }
            ParcelFileDescriptor.open(File(path), mode)
        } catch (e: Throwable) {
            null
        }
    }

    override fun rename(from: String, to: String): Boolean {
        return try {
            File(from).renameTo(File(to))
        } catch (e: Throwable) {
            false
        }
    }

    override fun delete(path: String): Boolean {
        return try {
            File(path).delete()
        } catch (e: Throwable) {
            false
        }
    }
}
