import { local } from './locale'
import { assetFolder, imageMetadata, maxImageBytes, type NoteImage } from './images'
import DOMPurify from 'dompurify'
import { openDB, type DBSchema } from 'idb'
import { marked } from 'marked'
import TurndownService from 'turndown'

export type NoteType = 'SIMPLE' | 'MARKDOWN'
export const colors = {
  PAPER: ['Papier', '#ffffff', '#21201e', '#c14e22'],
  SAGE: ['Sauge', '#eaf4ec', '#1f3025', '#3e6b4f'],
  TERRACOTTA: ['Terracotta', '#fcebe4', '#36211b', '#c14e22'],
  HONEY: ['Miel', '#faf1d8', '#332b19', '#9e6b1e'],
  SKY: ['Ciel', '#e8f1f7', '#1d2933', '#3f6e8e'],
  LAVENDER: ['Lavande', '#f1ecf8', '#292336', '#725695'],
  ROSE: ['Rose', '#f9e9ee', '#352128', '#9e4761'],
  SLATE: ['Ardoise', '#eceef0', '#25282b', '#535e68'],
} as const
export type NoteColor = keyof typeof colors

const androidColors = { HONEY: 'OCHRE', SKY: 'MIST_BLUE', ROSE: 'ROSE_CLAY' } as const
type AndroidColor = typeof androidColors[keyof typeof androidColors]
export function androidColor(color: NoteColor) {
  return androidColors[color as keyof typeof androidColors] ?? color
}
function webColor(color?: string): NoteColor {
  return (Object.entries(androidColors).find(([, value]) => value === color)?.[0] ??
    (color && Object.hasOwn(colors, color) ? color : 'PAPER')) as NoteColor
}

export type FontStyle = 'SANS' | 'SERIF' | 'MONO'
export interface NoteRevision {
  id: string
  title: string
  content: string
  html: string | null
  createdAt: number
}

export interface Note {
  id: string
  title: string
  content: string
  html: string | null
  type: NoteType
  color: NoteColor
  tags: string[]
  pinned: boolean
  deleted: boolean
  createdAt: number
  updatedAt: number
  source?: string
  importedHash?: string
  readOnly?: boolean
  images?: NoteImage[]
  paperSize?: number
  fontStyle?: FontStyle
  vaulted?: boolean
  archived?: boolean
  encryptedPayload?: string
  revisions?: NoteRevision[]
  connection?: NoteConnection
}

export interface NoteConnection {
  storage: string
  remoteId?: string
  filename?: string
  uuid?: string
  contentHash?: string
  entryHash?: string
  localHash?: string
  issue?: string
}

interface PlumeDb extends DBSchema {
  notes: { key: string; value: Note }
  settings: { key: string; value: { id: string; handle: FileSystemDirectoryHandle } }
}
const db = openDB<PlumeDb>('plume-web', 2, {
  upgrade(database, version) {
    if (version < 1) database.createObjectStore('notes', { keyPath: 'id' })
    database.createObjectStore('settings')
  },
})
export const getDirectory = async () => (await db).get('settings', 'directory')
export const rememberDirectory = async (id: string, handle: FileSystemDirectoryHandle) => (await db).put('settings', { id, handle }, 'directory')
export const clearDirectory = async () => (await db).delete('settings', 'directory')
export const loadNotes = async () => (await db).getAll('notes')
export const saveNote = async (note: Note) => (await db).put('notes', note)
export async function saveNotes(notes: Note[]) {
  const tx = (await db).transaction('notes', 'readwrite')
  await Promise.all([...notes.map(note => tx.store.put(note)), tx.done])
}
export async function removeNotes(ids: string[]) {
  if (!ids.length) return
  const tx = (await db).transaction('notes', 'readwrite')
  await Promise.all([...ids.map(id => tx.store.delete(id)), tx.done])
}

export function newNote(type: NoteType): Note {
  const now = Date.now()
  return { id: crypto.randomUUID(), title: '', content: '', html: null, type, color: 'PAPER',
    tags: [], pinned: false, deleted: false, createdAt: now, updatedAt: now }
}

