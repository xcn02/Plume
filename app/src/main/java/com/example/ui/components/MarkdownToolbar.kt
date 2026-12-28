package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatClear
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import com.example.data.model.Note
import com.example.data.model.NoteType
import com.example.ui.theme.LocalPlumeStrings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ToolbarSubPanel {
    NONE,
    TEXT_SIZE,
    TEXT_COLOR,
    HIGHLIGHT_COLOR
}

@Composable
fun MarkdownToolbar(
    noteType: NoteType,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    activeSimpleStyle: RichTextStyleState = RichTextStyleState(),
    onToggleSimpleBold: () -> Unit = {},
    onToggleSimpleItalic: () -> Unit = {},
    onToggleSimpleUnderline: () -> Unit = {},
    onToggleSimpleStrike: () -> Unit = {},
    onToggleSimpleCode: () -> Unit = {},
    onSetSimpleTextColor: (String?) -> Unit = {},
    onSetSimpleHighlight: (String?) -> Unit = {},
    onSetSimpleFontScale: (Float?) -> Unit = {},
    onClearSimpleFormatting: () -> Unit = {},
    onSmartPaste: () -> Unit = {},
    onAddImage: (() -> Unit)? = null,
    onOpenLinkEditor: (() -> Unit)? = null,
    hasActiveLink: Boolean = false,
    onOpenTableEditor: (() -> Unit)? = null,
    isInTable: Boolean = false,
    canRemoveTableRow: Boolean = false,
    canRemoveTableCol: Boolean = false,
    onTableAddRow: (() -> Unit)? = null,
    onTableAddCol: (() -> Unit)? = null,
    onTableRemoveRow: (() -> Unit)? = null,
    onTableRemoveCol: (() -> Unit)? = null,
    onTableDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalPlumeStrings.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var openPanel by remember { mutableStateOf(ToolbarSubPanel.NONE) }
    val rowScrollState = rememberScrollState()
    var wasInTable by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(isInTable) {
        if (isInTable && !wasInTable) {
            rowScrollState.animateScrollTo(rowScrollState.maxValue)
        }
        wasInTable = isInTable
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 3.dp,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.96f)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AnimatedVisibility(visible = openPanel != ToolbarSubPanel.NONE) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    when (openPanel) {
                        ToolbarSubPanel.TEXT_SIZE -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.textSizeLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (noteType == NoteType.SIMPLE) {
                                    FilterChip(
                                        selected = activeSimpleStyle.fontScale == 0.85f,
                                        onClick = { onSetSimpleFontScale(0.85f); openPanel = ToolbarSubPanel.NONE },
                                        label = { Text(strings.sizeSmallLabel) }
                                    )
                                    FilterChip(
                                        selected = activeSimpleStyle.fontScale == null || activeSimpleStyle.fontScale == 1.0f,
                                        onClick = { onSetSimpleFontScale(null); openPanel = ToolbarSubPanel.NONE },
                                        label = { Text(strings.sizeNormalLabel) }
                                    )
                                    FilterChip(
                                        selected = activeSimpleStyle.fontScale == 1.25f,
                                        onClick = { onSetSimpleFontScale(1.25f); openPanel = ToolbarSubPanel.NONE },
                                        label = { Text(strings.sizeSubtitleLabel) }
                                    )
                                    FilterChip(
                                        selected = activeSimpleStyle.fontScale == 1.5f,
                                        onClick = { onSetSimpleFontScale(1.5f); openPanel = ToolbarSubPanel.NONE },
                                        label = { Text(strings.sizeTitleLabel) }
                                    )
                                } else {
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            onValueChange(wrapSelection(value, "<small>", "</small>", "texte"))
                                            openPanel = ToolbarSubPanel.NONE
                                        },
                                        label = { Text(strings.sizeSmallLabel) }
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            onValueChange(toggleHeadingPrefix(value, ""))
                                            openPanel = ToolbarSubPanel.NONE
                                        },
                                        label = { Text(strings.sizeNormalLabel) }
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            onValueChange(wrapSelection(value, "<big>", "</big>", "texte"))
                                            openPanel = ToolbarSubPanel.NONE
                                        },
                                        label = { Text(strings.sizeSubtitleLabel) }
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            onValueChange(toggleHeadingPrefix(value, "# "))
                                            openPanel = ToolbarSubPanel.NONE
                                        },
                                        label = { Text("H1") }
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            onValueChange(toggleHeadingPrefix(value, "## "))
                                            openPanel = ToolbarSubPanel.NONE
                                        },
                                        label = { Text("H2") }
                                    )
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            onValueChange(toggleHeadingPrefix(value, "### "))
                                            openPanel = ToolbarSubPanel.NONE
                                        },
                                        label = { Text("H3") }
                                    )
                                }
                            }
                        }

                        ToolbarSubPanel.TEXT_COLOR -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.textColorLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                RichPalette.textColors.forEach { preset ->
                                    val isSelected = noteType == NoteType.SIMPLE &&
                                        activeSimpleStyle.textColorHex == preset.hex
                                    val displayColor = if (preset.hex == null) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        RichTextCodec.parseHexColor(preset.hex, isDark) ?: preset.swatchColor
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(displayColor)
                                            .border(
                                                width = if (isSelected) 2.5.dp else 1.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                shape = CircleShape
                                            )
                                            .clickable {
                                                if (noteType == NoteType.SIMPLE) {
                                                    onSetSimpleTextColor(preset.hex)
                                                } else if (preset.hex != null) {
                                                    onValueChange(
                                                        wrapSelection(
                                                            value,
                                                            "<span style=\"color:${preset.hex}\">",
                                                            "</span>",
                                                            "texte"
                                                        )
                                                    )
                                                }
                                                openPanel = ToolbarSubPanel.NONE
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (preset.hex == null) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = preset.labelFr,
                                                tint = MaterialTheme.colorScheme.surface,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ToolbarSubPanel.HIGHLIGHT_COLOR -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.highlightColorLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                RichPalette.highlightColors.forEach { preset ->
                                    val isSelected = noteType == NoteType.SIMPLE &&
                                        activeSimpleStyle.highlightHex == preset.hex
                                    val displayBg = if (preset.hex == null) {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    } else {
                                        preset.swatchColor
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(displayBg)
                                            .border(
                                                width = if (isSelected) 2.5.dp else 1.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                shape = CircleShape
                                            )
                                            .clickable {
                                                if (noteType == NoteType.SIMPLE) {
                                                    onSetSimpleHighlight(preset.hex)
                                                } else if (preset.hex == null) {
                                                    onValueChange(wrapSelection(value, "==", "==", "important"))
                                                } else {
                                                    onValueChange(
                                                        wrapSelection(
                                                            value,
                                                            "<mark style=\"background-color:${preset.hex}\">",
                                                            "</mark>",
                                                            "important"
                                                        )
                                                    )
                                                }
                                                openPanel = ToolbarSubPanel.NONE
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (preset.hex == null) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = preset.labelFr,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ToolbarSubPanel.NONE -> Unit
                    }
                }
            }

            Row(
                modifier = Modifier
                    .horizontalScroll(rowScrollState)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ToolbarIconButton(
                    icon = Icons.AutoMirrored.Filled.Undo,
                    description = strings.undoAction,
                    tag = "editor_btn_undo",
                    enabled = canUndo,
                    onClick = onUndo
                )
                ToolbarIconButton(
                    icon = Icons.AutoMirrored.Filled.Redo,
                    description = strings.redoAction,
                    tag = "editor_btn_redo",
                    enabled = canRedo,
                    onClick = onRedo
                )
                ToolbarIconButton(
                    icon = Icons.Default.ContentPaste,
                    description = strings.smartPasteActionLabel,
                    tag = "editor_btn_smart_paste",
                    onClick = onSmartPaste
                )
                if (onAddImage != null) {
                    ToolbarIconButton(
                        icon = Icons.Default.AddPhotoAlternate,
                        description = strings.addImageAction,
                        tag = "editor_btn_add_image",
                        onClick = onAddImage
                    )
                }
                if (noteType == NoteType.SIMPLE) {
                    ToolbarIconButton(Icons.Default.CheckBox, "Case à cocher", "simple_btn_checkbox") {
                        onValueChange(insertLinePrefix(value, "☐ "))
                    }
                    ToolbarIconButton(
                        icon = Icons.Default.FormatBold,
                        description = "Gras",
                        tag = "simple_btn_bold",
                        selected = activeSimpleStyle.bold,
                        onClick = onToggleSimpleBold
                    )
                    ToolbarIconButton(
                        icon = Icons.Default.FormatItalic,
                        description = "Italique",
                        tag = "simple_btn_italic",
                        selected = activeSimpleStyle.italic,
                        onClick = onToggleSimpleItalic
                    )
                    ToolbarIconButton(
                        icon = Icons.Default.FormatUnderlined,
                        description = "Souligné",
                        tag = "simple_btn_underline",
                        selected = activeSimpleStyle.underline,
                        onClick = onToggleSimpleUnderline
                    )
                    ToolbarIconButton(
                        icon = Icons.Default.FormatStrikethrough,
                        description = "Barré",
                        tag = "simple_btn_strike",
                        selected = activeSimpleStyle.strikethrough,
                        onClick = onToggleSimpleStrike
                    )
                    ToolbarIconButton(
                        icon = Icons.Default.FormatSize,
                        description = strings.textSizeLabel,
                        tag = "simple_btn_size",
                        selected = openPanel == ToolbarSubPanel.TEXT_SIZE ||
                            (activeSimpleStyle.fontScale != null && activeSimpleStyle.fontScale != 1.0f),
                        onClick = {
                            openPanel = if (openPanel == ToolbarSubPanel.TEXT_SIZE) ToolbarSubPanel.NONE else ToolbarSubPanel.TEXT_SIZE
                        }
                    )
                    ToolbarColorButton(
                        accentHex = activeSimpleStyle.textColorHex,
                        isDark = isDark,
                        description = strings.textColorLabel,
                        tag = "simple_btn_textcolor",
                        selected = openPanel == ToolbarSubPanel.TEXT_COLOR,
                        onClick = {
                            openPanel = if (openPanel == ToolbarSubPanel.TEXT_COLOR) ToolbarSubPanel.NONE else ToolbarSubPanel.TEXT_COLOR
                        }
                    )
                    ToolbarIconButton(
                        icon = Icons.Default.Highlight,
                        description = strings.highlightColorLabel,
                        tag = "simple_btn_highlight",
                        selected = openPanel == ToolbarSubPanel.HIGHLIGHT_COLOR || activeSimpleStyle.highlightHex != null,
                        onClick = {
                            openPanel = if (openPanel == ToolbarSubPanel.HIGHLIGHT_COLOR) ToolbarSubPanel.NONE else ToolbarSubPanel.HIGHLIGHT_COLOR
                        }
                    )
                    ToolbarIconButton(
                        icon = Icons.Default.FormatClear,
                        description = strings.clearFormattingLabel,
                        tag = "simple_btn_clear",
                        onClick = onClearSimpleFormatting
                    )
                    ToolbarIconButton(Icons.AutoMirrored.Filled.FormatListBulleted, "Liste", "simple_btn_list") {
                        onValueChange(insertLinePrefix(value, "• "))
                    }
                    ToolbarIconButton(Icons.Default.FormatListNumbered, "Liste numérotée", "simple_btn_numlist") {
                        onValueChange(insertLinePrefix(value, "1. "))
                    }
                    ToolbarIconButton(Icons.AutoMirrored.Filled.FormatIndentIncrease, "Indenter", "simple_btn_indent") {
                        onValueChange(insertLinePrefix(value, "    "))
                    }
                    ToolbarIconButton(Icons.AutoMirrored.Filled.FormatIndentDecrease, "Désindenter", "simple_btn_outdent") {
                        onValueChange(removeLineIndent(value))
                    }
                    ToolbarIconButton(Icons.Default.FormatQuote, "Citation", "simple_btn_quote") {
                        onValueChange(insertLinePrefix(value, "> "))
                    }
                    ToolbarIconButton(
                        icon = Icons.Default.Code,
                        description = "Code en ligne",
                        tag = "simple_btn_code",
                        selected = activeSimpleStyle.code,
                        onClick = onToggleSimpleCode
                    )
                    ToolbarIconButton(Icons.Default.DataObject, "Bloc de code", "simple_btn_codeblock") {
                        onValueChange(insertSnippet(value, "\n```\n\n```\n", cursorOffsetFromEnd = 5))
                    }
                    ToolbarIconButton(
                        icon = Icons.Default.TableChart,
                        description = if (isInTable) "Tableau actif" else "Insérer un tableau",
                        tag = "simple_btn_table",
                        selected = isInTable,
                        onClick = {
                            if (onOpenTableEditor != null) {
                                onOpenTableEditor()
                            } else {
                                onValueChange(
                                    insertSnippet(
                                        value,
                                        "\n|  |  |  |\n| --- | --- | --- |\n|  |  |  |\n|  |  |  |\n"
                                    )
                                )
                            }
                        }
                    )
                    if (isInTable) {
                        ContextualTableButtons(
                            canRemoveRow = canRemoveTableRow,
                            canRemoveCol = canRemoveTableCol,
                            onAddRow = onTableAddRow,
                            onAddCol = onTableAddCol,
                            onRemoveRow = onTableRemoveRow,
                            onRemoveCol = onTableRemoveCol,
                            onDeleteTable = onTableDelete
                        )
                    }
                    ToolbarIconButton(Icons.Default.HorizontalRule, "Séparateur", "simple_btn_divider") {
                        onValueChange(insertSnippet(value, "\n──────────\n"))
                    }
                    ToolbarIconButton(Icons.Default.AccessTime, "Date/Heure", "simple_btn_time") {
                        val stamp = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
                        onValueChange(insertSnippet(value, stamp))
                    }
                    if (onOpenLinkEditor != null) {
                        ToolbarIconButton(
                            icon = Icons.Default.Link,
                            description = if (hasActiveLink) strings.editLinkAction else strings.insertLinkAction,
                            tag = "simple_btn_link",
                            selected = hasActiveLink,
                            onClick = onOpenLinkEditor
                        )
                    }
                } else {
                    ToolbarIconButton(Icons.Default.CheckBox, "Case à cocher", "md_btn_checkbox") {
                        onValueChange(insertLinePrefix(value, "- [ ] "))
                    }
                    ToolbarIconButton(Icons.Default.FormatBold, "Gras", "md_btn_bold") {
                        onValueChange(wrapSelection(value, "**", "**", "texte"))
                    }
                    ToolbarIconButton(Icons.Default.FormatItalic, "Italique", "md_btn_italic") {
                        onValueChange(wrapSelection(value, "*", "*", "texte"))
                    }
                    ToolbarIconButton(Icons.Default.FormatUnderlined, "Souligné", "md_btn_underline") {
                        onValueChange(wrapSelection(value, "<u>", "</u>", "texte"))
                    }
                    ToolbarIconButton(
                        icon = Icons.Default.FormatSize,
                        description = strings.textSizeLabel,
                        tag = "md_btn_size",
                        selected = openPanel == ToolbarSubPanel.TEXT_SIZE,
                        onClick = {
                            openPanel = if (openPanel == ToolbarSubPanel.TEXT_SIZE) ToolbarSubPanel.NONE else ToolbarSubPanel.TEXT_SIZE
                        }
                    )
                    ToolbarColorButton(
                        accentHex = null,
                        isDark = isDark,
                        description = strings.textColorLabel,
                        tag = "md_btn_textcolor",
                        selected = openPanel == ToolbarSubPanel.TEXT_COLOR,
                        onClick = {
                            openPanel = if (openPanel == ToolbarSubPanel.TEXT_COLOR) ToolbarSubPanel.NONE else ToolbarSubPanel.TEXT_COLOR
                        }
                    )
                    ToolbarIconButton(
                        icon = Icons.Default.Highlight,
                        description = strings.highlightColorLabel,
                        tag = "md_btn_highlight",
                        selected = openPanel == ToolbarSubPanel.HIGHLIGHT_COLOR,
                        onClick = {
                            openPanel = if (openPanel == ToolbarSubPanel.HIGHLIGHT_COLOR) ToolbarSubPanel.NONE else ToolbarSubPanel.HIGHLIGHT_COLOR
                        }
                    )
                    ToolbarTextButton("H1", "md_btn_h1") {
                        onValueChange(toggleHeadingPrefix(value, "# "))
                    }
                    ToolbarTextButton("H2", "md_btn_h2") {
                        onValueChange(toggleHeadingPrefix(value, "## "))
                    }
                    ToolbarTextButton("H3", "md_btn_h3") {
                        onValueChange(toggleHeadingPrefix(value, "### "))
                    }
                    ToolbarIconButton(Icons.Default.FormatStrikethrough, "Barré", "md_btn_strike") {
                        onValueChange(wrapSelection(value, "~~", "~~", "texte"))
                    }
                    ToolbarIconButton(Icons.AutoMirrored.Filled.FormatListBulleted, "Liste", "md_btn_list") {
                        onValueChange(insertLinePrefix(value, "- "))
                    }
                    ToolbarIconButton(Icons.Default.FormatListNumbered, "Liste numérotée", "md_btn_numlist") {
                        onValueChange(insertLinePrefix(value, "1. "))
                    }
                    ToolbarIconButton(Icons.AutoMirrored.Filled.FormatIndentIncrease, "Indenter", "md_btn_indent") {
                        onValueChange(insertLinePrefix(value, "    "))
                    }
                    ToolbarIconButton(Icons.AutoMirrored.Filled.FormatIndentDecrease, "Désindenter", "md_btn_outdent") {
                        onValueChange(removeLineIndent(value))
                    }
                    ToolbarIconButton(Icons.Default.FormatQuote, "Citation", "md_btn_quote") {
                        onValueChange(insertLinePrefix(value, "> "))
                    }
                    ToolbarIconButton(Icons.Default.Code, "Code en ligne", "md_btn_code") {
                        onValueChange(wrapSelection(value, "`", "`", "code"))
                    }
                    ToolbarIconButton(Icons.Default.DataObject, "Bloc de code", "md_btn_codeblock") {
                        onValueChange(insertSnippet(value, "\n```\n\n```\n", cursorOffsetFromEnd = 5))
                    }
                    ToolbarIconButton(
                        icon = Icons.Default.TableChart,
                        description = if (isInTable) "Tableau actif" else "Insérer un tableau",
                        tag = "md_btn_table",
                        selected = isInTable,
                        onClick = {
                            if (onOpenTableEditor != null) {
                                onOpenTableEditor()
                            } else {
                                onValueChange(
                                    insertSnippet(
                                        value,
                                        "\n|  |  |  |\n| --- | --- | --- |\n|  |  |  |\n|  |  |  |\n"
                                    )
                                )
                            }
                        }
                    )
                    if (isInTable) {
                        ContextualTableButtons(
                            canRemoveRow = canRemoveTableRow,
                            canRemoveCol = canRemoveTableCol,
                            onAddRow = onTableAddRow,
                            onAddCol = onTableAddCol,
                            onRemoveRow = onTableRemoveRow,
                            onRemoveCol = onTableRemoveCol,
                            onDeleteTable = onTableDelete
                        )
                    }
                    ToolbarIconButton(Icons.Default.HorizontalRule, "Séparateur", "md_btn_divider") {
                        onValueChange(insertSnippet(value, "\n---\n"))
                    }
                    ToolbarIconButton(Icons.Default.AccessTime, "Date/Heure", "md_btn_time") {
                        val stamp = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
                        onValueChange(insertSnippet(value, stamp))
                    }
                    ToolbarIconButton(
                        icon = Icons.Default.Link,
                        description = if (hasActiveLink) strings.editLinkAction else strings.insertLinkAction,
                        tag = "md_btn_link",
                        selected = hasActiveLink,
                        onClick = {
                            if (onOpenLinkEditor != null) {
                                onOpenLinkEditor()
                            } else {
                                onValueChange(wrapSelection(value, "[", "](https://)", "lien"))
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolbarTextButton(
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ToolbarIconButton(
    icon: ImageVector,
    description: String,
    tag: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        colors = if (selected) {
            IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        } else {
            IconButtonDefaults.filledTonalIconButtonColors()
        },
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Icon(imageVector = icon, contentDescription = description)
    }
}

@Composable
private fun ContextualTableButtons(
    canRemoveRow: Boolean,
    canRemoveCol: Boolean,
    onAddRow: (() -> Unit)?,
    onAddCol: (() -> Unit)?,
    onRemoveRow: (() -> Unit)?,
    onRemoveCol: (() -> Unit)?,
    onDeleteTable: (() -> Unit)?
) {
    if (onAddRow != null) {
        ToolbarIconButton(
            icon = TableAddRowIcon,
            description = "Ajouter une ligne",
            tag = "toolbar_table_add_row",
            onClick = onAddRow
        )
    }
    if (onAddCol != null) {
        ToolbarIconButton(
            icon = TableAddColIcon,
            description = "Ajouter une colonne",
            tag = "toolbar_table_add_col",
            onClick = onAddCol
        )
    }
    if (onRemoveRow != null) {
        ToolbarIconButton(
            icon = TableRemoveRowIcon,
            description = "Supprimer la ligne",
            tag = "toolbar_table_remove_row",
            enabled = canRemoveRow,
            onClick = onRemoveRow
        )
    }
    if (onRemoveCol != null) {
        ToolbarIconButton(
            icon = TableRemoveColIcon,
            description = "Supprimer la colonne",
            tag = "toolbar_table_remove_col",
            enabled = canRemoveCol,
            onClick = onRemoveCol
        )
    }
    if (onDeleteTable != null) {
        FilledTonalIconButton(
            onClick = onDeleteTable,
            shape = RoundedCornerShape(10.dp),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                contentColor = MaterialTheme.colorScheme.error
            ),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("toolbar_table_delete")
        ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "Supprimer le tableau"
            )
        }
    }
}

private val TableAddRowIcon: ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = "TableAddRow",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Horizontal row box + bottom plus sign
        val stroke = androidx.compose.ui.graphics.SolidColor(Color.Black)
        addPath(
            pathData = androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                "M4,4 H20 V12 H4 Z M4,8 H20 M9.3,4 V12 M14.7,4 V12 M12,15 V21 M9,18 H15"
            ).toNodes(),
            stroke = stroke,
            strokeLineWidth = 1.8f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
        )
    }.build()
}

private val TableAddColIcon: ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = "TableAddCol",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        val stroke = androidx.compose.ui.graphics.SolidColor(Color.Black)
        addPath(
            pathData = androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                "M4,4 H12 V20 H4 Z M8,4 V20 M4,9.3 H12 M4,14.7 H12 M15,12 H21 M18,9 V15"
            ).toNodes(),
            stroke = stroke,
            strokeLineWidth = 1.8f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
        )
    }.build()
}

