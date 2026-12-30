import { documentToMarkdown, type PlumeDocument } from './blockDocument'
import type { Note, NoteColor } from './notes'

export interface RtfImageInput {
  filename: string
  mimeType: 'image/png' | 'image/jpeg'
  bytes: Uint8Array
  width?: number
  height?: number
  displayWidthPercent?: number
}

const ACCENT_BY_COLOR: Record<NoteColor, string> = {
  PAPER: '#c14e22',
  SAGE: '#3e6b4f',
  TERRACOTTA: '#c14e22',
  HONEY: '#9e6b1e',
  SKY: '#3f6e8e',
  LAVENDER: '#725695',
  ROSE: '#9e4761',
  SLATE: '#535e68',
}

function parseRgb(raw: string): [number, number, number] | null {
  const value = raw.trim()
  const hex = value.match(/^#([0-9a-f]{3}|[0-9a-f]{6})$/i)
  if (hex) {
    const h = hex[1]
    if (h.length === 3) {
      return [
        Number.parseInt(h[0] + h[0], 16),
        Number.parseInt(h[1] + h[1], 16),
        Number.parseInt(h[2] + h[2], 16),
      ]
    }
    return [
      Number.parseInt(h.slice(0, 2), 16),
      Number.parseInt(h.slice(2, 4), 16),
      Number.parseInt(h.slice(4, 6), 16),
    ]
  }
  const rgb = value.match(/^rgba?\(\s*(\d{1,3})\s*,\s*(\d{1,3})\s*,\s*(\d{1,3})/i)
  if (rgb) {
    return [
      Math.min(255, Number(rgb[1])),
      Math.min(255, Number(rgb[2])),
      Math.min(255, Number(rgb[3])),
    ]
  }
  return null
}

function escapeRtf(text: string): string {
  let out = ''
  for (let i = 0; i < text.length; i++) {
    const ch = text[i]
    if (ch === '\r') continue
    if (ch === '\n') {
      out += '\\line '
      continue
    }
    if (ch === '\t') {
      out += '\\tab '
      continue
    }
    if (ch === '\\' || ch === '{' || ch === '}') {
      out += `\\${ch}`
      continue
    }
    const code = text.charCodeAt(i)
    if (code < 128) {
      out += ch
    } else {
      out += `\\u${code > 32767 ? code - 65536 : code}?`
    }
  }
  return out
}

function pictGroup(image: RtfImageInput): string {
  const blip = image.mimeType === 'image/png' ? '\\pngblip' : '\\jpegblip'
  const pxW = Math.max(1, Math.round(image.width || 600))
  const pxH = Math.max(1, Math.round(image.height || 400))
  const pct = Math.max(25, Math.min(100, Number(image.displayWidthPercent) || 92))
  const goalW = Math.round((8640 * pct) / 100)
  const goalH = Math.max(360, Math.round((goalW * pxH) / pxW))
  const lines: string[] = []
  let line = ''
  for (let i = 0; i < image.bytes.length; i++) {
    line += image.bytes[i].toString(16).padStart(2, '0')
    if (line.length >= 128) {
      lines.push(line)
      line = ''
    }
  }
  if (line) lines.push(line)
  return `{\\pict${blip}\\picw${pxW}\\pich${pxH}\\picwgoal${goalW}\\pichgoal${goalH}\n${lines.join('\n')}\n}`
}

function decodeHtmlEntities(raw: string): string {
  return raw
    .replace(/&nbsp;/gi, ' ')
    .replace(/&amp;/gi, '&')
    .replace(/&lt;/gi, '<')
    .replace(/&gt;/gi, '>')
    .replace(/&quot;/gi, '"')
    .replace(/&#39;|&apos;/gi, "'")
    .replace(/&#(\d+);/g, (_, num) => String.fromCodePoint(Number(num)))
    .replace(/&#x([0-9a-f]+);/gi, (_, hex) => String.fromCodePoint(Number.parseInt(hex, 16)))
}

export function noteToRtf(
  note: Pick<Note, 'title' | 'content' | 'html' | 'type' | 'color' | 'tags' | 'paperSize' | 'fontStyle'> & { document?: PlumeDocument },
  images: RtfImageInput[] = [],
): string {
  const accentHex = ACCENT_BY_COLOR[note.color] ?? '#c14e22'
  const colorEntries: [number, number, number][] = [
    [30, 29, 27],     // 1: ink
    parseRgb(accentHex) ?? [193, 78, 34], // 2: accent
    [95, 90, 82],     // 3: muted
    [255, 241, 118],  // 4: highlight yellow
    [236, 230, 220],  // 5: code background
  ]
  const colorKeyToIdx = new Map<string, number>()
  colorEntries.forEach((rgb, i) => colorKeyToIdx.set(rgb.join(','), i + 1))

  function registerColor(rawColor: string): number | undefined {
    const rgb = parseRgb(rawColor)
    if (!rgb) return undefined
    const key = rgb.join(',')
    const existing = colorKeyToIdx.get(key)
    if (existing) return existing
    colorEntries.push(rgb)
    const idx = colorEntries.length
    colorKeyToIdx.set(key, idx)
    return idx
  }

  const defaultFontIdx = note.fontStyle === 'SERIF' ? 1 : note.fontStyle === 'MONO' ? 2 : 0
  const basePx = Math.max(12, Math.min(28, note.paperSize ?? 16))
  const baseHalfPt = Math.round(basePx * 0.75 * 2)

  const imageMap = new Map<string, RtfImageInput>()
  for (const img of images) imageMap.set(img.filename, img)
  const placed = new Set<string>()
  const bodyBlocks: string[] = []

  const title = note.title.trim()
  if (title) {
    bodyBlocks.push(`{\\pard\\sa160\\sb40\\f1\\fs36\\b\\cf2 ${escapeRtf(title)}\\par}`)
  }
  if (note.tags.length > 0) {
    const tagsText = note.tags.map(t => `#${t}`).join(' ')
    bodyBlocks.push(`{\\pard\\sa140\\f${defaultFontIdx}\\fs${Math.max(18, baseHalfPt - 4)}\\i\\cf3 ${escapeRtf(tagsText)}\\par}`)
  }
  if (title || note.tags.length > 0) {
    bodyBlocks.push('{\\pard\\brdrb\\brdrs\\brdrw10\\brsp40\\sa160\\par}')
  }

  const formatInlineMarkdown = (raw: string): string => {
    const pattern = /`([^`]+)`|\*\*([^*\n]+)\*\*|\*([^*\n]+)\*|~~([^~\n]+)~~|==([^=\n]+)==|<u>([\s\S]*?)<\/u>|<mark\b[^>]*style=["']background-color:\s*([^;"']+)["'][^>]*>([\s\S]*?)<\/mark>|<span\b[^>]*style=["']color:\s*([^;"']+)["'][^>]*>([\s\S]*?)<\/span>|\[([^\]]+)\]\((?:<([^>]+)>|([^)\s]+))\)/gi
    let out = ''
    let cursor = 0
    for (const match of raw.matchAll(pattern)) {
      const idx = match.index ?? 0
      if (idx > cursor) out += escapeRtf(raw.slice(cursor, idx))
      if (match[1] !== undefined) {
        out += `{\\f2\\highlight5 ${escapeRtf(match[1])}}`
      } else if (match[2] !== undefined) {
        out += `{\\b ${formatInlineMarkdown(match[2])}}`
      } else if (match[3] !== undefined) {
        out += `{\\i ${formatInlineMarkdown(match[3])}}`
      } else if (match[4] !== undefined) {
        out += `{\\strike ${formatInlineMarkdown(match[4])}}`
      } else if (match[5] !== undefined) {
        out += `{\\highlight4 ${formatInlineMarkdown(match[5])}}`
      } else if (match[6] !== undefined) {
        out += `{\\ul ${formatInlineMarkdown(match[6])}}`
      } else if (match[7] !== undefined && match[8] !== undefined) {
        const hi = registerColor(match[7]) ?? 4
        out += `{\\highlight${hi} ${formatInlineMarkdown(match[8])}}`
      } else if (match[9] !== undefined && match[10] !== undefined) {
        const cf = registerColor(match[9]) ?? 1
        out += `{\\cf${cf} ${formatInlineMarkdown(match[10])}}`
      } else if (match[11] !== undefined) {
        const href = match[12] ?? match[13] ?? ''
        const label = match[11]
        const display = label === href ? label : `${label} (${href})`
        out += `{\\cf2\\ul ${escapeRtf(display)}}`
      }
      cursor = idx + match[0].length
    }
    if (cursor < raw.length) out += escapeRtf(raw.slice(cursor))
    return out
  }

  const emitImageParagraph = (filename: string): string | null => {
    const img = imageMap.get(filename)
    if (!img) return null
    placed.add(filename)
    return `{\\pard\\sa140\\sb60 ${pictGroup(img)}\\par}`
  }

  const markdownSource = note.document ? documentToMarkdown(note.document) : note.type === 'MARKDOWN' ? note.content : null
  if (markdownSource !== null) {
    const lines = markdownSource.replaceAll('\r\n', '\n').split('\n')
    let inCode = false
    for (const rawLine of lines) {
      const trimmed = rawLine.trim()
      if (trimmed.startsWith('```')) {
        inCode = !inCode
        continue
      }
      if (inCode) {
        bodyBlocks.push(`{\\pard\\li240\\sa40\\f2\\fs${Math.max(18, baseHalfPt - 2)}\\highlight5 ${escapeRtf(rawLine)}\\par}`)
        continue
      }
      const imgMatch = trimmed.match(/^!\[[^\]\n]*\]\(\.?plume-assets\/([\w.-]+)\)(?:<!--plume-draw:[\w.-]*-->)?$/)
      if (imgMatch) {
        const imgPara = emitImageParagraph(imgMatch[1])
        if (imgPara) {
          bodyBlocks.push(imgPara)
          continue
        }
      }
      const audMatch = trimmed.match(/^\[🎵\s*([^\]]*)\]\(\.?plume-assets\/([\w.-]+)\)$/)
      if (audMatch) {
        bodyBlocks.push(`{\\pard\\li240\\sa100\\f${defaultFontIdx}\\fs${baseHalfPt}\\cf2 \\b 🎵 ${escapeRtf(audMatch[1] || audMatch[2])}\\par}`)
        continue
      }
      if (trimmed.startsWith('### ')) {
        bodyBlocks.push(`{\\pard\\sb140\\sa80\\f${defaultFontIdx}\\fs${baseHalfPt + 4}\\b\\cf2 ${formatInlineMarkdown(trimmed.slice(4))}\\par}`)
      } else if (trimmed.startsWith('## ')) {
        bodyBlocks.push(`{\\pard\\sb160\\sa100\\f1\\fs${baseHalfPt + 8}\\b\\cf2 ${formatInlineMarkdown(trimmed.slice(3))}\\par}`)
      } else if (trimmed.startsWith('# ')) {
        bodyBlocks.push(`{\\pard\\sb200\\sa120\\f1\\fs${baseHalfPt + 12}\\b\\cf2 ${formatInlineMarkdown(trimmed.slice(2))}\\par}`)
      } else if (trimmed === '---' || trimmed === '***') {
        bodyBlocks.push('{\\pard\\brdrb\\brdrs\\brdrw10\\brsp20\\sa140\\par}')
      } else if (trimmed.startsWith('> ')) {
        bodyBlocks.push(`{\\pard\\li360\\sa100\\i\\cf3 ${formatInlineMarkdown(trimmed.slice(2))}\\par}`)
      } else if (/^-\s+\[ \]\s+/.test(trimmed)) {
        bodyBlocks.push(`{\\pard\\li360\\fi-220\\sa60 \\u9744?\\tab ${formatInlineMarkdown(trimmed.replace(/^-\s+\[ \]\s+/, ''))}\\par}`)
      } else if (/^-\s+\[[xX]\]\s+/.test(trimmed)) {
        bodyBlocks.push(`{\\pard\\li360\\fi-220\\sa60 \\u9745?\\tab {\\strike\\cf3 ${formatInlineMarkdown(trimmed.replace(/^-\s+\[[xX]\]\s+/, ''))}}\\par}`)
      } else if (/^[-*+]\s+/.test(trimmed)) {
        bodyBlocks.push(`{\\pard\\li360\\fi-220\\sa60 \\u8226?\\tab ${formatInlineMarkdown(trimmed.replace(/^[-*+]\s+/, ''))}\\par}`)
      } else if (/^\d+\.\s+/.test(trimmed)) {
        const numMatch = trimmed.match(/^(\d+\.)\s+(.*)$/)!
        bodyBlocks.push(`{\\pard\\li360\\fi-260\\sa60 ${escapeRtf(numMatch[1])}\\tab ${formatInlineMarkdown(numMatch[2])}\\par}`)
      } else if (!trimmed) {
        bodyBlocks.push('{\\pard\\sa100\\par}')
      } else {
        bodyBlocks.push(`{\\pard\\sa100\\f${defaultFontIdx}\\fs${baseHalfPt}\\cf1 ${formatInlineMarkdown(rawLine)}\\par}`)
      }
    }
  } else if (note.html === null) {
    const lines = note.content.replaceAll('\r\n', '\n').split('\n')
    for (const rawLine of lines) {
      const trimmed = rawLine.trim()
      const imgMatch = trimmed.match(/^!\[[^\]\n]*\]\(\.?plume-assets\/([\w.-]+)\)$/)
      if (imgMatch) {
        const imgPara = emitImageParagraph(imgMatch[1])
        if (imgPara) {
          bodyBlocks.push(imgPara)
          continue
        }
      }
      if (!rawLine) {
        bodyBlocks.push('{\\pard\\sa100\\par}')
      } else {
        bodyBlocks.push(`{\\pard\\sa100\\f${defaultFontIdx}\\fs${baseHalfPt}\\cf1 ${escapeRtf(rawLine)}\\par}`)
      }
    }
  } else {
    type StyleFrame = {
      tag: string
      bold?: boolean
      italic?: boolean
      underline?: boolean
      strike?: boolean
      code?: boolean
      colorIdx?: number
      highlightIdx?: number
      halfPt?: number
      linkHref?: string
    }
    const stack: StyleFrame[] = []
    let currentLineRuns = ''
    let inPre = false
    let inBlockquote = false
    let listStack: { type: 'ul' | 'ol'; count: number }[] = []
    let headingLevel = 0

    const currentStylePrefix = () => {
      const bold = stack.some(f => f.bold) || headingLevel > 0
      const italic = stack.some(f => f.italic) || inBlockquote
      const underline = stack.some(f => f.underline) || stack.some(f => f.linkHref)
      const strike = stack.some(f => f.strike)
      const code = inPre || stack.some(f => f.code)
      const colorIdx = [...stack].reverse().find(f => f.colorIdx)?.colorIdx
        ?? (headingLevel > 0 || stack.some(f => f.linkHref) ? 2 : inBlockquote ? 3 : 1)
      const highlightIdx = [...stack].reverse().find(f => f.highlightIdx)?.highlightIdx
        ?? (code ? 5 : undefined)
      const halfPt = headingLevel === 1 ? baseHalfPt + 12
        : headingLevel === 2 ? baseHalfPt + 8
        : headingLevel === 3 ? baseHalfPt + 4
        : ([...stack].reverse().find(f => f.halfPt)?.halfPt ?? baseHalfPt)
      const fontIdx = code ? 2 : (headingLevel > 0 && headingLevel <= 2 ? 1 : defaultFontIdx)

      let ctrl = `\\f${fontIdx}\\fs${halfPt}\\cf${colorIdx}`
      if (bold) ctrl += '\\b'
      if (italic) ctrl += '\\i'
      if (underline) ctrl += '\\ul'
      if (strike) ctrl += '\\strike'
      if (highlightIdx) ctrl += `\\highlight${highlightIdx}`
      return ctrl
    }

    const flushParagraph = (forceEmpty = false) => {
      if (!currentLineRuns && !forceEmpty) return
      const indent = (inBlockquote ? '\\li360' : '') + (listStack.length ? `\\li${listStack.length * 360}\\fi-220` : '')
      const space = headingLevel > 0 ? '\\sb160\\sa100' : '\\sa100'
      bodyBlocks.push(`{\\pard${indent}${space} ${currentLineRuns}\\par}`)
      currentLineRuns = ''
    }

    const html = note.html
    // Match tags and plume-image spans atomically first
    const tokenRegex = /<span\b[^>]*\bdata-plume-image=["']([\w.-]+)["'][^>]*>(?:<span>[\s\S]*?<\/span>|[\s\S])*?<\/span>|<(\/?)([a-zA-Z][a-zA-Z0-9]*)([^>]*)>|([^<]+)/gi

    const extractAttr = (attrs: string, name: string): string | null => {
      const m = attrs.match(new RegExp(`\\b${name}\\s*=\\s*(?:"([^"]*)"|'([^']*)'|([^\\s>]+))`, 'i'))
      return m ? decodeHtmlEntities(m[1] ?? m[2] ?? m[3] ?? '') : null
    }

    for (const match of html.matchAll(tokenRegex)) {
      const plumeFilename = match[1]
      if (plumeFilename) {
        flushParagraph(false)
        const imgPara = emitImageParagraph(plumeFilename)
        if (imgPara) bodyBlocks.push(imgPara)
        continue
      }

      const tagName = match[3]?.toLowerCase()
      if (tagName) {
        const isClosing = match[2] === '/'
        const attrs = match[4] ?? ''
        const selfClosing = attrs.trimEnd().endsWith('/')

        if (!isClosing) {
          if (tagName === 'br') {
            if (currentLineRuns) {
              currentLineRuns += '\\line '
            } else {
              flushParagraph(true)
            }
            continue
          }
          if (tagName === 'hr') {
            flushParagraph(false)
            bodyBlocks.push('{\\pard\\brdrb\\brdrs\\brdrw10\\brsp20\\sa140\\par}')
            continue
          }
          if (tagName === 'input') {
            const typeAttr = extractAttr(attrs, 'type')?.toLowerCase()
            if (typeAttr === 'checkbox') {
              const isChecked = /\bchecked\b/i.test(attrs)
              currentLineRuns += `{${currentStylePrefix()} ${isChecked ? '\\u9745?' : '\\u9744?'}}`
            }
            continue
          }

          if (tagName === 'p' || tagName === 'div') {
            flushParagraph(false)
          } else if (tagName === 'h1' || tagName === 'h2' || tagName === 'h3') {
            flushParagraph(false)
            headingLevel = Number(tagName[1])
          } else if (tagName === 'blockquote') {
            flushParagraph(false)
            inBlockquote = true
          } else if (tagName === 'pre') {
            flushParagraph(false)
            inPre = true
          } else if (tagName === 'ul' || tagName === 'ol') {
            flushParagraph(false)
            listStack.push({ type: tagName, count: 0 })
          } else if (tagName === 'li') {
            flushParagraph(false)
            const topList = listStack[listStack.length - 1]
            if (topList) {
              topList.count += 1
              const prefix = topList.type === 'ol' ? `${topList.count}.\\tab ` : '\\u8226?\\tab '
              currentLineRuns += `{${currentStylePrefix()} ${prefix}}`
            }
          }

          if (!selfClosing) {
            const frame: StyleFrame = { tag: tagName }
            if (tagName === 'strong' || tagName === 'b') frame.bold = true
            if (tagName === 'em' || tagName === 'i') frame.italic = true
            if (tagName === 'u') frame.underline = true
            if (tagName === 's' || tagName === 'del' || tagName === 'strike') frame.strike = true
            if (tagName === 'code') frame.code = true
            if (tagName === 'mark') frame.highlightIdx = 4
            if (tagName === 'a') {
              const href = extractAttr(attrs, 'href')
              if (href) frame.linkHref = href
            }
            const style = extractAttr(attrs, 'style')
            if (style) {
              for (const decl of style.split(';')) {
                const colon = decl.indexOf(':')
                if (colon < 0) continue
                const prop = decl.slice(0, colon).trim().toLowerCase()
                const val = decl.slice(colon + 1).trim()
                if (prop === 'color') frame.colorIdx = registerColor(val)
                if (prop === 'background-color') frame.highlightIdx = registerColor(val)
                if (prop === 'font-size') {
                  const px = Number.parseFloat(val)
                  if (Number.isFinite(px) && px >= 10 && px <= 48) {
                    frame.halfPt = Math.round(px * 0.75 * 2)
                  }
                }
              }
            }
            const colorAttr = extractAttr(attrs, 'color')
            if (colorAttr) frame.colorIdx = registerColor(colorAttr)
            if (tagName === 'mark' && !frame.highlightIdx) frame.highlightIdx = 4
            stack.push(frame)
          }
        } else {
          const poppedIdx = [...stack].reverse().findIndex(f => f.tag === tagName)
          let popped: StyleFrame | undefined
          if (poppedIdx >= 0) {
            const realIdx = stack.length - 1 - poppedIdx
            popped = stack[realIdx]
            stack.splice(realIdx)
          }
          if (popped?.linkHref) {
            currentLineRuns += `{\\cf3\\fs${Math.max(16, baseHalfPt - 2)} ${escapeRtf(` (${popped.linkHref})`)}}`
          }
          if (tagName === 'p' || tagName === 'div' || tagName === 'li') {
            flushParagraph(false)
          } else if (tagName === 'h1' || tagName === 'h2' || tagName === 'h3') {
            flushParagraph(false)
            headingLevel = 0
          } else if (tagName === 'blockquote') {
            flushParagraph(false)
            inBlockquote = false
          } else if (tagName === 'pre') {
            flushParagraph(false)
            inPre = false
          } else if (tagName === 'ul' || tagName === 'ol') {
            flushParagraph(false)
            listStack = listStack.slice(0, -1)
          }
        }
        continue
      }

      const rawText = match[5]
      if (rawText) {
        const decoded = decodeHtmlEntities(rawText)
        const trimmed = decoded.trim()
        const mdImg = trimmed.match(/^!\[[^\]\n]*\]\(\.?plume-assets\/([\w.-]+)\)$/)
        if (mdImg && imageMap.has(mdImg[1])) {
          flushParagraph(false)
          const imgPara = emitImageParagraph(mdImg[1])
          if (imgPara) bodyBlocks.push(imgPara)
          continue
        }
        if (decoded === '\n' && !inPre) continue
        currentLineRuns += `{${currentStylePrefix()} ${escapeRtf(decoded)}}`
      }
    }
    flushParagraph(false)
  }

  for (const img of images) {
    if (!placed.has(img.filename)) {
      bodyBlocks.push(`{\\pard\\sb140\\sa140 ${pictGroup(img)}\\par}`)
    }
  }

  const fonttbl = '{\\fonttbl{\\f0\\fswiss Helvetica;}{\\f1\\froman Georgia;}{\\f2\\fmodern Courier New;}}'
  const colortbl = `{\\colortbl ;${colorEntries.map(([r, g, b]) => `\\red${r}\\green${g}\\blue${b};`).join('')}}`

  return `{\\rtf1\\ansi\\ansicpg1252\\deff${defaultFontIdx}\\uc1\n${fonttbl}\n${colortbl}\n${bodyBlocks.join('\n')}\n}`
}
