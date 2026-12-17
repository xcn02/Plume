import { local, tr } from './locale'
import { useEffect, useState } from 'react'
import { CheckCircle2, Cloud, ExternalLink, FolderOpen, RefreshCw, Trash2 } from 'lucide-react'
import { clearDirectory, getDirectory, rememberDirectory } from './notes'
import {
  directoryProvider, driveFolderId, driveProvider, ensureDirectoryWriteAccess, folderAccessError, googleToken,
  isEmbeddedFrame, kDriveShareUrl, listDriveFolders, loadGoogleIdentity, openComputerFolder,
  verifyDirectoryWritable, webDavProvider, type Directory, type DriveFolder, type StorageProvider,
} from './providers'

interface Props {
  connected: string
  isFolderConnected: boolean
  busy: boolean
  onConnect: (provider: StorageProvider) => Promise<void>
  onSync: () => void
  onDisconnect: () => void
  onStatus?: (message: string) => void
}

export function StorageSettings({ connected, isFolderConnected, busy, onConnect, onSync, onDisconnect, onStatus }: Props) {
  const [mode, setMode] = useState<'folder' | 'dav' | 'drive'>(() => 'folder')
  const [address, setAddress] = useState('')
  const [user, setUser] = useState('')
  const [password, setPassword] = useState('')
  const [folder, setFolder] = useState(localStorage.getItem('plume-drive-folder') ?? '')
  const [googleReady, setGoogleReady] = useState(false)
  const [googleLoading, setGoogleLoading] = useState(false)
  const [googleSession, setGoogleSession] = useState<{ token: string; folders: DriveFolder[] } | null>(null)
  const [connecting, setConnecting] = useState(false)
  const [testingWrite, setTestingWrite] = useState(false)
  const [savedDirectory, setSavedDirectory] = useState<{ id: string; handle: FileSystemDirectoryHandle }>()
  useEffect(() => { getDirectory().then(setSavedDirectory).catch(() => undefined) }, [connected])
  const [error, setError] = useState('')
  const disabled = busy || connecting || testingWrite
  const folderIssue = folderAccessError()
  const shareUrl = kDriveShareUrl(address)

  useEffect(() => {
    if (connected || mode !== 'drive') return
    let active = true
    setGoogleLoading(true)
    void loadGoogleIdentity().then(() => {
      if (active) setGoogleReady(true)
    }).catch((failure: unknown) => {
      if (active) setError(failure instanceof Error ? failure.message : tr("Google ne répond pas."))
    }).finally(() => { if (active) setGoogleLoading(false) })
    return () => { active = false }
  }, [connected, mode])

  async function prepareGoogle() {
    setGoogleLoading(true)
    setError('')
    try {
      await loadGoogleIdentity()
      setGoogleReady(true)
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : tr("Google ne répond pas."))
    } finally { setGoogleLoading(false) }
  }

  function selectProvider(value: typeof mode) {
    setMode(value)
    setError('')
  }

  async function connect(operation: () => Promise<void>) {
    setConnecting(true)
    setError('')
    try { await operation() }
    catch (failure) {
      if (!(failure instanceof DOMException && failure.name === 'AbortError')) {
        setError(failure instanceof Error ? failure.message : tr("Connexion impossible."))
      }
    } finally { setConnecting(false) }
  }

  async function finishDriveFolder(token: string, id: string) {
    try {
      await onConnect(await driveProvider(token, id))
    } catch (failure) {
      const message = failure instanceof Error ? failure.message : ''
      if (message.includes('HTTP 401')) setGoogleSession(null)
      if (message.includes('HTTP 404') || message.includes('HTTP 403')) {
        throw new Error(tr("Google ne donne pas accès à ce dossier. Vérifie que le compte autorisé est celui utilisé dans Plume Android."))
      }
      throw failure
    }
    localStorage.setItem('plume-drive-folder', id)
    setFolder(id)
    setGoogleSession(null)
  }

  function authorizeGoogle(value?: string) {
    void connect(async () => {
      const id = value === undefined ? undefined : driveFolderId(value)
      const token = await googleToken()
      if (id) {
        setGoogleSession({ token, folders: [] })
        await finishDriveFolder(token, id)
      } else {
        const folders = (await listDriveFolders(token)).sort((a, b) =>
          Number(b.name.toLowerCase() === 'plume') - Number(a.name.toLowerCase() === 'plume') ||
          a.name.localeCompare(b.name))
        setGoogleSession({ token, folders })
      }
    })
  }

  function openDriveFolder(value: string) {
    if (googleSession) void connect(() => finishDriveFolder(googleSession.token, driveFolderId(value)))
    else authorizeGoogle(value)
  }

  async function useDirectory(handle: Directory) {
    await verifyDirectoryWritable(handle)
    const saved = await getDirectory()
    const id = saved && await handle.isSameEntry(saved.handle).catch(() => false) ? saved.id : crypto.randomUUID()
    await rememberDirectory(id, handle).catch(() => undefined)
    setSavedDirectory({ id, handle })
    await onConnect(directoryProvider(handle, `folder:${id}`))
  }

  async function testFolderWrite() {
    if (!savedDirectory) return
    setTestingWrite(true)
    setError('')
    try {
      await verifyDirectoryWritable(savedDirectory.handle as Directory)
      onStatus?.(tr("Accès en écriture vérifié sur ce dossier."))
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : tr("Impossible d’écrire dans ce dossier. Vérifie les droits d’accès ou choisis un autre dossier."))
    } finally {
      setTestingWrite(false)
    }
  }

  return <section className="setting-card">
    <h2>{tr("Stockage synchronisé")}</h2>
    <p>{connected || tr("Ouvre le dossier des notes utilisées par Plume Android.")}</p>
    {connected ? <div className="setting-actions">
      <button type="button" className="soft-button" disabled={disabled} onClick={onSync}><RefreshCw size={17} />{busy ? tr("Synchronisation…") : tr("Synchroniser")}</button>
      {isFolderConnected && savedDirectory && <button type="button" className="chip" disabled={disabled} onClick={() => void testFolderWrite()}>
        <CheckCircle2 size={16} />{tr("Tester l’écriture")}
      </button>}
      <button type="button" className="chip" disabled={disabled} onClick={onDisconnect}>{tr("Déconnecter")}</button>
    </div> : <>
      <div className="chips" aria-label={tr("Fournisseur")}>
        <button type="button" className={`chip ${mode === 'folder' ? 'selected' : ''}`} aria-pressed={mode === 'folder'} disabled={disabled} onClick={() => selectProvider('folder')}>{tr("Dossier sur l’ordinateur")}</button>
        <button type="button" className={`chip ${mode === 'dav' ? 'selected' : ''}`} aria-pressed={mode === 'dav'} disabled={disabled} onClick={() => selectProvider('dav')}>kDrive / WebDAV</button>
        <button type="button" className={`chip ${mode === 'drive' ? 'selected' : ''}`} aria-pressed={mode === 'drive'} disabled={disabled} onClick={() => selectProvider('drive')}>Google Drive</button>
      </div>
      {mode === 'dav' && <form className="storage-fields" onSubmit={event => {
        event.preventDefault()
        void connect(async () => { await onConnect(webDavProvider(address, user, password)); setPassword('') })
      }}>
        <label>{tr("Adresse WebDAV ou lien de partage kDrive")}<input type="url" required value={address} onChange={event => setAddress(event.target.value)} placeholder="https://…" />
        </label>
        {shareUrl ? <>
          <p>{tr("Ce lien ouvre la page de partage Infomaniak. Pour synchroniser dans Plume, il faut une adresse WebDAV et une offre qui l’autorise.")}</p>
          <a href={shareUrl} target="_blank" rel="noopener noreferrer">{tr("Ouvrir le dossier dans kDrive")}</a>
        </> : <>
          <label>{tr("Identifiant")}<input required autoComplete="username" value={user} onChange={event => setUser(event.target.value)} /></label>
          <label>{tr("Mot de passe d’application")}<input required type="password" autoComplete="off" value={password} onChange={event => setPassword(event.target.value)} /></label>
          <button className="soft-button" disabled={disabled}><Cloud size={17} />{tr("Connecter WebDAV")}</button>
          <p>{tr("Pour synchroniser kDrive en ligne, utilise l’adresse WebDAV du dossier.")}</p>
        </>}
      </form>}
      {mode === 'drive' && <div className="storage-fields">
        <form className="storage-fields" onSubmit={event => {
          event.preventDefault()
          openDriveFolder(folder)
        }}>
          <label>{tr("Lien ou identifiant du dossier Plume")}<input required value={folder} onChange={event => setFolder(event.target.value)} placeholder="https://drive.google.com/drive/folders/…" />
          </label>
          <button className="soft-button" disabled={disabled || !googleReady}>
            <FolderOpen size={17} />{googleSession ? tr("Ouvrir ce dossier") : tr("Autoriser et ouvrir ce dossier")}
          </button>
          <p>{tr("Tu peux garder le dossier privé. Google demandera l’autorisation d’y accéder.")}</p>
        </form>
        {googleSession && googleSession.folders.length > 0 && <>
          <p>{tr("Ou choisis un dossier déjà accessible à Plume.")}</p>
          <div className="setting-actions">
            {googleSession.folders.map(item => <button type="button" key={item.id} className="chip" disabled={disabled}
              title={item.id} onClick={() => openDriveFolder(item.id)}><FolderOpen size={16} />{item.name}</button>)}
          </div>
        </>}
        <button type="button" className="chip" disabled={disabled || googleLoading}
          onClick={googleReady ? () => authorizeGoogle() : () => void prepareGoogle()}>
          <Cloud size={17} />{googleLoading ? tr("Chargement de Google…") : !googleReady ? tr("Recharger la connexion Google") :
            googleSession ? tr("Changer de compte Google") : tr("Choisir dans Google Drive")}
        </button>
        <details>
          <summary>{tr("Que faire si Google affiche origin_mismatch ?")}</summary>
          <p>{tr("Dans Google Cloud, ajoute")} <code>{window.location.origin}</code> {tr("aux origines JavaScript autorisées du client OAuth Web de Plume, puis relance la connexion.")}</p>
        </details>
      </div>}
      {mode === 'folder' && <div className="storage-fields">
        <div className="setting-actions">
          <button type="button" className="soft-button" disabled={connecting || testingWrite} onClick={() => void connect(async () => {
            const handle = await openComputerFolder()
            if (busy) throw new Error("Plume termine de charger ou de synchroniser les notes. Réessaie dans un instant.")
            await useDirectory(handle)
          })}><FolderOpen size={17} />{tr("Choisir le dossier Plume")}</button>
          {savedDirectory && !isEmbeddedFrame && <button type="button" className="chip" disabled={disabled} onClick={() => void connect(async () => {
            const handle = savedDirectory.handle as Directory
            try {
              await ensureDirectoryWriteAccess(handle)
              await verifyDirectoryWritable(handle)
              await onConnect(directoryProvider(handle, `folder:${savedDirectory.id}`))
            } catch (failure) {
              if (failure instanceof DOMException && failure.name === 'NotFoundError') {
                await clearDirectory().catch(() => undefined)
                setSavedDirectory(undefined)
                throw new Error(tr("Ce dossier n’existe plus ou a été déplacé. Sélectionne-le à nouveau."))
              }
              throw failure
            }
          })}>{tr("Rouvrir")} {savedDirectory.handle.name}</button>}
          {savedDirectory && <button type="button" className="chip" disabled={disabled} aria-label={tr("Oublier le dossier")}
            onClick={() => void clearDirectory().then(() => setSavedDirectory(undefined))}>
            <Trash2 size={15} />{local("Oublier", "Forget", "Olvidar")}
          </button>}
        </div>
        {isEmbeddedFrame ? <div className="setting-notice">
          <p>{tr("L’ouverture directe d’un dossier est bloquée dans un cadre intégré. Ouvre Plume Web dans un onglet dédié pour activer l’accès en écriture.")}</p>
          <a className="chip" href={window.location.href} target="_blank" rel="noopener noreferrer">
            <ExternalLink size={15} />{tr("Ouvrir dans un nouvel onglet")}
          </a>
        </div> : folderIssue ? (
          <p role="status">{tr(folderIssue)}</p>
        ) : (
          <p>{tr("Les modifications sont enregistrées automatiquement en lecture/écriture dans ce dossier (.md, .txt, images et index Android).")}</p>
        )}
      </div>}
    </>}
    {error && <p className="storage-error" role="alert">{tr(error)}</p>}
  </section>
}