private val TableRemoveRowIcon: ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = "TableRemoveRow",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        val stroke = androidx.compose.ui.graphics.SolidColor(Color.Black)
        addPath(
            pathData = androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                "M4,6 H20 V11 H4 Z M9.3,6 V11 M14.7,6 V11 M9.5,15.5 L14.5,20.5 M14.5,15.5 L9.5,20.5"
            ).toNodes(),
            stroke = stroke,
            strokeLineWidth = 1.8f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
        )
    }.build()
}

private val TableRemoveColIcon: ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = "TableRemoveCol",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        val stroke = androidx.compose.ui.graphics.SolidColor(Color.Black)
        addPath(
            pathData = androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                "M6,4 H11 V20 H6 Z M6,9.3 H11 M6,14.7 H11 M15.5,9.5 L20.5,14.5 M20.5,9.5 L15.5,14.5"
            ).toNodes(),
            stroke = stroke,
            strokeLineWidth = 1.8f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
        )
    }.build()
}

@Composable
private fun ToolbarColorButton(
    accentHex: String?,
    isDark: Boolean,
    description: String,
    tag: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val barColor = RichTextCodec.parseHexColor(accentHex, isDark) ?: MaterialTheme.colorScheme.primary
    FilledTonalIconButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        colors = if (selected) {
            IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        } else {
            IconButtonDefaults.filledTonalIconButtonColors()
        },
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Default.FormatColorText,
                contentDescription = description,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(1.dp))
            Box(
                modifier = Modifier
                    .width(18.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor)
            )
        }
    }
}

