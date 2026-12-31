package com.example.ecodot.data.local.prefs

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

enum class AudioQuality {
    LOW,      // ~48 kbps
    NORMAL,   // ~128 kbps
    HIGH,     // High Opus (up to 256 kbps)
    HIGH_AAC  // High AAC / M4A (up to 256 kbps)
}

enum class VideoQuality {
    LOW,
    NORMAL,
    HIGH
}

enum class ThemeMode(val label: String) {
    OLED_BLACK("Pure Black"),
    DARK_SLATE("Dark Slate");

    companion object {
        fun fromPrefName(raw: String?): ThemeMode = when (raw) {
            DARK_SLATE.name -> DARK_SLATE
            else -> OLED_BLACK
        }
    }
}

enum class ThemeColorSource(val label: String) {
    GREYSCALE("Greyscale (Default)"),
    ALBUM_ART("Dynamic (Album Art)"),
    PRISM_GOLD("Prism Gold"),
    SIMP_DEFAULT("Solar Mist"),
    MIDNIGHT_VIOLET("Twilight Rose"),
    CRIMSON_VELVET("Velvet Dusk"),
    AURORA_EMERALD("Aurora Gold"),
    NORDIC_NOEL("Nordic Noel"),
    WINTER_FROST("Winter Frost"),
    FIRESIDE_HOLLY("Fireside Holly");

    companion object {
        fun fromPrefName(raw: String?): ThemeColorSource = when (raw) {
            GREYSCALE.name -> GREYSCALE
            ALBUM_ART.name -> ALBUM_ART
            PRISM_GOLD.name -> PRISM_GOLD
            SIMP_DEFAULT.name, "ABYSSAL_BLUE" -> SIMP_DEFAULT
            MIDNIGHT_VIOLET.name, "ROSE_QUARTZ", "CYBER_NEON" -> MIDNIGHT_VIOLET
            CRIMSON_VELVET.name, "GOLDEN_DUSK" -> CRIMSON_VELVET
            AURORA_EMERALD.name -> AURORA_EMERALD
            NORDIC_NOEL.name -> NORDIC_NOEL
            WINTER_FROST.name -> WINTER_FROST
            FIRESIDE_HOLLY.name -> FIRESIDE_HOLLY
            else -> GREYSCALE
        }
    }
}

enum class SponsorBlockCategory(val key: String, val displayName: String) {
    SPONSOR("sponsor", "Sponsor"),
    SELF_PROMO("selfpromo", "Unpaid / Self Promotion"),
    INTERACTION("interaction", "Interaction Reminder"),
    INTRO("intro", "Intermission / Intro Animation"),
    OUTRO("outro", "Endcards / Credits"),
    PREVIEW("preview", "Preview / Recap"),
    MUSIC_OFF_TOPIC("music_offtopic", "Music: Non-Music Section"),
    FILLER("filler", "Filler Tangent / Jokes"),
    POI_HIGHLIGHT("poi_highlight", "Highlight");

    companion object {
        val defaultKeys: Set<String> = setOf(
            SPONSOR.key,
            INTRO.key,
            OUTRO.key,
            MUSIC_OFF_TOPIC.key,
            PREVIEW.key
        )
    }
}

class UserPreferencesManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("ecodot_prefs", Context.MODE_PRIVATE)

    var audioQuality: AudioQuality
        get() {
            val name = prefs.getString("audio_quality", AudioQuality.HIGH.name) ?: AudioQuality.HIGH.name
            return try {
                AudioQuality.valueOf(name)
            } catch (e: Exception) {
                AudioQuality.HIGH
            }
        }
        set(value) {
            prefs.edit().putString("audio_quality", value.name).apply()
        }

    var videoQuality: VideoQuality
        get() {
            val name = prefs.getString("video_quality", VideoQuality.HIGH.name) ?: VideoQuality.HIGH.name
            return try {
                VideoQuality.valueOf(name)
            } catch (e: Exception) {
                VideoQuality.HIGH
            }
        }
        set(value) {
            prefs.edit().putString("video_quality", value.name).apply()
        }

    var audioDownloadQuality: AudioQuality
        get() {
            val name = prefs.getString("audio_download_quality", AudioQuality.HIGH.name) ?: AudioQuality.HIGH.name
            return try {
                AudioQuality.valueOf(name)
            } catch (e: Exception) {
                AudioQuality.HIGH
            }
        }
        set(value) {
            prefs.edit().putString("audio_download_quality", value.name).apply()
        }

    var videoDownloadQuality: VideoQuality
        get() {
            val name = prefs.getString("video_download_quality", VideoQuality.NORMAL.name) ?: VideoQuality.NORMAL.name
            return try {
                VideoQuality.valueOf(name)
            } catch (e: Exception) {
                VideoQuality.NORMAL
            }
        }
        set(value) {
            prefs.edit().putString("video_download_quality", value.name).apply()
        }

    var downloadMusicVideos: Boolean
        get() = prefs.getBoolean("download_music_videos", true)
        set(value) = prefs.edit().putBoolean("download_music_videos", value).apply()

    var offlineMode: Boolean
        get() = prefs.getBoolean("offline_mode", false)
        set(value) = prefs.edit().putBoolean("offline_mode", value).apply()

    var dataSaver: Boolean
        get() = prefs.getBoolean("data_saver", false)
        set(value) = prefs.edit().putBoolean("data_saver", value).apply()

    var searchHistory: List<String>
        get() = prefs.getString("search_history", "")?.split("|||")?.filter { it.isNotBlank() } ?: emptyList()
        set(value) = prefs.edit().putString("search_history", value.joinToString("|||")).apply()

    var killServiceOnExit: Boolean
        get() = prefs.getBoolean("kill_service_on_exit", false)
        set(value) = prefs.edit().putBoolean("kill_service_on_exit", value).apply()

    var crossfadeEnabled: Boolean
        get() = prefs.getBoolean("crossfade_enabled", false)
        set(value) = prefs.edit().putBoolean("crossfade_enabled", value).apply()

    // Duration in seconds; 0 = Auto (SimpMusic AutoMix)
    var crossfadeDuration: Int
        get() = prefs.getInt("crossfade_duration", 3)
        set(value) = prefs.edit().putInt("crossfade_duration", value).apply()

    var crossfadeDjMode: Boolean
        get() = prefs.getBoolean("crossfade_dj_mode", false)
        set(value) = prefs.edit().putBoolean("crossfade_dj_mode", value).apply()

    var crossfadeSkipAlbum: Boolean
        get() = prefs.getBoolean("crossfade_skip_album", true)
        set(value) = prefs.edit().putBoolean("crossfade_skip_album", value).apply()

    var appleAutoMixEnabled: Boolean
        get() = prefs.getBoolean("apple_automix_enabled", false)
        set(value) = prefs.edit().putBoolean("apple_automix_enabled", value).apply()

    var normalizeVolume: Boolean
        get() = prefs.getBoolean("normalize_volume", false)
        set(value) = prefs.edit().putBoolean("normalize_volume", value).apply()

    var skipSilent: Boolean
        get() = prefs.getBoolean("skip_silent", false)
        set(value) = prefs.edit().putBoolean("skip_silent", value).apply()

    var equalizerEnabled: Boolean
        get() = prefs.getBoolean("equalizer_enabled", false)
        set(value) = prefs.edit().putBoolean("equalizer_enabled", value).apply()

    var virtualizerStrength: Int
        get() = prefs.getInt("virtualizer_strength", 0)
        set(value) = prefs.edit().putInt("virtualizer_strength", value).apply()

    var bassBoostStrength: Int
        get() = prefs.getInt("bass_boost_strength", 0).coerceIn(0, 1000)
        set(value) = prefs.edit().putInt("bass_boost_strength", value.coerceIn(0, 1000)).apply()

    var sponsorBlockEnabled: Boolean
        get() = prefs.getBoolean("sponsor_block_enabled", true)
        set(value) = prefs.edit().putBoolean("sponsor_block_enabled", value).apply()

    var sponsorBlockCategories: Set<String>
        get() {
            val saved = prefs.getStringSet("sponsor_block_categories", null)
            return if (saved == null) {
                SponsorBlockCategory.defaultKeys
            } else {
                saved.map { if (it == "music_off_topic") "music_offtopic" else it }.toSet()
            }
        }
        set(value) = prefs.edit().putStringSet("sponsor_block_categories", HashSet(value)).apply()

    var themeMode: ThemeMode
        get() = ThemeMode.fromPrefName(prefs.getString("theme_mode", ThemeMode.OLED_BLACK.name))
        set(value) = prefs.edit().putString("theme_mode", value.name).apply()

    var themeColorSource: ThemeColorSource
        get() = ThemeColorSource.fromPrefName(prefs.getString("theme_color_source", ThemeColorSource.GREYSCALE.name))
        set(value) = prefs.edit().putString("theme_color_source", value.name).apply()

    var customThemeColorHex: String
        get() = prefs.getString("custom_theme_color_hex", "FF1ED760") ?: "FF1ED760"
        set(value) = prefs.edit().putString("custom_theme_color_hex", value).apply()

    var liquidGlassEnabled: Boolean
        get() = prefs.getBoolean("liquid_glass_enabled", true)
        set(value) = prefs.edit().putBoolean("liquid_glass_enabled", value).apply()

    var liquidGlassTint: Float
        get() = prefs.getFloat("liquid_glass_tint", 0.45f).coerceIn(0f, 1f)
        set(value) = prefs.edit().putFloat("liquid_glass_tint", value.coerceIn(0f, 1f)).apply()

    var winterSnowEnabled: Boolean
        get() = prefs.getBoolean("winter_snow_enabled", true)
        set(value) = prefs.edit().putBoolean("winter_snow_enabled", value).apply()

    var playerStyle: PlayerStyle
        get() = PlayerStyle.fromPrefName(prefs.getString("player_style", PlayerStyle.MATERIAL_CUBE.name))
        set(value) = prefs.edit().putString("player_style", value.name).apply()

    // ── Privacy-First Auth & New-Device Email 2FA State (Supabase-ready) ─────
    var authMode: com.example.ecodot.domain.model.AuthMode
        get() = com.example.ecodot.domain.model.AuthMode.fromStored(prefs.getString("auth_mode", null))
        set(value) = prefs.edit().putString("auth_mode", value.name).apply()

    var authEmail: String
        get() = prefs.getString("auth_email", "") ?: ""
        set(value) = prefs.edit().putString("auth_email", value.trim()).apply()

    var authDisplayName: String
        get() = prefs.getString("auth_display_name", "") ?: ""
        set(value) = prefs.edit().putString("auth_display_name", value.trim()).apply()

    var authUsername: String
        get() = prefs.getString("auth_username", "") ?: ""
        set(value) = prefs.edit().putString("auth_username", value.trim()).apply()

    var authUsernameLastChangedMs: Long
        get() = prefs.getLong("auth_username_last_changed_ms", 0L)
        set(value) = prefs.edit().putLong("auth_username_last_changed_ms", value).apply()

    var authNeedsUsernameSetup: Boolean
        get() = prefs.getBoolean("auth_needs_username_setup", false)
        set(value) = prefs.edit().putBoolean("auth_needs_username_setup", value).apply()

    var advFirstName: String
        get() = prefs.getString("adv_first_name", "") ?: ""
        set(value) = prefs.edit().putString("adv_first_name", value.trim()).apply()

    var advLastName: String
        get() = prefs.getString("adv_last_name", "") ?: ""
        set(value) = prefs.edit().putString("adv_last_name", value.trim()).apply()

    var advCountry: String
        get() = prefs.getString("adv_country", "") ?: ""
        set(value) = prefs.edit().putString("adv_country", value.trim()).apply()

    var advCountryCode: String
        get() = prefs.getString("adv_country_code", "") ?: ""
        set(value) = prefs.edit().putString("adv_country_code", value.trim().uppercase()).apply()

    var advCity: String
        get() = prefs.getString("adv_city", "") ?: ""
        set(value) = prefs.edit().putString("adv_city", value.trim()).apply()

    var advPincode: String
        get() = prefs.getString("adv_pincode", "") ?: ""
        set(value) = prefs.edit().putString("adv_pincode", value.trim()).apply()

    var notifiedFriendRequestIds: Set<String>
        get() = prefs.getStringSet("notified_friend_req_ids", emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet("notified_friend_req_ids", HashSet(value)).apply()

    fun getFriendOnlineNotifiedAtMs(friendUid: String): Long =
        prefs.getLong("friend_online_notified_$friendUid", 0L)

    fun setFriendOnlineNotifiedAtMs(friendUid: String, timestampMs: Long) {
        prefs.edit().putLong("friend_online_notified_$friendUid", timestampMs).apply()
    }

    var authLastSyncedUid: String
        get() = prefs.getString("auth_last_synced_uid", "") ?: ""
        set(value) = prefs.edit().putString("auth_last_synced_uid", value.trim()).apply()

    var authLastCloudSyncMs: Long
        get() = prefs.getLong("auth_last_cloud_sync_ms", 0L)
        set(value) = prefs.edit().putLong("auth_last_cloud_sync_ms", value).apply()

    var authCloudSyncDirty: Boolean
        get() = prefs.getBoolean("auth_cloud_sync_dirty", false)
        set(value) = prefs.edit().putBoolean("auth_cloud_sync_dirty", value).apply()

    var authAvatarUrl: String?
        get() = prefs.getString("auth_avatar_url", null)?.takeIf { it.isNotBlank() }
        set(value) = prefs.edit().putString("auth_avatar_url", value.orEmpty()).apply()

    var authTwoFactorEmailEnabled: Boolean
        get() = prefs.getBoolean("auth_2fa_email_enabled", true)
        set(value) = prefs.edit().putBoolean("auth_2fa_email_enabled", value).apply()

    var authDeviceTrusted: Boolean
        get() = prefs.getBoolean("auth_device_trusted", false)
        set(value) = prefs.edit().putBoolean("auth_device_trusted", value).apply()

    var authTrustedDeviceLabel: String
        get() = prefs.getString("auth_trusted_device_label", "") ?: ""
        set(value) = prefs.edit().putString("auth_trusted_device_label", value.trim()).apply()

    var authLastSignInAtMs: Long
        get() = prefs.getLong("auth_last_sign_in_ms", 0L)
        set(value) = prefs.edit().putLong("auth_last_sign_in_ms", value).apply()

    var authPrivacyConsentAccepted: Boolean
        get() = prefs.getBoolean("auth_privacy_consent_accepted", false)
        set(value) = prefs.edit().putBoolean("auth_privacy_consent_accepted", value).apply()

    /** Random app-scoped install token used for new-device alerts (never IMEI/serial/model). */
    fun getOrCreateInstallToken(): String {
        val existing = prefs.getString("auth_install_token", null)
        if (!existing.isNullOrBlank() && existing.length >= 24) return existing
        val generated = java.util.UUID.randomUUID().toString() + "-" + java.util.UUID.randomUUID().toString().take(12)
        prefs.edit().putString("auth_install_token", generated).apply()
        return generated
    }

    var legacyProfileMigrationCompletedV134: Boolean
        get() = prefs.getBoolean("legacy_profile_migration_v134_done", false)
        set(value) = prefs.edit().putBoolean("legacy_profile_migration_v134_done", value).apply()

    var lastAutoBackupNotifiedVersionCode: Long
        get() = prefs.getLong("last_auto_backup_notified_vc", 0L)
        set(value) = prefs.edit().putLong("last_auto_backup_notified_vc", value).apply()

    var selectedEqPreset: String
        get() = prefs.getString("selected_eq_preset", "Flat") ?: "Flat"
        set(value) = prefs.edit().putString("selected_eq_preset", value).apply()

    var eqPreampDb: Float
        get() = prefs.getFloat("eq_preamp_db", 0f).coerceIn(-12f, 12f)
        set(value) = prefs.edit().putFloat("eq_preamp_db", value.coerceIn(-12f, 12f)).apply()

    var selectedAutoEqName: String
        get() = prefs.getString("selected_autoeq_name", "") ?: ""
        set(value) = prefs.edit().putString("selected_autoeq_name", value).apply()

    var selectedAutoEqSource: String
        get() = prefs.getString("selected_autoeq_source", "") ?: ""
        set(value) = prefs.edit().putString("selected_autoeq_source", value).apply()

    var customEqBandsRaw: String
        get() = prefs.getString("custom_eq_bands", "") ?: ""
        set(value) = prefs.edit().putString("custom_eq_bands", value).apply()

    var customEqPresetsRaw: String
        get() = prefs.getString("custom_eq_presets", "") ?: ""
        set(value) = prefs.edit().putString("custom_eq_presets", value).apply()

    var libraryIsGrid: Boolean
        get() = prefs.getBoolean("library_is_grid", true)
        set(value) = prefs.edit().putBoolean("library_is_grid", value).apply()

    var librarySort: String
        get() = prefs.getString("library_sort", "RECENTLY_ADDED") ?: "RECENTLY_ADDED"
        set(value) = prefs.edit().putString("library_sort", value).apply()

    var pinnedPlaylistIds: Set<String>
        get() = prefs.getStringSet("pinned_playlist_ids", emptySet()) ?: emptySet()
        set(value) = prefs.edit().putStringSet("pinned_playlist_ids", value).apply()

    fun isPlaylistPinned(playlistId: Long): Boolean {
        return pinnedPlaylistIds.contains(playlistId.toString())
    }

    fun togglePinPlaylist(playlistId: Long): Boolean {
        val current = pinnedPlaylistIds.toMutableSet()
        val key = playlistId.toString()
        val willBePinned = if (current.contains(key)) {
            current.remove(key)
            false
        } else {
            current.add(key)
            true
        }
        pinnedPlaylistIds = current
        return willBePinned
    }

    var cachedTrackIds: Set<String>
        get() = prefs.getStringSet("cached_track_ids", emptySet())?.toSet() ?: emptySet()
        set(value) {
            prefs.edit().putStringSet("cached_track_ids", HashSet(value)).apply()
        }

    val cachedTrackIdsFlow: Flow<Set<String>> = callbackFlow {
        trySend(cachedTrackIds)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "cached_track_ids") {
                trySend(cachedTrackIds)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun addCachedTrackId(trackId: String) {
        val current = HashSet(cachedTrackIds)
        if (current.add(trackId)) {
            cachedTrackIds = current
        }
    }

    fun removeCachedTrackId(trackId: String) {
        val current = HashSet(cachedTrackIds)
        if (current.remove(trackId)) {
            cachedTrackIds = current
        }
    }

    fun clearCachedTrackIds() {
        cachedTrackIds = emptySet()
    }

    var cacheLimitMb: Long
        get() = prefs.getLong("cache_limit_mb", 0L) // 0 = dynamic / unlimited (no artificial limit)
        set(value) = prefs.edit().putLong("cache_limit_mb", value).apply()

    var autoCheckUpdates: Boolean
        get() = prefs.getBoolean("auto_check_updates", true)
        set(value) = prefs.edit().putBoolean("auto_check_updates", value).apply()

    var updateNotificationsEnabled: Boolean
        get() = true
        set(@Suppress("UNUSED_PARAMETER") value) = prefs.edit().putBoolean("update_notifications_enabled", true).apply()

    var dailyEngagementNotificationsEnabled: Boolean
        get() = true
        set(@Suppress("UNUSED_PARAMETER") value) = prefs.edit().putBoolean("daily_engagement_notifications_enabled", true).apply()

    // ── In-App Developer Profile & 5-Star GitHub Review Prompt ──────────────
    var hasCompletedAppReview: Boolean
        get() = prefs.getBoolean("has_completed_app_review", false)
        set(value) = prefs.edit().putBoolean("has_completed_app_review", value).apply()

    var appReviewRating: Int
        get() = prefs.getInt("app_review_rating", 0).coerceIn(0, 5)
        set(value) = prefs.edit().putInt("app_review_rating", value.coerceIn(0, 5)).apply()

    var appReviewNextPromptAtMs: Long
        get() = prefs.getLong("app_review_next_prompt_at_ms", 0L)
        set(value) = prefs.edit().putLong("app_review_next_prompt_at_ms", value).apply()

    var lastNotifiedUpdateKey: String
        get() = prefs.getString("last_notified_update_key", "") ?: ""
        set(value) = prefs.edit().putString("last_notified_update_key", value).apply()

    var dailyNotifDateKey: String
        get() = prefs.getString("daily_notif_date_key", "") ?: ""
        set(value) = prefs.edit().putString("daily_notif_date_key", value).apply()

    var dailyNotifSentCount: Int
        get() = prefs.getInt("daily_notif_sent_count", 0)
        set(value) = prefs.edit().putInt("daily_notif_sent_count", value).apply()

    var lastEngagementSlotIdx: Int
        get() = prefs.getInt("last_engagement_slot_idx", -1)
        set(value) = prefs.edit().putInt("last_engagement_slot_idx", value).apply()

    var lastNewYearNotifYear: Int
        get() = prefs.getInt("last_new_year_notif_year", 0)
        set(value) = prefs.edit().putInt("last_new_year_notif_year", value).apply()

    var engagementRotationSeed: Int
        get() = prefs.getInt("engagement_rotation_seed", 0)
        set(value) = prefs.edit().putInt("engagement_rotation_seed", value).apply()

    var lastUpdateCheckTime: Long
        get() = prefs.getLong("last_update_check_time", 0L)
        set(value) = prefs.edit().putLong("last_update_check_time", value).apply()

    companion object {
        const val DEFAULT_GITHUB_OWNER = "Debug01-dEoW"
        const val DEFAULT_GITHUB_REPO = "EcoDot-MusicApp"
        const val DEFAULT_GITHUB_PROFILE_URL = "https://github.com/Debug01-dEoW"
        const val DEFAULT_GITHUB_REPO_URL = "https://github.com/Debug01-dEoW/EcoDot-MusicApp"
        const val DEFAULT_GITHUB_RELEASES_URL = "https://github.com/Debug01-dEoW/EcoDot-MusicApp/releases"
        const val DEFAULT_SUPPORT_URL = com.example.ecodot.util.SupportUpiConfig.GITHUB_SUPPORT_PAGE_URL
        const val DEFAULT_UPI_ID = com.example.ecodot.util.SupportUpiConfig.UPI_ID
        const val DEFAULT_UPDATE_JSON_URL = "https://raw.githubusercontent.com/Debug01-dEoW/EcoDot-MusicApp/main/version.json"
        const val APP_DESCRIPTION = "A vibrant 120Hz Android music & video player featuring Material Cube & Apple Music Now Playing styles, crystal-clear Liquid Glass optics, morphing M3 Expressive artwork, seamless 1080p video playback, AutoMix DJ crossfade, and YouTube Music streaming — crafted by Debug01-dEoW aka Deep."
    }

    var updateJsonUrl: String
        get() {
            val saved = prefs.getString("update_json_url", DEFAULT_UPDATE_JSON_URL)
            return if (saved.isNullOrBlank() || saved.contains("deep082008/EcoDot/")) {
                DEFAULT_UPDATE_JSON_URL
            } else {
                saved
            }
        }
        set(value) = prefs.edit().putString("update_json_url", value).apply()

    var githubOwner: String
        get() {
            val saved = prefs.getString("github_owner", DEFAULT_GITHUB_OWNER)
            return if (saved.isNullOrBlank() || saved == "deep082008") DEFAULT_GITHUB_OWNER else saved
        }
        set(value) = prefs.edit().putString("github_owner", value).apply()

    var githubRepo: String
        get() {
            val saved = prefs.getString("github_repo", DEFAULT_GITHUB_REPO)
            return if (saved.isNullOrBlank() || saved == "EcoDot") DEFAULT_GITHUB_REPO else saved
        }
        set(value) = prefs.edit().putString("github_repo", value).apply()

    var selectedHomeCountry: String
        get() = prefs.getString("selected_home_country", "Global") ?: "Global"
        set(value) = prefs.edit().putString("selected_home_country", value).apply()

    var autoBackupFrequency: String
        get() = prefs.getString("auto_backup_frequency", "OFF") ?: "OFF"
        set(value) = prefs.edit().putString("auto_backup_frequency", value).apply()

    var autoBackupTreeUri: String?
        get() = prefs.getString("auto_backup_tree_uri", null)
        set(value) {
            if (value.isNullOrBlank()) prefs.edit().remove("auto_backup_tree_uri").apply()
            else prefs.edit().putString("auto_backup_tree_uri", value).apply()
        }

    var lastBackupTimestamp: Long
        get() = prefs.getLong("last_backup_timestamp", 0L)
        set(value) = prefs.edit().putLong("last_backup_timestamp", value).apply()

    var lastBackupSummary: String
        get() = prefs.getString("last_backup_summary", "") ?: ""
        set(value) = prefs.edit().putString("last_backup_summary", value).apply()

    // ── Continuous Playback & Queue Restoration ─────────────────────────────
    var endlessModeEnabled: Boolean
        get() = prefs.getBoolean("endless_mode_enabled", true)
        set(value) = prefs.edit().putBoolean("endless_mode_enabled", value).apply()

    var shuffleModeEnabled: Boolean
        get() = prefs.getBoolean("shuffle_mode_enabled", false)
        set(value) = prefs.edit().putBoolean("shuffle_mode_enabled", value).apply()

    var repeatMode: Int
        get() = prefs.getInt("repeat_mode", 0)
        set(value) = prefs.edit().putInt("repeat_mode", value).apply()

    var savedQueueJson: String?
        get() = prefs.getString("saved_queue_json", null)
        set(value) {
            if (value.isNullOrBlank()) prefs.edit().remove("saved_queue_json").apply()
            else prefs.edit().putString("saved_queue_json", value).apply()
        }

    var savedQueueIndex: Int
        get() = prefs.getInt("saved_queue_index", 0)
        set(value) = prefs.edit().putInt("saved_queue_index", value).apply()

    var savedQueuePositionMs: Long
        get() = prefs.getLong("saved_queue_position_ms", 0L)
        set(value) = prefs.edit().putLong("saved_queue_position_ms", value).apply()

    var appLogoStyle: AppLogoStyle
        get() = AppLogoStyle.fromPrefName(prefs.getString("app_logo_style", null))
        set(value) = prefs.edit().putString("app_logo_style", value.name).apply()

    // ── Lyrics Timing Sync, Style, Provider & Romanization Preferences ──────
    var lyricsStyle: LyricsStyle
        get() = LyricsStyle.fromStored(prefs.getString("lyrics_style", LyricsStyle.APPLE_MUSIC.name))
        set(value) = prefs.edit().putString("lyrics_style", value.name).apply()

    var lyricsProvider: com.example.ecodot.data.remote.LyricsProvider
        get() = com.example.ecodot.data.remote.LyricsProvider.fromStored(
            prefs.getString("lyrics_provider", com.example.ecodot.data.remote.LyricsProvider.AUTO.name)
        )
        set(value) = prefs.edit().putString("lyrics_provider", value.name).apply()

    var lyricsOffsetMs: Int
        get() = prefs.getInt("lyrics_offset_ms", 0).coerceIn(-10_000, 10_000)
        set(value) = prefs.edit().putInt("lyrics_offset_ms", value.coerceIn(-10_000, 10_000)).apply()

    var lyricsRomanizationEnabled: Boolean
        get() = prefs.getBoolean("lyrics_romanization_enabled", true)
        set(value) = prefs.edit().putBoolean("lyrics_romanization_enabled", value).apply()

    /** Empty set means Auto (all supported non-Latin scripts). */
    var lyricsRomanizationLanguages: Set<String>
        get() = prefs.getStringSet("lyrics_romanization_languages", emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet("lyrics_romanization_languages", value.toSet()).apply()

    // ── Playback Speed & Pitch ──────────────────────────────────────────────
    var playbackSpeed: Float
        get() = prefs.getFloat("playback_speed", 1.0f).coerceIn(0.5f, 2.0f)
        set(value) = prefs.edit().putFloat("playback_speed", value.coerceIn(0.5f, 2.0f)).apply()

    var playbackPitch: Float
        get() = prefs.getFloat("playback_pitch", 1.0f).coerceIn(0.5f, 2.0f)
        set(value) = prefs.edit().putFloat("playback_pitch", value.coerceIn(0.5f, 2.0f)).apply()

    // ── Saved Albums Persistence ────────────────────────────────────────────
    var savedAlbumsJson: String?
        get() = prefs.getString("saved_albums_json", null)
        set(value) {
            if (value.isNullOrBlank()) prefs.edit().remove("saved_albums_json").apply()
            else prefs.edit().putString("saved_albums_json", value).apply()
        }

    // ── One-Time Post-Update Migrations & Notifications ─────────────────────
    var lastThemeResetVersionCode: Long
        get() = prefs.getLong("last_theme_reset_version_code", 0L)
        set(value) = prefs.edit().putLong("last_theme_reset_version_code", value).apply()

    var lastPostUpdateChaiVersionCode: Long
        get() = prefs.getLong("last_post_update_chai_version_code", 0L)
        set(value) = prefs.edit().putLong("last_post_update_chai_version_code", value).apply()
}

enum class LyricsStyle(
    val label: String,
    val subtitle: String
) {
    APPLE_MUSIC(
        label = "Apple Music",
        subtitle = "Large shallow-depth blur focus, word glow & interlude dots"
    ),
    CLASSIC(
        label = "Classic",
        subtitle = "Sharp unblurred lines, balanced scale focus & compact spacing"
    );

    companion object {
        fun fromStored(raw: String?): LyricsStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: APPLE_MUSIC
    }
}

enum class AppLogoStyle(
    val label: String,
    val subtitle: String,
    val aliasClassName: String
) {
    AURA_GRADIENT(
        label = "Aura Gradient",
        subtitle = "Violet & cyan wave",
        aliasClassName = "com.example.ecodot.LauncherAura"
    ),
    LIQUID_CRYSTAL(
        label = "Liquid Crystal",
        subtitle = "Transparent 3D glass prism",
        aliasClassName = "com.example.ecodot.LauncherCrystal"
    ),
    MONOCHROME_SATIN(
        label = "Monochrome Satin",
        subtitle = "Pearlescent silver on black",
        aliasClassName = "com.example.ecodot.LauncherMono"
    ),
    CHROMATIC_GLASS(
        label = "Chromatic Glass",
        subtitle = "Prismatic iridescent wave · Default",
        aliasClassName = "com.example.ecodot.LauncherPrism"
    ),
    PRISM_GOLD(
        label = "Prism Gold",
        subtitle = "Limited 2027 champagne gold wave",
        aliasClassName = "com.example.ecodot.LauncherGold"
    );

    companion object {
        fun fromPrefName(raw: String?): AppLogoStyle = when {
            raw.isNullOrBlank() -> CHROMATIC_GLASS
            else -> entries.firstOrNull { it.name == raw } ?: CHROMATIC_GLASS
        }
    }
}

enum class PlayerStyle {
    MATERIAL_CUBE,
    APPLE_MUSIC;

    companion object {
        fun fromPrefName(raw: String?): PlayerStyle = when {
            raw.isNullOrBlank() -> MATERIAL_CUBE
            else -> entries.firstOrNull { it.name == raw } ?: MATERIAL_CUBE
        }
    }
}
