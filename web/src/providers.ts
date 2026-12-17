import { assetFolder, imageType, maxImageBytes } from './images'

export type RemoteFile = { id: string; name: string; version?: string; etag?: string }
export interface StorageProvider {
  key: string
  label: string
  readAsset?(name: string): Promise<Blob | undefined>
  writeAsset?(name: string, blob: Blob): Promise<void>
  listAssets?(): Promise<string[]>
  deleteAsset?(name: string): Promise<void>
  list(): Promise<RemoteFile[]>
  read(file: RemoteFile): Promise<string>
  write(name: string, text: string, expected?: { file: RemoteFile; text: string }): Promise<RemoteFile>
  deleteFile?(file: RemoteFile): Promise<void>
}

export type Directory = FileSystemDirectoryHandle & {
  values(): AsyncIterable<FileSystemHandle>
  queryPermission?(options: { mode: 'readwrite' | 'read' }): Promise<PermissionState>
  requestPermission(options: { mode: 'readwrite' | 'read' }): Promise<PermissionState>
  removeEntry(name: string, options?: { recursive?: boolean }): Promise<void>
}
export const folderPicker = (window as Window & {
  showDirectoryPicker?: (options: { mode: 'readwrite'; id: string }) => Promise<Directory>
}).showDirectoryPicker
export const isEmbeddedFrame = (() => {
  try { return window.self !== window.top } catch { return true }
})()
export const isNoteFile = (name: string) => /\.(md|markdown|txt)$/i.test(name)
export const indexName = '.plume-index.json'
const changed = 'Le fichier distant a changé. Relance la synchronisation.'
const writeDenied = 'Autorisation d’écriture du dossier refusée.'
const writeBlocked = 'Impossible d’écrire dans ce dossier. Vérifie les droits d’accès ou choisis un autre dossier.'

const missingFile = (error: unknown) => error instanceof DOMException && error.name === 'NotFoundError'
const permissionError = (error: unknown) => error instanceof DOMException && (error.name === 'NotAllowedError' || error.name === 'NoModificationAllowedError' || error.name === 'SecurityError')

export async function ensureDirectoryWriteAccess(directory: Directory): Promise<void> {
  try {
    const current = await directory.queryPermission?.({ mode: 'readwrite' })
    if (current === 'granted') return
    const next = await directory.requestPermission({ mode: 'readwrite' })
    if (next !== 'granted') throw new Error(writeDenied)
  } catch (error) {
    if (error instanceof Error && error.message === writeDenied) throw error
    if (permissionError(error)) throw new Error(writeDenied)
    throw error
  }
}

export async function verifyDirectoryWritable(directory: Directory): Promise<void> {
  await ensureDirectoryWriteAccess(directory)
  const probeName = `.plume-write-check-${crypto.randomUUID().slice(0, 8)}.tmp`
  try {
    const handle = await directory.getFileHandle(probeName, { create: true })
    const writer = await handle.createWritable()
    try { await writer.write('ok'); await writer.close() }
    catch (error) { await writer.abort().catch(() => undefined); throw error }
    await directory.removeEntry(probeName).catch(() => undefined)
  } catch (error) {
    await directory.removeEntry(probeName).catch(() => undefined)
    if (permissionError(error)) throw new Error(writeBlocked)
    throw error
  }
}

async function checkedAsset(name: string, blob: Blob) {
  const mime = imageType(name)
  if (!mime || !blob.size || blob.size > maxImageBytes) throw new Error('Image distante invalide ou trop volumineuse.')
  return blob.slice(0, blob.size, mime)
}

async function ensureSameAsset(current: Blob, next: Blob) {
  if (current.size !== next.size) throw new Error(changed)
  const [a, b] = await Promise.all([current.arrayBuffer(), next.arrayBuffer()])
  const right = new Uint8Array(b)
  if (new Uint8Array(a).some((value, index) => value !== right[index])) throw new Error(changed)
}