private fun toggleHeadingPrefix(value: TextFieldValue, prefix: String): TextFieldValue {
    val text = value.text
    val cursor = value.selection.start.coerceIn(0, text.length)
    val lineStart = text.lastIndexOf('\n', cursor - 1).let { if (it < 0) 0 else it + 1 }
    val lineEnd = text.indexOf('\n', cursor).let { if (it < 0) text.length else it }
    val currentLine = text.substring(lineStart, lineEnd)
    val stripped = currentLine.replace(Regex("^#{1,6}\\s*"), "")
    val replacement = if (prefix.isEmpty()) stripped else if (currentLine.startsWith(prefix)) stripped else prefix + stripped
    val newText = text.substring(0, lineStart) + replacement + text.substring(lineEnd)
    val newCursor = (lineStart + replacement.length).coerceIn(0, newText.length)
    return TextFieldValue(text = newText, selection = TextRange(newCursor))
}

private fun wrapSelection(
    value: TextFieldValue,
    prefix: String,
    suffix: String,
    placeholder: String
): TextFieldValue {
    val text = value.text
    val start = value.selection.min
    val end = value.selection.max
    val selected = text.substring(start, end).ifEmpty { placeholder }
    val newText = text.substring(0, start) + prefix + selected + suffix + text.substring(end)
    val cursorStart = start + prefix.length
    val cursorEnd = cursorStart + selected.length
    return TextFieldValue(text = newText, selection = TextRange(cursorStart, cursorEnd))
}

