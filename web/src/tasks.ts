import {
  newBlockId,
  plainTextRuns,
  runsPlainText,
  type ListItemData,
  type PlumeBlock,
  type PlumeDocument,
} from './blockDocument'
import { noteDocument, type Note } from './notes'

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
}

export interface TaskTargetNote {
  id: string
  title: string
  updatedAt: number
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
        })
      }
    }
  }
  return result.sort((a, b) => {
    if (a.checked !== b.checked) return a.checked ? 1 : -1
    return b.noteUpdatedAt - a.noteUpdatedAt
  })
}

export function extractTargetNotes(notes: Note[]): TaskTargetNote[] {
  return notes
    .filter(n => !n.deleted && !n.archived && !n.vaulted)
    .map(n => ({ id: n.id, title: n.title.trim() || 'Sans titre', updatedAt: n.updatedAt }))
    .sort((a, b) => b.updatedAt - a.updatedAt)
}

export function addTaskToDocument(doc: PlumeDocument, rawText: string): PlumeDocument {
  const text = rawText.trim()
  if (!text) return doc
  const newItem: ListItemData = {
    id: newBlockId(),
    indent: 0,
    checked: false,
    runs: plainTextRuns(text),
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
