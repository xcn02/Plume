import { openDB, type DBSchema } from 'idb'
import type { Directory } from './providers'

interface SourcesDb extends DBSchema {
  sources: { key: 'markor' | 'sticky'; value: Directory | FileSystemFileHandle | File }
}
const db = openDB<SourcesDb>('plume-linked-sources', 1, {
  upgrade: database => database.createObjectStore('sources'),
})
export const linkedSource = async (key: 'markor' | 'sticky') => (await db).get('sources', key)
export const rememberSource = async (key: 'markor' | 'sticky', value: SourcesDb['sources']['value']) =>
  (await db).put('sources', value, key)
export const forgetSource = async (key: 'markor' | 'sticky') => (await db).delete('sources', key)

type PermissionHandle = FileSystemHandle & {
  requestPermission?: (options: { mode: 'read' | 'readwrite' }) => Promise<PermissionState>
  queryPermission?: (options: { mode: 'read' | 'readwrite' }) => Promise<PermissionState>
}
export async function grantSource(handle: PermissionHandle, mode: 'read' | 'readwrite') {
  if (await handle.queryPermission?.({ mode }) === 'granted') return
  if (await handle.requestPermission?.({ mode }) === 'denied') throw new Error('Autorisation du fichier refusée.')
}

export async function writeLinkedFile(
  handle: FileSystemFileHandle, snapshot: (file: File) => Promise<boolean>, contents: Blob | string,
) {
  const options: FileSystemCreateWritableOptions & { mode: 'exclusive' } = { mode: 'exclusive' }
  const writer = await handle.createWritable(options)
  try {
    if (!await snapshot(await handle.getFile())) throw new Error('Le fichier a changé. Actualise la source avant de réessayer.')
    await writer.write(contents)
    if (!await snapshot(await handle.getFile())) throw new Error('Le fichier a changé. Actualise la source avant de réessayer.')
    await writer.close()
  } catch (error) {
    await writer.abort().catch(() => undefined)
    throw error
  }
}
