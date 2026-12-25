package com.bassplayer.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Hoja con todos los ajustes del modo bass y la curva de graves. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BassSheet(onDismiss: () -> Unit) {
    val bass = Core.bass
    val colors = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xF2F6F4EF)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Vibration, contentDescription = null, tint = colors.primary)
                Spacer(Modifier.width(10.dp))
                Text("Modo bass", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Switch(checked = bass.enabled, onCheckedChange = { bass.turn(it) })
            }

            if (!bass.hasMotor) {
                Text(
                    "Este celular no tiene motor de vibración.",
                    color = colors.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 6.dp)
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
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.7f))
                    .padding(12.dp)
            ) {
                Column {
                    Text(
                        "Curva de graves",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant
                    )
                    BassCurve()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("● golpe detectado", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        Text("│ posición actual", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
            }

            LabeledSlider(
                "Intensidad", "${(bass.intensity * 100).toInt()}%",
                bass.intensity, { bass.changeIntensity(it) }, 0.1f..1f
            )
            LabeledSlider(
                "Sensibilidad", "${(bass.sensitivity * 100).toInt()}%",
                bass.sensitivity, { bass.changeSensitivity(it) }, 0f..1f
            )
            LabeledSlider(
                "Adelantar vibración", "${bass.syncMs} ms",
                bass.syncMs.toFloat(), { bass.changeSync(it.toInt()) }, -200f..300f
            )
            Text(
                "Si la vibración llega tarde al golpe, sube este valor. Si llega antes, bájalo.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            LabeledSlider(
                "Vibración mínima", "${(bass.minVib * 100).toInt()}%",
                bass.minVib, { bass.changeMin(it) }, 0f..1f
            )
            LabeledSlider(
                "Vibración máxima", "${(bass.maxVib * 100).toInt()}%",
                bass.maxVib, { bass.changeMax(it) }, 0f..1f
            )
            if (!bass.hasAmplitudeControl) {
                Text(
                    "Tu motor solo admite encendido y apagado: no se puede regular la fuerza, solo cuándo vibra.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(8.dp))
            ToggleRow(
                title = "Modo ahorro",
                subtitle = "Vibrar solo en los golpes fuertes",
                checked = bass.saving,
                onChecked = { bass.changeSaving(it) }
            )

            var menu by remember { mutableStateOf(false) }
            ToggleRow(
                title = "Apagado automático",
                subtitle = "Apaga el modo bass tras ${bass.autoOffMin} min seguidos",
                checked = bass.autoOffEnabled,
                onChecked = { bass.changeAutoOff(it) }
            ) {
                Box {
                    Text(
                        "${bass.autoOffMin} min ⌄",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary,
                        modifier = Modifier
                            .border(1.dp, colors.outline, RoundedCornerShape(10.dp))
                            .clickable { menu = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        listOf(15, 30, 60, 120).forEach { minutes ->
                            DropdownMenuItem(
                                text = { Text("$minutes min") },
                                onClick = {
                                    bass.changeAutoMin(minutes)
                                    menu = false
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
            }

            Spacer(Modifier.height(14.dp))
            OutlinedButton(onClick = { bass.testPulse() }, modifier = Modifier.fillMaxWidth()) {
                Text("Probar vibración")
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    onChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(valueText, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
    }
    Slider(value = value, onValueChange = onChange, valueRange = range)
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    extra: @Composable () -> Unit = {}
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        extra()
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

/** Curva de los graves alrededor del momento actual, con los golpes detectados y la posición. */
@Composable
fun BassCurve() {
    val bass = Core.bass
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(84.dp)
    ) {
        val m = bass.currentMap
        val pos = bass.positionMs
        val w = size.width
        val h = size.height
        val pad = 8.dp.toPx()

        if (m == null || m.env.isEmpty()) {
            drawLine(
                color = NavyLight.copy(alpha = 0.3f),
                start = Offset(0f, h * 0.75f),
                end = Offset(w, h * 0.75f),
                strokeWidth = 2.dp.toPx()
            )
        } else {
            val windowMs = 6000L
            val startMs = pos - windowMs / 2
            val points = 120

            val path = Path()
            for (p in 0..points) {
                val t = startMs + windowMs * p / points
                val v = m.envAt(t)
                val x = w * p / points
                val y = h - pad - v * (h - 2f * pad)
                if (p == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = NavyLight,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            for (k in m.times.indices) {
                val t = m.times[k].toLong()
                if (t < startMs || t > startMs + windowMs) continue
                val x = w * (t - startMs).toFloat() / windowMs.toFloat()
                val y = h - pad - m.envAt(t) * (h - 2f * pad)
                drawCircle(Color(0xFF6F93C9), radius = 4.dp.toPx(), center = Offset(x, y))
            }
        }

        // Posición actual en la canción.
        drawLine(
            color = line,
            start = Offset(w / 2f, 0f),
            end = Offset(w / 2f, h),
            strokeWidth = 1.5.dp.toPx()
        )
    }
}
