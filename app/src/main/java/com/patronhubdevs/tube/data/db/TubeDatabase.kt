package com.patronhubdevs.tube.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class Converters {
    @TypeConverter fun recentKindToString(v: RecentKind): String = v.name
    @TypeConverter fun stringToRecentKind(v: String): RecentKind = RecentKind.valueOf(v)
    @TypeConverter fun originToString(v: MediaOrigin): String = v.name
    @TypeConverter fun stringToOrigin(v: String): MediaOrigin = MediaOrigin.valueOf(v)
}

@Database(
    entities = [
        SearchHistoryEntity::class,
        BookmarkEntity::class,
        RecentItemEntity::class,
        LocalMediaEntity::class,
        LocalPlaylistEntity::class,
        LocalPlaylistEntryEntity::class,
        PlaybackPositionEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class TubeDatabase : RoomDatabase() {
    abstract fun searchHistory(): SearchHistoryDao
    abstract fun bookmarks(): BookmarkDao
    abstract fun recentItems(): RecentItemDao
    abstract fun localMedia(): LocalMediaDao
    abstract fun localPlaylists(): LocalPlaylistDao
    abstract fun playbackPositions(): PlaybackPositionDao

    companion object {
        fun build(context: Context): TubeDatabase =
            Room.databaseBuilder(context, TubeDatabase::class.java, "tube.db")
                // v1 has no migrations yet. Future versions MUST add Migration objects; destructive
                // fallback is deliberately not enabled so user data is never silently dropped.
                .build()
    }
}
