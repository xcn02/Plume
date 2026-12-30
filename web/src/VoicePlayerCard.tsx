import { useEffect, useRef, useState } from 'react'
import { Download, Pause, Play, RotateCcw, RotateCw, Trash2 } from 'lucide-react'
import { tr } from './locale'

export interface VoicePlayerCardProps {
  url?: string
  title: string
  filename: string
  durationMs?: number
  readOnly?: boolean
  onTitleChange?: (next: string) => void
  onDelete?: () => void
}

const SPEEDS = [1, 1.5, 2]

function formatMs(ms: number): string {
  const safe = Math.max(0, Math.floor(ms / 1000))
  const min = Math.floor(safe / 60)
  const sec = safe % 60
  return `${min}:${String(sec).padStart(2, '0')}`
}

export function VoicePlayerCard({
  url,
  title,
  filename,
  durationMs = 0,
  readOnly = false,
  onTitleChange,
  onDelete,
}: VoicePlayerCardProps) {
  const audioRef = useRef<HTMLAudioElement | null>(null)
  const [playing, setPlaying] = useState(false)
  const [currentMs, setCurrentMs] = useState(0)
  const [totalMs, setTotalMs] = useState(durationMs)
  const [speedIndex, setSpeedIndex] = useState(0)

  useEffect(() => {
    setTotalMs(prev => (prev > 0 ? prev : durationMs))
  }, [durationMs])

  useEffect(() => {
    const audio = audioRef.current
    if (!audio) return
    audio.playbackRate = SPEEDS[speedIndex]
  }, [speedIndex])

  useEffect(() => {
    setPlaying(false)
    setCurrentMs(0)
  }, [url])

  const togglePlay = () => {
    const audio = audioRef.current
    if (!audio || !url) return
    if (playing) {
      audio.pause()
      setPlaying(false)
    } else {
      audio.play().then(() => setPlaying(true)).catch(() => setPlaying(false))
    }
  }

  const seekBy = (deltaMs: number) => {
    const audio = audioRef.current
    if (!audio || !url) return
    const targetSec = Math.max(0, Math.min(audio.duration || totalMs / 1000 || 0, audio.currentTime + deltaMs / 1000))
    audio.currentTime = targetSec
    setCurrentMs(targetSec * 1000)
  }

  const handleRangeChange = (value: number) => {
    const audio = audioRef.current
    setCurrentMs(value)
    if (audio && Number.isFinite(audio.duration)) {
      audio.currentTime = value / 1000
    }
  }

  const cycleSpeed = () => {
    setSpeedIndex(idx => (idx + 1) % SPEEDS.length)
  }

  const handleDownload = () => {
    if (!url) return
    const link = document.createElement('a')
    link.href = url
    link.download = filename
    link.click()
  }

  return (
    <div className="voice-player-card" data-testid="voice_player_card">
      {url && (
        <audio
          ref={audioRef}
          src={url}
          preload="metadata"
          onLoadedMetadata={e => {
            const d = e.currentTarget.duration
            if (Number.isFinite(d) && d > 0) setTotalMs(Math.round(d * 1000))
          }}
          onTimeUpdate={e => {
            setCurrentMs(Math.round(e.currentTarget.currentTime * 1000))
          }}
          onEnded={() => {
            setPlaying(false)
            setCurrentMs(0)
          }}
          onPause={() => setPlaying(false)}
          onPlay={() => setPlaying(true)}
        />
      )}

      <div className="voice-player-top">
        <button
          type="button"
          className="voice-play-btn"
          onClick={togglePlay}
          disabled={!url}
          aria-label={playing ? tr('Pause') : tr('Lire')}
          data-testid="voice_player_toggle"
        >
          {playing ? <Pause size={18} /> : <Play size={18} />}
        </button>

        <div className="voice-player-main">
          {readOnly || !onTitleChange ? (
            <strong className="voice-player-title">{title.trim() || filename}</strong>
          ) : (
            <input
              type="text"
              className="voice-player-title-input"
              value={title}
              onChange={e => onTitleChange(e.target.value)}
              placeholder={tr('Note vocale')}
              aria-label={tr('Titre de la note vocale')}
              data-testid="voice_player_title_input"
            />
          )}

          {url ? (
            <div className="voice-player-seek-row">
              <span className="voice-time">{formatMs(currentMs)}</span>
              <input
                type="range"
                className="voice-seek-slider"
                min={0}
                max={Math.max(1000, totalMs)}
                step={100}
                value={Math.min(currentMs, Math.max(1000, totalMs))}
                onChange={e => handleRangeChange(Number(e.target.value))}
                aria-label={tr('Position de lecture')}
              />
              <span className="voice-time">{formatMs(totalMs)}</span>
            </div>
          ) : (
            <span className="muted voice-missing">{tr('Fichier audio indisponible')} ({filename})</span>
          )}
        </div>
      </div>

      <div className="voice-player-controls">
        <div className="voice-player-skip-group">
          <button
            type="button"
            className="chip-btn"
            onClick={() => seekBy(-5000)}
            disabled={!url}
            aria-label={tr('Reculer de 5 secondes')}
          >
            <RotateCcw size={14} />
            <span>-5s</span>
          </button>
          <button
            type="button"
            className="chip-btn"
            onClick={() => seekBy(5000)}
            disabled={!url}
            aria-label={tr('Avancer de 5 secondes')}
          >
            <RotateCw size={14} />
            <span>+5s</span>
          </button>
          <button
            type="button"
            className="chip-btn"
            onClick={cycleSpeed}
            disabled={!url}
            aria-label={tr('Vitesse de lecture')}
            data-testid="voice_player_speed"
          >
            {SPEEDS[speedIndex]}×
          </button>
        </div>

        <div className="voice-player-util-group">
          {url && (
            <button
              type="button"
              className="icon-button"
              onClick={handleDownload}
              title={tr('Télécharger')}
              aria-label={tr('Télécharger')}
            >
              <Download size={16} />
            </button>
          )}
          {!readOnly && onDelete && (
            <button
              type="button"
              className="icon-button"
              onClick={onDelete}
              title={tr('Supprimer')}
              aria-label={tr('Supprimer')}
              data-testid="voice_player_delete"
            >
              <Trash2 size={16} />
            </button>
          )}
        </div>
      </div>
    </div>
  )
}
