import { extractHeadings, parseInternalPlumeLink } from './editorExtras'
import { tr } from './locale'
import { escapeHtml, markdownHtml } from './notes'

function taskMarkers(content: string): number[] {
  const result: number[] = []
  let offset = 0
  let fence: string | null = null
  for (const line of content.split('\n')) {
    const boundary = /^ {0,3}(`{3,}|~{3,})/.exec(line)?.[1]
    if (boundary && !fence) fence = boundary
    else if (boundary && fence && boundary[0] === fence[0] &&
      boundary.length >= fence.length && /^ {0,3}(?:`{3,}|~{3,})\s*$/.test(line)) fence = null
    else if (!fence) {
      const match = /^(\s*(?:[-+*]|\d+[.)])\s+\[)([ xX])\](?:\s|$)/.exec(line)
      if (match) result.push(offset + match[1].length)
    }
    offset += line.length + 1
  }
  return result
}

export function previewMarkdown(
  content: string,
  imageUrls: Record<string, string> = {},
  readOnly = false,
  widths: Record<string, number> = {},
  knownNoteIds?: Set<string>,
): string {
  const marker = `PLUMEIMAGE${crypto.randomUUID().replaceAll('-', '')}`
  const images: string[] = []
  const markedContent = content.replace(/^(!\[[^\]\n]*\]\(\.?plume-assets\/([\w.-]+)\))$/gm,
    (line, _syntax, filename: string) => {
      if (!Object.hasOwn(imageUrls, filename)) return line
      return `${marker}${images.push(filename) - 1}END`
    })
  const template = document.createElement('template')
  template.innerHTML = markdownHtml(markedContent)
  for (const paragraph of template.content.querySelectorAll('p')) {
    if (!paragraph.textContent?.startsWith(marker)) continue
    const index = paragraph.textContent.slice(marker.length).match(/^(\d+)END$/)?.[1]
    if (index === undefined) continue
    const filename = images[Number(index)]
    const picture = document.createElement('img')
    picture.className = 'inline-note-image'
    picture.src = imageUrls[filename]
    picture.alt = 'Image'
    picture.style.width = `${widths[filename] ?? 92}%`
    paragraph.replaceChildren(picture)
  }
  // Assign deterministic heading anchor IDs for internal section links.
  const headings = extractHeadings(markedContent)
  const headingEls = template.content.querySelectorAll('h1, h2, h3, h4, h5, h6')
  headingEls.forEach((el, idx) => {
    const info = headings[idx]
    if (info) {
      el.id = `plume-sec-${info.slug}`
      const anchorBtn = document.createElement('button')
      anchorBtn.type = 'button'
      anchorBtn.className = 'section-copy-btn'
      anchorBtn.dataset.copySection = info.slug
      anchorBtn.dataset.sectionTitle = info.text
      anchorBtn.title = tr('Copier le lien')
      anchorBtn.setAttribute('aria-label', tr('Copier le lien'))
      anchorBtn.textContent = '§'
      el.appendChild(anchorBtn)
    }
  })
  // Decorate internal plume:// note/section links and flag broken targets.
  for (const anchor of template.content.querySelectorAll<HTMLAnchorElement>('a[href]')) {
    const href = anchor.getAttribute('href') ?? ''
    const parsed = parseInternalPlumeLink(href)
    if (!parsed) continue
    const isBroken = Boolean(knownNoteIds && !knownNoteIds.has(parsed.noteId))
    anchor.classList.add('internal-link')
    if (isBroken) anchor.classList.add('broken')
    anchor.dataset.plumeNote = parsed.noteId
    if (parsed.slug) anchor.dataset.plumeSlug = parsed.slug
    anchor.removeAttribute('target')
    anchor.removeAttribute('rel')
  }
  // Wrap fenced code blocks with language badge and Copy button.
  for (const pre of Array.from(template.content.querySelectorAll('pre'))) {
    const code = pre.querySelector('code')
    const langClass = code?.className.match(/language-([\w+#.-]+)/)?.[1] ?? ''
    const wrap = document.createElement('div')
    wrap.className = 'code-block-wrap'
    const head = document.createElement('div')
    head.className = 'code-block-head'
    const label = document.createElement('span')
    label.textContent = langClass || 'code'
    const copyBtn = document.createElement('button')
    copyBtn.type = 'button'
    copyBtn.dataset.copyCode = '1'
    copyBtn.textContent = tr('Copier le code')
    head.append(label, copyBtn)
    pre.parentNode?.insertBefore(wrap, pre)
    wrap.append(head, pre)
  }
  if (!readOnly && !/<input\b/i.test(content)) {
    const inputs = template.content.querySelectorAll<HTMLInputElement>('input[type=checkbox]')
    const markers = taskMarkers(content)
    if (inputs.length === markers.length) inputs.forEach((element, index) => {
      element.disabled = false
      element.dataset.task = String(index)
      element.setAttribute('aria-label', `Tâche ${index + 1}`)
    })
  }
  return template.innerHTML.replace(new RegExp(`${marker}(\\d+)END`, 'g'), (_value, index) =>
    escapeHtml(`![Image](.plume-assets/${images[Number(index)]})`))
}

export function changeMarkdownTask(content: string, index: number, checked: boolean): string {
  const offset = taskMarkers(content)[index]
  if (offset === undefined) return content
  return content.slice(0, offset) + (checked ? 'x' : ' ') + content.slice(offset + 1)
}

export function decorateSimplePreviewHtml(
  sanitizedHtml: string,
  knownNoteIds?: Set<string>,
): string {
  const template = document.createElement('template')
  template.innerHTML = sanitizedHtml
  const seen = new Map<string, number>()
  for (const headingEl of template.content.querySelectorAll('h1, h2, h3, h4, h5, h6')) {
    const text = (headingEl.textContent ?? '').replace(/\s+/g, ' ').trim()
    if (!text) continue
    const base = text
      .toLowerCase()
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .replace(/[^a-z0-9\s-]/g, '')
      .trim()
      .replace(/\s+/g, '-')
      .replace(/-+/g, '-') || 'section'
    const count = seen.get(base) ?? 0
    seen.set(base, count + 1)
    const slug = count === 0 ? base : `${base}-${count + 1}`
    headingEl.id = `plume-sec-${slug}`
    const anchorBtn = document.createElement('button')
    anchorBtn.type = 'button'
    anchorBtn.className = 'section-copy-btn'
    anchorBtn.dataset.copySection = slug
    anchorBtn.dataset.sectionTitle = text
    anchorBtn.title = tr('Copier le lien')
    anchorBtn.setAttribute('aria-label', tr('Copier le lien'))
    anchorBtn.textContent = '§'
    headingEl.appendChild(anchorBtn)
  }
  for (const anchor of template.content.querySelectorAll<HTMLAnchorElement>('a[href]')) {
    const href = anchor.getAttribute('href') ?? ''
    const parsed = parseInternalPlumeLink(href)
    if (!parsed) continue
    const isBroken = Boolean(knownNoteIds && !knownNoteIds.has(parsed.noteId))
    anchor.classList.add('internal-link')
    if (isBroken) anchor.classList.add('broken')
    anchor.dataset.plumeNote = parsed.noteId
    if (parsed.slug) anchor.dataset.plumeSlug = parsed.slug
    anchor.removeAttribute('target')
    anchor.removeAttribute('rel')
  }
  return template.innerHTML
}
