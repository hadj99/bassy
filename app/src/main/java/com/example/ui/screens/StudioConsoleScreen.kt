package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.dsp.DspParams
import com.example.dsp.DspTelemetry
import com.example.dsp.EqBandConfig
import com.example.dsp.LoopState
import com.example.dsp.StudioPreset
import com.example.dsp.TrackAnalysis
import com.example.dsp.UserPreset
import com.example.playback.OutputRouteInfo
import com.example.ui.components.ActiveTrackTransportCard
import com.example.ui.components.SpectrumAnalyzerCard
import com.example.ui.components.StatusTelemetryStrip
import com.example.ui.components.VectorscopePhaseCard
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.AcousticCyan
import com.example.ui.theme.AcousticCyanDim
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ElevatedModule
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.LimiterCoral
import com.example.ui.theme.ModuleSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberDim
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.PlaybackUiState
import java.util.Locale
import kotlin.math.abs

@Composable
fun StudioConsoleScreen(
    dspParams: DspParams,
    telemetry: DspTelemetry,
    playbackState: PlaybackUiState,
    outputRoute: OutputRouteInfo,
    onSelectPreset: (StudioPreset) -> Unit,
    onToggleBypassAB: () -> Unit,
    onCrossfeedChange: (Float) -> Unit,
    onRoomSpaceChange: (Float) -> Unit,
    onReverbAmountChange: (Float) -> Unit,
    onReverbDecayChange: (Float) -> Unit,
    onStereoWidthChange: (Float) -> Unit,
    onSubBassChange: (Float) -> Unit,
    onPresenceChange: (Float) -> Unit,
    onEqBandChange: (Int, Float) -> Unit,
    onResetEq: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onToggleLinkPitchSpeed: () -> Unit,
    onResetSpeedPitch: () -> Unit,
    onDriveChange: (Float) -> Unit,
    onBitCrushChange: (Float) -> Unit,
    onTremoloDepthChange: (Float) -> Unit,
    onTremoloRateChange: (Float) -> Unit,
    onPhaserChange: (Float) -> Unit,
    onFlangerChange: (Float) -> Unit,
    onChorusChange: (Float) -> Unit,
    loopState: LoopState,
    onSetLoopPoint: (Char) -> Unit,
    onClearLoopPoint: (Char) -> Unit,
    onClearAllLoops: () -> Unit,
    onToggleLoopCycling: () -> Unit,
    userPresets: List<UserPreset>,
    onSavePreset: (String) -> Unit,
    onApplyPreset: (UserPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    currentAnalysis: TrackAnalysis?,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedRackTab by remember { mutableIntStateOf(0) } // 0=Room, 1=EQ, 2=Speed, 3=FX, 4=Loops

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        val isWide = maxWidth >= 720.dp

        if (isWide) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                ConsoleHeaderBar(
                    isBypassed = dspParams.isBypassed,
                    onToggleBypassAB = onToggleBypassAB
                )
                Spacer(modifier = Modifier.height(10.dp))
                StatusTelemetryStrip(
                    currentTrack = playbackState.currentTrack,
                    telemetry = telemetry,
                    outputRoute = outputRoute,
                    analysis = currentAnalysis
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SpectrumAnalyzerCard(
                            telemetry = telemetry,
                            isBypassed = dspParams.isBypassed
                        )
                        VectorscopePhaseCard(
                            telemetry = telemetry,
                            isBypassed = dspParams.isBypassed
                        )
                        ActiveTrackTransportCard(
                            playbackState = playbackState,
                            loopState = loopState,
                            analysis = currentAnalysis,
                            onTogglePlayPause = onTogglePlayPause,
                            onSeekTo = onSeekTo,
                            onNext = onNext,
                            onPrevious = onPrevious,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            onBrowseLibrary = onOpenLibrary
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PresetSelectorSection(
                            selectedPreset = dspParams.preset,
                            isBypassed = dspParams.isBypassed,
                            onSelectPreset = onSelectPreset,
                            userPresets = userPresets,
                            onSavePreset = onSavePreset,
                            onApplyPreset = onApplyPreset,
                            onDeletePreset = onDeletePreset
                        )
                        ConsoleRackTabs(
                            selectedTab = selectedRackTab,
                            dspParams = dspParams,
                            loopState = loopState,
                            onSelectTab = { selectedRackTab = it }
                        )
                        ActiveRackModule(
                            selectedTab = selectedRackTab,
                            dspParams = dspParams,
                            loopState = loopState,
                            currentPositionMs = playbackState.currentPositionMs,
                            durationMs = playbackState.durationMs,
                            onCrossfeedChange = onCrossfeedChange,
                            onRoomSpaceChange = onRoomSpaceChange,
                            onReverbAmountChange = onReverbAmountChange,
                            onReverbDecayChange = onReverbDecayChange,
                            onStereoWidthChange = onStereoWidthChange,
                            onSubBassChange = onSubBassChange,
                            onPresenceChange = onPresenceChange,
                            onEqBandChange = onEqBandChange,
                            onResetEq = onResetEq,
                            onSpeedChange = onSpeedChange,
                            onPitchChange = onPitchChange,
                            onToggleLinkPitchSpeed = onToggleLinkPitchSpeed,
                            onResetSpeedPitch = onResetSpeedPitch,
                            onDriveChange = onDriveChange,
                            onBitCrushChange = onBitCrushChange,
                            onTremoloDepthChange = onTremoloDepthChange,
                            onTremoloRateChange = onTremoloRateChange,
                            onPhaserChange = onPhaserChange,
                            onFlangerChange = onFlangerChange,
                            onChorusChange = onChorusChange,
                            onSetLoopPoint = onSetLoopPoint,
                            onClearLoopPoint = onClearLoopPoint,
                            onClearAllLoops = onClearAllLoops,
                            onToggleLoopCycling = onToggleLoopCycling
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ConsoleHeaderBar(
                    isBypassed = dspParams.isBypassed,
                    onToggleBypassAB = onToggleBypassAB
                )
                StatusTelemetryStrip(
                    currentTrack = playbackState.currentTrack,
                    telemetry = telemetry,
                    outputRoute = outputRoute,
                    analysis = currentAnalysis
                )
                ActiveTrackTransportCard(
                    playbackState = playbackState,
                    loopState = loopState,
                    analysis = currentAnalysis,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekTo = onSeekTo,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onBrowseLibrary = onOpenLibrary
                )
                SpectrumAnalyzerCard(
                    telemetry = telemetry,
                    isBypassed = dspParams.isBypassed
                )
                VectorscopePhaseCard(
                    telemetry = telemetry,
                    isBypassed = dspParams.isBypassed
                )
                PresetSelectorSection(
                    selectedPreset = dspParams.preset,
                    isBypassed = dspParams.isBypassed,
                    onSelectPreset = onSelectPreset,
                    userPresets = userPresets,
                    onSavePreset = onSavePreset,
                    onApplyPreset = onApplyPreset,
                    onDeletePreset = onDeletePreset
                )
                ConsoleRackTabs(
                    selectedTab = selectedRackTab,
                    dspParams = dspParams,
                    loopState = loopState,
                    onSelectTab = { selectedRackTab = it }
                )
                ActiveRackModule(
                    selectedTab = selectedRackTab,
                    dspParams = dspParams,
                    loopState = loopState,
                    currentPositionMs = playbackState.currentPositionMs,
                    durationMs = playbackState.durationMs,
                    onCrossfeedChange = onCrossfeedChange,
                    onRoomSpaceChange = onRoomSpaceChange,
                    onReverbAmountChange = onReverbAmountChange,
                    onReverbDecayChange = onReverbDecayChange,
                    onStereoWidthChange = onStereoWidthChange,
                    onSubBassChange = onSubBassChange,
                    onPresenceChange = onPresenceChange,
                    onEqBandChange = onEqBandChange,
                    onResetEq = onResetEq,
                    onSpeedChange = onSpeedChange,
                    onPitchChange = onPitchChange,
                    onToggleLinkPitchSpeed = onToggleLinkPitchSpeed,
                    onResetSpeedPitch = onResetSpeedPitch,
                    onDriveChange = onDriveChange,
                    onBitCrushChange = onBitCrushChange,
                    onTremoloDepthChange = onTremoloDepthChange,
                    onTremoloRateChange = onTremoloRateChange,
                    onPhaserChange = onPhaserChange,
                    onFlangerChange = onFlangerChange,
                    onChorusChange = onChorusChange,
                    onSetLoopPoint = onSetLoopPoint,
                    onClearLoopPoint = onClearLoopPoint,
                    onClearAllLoops = onClearAllLoops,
                    onToggleLoopCycling = onToggleLoopCycling
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun ConsoleRackTabs(
    selectedTab: Int,
    dspParams: DspParams,
    loopState: LoopState,
    onSelectTab: (Int) -> Unit
) {
    val eqModified = dspParams.eqBandsDb.any { abs(it) >= 0.1f }
    val speedPitchModified = abs(dspParams.playbackSpeed - 1f) >= 0.01f ||
        abs(dspParams.pitchSemitones) >= 0.1f ||
        dspParams.linkPitchAndSpeed
    val fxModified = dspParams.driveAmount >= 0.01f ||
        dspParams.bitCrushAmount >= 0.01f ||
        dspParams.tremoloDepth >= 0.01f ||
        dspParams.phaserAmount >= 0.01f ||
        dspParams.flangerAmount >= 0.01f ||
        dspParams.chorusAmount >= 0.01f

    val tabs = listOf(
        Triple("ROOM", false, 0),
        Triple("EQ", eqModified, 1),
        Triple("SPEED", speedPitchModified, 2),
        Triple("FX", fxModified, 3),
        Triple("LOOPS", loopState.points.anyValid, 4)
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tabs.forEach { (label, hasIndicator, idx) ->
            val active = selectedTab == idx
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) StudioAmberDim else ConsoleSurface)
                    .border(
                        width = 1.dp,
                        color = if (active) StudioAmber else ConsoleSurface,
                        shape = RoundedCornerShape(9.dp)
                    )
                    .clickable { onSelectTab(idx) }
                    .padding(horizontal = 6.dp, vertical = 10.dp)
                    .testTag("rack_tab_$idx"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hasIndicator) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    idx == 2 && dspParams.linkPitchAndSpeed -> AcousticCyan
                                    idx == 4 && loopState.cycling -> StudioAmber
                                    else -> SignalEmerald
                                }
                            )
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) StudioAmber else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ActiveRackModule(
    selectedTab: Int,
    dspParams: DspParams,
    loopState: LoopState,
    currentPositionMs: Long,
    durationMs: Long,
    onCrossfeedChange: (Float) -> Unit,
    onRoomSpaceChange: (Float) -> Unit,
    onReverbAmountChange: (Float) -> Unit,
    onReverbDecayChange: (Float) -> Unit,
    onStereoWidthChange: (Float) -> Unit,
    onSubBassChange: (Float) -> Unit,
    onPresenceChange: (Float) -> Unit,
    onEqBandChange: (Int, Float) -> Unit,
    onResetEq: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onToggleLinkPitchSpeed: () -> Unit,
    onResetSpeedPitch: () -> Unit,
    onDriveChange: (Float) -> Unit,
    onBitCrushChange: (Float) -> Unit,
    onTremoloDepthChange: (Float) -> Unit,
    onTremoloRateChange: (Float) -> Unit,
    onPhaserChange: (Float) -> Unit,
    onFlangerChange: (Float) -> Unit,
    onChorusChange: (Float) -> Unit,
    onSetLoopPoint: (Char) -> Unit,
    onClearLoopPoint: (Char) -> Unit,
    onClearAllLoops: () -> Unit,
    onToggleLoopCycling: () -> Unit
) {
    when (selectedTab) {
        0 -> DspSlidersSection(
            dspParams = dspParams,
            onCrossfeedChange = onCrossfeedChange,
            onRoomSpaceChange = onRoomSpaceChange,
            onReverbAmountChange = onReverbAmountChange,
            onReverbDecayChange = onReverbDecayChange,
            onStereoWidthChange = onStereoWidthChange,
            onSubBassChange = onSubBassChange,
            onPresenceChange = onPresenceChange
        )
        1 -> GraphicEqSection(
            eqBandsDb = dspParams.eqBandsDb,
            isBypassed = dspParams.isBypassed,
            onBandChange = onEqBandChange,
            onResetEq = onResetEq
        )
        2 -> SpeedPitchSection(
            speed = dspParams.playbackSpeed,
            pitchSemitones = dspParams.pitchSemitones,
            isLinked = dspParams.linkPitchAndSpeed,
            onSpeedChange = onSpeedChange,
            onPitchChange = onPitchChange,
            onToggleLink = onToggleLinkPitchSpeed,
            onReset = onResetSpeedPitch
        )
        3 -> FxRackSection(
            dspParams = dspParams,
            onDriveChange = onDriveChange,
            onBitCrushChange = onBitCrushChange,
            onTremoloDepthChange = onTremoloDepthChange,
            onTremoloRateChange = onTremoloRateChange,
            onPhaserChange = onPhaserChange,
            onFlangerChange = onFlangerChange,
            onChorusChange = onChorusChange
        )
        else -> LoopRackSection(
            loopState = loopState,
            currentPositionMs = currentPositionMs,
            durationMs = durationMs,
            onSetPoint = onSetLoopPoint,
            onClearPoint = onClearLoopPoint,
            onClearAll = onClearAllLoops,
            onToggleCycling = onToggleLoopCycling
        )
    }
}

@Composable
private fun ConsoleHeaderBar(
    isBypassed: Boolean,
    onToggleBypassAB: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "StudioRoom DSP",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
            Text(
                text = if (isBypassed) "A/B Reference • Raw Audio Path" else "Acoustic Monitor Simulation Active",
                style = MaterialTheme.typography.bodySmall,
                color = if (isBypassed) AcousticCyan else TextSecondary
            )
        }

        // Instant Matched-Loudness A/B Toggle Button
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (isBypassed) AcousticCyanDim else StudioAmberDim)
                .border(
                    width = 1.5.dp,
                    color = if (isBypassed) AcousticCyan else StudioAmber,
                    shape = RoundedCornerShape(10.dp)
                )
                .clickable(onClick = onToggleBypassAB)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("ab_bypass_button"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (isBypassed) AcousticCyan else StudioAmber)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = if (isBypassed) stringResource(R.string.action_ab_bypass) else stringResource(R.string.action_ab_active),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isBypassed) AcousticCyan else StudioAmber
                )
                Text(
                    text = stringResource(R.string.label_ab_compare),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun PresetSelectorSection(
    selectedPreset: StudioPreset,
    isBypassed: Boolean,
    onSelectPreset: (StudioPreset) -> Unit,
    userPresets: List<UserPreset>,
    onSavePreset: (String) -> Unit,
    onApplyPreset: (UserPreset) -> Unit,
    onDeletePreset: (String) -> Unit
) {
    var showSaveDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Text(
            text = stringResource(R.string.label_studio_monitor_mode),
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudioPreset.entries.forEach { preset ->
                val active = if (preset == StudioPreset.BYPASS_AB) {
                    isBypassed
                } else {
                    !isBypassed && selectedPreset == preset
                }
                val accent = if (preset == StudioPreset.BYPASS_AB) AcousticCyan else StudioAmber

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) accent.copy(alpha = 0.14f) else ModuleSurface)
                        .border(
                            width = 1.dp,
                            color = if (active) accent else HairlineBorder,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelectPreset(preset) }
                        .padding(horizontal = 6.dp, vertical = 10.dp)
                        .testTag("preset_${preset.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (active) accent else TextMuted)
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = preset.shortName,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) accent else TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        val activePresetObj = if (isBypassed) StudioPreset.BYPASS_AB else selectedPreset
        Text(
            text = activePresetObj.description,
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted
        )

        // --- User presets: save the current rack, tap to recall, × to delete ---
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MY PRESETS",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            TextButton(
                onClick = { showSaveDialog = true },
                modifier = Modifier.testTag("save_preset_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Save,
                    contentDescription = "Save preset",
                    tint = StudioAmber,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("SAVE CURRENT", style = MaterialTheme.typography.labelSmall, color = StudioAmber)
            }
        }

        if (userPresets.isEmpty()) {
            Text(
                text = "No saved presets yet — dial in the rack, tap SAVE CURRENT, then tap a preset to use it.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                userPresets.forEach { preset ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(AcousticCyanDim.copy(alpha = 0.55f))
                            .border(
                                width = 1.dp,
                                color = AcousticCyan.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(9.dp)
                            )
                            .clickable { onApplyPreset(preset) }
                            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                            .testTag("user_preset_${preset.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 120.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Delete preset ${preset.name}",
                            tint = TextMuted,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onDeletePreset(preset.id) }
                        )
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        var presetName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = ConsoleSurface,
            title = { Text("Save Rack Preset", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Preset name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSavePreset(presetName)
                        showSaveDialog = false
                    },
                    modifier = Modifier.testTag("confirm_save_preset_button")
                ) {
                    Text("Save", color = StudioAmber)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun FxRackSection(
    dspParams: DspParams,
    onDriveChange: (Float) -> Unit,
    onBitCrushChange: (Float) -> Unit,
    onTremoloDepthChange: (Float) -> Unit,
    onTremoloRateChange: (Float) -> Unit,
    onPhaserChange: (Float) -> Unit,
    onFlangerChange: (Float) -> Unit,
    onChorusChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "FX RACK • 0% = OFF",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Text(
                text = "SAT • LO-FI • MOD",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }

        DspParamSlider(
            label = "Drive / Saturation",
            value = dspParams.driveAmount,
            valueRange = 0f..1f,
            valueText = "${(dspParams.driveAmount * 100f).toInt()}%",
            isBypassed = dspParams.isBypassed,
            onValueChange = onDriveChange,
            testTag = "slider_drive"
        )
        DspParamSlider(
            label = "Bit Crusher",
            value = dspParams.bitCrushAmount,
            valueRange = 0f..1f,
            valueText = "${(dspParams.bitCrushAmount * 100f).toInt()}%",
            isBypassed = dspParams.isBypassed,
            onValueChange = onBitCrushChange,
            testTag = "slider_bit_crush"
        )
        DspParamSlider(
            label = "Tremolo Depth",
            value = dspParams.tremoloDepth,
            valueRange = 0f..1f,
            valueText = "${(dspParams.tremoloDepth * 100f).toInt()}%",
            isBypassed = dspParams.isBypassed,
            onValueChange = onTremoloDepthChange,
            testTag = "slider_tremolo_depth"
        )
        DspParamSlider(
            label = "Tremolo Rate",
            value = dspParams.tremoloRateHz,
            valueRange = 0.5f..14f,
            valueText = String.format(Locale.US, "%.1f Hz", dspParams.tremoloRateHz),
            isBypassed = dspParams.isBypassed,
            onValueChange = onTremoloRateChange,
            testTag = "slider_tremolo_rate"
        )
        DspParamSlider(
            label = "Phaser",
            value = dspParams.phaserAmount,
            valueRange = 0f..1f,
            valueText = "${(dspParams.phaserAmount * 100f).toInt()}%",
            isBypassed = dspParams.isBypassed,
            onValueChange = onPhaserChange,
            testTag = "slider_phaser"
        )
        DspParamSlider(
            label = "Flanger",
            value = dspParams.flangerAmount,
            valueRange = 0f..1f,
            valueText = "${(dspParams.flangerAmount * 100f).toInt()}%",
            isBypassed = dspParams.isBypassed,
            onValueChange = onFlangerChange,
            testTag = "slider_flanger"
        )
        DspParamSlider(
            label = "Chorus",
            value = dspParams.chorusAmount,
            valueRange = 0f..1f,
            valueText = "${(dspParams.chorusAmount * 100f).toInt()}%",
            isBypassed = dspParams.isBypassed,
            onValueChange = onChorusChange,
            testTag = "slider_chorus"
        )
    }
}

@Composable
private fun LoopRackSection(
    loopState: LoopState,
    currentPositionMs: Long,
    durationMs: Long,
    onSetPoint: (Char) -> Unit,
    onClearPoint: (Char) -> Unit,
    onClearAll: () -> Unit,
    onToggleCycling: () -> Unit
) {
    val points = loopState.points
    val anyPoint = points.a != null || points.b != null || points.c != null || points.d != null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "A/B/C/D LOOP",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            if (anyPoint) {
                TextButton(
                    onClick = onClearAll,
                    modifier = Modifier.testTag("clear_all_loops_button")
                ) {
                    Text("CLEAR ALL", style = MaterialTheme.typography.labelSmall, color = LimiterCoral)
                }
            }
        }

        Text(
            text = "Cycle order is A→B, then C→D, then A→B again forever. Everything outside the loops is skipped.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted
        )

        // Big cycle toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (loopState.cycling) StudioAmberDim else ModuleSurface)
                .border(
                    width = 1.5.dp,
                    color = if (loopState.cycling) StudioAmber else HairlineBorder,
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable(onClick = onToggleCycling)
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .testTag("loop_cycle_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (loopState.cycling) "CYCLING ON" else "CYCLING OFF",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (loopState.cycling) StudioAmber else TextPrimary
                )
                Text(
                    text = if (loopState.cycling) {
                        when (loopState.phase) {
                            com.example.dsp.LoopPhase.AB -> "Now playing region A → B"
                            com.example.dsp.LoopPhase.CD -> "Now playing region C → D"
                        }
                    } else {
                        "Tap to loop A→B → C→D forever"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (loopState.cycling) StudioAmber else ElevatedModule)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (loopState.cycling) "RUN" else "IDLE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (loopState.cycling) ObsidianBg else TextMuted
                )
            }
        }

        // A / B / C / D point rows
        listOf(
            'A' to points.a,
            'B' to points.b,
            'C' to points.c,
            'D' to points.d
        ).forEach { (letter, position) ->
            val accent = if (letter == 'A' || letter == 'B') AcousticCyan else StudioAmber
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ModuleSurface)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (position != null) accent.copy(alpha = 0.22f) else ElevatedModule)
                        .border(
                            width = 1.dp,
                            color = if (position != null) accent else HairlineBorder,
                            shape = RoundedCornerShape(7.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = letter.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (position != null) accent else TextMuted
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = position?.let { formatDurationMs(it) } ?: "—:——",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (position != null) TextPrimary else TextMuted,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = { onSetPoint(letter) },
                    modifier = Modifier.testTag("set_loop_point_$letter")
                ) {
                    Text("SET", style = MaterialTheme.typography.labelSmall, color = accent)
                }
                if (position != null) {
                    TextButton(
                        onClick = { onClearPoint(letter) },
                        modifier = Modifier.testTag("clear_loop_point_$letter")
                    ) {
                        Text("CLEAR", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                }
            }
        }

        Text(
            text = "Playhead: ${formatDurationMs(currentPositionMs)} / ${formatDurationMs(durationMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
    }
}

@Composable
private fun DspSlidersSection(
    dspParams: DspParams,
    onCrossfeedChange: (Float) -> Unit,
    onRoomSpaceChange: (Float) -> Unit,
    onReverbAmountChange: (Float) -> Unit,
    onReverbDecayChange: (Float) -> Unit,
    onStereoWidthChange: (Float) -> Unit,
    onSubBassChange: (Float) -> Unit,
    onPresenceChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DspParamSlider(
            label = stringResource(R.string.label_crossfeed),
            value = dspParams.crossfeedAmount,
            valueRange = 0f..1f,
            valueText = "${(dspParams.crossfeedAmount * 100f).toInt()}%",
            isBypassed = dspParams.isBypassed,
            onValueChange = onCrossfeedChange,
            testTag = "slider_crossfeed"
        )
        DspParamSlider(
            label = stringResource(R.string.label_room_space),
            value = dspParams.roomSpace,
            valueRange = 0f..1f,
            valueText = "${(dspParams.roomSpace * 100f).toInt()}%",
            isBypassed = dspParams.isBypassed,
            onValueChange = onRoomSpaceChange,
            testTag = "slider_room_space"
        )
        DspParamSlider(
            label = stringResource(R.string.label_reverb_amount),
            value = dspParams.reverbAmount,
            valueRange = 0f..1f,
            valueText = "${(dspParams.reverbAmount * 100f).toInt()}%",
            isBypassed = dspParams.isBypassed,
            onValueChange = onReverbAmountChange,
            testTag = "slider_reverb_amount"
        )
        DspParamSlider(
            label = stringResource(R.string.label_reverb_decay),
            value = dspParams.reverbDecay,
            valueRange = 0f..1f,
            valueText = "${(dspParams.reverbDecay * 100f).toInt()}%",
            isBypassed = dspParams.isBypassed,
            onValueChange = onReverbDecayChange,
            testTag = "slider_reverb_decay"
        )
        DspParamSlider(
            label = stringResource(R.string.label_stereo_width),
            value = dspParams.stereoWidth,
            valueRange = 0.5f..1.6f,
            valueText = "${(dspParams.stereoWidth * 100f).toInt()}%",
            isBypassed = dspParams.isBypassed,
            onValueChange = onStereoWidthChange,
            testTag = "slider_stereo_width"
        )
        DspParamSlider(
            label = stringResource(R.string.label_sub_bass),
            value = dspParams.subBassDb,
            valueRange = -6f..6f,
            valueText = String.format(Locale.US, "%+.1f dB", dspParams.subBassDb),
            isBypassed = dspParams.isBypassed,
            onValueChange = onSubBassChange,
            testTag = "slider_sub_bass"
        )
        DspParamSlider(
            label = stringResource(R.string.label_presence),
            value = dspParams.presenceDb,
            valueRange = -4f..6f,
            valueText = String.format(Locale.US, "%+.1f dB", dspParams.presenceDb),
            isBypassed = dspParams.isBypassed,
            onValueChange = onPresenceChange,
            testTag = "slider_presence"
        )
    }
}

