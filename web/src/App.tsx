import { useEffect, useRef, useState, type CSSProperties, type ReactNode } from 'react'
import { ArrowLeft, Bold, Check, Code, Download, EllipsisVertical, Eye, FileText, FolderOpen, Grid2X2, Italic, List, ListChecks, ListFilter, NotebookPen, PanelLeft, Palette, Pin, Plus, Search, Settings, Strikethrough, Trash2, Underline, X } from 'lucide-react'
import { colors, downloadNote, escapeHtml, htmlToText, loadNotes, markdownHtml, newNote, noteMarkdown, readFiles, sanitize, saveNote, saveNotes, type Note, type NoteColor, type NoteType } from './notes'

type Layout = 'grid' | 'list' | 'compact' | 'tabs'
type Theme = 'paper' | 'dark' | 'system'
type Page = 'notes' | 'settings' | 'trash'
type InstallPrompt = Event & { prompt(): Promise<void>; userChoice: Promise<{ outcome: string }> }

const labels: Record<Layout, string> = { grid: 'Grille', list: 'Liste', compact: 'Condensée', tabs: 'Onglets verticaux' }
const time = new Intl.DateTimeFormat('fr-FR', { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' })

function IconButton({ label, children, onClick, active = false }: { label: string; children: ReactNode; onClick: () => void; active?: boolean }) {
  return <button type="button" className={`icon-button ${active ? 'active' : ''}`} aria-label={label} title={label} onClick={onClick}>{children}</button>
}

function preference<T extends string>(key: string, values: readonly T[], fallback: T): T {
  const saved = localStorage.getItem(key)
  return values.find(value => value === saved) ?? fallback
}

function noteStyle(note: Note): CSSProperties {
  const [, paper, dark, accent] = colors[note.color]
  return { '--note-paper': paper, '--note-dark': dark, '--note-accent': accent } as CSSProperties
}

export function App() {
  const [notes, setNotes] = useState<Note[]>([])
  const notesRef = useRef(notes)
  const [ready, setReady] = useState(false)
  const [opened, setOpened] = useState<string | null>(null)
  const [page, setPage] = useState<Page>('notes')
  const [query, setQuery] = useState('')
  const [filter, setFilter] = useState<'all' | NoteType>('all')
  const [tag, setTag] = useState('')
  const [layout, setLayout] = useState(() => preference<Layout>('plume-layout', ['grid', 'list', 'compact', 'tabs'], 'grid'))
  const [theme, setTheme] = useState(() => preference<Theme>('plume-theme', ['paper', 'dark', 'system'], 'paper'))
  const [menu, setMenu] = useState<'new' | 'layout' | null>(null)
  const [message, setMessage] = useState('')
  const [storageError, setStorageError] = useState('')
  const [install, setInstall] = useState<InstallPrompt | null>(null)
  const [importing, setImporting] = useState(false)
  const importInput = useRef<HTMLInputElement>(null)
  const folderInput = useRef<HTMLInputElement>(null)

  useEffect(() => {
    loadNotes().then(loaded => {
      notesRef.current = loaded
      setNotes(loaded)
      setReady(true)
    }).catch(() => setStorageError('Le stockage local est indisponible dans ce navigateur.'))
  }, [])

  useEffect(() => {
    document.documentElement.dataset.theme = theme
    localStorage.setItem('plume-theme', theme)
  }, [theme])
  useEffect(() => { localStorage.setItem('plume-layout', layout) }, [layout])
  useEffect(() => {
    const listener = (event: Event) => { event.preventDefault(); setInstall(event as InstallPrompt) }
    window.addEventListener('beforeinstallprompt', listener)
    return () => window.removeEventListener('beforeinstallprompt', listener)
  }, [])
  useEffect(() => {
    if (!message) return
    const timeout = window.setTimeout(() => setMessage(''), 4500)
    return () => window.clearTimeout(timeout)
  }, [message])
  useEffect(() => {
    const dismiss = (event: KeyboardEvent) => { if (event.key === 'Escape') setMenu(null) }
    window.addEventListener('keydown', dismiss)
    return () => window.removeEventListener('keydown', dismiss)
  }, [])

  function apply(note: Note) {
    const next = [...notesRef.current.filter(item => item.id !== note.id), note]
    notesRef.current = next
    setNotes(next)
    void saveNote(note).catch(() => setStorageError('L’enregistrement local a échoué. Exporte la note pour conserver ton texte.'))
  }
  function patch(id: string, changes: Partial<Note>) {
    const note = notesRef.current.find(item => item.id === id)
    if (note) apply({ ...note, ...changes, updatedAt: Date.now() })
  }
  function create(type: NoteType) {
    if (!ready) return
    const note = newNote(type)
    apply(note)
    setMenu(null)
    setOpened(note.id)
  }
  async function importFiles(files: File[]) {
    if (!ready || !files.length || importing) return
    setImporting(true)
    try {
      const result = await readFiles(files, notesRef.current)
      await saveNotes(result.created)
      const next = [...notesRef.current, ...result.created]
      notesRef.current = next
      setNotes(next)
      setPage('notes')
      setMessage(result.created.length ? `${result.created.length} note(s) importée(s)${result.conflicts ? ` · ${result.conflicts} version(s) conservée(s) séparément` : ''}.` : 'Aucune nouvelle note dans la sélection.')
    } catch (error) {
      setMessage(error instanceof Error ? error.message : 'Import impossible.')
    } finally { setImporting(false) }
  }
  const active = notes.find(note => note.id === opened && !note.deleted)
  const live = notes.filter(note => !note.deleted)
  const trashed = notes.filter(note => note.deleted).sort((a, b) => b.updatedAt - a.updatedAt)
  const tags = [...new Set(live.flatMap(note => note.tags))].sort((a, b) => a.localeCompare(b, 'fr'))
  const words = query.trim().toLocaleLowerCase('fr')
  const shown = live.filter(note => (filter === 'all' || filter === note.type) && (!tag || note.tags.includes(tag)) &&
    (!words || [note.title, note.content, ...note.tags].join(' ').toLocaleLowerCase('fr').includes(words)))
    .sort((a, b) => Number(b.pinned) - Number(a.pinned) || b.updatedAt - a.updatedAt)

  return <>
    <input ref={importInput} type="file" multiple hidden accept=".txt,.md,.markdown,.json" onChange={event => {
      void importFiles(Array.from(event.currentTarget.files ?? [])); event.currentTarget.value = ''
    }} />
    <input ref={node => { folderInput.current = node; node?.setAttribute('webkitdirectory', '') }} type="file" multiple hidden onChange={event => {
      const selection = Array.from(event.currentTarget.files ?? [])
      const rootFiles = selection.filter(file => file.webkitRelativePath.split('/').length === 2)
      void importFiles(rootFiles); event.currentTarget.value = ''
    }} />

    {active ? <div className={layout === 'tabs' ? 'workspace-tabs' : undefined}>
      {layout === 'tabs' && <nav aria-label="Onglets de notes" className="tabs-nav">
        <h2>Plume</h2>
        {shown.map(note => <button key={note.id} aria-current={active.id === note.id ? 'page' : undefined}
          onClick={() => setOpened(note.id)}>{note.title || 'Sans titre'}</button>)}
      </nav>}
      <Editor key={active.id} note={active} onBack={() => setOpened(null)}
      onChange={changes => patch(active.id, changes)} onTrash={() => {
        patch(active.id, { deleted: true }); setOpened(null); setMessage('Note placée dans la corbeille.')
      }} /></div> : <main className="shell">
      <header className="topbar">
        {page !== 'notes' && <IconButton label="Retour" onClick={() => setPage(page === 'trash' ? 'settings' : 'notes')}><ArrowLeft /></IconButton>}
        <h1>{page === 'notes' ? 'Plume' : page === 'settings' ? 'Paramètres' : 'Corbeille'}</h1>
        {page === 'notes' && <div className="toolbar">
          <IconButton label="Ouvrir des fichiers" onClick={() => importInput.current?.click()}><FolderOpen /></IconButton>
          <div className="menu-anchor">
            <IconButton label="Mode d’affichage" active={menu === 'layout'} onClick={() => setMenu(menu === 'layout' ? null : 'layout')}>
              {layout === 'grid' ? <Grid2X2 /> : layout === 'list' ? <List /> : layout === 'tabs' ? <PanelLeft /> : <ListFilter />}
            </IconButton>
            {menu === 'layout' && <div className="dropdown">{(Object.keys(labels) as Layout[]).map(mode =>
              <button key={mode} onClick={() => { setLayout(mode); setMenu(null) }}>{labels[mode]}{layout === mode && <Check size={17} />}</button>
            )}</div>}
          </div>
          <IconButton label="Paramètres" onClick={() => { setPage('settings'); setMenu(null) }}><Settings /></IconButton>
        </div>}
      </header>

      {page === 'notes' && <>
        <div className="home-content">
          <div className="search"><Search size={20} /><input type="search" aria-label="Rechercher des notes" placeholder="Rechercher des notes…" value={query} onChange={event => setQuery(event.target.value)} />
            {query && <IconButton label="Effacer la recherche" onClick={() => setQuery('')}><X size={18} /></IconButton>}
          </div>
          <div className="chips" aria-label="Type de note">
            {([['all', 'Toutes'], ['SIMPLE', 'Note simple'], ['MARKDOWN', 'Markdown']] as const).map(([type, name]) =>
              <button key={type} className={`chip ${filter === type ? 'selected' : ''}`} aria-pressed={filter === type} onClick={() => setFilter(type)}>{name}</button>)}
          </div>
          {tags.length > 0 && <div className="chips" aria-label="Tags">{tags.map(value =>
            <button key={value} className={`chip ${tag === value ? 'selected' : ''}`} aria-pressed={tag === value} onClick={() => setTag(value === tag ? '' : value)}>#{value}</button>
          )}</div>}
          {shown.length > 0 ? <section className={`cards ${layout}`} aria-label="Notes">{shown.map(note =>
            <NoteCard key={note.id} note={note} compact={layout === 'compact'} onOpen={() => setOpened(note.id)} onPin={() => patch(note.id, { pinned: !note.pinned })} />
          )}</section> : ready && (live.length > 0 || !storageError) && <div className="empty">
            <div className="empty-icon"><FileText size={38} strokeWidth={1.6} /></div>
            <h2>{live.length ? 'Aucune note trouvée' : 'Aucune note pour le moment'}</h2>
            {!live.length && <>
              <p>Créez une note simple ou un document Markdown.</p>
              <div className="empty-actions">
                <button className="soft-button" onClick={() => create('SIMPLE')}><NotebookPen size={17} />Note simple</button>
                <button className="soft-button secondary" onClick={() => create('MARKDOWN')}><Code size={18} />Markdown</button>
              </div>
            </>}
          </div>}
        </div>
        <div className="fab-area">
          {menu === 'new' && <div className="fab-options">
            <button className="soft-button" onClick={() => create('SIMPLE')}><NotebookPen size={18} />Nouvelle note simple</button>
            <button className="soft-button secondary" onClick={() => create('MARKDOWN')}><Code size={20} />Nouvelle note Markdown</button>
          </div>}
          <button className="fab" aria-expanded={menu === 'new'} aria-label={menu === 'new' ? 'Fermer le menu de création' : 'Créer une note'} disabled={!ready} onClick={() => setMenu(menu === 'new' ? null : 'new')}>
            {menu === 'new' ? <X size={25} /> : <Plus size={27} />}
          </button>
        </div>
      </>}

      {page === 'settings' && <div className="settings-content">
        <section className="setting-card">
          <h2>Stockage local</h2>
          <p>Les notes sont conservées dans ce navigateur et restent accessibles hors ligne après le premier chargement.</p>
          <div className="setting-actions">
            <button className="soft-button" disabled={!ready || importing} onClick={() => importInput.current?.click()}><FileText size={17} />Importer des fichiers</button>
            <button className="soft-button secondary" disabled={!ready || importing} onClick={() => folderInput.current?.click()}><FolderOpen size={18} />Importer un dossier Plume</button>
          </div>
          {install && <div className="setting-actions"><button className="chip" onClick={async () => {
            await install.prompt()
            await install.userChoice
            setInstall(null)
          }}>Installer Plume</button></div>}
        </section>
        <section className="setting-card">
          <h2>Apparence</h2>
          <div className="chips">
            {([['paper', 'Papier chaud'], ['dark', 'Encre nocturne'], ['system', 'Système']] as const).map(([value, name]) =>
              <button key={value} className={`chip ${theme === value ? 'selected' : ''}`} aria-pressed={theme === value} onClick={() => setTheme(value)}>{name}</button>)}
          </div>
        </section>
        <section className="setting-card">
          <h2>Corbeille</h2>
          <button className="chip" onClick={() => setPage('trash')}><Trash2 size={16} />Voir les notes supprimées ({trashed.length})</button>
        </section>
      </div>}

      {page === 'trash' && <section className="settings-content" aria-label="Notes supprimées">
        {!trashed.length && <p className="subtle">La corbeille est vide.</p>}
        {trashed.map(note => <div className="setting-card trash-row" key={note.id}>
          <div><h2>{note.title || 'Sans titre'}</h2><p>{note.content.slice(0, 100)}</p></div>
          <button className="chip" onClick={() => patch(note.id, { deleted: false })}>Restaurer</button>
        </div>)}
      </section>}
    </main>}
    {storageError && <p className="snackbar error" role="alert">{storageError}</p>}
    {message && !storageError && <p className="snackbar" role="status">{message}</p>}
  </>
}

function NoteCard({ note, compact, onOpen, onPin }: { note: Note; compact: boolean; onOpen: () => void; onPin: () => void }) {
  return <article className="note-card" style={noteStyle(note)}>
    <div className="card-top">
      <span className="format-badge">{note.type === 'MARKDOWN' ? 'MD' : 'TXT'}</span>
      <IconButton label={note.pinned ? 'Désépingler la note' : 'Épingler la note'} active={note.pinned} onClick={onPin}>
        <Pin size={17} fill={note.pinned ? 'currentColor' : 'none'} />
      </IconButton>
    </div>
    <button className="note-open" onClick={onOpen} aria-label={`Ouvrir ${note.title || 'Sans titre'}`}>
      <h2>{note.title || 'Sans titre'}</h2>
      {!compact && note.content && <p className="excerpt">{note.content.trim()}</p>}
      {!compact && note.tags.length > 0 && <div className="card-tags">{note.tags.slice(0, 3).map(value => <span key={value}>#{value}</span>)}</div>}
      <time dateTime={new Date(note.updatedAt).toISOString()}>{time.format(note.updatedAt)}</time>
    </button>
  </article>
}

function Editor({ note, onBack, onChange, onTrash }: { note: Note; onBack: () => void; onChange: (changes: Partial<Note>) => void; onTrash: () => void }) {
  const [preview, setPreview] = useState(false)
  const [panel, setPanel] = useState<'colors' | 'menu' | null>(null)
  const [tagDraft, setTagDraft] = useState<string | null>(null)
  const rich = useRef<HTMLDivElement>(null)
  const editing = note.type === 'SIMPLE' && !preview
  useEffect(() => {
    if (editing && rich.current) rich.current.innerHTML = note.html ?? escapeHtml(note.content).replaceAll('\n', '<br>')
    // Only initialise when mounting a fresh editable surface to preserve the cursor on input.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [editing])

  function recordRichText() {
    const surface = rich.current
    if (!surface) return
    const html = sanitize(surface.innerHTML)
    const hasFormatting = /<(?!\/?(?:div|br)(?:\s|>|\/))[a-z]/i.test(html)
    onChange({ content: surface.innerText, html: hasFormatting ? html : null })
  }
  function format(command: string) {
    rich.current?.focus()
    document.execCommand(command)
    recordRichText()
  }
  function setType(type: NoteType) {
    if (type === note.type) return
    setPreview(false)
    if (type === 'MARKDOWN') onChange({ type, content: noteMarkdown(note), html: null })
    else {
      const html = markdownHtml(note.content)
      onChange({ type, content: htmlToText(html), html })
    }
  }
  function addTag() {
    const tag = tagDraft?.trim().replace(/^#/, '').trim()
    if (tag && !note.tags.includes(tag)) onChange({ tags: [...note.tags, tag] })
    setTagDraft(null)
  }
  return <main className="editor" style={noteStyle(note)}>
    <header className="topbar editor-bar">
      <IconButton label="Retour aux notes" onClick={onBack}><ArrowLeft /></IconButton>
      <div className="type-toggle" aria-label="Type de note">
        <button className={`chip ${note.type === 'SIMPLE' ? 'selected' : ''}`} onClick={() => setType('SIMPLE')} aria-pressed={note.type === 'SIMPLE'}>Simple</button>
        <button className={`chip ${note.type === 'MARKDOWN' ? 'selected' : ''}`} onClick={() => setType('MARKDOWN')} aria-pressed={note.type === 'MARKDOWN'}>MD</button>
      </div>
      <div className="toolbar">
        <IconButton label={preview ? 'Modifier' : 'Aperçu'} active={preview} onClick={() => setPreview(!preview)}>{preview ? <NotebookPen /> : <Eye />}</IconButton>
        <div className="menu-anchor">
          <IconButton label="Couleur de la note" active={panel === 'colors'} onClick={() => setPanel(panel === 'colors' ? null : 'colors')}><Palette /></IconButton>
          {panel === 'colors' && <div className="dropdown swatches" aria-label="Couleurs">{(Object.keys(colors) as NoteColor[]).map(color =>
            <button key={color} aria-label={colors[color][0]} title={colors[color][0]} onClick={() => { onChange({ color }); setPanel(null) }} style={{ background: colors[color][1], color: colors[color][3] }}>
              {color === note.color && <Check size={19} />}
            </button>
          )}</div>}
        </div>
        <div className="menu-anchor">
          <IconButton label="Options de la note" onClick={() => setPanel(panel === 'menu' ? null : 'menu')}><EllipsisVertical /></IconButton>
          {panel === 'menu' && <div className="dropdown">
            <button onClick={() => { onChange({ pinned: !note.pinned }); setPanel(null) }}><Pin size={17} />{note.pinned ? 'Désépingler' : 'Épingler'}</button>
            <button onClick={() => { downloadNote(note); setPanel(null) }}><Download size={18} />Exporter</button>
            <button className="danger" onClick={onTrash}><Trash2 size={18} />Supprimer la note</button>
          </div>}
        </div>
      </div>
    </header>
    <div className="editor-sheet">
      <input className="note-title" aria-label="Titre" placeholder="Titre" value={note.title} onChange={event => onChange({ title: event.target.value })} />
      <div className="chips editor-tags">
        {note.tags.map(tag => <button key={tag} className="chip" aria-label={`Retirer le tag ${tag}`} onClick={() => onChange({ tags: note.tags.filter(value => value !== tag) })}>#{tag}<X size={13} /></button>)}
        {tagDraft === null ? <button className="chip" onClick={() => setTagDraft('')}><Plus size={14} />tag</button> :
          <form onSubmit={event => { event.preventDefault(); addTag() }}>
            <input autoFocus aria-label="Nouveau tag" value={tagDraft} onChange={event => setTagDraft(event.target.value)} onBlur={addTag} />
          </form>}
      </div>
      {preview ? <div className="note-body markdown-preview" aria-label="Aperçu de la note" dangerouslySetInnerHTML={{ __html:
        note.type === 'MARKDOWN' ? markdownHtml(note.content) : sanitize(note.html ?? escapeHtml(note.content).replaceAll('\n', '<br>'))
      }} /> : note.type === 'MARKDOWN' ?
        <textarea className="note-body markdown-editor" aria-label="Contenu Markdown" placeholder="Écrivez votre note…" value={note.content} onChange={event => onChange({ content: event.target.value })} /> :
        <div ref={rich} className="note-body rich-editor" role="textbox" aria-label="Contenu de la note" aria-multiline="true"
          contentEditable suppressContentEditableWarning data-placeholder="Écrivez votre note…" onInput={recordRichText}
          onPaste={event => {
            event.preventDefault()
            document.execCommand('insertText', false, event.clipboardData.getData('text/plain'))
            recordRichText()
          }} />}
    </div>
    {editing && <div className="format-toolbar" aria-label="Mise en forme">
      {([
        ['Gras', 'bold', Bold], ['Italique', 'italic', Italic], ['Souligné', 'underline', Underline],
        ['Barré', 'strikeThrough', Strikethrough], ['Liste à puces', 'insertUnorderedList', ListChecks]
      ] as const).map(([label, command, Icon]) => <button key={command} aria-label={label} title={label}
        onMouseDown={event => event.preventDefault()} onClick={() => format(command)}><Icon size={19} /></button>)}
    </div>}
  </main>
}
