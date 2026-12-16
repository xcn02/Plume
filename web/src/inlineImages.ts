import { escapeHtml, htmlToMarkdown, htmlToText, markdownHtml, sanitize } from './notes'
import { imageMarker, imageSegments } from './images'

export interface SimpleSegment {
  filename?: string
  html: string
  text: string
}

/** Inert markup stored in HTML. Only trusted, local object URLs are hydrated. */
export function richImageMarker(filename: string) {
  const element = document.createElement('span')
  element.dataset.plumeImage = filename
  element.textContent = imageMarker(filename)
  return element
}

export function richImageMarkerHtml(filename: string): string {
  const safe = filename.replace(/[^a-zA-Z0-9._-]/g, '')
  return `<span data-plume-image="${safe}">${imageMarker(safe)}</span>`
}

export function hydrateRichImages(surface: ParentNode, urls: Record<string, string>, widths: Record<string, number> = {}) {
  const filenames = new Set(Object.keys(urls))
  const walker = document.createTreeWalker(surface, NodeFilter.SHOW_TEXT)
  const nodes: Text[] = []
  for (let node = walker.nextNode(); node; node = walker.nextNode()) {
    if (!node.parentElement?.closest('[data-plume-image],pre,code')) nodes.push(node as Text)
  }
  for (const node of nodes) {
    const segments = imageSegments(node.data, filenames)
    if (segments.length === 1) continue
    const fragment = document.createDocumentFragment()
    for (const segment of segments) {
      if (!segment.filename) fragment.append(segment.text)
      else fragment.append(richImageMarker(segment.filename), segment.text.endsWith('\n') ? '\n' : '')
    }
    node.replaceWith(fragment)
  }
  for (const marker of surface.querySelectorAll<HTMLElement>('[data-plume-image]')) {
    const filename = marker.dataset.plumeImage ?? ''
    if (!Object.hasOwn(urls, filename)) continue
    const url = urls[filename]
    marker.style.width = `${widths[filename] ?? 92}%`
    if (marker.querySelector('img')?.src === url) continue
    marker.contentEditable = 'false'
    marker.classList.add('plume-inline-media')
    const label = document.createElement('span')
    label.textContent = imageMarker(filename)
    const image = document.createElement('img')
    image.alt = ''
    image.src = url
    image.className = 'inline-note-image'
    marker.replaceChildren(label, image)
  }
}

export function plainRichHtml(surface: HTMLElement) {
  const copy = surface.cloneNode(true) as HTMLElement
  for (const marker of copy.querySelectorAll<HTMLElement>('[data-plume-image]')) {
    const filename = marker.dataset.plumeImage ?? ''
    const label = richImageMarker(filename)
    marker.replaceWith(label)
  }
  return copy.innerHTML
}

const VOID_TAGS = new Set(['br', 'hr', 'img', 'input', 'wbr', 'meta', 'link', 'source'])

function balanceSplitTags(htmlChunk: string): { prefixForNext: string; closedChunk: string } {
  const stack: { tag: string; open: string }[] = []
  const tagRegex = /<(\/?)([a-zA-Z][a-zA-Z0-9-]*)([^>]*)>/g
  for (const match of htmlChunk.matchAll(tagRegex)) {
    const closing = match[1] === '/'
    const tag = match[2].toLowerCase()
    const raw = match[0]
    if (VOID_TAGS.has(tag) || raw.endsWith('/>')) continue
    if (!closing) {
      stack.push({ tag, open: raw })
    } else {
      for (let i = stack.length - 1; i >= 0; i--) {
        if (stack[i].tag === tag) {
          stack.splice(i)
          break
        }
      }
    }
  }
  const closings = [...stack].reverse().map(item => `</${item.tag}>`).join('')
  const openings = stack.map(item => item.open).join('')
  return { closedChunk: htmlChunk + closings, prefixForNext: openings }
}

function stripOuterEmptyTagPairs(html: string): string {
  return html.replace(/<(span|strong|b|em|i|u|s|del|strike|mark|a)\b[^>]*>\s*<\/\1>/gi, '')
}

function plainTextFromHtmlString(html: string): string {
  if (!html) return ''
  if (typeof document !== 'undefined') return htmlToText(html)
  return html
    .replace(/<br\s*\/?>/gi, '\n')
    .replace(/<\/(p|div|li|h[1-6]|pre|blockquote)>/gi, '\n')
    .replace(/<[^>]+>/g, '')
    .replace(/&nbsp;/g, ' ')
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .trimEnd()
}

function normalizeTextSegment(rawHtml: string): SimpleSegment {
  const cleaned = stripOuterEmptyTagPairs(rawHtml).trim()
  return {
    html: cleaned,
    text: plainTextFromHtmlString(cleaned),
  }
}

function normalizeAlternating(raw: SimpleSegment[]): SimpleSegment[] {
  const out: SimpleSegment[] = []
  for (const seg of raw) {
    if (seg.filename) {
      if (out.length === 0 || out[out.length - 1].filename) {
        out.push({ html: '', text: '' })
      }
      out.push(seg)
    } else {
      const prev = out[out.length - 1]
      if (prev && !prev.filename) {
        const mergedHtml = [prev.html, seg.html].filter(Boolean).join('<br>')
        out[out.length - 1] = { html: mergedHtml, text: plainTextFromHtmlString(mergedHtml) }
      } else {
        out.push(seg)
      }
    }
  }
  if (out.length === 0 || out[out.length - 1].filename) {
    out.push({ html: '', text: '' })
  }
  return out
}

