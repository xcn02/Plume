import { imageMarker, imageSegments } from './images'

/** Inert markup stored in HTML. Only trusted, local object URLs are hydrated. */
export function richImageMarker(filename: string) {
  const element = document.createElement('span')
  element.dataset.plumeImage = filename
  element.textContent = imageMarker(filename)
  return element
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
