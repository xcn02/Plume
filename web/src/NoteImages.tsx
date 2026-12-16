import { local, tr } from './locale'
import { useEffect, useRef, useState, type RefObject } from 'react'
import { ChevronLeft, ChevronRight, Image as ImageIcon, Plus, Trash2, X } from 'lucide-react'
import { makeImage, type NoteImage } from './images'

export function NoteImages({ images, onAdd, onDelete, onInsert, onError, onBeforePick, openRequest, inlineFiles, onResize, pickerRef }: {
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
          {onDelete && <button className="chip" aria-label={`${local("Retirer l’image", "Remove image")} ${i + 1}`} onClick={() => onDelete(image)}><Trash2 size={16} /></button>}
        </div>}
      </div>
    )}</div>}
    <dialog className="image-viewer" aria-label={tr("Visionneuse")} ref={dialog} onClose={() => setSelected(undefined)}
      onKeyDown={event => {
        if (event.key === 'ArrowLeft' && available.length > 1) navigate(-1)
        if (event.key === 'ArrowRight' && available.length > 1) navigate(1)
      }}>
      {current?.blob && <>
        <div className="viewer-actions">
          <button autoFocus className="chip" onClick={() => setSelected(undefined)} aria-label={tr("Fermer l’image")}><X size={20} /></button>
          {available.length > 1 && <>
            <button className="chip" onClick={() => navigate(-1)} aria-label={tr("Image précédente")}><ChevronLeft size={20} /></button>
            <span>{index + 1} / {available.length}</span>
            <button className="chip" onClick={() => navigate(1)} aria-label={tr("Image suivante")}><ChevronRight size={20} /></button>
          </>}
          {inlineFiles?.has(current.filename) && onResize && <label className="image-width-control">
            {local("Largeur dans le texte", "Width in text")}
            <input aria-label={local("Largeur dans le texte", "Width in text")} type="range" min={30} max={100} step={5}
              value={current.displayWidthPercent ?? 92} onChange={event => onResize(current, Number(event.target.value))} />
          </label>}
          {inlineFiles?.has(current.filename) && onDelete && <button className="chip" aria-label={local("Retirer l’image", "Remove image")}
            onClick={() => { onDelete(current); setSelected(undefined) }}><Trash2 size={16} /></button>}
          <button className="chip" aria-pressed={zoom} onClick={() => setZoom(!zoom)}>{zoom ? tr("Réduire") : tr("Agrandir")}</button>
        </div>
        <div className={`viewer-canvas${zoom ? ' zoomed' : ''}`}><ImageBlob blob={current.blob} /></div>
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
