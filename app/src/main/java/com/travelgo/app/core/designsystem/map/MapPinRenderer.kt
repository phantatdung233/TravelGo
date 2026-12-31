package com.travelgo.app.core.designsystem.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.LruCache
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val MOVING_BUS_CACHE_MAX_KB = 2 * 1024

// Static pin/GPS bitmaps stay in a small dedicated cache so quantized moving-bus bitmaps never evict them.
private val staticMarkerBitmapCache = ConcurrentHashMap<String, Bitmap>()

private val movingBusBitmapCache = object : LruCache<String, Bitmap>(MOVING_BUS_CACHE_MAX_KB) {
    override fun sizeOf(key: String, value: Bitmap): Int =
        (value.allocationByteCount / 1024).coerceAtLeast(1)
}

internal fun movingBusBitmapCacheSizeKb(): Int = movingBusBitmapCache.size()

internal fun movingBusBitmapCacheMaxSizeKb(): Int = movingBusBitmapCache.maxSize()

internal fun staticMarkerBitmapCacheSize(): Int = staticMarkerBitmapCache.size

internal enum class PinGlyph { BUS, ORIGIN, TRANSFER, ALIGHT, DESTINATION }

internal fun cachedGpsLocationBitmap(
    haloColor: Int,
    haloStrokeColor: Int,
    ringColor: Int,
    coreColor: Int,
    shadowColor: Int,
    sizePx: Int
): Bitmap {
    val key = "gps-person:$haloColor:$haloStrokeColor:$ringColor:$coreColor:$shadowColor:$sizePx"
    return staticMarkerBitmapCache.computeIfAbsent(key) {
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
        paint.strokeWidth = (sizePx * 0.03f).coerceAtLeast(1.5f)
        paint.color = haloStrokeColor
        canvas.drawCircle(cx, cy, sizePx * 0.45f, paint)

        // Bóng đổ mềm giúp biểu tượng nổi bật trên nền bản đồ
        val ringRadius = sizePx * 0.31f
        paint.style = Paint.Style.FILL
        paint.color = shadowColor
        canvas.drawCircle(cx, cy + (sizePx * 0.03f).coerceAtLeast(1.5f), ringRadius, paint)

        // Viền trắng tách biệt với nền đường và trạm xe buýt
        paint.color = ringColor
        canvas.drawCircle(cx, cy, ringRadius, paint)

        // Huy hiệu tròn xanh nổi bật cho vị trí của tôi
        val coreRadius = sizePx * 0.255f
        paint.color = coreColor
        canvas.drawCircle(cx, cy, coreRadius, paint)

        // Hình con người đứng gọn gàng, rõ nét ở trung tâm
        drawPersonGlyph(canvas, cx, cy, coreRadius, ringColor)
        bitmap
    }
}

private fun drawPersonGlyph(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    r: Float,
    color: Int
) {
    val u = r * 0.78f
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = color
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        this.color = color
    }

    // Đầu
    canvas.drawCircle(cx, cy - u * 0.62f, u * 0.25f, fillPaint)

    // Vai và thân trên bo tròn
    strokePaint.strokeWidth = (u * 0.16f).coerceAtLeast(1.5f)
    canvas.drawLine(cx - u * 0.28f, cy - u * 0.16f, cx + u * 0.28f, cy - u * 0.16f, strokePaint)
    canvas.drawRoundRect(
        RectF(cx - u * 0.23f, cy - u * 0.22f, cx + u * 0.23f, cy + u * 0.34f),
        u * 0.16f,
        u * 0.16f,
        fillPaint
    )

    // Hai cánh tay buông tự nhiên
    strokePaint.strokeWidth = (u * 0.145f).coerceAtLeast(1.4f)
    canvas.drawLine(cx - u * 0.28f, cy - u * 0.15f, cx - u * 0.44f, cy + u * 0.22f, strokePaint)
    canvas.drawLine(cx + u * 0.28f, cy - u * 0.15f, cx + u * 0.44f, cy + u * 0.22f, strokePaint)

    // Hai chân tách rõ tạo dáng đứng thân thiện
    strokePaint.strokeWidth = (u * 0.165f).coerceAtLeast(1.5f)
    canvas.drawLine(cx - u * 0.155f, cy + u * 0.28f, cx - u * 0.165f, cy + u * 0.72f, strokePaint)
    canvas.drawLine(cx + u * 0.155f, cy + u * 0.28f, cx + u * 0.165f, cy + u * 0.72f, strokePaint)
}

