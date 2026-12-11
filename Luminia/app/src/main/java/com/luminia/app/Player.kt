package com.luminia.app

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/** One song file found on the phone. */
data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val uri: Uri,
    val artUri: Uri,
    val durationMs: Long
)

/** Finds music already on the phone (MediaStore). */
object Library {
    fun scan(ctx: Context): List<Song> {
        val out = mutableListOf<Song>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DURATION
        )
        ctx.contentResolver.query(
            collection, proj, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val iAlbumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val artist = c.getString(iArtist).let { if (it.isNullOrBlank() || it == "<unknown>") "Unknown artist" else it }
                out += Song(
                    id = id,
                    title = c.getString(iTitle) ?: "Unknown",
                    artist = artist,
                    album = c.getString(iAlbum) ?: "",
                    uri = ContentUris.withAppendedId(collection, id),
                    artUri = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"), c.getLong(iAlbumId)
                    ),
                    durationMs = c.getLong(iDur)
                )
            }
        }
        return out
    }
}

/** One shared ExoPlayer, used by both the UI and the background service. */
object PlayerHub {
    lateinit var player: ExoPlayer

    fun init(ctx: Context) {
        if (!::player.isInitialized) {
            player = ExoPlayer.Builder(ctx.applicationContext)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(), true
                )
                .setHandleAudioBecomingNoisy(true)
                .build()
        }
    }
}

private fun Song.toItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id.toString())
    .setUri(uri)
    .setMediaMetadata(
        MediaMetadata.Builder().setTitle(title).setArtist(artist).setArtworkUri(artUri).build()
    ).build()

/** Compose-friendly view of the player. */
class PlayerState(private val p: Player) {
    var queue by mutableStateOf<List<Song>>(emptyList())
    var current by mutableStateOf<Song?>(null)
    var isPlaying by mutableStateOf(p.isPlaying)
    var position by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    var shuffle by mutableStateOf(p.shuffleModeEnabled)
    var repeat by mutableIntStateOf(p.repeatMode)

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { this@PlayerState.isPlaying = isPlaying }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            current = queue.firstOrNull { it.id.toString() == mediaItem?.mediaId } ?: current
        }
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) { shuffle = shuffleModeEnabled }
        override fun onRepeatModeChanged(repeatMode: Int) { repeat = repeatMode }
    }

    init { p.addListener(listener) }

    fun play(list: List<Song>, index: Int) {
        queue = list
        current = list[index]
        p.setMediaItems(list.map { it.toItem() }, index, 0L)
        p.prepare()
        p.play()
    }

    fun toggle() { if (p.isPlaying) p.pause() else p.play() }
    fun next() = p.seekToNextMediaItem()
    fun prev() = p.seekToPreviousMediaItem()
    fun seek(ms: Long) = p.seekTo(ms)
    fun toggleShuffle() { p.shuffleModeEnabled = !p.shuffleModeEnabled }
    fun cycleRepeat() {
        p.repeatMode = when (p.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }
    fun refresh() {
        position = p.currentPosition
        duration = if (p.duration > 0) p.duration else 0L
    }
}
