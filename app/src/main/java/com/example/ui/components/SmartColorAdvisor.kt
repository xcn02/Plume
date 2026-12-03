package com.example.ui.components

import com.example.data.model.Note
import com.example.data.model.NoteColor
import java.util.Locale

object SmartColorAdvisor {

    private data class ColorRule(
        val color: NoteColor,
        val tags: Set<String>,
        val keywords: Set<String>
    )

    private val rules = listOf(
        ColorRule(
            color = NoteColor.TERRACOTTA,
            tags = setOf("urgent", "important", "priorite", "priorité", "alerte", "facture", "admin", "impot", "impôt"),
            keywords = setOf("urgent", "deadline", "échéance", "facture", "impôt", "rappeler impératif")
        ),
        ColorRule(
            color = NoteColor.SAGE,
            tags = setOf("courses", "liste", "todo", "tache", "tâche", "achats", "sante", "santé", "sport", "recette", "cuisine"),
            keywords = setOf("courses", "supermarché", "ingrédients", "recette", "pharmacie")
        ),
        ColorRule(
            color = NoteColor.MIST_BLUE,
            tags = setOf("travail", "work", "projet", "project", "reunion", "réunion", "meeting", "code", "dev", "client"),
            keywords = setOf("réunion", "compte-rendu", "sprint", "projet", "client", "livrable")
        ),
        ColorRule(
            color = NoteColor.OCHRE,
            tags = setOf("idee", "idée", "ideas", "lecture", "livre", "citation", "etude", "étude", "cours"),
            keywords = setOf("idée", "inspiration", "citation", "résumé de livre", "chapitre")
        ),
        ColorRule(
            color = NoteColor.LAVENDER,
            tags = setOf("perso", "journal", "famille", "family", "reve", "rêve", "bienetre", "bien-être"),
            keywords = setOf("journal", "gratitude", "anniversaire", "famille")
        ),
        ColorRule(
            color = NoteColor.ROSE_CLAY,
            tags = setOf("voyage", "travel", "vacances", "hotel", "hôtel", "cadeau", "sortie", "restaurant"),
            keywords = setOf("vol", "train", "hôtel", "itinéraire", "valise", "vacances", "cadeau")
        ),
        ColorRule(
            color = NoteColor.SLATE,
            tags = setOf("archive", "reference", "référence", "config", "systeme", "système", "doc", "serveur"),
            keywords = setOf("webdav", "caldav", "serveur", "configuration", "procédure")
        )
    )

    fun suggestColor(note: Note): NoteColor? {
        return suggestColor(
            title = note.title,
            content = note.content,
            tags = note.tags
        )
    }

    fun suggestColor(
        title: String,
        content: String,
        tags: List<String>
    ): NoteColor? {
        val normalizedTags = tags.map { it.lowercase(Locale.ROOT).trim() }.toSet()
        for (rule in rules) {
            if (normalizedTags.any { it in rule.tags }) {
                return rule.color
            }
        }

        val combinedText = "${title.lowercase(Locale.ROOT)} ${content.lowercase(Locale.ROOT)}"
        for (rule in rules) {
            if (rule.keywords.any { combinedText.contains(it) }) {
                return rule.color
            }
        }

        // Checklists without other tags lean naturally toward Sage
        if (content.contains("- [ ] ") || content.contains("☐ ")) {
            return NoteColor.SAGE
        }

        return null
    }
}
