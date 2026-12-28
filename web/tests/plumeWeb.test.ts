import assert from 'node:assert/strict'
import { existsSync } from 'node:fs'
import { registerHooks } from 'node:module'
import test from 'node:test'
import { fileURLToPath } from 'node:url'

registerHooks({
  resolve(specifier, context, nextResolve) {
    if (
      context.parentURL?.startsWith('file:') &&
      (specifier.startsWith('./') || specifier.startsWith('../')) &&
      !/\.[a-z]+$/i.test(specifier)
    ) {
      const candidate = new URL(`${specifier}.ts`, context.parentURL)
      if (existsSync(fileURLToPath(candidate))) {
        return nextResolve(`${specifier}.ts`, context)
      }
    }
    if (specifier === 'idb') {
      return { url: 'node-test://idb', shortCircuit: true }
    }
    if (specifier === 'dompurify') {
      return { url: 'node-test://dompurify', shortCircuit: true }
    }
    return nextResolve(specifier, context)
  },
  load(url, context, nextLoad) {
    if (url === 'node-test://idb') {
      return {
        format: 'module',
        shortCircuit: true,
        source: 'export const openDB = async () => ({ get: async () => undefined, put: async () => {}, delete: async () => {}, getAll: async () => [], transaction: () => ({ store: { put: async () => {}, delete: async () => {} }, done: Promise.resolve() }) });',
      }
    }
    if (url === 'node-test://dompurify') {
      return {
        format: 'module',
        shortCircuit: true,
        source: 'export default { addHook: () => {}, sanitize: (html) => html };',
      }
    }
    return nextLoad(url, context)
  },
})

