import {
  extractDocumentHeadings,
  type PlumeDocument,
} from './blockDocument'

export interface HeadingAnchor {
  level: number
  text: string
  slug: string
  blockId?: string
  lineIndex: number
}

export interface ParsedInternalLink {
  noteId: string
  slug?: string
}

export interface GfmTableBlock {
  start: number
  end: number
  rows: string[][]
}

export function slugifyHeading(text: string): string {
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

export function extractHeadings(markdown: string): HeadingAnchor[] {
  const result: HeadingAnchor[] = []
  const seen = new Map<string, number>()
  let inFence = false
  let fenceChar = ''
  const lines = markdown.split('\n')

  lines.forEach((line, lineIndex) => {
    const fenceMatch = /^ {0,3}(`{3,}|~{3,})/.exec(line)
    if (fenceMatch) {
      const marker = fenceMatch[1][0]
      if (!inFence) {
        inFence = true
        fenceChar = marker
      } else if (marker === fenceChar && /^ {0,3}(?:`{3,}|~{3,})\s*$/.test(line)) {
        inFence = false
        fenceChar = ''
      }
      return
    }
    if (inFence) return

    const match = /^\s{0,3}(#{1,6})\s+(.+?)\s*#*\s*$/.exec(line)
    if (!match) return
    const text = match[2].trim()
    const base = slugifyHeading(text)
    const count = seen.get(base) ?? 0
    seen.set(base, count + 1)
    const slug = count === 0 ? base : `${base}-${count + 1}`
    result.push({ level: match[1].length, text, slug, lineIndex })
  })

  return result
}

