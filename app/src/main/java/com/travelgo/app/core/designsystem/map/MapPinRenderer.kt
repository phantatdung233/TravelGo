package com.travelgo.app.core.designsystem.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.util.concurrent.ConcurrentHashMap

private val markerBitmapCache = ConcurrentHashMap<String, Bitmap>()

internal enum class PinGlyph { BUS, ORIGIN, TRANSFER, ALIGHT, DESTINATION }

internal fun cachedGpsLocationBitmap(
    haloColor: Int,
    haloStrokeColor: Int,
    ringColor: Int,
    coreColor: Int,
    sizePx: Int
): Bitmap {
    val key = "gps:$haloColor:$haloStrokeColor:$ringColor:$coreColor:$sizePx"
    return markerBitmapCache.computeIfAbsent(key) {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = sizePx / 2f
        val cy = sizePx / 2f

        // Vòng sáng bán kính định vị
        paint.style = Paint.Style.FILL
        paint.color = haloColor
        canvas.drawCircle(cx, cy, sizePx * 0.46f, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (sizePx * 0.035f).coerceAtLeast(1.5f)
        paint.color = haloStrokeColor
        canvas.drawCircle(cx, cy, sizePx * 0.45f, paint)

        // Viền trắng nổi bật tách biệt khỏi nền bản đồ
        paint.style = Paint.Style.FILL
        paint.color = ringColor
        canvas.drawCircle(cx, cy, sizePx * 0.25f, paint)

        // Tâm định vị chính + chấm sáng trung tâm
        paint.color = coreColor
        canvas.drawCircle(cx, cy, sizePx * 0.175f, paint)

        paint.color = ringColor
        canvas.drawCircle(cx, cy, sizePx * 0.055f, paint)
        bitmap
    }
}

internal fun cachedPinBitmap(
    pinColor: Int,
    borderColor: Int,
    glyphColor: Int,
    shadowColor: Int,
    widthPx: Int,
    heightPx: Int,
    glyph: PinGlyph,
    showGroundShadow: Boolean
): Bitmap {
    val key = "pin:$pinColor:$borderColor:$glyphColor:$shadowColor:$widthPx:$heightPx:$glyph:$showGroundShadow"
    return markerBitmapCache.computeIfAbsent(key) {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val cx = widthPx / 2f
        val strokeWidth = (widthPx * 0.075f).coerceAtLeast(2f)
        val headRadius = widthPx * 0.42f
        val headCy = headRadius + strokeWidth
        val tipY = heightPx - (if (showGroundShadow) widthPx * 0.10f else strokeWidth)

        if (showGroundShadow) {
            paint.style = Paint.Style.FILL
            paint.color = shadowColor
            canvas.drawOval(
                RectF(cx - widthPx * 0.26f, tipY - widthPx * 0.05f, cx + widthPx * 0.26f, heightPx.toFloat()),
                paint
            )
        }

        // Hình giọt nước (teardrop pin) cho trạm / điểm mốc
        val pinPath = Path().apply {
            val arcRect = RectF(cx - headRadius, headCy - headRadius, cx + headRadius, headCy + headRadius)
            arcTo(arcRect, 152f, 236f, true)
            lineTo(cx, tipY)
            close()
        }

        paint.style = Paint.Style.FILL
        paint.color = pinColor
        canvas.drawPath(pinPath, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = strokeWidth
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = borderColor
        canvas.drawPath(pinPath, paint)

        // Biểu tượng bên trong đầu ghim
        paint.style = Paint.Style.FILL
        paint.color = glyphColor
        when (glyph) {
            PinGlyph.BUS -> drawBusGlyph(canvas, cx, headCy, headRadius * 0.56f, glyphColor, pinColor)
            PinGlyph.ORIGIN -> {
                canvas.drawCircle(cx, headCy, headRadius * 0.36f, paint)
                paint.color = pinColor
                canvas.drawCircle(cx, headCy, headRadius * 0.16f, paint)
            }
            PinGlyph.TRANSFER -> drawTransferGlyph(canvas, cx, headCy, headRadius * 0.52f, glyphColor)
            PinGlyph.ALIGHT -> {
                val half = headRadius * 0.30f
                canvas.drawRoundRect(
                    RectF(cx - half, headCy - half, cx + half, headCy + half),
                    half * 0.35f,
                    half * 0.35f,
                    paint
                )
            }
            PinGlyph.DESTINATION -> drawFlagGlyph(canvas, cx, headCy, headRadius * 0.50f, glyphColor)
        }
        bitmap
    }
}

private fun drawBusGlyph(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    r: Float,
    fgColor: Int,
    bgColor: Int
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = fgColor
    }
    val left = cx - r * 0.78f
    val right = cx + r * 0.78f
    val top = cy - r * 0.85f
    val bottom = cy + r * 0.65f
    val corner = r * 0.28f

    // Thân xe buýt
    canvas.drawRoundRect(RectF(left, top, right, bottom), corner, corner, paint)

    // Hai bánh xe nhỏ phía dưới
    val wheelW = r * 0.28f
    val wheelH = r * 0.24f
    canvas.drawRoundRect(
        RectF(left + r * 0.14f, bottom - wheelH * 0.3f, left + r * 0.14f + wheelW, bottom + wheelH * 0.7f),
        wheelW * 0.35f,
        wheelW * 0.35f,
        paint
    )
    canvas.drawRoundRect(
        RectF(right - r * 0.14f - wheelW, bottom - wheelH * 0.3f, right - r * 0.14f, bottom + wheelH * 0.7f),
        wheelW * 0.35f,
        wheelW * 0.35f,
        paint
    )

    // Kính chắn gió
    paint.color = bgColor
    canvas.drawRoundRect(
        RectF(left + r * 0.20f, top + r * 0.24f, right - r * 0.20f, top + r * 0.86f),
        r * 0.12f,
        r * 0.12f,
        paint
    )

    // Hai đèn trước
    val lampY = bottom - r * 0.28f
    val lampR = r * 0.13f
    canvas.drawCircle(left + r * 0.34f, lampY, lampR, paint)
    canvas.drawCircle(right - r * 0.34f, lampY, lampR, paint)
}

private fun drawTransferGlyph(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (r * 0.24f).coerceAtLeast(1.8f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        this.color = color
    }
    val yTop = cy - r * 0.32f
    val yBot = cy + r * 0.32f
    val dx = r * 0.65f
    val head = r * 0.28f
    // Mũi tên sang phải (trên)
    canvas.drawLine(cx - dx, yTop, cx + dx, yTop, paint)
    canvas.drawLine(cx + dx - head, yTop - head, cx + dx, yTop, paint)
    canvas.drawLine(cx + dx - head, yTop + head, cx + dx, yTop, paint)
    // Mũi tên sang trái (dưới)
    canvas.drawLine(cx + dx, yBot, cx - dx, yBot, paint)
    canvas.drawLine(cx - dx + head, yBot - head, cx - dx, yBot, paint)
    canvas.drawLine(cx - dx + head, yBot + head, cx - dx, yBot, paint)
}

private fun drawFlagGlyph(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
    }
    val poleX = cx - r * 0.42f
    val topY = cy - r * 0.72f
    val bottomY = cy + r * 0.75f
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = (r * 0.24f).coerceAtLeast(1.8f)
    paint.strokeCap = Paint.Cap.ROUND
    canvas.drawLine(poleX, topY, poleX, bottomY, paint)

    paint.style = Paint.Style.FILL
    val flagPath = Path().apply {
        moveTo(poleX, topY)
        lineTo(cx + r * 0.68f, topY + r * 0.36f)
        lineTo(poleX, topY + r * 0.78f)
        close()
    }
    canvas.drawPath(flagPath, paint)
}
