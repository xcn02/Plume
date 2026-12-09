import { markdownHtml } from './notes'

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

export function previewMarkdown(content: string): string {
  const html = markdownHtml(content)
  if (/<input\b/i.test(content)) return html
  const template = document.createElement('template')
  template.innerHTML = html
  const inputs = template.content.querySelectorAll<HTMLInputElement>('input[type=checkbox]')
  const markers = taskMarkers(content)
  if (inputs.length !== markers.length) return html
  inputs.forEach((element, index) => {
    element.disabled = false
    element.dataset.task = String(index)
    element.setAttribute('aria-label', `Tâche ${index + 1}`)
  })
  return template.innerHTML
}

export function changeMarkdownTask(content: string, index: number, checked: boolean): string {
  const offset = taskMarkers(content)[index]
  if (offset === undefined) return content
  return content.slice(0, offset) + (checked ? 'x' : ' ') + content.slice(offset + 1)
}
