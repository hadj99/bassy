package com.example.ui.screens

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private val AUDIO_EXTENSIONS = setOf(
    "mp3", "wav", "flac", "m4a", "aac", "ogg", "opus", "wma", "aif", "aiff", "mp4", "mka", "amr"
)

/**
 * Direct file browser: walk storage and play audio files straight from disk,
 * no MediaStore indexing required.
 */
@Composable
fun FilesScreen(
    historyPaths: List<String>,
    onEnterDir: (String) -> Unit,
    onUp: () -> Unit,
    onPlayFiles: (List<File>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val root = remember { Environment.getExternalStorageDirectory() }
    // History lives in the view model so the tab survives tab switches.
    val history = remember(historyPaths) { historyPaths.map { File(it) } }
    val dir = history.lastOrNull() ?: root

    var dirs by remember { mutableStateOf(listOf<File>()) }
    var files by remember { mutableStateOf(listOf<File>()) }
    var unreadable by remember { mutableStateOf(false) }

    LaunchedEffect(dir) {
        val listing = withContext(Dispatchers.IO) {
            val entries = dir.listFiles()
            if (entries == null) {
                null
            } else {
                val visible = entries.filter { !it.name.startsWith(".") }
                val (d, f) = visible.partition { it.isDirectory }
                d.sortedBy { it.name.lowercase(Locale.ROOT) } to
                    f.filter { it.extension.lowercase(Locale.ROOT) in AUDIO_EXTENSIONS }
                        .sortedBy { it.name.lowercase(Locale.ROOT) }
            }
        }
        if (listing == null) {
            unreadable = true
            dirs = emptyList()
            files = emptyList()
        } else {
            unreadable = false
            dirs = listing.first
            files = listing.second
        }
    }

    BackHandler(enabled = history.isNotEmpty()) {
        onUp()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Header: up-navigation + current path
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (history.isNotEmpty()) {
                IconButton(onClick = onUp) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Up one folder",
                        tint = TextSecondary
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "FILES",
                    style = MaterialTheme.typography.labelLarge,
                    color = StudioAmber
                )
                Text(
                    text = dir.path,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (unreadable) {
            Text(
                text = "Can't read this folder — storage permission may be missing.",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(dirs, key = { it.absolutePath }) { d ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEnterDir(d.absolutePath) }
                        .background(
                            ConsoleSurface, RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = StudioAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = d.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            items(files, key = { it.absolutePath }) { f ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val index = files.indexOf(f)
                            if (index >= 0) onPlayFiles(files, index)
                        }
                        .background(
                            ConsoleSurface, RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AudioFile,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = f.nameWithoutExtension,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = String.format(
                                Locale.ROOT, "%s · %.1f MB",
                                f.extension.uppercase(Locale.ROOT),
                                f.length() / 1048576.0
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }

            if (!unreadable && dirs.isEmpty() && files.isEmpty()) {
                item {
                    Text(
                        text = "No audio files in this folder.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}
