package com.saveeditor.app

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ScanResult(val app: AppEntry, val hits: List<ScanHit>)

// Menyisir aplikasi terpasang satu per satu dan menampilkan file yang mirip save.
@Composable
fun ScanScreen(
    route: Route,
    fs: RemoteFs,
    apps: List<AppEntry>,
    onBack: () -> Unit,
    onOpenFolder: (String) -> Unit
) {
    val results = remember { mutableStateListOf<ScanResult>() }
    var done by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        for (app in apps) {
            val hits = withContext(Dispatchers.IO) { SaveScanner.scanPackage(fs, route, app.pkg) }
            if (hits.isNotEmpty()) results.add(ScanResult(app, hits))
            done++
        }
        finished = true
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Kembali") }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Cari save (" + route.label + ")", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            (if (finished) "Selesai. " else "Memindai... ") + done + " dari " + apps.size +
                " aplikasi, " + results.size + " punya file mirip save.",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            "Ini tebakan dari nama file. Ketuk file untuk membuka foldernya, lalu tinjau isinya.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn {
            items(results) { r ->
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            r.app.label + if (r.app.isGame) "  · game" else "",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(r.app.pkg, style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.height(4.dp))
                        for (h in r.hits.take(8)) {
                            Text(
                                h.path.removePrefix(PathPolicy.SHARED_ROOT + "/Android/data/" + h.pkg + "/")
                                    .removePrefix("/data/data/" + h.pkg + "/"),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenFolder(h.folder) }
                                    .padding(vertical = 6.dp),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (r.hits.size > 8) {
                            Text(
                                "+" + (r.hits.size - 8) + " file lain",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}