// Minimal browser globals for pure-module tests in Node
const storage = new Map<string, string>()
Object.assign(globalThis, {
  localStorage: {
    getItem: (k: string) => storage.get(k) ?? null,
    setItem: (k: string, v: string) => { storage.set(k, v) },
    removeItem: (k: string) => { storage.delete(k) },
  },
  document: {
    createElement: (tag: string) => {
      if (tag !== 'template') return {}
      let rawHtml = ''
      return {
        set innerHTML(v: string) { rawHtml = v },
        get innerHTML() { return rawHtml },
        get content() {
          const textContent = rawHtml
            .replace(/<br\s*\/?>/gi, '\n')
            .replace(/<\/(p|li|h[1-6]|pre|blockquote)>/gi, '\n')
            .replace(/<[^>]+>/g, '')
            .replace(/&nbsp;/g, ' ')
            .replace(/&amp;/g, '&')
            .replace(/&lt;/g, '<')
            .replace(/&gt;/g, '>')
            .replace(/&quot;/g, '"')
            .replace(/&#39;/g, "'")
          return { textContent }
        },
      }
    },
  },
})

const { language, saveLanguage, tr, local } = await import('../src/locale.ts')
const { builtinTemplatesFor, loadCustomTemplates, saveCustomTemplates } = await import('../src/templates.ts')
const {
  createVaultPassword, verifyVaultPassword, changeVaultPassword,
  encryptWithPassword, decryptWithPassword,
} = await import('../src/vault.ts')

test('Spanish language support switches translations and templates', () => {
  saveLanguage('fr')
  assert.equal(language(), 'fr')
  assert.equal(tr('Paramètres'), 'Paramètres')

  saveLanguage('es')
  assert.equal(language(), 'es')
  assert.equal(tr('Paramètres'), 'Ajustes')
  assert.equal(tr('Corbeille'), 'Papelera')
  assert.equal(tr('Coffre-fort privé'), 'Baúl privado')
  assert.equal(local('FR', 'EN', 'ES'), 'ES')

  const esTemplates = builtinTemplatesFor('es')
  assert.equal(esTemplates.length, 8)
  assert.equal(esTemplates[0].name, 'Acta de reunión')
})

test('Custom templates persist to localStorage cleanly', () => {
  saveCustomTemplates([
    {
      id: 'custom_1',
      name: 'Plantilla personal',
      title: 'Título',
      content: 'Contenido',
      color: 'SAGE',
      tags: ['test'],
      type: 'MARKDOWN',
    },
  ])
  const loaded = loadCustomTemplates()
  assert.equal(loaded.length, 1)
  assert.equal(loaded[0].name, 'Plantilla personal')
  assert.equal(loaded[0].isCustom, true)
})

const { clipboardImageFiles } = await import('../src/images.ts')

test('Vault WebCrypto PBKDF2-SHA256 + AES-256-GCM encryption & password management', async () => {
  await createVaultPassword('secret123')
  assert.equal(await verifyVaultPassword('secret123'), true)
  assert.equal(await verifyVaultPassword('wrongpass'), false)

  const payload = await encryptWithPassword(JSON.stringify({ title: 'Privé', content: 'Donnée secrète' }), 'secret123')
  assert.ok(payload.includes(':'))
  const decrypted = JSON.parse(await decryptWithPassword(payload, 'secret123'))
  assert.equal(decrypted.title, 'Privé')
  assert.equal(decrypted.content, 'Donnée secrète')

  assert.equal(await changeVaultPassword('wrong', 'newpass99'), false)
  assert.equal(await changeVaultPassword('secret123', 'newpass99'), true)
  assert.equal(await verifyVaultPassword('newpass99'), true)
  assert.equal(await verifyVaultPassword('secret123'), false)
})

test('clipboardImageFiles accepts pasted and dropped image files including MIME-less image extensions', () => {
  const png = new File([new Uint8Array([1, 2, 3])], 'shot.png', { type: 'image/png' })
  const txt = new File([new Uint8Array([1, 2, 3])], 'note.txt', { type: 'text/plain' })
  const extOnly = new File([new Uint8Array([1, 2, 3])], 'photo.jpg', { type: '' })

  const transfer = {
    items: [],
    files: [png, txt, extOnly],
  } as unknown as DataTransfer

  const result = clipboardImageFiles(transfer)
  assert.equal(result.length, 2)
  assert.deepEqual(result.map(f => f.name), ['shot.png', 'photo.jpg'])
})

const { simpleSegments, rebuildSimpleState, simpleToMarkdown, markdownToSimpleState } = await import('../src/inlineImages.ts')
const { parseStickyNotesDb, readStickyNotesRtfImages, StickyNotesWalError } = await import('../src/stickyNotes.ts')

test('Simple <-> Markdown conversion preserves inline images once without duplication', () => {
  const filenames = new Set(['img_moto.jpg'])
  const html = '<p><strong>Voici</strong> un selfie</p><p><span data-plume-image="img_moto.jpg">![Image](.plume-assets/img_moto.jpg)</span></p><p>Fin</p>'
  const segs = simpleSegments(html, 'Voici un selfie\n![Image](.plume-assets/img_moto.jpg)\nFin', filenames)
  assert.equal(segs.filter(s => s.filename === 'img_moto.jpg').length, 1)

  const md = simpleToMarkdown(html, 'Voici un selfie\n![Image](.plume-assets/img_moto.jpg)\nFin', filenames)
  assert.equal(md.match(/img_moto\.jpg/g)?.length, 1)

  const backToSimple = markdownToSimpleState(md, filenames)
  assert.equal(backToSimple.content.match(/img_moto\.jpg/g)?.length, 1)
  assert.equal((backToSimple.html ?? '').match(/img_moto\.jpg/g)?.length, 2) // 1 attr + 1 marker text, 1 marker total

  const roundTripSegs = simpleSegments(backToSimple.html, backToSimple.content, filenames)
  assert.equal(roundTripSegs.filter(s => s.filename).length, 1)

  const rebuilt = rebuildSimpleState(roundTripSegs)
  assert.equal(rebuilt.content.match(/img_moto\.jpg/g)?.length, 1)

  const backToMdAgain = simpleToMarkdown(rebuilt.html, rebuilt.content, filenames)
  assert.equal(backToMdAgain.match(/img_moto\.jpg/g)?.length, 1)
})

function encodeVarint(n: number): number[] {
  if (n < 0x80) return [n]
  const bytes: number[] = []
  let v = n
  bytes.unshift(v & 0x7f)
  v = Math.floor(v / 128)
  while (v > 0) {
    bytes.unshift((v & 0x7f) | 0x80)
    v = Math.floor(v / 128)
  }
  return bytes
}

function encodeRecord(cols: (string | number | Uint8Array | null)[]): Uint8Array {
  const te = new TextEncoder()
  const serialTypes: number[] = []
  const body: number[] = []
  for (const col of cols) {
    if (col === null) {
      serialTypes.push(0)
    } else if (typeof col === 'number') {
      serialTypes.push(4)
      const buf = new ArrayBuffer(4)
      new DataView(buf).setInt32(0, col, false)
      body.push(...new Uint8Array(buf))
    } else if (typeof col === 'string') {
      const b = te.encode(col)
      serialTypes.push(b.length * 2 + 13)
      body.push(...b)
    } else {
      serialTypes.push(col.length * 2 + 12)
      body.push(...col)
    }
  }
  const typeBytes = serialTypes.flatMap(encodeVarint)
  let hdrLen = typeBytes.length + 1
  if (hdrLen >= 128) hdrLen = typeBytes.length + encodeVarint(typeBytes.length + 2).length
  return new Uint8Array([...encodeVarint(hdrLen), ...typeBytes, ...body])
}

function makeLeafCell(rowId: number, payload: Uint8Array): Uint8Array {
  return new Uint8Array([...encodeVarint(payload.length), ...encodeVarint(rowId), ...payload])
}

function writeLeafPage(buf: Uint8Array, pageNo: number, pageSize: number, cells: Uint8Array[]) {
  const pageStart = (pageNo - 1) * pageSize
  const hdr = pageNo === 1 ? pageStart + 100 : pageStart
  const view = new DataView(buf.buffer, buf.byteOffset, buf.byteLength)
  buf[hdr] = 0x0d
  view.setUint16(hdr + 3, cells.length, false)
  let writeEnd = pageStart + pageSize
  cells.forEach((cell, idx) => {
    writeEnd -= cell.length
    buf.set(cell, writeEnd)
    view.setUint16(hdr + 8 + idx * 2, writeEnd - pageStart, false)
  })
  view.setUint16(hdr + 5, writeEnd - pageStart, false)
}

test('Simple Sticky Notes RTF & SQLite Notes.db parser filters deleted notes and extracts RTF PNGs', () => {
  const imgs = readStickyNotesRtfImages('{\\rtf1{\\pict\\pngblip 89504e470d0a1a0a}}')
  assert.equal(imgs.length, 1)
  assert.equal(imgs[0].mimeType, 'image/png')
  assert.deepEqual(Array.from(imgs[0].bytes), [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a])

  const pageSize = 4096
  const db = new Uint8Array(pageSize * 2)
  db.set(new TextEncoder().encode('SQLite format 3\0'), 0)
  const dv = new DataView(db.buffer)
  dv.setUint16(16, pageSize, false)
  db[18] = 1
  db[19] = 1
  dv.setUint32(56, 1, false)

  const createSql = 'CREATE TABLE NOTES (ID INTEGER PRIMARY KEY, TITLE TEXT, TEXT TEXT, DATA BLOB, UPDATED INTEGER, DELETED INTEGER)'
  writeLeafPage(db, 1, pageSize, [
    makeLeafCell(1, encodeRecord(['table', 'NOTES', 'NOTES', 2, createSql])),
  ])

  const rtfBlob = new TextEncoder().encode('{\\rtf1{\\pict\\pngblip 89504e47}}')
  writeLeafPage(db, 2, pageSize, [
    makeLeafCell(1, encodeRecord([null, 'Older', 'Hello older', null, 100, 0])),
    makeLeafCell(2, encodeRecord([null, 'Trashed', 'Hidden note', null, 999, 1])),
    makeLeafCell(3, encodeRecord([null, 'Newest', 'Body text', rtfBlob, 500, 0])),
  ])

  const parsed = parseStickyNotesDb(db)
  assert.equal(parsed.length, 2)
  assert.equal(parsed[0].title, 'Newest')
  assert.equal(parsed[0].text, 'Body text')
  assert.equal(parsed[0].images.length, 1)
  assert.deepEqual(Array.from(parsed[0].images[0].bytes), [0x89, 0x50, 0x4e, 0x47])
  assert.equal(parsed[1].title, 'Older')
  assert.equal(parsed[1].images.length, 0)

  const walDb = new Uint8Array(db)
  walDb[18] = 2
  assert.throws(() => parseStickyNotesDb(walDb), StickyNotesWalError)
})

const { noteToRtf } = await import('../src/rtfExport.ts')

test('noteToRtf exports Markdown and Simple HTML notes with formatting and embedded PNG/JPEG images', () => {
  const fakePng = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a])
  const fakeJpeg = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10])

  const mdNote = {
    id: 'md-1',
    title: 'Compte rendu',
    content: '# Réunion\nTexte **gras** et *italique*\n- [x] Validé\n![Image](.plume-assets/shot.png)\nFin',
    html: null,
    type: 'MARKDOWN' as const,
    color: 'SAGE' as const,
    tags: ['travail'],
    pinned: false,
    deleted: false,
    createdAt: 1000,
    updatedAt: 2000,
  }
  const mdRtf = noteToRtf(mdNote, [
    { filename: 'shot.png', mimeType: 'image/png', bytes: fakePng, width: 800, height: 600, displayWidthPercent: 60 },
    { filename: 'extra.jpg', mimeType: 'image/jpeg', bytes: fakeJpeg, width: 640, height: 480, displayWidthPercent: 92 },
  ])
  assert.ok(mdRtf.startsWith('{\\rtf1\\ansi'))
  assert.ok(mdRtf.includes('{\\fonttbl'))
  assert.ok(mdRtf.includes('{\\colortbl'))
  assert.ok(mdRtf.includes('Compte rendu'))
  assert.ok(mdRtf.includes('{\\b gras}'))
  assert.ok(mdRtf.includes('{\\i italique}'))
  assert.ok(mdRtf.includes('\\pict\\pngblip'))
  assert.ok(mdRtf.includes('89504e470d0a1a0a'))
  assert.ok(mdRtf.includes('\\pict\\jpegblip'))
  assert.ok(mdRtf.includes('ffd8ffe00010'))

  const simpleNote = {
    id: 'simple-1',
    title: 'Note Simple',
    content: 'Rouge et jaune\n![Image](.plume-assets/shot.png)',
    html: '<p><span style="color:#c14e22"><strong>Rouge</strong></span> et <mark style="background:#fff176">jaune</mark></p><p><span data-plume-image="shot.png">![Image](.plume-assets/shot.png)</span></p>',
    type: 'SIMPLE' as const,
    color: 'PAPER' as const,
    tags: [],
    pinned: false,
    deleted: false,
    createdAt: 1000,
    updatedAt: 2000,
  }
  const simpleRtf = noteToRtf(simpleNote, [
    { filename: 'shot.png', mimeType: 'image/png', bytes: fakePng, width: 400, height: 300, displayWidthPercent: 75 },
  ])
  assert.ok(simpleRtf.includes('\\red193\\green78\\blue34'))
  assert.ok(simpleRtf.includes('\\highlight'))
  assert.ok(simpleRtf.includes('\\pict\\pngblip'))
})

