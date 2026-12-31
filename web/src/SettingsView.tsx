import { useState, type ReactNode, type RefObject } from 'react'
import { Download, ExternalLink, FileText, FolderOpen, KeyRound, Lock, RefreshCw, ShieldCheck, Trash2, Upload } from 'lucide-react'
import { StorageSettings } from './StorageSettings'
import { exportBackup } from './backup'
import { language, local, saveLanguage, tr, type Language } from './locale'
import { colors, cleanMarkdownExcerpt, noteMarkdown, type Note, type NoteColor } from './notes'
import {
  colorDisplayName, sortLabels, type DefaultNoteMode, type EditorFontChoice,
  type LineSpacingChoice, type SortKey, type SyncLogEntry, type Theme, type VaultAutoLock,
} from './prefs'
import type { StorageProvider } from './providers'
import type { ConflictStrategy } from './sync'

interface SettingsProps {
  provider: StorageProvider | null
  storageKey: string
  syncing: boolean
  importing: boolean
  ready: boolean
  lastSync: number | null
  notes: Note[]
  issues: Note[]
  trashedCount: number
  archivedCount: number
  autoSync: number
  syncOnLaunch: boolean
  conflictStrategy: ConflictStrategy
  locale: Language
  theme: Theme
  sort: SortKey
  pinnedFirst: boolean
  defaultMode: DefaultNoteMode
  defaultSize: number
  editorFont: EditorFontChoice
  lineSpacing: LineSpacingChoice
  previewLines: number
  showWordCount: boolean
  smartPaste: boolean
  smartAutoColor: boolean
  drawingEnabled: boolean
  voiceEnabled: boolean
  tasksEnabled: boolean
  colorLabels: Partial<Record<NoteColor, string>>
  vaultAutoLock: VaultAutoLock
  vaultSearchCode: string
  syncLogs: SyncLogEntry[]
  canInstall: boolean
  importInput: RefObject<HTMLInputElement | null>
  folderInput: RefObject<HTMLInputElement | null>
  backupInput: RefObject<HTMLInputElement | null>
  onConnect: (provider: StorageProvider) => Promise<void>
  onSync: () => void
  onDisconnect: () => void
  onToggleWorkspace: () => void
  onCompare: (note: Note) => void
  onInstall: () => void
  onSetAutoSync: (value: number) => void
  onSetSyncOnLaunch: (value: boolean) => void
  onSetConflictStrategy: (value: ConflictStrategy) => void
  onSetLocale: (lang: Language) => void
  onSetTheme: (value: Theme) => void
  onSetSort: (value: SortKey) => void
  onSetPinnedFirst: (value: boolean) => void
  onSetDefaultMode: (value: DefaultNoteMode) => void
  onSetDefaultSize: (value: number) => void
  onSetEditorFont: (value: EditorFontChoice) => void
  onSetLineSpacing: (value: LineSpacingChoice) => void
  onSetPreviewLines: (value: number) => void
  onSetShowWordCount: (value: boolean) => void
  onSetSmartPaste: (value: boolean) => void
  onSetSmartAutoColor: (value: boolean) => void
  onSetDrawingEnabled: (value: boolean) => void
  onSetVoiceEnabled: (value: boolean) => void
  onSetTasksEnabled: (value: boolean) => void
  onSetColorLabel: (color: NoteColor, value: string) => void
  onResetColorLabels: () => void
  linkedSources: ReactNode
  onOpenVault: () => void
  onSetVaultAutoLock: (value: VaultAutoLock) => void
  onChangeVaultPassword: () => void
  onSetVaultSearchCode: (value: string) => void
  onClearLogs: () => void
  onOpenTrash: () => void
  onOpenArchives: () => void
  onMessage: (msg: string) => void
}

