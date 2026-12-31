import { useMemo, useState } from 'react'
import {
  Bell,
  Calendar,
  Check,
  CheckSquare,
  Clock,
  Edit3,
  EllipsisVertical,
  ExternalLink,
  FolderInput,
  Plus,
  Repeat,
  Square,
  Trash2,
  X,
} from 'lucide-react'
import { tr } from './locale'
import {
  DUE_BUCKET_ORDER,
  bucketForTimestamp,
  formatLocalDateTimeShort,
  recurrenceLabel,
  type DueBucket,
  type PlumeReminderItem,
  type PlumeTaskItem,
  type TaskMetaPatch,
  type TaskRecurrence,
  type TaskTargetNote,
} from './tasks'

export type TaskFilter = 'all' | 'open' | 'done'
export type TaskViewMode = 'due' | 'note'

export interface TasksViewProps {
  tasks: PlumeTaskItem[]
  noteReminders: PlumeReminderItem[]
  targetNotes: TaskTargetNote[]
  onAddTask: (text: string, targetNoteId: string | null, meta?: TaskMetaPatch) => void
  onToggleTask: (task: PlumeTaskItem) => void
  onRenameTask: (task: PlumeTaskItem, nextText: string) => void
  onUpdateTaskMeta: (task: PlumeTaskItem, meta: TaskMetaPatch) => void
  onMoveTask: (task: PlumeTaskItem, targetNoteId: string) => void
  onDeleteTask: (task: PlumeTaskItem) => void
  onClearNoteReminder: (noteId: string) => void
  onOpenNote: (noteId: string) => void
}

