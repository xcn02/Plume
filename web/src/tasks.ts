import {
  newBlockId,
  plainTextRuns,
  runsPlainText,
  type ListItemData,
  type PlumeBlock,
  type PlumeDocument,
  type TaskRecurrence,
} from './blockDocument'
import { noteDocument, type Note, type NoteColor } from './notes'

export type { TaskRecurrence }

export type DueBucket = 'overdue' | 'today' | 'tomorrow' | 'week' | 'later' | 'none'

export const DUE_BUCKET_ORDER: DueBucket[] = ['overdue', 'today', 'tomorrow', 'week', 'later', 'none']

export interface TaskMetaPatch {
  dueAt?: number | null
  reminderAt?: number | null
  recurrence?: TaskRecurrence | null
}

export interface PlumeTaskItem {
  id: string
  noteId: string
  noteTitle: string
  noteUpdatedAt: number
  blockId: string
  itemId: string
  text: string
  checked: boolean
  indent: number
  dueAt?: number | null
  reminderAt?: number | null
  recurrence?: TaskRecurrence | null
}

export interface PlumeReminderItem {
  id: string
  noteId: string
  noteTitle: string
  noteColor: NoteColor
  reminderAt: number
}

export interface TaskTargetNote {
  id: string
  title: string
  updatedAt: number
}

export function startOfLocalDay(ms: number): number {
  const d = new Date(ms)
  d.setHours(0, 0, 0, 0)
  return d.getTime()
}

export function bucketForTimestamp(ts: number | null | undefined, nowMs = Date.now()): DueBucket {
  if (ts === null || ts === undefined || !Number.isFinite(ts)) return 'none'
  const todayStart = startOfLocalDay(nowMs)
  const targetStart = startOfLocalDay(ts)
  const dayDiff = Math.round((targetStart - todayStart) / 86_400_000)
  if (ts < nowMs && dayDiff <= 0) return 'overdue'
  if (dayDiff === 0) return 'today'
  if (dayDiff === 1) return 'tomorrow'
  if (dayDiff >= 2 && dayDiff <= 7) return 'week'
  return 'later'
}

export function formatLocalDateTimeShort(ts: number, nowMs = Date.now()): string {
  const d = new Date(ts)
  const todayStart = startOfLocalDay(nowMs)
  const targetStart = startOfLocalDay(ts)
  const dayDiff = Math.round((targetStart - todayStart) / 86_400_000)
  const timeStr = new Intl.DateTimeFormat(undefined, { hour: '2-digit', minute: '2-digit' }).format(d)
  if (dayDiff === 0) return `Aujourd’hui, ${timeStr}`
  if (dayDiff === 1) return `Demain, ${timeStr}`
  if (dayDiff === -1) return `Hier, ${timeStr}`
  const dateStr = new Intl.DateTimeFormat(undefined, { weekday: 'short', day: 'numeric', month: 'short' }).format(d)
  return `${dateStr}, ${timeStr}`
}

export function recurrenceLabel(rec: TaskRecurrence): string {
  switch (rec) {
    case 'daily': return 'Tous les jours'
    case 'weekdays': return 'Jours ouvrés'
    case 'weekly': return 'Chaque semaine'
    case 'monthly': return 'Chaque mois'
    case 'yearly': return 'Chaque année'
  }
}

export function computeNextRecurrence(dueAt: number, recurrence: TaskRecurrence): number {
  const d = new Date(dueAt)
  switch (recurrence) {
    case 'daily':
      d.setDate(d.getDate() + 1)
      break
    case 'weekdays': {
      d.setDate(d.getDate() + 1)
      while (d.getDay() === 0 || d.getDay() === 6) {
        d.setDate(d.getDate() + 1)
      }
      break
    }
    case 'weekly':
      d.setDate(d.getDate() + 7)
      break
    case 'monthly':
      d.setMonth(d.getMonth() + 1)
      break
    case 'yearly':
      d.setFullYear(d.getFullYear() + 1)
      break
  }
  return d.getTime()
}