export function directoryProvider(directory: Directory, key: string): StorageProvider {
  const read = async (file: RemoteFile) => (await (await directory.getFileHandle(file.name)).getFile()).text()
  return {
    key, label: directory.name,
    async readAsset(name) {
      if (!imageType(name)) return
      try {
        const assets = await directory.getDirectoryHandle(assetFolder)
        return checkedAsset(name, await (await assets.getFileHandle(name)).getFile())
      } catch (error) { if (!missingFile(error)) throw error }
    },
    async writeAsset(name, blob) {
      await ensureDirectoryWriteAccess(directory)
      await checkedAsset(name, blob)
      const current = await this.readAsset!(name)
      if (current) { await ensureSameAsset(current, blob); return }
      try {
        const assets = await directory.getDirectoryHandle(assetFolder, { create: true })
        const handle = await assets.getFileHandle(name, { create: true })
        const existing = await handle.getFile()
        if (existing.size) { await ensureSameAsset(existing, blob); return }
        const writer = await handle.createWritable()
        try { await writer.write(blob); await writer.close() }
        catch (error) { await writer.abort().catch(() => undefined); throw error }
      } catch (error) {
        if (permissionError(error)) throw new Error(writeBlocked)
        throw error
      }
    },
    async listAssets() {
      try {
        const assets = await directory.getDirectoryHandle(assetFolder) as Directory
        const result: string[] = []
        for await (const entry of assets.values()) {
          if (entry.kind === 'file') result.push(entry.name)
        }
        return result
      } catch (error) {
        if (missingFile(error)) return []
        throw error
      }
    },
    async deleteAsset(name) {
      await ensureDirectoryWriteAccess(directory)
      try {
        const assets = await directory.getDirectoryHandle(assetFolder) as Directory
        await assets.removeEntry(name)
      } catch (error) {
        if (!missingFile(error)) {
          if (permissionError(error)) throw new Error(writeBlocked)
          throw error
        }
      }
    },
    async list() {
      const result = []
      for await (const entry of directory.values()) {
        if (entry.kind === 'file') result.push({ id: entry.name, name: entry.name })
      }
      return result
    },
    read,
    async write(name, text, expected) {
      await ensureDirectoryWriteAccess(directory)
      let handle: FileSystemFileHandle | undefined
      try { handle = await directory.getFileHandle(name) } catch (error) {
        if (!missingFile(error)) throw error
      }
      if (expected ? !handle || await read(expected.file) !== expected.text : handle) throw new Error(changed)
      try {
        handle ??= await directory.getFileHandle(name, { create: true })
        const writer = await handle.createWritable()
        try {
          await writer.write(text)
          await writer.close()
        } catch (error) {
          await writer.abort().catch(() => undefined)
          throw error
        }
      } catch (error) {
        if (permissionError(error)) throw new Error(writeBlocked)
        throw error
      }
      return { id: name, name }
    },
    async deleteFile(file) {
      await ensureDirectoryWriteAccess(directory)
      try {
        await directory.removeEntry(file.name)
      } catch (error) {
        if (!missingFile(error)) {
          if (permissionError(error)) throw new Error(writeBlocked)
          throw error
        }
      }
    },
  }
}

function ensureOk(response: Response, provider: string) {
  if (!response.ok) throw new Error(response.status === 412 ? changed :
    `${provider} : HTTP ${response.status}.${[401, 403].includes(response.status) ? ' Vérifie les droits ou reconnecte le compte.' : ''}`)
  return response
}

export function kDriveShareUrl(address: string): string | null {
  if (!URL.canParse(address.trim())) return null
  const url = new URL(address.trim())
  if (url.protocol !== 'https:' || url.username || url.password) return null
  const knownHost = ['kdrive.infomaniak.com', 'ksuite.infomaniak.com', 'drive.infomaniak.com'].includes(url.hostname)
  return knownHost && /(?:^|\/)shares?(?:\/|$)/i.test(url.pathname) ? url.href : null
}

