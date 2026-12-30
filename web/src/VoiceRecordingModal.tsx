import { useCallback, useEffect, useRef, useState } from 'react'
import { Mic, Pause, Play, Square, Trash2, Upload, X } from 'lucide-react'
import { makeAudio, type NoteAttachment } from './images'
import { tr } from './locale'

export interface VoiceRecordingModalProps {
  onSave: (audio: NoteAttachment) => Promise<void> | void
  onImportAudioFile: () => void
  onClose: () => void
}

type RecordState = 'idle' | 'recording' | 'paused' | 'saving' | 'error'

function formatDuration(ms: number): string {
  const totalSec = Math.max(0, Math.floor(ms / 1000))
  const hours = Math.floor(totalSec / 3600)
  const mins = Math.floor((totalSec % 3600) / 60)
  const secs = totalSec % 60
  if (hours > 0) {
    return `${hours}:${String(mins).padStart(2, '0')}:${String(secs).padStart(2, '0')}`
  }
  return `${mins}:${String(secs).padStart(2, '0')}`
}

function pickSupportedAudioMime(): string {
  if (typeof MediaRecorder === 'undefined') return ''
  const candidates = [
    'audio/webm;codecs=opus',
    'audio/webm',
    'audio/mp4',
    'audio/ogg;codecs=opus',
    'audio/ogg',
  ]
  return candidates.find(type => MediaRecorder.isTypeSupported(type)) ?? ''
}

