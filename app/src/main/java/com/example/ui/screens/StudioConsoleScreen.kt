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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.dsp.StudioPreset
import com.example.dsp.UserPreset
import com.example.playback.OutputRouteInfo
import com.example.ui.components.ActiveTrackTransportCard
import com.example.ui.components.SpectrumAnalyzerCard
import com.example.ui.components.StatusTelemetryStrip
import com.example.ui.components.VectorscopePhaseCard
import com.example.ui.theme.AcousticCyan
import com.example.ui.theme.AcousticCyanDim
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ElevatedModule
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ModuleSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberDim
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.StudioTheme
import com.example.playback.VoiceCommandEngine
import com.example.viewmodel.TAKES_PER_WORD
import com.example.viewmodel.VoiceEnrollmentState
import com.example.viewmodel.AbLoopState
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
    userPresets: List<UserPreset>,
    onSavePreset: (String) -> Unit,
    onLoadPreset: (UserPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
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
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenLibrary: () -> Unit,
    abLoop: AbLoopState,
    onSetLoopA: () -> Unit,
    onSetLoopB: () -> Unit,
    onToggleAbLoop: () -> Unit,
    onClearAbLoop: () -> Unit,
    theme: StudioTheme,
    onSetTheme: (StudioTheme) -> Unit,
    headTrackOn: Boolean,
    onToggleHeadTrack: () -> Unit,
    onRecenterHead: () -> Unit,
    autoDuckOn: Boolean,
    onToggleAutoDuck: () -> Unit,
    duckDepth: Float,
    onDuckDepthChange: (Float) -> Unit,
    lightReverbOn: Boolean,
    onToggleLightReverb: () -> Unit,
    voiceCmdOn: Boolean,
    voiceCmdEnrolled: Boolean,
    enrollment: VoiceEnrollmentState?,
    onToggleVoiceCmd: () -> Unit,
    onRecordVoiceTake: () -> Unit,
    onCancelEnrollment: () -> Unit,
    onRetrainVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedRackTab by remember { mutableIntStateOf(0) } // 0=Room&DSP, 1=EQ, 2=Speed&Pitch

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
                    onToggleBypassAB = onToggleBypassAB,
                    theme = theme,
                    onSetTheme = onSetTheme
                )
                Spacer(modifier = Modifier.height(10.dp))
                StatusTelemetryStrip(
                    currentTrack = playbackState.currentTrack,
                    telemetry = telemetry,
                    outputRoute = outputRoute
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
                            onTogglePlayPause = onTogglePlayPause,
                            onSeekTo = onSeekTo,
                            onNext = onNext,
                            onPrevious = onPrevious,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            onBrowseLibrary = onOpenLibrary,
                            abLoop = abLoop,
                            onSetLoopA = onSetLoopA,
                            onSetLoopB = onSetLoopB,
                            onToggleAbLoop = onToggleAbLoop,
                            onClearAbLoop = onClearAbLoop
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
                            onLoadPreset = onLoadPreset,
                            onDeletePreset = onDeletePreset
                        )
                        ConsoleRackTabs(
                            selectedTab = selectedRackTab,
                            dspParams = dspParams,
                            fxActive = headTrackOn || autoDuckOn || lightReverbOn || voiceCmdOn,
                            onSelectTab = { selectedRackTab = it }
                        )
                        ActiveRackModule(
                            selectedTab = selectedRackTab,
                            dspParams = dspParams,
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
                            headTrackOn = headTrackOn,
                            onToggleHeadTrack = onToggleHeadTrack,
                            onRecenterHead = onRecenterHead,
                            autoDuckOn = autoDuckOn,
                            onToggleAutoDuck = onToggleAutoDuck,
                            duckDepth = duckDepth,
                            onDuckDepthChange = onDuckDepthChange,
                            lightReverbOn = lightReverbOn,
                            onToggleLightReverb = onToggleLightReverb,
                            voiceCmdOn = voiceCmdOn,
                            voiceCmdEnrolled = voiceCmdEnrolled,
                            enrollment = enrollment,
                            onToggleVoiceCmd = onToggleVoiceCmd,
                            onRecordVoiceTake = onRecordVoiceTake,
                            onCancelEnrollment = onCancelEnrollment,
                            onRetrainVoice = onRetrainVoice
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
                    onToggleBypassAB = onToggleBypassAB,
                    theme = theme,
                    onSetTheme = onSetTheme
                )
                StatusTelemetryStrip(
                    currentTrack = playbackState.currentTrack,
                    telemetry = telemetry,
                    outputRoute = outputRoute
                )
                ActiveTrackTransportCard(
                    playbackState = playbackState,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeekTo = onSeekTo,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onBrowseLibrary = onOpenLibrary,
                    abLoop = abLoop,
                    onSetLoopA = onSetLoopA,
                    onSetLoopB = onSetLoopB,
                    onToggleAbLoop = onToggleAbLoop,
                    onClearAbLoop = onClearAbLoop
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
                    onLoadPreset = onLoadPreset,
                    onDeletePreset = onDeletePreset
                )
                ConsoleRackTabs(
                    selectedTab = selectedRackTab,
                    dspParams = dspParams,
                    fxActive = headTrackOn || autoDuckOn || lightReverbOn || voiceCmdOn,
                    onSelectTab = { selectedRackTab = it }
                )
                ActiveRackModule(
                    selectedTab = selectedRackTab,
                    dspParams = dspParams,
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
                    headTrackOn = headTrackOn,
                    onToggleHeadTrack = onToggleHeadTrack,
                    onRecenterHead = onRecenterHead,
                    autoDuckOn = autoDuckOn,
                    onToggleAutoDuck = onToggleAutoDuck,
                    duckDepth = duckDepth,
                    onDuckDepthChange = onDuckDepthChange,
                    lightReverbOn = lightReverbOn,
                    onToggleLightReverb = onToggleLightReverb,
                    voiceCmdOn = voiceCmdOn,
                    voiceCmdEnrolled = voiceCmdEnrolled,
                    enrollment = enrollment,
                    onToggleVoiceCmd = onToggleVoiceCmd,
                    onRecordVoiceTake = onRecordVoiceTake,
                    onCancelEnrollment = onCancelEnrollment,
                    onRetrainVoice = onRetrainVoice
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
    fxActive: Boolean,
    onSelectTab: (Int) -> Unit
) {
    val eqModified = dspParams.eqBandsDb.any { abs(it) >= 0.1f }
    val speedPitchModified = abs(dspParams.playbackSpeed - 1f) >= 0.01f ||
        abs(dspParams.pitchSemitones) >= 0.1f ||
        dspParams.linkPitchAndSpeed

    val tabs = listOf(
        Triple("ROOM & REVERB", false, 0),
        Triple("5-BAND EQ", eqModified, 1),
        Triple("SPEED & PITCH", speedPitchModified, 2),
        Triple("FX & FEEL", fxActive, 3)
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
                            .background(if (idx == 2 && dspParams.linkPitchAndSpeed) AcousticCyan else SignalEmerald)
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
    headTrackOn: Boolean,
    onToggleHeadTrack: () -> Unit,
    onRecenterHead: () -> Unit,
    autoDuckOn: Boolean,
    onToggleAutoDuck: () -> Unit,
    duckDepth: Float,
    onDuckDepthChange: (Float) -> Unit,
    lightReverbOn: Boolean,
    onToggleLightReverb: () -> Unit,
    voiceCmdOn: Boolean,
    voiceCmdEnrolled: Boolean,
    enrollment: VoiceEnrollmentState?,
    onToggleVoiceCmd: () -> Unit,
    onRecordVoiceTake: () -> Unit,
    onCancelEnrollment: () -> Unit,
    onRetrainVoice: () -> Unit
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
        else -> FxFeelSection(
            headTrackOn = headTrackOn,
            onToggleHeadTrack = onToggleHeadTrack,
            onRecenterHead = onRecenterHead,
            autoDuckOn = autoDuckOn,
            onToggleAutoDuck = onToggleAutoDuck,
            duckDepth = duckDepth,
            onDuckDepthChange = onDuckDepthChange,
            lightReverbOn = lightReverbOn,
            onToggleLightReverb = onToggleLightReverb,
            voiceCmdOn = voiceCmdOn,
            voiceCmdEnrolled = voiceCmdEnrolled,
            enrollment = enrollment,
            onToggleVoiceCmd = onToggleVoiceCmd,
            onRecordVoiceTake = onRecordVoiceTake,
            onCancelEnrollment = onCancelEnrollment,
            onRetrainVoice = onRetrainVoice
        )
    }
}

