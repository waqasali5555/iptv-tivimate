package com.plextech.tvplayer.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

enum class CatalogType {
    LIVE,
    VOD,
    SERIES
}

class CatalogConverters {
    @TypeConverter
    fun fromCatalogType(value: CatalogType): String = value.name

    @TypeConverter
    fun toCatalogType(value: String): CatalogType =
        runCatching { CatalogType.valueOf(value) }.getOrDefault(CatalogType.LIVE)
}

@Entity(
    tableName = "categories",
    indices = [
        Index(value = ["playlistSlot", "type", "sortOrder"])
    ]
)
data class CategoryEntity(
    @PrimaryKey
    val id: String,
    val playlistSlot: Int,
    val categoryId: String,
    val categoryName: String,
    val type: CatalogType,
    val isLocked: Boolean = false,
    val sortOrder: Int = 0
) {
    companion object {
        fun buildId(playlistSlot: Int, type: CatalogType, categoryId: String): String =
            "${playlistSlot}_${type.name}_$categoryId"
    }
}

@Entity(
    tableName = "channels",
    indices = [
        Index(value = ["playlistSlot", "type", "categoryId"]),
        Index(value = ["playlistSlot", "isFavorite"]),
        Index(value = ["playlistSlot", "epgChannelId"]),
        Index(value = ["playlistSlot", "name"])
    ]
)
data class ChannelEntity(
    @PrimaryKey
    val id: String,
    val playlistSlot: Int,
    val streamId: String,
    val name: String,
    val streamIcon: String = "",
    val epgChannelId: String = "",
    val categoryId: String = "",
    val streamUrl: String = "",
    val type: CatalogType,
    val isFavorite: Boolean = false,
    val lastWatchedAt: Long = 0L,
    val containerExtension: String = "",
    val streamNum: Int = 0,
    val tvArchive: Int = 0,
    val tvArchiveDuration: Int = 0
) {
    companion object {
        fun buildId(playlistSlot: Int, type: CatalogType, streamId: String): String =
            "${playlistSlot}_${type.name}_$streamId"
    }
}

@Entity(
    tableName = "epg_programs",
    indices = [
        Index(value = ["playlistSlot", "epgChannelId", "startTimeMillis", "endTimeMillis"])
    ]
)
data class EpgProgramEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val playlistSlot: Int,
    val epgChannelId: String,
    val title: String,
    val description: String = "",
    val startTimeMillis: Long,
    val endTimeMillis: Long
)