internal fun cachedIntermediateStopBitmap(
    fillColor: Int,
    borderColor: Int,
    sizePx: Int
): Bitmap {
    val key = "stop-dot:$fillColor:$borderColor:$sizePx"
    return staticMarkerBitmapCache.computeIfAbsent(key) {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val strokeWidth = (sizePx * 0.22f).coerceAtLeast(2.5f)
        val radius = (sizePx / 2f) - strokeWidth / 2f - 0.5f

        paint.style = Paint.Style.FILL
        paint.color = fillColor
        canvas.drawCircle(cx, cy, radius, paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = strokeWidth
        paint.color = borderColor
        canvas.drawCircle(cx, cy, radius, paint)
        bitmap
    }
}

private fun quantizeBearingDegrees(bearingDegrees: Float): Int {
    if (!bearingDegrees.isFinite()) return 0
    val normalized = ((bearingDegrees % 360f) + 360f) % 360f
    return ((normalized / 5f).roundToInt() * 5) % 360
}

private fun buildUnifiedBadgePath(
    cx: Float,
    cy: Float,
    circleRadius: Float,
    pointerPath: Path,
    bearingAngle: Float
): Path {
    val circlePath = Path().apply {
        addCircle(cx, cy, circleRadius, Path.Direction.CW)
    }
    val rotatedPointer = Path(pointerPath).apply {
        val matrix = Matrix()
        matrix.setRotate(bearingAngle, cx, cy)
        transform(matrix)
    }
    return Path().apply {
        op(circlePath, rotatedPointer, Path.Op.UNION)
    }
}

internal fun cachedMovingBusBitmap(
    fillColor: Int,
    borderColor: Int,
    glyphColor: Int,
    shadowColor: Int,
    bearingDegrees: Float,
    sizePx: Int
): Bitmap {
    val quantizedBearing = quantizeBearingDegrees(bearingDegrees)
    val key = "moving-bus:$fillColor:$borderColor:$glyphColor:$shadowColor:$quantizedBearing:$sizePx"
    movingBusBitmapCache.get(key)?.let { return it }

    val rendered = renderMovingBusBitmap(
        fillColor = fillColor,
        borderColor = borderColor,
        glyphColor = glyphColor,
        shadowColor = shadowColor,
        quantizedBearing = quantizedBearing,
        sizePx = sizePx
    )
    synchronized(movingBusBitmapCache) {
        movingBusBitmapCache.get(key)?.let { return it }
        movingBusBitmapCache.put(key, rendered)
        return rendered
    }
}

private fun renderMovingBusBitmap(
    fillColor: Int,
    borderColor: Int,
    glyphColor: Int,
    shadowColor: Int,
    quantizedBearing: Int,
    sizePx: Int
): Bitmap {
    val safeSize = sizePx.coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    val cx = safeSize / 2f
    val cy = safeSize / 2f
    val innerRadius = safeSize * 0.27f
    val borderWidth = (safeSize * 0.05f).coerceAtLeast(1.8f)
    val outerRadius = innerRadius + borderWidth
    val shadowDy = (safeSize * 0.022f).coerceAtLeast(1f)

    // Mũi tên chỉ hướng gốc quay lên Bắc (0°), sau đó xoay theo chiều kim đồng hồ theo góc phương vị.
    val tipInnerY = cy - safeSize * 0.415f
    val baseY = cy - safeSize * 0.22f
    val baseHalfWidth = safeSize * 0.145f
    val innerPointerPath = Path().apply {
        moveTo(cx, tipInnerY)
        lineTo(cx + baseHalfWidth, baseY)
        lineTo(cx - baseHalfWidth, baseY)
        close()
    }

    // Mũi tên viền ngoài mở rộng đều borderWidth dọc 2 cạnh với đầu bo tròn (Minkowski offset).
    val dx = baseHalfWidth
    val dy = baseY - tipInnerY
    val sideLen = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
    val nx = dy / sideLen
    val ny = -dx / sideLen
    val leftNormalDeg = Math.toDegrees(atan2(ny.toDouble(), (-nx).toDouble())).toFloat()
    val rightNormalDeg = Math.toDegrees(atan2(ny.toDouble(), nx.toDouble())).toFloat()
    val tipSweepDeg = ((rightNormalDeg - leftNormalDeg) % 360f + 360f) % 360f
    val tipArcRect = RectF(
        cx - borderWidth,
        tipInnerY - borderWidth,
        cx + borderWidth,
        tipInnerY + borderWidth
    )
    val outerPointerPath = Path().apply {
        moveTo(cx - dx - nx * borderWidth, baseY + ny * borderWidth)
        arcTo(tipArcRect, leftNormalDeg, tipSweepDeg)
        lineTo(cx + dx + nx * borderWidth, baseY + ny * borderWidth)
        lineTo(cx, cy)
        close()
    }

    val bearingAngle = quantizedBearing.toFloat()
    val outerSilhouette = buildUnifiedBadgePath(cx, cy, outerRadius, outerPointerPath, bearingAngle)
    val innerSilhouette = buildUnifiedBadgePath(cx, cy, innerRadius, innerPointerPath, bearingAngle)

    // 1. Bóng đổ mềm 1 lượt duy nhất trên đường bao hợp nhất (không chồng alpha tạo vệt đậm)
    canvas.save()
    canvas.translate(0f, shadowDy)
    paint.color = shadowColor
    canvas.drawPath(outerSilhouette, paint)
    canvas.restore()

    // 2. Viền trắng sắc nét 1 lượt duy nhất bao quanh vòng tròn và mũi tên chỉ hướng
    paint.color = borderColor
    canvas.drawPath(outerSilhouette, paint)

    // 3. Nền màu theo chiều tuyến (xanh dương / vàng) và thân mũi tên liền mạch
    paint.color = fillColor
    canvas.drawPath(innerSilhouette, paint)

    // 4. Biểu tượng xe buýt đặt thẳng đứng ở tâm (không xoay theo góc đường)
    drawBusGlyph(
        canvas = canvas,
        cx = cx,
        cy = cy,
        r = innerRadius * 0.62f,
        fgColor = glyphColor,
        bgColor = fillColor
    )
    return bitmap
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
    return staticMarkerBitmapCache.computeIfAbsent(key) {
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
