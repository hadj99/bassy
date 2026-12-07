package com.example.data

import android.content.Context
import android.net.Uri
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_tracks",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("playlistId")]
)
data class PlaylistTrackEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val playlistId: Long,
    val trackId: Long,
    val uriString: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val albumArtUriString: String?,
    val durationMs: Long,
    val folderPath: String,
    val folderName: String,
    val fileName: String,
    val formatLabel: String,
    val positionOrder: Int
) {
    fun toAudioTrack(): AudioTrack = AudioTrack(
        id = trackId,
        contentUri = Uri.parse(uriString),
        title = title,
        artist = artist,
        album = album,
        albumId = albumId,
        albumArtUri = albumArtUriString?.let { Uri.parse(it) },
        durationMs = durationMs,
        folderPath = folderPath,
        folderName = folderName,
        fileName = fileName,
        formatLabel = formatLabel
    )
}

data class PlaylistWithTracks(
    @Embedded val playlist: PlaylistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "playlistId"
    )
    val tracks: List<PlaylistTrackEntity>
)

@Dao
interface PlaylistDao {
    @Transaction
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistWithTracks>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrack(track: PlaylistTrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE rowId = :rowId")
    suspend fun deleteTrackFromPlaylist(rowId: Long)

    @Query("SELECT COALESCE(MAX(positionOrder), -1) + 1 FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun nextOrderIndex(playlistId: Long): Int
}

@Database(
    entities = [PlaylistEntity::class, PlaylistTrackEntity::class],
    version = 1,
    exportSchema = false
)
abstract class StudioRoomDatabase : RoomDatabase() {
    abstract fun playlistDao(): PlaylistDao

    companion object {
        @Volatile
        private var INSTANCE: StudioRoomDatabase? = null

        fun getInstance(context: Context): StudioRoomDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudioRoomDatabase::class.java,
                    "studioroom_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class PlaylistRepository(private val dao: PlaylistDao) {
    val playlists: Flow<List<PlaylistWithTracks>> = dao.observePlaylists()

    suspend fun createPlaylist(name: String): Long {
        val cleanName = name.trim().ifEmpty { "Studio Mix" }
        return dao.insertPlaylist(PlaylistEntity(name = cleanName))
    }

    suspend fun deletePlaylist(playlistId: Long) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun addTrackToPlaylist(playlistId: Long, track: AudioTrack) {
        val nextOrder = dao.nextOrderIndex(playlistId)
        dao.insertTrack(
            PlaylistTrackEntity(
                playlistId = playlistId,
                trackId = track.id,
                uriString = track.contentUri.toString(),
                title = track.title,
                artist = track.artist,
                album = track.album,
                albumId = track.albumId,
                albumArtUriString = track.albumArtUri?.toString(),
                durationMs = track.durationMs,
                folderPath = track.folderPath,
                folderName = track.folderName,
                fileName = track.fileName,
                formatLabel = track.formatLabel,
                positionOrder = nextOrder
            )
        )
    }

    suspend fun removeTrackFromPlaylist(rowId: Long) {
        dao.deleteTrackFromPlaylist(rowId)
    }
}
