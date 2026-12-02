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

## Berikutnya
- Build T2 hijau (termasuk step Unit tests), lalu tes di HP (lihat daftar di bawah).
- Sesudah itu T3: aturan sinkron cloud (save ID naik otomatis) + peringatan akun.

## Tes di HP untuk T2
1. Ganti file uji dengan `sample/contoh.json` yang baru (ada `heroes`).
2. Beranda > Lihat game > "Game Contoh" > pilih file > form Gold/Gems + 4 hero tampil.
3. Isi gold dengan "abc" dan "-5": harus ditolak, file tidak berubah.
4. Ubah gold, buka hero 3, Simpan perubahan: cek di Cadangan ada entri baru, file hasil terbaca lagi.
5. Pilih file lama (tanpa heroes): form gold/gems tampil, hero "Tidak ada di file".
6. Pilih file JSON sembarang di game "Game Contoh": ditolak ("tidak cocok dengan profil").

## Masalah terbuka
- saveId pernah terlihat 17 > 19 di tes T1. Tidak ada kode yang mengubah saveId (dibuktikan tes
  `editingGoldDoesNotChangeSaveId`). Kemungkinan terbesar nilainya diketik manual. Perlu konfirmasi.
- Jalur root di vphonegaga belum terbukti (T5/T6).
