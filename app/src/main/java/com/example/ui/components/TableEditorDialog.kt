package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalPlumeStrings

data class GfmTableBlock(
    val start: Int,
    val end: Int,
    val rows: List<List<String>>
)

object MarkdownTableHelper {
    private val sepCellRegex = Regex("""^:?-{3,}:?$""")

    private fun splitRow(line: String): List<String> {
        val trimmed = line.trim().removePrefix("|").removeSuffix("|")
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0
        while (i < trimmed.length) {
            val ch = trimmed[i]
            if (ch == '\\' && i + 1 < trimmed.length && trimmed[i + 1] == '|') {
                current.append('|')
                i += 2
            } else if (ch == '|') {
                cells.add(current.toString().trim())
                current.clear()
                i++
            } else {
                current.append(ch)
                i++
            }
        }
        cells.add(current.toString().trim())
        return cells
    }

    private fun isSeparatorLine(line: String): Boolean {
        val trimmed = line.trim()
        if (!trimmed.contains('|')) return false
        val cells = splitRow(trimmed)
        return cells.isNotEmpty() && cells.all { sepCellRegex.matches(it.replace(" ", "")) }
    }

    private fun isTableRowLine(line: String): Boolean {
        val trimmed = line.trim()
        if (!trimmed.contains('|')) return false
        return (trimmed.startsWith('|') && trimmed.endsWith('|') && trimmed.count { it == '|' } >= 2) ||
            trimmed.replace("|", "").isNotBlank()
    }

    fun parseTableAtOffset(content: String, offset: Int): GfmTableBlock? {
        if (content.isEmpty()) return null
        val lines = content.split("\n")
        val lineStarts = IntArray(lines.size)
        var acc = 0
        for (idx in lines.indices) {
            lineStarts[idx] = acc
            acc += lines[idx].length + 1
        }
        val safeOffset = offset.coerceIn(0, content.length)
        var caretLine = 0
        for (idx in lines.indices) {
            if (safeOffset >= lineStarts[idx]) caretLine = idx else break
        }
        if (!isTableRowLine(lines[caretLine]) && !isSeparatorLine(lines[caretLine])) return null

        var startLine = caretLine
        while (startLine > 0 && (isTableRowLine(lines[startLine - 1]) || isSeparatorLine(lines[startLine - 1]))) {
            startLine--
        }
        var endLine = caretLine
        while (endLine < lines.lastIndex && (isTableRowLine(lines[endLine + 1]) || isSeparatorLine(lines[endLine + 1]))) {
            endLine++
        }
        if (endLine - startLine < 1 || !isSeparatorLine(lines[startLine + 1])) return null

        val header = splitRow(lines[startLine])
        val width = header.size.coerceAtLeast(1)
        val rows = mutableListOf<List<String>>()
        rows.add(header.take(width))
        for (idx in (startLine + 2)..endLine) {
            val row = splitRow(lines[idx]).toMutableList()
            while (row.size < width) row.add("")
            rows.add(row.take(width))
        }
        val start = lineStarts[startLine]
        val end = lineStarts[endLine] + lines[endLine].length
        return GfmTableBlock(start = start, end = end, rows = rows)
    }

    fun parseAllTables(content: String): List<GfmTableBlock> {
        if (content.isEmpty()) return emptyList()
        val lines = content.split("\n")
        val lineStarts = IntArray(lines.size)
        var acc = 0
        for (idx in lines.indices) {
            lineStarts[idx] = acc
            acc += lines[idx].length + 1
        }
        val blocks = mutableListOf<GfmTableBlock>()
        var i = 0
        while (i < lines.lastIndex) {
            if (isTableRowLine(lines[i]) && isSeparatorLine(lines[i + 1])) {
                var endLine = i + 1
                while (endLine < lines.lastIndex &&
                    (isTableRowLine(lines[endLine + 1]) || isSeparatorLine(lines[endLine + 1]))
                ) {
                    endLine++
                }
                val header = splitRow(lines[i])
                val width = header.size.coerceAtLeast(1)
                val rows = mutableListOf<List<String>>()
                rows.add(header.take(width))
                for (r in (i + 2)..endLine) {
                    val row = splitRow(lines[r]).toMutableList()
                    while (row.size < width) row.add("")
                    rows.add(row.take(width))
                }
                blocks += GfmTableBlock(
                    start = lineStarts[i],
                    end = lineStarts[endLine] + lines[endLine].length,
                    rows = rows
                )
                i = endLine + 1
            } else {
                i++
            }
        }
        return blocks
    }

