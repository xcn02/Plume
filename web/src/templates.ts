import type { Note } from './notes'

export const frenchTemplates: (Pick<Note, 'id' | 'title' | 'content' | 'color' | 'tags'> & { name: string })[] = [
  {
    "id": "builtin_meeting",
    "name": "Compte rendu de réunion",
    "title": "Réunion — {{date}}",
    "content": "## Informations\n- Date : {{date}} à {{time}}\n- Participants : \n\n## Ordre du jour\n- \n\n## Décisions prises\n- \n\n## Actions à suivre\n- [ ] ",
    "color": "SKY",
    "tags": [
      "réunion"
    ]
  },
  {
    "id": "builtin_reading",
    "name": "Fiche de lecture",
    "title": "Lecture — ",
    "content": "## Référence\n- Titre : \n- Auteur : \n- Date de lecture : {{date}}\n\n## Idées principales\n- \n\n## Citations marquantes\n> \n\n## Ce que j'en retiens",
    "color": "HONEY",
    "tags": [
      "lecture"
    ]
  },
  {
    "id": "builtin_journal",
    "name": "Journal quotidien",
    "title": "Journal — {{date}}",
    "content": "## Humeur & Intention ({{time}})\n- Focus du jour : \n\n## Moments marquants\n- \n\n## Gratitude\n- ",
    "color": "LAVENDER",
    "tags": [
      "journal"
    ]
  },
  {
    "id": "builtin_tasks",
    "name": "Liste de tâches",
    "title": "Tâches — {{date}}",
    "content": "- [ ] Priorité 1 : \n- [ ] Priorité 2 : \n- [ ] À planifier : ",
    "color": "SAGE",
    "tags": [
      "tâches"
    ]
  },
  {
    "id": "builtin_brainstorm",
    "name": "Idée / Brainstorming",
    "title": "Idée — ",
    "content": "## Contexte / Problème\n\n\n## Pistes & Hypothèses\n- \n- \n\n## Prochaine étape concrète\n- [ ] Tester : ",
    "color": "TERRACOTTA",
    "tags": [
      "idées"
    ]
  },
  {
    "id": "builtin_project",
    "name": "Fiche projet",
    "title": "Projet — ",
    "content": "## Objectif\n\n\n## Jalons\n- [ ] Cadrage ({{date}})\n- [ ] Réalisation\n- [ ] Validation\n\n## Ressources & Liens\n- \n\n## Points d'attention\n- ",
    "color": "SLATE",
    "tags": [
      "projet"
    ]
  },
  {
    "id": "builtin_course",
    "name": "Notes de cours",
    "title": "Cours — {{date}}",
    "content": "## Sujet & Matière\n- Date : {{date}}\n- Thème : \n\n## Concepts clés\n- **Terme** : Définition\n\n## Exemples\n\n\n## Questions à approfondir\n- [ ] ",
    "color": "ROSE",
    "tags": [
      "cours"
    ]
  },
  {
    "id": "builtin_weekly",
    "name": "Planning de la semaine",
    "title": "Semaine du {{date}}",
    "content": "## 3 priorités de la semaine\n1. \n2. \n3. \n\n## Suivi\n- [ ] Lundi : \n- [ ] Mardi : \n- [ ] Mercredi : \n- [ ] Jeudi : \n- [ ] Vendredi : \n\n## Bilan de fin de semaine",
    "color": "PAPER",
    "tags": [
      "semaine"
    ]
  }
]

export const englishTemplates: typeof frenchTemplates = [
  {
    "id": "builtin_meeting",
    "name": "Meeting Notes",
    "title": "Meeting — {{date}}",
    "content": "## Details\n- Date: {{date}} at {{time}}\n- Attendees: \n\n## Agenda\n- \n\n## Decisions\n- \n\n## Action Items\n- [ ] ",
    "color": "SKY",
    "tags": [
      "meeting"
    ]
  },
  {
    "id": "builtin_reading",
    "name": "Reading Notes",
    "title": "Book — ",
    "content": "## Reference\n- Title: \n- Author: \n- Date: {{date}}\n\n## Key Ideas\n- \n\n## Highlights & Quotes\n> \n\n## Takeaways",
    "color": "HONEY",
    "tags": [
      "reading"
    ]
  },
  {
    "id": "builtin_journal",
    "name": "Daily Journal",
    "title": "Journal — {{date}}",
    "content": "## Focus ({{time}})\n- Today's intention: \n\n## Highlights\n- \n\n## Gratitude\n- ",
    "color": "LAVENDER",
    "tags": [
      "journal"
    ]
  },
  {
    "id": "builtin_tasks",
    "name": "Task Checklist",
    "title": "Tasks — {{date}}",
    "content": "- [ ] Top priority: \n- [ ] Second priority: \n- [ ] Backlog: ",
    "color": "SAGE",
    "tags": [
      "tasks"
    ]
  },
  {
    "id": "builtin_brainstorm",
    "name": "Brainstorming & Ideas",
    "title": "Idea — ",
    "content": "## Context / Problem\n\n\n## Ideas & Hypotheses\n- \n- \n\n## Next Concrete Step\n- [ ] Experiment: ",
    "color": "TERRACOTTA",
    "tags": [
      "ideas"
    ]
  },
  {
    "id": "builtin_project",
    "name": "Project Brief",
    "title": "Project — ",
    "content": "## Goal\n\n\n## Milestones\n- [ ] Kickoff ({{date}})\n- [ ] Build\n- [ ] Review\n\n## Resources & Links\n- \n\n## Risks & Watchouts\n- ",
    "color": "SLATE",
    "tags": [
      "project"
    ]
  },
  {
    "id": "builtin_course",
    "name": "Lecture Notes",
    "title": "Class — {{date}}",
    "content": "## Topic\n- Date: {{date}}\n- Subject: \n\n## Key Concepts\n- **Term**: Definition\n\n## Examples\n\n\n## Questions to Review\n- [ ] ",
    "color": "ROSE",
    "tags": [
      "study"
    ]
  },
  {
    "id": "builtin_weekly",
    "name": "Weekly Planner",
    "title": "Week of {{date}}",
    "content": "## Top 3 Priorities\n1. \n2. \n3. \n\n## Weekly Plan\n- [ ] Monday: \n- [ ] Tuesday: \n- [ ] Wednesday: \n- [ ] Thursday: \n- [ ] Friday: \n\n## Weekly Review",
    "color": "PAPER",
    "tags": [
      "weekly"
    ]
  }
]
