import { strToU8, unzip, zip, type Zippable } from 'fflate'
import { androidColor, androidFormatting, androidPlainText, escapeHtml, hash, newNote, noteMarkdown, readFiles, sanitize, type IndexedNote, type Note } from './notes'
import { assetFolder, imageType, maxImageBytes, stripImageLines, withoutBlob, type NoteImage } from './images'
import { indexName } from './providers'
import { previewMarkdown } from './checklist'
import { hydrateRichImages } from './inlineImages'
import { noteToRtf, type RtfImageInput } from './rtfExport'

const archiveLimit = 200 * 1024 * 1024
const noteLimit = 8 * 1024 * 1024

function saveFile(blob: Blob, name: string) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = name
  link.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}

function filename(title: string) {
  return title.trim().replace(/[\\/:*?"<>|\u0000-\u001f]/g, '_') || 'note'
}

export async function exportBackup(notes: Note[], name = 'plume-backup.zip') {
  const files: Zippable = Object.create(null)
  const metadata: IndexedNote[] = []
  let bytes = 0
  for (const note of notes.filter(item => !item.deleted)) {
    const markdown = note.type === 'MARKDOWN'
    const id = /^[\w-]+$/.test(note.id) ? note.id : newNote(note.type).id
    const name = `${id}.${markdown ? 'md' : 'txt'}`
    const title = note.title.trim()
    const content = markdown && title ? `# ${title}\n\n${note.content}` : androidPlainText(note)
    const entry = strToU8(content)
    bytes += entry.length
    if (entry.length > noteLimit || bytes > archiveLimit) throw new Error('La sauvegarde ZIP est trop volumineuse.')
    files[name] = entry
    const formatted = !markdown && !!note.html
    metadata.push({ id, filename: name, title: note.title, type: note.type, color: androidColor(note.color),
      tagsCsv: note.tags.join(','), isPinned: note.pinned, isArchived: note.archived === true, isReadOnly: note.readOnly,
      createdAt: note.createdAt, updatedAt: note.updatedAt, webTextSize: note.paperSize,
      fontSizeOverride: note.paperSize === undefined ? undefined : note.paperSize < 16 ? 'SMALL' : note.paperSize === 16 ? 'MEDIUM' : 'LARGE',
      formattingJson: androidFormatting({ ...note, content: androidPlainText(note) }), formattedMarkdownHash: formatted ? await hash(content) : undefined,
      formattedMarkdownPlainText: formatted ? note.content : undefined, webVisualHtml: formatted ? note.html! : undefined,
      attachmentsJson: JSON.stringify((note.images ?? []).map(withoutBlob)) })
    for (const image of note.images ?? []) {
      const key = `${assetFolder}/${image.filename}`
      if (image.blob && imageType(image.filename) && !files[key]) {
        bytes += image.blob.size
        if (image.blob.size > maxImageBytes || bytes > archiveLimit) throw new Error('La sauvegarde ZIP est trop volumineuse.')
        files[key] = [new Uint8Array(await image.blob.arrayBuffer()), { level: 0 }]
      }
    }
  }
  files[indexName] = strToU8(JSON.stringify({ version: 3, notes: metadata }))
  const archive = await new Promise<Uint8Array>((resolve, reject) =>
    zip(files, (error, data) => error ? reject(error) : resolve(data)))
  saveFile(new Blob([new Uint8Array(archive)], { type: 'application/zip' }), name)
}

export async function importBackup(file: File, existing: Note[]) {
  if (file.size > archiveLimit) throw new Error('La sauvegarde ZIP dépasse 200 Mio.')
  const source = new Uint8Array(await file.arrayBuffer())
  let bytes = 0
  let exceeded = false
  let entries = 0
  const files = await new Promise<Record<string, Uint8Array>>((resolve, reject) => {
    unzip(source, { filter: item => {
      const parts = item.name.split('/')
      const isAsset = parts.length === 2 && [assetFolder, 'note_images'].includes(parts[0]) && imageType(parts[1])
      const isNote = parts.length === 1 && (item.name === indexName || /\.(md|markdown|txt)$/i.test(item.name))
      if (!isAsset && !isNote) return false
      bytes += item.originalSize
      exceeded ||= ++entries > 10000 || bytes > archiveLimit || item.originalSize > (isAsset ? maxImageBytes : noteLimit)
      return !exceeded
    } }, (error, data) => error ? reject(error) : resolve(data))
  })
  if (exceeded) throw new Error('La sauvegarde ZIP est trop volumineuse.')
  const assets = new Map<string, Blob>()
  const notes: File[] = []
  for (const [path, data] of Object.entries(files)) {
    const parts = path.split('/')
    const content = new Uint8Array(data)
    if (parts.length === 1) notes.push(new File([content], path))
    else assets.set(parts[1], new Blob([content], { type: imageType(parts[1]) }))
  }
  return readFiles(notes, existing, assets)
}

export type ExportFormat = 'md' | 'rtf' | 'txt' | 'html' | 'pdf' | 'zip'

async function toRtfImage(image: NoteImage): Promise<RtfImageInput | null> {
  if (!image.blob) return null
  const mime = image.mimeType || imageType(image.filename) || image.blob.type
  if (mime === 'image/png' || mime === 'image/jpeg') {
    return {
      filename: image.filename,
      mimeType: mime,
      bytes: new Uint8Array(await image.blob.arrayBuffer()),
      width: image.width,
      height: image.height,
      displayWidthPercent: image.displayWidthPercent,
    }
  }
  const url = URL.createObjectURL(image.blob)
  try {
    const img = new Image()
    img.src = url
    await img.decode()
    const canvas = document.createElement('canvas')
    canvas.width = Math.max(1, img.naturalWidth || image.width || 600)
    canvas.height = Math.max(1, img.naturalHeight || image.height || 400)
    const ctx = canvas.getContext('2d')
    if (!ctx) return null
    ctx.drawImage(img, 0, 0)
    const png = await new Promise<Blob | null>(resolve => canvas.toBlob(resolve, 'image/png'))
    if (!png) return null
    return {
      filename: image.filename,
      mimeType: 'image/png',
      bytes: new Uint8Array(await png.arrayBuffer()),
      width: canvas.width,
      height: canvas.height,
      displayWidthPercent: image.displayWidthPercent,
    }
  } finally {
    URL.revokeObjectURL(url)
  }
}

export async function exportNote(note: Note, format: ExportFormat, language: string) {
  const stem = filename(note.title)
  const prefix = note.title.trim()
  if (format === 'zip') return exportBackup([note], `${stem}.zip`)
  if (format === 'rtf') {
    const rtfImages: RtfImageInput[] = []
    for (const image of note.images ?? []) {
      const converted = await toRtfImage(image)
      if (converted) rtfImages.push(converted)
    }
    const rtf = noteToRtf(note, rtfImages)
    saveFile(new Blob([rtf], { type: 'application/rtf' }), `${stem}.rtf`)
    return
  }
  if (format === 'md' || format === 'txt') {
    const text = prefix ? `${format === 'md' ? '# ' : ''}${prefix}\n\n` : ''
    const content = format === 'md' ? noteMarkdown(note) : stripImageLines(androidPlainText(note))
    saveFile(new Blob([text, content], { type: format === 'md' ? 'text/markdown' : 'text/plain' }), `${stem}.${format}`)
    return
  }
  const images: Record<string, string> = Object.create(null)
  for (const image of note.images ?? []) {
    if (!image.blob || !imageType(image.filename)) continue
    const reader = new FileReader()
    images[image.filename] = await new Promise<string>((resolve, reject) => {
      reader.onload = () => resolve(String(reader.result))
      reader.onerror = reject
      reader.readAsDataURL(image.blob!.slice(0, image.blob!.size, imageType(image.filename)))
    })
  }
  const widths = Object.fromEntries((note.images ?? []).map(image => [image.filename, Math.max(30, Math.min(100, Number(image.displayWidthPercent) || 92))]))
  const render = document.createElement('div')
  render.innerHTML = note.type === 'MARKDOWN' ? previewMarkdown(note.content, images, true, widths)
    : sanitize(note.html ?? escapeHtml(note.content).replaceAll('\n', '<br>'))
  if (note.type === 'SIMPLE') hydrateRichImages(render, images, widths)
  const attached = (note.images ?? []).filter(image => Object.hasOwn(images, image.filename) &&
    !note.content.includes(`plume-assets/${image.filename})`))
    .map(image => `<p><img src="${escapeHtml(images[image.filename])}" alt=""></p>`).join('')
  const html = `<!doctype html><html lang="${language}"><meta charset="utf-8"><title>${escapeHtml(prefix || stem)}</title>
    <style>body{font:16px/1.5 system-ui;margin:2rem;color:#222}img{max-width:100%;height:auto;break-inside:avoid}
    .plume-inline-media{display:block}.plume-inline-media>span{display:none}pre{white-space:pre-wrap}table{border-collapse:collapse}
    td,th{border:1px solid #bbb;padding:.4em}</style><main><h1>${escapeHtml(prefix)}</h1>${render.innerHTML}${attached}</main></html>`
  if (format === 'html') {
    saveFile(new Blob([html], { type: 'text/html' }), `${stem}.html`)
    return
  }
  const frame = document.createElement('iframe')
  frame.title = 'PDF'
  frame.style.cssText = 'position:fixed;width:0;height:0;border:0'
  frame.onload = () => {
    const target = frame.contentWindow
    if (!target) { frame.remove(); return }
    target.addEventListener('afterprint', () => frame.remove(), { once: true })
    target.focus()
    target.print()
  }
  frame.srcdoc = html
  document.body.append(frame)
}