@Composable
private fun GraphicEqSection(
    eqBandsDb: List<Float>,
    isBypassed: Boolean,
    onBandChange: (Int, Float) -> Unit,
    onResetEq: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "5-BAND STUDIO EQUALIZER",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            TextButton(
                onClick = onResetEq,
                modifier = Modifier.testTag("reset_eq_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = "Reset EQ",
                    tint = AcousticCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("FLAT 0 dB", style = MaterialTheme.typography.labelSmall, color = AcousticCyan)
            }
        }

        EqBandConfig.LABELS.forEachIndexed { idx, freqLabel ->
            val gainDb = eqBandsDb.getOrElse(idx) { 0f }
            DspParamSlider(
                label = "$freqLabel Hz",
                value = gainDb,
                valueRange = EqBandConfig.MIN_DB..EqBandConfig.MAX_DB,
                valueText = String.format(Locale.US, "%+.1f dB", gainDb),
                isBypassed = isBypassed,
                onValueChange = { onBandChange(idx, it) },
                testTag = "slider_eq_$idx"
            )
        }
    }
}

@Composable
private fun SpeedPitchSection(
    speed: Float,
    pitchSemitones: Float,
    isLinked: Boolean,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onToggleLink: () -> Unit,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TEMPO & PITCH ENGINE",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            TextButton(
                onClick = onReset,
                modifier = Modifier.testTag("reset_speed_pitch_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = "Reset speed and pitch",
                    tint = AcousticCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("RESET 1.0x", style = MaterialTheme.typography.labelSmall, color = AcousticCyan)
            }
        }

        // Prominent Link Pitch & Speed Toggle Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (isLinked) AcousticCyanDim else ModuleSurface)
                .border(
                    width = 1.5.dp,
                    color = if (isLinked) AcousticCyan else HairlineBorder,
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable(onClick = onToggleLink)
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .testTag("link_pitch_speed_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (isLinked) Icons.Rounded.Link else Icons.Rounded.LinkOff,
                    contentDescription = stringResource(R.string.label_link_pitch_speed),
                    tint = if (isLinked) AcousticCyan else TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.label_link_pitch_speed),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isLinked) AcousticCyan else TextPrimary
                    )
                    Text(
                        text = if (isLinked) {
                            "Joined (Turntable / Tape Mode): speed & pitch move together"
                        } else {
                            "Independent: adjust music speed & pitch separately"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isLinked) AcousticCyan else ElevatedModule)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (isLinked) "JOINED" else "SPLIT",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isLinked) ObsidianBg else TextMuted
                )
            }
        }

        // Music Speed Slider + Quick Presets
        DspParamSlider(
            label = stringResource(R.string.label_music_speed),
            value = speed,
            valueRange = 0.5f..2.0f,
            valueText = String.format(Locale.US, "%.2fx", speed),
            isBypassed = false,
            accentColor = if (isLinked) AcousticCyan else StudioAmber,
            onValueChange = onSpeedChange,
            testTag = "slider_speed"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(0.75f, 0.90f, 1.00f, 1.15f, 1.25f).forEach { presetSpeed ->
                val selected = abs(speed - presetSpeed) < 0.015f
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) StudioAmberDim else ModuleSurface)
                        .border(
                            width = 1.dp,
                            color = if (selected) StudioAmber else HairlineBorder,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onSpeedChange(presetSpeed) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = String.format(Locale.US, "%.2fx", presetSpeed),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) StudioAmber else TextSecondary
                    )
                }
            }
        }

        // Pitch Shift Slider + Semitone Step Buttons
        DspParamSlider(
            label = stringResource(R.string.label_pitch_shift),
            value = pitchSemitones,
            valueRange = -12f..12f,
            valueText = String.format(Locale.US, "%+.1f st", pitchSemitones),
            isBypassed = false,
            accentColor = if (isLinked) AcousticCyan else StudioAmber,
            onValueChange = onPitchChange,
            testTag = "slider_pitch"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(-2f to "-2 st", -1f to "-1 st", 0f to "0 st", 1f to "+1 st", 2f to "+2 st").forEach { (delta, label) ->
                val onTap = {
                    if (delta == 0f) {
                        onPitchChange(0f)
                    } else {
                        onPitchChange((pitchSemitones + delta).coerceIn(-12f, 12f))
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ModuleSurface)
                        .border(1.dp, HairlineBorder, RoundedCornerShape(8.dp))
                        .clickable(onClick = onTap)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (delta == 0f) AcousticCyan else TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun DspParamSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    isBypassed: Boolean,
    accentColor: androidx.compose.ui.graphics.Color = StudioAmber,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    val activeColor = if (isBypassed) TextMuted else accentColor
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isBypassed) TextSecondary else TextPrimary
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(ModuleSurface)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = activeColor
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = activeColor,
                activeTrackColor = activeColor,
                inactiveTrackColor = ElevatedModule
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .testTag(testTag)
        )
    }
}
