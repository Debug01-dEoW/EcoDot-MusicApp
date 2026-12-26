package com.example.ecodot.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.RemoteViews
import com.example.ecodot.MainActivity
import com.example.ecodot.R
import com.example.ecodot.data.local.database.EcoDotDatabase
import com.example.ecodot.data.local.entities.Playlist
import com.example.ecodot.data.local.entities.PlaylistTrack
import com.example.ecodot.data.local.entities.Track
import com.example.ecodot.playback.EcoDotSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Resizable EcoDot homescreen player widget.
 *
 * - Default wide size (4x2): dark rounded pill card with square art, waveform,
 *   Like button (left), playback transport (center), and Audio Output (right).
 * - Resized square/tall size (e.g. 2x2, 3x3, 4x3): full-bleed rounded album-art
 *   card with dark gradient scrims, circular Open + Like buttons, progress bar,
 *   and circular Prev / Play-Pause / Next controls.
 */
class EcoDotPlayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pending = goAsync()
        widgetScope.launch {
            try {
                val state = EcoDotWidgetStateStore.load(context)
                renderWidgets(context, appWidgetManager, appWidgetIds, state, progressOnly = false)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        val pending = goAsync()
        widgetScope.launch {
            try {
                val state = EcoDotWidgetStateStore.load(context)
                renderWidgets(context, appWidgetManager, intArrayOf(appWidgetId), state, progressOnly = false)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        when (action) {
            ACTION_PLAY_PAUSE -> {
                val service = EcoDotSessionService.activeInstance
                if (service != null) {
                    service.handleWidgetAction(ACTION_PLAY_PAUSE)
                } else {
                    launchApp(context, openNowPlaying = true)
                }
            }
            ACTION_NEXT -> {
                EcoDotSessionService.activeInstance?.handleWidgetAction(ACTION_NEXT)
                    ?: launchApp(context, openNowPlaying = true)
            }
            ACTION_PREV -> {
                EcoDotSessionService.activeInstance?.handleWidgetAction(ACTION_PREV)
                    ?: launchApp(context, openNowPlaying = true)
            }
            ACTION_TOGGLE_LIKE -> {
                val service = EcoDotSessionService.activeInstance
                if (service != null) {
                    service.handleWidgetAction(ACTION_TOGGLE_LIKE)
                } else {
                    val pending = goAsync()
                    widgetScope.launch {
                        try {
                            toggleLikeOffline(context)
                        } finally {
                            pending.finish()
                        }
                    }
                }
            }
            ACTION_OUTPUT_PICKER -> openAudioOutputPicker(context)
            ACTION_OPEN_NOW_PLAYING -> launchApp(context, openNowPlaying = true)
        }
    }

    private suspend fun toggleLikeOffline(context: Context) {
        val state = EcoDotWidgetStateStore.load(context)
        val trackId = state.trackId ?: return
        runCatching {
            val db = EcoDotDatabase.getInstance(context.applicationContext)
            val playlistDao = db.playlistDao()
            val trackDao = db.trackDao()
            val track = trackDao.getTrackById(trackId) ?: Track(
                id = trackId,
                title = state.title.ifBlank { "Unknown" },
                artist = state.artist.ifBlank { "Unknown" },
                album = state.album,
                albumArtUri = state.artworkUri,
                duration = state.durationMs,
                path = "",
                isYouTube = true
            )
            val likedId = playlistDao.getPlaylistByName("Liked Songs")?.id
                ?: playlistDao.insertPlaylist(Playlist(name = "Liked Songs", description = "Your favourite tracks"))
            val alreadyLiked = playlistDao.isTrackLikedSuspended(trackId)
            if (alreadyLiked) {
                playlistDao.removeTrackFromPlaylist(PlaylistTrack(playlistId = likedId, trackId = trackId))
            } else {
                trackDao.insertTracks(listOf(track))
                playlistDao.addTrackToPlaylist(PlaylistTrack(playlistId = likedId, trackId = trackId))
                val playlist = playlistDao.getPlaylistById(likedId)
                if (playlist != null && playlist.coverArtUri.isNullOrEmpty() && !track.albumArtUri.isNullOrEmpty()) {
                    playlistDao.updatePlaylist(playlist.copy(coverArtUri = track.albumArtUri))
                }
            }
            val updated = state.copy(isLiked = !alreadyLiked)
            EcoDotWidgetStateStore.save(context, updated)
            updateAll(context, updated, progressOnly = false)
        }
    }

    private fun openAudioOutputPicker(context: Context) {
        // Android 10+ native volume panel includes the system Media Output switcher on Pixel/Vivo/OneUI/MIUI.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val openedPanel = runCatching {
                val panelIntent = Intent(Settings.Panel.ACTION_VOLUME).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(panelIntent)
                true
            }.getOrDefault(false)
            if (openedPanel) return
        }

        runCatching {
            val btIntent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(btIntent)
        }
    }

    private fun launchApp(context: Context, openNowPlaying: Boolean) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (openNowPlaying) {
                putExtra(EXTRA_OPEN_NOW_PLAYING, true)
            }
        }
        runCatching { context.startActivity(intent) }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.example.ecodot.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.ecodot.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.example.ecodot.widget.ACTION_PREV"
        const val ACTION_TOGGLE_LIKE = "com.example.ecodot.widget.ACTION_TOGGLE_LIKE"
        const val ACTION_OUTPUT_PICKER = "com.example.ecodot.widget.ACTION_OUTPUT_PICKER"
        const val ACTION_OPEN_NOW_PLAYING = "com.example.ecodot.widget.ACTION_OPEN_NOW_PLAYING"
        const val EXTRA_OPEN_NOW_PLAYING = "com.example.ecodot.EXTRA_OPEN_NOW_PLAYING"

        private const val LIKED_COLOR = 0xFFFF4D67.toInt()
        private const val UNLIKED_COLOR_WIDE = 0xFFB3B3B8.toInt()
        private const val WAVEFORM_PLAYING_COLOR = 0xFFD9D9DF.toInt()
        private const val WAVEFORM_PAUSED_COLOR = 0x66FFFFFF

        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun hasPlacedWidgets(context: Context): Boolean {
            return runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, EcoDotPlayerWidgetProvider::class.java))
                ids.isNotEmpty()
            }.getOrDefault(false)
        }

        fun updateAll(
            context: Context,
            state: EcoDotWidgetState,
            progressOnly: Boolean = false
        ) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, EcoDotPlayerWidgetProvider::class.java))
            if (ids.isEmpty()) return

            if (progressOnly) {
                EcoDotWidgetStateStore.saveProgressOnly(appContext, state.positionMs, state.durationMs, state.isPlaying)
                renderWidgets(appContext, manager, ids, state, progressOnly = true)
            } else {
                EcoDotWidgetStateStore.save(appContext, state)
                widgetScope.launch {
                    renderWidgets(appContext, manager, ids, state, progressOnly = false)
                }
            }
        }

        private fun renderWidgets(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray,
            state: EcoDotWidgetState,
            progressOnly: Boolean
        ) {
            if (appWidgetIds.isEmpty()) return
            val sourceArt: Bitmap? = if (progressOnly) {
                null
            } else {
                EcoDotWidgetArtworkRenderer.loadArtworkSync(context, state.artworkUri)
            }
            val density = context.resources.displayMetrics.density

            val title = state.title.ifBlank { context.getString(R.string.widget_empty_title) }
            val artist = state.artist.ifBlank { context.getString(R.string.widget_empty_artist) }
            val elapsed = WidgetLayoutModeResolver.formatElapsed(state.positionMs)
            val remaining = WidgetLayoutModeResolver.formatRemaining(state.positionMs, state.durationMs)
            val progress = WidgetLayoutModeResolver.progressPermille(state.positionMs, state.durationMs)

            for (widgetId in appWidgetIds) {
                val options = manager.getAppWidgetOptions(widgetId)
                val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250).toFloat()
                val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 130).toFloat()
                val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110).toFloat()
                val effectiveH = if (maxH > minH) (minH + maxH) / 2f else minH
                val mode = WidgetLayoutModeResolver.resolve(minW, effectiveH)

                if (progressOnly) {
                    val partial = when (mode) {
                        WidgetLayoutMode.WIDE -> RemoteViews(context.packageName, R.layout.widget_player_wide).apply {
                            setTextViewText(R.id.widget_elapsed_wide, elapsed)
                            setTextViewText(R.id.widget_remaining_wide, remaining)
                            setProgressBar(R.id.widget_progress_wide, WidgetLayoutModeResolver.MAX_PROGRESS, progress, false)
                            setImageViewResource(
                                R.id.widget_play_pause_wide,
                                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                            )
                            setInt(
                                R.id.widget_waveform_wide,
                                "setColorFilter",
                                if (state.isPlaying) WAVEFORM_PLAYING_COLOR else WAVEFORM_PAUSED_COLOR
                            )
                        }
                        WidgetLayoutMode.SQUARE -> RemoteViews(context.packageName, R.layout.widget_player_square).apply {
                            setTextViewText(R.id.widget_elapsed_square, elapsed)
                            setTextViewText(R.id.widget_remaining_square, remaining)
                            setProgressBar(R.id.widget_progress_square, WidgetLayoutModeResolver.MAX_PROGRESS, progress, false)
                            setImageViewResource(
                                R.id.widget_play_pause_square,
                                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                            )
                        }
                    }
                    manager.partiallyUpdateAppWidget(widgetId, partial)
                    continue
                }

                val views = when (mode) {
                    WidgetLayoutMode.WIDE -> buildWideViews(context, sourceArt, title, artist, elapsed, remaining, progress, state, widgetId)
                    WidgetLayoutMode.SQUARE -> buildSquareViews(context, sourceArt, title, artist, elapsed, remaining, progress, state, widgetId, minW, effectiveH, density)
                }
                manager.updateAppWidget(widgetId, views)
            }
        }

        private fun buildWideViews(
            context: Context,
            sourceArt: Bitmap?,
            title: String,
            artist: String,
            elapsed: String,
            remaining: String,
            progress: Int,
            state: EcoDotWidgetState,
            widgetId: Int
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_player_wide)
            views.setTextViewText(R.id.widget_title_wide, title)
            views.setTextViewText(R.id.widget_artist_wide, artist)
            views.setTextViewText(R.id.widget_elapsed_wide, elapsed)
            views.setTextViewText(R.id.widget_remaining_wide, remaining)
            views.setProgressBar(R.id.widget_progress_wide, WidgetLayoutModeResolver.MAX_PROGRESS, progress, false)

            if (sourceArt != null) {
                views.setImageViewBitmap(R.id.widget_art_wide, EcoDotWidgetArtworkRenderer.renderRoundedSquare(sourceArt))
            } else {
                views.setImageViewResource(R.id.widget_art_wide, R.drawable.ic_widget_art_placeholder)
            }

            views.setImageViewResource(
                R.id.widget_play_pause_wide,
                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            views.setImageViewResource(
                R.id.widget_like_wide,
                if (state.isLiked) R.drawable.ic_heart_filled else R.drawable.ic_heart
            )
            views.setInt(
                R.id.widget_like_wide,
                "setColorFilter",
                if (state.isLiked) LIKED_COLOR else UNLIKED_COLOR_WIDE
            )
            views.setInt(
                R.id.widget_waveform_wide,
                "setColorFilter",
                if (state.isPlaying) WAVEFORM_PLAYING_COLOR else WAVEFORM_PAUSED_COLOR
            )

            views.setOnClickPendingIntent(R.id.widget_header_wide, openAppPendingIntent(context, widgetId * 10 + 1))
            views.setOnClickPendingIntent(R.id.widget_like_wide, broadcastPendingIntent(context, ACTION_TOGGLE_LIKE, widgetId * 10 + 2))
            views.setOnClickPendingIntent(R.id.widget_prev_wide, broadcastPendingIntent(context, ACTION_PREV, widgetId * 10 + 3))
            views.setOnClickPendingIntent(R.id.widget_play_pause_wide, broadcastPendingIntent(context, ACTION_PLAY_PAUSE, widgetId * 10 + 4))
            views.setOnClickPendingIntent(R.id.widget_next_wide, broadcastPendingIntent(context, ACTION_NEXT, widgetId * 10 + 5))
            views.setOnClickPendingIntent(R.id.widget_output_wide, broadcastPendingIntent(context, ACTION_OUTPUT_PICKER, widgetId * 10 + 6))
            return views
        }

        private fun buildSquareViews(
            context: Context,
            sourceArt: Bitmap?,
            title: String,
            artist: String,
            elapsed: String,
            remaining: String,
            progress: Int,
            state: EcoDotWidgetState,
            widgetId: Int,
            widthDp: Float,
            heightDp: Float,
            density: Float
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_player_square)
            views.setTextViewText(R.id.widget_title_square, title)
            views.setTextViewText(R.id.widget_artist_square, artist)
            views.setTextViewText(R.id.widget_elapsed_square, elapsed)
            views.setTextViewText(R.id.widget_remaining_square, remaining)
            views.setProgressBar(R.id.widget_progress_square, WidgetLayoutModeResolver.MAX_PROGRESS, progress, false)

            views.setImageViewBitmap(
                R.id.widget_bg_art_square,
                EcoDotWidgetArtworkRenderer.renderSquareHeroBackground(sourceArt, widthDp, heightDp, density)
            )
            if (sourceArt != null) {
                views.setImageViewBitmap(R.id.widget_avatar_square, EcoDotWidgetArtworkRenderer.renderCircleAvatar(sourceArt))
            } else {
                views.setImageViewResource(R.id.widget_avatar_square, R.drawable.ic_widget_art_placeholder)
            }

            views.setImageViewResource(
                R.id.widget_play_pause_square,
                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            views.setImageViewResource(
                R.id.widget_like_square,
                if (state.isLiked) R.drawable.ic_heart_filled else R.drawable.ic_heart
            )
            views.setInt(
                R.id.widget_like_square,
                "setColorFilter",
                if (state.isLiked) Color.WHITE else 0xD9FFFFFF.toInt()
            )

            val openPi = openAppPendingIntent(context, widgetId * 10 + 1)
            views.setOnClickPendingIntent(R.id.widget_header_square, openPi)
            views.setOnClickPendingIntent(R.id.widget_spacer_square, openPi)
            views.setOnClickPendingIntent(R.id.widget_open_square, openPi)
            views.setOnClickPendingIntent(R.id.widget_like_square, broadcastPendingIntent(context, ACTION_TOGGLE_LIKE, widgetId * 10 + 2))
            views.setOnClickPendingIntent(R.id.widget_prev_square, broadcastPendingIntent(context, ACTION_PREV, widgetId * 10 + 3))
            views.setOnClickPendingIntent(R.id.widget_play_pause_square, broadcastPendingIntent(context, ACTION_PLAY_PAUSE, widgetId * 10 + 4))
            views.setOnClickPendingIntent(R.id.widget_next_square, broadcastPendingIntent(context, ACTION_NEXT, widgetId * 10 + 5))
            return views
        }

        private fun broadcastPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, EcoDotPlayerWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun openAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_NOW_PLAYING, true)
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
