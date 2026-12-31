package com.example.features.drawing

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.AppLanguage
import com.example.ui.theme.LocalPlumeStrings
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val DrawingColorPalette = listOf(
    0xFF1E1D1BL, // Ink Black
    0xFF535E68L, // Slate
    0xFFC14E22L, // Terracotta
    0xFFD32F2FL, // Crimson Red
    0xFFF4B942L, // Amber Sun
    0xFF3E6B4FL, // Sage Green
    0xFF2B6CB0L, // Ocean Blue
    0xFF6B5394L  // Lavender
)

private val DrawingStrokePresets = listOf(
    0.0038f,
    0.0075f,
    0.014f
)

private enum class EditorDrawingTool {
    PEN, PENCIL, HIGHLIGHTER, ERASER, SELECT;

    fun toDrawingTool(): DrawingTool = when (this) {
        PEN -> DrawingTool.PEN
        PENCIL -> DrawingTool.PENCIL
        HIGHLIGHTER -> DrawingTool.HIGHLIGHTER
        ERASER -> DrawingTool.ERASER
        SELECT -> DrawingTool.PEN
    }
}

private enum class DrawingGridMode {
    NONE, LINES, GRID
}

private enum class DrawingEraserMode {
    STROKE, PARTIAL
}

private data class NormRect(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float
) {
    fun contains(p: DrawingPoint): Boolean = p.x in minX..maxX && p.y in minY..maxY
}

private fun distToSegmentSq(p: DrawingPoint, a: DrawingPoint, b: DrawingPoint): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val lenSq = dx * dx + dy * dy
    if (lenSq <= 1e-8f) return (p.x - a.x) * (p.x - a.x) + (p.y - a.y) * (p.y - a.y)
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
    val px = a.x + t * dx
    val py = a.y + t * dy
    return (p.x - px) * (p.x - px) + (p.y - py) * (p.y - py)
}

private fun hitTestStroke(stroke: DrawingStroke, point: DrawingPoint, radius: Float = 0.025f): Boolean {
    if (stroke.points.isEmpty()) return false
    val pad = if (stroke.tool == DrawingTool.HIGHLIGHTER) stroke.strokeWidth * 1.4f else stroke.strokeWidth * 0.7f
    val thr = max(radius, pad + 0.01f)
    val thrSq = thr * thr
    if (stroke.points.size == 1) {
        val p = stroke.points.first()
        return (point.x - p.x) * (point.x - p.x) + (point.y - p.y) * (point.y - p.y) <= thrSq
    }
    for (i in 1 until stroke.points.size) {
        if (distToSegmentSq(point, stroke.points[i - 1], stroke.points[i]) <= thrSq) return true
    }
    return false
}

private fun strokeBounds(stroke: DrawingStroke): NormRect? {
    if (stroke.points.isEmpty()) return null
    var minX = stroke.points.first().x
    var maxX = minX
    var minY = stroke.points.first().y
    var maxY = minY
    for (i in 1 until stroke.points.size) {
        val p = stroke.points[i]
        if (p.x < minX) minX = p.x
        if (p.x > maxX) maxX = p.x
        if (p.y < minY) minY = p.y
        if (p.y > maxY) maxY = p.y
    }
    val pad = max(0.008f, if (stroke.tool == DrawingTool.HIGHLIGHTER) stroke.strokeWidth * 1.3f else stroke.strokeWidth * 0.55f)
    return NormRect(
        (minX - pad).coerceIn(0f, 1f),
        (minY - pad).coerceIn(0f, 1f),
        (maxX + pad).coerceIn(0f, 1f),
        (maxY + pad).coerceIn(0f, 1f)
    )
}

private fun selectionBounds(strokes: List<DrawingStroke>, selectedIds: Set<String>): NormRect? {
    var acc: NormRect? = null
    for (stroke in strokes) {
        if (stroke.id !in selectedIds) continue
        val b = strokeBounds(stroke) ?: continue
        acc = if (acc == null) b else NormRect(
            min(acc.minX, b.minX),
            min(acc.minY, b.minY),
            max(acc.maxX, b.maxX),
            max(acc.maxY, b.maxY)
        )
    }
    return acc
}

