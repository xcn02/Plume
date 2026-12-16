export interface StickyNoteImage {
  bytes: Uint8Array<ArrayBuffer>
  mimeType: 'image/png' | 'image/jpeg'
}

export interface StickyNoteEntry {
  rowId: string
  title: string
  text: string
  images: StickyNoteImage[]
}

export class StickyNotesWalError extends Error {
  constructor() {
    super('WAL mode is not supported for standalone reading.')
    this.name = 'StickyNotesWalError'
  }
}

export class StickyNotesReadError extends Error {
  constructor(message = 'Could not read Notes.db file.') {
    super(message)
    this.name = 'StickyNotesReadError'
  }
}

export const STICKY_NOTES_MAX_DB_BYTES = 64 * 1024 * 1024
const MAX_RTF_BYTES = 16 * 1024 * 1024
const MAX_IMAGE_BYTES_PER_OPEN = 32 * 1024 * 1024
const SQLITE_MAGIC = 'SQLite format 3\0'

const pictureStartRegex = /(?:^|[^\\])\{\\pict\b/g
const controlWordRegex = /^\\([a-z]+)-?\d* ?/

/** Reads hexadecimal PNG and JPEG pictures from RTF, in document order. */
export function readStickyNotesRtfImages(rtf: string): StickyNoteImage[] {
  const result: StickyNoteImage[] = []
  for (const match of rtf.matchAll(pictureStartRegex)) {
    const bracePos = match[0].indexOf('{')
    let index = (match.index ?? 0) + bracePos + '\\pict'.length + 1
    let depth = 1
    let mimeType: 'image/png' | 'image/jpeg' | null = null
    let highNibble = -1
    const bytes: number[] = []
    let aborted = false

    while (index < rtf.length && !aborted) {
      const current = rtf[index++]
      if (current === '{') {
        depth++
      } else if (current === '}') {
        depth--
        if (depth === 0) {
          if (mimeType && highNibble === -1 && bytes.length > 0) {
            result.push({ bytes: new Uint8Array(bytes), mimeType })
          }
          break
        }
      } else if (current === '\\') {
        const control = controlWordRegex.exec(rtf.slice(index - 1))
        if (!control) {
          index++
        } else {
          index = (index - 1) + control[0].length
          const word = control[1]
          if (word === 'bin') {
            aborted = true
          } else if (depth === 1 && word === 'pngblip') {
            mimeType = 'image/png'
          } else if (depth === 1 && word === 'jpegblip') {
            mimeType = 'image/jpeg'
          }
        }
      } else if (depth === 1 && mimeType && !/\s/.test(current)) {
        const nibble = parseInt(current, 16)
        if (Number.isNaN(nibble) || !/^[0-9a-fA-F]$/.test(current)) {
          aborted = true
        } else if (highNibble === -1) {
          highNibble = nibble
        } else {
          bytes.push((highNibble << 4) | nibble)
          highNibble = -1
        }
      }
    }
  }
  return result
}

type SqlValue = null | number | bigint | string | Uint8Array

interface SqlRow {
  rowId: bigint
  values: SqlValue[]
}

interface ColumnDef {
  name: string
  isIntegerPrimaryKey: boolean
}

function readVarint(bytes: Uint8Array, startOffset: number): { value: bigint; next: number } {
  let offset = startOffset
  let value = 0n
  for (let i = 0; i < 8; i++) {
    if (offset >= bytes.length) throw new StickyNotesReadError('Unexpected EOF reading varint')
    const byte = bytes[offset++]
    value = (value << 7n) | BigInt(byte & 0x7f)
    if ((byte & 0x80) === 0) {
      return { value: toSigned64(value), next: offset }
    }
  }
  if (offset >= bytes.length) throw new StickyNotesReadError('Unexpected EOF reading varint')
  const ninth = bytes[offset++]
  value = (value << 8n) | BigInt(ninth)
  return { value: toSigned64(value), next: offset }
}

function toSigned64(val: bigint): bigint {
  const masked = val & 0xffffffffffffffffn
  return (masked & 0x8000000000000000n) !== 0n ? masked - 0x10000000000000000n : masked
}

function readSignedBE(bytes: Uint8Array, offset: number, length: number): bigint {
  let val = 0n
  for (let i = 0; i < length; i++) {
    val = (val << 8n) | BigInt(bytes[offset + i])
  }
  const bits = BigInt(length * 8)
  const signBit = 1n << (bits - 1n)
  return (val & signBit) !== 0n ? val - (1n << bits) : val
}

function decodeText(bytes: Uint8Array, encoding: number): string {
  const label = encoding === 2 ? 'utf-16le' : encoding === 3 ? 'utf-16be' : 'utf-8'
  return new TextDecoder(label).decode(bytes)
}

function decodeRecord(payload: Uint8Array, encoding: number): SqlValue[] {
  const { value: headerSizeBig, next: headerStart } = readVarint(payload, 0)
  const headerSize = Number(headerSizeBig)
  if (!Number.isFinite(headerSize) || headerSize < 1 || headerSize > payload.length) {
    throw new StickyNotesReadError('Invalid SQLite record header')
  }
  const serialTypes: bigint[] = []
  let pos = headerStart
  while (pos < headerSize) {
    const { value, next } = readVarint(payload, pos)
    serialTypes.push(value)
    pos = next
  }

  let bodyPos = headerSize
  const view = new DataView(payload.buffer, payload.byteOffset, payload.byteLength)
  const values: SqlValue[] = []

  for (const serial of serialTypes) {
    const s = Number(serial)
    if (s === 0 || s === 10 || s === 11) {
      values.push(null)
    } else if (s === 1) {
      values.push(Number(readSignedBE(payload, bodyPos, 1)))
      bodyPos += 1
    } else if (s === 2) {
      values.push(Number(readSignedBE(payload, bodyPos, 2)))
      bodyPos += 2
    } else if (s === 3) {
      values.push(Number(readSignedBE(payload, bodyPos, 3)))
      bodyPos += 3
    } else if (s === 4) {
      values.push(Number(readSignedBE(payload, bodyPos, 4)))
      bodyPos += 4
    } else if (s === 5) {
      values.push(readSignedBE(payload, bodyPos, 6))
      bodyPos += 6
    } else if (s === 6) {
      values.push(readSignedBE(payload, bodyPos, 8))
      bodyPos += 8
    } else if (s === 7) {
      values.push(view.getFloat64(bodyPos, false))
      bodyPos += 8
    } else if (s === 8) {
      values.push(0)
    } else if (s === 9) {
      values.push(1)
    } else if (s >= 12 && s % 2 === 0) {
      const len = (s - 12) / 2
      values.push(payload.slice(bodyPos, bodyPos + len))
      bodyPos += len
    } else if (s >= 13 && s % 2 === 1) {
      const len = (s - 13) / 2
      values.push(decodeText(payload.subarray(bodyPos, bodyPos + len), encoding))
      bodyPos += len
    } else {
      values.push(null)
    }
  }
  return values
}

function readTableRows(
  bytes: Uint8Array,
  view: DataView,
  pageSize: number,
  usableSize: number,
  encoding: number,
  rootPage: number,
): SqlRow[] {
  const rows: SqlRow[] = []
  const visited = new Set<number>()
  const totalPages = Math.floor(bytes.length / pageSize)

  function assemblePayload(localStart: number, localSize: number, totalSize: number): Uint8Array {
    if (localSize >= totalSize) {
      return bytes.subarray(localStart, localStart + totalSize)
    }
    const out = new Uint8Array(totalSize)
    out.set(bytes.subarray(localStart, localStart + localSize), 0)
    let written = localSize
    let overflowPage = view.getUint32(localStart + localSize, false)
    const overflowVisited = new Set<number>()
    const chunkMax = usableSize - 4

    while (overflowPage !== 0 && written < totalSize) {
      if (overflowPage < 1 || overflowPage > totalPages || overflowVisited.has(overflowPage)) {
        throw new StickyNotesReadError('Corrupted overflow page chain')
      }
      overflowVisited.add(overflowPage)
      const off = (overflowPage - 1) * pageSize
      const nextPage = view.getUint32(off, false)
      const take = Math.min(chunkMax, totalSize - written)
      out.set(bytes.subarray(off + 4, off + 4 + take), written)
      written += take
      overflowPage = nextPage
    }
    return out
  }

  function walk(pageNo: number) {
    if (pageNo < 1 || pageNo > totalPages || visited.has(pageNo)) return
    visited.add(pageNo)
    const pageStart = (pageNo - 1) * pageSize
    const headerOffset = pageNo === 1 ? pageStart + 100 : pageStart
    const pageType = bytes[headerOffset]
    const cellCount = view.getUint16(headerOffset + 3, false)

    if (pageType === 0x05) {
      const rightChild = view.getUint32(headerOffset + 8, false)
      const ptrStart = headerOffset + 12
      for (let i = 0; i < cellCount; i++) {
        const ptr = view.getUint16(ptrStart + i * 2, false)
        const leftChild = view.getUint32(pageStart + ptr, false)
        walk(leftChild)
      }
      walk(rightChild)
    } else if (pageType === 0x0d) {
      const ptrStart = headerOffset + 8
      const U = usableSize
      const X = U - 35
      const M = Math.floor(((U - 12) * 32) / 255) - 23

      for (let i = 0; i < cellCount; i++) {
        const ptr = view.getUint16(ptrStart + i * 2, false)
        const cellStart = pageStart + ptr
        const { value: payloadLenBig, next: p1 } = readVarint(bytes, cellStart)
        const { value: rowId, next: p2 } = readVarint(bytes, p1)
        const P = Number(payloadLenBig)
        if (!Number.isFinite(P) || P < 0 || P > MAX_RTF_BYTES + 262144) continue
        let localSize = P
        if (P > X) {
          const K = M + ((P - M) % (U - 4))
          localSize = K <= X ? K : M
        }
        const payload = assemblePayload(p2, localSize, P)
        rows.push({ rowId, values: decodeRecord(payload, encoding) })
      }
    }
  }

  walk(rootPage)
  return rows
}

function parseCreateTableColumns(sql: string): ColumnDef[] {
  const openParen = sql.indexOf('(')
  const closeParen = sql.lastIndexOf(')')
  if (openParen < 0 || closeParen <= openParen) return []
  const body = sql.slice(openParen + 1, closeParen)

  const parts: string[] = []
  let start = 0
  let parenDepth = 0
  let quote: string | null = null

  for (let i = 0; i < body.length; i++) {
    const ch = body[i]
    if (quote) {
      if ((quote === '[' && ch === ']') || (quote !== '[' && ch === quote)) {
        if (quote !== '[' && body[i + 1] === quote) i++
        else quote = null
      }
    } else if (ch === '"' || ch === "'" || ch === '`' || ch === '[') {
      quote = ch
    } else if (ch === '(') {
      parenDepth++
    } else if (ch === ')') {
      parenDepth = Math.max(0, parenDepth - 1)
    } else if (ch === ',' && parenDepth === 0) {
      parts.push(body.slice(start, i).trim())
      start = i + 1
    }
  }
  const last = body.slice(start).trim()
  if (last) parts.push(last)

  const columns: ColumnDef[] = []
  for (const rawPart of parts) {
    const part = rawPart.replace(/--[^\n]*/g, '').replace(/\/\*[\s\S]*?\*\//g, '').trim()
    if (!part) continue
    if (/^(?:PRIMARY\s+KEY|UNIQUE|CHECK|FOREIGN\s+KEY|CONSTRAINT)\b/i.test(part)) continue

    let name = ''
    const quoted = part.match(/^(?:"([^"]+)"|`([^`]+)`|\[([^\]]+)\]|'([^']+)'|([A-Za-z_][A-Za-z0-9_$]*))/)
    if (quoted) {
      name = quoted[1] ?? quoted[2] ?? quoted[3] ?? quoted[4] ?? quoted[5] ?? ''
    }
    if (!name) continue
    const isIntegerPrimaryKey = /\bINTEGER\s+PRIMARY\s+KEY\b/i.test(part)
    columns.push({ name: name.toUpperCase(), isIntegerPrimaryKey })
  }
  return columns
}

function bytesToLatin1(bytes: Uint8Array): string {
  let out = ''
  const chunk = 8192
  for (let i = 0; i < bytes.length; i += chunk) {
    out += String.fromCharCode(...bytes.subarray(i, i + chunk))
  }
  return out
}

function toSortComparable(val: SqlValue, fallbackRowId: bigint): number {
  if (typeof val === 'number') return Number.isFinite(val) ? val : 0
  if (typeof val === 'bigint') return Number(val)
  if (typeof val === 'string') {
    const parsed = Number(val)
    return Number.isFinite(parsed) ? parsed : 0
  }
  return Number(fallbackRowId)
}

export function parseStickyNotesDb(buffer: ArrayBuffer | Uint8Array): StickyNoteEntry[] {
  const bytes = buffer instanceof Uint8Array ? buffer : new Uint8Array(buffer)
  if (bytes.byteLength < 100 || bytes.byteLength > STICKY_NOTES_MAX_DB_BYTES) {
    throw new StickyNotesReadError('Invalid SQLite file size')
  }
  const magic = new TextDecoder('ascii').decode(bytes.subarray(0, 16))
  if (magic !== SQLITE_MAGIC) {
    throw new StickyNotesReadError('Invalid SQLite header')
  }
  if (bytes[18] === 2 || bytes[19] === 2) {
    throw new StickyNotesWalError()
  }

  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength)
  let pageSize = view.getUint16(16, false)
  if (pageSize === 1) pageSize = 65536
  if (pageSize < 512 || pageSize > 65536 || (pageSize & (pageSize - 1)) !== 0) {
    throw new StickyNotesReadError('Invalid SQLite page size')
  }
  const reservedSpace = bytes[20]
  const usableSize = pageSize - reservedSpace
  if (usableSize < 480) {
    throw new StickyNotesReadError('Invalid SQLite usable page size')
  }
  const encoding = view.getUint32(56, false)

  const schemaRows = readTableRows(bytes, view, pageSize, usableSize, encoding, 1)
  const notesTable = schemaRows.find(row =>
    String(row.values[0] ?? '').toLowerCase() === 'table' &&
    String(row.values[1] ?? '').toUpperCase() === 'NOTES',
  )
  if (!notesTable) {
    throw new StickyNotesReadError('NOTES table not found')
  }
  const notesRootPage = Number(notesTable.values[3])
  const createSql = String(notesTable.values[4] ?? '')
  const columns = parseCreateTableColumns(createSql)
  const colIndex = (name: string) => columns.findIndex(c => c.name === name.toUpperCase())

  const titleIdx = colIndex('TITLE')
  const textIdx = colIndex('TEXT')
  const deletedIdx = colIndex('DELETED')
  const updatedIdx = colIndex('UPDATED')
  const idIdx = colIndex('ID')
  const dataIdx = colIndex('DATA')

  const rawRows = readTableRows(bytes, view, pageSize, usableSize, encoding, notesRootPage)

  const getValue = (row: SqlRow, idx: number): SqlValue => {
    if (idx < 0) return null
    const val = row.values[idx] ?? null
    if (val === null && columns[idx]?.isIntegerPrimaryKey) return row.rowId
    return val
  }

  const activeRows = rawRows.filter(row => {
    if (deletedIdx < 0) return true
    const delVal = getValue(row, deletedIdx)
    return delVal === null || Number(delVal) === 0
  })

  activeRows.sort((a, b) => {
    if (updatedIdx >= 0) {
      const uDiff = toSortComparable(getValue(b, updatedIdx), b.rowId) - toSortComparable(getValue(a, updatedIdx), a.rowId)
      if (uDiff !== 0) return uDiff
    }
    if (idIdx >= 0) {
      const iDiff = toSortComparable(getValue(b, idIdx), b.rowId) - toSortComparable(getValue(a, idIdx), a.rowId)
      if (iDiff !== 0) return iDiff
    }
    return Number(b.rowId - a.rowId)
  })

  let remainingImageBytes = MAX_IMAGE_BYTES_PER_OPEN
  return activeRows.map(row => {
    const title = String(titleIdx >= 0 ? (getValue(row, titleIdx) ?? '') : '')
    const text = String(textIdx >= 0 ? (getValue(row, textIdx) ?? '') : '')
    let images: StickyNoteImage[] = []
    if (dataIdx >= 0 && remainingImageBytes > 0) {
      const rawData = getValue(row, dataIdx)
      if (rawData instanceof Uint8Array && rawData.byteLength > 0 && rawData.byteLength <= MAX_RTF_BYTES) {
        for (const img of readStickyNotesRtfImages(bytesToLatin1(rawData))) {
          remainingImageBytes -= img.bytes.byteLength
          if (remainingImageBytes < 0) break
          images.push(img)
        }
      } else if (typeof rawData === 'string' && rawData.length > 0 && rawData.length <= MAX_RTF_BYTES) {
        for (const img of readStickyNotesRtfImages(rawData)) {
          remainingImageBytes -= img.bytes.byteLength
          if (remainingImageBytes < 0) break
          images.push(img)
        }
      }
    }
    return { rowId: row.rowId.toString(), title, text, images }
  })
}
