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
        assertEquals("☐ Pain\n☑ Lait", parsed.content)
        assertEquals(
            "- [ ] Pain\n- [x] Lait",
            com.example.ui.components.BlockDocumentCodec.toMarkdown(
                com.example.ui.components.BlockDocumentCodec.decode(parsed.documentJson)
            )
        )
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
    fun `editorViewModel toggles markdown source mode preserving heading uuids and undo restores document`() {
        kotlinx.coroutines.runBlocking {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<PlumeApplication>()
            val initialDoc = com.example.ui.components.BlockDocumentCodec.fromMarkdown(
                "## Ordre du jour\n- **Point** important\n- [ ] Action"
            )
            val originalHeadingId = initialDoc.headingBlocks().single().id
            val created = app.notesRepository.createNote(NoteType.MARKDOWN).copy(
                title = "Note test",
                content = com.example.ui.components.BlockDocumentCodec.toPlainText(initialDoc),
                documentJson = com.example.ui.components.BlockDocumentCodec.encode(initialDoc)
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
            var attempts = 0
            while (vm.uiState.value !is com.example.ui.viewmodel.EditorUiState.Ready && attempts < 80) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                kotlinx.coroutines.delay(25)
                attempts++
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val ready = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals(false, ready.isPreviewMode)
            assertEquals(false, ready.isMarkdownSourceMode)

            // Preview -> Markdown Source mode
            vm.togglePreviewMode()
            vm.toggleMarkdownSourceMode()
            val inSource = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals(false, inSource.isPreviewMode)
            assertEquals(true, inSource.isMarkdownSourceMode)
            assertEquals(true, inSource.markdownSourceDraft.contains("## Ordre du jour"))

            // Edit heading title in Markdown source -> returning to visual editor keeps heading UUID
            vm.updateMarkdownSourceDraft("## Ordre du jour\n- **Point** modifié\n- [x] Action")
            vm.toggleMarkdownSourceMode()

            val afterVisual = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals(false, afterVisual.isMarkdownSourceMode)
            val updatedDoc = com.example.ui.components.BlockDocumentCodec.decode(afterVisual.note.documentJson)
            assertEquals(originalHeadingId, updatedDoc.headingBlocks().single().id)
            assertEquals(true, afterVisual.note.content.contains("☑ Action"))

            // Undo restores previous block document state
            vm.undo()
            val afterUndo = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals(true, afterUndo.note.content.contains("☐ Action"))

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

    @Test
    fun `image attachment manager downscales oversized images and preserves valid JPEG`() {
        kotlinx.coroutines.runBlocking {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<PlumeApplication>()
            val manager = app.imageAttachmentManager
            val bmp = android.graphics.Bitmap.createBitmap(2400, 1800, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            canvas.drawColor(android.graphics.Color.rgb(42, 128, 190))
            val pngBytes = java.io.ByteArrayOutputStream().use { baos ->
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, baos)
                baos.toByteArray()
            }
            bmp.recycle()

            val att = manager.importRawImageBytes(pngBytes, vaultKey = null)
            assertEquals("image/jpeg", att.mimeType)
            assertEquals(false, att.isEncrypted)
            assertEquals(1600, att.width)
            assertEquals(1200, att.height)
            assertEquals(true, manager.hasLocalFile(att))

            val decoded = manager.loadBitmap(att, vaultKey = null, maxDimensionPx = 800)
            assertNotNull(decoded)
            assertEquals(true, decoded!!.width > 0 && decoded.height > 0)

            manager.deleteAttachmentFile(att)
            assertEquals(false, manager.hasLocalFile(att))
        }
    }

    @Test
    fun `vault note attachment files encrypt on vault move and re-encrypt on password change`() {
        kotlinx.coroutines.runBlocking {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<PlumeApplication>()
            val repo = app.notesRepository
            val manager = app.imageAttachmentManager

            repo.setupVaultPassword("vaultPass123", enableBiometric = false)
            assertEquals(true, repo.unlockVault("vaultPass123"))

            val bmp = android.graphics.Bitmap.createBitmap(400, 300, android.graphics.Bitmap.Config.ARGB_8888)
            val pngBytes = java.io.ByteArrayOutputStream().use {
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                it.toByteArray()
            }
            bmp.recycle()

            val plainAtt = manager.importRawImageBytes(pngBytes, vaultKey = null)
            val note = repo.createNote(NoteType.MARKDOWN).copy(
                title = "Note avec photo",
                content = "Texte privé",
                attachments = listOf(plainAtt)
            )
            repo.saveNote(note)

            // Move note into vault -> file must become encrypted (.enc) and unreadable without key
            assertEquals(true, repo.moveNoteVaultState(note.id, moveToVault = true))
            val vaultedNote = repo.getNoteById(note.id)!!
            assertEquals(true, vaultedNote.isVaulted)
            assertEquals(true, vaultedNote.attachments.single().isEncrypted)
            val encAtt = vaultedNote.attachments.single()
            assertEquals(true, manager.hasLocalFile(encAtt))
            assertNull(manager.loadBitmap(encAtt, vaultKey = null))
            assertNotNull(manager.loadBitmap(encAtt, vaultKey = repo.getActiveVaultKey()))

            // Change master password -> attachment re-encrypted cleanly with new key
            assertEquals(true, repo.changeMasterPassword("vaultPass123", "newVaultPass456"))
            val afterPwdChange = repo.getNoteById(note.id)!!
            assertNotNull(manager.loadBitmap(afterPwdChange.attachments.single(), vaultKey = repo.getActiveVaultKey()))

            // Move back out of vault -> decrypted to plain .jpg
            assertEquals(true, repo.moveNoteVaultState(note.id, moveToVault = false))
            val publicAgain = repo.getNoteById(note.id)!!
            assertEquals(false, publicAgain.isVaulted)
            assertEquals(false, publicAgain.attachments.single().isEncrypted)
            assertNotNull(manager.loadBitmap(publicAgain.attachments.single(), vaultKey = null))

            repo.softDeleteNote(note.id)
            assertEquals(1, repo.hardDeleteNote(note.id))
            assertEquals(false, manager.hasLocalFile(publicAgain.attachments.single()))
        }
    }

    @Test
    fun `noteFileCodec and backupManager zip roundtrip preserve note attachments`() {
        kotlinx.coroutines.runBlocking {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<PlumeApplication>()
            val repo = app.notesRepository
            val manager = app.imageAttachmentManager

            val bmp = android.graphics.Bitmap.createBitmap(320, 240, android.graphics.Bitmap.Config.ARGB_8888)
            val pngBytes = java.io.ByteArrayOutputStream().use {
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                it.toByteArray()
            }
            bmp.recycle()

            val att = manager.importRawImageBytes(pngBytes, vaultKey = null)
            val note = repo.createNote(NoteType.MARKDOWN).copy(
                title = "Photo ZIP",
                content = "![Image](.plume-assets/${att.filename})",
                attachments = listOf(att)
            )
            repo.saveNote(note)

            // Verify NoteFileCodec index roundtrip
            val entity = app.database.noteDao().getNoteById(note.id)!!
            val indexJson = NoteFileCodec.encodeIndex(listOf(entity))
            val decodedIndex = NoteFileCodec.decodeIndex(indexJson)
            val parsedEntity = NoteFileCodec.parseImportedNote(
                filename = entity.remoteFilename,
                rawText = NoteFileCodec.serializePublicNoteContent(entity),
                indexEntry = decodedIndex[entity.remoteFilename],
                lastModified = entity.updatedAt
            )
            val parsedAttachments = com.example.data.model.NoteAttachmentCodec.decode(parsedEntity.attachmentsJson)
            assertEquals(1, parsedAttachments.size)
            assertEquals(att.filename, parsedAttachments[0].filename)

            // Export all to ZIP
            val zipFile = java.io.File(app.cacheDir, "test_backup_assets.zip")
            val zipUri = android.net.Uri.fromFile(zipFile)
            val exportedCount = app.backupManager.exportAllToZip(zipUri).getOrThrow()
            assertEquals(true, exportedCount >= 1)

            // Delete local note + image, then restore from ZIP
            repo.softDeleteNote(note.id)
            assertEquals(1, repo.hardDeleteNote(note.id))
            assertEquals(false, manager.hasLocalFile(att))

            val importedCount = app.backupManager.importFromZip(zipUri).getOrThrow()
            assertEquals(true, importedCount >= 1)

            val restoredNote = repo.getNoteById(note.id)
            assertNotNull(restoredNote)
            assertEquals(1, restoredNote!!.attachments.size)
            assertEquals(att.filename, restoredNote.attachments[0].filename)
            assertEquals(true, manager.hasLocalFile(restoredNote.attachments[0]))
            assertNotNull(manager.loadBitmap(restoredNote.attachments[0], vaultKey = null))

            repo.softDeleteNote(note.id)
            repo.hardDeleteNote(note.id)
            zipFile.delete()
        }
    }

    @Test
    fun `inline note media helper splits segments, inserts at cursor, and strips markers cleanly`() {
        val att1 = com.example.data.model.NoteAttachment(id = "a1", filename = "img_1.jpg")
        val att2 = com.example.data.model.NoteAttachment(id = "a2", filename = "img_2.jpg")
        val initial = "Voici un selfie\nFin"

        val (withImg, cursorAfter) = com.example.ui.components.InlineNoteMediaHelper.insertImageMarkersAtCursor(
            content = initial,
            cursorOffset = "Voici un selfie".length,
            filenames = listOf(att1.filename)
        )
        assertEquals("Voici un selfie\n![Image](.plume-assets/img_1.jpg)\nFin", withImg)
        assertEquals("Voici un selfie\n![Image](.plume-assets/img_1.jpg)\n".length, cursorAfter)

        val segments = com.example.ui.components.InlineNoteMediaHelper.splitContentSegments(
            content = withImg,
            attachments = listOf(att1, att2)
        )
        assertEquals(3, segments.size)
        val txt0 = segments[0] as com.example.ui.components.NoteContentSegment.Text
        val img1 = segments[1] as com.example.ui.components.NoteContentSegment.Image
        val txt2 = segments[2] as com.example.ui.components.NoteContentSegment.Text
        assertEquals("Voici un selfie", txt0.text)
        assertEquals("img_1.jpg", img1.filename)
        assertEquals("Fin", txt2.text)

        val unplaced = com.example.ui.components.InlineNoteMediaHelper.unreferencedAttachments(
            content = withImg,
            attachments = listOf(att1, att2)
        )
        assertEquals(listOf(att2), unplaced)

        assertEquals(
            "Voici un selfie\nFin",
            com.example.ui.components.InlineNoteMediaHelper.stripInlineImageMarkers(withImg)
        )
        assertEquals(
            "Voici un selfie\nFin",
            com.example.ui.components.InlineNoteMediaHelper.removeAttachmentMarkers(withImg, att1.filename)
        )
    }

    @Test
    fun `simple and markdown conversion preserves inline image markers verbatim`() {
        val md = "## Selfie\n\nVoici un **selfie**\n![Image](.plume-assets/img_selfie.jpg)\nFin"
        val (simpleText, spans) = com.example.ui.components.RichTextCodec.markdownToSimpleRich(md)
        assertEquals(true, simpleText.contains("![Image](.plume-assets/img_selfie.jpg)"))
        assertEquals(true, spans.any { simpleText.substring(it.start, it.end) == "selfie" && it.bold })

        val backToMd = com.example.ui.components.RichTextCodec.simpleRichToMarkdown(simpleText, spans)
        assertEquals(md, backToMd)
    }

    @Test
    fun `noteAttachmentCodec preserves custom displayWidthPercent and defaults legacy entries to 92`() {
        val legacyJson = """[{"id":"old-1","filename":"legacy.jpg","mimeType":"image/jpeg"}]"""
        val decodedLegacy = com.example.data.model.NoteAttachmentCodec.decode(legacyJson)
        assertEquals(1, decodedLegacy.size)
        assertEquals(92, decodedLegacy[0].displayWidthPercent)

        val resized = decodedLegacy[0].copy(displayWidthPercent = 55)
        val encoded = com.example.data.model.NoteAttachmentCodec.encode(listOf(resized))
        val roundtrip = com.example.data.model.NoteAttachmentCodec.decode(encoded)
        assertEquals(1, roundtrip.size)
        assertEquals(55, roundtrip[0].displayWidthPercent)
    }

    @Test
    fun `editorViewModel resizeAttachment updates image block width and updateDocument supports undo`() {
        kotlinx.coroutines.runBlocking {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<PlumeApplication>()
            val att = com.example.data.model.NoteAttachment(
                id = "att-resize-1",
                filename = "img_resize.jpg",
                width = 800,
                height = 600
            )
            val initialDoc = com.example.data.model.PlumeDocument(
                blocks = listOf(
                    com.example.data.model.ImageBlock(
                        attachmentId = att.id,
                        filename = att.filename,
                        displayWidthPercent = att.displayWidthPercent
                    ),
                    com.example.data.model.ParagraphBlock(
                        runs = listOf(
                            com.example.data.model.TextRun(text = "Texte "),
                            com.example.data.model.TextRun(
                                text = "important",
                                marks = com.example.data.model.TextMarks(bold = true)
                            )
                        )
                    )
                )
            )
            val created = app.notesRepository.createNote(NoteType.MARKDOWN).copy(
                title = "Image Block",
                content = com.example.ui.components.BlockDocumentCodec.toPlainText(initialDoc),
                documentJson = com.example.ui.components.BlockDocumentCodec.encode(initialDoc),
                attachments = listOf(att)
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
            var attempts = 0
            while (vm.uiState.value !is com.example.ui.viewmodel.EditorUiState.Ready && attempts < 80) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                kotlinx.coroutines.delay(25)
                attempts++
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            // Resize attachment (including clamping bounds) updates both attachment and ImageBlock
            vm.resizeAttachment(att.id, 10)
            var ready = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals(25, ready.note.attachments.single().displayWidthPercent)
            assertEquals(
                25,
                com.example.ui.components.BlockDocumentCodec.decode(ready.note.documentJson)
                    .blocks.filterIsInstance<com.example.data.model.ImageBlock>().single().displayWidthPercent
            )

            vm.resizeAttachment(att.id, 140)
            ready = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals(100, ready.note.attachments.single().displayWidthPercent)

            vm.resizeAttachment(att.id, 62)
            ready = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals(62, ready.note.attachments.single().displayWidthPercent)

            // Prepend a paragraph block above the image and undo
            val curDoc = com.example.ui.components.BlockDocumentCodec.decode(ready.note.documentJson)
            val withTopPara = curDoc.copy(
                blocks = listOf(
                    com.example.data.model.ParagraphBlock(
                        runs = listOf(com.example.data.model.TextRun("Légende au-dessus"))
                    )
                ) + curDoc.blocks
            )
            vm.updateDocument(withTopPara, forceSnapshot = true)
            ready = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals(3, com.example.ui.components.BlockDocumentCodec.decode(ready.note.documentJson).blocks.size)

            vm.undo()
            ready = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals(2, com.example.ui.components.BlockDocumentCodec.decode(ready.note.documentJson).blocks.size)

            vm.saveNowOnExit()
            kotlinx.coroutines.delay(50)
            val saved = app.notesRepository.getNoteById(created.id)!!
            assertEquals(62, saved.attachments.single().displayWidthPercent)

            app.notesRepository.hardDeleteNote(created.id)
        }
    }

    @Test
    fun `noteExportFormatter generates editable RTF with formatting and embedded PNG and JPEG images`() {
        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val fakeJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)

        val mdNote = com.example.data.model.Note(
            id = "rtf-md-1",
            title = "Rapport Plume",
            content = "# Intro\nTexte **gras** et *italique*\n- [x] Fait\n![Image](.plume-assets/img_inline.png)\nFin",
            type = NoteType.MARKDOWN,
            color = com.example.data.model.NoteColor.SAGE,
            tags = listOf("projet"),
            isPinned = false,
            isVaulted = false,
            isDeleted = false,
            createdAt = 1000L,
            updatedAt = 2000L,
            remoteFilename = "rtf-md-1.md",
            remoteEtag = null,
            syncStatus = com.example.data.model.SyncStatus.SYNCED
        )

        assertEquals(
            "Rapport Plume.rtf",
            com.example.data.sync.NoteExportFormatter.buildExportFilename(
                mdNote,
                com.example.data.sync.NoteExportFormat.RTF
            )
        )
        assertEquals("application/rtf", com.example.data.sync.NoteExportFormat.RTF.mimeType)

        val mdRtf = com.example.data.sync.NoteExportFormatter.toFormattedRtf(
            mdNote,
            mapOf(
                "img_inline.png" to com.example.data.sync.NoteExportFormatter.RtfImagePayload(
                    filename = "img_inline.png",
                    bytes = fakePng,
                    width = 800,
                    height = 600,
                    displayWidthPercent = 70
                ),
                "img_extra.jpg" to com.example.data.sync.NoteExportFormatter.RtfImagePayload(
                    filename = "img_extra.jpg",
                    bytes = fakeJpeg,
                    width = 640,
                    height = 480,
                    displayWidthPercent = 92
                )
            )
        )
        assertEquals(true, mdRtf.startsWith("{\\rtf1\\ansi"))
        assertEquals(true, mdRtf.contains("{\\fonttbl"))
        assertEquals(true, mdRtf.contains("{\\colortbl"))
        assertEquals(true, mdRtf.contains("\\b gras}"))
        assertEquals(true, mdRtf.contains("\\i italique}"))
        assertEquals(true, mdRtf.contains("\\pict\\pngblip"))
        assertEquals(true, mdRtf.contains("89504e470d0a1a0a"))
        assertEquals(true, mdRtf.contains("\\pict\\jpegblip"))
        assertEquals(true, mdRtf.contains("ffd8ffe00010"))

        val styledDoc = com.example.data.model.PlumeDocument(
            blocks = listOf(
                com.example.data.model.ParagraphBlock(
                    runs = listOf(
                        com.example.data.model.TextRun(
                            text = "Urgent",
                            marks = com.example.data.model.TextMarks(bold = true, textColor = "#C14E22")
                        ),
                        com.example.data.model.TextRun(text = " "),
                        com.example.data.model.TextRun(
                            text = "surligné",
                            marks = com.example.data.model.TextMarks(highlightColor = "#FFF176")
                        )
                    )
                ),
                com.example.data.model.ImageBlock(
                    attachmentId = "img-inline-1",
                    filename = "img_inline.png",
                    displayWidthPercent = 80
                )
            )
        )
        val simpleNote = mdNote.copy(
            id = "rtf-simple-1",
            title = "Block RTF",
            type = NoteType.MARKDOWN,
            content = com.example.ui.components.BlockDocumentCodec.toPlainText(styledDoc),
            documentJson = com.example.ui.components.BlockDocumentCodec.encode(styledDoc)
        )
        val simpleRtf = com.example.data.sync.NoteExportFormatter.toFormattedRtf(
            simpleNote,
            mapOf(
                "img_inline.png" to com.example.data.sync.NoteExportFormatter.RtfImagePayload(
                    filename = "img_inline.png",
                    bytes = fakePng,
                    width = 400,
                    height = 300,
                    displayWidthPercent = 80
                )
            )
        )
        assertEquals(true, simpleRtf.contains("\\red193\\green78\\blue34"))
        assertEquals(true, simpleRtf.contains("\\highlight"))
        assertEquals(true, simpleRtf.contains("\\pict\\pngblip"))
    }

    @Test
    fun `linkDetectorHelper finds raw URLs, markdown links and richSpan links at caret offset`() {
        val md = "Voir [Site Plume](https://plume.example/docs) ou https://google.com."
        val atLabel = com.example.ui.components.LinkDetectorHelper.findLinkAtOffset(
            text = md,
            offset = 10,
            isMarkdown = true
        )
        assertNotNull(atLabel)
        assertEquals("Site Plume", atLabel!!.label)
        assertEquals("https://plume.example/docs", atLabel.url)

        val atRawUrl = com.example.ui.components.LinkDetectorHelper.findLinkAtOffset(
            text = md,
            offset = md.indexOf("google.com"),
            isMarkdown = true
        )
        assertNotNull(atRawUrl)
        assertEquals("https://google.com", atRawUrl!!.url)

        assertNull(
            com.example.ui.components.LinkDetectorHelper.findLinkAtOffset(
                text = md,
                offset = 2,
                isMarkdown = true
            )
        )

        val richText = "Clique ici pour voir"
        val richSpans = listOf(
            com.example.ui.components.RichSpan(
                start = 7,
                end = 10,
                underline = true,
                linkUrl = "https://android.com"
            )
        )
        val atRich = com.example.ui.components.LinkDetectorHelper.findLinkAtOffset(
            text = richText,
            offset = 8,
            isMarkdown = false,
            richSpans = richSpans
        )
        assertNotNull(atRich)
        assertEquals("ici", atRich!!.label)
        assertEquals("https://android.com", atRich.url)

        val mdOut = com.example.ui.components.RichTextCodec.simpleRichToMarkdown(richText, richSpans)
        assertEquals(true, mdOut.contains("[ici](https://android.com)"))
    }

    @Test
    fun `linkDetectorHelper normalizes bare domains, edits links, and removes links in Simple and Markdown`() {
        assertEquals("https://google.com", com.example.ui.components.LinkDetectorHelper.normalizeUserLinkInput("google.com"))
        assertEquals("https://www.plume.app", com.example.ui.components.LinkDetectorHelper.normalizeUserLinkInput("www.plume.app"))
        assertNull(com.example.ui.components.LinkDetectorHelper.normalizeUserLinkInput("pas un lien"))

        val bareSentence = "Ouvrir google.com, vite"
        val bareToken = com.example.ui.components.LinkDetectorHelper.findBareDomainTokenAt(
            text = bareSentence,
            offset = bareSentence.indexOf("google.com") + 3
        )
        assertNotNull(bareToken)
        assertEquals("google.com", bareToken!!.label)
        assertEquals("https://google.com", bareToken.url)

        val mdApplied = com.example.ui.components.LinkDetectorHelper.applyLinkEdit(
            text = bareSentence,
            spans = emptyList(),
            isMarkdown = true,
            selectionStart = bareToken.start,
            selectionEnd = bareToken.end,
            existingLink = bareToken,
            labelInput = "Google",
            urlInput = "google.com"
        )
        assertNotNull(mdApplied)
        assertEquals("Ouvrir [Google](https://google.com), vite", mdApplied!!.first)

        val mdDetected = com.example.ui.components.LinkDetectorHelper.findLinkAtOffset(
            text = mdApplied.first,
            offset = mdApplied.first.indexOf("Google") + 2,
            isMarkdown = true
        )
        assertNotNull(mdDetected)
        val mdRemoved = com.example.ui.components.LinkDetectorHelper.removeLink(
            text = mdApplied.first,
            spans = emptyList(),
            isMarkdown = true,
            existingLink = mdDetected!!
        )
        assertEquals("Ouvrir Google, vite", mdRemoved.first)

        val simpleApplied = com.example.ui.components.LinkDetectorHelper.applyLinkEdit(
            text = bareSentence,
            spans = emptyList(),
            isMarkdown = false,
            selectionStart = bareToken.start,
            selectionEnd = bareToken.end,
            existingLink = bareToken,
            labelInput = "Google",
            urlInput = "google.com"
        )
        assertNotNull(simpleApplied)
        assertEquals("Ouvrir Google, vite", simpleApplied!!.first)
        assertEquals(1, simpleApplied.second.size)
        assertEquals("https://google.com", simpleApplied.second[0].linkUrl)

        val simpleDetected = com.example.ui.components.LinkDetectorHelper.findLinkAtOffset(
            text = simpleApplied.first,
            offset = simpleApplied.first.indexOf("Google") + 2,
            isMarkdown = false,
            richSpans = simpleApplied.second
        )
        assertNotNull(simpleDetected)
        val simpleRemoved = com.example.ui.components.LinkDetectorHelper.removeLink(
            text = simpleApplied.first,
            spans = simpleApplied.second,
            isMarkdown = false,
            existingLink = simpleDetected!!
        )
        assertEquals("Ouvrir Google, vite", simpleRemoved.first)
        assertEquals(0, simpleRemoved.second.size)
    }

    @Test
    fun `markdownExcerptHelper cleans markdown syntax and decodes entities for card excerpts`() {
        val raw = "# Titre principal\nTexte **gras**, *italique*, ~~barré~~, ==surligné== et `code`.\n- [ ] Faire\n- [x] Fait\nVoir [Ma Note](plume://note/abc-123#sec) et https://plume.app\nA&nbsp;&amp;&nbsp;B\n![Photo](.plume-assets/img.jpg)"
        val cleaned = com.example.ui.components.MarkdownExcerptHelper.clean(raw)
        assertEquals(false, cleaned.contains("# "))
        assertEquals(false, cleaned.contains("**"))
        assertEquals(false, cleaned.contains("~~"))
        assertEquals(false, cleaned.contains("=="))
        assertEquals(false, cleaned.contains("`"))
        assertEquals(false, cleaned.contains("plume://"))
        assertEquals(false, cleaned.contains("&nbsp;"))
        assertEquals(false, cleaned.contains(".plume-assets/"))
        assertEquals(true, cleaned.contains("Titre principal"))
        assertEquals(true, cleaned.contains("gras"))
        assertEquals(true, cleaned.contains("☐ Faire"))
        assertEquals(true, cleaned.contains("☑ Fait"))
        assertEquals(true, cleaned.contains("Ma Note"))
        assertEquals(true, cleaned.contains("A & B"))
    }

    @Test
    fun `noteFileCodec mergeIndexEntries merges per note, preserves remote entries, and supports legacy v2 index`() {
        val legacyJson = """{"version":2,"notes":[{"id":"remote-1","filename":"r1.md","title":"Distante","type":"MARKDOWN","color":"PAPER","tagsCsv":"","isPinned":false,"isVaulted":false,"createdAt":100,"updatedAt":500}]}"""
        val decodedLegacy = NoteFileCodec.decodeIndex(legacyJson)
        assertEquals(1, decodedLegacy.size)
        assertEquals(false, decodedLegacy["r1.md"]?.isArchived)

        val sharedRemoteOlder = com.example.data.sync.PlumeIndexEntry(
            id = "shared-1",
            filename = "shared.md",
            title = "Ancien titre",
            type = "MARKDOWN",
            color = "PAPER",
            tagsCsv = "",
            isPinned = false,
            isVaulted = false,
            createdAt = 100L,
            updatedAt = 200L,
            isArchived = false
        )
        val remoteOnly = decodedLegacy["r1.md"]!!
        val sharedLocalNewer = NoteEntity(
            id = "shared-1",
            title = "Nouveau titre",
            content = "Contenu",
            type = NoteType.MARKDOWN,
            color = NoteColor.SAGE,
            remoteFilename = "shared.md",
            createdAt = 100L,
            updatedAt = 900L,
            isArchived = true
        )
        val merged = NoteFileCodec.mergeIndexEntries(
            existingRemote = mapOf("r1.md" to remoteOnly, "shared.md" to sharedRemoteOlder),
            localNotes = listOf(sharedLocalNewer)
        )
        assertEquals(2, merged.size)
        assertEquals("Distante", merged["r1.md"]?.title)
        assertEquals("Nouveau titre", merged["shared.md"]?.title)
        assertEquals(true, merged["shared.md"]?.isArchived)

        val encodedV4 = NoteFileCodec.encodeIndexEntries(merged.values)
        assertEquals(true, encodedV4.contains("\"version\": 4"))
        assertEquals(true, NoteFileCodec.decodeIndex(encodedV4)["shared.md"]?.isArchived)
    }

    @Test
    fun `internalLinkHelper extracts deduplicated heading slugs ignoring code fences and parses links`() {
        val md = """
            # Introduction
            ## Détails étape
            ```md
            # Ignoré dans code
            ```
            ## Détails étape
            ### Détails étape
        """.trimIndent()
        val headings = com.example.ui.components.InternalLinkHelper.extractHeadings(md)
        assertEquals(4, headings.size)
        assertEquals(listOf("introduction", "details-etape", "details-etape-2", "details-etape-3"), headings.map { it.slug })

        val href = com.example.ui.components.InternalLinkHelper.buildLink("note-42", "details-etape-2")
        assertEquals("plume://note/note-42#details-etape-2", href)
        val parsed = com.example.ui.components.InternalLinkHelper.parseLink(href)
        assertNotNull(parsed)
        assertEquals("note-42", parsed!!.noteId)
        assertEquals("details-etape-2", parsed.targetId)
        assertEquals(true, com.example.ui.components.LinkDetectorHelper.normalizeUserLinkInput(href) == href)
        assertNull(com.example.ui.components.InternalLinkHelper.parseLink("https://example.com"))
    }

    @Test
    fun `markdownTableHelper parses and serializes GFM tables with escaped pipes`() {
        val doc = "Avant\n| Nom | Note |\n| --- | --- |\n| Alice | A\\|B |\n| Bob | OK |\nAprès"
        val caretInTable = doc.indexOf("Alice") + 1
        val block = com.example.ui.components.MarkdownTableHelper.parseTableAtOffset(doc, caretInTable)
        assertNotNull(block)
        assertEquals(3, block!!.rows.size)
        assertEquals(listOf("Nom", "Note"), block.rows[0])
        assertEquals(listOf("Alice", "A|B"), block.rows[1])
        assertEquals(listOf("Bob", "OK"), block.rows[2])

        val serialized = com.example.ui.components.MarkdownTableHelper.serialize(block.rows)
        assertEquals("| Nom | Note |\n| --- | --- |\n| Alice | A\\|B |\n| Bob | OK |", serialized)
        assertNull(com.example.ui.components.MarkdownTableHelper.parseTableAtOffset(doc, 2))
    }

    @Test
    fun `simple and markdown parity preserves inline code, code blocks, and multiple tables`() {
        val md = """
            Texte avec `codeInline` et **gras**
            ```kotlin
            val x = 1
            ```
            | A | B |
            | --- | --- |
            | 1 | 2 |

            Milieu

            | C | D |
            | --- | --- |
            | 3 | 4 |
        """.trimIndent()

        val (plain, spans) = com.example.ui.components.RichTextCodec.markdownToSimpleRich(md)
        assertEquals(true, spans.any { it.code && plain.substring(it.start, it.end) == "codeInline" })
        assertEquals(true, plain.contains("```kotlin"))
        assertEquals(true, plain.contains("val x = 1"))

        val tables = com.example.ui.components.MarkdownTableHelper.parseAllTables(plain)
        assertEquals(2, tables.size)
        assertEquals(listOf("A", "B"), tables[0].rows[0])
        assertEquals(listOf("C", "D"), tables[1].rows[0])

        val roundtrip = com.example.ui.components.RichTextCodec.simpleRichToMarkdown(plain, spans)
        assertEquals(md, roundtrip)
    }

    @Test
    fun `markdownTableHelper parses empty 3x3 grid without leaking pipe lines`() {
        val emptyRows = List(3) { List(3) { "" } }
        val serialized = com.example.ui.components.MarkdownTableHelper.serialize(emptyRows)
        val doc = "Intro\n$serialized\nSuite"

        val all = com.example.ui.components.MarkdownTableHelper.parseAllTables(doc)
        assertEquals(1, all.size)
        assertEquals(3, all[0].rows.size)
        assertEquals(listOf("", "", ""), all[0].rows[0])
        assertEquals(listOf("", "", ""), all[0].rows[2])
        assertEquals("Intro", doc.substring(0, all[0].start).trim())
        assertEquals("Suite", doc.substring(all[0].end).trim())

        val atCaret = com.example.ui.components.MarkdownTableHelper.parseTableAtOffset(doc, all[0].end - 1)
        assertNotNull(atCaret)
        assertEquals(3, atCaret!!.rows.size)
    }

    @Test
    fun `internalLinkHelper extracts heading UUIDs from PlumeDocument ignoring styled paragraphs`() {
        val doc = com.example.data.model.PlumeDocument(
            blocks = listOf(
                com.example.data.model.HeadingBlock(
                    id = "uuid-h1",
                    level = 1,
                    runs = listOf(com.example.data.model.TextRun("Grand Titre"))
                ),
                com.example.data.model.ParagraphBlock(
                    id = "uuid-p1",
                    runs = listOf(
                        com.example.data.model.TextRun(
                            text = "Mot important dans une phrase",
                            marks = com.example.data.model.TextMarks(bold = true, fontScale = 1.3f)
                        )
                    )
                ),
                com.example.data.model.HeadingBlock(
                    id = "uuid-h2-a",
                    level = 2,
                    runs = listOf(com.example.data.model.TextRun("Sous section"))
                ),
                com.example.data.model.HeadingBlock(
                    id = "uuid-h2-b",
                    level = 3,
                    runs = listOf(com.example.data.model.TextRun("Sous section"))
                )
            )
        )

        val headings = com.example.ui.components.InternalLinkHelper.extractHeadings(doc)
        assertEquals(3, headings.size)
        assertEquals(listOf("uuid-h1", "uuid-h2-a", "uuid-h2-b"), headings.map { it.blockId })
        assertEquals(listOf("Grand Titre", "Sous section", "Sous section"), headings.map { it.text })
        assertEquals(listOf(1, 2, 3), headings.map { it.level })
        assertEquals(listOf("grand-titre", "sous-section", "sous-section-2"), headings.map { it.slug })

        assertEquals("uuid-h2-b", com.example.ui.components.InternalLinkHelper.resolveTargetBlockId(doc, "uuid-h2-b"))
        assertEquals("uuid-h2-b", com.example.ui.components.InternalLinkHelper.resolveTargetBlockId(doc, "sous-section-2"))
        assertNull(com.example.ui.components.InternalLinkHelper.resolveTargetBlockId(doc, "missing-uuid"))
    }

    @Test
    fun `blockDocumentCodec serializes schema v1 blocks and preserves heading UUIDs across markdown roundtrip`() {
        val doc = com.example.data.model.PlumeDocument(
            schemaVersion = 1,
            blocks = listOf(
                com.example.data.model.HeadingBlock(
                    id = "sec-intro",
                    level = 1,
                    runs = listOf(com.example.data.model.TextRun("Introduction"))
                ),
                com.example.data.model.CalloutBlock(
                    id = "callout-1",
                    tone = com.example.data.model.CalloutTone.WARNING,
                    runs = listOf(com.example.data.model.TextRun("Attention à la syntaxe"))
                ),
                com.example.data.model.TableBlock(
                    id = "tbl-1",
                    rows = listOf(
                        com.example.data.model.TableRowData(
                            isHeader = true,
                            cells = listOf(
                                com.example.data.model.TableCellData(runs = listOf(com.example.data.model.TextRun("Col A"))),
                                com.example.data.model.TableCellData(runs = listOf(com.example.data.model.TextRun("Col B")))
                            )
                        ),
                        com.example.data.model.TableRowData(
                            isHeader = false,
                            cells = listOf(
                                com.example.data.model.TableCellData(runs = listOf(com.example.data.model.TextRun("1"))),
                                com.example.data.model.TableCellData(runs = listOf(com.example.data.model.TextRun("2")))
                            )
                        )
                    )
                ),
                com.example.data.model.AudioBlock(
                    id = "aud-1",
                    attachmentId = "att-audio-1",
                    filename = "memo.m4a",
                    title = "Mémo vocal",
                    durationMs = 12_000L
                )
            )
        )
        val encoded = com.example.ui.components.BlockDocumentCodec.encode(doc)
        val decoded = com.example.ui.components.BlockDocumentCodec.decode(encoded)
        assertEquals(1, decoded.schemaVersion)
        assertEquals(4, decoded.blocks.size)
        assertEquals("sec-intro", decoded.headingBlocks().single().id)
        assertEquals(com.example.data.model.CalloutTone.WARNING, (decoded.blocks[1] as com.example.data.model.CalloutBlock).tone)
        assertEquals("memo.m4a", (decoded.blocks[3] as com.example.data.model.AudioBlock).filename)

        val md = com.example.ui.components.BlockDocumentCodec.toMarkdown(decoded)
        assertEquals(true, md.contains("> [!WARNING]"))
        assertEquals(true, md.contains("[🎵 Mémo vocal](.plume-assets/memo.m4a)"))

        val reparsed = com.example.ui.components.BlockDocumentCodec.fromMarkdown(md, existingDoc = decoded)
        assertEquals("sec-intro", reparsed.headingBlocks().single().id)
        assertEquals(com.example.data.model.CalloutTone.WARNING, reparsed.blocks.filterIsInstance<com.example.data.model.CalloutBlock>().single().tone)
    }

    @Test
    fun `editorViewModel targets block UUIDs, warns when missing, and loads external markdown in visual mode`() {
        kotlinx.coroutines.runBlocking {
            val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<PlumeApplication>()
            val doc = com.example.data.model.PlumeDocument(
                blocks = listOf(
                    com.example.data.model.HeadingBlock(
                        id = "block-intro",
                        level = 1,
                        runs = listOf(com.example.data.model.TextRun("Intro"))
                    ),
                    com.example.data.model.ParagraphBlock(
                        runs = listOf(com.example.data.model.TextRun("Texte"))
                    ),
                    com.example.data.model.HeadingBlock(
                        id = "block-step",
                        level = 2,
                        runs = listOf(com.example.data.model.TextRun("Étape clé"))
                    )
                )
            )
            val created = app.notesRepository.createNote(NoteType.MARKDOWN).copy(
                title = "Guide Section",
                content = com.example.ui.components.BlockDocumentCodec.toPlainText(doc),
                documentJson = com.example.ui.components.BlockDocumentCodec.encode(doc)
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
                initialVaulted = false,
                initialSectionSlug = "block-step"
            )
            var attempts = 0
            while (vm.uiState.value !is com.example.ui.viewmodel.EditorUiState.Ready && attempts < 80) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                kotlinx.coroutines.delay(25)
                attempts++
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            val ready = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals(false, ready.isPreviewMode)
            assertEquals(false, ready.isChecklistMode)
            assertEquals(false, ready.sectionNotFoundNotice)
            assertEquals("block-step", ready.targetBlockId)

            vm.jumpToSection("block-intro")
            val jumped = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals("block-intro", jumped.targetBlockId)
            assertEquals(true, jumped.targetBlockNonce >= ready.targetBlockNonce)

            vm.jumpToSection("block-inexistant", missingMsg = "Section introuvable dans cette note.")
            val missing = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals("Section introuvable dans cette note.", missing.statusMessage)

            val tempMd = java.io.File(app.cacheDir, "external_preview_test.md")
            tempMd.writeText("# Titre externe\n\nContenu Markdown", Charsets.UTF_8)
            vm.loadExternalFile(android.net.Uri.fromFile(tempMd).toString())
            attempts = 0
            while (
                ((vm.uiState.value as? com.example.ui.viewmodel.EditorUiState.Ready)?.externalFileName != "external_preview_test.md") &&
                attempts < 80
            ) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                kotlinx.coroutines.delay(25)
                attempts++
            }
            val extReady = vm.uiState.value as com.example.ui.viewmodel.EditorUiState.Ready
            assertEquals(NoteType.MARKDOWN, extReady.note.type)
            assertEquals(false, extReady.isPreviewMode)
            assertEquals(true, extReady.note.documentJson.isNotBlank())

            tempMd.delete()
            app.notesRepository.hardDeleteNote(created.id)
        }
    }
}





