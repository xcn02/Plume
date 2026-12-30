import type { NoteAttachment } from './images'

export const DEFAULT_DRAWING_WIDTH = 1200
export const DEFAULT_DRAWING_HEIGHT = 1500
export const DEFAULT_BACKGROUND_ARGB = 0xffffffff
export const DEFAULT_INK_ARGB = 0xff1e1d1b

export type DrawingTool = 'PEN' | 'PENCIL' | 'HIGHLIGHTER' | 'ERASER'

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
  showGrid = false,
): void {
  const ctx = canvas.getContext('2d')
  if (!ctx) return
  ctx.clearRect(0, 0, width, height)
  ctx.fillStyle = argbToCss(doc.backgroundArgb, 1)
  ctx.fillRect(0, 0, width, height)

  if (showGrid) {
    ctx.save()
    ctx.strokeStyle = 'rgba(120, 114, 102, 0.16)'
    ctx.lineWidth = Math.max(1, width * 0.0012)
    const step = width / 20
    for (let x = step; x < width; x += step) {
      ctx.beginPath()
      ctx.moveTo(x, 0)
      ctx.lineTo(x, height)
      ctx.stroke()
    }
    for (let y = step; y < height; y += step) {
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
  renderDrawingToCanvas(canvas, doc, safeW, safeH, false)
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
