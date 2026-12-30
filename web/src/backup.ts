import { strToU8, unzip, zip, type Zippable } from 'fflate'
import { documentToMarkdown, documentToPlainText, documentToPreviewHtml } from './blockDocument'
import { assetFolder, assetType, imageType, isSupportedAsset, maxImageBytes, stripImageLines, withoutBlob, type NoteImage } from './images'
import { tr } from './locale'
import { androidColor, escapeHtml, newNote, noteDocument, noteMarkdown, readFiles, type IndexedNote, type Note } from './notes'
import { indexName } from './providers'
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
    const id = /^[\w-]+$/.test(note.id) ? note.id : newNote(note.type).id
    const doc = noteDocument(note)
    const markdown = note.type === 'MARKDOWN' || Boolean(note.document)
    const fileName = `${id}.${markdown ? 'md' : 'txt'}`
    const title = note.title.trim()
    const body = markdown ? documentToMarkdown(doc) : documentToPlainText(doc)
    const content = markdown && title ? `# ${title}\n\n${body}` : (title ? `${title}\n\n${body}` : body)
    const entry = strToU8(content)
    bytes += entry.length
    if (entry.length > noteLimit || bytes > archiveLimit) throw new Error('La sauvegarde ZIP est trop volumineuse.')
    files[fileName] = entry
    metadata.push({
      id,
      filename: fileName,
      title: note.title,
      type: note.type,
      color: androidColor(note.color),
      tagsCsv: note.tags.join(','),
      isPinned: note.pinned,
      isArchived: note.archived === true,
      isReadOnly: note.readOnly,
      createdAt: note.createdAt,
      updatedAt: note.updatedAt,
      webTextSize: note.paperSize,
      fontStyleOverride: note.fontStyle,
      fontSizeOverride: note.paperSize === undefined ? undefined : note.paperSize < 16 ? 'SMALL' : note.paperSize === 16 ? 'MEDIUM' : 'LARGE',
      attachmentsJson: JSON.stringify((note.images ?? []).map(withoutBlob)),
      documentJson: JSON.stringify(doc),
      schemaVersion: doc.schemaVersion,
    })
    for (const attachment of note.images ?? []) {
      const key = `${assetFolder}/${attachment.filename}`
      if (attachment.blob && isSupportedAsset(attachment.filename) && !files[key]) {
        bytes += attachment.blob.size
        if (attachment.blob.size > maxImageBytes || bytes > archiveLimit) throw new Error('La sauvegarde ZIP est trop volumineuse.')
        files[key] = [new Uint8Array(await attachment.blob.arrayBuffer()), { level: 0 }]
      }
      if (attachment.companionFilename && attachment.companionBlob && isSupportedAsset(attachment.companionFilename)) {
        const compKey = `${assetFolder}/${attachment.companionFilename}`
        if (!files[compKey]) {
          bytes += attachment.companionBlob.size
          if (attachment.companionBlob.size > maxImageBytes || bytes > archiveLimit) throw new Error('La sauvegarde ZIP est trop volumineuse.')
          files[compKey] = [new Uint8Array(await attachment.companionBlob.arrayBuffer()), { level: 0 }]
        }
      }
    }
  }
  files[indexName] = strToU8(JSON.stringify({ version: 4, notes: metadata }))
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
      const isAsset = parts.length === 2 && [assetFolder, 'note_images'].includes(parts[0]) && isSupportedAsset(parts[1])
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
    else assets.set(parts[1], new Blob([content], { type: assetType(parts[1]) }))
  }
  return readFiles(notes, existing, assets)
}

export type ExportFormat = 'md' | 'rtf' | 'txt' | 'html' | 'pdf' | 'zip'

async function toRtfImage(image: NoteImage): Promise<RtfImageInput | null> {
  if (!image.blob || !imageType(image.filename)) return null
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
    const content = format === 'md' ? noteMarkdown(note) : stripImageLines(documentToPlainText(noteDocument(note)))
    saveFile(new Blob([text, content], { type: format === 'md' ? 'text/markdown' : 'text/plain' }), `${stem}.${format}`)
    return
  }
  const assetDataUrls: Record<string, string> = Object.create(null)
  for (const attachment of note.images ?? []) {
    const mime = assetType(attachment.filename)
    if (!attachment.blob || !mime || mime === 'application/json') continue
    const reader = new FileReader()
    assetDataUrls[attachment.filename] = await new Promise<string>((resolve, reject) => {
      reader.onload = () => resolve(String(reader.result))
      reader.onerror = reject
      reader.readAsDataURL(attachment.blob!.slice(0, attachment.blob!.size, mime))
    })
  }
  const doc = noteDocument(note)
  const bodyHtml = documentToPreviewHtml(doc, assetDataUrls, undefined, tr('Copier le lien'))
  const placedFilenames = new Set(
    doc.blocks.flatMap(b =>
      b.type === 'image' || b.type === 'audio'
        ? [b.filename]
        : b.type === 'drawing'
          ? [b.previewFilename]
          : [],
    ),
  )
  const attached = (note.images ?? [])
    .filter(att => Object.hasOwn(assetDataUrls, att.filename) && !placedFilenames.has(att.filename))
    .map(att => imageType(att.filename)
      ? `<p><img src="${escapeHtml(assetDataUrls[att.filename])}" alt=""></p>`
      : `<div class="audio-block-preview"><strong>🎵 ${escapeHtml(att.filename)}</strong><audio controls src="${escapeHtml(assetDataUrls[att.filename])}"></audio></div>`)
    .join('')
  const html = `<!doctype html><html lang="${language}"><meta charset="utf-8"><title>${escapeHtml(prefix || stem)}</title>
    <style>body{font:16px/1.5 system-ui;margin:2rem;color:#222}img{max-width:100%;height:auto;break-inside:avoid}
    pre{white-space:pre-wrap;background:#f4f0e8;padding:.8rem;border-radius:8px}table{border-collapse:collapse;margin:.8rem 0}
    td,th{border:1px solid #bbb;padding:.45em .7em}th{background:#f1ece3}blockquote{border-left:3px solid #c14e22;padding-left:.8rem;color:#555}
    .plume-callout{padding:.75rem 1rem;border-radius:8px;border-left:4px solid #3f6e8e;background:#eef5fa;margin:.6rem 0}
    .plume-callout-warning{border-left-color:#9e6b1e;background:#faf1d8}
    .plume-callout-tip{border-left-color:#3e6b4f;background:#eaf4ec}
    .audio-block-preview{display:grid;gap:.4rem;padding:.75rem;border:1px solid #ddd;border-radius:8px;margin:.6rem 0}
    .section-copy-btn,.code-block-head button{display:none}</style><main><h1>${escapeHtml(prefix)}</h1>${bodyHtml}${attached}</main></html>`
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
