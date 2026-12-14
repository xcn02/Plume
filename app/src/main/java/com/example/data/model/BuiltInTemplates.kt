package com.example.data.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BuiltInTemplates {

    fun listForLanguage(language: AppLanguage): List<NoteTemplate> = when (language) {
        AppLanguage.FR -> frenchTemplates
        AppLanguage.EN -> englishTemplates
    }

    fun findById(
        id: String,
        language: AppLanguage,
        customTemplates: List<NoteTemplate>
    ): NoteTemplate? {
        return customTemplates.firstOrNull { it.id == id }
            ?: listForLanguage(language).firstOrNull { it.id == id }
            ?: frenchTemplates.firstOrNull { it.id == id }
            ?: englishTemplates.firstOrNull { it.id == id }
    }

    fun resolvePlaceholders(
        raw: String,
        timestampMs: Long = System.currentTimeMillis(),
        language: AppLanguage = AppLanguage.FR
    ): String {
        val datePattern = if (language == AppLanguage.FR) "dd/MM/yyyy" else "yyyy-MM-dd"
        val dateStr = SimpleDateFormat(datePattern, Locale.getDefault()).format(Date(timestampMs))
        val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestampMs))
        return raw
            .replace("{{date}}", dateStr)
            .replace("{{time}}", timeStr)
    }

    private val frenchTemplates = listOf(
        NoteTemplate(
            id = "builtin_meeting",
            name = "Compte rendu de réunion",
            description = "Participants, ordre du jour, décisions et actions",
            titlePattern = "Réunion — {{date}}",
            content = """
                ## Informations
                - Date : {{date}} à {{time}}
                - Participants : 

                ## Ordre du jour
                - 

                ## Décisions prises
                - 

                ## Actions à suivre
                - [ ] 
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.MIST_BLUE,
            tags = listOf("réunion"),
            isBuiltIn = true
        ),
        NoteTemplate(
            id = "builtin_reading",
            name = "Fiche de lecture",
            description = "Auteur, idées clés, citations et avis",
            titlePattern = "Lecture — ",
            content = """
                ## Référence
                - Titre : 
                - Auteur : 
                - Date de lecture : {{date}}

                ## Idées principales
                - 

                ## Citations marquantes
                > 

                ## Ce que j'en retiens
                
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.OCHRE,
            tags = listOf("lecture"),
            isBuiltIn = true
        ),
        NoteTemplate(
            id = "builtin_journal",
            name = "Journal quotidien",
            description = "Intention du jour, moments clés et gratitude",
            titlePattern = "Journal — {{date}}",
            content = """
                ## Humeur & Intention ({{time}})
                - Focus du jour : 

                ## Moments marquants
                - 

                ## Gratitude
                - 
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.LAVENDER,
            tags = listOf("journal"),
            isBuiltIn = true
        ),
        NoteTemplate(
            id = "builtin_tasks",
            name = "Liste de tâches",
            description = "Priorités et cases à cocher",
            titlePattern = "Tâches — {{date}}",
            content = """
                - [ ] Priorité 1 : 
                - [ ] Priorité 2 : 
                - [ ] À planifier : 
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.SAGE,
            tags = listOf("tâches"),
            isBuiltIn = true
        ),
        NoteTemplate(
            id = "builtin_brainstorm",
            name = "Idée / Brainstorming",
            description = "Problème, pistes créatives et prochaine étape",
            titlePattern = "Idée — ",
            content = """
                ## Contexte / Problème
                

                ## Pistes & Hypothèses
                - 
                - 

                ## Prochaine étape concrète
                - [ ] Tester : 
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.TERRACOTTA,
            tags = listOf("idées"),
            isBuiltIn = true
        ),
        NoteTemplate(
            id = "builtin_project",
            name = "Fiche projet",
            description = "Objectif, jalons, ressources et risques",
            titlePattern = "Projet — ",
            content = """
                ## Objectif
                

                ## Jalons
                - [ ] Cadrage ({{date}})
                - [ ] Réalisation
                - [ ] Validation

                ## Ressources & Liens
                - 

                ## Points d'attention
                - 
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.SLATE,
            tags = listOf("projet"),
            isBuiltIn = true
        ),
        NoteTemplate(
            id = "builtin_course",
            name = "Notes de cours",
            description = "Concepts, définitions et questions à revoir",
            titlePattern = "Cours — {{date}}",
            content = """
                ## Sujet & Matière
                - Date : {{date}}
                - Thème : 

                ## Concepts clés
                - **Terme** : Définition

                ## Exemples
                

                ## Questions à approfondir
                - [ ] 
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.ROSE_CLAY,
            tags = listOf("cours"),
            isBuiltIn = true
        ),
        NoteTemplate(
            id = "builtin_weekly",
            name = "Planning de la semaine",
            description = "Objectifs hebdomadaires et bilan",
            titlePattern = "Semaine du {{date}}",
            content = """
                ## 3 priorités de la semaine
                1. 
                2. 
                3. 

                ## Suivi
                - [ ] Lundi : 
                - [ ] Mardi : 
                - [ ] Mercredi : 
                - [ ] Jeudi : 
                - [ ] Vendredi : 

                ## Bilan de fin de semaine
                
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.PAPER,
            tags = listOf("semaine"),
            isBuiltIn = true
        )
    )

    private val englishTemplates = listOf(
        NoteTemplate(
            id = "builtin_meeting",
            name = "Meeting Notes",
            description = "Attendees, agenda, decisions and action items",
            titlePattern = "Meeting — {{date}}",
            content = """
                ## Details
                - Date: {{date}} at {{time}}
                - Attendees: 

                ## Agenda
                - 

                ## Decisions
                - 

                ## Action Items
                - [ ] 
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.MIST_BLUE,
            tags = listOf("meeting"),
            isBuiltIn = true
        ),
        NoteTemplate(
            id = "builtin_reading",
            name = "Reading Notes",
            description = "Author, key takeaways, quotes and review",
            titlePattern = "Book — ",
            content = """
                ## Reference
                - Title: 
                - Author: 
                - Date: {{date}}

                ## Key Ideas
                - 

                ## Highlights & Quotes
                > 

                ## Takeaways
                
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.OCHRE,
            tags = listOf("reading"),
            isBuiltIn = true
        ),
        NoteTemplate(
            id = "builtin_journal",
            name = "Daily Journal",
            description = "Daily intention, highlights and gratitude",
            titlePattern = "Journal — {{date}}",
            content = """
                ## Focus ({{time}})
                - Today's intention: 

                ## Highlights
                - 

                ## Gratitude
                - 
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.LAVENDER,
            tags = listOf("journal"),
            isBuiltIn = true
        ),
        NoteTemplate(
            id = "builtin_tasks",
            name = "Task Checklist",
            description = "Priorities and actionable checkboxes",
            titlePattern = "Tasks — {{date}}",
            content = """
                - [ ] Top priority: 
                - [ ] Second priority: 
                - [ ] Backlog: 
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.SAGE,
            tags = listOf("tasks"),
            isBuiltIn = true
        ),
        NoteTemplate(
            id = "builtin_brainstorm",
            name = "Brainstorming & Ideas",
            description = "Problem framing, ideas and next step",
            titlePattern = "Idea — ",
            content = """
                ## Context / Problem
                

                ## Ideas & Hypotheses
                - 
                - 

                ## Next Concrete Step
                - [ ] Experiment: 
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.TERRACOTTA,
            tags = listOf("ideas"),
            isBuiltIn = true
        ),
        NoteTemplate(
            id = "builtin_project",
            name = "Project Brief",
            description = "Goal, milestones, resources and risks",
            titlePattern = "Project — ",
            content = """
                ## Goal
                

                ## Milestones
                - [ ] Kickoff ({{date}})
                - [ ] Build
                - [ ] Review

                ## Resources & Links
                - 

                ## Risks & Watchouts
                - 
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.SLATE,
            tags = listOf("project"),
            isBuiltIn = true
        ),
        NoteTemplate(
            id = "builtin_course",
            name = "Lecture Notes",
            description = "Core concepts, definitions and follow-ups",
            titlePattern = "Class — {{date}}",
            content = """
                ## Topic
                - Date: {{date}}
                - Subject: 

                ## Key Concepts
                - **Term**: Definition

                ## Examples
                

                ## Questions to Review
                - [ ] 
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.ROSE_CLAY,
            tags = listOf("study"),
            isBuiltIn = true
        ),
        NoteTemplate(
            id = "builtin_weekly",
            name = "Weekly Planner",
            description = "Weekly priorities and end-of-week reflection",
            titlePattern = "Week of {{date}}",
            content = """
                ## Top 3 Priorities
                1. 
                2. 
                3. 

                ## Weekly Plan
                - [ ] Monday: 
                - [ ] Tuesday: 
                - [ ] Wednesday: 
                - [ ] Thursday: 
                - [ ] Friday: 

                ## Weekly Review
                
            """.trimIndent(),
            type = NoteType.MARKDOWN,
            color = NoteColor.PAPER,
            tags = listOf("weekly"),
            isBuiltIn = true
        )
    )
}
