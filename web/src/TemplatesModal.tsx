import { useEffect, useState } from 'react'
import { Copy, Edit3, FileText, Plus, Trash2, X } from 'lucide-react'
import { language, tr } from './locale'
import { colors, type NoteColor, type NoteType } from './notes'
import { builtinTemplatesFor, loadCustomTemplates, saveCustomTemplates, type NoteTemplate } from './templates'

interface Props {
  open: boolean
  prefill?: { title: string; content: string; color: NoteColor; tags: string[]; type: NoteType } | null
  onUseTemplate: (template: NoteTemplate) => void
  onClose: () => void
  onSaved?: (message: string) => void
}

export function TemplatesModal({ open, prefill, onUseTemplate, onClose, onSaved }: Props) {
  const [custom, setCustom] = useState<NoteTemplate[]>(() => loadCustomTemplates())
  const [editing, setEditing] = useState<NoteTemplate | null>(null)
  const builtins = builtinTemplatesFor(language())

  useEffect(() => {
    if (open && prefill) {
      setEditing({
        id: `custom_${Date.now()}`,
        name: prefill.title.trim() || tr('Nouveau modèle'),
        title: prefill.title,
        content: prefill.content,
        color: prefill.color,
        tags: prefill.tags,
        type: prefill.type,
        isCustom: true,
      })
    } else if (!open) {
      setEditing(null)
    }
  }, [open, prefill])

  if (!open) return null

  function saveTemplate(event: React.FormEvent) {
    event.preventDefault()
    if (!editing || !editing.name.trim()) return
    const nextItem: NoteTemplate = { ...editing, name: editing.name.trim(), isCustom: true }
    const exists = custom.some(item => item.id === nextItem.id)
    const nextList = exists ? custom.map(item => (item.id === nextItem.id ? nextItem : item)) : [nextItem, ...custom]
    setCustom(nextList)
    saveCustomTemplates(nextList)
    setEditing(null)
    onSaved?.(tr('Modèle enregistré.'))
  }

  function removeTemplate(id: string) {
    const nextList = custom.filter(item => item.id !== id)
    setCustom(nextList)
    saveCustomTemplates(nextList)
  }

  function duplicateBuiltin(template: NoteTemplate) {
    setEditing({
      ...template,
      id: `custom_${Date.now()}`,
      name: `${template.name} (2)`,
      isCustom: true,
    })
  }

  return (
    <div className="comparison-backdrop" onClick={onClose}>
      <section
        className="setting-card comparison templates-modal"
        role="dialog"
        aria-modal="true"
        aria-label={tr('Modèles de notes')}
        onClick={event => event.stopPropagation()}
      >
        <div className="modal-header">
          <h2>{tr('Modèles de notes')}</h2>
          <div className="setting-actions">
            {!editing && (
              <button
                type="button"
                className="soft-button"
                onClick={() =>
                  setEditing({
                    id: `custom_${Date.now()}`,
                    name: '',
                    title: '',
                    content: '',
                    color: 'PAPER',
                    tags: [],
                    type: 'MARKDOWN',
                    isCustom: true,
                  })
                }
              >
                <Plus size={16} />{tr('Nouveau modèle')}
              </button>
            )}
            <button type="button" className="icon-button" aria-label={tr('Fermer')} onClick={onClose}>
              <X size={18} />
            </button>
          </div>
        </div>

        {editing ? (
          <form className="storage-fields" onSubmit={saveTemplate}>
            <label>
              {tr('Nom du modèle')}
              <input
                autoFocus
                required
                value={editing.name}
                onChange={event => setEditing({ ...editing, name: event.target.value })}
              />
            </label>
            <label>
              {tr('Titre')}
              <input
                value={editing.title}
                onChange={event => setEditing({ ...editing, title: event.target.value })}
              />
            </label>
            <label>
              {tr('Contenu du modèle')}
              <textarea
                rows={6}
                className="template-textarea"
                value={editing.content}
                onChange={event => setEditing({ ...editing, content: event.target.value })}
              />
            </label>
            <div className="chips">
              {(Object.keys(colors) as NoteColor[]).map(color => (
                <button
                  key={color}
                  type="button"
                  className={`color-dot ${editing.color === color ? 'selected' : ''}`}
                  style={{ background: colors[color][1], borderColor: colors[color][3] }}
                  aria-label={tr(colors[color][0])}
                  onClick={() => setEditing({ ...editing, color })}
                />
              ))}
            </div>
            <div className="setting-actions">
              <button type="submit" className="soft-button">{tr('Enregistrer')}</button>
              <button type="button" className="chip" onClick={() => setEditing(null)}>{tr('Annuler')}</button>
            </div>
          </form>
        ) : (
          <div className="templates-sections">
            {custom.length > 0 && (
              <div className="template-section">
                <h3>{tr('Mes modèles')}</h3>
                <div className="template-cards">
                  {custom.map(template => (
                    <div key={template.id} className="template-card" style={{ borderLeftColor: colors[template.color][3] }}>
                      <button
                        type="button"
                        className="template-card-use"
                        onClick={() => {
                          onUseTemplate(template)
                          onClose()
                        }}
                      >
                        <strong><FileText size={15} /> {template.name}</strong>
                        <span>{template.title || template.content.slice(0, 60)}</span>
                      </button>
                      <div className="template-card-actions">
                        <button type="button" className="icon-button" aria-label={tr('Modifier')} onClick={() => setEditing(template)}>
                          <Edit3 size={16} />
                        </button>
                        <button type="button" className="icon-button" aria-label={tr('Supprimer')} onClick={() => removeTemplate(template.id)}>
                          <Trash2 size={16} />
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            )}

            <div className="template-section">
              <h3>{tr('Modèles intégrés')}</h3>
              <div className="template-cards">
                {builtins.map(template => (
                  <div key={template.id} className="template-card" style={{ borderLeftColor: colors[template.color][3] }}>
                    <button
                      type="button"
                      className="template-card-use"
                      onClick={() => {
                        onUseTemplate(template)
                        onClose()
                      }}
                    >
                      <strong><FileText size={15} /> {template.name}</strong>
                      <span>{template.title}</span>
                    </button>
                    <div className="template-card-actions">
                      <button
                        type="button"
                        className="icon-button"
                        aria-label={tr('Dupliquer la note')}
                        onClick={() => duplicateBuiltin(template)}
                      >
                        <Copy size={16} />
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          </div>
        )}
      </section>
    </div>
  )
}
