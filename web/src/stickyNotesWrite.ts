import initSqlJs from 'sql.js'
import wasmUrl from 'sql.js/dist/sql-wasm-browser.wasm?url'
import { parseStickyNotesDb } from './stickyNotes'
import { formatStickyRtf } from './stickyNotesFormatting'

let sqlite: ReturnType<typeof initSqlJs> | undefined
const encodeRtf = (text: string) => text.split('').map(char => {
  if (char === '\n') return '\\par\n'
  if (char === '\t') return '\\tab '
  if ('\\{}'.includes(char)) return '\\' + char
  const code = char.charCodeAt(0)
  return code < 128 ? char : `\\u${code > 32767 ? code - 65536 : code}?`
}).join('')

/** Edits a uniquely identifiable literal RTF run and preserves surrounding formatting and pict groups. */
function patchRtf(data: Uint8Array | null, before: string, after: string) {
  if (!data?.length) return new TextEncoder().encode(`{\\rtf1\\ansi\\uc1 ${encodeRtf(after)}}`)
  const chunks: string[] = []
  for (let offset = 0; offset < data.length; offset += 8192) {
    chunks.push(String.fromCharCode(...data.subarray(offset, offset + 8192)))
  }
  const raw = chunks.join('')
  if (!raw.startsWith('{\\rtf')) throw new Error('Le format de cette note empêche une modification sûre du texte.')
  let start = 0
  while (start < before.length && start < after.length && before[start] === after[start]) start++
  let suffix = 0
  while (suffix < before.length - start && suffix < after.length - start &&
    before[before.length - 1 - suffix] === after[after.length - 1 - suffix]) suffix++
  const end = before.length - suffix
  // Limit anchors to the edited line. Never match control words, metadata or image payloads.
  const anchorStart = Math.max(before.lastIndexOf('\n', start - 1) + 1, start - 32)
  const nextLine = before.indexOf('\n', end)
  const anchorEnd = Math.min(nextLine === -1 ? before.length : nextLine, end + 32)
  const anchor = before.slice(anchorStart, anchorEnd)
  const bodyStart = raw.indexOf('\\pard')
  const literalRuns = /\\u(-?\d+) ?\?|\\'([\da-fA-F]{2})|\\([\\{}])|\\[a-z]+-?\d* ?|\\[^a-z]|[{}]|[^\\{}]+/g
  const candidates: { start: number; end: number }[] = []
  const ignored = [false]
  const ignoredGroups = /^\{\\(?:\*|pict\b|fonttbl\b|colortbl\b|stylesheet\b|info\b)/
  const ansi = new TextDecoder('windows-1252')
  let run = ''
  let offsets: number[] = []
  let runEnd = 0
  function matchRun() {
    if (anchor) for (let match = run.indexOf(anchor); match !== -1; match = run.indexOf(anchor, match + 1)) {
      const first = match + start - anchorStart
      const last = first + end - start
      candidates.push({ start: offsets[first] ?? runEnd, end: offsets[last] ?? runEnd })
    }
    run = ''
    offsets = []
  }
  for (const token of raw.matchAll(literalRuns)) {
    const value = token[0]
    const offset = token.index
    if (value === '{') {
      matchRun()
      ignored.push(ignored.at(-1)! || ignoredGroups.test(raw.slice(offset, offset + 32)))
    } else if (value === '}') {
      matchRun()
      ignored.pop()
    } else if (!ignored.at(-1) && offset > bodyStart) {
      const escaped = token[1] !== undefined ? String.fromCharCode(Number(token[1]) & 0xffff)
        : token[2] ? ansi.decode(Uint8Array.of(Number.parseInt(token[2], 16))) : token[3]
      if (escaped) {
        run += escaped
        offsets.push(offset)
        runEnd = offset + value.length
      } else if (value.startsWith('\\')) {
        matchRun()
      } else {
        for (let i = 0; i < value.length; i++) {
          if (value[i] === '\r' || value[i] === '\n') continue
          run += value[i]
          offsets.push(offset + i)
        }
        runEnd = offset + value.length
      }
    }
  }
  matchRun()
  if (candidates.length !== 1) {
    if (!before && !/\\(?:pict|object)\b/.test(raw)) {
      return new TextEncoder().encode(`{\\rtf1\\ansi\\uc1 ${encodeRtf(after)}}`)
    }
    throw new Error('Cette modification traverse la mise en forme. Modifie un passage à la fois ou utilise Simple Sticky Notes.')
  }
  const cut = candidates[0]
  return Uint8Array.from(raw.slice(0, cut.start) + encodeRtf(after.slice(start, after.length - suffix)) +
    raw.slice(cut.end), char => char.charCodeAt(0))
}

function patchStickyBody(data: Uint8Array | null, before: string, after: string) {
  const previous = before.replaceAll('\r\n', '\n')
  const next = after.replaceAll('\r\n', '\n')
  const lines = previous.split('\n')
  const desired = next.split('\n')
  let updated = data
  if (lines.length === desired.length && lines.length > 1) {
    for (let i = 0; i < lines.length; i++) {
      if (lines[i] === desired[i]) continue
      const oldText = lines.join('\n')
      lines[i] = desired[i]
      updated = patchRtf(updated, oldText, lines.join('\n'))
    }
  } else {
    updated = patchRtf(data, previous, next)
  }
  if (!updated) return patchRtf(null, '', next)
  if (data?.length) {
    const latin1 = (bytes: Uint8Array) => Array.from({ length: Math.ceil(bytes.length / 8192) }, (_, index) =>
      String.fromCharCode(...bytes.subarray(index * 8192, (index + 1) * 8192))).join('')
    const original = formatStickyRtf(latin1(data))?.text.trimEnd()
    const result = formatStickyRtf(latin1(updated))?.text.trimEnd()
    if (original === previous.trimEnd() && result !== next.trimEnd()) {
      throw new Error('Impossible de vérifier le texte produit sans altérer la mise en forme.')
    }
  }
  return updated
}

export async function writeStickyNote(
  bytes: ArrayBuffer, rowId: string, title: string, text: string,
): Promise<Uint8Array<ArrayBuffer>> {
  const notes = parseStickyNotesDb(bytes)
  const original = notes.find(note => note.rowId === rowId)
  if (!original) throw new Error('Cette note n’est plus disponible.')
  const SQL = await (sqlite ??= initSqlJs({ locateFile: () => wasmUrl }))
  const db = new SQL.Database(new Uint8Array(bytes))
  try {
    const row = db.exec('SELECT DATA FROM NOTES WHERE rowid = CAST(? AS INTEGER) AND COALESCE(DELETED, 0) = 0', [rowId])[0]?.values[0]
    if (!row) throw new Error('Cette note n’est plus disponible.')
    const now = Date.now() / 86400000 + 25569
    if (text === original.text) {
      db.run('UPDATE NOTES SET TITLE = ?, UPDATED = ? WHERE rowid = CAST(? AS INTEGER)', [title, now, rowId])
    } else {
      if (row[0] !== null && !(row[0] instanceof Uint8Array)) throw new Error('Le format de cette note empêche une modification sûre du texte.')
      const rtf = patchStickyBody(row[0], original.text, text)
      db.run('UPDATE NOTES SET TITLE = ?, TEXT = ?, DATA = ?, UPDATED = ? WHERE rowid = CAST(? AS INTEGER)',
        [title, text, rtf, now, rowId])
    }
    if (db.getRowsModified() !== 1) throw new Error('Cette note n’est plus disponible.')
    if (db.exec('PRAGMA quick_check')[0]?.values[0]?.[0] !== 'ok') {
      throw new Error('Le contrôle d’intégrité SQLite a échoué.')
    }
    return new Uint8Array(db.export())
  } finally { db.close() }
}
