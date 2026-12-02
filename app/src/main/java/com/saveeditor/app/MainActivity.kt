package com.saveeditor.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class Leaf(val path: List<Any>, val value: Any?)

fun collect(node: Any?, path: List<Any>, out: MutableList<Leaf>) {
    when (node) {
        is JSONObject -> {
            val keys = node.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                collect(node.opt(k), path + k, out)
            }
        }
        is JSONArray -> {
            for (i in 0 until node.length()) {
                collect(node.opt(i), path + i, out)
            }
        }
        else -> out.add(Leaf(path, node))
    }
}

fun setAt(root: Any, path: List<Any>, value: Any) {
    var cur: Any = root
    for (i in 0 until path.size - 1) {
        val p = path[i]
        val c = cur
        cur = if (c is JSONObject) c.get(p as String) else (c as JSONArray).get(p as Int)
    }
    val last = path.last()
    val c = cur
    if (c is JSONObject) {
        c.put(last as String, value)
    } else {
        (c as JSONArray).put(last as Int, value)
    }
}

fun parseLike(old: Any?, text: String): Any? = when (old) {
    is Int -> text.toIntOrNull()
    is Long -> text.toLongOrNull()
    is Double -> text.toDoubleOrNull()
    is Boolean -> text.toBooleanStrictOrNull()
    is String -> text
    else -> null
}

fun dump(root: Any?): String = when (root) {
    is JSONObject -> root.toString(2)
    is JSONArray -> root.toString(2)
    else -> ""
}

fun parseRoot(text: String): Any =
    if (text.startsWith("[")) JSONArray(text) else JSONObject(text)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    EditorScreen()
                }
            }
        }
    }
}

@Composable
fun EditorScreen() {
    val context = LocalContext.current
    var uri by remember { mutableStateOf<Uri?>(null) }
    var root by remember { mutableStateOf<Any?>(null) }
    var version by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("Pilih file JSON untuk mulai.") }
    var editing by remember { mutableStateOf<Leaf?>(null) }
    var draft by remember { mutableStateOf("") }
    var showBackups by remember { mutableStateOf(false) }
    var backups by remember { mutableStateOf<List<BackupItem>>(emptyList()) }

    val load: (Uri) -> Boolean = { u ->
        try {
            val text = String(Backups.readBytes(context, u), Charsets.UTF_8).trim()
            root = parseRoot(text)
            uri = u
            version++
            true
        } catch (e: JSONException) {
            status = "Ini bukan file JSON. File ini mungkin terenkripsi atau memakai format lain."
            false
        } catch (e: Exception) {
            status = "Gagal membuka: " + e.javaClass.simpleName
            false
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    data,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            if (load(data)) {
                status = "File terbuka. Ketuk sebuah nilai untuk mengubahnya."
            }
        }
    }

    val leaves = remember(version) {
        val list = mutableListOf<Leaf>()
        root?.let { collect(it, emptyList(), list) }
        list
    }

    if (showBackups) {
        BackupsScreen(
            list = backups,
            onBack = { showBackups = false },
            onRestore = { item ->
                val u = uri
                if (u != null) {
                    try {
                        Backups.backupBeforeSave(context, u)
                        Backups.writeBytes(context, u, item.file.readBytes())
                        if (load(u)) {
                            status = "Dikembalikan dari: " + item.label
                        }
                    } catch (e: Exception) {
                        status = "Gagal mengembalikan: " + e.javaClass.simpleName
                    }
                }
                showBackups = false
            }
        )
    } else {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Text("Save Editor", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(8.dp))
            Text(status)
            Spacer(modifier = Modifier.height(12.dp))
            Row {
                Button(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    onClick = {
                        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                            addFlags(
                                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                            )
                        }
                        picker.launch(intent)
                    }
                ) { Text("Pilih file") }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    enabled = uri != null,
                    onClick = {
                        val u = uri
                        if (u != null) {
                            val backedUp = try {
                                Backups.backupBeforeSave(context, u)
                                true
                            } catch (e: Exception) {
                                false
                            }
                            if (!backedUp) {
                                status = "Cadangan gagal, simpan dibatalkan."
                            } else {
                                try {
                                    Backups.writeBytes(
                                        context,
                                        u,
                                        dump(root).toByteArray(Charsets.UTF_8)
                                    )
                                    status = "Tersimpan. Cadangan dibuat."
                                } catch (e: Exception) {
                                    status = "Gagal menyimpan: " + e.javaClass.simpleName
                                }
                            }
                        }
                    }
                ) { Text("Simpan") }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    enabled = uri != null,
                    onClick = {
                        val u = uri
                        if (u != null) {
                            backups = Backups.list(context, u)
                            showBackups = true
                        }
                    }
                ) { Text("Cadangan") }
            }
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(leaves) { leaf ->
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editing = leaf
                                    draft = leaf.value.toString()
                                }
                                .padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(leaf.path.joinToString("."), modifier = Modifier.weight(1f))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(leaf.value.toString())
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    editing?.let { leaf ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(leaf.path.joinToString(".")) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsed = parseLike(leaf.value, draft)
                    if (parsed == null) {
                        status = "Nilai tidak cocok dengan tipe aslinya."
                    } else {
                        root?.let {
                            setAt(it, leaf.path, parsed)
                            version++
                        }
                        status = "Diubah. Tekan Simpan untuk menulis ke file."
                    }
                    editing = null
                }) { Text("Terapkan") }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
fun BackupsScreen(
    list: List<BackupItem>,
    onBack: () -> Unit,
    onRestore: (BackupItem) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Kembali") }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Cadangan", style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (list.isEmpty()) {
            Text("Belum ada cadangan. Cadangan dibuat otomatis setiap kali kamu menekan Simpan.")
        }
        LazyColumn {
            items(list) { item ->
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.label, style = MaterialTheme.typography.titleMedium)
                            Text(item.detail, style = MaterialTheme.typography.bodySmall)
                        }
                        Button(onClick = { onRestore(item) }) { Text("Kembalikan") }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
