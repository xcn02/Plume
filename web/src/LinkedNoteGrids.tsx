import { useEffect, useState } from 'react'
import { FileText, FolderOpen, StickyNote } from 'lucide-react'
import { local } from './locale'
import { forgetSource, grantSource, linkedSource, rememberSource, writeLinkedFile } from './linkedSources'
import { folderPicker, type Directory } from './providers'
import type { StickyNoteEntry, StickyNoteImage } from './stickyNotes'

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

function StickyImage({ image }: { image: StickyNoteImage }) {
  const [url, setUrl] = useState('')
  useEffect(() => {
    const value = URL.createObjectURL(new Blob([image.bytes], { type: image.mimeType }))
    setUrl(value)
    return () => URL.revokeObjectURL(value)
  }, [image])
  return url ? <img className="linked-note-image" src={url} alt={msg('Image de la note', 'Note image', 'Imagen de la nota')} /> : null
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
    const handle = reopen && markorHandle ? markorHandle : await folderPicker?.call(window, { mode: 'readwrite', id: 'plume-markor' })
    if (!handle) return
    await grantSource(handle, 'readwrite')
    const loaded = await readMarkor(handle)
    await rememberSource('markor', handle)
    setMarkorHandle(handle)
    setMarkor(loaded)
  }

  async function linkSticky(source: Sticky['source']) {
    if (!(source instanceof File)) await grantSource(source, 'read')
    const loaded = await readSticky(source)
    await rememberSource('sticky', source)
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
      if (!sticky || sticky.source instanceof File) return
      await grantSource(sticky.source, 'readwrite')
      const bytes = await (await sticky.source.getFile()).arrayBuffer()
      const expected = sticky.checksum
      const unchanged = async (file: File) => await digest(await file.arrayBuffer()) === expected
      if (await digest(bytes) !== expected) throw new Error('La base a changé. Actualise la source avant de réessayer.')
      const { writeStickyNote } = await import('./stickyNotesWrite')
      const changed = await writeStickyNote(bytes, current.entry.rowId, current.title, current.text)
      await writeLinkedFile(sticky.source, unchanged, new Blob([changed], { type: 'application/vnd.sqlite3' }))
      const loaded = await readSticky(sticky.source)
      setSticky(loaded)
    }
    setDraft(undefined)
    onMessage(msg('Note enregistrée.', 'Note saved.', 'Nota guardada.'))
  }

  const search = query.trim().toLocaleLowerCase()
  const matches = (title: string, text: string) => !search || `${title} ${text}`.toLocaleLowerCase().includes(search)
  const name = msg('Simple Sticky Notes', 'Simple Sticky Notes', 'Simple Sticky Notes')
  const sources = (
    <section className="setting-card">
      <h2>{msg('Sources de notes', 'Note sources', 'Fuentes de notas')}</h2>
      <h3>Markor {markorHandle && `· ${markorHandle.name}`}</h3>
      <div className="setting-actions">
        <button type="button" className="chip" disabled={busy || !folderPicker} onClick={() => void run(() => linkMarkor(false))}>
          {msg('Lier un dossier Markor', 'Link a Markor folder', 'Vincular una carpeta Markor')}
        </button>
        {markorHandle && <button type="button" className="chip" disabled={busy} onClick={() => void run(() => linkMarkor(true))}>
          {msg('Actualiser Markor', 'Refresh Markor', 'Actualizar Markor')}
        </button>}
        {markorHandle && <button type="button" className="chip" disabled={busy} onClick={() => void run(async () => {
          await forgetSource('markor'); setMarkorHandle(undefined); setMarkor(undefined)
        })}>{msg('Délier Markor', 'Unlink Markor', 'Desvincular Markor')}</button>}
      </div>
      {!folderPicker && <p>{msg('La liaison en écriture nécessite un navigateur compatible avec l’accès aux dossiers.', 'Linking a writable folder requires a browser with folder access.', 'Vincular una carpeta editable requiere un navegador compatible.')}</p>}
      <h3>{name} {stickyHandle && `· ${stickyHandle.name}`}</h3>
      <div className="setting-actions">
        {picker ? <button type="button" className="chip" disabled={busy} onClick={() => void run(async () => {
          const [handle] = await picker.call(window, { multiple: false, types: [{ description: 'SQLite', accept: { 'application/vnd.sqlite3': ['.db', '.sqlite', '.sqlite3'] } }] })
          if (handle) await linkSticky(handle)
        })}>{msg('Lier Notes.db', 'Link Notes.db', 'Vincular Notes.db')}</button> :
          <label className="sort-field">{msg('Lier Notes.db en lecture seule', 'Link Notes.db read-only', 'Vincular Notes.db en modo de lectura')}
            <input type="file" accept=".db,.sqlite,.sqlite3" disabled={busy} onChange={event => {
              const file = event.currentTarget.files?.[0]
              event.currentTarget.value = ''
              if (file) void run(() => linkSticky(file))
            }} />
          </label>}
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
          setError(''); setDraft({ kind: 'markor', entry, title: entry.title, text: entry.text })
        }}><FileText size={17} /><span><strong>{entry.title}</strong><small>{entry.text}</small></span></button>)}</div>
    </section>}
    {sticky && <section className="linked-notes" aria-label={name}>
      <h3 className="section-label"><StickyNote size={16} /> {name}</h3>
      <div className="linked-note-grid">{sticky.entries.filter(entry => matches(entry.title, entry.text)).map(entry =>
        <button className="linked-note-card" key={entry.rowId} onClick={() => {
          setError(''); setDraft({ kind: 'sticky', entry, title: entry.title, text: entry.text })
        }}><StickyNote size={17} /><span><strong>{entry.title || msg('Sans titre', 'Untitled', 'Sin título')}</strong><small>{entry.text}</small></span></button>)}</div>
    </section>}
  </>
  const readOnly = draft?.kind === 'sticky' && sticky?.source instanceof File
  const editor = draft && <div className="comparison-backdrop">
    <form className="setting-card comparison linked-note-editor" role="dialog" aria-modal="true"
      aria-label={draft.title || name} onSubmit={event => { event.preventDefault(); void run(() => save(draft)) }}>
      {draft.kind === 'sticky' ? <>
        <label>{msg('Titre', 'Title', 'Título')}<input value={draft.title} readOnly={readOnly} disabled={busy}
          onChange={event => setDraft({ ...draft, title: event.target.value })} /></label>
        {!readOnly && <p>{msg('Ferme Simple Sticky Notes avant d’enregistrer.', 'Close Simple Sticky Notes before saving.', 'Cierra Simple Sticky Notes antes de guardar.')}</p>}
      </> : <h2>{draft.title}</h2>}
      <label>{msg('Contenu', 'Content', 'Contenido')}<textarea value={draft.text} readOnly={readOnly} disabled={busy}
        onChange={event => setDraft({ ...draft, text: event.target.value })} /></label>
      {draft.kind === 'sticky' && draft.entry.images.map((image, index) => <StickyImage key={index} image={image} />)}
      {error && <p role="alert">{error}</p>}
      <div className="setting-actions">
        {!readOnly && <button type="submit" className="soft-button" disabled={busy ||
          (draft.text === draft.entry.text && draft.title === draft.entry.title)}>{msg('Enregistrer', 'Save', 'Guardar')}</button>}
        <button type="button" className="chip" disabled={busy} onClick={() => { setError(''); setDraft(undefined) }}>
          {msg('Fermer', 'Close', 'Cerrar')}
        </button>
      </div>
    </form>
  </div>
  return { sources, grids, editor }
}
