package com.example.data

import android.net.Uri

data class AudioTrack(
    val id: Long,
    val contentUri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val albumArtUri: Uri?,
    val durationMs: Long,
    val folderPath: String,
    val folderName: String,
    val fileName: String,
    val formatLabel: String,
    val sampleRateHz: Int = 0,
    val bitrateKbps: Int = 0
)

data class AudioFolderGroup(
    val folderPath: String,
    val folderName: String,
    val tracks: List<AudioTrack>
)

data class AudioAlbumGroup(
    val albumId: Long,
    val albumName: String,
    val artistName: String,
    val artUri: Uri?,
    val tracks: List<AudioTrack>
)

data class AudioArtistGroup(
    val artistName: String,
    val tracks: List<AudioTrack>
)
