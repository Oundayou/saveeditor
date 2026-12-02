package com.saveeditor.app;

import android.os.ParcelFileDescriptor;

// Layanan yang berjalan di proses Shizuku (uid shell atau root), jadi bisa membuka Android/data.
interface IFileService {
    void destroy() = 16777114;
    int uid() = 1;
    // Nama isi folder, folder berakhiran "/". null kalau gagal.
    String[] list(String path) = 2;
    // Ukuran file, atau -1 kalau tidak ada.
    long size(String path) = 3;
    // Membuka file. write=true membuat/memotong file. null kalau gagal.
    ParcelFileDescriptor open(String path, boolean write) = 4;
    boolean rename(String from, String to) = 5;
    boolean delete(String path) = 6;
}
