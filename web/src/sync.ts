import { documentToPlainText } from './blockDocument'
import { imageMetadata, isSupportedAsset, mergedImageMetadata, withoutBlob } from './images'
import { androidColor, hash, noteDocument, noteMarkdown, readFiles, type IndexedNote, type Note, type NoteConnection } from './notes'
import { indexName, isNoteFile, type RemoteFile, type StorageProvider } from './providers'

interface Snapshot {
  file: RemoteFile
  text: string
  digest: string
  entry?: IndexedNote
  metadataHash: string
  uuid?: string
}
const uuidPattern = /^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i
const fingerprint = (note: Note) => {
  const fields: unknown[] = [
    note.title,
    note.document ?? note.content,
    note.type,
    note.color,
    note.tags,
    note.pinned,
    note.archived === true,
    note.paperSize,
    note.fontStyle,
  ]
  if (note.images?.length || note.readOnly) fields.push(note.images?.map(withoutBlob) ?? [], note.readOnly === true)
  return hash(JSON.stringify(fields))
}
const entryHash = (entry?: IndexedNote) => hash(JSON.stringify(Object.entries(entry ?? {}).filter(([, value]) => value !== undefined).sort(([a], [b]) => a.localeCompare(b))))

async function snapshots(provider: StorageProvider) {
  const files = (await provider.list()).filter(file => isNoteFile(file.name) || file.name === indexName)
  const names = new Set(files.map(file => file.name))
  if (names.size !== files.length) throw new Error('Noms de fichiers identiques dans le stockage. Aucun fichier n’a été modifié.')
  const index = files.find(file => file.name === indexName)
  const indexText = index ? await provider.read(index) : undefined
  const root = !indexText || !indexText.trim() ? { version: 4, notes: [] } : JSON.parse(indexText)
  if (!Array.isArray(root?.notes)) throw new Error('L’index Plume est illisible.')
  const entries = new Map<string, IndexedNote>()
  const unkeyed: unknown[] = []
  for (const entry of root.notes as IndexedNote[]) {
    if (!entry?.filename) { unkeyed.push(entry); continue }
    if (entries.has(entry.filename)) throw new Error('Deux métadonnées désignent le même fichier.')
    entries.set(entry.filename, entry)
  }
  const remote: Snapshot[] = []
  // Read before performing any write. Provider or index failures leave all files in place.
  for (const file of files) {
    if (!isNoteFile(file.name)) continue
    const entry = entries.get(file.name)
    if (entry?.isVaulted) continue
    const text = await provider.read(file)
    const stem = file.name.replace(/\.[^.]+$/, '')
    const uuid = entry?.id || (uuidPattern.test(stem) ? stem : undefined)
    if (uuid && remote.some(item => item.uuid === uuid)) throw new Error('Plusieurs fichiers désignent la même note.')
    remote.push({ file, text, digest: await hash(text), entry, metadataHash: await entryHash(entry), uuid })
  }
  return { remote, index, indexText, root, entries, unkeyed }
}

function serialize(note: Note, name: string) {
  const markdown = /\.(md|markdown)$/i.test(name)
  const title = note.title.trim()
  const doc = noteDocument(note)
  const body = markdown ? noteMarkdown(note) : documentToPlainText(doc)
  if (!title) return body
  if (markdown && body.trimStart().startsWith('# ')) return body
  return `${markdown ? '# ' : ''}${title}\n\n${body}`
}

async function loadAssets(provider: StorageProvider, note: Note, previous?: Note): Promise<Note> {
  if (!note.images?.length) return note
  const images = await Promise.all(note.images.map(async image => {
    const cached = previous?.images?.find(old => old.filename === image.filename)
    const companionBlob = image.companionFilename
      ? (image.companionBlob ?? cached?.companionBlob ?? await provider.readAsset?.(image.companionFilename))
      : undefined
    return {
      ...image,
      blob: image.blob ?? cached?.blob ?? await provider.readAsset?.(image.filename),
      ...(companionBlob ? { companionBlob } : {}),
    }
  }))
  return { ...note, images }
}

async function fromRemote(snapshot: Snapshot, existing: Note[]) {
  const files = [new File([snapshot.text], snapshot.file.name)]
  if (snapshot.entry) files.push(new File([JSON.stringify({ notes: [snapshot.entry] })], indexName))
  const result = await readFiles(files, [])
  const note = result.created[0]
  if (!note) throw new Error('Le fichier synchronisé n’est pas lisible.')
  if (existing.some(item => item.id === note.id)) note.id = crypto.randomUUID()
  return note
}

export type ConflictChoice = { noteId: string; contentHash: string; entryHash: string; localHash: string; choice: 'local' | 'remote' | 'both' }
export async function previewStorageConflict(provider: StorageProvider, note: Note) {
  const { remote } = await snapshots(provider)
  const item = remote.find(entry => entry.file.id === note.connection?.remoteId || entry.uuid && entry.uuid === note.connection?.uuid)
  if (!item) throw new Error('Le fichier distant n’est plus visible.')
  return { text: item.text, version: { noteId: note.id, contentHash: item.digest, entryHash: item.metadataHash, localHash: await fingerprint(note) } }
}