export function extractTasks(notes: Note[]): PlumeTaskItem[] {
  const result: PlumeTaskItem[] = []
  for (const note of notes) {
    if (note.deleted || note.archived || note.vaulted) continue
    const doc = noteDocument(note)
    const fallbackTitle = note.title.trim() || 'Sans titre'
    for (const block of doc.blocks) {
      if (block.type !== 'list' || block.style !== 'checklist') continue
      for (const item of block.items) {
        const text = runsPlainText(item.runs).trim()
        if (!text) continue
        result.push({
          id: `${note.id}:${block.id}:${item.id}`,
          noteId: note.id,
          noteTitle: fallbackTitle,
          noteUpdatedAt: note.updatedAt,
          blockId: block.id,
          itemId: item.id,
          text,
          checked: Boolean(item.checked),
          indent: item.indent ?? 0,
          dueAt: item.dueAt ?? null,
          reminderAt: item.reminderAt ?? null,
          recurrence: item.recurrence ?? null,
        })
      }
    }
  }
  return result.sort((a, b) => {
    if (a.checked !== b.checked) return a.checked ? 1 : -1
    const aDue = a.dueAt ?? Number.POSITIVE_INFINITY
    const bDue = b.dueAt ?? Number.POSITIVE_INFINITY
    if (aDue !== bDue) return aDue - bDue
    return b.noteUpdatedAt - a.noteUpdatedAt
  })
}

export function extractNoteReminders(notes: Note[]): PlumeReminderItem[] {
  return notes
    .filter(n => !n.deleted && !n.archived && !n.vaulted && typeof n.reminderAt === 'number' && Number.isFinite(n.reminderAt))
    .map(n => ({
      id: `rem:${n.id}`,
      noteId: n.id,
      noteTitle: n.title.trim() || 'Sans titre',
      noteColor: n.color,
      reminderAt: n.reminderAt as number,
    }))
    .sort((a, b) => a.reminderAt - b.reminderAt)
}

export function extractTargetNotes(notes: Note[]): TaskTargetNote[] {
  return notes
    .filter(n => !n.deleted && !n.archived && !n.vaulted)
    .map(n => ({ id: n.id, title: n.title.trim() || 'Sans titre', updatedAt: n.updatedAt }))
    .sort((a, b) => b.updatedAt - a.updatedAt)
}

export function addTaskToDocument(doc: PlumeDocument, rawText: string, meta?: TaskMetaPatch): PlumeDocument {
  const text = rawText.trim()
  if (!text) return doc
  const newItem: ListItemData = {
    id: newBlockId(),
    indent: 0,
    checked: false,
    runs: plainTextRuns(text),
    ...(meta?.dueAt ? { dueAt: meta.dueAt } : {}),
    ...(meta?.reminderAt ? { reminderAt: meta.reminderAt } : {}),
    ...(meta?.recurrence ? { recurrence: meta.recurrence } : {}),
  }
  const blocks = [...doc.blocks]
  const lastChecklistIdx = [...blocks]
    .map((b, i) => (b.type === 'list' && b.style === 'checklist' ? i : -1))
    .filter(i => i >= 0)
    .pop()

  if (lastChecklistIdx !== undefined) {
    const target = blocks[lastChecklistIdx] as Extract<PlumeBlock, { type: 'list' }>
    blocks[lastChecklistIdx] = {
      ...target,
      items: [...target.items, newItem],
    }
  } else {
    const isSingleEmptyParagraph =
      blocks.length === 1 &&
      blocks[0].type === 'paragraph' &&
      runsPlainText(blocks[0].runs).trim() === ''
    const checklistBlock: PlumeBlock = {
      id: newBlockId(),
      type: 'list',
      style: 'checklist',
      items: [newItem],
    }
    return {
      ...doc,
      blocks: isSingleEmptyParagraph ? [checklistBlock] : [...blocks, checklistBlock],
    }
  }
  return { ...doc, blocks }
}

export function toggleTaskInDocument(
  doc: PlumeDocument,
  blockId: string,
  itemId: string,
  checked?: boolean,
): PlumeDocument {
  const blocks = doc.blocks.map(block => {
    if (block.id !== blockId || block.type !== 'list' || block.style !== 'checklist') return block
    return {
      ...block,
      items: block.items.map(item =>
        item.id === itemId ? { ...item, checked: checked ?? !item.checked } : item,
      ),
    }
  })
  return { ...doc, blocks }
}

