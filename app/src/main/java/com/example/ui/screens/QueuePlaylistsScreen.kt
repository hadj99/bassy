package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PlaylistFilter
import com.example.data.PlaylistWithTracks
import com.example.ui.components.TrackArtworkThumb
import java.util.Locale
import com.example.ui.theme.AcousticCyan
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ElevatedModule
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.LimiterCoral
import com.example.ui.theme.ModuleSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberDim
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.PlaybackUiState

@Composable
fun QueuePlaylistsScreen(
    playbackState: PlaybackUiState,
    playlists: List<PlaylistWithTracks>,
    onJumpToQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onPlayPlaylist: (PlaylistWithTracks) -> Unit,
    onRemoveTrackFromPlaylist: (Long) -> Unit,
    playlistFilter: PlaylistFilter = PlaylistFilter(),
    onTogglePlaylistFilter: (Boolean) -> Unit = {},
    onPlaylistFilterSeconds: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Queue, 1 = Playlists
    var showCreateDialog by remember { mutableStateOf(false) }
    var showFilterDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (selectedSection == 0) "Play Queue" else "Local Playlists",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
            if (selectedSection == 0 && playbackState.queue.isNotEmpty()) {
                IconButton(
                    onClick = onClearQueue,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("clear_queue_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = "Clear queue",
                        tint = LimiterCoral
                    )
                }
            } else if (selectedSection == 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = { showFilterDialog = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("playlist_filter_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Playlist cleanup options",
                            tint = if (playlistFilter.enabled) AcousticCyan else TextSecondary
                        )
                    }
                    Button(
                        onClick = { showCreateDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = ObsidianBg),
                        modifier = Modifier.testTag("new_playlist_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        if (selectedSection == 1 && playlistFilter.enabled) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Cleanup on: skipping tracks shorter than " +
                    String.format(Locale.US, "%d:%02d", playlistFilter.minSeconds / 60, playlistFilter.minSeconds % 60),
                style = MaterialTheme.typography.labelSmall,
                color = AcousticCyan
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Segmented Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ConsoleSurface)
                .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Active Queue (${playbackState.queue.size})", "Playlists (${playlists.size})").forEachIndexed { idx, label ->
                val active = selectedSection == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (active) StudioAmberDim else ConsoleSurface)
                        .border(
                            width = 1.dp,
                            color = if (active) StudioAmber else ConsoleSurface,
                            shape = RoundedCornerShape(9.dp)
                        )
                        .clickable { selectedSection = idx }
                        .padding(vertical = 10.dp)
                        .testTag("queue_segment_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) StudioAmber else TextSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (selectedSection == 0) {
            if (playbackState.queue.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = stringResource(R.string.empty_queue_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.empty_queue_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    itemsIndexed(
                        playbackState.queue,
                        key = { idx, item -> "${item.id}_${item.contentUri}_$idx" }
                    ) { index, track ->
                        val isCurrent = index == playbackState.currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isCurrent) StudioAmberDim.copy(alpha = 0.45f) else ConsoleSurface)
                                .border(
                                    width = 1.dp,
                                    color = if (isCurrent) StudioAmber else HairlineBorder,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { onJumpToQueueIndex(index) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtworkThumb(track = track, sizeDp = 42)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrent) StudioAmber else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${track.artist} • ${track.formatLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (index > 0) {
                                IconButton(
                                    onClick = { onMoveQueueItem(index, index - 1) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = "Move up",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (index < playbackState.queue.lastIndex) {
                                IconButton(
                                    onClick = { onMoveQueueItem(index, index + 1) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDownward,
                                        contentDescription = "Move down",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onRemoveFromQueue(index) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove from queue",
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            if (playlists.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "No Local Playlists Yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Create a playlist or add tracks from the Library menu.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(playlists, key = { it.playlist.id }) { pw ->
                        PlaylistCard(
                            playlistWithTracks = pw,
                            playlistFilter = playlistFilter,
                            onPlay = { onPlayPlaylist(pw) },
                            onDeletePlaylist = { onDeletePlaylist(pw.playlist.id) },
                            onRemoveTrack = onRemoveTrackFromPlaylist
                        )
                    }
                }
            }
        }
    }

    if (showFilterDialog) {
        AlertDialog(
            onDismissRequest = { showFilterDialog = false },
            containerColor = ConsoleSurface,
            title = { Text("Playlist Cleanup", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Optionally remove audio below a customizable length from playlists (short intros, voice notes, chimes).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Skip short tracks", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = playlistFilter.enabled,
                            onCheckedChange = onTogglePlaylistFilter,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = AcousticCyan,
                                checkedThumbColor = ObsidianBg
                            ),
                            modifier = Modifier.testTag("playlist_filter_switch")
                        )
                    }
                    if (playlistFilter.enabled) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Shorter than", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "%d:%02d",
                                        playlistFilter.minSeconds / 60,
                                        playlistFilter.minSeconds % 60
                                    ),
                                    color = AcousticCyan,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            Slider(
                                value = playlistFilter.minSeconds.toFloat(),
                                onValueChange = { onPlaylistFilterSeconds(it.toInt().coerceIn(1, 600)) },
                                valueRange = 1f..600f,
                                steps = 58,
                                colors = SliderDefaults.colors(
                                    thumbColor = AcousticCyan,
                                    activeTrackColor = AcousticCyan,
                                    inactiveTrackColor = ElevatedModule
                                ),
                                modifier = Modifier.testTag("playlist_filter_seconds_slider")
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFilterDialog = false }) {
                    Text("Done", color = StudioAmber)
                }
            }
        )
    }

    if (showCreateDialog) {
        var nameInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = ConsoleSurface,
            title = { Text("Create Local Playlist", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Playlist Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCreatePlaylist(nameInput.ifBlank { "Studio Mix" })
                        showCreateDialog = false
                    }
                ) {
                    Text("Create", color = StudioAmber)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun PlaylistCard(
    playlistWithTracks: PlaylistWithTracks,
    playlistFilter: PlaylistFilter,
    onPlay: () -> Unit,
    onDeletePlaylist: () -> Unit,
    onRemoveTrack: (Long) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    val allTracks = playlistWithTracks.tracks.sortedBy { it.positionOrder }
    val visibleTracks = if (playlistFilter.enabled) {
        val minMs = playlistFilter.minSeconds * 1000L
        allTracks.filter { it.durationMs >= minMs }
    } else {
        allTracks
    }
    val hiddenCount = allTracks.size - visibleTracks.size

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .clickable { expanded = !expanded }
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlistWithTracks.playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = if (hiddenCount > 0) {
                        "${visibleTracks.size} tracks • $hiddenCount short hidden"
                    } else {
                        "${visibleTracks.size} tracks"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = AcousticCyan
                )
            }
            IconButton(
                onClick = onPlay,
                enabled = visibleTracks.isNotEmpty(),
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play playlist",
                    tint = if (visibleTracks.isNotEmpty()) StudioAmber else TextMuted
                )
            }
            IconButton(
                onClick = onDeletePlaylist,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete playlist",
                    tint = LimiterCoral
                )
            }
        }

        if (expanded && visibleTracks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                visibleTracks.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ModuleSurface)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${entry.artist} • ${entry.formatLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1
                            )
                        }
                        IconButton(
                            onClick = { onRemoveTrack(entry.rowId) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove track from playlist",
                                tint = TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
