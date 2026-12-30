import { useCallback, useEffect, useRef, useState } from 'react'
import { Check, Eraser, Grid3X3, Highlighter, Pen, Pencil, Redo2, Trash2, Undo2, X } from 'lucide-react'
import {
  DRAWING_PALETTE,
  DRAWING_WIDTH_PRESETS,
  argbToCss,
  createEmptyDrawingDocument,
  cssToArgb,
  encodeDrawing,
  newStrokeId,
  renderDrawingToCanvas,
  renderDrawingToPngBlob,
  type DrawingDocument,
  type DrawingPoint,
  type DrawingStroke,
  type DrawingTool,
} from './drawing'
import { tr } from './locale'

export interface DrawingEditorModalProps {
  initialDocument?: DrawingDocument | null
  initialTitle?: string
  onSave: (result: { drawingJson: string; previewBlob: Blob; width: number; height: number; title: string }) => Promise<void> | void
  onClose: () => void
}

export function DrawingEditorModal({
  initialDocument,
  initialTitle = '',
  onSave,
  onClose,
}: DrawingEditorModalProps) {
  const [doc, setDoc] = useState<DrawingDocument>(() => initialDocument ? { ...initialDocument, strokes: [...initialDocument.strokes] } : createEmptyDrawingDocument())
  const [redoStack, setRedoStack] = useState<DrawingStroke[]>([])
  const [tool, setTool] = useState<DrawingTool>('PEN')
  const [colorHex, setColorHex] = useState<string>(DRAWING_PALETTE[0])
  const [strokeWidth, setStrokeWidth] = useState<number>(DRAWING_WIDTH_PRESETS[1].value)
  const [showGrid, setShowGrid] = useState<boolean>(false)
  const [title, setTitle] = useState<string>(initialTitle)
  const [confirmClear, setConfirmClear] = useState<boolean>(false)
  const [saving, setSaving] = useState<boolean>(false)
  const [error, setError] = useState<string>('')

  const canvasRef = useRef<HTMLCanvasElement | null>(null)
  const activeStrokeRef = useRef<DrawingStroke | null>(null)
  const pointerIdRef = useRef<number | null>(null)

  const redraw = useCallback((currentDoc: DrawingDocument, active?: DrawingStroke | null) => {
    const canvas = canvasRef.current
    if (!canvas) return
    const width = canvas.width
    const height = canvas.height
    const renderDoc = active ? { ...currentDoc, strokes: [...currentDoc.strokes, active] } : currentDoc
    renderDrawingToCanvas(canvas, renderDoc, width, height, showGrid)
  }, [showGrid])

  useEffect(() => {
    const canvas = canvasRef.current
    if (!canvas) return
    const dpr = Math.min(2, window.devicePixelRatio || 1)
    const ratio = (doc.height || 1500) / Math.max(1, doc.width || 1200)
    const baseW = Math.min(960, Math.max(540, Math.round(window.innerWidth * 0.92)))
    const nextW = Math.round(baseW * dpr)
    const nextH = Math.round(nextW * ratio)
    if (canvas.width !== nextW || canvas.height !== nextH) {
      canvas.width = nextW
      canvas.height = nextH
    }
    redraw(doc, activeStrokeRef.current)
  }, [doc, redraw])

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !saving) {
        onClose()
      } else if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'z') {
        if (event.target instanceof HTMLInputElement || event.target instanceof HTMLTextAreaElement) return
        event.preventDefault()
        if (event.shiftKey) {
          setRedoStack(prev => {
            if (!prev.length) return prev
            const next = prev[prev.length - 1]
            setDoc(current => ({ ...current, strokes: [...current.strokes, next] }))
            return prev.slice(0, -1)
          })
        } else {
          setDoc(current => {
            if (!current.strokes.length) return current
            const popped = current.strokes[current.strokes.length - 1]
            setRedoStack(prev => [...prev, popped])
            return { ...current, strokes: current.strokes.slice(0, -1) }
          })
        }
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [onClose, saving])

  const pointFromEvent = (event: React.PointerEvent<HTMLCanvasElement>): DrawingPoint => {
    const canvas = event.currentTarget
    const rect = canvas.getBoundingClientRect()
    const x = (event.clientX - rect.left) / Math.max(1, rect.width)
    const y = (event.clientY - rect.top) / Math.max(1, rect.height)
    return {
      x: Math.max(0, Math.min(1, x)),
      y: Math.max(0, Math.min(1, y)),
    }
  }

  const handlePointerDown = (event: React.PointerEvent<HTMLCanvasElement>) => {
    if (saving || pointerIdRef.current !== null) return
    event.preventDefault()
    event.currentTarget.setPointerCapture(event.pointerId)
    pointerIdRef.current = event.pointerId
    const p = pointFromEvent(event)
    const stroke: DrawingStroke = {
      id: newStrokeId(),
      tool,
      colorArgb: cssToArgb(colorHex),
      strokeWidth,
      points: [p],
    }
    activeStrokeRef.current = stroke
    setConfirmClear(false)
    redraw(doc, stroke)
  }

  const handlePointerMove = (event: React.PointerEvent<HTMLCanvasElement>) => {
    if (pointerIdRef.current !== event.pointerId || !activeStrokeRef.current) return
    event.preventDefault()
    const p = pointFromEvent(event)
    const prevPoints = activeStrokeRef.current.points
    const last = prevPoints[prevPoints.length - 1]
    if (last && Math.hypot(p.x - last.x, p.y - last.y) < 0.002) return
    const updated: DrawingStroke = {
      ...activeStrokeRef.current,
      points: [...prevPoints, p],
    }
    activeStrokeRef.current = updated
    redraw(doc, updated)
  }

  const finishStroke = (event: React.PointerEvent<HTMLCanvasElement>) => {
    if (pointerIdRef.current !== event.pointerId || !activeStrokeRef.current) return
    event.preventDefault()
    if (event.currentTarget.hasPointerCapture(event.pointerId)) {
      event.currentTarget.releasePointerCapture(event.pointerId)
    }
    const committed = activeStrokeRef.current
    activeStrokeRef.current = null
    pointerIdRef.current = null
    setDoc(current => ({ ...current, strokes: [...current.strokes, committed] }))
    setRedoStack([])
  }

  const handleUndo = () => {
    setDoc(current => {
      if (!current.strokes.length) return current
      const popped = current.strokes[current.strokes.length - 1]
      setRedoStack(prev => [...prev, popped])
      return { ...current, strokes: current.strokes.slice(0, -1) }
    })
  }

  const handleRedo = () => {
    setRedoStack(prev => {
      if (!prev.length) return prev
      const next = prev[prev.length - 1]
      setDoc(current => ({ ...current, strokes: [...current.strokes, next] }))
      return prev.slice(0, -1)
    })
  }

  const handleClear = () => {
    if (!confirmClear) {
      setConfirmClear(true)
      return
    }
    setDoc(current => ({ ...current, strokes: [] }))
    setRedoStack([])
    setConfirmClear(false)
  }

  const handleDone = async () => {
    if (saving) return
    setSaving(true)
    setError('')
    try {
      const drawingJson = encodeDrawing(doc)
      const { blob, width, height } = await renderDrawingToPngBlob(doc, 1080)
      await onSave({ drawingJson, previewBlob: blob, width, height, title: title.trim() })
    } catch (err) {
      setError(err instanceof Error ? err.message : tr('Impossible d’enregistrer le dessin.'))
      setSaving(false)
    }
  }

  const tools: { id: DrawingTool; label: string; icon: typeof Pen }[] = [
    { id: 'PEN', label: tr('Stylo'), icon: Pen },
    { id: 'PENCIL', label: tr('Crayon'), icon: Pencil },
    { id: 'HIGHLIGHTER', label: tr('Surligneur'), icon: Highlighter },
    { id: 'ERASER', label: tr('Gomme'), icon: Eraser },
  ]

  return (
    <div className="modal-backdrop drawing-modal-backdrop" role="dialog" aria-modal="true" aria-label={tr('Éditeur de dessin')}>
      <div className="drawing-editor-shell">
        <header className="drawing-topbar">
          <button
            type="button"
            className="icon-button"
            onClick={onClose}
            disabled={saving}
            aria-label={tr('Fermer')}
            data-testid="drawing_close_button"
          >
            <X size={20} />
          </button>
          <input
            type="text"
            className="drawing-title-input"
            value={title}
            onChange={e => setTitle(e.target.value)}
            placeholder={tr('Titre du dessin (facultatif)')}
            aria-label={tr('Titre du dessin (facultatif)')}
            data-testid="drawing_title_input"
          />
          <div className="drawing-topbar-actions">
            <button
              type="button"
              className="icon-button"
              onClick={handleUndo}
              disabled={!doc.strokes.length || saving}
              title={tr('Annuler')}
              aria-label={tr('Annuler')}
              data-testid="drawing_undo_button"
            >
              <Undo2 size={18} />
            </button>
            <button
              type="button"
              className="icon-button"
              onClick={handleRedo}
              disabled={!redoStack.length || saving}
              title={tr('Rétablir')}
              aria-label={tr('Rétablir')}
              data-testid="drawing_redo_button"
            >
              <Redo2 size={18} />
            </button>
            <button
              type="button"
              className={`icon-button${showGrid ? ' active-toggle' : ''}`}
              onClick={() => setShowGrid(v => !v)}
              title={tr('Afficher la grille')}
              aria-label={tr('Afficher la grille')}
              aria-pressed={showGrid}
              data-testid="drawing_grid_button"
            >
              <Grid3X3 size={18} />
            </button>
            <button
              type="button"
              className={`icon-button${confirmClear ? ' danger-armed' : ''}`}
              onClick={handleClear}
              disabled={!doc.strokes.length || saving}
              title={confirmClear ? tr('Confirmer l’effacement') : tr('Effacer le dessin')}
              aria-label={confirmClear ? tr('Confirmer l’effacement') : tr('Effacer le dessin')}
              data-testid="drawing_clear_button"
            >
              <Trash2 size={18} />
            </button>
            <button
              type="button"
              className="primary-button drawing-done-button"
              onClick={handleDone}
              disabled={saving}
              data-testid="drawing_done_button"
            >
              <Check size={16} />
              <span>{saving ? tr('Enregistrement…') : tr('Terminé')}</span>
            </button>
          </div>
        </header>

        {error && <p className="inline-error drawing-error">{error}</p>}

        <div className="drawing-stage">
          <div className="drawing-canvas-frame" style={{ backgroundColor: argbToCss(doc.backgroundArgb, 1) }}>
            <canvas
              ref={canvasRef}
              className={`drawing-canvas tool-${tool.toLowerCase()}`}
              onPointerDown={handlePointerDown}
              onPointerMove={handlePointerMove}
              onPointerUp={finishStroke}
              onPointerCancel={finishStroke}
              data-testid="drawing_canvas"
            />
          </div>
        </div>

        <footer className="drawing-toolbar">
          <div className="drawing-tool-group" role="group" aria-label={tr('Outils de dessin')}>
            {tools.map(({ id, label, icon: Icon }) => (
              <button
                key={id}
                type="button"
                className={`drawing-tool-btn${tool === id ? ' active' : ''}`}
                onClick={() => setTool(id)}
                title={label}
                aria-label={label}
                aria-pressed={tool === id}
                data-testid={`drawing_tool_${id.toLowerCase()}`}
              >
                <Icon size={18} />
                <span>{label}</span>
              </button>
            ))}
          </div>

          <div className="drawing-divider" aria-hidden="true" />

          <div className="drawing-width-group" role="group" aria-label={tr('Épaisseur du trait')}>
            {DRAWING_WIDTH_PRESETS.map(preset => (
              <button
                key={preset.value}
                type="button"
                className={`drawing-width-btn${strokeWidth === preset.value ? ' active' : ''}`}
                onClick={() => setStrokeWidth(preset.value)}
                title={tr(preset.label)}
                aria-label={tr(preset.label)}
                aria-pressed={strokeWidth === preset.value}
                data-testid={`drawing_width_${preset.value}`}
              >
                <span
                  className="drawing-width-dot"
                  style={{
                    width: Math.max(6, Math.round(preset.value * 950)),
                    height: Math.max(6, Math.round(preset.value * 950)),
                    backgroundColor: tool === 'ERASER' ? 'var(--muted)' : colorHex,
                  }}
                />
              </button>
            ))}
          </div>

          <div className="drawing-divider" aria-hidden="true" />

          <div className="drawing-color-group" role="group" aria-label={tr('Couleurs')}>
            {DRAWING_PALETTE.map(hex => (
              <button
                key={hex}
                type="button"
                className={`drawing-swatch${colorHex === hex && tool !== 'ERASER' ? ' active' : ''}`}
                onClick={() => {
                  setColorHex(hex)
                  if (tool === 'ERASER') setTool('PEN')
                }}
                aria-label={hex}
                aria-pressed={colorHex === hex && tool !== 'ERASER'}
                style={{ backgroundColor: hex }}
              />
            ))}
          </div>
        </footer>
      </div>
    </div>
  )
}
