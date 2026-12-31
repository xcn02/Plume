export const PLUME_DOCUMENT_SCHEMA_VERSION = 1

export interface LinkRef {
  url: string
  noteId?: string
  blockId?: string
}

export interface TextMarks {
  bold?: boolean
  italic?: boolean
  underline?: boolean
  strikethrough?: boolean
  code?: boolean
  textColor?: string
  highlightColor?: string
  fontScale?: number
  link?: LinkRef
}

export interface TextRun {
  text: string
  marks?: TextMarks
}

export type BlockListStyle = 'bullet' | 'ordered' | 'checklist'
export type CalloutTone = 'info' | 'warning' | 'tip'

export type TaskRecurrence = 'daily' | 'weekdays' | 'weekly' | 'monthly' | 'yearly'

export interface ListItemData {
  id: string
  indent?: number
  checked?: boolean
  runs: TextRun[]
  dueAt?: number | null
  reminderAt?: number | null
  recurrence?: TaskRecurrence | null
}

export interface TableCellData {
  id: string
  runs: TextRun[]
}

export interface TableRowData {
  id: string
  isHeader?: boolean
  cells: TableCellData[]
}

export type PlumeBlock =
  | { id: string; type: 'paragraph'; runs: TextRun[]; indent?: number }
  | { id: string; type: 'heading'; level: number; runs: TextRun[] }
  | { id: string; type: 'list'; style: BlockListStyle; items: ListItemData[] }
  | { id: string; type: 'table'; rows: TableRowData[] }
  | { id: string; type: 'quote'; runs: TextRun[]; indent?: number }
  | { id: string; type: 'code'; language?: string; code: string }
  | { id: string; type: 'callout'; tone?: CalloutTone; runs: TextRun[] }
  | { id: string; type: 'divider' }
  | { id: string; type: 'image'; attachmentId: string; filename: string; caption?: string; displayWidthPercent?: number }
  | { id: string; type: 'audio'; attachmentId: string; filename: string; title?: string; durationMs?: number }
  | { id: string; type: 'drawing'; attachmentId: string; previewFilename: string; drawingFilename?: string; title?: string; width?: number; height?: number }

export interface PlumeDocument {
  schemaVersion: number
  blocks: PlumeBlock[]
}

export interface BlockHeadingAnchor {
  blockId: string
  level: number
  text: string
  slug: string
}

export interface ParsedInternalLink {
  noteId: string
  targetId?: string
}

export function newBlockId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `blk_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 10)}`
}

export function createEmptyDocument(): PlumeDocument {
  return {
    schemaVersion: PLUME_DOCUMENT_SCHEMA_VERSION,
    blocks: [{ id: newBlockId(), type: 'paragraph', runs: [] }],
  }
}

export function runsPlainText(runs: TextRun[] | undefined): string {
  if (!runs?.length) return ''
  return runs.map(r => r.text ?? '').join('')
}

export function plainTextRuns(text: string, marks?: TextMarks): TextRun[] {
  if (!text) return []
  return marks && hasAnyMarks(marks) ? [{ text, marks }] : [{ text }]
}

export function hasAnyMarks(marks?: TextMarks): boolean {
  if (!marks) return false
  return Boolean(
    marks.bold ||
      marks.italic ||
      marks.underline ||
      marks.strikethrough ||
      marks.code ||
      marks.textColor ||
      marks.highlightColor ||
      (marks.fontScale !== undefined && marks.fontScale !== 1) ||
      marks.link,
  )
}

export function mergeAdjacentRuns(runs: TextRun[]): TextRun[] {
  const out: TextRun[] = []
  for (const run of runs) {
    if (!run.text) continue
    const cleanMarks = hasAnyMarks(run.marks) ? { ...run.marks } : undefined
    const prev = out[out.length - 1]
    if (prev && JSON.stringify(prev.marks ?? {}) === JSON.stringify(cleanMarks ?? {})) {
      prev.text += run.text
    } else {
      out.push(cleanMarks ? { text: run.text, marks: cleanMarks } : { text: run.text })
    }
  }
  return out
}

export function splitRunsAtOffset(runs: TextRun[], offset: number): [TextRun[], TextRun[]] {
  const totalLen = runs.reduce((sum, r) => sum + (r.text?.length ?? 0), 0)
  const clamped = Math.max(0, Math.min(totalLen, offset))
  const before: TextRun[] = []
  const after: TextRun[] = []
  let cursor = 0
  for (const run of runs) {
    if (!run.text) continue
    const start = cursor
    const end = cursor + run.text.length
    if (end <= clamped) {
      before.push(run.marks ? { text: run.text, marks: { ...run.marks } } : { text: run.text })
    } else if (start >= clamped) {
      after.push(run.marks ? { text: run.text, marks: { ...run.marks } } : { text: run.text })
    } else {
      const splitIdx = clamped - start
      const left = run.text.slice(0, splitIdx)
      const right = run.text.slice(splitIdx)
      if (left) before.push(run.marks ? { text: left, marks: { ...run.marks } } : { text: left })
      if (right) after.push(run.marks ? { text: right, marks: { ...run.marks } } : { text: right })
    }
    cursor = end
  }
  return [mergeAdjacentRuns(before), mergeAdjacentRuns(after)]
}

export function splitRunsByLine(runs: TextRun[]): TextRun[][] {
  const lines: TextRun[][] = [[]]
  for (const run of runs) {
    if (!run.text) continue
    let start = 0
    while (start <= run.text.length) {
      const nl = run.text.indexOf('\n', start)
      if (nl < 0) {
        const tail = run.text.slice(start)
        if (tail) {
          lines[lines.length - 1].push(run.marks ? { text: tail, marks: { ...run.marks } } : { text: tail })
        }
        break
      }
      const seg = run.text.slice(start, nl)
      if (seg) {
        lines[lines.length - 1].push(run.marks ? { text: seg, marks: { ...run.marks } } : { text: seg })
      }
      lines.push([])
      start = nl + 1
    }
  }
  return lines.map(l => mergeAdjacentRuns(l))
}

