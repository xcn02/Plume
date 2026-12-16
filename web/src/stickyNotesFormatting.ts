type Style = {
  bold?: boolean; italic?: boolean; underline?: boolean; strike?: boolean
  color?: number; highlight?: number; size?: number
}
type Group = { ignored: boolean; unicodeFallback: number; style: Style }

const destinations = new Set(['fonttbl', 'colortbl', 'stylesheet', 'info', 'generator', 'pict', 'object',
  'filetbl', 'listtable', 'listoverridetable', 'themedata', 'datastore', 'fldinst'])
const symbols: Record<string, string> = {
  par: '\n', line: '\n', tab: '\t', cell: '\t', row: '\n', emdash: '—', endash: '–',
  bullet: '•', lquote: '‘', rquote: '’', ldblquote: '“', rdblquote: '”',
}
function escape(text: string) {
  return text.replace(/[&<>"']/g, char => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[char]!)
}

export function formatStickyRtf(rtf: string): { html: string; text: string } | undefined {
  if (!rtf.startsWith('{\\rtf')) return
  const colors = rtf.match(/\{\\colortbl\b([^{}]*)\}/)?.[1].split(';').map(entry => {
    const channels = ['red', 'green', 'blue'].map(name => Number(entry.match(new RegExp(`\\\\${name}(\\d+)`))?.[1]))
    return channels.every(v => Number.isInteger(v) && v >= 0 && v <= 255)
      ? '#' + channels.map(v => v.toString(16).padStart(2, '0')).join('') : undefined
  }) ?? []
  const codePage = rtf.match(/\\ansicpg(\d+)/)?.[1] ?? '1252'
  let decoder: TextDecoder
  try { decoder = new TextDecoder(`windows-${codePage}`) } catch { decoder = new TextDecoder('windows-1252') }
  const groups: Group[] = [{ ignored: false, unicodeFallback: 1, style: {} }]
  const chunks: { text: string; style: Style }[] = []
  let fallback = 0
  let textLength = 0
  function append(text: string, style: Style, skipFallback = true) {
    if (skipFallback && fallback) {
      const remaining = Math.min(fallback, text.length)
      fallback -= remaining
      text = text.slice(remaining)
    }
    if (!text) return
    const previous = chunks.at(-1)
    if (previous?.style === style) previous.text += text
    else chunks.push({ text, style })
    textLength += text.length
  }

  const token = /\\([a-z]+)(-?\d+)? ?|\\'([\da-fA-F]{2})|\\([^\r\n])|([{}])|[^\\{}]+/gy
  while (token.lastIndex < rtf.length) {
    const match = token.exec(rtf)
    if (!match || textLength > 1_000_000 || chunks.length > 50_000 || groups.length > 512) return
    const state = groups.at(-1)!
    const [raw, word, parameter, hex, symbol, brace] = match
    const value = Number(parameter)
    if (brace === '{') { groups.push({ ...state }); continue }
    if (brace === '}') {
      if (groups.length === 1) return
      groups.pop()
      continue
    }
    if (word === 'bin' && value >= 0) { token.lastIndex += value; continue }
    if (symbol === '*' || (word && destinations.has(word))) { state.ignored = true; continue }
    if (state.ignored) continue
    if (hex) { append(decoder.decode(Uint8Array.of(Number.parseInt(hex, 16))), state.style); continue }
    if (symbol) {
      const plain = ({ '~': '\u00a0', '_': '‑', '-': '\u00ad', '\\': '\\', '{': '{', '}': '}' } as Record<string, string>)[symbol]
      if (plain) append(plain, state.style)
      continue
    }
    if (!word) { append(raw.replace(/[\r\n]/g, ''), state.style); continue }
    if (word === 'uc') { state.unicodeFallback = Math.max(0, Math.min(8, value)); continue }
    if (word === 'u' && Number.isFinite(value)) {
      append(String.fromCharCode(value & 0xffff), state.style, false)
      fallback = state.unicodeFallback
      continue
    }
    if (Object.hasOwn(symbols, word)) { append(symbols[word], state.style); continue }
    switch (word) {
      case 'plain': state.style = {}; break
      case 'b': state.style = { ...state.style, bold: value !== 0 }; break
      case 'i': state.style = { ...state.style, italic: value !== 0 }; break
      case 'ul': state.style = { ...state.style, underline: value !== 0 }; break
      case 'ulnone': state.style = { ...state.style, underline: false }; break
      case 'strike': state.style = { ...state.style, strike: value !== 0 }; break
      case 'cf': state.style = { ...state.style, color: value }; break
      case 'highlight':
      case 'chcbpat':
      case 'cb': state.style = { ...state.style, highlight: value }; break
      case 'fs': if (value >= 15 && value <= 54) state.style = { ...state.style, size: Math.round(value * 2 / 3) }; break
    }
  }
  if (groups.length !== 1 || !chunks.length) return
  return {
    text: chunks.map(part => part.text).join(''),
    html: chunks.map(({ text, style }) => {
      let html = escape(text).replace(/\n/g, '<br>')
      if (style.bold) html = `<strong>${html}</strong>`
      if (style.italic) html = `<em>${html}</em>`
      if (style.underline) html = `<u>${html}</u>`
      if (style.strike) html = `<s>${html}</s>`
      const css = [
        colors[style.color ?? 0] && `color:${colors[style.color ?? 0]}`,
        colors[style.highlight ?? 0] && `background-color:${colors[style.highlight ?? 0]}`,
        style.size && `font-size:${style.size}px`,
      ].filter(Boolean).join(';')
      return css ? `<span style="${css}">${html}</span>` : html
    }).join(''),
  }
}