DOMPurify.addHook('uponSanitizeAttribute', (_element, data) => {
  if (data.attrName !== 'style') return
  const allowed = data.attrValue.split(';').map(value => value.trim()).filter(value =>
    /^(?:color|background-color):\s*(?:#[0-9a-f]{3,8}|rgba?\([0-9., %]+\))$/i.test(value) ||
    /^font-size:\s*(?:1[0-9]|2[0-9]|3[0-6])px$/i.test(value)
  )
  data.attrValue = allowed.join(';')
  data.keepAttr = allowed.length > 0
})

DOMPurify.addHook('afterSanitizeAttributes', node => {
  if (node.nodeName === 'A' && node.hasAttribute('href')) {
    const href = node.getAttribute('href') ?? ''
    if (/^plume:\/\//i.test(href)) {
      node.removeAttribute('target')
      node.removeAttribute('rel')
    } else {
      node.setAttribute('target', '_blank')
      node.setAttribute('rel', 'noopener noreferrer')
    }
  }
})

export function sanitize(html: string): string {
  return DOMPurify.sanitize(html, {
    USE_PROFILES: { html: true },
    ALLOWED_URI_REGEXP: /^(?:(?:(?:f|ht)tps?|mailto|tel|plume):|[^a-z]|[a-z+.-]+(?:[^a-z+.:-]|$))/i,
    FORBID_TAGS: ['img', 'video', 'audio', 'source', 'iframe', 'form', 'style'],
    FORBID_ATTR: ['src', 'srcset', 'ping', 'poster', 'background'],
  })
}

export function markdownHtml(content: string): string {
  return sanitize(marked.parse(content, { async: false, gfm: true }))
}

export function escapeHtml(text: string): string {
  return text.replace(/[&<>"']/g, char => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[char]!)
}

const turndown = new TurndownService({ headingStyle: 'atx', codeBlockStyle: 'fenced', emDelimiter: '*' })
turndown.keep(node => ['SPAN', 'FONT', 'MARK', 'U'].includes(node.nodeName))
turndown.addRule('checkbox', {
  filter: node => node.nodeName === 'INPUT' && node.getAttribute('type') === 'checkbox',
  replacement: (_content, node) => (node as HTMLInputElement).hasAttribute('checked') ? '[x] ' : '[ ] ',
})
turndown.addRule('plume-image', {
  filter: node => node.nodeName === 'SPAN' && node.hasAttribute('data-plume-image'),
  replacement: (_content, node) => `\n\n${node.textContent ?? ''}\n\n`,
})
turndown.addRule('strike', { filter: node => ['S', 'STRIKE', 'DEL'].includes(node.nodeName), replacement: content => `~~${content}~~` })
turndown.addRule('gfm-table', {
  filter: 'table',
  replacement: (_content, node) => {
    const table = node as HTMLTableElement
    const trs = Array.from(table.querySelectorAll('tr'))
    if (!trs.length) return ''
    const rows = trs.map(tr =>
      Array.from(tr.querySelectorAll('th, td')).map(cell =>
        (cell.textContent ?? '').replace(/\r?\n/g, ' ').replace(/\|/g, '\\|').trim(),
      ),
    )
    const width = Math.max(1, ...rows.map(r => r.length))
    const pad = (r: string[]) => Array.from({ length: width }, (_, i) => r[i] ?? '')
    const header = pad(rows[0])
    const sep = Array.from({ length: width }, () => '---')
    const body = rows.slice(1).map(pad)
    return '\n\n' + [
      `| ${header.join(' | ')} |`,
      `| ${sep.join(' | ')} |`,
      ...body.map(r => `| ${r.join(' | ')} |`),
    ].join('\n') + '\n\n'
  },
})
export function htmlToText(html: string): string {
  const rendered = document.createElement('template')
  rendered.innerHTML = html.replace(/<\/(p|li|h[1-6]|pre|blockquote)>/gi, '</$1>\n').replace(/<br\s*\/?>/gi, '\n')
  return rendered.content.textContent?.trimEnd() ?? ''
}

export const htmlToMarkdown = (html: string) => turndown.turndown(sanitize(html))
export function noteMarkdown(note: Note): string { return note.html === null ? note.content : htmlToMarkdown(note.html) }

export type IndexedNote = {
  id?: string; filename?: string; title?: string; type?: NoteType; color?: NoteColor | AndroidColor
  tagsCsv?: string; isPinned?: boolean; isArchived?: boolean; isVaulted?: boolean; createdAt?: number; updatedAt?: number
  isReadOnly?: boolean; attachmentsJson?: string
  webTextSize?: number; fontSizeOverride?: string; fontStyleOverride?: string; webVisualHtml?: string
  formattedMarkdownHash?: string; formattedMarkdownPlainText?: string; formattingJson?: string
}

export function cleanMarkdownExcerpt(raw: string): string {
  if (!raw) return ''
  let text = raw
    // Strip inline image markers (plume-assets and generic markdown images)
    .replace(/^!\[[^\]]*\]\([^)]+\)\s*$/gm, '')
    .replace(/!\[([^\]]*)\]\([^)]+\)/g, '$1')
    // Replace internal/external links with their visible label
    .replace(/\[([^\]]+)\]\((?:plume:\/\/|https?:\/\/|mailto:)[^)]+\)/g, '$1')
    // Strip fenced code markers
    .replace(/^```[^\n]*$/gm, '')
    // Strip heading prefixes
    .replace(/^\s{0,3}#{1,6}\s+/gm, '')
    // Strip blockquote prefixes
    .replace(/^\s{0,3}>\s?/gm, '')
    // Convert task markers to clean unicode checkboxes
    .replace(/^\s*[-+*]\s+\[[xX]\]\s*/gm, '☑ ')
    .replace(/^\s*[-+*]\s+\[\s\]\s*/gm, '☐ ')
    // Strip horizontal rules and table separator rows
    .replace(/^\s*(?:[-*_]\s*){3,}$/gm, '')
    .replace(/^\s*\|?(?:\s*:?-+:?\s*\|)+\s*:?-+:?\s*\|?\s*$/gm, '')
    // Strip table pipes gently into spaces
    .replace(/\|/g, ' · ')
    // Strip bold/italic/strike/highlight/code inline markers
    .replace(/(\*\*|__)(.*?)\1/g, '$2')
    .replace(/(~~)(.*?)\1/g, '$2')
    .replace(/(==)(.*?)\1/g, '$2')
    .replace(/`([^`]+)`/g, '$1')
    .replace(/(^|\s)\*([^*\n]+)\*(?=\s|$|[.,;:!?])/g, '$1$2')
    .replace(/(^|\s)_([^_\n]+)_(?=\s|$|[.,;:!?])/g, '$1$2')
    // Strip simple HTML tags left over from rich/copied content
    .replace(/<\/?(?:u|s|b|i|em|strong|mark|span|font|br|p|div)\b[^>]*>/gi, ' ')
    // Decode common HTML entities
    .replace(/&nbsp;/gi, ' ')
    .replace(/&amp;/gi, '&')
    .replace(/&lt;/gi, '<')
    .replace(/&gt;/gi, '>')
    .replace(/&quot;/gi, '"')
    .replace(/&#39;|&apos;/gi, "'")
    // Normalize excessive spaces and empty lines
    .replace(/[ \t]{2,}/g, ' ')
    .replace(/\s·\s(?:·\s)+/g, ' · ')
    .replace(/^\s*·\s*|\s*·\s*$/gm, '')
    .replace(/\n{3,}/g, '\n\n')
    .trim()
  return text
}

type Span = {
  start: number; end: number; bold?: boolean; italic?: boolean; underline?: boolean; strikethrough?: boolean
  textColorHex?: string; highlightHex?: string; fontScale?: number; linkUrl?: string
}

export function androidPlainText(note: Note): string {
  if (note.type !== 'SIMPLE' || !note.html) return note.content
  const template = document.createElement('template')
  template.innerHTML = sanitize(note.html)
  let cursor = 0
  let text = ''
  for (const link of template.content.querySelectorAll('a[href]')) {
    const label = link.textContent ?? ''
    const url = link.getAttribute('href') ?? ''
    if (!label || !/^https?:\/\//i.test(url) || label === url) continue
    const index = note.content.indexOf(label, cursor)
    if (index < 0) continue
    const end = index + label.length
    text += `${note.content.slice(cursor, end)} (${url})`
    cursor = end
  }
  return text + note.content.slice(cursor)
}

export function androidFormatting(note: Note): string {
  if (!note.html || note.type !== 'SIMPLE') return ''
  const template = document.createElement('template')
  template.innerHTML = sanitize(note.html)
  const walker = document.createTreeWalker(template.content, NodeFilter.SHOW_TEXT)
  const spans: Span[] = []
  let offset = 0
  for (let node = walker.nextNode(); node; node = walker.nextNode()) {
    const value = node.textContent ?? ''
    if (!value) continue
    const start = note.content.indexOf(value, offset)
    if (start < 0) continue
    offset = start + value.length
    const span: Span = { start, end: offset }
    for (let parent = node.parentElement; parent; parent = parent.parentElement) {
      if (parent.matches('strong,b')) span.bold = true
      if (parent.matches('em,i')) span.italic = true
      if (parent.matches('u')) span.underline = true
      if (parent.matches('del,s,strike')) span.strikethrough = true
      if (parent.matches('h1,h2')) span.fontScale ??= 1.5
      if (parent.matches('h3,h4,h5,h6')) span.fontScale ??= 1.25
      if (parent.matches('a[href]')) {
        const href = parent.getAttribute('href') ?? ''
        if (/^(?:https?:|mailto:)/i.test(href)) span.linkUrl ??= href
      }
      const color = parent.getAttribute('color') ?? parent.style.color
      if (/^#[0-9a-f]{6}$/i.test(color)) span.textColorHex ??= color
      if (/^#[0-9a-f]{6}$/i.test(parent.style.backgroundColor)) span.highlightHex ??= parent.style.backgroundColor
    }
    if (Object.keys(span).length > 2) spans.push(span)
  }
  return spans.length ? JSON.stringify(spans) : ''
}

function indexedHtml(content: string, raw?: string): string | null {
  if (!raw) return null
  let spans: Span[]
  try { spans = JSON.parse(raw) } catch { return null }
  if (!Array.isArray(spans)) return null
  spans = spans.filter(span => span && Number.isInteger(span.start) && Number.isInteger(span.end) &&
    span.start >= 0 && span.end > span.start && span.end <= content.length)
  if (!spans.length) return null
  const cuts = [...new Set([0, content.length, ...spans.flatMap(span => [span.start, span.end])])].sort((a, b) => a - b)
  return cuts.slice(1).map((end, index) => {
    const start = cuts[index]
    const active = spans.filter(span => span.start <= start && span.end >= end)
    let text = escapeHtml(content.slice(start, end)).replaceAll('\n', '<br>')
    if (active.some(span => span.bold)) text = `<strong>${text}</strong>`
    if (active.some(span => span.italic)) text = `<em>${text}</em>`
    if (active.some(span => span.underline)) text = `<u>${text}</u>`
    if (active.some(span => span.strikethrough)) text = `<s>${text}</s>`
    const style = [
      active.find(span => /^#[0-9a-f]{6}$/i.test(span.textColorHex ?? ''))?.textColorHex,
      active.find(span => /^#[0-9a-f]{6}$/i.test(span.highlightHex ?? ''))?.highlightHex,
    ]
    if (style.some(Boolean)) text = `<span style="${style[0] ? `color:${style[0]};` : ''}${style[1] ? `background-color:${style[1]};` : ''}">${text}</span>`
    const linkUrl = active.find(span => /^(?:https?:|mailto:)/i.test(span.linkUrl ?? ''))?.linkUrl
    if (linkUrl) text = `<a href="${escapeHtml(linkUrl)}" target="_blank" rel="noopener noreferrer">${text}</a>`
    return text
  }).join('')
}

export async function hash(text: string) {
  const result = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text))
  return Array.from(new Uint8Array(result), value => value.toString(16).padStart(2, '0')).join('')
}

export async function readFiles(files: File[], existing: Note[], suppliedAssets?: Map<string, Blob>) {
  const indexFile = files.find(file => file.name === '.plume-index.json')
  const index = new Map<string, IndexedNote>()
  if (indexFile) {
    const data = JSON.parse(await indexFile.text()) as { notes?: IndexedNote[] }
    if (!Array.isArray(data.notes)) throw new Error('L’index Plume est illisible.')
    data.notes.forEach(entry => {
      if (entry?.filename && index.has(entry.filename)) throw new Error('Deux entrées de l’index ont le même nom.')
      if (entry?.filename) index.set(entry.filename, entry)
    })
  }
  const assets = suppliedAssets ?? new Map(files.filter(file =>
    file.webkitRelativePath.split('/').at(-2) === assetFolder && file.size <= maxImageBytes
  ).map(file => [file.name, file]))
  const created: Note[] = []
  let conflicts = 0
  for (const file of files) {
    if (!/\.(md|markdown|txt)$/i.test(file.name) || file.webkitRelativePath.split('/').at(-2) === assetFolder) continue
    const metadata = index.get(file.name)
    if (metadata?.isVaulted) continue
    const raw = await file.text()
    const signature = await hash(raw)
    const stem = file.name.replace(/\.[^.]+$/, '')
    const uuid = stem.match(/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i)?.[0]
    const source = metadata?.id || uuid || file.name
    const known = [...existing, ...created].filter(note => note.id === source || note.source === source)
    const indexedImages = imageMetadata(metadata?.attachmentsJson)
    if (known.some(note => note.importedHash === signature && indexedImages.every(image =>
      note.images?.some(saved => saved.filename === image.filename && (!assets.has(image.filename) || saved.blob))
    ))) continue
    const markdownFile = /\.(md|markdown)$/i.test(file.name)
    const type = metadata?.type === 'SIMPLE' || !markdownFile ? 'SIMPLE' : 'MARKDOWN'
    const note = newNote(type)
    const title = metadata?.title ?? (uuid && markdownFile ? raw.match(/^# ([^\r\n]+)(?:\r?\n|$)/)?.[1] : undefined) ?? stem.replace(/__\w{8}$/, '').replaceAll('_', ' ')
    const prefix = markdownFile ? `# ${title}` : title
    const normalized = raw.replaceAll('\r\n', '\n')
    let content = metadata && title && normalized.startsWith(prefix + '\n\n') ? normalized.slice(prefix.length + 2) : normalized
    let html = null
    if (type === 'SIMPLE' && (markdownFile || metadata?.formattedMarkdownHash === signature)) {
      if (metadata?.formattedMarkdownHash === signature && typeof metadata.formattedMarkdownPlainText === 'string') {
        content = metadata.formattedMarkdownPlainText
        html = (typeof metadata.webVisualHtml === 'string' ? sanitize(metadata.webVisualHtml) : null) ?? indexedHtml(content, metadata.formattingJson) ?? markdownHtml(normalized.startsWith(prefix + '\n\n') ? normalized.slice(prefix.length + 2) : normalized)
      } else {
        html = markdownHtml(content)
        content = htmlToText(html)
      }
    }
    if (type === 'SIMPLE' && html === null) html = indexedHtml(content, metadata?.formattingJson)
    const collision = known.length || [...existing, ...created].some(item => item.id === (metadata?.id ?? uuid))
    if (collision) conflicts++
    created.push({ ...note, id: (!collision && (metadata?.id || uuid)) || note.id, source, importedHash: signature,
      title: collision ? `${title} ${local('(version importée)', '(imported version)', '(versión importada)')}` : title, content, html,
      color: webColor(metadata?.color), readOnly: metadata?.isReadOnly === true,
      images: indexedImages.map(image => ({ ...image, blob: assets.get(image.filename) })),
      tags: typeof metadata?.tagsCsv === 'string' ? metadata.tagsCsv.split(',').filter(Boolean) : [],
      pinned: metadata?.isPinned === true,
      archived: metadata?.isArchived === true,
      fontStyle: (['SANS', 'SERIF', 'MONO'] as const).find(s => s === metadata?.fontStyleOverride),
      paperSize: [14, 16, 18, 20, 24].includes(metadata?.webTextSize ?? 0)
        ? metadata?.webTextSize : ({ SMALL: 14, MEDIUM: 16, LARGE: 18 } as Record<string, number>)[metadata?.fontSizeOverride ?? ''],
      createdAt: metadata?.createdAt || note.createdAt,
      updatedAt: metadata?.updatedAt || file.lastModified || note.updatedAt })
  }
  return { created, conflicts }
}

export function downloadNote(note: Note) {
  const markdown = note.type === 'MARKDOWN' || note.html !== null
  const prefix = note.title.trim() ? `${markdown ? '# ' : ''}${note.title.trim()}\n\n` : ''
  const uri = URL.createObjectURL(new Blob([prefix, noteMarkdown(note)], { type: markdown ? 'text/markdown' : 'text/plain' }))
  const link = document.createElement('a')
  link.href = uri
  link.download = `${note.title.trim().replace(/[\\/:*?"<>|\u0000-\u001f]/g, '_') || 'note'}.${markdown ? 'md' : 'txt'}`
  link.click()
  window.setTimeout(() => URL.revokeObjectURL(uri), 1000)
}
