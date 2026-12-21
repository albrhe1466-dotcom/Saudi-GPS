package com.example.auto

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Surface
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import com.example.data.saudi.SaudiAtlasData
import com.example.engine.TileCacheManager
import com.example.model.*
import kotlin.math.*

internal fun selectCarMapLayer(realisticModeEnabled: Boolean): MapLayer =
    if (realisticModeEnabled) MapLayer.SATELLITE else MapLayer.STANDARD

internal fun computeCarSpeedDisplay(
    speedKmh: Float,
    unit: DistanceUnit,
    language: AppLanguage
): Pair<Int, String> {
    val raw = if (unit == DistanceUnit.MILES) speedKmh * 0.621371f else speedKmh
    val value = raw.roundToInt().coerceAtLeast(0)
    val unitLabel = when (unit) {
        DistanceUnit.MILES -> if (language == AppLanguage.ARABIC) "ميل/س" else "mph"
        DistanceUnit.KILOMETERS -> if (language == AppLanguage.ARABIC) "كم/س" else "km/h"
    }
    return value to unitLabel
}

/**
 * Hardware-accelerated Android Auto `SurfaceCallback` map renderer.
 *
 * - Mirrors Phone Settings' Realistic Satellite Mode automatically on Android Auto (with instant
 *   offline street fallback when satellite tiles aren't cached).
 * - Renders a live circular Speedometer safely inside Android Auto's unobstructed `stableArea`.
 * - Works 100% offline using `saudi_offline_pack.pak` + disk tile cache + daylight/night vector grid.
 * - Zero per-frame object allocations in the draw loop using reusable Paint, Path, and RectF buffers.
 */
