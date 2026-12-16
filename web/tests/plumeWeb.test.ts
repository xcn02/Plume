import assert from 'node:assert/strict'
import test from 'node:test'

// Minimal browser globals for pure-module tests in Node
const storage = new Map<string, string>()
Object.assign(globalThis, {
  localStorage: {
    getItem: (k: string) => storage.get(k) ?? null,
    setItem: (k: string, v: string) => { storage.set(k, v) },
    removeItem: (k: string) => { storage.delete(k) },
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
