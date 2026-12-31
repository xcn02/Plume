import type { NoteAttachment } from './images'

export const DEFAULT_DRAWING_WIDTH = 1200
export const DEFAULT_DRAWING_HEIGHT = 1500
export const DEFAULT_BACKGROUND_ARGB = 0xffffffff
export const DEFAULT_INK_ARGB = 0xff1e1d1b

export type DrawingTool = 'PEN' | 'PENCIL' | 'HIGHLIGHTER' | 'ERASER'
export type DrawingGridMode = 'NONE' | 'LINES' | 'GRID'
export type DrawingEraserMode = 'STROKE' | 'PARTIAL'

export interface DrawingPoint {
  x: number
  y: number
}

export interface DrawingStroke {
  id: string
  tool: DrawingTool
  colorArgb: number
  strokeWidth: number
  points: DrawingPoint[]
}

export interface DrawingDocument {
  version: number
  width: number
  height: number
  backgroundArgb: number
  strokes: DrawingStroke[]
}

export interface StrokeBounds {
  minX: number
  minY: number
  maxX: number
  maxY: number
}

export function createEmptyDrawingDocument(): DrawingDocument {
  return {
    version: 1,
    width: DEFAULT_DRAWING_WIDTH,
    height: DEFAULT_DRAWING_HEIGHT,
    backgroundArgb: DEFAULT_BACKGROUND_ARGB,
    strokes: [],
  }
}

export function newStrokeId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `str_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 10)}`
}

export function argbToCss(argb: number, alphaOverride?: number): string {
  const unsigned = argb >>> 0
  const a = alphaOverride !== undefined ? Math.max(0, Math.min(1, alphaOverride)) : ((unsigned >>> 24) & 0xff) / 255
  const r = (unsigned >>> 16) & 0xff
  const g = (unsigned >>> 8) & 0xff
  const b = unsigned & 0xff
  if (a >= 0.999) {
    return `#${r.toString(16).padStart(2, '0')}${g.toString(16).padStart(2, '0')}${b.toString(16).padStart(2, '0')}`
  }
  return `rgba(${r}, ${g}, ${b}, ${Number(a.toFixed(3))})`
}

