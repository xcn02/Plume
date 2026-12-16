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

export function previewMarkdown(content: string, imageUrls: Record<string, string> = {}, readOnly = false, widths: Record<string, number> = {}): string {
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
