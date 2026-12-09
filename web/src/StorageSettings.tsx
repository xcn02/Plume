import { useEffect, useState } from 'react'
import { Cloud, FolderOpen, RefreshCw } from 'lucide-react'
import { getDirectory, rememberDirectory } from './notes'
import { directoryProvider, driveProvider, folderPicker, googleToken, loadGoogleIdentity, webDavProvider,
  type Directory, type StorageProvider } from './providers'

interface Props {
  connected: string
  busy: boolean
  onConnect: (provider: StorageProvider) => Promise<void>
  onSync: () => void
  onDisconnect: () => void
}

export function StorageSettings({ connected, busy, onConnect, onSync, onDisconnect }: Props) {
  const [mode, setMode] = useState<'folder' | 'dav' | 'drive'>('dav')
  const [address, setAddress] = useState('')
  const [user, setUser] = useState('')
  const [password, setPassword] = useState('')
  const [client, setClient] = useState(localStorage.getItem('plume-drive-client') ?? '')
  const [folder, setFolder] = useState(localStorage.getItem('plume-drive-folder') ?? '')
  const [googleReady, setGoogleReady] = useState(false)
  const [connecting, setConnecting] = useState(false)
  const [savedDirectory, setSavedDirectory] = useState<{ id: string; handle: FileSystemDirectoryHandle }>()
  useEffect(() => { getDirectory().then(setSavedDirectory).catch(() => undefined) }, [connected])
  const [error, setError] = useState('')
  const disabled = busy || connecting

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
        <button className={`chip ${mode === 'dav' ? 'selected' : ''}`} aria-pressed={mode === 'dav'} disabled={disabled} onClick={() => setMode('dav')}>kDrive / WebDAV</button>
        <button className={`chip ${mode === 'drive' ? 'selected' : ''}`} aria-pressed={mode === 'drive'} disabled={disabled} onClick={() => setMode('drive')}>Google Drive</button>
        <button className={`chip ${mode === 'folder' ? 'selected' : ''}`} aria-pressed={mode === 'folder'} disabled={disabled} onClick={() => setMode('folder')}>Dossier sur l’ordinateur</button>
      </div>
      {mode === 'dav' && <form className="storage-fields" onSubmit={event => {
        event.preventDefault()
        void connect(async () => { await onConnect(webDavProvider(address, user, password)); setPassword('') })
      }}>
        <label>Adresse HTTPS du dossier WebDAV<input type="url" required value={address} onChange={event => setAddress(event.target.value)} placeholder="https://…" /></label>
        <label>Identifiant<input required autoComplete="username" value={user} onChange={event => setUser(event.target.value)} /></label>
        <label>Mot de passe d’application<input required type="password" autoComplete="off" value={password} onChange={event => setPassword(event.target.value)} /></label>
        <button className="soft-button" disabled={disabled}><Cloud size={17} />Connecter WebDAV</button>
        <p>Pour kDrive en ligne, utilise l’adresse WebDAV du dossier. Ton offre et le serveur doivent autoriser cette connexion depuis le Web.</p>
      </form>}
      {mode === 'drive' && <form className="storage-fields" onSubmit={event => {
        event.preventDefault()
        if (!googleReady) {
          void connect(async () => { await loadGoogleIdentity(); setGoogleReady(true) })
          return
        }
        void connect(async () => {
          const id = folder.match(/\/folders\/([\w-]+)/)?.[1] ?? folder.trim()
          const token = await googleToken(client.trim())
          await onConnect(await driveProvider(token, id))
          localStorage.setItem('plume-drive-client', client.trim())
          localStorage.setItem('plume-drive-folder', id)
        })
      }}>
        <label>ID client OAuth Web<input required value={client} onChange={event => setClient(event.target.value)} placeholder="….apps.googleusercontent.com" /></label>
        <label>Lien ou identifiant du dossier Plume<input required value={folder} onChange={event => setFolder(event.target.value)} /></label>
        <button className="soft-button" disabled={disabled}><Cloud size={17} />{googleReady ? 'Autoriser Google Drive' : 'Préparer la connexion Google'}</button>
        <p>Utilise un client Web du projet OAuth de Plume Android avec l’origine du site autorisée.</p>
      </form>}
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
