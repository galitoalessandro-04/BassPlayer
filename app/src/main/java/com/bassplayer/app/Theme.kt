package com.bassplayer.app

import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

val Pearl = Color(0xFFF6F4EF)
val NavyLight = Color(0xFF3F5F94)
val NavyDeep = Color(0xFF16233B)

private val BassColors = lightColorScheme(
    primary = NavyLight,
    onPrimary = Color.White,
    secondary = Color(0xFF6F93C9),
    onSecondary = Color.White,
    background = Pearl,
    onBackground = NavyDeep,
    surface = Color.White,
    onSurface = NavyDeep,
    surfaceVariant = Color(0xFFE4EAF4),
    onSurfaceVariant = Color(0xFF55627A),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFEEF2F9),
    outline = Color(0xFF9AA8C0),
    error = Color(0xFFD64545)
)

// Fuentes gruesas del propio sistema Android (no requieren descargar nada).
private val Heavy = FontFamily(Typeface.create("sans-serif-black", Typeface.NORMAL))
private val Bold = FontFamily(Typeface.create("sans-serif", Typeface.BOLD))
private val Medium = FontFamily(Typeface.create("sans-serif-medium", Typeface.NORMAL))

private val base = Typography()

private val BassTypography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = Heavy),
    displayMedium = base.displayMedium.copy(fontFamily = Heavy),
    displaySmall = base.displaySmall.copy(fontFamily = Heavy),
    headlineLarge = base.headlineLarge.copy(fontFamily = Heavy),
    headlineMedium = base.headlineMedium.copy(fontFamily = Heavy),
    headlineSmall = base.headlineSmall.copy(fontFamily = Heavy),
    titleLarge = base.titleLarge.copy(fontFamily = Heavy),
    titleMedium = base.titleMedium.copy(fontFamily = Heavy),
    titleSmall = base.titleSmall.copy(fontFamily = Heavy),
    bodyLarge = base.bodyLarge.copy(fontFamily = Bold),
    bodyMedium = base.bodyMedium.copy(fontFamily = Medium),
    bodySmall = base.bodySmall.copy(fontFamily = Medium),
    labelLarge = base.labelLarge.copy(fontFamily = Bold),
    labelMedium = base.labelMedium.copy(fontFamily = Medium),
    labelSmall = base.labelSmall.copy(fontFamily = Medium)
)

/** Fondo perla con manchas suaves de azul, que dan el efecto "cristal" a las tarjetas encima. */
@Composable
fun BassTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = BassColors, typography = BassTypography) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Pearl)
                .drawBehind {
                    drawRect(
                        Brush.radialGradient(
                            listOf(Color(0x664A6FA5), Color.Transparent),
                            center = Offset(size.width * 0.1f, size.height * 0.05f),
                            radius = size.width * 0.95f
                        )
                    )
                    drawRect(
                        Brush.radialGradient(
                            listOf(Color(0x5590B4E8), Color.Transparent),
                            center = Offset(size.width * 0.98f, size.height * 0.45f),
                            radius = size.width * 0.85f
                        )
                    )
                    drawRect(
                        Brush.radialGradient(
                            listOf(Color(0x44A9BFE6), Color.Transparent),
                            center = Offset(size.width * 0.15f, size.height * 0.98f),
                            radius = size.width * 0.95f
                        )
                    )
                }
        ) {
            content()
        }
    }
}