function toLocalDatetimeInput(ms: number | null | undefined): string {
  if (!ms || !Number.isFinite(ms)) return ''
  const d = new Date(ms)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

function bucketTitle(bucket: DueBucket): string {
  switch (bucket) {
    case 'overdue': return tr('En retard')
    case 'today': return tr('Aujourd’hui')
    case 'tomorrow': return tr('Demain')
    case 'week': return tr('Cette semaine')
    case 'later': return tr('Plus tard')
    case 'none': return tr('Sans échéance')
  }
}

export function TasksView({
  tasks,
  noteReminders,
  targetNotes,
  onAddTask,
  onToggleTask,
  onRenameTask,
  onUpdateTaskMeta,
  onMoveTask,
  onDeleteTask,
  onClearNoteReminder,
  onOpenNote,
}: TasksViewProps) {
  const [draft, setDraft] = useState('')
  const [selectedNoteId, setSelectedNoteId] = useState<string>('')
  const [quickDue, setQuickDue] = useState<string>('')
  const [showQuickCalendar, setShowQuickCalendar] = useState(false)
  const [filter, setFilter] = useState<TaskFilter>('all')
  const [viewMode, setViewMode] = useState<TaskViewMode>('due')
  const [editingTaskId, setEditingTaskId] = useState<string | null>(null)
  const [editingText, setEditingText] = useState('')
  const [openMenuId, setOpenMenuId] = useState<string | null>(null)
  const [metaDialogTask, setMetaDialogTask] = useState<PlumeTaskItem | null>(null)
  const [metaDueDraft, setMetaDueDraft] = useState('')
  const [metaReminderDraft, setMetaReminderDraft] = useState('')
  const [metaRecurrenceDraft, setMetaRecurrenceDraft] = useState<TaskRecurrence | ''>('')
  const [moveDialogTask, setMoveDialogTask] = useState<PlumeTaskItem | null>(null)
  const [moveTargetId, setMoveTargetId] = useState<string>('')

  const nowMs = Date.now()
  const openCount = useMemo(() => tasks.filter(t => !t.checked).length, [tasks])
  const doneCount = useMemo(() => tasks.filter(t => t.checked).length, [tasks])

  const filteredTasks = useMemo(() => {
    if (filter === 'open') return tasks.filter(t => !t.checked)
    if (filter === 'done') return tasks.filter(t => t.checked)
    return tasks
  }, [tasks, filter])

  const groupedByNote = useMemo(() => {
    const map = new Map<string, { noteId: string; noteTitle: string; items: PlumeTaskItem[] }>()
    for (const task of filteredTasks) {
      const existing = map.get(task.noteId)
      if (existing) existing.items.push(task)
      else map.set(task.noteId, { noteId: task.noteId, noteTitle: task.noteTitle, items: [task] })
    }
    return Array.from(map.values())
  }, [filteredTasks])

  const groupedByDue = useMemo(() => {
    const map = new Map<DueBucket, { tasks: PlumeTaskItem[]; reminders: PlumeReminderItem[] }>()
    for (const b of DUE_BUCKET_ORDER) map.set(b, { tasks: [], reminders: [] })
    for (const task of filteredTasks) {
      const b = task.checked ? 'none' : bucketForTimestamp(task.dueAt, nowMs)
      map.get(b)!.tasks.push(task)
    }
    if (filter !== 'done') {
      for (const rem of noteReminders) {
        const b = bucketForTimestamp(rem.reminderAt, nowMs)
        map.get(b)!.reminders.push(rem)
      }
    }
    return DUE_BUCKET_ORDER
      .map(bucket => ({ bucket, ...map.get(bucket)! }))
      .filter(g => g.tasks.length > 0 || g.reminders.length > 0)
  }, [filteredTasks, filter, noteReminders, nowMs])

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    const clean = draft.trim()
    if (!clean) return
    const dueMs = quickDue ? new Date(quickDue).getTime() : null
    onAddTask(
      clean,
      selectedNoteId || null,
      dueMs && Number.isFinite(dueMs) ? { dueAt: dueMs } : undefined,
    )
    setDraft('')
    setQuickDue('')
    setShowQuickCalendar(false)
  }

  const startEdit = (task: PlumeTaskItem) => {
    setOpenMenuId(null)
    setEditingTaskId(task.id)
    setEditingText(task.text)
  }

  const commitEdit = (task: PlumeTaskItem) => {
    const clean = editingText.trim()
    if (clean && clean !== task.text) onRenameTask(task, clean)
    setEditingTaskId(null)
    setEditingText('')
  }

  const openMetaDialog = (task: PlumeTaskItem) => {
    setOpenMenuId(null)
    setMetaDialogTask(task)
    setMetaDueDraft(toLocalDatetimeInput(task.dueAt))
    setMetaReminderDraft(toLocalDatetimeInput(task.reminderAt))
    setMetaRecurrenceDraft(task.recurrence ?? '')
  }

  const saveMetaDialog = () => {
    if (!metaDialogTask) return
    const dueAt = metaDueDraft ? new Date(metaDueDraft).getTime() : null
    const reminderAt = metaReminderDraft ? new Date(metaReminderDraft).getTime() : null
    onUpdateTaskMeta(metaDialogTask, {
      dueAt: dueAt && Number.isFinite(dueAt) ? dueAt : null,
      reminderAt: reminderAt && Number.isFinite(reminderAt) ? reminderAt : null,
      recurrence: metaRecurrenceDraft || null,
    })
    setMetaDialogTask(null)
  }

  const applyPresetDue = (kind: 'today' | 'tomorrow' | 'week') => {
    const d = new Date()
    if (kind === 'today') {
      if (d.getHours() < 17) d.setHours(18, 0, 0, 0)
      else d.setTime(d.getTime() + 2 * 3600_000)
    } else if (kind === 'tomorrow') {
      d.setDate(d.getDate() + 1)
      d.setHours(8, 0, 0, 0)
    } else {
      d.setDate(d.getDate() + 7)
      d.setHours(8, 0, 0, 0)
    }
    setMetaDueDraft(toLocalDatetimeInput(d.getTime()))
  }

  const renderReminderRow = (rem: PlumeReminderItem) => {
    const overdue = rem.reminderAt < nowMs
    return (
      <div key={rem.id} className={`task-row task-reminder-row${overdue ? ' is-overdue' : ''}`} data-testid={`reminder_row_${rem.noteId}`}>
        <span className="task-reminder-icon" aria-hidden="true">
          <Bell size={18} />
        </span>
        <button type="button" className="task-row-body task-reminder-open" onClick={() => onOpenNote(rem.noteId)}>
          <span className="task-row-text">{rem.noteTitle === 'Sans titre' ? tr('Sans titre') : rem.noteTitle}</span>
          <span className="task-meta-row">
            <span className={`task-meta-badge${overdue ? ' overdue' : ''}`}>
              <Bell size={12} />
              {formatLocalDateTimeShort(rem.reminderAt, nowMs)}
            </span>
            <span className="task-meta-badge subtle">{tr('Rappel de note')}</span>
          </span>
        </button>
        <button
          type="button"
          className="icon-button"
          title={tr('Retirer le rappel')}
          aria-label={tr('Retirer le rappel')}
          onClick={() => onClearNoteReminder(rem.noteId)}
        >
          <X size={16} />
        </button>
      </div>
    )
  }

  const renderRow = (task: PlumeTaskItem, showNoteBadge: boolean) => {
    const isEditing = editingTaskId === task.id
    const overdue = !task.checked && typeof task.dueAt === 'number' && task.dueAt < nowMs
    return (
      <div
        key={task.id}
        className={`task-row${task.checked ? ' done' : ''}${overdue ? ' is-overdue' : ''}`}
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
              {(showNoteBadge || task.dueAt || task.reminderAt || task.recurrence) && (
                <div className="task-meta-row">
                  {task.dueAt && (
                    <button
                      type="button"
                      className={`task-meta-badge${overdue ? ' overdue' : ''}`}
                      onClick={() => openMetaDialog(task)}
                    >
                      <Calendar size={12} />
                      <span>{formatLocalDateTimeShort(task.dueAt, nowMs)}</span>
                    </button>
                  )}
                  {task.reminderAt && (
                    <span className="task-meta-badge">
                      <Bell size={12} />
                      <span>{formatLocalDateTimeShort(task.reminderAt, nowMs)}</span>
                    </span>
                  )}
                  {task.recurrence && (
                    <span className="task-meta-badge">
                      <Repeat size={12} />
                      <span>{tr(recurrenceLabel(task.recurrence))}</span>
                    </span>
                  )}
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
                </div>
              )}
            </>
          )}
        </div>

        {!isEditing && (
          <div className="task-row-actions menu-anchor">
            <button
              type="button"
              className="icon-button"
              onClick={() => setOpenMenuId(prev => (prev === task.id ? null : task.id))}
              title={tr('Options de la tâche')}
              aria-label={tr('Options de la tâche')}
              aria-expanded={openMenuId === task.id}
              data-testid={`task_menu_${task.itemId}`}
            >
              <EllipsisVertical size={17} />
            </button>
            {openMenuId === task.id && (
              <div className="dropdown task-row-dropdown" role="menu">
                <button type="button" onClick={() => startEdit(task)}>
                  <Edit3 size={15} />{tr('Modifier')}
                </button>
                <button type="button" onClick={() => openMetaDialog(task)}>
                  <Calendar size={15} />{tr('Échéance et répétition')}
                </button>
                {targetNotes.length > 1 && (
                  <button
                    type="button"
                    onClick={() => {
                      setOpenMenuId(null)
                      const firstOther = targetNotes.find(n => n.id !== task.noteId)
                      setMoveTargetId(firstOther?.id ?? '')
                      setMoveDialogTask(task)
                    }}
                  >
                    <FolderInput size={15} />{tr('Déplacer vers une liste/note')}
                  </button>
                )}
                <button type="button" onClick={() => { setOpenMenuId(null); onOpenNote(task.noteId) }}>
                  <ExternalLink size={15} />{tr('Ouvrir la note')}
                </button>
                <hr className="menu-divider" />
                <button
                  type="button"
                  className="danger"
                  onClick={() => { setOpenMenuId(null); onDeleteTask(task) }}
                >
                  <Trash2 size={15} />{tr('Supprimer')}
                </button>
              </div>
            )}
          </div>
        )}
      </div>
    )
  }

  const hasAnything = groupedByDue.length > 0 || (viewMode === 'note' && groupedByNote.length > 0)

  return (
    <section className="tasks-view" data-testid="tasks_view">
      <header className="tasks-header">
        <div>
          <h1>{tr('Tâches')}</h1>
          <p className="muted">
            {openCount} {tr('à faire')} · {doneCount} {tr('terminées')}
            {noteReminders.length > 0 ? ` · ${noteReminders.length} ${tr('rappels')}` : ''}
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
          type="button"
          className={`icon-button${quickDue ? ' active' : ''}`}
          aria-label={tr('Échéance')}
          title={tr('Échéance')}
          onClick={() => setShowQuickCalendar(v => !v)}
          data-testid="task_quick_due_btn"
        >
          <Calendar size={18} />
        </button>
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
        {showQuickCalendar && (
          <div className="task-quick-due-row">
            <input
              type="datetime-local"
              value={quickDue}
              onChange={e => setQuickDue(e.target.value)}
              aria-label={tr('Date et heure d’échéance')}
            />
            {quickDue && (
              <button type="button" className="chip" onClick={() => setQuickDue('')}>
                {tr('Effacer')}
              </button>
            )}
          </div>
        )}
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

        <div className="tasks-view-toggle" role="tablist" aria-label={tr('Organisation des tâches')}>
          <button
            type="button"
            className={`filter-chip${viewMode === 'due' ? ' active' : ''}`}
            onClick={() => setViewMode('due')}
            aria-pressed={viewMode === 'due'}
            data-testid="task_view_due"
          >
            <Calendar size={14} />{tr('Par échéance')}
          </button>
          <button
            type="button"
            className={`filter-chip${viewMode === 'note' ? ' active' : ''}`}
            onClick={() => setViewMode('note')}
            aria-pressed={viewMode === 'note'}
            data-testid="task_view_note"
          >
            {tr('Par liste/note')}
          </button>
        </div>
      </div>

      {!hasAnything ? (
        <div className="empty-state tasks-empty">
          <CheckSquare size={36} className="muted" />
          <strong>{tr('Rien à faire pour l’instant')}</strong>
          <p className="muted">{tr('Ajoute une tâche ci-dessus ou utilise une liste à cocher dans n’importe quelle note.')}</p>
        </div>
      ) : viewMode === 'note' ? (
        <div className="tasks-group-list">
          {noteReminders.length > 0 && filter !== 'done' && (
            <div className="task-note-group">
              <div className="task-due-group-header">
                <Bell size={14} />
                <span>{tr('Rappels de notes')}</span>
                <span className="task-group-count">{noteReminders.length}</span>
              </div>
              <div className="tasks-list">{noteReminders.map(renderReminderRow)}</div>
            </div>
          )}
          {groupedByNote.map(group => (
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
        <div className="tasks-group-list">
          {groupedByDue.map(group => (
            <div key={group.bucket} className={`task-note-group bucket-${group.bucket}`}>
              <div className="task-due-group-header">
                <span>{bucketTitle(group.bucket)}</span>
                <span className="task-group-count">{group.tasks.length + group.reminders.length}</span>
              </div>
              <div className="tasks-list">
                {group.reminders.map(renderReminderRow)}
                {group.tasks.map(t => renderRow(t, true))}
              </div>
            </div>
          ))}
        </div>
      )}

      {metaDialogTask && (
        <div className="comparison-backdrop" onClick={() => setMetaDialogTask(null)}>
          <section className="setting-card task-meta-dialog" role="dialog" aria-modal="true" aria-label={tr('Échéance et répétition')} onClick={e => e.stopPropagation()}>
            <div className="modal-header">
              <h2>{tr('Échéance et répétition')}</h2>
              <button type="button" className="icon-button" aria-label={tr('Fermer')} onClick={() => setMetaDialogTask(null)}><X size={18} /></button>
            </div>
            <p className="muted">{metaDialogTask.text}</p>
            <div className="meta-section">
              <div className="meta-section-header">
                <strong>{tr('Échéance')}</strong>
                {metaDueDraft && (
                  <button type="button" className="chip" onClick={() => setMetaDueDraft('')}>{tr('Retirer')}</button>
                )}
              </div>
              <div className="chips">
                <button type="button" className="chip" onClick={() => applyPresetDue('today')}><Clock size={13} />{tr('Aujourd’hui')}</button>
                <button type="button" className="chip" onClick={() => applyPresetDue('tomorrow')}><Clock size={13} />{tr('Demain (08:00)')}</button>
                <button type="button" className="chip" onClick={() => applyPresetDue('week')}><Clock size={13} />{tr('Sem. prochaine')}</button>
              </div>
              <input type="datetime-local" value={metaDueDraft} onChange={e => setMetaDueDraft(e.target.value)} aria-label={tr('Échéance (heure locale)')} />
            </div>
            <hr className="menu-divider" />
            <div className="meta-section">
              <div className="meta-section-header">
                <strong>{tr('Rappel')}</strong>
                <div className="chips">
                  {metaDueDraft && (
                    <button type="button" className={`chip${metaReminderDraft === metaDueDraft ? ' selected' : ''}`} onClick={() => setMetaReminderDraft(metaDueDraft)}>
                      {tr('À l’échéance')}
                    </button>
                  )}
                  {metaReminderDraft && (
                    <button type="button" className="chip" onClick={() => setMetaReminderDraft('')}>{tr('Retirer')}</button>
                  )}
                </div>
              </div>
              <input type="datetime-local" value={metaReminderDraft} onChange={e => setMetaReminderDraft(e.target.value)} aria-label={tr('Rappel')} />
            </div>
            <hr className="menu-divider" />
            <label className="sort-field">
              <strong>{tr('Répétition')}</strong>
              <select value={metaRecurrenceDraft} onChange={e => setMetaRecurrenceDraft(e.target.value as TaskRecurrence | '')}>
                <option value="">{tr('Aucune')}</option>
                <option value="daily">{tr('Tous les jours')}</option>
                <option value="weekdays">{tr('Jours ouvrés')}</option>
                <option value="weekly">{tr('Chaque semaine')}</option>
                <option value="monthly">{tr('Chaque mois')}</option>
                <option value="yearly">{tr('Chaque année')}</option>
              </select>
            </label>
            <div className="setting-actions">
              <button type="button" className="soft-button" onClick={saveMetaDialog}>{tr('Enregistrer')}</button>
              <button
                type="button"
                className="chip"
                onClick={() => {
                  setMetaDueDraft('')
                  setMetaReminderDraft('')
                  setMetaRecurrenceDraft('')
                }}
              >
                {tr('Tout effacer')}
              </button>
              <button type="button" className="chip" onClick={() => setMetaDialogTask(null)}>{tr('Annuler')}</button>
            </div>
          </section>
        </div>
      )}

      {moveDialogTask && (
        <div className="comparison-backdrop" onClick={() => setMoveDialogTask(null)}>
          <section className="setting-card task-meta-dialog" role="dialog" aria-modal="true" aria-label={tr('Déplacer vers une liste/note')} onClick={e => e.stopPropagation()}>
            <div className="modal-header">
              <h2>{tr('Déplacer vers une liste/note')}</h2>
              <button type="button" className="icon-button" aria-label={tr('Fermer')} onClick={() => setMoveDialogTask(null)}><X size={18} /></button>
            </div>
            <label className="sort-field">
              {tr('Destination')}
              <select value={moveTargetId} onChange={e => setMoveTargetId(e.target.value)}>
                {targetNotes.filter(n => n.id !== moveDialogTask.noteId).map(n => (
                  <option key={n.id} value={n.id}>
                    {n.title === 'Sans titre' ? tr('Sans titre') : n.title}
                  </option>
                ))}
              </select>
            </label>
            <div className="setting-actions">
              <button
                type="button"
                className="soft-button"
                disabled={!moveTargetId}
                onClick={() => {
                  if (moveTargetId) onMoveTask(moveDialogTask, moveTargetId)
                  setMoveDialogTask(null)
                }}
              >
                {tr('Déplacer')}
              </button>
              <button type="button" className="chip" onClick={() => setMoveDialogTask(null)}>{tr('Annuler')}</button>
            </div>
          </section>
        </div>
      )}
    </section>
  )
}
