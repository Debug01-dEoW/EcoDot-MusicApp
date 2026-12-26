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
 * Resizable Material 3 Expressive EcoDot homescreen player widget.
 *
 * - Wide (4x2 default): song-tinted tonal card, rounded art, waveform,
 *   Like button (left), Prev / M3 accent pill Play-Pause / Next, Output (right).
 * - Square / Resized (2x2, 3x3, 4x3, tall/narrow): full-bleed rounded album art
 *   with song-tinted scrims, circular badge + Like button (no share icon),
 *   big bold 2-line song title, pill progress bar, and tonal circular controls +
 *   morphing M3 squircle Play-Pause button.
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

            val sourceArt: Bitmap?
            val palette: WidgetDynamicPalette
            if (progressOnly) {
                sourceArt = null
                val (accent, track) = EcoDotWidgetStateStore.loadPaletteColors(context)
                palette = WidgetDynamicPalette(primaryAccent = accent, progressTrack = track)
            } else {
                val loaded = EcoDotWidgetArtworkRenderer.loadArtworkAndPaletteSync(context, state.artworkUri)
                sourceArt = loaded.first
                palette = loaded.second
            }

            val density = context.resources.displayMetrics.density
            val title = state.title.ifBlank { context.getString(R.string.widget_empty_title) }
            val artist = state.artist.ifBlank { context.getString(R.string.widget_empty_artist) }
            val elapsed = WidgetLayoutModeResolver.formatElapsed(state.positionMs)
            val remaining = WidgetLayoutModeResolver.formatRemaining(state.positionMs, state.durationMs)
            val progress = WidgetLayoutModeResolver.progressPermille(state.positionMs, state.durationMs)
            val progressBarBmp = EcoDotWidgetArtworkRenderer.renderProgressBar(
                progressPermille = progress,
                fillColor = palette.primaryAccent,
                trackColor = palette.progressTrack,
                isPlaying = state.isPlaying,
                wavePhase = ((state.positionMs / 1000L) % 6L) * 0.85f
            )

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
                            setImageViewBitmap(R.id.widget_progress_img_wide, progressBarBmp)
                            setImageViewResource(
                                R.id.widget_play_pause_wide,
                                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                            )
                            setInt(
                                R.id.widget_waveform_wide,
                                "setColorFilter",
                                if (state.isPlaying) palette.primaryAccent else Color.argb(100, 255, 255, 255)
                            )
                        }
                        WidgetLayoutMode.SQUARE -> RemoteViews(context.packageName, R.layout.widget_player_square).apply {
                            setTextViewText(R.id.widget_elapsed_square, elapsed)
                            setTextViewText(R.id.widget_remaining_square, remaining)
                            setImageViewBitmap(R.id.widget_progress_img_square, progressBarBmp)
                            setImageViewResource(
                                R.id.widget_play_pause_square,
                                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                            )
                            setInt(
                                R.id.widget_waveform_square,
                                "setColorFilter",
                                if (state.isPlaying) palette.primaryAccent else Color.argb(100, 255, 255, 255)
                            )
                        }
                    }
                    manager.partiallyUpdateAppWidget(widgetId, partial)
                    continue
                }

                val views = when (mode) {
                    WidgetLayoutMode.WIDE -> buildWideViews(
                        context, sourceArt, palette, title, artist, elapsed, remaining, progressBarBmp,
                        state, widgetId, minW, effectiveH
                    )
                    WidgetLayoutMode.SQUARE -> buildSquareViews(
                        context, sourceArt, palette, title, artist, elapsed, remaining, progressBarBmp,
                        state, widgetId, minW, effectiveH, density
                    )
                }
                manager.updateAppWidget(widgetId, views)
            }
        }

        private fun buildWideViews(
            context: Context,
            sourceArt: Bitmap?,
            palette: WidgetDynamicPalette,
            title: String,
            artist: String,
            elapsed: String,
            remaining: String,
            progressBarBmp: Bitmap,
            state: EcoDotWidgetState,
            widgetId: Int,
            widthDp: Float,
            heightDp: Float
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_player_wide)
            views.setImageViewBitmap(
                R.id.widget_bg_wide,
                EcoDotWidgetArtworkRenderer.renderWideCardBackground(palette, widthDp, heightDp)
            )
            views.setTextViewText(R.id.widget_title_wide, title)
            views.setTextColor(R.id.widget_title_wide, palette.titleColor)
            views.setTextViewText(R.id.widget_artist_wide, artist)
            views.setTextColor(R.id.widget_artist_wide, palette.subtitleColor)
            views.setTextViewText(R.id.widget_elapsed_wide, elapsed)
            views.setTextColor(R.id.widget_elapsed_wide, palette.subtitleColor)
            views.setTextViewText(R.id.widget_remaining_wide, remaining)
            views.setTextColor(R.id.widget_remaining_wide, palette.subtitleColor)
            views.setImageViewBitmap(R.id.widget_progress_img_wide, progressBarBmp)

            if (sourceArt != null) {
                views.setImageViewBitmap(R.id.widget_art_wide, EcoDotWidgetArtworkRenderer.renderRoundedSquare(sourceArt, palette))
            } else {
                views.setImageViewResource(R.id.widget_art_wide, R.drawable.ic_widget_art_placeholder)
            }

            // Pixel Android 17 Expressive morphing squircle/pill Play-Pause button
            val playCorner = if (state.isPlaying) 28f else 52f
            views.setImageViewBitmap(
                R.id.widget_play_bg_wide,
                EcoDotWidgetArtworkRenderer.renderRoundedShape(156, 102, playCorner, palette.primaryAccent)
            )
            views.setImageViewResource(
                R.id.widget_play_pause_wide,
                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            views.setInt(R.id.widget_play_pause_wide, "setColorFilter", palette.onPrimary)

            views.setInt(R.id.widget_prev_wide, "setColorFilter", palette.titleColor)
            views.setInt(R.id.widget_next_wide, "setColorFilter", palette.titleColor)

            // Like tonal circle (fills with song primaryAccent when liked!)
            val likeBgColor = if (state.isLiked) palette.primaryAccent else palette.tonalButtonBg
            val likeIconColor = if (state.isLiked) palette.onPrimary else palette.subtitleColor
            views.setImageViewBitmap(
                R.id.widget_like_bg_wide,
                EcoDotWidgetArtworkRenderer.renderRoundedShape(
                    96, 96, 48f, likeBgColor,
                    strokeColor = if (state.isLiked) Color.TRANSPARENT else palette.rimStroke,
                    strokeWidthPx = if (state.isLiked) 0f else 1.8f
                )
            )
            views.setImageViewResource(
                R.id.widget_like_wide,
                if (state.isLiked) R.drawable.ic_heart_filled else R.drawable.ic_heart
            )
            views.setInt(R.id.widget_like_wide, "setColorFilter", likeIconColor)

            // Audio output tonal circle
            views.setImageViewBitmap(
                R.id.widget_output_bg_wide,
                EcoDotWidgetArtworkRenderer.renderRoundedShape(
                    96, 96, 48f, palette.tonalButtonBg,
                    strokeColor = palette.rimStroke,
                    strokeWidthPx = 1.8f
                )
            )
            views.setInt(R.id.widget_output_wide, "setColorFilter", palette.subtitleColor)

            views.setInt(
                R.id.widget_waveform_wide,
                "setColorFilter",
                if (state.isPlaying) palette.primaryAccent else Color.argb(105, 255, 255, 255)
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
            palette: WidgetDynamicPalette,
            title: String,
            artist: String,
            elapsed: String,
            remaining: String,
            progressBarBmp: Bitmap,
            state: EcoDotWidgetState,
            widgetId: Int,
            widthDp: Float,
            heightDp: Float,
            density: Float
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_player_square)
            views.setImageViewBitmap(
                R.id.widget_bg_art_square,
                EcoDotWidgetArtworkRenderer.renderSquareHeroBackground(sourceArt, palette, widthDp, heightDp, density)
            )
            if (sourceArt != null) {
                views.setImageViewBitmap(R.id.widget_avatar_square, EcoDotWidgetArtworkRenderer.renderCircleAvatar(sourceArt, palette))
            } else {
                views.setImageViewResource(R.id.widget_avatar_square, R.drawable.ic_widget_art_placeholder)
            }

            views.setTextViewText(R.id.widget_title_square, title)
            views.setTextColor(R.id.widget_title_square, palette.titleColor)
            views.setTextViewText(R.id.widget_artist_square, artist)
            views.setTextColor(R.id.widget_artist_square, palette.subtitleColor)
            views.setTextViewText(R.id.widget_elapsed_square, elapsed)
            views.setTextColor(R.id.widget_elapsed_square, palette.subtitleColor)
            views.setTextViewText(R.id.widget_remaining_square, remaining)
            views.setTextColor(R.id.widget_remaining_square, palette.subtitleColor)
            views.setImageViewBitmap(R.id.widget_progress_img_square, progressBarBmp)

            views.setInt(
                R.id.widget_waveform_square,
                "setColorFilter",
                if (state.isPlaying) palette.primaryAccent else Color.argb(105, 255, 255, 255)
            )

            // Like circle (no share icon — clean top-right accent button)
            val likeBgColor = if (state.isLiked) palette.primaryAccent else palette.tonalButtonBg
            val likeIconColor = if (state.isLiked) palette.onPrimary else palette.titleColor
            views.setImageViewBitmap(
                R.id.widget_like_bg_square,
                EcoDotWidgetArtworkRenderer.renderRoundedShape(
                    104, 104, 52f, likeBgColor,
                    strokeColor = if (state.isLiked) Color.TRANSPARENT else palette.rimStroke,
                    strokeWidthPx = if (state.isLiked) 0f else 2f
                )
            )
            views.setImageViewResource(
                R.id.widget_like_square,
                if (state.isLiked) R.drawable.ic_heart_filled else R.drawable.ic_heart
            )
            views.setInt(R.id.widget_like_square, "setColorFilter", likeIconColor)

            // Tonal circular Prev & Next buttons
            val tonalCircle = EcoDotWidgetArtworkRenderer.renderRoundedShape(
                116, 116, 58f, palette.tonalButtonBg,
                strokeColor = palette.rimStroke,
                strokeWidthPx = 2f
            )
            views.setImageViewBitmap(R.id.widget_prev_bg_square, tonalCircle)
            views.setImageViewBitmap(R.id.widget_next_bg_square, tonalCircle)
            views.setInt(R.id.widget_prev_square, "setColorFilter", palette.titleColor)
            views.setInt(R.id.widget_next_square, "setColorFilter", palette.titleColor)

            // Pixel Android 17 Expressive morphing squircle/pill Play-Pause button
            val playCorner = if (state.isPlaying) 34f else 68f
            views.setImageViewBitmap(
                R.id.widget_play_bg_square,
                EcoDotWidgetArtworkRenderer.renderRoundedShape(180, 128, playCorner, palette.primaryAccent)
            )
            views.setImageViewResource(
                R.id.widget_play_pause_square,
                if (state.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            views.setInt(R.id.widget_play_pause_square, "setColorFilter", palette.onPrimary)

            val openPi = openAppPendingIntent(context, widgetId * 10 + 1)
            views.setOnClickPendingIntent(R.id.widget_header_square, openPi)
            views.setOnClickPendingIntent(R.id.widget_spacer_square, openPi)
            views.setOnClickPendingIntent(R.id.widget_title_block_square, openPi)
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
