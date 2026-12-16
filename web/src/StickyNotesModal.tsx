import { useEffect, useRef, useState } from 'react'
import { Download, RefreshCw, StickyNote, X } from 'lucide-react'
import { tr } from './locale'
import {
  STICKY_NOTES_MAX_DB_BYTES, StickyNotesWalError, parseStickyNotesDb,
  type StickyNoteEntry, type StickyNoteImage,
} from './stickyNotes'

interface Props {
  open: boolean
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

export function StickyNotesModal({ open, onClose }: Props) {
  const fileInput = useRef<HTMLInputElement>(null)
  const [file, setFile] = useState<File | null>(null)
  const [loading, setLoading] = useState(false)
  const [notes, setNotes] = useState<StickyNoteEntry[] | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [expanded, setExpanded] = useState<{ image: StickyNoteImage; url: string } | null>(null)

  async function loadDatabase(target: File) {
    setLoading(true)
    setError(null)
    try {
      if (target.size > STICKY_NOTES_MAX_DB_BYTES) {
        throw new Error('Too large')
      }
      const buffer = await target.arrayBuffer()
      const parsed = parseStickyNotesDb(buffer)
      setNotes(parsed)
    } catch (reason) {
      setNotes(null)
      if (reason instanceof StickyNotesWalError) {
        setError(tr('Cette base utilise un journal WAL. Choisis une sauvegarde SQLite autonome pour cet essai.'))
      } else {
        setError(tr('Impossible de lire ce fichier. Vérifie qu’il s’agit bien d’une base Notes.db valide (64 Mio max).'))
      }
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    return () => {
      if (expanded?.url) URL.revokeObjectURL(expanded.url)
    }
  }, [expanded])

  if (!open) return null

  return (
    <>
      <div className="comparison-backdrop" onClick={onClose}>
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
            <button type="button" className="icon-button" aria-label={tr('Fermer')} onClick={onClose}>
              <X size={18} />
            </button>
          </div>

          <input
            ref={fileInput}
            hidden
            type="file"
            accept=".db,.sqlite,.sqlite3,*/*"
            onChange={event => {
              const selected = event.currentTarget.files?.[0] ?? null
              event.currentTarget.value = ''
              if (!selected) return
              setFile(selected)
              void loadDatabase(selected)
            }}
          />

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

          {!file && !loading && !error && (
            <p className="subtle">
              {tr('Sélectionne un fichier Notes.db exporté depuis Simple Sticky Notes pour le consulter en lecture seule.')}
            </p>
          )}
          {loading && <p className="subtle">{tr('Chargement de la base…')}</p>}
          {error && <p className="storage-error">{error}</p>}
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
