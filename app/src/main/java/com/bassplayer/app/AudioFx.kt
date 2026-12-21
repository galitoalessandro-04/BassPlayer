package com.bassplayer.app

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/** Ecualizador de bandas y "bass boost" del sistema sobre la salida de audio del reproductor. */
class AudioFx(context: Context, private val player: ExoPlayer) {

    private val prefs = context.getSharedPreferences("fx", Context.MODE_PRIVATE)
    private var eq: Equalizer? = null
    private var boost: BassBoost? = null

    var available by mutableStateOf(false)
        private set
    var eqEnabled by mutableStateOf(prefs.getBoolean("eqEnabled", false))
        private set
    var bandFreqsHz by mutableStateOf<List<Int>>(emptyList())
        private set
    /** Nivel de cada banda en milibelios. */
    val bandLevels = mutableStateListOf<Int>()
    var minLevel by mutableIntStateOf(-1500)
        private set
    var maxLevel by mutableIntStateOf(1500)
        private set
    var boostSupported by mutableStateOf(false)
        private set
    var boostStrength by mutableIntStateOf(prefs.getInt("boost", 0))
        private set

    init {
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                attach()
            }
        })
        attach()
    }

    private fun attach() {
        release()
        val id = player.audioSessionId
        if (id == C.AUDIO_SESSION_ID_UNSET) return

        try {
            val eqObj = Equalizer(0, id)
            val range = eqObj.bandLevelRange
            minLevel = range[0].toInt()
            maxLevel = range[1].toInt()
            val bands = eqObj.numberOfBands.toInt()
            val saved = prefs.getString("levels", null)
                ?.split(",")
                ?.mapNotNull { it.toIntOrNull() }
                ?: emptyList()
            val freqs = ArrayList<Int>()
            bandLevels.clear()
            for (b in 0 until bands) {
                freqs.add(eqObj.getCenterFreq(b.toShort()) / 1000)
                val lvl = (saved.getOrNull(b) ?: 0).coerceIn(minLevel, maxLevel)
                bandLevels.add(lvl)
                eqObj.setBandLevel(b.toShort(), lvl.toShort())
            }
            bandFreqsHz = freqs
            eqObj.setEnabled(eqEnabled)
            eq = eqObj
            available = true
        } catch (e: Exception) {
            available = false
        }

        try {
            val bb = BassBoost(0, id)
            boostSupported = bb.strengthSupported
            if (boostSupported) {
                bb.setStrength(boostStrength.toShort())
                bb.setEnabled(boostStrength > 0)
            }
            boost = bb
        } catch (e: Exception) {
            boostSupported = false
        }
    }

    private fun release() {
        try {
            eq?.release()
            boost?.release()
        } catch (e: Exception) {
            // nada que hacer
        }
        eq = null
        boost = null
    }

    private fun saveLevels() {
        prefs.edit().putString("levels", bandLevels.joinToString(",")).apply()
    }

    fun changeEq(value: Boolean) {
        eqEnabled = value
        prefs.edit().putBoolean("eqEnabled", value).apply()
        try {
            eq?.setEnabled(value)
        } catch (e: Exception) {
            // nada que hacer
        }
    }

    fun setBand(index: Int, level: Int, save: Boolean = true) {
        if (index !in bandLevels.indices) return
        val v = level.coerceIn(minLevel, maxLevel)
        bandLevels[index] = v
        try {
            eq?.setBandLevel(index.toShort(), v.toShort())
        } catch (e: Exception) {
            // nada que hacer
        }
        if (save) saveLevels()
    }

    fun applyPreset(name: String) {
        val curve = PRESETS[name] ?: return
        val n = bandLevels.size
        if (n == 0) return
        for (i in 0 until n) {
            val pos = if (n == 1) 0f else i * (curve.size - 1).toFloat() / (n - 1)
            val lo = pos.toInt().coerceAtMost(curve.size - 1)
            val hi = (lo + 1).coerceAtMost(curve.size - 1)
            val v = curve[lo] + (curve[hi] - curve[lo]) * (pos - lo)
            setBand(i, (v * maxLevel).toInt(), save = false)
        }
        saveLevels()
        changeEq(true)
    }

    fun setBoost(value: Int) {
        boostStrength = value
        prefs.edit().putInt("boost", value).apply()
        try {
            boost?.let {
                it.setStrength(value.toShort())
                it.setEnabled(value > 0)
            }
        } catch (e: Exception) {
            // nada que hacer
        }
    }

    companion object {
        /** Curvas de 5 puntos (graves -> agudos), de -1 a 1 sobre el rango del ecualizador. */
        val PRESETS: Map<String, FloatArray> = linkedMapOf(
            "Plano" to floatArrayOf(0f, 0f, 0f, 0f, 0f),
            "Bass+" to floatArrayOf(0.9f, 0.6f, 0f, 0f, 0f),
            "Rock" to floatArrayOf(0.5f, 0.2f, -0.3f, 0.3f, 0.6f),
            "Pop" to floatArrayOf(-0.2f, 0.3f, 0.5f, 0.3f, -0.2f),
            "Voz" to floatArrayOf(-0.4f, 0f, 0.6f, 0.4f, 0f)
        )
    }
}
