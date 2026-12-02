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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Layar jalur akses (T5): status tiga jalur dan jalan masuk ke penjelajah folder.
@Composable
fun AccessScreen(
    sdk: Int,
    shizuku: ShizukuState,
    shizukuIdentity: String?,
    shizukuReady: Boolean,
    root: RootState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onPickNormal: () -> Unit,
    onRequestShizuku: () -> Unit,
    onProbeRoot: () -> Unit,
    onBrowse: (Route, String) -> Unit,
    onScan: (Route) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Kembali") }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Jalur akses", style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "Jalur dipilih sesuai folder yang mau dibuka. Android " + sdk + (
                if (sdk >= 30) ": Android/data tidak bisa dibuka file picker biasa."
                else ": Android/data masih bisa dibuka file picker."
                ),
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(modifier = Modifier.height(12.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(Route.NORMAL.label, style = MaterialTheme.typography.titleMedium)
                Text("Siap", style = MaterialTheme.typography.bodySmall)
                Text(
                    "Untuk file di penyimpanan biasa dan Android 10 ke bawah.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = onPickNormal) { Text("Pilih file") }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(Route.SHIZUKU.label, style = MaterialTheme.typography.titleMedium)
                val text = when {
                    shizuku == ShizukuState.NOT_RUNNING ->
                        "Shizuku belum jalan. Buka aplikasi Shizuku dan mulai, lalu tekan Segarkan."
                    shizuku == ShizukuState.NEED_PERMISSION ->
                        "Shizuku jalan, tapi apk ini belum diberi izin."
                    shizukuReady ->
                        "Siap (berjalan sebagai " + (shizukuIdentity ?: "?") + "). Android/data bisa dibuka."
                    else -> "Izin sudah ada, menyambung ke layanan..."
                }
                Text(text, style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(8.dp))
                Row {
                    if (shizuku == ShizukuState.NEED_PERMISSION) {
                        Button(onClick = onRequestShizuku) { Text("Beri izin") }
                    } else {
                        Button(
                            enabled = shizukuReady,
                            onClick = { onBrowse(Route.SHIZUKU, PathPolicy.ANDROID_DATA) }
                        ) { Text("Buka Android/data") }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(onClick = onRefresh) { Text("Segarkan") }
                }
                if (shizukuReady) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = { onScan(Route.SHIZUKU) }) { Text("Cari save game") }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(Route.ROOT.label, style = MaterialTheme.typography.titleMedium)
                val text = when (root) {
                    RootState.UNKNOWN -> "Belum dicek."
                    RootState.READY -> "Siap. /data/data bisa dibuka."
                    RootState.DENIED -> "Perintah su ada tapi akses root ditolak. Cek izin di aplikasi root atau vphonegaga."
                    RootState.UNAVAILABLE -> "Perintah su tidak ditemukan di lingkungan ini."
                }
                Text(text, style = MaterialTheme.typography.bodySmall)
                Text(
                    "Di vphonegaga, hasil ini belum terbukti. Tes langsung dan laporkan teksnya.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row {
                    Button(
                        enabled = root == RootState.READY,
                        onClick = { onBrowse(Route.ROOT, PathPolicy.INTERNAL_DATA) }
                    ) { Text("Buka /data/data") }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(onClick = onProbeRoot) { Text("Tes root") }
                }
                if (root == RootState.READY) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(onClick = { onScan(Route.ROOT) }) { Text("Cari save game") }
                }
            }
        }
    }
}

// Penjelajah folder. Ketuk folder untuk masuk, ketuk file untuk meninjau isinya (read-only).
@Composable
fun BrowserScreen(
    route: Route,
    fs: RemoteFs,
    startPath: String,
    sdk: Int,
    status: String,
    onOpen: (String) -> Unit,
    onBack: () -> Unit
) {
    var path by remember { mutableStateOf(PathPolicy.normalize(startPath)) }
    var field by remember { mutableStateOf(path) }
    var entries by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf("Membaca...") }

    LaunchedEffect(path) {
        loading = true
        error = null
        val r = withContext(Dispatchers.IO) { runCatching { fs.list(path) } }
        r.onSuccess { entries = it }
        r.onFailure {
            entries = emptyList()
            error = it.message ?: "Gagal membuka folder"
        }
        loading = false
    }

    LaunchedEffect(picked) {
        val p = picked
        if (p != null) {
            info = "Membaca..."
            val r = withContext(Dispatchers.IO) { runCatching { FileInfo.describe(fs.read(p)) } }
            info = r.getOrElse { "Gagal membaca: " + (it.message ?: "") }
        }
    }

    fun go(p: String) {
        val n = PathPolicy.normalize(p)
        path = n
        field = n
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Kembali") }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Folder (" + route.label + ")", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                modifier = Modifier.weight(1f),
                value = field,
                onValueChange = { field = it },
                singleLine = true
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = { go(field) }) { Text("Buka") }
        }
        PathPolicy.hint(path, route, sdk)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Text(status, style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(8.dp))

        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (loading) Text("Membaca folder...")

        LazyColumn(modifier = Modifier.weight(1f)) {
            val up = PathPolicy.parent(path)
            if (up != null) {
                item {
                    Column {
                        Text(
                            "../",
                            modifier = Modifier.fillMaxWidth().clickable { go(up) }.padding(vertical = 14.dp)
                        )
                        HorizontalDivider()
                    }
                }
            }
            items(entries) { e ->
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val full = PathPolicy.join(path, e.name)
                                if (e.isDir) go(full) else picked = full
                            }
                            .padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(if (e.isDir) e.name + "/" else e.name, modifier = Modifier.weight(1f))
                    }
                    HorizontalDivider()
                }
            }
        }
    }

    picked?.let { p ->
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text(p.substringAfterLast('/')) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(info, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    picked = null
                    onOpen(p)
                }) { Text("Edit sebagai JSON") }
            },
            dismissButton = {
                TextButton(onClick = { picked = null }) { Text("Tutup") }
            }
        )
    }
}
