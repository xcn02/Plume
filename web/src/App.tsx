import { language, local, saveLanguage, tr } from './locale'
import { exportBackup, exportNote, importBackup, type ExportFormat } from './backup'
import { hydrateRichImages, plainRichHtml, richImageMarker } from './inlineImages'
import { NoteImages } from './NoteImages'
import { assetFolder, imageSegments, insertImageLines, stripImageLines, type NoteImage } from './images'
import { englishTemplates, frenchTemplates } from './templates'
import { useEffect, useRef, useState, type CSSProperties, type ReactNode } from 'react'
import { ArrowLeft, Bold, Check, Clock3, Code, Download, EllipsisVertical, Eraser, Eye, FileText, FolderOpen, Grid2X2, Heading, Highlighter, IndentDecrease, IndentIncrease, Italic, Image as ImageIcon, Link, List, ListChecks, ListOrdered, Quote, ListFilter, Minus, NotebookPen, PanelLeft, Palette, Pin, Plus, Redo2, RefreshCw, Search, Settings, Strikethrough, Table2, Trash2, Type, Underline, Undo2, X } from 'lucide-react'
import { colors, getDirectory, rememberDirectory, escapeHtml, htmlToText, loadNotes, markdownHtml, newNote, noteMarkdown, readFiles, sanitize, saveNote, saveNotes, type Note, type NoteColor, type NoteType } from './notes'

import { changeMarkdownTask, previewMarkdown } from './checklist'
import { StorageSettings } from './StorageSettings'
import { directoryProvider, folderPicker, openComputerFolder, type Directory, type StorageProvider } from './providers'
import { previewStorageConflict, syncStorage, type ConflictChoice } from './sync'

type Layout = 'grid' | 'list' | 'compact' | 'tabs'
type Theme = 'paper' | 'dark' | 'system'
const sortLabels = {
  updated: 'Dernière modification', oldest: 'Modification la plus ancienne', newest: 'Création récente',
  created: 'Création ancienne', title: 'Titre A à Z', reverse: 'Titre Z à A', color: 'Couleur',
} as const
const noteSort: Record<keyof typeof sortLabels, (a: Note, b: Note) => number> = {
  updated: (a, b) => b.updatedAt - a.updatedAt, oldest: (a, b) => a.updatedAt - b.updatedAt,
  newest: (a, b) => b.createdAt - a.createdAt, created: (a, b) => a.createdAt - b.createdAt,
  title: (a, b) => a.title.localeCompare(b.title, 'fr'), reverse: (a, b) => b.title.localeCompare(a.title, 'fr'),
  color: (a, b) => colors[a.color][0].localeCompare(colors[b.color][0], 'fr'),
}

type Page = 'notes' | 'settings' | 'trash'
type InstallPrompt = Event & { prompt(): Promise<void>; userChoice: Promise<{ outcome: string }> }

