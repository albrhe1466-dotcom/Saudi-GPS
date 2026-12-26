package com.example.auto

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import com.example.data.saudi.RoadClass
import com.example.data.saudi.SaudiAtlasData
import com.example.data.saudi.SaudiRoadGraph
import com.example.engine.TileCacheManager
import com.example.model.*
import kotlin.math.*

internal fun selectCarMapLayer(
    realisticModeEnabled: Boolean,
    defaultMapLayer: MapLayer = MapLayer.STANDARD
): MapLayer = if (realisticModeEnabled) MapLayer.SATELLITE else defaultMapLayer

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

internal fun extractSpeedLimitKmh(alert: ProximityRoadAlert?): Int? {
    if (alert == null || alert.type != HazardType.SPEED_CAMERA) return null
    val match = Regex("(\\d{2,3})").find(alert.titleEn.ifBlank { alert.titleAr })
    return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 40..160 }
}

internal fun isTapInsideRecenterPill(rect: RectF, x: Float, y: Float): Boolean {
    if (rect.isEmpty) return false
    val pad = 14f
    return x >= rect.left - pad &&
        x <= rect.right + pad &&
        y >= rect.top - pad &&
        y <= rect.bottom + pad
}

/**
 * Hardware-accelerated 2026 Modern Android Auto `SurfaceCallback` map renderer.
 *
 * - 1:1 finger-locked manual panning (`TILE_SIZE_PX = 320.0`, zero backwards fling teleport!).
 * - Mirrors Phone Settings' Realistic Satellite Mode automatically (with offline street fallback).
 * - Renders real `SaudiRoadGraph` highways/arterials underneath tiles (zero 2015 wireframe grid!).
 * - Renders layered Blue/Yellow/Red traffic route ribbon with shadow + glossy highlight.
 * - Renders rich custom 2D vector POI icons, Saher speed-camera radar silhouettes, crash warnings,
 *   a floating frosted live Alert Pill with exact real meters, a sleek circular Speedometer dial
 *   with speed-limit sign, and a tappable on-surface `إعادة التمركز` / `Recenter` pill for
 *   Android Auto Coolwalk split-screen.
 */
