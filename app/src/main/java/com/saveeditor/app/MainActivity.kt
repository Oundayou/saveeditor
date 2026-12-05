package com.saveeditor.app

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { HOME, GAMES, EASY, FULL, BACKUPS, ACCESS, BROWSER, SCAN }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppRoot()
                }
            }
        }
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val session = remember { SaveSession(context) }
    val catalog = remember { ProfileCatalog.load(context) }

    // Supaya file SQLite yang dibuka lewat penjelajah root/Shizuku bisa dikenali
    // tanpa memilih profil lebih dulu.
    LaunchedEffect(catalog) {
        session.sqliteSpecs = catalog.profiles.mapNotNull { it.sqlite }
    }

    var screen by remember { mutableStateOf(Screen.HOME) }
    var backupsReturn by remember { mutableStateOf(Screen.HOME) }
    var activeProfile by remember { mutableStateOf<GameProfile?>(null) }
    var pendingProfile by remember { mutableStateOf<GameProfile?>(null) }
    var backups by remember { mutableStateOf<List<BackupItem>>(emptyList()) }

    // Jalur akses (T5)
    val scope = rememberCoroutineScope()
    val rootFs = remember { RootFs() }
    var tick by remember { mutableIntStateOf(0) }
    var rootState by remember { mutableStateOf(RootState.UNKNOWN) }
    var browseRoute by remember { mutableStateOf(Route.SHIZUKU) }
    var scanRoute by remember { mutableStateOf(Route.SHIZUKU) }
    var browseStart by remember { mutableStateOf(PathPolicy.ANDROID_DATA) }
    val sdk = Build.VERSION.SDK_INT

    LaunchedEffect(screen) {
        if (screen == Screen.ACCESS) {
            ShizukuLink.listen { tick++ }
            if (rootState == RootState.UNKNOWN) {
                rootState = withContext(Dispatchers.IO) { RootFs.probe() }
            }
        }
    }
    LaunchedEffect(screen, tick) {
        if (screen == Screen.ACCESS) ShizukuLink.bind(context)
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data?.data
        val profile = pendingProfile
        pendingProfile = null
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    data,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            if (session.open(data, profile?.codec ?: SaveCodec.JSON, profile?.sqlite)) {
                if (profile == null) {
                    session.status = "File terbuka. Ketuk sebuah nilai untuk mengubahnya."
                    screen = Screen.FULL
                } else if (countPresent(profile, session.root) == 0) {
                    session.clear()
                    session.status = "File ini tidak cocok dengan profil " + profile.name +
                        ". Tidak ada field profil yang ditemukan."
                    screen = Screen.GAMES
                } else {
                    activeProfile = profile
                    session.status = "File terbuka. Ubah nilai lalu tekan Simpan perubahan."
                    screen = Screen.EASY
                }
            }
        }
    }

    val launchPicker: (GameProfile?) -> Unit = { profile ->
        pendingProfile = profile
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

    val openBackups: (Screen) -> Unit = { from ->
        backups = session.backups()
        backupsReturn = from
        screen = Screen.BACKUPS
    }

    BackHandler(enabled = screen != Screen.HOME) {
        screen = when (screen) {
            Screen.EASY -> Screen.GAMES
            Screen.BACKUPS -> backupsReturn
            Screen.BROWSER -> Screen.ACCESS
            Screen.SCAN -> Screen.ACCESS
            else -> Screen.HOME
        }
    }

    when (screen) {
        Screen.HOME -> HomeScreen(
            status = session.status,
            catalog = catalog,
            onGames = { screen = Screen.GAMES },
            onPickOwnFile = { launchPicker(null) },
            onAccess = { screen = Screen.ACCESS }
        )
        Screen.GAMES -> GamesScreen(
            status = session.status,
            catalog = catalog,
            onBack = { screen = Screen.HOME },
            onPick = { profile -> launchPicker(profile) }
        )
        Screen.EASY -> {
            val profile = activeProfile
            if (profile != null) {
                EasyScreen(
                    profile = profile,
                    session = session,
                    onBack = { screen = Screen.GAMES },
                    onBackups = { openBackups(Screen.EASY) }
                )
            }
        }
        Screen.FULL -> FullScreen(
            session = session,
            onPick = { launchPicker(null) },
            onBackups = { openBackups(Screen.FULL) },
            onBack = { screen = Screen.HOME }
        )
        Screen.ACCESS -> {
            val shizuku = remember(tick, screen) { ShizukuLink.state() }
            val shizukuFs = remember(tick, screen) { ShizukuLink.fs() }
            AccessScreen(
                sdk = sdk,
                shizuku = shizuku,
                shizukuIdentity = remember(tick, screen) { ShizukuLink.identity() },
                shizukuReady = shizukuFs != null,
                root = rootState,
                onBack = { screen = Screen.HOME },
                onRefresh = { tick++ },
                onPickNormal = { launchPicker(null) },
                onRequestShizuku = { ShizukuLink.requestPermission() },
                onProbeRoot = {
                    scope.launch {
                        rootState = RootState.UNKNOWN
                        rootState = withContext(Dispatchers.IO) { RootFs.probe() }
                    }
                },
                onScan = { route ->
                    scanRoute = route
                    screen = Screen.SCAN
                },
                onBrowse = { route, start ->
                    browseRoute = route
                    browseStart = start
                    session.status = "Pilih file. Ketuk untuk meninjau isinya."
                    screen = Screen.BROWSER
                }
            )
        }
        Screen.SCAN -> {
            val fs: RemoteFs? = if (scanRoute == Route.ROOT) rootFs else ShizukuLink.fs()
            if (fs == null) {
                LaunchedEffect(Unit) { screen = Screen.ACCESS }
            } else {
                val apps = remember { installedApps(context) }
                ScanScreen(
                    route = scanRoute,
                    fs = fs,
                    apps = apps,
                    onBack = { screen = Screen.ACCESS },
                    onOpenFolder = { folder ->
                        browseRoute = scanRoute
                        browseStart = folder
                        session.status = "Pilih file. Ketuk untuk meninjau isinya."
                        screen = Screen.BROWSER
                    }
                )
            }
        }
        Screen.BROWSER -> {
            val fs: RemoteFs? = if (browseRoute == Route.ROOT) rootFs else ShizukuLink.fs()
            if (fs == null) {
                // Layanan Shizuku terputus saat di penjelajah.
                LaunchedEffect(Unit) { screen = Screen.ACCESS }
            } else {
                BrowserScreen(
                    route = browseRoute,
                    fs = fs,
                    startPath = browseStart,
                    sdk = sdk,
                    status = session.status,
                    onOpen = { path ->
                        scope.launch {
                            session.status = "Membuka..."
                            val ok = withContext(Dispatchers.IO) {
                                session.open(RemoteTarget(browseRoute, fs, path))
                            }
                            if (ok) {
                                session.status = "File terbuka lewat " + browseRoute.label +
                                    ". Tutup gamenya dulu sebelum menyimpan."
                                screen = Screen.FULL
                            }
                        }
                    },
                    onBack = { screen = Screen.ACCESS }
                )
            }
        }
        Screen.BACKUPS -> BackupsScreen(
            list = backups,
            onBack = { screen = backupsReturn },
            onRestore = { item ->
                session.restore(item)
                screen = backupsReturn
            }
        )
    }
}

