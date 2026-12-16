export const assetFolder = '.plume-assets'
export const maxImageBytes = 20 * 1024 * 1024
const mimeTypes: Record<string, string> = { jpg: 'image/jpeg', jpeg: 'image/jpeg', png: 'image/png', webp: 'image/webp', gif: 'image/gif' }

export function imageType(filename: string): string | undefined {
  return /^[\w-]+\.(?:jpg|jpeg|png|webp|gif)$/i.test(filename)
    ? mimeTypes[filename.split('.').pop()!.toLowerCase()] : undefined
}

export type ImageInfo = {
  id: string; filename: string; mimeType: string; width?: number; height?: number
  byteSize?: number; createdAt?: number; displayWidthPercent?: number
}
export type NoteImage = ImageInfo & { blob?: Blob }

export function imageMetadata(raw?: string): NoteImage[] {
  try {
    const value: unknown = JSON.parse(raw ?? '[]')
    if (!Array.isArray(value)) return []
    const names = new Set<string>()
    return value.flatMap(item => {
      if (!item || item.isEncrypted || typeof item.id !== 'string' || typeof item.filename !== 'string' || names.has(item.filename)) return []
      const mimeType = imageType(item.filename)
      if (!mimeType) return []
      names.add(item.filename)
      return [{ id: item.id, filename: item.filename, mimeType,
        width: item.width, height: item.height, byteSize: item.byteSize, createdAt: item.createdAt,
        displayWidthPercent: item.displayWidthPercent }]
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

export function withoutBlob({ blob: _blob, ...metadata }: NoteImage): ImageInfo { return metadata }

const hasImageExt = (file: Blob) => file instanceof File && /\.(?:jpg|jpeg|png|webp|gif|bmp)$/i.test(file.name)
const isImageBlob = (file: Blob) => file.type.startsWith('image/') || (!file.type && hasImageExt(file))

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
  return content.replace(/^!\[[^\]\n]*\]\(\.?plume-assets\/[^)]+\)\r?\n?/gm, '')
}
