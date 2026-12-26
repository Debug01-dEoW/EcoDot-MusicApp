package com.example.ecodot.widget

import android.content.Context

data class EcoDotWidgetState(
    val trackId: String? = null,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val artworkUri: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isLiked: Boolean = false
) {
    val hasTrack: Boolean
        get() = !trackId.isNullOrBlank() || title.isNotBlank()
}

object EcoDotWidgetStateStore {
    private const val PREFS_NAME = "ecodot_widget_state"
    private const val KEY_TRACK_ID = "track_id"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_ALBUM = "album"
    private const val KEY_ARTWORK_URI = "artwork_uri"
    private const val KEY_POSITION_MS = "position_ms"
    private const val KEY_DURATION_MS = "duration_ms"
    private const val KEY_IS_PLAYING = "is_playing"
    private const val KEY_IS_LIKED = "is_liked"

    fun save(context: Context, state: EcoDotWidgetState) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_TRACK_ID, state.trackId)
            .putString(KEY_TITLE, state.title)
            .putString(KEY_ARTIST, state.artist)
            .putString(KEY_ALBUM, state.album)
            .putString(KEY_ARTWORK_URI, state.artworkUri)
            .putLong(KEY_POSITION_MS, state.positionMs.coerceAtLeast(0L))
            .putLong(KEY_DURATION_MS, state.durationMs.coerceAtLeast(0L))
            .putBoolean(KEY_IS_PLAYING, state.isPlaying)
            .putBoolean(KEY_IS_LIKED, state.isLiked)
            .apply()
    }

    fun saveProgressOnly(context: Context, positionMs: Long, durationMs: Long, isPlaying: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putLong(KEY_POSITION_MS, positionMs.coerceAtLeast(0L))
            .putLong(KEY_DURATION_MS, durationMs.coerceAtLeast(0L))
            .putBoolean(KEY_IS_PLAYING, isPlaying)
            .apply()
    }

    fun load(context: Context): EcoDotWidgetState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return EcoDotWidgetState(
            trackId = prefs.getString(KEY_TRACK_ID, null),
            title = prefs.getString(KEY_TITLE, "").orEmpty(),
            artist = prefs.getString(KEY_ARTIST, "").orEmpty(),
            album = prefs.getString(KEY_ALBUM, "").orEmpty(),
            artworkUri = prefs.getString(KEY_ARTWORK_URI, null),
            positionMs = prefs.getLong(KEY_POSITION_MS, 0L),
            durationMs = prefs.getLong(KEY_DURATION_MS, 0L),
            isPlaying = prefs.getBoolean(KEY_IS_PLAYING, false),
            isLiked = prefs.getBoolean(KEY_IS_LIKED, false)
        )
    }
}