export function extractSelectedLines(
  runs: TextRun[],
  selStart: number,
  selEnd: number,
): { before: TextRun[]; selected: TextRun[]; after: TextRun[]; lineStart: number; lineEnd: number } {
  const full = runsPlainText(runs)
  const len = full.length
  const sMin = Math.max(0, Math.min(len, Math.min(selStart, selEnd)))
  const sMax = Math.max(sMin, Math.min(len, Math.max(selStart, selEnd)))
  const lineStart = sMin === 0 ? 0 : full.lastIndexOf('\n', sMin - 1) + 1
  const effectiveEnd = sMax > sMin && full[sMax - 1] === '\n' ? sMax - 1 : sMax
  const lineEndRaw = full.indexOf('\n', effectiveEnd)
  const lineEnd = lineEndRaw < 0 ? len : lineEndRaw

  const [beforeWithNl, rest] = splitRunsAtOffset(runs, lineStart)
  const [selected, afterWithNl] = splitRunsAtOffset(rest, Math.max(0, lineEnd - lineStart))
  const before = lineStart > 0 ? splitRunsAtOffset(beforeWithNl, Math.max(0, lineStart - 1))[0] : []
  const after = lineEnd < len ? splitRunsAtOffset(afterWithNl, 1)[1] : []
  return { before, selected, after, lineStart, lineEnd }
}

export function listItemsToMergedRuns(items: ListItemData[]): TextRun[] {
  const merged: TextRun[] = []
  items.forEach((item, idx) => {
    if (idx > 0) merged.push({ text: '\n' })
    for (const r of item.runs ?? []) {
      if (r.text) merged.push(r.marks ? { text: r.text, marks: { ...r.marks } } : { text: r.text })
    }
  })
  return mergeAdjacentRuns(merged)
}

export function documentHasMeaningfulContent(doc: PlumeDocument): boolean {
  for (const b of doc.blocks) {
    if (b.type === 'image' || b.type === 'audio' || b.type === 'drawing' || b.type === 'divider') return true
    if (b.type === 'code' && b.code.trim().length > 0) return true
    if (b.type === 'list' && b.items.some(it => runsPlainText(it.runs).trim().length > 0)) return true
    if (b.type === 'table' && b.rows.some(r => r.cells.some(c => runsPlainText(c.runs).trim().length > 0))) return true
    if ((b.type === 'paragraph' || b.type === 'heading' || b.type === 'quote' || b.type === 'callout') && runsPlainText(b.runs).trim().length > 0) {
      return true
    }
  }
  return false
}

export type InlineToggleMark = 'bold' | 'italic' | 'underline' | 'strikethrough' | 'code' | 'highlight'

export function toggleMarkInRange(
  runs: TextRun[],
  selStart: number,
  selEnd: number,
  mark: InlineToggleMark,
  highlightHex = '#FFF176',
): TextRun[] {
  const totalLen = runsPlainText(runs).length
  const s = Math.max(0, Math.min(totalLen, Math.min(selStart, selEnd)))
  const e = Math.max(s, Math.min(totalLen, Math.max(selStart, selEnd)))
  if (e <= s) return runs

  const [before, rest] = splitRunsAtOffset(runs, s)
  const [mid, after] = splitRunsAtOffset(rest, e - s)
  const nonEmptyMid = mid.filter(r => r.text.length > 0)
  if (!nonEmptyMid.length) return runs

  const allHave = nonEmptyMid.every(r => {
    const m = r.marks
    if (!m) return false
    if (mark === 'highlight') return Boolean(m.highlightColor)
    return Boolean(m[mark])
  })

  const updatedMid: TextRun[] = nonEmptyMid.map(r => {
    const nextMarks: TextMarks = { ...(r.marks ?? {}) }
    if (mark === 'highlight') {
      if (allHave) delete nextMarks.highlightColor
      else {
        delete nextMarks.code
        nextMarks.highlightColor = highlightHex
      }
    } else if (mark === 'code') {
      if (allHave) delete nextMarks.code
      else {
        nextMarks.code = true
      }
    } else {
      if (allHave) delete nextMarks[mark]
      else {
        delete nextMarks.code
        nextMarks[mark] = true
      }
    }
    return hasAnyMarks(nextMarks) ? { text: r.text, marks: nextMarks } : { text: r.text }
  })

  return mergeAdjacentRuns([...before, ...updatedMid, ...after])
}

export function setTextColorInRange(
  runs: TextRun[],
  selStart: number,
  selEnd: number,
  hex: string | undefined,
): TextRun[] {
  const totalLen = runsPlainText(runs).length
  const s = Math.max(0, Math.min(totalLen, Math.min(selStart, selEnd)))
  const e = Math.max(s, Math.min(totalLen, Math.max(selStart, selEnd)))
  if (e <= s) return runs
  const [before, rest] = splitRunsAtOffset(runs, s)
  const [mid, after] = splitRunsAtOffset(rest, e - s)
  const updatedMid: TextRun[] = mid.map(r => {
    const nextMarks: TextMarks = { ...(r.marks ?? {}) }
    if (hex) nextMarks.textColor = hex
    else delete nextMarks.textColor
    return hasAnyMarks(nextMarks) ? { text: r.text, marks: nextMarks } : { text: r.text }
  })
  return mergeAdjacentRuns([...before, ...updatedMid, ...after])
}

