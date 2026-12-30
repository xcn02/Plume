package com.example.features.voice

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalPlumeStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceRecordingSheet(
    state: VoiceRecorderState,
    onPauseOrResume: () -> Unit,
    onDiscard: () -> Unit,
    onStopAndSave: () -> Unit,
    onAddAudioFileInstead: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isPaused = state is VoiceRecorderState.Paused
    val elapsedMs = when (state) {
        is VoiceRecorderState.Recording -> state.elapsedMs
        is VoiceRecorderState.Paused -> state.elapsedMs
        VoiceRecorderState.Idle -> 0L
    }
    val amplitudes = when (state) {
        is VoiceRecorderState.Recording -> state.amplitudes
        is VoiceRecorderState.Paused -> state.amplitudes
        VoiceRecorderState.Idle -> emptyList()
    }

    val totalSec = (elapsedMs / 1000L).coerceAtLeast(0L)
    val timeText = "%d:%02d".format(totalSec / 60L, totalSec % 60L)

    val pulseTransition = rememberInfiniteTransition(label = "voice_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    ModalBottomSheet(
        onDismissRequest = onDiscard,
        sheetState = sheetState,
        modifier = Modifier.testTag("voice_recording_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Status + Timer row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .alpha(if (isPaused) 0.45f else pulseAlpha)
                        .background(Color(0xFFE53935))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (isPaused) strings.features.voicePausedLabel else strings.features.voiceRecordingLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("voice_recording_timer")
                )
            }

            // Live Waveform Visualizer
            val barColor = MaterialTheme.colorScheme.primary
            val baseLineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
            ) {
                val totalSlots = 36
                val slotWidth = size.width / totalSlots
                val barWidth = (slotWidth * 0.56f).coerceAtLeast(3f)
                val centerY = size.height / 2f
                val activeCount = amplitudes.size.coerceAtMost(totalSlots)
                val emptySlots = totalSlots - activeCount

                for (i in 0 until totalSlots) {
                    val x = i * slotWidth + (slotWidth - barWidth) / 2f
                    if (i < emptySlots) {
                        val dashH = 3.dp.toPx()
                        drawRoundRect(
                            color = baseLineColor,
                            topLeft = Offset(x, centerY - dashH / 2f),
                            size = Size(barWidth, dashH),
                            cornerRadius = CornerRadius(dashH / 2f, dashH / 2f)
                        )
                    } else {
                        val amp = amplitudes[i - emptySlots].coerceIn(0.1f, 1f)
                        val barH = (size.height * 0.88f * amp).coerceAtLeast(6.dp.toPx())
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(x, centerY - barH / 2f),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                        )
                    }
                }
            }

            Text(
                text = strings.features.voiceOfflineHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            TextButton(
                onClick = onAddAudioFileInstead,
                modifier = Modifier.testTag("voice_add_file_instead_btn")
            ) {
                Text(strings.features.addAudioFileInsteadAction)
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onDiscard,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("voice_discard_btn")
                ) {
                    Text(strings.features.voiceDiscardAction)
                }
                FilledTonalButton(
                    onClick = onPauseOrResume,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("voice_pause_btn")
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = null,
                        tint = Color(0xFFE53935),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isPaused) strings.features.voiceResumeAction else strings.features.voicePauseAction
                    )
                }
            }

            Button(
                onClick = onStopAndSave,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("voice_stop_save_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.features.voiceStopAndSaveAction)
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