@Composable
private fun ConsoleHeaderBar(
    isBypassed: Boolean,
    onToggleBypassAB: () -> Unit,
    theme: StudioTheme,
    onSetTheme: (StudioTheme) -> Unit
) {
    var themeMenuOpen by remember { mutableStateOf(false) }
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

        // Theme picker
        Box {
            IconButton(
                onClick = { themeMenuOpen = true },
                modifier = Modifier.testTag("theme_picker_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = "Change theme",
                    tint = TextSecondary
                )
            }
            DropdownMenu(
                expanded = themeMenuOpen,
                onDismissRequest = { themeMenuOpen = false }
            ) {
                StudioTheme.entries.forEach { t ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = t.displayName,
                                color = if (t == theme) StudioAmber else TextPrimary
                            )
                        },
                        trailingIcon = {
                            if (t == theme) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(StudioAmber)
                                )
                            }
                        },
                        onClick = {
                            onSetTheme(t)
                            themeMenuOpen = false
                        }
                    )
                }
            }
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
    onLoadPreset: (UserPreset) -> Unit,
    onDeletePreset: (String) -> Unit
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameDraft by remember { mutableStateOf("") }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = ConsoleSurface,
            title = { Text("Save current sound as a preset", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = presetNameDraft,
                    onValueChange = { presetNameDraft = it.take(40) },
                    singleLine = true,
                    placeholder = { Text("Preset name (e.g. Night Jazz)", color = TextMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = StudioAmber,
                        unfocusedBorderColor = HairlineBorder,
                        focusedContainerColor = ModuleSurface,
                        unfocusedContainerColor = ModuleSurface
                    ),
                    modifier = Modifier.testTag("preset_name_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSavePreset(presetNameDraft)
                        presetNameDraft = ""
                        showSaveDialog = false
                    },
                    enabled = presetNameDraft.isNotBlank()
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, tint = StudioAmber, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("SAVE", color = StudioAmber)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("CANCEL", color = TextSecondary)
                }
            }
        )
    }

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

        Spacer(modifier = Modifier.height(10.dp))

        // --- User-saved presets: name them, reload them, delete them ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (userPresets.isEmpty()) "MY PRESETS" else "MY PRESETS (${userPresets.size})",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioAmberDim)
                    .border(1.dp, StudioAmber, RoundedCornerShape(8.dp))
                    .clickable {
                        presetNameDraft = ""
                        showSaveDialog = true
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("save_preset_button"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Save preset",
                    tint = StudioAmber,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "SAVE CURRENT",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = StudioAmber
                )
            }
        }

        if (userPresets.isEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Dial in your sound, then tap SAVE CURRENT to keep it.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        } else {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                userPresets.forEach { preset ->
                    val active = false // builtin preset row shows selection state
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(ModuleSurface)
                            .border(
                                width = 1.dp,
                                color = if (active) StudioAmber else HairlineBorder,
                                shape = RoundedCornerShape(9.dp)
                            )
                            .clickable { onLoadPreset(preset) }
                            .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp)
                            .testTag("user_preset_${preset.name}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioAmber,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Delete preset ${preset.name}",
                            tint = TextMuted,
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .clickable { onDeletePreset(preset.name) }
                                .testTag("delete_user_preset_${preset.name}")
                        )
                    }
                }
            }
        }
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
            valueRange = 0.5f..2.4f,
            valueText = "${(dspParams.stereoWidth * 100f).toInt()}%",
            isBypassed = dspParams.isBypassed,
            onValueChange = onStereoWidthChange,
            testTag = "slider_stereo_width"
        )
        DspParamSlider(
            label = stringResource(R.string.label_sub_bass),
            value = dspParams.subBassDb,
            valueRange = -12f..12f,
            valueText = String.format(Locale.US, "%+.1f dB", dspParams.subBassDb),
            isBypassed = dspParams.isBypassed,
            onValueChange = onSubBassChange,
            testTag = "slider_sub_bass"
        )
        DspParamSlider(
            label = stringResource(R.string.label_presence),
            value = dspParams.presenceDb,
            valueRange = -8f..12f,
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
            valueRange = 0.25f..4.0f,
            valueText = String.format(Locale.US, "%.2fx", speed),
            isBypassed = false,
            accentColor = if (isLinked) AcousticCyan else StudioAmber,
            onValueChange = onSpeedChange,
            testTag = "slider_speed"
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(0.25f, 0.50f, 0.75f, 0.90f, 1.00f, 1.15f, 1.25f, 1.50f, 2.00f, 3.00f, 4.00f).forEach { presetSpeed ->
                val selected = abs(speed - presetSpeed) < 0.015f
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) StudioAmberDim else ModuleSurface)
                        .border(
                            width = 1.dp,
                            color = if (selected) StudioAmber else HairlineBorder,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onSpeedChange(presetSpeed) }
                        .padding(horizontal = 9.dp, vertical = 7.dp),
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
            value = pitchSemitones.coerceIn(-12f, 12f),
            valueRange = -12f..12f,
            valueText = String.format(Locale.US, "%+.1f st", pitchSemitones),
            isBypassed = false,
            accentColor = if (isLinked) AcousticCyan else StudioAmber,
            onValueChange = onPitchChange,
            testTag = "slider_pitch"
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(-12f, -7f, -5f, -4f, -2f, -1f, 0f, 1f, 2f, 4f, 5f, 7f, 12f).forEach { semis ->
                val label = if (semis > 0f) "+${semis.toInt()} st" else "${semis.toInt()} st"
                val selected = abs(pitchSemitones - semis) < 0.05f
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) StudioAmberDim else ModuleSurface)
                        .border(
                            width = 1.dp,
                            color = if (selected) StudioAmber else HairlineBorder,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onPitchChange(semis) }
                        .padding(horizontal = 9.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            semis == 0f -> AcousticCyan
                            selected -> StudioAmber
                            else -> TextPrimary
                        }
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

