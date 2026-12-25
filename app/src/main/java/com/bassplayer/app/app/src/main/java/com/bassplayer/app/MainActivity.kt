package com.bassplayer.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Core.init(this)
        setContent {
            BassTheme {
                Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    AppRoot()
                }
            }
        }
    }
}

private fun audioPermission(): String =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE

@Composable
fun AppRoot() {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission()) == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    LaunchedEffect(granted) {
        if (granted && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    if (!granted) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Bass Player", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.padding(8.dp))
            Text(
                "Necesito permiso para leer la música guardada en tu celular.",
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(Modifier.padding(12.dp))
            Button(onClick = { launcher.launch(audioPermission()) }) {
                Text("Permitir acceso a la música")
            }
        }
    } else {
        MainScreen()
    }
}

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val ui = Core.ui
    val library = Core.library

    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var showNow by remember { mutableStateOf(false) }
    var openPlaylist by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        songs = withContext(Dispatchers.IO) { MusicRepository.load(context) }
        loaded = true
    }

    // Actualiza la barra de progreso mientras suena.
    LaunchedEffect(Unit) {
        while (true) {
            ui.tick()
            delay(100)
        }
    }

    val byId = remember(songs) { songs.associateBy { it.id } }
    val current = ui.mediaId?.toLongOrNull()?.let { byId[it] }

    BackHandler(enabled = showNow) { showNow = false }
    BackHandler(enabled = !showNow && openPlaylist != null) { openPlaylist = null }

    if (showNow) {
        NowPlayingScreen(song = current, byId = byId, onClose = { showNow = false })
        return
    }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            if (current != null) MiniPlayer(current, ui) { showNow = true }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Text(
                "Bass Player",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp)
            )
            TabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                listOf("Canciones", "Favoritos", "Listas").forEachIndexed { i, label ->
                    Tab(selected = tab == i, onClick = { tab = i; openPlaylist = null }, text = { Text(label) })
                }
            }

            when {
                !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Cargando tu música…")
                }

                tab == 0 -> {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Buscar canción o artista") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    )
                    val filtered = remember(songs, query) {
                        if (query.isBlank()) songs
                        else songs.filter {
                            it.title.contains(query, true) || it.artist.contains(query, true) ||
                                it.album.contains(query, true)
                        }
                    }
                    SongList(
                        list = filtered,
                        currentId = current?.id,
                        emptyText = if (songs.isEmpty()) "No encontré música en tu celular." else "Sin resultados.",
                        header = {
                            if (filtered.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        playQueue(context, filtered, (filtered.indices).random(), shuffle = true)
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) {
                                    Icon(Icons.Filled.Shuffle, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Reproducir todo en aleatorio")
                                }
                            }
                        }
                    )
                }

                tab == 1 -> {
                    val favs = library.favorites.mapNotNull { byId[it] }
                    SongList(
                        list = favs,
                        currentId = current?.id,
                        emptyText = "Aún no tienes favoritos. Usa ⋮ en una canción."
                    )
                }

                else -> PlaylistsTab(
                    byId = byId,
                    currentId = current?.id,
                    openPlaylist = openPlaylist,
                    onOpen = { openPlaylist = it }
                )
            }
        }
    }
}

@Composable
fun SongList(
    list: List<Song>,
    currentId: Long?,
    emptyText: String,
    header: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    val library = Core.library
    var addTo by remember { mutableStateOf<Song?>(null) }

    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(emptyText, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        LazyColumn(Modifier.fillMaxSize()) {
            item { header() }
            items(list.size, key = { list[it].id }) { i ->
                val song = list[i]
                SongRow(
                    song = song,
                    isCurrent = song.id == currentId,
                    actions = listOf(
                        RowAction(if (library.isFavorite(song.id)) "Quitar de favoritos" else "Añadir a favoritos") {
                            library.toggleFavorite(song.id)
                        },
                        RowAction("Añadir a una lista") { addTo = song },
                        RowAction("Reproducir a continuación") { enqueue(context, song, next = true) },
                        RowAction("Añadir a la cola") { enqueue(context, song, next = false) }
                    ),
                    onClick = { playQueue(context, list, i) }
                )
            }
        }
    }

    addTo?.let { song ->
        AlertDialog(
            onDismissRequest = { addTo = null },
            title = { Text("Añadir a una lista") },
            confirmButton = { TextButton(onClick = { addTo = null }) { Text("Cerrar") } },
            text = {
                if (library.playlists.isEmpty()) {
                    Text("Primero crea una lista en la pestaña Listas.")
                } else {
                    Column {
                        library.playlists.forEach { p ->
                            TextButton(onClick = {
                                library.addToPlaylist(p.name, song.id)
                                addTo = null
                            }) { Text(p.name) }
                        }
                    }
                }
            }
        )
    }
}

@Composable
fun PlaylistsTab(
    byId: Map<Long, Song>,
    currentId: Long?,
    openPlaylist: String?,
    onOpen: (String?) -> Unit
) {
    val library = Core.library
    val context = LocalContext.current
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    val open = openPlaylist?.let { library.playlist(it) }
    if (open != null) {
        val list = open.ids.mapNotNull { byId[it] }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onOpen(null) }) { Text("‹ Listas") }
                Text(open.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = {
                    library.deletePlaylist(open.name)
                    onOpen(null)
                }) { Icon(Icons.Filled.Delete, contentDescription = "Borrar lista") }
            }
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("Lista vacía. Añade canciones con ⋮ desde la pestaña Canciones.")
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(list.size, key = { list[it].id }) { i ->
                        val song = list[i]
                        SongRow(
                            song = song,
                            isCurrent = song.id == currentId,
                            actions = listOf(
                                RowAction("Quitar de la lista") { library.removeFromPlaylist(open.name, song.id) },
                                RowAction("Añadir a la cola") { enqueue(context, song, next = false) }
                            ),
                            onClick = { playQueue(context, list, i) }
                        )
                    }
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            TextButton(onClick = { creating = true }, modifier = Modifier.padding(8.dp)) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Nueva lista")
            }
            if (library.playlists.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text("Aún no tienes listas.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(library.playlists.toList(), key = { it.name }) { p ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            TextButton(onClick = { onOpen(p.name) }) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(p.name, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        "${p.ids.size} canciones",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating) {
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text("Nueva lista") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    placeholder = { Text("Nombre") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (library.createPlaylist(newName)) {
                        newName = ""
                        creating = false
                    }
                }) { Text("Crear") }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("Cancelar") } }
        )
    }
}
