import {
  forwardRef,
  useEffect,
  useImperativeHandle,
  useLayoutEffect,
  useRef,
  useState,
  type ClipboardEvent,
  type KeyboardEvent,
} from 'react'
import {
  AlertTriangle,
  Bold,
  Code,
  Columns2,
  Highlighter,
  Info,
  Italic,
  Lightbulb,
  Link as LinkIcon,
  Pen,
  Plus,
  Rows2,
  Strikethrough,
  Trash2,
  Underline,
} from 'lucide-react'
import {
  applyLinkInRange,
  clearMarksInRange,
  extractSelectedLines,
  listItemsToMergedRuns,
  mergeAdjacentRuns,
  newBlockId,
  parseInternalPlumeLink,
  removeLinkInRange,
  runsPlainText,
  setTextColorInRange,
  splitRunsAtOffset,
  splitRunsByLine,
  toggleMarkInRange,
  type BlockListStyle,
  type CalloutTone,
  type PlumeBlock,
  type PlumeDocument,
  type TextMarks,
  type TextRun,
} from './blockDocument'
import { clipboardImageFiles, type NoteAttachment } from './images'
import { hasRawUrl, linkifyPlainTextToHtml } from './linkUtils'
import { tr } from './locale'
import { sanitize, type Note } from './notes'
import { VoicePlayerCard } from './VoicePlayerCard'
import { WordImageBlock } from './WordImageBlock'

export interface BlockSelectionState {
  activeBlockId: string | null
  activeBlockType: PlumeBlock['type'] | null
  headingLevel?: number
  listStyle?: BlockListStyle
  activeMarks: {
    bold: boolean
    italic: boolean
    underline: boolean
    strikethrough: boolean
    code: boolean
    highlight: boolean
  }
  activeLink: {
    href: string
    label: string
  } | null
  inTable: boolean
}

export interface BlockLinkDraft {
  href: string
  label: string
  isExisting: boolean
  canRemove: boolean
}

export interface BlockEditorHandle {
  toggleMark(mark: 'bold' | 'italic' | 'underline' | 'strikethrough' | 'code' | 'highlight'): void
  setTextColor(hex: string): void
  clearMarks(): void
  setBlockType(
    type: 'paragraph' | 'heading' | 'quote' | 'callout' | 'code' | 'divider' | 'bullet' | 'ordered' | 'checklist',
    headingLevel?: number,
  ): void
  indentList(delta: number): void
  insertTable(): void
  mutateTable(action: 'add-row' | 'add-col' | 'del-row' | 'del-col' | 'del-table'): void
  insertImageAttachments(added: NoteAttachment[]): void
  insertAudioAttachment(added: NoteAttachment): void
  insertDrawingAttachment(added: NoteAttachment, title?: string): void
  updateDrawingAttachment(blockId: string, updated: NoteAttachment, title?: string): void
  insertText(text: string): void
  applyLink(label: string, href: string, noteId?: string, blockId?: string): void
  removeLink(): void
  scrollToBlock(blockId: string): void
}

interface Props {
  doc: PlumeDocument
  attachments: NoteAttachment[]
  assetUrls: Record<string, string>
  readOnly?: boolean
  plainTextOnly?: boolean
  smartPaste?: boolean
  linkableNotes?: Note[]
  onChangeDocument: (doc: PlumeDocument, nextAttachments?: NoteAttachment[]) => void
  onUpdateAttachments: (attachments: NoteAttachment[]) => void
  onOpenInternalLink: (href: string) => void
  onOpenImageViewer: (imageId: string) => void
  onPasteImages: (files: File[], insertAfterBlockId?: string) => void
  onSelectionChange: (state: BlockSelectionState) => void
  onRequestLinkEdit: (draft: BlockLinkDraft) => void
  onActiveTableChange: (active: boolean) => void
  onCopyImage?: (image: NoteAttachment) => void
  onCutImage?: (image: NoteAttachment) => void
  drawingEnabled?: boolean
  onEditDrawing?: (blockId: string, attachment: NoteAttachment | undefined, title: string) => void
}

type SurfaceTarget =
  | { kind: 'block'; blockId: string }
  | { kind: 'list-item'; blockId: string; itemId: string }
  | { kind: 'table-cell'; blockId: string; rowId: string; cellId: string; rowIdx: number; colIdx: number }

function surfaceKey(target: SurfaceTarget): string {
  if (target.kind === 'block') return `b:${target.blockId}`
  if (target.kind === 'list-item') return `l:${target.blockId}:${target.itemId}`
  return `t:${target.blockId}:${target.rowId}:${target.cellId}`
}

