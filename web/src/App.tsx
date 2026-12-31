import { useLinkedNoteGrids } from './LinkedNoteGrids'
import { useEffect, useRef, useState, type CSSProperties, type ReactNode } from 'react'
import {
  Archive, ArchiveRestore, ArrowLeft, ArrowUpDown, Bell, Check, CheckCircle2, EllipsisVertical,
  FileText, FolderOpen, Grid2X2, List, ListChecks, ListFilter, Lock, Mic, NotebookPen, PanelLeft, PenTool, Pin,
  Plus, RefreshCw, Search, Settings, Trash2, X,
} from 'lucide-react'
import { EditorView } from './EditorView'
import { ArchivesView, SettingsView, TrashView } from './SettingsView'
import { TemplatesModal } from './TemplatesModal'
import { TasksView } from './TasksView'
import { VaultModal } from './VaultModal'
import { importBackup } from './backup'
import { documentHasMeaningfulContent, documentToPlainText, markdownToDocument, normalizeDocument, runsPlainText } from './blockDocument'
import { assetFolder } from './images'
import { language, local, tr, type Language } from './locale'
import {
  addTaskToDocument, deleteTaskFromDocument, extractNoteReminders, extractTargetNotes, extractTasks,
  formatLocalDateTimeShort, moveTaskBetweenDocuments, renameTaskInDocument, toggleTaskWithRecurrence,
  updateTaskMetaInDocument,
} from './tasks'
import {
  cleanMarkdownExcerpt, clearDirectory, colors, downloadNote, getDirectory, loadNotes, newNote,
  normalizeSearchText, noteMarkdown, readFiles, rememberDirectory,
  removeNotes, saveNote, saveNotes, type Note, type NoteColor, type NoteType,
} from './notes'
import {
  colorDisplayName, loadColorLabels, loadConflictStrategy, loadSyncLogs, noteSort, noteStats,
  preference, saveColorLabels, saveSyncLogs, sortLabels, type DefaultNoteMode, type EditorFontChoice,
  type Layout, type LineSpacingChoice, type SortKey, type SyncLogEntry, type Theme, type VaultAutoLock,
} from './prefs'
import {
  directoryProvider, ensureDirectoryWriteAccess, folderAccessError, folderPicker, openComputerFolder,
  type Directory, type StorageProvider,
} from './providers'
import { previewStorageConflict, syncStorage, type ConflictChoice, type ConflictStrategy } from './sync'
import type { NoteTemplate } from './templates'
import { changeVaultPassword, decryptWithPassword, encryptWithPassword, isVaultConfigured } from './vault'

type Page = 'notes' | 'tasks' | 'settings' | 'trash' | 'archives'
type InstallPrompt = Event & { prompt(): Promise<void>; userChoice: Promise<{ outcome: string }> }