export function SettingsView(props: SettingsProps) {
  const {
    provider, storageKey, syncing, importing, ready, lastSync, notes, issues, trashedCount, archivedCount,
    autoSync, syncOnLaunch, conflictStrategy, locale, theme, sort, pinnedFirst, defaultMode,
    defaultSize, editorFont, lineSpacing, previewLines, showWordCount, smartPaste, smartAutoColor,
    drawingEnabled, voiceEnabled, tasksEnabled,
    colorLabels, vaultAutoLock, vaultSearchCode, syncLogs, canInstall, importInput, folderInput, backupInput,
  } = props

  const formatTime = (ms: number) => new Intl.DateTimeFormat(language(), { dateStyle: 'short', timeStyle: 'short' }).format(ms)

  return (
    <div className="settings-content">
      <section className="setting-card hero-sync-card">
        <div className="hero-sync-row">
          <div>
            <h2>{tr('Synchronisation')}</h2>
            <p>
              {provider ? provider.label : tr('Stockage local')} · {tr('Dernière synchro')}:{' '}
              <strong>{lastSync ? formatTime(lastSync) : tr('Jamais')}</strong>
            </p>
          </div>
          {provider && (
            <button type="button" className="soft-button" disabled={syncing || importing || !ready} onClick={props.onSync}>
              <RefreshCw size={17} />{syncing ? tr('Synchronisation…') : tr('Synchroniser maintenant')}
            </button>
          )}
        </div>
      </section>

      <StorageSettings
        connected={provider?.label ?? ''}
        isFolderConnected={provider?.key.startsWith('folder:') ?? false}
        busy={syncing || importing || !ready}
        onConnect={props.onConnect}
        onSync={props.onSync}
        onDisconnect={props.onDisconnect}
        onStatus={props.onMessage}
      />

      {(storageKey || provider) && (
        <button className="chip" disabled={syncing || importing} onClick={props.onToggleWorkspace}>
          {storageKey ? tr('Voir les notes locales') : tr('Voir les notes synchronisées')}
        </button>
      )}

      {!!issues.length && (
        <section className="setting-card">
          <h2>{tr('Notes à vérifier')}</h2>
          {issues.map(note => (
            <div key={note.id} className="issue-row">
              <strong>{note.title || tr('Sans titre')}</strong>
              <p>{tr(note.connection?.issue ?? '')}</p>
              {provider && note.connection?.issue === 'Versions Web et distante différentes.' && (
                <button className="chip" disabled={syncing} onClick={() => props.onCompare(note)}>
                  {tr('Comparer les versions')}
                </button>
              )}
            </div>
          ))}
        </section>
      )}

      <section className="setting-card">
        <h2>{tr('Synchronisation')}</h2>
        <label className="sort-field">
          {tr('Synchronisation automatique')}
          <select value={autoSync} onChange={event => props.onSetAutoSync(Number(event.target.value))}>
            <option value={0}>{tr('Manuelle')}</option>
            <option value={5}>{tr('Toutes les 5 minutes')}</option>
            <option value={15}>{tr('Toutes les 15 minutes')}</option>
            <option value={30}>{tr('Toutes les 30 minutes')}</option>
            <option value={60}>{tr('Toutes les heures')}</option>
          </select>
        </label>
        <label className="sort-field">
          <input type="checkbox" checked={syncOnLaunch} onChange={event => props.onSetSyncOnLaunch(event.target.checked)} />
          {tr('Synchronisation à l’ouverture')}
        </label>
        <label className="sort-field">
          {tr('Gestion des conflits')}
          <select value={conflictStrategy} onChange={event => props.onSetConflictStrategy(event.target.value as ConflictStrategy)}>
            <option value="ask">{tr('Garder les deux (demander)')}</option>
            <option value="remote">{tr('Priorité dossier / serveur')}</option>
            <option value="local">{tr('Priorité locale')}</option>
          </select>
        </label>
        <p className="subtle">
          {conflictStrategy === 'ask'
            ? tr('Si une note a été modifiée des deux côtés, conserve les deux versions du texte (crée une copie de conflit). Les métadonnées les plus récentes sont fusionnées note par note.')
            : conflictStrategy === 'remote'
              ? tr('En cas de conflit, remplace la copie locale par celle du dossier/serveur.')
              : tr('En cas de conflit, écrase le dossier/serveur avec la version de cet appareil.')}
        </p>
      </section>

      <section className="setting-card">
        <h2>{tr('Éditeur & Organisation')}</h2>
        <label className="sort-field">
          {tr('Mode par défaut (+)')}
          <select value={defaultMode} onChange={event => props.onSetDefaultMode(event.target.value as DefaultNoteMode)}>
            <option value="ask">{tr('Toujours demander')}</option>
            <option value="MARKDOWN">{tr('Créer une note')}</option>
            <option value="CHECKLIST">Checklist</option>
          </select>
        </label>
        <label className="sort-field">
          {tr('Tri des notes')}
          <select value={sort} onChange={event => props.onSetSort(event.target.value as SortKey)}>
            {Object.entries(sortLabels).map(([key, label]) => <option key={key} value={key}>{tr(label)}</option>)}
          </select>
        </label>
        <label className="sort-field">
          <input type="checkbox" checked={pinnedFirst} onChange={event => props.onSetPinnedFirst(event.target.checked)} />
          {tr('Notes épinglées en premier')}
        </label>
        <label className="sort-field">
          {tr('Taille du texte par défaut')}
          <select value={defaultSize} onChange={event => props.onSetDefaultSize(Number(event.target.value))}>
            {[14, 16, 18, 20, 24].map(size => <option key={size} value={size}>{size} px</option>)}
          </select>
        </label>
        <label className="sort-field">
          {tr('Police de l’éditeur')}
          <select value={editorFont} onChange={event => props.onSetEditorFont(event.target.value as EditorFontChoice)}>
            <option value="DEFAULT">{tr('Défaut')}</option>
            <option value="SANS">{tr('Moderne')}</option>
            <option value="SERIF">{tr('Éditorial')}</option>
            <option value="MONO">{tr('Monospace')}</option>
          </select>
        </label>
        <label className="sort-field">
          {tr('Interligne')}
          <select value={lineSpacing} onChange={event => props.onSetLineSpacing(event.target.value as LineSpacingChoice)}>
            <option value="COMPACT">{tr('Compact')}</option>
            <option value="COMFORTABLE">{tr('Confort')}</option>
            <option value="SPACIOUS">{tr('Aéré')}</option>
          </select>
        </label>
        <label className="sort-field">
          {tr('Lignes d’aperçu sur les cartes')}
          <select value={previewLines} onChange={event => props.onSetPreviewLines(Number(event.target.value))}>
            {[2, 3, 4, 5].map(n => <option key={n} value={n}>{n}</option>)}
          </select>
        </label>
        <label className="sort-field">
          <input type="checkbox" checked={showWordCount} onChange={event => props.onSetShowWordCount(event.target.checked)} />
          {tr('Afficher le compteur de mots')}
        </label>
        <label className="sort-field">
          <input type="checkbox" checked={smartPaste} onChange={event => props.onSetSmartPaste(event.target.checked)} />
          {tr('Collage intelligent')}
        </label>
        <label className="sort-field">
          <input type="checkbox" checked={smartAutoColor} onChange={event => props.onSetSmartAutoColor(event.target.checked)} />
          {tr('Couleur automatique intelligente')}
        </label>
      </section>

      <section className="setting-card" data-testid="settings_features_card">
        <h2>{tr('Fonctionnalités')}</h2>
        <p className="subtle">{tr('Active ou masque chaque outil sans jamais supprimer tes données existantes.')}</p>
        <label className="sort-field">
          <input
            type="checkbox"
            checked={drawingEnabled}
            onChange={event => props.onSetDrawingEnabled(event.target.checked)}
            data-testid="toggle_feature_drawing"
          />
          {tr('Dessin')}
        </label>
        <label className="sort-field">
          <input
            type="checkbox"
            checked={voiceEnabled}
            onChange={event => props.onSetVoiceEnabled(event.target.checked)}
            data-testid="toggle_feature_voice"
          />
          {tr('Notes vocales')}
        </label>
        <label className="sort-field">
          <input
            type="checkbox"
            checked={tasksEnabled}
            onChange={event => props.onSetTasksEnabled(event.target.checked)}
            data-testid="toggle_feature_tasks"
          />
          {tr('Tâches')}
        </label>
      </section>

      <section className="setting-card">
        <h2>{tr('Sécurité du coffre')}</h2>
        <div className="setting-actions">
          <button type="button" className="soft-button" onClick={props.onOpenVault}>
            <Lock size={17} />{tr('Ouvrir les notes privées')}
          </button>
          <button type="button" className="chip" onClick={props.onChangeVaultPassword}>
            <KeyRound size={16} />{tr('Changer le mot de passe maître')}
          </button>
        </div>
        <label className="sort-field">
          {tr('Verrouillage du coffre')}
          <select value={vaultAutoLock} onChange={event => props.onSetVaultAutoLock(event.target.value as VaultAutoLock)}>
            <option value="IMMEDIATE">{tr('Immédiat')}</option>
            <option value="ONE_MINUTE">{tr('1 minute')}</option>
            <option value="MANUAL">{tr('Manuelle')}</option>
          </select>
        </label>
        <label className="sort-field">
          {tr('Code secret de recherche')}
          <input
            type="text"
            className="short-input"
            value={vaultSearchCode}
            placeholder="#vault"
            onChange={event => props.onSetVaultSearchCode(event.target.value)}
          />
        </label>
      </section>

      <section className="setting-card">
        <h2>{tr('Stockage local')}</h2>
        <p>{tr('Les notes sont conservées dans ce navigateur et restent accessibles hors ligne après le premier chargement.')}</p>
        <div className="setting-actions">
          <button className="soft-button" disabled={!ready || importing} onClick={() => importInput.current?.click()}>
            <FileText size={17} />{tr('Importer des fichiers')}
          </button>
          <button className="soft-button secondary" disabled={!ready || importing} onClick={() => folderInput.current?.click()}>
            <FolderOpen size={18} />{tr('Importer un dossier Plume')}
          </button>
        </div>
        {canInstall && (
          <div className="setting-actions">
            <button className="chip" onClick={props.onInstall}>{tr('Installer Plume')}</button>
          </div>
        )}
      </section>

      {props.linkedSources}

      <section className="setting-card">
        <h2>{tr('Sauvegarde et restauration')}</h2>
        <div className="setting-actions">
          <button
            className="soft-button"
            disabled={!ready || importing || syncing}
            onClick={() => void exportBackup(notes).catch(error => props.onMessage(error instanceof Error ? tr(error.message) : tr('Export impossible.')))}
          >
            <Download size={18} />{tr('Exporter une sauvegarde ZIP')}
          </button>
          <button className="soft-button secondary" disabled={!ready || importing || syncing} onClick={() => backupInput.current?.click()}>
            <Upload size={18} />{tr('Restaurer une sauvegarde ZIP')}
          </button>

        </div>
      </section>

      <section className="setting-card">
        <h2>{tr('Apparence & Langue')}</h2>
        <label className="sort-field">
          {tr('Langue')}
          <select
            value={locale}
            onChange={event => {
              const next = event.target.value as Language
              saveLanguage(next)
              props.onSetLocale(next)
            }}
          >
            <option value="fr">Français</option>
            <option value="en">English</option>
            <option value="es">Español</option>
          </select>
        </label>
        <div className="chips">
          {([['paper', tr('Papier chaud')], ['dark', tr('Encre nocturne')], ['system', tr('Système')]] as const).map(([value, name]) => (
            <button key={value} className={`chip ${theme === value ? 'selected' : ''}`} aria-pressed={theme === value} onClick={() => props.onSetTheme(value)}>
              {name}
            </button>
          ))}
        </div>
        <details className="color-labels-block">
          <summary className="color-labels-header">
            <strong>{tr('Noms des couleurs')}</strong>
            <span className="color-dots-mini" aria-hidden="true">
              {(Object.keys(colors) as NoteColor[]).map(color => (
                <span key={color} className="color-dot-mini" style={{ background: colors[color][1], borderColor: colors[color][3] }} />
              ))}
            </span>
          </summary>
          <div className="color-labels-grid">
            {(Object.keys(colors) as NoteColor[]).map(color => (
              <label key={color} className="color-label-item">
                <span className="color-dot" style={{ background: colors[color][1], borderColor: colors[color][3] }} />
                <input
                  type="text"
                  value={colorLabels[color] ?? ''}
                  placeholder={tr(colors[color][0])}
                  aria-label={colorDisplayName(color, colorLabels)}
                  onChange={event => props.onSetColorLabel(color, event.target.value)}
                />
              </label>
            ))}
          </div>
          <div className="setting-actions">
            <button type="button" className="chip" onClick={props.onResetColorLabels}>{tr('Réinitialiser les noms')}</button>
          </div>
        </details>
      </section>

      <section className="setting-card">
        <h2>{tr('Archives')} &amp; {tr('Corbeille')}</h2>
        <div className="setting-actions">
          <button className="chip" onClick={props.onOpenArchives}>
            {tr('Voir les archives (')}{archivedCount})
          </button>
          <button className="chip" onClick={props.onOpenTrash}>
            <Trash2 size={16} />{tr('Voir les notes supprimées (')}{trashedCount})
          </button>
        </div>
      </section>

      {syncLogs.length > 0 && (
        <section className="setting-card">
          <div className="modal-header">
            <h2>{tr('Journal de synchronisation')}</h2>
            <button type="button" className="chip" onClick={props.onClearLogs}>{tr('Effacer le journal')}</button>
          </div>
          <div className="sync-log-list">
            {syncLogs.slice(0, 10).map(entry => (
              <div key={entry.id} className={`sync-log-row ${entry.isError ? 'error' : ''}`}>
                <span>{formatTime(entry.at)} · {entry.provider}</span>
                <strong>{entry.message}</strong>
              </div>
            ))}
          </div>
        </section>
      )}

      <section className="setting-card credits-card">
        <div className="credits-header">
          <span className="credits-badge"><ShieldCheck size={18} /> Plume v2.0 · Web</span>
        </div>
        <h2>{tr('À propos & Crédits')}</h2>
        <p>{tr('Carnet de notes hors ligne minimaliste : texte enrichi, Markdown, coffre-fort chiffré AES-256 et synchronisation libre.')}</p>
        <p><strong>{tr('Créé par')}</strong> : xcn (xcn02)</p>
        <div className="setting-actions">
          <a
            className="chip"
            href="https://github.com/xcn02/Plume"
            target="_blank"
            rel="noopener noreferrer"
          >
            <ExternalLink size={15} /> GitHub · xcn02/Plume
          </a>
        </div>
        <p className="subtle">
          <strong>{tr('Technologies & Crédits')}</strong> : React, Vite, Marked, DOMPurify, Turndown, fflate, idb, Lucide Icons, WebCrypto AES-256-GCM, Fraunces · Plus Jakarta Sans · JetBrains Mono.
        </p>
      </section>
    </div>
  )
}

