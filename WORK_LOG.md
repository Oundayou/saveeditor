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

- **T3 (dibangun)** Aturan sinkron cloud + peringatan akun.
  - `CloudSync.kt`: save ID naik +1 hanya kalau isi save berubah. Tidak pernah membuat field baru,
    tipe `int`/`long` dipertahankan, dan angka di batas maksimum tidak dibalik.
  - Profil **v2**: kunci `saveIdPath` (opsional). Profil v1 tetap dibaca. `docs/PROFIL.md` diperbarui.
  - Profil **v3**: `codec` + `sqlite` untuk save berbentuk SQLite berisi JSON.
  - `SqliteJson.kt`: baca/tulis satu baris JSON di database lewat salinan cache, lalu `PRAGMA integrity_check`.
  - File SQLite yang dibuka lewat penjelajah root/Shizuku dikenali dari header
    `SQLite format 3` dan dicocokkan ke spesifikasi `sqlite` profil yang ada.
  - Mode mudah memakai `saveIdPath` profil; mode lengkap memakai `saveId` tingkat atas kalau ada.
  - Simpan dibatalkan kalau `saveIdPath` dideklarasikan tetapi nilainya bukan bilangan bulat atau overflow.
  - Game `accountLinked` kini meminta konfirmasi "Tetap simpan" sebelum menulis. Cadangan tetap dibuat lebih dulu.
  - Tes JVM baru: `CloudSyncTest` (naik, tipe, path bersarang, field hilang, tipe salah, overflow, revert)
    dan tes parser profil v1/v2/v3 (termasuk validasi nama tabel SQL).
  - Save Dragon Fever TD diperiksa: `jsb.sqlite`, tabel `data`, baris berakhiran `userdata`,
    JSON tingkat atas berisi `saveId` (122), Diamond id 1 (530), Gold id 2 (2215).
    Profil `dragonfevertd.json` ditambahkan (belum ditandai tested).

## Berikutnya
- Build `338877e` hijau (Build + Unit tests): https://github.com/Oundayou/saveeditor/actions/runs/47514297108
- APK T3+SQLite: `Download/Apk Save Editor/saveeditor-T3-sqlite-debug.apk`
  (8.076.134 byte, sha256 `40024750e6290b8089791a22c871cc291fdd74875c395d5fe0026427a1400b1d`).
- Salinan uji DFTD sudah dibuat: `Download/Apk Save Editor/DFTD_edit/jsb.sqlite`
  (saveId 122 → 123, Diamond 530 → 1530, Gold 2215 → 12215). File asli tidak disentuh.
- Tes DFTD: tutup game, cadangkan `jsb.sqlite` asli, pasang salinan uji, buka game.
  Kalau cloud menang, catat save ID cloud yang dipakai.
- Sesudah T3 dites: T6 (scan game + vphonegaga) atau T4 (codec decrypt).

## Tes di HP untuk T2
1. Ganti file uji dengan `sample/contoh.json` yang baru (ada `heroes`).
2. Beranda > Lihat game > "Game Contoh" > pilih file > form Gold/Gems + 4 hero tampil.
3. Isi gold dengan "abc" dan "-5": harus ditolak, file tidak berubah.
4. Ubah gold, buka hero 3, Simpan perubahan: cek di Cadangan ada entri baru, file hasil terbaca lagi.
5. Pilih file lama (tanpa heroes): form gold/gems tampil, hero "Tidak ada di file".
6. Pilih file JSON sembarang di game "Game Contoh": ditolak ("tidak cocok dengan profil").

## Tes di HP untuk T3
1. Pakai profil contoh (formatVersion 3, `saveIdPath: saveId`) dan `sample/contoh.json` (saveId 17).
2. Ubah gold lalu Simpan: cek status menyebut `saveId 17 → 18`, lalu buka file dan pastikan `saveId` jadi 18.
3. Tekan Simpan lagi tanpa mengubah apa pun: `saveId` harus tetap 18.
4. Ubah `saveId` di file menjadi teks `"17"`, buka lagi, ubah gold, Simpan: harus muncul
   "saveId bukan bilangan bulat... Simpan dibatalkan", dan file tidak berubah.
5. DFTD lewat apk (uji aman): buka game, salin `jsb.sqlite` ke folder Download, tutup game,
   di apk pilih game "Dragon Fever TD" lalu file salinan itu. Ubah Diamond/Gold, Simpan.
   Buka hasilnya dengan sqlite/peninjau: `saveId` harus naik dan nilai item berubah.
6. DFTD langsung di tempat (butuh Shizuku/root): di apk buka jalur Root, masuk
   `/data/data/<paket-game>/files/` (atau folder save yang ditemukan pemindai), ketuk
   `jsb.sqlite`. File harus terbuka sebagai save biasa. Tutup game dulu, ubah Diamond,
   Simpan, lalu buka game. Pemilik/izin file dikembalikan otomatis.
   Kalau progres kembali ke nilai cloud, catat save ID cloud-nya (berarti +1 belum cukup).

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
- T3 lolos tes JVM dan build. Uji di HP dengan save DFTD belum dilakukan.
- Codec SQLite (`SqliteJson`) belum dites di HP. DFTD memakai journal_mode=DELETE, jadi cukup file utama.
  Game lain yang memakai WAL butuh penanganan `-wal`/`-shm` tersendiri.
- Menimpa `jsb.sqlite` di `/data/data` secara manual harus mengembalikan pemilik (UID game), izin,
  dan label SELinux. Kalau tidak, game tidak bisa membaca save. Jalur tulis Shizuku/root di apk
  sudah mengembalikan pemilik/izin/`restorecon`; itu lebih aman daripada salin manual.
- Kalau save cloud DFTD punya ID lebih tinggi dari 123, save uji akan kalah. Catat ID cloud-nya;
  opsi berikutnya `saveIdStep` (naik lebih dari 1) di profil.
- saveId pernah terlihat 17 > 19 di tes T1. Sejak T3, kenaikan disengaja saat simpan (selalu +1).
  Angka 17 → 19 waktu T1 tetap belum dijelaskan; kemungkinan diketik manual atau diubah game.
- Simpan lewat Shizuku/root berjalan di thread utama (file kecil). Pindahkan ke latar belakang kalau terasa lambat.
- Format save Stardew Valley adalah XML tanpa ekstensi, bukan JSON. Peninjau bisa melihatnya, tapi editornya baru JSON (butuh profil + codec XML di tahap berikutnya).
- Jalur root di vphonegaga sudah terbaca untuk /data/data; menulis lewat jalur itu belum dites.