class SaudiCarMapRenderer(
    private val carContext: CarContext,
    private val tileCacheManager: TileCacheManager,
    private val isOnlineProvider: () -> Boolean
) : SurfaceCallback {

    private var surface: Surface? = null
    private var surfaceWidth = 0
    private var surfaceHeight = 0
    private var visibleArea: Rect? = null
    private var stableArea: Rect? = null

    private var snapshot: CarNavigationSnapshot = SaudiNavigationBridge.snapshot.value
    private var previewPlace: SaudiPlace? = null
    private var followGps: Boolean = true
    private var panCenter: GeoPoint = snapshot.currentLocation
    private var zoomLevel: Double = 15.6

    // Reusable drawing primitives (zero per-frame allocations)
    private val bgPaint = Paint()
    private val gridMajorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 3f }
    private val gridMinorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1.2f }
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val routeCasingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.parseColor("#103F8A")
    }
    private val routeCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val circleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val circleStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val glyphStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 22f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val nightScrimPaint = Paint().apply {
        color = Color.argb(62, 10, 20, 18)
    }
    private val speedShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(72, 0, 0, 0)
    }
    private val speedBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val speedRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
    }
    private val speedValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val speedUnitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    private val routePath = Path()
    private val segPath = Path()
    private val arrowPath = Path()
    private val arrowSidePath = Path()
    private val pinTailPath = Path()
    private val dstRect = RectF()
    private val drawnPoiXs = FloatArray(48)
    private val drawnPoiYs = FloatArray(48)

    private var attached = false

    fun attach() {
        if (attached) return
        attached = true
        runCatching {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
        }
    }

    fun updateSnapshot(newSnapshot: CarNavigationSnapshot) {
        snapshot = newSnapshot
        if (followGps) {
            panCenter = newSnapshot.currentLocation
            if (newSnapshot.isNavigating) {
                zoomLevel = when {
                    newSnapshot.speedKmh > 95f -> 15.8
                    newSnapshot.speedKmh > 60f -> 16.4
                    else -> 17.0
                }
            }
        }
        tileCacheManager.warmLocalBackdrop(
            center = if (followGps) newSnapshot.currentLocation else panCenter,
            allowNetwork = isOnlineProvider(),
            language = newSnapshot.language
        )
        requestRedraw()
    }

    fun setPreviewPin(place: SaudiPlace?) {
        previewPlace = place
        if (place != null) {
            followGps = false
            panCenter = place.location
            zoomLevel = 15.4
        }
        requestRedraw()
    }

    fun zoomBy(delta: Double) {
        zoomLevel = (zoomLevel + delta).coerceIn(6.0, 18.0)
        requestRedraw()
    }

    fun recenter() {
        followGps = true
        previewPlace = null
        panCenter = snapshot.currentLocation
        zoomLevel = if (snapshot.isNavigating) 16.6 else 15.6
        requestRedraw()
    }

    fun isFollowingGps(): Boolean = followGps

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        surface = surfaceContainer.surface
        surfaceWidth = surfaceContainer.width
        surfaceHeight = surfaceContainer.height
        tileCacheManager.warmLocalBackdrop(
            center = if (followGps) snapshot.currentLocation else panCenter,
            allowNetwork = isOnlineProvider(),
            language = snapshot.language
        )
        requestRedraw()
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        this.visibleArea = Rect(visibleArea)
        requestRedraw()
    }

    override fun onStableAreaChanged(stableArea: Rect) {
        this.stableArea = Rect(stableArea)
        requestRedraw()
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        surface = null
        surfaceWidth = 0
        surfaceHeight = 0
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        if (surfaceWidth <= 0 || surfaceHeight <= 0) return
        followGps = false
        val bearingRad = Math.toRadians(currentBearingDeg().toDouble())
        val scale = 2.0.pow(zoomLevel) * 256.0
        val wx = GeoMath.lonToWorldX(panCenter.longitude, zoomLevel)
        val wy = GeoMath.latToWorldY(panCenter.latitude, zoomLevel)
        val cosB = cos(bearingRad)
        val sinB = sin(bearingRad)
        val dx = distanceX.toDouble()
        val dy = distanceY.toDouble()
        val rdx = dx * cosB - dy * sinB
        val rdy = dx * sinB + dy * cosB
        val newWx = wx + rdx / 256.0
        val newWy = wy + rdy / 256.0
        val lon = GeoMath.worldXToLon(newWx, zoomLevel).coerceIn(32.5, 57.5)
        val lat = GeoMath.worldYToLat(newWy, zoomLevel).coerceIn(14.5, 34.0)
        panCenter = GeoPoint(lat, lon)
        requestRedraw()
        @Suppress("UNUSED_VARIABLE")
        val unusedScale = scale
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        if (scaleFactor <= 0.01f) return
        val delta = (ln(scaleFactor.toDouble()) / ln(2.0)).coerceIn(-0.8, 0.8)
        zoomLevel = (zoomLevel + delta).coerceIn(6.0, 18.0)
        requestRedraw()
    }

    override fun onFling(velocityX: Float, velocityY: Float) {
        // Gentle inertial nudge without runaway pan while driving
        onScroll(-velocityX * 0.08f, -velocityY * 0.08f)
    }

    private fun currentBearingDeg(): Float =
        if (followGps && snapshot.isNavigating) snapshot.headingDegrees else 0f

    fun requestRedraw() {
        val activeSurface = surface ?: return
        if (!activeSurface.isValid || surfaceWidth <= 0 || surfaceHeight <= 0) return

        val canvas: Canvas = try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                activeSurface.lockHardwareCanvas()
            } else {
                activeSurface.lockCanvas(null)
            }
        } catch (_: Throwable) {
            try {
                activeSurface.lockCanvas(null)
            } catch (_: Throwable) {
                return
            }
        }

        try {
            drawMapFrame(canvas)
        } finally {
            runCatching { activeSurface.unlockCanvasAndPost(canvas) }
        }
    }

    private fun drawMapFrame(canvas: Canvas) {
        val w = surfaceWidth.toFloat()
        val h = surfaceHeight.toFloat()
        val isDark = carContext.isDarkMode
        val snap = snapshot
        val vis = visibleArea
        val pivotX = if (vis != null && vis.width() > 80) vis.exactCenterX() else w * 0.5f
        val pivotY = if (vis != null && vis.height() > 80) {
            if (snap.isNavigating && followGps) vis.top + vis.height() * 0.72f else vis.exactCenterY()
        } else {
            if (snap.isNavigating && followGps) h * 0.72f else h * 0.5f
        }

        val bearingDeg = currentBearingDeg()
        val cosB = cos(Math.toRadians(-bearingDeg.toDouble()))
        val sinB = sin(Math.toRadians(-bearingDeg.toDouble()))
        val center = if (followGps) snap.currentLocation else panCenter
        val centerWx = GeoMath.lonToWorldX(center.longitude, zoomLevel)
        val centerWy = GeoMath.latToWorldY(center.latitude, zoomLevel)
        val tileSizePx = 320.0

        val isRealistic = snap.realisticModeEnabled
        val highContrastLightText = isDark || isRealistic

        // 1. Base background (mirrors Realistic Satellite Mode when enabled in Phone Settings)
        bgPaint.color = when {
            isRealistic -> Color.parseColor("#1A211C")
            isDark -> Color.parseColor("#182220")
            else -> Color.parseColor("#F3EFE6")
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Helper lambdas for fast zero-alloc Mercator projection
        fun projectX(lat: Double, lon: Double): Float {
            val dx = (GeoMath.lonToWorldX(lon, zoomLevel) - centerWx) * tileSizePx
            val dy = (GeoMath.latToWorldY(lat, zoomLevel) - centerWy) * tileSizePx
            return (pivotX + dx * cosB - dy * sinB).toFloat()
        }

        fun projectY(lat: Double, lon: Double): Float {
            val dx = (GeoMath.lonToWorldX(lon, zoomLevel) - centerWx) * tileSizePx
            val dy = (GeoMath.latToWorldY(lat, zoomLevel) - centerWy) * tileSizePx
            return (pivotY + dx * sinB + dy * cosB).toFloat()
        }

        // 2. Offline daylight vector street grid fallback (visible immediately before tiles arrive)
        drawVectorGrid(canvas, center, highContrastLightText, ::projectX, ::projectY)

        // 3. Map tiles: Realistic Satellite (with offline Standard street fallback) OR Standard street map
        val primaryLayer = selectCarMapLayer(isRealistic)
        val primaryProvider = tileCacheManager.providerForLayer(
            layer = primaryLayer,
            language = snap.language
        )
        val streetFallbackProvider = if (isRealistic) {
            tileCacheManager.providerForLayer(
                layer = MapLayer.STANDARD,
                language = snap.language
            )
        } else null
        val tileZ = floor(zoomLevel).toInt().coerceIn(5, primaryProvider.maxZoom)
        val maxTile = (1 shl tileZ) - 1
        val scaleDiff = 2.0.pow(zoomLevel - tileZ)
        val spanPx = (scaleDiff * tileSizePx).toFloat()
        val anchorX = floor(GeoMath.lonToWorldX(center.longitude, tileZ.toDouble())).toInt()
        val anchorY = floor(GeoMath.latToWorldY(center.latitude, tileZ.toDouble())).toInt()
        val radius = 3
        val allowNet = isOnlineProvider()

        canvas.save()
        canvas.rotate(-bearingDeg, pivotX, pivotY)
        for (dx in -radius..radius) {
            for (dy in -radius..radius) {
                val tx = (anchorX + dx).coerceIn(0, maxTile)
                val ty = (anchorY + dy).coerceIn(0, maxTile)
                val resolved = tileCacheManager.getBestTileOrFallback(
                    provider = primaryProvider,
                    z = tileZ,
                    x = tx,
                    y = ty,
                    allowNetwork = allowNet
                ) ?: streetFallbackProvider?.let { fallbackProvider ->
                    tileCacheManager.getBestTileOrFallback(
                        provider = fallbackProvider,
                        z = tileZ,
                        x = tx,
                        y = ty,
                        allowNetwork = false
                    )
                } ?: continue
                val left = (pivotX + (tx * scaleDiff - centerWx) * tileSizePx).toFloat()
                val top = (pivotY + (ty * scaleDiff - centerWy) * tileSizePx).toFloat()
                dstRect.set(left - 0.5f, top - 0.5f, left + spanPx + 0.5f, top + spanPx + 0.5f)
                canvas.drawBitmap(resolved.bitmap, resolved.srcRect, dstRect, bitmapPaint)
            }
        }
        canvas.restore()

        if (isDark && !isRealistic) {
            canvas.drawRect(0f, 0f, w, h, nightScrimPaint)
        }

        // 4. Active Route (Blue clear / Yellow mild / Red heavy traffic)
        val route = snap.activeRoute
        if (route != null && route.geometry.size >= 2) {
            drawRoutePolyline(canvas, route, w, h, ::projectX, ::projectY)
        }

        // 5. Saudi Vector POI Pinpoints (custom 2D vector icons — zero emojis!)
        if (!snap.isNavigating || zoomLevel >= 14.5) {
            drawCarPois(canvas, snap, w, h, highContrastLightText, ::projectX, ::projectY)
        }

        // 6. On-route Speed Cameras & Hazards
        val alerts = snap.onRouteAlerts
        for (alert in alerts) {
            val ax = projectX(alert.snappedLocation.latitude, alert.snappedLocation.longitude)
            val ay = projectY(alert.snappedLocation.latitude, alert.snappedLocation.longitude)
            if (ax < -40f || ax > w + 40f || ay < -40f || ay > h + 40f) continue
            val color = when (alert.type) {
                HazardType.SPEED_CAMERA -> Color.parseColor("#E66800")
                HazardType.CRASH, HazardType.SLOWDOWN -> Color.parseColor("#C93B2B")
                HazardType.CONSTRUCTION, HazardType.LANE_CLOSURE -> Color.parseColor("#D97724")
            }
            circleFillPaint.color = Color.WHITE
            canvas.drawCircle(ax, ay, 18f, circleFillPaint)
            circleFillPaint.color = color
            canvas.drawCircle(ax, ay, 14f, circleFillPaint)
            glyphPaint.color = Color.WHITE
            canvas.drawCircle(ax, ay, 5f, glyphPaint)
        }

        // 7. Destination Pin (active route OR preview pin)
        val pinTarget = previewPlace ?: route?.destination
        if (pinTarget != null) {
            val px = projectX(pinTarget.location.latitude, pinTarget.location.longitude)
            val py = projectY(pinTarget.location.latitude, pinTarget.location.longitude)
            if (px in -60f..(w + 60f) && py in -60f..(h + 60f)) {
                drawDestinationPin(canvas, px, py, pinTarget.displayName(snap.language), highContrastLightText)
            }
        }

        // 8. Heading-up Navigation Chevron Arrow (or live GPS puck when idle)
        val gx = projectX(snap.currentLocation.latitude, snap.currentLocation.longitude)
        val gy = projectY(snap.currentLocation.latitude, snap.currentLocation.longitude)
        if (snap.isNavigating) {
            drawNavChevron(canvas, gx, gy, snap.headingDegrees - bearingDeg)
        } else {
            circleFillPaint.color = Color.argb(46, 29, 116, 245)
            canvas.drawCircle(gx, gy, 30f, circleFillPaint)
            circleFillPaint.color = Color.WHITE
            canvas.drawCircle(gx, gy, 15f, circleFillPaint)
            circleFillPaint.color = Color.parseColor("#1D74F5")
            canvas.drawCircle(gx, gy, 11f, circleFillPaint)
        }

        // 9. Live Circular Speedometer safely inside Android Auto's unobstructed stableArea
        drawCarSpeedometer(canvas, snap, w, h, isDark, isRealistic)
    }

    private fun drawCarSpeedometer(
        canvas: Canvas,
        snap: CarNavigationSnapshot,
        w: Float,
        h: Float,
        isDark: Boolean,
        isRealistic: Boolean
    ) {
        val safeLeft: Float
        val safeRight: Float
        val safeBottom: Float
        val safe = stableArea?.takeIf { it.width() > 80 && it.height() > 80 }
            ?: visibleArea?.takeIf { it.width() > 80 && it.height() > 80 }
        if (safe != null) {
            safeLeft = safe.left.toFloat()
            safeRight = safe.right.toFloat()
            safeBottom = safe.bottom.toFloat()
        } else {
            safeLeft = 0f
            safeRight = w
            safeBottom = h
        }

        val radius = (min(w, h) * 0.095f).coerceIn(38f, 52f)
        val rawCx = if (snap.language == AppLanguage.ARABIC) {
            safeLeft + radius + 16f
        } else {
            safeRight - radius - 16f
        }
        val cx = rawCx.coerceIn(radius + 12f, (w - radius - 12f).coerceAtLeast(radius + 12f))
        val cy = (safeBottom - radius - 16f).coerceIn(radius + 12f, (h - radius - 12f).coerceAtLeast(radius + 12f))

        val (speedVal, unitText) = computeCarSpeedDisplay(snap.speedKmh, snap.distanceUnit, snap.language)
        val hasActiveCamera = snap.onRouteAlerts.any { it.type == HazardType.SPEED_CAMERA }
        val ringColor = when {
            snap.speedKmh >= 125f || (hasActiveCamera && snap.speedKmh > 60f) -> Color.parseColor("#C93B2B")
            snap.speedKmh >= 100f -> Color.parseColor("#D97724")
            else -> Color.parseColor("#0A6B4F")
        }

        val darkDial = isDark || isRealistic
        speedBgPaint.color = if (darkDial) Color.argb(238, 20, 35, 29) else Color.argb(244, 255, 254, 250)
        speedRingPaint.color = ringColor
        speedValuePaint.color = if (darkDial) Color.WHITE else Color.parseColor("#14231D")
        speedUnitPaint.color = if (darkDial) Color.parseColor("#CBE0D6") else Color.parseColor("#4E5D57")

        canvas.drawCircle(cx, cy + 3f, radius + 1f, speedShadowPaint)
        canvas.drawCircle(cx, cy, radius, speedBgPaint)
        canvas.drawCircle(cx, cy, radius - 2.2f, speedRingPaint)

        speedValuePaint.textSize = radius * 0.68f
        speedUnitPaint.textSize = radius * 0.30f
        canvas.drawText(speedVal.toString(), cx, cy + radius * 0.14f, speedValuePaint)
        canvas.drawText(unitText, cx, cy + radius * 0.50f, speedUnitPaint)
    }

    private fun drawVectorGrid(
        canvas: Canvas,
        center: GeoPoint,
        isDark: Boolean,
        projectX: (Double, Double) -> Float,
        projectY: (Double, Double) -> Float
    ) {
        val step = 0.008
        val span = step * 5
        val sLat = floor((center.latitude - span) / step) * step
        val eLat = center.latitude + span
        val sLon = floor((center.longitude - span) / step) * step
        val eLon = center.longitude + span
        gridMajorPaint.color = if (isDark) Color.parseColor("#2A3B36") else Color.parseColor("#FFFFFF")
        gridMinorPaint.color = if (isDark) Color.parseColor("#212E2A") else Color.parseColor("#E3DDD0")

        var lat = sLat
        var i = 0
        while (lat <= eLat) {
            val paint = if (i % 2 == 0) gridMajorPaint else gridMinorPaint
            canvas.drawLine(projectX(lat, sLon), projectY(lat, sLon), projectX(lat, eLon), projectY(lat, eLon), paint)
            lat += step
            i++
        }
        var lon = sLon
        var j = 0
        while (lon <= eLon) {
            val paint = if (j % 2 == 0) gridMajorPaint else gridMinorPaint
            canvas.drawLine(projectX(sLat, lon), projectY(sLat, lon), projectX(eLat, lon), projectY(eLat, lon), paint)
            lon += step
            j++
        }
    }

    private fun drawRoutePolyline(
        canvas: Canvas,
        route: NavigationRoute,
        w: Float,
        h: Float,
        projectX: (Double, Double) -> Float,
        projectY: (Double, Double) -> Float
    ) {
        val geom = route.geometry
        routePath.rewind()
        var started = false
        for (i in geom.indices) {
            val x = projectX(geom[i].latitude, geom[i].longitude)
            val y = projectY(geom[i].latitude, geom[i].longitude)
            if (!started) {
                routePath.moveTo(x, y)
                started = true
            } else {
                routePath.lineTo(x, y)
            }
        }
        routeCasingPaint.strokeWidth = 17f
        canvas.drawPath(routePath, routeCasingPaint)

        val spans = route.trafficSpans
        if (spans.isEmpty()) {
            routeCorePaint.strokeWidth = 12f
            routeCorePaint.color = Color.parseColor("#1A73E8")
            canvas.drawPath(routePath, routeCorePaint)
            return
        }
        routeCorePaint.strokeWidth = 12f
        for (span in spans) {
            val s = span.startIndex.coerceIn(0, geom.lastIndex - 1)
            val e = span.endIndex.coerceIn(s + 1, geom.lastIndex)
            segPath.rewind()
            for (i in s..e) {
                val x = projectX(geom[i].latitude, geom[i].longitude)
                val y = projectY(geom[i].latitude, geom[i].longitude)
                if (i == s) segPath.moveTo(x, y) else segPath.lineTo(x, y)
            }
            routeCorePaint.color = when (span.condition) {
                RouteLaneCondition.CLEAR_BLUE -> Color.parseColor("#1A73E8")
                RouteLaneCondition.MILD_YELLOW -> Color.parseColor("#F9AB00")
                RouteLaneCondition.HEAVY_RED -> Color.parseColor("#D93025")
            }
            canvas.drawPath(segPath, routeCorePaint)
        }
        @Suppress("UNUSED_VARIABLE")
        val unused = w + h
    }

    private fun drawCarPois(
        canvas: Canvas,
        snap: CarNavigationSnapshot,
        w: Float,
        h: Float,
        isDark: Boolean,
        projectX: (Double, Double) -> Float,
        projectY: (Double, Double) -> Float
    ) {
        val pool = if (snap.liveNeighborhoodPois.isNotEmpty()) {
            snap.liveNeighborhoodPois + SaudiAtlasData.mapPoiPlaces
        } else {
            SaudiAtlasData.mapPoiPlaces
        }
        var count = 0
        val minDistSq = 68f * 68f
        labelPaint.color = if (isDark) Color.WHITE else Color.parseColor("#15201B")
        labelPaint.setShadowLayer(5f, 0f, 0f, if (isDark) Color.BLACK else Color.WHITE)

        for (poi in pool) {
            if (count >= drawnPoiXs.size) break
            val x = projectX(poi.location.latitude, poi.location.longitude)
            val y = projectY(poi.location.latitude, poi.location.longitude)
            if (x < 24f || x > w - 24f || y < 24f || y > h - 24f) continue

            var crowded = false
            for (k in 0 until count) {
                val dx = drawnPoiXs[k] - x
                val dy = drawnPoiYs[k] - y
                if (dx * dx + dy * dy < minDistSq) {
                    crowded = true
                    break
                }
            }
            if (crowded) continue
            drawnPoiXs[count] = x
            drawnPoiYs[count] = y
            count++

            val color = when (poi.category) {
                PlaceCategory.MALL -> Color.parseColor("#1A73E8")
                PlaceCategory.GROCERY -> Color.parseColor("#00897B")
                PlaceCategory.RESTAURANT -> Color.parseColor("#E6681B")
                PlaceCategory.CAFE -> Color.parseColor("#A65E2E")
                PlaceCategory.BOOKSTORE -> Color.parseColor("#C9382B")
                PlaceCategory.PARK -> Color.parseColor("#1B9E4B")
                PlaceCategory.HOTEL -> Color.parseColor("#6D28D9")
                PlaceCategory.MOSQUE -> Color.parseColor("#0B6B4F")
                PlaceCategory.HOSPITAL -> Color.parseColor("#DC2626")
                PlaceCategory.PHARMACY -> Color.parseColor("#0D9488")
                PlaceCategory.SCHOOL, PlaceCategory.UNIVERSITY -> Color.parseColor("#4A55B8")
                PlaceCategory.FUEL -> Color.parseColor("#0369A1")
                PlaceCategory.AIRPORT -> Color.parseColor("#0284C7")
                PlaceCategory.RAILWAY -> Color.parseColor("#1565C0")
                PlaceCategory.BUS_STOP -> Color.parseColor("#00895A")
                PlaceCategory.CEMETERY -> Color.parseColor("#4E5D57")
                else -> Color.parseColor("#9A6700")
            }

            circleFillPaint.color = Color.WHITE
            canvas.drawCircle(x, y, 14f, circleFillPaint)
            circleFillPaint.color = color
            canvas.drawCircle(x, y, 11.5f, circleFillPaint)

            // Crisp custom 2D vector center marks (zero emojis)
            glyphStrokePaint.strokeWidth = 2.4f
            when (poi.category) {
                PlaceCategory.HOSPITAL -> {
                    canvas.drawLine(x - 5f, y, x + 5f, y, glyphStrokePaint)
                    canvas.drawLine(x, y - 5f, x, y + 5f, glyphStrokePaint)
                }
                PlaceCategory.MOSQUE -> {
                    canvas.drawArc(x - 5f, y - 4f, x + 5f, y + 5f, 180f, 180f, true, glyphPaint)
                }
                PlaceCategory.CEMETERY -> {
                    canvas.drawLine(x - 4f, y + 4f, x + 4f, y + 4f, glyphStrokePaint)
                    canvas.drawArc(x - 3.5f, y - 5f, x + 3.5f, y + 2f, 180f, 180f, false, glyphStrokePaint)
                }
                else -> {
                    canvas.drawCircle(x, y, 3.8f, glyphPaint)
                }
            }

            if (zoomLevel >= 15.0) {
                val label = poi.displayName(snap.language).let {
                    if (it.length > 18) it.take(17) + "…" else it
                }
                canvas.drawText(label, x + 18f, y + 7f, labelPaint)
            }
        }
    }

    private fun drawDestinationPin(
        canvas: Canvas,
        x: Float,
        y: Float,
        label: String,
        isDark: Boolean
    ) {
        val headY = y - 28f
        pinTailPath.rewind()
        pinTailPath.moveTo(x, y)
        pinTailPath.lineTo(x - 13f, headY + 5f)
        pinTailPath.lineTo(x + 13f, headY + 5f)
        pinTailPath.close()
        circleFillPaint.color = Color.parseColor("#C9382B")
        canvas.drawPath(pinTailPath, circleFillPaint)
        circleFillPaint.color = Color.parseColor("#E5BD64")
        canvas.drawCircle(x, headY, 17f, circleFillPaint)
        circleFillPaint.color = Color.parseColor("#C9382B")
        canvas.drawCircle(x, headY, 14f, circleFillPaint)
        circleFillPaint.color = Color.WHITE
        canvas.drawCircle(x, headY, 5f, circleFillPaint)

        labelPaint.color = if (isDark) Color.WHITE else Color.parseColor("#15201B")
        labelPaint.setShadowLayer(6f, 0f, 0f, if (isDark) Color.BLACK else Color.WHITE)
        canvas.drawText(label, x + 22f, headY + 7f, labelPaint)
    }

    private fun drawNavChevron(canvas: Canvas, x: Float, y: Float, headingDeg: Float) {
        val rx = 28f
        val ry = 20f
        circleFillPaint.color = Color.argb(56, 0, 0, 0)
        canvas.drawOval(x - rx, y - ry + 4f, x + rx, y + ry + 4f, circleFillPaint)
        circleFillPaint.color = Color.parseColor("#FFFEFA")
        canvas.drawOval(x - rx, y - ry, x + rx, y + ry, circleFillPaint)
        circleStrokePaint.strokeWidth = 2.2f
        circleStrokePaint.color = Color.parseColor("#C59632")
        canvas.drawOval(x - rx, y - ry, x + rx, y + ry, circleStrokePaint)

        canvas.save()
        canvas.rotate(headingDeg, x, y)
        val tipY = y - 16f
        val wingY = y + 12f
        val wingX = 14f
        val notchY = y + 5f

        arrowSidePath.rewind()
        arrowSidePath.moveTo(x - wingX, wingY)
        arrowSidePath.lineTo(x, notchY)
        arrowSidePath.lineTo(x + wingX, wingY)
        arrowSidePath.lineTo(x + wingX, wingY + 4f)
        arrowSidePath.lineTo(x, notchY + 4f)
        arrowSidePath.lineTo(x - wingX, wingY + 4f)
        arrowSidePath.close()
        circleFillPaint.color = Color.parseColor("#0D4BB8")
        canvas.drawPath(arrowSidePath, circleFillPaint)

        arrowPath.rewind()
        arrowPath.moveTo(x, tipY)
        arrowPath.lineTo(x + wingX, wingY)
        arrowPath.lineTo(x, notchY)
        arrowPath.lineTo(x - wingX, wingY)
        arrowPath.close()
        circleFillPaint.color = Color.parseColor("#1D74F5")
        canvas.drawPath(arrowPath, circleFillPaint)
        circleStrokePaint.strokeWidth = 2.2f
        circleStrokePaint.color = Color.WHITE
        canvas.drawPath(arrowPath, circleStrokePaint)
        canvas.restore()
    }
}
