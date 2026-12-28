import { useEffect, useLayoutEffect, useRef, useState, type CSSProperties } from 'react'
import {
  Archive, ArchiveRestore, ArrowLeft, Bold, Braces, Check, ChevronDown, ChevronUp, Clock3, Code, Copy, Download,
  EllipsisVertical, Eraser, ExternalLink, Eye, FolderOpen, Heading, Highlighter, History,
  Image as ImageIcon, IndentDecrease, IndentIncrease, Info, Italic, Link, ListChecks,
  ListOrdered, Lock, Minus, MoreHorizontal, NotebookPen, Palette, Pencil, Pin, Plus, Quote, Redo2, Search,
  Share2, Sparkles, Strikethrough, Table2, Trash2, Type, Underline, Undo2, Unlock, X,
} from 'lucide-react'
import { ChecklistEditor } from './ChecklistEditor'
import { NoteImages } from './NoteImages'
import { WordImageBlock } from './WordImageBlock'
import { exportNote, type ExportFormat } from './backup'
import { changeMarkdownTask, previewMarkdown } from './checklist'
import {
  applyMarkdownListEnter, buildInternalPlumeLink, extractHeadings,
  parseGfmTableAt, parseInternalPlumeLink, serializeGfmTable,
} from './editorExtras'
import { clipboardImageFiles, imageMarker, imageSegments, insertImageLines, makeImage, type NoteImage } from './images'
import {
  hydrateRichImages, markdownToSimpleState, plainRichHtml, rebuildSimpleState,
  simpleSegments, simpleToMarkdown, type SimpleSegment,
} from './inlineImages'
import {
  findBareDomainTokenAt, findMarkdownOrRawLinkAt, hasRawUrl, linkifyHtmlTextNodes,
  linkifyPlainTextToHtml, normalizeUserLinkInput, normalizeWebUrl,
} from './linkUtils'
import { language, local, tr } from './locale'
import {
  colors, escapeHtml, markdownHtml, noteMarkdown, sanitize,
  type FontStyle, type Note, type NoteColor, type NoteRevision, type NoteType,
} from './notes'
import {
  colorDisplayName, fontStackFor, lineHeightFor, noteStats, suggestAutoColor,
  type EditorFontChoice, type LineSpacingChoice,
} from './prefs'

interface EditorProps {
  note: Note
  colorLabels: Partial<Record<NoteColor, string>>
  editorFont: EditorFontChoice
  lineSpacing: LineSpacingChoice
  smartPaste: boolean
  smartAutoColor: boolean
  startInChecklist?: boolean
  external?: 'sticky' | 'markdown'
  sourceStatus?: string
  savesCopy?: boolean
  sourcePreviewHtml?: string
  onBack: () => void
  onChange: (changes: Partial<Note>) => void
  onTrash?: () => void
  onToggleArchive?: () => void
  linkableNotes?: Note[]
  onOpenNoteById?: (id: string) => boolean
  onDuplicate?: () => void
  onSaveAsTemplate?: (note: Note) => void
  onToggleVault?: (note: Note) => void
  onCopyToStorage?: () => void
  onFlushSave?: () => void
  onError: (message: string) => void
}

function IconButton({ label, children, onClick, active = false }: { label: string; children: React.ReactNode; onClick: () => void; active?: boolean }) {
  return <button type="button" className={`icon-button ${active ? 'active' : ''}`} aria-label={label} title={label} onClick={onClick}>{children}</button>
}

function noteStyle(note: Note): CSSProperties {
  const [, paper, dark, accent] = colors[note.color]
  return { '--note-paper': paper, '--note-dark': dark, '--note-accent': accent } as CSSProperties
}

