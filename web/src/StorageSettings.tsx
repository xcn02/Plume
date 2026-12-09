import { useEffect, useState } from 'react'
import { Cloud, FolderOpen, RefreshCw } from 'lucide-react'
import { getDirectory, rememberDirectory } from './notes'
import { directoryProvider, driveFolderId, driveProvider, folderPicker, googleToken, kDriveShareUrl, listDriveFolders, loadGoogleIdentity, webDavProvider,
  type Directory, type DriveFolder, type StorageProvider } from './providers'

interface Props {
  connected: string
  busy: boolean
  onConnect: (provider: StorageProvider) => Promise<void>
  onSync: () => void
  onDisconnect: () => void
}

export function StorageSettings({ connected, busy, onConnect, onSync, onDisconnect }: Props) {
  const [mode, setMode] = useState<'folder' | 'dav' | 'drive'>(() => localStorage.getItem('plume-drive-folder') ? 'drive' : 'dav')
  const [address, setAddress] = useState('')
  const [user, setUser] = useState('')
  const [password, setPassword] = useState('')
  const [folder, setFolder] = useState(localStorage.getItem('plume-drive-folder') ?? '')
  const [googleReady, setGoogleReady] = useState(false)
  const [googleLoading, setGoogleLoading] = useState(false)
  const [googleSession, setGoogleSession] = useState<{ token: string; folders: DriveFolder[] } | null>(null)
  const [connecting, setConnecting] = useState(false)
  const [savedDirectory, setSavedDirectory] = useState<{ id: string; handle: FileSystemDirectoryHandle }>()
  useEffect(() => { getDirectory().then(setSavedDirectory).catch(() => undefined) }, [connected])
  const [error, setError] = useState('')
  const disabled = busy || connecting
  const shareUrl = kDriveShareUrl(address)

  useEffect(() => {
    if (connected || mode !== 'drive') return
    let active = true
    setGoogleLoading(true)
    void loadGoogleIdentity().then(() => {
      if (active) setGoogleReady(true)
    }).catch((failure: unknown) => {
      if (active) setError(failure instanceof Error ? failure.message : 'Google ne répond pas.')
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
      setError(failure instanceof Error ? failure.message : 'Google ne répond pas.')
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
        setError(failure instanceof Error ? failure.message : 'Connexion impossible.')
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
        throw new Error('Google ne donne pas accès à ce dossier. Vérifie que le compte autorisé est celui utilisé dans Plume Android.')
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
          a.name.localeCompare(b.name, 'fr'))
        setGoogleSession({ token, folders })
      }
    })
  }

  function openDriveFolder(value: string) {
    if (googleSession) void connect(() => finishDriveFolder(googleSession.token, driveFolderId(value)))
    else authorizeGoogle(value)
  }

  async function useDirectory(handle: Directory) {
    const saved = await getDirectory()
    const id = saved && await handle.isSameEntry(saved.handle) ? saved.id : crypto.randomUUID()
    await onConnect(directoryProvider(handle, `folder:${id}`))
    await rememberDirectory(id, handle).catch(() => undefined)
  }

  return <section className="setting-card">
    <h2>Stockage synchronisé</h2>
    <p>{connected || 'Ouvre le dossier des notes utilisées par Plume Android.'}</p>
    {connected ? <div className="setting-actions">
      <button className="soft-button" disabled={disabled} onClick={onSync}><RefreshCw size={17} />{busy ? 'Synchronisation…' : 'Synchroniser'}</button>
      <button className="chip" disabled={disabled} onClick={onDisconnect}>Déconnecter</button>
    </div> : <>
      <div className="chips" aria-label="Fournisseur">
        <button className={`chip ${mode === 'dav' ? 'selected' : ''}`} aria-pressed={mode === 'dav'} disabled={disabled} onClick={() => selectProvider('dav')}>kDrive / WebDAV</button>
        <button className={`chip ${mode === 'drive' ? 'selected' : ''}`} aria-pressed={mode === 'drive'} disabled={disabled} onClick={() => selectProvider('drive')}>Google Drive</button>
        <button className={`chip ${mode === 'folder' ? 'selected' : ''}`} aria-pressed={mode === 'folder'} disabled={disabled} onClick={() => selectProvider('folder')}>Dossier sur l’ordinateur</button>
      </div>
      {mode === 'dav' && <form className="storage-fields" onSubmit={event => {
        event.preventDefault()
        void connect(async () => { await onConnect(webDavProvider(address, user, password)); setPassword('') })
      }}>
        <label>Adresse WebDAV ou lien de partage kDrive
          <input type="url" required value={address} onChange={event => setAddress(event.target.value)} placeholder="https://…" />
        </label>
        {shareUrl ? <>
          <p>Ce lien ouvre la page de partage Infomaniak. Pour synchroniser dans Plume, il faut une adresse WebDAV et une offre qui l’autorise.</p>
          <a href={shareUrl} target="_blank" rel="noopener noreferrer">Ouvrir le dossier dans kDrive</a>
        </> : <>
          <label>Identifiant<input required autoComplete="username" value={user} onChange={event => setUser(event.target.value)} /></label>
          <label>Mot de passe d’application<input required type="password" autoComplete="off" value={password} onChange={event => setPassword(event.target.value)} /></label>
          <button className="soft-button" disabled={disabled}><Cloud size={17} />Connecter WebDAV</button>
          <p>Pour synchroniser kDrive en ligne, utilise l’adresse WebDAV du dossier.</p>
        </>}
      </form>}
      {mode === 'drive' && <div className="storage-fields">
        <form className="storage-fields" onSubmit={event => {
          event.preventDefault()
          openDriveFolder(folder)
        }}>
          <label>Lien ou identifiant du dossier Plume
            <input required value={folder} onChange={event => setFolder(event.target.value)} placeholder="https://drive.google.com/drive/folders/…" />
          </label>
          <button className="soft-button" disabled={disabled || !googleReady}>
            <FolderOpen size={17} />{googleSession ? 'Ouvrir ce dossier' : 'Autoriser et ouvrir ce dossier'}
          </button>
          <p>Tu peux garder le dossier privé. Google demandera l’autorisation d’y accéder.</p>
        </form>
        {googleSession && googleSession.folders.length > 0 && <>
          <p>Ou choisis un dossier déjà accessible à Plume.</p>
          <div className="setting-actions">
            {googleSession.folders.map(item => <button key={item.id} className="chip" disabled={disabled}
              title={item.id} onClick={() => openDriveFolder(item.id)}><FolderOpen size={16} />{item.name}</button>)}
          </div>
        </>}
        <button className="chip" disabled={disabled || googleLoading}
          onClick={googleReady ? () => authorizeGoogle() : () => void prepareGoogle()}>
          <Cloud size={17} />{googleLoading ? 'Chargement de Google…' : !googleReady ? 'Recharger la connexion Google' :
            googleSession ? 'Changer de compte Google' : 'Choisir dans Google Drive'}
        </button>
        <details>
          <summary>Que faire si Google affiche origin_mismatch ?</summary>
          <p>Dans Google Cloud, ajoute <code>{window.location.origin}</code> aux origines JavaScript autorisées du client OAuth Web de Plume, puis relance la connexion.</p>
        </details>
      </div>}
      {mode === 'folder' && <div className="setting-actions">
        <button className="soft-button" disabled={disabled || !folderPicker} onClick={() => void connect(async () => {
          if (folderPicker) await useDirectory(await folderPicker.call(window, { mode: 'readwrite', id: 'plume-notes' }))
        })}><FolderOpen size={17} />Choisir le dossier Plume</button>
        {savedDirectory && <button className="chip" disabled={disabled} onClick={() => void connect(async () => {
          const handle = savedDirectory.handle as Directory
          if (await handle.requestPermission({ mode: 'readwrite' }) !== 'granted') throw new Error('Autorisation du dossier refusée.')
          await onConnect(directoryProvider(handle, `folder:${savedDirectory.id}`))
        })}>Rouvrir {savedDirectory.handle.name}</button>}
        {!folderPicker && <p>L’accès en écriture au dossier est disponible dans Chrome et Edge compatibles.</p>}
      </div>}
    </>}
    {error && <p className="storage-error" role="alert">{error}</p>}
  </section>
}
