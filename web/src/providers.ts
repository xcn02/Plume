export type RemoteFile = { id: string; name: string; version?: string; etag?: string }
export interface StorageProvider {
  key: string
  label: string
  list(): Promise<RemoteFile[]>
  read(file: RemoteFile): Promise<string>
  write(name: string, text: string, expected?: { file: RemoteFile; text: string }): Promise<RemoteFile>
}

export type Directory = FileSystemDirectoryHandle & {
  values(): AsyncIterable<FileSystemHandle>
  requestPermission(options: { mode: 'readwrite' }): Promise<PermissionState>
}
export const folderPicker = (window as Window & {
  showDirectoryPicker?: (options: { mode: 'readwrite'; id: string }) => Promise<Directory>
}).showDirectoryPicker
export const isNoteFile = (name: string) => /\.(md|markdown|txt)$/i.test(name)
export const indexName = '.plume-index.json'
const changed = 'Le fichier distant a changé. Relance la synchronisation.'

export function directoryProvider(directory: Directory, key: string): StorageProvider {
  const read = async (file: RemoteFile) => (await (await directory.getFileHandle(file.name)).getFile()).text()
  return {
    key, label: directory.name,
    async list() {
      const result = []
      for await (const entry of directory.values()) {
        if (entry.kind === 'file') result.push({ id: entry.name, name: entry.name })
      }
      return result
    },
    read,
    async write(name, text, expected) {
      let handle: FileSystemFileHandle | undefined
      try { handle = await directory.getFileHandle(name) } catch (error) {
        if (!(error instanceof DOMException) || error.name !== 'NotFoundError') throw error
      }
      if (expected ? !handle || await read(expected.file) !== expected.text : handle) throw new Error(changed)
      handle ??= await directory.getFileHandle(name, { create: true })
      const writer = await handle.createWritable()
      try {
        await writer.write(text)
        await writer.close()
      } catch (error) {
        await writer.abort().catch(() => undefined)
        throw error
      }
      return { id: name, name }
    },
  }
}

function ensureOk(response: Response, provider: string) {
  if (!response.ok) throw new Error(response.status === 412 ? changed :
    `${provider} : HTTP ${response.status}.${[401, 403].includes(response.status) ? ' Vérifie les droits ou reconnecte le compte.' : ''}`)
  return response
}

export function webDavProvider(address: string, username: string, password: string): StorageProvider {
  const base = new URL(address)
  if (base.protocol !== 'https:' || base.username || base.password || base.search || base.hash) {
    throw new Error('Indique l’adresse HTTPS du dossier WebDAV, sans identifiants dans l’adresse.')
  }
  base.pathname = base.pathname.replace(/\/*$/, '/')
  const authorization = `Basic ${btoa(Array.from(new TextEncoder().encode(`${username}:${password}`), byte => String.fromCharCode(byte)).join(''))}`
  const request = async (url: URL, init: RequestInit = {}) => {
    const headers = new Headers(init.headers)
    headers.set('Authorization', authorization)
    let response: Response
    try { response = await fetch(url, { ...init, headers, cache: 'no-store', redirect: 'error' }) }
    catch { throw new Error('WebDAV est inaccessible depuis ce navigateur. Vérifie l’URL, HTTPS et les autorisations CORS du serveur.') }
    return ensureOk(response, 'WebDAV')
  }
  const url = (name: string) => new URL(encodeURIComponent(name), base)
  return {
    key: `dav:${base.href}:${username}`, label: `WebDAV · ${base.hostname}`,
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
  }
}

type TokenResponse = { access_token?: string; error?: string; expires_in?: number }
interface GoogleIdentity {
  accounts: { oauth2: { initTokenClient(options: {
    client_id: string; scope: string; callback(response: TokenResponse): void; error_callback(): void
  }): { requestAccessToken(): void } } }
}
const googleWindow = window as Window & { google?: GoogleIdentity }

export function loadGoogleIdentity(): Promise<void> {
  if (googleWindow.google) return Promise.resolve()
  return new Promise((resolve, reject) => {
    const script = document.createElement('script')
    script.src = 'https://accounts.google.com/gsi/client'
    script.onload = () => resolve()
    script.onerror = () => { script.remove(); reject(new Error('Google Identity n’est pas accessible.')) }
    document.head.append(script)
  })
}

export function googleToken(clientId: string): Promise<string> {
  return new Promise((resolve, reject) => {
    const google = googleWindow.google
    if (!google) return reject(new Error('Prépare d’abord la connexion Google.'))
    google.accounts.oauth2.initTokenClient({
      client_id: clientId, scope: 'https://www.googleapis.com/auth/drive.file',
      callback: result => result.access_token ? resolve(result.access_token) :
        reject(new Error(`Autorisation Google Drive refusée${result.error ? ` (${result.error})` : ''}.`)),
      error_callback: () => reject(new Error('Fenêtre Google fermée ou bloquée.')),
    }).requestAccessToken()
  })
}

export async function driveProvider(token: string, folderId: string): Promise<StorageProvider> {
  if (!/^[\w-]+$/.test(folderId)) throw new Error('Indique l’identifiant du dossier Google Drive existant.')
  const base = 'https://www.googleapis.com/drive/v3'
  const headers = { Authorization: `Bearer ${token}` }
  const request = async (url: string, init?: RequestInit) =>
    ensureOk(await fetch(url, { ...init, cache: 'no-store', headers: { ...headers, ...init?.headers } }), 'Google Drive')
  const fileUrl = (id: string) => `${base}/files/${encodeURIComponent(id)}`
  const folder = await (await request(`${fileUrl(folderId)}?fields=id,name,mimeType,trashed`)).json()
  if (folder.mimeType !== 'application/vnd.google-apps.folder' || folder.trashed) {
    throw new Error('Ce lien ne désigne pas un dossier Drive accessible.')
  }
  const read = async (entry: RemoteFile) => (await request(`${fileUrl(entry.id)}?alt=media`)).text()
  async function list(): Promise<RemoteFile[]> {
      const files: RemoteFile[] = []
      const seen = new Set<string>()
      let next: string | undefined
      do {
        const params = new URLSearchParams({ q: `'${folderId}' in parents and trashed=false`,
          fields: 'nextPageToken,incompleteSearch,files(id,name,version,mimeType)', pageSize: '100' })
        if (next) params.set('pageToken', next)
        const result = await (await request(`${base}/files?${params}`)).json()
        if (result.incompleteSearch || (result.nextPageToken && seen.has(result.nextPageToken))) throw new Error('Liste Google Drive incomplète.')
        files.push(...(result.files ?? []).filter((entry: { mimeType: string }) => !entry.mimeType.startsWith('application/vnd.google-apps.')))
        next = result.nextPageToken
        if (next) seen.add(next)
      } while (next)
      return files
    }
  return {
    key: `drive:${folderId}`, label: `Google Drive · ${folder.name}`, list,
    read,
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
  }
}
