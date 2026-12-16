import { useEffect, useRef, useState } from 'react'
import { CornerDownRight, Maximize2, Trash2 } from 'lucide-react'
import { tr } from './locale'
import type { NoteImage } from './images'

interface Props {
  image?: NoteImage
  url?: string
  widthPercent: number
  readOnly?: boolean
  onResize: (widthPercent: number) => void
  onShiftDown: () => void
  onOpenViewer: () => void
  onDelete: () => void
}

const HANDLES = ['nw', 'n', 'ne', 'e', 'se', 's', 'sw', 'w'] as const

export function WordImageBlock({
  image,
  url,
  widthPercent,
  readOnly,
  onResize,
  onShiftDown,
  onOpenViewer,
  onDelete,
}: Props) {
  const [selected, setSelected] = useState(false)
  const [liveWidth, setLiveWidth] = useState<number | null>(null)
  const containerRef = useRef<HTMLDivElement>(null)
  const dragRef = useRef<{
    pointerId: number
    startX: number
    startWidthPx: number
    parentWidthPx: number
    direction: number
  } | null>(null)

  const currentWidth = liveWidth ?? widthPercent

  useEffect(() => {
    if (!selected) return
    function onPointerDownOutside(event: PointerEvent) {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setSelected(false)
      }
    }
    window.addEventListener('pointerdown', onPointerDownOutside)
    return () => window.removeEventListener('pointerdown', onPointerDownOutside)
  }, [selected])

  function startResize(handle: typeof HANDLES[number], event: React.PointerEvent<HTMLSpanElement>) {
    if (readOnly) return
    event.preventDefault()
    event.stopPropagation()
    const wrapper = containerRef.current
    const parent = wrapper?.parentElement
    if (!wrapper || !parent) return
    const rect = wrapper.getBoundingClientRect()
    const parentRect = parent.getBoundingClientRect()
    const direction = handle.includes('w') ? -1 : 1
    dragRef.current = {
      pointerId: event.pointerId,
      startX: event.clientX,
      startWidthPx: rect.width,
      parentWidthPx: Math.max(120, parentRect.width),
      direction,
    }
    event.currentTarget.setPointerCapture(event.pointerId)
  }

  function moveResize(event: React.PointerEvent<HTMLSpanElement>) {
    const drag = dragRef.current
    if (!drag || drag.pointerId !== event.pointerId) return
    const delta = (event.clientX - drag.startX) * drag.direction
    const nextPx = drag.startWidthPx + delta
    const pct = Math.round(Math.max(25, Math.min(100, (nextPx / drag.parentWidthPx) * 100)))
    setLiveWidth(pct)
  }

  function endResize(event: React.PointerEvent<HTMLSpanElement>) {
    const drag = dragRef.current
    if (!drag || drag.pointerId !== event.pointerId) return
    dragRef.current = null
    if (liveWidth !== null) {
      onResize(liveWidth)
      setLiveWidth(null)
    }
  }

  return (
    <div
      ref={containerRef}
      className={`word-image-block ${selected ? 'selected' : ''}`}
      style={{ width: `${currentWidth}%` }}
      tabIndex={0}
      role="group"
      aria-label={tr('Image de la note')}
      onClick={event => {
        event.stopPropagation()
        if (readOnly) {
          onOpenViewer()
          return
        }
        if (selected) onOpenViewer()
        else setSelected(true)
      }}
      onKeyDown={event => {
        if (!selected || readOnly) return
        if (event.key === 'Enter') {
          event.preventDefault()
          onShiftDown()
        } else if (event.key === 'Delete' || event.key === 'Backspace') {
          event.preventDefault()
          onDelete()
        } else if (event.key === 'Escape') {
          event.preventDefault()
          setSelected(false)
        }
      }}
    >
      <div className="word-image-frame">
        {url ? (
          <img className="inline-note-image" src={url} alt={tr('Image de la note')} draggable={false} />
        ) : (
          <div className="image-missing">{tr('Image indisponible')}</div>
        )}
        {image && selected && <span className="word-image-pill">{currentWidth}%</span>}
        {!readOnly && selected && HANDLES.map(handle => (
          <span
            key={handle}
            className={`resize-handle handle-${handle}`}
            role="separator"
            aria-label={tr('Largeur dans le texte')}
            onPointerDown={event => startResize(handle, event)}
            onPointerMove={moveResize}
            onPointerUp={endResize}
            onPointerCancel={endResize}
            onClick={event => event.stopPropagation()}
          />
        ))}
      </div>
      {!readOnly && selected && (
        <div className="word-image-bar" onClick={event => event.stopPropagation()}>
          <button type="button" className="chip" onClick={onShiftDown}>
            <CornerDownRight size={14} />{tr('Ligne avant')}
          </button>
          <button type="button" className="chip" onClick={onOpenViewer}>
            <Maximize2 size={14} />{tr('Plein écran')}
          </button>
          <button type="button" className="chip danger-chip" onClick={onDelete}>
            <Trash2 size={14} />{tr('Supprimer')}
          </button>
        </div>
      )}
    </div>
  )
}
