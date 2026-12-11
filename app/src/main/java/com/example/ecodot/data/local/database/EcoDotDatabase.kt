package com.example.ecodot.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.ecodot.data.local.dao.*
import com.example.ecodot.data.local.entities.*

@Database(
    entities = [
        Track::class, 
        Playlist::class, 
        PlaylistTrack::class, 
        PlaybackHistory::class, 
        UserProfile::class,
        RecentSearchItem::class,
        FollowedArtist::class
    ],
    version = 14,
    exportSchema = false
)
abstract class EcoDotDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun historyDao(): PlaybackHistoryDao
    abstract fun profileDao(): UserProfileDao
    abstract fun recentSearchDao(): RecentSearchDao
    abstract fun followedArtistDao(): FollowedArtistDao

    companion object {
        const val DATABASE_NAME = "ecodot_db"

        private val MIGRATION_13_14 = object : androidx.room.migration.Migration(13, 14) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TEMP TABLE IF NOT EXISTS _backup_playlist_tracks AS SELECT playlistId, trackId, addedAt FROM playlist_tracks")
                db.execSQL("CREATE TEMP TABLE IF NOT EXISTS _backup_playback_history AS SELECT id, trackId, timestamp FROM playback_history")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tracks_new` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `duration` INTEGER NOT NULL,
                        `path` TEXT NOT NULL,
                        `albumArtUri` TEXT,
                        `isYouTube` INTEGER NOT NULL,
                        `artistId` TEXT,
                        `albumId` TEXT,
                        `genre` TEXT,
                        `playCount` INTEGER NOT NULL,
                        `lastPlayedAt` INTEGER,
                        `isExplicit` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `tracks_new` (`id`, `title`, `artist`, `album`, `duration`, `path`, `albumArtUri`, `isYouTube`, `artistId`, `albumId`, `genre`, `playCount`, `lastPlayedAt`, `isExplicit`)
                    SELECT `id`, `title`, `artist`, `album`, `duration`, `path`, `albumArtUri`, `isYouTube`, `artistId`, `albumId`, `genre`, `playCount`, `lastPlayedAt`, `isExplicit` FROM `tracks`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `tracks`")
                db.execSQL("ALTER TABLE `tracks_new` RENAME TO `tracks`")
                db.execSQL("INSERT OR IGNORE INTO `playlist_tracks` (`playlistId`, `trackId`, `addedAt`) SELECT `playlistId`, `trackId`, `addedAt` FROM `_backup_playlist_tracks`")
                db.execSQL("INSERT OR IGNORE INTO `playback_history` (`id`, `trackId`, `timestamp`) SELECT `id`, `trackId`, `timestamp` FROM `_backup_playback_history`")
                db.execSQL("DROP TABLE IF EXISTS `_backup_playlist_tracks`")
                db.execSQL("DROP TABLE IF EXISTS `_backup_playback_history`")
            }
        }

        @Volatile
        private var INSTANCE: EcoDotDatabase? = null

        fun getInstance(context: android.content.Context): EcoDotDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = androidx.room.Room.databaseBuilder(
                    context.applicationContext,
                    EcoDotDatabase::class.java,
                    DATABASE_NAME
                )
                .addMigrations(MIGRATION_13_14)
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
