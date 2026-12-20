import { useEffect, useRef, useState } from 'react'
import { Copy, CornerDownRight, Maximize2, Scissors, Trash2 } from 'lucide-react'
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
  onCopy?: () => void
  onCut?: () => void
  onPasteClipboard?: (data: DataTransfer | null) => boolean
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
  onCopy,
  onCut,
  onPasteClipboard,
}: Props) {
  const [selected, setSelected] = useState(false)
  const [liveWidth, setLiveWidth] = useState<number | null>(null)
  const containerRef = useRef<HTMLDivElement>(null)
  const lastClipboardOpRef = useRef(0)
  const dragRef = useRef<{
    pointerId: number
    startX: number
    startWidthPx: number
    parentWidthPx: number
    direction: number
  } | null>(null)

  const currentWidth = liveWidth ?? widthPercent

  function triggerOnce(action?: () => void) {
    if (!action) return
    const now = Date.now()
    if (now - lastClipboardOpRef.current < 120) return
    lastClipboardOpRef.current = now
    action()
  }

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
        if (selected) {
          onOpenViewer()
        } else {
          setSelected(true)
          containerRef.current?.focus({ preventScroll: true })
        }
      }}
      onCopy={event => {
        if (!selected || !onCopy) return
        event.preventDefault()
        event.stopPropagation()
        triggerOnce(onCopy)
      }}
      onCut={event => {
        if (!selected || readOnly || !onCut) return
        event.preventDefault()
        event.stopPropagation()
        triggerOnce(onCut)
      }}
      onPaste={event => {
        if (!selected || readOnly || !onPasteClipboard) return
        if (onPasteClipboard(event.clipboardData)) {
          event.preventDefault()
          event.stopPropagation()
        }
      }}
      onKeyDown={event => {
        if (!selected) return
        const mod = event.metaKey || event.ctrlKey
        const key = event.key.toLowerCase()
        if (mod && key === 'c' && onCopy) {
          event.preventDefault()
          event.stopPropagation()
          triggerOnce(onCopy)
          return
        }
        if (readOnly) return
        if (mod && key === 'x' && onCut) {
          event.preventDefault()
          event.stopPropagation()
          triggerOnce(onCut)
          return
        }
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
          {onCopy && (
            <button type="button" className="chip" onClick={() => triggerOnce(onCopy)}>
              <Copy size={14} />{tr('Copier')}
            </button>
          )}
          {onCut && (
            <button type="button" className="chip" onClick={() => triggerOnce(onCut)}>
              <Scissors size={14} />{tr('Couper')}
            </button>
          )}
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