const {
  linkifyPlainTextToHtml,
  linkifyHtmlTextNodes,
  findMarkdownOrRawLinkAt,
  normalizeUserLinkInput,
  findBareDomainTokenAt,
} = await import('../src/linkUtils.ts')

test('linkUtils linkifies pasted URLs, preview HTML text nodes, and detects links at caret', () => {
  const pasted = linkifyPlainTextToHtml('Regarde https://plume.example/path?a=1&b=2.\nMerci!')
  assert.ok(pasted.includes('<a href="https://plume.example/path?a=1&amp;b=2" target="_blank" rel="noopener noreferrer">'))
  assert.ok(pasted.includes('.<br>Merci!'))

  const htmlIn = '<p>Texte https://example.org/hello, puis <a href="https://keep.me">https://keep.me</a> et <code>https://ignore.code</code></p>'
  const htmlOut = linkifyHtmlTextNodes(htmlIn)
  assert.ok(htmlOut.includes('<a href="https://example.org/hello" target="_blank" rel="noopener noreferrer">https://example.org/hello</a>, puis'))
  assert.ok(htmlOut.includes('<a href="https://keep.me">https://keep.me</a>'))
  assert.ok(htmlOut.includes('<code>https://ignore.code</code>'))

  const md = 'Voir [Doc](https://docs.example) et ![Photo](.plume-assets/a.png) puis https://bare.site/test!'
  const mdLink = findMarkdownOrRawLinkAt(md, 8, true)
  assert.equal(mdLink?.label, 'Doc')
  assert.equal(mdLink?.href, 'https://docs.example')

  assert.equal(findMarkdownOrRawLinkAt(md, md.indexOf('Photo') + 1, true), null)

  const rawLink = findMarkdownOrRawLinkAt(md, md.indexOf('bare.site') + 2, true)
  assert.equal(rawLink?.href, 'https://bare.site/test')
})

