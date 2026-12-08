package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.MiniPlayerBar
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.QueuePlaylistsScreen
import com.example.ui.screens.StudioConsoleScreen
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberDim
import com.example.ui.theme.StudioRoomDspTheme
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.viewmodel.MainViewModel

const val ROUTE_CONSOLE = "console"
const val ROUTE_LIBRARY = "library"
const val ROUTE_QUEUE = "queue"
const val ROUTE_FILES = "files"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StudioRoomDspTheme {
                StudioRoomMainHost()
            }
        }
    }
}

@Composable
private fun StudioRoomMainHost(
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_CONSOLE

    val dspParams by viewModel.dspParams.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val outputRoute by viewModel.outputRoute.collectAsStateWithLifecycle()

    val tracks by viewModel.filteredTracks.collectAsStateWithLifecycle()
    val folderGroups by viewModel.folderGroups.collectAsStateWithLifecycle()
    val albumGroups by viewModel.albumGroups.collectAsStateWithLifecycle()
    val artistGroups by viewModel.artistGroups.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val libraryTab by viewModel.libraryTab.collectAsStateWithLifecycle()
    val selectedFolderPath by viewModel.selectedFolderPath.collectAsStateWithLifecycle()
    val selectedAlbumId by viewModel.selectedAlbumId.collectAsStateWithLifecycle()
    val selectedArtist by viewModel.selectedArtist.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val hasAudioPermission by viewModel.hasAudioPermission.collectAsStateWithLifecycle()
    val userPresets by viewModel.userPresets.collectAsStateWithLifecycle()
    val abLoop by viewModel.abLoop.collectAsStateWithLifecycle()
    val minDurationSec by viewModel.minDurationSec.collectAsStateWithLifecycle()
    val appTheme by viewModel.theme.collectAsStateWithLifecycle()
    val duckDepth by viewModel.duckDepth.collectAsStateWithLifecycle()
    val lightReverbOn by viewModel.lightReverbOn.collectAsStateWithLifecycle()
    val voiceCmdOn by viewModel.voiceCmdOn.collectAsStateWithLifecycle()
    val voiceCmdEnrolled by viewModel.voiceCmdEnrolled.collectAsStateWithLifecycle()
    val enrollment by viewModel.enrollment.collectAsStateWithLifecycle()
    val filesHistory by viewModel.filesHistory.collectAsStateWithLifecycle()
    val headTrackOn by viewModel.headTrackOn.collectAsStateWithLifecycle()
    val autoDuckOn by viewModel.autoDuckOn.collectAsStateWithLifecycle()

    val requiredAudioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val audioGranted = results[requiredAudioPermission]
            ?: (ContextCompat.checkSelfPermission(context, requiredAudioPermission) == PackageManager.PERMISSION_GRANTED)
        viewModel.setAudioPermissionState(audioGranted)
    }

    val openFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            viewModel.importPickedFiles(uris, playImmediately = true)
        }
    }

    val pickFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.importPickedFolder(treeUri)
        }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            requiredAudioPermission
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.setAudioPermissionState(granted)
        if (!granted) {
            val permsToAsk = buildList {
                add(requiredAudioPermission)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            permissionLauncher.launch(permsToAsk)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onUiResumed(true)
                Lifecycle.Event.ON_PAUSE -> viewModel.onUiResumed(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val requestAudioPermissions: () -> Unit = {
        val permsToAsk = buildList {
            add(requiredAudioPermission)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionLauncher.launch(permsToAsk)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.RECORD_AUDIO] == true) {
            viewModel.setAutoDuck(true)
        }
    }

    val enrollPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.RECORD_AUDIO] == true) {
            viewModel.beginVoiceEnrollment()
        }
    }

    val onToggleVoiceCmd: () -> Unit = {
        if (voiceCmdEnrolled) {
            viewModel.setVoiceCmd(!voiceCmdOn)
        } else if (!voiceCmdOn) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.beginVoiceEnrollment()
            } else {
                enrollPermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            }
        }
    }

    val onToggleAutoDuck: () -> Unit = {
        if (!autoDuckOn) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.setAutoDuck(true)
            } else {
                micPermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            }
        } else {
            viewModel.setAutoDuck(false)
        }
    }

    // Head-tracked stereo: feed gyroscope yaw into the view model.
    val sensorManager = remember {
        context.getSystemService(android.content.Context.SENSOR_SERVICE) as SensorManager
    }
    DisposableEffect(headTrackOn) {
        var listener: SensorEventListener? = null
        if (headTrackOn) {
            val l = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val rot = FloatArray(9)
                    SensorManager.getRotationMatrixFromVector(rot, event.values)
                    val orient = FloatArray(3)
                    SensorManager.getOrientation(rot, orient)
                    viewModel.onHeadYaw(orient[2])
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            if (sensor != null) {
                sensorManager.registerListener(l, sensor, SensorManager.SENSOR_DELAY_GAME)
                listener = l
            }
        }
        onDispose { listener?.let { sensorManager.unregisterListener(it) } }
    }

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navItems = listOf(
        Triple(ROUTE_CONSOLE, stringResource(R.string.nav_console), Pair(Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq)),
        Triple(ROUTE_LIBRARY, stringResource(R.string.nav_library), Pair(Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic)),
        Triple(ROUTE_QUEUE, stringResource(R.string.nav_queue), Pair(Icons.Rounded.QueueMusic, Icons.Outlined.QueueMusic)),
        Triple(ROUTE_FILES, stringResource(R.string.nav_files), Pair(Icons.Rounded.Folder, Icons.Outlined.Folder))
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    Column {
                        if (currentRoute != ROUTE_CONSOLE && playbackState.currentTrack != null) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onNext = viewModel::seekNext,
                                onOpenConsole = { navigateToTab(ROUTE_CONSOLE) }
                            )
                        }
                        NavigationBar(containerColor = ConsoleSurface) {
                            navItems.forEach { (route, label, icons) ->
                                val selected = currentRoute == route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) icons.first else icons.second,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = StudioAmber,
                                        selectedTextColor = StudioAmber,
                                        indicatorColor = StudioAmberDim,
                                        unselectedIconColor = TextMuted,
                                        unselectedTextColor = TextMuted
                                    )
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = ConsoleSurface) {
                        navItems.forEach { (route, label, icons) ->
                            val selected = currentRoute == route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = StudioAmber,
                                    selectedTextColor = StudioAmber,
                                    indicatorColor = StudioAmberDim,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextPrimary
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_CONSOLE
                    ) {
                        composable(ROUTE_CONSOLE) {
                            StudioConsoleScreen(
                                dspParams = dspParams,
                                telemetry = telemetry,
                                playbackState = playbackState,
                                outputRoute = outputRoute,
                                onSelectPreset = viewModel::selectPreset,
                                onToggleBypassAB = viewModel::toggleBypassAB,
                                onCrossfeedChange = viewModel::updateCrossfeed,
                                onRoomSpaceChange = viewModel::updateRoomSpace,
                                onReverbAmountChange = viewModel::updateReverbAmount,
                                onReverbDecayChange = viewModel::updateReverbDecay,
                                onStereoWidthChange = viewModel::updateStereoWidth,
                                onSubBassChange = viewModel::updateSubBass,
                                onPresenceChange = viewModel::updatePresence,
                                onEqBandChange = viewModel::updateEqBand,
                                onResetEq = viewModel::resetEq,
                                onSpeedChange = viewModel::updateSpeed,
                                onPitchChange = viewModel::updatePitchSemitones,
                                onToggleLinkPitchSpeed = viewModel::toggleLinkPitchAndSpeed,
                                onResetSpeedPitch = viewModel::resetSpeedAndPitch,
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onSeekTo = viewModel::seekTo,
                                onNext = viewModel::seekNext,
                                onPrevious = viewModel::seekPrevious,
                                onToggleShuffle = viewModel::toggleShuffle,
                                onCycleRepeat = viewModel::cycleRepeatMode,
                                onOpenLibrary = { navigateToTab(ROUTE_LIBRARY) },
                                userPresets = userPresets,
                                onSavePreset = viewModel::saveUserPreset,
                                onLoadPreset = viewModel::loadUserPreset,
                                onDeletePreset = viewModel::deleteUserPreset,
                                abLoop = abLoop,
                                onSetLoopA = viewModel::setLoopPointA,
                                onSetLoopB = viewModel::setLoopPointB,
                                onToggleAbLoop = viewModel::toggleAbLoop,
                                onClearAbLoop = viewModel::clearAbLoop,
                                theme = appTheme,
                                onSetTheme = viewModel::setTheme,
                                headTrackOn = headTrackOn,
                                onToggleHeadTrack = viewModel::toggleHeadTrack,
                                onRecenterHead = viewModel::recenterHeadTrack,
                                autoDuckOn = autoDuckOn,
                                onToggleAutoDuck = onToggleAutoDuck,
                                duckDepth = duckDepth,
                                onDuckDepthChange = viewModel::setDuckDepth,
                                lightReverbOn = lightReverbOn,
                                onToggleLightReverb = viewModel::toggleLightReverb,
                                voiceCmdOn = voiceCmdOn,
                                voiceCmdEnrolled = voiceCmdEnrolled,
                                enrollment = enrollment,
                                onToggleVoiceCmd = onToggleVoiceCmd,
                                onRecordVoiceTake = viewModel::recordVoiceTake,
                                onCancelEnrollment = viewModel::cancelVoiceEnrollment,
                                onRetrainVoice = { viewModel.beginVoiceEnrollment() }
                            )
                        }

                        composable(ROUTE_LIBRARY) {
                            LibraryScreen(
                                tracks = tracks,
                                folderGroups = folderGroups,
                                albumGroups = albumGroups,
                                artistGroups = artistGroups,
                                playlists = playlists,
                                currentTrack = playbackState.currentTrack,
                                searchQuery = searchQuery,
                                selectedTab = libraryTab,
                                selectedFolderPath = selectedFolderPath,
                                selectedAlbumId = selectedAlbumId,
                                selectedArtist = selectedArtist,
                                isScanning = isScanning,
                                hasAudioPermission = hasAudioPermission,
                                onRequestPermission = requestAudioPermissions,
                                onRescan = viewModel::scanDeviceAudio,
                                onOpenFiles = { openFilesLauncher.launch(arrayOf("audio/*")) },
                                onPickFolder = { pickFolderLauncher.launch(null) },
                                onSearchChange = viewModel::updateSearchQuery,
                                onSelectTab = viewModel::selectLibraryTab,
                                onOpenFolder = viewModel::openFolder,
                                onOpenAlbum = viewModel::openAlbum,
                                onOpenArtist = viewModel::openArtist,
                                minDurationSec = minDurationSec,
                                onMinDurationChange = viewModel::setMinDurationFilter,
                                onPlayTracks = { list, idx ->
                                    viewModel.playTracks(list, idx)
                                },
                                onPlayNext = viewModel::playNext,
                                onAddToQueue = viewModel::addToQueue,
                                onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                                onCreatePlaylistAndAdd = viewModel::createPlaylistAndAddTrack
                            )
                        }

                        composable(ROUTE_FILES) {
                            FilesScreen(
                                historyPaths = filesHistory,
                                onEnterDir = viewModel::filesEnterDir,
                                onUp = viewModel::filesUp,
                                onPlayFiles = viewModel::playFiles
                            )
                        }

                        composable(ROUTE_QUEUE) {
                            QueuePlaylistsScreen(
                                playbackState = playbackState,
                                playlists = playlists,
                                onJumpToQueueIndex = viewModel::jumpToQueueIndex,
                                onMoveQueueItem = viewModel::moveQueueItem,
                                onRemoveFromQueue = viewModel::removeFromQueue,
                                onClearQueue = viewModel::clearQueue,
                                onCreatePlaylist = viewModel::createPlaylist,
                                onDeletePlaylist = viewModel::deletePlaylist,
                                onPlayPlaylist = viewModel::playPlaylist,
                                onRemoveTrackFromPlaylist = viewModel::removeTrackFromPlaylist
                            )
                        }
                    }
                }
            }
        }
    }
}