export type ConflictStrategy = 'ask' | 'remote' | 'local'

export async function syncStorage(
  provider: StorageProvider,
  notes: Note[],
  resolution?: ConflictChoice,
  conflictStrategy: ConflictStrategy = 'ask',
) {
  const { remote, index, indexText, root, entries, unkeyed } = await snapshots(provider)
  const claimed = new Set<string>()
  const local = notes.filter(note => !note.vaulted && note.connection?.storage === provider.key)
  const updated: Note[] = []
  const pendingIndex: IndexedNote[] = []
  let indexDirty = false
  let sent = 0, received = 0, issues = 0
  let resolved = false
  let unmatchedMissing = false
  for (const note of local) {
    const binding = note.connection!
    let item = remote.find(entry => entry.file.id === binding.remoteId ||
      (binding.uuid && binding.uuid === entry.uuid) ||
      (!binding.remoteId && entry.uuid === note.id))
    if (item) {
      if (claimed.has(item.file.id)) throw new Error('Plusieurs notes locales désignent le même fichier.')
      claimed.add(item.file.id)
    }
    if (resolution && resolution.noteId !== note.id) continue
    if (note.deleted) {
      if (item && provider.deleteFile) {
        const remoteModified = Boolean(binding.remoteId && (item.digest !== binding.contentHash || item.metadataHash !== binding.entryHash))
        if (remoteModified && conflictStrategy === 'ask' && !resolution) {
          issues++
          updated.push({ ...note, connection: { ...binding, issue: 'Versions Web et distante différentes.' } })
          continue
        }
        if (resolution?.choice === 'remote' || (remoteModified && conflictStrategy === 'remote' && !resolution)) {
          const restored = await loadAssets(provider, { ...await fromRemote(item, []), id: note.id, deleted: false }, note)
          received++
          if (resolution) resolved = true
          updated.push({
            ...restored,
            connection: {
              storage: provider.key, remoteId: item.file.id, filename: item.file.name, uuid: item.uuid ?? binding.uuid,
              contentHash: item.digest, entryHash: item.metadataHash, localHash: await fingerprint(restored),
            },
          })
          continue
        }
        await provider.deleteFile(item.file)
        if (entries.delete(item.file.name)) indexDirty = true
        for (const [name, old] of entries) if (old.id === note.id) { entries.delete(name); indexDirty = true }
        sent++
        if (resolution) resolved = true
      } else {
        for (const [name, old] of entries) {
          if (old.id === note.id || name === binding.filename) { entries.delete(name); indexDirty = true }
        }
      }
      if (binding.remoteId || binding.filename || binding.issue) {
        updated.push({ ...note, connection: { storage: provider.key } })
      }
      continue
    }
    const localHash = await fingerprint(note)
    const established = Boolean(binding.remoteId)
    let issue: string | undefined
    if (established && !item) {
      issue = 'Fichier distant absent ou inaccessible. La copie a été conservée.'
      unmatchedMissing = true
    }
    let localChanged = localHash !== binding.localHash
    let remoteChanged = item && (item.digest !== binding.contentHash || item.metadataHash !== binding.entryHash)
    if (resolution) {
      if (!item || item.digest !== resolution.contentHash || item.metadataHash !== resolution.entryHash ||
          localHash !== resolution.localHash) throw new Error('Une version a changé depuis la comparaison.')
      localChanged = resolution.choice === 'local'
      remoteChanged = resolution.choice === 'remote'
      resolved = true
    }
    let published: IndexedNote | undefined
    try {
      if (!issue && localChanged) {
        const name = item?.file.name ?? `${note.id}.md`
        const text = serialize(note, name)
        const digest = await hash(text)
        const hasConflict = Boolean(remoteChanged && item && (digest !== item.digest ||
          (established && item.metadataHash !== binding.entryHash)))
        if (hasConflict && conflictStrategy === 'remote' && !resolution) {
          localChanged = false
        } else if (hasConflict && conflictStrategy === 'ask' && !resolution) {
          issue = 'Versions Web et distante différentes.'
        } else {
          const previous = item?.entry
          const doc = noteDocument(note)
          published = {
            ...previous,
            id: item?.uuid ?? binding.uuid ?? note.id,
            filename: name,
            title: note.title,
            type: note.type,
            color: androidColor(note.color),
            tagsCsv: note.tags.join(','),
            isPinned: note.pinned,
            isArchived: note.archived === true,
            isVaulted: false,
            createdAt: note.createdAt,
            updatedAt: note.updatedAt,
            isReadOnly: note.readOnly === true,
            attachmentsJson: note.images === undefined ? previous?.attachmentsJson :
              mergedImageMetadata(note.images, previous?.attachmentsJson),
            webTextSize: note.paperSize,
            fontStyleOverride: note.fontStyle ?? previous?.fontStyleOverride,
            fontSizeOverride: note.paperSize === undefined ? previous?.fontSizeOverride :
              note.paperSize < 16 ? 'SMALL' : note.paperSize === 16 ? 'MEDIUM' : 'LARGE',
            documentJson: JSON.stringify(doc),
            schemaVersion: doc.schemaVersion,
          }
          const prevImages = imageMetadata(previous?.attachmentsJson)
          const existingNames = new Set(prevImages.flatMap(image => image.companionFilename ? [image.filename, image.companionFilename] : [image.filename]))
          for (const asset of note.images ?? []) {
            if (!existingNames.has(asset.filename)) {
              if (!provider.writeAsset || !asset.blob) throw new Error('Image indisponible pour ce stockage.')
              await provider.writeAsset(asset.filename, asset.blob)
            }
            if (asset.companionFilename && !existingNames.has(asset.companionFilename) && asset.companionBlob) {
              if (!provider.writeAsset) throw new Error('Image indisponible pour ce stockage.')
              await provider.writeAsset(asset.companionFilename, asset.companionBlob)
            }
          }
          const target = item?.text === text ? item.file : await provider.write(name, text,
            item ? { file: item.file, text: item.text } : undefined)
          item = { file: target, text, digest, entry: published, metadataHash: await entryHash(published), uuid: published.id }
          pendingIndex.push(published)
          sent++
        }
      }
    } catch (error) {
      if (error instanceof Error && error.message === 'Image indisponible pour ce stockage.') issue = error.message
      else throw error
    }
    if (issue) {
      issues++
      updated.push({ ...note, connection: { ...binding, issue } })
      continue
    }
    if (!item) continue
    const pulled = !localChanged && remoteChanged
    const next = await loadAssets(provider, pulled ? { ...await fromRemote(item, []), id: note.id } : note, note)
    if (pulled) received++
    const connection: NoteConnection = {
      storage: provider.key, remoteId: item.file.id, filename: item.file.name, uuid: item.uuid ?? binding.uuid,
      contentHash: item.digest, entryHash: item.metadataHash, localHash: await fingerprint(next),
    }
    updated.push({ ...next, connection })
  }

  if (resolution && !resolved) throw new Error('Ce conflit n’est plus disponible.')
  if (!resolution) for (const item of remote) {
    if (claimed.has(item.file.id) || (unmatchedMissing && !item.uuid)) continue
    const note = await loadAssets(provider, await fromRemote(item, [...notes, ...updated]))
    updated.push({ ...note, connection: { storage: provider.key, remoteId: item.file.id, filename: item.file.name,
      uuid: item.uuid, contentHash: item.digest, entryHash: item.metadataHash, localHash: await fingerprint(note) } })
    received++
  }
  if (pendingIndex.length || indexDirty) {
    for (const entry of pendingIndex) {
      let existingNewer: IndexedNote | undefined
      for (const [name, old] of entries) {
        if (old.id && entry.id && old.id === entry.id) {
          if ((old.updatedAt ?? 0) > (entry.updatedAt ?? 0)) {
            existingNewer = old
          } else if (name !== entry.filename) {
            entries.delete(name)
          }
        }
      }
      if (existingNewer) {
        entries.set(existingNewer.filename!, { ...entry, ...existingNewer })
      } else {
        entries.set(entry.filename!, entry)
      }
    }
    const next = JSON.stringify({ ...root, version: Math.max(Number(root?.version) || 0, 4), notes: [...unkeyed, ...entries.values()] }, null, 2)
    if (next !== indexText && (index || entries.size > 0 || unkeyed.length > 0)) {
      await provider.write(indexName, next, index && indexText !== undefined ? { file: index, text: indexText } : undefined)
    }
  }
  if (!resolution && provider.listAssets && provider.deleteAsset) {
    const activeAssets = new Set<string>()
    for (const note of updated) {
      if (note.deleted) continue
      for (const img of note.images ?? []) {
        activeAssets.add(img.filename)
        if (img.companionFilename) activeAssets.add(img.companionFilename)
      }
    }
    for (const entry of entries.values()) {
      if (!entry.isVaulted || !entry.attachmentsJson) continue
      try {
        const parsed: unknown = JSON.parse(entry.attachmentsJson)
        if (Array.isArray(parsed)) {
          for (const item of parsed) {
            if (item && typeof item === 'object') {
              if ('filename' in item && typeof item.filename === 'string') activeAssets.add(item.filename)
              if ('companionFilename' in item && typeof item.companionFilename === 'string') activeAssets.add(item.companionFilename)
            }
          }
        }
      } catch { /* ignore malformed vaulted metadata */ }
    }
    const remoteAssetNames = await provider.listAssets().catch(() => [])
    for (const name of remoteAssetNames) {
      if (isSupportedAsset(name) && !activeAssets.has(name)) {
        await provider.deleteAsset(name).catch(() => undefined)
      }
    }
  }
  return { notes: updated, sent, received, issues }
}