const layoutLabels: Record<Layout, string> = { grid: 'Grille', list: 'Liste', compact: 'Condensée', tabs: 'Onglets verticaux' }
const time = (date: number) => new Intl.DateTimeFormat(language(), { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' }).format(date)

function IconButton({ label, children, onClick, active = false }: { label: string; children: ReactNode; onClick: () => void; active?: boolean }) {
  return <button type="button" className={`icon-button ${active ? 'active' : ''}`} aria-label={label} title={label} onClick={onClick}>{children}</button>
}

function noteStyle(note: Note): CSSProperties {
  const [, paper, dark, accent] = colors[note.color]
  return { '--note-paper': paper, '--note-dark': dark, '--note-accent': accent } as CSSProperties
}

export function App() {
  const [locale, setLocale] = useState<Language>(language)
  useEffect(() => { document.documentElement.lang = locale }, [locale])

  const [notes, setNotes] = useState<Note[]>([])
  const notesRef = useRef(notes)
  const [ready, setReady] = useState(false)
  const [opened, setOpened] = useState<string | null>(null)
  const [openedChecklist, setOpenedChecklist] = useState(false)
  const [openedDrawing, setOpenedDrawing] = useState(false)
  const [openedVoice, setOpenedVoice] = useState(false)
  const [pendingSectionSlug, setPendingSectionSlug] = useState<string | undefined>(undefined)
  const [page, setPage] = useState<Page>('notes')
  const [query, setQuery] = useState('')
  const [colorFilter, setColorFilter] = useState<NoteColor | ''>('')
  const [tag, setTag] = useState('')
  const [includeArchives, setIncludeArchives] = useState(false)
  const [lastDeletedId, setLastDeletedId] = useState<string | null>(null)
  const [lastDeletedTask, setLastDeletedTask] = useState<{ noteId: string; prevDoc: NonNullable<Note['document']>; label: string } | null>(null)
  const [failedNoteId, setFailedNoteId] = useState<string | null>(null)
  const searchInputRef = useRef<HTMLInputElement>(null)

  const [layout, setLayout] = useState(() => preference<Layout>('plume-layout', ['grid', 'list', 'compact', 'tabs'], 'grid'))
  const [theme, setTheme] = useState(() => preference<Theme>('plume-theme', ['paper', 'dark', 'system'], 'paper'))
  const [sort, setSort] = useState(() => preference<SortKey>('plume-sort', Object.keys(sortLabels) as SortKey[], 'updated'))
  const [pinnedFirst, setPinnedFirst] = useState(() => localStorage.getItem('plume-pinned-first') !== 'false')
  const [defaultMode, setDefaultMode] = useState(() => preference<DefaultNoteMode>('plume-default-mode', ['ask', 'SIMPLE', 'MARKDOWN', 'CHECKLIST'], 'ask'))
  const [defaultSize, setDefaultSize] = useState(() => Number(localStorage.getItem('plume-default-size')) || 16)
  const [editorFont, setEditorFont] = useState(() => preference<EditorFontChoice>('plume-editor-font', ['DEFAULT', 'SANS', 'SERIF', 'MONO'], 'DEFAULT'))
  const [lineSpacing, setLineSpacing] = useState(() => preference<LineSpacingChoice>('plume-line-spacing', ['COMPACT', 'COMFORTABLE', 'SPACIOUS'], 'COMFORTABLE'))
  const [previewLines, setPreviewLines] = useState(() => Number(localStorage.getItem('plume-preview-lines')) || 4)
  const [showWordCount, setShowWordCount] = useState(() => localStorage.getItem('plume-show-word-count') !== 'false')
  const [smartPaste, setSmartPaste] = useState(() => localStorage.getItem('plume-smart-paste') !== 'false')
  const [smartAutoColor, setSmartAutoColor] = useState(() => localStorage.getItem('plume-smart-auto-color') !== 'false')
  const [drawingEnabled, setDrawingEnabled] = useState(() => localStorage.getItem('plume-feature-drawing') !== 'false')
  const [voiceEnabled, setVoiceEnabled] = useState(() => localStorage.getItem('plume-feature-voice') !== 'false')
  const [tasksEnabled, setTasksEnabled] = useState(() => localStorage.getItem('plume-feature-tasks') !== 'false')
  const [colorLabels, setColorLabels] = useState<Partial<Record<NoteColor, string>>>(loadColorLabels)

  const [autoSync, setAutoSync] = useState(() => Number(localStorage.getItem('plume-sync-minutes')) || 0)
  const [syncOnLaunch, setSyncOnLaunch] = useState(() => localStorage.getItem('plume-sync-on-launch') !== 'false')
  const [conflictStrategy, setConflictStrategy] = useState<ConflictStrategy>(loadConflictStrategy)
  const [syncLogs, setSyncLogs] = useState<SyncLogEntry[]>(loadSyncLogs)

  const [vaultAutoLock, setVaultAutoLock] = useState(() => preference<VaultAutoLock>('plume-vault-autolock', ['IMMEDIATE', 'ONE_MINUTE', 'MANUAL'], 'IMMEDIATE'))
  const [vaultSearchCode, setVaultSearchCode] = useState(() => localStorage.getItem('plume-vault-code') ?? '#vault')
  const [vaultOpen, setVaultOpen] = useState(false)
  const [vaultPassword, setVaultPassword] = useState<string | null>(null)
  const [changePwOpen, setChangePwOpen] = useState(false)
  const [pwOld, setPwOld] = useState('')
  const [pwNew, setPwNew] = useState('')
  const [pwError, setPwError] = useState('')

  const [templatesOpen, setTemplatesOpen] = useState(false)
  const [templatePrefill, setTemplatePrefill] = useState<Pick<Note, 'title' | 'content' | 'color' | 'tags' | 'type'> | null>(null)
  const [sortDialogOpen, setSortDialogOpen] = useState(false)

  const [savedFolder, setSavedFolder] = useState<{ id: string; handle: FileSystemDirectoryHandle }>()
  const [menu, setMenu] = useState<'new' | 'layout' | 'files' | null>(null)
  const [message, setMessage] = useState('')
  const [storageError, setStorageError] = useState('')
  const [install, setInstall] = useState<InstallPrompt | null>(null)
  const [importing, setImporting] = useState(false)
  const [provider, setProvider] = useState<StorageProvider | null>(null)
  const providerRef = useRef<StorageProvider | null>(null)
  providerRef.current = provider
  const [storageKey, setStorageKey] = useState(() => localStorage.getItem('plume-active-storage') ?? '')
  const [syncing, setSyncing] = useState(false)
  const [lastSync, setLastSync] = useState<number | null>(() => {
    const raw = localStorage.getItem('plume-last-sync')
    return raw ? Number(raw) : null
  })
  const syncLock = useRef(false)
  const folderFlushTimer = useRef<number | null>(null)
  const dirtyFolderSync = useRef(false)
  const [comparison, setComparison] = useState<{ note: Note; text: string; version: Omit<ConflictChoice, 'choice'> } | null>(null)

  const importInput = useRef<HTMLInputElement>(null)
  const folderInput = useRef<HTMLInputElement>(null)
  const backupInput = useRef<HTMLInputElement>(null)

  function pushSyncLog(providerLabel: string, logMessage: string, isError = false) {
    const entry: SyncLogEntry = { id: crypto.randomUUID(), at: Date.now(), provider: providerLabel, message: logMessage, isError }
    setSyncLogs(prev => {
      const next = [entry, ...prev].slice(0, 30)
      saveSyncLogs(next)
      return next
    })
  }

  useEffect(() => {
    let active = true
    Promise.all([
      loadNotes(),
      getDirectory().catch(() => undefined),
    ]).then(async ([loaded, dirEntry]) => {
      if (!active) return
      notesRef.current = loaded
      setNotes(loaded)
      setSavedFolder(dirEntry)
      setReady(true)

      if (dirEntry) {
        const handle = dirEntry.handle as Directory
        const perm = await handle.queryPermission?.({ mode: 'readwrite' }).catch(() => 'prompt')
        if (perm === 'granted' && active) {
          const folderKey = `folder:${dirEntry.id}`
          const restored = directoryProvider(handle, folderKey)
          setProvider(restored)
          if (!localStorage.getItem('plume-active-storage')) {
            setStorageKey(folderKey)
          }
          if (localStorage.getItem('plume-sync-on-launch') !== 'false') {
            try {
              syncLock.current = true
              setSyncing(true)
              const result = await syncStorage(restored, loaded, undefined, loadConflictStrategy())
              await saveNotes(result.notes)
              const changedIds = new Set(result.notes.map(note => note.id))
              const merged = [...notesRef.current.filter(note => !changedIds.has(note.id)), ...result.notes]
              notesRef.current = merged
              setNotes(merged)
              const now = Date.now()
              setLastSync(now)
              localStorage.setItem('plume-last-sync', String(now))
            } catch (error) {
              pushSyncLog(restored.label, error instanceof Error ? error.message : tr('Synchronisation impossible.'), true)
            } finally {
              syncLock.current = false
              setSyncing(false)
            }
          }
        }
      }
    }).catch(() => setStorageError(tr('Le stockage local est indisponible dans ce navigateur.')))
    return () => { active = false }
  }, [])

  useEffect(() => {
    document.documentElement.dataset.theme = theme
    localStorage.setItem('plume-theme', theme)
  }, [theme])
  useEffect(() => { localStorage.setItem('plume-layout', layout) }, [layout])
  useEffect(() => { localStorage.setItem('plume-sort', sort) }, [sort])
  useEffect(() => { localStorage.setItem('plume-pinned-first', String(pinnedFirst)) }, [pinnedFirst])
  useEffect(() => { localStorage.setItem('plume-default-mode', defaultMode) }, [defaultMode])
  useEffect(() => { localStorage.setItem('plume-default-size', String(defaultSize)) }, [defaultSize])
  useEffect(() => { localStorage.setItem('plume-editor-font', editorFont) }, [editorFont])
  useEffect(() => { localStorage.setItem('plume-line-spacing', lineSpacing) }, [lineSpacing])
  useEffect(() => { localStorage.setItem('plume-preview-lines', String(previewLines)) }, [previewLines])
  useEffect(() => { localStorage.setItem('plume-show-word-count', String(showWordCount)) }, [showWordCount])
  useEffect(() => { localStorage.setItem('plume-smart-paste', String(smartPaste)) }, [smartPaste])
  useEffect(() => { localStorage.setItem('plume-smart-auto-color', String(smartAutoColor)) }, [smartAutoColor])
  useEffect(() => { localStorage.setItem('plume-feature-drawing', String(drawingEnabled)) }, [drawingEnabled])
  useEffect(() => { localStorage.setItem('plume-feature-voice', String(voiceEnabled)) }, [voiceEnabled])
  useEffect(() => {
    localStorage.setItem('plume-feature-tasks', String(tasksEnabled))
    if (!tasksEnabled && page === 'tasks') setPage('notes')
  }, [tasksEnabled, page])
  useEffect(() => { localStorage.setItem('plume-sync-on-launch', String(syncOnLaunch)) }, [syncOnLaunch])
  useEffect(() => { localStorage.setItem('plume-conflict-strategy', conflictStrategy) }, [conflictStrategy])
  useEffect(() => { localStorage.setItem('plume-vault-autolock', vaultAutoLock) }, [vaultAutoLock])
  useEffect(() => { localStorage.setItem('plume-vault-code', vaultSearchCode) }, [vaultSearchCode])
  useEffect(() => { localStorage.setItem('plume-active-storage', storageKey) }, [storageKey])

  useEffect(() => {
    localStorage.setItem('plume-sync-minutes', String(autoSync))
    if (!autoSync || !provider) return
    const timer = window.setInterval(() => {
      if (!opened && !syncLock.current && !importing && !document.hidden) syncNow()
    }, autoSync * 60_000)
    return () => window.clearInterval(timer)
  }, [autoSync, provider, opened, importing])

  useEffect(() => {
    if (!vaultPassword || vaultAutoLock !== 'ONE_MINUTE' || vaultOpen) return
    const openedVaultNote = notes.find(n => n.id === opened)?.vaulted
    if (openedVaultNote) return
    const timer = window.setTimeout(() => setVaultPassword(null), 60_000)
    return () => window.clearTimeout(timer)
  }, [vaultPassword, vaultAutoLock, vaultOpen, opened, notes])

  useEffect(() => {
    const listener = (event: Event) => { event.preventDefault(); setInstall(event as InstallPrompt) }
    window.addEventListener('beforeinstallprompt', listener)
    return () => window.removeEventListener('beforeinstallprompt', listener)
  }, [])

  useEffect(() => {
    if (!message) return
    const hasUndo = Boolean(lastDeletedId || lastDeletedTask)
    const timeout = window.setTimeout(() => {
      setMessage('')
      setLastDeletedId(null)
      setLastDeletedTask(null)
    }, hasUndo ? 8000 : 4500)
    return () => window.clearTimeout(timeout)
  }, [message, lastDeletedId, lastDeletedTask])

  useEffect(() => {
    const onGlobalKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        if (menu) setMenu(null)
        else if (sortDialogOpen) setSortDialogOpen(false)
        else if (comparison) setComparison(null)
        return
      }
      if ((event.ctrlKey || event.metaKey) && !event.shiftKey && event.key.toLowerCase() === 'k' && !opened) {
        event.preventDefault()
        if (page !== 'notes') setPage('notes')
        window.setTimeout(() => searchInputRef.current?.focus(), 0)
      }
    }
    window.addEventListener('keydown', onGlobalKey)
    return () => window.removeEventListener('keydown', onGlobalKey)
  }, [menu, sortDialogOpen, comparison, opened, page])

  // Browser Back button navigation inside Plume
  const prevNavRef = useRef<string>('')
  useEffect(() => {
    const key = opened ? `note:${opened}` : `page:${page}`
    if (!prevNavRef.current) {
      prevNavRef.current = key
      window.history.replaceState({ plumeKey: key, page, opened }, '')
      return
    }
    if (prevNavRef.current !== key) {
      prevNavRef.current = key
      window.history.pushState({ plumeKey: key, page, opened }, '')
    }
  }, [page, opened])

  useEffect(() => {
    const onPopState = (event: PopStateEvent) => {
      const state = event.state as { page?: Page; opened?: string | null } | null
      if (!state) return
      prevNavRef.current = state.opened ? `note:${state.opened}` : `page:${state.page ?? 'notes'}`
      if (state.opened) {
        setOpened(state.opened)
      } else {
        setOpened(null)
        setOpenedChecklist(false)
        setOpenedDrawing(false)
        setOpenedVoice(false)
        setPage(state.page ?? 'notes')
      }
    }
    window.addEventListener('popstate', onPopState)
    return () => window.removeEventListener('popstate', onPopState)
  }, [])

  // Local reminder notification poller (Web Notification API when permitted)
  useEffect(() => {
    if (!ready) return
    const checkReminders = () => {
      const now = Date.now()
      for (const note of notesRef.current) {
        if (note.deleted || note.archived || note.vaulted) continue
        if (typeof note.reminderAt === 'number' && note.reminderAt <= now && note.reminderNotifiedAt !== note.reminderAt) {
          patch(note.id, { reminderNotifiedAt: note.reminderAt })
          const title = note.title.trim() || tr('Sans titre')
          if (typeof Notification !== 'undefined' && Notification.permission === 'granted') {
            const notif = new Notification(`Plume — ${title}`, {
              body: tr('Rappel de note'),
              tag: `plume-note-${note.id}`,
            })
            notif.onclick = () => {
              window.focus()
              setOpenedChecklist(false)
              setOpened(note.id)
            }
          } else {
            setMessage(`🔔 ${title} — ${formatLocalDateTimeShort(note.reminderAt, now)}`)
          }
        }
      }
    }
    const timer = window.setInterval(checkReminders, 30_000)
    return () => window.clearInterval(timer)
  }, [ready])

  async function synchronize(storage: StorageProvider, resolution?: ConflictChoice, quiet = false) {
    if (syncLock.current || importing || !ready) {
      if (quiet) { dirtyFolderSync.current = true; return }
      throw new Error(tr('Une opération est déjà en cours.'))
    }
    syncLock.current = true
    dirtyFolderSync.current = false
    setSyncing(true)
    try {
      const result = await syncStorage(storage, notesRef.current, resolution, conflictStrategy)
      await saveNotes(result.notes)
      const changed = new Set(result.notes.map(note => note.id))
      const next = [...notesRef.current.filter(note => !changed.has(note.id)), ...result.notes]
      notesRef.current = next
      setNotes(next)
      const now = Date.now()
      setLastSync(now)
      localStorage.setItem('plume-last-sync', String(now))
      const summary = `${result.received} ${local('reçue(s)', 'received', 'recibida(s)')} · ${result.sent} ${local('envoyée(s)', 'sent', 'enviada(s)')}${result.issues ? ` · ${result.issues} ${local('à vérifier', 'to review', 'por revisar')}` : ''}.`
      if (!quiet || result.issues > 0) setMessage(summary)
      if (!quiet || result.sent > 0 || result.received > 0 || result.issues > 0) {
        pushSyncLog(storage.label, summary, result.issues > 0)
      }
    } catch (error) {
      const errMsg = error instanceof Error ? tr(error.message) : tr('Synchronisation impossible.')
      pushSyncLog(storage.label, errMsg, true)
      if (!quiet) throw error
      setMessage(errMsg)
    } finally {
      syncLock.current = false
      setSyncing(false)
      if (dirtyFolderSync.current && providerRef.current?.key.startsWith('folder:')) {
        dirtyFolderSync.current = false
        scheduleFolderSync(600)
      }
    }
  }

  function scheduleFolderSync(delay = 1100) {
    if (folderFlushTimer.current) window.clearTimeout(folderFlushTimer.current)
    const activeProvider = providerRef.current
    if (!activeProvider?.key.startsWith('folder:')) return
    folderFlushTimer.current = window.setTimeout(() => {
      folderFlushTimer.current = null
      if (providerRef.current?.key.startsWith('folder:')) {
        void synchronize(providerRef.current, undefined, true)
      }
    }, delay)
  }

  function flushFolderSyncNow() {
    if (folderFlushTimer.current) {
      window.clearTimeout(folderFlushTimer.current)
      folderFlushTimer.current = null
    }
    if (providerRef.current?.key.startsWith('folder:')) {
      void synchronize(providerRef.current, undefined, true)
    }
  }

  function apply(note: Note) {
    const next = [...notesRef.current.filter(item => item.id !== note.id), note]
    notesRef.current = next
    setNotes(next)
    void saveNote(note)
      .then(() => {
        if (failedNoteId === note.id) {
          setFailedNoteId(null)
          setStorageError('')
        }
      })
      .catch(err => {
        const detail = err instanceof Error ? err.message : String(err)
        setFailedNoteId(note.id)
        setStorageError(`${tr('L’enregistrement local a échoué. Un brouillon de secours a été conservé.')} (${detail})`)
      })
    if (providerRef.current?.key.startsWith('folder:') && note.connection?.storage === providerRef.current.key) {
      scheduleFolderSync(1100)
    }
  }

  function patch(id: string, changes: Partial<Note>) {
    const note = notesRef.current.find(item => item.id === id)
    if (note) apply({ ...note, ...changes, updatedAt: Date.now() })
  }

  async function connect(storage: StorageProvider) {
    await synchronize(storage)
    setProvider(storage)
    setStorageKey(storage.key)
  }

  async function chooseComputerFolder(reopen: boolean) {
    try {
      const handle = reopen && savedFolder ? savedFolder.handle as Directory : await openComputerFolder()
      await ensureDirectoryWriteAccess(handle)
      const id = savedFolder && await handle.isSameEntry(savedFolder.handle).catch(() => false) ? savedFolder.id : crypto.randomUUID()
      await connect(directoryProvider(handle, `folder:${id}`))
      const saved = { id, handle }
      setSavedFolder(saved)
      await rememberDirectory(id, handle)
      setPage('notes')
    } catch (error) {
      if (error instanceof DOMException && error.name === 'NotFoundError') {
        await clearDirectory().catch(() => undefined)
        setSavedFolder(undefined)
        setMessage(tr('Ce dossier n’existe plus ou a été déplacé. Sélectionne-le à nouveau.'))
      } else if (!(error instanceof DOMException && error.name === 'AbortError')) {
        setMessage(error instanceof Error ? tr(error.message) : tr('Impossible d’ouvrir le dossier.'))
      }
    }
  }

  function syncNow(resolution?: ConflictChoice) {
    if (!provider) return
    void synchronize(provider, resolution).then(() => setComparison(null)).catch(error => {
      setMessage(error instanceof Error ? tr(error.message) : tr('Synchronisation impossible.'))
    })
  }

  function compare(note: Note) {
    if (!provider || syncing) return
    void previewStorageConflict(provider, note).then(result => setComparison({ note, ...result }))
      .catch(error => setMessage(error instanceof Error ? tr(error.message) : tr('Comparaison impossible.')))
  }

  function create(
    type: NoteType = 'MARKDOWN',
    template?: NoteTemplate,
    asChecklist = false,
    initialMedia?: 'drawing' | 'voice',
  ) {
    if (!ready || syncing || importing) return
    const resolvedType = template?.type ?? type
    const note = newNote(resolvedType)
    if (defaultSize !== 16) note.paperSize = defaultSize
    if (editorFont !== 'DEFAULT') note.fontStyle = editorFont
    if (asChecklist && !template) {
      const md = '- [ ] '
      const doc = markdownToDocument(md, null, [])
      note.document = doc
      note.schemaVersion = doc.schemaVersion
      note.content = documentToPlainText(doc)
    }
    if (template) {
      const now = new Date()
      const fill = (text: string) => text
        .replaceAll('{{date}}', now.toLocaleDateString(language()))
        .replaceAll('{{time}}', now.toLocaleTimeString(language(), { hour: '2-digit', minute: '2-digit' }))
      const md = fill(template.content)
      const doc = markdownToDocument(md, null, [])
      Object.assign(note, {
        title: fill(template.title),
        content: documentToPlainText(doc),
        document: doc,
        schemaVersion: doc.schemaVersion,
        tags: template.tags,
        color: template.color,
      })
    }
    if (storageKey) note.connection = { storage: storageKey }
    apply(note)
    setMenu(null)
    setOpenedChecklist(asChecklist)
    setOpenedDrawing(initialMedia === 'drawing')
    setOpenedVoice(initialMedia === 'voice')
    setOpened(note.id)
  }

  function handleFabClick() {
    if (defaultMode === 'SIMPLE' || defaultMode === 'MARKDOWN') create('MARKDOWN')
    else if (defaultMode === 'CHECKLIST' && tasksEnabled) create('MARKDOWN', undefined, true)
    else setMenu(menu === 'new' ? null : 'new')
  }

  function copyLocalNotesToFolder() {
    if (!provider) return
    const localNotes = notesRef.current.filter(n => !n.deleted && !n.vaulted && !n.connection)
    if (!localNotes.length) return
    const copies = localNotes.map(n => ({
      ...n,
      id: crypto.randomUUID(),
      connection: { storage: provider.key },
      source: undefined,
      importedHash: undefined,
      updatedAt: Date.now(),
    }))
    const next = [...notesRef.current, ...copies]
    notesRef.current = next
    setNotes(next)
    void saveNotes(copies).then(() => syncNow())
    setMessage(`${copies.length} ${local('note(s) copiée(s) vers le dossier', 'note(s) copied to folder', 'nota(s) copiada(s) a la carpeta')}.`)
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
      setMessage(result.created.length ? `${result.created.length} ${local('note(s) importée(s)', 'notes imported', 'nota(s) importada(s)')}${result.conflicts ? ` · ${result.conflicts} ${local('version(s) conservée(s) séparément', 'versions kept separately', 'versión(es) conservada(s) por separado')}` : ''}.` : tr('Aucune nouvelle note dans la sélection.'))
    } catch (error) {
      setMessage(error instanceof Error ? tr(error.message) : tr('Import impossible.'))
    } finally { setImporting(false) }
  }

  async function openVaultNote(note: Note) {
    if (note.encryptedPayload && vaultPassword) {
      try {
        const plain = await decryptWithPassword(note.encryptedPayload, vaultPassword)
        const data = JSON.parse(plain) as Partial<Note>
        patch(note.id, {
          title: data.title ?? note.title,
          content: data.content ?? note.content,
          html: data.html ?? note.html,
          document: data.document ?? note.document,
          schemaVersion: data.schemaVersion ?? note.schemaVersion,
        })
      } catch {
        // Keep plaintext fields if unencrypted
      }
    }
    setVaultOpen(false)
    setOpenedChecklist(false)
    setOpened(note.id)
  }

  async function toggleVaultNote(note: Note) {
    if (!isVaultConfigured()) {
      setVaultOpen(true)
      return
    }
    if (!vaultPassword) {
      setVaultOpen(true)
      return
    }
    if (note.vaulted) {
      let title = note.title
      let content = note.content
      let html = note.html
      let doc = note.document
      let schemaVersion = note.schemaVersion
      if (note.encryptedPayload) {
        try {
          const data = JSON.parse(await decryptWithPassword(note.encryptedPayload, vaultPassword)) as Partial<Note>
          title = data.title ?? title
          content = data.content ?? content
          html = data.html ?? html
          doc = data.document ?? doc
          schemaVersion = data.schemaVersion ?? schemaVersion
        } catch {
          // ignore
        }
      }
      patch(note.id, { vaulted: false, encryptedPayload: undefined, title, content, html, document: doc, schemaVersion })
      setMessage(tr('Note restaurée hors du coffre.'))
    } else {
      const payload = await encryptWithPassword(
        JSON.stringify({ title: note.title, content: note.content, html: note.html, document: note.document, schemaVersion: note.schemaVersion }),
        vaultPassword,
      )
      patch(note.id, { vaulted: true, encryptedPayload: payload })
      setOpened(null)
      setMessage(tr('Note déplacée dans le coffre-fort.'))
    }
  }

  async function deleteForever(target: Note) {
    if (provider && target.connection?.storage === provider.key) {
      if (target.connection.filename && provider.deleteFile) {
        await provider.deleteFile({ id: target.connection.remoteId ?? target.connection.filename, name: target.connection.filename }).catch(() => undefined)
      }
      if (target.images?.length && provider.deleteAsset) {
        const remaining = notesRef.current.filter(n => n.id !== target.id && !n.deleted && (n.connection?.storage ?? '') === provider.key)
        const stillUsed = new Set(remaining.flatMap(n => (n.images ?? []).map(img => img.filename)))
        for (const img of target.images) {
          if (!stillUsed.has(img.filename)) {
            await provider.deleteAsset(img.filename).catch(() => undefined)
          }
        }
      }
    }
    await removeNotes([target.id])
    const next = notesRef.current.filter(n => n.id !== target.id)
    notesRef.current = next
    setNotes(next)
    if (providerRef.current?.key.startsWith('folder:') && target.connection?.storage === providerRef.current.key) {
      scheduleFolderSync(300)
    }
  }

  async function emptyTrash() {
    for (const item of trashed) {
      await deleteForever(item)
    }
  }

  function closeEditor() {
    const closingNote = notesRef.current.find(n => n.id === opened)
    setOpened(null)
    setOpenedChecklist(false)
    setOpenedDrawing(false)
    setOpenedVoice(false)
    setPendingSectionSlug(undefined)
    if (closingNote && !closingNote.vaulted && !closingNote.archived && !closingNote.connection?.filename) {
      const hasTitle = Boolean(closingNote.title.trim())
      const hasImages = Boolean(closingNote.images?.length)
      const hasContent = closingNote.document
        ? documentHasMeaningfulContent(closingNote.document)
        : Boolean(closingNote.content.trim())
      if (!hasTitle && !hasImages && !hasContent) {
        void removeNotes([closingNote.id]).catch(() => undefined)
        const next = notesRef.current.filter(n => n.id !== closingNote.id)
        notesRef.current = next
        setNotes(next)
        return
      }
    }
    flushFolderSyncNow()
    if (closingNote?.vaulted && vaultAutoLock === 'IMMEDIATE') {
      setVaultPassword(null)
    }
  }

  const active = notes.find(note => note.id === opened && !note.deleted)
  const workspace = notes.filter(note => (note.connection?.storage ?? '') === storageKey)
  const live = workspace.filter(note => !note.deleted && !note.vaulted && !note.archived)
  const tasksList = tasksEnabled ? extractTasks(workspace) : []
  const noteRemindersList = tasksEnabled ? extractNoteReminders(workspace) : []
  const taskTargetNotes = tasksEnabled ? extractTargetNotes(workspace) : []
  const archivedNotes = workspace.filter(note => !note.deleted && !note.vaulted && note.archived).sort((a, b) => b.updatedAt - a.updatedAt)
  const vaultedNotes = notes.filter(note => !note.deleted && note.vaulted)
  const issues = live.filter(note => note.connection?.issue)
  const trashed = workspace.filter(note => note.deleted).sort((a, b) => b.updatedAt - a.updatedAt)
  const localUnlinkedCount = notes.filter(n => !n.deleted && !n.vaulted && !n.connection).length
  const tagCounts = new Map<string, number>()
  for (const n of live) {
    for (const t of n.tags) tagCounts.set(t, (tagCounts.get(t) ?? 0) + 1)
  }
  const tags = [...tagCounts.keys()].sort((a, b) => a.localeCompare(b))
  const words = normalizeSearchText(query.trim())
  const searchablePool = words && includeArchives ? [...live, ...archivedNotes] : live
  const shown = searchablePool
    .filter(note =>
      (!colorFilter || note.color === colorFilter) &&
      (!tag || note.tags.includes(tag)) &&
      (!words || normalizeSearchText([note.title, noteMarkdown(note), ...note.tags].join(' ')).includes(words)),
    )
    .sort((a, b) => (pinnedFirst ? Number(b.pinned) - Number(a.pinned) : 0) || noteSort[sort](a, b))

  const pinnedShown = pinnedFirst ? shown.filter(n => n.pinned) : []
  const regularShown = pinnedFirst ? shown.filter(n => !n.pinned) : shown
  const hasFilters = Boolean(colorFilter) || Boolean(tag) || Boolean(words)

  const linkedNotes = useLinkedNoteGrids(query, setMessage)

  return <>
    <TemplatesModal
      open={templatesOpen}
      prefill={templatePrefill}
      onClose={() => { setTemplatesOpen(false); setTemplatePrefill(null) }}
      onUseTemplate={template => create(template.type ?? 'MARKDOWN', template)}
      onSaved={setMessage}
    />

    <VaultModal
      open={vaultOpen}
      unlockedPassword={vaultPassword}
      vaultNotes={vaultedNotes}
      onUnlock={pw => setVaultPassword(pw)}
      onLock={() => setVaultPassword(null)}
      onOpenNote={note => void openVaultNote(note)}
      onUnvaultNote={note => void toggleVaultNote(note)}
      onClose={() => {
        setVaultOpen(false)
        if (vaultAutoLock === 'IMMEDIATE') setVaultPassword(null)
      }}
    />

    {changePwOpen && (
      <div className="comparison-backdrop" onClick={() => setChangePwOpen(false)}>
        <form
          className="setting-card storage-fields comparison"
          onClick={event => event.stopPropagation()}
          onSubmit={async event => {
            event.preventDefault()
            setPwError('')
            if (pwNew.length < 6) { setPwError(tr('Utilise au moins 6 caractères.')); return }
            const ok = await changeVaultPassword(pwOld, pwNew)
            if (!ok) { setPwError(tr('Mot de passe incorrect.')); return }
            setVaultPassword(pwNew)
            setPwOld('')
            setPwNew('')
            setChangePwOpen(false)
            setMessage(tr('Enregistrer'))
          }}
        >
          <h2>{tr('Changer le mot de passe maître')}</h2>
          <label>{tr('Mot de passe actuel')}<input type="password" required value={pwOld} onChange={e => setPwOld(e.target.value)} /></label>
          <label>{tr('Nouveau mot de passe')}<input type="password" minLength={6} required value={pwNew} onChange={e => setPwNew(e.target.value)} /></label>
          {pwError && <p className="storage-error">{pwError}</p>}
          <div className="setting-actions">
            <button type="submit" className="soft-button">{tr('Enregistrer')}</button>
            <button type="button" className="chip" onClick={() => setChangePwOpen(false)}>{tr('Annuler')}</button>
          </div>
        </form>
      </div>
    )}

    {sortDialogOpen && (
      <div className="comparison-backdrop" onClick={() => setSortDialogOpen(false)}>
        <section className="setting-card comparison sort-dialog" role="dialog" aria-modal="true" aria-label={tr('Tri des notes')} onClick={e => e.stopPropagation()}>
          <div className="modal-header">
            <h2>{tr('Tri des notes')}</h2>
            <button type="button" className="icon-button" aria-label={tr('Fermer')} onClick={() => setSortDialogOpen(false)}><X size={18} /></button>
          </div>
          <div className="template-list">
            {(Object.entries(sortLabels) as [SortKey, string][]).map(([key, label]) => (
              <button
                key={key}
                type="button"
                className={`chip ${sort === key ? 'selected' : ''}`}
                onClick={() => { setSort(key); setSortDialogOpen(false) }}
              >
                {tr(label)}
              </button>
            ))}
          </div>
        </section>
      </div>
    )}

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

    {linkedNotes.note ? (
      <EditorView key={linkedNotes.note.id} note={linkedNotes.note} colorLabels={colorLabels}
        editorFont={editorFont} lineSpacing={lineSpacing} smartPaste={false} smartAutoColor={false}
        external={linkedNotes.stickyEditor ? 'sticky' : 'markdown'} sourceStatus={linkedNotes.editorStatus}
        savesCopy={linkedNotes.savesCopy}
        sourcePreviewHtml={linkedNotes.previewHtml}
        onBack={linkedNotes.closeEditor} onChange={linkedNotes.updateEditor}
        onFlushSave={linkedNotes.saveEditor} onError={setMessage} />
    ) : active ? (
      <div className={layout === 'tabs' ? 'workspace-tabs' : undefined}>
        {layout === 'tabs' && (
          <nav aria-label={tr('Onglets de notes')} className="tabs-nav">
            <h2>Plume</h2>
            {shown.map(note => (
              <button
                key={note.id}
                aria-current={active.id === note.id ? 'page' : undefined}
                onClick={() => { setPendingSectionSlug(undefined); setOpened(note.id); setOpenedChecklist(false) }}
              >
                {note.title || tr('Sans titre')}
              </button>
            ))}
          </nav>
        )}
        <EditorView
          key={active.id}
          note={active}
          colorLabels={colorLabels}
          editorFont={editorFont}
          lineSpacing={lineSpacing}
          smartPaste={smartPaste}
          smartAutoColor={smartAutoColor}
          drawingEnabled={drawingEnabled}
          voiceEnabled={voiceEnabled}
          tasksEnabled={tasksEnabled}
          startInChecklist={openedChecklist}
          startInDrawing={openedDrawing}
          startInVoice={openedVoice}
          initialSectionSlug={pendingSectionSlug}
          onBack={closeEditor}
          onError={setMessage}
          onChange={changes => patch(active.id, changes)}
          onDuplicate={() => {
            if (syncLock.current) return
            const base = newNote(active.type)
            apply({
              ...active,
              id: base.id,
              title: `${active.title || tr('Sans titre')} ${local('(copie)', '(copy)', '(copia)')}`,
              createdAt: base.createdAt,
              updatedAt: base.updatedAt,
              readOnly: false,
              source: undefined,
              importedHash: undefined,
              connection: active.connection && { storage: active.connection.storage },
            })
            setOpened(base.id)
          }}
          onSaveAsTemplate={note => {
            setTemplatePrefill({ title: note.title, content: noteMarkdown(note), color: note.color, tags: note.tags, type: note.type })
            setTemplatesOpen(true)
          }}
          onToggleVault={note => void toggleVaultNote(note)}
          onCopyToStorage={!active.connection && provider ? () => {
            apply({
              ...active,
              id: crypto.randomUUID(),
              connection: { storage: provider.key },
              source: undefined,
              importedHash: undefined,
              updatedAt: Date.now(),
            })
            setMessage(tr('Copie prête à envoyer au prochain passage. La note locale est conservée.'))
          } : undefined}
          onFlushSave={() => {
            if (providerRef.current?.key.startsWith('folder:')) flushFolderSyncNow()
            setMessage(tr('Enregistré'))
          }}
          onTrash={() => {
            const deletedId = active.id
            patch(deletedId, { deleted: true })
            setOpened(null)
            setOpenedChecklist(false)
            flushFolderSyncNow()
            setLastDeletedId(deletedId)
            setMessage(active.connection && provider
              ? tr('Note placée dans la corbeille et retirée du dossier synchronisé.')
              : tr('Note placée dans la corbeille.'))
          }}
          onToggleArchive={!active.vaulted ? () => {
            const nextArchived = !active.archived
            patch(active.id, { archived: nextArchived, ...(nextArchived ? { pinned: false } : {}) })
            setOpened(null)
            setOpenedChecklist(false)
            flushFolderSyncNow()
            setMessage(nextArchived ? tr('Note archivée.') : tr('Note désarchivée.'))
          } : undefined}
          linkableNotes={workspace.filter(n => !n.deleted && !n.vaulted)}
          onOpenNoteById={(targetId, sectionSlug) => {
            const target = notesRef.current.find(n => n.id === targetId && !n.deleted)
            if (target) {
              setOpenedChecklist(false)
              setPendingSectionSlug(sectionSlug)
              setOpened(target.id)
              return true
            }
            return false
          }}
        />
      </div>
    ) : (
      <main className={`shell${tasksEnabled && (page === 'notes' || page === 'tasks') ? ' has-bottom-nav' : ''}`}>
        <header className="topbar">
          {page !== 'notes' && page !== 'tasks' && <IconButton label={tr('Retour')} onClick={() => setPage(page === 'trash' || page === 'archives' ? 'settings' : 'notes')}><ArrowLeft /></IconButton>}
          <h1
            className="brand-title"
            title={page === 'notes' ? tr('Coffre-fort privé') : undefined}
            onDoubleClick={() => { if (page === 'notes') setVaultOpen(true) }}
          >
            {page === 'notes' ? (
              <span className="brand-inline">
                Plume
                {provider && <CheckCircle2 size={16} className="sync-connected-dot" aria-label={provider.label} />}
              </span>
            ) : page === 'tasks' ? tr('Tâches') : page === 'settings' ? tr('Paramètres') : page === 'archives' ? tr('Archives') : tr('Corbeille')}
          </h1>
          {page === 'notes' && (
            <div className="toolbar">
              {storageKey && (
                <IconButton label={tr('Synchroniser les notes')} active={syncing} onClick={() => provider && !syncing ? syncNow() : setPage('settings')}>
                  <RefreshCw className={syncing ? 'spin' : undefined} />
                </IconButton>
              )}
              <div className="menu-anchor">
                <IconButton label={tr('Ouvrir des fichiers')} active={menu === 'files'} onClick={() => setMenu(menu === 'files' ? null : 'files')}>
                  <FolderOpen />
                </IconButton>
                {menu === 'files' && (
                  <div className="dropdown">
                    <button onClick={() => { setMenu(null); importInput.current?.click() }}><FileText size={16} />{tr('Importer des fichiers')}</button>
                    <button onClick={() => { setMenu(null); folderInput.current?.click() }}><FolderOpen size={16} />{tr('Importer un dossier Plume')}</button>
                    <button onClick={() => { setMenu(null); setVaultOpen(true) }}><Lock size={16} />{tr('Coffre-fort privé')}</button>
                    <hr className="menu-divider" />
                    <button onClick={() => { setMenu(null); setPage('archives') }}><Archive size={16} />{tr('Archives')} ({archivedNotes.length})</button>
                    <button onClick={() => { setMenu(null); setPage('trash') }}><Trash2 size={16} />{tr('Corbeille')} ({trashed.length})</button>
                  </div>
                )}
              </div>
              <IconButton label={tr('Tri des notes')} onClick={() => { setMenu(null); setSortDialogOpen(true) }}>
                <ArrowUpDown />
              </IconButton>
              <div className="menu-anchor">
                <IconButton label={tr('Mode d’affichage')} active={menu === 'layout'} onClick={() => setMenu(menu === 'layout' ? null : 'layout')}>
                  {layout === 'grid' ? <Grid2X2 /> : layout === 'list' ? <List /> : layout === 'tabs' ? <PanelLeft /> : <ListFilter />}
                </IconButton>
                {menu === 'layout' && (
                  <div className="dropdown">
                    {(Object.keys(layoutLabels) as Layout[]).map(mode => (
                      <button key={mode} onClick={() => { setLayout(mode); setMenu(null) }}>
                        {tr(layoutLabels[mode])}{layout === mode && <Check size={17} />}
                      </button>
                    ))}
                  </div>
                )}
              </div>
              <IconButton label={tr('Paramètres')} onClick={() => { setPage('settings'); setMenu(null) }}><Settings /></IconButton>
            </div>
          )}
        </header>

        {page === 'notes' && (
          <>
            <div className="home-content">
              {storageKey && (
                <div className="connection-bar">
                  <span>{provider?.label ?? tr('Copie hors ligne du stockage synchronisé')}</span>
                  {lastSync && provider && <span> · {time(lastSync)}</span>}
                  {!!issues.length && <button className="chip" onClick={() => setPage('settings')}>{issues.length} {local('à vérifier', 'to review', 'por revisar')}</button>}
                  {provider && localUnlinkedCount > 0 && (
                    <button className="chip" onClick={copyLocalNotesToFolder}>
                      {tr('Copier les notes locales vers le dossier')} ({localUnlinkedCount})
                    </button>
                  )}
                </div>
              )}

              {!provider && (
                <div className="folder-shortcut">
                  <button
                    className="soft-button secondary"
                    disabled={importing || syncing}
                    onClick={() => {
                      if (folderAccessError() || !ready) setPage('settings')
                      else void chooseComputerFolder(!!savedFolder)
                    }}
                  >
                    <FolderOpen size={18} />{savedFolder ? `${tr('Rouvrir')} ${savedFolder.handle.name}` : tr('Ouvrir un dossier sur l’ordinateur')}
                  </button>
                  {savedFolder && folderPicker && (
                    <button className="chip" disabled={importing || syncing} onClick={() => void chooseComputerFolder(false)}>
                      {tr('Changer de dossier')}
                    </button>
                  )}
                </div>
              )}

              <div className="search">
                <Search size={20} />
                <input
                  ref={searchInputRef}
                  type="search"
                  aria-label={tr('Rechercher des notes')}
                  placeholder={tr('Rechercher des notes… (Ctrl+K)')}
                  value={query}
                  onChange={event => {
                    const value = event.target.value
                    if (vaultSearchCode.trim() && value.trim() === vaultSearchCode.trim()) {
                      setQuery('')
                      setVaultOpen(true)
                      return
                    }
                    setQuery(value)
                  }}
                />
                {query && <IconButton label={tr('Effacer la recherche')} onClick={() => setQuery('')}><X size={18} /></IconButton>}
              </div>

              <div className="chips filter-row" aria-label={tr('Couleur')}>
                <div className="color-filter-dots" aria-label={tr('Couleur')}>
                  {(['SAGE', 'TERRACOTTA', 'HONEY', 'SKY', 'LAVENDER', 'ROSE', 'SLATE'] as NoteColor[]).map(color => (
                    <button
                      key={color}
                      type="button"
                      className={`color-dot ${colorFilter === color ? 'selected' : ''}`}
                      style={{ background: colors[color][1], borderColor: colors[color][3] }}
                      title={colorDisplayName(color, colorLabels)}
                      aria-label={colorDisplayName(color, colorLabels)}
                      aria-pressed={colorFilter === color}
                      onClick={() => setColorFilter(colorFilter === color ? '' : color)}
                    />
                  ))}
                </div>
              </div>

              {tags.length > 0 && (
                <div className="chips" aria-label="Tags">
                  {tags.map(value => (
                    <button key={value} className={`chip ${tag === value ? 'selected' : ''}`} aria-pressed={tag === value} onClick={() => setTag(value === tag ? '' : value)}>
                      #{value} <span className="tag-count">{tagCounts.get(value) ?? 0}</span>
                    </button>
                  ))}
                </div>
              )}

              {words && archivedNotes.length > 0 && (
                <div className="chips">
                  <button
                    type="button"
                    className={`chip ${includeArchives ? 'selected' : ''}`}
                    aria-pressed={includeArchives}
                    onClick={() => setIncludeArchives(!includeArchives)}
                  >
                    <Archive size={14} />{tr('Inclure les archives')} ({archivedNotes.length})
                  </button>
                </div>
              )}

              {linkedNotes.grids}

              {shown.length > 0 ? (
                <>
                  {pinnedShown.length > 0 && (
                    <>
                      <h3 className="section-label"><Pin size={13} /> {tr('Épinglées')}</h3>
                      <section className={`cards ${layout}`} aria-label={tr('Épinglées')}>
                        {pinnedShown.map(note => (
                          <NoteCard
                            key={note.id}
                            note={note}
                            compact={layout === 'compact'}
                            previewLines={previewLines}
                            showWordCount={showWordCount}
                            colorLabels={colorLabels}
                            onOpen={() => { if (!syncing) { setOpenedChecklist(false); setOpened(note.id) } }}
                            onPin={() => { if (!syncing) patch(note.id, { pinned: !note.pinned }) }}
                            onArchive={() => {
                              if (syncing) return
                              const nextArchived = !note.archived
                              patch(note.id, { archived: nextArchived, ...(nextArchived ? { pinned: false } : {}) })
                              flushFolderSyncNow()
                              setMessage(nextArchived ? tr('Note archivée.') : tr('Note désarchivée.'))
                            }}
                            onTrash={() => {
                              if (syncing) return
                              patch(note.id, { deleted: true })
                              flushFolderSyncNow()
                              setLastDeletedId(note.id)
                              setMessage(tr('Note placée dans la corbeille.'))
                            }}
                          />
                        ))}
                      </section>
                    </>
                  )}
                  {regularShown.length > 0 && (
                    <>
                      {pinnedShown.length > 0 && <h3 className="section-label">Notes</h3>}
                      <section className={`cards ${layout}`} aria-label="Notes">
                        {regularShown.map(note => (
                          <NoteCard
                            key={note.id}
                            note={note}
                            compact={layout === 'compact'}
                            previewLines={previewLines}
                            showWordCount={showWordCount}
                            colorLabels={colorLabels}
                            onOpen={() => { if (!syncing) { setOpenedChecklist(false); setOpened(note.id) } }}
                            onPin={() => { if (!syncing) patch(note.id, { pinned: !note.pinned }) }}
                            onArchive={() => {
                              if (syncing) return
                              const nextArchived = !note.archived
                              patch(note.id, { archived: nextArchived, ...(nextArchived ? { pinned: false } : {}) })
                              flushFolderSyncNow()
                              setMessage(nextArchived ? tr('Note archivée.') : tr('Note désarchivée.'))
                            }}
                            onTrash={() => {
                              if (syncing) return
                              patch(note.id, { deleted: true })
                              flushFolderSyncNow()
                              setLastDeletedId(note.id)
                              setMessage(tr('Note placée dans la corbeille.'))
                            }}
                          />
                        ))}
                      </section>
                    </>
                  )}
                </>
              ) : ready && (live.length > 0 || !storageError) && (
                <div className="empty">
                  <div className="empty-icon"><FileText size={38} strokeWidth={1.6} /></div>
                  <h2>{live.length || hasFilters ? tr('Aucune note trouvée') : tr('Votre carnet est vierge')}</h2>
                  {hasFilters ? (
                    <div className="empty-actions">
                      <button
                        className="soft-button secondary"
                        onClick={() => { setColorFilter(''); setTag(''); setQuery('') }}
                      >
                        {tr('Réinitialiser les filtres')}
                      </button>
                    </div>
                  ) : (
                    <>
                      <p>{tr('Créez une note simple, un document Markdown ou une checklist.')}</p>
                      <div className="empty-actions">
                        <button className="soft-button" onClick={() => create('MARKDOWN')}><NotebookPen size={17} />{tr('Créer une note')}</button>
                        {tasksEnabled && <button className="soft-button secondary" onClick={() => create('MARKDOWN', undefined, true)}><ListChecks size={18} />Checklist</button>}
                        <button className="soft-button secondary" onClick={() => setTemplatesOpen(true)}><FileText size={17} />{tr('À partir d’un modèle')}</button>
                      </div>
                    </>
                  )}
                </div>
              )}
            </div>

            <div className="fab-area">
              {menu === 'new' && (
                <div className="fab-options">
                  <button className="soft-button secondary" onClick={() => { setMenu(null); setTemplatesOpen(true) }}><FileText size={18} />{tr('À partir d’un modèle')}</button>
                  {tasksEnabled && <button className="soft-button secondary" onClick={() => create('SIMPLE', undefined, true)}><ListChecks size={18} />Checklist</button>}
                  <button className="soft-button" onClick={() => create('SIMPLE')}><NotebookPen size={18} />{tr('Créer une note')}</button>
                </div>
              )}
              <button
                className="fab"
                aria-expanded={menu === 'new'}
                aria-label={menu === 'new' ? tr('Fermer le menu de création') : tr('Créer une note')}
                disabled={!ready}
                onClick={handleFabClick}
              >
                {menu === 'new' ? <X size={25} /> : <Plus size={27} />}
              </button>
            </div>
          </>
        )}

        {page === 'settings' && (
          <SettingsView
            provider={provider}
            storageKey={storageKey}
            syncing={syncing}
            importing={importing}
            ready={ready}
            lastSync={lastSync}
            notes={notes}
            issues={issues}
            trashedCount={trashed.length}
            archivedCount={archivedNotes.length}
            autoSync={autoSync}
            syncOnLaunch={syncOnLaunch}
            conflictStrategy={conflictStrategy}
            locale={locale}
            theme={theme}
            sort={sort}
            pinnedFirst={pinnedFirst}
            defaultMode={defaultMode}
            defaultSize={defaultSize}
            editorFont={editorFont}
            lineSpacing={lineSpacing}
            previewLines={previewLines}
            showWordCount={showWordCount}
            smartPaste={smartPaste}
            smartAutoColor={smartAutoColor}
            drawingEnabled={drawingEnabled}
            voiceEnabled={voiceEnabled}
            tasksEnabled={tasksEnabled}
            colorLabels={colorLabels}
            vaultAutoLock={vaultAutoLock}
            vaultSearchCode={vaultSearchCode}
            syncLogs={syncLogs}
            canInstall={Boolean(install)}
            linkedSources={linkedNotes.sources}
            importInput={importInput}
            folderInput={folderInput}
            backupInput={backupInput}
            onConnect={connect}
            onSync={() => syncNow()}
            onDisconnect={() => { setProvider(null); setStorageKey(''); setLastSync(null) }}
            onToggleWorkspace={() => { setStorageKey(storageKey ? '' : provider?.key ?? ''); setPage('notes') }}
            onCompare={compare}
            onInstall={() => void install?.prompt().then(() => install.userChoice).then(() => setInstall(null))}
            onSetAutoSync={setAutoSync}
            onSetSyncOnLaunch={setSyncOnLaunch}
            onSetConflictStrategy={setConflictStrategy}
            onSetLocale={setLocale}
            onSetTheme={setTheme}
            onSetSort={setSort}
            onSetPinnedFirst={setPinnedFirst}
            onSetDefaultMode={setDefaultMode}
            onSetDefaultSize={setDefaultSize}
            onSetEditorFont={setEditorFont}
            onSetLineSpacing={setLineSpacing}
            onSetPreviewLines={setPreviewLines}
            onSetShowWordCount={setShowWordCount}
            onSetSmartPaste={setSmartPaste}
            onSetSmartAutoColor={setSmartAutoColor}
            onSetDrawingEnabled={setDrawingEnabled}
            onSetVoiceEnabled={setVoiceEnabled}
            onSetTasksEnabled={setTasksEnabled}
            onSetColorLabel={(color, value) => {
              const next = { ...colorLabels, [color]: value }
              setColorLabels(next)
              saveColorLabels(next)
            }}
            onResetColorLabels={() => { setColorLabels({}); saveColorLabels({}) }}
            onOpenVault={() => setVaultOpen(true)}
            onSetVaultAutoLock={setVaultAutoLock}
            onChangeVaultPassword={() => {
              if (!isVaultConfigured()) setVaultOpen(true)
              else setChangePwOpen(true)
            }}
            onSetVaultSearchCode={setVaultSearchCode}
            onClearLogs={() => { setSyncLogs([]); saveSyncLogs([]) }}
            onOpenTrash={() => setPage('trash')}
            onOpenArchives={() => setPage('archives')}
            onMessage={setMessage}
          />
        )}

        {page === 'archives' && (
          <ArchivesView
            archived={archivedNotes}
            onOpen={note => { setOpenedChecklist(false); setOpened(note.id) }}
            onUnarchive={note => {
              patch(note.id, { archived: false })
              flushFolderSyncNow()
              setMessage(tr('Note désarchivée.'))
            }}
            onTrash={note => {
              patch(note.id, { deleted: true })
              flushFolderSyncNow()
              setLastDeletedId(note.id)
              setMessage(tr('Note placée dans la corbeille.'))
            }}
          />
        )}

        {page === 'tasks' && tasksEnabled && (
          <TasksView
            tasks={tasksList}
            noteReminders={noteRemindersList}
            targetNotes={taskTargetNotes}
            onAddTask={(text, targetNoteId, meta) => {
              if (!text.trim()) return
              const target = targetNoteId ? notesRef.current.find(n => n.id === targetNoteId && !n.deleted) : undefined
              if (target) {
                const currentDoc = target.document ?? markdownToDocument(target.content, null, target.images ?? [])
                const nextDoc = addTaskToDocument(currentDoc, text, meta)
                patch(target.id, { document: nextDoc, schemaVersion: nextDoc.schemaVersion, content: documentToPlainText(nextDoc) })
              } else {
                const fresh = newNote('MARKDOWN')
                const nextDoc = addTaskToDocument(fresh.document!, text, meta)
                fresh.title = tr('Tâches')
                fresh.document = nextDoc
                fresh.schemaVersion = nextDoc.schemaVersion
                fresh.content = documentToPlainText(nextDoc)
                if (storageKey) fresh.connection = { storage: storageKey }
                apply(fresh)
              }
              flushFolderSyncNow()
            }}
            onToggleTask={task => {
              const target = notesRef.current.find(n => n.id === task.noteId && !n.deleted)
              if (!target) return
              const currentDoc = target.document ?? markdownToDocument(target.content, null, target.images ?? [])
              const { doc: nextDoc, nextDueAt } = toggleTaskWithRecurrence(currentDoc, task.blockId, task.itemId)
              patch(target.id, { document: nextDoc, schemaVersion: nextDoc.schemaVersion, content: documentToPlainText(nextDoc) })
              if (nextDueAt) {
                setMessage(`${tr('Prochaine occurrence programmée :')} ${formatLocalDateTimeShort(nextDueAt)}`)
              }
              flushFolderSyncNow()
            }}
            onRenameTask={(task, nextText) => {
              const target = notesRef.current.find(n => n.id === task.noteId && !n.deleted)
              if (!target) return
              const currentDoc = target.document ?? markdownToDocument(target.content, null, target.images ?? [])
              const nextDoc = renameTaskInDocument(currentDoc, task.blockId, task.itemId, nextText)
              patch(target.id, { document: nextDoc, schemaVersion: nextDoc.schemaVersion, content: documentToPlainText(nextDoc) })
              flushFolderSyncNow()
            }}
            onUpdateTaskMeta={(task, meta) => {
              const target = notesRef.current.find(n => n.id === task.noteId && !n.deleted)
              if (!target) return
              const currentDoc = target.document ?? markdownToDocument(target.content, null, target.images ?? [])
              const nextDoc = updateTaskMetaInDocument(currentDoc, task.blockId, task.itemId, meta)
              patch(target.id, { document: nextDoc, schemaVersion: nextDoc.schemaVersion, content: documentToPlainText(nextDoc) })
              flushFolderSyncNow()
            }}
            onMoveTask={(task, targetNoteId) => {
              const source = notesRef.current.find(n => n.id === task.noteId && !n.deleted)
              const target = notesRef.current.find(n => n.id === targetNoteId && !n.deleted)
              if (!source || !target || source.id === target.id) return
              const sourceDoc = source.document ?? markdownToDocument(source.content, null, source.images ?? [])
              const targetDoc = target.document ?? markdownToDocument(target.content, null, target.images ?? [])
              const moved = moveTaskBetweenDocuments(sourceDoc, task.blockId, task.itemId, targetDoc)
              if (!moved) return
              patch(source.id, { document: moved.sourceDoc, schemaVersion: moved.sourceDoc.schemaVersion, content: documentToPlainText(moved.sourceDoc) })
              patch(target.id, { document: moved.targetDoc, schemaVersion: moved.targetDoc.schemaVersion, content: documentToPlainText(moved.targetDoc) })
              setMessage(tr('Tâche déplacée.'))
              flushFolderSyncNow()
            }}
            onDeleteTask={task => {
              const target = notesRef.current.find(n => n.id === task.noteId && !n.deleted)
              if (!target) return
              const currentDoc = target.document ?? markdownToDocument(target.content, null, target.images ?? [])
              const prevDoc = normalizeDocument(currentDoc)
              const nextDoc = deleteTaskFromDocument(currentDoc, task.blockId, task.itemId)
              patch(target.id, { document: nextDoc, schemaVersion: nextDoc.schemaVersion, content: documentToPlainText(nextDoc) })
              setLastDeletedId(null)
              setLastDeletedTask({ noteId: target.id, prevDoc, label: task.text })
              setMessage(tr('Tâche supprimée.'))
              flushFolderSyncNow()
            }}
            onClearNoteReminder={noteId => {
              patch(noteId, { reminderAt: null, reminderNotifiedAt: null })
              setMessage(tr('Rappel retiré.'))
              flushFolderSyncNow()
            }}
            onOpenNote={noteId => {
              setPendingSectionSlug(undefined)
              setOpenedChecklist(false)
              setOpenedDrawing(false)
              setOpenedVoice(false)
              setOpened(noteId)
            }}
          />
        )}

        {page === 'trash' && (
          <TrashView
            trashed={trashed}
            onRestore={note => patch(note.id, { deleted: false })}
            onDeleteForever={note => void deleteForever(note)}
            onEmptyTrash={() => void emptyTrash()}
          />
        )}

        {tasksEnabled && (page === 'notes' || page === 'tasks') && (
          <nav className="home-bottom-nav" aria-label={tr('Navigation principale')} data-testid="home_bottom_nav">
            <button
              type="button"
              className={`bottom-nav-item${page === 'notes' ? ' active' : ''}`}
              aria-current={page === 'notes' ? 'page' : undefined}
              onClick={() => setPage('notes')}
              data-testid="nav_notes"
            >
              <NotebookPen size={20} />
              <span>Notes</span>
            </button>
            <button
              type="button"
              className={`bottom-nav-item${page === 'tasks' ? ' active' : ''}`}
              aria-current={page === 'tasks' ? 'page' : undefined}
              onClick={() => setPage('tasks')}
              data-testid="nav_tasks"
            >
              <ListChecks size={20} />
              <span>{tr('Tâches')}</span>
            </button>
          </nav>
        )}
      </main>
    )}


    {comparison && (
      <div className="comparison-backdrop">
        <section className="setting-card comparison" role="dialog" aria-modal="true" aria-label={tr('Comparer les versions')}>
          <h2>{comparison.note.title || tr('Sans titre')}</h2>
          <div className="comparison-columns">
            <div><h3>{tr('Version Web')}</h3><pre>{comparison.note.content}</pre></div>
            <div><h3>{tr('Fichier distant')}</h3><pre>{comparison.text}</pre></div>
          </div>
          <div className="setting-actions">
            <button
              className="soft-button"
              disabled={syncing}
              onClick={() => {
                const copyBase = newNote(comparison.note.type)
                apply({
                  ...comparison.note,
                  id: copyBase.id,
                  title: `${comparison.note.title || tr('Sans titre')} ${local('(conflit Web)', '(Web conflict)', '(conflicto Web)')}`,
                  createdAt: copyBase.createdAt,
                  updatedAt: copyBase.updatedAt,
                  source: undefined,
                  importedHash: undefined,
                  connection: comparison.note.connection && { storage: comparison.note.connection.storage },
                })
                syncNow({ ...comparison.version, choice: 'remote' })
              }}
            >
              {tr('Garder les deux versions')}
            </button>
            <button className="soft-button secondary" disabled={syncing} onClick={() => syncNow({ ...comparison.version, choice: 'local' })}>{tr('Garder la version Web')}</button>
            <button className="soft-button secondary" disabled={syncing} onClick={() => syncNow({ ...comparison.version, choice: 'remote' })}>{tr('Garder le fichier distant')}</button>
            <button className="chip" disabled={syncing} onClick={() => setComparison(null)}>{tr('Fermer')}</button>
          </div>
        </section>
      </div>
    )}

    {storageError && (
      <div className="snackbar error snackbar-lifted" role="alert">
        <span>{storageError}</span>
        {failedNoteId && (
          <button
            type="button"
            className="snackbar-action"
            onClick={() => {
              const target = notesRef.current.find(n => n.id === failedNoteId)
              if (target) apply(target)
            }}
          >
            {tr('Réessayer')}
          </button>
        )}
        {failedNoteId && (
          <button
            type="button"
            className="snackbar-action"
            onClick={() => {
              const target = notesRef.current.find(n => n.id === failedNoteId)
              if (target) downloadNote(target)
            }}
          >
            {tr('Exporter')}
          </button>
        )}
        <button
          type="button"
          className="snackbar-action"
          onClick={() => setStorageError('')}
          aria-label={tr('Fermer')}
        >
          <X size={15} />
        </button>
      </div>
    )}
    {message && !storageError && (
      <div className={`snackbar${tasksEnabled && !opened && (page === 'notes' || page === 'tasks') ? ' snackbar-lifted' : ''}`} role="status">
        <span>{message}</span>
        {lastDeletedId && (
          <button
            type="button"
            className="snackbar-action"
            onClick={() => {
              patch(lastDeletedId, { deleted: false })
              flushFolderSyncNow()
              setLastDeletedId(null)
              setMessage(tr('Note restaurée.'))
            }}
          >
            {tr('Annuler')}
          </button>
        )}
        {lastDeletedTask && (
          <button
            type="button"
            className="snackbar-action"
            onClick={() => {
              patch(lastDeletedTask.noteId, {
                document: lastDeletedTask.prevDoc,
                schemaVersion: lastDeletedTask.prevDoc.schemaVersion,
                content: documentToPlainText(lastDeletedTask.prevDoc),
              })
              flushFolderSyncNow()
              setLastDeletedTask(null)
              setMessage(tr('Tâche restaurée.'))
            }}
          >
            {tr('Annuler')}
          </button>
        )}
      </div>
    )}
  </>
}

