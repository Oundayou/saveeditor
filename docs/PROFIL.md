# Format profil game (formatVersion 1)

Profil adalah data JSON, bukan kode. Disimpan di `app/src/main/assets/profiles/*.json`.
Game tanpa profil yang valid tidak muncul di daftar.

```json
{
  "formatVersion": 1,
  "profileVersion": 1,
  "id": "contoh",
  "name": "Game Contoh",
  "gameVersion": "1.0",
  "tested": true,
  "accountLinked": false,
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
| accountLinked | tidak | `true` kalau game terhubung akun. Apk memberi peringatan (aturan sinkron cloud di T3) |
| fileName | tidak | Petunjuk nama file save |
| fields | salah satu | Nilai yang bisa diisi: `label`, `path`, `type` (`int`, `long`, `double`, `string`, `bool`), `min`/`max` opsional |
| groups | salah satu | Kelompok item buka/kunci. Item bertipe boolean. "Buka semua" hanya menyentuh item yang tercantum |

Path memakai titik. Angka berarti indeks array: `heroes.0.unlocked`.
Apk hanya mengubah field yang sudah ada di file, tidak pernah membuat field baru.
Nilai yang salah tipe, di luar min/max, atau tidak ada di file ditolak atau dilewati.