export function toggleTaskWithRecurrence(
  doc: PlumeDocument,
  blockId: string,
  itemId: string,
): { doc: PlumeDocument; nextDueAt: number | null } {
  let nextDueAt: number | null = null
  const blocks = doc.blocks.map(block => {
    if (block.id !== blockId || block.type !== 'list' || block.style !== 'checklist') return block
    return {
      ...block,
      items: block.items.map(item => {
        if (item.id !== itemId) return item
        const willCheck = !item.checked
        if (willCheck && item.recurrence) {
          const baseDue = item.dueAt ?? Date.now()
          const shiftedDue = computeNextRecurrence(baseDue, item.recurrence)
          const delta = shiftedDue - baseDue
          nextDueAt = shiftedDue
          return {
            ...item,
            checked: false,
            dueAt: shiftedDue,
            reminderAt: item.reminderAt ? item.reminderAt + delta : undefined,
          }
        }
        return { ...item, checked: willCheck }
      }),
    }
  })
  return { doc: { ...doc, blocks }, nextDueAt }
}

export function updateTaskMetaInDocument(
  doc: PlumeDocument,
  blockId: string,
  itemId: string,
  meta: TaskMetaPatch,
): PlumeDocument {
  const blocks = doc.blocks.map(block => {
    if (block.id !== blockId || block.type !== 'list' || block.style !== 'checklist') return block
    return {
      ...block,
      items: block.items.map(item => {
        if (item.id !== itemId) return item
        const next: ListItemData = { ...item }
        if ('dueAt' in meta) {
          if (meta.dueAt) next.dueAt = meta.dueAt
          else delete next.dueAt
        }
        if ('reminderAt' in meta) {
          if (meta.reminderAt) next.reminderAt = meta.reminderAt
          else delete next.reminderAt
        }
        if ('recurrence' in meta) {
          if (meta.recurrence) next.recurrence = meta.recurrence
          else delete next.recurrence
        }
        return next
      }),
    }
  })
  return { ...doc, blocks }
}

export function renameTaskInDocument(
  doc: PlumeDocument,
  blockId: string,
  itemId: string,
  rawText: string,
): PlumeDocument {
  const text = rawText.trim()
  if (!text) return doc
  const blocks = doc.blocks.map(block => {
    if (block.id !== blockId || block.type !== 'list' || block.style !== 'checklist') return block
    return {
      ...block,
      items: block.items.map(item =>
        item.id === itemId ? { ...item, runs: plainTextRuns(text) } : item,
      ),
    }
  })
  return { ...doc, blocks }
}

export function deleteTaskFromDocument(
  doc: PlumeDocument,
  blockId: string,
  itemId: string,
): PlumeDocument {
  const blocks: PlumeBlock[] = []
  for (const block of doc.blocks) {
    if (block.id !== blockId || block.type !== 'list' || block.style !== 'checklist') {
      blocks.push(block)
      continue
    }
    const remaining = block.items.filter(item => item.id !== itemId)
    if (remaining.length > 0) {
      blocks.push({ ...block, items: remaining })
    }
  }
  return {
    ...doc,
    blocks: blocks.length > 0 ? blocks : [{ id: newBlockId(), type: 'paragraph', runs: [] }],
  }
}

export function moveTaskBetweenDocuments(
  sourceDoc: PlumeDocument,
  blockId: string,
  itemId: string,
  targetDoc: PlumeDocument,
): { sourceDoc: PlumeDocument; targetDoc: PlumeDocument } | null {
  let picked: ListItemData | null = null
  for (const b of sourceDoc.blocks) {
    if (b.id === blockId && b.type === 'list' && b.style === 'checklist') {
      picked = b.items.find(it => it.id === itemId) ?? null
      break
    }
  }
  if (!picked) return null
  const nextSource = deleteTaskFromDocument(sourceDoc, blockId, itemId)
  const nextTarget = addTaskToDocument(targetDoc, runsPlainText(picked.runs), {
    dueAt: picked.dueAt ?? null,
    reminderAt: picked.reminderAt ?? null,
    recurrence: picked.recurrence ?? null,
  })
  return { sourceDoc: nextSource, targetDoc: nextTarget }
}
