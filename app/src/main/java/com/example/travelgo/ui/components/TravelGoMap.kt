package com.example.travelgo.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.travelgo.domain.computeCameraBounds
import com.example.travelgo.domain.model.LatLng
import com.example.travelgo.ui.theme.Spacing
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.MapTileProviderBase
import org.osmdroid.tileprovider.tilesource.TileSourcePolicy
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

private val osmdroidConfigured = AtomicBoolean(false)
private val markerBitmapCache = ConcurrentHashMap<String, Bitmap>()
private const val TILE_FAILURE_THRESHOLD = 6
private const val TILE_CACHE_SCHEMA_VERSION = 2

/**
 * Nguồn tile OpenStreetMap tuân thủ OSM Tile Usage Policy nhưng KHÔNG gắn
 * `FLAG_USER_AGENT_NORMALIZED`, tránh việc osmdroid tự ghi đè User-Agent sang
 * `com.example.travelgo/1.0` (bị Varnish của OSM chặn trả ảnh "Access blocked").
 */
internal val TRAVELGO_OSM_TILE_SOURCE = XYTileSource(
    "TravelGoOSM",
    0,
    19,
    256,
    ".png",
    arrayOf("https://tile.openstreetmap.org/"),
    "© OpenStreetMap contributors",
    TileSourcePolicy(
        2,
        TileSourcePolicy.FLAG_NO_BULK or
            TileSourcePolicy.FLAG_NO_PREVENTIVE or
            TileSourcePolicy.FLAG_USER_AGENT_MEANINGFUL
    )
)

/**
 * Cho biết màn hình chứa bản đồ có đang hiển thị ở tab hiện tại hay không.
 * Khi tab chuyển sang nền, `MapView` tạm dừng và ẩn (`View.GONE`) thay vì bị huỷ và tạo lại,
 * loại bỏ khựng UI thread mỗi lần đổi tab.
 */
val LocalTabActive = compositionLocalOf { true }

internal fun ensureOsmdroidConfigured(context: Context) {
    if (!osmdroidConfigured.compareAndSet(false, true)) return
    val appContext = context.applicationContext ?: context
    val base = File(appContext.cacheDir, "osmdroid").apply { mkdirs() }
    val tiles = File(base, "tiles").apply { mkdirs() }
    val versionName = try {
        appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName ?: "1.0"
    } catch (_: Exception) {
        "1.0"
    }
    val prefs = try {
        appContext.getSharedPreferences("osmdroid-config", Context.MODE_PRIVATE)
    } catch (_: Exception) {
        null
    }
    val config = Configuration.getInstance()
    if (prefs != null) {
        try {
            config.load(appContext, prefs)
        } catch (_: Exception) {
            // An toàn cho môi trường Robolectric tối giản.
        }
        val cachedSchema = prefs.getInt("travelgo_tile_cache_version", 0)
        if (cachedSchema < TILE_CACHE_SCHEMA_VERSION) {
            // Xoá cache SQLite cũ có thể đã lưu các tile "Access blocked" từ bản trước.
            listOf("cache.db", "cache.db-journal", "cache.db-wal", "cache.db-shm").forEach { name ->
                File(tiles, name).delete()
                File(File(appContext.filesDir, "osmdroid/tiles"), name).delete()
            }
            prefs.edit().putInt("travelgo_tile_cache_version", TILE_CACHE_SCHEMA_VERSION).apply()
        }
    }
    config.userAgentValue = "TravelGo/$versionName (Android; github.com/phantatdung233/TravelGo)"
    config.osmdroidBasePath = base
    config.osmdroidTileCache = tiles
    config.tileDownloadMaxQueueSize = 64
    config.tileFileSystemMaxQueueSize = 64
    config.cacheMapTileCount = 16
    if (prefs != null) {
        try {
            config.save(appContext, prefs)
        } catch (_: Exception) {
            // An toàn cho môi trường Robolectric tối giản.
        }
    }
}

private enum class PinGlyph { BUS, ORIGIN, TRANSFER, ALIGHT, DESTINATION }

