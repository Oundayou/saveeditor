package com.saveeditor.app

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import rikka.shizuku.Shizuku
import java.io.IOException

enum class ShizukuState { NOT_RUNNING, NEED_PERMISSION, READY }

// Sisi apk untuk Shizuku: cek status, minta izin, dan sambung ke FileService.
object ShizukuLink {
    @Volatile
    private var service: IFileService? = null
    private var binding = false
    private var listening = false
    private var onChange: (() -> Unit)? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = if (binder != null && binder.pingBinder()) IFileService.Stub.asInterface(binder) else null
            binding = false
            onChange?.invoke()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            binding = false
            onChange?.invoke()
        }
    }

    // Dipanggil sekali saat layar jalur akses dibuka. `changed` dipanggil setiap status berubah.
    fun listen(changed: () -> Unit) {
        onChange = changed
        if (listening) return
        listening = true
        try {
            Shizuku.addBinderReceivedListenerSticky { onChange?.invoke() }
            Shizuku.addBinderDeadListener {
                service = null
                binding = false
                onChange?.invoke()
            }
            Shizuku.addRequestPermissionResultListener { _, _ -> onChange?.invoke() }
        } catch (_: Throwable) {
        }
    }

    fun state(): ShizukuState {
        return try {
            if (!Shizuku.pingBinder()) {
                ShizukuState.NOT_RUNNING
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                ShizukuState.READY
            } else {
                ShizukuState.NEED_PERMISSION
            }
        } catch (_: Throwable) {
            ShizukuState.NOT_RUNNING
        }
    }

    fun requestPermission() {
        try {
            Shizuku.requestPermission(1001)
        } catch (_: Throwable) {
        }
    }

    fun bind(context: Context) {
        if (service != null || binding || state() != ShizukuState.READY) return
        binding = true
        try {
            val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, FileService::class.java.name))
                .daemon(false)
                .processNameSuffix("fs")
                .version(1)
            Shizuku.bindUserService(args, connection)
        } catch (_: Throwable) {
            binding = false
        }
    }

    // null kalau layanan belum tersambung.
    fun fs(): RemoteFs? = service?.let { ShizukuFs(it) }

    // "shell" atau "root", tergantung cara Shizuku dijalankan.
    fun identity(): String? {
        return try {
            when (service?.uid()) {
                null -> null
                0 -> "root"
                2000 -> "shell"
                else -> "uid " + service?.uid()
            }
        } catch (_: Throwable) {
            null
        }
    }
}

class ShizukuFs(private val svc: IFileService) : RemoteFs {
    override fun list(path: String): List<FileEntry> {
        val names = svc.list(path) ?: ioFail("Tidak bisa membuka folder lewat Shizuku")
        return PathPolicy.parseLs(names.joinToString("\n"))
    }

    override fun read(path: String): ByteArray {
        val pfd = svc.open(path, false) ?: ioFail("Tidak bisa membaca file lewat Shizuku")
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
    }

    override fun write(path: String, bytes: ByteArray) {
        if (svc.size(path) < 0) ioFail("File asli tidak ditemukan")
        val tmp = path + ".saveeditor.tmp"

        val out = svc.open(tmp, true) ?: ioFail("Tidak bisa membuat salinan sementara")
        try {
            ParcelFileDescriptor.AutoCloseOutputStream(out).use { it.write(bytes) }
        } catch (e: IOException) {
            svc.delete(tmp)
            ioFail("Gagal menulis salinan: " + e.message)
        }

        val back = try {
            read(tmp)
        } catch (e: IOException) {
            svc.delete(tmp)
            throw e
        }
        if (!back.contentEquals(bytes)) {
            svc.delete(tmp)
            ioFail("Verifikasi salinan gagal. File asli tidak diubah.")
        }
        if (!svc.rename(tmp, path)) {
            svc.delete(tmp)
            ioFail("Gagal menimpa file asli")
        }
    }
}
