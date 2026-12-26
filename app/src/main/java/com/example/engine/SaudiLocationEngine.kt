package com.example.engine

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.model.*
import com.google.android.gms.location.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs

/**
 * Real device GPS / GNSS positioning and hardware compass orientation engine.
 * Combines FusedLocationProviderClient, LocationManager GNSS constellation status
 * (GPS, Galileo, GLONASS, BeiDou), and SensorManager Rotation Vector / Magnetometer.
 *
 * STRICT RULE: Never generates or simulates fake GPS coordinates.
 */
class SaudiLocationEngine(private val context: Context) {

    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)
    private val locationManager: LocationManager? =
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val sensorManager: SensorManager? =
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private val _telemetry = MutableStateFlow(GpsTelemetry())
    val telemetry: StateFlow<GpsTelemetry> = _telemetry.asStateFlow()

    private val _devicePitchDegrees = MutableStateFlow(0f)
    val devicePitchDegrees: StateFlow<Float> = _devicePitchDegrees.asStateFlow()

    private var isLocationActive = false
    private var isSensorActive = false
    private var watchdogJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var activeRouteGeometry: List<GeoPoint> = emptyList()
    private var mapMatchingEnabled: Boolean = true
    @Volatile private var isWalkingMode: Boolean = false
    @Volatile private var activeNavigationMode: Boolean = false
    @Volatile private var pitchTrackingEnabled: Boolean = false
    @Volatile private var lastGnssEmitMs: Long = 0L

    // Fallback accelerometer + magnetometer buffers
    private var lastGravity: FloatArray? = null
    private var lastGeomagnetic: FloatArray? = null

    // Speedometer smoothing & displacement-fallback tracking for high-accuracy live speed
    private var lastSpeedFixPoint: GeoPoint? = null
    private var lastSpeedFixTimeMs: Long = 0L
    private var smoothedSpeedMps: Float? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            scope.launch { handleRealLocation(loc) }
        }

        override fun onLocationAvailability(availability: LocationAvailability) {
            if (!availability.isLocationAvailable) {
                val now = System.currentTimeMillis()
                if (shouldMarkRecovering(now, isAvailable = false)) {
                    _telemetry.update { current ->
                        if (current.rawLocation != null) {
                            current.copy(signalState = GpsSignalState.SIGNAL_LOST_RECOVERING)
                        } else {
                            current.copy(signalState = GpsSignalState.SEARCHING)
                        }
                    }
                }
            } else {
                _telemetry.update { current ->
                    if (current.rawLocation != null && current.signalState == GpsSignalState.SIGNAL_LOST_RECOVERING) {
                        current.copy(signalState = GpsSignalState.ACTIVE_FIX)
                    } else current
                }
            }
        }
    }

    private val fallbackGpsListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            scope.launch { handleRealLocation(location) }
        }

        override fun onProviderDisabled(provider: String) {
            if (provider == LocationManager.GPS_PROVIDER) {
                _telemetry.update {
                    if (it.rawLocation == null) it.copy(signalState = GpsSignalState.PROVIDER_DISABLED) else it
                }
            }
        }
    }

    private val gnssCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            val now = System.currentTimeMillis()
            // Throttle GNSS satellite count refreshes to once every 3s (never spam UI recompositions while driving)
            if (now - lastGnssEmitMs < 3_000L) return
            lastGnssEmitMs = now

            var gps = 0
            var galileo = 0
            var glonass = 0
            var beidou = 0
            var used = 0
            val total = status.satelliteCount
            for (i in 0 until total) {
                if (status.usedInFix(i)) used++
                when (status.getConstellationType(i)) {
                    GnssStatus.CONSTELLATION_GPS -> gps++
                    GnssStatus.CONSTELLATION_GALILEO -> galileo++
                    GnssStatus.CONSTELLATION_GLONASS -> glonass++
                    GnssStatus.CONSTELLATION_BEIDOU -> beidou++
                }
            }
            _telemetry.update {
                it.copy(
                    gnssStats = GnssConstellationStats(
                        gpsCount = gps,
                        galileoCount = galileo,
                        glonassCount = glonass,
                        beidouCount = beidou,
                        usedInFixTotal = used,
                        visibleTotal = total
                    )
                )
            }
        }
    }

    private val sensorListener = object : SensorEventListener {
        private val rotationMatrix = FloatArray(9)
        private val orientationAngles = FloatArray(3)
        private var smoothedAzimuth = 0f
        private var hasSmoothed = false
        private var lastEmittedAzimuth = Float.NaN
        private var lastCompassEmitMs = 0L
        private var lastEmittedPitch = Float.NaN
        private var lastPitchEmitMs = 0L

        override fun onSensorChanged(event: SensorEvent) {
            // During active turn-by-turn navigation (non-AR), heading comes from route tangent + GPS course;
            // completely ignore magnetometer ticks so sensors NEVER flood the main UI thread!
            if (activeNavigationMode && !pitchTrackingEnabled) return

            when (event.sensor.type) {
                Sensor.TYPE_ROTATION_VECTOR -> {
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    SensorManager.getOrientation(rotationMatrix, orientationAngles)
                    val azimuthDeg = ((Math.toDegrees(orientationAngles[0].toDouble()) + 360.0) % 360.0).toFloat()
                    val pitchDeg = Math.toDegrees(orientationAngles[1].toDouble()).toFloat()
                    updateCompass(azimuthDeg, pitchDeg)
                }
                Sensor.TYPE_ACCELEROMETER -> {
                    lastGravity = event.values.clone()
                    computeFallbackCompass()
                }
                Sensor.TYPE_MAGNETIC_FIELD -> {
                    lastGeomagnetic = event.values.clone()
                    computeFallbackCompass()
                }
            }
        }

        private fun computeFallbackCompass() {
            val g = lastGravity ?: return
            val m = lastGeomagnetic ?: return
            if (SensorManager.getRotationMatrix(rotationMatrix, null, g, m)) {
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                val azimuthDeg = ((Math.toDegrees(orientationAngles[0].toDouble()) + 360.0) % 360.0).toFloat()
                val pitchDeg = Math.toDegrees(orientationAngles[1].toDouble()).toFloat()
                updateCompass(azimuthDeg, pitchDeg)
            }
        }

        private fun updateCompass(azimuth: Float, pitch: Float) {
            val now = System.currentTimeMillis()
            if (!hasSmoothed) {
                smoothedAzimuth = azimuth
                hasSmoothed = true
            } else {
                val delta = GeoMath.normalizeAngleDiff(azimuth, smoothedAzimuth)
                smoothedAzimuth = (smoothedAzimuth + delta * 0.22f + 360f) % 360f
            }

            if (pitchTrackingEnabled && now - lastPitchEmitMs >= 80L) {
                if (lastEmittedPitch.isNaN() || abs(pitch - lastEmittedPitch) >= 1.5f) {
                    lastPitchEmitMs = now
                    lastEmittedPitch = pitch
                    _devicePitchDegrees.value = pitch
                }
            }

            if (!activeNavigationMode && now - lastCompassEmitMs >= 140L) {
                val angleDiff = if (lastEmittedAzimuth.isNaN()) 999f else abs(GeoMath.normalizeAngleDiff(smoothedAzimuth, lastEmittedAzimuth))
                if (angleDiff >= 2.5f) {
                    lastCompassEmitMs = now
                    lastEmittedAzimuth = smoothedAzimuth
                    _telemetry.update {
                        it.copy(
                            compassHeadingDegrees = smoothedAzimuth,
                            isCompassReliable = true
                        )
                    }
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
            if (accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE && !activeNavigationMode) {
                _telemetry.update { it.copy(isCompassReliable = false) }
            }
        }
    }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun updateMapMatchingContext(routeGeometry: List<GeoPoint>, enabled: Boolean) {
        activeRouteGeometry = routeGeometry
        mapMatchingEnabled = enabled
    }

    /**
     * Switches map-matching snap radius and walking movement responsiveness when walking vs driving.
     */
    fun setWalkingMode(walking: Boolean) {
        isWalkingMode = walking
    }

    /**
     * Pauses magnetometer/compass UI updates while active turn-by-turn navigation is running
     * (driving uses route forward tangent + GPS course, never noisy stationary compass ticks).
     */
    fun setActiveNavigationMode(active: Boolean) {
        activeNavigationMode = active
    }

    /**
     * Enables device pitch tracking strictly for AR Walking mode so pitch sensors never trigger
     * full-app recompositions during standard map browsing or driving.
     */
    fun setPitchTrackingEnabled(enabled: Boolean) {
        pitchTrackingEnabled = enabled
    }

    /**
     * Pure satellite-lock guard: ignores spurious Android/Samsung `isLocationAvailable=false`
     * flickers while hardware GNSS satellites are locked (>= 3) or a real fix arrived within 45s.
     */
    internal fun shouldMarkRecovering(nowMs: Long, isAvailable: Boolean): Boolean {
        if (isAvailable) return false
        val current = _telemetry.value
        val raw = current.rawLocation ?: return true
        @Suppress("UNUSED_VARIABLE")
        val hasFix = raw
        val fixAgeMs = if (current.lastFixTimestampMillis > 0L) nowMs - current.lastFixTimestampMillis else Long.MAX_VALUE
        if (fixAgeMs < 45_000L) return false
        if (current.gnssStats.usedInFixTotal >= 3) return false
        return true
    }

    internal fun seedTelemetryForTests(telemetry: GpsTelemetry) {
        _telemetry.value = telemetry
    }

    @SuppressLint("MissingPermission")
    fun startTracking() {
        startCompassSensors()
        if (!hasLocationPermission()) {
            _telemetry.update { it.copy(signalState = GpsSignalState.PERMISSION_REQUIRED) }
            return
        }
        if (isLocationActive) return
        isLocationActive = true

        val gpsEnabled = runCatching {
            locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true ||
                locationManager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true
        }.getOrDefault(true)

        _telemetry.update {
            it.copy(
                signalState = if (gpsEnabled) GpsSignalState.SEARCHING else GpsSignalState.PROVIDER_DISABLED
            )
        }

        // 1. Query last known real fix if available
        runCatching {
            fusedClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) scope.launch { handleRealLocation(loc) }
            }
        }

        // 2. Request continuous high-accuracy location updates (minDistance=0f so stationary GPS stays locked!)
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
            .setMinUpdateIntervalMillis(600L)
            .setMinUpdateDistanceMeters(0f)
            .setGranularity(Granularity.GRANULARITY_FINE)
            .setWaitForAccurateLocation(false)
            .build()

        runCatching {
            fusedClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        }

        // 3. Register raw GPS_PROVIDER listener (0f minDistance) & GNSS constellation monitor for always-on satellite lock
        runCatching {
            if (locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000L,
                    0f,
                    fallbackGpsListener,
                    Looper.getMainLooper()
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                locationManager?.registerGnssStatusCallback(context.mainExecutor, gnssCallback)
            } else {
                @Suppress("DEPRECATION")
                locationManager?.registerGnssStatusCallback(gnssCallback, android.os.Handler(Looper.getMainLooper()))
            }
        }

        // 4. Proactive keep-alive satellite lock watchdog (never drops to Recovering while satellites are locked!)
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            while (isActive) {
                delay(8_000L)
                val current = _telemetry.value
                val now = System.currentTimeMillis()
                val ageMs = if (current.lastFixTimestampMillis > 0L) now - current.lastFixTimestampMillis else Long.MAX_VALUE
                if (ageMs > 20_000L && hasLocationPermission()) {
                    // Gently poke GNSS hardware for a fresh fix without flickering UI
                    runCatching {
                        fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                            .addOnSuccessListener { loc -> if (loc != null) scope.launch { handleRealLocation(loc) } }
                    }
                }
                if (current.signalState == GpsSignalState.ACTIVE_FIX && shouldMarkRecovering(now, isAvailable = false)) {
                    _telemetry.update { it.copy(signalState = GpsSignalState.SIGNAL_LOST_RECOVERING) }
                }
            }
        }
    }

    private fun startCompassSensors() {
        if (isSensorActive) return
        val sm = sensorManager ?: return
        val rotVector = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rotVector != null) {
            sm.registerListener(sensorListener, rotVector, SensorManager.SENSOR_DELAY_NORMAL)
            isSensorActive = true
        } else {
            val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val mag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
            if (acc != null && mag != null) {
                sm.registerListener(sensorListener, acc, SensorManager.SENSOR_DELAY_NORMAL)
                sm.registerListener(sensorListener, mag, SensorManager.SENSOR_DELAY_NORMAL)
                isSensorActive = true
            }
        }
    }

    fun stopTracking() {
        if (isLocationActive) {
            runCatching { fusedClient.removeLocationUpdates(locationCallback) }
            runCatching { locationManager?.removeUpdates(fallbackGpsListener) }
            runCatching { locationManager?.unregisterGnssStatusCallback(gnssCallback) }
            isLocationActive = false
        }
        if (isSensorActive) {
            runCatching { sensorManager?.unregisterListener(sensorListener) }
            isSensorActive = false
        }
        watchdogJob?.cancel()
    }

    internal fun handleRealLocation(location: Location) {
        val raw = GeoPoint(location.latitude, location.longitude)
        val nowMs = if (location.time > 0L) location.time else System.currentTimeMillis()
        val accuracy = if (location.hasAccuracy()) location.accuracy else 25f

        // 1. Hardware Doppler speed (most accurate) with displacement/delta-time fallback
        var instantSpeedMps: Float? = null
        var derivedBearing: Float? = null

        if (location.hasSpeed() && location.speed >= 0f && accuracy <= 65f) {
            instantSpeedMps = location.speed
        }

        val prevPt = lastSpeedFixPoint
        val prevTime = lastSpeedFixTimeMs
        var recentDistMeters = 0.0
        var recentDtSec = 0.0
        if (prevPt != null && prevTime > 0L) {
            val dtSec = (nowMs - prevTime) / 1000.0
            if (dtSec in 0.4..12.0) {
                val distMeters = GeoMath.distanceMeters(prevPt, raw)
                recentDistMeters = distMeters
                recentDtSec = dtSec
                if (instantSpeedMps == null && accuracy <= 50f) {
                    // Reject GPS jitter smaller than a fraction of the accuracy radius when stationary
                    val minJitter = if (isWalkingMode) (accuracy * 0.25).coerceIn(1.2, 5.0) else (accuracy * 0.40).coerceIn(1.8, 9.0)
                    val effectiveDist = if (distMeters < minJitter) 0.0 else distMeters
                    val calcSpeed = (effectiveDist / dtSec).toFloat()
                    if (calcSpeed in 0f..55f) {
                        instantSpeedMps = calcSpeed
                    }
                }
                if (distMeters >= 2.0) {
                    derivedBearing = GeoMath.bearingDegrees(prevPt, raw)
                }
            }
        }
        lastSpeedFixPoint = raw
        lastSpeedFixTimeMs = nowMs

        // 2. Exponential low-pass smoothing + responsive walking deadband (< 0.9 km/h -> 0 km/h)
        val hasReliableSpeed = instantSpeedMps != null
        val speedMps: Float? = if (instantSpeedMps != null) {
            val clamped = if (instantSpeedMps < 0.25f) 0f else instantSpeedMps.coerceAtMost(60f)
            val prev = smoothedSpeedMps
            val smoothed = when {
                clamped == 0f -> 0f
                prev == null -> clamped
                abs(clamped - prev) > 8f -> clamped // Fast reaction on hard brake/acceleration
                else -> prev * 0.55f + clamped * 0.45f
            }
            smoothedSpeedMps = smoothed
            smoothed
        } else {
            smoothedSpeedMps
        }

        val moving = (speedMps ?: 0f) > 0.35f || (recentDtSec in 0.4..6.0 && recentDistMeters >= 2.2)
        val bearing = when {
            location.hasBearing() && (moving || location.bearing != 0f) -> location.bearing
            moving && derivedBearing != null -> derivedBearing
            else -> null
        }
        val altitude = if (location.hasAltitude()) location.altitude else null

        // Strict heading-aligned road map-matching: locks smoothly onto lane geometry across real
        // urban/highway GPS drift (up to 28..42m) while immediately un-snapping if the driver turns
        // onto a different street (> 75° divergence) so wrong turns trigger instant rerouting!
        val maxSnapMeters = if (isWalkingMode) {
            15.0
        } else {
            maxOf(28.0, minOf(accuracy.toDouble() * 1.15, 42.0))
        }
        var matched: GeoPoint? = null
        var isMatched = false
        if (mapMatchingEnabled && activeRouteGeometry.size >= 2) {
            val moveBearing = if (moving && bearing != null) bearing else null
            val snap = GeoMath.snapToPolylineHeadingAware(raw, activeRouteGeometry, moveBearing)
            if (snap != null && snap.distanceMeters <= maxSnapMeters) {
                val segBearing = GeoMath.bearingDegrees(
                    activeRouteGeometry[snap.segmentIndex],
                    activeRouteGeometry[(snap.segmentIndex + 1).coerceAtMost(activeRouteGeometry.lastIndex)]
                )
                val speedKmh = (speedMps ?: 0f) * 3.6f
                val headingAligned = moveBearing == null || speedKmh < 8f ||
                    abs(GeoMath.normalizeAngleDiff(segBearing, moveBearing)) <= 78f
                if (headingAligned) {
                    matched = snap.snappedPoint
                    isMatched = true
                }
            }
        }

        _telemetry.update { current ->
            current.copy(
                signalState = GpsSignalState.ACTIVE_FIX,
                rawLocation = raw,
                matchedLocation = matched,
                isMapMatched = isMatched,
                accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
                speedMetersPerSec = speedMps,
                isSpeedReliable = hasReliableSpeed || speedMps != null,
                altitudeMeters = altitude,
                isAltitudeAvailable = location.hasAltitude(),
                gpsBearingDegrees = bearing,
                isMoving = moving,
                providerName = location.provider,
                lastFixTimestampMillis = System.currentTimeMillis()
            )
        }
    }

    fun hasHardwareCompass(): Boolean {
        val sm = sensorManager ?: return false
        return sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
            (sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null &&
                sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null)
    }
}