test('linkUtils normalizes bare domains like google.com and resolves domain tokens at caret', () => {
  assert.equal(normalizeUserLinkInput('google.com'), 'https://google.com')
  assert.equal(normalizeUserLinkInput('www.plume.app/notes'), 'https://www.plume.app/notes')
  assert.equal(normalizeUserLinkInput('https://example.org'), 'https://example.org')
  assert.equal(normalizeUserLinkInput('not a link'), null)

  const sentence = 'Chercher sur google.com/maps, merci'
  const token = findBareDomainTokenAt(sentence, sentence.indexOf('google.com') + 4)
  assert.equal(token?.label, 'google.com/maps')
  assert.equal(token?.href, 'https://google.com/maps')
  assert.equal(findBareDomainTokenAt(sentence, 2), null)
})

const { cleanMarkdownExcerpt } = await import('../src/notes.ts')
const {
  extractHeadings,
  buildInternalPlumeLink,
  parseInternalPlumeLink,
  parseGfmTableAt,
  serializeGfmTable,
  applyMarkdownListEnter,
} = await import('../src/editorExtras.ts')

test('cleanMarkdownExcerpt strips Markdown syntax while preserving readable text', () => {
  const raw = '# Titre\n**Gras**, ~~barré~~, ==fluo== et `code`\n- [ ] Faire\n- [x] Fait\n[Note liée](plume://note/id-1#sec)\nA&nbsp;&amp;&nbsp;B'
  const cleaned = cleanMarkdownExcerpt(raw)
  assert.ok(!cleaned.includes('# '))
  assert.ok(!cleaned.includes('**'))
  assert.ok(!cleaned.includes('~~'))
  assert.ok(!cleaned.includes('=='))
  assert.ok(!cleaned.includes('`'))
  assert.ok(!cleaned.includes('plume://'))
  assert.ok(!cleaned.includes('&nbsp;'))
  assert.ok(cleaned.includes('Titre'))
  assert.ok(cleaned.includes('Gras'))
  assert.ok(cleaned.includes('☐ Faire'))
  assert.ok(cleaned.includes('☑ Fait'))
  assert.ok(cleaned.includes('Note liée'))
  assert.ok(cleaned.includes('A & B'))
})

