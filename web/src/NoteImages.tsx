import { local, tr } from './locale'
import { useEffect, useRef, useState, type RefObject } from 'react'
import {
  ChevronLeft, ChevronRight, Download, Image as ImageIcon, Plus, Share2,
  Trash2, X, ZoomIn, ZoomOut,
} from 'lucide-react'
import { makeImage, type NoteImage } from './images'

export function NoteImages({ images, onAdd, onDelete, onInsert, onError, onBeforePick, openRequest, inlineFiles, pickerRef }: {
  images: NoteImage[]
  onAdd?: (images: NoteImage[]) => void
  onDelete?: (image: NoteImage) => void
  onInsert?: (image: NoteImage) => void
  onError: (message: string) => void
  onBeforePick?: () => void
  openRequest?: { id: string }
  inlineFiles?: ReadonlySet<string>
  onResize?: (image: NoteImage, width: number) => void
  pickerRef: RefObject<HTMLInputElement | null>
}) {
  const dialog = useRef<HTMLDialogElement>(null)
  const [selected, setSelected] = useState<string>()
  const [busy, setBusy] = useState(false)
  const [zoom, setZoom] = useState(false)
  const available = images.filter(image => image.blob)
  const unplaced = images.filter(image => !inlineFiles?.has(image.filename))
  const index = available.findIndex(image => image.id === selected)
  const current = available[index]
  useEffect(() => { if (openRequest) { setSelected(openRequest.id); setZoom(false) } }, [openRequest])
  useEffect(() => {
    const element = dialog.current
    if (current && !element?.open) element?.showModal()
    if (!current && element?.open) element.close()
  }, [current])

  function navigate(step: number) {
    setSelected(available[(index + step + available.length) % available.length]?.id)
    setZoom(false)
  }

  function downloadCurrentImage(image: NoteImage) {
    if (!image.blob) return
    const url = URL.createObjectURL(image.blob)
    const link = document.createElement('a')
    link.href = url
    link.download = image.filename
    document.body.appendChild(link)
    link.click()
    link.remove()
    window.setTimeout(() => URL.revokeObjectURL(url), 1000)
  }

  async function shareCurrentImage(image: NoteImage) {
    if (!image.blob) return
    const file = new File([image.blob], image.filename, { type: image.mimeType || 'image/jpeg' })
    try {
      if (navigator.share && navigator.canShare?.({ files: [file] })) {
        await navigator.share({ files: [file], title: image.filename })
        return
      }
    } catch (error) {
      if (error instanceof DOMException && error.name === 'AbortError') return
    }
    try {
      if (navigator.clipboard && typeof ClipboardItem !== 'undefined') {
        await navigator.clipboard.write([new ClipboardItem({ [image.blob.type || 'image/png']: image.blob })])
        onError(tr('Image copiée dans le presse-papiers.'))
        return
      }
    } catch {
      // Fallback to download when ClipboardItem fails
    }
    downloadCurrentImage(image)
  }

  const sizeKb = current?.blob ? Math.max(1, Math.round((current.byteSize ?? current.blob.size) / 1024)) : 0
  const metaText = current
    ? current.width && current.height
      ? `${current.width}×${current.height} • ${sizeKb} ${local('Ko', 'KB', 'KB')}`
      : `${sizeKb} ${local('Ko', 'KB', 'KB')}`
    : ''

  return <section className="note-images" aria-label={tr("Images de la note")}>
    {onAdd && <button className="chip" disabled={busy} onMouseDown={event => event.preventDefault()} onClick={() => { onBeforePick?.(); pickerRef.current?.click() }}><Plus size={16} />{tr("Ajouter des images")}</button>}
    {onAdd && <input ref={pickerRef} hidden type="file" accept="image/jpeg,image/png,image/webp,image/gif" multiple
      onChange={async event => {
        const files = Array.from(event.currentTarget.files ?? [])
        event.currentTarget.value = ''
        setBusy(true)
        const added: NoteImage[] = []
        let error = ''
        try {
          for (const file of files) {
            try { added.push(await makeImage(file)) }
            catch (reason) { error = reason instanceof Error ? reason.message : tr("Image illisible.") }
          }
          if (added.length) onAdd(added)
          if (error) onError(error)
        } finally { setBusy(false) }
      }} />}
    {!!unplaced.length && <div className="image-grid">{unplaced.map((image, i) =>
      <div className="image-tile" key={image.filename}>
        {image.blob ? <button className="image-thumb" aria-label={`${tr("Agrandir l’image")} ${i + 1}`}
          onClick={() => { setZoom(false); setSelected(image.id) }}><ImageBlob blob={image.blob} /></button> :
          <span className="image-missing"><ImageIcon size={20} />{tr("Image indisponible")}</span>}
        {(onInsert || onDelete) && <div className="image-actions">
          {onInsert && <button className="chip" onMouseDown={event => event.preventDefault()} onClick={() => onInsert(image)}>{tr("Insérer dans le texte")}</button>}
          {onDelete && <button className="chip" aria-label={`${local("Retirer l’image", "Remove image", "Quitar imagen")} ${i + 1}`} onClick={() => onDelete(image)}><Trash2 size={16} /></button>}
        </div>}
      </div>
    )}</div>}
    <dialog className="image-viewer" aria-label={tr("Visionneuse")} ref={dialog} onClose={() => setSelected(undefined)}
      onKeyDown={event => {
        if (event.key === 'ArrowLeft' && available.length > 1) navigate(-1)
        if (event.key === 'ArrowRight' && available.length > 1) navigate(1)
        if (event.key === 'Escape') setSelected(undefined)
      }}>
      {current?.blob && <>
        <header className="viewer-topbar">
          <button autoFocus className="viewer-icon-btn" onClick={() => setSelected(undefined)} aria-label={tr("Fermer l’image")} title={tr("Fermer l’image")}>
            <X size={21} />
          </button>
          <div className="viewer-meta">
            <strong>{index + 1} / {available.length}</strong>
            <span>{metaText}</span>
          </div>
          <div className="viewer-tools">
            <button
              className="viewer-icon-btn"
              aria-pressed={zoom}
              aria-label={zoom ? tr("Réduire") : tr("Agrandir")}
              title={zoom ? tr("Réduire") : tr("Agrandir")}
              onClick={() => setZoom(!zoom)}
            >
              {zoom ? <ZoomOut size={20} /> : <ZoomIn size={20} />}
            </button>
            <button
              className="viewer-icon-btn"
              aria-label={tr("Télécharger l’image")}
              title={tr("Télécharger l’image")}
              onClick={() => downloadCurrentImage(current)}
            >
              <Download size={20} />
            </button>
            <button
              className="viewer-icon-btn"
              aria-label={tr("Partager l’image")}
              title={tr("Partager l’image")}
              onClick={() => void shareCurrentImage(current)}
            >
              <Share2 size={20} />
            </button>
          </div>
        </header>

        <div className="viewer-stage" onClick={() => setSelected(undefined)}>
          {available.length > 1 && (
            <button
              className="viewer-nav prev"
              onClick={event => { event.stopPropagation(); navigate(-1) }}
              aria-label={tr("Image précédente")}
            >
              <ChevronLeft size={26} />
            </button>
          )}
          <div className={`viewer-canvas${zoom ? ' zoomed' : ''}`} onClick={event => { event.stopPropagation(); setZoom(!zoom) }}>
            <ImageBlob blob={current.blob} />
          </div>
          {available.length > 1 && (
            <button
              className="viewer-nav next"
              onClick={event => { event.stopPropagation(); navigate(1) }}
              aria-label={tr("Image suivante")}
            >
              <ChevronRight size={26} />
            </button>
          )}
        </div>

        {((onInsert && !inlineFiles?.has(current.filename)) || onDelete) && (
          <footer className="viewer-bottombar">
            {onInsert && !inlineFiles?.has(current.filename) && (
              <button
                className="viewer-pill"
                onClick={() => { onInsert(current); setSelected(undefined) }}
              >
                {tr("Insérer dans le texte")}
              </button>
            )}
            {onDelete && (
              <button
                className="viewer-pill danger"
                onClick={() => { onDelete(current); if (available.length <= 1) setSelected(undefined) }}
              >
                <Trash2 size={16} />{tr("Supprimer")}
              </button>
            )}
          </footer>
        )}
      </>}
    </dialog>
  </section>
}

function ImageBlob({ blob }: { blob: Blob }) {
  const [source, setSource] = useState('')
  useEffect(() => {
    const url = URL.createObjectURL(blob)
    setSource(url)
    return () => URL.revokeObjectURL(url)
  }, [blob])
  return source ? <img src={source} alt={tr("Image de la note")} /> : null
}
