package com.bassplayer.app

import android.app.Application
import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer

class BassPlayerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Core.init(this)
    }
}

/** Objetos compartidos por toda la app (reproductor, modo bass, ecualizador, biblioteca). */
object Core {
    lateinit var player: ExoPlayer
        private set
    lateinit var bass: BassEngine
        private set
    lateinit var fx: AudioFx
        private set
    lateinit var library: LibraryStore
        private set
    lateinit var ui: PlayerUi
        private set

    private var started = false

    fun init(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext

        player = ExoPlayer.Builder(app)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        bass = BassEngine(app, player)
        fx = AudioFx(app, player)
        library = LibraryStore(app)
        ui = PlayerUi(player)
    }
}
