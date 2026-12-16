import { useEffect, useRef, useState, type RefObject } from 'react'
import { Download, RefreshCw, StickyNote, X } from 'lucide-react'
import { tr } from './locale'
import {
  STICKY_NOTES_MAX_DB_BYTES,
  type StickyNoteEntry, type StickyNoteImage,
} from './stickyNotes'

interface Props {
  open: boolean
  fileInput: RefObject<HTMLInputElement | null>
  onOpen: () => void
  onClose: () => void
}

function StickyImageThumb({ image, onEnlarge }: { image: StickyNoteImage; onEnlarge: (img: StickyNoteImage) => void }) {
  const [url, setUrl] = useState('')
  useEffect(() => {
    const objectUrl = URL.createObjectURL(new Blob([image.bytes], { type: image.mimeType }))
    setUrl(objectUrl)
    return () => URL.revokeObjectURL(objectUrl)
  }, [image])
  if (!url) return null
  return (
    <button
      type="button"
      className="sticky-note-thumb"
      aria-label={tr('Agrandir l’image')}
      onClick={() => onEnlarge(image)}
    >
      <img src={url} alt={tr('Image de la note')} />
    </button>
  )
}

export function StickyNotesModal({ open, onOpen, onClose, fileInput }: Props) {
  const scan = useRef<{ worker: Worker; timer: number } | null>(null)
  const operation = useRef(0)
  const [file, setFile] = useState<File | null>(null)
  const [loading, setLoading] = useState(false)
  const [notes, setNotes] = useState<StickyNoteEntry[] | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [expanded, setExpanded] = useState<{ image: StickyNoteImage; url: string } | null>(null)

  function stopScan() {
    operation.current++
    if (!scan.current) return
    window.clearTimeout(scan.current.timer)
    scan.current.worker.terminate()
    scan.current = null
  }

  function closeReader() {
    stopScan()
    setLoading(false)
    setFile(null)
    setNotes(null)
    setError(null)
    setExpanded(null)
    onClose()
  }

  async function loadDatabase(target: File) {
    stopScan()
    const request = operation.current
    setLoading(true)
    setNotes(null)
    setError(null)
    const failed = () => {
      stopScan()
      setLoading(false)
      setError(tr('Impossible de lire ce fichier. Vérifie qu’il s’agit bien d’une base Notes.db valide (64 Mio max).'))
    }
    try {
      if (target.size > STICKY_NOTES_MAX_DB_BYTES) { failed(); return }
      const bytes = await target.arrayBuffer()
      if (operation.current !== request) return
      const worker = new Worker(new URL('./stickyNotes.worker.ts', import.meta.url), { type: 'module' })
      scan.current = { worker, timer: window.setTimeout(failed, 15_000) }
      worker.onerror = failed
      worker.onmessage = ({ data }: MessageEvent<{ notes?: StickyNoteEntry[]; wal?: boolean }>) => {
        if (operation.current !== request) return
        stopScan()
        setLoading(false)
        if (data.notes) setNotes(data.notes)
        else if (data.wal) setError(tr('Cette base utilise un journal WAL. Choisis une sauvegarde SQLite autonome pour cet essai.'))
        else failed()
      }
      worker.postMessage(bytes, [bytes])
    } catch {
      if (operation.current === request) failed()
    }
  }

  useEffect(() => stopScan, [])

  useEffect(() => {
    return () => {
      if (expanded?.url) URL.revokeObjectURL(expanded.url)
    }
  }, [expanded])

  const picker = (
    <input
      ref={fileInput}
      hidden
      type="file"
      accept=".db,.sqlite,.sqlite3,application/vnd.sqlite3"
      onChange={event => {
        const selected = event.currentTarget.files?.[0]
        event.currentTarget.value = ''
        if (!selected) return
        onOpen()
        setFile(selected)
        void loadDatabase(selected)
      }}
    />
  )

  if (!open) return picker

  return (
    <>
      {picker}
      <div className="comparison-backdrop" onClick={closeReader}>
        <section
          className="setting-card sticky-notes-modal"
          role="dialog"
          aria-modal="true"
          aria-label="Simple Sticky Notes"
          onClick={event => event.stopPropagation()}
        >
          <div className="modal-header">
            <div className="modal-title-row">
              <StickyNote size={19} />
              <div>
                <h2>Simple Sticky Notes</h2>
                <p className="subtle">{tr('Lecture seule')}{file ? ` · ${file.name}` : ''}</p>
              </div>
            </div>
            <button type="button" className="icon-button" aria-label={tr('Fermer')} onClick={closeReader}>
              <X size={18} />
            </button>
          </div>

          <div className="setting-actions">
            <button type="button" className="soft-button" disabled={loading} onClick={() => fileInput.current?.click()}>
              <StickyNote size={17} />{tr('Ouvrir Notes.db (Simple Sticky Notes)')}
            </button>
            {file && (
              <button type="button" className="chip" disabled={loading} onClick={() => void loadDatabase(file)}>
                <RefreshCw size={15} />{tr('Actualiser')}
              </button>
            )}
          </div>

          {loading && <p className="subtle" role="status">{tr('Chargement de la base…')}</p>}
          {error && <p className="storage-error" role="alert">{error}</p>}
          {!loading && !error && notes && notes.length === 0 && (
            <p className="subtle">{tr('Aucune note active.')}</p>
          )}
          {!loading && !error && notes && notes.length > 0 && (
            <div className="vault-list">
              {notes.map((entry, idx) => (
                <article key={idx} className="sticky-note-card">
                  <strong>{entry.title.trim() || tr('Sans titre')}</strong>
                  {entry.text.trim() && <pre>{entry.text}</pre>}
                  {entry.images.length > 0 && (
                    <div className="sticky-note-thumbs">
                      {entry.images.map((img, imgIdx) => (
                        <StickyImageThumb
                          key={imgIdx}
                          image={img}
                          onEnlarge={chosen => {
                            if (expanded?.url) URL.revokeObjectURL(expanded.url)
                            const url = URL.createObjectURL(new Blob([chosen.bytes], { type: chosen.mimeType }))
                            setExpanded({ image: chosen, url })
                          }}
                        />
                      ))}
                    </div>
                  )}
                </article>
              ))}
            </div>
          )}
        </section>
      </div>

      {expanded && (
        <div
          className="image-viewer"
          role="dialog"
          aria-modal="true"
          aria-label={tr('Image de la note')}
          style={{ display: 'grid', zIndex: 20 }}
          onClick={() => {
            URL.revokeObjectURL(expanded.url)
            setExpanded(null)
          }}
        >
          <header className="viewer-topbar" onClick={event => event.stopPropagation()}>
            <button
              type="button"
              className="viewer-icon-btn"
              aria-label={tr('Fermer l’image')}
              onClick={() => {
                URL.revokeObjectURL(expanded.url)
                setExpanded(null)
              }}
            >
              <X size={21} />
            </button>
            <div className="viewer-meta">
              <strong>Simple Sticky Notes</strong>
            </div>
            <div className="viewer-tools">
              <a
                className="viewer-icon-btn"
                href={expanded.url}
                download={`sticky_note.${expanded.image.mimeType === 'image/png' ? 'png' : 'jpg'}`}
                aria-label={tr('Télécharger l’image')}
                title={tr('Télécharger l’image')}
              >
                <Download size={20} />
              </a>
            </div>
          </header>
          <div className="viewer-stage">
            <div className="viewer-canvas" onClick={event => event.stopPropagation()}>
              <img src={expanded.url} alt={tr('Image de la note')} />
            </div>
          </div>
        </div>
      )}
    </>
  )
}