export function clearMarksInRange(runs: TextRun[], selStart: number, selEnd: number): TextRun[] {
  const totalLen = runsPlainText(runs).length
  const s = Math.max(0, Math.min(totalLen, Math.min(selStart, selEnd)))
  const e = Math.max(s, Math.min(totalLen, Math.max(selStart, selEnd)))
  if (e <= s) return runs
  const [before, rest] = splitRunsAtOffset(runs, s)
  const [mid, after] = splitRunsAtOffset(rest, e - s)
  const plain = runsPlainText(mid)
  return mergeAdjacentRuns([...before, ...(plain ? [{ text: plain }] : []), ...after])
}

export function applyLinkInRange(
  runs: TextRun[],
  selStart: number,
  selEnd: number,
  label: string,
  link: LinkRef,
): TextRun[] {
  const totalLen = runsPlainText(runs).length
  const s = Math.max(0, Math.min(totalLen, Math.min(selStart, selEnd)))
  const e = Math.max(s, Math.min(totalLen, Math.max(selStart, selEnd)))
  const [before, rest] = splitRunsAtOffset(runs, s)
  const [mid, after] = splitRunsAtOffset(rest, e - s)
  const preservedMarks: TextMarks = { ...(mid[0]?.marks ?? {}), link }
  const text = label || runsPlainText(mid) || link.url
  return mergeAdjacentRuns([...before, { text, marks: preservedMarks }, ...after])
}

export function removeLinkInRange(runs: TextRun[], selStart: number, selEnd: number): TextRun[] {
  const totalLen = runsPlainText(runs).length
  const s = Math.max(0, Math.min(totalLen, Math.min(selStart, selEnd)))
  const e = Math.max(s, Math.min(totalLen, Math.max(selStart, selEnd)))
  if (e <= s) return runs
  const [before, rest] = splitRunsAtOffset(runs, s)
  const [mid, after] = splitRunsAtOffset(rest, e - s)
  const updatedMid: TextRun[] = mid.map(r => {
    if (!r.marks?.link) return r
    const nextMarks: TextMarks = { ...r.marks }
    delete nextMarks.link
    return hasAnyMarks(nextMarks) ? { text: r.text, marks: nextMarks } : { text: r.text }
  })
  return mergeAdjacentRuns([...before, ...updatedMid, ...after])
}

export function slugifyText(text: string): string {
  const normalized = text
    .trim()
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-z0-9\s-]/g, '')
    .trim()
    .replace(/\s+/g, '-')
    .replace(/-+/g, '-')
  return normalized || 'section'
}

export function buildInternalPlumeLink(noteId: string, blockId?: string): string {
  return blockId ? `plume://note/${noteId}#${blockId}` : `plume://note/${noteId}`
}

