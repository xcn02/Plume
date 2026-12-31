import { useEffect, useRef, useState, type CSSProperties } from 'react'
import {
  Archive, ArchiveRestore, ArrowLeft, Bell, BellRing, Bold, Braces, Check, ChevronDown, ChevronUp, Clock3, Code, Copy, Download,
  EllipsisVertical, Eraser, ExternalLink, Eye, FileText, FolderOpen, Hash, Heading, Highlighter, History,
  Image as ImageIcon, IndentDecrease, IndentIncrease, Info, Italic, Link, List, ListChecks,
  ListOrdered, Lock, MessageSquareQuote, Mic, Minus, MoreHorizontal, Music, NotebookPen, Palette, PenTool, Pencil, Pin, Plus,
  Quote, Redo2, Search, Share2, Sparkles, Strikethrough, Table2, Trash2, Type, Underline, Undo2, Unlock, X,
} from 'lucide-react'
import { BlockEditor, type BlockEditorHandle, type BlockLinkDraft, type BlockSelectionState } from './BlockEditor'
import { ChecklistEditor } from './ChecklistEditor'
import { DrawingEditorModal } from './DrawingEditorModal'
import { NoteImages } from './NoteImages'
import { VoiceRecordingModal } from './VoiceRecordingModal'
import { WordImageBlock } from './WordImageBlock'
import { decodeDrawing, makeDrawingAttachment, type DrawingDocument } from './drawing'
import { exportNote, type ExportFormat } from './backup'
import {
  PLUME_DOCUMENT_SCHEMA_VERSION,
  documentToMarkdown,
  documentToPlainText,
  documentToPreviewHtml,
  markdownToDocument,
  normalizeDocument,
  resolveBlockIdInDocument,
  type PlumeDocument,
} from './blockDocument'
import { changeMarkdownTask, previewMarkdown } from './checklist'
import {
  applyMarkdownListEnter, buildInternalPlumeLink, extractNoteHeadings,
  parseGfmTableAt, parseInternalPlumeLink, serializeGfmTable,
} from './editorExtras'
import {
  clipboardImageFiles, imageMarker, imageSegments, insertImageLines, makeAudio, makeImage,
  type NoteAttachment, type NoteImage,
} from './images'
import {
  findBareDomainTokenAt, findMarkdownOrRawLinkAt, normalizeUserLinkInput, normalizeWebUrl,
} from './linkUtils'
import { language, local, tr } from './locale'
import {
  colors, normalizeSearchText, noteDocument, noteMarkdown, type FontStyle, type Note, type NoteColor, type NoteRevision,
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
  drawingEnabled?: boolean
  voiceEnabled?: boolean
  tasksEnabled?: boolean
  startInChecklist?: boolean
  startInDrawing?: boolean
  startInVoice?: boolean
  initialSectionSlug?: string
  external?: 'sticky' | 'markdown'
  sourceStatus?: string
  savesCopy?: boolean
  sourcePreviewHtml?: string
  onBack: () => void
  onChange: (changes: Partial<Note>) => void
  onTrash?: () => void
  onToggleArchive?: () => void
  linkableNotes?: Note[]
  onOpenNoteById?: (id: string, slug?: string) => boolean
  onDuplicate?: () => void
  onSaveAsTemplate?: (note: Note) => void
  onToggleVault?: (note: Note) => void
  onCopyToStorage?: () => void
  onFlushSave?: () => void
  onError: (message: string) => void
}

