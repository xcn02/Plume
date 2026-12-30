package com.example.features.voice

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

sealed interface VoiceRecorderState {
    data object Idle : VoiceRecorderState
    data class Recording(
        val elapsedMs: Long,
        val amplitudes: List<Float>
    ) : VoiceRecorderState

    data class Paused(
        val elapsedMs: Long,
        val amplitudes: List<Float>
    ) : VoiceRecorderState
}

class VoiceRecorderManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var tickerJob: Job? = null

    private var accumulatedMs: Long = 0L
    private var segmentStartMs: Long = 0L
    private val amplitudeHistory = ArrayDeque<Float>(MAX_AMPLITUDE_BARS)

    private val _state = MutableStateFlow<VoiceRecorderState>(VoiceRecorderState.Idle)
    val state: StateFlow<VoiceRecorderState> = _state.asStateFlow()

    private val recordingsDir: File
        get() = File(context.cacheDir, "voice_recordings").apply { mkdirs() }

    fun start(): Result<Unit> = runCatching {
        releaseInternal(deleteFile = true)
        val file = File(recordingsDir, "voice_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.setAudioSource(MediaRecorder.AudioSource.MIC)
        mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        mr.setAudioSamplingRate(44100)
        mr.setAudioEncodingBitRate(96000)
        mr.setOutputFile(file.absolutePath)
        mr.prepare()
        mr.start()

        recorder = mr
        outputFile = file
        accumulatedMs = 0L
        segmentStartMs = System.currentTimeMillis()
        amplitudeHistory.clear()
        _state.value = VoiceRecorderState.Recording(elapsedMs = 0L, amplitudes = emptyList())
        startTicker()
    }.onFailure {
        releaseInternal(deleteFile = true)
    }

    fun pause() {
        val mr = recorder ?: return
        if (_state.value !is VoiceRecorderState.Recording) return
        runCatching { mr.pause() }
        accumulatedMs += (System.currentTimeMillis() - segmentStartMs).coerceAtLeast(0L)
        tickerJob?.cancel()
        tickerJob = null
        _state.value = VoiceRecorderState.Paused(
            elapsedMs = accumulatedMs,
            amplitudes = amplitudeHistory.toList()
        )
    }

    fun resume() {
        val mr = recorder ?: return
        if (_state.value !is VoiceRecorderState.Paused) return
        runCatching { mr.resume() }
        segmentStartMs = System.currentTimeMillis()
        _state.value = VoiceRecorderState.Recording(
            elapsedMs = accumulatedMs,
            amplitudes = amplitudeHistory.toList()
        )
        startTicker()
    }

    fun discard() {
        releaseInternal(deleteFile = true)
        _state.value = VoiceRecorderState.Idle
    }

    fun stopAndSave(): Result<Pair<File, Long>> = runCatching {
        val mr = recorder ?: error("Enregistreur non initialisé")
        val file = outputFile ?: error("Fichier audio absent")
        val totalMs = when (_state.value) {
            is VoiceRecorderState.Recording -> accumulatedMs + (System.currentTimeMillis() - segmentStartMs).coerceAtLeast(0L)
            is VoiceRecorderState.Paused -> accumulatedMs
            VoiceRecorderState.Idle -> accumulatedMs
        }.coerceAtLeast(1L)

        tickerJob?.cancel()
        tickerJob = null
        runCatching { mr.stop() }
        runCatching { mr.release() }
        recorder = null
        outputFile = null
        amplitudeHistory.clear()
        _state.value = VoiceRecorderState.Idle
        require(file.exists() && file.length() > 0L) { "Fichier audio vide" }
        file to totalMs
    }.onFailure {
        releaseInternal(deleteFile = true)
        _state.value = VoiceRecorderState.Idle
    }

    fun release() {
        releaseInternal(deleteFile = true)
        _state.value = VoiceRecorderState.Idle
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val mr = recorder
                if (mr != null && _state.value is VoiceRecorderState.Recording) {
                    val rawAmp = runCatching { mr.maxAmplitude }.getOrDefault(0)
                    val normalized = (rawAmp / 16000f).coerceIn(0.08f, 1.0f)
                    if (amplitudeHistory.size >= MAX_AMPLITUDE_BARS) {
                        amplitudeHistory.removeFirst()
                    }
                    amplitudeHistory.addLast(normalized)
                    val elapsed = accumulatedMs + (System.currentTimeMillis() - segmentStartMs).coerceAtLeast(0L)
                    _state.value = VoiceRecorderState.Recording(
                        elapsedMs = elapsed,
                        amplitudes = amplitudeHistory.toList()
                    )
                }
                delay(80L)
            }
        }
    }

    private fun releaseInternal(deleteFile: Boolean) {
        tickerJob?.cancel()
        tickerJob = null
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        if (deleteFile) {
            runCatching { outputFile?.delete() }
        }
        outputFile = null
        amplitudeHistory.clear()
    }

    companion object {
        private const val MAX_AMPLITUDE_BARS = 36
    }
}