export function parseInternalPlumeLink(href: string): ParsedInternalLink | null {
  const match = /^plume:\/\/note\/([a-zA-Z0-9_-]+)(?:#([a-zA-Z0-9_-]+))?$/i.exec(href.trim())
  if (!match) return null
  return { noteId: match[1], targetId: match[2] || undefined }
}

export function extractDocumentHeadings(doc: PlumeDocument): BlockHeadingAnchor[] {
  const seen = new Map<string, number>()
  const result: BlockHeadingAnchor[] = []
  for (const block of doc.blocks) {
    if (block.type !== 'heading') continue
    const text = runsPlainText(block.runs).trim()
    if (!text) continue
    const base = slugifyText(text)
    const count = seen.get(base) ?? 0
    seen.set(base, count + 1)
    const slug = count === 0 ? base : `${base}-${count + 1}`
    result.push({
      blockId: block.id,
      level: Math.min(6, Math.max(1, block.level || 1)),
      text,
      slug,
    })
  }
  return result
}

export function resolveBlockIdInDocument(doc: PlumeDocument, targetIdOrSlug?: string): string | undefined {
  if (!targetIdOrSlug) return undefined
  const direct = doc.blocks.find(b => b.id === targetIdOrSlug)
  if (direct) return direct.id
  const headings = extractDocumentHeadings(doc)
  return headings.find(h => h.slug === targetIdOrSlug)?.blockId
}

export function normalizeDocument(raw: unknown): PlumeDocument {
  if (!raw || typeof raw !== 'object') return createEmptyDocument()
  const obj = raw as { schemaVersion?: unknown; blocks?: unknown[] }
  const blocks: PlumeBlock[] = Array.isArray(obj.blocks)
    ? obj.blocks
        .filter((b): b is PlumeBlock => Boolean(b && typeof b === 'object' && typeof (b as PlumeBlock).type === 'string'))
        .map(b => {
          const id = typeof b.id === 'string' && b.id.trim() ? b.id : newBlockId()
          switch (b.type) {
            case 'heading':
              return { id, type: 'heading', level: Math.min(6, Math.max(1, Number(b.level) || 1)), runs: Array.isArray(b.runs) ? b.runs : [] }
            case 'list':
              return {
                id,
                type: 'list',
                style: b.style === 'ordered' || b.style === 'checklist' ? b.style : 'bullet',
                items: Array.isArray(b.items)
                  ? b.items.map(it => {
                      const validRec =
                        it?.recurrence === 'daily' ||
                        it?.recurrence === 'weekdays' ||
                        it?.recurrence === 'weekly' ||
                        it?.recurrence === 'monthly' ||
                        it?.recurrence === 'yearly'
                          ? it.recurrence
                          : null
                      return {
                        id: typeof it?.id === 'string' && it.id ? it.id : newBlockId(),
                        indent: Math.max(0, Math.min(4, Number(it?.indent) || 0)),
                        checked: Boolean(it?.checked),
                        runs: Array.isArray(it?.runs) ? it.runs : [],
                        ...(typeof it?.dueAt === 'number' && Number.isFinite(it.dueAt) ? { dueAt: it.dueAt } : {}),
                        ...(typeof it?.reminderAt === 'number' && Number.isFinite(it.reminderAt) ? { reminderAt: it.reminderAt } : {}),
                        ...(validRec ? { recurrence: validRec } : {}),
                      }
                    })
                  : [],
              }
            case 'table':
              return {
                id,
                type: 'table',
                rows: Array.isArray(b.rows)
                  ? b.rows.map((r, rIdx) => ({
                      id: typeof r?.id === 'string' && r.id ? r.id : newBlockId(),
                      isHeader: r?.isHeader ?? rIdx === 0,
                      cells: Array.isArray(r?.cells)
                        ? r.cells.map(c => ({
                            id: typeof c?.id === 'string' && c.id ? c.id : newBlockId(),
                            runs: Array.isArray(c?.runs) ? c.runs : [],
                          }))
                        : [],
                    }))
                  : [],
              }
            case 'quote': {
              const qIndent = Math.max(0, Math.min(4, Number((b as { indent?: number }).indent) || 0))
              return qIndent > 0
                ? { id, type: 'quote', runs: Array.isArray(b.runs) ? b.runs : [], indent: qIndent }
                : { id, type: 'quote', runs: Array.isArray(b.runs) ? b.runs : [] }
            }
            case 'code':
              return { id, type: 'code', language: typeof b.language === 'string' ? b.language : '', code: typeof b.code === 'string' ? b.code : '' }
            case 'callout':
              return {
                id,
                type: 'callout',
                tone: b.tone === 'warning' || b.tone === 'tip' ? b.tone : 'info',
                runs: Array.isArray(b.runs) ? b.runs : [],
              }
            case 'divider':
              return { id, type: 'divider' }
            case 'image':
              return {
                id,
                type: 'image',
                attachmentId: String(b.attachmentId ?? ''),
                filename: String(b.filename ?? ''),
                caption: typeof b.caption === 'string' ? b.caption : '',
                displayWidthPercent: Math.max(25, Math.min(100, Number(b.displayWidthPercent) || 92)),
              }
            case 'audio':
              return {
                id,
                type: 'audio',
                attachmentId: String(b.attachmentId ?? ''),
                filename: String(b.filename ?? ''),
                title: typeof b.title === 'string' ? b.title : '',
                durationMs: Math.max(0, Number(b.durationMs) || 0),
              }
            case 'drawing':
              return {
                id,
                type: 'drawing',
                attachmentId: String(b.attachmentId ?? ''),
                previewFilename: String(b.previewFilename ?? ''),
                drawingFilename: typeof b.drawingFilename === 'string' ? b.drawingFilename : '',
                title: typeof b.title === 'string' ? b.title : '',
                width: Math.max(0, Number(b.width) || 0),
                height: Math.max(0, Number(b.height) || 0),
              }
            case 'paragraph':
            default: {
              const pIndent = Math.max(0, Math.min(4, Number((b as { indent?: number }).indent) || 0))
              const runs = Array.isArray((b as { runs?: TextRun[] }).runs) ? (b as { runs: TextRun[] }).runs : []
              return pIndent > 0 ? { id, type: 'paragraph', runs, indent: pIndent } : { id, type: 'paragraph', runs }
            }
          }
        })
    : []
  return {
    schemaVersion: Number(obj.schemaVersion) || PLUME_DOCUMENT_SCHEMA_VERSION,
    blocks: blocks.length > 0 ? blocks : [{ id: newBlockId(), type: 'paragraph', runs: [] }],
  }
}

export function documentToPlainText(doc: PlumeDocument): string {
  const lines: string[] = []
  for (const block of doc.blocks) {
    switch (block.type) {
      case 'paragraph':
      case 'heading':
      case 'quote':
      case 'callout':
        lines.push(runsPlainText(block.runs))
        break
      case 'list':
        block.items.forEach((item, idx) => {
          const text = runsPlainText(item.runs)
          const prefix =
            block.style === 'checklist'
              ? item.checked
                ? '☑ '
                : '☐ '
              : block.style === 'ordered'
                ? `${idx + 1}. `
                : '• '
          lines.push(`${'  '.repeat(item.indent ?? 0)}${prefix}${text}`)
        })
        break
      case 'table':
        for (const row of block.rows) {
          lines.push(row.cells.map(c => runsPlainText(c.runs).trim()).join(' · '))
        }
        break
      case 'code':
        lines.push(block.code)
        break
      case 'divider':
        lines.push('──────────')
        break
      case 'image':
        if (block.caption?.trim()) lines.push(block.caption.trim())
        break
      case 'audio':
        lines.push(block.title?.trim() ? `🎵 ${block.title.trim()}` : `🎵 ${block.filename}`)
        break
      case 'drawing':
        lines.push(`✏️ ${block.title?.trim() || 'Dessin'}`)
        break
    }
  }
  return lines.join('\n').trim()
}

function runsToMarkdown(runs: TextRun[]): string {
  return runs
    .map(run => {
      let out = run.text
      if (!out) return ''
      const m = run.marks
      if (!m) return out
      if (m.code) {
        out = `\`${out}\``
      } else {
        if (m.bold && m.italic) out = `***${out}***`
        else if (m.bold) out = `**${out}**`
        else if (m.italic) out = `*${out}*`
        if (m.strikethrough) out = `~~${out}~~`
        if (m.underline) out = `<u>${out}</u>`
        if (m.highlightColor) out = `<mark style="background-color:${m.highlightColor}">${out}</mark>`
        if (m.textColor) out = `<span style="color:${m.textColor}">${out}</span>`
      }
      if (m.link?.url) {
        out = `[${out}](${m.link.url})`
      }
      return out
    })
    .join('')
}

export function documentToMarkdown(doc: PlumeDocument): string {
  const parts: string[] = []
  for (const block of doc.blocks) {
    switch (block.type) {
      case 'paragraph':
        parts.push(runsToMarkdown(block.runs))
        break
      case 'heading': {
        const level = Math.min(6, Math.max(1, block.level || 1))
        parts.push(`${'#'.repeat(level)} ${runsToMarkdown(block.runs)}`)
        break
      }
      case 'list': {
        const itemLines = block.items.map((item, idx) => {
          const pad = '  '.repeat(item.indent ?? 0)
          const body = runsToMarkdown(item.runs)
          if (block.style === 'checklist') return `${pad}- [${item.checked ? 'x' : ' '}] ${body}`
          if (block.style === 'ordered') return `${pad}${idx + 1}. ${body}`
          return `${pad}- ${body}`
        })
        parts.push(itemLines.join('\n'))
        break
      }
      case 'table': {
        if (!block.rows.length) break
        const colCount = Math.max(1, ...block.rows.map(r => r.cells.length))
        const formatRow = (cells: TableCellData[]) =>
          `| ${Array.from({ length: colCount }, (_, i) => runsToMarkdown(cells[i]?.runs ?? []).replace(/\|/g, '\\|').trim()).join(' | ')} |`
        const header = formatRow(block.rows[0].cells)
        const sep = `| ${Array.from({ length: colCount }, () => '---').join(' | ')} |`
        const body = block.rows.slice(1).map(r => formatRow(r.cells))
        parts.push([header, sep, ...body].join('\n'))
        break
      }
      case 'quote': {
        const text = runsToMarkdown(block.runs)
        parts.push(text.split('\n').map(l => `> ${l}`).join('\n'))
        break
      }
      case 'callout': {
        const tag = block.tone === 'warning' ? 'WARNING' : block.tone === 'tip' ? 'TIP' : 'NOTE'
        const text = runsToMarkdown(block.runs)
        parts.push(`> [!${tag}]\n` + text.split('\n').map(l => `> ${l}`).join('\n'))
        break
      }
      case 'code':
        parts.push(`\`\`\`${block.language ?? ''}\n${block.code}\n\`\`\``)
        break
      case 'divider':
        parts.push('---')
        break
      case 'image':
        parts.push(`![${block.caption?.trim() || 'Image'}](.plume-assets/${block.filename})`)
        break
      case 'audio':
        parts.push(`[🎵 ${block.title?.trim() || block.filename}](.plume-assets/${block.filename})`)
        break
      case 'drawing': {
        const title = block.title?.trim() || 'Dessin'
        parts.push(`![✏️ ${title}](.plume-assets/${block.previewFilename})<!--plume-draw:${block.drawingFilename ?? ''}-->`)
        break
      }
    }
  }
  return parts.join('\n\n').replace(/\n{3,}/g, '\n\n').trimEnd()
}

export function parseInlineMarkdownToRuns(raw: string, inherited: TextMarks = {}): TextRun[] {
  if (!raw) return []
  const tokenRegex =
    /(<span style="color:(#[0-9A-Fa-f]{6});?">([\s\S]*?)<\/span>|<mark style="background-color:(#[0-9A-Fa-f]{6});?">([\s\S]*?)<\/mark>|<u>([\s\S]*?)<\/u>|<s>([\s\S]*?)<\/s>|<del>([\s\S]*?)<\/del>|\[([^\]]+)\]\(([^)\s]+)\)|`([^`]+)`|\*\*\*([\s\S]+?)\*\*\*|\*\*([\s\S]+?)\*\*|==([^=\n]+)==|~~([\s\S]+?)~~|\*([^*\n]+)\*)/g
  const runs: TextRun[] = []
  const pushWithInherited = (text: string, extra?: TextMarks) => {
    if (!text) return
    const merged: TextMarks = { ...inherited, ...(extra ?? {}) }
    runs.push(hasAnyMarks(merged) ? { text, marks: merged } : { text })
  }
  let lastIdx = 0
  let m: RegExpExecArray | null
  while ((m = tokenRegex.exec(raw)) !== null) {
    if (m.index > lastIdx) {
      pushWithInherited(raw.slice(lastIdx, m.index))
    }
    if (m[2] && m[3] !== undefined) {
      runs.push(...parseInlineMarkdownToRuns(m[3], { ...inherited, textColor: m[2] }))
    } else if (m[4] && m[5] !== undefined) {
      runs.push(...parseInlineMarkdownToRuns(m[5], { ...inherited, highlightColor: m[4] }))
    } else if (m[6] !== undefined) {
      runs.push(...parseInlineMarkdownToRuns(m[6], { ...inherited, underline: true }))
    } else if (m[7] !== undefined) {
      runs.push(...parseInlineMarkdownToRuns(m[7], { ...inherited, strikethrough: true }))
    } else if (m[8] !== undefined) {
      runs.push(...parseInlineMarkdownToRuns(m[8], { ...inherited, strikethrough: true }))
    } else if (m[9] !== undefined && m[10] !== undefined) {
      const url = m[10].trim()
      const parsedInternal = parseInternalPlumeLink(url)
      const link: LinkRef = parsedInternal
        ? { url, noteId: parsedInternal.noteId, blockId: parsedInternal.targetId }
        : { url }
      runs.push(...parseInlineMarkdownToRuns(m[9], { ...inherited, link }))
    } else if (m[11] !== undefined) {
      pushWithInherited(m[11], { code: true })
    } else if (m[12] !== undefined) {
      runs.push(...parseInlineMarkdownToRuns(m[12], { ...inherited, bold: true, italic: true }))
    } else if (m[13] !== undefined) {
      runs.push(...parseInlineMarkdownToRuns(m[13], { ...inherited, bold: true }))
    } else if (m[14] !== undefined) {
      runs.push(...parseInlineMarkdownToRuns(m[14], { ...inherited, highlightColor: '#FFF176' }))
    } else if (m[15] !== undefined) {
      runs.push(...parseInlineMarkdownToRuns(m[15], { ...inherited, strikethrough: true }))
    } else if (m[16] !== undefined) {
      runs.push(...parseInlineMarkdownToRuns(m[16], { ...inherited, italic: true }))
    }
    lastIdx = m.index + m[0].length
  }
  if (lastIdx < raw.length) {
    pushWithInherited(raw.slice(lastIdx))
  }
  return mergeAdjacentRuns(runs)
}

export function markdownToDocument(
  markdown: string,
  existingDoc?: PlumeDocument | null,
  attachments: { id: string; filename: string; companionFilename?: string; width?: number; height?: number; durationMs?: number; displayWidthPercent?: number }[] = [],
): PlumeDocument {
  const existingHeadings = existingDoc
    ? extractDocumentHeadings(existingDoc)
    : []
  const usedIds = new Set<string>()
  const pickHeadingId = (level: number, text: string): string => {
    const slug = slugifyText(text)
    const match =
      existingHeadings.find(h => !usedIds.has(h.blockId) && h.level === level && h.text === text) ??
      existingHeadings.find(h => !usedIds.has(h.blockId) && h.slug === slug)
    const id = match ? match.blockId : newBlockId()
    usedIds.add(id)
    return id
  }

  const lines = markdown.replaceAll('\r\n', '\n').split('\n')
  const blocks: PlumeBlock[] = []
  let i = 0
  while (i < lines.length) {
    const line = lines[i]
    const trimmed = line.trim()

    if (!trimmed) {
      i++
      continue
    }

    const fenceMatch = /^ {0,3}(`{3,}|~{3,})(.*)$/.exec(line)
    if (fenceMatch) {
      const fenceChar = fenceMatch[1][0]
      const fenceLen = fenceMatch[1].length
      const language = fenceMatch[2].trim()
      const codeLines: string[] = []
      i++
      while (i < lines.length) {
        const closeMatch = /^ {0,3}(`{3,}|~{3,})\s*$/.exec(lines[i])
        if (closeMatch && closeMatch[1][0] === fenceChar && closeMatch[1].length >= fenceLen) {
          i++
          break
        }
        codeLines.push(lines[i])
        i++
      }
      blocks.push({ id: newBlockId(), type: 'code', language, code: codeLines.join('\n') })
      continue
    }

    const headingMatch = /^\s{0,3}(#{1,6})\s+(.+?)\s*#*\s*$/.exec(line)
    if (headingMatch) {
      const level = headingMatch[1].length
      const body = headingMatch[2].trim()
      const runs = parseInlineMarkdownToRuns(body)
      blocks.push({
        id: pickHeadingId(level, runsPlainText(runs)),
        type: 'heading',
        level,
        runs,
      })
      i++
      continue
    }

    if (/^(?:---|\*\*\*|──────────)$/.test(trimmed)) {
      blocks.push({ id: newBlockId(), type: 'divider' })
      i++
      continue
    }

    const drawingMatch = /^!\[✏️\s*([^\]]*)\]\(\.?plume-assets\/([\w.-]+)\)(?:<!--plume-draw:([\w.-]*)-->)?$/.exec(trimmed)
    if (drawingMatch) {
      const previewFilename = drawingMatch[2]
      const drawingFilename = drawingMatch[3] || ''
      const att = attachments.find(a => a.filename === previewFilename || (drawingFilename && a.companionFilename === drawingFilename))
      blocks.push({
        id: newBlockId(),
        type: 'drawing',
        attachmentId: att?.id ?? previewFilename,
        previewFilename,
        drawingFilename: drawingFilename || att?.companionFilename || '',
        title: drawingMatch[1].trim(),
        width: att?.width ?? 0,
        height: att?.height ?? 0,
      })
      i++
      continue
    }

    const imageMatch = /^!\[([^\]]*)\]\(\.?plume-assets\/([\w.-]+)\)$/.exec(trimmed)
    if (imageMatch) {
      const filename = imageMatch[2]
      const att = attachments.find(a => a.filename === filename)
      blocks.push({
        id: newBlockId(),
        type: 'image',
        attachmentId: att?.id ?? filename,
        filename,
        caption: imageMatch[1] === 'Image' ? '' : imageMatch[1],
        displayWidthPercent: att?.displayWidthPercent ?? 92,
      })
      i++
      continue
    }

    const audioMatch = /^\[🎵\s*([^\]]*)\]\(\.?plume-assets\/([\w.-]+)\)$/.exec(trimmed)
    if (audioMatch) {
      const filename = audioMatch[2]
      const att = attachments.find(a => a.filename === filename)
      blocks.push({
        id: newBlockId(),
        type: 'audio',
        attachmentId: att?.id ?? filename,
        filename,
        title: audioMatch[1].trim(),
        durationMs: att?.durationMs ?? 0,
      })
      i++
      continue
    }

    if (trimmed.startsWith('|') && i + 1 < lines.length && /^\s*\|?(?:\s*:?-{2,}:?\s*\|)+\s*:?-{2,}:?\s*\|?\s*$/.test(lines[i + 1].trim())) {
      const rows: TableRowData[] = []
      let rowIdx = 0
      while (i < lines.length && lines[i].trim().startsWith('|')) {
        const rawRow = lines[i].trim()
        const rawCells = rawRow.replace(/^\|/, '').replace(/\|$/, '').split(/(?<!\\)\|/)
        const isSep = rawCells.every(c => /^:?-{2,}:?$/.test(c.trim()))
        if (!isSep) {
          rows.push({
            id: newBlockId(),
            isHeader: rowIdx === 0,
            cells: rawCells.map(c => ({
              id: newBlockId(),
              runs: parseInlineMarkdownToRuns(c.trim().replace(/\\\|/g, '|')),
            })),
          })
          rowIdx++
        }
        i++
      }
      if (rows.length > 0) {
        blocks.push({ id: newBlockId(), type: 'table', rows })
        continue
      }
    }

    if (trimmed.startsWith('>')) {
      const quoteLines: string[] = []
      while (i < lines.length && lines[i].trim().startsWith('>')) {
        quoteLines.push(lines[i].trim().replace(/^>\s?/, ''))
        i++
      }
      const first = quoteLines[0]?.trim() ?? ''
      const calloutMatch = /^\[!(NOTE|INFO|WARNING|TIP)\]$/i.exec(first)
      if (calloutMatch) {
        const rawTone = calloutMatch[1].toUpperCase()
        const tone: CalloutTone = rawTone === 'WARNING' ? 'warning' : rawTone === 'TIP' ? 'tip' : 'info'
        blocks.push({
          id: newBlockId(),
          type: 'callout',
          tone,
          runs: parseInlineMarkdownToRuns(quoteLines.slice(1).join('\n')),
        })
      } else {
        blocks.push({
          id: newBlockId(),
          type: 'quote',
          runs: parseInlineMarkdownToRuns(quoteLines.join('\n')),
        })
      }
      continue
    }

    const listKindOf = (l: string): { style: BlockListStyle; indent: number; checked: boolean; text: string } | null => {
      const indentChars = l.match(/^([ \t]*)/)?.[1] ?? ''
      const indent = Math.min(4, Math.floor(indentChars.replace(/\t/g, '  ').length / 2))
      const t = l.trimStart()
      const chk = /^[-+*]\s+\[([ xX])\]\s*(.*)$/.exec(t)
      if (chk) return { style: 'checklist', indent, checked: chk[1].toLowerCase() === 'x', text: chk[2] }
      if (t.startsWith('☐ ')) return { style: 'checklist', indent, checked: false, text: t.slice(2) }
      if (t.startsWith('☑ ')) return { style: 'checklist', indent, checked: true, text: t.slice(2) }
      const ord = /^\d+\.\s+(.*)$/.exec(t)
      if (ord) return { style: 'ordered', indent, checked: false, text: ord[1] }
      const bul = /^(?:[-+*]|•)\s+(.*)$/.exec(t)
      if (bul) return { style: 'bullet', indent, checked: false, text: bul[1] }
      return null
    }

    const firstList = listKindOf(line)
    if (firstList) {
      const style = firstList.style
      const items: ListItemData[] = []
      while (i < lines.length) {
        const parsed = listKindOf(lines[i])
        if (!parsed || parsed.style !== style) break
        items.push({
          id: newBlockId(),
          indent: parsed.indent,
          checked: parsed.checked,
          runs: parseInlineMarkdownToRuns(parsed.text),
        })
        i++
      }
      blocks.push({ id: newBlockId(), type: 'list', style, items })
      continue
    }

    const paraLines: string[] = [line]
    i++
    while (i < lines.length) {
      const next = lines[i]
      const nextTrim = next.trim()
      if (
        !nextTrim ||
        /^ {0,3}(`{3,}|~{3,})/.test(next) ||
        /^\s{0,3}#{1,6}\s+/.test(next) ||
        /^(?:---|\*\*\*|──────────)$/.test(nextTrim) ||
        nextTrim.startsWith('>') ||
        nextTrim.startsWith('|') ||
        /^!\[[^\]]*\]\(\.?plume-assets\//.test(nextTrim) ||
        /^\[🎵\s*[^\]]*\]\(\.?plume-assets\//.test(nextTrim) ||
        listKindOf(next) !== null
      ) {
        break
      }
      paraLines.push(next)
      i++
    }
    blocks.push({
      id: newBlockId(),
      type: 'paragraph',
      runs: parseInlineMarkdownToRuns(paraLines.join('\n')),
    })
  }

  return {
    schemaVersion: PLUME_DOCUMENT_SCHEMA_VERSION,
    blocks: blocks.length > 0 ? blocks : [{ id: newBlockId(), type: 'paragraph', runs: [] }],
  }
}

