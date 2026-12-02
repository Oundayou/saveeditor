# WORK_LOG

## Selesai
- **T0** Apk dasar + file JSON buatan sendiri. Lolos di HP.
- **T1** Backup otomatis + tombol kembalikan. Lolos di HP.
- **T2** Sistem profil game + mode mudah (dibangun, menunggu build hijau dan tes di HP).
  - Format profil v1: `docs/PROFIL.md`, profil contoh di `app/src/main/assets/profiles/contoh.json`.
  - Daftar game hanya berisi profil yang valid. Profil rusak/berformat lebih baru ditolak dan alasannya tampil di beranda.
  - Mode mudah: form gold/gems, daftar hero dengan "Buka semua". Tiap nilai dicek tipe dan min/max sebelum menulis.
  - Mode lengkap tetap ada lewat "Masukkan file save sendiri".
  - Perbaikan kecil: ukuran cadangan tampil dalam byte kalau < 1 KB (bukan "0 KB").
  - Manifest: rotasi layar tidak lagi menghapus isian yang belum disimpan.
  - Tes JVM (`app/src/test`): JSON/path, parser profil, logika mode mudah, format ukuran.

- **T5** Tiga jalur akses + deteksi. LOLOS di HP: Shizuku (shell, Android 36) membaca Android/data; root di vphonegaga (Android 29) membaca /data/data. Simpan lewat jalur ini belum dites.
  - `Access.kt` (antarmuka `RemoteFs`/`SaveTarget`, `PathPolicy`), `UriTarget.kt` (picker biasa), `RootFs.kt` (`su -c`),
    `FileService.kt` + `aidl/IFileService.aidl` (proses Shizuku), `ShizukuLink.kt` (status, izin, sambung), `FileInfo.kt` (peninjau),
    `AccessScreens.kt` (layar Jalur akses + penjelajah folder).
  - Backup/Session kini bekerja lewat `SaveTarget`; kunci cadangan picker tidak berubah, jadi cadangan lama tetap ada.
  - Tulis lewat Shizuku/root: salinan sementara > verifikasi isi > timpa file asli. Root juga mengembalikan pemilik, izin, dan `restorecon`.
  - Tes JVM baru: `PathPolicyTest`, `FileInfoTest`.
  - Belum ada: codec decrypt (T4).
- **T6 (sebagian)** Pemindai save: tombol "Cari save game" di kartu Shizuku/Root. Menyisir aplikasi terpasang (non-sistem, game dulu),
  menampilkan file yang namanya mirip save. `SaveScanner.kt` (+ `SaveScannerTest`), `InstalledApps.kt`, `ScanScreen.kt`.
  Perlu izin QUERY_ALL_PACKAGES di manifest. Belum ada: daftar game otomatis dari profil (butuh field paket di profil), tes di HP.

## Berikutnya
- Build hijau (T2 + T5, termasuk step Unit tests). Kalau merah: kirim screenshot bagian bawah step build.
- Tes T2 dan T5 di HP (daftar di bawah).
- Sesudah itu T3 (sinkron cloud) atau T6 (scan game + vphonegaga).

## Tes di HP untuk T2
1. Ganti file uji dengan `sample/contoh.json` yang baru (ada `heroes`).
2. Beranda > Lihat game > "Game Contoh" > pilih file > form Gold/Gems + 4 hero tampil.
3. Isi gold dengan "abc" dan "-5": harus ditolak, file tidak berubah.
4. Ubah gold, buka hero 3, Simpan perubahan: cek di Cadangan ada entri baru, file hasil terbaca lagi.
5. Pilih file lama (tanpa heroes): form gold/gems tampil, hero "Tidak ada di file".
6. Pilih file JSON sembarang di game "Game Contoh": ditolak ("tidak cocok dengan profil").

## Tes di HP untuk pemindai
1. Jalur akses > kartu Shizuku (atau Root) > "Cari save game".
2. Daftar muncul bertahap. Catat game mana yang punya file mirip save, dan apakah hasilnya masuk akal.
3. Ketuk satu file: terbuka folder-nya di penjelajah. Ketuk file untuk meninjau jenisnya.
4. Lewat root, pemindaian bisa lama kalau aplikasinya banyak (tiap folder = satu panggilan su). Catat berapa lama.

## Tes di HP untuk T5
1. Beranda > "Buka jalur akses". Shizuku harus tampil "Siap (berjalan sebagai shell/root)". Kalau "belum jalan", mulai Shizuku dulu, tekan Segarkan.
2. Kalau "Beri izin" muncul: tekan, izinkan di dialog Shizuku.
3. "Buka Android/data": daftar folder paket game muncul (target: terbaca tanpa root). Masuk ke folder game yang terpasang, cari file save.
4. Ketuk file save: jendela peninjau menampilkan ukuran, jenis (JSON/XML/SQLite/terenkripsi), dan awal isinya. Catat jenisnya.
5. File JSON: "Edit sebagai JSON", ubah satu nilai, Simpan, cek Cadangan, lalu buka game dan lihat game menerima.
6. "Tes root": di HP biasa dengan root dan di vphonegaga. Catat teks statusnya apa adanya (Siap / ditolak / su tidak ditemukan).
7. Kalau root Siap: "Buka /data/data", masuk ke folder game, tinjau filenya.
8. Ketik path `/data/data` saat jalur Shizuku: harus muncul peringatan "butuh jalur Root".

## Masalah terbuka
- T5 belum di-compile. Titik paling berisiko: API Shizuku (`bindUserService`, listener), AIDL dengan nomor transaksi eksplisit, dan `su` di vphonegaga.
- Simpan lewat Shizuku/root berjalan di thread utama (file kecil). Pindahkan ke latar belakang kalau terasa lambat.
- Format save Stardew Valley adalah XML tanpa ekstensi, bukan JSON. Peninjau bisa melihatnya, tapi editornya baru JSON (butuh profil + codec XML di tahap berikutnya).
- saveId pernah terlihat 17 > 19 di tes T1. Tidak ada kode yang mengubah saveId (dibuktikan tes
  `editingGoldDoesNotChangeSaveId`). Kemungkinan terbesar nilainya diketik manual. Perlu konfirmasi.
- Jalur root di vphonegaga belum terbukti (T5/T6).
