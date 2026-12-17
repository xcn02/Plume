import { useEffect, useRef, useState } from 'react'
import { FileText, FolderOpen, StickyNote } from 'lucide-react'
import type { Note } from './notes'
import { local } from './locale'
import { forgetSource, grantSource, linkedSource, rememberSource, writeLinkedFile } from './linkedSources'
import { folderAccessError, isEmbeddedFrame, openComputerFolder, type Directory } from './providers'
import type { StickyNoteEntry } from './stickyNotes'

type MarkdownFile = { handle: FileSystemFileHandle; title: string; text: string }
type Markor = { handle: Directory; entries: MarkdownFile[] }
type Sticky = { source: FileSystemFileHandle | File; entries: StickyNoteEntry[]; checksum: string }
type Draft = { kind: 'markor'; entry: MarkdownFile; title: string; text: string } |
  { kind: 'sticky'; entry: StickyNoteEntry; title: string; text: string }
const msg = (fr: string, en: string, es: string) => local(fr, en, es)

async function readMarkor(handle: Directory): Promise<Markor> {
  const entries: MarkdownFile[] = []
  for await (const item of handle.values()) {
    if (item.kind !== 'file' || !/\.m(?:d|arkdown)$/i.test(item.name)) continue
    const file = item as FileSystemFileHandle
    entries.push({ handle: file, title: file.name, text: await (await file.getFile()).text() })
  }
  return { handle, entries }
}

function scanSticky(bytes: ArrayBuffer): Promise<StickyNoteEntry[]> {
  return new Promise((resolve, reject) => {
    const worker = new Worker(new URL('./stickyNotes.worker.ts', import.meta.url), { type: 'module' })
    const finish = () => { window.clearTimeout(timer); worker.terminate() }
    const fail = () => { finish(); reject(new Error('Impossible de lire la base Notes.db.')) }
    const timer = window.setTimeout(fail, 15000)
    worker.onerror = fail
    worker.onmessage = ({ data }: MessageEvent<{ notes?: StickyNoteEntry[]; wal?: boolean }>) => {
      finish()
      if (data.notes) resolve(data.notes)
      else reject(new Error(data.wal ? 'Cette base utilise un journal WAL. Ferme Simple Sticky Notes et ouvre une base autonome.' : 'Impossible de lire la base Notes.db.'))
    }
    worker.postMessage(bytes, [bytes])
  })
}

async function digest(bytes: ArrayBuffer) {
  return Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256', bytes))).join(',')
}

async function readSticky(source: Sticky['source']): Promise<Sticky> {
  const file = source instanceof File ? source : await source.getFile()
  if (file.size > 64 * 1024 * 1024) throw new Error('La base dépasse 64 Mio.')
  const bytes = await file.arrayBuffer()
  const checksum = await digest(bytes)
  return { source, checksum, entries: await scanSticky(bytes) }
}

type FilePickerWindow = Window & {
  showOpenFilePicker?: (options: { multiple: boolean; types: { description: string; accept: Record<string, string[]> }[] }) => Promise<FileSystemFileHandle[]>
}

