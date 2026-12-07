package com.example.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class LocalAudioScanner(private val context: Context) {

    private val supportedExtensions = setOf(
        "mp3", "flac", "wav", "ogg", "m4a", "aac", "opus"
    )

    suspend fun scanDeviceAudio(): List<AudioTrack> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<AudioTrack>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.MIME_TYPE
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Audio.Media.DATA)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} > 5000"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    @Suppress("DEPRECATION")
                    cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val fileName = cursor.getString(displayNameCol) ?: "Unknown"
                    val mimeType = cursor.getString(mimeCol) ?: ""
                    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    val format = resolveFormatLabel(ext, mimeType) ?: continue

                    val durationMs = cursor.getLong(durationCol).coerceAtLeast(0L)
                    if (durationMs in 1..1999) continue // Skip short notification chimes

                    val rawTitle = cursor.getString(titleCol).orEmpty().trim()
                    val title = if (rawTitle.isNotEmpty()) rawTitle else fileName.substringBeforeLast('.')
                    val rawArtist = cursor.getString(artistCol).orEmpty().trim()
                    val artist = if (rawArtist.isEmpty() || rawArtist == "<unknown>") "Unknown Artist" else rawArtist
                    val rawAlbum = cursor.getString(albumCol).orEmpty().trim()
                    val album = if (rawAlbum.isEmpty() || rawAlbum == "<unknown>") "Unknown Album" else rawAlbum
                    val albumId = cursor.getLong(albumIdCol)

                    val rawPath = if (pathCol >= 0) cursor.getString(pathCol).orEmpty() else ""
                    val normalizedFolder = normalizeFolderPath(rawPath, fileName)
                    val folderName = normalizedFolder.trimEnd('/').substringAfterLast('/', "Device Storage")
                        .ifEmpty { "Device Storage" }

                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val artUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId
                        )
                    } else null

                    tracks.add(
                        AudioTrack(
                            id = id,
                            contentUri = contentUri,
                            title = title,
                            artist = artist,
                            album = album,
                            albumId = albumId,
                            albumArtUri = artUri,
                            durationMs = durationMs,
                            folderPath = normalizedFolder,
                            folderName = folderName,
                            fileName = fileName,
                            formatLabel = format
                        )
                    )
                }
            }
        }
        tracks
    }

    suspend fun inspectSingleUri(uri: Uri, folderOverride: String = "Picked Files"): AudioTrack? =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val fileName = queryDisplayName(resolver, uri) ?: uri.lastPathSegment ?: "Audio File"
                val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                val mime = resolver.getType(uri) ?: ""
                val format = resolveFormatLabel(ext, mime) ?: "AUDIO"

                var title = fileName.substringBeforeLast('.')
                var artist = "Unknown Artist"
                var album = "Local File"
                var durationMs = 0L
                var sampleRate = 0
                var bitrateKbps = 0

                val mmr = MediaMetadataRetriever()
                try {
                    mmr.setDataSource(context, uri)
                    mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }?.let {
                        title = it.trim()
                    }
                    mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }?.let {
                        artist = it.trim()
                    }
                    mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }?.let {
                        album = it.trim()
                    }
                    mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let {
                        durationMs = it
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()?.let {
                            sampleRate = it
                        }
                    }
                    mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()?.let {
                        bitrateKbps = it / 1000
                    }
                } finally {
                    mmr.release()
                }

                AudioTrack(
                    id = uri.toString().hashCode().toLong(),
                    contentUri = uri,
                    title = title,
                    artist = artist,
                    album = album,
                    albumId = 0L,
                    albumArtUri = null,
                    durationMs = durationMs,
                    folderPath = folderOverride,
                    folderName = folderOverride,
                    fileName = fileName,
                    formatLabel = format,
                    sampleRateHz = sampleRate,
                    bitrateKbps = bitrateKbps
                )
            }.getOrNull()
        }

    suspend fun scanSafTree(treeUri: Uri): List<AudioTrack> = withContext(Dispatchers.IO) {
        val result = mutableListOf<AudioTrack>()
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val folderName = rootDocId.substringAfterLast(':', rootDocId)
            .substringAfterLast('/', "Picked Folder")
            .ifEmpty { "Picked Folder" }

        val queue = ArrayDeque<String>()
        queue.add(rootDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )

        var safetyCounter = 0
        while (queue.isNotEmpty() && safetyCounter < 400) {
            val currentDocId = queue.removeFirst()
            safetyCounter++
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, currentDocId)
            runCatching {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

                    while (cursor.moveToNext()) {
                        val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "" else ""
                        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            queue.add(docId)
                        } else {
                            val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                            if (ext in supportedExtensions || mime.startsWith("audio/")) {
                                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                                inspectSingleUri(docUri, folderName)?.let { result.add(it) }
                            }
                        }
                    }
                }
            }
        }
        result
    }

    suspend fun enrichTechnicalDetails(track: AudioTrack): AudioTrack = withContext(Dispatchers.IO) {
        if (track.sampleRateHz > 0 && track.bitrateKbps > 0) return@withContext track
        runCatching {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, track.contentUri)
                val sr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
                } else {
                    0
                }
                val br = (mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0) / 1000
                track.copy(
                    sampleRateHz = if (sr > 0) sr else track.sampleRateHz,
                    bitrateKbps = if (br > 0) br else track.bitrateKbps
                )
            } finally {
                mmr.release()
            }
        }.getOrDefault(track)
    }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
        var cursor: Cursor? = null
        return try {
            cursor = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        } catch (_: Exception) {
            null
        } finally {
            cursor?.close()
        }
    }

    private fun normalizeFolderPath(rawPath: String, fileName: String): String {
        if (rawPath.isBlank()) return "Music/"
        return if (rawPath.endsWith(fileName)) {
            rawPath.removeSuffix(fileName).trimEnd('/').ifEmpty { "Music" }
        } else {
            rawPath.trimEnd('/').ifEmpty { "Music" }
        }
    }

    private fun resolveFormatLabel(ext: String, mimeType: String): String? {
        return when {
            ext == "flac" || mimeType.contains("flac", ignoreCase = true) -> "FLAC"
            ext == "wav" || mimeType.contains("wav", ignoreCase = true) -> "WAV"
            ext == "opus" || mimeType.contains("opus", ignoreCase = true) -> "OPUS"
            ext == "ogg" || mimeType.contains("ogg", ignoreCase = true) || mimeType.contains("vorbis", ignoreCase = true) -> "OGG"
            ext == "m4a" || mimeType.contains("mp4", ignoreCase = true) || mimeType.contains("m4a", ignoreCase = true) -> "M4A"
            ext == "aac" || mimeType.contains("aac", ignoreCase = true) -> "AAC"
            ext == "mp3" || mimeType.contains("mpeg", ignoreCase = true) -> "MP3"
            ext in supportedExtensions -> ext.uppercase(Locale.ROOT)
            else -> null
        }
    }
}