@Composable
private fun FxFeelSection(
    headTrackOn: Boolean,
    onToggleHeadTrack: () -> Unit,
    onRecenterHead: () -> Unit,
    autoDuckOn: Boolean,
    onToggleAutoDuck: () -> Unit,
    duckDepth: Float,
    onDuckDepthChange: (Float) -> Unit,
    lightReverbOn: Boolean,
    onToggleLightReverb: () -> Unit,
    voiceCmdOn: Boolean,
    voiceCmdEnrolled: Boolean,
    enrollment: VoiceEnrollmentState?,
    onToggleVoiceCmd: () -> Unit,
    onRecordVoiceTake: () -> Unit,
    onCancelEnrollment: () -> Unit,
    onRetrainVoice: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {

        // ── HEAD-TRACKED STEREO ───────────────────────────────────
        FxToggleRow(
            icon = Icons.Rounded.Sensors,
            title = "HEAD-TRACKED STEREO",
            caption = "Turn your head — the soundstage rotates with you.",
            checked = headTrackOn,
            onToggle = onToggleHeadTrack,
            testTag = "head_track_toggle_button"
        )
        if (headTrackOn) {
            Box(
                modifier = Modifier
                    .clickable(onClick = onRecenterHead)
                    .clip(RoundedCornerShape(22.dp))
                    .background(ElevatedModule)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("recenter_head_button")
            ) {
                Text(
                    text = "RECENTER STAGE",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        // ── AUTO-DUCK ─────────────────────────────────────────────
        FxToggleRow(
            icon = Icons.Rounded.Mic,
            title = "AUTO-DUCK WHEN YOU SING",
            caption = "Mic hears your voice (or any loud sound) — music dips underneath.",
            checked = autoDuckOn,
            onToggle = onToggleAutoDuck,
            testTag = "auto_duck_toggle_button"
        )
        if (autoDuckOn) {
            DspParamSlider(
                label = "DUCK DEPTH",
                value = duckDepth,
                valueRange = 0f..1f,
                valueText = String.format("%.0f%%", duckDepth * 100f),
                isBypassed = false,
                onValueChange = onDuckDepthChange,
                testTag = "duck_depth_slider"
            )
        }

        // ── LIGHT DRIVES SOUND ─────────────────────────────────────
        FxToggleRow(
            icon = Icons.Rounded.Lightbulb,
            title = "LIGHT DRIVES SOUND",
            caption = "Dark room = cathedral reverb, lamp in your face = dry closet.",
            checked = lightReverbOn,
            onToggle = onToggleLightReverb,
            testTag = "light_reverb_toggle_button"
        )

        // ── VOICE COMMANDS ─────────────────────────────────────────
        FxToggleRow(
            icon = Icons.Rounded.Hearing,
            title = "VOICE COMMANDS",
            caption = if (voiceCmdEnrolled) {
                "Taught on your voice — say NEXT, PREV, LOUDER, QUIETER, STOP or PLAY."
            } else {
                "Teach it your voice: record 6 words, then control playback by mouth."
            },
            checked = voiceCmdOn,
            onToggle = onToggleVoiceCmd,
            testTag = "voice_cmd_toggle_button"
        )
        if (voiceCmdEnrolled && enrollment == null) {
            Box(
                modifier = Modifier
                    .clickable(onClick = onRetrainVoice)
                    .clip(RoundedCornerShape(22.dp))
                    .background(ElevatedModule)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("retrain_voice_button")
            ) {
                Text(
                    text = "RETRAIN",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        // ── ENROLLMENT DIALOG ──────────────────────────────────────
        if (enrollment != null) {
            val word = VoiceCommandEngine.WORDS[enrollment.wordIndex]
            AlertDialog(
                onDismissRequest = { if (!enrollment.recording) onCancelEnrollment() },
                title = {
                    Text(
                        text = "TEACH \"$word\"",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioAmber
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Take ${enrollment.takeIndex + 1} of $TAKES_PER_WORD — " +
                                "say the word naturally, like you would across a room.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(TAKES_PER_WORD) { i ->
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (i < enrollment.takeIndex) StudioAmber
                                            else ElevatedModule
                                        )
                                )
                            }
                        }
                        Text(
                            text = "After this: " +
                                VoiceCommandEngine.WORDS
                                    .drop(enrollment.wordIndex + 1)
                                    .joinToString(", ")
                                    .ifEmpty { "last word" },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = onRecordVoiceTake,
                        enabled = !enrollment.recording
                    ) {
                        Text(
                            text = if (enrollment.recording) "LISTENING…" else "RECORD",
                            color = StudioAmber
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = onCancelEnrollment) {
                        Text("CANCEL", color = TextMuted)
                    }
                }
            )
        }
    }
}

@Composable
private fun FxToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    caption: String,
    checked: Boolean,
    onToggle: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) StudioAmber else TextSecondary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = if (checked) StudioAmber else TextPrimary
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
        Box(
            modifier = Modifier
                .clickable(onClick = onToggle)
                .clip(RoundedCornerShape(22.dp))
                .background(if (checked) StudioAmberDim else ElevatedModule)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag(testTag)
        ) {
            Text(
                text = if (checked) "ON" else "OFF",
                style = MaterialTheme.typography.labelSmall,
                color = if (checked) StudioAmber else TextSecondary
            )
        }
    }
}