export function useLinkedNoteGrids(query: string, onMessage: (message: string) => void) {
  const [markorHandle, setMarkorHandle] = useState<Directory>()
  const [stickyHandle, setStickyHandle] = useState<Sticky['source']>()
  const [markor, setMarkor] = useState<Markor>()
  const [sticky, setSticky] = useState<Sticky>()
  const [draft, setDraft] = useState<Draft>()
  const [editorNote, setEditorNote] = useState<Note>()
  const fileInput = useRef<HTMLInputElement>(null)
  const sessionOnly = useRef(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const picker = (window as FilePickerWindow).showOpenFilePicker

  useEffect(() => {
    let mounted = true
    void linkedSource('markor').then(async value => {
      if (!mounted || !value || value instanceof File || value.kind !== 'directory') return
      const handle = value as Directory
      setMarkorHandle(handle)
      const loaded = await readMarkor(handle)
      if (mounted) setMarkor(loaded)
    }).catch(() => undefined)
    void linkedSource('sticky').then(async value => {
      if (!mounted || !value || (!(value instanceof File) && value.kind !== 'file')) return
      setStickyHandle(value)
      const loaded = await readSticky(value)
      if (mounted) setSticky(loaded)
    }).catch(() => undefined)
    return () => { mounted = false }
  }, [])

  async function run(task: () => Promise<void>) {
    setBusy(true)
    setError('')
    try { await task() }
    catch (reason) {
      if (!(reason instanceof DOMException && reason.name === 'AbortError')) {
        const message = reason instanceof Error ? reason.message : String(reason)
        setError(message)
      }
    } finally { setBusy(false) }
  }

  async function linkMarkor(reopen: boolean) {
    const handle = reopen && markorHandle ? markorHandle : await openComputerFolder('plume-markor')
    if (!handle) return
    await grantSource(handle, 'readwrite')
    const loaded = await readMarkor(handle)
    await rememberSource('markor', handle)
    setMarkorHandle(handle)
    setMarkor(loaded)
  }

  async function linkSticky(source: Sticky['source'], remember = true) {
    if (!(source instanceof File)) await grantSource(source, 'read')
    const loaded = await readSticky(source)
    if (remember) await rememberSource('sticky', source)
    setStickyHandle(source)
    setSticky(loaded)
  }

  async function save(current: Draft) {
    if (current.kind === 'markor') {
      const handle = current.entry.handle
      await grantSource(handle, 'readwrite')
      await writeLinkedFile(handle, async file => await file.text() === current.entry.text, current.text)
      if (markor) setMarkor({ ...markor, entries: markor.entries.map(entry =>
        entry === current.entry ? { ...entry, text: current.text } : entry) })
    } else {
      if (!sticky) return
      const source = sticky.source
      if (!(source instanceof File)) await grantSource(source, 'readwrite')
      const bytes = await (source instanceof File ? await source.arrayBuffer() : await (await source.getFile()).arrayBuffer())
      const expected = sticky.checksum
      const unchanged = async (file: File) => await digest(await file.arrayBuffer()) === expected
      if (await digest(bytes) !== expected) throw new Error('La base a changé. Actualise la source avant de réessayer.')
      const { writeStickyNote } = await import('./stickyNotesWrite')
      const changed = await writeStickyNote(bytes, current.entry.rowId, current.title, current.text)
      const edited = new File([changed], 'Notes-edited.db', { type: 'application/vnd.sqlite3' })
      if (source instanceof File) {
        const url = URL.createObjectURL(edited)
        const link = document.createElement('a')
        link.href = url
        link.download = edited.name
        link.click()
        window.setTimeout(() => URL.revokeObjectURL(url), 1000)
        onMessage(msg('Copie de la base téléchargée.', 'Edited database copy downloaded.', 'Copia editada descargada.'))
        return
      }
      await writeLinkedFile(source, unchanged, edited)
      const loaded = await readSticky(source)
      setSticky(loaded)
    }
    setDraft(undefined)
    setEditorNote(undefined)
    onMessage(msg('Note enregistrée.', 'Note saved.', 'Nota guardada.'))
  }

  function openEditor(next: Draft) {
    const now = Date.now()
    const images = next.kind === 'sticky' ? next.entry.images.map((image, index) => {
      const ext = image.mimeType === 'image/png' ? 'png' : 'jpg'
      return { id: String(index), filename: `sticky-${index}.${ext}`, mimeType: image.mimeType,
        blob: new Blob([image.bytes], { type: image.mimeType }) }
    }) : undefined
    const rich = next.kind === 'sticky' ? next.entry.formatting : undefined
    const plain = next.text.replace(/\r\n?/g, '\n')
    const aligned = rich?.text.trimEnd() === plain.trimEnd()
    setError('')
    setDraft(next)
    setEditorNote({ id: crypto.randomUUID(), title: next.title, content: next.text, html: aligned ? rich?.html ?? null : null,
      type: next.kind === 'sticky' ? 'SIMPLE' : 'MARKDOWN', color: 'PAPER', pinned: false, deleted: false,
      createdAt: now, updatedAt: now, tags: [], images,
      readOnly: false })
  }

  const dirty = Boolean(draft && editorNote && (editorNote.content !== draft.entry.text ||
    (draft.kind === 'sticky' && editorNote.title !== draft.entry.title)))

  function closeEditor() {
    if (busy || (dirty && !window.confirm(msg('Fermer sans enregistrer ?', 'Close without saving?', '¿Cerrar sin guardar?')))) return
    setError('')
    setDraft(undefined)
    setEditorNote(undefined)
  }

  const search = query.trim().toLocaleLowerCase()
  const matches = (title: string, text: string) => !search || `${title} ${text}`.toLocaleLowerCase().includes(search)
  const name = msg('Simple Sticky Notes', 'Simple Sticky Notes', 'Simple Sticky Notes')
  const sources = (
    <section className="setting-card">
      <h2>{msg('Sources de notes', 'Note sources', 'Fuentes de notas')}</h2>
      <h3>Markor {markorHandle && `· ${markorHandle.name}`}</h3>
      <div className="setting-actions">
        <button type="button" className="chip" disabled={busy} onClick={() => void run(() => linkMarkor(false))}>
          {msg('Lier un dossier Markor', 'Link a Markor folder', 'Vincular una carpeta Markor')}
        </button>
        {markorHandle && <button type="button" className="chip" disabled={busy} onClick={() => void run(() => linkMarkor(true))}>
          {msg('Actualiser Markor', 'Refresh Markor', 'Actualizar Markor')}
        </button>}
        {markorHandle && <button type="button" className="chip" disabled={busy} onClick={() => void run(async () => {
          await forgetSource('markor'); setMarkorHandle(undefined); setMarkor(undefined)
        })}>{msg('Délier Markor', 'Unlink Markor', 'Desvincular Markor')}</button>}
      </div>
      {folderAccessError() && <p>{folderAccessError()}{isEmbeddedFrame && <> {' '}
        <a href={window.location.href} target="_blank" rel="noopener noreferrer">{msg('Ouvrir Plume dans un onglet', 'Open Plume in a tab', 'Abrir Plume en una pestaña')}</a>
      </>}</p>}
      <h3>{name} {stickyHandle && `· ${stickyHandle.name}`}</h3>
      <div className="setting-actions">
        {picker && !isEmbeddedFrame ? <button type="button" className="chip" disabled={busy} onClick={() => void run(async () => {
          const [handle] = await picker.call(window, { multiple: false, types: [{ description: 'SQLite', accept: { 'application/vnd.sqlite3': ['.db', '.sqlite', '.sqlite3'] } }] })
          if (handle) await linkSticky(handle)
        })}>{msg('Lier Notes.db', 'Link Notes.db', 'Vincular Notes.db')}</button> :
          <button type="button" className="chip" disabled={busy} onClick={() => {
            sessionOnly.current = false; fileInput.current?.click()
          }}>{msg('Lier Notes.db (édition en copie)', 'Link Notes.db (edit a copy)', 'Vincular Notes.db (editar copia)')}</button>}
        <input ref={fileInput} hidden type="file" accept=".db,.sqlite,.sqlite3" onChange={event => {
          const file = event.currentTarget.files?.[0]
          event.currentTarget.value = ''
          if (file) void run(() => linkSticky(file, !sessionOnly.current))
        }} />
        {!stickyHandle && <button type="button" className="chip" disabled={busy} onClick={() => {
          sessionOnly.current = true; fileInput.current?.click()
        }}>{msg('Consulter sans lier', 'Open for this session', 'Abrir para esta sesión')}</button>}
        {stickyHandle && !(stickyHandle instanceof File) && <button type="button" className="chip" disabled={busy} onClick={() => void run(() => linkSticky(stickyHandle))}>
          {msg('Actualiser Notes.db', 'Refresh Notes.db', 'Actualizar Notes.db')}
        </button>}
        {stickyHandle && <button type="button" className="chip" disabled={busy} onClick={() => void run(async () => {
          await forgetSource('sticky'); setStickyHandle(undefined); setSticky(undefined)
        })}>{msg('Délier Notes.db', 'Unlink Notes.db', 'Desvincular Notes.db')}</button>}
      </div>
      {busy && <p role="status">{msg('Chargement…', 'Loading…', 'Cargando…')}</p>}
      {error && !draft && <p role="alert">{error}</p>}
    </section>
  )
  const grids = <>
    {markor && <section className="linked-notes" aria-label="Markor">
      <h3 className="section-label"><FolderOpen size={16} /> Markor · {markor.handle.name}</h3>
      <div className="linked-note-grid">{markor.entries.filter(entry => matches(entry.title, entry.text)).map(entry =>
        <button className="linked-note-card" key={entry.title} onClick={() => {
          openEditor({ kind: 'markor', entry, title: entry.title, text: entry.text })
        }}><FileText size={17} /><span><strong>{entry.title}</strong><small>{entry.text}</small></span></button>)}</div>
    </section>}
    {sticky && <section className="linked-notes" aria-label={name}>
      <h3 className="section-label"><StickyNote size={16} /> {name}</h3>
      <div className="linked-note-grid">{sticky.entries.filter(entry => matches(entry.title, entry.text)).map(entry =>
        <button className="linked-note-card" key={entry.rowId} onClick={() => {
          openEditor({ kind: 'sticky', entry, title: entry.title, text: entry.text })
        }}><StickyNote size={17} /><span><strong>{entry.title || msg('Sans titre', 'Untitled', 'Sin título')}</strong><small>{entry.text}</small></span></button>)}</div>
    </section>}
  </>
  return {
    sources, grids, note: editorNote, closeEditor,
    updateEditor: (changes: Partial<Note>) => { if (!busy) setEditorNote(note => note && { ...note, ...changes }) },
    saveEditor: draft && editorNote && dirty && !busy && !editorNote.readOnly
      ? () => void run(() => save({ ...draft, title: editorNote.title, text: editorNote.content }))
      : undefined,
    editorStatus: draft ? error || (busy ? msg('Enregistrement…', 'Saving…', 'Guardando…') : '') : '',
    stickyEditor: draft?.kind === 'sticky',
    savesCopy: draft?.kind === 'sticky' && sticky?.source instanceof File,
    previewHtml: draft?.kind === 'sticky' ? draft.entry.formatting?.html : undefined,
  }
}
