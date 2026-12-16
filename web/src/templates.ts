import type { Language } from './locale'
import type { Note, NoteType } from './notes'

export type NoteTemplate = Pick<Note, 'id' | 'title' | 'content' | 'color' | 'tags'> & {
  name: string
  type?: NoteType
  isCustom?: boolean
}

export const frenchTemplates: NoteTemplate[] = [
  {
    id: 'builtin_meeting',
    name: 'Compte rendu de réunion',
    title: 'Réunion — {{date}}',
    content: '## Informations\n- Date : {{date}} à {{time}}\n- Participants : \n\n## Ordre du jour\n- \n\n## Décisions prises\n- \n\n## Actions à suivre\n- [ ] ',
    color: 'SKY',
    tags: ['réunion'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_reading',
    name: 'Fiche de lecture',
    title: 'Lecture — ',
    content: '## Référence\n- Titre : \n- Auteur : \n- Date de lecture : {{date}}\n\n## Idées principales\n- \n\n## Citations marquantes\n> \n\n## Ce que j\'en retiens',
    color: 'HONEY',
    tags: ['lecture'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_journal',
    name: 'Journal quotidien',
    title: 'Journal — {{date}}',
    content: '## Humeur & Intention ({{time}})\n- Focus du jour : \n\n## Moments marquants\n- \n\n## Gratitude\n- ',
    color: 'LAVENDER',
    tags: ['journal'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_tasks',
    name: 'Liste de tâches',
    title: 'Tâches — {{date}}',
    content: '- [ ] Priorité 1 : \n- [ ] Priorité 2 : \n- [ ] À planifier : ',
    color: 'SAGE',
    tags: ['tâches'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_brainstorm',
    name: 'Idée / Brainstorming',
    title: 'Idée — ',
    content: '## Contexte / Problème\n\n\n## Pistes & Hypothèses\n- \n- \n\n## Prochaine étape concrète\n- [ ] Tester : ',
    color: 'TERRACOTTA',
    tags: ['idées'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_project',
    name: 'Fiche projet',
    title: 'Projet — ',
    content: '## Objectif\n\n\n## Jalons\n- [ ] Cadrage ({{date}})\n- [ ] Réalisation\n- [ ] Validation\n\n## Ressources & Liens\n- \n\n## Points d\'attention\n- ',
    color: 'SLATE',
    tags: ['projet'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_course',
    name: 'Notes de cours',
    title: 'Cours — {{date}}',
    content: '## Sujet & Matière\n- Date : {{date}}\n- Thème : \n\n## Concepts clés\n- **Terme** : Définition\n\n## Exemples\n\n\n## Questions à approfondir\n- [ ] ',
    color: 'ROSE',
    tags: ['cours'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_weekly',
    name: 'Planning de la semaine',
    title: 'Semaine du {{date}}',
    content: '## 3 priorités de la semaine\n1. \n2. \n3. \n\n## Suivi\n- [ ] Lundi : \n- [ ] Mardi : \n- [ ] Mercredi : \n- [ ] Jeudi : \n- [ ] Vendredi : \n\n## Bilan de fin de semaine',
    color: 'PAPER',
    tags: ['semaine'],
    type: 'MARKDOWN',
  },
]

export const englishTemplates: NoteTemplate[] = [
  {
    id: 'builtin_meeting',
    name: 'Meeting Notes',
    title: 'Meeting — {{date}}',
    content: '## Details\n- Date: {{date}} at {{time}}\n- Attendees: \n\n## Agenda\n- \n\n## Decisions\n- \n\n## Action Items\n- [ ] ',
    color: 'SKY',
    tags: ['meeting'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_reading',
    name: 'Reading Notes',
    title: 'Book — ',
    content: '## Reference\n- Title: \n- Author: \n- Date: {{date}}\n\n## Key Ideas\n- \n\n## Highlights & Quotes\n> \n\n## Takeaways',
    color: 'HONEY',
    tags: ['reading'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_journal',
    name: 'Daily Journal',
    title: 'Journal — {{date}}',
    content: '## Focus ({{time}})\n- Today\'s intention: \n\n## Highlights\n- \n\n## Gratitude\n- ',
    color: 'LAVENDER',
    tags: ['journal'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_tasks',
    name: 'Task Checklist',
    title: 'Tasks — {{date}}',
    content: '- [ ] Top priority: \n- [ ] Second priority: \n- [ ] Backlog: ',
    color: 'SAGE',
    tags: ['tasks'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_brainstorm',
    name: 'Brainstorming & Ideas',
    title: 'Idea — ',
    content: '## Context / Problem\n\n\n## Ideas & Hypotheses\n- \n- \n\n## Next Concrete Step\n- [ ] Experiment: ',
    color: 'TERRACOTTA',
    tags: ['ideas'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_project',
    name: 'Project Brief',
    title: 'Project — ',
    content: '## Goal\n\n\n## Milestones\n- [ ] Kickoff ({{date}})\n- [ ] Build\n- [ ] Review\n\n## Resources & Links\n- \n\n## Risks & Watchouts\n- ',
    color: 'SLATE',
    tags: ['project'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_course',
    name: 'Lecture Notes',
    title: 'Class — {{date}}',
    content: '## Topic\n- Date: {{date}}\n- Subject: \n\n## Key Concepts\n- **Term**: Definition\n\n## Examples\n\n\n## Questions to Review\n- [ ] ',
    color: 'ROSE',
    tags: ['study'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_weekly',
    name: 'Weekly Planner',
    title: 'Week of {{date}}',
    content: '## Top 3 Priorities\n1. \n2. \n3. \n\n## Weekly Plan\n- [ ] Monday: \n- [ ] Tuesday: \n- [ ] Wednesday: \n- [ ] Thursday: \n- [ ] Friday: \n\n## Weekly Review',
    color: 'PAPER',
    tags: ['weekly'],
    type: 'MARKDOWN',
  },
]

export const spanishTemplates: NoteTemplate[] = [
  {
    id: 'builtin_meeting',
    name: 'Acta de reunión',
    title: 'Reunión — {{date}}',
    content: '## Información\n- Fecha: {{date}} a las {{time}}\n- Asistentes: \n\n## Orden del día\n- \n\n## Acuerdos\n- \n\n## Próximas acciones\n- [ ] ',
    color: 'SKY',
    tags: ['reunión'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_reading',
    name: 'Ficha de lectura',
    title: 'Lectura — ',
    content: '## Referencia\n- Título: \n- Autor: \n- Fecha: {{date}}\n\n## Ideas principales\n- \n\n## Citas destacadas\n> \n\n## Conclusiones',
    color: 'HONEY',
    tags: ['lectura'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_journal',
    name: 'Diario personal',
    title: 'Diario — {{date}}',
    content: '## Enfoque del día ({{time}})\n- Intención: \n\n## Momentos clave\n- \n\n## Gratitud\n- ',
    color: 'LAVENDER',
    tags: ['diario'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_tasks',
    name: 'Lista de tareas',
    title: 'Tareas — {{date}}',
    content: '- [ ] Prioridad 1: \n- [ ] Prioridad 2: \n- [ ] Pendiente: ',
    color: 'SAGE',
    tags: ['tareas'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_brainstorm',
    name: 'Lluvia de ideas',
    title: 'Idea — ',
    content: '## Contexto / Problema\n\n\n## Hipótesis e ideas\n- \n- \n\n## Siguiente paso concreto\n- [ ] Probar: ',
    color: 'TERRACOTTA',
    tags: ['ideas'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_project',
    name: 'Ficha de proyecto',
    title: 'Proyecto — ',
    content: '## Objetivo\n\n\n## Hitos\n- [ ] Arranque ({{date}})\n- [ ] Desarrollo\n- [ ] Validación\n\n## Recursos y enlaces\n- \n\n## Puntos críticos\n- ',
    color: 'SLATE',
    tags: ['proyecto'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_course',
    name: 'Apuntes de clase',
    title: 'Clase — {{date}}',
    content: '## Tema y materia\n- Fecha: {{date}}\n- Asignatura: \n\n## Conceptos clave\n- **Término**: Definición\n\n## Ejemplos\n\n\n## Preguntas para repasar\n- [ ] ',
    color: 'ROSE',
    tags: ['estudio'],
    type: 'MARKDOWN',
  },
  {
    id: 'builtin_weekly',
    name: 'Planificador semanal',
    title: 'Semana del {{date}}',
    content: '## 3 prioridades de la semana\n1. \n2. \n3. \n\n## Seguimiento\n- [ ] Lunes: \n- [ ] Martes: \n- [ ] Miércoles: \n- [ ] Jueves: \n- [ ] Viernes: \n\n## Balance semanal',
    color: 'PAPER',
    tags: ['semana'],
    type: 'MARKDOWN',
  },
]

export function builtinTemplatesFor(lang: Language): NoteTemplate[] {
  if (lang === 'en') return englishTemplates
  if (lang === 'es') return spanishTemplates
  return frenchTemplates
}

const CUSTOM_TEMPLATES_KEY = 'plume-custom-templates'

export function loadCustomTemplates(): NoteTemplate[] {
  try {
    if (typeof localStorage === 'undefined') return []
    const raw = localStorage.getItem(CUSTOM_TEMPLATES_KEY)
    if (!raw) return []
    const parsed: unknown = JSON.parse(raw)
    if (!Array.isArray(parsed)) return []
    return parsed.filter((item): item is NoteTemplate =>
      Boolean(item && typeof item === 'object' && typeof (item as NoteTemplate).id === 'string' && typeof (item as NoteTemplate).name === 'string'),
    ).map(item => ({ ...item, isCustom: true }))
  } catch {
    return []
  }
}

export function saveCustomTemplates(templates: NoteTemplate[]) {
  if (typeof localStorage === 'undefined') return
  localStorage.setItem(CUSTOM_TEMPLATES_KEY, JSON.stringify(templates.map(item => ({ ...item, isCustom: true }))))
}
