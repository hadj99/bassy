package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.AudioAlbumGroup
import com.example.data.AudioArtistGroup
import com.example.data.AudioFolderGroup
import com.example.data.AudioTrack
import com.example.data.PlaylistWithTracks
import com.example.ui.components.TrackArtworkThumb
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.AcousticCyan
import com.example.ui.theme.AcousticCyanDim
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ElevatedModule
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ModuleSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberDim
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.LibraryFilterTab

@Composable
fun LibraryScreen(
    tracks: List<AudioTrack>,
    folderGroups: List<AudioFolderGroup>,
    albumGroups: List<AudioAlbumGroup>,
    artistGroups: List<AudioArtistGroup>,
    playlists: List<PlaylistWithTracks>,
    currentTrack: AudioTrack?,
    searchQuery: String,
    selectedTab: LibraryFilterTab,
    selectedFolderPath: String?,
    selectedAlbumId: Long?,
    selectedArtist: String?,
    isScanning: Boolean,
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
    onRescan: () -> Unit,
    onOpenFiles: () -> Unit,
    onPickFolder: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectTab: (LibraryFilterTab) -> Unit,
    onOpenFolder: (String?) -> Unit,
    onOpenAlbum: (Long?) -> Unit,
    onOpenArtist: (String?) -> Unit,
    minDurationSec: Int,
    onMinDurationChange: (Int) -> Unit,
    onPlayTracks: (List<AudioTrack>, Int) -> Unit,
    onPlayNext: (AudioTrack) -> Unit,
    onAddToQueue: (AudioTrack) -> Unit,
    onAddTrackToPlaylist: (Long, AudioTrack) -> Unit,
    onCreatePlaylistAndAdd: (String, AudioTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    var trackForPlaylistDialog by remember { mutableStateOf<AudioTrack?>(null) }

    val insideDrillDown = selectedFolderPath != null || selectedAlbumId != null || selectedArtist != null
    BackHandler(enabled = insideDrillDown) {
        onOpenFolder(null)
        onOpenAlbum(null)
        onOpenArtist(null)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // Header + Quick Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Local Library",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = onOpenFiles,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("open_audio_files_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AudioFile,
                        contentDescription = stringResource(R.string.action_open_file),
                        tint = AcousticCyan
                    )
                }
                IconButton(
                    onClick = onPickFolder,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("pick_audio_folder_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CreateNewFolder,
                        contentDescription = stringResource(R.string.action_pick_folder),
                        tint = StudioAmber
                    )
                }
                IconButton(
                    onClick = onRescan,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("rescan_library_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Rescan library",
                        tint = TextPrimary
                    )
                }
            }
        }

        if (isScanning) {
            LinearProgressIndicator(
                color = StudioAmber,
                trackColor = ElevatedModule,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            )
        }

        // Search Field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = {
                Text(
                    text = stringResource(R.string.library_search_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear search", tint = TextSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = ConsoleSurface,
                unfocusedContainerColor = ConsoleSurface,
                focusedBorderColor = StudioAmber,
                unfocusedBorderColor = HairlineBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("library_search_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Filter Chips Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LibraryFilterTab.entries.forEach { tab ->
                val active = selectedTab == tab
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) StudioAmberDim else ConsoleSurface)
                        .border(
                            width = 1.dp,
                            color = if (active) StudioAmber else HairlineBorder,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("library_tab_${tab.name.lowercase()}")
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) StudioAmber else TextSecondary
                    )
                }
            }

            // Hide tracks by length (0 = show everything)
            val lengthOptions = listOf(
                0 to "All lengths",
                15 to "\u2265 15 sec",
                30 to "\u2265 30 sec",
                60 to "\u2265 1 min",
                120 to "\u2265 2 min",
                300 to "\u2265 5 min"
            )
            val lengthLabel = lengthOptions.firstOrNull { it.first == minDurationSec }?.second
                ?: if (minDurationSec > 0) "\u2265 ${minDurationSec}s" else "All lengths"
            var lengthMenuOpen by remember { mutableStateOf(false) }
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (minDurationSec > 0) AcousticCyanDim else ConsoleSurface)
                        .border(
                            width = 1.dp,
                            color = if (minDurationSec > 0) AcousticCyan else HairlineBorder,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { lengthMenuOpen = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("length_filter_button"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = "Filter by song length",
                        tint = if (minDurationSec > 0) AcousticCyan else TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = lengthLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (minDurationSec > 0) AcousticCyan else TextSecondary
                    )
                }
                DropdownMenu(
                    expanded = lengthMenuOpen,
                    onDismissRequest = { lengthMenuOpen = false }
                ) {
                    lengthOptions.forEach { (sec, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = label,
                                    color = if (sec == minDurationSec) StudioAmber else TextPrimary
                                )
                            },
                            onClick = {
                                onMinDurationChange(sec)
                                lengthMenuOpen = false
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (!hasAudioPermission && tracks.isEmpty()) {
            PermissionPromptCard(
                onRequestPermission = onRequestPermission,
                onOpenFiles = onOpenFiles,
                onPickFolder = onPickFolder
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Content List
        when {
            selectedFolderPath != null -> {
                val folder = folderGroups.firstOrNull { it.folderPath == selectedFolderPath }
                val groupTracks = folder?.tracks.orEmpty()
                DrillDownHeader(
                    title = folder?.folderName ?: selectedFolderPath,
                    subtitle = "${groupTracks.size} tracks",
                    onBack = { onOpenFolder(null) },
                    onPlayAll = { if (groupTracks.isNotEmpty()) onPlayTracks(groupTracks, 0) }
                )
                TrackLazyList(
                    tracks = groupTracks,
                    currentTrack = currentTrack,
                    onPlayIndex = { idx -> onPlayTracks(groupTracks, idx) },
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onAddToPlaylist = { trackForPlaylistDialog = it }
                )
            }

            selectedAlbumId != null -> {
                val album = albumGroups.firstOrNull { it.albumId == selectedAlbumId }
                val groupTracks = album?.tracks.orEmpty()
                DrillDownHeader(
                    title = album?.albumName ?: "Album",
                    subtitle = "${album?.artistName ?: ""} • ${groupTracks.size} tracks",
                    onBack = { onOpenAlbum(null) },
                    onPlayAll = { if (groupTracks.isNotEmpty()) onPlayTracks(groupTracks, 0) }
                )
                TrackLazyList(
                    tracks = groupTracks,
                    currentTrack = currentTrack,
                    onPlayIndex = { idx -> onPlayTracks(groupTracks, idx) },
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onAddToPlaylist = { trackForPlaylistDialog = it }
                )
            }

            selectedArtist != null -> {
                val artist = artistGroups.firstOrNull { it.artistName == selectedArtist }
                val groupTracks = artist?.tracks.orEmpty()
                DrillDownHeader(
                    title = artist?.artistName ?: selectedArtist,
                    subtitle = "${groupTracks.size} tracks",
                    onBack = { onOpenArtist(null) },
                    onPlayAll = { if (groupTracks.isNotEmpty()) onPlayTracks(groupTracks, 0) }
                )
                TrackLazyList(
                    tracks = groupTracks,
                    currentTrack = currentTrack,
                    onPlayIndex = { idx -> onPlayTracks(groupTracks, idx) },
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onAddToPlaylist = { trackForPlaylistDialog = it }
                )
            }

            selectedTab == LibraryFilterTab.TRACKS -> {
                if (tracks.isEmpty()) {
                    EmptyLibraryPlaceholder(
                        hasPermission = hasAudioPermission,
                        onOpenFiles = onOpenFiles,
                        onPickFolder = onPickFolder
                    )
                } else {
                    TrackLazyList(
                        tracks = tracks,
                        currentTrack = currentTrack,
                        onPlayIndex = { idx -> onPlayTracks(tracks, idx) },
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        onAddToPlaylist = { trackForPlaylistDialog = it }
                    )
                }
            }

            selectedTab == LibraryFilterTab.FOLDERS -> {
                if (folderGroups.isEmpty()) {
                    EmptyLibraryPlaceholder(hasAudioPermission, onOpenFiles, onPickFolder)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(folderGroups, key = { it.folderPath }) { folder ->
                            GroupRowCard(
                                title = folder.folderName,
                                subtitle = "${folder.tracks.size} files • ${folder.folderPath}",
                                icon = {
                                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = StudioAmber)
                                },
                                onClick = { onOpenFolder(folder.folderPath) }
                            )
                        }
                    }
                }
            }

            selectedTab == LibraryFilterTab.ALBUMS -> {
                if (albumGroups.isEmpty()) {
                    EmptyLibraryPlaceholder(hasAudioPermission, onOpenFiles, onPickFolder)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(albumGroups, key = { "${it.albumId}_${it.albumName}" }) { album ->
                            GroupRowCard(
                                title = album.albumName,
                                subtitle = "${album.artistName} • ${album.tracks.size} tracks",
                                icon = {
                                    Icon(Icons.Rounded.Album, contentDescription = null, tint = AcousticCyan)
                                },
                                onClick = { onOpenAlbum(album.albumId) }
                            )
                        }
                    }
                }
            }

            selectedTab == LibraryFilterTab.ARTISTS -> {
                if (artistGroups.isEmpty()) {
                    EmptyLibraryPlaceholder(hasAudioPermission, onOpenFiles, onPickFolder)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(artistGroups, key = { it.artistName }) { artist ->
                            GroupRowCard(
                                title = artist.artistName,
                                subtitle = "${artist.tracks.size} tracks",
                                icon = {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = StudioAmber)
                                },
                                onClick = { onOpenArtist(artist.artistName) }
                            )
                        }
                    }
                }
            }
        }
    }

    trackForPlaylistDialog?.let { selectedTrack ->
        AddToPlaylistDialog(
            track = selectedTrack,
            playlists = playlists,
            onDismiss = { trackForPlaylistDialog = null },
            onSelectPlaylist = { playlistId ->
                onAddTrackToPlaylist(playlistId, selectedTrack)
                trackForPlaylistDialog = null
            },
            onCreateAndAdd = { newName ->
                onCreatePlaylistAndAdd(newName, selectedTrack)
                trackForPlaylistDialog = null
            }
        )
    }
}

