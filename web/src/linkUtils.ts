export interface DetectedWebLink {
  label: string
  href: string
  start: number
  end: number
}

const RAW_URL_RE = /https?:\/\/[^\s<>()[\]"']+/gi
const TRAILING_PLAIN_RE = /[.,;:!?]+$/
const TRAILING_HTML_RE = /(?:&gt;|&lt;|&quot;|&#39;|[.,;:!?])+$/

export function escapeLinkHtml(text: string): string {
  return text.replace(/[&<>"']/g, char => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[char]!)
}

const BARE_DOMAIN_RE = /^[a-zA-Z0-9-]+(\.[a-zA-Z0-9-]+)+([/:?#].*)?$/

export function normalizeWebUrl(raw: string): string | null {
  const trimmed = raw.trim().replace(/^<+|>+$/g, '')
  if (!trimmed) return null
  if (/^plume:\/\/note\/[a-zA-Z0-9_-]+(?:#[a-zA-Z0-9_-]+)?$/i.test(trimmed)) return trimmed
  if (/^(?:https?:|mailto:)\/\//i.test(trimmed) || /^mailto:/i.test(trimmed)) return trimmed
  if (/^www\./i.test(trimmed)) return `https://${trimmed}`
  return null
}

export function normalizeUserLinkInput(raw: string): string | null {
  const base = normalizeWebUrl(raw)
  if (base) return base
  const trimmed = raw.trim().replace(/^<+|>+$/g, '')
  if (!trimmed || /\s/.test(trimmed)) return null
  if (/^tel:/i.test(trimmed)) return trimmed
  return BARE_DOMAIN_RE.test(trimmed) ? `https://${trimmed}` : null
}

export function findRawUrls(text: string): DetectedWebLink[] {
  if (!text) return []
  const results: DetectedWebLink[] = []
  RAW_URL_RE.lastIndex = 0
  for (const match of text.matchAll(RAW_URL_RE)) {
    const start = match.index ?? 0
    let candidate = match[0].replace(TRAILING_PLAIN_RE, '')
    if (candidate.length <= 8) continue
    results.push({ label: candidate, href: candidate, start, end: start + candidate.length })
  }
  return results
}

export function hasRawUrl(text: string): boolean {
  return findRawUrls(text).length > 0
}

export function linkifyPlainTextToHtml(text: string): string {
  const urls = findRawUrls(text)
  if (!urls.length) return escapeLinkHtml(text).replaceAll('\n', '<br>')
  let out = ''
  let cursor = 0
  for (const link of urls) {
    if (link.start > cursor) {
      out += escapeLinkHtml(text.slice(cursor, link.start)).replaceAll('\n', '<br>')
    }
    const safe = escapeLinkHtml(link.href)
    out += `<a href="${safe}" target="_blank" rel="noopener noreferrer">${safe}</a>`
    cursor = link.end
  }
  if (cursor < text.length) {
    out += escapeLinkHtml(text.slice(cursor)).replaceAll('\n', '<br>')
  }
  return out
}

function linkifyEncodedTextSlice(slice: string): string {
  if (!slice || !/https?:\/\//i.test(slice)) return slice
  let out = ''
  let cursor = 0
  RAW_URL_RE.lastIndex = 0
  for (const match of slice.matchAll(RAW_URL_RE)) {
    const start = match.index ?? 0
    const cleaned = match[0].replace(TRAILING_HTML_RE, '')
    if (cleaned.length <= 8) continue
    if (start > cursor) out += slice.slice(cursor, start)
    const decodedHref = cleaned.replaceAll('&amp;', '&')
    out += `<a href="${escapeLinkHtml(decodedHref)}" target="_blank" rel="noopener noreferrer">${cleaned}</a>`
    cursor = start + cleaned.length
  }
  if (cursor === 0) return slice
  return out + slice.slice(cursor)
}

export function linkifyHtmlTextNodes(html: string): string {
  if (!html || !/https?:\/\//i.test(html)) return html
  const tagRe = /<\/?([a-zA-Z0-9-]+)([^>]*)>/g
  let out = ''
  let cursor = 0
  let aDepth = 0
  let codeDepth = 0
  let preDepth = 0
  let textareaDepth = 0
  const spanIsPlumeImage: boolean[] = []
  let plumeImageDepth = 0

  for (const match of html.matchAll(tagRe)) {
    const index = match.index ?? 0
    const fullTag = match[0]
    const tagName = match[1].toLowerCase()
    const attrs = match[2] ?? ''
    const isClosing = fullTag.startsWith('</')
    const isSelfClosing = /\/\s*>$/.test(fullTag)

    if (index > cursor) {
      const textSlice = html.slice(cursor, index)
      const insideSkip = aDepth > 0 || codeDepth > 0 || preDepth > 0 || textareaDepth > 0 || plumeImageDepth > 0
      out += insideSkip ? textSlice : linkifyEncodedTextSlice(textSlice)
    }

    out += fullTag
    cursor = index + fullTag.length

    if (!isSelfClosing) {
      if (tagName === 'a') aDepth = Math.max(0, aDepth + (isClosing ? -1 : 1))
      else if (tagName === 'code') codeDepth = Math.max(0, codeDepth + (isClosing ? -1 : 1))
      else if (tagName === 'pre') preDepth = Math.max(0, preDepth + (isClosing ? -1 : 1))
      else if (tagName === 'textarea') textareaDepth = Math.max(0, textareaDepth + (isClosing ? -1 : 1))
      else if (tagName === 'span') {
        if (isClosing) {
          if (spanIsPlumeImage.pop()) plumeImageDepth = Math.max(0, plumeImageDepth - 1)
        } else {
          const isImgSpan = /\bdata-plume-image\b/i.test(attrs)
          spanIsPlumeImage.push(isImgSpan)
          if (isImgSpan) plumeImageDepth += 1
        }
      }
    }
  }

  if (cursor < html.length) {
    const tail = html.slice(cursor)
    const insideSkip = aDepth > 0 || codeDepth > 0 || preDepth > 0 || textareaDepth > 0 || plumeImageDepth > 0
    out += insideSkip ? tail : linkifyEncodedTextSlice(tail)
  }

  return out
}

export function findMarkdownOrRawLinkAt(
  text: string,
  offset: number,
  includeMarkdown: boolean,
): DetectedWebLink | null {
  if (!text) return null
  const safeOffset = Math.max(0, Math.min(text.length, offset))
  const found: DetectedWebLink[] = []

  if (includeMarkdown) {
    const mdRe = /(!?)\[([^\]\n]+)\]\(([^)\n]+)\)/g
    for (const match of text.matchAll(mdRe)) {
      if (match[1] === '!') continue
      const href = normalizeWebUrl(match[3])
      if (!href) continue
      const start = match.index ?? 0
      found.push({
        label: match[2],
        href,
        start,
        end: start + match[0].length,
      })
    }
  }

  for (const raw of findRawUrls(text)) {
    const overlaps = found.some(item => raw.start < item.end && raw.end > item.start)
    if (!overlaps) found.push(raw)
  }

  return found.find(item => safeOffset >= item.start && safeOffset <= item.end) ?? null
}

export function findBareDomainTokenAt(text: string, offset: number): DetectedWebLink | null {
  if (!text) return null
  const safe = Math.max(0, Math.min(text.length, offset))
  const boundaryRe = /[\s<>()[\]"']/
  let start = safe
  while (start > 0 && !boundaryRe.test(text[start - 1])) start--
  let end = safe
  while (end < text.length && !boundaryRe.test(text[end])) end++
  while (end > start && TRAILING_PLAIN_RE.test(text[end - 1])) end--
  if (end <= start) return null
  const token = text.slice(start, end)
  const href = normalizeUserLinkInput(token)
  if (!href) return null
  return { label: token, href, start, end }
}
