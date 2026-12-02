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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONArray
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
            try {
                val text = context.contentResolver.openInputStream(data)!!
                    .bufferedReader().use { it.readText() }.trim()
                root = if (text.startsWith("[")) JSONArray(text) else JSONObject(text)
                uri = data
                version++
                status = "File terbuka. Ketuk sebuah nilai untuk mengubahnya."
            } catch (e: Exception) {
                status = "Gagal membuka: " + e.message
            }
        }
    }

    val leaves = remember(version) {
        val list = mutableListOf<Leaf>()
        root?.let { collect(it, emptyList(), list) }
        list
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Save Editor", style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(8.dp))
        Text(status)
        Spacer(modifier = Modifier.height(12.dp))
        Row {
            Button(onClick = {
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
            }) { Text("Pilih file") }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                enabled = uri != null,
                onClick = {
                    try {
                        val text = dump(root)
                        context.contentResolver.openOutputStream(uri!!, "wt")!!
                            .bufferedWriter().use { it.write(text) }
                        status = "Tersimpan."
                    } catch (e: Exception) {
                        status = "Gagal menyimpan: " + e.message
                    }
                }
            ) { Text("Simpan") }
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
