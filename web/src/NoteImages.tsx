import { useEffect, useRef, useState } from 'react'
import { ChevronLeft, ChevronRight, Image as ImageIcon, Plus, Trash2, X } from 'lucide-react'
import { makeImage, type NoteImage } from './images'

export function NoteImages({ images, onAdd, onDelete, onInsert, onError }: {
  images: NoteImage[]
  onAdd?: (images: NoteImage[]) => void
  onDelete?: (image: NoteImage) => void
  onInsert?: (image: NoteImage) => void
  onError: (message: string) => void
}) {
  const input = useRef<HTMLInputElement>(null)
  const dialog = useRef<HTMLDialogElement>(null)
  const [selected, setSelected] = useState<string>()
  const [busy, setBusy] = useState(false)
  const [zoom, setZoom] = useState(false)
  const available = images.filter(image => image.blob)
  const index = available.findIndex(image => image.id === selected)
  const current = available[index]
  useEffect(() => {
    const element = dialog.current
    if (current && !element?.open) element?.showModal()
    if (!current && element?.open) element.close()
  }, [current])

  function navigate(step: number) {
    setSelected(available[(index + step + available.length) % available.length]?.id)
    setZoom(false)
  }

  return <section className="note-images" aria-label="Images de la note">
    {onAdd && <button className="chip" disabled={busy} onClick={() => input.current?.click()}><Plus size={16} />Ajouter des images</button>}
    {onAdd && <input ref={input} hidden type="file" accept="image/jpeg,image/png,image/webp,image/gif" multiple
      onChange={async event => {
        const files = Array.from(event.currentTarget.files ?? [])
        event.currentTarget.value = ''
        setBusy(true)
        const added: NoteImage[] = []
        let error = ''
        try {
          for (const file of files) {
            try { added.push(await makeImage(file)) }
            catch (reason) { error = reason instanceof Error ? reason.message : 'Image illisible.' }
          }
          if (added.length) onAdd(added)
          if (error) onError(error)
        } finally { setBusy(false) }
      }} />}
    {!!images.length && <div className="image-grid">{images.map((image, i) =>
      <div className="image-tile" key={image.filename}>
        {image.blob ? <button className="image-thumb" aria-label={`Agrandir l’image ${i + 1}`}
          onClick={() => { setZoom(false); setSelected(image.id) }}><ImageBlob blob={image.blob} /></button> :
          <span className="image-missing"><ImageIcon size={20} />Image indisponible</span>}
        {(onInsert || onDelete) && <div className="image-actions">
          {onInsert && <button className="chip" onClick={() => onInsert(image)}>Insérer dans le texte</button>}
          {onDelete && <button className="chip" aria-label={`Retirer l’image ${i + 1}`} onClick={() => onDelete(image)}><Trash2 size={16} /></button>}
        </div>}
      </div>
    )}</div>}
    <dialog className="image-viewer" aria-label="Visionneuse" ref={dialog} onClose={() => setSelected(undefined)}
      onKeyDown={event => {
        if (event.key === 'ArrowLeft' && available.length > 1) navigate(-1)
        if (event.key === 'ArrowRight' && available.length > 1) navigate(1)
      }}>
      {current?.blob && <>
        <div className="viewer-actions">
          <button autoFocus className="chip" onClick={() => setSelected(undefined)} aria-label="Fermer l’image"><X size={20} /></button>
          {available.length > 1 && <>
            <button className="chip" onClick={() => navigate(-1)} aria-label="Image précédente"><ChevronLeft size={20} /></button>
            <span>{index + 1} / {available.length}</span>
            <button className="chip" onClick={() => navigate(1)} aria-label="Image suivante"><ChevronRight size={20} /></button>
          </>}
          <button className="chip" aria-pressed={zoom} onClick={() => setZoom(!zoom)}>{zoom ? 'Réduire' : 'Agrandir'}</button>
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
  return source ? <img src={source} alt="Image de la note" /> : null
}
