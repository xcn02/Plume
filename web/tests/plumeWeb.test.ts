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
    if (specifier === 'marked') {
      return { url: 'node-test://marked', shortCircuit: true }
    }
    if (specifier === 'turndown') {
      return { url: 'node-test://turndown', shortCircuit: true }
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
    if (url === 'node-test://marked') {
      return {
        format: 'module',
        shortCircuit: true,
        source: 'export const marked = { parse: (md) => md };',
      }
    }
    if (url === 'node-test://turndown') {
      return {
        format: 'module',
        shortCircuit: true,
        source: 'export default class TurndownService { keep() {} addRule() {} turndown(html) { return html } }',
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
const { argbToCss, cssToArgb, decodeDrawing, encodeDrawing } = await import('../src/drawing.ts')
const { drawingDataType, imageMetadata } = await import('../src/images.ts')
const {
  addTaskToDocument, deleteTaskFromDocument, extractTargetNotes, extractTasks,
  renameTaskInDocument, toggleTaskInDocument,
} = await import('../src/tasks.ts')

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
  extractHeadingsFromHtml,
  extractNoteHeadings,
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

  const htmlHeadings = extractHeadingsFromHtml('<h1>Intro</h1><p>Corps</p><h2>Sous titre</h2><h2>Sous titre</h2>')
  assert.deepEqual(htmlHeadings.map(h => h.slug), ['intro', 'sous-titre', 'sous-titre-2'])
  assert.deepEqual(htmlHeadings.map(h => h.level), [1, 2, 2])

  const simpleHeadings = extractNoteHeadings({
    type: 'SIMPLE',
    content: 'Intro\nSous titre',
    html: '<h1>Intro</h1><h3>Sous titre</h3>',
  })
  assert.deepEqual(simpleHeadings.map(h => h.slug), ['intro', 'sous-titre'])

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

const {
  PLUME_DOCUMENT_SCHEMA_VERSION,
  markdownToDocument,
  documentToMarkdown,
  documentToPlainText,
  documentToPreviewHtml,
  extractDocumentHeadings,
  resolveBlockIdInDocument,
} = await import('../src/blockDocument.ts')
const { audioType, assetType, isSupportedAsset } = await import('../src/images.ts')

test('blockDocument preserves schema v1, heading UUIDs across markdown roundtrip, callouts, tables, and audio', () => {
  const md = [
    '# Introduction',
    '',
    '> [!WARNING]',
    '> Vérifier la **syntaxe** avant export',
    '',
    '| Col A | Col B |',
    '| --- | --- |',
    '| Valeur 1 | Valeur 2 |',
    '',
    '- [x] Terminé',
    '- [ ] En cours',
    '',
    '[🎵 Mémo vocal](.plume-assets/memo.m4a)',
  ].join('\n')

  const doc = markdownToDocument(md, undefined, [
    { id: 'aud-att-1', filename: 'memo.m4a', durationMs: 14_500 },
  ])
  assert.equal(doc.schemaVersion, PLUME_DOCUMENT_SCHEMA_VERSION)
  const headings = extractDocumentHeadings(doc)
  assert.equal(headings.length, 1)
  const introId = headings[0].blockId
  assert.ok(introId.length > 0)

  const roundtripMd = documentToMarkdown(doc)
  assert.ok(roundtripMd.includes('> [!WARNING]'))
  assert.ok(roundtripMd.includes('[🎵 Mémo vocal](.plume-assets/memo.m4a)'))

  // Re-parse with existingDoc preserves heading UUID even when moved/reordered
  const reorderedMd = `Paragraphe ajouté en haut\n\n${roundtripMd}`
  const reparsed = markdownToDocument(reorderedMd, doc)
  const reparsedHeadings = extractDocumentHeadings(reparsed)
  assert.equal(reparsedHeadings.length, 1)
  assert.equal(reparsedHeadings[0].blockId, introId)

  assert.equal(resolveBlockIdInDocument(reparsed, introId), introId)
  assert.equal(resolveBlockIdInDocument(reparsed, 'introduction'), introId)
  assert.equal(resolveBlockIdInDocument(reparsed, 'missing-block-uuid'), undefined)

  const noteHeadings = extractNoteHeadings({
    type: 'MARKDOWN',
    content: '',
    document: reparsed,
  })
  assert.equal(noteHeadings.length, 1)
  assert.equal(noteHeadings[0].blockId, introId)
  assert.equal(noteHeadings[0].slug, introId)

  const plain = documentToPlainText(reparsed)
  assert.ok(plain.includes('☑ Terminé'))
  assert.ok(plain.includes('☐ En cours'))
  assert.ok(plain.includes('🎵 Mémo vocal'))

  const previewHtml = documentToPreviewHtml(reparsed, { 'memo.m4a': 'blob:audio-1' })
  assert.ok(previewHtml.includes(`id="plume-sec-${introId}"`))
  assert.ok(previewHtml.includes('plume-callout-warning'))
  assert.ok(previewHtml.includes('<audio controls src="blob:audio-1"></audio>'))
})

test('images audio & asset MIME helpers recognize audio alongside image assets', () => {
  assert.equal(audioType('note.m4a'), 'audio/mp4')
  assert.equal(audioType('voice.mp3'), 'audio/mpeg')
  assert.equal(audioType('photo.png'), undefined)
  assert.equal(assetType('voice.ogg'), 'audio/ogg')
  assert.equal(assetType('shot.webp'), 'image/webp')
  assert.equal(isSupportedAsset('clip.wav'), true)
  assert.equal(isSupportedAsset('script.exe'), false)
})

test('noteToRtf exports structured PlumeDocument blocks with inline colors and highlights', () => {
  const doc = {
    schemaVersion: 1,
    blocks: [
      {
        id: 'b-h1',
        type: 'heading' as const,
        level: 1,
        runs: [{ text: 'Bloc Structuré' }],
      },
      {
        id: 'b-p1',
        type: 'paragraph' as const,
        runs: [
          { text: 'Mot ', marks: { bold: true, textColor: '#c14e22' } },
          { text: 'important', marks: { highlightColor: '#fff176' } },
        ],
      },
    ],
  }
  const rtf = noteToRtf({
    title: 'Document JSON',
    content: documentToPlainText(doc),
    html: null,
    type: 'MARKDOWN',
    color: 'PAPER',
    tags: [],
    document: doc,
  })
  assert.ok(rtf.startsWith('{\\rtf1\\ansi'))
  assert.ok(rtf.includes('Bloc Structur'))
  assert.ok(rtf.includes('{\\b '))
  assert.ok(rtf.includes('\\red193\\green78\\blue34'))
  assert.ok(rtf.includes('\\highlight'))
})

test('drawing codec and .plumedraw asset helpers preserve Android schema parity', () => {
  assert.equal(drawingDataType('draw_123.plumedraw'), 'application/json')
  assert.equal(assetType('draw_123.plumedraw'), 'application/json')
  assert.equal(isSupportedAsset('draw_123.plumedraw'), true)
  assert.equal(argbToCss(0xffc14e22), '#c14e22')
  assert.equal(cssToArgb('#c14e22'), 0xffc14e22)

  const doc = {
    version: 1,
    width: 1200,
    height: 1500,
    backgroundArgb: 0xffffffff,
    strokes: [
      {
        id: 'stroke-1',
        tool: 'PEN' as const,
        colorArgb: 0xff1e1d1b,
        strokeWidth: 0.008,
        points: [{ x: 0.1, y: 0.2 }, { x: 0.4, y: 0.5 }],
      },
    ],
  }
  const encoded = encodeDrawing(doc)
  const decoded = decodeDrawing(encoded)
  assert.ok(decoded)
  assert.equal(decoded.version, 1)
  assert.equal(decoded.strokes.length, 1)
  assert.equal(decoded.strokes[0].tool, 'PEN')
  assert.equal(decoded.strokes[0].points.length, 2)

  const parsedMeta = imageMetadata(JSON.stringify([{
    id: 'draw-att-1',
    filename: 'draw_1_abcd.png',
    companionFilename: 'draw_1_abcd.plumedraw',
    mediaType: 'DRAWING',
    width: 1080,
    height: 1350,
  }]))
  assert.equal(parsedMeta.length, 1)
  assert.equal(parsedMeta[0].mediaType, 'drawing')
  assert.equal(parsedMeta[0].companionFilename, 'draw_1_abcd.plumedraw')
})

test('DrawingBlock roundtrips through Markdown, plain text, and preview HTML', () => {
  const doc = {
    schemaVersion: 1,
    blocks: [
      {
        id: 'd-1',
        type: 'drawing' as const,
        attachmentId: 'draw-att-1',
        previewFilename: 'draw_1_abcd.png',
        drawingFilename: 'draw_1_abcd.plumedraw',
        title: 'Croquis',
        width: 1080,
        height: 1350,
      },
    ],
  }
  const md = documentToMarkdown(doc)
  assert.equal(md, '![✏️ Croquis](.plume-assets/draw_1_abcd.png)<!--plume-draw:draw_1_abcd.plumedraw-->')
  assert.equal(documentToPlainText(doc), '✏️ Croquis')

  const reparsed = markdownToDocument(md, null, [{
    id: 'draw-att-1',
    filename: 'draw_1_abcd.png',
    companionFilename: 'draw_1_abcd.plumedraw',
    width: 1080,
    height: 1350,
  }])
  assert.equal(reparsed.blocks.length, 1)
  assert.equal(reparsed.blocks[0].type, 'drawing')
  if (reparsed.blocks[0].type === 'drawing') {
    assert.equal(reparsed.blocks[0].previewFilename, 'draw_1_abcd.png')
    assert.equal(reparsed.blocks[0].drawingFilename, 'draw_1_abcd.plumedraw')
    assert.equal(reparsed.blocks[0].title, 'Croquis')
  }

  const preview = documentToPreviewHtml(reparsed, { 'draw_1_abcd.png': 'blob:draw-1' })
  assert.ok(preview.includes('inline-drawing-image'))
  assert.ok(preview.includes('src="blob:draw-1"'))
  assert.ok(preview.includes('Croquis'))
})

test('tasks helpers manage checklist tasks across notes and exclude archived/deleted/vaulted notes', () => {
  let doc = { schemaVersion: 1, blocks: [{ id: 'p-1', type: 'paragraph' as const, runs: [] }] }
  doc = addTaskToDocument(doc, 'Acheter du pain')
  doc = addTaskToDocument(doc, 'Appeler Marc')
  assert.equal(doc.blocks.length, 1)
  assert.equal(doc.blocks[0].type, 'list')
  if (doc.blocks[0].type !== 'list') throw new Error('expected list block')
  const [firstItem, secondItem] = doc.blocks[0].items

  doc = toggleTaskInDocument(doc, doc.blocks[0].id, firstItem.id)
  doc = renameTaskInDocument(doc, doc.blocks[0].id, secondItem.id, 'Appeler Sophie')

  const notes = [
    {
      id: 'n-live', title: 'Courses', content: '', html: null, document: doc,
      type: 'MARKDOWN' as const, color: 'PAPER' as const, tags: [], pinned: false, deleted: false,
      createdAt: 100, updatedAt: 200,
    },
    {
      id: 'n-arch', title: 'Archive', content: '- [ ] Ignorée', html: null,
      type: 'MARKDOWN' as const, color: 'PAPER' as const, tags: [], pinned: false, deleted: false, archived: true,
      createdAt: 100, updatedAt: 300,
    },
    {
      id: 'n-del', title: 'Corbeille', content: '- [ ] Ignorée', html: null,
      type: 'MARKDOWN' as const, color: 'PAPER' as const, tags: [], pinned: false, deleted: true,
      createdAt: 100, updatedAt: 400,
    },
    {
      id: 'n-vault', title: 'Coffre', content: '- [ ] Secret', html: null,
      type: 'MARKDOWN' as const, color: 'PAPER' as const, tags: [], pinned: false, deleted: false, vaulted: true,
      createdAt: 100, updatedAt: 500,
    },
  ]

  const targets = extractTargetNotes(notes)
  assert.equal(targets.length, 1)
  assert.equal(targets[0].id, 'n-live')

  const tasks = extractTasks(notes)
  assert.equal(tasks.length, 2)
  assert.equal(tasks[0].text, 'Appeler Sophie')
  assert.equal(tasks[0].checked, false)
  assert.equal(tasks[1].text, 'Acheter du pain')
  assert.equal(tasks[1].checked, true)

  const afterDelete = deleteTaskFromDocument(doc, doc.blocks[0].id, firstItem.id)
  assert.equal(afterDelete.blocks.length, 1)
  if (afterDelete.blocks[0].type === 'list') {
    assert.equal(afterDelete.blocks[0].items.length, 1)
  }
})

const {
  hitTestStroke,
  strokeIntersectsRect,
  translateStrokes,
} = await import('../src/drawing.ts')
const {
  splitRunsAtOffset,
  splitRunsByLine,
  extractSelectedLines,
} = await import('../src/blockDocument.ts')

test('drawing selection helpers hit-test, marquee-intersect, and translate strokes', () => {
  const s1 = {
    id: 'st-1',
    tool: 'PEN' as const,
    colorArgb: 0xff111111,
    strokeWidth: 0.004,
    points: [
      { x: 0.2, y: 0.2 },
      { x: 0.4, y: 0.2 },
    ],
  }
  const s2 = {
    id: 'st-2',
    tool: 'PEN' as const,
    colorArgb: 0xffff0000,
    strokeWidth: 0.004,
    points: [
      { x: 0.8, y: 0.8 },
      { x: 0.9, y: 0.85 },
    ],
  }
  assert.equal(hitTestStroke(s1, { x: 0.3, y: 0.205 }, 0.02), true)
  assert.equal(hitTestStroke(s1, { x: 0.7, y: 0.7 }, 0.02), false)
  assert.equal(strokeIntersectsRect(s1, { minX: 0.15, minY: 0.15, maxX: 0.45, maxY: 0.25 }), true)
  assert.equal(strokeIntersectsRect(s2, { minX: 0.15, minY: 0.15, maxX: 0.45, maxY: 0.25 }), false)

  const moved = translateStrokes([s1, s2], new Set(['st-1']), 0.1, 0.05)
  assert.ok(Math.abs(moved[0].points[0].x - 0.3) < 1e-6)
  assert.ok(Math.abs(moved[0].points[0].y - 0.25) < 1e-6)
  assert.equal(moved[1].points[0].x, 0.8)
})

test('blockDocument run-splitting helpers preserve marks across line and cursor splits', () => {
  const runs = [
    { text: 'Ligne 1\nLig', marks: { bold: true } },
    { text: 'ne 2\nLigne 3' },
  ]
  const [before, after] = splitRunsAtOffset(runs, 11)
  assert.equal(before.map(r => r.text).join(''), 'Ligne 1\nLig')
  assert.equal(after.map(r => r.text).join(''), 'ne 2\nLigne 3')

  const lines = splitRunsByLine(runs)
  assert.equal(lines.length, 3)
  assert.equal(lines[0][0].text, 'Ligne 1')
  assert.equal(lines[0][0].marks?.bold, true)
  assert.equal(lines[1].map(r => r.text).join(''), 'Ligne 2')
  assert.equal(lines[2][0].text, 'Ligne 3')

  const extracted = extractSelectedLines(runs, 9, 10)
  assert.equal(extracted.before.map(r => r.text).join(''), 'Ligne 1')
  assert.equal(extracted.selected.map(r => r.text).join(''), 'Ligne 2')
  assert.equal(extracted.after.map(r => r.text).join(''), 'Ligne 3')
})

test('recursive inline parsing stacks marks and preserves s/del tags', async () => {
  const { parseInlineMarkdownToRuns } = await import('../src/blockDocument.ts')
  const runs = parseInlineMarkdownToRuns('<u><mark style="background-color:#FFF176">***combo***</mark></u> <s>raye</s>')
  const combo = runs.find(r => r.text === 'combo')
  assert.ok(combo, 'combo run should exist')
  assert.equal(combo.marks?.bold, true)
  assert.equal(combo.marks?.italic, true)
  assert.equal(combo.marks?.underline, true)
  assert.equal(combo.marks?.highlightColor, '#FFF176')
  const strike = runs.find(r => r.text === 'raye')
  assert.equal(strike?.marks?.strikethrough, true)
})

test('run-level formatting toggles, clears selection only, merges list items, and replaces link cleanly', async () => {
  const {
    listItemsToMergedRuns,
    toggleMarkInRange,
    clearMarksInRange,
    applyLinkInRange,
  } = await import('../src/blockDocument.ts')
  const base = [{ text: 'Bonjour tout le monde' }]
  let styled = toggleMarkInRange(base, 8, 12, 'bold')
  styled = toggleMarkInRange(styled, 8, 12, 'italic')
  const tout = styled.find(r => r.text === 'tout')
  assert.equal(tout?.marks?.bold, true)
  assert.equal(tout?.marks?.italic, true)

  const partiallyCleared = clearMarksInRange(styled, 8, 10)
  assert.equal(partiallyCleared.find(r => r.text === 'to')?.marks, undefined)
  assert.equal(partiallyCleared.find(r => r.text === 'ut')?.marks?.bold, true)

  const linked = applyLinkInRange(base, 8, 12, 'Lien test', 'https://example.com')
  assert.equal(linked.map(r => r.text).join(''), 'Bonjour Lien test le monde')

  const merged = listItemsToMergedRuns([
    { id: '1', indent: 0, checked: false, runs: [{ text: 'A' }] },
    { id: '2', indent: 0, checked: true, runs: [{ text: 'B' }] },
  ])
  assert.equal(merged.map(r => r.text).join(''), 'A\nB')
})

test('accent-insensitive search normalization matches unaccented queries', async () => {
  const { normalizeSearchText } = await import('../src/notes.ts')
  assert.equal(normalizeSearchText('Café résumé ÉCOLE'), 'cafe resume ecole')
})

test('clipStrokesByRect splits boundary strokes strictly at selection rectangle edge', async () => {
  const { clipStrokesByRect } = await import('../src/drawing.ts')
  const crossing = {
    id: 'cross',
    tool: 'PEN' as const,
    colorArgb: 0xff000000,
    strokeWidth: 0.004,
    points: [
      { x: 0.0, y: 0.5 },
      { x: 1.0, y: 0.5 },
    ],
  }
  const clipped = clipStrokesByRect([crossing], { minX: 0.25, minY: 0.25, maxX: 0.75, maxY: 0.75 })
  assert.equal(clipped.insideIds.size, 1)
  assert.equal(clipped.strokes.length, 3)
  const inside = clipped.strokes.find(s => clipped.insideIds.has(s.id))!
  assert.ok(Math.abs(inside.points[0].x - 0.25) < 1e-4)
  assert.ok(Math.abs(inside.points[inside.points.length - 1].x - 0.75) < 1e-4)
})

test('tasks buckets, recurrence, toggle, and move work accurately in local time', async () => {
  const {
    bucketForTimestamp,
    computeNextRecurrence,
    toggleTaskWithRecurrence,
    moveTaskBetweenDocuments,
  } = await import('../src/tasks.ts')
  const now = new Date(2026, 5, 10, 10, 0, 0).getTime()
  const overdue = new Date(2026, 5, 10, 8, 0, 0).getTime()
  const laterToday = new Date(2026, 5, 10, 18, 0, 0).getTime()
  const tomorrow = new Date(2026, 5, 11, 9, 0, 0).getTime()
  const nextWeek = new Date(2026, 5, 25, 9, 0, 0).getTime()
  assert.equal(bucketForTimestamp(overdue, now), 'overdue')
  assert.equal(bucketForTimestamp(laterToday, now), 'today')
  assert.equal(bucketForTimestamp(tomorrow, now), 'tomorrow')
  assert.equal(bucketForTimestamp(nextWeek, now), 'later')
  assert.equal(bucketForTimestamp(undefined, now), 'none')

  const nextDaily = computeNextRecurrence(overdue, 'daily')
  assert.ok(nextDaily > now)

  const doc = {
    schemaVersion: 1,
    blocks: [
      {
        id: 'b1',
        type: 'list' as const,
        style: 'checklist' as const,
        items: [
          {
            id: 'i1',
            indent: 0,
            checked: false,
            runs: [{ text: 'Sport' }],
            dueAt: overdue,
            recurrence: 'daily' as const,
          },
        ],
      },
    ],
  }
  const toggled = toggleTaskWithRecurrence(doc, 'b1', 'i1')
  const item = toggled.doc.blocks[0].type === 'list' ? toggled.doc.blocks[0].items[0] : null
  assert.equal(item?.checked, false)
  assert.ok((item?.dueAt ?? 0) > now)
  assert.equal(toggled.nextDueAt, item?.dueAt)

  const target = { schemaVersion: 1, blocks: [{ id: 'p1', type: 'paragraph' as const, runs: [] }] }
  const moved = moveTaskBetweenDocuments(doc, 'b1', 'i1', target)
  assert.ok(moved)
  assert.equal(moved!.targetDoc.blocks[0].type, 'list')
})

