import {
  PLUME_DOCUMENT_SCHEMA_VERSION,
  createEmptyDocument,
  documentToMarkdown,
  documentToPlainText,
  markdownToDocument,
  normalizeDocument,
  type PlumeDocument,
} from './blockDocument'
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
  document?: PlumeDocument
  schemaVersion?: number
  createdAt: number
}

export interface Note {
  id: string
  title: string
  content: string
  html: string | null
  document?: PlumeDocument
  schemaVersion?: number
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
  reminderAt?: number | null
  reminderNotifiedAt?: number | null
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

export function normalizeSearchText(text: string): string {
  return text
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
}

interface PlumeDb extends DBSchema {
  notes: { key: string; value: Note }
  settings: { key: string; value: { id: string; handle: FileSystemDirectoryHandle } }
}

// Resilient IndexedDB handle: reset cached promise on rejection so transient failures never poison the session
let dbPromise: Promise<import('idb').IDBPDatabase<PlumeDb>> | null = null
function getDb() {
  if (!dbPromise) {
    dbPromise = openDB<PlumeDb>('plume-web', 3, {
      upgrade(database, oldVersion) {
        if (oldVersion < 3 && database.objectStoreNames.contains('notes')) {
          database.deleteObjectStore('notes')
        }
        if (!database.objectStoreNames.contains('notes')) {
          database.createObjectStore('notes', { keyPath: 'id' })
        }
        if (!database.objectStoreNames.contains('settings')) {
          database.createObjectStore('settings')
        }
      },
    }).catch(err => {
      dbPromise = null
      throw err
    })
  }
  return dbPromise
}

function sanitizeNoteForIdb(note: Note): Note {
  // Ensure optional fields are strictly structured-cloneable (Blobs are preserved directly)
  const cleanImages = note.images?.map(img => ({
    ...img,
    ...(img.blob instanceof Blob ? { blob: img.blob } : { blob: undefined }),
    ...(img.companionBlob instanceof Blob ? { companionBlob: img.companionBlob } : { companionBlob: undefined }),
  }))
  const cleanDoc = note.document ? normalizeDocument(note.document) : undefined
  return {
    ...note,
    ...(cleanDoc ? { document: cleanDoc } : {}),
    ...(cleanImages ? { images: cleanImages } : {}),
    tags: Array.isArray(note.tags) ? [...note.tags] : [],
    ...(note.revisions ? { revisions: note.revisions.map(r => ({ ...r })) } : {}),
    ...(note.connection ? { connection: { ...note.connection } } : {}),
    reminderAt: note.reminderAt ?? null,
    reminderNotifiedAt: note.reminderNotifiedAt ?? null,
  }
}

const DRAFT_BACKUP_PREFIX = 'plume-draft-backup:'

export function saveDraftBackup(note: Note): boolean {
  try {
    const payload = {
      id: note.id,
      title: note.title,
      content: note.content,
      html: note.html,
      document: note.document,
      schemaVersion: note.schemaVersion,
      type: note.type,
      color: note.color,
      tags: note.tags,
      pinned: note.pinned,
      archived: note.archived,
      reminderAt: note.reminderAt ?? null,
      updatedAt: note.updatedAt,
    }
    localStorage.setItem(`${DRAFT_BACKUP_PREFIX}${note.id}`, JSON.stringify(payload))
    return true
  } catch {
    return false
  }
}

export function clearDraftBackup(noteId: string): void {
  try {
    localStorage.removeItem(`${DRAFT_BACKUP_PREFIX}${noteId}`)
  } catch {
    // ignore storage quota errors
  }
}

export function loadDraftBackups(): Partial<Note>[] {
  const out: Partial<Note>[] = []
  try {
    for (let i = 0; i < localStorage.length; i++) {
      const k = localStorage.key(i)
      if (!k || !k.startsWith(DRAFT_BACKUP_PREFIX)) continue
      const raw = localStorage.getItem(k)
      if (!raw) continue
      const parsed = JSON.parse(raw) as Partial<Note>
      if (parsed && typeof parsed.id === 'string') out.push(parsed)
    }
  } catch {
    // ignore
  }
  return out
}

export const getDirectory = async () => (await getDb()).get('settings', 'directory')
export const rememberDirectory = async (id: string, handle: FileSystemDirectoryHandle) => (await getDb()).put('settings', { id, handle }, 'directory')
export const clearDirectory = async () => (await getDb()).delete('settings', 'directory')
export const loadNotes = async () => (await getDb()).getAll('notes')
export const saveNote = async (note: Note) => {
  const clean = sanitizeNoteForIdb(note)
  try {
    const database = await getDb()
    await database.put('notes', clean)
    clearDraftBackup(note.id)
  } catch (err) {
    saveDraftBackup(clean)
    throw err
  }
}
export async function saveNotes(notes: Note[]) {
  if (!notes.length) return
  const cleanNotes = notes.map(sanitizeNoteForIdb)
  const tx = (await getDb()).transaction('notes', 'readwrite')
  await Promise.all([...cleanNotes.map(note => tx.store.put(note)), tx.done])
  cleanNotes.forEach(n => clearDraftBackup(n.id))
}
export async function removeNotes(ids: string[]) {
  if (!ids.length) return
  const tx = (await getDb()).transaction('notes', 'readwrite')
  await Promise.all([...ids.map(id => tx.store.delete(id)), tx.done])
  ids.forEach(clearDraftBackup)
}

export function newNote(type: NoteType = 'MARKDOWN'): Note {
  const now = Date.now()
  return {
    id: crypto.randomUUID(),
    title: '',
    content: '',
    html: null,
    document: createEmptyDocument(),
    schemaVersion: PLUME_DOCUMENT_SCHEMA_VERSION,
    type,
    color: 'PAPER',
    tags: [],
    pinned: false,
    deleted: false,
    createdAt: now,
    updatedAt: now,
  }
}

export function noteDocument(note: Pick<Note, 'document' | 'content' | 'images'>): PlumeDocument {
  if (note.document) return normalizeDocument(note.document)
  if (note.content.trim()) return markdownToDocument(note.content, null, note.images ?? [])
  return createEmptyDocument()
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

export function noteMarkdown(note: Pick<Note, 'document' | 'content' | 'html' | 'images'>): string {
  if (note.document) return documentToMarkdown(normalizeDocument(note.document))
  return note.html === null ? note.content : htmlToMarkdown(note.html)
}

export type IndexedNote = {
  id?: string
  filename?: string
  title?: string
  type?: NoteType
  color?: NoteColor | AndroidColor
  tagsCsv?: string
  isPinned?: boolean
  isArchived?: boolean
  isVaulted?: boolean
  createdAt?: number
  updatedAt?: number
  isReadOnly?: boolean
  attachmentsJson?: string
  webTextSize?: number
  fontSizeOverride?: string
  fontStyleOverride?: string
  documentJson?: string
  schemaVersion?: number
}

export function cleanMarkdownExcerpt(raw: string): string {
  if (!raw) return ''
  const text = raw
    .replace(/^!\[[^\]]*\]\([^)]+\)(?:<!--plume-draw:[^>]*-->)?\s*$/gm, '')
    .replace(/!\[([^\]]*)\]\([^)]+\)/g, '$1')
    .replace(/^\[🎵\s*([^\]]*)\]\(\.?plume-assets\/[^)]+\)\s*$/gm, '🎵 $1')
    .replace(/\[([^\]]+)\]\((?:plume:\/\/|https?:\/\/|mailto:)[^)]+\)/g, '$1')
    .replace(/^```[^\n]*$/gm, '')
    .replace(/^\s{0,3}#{1,6}\s+/gm, '')
    .replace(/^\s{0,3}>\s?/gm, '')
    .replace(/^\s*[-+*]\s+\[[xX]\]\s*/gm, '☑ ')
    .replace(/^\s*[-+*]\s+\[\s\]\s*/gm, '☐ ')
    .replace(/^\s*(?:[-*_]\s*){3,}$/gm, '')
    .replace(/^\s*\|?(?:\s*:?-+:?\s*\|)+\s*:?-+:?\s*\|?\s*$/gm, '')
    .replace(/\|/g, ' · ')
    .replace(/(\*\*|__)(.*?)\1/g, '$2')
    .replace(/(~~)(.*?)\1/g, '$2')
    .replace(/(==)(.*?)\1/g, '$2')
    .replace(/`([^`]+)`/g, '$1')
    .replace(/(^|\s)\*([^*\n]+)\*(?=\s|$|[.,;:!?])/g, '$1$2')
    .replace(/(^|\s)_([^_\n]+)_(?=\s|$|[.,;:!?])/g, '$1$2')
    .replace(/<\/?(?:u|s|b|i|em|strong|mark|span|font|br|p|div)\b[^>]*>/gi, ' ')
    .replace(/&nbsp;/gi, ' ')
    .replace(/&amp;/gi, '&')
    .replace(/&lt;/gi, '<')
    .replace(/&gt;/gi, '>')
    .replace(/&quot;/gi, '"')
    .replace(/&#39;|&apos;/gi, "'")
    .replace(/[ \t]{2,}/g, ' ')
    .replace(/\s·\s(?:·\s)+/g, ' · ')
    .replace(/^\s*·\s*|\s*·\s*$/gm, '')
    .replace(/\n{3,}/g, '\n\n')
    .trim()
  return text
}

export function androidPlainText(note: Pick<Note, 'document' | 'content' | 'html' | 'type' | 'images'>): string {
  if (note.document) return documentToPlainText(normalizeDocument(note.document))
  return note.content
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
    const indexedAssets = imageMetadata(metadata?.attachmentsJson)
    if (known.some(note => note.importedHash === signature && indexedAssets.every(image =>
      note.images?.some(saved => saved.filename === image.filename && (!assets.has(image.filename) || saved.blob))
    ))) continue
    const markdownFile = /\.(md|markdown)$/i.test(file.name)
    const type: NoteType = metadata?.type === 'SIMPLE' || !markdownFile ? 'SIMPLE' : 'MARKDOWN'
    const note = newNote(type)
    const title = metadata?.title ?? (uuid && markdownFile ? raw.match(/^# ([^\r\n]+)(?:\r?\n|$)/)?.[1] : undefined) ?? stem.replace(/__\w{8}$/, '').replaceAll('_', ' ')
    const prefix = markdownFile ? `# ${title}` : title
    const normalized = raw.replaceAll('\r\n', '\n')
    const bodyText = metadata && title && normalized.startsWith(prefix + '\n\n') ? normalized.slice(prefix.length + 2) : normalized

    let doc: PlumeDocument
    if (metadata?.documentJson) {
      try {
        doc = normalizeDocument(JSON.parse(metadata.documentJson))
      } catch {
        doc = markdownToDocument(bodyText, null, indexedAssets)
      }
    } else {
      doc = markdownToDocument(bodyText, null, indexedAssets)
    }

    const content = documentToPlainText(doc)
    const collision = known.length || [...existing, ...created].some(item => item.id === (metadata?.id ?? uuid))
    if (collision) conflicts++
    created.push({
      ...note,
      id: (!collision && (metadata?.id || uuid)) || note.id,
      source,
      importedHash: signature,
      title: collision ? `${title} ${local('(version importée)', '(imported version)', '(versión importada)')}` : title,
      content,
      html: null,
      document: doc,
      schemaVersion: metadata?.schemaVersion ?? doc.schemaVersion,
      color: webColor(metadata?.color),
      readOnly: metadata?.isReadOnly === true,
      images: indexedAssets.map(image => ({
        ...image,
        blob: assets.get(image.filename),
        ...(image.companionFilename ? { companionBlob: assets.get(image.companionFilename) } : {}),
      })),
      tags: typeof metadata?.tagsCsv === 'string' ? metadata.tagsCsv.split(',').filter(Boolean) : [],
      pinned: metadata?.isPinned === true,
      archived: metadata?.isArchived === true,
      fontStyle: (['SANS', 'SERIF', 'MONO'] as const).find(s => s === metadata?.fontStyleOverride),
      paperSize: [14, 16, 18, 20, 24].includes(metadata?.webTextSize ?? 0)
        ? metadata?.webTextSize : ({ SMALL: 14, MEDIUM: 16, LARGE: 18 } as Record<string, number>)[metadata?.fontSizeOverride ?? ''],
      createdAt: metadata?.createdAt || note.createdAt,
      updatedAt: metadata?.updatedAt || file.lastModified || note.updatedAt,
    })
  }
  return { created, conflicts }
}

export function downloadNote(note: Note) {
  const markdown = note.type === 'MARKDOWN' || Boolean(note.document)
  const prefix = note.title.trim() ? `${markdown ? '# ' : ''}${note.title.trim()}\n\n` : ''
  const uri = URL.createObjectURL(new Blob([prefix, noteMarkdown(note)], { type: markdown ? 'text/markdown' : 'text/plain' }))
  const link = document.createElement('a')
  link.href = uri
  link.download = `${note.title.trim().replace(/[\\/:*?"<>|\u0000-\u001f]/g, '_') || 'note'}.${markdown ? 'md' : 'txt'}`
  link.click()
  window.setTimeout(() => URL.revokeObjectURL(uri), 1000)
}
