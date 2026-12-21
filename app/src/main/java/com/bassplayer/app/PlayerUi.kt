package com.bassplayer.app

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer

/** Estado del reproductor expuesto a la interfaz. */
class PlayerUi(private val player: ExoPlayer) {

    var isPlaying by mutableStateOf(player.isPlaying)
        private set
    var mediaId by mutableStateOf(player.currentMediaItem?.mediaId)
        private set
    var shuffle by mutableStateOf(player.shuffleModeEnabled)
        private set
    var repeatMode by mutableIntStateOf(player.repeatMode)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var queueVersion by mutableIntStateOf(0)
        private set

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                this@PlayerUi.isPlaying = isPlaying
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                mediaId = mediaItem?.mediaId
                tick()
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                queueVersion++
                tick()
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                shuffle = shuffleModeEnabled
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                this@PlayerUi.repeatMode = repeatMode
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                tick()
            }
        })
    }

    fun tick() {
        positionMs = player.currentPosition
        val d = player.duration
        durationMs = if (d == C.TIME_UNSET) 0L else d
    }

    fun togglePlay() {
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
    }

    fun toggleShuffle() {
        player.shuffleModeEnabled = !player.shuffleModeEnabled
    }

    fun cycleRepeat() {
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun seekTo(ms: Long) {
        player.seekTo(ms)
        positionMs = ms
    }

    fun next() {
        player.seekToNextMediaItem()
    }

    fun previous() {
        if (player.currentPosition > 3000) player.seekTo(0) else player.seekToPreviousMediaItem()
    }
}

/** Reproduce una lista de canciones desde la posición indicada. */
fun playQueue(context: Context, songs: List<Song>, start: Int, shuffle: Boolean? = null) {
    if (songs.isEmpty()) return
    val p = Core.player
    p.setMediaItems(songs.map { it.toMediaItem() }, start.coerceIn(0, songs.lastIndex), 0L)
    if (shuffle != null) p.shuffleModeEnabled = shuffle
    p.prepare()
    p.play()
    try {
        context.startService(Intent(context, PlaybackService::class.java))
    } catch (e: Exception) {
        // la música suena igual; solo faltaría la notificación
    }
}

/** Agrega una canción a la cola (a continuación o al final). */
fun enqueue(context: Context, song: Song, next: Boolean) {
    val p = Core.player
    if (p.mediaItemCount == 0) {
        playQueue(context, listOf(song), 0)
        return
    }
    val index = if (next) p.currentMediaItemIndex + 1 else p.mediaItemCount
    p.addMediaItem(index.coerceIn(0, p.mediaItemCount), song.toMediaItem())
    Toast.makeText(
        context,
        if (next) "Sonará a continuación" else "Añadida a la cola",
        Toast.LENGTH_SHORT
    ).show()
}
