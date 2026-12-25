package com.bassplayer.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(song: Song?, byId: Map<Long, Song>, onClose: () -> Unit) {
    val ui = Core.ui
    val bass = Core.bass
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val scaffoldState = rememberBottomSheetScaffoldState()
    var showEq by remember { mutableStateOf(false) }
    var showBass by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf<Float?>(null) }
    val screenH = LocalConfiguration.current.screenHeightDp

    // Con la hoja abierta, "atrás" la baja en vez de salir del reproductor.
    BackHandler(enabled = scaffoldState.bottomSheetState.currentValue == SheetValue.Expanded) {
        scope.launch { scaffoldState.bottomSheetState.partialExpand() }
    }

    BottomSheetScaffold(
        scaffoldState = scaffoldState,
        sheetPeekHeight = 120.dp,
        containerColor = Color.Transparent,
        sheetContainerColor = Color.White.copy(alpha = 0.92f),
        sheetShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        sheetContent = { QueueSheet(byId, (screenH * 0.55f).toInt()) }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
            BlurBackdrop(song)

            Column(
                Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Cerrar")
                    }
                    Text(
                        "Reproduciendo",
                        Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.width(48.dp))
                }

                Spacer(Modifier.height(4.dp))
                Artwork(
                    song,
                    Modifier
                        .fillMaxWidth(0.64f)
                        .aspectRatio(1f)
                        .graphicsLayer {
                            val s = 1f + 0.04f * bass.level
                            scaleX = s
                            scaleY = s
                        },
                    px = 600,
                    corner = 22.dp
                )

                Spacer(Modifier.height(14.dp))
                Text(
                    song?.title ?: "Nada sonando",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    song?.artist ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(6.dp))
                val fraction = drag ?: if (ui.durationMs > 0) ui.positionMs.toFloat() / ui.durationMs else 0f
                GlowSlider(
                    fraction = fraction,
                    onChange = { drag = it },
                    onFinish = {
                        drag?.let { ui.seekTo((it * ui.durationMs).toLong()) }
                        drag = null
                    },
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val shown = drag?.let { (it * ui.durationMs).toLong() } ?: ui.positionMs
                    Text(formatTime(shown), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Text(formatTime(ui.durationMs), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }

                // "Cajón" de cristal con los cinco botones de control.
                Spacer(Modifier.height(10.dp))
                Glass(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { ui.toggleShuffle() }) {
                            Icon(
                                Icons.Filled.Shuffle,
                                contentDescription = "Aleatorio",
                                tint = if (ui.shuffle) colors.primary else colors.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { ui.previous() }) {
                            Icon(Icons.Filled.SkipPrevious, contentDescription = "Anterior", modifier = Modifier.size(34.dp))
                        }
                        FilledIconButton(onClick = { ui.togglePlay() }, modifier = Modifier.size(62.dp)) {
                            Icon(
                                if (ui.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = "Reproducir o pausar",
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        IconButton(onClick = { ui.next() }) {
                            Icon(Icons.Filled.SkipNext, contentDescription = "Siguiente", modifier = Modifier.size(34.dp))
                        }
                        IconButton(onClick = { ui.cycleRepeat() }) {
                            Icon(
                                if (ui.repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                                contentDescription = "Repetir",
                                tint = if (ui.repeatMode != Player.REPEAT_MODE_OFF) colors.primary else colors.onSurfaceVariant
                            )
                        }
                    }
                }

                // Modo bass (con interruptor rápido) y Ecualizador, cada uno en su botón.
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Glass(Modifier.weight(1f), corner = 22.dp) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { showBass = true }
                                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Vibration,
                                contentDescription = null,
                                tint = if (bass.enabled) colors.primary else colors.onSurfaceVariant
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Modo bass",
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1
                            )
                            Switch(
                                checked = bass.enabled,
                                onCheckedChange = { bass.turn(it) },
                                modifier = Modifier.scale(0.78f)
                            )
                        }
                    }
                    Glass(Modifier.weight(1f), corner = 22.dp) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { showEq = true }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Equalizer, contentDescription = null, tint = colors.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Ecualizador", style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showBass) BassSheet { showBass = false }
    if (showEq) EqualizerDialog { showEq = false }
}

/** Hoja "A continuación": asoma abajo y se jala hacia arriba para ver la cola completa. */
@Composable
fun QueueSheet(byId: Map<Long, Song>, heightDp: Int) {
    val player = Core.player
    val ui = Core.ui
    val colors = MaterialTheme.colorScheme
    val version = ui.queueVersion
    val count = player.mediaItemCount
    val listState = rememberLazyListState()
    val currentIndex = player.currentMediaItemIndex

    LaunchedEffect(ui.mediaId, version) {
        if (count > 0 && currentIndex >= 0 && currentIndex < count) {
            listState.scrollToItem(currentIndex)
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .padding(horizontal = 16.dp)
    ) {
        Text(
            "A continuación",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        if (count == 0) {
            Text("La cola está vacía.", color = colors.onSurfaceVariant)
        } else {
            LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
                items(count) { i ->
                    if (i < player.mediaItemCount) {
                        val item = player.getMediaItemAt(i)
                        val s = item.mediaId.toLongOrNull()?.let { byId[it] }
                        val isCurrent = item.mediaId == ui.mediaId
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    player.seekTo(i, 0L)
                                    player.play()
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Artwork(s, Modifier.size(44.dp), px = 128, corner = 8.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.mediaMetadata.title?.toString() ?: "Sin título",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (isCurrent) colors.primary else colors.onSurface
                                )
                                Text(
                                    item.mediaMetadata.artist?.toString() ?: "",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            if (isCurrent) {
                                Icon(
                                    Icons.Filled.Equalizer,
                                    contentDescription = "Suena ahora",
                                    tint = colors.primary,
                                    modifier = Modifier.padding(end = 12.dp)
                                )
                            } else {
                                IconButton(onClick = { player.removeMediaItem(i) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Quitar de la cola")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EqualizerDialog(onDismiss: () -> Unit) {
    val fx = Core.fx
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ecualizador") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (!fx.available) {
                    Text("Este dispositivo no permite ecualizar esta salida de audio.")
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Activar", Modifier.weight(1f))
                        Switch(checked = fx.eqEnabled, onCheckedChange = { fx.changeEq(it) })
                    }
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudioFx.PRESETS.keys.forEach { name ->
                            AssistChip(onClick = { fx.applyPreset(name) }, label = { Text(name) })
                        }
                    }
                    fx.bandFreqsHz.forEachIndexed { i, hz ->
                        val label = if (hz >= 1000) "${"%.1f".format(hz / 1000f)} kHz" else "$hz Hz"
                        Text(label, style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = (fx.bandLevels.getOrNull(i) ?: 0).toFloat(),
                            onValueChange = { fx.setBand(i, it.toInt()) },
                            valueRange = fx.minLevel.toFloat()..fx.maxLevel.toFloat()
                        )
                    }
                }
                if (fx.boostSupported) {
                    Spacer(Modifier.height(8.dp))
                    Text("Bass boost del sistema", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = fx.boostStrength.toFloat(),
                        onValueChange = { fx.setBoost(it.toInt()) },
                        valueRange = 0f..1000f
                    )
                }
            }
        }
    )
}
