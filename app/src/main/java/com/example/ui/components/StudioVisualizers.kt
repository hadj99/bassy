package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AudioTrack
import com.example.dsp.DspTelemetry
import com.example.dsp.TrackAnalysis
import com.example.playback.OutputRouteInfo
import com.example.ui.theme.AcousticCyan
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.ElevatedModule
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.LimiterCoral
import com.example.ui.theme.ModuleSurface
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun StatusTelemetryStrip(
    currentTrack: AudioTrack?,
    telemetry: DspTelemetry,
    outputRoute: OutputRouteInfo,
    analysis: TrackAnalysis? = null,
    modifier: Modifier = Modifier
) {
    val formatText = if (currentTrack != null) {
        val srKhz = if (currentTrack.sampleRateHz > 0) {
            String.format(Locale.US, "%.1f kHz", currentTrack.sampleRateHz / 1000f)
        } else {
            String.format(Locale.US, "%.1f kHz", telemetry.sampleRateHz / 1000f)
        }
        val brText = if (currentTrack.bitrateKbps > 0 && currentTrack.formatLabel !in setOf("FLAC", "WAV")) {
            " • ${currentTrack.bitrateKbps}k"
        } else ""
        val keyBpm = if (analysis != null) " • ${analysis.displayLabel}" else ""
        "${currentTrack.formatLabel} • $srKhz$brText$keyBpm"
    } else {
        "IDLE • 48.0 kHz"
    }

    val routeIcon = when {
        outputRoute.label.contains("Bluetooth", ignoreCase = true) -> Icons.Rounded.BluetoothAudio
        outputRoute.label.contains("USB", ignoreCase = true) -> Icons.Rounded.Usb
        outputRoute.isHeadphoneOrExternal -> Icons.Rounded.Headphones
        else -> Icons.Rounded.Speaker
    }

    val grDb = telemetry.limiterGainReductionDb
    val grActive = grDb > 0.15f
    val grText = String.format(Locale.US, "-%.1f dB", grDb)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Format / Sample Rate badge
        Row(
            modifier = Modifier
                .weight(1.1f)
                .clip(RoundedCornerShape(8.dp))
                .background(ModuleSurface)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = "Audio format",
                tint = AcousticCyan,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = formatText,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Output Route badge
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(ModuleSurface)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = routeIcon,
                contentDescription = "Output route",
                tint = if (outputRoute.isHeadphoneOrExternal) SignalEmerald else StudioAmber,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = outputRoute.label,
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Limiter Gain Reduction indicator
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (grActive) LimiterCoral.copy(alpha = 0.14f) else ModuleSurface)
                .border(
                    width = 1.dp,
                    color = if (grActive) LimiterCoral.copy(alpha = 0.45f) else Color.Transparent,
                    shape = RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (grActive) LimiterCoral else SignalEmerald)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "GR $grText",
                style = MaterialTheme.typography.labelMedium,
                color = if (grActive) LimiterCoral else TextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SpectrumAnalyzerCard(
    telemetry: DspTelemetry,
    isBypassed: Boolean,
    modifier: Modifier = Modifier
) {
    val rawPath = remember { Path() }
    val procPath = remember { Path() }
    val fillPath = remember { Path() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.label_spectrum_analyzer),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot(color = AcousticCyan, label = "RAW")
                LegendDot(
                    color = if (isBypassed) TextMuted else StudioAmber,
                    label = if (isBypassed) "BYPASS" else "STUDIO"
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF090B0E))
                .border(1.dp, ElevatedModule, RoundedCornerShape(10.dp))
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val bands = telemetry.processedSpectrum.size
                if (bands < 2 || w <= 0f || h <= 0f) return@Canvas

                // Subtle dB horizontal gridlines
                for (g in 1..3) {
                    val y = h * (g / 4f)
                    drawLine(
                        color = Color(0xFF1D2430),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1f
                    )
                }

                // Vertical octave markers
                for (v in 1..4) {
                    val x = w * (v / 5f)
                    drawLine(
                        color = Color(0xFF19202B),
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 1f
                    )
                }

                val stepX = w / (bands - 1).toFloat()
                val barWidth = (w / bands.toFloat()) * 0.56f

                // Processed vertical bars
                val activeColor = if (isBypassed) TextMuted else StudioAmber
                for (i in 0 until bands) {
                    val procVal = telemetry.processedSpectrum[i].coerceIn(0f, 1f)
                    val barH = procVal * h
                    val cx = i * stepX
                    val left = (cx - barWidth * 0.5f).coerceIn(0f, w - barWidth)
                    drawRoundRect(
                        color = activeColor.copy(alpha = 0.24f),
                        topLeft = Offset(left, h - barH),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                }

                // Build Raw reference dashed path + Processed smooth line
                rawPath.reset()
                procPath.reset()
                fillPath.reset()

                for (i in 0 until bands) {
                    val x = i * stepX
                    val yRaw = h - (telemetry.rawSpectrum[i].coerceIn(0f, 1f) * h)
                    val yProc = h - (telemetry.processedSpectrum[i].coerceIn(0f, 1f) * h)
                    if (i == 0) {
                        rawPath.moveTo(x, yRaw)
                        procPath.moveTo(x, yProc)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, yProc)
                    } else {
                        rawPath.lineTo(x, yRaw)
                        procPath.lineTo(x, yProc)
                        fillPath.lineTo(x, yProc)
                    }
                }
                fillPath.lineTo(w, h)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            activeColor.copy(alpha = 0.22f),
                            Color.Transparent
                        )
                    )
                )

                // Draw RAW curve (cyan dashed)
                drawPath(
                    path = rawPath,
                    color = AcousticCyan.copy(alpha = 0.85f),
                    style = Stroke(width = 2.2f, cap = StrokeCap.Round, pathEffect = dashEffect)
                )

                // Draw PROCESSED curve (amber solid)
                drawPath(
                    path = procPath,
                    color = activeColor,
                    style = Stroke(width = 2.8f, cap = StrokeCap.Round)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("40 Hz", "120 Hz", "500 Hz", "2 kHz", "8 kHz", "16 kHz").forEach { freq ->
                Text(
                    text = freq,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
fun VectorscopePhaseCard(
    telemetry: DspTelemetry,
    isBypassed: Boolean,
    modifier: Modifier = Modifier
) {
    val traceColor = if (isBypassed) AcousticCyan else StudioAmber
    val phase = telemetry.phaseCorrelation.coerceIn(-1f, 1f)
    val widthPct = (telemetry.stereoWidthMeter * 100f).toInt().coerceIn(0, 100)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ConsoleSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.label_vectorscope),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Text(
                text = "WIDTH $widthPct%  •  CORR ${String.format(Locale.US, "%+.2f", phase)}",
                style = MaterialTheme.typography.labelSmall,
                color = if (phase < 0f) LimiterCoral else SignalEmerald
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Circular Goniometer Scope
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF090B0E))
                    .border(1.dp, ElevatedModule, CircleShape)
                    .padding(6.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val r = size.minDimension * 0.46f

                    // Outer & inner reference rings
                    drawCircle(
                        color = Color(0xFF1F2733),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.2f)
                    )
                    drawCircle(
                        color = Color(0xFF171D26),
                        radius = r * 0.5f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1f)
                    )

                    // L/R 45-degree diagonal axes + Mid/Side crosshairs
                    val diag = r * 0.7071f
                    drawLine(
                        color = Color(0xFF222A36),
                        start = Offset(cx - diag, cy - diag),
                        end = Offset(cx + diag, cy + diag),
                        strokeWidth = 1f
                    )
                    drawLine(
                        color = Color(0xFF222A36),
                        start = Offset(cx + diag, cy - diag),
                        end = Offset(cx - diag, cy + diag),
                        strokeWidth = 1f
                    )
                    drawLine(
                        color = Color(0xFF1A202A),
                        start = Offset(cx, cy - r),
                        end = Offset(cx, cy + r),
                        strokeWidth = 1f
                    )
                    drawLine(
                        color = Color(0xFF1A202A),
                        start = Offset(cx - r, cy),
                        end = Offset(cx + r, cy),
                        strokeWidth = 1f
                    )

                    // Lissajous stereo vector points
                    val count = telemetry.vectorPointsX.size
                    var prevPt: Offset? = null
                    for (i in 0 until count) {
                        val px = cx + telemetry.vectorPointsX[i].coerceIn(-1f, 1f) * r
                        val py = cy - telemetry.vectorPointsY[i].coerceIn(-1f, 1f) * r
                        val pt = Offset(px, py)
                        if (prevPt != null) {
                            drawLine(
                                color = traceColor.copy(alpha = 0.25f),
                                start = prevPt,
                                end = pt,
                                strokeWidth = 1.4f
                            )
                        }
                        drawCircle(
                            color = traceColor.copy(alpha = 0.85f),
                            radius = 2.1f,
                            center = pt
                        )
                        prevPt = pt
                    }
                }
            }

            // Phase Correlation & Peak Headroom Bars
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("-1", style = MaterialTheme.typography.labelSmall, color = LimiterCoral)
                        Text("PHASE CORR", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text("+1", style = MaterialTheme.typography.labelSmall, color = SignalEmerald)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF090B0E))
                            .border(1.dp, ElevatedModule, RoundedCornerShape(5.dp))
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val midX = size.width * 0.5f
                            val norm = ((phase + 1f) * 0.5f).coerceIn(0f, 1f)
                            val targetX = norm * size.width
                            val barColor = if (phase < 0f) LimiterCoral else SignalEmerald
                            drawLine(
                                color = Color(0xFF2B3544),
                                start = Offset(midX, 0f),
                                end = Offset(midX, size.height),
                                strokeWidth = 2f
                            )
                            val startX = minOf(midX, targetX)
                            val width = kotlin.math.abs(targetX - midX).coerceAtLeast(3f)
                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(startX, 1.5f),
                                size = Size(width, size.height - 3f),
                                cornerRadius = CornerRadius(3f, 3f)
                            )
                        }
                    }
                }

                // Input vs Output Peak Level Meters
                PeakMeterRow(label = "IN PEAK", db = telemetry.inputPeakDb, color = AcousticCyan)
                PeakMeterRow(
                    label = "OUT PEAK",
                    db = telemetry.outputPeakDb,
                    color = if (telemetry.limiterGainReductionDb > 0.2f) LimiterCoral else StudioAmber
                )
            }
        }
    }
}

@Composable
private fun PeakMeterRow(
    label: String,
    db: Float,
    color: Color
) {
    val norm = ((db + 48f) / 48f).coerceIn(0f, 1f)
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text(
                text = if (db <= -59f) "-inf" else String.format(Locale.US, "%.1f dB", db),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF090B0E))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(norm)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}