test('editorExtras handles heading deduplication, internal links, GFM tables, and list Enter continuation', () => {
  const md = '# Intro\n## Section test\n```\n# Ignoré\n```\n## Section test'
  const headings = extractHeadings(md)
  assert.deepEqual(headings.map(h => h.slug), ['intro', 'section-test', 'section-test-2'])

  const link = buildInternalPlumeLink('uuid-99', 'section-test-2')
  assert.equal(link, 'plume://note/uuid-99#section-test-2')
  assert.deepEqual(parseInternalPlumeLink(link), { noteId: 'uuid-99', slug: 'section-test-2' })
  assert.equal(normalizeUserLinkInput(link), link)

  const doc = 'Début\n| Col 1 | Col 2 |\n| --- | --- |\n| A | B\\|C |\nFin'
  const table = parseGfmTableAt(doc, doc.indexOf('Col 1') + 2)
  assert.ok(table)
  assert.deepEqual(table.rows, [['Col 1', 'Col 2'], ['A', 'B|C']])
  assert.equal(serializeGfmTable(table.rows), '| Col 1 | Col 2 |\n| --- | --- |\n| A | B\\|C |')

  const bulletCont = applyMarkdownListEnter('  - Item 1', 10)
  assert.deepEqual(bulletCont, { text: '  - Item 1\n  - ', caret: 15 })

  const numCont = applyMarkdownListEnter('1. Un', 5)
  assert.deepEqual(numCont, { text: '1. Un\n2. ', caret: 9 })

  const exitEmpty = applyMarkdownListEnter('- Item\n- ', 9)
  assert.deepEqual(exitEmpty, { text: '- Item\n', caret: 7 })

  const emptyTableMd = serializeGfmTable([['', '', ''], ['', '', ''], ['', '', '']])
  const emptyDoc = `Début\n${emptyTableMd}\nFin`
  const emptyParsed = parseGfmTableAt(emptyDoc, emptyDoc.indexOf('---'))
  assert.ok(emptyParsed)
  assert.equal(emptyParsed.rows.length, 3)
  assert.deepEqual(emptyParsed.rows, [['', '', ''], ['', '', ''], ['', '', '']])
  assert.equal(emptyDoc.slice(emptyParsed.end).trim(), 'Fin')
})