function IconButton({ label, children, onClick, active = false, disabled = false }: { label: string; children: React.ReactNode; onClick: () => void; active?: boolean; disabled?: boolean }) {
  return <button type="button" className={`icon-button ${active ? 'active' : ''}`} aria-label={label} title={label} disabled={disabled} onClick={onClick}>{children}</button>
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
  drawingEnabled = true,
  voiceEnabled = true,
  tasksEnabled = true,
  startInChecklist = false,
  startInDrawing = false,
  startInVoice = false,
  initialSectionSlug,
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
    const urls = Object.fromEntries((note.images ?? []).flatMap(attachment =>
      attachment.blob ? [[attachment.filename, URL.createObjectURL(attachment.blob)]] : []))
    setImageUrls(urls)
    return () => Object.values(urls).forEach(url => URL.revokeObjectURL(url))
  }, [note.images])

  const [preview, setPreview] = useState(Boolean(sourcePreviewHtml))
  const [markdownSourceMode, setMarkdownSourceMode] = useState(
    () => !external && note.type === 'MARKDOWN' && !(startInChecklist && !initialSectionSlug),
  )
  const [checklistMode, setChecklistMode] = useState(startInChecklist && !initialSectionSlug)
  const [panel, setPanel] = useState<'colors' | 'menu' | 'reminder' | null>(null)
  const [reminderCustom, setReminderCustom] = useState('')
  const [menuInsertOpen, setMenuInsertOpen] = useState(false)
  const [showFind, setShowFind] = useState(false)
  const [findQuery, setFindQuery] = useState('')
  const [findIndex, setFindIndex] = useState(0)
  const [showProperties, setShowProperties] = useState(false)
  const [showHistory, setShowHistory] = useState(false)
  const [dismissedAutoColor, setDismissedAutoColor] = useState(false)
  const [voiceModalOpen, setVoiceModalOpen] = useState(Boolean(startInVoice && voiceEnabled))
  const [drawingModalState, setDrawingModalState] = useState<{
    blockId?: string
    attachment?: NoteAttachment
    initialDoc?: DrawingDocument | null
    initialTitle?: string
  } | null>(startInDrawing && drawingEnabled ? {} : null)

  const exportDialog = useRef<HTMLDialogElement>(null)
  const imagePicker = useRef<HTMLInputElement>(null)
  const audioPicker = useRef<HTMLInputElement>(null)
  const blockEditorRef = useRef<BlockEditorHandle>(null)
  const [tagDraft, setTagDraft] = useState<string | null>(null)
  const markdown = useRef<HTMLTextAreaElement>(null)
  const markdownParts = useRef(new Map<number, HTMLTextAreaElement>())
  const pendingCaret = useRef<number | null>(null)
  const copiedImageRef = useRef<Blob | null>(null)
  const [openImage, setOpenImage] = useState<{ id: string }>()

  const [blockSelection, setBlockSelection] = useState<BlockSelectionState>({
    activeBlockId: null,
    activeBlockType: null,
    activeMarks: { bold: false, italic: false, underline: false, strikethrough: false, code: false, highlight: false },
    activeLink: null,
    inTable: false,
  })
  const [hasActiveTable, setHasActiveTable] = useState(false)
  const [activeTableRange, setActiveTableRange] = useState<[number, number] | null>(null)

  type ActiveWebLink = {
    href: string
    label: string
    start?: number
    end?: number
  }
  type EditingLinkTarget =
    | { mode: 'blocks'; isExisting: boolean; canRemove: boolean }
    | { mode: 'markdown'; start: number; end: number; isExisting: boolean; canRemove: boolean }

  const [linkDraft, setLinkDraft] = useState<string | null>(null)
  const [linkLabel, setLinkLabel] = useState('')
  const [linkLabelManual, setLinkLabelManual] = useState(false)
  const [linkTab, setLinkTab] = useState<'web' | 'note'>('web')
  const [linkPickerQuery, setLinkPickerQuery] = useState('')
  const [linkExpandedIds, setLinkExpandedIds] = useState<string[]>([note.id])
  const [showMoreTools, setShowMoreTools] = useState(false)
  const [showStyleTools, setShowStyleTools] = useState(false)
  const [editingLinkTarget, setEditingLinkTarget] = useState<EditingLinkTarget | null>(null)
  const [activeLink, setActiveLink] = useState<ActiveWebLink | null>(null)
  const [linkCopied, setLinkCopied] = useState(false)
  const markdownSelection = useRef<[number, number] | null>(null)
  const lastRevAt = useRef(0)
  const dragDepth = useRef(0)
  const [isDragOver, setIsDragOver] = useState(false)

  type Revision = Pick<Note, 'title' | 'content' | 'html' | 'document' | 'schemaVersion' | 'type' | 'paperSize' | 'images'>
  const revision = (item: Note): Revision => ({
    title: item.title,
    content: item.content,
    html: item.html,
    document: item.document,
    schemaVersion: item.schemaVersion,
    type: item.type,
    paperSize: item.paperSize,
    images: item.images,
  })
  const currentRevision = useRef(revision(note))
  const history = useRef<{ undo: Revision[]; redo: Revision[] }>({ undo: [], redo: [] })

  const currentDoc: PlumeDocument = noteDocument(note)
  const isSourceEditing = Boolean(external || markdownSourceMode)
  const viewing = preview || Boolean(note.readOnly)
  const canEditMedia = !external && !viewing
  const widths = Object.fromEntries((note.images ?? []).map(image => [
    image.filename,
    Math.max(25, Math.min(100, Number(image.displayWidthPercent) || 92)),
  ]))

  function maybeAppendVersion(prev: Revision, nextContent: string, existingRevs: NoteRevision[] | undefined): NoteRevision[] | undefined {
    const now = Date.now()
    if (now - lastRevAt.current < 45_000 && Math.abs(prev.content.length - nextContent.length) < 40) return undefined
    lastRevAt.current = now
    const entry: NoteRevision = {
      id: crypto.randomUUID(),
      title: prev.title,
      content: prev.content,
      html: prev.html,
      document: prev.document,
      schemaVersion: prev.schemaVersion ?? PLUME_DOCUMENT_SCHEMA_VERSION,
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
    const nextRevs = maybeAppendVersion(prev, next.content, note.revisions)
    onChange(nextRevs ? { ...changes, revisions: nextRevs } : changes)
  }

  function updateDocument(nextDoc: PlumeDocument, extra: Partial<Revision> = {}) {
    const normalized = normalizeDocument(nextDoc)
    const plain = documentToPlainText(normalized)
    update({
      document: normalized,
      schemaVersion: normalized.schemaVersion,
      content: plain,
      html: null,
      ...extra,
    })
  }

  function restore(direction: 'undo' | 'redo') {
    const saved = history.current
    const next = saved[direction].pop()
    if (!next) return
    saved[direction === 'undo' ? 'redo' : 'undo'].push(currentRevision.current)
    currentRevision.current = next
    onChange(next)
  }

  useEffect(() => {
    setActiveLink(null)
    setLinkCopied(false)
  }, [note.id, preview, note.readOnly, checklistMode, markdownSourceMode])

  function scrollAndFlashSection(targetId: string, delayMs = 60) {
    window.setTimeout(() => {
      const targetEl =
        document.getElementById(`plume-sec-${targetId}`) ??
        document.querySelector(`[data-block-id="${CSS.escape(targetId)}"]`)
      if (!targetEl) return
      targetEl.scrollIntoView({ behavior: 'smooth', block: 'start' })
      targetEl.classList.remove('plume-section-flash')
      void (targetEl as HTMLElement).offsetWidth
      targetEl.classList.add('plume-section-flash')
      window.setTimeout(() => targetEl.classList.remove('plume-section-flash'), 1800)
    }, delayMs)
  }

  useEffect(() => {
    if (!initialSectionSlug) return
    setChecklistMode(false)
    if (external) {
      setPreview(true)
      scrollAndFlashSection(initialSectionSlug, 90)
      return
    }
    const resolvedId = resolveBlockIdInDocument(currentDoc, initialSectionSlug)
    if (!resolvedId) {
      onError(tr('Section introuvable dans cette note.'))
      return
    }
    setPreview(true)
    scrollAndFlashSection(resolvedId, 90)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [note.id, initialSectionSlug])

  function resolveInternalLinkText(href: string): string | null {
    const parsed = parseInternalPlumeLink(href)
    if (!parsed) return null
    const target = parsed.noteId === note.id ? note : linkableNotes.find(n => n.id === parsed.noteId)
    if (!target) return tr('Note cible introuvable.')
    const title = target.title.trim() || tr('Sans titre')
    if (!parsed.slug) return title
    const headings = extractNoteHeadings(target)
    const sec = headings.find(h => h.blockId === parsed.slug || h.slug === parsed.slug)?.text ?? parsed.slug
    return `${title} › ${sec}`
  }

  function openPlumeHref(href: string) {
    const parsed = parseInternalPlumeLink(href)
    if (!parsed) {
      window.open(href, '_blank', 'noopener,noreferrer')
      return
    }
    if (parsed.noteId === note.id) {
      if (parsed.slug) {
        const resolvedId = external
          ? parsed.slug
          : resolveBlockIdInDocument(currentDoc, parsed.slug)
        if (!resolvedId) {
          onError(tr('Section introuvable dans cette note.'))
          return
        }
        if (viewing || markdownSourceMode) {
          setPreview(true)
          setMarkdownSourceMode(false)
          scrollAndFlashSection(resolvedId, 60)
        } else {
          blockEditorRef.current?.scrollToBlock(resolvedId)
        }
      }
      return
    }
    const opened = onOpenNoteById?.(parsed.noteId, parsed.slug) ?? false
    if (!opened) {
      onError(tr('Note cible introuvable.'))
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

  const imageAttachments = (note.images ?? []).filter(a => a.mediaType !== 'audio' && a.mediaType !== 'drawing')
  const imageFilenames = new Set(imageAttachments.map(image => image.filename))
  const segments = imageSegments(note.content, imageFilenames)
  const placedFiles = new Set(
    isSourceEditing
      ? segments.flatMap(segment => (segment.filename ? [segment.filename] : []))
      : currentDoc.blocks.flatMap(b =>
          b.type === 'image' ? [b.filename] : b.type === 'drawing' ? [b.previewFilename] : [],
        ),
  )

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

  function markdownRange(): [number, number] {
    const field = markdown.current
    const offset = Number(field?.dataset.offset ?? 0)
    return field ? [offset + field.selectionStart, offset + field.selectionEnd] : [note.content.length, note.content.length]
  }

  function insertMarkdown(transform: (text: string) => string, selected?: [number, number] | null) {
    const [start, end] = selected ?? markdownRange()
    const next = transform(note.content.slice(start, end))
    pendingCaret.current = start + next.length
    const nextContent = note.content.slice(0, start) + next + note.content.slice(end)
    if (!external) {
      const nextDoc = markdownToDocument(nextContent, currentDoc, note.images ?? [])
      update({ content: nextContent, document: nextDoc, schemaVersion: nextDoc.schemaVersion })
    } else {
      update({ content: nextContent })
    }
  }

  function formatLines(transform: (line: string, index: number) => string) {
    const [from, to] = markdownRange()
    const start = from === 0 ? 0 : note.content.lastIndexOf('\n', from - 1) + 1
    const lineEnd = note.content.indexOf('\n', Math.max(start, to - Number(from < to)))
    const end = lineEnd < 0 ? note.content.length : lineEnd
    insertMarkdown(value => value.split('\n').map(transform).join('\n'), [start, end])
  }

  function toggleMarkdownSourceMode() {
    if (external || note.readOnly) return
    setPreview(false)
    setChecklistMode(false)
    if (!markdownSourceMode) {
      const md = documentToMarkdown(currentDoc)
      update({ content: md })
      setMarkdownSourceMode(true)
    } else {
      const nextDoc = markdownToDocument(note.content, currentDoc, note.images ?? [])
      updateDocument(nextDoc)
      setMarkdownSourceMode(false)
    }
  }

  function closeLinkModal() {
    setLinkDraft(null)
    setEditingLinkTarget(null)
    setLinkTab('web')
    setLinkPickerQuery('')
  }

  function openLinkFromBlockEditor(draft: BlockLinkDraft) {
    setLinkExpandedIds([note.id])
    setLinkPickerQuery('')
    setEditingLinkTarget({ mode: 'blocks', isExisting: draft.isExisting, canRemove: draft.canRemove })
    setLinkLabel(draft.label)
    setLinkDraft(draft.href)
    setLinkLabelManual(Boolean(draft.label.trim()))
    setLinkTab(draft.href.startsWith('plume://note/') ? 'note' : 'web')
  }

  function openLink(explicitTarget?: ActiveWebLink | null) {
    setLinkExpandedIds([note.id])
    setLinkPickerQuery('')
    function finishOpen(label: string, href: string) {
      setLinkLabel(label)
      setLinkDraft(href)
      setLinkLabelManual(Boolean(label.trim()))
      setLinkTab(href.startsWith('plume://note/') ? 'note' : 'web')
    }

    if (!isSourceEditing) {
      const selText = window.getSelection()?.toString() ?? ''
      const target = explicitTarget ?? blockSelection.activeLink
      if (target) {
        setEditingLinkTarget({ mode: 'blocks', isExisting: true, canRemove: true })
        finishOpen(target.label, target.href)
      } else {
        setEditingLinkTarget({ mode: 'blocks', isExisting: false, canRemove: false })
        finishOpen(selText, normalizeUserLinkInput(selText) ?? '')
      }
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
      finishOpen(explicitTarget.label, explicitTarget.href)
      return
    }

    if (mdRange[1] > mdRange[0]) {
      const selected = note.content.slice(mdRange[0], mdRange[1])
      setEditingLinkTarget({ mode: 'markdown', start: mdRange[0], end: mdRange[1], isExisting: false, canRemove: false })
      finishOpen(selected, normalizeUserLinkInput(selected) ?? '')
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
      finishOpen(existingMdLink.label, existingMdLink.href)
      return
    }

    const bareToken = findBareDomainTokenAt(note.content, mdRange[0])
    if (bareToken) {
      setEditingLinkTarget({ mode: 'markdown', start: bareToken.start, end: bareToken.end, isExisting: false, canRemove: false })
      finishOpen(bareToken.label, bareToken.href)
      return
    }

    setEditingLinkTarget({ mode: 'markdown', start: mdRange[0], end: mdRange[1], isExisting: false, canRemove: false })
    finishOpen('', '')
  }

  function insertLink() {
    const normalized = normalizeUserLinkInput(linkDraft ?? '')
    if (!normalized) return
    const label = linkLabel.trim() || linkDraft?.trim() || normalized
    if (!isSourceEditing) {
      const parsed = parseInternalPlumeLink(normalized)
      blockEditorRef.current?.applyLink(label, normalized, parsed?.noteId, parsed?.slug)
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
    if (!isSourceEditing) {
      blockEditorRef.current?.removeLink()
    } else if (editingLinkTarget?.mode === 'markdown') {
      const slice = note.content.slice(editingLinkTarget.start, editingLinkTarget.end)
      const mdMatch = slice.match(/^\[([^\]\n]+)\]\(([^)\n]+)\)$/)
      const replacement = mdMatch?.[1] ?? (linkLabel.trim() || slice)
      insertMarkdown(() => replacement, [editingLinkTarget.start, editingLinkTarget.end])
    }
    setActiveLink(null)
    closeLinkModal()
  }

  function insertEmptyTableInstant() {
    if (!isSourceEditing) {
      blockEditorRef.current?.insertTable()
      return
    }
    const emptyMd = serializeGfmTable([
      ['', '', ''],
      ['', '', ''],
      ['', '', ''],
    ])
    const caret = markdownRange()[0]
    const existing = parseGfmTableAt(note.content, caret)
    if (existing) {
      setActiveTableRange([existing.start, existing.end])
      return
    }
    insertMarkdown(() => `\n${emptyMd}\n`)
  }

  function mutateActiveTable(action: 'add-row' | 'add-col' | 'del-row' | 'del-col' | 'del-table') {
    if (!isSourceEditing) {
      blockEditorRef.current?.mutateTable(action)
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
    if (action === 'add-row') nextRows = [...rows, Array.from({ length: colCount }, () => '')]
    else if (action === 'add-col') nextRows = rows.map(r => [...r, ''])
    else if (action === 'del-row' && rows.length > 1) nextRows = rows.slice(0, -1)
    else if (action === 'del-col' && colCount > 1) nextRows = rows.map(r => r.slice(0, -1))
    insertMarkdown(() => serializeGfmTable(nextRows), [found.start, found.end])
  }

  function openInlineImage(target: EventTarget | null) {
    if (!(target instanceof HTMLImageElement)) return false
    const filename = Object.keys(imageUrls).find(name => imageUrls[name] === target.src)
    const image = note.images?.find(item => item.filename === filename)
    if (!image) return false
    setOpenImage({ id: image.id })
    return true
  }

  function deleteImageFromNote(image: NoteImage) {
    const nextImages = (note.images ?? []).filter(item => item.filename !== image.filename)
    if (!isSourceEditing) {
      const nextBlocks = currentDoc.blocks.filter(b => !(b.type === 'image' && b.filename === image.filename))
      updateDocument({ ...currentDoc, blocks: nextBlocks }, { images: nextImages })
      return
    }
    const content = note.content.split('\n').filter(line => {
      const target = line.trim().match(/^!\[[^\]]*\]\(\.?plume-assets\/([^\s)]+)\)$/)?.[1]
      return target !== image.filename
    }).join('\n')
    const nextDoc = markdownToDocument(content, currentDoc, nextImages)
    update({ images: nextImages, content, document: nextDoc, schemaVersion: nextDoc.schemaVersion })
  }

  function resizeImage(image: NoteImage, width: number) {
    const nextImages = (currentRevision.current.images ?? []).map(item =>
      item.filename === image.filename ? { ...item, displayWidthPercent: width } : item,
    )
    const nextDoc: PlumeDocument = {
      ...currentDoc,
      blocks: currentDoc.blocks.map(b =>
        b.type === 'image' && b.filename === image.filename ? { ...b, displayWidthPercent: width } : b,
      ),
    }
    update({ images: nextImages, document: nextDoc })
  }

  function shiftImageDown(offset: number) {
    const before = note.content.slice(0, offset)
    const after = note.content.slice(offset)
    update({ content: `${before}\n${after}` })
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
    if (cut && isSourceEditing) deleteImageFromNote(image)
    try {
      if (typeof navigator !== 'undefined' && navigator.clipboard?.write && typeof ClipboardItem !== 'undefined') {
        const pngBlob = await blobToPngBlob(sourceBlob)
        await navigator.clipboard.write([new ClipboardItem({ 'image/png': pngBlob })])
      }
    } catch {
      // Fallback buffer keeps in-app paste working
    }
    onError(tr(cut ? 'Image coupée dans le presse-papiers.' : 'Image copiée dans le presse-papiers.'))
  }

  function placeImagesInMarkdown(added: NoteImage[], images: NoteImage[], offset?: number) {
    const result = insertImageLines(currentRevision.current.content, offset ?? markdownRange()[0], added)
    pendingCaret.current = result.caret
    const nextDoc = !external ? markdownToDocument(result.text, currentDoc, images) : currentDoc
    update({ images, content: result.text, ...(!external ? { document: nextDoc, schemaVersion: nextDoc.schemaVersion } : {}) })
  }

  function insertImageFiles(files: File[], caretOffset?: number) {
    if (!files.length) return
    void (async () => {
      const added: NoteImage[] = []
      let errMsg = ''
      for (const file of files) {
        try { added.push(await makeImage(file)) }
        catch (reason) { errMsg = reason instanceof Error ? reason.message : tr('Image illisible.') }
      }
      if (added.length) {
        if (!isSourceEditing && blockEditorRef.current) {
          blockEditorRef.current.insertImageAttachments(added)
        } else {
          placeImagesInMarkdown(added, [...(currentRevision.current.images ?? []), ...added], caretOffset)
        }
      }
      if (errMsg) onError(tr(errMsg))
    })()
  }

  function handleAudioFiles(files: File[]) {
    if (!files.length || external || viewing) return
    void (async () => {
      let errMsg = ''
      for (const file of files) {
        try {
          const added = await makeAudio(file)
          if (!isSourceEditing && blockEditorRef.current) {
            blockEditorRef.current.insertAudioAttachment(added)
          } else {
            const line = `[🎵 ${added.filename}](.plume-assets/${added.filename})`
            const images = [...(currentRevision.current.images ?? []), added]
            const content = `${currentRevision.current.content}${currentRevision.current.content.endsWith('\n') || !currentRevision.current.content ? '' : '\n'}${line}\n`
            const nextDoc = markdownToDocument(content, currentDoc, images)
            update({ images, content, document: nextDoc, schemaVersion: nextDoc.schemaVersion })
          }
        } catch (reason) {
          errMsg = reason instanceof Error ? reason.message : tr('Choisis un fichier audio (MP3, M4A, WAV, OGG, WebM) de 20 Mio maximum.')
        }
      }
      if (errMsg) onError(tr(errMsg))
    })()
  }

  function pasteImagesFromClipboard(clipboardData: DataTransfer | null, caretOffset?: number): boolean {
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
    insertImageFiles(files, caretOffset)
    return true
  }

  function addTag() {
    const t = tagDraft?.trim().replace(/^#/, '').trim()
    if (t && !note.tags.includes(t)) onChange({ tags: [...note.tags, t] })
    setTagDraft(null)
  }

  const findSource = isSourceEditing ? note.content : documentToPlainText(currentDoc)
  const findMatches: number[] = []
  if (showFind && findQuery.trim()) {
    const q = normalizeSearchText(findQuery.trim())
    const haystack = normalizeSearchText(findSource)
    let pos = 0
    while ((pos = haystack.indexOf(q, pos)) !== -1) {
      findMatches.push(pos)
      pos += Math.max(1, q.length)
    }
  }

  function highlightHtmlMatches(html: string, query: string): string {
    const trimmed = query.trim()
    if (!showFind || !trimmed) return html
    const needle = normalizeSearchText(trimmed)
    if (!needle) return html
    const template = document.createElement('template')
    template.innerHTML = html
    const walker = document.createTreeWalker(template.content, NodeFilter.SHOW_TEXT)
    const nodes: Text[] = []
    let cur = walker.nextNode()
    while (cur) {
      if (cur instanceof Text && cur.parentElement?.tagName !== 'SCRIPT' && cur.parentElement?.tagName !== 'STYLE') {
        nodes.push(cur)
      }
      cur = walker.nextNode()
    }
    for (const textNode of nodes) {
      const value = textNode.nodeValue ?? ''
      const normalized = normalizeSearchText(value)
      if (!normalized.includes(needle)) continue
      const frag = document.createDocumentFragment()
      let last = 0
      let idx = normalized.indexOf(needle, last)
      while (idx !== -1) {
        if (idx > last) frag.appendChild(document.createTextNode(value.slice(last, idx)))
        const mark = document.createElement('mark')
        mark.className = 'find-match'
        mark.textContent = value.slice(idx, idx + trimmed.length)
        frag.appendChild(mark)
        last = idx + trimmed.length
        idx = normalized.indexOf(needle, last)
      }
      if (last < value.length) frag.appendChild(document.createTextNode(value.slice(last)))
      textNode.replaceWith(frag)
    }
    return template.innerHTML
  }

  function formatLocalDatetimeInput(ms: number): string {
    const d = new Date(ms)
    const pad = (n: number) => String(n).padStart(2, '0')
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
  }

  function presetReminder(kind: 'later' | 'tomorrow' | 'nextWeek'): number {
    const now = new Date()
    const d = new Date(now)
    if (kind === 'later') {
      if (now.getHours() < 17) d.setHours(18, 0, 0, 0)
      else d.setTime(now.getTime() + 3 * 3600_000)
      return d.getTime()
    }
    if (kind === 'tomorrow') {
      d.setDate(d.getDate() + 1)
      d.setHours(8, 0, 0, 0)
      return d.getTime()
    }
    d.setDate(d.getDate() + 7)
    d.setHours(8, 0, 0, 0)
    return d.getTime()
  }

  function jumpToFind(nextIdx: number) {
    if (!findMatches.length) return
    const wrapped = (nextIdx + findMatches.length) % findMatches.length
    setFindIndex(wrapped)
    const offset = findMatches[wrapped]
    if (isSourceEditing && !viewing && !checklistMode) {
      const target = [...segments].reverse().find(segment => !segment.filename && segment.offset <= offset)
      const field = target && markdownParts.current.get(target.offset)
      if (field && target) {
        const localStart = offset - target.offset
        field.focus()
        field.setSelectionRange(localStart, localStart + findQuery.trim().length)
      }
      return
    }
    if (viewing) {
      const marks = document.querySelectorAll('.markdown-preview mark.find-match')
      const el = marks[wrapped]
      if (el) {
        marks.forEach(m => m.classList.remove('active'))
        el.classList.add('active')
        el.scrollIntoView({ behavior: 'smooth', block: 'center' })
      }
      return
    }
    // Highlight matching block in block editor and scroll into view
    const q = normalizeSearchText(findQuery.trim())
    const matchingBlocks = currentDoc.blocks.filter(b => {
      if (b.type === 'code') return normalizeSearchText(b.code).includes(q)
      if (b.type === 'list') return b.items.some(it => normalizeSearchText(it.runs.map(r => r.text).join('')).includes(q))
      if (b.type === 'table') return b.rows.some(r => r.cells.some(c => normalizeSearchText(c.runs.map(x => x.text).join('')).includes(q)))
      if ('runs' in b && Array.isArray(b.runs)) return normalizeSearchText(b.runs.map(r => r.text).join('')).includes(q)
      return false
    })
    const targetBlock = matchingBlocks[wrapped % Math.max(1, matchingBlocks.length)]
    if (targetBlock) blockEditorRef.current?.scrollToBlock(targetBlock.id)
  }

  async function shareNote() {
    const text = `${note.title ? `${note.title}\n\n` : ''}${noteMarkdown(note)}`
    if (navigator.share) {
      try {
        await navigator.share({ title: note.title || tr('Sans titre'), text })
        return
      } catch {
        // Fallback to export dialog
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
  const knownNoteIdSet = new Set(linkableNotes.map(n => n.id))
  const inTableNow = isSourceEditing ? Boolean(activeTableRange) : hasActiveTable
  const effectiveActiveLink: ActiveWebLink | null = isSourceEditing ? activeLink : (blockSelection.activeLink ?? activeLink)

  return (
    <main
      className="editor"
      style={noteStyle(note)}
      onPaste={event => {
        const target = event.target
        if (target instanceof HTMLTextAreaElement || (target instanceof HTMLElement && target.isContentEditable)) return
        if (target instanceof HTMLInputElement && !target.classList.contains('note-title')) return
        if (!external && pasteImagesFromClipboard(event.clipboardData, note.content.length)) {
          event.preventDefault()
          event.stopPropagation()
        }
      }}
      onKeyDown={event => {
        if (event.key === 'Escape') {
          if (panel) { setPanel(null); setMenuInsertOpen(false); event.stopPropagation(); return }
          if (showFind) { setShowFind(false); event.stopPropagation(); return }
          if (showProperties) { setShowProperties(false); event.stopPropagation(); return }
          if (showHistory) { setShowHistory(false); event.stopPropagation(); return }
        }
        const mod = event.metaKey || event.ctrlKey
        if (!mod) return
        const key = event.key.toLowerCase()
        if (key === 'f' || (key === 'k' && !event.shiftKey)) {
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
        const inTitle = event.target instanceof HTMLInputElement && event.target.classList.contains('note-title')
        const inEditable =
          event.target instanceof HTMLTextAreaElement ||
          (event.target instanceof HTMLElement && event.target.isContentEditable)
        if ((key === 'z' || key === 'y') && (inEditable || inTitle)) {
          event.preventDefault()
          restore(event.shiftKey || key === 'y' ? 'redo' : 'undo')
          return
        }
        if (!isSourceEditing || external === 'sticky' || viewing || checklistMode || !inEditable) return
        if (key === 'b') { event.preventDefault(); insertMarkdown(v => '**' + (v || 'texte') + '**') }
        else if (key === 'i' && !event.shiftKey) { event.preventDefault(); insertMarkdown(v => '*' + (v || 'texte') + '*') }
        else if (key === 'u') { event.preventDefault(); insertMarkdown(v => '<u>' + (v || 'texte') + '</u>') }
        else if (key === 'k' && event.shiftKey) { event.preventDefault(); openLink() }
        else if (key === 'e') { event.preventDefault(); insertMarkdown(v => '`' + (v || 'code') + '`') }
        else if (key === 'x' && event.shiftKey) { event.preventDefault(); insertMarkdown(v => '~~' + (v || 'texte') + '~~') }
        else if (key === 'h' && event.shiftKey) { event.preventDefault(); insertMarkdown(v => '<mark>' + (v || 'texte') + '</mark>') }
      }}
    >
      <header className="topbar editor-bar">
        <IconButton label={tr('Retour aux notes')} onClick={onBack}><ArrowLeft /></IconButton>
        <input
          className="note-title note-title-bar"
          aria-label={tr('Titre')}
          placeholder={tr('Titre')}
          value={note.title}
          readOnly={note.readOnly || external === 'markdown'}
          onChange={event => update({ title: event.target.value })}
        />
        <div className="toolbar">
          {external && !note.readOnly && <button type="button" className="chip" disabled={!onFlushSave} onClick={onFlushSave}>
            {savesCopy ? local('Exporter la copie', 'Export copy', 'Exportar copia') : tr('Enregistrer')}
          </button>}
          {!note.readOnly && !preview && (
            <IconButton
              label={tr('Annuler')}
              disabled={!history.current.undo.length}
              onClick={() => restore('undo')}
            >
              <Undo2 />
            </IconButton>
          )}
          {!note.readOnly && !checklistMode && (
            <IconButton label={preview ? tr('Modifier') : tr('Aperçu')} active={preview} onClick={() => setPreview(!preview)}>
              {preview ? <NotebookPen /> : <Eye />}
            </IconButton>
          )}
          {!external && (
            <div className="menu-anchor">
              <IconButton
                label={note.reminderAt ? tr('Modifier le rappel') : tr('Ajouter un rappel')}
                active={Boolean(note.reminderAt) || panel === 'reminder'}
                onClick={() => {
                  setMenuInsertOpen(false)
                  setReminderCustom(formatLocalDatetimeInput(note.reminderAt ?? presetReminder('tomorrow')))
                  setPanel(panel === 'reminder' ? null : 'reminder')
                }}
              >
                {note.reminderAt ? <BellRing /> : <Bell />}
              </IconButton>
              {panel === 'reminder' && (
                <div className="dropdown reminder-dropdown" role="menu">
                  <button type="button" onClick={() => { onChange({ reminderAt: presetReminder('later'), reminderNotifiedAt: null }); setPanel(null) }}>
                    <Clock3 size={16} />{tr('Plus tard aujourd’hui')}
                  </button>
                  <button type="button" onClick={() => { onChange({ reminderAt: presetReminder('tomorrow'), reminderNotifiedAt: null }); setPanel(null) }}>
                    <Clock3 size={16} />{tr('Demain (08:00)')}
                  </button>
                  <button type="button" onClick={() => { onChange({ reminderAt: presetReminder('nextWeek'), reminderNotifiedAt: null }); setPanel(null) }}>
                    <Clock3 size={16} />{tr('Semaine prochaine (08:00)')}
                  </button>
                  <hr className="menu-divider" />
                  <label className="reminder-custom-field">
                    <span>{tr('Choisir date et heure')}</span>
                    <input
                      type="datetime-local"
                      value={reminderCustom}
                      onChange={e => setReminderCustom(e.target.value)}
                    />
                  </label>
                  <div className="reminder-custom-actions">
                    <button
                      type="button"
                      className="chip selected"
                      onClick={() => {
                        const ts = reminderCustom ? new Date(reminderCustom).getTime() : NaN
                        if (Number.isFinite(ts)) {
                          onChange({ reminderAt: ts, reminderNotifiedAt: null })
                          setPanel(null)
                        }
                      }}
                    >
                      {tr('Appliquer')}
                    </button>
                    {note.reminderAt && (
                      <button
                        type="button"
                        className="chip danger"
                        onClick={() => { onChange({ reminderAt: null, reminderNotifiedAt: null }); setPanel(null) }}
                      >
                        {tr('Retirer')}
                      </button>
                    )}
                  </div>
                </div>
              )}
            </div>
          )}
          {!external && (
            <IconButton
              label={note.pinned ? tr('Désépingler') : tr('Épingler')}
              active={note.pinned}
              onClick={() => onChange({ pinned: !note.pinned })}
            >
              <Pin />
            </IconButton>
          )}
          {!external && <div className="menu-anchor">
            <IconButton label={tr('Couleur de la note')} active={panel === 'colors'} onClick={() => { setMenuInsertOpen(false); setPanel(panel === 'colors' ? null : 'colors') }}>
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
            <IconButton label={tr('Options de la note')} active={panel === 'menu'} onClick={() => { setMenuInsertOpen(false); setPanel(panel === 'menu' ? null : 'menu') }}>
              <EllipsisVertical />
            </IconButton>
            {panel === 'menu' && (
              <div className="dropdown">
                <button onClick={() => { setShowFind(true); setMenuInsertOpen(false); setPanel(null) }}><Search size={17} />{tr('Rechercher dans la note')}</button>
                {canEditMedia && (
                  <>
                    <button
                      aria-expanded={menuInsertOpen}
                      onClick={() => setMenuInsertOpen(v => !v)}
                    >
                      <Plus size={17} />
                      <span style={{ flex: 1 }}>{tr('Insérer')}…</span>
                      {menuInsertOpen ? <ChevronUp size={15} /> : <ChevronDown size={15} />}
                    </button>
                    {menuInsertOpen && (
                      <>
                        <button className="menu-submenu-item" onClick={() => { setMenuInsertOpen(false); setPanel(null); imagePicker.current?.click() }}><ImageIcon size={16} />{tr('Ajouter des images')}</button>
                        {drawingEnabled && <button className="menu-submenu-item" onClick={() => { setMenuInsertOpen(false); setPanel(null); setDrawingModalState({}) }}><PenTool size={16} />{tr('Dessin')}</button>}
                        {voiceEnabled && <button className="menu-submenu-item" onClick={() => { setMenuInsertOpen(false); setPanel(null); setVoiceModalOpen(true) }}><Mic size={16} />{tr('Enregistrer une note vocale')}</button>}
                        {voiceEnabled && <button className="menu-submenu-item" onClick={() => { setMenuInsertOpen(false); setPanel(null); audioPicker.current?.click() }}><Music size={16} />{tr('Importer un fichier audio')}</button>}
                      </>
                    )}
                  </>
                )}
                {external !== 'sticky' && (tasksEnabled || checklistMode) && (
                  <button onClick={() => { setChecklistMode(!checklistMode); setPreview(false); setMenuInsertOpen(false); setPanel(null) }}>
                    <ListChecks size={17} />
                    {checklistMode ? tr('Mode Texte') : tr('Mode Checklist')}
                  </button>
                )}
                {!external && !note.readOnly && (
                  <button onClick={() => { toggleMarkdownSourceMode(); setMenuInsertOpen(false); setPanel(null) }}>
                    {markdownSourceMode ? <NotebookPen size={17} /> : <Code size={17} />}
                    {markdownSourceMode ? tr('Revenir à l’éditeur visuel') : tr('Convertir en source Markdown')}
                  </button>
                )}
                <hr className="menu-divider" />
                {!external && <button onClick={() => { setShowProperties(true); setMenuInsertOpen(false); setPanel(null) }}><Info size={17} />{tr('Propriétés de la note')}</button>}
                <button onClick={() => { setShowHistory(true); setMenuInsertOpen(false); setPanel(null) }}><History size={17} />{tr('Historique des versions')}</button>
                {onSaveAsTemplate && <button onClick={() => { onSaveAsTemplate(note); setMenuInsertOpen(false); setPanel(null) }}><Sparkles size={17} />{tr('Enregistrer comme modèle')}</button>}
                {onDuplicate && <button onClick={() => { onDuplicate(); setMenuInsertOpen(false); setPanel(null) }}><Copy size={17} />{tr('Dupliquer la note')}</button>}
                <hr className="menu-divider" />
                <button onClick={() => { void shareNote(); setMenuInsertOpen(false); setPanel(null) }}><Share2 size={17} />{tr('Partager')}</button>
                <button onClick={() => { exportDialog.current?.showModal(); setMenuInsertOpen(false); setPanel(null) }}><Download size={18} />{tr('Exporter')}</button>
                {onToggleArchive && <button onClick={() => { setMenuInsertOpen(false); setPanel(null); onToggleArchive() }}>
                  {note.archived ? <ArchiveRestore size={17} /> : <Archive size={17} />}
                  {note.archived ? tr('Désarchiver') : tr('Archiver')}
                </button>}
                {onToggleVault && <button onClick={() => { onToggleVault(note); setMenuInsertOpen(false); setPanel(null) }}>
                  {note.vaulted ? <Unlock size={17} /> : <Lock size={17} />}
                  {note.vaulted ? tr('Sortir du coffre') : tr('Masquer dans le coffre')}
                </button>}
                {onCopyToStorage && <button onClick={() => { onCopyToStorage(); setMenuInsertOpen(false); setPanel(null) }}><FolderOpen size={18} />{tr('Copier vers le dossier synchronisé')}</button>}
                {onTrash && <button className="danger" onClick={() => { setMenuInsertOpen(false); setPanel(null); onTrash() }}><Trash2 size={18} />{tr('Supprimer la note')}</button>}
              </div>
            )}
          </div>
        </div>
      </header>

      <input
        ref={audioPicker}
        type="file"
        accept="audio/*"
        hidden
        onChange={event => {
          const files = Array.from(event.currentTarget.files ?? [])
          event.currentTarget.value = ''
          handleAudioFiles(files)
        }}
      />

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
          insertImageFiles(files, targetOffset)
        }}
      >
        {isDragOver && <div className="editor-drop-banner">{tr('Déposer pour insérer l’image')}</div>}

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
            content={external ? note.content : documentToMarkdown(currentDoc)}
            type={external ? note.type : 'MARKDOWN'}
            readOnly={note.readOnly}
            onChange={nextContent => {
              if (external) {
                update({ content: nextContent })
              } else {
                const nextDoc = markdownToDocument(nextContent, currentDoc, note.images ?? [])
                updateDocument(nextDoc)
              }
            }}
          />
        ) : viewing ? (
          <div
            className="note-body markdown-preview"
            aria-label={tr('Aperçu de la note')}
            onClick={event => {
              const targetEl = event.target instanceof Element ? event.target : null
              const sectionCopyBtn = targetEl?.closest<HTMLButtonElement>('button[data-copy-section]')
              if (sectionCopyBtn) {
                event.preventDefault()
                event.stopPropagation()
                const slug = sectionCopyBtn.dataset.copySection ?? ''
                if (slug && !external) {
                  const link = buildInternalPlumeLink(note.id, slug)
                  void navigator.clipboard?.writeText(link).then(() => {
                    sectionCopyBtn.textContent = '✓'
                    window.setTimeout(() => { sectionCopyBtn.textContent = '§' }, 1400)
                  }).catch(() => {})
                }
                return
              }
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
              if (note.readOnly || !(event.target instanceof HTMLInputElement)) return
              const blockCheck = event.target.dataset.blockCheck
              if (blockCheck) {
                const [bId, iId] = blockCheck.split(':')
                const checked = event.target.checked
                updateDocument({
                  ...currentDoc,
                  blocks: currentDoc.blocks.map(b =>
                    b.id === bId && b.type === 'list'
                      ? { ...b, items: b.items.map(it => (it.id === iId ? { ...it, checked } : it)) }
                      : b,
                  ),
                })
                return
              }
              if (event.target.dataset.task !== undefined) {
                update({ content: changeMarkdownTask(note.content, Number(event.target.dataset.task), event.target.checked) })
              }
            }}
            dangerouslySetInnerHTML={{
              __html: highlightHtmlMatches(
                external
                  ? sourcePreviewHtml ?? previewMarkdown(note.content, imageUrls, note.readOnly, widths, knownNoteIdSet)
                  : documentToPreviewHtml(currentDoc, imageUrls, knownNoteIdSet, tr('Copier le lien')),
                findQuery,
              ),
            }}
          />
        ) : !isSourceEditing ? (
          <BlockEditor
            ref={blockEditorRef}
            doc={currentDoc}
            attachments={note.images ?? []}
            assetUrls={imageUrls}
            readOnly={note.readOnly}
            smartPaste={smartPaste}
            linkableNotes={linkableNotes}
            onChangeDocument={(nextDoc, nextAttachments) =>
              updateDocument(nextDoc, nextAttachments !== undefined ? { images: nextAttachments } : {})
            }
            onUpdateAttachments={nextAttachments => update({ images: nextAttachments })}
            onOpenInternalLink={openPlumeHref}
            onOpenImageViewer={imageId => setOpenImage({ id: imageId })}
            onPasteImages={files => insertImageFiles(files)}
            onSelectionChange={setBlockSelection}
            onRequestLinkEdit={openLinkFromBlockEditor}
            onActiveTableChange={setHasActiveTable}
            onCopyImage={img => void copyImageToClipboard(img, false)}
            onCutImage={img => void copyImageToClipboard(img, true)}
            drawingEnabled={drawingEnabled}
            onEditDrawing={(blockId, attachment, title) => {
              void (async () => {
                let parsed: DrawingDocument | null = null
                if (attachment?.companionBlob) {
                  const text = await attachment.companionBlob.text().catch(() => '')
                  parsed = decodeDrawing(text)
                }
                setDrawingModalState({ blockId, attachment, initialDoc: parsed, initialTitle: title })
              })()
            }}
          />
        ) : (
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
                    onDelete={() => image && deleteImageFromNote(image)}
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
                  readOnly={note.readOnly}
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
                  onChange={event => {
                    const nextContent =
                      note.content.slice(0, segment.offset) +
                      event.target.value +
                      (segments[index + 1]?.filename && event.target.value && !event.target.value.endsWith('\n') ? '\n' : '') +
                      note.content.slice(segment.offset + segment.text.length)
                    if (!external) {
                      const nextDoc = markdownToDocument(nextContent, currentDoc, note.images ?? [])
                      update({ content: nextContent, document: nextDoc, schemaVersion: nextDoc.schemaVersion })
                    } else {
                      update({ content: nextContent })
                    }
                  }}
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
        )}

        {(!note.readOnly || !!imageAttachments.length) && (
          <NoteImages
            images={imageAttachments}
            onError={onError}
            pickerRef={imagePicker}
            inlineFiles={placedFiles}
            openRequest={openImage}
            onResize={!canEditMedia ? undefined : resizeImage}
            onAdd={!canEditMedia ? undefined : added => {
              if (!isSourceEditing && blockEditorRef.current) {
                blockEditorRef.current.insertImageAttachments(added)
              } else {
                placeImagesInMarkdown(added, [...(currentRevision.current.images ?? []), ...added])
              }
            }}
            onDelete={!canEditMedia ? undefined : deleteImageFromNote}
            onInsert={!canEditMedia ? undefined : image => {
              if (!isSourceEditing && blockEditorRef.current) {
                blockEditorRef.current.insertImageAttachments([image])
              } else {
                placeImagesInMarkdown([image], currentRevision.current.images ?? [])
              }
            }}
          />
        )}

        <footer className="editor-stats-footer">
          {formattedDate} · {stats.words} {tr('Mots').toLowerCase()} · {stats.chars} {tr('Caractères').toLowerCase()}
        </footer>
      </div>

      {!viewing && !checklistMode && effectiveActiveLink && (
        <div className="editor-link-bar" role="region" aria-label={tr('Adresse du lien')}>
          <Link size={16} aria-hidden="true" />
          <div className="editor-link-meta">
            {effectiveActiveLink.label && effectiveActiveLink.label !== (resolveInternalLinkText(effectiveActiveLink.href) ?? effectiveActiveLink.href) && (
              <strong>{effectiveActiveLink.label}</strong>
            )}
            <span>{resolveInternalLinkText(effectiveActiveLink.href) ?? effectiveActiveLink.href}</span>
          </div>
          {effectiveActiveLink.href.startsWith('plume://') ? (
            <button type="button" className="chip editor-link-open" onClick={() => openPlumeHref(effectiveActiveLink.href)}>
              <ExternalLink size={14} />
              {tr('Ouvrir')}
            </button>
          ) : (
            <a
              className="chip editor-link-open"
              href={effectiveActiveLink.href}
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
            onClick={() => openLink(effectiveActiveLink)}
          >
            <Pencil size={16} />
          </button>
          <button
            type="button"
            className="icon-button"
            aria-label={linkCopied ? tr('Lien copié') : tr('Copier le lien')}
            title={linkCopied ? tr('Lien copié') : tr('Copier le lien')}
            onClick={() => {
              void navigator.clipboard?.writeText(effectiveActiveLink.href).then(() => {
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
        <div className="format-toolbar-dock">
          {showStyleTools && (
            <div className="format-toolbar-drawer" aria-label={tr('Styles de texte')}>
              <button
                type="button"
                className={!isSourceEditing && blockSelection.activeBlockType === 'paragraph' ? 'active' : undefined}
                onMouseDown={e => e.preventDefault()}
                onClick={() => {
                  if (!isSourceEditing) blockEditorRef.current?.setBlockType('paragraph')
                  else formatLines(line => line.replace(/^#{1,6}\s+/, ''))
                  setShowStyleTools(false)
                }}
              >
                {tr('Texte normal')}
              </button>
              {[1, 2, 3, 4, 5, 6].map(level => {
                const isActive = !isSourceEditing && blockSelection.activeBlockType === 'heading' && blockSelection.headingLevel === level
                return (
                  <button
                    key={level}
                    type="button"
                    className={isActive ? 'active' : undefined}
                    onMouseDown={e => e.preventDefault()}
                    onClick={() => {
                      if (!isSourceEditing) blockEditorRef.current?.setBlockType('heading', level)
                      else formatLines(line => `${'#'.repeat(level)} ${line.replace(/^#{1,6}\s+/, '')}`)
                      setShowStyleTools(false)
                    }}
                  >
                    {`${tr('Titre')} ${level}`}
                  </button>
                )
              })}
            </div>
          )}
          {showMoreTools && (
            <div className="format-toolbar-drawer" aria-label={tr('Plus d’outils')}>
              <button type="button" onMouseDown={e => e.preventDefault()} onClick={() => !isSourceEditing ? blockEditorRef.current?.setBlockType('callout') : insertMarkdown(v => '> [!NOTE]\n> ' + v)}>
                <MessageSquareQuote size={16} />{tr('Encadré')}
              </button>
              <button type="button" onMouseDown={e => e.preventDefault()} onClick={() => !isSourceEditing ? blockEditorRef.current?.setBlockType('divider') : insertMarkdown(() => '\n---\n')}>
                <Minus size={16} />{tr('Séparateur')}
              </button>
              <button
                type="button"
                onMouseDown={e => e.preventDefault()}
                onClick={() => {
                  const value = new Intl.DateTimeFormat(language(), { dateStyle: 'medium', timeStyle: 'short' }).format(new Date())
                  if (!isSourceEditing) blockEditorRef.current?.insertText(value)
                  else insertMarkdown(() => value)
                }}
              >
                <Clock3 size={16} />{tr('Insérer la date et l’heure')}
              </button>
              {!external && drawingEnabled && (
                <button type="button" onMouseDown={e => e.preventDefault()} onClick={() => { setShowMoreTools(false); setDrawingModalState({}) }}>
                  <PenTool size={16} />{tr('Dessin')}
                </button>
              )}
              {!external && voiceEnabled && (
                <>
                  <button type="button" onMouseDown={e => e.preventDefault()} onClick={() => { setShowMoreTools(false); setVoiceModalOpen(true) }}>
                    <Mic size={16} />{tr('Enregistrer une note vocale')}
                  </button>
                  <button type="button" onMouseDown={e => e.preventDefault()} onClick={() => { setShowMoreTools(false); audioPicker.current?.click() }}>
                    <Music size={16} />{tr('Importer un fichier audio')}
                  </button>
                </>
              )}
            </div>
          )}
          <div className="format-toolbar" aria-label={tr('Mise en forme')}>
          <button aria-label={tr('Annuler la modification')} title={tr('Annuler')} disabled={!history.current.undo.length} onClick={() => restore('undo')}><Undo2 size={19} /></button>
          <button aria-label={tr('Rétablir la modification')} title={tr('Rétablir')} disabled={!history.current.redo.length} onClick={() => restore('redo')}><Redo2 size={19} /></button>
          <button
            aria-label={tr('Styles de texte')}
            title={tr('Styles de texte')}
            className={showStyleTools || (!isSourceEditing && blockSelection.activeBlockType === 'heading') ? 'active' : undefined}
            aria-expanded={showStyleTools}
            onMouseDown={e => e.preventDefault()}
            onClick={() => {
              setShowStyleTools(v => !v)
              setShowMoreTools(false)
            }}
          >
            <Heading size={19} />
          </button>
          <button
            aria-label={tr('Gras')}
            title={tr('Gras')}
            className={!isSourceEditing && blockSelection.activeMarks.bold ? 'active' : undefined}
            onMouseDown={e => e.preventDefault()}
            onClick={() => !isSourceEditing ? blockEditorRef.current?.toggleMark('bold') : insertMarkdown(v => '**' + (v || 'texte') + '**')}
          >
            <Bold size={19} />
          </button>
          <button
            aria-label={tr('Italique')}
            title={tr('Italique')}
            className={!isSourceEditing && blockSelection.activeMarks.italic ? 'active' : undefined}
            onMouseDown={e => e.preventDefault()}
            onClick={() => !isSourceEditing ? blockEditorRef.current?.toggleMark('italic') : insertMarkdown(v => '*' + (v || 'texte') + '*')}
          >
            <Italic size={19} />
          </button>
          <button
            aria-label={tr('Souligné')}
            title={tr('Souligné')}
            className={!isSourceEditing && blockSelection.activeMarks.underline ? 'active' : undefined}
            onMouseDown={e => e.preventDefault()}
            onClick={() => !isSourceEditing ? blockEditorRef.current?.toggleMark('underline') : insertMarkdown(v => '<u>' + (v || 'texte') + '</u>')}
          >
            <Underline size={19} />
          </button>
          <button
            aria-label={tr('Barré')}
            title={tr('Barré')}
            className={!isSourceEditing && blockSelection.activeMarks.strikethrough ? 'active' : undefined}
            onMouseDown={e => e.preventDefault()}
            onClick={() => !isSourceEditing ? blockEditorRef.current?.toggleMark('strikethrough') : insertMarkdown(v => '~~' + (v || 'texte') + '~~')}
          >
            <Strikethrough size={19} />
          </button>
          <button
            aria-label={tr('Surligner')}
            title={tr('Surligner')}
            className={!isSourceEditing && blockSelection.activeMarks.highlight ? 'active' : undefined}
            onMouseDown={e => e.preventDefault()}
            onClick={() => !isSourceEditing ? blockEditorRef.current?.toggleMark('highlight') : insertMarkdown(v => '<mark>' + (v || 'texte') + '</mark>')}
          >
            <Highlighter size={19} />
          </button>
          {tasksEnabled && (
            <button
              aria-label="Checklist"
              title="Checklist"
              className={!isSourceEditing && blockSelection.listStyle === 'checklist' ? 'active' : undefined}
              onMouseDown={e => e.preventDefault()}
              onClick={() => !isSourceEditing ? blockEditorRef.current?.setBlockType('checklist') : formatLines(line => '- [ ] ' + (line || tr('Tâche')))}
            >
              <ListChecks size={19} />
            </button>
          )}
          <button
            aria-label={tr('Liste à puces')}
            title={tr('Liste à puces')}
            className={!isSourceEditing && blockSelection.listStyle === 'bullet' ? 'active' : undefined}
            onMouseDown={e => e.preventDefault()}
            onClick={() => !isSourceEditing ? blockEditorRef.current?.setBlockType('bullet') : formatLines(line => '- ' + line)}
          >
            <List size={19} />
          </button>
          <button
            aria-label={tr('Liste numérotée')}
            title={tr('Liste numérotée')}
            className={!isSourceEditing && blockSelection.listStyle === 'ordered' ? 'active' : undefined}
            onMouseDown={e => e.preventDefault()}
            onClick={() => !isSourceEditing ? blockEditorRef.current?.setBlockType('ordered') : formatLines((line, idx) => `${idx + 1}. ` + line)}
          >
            <ListOrdered size={19} />
          </button>
          <button
            aria-label={tr('Citation')}
            title={tr('Citation')}
            className={!isSourceEditing && blockSelection.activeBlockType === 'quote' ? 'active' : undefined}
            onMouseDown={e => e.preventDefault()}
            onClick={() => !isSourceEditing ? blockEditorRef.current?.setBlockType('quote') : formatLines(line => '> ' + line)}
          >
            <Quote size={19} />
          </button>
          <label className="format-size">
            <Type size={18} />
            <select aria-label={tr('Taille du texte')} value={note.paperSize ?? 16} onChange={event => update({ paperSize: Number(event.target.value) })}>
              {[14, 16, 18, 20, 24].map(size => <option key={size} value={size}>{size}</option>)}
            </select>
          </label>
          <button
            aria-label={tr('Indenter')}
            title={tr('Indenter')}
            onMouseDown={e => e.preventDefault()}
            onClick={() => !isSourceEditing ? blockEditorRef.current?.indentList(1) : formatLines(line => '  ' + line)}
          >
            <IndentIncrease size={19} />
          </button>
          <button
            aria-label={tr('Désindenter')}
            title={tr('Désindenter')}
            onMouseDown={e => e.preventDefault()}
            onClick={() => !isSourceEditing ? blockEditorRef.current?.indentList(-1) : formatLines(line => line.replace(/^ {1,4}/, ''))}
          >
            <IndentDecrease size={19} />
          </button>
          {!external && (
            <button
              aria-label={local('Image au curseur', 'Image at cursor', 'Imagen en el cursor')}
              title={local('Image au curseur', 'Image at cursor', 'Imagen en el cursor')}
              onMouseDown={e => e.preventDefault()}
              onClick={() => imagePicker.current?.click()}
            >
              <ImageIcon size={19} />
            </button>
          )}
          <button
            aria-label={effectiveActiveLink ? tr('Modifier le lien') : tr('Insérer un lien')}
            title={effectiveActiveLink ? tr('Modifier le lien') : tr('Insérer un lien')}
            className={effectiveActiveLink ? 'active' : undefined}
            onMouseDown={e => e.preventDefault()}
            onClick={() => openLink()}
          >
            <Link size={19} />
          </button>
          <button
            aria-label={tr('Code en ligne')}
            title={tr('Code en ligne')}
            className={!isSourceEditing && blockSelection.activeMarks.code ? 'active' : undefined}
            onMouseDown={e => e.preventDefault()}
            onClick={() => !isSourceEditing ? blockEditorRef.current?.toggleMark('code') : insertMarkdown(value => '`' + (value || 'code') + '`')}
          >
            <Code size={17} />
          </button>
          <button
            aria-label={tr('Bloc de code')}
            title={tr('Bloc de code')}
            onMouseDown={e => e.preventDefault()}
            onClick={() => !isSourceEditing ? blockEditorRef.current?.setBlockType('code') : insertMarkdown(value => '\n```\n' + value + '\n```\n')}
          >
            <Braces size={18} />
          </button>
          <button
            aria-label={tr('Tableau')}
            title={tr('Tableau')}
            className={inTableNow ? 'active' : undefined}
            onMouseDown={e => e.preventDefault()}
            onClick={insertEmptyTableInstant}
          >
            <Table2 size={19} />
          </button>
          {inTableNow && (
            <>
              <button aria-label={tr('Ajouter une ligne')} title={tr('Ajouter une ligne')} onMouseDown={e => e.preventDefault()} onClick={() => mutateActiveTable('add-row')}>
                <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M4 4h16v8H4zM4 8h16M9.3 4v8M14.7 4v8M12 15v6M9 18h6" />
                </svg>
              </button>
              <button aria-label={tr('Ajouter une colonne')} title={tr('Ajouter une colonne')} onMouseDown={e => e.preventDefault()} onClick={() => mutateActiveTable('add-col')}>
                <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M4 4h8v16H4zM8 4v16M4 9.3h8M4 14.7h8M15 12h6M18 9v6" />
                </svg>
              </button>
              <button aria-label={tr('Retirer une ligne')} title={tr('Retirer une ligne')} onMouseDown={e => e.preventDefault()} onClick={() => mutateActiveTable('del-row')}>
                <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M4 6h16v5H4zM9.3 6v5M14.7 6v5M9.5 15.5l5 5M14.5 15.5l-5 5" />
                </svg>
              </button>
              <button aria-label={tr('Retirer une colonne')} title={tr('Retirer une colonne')} onMouseDown={e => e.preventDefault()} onClick={() => mutateActiveTable('del-col')}>
                <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round">
                  <path d="M6 4h5v16H6zM6 9.3h5M6 14.7h5M15.5 9.5l5 5M20.5 9.5l-5 5" />
                </svg>
              </button>
              <button aria-label={tr('Supprimer le tableau')} title={tr('Supprimer le tableau')} onMouseDown={e => e.preventDefault()} onClick={() => mutateActiveTable('del-table')}>
                <Trash2 size={18} />
              </button>
            </>
          )}
          {!isSourceEditing && (
            <label className="format-color" title={tr('Couleur du texte')}>
              <Palette size={18} />
              <input
                aria-label={tr('Couleur du texte')}
                type="color"
                defaultValue="#c14e22"
                onChange={event => blockEditorRef.current?.setTextColor(event.target.value)}
              />
            </label>
          )}
          {!isSourceEditing && (
            <button aria-label={tr('Effacer le formatage')} title={tr('Effacer le formatage')} onMouseDown={e => e.preventDefault()} onClick={() => blockEditorRef.current?.clearMarks()}>
              <Eraser size={19} />
            </button>
          )}
          <button
            aria-label={tr('Plus d’outils')}
            title={tr('Plus d’outils')}
            className={showMoreTools ? 'active' : undefined}
            aria-expanded={showMoreTools}
            onMouseDown={e => e.preventDefault()}
            onClick={() => {
              setShowMoreTools(v => !v)
              setShowStyleTools(false)
            }}
          >
            <MoreHorizontal size={19} />
          </button>
          </div>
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

      {linkDraft !== null && (() => {
        const parsedDraft = parseInternalPlumeLink(linkDraft)
        const currentLiveNote = note
        const orderedCandidates = [
          currentLiveNote,
          ...linkableNotes.filter(n => n.id !== currentLiveNote.id),
        ]
        const q = linkPickerQuery.trim().toLowerCase()
        const filteredCandidates = orderedCandidates
          .map(candidate => {
            const headings = extractNoteHeadings(candidate)
            if (!q) return { candidate, headings }
            const matchesNote = (candidate.title || '').toLowerCase().includes(q) || noteMarkdown(candidate).toLowerCase().includes(q)
            const matchingHeadings = headings.filter(h => h.text.toLowerCase().includes(q))
            if (matchingHeadings.length > 0) return { candidate, headings: matchingHeadings }
            if (matchesNote) return { candidate, headings }
            return null
          })
          .filter((item): item is { candidate: Note; headings: ReturnType<typeof extractNoteHeadings> } => item !== null)
          .slice(0, 30)
        const targetSummary = resolveInternalLinkText(linkDraft)
        return (
          <div className="comparison-backdrop" onClick={closeLinkModal}>
            <form className="setting-card storage-fields comparison" onClick={event => event.stopPropagation()} onSubmit={event => { event.preventDefault(); insertLink() }}>
              <h2>{editingLinkTarget?.isExisting ? tr('Modifier le lien') : tr('Insérer un lien')}</h2>
              <div className="chips">
                <button type="button" className={`chip ${linkTab === 'web' ? 'selected' : ''}`} onClick={() => setLinkTab('web')}>{tr('Web / URL')}</button>
                <button type="button" className={`chip ${linkTab === 'note' ? 'selected' : ''}`} onClick={() => setLinkTab('note')}>{tr('Note / Section')}</button>
              </div>
              {linkTab === 'web' ? (
                <>
                  <label>
                    {tr('Texte du lien')}
                    <input
                      value={linkLabel}
                      onChange={event => {
                        setLinkLabel(event.target.value)
                        setLinkLabelManual(event.target.value.trim().length > 0)
                      }}
                    />
                  </label>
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
                      placeholder={local('Chercher une note ou section…', 'Search a note or section…', 'Buscar una nota o sección…')}
                      value={linkPickerQuery}
                      onChange={event => setLinkPickerQuery(event.target.value)}
                    />
                  </label>
                  <div className="link-picker-list">
                    {filteredCandidates.map(({ candidate, headings }) => {
                      const label = candidate.title.trim() || tr('Sans titre')
                      const isCurrent = candidate.id === note.id
                      const isExpanded = Boolean(q) || isCurrent || linkExpandedIds.includes(candidate.id) || parsedDraft?.noteId === candidate.id
                      const isNoteSelected = parsedDraft?.noteId === candidate.id && !parsedDraft.slug
                      return (
                        <div key={candidate.id} className="link-picker-group">
                          <div className={`link-picker-note-row ${isNoteSelected ? 'selected' : ''}`}>
                            <button
                              type="button"
                              className="link-picker-item"
                              onClick={() => {
                                setLinkDraft(buildInternalPlumeLink(candidate.id))
                                if (!linkLabelManual) setLinkLabel(label)
                              }}
                            >
                              <FileText size={15} />
                              <span>
                                <strong>{isCurrent ? `${label} · ${local('Cette note', 'This note', 'Esta nota')}` : label}</strong>
                                {headings.length > 0 && !isExpanded && <small>{headings.length} section(s)</small>}
                              </span>
                            </button>
                            {headings.length > 0 && (
                              <button
                                type="button"
                                className="icon-button link-picker-expand"
                                aria-label={local('Afficher les sections', 'Show sections', 'Mostrar secciones')}
                                onClick={() => setLinkExpandedIds(prev =>
                                  prev.includes(candidate.id) ? prev.filter(id => id !== candidate.id) : [...prev, candidate.id],
                                )}
                              >
                                {isExpanded ? <ChevronUp size={16} /> : <ChevronDown size={16} />}
                              </button>
                            )}
                          </div>
                          {isExpanded && headings.map(h => {
                            const secTarget = h.blockId ?? h.slug
                            const isSecSelected = parsedDraft?.noteId === candidate.id && (parsedDraft.slug === h.blockId || parsedDraft.slug === h.slug)
                            return (
                              <button
                                key={`${candidate.id}_${secTarget}`}
                                type="button"
                                className={`link-picker-item link-picker-heading ${isSecSelected ? 'selected' : ''}`}
                                style={{ marginLeft: `${Math.min(2, Math.max(0, h.level - 1)) * 12 + 14}px` }}
                                onClick={() => {
                                  setLinkDraft(buildInternalPlumeLink(candidate.id, secTarget))
                                  if (!linkLabelManual) setLinkLabel(isCurrent ? h.text : `${label} › ${h.text}`)
                                }}
                              >
                                <Hash size={13} />
                                <span>{h.text}</span>
                              </button>
                            )
                          })}
                        </div>
                      )
                    })}
                  </div>
                  {parsedDraft && targetSummary && (
                    <div className="link-target-summary">
                      <strong>{local('Cible :', 'Target:', 'Destino:')} {targetSummary}</strong>
                      <label>
                        {tr('Texte du lien')}
                        <input
                          value={linkLabel}
                          onChange={event => {
                            setLinkLabel(event.target.value)
                            setLinkLabelManual(event.target.value.trim().length > 0)
                          }}
                        />
                      </label>
                    </div>
                  )}
                </>
              )}
              <div className="setting-actions">
                <button className="soft-button" disabled={!normalizeUserLinkInput(linkDraft ?? '')}>
                  {editingLinkTarget?.isExisting ? tr('Appliquer') : tr('Insérer')}
                </button>
                {editingLinkTarget?.canRemove && (
                  <button className="chip danger" type="button" onClick={removeActiveLink}>{tr('Retirer le lien')}</button>
                )}
                <button className="chip" type="button" onClick={closeLinkModal}>{tr('Annuler')}</button>
              </div>
            </form>
          </div>
        )
      })()}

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
              {tr('Taille du texte (cette note)')}
              <select value={note.paperSize ?? 16} onChange={event => update({ paperSize: Number(event.target.value) })}>
                {[14, 16, 18, 20, 24].map(size => <option key={size} value={size}>{size} px</option>)}
              </select>
            </label>
            {!external && !note.readOnly && (
              <div className="sort-field">
                <span>{tr('Mode')}</span>
                <div className="chips">
                  <button
                    type="button"
                    className={`chip ${!markdownSourceMode ? 'selected' : ''}`}
                    onClick={() => { if (markdownSourceMode) toggleMarkdownSourceMode() }}
                  >
                    {tr('Éditeur visuel')}
                  </button>
                  <button
                    type="button"
                    className={`chip ${markdownSourceMode ? 'selected' : ''}`}
                    onClick={() => { if (!markdownSourceMode) toggleMarkdownSourceMode() }}
                  >
                    {tr('Source Markdown')}
                  </button>
                </div>
              </div>
            )}
            <label className="sort-field">
              <input type="checkbox" checked={Boolean(note.readOnly)} onChange={event => onChange({ readOnly: event.target.checked })} />
              {tr('Lecture seule')}
            </label>
            <div className="stats-grid">
              <div><span>{tr('Mots')}</span><strong>{stats.words}</strong></div>
              <div><span>{tr('Lignes')}</span><strong>{stats.lines}</strong></div>
              <div><span>{tr('Caractères')}</span><strong>{stats.chars}</strong></div>
              <div><span>{tr('Format du document')}</span><strong>{tr('Blocs')} v{note.schemaVersion ?? PLUME_DOCUMENT_SCHEMA_VERSION}</strong></div>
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
                        const restoredDoc = rev.document
                          ? normalizeDocument(rev.document)
                          : markdownToDocument(rev.content, currentDoc, note.images ?? [])
                        onChange({
                          title: rev.title,
                          content: rev.content,
                          html: rev.html,
                          document: restoredDoc,
                          schemaVersion: rev.schemaVersion ?? restoredDoc.schemaVersion,
                        })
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
      {drawingModalState && (
        <DrawingEditorModal
          initialDocument={drawingModalState.initialDoc}
          initialTitle={drawingModalState.initialTitle}
          onClose={() => setDrawingModalState(null)}
          onSave={async ({ drawingJson, previewBlob, width, height, title }) => {
            const added = makeDrawingAttachment(
              drawingJson,
              previewBlob,
              width,
              height,
              drawingModalState.attachment,
            )
            if (!isSourceEditing && blockEditorRef.current) {
              if (drawingModalState.blockId) {
                blockEditorRef.current.updateDrawingAttachment(drawingModalState.blockId, added, title)
              } else {
                blockEditorRef.current.insertDrawingAttachment(added, title)
              }
            } else {
              const images = drawingModalState.attachment
                ? (currentRevision.current.images ?? []).map(a => (a.id === drawingModalState.attachment!.id ? added : a))
                : [...(currentRevision.current.images ?? []), added]
              const line = `![✏️ ${title || tr('Dessin')}](.plume-assets/${added.filename})<!--plume-draw:${added.companionFilename ?? ''}-->`
              const content = `${currentRevision.current.content}${currentRevision.current.content.endsWith('\n') || !currentRevision.current.content ? '' : '\n'}${line}\n`
              const nextDoc = markdownToDocument(content, currentDoc, images)
              update({ images, content, document: nextDoc, schemaVersion: nextDoc.schemaVersion })
            }
            setDrawingModalState(null)
          }}
        />
      )}

      {voiceModalOpen && (
        <VoiceRecordingModal
          onClose={() => setVoiceModalOpen(false)}
          onImportAudioFile={() => audioPicker.current?.click()}
          onSave={audio => {
            if (!isSourceEditing && blockEditorRef.current) {
              blockEditorRef.current.insertAudioAttachment(audio)
            } else {
              const line = `[🎵 ${audio.filename}](.plume-assets/${audio.filename})`
              const images = [...(currentRevision.current.images ?? []), audio]
              const content = `${currentRevision.current.content}${currentRevision.current.content.endsWith('\n') || !currentRevision.current.content ? '' : '\n'}${line}\n`
              const nextDoc = markdownToDocument(content, currentDoc, images)
              update({ images, content, document: nextDoc, schemaVersion: nextDoc.schemaVersion })
            }
            setVoiceModalOpen(false)
          }}
        />
      )}
    </main>
  )
}
