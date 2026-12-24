package com.bassplayer.app

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import kotlin.math.max

enum class BassStatus { OFF, ANALYZING, READY, FAILED }

/**
 * MODO BASS: analiza cada canción por adelantado, encuentra los golpes de bajo y
 * hace vibrar el motor en el instante exacto, adelantándose lo que tarda el motor en arrancar.
 */
class BassEngine(private val context: Context, private val player: ExoPlayer) {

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

    /** Milisegundos que la vibración se adelanta al sonido (negativo = se retrasa). */
    var syncMs by mutableIntStateOf(prefs.getInt("syncMs", 60))
        private set

    /** Nivel de grave actual (0..1), para el medidor y la carátula. */
    var level by mutableFloatStateOf(0f)
        private set
    var status by mutableStateOf(BassStatus.OFF)
        private set

    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val cache = LinkedHashMap<String, BassMap>()
    private val pending = HashSet<String>()
    private val failed = HashSet<String>()

    @Volatile
    private var wanted: Set<String> = emptySet()

    private var map: BassMap? = null
    private var mapId: String? = null
    private var idx = 0
    private var running = false

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            if (!enabled || !player.isPlaying) {
                running = false
                return
            }
            val m = map
            if (m != null) {
                val pos = player.currentPosition
                val target = pos + syncMs

                // Si hubo un salto (avanzar/retroceder), se recoloca el puntero.
                if ((idx > 0 && m.times[idx - 1] > target + 200) ||
                    (idx < m.times.size && m.times[idx] < target - 1000)
                ) {
                    idx = firstAfter(m.times, target)
                }

                while (idx < m.times.size && m.times[idx] <= target) {
                    val late = target - m.times[idx]
                    if (late <= 80) fire(m.strengths[idx])
                    idx++
                }

                val frame = (pos / BassMap.FRAME_MS).toInt()
                val e = if (frame >= 0 && frame < m.env.size) m.env[frame] else 0f
                level = max(e, level * 0.9f)
            }
            handler.postDelayed(this, 8)
        }
    }

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                refresh()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (enabled) {
                    loadFor(mediaItem)
                    prefetchNext()
                    reposition()
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                reposition()
            }
        })
        if (enabled) {
            loadFor(player.currentMediaItem)
            prefetchNext()
        }
    }

    fun turn(value: Boolean) {
        enabled = value
        prefs.edit().putBoolean("enabled", value).apply()
        if (value) {
            loadFor(player.currentMediaItem)
            prefetchNext()
        } else {
            map = null
            wanted = emptySet()
            status = BassStatus.OFF
        }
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

    fun changeSync(value: Int) {
        syncMs = value
        prefs.edit().putInt("syncMs", value).apply()
        reposition()
    }

    /** Pulso de prueba para sentir el motor sin necesidad de música. */
    fun testPulse() {
        pulse(1f)
    }

    private fun refresh() {
        handler.removeCallbacks(tick)
        if (enabled && player.isPlaying) {
            running = true
            reposition()
            handler.post(tick)
        } else {
            running = false
            level = 0f
            try {
                vibrator.cancel()
            } catch (e: Exception) {
                // nada que hacer
            }
        }
    }

    private fun reposition() {
        val m = map ?: return
        idx = firstAfter(m.times, player.currentPosition + syncMs)
    }

    private fun firstAfter(times: IntArray, target: Long): Int {
        var lo = 0
        var hi = times.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (times[mid] <= target) lo = mid + 1 else hi = mid
        }
        return lo
    }

    private fun loadFor(item: MediaItem?) {
        if (item == null) {
            map = null
            mapId = null
            status = BassStatus.OFF
            return
        }
        val id = item.mediaId
        mapId = id
        wanted = setOf(id)
        val cached = cache[id]
        when {
            cached != null -> {
                map = cached
                status = BassStatus.READY
                reposition()
            }
            failed.contains(id) -> {
                map = null
                status = BassStatus.FAILED
            }
            else -> {
                map = null
                status = BassStatus.ANALYZING
                startAnalysis(item)
            }
        }
    }

    private fun prefetchNext() {
        val next = player.nextMediaItemIndex
        if (next == C.INDEX_UNSET) return
        val item = player.getMediaItemAt(next)
        wanted = wanted + item.mediaId
        if (!cache.containsKey(item.mediaId) && !failed.contains(item.mediaId)) {
            startAnalysis(item)
        }
    }

    private fun startAnalysis(item: MediaItem) {
        val id = item.mediaId
        val uri = item.localConfiguration?.uri
        if (uri == null) {
            failed.add(id)
            if (mapId == id) status = BassStatus.FAILED
            return
        }
        if (!pending.add(id)) return

        executor.execute {
            var cancelled = false
            val result: BassMap? = try {
                BassAnalyzer.analyze(context, uri) { wanted.contains(id) }
            } catch (e: CancellationException) {
                cancelled = true
                null
            } catch (e: Throwable) {
                null
            }
            val wasCancelled = cancelled
            handler.post {
                pending.remove(id)
                if (!wasCancelled) {
                    if (result != null) {
                        cache[id] = result
                        if (cache.size > 12) cache.remove(cache.keys.first())
                    } else {
                        failed.add(id)
                    }
                    if (mapId == id) {
                        if (result != null) {
                            map = result
                            status = BassStatus.READY
                            reposition()
                        } else {
                            status = BassStatus.FAILED
                        }
                    }
                } else if (mapId == id && enabled) {
                    startAnalysis(item)
                }
            }
        }
    }

    private fun fire(strength: Float) {
        val gate = 0.65f - 0.6f * sensitivity
        if (strength < gate) return
        val rel = ((strength - gate) / (1f - gate)).coerceIn(0f, 1f)
        level = max(level, 0.5f + 0.5f * rel)
        pulse(0.4f + 0.6f * rel)
    }

    private fun pulse(power: Float) {
        if (!hasMotor) return
        val duration = (40 + 50 * power).toLong()
        val amp = (power * intensity * 255f).toInt().coerceIn(1, 255)
        try {
            if (hasAmplitudeControl) {
                vibrator.vibrate(VibrationEffect.createOneShot(duration, amp))
            } else {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            }
        } catch (e: Exception) {
            // nada que hacer
        }
    }
}
