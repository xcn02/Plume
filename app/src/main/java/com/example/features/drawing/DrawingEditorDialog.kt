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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.LocalPlumeStrings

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

@Composable
fun DrawingEditorDialog(
    initialDocument: DrawingDocument?,
    onSave: (DrawingDocument, ByteArray) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalPlumeStrings.current
    val baseDoc = remember(initialDocument) { initialDocument ?: DrawingDocument() }
    val strokes = remember(initialDocument) {
        mutableStateListOf<DrawingStroke>().apply {
            addAll(baseDoc.strokes)
        }
    }
    val redoStack = remember(initialDocument) { mutableStateListOf<DrawingStroke>() }
    var activePoints by remember { mutableStateOf<List<DrawingPoint>>(emptyList()) }
    var activeTool by remember { mutableStateOf(DrawingTool.PEN) }
    var activeColorArgb by remember { mutableStateOf(DrawingColorPalette.first()) }
    var activeStrokeWidth by remember { mutableFloatStateOf(DrawingStrokePresets[1]) }
    var showGrid by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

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
                            if (strokes.isNotEmpty()) {
                                val removed = strokes.removeAt(strokes.lastIndex)
                                redoStack.add(removed)
                            }
                        },
                        enabled = strokes.isNotEmpty(),
                        modifier = Modifier.testTag("draw_undo_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = strings.undoAction,
                            tint = if (strokes.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (redoStack.isNotEmpty()) {
                                val restored = redoStack.removeAt(redoStack.lastIndex)
                                strokes.add(restored)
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
                    IconButton(
                        onClick = { showGrid = !showGrid },
                        modifier = Modifier.testTag("draw_grid_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.GridOn,
                            contentDescription = strings.features.drawingGridLabel,
                            tint = if (showGrid) MaterialTheme.colorScheme.primary else Color.White
                        )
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

                // Canvas Workspace
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val docAspect = baseDoc.width.toFloat() / baseDoc.height.coerceAtLeast(1).toFloat()
                    val availableAspect = if (maxHeight > 0.dp) maxWidth / maxHeight else docAspect
                    val paperModifier = if (availableAspect > docAspect) {
                        Modifier
                            .fillMaxSize()
                            .aspectRatio(docAspect, matchHeightConstraintsFirst = true)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(docAspect, matchHeightConstraintsFirst = false)
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(baseDoc.backgroundArgb),
                        shadowElevation = 4.dp,
                        modifier = paperModifier
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .clipToBounds()
                                .testTag("drawing_canvas")
                                .pointerInput(activeTool, activeColorArgb, activeStrokeWidth) {
                                    detectTapGestures { offset ->
                                        val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        val ny = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        strokes.add(
                                            DrawingStroke(
                                                tool = activeTool,
                                                colorArgb = activeColorArgb,
                                                strokeWidth = activeStrokeWidth,
                                                points = listOf(DrawingPoint(nx, ny))
                                            )
                                        )
                                        redoStack.clear()
                                    }
                                }
                                .pointerInput(activeTool, activeColorArgb, activeStrokeWidth) {
                                    detectDragGestures(
                                        onDragStart = { startOffset ->
                                            val nx = (startOffset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            val ny = (startOffset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            activePoints = listOf(DrawingPoint(nx, ny))
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            val prev = activePoints.lastOrNull()
                                            if (prev == null || kotlin.math.hypot(nx - prev.x, ny - prev.y) > 0.002f) {
                                                activePoints = activePoints + DrawingPoint(nx, ny)
                                            }
                                        },
                                        onDragEnd = {
                                            if (activePoints.isNotEmpty()) {
                                                strokes.add(
                                                    DrawingStroke(
                                                        tool = activeTool,
                                                        colorArgb = activeColorArgb,
                                                        strokeWidth = activeStrokeWidth,
                                                        points = activePoints
                                                    )
                                                )
                                                redoStack.clear()
                                            }
                                            activePoints = emptyList()
                                        },
                                        onDragCancel = {
                                            activePoints = emptyList()
                                        }
                                    )
                                }
                        ) {
                            if (showGrid) {
                                drawDotGrid()
                            }
                            for (stroke in strokes) {
                                drawDrawingStroke(stroke, Color(baseDoc.backgroundArgb))
                            }
                            if (activePoints.isNotEmpty()) {
                                drawDrawingStroke(
                                    DrawingStroke(
                                        tool = activeTool,
                                        colorArgb = activeColorArgb,
                                        strokeWidth = activeStrokeWidth,
                                        points = activePoints
                                    ),
                                    Color(baseDoc.backgroundArgb)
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
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DrawingToolButton(
                            selected = activeTool == DrawingTool.PEN,
                            onClick = { activeTool = DrawingTool.PEN },
                            description = strings.features.drawingPenLabel,
                            tag = "draw_tool_pen",
                            indicatorColor = Color(activeColorArgb)
                        ) {
                            Icon(Icons.Default.Brush, contentDescription = strings.features.drawingPenLabel)
                        }
                        DrawingToolButton(
                            selected = activeTool == DrawingTool.PENCIL,
                            onClick = { activeTool = DrawingTool.PENCIL },
                            description = strings.features.drawingPencilLabel,
                            tag = "draw_tool_pencil",
                            indicatorColor = Color(activeColorArgb)
                        ) {
                            Icon(Icons.Default.Create, contentDescription = strings.features.drawingPencilLabel)
                        }
                        DrawingToolButton(
                            selected = activeTool == DrawingTool.HIGHLIGHTER,
                            onClick = { activeTool = DrawingTool.HIGHLIGHTER },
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
                            selected = activeTool == DrawingTool.ERASER,
                            onClick = { activeTool = DrawingTool.ERASER },
                            description = strings.features.drawingEraserLabel,
                            tag = "draw_tool_eraser",
                            indicatorColor = null
                        ) {
                            Icon(Icons.Default.CleaningServices, contentDescription = strings.features.drawingEraserLabel)
                        }

                        VerticalDivider(
                            modifier = Modifier
                                .height(28.dp)
                                .padding(horizontal = 4.dp),
                            color = Color.White.copy(alpha = 0.2f)
                        )

                        // Stroke thickness options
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

                        VerticalDivider(
                            modifier = Modifier
                                .height(28.dp)
                                .padding(horizontal = 4.dp),
                            color = Color.White.copy(alpha = 0.2f)
                        )

                        // Color swatches
                        DrawingColorPalette.forEachIndexed { idx, argb ->
                            val isSelected = activeColorArgb == argb && activeTool != DrawingTool.ERASER
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) Color.White.copy(alpha = 0.16f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        activeColorArgb = argb
                                        if (activeTool == DrawingTool.ERASER) {
                                            activeTool = DrawingTool.PEN
                                        }
                                    }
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

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(strings.features.drawingClearConfirmTitle) },
            text = { Text(strings.features.drawingClearConfirmMessage) },
            confirmButton = {
                TextButton(
                    onClick = {
                        strokes.clear()
                        redoStack.clear()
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
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
}

private fun DrawScope.drawDotGrid() {
    val stepX = size.width / 20f
    val stepY = size.height / 25f
    val dotColor = Color(0xFFD0CEC8)
    var x = stepX
    while (x < size.width) {
        var y = stepY
        while (y < size.height) {
            drawCircle(color = dotColor, radius = 1.6f, center = Offset(x, y))
            y += stepY
        }
        x += stepX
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
