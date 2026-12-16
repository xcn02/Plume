import { parseStickyNotesDb, StickyNotesWalError } from './stickyNotes'

self.onmessage = ({ data }: MessageEvent<ArrayBuffer>) => {
  try {
    const notes = parseStickyNotesDb(data)
    const transfer = notes.flatMap(note => note.images.map(image => image.bytes.buffer))
    self.postMessage({ notes }, { transfer })
  } catch (error) {
    self.postMessage({ wal: error instanceof StickyNotesWalError })
  }
}
