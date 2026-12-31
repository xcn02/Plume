package com.example.features.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.util.UUID

@Serializable
data class DrawingPoint(
    val x: Float,
    val y: Float
)

@Serializable
enum class DrawingTool {
    PEN,
    PENCIL,
    HIGHLIGHTER,
    ERASER
}

@Serializable
data class DrawingStroke(
    val id: String = UUID.randomUUID().toString(),
    val tool: DrawingTool = DrawingTool.PEN,
    val colorArgb: Long = 0xFF1E1D1BL,
    val strokeWidth: Float = 0.006f,
    val points: List<DrawingPoint> = emptyList()
)

@Serializable
data class DrawingDocument(
    val version: Int = 1,
    val width: Int = DEFAULT_CANVAS_WIDTH,
    val height: Int = DEFAULT_CANVAS_HEIGHT,
    val backgroundArgb: Long = 0xFFFFFFFFL,
    val strokes: List<DrawingStroke> = emptyList()
) {
    companion object {
        const val DEFAULT_CANVAS_WIDTH = 1200
        const val DEFAULT_CANVAS_HEIGHT = 1500
    }
}

object DrawingCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(doc: DrawingDocument): String =
        json.encodeToString(DrawingDocument.serializer(), doc)

    fun decode(raw: String): DrawingDocument? {
        if (raw.isBlank()) return null
        return runCatching {
            json.decodeFromString(DrawingDocument.serializer(), raw)
        }.getOrNull()
    }
}

object DrawingBitmapRenderer {
    fun renderToPngBytes(
        doc: DrawingDocument,
        targetWidth: Int = 1080
    ): ByteArray {
        val safeW = targetWidth.coerceIn(320, 1600)
        val ratio = doc.height.toFloat() / doc.width.coerceAtLeast(1).toFloat()
        val safeH = (safeW * ratio).toInt().coerceIn(320, 2200)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(doc.backgroundArgb.toInt())

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        for (stroke in doc.strokes) {
            if (stroke.points.isEmpty()) continue
            val baseColor = if (stroke.tool == DrawingTool.ERASER) {
                doc.backgroundArgb.toInt()
            } else {
                stroke.colorArgb.toInt()
            }
            val effectiveWidth = when (stroke.tool) {
                DrawingTool.HIGHLIGHTER -> (stroke.strokeWidth * safeW * 2.6f).coerceAtLeast(10f)
                DrawingTool.ERASER -> (stroke.strokeWidth * safeW * 2.2f).coerceAtLeast(12f)
                DrawingTool.PENCIL -> (stroke.strokeWidth * safeW * 0.85f).coerceAtLeast(2f)
                DrawingTool.PEN -> (stroke.strokeWidth * safeW).coerceAtLeast(2.5f)
            }
            val alpha = when (stroke.tool) {
                DrawingTool.HIGHLIGHTER -> 115
                DrawingTool.PENCIL -> 190
                DrawingTool.PEN, DrawingTool.ERASER -> 255
            }

            if (stroke.points.size == 1) {
                val p = stroke.points.first()
                dotPaint.color = baseColor
                dotPaint.alpha = alpha
                canvas.drawCircle(p.x * safeW, p.y * safeH, effectiveWidth / 2f, dotPaint)
            } else {
                paint.color = baseColor
                paint.alpha = alpha
                paint.strokeWidth = effectiveWidth
                val path = Path()
                val first = stroke.points.first()
                path.moveTo(first.x * safeW, first.y * safeH)
                for (i in 1 until stroke.points.size) {
                    val prev = stroke.points[i - 1]
                    val curr = stroke.points[i]
                    val midX = ((prev.x + curr.x) * 0.5f) * safeW
                    val midY = ((prev.y + curr.y) * 0.5f) * safeH
                    path.quadTo(prev.x * safeW, prev.y * safeH, midX, midY)
                }
                val last = stroke.points.last()
                path.lineTo(last.x * safeW, last.y * safeH)
                canvas.drawPath(path, paint)
            }
        }

        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            bitmap.recycle()
            out.toByteArray()
        }
    }
}

data class DrawingNormRect(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float
) {
    val left: Float get() = minOf(minX, maxX)
    val right: Float get() = maxOf(minX, maxX)
    val top: Float get() = minOf(minY, maxY)
    val bottom: Float get() = maxOf(minY, maxY)

    fun contains(p: DrawingPoint): Boolean = p.x in left..right && p.y in top..bottom
}

data class ClipStrokesResult(
    val strokes: List<DrawingStroke>,
    val selectedIds: Set<String>
)