private fun strokeIntersectsRect(stroke: DrawingStroke, rect: NormRect): Boolean {
    val left = min(rect.minX, rect.maxX)
    val right = max(rect.minX, rect.maxX)
    val top = min(rect.minY, rect.maxY)
    val bottom = max(rect.minY, rect.maxY)
    val b = strokeBounds(stroke) ?: return false
    if (b.maxX < left || b.minX > right || b.maxY < top || b.minY > bottom) return false
    if (stroke.points.any { it.x in left..right && it.y in top..bottom }) return true
    for (i in 1 until stroke.points.size) {
        val a = stroke.points[i - 1]
        val c = stroke.points[i]
        val mx = (a.x + c.x) * 0.5f
        val my = (a.y + c.y) * 0.5f
        if (mx in left..right && my in top..bottom) return true
    }
    return false
}

@Composable
fun DrawingEditorDialog(
    initialDocument: DrawingDocument?,
    onSave: (DrawingDocument, ByteArray) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    val isFrench = strings.backLabel == "Retour"
    val baseDoc = remember(initialDocument) { initialDocument ?: DrawingDocument() }
    val strokes = remember(initialDocument) {
        mutableStateListOf<DrawingStroke>().apply { addAll(baseDoc.strokes) }
    }
    val undoStack = remember(initialDocument) { mutableStateListOf<List<DrawingStroke>>() }
    val redoStack = remember(initialDocument) { mutableStateListOf<List<DrawingStroke>>() }

    var activePoints by remember { mutableStateOf<List<DrawingPoint>>(emptyList()) }
    var activeTool by remember { mutableStateOf(EditorDrawingTool.PEN) }
    var eraserMode by remember { mutableStateOf(DrawingEraserMode.STROKE) }
    var activeColorArgb by remember { mutableStateOf(DrawingColorPalette.first()) }
    var activeStrokeWidth by remember { mutableFloatStateOf(DrawingStrokePresets[1]) }
    var gridMode by remember { mutableStateOf(DrawingGridMode.NONE) }
    var showGridMenu by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var showClearConfirm by remember { mutableStateOf(false) }

    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var marqueeRect by remember { mutableStateOf<NormRect?>(null) }
    var movingSelection by remember { mutableStateOf(false) }
    var moveOrigin by remember { mutableStateOf<DrawingPoint?>(null) }
    var moveSnapshot by remember { mutableStateOf<List<DrawingStroke>?>(null) }
    var unsplitSnapshot by remember { mutableStateOf<List<DrawingStroke>?>(null) }
    var selectionDirty by remember { mutableStateOf(false) }
    var clipboardStrokes by remember { mutableStateOf<List<DrawingStroke>>(emptyList()) }
    var eraseSnapshot by remember { mutableStateOf<List<DrawingStroke>?>(null) }
    var eraseChanged by remember { mutableStateOf(false) }

    fun pushUndo(snapshot: List<DrawingStroke>) {
        if (undoStack.size >= 50) undoStack.removeAt(0)
        undoStack.add(snapshot)
        redoStack.clear()
    }

    fun clearSelection(restoreIfUntouched: Boolean = true) {
        val snap = unsplitSnapshot
        if (restoreIfUntouched && snap != null && !selectionDirty) {
            strokes.clear()
            strokes.addAll(snap)
        }
        selectedIds = emptySet()
        unsplitSnapshot = null
        selectionDirty = false
    }

    val selBounds = remember(strokes.toList(), selectedIds) {
        if (selectedIds.isNotEmpty()) selectionBounds(strokes.toList(), selectedIds) else null
    }

    val noGridLabel = if (isFrench) "Sans grille" else "None"
    val linesLabel = if (isFrench) "Lignes" else "Lined"
    val gridLabel = if (isFrench) "Carreaux" else "Squared"
    val selectLabel = if (isFrench) "Sélection" else "Select"
    val wholeStrokeLabel = if (isFrench) "Trait entier" else "Whole stroke"
    val partialEraseLabel = if (isFrench) "Zone" else "Partial"
    val deleteLabel = if (isFrench) "Supprimer" else "Delete"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF161618)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("draw_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.backLabel,
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            if (undoStack.isNotEmpty()) {
                                val prev = undoStack.removeAt(undoStack.lastIndex)
                                redoStack.add(strokes.toList())
                                strokes.clear()
                                strokes.addAll(prev)
                                selectedIds = emptySet()
                            }
                        },
                        enabled = undoStack.isNotEmpty(),
                        modifier = Modifier.testTag("draw_undo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = strings.undoAction,
                            tint = if (undoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (redoStack.isNotEmpty()) {
                                val next = redoStack.removeAt(redoStack.lastIndex)
                                undoStack.add(strokes.toList())
                                strokes.clear()
                                strokes.addAll(next)
                                selectedIds = emptySet()
                            }
                        },
                        enabled = redoStack.isNotEmpty(),
                        modifier = Modifier.testTag("draw_redo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Redo,
                            contentDescription = strings.redoAction,
                            tint = if (redoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showGridMenu = true },
                            modifier = Modifier.testTag("draw_grid_btn")
                        ) {
                            Icon(
                                imageVector = when (gridMode) {
                                    DrawingGridMode.NONE -> Icons.Default.GridOff
                                    DrawingGridMode.LINES -> Icons.Default.Menu
                                    DrawingGridMode.GRID -> Icons.Default.GridOn
                                },
                                contentDescription = strings.features.drawingGridLabel,
                                tint = if (gridMode != DrawingGridMode.NONE) MaterialTheme.colorScheme.primary else Color.White
                            )
                        }
                        DropdownMenu(
                            expanded = showGridMenu,
                            onDismissRequest = { showGridMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(noGridLabel) },
                                leadingIcon = { Icon(Icons.Default.GridOff, contentDescription = null) },
                                onClick = { gridMode = DrawingGridMode.NONE; showGridMenu = false },
                                modifier = Modifier.testTag("draw_grid_none")
                            )
                            DropdownMenuItem(
                                text = { Text(linesLabel) },
                                leadingIcon = { Icon(Icons.Default.Menu, contentDescription = null) },
                                onClick = { gridMode = DrawingGridMode.LINES; showGridMenu = false },
                                modifier = Modifier.testTag("draw_grid_lines")
                            )
                            DropdownMenuItem(
                                text = { Text(gridLabel) },
                                leadingIcon = { Icon(Icons.Default.GridOn, contentDescription = null) },
                                onClick = { gridMode = DrawingGridMode.GRID; showGridMenu = false },
                                modifier = Modifier.testTag("draw_grid_squared")
                            )
                        }
                    }
                    IconButton(
                        onClick = { showClearConfirm = true },
                        enabled = strokes.isNotEmpty(),
                        modifier = Modifier.testTag("draw_clear_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = strings.features.drawingClearAction,
                            tint = if (strokes.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Button(
                        onClick = {
                            val resultDoc = baseDoc.copy(strokes = strokes.toList())
                            val pngBytes = DrawingBitmapRenderer.renderToPngBytes(resultDoc)
                            onSave(resultDoc, pngBytes)
                        },
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("draw_done_btn")
                    ) {
                        Text(strings.features.drawingDoneAction)
                    }
                }

                // Canvas Workspace with Zoom & Selection Pill
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val density = LocalDensity.current
                    val docAspect = baseDoc.width.toFloat() / baseDoc.height.coerceAtLeast(1).toFloat()
                    val padH = 12.dp
                    val padV = 8.dp
                    val availW = (maxWidth - padH * 2).coerceAtLeast(120.dp)
                    val availH = (maxHeight - padV * 2).coerceAtLeast(120.dp)
                    val fitW = if (availW / availH > docAspect) availH * docAspect else availW
                    val fitH = fitW / docAspect
                    val paperW = fitW * zoom
                    val paperH = fitH * zoom
                    val paperWPx = with(density) { paperW.toPx() }
                    val paperHPx = with(density) { paperH.toPx() }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .horizontalScroll(rememberScrollState(), enabled = zoom > 1.02f)
                            .verticalScroll(rememberScrollState(), enabled = zoom > 1.02f)
                            .padding(horizontal = padH, vertical = padV),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(modifier = Modifier.size(width = paperW, height = paperH)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(baseDoc.backgroundArgb),
                                shadowElevation = 4.dp,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clipToBounds()
                                        .testTag("drawing_canvas")
                                        .pointerInput(activeTool, eraserMode, activeColorArgb, activeStrokeWidth) {
                                            detectTapGestures { offset ->
                                                val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                val ny = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                val pt = DrawingPoint(nx, ny)
                                                when (activeTool) {
                                                    EditorDrawingTool.SELECT -> {
                                                        val hit = strokes.asReversed().firstOrNull {
                                                            it.tool != DrawingTool.ERASER && hitTestStroke(it, pt, 0.025f)
                                                        }
                                                        selectedIds = if (hit != null) setOf(hit.id) else emptySet()
                                                    }
                                                    EditorDrawingTool.ERASER -> {
                                                        if (eraserMode == DrawingEraserMode.STROKE) {
                                                            val remaining = strokes.filterNot { hitTestStroke(it, pt, 0.028f) }
                                                            if (remaining.size != strokes.size) {
                                                                pushUndo(strokes.toList())
                                                                strokes.clear()
                                                                strokes.addAll(remaining)
                                                            }
                                                        } else {
                                                            pushUndo(strokes.toList())
                                                            strokes.add(
                                                                DrawingStroke(
                                                                    tool = DrawingTool.ERASER,
                                                                    colorArgb = activeColorArgb,
                                                                    strokeWidth = activeStrokeWidth,
                                                                    points = listOf(pt)
                                                                )
                                                            )
                                                        }
                                                    }
                                                    else -> {
                                                        selectedIds = emptySet()
                                                        pushUndo(strokes.toList())
                                                        strokes.add(
                                                            DrawingStroke(
                                                                tool = activeTool.toDrawingTool(),
                                                                colorArgb = activeColorArgb,
                                                                strokeWidth = activeStrokeWidth,
                                                                points = listOf(pt)
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        .pointerInput(activeTool, eraserMode, activeColorArgb, activeStrokeWidth, selectedIds) {
                                            detectDragGestures(
                                                onDragStart = { startOffset ->
                                                    val nx = (startOffset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                    val ny = (startOffset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                    val pt = DrawingPoint(nx, ny)
                                                    when (activeTool) {
                                                        EditorDrawingTool.SELECT -> {
                                                            val currentBounds = selectionBounds(strokes.toList(), selectedIds)
                                                            if (currentBounds != null && currentBounds.contains(pt)) {
                                                                movingSelection = true
                                                                moveOrigin = pt
                                                                moveSnapshot = strokes.toList()
                                                            } else {
                                                                if (selectedIds.isNotEmpty()) {
                                                                    clearSelection(restoreIfUntouched = true)
                                                                }
                                                                movingSelection = false
                                                                marqueeRect = NormRect(nx, ny, nx, ny)
                                                            }
                                                        }
                                                        EditorDrawingTool.ERASER -> {
                                                            if (eraserMode == DrawingEraserMode.STROKE) {
                                                                eraseSnapshot = strokes.toList()
                                                                eraseChanged = false
                                                                val remaining = strokes.filterNot { hitTestStroke(it, pt, 0.028f) }
                                                                if (remaining.size != strokes.size) {
                                                                    eraseChanged = true
                                                                    strokes.clear()
                                                                    strokes.addAll(remaining)
                                                                }
                                                            } else {
                                                                activePoints = listOf(pt)
                                                            }
                                                        }
                                                        else -> {
                                                            clearSelection(restoreIfUntouched = true)
                                                            activePoints = listOf(pt)
                                                        }
                                                    }
                                                },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                    val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                    val pt = DrawingPoint(nx, ny)
                                                    when (activeTool) {
                                                        EditorDrawingTool.SELECT -> {
                                                            val snap = moveSnapshot
                                                            val orig = moveOrigin
                                                            if (movingSelection && snap != null && orig != null) {
                                                                val dx = nx - orig.x
                                                                val dy = ny - orig.y
                                                                val moved = snap.map { s ->
                                                                    if (s.id in selectedIds) {
                                                                        s.copy(
                                                                            points = s.points.map { p ->
                                                                                DrawingPoint(
                                                                                    (p.x + dx).coerceIn(0f, 1f),
                                                                                    (p.y + dy).coerceIn(0f, 1f)
                                                                                )
                                                                            }
                                                                        )
                                                                    } else s
                                                                }
                                                                strokes.clear()
                                                                strokes.addAll(moved)
                                                            } else {
                                                                marqueeRect = marqueeRect?.copy(maxX = nx, maxY = ny)
                                                            }
                                                        }
                                                        EditorDrawingTool.ERASER -> {
                                                            if (eraserMode == DrawingEraserMode.STROKE) {
                                                                val remaining = strokes.filterNot { hitTestStroke(it, pt, 0.028f) }
                                                                if (remaining.size != strokes.size) {
                                                                    eraseChanged = true
                                                                    strokes.clear()
                                                                    strokes.addAll(remaining)
                                                                }
                                                            } else {
                                                                val prev = activePoints.lastOrNull()
                                                                if (prev == null || hypot(nx - prev.x, ny - prev.y) > 0.002f) {
                                                                    activePoints = activePoints + pt
                                                                }
                                                            }
                                                        }
                                                        else -> {
                                                            val prev = activePoints.lastOrNull()
                                                            if (prev == null || hypot(nx - prev.x, ny - prev.y) > 0.002f) {
                                                                activePoints = activePoints + pt
                                                            }
                                                        }
                                                    }
                                                },
                                                onDragEnd = {
                                                    when (activeTool) {
                                                        EditorDrawingTool.SELECT -> {
                                                            if (movingSelection) {
                                                                val snap = moveSnapshot
                                                                if (snap != null && snap != strokes.toList()) {
                                                                    pushUndo(unsplitSnapshot ?: snap)
                                                                    selectionDirty = true
                                                                }
                                                                movingSelection = false
                                                                moveOrigin = null
                                                                moveSnapshot = null
                                                            } else {
                                                                val r = marqueeRect
                                                                marqueeRect = null
                                                                if (r != null) {
                                                                    val w = kotlin.math.abs(r.maxX - r.minX)
                                                                    val h = kotlin.math.abs(r.maxY - r.minY)
                                                                    if (w > 0.008f || h > 0.008f) {
                                                                        val snapshotBeforeSplit = strokes.toList()
                                                                        val clipped = clipStrokesByRect(
                                                                            snapshotBeforeSplit,
                                                                            DrawingNormRect(r.minX, r.minY, r.maxX, r.maxY)
                                                                        )
                                                                        if (clipped.selectedIds.isNotEmpty()) {
                                                                            unsplitSnapshot = snapshotBeforeSplit
                                                                            selectionDirty = false
                                                                            strokes.clear()
                                                                            strokes.addAll(clipped.strokes)
                                                                            selectedIds = clipped.selectedIds
                                                                        } else {
                                                                            clearSelection(restoreIfUntouched = true)
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                        EditorDrawingTool.ERASER -> {
                                                            if (eraserMode == DrawingEraserMode.STROKE) {
                                                                val snap = eraseSnapshot
                                                                if (eraseChanged && snap != null) pushUndo(snap)
                                                                eraseSnapshot = null
                                                                eraseChanged = false
                                                            } else if (activePoints.isNotEmpty()) {
                                                                pushUndo(strokes.toList())
                                                                strokes.add(
                                                                    DrawingStroke(
                                                                        tool = DrawingTool.ERASER,
                                                                        colorArgb = activeColorArgb,
                                                                        strokeWidth = activeStrokeWidth,
                                                                        points = activePoints
                                                                    )
                                                                )
                                                                activePoints = emptyList()
                                                            }
                                                        }
                                                        else -> {
                                                            if (activePoints.isNotEmpty()) {
                                                                pushUndo(strokes.toList())
                                                                strokes.add(
                                                                    DrawingStroke(
                                                                        tool = activeTool.toDrawingTool(),
                                                                        colorArgb = activeColorArgb,
                                                                        strokeWidth = activeStrokeWidth,
                                                                        points = activePoints
                                                                    )
                                                                )
                                                            }
                                                            activePoints = emptyList()
                                                        }
                                                    }
                                                },
                                                onDragCancel = {
                                                    activePoints = emptyList()
                                                    marqueeRect = null
                                                    movingSelection = false
                                                    moveOrigin = null
                                                    moveSnapshot = null
                                                    eraseSnapshot = null
                                                    eraseChanged = false
                                                }
                                            )
                                        }
                                ) {
                                    when (gridMode) {
                                        DrawingGridMode.NONE -> Unit
                                        DrawingGridMode.LINES -> drawRuledLines()
                                        DrawingGridMode.GRID -> drawSquareGrid()
                                    }
                                    for (stroke in strokes) {
                                        drawDrawingStroke(stroke, Color(baseDoc.backgroundArgb))
                                    }
                                    if (activePoints.isNotEmpty()) {
                                        drawDrawingStroke(
                                            DrawingStroke(
                                                tool = activeTool.toDrawingTool(),
                                                colorArgb = activeColorArgb,
                                                strokeWidth = activeStrokeWidth,
                                                points = activePoints
                                            ),
                                            Color(baseDoc.backgroundArgb)
                                        )
                                    }
                                    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                                    marqueeRect?.let { r ->
                                        val left = min(r.minX, r.maxX) * size.width
                                        val top = min(r.minY, r.maxY) * size.height
                                        val w = kotlin.math.abs(r.maxX - r.minX) * size.width
                                        val h = kotlin.math.abs(r.maxY - r.minY) * size.height
                                        drawRect(
                                            color = Color(0xFF2B6CB0).copy(alpha = 0.14f),
                                            topLeft = Offset(left, top),
                                            size = Size(w, h)
                                        )
                                        drawRect(
                                            color = Color(0xFF2B6CB0),
                                            topLeft = Offset(left, top),
                                            size = Size(w, h),
                                            style = Stroke(width = 2.5f, pathEffect = dash)
                                        )
                                    }
                                    selBounds?.let { b ->
                                        drawRect(
                                            color = Color(0xFF2B6CB0),
                                            topLeft = Offset(b.minX * size.width, b.minY * size.height),
                                            size = Size((b.maxX - b.minX) * size.width, (b.maxY - b.minY) * size.height),
                                            style = Stroke(width = 3f, pathEffect = dash)
                                        )
                                    }
                                }
                            }

                            // Floating Selection Action Pill (Copy | Cut | Paste | Delete | Close)
                            selBounds?.let { b ->
                                val showPaste = clipboardStrokes.isNotEmpty()
                                val pillWidthPx = with(density) { (if (showPaste) 264.dp else 216.dp).toPx() }
                                val pillHeightPx = with(density) { 52.dp.toPx() }
                                val centerX = ((b.minX + b.maxX) * 0.5f) * paperWPx - pillWidthPx * 0.5f
                                val rawY = b.minY * paperHPx - pillHeightPx - with(density) { 8.dp.toPx() }
                                val clampedX = centerX.coerceIn(0f, (paperWPx - pillWidthPx).coerceAtLeast(0f))
                                val clampedY = if (rawY >= 0f) rawY else (b.maxY * paperHPx + with(density) { 8.dp.toPx() }).coerceAtMost((paperHPx - pillHeightPx).coerceAtLeast(0f))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xFF1C1D22),
                                    shadowElevation = 6.dp,
                                    modifier = Modifier.offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    ) {
                                        IconButton(
                                            onClick = {
                                                val copied = strokes.filter { it.id in selectedIds }
                                                if (copied.isNotEmpty()) {
                                                    clipboardStrokes = copied
                                                }
                                            },
                                            modifier = Modifier.testTag("draw_selection_copy")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ContentCopy,
                                                contentDescription = if (isFrench) "Copier" else "Copy",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val cutItems = strokes.filter { it.id in selectedIds }
                                                if (cutItems.isNotEmpty()) {
                                                    clipboardStrokes = cutItems
                                                    pushUndo(unsplitSnapshot ?: strokes.toList())
                                                    val kept = strokes.filterNot { it.id in selectedIds }
                                                    strokes.clear()
                                                    strokes.addAll(kept)
                                                    clearSelection(restoreIfUntouched = false)
                                                }
                                            },
                                            modifier = Modifier.testTag("draw_selection_cut")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ContentCut,
                                                contentDescription = if (isFrench) "Couper" else "Cut",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        if (showPaste) {
                                            IconButton(
                                                onClick = {
                                                    val pasted = cloneStrokesWithOffset(clipboardStrokes)
                                                    pushUndo(unsplitSnapshot ?: strokes.toList())
                                                    strokes.addAll(pasted)
                                                    unsplitSnapshot = null
                                                    selectionDirty = true
                                                    selectedIds = pasted.map { it.id }.toSet()
                                                },
                                                modifier = Modifier.testTag("draw_selection_paste")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.ContentPaste,
                                                    contentDescription = if (isFrench) "Coller" else "Paste",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                pushUndo(unsplitSnapshot ?: strokes.toList())
                                                val kept = strokes.filterNot { it.id in selectedIds }
                                                strokes.clear()
                                                strokes.addAll(kept)
                                                clearSelection(restoreIfUntouched = false)
                                            },
                                            modifier = Modifier.testTag("draw_selection_delete")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = deleteLabel,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { clearSelection(restoreIfUntouched = true) },
                                            modifier = Modifier.testTag("draw_selection_clear")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = strings.cancel,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Floating Zoom Pill (bottom-right)
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xE61C1D22),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = 12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { zoom = (zoom - 0.2f).coerceIn(0.5f, 3f) },
                                enabled = zoom > 0.52f,
                                modifier = Modifier.testTag("draw_zoom_out")
                            ) {
                                Icon(
                                    Icons.Default.Remove,
                                    contentDescription = if (isFrench) "Dézoomer" else "Zoom out",
                                    tint = if (zoom > 0.52f) Color.White else Color.White.copy(alpha = 0.35f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = "${(zoom * 100).roundToInt()}%",
                                color = Color.White,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { zoom = 1f }
                                    .padding(horizontal = 4.dp, vertical = 8.dp)
                                    .testTag("draw_zoom_reset")
                            )
                            IconButton(
                                onClick = { zoom = (zoom + 0.2f).coerceIn(0.5f, 3f) },
                                enabled = zoom < 2.98f,
                                modifier = Modifier.testTag("draw_zoom_in")
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = if (isFrench) "Zoomer" else "Zoom in",
                                    tint = if (zoom < 2.98f) Color.White else Color.White.copy(alpha = 0.35f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom Tool & Color Dock
                Surface(
                    color = Color(0xFF202125),
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DrawingToolButton(
                            selected = activeTool == EditorDrawingTool.PEN,
                            onClick = { activeTool = EditorDrawingTool.PEN; selectedIds = emptySet() },
                            description = strings.features.drawingPenLabel,
                            tag = "draw_tool_pen",
                            indicatorColor = Color(activeColorArgb)
                        ) {
                            Icon(Icons.Default.Brush, contentDescription = strings.features.drawingPenLabel)
                        }
                        DrawingToolButton(
                            selected = activeTool == EditorDrawingTool.PENCIL,
                            onClick = { activeTool = EditorDrawingTool.PENCIL; selectedIds = emptySet() },
                            description = strings.features.drawingPencilLabel,
                            tag = "draw_tool_pencil",
                            indicatorColor = Color(activeColorArgb)
                        ) {
                            Icon(Icons.Default.Create, contentDescription = strings.features.drawingPencilLabel)
                        }
                        DrawingToolButton(
                            selected = activeTool == EditorDrawingTool.HIGHLIGHTER,
                            onClick = { activeTool = EditorDrawingTool.HIGHLIGHTER; selectedIds = emptySet() },
                            description = strings.features.drawingHighlighterLabel,
                            tag = "draw_tool_highlighter",
                            indicatorColor = Color(activeColorArgb)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_highlighter),
                                contentDescription = strings.features.drawingHighlighterLabel,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DrawingToolButton(
                            selected = activeTool == EditorDrawingTool.ERASER,
                            onClick = { activeTool = EditorDrawingTool.ERASER; selectedIds = emptySet() },
                            description = strings.features.drawingEraserLabel,
                            tag = "draw_tool_eraser",
                            indicatorColor = null
                        ) {
                            Icon(Icons.Default.CleaningServices, contentDescription = strings.features.drawingEraserLabel)
                        }
                        DrawingToolButton(
                            selected = activeTool == EditorDrawingTool.SELECT,
                            onClick = { activeTool = EditorDrawingTool.SELECT },
                            description = selectLabel,
                            tag = "draw_tool_select",
                            indicatorColor = null
                        ) {
                            Icon(Icons.Default.CropFree, contentDescription = selectLabel)
                        }

                        if (activeTool == EditorDrawingTool.ERASER) {
                            VerticalDivider(
                                modifier = Modifier
                                    .height(28.dp)
                                    .padding(horizontal = 4.dp),
                                color = Color.White.copy(alpha = 0.2f)
                            )
                            FilterChip(
                                selected = eraserMode == DrawingEraserMode.STROKE,
                                onClick = { eraserMode = DrawingEraserMode.STROKE },
                                label = { Text(wholeStrokeLabel) },
                                colors = FilterChipDefaults.filterChipColors(
                                    labelColor = Color.White,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("draw_eraser_stroke")
                            )
                            FilterChip(
                                selected = eraserMode == DrawingEraserMode.PARTIAL,
                                onClick = { eraserMode = DrawingEraserMode.PARTIAL },
                                label = { Text(partialEraseLabel) },
                                colors = FilterChipDefaults.filterChipColors(
                                    labelColor = Color.White,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("draw_eraser_partial")
                            )
                        }

                        if (activeTool != EditorDrawingTool.SELECT && !(activeTool == EditorDrawingTool.ERASER && eraserMode == DrawingEraserMode.STROKE)) {
                            VerticalDivider(
                                modifier = Modifier
                                    .height(28.dp)
                                    .padding(horizontal = 4.dp),
                                color = Color.White.copy(alpha = 0.2f)
                            )
                            DrawingStrokePresets.forEachIndexed { idx, widthPreset ->
                                val isSelected = activeStrokeWidth == widthPreset
                                val dotSize = when (idx) {
                                    0 -> 7.dp
                                    1 -> 12.dp
                                    else -> 17.dp
                                }
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                            else Color.Transparent
                                        )
                                        .clickable { activeStrokeWidth = widthPreset }
                                        .testTag("draw_stroke_size_$idx"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(dotSize)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                    )
                                }
                            }
                        }

                        if (activeTool != EditorDrawingTool.SELECT && activeTool != EditorDrawingTool.ERASER) {
                            VerticalDivider(
                                modifier = Modifier
                                    .height(28.dp)
                                    .padding(horizontal = 4.dp),
                                color = Color.White.copy(alpha = 0.2f)
                            )
                            DrawingColorPalette.forEachIndexed { idx, argb ->
                                val isSelected = activeColorArgb == argb
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isSelected) Color.White.copy(alpha = 0.16f)
                                            else Color.Transparent
                                        )
                                        .clickable { activeColorArgb = argb }
                                        .testTag("draw_color_$idx"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .border(
                                                width = if (isSelected) 2.5.dp else 1.dp,
                                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.45f),
                                                shape = CircleShape
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(strings.features.drawingClearConfirmTitle) },
            text = { Text(strings.features.drawingClearConfirmMessage) },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (strokes.isNotEmpty()) pushUndo(strokes.toList())
                        strokes.clear()
                        selectedIds = emptySet()
                        showClearConfirm = false
                    }
                ) {
                    Text(strings.confirm, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun DrawingToolButton(
    selected: Boolean,
    onClick: () -> Unit,
    description: String,
    tag: String,
    indicatorColor: Color?,
    icon: @Composable () -> Unit
) {
    FilledTonalIconButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else Color(0xFF2B2C32),
            contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else Color.White
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            icon()
            if (indicatorColor != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .width(14.dp)
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(indicatorColor)
                )
            }
        }
    }
}

private fun DrawScope.drawRuledLines() {
    val stepY = size.width / 16f
    val lineColor = Color(0x1F504A40)
    var y = stepY
    while (y < size.height) {
        drawLine(color = lineColor, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = 1.5f)
        y += stepY
    }
}

private fun DrawScope.drawSquareGrid() {
    val step = size.width / 20f
    val lineColor = Color(0x1F504A40)
    var x = step
    while (x < size.width) {
        drawLine(color = lineColor, start = Offset(x, 0f), end = Offset(x, size.height), strokeWidth = 1.3f)
        x += step
    }
    var y = step
    while (y < size.height) {
        drawLine(color = lineColor, start = Offset(0f, y), end = Offset(size.width, y), strokeWidth = 1.3f)
        y += step
    }
}

private fun DrawScope.drawDrawingStroke(
    stroke: DrawingStroke,
    backgroundColor: Color
) {
    if (stroke.points.isEmpty()) return
    val baseColor = if (stroke.tool == DrawingTool.ERASER) {
        backgroundColor
    } else {
        Color(stroke.colorArgb)
    }
    val alpha = when (stroke.tool) {
        DrawingTool.HIGHLIGHTER -> 0.45f
        DrawingTool.PENCIL -> 0.74f
        DrawingTool.PEN, DrawingTool.ERASER -> 1.0f
    }
    val widthPx = when (stroke.tool) {
        DrawingTool.HIGHLIGHTER -> (stroke.strokeWidth * size.width * 2.6f).coerceAtLeast(10f)
        DrawingTool.ERASER -> (stroke.strokeWidth * size.width * 2.2f).coerceAtLeast(12f)
        DrawingTool.PENCIL -> (stroke.strokeWidth * size.width * 0.85f).coerceAtLeast(2f)
        DrawingTool.PEN -> (stroke.strokeWidth * size.width).coerceAtLeast(2.5f)
    }
    val paintColor = baseColor.copy(alpha = alpha)

    if (stroke.points.size == 1) {
        val p = stroke.points.first()
        drawCircle(
            color = paintColor,
            radius = widthPx / 2f,
            center = Offset(p.x * size.width, p.y * size.height)
        )
    } else {
        val path = Path()
        val first = stroke.points.first()
        path.moveTo(first.x * size.width, first.y * size.height)
        for (i in 1 until stroke.points.size) {
            val prev = stroke.points[i - 1]
            val curr = stroke.points[i]
            val midX = ((prev.x + curr.x) * 0.5f) * size.width
            val midY = ((prev.y + curr.y) * 0.5f) * size.height
            path.quadraticTo(
                prev.x * size.width,
                prev.y * size.height,
                midX,
                midY
            )
        }
        val last = stroke.points.last()
        path.lineTo(last.x * size.width, last.y * size.height)
        drawPath(
            path = path,
            color = paintColor,
            style = Stroke(
                width = widthPx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