export function VoiceRecordingModal({
  onSave,
  onImportAudioFile,
  onClose,
}: VoiceRecordingModalProps) {
  const [state, setState] = useState<RecordState>('idle')
  const [elapsedMs, setElapsedMs] = useState<number>(0)
  const [error, setError] = useState<string>('')
  const [levels, setLevels] = useState<number[]>(() => Array.from({ length: 28 }, () => 0.12))

  const streamRef = useRef<MediaStream | null>(null)
  const recorderRef = useRef<MediaRecorder | null>(null)
  const chunksRef = useRef<Blob[]>([])
  const audioCtxRef = useRef<AudioContext | null>(null)
  const analyserRef = useRef<AnalyserNode | null>(null)
  const rafRef = useRef<number | null>(null)
  const timerRef = useRef<number | null>(null)
  const startedAtRef = useRef<number>(0)
  const accumulatedMsRef = useRef<number>(0)
  const discardedRef = useRef<boolean>(false)
  const savingDurationRef = useRef<number>(0)

  const stopResources = useCallback(() => {
    if (rafRef.current !== null) {
      window.cancelAnimationFrame(rafRef.current)
      rafRef.current = null
    }
    if (timerRef.current !== null) {
      window.clearInterval(timerRef.current)
      timerRef.current = null
    }
    if (audioCtxRef.current) {
      audioCtxRef.current.close().catch(() => undefined)
      audioCtxRef.current = null
    }
    analyserRef.current = null
    if (streamRef.current) {
      streamRef.current.getTracks().forEach(track => track.stop())
      streamRef.current = null
    }
  }, [])

  useEffect(() => {
    return () => {
      discardedRef.current = true
      if (recorderRef.current && recorderRef.current.state !== 'inactive') {
        try { recorderRef.current.stop() } catch { /* ignore */ }
      }
      stopResources()
    }
  }, [stopResources])

  const startMeterLoop = useCallback(() => {
    const analyser = analyserRef.current
    if (!analyser) return
    const buffer = new Uint8Array(analyser.frequencyBinCount)
    let frameCount = 0
    const tick = () => {
      frameCount++
      if (frameCount % 3 === 0) {
        analyser.getByteTimeDomainData(buffer)
        let peak = 0
        for (let i = 0; i < buffer.length; i++) {
          const v = Math.abs(buffer[i] - 128) / 128
          if (v > peak) peak = v
        }
        const level = Math.max(0.08, Math.min(1, peak * 2.4))
        setLevels(prev => [...prev.slice(1), level])
      }
      rafRef.current = window.requestAnimationFrame(tick)
    }
    rafRef.current = window.requestAnimationFrame(tick)
  }, [])

  const startTimer = useCallback(() => {
    if (timerRef.current !== null) window.clearInterval(timerRef.current)
    startedAtRef.current = Date.now()
    timerRef.current = window.setInterval(() => {
      setElapsedMs(accumulatedMsRef.current + (Date.now() - startedAtRef.current))
    }, 120)
  }, [])

  const handleStart = async () => {
    setError('')
    discardedRef.current = false
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === 'undefined') {
      setState('error')
      setError(tr('L’enregistrement audio n’est pas disponible sur ce navigateur. Importe un fichier audio à la place.'))
      return
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
      streamRef.current = stream
      const mime = pickSupportedAudioMime()
      const recorder = mime ? new MediaRecorder(stream, { mimeType: mime }) : new MediaRecorder(stream)
      recorderRef.current = recorder
      chunksRef.current = []

      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext
      if (AudioCtx) {
        const ctx = new AudioCtx()
        const source = ctx.createMediaStreamSource(stream)
        const analyser = ctx.createAnalyser()
        analyser.fftSize = 256
        source.connect(analyser)
        audioCtxRef.current = ctx
        analyserRef.current = analyser
      }

      recorder.ondataavailable = event => {
        if (event.data && event.data.size > 0) chunksRef.current.push(event.data)
      }

      recorder.onstop = async () => {
        const finalDurationMs = savingDurationRef.current
        stopResources()
        if (discardedRef.current) return
        const resolvedMime = recorder.mimeType || mime || 'audio/webm'
        const ext = resolvedMime.includes('mp4') ? 'm4a' : resolvedMime.includes('ogg') ? 'ogg' : 'webm'
        const blob = new Blob(chunksRef.current, { type: resolvedMime.split(';')[0] })
        if (!blob.size) {
          setState('error')
          setError(tr('L’enregistrement est vide.'))
          return
        }
        try {
          const file = new File([blob], `voice_${Date.now()}.${ext}`, { type: blob.type })
          const attachment = await makeAudio(file)
          const enriched: NoteAttachment = {
            ...attachment,
            durationMs: attachment.durationMs || finalDurationMs,
          }
          await onSave(enriched)
        } catch (err) {
          setState('error')
          setError(err instanceof Error ? err.message : tr('Impossible d’enregistrer la note vocale.'))
        }
      }

      accumulatedMsRef.current = 0
      setElapsedMs(0)
      recorder.start(200)
      setState('recording')
      startTimer()
      startMeterLoop()
    } catch {
      stopResources()
      setState('error')
      setError(tr('Accès au microphone refusé ou indisponible. Vérifie les autorisations ou importe un fichier audio.'))
    }
  }

  const handlePauseToggle = () => {
    const recorder = recorderRef.current
    if (!recorder) return
    if (state === 'recording' && recorder.state === 'recording') {
      recorder.pause()
      accumulatedMsRef.current += Date.now() - startedAtRef.current
      if (timerRef.current !== null) {
        window.clearInterval(timerRef.current)
        timerRef.current = null
      }
      if (rafRef.current !== null) {
        window.cancelAnimationFrame(rafRef.current)
        rafRef.current = null
      }
      setElapsedMs(accumulatedMsRef.current)
      setState('paused')
    } else if (state === 'paused' && recorder.state === 'paused') {
      recorder.resume()
      setState('recording')
      startTimer()
      startMeterLoop()
    }
  }

  const handleDiscard = () => {
    discardedRef.current = true
    if (recorderRef.current && recorderRef.current.state !== 'inactive') {
      try { recorderRef.current.stop() } catch { /* ignore */ }
    }
    stopResources()
    onClose()
  }

  const handleStopAndSave = () => {
    const recorder = recorderRef.current
    if (!recorder || state === 'saving') return
    if (state === 'recording') {
      accumulatedMsRef.current += Date.now() - startedAtRef.current
    }
    savingDurationRef.current = accumulatedMsRef.current
    discardedRef.current = false
    setState('saving')
    if (recorder.state !== 'inactive') {
      recorder.stop()
    }
  }

  return (
    <div className="modal-backdrop voice-modal-backdrop" role="dialog" aria-modal="true" aria-label={tr('Note vocale')}>
      <div className="voice-sheet">
        <div className="voice-sheet-head">
          <div className="voice-status-badge">
            <span className={`voice-status-dot${state === 'recording' ? ' live' : state === 'paused' ? ' paused' : ''}`} />
            <span>
              {state === 'recording'
                ? tr('Enregistrement')
                : state === 'paused'
                  ? tr('En pause')
                  : state === 'saving'
                    ? tr('Enregistrement…')
                    : tr('Note vocale')}
            </span>
          </div>
          <span className="voice-timer" data-testid="voice_timer">{formatDuration(elapsedMs)}</span>
          <button
            type="button"
            className="icon-button"
            onClick={handleDiscard}
            disabled={state === 'saving'}
            aria-label={tr('Fermer')}
            data-testid="voice_close_button"
          >
            <X size={18} />
          </button>
        </div>

        <div className="voice-waveform" aria-hidden="true">
          {levels.map((level, index) => (
            <span
              key={index}
              className={`voice-wave-bar${state === 'recording' ? ' live' : ''}`}
              style={{ height: `${Math.round(level * 100)}%` }}
            />
          ))}
        </div>

        {error && <p className="inline-error voice-error">{error}</p>}

        <p className="muted voice-hint">{tr('Enregistrement local hors-ligne. Aucun audio n’est envoyé vers un service externe.')}</p>

        <div className="voice-sheet-links">
          <button
            type="button"
            className="link-button"
            onClick={() => {
              handleDiscard()
              onImportAudioFile()
            }}
            data-testid="voice_import_fallback_button"
          >
            <Upload size={15} />
            <span>{tr('Importer un fichier audio à la place')}</span>
          </button>
        </div>

        <div className="voice-sheet-actions">
          {state === 'idle' || state === 'error' ? (
            <>
              <button
                type="button"
                className="secondary-button"
                onClick={handleDiscard}
                data-testid="voice_cancel_button"
              >
                {tr('Annuler')}
              </button>
              <button
                type="button"
                className="primary-button voice-record-start"
                onClick={handleStart}
                data-testid="voice_start_button"
              >
                <Mic size={18} />
                <span>{tr('Commencer l’enregistrement')}</span>
              </button>
            </>
          ) : (
            <>
              <button
                type="button"
                className="secondary-button"
                onClick={handleDiscard}
                disabled={state === 'saving'}
                data-testid="voice_discard_button"
              >
                <Trash2 size={16} />
                <span>{tr('Supprimer')}</span>
              </button>
              <button
                type="button"
                className="secondary-button"
                onClick={handlePauseToggle}
                disabled={state === 'saving'}
                data-testid="voice_pause_button"
              >
                {state === 'paused' ? <Play size={16} /> : <Pause size={16} />}
                <span>{state === 'paused' ? tr('Reprendre') : tr('Pause')}</span>
              </button>
              <button
                type="button"
                className="primary-button"
                onClick={handleStopAndSave}
                disabled={state === 'saving'}
                data-testid="voice_stop_save_button"
              >
                <Square size={14} />
                <span>{tr('Arrêter et enregistrer')}</span>
              </button>
            </>
          )}
        </div>
      </div>
    </div>
  )
}
