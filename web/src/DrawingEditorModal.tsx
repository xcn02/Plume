import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import {
  Check,
  ClipboardPaste,
  Copy,
  Eraser,
  Grid3X3,
  Highlighter,
  Minus,
  MousePointerClick,
  Pen,
  Pencil,
  Plus,
  Redo2,
  Rows3,
  Scissors,
  SquareDashedMousePointer,
  Trash2,
  Undo2,
  X,
} from 'lucide-react'
import {
  DRAWING_PALETTE,
  DRAWING_WIDTH_PRESETS,
  argbToCss,
  clipStrokesByRect,
  cloneStrokesWithOffset,
  createEmptyDrawingDocument,
  cssToArgb,
  encodeDrawing,
  getSelectionBounds,
  hitTestStroke,
  newStrokeId,
  renderDrawingToCanvas,
  renderDrawingToPngBlob,
  translateStrokes,
  type DrawingDocument,
  type DrawingEraserMode,
  type DrawingGridMode,
  type DrawingPoint,
  type DrawingStroke,
  type DrawingTool,
  type StrokeBounds,
} from './drawing'
import { tr } from './locale'

type EditorDrawingTool = DrawingTool | 'SELECT'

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
  const [doc, setDoc] = useState<DrawingDocument>(() =>
    initialDocument ? { ...initialDocument, strokes: [...initialDocument.strokes] } : createEmptyDrawingDocument(),
  )
  const [undoStack, setUndoStack] = useState<DrawingStroke[][]>([])
  const [redoStack, setRedoStack] = useState<DrawingStroke[][]>([])
  const [tool, setTool] = useState<EditorDrawingTool>('PEN')
  const [eraserMode, setEraserMode] = useState<DrawingEraserMode>('STROKE')
  const [colorHex, setColorHex] = useState<string>(DRAWING_PALETTE[0])
  const [strokeWidth, setStrokeWidth] = useState<number>(DRAWING_WIDTH_PRESETS[1].value)
  const [gridMode, setGridMode] = useState<DrawingGridMode>('NONE')
  const [showGridMenu, setShowGridMenu] = useState(false)
  const [zoom, setZoom] = useState<number>(1)
  const [title, setTitle] = useState<string>(initialTitle)
  const [confirmClear, setConfirmClear] = useState<boolean>(false)
  const [saving, setSaving] = useState<boolean>(false)
  const [error, setError] = useState<string>('')
  const [selectedIds, setSelectedIds] = useState<Set<string>>(() => new Set())
  const [marquee, setMarquee] = useState<StrokeBounds | null>(null)
  const [stageSize, setStageSize] = useState<{ w: number; h: number }>({ w: 800, h: 600 })

  const stageRef = useRef<HTMLDivElement | null>(null)
  const canvasRef = useRef<HTMLCanvasElement | null>(null)
  const activeStrokeRef = useRef<DrawingStroke | null>(null)
  const pointerIdRef = useRef<number | null>(null)
  const docBeforeEraseRef = useRef<DrawingStroke[] | null>(null)
  const eraseChangedRef = useRef<boolean>(false)
  const dragModeRef = useRef<'none' | 'draw' | 'erase-stroke' | 'select-marquee' | 'move-selection'>('none')
  const dragOriginRef = useRef<DrawingPoint | null>(null)
  const moveSnapshotRef = useRef<DrawingStroke[] | null>(null)
  const unsplitSnapshotRef = useRef<DrawingStroke[] | null>(null)
  const selectionDirtyRef = useRef<boolean>(false)
  const [clipboardStrokes, setClipboardStrokes] = useState<DrawingStroke[]>([])
  const docRef = useRef(doc)
  docRef.current = doc

  const selectionBounds = useMemo(
    () => (selectedIds.size > 0 ? getSelectionBounds(doc.strokes, selectedIds) : null),
    [doc.strokes, selectedIds],
  )

  const ratio = (doc.height || 1500) / Math.max(1, doc.width || 1200)

  useEffect(() => {
    const el = stageRef.current
    if (!el) return
    const measure = () => {
      setStageSize({ w: Math.max(240, el.clientWidth - 28), h: Math.max(200, el.clientHeight - 28) })
    }
    measure()
    if (typeof ResizeObserver === 'undefined') {
      window.addEventListener('resize', measure)
      return () => window.removeEventListener('resize', measure)
    }
    const observer = new ResizeObserver(measure)
    observer.observe(el)
    return () => observer.disconnect()
  }, [])

  const fitWidth = useMemo(() => {
    const byHeight = stageSize.h / ratio
    return Math.max(200, Math.min(stageSize.w, byHeight))
  }, [stageSize, ratio])

  const displayWidth = Math.round(fitWidth * zoom)
  const displayHeight = Math.round(displayWidth * ratio)

  const pushUndo = useCallback((snapshot: DrawingStroke[]) => {
    setUndoStack(prev => [...prev.slice(-49), snapshot])
    setRedoStack([])
  }, [])

  const redraw = useCallback(
    (currentDoc: DrawingDocument, active?: DrawingStroke | null) => {
      const canvas = canvasRef.current
      if (!canvas) return
      const renderDoc = active ? { ...currentDoc, strokes: [...currentDoc.strokes, active] } : currentDoc
      renderDrawingToCanvas(canvas, renderDoc, canvas.width, canvas.height, gridMode)
    },
    [gridMode],
  )

  useEffect(() => {
    const canvas = canvasRef.current
    if (!canvas) return
    const dpr = Math.min(2, window.devicePixelRatio || 1)
    const baseW = Math.min(1200, Math.max(680, Math.round(fitWidth)))
    const nextW = Math.round(baseW * dpr)
    const nextH = Math.round(nextW * ratio)
    if (canvas.width !== nextW || canvas.height !== nextH) {
      canvas.width = nextW
      canvas.height = nextH
    }
    redraw(doc, activeStrokeRef.current)
  }, [doc, fitWidth, ratio, redraw])

  const handleUndo = useCallback(() => {
    setUndoStack(prev => {
      if (!prev.length) return prev
      const previousStrokes = prev[prev.length - 1]
      setRedoStack(r => [...r, docRef.current.strokes])
      setDoc(current => ({ ...current, strokes: previousStrokes }))
      setSelectedIds(new Set())
      return prev.slice(0, -1)
    })
  }, [])

  const handleRedo = useCallback(() => {
    setRedoStack(prev => {
      if (!prev.length) return prev
      const nextStrokes = prev[prev.length - 1]
      setUndoStack(u => [...u, docRef.current.strokes])
      setDoc(current => ({ ...current, strokes: nextStrokes }))
      setSelectedIds(new Set())
      return prev.slice(0, -1)
    })
  }, [])

  const clearSelection = useCallback(() => {
    if (unsplitSnapshotRef.current && !selectionDirtyRef.current) {
      const original = unsplitSnapshotRef.current
      setDoc(current => ({ ...current, strokes: original }))
    }
    unsplitSnapshotRef.current = null
    selectionDirtyRef.current = false
    setSelectedIds(new Set())
  }, [])

  const handleDeleteSelection = useCallback(() => {
    if (!selectedIds.size) return
    const snapshot = unsplitSnapshotRef.current && !selectionDirtyRef.current ? unsplitSnapshotRef.current : docRef.current.strokes
    pushUndo(snapshot)
    unsplitSnapshotRef.current = null
    selectionDirtyRef.current = false
    setDoc(current => ({
      ...current,
      strokes: current.strokes.filter(s => !selectedIds.has(s.id)),
    }))
    setSelectedIds(new Set())
  }, [pushUndo, selectedIds])

  const handleCopySelection = useCallback(() => {
    if (!selectedIds.size) return
    const picked = docRef.current.strokes.filter(s => selectedIds.has(s.id))
    if (picked.length) setClipboardStrokes(picked)
  }, [selectedIds])

  const handleCutSelection = useCallback(() => {
    if (!selectedIds.size) return
    const picked = docRef.current.strokes.filter(s => selectedIds.has(s.id))
    if (picked.length) setClipboardStrokes(picked)
    handleDeleteSelection()
  }, [handleDeleteSelection, selectedIds])

  const handlePasteClipboard = useCallback(() => {
    if (!clipboardStrokes.length) return
    pushUndo(docRef.current.strokes)
    unsplitSnapshotRef.current = null
    selectionDirtyRef.current = true
    const pasted = cloneStrokesWithOffset(clipboardStrokes, 0.03, 0.03)
    setDoc(current => ({ ...current, strokes: [...current.strokes, ...pasted] }))
    setSelectedIds(new Set(pasted.map(s => s.id)))
    setTool('SELECT')
  }, [clipboardStrokes, pushUndo])

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.target instanceof HTMLInputElement || event.target instanceof HTMLTextAreaElement) return
      const mod = event.ctrlKey || event.metaKey
      if (event.key === 'Escape' && !saving) {
        if (selectedIds.size > 0) clearSelection()
        else onClose()
      } else if ((event.key === 'Delete' || event.key === 'Backspace') && selectedIds.size > 0) {
        event.preventDefault()
        handleDeleteSelection()
      } else if (mod && event.key.toLowerCase() === 'c' && selectedIds.size > 0) {
        event.preventDefault()
        handleCopySelection()
      } else if (mod && event.key.toLowerCase() === 'x' && selectedIds.size > 0) {
        event.preventDefault()
        handleCutSelection()
      } else if (mod && event.key.toLowerCase() === 'v' && clipboardStrokes.length > 0) {
        event.preventDefault()
        handlePasteClipboard()
      } else if (mod && event.key.toLowerCase() === 'z') {
        event.preventDefault()
        if (event.shiftKey) handleRedo()
        else handleUndo()
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [clearSelection, clipboardStrokes.length, handleCopySelection, handleCutSelection, handleDeleteSelection, handlePasteClipboard, handleRedo, handleUndo, onClose, saving, selectedIds.size])

  const pointFromEvent = (event: React.PointerEvent<HTMLCanvasElement>): DrawingPoint => {
    const rect = event.currentTarget.getBoundingClientRect()
    const x = (event.clientX - rect.left) / Math.max(1, rect.width)
    const y = (event.clientY - rect.top) / Math.max(1, rect.height)
    return {
      x: Math.max(0, Math.min(1, x)),
      y: Math.max(0, Math.min(1, y)),
    }
  }

  const eraseStrokesAt = (point: DrawingPoint) => {
    setDoc(current => {
      const remaining = current.strokes.filter(s => !hitTestStroke(s, point, 0.025))
      if (remaining.length === current.strokes.length) return current
      eraseChangedRef.current = true
      return { ...current, strokes: remaining }
    })
  }

  const handlePointerDown = (event: React.PointerEvent<HTMLCanvasElement>) => {
    if (saving || pointerIdRef.current !== null) return
    event.preventDefault()
    setShowGridMenu(false)
    setConfirmClear(false)
    event.currentTarget.setPointerCapture(event.pointerId)
    pointerIdRef.current = event.pointerId
    const p = pointFromEvent(event)

    if (tool === 'SELECT') {
      if (
        selectionBounds &&
        p.x >= selectionBounds.minX &&
        p.x <= selectionBounds.maxX &&
        p.y >= selectionBounds.minY &&
        p.y <= selectionBounds.maxY
      ) {
        dragModeRef.current = 'move-selection'
        dragOriginRef.current = p
        moveSnapshotRef.current = unsplitSnapshotRef.current && !selectionDirtyRef.current ? unsplitSnapshotRef.current : docRef.current.strokes
        return
      }
      // Starting a new selection restores any untouched previous split
      if (unsplitSnapshotRef.current && !selectionDirtyRef.current) {
        const original = unsplitSnapshotRef.current
        docRef.current = { ...docRef.current, strokes: original }
        setDoc(current => ({ ...current, strokes: original }))
      }
      unsplitSnapshotRef.current = null
      selectionDirtyRef.current = false
      dragModeRef.current = 'select-marquee'
      dragOriginRef.current = p
      setMarquee({ minX: p.x, minY: p.y, maxX: p.x, maxY: p.y })
      return
    }

    unsplitSnapshotRef.current = null
    selectionDirtyRef.current = false
    setSelectedIds(new Set())

    if (tool === 'ERASER' && eraserMode === 'STROKE') {
      dragModeRef.current = 'erase-stroke'
      docBeforeEraseRef.current = docRef.current.strokes
      eraseChangedRef.current = false
      eraseStrokesAt(p)
      return
    }

    dragModeRef.current = 'draw'
    const stroke: DrawingStroke = {
      id: newStrokeId(),
      tool,
      colorArgb: cssToArgb(colorHex),
      strokeWidth,
      points: [p],
    }
    activeStrokeRef.current = stroke
    redraw(doc, stroke)
  }

  const handlePointerMove = (event: React.PointerEvent<HTMLCanvasElement>) => {
    if (pointerIdRef.current !== event.pointerId) return
    event.preventDefault()
    const p = pointFromEvent(event)

    if (dragModeRef.current === 'erase-stroke') {
      eraseStrokesAt(p)
      return
    }

    if (dragModeRef.current === 'select-marquee' && dragOriginRef.current) {
      setMarquee({
        minX: dragOriginRef.current.x,
        minY: dragOriginRef.current.y,
        maxX: p.x,
        maxY: p.y,
      })
      return
    }

    if (dragModeRef.current === 'move-selection' && dragOriginRef.current && moveSnapshotRef.current) {
      const dx = p.x - dragOriginRef.current.x
      const dy = p.y - dragOriginRef.current.y
      setDoc(current => ({
        ...current,
        strokes: translateStrokes(moveSnapshotRef.current!, selectedIds, dx, dy),
      }))
      return
    }

    if (dragModeRef.current === 'draw' && activeStrokeRef.current) {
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
  }

  const finishPointer = (event: React.PointerEvent<HTMLCanvasElement>) => {
    if (pointerIdRef.current !== event.pointerId) return
    event.preventDefault()
    if (event.currentTarget.hasPointerCapture(event.pointerId)) {
      event.currentTarget.releasePointerCapture(event.pointerId)
    }
    const mode = dragModeRef.current
    dragModeRef.current = 'none'
    pointerIdRef.current = null

    if (mode === 'erase-stroke') {
      if (eraseChangedRef.current && docBeforeEraseRef.current) {
        pushUndo(docBeforeEraseRef.current)
      }
      docBeforeEraseRef.current = null
      eraseChangedRef.current = false
      return
    }

    if (mode === 'select-marquee' && marquee) {
      const w = Math.abs(marquee.maxX - marquee.minX)
      const h = Math.abs(marquee.maxY - marquee.minY)
      if (w < 0.012 && h < 0.012) {
        const hit = [...docRef.current.strokes].reverse().find(s => s.tool !== 'ERASER' && hitTestStroke(s, { x: marquee.minX, y: marquee.minY }, 0.024))
        setSelectedIds(hit ? new Set([hit.id]) : new Set())
        unsplitSnapshotRef.current = null
        selectionDirtyRef.current = false
      } else {
        const baseStrokes = docRef.current.strokes
        const clipped = clipStrokesByRect(baseStrokes, marquee)
        if (clipped.insideIds.size > 0) {
          unsplitSnapshotRef.current = clipped.didSplit ? baseStrokes : null
          selectionDirtyRef.current = false
          if (clipped.didSplit) {
            setDoc(current => ({ ...current, strokes: clipped.strokes }))
          }
          setSelectedIds(clipped.insideIds)
        } else {
          unsplitSnapshotRef.current = null
          selectionDirtyRef.current = false
          setSelectedIds(new Set())
        }
      }
      setMarquee(null)
      dragOriginRef.current = null
      return
    }

    if (mode === 'move-selection') {
      const snapshot = moveSnapshotRef.current
      const p = pointFromEvent(event)
      if (snapshot && dragOriginRef.current && Math.hypot(p.x - dragOriginRef.current.x, p.y - dragOriginRef.current.y) > 0.002) {
        pushUndo(snapshot)
        selectionDirtyRef.current = true
        unsplitSnapshotRef.current = null
      }
      moveSnapshotRef.current = null
      dragOriginRef.current = null
      return
    }

    if (mode === 'draw' && activeStrokeRef.current) {
      const committed = activeStrokeRef.current
      activeStrokeRef.current = null
      pushUndo(docRef.current.strokes)
      setDoc(current => ({ ...current, strokes: [...current.strokes, committed] }))
    }
  }

  const handleClear = () => {
    if (!confirmClear) {
      setConfirmClear(true)
      return
    }
    if (doc.strokes.length) pushUndo(doc.strokes)
    setDoc(current => ({ ...current, strokes: [] }))
    setSelectedIds(new Set())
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

  const adjustZoom = (delta: number) => {
    setZoom(prev => Math.max(0.5, Math.min(3, Number((prev + delta).toFixed(2)))))
  }

  const tools: { id: EditorDrawingTool; label: string; icon: typeof Pen }[] = [
    { id: 'PEN', label: tr('Stylo'), icon: Pen },
    { id: 'PENCIL', label: tr('Crayon'), icon: Pencil },
    { id: 'HIGHLIGHTER', label: tr('Surligneur'), icon: Highlighter },
    { id: 'ERASER', label: tr('Gomme'), icon: Eraser },
    { id: 'SELECT', label: tr('Sélection'), icon: SquareDashedMousePointer },
  ]

  const normMarquee = marquee
    ? {
        left: Math.min(marquee.minX, marquee.maxX) * 100,
        top: Math.min(marquee.minY, marquee.maxY) * 100,
        width: Math.abs(marquee.maxX - marquee.minX) * 100,
        height: Math.abs(marquee.maxY - marquee.minY) * 100,
      }
    : null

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
              disabled={!undoStack.length || saving}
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
            <div className="menu-anchor">
              <button
                type="button"
                className={`icon-button${gridMode !== 'NONE' ? ' active-toggle' : ''}`}
                onClick={() => setShowGridMenu(v => !v)}
                title={tr('Afficher la grille')}
                aria-label={tr('Afficher la grille')}
                aria-expanded={showGridMenu}
                data-testid="drawing_grid_button"
              >
                {gridMode === 'LINES' ? <Rows3 size={18} /> : <Grid3X3 size={18} />}
              </button>
              {showGridMenu && (
                <div className="dropdown drawing-grid-dropdown" role="menu">
                  <button
                    type="button"
                    className={gridMode === 'NONE' ? 'active' : undefined}
                    onClick={() => { setGridMode('NONE'); setShowGridMenu(false) }}
                  >
                    <MousePointerClick size={15} />
                    <span>{tr('Sans grille')}</span>
                  </button>
                  <button
                    type="button"
                    className={gridMode === 'LINES' ? 'active' : undefined}
                    onClick={() => { setGridMode('LINES'); setShowGridMenu(false) }}
                  >
                    <Rows3 size={15} />
                    <span>{tr('Lignes')}</span>
                  </button>
                  <button
                    type="button"
                    className={gridMode === 'GRID' ? 'active' : undefined}
                    onClick={() => { setGridMode('GRID'); setShowGridMenu(false) }}
                  >
                    <Grid3X3 size={15} />
                    <span>{tr('Carreaux')}</span>
                  </button>
                </div>
              )}
            </div>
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

        <div className="drawing-stage-wrap">
          {error && <p className="inline-error drawing-error">{error}</p>}
          <div
            ref={stageRef}
            className="drawing-stage"
            onWheel={event => {
              if (event.ctrlKey || event.metaKey) {
                event.preventDefault()
                adjustZoom(event.deltaY < 0 ? 0.15 : -0.15)
              }
            }}
          >
            <div
              className="drawing-canvas-frame"
              style={{
                width: `${displayWidth}px`,
                height: `${displayHeight}px`,
                backgroundColor: argbToCss(doc.backgroundArgb, 1),
              }}
            >
              <canvas
                ref={canvasRef}
                className={`drawing-canvas tool-${tool.toLowerCase()}`}
                onPointerDown={handlePointerDown}
                onPointerMove={handlePointerMove}
                onPointerUp={finishPointer}
                onPointerCancel={finishPointer}
                data-testid="drawing_canvas"
              />
              {normMarquee && (
                <div
                  className="drawing-selection-marquee"
                  style={{
                    left: `${normMarquee.left}%`,
                    top: `${normMarquee.top}%`,
                    width: `${normMarquee.width}%`,
                    height: `${normMarquee.height}%`,
                  }}
                />
              )}
              {selectionBounds && (
                <div
                  className="drawing-selection-box"
                  style={{
                    left: `${selectionBounds.minX * 100}%`,
                    top: `${selectionBounds.minY * 100}%`,
                    width: `${(selectionBounds.maxX - selectionBounds.minX) * 100}%`,
                    height: `${(selectionBounds.maxY - selectionBounds.minY) * 100}%`,
                  }}
                >
                  <div
                    className="drawing-selection-actions"
                    onPointerDown={e => e.stopPropagation()}
                  >
                    <button
                      type="button"
                      onClick={handleCopySelection}
                      title={tr('Copier')}
                      aria-label={tr('Copier')}
                      data-testid="drawing_selection_copy"
                    >
                      <Copy size={14} />
                    </button>
                    <button
                      type="button"
                      onClick={handleCutSelection}
                      title={tr('Couper')}
                      aria-label={tr('Couper')}
                      data-testid="drawing_selection_cut"
                    >
                      <Scissors size={14} />
                    </button>
                    <button
                      type="button"
                      onClick={handleDeleteSelection}
                      data-testid="drawing_selection_delete"
                    >
                      <Trash2 size={14} />
                      <span>{tr('Supprimer')}</span>
                    </button>
                    <button
                      type="button"
                      aria-label={tr('Fermer')}
                      onClick={clearSelection}
                      data-testid="drawing_selection_clear"
                    >
                      <X size={14} />
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>

          <div className="drawing-zoom-pill" role="group" aria-label={tr('Zoom')}>
            <button
              type="button"
              onClick={() => adjustZoom(-0.2)}
              disabled={zoom <= 0.5}
              aria-label={tr('Dézoomer')}
              data-testid="drawing_zoom_out"
            >
              <Minus size={14} />
            </button>
            <button
              type="button"
              className="drawing-zoom-value"
              onClick={() => setZoom(1)}
              title={tr('Réinitialiser le zoom')}
              data-testid="drawing_zoom_reset"
            >
              {`${Math.round(zoom * 100)}%`}
            </button>
            <button
              type="button"
              onClick={() => adjustZoom(0.2)}
              disabled={zoom >= 3}
              aria-label={tr('Zoomer')}
              data-testid="drawing_zoom_in"
            >
              <Plus size={14} />
            </button>
          </div>
        </div>

        <footer className="drawing-toolbar">
          <div className="drawing-tool-group" role="group" aria-label={tr('Outils de dessin')}>
            {tools.map(({ id, label, icon: Icon }) => (
              <button
                key={id}
                type="button"
                className={`drawing-tool-btn${tool === id ? ' active' : ''}`}
                onClick={() => {
                  setTool(id)
                  if (id !== 'SELECT') clearSelection()
                }}
                title={label}
                aria-label={label}
                aria-pressed={tool === id}
                data-testid={`drawing_tool_${id.toLowerCase()}`}
              >
                <Icon size={18} />
                <span>{label}</span>
              </button>
            ))}
            {clipboardStrokes.length > 0 && (
              <button
                type="button"
                className="drawing-tool-btn"
                onClick={handlePasteClipboard}
                title={tr('Coller')}
                aria-label={tr('Coller')}
                data-testid="drawing_paste_button"
              >
                <ClipboardPaste size={18} />
                <span>{tr('Coller')}</span>
              </button>
            )}
          </div>

          {tool === 'ERASER' && (
            <>
              <div className="drawing-divider" aria-hidden="true" />
              <div className="drawing-tool-group" role="group" aria-label={tr('Mode gomme')}>
                <button
                  type="button"
                  className={`drawing-tool-btn${eraserMode === 'STROKE' ? ' active' : ''}`}
                  onClick={() => setEraserMode('STROKE')}
                  data-testid="drawing_eraser_stroke"
                >
                  <span>{tr('Trait entier')}</span>
                </button>
                <button
                  type="button"
                  className={`drawing-tool-btn${eraserMode === 'PARTIAL' ? ' active' : ''}`}
                  onClick={() => setEraserMode('PARTIAL')}
                  data-testid="drawing_eraser_partial"
                >
                  <span>{tr('Zone')}</span>
                </button>
              </div>
            </>
          )}

          {tool !== 'SELECT' && !(tool === 'ERASER' && eraserMode === 'STROKE') && (
            <>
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
            </>
          )}

          {tool !== 'SELECT' && tool !== 'ERASER' && (
            <>
              <div className="drawing-divider" aria-hidden="true" />
              <div className="drawing-color-group" role="group" aria-label={tr('Couleurs')}>
                {DRAWING_PALETTE.map(hex => (
                  <button
                    key={hex}
                    type="button"
                    className={`drawing-swatch${colorHex === hex ? ' active' : ''}`}
                    onClick={() => setColorHex(hex)}
                    aria-label={hex}
                    aria-pressed={colorHex === hex}
                    style={{ backgroundColor: hex }}
                  />
                ))}
              </div>
            </>
          )}
        </footer>
      </div>
    </div>
  )
}