export function webDavProvider(address: string, username: string, password: string): StorageProvider {
  if (kDriveShareUrl(address)) throw new Error('Utilise l’adresse WebDAV du dossier, disponible séparément du lien de partage.')
  const base = new URL(address)
  if (base.protocol !== 'https:' || base.username || base.password || base.search || base.hash) {
    throw new Error('Indique l’adresse HTTPS du dossier WebDAV, sans identifiants dans l’adresse.')
  }
  base.pathname = base.pathname.replace(/\/*$/, '/')
  const authorization = `Basic ${btoa(Array.from(new TextEncoder().encode(`${username}:${password}`), byte => String.fromCharCode(byte)).join(''))}`
  const request = async (url: URL, init: RequestInit = {}, allowed: number[] = []) => {
    const headers = new Headers(init.headers)
    headers.set('Authorization', authorization)
    let response: Response
    try { response = await fetch(url, { ...init, headers, cache: 'no-store', redirect: 'error' }) }
    catch { throw new Error('WebDAV est inaccessible depuis ce navigateur. Vérifie l’URL, HTTPS et les autorisations CORS du serveur.') }
    return allowed.includes(response.status) ? response : ensureOk(response, 'WebDAV')
  }
  const url = (name: string) => new URL(encodeURIComponent(name), base)
  const assets = new URL(`${assetFolder}/`, base)
  const assetUrl = (name: string) => new URL(encodeURIComponent(name), assets)
  return {
    key: `dav:${base.href}:${username}`, label: `WebDAV · ${base.hostname}`,
    async readAsset(name) {
      if (!imageType(name)) return
      const response = await request(assetUrl(name), {}, [404])
      if (response.status !== 404) return checkedAsset(name, await response.blob())
    },
    async writeAsset(name, blob) {
      const body = await checkedAsset(name, blob)
      const current = await this.readAsset!(name)
      if (current) { await ensureSameAsset(current, body); return }
      await request(assets, { method: 'MKCOL' }, [405])
      const result = await request(assetUrl(name), { method: 'PUT',
        headers: { 'If-None-Match': '*', 'Content-Type': body.type }, body }, [412])
      if (result.status === 412) {
        const concurrent = await this.readAsset!(name)
        if (!concurrent) throw new Error(changed)
        await ensureSameAsset(concurrent, body)
      }
    },
    async list() {
      const response = await request(base, { method: 'PROPFIND', headers: { Depth: '1', 'Content-Type': 'application/xml' },
        body: '<?xml version="1.0"?><d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/><d:getetag/></d:prop></d:propfind>' })
      const xml = new DOMParser().parseFromString(await response.text(), 'application/xml')
      if (response.status !== 207 || xml.documentElement.localName !== 'multistatus') throw new Error('Le serveur n’a pas renvoyé une liste WebDAV.')
      return Array.from(xml.getElementsByTagNameNS('DAV:', 'response')).flatMap(item => {
        const href = item.getElementsByTagNameNS('DAV:', 'href')[0]?.textContent
        if (!href || item.getElementsByTagNameNS('DAV:', 'collection').length) return []
        const path = new URL(href, base)
        if (path.origin !== base.origin || !path.pathname.startsWith(base.pathname)) return []
        const leaf = decodeURIComponent(path.pathname.slice(base.pathname.length))
        if (!leaf || leaf.includes('/') || leaf.includes('\\')) return []
        return [{ id: leaf, name: leaf, etag: item.getElementsByTagNameNS('DAV:', 'getetag')[0]?.textContent?.trim() }]
      })
    },
    async read(file) { return (await request(url(file.name))).text() },
    async write(name, text, expected) {
      const headers = new Headers({ 'Content-Type': 'text/plain; charset=utf-8' })
      if (expected) {
        const current = await request(url(name))
        const etag = current.headers.get('etag') ?? expected.file.etag
        if (await current.text() !== expected.text) throw new Error(changed)
        if (!etag?.startsWith('"')) throw new Error('Le serveur WebDAV doit fournir un ETag fort pour modifier ce fichier.')
        headers.set('If-Match', etag)
      } else headers.set('If-None-Match', '*')
      const result = await request(url(name), { method: 'PUT', headers, body: text })
      return { id: name, name, etag: result.headers.get('etag') ?? undefined }
    },
    async listAssets() {
      const response = await request(assets, {
        method: 'PROPFIND',
        headers: { Depth: '1', 'Content-Type': 'application/xml' },
        body: '<?xml version="1.0"?><d:propfind xmlns:d="DAV:"><d:prop><d:resourcetype/></d:prop></d:propfind>',
      }, [404])
      if (response.status === 404) return []
      const xml = new DOMParser().parseFromString(await response.text(), 'application/xml')
      if (response.status !== 207 || xml.documentElement.localName !== 'multistatus') return []
      return Array.from(xml.getElementsByTagNameNS('DAV:', 'response')).flatMap(item => {
        const href = item.getElementsByTagNameNS('DAV:', 'href')[0]?.textContent
        if (!href || item.getElementsByTagNameNS('DAV:', 'collection').length) return []
        const path = new URL(href, assets)
        if (path.origin !== assets.origin || !path.pathname.startsWith(assets.pathname)) return []
        const leaf = decodeURIComponent(path.pathname.slice(assets.pathname.length))
        return leaf && !leaf.includes('/') && !leaf.includes('\\') ? [leaf] : []
      })
    },
    async deleteAsset(name) {
      await request(assetUrl(name), { method: 'DELETE' }, [404])
    },
    async deleteFile(file) {
      const headers = new Headers()
      if (file.etag?.startsWith('"')) headers.set('If-Match', file.etag)
      await request(url(file.name), { method: 'DELETE', headers }, [404])
    },
  }
}

declare const __PLUME_GOOGLE_CLIENT_ID__: string
const driveScope = 'https://www.googleapis.com/auth/drive.file'
const driveBase = 'https://www.googleapis.com/drive/v3'
const googleWebClientId = import.meta.env.VITE_GOOGLE_WEB_CLIENT_ID || __PLUME_GOOGLE_CLIENT_ID__

type TokenResponse = { access_token?: string; scope?: string; error?: string }
interface GoogleIdentity {
  accounts: { oauth2: { initTokenClient(options: {
    client_id: string; scope: string; include_granted_scopes: boolean
    callback(response: TokenResponse): void; error_callback(): void
  }): { requestAccessToken(options: { prompt: 'select_account' }): void } } }
}
const googleWindow = window as Window & { google?: GoogleIdentity }
let googleScript: Promise<void> | undefined

export function loadGoogleIdentity(): Promise<void> {
  if (googleWindow.google?.accounts?.oauth2) return Promise.resolve()
  googleScript ??= new Promise<void>((resolve, reject) => {
    const script = document.createElement('script')
    script.src = 'https://accounts.google.com/gsi/client'
    const failed = () => {
      script.remove()
      googleScript = undefined
      reject(new Error('Google Identity n’est pas accessible.'))
    }
    script.onload = () => googleWindow.google?.accounts?.oauth2 ? resolve() : failed()
    script.onerror = failed
    document.head.append(script)
  })
  return googleScript
}

export function googleToken(): Promise<string> {
  return new Promise((resolve, reject) => {
    const google = googleWindow.google
    if (!google?.accounts?.oauth2) return reject(new Error('La connexion Google n’est pas chargée.'))
    google.accounts.oauth2.initTokenClient({
      client_id: googleWebClientId, scope: driveScope, include_granted_scopes: false,
      callback: result => result.access_token && result.scope?.split(/\s+/).includes(driveScope)
        ? resolve(result.access_token)
        : reject(new Error(`Accès aux fichiers Drive non accordé${result.error ? ` (${result.error})` : ''}.`)),
      error_callback: () => reject(new Error('Fenêtre Google fermée ou bloquée.')),
    }).requestAccessToken({ prompt: 'select_account' })
  })
}

async function driveRequest(token: string, url: string, init?: RequestInit): Promise<Response> {
  const headers = new Headers(init?.headers)
  headers.set('Authorization', `Bearer ${token}`)
  return ensureOk(await fetch(url, { ...init, cache: 'no-store', headers }), 'Google Drive')
}

async function driveFiles<T>(token: string, query: string, fields: string): Promise<T[]> {
  const files: T[] = []
  const seen = new Set<string>()
  let next: string | undefined
  do {
    const params = new URLSearchParams({ q: query,
      fields: `nextPageToken,incompleteSearch,files(${fields})`, pageSize: '100' })
    if (next) params.set('pageToken', next)
    const result = await (await driveRequest(token, `${driveBase}/files?${params}`)).json()
    if (result.incompleteSearch || (result.nextPageToken && seen.has(result.nextPageToken))) throw new Error('Liste Google Drive incomplète.')
    files.push(...(result.files ?? []))
    next = result.nextPageToken
    if (next) seen.add(next)
  } while (next)
  return files
}

export interface DriveFolder { id: string; name: string }

export async function listDriveFolders(token: string): Promise<DriveFolder[]> {
  return driveFiles(token, "mimeType='application/vnd.google-apps.folder' and trashed=false", 'id,name')
}

export function driveFolderId(input: string): string {
  const text = input.trim()
  if (/^[\w-]+$/.test(text)) return text
  const link = URL.canParse(text) ? new URL(text) : null
  const id = link?.protocol === 'https:' && link.hostname === 'drive.google.com'
    ? link.pathname.match(/\/folders\/([\w-]+)\/?$/)?.[1] ??
      (link.pathname === '/open' ? link.searchParams.get('id') : null)
    : null
  if (id && /^[\w-]+$/.test(id)) return id
  throw new Error('Colle le lien du dossier Google Drive, ou son identifiant.')
}

export async function driveProvider(token: string, folderId: string): Promise<StorageProvider> {
  if (!/^[\w-]+$/.test(folderId)) throw new Error('Indique l’identifiant du dossier Google Drive existant.')
  const request = (url: string, init?: RequestInit) => driveRequest(token, url, init)
  const fileUrl = (id: string) => `${driveBase}/files/${encodeURIComponent(id)}`
  const folder = await (await request(`${fileUrl(folderId)}?fields=id,name,mimeType,trashed`)).json()
  if (folder.mimeType !== 'application/vnd.google-apps.folder' || folder.trashed) {
    throw new Error('Ce lien ne désigne pas un dossier Drive accessible.')
  }
  let assetsFolderId: string | undefined
  async function findAssetsFolder(createIfMissing: boolean): Promise<string | undefined> {
    if (assetsFolderId) return assetsFolderId
    const found = await driveFiles<{ id: string; name: string }>(
      token,
      `'${folderId}' in parents and name='${assetFolder}' and mimeType='application/vnd.google-apps.folder' and trashed=false`,
      'id,name',
    )
    if (found[0]?.id) {
      assetsFolderId = found[0].id
      return assetsFolderId
    }
    if (!createIfMissing) return undefined
    const created = await (await request(`${driveBase}/files?fields=id`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json; charset=utf-8' },
      body: JSON.stringify({ name: assetFolder, parents: [folderId], mimeType: 'application/vnd.google-apps.folder' }),
    })).json()
    assetsFolderId = created.id
    return assetsFolderId
  }
  const read = async (entry: RemoteFile) => (await request(`${fileUrl(entry.id)}?alt=media`)).text()
  async function list(): Promise<RemoteFile[]> {
    const files = await driveFiles<RemoteFile & { mimeType: string }>(
      token, `'${folderId}' in parents and trashed=false`, 'id,name,version,mimeType',
    )
    return files.filter(file => !file.mimeType.startsWith('application/vnd.google-apps.'))
  }
  async function readAsset(name: string) {
    if (!imageType(name)) return undefined
    const assetsId = await findAssetsFolder(false)
    if (!assetsId) return undefined
    const safeName = name.replace(/['\\]/g, '\\$&')
    const found = await driveFiles<{ id: string; name: string }>(
      token,
      `'${assetsId}' in parents and name='${safeName}' and trashed=false`,
      'id,name',
    )
    if (!found[0]?.id) return undefined
    return checkedAsset(name, await (await request(`${fileUrl(found[0].id)}?alt=media`)).blob())
  }
  return {
    key: `drive:${folderId}`, label: `Google Drive · ${folder.name}`, list,
    read,
    readAsset,
    async writeAsset(name, blob) {
      const body = await checkedAsset(name, blob)
      const current = await readAsset(name)
      if (current) { await ensureSameAsset(current, body); return }
      const assetsId = await findAssetsFolder(true)
      if (!assetsId) throw new Error('Dossier .plume-assets introuvable sur Google Drive.')
      const metadata = JSON.stringify({ name, parents: [assetsId], mimeType: body.type })
      const form = new FormData()
      form.append('metadata', new Blob([metadata], { type: 'application/json; charset=utf-8' }))
      form.append('file', body, name)
      await request('https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id', {
        method: 'POST',
        body: form,
      })
    },
    async write(name, text, expected) {
      const upload = 'https://www.googleapis.com/upload/drive/v3/files'
      if (expected) {
        const file = expected.file
        const media = await request(`${fileUrl(file.id)}?alt=media`)
        if (await media.text() !== expected.text) throw new Error(changed)
        const current = await (await request(`${fileUrl(file.id)}?fields=id,name,version,parents,trashed`)).json()
        if (current.trashed || current.name !== name || !current.parents?.includes(folderId) ||
            current.version !== file.version) throw new Error(changed)
        const etag = media.headers.get('etag')
        return (await request(`${upload}/${encodeURIComponent(file.id)}?uploadType=media&fields=id,name,version`,
          { method: 'PATCH', headers: { 'Content-Type': 'text/plain; charset=utf-8', ...(etag ? { 'If-Match': etag } : {}) }, body: text })).json()
      }
      const listing = await list()
      if (listing.some(file => file.name === name)) throw new Error(changed)
      const boundary = `plume-${crypto.randomUUID()}`
      const metadata = JSON.stringify({ name, parents: [folderId], mimeType: 'text/plain' })
      const body = `--${boundary}\r\nContent-Type: application/json; charset=utf-8\r\n\r\n${metadata}\r\n--${boundary}\r\nContent-Type: text/plain; charset=utf-8\r\n\r\n${text}\r\n--${boundary}--\r\n`
      return (await request(`${upload}?uploadType=multipart&fields=id,name,version`,
        { method: 'POST', headers: { 'Content-Type': `multipart/related; boundary=${boundary}` }, body })).json()
    },
    async listAssets() {
      const assetsId = await findAssetsFolder(false)
      if (!assetsId) return []
      const files = await driveFiles<{ id: string; name: string }>(token, `'${assetsId}' in parents and trashed=false`, 'id,name')
      return files.map(file => file.name)
    },
    async deleteAsset(name) {
      const assetsId = await findAssetsFolder(false)
      if (!assetsId) return
      const safeName = name.replace(/['\\]/g, '\\$&')
      const found = await driveFiles<{ id: string; name: string }>(
        token, `'${assetsId}' in parents and name='${safeName}' and trashed=false`, 'id,name',
      )
      for (const item of found) {
        await driveRequest(token, fileUrl(item.id), { method: 'DELETE' }).catch(error => {
          if (!(error instanceof Error && error.message.includes('HTTP 404'))) throw error
        })
      }
    },
    async deleteFile(file) {
      await driveRequest(token, fileUrl(file.id), { method: 'DELETE' }).catch(error => {
        if (!(error instanceof Error && error.message.includes('HTTP 404'))) throw error
      })
    },
  }
}

export function folderAccessError(): string | undefined {
  if (isEmbeddedFrame) return 'L’ouverture directe d’un dossier est bloquée dans un cadre intégré. Ouvre Plume Web dans un onglet dédié pour activer l’accès en écriture.'
  if (!window.isSecureContext) return 'Ouvre Plume Web en HTTPS pour choisir un dossier.'
  if (!folderPicker) return 'Ce navigateur ne donne pas accès aux dossiers en écriture. Essaie Chrome ou Edge sur ordinateur.'
}

export async function openComputerFolder(id = 'plume-notes'): Promise<Directory> {
  const available = folderAccessError()
  if (available || !folderPicker) throw new Error(available)
  try {
    const dir = await folderPicker.call(window, { mode: 'readwrite', id })
    await ensureDirectoryWriteAccess(dir)
    return dir
  } catch (error) {
    if (error instanceof DOMException && error.name === 'SecurityError') {
      throw new Error('Chrome bloque le sélecteur. Vérifie que Plume est ouvert directement et que le navigateur autorise l’accès aux fichiers.')
    }
    throw error
  }
}
