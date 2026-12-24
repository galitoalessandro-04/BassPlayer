package com.bassplayer.app

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.Player

@Composable
fun NowPlayingScreen(song: Song?, onClose: () -> Unit) {
    val ui = Core.ui
    val bass = Core.bass
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var showEq by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf<Float?>(null) }

    fun toggleBass(on: Boolean) {
        bass.turn(on)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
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
            IconButton(onClick = { showQueue = true }) {
                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Cola de reproducción")
            }
        }

        Spacer(Modifier.height(8.dp))
        Artwork(
            song,
            Modifier
                .fillMaxWidth(0.82f)
                .aspectRatio(1f)
                .graphicsLayer {
                    val s = 1f + 0.04f * bass.level
                    scaleX = s
                    scaleY = s
                },
            px = 600,
            corner = 20.dp
        )

        Spacer(Modifier.height(20.dp))
        Text(
            song?.title ?: "Nada sonando",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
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

        Spacer(Modifier.height(8.dp))
        val fraction = drag ?: if (ui.durationMs > 0) ui.positionMs.toFloat() / ui.durationMs else 0f
        Slider(
            value = fraction.coerceIn(0f, 1f),
            onValueChange = { drag = it },
            onValueChangeFinished = {
                drag?.let { ui.seekTo((it * ui.durationMs).toLong()) }
                drag = null
            }
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val shown = drag?.let { (it * ui.durationMs).toLong() } ?: ui.positionMs
            Text(formatTime(shown), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Text(formatTime(ui.durationMs), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }

        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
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
                Icon(Icons.Filled.SkipPrevious, contentDescription = "Anterior", modifier = Modifier.size(36.dp))
            }
            FilledIconButton(onClick = { ui.togglePlay() }, modifier = Modifier.size(68.dp)) {
                Icon(
                    if (ui.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = "Reproducir o pausar",
                    modifier = Modifier.size(38.dp)
                )
            }
            IconButton(onClick = { ui.next() }) {
                Icon(Icons.Filled.SkipNext, contentDescription = "Siguiente", modifier = Modifier.size(36.dp))
            }
            IconButton(onClick = { ui.cycleRepeat() }) {
                Icon(
                    if (ui.repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                    contentDescription = "Repetir",
                    tint = if (ui.repeatMode != Player.REPEAT_MODE_OFF) colors.primary else colors.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Glass(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Vibration,
                        contentDescription = null,
                        tint = if (bass.enabled) colors.secondary else colors.onSurfaceVariant
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("MODO BASS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "El motor de vibración actúa como subwoofer",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Switch(checked = bass.enabled, onCheckedChange = { toggleBass(it) })
                }

                if (!bass.hasMotor) {
                    Text(
                        "Este celular no tiene motor de vibración.",
                        color = colors.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                if (bass.enabled) {
                    val msg = when (bass.status) {
                        BassStatus.ANALYZING -> "Analizando los graves de esta canción… unos segundos."
                        BassStatus.FAILED -> "No pude analizar esta canción (formato no compatible)."
                        else -> null
                    }
                    if (msg != null) {
                        Text(
                            msg,
                            color = if (bass.status == BassStatus.FAILED) colors.error else colors.secondary,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }

                if (bass.enabled) {
                    Spacer(Modifier.height(12.dp))
                    Text("Nivel de graves", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { bass.level },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = colors.secondary
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Intensidad: ${(bass.intensity * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = bass.intensity,
                        onValueChange = { bass.changeIntensity(it) },
                        valueRange = 0.1f..1f
                    )
                    Text("Sensibilidad: ${(bass.sensitivity * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = bass.sensitivity,
                        onValueChange = { bass.changeSensitivity(it) }
                    )
                    Text("Adelantar vibración: ${bass.syncMs} ms", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = bass.syncMs.toFloat(),
                        onValueChange = { bass.changeSync(it.toInt()) },
                        valueRange = -200f..300f
                    )
                    Text(
                        "Si la vibración llega tarde al golpe, sube este valor. Si llega antes, bájalo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    if (!bass.hasAmplitudeControl) {
                        Text(
                            "Tu motor solo admite encendido y apagado: no se puede regular la fuerza, solo cuándo vibra.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { bass.testPulse() }) {
                    Text("Probar vibración")
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { showEq = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Equalizer, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Ecualizador")
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showEq) EqualizerDialog { showEq = false }
    if (showQueue) QueueDialog { showQueue = false }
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

@Composable
fun QueueDialog(onDismiss: () -> Unit) {
    val player = Core.player
    val ui = Core.ui
    val count = remember(ui.queueVersion) { player.mediaItemCount }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cola ($count)") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
        text = {
            if (count == 0) {
                Text("La cola está vacía.")
            } else {
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    items(count) { i ->
                        if (i < player.mediaItemCount) {
                            val item = player.getMediaItemAt(i)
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
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        item.mediaMetadata.title?.toString() ?: "Sin título",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        item.mediaMetadata.artist?.toString() ?: "",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { player.removeMediaItem(i) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Quitar de la cola")
                                }
                            }
                        }
                    }
                }
            }
        }
    )
}