export function TrashView({
  trashed,
  onRestore,
  onDeleteForever,
  onEmptyTrash,
}: {
  trashed: Note[]
  onRestore: (note: Note) => void
  onDeleteForever: (note: Note) => void
  onEmptyTrash: () => void
}) {
  const [confirmTarget, setConfirmTarget] = useState<'all' | Note | null>(null)
  return (
    <section className="settings-content" aria-label={tr('Notes supprimées')}>
      {trashed.length > 0 && (
        <div className="setting-actions">
          <button type="button" className="chip danger-chip" onClick={() => setConfirmTarget('all')}>
            <Trash2 size={15} />{tr('Vider la corbeille')}
          </button>
        </div>
      )}
      {!trashed.length && <p className="subtle">{tr('La corbeille est vide.')}</p>}
      {trashed.map(note => (
        <div className="setting-card trash-row" key={note.id}>
          <div className="trash-info">
            <h2>{note.title || tr('Sans titre')}</h2>
            <p>{cleanMarkdownExcerpt(noteMarkdown(note)).slice(0, 120)}</p>
          </div>
          <div className="setting-actions">
            <button type="button" className="chip" onClick={() => onRestore(note)}>{tr('Restaurer')}</button>
            <button type="button" className="chip danger-chip" onClick={() => setConfirmTarget(note)}>
              <Trash2 size={14} />{tr('Supprimer définitivement')}
            </button>
          </div>
        </div>
      ))}
      {confirmTarget && (
        <div className="comparison-backdrop" onClick={() => setConfirmTarget(null)}>
          <section className="setting-card" role="dialog" aria-modal="true" aria-label={tr('Confirmer la suppression')} onClick={e => e.stopPropagation()}>
            <h2>
              {confirmTarget === 'all'
                ? tr('Vider définitivement la corbeille ?')
                : tr('Supprimer cette note définitivement ?')}
            </h2>
            <p className="subtle">
              {confirmTarget === 'all'
                ? `${trashed.length} ${tr('note(s) seront supprimées de façon irréversible.')}`
                : `${confirmTarget.title || tr('Sans titre')} — ${tr('Cette action est irréversible.')}`}
            </p>
            <div className="setting-actions">
              <button
                type="button"
                className="soft-button danger-button"
                onClick={() => {
                  const target = confirmTarget
                  setConfirmTarget(null)
                  if (target === 'all') onEmptyTrash()
                  else onDeleteForever(target)
                }}
              >
                <Trash2 size={15} />{tr('Confirmer')}
              </button>
              <button type="button" className="chip" onClick={() => setConfirmTarget(null)}>{tr('Annuler')}</button>
            </div>
          </section>
        </div>
      )}
    </section>
  )
}