function decodeBasicHtmlEntities(text: string): string {
  return text
    .replace(/&nbsp;/gi, ' ')
    .replace(/&amp;/gi, '&')
    .replace(/&lt;/gi, '<')
    .replace(/&gt;/gi, '>')
    .replace(/&quot;/gi, '"')
    .replace(/&#39;/gi, "'")
}

export function extractHeadingsFromHtml(html: string): HeadingAnchor[] {
  const result: HeadingAnchor[] = []
  const seen = new Map<string, number>()
  const tagRegex = /<h([1-6])\b[^>]*>([\s\S]*?)<\/h\1>/gi
  let match: RegExpExecArray | null
  let index = 0
  while ((match = tagRegex.exec(html)) !== null) {
    const level = Number(match[1])
    const plain = decodeBasicHtmlEntities(match[2].replace(/<[^>]+>/g, ' ')).replace(/\s+/g, ' ').trim()
    if (!plain) continue
    const base = slugifyHeading(plain)
    const count = seen.get(base) ?? 0
    seen.set(base, count + 1)
    const slug = count === 0 ? base : `${base}-${count + 1}`
    result.push({ level, text: plain, slug, lineIndex: index++ })
  }
  return result
}

export function extractNoteHeadings(note: {
  type: 'SIMPLE' | 'MARKDOWN'
  content: string
  html?: string | null
  document?: PlumeDocument
}): HeadingAnchor[] {
  if (note.document) {
    return extractDocumentHeadings(note.document).map((h, idx) => ({
      level: h.level,
      text: h.text,
      slug: h.blockId,
      blockId: h.blockId,
      lineIndex: idx,
    }))
  }
  if (note.type === 'MARKDOWN') return extractHeadings(note.content)
  if (note.html) {
    const htmlHeadings = extractHeadingsFromHtml(note.html)
    if (htmlHeadings.length > 0) return htmlHeadings
  }
  return extractHeadings(note.content)
}

export function buildInternalPlumeLink(noteId: string, blockIdOrSlug?: string): string {
  return blockIdOrSlug ? `plume://note/${noteId}#${blockIdOrSlug}` : `plume://note/${noteId}`
}

export function parseInternalPlumeLink(href: string): ParsedInternalLink | null {
  const match = /^plume:\/\/note\/([a-zA-Z0-9_-]+)(?:#([a-zA-Z0-9_-]+))?$/i.exec(href.trim())
  if (!match) return null
  return { noteId: match[1], slug: match[2] || undefined }
}

function splitTableRow(line: string): string[] {
  const trimmed = line.trim().replace(/^\|/, '').replace(/\|$/, '')
  const cells: string[] = []
  let current = ''
  for (let i = 0; i < trimmed.length; i++) {
    const ch = trimmed[i]
    if (ch === '\\' && trimmed[i + 1] === '|') {
      current += '|'
      i += 1
    } else if (ch === '|') {
      cells.push(current.trim())
      current = ''
    } else {
      current += ch
    }
  }
  cells.push(current.trim())
  return cells
}

function isTableSeparatorLine(line: string): boolean {
  const trimmed = line.trim()
  if (!trimmed.includes('|')) return false
  const cells = splitTableRow(trimmed)
  return cells.length >= 1 && cells.every(cell => /^:?-{3,}:?$/.test(cell.replace(/\s+/g, '')))
}

function isTableRowLine(line: string): boolean {
  const trimmed = line.trim()
  if (!trimmed.includes('|')) return false
  const pipeCount = (trimmed.match(/\|/g) ?? []).length
  return (trimmed.startsWith('|') && trimmed.endsWith('|') && pipeCount >= 2) ||
    trimmed.replace(/[|\s]/g, '').length > 0
}

export function parseGfmTableAt(content: string, offset: number): GfmTableBlock | null {
  const lines = content.split('\n')
  const lineStarts: number[] = []
  let acc = 0
  for (const line of lines) {
    lineStarts.push(acc)
    acc += line.length + 1
  }

  let caretLine = 0
  for (let i = 0; i < lineStarts.length; i++) {
    if (offset >= lineStarts[i]) caretLine = i
    else break
  }

  if (!isTableRowLine(lines[caretLine] ?? '') && !isTableSeparatorLine(lines[caretLine] ?? '')) {
    return null
  }

  let startLine = caretLine
  while (startLine > 0 && (isTableRowLine(lines[startLine - 1]) || isTableSeparatorLine(lines[startLine - 1]))) {
    startLine -= 1
  }
  let endLine = caretLine
  while (endLine < lines.length - 1 && (isTableRowLine(lines[endLine + 1]) || isTableSeparatorLine(lines[endLine + 1]))) {
    endLine += 1
  }

  if (endLine - startLine < 1 || !isTableSeparatorLine(lines[startLine + 1] ?? '')) {
    return null
  }

  const header = splitTableRow(lines[startLine])
  const width = Math.max(1, header.length)
  const rows: string[][] = [header.slice(0, width)]
  for (let i = startLine + 2; i <= endLine; i++) {
    const row = splitTableRow(lines[i])
    while (row.length < width) row.push('')
    rows.push(row.slice(0, width))
  }

  const start = lineStarts[startLine]
  const end = lineStarts[endLine] + lines[endLine].length
  return { start, end, rows }
}

function escapeTableCell(value: string): string {
  return value.replace(/\r?\n/g, ' ').replace(/(?<!\\)\|/g, '\\|').trim()
}

export function serializeGfmTable(rows: string[][]): string {
  if (!rows.length) return ''
  const colCount = Math.max(1, ...rows.map(r => r.length))
  const pad = (row: string[]) => Array.from({ length: colCount }, (_, i) => escapeTableCell(row[i] ?? ''))
  const header = pad(rows[0])
  const sep = Array.from({ length: colCount }, () => '---')
  const body = rows.slice(1).map(pad)
  const lines = [
    `| ${header.join(' | ')} |`,
    `| ${sep.join(' | ')} |`,
    ...body.map(r => `| ${r.join(' | ')} |`),
  ]
  return lines.join('\n')
}

export function applyMarkdownListEnter(content: string, caret: number): { text: string; caret: number } | null {
  const lineStart = content.lastIndexOf('\n', Math.max(0, caret - 1)) + 1
  const lineEndRaw = content.indexOf('\n', caret)
  const lineEnd = lineEndRaw < 0 ? content.length : lineEndRaw
  const beforeCaret = content.slice(lineStart, caret)
  const afterCaret = content.slice(caret, lineEnd)

  const taskMatch = /^(\s*)([-+*])\s+\[[ xX]\]\s+(.*)$/.exec(beforeCaret)
  if (taskMatch) {
    const [, indent, bullet, body] = taskMatch
    if (!body.trim() && !afterCaret.trim()) {
      const next = content.slice(0, lineStart) + content.slice(lineEnd)
      return { text: next, caret: lineStart }
    }
    const insertion = `\n${indent}${bullet} [ ] `
    return { text: content.slice(0, caret) + insertion + content.slice(caret), caret: caret + insertion.length }
  }

  const numMatch = /^(\s*)(\d+)([.)])\s+(.*)$/.exec(beforeCaret)
  if (numMatch) {
    const [, indent, numStr, punct, body] = numMatch
    if (!body.trim() && !afterCaret.trim()) {
      const next = content.slice(0, lineStart) + content.slice(lineEnd)
      return { text: next, caret: lineStart }
    }
    const insertion = `\n${indent}${Number(numStr) + 1}${punct} `
    return { text: content.slice(0, caret) + insertion + content.slice(caret), caret: caret + insertion.length }
  }

  const bulletMatch = /^(\s*)([-+*])\s+(.*)$/.exec(beforeCaret)
  if (bulletMatch) {
    const [, indent, bullet, body] = bulletMatch
    if (!body.trim() && !afterCaret.trim()) {
      const next = content.slice(0, lineStart) + content.slice(lineEnd)
      return { text: next, caret: lineStart }
    }
    const insertion = `\n${indent}${bullet} `
    return { text: content.slice(0, caret) + insertion + content.slice(caret), caret: caret + insertion.length }
  }

  return null
}
