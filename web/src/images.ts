export const assetFolder = '.plume-assets'
export const maxImageBytes = 20 * 1024 * 1024

export type MediaKind = 'image' | 'audio' | 'drawing'

const mimeTypes: Record<string, string> = {
  jpg: 'image/jpeg',
  jpeg: 'image/jpeg',
  png: 'image/png',
  webp: 'image/webp',
  gif: 'image/gif',
}

const audioMimeTypes: Record<string, string> = {
  mp3: 'audio/mpeg',
  m4a: 'audio/mp4',
  aac: 'audio/aac',
  wav: 'audio/wav',
  ogg: 'audio/ogg',
  opus: 'audio/opus',
  webm: 'audio/webm',
  flac: 'audio/flac',
}

export function imageType(filename: string): string | undefined {
  return /^[\w.-]+\.(?:jpg|jpeg|png|webp|gif)$/i.test(filename)
    ? mimeTypes[filename.split('.').pop()!.toLowerCase()]
    : undefined
}

export function audioType(filename: string): string | undefined {
  return /^[\w.-]+\.(?:mp3|m4a|aac|wav|ogg|opus|webm|flac)$/i.test(filename)
    ? audioMimeTypes[filename.split('.').pop()!.toLowerCase()]
    : undefined
}

export function drawingDataType(filename: string): string | undefined {
  return /^[\w.-]+\.plumedraw$/i.test(filename) ? 'application/json' : undefined
}

export function assetType(filename: string): string | undefined {
  return imageType(filename) ?? audioType(filename) ?? drawingDataType(filename)
}

export function isSupportedAsset(filename: string): boolean {
  return Boolean(assetType(filename))
}

export type ImageInfo = {
  id: string
  filename: string
  companionFilename?: string
  mimeType: string
  mediaType?: MediaKind
  width?: number
  height?: number
  durationMs?: number
  byteSize?: number
  createdAt?: number
  displayWidthPercent?: number
}
export type NoteImage = ImageInfo & { blob?: Blob; companionBlob?: Blob }
export type NoteAttachment = NoteImage

export function imageMetadata(raw?: string): NoteImage[] {
  try {
    const value: unknown = JSON.parse(raw ?? '[]')
    if (!Array.isArray(value)) return []
    const names = new Set<string>()
    return value.flatMap(item => {
      if (!item || item.isEncrypted || typeof item.id !== 'string' || typeof item.filename !== 'string' || names.has(item.filename)) return []
      const mimeType = assetType(item.filename)
      if (!mimeType) return []
      const rawKind = String(item.mediaType ?? '').toLowerCase()
      const isDrawing =
        rawKind === 'drawing' ||
        (typeof item.companionFilename === 'string' && Boolean(drawingDataType(item.companionFilename))) ||
        item.filename.startsWith('draw_')
      const isAudio = !isDrawing && (Boolean(audioType(item.filename)) || rawKind === 'audio')
      const companionFilename =
        typeof item.companionFilename === 'string' && drawingDataType(item.companionFilename)
          ? item.companionFilename
          : undefined
      names.add(item.filename)
      return [{
        id: item.id,
        filename: item.filename,
        ...(companionFilename ? { companionFilename } : {}),
        mimeType,
        mediaType: isDrawing ? 'drawing' as const : isAudio ? 'audio' as const : 'image' as const,
        width: item.width,
        height: item.height,
        durationMs: typeof item.durationMs === 'number' ? item.durationMs : undefined,
        byteSize: item.byteSize,
        createdAt: item.createdAt,
        displayWidthPercent: item.displayWidthPercent,
      }]
    })
  } catch { return [] }
}

export function mergedImageMetadata(images: NoteImage[], previous?: string): string {
  let records: unknown[] = []
  try {
    const value: unknown = JSON.parse(previous ?? '[]')
    if (Array.isArray(value)) records = value
  } catch { /* Older indices may have no image metadata. */ }
  const editable = new Set(imageMetadata(previous).map(image => image.filename))
  const untouched = records.filter(record => record && typeof record === 'object' &&
    'filename' in record && typeof record.filename === 'string' && !editable.has(record.filename))
  return JSON.stringify([...untouched, ...images.map(withoutBlob)])
}

export function withoutBlob({ blob: _blob, companionBlob: _companionBlob, ...metadata }: NoteImage): ImageInfo { return metadata }

const hasImageExt = (file: Blob) => file instanceof File && /\.(?:jpg|jpeg|png|webp|gif|bmp)$/i.test(file.name)
const isImageBlob = (file: Blob) => file.type.startsWith('image/') || (!file.type && hasImageExt(file))
const hasAudioExt = (file: Blob) => file instanceof File && /\.(?:mp3|m4a|aac|wav|ogg|opus|webm|flac)$/i.test(file.name)
const isAudioBlob = (file: Blob) => file.type.startsWith('audio/') || (!file.type && hasAudioExt(file))

