# Format profil game (formatVersion 2)

Profil adalah data JSON, bukan kode. Disimpan di `app/src/main/assets/profiles/*.json`.
Game tanpa profil yang valid tidak muncul di daftar.

Profil **v1** tetap dibaca. Yang baru di **v2** hanya `saveIdPath` (aturan sinkron cloud, T3).

```json
{
  "formatVersion": 2,
  "profileVersion": 1,
  "id": "contoh",
  "name": "Game Contoh",
  "gameVersion": "1.0",
  "tested": true,
  "accountLinked": false,
  "saveIdPath": "saveId",
  "fileName": "contoh.json",
  "fields": [
    { "label": "Gold", "path": "player.gold", "type": "int", "min": 0, "max": 999999999 }
  ],
  "groups": [
    { "label": "Hero", "items": [ { "label": "Hero 1", "path": "heroes.0.unlocked" } ] }
  ]
}
```

| Kunci | Wajib | Arti |
|---|---|---|
| formatVersion | ya | Versi format. Apk menolak profil dengan versi lebih baru dari yang dikenalnya |
| profileVersion | tidak | Versi isi profil (default 1) |
| id | ya | Huruf kecil, angka, `.`, `-`, `_`. Unik |
| name | ya | Nama di daftar |
| gameVersion | tidak | Versi game saat profil dibuat |
| tested | tidak | `true` kalau sudah dites di game. Kalau tidak, apk memberi peringatan |
| accountLinked | tidak | `true` kalau game terhubung akun. Apk menampilkan peringatan dan meminta konfirmasi sebelum simpan |
| saveIdPath | tidak | Path field nomor urut save, misalnya `saveId` atau `meta.cloud.saveId`. Lihat aturan di bawah |
| fileName | tidak | Petunjuk nama file save |
| fields | salah satu | Nilai yang bisa diisi: `label`, `path`, `type` (`int`, `long`, `double`, `string`, `bool`), `min`/`max` opsional |
| groups | salah satu | Kelompok item buka/kunci. Item bertipe boolean. "Buka semua" hanya menyentuh item yang tercantum |

Path memakai titik. Angka berarti indeks array: `heroes.0.unlocked`.
Apk hanya mengubah field yang sudah ada di file, tidak pernah membuat field baru.
Nilai yang salah tipe, di luar min/max, atau tidak ada di file ditolak atau dilewati.

## Aturan sinkron cloud (save ID)

Kalau `saveIdPath` diisi, apk menaikkan nilai field itu **+1** setiap kali isi save
benar-benar berubah. Tujuannya: saat game membandingkan save lokal dengan cloud,
save hasil edit dianggap lebih baru sehingga tidak ditimpa.

- Hanya naik kalau ada perubahan. Membuka file lalu menekan Simpan tanpa mengubah
  apa pun tidak menaikkan nomor.
- Nilai harus bilangan bulat (`int` atau `long`). Tipe dipertahankan.
- Field tidak pernah dibuat. Kalau tidak ada di file, nomor tidak naik dan status
  memberi tahu.
- Kalau `saveIdPath` diisi tetapi nilainya bukan bilangan bulat atau sudah di batas
  maksimum, simpan **dibatalkan** supaya aturan cloud tidak diam-diam gagal.
- Mode lengkap (tanpa profil) memakai `saveId` tingkat atas kalau ada. Kalau tidak
  ada, tidak ada yang dinaikkan.

Contoh game yang butuh aturan ini: Dragon Fever TD (save lokal menang atas cloud
kalau save ID lebih tinggi). Lokasi file dan nama field-nya belum dikonfirmasi,
jadi profil game itu belum dibuat.
