import { useState } from 'react'
import { Lock, Search, ShieldCheck, Unlock, X } from 'lucide-react'
import { tr } from './locale'
import { stripImageLines } from './images'
import { colors, type Note } from './notes'
import { createVaultPassword, isVaultConfigured, verifyVaultPassword } from './vault'

interface Props {
  open: boolean
  unlockedPassword: string | null
  vaultNotes: Note[]
  onUnlock: (password: string) => void
  onLock: () => void
  onOpenNote: (note: Note) => void
  onUnvaultNote: (note: Note) => void
  onClose: () => void
}

export function VaultModal({
  open,
  unlockedPassword,
  vaultNotes,
  onUnlock,
  onLock,
  onOpenNote,
  onUnvaultNote,
  onClose,
}: Props) {
  const configured = isVaultConfigured()
  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [search, setSearch] = useState('')

  if (!open) return null

  async function submitSetup(event: React.FormEvent) {
    event.preventDefault()
    setError('')
    if (password.length < 6) {
      setError(tr('Utilise au moins 6 caractères.'))
      return
    }
    if (password !== confirm) {
      setError(tr('Les mots de passe ne correspondent pas.'))
      return
    }
    setBusy(true)
    try {
      await createVaultPassword(password)
      onUnlock(password)
      setPassword('')
      setConfirm('')
    } finally {
      setBusy(false)
    }
  }

  async function submitUnlock(event: React.FormEvent) {
    event.preventDefault()
    setError('')
    setBusy(true)
    try {
      const ok = await verifyVaultPassword(password)
      if (!ok) {
        setError(tr('Mot de passe incorrect.'))
        return
      }
      onUnlock(password)
      setPassword('')
    } finally {
      setBusy(false)
    }
  }

  const filtered = vaultNotes.filter(note => {
    const q = search.trim().toLowerCase()
    if (!q) return true
    return [note.title, note.content, ...note.tags].join(' ').toLowerCase().includes(q)
  })

  return (
    <div className="comparison-backdrop" onClick={onClose}>
      <section
        className="setting-card comparison vault-dialog"
        role="dialog"
        aria-modal="true"
        aria-label={tr('Coffre-fort privé')}
        onClick={event => event.stopPropagation()}
      >
        <div className="modal-header">
          <div className="modal-title-row">
            {unlockedPassword ? <Unlock size={20} /> : <Lock size={20} />}
            <h2>{tr('Coffre-fort privé')}</h2>
          </div>
          <div className="setting-actions">
            {unlockedPassword && (
              <button type="button" className="chip" onClick={onLock}>
                <Lock size={14} />{tr('Verrouiller')}
              </button>
            )}
            <button type="button" className="icon-button" aria-label={tr('Fermer')} onClick={onClose}>
              <X size={18} />
            </button>
          </div>
        </div>

        {!configured ? (
          <form className="storage-fields" onSubmit={event => void submitSetup(event)}>
            <p>{tr('Configurer le coffre-fort')}</p>
            <label>
              {tr('Mot de passe maître (6 car. min)')}
              <input
                autoFocus
                type="password"
                minLength={6}
                required
                value={password}
                onChange={event => setPassword(event.target.value)}
              />
            </label>
            <label>
              {tr('Confirmer le mot de passe')}
              <input
                type="password"
                minLength={6}
                required
                value={confirm}
                onChange={event => setConfirm(event.target.value)}
              />
            </label>
            {error && <p className="storage-error">{error}</p>}
            <button type="submit" className="soft-button" disabled={busy}>
              <ShieldCheck size={17} />{tr('Enregistrer')}
            </button>
          </form>
        ) : !unlockedPassword ? (
          <form className="storage-fields" onSubmit={event => void submitUnlock(event)}>
            <p>{tr('Déverrouiller le coffre')}</p>
            <label>
              {tr('Mot de passe maître (6 car. min)')}
              <input
                autoFocus
                type="password"
                required
                value={password}
                onChange={event => setPassword(event.target.value)}
              />
            </label>
            {error && <p className="storage-error">{error}</p>}
            <button type="submit" className="soft-button" disabled={busy}>
              <Unlock size={17} />{tr('Déverrouiller le coffre')}
            </button>
          </form>
        ) : (
          <div className="vault-notes-panel">
            <div className="search">
              <Search size={18} />
              <input
                type="search"
                placeholder={tr('Rechercher des notes…')}
                value={search}
                onChange={event => setSearch(event.target.value)}
              />
            </div>
            {filtered.length === 0 ? (
              <p className="subtle">{tr('Aucune note trouvée')}</p>
            ) : (
              <div className="vault-list">
                {filtered.map(note => (
                  <article
                    key={note.id}
                    className="vault-item"
                    style={{ '--note-paper': colors[note.color][1], '--note-dark': colors[note.color][2] } as React.CSSProperties}
                  >
                    <button type="button" className="vault-item-main" onClick={() => onOpenNote(note)}>
                      <strong>{note.title || tr('Sans titre')}</strong>
                      <p>{stripImageLines(note.content).slice(0, 110)}</p>
                    </button>
                    <button type="button" className="chip" onClick={() => onUnvaultNote(note)}>
                      {tr('Sortir du coffre')}
                    </button>
                  </article>
                ))}
              </div>
            )}
          </div>
        )}
      </section>
    </div>
  )
}
