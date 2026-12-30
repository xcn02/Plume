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