function escapeHtml(text: string): string {
  return text.replace(/[&<>"']/g, ch => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[ch]!)
}

export function runsToHtml(runs: TextRun[], knownNoteIds?: Set<string>): string {
  return runs
    .map(run => {
      if (!run.text) return ''
      let html = escapeHtml(run.text).replaceAll('\n', '<br>')
      const m = run.marks
      if (!m) return html
      if (m.code) {
        html = `<code>${html}</code>`
      } else {
        if (m.bold) html = `<strong>${html}</strong>`
        if (m.italic) html = `<em>${html}</em>`
        if (m.underline) html = `<u>${html}</u>`
        if (m.strikethrough) html = `<s>${html}</s>`
        const styles: string[] = []
        if (m.textColor) styles.push(`color:${escapeHtml(m.textColor)}`)
        if (m.highlightColor) styles.push(`background-color:${escapeHtml(m.highlightColor)}`)
        if (m.fontScale && m.fontScale !== 1) styles.push(`font-size:${Math.round(m.fontScale * 100)}%`)
        if (styles.length) html = `<span style="${styles.join(';')}">${html}</span>`
      }
      if (m.link?.url) {
        const parsed = parseInternalPlumeLink(m.link.url)
        if (parsed) {
          const broken = Boolean(knownNoteIds && !knownNoteIds.has(parsed.noteId))
          html = `<a href="${escapeHtml(m.link.url)}" class="internal-link${broken ? ' broken' : ''}" data-plume-note="${escapeHtml(parsed.noteId)}"${parsed.targetId ? ` data-plume-slug="${escapeHtml(parsed.targetId)}"` : ''}>${html}</a>`
        } else {
          html = `<a href="${escapeHtml(m.link.url)}" target="_blank" rel="noopener noreferrer">${html}</a>`
        }
      }
      return html
    })
    .join('')
}

export function documentToPreviewHtml(
  doc: PlumeDocument,
  imageUrls: Record<string, string> = {},
  knownNoteIds?: Set<string>,
  sectionCopyLabel = 'Copier le lien',
): string {
  const parts: string[] = []
  for (const block of doc.blocks) {
    switch (block.type) {
      case 'paragraph': {
        const pIndent = Math.max(0, Math.min(4, block.indent ?? 0))
        const pStyle = pIndent > 0 ? ` style="padding-left:${pIndent * 22}px"` : ''
        parts.push(`<p data-block-id="${escapeHtml(block.id)}"${pStyle}>${runsToHtml(block.runs, knownNoteIds) || '<br>'}</p>`)
        break
      }
      case 'heading': {
        const lvl = Math.min(6, Math.max(1, block.level || 1))
        const plain = runsPlainText(block.runs)
        parts.push(
          `<h${lvl} id="plume-sec-${escapeHtml(block.id)}" data-block-id="${escapeHtml(block.id)}">` +
            `${runsToHtml(block.runs, knownNoteIds)}` +
            `<button type="button" class="section-copy-btn" data-copy-section="${escapeHtml(block.id)}" data-section-title="${escapeHtml(plain)}" title="${escapeHtml(sectionCopyLabel)}" aria-label="${escapeHtml(sectionCopyLabel)}">§</button>` +
          `</h${lvl}>`,
        )
        break
      }
      case 'list': {
        if (block.style === 'checklist') {
          const lis = block.items
            .map(
              it =>
                `<li class="task-list-item" data-block-id="${escapeHtml(it.id)}" style="margin-left:${(it.indent ?? 0) * 18}px">` +
                `<input type="checkbox" ${it.checked ? 'checked ' : ''}data-block-check="${escapeHtml(block.id)}:${escapeHtml(it.id)}"> ` +
                `<span>${runsToHtml(it.runs, knownNoteIds)}</span></li>`,
            )
            .join('')
          parts.push(`<ul class="contains-task-list" data-block-id="${escapeHtml(block.id)}">${lis}</ul>`)
        } else {
          const tag = block.style === 'ordered' ? 'ol' : 'ul'
          const lis = block.items
            .map(
              it =>
                `<li data-block-id="${escapeHtml(it.id)}" style="margin-left:${(it.indent ?? 0) * 18}px">${runsToHtml(it.runs, knownNoteIds)}</li>`,
            )
            .join('')
          parts.push(`<${tag} data-block-id="${escapeHtml(block.id)}">${lis}</${tag}>`)
        }
        break
      }
      case 'table': {
        const rowsHtml = block.rows
          .map((row, rIdx) => {
            const cellTag = row.isHeader || rIdx === 0 ? 'th' : 'td'
            const cells = row.cells.map(c => `<${cellTag}>${runsToHtml(c.runs, knownNoteIds)}</${cellTag}>`).join('')
            return `<tr>${cells}</tr>`
          })
          .join('')
        parts.push(`<table data-block-id="${escapeHtml(block.id)}"><tbody>${rowsHtml}</tbody></table>`)
        break
      }
      case 'quote': {
        const qIndent = Math.max(0, Math.min(4, block.indent ?? 0))
        const qStyle = qIndent > 0 ? ` style="margin-left:${qIndent * 22}px"` : ''
        parts.push(`<blockquote data-block-id="${escapeHtml(block.id)}"${qStyle}>${runsToHtml(block.runs, knownNoteIds)}</blockquote>`)
        break
      }
      case 'callout':
        parts.push(`<div class="plume-callout plume-callout-${escapeHtml(block.tone ?? 'info')}" data-block-id="${escapeHtml(block.id)}">${runsToHtml(block.runs, knownNoteIds)}</div>`)
        break
      case 'code': {
        const lang = escapeHtml(block.language?.trim() || 'code')
        parts.push(
          `<div class="code-block-wrap" data-block-id="${escapeHtml(block.id)}">` +
            `<div class="code-block-head"><span>${lang}</span><button type="button" data-copy-code="1">Copier</button></div>` +
            `<pre><code>${escapeHtml(block.code)}</code></pre>` +
          `</div>`,
        )
        break
      }
      case 'divider':
        parts.push(`<hr data-block-id="${escapeHtml(block.id)}">`)
        break
      case 'image': {
        const url = imageUrls[block.filename]
        const w = Math.max(25, Math.min(100, block.displayWidthPercent ?? 92))
        if (url) {
          parts.push(
            `<figure class="inline-image-figure" data-block-id="${escapeHtml(block.id)}">` +
              `<img class="inline-note-image" src="${escapeHtml(url)}" alt="${escapeHtml(block.caption || 'Image')}" style="width:${w}%">` +
              (block.caption ? `<figcaption>${escapeHtml(block.caption)}</figcaption>` : '') +
            `</figure>`,
          )
        } else {
          parts.push(`<p data-block-id="${escapeHtml(block.id)}">[Image: ${escapeHtml(block.filename)}]</p>`)
        }
        break
      }
      case 'audio': {
        const url = imageUrls[block.filename]
        parts.push(
          `<div class="audio-block-preview" data-block-id="${escapeHtml(block.id)}">` +
            `<strong>🎵 ${escapeHtml(block.title?.trim() || block.filename)}</strong>` +
            (url ? `<audio controls src="${escapeHtml(url)}"></audio>` : `<span>(${escapeHtml(block.filename)})</span>`) +
          `</div>`,
        )
        break
      }
      case 'drawing': {
        const url = imageUrls[block.previewFilename]
        const label = block.title?.trim() || 'Dessin'
        if (url) {
          parts.push(
            `<figure class="inline-image-figure inline-drawing-figure" data-block-id="${escapeHtml(block.id)}">` +
              `<img class="inline-note-image inline-drawing-image" src="${escapeHtml(url)}" alt="${escapeHtml(label)}">` +
              (block.title?.trim() ? `<figcaption>${escapeHtml(block.title.trim())}</figcaption>` : '') +
            `</figure>`,
          )
        } else {
          parts.push(`<p data-block-id="${escapeHtml(block.id)}">✏️ ${escapeHtml(label)}</p>`)
        }
        break
      }
    }
  }
  return parts.join('\n')
}
