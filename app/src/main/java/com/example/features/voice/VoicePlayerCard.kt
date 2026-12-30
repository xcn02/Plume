package com.example.features.voice

import android.media.MediaPlayer
import android.media.PlaybackParams
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.media.ImageAttachmentManager
import com.example.data.model.AudioBlock
import com.example.data.model.NoteAttachment
import com.example.ui.theme.LocalPlumeStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.crypto.SecretKey
import kotlin.math.abs

private val PlaybackSpeeds = listOf(1.0f, 1.5f, 2.0f)

@Composable
fun VoicePlayerCard(
    audioBlock: AudioBlock,
    attachment: NoteAttachment?,
    imageAttachmentManager: ImageAttachmentManager?,
    vaultKey: SecretKey?,
    readOnly: Boolean,
    isFocused: Boolean = false,
    onFocus: (() -> Unit)? = null,
    onTitleChange: ((String) -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalPlumeStrings.current
    val scope = rememberCoroutineScope()
    var isPlaying by remember(audioBlock.id) { mutableStateOf(false) }
    var mediaPlayer by remember(audioBlock.id) { mutableStateOf<MediaPlayer?>(null) }
    var currentPositionMs by remember(audioBlock.id) { mutableIntStateOf(0) }
    var actualDurationMs by remember(audioBlock.id) {
        mutableIntStateOf((attachment?.durationMs ?: audioBlock.durationMs).toInt().coerceAtLeast(0))
    }
    var speedIndex by remember(audioBlock.id) { mutableIntStateOf(0) }
    var isScrubbing by remember(audioBlock.id) { mutableStateOf(false) }
    var scrubFraction by remember(audioBlock.id) { mutableFloatStateOf(0f) }
    var showRenameDialog by remember(audioBlock.id) { mutableStateOf(false) }

    val displayTitle = audioBlock.title.ifBlank {
        audioBlock.filename.substringBeforeLast('.').ifBlank { strings.audioBlockLabel }
    }

    DisposableEffect(audioBlock.id) {
        onDispose {
            runCatching {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            }
            mediaPlayer = null
        }
    }

    LaunchedEffect(isPlaying, mediaPlayer) {
        while (isPlaying && mediaPlayer != null) {
            if (!isScrubbing) {
                runCatching {
                    mediaPlayer?.let { mp ->
                        currentPositionMs = mp.currentPosition.coerceAtLeast(0)
                        if (mp.duration > 0) actualDurationMs = mp.duration
                    }
                }
            }
            delay(120L)
        }
    }

    fun applySpeedToPlayer(player: MediaPlayer, speed: Float) {
        runCatching {
            player.playbackParams = PlaybackParams().setSpeed(speed)
        }
    }

    val totalMs = actualDurationMs.coerceAtLeast(1)
    val progress = if (isScrubbing) {
        scrubFraction
    } else if (actualDurationMs > 0) {
        (currentPositionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val waveformPattern = remember(audioBlock.id, audioBlock.filename) {
        val seed = (audioBlock.id + audioBlock.filename).hashCode()
        List(30) { i ->
            val v = abs(((seed * (i + 7)) xor (i * 97)) % 100) / 100f
            (0.22f + v * 0.78f).coerceIn(0.2f, 1f)
        }
    }

    fun formatDuration(ms: Int): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        return "%d:%02d".format(totalSec / 60, totalSec % 60)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(
            width = if (isFocused) 1.5.dp else 1.dp,
            color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = onFocus != null) { onFocus?.invoke() }
            .testTag("audio_block_${audioBlock.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Top row: Play/Pause, waveform/title + time, speed chip, delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = {
                        onFocus?.invoke()
                        val existing = mediaPlayer
                        if (isPlaying && existing != null) {
                            runCatching { existing.pause() }
                            isPlaying = false
                        } else if (existing != null) {
                            runCatching {
                                applySpeedToPlayer(existing, PlaybackSpeeds[speedIndex])
                                existing.start()
                            }
                            isPlaying = true
                        } else if (attachment != null && imageAttachmentManager != null) {
                            scope.launch {
                                val file = imageAttachmentManager.prepareAudioPlaybackFile(attachment, vaultKey)
                                    ?: return@launch
                                runCatching {
                                    val player = MediaPlayer().apply {
                                        setDataSource(file.absolutePath)
                                        setOnCompletionListener {
                                            isPlaying = false
                                            currentPositionMs = 0
                                        }
                                        prepare()
                                        if (duration > 0) actualDurationMs = duration
                                        applySpeedToPlayer(this, PlaybackSpeeds[speedIndex])
                                        start()
                                    }
                                    mediaPlayer = player
                                    isPlaying = true
                                }
                            }
                        }
                    },
                    enabled = attachment != null && imageAttachmentManager != null,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                        .testTag("audio_play_${audioBlock.id}")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .then(
                                    if (!readOnly && onTitleChange != null) {
                                        Modifier.clickable { showRenameDialog = true }
                                    } else Modifier
                                )
                        )
                        if (!readOnly && onTitleChange != null) {
                            IconButton(
                                onClick = { showRenameDialog = true },
                                modifier = Modifier.testTag("audio_rename_${audioBlock.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = strings.features.voiceRenameAction,
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    val activeBarColor = MaterialTheme.colorScheme.primary
                    val inactiveBarColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                    ) {
                        val slotW = size.width / waveformPattern.size
                        val barW = (slotW * 0.56f).coerceAtLeast(2.5f)
                        waveformPattern.forEachIndexed { idx, amp ->
                            val frac = (idx + 1).toFloat() / waveformPattern.size.toFloat()
                            val color = if (frac <= progress && (isPlaying || currentPositionMs > 0)) {
                                activeBarColor
                            } else {
                                inactiveBarColor
                            }
                            val h = (size.height * amp).coerceAtLeast(4.dp.toPx())
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(idx * slotW + (slotW - barW) / 2f, (size.height - h) / 2f),
                                size = Size(barW, h),
                                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                            )
                        }
                    }
                }

                // Speed toggle chip (1x, 1.5x, 2x)
                val speedLabel = when (PlaybackSpeeds[speedIndex]) {
                    1.5f -> "1.5×"
                    2.0f -> "2×"
                    else -> "1×"
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable {
                            speedIndex = (speedIndex + 1) % PlaybackSpeeds.size
                            mediaPlayer?.let { mp ->
                                if (isPlaying) applySpeedToPlayer(mp, PlaybackSpeeds[speedIndex])
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("audio_speed_${audioBlock.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = speedLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (!readOnly && onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("audio_delete_${audioBlock.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.deleteBlock,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Seek Slider & -5s / +5s / time / Share row
            Slider(
                value = progress,
                onValueChange = { next ->
                    isScrubbing = true
                    scrubFraction = next.coerceIn(0f, 1f)
                },
                onValueChangeFinished = {
                    val targetMs = (scrubFraction * totalMs).toInt().coerceIn(0, totalMs)
                    runCatching { mediaPlayer?.seekTo(targetMs) }
                    currentPositionMs = targetMs
                    isScrubbing = false
                },
                enabled = actualDurationMs > 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .testTag("audio_slider_${audioBlock.id}")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (actualDurationMs > 0) {
                        "${formatDuration(currentPositionMs)} / ${formatDuration(actualDurationMs)}"
                    } else {
                        strings.audioBlockLabel
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = {
                        val mp = mediaPlayer ?: return@IconButton
                        val nextPos = (mp.currentPosition - 5000).coerceAtLeast(0)
                        runCatching { mp.seekTo(nextPos) }
                        currentPositionMs = nextPos
                    },
                    enabled = mediaPlayer != null,
                    modifier = Modifier.testTag("audio_rew_${audioBlock.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Replay5,
                        contentDescription = "-5s",
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = {
                        val mp = mediaPlayer ?: return@IconButton
                        val nextPos = (mp.currentPosition + 5000).coerceAtMost(totalMs)
                        runCatching { mp.seekTo(nextPos) }
                        currentPositionMs = nextPos
                    },
                    enabled = mediaPlayer != null,
                    modifier = Modifier.testTag("audio_fwd_${audioBlock.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Forward5,
                        contentDescription = "+5s",
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (onShare != null) {
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.testTag("audio_share_${audioBlock.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = strings.shareAction,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showRenameDialog && onTitleChange != null) {
        var draftTitle by remember(displayTitle) { mutableStateOf(displayTitle) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(strings.features.voiceRenameAction) },
            text = {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    label = { Text(strings.features.voiceTitleHint) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onTitleChange(draftTitle.trim())
                        showRenameDialog = false
                    }
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}
