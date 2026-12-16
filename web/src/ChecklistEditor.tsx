import { useState } from 'react'
import { ChevronDown, ChevronRight, Plus, RotateCcw, Trash2 } from 'lucide-react'
import { tr } from './locale'
import type { NoteType } from './notes'

export interface ChecklistItem {
  id: string
  checked: boolean
  text: string
  prefix: string
}

export function parseChecklist(content: string, type: NoteType): { items: ChecklistItem[]; otherLines: string[] } {
  const lines = content.split('\n')
  const items: ChecklistItem[] = []
  const otherLines: string[] = []
  let idx = 0

  for (const line of lines) {
    if (type === 'MARKDOWN') {
      const mdMatch = /^(\s*(?:[-+*]|\d+[.)])\s+\[)([ xX])\](?:\s+(.*))?$/.exec(line)
      if (mdMatch) {
        items.push({
          id: `item_${idx++}`,
          checked: mdMatch[2].toLowerCase() === 'x',
          text: mdMatch[3] ?? '',
          prefix: '- ',
        })
        continue
      }
      const simpleInMd = /^\s*([☐☑])\s*(.*)$/.exec(line)
      if (simpleInMd) {
        items.push({
          id: `item_${idx++}`,
          checked: simpleInMd[1] === '☑',
          text: simpleInMd[2] ?? '',
          prefix: '- ',
        })
        continue
      }
    } else {
      const simpleMatch = /^\s*([☐☑])\s*(.*)$/.exec(line)
      if (simpleMatch) {
        items.push({
          id: `item_${idx++}`,
          checked: simpleMatch[1] === '☑',
          text: simpleMatch[2] ?? '',
          prefix: '',
        })
        continue
      }
      const mdInSimple = /^(\s*(?:[-+*])\s+\[)([ xX])\](?:\s+(.*))?$/.exec(line)
      if (mdInSimple) {
        items.push({
          id: `item_${idx++}`,
          checked: mdInSimple[2].toLowerCase() === 'x',
          text: mdInSimple[3] ?? '',
          prefix: '',
        })
        continue
      }
    }
    if (line.trim()) otherLines.push(line)
  }

  return { items, otherLines }
}

export function serializeChecklist(items: ChecklistItem[], otherLines: string[], type: NoteType): string {
  const serializedItems = items.map(item =>
    type === 'MARKDOWN'
      ? `${item.prefix || '- '}[${item.checked ? 'x' : ' '}] ${item.text}`
      : `${item.checked ? '☑' : '☐'} ${item.text}`,
  )
  return [...otherLines, ...serializedItems].join('\n').trimEnd()
}

interface Props {
  content: string
  type: NoteType
  readOnly?: boolean
  onChange: (nextContent: string) => void
}

export function ChecklistEditor({ content, type, readOnly, onChange }: Props) {
  const [draft, setDraft] = useState('')
  const [showChecked, setShowChecked] = useState(true)
  const { items, otherLines } = parseChecklist(content, type)

  const unchecked = items.map((item, idx) => ({ item, idx })).filter(entry => !entry.item.checked)
  const checked = items.map((item, idx) => ({ item, idx })).filter(entry => entry.item.checked)

  function commit(nextItems: ChecklistItem[]) {
    onChange(serializeChecklist(nextItems, otherLines, type))
  }

  function addItem() {
    const trimmed = draft.trim()
    if (!trimmed || readOnly) return
    commit([...items, { id: `new_${Date.now()}`, checked: false, text: trimmed, prefix: '- ' }])
    setDraft('')
  }

  return (
    <div className="checklist-editor">
      {otherLines.length > 0 && (
        <div className="checklist-notes-banner">
          {otherLines.map((line, i) => <p key={i}>{line}</p>)}
        </div>
      )}

      <div className="checklist-group">
        {unchecked.map(({ item, idx }) => (
          <div className="checklist-row" key={item.id}>
            <input
              type="checkbox"
              checked={false}
              disabled={readOnly}
              aria-label={item.text || tr('Tâche')}
              onChange={() => {
                const next = [...items]
                next[idx] = { ...item, checked: true }
                commit(next)
              }}
            />
            <input
              className="checklist-text-input"
              value={item.text}
              readOnly={readOnly}
              placeholder={tr('Tâche')}
              onChange={event => {
                const next = [...items]
                next[idx] = { ...item, text: event.target.value }
                commit(next)
              }}
            />
            {!readOnly && (
              <button
                type="button"
                className="icon-button"
                aria-label={tr('Supprimer')}
                onClick={() => commit(items.filter((_, index) => index !== idx))}
              >
                <Trash2 size={16} />
              </button>
            )}
          </div>
        ))}
      </div>

      {!readOnly && (
        <form
          className="checklist-add-form"
          onSubmit={event => {
            event.preventDefault()
            addItem()
          }}
        >
          <input
            type="text"
            value={draft}
            placeholder={tr('Ajouter un élément…')}
            aria-label={tr('Ajouter un élément…')}
            onChange={event => setDraft(event.target.value)}
          />
          <button type="submit" className="chip" disabled={!draft.trim()}>
            <Plus size={16} />{tr('Ajouter')}
          </button>
        </form>
      )}

      {checked.length > 0 && (
        <div className="checklist-checked-section">
          <div className="checklist-checked-header">
            <button
              type="button"
              className="chip"
              onClick={() => setShowChecked(!showChecked)}
            >
              {showChecked ? <ChevronDown size={15} /> : <ChevronRight size={15} />}
              {tr('Cochés')} ({checked.length})
            </button>
            {!readOnly && (
              <div className="checklist-bulk-actions">
                <button
                  type="button"
                  className="chip"
                  onClick={() => commit(items.map(item => ({ ...item, checked: false })))}
                >
                  <RotateCcw size={14} />{tr('Tout décocher')}
                </button>
                <button
                  type="button"
                  className="chip danger-chip"
                  onClick={() => commit(items.filter(item => !item.checked))}
                >
                  <Trash2 size={14} />{tr('Supprimer les cochés')}
                </button>
              </div>
            )}
          </div>
          {showChecked && (
            <div className="checklist-group done">
              {checked.map(({ item, idx }) => (
                <div className="checklist-row checked" key={item.id}>
                  <input
                    type="checkbox"
                    checked
                    disabled={readOnly}
                    aria-label={item.text || tr('Tâche')}
                    onChange={() => {
                      const next = [...items]
                      next[idx] = { ...item, checked: false }
                      commit(next)
                    }}
                  />
                  <input
                    className="checklist-text-input"
                    value={item.text}
                    readOnly={readOnly}
                    onChange={event => {
                      const next = [...items]
                      next[idx] = { ...item, text: event.target.value }
                      commit(next)
                    }}
                  />
                  {!readOnly && (
                    <button
                      type="button"
                      className="icon-button"
                      aria-label={tr('Supprimer')}
                      onClick={() => commit(items.filter((_, index) => index !== idx))}
                    >
                      <Trash2 size={16} />
                    </button>
                  )}
                </div>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  )
}
