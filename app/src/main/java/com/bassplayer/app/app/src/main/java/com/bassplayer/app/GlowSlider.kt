package com.bassplayer.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.max

/** Barra de progreso gruesa que "ilumina": azul marino intenso con un halo más oscuro por detrás. */
@Composable
fun GlowSlider(
    fraction: Float,
    onChange: (Float) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val onChangeState by rememberUpdatedState(onChange)
    val onFinishState by rememberUpdatedState(onFinish)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onChangeState((offset.x / size.width).coerceIn(0f, 1f))
                    onFinishState()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { onFinishState() },
                    onDragCancel = { onFinishState() }
                ) { change, _ ->
                    change.consume()
                    onChangeState((change.position.x / size.width).coerceIn(0f, 1f))
                }
            }
    ) {
        val barH = 12.dp.toPx()
        val cy = size.height / 2f
        val w = size.width
        val x = w * fraction.coerceIn(0f, 1f)
        val top = cy - barH / 2f
        val r = CornerRadius(barH / 2f, barH / 2f)

        // Pista que falta por reproducir: azul muy clarito.
        drawRoundRect(
            color = NavyLight.copy(alpha = 0.16f),
            topLeft = Offset(0f, top),
            size = Size(w, barH),
            cornerRadius = r
        )

        if (x > 0f) {
            // Halo oscuro por detrás.
            drawRoundRect(
                color = NavyDeep.copy(alpha = 0.22f),
                topLeft = Offset(0f, top + 5.dp.toPx()),
                size = Size(x, barH),
                cornerRadius = r
            )
            // Brillo en capas.
            for (i in 3 downTo 1) {
                val g = i * 3.dp.toPx()
                drawRoundRect(
                    color = NavyLight.copy(alpha = 0.11f),
                    topLeft = Offset(0f, top - g),
                    size = Size(x, barH + 2f * g),
                    cornerRadius = CornerRadius(barH / 2f + g, barH / 2f + g)
                )
            }
            // Parte ya reproducida.
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color(0xFF2D4A7C), NavyLight),
                    startX = 0f,
                    endX = max(x, 1f)
                ),
                topLeft = Offset(0f, top),
                size = Size(x, barH),
                cornerRadius = r
            )
        }

        // Bolita con resplandor.
        val knob = 11.dp.toPx()
        drawCircle(NavyLight.copy(alpha = 0.22f), radius = knob + 9.dp.toPx(), center = Offset(x, cy))
        drawCircle(NavyLight.copy(alpha = 0.35f), radius = knob + 4.dp.toPx(), center = Offset(x, cy))
        drawCircle(Color.White, radius = knob, center = Offset(x, cy))
        drawCircle(NavyLight, radius = knob - 3.dp.toPx(), center = Offset(x, cy))
    }
}
