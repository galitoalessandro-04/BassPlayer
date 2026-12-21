package com.bassplayer.app

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.runtime.mutableStateListOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.json.JSONArray
import org.json.JSONObject

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uri: Uri,
    val albumId: Long
) {
    fun toMediaItem(): MediaItem {
        val art = ContentUris.withAppendedId(
            Uri.parse("content://media/external/audio/albumart"),
            albumId
        )
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(art)
                    .build()
            )
            .build()
    }
}

data class Playlist(val name: String, val ids: List<Long>)

/** Lee la música guardada en el teléfono. */
object MusicRepository {
    fun load(context: Context): List<Song> {
        val result = ArrayList<Song>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID
        )
        val selection =
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 20000"
        val order = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection, null, order
        )?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val albumIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val artist = c.getString(artistCol) ?: ""
                val album = c.getString(albumCol) ?: ""
                result.add(
                    Song(
                        id = id,
                        title = c.getString(titleCol) ?: "Sin título",
                        artist = if (artist.isBlank() || artist == "<unknown>") "Artista desconocido" else artist,
                        album = album,
                        durationMs = c.getLong(durCol),
                        uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id),
                        albumId = c.getLong(albumIdCol)
                    )
                )
            }
        }
        return result
    }
}

/** Favoritos y listas de reproducción del usuario (se guardan en el teléfono). */
class LibraryStore(context: Context) {

    private val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)

    val favorites = mutableStateListOf<Long>()
    val playlists = mutableStateListOf<Playlist>()

    init {
        load()
    }

    fun isFavorite(id: Long): Boolean = favorites.contains(id)

    fun toggleFavorite(id: Long) {
        if (!favorites.remove(id)) favorites.add(id)
        save()
    }

    fun playlist(name: String): Playlist? = playlists.firstOrNull { it.name == name }

    /** Devuelve false si el nombre está vacío o ya existe. */
    fun createPlaylist(name: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty() || playlist(clean) != null) return false
        playlists.add(Playlist(clean, emptyList()))
        save()
        return true
    }

    fun deletePlaylist(name: String) {
        playlists.removeAll { it.name == name }
        save()
    }

    fun addToPlaylist(name: String, songId: Long) {
        val i = playlists.indexOfFirst { it.name == name }
        if (i < 0) return
        val p = playlists[i]
        if (p.ids.contains(songId)) return
        playlists[i] = p.copy(ids = p.ids + songId)
        save()
    }

    fun removeFromPlaylist(name: String, songId: Long) {
        val i = playlists.indexOfFirst { it.name == name }
        if (i < 0) return
        val p = playlists[i]
        playlists[i] = p.copy(ids = p.ids - songId)
        save()
    }

    private fun save() {
        val root = JSONObject()
        root.put("favorites", JSONArray(favorites.toList()))
        val pls = JSONArray()
        playlists.forEach { p ->
            pls.put(JSONObject().put("name", p.name).put("ids", JSONArray(p.ids)))
        }
        root.put("playlists", pls)
        prefs.edit().putString("data", root.toString()).apply()
    }

    private fun load() {
        val text = prefs.getString("data", null) ?: return
        try {
            val root = JSONObject(text)
            val fav = root.optJSONArray("favorites")
            if (fav != null) {
                for (i in 0 until fav.length()) favorites.add(fav.getLong(i))
            }
            val pls = root.optJSONArray("playlists")
            if (pls != null) {
                for (i in 0 until pls.length()) {
                    val o = pls.getJSONObject(i)
                    val idsJson = o.getJSONArray("ids")
                    val ids = ArrayList<Long>()
                    for (j in 0 until idsJson.length()) ids.add(idsJson.getLong(j))
                    playlists.add(Playlist(o.getString("name"), ids))
                }
            }
        } catch (e: Exception) {
            // datos dañados: se ignoran
        }
    }
}
