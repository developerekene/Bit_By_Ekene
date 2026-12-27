package com.devekene.bit.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorIndex: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "taskId"]
)
data class PlaylistTrackEntity(
    val playlistId: String,
    val taskId: String,
    val position: Int = 0,
    val addedAt: Long = System.currentTimeMillis()
)

data class PlaylistSummary(
    val playlist: PlaylistEntity,
    val taskIds: List<String>
) {
    val trackCount: Int get() = taskIds.size
}
