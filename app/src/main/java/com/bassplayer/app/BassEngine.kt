package com.bassplayer.app

import android.content.Context
import android.media.audiofx.Visualizer
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * MODO BASS: analiza los graves (aprox. 40-150 Hz) de lo que suena y hace vibrar
 * el motor del celular en sincronía, como si fuera un subwoofer.
 */
class BassEngine(context: Context, private val player: ExoPlayer) {

    private val prefs = context.getSharedPreferences("bass", Context.MODE_PRIVATE)

    private val vibrator: Vibrator =
        if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    val hasMotor: Boolean = vibrator.hasVibrator()
    val hasAmplitudeControl: Boolean = vibrator.hasAmplitudeControl()

    var enabled by mutableStateOf(prefs.getBoolean("enabled", false))
        private set
    var intensity by mutableFloatStateOf(prefs.getFloat("intensity", 0.8f))
        private set
    var sensitivity by mutableFloatStateOf(prefs.getFloat("sensitivity", 0.5f))
        private set
    /** Nivel de grave actual (0..1), para el medidor de la pantalla. */
    var level by mutableFloatStateOf(0f)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var visualizer: Visualizer? = null
    private var peak = 30f

    private val captureListener = object : Visualizer.OnDataCaptureListener {
        override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}

        override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {
            if (fft != null) processFft(fft, samplingRate)
        }
    }

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                refresh()
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                stopVisualizer()
                refresh()
            }
        })
    }

    fun turn(value: Boolean) {
        enabled = value
        if (value) error = null
        prefs.edit().putBoolean("enabled", value).apply()
        refresh()
    }

    fun changeIntensity(value: Float) {
        intensity = value
        prefs.edit().putFloat("intensity", value).apply()
    }

    fun changeSensitivity(value: Float) {
        sensitivity = value
        prefs.edit().putFloat("sensitivity", value).apply()
    }

    fun reportError(message: String) {
        error = message
        enabled = false
        prefs.edit().putBoolean("enabled", false).apply()
        stopVisualizer()
    }

    /** Pulso de prueba para sentir el motor sin necesidad de música. */
    fun testPulse() {
        if (!hasMotor) return
        val amp = (255 * intensity).toInt().coerceIn(1, 255)
        if (hasAmplitudeControl) {
            vibrator.vibrate(VibrationEffect.createOneShot(350, amp))
        } else {
            vibrator.vibrate(VibrationEffect.createOneShot(350, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private fun refresh() {
        if (enabled && player.isPlaying) startVisualizer() else stopVisualizer()
    }

    private fun startVisualizer() {
        if (visualizer != null) return
        val sessionId = player.audioSessionId
        if (sessionId == C.AUDIO_SESSION_ID_UNSET) return
        try {
            val viz = Visualizer(sessionId)
            viz.setEnabled(false)
            viz.setCaptureSize(Visualizer.getCaptureSizeRange()[1])
            viz.setDataCaptureListener(captureListener, Visualizer.getMaxCaptureRate(), false, true)
            viz.setEnabled(true)
            visualizer = viz
            error = null
        } catch (e: Exception) {
            reportError("No se pudo analizar el audio. Revisa que el permiso de micrófono esté permitido (la app no graba: solo lee el audio que ella misma reproduce).")
        }
    }

    private fun stopVisualizer() {
        visualizer?.let {
            try {
                it.setEnabled(false)
                it.release()
            } catch (e: Exception) {
                // nada que hacer
            }
        }
        visualizer = null
        vibrator.cancel()
        level = 0f
    }

    private fun processFft(fft: ByteArray, samplingRateMilliHz: Int) {
        val n = fft.size
        val binHz = samplingRateMilliHz / 1000f / n
        if (binHz <= 0f) return
        val maxBin = min(n / 2 - 1, max(1, (150f / binHz).toInt()))

        var energy = 0f
        for (k in 1..maxBin) {
            val re = fft[2 * k].toInt()
            val im = fft[2 * k + 1].toInt()
            energy += sqrt((re * re + im * im).toFloat())
        }

        // Control automático de ganancia: compara contra el pico reciente.
        peak = max(max(energy, peak * 0.985f), 25f)
        val norm = energy / peak
        val gate = 0.85f - 0.7f * sensitivity
        val x = ((norm - gate) / (1f - gate)).coerceIn(0f, 1f)
        level = x
        vibrate(x)
    }

    private fun vibrate(x: Float) {
        if (x < 0.03f) {
            vibrator.cancel()
            return
        }
        val strength = x.pow(0.8f) * intensity
        if (hasAmplitudeControl) {
            val amp = (strength * 255f).toInt().coerceIn(1, 255)
            vibrator.vibrate(VibrationEffect.createOneShot(70, amp))
        } else if (strength > 0.3f) {
            vibrator.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}