export async function makeImage(file: Blob): Promise<NoteImage> {
  if (!file.size || file.size > maxImageBytes || !isImageBlob(file)) {
    throw new Error('Choisis une image JPEG, PNG, WebP ou GIF de 20 Mio maximum.')
  }
  const url = URL.createObjectURL(file)
  const image = new Image()
  try {
    image.src = url
    await image.decode()
    let format = Object.entries(mimeTypes).find(([, mime]) => mime === file.type)
    let finalBlob: Blob = file
    if (!format) {
      const canvas = document.createElement('canvas')
      canvas.width = Math.max(1, image.naturalWidth)
      canvas.height = Math.max(1, image.naturalHeight)
      const ctx = canvas.getContext('2d')
      if (!ctx) throw new Error('Cette image est illisible.')
      ctx.drawImage(image, 0, 0)
      const png = await new Promise<Blob | null>(resolve => canvas.toBlob(resolve, 'image/png'))
      if (!png || !png.size || png.size > maxImageBytes) {
        throw new Error('Choisis une image JPEG, PNG, WebP ou GIF de 20 Mio maximum.')
      }
      finalBlob = png
      format = ['png', 'image/png']
    }
    const id = crypto.randomUUID()
    return {
      id,
      filename: `img_${id}.${format[0]}`,
      mimeType: format[1],
      mediaType: 'image',
      width: image.naturalWidth,
      height: image.naturalHeight,
      byteSize: finalBlob.size,
      createdAt: Date.now(),
      blob: finalBlob,
    }
  } catch (err) {
    if (err instanceof Error && err.message.startsWith('Choisis une image')) throw err
    throw new Error('Cette image est illisible.')
  } finally { URL.revokeObjectURL(url) }
}

async function probeAudioDurationMs(file: Blob): Promise<number> {
  if (typeof Audio === 'undefined') return 0
  const url = URL.createObjectURL(file)
  try {
    return await new Promise<number>(resolve => {
      const audio = new Audio()
      const done = (ms: number) => {
        audio.src = ''
        resolve(ms)
      }
      audio.preload = 'metadata'
      audio.onloadedmetadata = () => {
        const dur = Number.isFinite(audio.duration) ? Math.round(audio.duration * 1000) : 0
        done(Math.max(0, dur))
      }
      audio.onerror = () => done(0)
      audio.src = url
      window.setTimeout(() => done(0), 2000)
    })
  } finally {
    URL.revokeObjectURL(url)
  }
}

export async function makeAudio(file: Blob): Promise<NoteImage> {
  if (!file.size || file.size > maxImageBytes || !isAudioBlob(file)) {
    throw new Error('Choisis un fichier audio (MP3, M4A, WAV, OGG, WebM) de 20 Mio maximum.')
  }
  const extFromName = file instanceof File ? file.name.split('.').pop()?.toLowerCase() : undefined
  const extFromMime = Object.entries(audioMimeTypes).find(([, mime]) => mime === file.type)?.[0]
  const ext = (extFromMime ?? (extFromName && audioMimeTypes[extFromName] ? extFromName : 'mp3'))
  const mimeType = audioMimeTypes[ext] ?? (file.type || 'audio/mpeg')
  const id = crypto.randomUUID()
  const durationMs = await probeAudioDurationMs(file)
  return {
    id,
    filename: `aud_${id}.${ext}`,
    mimeType,
    mediaType: 'audio',
    durationMs,
    byteSize: file.size,
    createdAt: Date.now(),
    blob: file,
  }
}

export function clipboardImageFiles(data: DataTransfer | null): File[] {
  if (!data) return []
  const items = Array.from(data.items ?? [])
    .filter(item => item.kind === 'file' && (item.type.startsWith('image/') || !item.type))
    .map(item => item.getAsFile())
    .filter((file): file is File => Boolean(file && file.size > 0 && isImageBlob(file)))
  if (items.length > 0) return items
  return Array.from(data.files ?? []).filter(file => file.size > 0 && isImageBlob(file))
}

export function imageMarker(filename: string) { return `![Image](${assetFolder}/${filename})` }

export function imageSegments(content: string, filenames: ReadonlySet<string>) {
  const segments: { offset: number; text: string; filename?: string }[] = []
  let offset = 0
  for (const match of content.matchAll(/^!\[[^\]\n]*\]\(\.?plume-assets\/([\w.-]+)\)(?:\r?\n|$)/gm)) {
    if (!filenames.has(match[1])) continue
    segments.push({ offset, text: content.slice(offset, match.index) })
    segments.push({ offset: match.index, text: match[0], filename: match[1] })
    offset = match.index + match[0].length
  }
  segments.push({ offset, text: content.slice(offset) })
  return segments
}

export function insertImageLines(text: string, offset: number, images: NoteImage[]) {
  const markers = images.map(image => imageMarker(image.filename)).join('\n')
  const before = text.slice(0, offset)
  const after = text.slice(offset)
  const block = `${before && !before.endsWith('\n') ? '\n' : ''}${markers}${after.startsWith('\n') ? '' : '\n'}`
  return { text: before + block + after, caret: before.length + block.length + Number(after.startsWith('\n')) }
}

export function stripImageLines(content: string): string {
  return content
    .replace(/^!\[[^\]\n]*\]\(\.?plume-assets\/[^)]+\)(?:<!--plume-draw:[^>]*-->)?\r?\n?/gm, '')
    .replace(/^\[🎵[^\]]*\]\(\.?plume-assets\/[^)]+\)\r?\n?/gm, '')
}