class SaudiCarMapRenderer(
    private val carContext: CarContext,
    private val tileCacheManager: TileCacheManager,
    private val isOnlineProvider: () -> Boolean
) : SurfaceCallback {

    var onSurfaceRecenterClick: (() -> Unit)? = null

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

    // Silent 1-second fade-in/fade-out dark-red overspeed pulse scheduler (active ONLY when over limit)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var overspeedPulseScheduled = false
    private val overspeedPulseRunnable = Runnable {
        overspeedPulseScheduled = false
        if (surface?.isValid == true) {
            requestRedraw()
        }
    }

    // Reusable drawing primitives (zero per-frame allocations)
    private val bgPaint = Paint()
    private val roadCasingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val roadCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val routeShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.argb(72, 0, 0, 0)
    }
    private val routeCasingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val routeCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val routeHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.argb(66, 255, 255, 255)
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
        textSize = 21f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val nightScrimPaint = Paint().apply {
        color = Color.argb(56, 8, 18, 15)
    }
    private val speedShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(82, 0, 0, 0)
    }
    private val speedBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val speedTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
    }
    private val speedRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5.5f
        strokeCap = Paint.Cap.ROUND
    }
    private val speedValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val speedUnitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    private val conePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val routePath = Path()
    private val segPath = Path()
    private val arrowPath = Path()
    private val arrowSidePath = Path()
    private val pinTailPath = Path()
    private val iconPath = Path()
    private val conePath = Path()
    private val dstRect = RectF()
    private val gaugeRect = RectF()
    private val pillRect = RectF()
    internal val recenterPillRect = RectF()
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

    private var isInPanMode = false

    fun setPanMode(enabled: Boolean) {
        isInPanMode = enabled
        requestRedraw()
    }

    fun zoomBy(delta: Double) {
        followGps = false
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

    internal fun getPanCenterForTest(): GeoPoint = panCenter

    internal fun handleRecenterTap(x: Float, y: Float): Boolean {
        val hit = isTapInsideRecenterPill(recenterPillRect, x, y)
        if (hit) {
            val cb = onSurfaceRecenterClick
            if (cb != null) cb.invoke() else recenter()
        }
        return hit
    }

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
        mainHandler.removeCallbacks(overspeedPulseRunnable)
        overspeedPulseScheduled = false
        surface = null
        surfaceWidth = 0
        surfaceHeight = 0
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        if (surfaceWidth <= 0 || surfaceHeight <= 0) return
        followGps = false
        val bearingRad = Math.toRadians(currentBearingDeg().toDouble())
        val wx = GeoMath.lonToWorldX(panCenter.longitude, zoomLevel)
        val wy = GeoMath.latToWorldY(panCenter.latitude, zoomLevel)
        val cosB = cos(bearingRad)
        val sinB = sin(bearingRad)
        val dx = distanceX.toDouble()
        val dy = distanceY.toDouble()
        val rdx = dx * cosB - dy * sinB
        val rdy = dx * sinB + dy * cosB
        // True 1:1 finger-locked pan matching drawn TILE_SIZE_PX (320.0)
        val newWx = wx + rdx / TILE_SIZE_PX
        val newWy = wy + rdy / TILE_SIZE_PX
        val lon = GeoMath.worldXToLon(newWx, zoomLevel).coerceIn(32.5, 57.5)
        val lat = GeoMath.worldYToLat(newWy, zoomLevel).coerceIn(14.5, 34.0)
        panCenter = GeoPoint(lat, lon)
        requestRedraw()
    }

    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        if (scaleFactor <= 0.01f) return
        followGps = false
        val delta = (ln(scaleFactor.toDouble()) / ln(2.0)).coerceIn(-0.8, 0.8)
        zoomLevel = (zoomLevel + delta).coerceIn(6.0, 18.0)
        requestRedraw()
    }

    override fun onFling(velocityX: Float, velocityY: Float) {
        // Strictly manual map control: NO backwards or runaway fling teleport!
        // When the driver lifts their finger, the map stops at the exact spot they chose.
    }

    override fun onClick(x: Float, y: Float) {
        handleRecenterTap(x, y)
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

        val isRealistic = snap.realisticModeEnabled
        val primaryLayer = selectCarMapLayer(isRealistic, snap.defaultMapLayer)
        val isSatelliteVisual = isRealistic || primaryLayer == MapLayer.SATELLITE
        val highContrastLightText = isDark || isSatelliteVisual

        // 1. Sleek 2026 map base (modern muted slate/sand tones — no 2015 flat grid!)
        bgPaint.color = when {
            isSatelliteVisual -> Color.parseColor("#18201B")
            isDark -> Color.parseColor("#121C19")
            else -> Color.parseColor("#ECE7DA")
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        fun projectX(lat: Double, lon: Double): Float {
            val dx = (GeoMath.lonToWorldX(lon, zoomLevel) - centerWx) * TILE_SIZE_PX
            val dy = (GeoMath.latToWorldY(lat, zoomLevel) - centerWy) * TILE_SIZE_PX
            return (pivotX + dx * cosB - dy * sinB).toFloat()
        }

        fun projectY(lat: Double, lon: Double): Float {
            val dx = (GeoMath.lonToWorldX(lon, zoomLevel) - centerWx) * TILE_SIZE_PX
            val dy = (GeoMath.latToWorldY(lat, zoomLevel) - centerWy) * TILE_SIZE_PX
            return (pivotY + dx * sinB + dy * cosB).toFloat()
        }

        // 2. Real SaudiRoadGraph arterial/highway vector road backdrop (instant offline roads!)
        drawRealVectorRoadBackdrop(canvas, w, h, highContrastLightText, ::projectX, ::projectY)

        // 3. Map tiles: Satellite default (with offline Standard street fallback) OR Standard/Terrain map
        val primaryProvider = tileCacheManager.providerForLayer(
            layer = primaryLayer,
            language = snap.language
        )
        val streetFallbackProvider = if (isSatelliteVisual) {
            tileCacheManager.providerForLayer(
                layer = MapLayer.STANDARD,
                language = snap.language
            )
        } else null
        val tileZ = floor(zoomLevel).toInt().coerceIn(5, primaryProvider.maxZoom)
        val maxTile = (1 shl tileZ) - 1
        val scaleDiff = 2.0.pow(zoomLevel - tileZ)
        val spanPx = (scaleDiff * TILE_SIZE_PX).toFloat()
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
                val left = (pivotX + (tx * scaleDiff - centerWx) * TILE_SIZE_PX).toFloat()
                val top = (pivotY + (ty * scaleDiff - centerWy) * TILE_SIZE_PX).toFloat()
                dstRect.set(left - 0.5f, top - 0.5f, left + spanPx + 0.5f, top + spanPx + 0.5f)
                canvas.drawBitmap(resolved.bitmap, resolved.srcRect, dstRect, bitmapPaint)
            }
        }
        canvas.restore()

        if (isDark && !isRealistic) {
            canvas.drawRect(0f, 0f, w, h, nightScrimPaint)
        }

        // 4. Layered 2026 Active Route Ribbon (Blue Clear / Yellow Mild / Red Heavy Traffic)
        val route = snap.activeRoute
        if (route != null && route.geometry.size >= 2) {
            drawRoutePolyline(canvas, route, ::projectX, ::projectY)
        }

        // 5. Custom 2D Vector POI Pinpoints (zero plain dots, zero emojis!)
        if (!snap.isNavigating || zoomLevel >= 14.5) {
            drawCarPois(canvas, snap, w, h, highContrastLightText, ::projectX, ::projectY)
        }

        // 6. On-route Saher Speed Cameras & Crash / Hazard Badges
        drawCarRoadAlerts(canvas, snap, w, h, ::projectX, ::projectY)

        // 7. Destination Pin (active route OR preview pin)
        val pinTarget = previewPlace ?: route?.destination
        if (pinTarget != null) {
            val px = projectX(pinTarget.location.latitude, pinTarget.location.longitude)
            val py = projectY(pinTarget.location.latitude, pinTarget.location.longitude)
            if (px in -60f..(w + 60f) && py in -60f..(h + 60f)) {
                drawDestinationPin(canvas, px, py, pinTarget.displayName(snap.language), highContrastLightText)
            }
        }

        // 8. Heading-up 3D Navigation Chevron Arrow with soft light cone (or modern GPS puck)
        val gx = projectX(snap.currentLocation.latitude, snap.currentLocation.longitude)
        val gy = projectY(snap.currentLocation.latitude, snap.currentLocation.longitude)
        if (snap.isNavigating) {
            drawNavChevron(canvas, gx, gy, snap.headingDegrees - bearingDeg)
        } else {
            circleFillPaint.color = Color.argb(40, 26, 115, 232)
            canvas.drawCircle(gx, gy, 32f, circleFillPaint)
            circleFillPaint.color = Color.argb(80, 0, 0, 0)
            canvas.drawCircle(gx, gy + 2f, 15.5f, circleFillPaint)
            circleFillPaint.color = Color.WHITE
            canvas.drawCircle(gx, gy, 15f, circleFillPaint)
            circleFillPaint.color = Color.parseColor("#1A73E8")
            canvas.drawCircle(gx, gy, 10.5f, circleFillPaint)
        }

        // 9. Floating Frosted Live Alert Pill (Speed Camera / Crash exact real meters)
        snap.activeRoadAlert?.let { alert ->
            drawCarAlertBanner(canvas, alert, snap, w, h, highContrastLightText)
        }

        // 10. Sleek 2026 Circular Speedometer Dial + Saher Speed-Limit Sign
        drawCarSpeedometer(canvas, snap, w, h, isDark, isRealistic)

        // 11. On-Surface Tappable `إعادة التمركز` / `Recenter` Pill (always reachable in Coolwalk split-screen!)
        drawCarRecenterPill(canvas, snap, w, h, highContrastLightText)
    }

    private fun drawRealVectorRoadBackdrop(
        canvas: Canvas,
        w: Float,
        h: Float,
        darkBase: Boolean,
        projectX: (Double, Double) -> Float,
        projectY: (Double, Double) -> Float
    ) {
        val casingColor = if (darkBase) Color.parseColor("#21322D") else Color.parseColor("#D4CCC0")
        val highwayColor = if (darkBase) Color.parseColor("#355248") else Color.parseColor("#F5D799")
        val arterialColor = if (darkBase) Color.parseColor("#2B403A") else Color.parseColor("#FFFFFF")

        val pad = 120f
        val nodes = SaudiRoadGraph.nodes
        for (edge in SaudiRoadGraph.edges) {
            val from = nodes[edge.fromId]?.point ?: continue
            val to = nodes[edge.toId]?.point ?: continue
            val x1 = projectX(from.latitude, from.longitude)
            val y1 = projectY(from.latitude, from.longitude)
            val x2 = projectX(to.latitude, to.longitude)
            val y2 = projectY(to.latitude, to.longitude)
            if (max(x1, x2) < -pad || min(x1, x2) > w + pad || max(y1, y2) < -pad || min(y1, y2) > h + pad) continue

            val isHwy = edge.roadClass == RoadClass.HIGHWAY || edge.roadClass == RoadClass.ELEVATED_BRIDGE
            segPath.rewind()
            segPath.moveTo(x1, y1)
            for (wp in edge.waypoints) {
                segPath.lineTo(projectX(wp.latitude, wp.longitude), projectY(wp.latitude, wp.longitude))
            }
            segPath.lineTo(x2, y2)

            roadCasingPaint.color = casingColor
            roadCasingPaint.strokeWidth = if (isHwy) 12f else 8f
            canvas.drawPath(segPath, roadCasingPaint)

            roadCorePaint.color = if (isHwy) highwayColor else arterialColor
            roadCorePaint.strokeWidth = if (isHwy) 8f else 5f
            canvas.drawPath(segPath, roadCorePaint)
        }
    }

    private fun drawRoutePolyline(
        canvas: Canvas,
        route: NavigationRoute,
        projectX: (Double, Double) -> Float,
        projectY: (Double, Double) -> Float
    ) {
        val geom = route.geometry
        routePath.rewind()
        for (i in geom.indices) {
            val x = projectX(geom[i].latitude, geom[i].longitude)
            val y = projectY(geom[i].latitude, geom[i].longitude)
            if (i == 0) routePath.moveTo(x, y) else routePath.lineTo(x, y)
        }

        // 3-PASS SEVERITY Z-ORDER TRAFFIC RENDERING (matches phone map!):
        // Pass 0: Soft drop shadow for depth
        routeShadowPaint.strokeWidth = 24f
        canvas.drawPath(routePath, routeShadowPaint)

        // Pass 1: Full-route Clear Blue base (road empty / flowing smoothly)
        routeCasingPaint.strokeWidth = 20f
        routeCasingPaint.color = Color.parseColor("#0D47A1")
        canvas.drawPath(routePath, routeCasingPaint)
        routeCorePaint.strokeWidth = 14.5f
        routeCorePaint.color = Color.parseColor("#1A73E8")
        canvas.drawPath(routePath, routeCorePaint)
        routeHighlightPaint.strokeWidth = 3.0f
        canvas.drawPath(routePath, routeHighlightPaint)

        val spans = route.trafficSpans
        if (spans.isEmpty()) return

        // Pass 2: Mild Traffic (Vivid Yellow/Amber — clears soon) ON TOP of Blue so Blue caps never cover it!
        for (span in spans) {
            if (span.condition != RouteLaneCondition.MILD_YELLOW) continue
            val s = span.startIndex.coerceIn(0, geom.lastIndex - 1)
            val e = span.endIndex.coerceIn(s + 1, geom.lastIndex)
            segPath.rewind()
            for (i in s..e) {
                val x = projectX(geom[i].latitude, geom[i].longitude)
                val y = projectY(geom[i].latitude, geom[i].longitude)
                if (i == s) segPath.moveTo(x, y) else segPath.lineTo(x, y)
            }
            routeCasingPaint.strokeWidth = 21f
            routeCasingPaint.color = Color.parseColor("#A86400")
            canvas.drawPath(segPath, routeCasingPaint)
            routeCorePaint.strokeWidth = 15.5f
            routeCorePaint.color = Color.parseColor("#FFB300")
            canvas.drawPath(segPath, routeCorePaint)
        }

        // Pass 3: Heavy Traffic (Vivid Red — real traffic jam / delay) ON TOP OF EVERYTHING so jams stand out at every zoom!
        for (span in spans) {
            if (span.condition != RouteLaneCondition.HEAVY_RED) continue
            val s = span.startIndex.coerceIn(0, geom.lastIndex - 1)
            val e = span.endIndex.coerceIn(s + 1, geom.lastIndex)
            segPath.rewind()
            for (i in s..e) {
                val x = projectX(geom[i].latitude, geom[i].longitude)
                val y = projectY(geom[i].latitude, geom[i].longitude)
                if (i == s) segPath.moveTo(x, y) else segPath.lineTo(x, y)
            }
            routeCasingPaint.strokeWidth = 22f
            routeCasingPaint.color = Color.parseColor("#8B0000")
            canvas.drawPath(segPath, routeCasingPaint)
            routeCorePaint.strokeWidth = 16.0f
            routeCorePaint.color = Color.parseColor("#E53935")
            canvas.drawPath(segPath, routeCorePaint)
        }
    }

    private fun drawCarRoadAlerts(
        canvas: Canvas,
        snap: CarNavigationSnapshot,
        w: Float,
        h: Float,
        projectX: (Double, Double) -> Float,
        projectY: (Double, Double) -> Float
    ) {
        val alerts = snap.onRouteAlerts
        for (alert in alerts) {
            val ax = projectX(alert.snappedLocation.latitude, alert.snappedLocation.longitude)
            val ay = projectY(alert.snappedLocation.latitude, alert.snappedLocation.longitude)
            if (ax < -40f || ax > w + 40f || ay < -40f || ay > h + 40f) continue
            val camKind = if (alert.type == HazardType.SPEED_CAMERA) {
                alert.cameraKind ?: when {
                    alert.titleEn.contains("Seatbelt", ignoreCase = true) || alert.titleAr.contains("حزام") -> SpeedCameraKind.SEATBELT_PHONE_CAMERA
                    alert.titleEn.contains("Reckless", ignoreCase = true) || alert.titleEn.contains("Violation", ignoreCase = true) || alert.titleAr.contains("مخالفات") -> SpeedCameraKind.RECKLESS_VIOLATION_CAMERA
                    alert.titleEn.startsWith("Red-Light") || alert.titleAr.contains("إشارة") -> SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA
                    else -> SpeedCameraKind.SPEED_RADAR
                }
            } else null
            val badgeColor = when {
                camKind == SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA -> Color.parseColor("#D32F2F")
                camKind == SpeedCameraKind.SEATBELT_PHONE_CAMERA -> Color.parseColor("#6A1B9A")
                camKind == SpeedCameraKind.RECKLESS_VIOLATION_CAMERA -> Color.parseColor("#C2185B")
                alert.type == HazardType.SPEED_CAMERA -> Color.parseColor("#E66800")
                alert.type == HazardType.CONSTRUCTION -> Color.parseColor("#F5A623")
                alert.type == HazardType.CRASH || alert.type == HazardType.SLOWDOWN -> Color.parseColor("#D93025")
                else -> Color.parseColor("#D97724")
            }
            // Soft outer glow
            circleFillPaint.color = Color.argb(60, Color.red(badgeColor), Color.green(badgeColor), Color.blue(badgeColor))
            canvas.drawCircle(ax, ay, 24f, circleFillPaint)
            // White ring + vivid badge
            circleFillPaint.color = Color.argb(72, 0, 0, 0)
            canvas.drawCircle(ax, ay + 2f, 18.5f, circleFillPaint)
            circleFillPaint.color = Color.WHITE
            canvas.drawCircle(ax, ay, 18f, circleFillPaint)
            circleFillPaint.color = badgeColor
            canvas.drawCircle(ax, ay, 14.5f, circleFillPaint)

            if (camKind == SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA) {
                glyphPaint.color = Color.WHITE
                canvas.drawRoundRect(ax - 4f, ay - 8f, ax + 4f, ay + 8f, 2f, 2f, glyphPaint)
                circleFillPaint.color = badgeColor
                canvas.drawCircle(ax, ay - 4.5f, 1.8f, circleFillPaint)
                canvas.drawCircle(ax, ay, 1.6f, circleFillPaint)
                canvas.drawCircle(ax, ay + 4.5f, 1.6f, circleFillPaint)
            } else if (camKind == SpeedCameraKind.SEATBELT_PHONE_CAMERA) {
                glyphStrokePaint.color = Color.WHITE
                glyphStrokePaint.strokeWidth = 2.6f
                canvas.drawLine(ax - 6f, ay - 6f, ax + 2f, ay + 7f, glyphStrokePaint)
                glyphPaint.color = Color.WHITE
                canvas.drawRoundRect(ax + 1.5f, ay - 7f, ax + 7f, ay + 2f, 1.5f, 1.5f, glyphPaint)
            } else if (camKind == SpeedCameraKind.RECKLESS_VIOLATION_CAMERA) {
                glyphPaint.color = Color.WHITE
                iconPath.rewind()
                iconPath.moveTo(ax, ay - 7.5f)
                iconPath.lineTo(ax + 7.5f, ay + 6.5f)
                iconPath.lineTo(ax - 7.5f, ay + 6.5f)
                iconPath.close()
                canvas.drawPath(iconPath, glyphPaint)
                circleFillPaint.color = badgeColor
                canvas.drawCircle(ax, ay + 3.5f, 1.5f, circleFillPaint)
            } else if (alert.type == HazardType.SPEED_CAMERA) {
                // Crisp angled white Saher radar camera silhouette
                canvas.save()
                canvas.rotate(22f, ax, ay)
                glyphPaint.color = Color.WHITE
                canvas.drawRoundRect(ax - 7f, ay - 5f, ax + 5f, ay + 3f, 2f, 2f, glyphPaint)
                canvas.drawRoundRect(ax + 4f, ay - 3.5f, ax + 8f, ay + 1.5f, 1f, 1f, glyphPaint)
                glyphStrokePaint.strokeWidth = 2f
                canvas.drawLine(ax - 2f, ay + 3f, ax - 5f, ay + 7f, glyphStrokePaint)
                canvas.restore()
            } else if (alert.type == HazardType.CONSTRUCTION) {
                // Custom black stick-man roadworker holding shovel beside dirt mound (NO emoji!)
                val ink = Color.parseColor("#1A1A1A")
                glyphPaint.color = ink
                glyphStrokePaint.color = ink
                glyphStrokePaint.strokeWidth = 2.0f
                canvas.drawCircle(ax - 2.6f, ay - 5.8f, 2.2f, glyphPaint)
                canvas.drawLine(ax - 2.8f, ay - 3.0f, ax - 4.2f, ay + 2.0f, glyphStrokePaint)
                canvas.drawLine(ax - 4.2f, ay + 2.0f, ax - 6.6f, ay + 7.4f, glyphStrokePaint)
                canvas.drawLine(ax - 4.2f, ay + 2.0f, ax - 1.5f, ay + 7.4f, glyphStrokePaint)
                canvas.drawLine(ax - 3.0f, ay - 1.8f, ax + 1.8f, ay + 0.6f, glyphStrokePaint)
                canvas.drawLine(ax - 1.4f, ay - 1.8f, ax + 4.4f, ay + 4.4f, glyphStrokePaint)
                iconPath.rewind()
                iconPath.moveTo(ax + 0.5f, ay + 7.6f)
                iconPath.lineTo(ax + 5.2f, ay + 3.0f)
                iconPath.lineTo(ax + 8.6f, ay + 7.6f)
                iconPath.close()
                canvas.drawPath(iconPath, glyphPaint)
                glyphStrokePaint.color = Color.WHITE
            } else {
                // Crisp white warning triangle + exclamation mark
                iconPath.rewind()
                iconPath.moveTo(ax, ay - 7.5f)
                iconPath.lineTo(ax + 7.5f, ay + 6f)
                iconPath.lineTo(ax - 7.5f, ay + 6f)
                iconPath.close()
                glyphPaint.color = Color.WHITE
                canvas.drawPath(iconPath, glyphPaint)
                circleFillPaint.color = badgeColor
                canvas.drawRect(ax - 1.1f, ay - 2.5f, ax + 1.1f, ay + 2f, circleFillPaint)
                canvas.drawCircle(ax, ay + 4f, 1.3f, circleFillPaint)
            }
        }
    }

    private fun drawCarAlertBanner(
        canvas: Canvas,
        alert: ProximityRoadAlert,
        snap: CarNavigationSnapshot,
        w: Float,
        h: Float,
        darkBase: Boolean
    ) {
        val safe = stableArea?.takeIf { it.width() > 80 && it.height() > 80 }
            ?: visibleArea?.takeIf { it.width() > 80 && it.height() > 80 }
        val topY = (safe?.top?.toFloat() ?: 0f) + 14f
        val centerX = safe?.exactCenterX() ?: (w * 0.5f)
        val camKind = if (alert.type == HazardType.SPEED_CAMERA) {
            alert.cameraKind ?: when {
                alert.titleEn.contains("Seatbelt", ignoreCase = true) || alert.titleAr.contains("حزام") -> SpeedCameraKind.SEATBELT_PHONE_CAMERA
                alert.titleEn.contains("Reckless", ignoreCase = true) || alert.titleEn.contains("Violation", ignoreCase = true) || alert.titleAr.contains("مخالفات") -> SpeedCameraKind.RECKLESS_VIOLATION_CAMERA
                alert.titleEn.startsWith("Red-Light") || alert.titleAr.contains("إشارة") -> SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA
                else -> SpeedCameraKind.SPEED_RADAR
            }
        } else null
        val badgeColor = when {
            camKind == SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA -> Color.parseColor("#D32F2F")
            camKind == SpeedCameraKind.SEATBELT_PHONE_CAMERA -> Color.parseColor("#6A1B9A")
            camKind == SpeedCameraKind.RECKLESS_VIOLATION_CAMERA -> Color.parseColor("#C2185B")
            alert.type == HazardType.SPEED_CAMERA -> Color.parseColor("#E66800")
            alert.type == HazardType.CONSTRUCTION -> Color.parseColor("#F5A623")
            alert.type == HazardType.CRASH || alert.type == HazardType.SLOWDOWN -> Color.parseColor("#D93025")
            else -> Color.parseColor("#D97724")
        }
        val isAr = snap.language == AppLanguage.ARABIC
        val title = when {
            camKind != null -> if (isAr) camKind.labelAr else camKind.labelEn
            alert.type == HazardType.CRASH -> if (isAr) "حادث مروري" else "Crash Ahead"
            alert.type == HazardType.SLOWDOWN -> if (isAr) "تباطؤ مروري" else "Slowdown"
            alert.type == HazardType.CONSTRUCTION -> if (isAr) "أعمال طرق" else "Construction"
            else -> if (isAr) "مسار مغلق" else "Lane Closed"
        }
        val distLabel = GeoMath.formatDistance(alert.distanceMeters, snap.distanceUnit, snap.language)
        pillTextPaint.textSize = 20f
        val textW = pillTextPaint.measureText("$title  •  $distLabel")
        val pillW = (textW + 66f).coerceIn(190f, (w - 32f).coerceAtLeast(190f))
        val pillH = 44f
        val left = (centerX - pillW * 0.5f).coerceIn(14f, (w - pillW - 14f).coerceAtLeast(14f))
        val top = topY.coerceIn(10f, (h - pillH - 96f).coerceAtLeast(10f))

        pillRect.set(left, top + 2f, left + pillW, top + pillH + 2f)
        circleFillPaint.color = Color.argb(72, 0, 0, 0)
        canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, circleFillPaint)

        pillRect.set(left, top, left + pillW, top + pillH)
        speedBgPaint.color = if (darkBase) Color.argb(242, 20, 32, 28) else Color.argb(248, 255, 254, 250)
        canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, speedBgPaint)
        circleStrokePaint.strokeWidth = 2.6f
        circleStrokePaint.color = badgeColor
        canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, circleStrokePaint)

        val iconCx = left + 24f
        val iconCy = top + pillH * 0.5f
        circleFillPaint.color = badgeColor
        canvas.drawCircle(iconCx, iconCy, 14f, circleFillPaint)
        glyphPaint.color = Color.WHITE
        if (camKind == SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA) {
            glyphPaint.color = Color.WHITE
            canvas.drawRoundRect(iconCx - 3.2f, iconCy - 6.5f, iconCx + 3.2f, iconCy + 6.5f, 1.5f, 1.5f, glyphPaint)
        } else if (camKind == SpeedCameraKind.SEATBELT_PHONE_CAMERA) {
            glyphStrokePaint.color = Color.WHITE
            glyphStrokePaint.strokeWidth = 2.2f
            canvas.drawLine(iconCx - 5f, iconCy - 5f, iconCx + 2f, iconCy + 6f, glyphStrokePaint)
            canvas.drawRoundRect(iconCx + 1f, iconCy - 6f, iconCx + 6f, iconCy + 1.5f, 1.2f, 1.2f, glyphPaint)
        } else if (camKind == SpeedCameraKind.RECKLESS_VIOLATION_CAMERA) {
            iconPath.rewind()
            iconPath.moveTo(iconCx, iconCy - 6.5f)
            iconPath.lineTo(iconCx + 6.5f, iconCy + 5.5f)
            iconPath.lineTo(iconCx - 6.5f, iconCy + 5.5f)
            iconPath.close()
            canvas.drawPath(iconPath, glyphPaint)
        } else if (alert.type == HazardType.SPEED_CAMERA) {
            canvas.drawRoundRect(iconCx - 6f, iconCy - 4f, iconCx + 5f, iconCy + 3f, 1.8f, 1.8f, glyphPaint)
        } else if (alert.type == HazardType.CONSTRUCTION) {
            val ink = Color.parseColor("#1A1A1A")
            glyphPaint.color = ink
            glyphStrokePaint.color = ink
            glyphStrokePaint.strokeWidth = 1.8f
            canvas.drawCircle(iconCx - 2f, iconCy - 4.6f, 1.8f, glyphPaint)
            canvas.drawLine(iconCx - 2.2f, iconCy - 2.4f, iconCx - 3.3f, iconCy + 1.6f, glyphStrokePaint)
            canvas.drawLine(iconCx - 3.3f, iconCy + 1.6f, iconCx - 5.2f, iconCy + 5.8f, glyphStrokePaint)
            canvas.drawLine(iconCx - 3.3f, iconCy + 1.6f, iconCx - 1.1f, iconCy + 5.8f, glyphStrokePaint)
            canvas.drawLine(iconCx - 1.5f, iconCy - 1.5f, iconCx + 3.6f, iconCy + 3.5f, glyphStrokePaint)
            iconPath.rewind()
            iconPath.moveTo(iconCx + 0.5f, iconCy + 6f)
            iconPath.lineTo(iconCx + 4.2f, iconCy + 2.4f)
            iconPath.lineTo(iconCx + 6.8f, iconCy + 6f)
            iconPath.close()
            canvas.drawPath(iconPath, glyphPaint)
            glyphStrokePaint.color = Color.WHITE
        } else {
            iconPath.rewind()
            iconPath.moveTo(iconCx, iconCy - 6.5f)
            iconPath.lineTo(iconCx + 6.5f, iconCy + 5f)
            iconPath.lineTo(iconCx - 6.5f, iconCy + 5f)
            iconPath.close()
            canvas.drawPath(iconPath, glyphPaint)
        }

        pillTextPaint.textAlign = Paint.Align.LEFT
        pillTextPaint.color = if (darkBase) Color.WHITE else Color.parseColor("#14231D")
        canvas.drawText("$title  •  $distLabel", left + 48f, iconCy + 7f, pillTextPaint)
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

        val radius = (min(w, h) * 0.105f).coerceIn(38f, 54f)
        val rawCx = if (snap.language == AppLanguage.ARABIC) {
            safeLeft + radius + 16f
        } else {
            safeRight - radius - 16f
        }
        val cx = rawCx.coerceIn(radius + 12f, (w - radius - 12f).coerceAtLeast(radius + 12f))
        val cy = (safeBottom - radius - 16f).coerceIn(radius + 12f, (h - radius - 12f).coerceAtLeast(radius + 12f))

        val (speedVal, unitText) = computeCarSpeedDisplay(snap.speedKmh, snap.distanceUnit, snap.language)
        val speedLimit = snap.currentSpeedLimitKmh ?: extractSpeedLimitKmh(snap.activeRoadAlert)
        val overLimit = speedLimit != null && speedLimit in 5..140 && snap.speedKmh > speedLimit.toFloat()

        // Smooth 1-second fade-in / fade-out dark-red ring animation while exceeding posted speed limit (SILENT!)
        val overspeedPulseAlpha = if (overLimit) {
            val phaseSec = (SystemClock.uptimeMillis() % 2000L) / 1000.0
            val wave = (1.0 - cos(phaseSec * PI)) * 0.5 // 0 -> 1 over 1s, 1 -> 0 over next 1s
            (0.20f + 0.80f * wave.toFloat()).coerceIn(0.20f, 1.0f)
        } else {
            1.0f
        }
        val darkRedBase = Color.parseColor("#8B0000")
        val ringColor = if (overLimit) {
            Color.argb(
                (overspeedPulseAlpha * 255f).roundToInt().coerceIn(50, 255),
                Color.red(darkRedBase),
                Color.green(darkRedBase),
                Color.blue(darkRedBase)
            )
        } else {
            Color.parseColor("#0A8A65")
        }

        val darkDial = isDark || isRealistic
        speedBgPaint.color = if (darkDial) Color.argb(242, 18, 30, 26) else Color.argb(248, 255, 254, 250)
        speedTrackPaint.color = if (darkDial) Color.argb(90, 255, 255, 255) else Color.argb(42, 20, 35, 29)
        speedRingPaint.color = ringColor
        speedValuePaint.color = when {
            overLimit -> darkRedBase
            darkDial -> Color.WHITE
            else -> Color.parseColor("#14231D")
        }
        speedUnitPaint.color = when {
            overLimit -> darkRedBase
            darkDial -> Color.parseColor("#C2DDD1")
            else -> Color.parseColor("#4E5D57")
        }

        // Pulsing dark-red outer halo synced with 1s fade-in / fade-out while overspeeding
        if (overLimit) {
            circleFillPaint.color = Color.argb(
                (overspeedPulseAlpha * 115f).roundToInt().coerceIn(20, 120),
                139, 0, 0
            )
            canvas.drawCircle(cx, cy, radius + 7f, circleFillPaint)
            if (!overspeedPulseScheduled && surface?.isValid == true) {
                overspeedPulseScheduled = true
                mainHandler.postDelayed(overspeedPulseRunnable, 40L)
            }
        }

        canvas.drawCircle(cx, cy + 4f, radius + 2f, speedShadowPaint)
        canvas.drawCircle(cx, cy, radius, speedBgPaint)

        // Full outer ring when overspeeding (turns the entire speedometer ring dark red!),
        // or crisp 270-degree emerald arc gauge when cruising within the speed limit
        val inset = 5.5f
        gaugeRect.set(cx - radius + inset, cy - radius + inset, cx + radius - inset, cy + radius - inset)
        if (overLimit) {
            canvas.drawArc(gaugeRect, 0f, 360f, false, speedRingPaint)
        } else {
            canvas.drawArc(gaugeRect, 135f, 270f, false, speedTrackPaint)
            val sweep = (snap.speedKmh / 140f).coerceIn(0.06f, 1f) * 270f
            canvas.drawArc(gaugeRect, 135f, sweep, false, speedRingPaint)
        }

        speedValuePaint.textSize = radius * 0.72f
        speedUnitPaint.textSize = radius * 0.29f
        canvas.drawText(speedVal.toString(), cx, cy + radius * 0.14f, speedValuePaint)
        canvas.drawText(unitText, cx, cy + radius * 0.52f, speedUnitPaint)

        // Authentic Saudi Circular Red Speed-Limit Sign directly ON TOP OF the Speedometer (HERE WeGo / Sygic style)
        if (speedLimit != null && speedLimit in 5..140) {
            val slR = radius * 0.56f
            val slCx = cx
            val slCy = cy - radius - slR - 8f
            if (slCy >= slR + 8f) {
                canvas.drawCircle(slCx, slCy + 2f, slR + 2f, speedShadowPaint)
                circleFillPaint.color = Color.WHITE
                canvas.drawCircle(slCx, slCy, slR + 1.5f, circleFillPaint)
                circleStrokePaint.strokeWidth = slR * 0.24f
                circleStrokePaint.color = if (overLimit) darkRedBase else Color.parseColor("#D32F2F")
                canvas.drawCircle(slCx, slCy, slR - (circleStrokePaint.strokeWidth * 0.5f), circleStrokePaint)
                pillTextPaint.textAlign = Paint.Align.CENTER
                pillTextPaint.textSize = if (speedLimit >= 100) slR * 0.80f else slR * 0.92f
                pillTextPaint.color = Color.parseColor("#111815")
                canvas.drawText(speedLimit.toString(), slCx, slCy + pillTextPaint.textSize * 0.35f, pillTextPaint)
            }
        }
    }

    private fun drawCarRecenterPill(
        canvas: Canvas,
        snap: CarNavigationSnapshot,
        w: Float,
        h: Float,
        darkBase: Boolean
    ) {
        // Only show on-surface Recenter pill in Pan Mode (when AA hides the main ActionStrip)
        // so there is ALWAYS strictly 1 Recenter button on screen, never 2!
        if (!isInPanMode || followGps) {
            recenterPillRect.setEmpty()
            return
        }
        val isCompactSplit = w <= 560f
        val safe = stableArea?.takeIf { it.width() > 80 && it.height() > 80 }
            ?: visibleArea?.takeIf { it.width() > 80 && it.height() > 80 }
        val safeLeft = safe?.left?.toFloat() ?: 0f
        val safeRight = safe?.right?.toFloat() ?: w
        val safeBottom = safe?.bottom?.toFloat() ?: h

        val isAr = snap.language == AppLanguage.ARABIC
        val text = if (isAr) "إعادة التمركز" else "Recenter"
        pillTextPaint.textSize = if (isCompactSplit) 18f else 20f
        val pillW = (pillTextPaint.measureText(text) + 52f).coerceIn(124f, 198f)
        val pillH = if (isCompactSplit) 38f else 42f
        val left = if (isAr) {
            (safeRight - pillW - 14f).coerceIn(12f, (w - pillW - 12f).coerceAtLeast(12f))
        } else {
            (safeLeft + 14f).coerceIn(12f, (w - pillW - 12f).coerceAtLeast(12f))
        }
        val top = (safeBottom - pillH - 16f).coerceIn(12f, (h - pillH - 12f).coerceAtLeast(12f))

        recenterPillRect.set(left, top, left + pillW, top + pillH)
        pillRect.set(left, top + 2f, left + pillW, top + pillH + 2f)
        circleFillPaint.color = Color.argb(72, 0, 0, 0)
        canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, circleFillPaint)

        speedBgPaint.color = if (darkBase) Color.argb(244, 10, 107, 79) else Color.argb(248, 255, 254, 250)
        canvas.drawRoundRect(recenterPillRect, pillH * 0.5f, pillH * 0.5f, speedBgPaint)
        circleStrokePaint.strokeWidth = 2f
        circleStrokePaint.color = if (darkBase) Color.parseColor("#E5BD64") else Color.parseColor("#0A6B4F")
        canvas.drawRoundRect(recenterPillRect, pillH * 0.5f, pillH * 0.5f, circleStrokePaint)

        // Small crosshair dot
        val iconColor = if (darkBase) Color.WHITE else Color.parseColor("#0A6B4F")
        val icx = left + 22f
        val icy = top + pillH * 0.5f
        circleStrokePaint.strokeWidth = 2f
        circleStrokePaint.color = iconColor
        canvas.drawCircle(icx, icy, 6.5f, circleStrokePaint)
        circleFillPaint.color = iconColor
        canvas.drawCircle(icx, icy, 2.4f, circleFillPaint)

        pillTextPaint.textAlign = Paint.Align.LEFT
        pillTextPaint.color = iconColor
        canvas.drawText(text, left + 36f, icy + 6.5f, pillTextPaint)
    }

    private fun drawCarPois(
        canvas: Canvas,
        snap: CarNavigationSnapshot,
        w: Float,
        h: Float,
        darkBase: Boolean,
        projectX: (Double, Double) -> Float,
        projectY: (Double, Double) -> Float
    ) {
        val pool = if (snap.liveNeighborhoodPois.isNotEmpty()) {
            snap.liveNeighborhoodPois + SaudiAtlasData.mapPoiPlaces
        } else {
            SaudiAtlasData.mapPoiPlaces
        }
        var count = 0
        val minDistSq = 72f * 72f
        labelPaint.color = if (darkBase) Color.WHITE else Color.parseColor("#15201B")
        labelPaint.setShadowLayer(6f, 0f, 0f, if (darkBase) Color.BLACK else Color.WHITE)

        for (poi in pool) {
            if (count >= drawnPoiXs.size) break
            val x = projectX(poi.location.latitude, poi.location.longitude)
            val y = projectY(poi.location.latitude, poi.location.longitude)
            if (x < 28f || x > w - 28f || y < 28f || y > h - 28f) continue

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
                PlaceCategory.SERVICED_APARTMENT -> Color.parseColor("#4F46E5")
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

            // Soft drop shadow + crisp white ring + tinted circular badge
            circleFillPaint.color = Color.argb(65, 0, 0, 0)
            canvas.drawCircle(x, y + 2f, 15.5f, circleFillPaint)
            circleFillPaint.color = Color.WHITE
            canvas.drawCircle(x, y, 15f, circleFillPaint)
            circleFillPaint.color = color
            canvas.drawCircle(x, y, 12.2f, circleFillPaint)

            drawPoiVectorGlyph(canvas, x, y, poi.category)

            if (zoomLevel >= 15.0) {
                val label = poi.displayName(snap.language).let {
                    if (it.length > 18) it.take(17) + "…" else it
                }
                canvas.drawText(label, x + 20f, y + 7f, labelPaint)
            }
        }
    }

    private fun drawPoiVectorGlyph(canvas: Canvas, x: Float, y: Float, category: PlaceCategory) {
        glyphPaint.color = Color.WHITE
        glyphStrokePaint.color = Color.WHITE
        glyphStrokePaint.strokeWidth = 2.0f
        when (category) {
            PlaceCategory.HOSPITAL -> {
                canvas.drawLine(x - 5f, y, x + 5f, y, glyphStrokePaint)
                canvas.drawLine(x, y - 5f, x, y + 5f, glyphStrokePaint)
            }
            PlaceCategory.PHARMACY -> {
                canvas.save()
                canvas.rotate(-35f, x, y)
                canvas.drawRoundRect(x - 5.5f, y - 2.6f, x + 5.5f, y + 2.6f, 2.6f, 2.6f, glyphStrokePaint)
                canvas.drawLine(x, y - 2.6f, x, y + 2.6f, glyphStrokePaint)
                canvas.restore()
            }
            PlaceCategory.MOSQUE -> {
                canvas.drawArc(x - 5.2f, y - 4.5f, x + 5.2f, y + 5.2f, 180f, 180f, true, glyphPaint)
                canvas.drawLine(x, y - 7f, x, y - 4f, glyphStrokePaint)
            }
            PlaceCategory.RESTAURANT -> {
                canvas.drawLine(x - 3f, y - 5f, x - 3f, y + 5f, glyphStrokePaint)
                canvas.drawLine(x + 3f, y - 5f, x + 3f, y + 5f, glyphStrokePaint)
                canvas.drawLine(x - 5f, y - 2f, x - 1f, y - 2f, glyphStrokePaint)
            }
            PlaceCategory.SERVICED_APARTMENT -> {
                canvas.drawRoundRect(x - 4.5f, y - 5.5f, x + 4.5f, y + 5.5f, 1.2f, 1.2f, glyphStrokePaint)
                canvas.drawRect(x - 2.5f, y - 3.5f, x - 0.8f, y - 1.5f, glyphPaint)
                canvas.drawRect(x + 0.8f, y - 3.5f, x + 2.5f, y - 1.5f, glyphPaint)
                canvas.drawRect(x - 2.5f, y - 0.2f, x - 0.8f, y + 1.8f, glyphPaint)
                canvas.drawRect(x + 0.8f, y - 0.2f, x + 2.5f, y + 1.8f, glyphPaint)
            }
            PlaceCategory.CAFE -> {
                canvas.drawRoundRect(x - 4.8f, y - 2f, x + 3.2f, y + 4.5f, 1.5f, 1.5f, glyphPaint)
                canvas.drawArc(x + 2f, y - 1f, x + 6f, y + 3f, -90f, 180f, false, glyphStrokePaint)
            }
            PlaceCategory.FUEL -> {
                canvas.drawRoundRect(x - 4.5f, y - 5f, x + 2.5f, y + 5f, 1.2f, 1.2f, glyphPaint)
                canvas.drawLine(x + 3.5f, y - 3f, x + 5.5f, y + 3f, glyphStrokePaint)
            }
            PlaceCategory.MALL -> {
                canvas.drawRect(x - 4.5f, y - 2f, x + 4.5f, y + 5f, glyphPaint)
                canvas.drawArc(x - 2.8f, y - 6f, x + 2.8f, y + 0.5f, 180f, 180f, false, glyphStrokePaint)
            }
            PlaceCategory.GROCERY -> {
                canvas.drawLine(x - 5.5f, y - 3f, x + 4.5f, y - 3f, glyphStrokePaint)
                canvas.drawLine(x - 4f, y - 3f, x - 2.5f, y + 3f, glyphStrokePaint)
                canvas.drawLine(x + 4.5f, y - 3f, x + 3f, y + 3f, glyphStrokePaint)
                canvas.drawLine(x - 2.5f, y + 3f, x + 3f, y + 3f, glyphStrokePaint)
            }
            PlaceCategory.PARK -> {
                canvas.drawCircle(x, y - 1.5f, 4.4f, glyphPaint)
                canvas.drawLine(x, y + 2.5f, x, y + 6f, glyphStrokePaint)
            }
            PlaceCategory.SCHOOL, PlaceCategory.UNIVERSITY -> {
                iconPath.rewind()
                iconPath.moveTo(x, y - 4.5f)
                iconPath.lineTo(x + 6f, y - 1f)
                iconPath.lineTo(x, y + 2.5f)
                iconPath.lineTo(x - 6f, y - 1f)
                iconPath.close()
                canvas.drawPath(iconPath, glyphPaint)
                canvas.drawLine(x + 5f, y, x + 5f, y + 4.5f, glyphStrokePaint)
            }
            PlaceCategory.BOOKSTORE -> {
                canvas.drawRect(x - 5f, y - 4f, x + 5f, y + 4f, glyphStrokePaint)
                canvas.drawLine(x, y - 4f, x, y + 4f, glyphStrokePaint)
            }
            PlaceCategory.AIRPORT -> {
                canvas.drawLine(x, y - 5.5f, x, y + 5.5f, glyphStrokePaint)
                canvas.drawLine(x - 5.5f, y - 0.5f, x + 5.5f, y - 0.5f, glyphStrokePaint)
                canvas.drawLine(x - 2.5f, y + 4f, x + 2.5f, y + 4f, glyphStrokePaint)
            }
            PlaceCategory.RAILWAY -> {
                canvas.drawLine(x - 4f, y + 4.5f, x - 4f, y - 4.5f, glyphStrokePaint)
                canvas.drawLine(x + 4f, y + 4.5f, x + 4f, y - 4.5f, glyphStrokePaint)
                canvas.drawLine(x - 4f, y - 4.5f, x, y + 1f, glyphStrokePaint)
                canvas.drawLine(x + 4f, y - 4.5f, x, y + 1f, glyphStrokePaint)
            }
            PlaceCategory.BUS_STOP -> {
                canvas.drawRoundRect(x - 4.5f, y - 5f, x + 4.5f, y + 4f, 1.5f, 1.5f, glyphStrokePaint)
                canvas.drawLine(x - 4.5f, y, x + 4.5f, y, glyphStrokePaint)
            }
            PlaceCategory.CEMETERY -> {
                canvas.drawLine(x - 4.5f, y + 4.5f, x + 4.5f, y + 4.5f, glyphStrokePaint)
                canvas.drawArc(x - 3.6f, y - 5f, x + 3.6f, y + 2f, 180f, 180f, false, glyphStrokePaint)
            }
            else -> {
                canvas.drawCircle(x, y, 3.6f, glyphPaint)
            }
        }
    }

    private fun drawDestinationPin(
        canvas: Canvas,
        x: Float,
        y: Float,
        label: String,
        darkBase: Boolean
    ) {
        val headY = y - 30f
        circleFillPaint.color = Color.argb(60, 0, 0, 0)
        canvas.drawOval(x - 10f, y - 3f, x + 10f, y + 4f, circleFillPaint)

        pinTailPath.rewind()
        pinTailPath.moveTo(x, y)
        pinTailPath.lineTo(x - 14f, headY + 5f)
        pinTailPath.lineTo(x + 14f, headY + 5f)
        pinTailPath.close()
        circleFillPaint.color = Color.parseColor("#C9382B")
        canvas.drawPath(pinTailPath, circleFillPaint)
        circleFillPaint.color = Color.parseColor("#E5BD64")
        canvas.drawCircle(x, headY, 18f, circleFillPaint)
        circleFillPaint.color = Color.parseColor("#C9382B")
        canvas.drawCircle(x, headY, 14.5f, circleFillPaint)
        circleFillPaint.color = Color.WHITE
        canvas.drawCircle(x, headY, 5.2f, circleFillPaint)

        labelPaint.color = if (darkBase) Color.WHITE else Color.parseColor("#15201B")
        labelPaint.setShadowLayer(6f, 0f, 0f, if (darkBase) Color.BLACK else Color.WHITE)
        canvas.drawText(label, x + 24f, headY + 7f, labelPaint)
    }

    private fun drawNavChevron(canvas: Canvas, x: Float, y: Float, headingDeg: Float) {
        canvas.save()
        canvas.rotate(headingDeg, x, y)

        // Subtle modern forward heading light cone
        conePaint.shader = LinearGradient(
            x, y - 10f, x, y - 82f,
            Color.argb(85, 26, 115, 232),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        conePath.rewind()
        conePath.moveTo(x - 8f, y - 10f)
        conePath.lineTo(x - 36f, y - 82f)
        conePath.lineTo(x + 36f, y - 82f)
        conePath.lineTo(x + 8f, y - 10f)
        conePath.close()
        canvas.drawPath(conePath, conePaint)
        canvas.restore()

        val rx = 30f
        val ry = 21f
        circleFillPaint.color = Color.argb(72, 0, 0, 0)
        canvas.drawOval(x - rx, y - ry + 4f, x + rx, y + ry + 4f, circleFillPaint)
        circleFillPaint.color = Color.parseColor("#FFFEFA")
        canvas.drawOval(x - rx, y - ry, x + rx, y + ry, circleFillPaint)
        circleStrokePaint.strokeWidth = 2.4f
        circleStrokePaint.color = Color.parseColor("#C59632")
        canvas.drawOval(x - rx, y - ry, x + rx, y + ry, circleStrokePaint)

        canvas.save()
        canvas.rotate(headingDeg, x, y)
        val tipY = y - 17f
        val wingY = y + 12f
        val wingX = 14.5f
        val notchY = y + 5f

        arrowSidePath.rewind()
        arrowSidePath.moveTo(x - wingX, wingY)
        arrowSidePath.lineTo(x, notchY)
        arrowSidePath.lineTo(x + wingX, wingY)
        arrowSidePath.lineTo(x + wingX, wingY + 4.5f)
        arrowSidePath.lineTo(x, notchY + 4.5f)
        arrowSidePath.lineTo(x - wingX, wingY + 4.5f)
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

    companion object {
        private const val TILE_SIZE_PX = 320.0
    }
}