@Composable
private fun TrackLazyList(
    tracks: List<AudioTrack>,
    currentTrack: AudioTrack?,
    onPlayIndex: (Int) -> Unit,
    onPlayNext: (AudioTrack) -> Unit,
    onAddToQueue: (AudioTrack) -> Unit,
    onAddToPlaylist: (AudioTrack) -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        itemsIndexed(tracks, key = { idx, item -> "${item.id}_${item.contentUri}_$idx" }) { index, track ->
            val isActive = currentTrack?.contentUri == track.contentUri
            TrackListRow(
                track = track,
                isActive = isActive,
                onClick = { onPlayIndex(index) },
                onPlayNext = { onPlayNext(track) },
                onAddToQueue = { onAddToQueue(track) },
                onAddToPlaylist = { onAddToPlaylist(track) }
            )
        }
    }
}

@Composable
private fun TrackListRow(
    track: AudioTrack,
    isActive: Boolean,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isActive) StudioAmberDim.copy(alpha = 0.45f) else ConsoleSurface)
            .border(
                width = 1.dp,
                color = if (isActive) StudioAmber else HairlineBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TrackArtworkThumb(track = track, sizeDp = 46)
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isActive) StudioAmber else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${track.artist} • ${track.album}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(ModuleSurface)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = track.formatLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = AcousticCyan
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formatDurationMs(track.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track options",
                    tint = TextSecondary
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Play Now") },
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                    onClick = {
                        menuExpanded = false
                        onClick()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Play Next") },
                    leadingIcon = { Icon(Icons.Rounded.QueueMusic, null) },
                    onClick = {
                        menuExpanded = false
                        onPlayNext()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Add to Queue") },
                    leadingIcon = { Icon(Icons.Rounded.QueueMusic, null) },
                    onClick = {
                        menuExpanded = false
                        onAddToQueue()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Add to Playlist") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                    onClick = {
                        menuExpanded = false
                        onAddToPlaylist()
                    }
                )
            }
        }
    }
}

