import { useMemo, useState } from 'react'
import { Check, CheckSquare, Edit3, ExternalLink, Plus, Square, Trash2, X } from 'lucide-react'
import { tr } from './locale'
import type { PlumeTaskItem, TaskTargetNote } from './tasks'

export type TaskFilter = 'all' | 'open' | 'done'

export interface TasksViewProps {
  tasks: PlumeTaskItem[]
  targetNotes: TaskTargetNote[]
  onAddTask: (text: string, targetNoteId: string | null) => void
  onToggleTask: (task: PlumeTaskItem) => void
  onRenameTask: (task: PlumeTaskItem, nextText: string) => void
  onDeleteTask: (task: PlumeTaskItem) => void
  onOpenNote: (noteId: string) => void
}

export function TasksView({
  tasks,
  targetNotes,
  onAddTask,
  onToggleTask,
  onRenameTask,
  onDeleteTask,
  onOpenNote,
}: TasksViewProps) {
  const [draft, setDraft] = useState('')
  const [selectedNoteId, setSelectedNoteId] = useState<string>('')
  const [filter, setFilter] = useState<TaskFilter>('all')
  const [groupByNote, setGroupByNote] = useState<boolean>(false)
  const [editingTaskId, setEditingTaskId] = useState<string | null>(null)
  const [editingText, setEditingText] = useState('')

  const openCount = useMemo(() => tasks.filter(t => !t.checked).length, [tasks])
  const doneCount = useMemo(() => tasks.filter(t => t.checked).length, [tasks])

  const filteredTasks = useMemo(() => {
    if (filter === 'open') return tasks.filter(t => !t.checked)
    if (filter === 'done') return tasks.filter(t => t.checked)
    return tasks
  }, [tasks, filter])

  const grouped = useMemo(() => {
    const map = new Map<string, { noteId: string; noteTitle: string; items: PlumeTaskItem[] }>()
    for (const task of filteredTasks) {
      const existing = map.get(task.noteId)
      if (existing) {
        existing.items.push(task)
      } else {
        map.set(task.noteId, { noteId: task.noteId, noteTitle: task.noteTitle, items: [task] })
      }
    }
    return Array.from(map.values())
  }, [filteredTasks])

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    const clean = draft.trim()
    if (!clean) return
    onAddTask(clean, selectedNoteId || null)
    setDraft('')
  }

  const startEdit = (task: PlumeTaskItem) => {
    setEditingTaskId(task.id)
    setEditingText(task.text)
  }

  const commitEdit = (task: PlumeTaskItem) => {
    const clean = editingText.trim()
    if (clean && clean !== task.text) {
      onRenameTask(task, clean)
    }
    setEditingTaskId(null)
    setEditingText('')
  }

  const renderRow = (task: PlumeTaskItem, showNoteBadge: boolean) => {
    const isEditing = editingTaskId === task.id
    return (
      <div
        key={task.id}
        className={`task-row${task.checked ? ' done' : ''}`}
        data-testid={`task_row_${task.itemId}`}
      >
        <button
          type="button"
          className="task-check-btn"
          onClick={() => onToggleTask(task)}
          aria-label={task.checked ? tr('Marquer à faire') : tr('Marquer terminée')}
          aria-pressed={task.checked}
          data-testid={`task_toggle_${task.itemId}`}
        >
          {task.checked ? <CheckSquare size={20} /> : <Square size={20} />}
        </button>

        <div className="task-row-body">
          {isEditing ? (
            <form
              className="task-inline-edit-form"
              onSubmit={e => {
                e.preventDefault()
                commitEdit(task)
              }}
            >
              <input
                type="text"
                value={editingText}
                onChange={e => setEditingText(e.target.value)}
                autoFocus
                aria-label={tr('Modifier la tâche')}
              />
              <button type="submit" className="icon-button" aria-label={tr('Valider')}>
                <Check size={16} />
              </button>
              <button
                type="button"
                className="icon-button"
                onClick={() => setEditingTaskId(null)}
                aria-label={tr('Annuler')}
              >
                <X size={16} />
              </button>
            </form>
          ) : (
            <>
              <span className="task-row-text" onDoubleClick={() => startEdit(task)}>
                {task.text}
              </span>
              {showNoteBadge && (
                <button
                  type="button"
                  className="task-note-badge"
                  onClick={() => onOpenNote(task.noteId)}
                >
                  <ExternalLink size={12} />
                  <span>{task.noteTitle === 'Sans titre' ? tr('Sans titre') : task.noteTitle}</span>
                </button>
              )}
            </>
          )}
        </div>

        {!isEditing && (
          <div className="task-row-actions">
            <button
              type="button"
              className="icon-button"
              onClick={() => startEdit(task)}
              title={tr('Renommer')}
              aria-label={tr('Renommer')}
              data-testid={`task_edit_${task.itemId}`}
            >
              <Edit3 size={16} />
            </button>
            <button
              type="button"
              className="icon-button"
              onClick={() => onDeleteTask(task)}
              title={tr('Supprimer')}
              aria-label={tr('Supprimer')}
              data-testid={`task_delete_${task.itemId}`}
            >
              <Trash2 size={16} />
            </button>
          </div>
        )}
      </div>
    )
  }

  return (
    <section className="tasks-view" data-testid="tasks_view">
      <header className="tasks-header">
        <div>
          <h1>{tr('Tâches')}</h1>
          <p className="muted">
            {openCount} {tr('à faire')} · {doneCount} {tr('terminées')}
          </p>
        </div>
      </header>

      <form className="task-quick-add" onSubmit={handleSubmit}>
        <input
          type="text"
          value={draft}
          onChange={e => setDraft(e.target.value)}
          placeholder={tr('Ajouter une tâche…')}
          aria-label={tr('Ajouter une tâche…')}
          data-testid="task_quick_add_input"
        />
        <select
          value={selectedNoteId}
          onChange={e => setSelectedNoteId(e.target.value)}
          aria-label={tr('Note de destination')}
          data-testid="task_target_note_select"
        >
          <option value="">{tr('Nouvelle note')}</option>
          {targetNotes.map(n => (
            <option key={n.id} value={n.id}>
              {n.title === 'Sans titre' ? tr('Sans titre') : n.title}
            </option>
          ))}
        </select>
        <button
          type="submit"
          className="primary-button task-add-btn"
          disabled={!draft.trim()}
          aria-label={tr('Ajouter')}
          data-testid="task_quick_add_submit"
        >
          <Plus size={18} />
          <span>{tr('Ajouter')}</span>
        </button>
      </form>

      <div className="tasks-filter-bar">
        <div className="tasks-filter-chips" role="tablist" aria-label={tr('Filtrer les tâches')}>
          <button
            type="button"
            className={`filter-chip${filter === 'all' ? ' active' : ''}`}
            onClick={() => setFilter('all')}
            data-testid="task_filter_all"
          >
            {tr('Toutes')} ({tasks.length})
          </button>
          <button
            type="button"
            className={`filter-chip${filter === 'open' ? ' active' : ''}`}
            onClick={() => setFilter('open')}
            data-testid="task_filter_open"
          >
            {tr('À faire')} ({openCount})
          </button>
          <button
            type="button"
            className={`filter-chip${filter === 'done' ? ' active' : ''}`}
            onClick={() => setFilter('done')}
            data-testid="task_filter_done"
          >
            {tr('Terminées')} ({doneCount})
          </button>
        </div>

        <button
          type="button"
          className={`filter-chip${groupByNote ? ' active' : ''}`}
          onClick={() => setGroupByNote(v => !v)}
          aria-pressed={groupByNote}
          data-testid="task_group_by_note_toggle"
        >
          {tr('Par note')}
        </button>
      </div>

      {filteredTasks.length === 0 ? (
        <div className="empty-state tasks-empty">
          <CheckSquare size={36} className="muted" />
          <strong>{tr('Rien à faire pour l’instant')}</strong>
          <p className="muted">{tr('Ajoute une tâche ci-dessus ou utilise une liste à cocher dans n’importe quelle note.')}</p>
        </div>
      ) : groupByNote ? (
        <div className="tasks-group-list">
          {grouped.map(group => (
            <div key={group.noteId} className="task-note-group">
              <button
                type="button"
                className="task-note-group-header"
                onClick={() => onOpenNote(group.noteId)}
              >
                <span>{group.noteTitle === 'Sans titre' ? tr('Sans titre') : group.noteTitle}</span>
                <ExternalLink size={14} />
              </button>
              <div className="tasks-list">{group.items.map(t => renderRow(t, false))}</div>
            </div>
          ))}
        </div>
      ) : (
        <div className="tasks-list">{filteredTasks.map(t => renderRow(t, true))}</div>
      )}
    </section>
  )
}