private fun insertLinePrefix(value: TextFieldValue, prefix: String): TextFieldValue {
    val text = value.text
    val cursor = value.selection.start.coerceIn(0, text.length)
    val lineStart = text.lastIndexOf('\n', cursor - 1).let { if (it < 0) 0 else it + 1 }
    val newText = text.substring(0, lineStart) + prefix + text.substring(lineStart)
    val newCursor = cursor + prefix.length
    return TextFieldValue(text = newText, selection = TextRange(newCursor))
}

private fun removeLineIndent(value: TextFieldValue): TextFieldValue {
    val text = value.text
    val cursor = value.selection.start.coerceIn(0, text.length)
    val lineStart = text.lastIndexOf('\n', cursor - 1).let { if (it < 0) 0 else it + 1 }
    var removed = 0
    while (removed < 4 && lineStart + removed < text.length && text[lineStart + removed] == ' ') {
        removed++
    }
    if (removed == 0) return value
    val newText = text.substring(0, lineStart) + text.substring(lineStart + removed)
    val newCursor = (cursor - removed).coerceAtLeast(lineStart)
    return TextFieldValue(text = newText, selection = TextRange(newCursor))
}

private fun insertSnippet(
    value: TextFieldValue,
    snippet: String,
    cursorOffsetFromEnd: Int = 0
): TextFieldValue {
    val text = value.text
    val start = value.selection.min
    val end = value.selection.max
    val newText = text.substring(0, start) + snippet + text.substring(end)
    val newCursor = (start + snippet.length - cursorOffsetFromEnd).coerceIn(0, newText.length)
    return TextFieldValue(text = newText, selection = TextRange(newCursor))
}

