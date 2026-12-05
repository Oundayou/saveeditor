package com.saveeditor.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun HomeScreen(
    status: String,
    catalog: Catalog,
    onGames: () -> Unit,
    onPickOwnFile: () -> Unit,
    onAccess: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Save Editor", style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(8.dp))
        Text(status)
        Spacer(modifier = Modifier.height(16.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Pilih dari daftar game", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Hanya game yang punya profil yang bisa dipilih. " +
                        "Nilai penting tampil sebagai form rapi.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(modifier = Modifier.fillMaxWidth(), onClick = onGames) {
                    Text("Lihat game (" + catalog.profiles.size + ")")
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Masukkan file save sendiri", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Pilih file JSON, lalu semua isinya tampil di mode lengkap. " +
                        "Cocok untuk game yang belum punya profil.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = onPickOwnFile) {
                    Text("Pilih file")
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Jalur akses & folder", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Buka folder Android/data lewat Shizuku, atau /data/data lewat root, " +
                        "lalu tinjau file save game.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = onAccess) {
                    Text("Buka jalur akses")
                }
            }
        }
        if (catalog.rejected.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                catalog.rejected.size.toString() + " profil ditolak: " +
                    catalog.rejected.joinToString("; ") { it.source + " (" + it.reason + ")" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
fun GamesScreen(
    status: String,
    catalog: Catalog,
    onBack: () -> Unit,
    onPick: (GameProfile) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Kembali") }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Game", style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(status, style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(12.dp))
        if (catalog.profiles.isEmpty()) {
            Text("Belum ada profil game. Game tanpa profil tidak ditampilkan di sini.")
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(catalog.profiles) { profile ->
                Card(modifier = Modifier.fillMaxWidth().clickable { onPick(profile) }) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(profile.name, style = MaterialTheme.typography.titleMedium)
                        val tags = mutableListOf("Didukung")
                        if (profile.accountLinked) tags.add("Butuh login")
                        if (profile.saveIdPath != null) tags.add("Save ID otomatis")
                        if (profile.codec == SaveCodec.SQLITE_JSON) tags.add("SQLite + JSON")
                        tags.add(if (profile.tested) "Sudah dites" else "Belum dites")
                        if (profile.gameVersion.isNotEmpty()) tags.add("v" + profile.gameVersion)
                        Text(tags.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        if (profile.fileName.isNotEmpty()) {
                            Text(
                                "File: " + profile.fileName,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EasyScreen(
    profile: GameProfile,
    session: SaveSession,
    onBack: () -> Unit,
    onBackups: () -> Unit
) {
    val root = session.root

    // Isian dibangun ulang tiap isi save berubah (setelah simpan atau kembalikan).
    val drafts = remember(session.version) {
        val m = mutableStateMapOf<String, String>()
        for (f in profile.fields) {
            val p = inspect(root, f.path, f.type)
            if (p is Presence.Ok) m[f.path] = p.value.toString()
        }
        m
    }
    val unlocks = remember(session.version) {
        val m = mutableStateMapOf<String, Boolean>()
        for (g in profile.groups) {
            for (item in g.items) {
                val p = inspect(root, item.path, FieldType.BOOL)
                if (p is Presence.Ok) m[item.path] = (p.value == true)
            }
        }
        m
    }
    var errors by remember(session.version) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var accountConfirm by remember(session.version) { mutableStateOf(false) }
    var pendingChanges by remember(session.version) { mutableStateOf<List<Change>?>(null) }

    // Dipakai tombol simpan dan dialog peringatan akun. Perubahan baru
    // diterapkan setelah user menyetujui peringatan (kalau ada).
    fun commit(changes: List<Change>) {
        val currentRoot = session.root
        if (!applyChanges(currentRoot, changes)) {
            session.status = "Gagal menerapkan perubahan. File tidak ditulis."
            return
        }
        session.bump()
        session.save(profile.saveIdPath)
    }

    val total = countTotal(profile)
    val present = countPresent(profile, root)

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Kembali") }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(profile.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    "Profil v" + profile.profileVersion + " · jalur file picker",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            TextButton(onClick = onBackups) { Text("Cadangan") }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(session.status, style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (profile.accountLinked) {
                item {
                    WarningCard(
                        "Game ini terhubung akun. Hasil edit bisa ditimpa data cloud " +
                            "atau memicu peringatan akun. " +
                            (if (profile.saveIdPath != null) {
                                "saveId dinaikkan otomatis supaya save lokal menang. "
                            } else {
                                ""
                            }) +
                            "Cadangan dibuat sebelum menyimpan."
                    )
                }
            }
            if (!profile.tested) {
                item {
                    WarningCard("Profil ini belum dites di game. Edit dengan hati-hati.")
                }
            }
            if (present < total) {
                item {
                    WarningCard(
                        (total - present).toString() + " dari " + total +
                            " field profil tidak ditemukan di file ini. " +
                            "Mungkin versi game atau file-nya berbeda."
                    )
                }
            }

            items(profile.fields) { spec ->
                val p = inspect(root, spec.path, spec.type)
                FieldRow(
                    spec = spec,
                    presence = p,
                    value = drafts[spec.path] ?: "",
                    error = errors[spec.path],
                    onChange = { drafts[spec.path] = it }
                )
            }

            for (g in profile.groups) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(g.label, style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(onClick = {
                            for (item in g.items) {
                                if (unlocks.containsKey(item.path)) unlocks[item.path] = true
                            }
                        }) { Text("Buka semua") }
                    }
                    HorizontalDivider()
                }
                items(g.items) { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(item.label, modifier = Modifier.weight(1f))
                        val state = unlocks[item.path]
                        when {
                            state == null -> Text(
                                "Tidak ada di file",
                                style = MaterialTheme.typography.bodySmall
                            )
                            state == true -> Text("Terbuka", color = MaterialTheme.colorScheme.primary)
                            else -> OutlinedButton(onClick = { unlocks[item.path] = true }) {
                                Text("Terkunci · buka")
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack) { Text("Batal") }
            Button(
                modifier = Modifier.weight(1f),
                onClick = {
                    val currentRoot = session.root
                    when (val r = buildChanges(profile, currentRoot, drafts, unlocks)) {
                        is BuildResult.Errors -> {
                            errors = r.byPath
                            session.status = "Ada nilai yang salah. Periksa kolom bertanda merah."
                        }
                        is BuildResult.Ok -> {
                            errors = emptyMap()
                            when {
                                r.changes.isEmpty() -> {
                                    session.status = "Tidak ada perubahan untuk disimpan."
                                }
                                profile.accountLinked -> {
                                    pendingChanges = r.changes
                                    accountConfirm = true
                                }
                                else -> commit(r.changes)
                            }
                        }
                    }
                }
            ) { Text("Simpan perubahan") }
        }
    }

    if (accountConfirm) {
        val changes = pendingChanges
        AlertDialog(
            onDismissRequest = {
                accountConfirm = false
                pendingChanges = null
            },
            title = { Text("Peringatan akun") },
            text = {
                Text(
                    "Save game ini terhubung akun atau cloud. Setelah disimpan, " +
                        "game bisa menimpa hasil edit dengan data cloud, atau akun " +
                        "mendapat peringatan. Cadangan asli tetap dibuat dan bisa " +
                        "dikembalikan dari tombol Cadangan."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    accountConfirm = false
                    pendingChanges = null
                    if (changes != null) commit(changes)
                }) { Text("Tetap simpan") }
            },
            dismissButton = {
                TextButton(onClick = {
                    accountConfirm = false
                    pendingChanges = null
                }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun WarningCard(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
    ) {
        Text(
            text,
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer
        )
    }
}

@Composable
private fun FieldRow(
    spec: FieldSpec,
    presence: Presence,
    value: String,
    error: String?,
    onChange: (String) -> Unit
) {
    when (presence) {
        is Presence.Missing -> {
            Column {
                Text(spec.label)
                Text(
                    "Tidak ada di file ini (" + spec.path + ").",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        is Presence.WrongType -> {
            Column {
                Text(spec.label)
                Text(
                    "Tipe nilai di file bukan " + spec.type.name.lowercase() +
                        ", jadi tidak diedit (" + spec.path + ").",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        is Presence.Ok -> {
            if (spec.type == FieldType.BOOL) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(spec.label)
                    Switch(checked = value == "true", onCheckedChange = { onChange(it.toString()) })
                }
            } else {
                val keyboard = when (spec.type) {
                    FieldType.INT, FieldType.LONG -> KeyboardType.Number
                    FieldType.DOUBLE -> KeyboardType.Decimal
                    else -> KeyboardType.Text
                }
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = value,
                    onValueChange = onChange,
                    label = { Text(spec.label) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = if (error != null) {
                        { Text(error) }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = keyboard)
                )
            }
        }
    }
}
