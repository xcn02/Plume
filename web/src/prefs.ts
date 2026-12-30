import { documentToPlainText } from './blockDocument'
import { tr } from './locale'
import { stripImageLines } from './images'
import { colors, type FontStyle, type Note, type NoteColor } from './notes'
import type { ConflictStrategy } from './sync'

export type Layout = 'grid' | 'list' | 'compact' | 'tabs'
export type Theme = 'paper' | 'dark' | 'system'
export type SortKey = 'updated' | 'oldest' | 'newest' | 'created' | 'title' | 'reverse' | 'color'
export type DefaultNoteMode = 'ask' | 'SIMPLE' | 'MARKDOWN' | 'CHECKLIST'
export type EditorFontChoice = 'DEFAULT' | FontStyle
export type LineSpacingChoice = 'COMPACT' | 'COMFORTABLE' | 'SPACIOUS'
export type VaultAutoLock = 'IMMEDIATE' | 'ONE_MINUTE' | 'MANUAL'

export interface SyncLogEntry {
  id: string
  at: number
  provider: string
  message: string
  isError?: boolean
}

export const sortLabels: Record<SortKey, string> = {
  updated: 'Dernière modification',
  oldest: 'Modification la plus ancienne',
  newest: 'Création récente',
  created: 'Création ancienne',
  title: 'Titre A à Z',
  reverse: 'Titre Z à A',
  color: 'Couleur',
}

export const noteSort: Record<SortKey, (a: Note, b: Note) => number> = {
  updated: (a, b) => b.updatedAt - a.updatedAt,
  oldest: (a, b) => a.updatedAt - b.updatedAt,
  newest: (a, b) => b.createdAt - a.createdAt,
  created: (a, b) => a.createdAt - b.createdAt,
  title: (a, b) => a.title.localeCompare(b.title),
  reverse: (a, b) => b.title.localeCompare(a.title),
  color: (a, b) => colors[a.color][0].localeCompare(colors[b.color][0]),
}

export function preference<T extends string>(key: string, values: readonly T[], fallback: T): T {
  const saved = typeof localStorage !== 'undefined' ? localStorage.getItem(key) : null
  return values.find(value => value === saved) ?? fallback
}

export function loadColorLabels(): Partial<Record<NoteColor, string>> {
  try {
    if (typeof localStorage === 'undefined') return {}
    const raw = localStorage.getItem('plume-color-labels')
    return raw ? JSON.parse(raw) : {}
  } catch {
    return {}
  }
}

export function saveColorLabels(labels: Partial<Record<NoteColor, string>>) {
  if (typeof localStorage === 'undefined') return
  localStorage.setItem('plume-color-labels', JSON.stringify(labels))
}

export function colorDisplayName(color: NoteColor, customLabels: Partial<Record<NoteColor, string>>): string {
  const custom = customLabels[color]?.trim()
  return custom || tr(colors[color][0])
}

export function loadSyncLogs(): SyncLogEntry[] {
  try {
    if (typeof localStorage === 'undefined') return []
    const raw = localStorage.getItem('plume-sync-logs')
    const parsed = raw ? JSON.parse(raw) : []
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
}

export function saveSyncLogs(logs: SyncLogEntry[]) {
  if (typeof localStorage === 'undefined') return
  localStorage.setItem('plume-sync-logs', JSON.stringify(logs.slice(0, 30)))
}

export function loadConflictStrategy(): ConflictStrategy {
  return preference<ConflictStrategy>('plume-conflict-strategy', ['ask', 'remote', 'local'], 'ask')
}

export function noteStats(note: Note): { words: number; chars: number; lines: number } {
  const raw = note.document ? documentToPlainText(note.document) : note.content
  const clean = stripImageLines(raw).trim()
  const words = clean ? clean.split(/\s+/).filter(Boolean).length : 0
  const chars = clean.length
  const lines = clean ? clean.split('\n').length : 0
  return { words, chars, lines }
}

const colorKeywords: { color: NoteColor; pattern: RegExp }[] = [
  { color: 'SAGE', pattern: /\b(courses?|achat|tâches?|todo|liste|tareas?|shopping|checklist|groceries)\b/i },
  { color: 'SKY', pattern: /\b(réunion|meeting|reunión|projet|project|proyecto|client|planning|agenda)\b/i },
  { color: 'HONEY', pattern: /\b(lecture|book|livre|lectura|citation|quote|cours|course|study|clase|recette)\b/i },
  { color: 'LAVENDER', pattern: /\b(journal|diario|gratitude|humeur|mood|rêve|dream|perso)\b/i },
  { color: 'TERRACOTTA', pattern: /\b(idée|idea|brainstorm|urgent|important|alerte)\b/i },
  { color: 'ROSE', pattern: /\b(famille|ami|cadeau|gift|anniversaire|santé|health|salud)\b/i },
]

export function suggestAutoColor(note: Note): NoteColor | null {
  if (note.color !== 'PAPER') return null
  const body = note.document ? documentToPlainText(note.document) : note.content
  const text = `${note.title} ${note.tags.join(' ')} ${body.slice(0, 400)}`
  const match = colorKeywords.find(entry => entry.pattern.test(text))
  return match ? match.color : null
}

export function fontStackFor(style: EditorFontChoice | FontStyle | undefined): string {
  switch (style) {
    case 'SERIF': return 'Fraunces, Georgia, serif'
    case 'MONO': return 'JetBrains, monospace'
    case 'SANS': return 'Jakarta, system-ui, sans-serif'
    default: return 'inherit'
  }
}

export function lineHeightFor(spacing: LineSpacingChoice): number {
  switch (spacing) {
    case 'COMPACT': return 1.35
    case 'SPACIOUS': return 1.85
    default: return 1.58
  }
}