export function textToRichHtml(text: string): string {
  if (!text) return ''
  return escapeHtml(text).replaceAll('\n', '<br>')
}

/**
 * Splits a Simple note (`html` + `content`) into alternating editable rich-text segments
 * and inline image segments so Simple mode uses the same WordImageBlock UI as Markdown mode.
 */
export function simpleSegments(
  html: string | null,
  content: string,
  filenames: ReadonlySet<string>,
): SimpleSegment[] {
  if (html === null) {
    const segs = imageSegments(content, filenames)
    if (segs.length === 1 && !segs[0].filename) {
      return [{ html: textToRichHtml(content), text: content }]
    }
    const raw: SimpleSegment[] = []
    segs.forEach((seg, index) => {
      if (seg.filename) {
        raw.push({ filename: seg.filename, html: '', text: imageMarker(seg.filename) })
      } else {
        const nextIsImage = Boolean(segs[index + 1]?.filename)
        const trimmed = nextIsImage && seg.text.endsWith('\n') ? seg.text.slice(0, -1) : seg.text
        raw.push({ html: textToRichHtml(trimmed), text: trimmed })
      }
    })
    return normalizeAlternating(raw)
  }

  const markerRegex =
    /(?:<(?:p|div)[^>]*>\s*)?<span\b[^>]*\bdata-plume-image=["']([\w.-]+)["'][^>]*>(?:<span>[\s\S]*?<\/span>|[\s\S])*?<\/span>(?:\s*<br\s*\/?>)?(?:\s*<\/(?:p|div)>)?|!\[[^\]\n]*\]\(\.?plume-assets\/([\w.-]+)\)/gi

  const raw: SimpleSegment[] = []
  let cursor = 0
  let carryOpenPrefix = ''

  for (const match of html.matchAll(markerRegex)) {
    const name = match[1] || match[2]
    if (!name || !filenames.has(name)) continue
    const matchIndex = match.index ?? 0
    const beforeRaw = carryOpenPrefix + html.slice(cursor, matchIndex)
    const balanced = balanceSplitTags(beforeRaw)
    carryOpenPrefix = balanced.prefixForNext
    raw.push(normalizeTextSegment(balanced.closedChunk))
    raw.push({ filename: name, html: '', text: imageMarker(name) })
    cursor = matchIndex + match[0].length
  }

  raw.push(normalizeTextSegment(carryOpenPrefix + html.slice(cursor)))
  return normalizeAlternating(raw)
}

export function hasRichFormattingTags(segments: SimpleSegment[]): boolean {
  return segments.some(seg => !seg.filename && /<(?!\/?(?:div|br|p)(?:\s|>|\/))[a-z]/i.test(seg.html))
}

export function rebuildSimpleState(segments: SimpleSegment[]): { content: string; html: string | null } {
  const normalized = normalizeAlternating(segments)
  const contentParts: string[] = []
  const htmlParts: string[] = []

  normalized.forEach((seg, index) => {
    if (seg.filename) {
      contentParts.push(imageMarker(seg.filename))
      htmlParts.push(`<p>${richImageMarkerHtml(seg.filename)}</p>`)
    } else {
      const text = seg.text
      const hasPrevImage = Boolean(normalized[index - 1]?.filename)
      const hasNextImage = Boolean(normalized[index + 1]?.filename)
      if (text || (!hasPrevImage && !hasNextImage)) {
        contentParts.push(text)
      }
      if (seg.html) {
        htmlParts.push(seg.html)
      }
    }
  })

  const content = contentParts.join('\n')
  const useHtml = hasRichFormattingTags(normalized)
  return {
    content,
    html: useHtml ? sanitize(htmlParts.join('')) : null,
  }
}

export function simpleToMarkdown(html: string | null, content: string, filenames: ReadonlySet<string>): string {
  const segs = simpleSegments(html, content, filenames)
  if (html === null || (segs.length === 1 && !segs[0].filename)) {
    return html === null ? content : htmlToMarkdown(html)
  }
  const chunks: string[] = []
  for (const seg of segs) {
    if (seg.filename) {
      chunks.push(imageMarker(seg.filename))
    } else if (seg.html.trim()) {
      const md = htmlToMarkdown(seg.html)
        .replace(/^!\[[^\]\n]*\]\(\.?plume-assets\/([\w.-]+)\)\r?\n?/gm, (full, name: string) =>
          filenames.has(name) ? '' : full)
        .trim()
      if (md) chunks.push(md)
    }
  }
  return chunks.join('\n\n')
}

export function markdownToSimpleState(content: string, filenames: ReadonlySet<string>): { content: string; html: string | null } {
  const mdSegs = imageSegments(content, filenames)
  if (mdSegs.length === 1 && !mdSegs[0].filename) {
    const html = markdownHtml(content)
    return { content: htmlToText(html), html }
  }
  const simpleSegs: SimpleSegment[] = mdSegs.map(seg => {
    if (seg.filename) return { filename: seg.filename, html: '', text: imageMarker(seg.filename) }
    const trimmed = seg.text.trim()
    if (!trimmed) return { html: '', text: '' }
    const html = markdownHtml(trimmed)
    return { html, text: htmlToText(html) }
  })
  return rebuildSimpleState(simpleSegs)
}
