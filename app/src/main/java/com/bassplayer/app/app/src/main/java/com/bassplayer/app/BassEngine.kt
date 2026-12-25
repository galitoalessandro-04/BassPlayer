package com.bassplayer.app

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class BassStatus { OFF, ANALYZING, READY, FAILED }

/**
 * MODO BASS: analiza cada canción por adelantado y hace vibrar el motor como UNA sola línea
 * continua que sigue el nivel del bajo (entre un mínimo y un máximo de fuerza), con los golpes
 * fuertes (bombo) un poco más marcados dentro de esa misma línea. No hay pulsos sueltos.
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
    var intensity by mutableFloatStateOf(prefs.getFloat("intensity", 0.9f))
        private set
    var sensitivity by mutableFloatStateOf(prefs.getFloat("sensitivity", 0.5f))
        private set

    /** Milisegundos que la vibración se adelanta al sonido (negativo = se retrasa). */
    var syncMs by mutableIntStateOf(prefs.getInt("syncMs", 60))
        private set

    /** Fuerza mínima y máxima de la vibración (0..1) mientras hay bajo. */
    var minVib by mutableFloatStateOf(prefs.getFloat("minVib", 0.25f))
        private set
    var maxVib by mutableFloatStateOf(prefs.getFloat("maxVib", 0.85f))
        private set

    /** Modo ahorro: vibra solo en los golpes fuertes. */
    var saving by mutableStateOf(prefs.getBoolean("saving", false))
        private set

    /** Apagado automático del modo bass tras cierto tiempo seguido (cuida motor y batería). */
    var autoOffEnabled by mutableStateOf(prefs.getBoolean("autoOffEnabled", true))
        private set
    var autoOffMin by mutableIntStateOf(prefs.getInt("autoOffMin", 30))
        private set

    /** Nivel de grave actual (0..1), para el medidor y la carátula. */
    var level by mutableFloatStateOf(0f)
        private set
    var status by mutableStateOf(BassStatus.OFF)
        private set

    /** Datos para dibujar la curva de graves. */
    var currentMap by mutableStateOf<BassMap?>(null)
        private set
    var positionMs by mutableLongStateOf(0L)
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
    private var running = false
    private var needRebuild = true
    private var lastChunkAt = 0L
    private var lastChunkPos = 0L
    private var lastTickAt = 0L
    private var activeMs = 0L

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            if (!enabled || !player.isPlaying) {
                running = false
                return
            }
            val now = SystemClock.elapsedRealtime()
            val dt = (now - lastTickAt).coerceIn(0L, 500L)
            lastTickAt = now

            val pos = player.currentPosition
            positionMs = pos
            val m = map
            level = if (m != null) shape(m, pos) else 0f

            activeMs += dt
            if (autoOffEnabled && activeMs >= autoOffMin * 60_000L) {
                turn(false)
                Toast.makeText(
                    context,
                    "Modo bass apagado para cuidar el motor y la batería",
                    Toast.LENGTH_LONG
                ).show()
                return
            }

            if (m != null) {
                val expected = lastChunkPos + (now - lastChunkAt)
                val jumped = abs(pos - expected) > 150L
                if (needRebuild || jumped || now - lastChunkAt >= REFRESH_MS) {
                    sendChunk(m, pos, now)
                }
            }
            handler.postDelayed(this, TICK_MS)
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
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                needRebuild = true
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
            activeMs = 0L
            loadFor(player.currentMediaItem)
            prefetchNext()
        } else {
            setMap(null)
            wanted = emptySet()
            status = BassStatus.OFF
        }
        refresh()
    }

    fun changeIntensity(value: Float) {
        intensity = value
        prefs.edit().putFloat("intensity", value).apply()
        needRebuild = true
    }

    fun changeSensitivity(value: Float) {
        sensitivity = value
        prefs.edit().putFloat("sensitivity", value).apply()
        needRebuild = true
    }

    fun changeSync(value: Int) {
        syncMs = value
        prefs.edit().putInt("syncMs", value).apply()
        needRebuild = true
    }

    fun changeMin(value: Float) {
        minVib = min(value, maxVib)
        prefs.edit().putFloat("minVib", minVib).apply()
        needRebuild = true
    }

    fun changeMax(value: Float) {
        maxVib = max(value, minVib)
        prefs.edit().putFloat("maxVib", maxVib).apply()
        needRebuild = true
    }

    fun changeSaving(value: Boolean) {
        saving = value
        prefs.edit().putBoolean("saving", value).apply()
        needRebuild = true
    }

    fun changeAutoOff(value: Boolean) {
        autoOffEnabled = value
        prefs.edit().putBoolean("autoOffEnabled", value).apply()
    }

    fun changeAutoMin(value: Int) {
        autoOffMin = value
        prefs.edit().putInt("autoOffMin", value).apply()
    }

    /** Vibración de prueba para sentir el motor sin necesidad de música. */
    fun testPulse() {
        if (!hasMotor) return
        val amp = (maxVib * intensity * 255f).toInt().coerceIn(1, 255)
        try {
            vibrator.vibrate(VibrationEffect.createOneShot(400L, amp))
        } catch (e: Exception) {
            // nada que hacer
        }
    }

    private fun setMap(m: BassMap?) {
        map = m
        currentMap = m
        needRebuild = true
    }

    private fun refresh() {
        handler.removeCallbacks(tick)
        if (enabled && player.isPlaying) {
            running = true
            needRebuild = true
            lastTickAt = SystemClock.elapsedRealtime()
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

    // ---------- Forma de la vibración ----------

    /** Fuerza 0..1 en el instante t (ms de la canción), ya aplicada la sensibilidad y el modo ahorro. */
    private fun shape(m: BassMap, tMs: Long): Float {
        val gate = 0.45f - 0.4f * sensitivity
        val e = m.envAt(tMs)
        val base = if (e <= gate) 0f else ((e - gate) / (1f - gate)).coerceIn(0f, 1f)
        val hit = accent(m, tMs)
        return if (saving) hit else max(base, hit)
    }

    /** Realce del golpe (bombo): sube de golpe y baja en ~90 ms, dentro de la misma línea. */
    private fun accent(m: BassMap, tMs: Long): Float {
        val i = lastAtOrBefore(m.times, tMs)
        if (i < 0) return 0f
        val age = tMs - m.times[i]
        if (age > ACCENT_MS) return 0f
        val s = m.strengths[i]
        val gate = 0.65f - 0.6f * sensitivity
        if (s < gate) return 0f
        if (saving && s < 0.55f) return 0f
        val rel = ((s - gate) / (1f - gate)).coerceIn(0f, 1f)
        return (0.55f + 0.45f * rel) * (1f - age.toFloat() / ACCENT_MS)
    }

    private fun lastAtOrBefore(times: IntArray, target: Long): Int {
        var lo = 0
        var hi = times.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (times[mid] <= target) lo = mid + 1 else hi = mid
        }
        return lo - 1
    }

    private fun amplitudeAt(m: BassMap, tMs: Long): Int {
        val x = shape(m, tMs)
        if (x <= 0.001f) return 0
        val lo = min(minVib, maxVib)
        val frac = (lo + (maxVib - lo) * x.pow(0.8f)) * intensity
        return (frac * 255f).toInt().coerceIn(1, 255)
    }

    /**
     * Envía al motor un tramo de 1,5 s ya calculado (la canción se analizó antes, así que sabemos
     * qué viene). Se renueva antes de terminar y siempre empieza en la posición real del audio.
     */
    private fun sendChunk(m: BassMap, pos: Long, now: Long) {
        needRebuild = false
        lastChunkAt = now
        lastChunkPos = pos
        val steps = (CHUNK_MS / STEP_MS).toInt()
        val timings = LongArray(steps) { STEP_MS }
        val amps = IntArray(steps)
        var any = false
        val start = pos + syncMs
        for (i in 0 until steps) {
            val a = amplitudeAt(m, start + i * STEP_MS + STEP_MS / 2)
            amps[i] = a
            if (a > 0) any = true
        }
        try {
            if (!any) {
                vibrator.cancel()
            } else {
                vibrator.vibrate(VibrationEffect.createWaveform(timings, amps, -1))
            }
        } catch (e: Exception) {
            // nada que hacer
        }
    }

    // ---------- Análisis de canciones ----------

    private fun loadFor(item: MediaItem?) {
        if (item == null) {
            setMap(null)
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
                setMap(cached)
                status = BassStatus.READY
            }
            failed.contains(id) -> {
                setMap(null)
                status = BassStatus.FAILED
            }
            else -> {
                setMap(null)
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
                    if (mapId == id && enabled) {
                        if (result != null) {
                            setMap(result)
                            status = BassStatus.READY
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

    companion object {
        private const val STEP_MS = 20L
        private const val CHUNK_MS = 1500L
        private const val REFRESH_MS = 1300L
        private const val TICK_MS = 33L
        private const val ACCENT_MS = 90L
    }
}
