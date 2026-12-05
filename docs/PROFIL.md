# Format profil game (formatVersion 3)

Profil adalah data JSON, bukan kode. Disimpan di `app/src/main/assets/profiles/*.json`.
Game tanpa profil yang valid tidak muncul di daftar.

Profil **v1/v2** tetap dibaca. Yang baru di **v3**: `codec` + `sqlite` untuk save
berbentuk database SQLite yang isinya JSON (contoh: Dragon Fever TD).

```json
{
  "formatVersion": 3,
  "profileVersion": 1,
  "id": "contoh",
  "name": "Game Contoh",
  "gameVersion": "1.0",
  "tested": true,
  "accountLinked": false,
  "saveIdPath": "saveId",
  "codec": "json",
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
| codec | tidak | `json` (default) atau `sqlite-json`. Lihat bagian SQLite |
| sqlite | wajib untuk sqlite-json | Lokasi baris JSON di dalam database: `table`, `keyColumn`, `valueColumn`, `keyLike` |
| fileName | tidak | Petunjuk nama file save |
| fields | salah satu | Nilai yang bisa diisi: `label`, `path`, `type` (`int`, `long`, `double`, `string`, `bool`), `min`/`max` opsional |
| groups | salah satu | Kelompok item buka/kunci. Item bertipe boolean. "Buka semua" hanya menyentuh item yang tercantum |

Path memakai titik. Angka berarti indeks array: `heroes.0.unlocked`.
Apk hanya mengubah field yang sudah ada di file, tidak pernah membuat field baru.
Nilai yang salah tipe, di luar min/max, atau tidak ada di file ditolak atau dilewati.

## Save berbentuk SQLite (`codec: sqlite-json`)

Sebagian game (contoh: Dragon Fever TD) menyimpan seluruh save sebagai **satu baris
JSON di dalam database SQLite**. Apk membaca baris itu, menampilkannya seperti JSON
biasa, lalu menulis kembali hanya baris tersebut.

```json
{
  "codec": "sqlite-json",
  "sqlite": {
    "table": "data",
    "keyColumn": "key",
    "valueColumn": "value",
    "keyLike": "%userdata"
  }
}
```

| Kunci sqlite | Default | Arti |
|---|---|---|
| table | `data` | Nama tabel |
| keyColumn | `key` | Kolom kunci |
| valueColumn | `value` | Kolom yang berisi JSON |
| keyLike | `%userdata` | Pola `LIKE` untuk memilih satu baris. Harus cocok tepat satu baris |

Nama tabel dan kolom hanya boleh huruf, angka, dan garis bawah. Nilai `keyLike`
dikirim sebagai parameter, bukan disisipkan ke SQL. Database tidak pernah diubah
di tempat: apk menyalinnya ke cache, memperbarui salinan, memeriksa
`PRAGMA integrity_check`, lalu baru menulis hasilnya lewat jalur simpan biasa
(picker, Shizuku, atau root).

Kalau file dibuka lewat penjelajah root/Shizuku (tanpa memilih profil), apk
mengenali header `SQLite format 3` lalu mencoba spesifikasi `sqlite` dari semua
profil yang ada. File yang cocok dibuka seperti save JSON biasa dan `saveId`
tingkat atas tetap dinaikkan otomatis.

Untuk Dragon Fever TD, file save bernama `jsb.sqlite` dan barisnya berakhiran
`userdata`. Profilnya ada di `app/src/main/assets/profiles/dragonfevertd.json`.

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

Contoh game yang butuh aturan ini: Dragon Fever TD. Save yang diperiksa memakai
`saveId` tingkat atas (122) dan menyimpan Diamond/Gold di
`itemInfo.itemDatas.<id>.count` (id 1 = Diamond, 2 = Gold).
