package com.example

import com.example.data.crypto.CryptoManager
import com.example.data.model.NoteColor
import com.example.data.model.NoteEntity
import com.example.data.model.NoteType
import com.example.data.sync.CalDavSyncClient
import com.example.data.sync.NoteFileCodec
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlumeUnitTest {

    @Test
    fun `vault password verification and AES-GCM encryption roundtrip`() {
        val (token, key) = CryptoManager.createMasterVerificationToken("monMotDePasseSecret!")
        assertNotNull(CryptoManager.verifyMasterPassword("monMotDePasseSecret!", token))
        assertNull(CryptoManager.verifyMasterPassword("mauvaisMotDePasse", token))

        val plain = "Note secrète avec accents éàù et Markdown **gras**."
        val encrypted = CryptoManager.encryptWithKey(plain, key)
        assertNotEquals(plain, encrypted)
        val decrypted = CryptoManager.decryptWithKey(encrypted, key)
        assertEquals(plain, decrypted)
    }

    @Test
    fun `markdown file codec preserves title and body`() {
        val note = NoteEntity(
            id = "12345678-abcd-efgh",
            title = "Courses kDrive",
            content = "- [ ] Pain\n- [x] Lait",
            type = NoteType.MARKDOWN,
            color = NoteColor.SAGE,
            remoteFilename = "Courses_kDrive__12345678.md"
        )
        val serialized = NoteFileCodec.serializePublicNoteContent(note)
        val parsed = NoteFileCodec.parseImportedNote(
            filename = note.remoteFilename,
            rawText = serialized,
            indexEntry = null,
            lastModified = 1000L
        )
        assertEquals("Courses kDrive", parsed.title)
        assertEquals("- [ ] Pain\n- [x] Lait", parsed.content)
        assertEquals(NoteType.MARKDOWN, parsed.type)
    }

    @Test
    fun `caldav vjournal serialization and parsing roundtrip`() {
        val client = CalDavSyncClient()
        val note = NoteEntity(
            id = "note-uuid-99",
            title = "Idée projet",
            content = "Ligne 1\nLigne 2, avec virgule; et point-virgule",
            type = NoteType.MARKDOWN,
            color = NoteColor.TERRACOTTA,
            tagsCsv = "travail,urgent",
            isPinned = true
        )
        val ics = client.serializeNoteToVJournal(note)
        val parsed = client.parseVJournal(ics, "note-uuid-99.ics")
        assertNotNull(parsed)
        assertEquals("note-uuid-99", parsed!!.uid)
        assertEquals("Idée projet", parsed.summary)
        assertEquals("Ligne 1\nLigne 2, avec virgule; et point-virgule", parsed.description)
        assertEquals(NoteColor.TERRACOTTA, parsed.color)
        assertEquals(NoteType.MARKDOWN, parsed.type)
        assertEquals(true, parsed.isPinned)
    }

    @Test
    fun `rich span engine toggles formatting and shifts spans cleanly on text edit`() {
        val initial = listOf<com.example.ui.components.RichSpan>()
        val bolded = com.example.ui.components.RichSpanEngine.toggleBooleanAttribute(
            spans = initial,
            start = 6,
            end = 11,
            getter = { it.bold }
        ) { sp, v -> sp.copy(bold = v) }

        assertEquals(1, bolded.size)
        assertEquals(6, bolded[0].start)
        assertEquals(11, bolded[0].end)
        assertEquals(true, bolded[0].bold)

        // Insert "very " before index 6 -> span should shift right by 5
        val shifted = com.example.ui.components.RichSpanEngine.adjustSpansForTextChange(
            spans = bolded,
            oldText = "Hello world!",
            newText = "Hello very world!",
            activeStyle = com.example.ui.components.RichTextStyleState()
        )
        assertEquals(11, shifted[0].start)
        assertEquals(16, shifted[0].end)

        val encoded = com.example.ui.components.RichTextCodec.encodeSpans(shifted)
        val decoded = com.example.ui.components.RichTextCodec.decodeSpans(encoded)
        assertEquals(shifted, decoded)
    }

    @Test
    fun `note colors remain bright in light mode and dark in dark mode`() {
        NoteColor.entries.forEach { color ->
            assertEquals(true, color.containerColor(isDark = false).red > 0.8f)
            assertEquals(true, color.containerColor(isDark = true).red < 0.3f)
        }
    }

    @Test
    fun `smart paste converts html to markdown and simple rich spans`() {
        val html = "<h1>Titre</h1><p>Texte en <b>gras</b> et <i>italique</i> avec <a href=\"https://example.org\">un lien</a></p>"

        val mdResult = com.example.ui.components.SmartPasteHelper.convertHtml(html, NoteType.MARKDOWN)
            as com.example.ui.components.SmartPasteResult.MarkdownPaste
        assertEquals(true, mdResult.markdownText.contains("# Titre"))
        assertEquals(true, mdResult.markdownText.contains("**gras**"))
        assertEquals(true, mdResult.markdownText.contains("*italique*"))
        assertEquals(true, mdResult.markdownText.contains("[un lien](https://example.org)"))

        val simpleResult = com.example.ui.components.SmartPasteHelper.convertHtml(html, NoteType.SIMPLE)
            as com.example.ui.components.SmartPasteResult.SimpleRichPaste
        assertEquals(true, simpleResult.plainText.contains("gras"))
        assertEquals(true, simpleResult.spans.any { it.bold })
        assertEquals(true, simpleResult.spans.any { it.italic })

        val cleanedBullets = com.example.ui.components.SmartPasteHelper.cleanPlainBulletsAndSpacing(
            " Premier\n▪ Deuxième\n\n\n\nTroisième",
            NoteType.MARKDOWN
        )
        assertEquals("- Premier\n- Deuxième\n\nTroisième", cleanedBullets)
    }

    @Test
    fun `rich span engine splices pasted spans cleanly into existing text`() {
        val existing = listOf(com.example.ui.components.RichSpan(start = 0, end = 5, bold = true))
        val pastedSpans = listOf(com.example.ui.components.RichSpan(start = 0, end = 4, italic = true))
        // "Hello world" -> insert "bold " at index 6 -> "Hello bold world"
        val merged = com.example.ui.components.RichSpanEngine.replaceRangeWithFormatted(
            existingSpans = existing,
            oldLength = 11,
            replaceStart = 6,
            replaceEnd = 6,
            insertedLength = 5,
            insertedSpans = pastedSpans
        )
        assertEquals(2, merged.size)
        assertEquals(true, merged.any { it.start == 0 && it.end == 5 && it.bold })
        assertEquals(true, merged.any { it.start == 6 && it.end == 10 && it.italic })
    }

    @Test
    fun `smart color advisor suggests matching palette colors and returns null for neutral text`() {
        assertEquals(
            NoteColor.TERRACOTTA,
            com.example.ui.components.SmartColorAdvisor.suggestColor("Note", "Rien", listOf("urgent"))
        )
        assertEquals(
            NoteColor.SAGE,
            com.example.ui.components.SmartColorAdvisor.suggestColor("Liste", "- [ ] Pain", emptyList())
        )
        assertEquals(
            NoteColor.MIST_BLUE,
            com.example.ui.components.SmartColorAdvisor.suggestColor("Sprint", "Compte-rendu", listOf("travail"))
        )
        assertNull(
            com.example.ui.components.SmartColorAdvisor.suggestColor("Mémo", "Texte quelconque sans mot clé", emptyList())
        )
    }

    @Test
    fun `secret search trigger matches trimmed case-insensitively and ignores blank`() {
        assertEquals(true, com.example.ui.viewmodel.NotesViewModel.matchesSecretTrigger("/pv", "/pv"))
        assertEquals(true, com.example.ui.viewmodel.NotesViewModel.matchesSecretTrigger(" /PV ", "/pv"))
        assertEquals(true, com.example.ui.viewmodel.NotesViewModel.matchesSecretTrigger("0407", "0407"))
        assertEquals(false, com.example.ui.viewmodel.NotesViewModel.matchesSecretTrigger("/p", "/pv"))
        assertEquals(false, com.example.ui.viewmodel.NotesViewModel.matchesSecretTrigger("", ""))
        assertEquals(false, com.example.ui.viewmodel.NotesViewModel.matchesSecretTrigger("   ", "   "))
    }

    @Test
    fun `external file helper detects markdown and plain text types`() {
        assertEquals(NoteType.MARKDOWN, com.example.data.sync.BackupManager.inferNoteTypeForFile("README.md"))
        assertEquals(NoteType.MARKDOWN, com.example.data.sync.BackupManager.inferNoteTypeForFile("notes.MARKDOWN"))
        assertEquals(NoteType.MARKDOWN, com.example.data.sync.BackupManager.inferNoteTypeForFile("sans_extension", "text/markdown"))
        assertEquals(NoteType.SIMPLE, com.example.data.sync.BackupManager.inferNoteTypeForFile("todo.txt", "text/plain"))
    }

    @Test
    fun `external text file read and write roundtrip preserves exact markdown`() {
        kotlinx.coroutines.runBlocking {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<PlumeApplication>()
            val tempFile = java.io.File(app.cacheDir, "external_test_doc.md")
            val initialMd = "# Mon document externe\n\n- [ ] À faire\n- [x] Fait"
            tempFile.writeText(initialMd, Charsets.UTF_8)

            val backupManager = app.backupManager
            val uri = android.net.Uri.fromFile(tempFile)
            val readResult = backupManager.readExternalTextFile(uri).getOrThrow()
            assertEquals("external_test_doc.md", readResult.displayName)
            assertEquals(NoteType.MARKDOWN, readResult.noteType)
            assertEquals(initialMd, readResult.content)
            assertEquals(true, readResult.isWritable)

            val updatedMd = "# Mon document externe\n\n- [x] À faire\n- [x] Fait\n\nAjout direct !"
            backupManager.writeExternalTextFile(uri, updatedMd).getOrThrow()
            assertEquals(updatedMd, tempFile.readText(Charsets.UTF_8))
            tempFile.delete()
        }
    }

    @Test
    fun `widget prefs roundtrip stores target note, style and color override`() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<PlumeApplication>()
        val widgetId = 9876
        val config = com.example.widget.WidgetNoteConfig(
            targetKey = com.example.widget.WidgetNoteConfig.forDbNote("note-123"),
            style = com.example.widget.WidgetDisplayStyle.FULL_COLOR,
            colorOverride = NoteColor.MIST_BLUE
        )
        com.example.widget.WidgetPrefs.saveConfig(app, widgetId, config)

        val loaded = com.example.widget.WidgetPrefs.loadConfig(
            app,
            widgetId,
            com.example.widget.WidgetDisplayStyle.TRANSLUCENT_PAPER
        )
        assertEquals("note-123", loaded.noteId)
        assertNull(loaded.externalUri)
        assertEquals(com.example.widget.WidgetDisplayStyle.FULL_COLOR, loaded.style)
        assertEquals(NoteColor.MIST_BLUE, loaded.colorOverride)

        com.example.widget.WidgetPrefs.deleteConfig(app, widgetId)
        val afterDelete = com.example.widget.WidgetPrefs.loadConfig(
            app,
            widgetId,
            com.example.widget.WidgetDisplayStyle.TRANSLUCENT_PAPER
        )
        assertEquals("", afterDelete.targetKey)
        assertEquals(com.example.widget.WidgetDisplayStyle.TRANSLUCENT_PAPER, afterDelete.style)
    }

    @Test
    fun `preferences repository persists view modes, kept-open files and workspace folder`() {
        kotlinx.coroutines.runBlocking {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<PlumeApplication>()
            val prefs = app.preferencesRepository
            prefs.setViewMode(com.example.data.model.HomeViewMode.VERTICAL_TABS)
            prefs.pinExternalFile(
                com.example.data.model.PinnedExternalFile(
                    uriString = "content://docs/marktext/todo.md",
                    displayName = "todo.md",
                    noteType = NoteType.MARKDOWN,
                    pinnedAt = 1234L
                )
            )
            prefs.setWorkspaceFolder("content://tree/MarkText", "MarkText")

            val ui = prefs.uiPreferences.first()
            assertEquals(com.example.data.model.HomeViewMode.VERTICAL_TABS, ui.viewMode)
            assertEquals(1, ui.pinnedExternalFiles.size)
            assertEquals("todo.md", ui.pinnedExternalFiles[0].displayName)
            assertEquals("MarkText", ui.workspaceFolderName)

            prefs.unpinExternalFile("content://docs/marktext/todo.md")
            prefs.clearWorkspaceFolder()
        }
    }

    @Test
    fun `checklist helper parses toggles inserts and auto continues on enter`() {
        val initial = "Acheter du pain\nLait\nCafé"
        val converted = com.example.ui.components.ChecklistHelper.ensureChecklistContent(initial, NoteType.MARKDOWN)
        assertEquals("- [ ] Acheter du pain\n- [ ] Lait\n- [ ] Café", converted)

        val toggled = com.example.ui.components.ChecklistHelper.toggleItemAtLine(converted, 1)
        assertEquals("- [ ] Acheter du pain\n- [x] Lait\n- [ ] Café", toggled)

        val stats = com.example.ui.components.ChecklistHelper.countChecklistStats(toggled)
        assertEquals(1, stats.checked)
        assertEquals(3, stats.total)

        val (added, idx) = com.example.ui.components.ChecklistHelper.insertItemAfterLine(toggled, 0, NoteType.MARKDOWN)
        assertEquals(1, idx)
        assertEquals("- [ ] Acheter du pain\n- [ ] \n- [x] Lait\n- [ ] Café", added)

        val cleaned = com.example.ui.components.ChecklistHelper.deleteChecked(toggled)
        assertEquals("- [ ] Acheter du pain\n- [ ] Café", cleaned)

        val unchecked = com.example.ui.components.ChecklistHelper.uncheckAll(toggled)
        assertEquals(converted, unchecked)

        // Enter after "- [ ] Pain" auto-inserts "- [ ] "
        val oldVal = androidx.compose.ui.text.input.TextFieldValue(
            "- [ ] Pain",
            androidx.compose.ui.text.TextRange(10)
        )
        val afterEnter = androidx.compose.ui.text.input.TextFieldValue(
            "- [ ] Pain\n",
            androidx.compose.ui.text.TextRange(11)
        )
        val continued = com.example.ui.components.ChecklistHelper.applyListAutoContinuation(oldVal, afterEnter)
        assertNotNull(continued)
        assertEquals("- [ ] Pain\n- [ ] ", continued!!.text)

        // Enter on empty "- [ ] " clears the empty prefix
        val emptyPrefixVal = androidx.compose.ui.text.input.TextFieldValue(
            "- [ ] Pain\n- [ ] ",
            androidx.compose.ui.text.TextRange(17)
        )
        val emptyPrefixEnter = androidx.compose.ui.text.input.TextFieldValue(
            "- [ ] Pain\n- [ ] \n",
            androidx.compose.ui.text.TextRange(18)
        )
        val exited = com.example.ui.components.ChecklistHelper.applyListAutoContinuation(emptyPrefixVal, emptyPrefixEnter)
        assertNotNull(exited)
        assertEquals("- [ ] Pain\n", exited!!.text)
    }

    @Test
    fun `widget checklist parser preserves line indices and filters checked items`() {
        val mixedContent = """
            Courses semaine
            - [ ] Pain
            - [x] Lait
            - [ ] Café
            Note : prendre du beurre
        """.trimIndent()

        val allParsed = com.example.widget.WidgetChecklistParser.parse(
            content = mixedContent,
            isMarkdown = true,
            hideCheckedItems = false
        )
        assertEquals(1, allParsed.checkedCount)
        assertEquals(3, allParsed.totalCount)
        assertEquals(5, allParsed.rows.size)
        val milkRow = allParsed.rows[2] as com.example.widget.WidgetDisplayLine.Checklist
        assertEquals(2, milkRow.lineIndex)
        assertEquals(true, milkRow.checked)
        assertEquals("Lait", milkRow.text)

        val filtered = com.example.widget.WidgetChecklistParser.parse(
            content = mixedContent,
            isMarkdown = true,
            hideCheckedItems = true
        )
        assertEquals(1, filtered.checkedCount)
        assertEquals(3, filtered.totalCount)
        assertEquals(4, filtered.rows.size)
        val coffeeRow = filtered.rows[2] as com.example.widget.WidgetDisplayLine.Checklist
        assertEquals(3, coffeeRow.lineIndex)
        assertEquals(false, coffeeRow.checked)
        assertEquals("Café", coffeeRow.text)
    }

    @Test
    fun `widget prefs persist hideCheckedItems and showProgress flags`() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<PlumeApplication>()
        val widgetId = 54321
        val config = com.example.widget.WidgetNoteConfig(
            targetKey = com.example.widget.WidgetNoteConfig.forDbNote("checklist-1"),
            style = com.example.widget.WidgetDisplayStyle.TRANSLUCENT_PAPER,
            colorOverride = null,
            hideCheckedItems = true,
            showProgress = false
        )
        com.example.widget.WidgetPrefs.saveConfig(app, widgetId, config)

        val loaded = com.example.widget.WidgetPrefs.loadConfig(
            app,
            widgetId,
            com.example.widget.WidgetDisplayStyle.TRANSLUCENT_PAPER
        )
        assertEquals(true, loaded.hideCheckedItems)
        assertEquals(false, loaded.showProgress)

        com.example.widget.WidgetPrefs.deleteConfig(app, widgetId)
    }

    @Test
    fun `quick launch intents set expected widget action extras`() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<PlumeApplication>()
        val checklistIntent = com.example.widget.PlumeQuickActions.buildQuickLaunchIntent(
            app,
            com.example.widget.PlumeWidgetKeys.ACTION_NEW_CHECKLIST
        )
        assertEquals(
            com.example.widget.PlumeWidgetKeys.ACTION_NEW_CHECKLIST,
            checklistIntent.getStringExtra(com.example.widget.PlumeWidgetKeys.EXTRA_ACTION.name)
        )

        val simpleIntent = com.example.widget.PlumeQuickActions.buildQuickLaunchIntent(
            app,
            com.example.widget.PlumeWidgetKeys.ACTION_NEW_SIMPLE
        )
        assertEquals(
            com.example.widget.PlumeWidgetKeys.ACTION_NEW_SIMPLE,
            simpleIntent.getStringExtra(com.example.widget.PlumeWidgetKeys.EXTRA_ACTION.name)
        )
    }

    @Test
    fun `custom color labels and custom templates persist and reset cleanly`() {
        kotlinx.coroutines.runBlocking {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<PlumeApplication>()
            val prefs = app.preferencesRepository

            prefs.setCustomColorLabel(NoteColor.SAGE, "Personnel")
            prefs.setCustomColorLabel(NoteColor.TERRACOTTA, "Urgent")
            var ui = prefs.uiPreferences.first()
            assertEquals("Personnel", ui.colorLabel(NoteColor.SAGE))
            assertEquals("Urgent", ui.colorLabel(NoteColor.TERRACOTTA))
            assertEquals(NoteColor.PAPER.labelFr, ui.colorLabel(NoteColor.PAPER))

            prefs.resetCustomColorLabels()
            ui = prefs.uiPreferences.first()
            assertEquals(true, ui.customColorLabels.isEmpty())
            assertEquals(NoteColor.SAGE.labelFr, ui.colorLabel(NoteColor.SAGE))

            val tpl = com.example.data.model.NoteTemplate(
                id = "custom_test_1",
                name = "Fiche test",
                description = "Description",
                titlePattern = "Test {{date}}",
                content = "Contenu {{time}}",
                type = NoteType.MARKDOWN,
                color = NoteColor.MIST_BLUE,
                tags = listOf("test"),
                isBuiltIn = false
            )
            prefs.saveCustomTemplate(tpl)
            ui = prefs.uiPreferences.first()
            assertEquals(true, ui.customTemplates.any { it.id == "custom_test_1" && it.name == "Fiche test" })

            prefs.saveCustomTemplate(tpl.copy(name = "Fiche modifiée"))
            ui = prefs.uiPreferences.first()
            assertEquals(1, ui.customTemplates.count { it.id == "custom_test_1" })
            assertEquals("Fiche modifiée", ui.customTemplates.first { it.id == "custom_test_1" }.name)

            prefs.deleteCustomTemplate("custom_test_1")
            ui = prefs.uiPreferences.first()
            assertEquals(false, ui.customTemplates.any { it.id == "custom_test_1" })
        }
    }

    @Test
    fun `built-in templates provide localized sets and resolve date time placeholders`() {
        val frList = com.example.data.model.BuiltInTemplates.listForLanguage(com.example.data.model.AppLanguage.FR)
        val enList = com.example.data.model.BuiltInTemplates.listForLanguage(com.example.data.model.AppLanguage.EN)
        assertEquals(8, frList.size)
        assertEquals(8, enList.size)

        val meeting = com.example.data.model.BuiltInTemplates.findById(
            "builtin_meeting",
            com.example.data.model.AppLanguage.FR,
            emptyList()
        )
        assertNotNull(meeting)
        val resolved = com.example.data.model.BuiltInTemplates.resolvePlaceholders(
            "Réunion {{date}} à {{time}}",
            1700000000000L,
            com.example.data.model.AppLanguage.FR
        )
        assertEquals(false, resolved.contains("{{date}}"))
        assertEquals(false, resolved.contains("{{time}}"))
    }

    @Test
    fun `note comparator supports all 7 sort orders and alwaysPinFirst preference`() {
        val alpha = com.example.data.model.Note(
            id = "1",
            title = "Alpha",
            content = "",
            type = NoteType.SIMPLE,
            color = NoteColor.TERRACOTTA,
            tags = emptyList(),
            isPinned = false,
            isVaulted = false,
            isDeleted = false,
            createdAt = 100L,
            updatedAt = 300L,
            remoteFilename = "1.txt",
            remoteEtag = null,
            syncStatus = com.example.data.model.SyncStatus.SYNCED
        )
        val zeta = alpha.copy(
            id = "2",
            title = "zeta",
            color = NoteColor.PAPER,
            createdAt = 200L,
            updatedAt = 150L,
            remoteFilename = "2.txt"
        )
        val notes = listOf(alpha, zeta)

        assertEquals(listOf("1", "2"), notes.sortedWith(com.example.ui.viewmodel.NotesViewModel.comparatorFor(com.example.data.model.NoteSortOrder.UPDATED_DESC)).map { it.id })
        assertEquals(listOf("2", "1"), notes.sortedWith(com.example.ui.viewmodel.NotesViewModel.comparatorFor(com.example.data.model.NoteSortOrder.UPDATED_ASC)).map { it.id })
        assertEquals(listOf("2", "1"), notes.sortedWith(com.example.ui.viewmodel.NotesViewModel.comparatorFor(com.example.data.model.NoteSortOrder.CREATED_DESC)).map { it.id })
        assertEquals(listOf("1", "2"), notes.sortedWith(com.example.ui.viewmodel.NotesViewModel.comparatorFor(com.example.data.model.NoteSortOrder.CREATED_ASC)).map { it.id })
        assertEquals(listOf("1", "2"), notes.sortedWith(com.example.ui.viewmodel.NotesViewModel.comparatorFor(com.example.data.model.NoteSortOrder.TITLE_ASC)).map { it.id })
        assertEquals(listOf("2", "1"), notes.sortedWith(com.example.ui.viewmodel.NotesViewModel.comparatorFor(com.example.data.model.NoteSortOrder.TITLE_DESC)).map { it.id })
        assertEquals(listOf("2", "1"), notes.sortedWith(com.example.ui.viewmodel.NotesViewModel.comparatorFor(com.example.data.model.NoteSortOrder.COLOR)).map { it.id })

        kotlinx.coroutines.runBlocking {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<PlumeApplication>()
            app.preferencesRepository.setAlwaysPinFirst(false)
            assertEquals(false, app.preferencesRepository.uiPreferences.first().alwaysPinFirst)
            app.preferencesRepository.setAlwaysPinFirst(true)
            assertEquals(true, app.preferencesRepository.uiPreferences.first().alwaysPinFirst)
        }
    }

    @Test
    fun `in-note search finds non-overlapping case-insensitive matches`() {
        val text = "Plume notes, PLUME app, plumier, plume"
        val matches = com.example.ui.components.InNoteSearchHelper.findMatches(text, "plume")
        assertEquals(3, matches.size)
        assertEquals(0..4, matches[0])
        assertEquals(13..17, matches[1])
        assertEquals(33..37, matches[2])

        assertEquals(true, com.example.ui.components.InNoteSearchHelper.findMatches(text, "   ").isEmpty())
        assertEquals(true, com.example.ui.components.InNoteSearchHelper.findMatches("", "plume").isEmpty())

        val overlaps = com.example.ui.components.InNoteSearchHelper.findMatches("aaaa", "aa")
        assertEquals(listOf(0..1, 2..3), overlaps)
    }

    @Test
    fun `markdownToSimpleRich converts headings, lists, checklists and multiple inline styles with exact spans`() {
        val md = """
            # Grand Titre
            ## Sous-titre
            ### Section
            > Citation importante
            - **Terme** : *Définition* et ***les deux***
            - ~~barré~~, <u>souligné</u>, ==jaune== et <span style="color:#C14E22">terracotta</span>
            - [ ] À faire
            - [x] Fait
            ---
        """.trimIndent()

        val (plain, spans) = com.example.ui.components.RichTextCodec.markdownToSimpleRich(md)
        val lines = plain.lines()
        assertEquals("Grand Titre", lines[0])
        assertEquals("Sous-titre", lines[1])
        assertEquals("Section", lines[2])
        assertEquals("Citation importante", lines[3])
        assertEquals("• Terme : Définition et les deux", lines[4])
        assertEquals("• barré, souligné, jaune et terracotta", lines[5])
        assertEquals("☐ À faire", lines[6])
        assertEquals("☑ Fait", lines[7])
        assertEquals("──────────", lines[8])

        fun spanText(s: com.example.ui.components.RichSpan) = plain.substring(s.start, s.end)

        assertEquals(true, spans.any { spanText(it) == "Grand Titre" && it.bold && it.fontScale == 1.5f })
        assertEquals(true, spans.any { spanText(it) == "Sous-titre" && it.bold && it.fontScale == 1.25f })
        assertEquals(true, spans.any { spanText(it) == "Section" && it.bold && it.fontScale == 1.15f })
        assertEquals(true, spans.any { spanText(it) == "Citation importante" && it.italic })
        assertEquals(true, spans.any { spanText(it) == "Terme" && it.bold && !it.italic })
        assertEquals(true, spans.any { spanText(it) == "Définition" && it.italic && !it.bold })
        assertEquals(true, spans.any { spanText(it) == "les deux" && it.bold && it.italic })
        assertEquals(true, spans.any { spanText(it) == "barré" && it.strikethrough })
        assertEquals(true, spans.any { spanText(it) == "souligné" && it.underline })
        assertEquals(true, spans.any { spanText(it) == "jaune" && it.highlightHex == "#FFF176" })
        assertEquals(true, spans.any { spanText(it) == "terracotta" && it.textColorHex == "#C14E22" })
    }

    @Test
    fun `simpleRichToMarkdown roundtrips headings, checklists, bullets, dividers and inline formatting`() {
        val originalMd = """
            # Titre Principal
            ## Section
            - **Mot clé** et *note*
            - [ ] Tâche ouverte
            - [x] Tâche terminée
            ---
            Texte ==surligné== et <span style="color:#1E5BB8">bleu</span>
        """.trimIndent()

        val (plain, spans) = com.example.ui.components.RichTextCodec.markdownToSimpleRich(originalMd)
        val roundtripped = com.example.ui.components.RichTextCodec.simpleRichToMarkdown(plain, spans)
        assertEquals(originalMd, roundtripped)
    }

    @Test
    fun `editorViewModel setType converts markdown to simple even from preview mode and undo restores format`() {
        kotlinx.coroutines.runBlocking {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<PlumeApplication>()
            val created = app.notesRepository.createNote(NoteType.MARKDOWN).copy(
                title = "Note test",
                content = "## Ordre du jour\n- **Point** important\n- [ ] Action"
            )
            app.notesRepository.saveNote(created)

            val vm = com.example.ui.viewmodel.EditorViewModel(
                appContext = app,
                notesRepository = app.notesRepository,
                backupManager = app.backupManager,
                prefsRepository = app.preferencesRepository
            )
            vm.loadNote(
                noteId = created.id,
                initialType = NoteType.MARKDOWN,
                initialVaulted = false
            )
            // Wait until Ready state loads
            var attempts = 0
            while (vm.uiState.value !is com.example.ui.viewmodel.EditorUiState.Ready && attempts < 80) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                kotlinx.coroutines.delay(25)
                attempts++
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val ready = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals(NoteType.MARKDOWN, ready.note.type)

            // Turn on preview mode first, then switch to SIMPLE
            vm.togglePreviewMode()
            vm.setType(NoteType.SIMPLE)

            val afterSimple = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals(NoteType.SIMPLE, afterSimple.note.type)
            assertEquals(false, afterSimple.isPreviewMode)
            assertEquals("Ordre du jour\n• Point important\n☐ Action", afterSimple.note.content)
            val convertedSpans = com.example.ui.components.RichTextCodec.decodeSpans(afterSimple.note.formattingJson)
            assertEquals(true, convertedSpans.any { afterSimple.note.content.substring(it.start, it.end) == "Ordre du jour" && it.bold && it.fontScale == 1.25f })
            assertEquals(true, convertedSpans.any { afterSimple.note.content.substring(it.start, it.end) == "Point" && it.bold })

            // Switch back to MARKDOWN
            vm.setType(NoteType.MARKDOWN)
            val afterBackToMd = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals(NoteType.MARKDOWN, afterBackToMd.note.type)
            assertEquals("## Ordre du jour\n- **Point** important\n- [ ] Action", afterBackToMd.note.content)
            assertEquals("", afterBackToMd.note.formattingJson)

            // Undo restores SIMPLE with formattingJson
            vm.undo()
            val afterUndo = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals(NoteType.SIMPLE, afterUndo.note.type)
            assertEquals("Ordre du jour\n• Point important\n☐ Action", afterUndo.note.content)
            assertNotEquals("", afterUndo.note.formattingJson)

            app.notesRepository.hardDeleteNote(created.id)
        }
    }

    @Test
    fun `main activity launches and renders home screen cleanly`() {
        val controller = org.robolectric.Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.setup().get()
        assertNotNull(activity)
        controller.pause().stop().destroy()
    }

    @Test
    fun `room database opens and creates notes without schema error`() {
        kotlinx.coroutines.runBlocking {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<PlumeApplication>()
            val created = app.notesRepository.createNote(NoteType.SIMPLE)
            assertNotNull(app.notesRepository.getNoteById(created.id))
            app.notesRepository.hardDeleteNote(created.id)
        }
    }
}