const labels: Record<Layout, string> = { grid: 'Grille', list: 'Liste', compact: 'Condensée', tabs: 'Onglets verticaux' }
const time = (date: number) => new Intl.DateTimeFormat(language(), { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' }).format(date)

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
  const [locale, setLocale] = useState(language)
  const templates = locale === 'en' ? englishTemplates : frenchTemplates
  useEffect(() => { document.documentElement.lang = locale }, [locale])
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
  const [pinnedFirst, setPinnedFirst] = useState(() => localStorage.getItem('plume-pinned-first') !== 'false')
  const [defaultSize, setDefaultSize] = useState(() => Number(localStorage.getItem('plume-default-size')) || 16)
  const [autoSync, setAutoSync] = useState(() => Number(localStorage.getItem('plume-sync-minutes')) || 0)
  const [savedFolder, setSavedFolder] = useState<{ id: string; handle: FileSystemDirectoryHandle }>()
  const [sort, setSort] = useState(() => preference('plume-sort', Object.keys(sortLabels) as (keyof typeof sortLabels)[], 'updated'))
  const templateDialog = useRef<HTMLDialogElement>(null)
  const [menu, setMenu] = useState<'new' | 'layout' | null>(null)
  const [message, setMessage] = useState('')
  const [storageError, setStorageError] = useState('')
  const [install, setInstall] = useState<InstallPrompt | null>(null)
  const [importing, setImporting] = useState(false)
  const [provider, setProvider] = useState<StorageProvider | null>(null)
  const [storageKey, setStorageKey] = useState(() => localStorage.getItem('plume-active-storage') ?? '')
  const [syncing, setSyncing] = useState(false)
  const [lastSync, setLastSync] = useState<number | null>(null)
  const syncLock = useRef(false)
  const [comparison, setComparison] = useState<{ note: Note; text: string; version: Omit<ConflictChoice, 'choice'> } | null>(null)

  const importInput = useRef<HTMLInputElement>(null)
  const folderInput = useRef<HTMLInputElement>(null)
  const backupInput = useRef<HTMLInputElement>(null)

  useEffect(() => {
    void getDirectory().then(setSavedFolder).catch(() => undefined)
    loadNotes().then(loaded => {
      notesRef.current = loaded
      setNotes(loaded)
      setReady(true)
    }).catch(() => setStorageError(tr("Le stockage local est indisponible dans ce navigateur.")))
  }, [])

  useEffect(() => {
    document.documentElement.dataset.theme = theme
    localStorage.setItem('plume-theme', theme)
  }, [theme])
  useEffect(() => { localStorage.setItem('plume-layout', layout) }, [layout])
  useEffect(() => { localStorage.setItem('plume-sort', sort) }, [sort])
  useEffect(() => { localStorage.setItem('plume-pinned-first', String(pinnedFirst)) }, [pinnedFirst])
  useEffect(() => { localStorage.setItem('plume-default-size', String(defaultSize)) }, [defaultSize])
  useEffect(() => {
    localStorage.setItem('plume-sync-minutes', String(autoSync))
    if (!autoSync || !provider) return
    const timer = window.setInterval(() => {
      if (!opened && !syncLock.current && !importing && !document.hidden) syncNow()
    }, autoSync * 60_000)
    return () => window.clearInterval(timer)
  }, [autoSync, provider, opened, importing])
  useEffect(() => { localStorage.setItem('plume-active-storage', storageKey) }, [storageKey])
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
    void saveNote(note).catch(() => setStorageError(tr("L’enregistrement local a échoué. Exporte la note pour conserver ton texte.")))
  }
  function patch(id: string, changes: Partial<Note>) {
    const note = notesRef.current.find(item => item.id === id)
    if (note) apply({ ...note, ...changes, updatedAt: Date.now() })
  }
  async function synchronize(storage: StorageProvider, resolution?: ConflictChoice) {
    if (syncLock.current || importing || !ready) throw new Error(tr("Une opération est déjà en cours."))
    syncLock.current = true
    setSyncing(true)
    try {
      const result = await syncStorage(storage, notesRef.current, resolution)
      await saveNotes(result.notes)
      const changed = new Set(result.notes.map(note => note.id))
      const next = [...notesRef.current.filter(note => !changed.has(note.id)), ...result.notes]
      notesRef.current = next
      setNotes(next)
      setLastSync(Date.now())
      setMessage(`${result.received} ${local("reçue(s)", "received")} · ${result.sent} ${local("envoyée(s)", "sent")}${result.issues ? ` · ${result.issues} ${local("à vérifier", "to review")}` : ''}.`)
    } finally { syncLock.current = false; setSyncing(false) }
  }
  async function connect(storage: StorageProvider) {
    await synchronize(storage)
    setProvider(storage)
    setStorageKey(storage.key)
  }
  async function chooseComputerFolder(reopen: boolean) {
    try {
      const handle = reopen && savedFolder ? savedFolder.handle as Directory : await openComputerFolder()
      if (reopen && await handle.requestPermission({ mode: 'readwrite' }) !== 'granted') {
        throw new Error(tr("Autorisation du dossier refusée."))
      }
      const id = savedFolder && await handle.isSameEntry(savedFolder.handle) ? savedFolder.id : crypto.randomUUID()
      await connect(directoryProvider(handle, `folder:${id}`))
      const saved = { id, handle }
      setSavedFolder(saved)
      await rememberDirectory(id, handle)
      setPage('notes')
    } catch (error) {
      if (!(error instanceof DOMException && error.name === 'AbortError')) {
        setMessage(error instanceof Error ? tr(error.message) : tr("Impossible d’ouvrir le dossier."))
      }
    }
  }
  function syncNow(resolution?: ConflictChoice) {
    if (!provider) return
    void synchronize(provider, resolution).then(() => setComparison(null)).catch(error => {
      setMessage(error instanceof Error ? tr(error.message) : tr("Synchronisation impossible."))
    })
  }
  function compare(note: Note) {
    if (!provider || syncing) return
    void previewStorageConflict(provider, note).then(result => setComparison({ note, ...result }))
      .catch(error => setMessage(error instanceof Error ? tr(error.message) : tr("Comparaison impossible.")))
  }
  function create(type: NoteType, template?: typeof templates[number]) {
    if (!ready || syncing || importing) return
    const note = newNote(type)
    if (defaultSize !== 16) note.paperSize = defaultSize
    if (template) {
      const now = new Date()
      const fill = (text: string) => text.replaceAll('{{date}}', now.toLocaleDateString(language()))
        .replaceAll('{{time}}', now.toLocaleTimeString(language(), { hour: '2-digit', minute: '2-digit' }))
      Object.assign(note, { title: fill(template.title), content: fill(template.content), tags: template.tags, color: template.color })
    }
    if (storageKey) note.connection = { storage: storageKey }
    apply(note)
    setMenu(null)
    setOpened(note.id)
  }
  async function importFiles(files: File[]) {
    if (!ready || !files.length || importing || syncing) return
    setImporting(true)
    try {
      const result = files.length === 1 && /\.zip$/i.test(files[0].name)
        ? await importBackup(files[0], notesRef.current) : await readFiles(files, notesRef.current)
      await saveNotes(result.created)
      const next = [...notesRef.current, ...result.created]
      notesRef.current = next
      setNotes(next)
      setStorageKey('')
      setProvider(null)
      setPage('notes')
      setMessage(result.created.length ? `${result.created.length} ${local("note(s) importée(s)", "notes imported")}${result.conflicts ? ` · ${result.conflicts} ${local("version(s) conservée(s) séparément", "versions kept separately")}` : ''}.` : tr("Aucune nouvelle note dans la sélection."))
    } catch (error) {
      setMessage(error instanceof Error ? tr(error.message) : tr("Import impossible."))
    } finally { setImporting(false) }
  }
  const active = notes.find(note => note.id === opened && !note.deleted)
  const workspace = notes.filter(note => (note.connection?.storage ?? '') === storageKey)
  const live = workspace.filter(note => !note.deleted)
  const issues = live.filter(note => note.connection?.issue)
  const trashed = workspace.filter(note => note.deleted).sort((a, b) => b.updatedAt - a.updatedAt)
  const tags = [...new Set(live.flatMap(note => note.tags))].sort((a, b) => a.localeCompare(b, 'fr'))
  const words = query.trim().toLocaleLowerCase('fr')
  const shown = live.filter(note => (filter === 'all' || filter === note.type) && (!tag || note.tags.includes(tag)) &&
    (!words || [note.title, note.content, ...note.tags].join(' ').toLocaleLowerCase('fr').includes(words)))
    .sort((a, b) => (pinnedFirst ? Number(b.pinned) - Number(a.pinned) : 0) || noteSort[sort](a, b))

  return <>
    <dialog ref={templateDialog} className="setting-card templates-dialog" aria-label={tr("Modèles de notes")}>
      <div className="setting-actions"><h2>{tr("Modèles de notes")}</h2><button className="chip" onClick={() => templateDialog.current?.close()}>{tr("Fermer")}</button></div>
      <div className="template-list">{templates.map(template =>
        <button key={template.id} className="chip" onClick={() => { templateDialog.current?.close(); create('MARKDOWN', template) }}>{template.name}</button>
      )}</div>
    </dialog>
    <input ref={backupInput} type="file" hidden accept=".zip,application/zip" onChange={event => {
      void importFiles(Array.from(event.currentTarget.files ?? [])); event.currentTarget.value = ''
    }} />
    <input ref={importInput} type="file" multiple hidden accept=".txt,.md,.markdown,.json" onChange={event => {
      void importFiles(Array.from(event.currentTarget.files ?? [])); event.currentTarget.value = ''
    }} />
    <input ref={node => { folderInput.current = node; node?.setAttribute('webkitdirectory', '') }} type="file" multiple hidden onChange={event => {
      const selection = Array.from(event.currentTarget.files ?? [])
      const rootFiles = selection.filter(file => file.webkitRelativePath.split('/').length === 2 ||
        (file.webkitRelativePath.split('/').length === 3 && file.webkitRelativePath.split('/')[1] === assetFolder))
      void importFiles(rootFiles); event.currentTarget.value = ''
    }} />

    {active ? <div className={layout === 'tabs' ? 'workspace-tabs' : undefined}>
      {layout === 'tabs' && <nav aria-label={tr("Onglets de notes")} className="tabs-nav">
        <h2>Plume</h2>
        {shown.map(note => <button key={note.id} aria-current={active.id === note.id ? 'page' : undefined}
          onClick={() => setOpened(note.id)}>{note.title || tr("Sans titre")}</button>)}
      </nav>}
      <Editor key={active.id} note={active} onError={setMessage} onDuplicate={() => {
        if (syncLock.current) return
        const base = newNote(active.type)
        apply({ ...active, id: base.id, title: `${active.title || tr("Sans titre")} ${local("(copie)", "(copy)")}`,
          createdAt: base.createdAt, updatedAt: base.updatedAt, readOnly: false,
          source: undefined, importedHash: undefined,
          connection: active.connection && { storage: active.connection.storage } })
        setOpened(base.id)
      }} onBack={() => setOpened(null)}
      onCopyToStorage={!active.connection && provider ? () => {
        apply({ ...active, id: crypto.randomUUID(), connection: { storage: provider.key },
          source: undefined, importedHash: undefined, updatedAt: Date.now() })
        setMessage(tr("Copie prête à envoyer au prochain passage. La note locale est conservée."))
      } : undefined}
      onChange={changes => patch(active.id, changes)} onTrash={() => {
        patch(active.id, { deleted: true }); setOpened(null); setMessage(active.connection ? tr("Copie placée dans la corbeille Web. Le fichier distant reste disponible.") : tr("Note placée dans la corbeille."))
      }} /></div> : <main className="shell">
      <header className="topbar">
        {page !== 'notes' && <IconButton label={tr("Retour")} onClick={() => setPage(page === 'trash' ? 'settings' : 'notes')}><ArrowLeft /></IconButton>}
        <h1>{page === 'notes' ? 'Plume' : page === 'settings' ? tr("Paramètres") : tr("Corbeille")}</h1>
        {page === 'notes' && <div className="toolbar">
          {storageKey && <IconButton label={tr("Synchroniser les notes")} onClick={() => provider && !syncing ? syncNow() : setPage('settings')}><RefreshCw /></IconButton>}
          <IconButton label={tr("Ouvrir des fichiers")} onClick={() => importInput.current?.click()}><FolderOpen /></IconButton>
          <div className="menu-anchor">
            <IconButton label={tr("Mode d’affichage")} active={menu === 'layout'} onClick={() => setMenu(menu === 'layout' ? null : 'layout')}>
              {layout === 'grid' ? <Grid2X2 /> : layout === 'list' ? <List /> : layout === 'tabs' ? <PanelLeft /> : <ListFilter />}
            </IconButton>
            {menu === 'layout' && <div className="dropdown">{(Object.keys(labels) as Layout[]).map(mode =>
              <button key={mode} onClick={() => { setLayout(mode); setMenu(null) }}>{tr(labels[mode])}{layout === mode && <Check size={17} />}</button>
            )}</div>}
          </div>
          <IconButton label={tr("Paramètres")} onClick={() => { setPage('settings'); setMenu(null) }}><Settings /></IconButton>
        </div>}
      </header>

      {page === 'notes' && <>
        <div className="home-content">
          {storageKey && <div className="connection-bar">{provider?.label ?? tr("Copie hors ligne du stockage synchronisé")}
            {lastSync && provider && <span> · {time(lastSync)}</span>}
            {!!issues.length && <button className="chip" onClick={() => setPage('settings')}>{issues.length} {local("à vérifier", "to review")}</button>}
          </div>}
          <div className="folder-shortcut">
            <button className="soft-button secondary" disabled={!ready || importing || syncing} onClick={() => {
              if (folderPicker || savedFolder) void chooseComputerFolder(!!savedFolder)
              else setPage('settings')
            }}><FolderOpen size={18} />{savedFolder ? `${tr("Rouvrir")} ${savedFolder.handle.name}` : tr("Ouvrir un dossier sur l’ordinateur")}</button>
            {savedFolder && folderPicker && <button className="chip" disabled={importing || syncing}
              onClick={() => void chooseComputerFolder(false)}>{tr("Changer de dossier")}</button>}
          </div>

          <div className="search"><Search size={20} /><input type="search" aria-label={tr("Rechercher des notes")} placeholder={tr("Rechercher des notes…")} value={query} onChange={event => setQuery(event.target.value)} />
            {query && <IconButton label={tr("Effacer la recherche")} onClick={() => setQuery('')}><X size={18} /></IconButton>}
          </div>
          <div className="chips" aria-label={tr("Type de note")}>
            {([['all', tr('Toutes')], ['SIMPLE', tr("Note simple")], ['MARKDOWN', 'Markdown']] as const).map(([type, name]) =>
              <button key={type} className={`chip ${filter === type ? 'selected' : ''}`} aria-pressed={filter === type} onClick={() => setFilter(type)}>{tr(name)}</button>)}
          </div>
          {tags.length > 0 && <div className="chips" aria-label="Tags">{tags.map(value =>
            <button key={value} className={`chip ${tag === value ? 'selected' : ''}`} aria-pressed={tag === value} onClick={() => setTag(value === tag ? '' : value)}>#{value}</button>
          )}</div>}
          {shown.length > 0 ? <section className={`cards ${layout}`} aria-label="Notes">{shown.map(note =>
            <NoteCard key={note.id} note={note} compact={layout === 'compact'} onOpen={() => { if (!syncing) setOpened(note.id) }} onPin={() => { if (!syncing) patch(note.id, { pinned: !note.pinned }) }} />
          )}</section> : ready && (live.length > 0 || !storageError) && <div className="empty">
            <div className="empty-icon"><FileText size={38} strokeWidth={1.6} /></div>
            <h2>{live.length ? tr("Aucune note trouvée") : tr("Aucune note pour le moment")}</h2>
            {!live.length && <>
              <p>{tr("Créez une note simple ou un document Markdown.")}</p>
              <div className="empty-actions">
                <button className="soft-button" onClick={() => create('SIMPLE')}><NotebookPen size={17} />{tr("Note simple")}</button>
                <button className="soft-button secondary" onClick={() => create('MARKDOWN')}><Code size={18} />Markdown</button>
              </div>
            </>}
          </div>}
        </div>
        <div className="fab-area">
          {menu === 'new' && <div className="fab-options">
            <button className="soft-button secondary" onClick={() => templateDialog.current?.showModal()}><FileText size={18} />{tr("À partir d’un modèle")}</button>
            <button className="soft-button" onClick={() => create('SIMPLE')}><NotebookPen size={18} />{tr("Nouvelle note simple")}</button>
            <button className="soft-button secondary" onClick={() => create('MARKDOWN')}><Code size={20} />{tr("Nouvelle note Markdown")}</button>
          </div>}
          <button className="fab" aria-expanded={menu === 'new'} aria-label={menu === 'new' ? tr("Fermer le menu de création") : tr("Créer une note")} disabled={!ready} onClick={() => setMenu(menu === 'new' ? null : 'new')}>
            {menu === 'new' ? <X size={25} /> : <Plus size={27} />}
          </button>
        </div>
      </>}

      {page === 'settings' && <div className="settings-content">
        <StorageSettings connected={provider?.label ?? ''} busy={syncing || importing || !ready}
          onConnect={connect} onSync={() => syncNow()} onDisconnect={() => {
            setProvider(null); setStorageKey(''); setLastSync(null)
          }} />
        {(storageKey || provider) && <button className="chip" disabled={syncing || importing}
          onClick={() => { setStorageKey(storageKey ? '' : provider?.key ?? ''); setPage('notes') }}>
          {storageKey ? tr("Voir les notes locales") : tr("Voir les notes synchronisées")}
        </button>}
        {!!issues.length && <section className="setting-card">
          <h2>{tr("Notes à vérifier")}</h2>
          {issues.map(note => <div key={note.id}>
            <strong>{note.title || tr("Sans titre")}</strong>
            <p>{tr(note.connection?.issue ?? "")}</p>
            {provider && note.connection?.issue === 'Versions Web et distante différentes.' &&
              <button className="chip" disabled={syncing} onClick={() => compare(note)}>{tr("Comparer les versions")}</button>}
          </div>)}
        </section>}

        <section className="setting-card">
          <h2>{tr("Stockage local")}</h2>
          <p>{tr("Les notes sont conservées dans ce navigateur et restent accessibles hors ligne après le premier chargement.")}</p>
          <div className="setting-actions">
            <button className="soft-button" disabled={!ready || importing} onClick={() => importInput.current?.click()}><FileText size={17} />{tr("Importer des fichiers")}</button>
            <button className="soft-button secondary" disabled={!ready || importing} onClick={() => folderInput.current?.click()}><FolderOpen size={18} />{tr("Importer un dossier Plume")}</button>
          </div>
          {install && <div className="setting-actions"><button className="chip" onClick={async () => {
            await install.prompt()
            await install.userChoice
            setInstall(null)
          }}>{tr("Installer Plume")}</button></div>}
        </section>
        <section className="setting-card">
          <h2>{tr("Sauvegarde et restauration")}</h2>
          <div className="setting-actions">
            <button className="soft-button" disabled={!ready || importing || syncing} onClick={() =>
              void exportBackup(notes).catch(error => setMessage(error instanceof Error ? tr(error.message) : tr("Export impossible.")))}>
              <Download size={18} />{tr("Exporter une sauvegarde ZIP")}</button>
            <button className="soft-button secondary" disabled={!ready || importing || syncing}
              onClick={() => backupInput.current?.click()}><FolderOpen size={18} />{tr("Restaurer une sauvegarde ZIP")}</button>
          </div>
        </section>
        <section className="setting-card">
          <h2>{tr("Synchronisation")}</h2>
          <label className="sort-field">{tr("Synchronisation automatique")}<select value={autoSync} onChange={event => setAutoSync(Number(event.target.value))}>
              <option value={0}>{tr("Manuelle")}</option><option value={5}>{tr("Toutes les 5 minutes")}</option>
              <option value={15}>{tr("Toutes les 15 minutes")}</option><option value={30}>{tr("Toutes les 30 minutes")}</option>
            </select>
          </label>
        </section>
        <section className="setting-card">
          <h2>{tr("Apparence")}</h2>
          <label className="sort-field">{tr('Langue')}
            <select value={locale} onChange={event => {
              const next = event.target.value === 'en' ? 'en' : 'fr'
              saveLanguage(next)
              setLocale(next)
            }}>
              <option value="fr">Français</option><option value="en">English</option>
            </select>
          </label>
          <label className="sort-field"><input type="checkbox" checked={pinnedFirst}
            onChange={event => setPinnedFirst(event.target.checked)} />{tr("Notes épinglées en premier")}</label>
          <label className="sort-field">{tr("Taille du texte par défaut")}<select value={defaultSize} onChange={event => setDefaultSize(Number(event.target.value))}>
              {[14, 16, 18, 20, 24].map(size => <option key={size}>{size}</option>)}
            </select>
          </label>
          <label className="sort-field">{tr("Tri des notes")}<select value={sort} onChange={event => setSort(event.target.value as keyof typeof sortLabels)}>
            {Object.entries(sortLabels).map(([key, label]) => <option key={key} value={key}>{tr(label)}</option>)}
          </select></label>
          <div className="chips">
            {([['paper', tr("Papier chaud")], ['dark', tr("Encre nocturne")], ['system', tr("Système")]] as const).map(([value, name]) =>
              <button key={value} className={`chip ${theme === value ? 'selected' : ''}`} aria-pressed={theme === value} onClick={() => setTheme(value)}>{tr(name)}</button>)}
          </div>
        </section>
        <section className="setting-card">
          <h2>{tr("Corbeille")}</h2>
          <button className="chip" onClick={() => setPage('trash')}><Trash2 size={16} />{tr("Voir les notes supprimées (")}{trashed.length})</button>
        </section>
      </div>}

      {page === 'trash' && <section className="settings-content" aria-label={tr("Notes supprimées")}>
        {!trashed.length && <p className="subtle">{tr("La corbeille est vide.")}</p>}
        {trashed.map(note => <div className="setting-card trash-row" key={note.id}>
          <div><h2>{note.title || tr("Sans titre")}</h2><p>{stripImageLines(note.content).slice(0, 100)}</p></div>
          <button className="chip" onClick={() => patch(note.id, { deleted: false })}>{tr("Restaurer")}</button>
        </div>)}
      </section>}
    </main>}
    {comparison && <div className="comparison-backdrop">
      <section className="setting-card comparison" role="dialog" aria-modal="true" aria-label={tr("Comparer les versions")}>
        <h2>{comparison.note.title || tr("Sans titre")}</h2>
        <div className="comparison-columns">
          <div><h3>{tr("Version Web")}</h3><pre>{comparison.note.content}</pre></div>
          <div><h3>{tr("Fichier distant")}</h3><pre>{comparison.text}</pre></div>
        </div>
        <div className="setting-actions">
          <button className="soft-button" disabled={syncing} onClick={() => syncNow({ ...comparison.version, choice: 'local' })}>{tr("Garder la version Web")}</button>
          <button className="soft-button secondary" disabled={syncing} onClick={() => syncNow({ ...comparison.version, choice: 'remote' })}>{tr("Garder le fichier distant")}</button>
          <button className="chip" disabled={syncing} onClick={() => setComparison(null)}>{tr("Fermer")}</button>
        </div>
      </section>
    </div>}
    {storageError && <p className="snackbar error" role="alert">{storageError}</p>}
    {message && !storageError && <p className="snackbar" role="status">{message}</p>}
  </>
}

