package com.bassplayer.app

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import java.util.concurrent.CancellationException
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Mapa de graves de una canción.
 * times/strengths: los golpes de bajo (bombo, bajo) en milisegundos y su fuerza 0..1.
 * env: nivel de graves cada FRAME_MS milisegundos (0..1).
 */
class BassMap(val times: IntArray, val strengths: FloatArray, val env: FloatArray) {
    companion object {
        const val FRAME_MS = 10
    }

    /** Nivel de graves (0..1) en el instante t, suavizado sobre ~50 ms. */
    fun envAt(tMs: Long): Float {
        if (env.isEmpty()) return 0f
        val f = (tMs / FRAME_MS).toInt()
        var sum = 0f
        var count = 0
        for (k in -2..2) {
            val i = f + k
            if (i >= 0 && i < env.size) {
                sum += env[i]
                count++
            }
        }
        return if (count == 0) 0f else sum / count
    }
}

/**
 * Decodifica la canción completa por adelantado (sin reproducirla), aísla los graves
 * y detecta los golpes. Así la vibración se puede programar ANTES de que suene cada golpe.
 */
object BassAnalyzer {

    private const val MAX_FRAMES = 20 * 60 * 100 // máximo 20 minutos de audio
    private const val MIN_FLUX = 0.10f

    private class EnvBuilder {
        var env = FloatArray(32768)
        var n = 0
        private var alpha = 0.017f
        private var hop = 441
        private var y1 = 0f
        private var y2 = 0f
        private var acc = 0.0
        private var cnt = 0

        fun configure(sampleRate: Int) {
            val sr = max(8000, sampleRate)
            alpha = (1.0 - exp(-2.0 * PI * 120.0 / sr)).toFloat()
            hop = max(1, sr / 100)
        }

        fun feed(x: Float) {
            // Filtro pasa-bajos doble (~120 Hz): deja solo los graves.
            y1 += alpha * (x - y1)
            y2 += alpha * (y1 - y2)
            acc += (y2 * y2).toDouble()
            cnt++
            if (cnt >= hop) {
                push(sqrt(acc / cnt).toFloat())
                acc = 0.0
                cnt = 0
            }
        }

        private fun push(v: Float) {
            if (n == env.size) env = env.copyOf(n * 2)
            env[n++] = v
        }
    }

    /** Lanza CancellationException si keepGoing() devuelve false. Devuelve null si no se pudo decodificar. */
    fun analyze(context: Context, uri: Uri, keepGoing: () -> Boolean): BassMap? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)

            var trackIndex = -1
            var inFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val m = f.getString(MediaFormat.KEY_MIME)
                if (m != null && m.startsWith("audio/")) {
                    trackIndex = i
                    inFormat = f
                    break
                }
            }
            if (trackIndex < 0 || inFormat == null) return null
            val mime = inFormat.getString(MediaFormat.KEY_MIME) ?: return null

            extractor.selectTrack(trackIndex)
            val dec = MediaCodec.createDecoderByType(mime)
            codec = dec
            dec.configure(inFormat, null, null, 0)
            dec.start()

            var channels = if (inFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
                inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            var sampleRate = if (inFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE))
                inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            var isFloat = false

            val builder = EnvBuilder()
            builder.configure(sampleRate)

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val timeoutUs = 10_000L

            while (!outputDone) {
                if (!keepGoing()) throw CancellationException()

                if (!inputDone) {
                    val inIdx = dec.dequeueInputBuffer(timeoutUs)
                    if (inIdx >= 0) {
                        val inBuf = dec.getInputBuffer(inIdx)
                        val size = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        if (size < 0) {
                            dec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            dec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = dec.dequeueOutputBuffer(info, timeoutUs)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = dec.outputFormat
                    if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        val sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (sr != sampleRate) {
                            sampleRate = sr
                            builder.configure(sampleRate)
                        }
                    }
                    if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        isFloat = f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    }
                } else if (outIdx >= 0) {
                    val out = dec.getOutputBuffer(outIdx)
                    if (out != null && info.size > 0 && channels > 0) {
                        out.position(info.offset)
                        out.limit(info.offset + info.size)
                        out.order(ByteOrder.nativeOrder())
                        if (isFloat) {
                            val fb = out.asFloatBuffer()
                            val total = fb.remaining()
                            var p = 0
                            while (p + channels <= total) {
                                var s = 0f
                                for (c in 0 until channels) s += fb.get(p + c)
                                builder.feed(s / channels)
                                p += channels
                            }
                        } else {
                            val sb = out.asShortBuffer()
                            val total = sb.remaining()
                            var p = 0
                            while (p + channels <= total) {
                                var s = 0f
                                for (c in 0 until channels) s += sb.get(p + c) / 32768f
                                builder.feed(s / channels)
                                p += channels
                            }
                        }
                    }
                    dec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                }

                if (builder.n >= MAX_FRAMES) break
            }

            return detect(builder.env.copyOf(builder.n))
        } finally {
            try {
                codec?.stop()
            } catch (e: Exception) {
                // nada que hacer
            }
            try {
                codec?.release()
            } catch (e: Exception) {
                // nada que hacer
            }
            extractor.release()
        }
    }

    private fun detect(raw: FloatArray): BassMap? {
        val n = raw.size
        if (n < 100) return null

        val sorted = raw.copyOf()
        sorted.sort()
        val p95 = sorted[min(n - 1, (n * 0.95f).toInt())]
        if (p95 < 1e-4f) return BassMap(IntArray(0), FloatArray(0), FloatArray(n))

        // Nivel de graves normalizado (0..1) respecto a lo más fuerte de la canción.
        val e = FloatArray(n) { min(1f, raw[it] / p95) }

        // Cuánto sube el grave en los últimos 30 ms: un golpe de bajo es una subida brusca.
        val flux = FloatArray(n)
        for (i in 3 until n) flux[i] = max(0f, e[i] - e[i - 3])

        val times = ArrayList<Int>()
        val strengths = ArrayList<Float>()
        var lastIdx = -100
        for (i in 3 until n - 1) {
            val f = flux[i]
            if (f < MIN_FLUX || e[i] < 0.2f) continue
            if (f < flux[i - 1] || f <= flux[i + 1]) continue // solo el pico de cada subida
            val s = min(1f, f / 0.5f)
            if (times.isNotEmpty() && i - lastIdx < 8) {
                // dos golpes a menos de 80 ms: se queda el más fuerte
                if (s > strengths[strengths.size - 1]) {
                    times[times.size - 1] = i * BassMap.FRAME_MS
                    strengths[strengths.size - 1] = s
                    lastIdx = i
                }
            } else {
                times.add(i * BassMap.FRAME_MS)
                strengths.add(s)
                lastIdx = i
            }
        }
        return BassMap(times.toIntArray(), strengths.toFloatArray(), e)
    }
}
