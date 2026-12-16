const MASTER_TOKEN_KEY = 'plume-vault-master-token'
const VAULT_VERIFIER_TEXT = 'PLUME_VAULT_VERIFIED_V1'
const PBKDF2_ITERATIONS = 120_000
const SALT_BYTES = 16
const IV_BYTES = 12

function toBase64(bytes: Uint8Array): string {
  let binary = ''
  for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i])
  return btoa(binary)
}

function fromBase64(base64: string): Uint8Array {
  const binary = atob(base64)
  const out = new Uint8Array(binary.length)
  for (let i = 0; i < binary.length; i++) out[i] = binary.charCodeAt(i)
  return out
}

async function deriveKey(password: string, salt: Uint8Array): Promise<CryptoKey> {
  const baseKey = await crypto.subtle.importKey(
    'raw',
    new TextEncoder().encode(password),
    'PBKDF2',
    false,
    ['deriveKey'],
  )
  return crypto.subtle.deriveKey(
    { name: 'PBKDF2', salt: salt as BufferSource, iterations: PBKDF2_ITERATIONS, hash: 'SHA-256' },
    baseKey,
    { name: 'AES-GCM', length: 256 },
    false,
    ['encrypt', 'decrypt'],
  )
}

export async function encryptWithPassword(plainText: string, password: string): Promise<string> {
  const salt = crypto.getRandomValues(new Uint8Array(SALT_BYTES))
  const iv = crypto.getRandomValues(new Uint8Array(IV_BYTES))
  const key = await deriveKey(password, salt)
  const cipherBuffer = await crypto.subtle.encrypt(
    { name: 'AES-GCM', iv: iv as BufferSource },
    key,
    new TextEncoder().encode(plainText),
  )
  const cipherBytes = new Uint8Array(cipherBuffer)
  const combined = new Uint8Array(iv.length + cipherBytes.length)
  combined.set(iv, 0)
  combined.set(cipherBytes, iv.length)
  return `${toBase64(salt)}:${toBase64(combined)}`
}

export async function decryptWithPassword(payload: string, password: string): Promise<string> {
  const [saltB64, combinedB64] = payload.split(':')
  if (!saltB64 || !combinedB64) throw new Error('Invalid encrypted payload')
  const salt = fromBase64(saltB64)
  const combined = fromBase64(combinedB64)
  if (combined.length <= IV_BYTES) throw new Error('Invalid cipher data')
  const iv = combined.slice(0, IV_BYTES)
  const cipher = combined.slice(IV_BYTES)
  const key = await deriveKey(password, salt)
  const plainBuffer = await crypto.subtle.decrypt(
    { name: 'AES-GCM', iv: iv as BufferSource },
    key,
    cipher as BufferSource,
  )
  return new TextDecoder().decode(plainBuffer)
}

export function isVaultConfigured(): boolean {
  return typeof localStorage !== 'undefined' && Boolean(localStorage.getItem(MASTER_TOKEN_KEY))
}

export async function createVaultPassword(password: string): Promise<string> {
  const token = await encryptWithPassword(VAULT_VERIFIER_TEXT, password)
  if (typeof localStorage !== 'undefined') localStorage.setItem(MASTER_TOKEN_KEY, token)
  return token
}

export async function verifyVaultPassword(password: string): Promise<boolean> {
  const token = typeof localStorage !== 'undefined' ? localStorage.getItem(MASTER_TOKEN_KEY) : null
  if (!token) return false
  try {
    const plain = await decryptWithPassword(token, password)
    return plain === VAULT_VERIFIER_TEXT
  } catch {
    return false
  }
}

export async function changeVaultPassword(oldPassword: string, newPassword: string): Promise<boolean> {
  const valid = await verifyVaultPassword(oldPassword)
  if (!valid) return false
  await createVaultPassword(newPassword)
  return true
}