    private fun escapeCell(value: String): String =
        value.replace("\r\n", " ")
            .replace("\n", " ")
            .replace(Regex("""(?<!\\)\|"""), Regex.escapeReplacement("""\|"""))
            .trim()

    fun serialize(rows: List<List<String>>): String {
        if (rows.isEmpty()) return ""
        val colCount = rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
        fun pad(row: List<String>) = List(colCount) { idx -> escapeCell(row.getOrElse(idx) { "" }) }
        val header = pad(rows.first())
        val sep = List(colCount) { "---" }
        val body = rows.drop(1).map(::pad)
        return buildString {
            append("| ").append(header.joinToString(" | ")).append(" |\n")
            append("| ").append(sep.joinToString(" | ")).append(" |")
            body.forEach { row ->
                append("\n| ").append(row.joinToString(" | ")).append(" |")
            }
        }
    }
}

@Composable
fun InlineGfmTableCard(
    tableKey: String,
    rows: List<List<String>>,
    isDark: Boolean,
    readOnly: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    pendingFocusCell: Pair<Int, Int>? = null,
    focusTrigger: Int = 0,
    onCellFocusChanged: (rowIdx: Int, colIdx: Int, focused: Boolean) -> Unit = { _, _, _ -> },
    onRowsChanged: (List<List<String>>) -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isDark) Color(0xFF34373D) else Color(0xFFD5D2CB)
    val headerBg = if (isDark) Color(0xFF22252A) else Color(0xFFEFECE6)
    val bodyBg = Color.Transparent
    val colCount = rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("simple_inline_table_card")
    ) {
        val cellWidth = if (colCount <= 4) {
            maxOf(84.dp, minOf(128.dp, (maxWidth - 2.dp) / colCount))
        } else {
            108.dp
        }
        val scrollState = rememberScrollState()
        val gridModifier = if (colCount > 4) {
            Modifier.horizontalScroll(scrollState)
        } else {
            Modifier
        }

        Column(
            modifier = gridModifier
                .clip(RoundedCornerShape(2.dp))
                .border(1.dp, borderColor, RoundedCornerShape(2.dp))
        ) {
            rows.forEachIndexed { rIdx, row ->
                val isHeader = rIdx == 0
                Row(
                    modifier = Modifier
                        .background(if (isHeader) headerBg else bodyBg)
                        .height(IntrinsicSize.Min)
                ) {
                    for (cIdx in 0 until colCount) {
                        val cellText = row.getOrElse(cIdx) { "" }
                        val focusRequester = remember(tableKey, rIdx, cIdx) {
                            FocusRequester()
                        }
                        var localField by remember(tableKey, rIdx, cIdx) {
                            mutableStateOf(
                                TextFieldValue(
                                    cellText,
                                    TextRange(cellText.length)
                                )
                            )
                        }
                        LaunchedEffect(cellText) {
                            if (localField.text != cellText) {
                                localField = localField.copy(
                                    text = cellText,
                                    selection = TextRange(
                                        localField.selection.start.coerceIn(0, cellText.length),
                                        localField.selection.end.coerceIn(0, cellText.length)
                                    )
                                )
                            }
                        }
                        LaunchedEffect(focusTrigger, pendingFocusCell) {
                            if (focusTrigger > 0 && pendingFocusCell?.first == rIdx && pendingFocusCell.second == cIdx) {
                                runCatching { focusRequester.requestFocus() }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(cellWidth)
                                .fillMaxHeight()
                                .defaultMinSize(minHeight = 40.dp)
                                .border(0.5.dp, borderColor)
                                .padding(horizontal = 10.dp, vertical = 9.dp)
                        ) {
                            BasicTextField(
                                value = localField,
                                onValueChange = { next ->
                                    if (!readOnly) {
                                        val clean = next.text.replace("\r", "").replace("\n", " ")
                                        val adjusted = if (clean != next.text) {
                                            next.copy(
                                                text = clean,
                                                selection = TextRange(
                                                    next.selection.start.coerceIn(0, clean.length),
                                                    next.selection.end.coerceIn(0, clean.length)
                                                )
                                            )
                                        } else next
                                        val textChanged = adjusted.text != localField.text
                                        localField = adjusted
                                        if (textChanged) {
                                            val updated = rows.mapIndexed { ri, r ->
                                                if (ri == rIdx) {
                                                    List(colCount) { ci ->
                                                        if (ci == cIdx) adjusted.text else r.getOrElse(ci) { "" }
                                                    }
                                                } else r
                                            }
                                            onRowsChanged(updated)
                                        }
                                    }
                                },
                                readOnly = readOnly,
                                singleLine = false,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(accentColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .onFocusChanged { state ->
                                        onCellFocusChanged(rIdx, cIdx, state.isFocused)
                                    }
                                    .testTag("inline_table_cell_${rIdx}_$cIdx")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TableEditorDialog(
    initialRows: List<List<String>>,
    isEditingExisting: Boolean,
    isFrench: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (List<List<String>>) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val strings = LocalPlumeStrings.current
    var rows by remember(initialRows) {
        mutableStateOf(
            if (initialRows.size >= 2) initialRows.map { it.toList() }
            else listOf(listOf("Colonne 1", "Colonne 2"), listOf("", ""))
        )
    }
    val colCount = rows.firstOrNull()?.size ?: 2

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isEditingExisting) {
                    if (isFrench) "Modifier le tableau" else "Edit table"
                } else {
                    if (isFrench) "Tableau Markdown" else "Markdown table"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = false,
                        onClick = { rows = rows + listOf(List(colCount) { "" }) },
                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                        label = { Text(if (isFrench) "+ Ligne" else "+ Row") },
                        modifier = Modifier.testTag("table_add_row_btn")
                    )
                    FilterChip(
                        selected = false,
                        enabled = rows.size > 2,
                        onClick = { if (rows.size > 2) rows = rows.dropLast(1) },
                        leadingIcon = { Icon(Icons.Default.Remove, contentDescription = null) },
                        label = { Text(if (isFrench) "- Ligne" else "- Row") },
                        modifier = Modifier.testTag("table_remove_row_btn")
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            rows = rows.mapIndexed { ri, r ->
                                r + if (ri == 0) "Col ${r.size + 1}" else ""
                            }
                        },
                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                        label = { Text(if (isFrench) "+ Col" else "+ Col") },
                        modifier = Modifier.testTag("table_add_col_btn")
                    )
                    FilterChip(
                        selected = false,
                        enabled = colCount > 1,
                        onClick = { if (colCount > 1) rows = rows.map { it.dropLast(1) } },
                        leadingIcon = { Icon(Icons.Default.Remove, contentDescription = null) },
                        label = { Text(if (isFrench) "- Col" else "- Col") },
                        modifier = Modifier.testTag("table_remove_col_btn")
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                ) {
                    rows.forEachIndexed { ri, row ->
                        val isHeader = ri == 0
                        Row(
                            modifier = Modifier.background(
                                if (isHeader) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            row.forEachIndexed { ci, cell ->
                                BasicTextField(
                                    value = cell,
                                    onValueChange = { next ->
                                        rows = rows.mapIndexed { rIdx, r ->
                                            if (rIdx == ri) r.mapIndexed { cIdx, c -> if (cIdx == ci) next else c }
                                            else r
                                        }
                                    },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .width(130.dp)
                                        .border(
                                            width = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 10.dp)
                                        .testTag("table_cell_${ri}_$ci")
                                )
                            }
                        }
                        if (ri < rows.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isEditingExisting && onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("table_delete_btn")
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(strings.cancel)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(rows) },
                modifier = Modifier.testTag("table_confirm_btn")
            ) {
                Text(strings.applyAction)
            }
        }
    )
}