function NoteCard({
  note,
  compact,
  previewLines,
  showWordCount,
  colorLabels,
  onOpen,
  onPin,
  onArchive,
  onTrash,
}: {
  note: Note
  compact: boolean
  previewLines: number
  showWordCount: boolean
  colorLabels: Partial<Record<NoteColor, string>>
  onOpen: () => void
  onPin: () => void
  onArchive?: () => void
  onTrash?: () => void
}) {
  const [menuOpen, setMenuOpen] = useState(false)
  const [thumbUrl, setThumbUrl] = useState<string | null>(null)
  const firstVisual = note.images?.find(img => img.blob && (img.mimeType?.startsWith('image/') || img.mediaType === 'drawing'))

  useEffect(() => {
    if (!firstVisual?.blob) {
      setThumbUrl(null)
      return
    }
    const url = URL.createObjectURL(firstVisual.blob)
    setThumbUrl(url)
    return () => URL.revokeObjectURL(url)
  }, [firstVisual?.blob, firstVisual?.filename])

  const words = showWordCount ? noteStats(note).words : 0
  const customColorName = colorLabels[note.color]?.trim()
  const checklistStats = (() => {
    const doc = note.document
    if (!doc) return null
    let total = 0
    let done = 0
    const previewItems: { text: string; checked: boolean }[] = []
    for (const b of doc.blocks) {
      if (b.type === 'list' && b.style === 'checklist') {
        for (const it of b.items) {
          const txt = runsPlainText(it.runs).trim()
          if (!txt) continue
          total += 1
          if (it.checked) done += 1
          if (previewItems.length < 3) previewItems.push({ text: txt, checked: Boolean(it.checked) })
        }
      }
    }
    return total > 0 ? { total, done, previewItems } : null
  })()

  return (
    <article className={`note-card ${note.archived ? 'is-archived' : ''}`} style={{ ...noteStyle(note), '--preview-lines': previewLines } as CSSProperties}>
      <div className="card-top">
        <div className="card-badges">
          {note.archived && <span className="color-label-pill">{tr('Archivée')}</span>}
          {customColorName && <span className="color-label-pill">{customColorName}</span>}
        </div>
        <div className="card-actions">
          {!note.archived && (
            <IconButton label={note.pinned ? tr('Désépingler la note') : tr('Épingler la note')} active={note.pinned} onClick={onPin}>
              <Pin size={17} fill={note.pinned ? 'currentColor' : 'none'} />
            </IconButton>
          )}
          {(onArchive || onTrash) && (
            <div className="menu-anchor">
              <IconButton label={tr('Options de la note')} active={menuOpen} onClick={() => setMenuOpen(!menuOpen)}>
                <EllipsisVertical size={17} />
              </IconButton>
              {menuOpen && (
                <div className="dropdown">
                  {onArchive && (
                    <button type="button" onClick={() => { setMenuOpen(false); onArchive() }}>
                      {note.archived ? <ArchiveRestore size={15} /> : <Archive size={15} />}
                      {note.archived ? tr('Désarchiver') : tr('Archiver')}
                    </button>
                  )}
                  {onTrash && (
                    <button type="button" className="danger" onClick={() => { setMenuOpen(false); onTrash() }}>
                      <Trash2 size={15} />
                      {tr('Supprimer')}
                    </button>
                  )}
                </div>
              )}
            </div>
          )}
        </div>
      </div>
      <button className="note-open" onClick={onOpen} aria-label={`${local('Ouvrir', 'Open', 'Abrir')} ${note.title || tr('Sans titre')}`}>
        {!compact && thumbUrl && (
          <img className="note-card-thumb" src={thumbUrl} alt="" loading="lazy" />
        )}
        <h2>{note.title || tr('Sans titre')}</h2>
        {!compact && checklistStats ? (
          <div className="card-checklist-preview">
            {checklistStats.previewItems.map((it, i) => (
              <div key={i} className={`card-checklist-line${it.checked ? ' checked' : ''}`}>
                <span>{it.checked ? '☑' : '☐'}</span>
                <span>{it.text}</span>
              </div>
            ))}
            <div className="card-checklist-progress">
              <div className="card-checklist-bar" style={{ width: `${Math.round((checklistStats.done / checklistStats.total) * 100)}%` }} />
            </div>
            <span className="card-checklist-count">{checklistStats.done}/{checklistStats.total}</span>
          </div>
        ) : (
          !compact && (note.content || note.document) && <p className="excerpt">{cleanMarkdownExcerpt(noteMarkdown(note))}</p>
        )}
        {typeof note.reminderAt === 'number' && !note.archived && (
          <div className="card-reminder-row">
            <span className={`color-label-pill reminder-pill${note.reminderAt < Date.now() ? ' overdue' : ''}`}>
              <Bell size={11} /> {formatLocalDateTimeShort(note.reminderAt)}
            </span>
          </div>
        )}
        {!compact && note.tags.length > 0 && (
          <div className="card-tags">{note.tags.slice(0, 3).map(value => <span key={value}>#{value}</span>)}</div>
        )}
        <time dateTime={new Date(note.updatedAt).toISOString()}>
          {time(note.updatedAt)}{showWordCount && !compact ? ` · ${words} ${tr('Mots').toLowerCase()}` : ''}
        </time>
      </button>
    </article>
  )
}
