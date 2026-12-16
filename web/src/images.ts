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

export async function makeImage(file: File): Promise<NoteImage> {
  const format = Object.entries(mimeTypes).find(([, mime]) => mime === file.type)
  if (!format || !file.size || file.size > maxImageBytes) throw new Error('Choisis une image JPEG, PNG, WebP ou GIF de 20 Mio maximum.')
  const url = URL.createObjectURL(file)
  const image = new Image()
  try {
    image.src = url
    await image.decode()
    const id = crypto.randomUUID()
    return { id, filename: `img_${id}.${format[0]}`, mimeType: file.type,
      width: image.naturalWidth, height: image.naturalHeight, byteSize: file.size, createdAt: Date.now(), blob: file }
  } catch {
    throw new Error('Cette image est illisible.')
  } finally { URL.revokeObjectURL(url) }
}

export function imageMarker(filename: string) { return `![Image](${assetFolder}/${filename})` }
