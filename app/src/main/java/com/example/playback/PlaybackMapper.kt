package com.example.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.data.AudioTrack

object PlaybackMapper {
    private const val EXTRA_TRACK_ID = "extra_track_id"
    private const val EXTRA_FORMAT = "extra_format"
    private const val EXTRA_FOLDER_PATH = "extra_folder_path"
    private const val EXTRA_FOLDER_NAME = "extra_folder_name"
    private const val EXTRA_FILE_NAME = "extra_file_name"
    private const val EXTRA_ALBUM_ID = "extra_album_id"
    private const val EXTRA_DURATION_MS = "extra_duration_ms"
    private const val EXTRA_SAMPLE_RATE = "extra_sample_rate"
    private const val EXTRA_BITRATE = "extra_bitrate"

    fun toMediaItem(track: AudioTrack): MediaItem {
        val extras = Bundle().apply {
            putLong(EXTRA_TRACK_ID, track.id)
            putString(EXTRA_FORMAT, track.formatLabel)
            putString(EXTRA_FOLDER_PATH, track.folderPath)
            putString(EXTRA_FOLDER_NAME, track.folderName)
            putString(EXTRA_FILE_NAME, track.fileName)
            putLong(EXTRA_ALBUM_ID, track.albumId)
            putLong(EXTRA_DURATION_MS, track.durationMs)
            putInt(EXTRA_SAMPLE_RATE, track.sampleRateHz)
            putInt(EXTRA_BITRATE, track.bitrateKbps)
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(track.albumArtUri)
            .setExtras(extras)
            .build()

        return MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(track.contentUri)
            .setMediaMetadata(metadata)
            .build()
    }

    fun fromMediaItem(item: MediaItem): AudioTrack {
        val meta = item.mediaMetadata
        val extras = meta.extras
        val uri = item.localConfiguration?.uri ?: Uri.EMPTY
        return AudioTrack(
            id = extras?.getLong(EXTRA_TRACK_ID) ?: item.mediaId.toLongOrNull() ?: uri.toString().hashCode().toLong(),
            contentUri = uri,
            title = meta.title?.toString()?.ifBlank { "Unknown Track" } ?: "Unknown Track",
            artist = meta.artist?.toString()?.ifBlank { "Unknown Artist" } ?: "Unknown Artist",
            album = meta.albumTitle?.toString()?.ifBlank { "Unknown Album" } ?: "Unknown Album",
            albumId = extras?.getLong(EXTRA_ALBUM_ID) ?: 0L,
            albumArtUri = meta.artworkUri,
            durationMs = extras?.getLong(EXTRA_DURATION_MS) ?: 0L,
            folderPath = extras?.getString(EXTRA_FOLDER_PATH) ?: "",
            folderName = extras?.getString(EXTRA_FOLDER_NAME) ?: "Local Storage",
            fileName = extras?.getString(EXTRA_FILE_NAME) ?: "",
            formatLabel = extras?.getString(EXTRA_FORMAT) ?: "AUDIO",
            sampleRateHz = extras?.getInt(EXTRA_SAMPLE_RATE) ?: 0,
            bitrateKbps = extras?.getInt(EXTRA_BITRATE) ?: 0
        )
    }
}