@Composable
fun DetectedLinkBar(
    link: DetectedLink?,
    onOpenUrl: (String) -> Unit,
    onCopyUrl: (String) -> Unit,
    onEditLink: ((DetectedLink) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalPlumeStrings.current
    AnimatedVisibility(visible = link != null, modifier = modifier) {
        if (link != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("editor_detected_link_bar"),
                shape = RoundedCornerShape(14.dp),
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenUrl(link.url) }
                        .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Link,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        if (link.label.isNotBlank() && link.label != link.url) {
                            Text(
                                text = link.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = link.url,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (onEditLink != null) {
                        IconButton(
                            onClick = { onEditLink(link) },
                            modifier = Modifier.testTag("editor_detected_link_edit")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = strings.editLinkAction,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    IconButton(
                        onClick = { onCopyUrl(link.url) },
                        modifier = Modifier.testTag("editor_detected_link_copy")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = strings.copyLinkAction,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    FilledTonalButton(
                        onClick = { onOpenUrl(link.url) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("editor_detected_link_open")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.openLinkAction,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InsertEditLinkDialog(
    initialLabel: String,
    initialUrl: String,
    isEditingExisting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (label: String, url: String) -> Unit,
    onRemove: (() -> Unit)? = null,
    linkableNotes: List<Note> = emptyList(),
    currentNoteId: String? = null,
    isFrench: Boolean = true
) {
    val strings = LocalPlumeStrings.current
    var label by remember(initialLabel) { mutableStateOf(initialLabel) }
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }
    var pickInternalTab by remember { mutableStateOf(false) }
    var pickerQuery by remember { mutableStateOf("") }
    val validUrl = remember(url) { LinkDetectorHelper.normalizeUserLinkInput(url) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isEditingExisting) strings.editLinkAction else strings.insertLinkAction)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (linkableNotes.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !pickInternalTab,
                            onClick = { pickInternalTab = false },
                            label = { Text("Web / URL") },
                            modifier = Modifier.testTag("link_tab_web")
                        )
                        FilterChip(
                            selected = pickInternalTab,
                            onClick = { pickInternalTab = true },
                            label = { Text(if (isFrench) "Note / Section" else "Note / Section") },
                            modifier = Modifier.testTag("link_tab_note")
                        )
                    }
                }
                if (!pickInternalTab) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text(strings.linkLabelHint) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_dialog_label_input")
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text(strings.linkUrlHint) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_dialog_url_input")
                    )
                } else {
                    OutlinedTextField(
                        value = pickerQuery,
                        onValueChange = { pickerQuery = it },
                        label = { Text(strings.searchHint) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_dialog_note_search")
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val q = pickerQuery.trim()
                        val filtered = linkableNotes.filter { n ->
                            q.isEmpty() || n.title.contains(q, ignoreCase = true) || n.content.contains(q, ignoreCase = true)
                        }.take(25)
                        filtered.forEach { candidate ->
                            val titleLabel = candidate.title.ifBlank { if (isFrench) "Sans titre" else "Untitled" }
                            val headings = remember(candidate.content) { InternalLinkHelper.extractHeadings(candidate.content) }
                            Surface(
                                onClick = {
                                    label = titleLabel
                                    url = InternalLinkHelper.buildLink(candidate.id)
                                    pickInternalTab = false
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (candidate.id == currentNoteId) {
                                        "$titleLabel (${if (isFrench) "cette note" else "this note"})"
                                    } else titleLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                            headings.forEach { heading ->
                                Surface(
                                    onClick = {
                                        label = "$titleLabel § ${heading.text}"
                                        url = InternalLinkHelper.buildLink(candidate.id, heading.slug)
                                        pickInternalTab = false
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.Transparent,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp)
                                ) {
                                    Text(
                                        text = "${"#".repeat(heading.level.coerceAtMost(3))} ${heading.text}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isEditingExisting && onRemove != null) {
                    TextButton(
                        onClick = onRemove,
                        modifier = Modifier.testTag("link_dialog_remove_btn")
                    ) {
                        Text(strings.removeLinkAction, color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("link_dialog_cancel_btn")
                ) {
                    Text(strings.cancel)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (validUrl != null) onConfirm(label, validUrl) },
                enabled = !pickInternalTab && validUrl != null,
                modifier = Modifier.testTag("link_dialog_confirm_btn")
            ) {
                Text(strings.applyAction)
            }
        }
    )
}