function escapeHtml(text: string): string {
  return text.replace(/[&<>"']/g, ch => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[ch]!)
}

export function runsToEditableHtml(runs: TextRun[]): string {
  if (!runs.length) return ''
  return runs
    .map(run => {
      if (!run.text) return ''
      let html = escapeHtml(run.text).replaceAll('\n', '<br>')
      const m = run.marks
      if (!m) return html
      if (m.code) {
        html = `<code>${html}</code>`
      } else {
        if (m.bold) html = `<strong>${html}</strong>`
        if (m.italic) html = `<em>${html}</em>`
        if (m.underline) html = `<u>${html}</u>`
        if (m.strikethrough) html = `<s>${html}</s>`
        if (m.highlightColor) html = `<mark style="background-color:${escapeHtml(m.highlightColor)}">${html}</mark>`
        if (m.textColor) html = `<span style="color:${escapeHtml(m.textColor)}">${html}</span>`
      }
      if (m.link?.url) {
        const parsed = parseInternalPlumeLink(m.link.url)
        if (parsed) {
          html = `<a href="${escapeHtml(m.link.url)}" class="internal-link" data-plume-note="${escapeHtml(parsed.noteId)}"${parsed.targetId ? ` data-plume-slug="${escapeHtml(parsed.targetId)}"` : ''}>${html}</a>`
        } else {
          html = `<a href="${escapeHtml(m.link.url)}" target="_blank" rel="noopener noreferrer">${html}</a>`
        }
      }
      return html
    })
    .join('')
}

function rgbToHex(raw: string): string | undefined {
  const trimmed = raw.trim()
  if (/^#[0-9a-f]{6}$/i.test(trimmed)) return trimmed.toUpperCase()
  if (/^#[0-9a-f]{3}$/i.test(trimmed)) {
    return `#${trimmed[1]}${trimmed[1]}${trimmed[2]}${trimmed[2]}${trimmed[3]}${trimmed[3]}`.toUpperCase()
  }
  const m = /^rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)/i.exec(trimmed)
  if (!m) return undefined
  const hex = [m[1], m[2], m[3]]
    .map(n => Math.max(0, Math.min(255, Number(n))).toString(16).padStart(2, '0'))
    .join('')
    .toUpperCase()
  return `#${hex}`
}

export function htmlToRuns(root: HTMLElement): TextRun[] {
  const runs: TextRun[] = []

  function walk(node: Node, inherited: TextMarks, isTopChild: boolean) {
    if (node.nodeType === Node.TEXT_NODE) {
      const text = (node.textContent ?? '').replace(/\u200B/g, '')
      if (text) runs.push({ text, marks: { ...inherited } })
      return
    }
    if (node.nodeType !== Node.ELEMENT_NODE) return
    const el = node as HTMLElement
    const tag = el.tagName.toLowerCase()

    if (tag === 'br') {
      const isTrailingBr = el === root.lastChild && root.childNodes.length > 0 && !el.previousSibling
      if (!isTrailingBr) {
        runs.push({ text: '\n', marks: { ...inherited } })
      }
      return
    }

    const nextMarks: TextMarks = { ...inherited }
    if (tag === 'strong' || tag === 'b') nextMarks.bold = true
    if (tag === 'em' || tag === 'i') nextMarks.italic = true
    if (tag === 'u') nextMarks.underline = true
    if (tag === 's' || tag === 'strike' || tag === 'del') nextMarks.strikethrough = true
    if (tag === 'code') nextMarks.code = true
    if (tag === 'mark') {
      const bg = el.style.backgroundColor ? rgbToHex(el.style.backgroundColor) : undefined
      nextMarks.highlightColor = bg ?? '#FFF176'
    }
    if (tag === 'a') {
      const href = el.getAttribute('href') ?? ''
      if (href) {
        const parsed = parseInternalPlumeLink(href)
        nextMarks.link = parsed
          ? { url: href, noteId: parsed.noteId, blockId: parsed.targetId }
          : { url: href }
      }
    }

    const colorAttr = tag === 'font' ? el.getAttribute('color') : null
    const styleColor = el.style?.color || colorAttr
    if (styleColor) {
      const hex = rgbToHex(styleColor)
      if (hex) nextMarks.textColor = hex
    }
    const styleBg = el.style?.backgroundColor
    if (styleBg && styleBg !== 'transparent' && styleBg !== 'rgba(0, 0, 0, 0)') {
      const hex = rgbToHex(styleBg)
      if (hex && hex !== '#FFFFFF') nextMarks.highlightColor = hex
    }
    const fw = el.style?.fontWeight
    if (fw === 'bold' || Number(fw) >= 600) nextMarks.bold = true
    if (el.style?.fontStyle === 'italic') nextMarks.italic = true
    const td = el.style?.textDecorationLine || el.style?.textDecoration
    if (td?.includes('underline')) nextMarks.underline = true
    if (td?.includes('line-through')) nextMarks.strikethrough = true

    const isBlockDiv = tag === 'div' || tag === 'p'
    if (isBlockDiv && runs.length > 0 && !runs[runs.length - 1]?.text.endsWith('\n')) {
      runs.push({ text: '\n', marks: { ...inherited } })
    }

    Array.from(el.childNodes).forEach(child => walk(child, nextMarks, false))

    if (isBlockDiv && el.nextSibling && runs.length > 0 && !runs[runs.length - 1]?.text.endsWith('\n')) {
      runs.push({ text: '\n', marks: { ...inherited } })
    }
  }

  Array.from(root.childNodes).forEach(child => walk(child, {}, true))
  // Strip single trailing newline caused by trailing browser <br>
  const merged = mergeAdjacentRuns(runs)
  if (merged.length > 0 && merged[merged.length - 1].text === '\n') {
    const prev = merged[merged.length - 2]
    if (!prev || !prev.text.endsWith('\n')) {
      merged.pop()
    }
  }
  return merged
}

interface RichSurfaceProps {
  surfaceId: string
  runs: TextRun[]
  syncVersion: number
  readOnly?: boolean
  plainTextOnly?: boolean
  className?: string
  placeholder?: string
  ariaLabel: string
  smartPaste?: boolean
  registerRef: (id: string, el: HTMLDivElement | null) => void
  onFocusSurface: () => void
  onCommitRuns: (runs: TextRun[]) => void
  onKeyDown?: (event: KeyboardEvent<HTMLDivElement>) => void
  onSelectionUpdate: () => void
  onClickAnchor: (href: string, label: string, anchorEl: HTMLAnchorElement, modKey: boolean) => void
  onPasteImageFiles?: (files: File[]) => boolean
}

function RichTextSurface({
  surfaceId,
  runs,
  syncVersion,
  readOnly,
  plainTextOnly,
  className,
  placeholder,
  ariaLabel,
  smartPaste = true,
  registerRef,
  onFocusSurface,
  onCommitRuns,
  onKeyDown,
  onSelectionUpdate,
  onClickAnchor,
  onPasteImageFiles,
}: RichSurfaceProps) {
  const localRef = useRef<HTMLDivElement | null>(null)
  const lastAppliedVersion = useRef(-1)

  useLayoutEffect(() => {
    const el = localRef.current
    if (!el) return
    const isFocused = document.activeElement === el
    const targetHtml = runsToEditableHtml(runs)
    if (!isFocused || lastAppliedVersion.current !== syncVersion) {
      if (el.innerHTML !== targetHtml) {
        el.innerHTML = targetHtml
      }
      lastAppliedVersion.current = syncVersion
    }
  }, [runs, syncVersion])

  return (
    <div
      ref={el => {
        localRef.current = el
        registerRef(surfaceId, el)
      }}
      className={`block-rich-input ${className ?? ''}`}
      role="textbox"
      aria-label={ariaLabel}
      aria-multiline="true"
      data-placeholder={placeholder}
      contentEditable={readOnly ? false : plainTextOnly ? 'plaintext-only' : true}
      suppressContentEditableWarning
      onFocus={() => {
        onFocusSurface()
        onSelectionUpdate()
      }}
      onInput={event => {
        const el = event.currentTarget
        onCommitRuns(htmlToRuns(el))
      }}
      onKeyDown={onKeyDown}
      onKeyUp={() => onSelectionUpdate()}
      onMouseUp={() => onSelectionUpdate()}
      onClick={event => {
        const target = event.target instanceof Element ? event.target : null
        const anchor = target?.closest<HTMLAnchorElement>('a[href]')
        if (anchor) {
          const href = anchor.getAttribute('href') ?? ''
          if (href) {
            if (event.metaKey || event.ctrlKey || href.startsWith('plume://')) {
              event.preventDefault()
            }
            onClickAnchor(href, anchor.textContent?.trim() || href, anchor, event.metaKey || event.ctrlKey)
            return
          }
        }
        onSelectionUpdate()
      }}
      onPaste={(event: ClipboardEvent<HTMLDivElement>) => {
        event.stopPropagation()
        if (readOnly) return
        const files = clipboardImageFiles(event.clipboardData)
        if (files.length && onPasteImageFiles?.(files)) {
          event.preventDefault()
          return
        }
        if (plainTextOnly || !smartPaste) {
          event.preventDefault()
          document.execCommand('insertText', false, event.clipboardData.getData('text/plain'))
          onCommitRuns(htmlToRuns(event.currentTarget))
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
        onCommitRuns(htmlToRuns(event.currentTarget))
      }}
    />
  )
}

export const BlockEditor = forwardRef<BlockEditorHandle, Props>(function BlockEditor(
  {
    doc,
    attachments,
    assetUrls,
    readOnly = false,
    plainTextOnly = false,
    smartPaste = true,
    onChangeDocument,
    onUpdateAttachments: _onUpdateAttachments,
    onOpenInternalLink,
    onOpenImageViewer,
    onPasteImages,
    onSelectionChange,
    onRequestLinkEdit,
    onActiveTableChange,
    onCopyImage,
    onCutImage,
    drawingEnabled = true,
    onEditDrawing,
  },
  ref,
) {
  const surfaceRefs = useRef(new Map<string, HTMLDivElement>())
  const [syncVersion, setSyncVersion] = useState(0)
  const [activeSurface, setActiveSurface] = useState<SurfaceTarget | null>(() =>
    doc.blocks[0] ? { kind: 'block', blockId: doc.blocks[0].id } : null,
  )
  const savedRangeRef = useRef<{ key: string; range: Range } | null>(null)
  const savedOffsetsRef = useRef<{ key: string; start: number; end: number } | null>(null)
  const pendingFocusKeyRef = useRef<{ key: string; collapseToEnd: boolean } | null>(null)
  const [flashedBlockId, setFlashedBlockId] = useState<string | null>(null)
  const [floatingSel, setFloatingSel] = useState<{
    left: number
    top: number
    bold: boolean
    italic: boolean
    underline: boolean
    strikethrough: boolean
    code: boolean
    highlight: boolean
    hasLink: boolean
  } | null>(null)

  const registerSurface = (id: string, el: HTMLDivElement | null) => {
    if (el) surfaceRefs.current.set(id, el)
    else surfaceRefs.current.delete(id)
  }

  useEffect(() => {
    const pending = pendingFocusKeyRef.current
    if (!pending) return
    const el = surfaceRefs.current.get(pending.key)
    if (!el) return
    pendingFocusKeyRef.current = null
    el.focus()
    const range = document.createRange()
    range.selectNodeContents(el)
    range.collapse(!pending.collapseToEnd)
    const sel = window.getSelection()
    sel?.removeAllRanges()
    sel?.addRange(range)
  })

  function focusSurfaceLater(target: SurfaceTarget, collapseToEnd = true) {
    setActiveSurface(target)
    pendingFocusKeyRef.current = { key: surfaceKey(target), collapseToEnd }
  }

  function updateBlocks(
    mutator: (blocks: PlumeBlock[]) => PlumeBlock[],
    bumpSync = false,
    nextAttachments?: NoteAttachment[],
  ) {
    const nextBlocks = mutator(doc.blocks)
    const normalized = nextBlocks.length > 0 ? nextBlocks : [{ id: newBlockId(), type: 'paragraph', runs: [] } as PlumeBlock]
    if (bumpSync) setSyncVersion(v => v + 1)
    onChangeDocument({ ...doc, blocks: normalized }, nextAttachments)
  }

  function setTargetRuns(target: SurfaceTarget, runs: TextRun[], bumpSync = false) {
    updateBlocks(
      blocks =>
        blocks.map(b => {
          if (b.id !== target.blockId) return b
          if (target.kind === 'block' && (b.type === 'paragraph' || b.type === 'heading' || b.type === 'quote' || b.type === 'callout')) {
            return { ...b, runs }
          }
          if (target.kind === 'list-item' && b.type === 'list') {
            return {
              ...b,
              items: b.items.map(it => (it.id === target.itemId ? { ...it, runs } : it)),
            }
          }
          if (target.kind === 'table-cell' && b.type === 'table') {
            return {
              ...b,
              rows: b.rows.map(r =>
                r.id === target.rowId
                  ? { ...r, cells: r.cells.map(c => (c.id === target.cellId ? { ...c, runs } : c)) }
                  : r,
              ),
            }
          }
          return b
        }),
      bumpSync,
    )
  }

  function saveCurrentSelection() {
    const sel = window.getSelection()
    const range = sel?.rangeCount ? sel.getRangeAt(0) : null
    if (!range) return
    for (const [key, el] of surfaceRefs.current.entries()) {
      if (el.contains(range.commonAncestorContainer)) {
        savedRangeRef.current = { key, range: range.cloneRange() }
        const s = offsetWithinSurface(el, range.startContainer, range.startOffset)
        const e = offsetWithinSurface(el, range.endContainer, range.endOffset)
        savedOffsetsRef.current = { key, start: Math.min(s, e), end: Math.max(s, e) }
        return
      }
    }
  }

  function getSavedOffsetsForTarget(target: SurfaceTarget, fullLen: number): { start: number; end: number } | null {
    const key = surfaceKey(target)
    const sel = window.getSelection()
    const el = surfaceRefs.current.get(key)
    if (sel?.rangeCount && el) {
      const range = sel.getRangeAt(0)
      if (el.contains(range.commonAncestorContainer)) {
        const s = offsetWithinSurface(el, range.startContainer, range.startOffset)
        const e = offsetWithinSurface(el, range.endContainer, range.endOffset)
        return {
          start: Math.max(0, Math.min(fullLen, Math.min(s, e))),
          end: Math.max(0, Math.min(fullLen, Math.max(s, e))),
        }
      }
    }
    const saved = savedOffsetsRef.current
    if (saved && saved.key === key) {
      return {
        start: Math.max(0, Math.min(fullLen, saved.start)),
        end: Math.max(0, Math.min(fullLen, saved.end)),
      }
    }
    return null
  }

  function emitSelectionState(targetOverride?: SurfaceTarget | null) {
    saveCurrentSelection()
    const target = targetOverride ?? activeSurface
    const block = target ? doc.blocks.find(b => b.id === target.blockId) : undefined
    const inTable = block?.type === 'table' || target?.kind === 'table-cell'
    onActiveTableChange(Boolean(inTable))

    let activeLink: { href: string; label: string } | null = null
    const sel = window.getSelection()
    const anchorNode = sel?.anchorNode
    const anchorEl = (anchorNode instanceof Element ? anchorNode : anchorNode?.parentElement)?.closest('a[href]')
    if (anchorEl instanceof HTMLAnchorElement) {
      const href = anchorEl.getAttribute('href') ?? ''
      if (href) activeLink = { href, label: anchorEl.textContent?.trim() || href }
    }

    const activeMarks = {
      bold: (() => { try { return document.queryCommandState('bold') } catch { return false } })(),
      italic: (() => { try { return document.queryCommandState('italic') } catch { return false } })(),
      underline: (() => { try { return document.queryCommandState('underline') } catch { return false } })(),
      strikethrough: (() => { try { return document.queryCommandState('strikeThrough') } catch { return false } })(),
      code: Boolean((anchorNode instanceof Element ? anchorNode : anchorNode?.parentElement)?.closest('code')),
      highlight: Boolean((anchorNode instanceof Element ? anchorNode : anchorNode?.parentElement)?.closest('mark')),
    }

    const hasSelection = Boolean(sel && sel.rangeCount > 0 && !sel.isCollapsed && sel.toString().trim().length > 0)
    if (hasSelection && !readOnly && sel) {
      const range = sel.getRangeAt(0)
      const activeEl = target ? surfaceRefs.current.get(surfaceKey(target)) : undefined
      if (activeEl && activeEl.contains(range.commonAncestorContainer)) {
        const rect = range.getBoundingClientRect()
        if (rect.width > 0 || rect.height > 0) {
          const halfW = 148
          const left = Math.max(halfW + 10, Math.min(window.innerWidth - halfW - 10, rect.left + rect.width / 2))
          const top = rect.top > 58 ? rect.top - 48 : rect.bottom + 8
          setFloatingSel({
            left,
            top,
            bold: activeMarks.bold,
            italic: activeMarks.italic,
            underline: activeMarks.underline,
            strikethrough: activeMarks.strikethrough,
            code: activeMarks.code,
            highlight: activeMarks.highlight,
            hasLink: Boolean(activeLink),
          })
        } else {
          setFloatingSel(null)
        }
      } else {
        setFloatingSel(null)
      }
    } else {
      setFloatingSel(null)
    }

    onSelectionChange({
      activeBlockId: block?.id ?? null,
      activeBlockType: block?.type ?? null,
      headingLevel: block?.type === 'heading' ? block.level : undefined,
      listStyle: block?.type === 'list' ? block.style : undefined,
      activeMarks,
      activeLink,
      inTable: Boolean(inTable),
    })
  }

  function activeEditableElement(): { target: SurfaceTarget; el: HTMLDivElement } | null {
    const target = activeSurface
    if (!target) return null
    const el = surfaceRefs.current.get(surfaceKey(target))
    if (!el) return null
    return { target, el }
  }

  function restoreSavedSelection(el: HTMLDivElement, key: string) {
    el.focus()
    const saved = savedRangeRef.current
    if (saved && saved.key === key && el.contains(saved.range.commonAncestorContainer)) {
      const sel = window.getSelection()
      sel?.removeAllRanges()
      sel?.addRange(saved.range)
    }
  }

  function offsetWithinSurface(el: HTMLDivElement, container: Node, nodeOffset: number): number {
    let total = 0
    const walk = (node: Node): boolean => {
      if (node === container) {
        if (node.nodeType === Node.TEXT_NODE) {
          total += Math.min(nodeOffset, (node.textContent ?? '').length)
        } else {
          for (let i = 0; i < Math.min(nodeOffset, node.childNodes.length); i++) {
            const child = node.childNodes[i]
            if (child instanceof HTMLBRElement) total += 1
            else total += (child.textContent ?? '').length
          }
        }
        return true
      }
      if (node.nodeType === Node.TEXT_NODE) {
        total += (node.textContent ?? '').length
        return false
      }
      if (node instanceof HTMLBRElement) {
        total += 1
        return false
      }
      for (let i = 0; i < node.childNodes.length; i++) {
        if (walk(node.childNodes[i])) return true
      }
      return false
    }
    walk(el)
    return total
  }

  function getSavedOffsetsForBlock(blockId: string, fullLen: number): { start: number; end: number } | null {
    const saved = savedRangeRef.current
    const key = surfaceKey({ kind: 'block', blockId })
    const el = surfaceRefs.current.get(key)
    if (!saved || saved.key !== key || !el || !el.contains(saved.range.commonAncestorContainer)) {
      return null
    }
    const s = offsetWithinSurface(el, saved.range.startContainer, saved.range.startOffset)
    const e = offsetWithinSurface(el, saved.range.endContainer, saved.range.endOffset)
    const start = Math.max(0, Math.min(fullLen, Math.min(s, e)))
    const end = Math.max(start, Math.min(fullLen, Math.max(s, e)))
    return { start, end }
  }

  function insertBlocksSplittingAtCursor(
    blocksToInsert: PlumeBlock[],
    focusTargetAfter?: SurfaceTarget,
    ensureTrailingParagraph = false,
    nextAttachments?: NoteAttachment[],
  ) {
    const targetId = activeSurface?.blockId ?? doc.blocks[doc.blocks.length - 1]?.id
    const idx = doc.blocks.findIndex(b => b.id === targetId)
    const insertAt = idx >= 0 ? idx : doc.blocks.length - 1
    const current = doc.blocks[insertAt]

    if (current && current.type === 'paragraph') {
      const plain = runsPlainText(current.runs)
      const indent = current.indent ?? 0
      if (!plain.trim()) {
        const trailing: PlumeBlock[] =
          ensureTrailingParagraph && blocksToInsert.every(b => b.type !== 'paragraph')
            ? [{ id: newBlockId(), type: 'paragraph', runs: [], ...(indent > 0 ? { indent } : {}) }]
            : []
        updateBlocks(
          blocks => [...blocks.slice(0, insertAt), ...blocksToInsert, ...trailing, ...blocks.slice(insertAt + 1)],
          true,
          nextAttachments,
        )
        if (focusTargetAfter) focusSurfaceLater(focusTargetAfter)
        return
      }
      const offsets = getSavedOffsetsForBlock(current.id, plain.length)
      if (offsets) {
        const [beforeRaw, afterRaw] = splitRunsAtOffset(current.runs, offsets.start)
        const beforeText = runsPlainText(beforeRaw)
        const beforeRuns = beforeText.endsWith('\n') ? splitRunsAtOffset(beforeRaw, beforeText.length - 1)[0] : beforeRaw
        const afterText = runsPlainText(afterRaw)
        const afterRuns = afterText.startsWith('\n') ? splitRunsAtOffset(afterRaw, 1)[1] : afterRaw
        const replacements: PlumeBlock[] = []
        if (runsPlainText(beforeRuns).length > 0) {
          replacements.push({
            id: current.id,
            type: 'paragraph',
            runs: beforeRuns,
            ...(indent > 0 ? { indent } : {}),
          })
        }
        replacements.push(...blocksToInsert)
        if (runsPlainText(afterRuns).length > 0) {
          replacements.push({
            id: newBlockId(),
            type: 'paragraph',
            runs: afterRuns,
            ...(indent > 0 ? { indent } : {}),
          })
        } else if (ensureTrailingParagraph && blocksToInsert.every(b => b.type !== 'paragraph')) {
          replacements.push({
            id: newBlockId(),
            type: 'paragraph',
            runs: [],
            ...(indent > 0 ? { indent } : {}),
          })
        }
        updateBlocks(
          blocks => [...blocks.slice(0, insertAt), ...replacements, ...blocks.slice(insertAt + 1)],
          true,
          nextAttachments,
        )
        if (focusTargetAfter) focusSurfaceLater(focusTargetAfter)
        return
      }
    }

    const trailing: PlumeBlock[] =
      ensureTrailingParagraph && blocksToInsert.every(b => b.type !== 'paragraph')
        ? [{ id: newBlockId(), type: 'paragraph', runs: [] }]
        : []
    updateBlocks(
      blocks => [...blocks.slice(0, insertAt + 1), ...blocksToInsert, ...trailing, ...blocks.slice(insertAt + 1)],
      true,
      nextAttachments,
    )
    if (focusTargetAfter) focusSurfaceLater(focusTargetAfter)
  }

  function mutateTableBlock(
    blockId: string,
    action: 'add-row' | 'add-col' | 'del-row' | 'del-col' | 'del-table',
    focusRowIdx = 0,
    focusColIdx = 0,
  ) {
    if (action === 'del-table') {
      const idx = doc.blocks.findIndex(b => b.id === blockId)
      updateBlocks(blocks => blocks.filter(b => b.id !== blockId), true)
      const fallback = doc.blocks[Math.max(0, idx - 1)]
      if (fallback && fallback.id !== blockId) {
        setActiveSurface({ kind: 'block', blockId: fallback.id })
      }
      onActiveTableChange(false)
      return
    }
    const tableBlock = doc.blocks.find(b => b.id === blockId)
    if (!tableBlock || tableBlock.type !== 'table') return
    const rows = tableBlock.rows
    const colCount = Math.max(1, rows[0]?.cells.length ?? 1)

    if (action === 'add-row') {
      const newRow = {
        id: newBlockId(),
        isHeader: false,
        cells: Array.from({ length: colCount }, () => ({ id: newBlockId(), runs: [] })),
      }
      const insertAt = Math.min(rows.length, Math.max(1, focusRowIdx + 1))
      const nextRows = [...rows.slice(0, insertAt), newRow, ...rows.slice(insertAt)]
      updateBlocks(blocks => blocks.map(b => (b.id === blockId ? { ...tableBlock, rows: nextRows } : b)), true)
      const targetCell = newRow.cells[Math.min(focusColIdx, newRow.cells.length - 1)]
      if (targetCell) {
        focusSurfaceLater({
          kind: 'table-cell',
          blockId,
          rowId: newRow.id,
          cellId: targetCell.id,
          rowIdx: insertAt,
          colIdx: Math.min(focusColIdx, newRow.cells.length - 1),
        })
      }
      return
    }

    if (action === 'add-col') {
      const insertAt = Math.min(colCount, Math.max(0, focusColIdx + 1))
      const nextRows = rows.map(r => {
        const nextCells = [...r.cells]
        nextCells.splice(insertAt, 0, { id: newBlockId(), runs: [] })
        return { ...r, cells: nextCells }
      })
      updateBlocks(blocks => blocks.map(b => (b.id === blockId ? { ...tableBlock, rows: nextRows } : b)), true)
      const targetRow = nextRows[Math.min(focusRowIdx, nextRows.length - 1)]
      const targetCell = targetRow?.cells[insertAt]
      if (targetRow && targetCell) {
        focusSurfaceLater({
          kind: 'table-cell',
          blockId,
          rowId: targetRow.id,
          cellId: targetCell.id,
          rowIdx: Math.min(focusRowIdx, nextRows.length - 1),
          colIdx: insertAt,
        })
      }
      return
    }

    if (action === 'del-row' && rows.length > 1) {
      const removeIdx = Math.max(0, Math.min(rows.length - 1, focusRowIdx))
      const nextRows = rows.filter((_, idx) => idx !== removeIdx).map((r, idx) => ({ ...r, isHeader: idx === 0 }))
      updateBlocks(blocks => blocks.map(b => (b.id === blockId ? { ...tableBlock, rows: nextRows } : b)), true)
      const nextRowIdx = Math.max(0, Math.min(nextRows.length - 1, removeIdx))
      const targetRow = nextRows[nextRowIdx]
      const targetCell = targetRow?.cells[Math.min(focusColIdx, (targetRow?.cells.length ?? 1) - 1)]
      if (targetRow && targetCell) {
        focusSurfaceLater({
          kind: 'table-cell',
          blockId,
          rowId: targetRow.id,
          cellId: targetCell.id,
          rowIdx: nextRowIdx,
          colIdx: Math.min(focusColIdx, targetRow.cells.length - 1),
        })
      }
      return
    }

    if (action === 'del-col' && colCount > 1) {
      const removeColIdx = Math.max(0, Math.min(colCount - 1, focusColIdx))
      const nextRows = rows.map(r => ({ ...r, cells: r.cells.filter((_, idx) => idx !== removeColIdx) }))
      updateBlocks(blocks => blocks.map(b => (b.id === blockId ? { ...tableBlock, rows: nextRows } : b)), true)
      const nextColIdx = Math.max(0, Math.min(colCount - 2, removeColIdx))
      const targetRow = nextRows[Math.min(focusRowIdx, nextRows.length - 1)]
      const targetCell = targetRow?.cells[nextColIdx]
      if (targetRow && targetCell) {
        focusSurfaceLater({
          kind: 'table-cell',
          blockId,
          rowId: targetRow.id,
          cellId: targetCell.id,
          rowIdx: Math.min(focusRowIdx, nextRows.length - 1),
          colIdx: nextColIdx,
        })
      }
    }
  }

  function toggleMark(mark: 'bold' | 'italic' | 'underline' | 'strikethrough' | 'code' | 'highlight') {
    const active = activeEditableElement()
    if (!active || readOnly) return
    const liveRuns = htmlToRuns(active.el)
    const plainLen = runsPlainText(liveRuns).length
    const offsets = getSavedOffsetsForTarget(active.target, plainLen)
    if (offsets && offsets.end > offsets.start) {
      const nextRuns = toggleMarkInRange(liveRuns, offsets.start, offsets.end, mark, '#FFF176')
      setTargetRuns(active.target, nextRuns, true)
      savedOffsetsRef.current = { key: surfaceKey(active.target), start: offsets.start, end: offsets.end }
      window.setTimeout(() => emitSelectionState(active.target), 0)
      return
    }
    // Collapsed cursor: toggle native typing state so newly typed text receives the mark
    restoreSavedSelection(active.el, surfaceKey(active.target))
    if (mark === 'bold' || mark === 'italic' || mark === 'underline') {
      document.execCommand(mark, false)
    } else if (mark === 'strikethrough') {
      document.execCommand('strikeThrough', false)
    } else if (mark === 'highlight') {
      document.execCommand('hiliteColor', false, '#FFF176')
    } else if (mark === 'code') {
      const sel = window.getSelection()
      const anchorEl = (sel?.anchorNode instanceof Element ? sel.anchorNode : sel?.anchorNode?.parentElement)?.closest('code')
      if (anchorEl && anchorEl.parentNode) {
        const textNode = document.createTextNode(anchorEl.textContent ?? '')
        anchorEl.parentNode.replaceChild(textNode, anchorEl)
        anchorEl.parentNode.normalize()
      } else {
        document.execCommand('insertHTML', false, '<code>\u200B</code>')
      }
    }
    setTargetRuns(active.target, htmlToRuns(active.el))
    emitSelectionState(active.target)
  }

  useImperativeHandle(ref, () => ({
    toggleMark,

    setTextColor(hex) {
      const active = activeEditableElement()
      if (!active || readOnly) return
      const liveRuns = htmlToRuns(active.el)
      const plainLen = runsPlainText(liveRuns).length
      const offsets = getSavedOffsetsForTarget(active.target, plainLen)
      if (offsets && offsets.end > offsets.start) {
        const nextRuns = setTextColorInRange(liveRuns, offsets.start, offsets.end, hex)
        setTargetRuns(active.target, nextRuns, true)
        savedOffsetsRef.current = { key: surfaceKey(active.target), start: offsets.start, end: offsets.end }
        window.setTimeout(() => emitSelectionState(active.target), 0)
        return
      }
      restoreSavedSelection(active.el, surfaceKey(active.target))
      document.execCommand('foreColor', false, hex)
      setTargetRuns(active.target, htmlToRuns(active.el))
      emitSelectionState(active.target)
    },

    clearMarks() {
      const active = activeEditableElement()
      if (!active || readOnly) return
      const liveRuns = htmlToRuns(active.el)
      const plainLen = runsPlainText(liveRuns).length
      const offsets = getSavedOffsetsForTarget(active.target, plainLen)
      if (offsets && offsets.end > offsets.start) {
        const nextRuns = clearMarksInRange(liveRuns, offsets.start, offsets.end)
        setTargetRuns(active.target, nextRuns, true)
        savedOffsetsRef.current = { key: surfaceKey(active.target), start: offsets.start, end: offsets.end }
        window.setTimeout(() => emitSelectionState(active.target), 0)
        return
      }
      // Collapsed cursor: only clear typing marks, never wipe the whole paragraph
      restoreSavedSelection(active.el, surfaceKey(active.target))
      document.execCommand('removeFormat', false)
      emitSelectionState(active.target)
    },

    setBlockType(type, headingLevel) {
      if (readOnly) return
      const targetId = activeSurface?.blockId ?? doc.blocks[doc.blocks.length - 1]?.id
      const idx = doc.blocks.findIndex(b => b.id === targetId)
      const insertAt = idx >= 0 ? idx : doc.blocks.length - 1
      const current = doc.blocks[insertAt]

      const existingRuns: TextRun[] =
        current?.type === 'paragraph' || current?.type === 'heading' || current?.type === 'quote' || current?.type === 'callout'
          ? current.runs
          : current?.type === 'list'
            ? listItemsToMergedRuns(current.items)
            : []

      if (type === 'divider') {
        const divBlock: PlumeBlock = { id: newBlockId(), type: 'divider' }
        const paraBlock: PlumeBlock = { id: newBlockId(), type: 'paragraph', runs: [] }
        insertBlocksSplittingAtCursor([divBlock, paraBlock], { kind: 'block', blockId: paraBlock.id }, false)
        return
      }

      if (type === 'code') {
        const codeBlock: PlumeBlock = { id: newBlockId(), type: 'code', language: '', code: '' }
        insertBlocksSplittingAtCursor([codeBlock], undefined, true)
        return
      }

      if (type === 'callout') {
        if (current?.type === 'callout') {
          const nextTone: CalloutTone = current.tone === 'info' ? 'warning' : current.tone === 'warning' ? 'tip' : 'info'
          updateBlocks(blocks => blocks.map(b => (b.id === current.id ? { ...current, tone: nextTone } : b)), false)
          return
        }
        if (current?.type === 'paragraph') {
          const plain = runsPlainText(current.runs)
          const indent = current.indent ?? 0
          if (!plain.trim()) {
            const c: PlumeBlock = { id: current.id, type: 'callout', tone: 'info', runs: [] }
            updateBlocks(blocks => blocks.map(b => (b.id === current.id ? c : b)), true)
            focusSurfaceLater({ kind: 'block', blockId: c.id })
            return
          }
          const offsets = getSavedOffsetsForBlock(current.id, plain.length)
          if (offsets && offsets.end > offsets.start) {
            const [beforeRuns, restRuns] = splitRunsAtOffset(current.runs, offsets.start)
            const [selectedRuns, afterRuns] = splitRunsAtOffset(restRuns, offsets.end - offsets.start)
            const calloutBlock: PlumeBlock = { id: newBlockId(), type: 'callout', tone: 'info', runs: selectedRuns }
            const replacements: PlumeBlock[] = []
            if (beforeRuns.length) {
              replacements.push({ id: current.id, type: 'paragraph', runs: beforeRuns, ...(indent > 0 ? { indent } : {}) })
            }
            replacements.push(calloutBlock)
            if (afterRuns.length) {
              replacements.push({ id: newBlockId(), type: 'paragraph', runs: afterRuns, ...(indent > 0 ? { indent } : {}) })
            }
            updateBlocks(blocks => [...blocks.slice(0, insertAt), ...replacements, ...blocks.slice(insertAt + 1)], true)
            focusSurfaceLater({ kind: 'block', blockId: calloutBlock.id })
            return
          }
        }
        const calloutBlock: PlumeBlock = { id: newBlockId(), type: 'callout', tone: 'info', runs: [] }
        insertBlocksSplittingAtCursor([calloutBlock], { kind: 'block', blockId: calloutBlock.id }, true)
        return
      }

      if (type === 'heading') {
        const nextLevel = headingLevel !== undefined
          ? Math.min(6, Math.max(1, headingLevel))
          : current?.type === 'heading'
            ? (current.level % 6) + 1
            : 2
        if (current?.type === 'paragraph') {
          const plain = runsPlainText(current.runs)
          if (plain.includes('\n')) {
            const offsets = getSavedOffsetsForBlock(current.id, plain.length) ?? { start: 0, end: 0 }
            const { before, selected, after } = extractSelectedLines(current.runs, offsets.start, offsets.end)
            const indent = current.indent ?? 0
            const headingBlock: PlumeBlock = { id: newBlockId(), type: 'heading', level: nextLevel, runs: selected }
            const replacements: PlumeBlock[] = []
            if (before.length) {
              replacements.push({ id: current.id, type: 'paragraph', runs: before, ...(indent > 0 ? { indent } : {}) })
            }
            replacements.push(headingBlock)
            if (after.length) {
              replacements.push({ id: newBlockId(), type: 'paragraph', runs: after, ...(indent > 0 ? { indent } : {}) })
            }
            updateBlocks(blocks => [...blocks.slice(0, insertAt), ...replacements, ...blocks.slice(insertAt + 1)], true)
            focusSurfaceLater({ kind: 'block', blockId: headingBlock.id })
            return
          }
        }
        const id = current?.id ?? newBlockId()
        const replacement: PlumeBlock = { id, type: 'heading', level: nextLevel, runs: existingRuns }
        if (current) {
          updateBlocks(blocks => blocks.map(b => (b.id === current.id ? replacement : b)), true)
          focusSurfaceLater({ kind: 'block', blockId: replacement.id })
        }
        return
      }

      if (type === 'bullet' || type === 'ordered' || type === 'checklist') {
        if (current?.type === 'list') {
          const replacement: PlumeBlock = { ...current, style: type }
          updateBlocks(blocks => blocks.map(b => (b.id === current.id ? replacement : b)), true)
          if (replacement.items[0]) {
            focusSurfaceLater({ kind: 'list-item', blockId: replacement.id, itemId: replacement.items[0].id })
          }
          return
        }
        if (current?.type === 'paragraph') {
          const plain = runsPlainText(current.runs)
          const indent = current.indent ?? 0
          const offsets = getSavedOffsetsForBlock(current.id, plain.length)
          if (plain.includes('\n') && offsets && offsets.end > offsets.start) {
            const { before, selected, after } = extractSelectedLines(current.runs, offsets.start, offsets.end)
            const items = splitRunsByLine(selected).map(lineRuns => ({
              id: newBlockId(),
              indent,
              checked: false,
              runs: lineRuns,
            }))
            const listBlock: PlumeBlock = {
              id: newBlockId(),
              type: 'list',
              style: type,
              items: items.length ? items : [{ id: newBlockId(), indent, checked: false, runs: [] }],
            }
            const replacements: PlumeBlock[] = []
            if (before.length) {
              replacements.push({ id: current.id, type: 'paragraph', runs: before, ...(indent > 0 ? { indent } : {}) })
            }
            replacements.push(listBlock)
            if (after.length) {
              replacements.push({ id: newBlockId(), type: 'paragraph', runs: after, ...(indent > 0 ? { indent } : {}) })
            }
            updateBlocks(blocks => [...blocks.slice(0, insertAt), ...replacements, ...blocks.slice(insertAt + 1)], true)
            focusSurfaceLater({ kind: 'list-item', blockId: listBlock.id, itemId: listBlock.items[0].id })
            return
          }
          const lines = splitRunsByLine(current.runs)
          const items = lines.map(lineRuns => ({
            id: newBlockId(),
            indent,
            checked: false,
            runs: lineRuns,
          }))
          const listBlock: PlumeBlock = {
            id: current.id,
            type: 'list',
            style: type,
            items: items.length ? items : [{ id: newBlockId(), indent, checked: false, runs: [] }],
          }
          updateBlocks(blocks => blocks.map(b => (b.id === current.id ? listBlock : b)), true)
          focusSurfaceLater({ kind: 'list-item', blockId: listBlock.id, itemId: listBlock.items[0].id })
          return
        }
        const id = current?.id ?? newBlockId()
        const lines = splitRunsByLine(existingRuns)
        const items = lines.length
          ? lines.map(lineRuns => ({ id: newBlockId(), indent: 0, checked: false, runs: lineRuns }))
          : [{ id: newBlockId(), indent: 0, checked: false, runs: [] }]
        const replacement: PlumeBlock = { id, type: 'list', style: type, items }
        updateBlocks(blocks => blocks.map(b => (b.id === id ? replacement : b)), true)
        focusSurfaceLater({ kind: 'list-item', blockId: id, itemId: items[0].id })
        return
      }

      const id = current?.id ?? newBlockId()
      const replacement: PlumeBlock =
        type === 'quote'
          ? { id, type: 'quote', runs: existingRuns }
          : { id, type: 'paragraph', runs: existingRuns }

      if (current) {
        updateBlocks(blocks => blocks.map(b => (b.id === current.id ? replacement : b)), true)
        focusSurfaceLater({ kind: 'block', blockId: replacement.id })
      }
    },

    indentList(delta) {
      if (readOnly || !activeSurface) return
      const target = activeSurface
      if (target.kind === 'list-item') {
        updateBlocks(
          blocks =>
            blocks.map(b => {
              if (b.id !== target.blockId || b.type !== 'list') return b
              return {
                ...b,
                items: b.items.map(it =>
                  it.id === target.itemId
                    ? { ...it, indent: Math.max(0, Math.min(4, (it.indent ?? 0) + delta)) }
                    : it,
                ),
              }
            }),
          false,
        )
        return
      }
      updateBlocks(
        blocks =>
          blocks.map(b => {
            if (b.id !== target.blockId) return b
            if (b.type === 'paragraph' || b.type === 'quote') {
              const nextIndent = Math.max(0, Math.min(4, (b.indent ?? 0) + delta))
              return nextIndent > 0 ? { ...b, indent: nextIndent } : { ...b, indent: undefined }
            }
            return b
          }),
        false,
      )
    },

    insertTable() {
      if (readOnly) return
      const current = activeSurface ? doc.blocks.find(b => b.id === activeSurface.blockId) : undefined
      if (current?.type === 'table') {
        const firstRow = current.rows[0]
        const firstCell = firstRow?.cells[0]
        if (firstRow && firstCell) {
          focusSurfaceLater({ kind: 'table-cell', blockId: current.id, rowId: firstRow.id, cellId: firstCell.id, rowIdx: 0, colIdx: 0 })
        }
        return
      }
      const makeCell = () => ({ id: newBlockId(), runs: [] })
      const firstRowId = newBlockId()
      const firstCellId = newBlockId()
      const tableBlock: PlumeBlock = {
        id: newBlockId(),
        type: 'table',
        rows: [
          { id: firstRowId, isHeader: true, cells: [{ id: firstCellId, runs: [] }, makeCell(), makeCell()] },
          { id: newBlockId(), isHeader: false, cells: [makeCell(), makeCell(), makeCell()] },
          { id: newBlockId(), isHeader: false, cells: [makeCell(), makeCell(), makeCell()] },
        ],
      }
      insertBlocksSplittingAtCursor(
        [tableBlock],
        { kind: 'table-cell', blockId: tableBlock.id, rowId: firstRowId, cellId: firstCellId, rowIdx: 0, colIdx: 0 },
        true,
      )
      onActiveTableChange(true)
    },

    mutateTable(action) {
      if (readOnly || !activeSurface) return
      const rowIdx = activeSurface.kind === 'table-cell' ? activeSurface.rowIdx : 0
      const colIdx = activeSurface.kind === 'table-cell' ? activeSurface.colIdx : 0
      mutateTableBlock(activeSurface.blockId, action, rowIdx, colIdx)
    },

    insertImageAttachments(added) {
      if (readOnly || !added.length) return
      const imageBlocks: PlumeBlock[] = added.map(img => ({
        id: newBlockId(),
        type: 'image',
        attachmentId: img.id,
        filename: img.filename,
        caption: '',
        displayWidthPercent: img.displayWidthPercent ?? 92,
      }))
      const tailPara: PlumeBlock = { id: newBlockId(), type: 'paragraph', runs: [] }
      const nextAttachments = [...attachments, ...added]
      insertBlocksSplittingAtCursor([...imageBlocks, tailPara], { kind: 'block', blockId: tailPara.id }, false, nextAttachments)
    },

    insertAudioAttachment(added) {
      if (readOnly) return
      const audioBlock: PlumeBlock = {
        id: newBlockId(),
        type: 'audio',
        attachmentId: added.id,
        filename: added.filename,
        title: '',
        durationMs: added.durationMs ?? 0,
      }
      const tailPara: PlumeBlock = { id: newBlockId(), type: 'paragraph', runs: [] }
      const nextAttachments = [...attachments, added]
      insertBlocksSplittingAtCursor([audioBlock, tailPara], { kind: 'block', blockId: tailPara.id }, false, nextAttachments)
    },

    insertDrawingAttachment(added, title = '') {
      if (readOnly) return
      const drawingBlock: PlumeBlock = {
        id: newBlockId(),
        type: 'drawing',
        attachmentId: added.id,
        previewFilename: added.filename,
        drawingFilename: added.companionFilename ?? '',
        title: title.trim(),
        width: added.width ?? 0,
        height: added.height ?? 0,
      }
      const tailPara: PlumeBlock = { id: newBlockId(), type: 'paragraph', runs: [] }
      const nextAttachments = [...attachments, added]
      insertBlocksSplittingAtCursor([drawingBlock, tailPara], { kind: 'block', blockId: tailPara.id }, false, nextAttachments)
    },

    updateDrawingAttachment(blockId, updated, title) {
      if (readOnly) return
      const nextAttachments = attachments.some(a => a.id === updated.id)
        ? attachments.map(a => (a.id === updated.id ? updated : a))
        : [...attachments, updated]
      updateBlocks(
        blocks =>
          blocks.map(b =>
            b.id === blockId && b.type === 'drawing'
              ? {
                  ...b,
                  attachmentId: updated.id,
                  previewFilename: updated.filename,
                  drawingFilename: updated.companionFilename ?? b.drawingFilename,
                  title: title !== undefined ? title.trim() : b.title,
                  width: updated.width ?? b.width,
                  height: updated.height ?? b.height,
                }
              : b,
          ),
        true,
        nextAttachments,
      )
    },

    insertText(text) {
      const active = activeEditableElement()
      if (!active || readOnly) return
      restoreSavedSelection(active.el, surfaceKey(active.target))
      document.execCommand('insertText', false, text)
      setTargetRuns(active.target, htmlToRuns(active.el))
    },

    applyLink(label, href, noteId, blockId) {
      const active = activeEditableElement()
      if (!active || readOnly) return
      const liveRuns = htmlToRuns(active.el)
      const plainLen = runsPlainText(liveRuns).length
      const offsets = getSavedOffsetsForTarget(active.target, plainLen)
      const linkRef = noteId ? { url: href, noteId, blockId } : { url: href }
      if (offsets) {
        const nextRuns = applyLinkInRange(liveRuns, offsets.start, offsets.end, label, linkRef)
        setTargetRuns(active.target, nextRuns, true)
        window.setTimeout(() => emitSelectionState(active.target), 0)
        return
      }
      const nextRuns = applyLinkInRange(liveRuns, plainLen, plainLen, label, linkRef)
      setTargetRuns(active.target, nextRuns, true)
      window.setTimeout(() => emitSelectionState(active.target), 0)
    },

    removeLink() {
      const active = activeEditableElement()
      if (!active || readOnly) return
      const liveRuns = htmlToRuns(active.el)
      const plainLen = runsPlainText(liveRuns).length
      const offsets = getSavedOffsetsForTarget(active.target, plainLen)
      if (offsets) {
        const nextRuns = removeLinkInRange(liveRuns, offsets.start, offsets.end)
        setTargetRuns(active.target, nextRuns, true)
        window.setTimeout(() => emitSelectionState(active.target), 0)
      }
    },

    scrollToBlock(blockId) {
      window.setTimeout(() => {
        const el = document.getElementById(`plume-sec-${blockId}`) ?? document.querySelector(`[data-block-id="${CSS.escape(blockId)}"]`)
        if (!el) return
        el.scrollIntoView({ behavior: 'smooth', block: 'center' })
        setFlashedBlockId(blockId)
        window.setTimeout(() => setFlashedBlockId(prev => (prev === blockId ? null : prev)), 1800)
      }, 60)
    },
  }))

  function handleBlockKeyDown(block: PlumeBlock, event: KeyboardEvent<HTMLDivElement>) {
    if (readOnly) return
    const key = event.key
    const mod = event.metaKey || event.ctrlKey

    if (mod) {
      const lower = key.toLowerCase()
      if (lower === 'b') { event.preventDefault(); toggleMark('bold'); return }
      if (lower === 'i' && !event.shiftKey) { event.preventDefault(); toggleMark('italic'); return }
      if (lower === 'u') { event.preventDefault(); toggleMark('underline'); return }
      if (lower === 'k' && event.shiftKey) {
        event.preventDefault()
        saveCurrentSelection()
        const sel = window.getSelection()
        const anchorNode = sel?.anchorNode
        const anchorEl = (anchorNode instanceof Element ? anchorNode : anchorNode?.parentElement)?.closest('a[href]')
        if (anchorEl instanceof HTMLAnchorElement) {
          onRequestLinkEdit({
            href: anchorEl.getAttribute('href') ?? '',
            label: anchorEl.textContent?.trim() || '',
            isExisting: true,
            canRemove: true,
          })
        } else {
          onRequestLinkEdit({
            href: '',
            label: sel?.toString() ?? '',
            isExisting: false,
            canRemove: false,
          })
        }
        return
      }
      if (lower === 'e') { event.preventDefault(); toggleMark('code'); return }
      if (lower === 'x' && event.shiftKey) { event.preventDefault(); toggleMark('strikethrough'); return }
      if (lower === 'h' && event.shiftKey) { event.preventDefault(); toggleMark('highlight'); return }
    }

    const el = event.currentTarget
    const liveRuns = htmlToRuns(el)
    const plain = runsPlainText(liveRuns)

    if (block.type === 'paragraph' && key === ' ') {
      const hMatch = /^(#{1,6})$/.exec(plain)
      if (hMatch) {
        event.preventDefault()
        updateBlocks(blocks => blocks.map(b => (b.id === block.id ? { id: block.id, type: 'heading', level: hMatch[1].length, runs: [] } : b)), true)
        focusSurfaceLater({ kind: 'block', blockId: block.id })
        return
      }
      if (plain === '-' || plain === '*') {
        event.preventDefault()
        const itemId = newBlockId()
        updateBlocks(
          blocks => blocks.map(b => (b.id === block.id ? { id: block.id, type: 'list', style: 'bullet', items: [{ id: itemId, indent: 0, checked: false, runs: [] }] } : b)),
          true,
        )
        focusSurfaceLater({ kind: 'list-item', blockId: block.id, itemId })
        return
      }
      if (plain === '1.') {
        event.preventDefault()
        const itemId = newBlockId()
        updateBlocks(
          blocks => blocks.map(b => (b.id === block.id ? { id: block.id, type: 'list', style: 'ordered', items: [{ id: itemId, indent: 0, checked: false, runs: [] }] } : b)),
          true,
        )
        focusSurfaceLater({ kind: 'list-item', blockId: block.id, itemId })
        return
      }
      if (plain === '[]' || plain === '[ ]' || plain === '- [ ]') {
        event.preventDefault()
        const itemId = newBlockId()
        updateBlocks(
          blocks => blocks.map(b => (b.id === block.id ? { id: block.id, type: 'list', style: 'checklist', items: [{ id: itemId, indent: 0, checked: false, runs: [] }] } : b)),
          true,
        )
        focusSurfaceLater({ kind: 'list-item', blockId: block.id, itemId })
        return
      }
      if (plain === '>') {
        event.preventDefault()
        updateBlocks(blocks => blocks.map(b => (b.id === block.id ? { id: block.id, type: 'quote', runs: [] } : b)), true)
        focusSurfaceLater({ kind: 'block', blockId: block.id })
        return
      }
    }

    if (key === 'Enter' && !event.shiftKey) {
      if (block.type === 'paragraph' && plain.trim() === '---') {
        event.preventDefault()
        const nextPara: PlumeBlock = { id: newBlockId(), type: 'paragraph', runs: [] }
        updateBlocks(
          blocks => {
            const idx = blocks.findIndex(b => b.id === block.id)
            return [...blocks.slice(0, idx), { id: block.id, type: 'divider' }, nextPara, ...blocks.slice(idx + 1)]
          },
          true,
        )
        focusSurfaceLater({ kind: 'block', blockId: nextPara.id })
        return
      }
      if (block.type === 'paragraph' && /^```[\w-]*$/.test(plain.trim())) {
        event.preventDefault()
        const lang = plain.trim().slice(3)
        updateBlocks(blocks => blocks.map(b => (b.id === block.id ? { id: block.id, type: 'code', language: lang, code: '' } : b)), true)
        return
      }

      if (block.type === 'paragraph' || block.type === 'heading' || block.type === 'quote' || block.type === 'callout') {
        event.preventDefault()
        const newPara: PlumeBlock = { id: newBlockId(), type: 'paragraph', runs: [] }
        const idx = doc.blocks.findIndex(b => b.id === block.id)
        updateBlocks(
          blocks => [...blocks.slice(0, idx + 1), newPara, ...blocks.slice(idx + 1)],
          true,
        )
        focusSurfaceLater({ kind: 'block', blockId: newPara.id })
        return
      }
    }

    if (key === 'Backspace' && !plain) {
      const sel = window.getSelection()
      if (sel?.isCollapsed) {
        if (block.type === 'heading' || block.type === 'quote' || block.type === 'callout') {
          event.preventDefault()
          updateBlocks(blocks => blocks.map(b => (b.id === block.id ? { id: block.id, type: 'paragraph', runs: [] } : b)), true)
          focusSurfaceLater({ kind: 'block', blockId: block.id })
          return
        }
        const idx = doc.blocks.findIndex(b => b.id === block.id)
        if (block.type === 'paragraph' && idx > 0 && doc.blocks.length > 1) {
          event.preventDefault()
          const prev = doc.blocks[idx - 1]
          updateBlocks(blocks => blocks.filter(b => b.id !== block.id), true)
          if (prev.type === 'list' && prev.items.length > 0) {
            focusSurfaceLater({ kind: 'list-item', blockId: prev.id, itemId: prev.items[prev.items.length - 1].id }, true)
          } else {
            focusSurfaceLater({ kind: 'block', blockId: prev.id }, true)
          }
        }
      }
    }
  }

  function withoutOrphanAttachment(filename: string, nextBlocks: PlumeBlock[]): NoteAttachment[] {
    const stillUsed = nextBlocks.some(b =>
      b.type === 'drawing'
        ? b.previewFilename === filename || b.drawingFilename === filename
        : (b.type === 'image' || b.type === 'audio') && b.filename === filename,
    )
    return stillUsed
      ? attachments
      : attachments.filter(a => a.filename !== filename && a.companionFilename !== filename)
  }

  return (
    <div className="block-editor">
      {floatingSel && !readOnly && (
        <div
          className="floating-selection-bar"
          style={{ left: `${floatingSel.left}px`, top: `${floatingSel.top}px` }}
          role="toolbar"
          aria-label={tr('Mise en forme rapide')}
          onMouseDown={e => e.preventDefault()}
        >
          <button
            type="button"
            className={floatingSel.bold ? 'active' : undefined}
            title={tr('Gras')}
            aria-label={tr('Gras')}
            onClick={() => toggleMark('bold')}
          ><Bold size={15} /></button>
          <button
            type="button"
            className={floatingSel.italic ? 'active' : undefined}
            title={tr('Italique')}
            aria-label={tr('Italique')}
            onClick={() => toggleMark('italic')}
          ><Italic size={15} /></button>
          <button
            type="button"
            className={floatingSel.underline ? 'active' : undefined}
            title={tr('Souligné')}
            aria-label={tr('Souligné')}
            onClick={() => toggleMark('underline')}
          ><Underline size={15} /></button>
          <button
            type="button"
            className={floatingSel.strikethrough ? 'active' : undefined}
            title={tr('Barré')}
            aria-label={tr('Barré')}
            onClick={() => toggleMark('strikethrough')}
          ><Strikethrough size={15} /></button>
          <button
            type="button"
            className={floatingSel.highlight ? 'active' : undefined}
            title={tr('Surligner')}
            aria-label={tr('Surligner')}
            onClick={() => toggleMark('highlight')}
          ><Highlighter size={15} /></button>
          <button
            type="button"
            className={floatingSel.code ? 'active' : undefined}
            title={tr('Code')}
            aria-label={tr('Code')}
            onClick={() => toggleMark('code')}
          ><Code size={15} /></button>
          <button
            type="button"
            className={floatingSel.hasLink ? 'active' : undefined}
            title={tr('Lien')}
            aria-label={tr('Lien')}
            onClick={() => {
              saveCurrentSelection()
              const sel = window.getSelection()
              const anchorNode = sel?.anchorNode
              const anchorEl = (anchorNode instanceof Element ? anchorNode : anchorNode?.parentElement)?.closest('a[href]')
              if (anchorEl instanceof HTMLAnchorElement) {
                onRequestLinkEdit({
                  href: anchorEl.getAttribute('href') ?? '',
                  label: anchorEl.textContent?.trim() || '',
                  isExisting: true,
                  canRemove: true,
                })
              } else {
                onRequestLinkEdit({
                  href: '',
                  label: sel?.toString() ?? '',
                  isExisting: false,
                  canRemove: false,
                })
              }
            }}
          ><LinkIcon size={15} /></button>
        </div>
      )}
      {doc.blocks.map((block, blockIdx) => {
        const isFlashed = flashedBlockId === block.id
        if (block.type === 'heading') {
          return (
            <div
              key={block.id}
              id={`plume-sec-${block.id}`}
              data-block-id={block.id}
              className={`block-row block-heading-row level-${block.level}${isFlashed ? ' plume-section-flash' : ''}`}
            >
              <RichTextSurface
                surfaceId={surfaceKey({ kind: 'block', blockId: block.id })}
                runs={block.runs}
                syncVersion={syncVersion}
                readOnly={readOnly}
                plainTextOnly={plainTextOnly}
                className={`block-heading h${block.level}`}
                placeholder={tr('Titre de section')}
                ariaLabel={`${tr('Titre de section')} H${block.level}`}
                smartPaste={smartPaste}
                registerRef={registerSurface}
                onFocusSurface={() => setActiveSurface({ kind: 'block', blockId: block.id })}
                onCommitRuns={runs => setTargetRuns({ kind: 'block', blockId: block.id }, runs)}
                onKeyDown={event => handleBlockKeyDown(block, event)}
                onSelectionUpdate={() => emitSelectionState({ kind: 'block', blockId: block.id })}
                onClickAnchor={(href, label, anchorEl, modKey) => {
                  if (modKey || href.startsWith('plume://')) onOpenInternalLink(href)
                  else onRequestLinkEdit({ href, label: anchorEl.textContent?.trim() || label, isExisting: true, canRemove: true })
                }}
                onPasteImageFiles={files => {
                  onPasteImages(files, block.id)
                  return true
                }}
              />
            </div>
          )
        }

        if (block.type === 'paragraph') {
          const pIndent = Math.max(0, Math.min(4, block.indent ?? 0))
          return (
            <div
              key={block.id}
              data-block-id={block.id}
              className={`block-row${isFlashed ? ' plume-section-flash' : ''}`}
              style={pIndent > 0 ? { paddingLeft: `${pIndent * 22}px` } : undefined}
            >
              <RichTextSurface
                surfaceId={surfaceKey({ kind: 'block', blockId: block.id })}
                runs={block.runs}
                syncVersion={syncVersion}
                readOnly={readOnly}
                plainTextOnly={plainTextOnly}
                className="block-paragraph"
                placeholder={blockIdx === 0 && doc.blocks.length === 1 ? tr('Écrivez votre note…') : ''}
                ariaLabel={tr('Paragraphe')}
                smartPaste={smartPaste}
                registerRef={registerSurface}
                onFocusSurface={() => setActiveSurface({ kind: 'block', blockId: block.id })}
                onCommitRuns={runs => setTargetRuns({ kind: 'block', blockId: block.id }, runs)}
                onKeyDown={event => handleBlockKeyDown(block, event)}
                onSelectionUpdate={() => emitSelectionState({ kind: 'block', blockId: block.id })}
                onClickAnchor={(href, label, anchorEl, modKey) => {
                  if (modKey || href.startsWith('plume://')) onOpenInternalLink(href)
                  else onRequestLinkEdit({ href, label: anchorEl.textContent?.trim() || label, isExisting: true, canRemove: true })
                }}
                onPasteImageFiles={files => {
                  onPasteImages(files, block.id)
                  return true
                }}
              />
            </div>
          )
        }

        if (block.type === 'quote') {
          const qIndent = Math.max(0, Math.min(4, block.indent ?? 0))
          return (
            <div
              key={block.id}
              data-block-id={block.id}
              className="block-row block-quote"
              style={qIndent > 0 ? { marginLeft: `${qIndent * 22}px` } : undefined}
            >
              <RichTextSurface
                surfaceId={surfaceKey({ kind: 'block', blockId: block.id })}
                runs={block.runs}
                syncVersion={syncVersion}
                readOnly={readOnly}
                plainTextOnly={plainTextOnly}
                className="block-quote-input"
                placeholder={tr('Citation')}
                ariaLabel={tr('Citation')}
                smartPaste={smartPaste}
                registerRef={registerSurface}
                onFocusSurface={() => setActiveSurface({ kind: 'block', blockId: block.id })}
                onCommitRuns={runs => setTargetRuns({ kind: 'block', blockId: block.id }, runs)}
                onKeyDown={event => handleBlockKeyDown(block, event)}
                onSelectionUpdate={() => emitSelectionState({ kind: 'block', blockId: block.id })}
                onClickAnchor={(href, label, anchorEl, modKey) => {
                  if (modKey || href.startsWith('plume://')) onOpenInternalLink(href)
                  else onRequestLinkEdit({ href, label: anchorEl.textContent?.trim() || label, isExisting: true, canRemove: true })
                }}
              />
            </div>
          )
        }

        if (block.type === 'callout') {
          const tone: CalloutTone = block.tone ?? 'info'
          const nextTone: CalloutTone = tone === 'info' ? 'warning' : tone === 'warning' ? 'tip' : 'info'
          const toneLabel = tone === 'warning' ? tr('Avertissement') : tone === 'tip' ? tr('Astuce') : tr('Note d’information')
          return (
            <div key={block.id} data-block-id={block.id} className={`block-row block-callout tone-${tone}`}>
              <button
                type="button"
                className="block-callout-badge"
                disabled={readOnly}
                title={toneLabel}
                onClick={() =>
                  updateBlocks(blocks => blocks.map(b => (b.id === block.id ? { ...block, tone: nextTone } : b)), false)
                }
              >
                {tone === 'warning' ? <AlertTriangle size={15} /> : tone === 'tip' ? <Lightbulb size={15} /> : <Info size={15} />}
                <span>{toneLabel}</span>
              </button>
              <RichTextSurface
                surfaceId={surfaceKey({ kind: 'block', blockId: block.id })}
                runs={block.runs}
                syncVersion={syncVersion}
                readOnly={readOnly}
                plainTextOnly={plainTextOnly}
                className="block-callout-input"
                placeholder={tr('Encadré')}
                ariaLabel={tr('Encadré')}
                smartPaste={smartPaste}
                registerRef={registerSurface}
                onFocusSurface={() => setActiveSurface({ kind: 'block', blockId: block.id })}
                onCommitRuns={runs => setTargetRuns({ kind: 'block', blockId: block.id }, runs)}
                onKeyDown={event => handleBlockKeyDown(block, event)}
                onSelectionUpdate={() => emitSelectionState({ kind: 'block', blockId: block.id })}
                onClickAnchor={(href, label, anchorEl, modKey) => {
                  if (modKey || href.startsWith('plume://')) onOpenInternalLink(href)
                  else onRequestLinkEdit({ href, label: anchorEl.textContent?.trim() || label, isExisting: true, canRemove: true })
                }}
              />
            </div>
          )
        }

        if (block.type === 'code') {
          return (
            <div key={block.id} data-block-id={block.id} className="block-row block-code-card">
              <div className="block-code-head">
                <input
                  type="text"
                  className="block-code-lang"
                  value={block.language ?? ''}
                  readOnly={readOnly}
                  placeholder="language"
                  aria-label={tr('Bloc de code')}
                  onChange={event =>
                    updateBlocks(blocks => blocks.map(b => (b.id === block.id ? { ...block, language: event.target.value } : b)))
                  }
                />
                {!readOnly && (
                  <button
                    type="button"
                    className="icon-button"
                    aria-label={tr('Supprimer')}
                    onClick={() => updateBlocks(blocks => blocks.filter(b => b.id !== block.id), true)}
                  >
                    <Trash2 size={15} />
                  </button>
                )}
              </div>
              <textarea
                className="block-code-area"
                rows={Math.max(2, block.code.split('\n').length)}
                value={block.code}
                readOnly={readOnly}
                placeholder="// code"
                onFocus={() => setActiveSurface({ kind: 'block', blockId: block.id })}
                onChange={event =>
                  updateBlocks(blocks => blocks.map(b => (b.id === block.id ? { ...block, code: event.target.value } : b)))
                }
              />
            </div>
          )
        }

        if (block.type === 'divider') {
          return (
            <div
              key={block.id}
              data-block-id={block.id}
              className="block-row block-divider-row"
              onClick={() => setActiveSurface({ kind: 'block', blockId: block.id })}
            >
              <hr />
              {!readOnly && (
                <button
                  type="button"
                  className="icon-button block-inline-delete"
                  aria-label={tr('Supprimer')}
                  onClick={() => updateBlocks(blocks => blocks.filter(b => b.id !== block.id), true)}
                >
                  <Trash2 size={14} />
                </button>
              )}
            </div>
          )
        }

        if (block.type === 'list') {
          return (
            <div key={block.id} data-block-id={block.id} className="block-row block-list">
              {block.items.map((item, itemIdx) => {
                const target: SurfaceTarget = { kind: 'list-item', blockId: block.id, itemId: item.id }
                return (
                  <div
                    key={item.id}
                    className={`block-list-item${item.checked ? ' is-checked' : ''}`}
                    style={{ paddingLeft: `${(item.indent ?? 0) * 22}px` }}
                  >
                    {block.style === 'checklist' ? (
                      <input
                        type="checkbox"
                        checked={Boolean(item.checked)}
                        disabled={readOnly}
                        aria-label={runsPlainText(item.runs) || tr('Tâche')}
                        onChange={event =>
                          updateBlocks(blocks =>
                            blocks.map(b =>
                              b.id === block.id && b.type === 'list'
                                ? { ...b, items: b.items.map(it => (it.id === item.id ? { ...it, checked: event.target.checked } : it)) }
                                : b,
                            ),
                          )
                        }
                      />
                    ) : (
                      <span className="block-list-marker">
                        {block.style === 'ordered' ? `${itemIdx + 1}.` : '•'}
                      </span>
                    )}
                    <RichTextSurface
                      surfaceId={surfaceKey(target)}
                      runs={item.runs}
                      syncVersion={syncVersion}
                      readOnly={readOnly}
                      plainTextOnly={plainTextOnly}
                      className="block-list-input"
                      placeholder={itemIdx === 0 && block.items.length === 1 ? tr('Tâche') : ''}
                      ariaLabel={tr('Liste à puces')}
                      smartPaste={smartPaste}
                      registerRef={registerSurface}
                      onFocusSurface={() => setActiveSurface(target)}
                      onCommitRuns={runs => setTargetRuns(target, runs)}
                      onSelectionUpdate={() => emitSelectionState(target)}
                      onClickAnchor={(href, label, anchorEl, modKey) => {
                        if (modKey || href.startsWith('plume://')) onOpenInternalLink(href)
                        else onRequestLinkEdit({ href, label: anchorEl.textContent?.trim() || label, isExisting: true, canRemove: true })
                      }}
                      onKeyDown={event => {
                        if (readOnly) return
                        const plain = runsPlainText(htmlToRuns(event.currentTarget))
                        if (event.key === 'Tab') {
                          event.preventDefault()
                          const delta = event.shiftKey ? -1 : 1
                          updateBlocks(blocks =>
                            blocks.map(b =>
                              b.id === block.id && b.type === 'list'
                                ? {
                                    ...b,
                                    items: b.items.map(it =>
                                      it.id === item.id
                                        ? { ...it, indent: Math.max(0, Math.min(4, (it.indent ?? 0) + delta)) }
                                        : it,
                                    ),
                                  }
                                : b,
                            ),
                          )
                          return
                        }
                        if (event.key === 'Enter' && !event.shiftKey) {
                          event.preventDefault()
                          if (!plain.trim()) {
                            if ((item.indent ?? 0) > 0) {
                              updateBlocks(blocks =>
                                blocks.map(b =>
                                  b.id === block.id && b.type === 'list'
                                    ? { ...b, items: b.items.map(it => (it.id === item.id ? { ...it, indent: (it.indent ?? 0) - 1 } : it)) }
                                    : b,
                                ),
                              )
                              return
                            }
                            const nextPara: PlumeBlock = { id: newBlockId(), type: 'paragraph', runs: [] }
                            const remaining = block.items.filter(it => it.id !== item.id)
                            updateBlocks(
                              blocks => {
                                const bIndex = blocks.findIndex(b => b.id === block.id)
                                if (!remaining.length) {
                                  return [...blocks.slice(0, bIndex), nextPara, ...blocks.slice(bIndex + 1)]
                                }
                                return [
                                  ...blocks.slice(0, bIndex),
                                  { ...block, items: remaining },
                                  nextPara,
                                  ...blocks.slice(bIndex + 1),
                                ]
                              },
                              true,
                            )
                            focusSurfaceLater({ kind: 'block', blockId: nextPara.id })
                            return
                          }
                          const newItem = { id: newBlockId(), indent: item.indent ?? 0, checked: false, runs: [] }
                          updateBlocks(
                            blocks =>
                              blocks.map(b =>
                                b.id === block.id && b.type === 'list'
                                  ? { ...b, items: [...b.items.slice(0, itemIdx + 1), newItem, ...b.items.slice(itemIdx + 1)] }
                                  : b,
                              ),
                            true,
                          )
                          focusSurfaceLater({ kind: 'list-item', blockId: block.id, itemId: newItem.id })
                          return
                        }
                        if (event.key === 'Backspace' && !plain) {
                          event.preventDefault()
                          if (block.items.length <= 1) {
                            updateBlocks(
                              blocks => blocks.map(b => (b.id === block.id ? { id: block.id, type: 'paragraph', runs: [] } : b)),
                              true,
                            )
                            focusSurfaceLater({ kind: 'block', blockId: block.id })
                          } else {
                            const prevItem = block.items[Math.max(0, itemIdx - 1)]
                            updateBlocks(
                              blocks =>
                                blocks.map(b =>
                                  b.id === block.id && b.type === 'list'
                                    ? { ...b, items: b.items.filter(it => it.id !== item.id) }
                                    : b,
                                ),
                              true,
                            )
                            if (prevItem && prevItem.id !== item.id) {
                              focusSurfaceLater({ kind: 'list-item', blockId: block.id, itemId: prevItem.id })
                            }
                          }
                        }
                      }}
                    />
                  </div>
                )
              })}
            </div>
          )
        }

        if (block.type === 'table') {
          const isTableFocused = activeSurface?.blockId === block.id
          const focusRowIdx = activeSurface?.blockId === block.id && activeSurface.kind === 'table-cell' ? activeSurface.rowIdx : block.rows.length - 1
          const focusColIdx = activeSurface?.blockId === block.id && activeSurface.kind === 'table-cell' ? activeSurface.colIdx : 0
          const colCount = Math.max(1, block.rows[0]?.cells.length ?? 1)
          return (
            <div key={block.id} data-block-id={block.id} className={`block-row block-table-wrap${isTableFocused ? ' is-focused' : ''}`}>
              <div className="block-table-scroll">
                <table className="block-table-grid">
                  <tbody>
                    {block.rows.map((row, rIdx) => {
                      const isHeader = row.isHeader ?? rIdx === 0
                      return (
                        <tr key={row.id}>
                          {row.cells.map((cell, cIdx) => {
                            const target: SurfaceTarget = {
                              kind: 'table-cell',
                              blockId: block.id,
                              rowId: row.id,
                              cellId: cell.id,
                              rowIdx: rIdx,
                              colIdx: cIdx,
                            }
                            const CellTag = isHeader ? 'th' : 'td'
                            return (
                              <CellTag key={cell.id}>
                                <RichTextSurface
                                  surfaceId={surfaceKey(target)}
                                  runs={cell.runs}
                                  syncVersion={syncVersion}
                                  readOnly={readOnly}
                                  plainTextOnly={plainTextOnly}
                                  className="block-table-cell-input"
                                  ariaLabel={`${tr('Tableau')} ${rIdx + 1}:${cIdx + 1}`}
                                  smartPaste={smartPaste}
                                  registerRef={registerSurface}
                                  onFocusSurface={() => {
                                    setActiveSurface(target)
                                    onActiveTableChange(true)
                                  }}
                                  onCommitRuns={runs => setTargetRuns(target, runs)}
                                  onSelectionUpdate={() => emitSelectionState(target)}
                                  onClickAnchor={(href, label, anchorEl, modKey) => {
                                    if (modKey || href.startsWith('plume://')) onOpenInternalLink(href)
                                    else onRequestLinkEdit({ href, label: anchorEl.textContent?.trim() || label, isExisting: true, canRemove: true })
                                  }}
                                  onKeyDown={event => {
                                    if (event.key === 'Tab') {
                                      event.preventDefault()
                                      const flatCells: { row: typeof row; cell: typeof cell; rIdx: number; cIdx: number }[] = []
                                      block.rows.forEach((r, ri) => r.cells.forEach((c, ci) => flatCells.push({ row: r, cell: c, rIdx: ri, cIdx: ci })))
                                      const curPos = flatCells.findIndex(x => x.cell.id === cell.id)
                                      const nextPos = curPos + (event.shiftKey ? -1 : 1)
                                      if (nextPos >= 0 && nextPos < flatCells.length) {
                                        const next = flatCells[nextPos]
                                        focusSurfaceLater({
                                          kind: 'table-cell',
                                          blockId: block.id,
                                          rowId: next.row.id,
                                          cellId: next.cell.id,
                                          rowIdx: next.rIdx,
                                          colIdx: next.cIdx,
                                        })
                                      }
                                    }
                                  }}
                                />
                              </CellTag>
                            )
                          })}
                        </tr>
                      )
                    })}
                  </tbody>
                </table>
              </div>
              {!readOnly && isTableFocused && (
                <div className="block-table-actions">
                  <button
                    type="button"
                    className="chip"
                    onMouseDown={e => e.preventDefault()}
                    onClick={() => mutateTableBlock(block.id, 'add-row', focusRowIdx, focusColIdx)}
                  >
                    <Plus size={14} /><Rows2 size={14} /><span>+ Ligne</span>
                  </button>
                  <button
                    type="button"
                    className="chip"
                    disabled={block.rows.length <= 1}
                    onMouseDown={e => e.preventDefault()}
                    onClick={() => mutateTableBlock(block.id, 'del-row', focusRowIdx, focusColIdx)}
                  >
                    <span>- Ligne</span>
                  </button>
                  <button
                    type="button"
                    className="chip"
                    onMouseDown={e => e.preventDefault()}
                    onClick={() => mutateTableBlock(block.id, 'add-col', focusRowIdx, focusColIdx)}
                  >
                    <Plus size={14} /><Columns2 size={14} /><span>+ Col</span>
                  </button>
                  <button
                    type="button"
                    className="chip"
                    disabled={colCount <= 1}
                    onMouseDown={e => e.preventDefault()}
                    onClick={() => mutateTableBlock(block.id, 'del-col', focusRowIdx, focusColIdx)}
                  >
                    <span>- Col</span>
                  </button>
                  <button
                    type="button"
                    className="chip danger-chip"
                    onMouseDown={e => e.preventDefault()}
                    onClick={() => mutateTableBlock(block.id, 'del-table', focusRowIdx, focusColIdx)}
                  >
                    <Trash2 size={14} />
                  </button>
                </div>
              )}
            </div>
          )
        }

        if (block.type === 'image') {
          const image = attachments.find(a => a.filename === block.filename || a.id === block.attachmentId)
          return (
            <div key={block.id} data-block-id={block.id} className="block-row">
              <WordImageBlock
                image={image}
                url={assetUrls[block.filename]}
                widthPercent={block.displayWidthPercent ?? image?.displayWidthPercent ?? 92}
                readOnly={readOnly}
                onResize={width => {
                  const nextAtts = image
                    ? attachments.map(a => (a.filename === image.filename ? { ...a, displayWidthPercent: width } : a))
                    : undefined
                  updateBlocks(
                    blocks => blocks.map(b => (b.id === block.id && b.type === 'image' ? { ...b, displayWidthPercent: width } : b)),
                    false,
                    nextAtts,
                  )
                }}
                onShiftDown={() => {
                  const para: PlumeBlock = { id: newBlockId(), type: 'paragraph', runs: [] }
                  updateBlocks(blocks => [...blocks.slice(0, blockIdx), para, ...blocks.slice(blockIdx)], true)
                  focusSurfaceLater({ kind: 'block', blockId: para.id })
                }}
                onOpenViewer={() => image && onOpenImageViewer(image.id)}
                onDelete={() => {
                  const nextBlocks = doc.blocks.filter(b => b.id !== block.id)
                  updateBlocks(() => nextBlocks, true, withoutOrphanAttachment(block.filename, nextBlocks))
                }}
                onCopy={image && onCopyImage ? () => onCopyImage(image) : undefined}
                onCut={
                  image && onCutImage
                    ? () => {
                        onCutImage(image)
                        const nextBlocks = doc.blocks.filter(b => b.id !== block.id)
                        updateBlocks(() => nextBlocks, true, withoutOrphanAttachment(block.filename, nextBlocks))
                      }
                    : undefined
                }
                onPasteClipboard={data => {
                  const files = clipboardImageFiles(data)
                  if (!files.length) return false
                  onPasteImages(files, block.id)
                  return true
                }}
              />
            </div>
          )
        }

        if (block.type === 'audio') {
          const url = assetUrls[block.filename]
          return (
            <div
              key={block.id}
              data-block-id={block.id}
              className="block-row"
              onClick={() => setActiveSurface({ kind: 'block', blockId: block.id })}
            >
              <VoicePlayerCard
                url={url}
                title={block.title ?? ''}
                filename={block.filename}
                durationMs={block.durationMs ?? 0}
                readOnly={readOnly}
                onTitleChange={next =>
                  updateBlocks(blocks =>
                    blocks.map(b => (b.id === block.id && b.type === 'audio' ? { ...b, title: next } : b)),
                  )
                }
                onDelete={() => {
                  const nextBlocks = doc.blocks.filter(b => b.id !== block.id)
                  updateBlocks(() => nextBlocks, true, withoutOrphanAttachment(block.filename, nextBlocks))
                }}
              />
            </div>
          )
        }

        if (block.type === 'drawing') {
          const url = assetUrls[block.previewFilename]
          const att = attachments.find(
            a =>
              a.id === block.attachmentId ||
              a.filename === block.previewFilename ||
              (block.drawingFilename && a.companionFilename === block.drawingFilename),
          )
          return (
            <div
              key={block.id}
              data-block-id={block.id}
              className="block-row block-drawing-card"
              onClick={() => setActiveSurface({ kind: 'block', blockId: block.id })}
            >
              <div className="block-drawing-preview-wrap">
                {url ? (
                  <img
                    src={url}
                    alt={block.title?.trim() || tr('Dessin')}
                    className="block-drawing-img"
                    onClick={() => {
                      if (drawingEnabled && !readOnly && onEditDrawing) {
                        onEditDrawing(block.id, att, block.title ?? '')
                      }
                    }}
                  />
                ) : (
                  <div className="block-drawing-missing muted">✏️ {block.title?.trim() || tr('Dessin')}</div>
                )}
              </div>
              <div className="block-drawing-footer">
                <input
                  type="text"
                  className="block-drawing-title-input"
                  value={block.title ?? ''}
                  readOnly={readOnly}
                  placeholder={tr('Dessin')}
                  aria-label={tr('Titre du dessin')}
                  onChange={e =>
                    updateBlocks(blocks =>
                      blocks.map(b => (b.id === block.id && b.type === 'drawing' ? { ...b, title: e.target.value } : b)),
                    )
                  }
                />
                <div className="block-drawing-actions">
                  {drawingEnabled && !readOnly && onEditDrawing && (
                    <button
                      type="button"
                      className="chip"
                      onClick={() => onEditDrawing(block.id, att, block.title ?? '')}
                      data-testid={`drawing_edit_${block.id}`}
                    >
                      <Pen size={14} />
                      <span>{tr('Modifier')}</span>
                    </button>
                  )}
                  {!readOnly && (
                    <button
                      type="button"
                      className="icon-button"
                      aria-label={tr('Supprimer')}
                      onClick={() => {
                        const nextBlocks = doc.blocks.filter(b => b.id !== block.id)
                        updateBlocks(() => nextBlocks, true, withoutOrphanAttachment(block.previewFilename, nextBlocks))
                      }}
                    >
                      <Trash2 size={15} />
                    </button>
                  )}
                </div>
              </div>
            </div>
          )
        }

        return null
      })}
    </div>
  )
})