@Composable
private fun GroupRowCard(
    title: String,
    subtitle: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ModuleSurface),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DrillDownHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    onPlayAll: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(ModuleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = TextPrimary
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
        Button(
            onClick = onPlayAll,
            colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = ObsidianBg)
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Play All", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun PermissionPromptCard(
    onRequestPermission: () -> Unit,
    onOpenFiles: () -> Unit,
    onPickFolder: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ConsoleSurface)
            .border(1.dp, StudioAmber.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(R.string.permission_audio_title),
            style = MaterialTheme.typography.titleMedium,
            color = StudioAmber
        )
        Text(
            text = stringResource(R.string.permission_audio_body),
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = ObsidianBg),
                modifier = Modifier.testTag("grant_audio_permission_button")
            ) {
                Text(stringResource(R.string.action_grant_permission), style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(onClick = onPickFolder) {
                Text(stringResource(R.string.action_pick_folder), color = TextPrimary)
            }
            OutlinedButton(onClick = onOpenFiles) {
                Text(stringResource(R.string.action_open_file), color = AcousticCyan)
            }
        }
    }
}

@Composable
private fun EmptyLibraryPlaceholder(
    hasPermission: Boolean,
    onOpenFiles: () -> Unit,
    onPickFolder: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(48.dp)
        )
        Text(
            text = stringResource(R.string.empty_library_title),
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
        )
        Text(
            text = if (hasPermission) {
                "No MP3, FLAC, WAV, OGG, M4A, AAC, or OPUS files found yet. Pick a folder or open an audio file."
            } else {
                stringResource(R.string.empty_library_subtitle)
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onPickFolder) {
                Text(stringResource(R.string.action_pick_folder), color = StudioAmber)
            }
            OutlinedButton(onClick = onOpenFiles) {
                Text(stringResource(R.string.action_open_file), color = AcousticCyan)
            }
        }
    }
}

@Composable
private fun AddToPlaylistDialog(
    track: AudioTrack,
    playlists: List<PlaylistWithTracks>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (Long) -> Unit,
    onCreateAndAdd: (String) -> Unit
) {
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ConsoleSurface,
        title = {
            Text("Add to Playlist", color = TextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioAmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                playlists.forEach { pw ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(ModuleSurface)
                            .clickable { onSelectPlaylist(pw.playlist.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(pw.playlist.name, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Text("${pw.tracks.size} tracks", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                    }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Or new playlist name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreateAndAdd(newName.ifBlank { "Studio Mix" }) },
                enabled = newName.isNotBlank() || playlists.isEmpty()
            ) {
                Text("Create & Add", color = StudioAmber)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