export function ArchivesView({
  archived,
  onOpen,
  onUnarchive,
  onTrash,
}: {
  archived: Note[]
  onOpen: (note: Note) => void
  onUnarchive: (note: Note) => void
  onTrash: (note: Note) => void
}) {
  return (
    <section className="settings-content" aria-label={tr('Archives')}>
      {!archived.length && (
        <div className="empty">
          <h2>{tr('Aucune note archivée.')}</h2>
          <p>{tr('Les notes archivées quittent la liste principale sans perte de contenu, d’images ni d’étiquettes.')}</p>
        </div>
      )}
      {archived.map(note => (
        <div className="setting-card trash-row archived-card" key={note.id}>
          <button type="button" className="trash-info archived-open" onClick={() => onOpen(note)}>
            <h2>{note.title || tr('Sans titre')}</h2>
            <p>{cleanMarkdownExcerpt(noteMarkdown(note)).slice(0, 140)}</p>
          </button>
          <div className="setting-actions">
            <button type="button" className="chip" onClick={() => onUnarchive(note)}>{tr('Désarchiver')}</button>
            <button type="button" className="chip danger-chip" onClick={() => onTrash(note)}>
              <Trash2 size={14} />{tr('Supprimer')}
            </button>
          </div>
        </div>
      ))}
    </section>
  )
}