private fun liangBarskyInterval(
    ax: Float,
    ay: Float,
    bx: Float,
    by: Float,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float
): Pair<Float, Float>? {
    val dx = bx - ax
    val dy = by - ay
    var t0 = 0f
    var t1 = 1f
    val p = floatArrayOf(-dx, dx, -dy, dy)
    val q = floatArrayOf(ax - left, right - ax, ay - top, bottom - ay)
    for (i in 0 until 4) {
        val pi = p[i]
        val qi = q[i]
        if (kotlin.math.abs(pi) <= 1e-9f) {
            if (qi < 0f) return null
        } else {
            val r = qi / pi
            if (pi < 0f) {
                if (r > t1) return null
                if (r > t0) t0 = r
            } else {
                if (r < t0) return null
                if (r < t1) t1 = r
            }
        }
    }
    return if (t0 <= t1) t0 to t1 else null
}

private fun lerpPoint(a: DrawingPoint, b: DrawingPoint, t: Float): DrawingPoint =
    DrawingPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

private fun appendPoint(list: MutableList<DrawingPoint>, p: DrawingPoint) {
    val prev = list.lastOrNull()
    if (prev == null || kotlin.math.abs(prev.x - p.x) > 1e-5f || kotlin.math.abs(prev.y - p.y) > 1e-5f) {
        list.add(p)
    }
}

fun clipStrokesByRect(
    strokes: List<DrawingStroke>,
    rect: DrawingNormRect
): ClipStrokesResult {
    val left = rect.left
    val right = rect.right
    val top = rect.top
    val bottom = rect.bottom
    val outStrokes = mutableListOf<DrawingStroke>()
    val selectedIds = mutableSetOf<String>()
    val eps = 1e-5f

    for (stroke in strokes) {
        if (stroke.tool == DrawingTool.ERASER || stroke.points.isEmpty()) {
            outStrokes.add(stroke)
            continue
        }
        if (stroke.points.size == 1) {
            outStrokes.add(stroke)
            if (stroke.points.first().let { it.x in left..right && it.y in top..bottom }) {
                selectedIds.add(stroke.id)
            }
            continue
        }

        // Fast reject if all points strictly outside on one side
        val allLeft = stroke.points.all { it.x < left }
        val allRight = stroke.points.all { it.x > right }
        val allTop = stroke.points.all { it.y < top }
        val allBottom = stroke.points.all { it.y > bottom }
        if (allLeft || allRight || allTop || allBottom) {
            outStrokes.add(stroke)
            continue
        }

        // Fast accept if all points strictly inside
        if (stroke.points.all { it.x in left..right && it.y in top..bottom }) {
            outStrokes.add(stroke)
            selectedIds.add(stroke.id)
            continue
        }

        // Split polyline into contiguous inside / outside sub-strokes using Liang-Barsky
        val fragments = mutableListOf<Pair<Boolean, MutableList<DrawingPoint>>>()
        fun pushSeg(inside: Boolean, p1: DrawingPoint, p2: DrawingPoint) {
            val last = fragments.lastOrNull()
            if (last != null && last.first == inside) {
                val lp = last.second.lastOrNull()
                if (lp != null && kotlin.math.abs(lp.x - p1.x) <= 1e-4f && kotlin.math.abs(lp.y - p1.y) <= 1e-4f) {
                    appendPoint(last.second, p2)
                    return
                }
            }
            val pts = mutableListOf<DrawingPoint>()
            appendPoint(pts, p1)
            appendPoint(pts, p2)
            fragments.add(inside to pts)
        }

        var anyInside = false
        for (i in 1 until stroke.points.size) {
            val a = stroke.points[i - 1]
            val b = stroke.points[i]
            val interval = liangBarskyInterval(a.x, a.y, b.x, b.y, left, top, right, bottom)
            if (interval == null) {
                pushSeg(false, a, b)
            } else {
                val (t0, t1) = interval
                if (t0 > eps) {
                    pushSeg(false, a, lerpPoint(a, b, t0))
                }
                if (t1 - t0 > eps || (t0 <= eps && t1 >= 1f - eps)) {
                    pushSeg(true, lerpPoint(a, b, t0), lerpPoint(a, b, t1))
                    anyInside = true
                }
                if (t1 < 1f - eps) {
                    pushSeg(false, lerpPoint(a, b, t1), b)
                }
            }
        }

        if (!anyInside) {
            outStrokes.add(stroke)
            continue
        }

        var fragmentIdx = 0
        for ((inside, pts) in fragments) {
            if (pts.size < 2 && !(pts.size == 1 && inside)) continue
            val newId = if (fragmentIdx == 0) stroke.id else UUID.randomUUID().toString()
            fragmentIdx++
            outStrokes.add(stroke.copy(id = newId, points = pts))
            if (inside) {
                selectedIds.add(newId)
            }
        }
    }

    return ClipStrokesResult(strokes = outStrokes, selectedIds = selectedIds)
}

fun cloneStrokesWithOffset(
    strokes: List<DrawingStroke>,
    dx: Float = 0.03f,
    dy: Float = 0.03f
): List<DrawingStroke> = strokes.map { s ->
    s.copy(
        id = UUID.randomUUID().toString(),
        points = s.points.map { p ->
            DrawingPoint((p.x + dx).coerceIn(0f, 1f), (p.y + dy).coerceIn(0f, 1f))
        }
    )
}