export function EditorView({
  note,
  colorLabels,
  editorFont,
  lineSpacing,
  smartPaste,
  smartAutoColor,
  startInChecklist = false,
  external,
  sourceStatus,
  savesCopy,
  sourcePreviewHtml,
  onBack,
  onChange,
  onTrash,
  onToggleArchive,
  linkableNotes = [],
  onOpenNoteById,
  onDuplicate,
  onSaveAsTemplate,
  onToggleVault,
  onCopyToStorage,
  onFlushSave,
  onError,
}: EditorProps) {
  const [imageUrls, setImageUrls] = useState<Record<string, string>>({})
  useEffect(() => {
    const urls = Object.fromEntries((note.images ?? []).flatMap(image =>
      image.blob ? [[image.filename, URL.createObjectURL(image.blob)]] : []))
    setImageUrls(urls)
    return () => Object.values(urls).forEach(url => URL.revokeObjectURL(url))
  }, [note.images])

  const [preview, setPreview] = useState(Boolean(sourcePreviewHtml))
  const initialSourceContent = useRef(note.content)
  const [checklistMode, setChecklistMode] = useState(startInChecklist)
  const [panel, setPanel] = useState<'colors' | 'menu' | null>(null)
  const [showFind, setShowFind] = useState(false)
  const [findQuery, setFindQuery] = useState('')
  const [findIndex, setFindIndex] = useState(0)
  const [showProperties, setShowProperties] = useState(false)
  const [showHistory, setShowHistory] = useState(false)
  const [dismissedAutoColor, setDismissedAutoColor] = useState(false)

  const exportDialog = useRef<HTMLDialogElement>(null)
  const imagePicker = useRef<HTMLInputElement>(null)
  const [tagDraft, setTagDraft] = useState<string | null>(null)
  const richParts = useRef(new Map<number, HTMLDivElement>())
  const activeRichIndex = useRef<number>(0)
  const [richStructureVersion, setRichStructureVersion] = useState(0)
  const pendingRichFocus = useRef<number | null>(null)
  const markdown = useRef<HTMLTextAreaElement>(null)
  const markdownParts = useRef(new Map<number, HTMLTextAreaElement>())
  const pendingCaret = useRef<number | null>(null)
  const imagePosition = useRef<{ rich: Range | null; richIndex: number; offset: number; afterSimpleSegmentIndex?: number } | undefined>(undefined)
  const copiedImageRef = useRef<Blob | null>(null)
  const [openImage, setOpenImage] = useState<{ id: string }>()
  type ActiveWebLink = {
    href: string
    label: string
    anchor?: HTMLAnchorElement
    textNode?: Text
    start?: number
    end?: number
  }
  type EditingLinkTarget =
    | {
        mode: 'rich'
        anchor: HTMLAnchorElement | null
        textNode?: Text
        rangeStart?: number
        rangeEnd?: number
        isExisting: boolean
        canRemove: boolean
      }
    | {
        mode: 'markdown'
        start: number
        end: number
        isExisting: boolean
        canRemove: boolean
      }

  const [linkDraft, setLinkDraft] = useState<string | null>(null)
  const [linkLabel, setLinkLabel] = useState('')
  const [linkTab, setLinkTab] = useState<'web' | 'note'>('web')
  const [linkPickerQuery, setLinkPickerQuery] = useState('')
  const [activeTableRange, setActiveTableRange] = useState<[number, number] | null>(null)
  const activeHtmlTableRef = useRef<HTMLTableElement | null>(null)
  const [hasActiveHtmlTable, setHasActiveHtmlTable] = useState(false)
  const [showMoreTools, setShowMoreTools] = useState(false)
  const [editingLinkTarget, setEditingLinkTarget] = useState<EditingLinkTarget | null>(null)
  const [activeLink, setActiveLink] = useState<ActiveWebLink | null>(null)
  const [linkCopied, setLinkCopied] = useState(false)
  const selection = useRef<{ range: Range; index: number } | null>(null)
  const markdownSelection = useRef<[number, number] | null>(null)
  const lastRevAt = useRef(0)
  const dragDepth = useRef(0)
  const [isDragOver, setIsDragOver] = useState(false)

  type Revision = Pick<Note, 'title' | 'content' | 'html' | 'type' | 'paperSize' | 'images'>
  const revision = (item: Note): Revision => ({
    title: item.title, content: item.content, html: item.html, type: item.type, paperSize: item.paperSize, images: item.images,
  })
  const currentRevision = useRef(revision(note))
  const history = useRef<{ undo: Revision[]; redo: Revision[] }>({ undo: [], redo: [] })

  function maybeAppendVersion(prev: Revision, existingRevs: NoteRevision[] | undefined): NoteRevision[] | undefined {
    const now = Date.now()
    if (now - lastRevAt.current < 45_000 && Math.abs(prev.content.length - note.content.length) < 40) return undefined
    lastRevAt.current = now
    const entry: NoteRevision = {
      id: crypto.randomUUID(),
      title: prev.title,
      content: prev.content,
      html: prev.html,
      createdAt: now,
    }
    return [entry, ...(existingRevs ?? [])].slice(0, 20)
  }

  function update(changes: Partial<Revision>) {
    const next = { ...currentRevision.current, ...changes }
    if (Object.entries(next).every(([key, value]) => Object.is(value, currentRevision.current[key as keyof Revision]))) return
    const saved = history.current
    const prev = currentRevision.current
    saved.undo.push(prev)
    if (saved.undo.length > 50) saved.undo.shift()
    saved.redo = []
    currentRevision.current = next
    const nextRevs = maybeAppendVersion(prev, note.revisions)
    onChange(nextRevs ? { ...changes, revisions: nextRevs } : changes)
  }

  function activeRich(): HTMLDivElement | null {
    return richParts.current.get(activeRichIndex.current)
      ?? richParts.current.get(0)
      ?? Array.from(richParts.current.values())[0]
      ?? null
  }

  function findRichOwner(target: EventTarget | null): { index: number; element: HTMLDivElement } | null {
    if (!(target instanceof Node)) return null
    for (const [index, element] of richParts.current.entries()) {
      if (element === target || element.contains(target)) return { index, element }
    }
    return null
  }

  function restore(direction: 'undo' | 'redo') {
    const saved = history.current
    const next = saved[direction].pop()
    if (!next) return
    saved[direction === 'undo' ? 'redo' : 'undo'].push(currentRevision.current)
    currentRevision.current = next
    onChange(next)
    if (next.type === 'SIMPLE') setRichStructureVersion(v => v + 1)
  }

  const viewing = preview || note.readOnly
  const canEditImages = !external && !viewing
  const widths = Object.fromEntries((note.images ?? []).map(image => [
    image.filename,
    Math.max(25, Math.min(100, Number(image.displayWidthPercent) || 92)),
  ]))
  const editing = note.type === 'SIMPLE' && !viewing && !checklistMode

  useEffect(() => {
    setActiveLink(null)
    setLinkCopied(false)
  }, [note.id, preview, note.readOnly, checklistMode])

  function openPlumeHref(href: string) {
    const parsed = parseInternalPlumeLink(href)
    if (!parsed) {
      window.open(href, '_blank', 'noopener,noreferrer')
      return
    }
    if (parsed.noteId === note.id) {
      setPreview(true)
      if (parsed.slug) {
        window.setTimeout(() => {
          document.getElementById(`plume-sec-${parsed.slug}`)?.scrollIntoView({ behavior: 'smooth', block: 'start' })
        }, 60)
      }
      return
    }
    const opened = onOpenNoteById?.(parsed.noteId) ?? false
    if (!opened) {
      onError(tr('Note cible introuvable.'))
    } else if (parsed.slug) {
      window.setTimeout(() => {
        document.getElementById(`plume-sec-${parsed.slug}`)?.scrollIntoView({ behavior: 'smooth', block: 'start' })
      }, 120)
    }
  }

  function detectMarkdownLink(field: HTMLTextAreaElement, openOnModClick: boolean, modKey: boolean) {
    const baseOffset = Number(field.dataset.offset ?? 0)
    const absCaret = baseOffset + field.selectionStart
    const foundTable = parseGfmTableAt(note.content, absCaret)
    setActiveTableRange(foundTable ? [foundTable.start, foundTable.end] : null)
    const link = findMarkdownOrRawLinkAt(field.value, field.selectionStart, true)
    setLinkCopied(false)
    setActiveLink(link
      ? { href: link.href, label: link.label, start: baseOffset + link.start, end: baseOffset + link.end }
      : null)
    if (openOnModClick && modKey && link && field.selectionStart === field.selectionEnd) {
      openPlumeHref(link.href)
    }
  }

  function detectRichLink(target: EventTarget | null, openOnModClick: boolean, modKey: boolean): boolean {
    const selForTable = window.getSelection()
    const tableEl = (target instanceof Element ? target.closest('table') : null)
      ?? (selForTable?.anchorNode instanceof Element
        ? selForTable.anchorNode.closest('table')
        : selForTable?.anchorNode?.parentElement?.closest('table'))
    activeHtmlTableRef.current = tableEl instanceof HTMLTableElement ? tableEl : null
    setHasActiveHtmlTable(tableEl instanceof HTMLTableElement)

    const anchor = target instanceof Element ? target.closest('a[href]') : null
    const anchorEl = anchor instanceof HTMLAnchorElement ? anchor : null
    const anchorHref = anchorEl ? normalizeWebUrl(anchorEl.getAttribute('href') ?? '') : null
    if (anchorHref && anchorEl) {
      const label = anchorEl.textContent?.trim() || anchorHref
      setLinkCopied(false)
      setActiveLink({ href: anchorHref, label, anchor: anchorEl })
      if (openOnModClick && modKey) {
        openPlumeHref(anchorHref)
        return true
      }
      return false
    }
    const sel = window.getSelection()
    const node = sel?.anchorNode
    if (node && node.nodeType === Node.TEXT_NODE) {
      const textNode = node as Text
      const parentAnchor = textNode.parentElement?.closest('a[href]')
      const parentAnchorEl = parentAnchor instanceof HTMLAnchorElement ? parentAnchor : null
      const parentHref = parentAnchorEl ? normalizeWebUrl(parentAnchorEl.getAttribute('href') ?? '') : null
      if (parentHref && parentAnchorEl) {
        setLinkCopied(false)
        setActiveLink({
          href: parentHref,
          label: parentAnchorEl.textContent?.trim() || parentHref,
          anchor: parentAnchorEl,
        })
        return false
      }
      const rawLink = findMarkdownOrRawLinkAt(textNode.textContent ?? '', sel.anchorOffset, false)
      setLinkCopied(false)
      setActiveLink(rawLink
        ? { href: rawLink.href, label: rawLink.label, textNode, start: rawLink.start, end: rawLink.end }
        : null)
      if (openOnModClick && modKey && rawLink) {
        openPlumeHref(rawLink.href)
        return true
      }
      return false
    }
    setActiveLink(null)
    return false
  }

  const richPreviewRef = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (richPreviewRef.current) hydrateRichImages(richPreviewRef.current, imageUrls, widths)
  }, [viewing, imageUrls, note.images, note.html, note.content])

  const imageFilenames = new Set((note.images ?? []).map(image => image.filename))
  const segments = imageSegments(note.content, imageFilenames)
  const simpleSegs = note.type === 'SIMPLE' ? simpleSegments(note.html, note.content, imageFilenames) : []
  const placedFiles = new Set((note.type === 'SIMPLE' ? simpleSegs : segments).flatMap(segment => segment.filename ? [segment.filename] : []))

  const richStructureKey = `${note.id}:${editing}:${richStructureVersion}:${simpleSegs.map(seg => seg.filename ?? 'T').join('|')}`
  useLayoutEffect(() => {
    if (!editing) return
    simpleSegs.forEach((seg, index) => {
      if (seg.filename) return
      const el = richParts.current.get(index)
      if (el && el.innerHTML !== seg.html) {
        el.innerHTML = seg.html
      }
    })
    if (pendingRichFocus.current !== null) {
      const targetIndex = pendingRichFocus.current
      pendingRichFocus.current = null
      const targetEl = richParts.current.get(targetIndex) ?? activeRich()
      if (targetEl) {
        activeRichIndex.current = targetIndex
        targetEl.focus()
        const range = document.createRange()
        range.selectNodeContents(targetEl)
        range.collapse(false)
        const sel = window.getSelection()
        sel?.removeAllRanges()
        sel?.addRange(range)
      }
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [richStructureKey])

  useEffect(() => {
    if (pendingCaret.current === null) return
    const target = [...segments].reverse().find(segment => !segment.filename && segment.offset <= pendingCaret.current!)
    const field = target && markdownParts.current.get(target.offset)
    if (!field || !target) return
    const localPos = pendingCaret.current - target.offset
    field.focus()
    field.setSelectionRange(localPos, localPos)
    pendingCaret.current = null
  })

  function collectLiveSimpleSegments(): SimpleSegment[] {
    return simpleSegs.map((seg, index) => {
      if (seg.filename) return seg
      const el = richParts.current.get(index)
      if (!el) return seg
      const html = sanitize(plainRichHtml(el))
      return { html, text: el.innerText.replace(/\r\n/g, '\n') }
    })
  }

  function recordRichText(images?: NoteImage[]) {
    const rebuilt = rebuildSimpleState(collectLiveSimpleSegments())
    update({ ...rebuilt, ...(images ? { images } : {}) })
  }

  function markdownRange(): [number, number] {
    const field = markdown.current
    const offset = Number(field?.dataset.offset ?? 0)
    return field ? [offset + field.selectionStart, offset + field.selectionEnd] : [note.content.length, note.content.length]
  }

  function captureImagePosition() {
    const selected = window.getSelection()
    const range = selected?.rangeCount ? selected.getRangeAt(0) : null
    const owner = range ? findRichOwner(range.commonAncestorContainer) : null
    imagePosition.current = {
      rich: owner && range ? range.cloneRange() : null,
      richIndex: owner?.index ?? activeRichIndex.current,
      offset: markdownRange()[0],
    }
  }

  function placeImages(added: NoteImage[], images: NoteImage[]) {
    const position = imagePosition.current
    imagePosition.current = undefined
    if (!editing) {
      const result = insertImageLines(currentRevision.current.content, position?.offset ?? markdownRange()[0], added)
      pendingCaret.current = result.caret
      update({ images, content: result.text })
      return
    }
    const liveSegs = collectLiveSimpleSegments()
    const owner = position?.rich ? findRichOwner(position.rich.commonAncestorContainer) : null
    const targetIndex = owner?.index
      ?? (position?.richIndex !== undefined && liveSegs[position.richIndex] && !liveSegs[position.richIndex].filename ? position.richIndex : undefined)
      ?? [...liveSegs].map((seg, idx) => ({ seg, idx })).reverse().find(item => !item.seg.filename)?.idx
      ?? 0
    const surface = richParts.current.get(targetIndex)
    const imageSegs: SimpleSegment[] = added.flatMap((img, i) =>
      i === 0
        ? [{ filename: img.filename, html: '', text: imageMarker(img.filename) }]
        : [{ html: '', text: '' }, { filename: img.filename, html: '', text: imageMarker(img.filename) }],
    )

    let nextSegs: SimpleSegment[]
    let focusIndex: number
    if (position?.afterSimpleSegmentIndex !== undefined && liveSegs[position.afterSimpleSegmentIndex]) {
      const insertAt = position.afterSimpleSegmentIndex + 1
      nextSegs = [
        ...liveSegs.slice(0, insertAt),
        { html: '', text: '' },
        ...imageSegs,
        { html: '', text: '' },
        ...liveSegs.slice(insertAt),
      ]
      focusIndex = insertAt + 1 + imageSegs.length
    } else if (surface && position?.rich && surface.contains(position.rich.commonAncestorContainer)) {
      const beforeRange = document.createRange()
      beforeRange.setStart(surface, 0)
      beforeRange.setEnd(position.rich.startContainer, position.rich.startOffset)
      const afterRange = document.createRange()
      afterRange.setStart(position.rich.endContainer, position.rich.endOffset)
      afterRange.setEnd(surface, surface.childNodes.length)
      const extractHtml = (frag: DocumentFragment) => {
        const box = document.createElement('div')
        box.appendChild(frag)
        return sanitize(plainRichHtml(box))
      }
      const extractText = (frag: DocumentFragment) => frag.textContent ?? ''
      const beforeFrag = beforeRange.cloneContents()
      const afterFrag = afterRange.cloneContents()
      const beforeSeg: SimpleSegment = { html: extractHtml(beforeFrag), text: extractText(beforeFrag) }
      const afterSeg: SimpleSegment = { html: extractHtml(afterFrag), text: extractText(afterFrag) }
      nextSegs = [
        ...liveSegs.slice(0, targetIndex),
        beforeSeg,
        ...imageSegs,
        afterSeg,
        ...liveSegs.slice(targetIndex + 1),
      ]
      focusIndex = targetIndex + 1 + imageSegs.length
    } else {
      nextSegs = [
        ...liveSegs.slice(0, targetIndex + 1),
        ...imageSegs,
        { html: '', text: '' },
        ...liveSegs.slice(targetIndex + 1),
      ]
      focusIndex = targetIndex + 1 + imageSegs.length
    }
    const rebuilt = rebuildSimpleState(nextSegs)
    pendingRichFocus.current = focusIndex
    setRichStructureVersion(v => v + 1)
    update({ images, ...rebuilt })
  }

  function insertMarkdown(transform: (text: string) => string, selected?: [number, number] | null) {
    const [start, end] = selected ?? markdownRange()
    const next = transform(note.content.slice(start, end))
    pendingCaret.current = start + next.length
    update({ content: note.content.slice(0, start) + next + note.content.slice(end) })
  }

  function formatLines(transform: (line: string, index: number) => string) {
    const [from, to] = markdownRange()
    const start = from === 0 ? 0 : note.content.lastIndexOf('\n', from - 1) + 1
    const lineEnd = note.content.indexOf('\n', Math.max(start, to - Number(from < to)))
    const end = lineEnd < 0 ? note.content.length : lineEnd
    insertMarkdown(value => value.split('\n').map(transform).join('\n'), [start, end])
  }

  function format(command: string, value?: string) {
    activeRich()?.focus()
    document.execCommand(command, false, value)
    recordRichText()
  }

  function closeLinkModal() {
    setLinkDraft(null)
    setEditingLinkTarget(null)
    setLinkTab('web')
    setLinkPickerQuery('')
  }

  function focusDomCell(cell: Element | null | undefined) {
    if (!(cell instanceof HTMLElement)) return
    const sel = window.getSelection()
    if (!sel) return
    const range = document.createRange()
    range.selectNodeContents(cell)
    range.collapse(true)
    sel.removeAllRanges()
    sel.addRange(range)
    cell.closest<HTMLElement>('[contenteditable]')?.focus()
  }

  function insertEmptyTableInstant() {
    const emptyMd = serializeGfmTable([
      ['', '', ''],
      ['', '', ''],
      ['', '', ''],
    ])
    if (editing) {
      if (activeHtmlTableRef.current && activeHtmlTableRef.current.isConnected) return
      const surface = activeRich()
      if (!surface) return
      surface.focus()
      const table = document.createElement('table')
      const thead = document.createElement('thead')
      const headerTr = document.createElement('tr')
      for (let c = 0; c < 3; c++) {
        const th = document.createElement('th')
        th.appendChild(document.createElement('br'))
        headerTr.appendChild(th)
      }
      thead.appendChild(headerTr)
      table.appendChild(thead)
      const tbody = document.createElement('tbody')
      for (let r = 0; r < 2; r++) {
        const tr = document.createElement('tr')
        for (let c = 0; c < 3; c++) {
          const td = document.createElement('td')
          td.appendChild(document.createElement('br'))
          tr.appendChild(td)
        }
        tbody.appendChild(tr)
      }
      table.appendChild(tbody)

      const sel = window.getSelection()
      const range = sel?.rangeCount ? sel.getRangeAt(0) : null
      if (range && surface.contains(range.commonAncestorContainer)) {
        range.deleteContents()
        const spacer = document.createElement('p')
        spacer.appendChild(document.createElement('br'))
        range.insertNode(spacer)
        range.insertNode(table)
      } else {
        surface.appendChild(table)
        const spacer = document.createElement('p')
        spacer.appendChild(document.createElement('br'))
        surface.appendChild(spacer)
      }
      activeHtmlTableRef.current = table
      setHasActiveHtmlTable(true)
      focusDomCell(headerTr.cells[0])
      recordRichText()
      return
    }
    const caret = markdownRange()[0]
    const existing = parseGfmTableAt(note.content, caret)
    if (existing) {
      setActiveTableRange([existing.start, existing.end])
      return
    }
    insertMarkdown(() => `\n${emptyMd}\n`)
  }

  function mutateActiveTable(action: 'add-row' | 'add-col' | 'del-row' | 'del-col' | 'del-table') {
    if (editing) {
      const table = activeHtmlTableRef.current
      if (!table || !table.isConnected) return
      const sel = window.getSelection()
      const anchorEl = sel?.anchorNode instanceof Element
        ? sel.anchorNode
        : sel?.anchorNode?.parentElement
      const activeCell = anchorEl?.closest('th, td') as HTMLTableCellElement | null
      const activeRow = activeCell?.closest('tr') as HTMLTableRowElement | null
      const allRows = Array.from(table.querySelectorAll('tr'))
      const rowIndex = activeRow ? allRows.indexOf(activeRow) : allRows.length - 1
      const colIndex = activeCell ? activeCell.cellIndex : 0
      const colCount = Math.max(1, allRows[0]?.cells.length ?? 1)

      if (action === 'del-table') {
        table.remove()
        activeHtmlTableRef.current = null
        setHasActiveHtmlTable(false)
        recordRichText()
        return
      }
      if (action === 'add-row') {
        const tbody = table.tBodies[0] ?? table.appendChild(document.createElement('tbody'))
        const tr = document.createElement('tr')
        for (let c = 0; c < colCount; c++) {
          const td = document.createElement('td')
          td.appendChild(document.createElement('br'))
          tr.appendChild(td)
        }
        if (activeRow && activeRow.parentElement === tbody && activeRow.nextElementSibling) {
          tbody.insertBefore(tr, activeRow.nextElementSibling)
        } else if (activeRow && activeRow.parentElement?.tagName === 'THEAD' && tbody.firstChild) {
          tbody.insertBefore(tr, tbody.firstChild)
        } else {
          tbody.appendChild(tr)
        }
        focusDomCell(tr.cells[Math.min(colIndex, tr.cells.length - 1)])
        recordRichText()
        return
      }
      if (action === 'add-col') {
        const insertAt = Math.max(0, Math.min(colCount, colIndex + 1))
        let focusTarget: Element | null = null
        for (const r of allRows) {
          const isHeaderRow = r.parentElement?.tagName === 'THEAD' || r.querySelector('th') !== null
          const cell = document.createElement(isHeaderRow ? 'th' : 'td')
          cell.appendChild(document.createElement('br'))
          const ref = r.cells[insertAt] ?? null
          r.insertBefore(cell, ref)
          if (r === activeRow) focusTarget = cell
        }
        focusDomCell(focusTarget ?? allRows[0]?.cells[insertAt])
        recordRichText()
        return
      }
      if (action === 'del-row') {
        if (allRows.length <= 1) return
        const targetRow = allRows[Math.max(0, rowIndex)]
        const nextFocusRow = allRows[Math.max(0, Math.min(allRows.length - 2, rowIndex))] === targetRow
          ? allRows[rowIndex - 1]
          : allRows[Math.min(allRows.length - 1, rowIndex + 1)]
        targetRow?.remove()
        focusDomCell(nextFocusRow?.cells[Math.min(colIndex, (nextFocusRow.cells.length || 1) - 1)])
        recordRichText()
        return
      }
      if (action === 'del-col') {
        if (colCount <= 1) return
        const removeAt = Math.max(0, Math.min(colCount - 1, colIndex))
        for (const r of allRows) {
          if (r.cells[removeAt]) r.deleteCell(removeAt)
        }
        const nextC = Math.max(0, Math.min(colCount - 2, removeAt))
        focusDomCell((activeRow ?? allRows[0])?.cells[nextC])
        recordRichText()
        return
      }
      return
    }

    const caret = markdownRange()[0]
    const found = parseGfmTableAt(note.content, caret)
    if (!found) return
    if (action === 'del-table') {
      insertMarkdown(() => '', [found.start, found.end])
      setActiveTableRange(null)
      return
    }
    const rows = found.rows.map(r => [...r])
    const colCount = Math.max(1, rows[0]?.length ?? 1)
    let nextRows = rows
    if (action === 'add-row') {
      nextRows = [...rows, Array.from({ length: colCount }, () => '')]
    } else if (action === 'add-col') {
      nextRows = rows.map(r => [...r, ''])
    } else if (action === 'del-row' && rows.length > 1) {
      nextRows = rows.slice(0, -1)
    } else if (action === 'del-col' && colCount > 1) {
      nextRows = rows.map(r => r.slice(0, -1))
    }
    insertMarkdown(() => serializeGfmTable(nextRows), [found.start, found.end])
  }

  function insertRichCode(block: boolean) {
    const selText = window.getSelection()?.toString() ?? ''
    const safe = escapeHtml(selText || (block ? '// code' : 'code'))
    format('insertHTML', block ? `<pre><code>${safe}</code></pre><p><br></p>` : `<code>${safe}</code>`)
  }

  function openLink(explicitTarget?: ActiveWebLink | null) {
    if (editing) {
      const current = window.getSelection()
      const candidate = current?.rangeCount ? current.getRangeAt(0) : null
      const owner = candidate ? findRichOwner(candidate.commonAncestorContainer) : null
      selection.current = owner && candidate ? { range: candidate.cloneRange(), index: owner.index } : null

      if (explicitTarget) {
        if (explicitTarget.anchor && explicitTarget.anchor.isConnected) {
          setEditingLinkTarget({ mode: 'rich', anchor: explicitTarget.anchor, isExisting: true, canRemove: true })
          setLinkLabel(explicitTarget.anchor.textContent?.trim() || explicitTarget.label)
          setLinkDraft(explicitTarget.anchor.getAttribute('href') ?? explicitTarget.href)
          return
        }
        if (explicitTarget.textNode && explicitTarget.textNode.isConnected && explicitTarget.start !== undefined && explicitTarget.end !== undefined) {
          setEditingLinkTarget({
            mode: 'rich',
            anchor: null,
            textNode: explicitTarget.textNode,
            rangeStart: explicitTarget.start,
            rangeEnd: explicitTarget.end,
            isExisting: true,
            canRemove: false,
          })
          setLinkLabel(explicitTarget.label)
          setLinkDraft(explicitTarget.href)
          return
        }
      }

      const selectedText = selection.current ? selection.current.range.toString() : ''
      if (selection.current && !selection.current.range.collapsed && selectedText.trim()) {
        const containerNode = selection.current.range.commonAncestorContainer
        const enclosingAnchor = (containerNode instanceof Element ? containerNode : containerNode.parentElement)?.closest('a[href]')
        const enclosingEl = enclosingAnchor instanceof HTMLAnchorElement ? enclosingAnchor : null
        if (enclosingEl && enclosingEl.textContent?.trim() === selectedText.trim()) {
          setEditingLinkTarget({ mode: 'rich', anchor: enclosingEl, isExisting: true, canRemove: true })
          setLinkLabel(enclosingEl.textContent ?? selectedText)
          setLinkDraft(enclosingEl.getAttribute('href') ?? '')
        } else {
          setEditingLinkTarget({ mode: 'rich', anchor: null, isExisting: false, canRemove: false })
          setLinkLabel(selectedText)
          setLinkDraft(normalizeUserLinkInput(selectedText) ?? '')
        }
        return
      }

      const anchorNode = current?.anchorNode
      const insideAnchor = (anchorNode instanceof Element ? anchorNode : anchorNode?.parentElement)?.closest('a[href]')
      const insideEl = insideAnchor instanceof HTMLAnchorElement ? insideAnchor : null
      if (insideEl) {
        const href = insideEl.getAttribute('href') ?? ''
        setEditingLinkTarget({ mode: 'rich', anchor: insideEl, isExisting: true, canRemove: true })
        setLinkLabel(insideEl.textContent ?? href)
        setLinkDraft(href)
        return
      }

      if (anchorNode && anchorNode.nodeType === Node.TEXT_NODE && findRichOwner(anchorNode)) {
        const textNode = anchorNode as Text
        const rawOrBare =
          findMarkdownOrRawLinkAt(textNode.textContent ?? '', current?.anchorOffset ?? 0, false)
          ?? findBareDomainTokenAt(textNode.textContent ?? '', current?.anchorOffset ?? 0)
        if (rawOrBare) {
          const isAlreadyRaw = Boolean(normalizeWebUrl(rawOrBare.label))
          setEditingLinkTarget({
            mode: 'rich',
            anchor: null,
            textNode,
            rangeStart: rawOrBare.start,
            rangeEnd: rawOrBare.end,
            isExisting: isAlreadyRaw,
            canRemove: false,
          })
          setLinkLabel(rawOrBare.label)
          setLinkDraft(rawOrBare.href)
          return
        }
      }

      if (activeLink?.anchor && activeLink.anchor.isConnected) {
        setEditingLinkTarget({ mode: 'rich', anchor: activeLink.anchor, isExisting: true, canRemove: true })
        setLinkLabel(activeLink.anchor.textContent?.trim() || activeLink.label)
        setLinkDraft(activeLink.anchor.getAttribute('href') ?? activeLink.href)
        return
      }

      setEditingLinkTarget({ mode: 'rich', anchor: null, isExisting: false, canRemove: false })
      setLinkLabel('')
      setLinkDraft('')
      return
    }

    const mdRange = markdownRange()
    markdownSelection.current = mdRange
    if (explicitTarget && explicitTarget.start !== undefined && explicitTarget.end !== undefined) {
      const slice = note.content.slice(explicitTarget.start, explicitTarget.end)
      setEditingLinkTarget({
        mode: 'markdown',
        start: explicitTarget.start,
        end: explicitTarget.end,
        isExisting: true,
        canRemove: /^\[/.test(slice),
      })
      setLinkLabel(explicitTarget.label)
      setLinkDraft(explicitTarget.href)
      return
    }

    if (mdRange[1] > mdRange[0]) {
      const selected = note.content.slice(mdRange[0], mdRange[1])
      setEditingLinkTarget({
        mode: 'markdown',
        start: mdRange[0],
        end: mdRange[1],
        isExisting: false,
        canRemove: false,
      })
      setLinkLabel(selected)
      setLinkDraft(normalizeUserLinkInput(selected) ?? '')
      return
    }

    const existingMdLink = findMarkdownOrRawLinkAt(note.content, mdRange[0], true)
    if (existingMdLink) {
      const slice = note.content.slice(existingMdLink.start, existingMdLink.end)
      setEditingLinkTarget({
        mode: 'markdown',
        start: existingMdLink.start,
        end: existingMdLink.end,
        isExisting: true,
        canRemove: /^\[/.test(slice),
      })
      setLinkLabel(existingMdLink.label)
      setLinkDraft(existingMdLink.href)
      return
    }

    const bareToken = findBareDomainTokenAt(note.content, mdRange[0])
    if (bareToken) {
      setEditingLinkTarget({
        mode: 'markdown',
        start: bareToken.start,
        end: bareToken.end,
        isExisting: false,
        canRemove: false,
      })
      setLinkLabel(bareToken.label)
      setLinkDraft(bareToken.href)
      return
    }

    if (activeLink && activeLink.start !== undefined && activeLink.end !== undefined) {
      const slice = note.content.slice(activeLink.start, activeLink.end)
      setEditingLinkTarget({
        mode: 'markdown',
        start: activeLink.start,
        end: activeLink.end,
        isExisting: true,
        canRemove: /^\[/.test(slice),
      })
      setLinkLabel(activeLink.label)
      setLinkDraft(activeLink.href)
      return
    }

    setEditingLinkTarget({
      mode: 'markdown',
      start: mdRange[0],
      end: mdRange[1],
      isExisting: false,
      canRemove: false,
    })
    setLinkLabel('')
    setLinkDraft('')
  }

  function insertLink() {
    const normalized = normalizeUserLinkInput(linkDraft ?? '')
    if (!normalized) return
    const label = linkLabel.trim() || linkDraft?.trim() || normalized
    if (editing) {
      if (editingLinkTarget?.mode === 'rich' && editingLinkTarget.anchor && editingLinkTarget.anchor.isConnected) {
        const anchorEl = editingLinkTarget.anchor
        anchorEl.setAttribute('href', normalized)
        anchorEl.setAttribute('target', '_blank')
        anchorEl.setAttribute('rel', 'noopener noreferrer')
        anchorEl.textContent = label
        recordRichText()
        setActiveLink({ href: normalized, label, anchor: anchorEl })
        closeLinkModal()
        return
      }

      if (
        editingLinkTarget?.mode === 'rich'
        && editingLinkTarget.textNode
        && editingLinkTarget.textNode.isConnected
        && editingLinkTarget.rangeStart !== undefined
        && editingLinkTarget.rangeEnd !== undefined
      ) {
        const owner = findRichOwner(editingLinkTarget.textNode)
        owner?.element.focus()
        const replaceRange = document.createRange()
        const maxLen = editingLinkTarget.textNode.textContent?.length ?? 0
        replaceRange.setStart(editingLinkTarget.textNode, Math.min(editingLinkTarget.rangeStart, maxLen))
        replaceRange.setEnd(editingLinkTarget.textNode, Math.min(editingLinkTarget.rangeEnd, maxLen))
        const current = window.getSelection()
        current?.removeAllRanges()
        current?.addRange(replaceRange)
        format('insertHTML', `<a href="${escapeHtml(normalized)}" target="_blank" rel="noopener noreferrer">${escapeHtml(label)}</a>`)
        setActiveLink({ href: normalized, label })
        closeLinkModal()
        return
      }

      const surface = (selection.current && richParts.current.get(selection.current.index)) ?? activeRich()
      surface?.focus()
      const current = window.getSelection()
      if (selection.current && surface?.contains(selection.current.range.commonAncestorContainer)) {
        current?.removeAllRanges()
        current?.addRange(selection.current.range)
      } else if (surface && current) {
        const range = document.createRange()
        range.selectNodeContents(surface)
        range.collapse(false)
        current.removeAllRanges()
        current.addRange(range)
      }
      format('insertHTML', `<a href="${escapeHtml(normalized)}" target="_blank" rel="noopener noreferrer">${escapeHtml(label)}</a>`)
      setActiveLink({ href: normalized, label })
    } else {
      const range: [number, number] = editingLinkTarget?.mode === 'markdown'
        ? [editingLinkTarget.start, editingLinkTarget.end]
        : (markdownSelection.current ?? markdownRange())
      const mdText = label.toLowerCase() === normalized.toLowerCase()
        ? normalized
        : `[${label.replace(/[\\[\]]/g, '\\$&')}](${normalized})`
      insertMarkdown(() => mdText, range)
      setActiveLink({ href: normalized, label, start: range[0], end: range[0] + mdText.length })
    }
    closeLinkModal()
  }

  function removeActiveLink() {
    if (editing) {
      const anchorEl = editingLinkTarget?.mode === 'rich' ? editingLinkTarget.anchor : activeLink?.anchor
      if (anchorEl && anchorEl.isConnected && anchorEl.parentNode) {
        const parent = anchorEl.parentNode
        const textNode = document.createTextNode(anchorEl.textContent ?? '')
        parent.replaceChild(textNode, anchorEl)
        parent.normalize()
        recordRichText()
      }
    } else if (editingLinkTarget?.mode === 'markdown') {
      const slice = note.content.slice(editingLinkTarget.start, editingLinkTarget.end)
      const mdMatch = slice.match(/^\[([^\]\n]+)\]\(([^)\n]+)\)$/)
      const replacement = mdMatch?.[1] ?? (linkLabel.trim() || slice)
      insertMarkdown(() => replacement, [editingLinkTarget.start, editingLinkTarget.end])
    }
    setActiveLink(null)
    closeLinkModal()
  }

  function openInlineImage(target: EventTarget | null) {
    if (!(target instanceof HTMLImageElement)) return false
    const filename = Object.keys(imageUrls).find(name => imageUrls[name] === target.src)
    const image = note.images?.find(item => item.filename === filename)
    if (!image) return false
    setOpenImage({ id: image.id })
    return true
  }

  function setType(type: NoteType) {
    if (type === note.type) return
    setPreview(false)
    if (type === 'MARKDOWN') {
      update({ type, content: simpleToMarkdown(note.html, note.content, imageFilenames), html: null })
    } else {
      const next = markdownToSimpleState(note.content, imageFilenames)
      setRichStructureVersion(v => v + 1)
      update({ type, ...next })
    }
  }

  function deleteImage(image: NoteImage) {
    const images = note.images?.filter(item => item.filename !== image.filename)
    if (note.type === 'SIMPLE') {
      const liveSegs = collectLiveSimpleSegments().filter(seg => seg.filename !== image.filename)
      const rebuilt = rebuildSimpleState(liveSegs)
      setRichStructureVersion(v => v + 1)
      update({ images, ...rebuilt })
      return
    }
    const content = note.content.split('\n').filter(line => {
      const target = line.trim().match(/^!\[[^\]]*\]\(\.?plume-assets\/([^\s)]+)\)$/)?.[1]
      return target !== image.filename
    }).join('\n')
    update({ images, content })
  }

  function resizeImage(image: NoteImage, width: number) {
    update({
      images: (currentRevision.current.images ?? []).map(item =>
        item.filename === image.filename ? { ...item, displayWidthPercent: width } : item,
      ),
    })
  }

  function shiftImageDown(offset: number) {
    const before = note.content.slice(0, offset)
    const after = note.content.slice(offset)
    update({ content: `${before}\n${after}` })
  }

  function shiftSimpleImageDown(imageSegmentIndex: number) {
    const liveSegs = collectLiveSimpleSegments()
    const prevIdx = Math.max(0, imageSegmentIndex - 1)
    const prevSeg = liveSegs[prevIdx]
    if (!prevSeg || prevSeg.filename) return
    const nextHtml = prevSeg.html ? `${prevSeg.html}<div><br></div>` : '<div><br></div>'
    liveSegs[prevIdx] = { html: nextHtml, text: `${prevSeg.text}\n` }
    const rebuilt = rebuildSimpleState(liveSegs)
    pendingRichFocus.current = prevIdx
    setRichStructureVersion(v => v + 1)
    update(rebuilt)
  }

  async function blobToPngBlob(blob: Blob): Promise<Blob> {
    if (blob.type === 'image/png') return blob
    const url = URL.createObjectURL(blob)
    try {
      const img = new Image()
      img.src = url
      await img.decode()
      const canvas = document.createElement('canvas')
      canvas.width = Math.max(1, img.naturalWidth)
      canvas.height = Math.max(1, img.naturalHeight)
      const ctx = canvas.getContext('2d')
      if (!ctx) return blob
      ctx.drawImage(img, 0, 0)
      return await new Promise<Blob>(resolve => canvas.toBlob(res => resolve(res ?? blob), 'image/png'))
    } finally {
      URL.revokeObjectURL(url)
    }
  }

  async function copyImageToClipboard(image: NoteImage, cut = false) {
    const sourceBlob = image.blob
    if (!sourceBlob) {
      onError(tr('Image indisponible'))
      return
    }
    copiedImageRef.current = sourceBlob
    if (cut) {
      deleteImage(image)
    }
    try {
      if (typeof navigator !== 'undefined' && navigator.clipboard?.write && typeof ClipboardItem !== 'undefined') {
        const pngBlob = await blobToPngBlob(sourceBlob)
        await navigator.clipboard.write([new ClipboardItem({ 'image/png': pngBlob })])
      }
    } catch {
      // Fallback buffer in copiedImageRef keeps in-app paste working even if Clipboard API is restricted.
    }
    onError(tr(cut ? 'Image coupée dans le presse-papiers.' : 'Image copiée dans le presse-papiers.'))
  }

  function insertImageFiles(
    files: File[],
    richRange: Range | null,
    caretOffset?: number,
    richIndex?: number,
    afterSimpleSegmentIndex?: number,
  ) {
    if (!files.length) return
    imagePosition.current = {
      rich: richRange,
      richIndex: richIndex ?? activeRichIndex.current,
      offset: caretOffset ?? markdownRange()[0],
      afterSimpleSegmentIndex,
    }
    void (async () => {
      const added: NoteImage[] = []
      let errMsg = ''
      for (const file of files) {
        try { added.push(await makeImage(file)) }
        catch (reason) { errMsg = reason instanceof Error ? reason.message : tr('Image illisible.') }
      }
      if (added.length) {
        placeImages(added, [...(currentRevision.current.images ?? []), ...added])
      }
      if (errMsg) onError(tr(errMsg))
    })()
  }

  function pasteImagesFromClipboard(
    clipboardData: DataTransfer | null,
    caretOffset?: number,
    richIndex?: number,
    afterSimpleSegmentIndex?: number,
  ): boolean {
    if (note.readOnly || checklistMode) return false
    let files = clipboardImageFiles(clipboardData)
    if (!files.length) {
      const hasText = Boolean(clipboardData?.getData('text/plain') || clipboardData?.getData('text/html'))
      const hasAnyFiles = Boolean(clipboardData?.files?.length)
      if (!hasText && !hasAnyFiles && copiedImageRef.current) {
        const fallback = copiedImageRef.current
        files = [new File([fallback], 'clipboard-image.png', { type: fallback.type || 'image/png' })]
      }
    }
    if (!files.length) return false
    const currentSel = window.getSelection()
    const richRange = afterSimpleSegmentIndex === undefined && currentSel?.rangeCount ? currentSel.getRangeAt(0) : null
    const owner = richRange ? findRichOwner(richRange.commonAncestorContainer) : null
    insertImageFiles(
      files,
      owner && richRange ? richRange.cloneRange() : null,
      caretOffset,
      owner?.index ?? richIndex,
      afterSimpleSegmentIndex,
    )
    return true
  }

  function dropCaretRange(clientX: number, clientY: number): { range: Range | null; index: number } {
    const doc = document as Document & {
      caretRangeFromPoint?: (x: number, y: number) => Range | null
      caretPositionFromPoint?: (x: number, y: number) => { offsetNode: Node; offset: number } | null
    }
    let range: Range | null = null
    if (doc.caretRangeFromPoint) {
      range = doc.caretRangeFromPoint(clientX, clientY)
    } else if (doc.caretPositionFromPoint) {
      const pos = doc.caretPositionFromPoint(clientX, clientY)
      if (pos) {
        range = document.createRange()
        range.setStart(pos.offsetNode, pos.offset)
        range.collapse(true)
      }
    }
    const owner = range ? findRichOwner(range.commonAncestorContainer) : null
    if (owner && range) return { range, index: owner.index }
    const currentSel = window.getSelection()
    const fallback = currentSel?.rangeCount ? currentSel.getRangeAt(0) : null
    const fallbackOwner = fallback ? findRichOwner(fallback.commonAncestorContainer) : null
    return fallbackOwner && fallback
      ? { range: fallback.cloneRange(), index: fallbackOwner.index }
      : { range: null, index: activeRichIndex.current }
  }

  function addTag() {
    const t = tagDraft?.trim().replace(/^#/, '').trim()
    if (t && !note.tags.includes(t)) onChange({ tags: [...note.tags, t] })
    setTagDraft(null)
  }

  const findMatches: number[] = []
  if (showFind && findQuery.trim()) {
    const q = findQuery.toLowerCase()
    const haystack = note.content.toLowerCase()
    let pos = 0
    while ((pos = haystack.indexOf(q, pos)) !== -1) {
      findMatches.push(pos)
      pos += Math.max(1, q.length)
    }
  }

  function jumpToFind(nextIdx: number) {
    if (!findMatches.length) return
    const wrapped = (nextIdx + findMatches.length) % findMatches.length
    setFindIndex(wrapped)
    const offset = findMatches[wrapped]
    if (note.type === 'MARKDOWN' && !viewing && !checklistMode) {
      const target = [...segments].reverse().find(segment => !segment.filename && segment.offset <= offset)
      const field = target && markdownParts.current.get(target.offset)
      if (field && target) {
        const localStart = offset - target.offset
        field.focus()
        field.setSelectionRange(localStart, localStart + findQuery.length)
      }
    }
  }

  async function shareNote() {
    const text = `${note.title ? `${note.title}\n\n` : ''}${noteMarkdown(note)}`
    if (navigator.share) {
      try {
        await navigator.share({ title: note.title || tr('Sans titre'), text })
        return
      } catch {
        // Fallback to export dialog if cancelled or unsupported
      }
    }
    exportDialog.current?.showModal()
  }

  const effectiveFontStyle = note.fontStyle ?? (editorFont === 'DEFAULT' ? undefined : editorFont)
  const sheetStyle = {
    '--text-size': `${note.paperSize ?? 16}px`,
    '--editor-font': fontStackFor(effectiveFontStyle),
    '--editor-line': String(lineHeightFor(lineSpacing)),
  } as CSSProperties

  const suggestedColor = smartAutoColor && !dismissedAutoColor ? suggestAutoColor(note) : null
  const stats = noteStats(note)
  const formattedDate = new Intl.DateTimeFormat(language(), { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' }).format(note.updatedAt)

  return (
    <main
      className="editor"
      style={noteStyle(note)}
      onPaste={event => {
        const target = event.target
        if (target instanceof HTMLTextAreaElement || findRichOwner(target) || (target instanceof HTMLElement && target.isContentEditable)) return
        if (target instanceof HTMLInputElement && target.className !== 'note-title') return
        if (!external && pasteImagesFromClipboard(event.clipboardData, note.content.length)) {
          event.preventDefault()
          event.stopPropagation()
        }
      }}
      onKeyDown={event => {
        const mod = event.metaKey || event.ctrlKey
        if (!mod) return
        const key = event.key.toLowerCase()
        if (key === 'f') {
          event.preventDefault()
          setShowFind(true)
          return
        }
        if (key === 's') {
          event.preventDefault()
          onFlushSave?.()
          return
        }
        if (note.readOnly) return
        const inTitle = event.target instanceof HTMLInputElement && event.target.className === 'note-title'
        const inBody = event.target instanceof HTMLTextAreaElement || Boolean(findRichOwner(event.target))
        if ((key === 'z' || key === 'y') && (inBody || inTitle)) {
          event.preventDefault()
          restore(event.shiftKey || key === 'y' ? 'redo' : 'undo')
          return
        }
        if (external === 'sticky' || viewing || checklistMode || !inBody) return
        if (key === 'b') {
          event.preventDefault()
          if (editing) format('bold')
          else insertMarkdown(v => '**' + (v || 'texte') + '**')
        } else if (key === 'i' && !event.shiftKey) {
          event.preventDefault()
          if (editing) format('italic')
          else insertMarkdown(v => '*' + (v || 'texte') + '*')
        } else if (key === 'u') {
          event.preventDefault()
          if (editing) format('underline')
          else insertMarkdown(v => '<u>' + (v || 'texte') + '</u>')
        } else if (key === 'k') {
          event.preventDefault()
          openLink()
        } else if (key === 'e' && !editing) {
          event.preventDefault()
          insertMarkdown(v => '`' + (v || 'code') + '`')
        } else if (key === 'x' && event.shiftKey) {
          event.preventDefault()
          if (editing) format('strikeThrough')
          else insertMarkdown(v => '~~' + (v || 'texte') + '~~')
        } else if (key === 'h' && event.shiftKey) {
          event.preventDefault()
          if (editing) format('hiliteColor', '#fff176')
          else insertMarkdown(v => '<mark>' + (v || 'texte') + '</mark>')
        }
      }}
    >
      <header className="topbar editor-bar">
        <IconButton label={tr('Retour aux notes')} onClick={onBack}><ArrowLeft /></IconButton>
        <div className="type-toggle" aria-label={tr('Type de note')}>
          <button
            className={`chip ${note.type === 'SIMPLE' ? 'selected' : ''}`}
            disabled={note.readOnly || !!external}
            onClick={() => setType('SIMPLE')}
            aria-pressed={note.type === 'SIMPLE'}
          >
            Simple
          </button>
          <button
            className={`chip ${note.type === 'MARKDOWN' ? 'selected' : ''}`}
            disabled={note.readOnly || !!external}
            onClick={() => setType('MARKDOWN')}
            aria-pressed={note.type === 'MARKDOWN'}
          >
            MD
          </button>
        </div>
        <div className="toolbar">
          {external && !note.readOnly && <button type="button" className="chip" disabled={!onFlushSave} onClick={onFlushSave}>
            {savesCopy ? local('Exporter la copie', 'Export copy', 'Exportar copia') : tr('Enregistrer')}
          </button>}
          {external !== 'sticky' && <IconButton
            label={checklistMode ? tr('Mode Texte') : tr('Mode Checklist')}
            active={checklistMode}
            onClick={() => { setChecklistMode(!checklistMode); setPreview(false) }}
          >
            <ListChecks />
          </IconButton>}
          {!note.readOnly && !checklistMode && (
            <IconButton label={preview ? tr('Modifier') : tr('Aperçu')} active={preview} onClick={() => setPreview(!preview)}>
              {preview ? <NotebookPen /> : <Eye />}
            </IconButton>
          )}
          {!external && <div className="menu-anchor">
            <IconButton label={tr('Couleur de la note')} active={panel === 'colors'} onClick={() => setPanel(panel === 'colors' ? null : 'colors')}>
              <Palette />
            </IconButton>
            {panel === 'colors' && (
              <div className="dropdown swatches" aria-label={tr('Couleurs')}>
                {(Object.keys(colors) as NoteColor[]).map(color => (
                  <button
                    key={color}
                    aria-label={colorDisplayName(color, colorLabels)}
                    title={colorDisplayName(color, colorLabels)}
                    onClick={() => { onChange({ color }); setPanel(null) }}
                    style={{ background: colors[color][1], color: colors[color][3] }}
                  >
                    {color === note.color && <Check size={19} />}
                  </button>
                ))}
              </div>
            )}
          </div>}
          <div className="menu-anchor">
            <IconButton label={tr('Options de la note')} active={panel === 'menu'} onClick={() => setPanel(panel === 'menu' ? null : 'menu')}>
              <EllipsisVertical />
            </IconButton>
            {panel === 'menu' && (
              <div className="dropdown">
                <button onClick={() => { setShowFind(true); setPanel(null) }}><Search size={17} />{tr('Rechercher dans la note')}</button>
                {canEditImages && <button onClick={() => { setPanel(null); captureImagePosition(); imagePicker.current?.click() }}><ImageIcon size={17} />{tr('Ajouter des images')}</button>}
                {!external && <button onClick={() => { setShowProperties(true); setPanel(null) }}><Info size={17} />{tr('Propriétés de la note')}</button>}
                <button onClick={() => { setShowHistory(true); setPanel(null) }}><History size={17} />{tr('Historique des versions')}</button>
                {!external && <button onClick={() => { onChange({ pinned: !note.pinned }); setPanel(null) }}><Pin size={17} />{note.pinned ? tr('Désépingler') : tr('Épingler')}</button>}
                {onToggleArchive && <button onClick={() => { setPanel(null); onToggleArchive() }}>
                  {note.archived ? <ArchiveRestore size={17} /> : <Archive size={17} />}
                  {note.archived ? tr('Désarchiver') : tr('Archiver')}
                </button>}
                {onToggleVault && <button onClick={() => { onToggleVault(note); setPanel(null) }}>
                  {note.vaulted ? <Unlock size={17} /> : <Lock size={17} />}
                  {note.vaulted ? tr('Sortir du coffre') : tr('Masquer dans le coffre')}
                </button>}
                {onSaveAsTemplate && <button onClick={() => { onSaveAsTemplate(note); setPanel(null) }}><Sparkles size={17} />{tr('Enregistrer comme modèle')}</button>}
                {onDuplicate && <button onClick={() => { onDuplicate(); setPanel(null) }}><Copy size={17} />{tr('Dupliquer la note')}</button>}
                <button onClick={() => { void shareNote(); setPanel(null) }}><Share2 size={17} />{tr('Partager')}</button>
                <button onClick={() => { exportDialog.current?.showModal(); setPanel(null) }}><Download size={18} />{tr('Exporter')}</button>
                {onCopyToStorage && <button onClick={() => { onCopyToStorage(); setPanel(null) }}><FolderOpen size={18} />{tr('Copier vers le dossier synchronisé')}</button>}
                {onTrash && <button className="danger" onClick={() => { setPanel(null); onTrash() }}><Trash2 size={18} />{tr('Supprimer la note')}</button>}
              </div>
            )}
          </div>
        </div>
      </header>

      {external && <p className="linked-source-status">
        {external === 'sticky' ? 'Simple Sticky Notes' : 'Markor'}
        {note.readOnly && ` · ${tr('Lecture seule')}`}
      </p>}
      {sourceStatus && <p className="storage-error" role="status">{sourceStatus}</p>}

      {showFind && (
        <div className="find-bar">
          <Search size={16} />
          <input
            autoFocus
            type="search"
            placeholder={tr('Rechercher dans la note')}
            value={findQuery}
            onChange={event => { setFindQuery(event.target.value); setFindIndex(0) }}
            onKeyDown={event => { if (event.key === 'Enter') jumpToFind(findIndex + 1) }}
          />
          <span className="find-count">{findMatches.length ? `${findIndex + 1}/${findMatches.length}` : '0/0'}</span>
          <button type="button" className="icon-button" aria-label="Previous" onClick={() => jumpToFind(findIndex - 1)}><ChevronUp size={16} /></button>
          <button type="button" className="icon-button" aria-label="Next" onClick={() => jumpToFind(findIndex + 1)}><ChevronDown size={16} /></button>
          <button type="button" className="icon-button" aria-label={tr('Fermer')} onClick={() => setShowFind(false)}><X size={16} /></button>
        </div>
      )}

      <div
        className={`editor-sheet${isDragOver ? ' drag-over' : ''}`}
        style={sheetStyle}
        onDragEnter={event => {
          if (external || viewing || checklistMode || note.readOnly) return
          if (!Array.from(event.dataTransfer?.types ?? []).includes('Files')) return
          event.preventDefault()
          dragDepth.current += 1
          setIsDragOver(true)
        }}
        onDragOver={event => {
          if (external || viewing || checklistMode || note.readOnly) return
          if (!Array.from(event.dataTransfer?.types ?? []).includes('Files')) return
          event.preventDefault()
          if (event.dataTransfer) event.dataTransfer.dropEffect = 'copy'
        }}
        onDragLeave={() => {
          if (!isDragOver) return
          dragDepth.current = Math.max(0, dragDepth.current - 1)
          if (dragDepth.current === 0) setIsDragOver(false)
        }}
        onDrop={event => {
          dragDepth.current = 0
          setIsDragOver(false)
          if (external || viewing || checklistMode || note.readOnly) return
          const files = clipboardImageFiles(event.dataTransfer)
          if (!files.length) return
          event.preventDefault()
          event.stopPropagation()
          const targetOffset = event.target instanceof HTMLTextAreaElement
            ? Number(event.target.dataset.offset ?? 0) + event.target.selectionStart
            : markdownRange()[0]
          const richDrop = editing ? dropCaretRange(event.clientX, event.clientY) : null
          insertImageFiles(files, richDrop?.range ?? null, targetOffset, richDrop?.index)
        }}
      >
        {isDragOver && <div className="editor-drop-banner">{tr('Déposer pour insérer l’image')}</div>}
        <input
          className="note-title"
          aria-label={tr('Titre')}
          placeholder={tr('Titre')}
          value={note.title}
          readOnly={note.readOnly || external === 'markdown'}
          onChange={event => update({ title: event.target.value })}
        />

        <div className="chips editor-tags">
          {note.tags.map(t => (
            <button
              key={t}
              className="chip"
              aria-label={`${local('Retirer le tag', 'Remove tag', 'Quitar etiqueta')} ${t}`}
              disabled={note.readOnly}
              onClick={() => onChange({ tags: note.tags.filter(value => value !== t) })}
            >
              #{t}<X size={13} />
            </button>
          ))}
          {!external && !note.readOnly && (tagDraft === null ? (
            <button className="chip" onClick={() => setTagDraft('')}><Plus size={14} />Tag</button>
          ) : (
            <form onSubmit={event => { event.preventDefault(); addTag() }}>
              <input autoFocus aria-label={tr('Nouveau tag')} value={tagDraft} onChange={event => setTagDraft(event.target.value)} onBlur={addTag} />
            </form>
          ))}
          {suggestedColor && (
            <button
              type="button"
              className="chip suggested-color-chip"
              style={{ background: colors[suggestedColor][1], color: colors[suggestedColor][3] }}
              onClick={() => { onChange({ color: suggestedColor }); setDismissedAutoColor(true) }}
            >
              <Sparkles size={13} />{tr('Appliquer la couleur conseillée')} ({colorDisplayName(suggestedColor, colorLabels)})
            </button>
          )}
        </div>

        {checklistMode ? (
          <ChecklistEditor
            content={note.content}
            type={note.type}
            readOnly={note.readOnly}
            onChange={nextContent => update({ content: nextContent, html: note.type === 'SIMPLE' ? null : note.html })}
          />
        ) : viewing ? (
          <div
            ref={note.type === 'SIMPLE' ? richPreviewRef : undefined}
            className="note-body markdown-preview"
            aria-label={tr('Aperçu de la note')}
            onClick={event => {
              const targetEl = event.target instanceof Element ? event.target : null
              const copyBtn = targetEl?.closest<HTMLButtonElement>('button[data-copy-code]')
              if (copyBtn) {
                const codeText = copyBtn.closest('.code-block-wrap')?.querySelector('pre code')?.textContent ?? ''
                if (codeText) {
                  void navigator.clipboard?.writeText(codeText).then(() => {
                    copyBtn.textContent = tr('Code copié')
                    window.setTimeout(() => { copyBtn.textContent = tr('Copier le code') }, 1500)
                  }).catch(() => {})
                }
                return
              }
              const internalAnchor = targetEl?.closest<HTMLAnchorElement>('a[data-plume-note], a[href^="plume://"]')
              if (internalAnchor) {
                event.preventDefault()
                const href = internalAnchor.getAttribute('href') ?? ''
                openPlumeHref(href)
                return
              }
              if (openInlineImage(event.target)) return
              if (note.readOnly || note.type !== 'MARKDOWN' || !(event.target instanceof HTMLInputElement) || event.target.dataset.task === undefined) return
              update({ content: changeMarkdownTask(note.content, Number(event.target.dataset.task), event.target.checked) })
            }}
            dangerouslySetInnerHTML={{
              __html: note.type === 'MARKDOWN'
                ? previewMarkdown(note.content, imageUrls, note.readOnly, widths, new Set(linkableNotes.map(n => n.id)))
                : sanitize(linkifyHtmlTextNodes(
                  sanitize((note.content === initialSourceContent.current ? sourcePreviewHtml : undefined) ?? note.html ?? escapeHtml(note.content).replaceAll('\n', '<br>')),
                )),
            }}
          />
        ) : note.type === 'MARKDOWN' ? (
          <div className={segments.length > 1 ? 'markdown-parts' : undefined}>
            {segments.map((segment, index) => {
              if (segment.filename) {
                const image = note.images?.find(item => item.filename === segment.filename)
                return (
                  <WordImageBlock
                    key={`${segment.filename}_${segment.offset}`}
                    image={image}
                    url={imageUrls[segment.filename]}
                    widthPercent={widths[segment.filename] ?? 92}
                    readOnly={note.readOnly}
                    onResize={width => image && resizeImage(image, width)}
                    onShiftDown={() => shiftImageDown(segment.offset)}
                    onOpenViewer={() => image && setOpenImage({ id: image.id })}
                    onDelete={() => image && deleteImage(image)}
                    onCopy={() => image && void copyImageToClipboard(image)}
                    onCut={() => image && void copyImageToClipboard(image, true)}
                    onPasteClipboard={data => !external && pasteImagesFromClipboard(data, segment.offset + segment.text.length)}
                  />
                )
              }
              return (
                <textarea
                  key={index}
                  ref={element => {
                    if (element) markdownParts.current.set(segment.offset, element)
                    else markdownParts.current.delete(segment.offset)
                  }}
                  data-offset={segment.offset}
                  rows={Math.max(1, segment.text.split('\n').length)}
                  onFocus={event => { markdown.current = event.currentTarget }}
                  className={segments.length === 1 ? 'note-body markdown-editor' : 'markdown-segment'}
                  aria-label={index === 0 ? tr('Contenu Markdown') : tr('Suite du contenu Markdown')}
                  placeholder={tr('Écrivez votre note…')}
                  value={segment.text}
                  onKeyDown={event => {
                    if (event.key === 'Enter' && !event.shiftKey && !event.ctrlKey && !event.metaKey && !event.altKey) {
                      const localCaret = event.currentTarget.selectionStart
                      const absCaret = segment.offset + localCaret
                      const continued = applyMarkdownListEnter(note.content, absCaret)
                      if (continued) {
                        event.preventDefault()
                        pendingCaret.current = continued.caret
                        update({ content: continued.text })
                      }
                    }
                  }}
                  onClick={event => detectMarkdownLink(event.currentTarget, true, event.metaKey || event.ctrlKey)}
                  onKeyUp={event => detectMarkdownLink(event.currentTarget, false, false)}
                  onChange={event => update({
                    content: note.content.slice(0, segment.offset) +
                      event.target.value +
                      (segments[index + 1]?.filename && event.target.value && !event.target.value.endsWith('\n') ? '\n' : '') +
                      note.content.slice(segment.offset + segment.text.length),
                  })}
                  onPaste={event => {
                    event.stopPropagation()
                    const offset = segment.offset + event.currentTarget.selectionStart
                    if (!external && pasteImagesFromClipboard(event.clipboardData, offset)) {
                      event.preventDefault()
                    }
                  }}
                />
              )
            })}
          </div>
        ) : (
          <div className={simpleSegs.length > 1 ? 'rich-parts' : undefined}>
            {simpleSegs.map((segment, index) => {
              if (segment.filename) {
                const image = note.images?.find(item => item.filename === segment.filename)
                return (
                  <WordImageBlock
                    key={`${segment.filename}_${index}`}
                    image={image}
                    url={imageUrls[segment.filename]}
                    widthPercent={widths[segment.filename] ?? 92}
                    readOnly={note.readOnly}
                    onResize={width => image && resizeImage(image, width)}
                    onShiftDown={() => shiftSimpleImageDown(index)}
                    onOpenViewer={() => image && setOpenImage({ id: image.id })}
                    onDelete={() => image && deleteImage(image)}
                    onCopy={() => image && void copyImageToClipboard(image)}
                    onCut={() => image && void copyImageToClipboard(image, true)}
                    onPasteClipboard={data => !external && pasteImagesFromClipboard(data, undefined, index, index)}
                  />
                )
              }
              return (
                <div
                  key={`rich_${index}`}
                  ref={element => {
                    if (element) richParts.current.set(index, element)
                    else richParts.current.delete(index)
                  }}
                  className={simpleSegs.length === 1 ? 'note-body rich-editor' : 'rich-segment rich-editor'}
                  role="textbox"
                  aria-label={index === 0 ? tr('Contenu de la note') : tr('Suite du contenu Markdown')}
                  aria-multiline="true"
                  contentEditable={external === 'sticky' ? 'plaintext-only' : true}
                  suppressContentEditableWarning
                  data-placeholder={index === 0 ? tr('Écrivez votre note…') : undefined}
                  onFocus={() => { activeRichIndex.current = index }}
                  onClick={event => {
                    if (event.target instanceof HTMLInputElement && event.target.type === 'checkbox') {
                      event.target.toggleAttribute('checked', event.target.checked)
                      recordRichText()
                      return
                    }
                    if (detectRichLink(event.target, true, event.metaKey || event.ctrlKey)) {
                      event.preventDefault()
                    }
                  }}
                  onKeyUp={() => {
                    const anchor = window.getSelection()?.anchorNode
                    detectRichLink(anchor instanceof Element ? anchor : anchor?.parentElement ?? null, false, false)
                  }}
                  onInput={() => recordRichText()}
                  onPaste={event => {
                    event.stopPropagation()
                    if (!external && pasteImagesFromClipboard(event.clipboardData, undefined, index)) {
                      event.preventDefault()
                      return
                    }
                    if (!smartPaste) {
                      event.preventDefault()
                      document.execCommand('insertText', false, event.clipboardData.getData('text/plain'))
                      recordRichText()
                      return
                    }
                    const html = event.clipboardData.getData('text/html')
                    const plain = event.clipboardData.getData('text/plain')
                    if (html) {
                      event.preventDefault()
                      document.execCommand('insertHTML', false, sanitize(html))
                    } else if (plain && hasRawUrl(plain)) {
                      event.preventDefault()
                      document.execCommand('insertHTML', false, sanitize(linkifyPlainTextToHtml(plain)))
                    } else {
                      event.preventDefault()
                      document.execCommand('insertText', false, plain)
                    }
                    recordRichText()
                  }}
                />
              )
            })}
          </div>
        )}

        {(!note.readOnly || !!note.images?.length) && (
          <NoteImages
            images={note.images ?? []}
            onError={onError}
            pickerRef={imagePicker}
            inlineFiles={placedFiles}
            onBeforePick={captureImagePosition}
            openRequest={openImage}
            onResize={!canEditImages ? undefined : resizeImage}
            onAdd={!canEditImages ? undefined : added => placeImages(added, [...(currentRevision.current.images ?? []), ...added])}
            onDelete={!canEditImages ? undefined : deleteImage}
            onInsert={!canEditImages ? undefined : image => {
              captureImagePosition()
              placeImages([image], currentRevision.current.images ?? [])
            }}
          />
        )}

        <footer className="editor-stats-footer">
          {formattedDate} · {stats.words} {tr('Mots').toLowerCase()} · {stats.chars} {tr('Caractères').toLowerCase()}
        </footer>
      </div>

      {!viewing && !checklistMode && activeLink && (
        <div className="editor-link-bar" role="region" aria-label={tr('Adresse du lien')}>
          <Link size={16} aria-hidden="true" />
          <div className="editor-link-meta">
            {activeLink.label && activeLink.label !== activeLink.href && (
              <strong>{activeLink.label}</strong>
            )}
            <span>{activeLink.href}</span>
          </div>
          {activeLink.href.startsWith('plume://') ? (
            <button type="button" className="chip editor-link-open" onClick={() => openPlumeHref(activeLink.href)}>
              <ExternalLink size={14} />
              {tr('Ouvrir')}
            </button>
          ) : (
            <a
              className="chip editor-link-open"
              href={activeLink.href}
              target="_blank"
              rel="noopener noreferrer"
            >
              <ExternalLink size={14} />
              {tr('Ouvrir')}
            </a>
          )}
          <button
            type="button"
            className="icon-button"
            aria-label={tr('Modifier le lien')}
            title={tr('Modifier le lien')}
            onClick={() => openLink(activeLink)}
          >
            <Pencil size={16} />
          </button>
          <button
            type="button"
            className="icon-button"
            aria-label={linkCopied ? tr('Lien copié') : tr('Copier le lien')}
            title={linkCopied ? tr('Lien copié') : tr('Copier le lien')}
            onClick={() => {
              void navigator.clipboard?.writeText(activeLink.href).then(() => {
                setLinkCopied(true)
                window.setTimeout(() => setLinkCopied(false), 1500)
              }).catch(() => {})
            }}
          >
            {linkCopied ? <Check size={16} /> : <Copy size={16} />}
          </button>
          <button
            type="button"
            className="icon-button"
            aria-label={tr('Fermer')}
            title={tr('Fermer')}
            onClick={() => setActiveLink(null)}
          >
            <X size={16} />
          </button>
        </div>
      )}

      {external !== 'sticky' && !viewing && !checklistMode && (
        <div className="format-toolbar" aria-label={tr('Mise en forme')}>
          <button aria-label={tr('Annuler la modification')} title={tr('Annuler')} disabled={!history.current.undo.length} onClick={() => restore('undo')}><Undo2 size={19} /></button>
          <button aria-label={tr('Rétablir la modification')} title={tr('Rétablir')} disabled={!history.current.redo.length} onClick={() => restore('redo')}><Redo2 size={19} /></button>
          {([
            [tr('Gras'), 'bold', Bold, '**', '**'],
            [tr('Italique'), 'italic', Italic, '*', '*'],
            [tr('Souligné'), 'underline', Underline, '<u>', '</u>'],
            [tr('Barré'), 'strikeThrough', Strikethrough, '~~', '~~'],
            [tr('Titre de section'), 'formatBlock', Heading, '## ', ''],
            [tr('Liste à puces'), 'insertUnorderedList', ListChecks, '- ', ''],
            [tr('Liste numérotée'), 'insertOrderedList', ListOrdered, '1. ', ''],
            [tr('Citation'), 'formatBlock', Quote, '> ', ''],
          ] as const).map(([label, command, Icon, pre, post]) => (
            <button
              key={label}
              aria-label={label}
              title={label}
              onMouseDown={event => event.preventDefault()}
              onClick={() => editing
                ? format(command, command === 'formatBlock' ? (pre === '## ' ? 'h2' : 'blockquote') : undefined)
                : post ? insertMarkdown(value => pre + (value || 'texte') + post) : formatLines((line, index) => (pre === '1. ' ? `${index + 1}. ` : pre) + line)}
            >
              <Icon size={19} />
            </button>
          ))}
          <label className="format-size">
            <Type size={18} />
            <select aria-label={tr('Taille du texte')} value={note.paperSize ?? 16} onChange={event => update({ paperSize: Number(event.target.value) })}>
              {[14, 16, 18, 20, 24].map(size => <option key={size} value={size}>{size}</option>)}
            </select>
          </label>
          <button aria-label={tr('Indenter')} title={tr('Indenter')} onMouseDown={event => event.preventDefault()} onClick={() => editing ? format('indent') : formatLines(line => '  ' + line)}><IndentIncrease size={19} /></button>
          <button aria-label={tr('Désindenter')} title={tr('Désindenter')} onMouseDown={event => event.preventDefault()} onClick={() => editing ? format('outdent') : formatLines(line => line.replace(/^ {1,4}/, ''))}><IndentDecrease size={19} /></button>
          <button
            aria-label="Checklist"
            title="Checklist"
            onMouseDown={event => event.preventDefault()}
            onClick={() => editing
              ? format('insertHTML', '<div><input type="checkbox" contenteditable="false"> ' + tr('Tâche') + '</div>')
              : formatLines(line => '- [ ] ' + (line || tr('Tâche')))}
          >
            <Check size={19} />
          </button>
          {!external && <button
            aria-label={local('Image au curseur', 'Image at cursor', 'Imagen en el cursor')}
            title={local('Image au curseur', 'Image at cursor', 'Imagen en el cursor')}
            onMouseDown={event => event.preventDefault()}
            onClick={() => { captureImagePosition(); imagePicker.current?.click() }}
          >
            <ImageIcon size={19} />
          </button>}
          <button
            aria-label={activeLink ? tr('Modifier le lien') : tr('Insérer un lien')}
            title={activeLink ? tr('Modifier le lien') : tr('Insérer un lien')}
            className={activeLink ? 'active' : undefined}
            onMouseDown={event => event.preventDefault()}
            onClick={() => openLink()}
          >
            <Link size={19} />
          </button>
          <button
            aria-label={tr('Code en ligne')}
            title={tr('Code en ligne')}
            onMouseDown={event => event.preventDefault()}
            onClick={() => editing ? insertRichCode(false) : insertMarkdown(value => '`' + (value || 'code') + '`')}
          >
            <Code size={17} />
          </button>
          <button
            aria-label={tr('Bloc de code')}
            title={tr('Bloc de code')}
            onMouseDown={event => event.preventDefault()}
            onClick={() => editing ? insertRichCode(true) : insertMarkdown(value => '\n```\n' + value + '\n```\n')}
          >
            <Braces size={18} />
          </button>
          <button
            aria-label={activeTableRange || hasActiveHtmlTable ? tr('Tableau') : tr('Tableau')}
            title={activeTableRange || hasActiveHtmlTable ? tr('Tableau') : tr('Tableau')}
            className={activeTableRange || hasActiveHtmlTable ? 'active' : undefined}
            onMouseDown={event => event.preventDefault()}
            onClick={insertEmptyTableInstant}
          >
            <Table2 size={19} />
          </button>
          {(activeTableRange || hasActiveHtmlTable) && (
            <>
              <button
                aria-label={tr('Ajouter une ligne')}
                title={tr('Ajouter une ligne')}
                onMouseDown={event => event.preventDefault()}
                onClick={() => mutateActiveTable('add-row')}
              >
                <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M4 4h16v8H4zM4 8h16M9.3 4v8M14.7 4v8M12 15v6M9 18h6" />
                </svg>
              </button>
              <button
                aria-label={tr('Ajouter une colonne')}
                title={tr('Ajouter une colonne')}
                onMouseDown={event => event.preventDefault()}
                onClick={() => mutateActiveTable('add-col')}
              >
                <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M4 4h8v16H4zM8 4v16M4 9.3h8M4 14.7h8M15 12h6M18 9v6" />
                </svg>
              </button>
              <button
                aria-label={tr('Retirer une ligne')}
                title={tr('Retirer une ligne')}
                onMouseDown={event => event.preventDefault()}
                onClick={() => mutateActiveTable('del-row')}
              >
                <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M4 6h16v5H4zM9.3 6v5M14.7 6v5M9.5 15.5l5 5M14.5 15.5l-5 5" />
                </svg>
              </button>
              <button
                aria-label={tr('Retirer une colonne')}
                title={tr('Retirer une colonne')}
                onMouseDown={event => event.preventDefault()}
                onClick={() => mutateActiveTable('del-col')}
              >
                <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M6 4h5v16H6zM6 9.3h5M6 14.7h5M15.5 9.5l5 5M20.5 9.5l-5 5" />
                </svg>
              </button>
              <button
                aria-label={tr('Supprimer le tableau')}
                title={tr('Supprimer le tableau')}
                onMouseDown={event => event.preventDefault()}
                onClick={() => mutateActiveTable('del-table')}
              >
                <Trash2 size={18} />
              </button>
            </>
          )}
          {editing && (
            <label className="format-color" title={tr('Couleur du texte')}>
              <Palette size={18} />
              <input
                aria-label={tr('Couleur du texte')}
                type="color"
                defaultValue="#c14e22"
                onPointerDown={() => {
                  const current = window.getSelection()
                  const candidate = current?.rangeCount ? current.getRangeAt(0) : null
                  const owner = candidate ? findRichOwner(candidate.commonAncestorContainer) : null
                  selection.current = owner && candidate ? { range: candidate.cloneRange(), index: owner.index } : null
                }}
                onChange={event => {
                  const saved = selection.current
                  const surface = (saved && richParts.current.get(saved.index)) ?? activeRich()
                  if (saved && surface?.contains(saved.range.commonAncestorContainer)) {
                    surface.focus()
                    const current = window.getSelection()
                    current?.removeAllRanges()
                    current?.addRange(saved.range)
                  }
                  format('foreColor', event.target.value)
                }}
              />
            </label>
          )}
          {editing && (
            <button aria-label={tr('Effacer le formatage')} title={tr('Effacer le formatage')} onMouseDown={event => event.preventDefault()} onClick={() => format('removeFormat')}><Eraser size={19} /></button>
          )}
          <button
            aria-label={tr('Plus d’outils')}
            title={tr('Plus d’outils')}
            className={showMoreTools ? 'active' : undefined}
            aria-expanded={showMoreTools}
            onMouseDown={event => event.preventDefault()}
            onClick={() => setShowMoreTools(v => !v)}
          >
            <MoreHorizontal size={19} />
          </button>
        </div>
      )}
      {external !== 'sticky' && !viewing && !checklistMode && showMoreTools && (
        <div className="format-toolbar-drawer" aria-label={tr('Plus d’outils')}>
          <button type="button" onMouseDown={event => event.preventDefault()} onClick={insertEmptyTableInstant}>
            <Table2 size={16} />{tr('Tableau')}
          </button>
          <button type="button" onMouseDown={event => event.preventDefault()} onClick={() => editing ? format('insertHorizontalRule') : insertMarkdown(() => '\n---\n')}>
            <Minus size={16} />{tr('Séparateur')}
          </button>
          <button
            type="button"
            onMouseDown={event => event.preventDefault()}
            onClick={() => {
              const value = new Intl.DateTimeFormat(language(), { dateStyle: 'medium', timeStyle: 'short' }).format(new Date())
              if (editing) format('insertText', value)
              else insertMarkdown(() => value)
            }}
          >
            <Clock3 size={16} />{tr('Insérer la date et l’heure')}
          </button>
          <button
            type="button"
            onMouseDown={event => event.preventDefault()}
            onClick={() => editing ? format('hiliteColor', '#fff176') : insertMarkdown(value => '<mark>' + (value || 'texte') + '</mark>')}
          >
            <Highlighter size={16} />{tr('Surligner')}
          </button>
        </div>
      )}

      <dialog ref={exportDialog} className="setting-card templates-dialog" aria-label={tr('Exporter la note')}>
        <div className="modal-header">
          <h2>{tr('Exporter la note')}</h2>
          <button type="button" className="icon-button" aria-label={tr('Fermer')} onClick={() => exportDialog.current?.close()}>
            <X size={18} />
          </button>
        </div>
        <div className="template-list">
          {([['md', 'Markdown (.md)'], ['rtf', tr('Document RTF (.rtf)')], ['html', tr('Page HTML (.html)')], ['pdf', tr('PDF · Imprimer ou enregistrer')],
            ['txt', tr('Texte brut (.txt)')], ['zip', tr('Archive ZIP avec les images')]] as [ExportFormat, string][]).map(([fmt, label]) => (
            <button
              key={fmt}
              className="chip"
              onClick={() => {
                exportDialog.current?.close()
                void exportNote(note, fmt, document.documentElement.lang).catch(error =>
                  onError(error instanceof Error ? tr(error.message) : tr('Export impossible.')))
              }}
            >
              {label}
            </button>
          ))}
        </div>
      </dialog>

      {linkDraft !== null && (
        <div className="comparison-backdrop" onClick={closeLinkModal}>
          <form className="setting-card storage-fields comparison" onClick={event => event.stopPropagation()} onSubmit={event => { event.preventDefault(); insertLink() }}>
            <h2>{editingLinkTarget?.isExisting ? tr('Modifier le lien') : tr('Insérer un lien')}</h2>
            <div className="chips">
              <button type="button" className={`chip ${linkTab === 'web' ? 'selected' : ''}`} onClick={() => setLinkTab('web')}>{tr('Web / URL')}</button>
              <button type="button" className={`chip ${linkTab === 'note' ? 'selected' : ''}`} onClick={() => setLinkTab('note')}>{tr('Note / Section')}</button>
            </div>
            {linkTab === 'web' ? (
              <>
                <label>{tr('Texte du lien')}<input value={linkLabel} onChange={event => setLinkLabel(event.target.value)} /></label>
                <label>
                  {tr('Adresse du lien')}
                  <input
                    autoFocus
                    type="text"
                    inputMode="url"
                    required
                    placeholder={tr('Adresse (ex. google.com)')}
                    value={linkDraft}
                    onChange={event => setLinkDraft(event.target.value)}
                  />
                </label>
              </>
            ) : (
              <>
                <label>
                  {tr('Rechercher des notes')}
                  <input
                    autoFocus
                    type="search"
                    placeholder={tr('Rechercher des notes…')}
                    value={linkPickerQuery}
                    onChange={event => setLinkPickerQuery(event.target.value)}
                  />
                </label>
                <div className="link-picker-list">
                  {linkableNotes
                    .filter(candidate => {
                      const q = linkPickerQuery.trim().toLowerCase()
                      if (!q) return true
                      return (candidate.title || '').toLowerCase().includes(q) || candidate.content.toLowerCase().includes(q)
                    })
                    .slice(0, 30)
                    .map(candidate => {
                      const headings = extractHeadings(candidate.content)
                      const label = candidate.title.trim() || tr('Sans titre')
                      return (
                        <div key={candidate.id} className="link-picker-list">
                          <button
                            type="button"
                            className="link-picker-item"
                            onClick={() => {
                              setLinkDraft(buildInternalPlumeLink(candidate.id))
                              setLinkLabel(label)
                              setLinkTab('web')
                            }}
                          >
                            <strong>{candidate.id === note.id ? `${label} (${local('cette note', 'this note', 'esta nota')})` : label}</strong>
                          </button>
                          {headings.map(h => (
                            <button
                              key={`${candidate.id}_${h.slug}`}
                              type="button"
                              className="link-picker-item link-picker-heading"
                              onClick={() => {
                                setLinkDraft(buildInternalPlumeLink(candidate.id, h.slug))
                                setLinkLabel(`${label} § ${h.text}`)
                                setLinkTab('web')
                              }}
                            >
                              {'#'.repeat(Math.min(3, h.level))} {h.text}
                            </button>
                          ))}
                        </div>
                      )
                    })}
                </div>
              </>
            )}
            <div className="setting-actions">
              {linkTab === 'web' && <button className="soft-button">{editingLinkTarget?.isExisting ? tr('Appliquer') : tr('Insérer')}</button>}
              {editingLinkTarget?.canRemove && (
                <button className="chip danger" type="button" onClick={removeActiveLink}>{tr('Retirer le lien')}</button>
              )}
              <button className="chip" type="button" onClick={closeLinkModal}>{tr('Annuler')}</button>
            </div>
          </form>
        </div>
      )}

      {showProperties && (
        <div className="comparison-backdrop" onClick={() => setShowProperties(false)}>
          <section className="setting-card comparison" role="dialog" aria-modal="true" aria-label={tr('Propriétés de la note')} onClick={event => event.stopPropagation()}>
            <div className="modal-header">
              <h2>{tr('Propriétés de la note')}</h2>
              <button type="button" className="icon-button" aria-label={tr('Fermer')} onClick={() => setShowProperties(false)}><X size={18} /></button>
            </div>
            <label className="sort-field">
              {tr('Police de l’éditeur')}
              <select
                value={note.fontStyle ?? 'DEFAULT'}
                onChange={event => {
                  const val = event.target.value
                  onChange({ fontStyle: val === 'DEFAULT' ? undefined : (val as FontStyle) })
                }}
              >
                <option value="DEFAULT">{tr('Défaut')}</option>
                <option value="SANS">{tr('Moderne')}</option>
                <option value="SERIF">{tr('Éditorial')}</option>
                <option value="MONO">{tr('Monospace')}</option>
              </select>
            </label>
            <label className="sort-field">
              {tr('Taille du texte')}
              <select value={note.paperSize ?? 16} onChange={event => update({ paperSize: Number(event.target.value) })}>
                {[14, 16, 18, 20, 24].map(size => <option key={size} value={size}>{size} px</option>)}
              </select>
            </label>
            <label className="sort-field">
              <input type="checkbox" checked={Boolean(note.readOnly)} onChange={event => onChange({ readOnly: event.target.checked })} />
              {tr('Lecture seule')}
            </label>
            <div className="stats-grid">
              <div><span>{tr('Mots')}</span><strong>{stats.words}</strong></div>
              <div><span>{tr('Lignes')}</span><strong>{stats.lines}</strong></div>
              <div><span>{tr('Caractères')}</span><strong>{stats.chars}</strong></div>
              <div><span>{tr('Mode')}</span><strong>{note.type}</strong></div>
              <div><span>{tr('Statut')}</span><strong>{note.connection ? tr('Synchronisée') : tr('Locale')}</strong></div>
              <div><span>{tr('Créée le')}</span><strong>{new Intl.DateTimeFormat(language(), { dateStyle: 'medium', timeStyle: 'short' }).format(note.createdAt)}</strong></div>
              <div><span>{tr('Modifiée le')}</span><strong>{formattedDate}</strong></div>
              {note.connection?.filename && <div><span>File</span><strong>{note.connection.filename}</strong></div>}
            </div>
          </section>
        </div>
      )}

      {showHistory && (
        <div className="comparison-backdrop" onClick={() => setShowHistory(false)}>
          <section className="setting-card comparison" role="dialog" aria-modal="true" aria-label={tr('Historique des versions')} onClick={event => event.stopPropagation()}>
            <div className="modal-header">
              <h2>{tr('Historique des versions')}</h2>
              <button type="button" className="icon-button" aria-label={tr('Fermer')} onClick={() => setShowHistory(false)}><X size={18} /></button>
            </div>
            {!(note.revisions?.length) ? (
              <p className="subtle">{tr('Aucune version enregistrée pour cette note.')}</p>
            ) : (
              <div className="vault-list">
                {note.revisions.map(rev => (
                  <article key={rev.id} className="vault-item">
                    <div className="vault-item-main">
                      <strong>{new Intl.DateTimeFormat(language(), { dateStyle: 'short', timeStyle: 'short' }).format(rev.createdAt)} — {rev.title || tr('Sans titre')}</strong>
                      <p>{rev.content.slice(0, 120)}</p>
                    </div>
                    <button
                      type="button"
                      className="chip"
                      onClick={() => {
                        onChange({ title: rev.title, content: rev.content, html: rev.html })
                        if (note.type === 'SIMPLE') setRichStructureVersion(v => v + 1)
                        setShowHistory(false)
                      }}
                    >
                      {tr('Restaurer')}
                    </button>
                  </article>
                ))}
              </div>
            )}
          </section>
        </div>
      )}
    </main>
  )
}