// Mode lengkap: semua isi file tampil sebagai daftar nilai, ketuk untuk mengubah.
@Composable
fun FullScreen(
    session: SaveSession,
    onPick: () -> Unit,
    onBackups: () -> Unit,
    onBack: () -> Unit
) {
    var editing by remember { mutableStateOf<Leaf?>(null) }
    var draft by remember { mutableStateOf("") }

    val leaves = remember(session.version) {
        val list = mutableListOf<Leaf>()
        session.root?.let { collect(it, emptyList(), list) }
        list
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Kembali") }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Save Editor", style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(session.status)
        Text(
            "Tutup game sebelum menyimpan. Kalau file punya saveId, nilainya " +
                "naik otomatis saat isi berubah.",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row {
            Button(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp),
                onClick = onPick
            ) { Text("Pilih file") }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp),
                enabled = session.target != null,
                onClick = { session.save(autoDetectSaveId = true) }
            ) { Text("Simpan") }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp),
                enabled = session.target != null,
                onClick = onBackups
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
                        session.status = "Nilai tidak cocok dengan tipe aslinya."
                    } else {
                        session.root?.let {
                            setAt(it, leaf.path, parsed)
                            session.bump()
                        }
                        session.status = "Diubah. Tekan Simpan untuk menulis ke file."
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