export function cssToArgb(hex: string): number {
  const cleaned = hex.trim().replace(/^#/, '')
  if (/^[0-9a-f]{3}$/i.test(cleaned)) {
    const r = Number.parseInt(cleaned[0] + cleaned[0], 16)
    const g = Number.parseInt(cleaned[1] + cleaned[1], 16)
    const b = Number.parseInt(cleaned[2] + cleaned[2], 16)
    return ((0xff << 24) | (r << 16) | (g << 8) | b) >>> 0
  }
  if (/^[0-9a-f]{6}$/i.test(cleaned)) {
    const r = Number.parseInt(cleaned.slice(0, 2), 16)
    const g = Number.parseInt(cleaned.slice(2, 4), 16)
    const b = Number.parseInt(cleaned.slice(4, 6), 16)
    return ((0xff << 24) | (r << 16) | (g << 8) | b) >>> 0
  }
  if (/^[0-9a-f]{8}$/i.test(cleaned)) {
    return Number.parseInt(cleaned, 16) >>> 0
  }
  return DEFAULT_INK_ARGB
}

const VALID_TOOLS = new Set<DrawingTool>(['PEN', 'PENCIL', 'HIGHLIGHTER', 'ERASER'])

export function encodeDrawing(doc: DrawingDocument): string {
  return JSON.stringify({
    version: doc.version || 1,
    width: Math.max(320, Math.round(doc.width || DEFAULT_DRAWING_WIDTH)),
    height: Math.max(320, Math.round(doc.height || DEFAULT_DRAWING_HEIGHT)),
    backgroundArgb: (doc.backgroundArgb ?? DEFAULT_BACKGROUND_ARGB) >>> 0,
    strokes: (doc.strokes ?? []).map(stroke => ({
      id: stroke.id || newStrokeId(),
      tool: VALID_TOOLS.has(stroke.tool) ? stroke.tool : 'PEN',
      colorArgb: (stroke.colorArgb ?? DEFAULT_INK_ARGB) >>> 0,
      strokeWidth: Number.isFinite(stroke.strokeWidth) ? Math.max(0.001, Math.min(0.12, stroke.strokeWidth)) : 0.006,
      points: (stroke.points ?? []).map(p => ({
        x: Number.isFinite(p.x) ? Math.max(0, Math.min(1, p.x)) : 0,
        y: Number.isFinite(p.y) ? Math.max(0, Math.min(1, p.y)) : 0,
      })),
    })),
  })
}

export function decodeDrawing(raw: string): DrawingDocument | null {
  if (!raw || !raw.trim()) return null
  try {
    const parsed: unknown = JSON.parse(raw)
    if (!parsed || typeof parsed !== 'object') return null
    const obj = parsed as Partial<DrawingDocument>
    const strokesRaw = Array.isArray(obj.strokes) ? obj.strokes : []
    const strokes: DrawingStroke[] = strokesRaw.flatMap(item => {
      if (!item || typeof item !== 'object') return []
      const s = item as Partial<DrawingStroke>
      const pointsRaw = Array.isArray(s.points) ? s.points : []
      const points: DrawingPoint[] = pointsRaw.flatMap(pt => {
        if (!pt || typeof pt !== 'object') return []
        const p = pt as Partial<DrawingPoint>
        if (typeof p.x !== 'number' || typeof p.y !== 'number' || !Number.isFinite(p.x) || !Number.isFinite(p.y)) return []
        return [{ x: Math.max(0, Math.min(1, p.x)), y: Math.max(0, Math.min(1, p.y)) }]
      })
      if (!points.length) return []
      const tool: DrawingTool = s.tool && VALID_TOOLS.has(s.tool) ? s.tool : 'PEN'
      return [{
        id: typeof s.id === 'string' && s.id.trim() ? s.id : newStrokeId(),
        tool,
        colorArgb: typeof s.colorArgb === 'number' ? s.colorArgb >>> 0 : DEFAULT_INK_ARGB,
        strokeWidth: typeof s.strokeWidth === 'number' && Number.isFinite(s.strokeWidth)
          ? Math.max(0.001, Math.min(0.12, s.strokeWidth))
          : 0.006,
        points,
      }]
    })
    return {
      version: typeof obj.version === 'number' && obj.version > 0 ? obj.version : 1,
      width: typeof obj.width === 'number' && obj.width > 0 ? Math.round(obj.width) : DEFAULT_DRAWING_WIDTH,
      height: typeof obj.height === 'number' && obj.height > 0 ? Math.round(obj.height) : DEFAULT_DRAWING_HEIGHT,
      backgroundArgb: typeof obj.backgroundArgb === 'number' ? obj.backgroundArgb >>> 0 : DEFAULT_BACKGROUND_ARGB,
      strokes,
    }
  } catch {
    return null
  }
}

function distToSegmentSq(p: DrawingPoint, a: DrawingPoint, b: DrawingPoint): number {
  const dx = b.x - a.x
  const dy = b.y - a.y
  const lenSq = dx * dx + dy * dy
  if (lenSq <= 1e-10) {
    return (p.x - a.x) ** 2 + (p.y - a.y) ** 2
  }
  const t = Math.max(0, Math.min(1, ((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq))
  const projX = a.x + t * dx
  const projY = a.y + t * dy
  return (p.x - projX) ** 2 + (p.y - projY) ** 2
}

export function hitTestStroke(stroke: DrawingStroke, point: DrawingPoint, radius = 0.022): boolean {
  if (!stroke.points.length) return false
  const strokePad = stroke.tool === 'HIGHLIGHTER' ? stroke.strokeWidth * 1.4 : stroke.strokeWidth * 0.7
  const threshold = Math.max(radius, strokePad + 0.01)
  const thresholdSq = threshold * threshold
  if (stroke.points.length === 1) {
    const p = stroke.points[0]
    return (point.x - p.x) ** 2 + (point.y - p.y) ** 2 <= thresholdSq
  }
  for (let i = 1; i < stroke.points.length; i++) {
    if (distToSegmentSq(point, stroke.points[i - 1], stroke.points[i]) <= thresholdSq) {
      return true
    }
  }
  return false
}

export function getStrokeBounds(stroke: DrawingStroke): StrokeBounds | null {
  if (!stroke.points.length) return null
  let minX = stroke.points[0].x
  let maxX = stroke.points[0].x
  let minY = stroke.points[0].y
  let maxY = stroke.points[0].y
  for (let i = 1; i < stroke.points.length; i++) {
    const p = stroke.points[i]
    if (p.x < minX) minX = p.x
    if (p.x > maxX) maxX = p.x
    if (p.y < minY) minY = p.y
    if (p.y > maxY) maxY = p.y
  }
  const pad = Math.max(0.006, stroke.tool === 'HIGHLIGHTER' ? stroke.strokeWidth * 1.3 : stroke.strokeWidth * 0.55)
  return {
    minX: Math.max(0, minX - pad),
    minY: Math.max(0, minY - pad),
    maxX: Math.min(1, maxX + pad),
    maxY: Math.min(1, maxY + pad),
  }
}

export function getSelectionBounds(strokes: DrawingStroke[], selectedIds: Set<string>): StrokeBounds | null {
  let result: StrokeBounds | null = null
  for (const stroke of strokes) {
    if (!selectedIds.has(stroke.id)) continue
    const b = getStrokeBounds(stroke)
    if (!b) continue
    if (!result) {
      result = { ...b }
    } else {
      result.minX = Math.min(result.minX, b.minX)
      result.minY = Math.min(result.minY, b.minY)
      result.maxX = Math.max(result.maxX, b.maxX)
      result.maxY = Math.max(result.maxY, b.maxY)
    }
  }
  return result
}

export function strokeIntersectsRect(stroke: DrawingStroke, rect: StrokeBounds): boolean {
  if (!stroke.points.length) return false
  const left = Math.min(rect.minX, rect.maxX)
  const right = Math.max(rect.minX, rect.maxX)
  const top = Math.min(rect.minY, rect.maxY)
  const bottom = Math.max(rect.minY, rect.maxY)
  const b = getStrokeBounds(stroke)
  if (!b) return false
  if (b.maxX < left || b.minX > right || b.maxY < top || b.minY > bottom) return false
  for (const p of stroke.points) {
    if (p.x >= left && p.x <= right && p.y >= top && p.y <= bottom) return true
  }
  // Also catch segments passing completely across the selection rect
  for (let i = 1; i < stroke.points.length; i++) {
    const a = stroke.points[i - 1]
    const c = stroke.points[i]
    const mid = { x: (a.x + c.x) * 0.5, y: (a.y + c.y) * 0.5 }
    if (mid.x >= left && mid.x <= right && mid.y >= top && mid.y <= bottom) return true
  }
  return false
}

export function translateStrokes(
  strokes: DrawingStroke[],
  selectedIds: Set<string>,
  dx: number,
  dy: number,
): DrawingStroke[] {
  if (!selectedIds.size || (!dx && !dy)) return strokes
  return strokes.map(stroke => {
    if (!selectedIds.has(stroke.id)) return stroke
    return {
      ...stroke,
      points: stroke.points.map(p => ({
        x: Math.max(0, Math.min(1, p.x + dx)),
        y: Math.max(0, Math.min(1, p.y + dy)),
      })),
    }
  })
}

function pointInRect(p: DrawingPoint, left: number, top: number, right: number, bottom: number): boolean {
  return p.x >= left && p.x <= right && p.y >= top && p.y <= bottom
}

function clipSegmentToRect(
  a: DrawingPoint,
  b: DrawingPoint,
  left: number,
  top: number,
  right: number,
  bottom: number,
): [number, number] | null {
  const dx = b.x - a.x
  const dy = b.y - a.y
  let t0 = 0
  let t1 = 1

  const checks: [number, number][] = [
    [-dx, a.x - left],
    [dx, right - a.x],
    [-dy, a.y - top],
    [dy, bottom - a.y],
  ]

  for (const [p, q] of checks) {
    if (Math.abs(p) < 1e-12) {
      if (q < 0) return null
    } else {
      const r = q / p
      if (p < 0) {
        if (r > t1) return null
        if (r > t0) t0 = r
      } else {
        if (r < t0) return null
        if (r < t1) t1 = r
      }
    }
  }
  return t0 <= t1 ? [t0, t1] : null
}

function lerpPoint(a: DrawingPoint, b: DrawingPoint, t: number): DrawingPoint {
  return { x: a.x + (b.x - a.x) * t, y: a.y + (b.y - a.y) * t }
}

function samePoint(a: DrawingPoint, b: DrawingPoint): boolean {
  return Math.abs(a.x - b.x) < 1e-6 && Math.abs(a.y - b.y) < 1e-6
}

export interface ClipStrokesResult {
  strokes: DrawingStroke[]
  insideIds: Set<string>
  insideStrokes: DrawingStroke[]
  outsideStrokes: DrawingStroke[]
  didSplit: boolean
}

export function clipStrokesByRect(strokes: DrawingStroke[], rect: StrokeBounds): ClipStrokesResult {
  const left = Math.min(rect.minX, rect.maxX)
  const right = Math.max(rect.minX, rect.maxX)
  const top = Math.min(rect.minY, rect.maxY)
  const bottom = Math.max(rect.minY, rect.maxY)

  const combined: DrawingStroke[] = []
  const insideStrokes: DrawingStroke[] = []
  const outsideStrokes: DrawingStroke[] = []
  const insideIds = new Set<string>()
  let didSplit = false

  for (const stroke of strokes) {
    if (stroke.tool === 'ERASER' || !stroke.points.length) {
      combined.push(stroke)
      outsideStrokes.push(stroke)
      continue
    }

    if (stroke.points.length === 1) {
      const inside = pointInRect(stroke.points[0], left, top, right, bottom)
      combined.push(stroke)
      if (inside) {
        insideIds.add(stroke.id)
        insideStrokes.push(stroke)
      } else {
        outsideStrokes.push(stroke)
      }
      continue
    }

    const inRuns: DrawingPoint[][] = []
    const outRuns: DrawingPoint[][] = []
    const appendRun = (runs: DrawingPoint[][], p0: DrawingPoint, p1: DrawingPoint) => {
      const last = runs[runs.length - 1]
      if (last && samePoint(last[last.length - 1], p0)) {
        if (!samePoint(last[last.length - 1], p1)) last.push(p1)
      } else {
        runs.push(samePoint(p0, p1) ? [p0] : [p0, p1])
      }
    }

    for (let i = 1; i < stroke.points.length; i++) {
      const a = stroke.points[i - 1]
      const b = stroke.points[i]
      const clipped = clipSegmentToRect(a, b, left, top, right, bottom)
      if (!clipped) {
        appendRun(outRuns, a, b)
      } else {
        const [t0, t1] = clipped
        if (t0 > 1e-6) {
          appendRun(outRuns, a, lerpPoint(a, b, t0))
        }
        appendRun(inRuns, lerpPoint(a, b, t0), lerpPoint(a, b, t1))
        if (t1 < 1 - 1e-6) {
          appendRun(outRuns, lerpPoint(a, b, t1), b)
        }
      }
    }

    if (!inRuns.length) {
      combined.push(stroke)
      outsideStrokes.push(stroke)
    } else if (!outRuns.length) {
      combined.push(stroke)
      insideIds.add(stroke.id)
      insideStrokes.push(stroke)
    } else {
      didSplit = true
      for (const pts of outRuns) {
        const piece: DrawingStroke = { ...stroke, id: newStrokeId(), points: pts }
        combined.push(piece)
        outsideStrokes.push(piece)
      }
      for (const pts of inRuns) {
        const piece: DrawingStroke = { ...stroke, id: newStrokeId(), points: pts }
        combined.push(piece)
        insideIds.add(piece.id)
        insideStrokes.push(piece)
      }
    }
  }

  return { strokes: combined, insideIds, insideStrokes, outsideStrokes, didSplit }
}

export function cloneStrokesWithOffset(strokes: DrawingStroke[], dx = 0.03, dy = 0.03): DrawingStroke[] {
  return strokes.map(s => ({
    ...s,
    id: newStrokeId(),
    points: s.points.map(p => ({
      x: Math.max(0, Math.min(1, p.x + dx)),
      y: Math.max(0, Math.min(1, p.y + dy)),
    })),
  }))
}

export function drawStrokeOnCanvas(
  ctx: CanvasRenderingContext2D,
  stroke: DrawingStroke,
  width: number,
  height: number,
  backgroundArgb: number,
): void {
  if (!stroke.points.length) return
  const baseArgb = stroke.tool === 'ERASER' ? backgroundArgb : stroke.colorArgb
  const alpha =
    stroke.tool === 'HIGHLIGHTER'
      ? 115 / 255
      : stroke.tool === 'PENCIL'
        ? 190 / 255
        : 1
  const effectiveWidth =
    stroke.tool === 'HIGHLIGHTER'
      ? Math.max(10, stroke.strokeWidth * width * 2.6)
      : stroke.tool === 'ERASER'
        ? Math.max(12, stroke.strokeWidth * width * 2.2)
        : stroke.tool === 'PENCIL'
          ? Math.max(2, stroke.strokeWidth * width * 0.85)
          : Math.max(2.5, stroke.strokeWidth * width)

  ctx.save()
  ctx.lineCap = 'round'
  ctx.lineJoin = 'round'
  const css = argbToCss(baseArgb, alpha)
  if (stroke.points.length === 1) {
    const p = stroke.points[0]
    ctx.fillStyle = css
    ctx.beginPath()
    ctx.arc(p.x * width, p.y * height, effectiveWidth / 2, 0, Math.PI * 2)
    ctx.fill()
  } else {
    ctx.strokeStyle = css
    ctx.lineWidth = effectiveWidth
    ctx.beginPath()
    const first = stroke.points[0]
    ctx.moveTo(first.x * width, first.y * height)
    for (let i = 1; i < stroke.points.length; i++) {
      const prev = stroke.points[i - 1]
      const curr = stroke.points[i]
      const midX = ((prev.x + curr.x) * 0.5) * width
      const midY = ((prev.y + curr.y) * 0.5) * height
      ctx.quadraticCurveTo(prev.x * width, prev.y * height, midX, midY)
    }
    const last = stroke.points[stroke.points.length - 1]
    ctx.lineTo(last.x * width, last.y * height)
    ctx.stroke()
  }
  ctx.restore()
}

export function renderDrawingToCanvas(
  canvas: HTMLCanvasElement,
  doc: DrawingDocument,
  width: number,
  height: number,
  gridMode: DrawingGridMode | boolean = 'NONE',
): void {
  const ctx = canvas.getContext('2d')
  if (!ctx) return
  ctx.clearRect(0, 0, width, height)
  ctx.fillStyle = argbToCss(doc.backgroundArgb, 1)
  ctx.fillRect(0, 0, width, height)

  const resolvedGrid: DrawingGridMode =
    gridMode === true ? 'GRID' : gridMode === false ? 'NONE' : gridMode

  if (resolvedGrid !== 'NONE') {
    ctx.save()
    ctx.strokeStyle = 'rgba(110, 104, 92, 0.2)'
    ctx.lineWidth = Math.max(1, width * 0.0012)
    const step = width / 20
    if (resolvedGrid === 'GRID') {
      for (let x = step; x < width; x += step) {
        ctx.beginPath()
        ctx.moveTo(x, 0)
        ctx.lineTo(x, height)
        ctx.stroke()
      }
    }
    const yStep = resolvedGrid === 'LINES' ? width / 16 : step
    for (let y = yStep; y < height; y += yStep) {
      ctx.beginPath()
      ctx.moveTo(0, y)
      ctx.lineTo(width, y)
      ctx.stroke()
    }
    ctx.restore()
  }

  for (const stroke of doc.strokes) {
    drawStrokeOnCanvas(ctx, stroke, width, height, doc.backgroundArgb)
  }
}

export async function renderDrawingToPngBlob(
  doc: DrawingDocument,
  targetWidth = 1080,
): Promise<{ blob: Blob; width: number; height: number }> {
  const safeW = Math.max(320, Math.min(1600, Math.round(targetWidth)))
  const ratio = (doc.height || DEFAULT_DRAWING_HEIGHT) / Math.max(1, doc.width || DEFAULT_DRAWING_WIDTH)
  const safeH = Math.max(320, Math.min(2200, Math.round(safeW * ratio)))
  const canvas = document.createElement('canvas')
  canvas.width = safeW
  canvas.height = safeH
  renderDrawingToCanvas(canvas, doc, safeW, safeH, 'NONE')
  const blob = await new Promise<Blob | null>(resolve => canvas.toBlob(resolve, 'image/png'))
  if (!blob || !blob.size) throw new Error('Impossible de générer l’aperçu du dessin.')
  return { blob, width: safeW, height: safeH }
}

export function makeDrawingAttachment(
  drawingJson: string,
  previewBlob: Blob,
  width: number,
  height: number,
  existing?: NoteAttachment | null,
): NoteAttachment {
  const id = existing?.id?.trim() ? existing.id : crypto.randomUUID()
  const shortId = id.slice(0, 8)
  const stamp = Date.now()
  const previewFilename = `draw_${stamp}_${shortId}.png`
  const drawingFilename = `draw_${stamp}_${shortId}.plumedraw`
  const companionBlob = new Blob([drawingJson], { type: 'application/json' })
  return {
    id,
    filename: previewFilename,
    companionFilename: drawingFilename,
    mimeType: 'image/png',
    mediaType: 'drawing',
    width,
    height,
    durationMs: 0,
    byteSize: previewBlob.size + companionBlob.size,
    createdAt: existing?.createdAt ?? stamp,
    displayWidthPercent: existing?.displayWidthPercent ?? 100,
    blob: previewBlob,
    companionBlob,
  }
}

export const DRAWING_PALETTE = [
  '#1e1d1b', // Ink
  '#c14e22', // Terracotta
  '#2f6690', // Blue
  '#3e6b4f', // Forest
  '#9e4761', // Berry
  '#725695', // Lavender
  '#e09f3e', // Ochre
  '#6c757d', // Slate
]

export const DRAWING_WIDTH_PRESETS = [
  { label: 'Fin', value: 0.004 },
  { label: 'Moyen', value: 0.008 },
  { label: 'Épais', value: 0.016 },
]