private fun cachedGpsLocationBitmap(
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

private fun cachedPinBitmap(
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

enum class MapMode { Preview, Full }
enum class MapLineRole { Primary, Secondary, Walking }
data class MapPolyline(
    val points: List<LatLng>,
    val role: MapLineRole = MapLineRole.Primary,
    val dashed: Boolean = false
)

enum class MapMarkerRole { Primary, Secondary, Tertiary, Error, Neutral }
data class MapMarker(
    val point: LatLng,
    val role: MapMarkerRole = MapMarkerRole.Primary,
    val label: String? = null
)

@Composable
fun TravelGoMap(
    points: List<LatLng> = emptyList(),
    polylines: List<MapPolyline> = emptyList(),
    styledMarkers: List<MapMarker> = emptyList(),
    myLocation: LatLng? = null,
    mode: MapMode = MapMode.Full,
    onTap: (LatLng) -> Unit = {},
    modifier: Modifier = Modifier,
    offline: Boolean = false,
    locationRequest: Int = 0,
    retryTrigger: Int = 0,
    onTileError: (Boolean) -> Unit = {},
    previewCenter: LatLng? = null,
    tileErrorMessage: String? = null,
    cameraPoints: List<LatLng> = points,
    highlightedIndex: Int = -1,
    onPointClick: ((Int) -> Unit)? = null,
    initialCenter: LatLng? = null,
    initialZoom: Double = 12.0,
    onCenterChanged: ((LatLng) -> Unit)? = null,
    attributionAlignment: Alignment = Alignment.BottomStart,
    attributionBottomPadding: androidx.compose.ui.unit.Dp = Spacing.xs
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val density = LocalDensity.current.density
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val isTabActive = LocalTabActive.current
    val colors = MaterialTheme.colorScheme
    val latestPointClick by rememberUpdatedState(onPointClick)
    val latestTap by rememberUpdatedState(onTap)
    val latestTileError by rememberUpdatedState(onTileError)
    val latestCenterChanged by rememberUpdatedState(onCenterChanged)
    val latestOffline by rememberUpdatedState(offline)
    var latitude by rememberSaveable { mutableDoubleStateOf(initialCenter?.latitude ?: 10.7769) }
    var longitude by rememberSaveable { mutableDoubleStateOf(initialCenter?.longitude ?: 106.7009) }
    var zoom by rememberSaveable { mutableDoubleStateOf(initialZoom) }
    var fittedPoints by rememberSaveable { mutableStateOf("") }
    var locatedOnce by rememberSaveable { mutableStateOf(false) }
    var userInteracted by rememberSaveable { mutableStateOf(false) }
    var handledLocationRequest by rememberSaveable { mutableIntStateOf(0) }
    var handledRetryTrigger by rememberSaveable { mutableIntStateOf(0) }
    var previousOffline by remember { mutableStateOf(offline) }
    val map = remember(context) {
        ensureOsmdroidConfigured(context)
        MapView(context).apply {
            setTileSource(TRAVELGO_OSM_TILE_SOURCE)
            isTilesScaledToDpi = true
            isHorizontalMapRepetitionEnabled = false
            isVerticalMapRepetitionEnabled = false
            minZoomLevel = 10.0
            maxZoomLevel = 19.0
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(zoom)
            controller.setCenter(GeoPoint(latitude, longitude))
            addMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean {
                    val center = mapCenter
                    latitude = center.latitude
                    longitude = center.longitude
                    latestCenterChanged?.invoke(LatLng(center.latitude, center.longitude))
                    return false
                }
                override fun onZoom(event: ZoomEvent?): Boolean {
                    zoom = zoomLevelDouble
                    val center = mapCenter
                    latestCenterChanged?.invoke(LatLng(center.latitude, center.longitude))
                    return false
                }
            })
        }
    }

    DisposableEffect(map, lifecycle) {
        var anySucceeded = false
        var consecutiveFailures = 0
        val handler = Handler(Looper.getMainLooper()) { message ->
            when (message.what) {
                MapTileProviderBase.MAPTILE_SUCCESS_ID -> {
                    anySucceeded = true
                    consecutiveFailures = 0
                    latestTileError(false)
                }
                MapTileProviderBase.MAPTILE_FAIL_ID -> {
                    if (latestOffline) {
                        latestTileError(true)
                    } else {
                        consecutiveFailures++
                        if (!anySucceeded && consecutiveFailures >= TILE_FAILURE_THRESHOLD) {
                            latestTileError(true)
                        }
                    }
                }
            }
            false
        }
        map.tileProvider.tileRequestCompleteHandlers.add(handler)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> map.onResume()
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            map.tileProvider.tileRequestCompleteHandlers.remove(handler)
            handler.removeCallbacksAndMessages(null)
            map.onPause()
            map.onDetach()
        }
    }

    LaunchedEffect(map, isTabActive) {
        map.visibility = if (isTabActive) View.VISIBLE else View.GONE
        if (isTabActive) {
            map.onResume()
            map.invalidate()
        } else {
            map.onPause()
        }
    }

    LaunchedEffect(map, mode) {
        map.setMultiTouchControls(mode == MapMode.Full)
        map.setOnTouchListener { _, event ->
            if (mode == MapMode.Full && event.actionMasked == MotionEvent.ACTION_DOWN) {
                userInteracted = true
            }
            mode == MapMode.Preview
        }
    }

    LaunchedEffect(map, offline, colors) {
        map.setBackgroundColor(colors.surfaceContainerLow.toArgb())
        map.overlayManager.tilesOverlay.apply {
            loadingBackgroundColor = colors.surfaceContainerLow.toArgb()
            loadingLineColor = colors.surfaceContainer.toArgb()
            isEnabled = true
        }
        map.setUseDataConnection(!offline)
        if (previousOffline && !offline) {
            map.tileProvider.clearTileCache()
        }
        previousOffline = offline
        map.invalidate()
    }

    LaunchedEffect(map, retryTrigger, offline) {
        if (retryTrigger > handledRetryTrigger) {
            handledRetryTrigger = retryTrigger
            if (!offline) {
                map.overlayManager.tilesOverlay.isEnabled = true
                map.setUseDataConnection(true)
                map.tileProvider.clearTileCache()
                map.invalidate()
            }
        }
    }

    val locationMarker = remember(map) {
        Marker(map).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            isEnabled = false
        }
    }

    val stopPinWidthPx = (28 * density).roundToInt().coerceAtLeast(1)
    val stopPinHeightPx = (35 * density).roundToInt().coerceAtLeast(1)
    val selectedPinWidthPx = (38 * density).roundToInt().coerceAtLeast(1)
    val selectedPinHeightPx = (48 * density).roundToInt().coerceAtLeast(1)
    val routePinWidthPx = (30 * density).roundToInt().coerceAtLeast(1)
    val routePinHeightPx = (38 * density).roundToInt().coerceAtLeast(1)
    val gpsPuckSizePx = (42 * density).roundToInt().coerceAtLeast(1)

    val borderArgb = colors.surfaceContainerLowest.toArgb()
    val shadowArgb = colors.onSurface.copy(alpha = 0.24f).toArgb()

    val roleIcons = remember(resources, routePinWidthPx, routePinHeightPx, colors) {
        mapOf(
            MapMarkerRole.Primary to BitmapDrawable(
                resources,
                cachedPinBitmap(
                    pinColor = colors.primary.toArgb(),
                    borderColor = borderArgb,
                    glyphColor = colors.onPrimary.toArgb(),
                    shadowColor = shadowArgb,
                    widthPx = routePinWidthPx,
                    heightPx = routePinHeightPx,
                    glyph = PinGlyph.BUS,
                    showGroundShadow = false
                )
            ),
            MapMarkerRole.Secondary to BitmapDrawable(
                resources,
                cachedPinBitmap(
                    pinColor = colors.secondary.toArgb(),
                    borderColor = borderArgb,
                    glyphColor = colors.onSecondary.toArgb(),
                    shadowColor = shadowArgb,
                    widthPx = routePinWidthPx,
                    heightPx = routePinHeightPx,
                    glyph = PinGlyph.ORIGIN,
                    showGroundShadow = false
                )
            ),
            MapMarkerRole.Tertiary to BitmapDrawable(
                resources,
                cachedPinBitmap(
                    pinColor = colors.tertiary.toArgb(),
                    borderColor = borderArgb,
                    glyphColor = colors.onTertiary.toArgb(),
                    shadowColor = shadowArgb,
                    widthPx = routePinWidthPx,
                    heightPx = routePinHeightPx,
                    glyph = PinGlyph.TRANSFER,
                    showGroundShadow = false
                )
            ),
            MapMarkerRole.Error to BitmapDrawable(
                resources,
                cachedPinBitmap(
                    pinColor = colors.error.toArgb(),
                    borderColor = borderArgb,
                    glyphColor = colors.onError.toArgb(),
                    shadowColor = shadowArgb,
                    widthPx = routePinWidthPx,
                    heightPx = routePinHeightPx,
                    glyph = PinGlyph.ALIGHT,
                    showGroundShadow = false
                )
            ),
            MapMarkerRole.Neutral to BitmapDrawable(
                resources,
                cachedPinBitmap(
                    pinColor = colors.onSurface.toArgb(),
                    borderColor = borderArgb,
                    glyphColor = colors.surface.toArgb(),
                    shadowColor = shadowArgb,
                    widthPx = routePinWidthPx,
                    heightPx = routePinHeightPx,
                    glyph = PinGlyph.DESTINATION,
                    showGroundShadow = false
                )
            )
        )
    }
    val busStopIcon = remember(resources, stopPinWidthPx, stopPinHeightPx, colors) {
        BitmapDrawable(
            resources,
            cachedPinBitmap(
                pinColor = colors.primary.toArgb(),
                borderColor = borderArgb,
                glyphColor = colors.onPrimary.toArgb(),
                shadowColor = shadowArgb,
                widthPx = stopPinWidthPx,
                heightPx = stopPinHeightPx,
                glyph = PinGlyph.BUS,
                showGroundShadow = false
            )
        )
    }
    val selectedStopIcon = remember(resources, selectedPinWidthPx, selectedPinHeightPx, colors) {
        BitmapDrawable(
            resources,
            cachedPinBitmap(
                pinColor = colors.tertiary.toArgb(),
                borderColor = borderArgb,
                glyphColor = colors.onTertiary.toArgb(),
                shadowColor = shadowArgb,
                widthPx = selectedPinWidthPx,
                heightPx = selectedPinHeightPx,
                glyph = PinGlyph.BUS,
                showGroundShadow = true
            )
        )
    }
    val gpsLocationIcon = remember(resources, gpsPuckSizePx, colors) {
        BitmapDrawable(
            resources,
            cachedGpsLocationBitmap(
                haloColor = colors.primary.copy(alpha = 0.22f).toArgb(),
                haloStrokeColor = colors.primary.copy(alpha = 0.45f).toArgb(),
                ringColor = borderArgb,
                coreColor = colors.primary.toArgb(),
                sizePx = gpsPuckSizePx
            )
        )
    }
    val icon = busStopIcon
    val clickable = onPointClick != null
    val markers = remember(map, points, icon, clickable) {
        points.mapIndexed { index, point ->
            Marker(map).apply {
                position = GeoPoint(point.latitude, point.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                this.icon = icon
                if (clickable) setOnMarkerClickListener { _, _ ->
                    latestPointClick?.invoke(index)
                    true
                }
            }
        }
    }
    val styledMarkerOverlays = remember(map, styledMarkers, roleIcons) {
        styledMarkers.map { item ->
            Marker(map).apply {
                position = GeoPoint(item.point.latitude, item.point.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                this.icon = roleIcons[item.role]
                title = item.label
                setOnMarkerClickListener { _, _ -> false }
            }
        }
    }

    DisposableEffect(map, markers, styledMarkerOverlays, polylines, colors, gpsLocationIcon) {
        map.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(point: GeoPoint): Boolean {
                latestTap(LatLng(point.latitude, point.longitude))
                return true
            }
            override fun longPressHelper(point: GeoPoint): Boolean = false
        }))
        polylines.forEach { line ->
            map.overlays.add(Polyline(map).apply {
                setPoints(line.points.map { GeoPoint(it.latitude, it.longitude) })
                outlinePaint.color = when (line.role) {
                    MapLineRole.Primary -> colors.primary
                    MapLineRole.Secondary -> colors.secondary
                    MapLineRole.Walking -> colors.tertiary
                }.toArgb()
                outlinePaint.strokeWidth = 4 * density
                if (line.dashed) outlinePaint.pathEffect = android.graphics.DashPathEffect(
                    floatArrayOf(10 * density, 6 * density), 0f
                )
            })
        }
        map.overlays.addAll(markers)
        map.overlays.addAll(styledMarkerOverlays)
        locationMarker.icon = gpsLocationIcon
        locationMarker.setOnMarkerClickListener { _, _ -> false }
        map.overlays.add(locationMarker)
        map.invalidate()
        onDispose { map.overlays.clear() }
    }

    // Keep the selected marker above overlapping stops without rebuilding overlays.
    DisposableEffect(map, markers, polylines, highlightedIndex, selectedStopIcon) {
        val selected = markers.getOrNull(highlightedIndex)
        val original = selected?.let { map.overlays.indexOf(it) } ?: -1
        if (selected != null && original >= 0) {
            selected.icon = selectedStopIcon
            map.overlays.removeAt(original)
            map.overlays.add(selected)
            map.invalidate()
        }
        onDispose {
            if (selected != null && original >= 0 && map.overlays.remove(selected)) {
                selected.icon = icon
                map.overlays.add(original, selected)
                map.invalidate()
            }
        }
    }

    LaunchedEffect(map, myLocation) {
        locationMarker.isEnabled = myLocation != null
        if (myLocation != null) {
            locationMarker.position = GeoPoint(myLocation.latitude, myLocation.longitude)
        } else {
            locationMarker.closeInfoWindow()
        }
        map.invalidate()
    }

    LaunchedEffect(map, cameraPoints) {
        val signature = cameraPoints.joinToString { it.latitude.toString() + "," + it.longitude }
        if (signature != fittedPoints) {
            fittedPoints = signature
            computeCameraBounds(cameraPoints)?.let { bounds ->
                map.doOnLayout {
                    if (bounds.fixedZoom != null) {
                        map.controller.setZoom(bounds.fixedZoom)
                        map.controller.setCenter(GeoPoint(bounds.center.latitude, bounds.center.longitude))
                    } else {
                        map.zoomToBoundingBox(
                            BoundingBox(
                                (bounds.north + 0.000001).coerceAtMost(90.0), bounds.east,
                                (bounds.south - 0.000001).coerceAtLeast(-90.0), bounds.west
                            ), false, (32 * density).roundToInt(), 18.0, null
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(map, highlightedIndex, points.getOrNull(highlightedIndex)) {
        points.getOrNull(highlightedIndex)?.let {
            map.controller.setZoom(16.5)
            map.controller.setCenter(GeoPoint(it.latitude, it.longitude))
        }
    }

    LaunchedEffect(map, myLocation, locationRequest) {
        val point = myLocation
        if (point != null && ((!locatedOnce && !userInteracted && cameraPoints.isEmpty() && initialCenter == null) ||
                locationRequest > handledLocationRequest)) {
            locatedOnce = true
            handledLocationRequest = locationRequest
            map.controller.setZoom(16.0)
            map.controller.setCenter(GeoPoint(point.latitude, point.longitude))
        }
    }

    LaunchedEffect(map, mode, previewCenter) {
        if (mode == MapMode.Preview && previewCenter != null) {
            map.controller.setCenter(GeoPoint(previewCenter.latitude, previewCenter.longitude))
        }
    }

    Box(modifier) {
        AndroidView(factory = { map }, modifier = Modifier.fillMaxSize())
        if (tileErrorMessage != null) {
            Box(
                Modifier.matchParentSize().background(colors.surfaceContainerLow),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    tileErrorMessage,
                    Modifier.padding(Spacing.md),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
        }
        if (mode == MapMode.Preview) {
            Box(Modifier.matchParentSize().pointerInput(map) {
                detectTapGestures { offset ->
                    userInteracted = true
                    val point = map.projection.fromPixels(offset.x.toInt(), offset.y.toInt())
                    latestTap(LatLng(point.latitude, point.longitude))
                }
            })
        }
        Surface(
            modifier = Modifier
                .align(attributionAlignment)
                .padding(horizontal = Spacing.sm, vertical = attributionBottomPadding),
            shape = MaterialTheme.shapes.medium,
            color = colors.surfaceContainerLowest,
            border = BorderStroke(1.dp, colors.outlineVariant)
        ) {
            Text(
                "© OpenStreetMap contributors",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = Spacing.xs, vertical = Spacing.xxs)
                    .clickable {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.openstreetmap.org/copyright")))
                    }
            )
        }
    }
}