function NoteCard({ note, compact, onOpen, onPin }: { note: Note; compact: boolean; onOpen: () => void; onPin: () => void }) {
  return <article className="note-card" style={noteStyle(note)}>
    <div className="card-top">
      <span className="format-badge">{note.type === 'MARKDOWN' ? 'MD' : 'TXT'}</span>
      <IconButton label={note.pinned ? tr("Désépingler la note") : tr("Épingler la note")} active={note.pinned} onClick={onPin}>
        <Pin size={17} fill={note.pinned ? 'currentColor' : 'none'} />
      </IconButton>
    </div>
    <button className="note-open" onClick={onOpen} aria-label={`${local("Ouvrir", "Open")} ${note.title || tr("Sans titre")}`}>
      <h2>{note.title || tr("Sans titre")}</h2>
      {!compact && note.content && <p className="excerpt">{stripImageLines(note.content).trim()}</p>}
      {!compact && note.tags.length > 0 && <div className="card-tags">{note.tags.slice(0, 3).map(value => <span key={value}>#{value}</span>)}</div>}
      <time dateTime={new Date(note.updatedAt).toISOString()}>{time(note.updatedAt)}</time>
    </button>
  </article>
}

function Editor({ note, onBack, onChange, onTrash, onCopyToStorage, onError, onDuplicate }: { note: Note; onBack: () => void; onChange: (changes: Partial<Note>) => void; onTrash: () => void; onCopyToStorage?: () => void; onError: (message: string) => void; onDuplicate: () => void }) {
  const [imageUrls, setImageUrls] = useState<Record<string, string>>({})
  useEffect(() => {
    const urls = Object.fromEntries((note.images ?? []).flatMap(image =>
      image.blob ? [[image.filename, URL.createObjectURL(image.blob)]] : []))
    setImageUrls(urls)
    return () => Object.values(urls).forEach(url => URL.revokeObjectURL(url))
  }, [note.images])
  const [preview, setPreview] = useState(false)
  const [panel, setPanel] = useState<'colors' | 'menu' | null>(null)
  const exportDialog = useRef<HTMLDialogElement>(null)
  const imagePicker = useRef<HTMLInputElement>(null)
  const [tagDraft, setTagDraft] = useState<string | null>(null)
  const rich = useRef<HTMLDivElement>(null)
  const markdown = useRef<HTMLTextAreaElement>(null)
  const markdownParts = useRef(new Map<number, HTMLTextAreaElement>())
  const pendingCaret = useRef<number | null>(null)
  const imagePosition = useRef<{ rich: Range | null; offset: number } | undefined>(undefined)
  const [openImage, setOpenImage] = useState<{ id: string }>()
  const [linkDraft, setLinkDraft] = useState<string | null>(null)
  const [linkLabel, setLinkLabel] = useState('')
  const selection = useRef<Range | null>(null)
  const markdownSelection = useRef<[number, number] | null>(null)
  type Revision = Pick<Note, 'title' | 'content' | 'html' | 'type' | 'paperSize' | 'images'>
  const revision = (item: Note): Revision => ({ title: item.title, content: item.content,
    html: item.html, type: item.type, paperSize: item.paperSize, images: item.images })
  const currentRevision = useRef(revision(note))
  const history = useRef<{ undo: Revision[]; redo: Revision[] }>({ undo: [], redo: [] })
  function update(changes: Partial<Revision>) {
    const next = { ...currentRevision.current, ...changes }
    if (Object.entries(next).every(([key, value]) => Object.is(value, currentRevision.current[key as keyof Revision]))) return
    const saved = history.current
    saved.undo.push(currentRevision.current)
    if (saved.undo.length > 50) saved.undo.shift()
    saved.redo = []
    currentRevision.current = next
    onChange(changes)
  }
  function restore(direction: 'undo' | 'redo') {
    const saved = history.current
    const next = saved[direction].pop()
    if (!next) return
    saved[direction === 'undo' ? 'redo' : 'undo'].push(currentRevision.current)
    currentRevision.current = next
    onChange(next)
    if (next.type === 'SIMPLE' && rich.current) {
      rich.current.innerHTML = next.html ?? escapeHtml(next.content)
      hydrateRichImages(rich.current, imageUrls, widths)
    }
  }
  const viewing = preview || note.readOnly
  const widths = Object.fromEntries((note.images ?? []).map(image => [image.filename,
    Math.max(30, Math.min(100, Number(image.displayWidthPercent) || 92))]))
  const editing = note.type === 'SIMPLE' && !viewing
  useEffect(() => {
    if (editing && rich.current) rich.current.innerHTML = note.html ?? escapeHtml(note.content)
    // Only initialise when mounting a fresh editable surface to preserve the cursor on input.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [editing])
  useEffect(() => {
    if (rich.current) hydrateRichImages(rich.current, imageUrls, widths)
  }, [editing, imageUrls, note.images])
  const richPreviewRef = useRef<HTMLDivElement>(null)
  useEffect(() => {
    if (richPreviewRef.current) hydrateRichImages(richPreviewRef.current, imageUrls, widths)
  }, [viewing, imageUrls, note.images, note.html, note.content])
  const segments = imageSegments(note.content, new Set((note.images ?? []).map(image => image.filename)))
  const placedFiles = new Set(segments.flatMap(segment => segment.filename ? [segment.filename] : []))
  useEffect(() => {
    if (pendingCaret.current === null) return
    const target = [...segments].reverse().find(segment => !segment.filename && segment.offset <= pendingCaret.current!)
    const field = target && markdownParts.current.get(target.offset)
    if (!field || !target) return
    const local = pendingCaret.current - target.offset
    field.focus()
    field.setSelectionRange(local, local)
    pendingCaret.current = null
  })
  function markdownRange(): [number, number] {
    const field = markdown.current
    const offset = Number(field?.dataset.offset ?? 0)
    return field ? [offset + field.selectionStart, offset + field.selectionEnd] : [note.content.length, note.content.length]
  }
  function captureImagePosition() {
    const selected = window.getSelection()
    const range = selected?.rangeCount ? selected.getRangeAt(0) : null
    imagePosition.current = { rich: range && rich.current?.contains(range.commonAncestorContainer) ? range.cloneRange() : null,
      offset: markdownRange()[0] }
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
    const surface = rich.current
    if (!surface) return
    const range = position?.rich ?? document.createRange()
    if (!position?.rich || !surface.contains(range.commonAncestorContainer)) {
      range.selectNodeContents(surface)
      range.collapse(false)
    }
    range.collapse(true)
    const fragment = document.createDocumentFragment()
    fragment.append(document.createElement('br'))
    for (const image of added) fragment.append(richImageMarker(image.filename), document.createElement('br'))
    const last = fragment.lastChild!
    range.insertNode(fragment)
    range.setStartAfter(last)
    range.collapse(true)
    surface.focus()
    const selection = window.getSelection()
    selection?.removeAllRanges()
    selection?.addRange(range)
    recordRichText(images)
  }

  function recordRichText(images?: NoteImage[]) {
    const surface = rich.current
    if (!surface) return
    const html = sanitize(plainRichHtml(surface))
    const hasFormatting = /<(?!\/?(?:div|br)(?:\s|>|\/))[a-z]/i.test(html)
    update({ content: surface.innerText, html: hasFormatting ? html : null, ...(images ? { images } : {}) })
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
    rich.current?.focus()
    document.execCommand(command, false, value)
    recordRichText()
  }
  function openLink() {
    const current = window.getSelection()
    const candidate = current?.rangeCount ? current.getRangeAt(0) : null
    selection.current = candidate && rich.current?.contains(candidate.commonAncestorContainer) ? candidate.cloneRange() : null
    markdownSelection.current = markdownRange()
    setLinkLabel(editing ? selection.current?.toString() ?? '' :
      note.content.slice(...markdownSelection.current))
    setLinkDraft('')
  }
  function insertLink() {
    let url: URL
    try { url = new URL(linkDraft ?? '') } catch { return }
    if (url.protocol !== 'https:' && url.protocol !== 'http:') return
    const label = linkLabel.trim() || url.href
    if (editing) {
      const surface = rich.current
      surface?.focus()
      const current = window.getSelection()
      if (selection.current && surface?.contains(selection.current.commonAncestorContainer)) {
        current?.removeAllRanges()
        current?.addRange(selection.current)
      } else if (surface && current) {
        const range = document.createRange()
        range.selectNodeContents(surface)
        range.collapse(false)
        current.removeAllRanges()
        current.addRange(range)
      }
      format('insertHTML', `<a href="${escapeHtml(url.href)}">${escapeHtml(label)}</a>`)
    } else {
      insertMarkdown(() => `[${label.replace(/[\\[\]]/g, '\\$&')}](<${url.href}>)`, markdownSelection.current)
    }
    setLinkDraft(null)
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
    if (type === 'MARKDOWN') update({ type, content: noteMarkdown(note), html: null })
    else {
      const html = markdownHtml(note.content.replace(/^!\[[^\]\n]*\]\(\.?plume-assets\/([\w.-]+)\)$/gm,
        (marker, name: string) => note.images?.some(image => image.filename === name) ? richImageMarker(name).outerHTML : marker))
      update({ type, content: htmlToText(html), html })
    }
  }
  function deleteImage(image: NoteImage) {
    const images = note.images?.filter(item => item.filename !== image.filename)
    if (note.type === 'SIMPLE' && rich.current) {
      for (const marker of rich.current.querySelectorAll<HTMLElement>('[data-plume-image]')) {
        if (marker.dataset.plumeImage === image.filename) marker.remove()
      }
      recordRichText(images)
      return
    }
    const content = note.content.split('\n').filter(line => {
      const target = line.trim().match(/^!\[[^\]]*\]\(\.?plume-assets\/([^\s)]+)\)$/)?.[1]
      return target !== image.filename
    }).join('\n')
    update({ images, content })
  }
  function addTag() {
    const tag = tagDraft?.trim().replace(/^#/, '').trim()
    if (tag && !note.tags.includes(tag)) onChange({ tags: [...note.tags, tag] })
    setTagDraft(null)
  }
  return <main className="editor" style={noteStyle(note)} onKeyDown={event => {
    if (note.readOnly || !(event.metaKey || event.ctrlKey) || (event.key.toLowerCase() !== 'z' && event.key.toLowerCase() !== 'y')) return
    if (!(event.target instanceof HTMLTextAreaElement) && event.target !== rich.current && !(event.target instanceof HTMLInputElement && event.target.className === 'note-title')) return
    event.preventDefault()
    restore(event.shiftKey || event.key.toLowerCase() === 'y' ? 'redo' : 'undo')
  }}>
    <header className="topbar editor-bar">
      <IconButton label={tr("Retour aux notes")} onClick={onBack}><ArrowLeft /></IconButton>
      <div className="type-toggle" aria-label={tr("Type de note")}>
        <button className={`chip ${note.type === 'SIMPLE' ? 'selected' : ''}`} disabled={note.readOnly} onClick={() => setType('SIMPLE')} aria-pressed={note.type === 'SIMPLE'}>Simple</button>
        <button className={`chip ${note.type === 'MARKDOWN' ? 'selected' : ''}`} disabled={note.readOnly} onClick={() => setType('MARKDOWN')} aria-pressed={note.type === 'MARKDOWN'}>MD</button>
      </div>
      <div className="toolbar">
        {!note.readOnly && <IconButton label={preview ? tr("Modifier") : tr("Aperçu")} active={preview} onClick={() => setPreview(!preview)}>{preview ? <NotebookPen /> : <Eye />}</IconButton>}
        <div className="menu-anchor">
          <IconButton label={tr("Couleur de la note")} active={panel === 'colors'} onClick={() => setPanel(panel === 'colors' ? null : 'colors')}><Palette /></IconButton>
          {panel === 'colors' && <div className="dropdown swatches" aria-label="Couleurs">{(Object.keys(colors) as NoteColor[]).map(color =>
            <button key={color} aria-label={tr(colors[color][0])} title={tr(colors[color][0])} onClick={() => { onChange({ color }); setPanel(null) }} style={{ background: colors[color][1], color: colors[color][3] }}>
              {color === note.color && <Check size={19} />}
            </button>
          )}</div>}
        </div>
        <div className="menu-anchor">
          <IconButton label={tr("Options de la note")} onClick={() => setPanel(panel === 'menu' ? null : 'menu')}><EllipsisVertical /></IconButton>
          {panel === 'menu' && <div className="dropdown">
            <button onClick={() => { onChange({ pinned: !note.pinned }); setPanel(null) }}><Pin size={17} />{note.pinned ? tr("Désépingler") : tr("Épingler")}</button>
            <button onClick={() => { onChange({ readOnly: !note.readOnly }); setPanel(null) }}>{note.readOnly ? tr("Autoriser la modification") : tr("Protéger la note en lecture seule")}</button>
            <button onClick={onDuplicate}><FileText size={17} />{tr("Dupliquer la note")}</button>
            <button onClick={() => { exportDialog.current?.showModal(); setPanel(null) }}><Download size={18} />{tr("Exporter")}</button>
            {onCopyToStorage && <button onClick={() => { onCopyToStorage(); setPanel(null) }}><FolderOpen size={18} />{tr("Copier vers le dossier synchronisé")}</button>}
            <button className="danger" onClick={onTrash}><Trash2 size={18} />{tr("Supprimer la note")}</button>
          </div>}
        </div>
      </div>
    </header>
    <div className="editor-sheet" style={{ '--text-size': `${note.paperSize ?? 16}px` } as CSSProperties}>
      <input className="note-title" aria-label={tr("Titre")} placeholder={tr("Titre")} value={note.title} readOnly={note.readOnly} onChange={event => update({ title: event.target.value })} />
      <div className="chips editor-tags">
        {note.tags.map(tag => <button key={tag} className="chip" aria-label={`${local("Retirer le tag", "Remove tag")} ${tag}`} disabled={note.readOnly} onClick={() => onChange({ tags: note.tags.filter(value => value !== tag) })}>#{tag}<X size={13} /></button>)}
        {!note.readOnly && (tagDraft === null ? <button className="chip" onClick={() => setTagDraft('')}><Plus size={14} />{tr("Tag")}</button> :
          <form onSubmit={event => { event.preventDefault(); addTag() }}>
            <input autoFocus aria-label={tr("Nouveau tag")} value={tagDraft} onChange={event => setTagDraft(event.target.value)} onBlur={addTag} />
          </form>)}
      </div>
      {viewing ? <div ref={note.type === 'SIMPLE' ? richPreviewRef : undefined} className="note-body markdown-preview" aria-label={tr("Aperçu de la note")} onClick={event => {
        if (openInlineImage(event.target)) return
        if (note.readOnly || note.type !== 'MARKDOWN' || !(event.target instanceof HTMLInputElement) || event.target.dataset.task === undefined) return
        update({ content: changeMarkdownTask(note.content, Number(event.target.dataset.task), event.target.checked) })
      }} dangerouslySetInnerHTML={{ __html:
        note.type === 'MARKDOWN' ? previewMarkdown(note.content, imageUrls, note.readOnly, widths) : sanitize(note.html ?? escapeHtml(note.content).replaceAll('\n', '<br>'))
      }} /> : note.type === 'MARKDOWN' ?
        <div className={segments.length > 1 ? 'markdown-parts' : undefined}>
          {segments.map((segment, index) => {
            if (segment.filename) {
              const image = note.images?.find(item => item.filename === segment.filename)
              return <button key={index} className="inline-media-button" style={{ width: `${widths[segment.filename]}%` }} aria-label={tr("Agrandir l’image")}
                onClick={() => image && setOpenImage({ id: image.id })}>
                {imageUrls[segment.filename] ? <img className="inline-note-image" src={imageUrls[segment.filename]} alt="" /> : tr("Image indisponible")}
              </button>
            }
            return <textarea key={index} ref={element => {
              if (element) markdownParts.current.set(segment.offset, element)
              else markdownParts.current.delete(segment.offset)
            }} data-offset={segment.offset} rows={Math.max(1, segment.text.split('\n').length)}
              onFocus={event => { markdown.current = event.currentTarget }}
              className={segments.length === 1 ? 'note-body markdown-editor' : 'markdown-segment'}
              aria-label={index === 0 ? tr("Contenu Markdown") : tr("Suite du contenu Markdown")} placeholder={tr("Écrivez votre note…")}
              value={segment.text} onChange={event => update({ content: note.content.slice(0, segment.offset) +
                event.target.value + (segments[index + 1]?.filename && event.target.value && !event.target.value.endsWith('\n') ? '\n' : '') +
                note.content.slice(segment.offset + segment.text.length) })} />
          })}
        </div> :
        <div ref={rich} className="note-body rich-editor" role="textbox" aria-label={tr("Contenu de la note")} aria-multiline="true"
          contentEditable suppressContentEditableWarning onClick={event => {
            if (openInlineImage(event.target)) return
            if (!(event.target instanceof HTMLInputElement) || event.target.type !== 'checkbox') return
            event.target.toggleAttribute('checked', event.target.checked)
            recordRichText()
          }} data-placeholder={tr("Écrivez votre note…")} onInput={() => recordRichText()}
          onPaste={event => {
            event.preventDefault()
            document.execCommand('insertText', false, event.clipboardData.getData('text/plain'))
            recordRichText()
          }} />}
      {(!note.readOnly || !!note.images?.length) && <NoteImages images={note.images ?? []} onError={onError}
        pickerRef={imagePicker} inlineFiles={placedFiles} onBeforePick={captureImagePosition} openRequest={openImage}
        onResize={viewing ? undefined : (image, width) => update({ images: (currentRevision.current.images ?? []).map(item =>
          item.filename === image.filename ? { ...item, displayWidthPercent: width } : item) })}
        onAdd={viewing ? undefined : added => placeImages(added, [...(currentRevision.current.images ?? []), ...added])}
        onDelete={viewing ? undefined : deleteImage}
        onInsert={viewing ? undefined : image => {
          captureImagePosition()
          placeImages([image], currentRevision.current.images ?? [])
        }} />}
    </div>
    {!viewing && <div className="format-toolbar" aria-label={tr("Mise en forme")}>
      <button aria-label={tr("Annuler la modification")} title={tr("Annuler")} disabled={!history.current.undo.length} onClick={() => restore('undo')}><Undo2 size={19} /></button>
      <button aria-label={tr("Rétablir la modification")} title={tr("Rétablir")} disabled={!history.current.redo.length} onClick={() => restore('redo')}><Redo2 size={19} /></button>
      {([
        [tr("Gras"), 'bold', Bold, '**', '**'], [tr("Italique"), 'italic', Italic, '*', '*'],
        [tr("Souligné"), 'underline', Underline, '<u>', '</u>'],
        [tr("Barré"), 'strikeThrough', Strikethrough, '~~', '~~'],
        [tr("Titre de section"), 'formatBlock', Heading, '## ', ''],
        [tr("Liste à puces"), 'insertUnorderedList', ListChecks, '- ', ''],
        [tr("Liste numérotée"), 'insertOrderedList', ListOrdered, '1. ', ''],
        ['Citation', 'formatBlock', Quote, '> ', ''],
      ] as const).map(([label, command, Icon, pre, post]) => <button key={label} aria-label={label} title={label}
        onMouseDown={event => event.preventDefault()} onClick={() => editing
          ? format(command, command === 'formatBlock' ? (pre === '## ' ? 'h2' : 'blockquote') : undefined)
          : post ? insertMarkdown(value => pre + (value || 'texte') + post) : formatLines((line, index) => (pre === '1. ' ? `${index + 1}. ` : pre) + line)}><Icon size={19} /></button>)}
      <label className="format-size"><Type size={18} />
        <select aria-label={tr("Taille du texte")} value={note.paperSize ?? 16} onChange={event => update({ paperSize: Number(event.target.value) })}>
          {[14, 16, 18, 20, 24].map(size => <option key={size} value={size}>{size}</option>)}
        </select>
      </label>
      <button aria-label={tr("Indenter")} title={tr("Indenter")} onMouseDown={event => event.preventDefault()} onClick={() => editing
        ? format('indent') : formatLines(line => '  ' + line)}><IndentIncrease size={19} /></button>
      <button aria-label={tr("Désindenter")} title={tr("Désindenter")} onMouseDown={event => event.preventDefault()} onClick={() => editing
        ? format('outdent') : formatLines(line => line.replace(/^ {1,4}/, ''))}><IndentDecrease size={19} /></button>
      <button aria-label="Checklist" title="Checklist" onMouseDown={event => event.preventDefault()} onClick={() => editing
        ? format('insertHTML', '<div><input type="checkbox" contenteditable="false"> Tâche</div>')
        : formatLines(line => '- [ ] ' + (line || tr("Tâche")))}><Check size={19} /></button>
      <button aria-label={local("Image au curseur", "Image at cursor")} title={local("Image au curseur", "Image at cursor")}
        onMouseDown={event => event.preventDefault()} onClick={() => { captureImagePosition(); imagePicker.current?.click() }}><ImageIcon size={19} /></button>
      <button aria-label={tr("Insérer un lien")} title={tr("Insérer un lien")} onMouseDown={event => event.preventDefault()} onClick={openLink}><Link size={19} /></button>
      {!editing && <button aria-label={tr("Bloc de code")} title={tr("Bloc de code")}
        onMouseDown={event => event.preventDefault()} onClick={() => insertMarkdown(value => '\n```\n' + value + '\n```\n')}><Code size={19} /></button>}
      {editing && <label className="format-color" title={tr("Couleur du texte")}><Palette size={18} />
        <input aria-label={tr("Couleur du texte")} type="color" defaultValue="#c14e22" onPointerDown={() => {
          const current = window.getSelection()
          selection.current = current?.rangeCount ? current.getRangeAt(0).cloneRange() : null
        }} onChange={event => {
          const range = selection.current
          if (range && rich.current?.contains(range.commonAncestorContainer)) {
            rich.current.focus()
            const current = window.getSelection()
            current?.removeAllRanges()
            current?.addRange(range)
          }
          format('foreColor', event.target.value)
        }} />
      </label>}
      {editing ? <button aria-label={tr("Effacer le formatage")} title={tr("Effacer le formatage")} onMouseDown={event => event.preventDefault()}
        onClick={() => format('removeFormat')}><Eraser size={19} /></button> : <>
        <button aria-label={tr("Code en ligne")} title={tr("Code en ligne")} onMouseDown={event => event.preventDefault()}
          onClick={() => insertMarkdown(value => '`' + (value || 'code') + '`')}><Code size={16} /></button>
        <button aria-label="Tableau" title="Tableau" onMouseDown={event => event.preventDefault()}
          onClick={() => insertMarkdown(() => '\n| Colonne 1 | Colonne 2 |\n| --- | --- |\n|  |  |\n')}><Table2 size={19} /></button>
      </>}
      <button aria-label={tr("Séparateur")} title={tr("Séparateur")} onMouseDown={event => event.preventDefault()} onClick={() =>
        editing ? format('insertHorizontalRule') : insertMarkdown(() => '\n---\n')}><Minus size={19} /></button>
      <button aria-label={tr("Insérer la date et l’heure")} title={tr("Insérer la date et l’heure")} onMouseDown={event => event.preventDefault()} onClick={() => {
        const value = new Intl.DateTimeFormat(language(), { dateStyle: 'medium', timeStyle: 'short' }).format(new Date())
        if (editing) format('insertText', value)
        else insertMarkdown(() => value)
      }}><Clock3 size={19} /></button>
      <button aria-label={tr("Surligner")} title={tr("Surligner")} onMouseDown={event => event.preventDefault()}
        onClick={() => editing ? format('hiliteColor', '#fff176')
          : insertMarkdown(value => '<mark>' + (value || 'texte') + '</mark>')}><Highlighter size={19} /></button>
    </div>}
    <dialog ref={exportDialog} className="setting-card templates-dialog" aria-label={tr("Exporter la note")}>
      <h2>{tr("Exporter la note")}</h2>
      <div className="template-list">
        {([['md', 'Markdown (.md)'], ['html', tr("Page HTML (.html)")], ['pdf', tr("PDF · Imprimer ou enregistrer")],
          ['txt', tr("Texte brut (.txt)")], ['zip', tr("Archive ZIP avec les images")]] as [ExportFormat, string][]).map(([format, label]) =>
          <button key={format} className="chip" onClick={() => {
            exportDialog.current?.close()
            void exportNote(note, format, document.documentElement.lang).catch(error =>
              onError(error instanceof Error ? tr(error.message) : tr("Export impossible.")))
          }}>{label}</button>)}
        <button className="chip" onClick={() => exportDialog.current?.close()}>{tr("Fermer")}</button>
      </div>
    </dialog>
    {linkDraft !== null && <div className="comparison-backdrop">
      <form className="setting-card storage-fields comparison" onSubmit={event => { event.preventDefault(); insertLink() }}>
        <h2>{tr("Insérer un lien")}</h2>
        <label>{tr("Texte du lien")}<input value={linkLabel} onChange={event => setLinkLabel(event.target.value)} /></label>
        <label>{tr("Adresse du lien")}<input autoFocus type="url" required pattern="https?://.+" value={linkDraft} onChange={event => setLinkDraft(event.target.value)} /></label>
        <div className="setting-actions">
          <button className="soft-button">{tr("Insérer")}</button>
          <button className="chip" type="button" onClick={() => setLinkDraft(null)}>{tr("Annuler")}</button>
        </div>
      </form>
    </div>}
  </main>
}
