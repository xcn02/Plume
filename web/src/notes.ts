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
}

interface PlumeDb extends DBSchema { notes: { key: string; value: Note } }
const db = openDB<PlumeDb>('plume-web', 1, {
  upgrade(database) { database.createObjectStore('notes', { keyPath: 'id' }) },
})
export const loadNotes = async () => (await db).getAll('notes')
export const saveNote = async (note: Note) => (await db).put('notes', note)
export async function saveNotes(notes: Note[]) {
  const tx = (await db).transaction('notes', 'readwrite')
  await Promise.all([...notes.map(note => tx.store.put(note)), tx.done])
}

export function newNote(type: NoteType): Note {
  const now = Date.now()
  return { id: crypto.randomUUID(), title: '', content: '', html: null, type, color: 'PAPER',
    tags: [], pinned: false, deleted: false, createdAt: now, updatedAt: now }
}

export function sanitize(html: string): string {
  return DOMPurify.sanitize(html, { USE_PROFILES: { html: true }, FORBID_TAGS: ['img', 'video', 'audio', 'source', 'iframe', 'form', 'style'], FORBID_ATTR: ['src', 'srcset', 'ping', 'style', 'poster', 'background'] })
}

export function markdownHtml(content: string): string {
  return sanitize(marked.parse(content, { async: false, gfm: true }))
}

export function escapeHtml(text: string): string {
  return text.replace(/[&<>"']/g, char => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[char]!)
}

const turndown = new TurndownService({ headingStyle: 'atx', codeBlockStyle: 'fenced', emDelimiter: '*' })
turndown.addRule('strike', { filter: node => ['S', 'STRIKE', 'DEL'].includes(node.nodeName), replacement: content => `~~${content}~~` })
export function htmlToText(html: string): string {
  const rendered = document.createElement('template')
  rendered.innerHTML = html.replace(/<\/(p|li|h[1-6]|pre|blockquote)>/gi, '</$1>\n').replace(/<br\s*\/?>/gi, '\n')
  return rendered.content.textContent?.trimEnd() ?? ''
}

export const htmlToMarkdown = (html: string) => turndown.turndown(sanitize(html))
export function noteMarkdown(note: Note): string { return note.html === null ? note.content : htmlToMarkdown(note.html) }

type IndexedNote = {
  id?: string; filename?: string; title?: string; type?: NoteType; color?: NoteColor
  tagsCsv?: string; isPinned?: boolean; isVaulted?: boolean; createdAt?: number; updatedAt?: number
  formattedMarkdownHash?: string; formattedMarkdownPlainText?: string; formattingJson?: string
}

type Span = { start: number; end: number; bold?: boolean; italic?: boolean; underline?: boolean; strikethrough?: boolean }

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
    return text
  }).join('')
}

async function hash(text: string) {
  const result = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text))
  return Array.from(new Uint8Array(result), value => value.toString(16).padStart(2, '0')).join('')
}

export async function readFiles(files: File[], existing: Note[]) {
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
  const created: Note[] = []
  let conflicts = 0
  for (const file of files) {
    if (!/\.(md|markdown|txt)$/i.test(file.name)) continue
    const metadata = index.get(file.name)
    if (metadata?.isVaulted) continue
    const raw = await file.text()
    const signature = await hash(raw)
    const stem = file.name.replace(/\.[^.]+$/, '')
    const uuid = stem.match(/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i)?.[0]
    const source = metadata?.id || uuid || file.name
    const known = [...existing, ...created].filter(note => note.id === source || note.source === source)
    if (known.some(note => note.importedHash === signature)) continue
    const markdownFile = /\.(md|markdown)$/i.test(file.name)
    const type = metadata?.type === 'SIMPLE' || !markdownFile ? 'SIMPLE' : 'MARKDOWN'
    const note = newNote(type)
    const title = metadata?.title ?? (uuid && markdownFile ? raw.match(/^# ([^\r\n]+)(?:\r?\n|$)/)?.[1] : undefined) ?? stem.replace(/__\w{8}$/, '').replaceAll('_', ' ')
    const prefix = markdownFile ? `# ${title}` : title
    const normalized = raw.replaceAll('\r\n', '\n')
    let content = metadata && title && normalized.startsWith(prefix + '\n\n') ? normalized.slice(prefix.length + 2) : normalized
    let html = null
    if (type === 'SIMPLE' && markdownFile) {
      if (metadata?.formattedMarkdownHash === signature && typeof metadata.formattedMarkdownPlainText === 'string') {
        content = metadata.formattedMarkdownPlainText
        html = indexedHtml(content, metadata.formattingJson)
      } else {
        html = markdownHtml(content)
        content = htmlToText(html)
      }
    }
    const collision = known.length || [...existing, ...created].some(item => item.id === (metadata?.id ?? uuid))
    if (collision) conflicts++
    created.push({ ...note, id: (!collision && (metadata?.id || uuid)) || note.id, source, importedHash: signature,
      title: collision ? `${title} (version importée)` : title, content, html,
      color: metadata?.color && Object.hasOwn(colors, metadata.color) ? metadata.color : note.color,
      tags: typeof metadata?.tagsCsv === 'string' ? metadata.tagsCsv.split(',').filter(Boolean) : [],
      pinned: metadata?.isPinned === true, createdAt: metadata?.createdAt || note.createdAt,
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
