package com.example

import androidx.compose.ui.geometry.Size
import com.example.engine.HybridRoutingEngine
import com.example.engine.LiveTrafficEngine
import com.example.engine.OsmStandardStreetTileProvider
import com.example.engine.RiyadhTransitPlanner
import com.example.engine.SaudiPlaceSearchEngine
import com.example.model.*
import com.example.ui.map.MapProjector
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class SaudiGpsCoreUnitTest {

    @Test
    fun `duration formatter guards against NaN, Infinity, and runaway hours`() {
        assertEquals("1 min", GeoMath.formatDuration(Double.NaN, AppLanguage.ENGLISH))
        assertEquals("1 min", GeoMath.formatDuration(Double.POSITIVE_INFINITY, AppLanguage.ENGLISH))
        assertEquals("1 min", GeoMath.formatDuration(-50.0, AppLanguage.ENGLISH))
        assertEquals("72h", GeoMath.formatDuration(9_999_999_999.0, AppLanguage.ENGLISH))
        assertEquals("12 min", GeoMath.formatDuration(720.0, AppLanguage.ENGLISH))
        assertEquals("12 د", GeoMath.formatDuration(720.0, AppLanguage.ARABIC))
    }

    @Test
    fun `arrival time formatter produces accurate Arabic and English clock arrival labels`() {
        val fixedBaseMillis = 1_700_000_000_000L
        val arLabel = GeoMath.formatArrivalLabel(1800.0, AppLanguage.ARABIC, nowMillis = fixedBaseMillis)
        val enLabel = GeoMath.formatArrivalLabel(1800.0, AppLanguage.ENGLISH, nowMillis = fixedBaseMillis)
        assertTrue("Arabic arrival label should start with الوصول", arLabel.startsWith("الوصول "))
        assertTrue("Arabic arrival label should include ص or م", arLabel.endsWith("ص") || arLabel.endsWith("م"))
        assertTrue("English arrival label should start with Arrive", enLabel.startsWith("Arrive "))
        assertTrue("English arrival label should include AM or PM", enLabel.endsWith("AM") || enLabel.endsWith("PM"))
    }

    @Test
    fun `saudi bounds detector distinguishes Saudi cities from emulator California coordinates`() {
        assertTrue(GeoMath.isInsideSaudiArabia(GeoPoint(24.7136, 46.6753)))  // Riyadh
        assertTrue(GeoMath.isInsideSaudiArabia(GeoPoint(21.4858, 39.1925)))  // Jeddah
        assertTrue(GeoMath.isInsideSaudiArabia(GeoPoint(30.9753, 41.0381)))  // Arar
        assertFalse(GeoMath.isInsideSaudiArabia(GeoPoint(37.4220, -122.0840))) // Mountain View emulator default
    }

    @Test
    fun `default street tile provider is 100 percent keyless OpenStreetMap Standard with OSM France failover`() {
        val url = OsmStandardStreetTileProvider.tileUrl(15, 20632, 14095)
        assertTrue(url.contains("tile.openstreetmap.org"))
        assertFalse("Must never point to API-key-gated Carto", url.contains("cartocdn"))
        assertEquals("osm_standard_street", OsmStandardStreetTileProvider.id)
        assertEquals(19, OsmStandardStreetTileProvider.maxZoom)
        assertTrue(OsmStandardStreetTileProvider.fallbackTileUrl(15, 20632, 14095).contains("tile.openstreetmap.fr/osmfr"))
    }

    @Test
    fun `street-level map projector round-trips tap coordinates accurately`() {
        val center = GeoPoint(24.7136, 46.6753)
        val projector = MapProjector(
            center = center,
            zoom = 15.2,
            bearingDeg = 25f,
            tiltDeg = 40f,
            viewport = Size(1080f, 2200f)
        )
        val target = GeoPoint(24.7180, 46.6810)
        val screen = projector.project(target)
        val unprojected = projector.unproject(screen)
        assertEquals(target.latitude, unprojected.latitude, 0.0005)
        assertEquals(target.longitude, unprojected.longitude, 0.0005)
    }

    @Test
    fun `street-level urban offline routing computes realistic short driving ETA`() = runTest {
        val engine = HybridRoutingEngine()
        val origin = GeoPoint(24.7136, 46.6753)
        val tappedDest = SaudiPlace(
            id = "pin_test",
            nameEn = "Dropped Pin",
            nameAr = "دبوس",
            subtitleEn = "24.7400, 46.6950",
            subtitleAr = "24.7400, 46.6950",
            regionEn = "Riyadh",
            regionAr = "الرياض",
            category = PlaceCategory.DISTRICT,
            location = GeoPoint(24.7400, 46.6950)
        )

        val routes = engine.calculateRoutes(
            origin = origin,
            originName = "Live GPS",
            destination = tappedDest,
            options = RouteOptions(transportMode = TransportMode.DRIVING, preference = RoutePreference.FASTEST),
            allowOnline = false
        )

        assertTrue(routes.isNotEmpty())
        val primary = routes.first()
        assertEquals(RouteSource.OFFLINE_SAUDI_GRAPH, primary.source)
        assertTrue("Urban distance should be realistic (3-8 km)", primary.totalDistanceMeters in 3_000.0..8_500.0)
        assertTrue("Urban driving ETA should be 2-20 minutes", primary.totalDurationSeconds in 120.0..1200.0)
        assertEquals(ManeuverType.ARRIVE, primary.steps.last().maneuver)
    }

    @Test
    fun `bilingual search handles Arabic, English, spelling variants, and National Address`() {
        val search = SaudiPlaceSearchEngine()
        assertTrue(search.searchOffline("Mecca").any { it.id == "city_makkah" })
        assertTrue(search.searchOffline("الرياض").any { it.id == "city_riyadh" })
        assertTrue(GeoMath.isSaudiShortAddress("RRRD2929"))
    }

    @Test
    fun `map matching detects on-route and off-route distances`() {
        val routeLine = listOf(GeoPoint(24.7000, 46.6700), GeoPoint(24.7500, 46.6700))
        val nearSnap = GeoMath.snapToPolyline(GeoPoint(24.7250, 46.6702), routeLine)
        assertNotNull(nearSnap)
        assertTrue(nearSnap!!.distanceMeters < 35.0)

        val farSnap = GeoMath.snapToPolyline(GeoPoint(24.7250, 46.6760), routeLine)
        assertNotNull(farSnap)
        assertTrue(farSnap!!.distanceMeters > 100.0)
    }

    @Test
    fun `keyless traffic engine never fabricates traffic`() = runTest {
        val status = LiveTrafficEngine().fetchLiveTrafficAround(GeoPoint(24.7136, 46.6753), isOnline = false)
        assertTrue(status is TrafficStatus.Unavailable)
    }

    @Test
    fun `offline Saudi POI atlas includes malls, hotels, mosques, hospitals, and fuel across regions`() {
        val pois = com.example.data.saudi.SaudiAtlasData.mapPoiPlaces
        assertTrue("Should include at least 20 Saudi malls", pois.count { it.category == PlaceCategory.MALL } >= 20)
        assertTrue("Should include at least 12 Saudi hotels", pois.count { it.category == PlaceCategory.HOTEL } >= 12)
        assertTrue("Should include mosques", pois.count { it.category == PlaceCategory.MOSQUE } >= 6)
        assertTrue("Should include hospitals", pois.count { it.category == PlaceCategory.HOSPITAL } >= 6)
        assertTrue("Should include fuel stations", pois.count { it.category == PlaceCategory.FUEL } >= 6)
        assertTrue("All POIs should lie within Saudi Arabia bounds", pois.all { GeoMath.isInsideSaudiArabia(it.location) })
    }

    @Test
    fun `exact 1 to 1 inverse-projection pan tracks finger direction at 90 deg and 270 deg bearing in 2D and 3D`() {
        val center = GeoPoint(24.7136, 46.6753)
        val anchor = androidx.compose.ui.geometry.Offset(540f, 1100f)
        val swipes = listOf(
            androidx.compose.ui.geometry.Offset(0f, -120f),  // Swipe UP
            androidx.compose.ui.geometry.Offset(0f, 120f),   // Swipe DOWN
            androidx.compose.ui.geometry.Offset(-120f, 0f),  // Swipe LEFT
            androidx.compose.ui.geometry.Offset(120f, 0f)    // Swipe RIGHT
        )
        for (tilt in listOf(0f, 48f)) {
            for (bearing in listOf(0f, 90f, 180f, 270f)) {
                val projector = MapProjector(
                    center = center,
                    zoom = 15.5,
                    bearingDeg = bearing,
                    tiltDeg = tilt,
                    viewport = Size(1080f, 2200f)
                )
                for (pan in swipes) {
                    // Exact formula used in SaudiInteractiveMap.kt:
                    // Finger moved from (anchor - pan) to (anchor).
                    val beforeGeo = projector.unproject(anchor - pan)
                    val afterGeo = projector.unproject(anchor)
                    val newCenter = GeoPoint(
                        center.latitude + (beforeGeo.latitude - afterGeo.latitude),
                        center.longitude + (beforeGeo.longitude - afterGeo.longitude)
                    )
                    val projectorAfter = MapProjector(
                        center = newCenter,
                        zoom = 15.5,
                        bearingDeg = bearing,
                        tiltDeg = tilt,
                        viewport = Size(1080f, 2200f)
                    )
                    // The world point originally under the finger (beforeGeo) MUST now project directly onto `anchor`!
                    val lockedPoint = projectorAfter.project(beforeGeo)
                    assertEquals("X must lock 1:1 to finger (tilt=$tilt, bearing=$bearing, pan=$pan)", anchor.x, lockedPoint.x, 1.5f)
                    assertEquals("Y must lock 1:1 to finger (tilt=$tilt, bearing=$bearing, pan=$pan)", anchor.y, lockedPoint.y, 1.5f)
                }
            }
        }
    }

    @Test
    fun `exactly 5 approved road alerts exist with no stalled vehicle or object on road`() {
        val types = HazardType.entries
        assertEquals(5, types.size)
        assertEquals(
            setOf(
                HazardType.SPEED_CAMERA,
                HazardType.CRASH,
                HazardType.SLOWDOWN,
                HazardType.CONSTRUCTION,
                HazardType.LANE_CLOSURE
            ),
            types.toSet()
        )
        assertTrue(HazardType.SPEED_CAMERA.isSpeedCamera)
        assertFalse(HazardType.CRASH.isSpeedCamera)
        assertFalse(HazardType.SLOWDOWN.isSpeedCamera)
        assertFalse(HazardType.CONSTRUCTION.isSpeedCamera)
        assertFalse(HazardType.LANE_CLOSURE.isSpeedCamera)
    }

    @Test
    fun `all 13 Saudi provinces, towns, and highway speed cameras are bundled offline`() {
        val allPlaces = com.example.data.saudi.SaudiAtlasData.allPlaces
        val regions = allPlaces.map { it.regionEn.lowercase() }.toSet()
        val requiredProvinces = listOf(
            "riyadh", "makkah", "madinah", "eastern", "qassim", "asir",
            "tabuk", "hail", "northern borders", "jazan", "najran", "al-baha", "al-jouf"
        )
        for (province in requiredProvinces) {
            assertTrue("Missing Saudi province: $province", regions.any { it.contains(province) })
        }
        assertTrue(
            "Should include known Saudi highway Saher speed cameras",
            com.example.data.saudi.SaudiAtlasData.knownSpeedCameras.size >= 15
        )
    }

    @Test
    fun `traffic lane classifier colors clear segments Blue, Slowdown Yellow, and Crash Red`() {
        val geom = listOf(
            GeoPoint(24.7000, 46.6700),
            GeoPoint(24.7200, 46.6700),
            GeoPoint(24.7400, 46.6700),
            GeoPoint(24.7600, 46.6700)
        )
        val clearSpans = com.example.data.saudi.SaudiRoadGraph.classifyTrafficSpans(geom, emptyList(), emptyList())
        assertTrue(clearSpans.all { it.condition == RouteLaneCondition.CLEAR_BLUE })

        val now = System.currentTimeMillis()
        val crashReport = CommunityReport(
            id = 1L,
            type = HazardType.CRASH,
            latitude = 24.7300,
            longitude = 46.6700,
            roadLabel = "King Fahd Rd",
            note = "Crash",
            createdAtMillis = now,
            expiresAtMillis = now + 600_000L
        )
        val slowReport = CommunityReport(
            id = 2L,
            type = HazardType.SLOWDOWN,
            latitude = 24.7500,
            longitude = 46.6700,
            roadLabel = "King Fahd Rd",
            note = "Slowdown",
            createdAtMillis = now,
            expiresAtMillis = now + 600_000L
        )
        val mixedSpans = com.example.data.saudi.SaudiRoadGraph.classifyTrafficSpans(
            geom,
            emptyList(),
            listOf(crashReport, slowReport)
        )
        assertTrue(mixedSpans.any { it.condition == RouteLaneCondition.HEAVY_RED })
        assertTrue(mixedSpans.any { it.condition == RouteLaneCondition.MILD_YELLOW })
    }

    @Test
    fun `all 5 transport modes return strictly distinct realistic ETAs for the same Riyadh Airport trip`() = runTest {
        val engine = HybridRoutingEngine()
        val olaya = GeoPoint(24.7115, 46.6744)
        val airport = SaudiPlace(
            id = "airport_ruh",
            nameEn = "King Khalid International Airport",
            nameAr = "مطار الملك خالد الدولي",
            subtitleEn = "Riyadh Airport",
            subtitleAr = "مطار الرياض",
            regionEn = "Riyadh",
            regionAr = "الرياض",
            category = PlaceCategory.AIRPORT,
            location = GeoPoint(24.9576, 46.6988)
        )

        val durations = TransportMode.entries.associateWith { mode ->
            val routes = engine.calculateRoutes(
                origin = olaya,
                originName = "Olaya",
                destination = airport,
                options = RouteOptions(transportMode = mode),
                allowOnline = false
            )
            assertTrue("Mode $mode should produce a route", routes.isNotEmpty())
            routes.first().totalDurationSeconds
        }

        val carSec = durations.getValue(TransportMode.DRIVING)
        val metroSec = durations.getValue(TransportMode.TRANSIT)
        val busSec = durations.getValue(TransportMode.BUS)
        val bikeSec = durations.getValue(TransportMode.CYCLING)
        val walkSec = durations.getValue(TransportMode.WALKING)

        assertTrue("Walk ($walkSec) must be much slower than Bike ($bikeSec)", walkSec > bikeSec * 2.0)
        assertTrue("Bike ($bikeSec) must be slower than Car ($carSec)", bikeSec > carSec * 1.5)
        assertTrue("Bus ($busSec) must be slower than Car ($carSec)", busSec > carSec * 1.2)
        assertEquals("All 5 modes must have distinct rounded minute ETAs", 5, durations.values.map { (it / 60).toInt() }.toSet().size)
        assertTrue("Metro ETA ($metroSec s) should be realistic (15-90 min)", metroSec in 900.0..5400.0)
    }

    @Test
    fun `Riyadh Metro dataset has all 6 official colored lines and connects to King Khalid Airport`() {
        val lines = com.example.data.saudi.RiyadhMetroData.lines
        assertEquals(6, lines.size)
        val lineIds = lines.map { it.id }.toSet()
        assertEquals(setOf("metro_blue", "metro_red", "metro_orange", "metro_yellow", "metro_green", "metro_purple"), lineIds)
        val yellowLine = lines.first { it.id == "metro_yellow" }
        assertTrue(yellowLine.stations.any { it.nameEn.contains("Airport", ignoreCase = true) })
    }

    @Test
    fun `road sanitizer removes generic Road and collapses repeated numeric steps like 492 492 492`() {
        val engine = HybridRoutingEngine()
        assertEquals("" to "", engine.sanitizeRoadName("Road", ""))
        assertEquals("" to "", engine.sanitizeRoadName("Unnamed Road", ""))
        assertEquals("Route 492" to "طريق 492", engine.sanitizeRoadName("", "492"))
        val (sanitizedEn, sanitizedAr) = engine.sanitizeRoadName("King Fahd Road", "65")
        assertEquals("King Fahd Road", sanitizedEn)
        assertFalse("Arabic road name must contain zero Latin letters: $sanitizedAr", SaudiLanguagePurifier.containsLatinLetters(sanitizedAr))
        assertTrue("Arabic road name should translate King Fahd Road", sanitizedAr.contains("الملك فهد"))

        val pt = GeoPoint(24.7136, 46.6753)
        val dest = SaudiPlace("d1", "Airport", "المطار", "", "", "Riyadh", "الرياض", PlaceCategory.AIRPORT, pt)
        val repeated = listOf(
            RouteStep(instructionEn = "Continue on Route 492", instructionAr = "استمر في طريق 492", roadNameEn = "Route 492", roadNameAr = "طريق 492", maneuver = ManeuverType.STRAIGHT, distanceMeters = 300.0, durationSeconds = 20.0, location = pt),
            RouteStep(instructionEn = "Continue on Route 492", instructionAr = "استمر في طريق 492", roadNameEn = "Route 492", roadNameAr = "طريق 492", maneuver = ManeuverType.STRAIGHT, distanceMeters = 400.0, durationSeconds = 25.0, location = pt),
            RouteStep(instructionEn = "Continue on Route 492", instructionAr = "استمر في طريق 492", roadNameEn = "Route 492", roadNameAr = "طريق 492", maneuver = ManeuverType.STRAIGHT, distanceMeters = 500.0, durationSeconds = 30.0, location = pt),
            RouteStep(instructionEn = "Arrive at Airport", instructionAr = "وصلت إلى المطار", roadNameEn = "Airport", roadNameAr = "المطار", maneuver = ManeuverType.ARRIVE, distanceMeters = 0.0, durationSeconds = 0.0, location = pt)
        )
        val collapsed = engine.collapseRedundantSteps(repeated, dest)
        assertEquals(2, collapsed.size)
        assertEquals(1200.0, collapsed.first().distanceMeters, 0.01)
    }

    @Test
    fun `expanded offline Saudi gazetteer finds smaller towns and villages across the Kingdom`() {
        val search = SaudiPlaceSearchEngine()
        assertTrue(search.searchOffline("ساجر").isNotEmpty())
        assertTrue(search.searchOffline("أشيقر").isNotEmpty())
        assertTrue(search.searchOffline("رجال ألمع").isNotEmpty())
        assertTrue(search.searchOffline("مستورة").isNotEmpty())
        assertTrue(search.searchOffline("KAFD Metro").isNotEmpty())
    }

    @Test
    fun `straight-ahead heading-up lock aligns with route forward tangent even when stationary with random compass`() {
        val start = GeoPoint(24.7100, 46.6700)
        val eastPt = GeoPoint(24.7100, 46.6800) // Due East (~90 degrees)
        val dest = SaudiPlace("d_east", "East Dest", "شرق", "", "", "Riyadh", "الرياض", PlaceCategory.DISTRICT, eastPt)
        val route = NavigationRoute(
            id = "r_east",
            originName = "Start",
            destination = dest,
            transportMode = TransportMode.DRIVING,
            preference = RoutePreference.FASTEST,
            totalDistanceMeters = 1000.0,
            totalDurationSeconds = 90.0,
            geometry = listOf(start, eastPt),
            steps = listOf(
                RouteStep("Head east", "اتجه شرقاً", "King Rd", "طريق الملك", ManeuverType.DEPART, 1000.0, 90.0, start),
                RouteStep("Arrive", "وصلت", "East Dest", "شرق", ManeuverType.ARRIVE, 0.0, 0.0, eastPt)
            ),
            source = RouteSource.OFFLINE_SAUDI_GRAPH,
            labelEn = "Eastbound",
            labelAr = "شرق"
        )

        // Stationary at 0 km/h with noisy magnetometer pointing 215° — MUST still lock straight ahead (~90°)!
        val stationaryTelemetry = GpsTelemetry(
            speedMetersPerSec = 0f,
            isSpeedReliable = true,
            compassHeadingDegrees = 215f,
            isMoving = false
        )
        val heading = com.example.viewmodel.SaudiGpsViewModel.computeRouteForwardHeading(
            route = route,
            currentPos = start,
            currentStepIndex = 0,
            telemetry = stationaryTelemetry
        )
        assertEquals("Road ahead must lock straight to ~90° East, ignoring stationary compass", 90f, heading, 3.0f)

        // Shortest-angle wrap across North must rotate +10° / -10°, never 350°
        assertEquals(10f, GeoMath.normalizeAngleDiff(5f, 355f), 0.01f)
        assertEquals(-10f, GeoMath.normalizeAngleDiff(355f, 5f), 0.01f)
    }

    @Test
    fun `active 3D navigation places look-ahead camera pivot in lower third like Google Maps`() {
        val center = GeoPoint(24.7136, 46.6753)
        val navProjector = MapProjector(
            center = center,
            zoom = 16.4,
            bearingDeg = 0f,
            tiltDeg = 54f,
            viewport = Size(1080f, 2200f),
            isNavigating = true
        )
        val arrowScreen = navProjector.project(center)
        assertEquals(2200f * 0.72f, arrowScreen.y, 1.0f)
    }

    @Test
    fun `complete 85-station Riyadh Metro dataset includes northern stations and multi-transfer Dijkstra picks real nearest station`() {
        assertEquals(
            "Riyadh Metro must include all 85 unique official physical stations",
            85,
            com.example.data.saudi.RiyadhMetroData.uniqueStationCount
        )
        val allNames = com.example.data.saudi.RiyadhMetroData.allStations.map { it.second.nameEn }
        assertTrue(allNames.any { it.contains("Dr. Sulaiman Al Habib", ignoreCase = true) })
        assertTrue(allNames.any { it.contains("Imam Muhammad Bin Saud", ignoreCase = true) })
        assertTrue(allNames.any { it.contains("SABB", ignoreCase = true) || it.contains("SAB Bank", ignoreCase = true) })

        // User near Dr. Sulaiman Al Habib / Al Sahafah in North Riyadh going to Al Malaz (Orange Line)
        val northOrigin = GeoPoint(24.7960, 46.6310)
        val malazDest = GeoPoint(24.6660, 46.7375)
        val metroPlan = RiyadhTransitPlanner.planMetroJourney(northOrigin, malazDest)
        assertNotNull("Dijkstra Metro planner must produce a valid itinerary", metroPlan)
        val plan = metroPlan!!
        val boardStation = plan.metroSegments.first().stations.first()
        assertFalse(
            "Nearest station from North Riyadh must NOT be SABIC (far east), was ${boardStation.nameEn}",
            boardStation.nameEn.contains("SABIC", ignoreCase = true)
        )
        assertTrue(
            "Multi-line North->Orange trip should include at least 1 line transfer",
            plan.metroSegments.size >= 2
        )
        assertTrue(
            "Board station should be genuinely close to Dr. Sulaiman Al Habib / North Blue Line",
            GeoMath.distanceMeters(northOrigin, boardStation.location) < 3_500.0
        )
    }

    @Test
    fun `Riyadh Bus Dijkstra planner computes smart direct and multi-transfer Bus-to-Bus itineraries`() {
        // From Al Narjis / Othman bin Affan to Olaya / King Fahd corridor
        val origin = GeoPoint(24.8120, 46.6520)
        val destination = GeoPoint(24.6910, 46.6850)
        val busPlan = RiyadhTransitPlanner.planBusJourney(origin, destination)
        assertNotNull("Dijkstra Bus planner must compute an offline Riyadh Bus journey", busPlan)
        assertTrue("Bus plan should contain 1 or more bus legs", busPlan!!.busSegments.isNotEmpty())
        assertTrue("Bus plan total duration must be realistic (10-120 min)", busPlan.estimatedTotalSeconds in 600.0..7200.0)
    }

    @Test
    fun `SaudiLanguagePurifier guarantees zero Latin letters in Arabic and zero Arabic letters in English`() {
        val mixedSamples = listOf(
            "King Fahd Road",
            "Northern Ring Rd Exit 5",
            "Al Olaya Street",
            "شارع رقم 492",
            "طريق الملك فهد",
            "شارع التحلية",
            "Prince Mohammed bin Salman Road",
            "Unnamed District 3D GPS",
            "حي الملقا - Exit 2"
        )
        for (sample in mixedSamples) {
            val pureAr = SaudiLanguagePurifier.toPureArabic(sample)
            val pureEn = SaudiLanguagePurifier.toPureEnglish(sample)
            assertTrue("Pure Arabic output must not be blank for '$sample'", pureAr.isNotBlank())
            assertTrue("Pure English output must not be blank for '$sample'", pureEn.isNotBlank())
            assertFalse("Pure Arabic must have ZERO Latin letters for '$sample' -> '$pureAr'", SaudiLanguagePurifier.containsLatinLetters(pureAr))
            assertFalse("Pure English must have ZERO Arabic letters for '$sample' -> '$pureEn'", SaudiLanguagePurifier.containsArabicLetters(pureEn))
        }
        assertEquals("Street No. 492", SaudiLanguagePurifier.toPureEnglish("شارع رقم 492"))
    }

    @Test
    fun `SaudiLanguagePurifier uses natural English road ordering and pure Arabic street names`() {
        assertEquals("King Fahd Road", SaudiLanguagePurifier.toPureEnglish("طريق الملك فهد"))
        assertEquals("King Salman Branch Road", SaudiLanguagePurifier.toPureEnglish("طريق الملك سلمان الفرعي"))
        assertEquals("Al-Wailan Street", SaudiLanguagePurifier.toPureEnglish("شارع الوايلان"))
        assertEquals("Street No. 492", SaudiLanguagePurifier.toPureEnglish("شارع رقم 492"))

        val arFromNum = SaudiLanguagePurifier.toPureArabic("Street 492")
        assertFalse("Arabic street name must have zero Latin letters: $arFromNum", SaudiLanguagePurifier.containsLatinLetters(arFromNum))
        assertTrue("Arabic street name should contain شارع رقم 492, got: $arFromNum", arFromNum.contains("شارع رقم 492"))

        val arFromNamed = SaudiLanguagePurifier.toPureArabic("Abi Bakr As Siddiq Rd")
        assertFalse("Arabic road name must have zero Latin letters: $arFromNamed", SaudiLanguagePurifier.containsLatinLetters(arFromNamed))
        assertTrue("Arabic road name should contain أبي بكر الصديق, got: $arFromNamed", arFromNamed.contains("أبي بكر الصديق"))
    }

    @Test
    fun `language-aware tile provider serves English Latin OSM tiles in English mode and standard in Arabic mode`() {
        val enProvider = com.example.engine.OsmEnglishStreetTileProvider
        assertTrue(enProvider.tileUrl(15, 20632, 14095).contains("tile.openstreetmap.de"))
        assertEquals("osm_english_street", enProvider.id)
        assertEquals(19, enProvider.maxZoom)

        val arUrl = OsmStandardStreetTileProvider.tileUrl(15, 20632, 14095)
        assertTrue(arUrl.contains("tile.openstreetmap.org"))
    }

    @Test
    fun `OfflineRouteCache reroutes left and right deviations via orthogonal street grid with zero raw coordinates`() = runTest {
        com.example.engine.OfflineRouteCache.clearMemoryForTests()
        val destPt = GeoPoint(24.8416, 46.6800)
        val dest = SaudiPlace(
            id = "pin_home",
            nameEn = "Home",
            nameAr = "المنزل",
            subtitleEn = "Riyadh • 24.8416, 46.6800",
            subtitleAr = "الرياض • 24.8416, 46.6800",
            regionEn = "Riyadh",
            regionAr = "الرياض",
            category = PlaceCategory.DISTRICT,
            location = destPt
        )
        // Simulated cached OSM street corridor heading along North Riyadh street grid
        val cachedGeom = listOf(
            GeoPoint(24.8360, 46.6780),
            GeoPoint(24.8380, 46.6788),
            GeoPoint(24.8400, 46.6795),
            destPt
        )
        val cachedRoute = NavigationRoute(
            id = "osm_cached_test",
            originName = "Start",
            destination = dest,
            geometry = cachedGeom,
            steps = listOf(
                RouteStep("Continue on Street 492", "استمر على شارع رقم 492", "Street No. 492", "شارع رقم 492", ManeuverType.STRAIGHT, 400.0, 35.0, cachedGeom[1]),
                RouteStep("Arrive at Home", "وصلت إلى المنزل", "Home", "المنزل", ManeuverType.ARRIVE, 0.0, 0.0, destPt)
            ),
            totalDistanceMeters = 650.0,
            totalDurationSeconds = 60.0,
            transportMode = TransportMode.DRIVING,
            preference = RoutePreference.FASTEST,
            source = RouteSource.ONLINE_OSRM,
            hasHighways = false
        )
        com.example.engine.OfflineRouteCache.recordOnlineRoutes(listOf(cachedRoute))

        // Driver turns ~140m East off the cached street while offline
        val deviatedOrigin = GeoPoint(24.8375, 46.6802)
        val rerouted = com.example.engine.OfflineRouteCache.rerouteOfflineFromCachedCorridor(
            origin = deviatedOrigin,
            originName = "Live GPS",
            destination = dest,
            options = RouteOptions(transportMode = TransportMode.DRIVING),
            activeRouteHint = cachedRoute
        )
        assertNotNull("Offline corridor reroute must succeed", rerouted)
        val r = rerouted!!.first()
        assertEquals(RouteSource.CACHED_ROUTE, r.source)
        assertTrue("Rerouted geometry must have orthogonal connector points + remaining street", r.geometry.size >= 4)
        assertEquals(destPt.latitude, r.geometry.last().latitude, 0.0001)
        assertEquals(destPt.longitude, r.geometry.last().longitude, 0.0001)
        assertTrue("No step road name may leak raw coordinates", r.steps.none { it.roadNameEn.contains("24.8416") || it.roadNameAr.contains("24.8416") })
    }

    @Test
    fun `Valhalla polyline6 decoder decodes exact WGS84 coordinates`() {
        // Encodes [(24.841600, 46.680000), (24.842600, 46.681000)] at 1e6 precision
        fun encVal(v: Long): String {
            var x = if (v < 0) (v shl 1).inv() else (v shl 1)
            val sb = StringBuilder()
            while (x >= 0x20) {
                sb.append(((0x20L or (x and 0x1F)) + 63).toInt().toChar())
                x = x shr 5
            }
            sb.append((x + 63).toInt().toChar())
            return sb.toString()
        }
        val encoded = encVal(24_841_600) + encVal(46_680_000) + encVal(1_000) + encVal(1_000)
        val pts = HybridRoutingEngine.decodePolyline6(encoded)
        assertEquals(2, pts.size)
        assertEquals(24.8416, pts[0].latitude, 0.00001)
        assertEquals(46.6800, pts[0].longitude, 0.00001)
        assertEquals(24.8426, pts[1].latitude, 0.00001)
        assertEquals(46.6810, pts[1].longitude, 0.00001)
    }

    @Test
    fun `SaudiRoadGraph matches North Riyadh 65_4 grid bearing and eliminates diagonal intercity approaches`() = runTest {
        val grid = com.example.data.saudi.SaudiRoadGraph.defaultGridBearingFor(GeoPoint(24.8416, 46.6800))
        assertEquals(65.4f, grid, 0.5f)

        val origin = GeoPoint(24.8416, 46.6800)
        val dest = SaudiPlace(
            id = "d_intercity",
            nameEn = "Al Kharj",
            nameAr = "الخرج",
            subtitleEn = "Riyadh",
            subtitleAr = "الرياض",
            regionEn = "Riyadh",
            regionAr = "الرياض",
            category = PlaceCategory.CITY,
            location = GeoPoint(24.1556, 47.3346)
        )
        val routes = com.example.data.saudi.SaudiRoadGraph.computeOfflineRoutes(
            origin = origin,
            originName = "Al Narjis",
            destination = dest,
            options = RouteOptions(transportMode = TransportMode.DRIVING)
        )
        assertTrue(routes.isNotEmpty())
        val first = routes.first()
        assertTrue("Intercity route from Al Narjis should start via dense local arterial & orthogonal turns", first.geometry.size >= 16)
        assertTrue("Should produce turn-by-turn steps", first.steps.size >= 4)
    }

    @Test
    fun `VoiceGuidanceEngine selects authentic Google Maps Arabic and English MALE voices and rejects female voices`() {
        val arVoices = listOf(
            "ar-xa-x-arc-local" to false, // Female!
            "ar-xa-x-arz-local" to false, // Female!
            "ar-xa-x-ard-network" to true,
            "ar-xa-x-ard-local" to false, // Classic Google Maps Arabic Male (zero-latency local!)
            "ar-xa-x-are-local" to false  // Deep Google Arabic Male
        )
        assertEquals(
            "ar-xa-x-ard-local",
            com.example.engine.VoiceGuidanceEngine.selectBestMaleVoiceName(arVoices, AppLanguage.ARABIC, isOnline = true)
        )
        assertEquals(
            "ar-xa-x-ard-local",
            com.example.engine.VoiceGuidanceEngine.selectBestMaleVoiceName(arVoices, AppLanguage.ARABIC, isOnline = false)
        )
        val onlyFemale = listOf("ar-xa-x-arc-local" to false, "ar-xa-x-arz-local" to false)
        assertNull(
            "Must NEVER return a female Arabic voice when selecting male narrator",
            com.example.engine.VoiceGuidanceEngine.selectBestMaleVoiceName(onlyFemale, AppLanguage.ARABIC, isOnline = true)
        )

        val enVoices = listOf(
            "en-us-x-sfg-local" to false, // Female
            "en-us-x-iob-local" to false, // Female
            "en-us-x-iom-local" to false  // Google Male
        )
        assertEquals(
            "en-us-x-iom-local",
            com.example.engine.VoiceGuidanceEngine.selectBestMaleVoiceName(enVoices, AppLanguage.ENGLISH, isOnline = false)
        )
    }

    @Test
    fun `LiveNeighborhoodPoiEngine classifies all 14 custom vector pinpoint categories accurately`() {
        val cases = listOf(
            ("Middle Eastern Food" to "مطعم الشاء البخاري") to PlaceCategory.RESTAURANT,
            ("Coffee Shop" to "Starbucks") to PlaceCategory.CAFE,
            ("Tea" to "شاي") to PlaceCategory.CAFE,
            ("Bookstore" to "مكتبة جرير") to PlaceCategory.BOOKSTORE,
            ("Park" to "حديقة النرجس") to PlaceCategory.PARK,
            ("Convenience Store" to "اسواق الصيعري") to PlaceCategory.GROCERY,
            ("Grocery" to "بقالة") to PlaceCategory.GROCERY,
            ("Shopping Center" to "النرجس سكوير") to PlaceCategory.MALL,
            ("Mosque" to "جامع نورة") to PlaceCategory.MOSQUE,
            ("Gas Station" to "محطة ساسكو") to PlaceCategory.FUEL,
            ("University" to "جامعة الملك سعود") to PlaceCategory.UNIVERSITY,
            ("School" to "مدرسة") to PlaceCategory.SCHOOL,
            ("Hospital" to "مستشفى الحبيب") to PlaceCategory.HOSPITAL,
            ("Clinic" to "عيادة أسنان") to PlaceCategory.HOSPITAL,
            ("Pharmacy" to "صيدلية النهدي") to PlaceCategory.PHARMACY,
            ("Drugstore" to "صيدلية الدواء") to PlaceCategory.PHARMACY,
            ("Hotel" to "فندق") to PlaceCategory.HOTEL,
            ("Airport" to "King Khalid Airport") to PlaceCategory.AIRPORT,
            ("Metro Station" to "KAFD Metro") to PlaceCategory.RAILWAY,
            ("Bus Station" to "محطة حافلة البطحاء") to PlaceCategory.BUS_STOP
        )
        for ((input, expected) in cases) {
            val actual = com.example.engine.LiveNeighborhoodPoiEngine.classifyArcGisCategory(input.first, input.second)
            assertEquals("Mismatch for (${input.first}, ${input.second})", expected, actual)
        }
    }

    @Test
    fun `LocalStreetGraph offline A-star routes along real street intersections and never cuts diagonally across blocks`() {
        val g = com.example.engine.LocalStreetGraph
        g.clearForTests()
        try {
            // Simple real street T-junction grid in Al Narjis (two perpendicular streets meeting at intersection)
            val corner = GeoPoint(24.8420, 46.6800)
            val streetA = com.example.engine.LocalStreetGraph.StreetWay(
                highway = "residential",
                nameAr = "شارع رقم 492",
                nameEn = "Street 492",
                oneWay = false,
                points = listOf(
                    GeoPoint(24.8400, 46.6800),
                    GeoPoint(24.8410, 46.6800),
                    corner
                )
            )
            val streetB = com.example.engine.LocalStreetGraph.StreetWay(
                highway = "residential",
                nameAr = "شارع رقم 417",
                nameEn = "Street 417",
                oneWay = false,
                points = listOf(
                    corner,
                    GeoPoint(24.8420, 46.6812),
                    GeoPoint(24.8420, 46.6824)
                )
            )
            g.ingestWaysForTests("test_narjis", listOf(streetA, streetB))

            val dest = SaudiPlace(
                id = "test_dest_417",
                nameEn = "Al Narjis Grocery",
                nameAr = "تموينات النرجس",
                subtitleEn = "Riyadh",
                subtitleAr = "الرياض",
                regionEn = "Riyadh",
                regionAr = "الرياض",
                category = PlaceCategory.GROCERY,
                location = GeoPoint(24.8423, 46.6823) // Slightly inside building ~34m off Street 417
            )
            val route = g.computeOfflineStreetRoute(
                origin = GeoPoint(24.8402, 46.6797), // Slightly inside house ~30m off Street 492
                originName = "Home",
                destination = dest,
                options = RouteOptions(transportMode = TransportMode.DRIVING)
            )
            assertNotNull("LocalStreetGraph must find connected offline street route", route)
            route!!
            assertEquals(RouteSource.CACHED_ROUTE, route.source)
            // Verify path actually bends through the real intersection corner rather than cutting diagonally!
            val passesCorner = route.geometry.any { GeoMath.distanceMeters(it, corner) < 12.0 }
            assertTrue("Offline route MUST follow the real street intersection corner, never cut across roofs", passesCorner)
            assertTrue("Route should contain turn step onto Street 417", route.steps.any { it.roadNameEn.contains("417") })
        } finally {
            g.clearForTests()
        }
    }

    @Test
    fun `SaudiRoadGraph uses real arterial Dijkstra for intra-city Riyadh trips over 1800m`() {
        val origin = GeoPoint(24.8350, 46.6635) // Al Narjis (King Salman Rd)
        val dest = SaudiPlace(
            id = "test_olaya_6km",
            nameEn = "King Fahd Rd Olaya",
            nameAr = "طريق الملك فهد العليا",
            subtitleEn = "Riyadh",
            subtitleAr = "الرياض",
            regionEn = "Riyadh",
            regionAr = "الرياض",
            category = PlaceCategory.DISTRICT,
            location = GeoPoint(24.7365, 46.6695) // ~11 km south along arterial corridors
        )
        val routes = com.example.data.saudi.SaudiRoadGraph.computeOfflineRoutes(
            origin = origin,
            originName = "Al Narjis",
            destination = dest,
            options = RouteOptions(transportMode = TransportMode.DRIVING)
        )
        assertTrue(routes.isNotEmpty())
        val primary = routes.first()
        assertTrue(
            "Intra-city 11km Riyadh trip must route along arterial road junctions, not a bare 2-leg L-line",
            primary.steps.size >= 3
        )
    }

    @Test
    fun `PlacePhotoEngine rejects plants, logos, maps, and wrong malls while deduplicating bilingual filenames`() {
        val pe = com.example.engine.PlacePhotoEngine.Companion
        // Al Nakheel Mall: reject date palms / wrong malls, accept genuine Nakheel Mall
        assertFalse(
            "Must reject plant/date palm photo for mall",
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "Date palm plant.jpg", "botany flora", "Al Nakheel Mall Riyadh", "النخيل مول الرياض", PlaceCategory.MALL
            )
        )
        assertFalse(
            "Must reject Phoenix dactylifera for mall",
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "Phoenix_dactylifera_riyadh.jpg", "", "Al Nakheel Mall Riyadh", "النخيل مول الرياض", PlaceCategory.MALL
            )
        )
        assertFalse(
            "Must reject unrelated Marina Mall",
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "The Marina Mall.jpg", "", "Al Nakheel Mall Riyadh", "النخيل مول الرياض", PlaceCategory.MALL
            )
        )
        assertTrue(
            "Must accept real Nakheel Mall photo",
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "Nakheel-Mall3.jpg", "riyadh shopping", "Al Nakheel Mall Riyadh", "النخيل مول الرياض", PlaceCategory.MALL
            )
        )

        // Riyadh Park Mall: reject Holland Park / Mall of the North / potted plants, accept Riyadh Park Mall
        assertFalse(
            "Must reject Holland Park",
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "Holland-Park.jpg", "", "Riyadh Park Mall", "الرياض بارك مول", PlaceCategory.MALL
            )
        )
        assertFalse(
            "Must reject Mall of the North",
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "Mall of the North, Polokwane.jpg", "", "Riyadh Park Mall", "الرياض بارك مول", PlaceCategory.MALL
            )
        )
        assertFalse(
            "Must reject potted plant",
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "Green potted plant in Riyadh Park.jpg", "", "Riyadh Park Mall", "الرياض بارك مول", PlaceCategory.MALL
            )
        )
        assertTrue(
            "Must accept real Riyadh Park mall photo",
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "Riyadh Park mall West Elm.jpg", "", "Riyadh Park Mall", "الرياض بارك مول", PlaceCategory.MALL
            )
        )

        // Kingdom Centre Mall: reject lists, maps, SVG logos, accept real Kingdom Centre photo
        assertFalse(
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "List of shopping centres in the United Kingdom", "", "Kingdom Centre Mall", "مول برج المملكة", PlaceCategory.MALL
            )
        )
        assertFalse(
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "خريطة مدينة عمان.png", "", "Kingdom Centre Mall", "مول برج المملكة", PlaceCategory.MALL
            )
        )
        assertFalse(
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "Kingdom logo.svg", "", "Kingdom Centre Mall", "مول برج المملكة", PlaceCategory.MALL
            )
        )
        assertTrue(
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "Kingdom Centre Riyadh 2024.jpeg", "", "Kingdom Centre Mall", "مول برج المملكة", PlaceCategory.MALL
            )
        )

        // Bilingual deduplication stem check
        assertEquals(
            com.example.engine.PlacePhotoEngine.normalizedFileStem("File:Red Sea Mall2.JPG"),
            com.example.engine.PlacePhotoEngine.normalizedFileStem("ملف:Red Sea Mall2.JPG")
        )
        assertNotNull(pe)
    }

    @Test
    fun `LiveNeighborhoodPoiEngine detects local Saudi coffee shops, convenience stores, and OSM tags accurately`() {
        val brandCases = listOf(
            ("Coffee Shop" to "عنوان القهوة") to PlaceCategory.CAFE,
            ("Cafe" to "غلوريا جينز") to PlaceCategory.CAFE,
            ("Coffee Shop" to "مزاج مغربي") to PlaceCategory.CAFE,
            ("Coffee Shop" to "كيف الراس") to PlaceCategory.CAFE,
            ("Roastery" to "محمصة خطوة جمل") to PlaceCategory.CAFE,
            ("Convenience Store" to "ميد") to PlaceCategory.GROCERY,
            ("Grocery" to "بندتي") to PlaceCategory.GROCERY,
            ("Convenience Store" to "نخلة ساسكو") to PlaceCategory.GROCERY,
            ("Market" to "تموينات بركان النرجس") to PlaceCategory.GROCERY,
            ("Grocery" to "دار الأخوة للخضار والفواكه والتمور") to PlaceCategory.GROCERY
        )
        for ((input, expected) in brandCases) {
            assertEquals(
                "Mismatch for (${input.first}, ${input.second})",
                expected,
                com.example.engine.LiveNeighborhoodPoiEngine.classifyArcGisCategory(input.first, input.second)
            )
        }

        // OSM tag classifier checks
        assertEquals(
            PlaceCategory.CAFE,
            com.example.engine.LiveNeighborhoodPoiEngine.classifyOsmPoiTags("cafe", "", "", "", "اوكاوا")
        )
        assertEquals(
            PlaceCategory.GROCERY,
            com.example.engine.LiveNeighborhoodPoiEngine.classifyOsmPoiTags("", "convenience", "", "", "ميد")
        )
        assertEquals(
            PlaceCategory.GROCERY,
            com.example.engine.LiveNeighborhoodPoiEngine.classifyOsmPoiTags("", "supermarket", "", "", "تموينات بركان النرجس")
        )
        assertEquals(
            PlaceCategory.PHARMACY,
            com.example.engine.LiveNeighborhoodPoiEngine.classifyOsmPoiTags("pharmacy", "", "", "", "صيدلية النهدي")
        )
    }

    @Test
    fun `OSRM bearings helper constrains driving and bus headings and omits walking or cycling`() {
        assertEquals(
            "&bearings=90,45;",
            HybridRoutingEngine.buildOsrmBearingsParam(90.2f, TransportMode.DRIVING)
        )
        assertEquals(
            "&bearings=350,45;",
            HybridRoutingEngine.buildOsrmBearingsParam(-10f, TransportMode.BUS)
        )
        assertEquals("", HybridRoutingEngine.buildOsrmBearingsParam(180f, TransportMode.WALKING))
        assertEquals("", HybridRoutingEngine.buildOsrmBearingsParam(180f, TransportMode.CYCLING))
        assertEquals("", HybridRoutingEngine.buildOsrmBearingsParam(null, TransportMode.DRIVING))
    }

    @Test
    fun `monotone step advancement never freezes on Step 0 at 60 kmh and detects wrong-way driving on same road`() {
        val geom = (0..10).map { i -> GeoPoint(24.8000 + i * 0.001, 46.6500) } // ~111m per segment
        val dest = SaudiPlace("d_ww", "Dest", "وجهة", "", "", "Riyadh", "الرياض", PlaceCategory.DISTRICT, geom.last())
        val steps = listOf(
            RouteStep("Depart", "انطلق", "Prince Faisal Bin Bandar", "طريق الأمير فيصل بن بندر", ManeuverType.DEPART, 222.0, 15.0, geom[0]),
            RouteStep("Continue", "استمر", "Anas Ibn Malik Rd", "طريق أنس بن مالك", ManeuverType.STRAIGHT, 444.0, 30.0, geom[2]),
            RouteStep("Turn right", "انعطف يميناً", "Othman Bin Affan Rd", "طريق عثمان بن عفان", ManeuverType.TURN_RIGHT, 444.0, 30.0, geom[6]),
            RouteStep("Arrive", "وصلت", "Dest", "وجهة", ManeuverType.ARRIVE, 0.0, 0.0, geom.last())
        )
        val route = NavigationRoute(
            id = "r_mono",
            originName = "Start",
            destination = dest,
            geometry = geom,
            steps = steps,
            totalDistanceMeters = 1110.0,
            totalDurationSeconds = 75.0,
            transportMode = TransportMode.DRIVING,
            preference = RoutePreference.FASTEST,
            source = RouteSource.ONLINE_OSRM
        )
        // Driver at 60+ km/h already passed Step 1 (geom[2]) and is between geom[3] and geom[4] (~390m along route)
        val posPastStep1 = GeoPoint(24.8035, 46.6500)
        val (stepIdx, distToNext) = com.example.viewmodel.SaudiGpsViewModel.computeActiveStepIndex(
            route = route,
            currentSnap = null,
            currentStepIndex = 0,
            rawPos = posPastStep1
        )
        assertEquals("Must advance past Step 0 directly to Step 1 (Anas Ibn Malik Rd)", 1, stepIdx)
        assertTrue("Remaining distance to Step 2 should be ~250-300m, was $distToNext", distToNext in 220.0..330.0)

        // Wrong-way driving on the EXACT same road (snapDistanceMeters == 4 m < 15 m!) must trigger reroute!
        assertTrue(
            com.example.viewmodel.SaudiGpsViewModel.isOffRouteOrWrongWay(
                snapDistanceMeters = 4.0,
                headingDiffDeg = 165f,
                speedKmh = 29f,
                isWalking = false,
                consecutiveWrongWayTicks = 2
            )
        )
        assertFalse(
            "Correct-direction driving on road must NOT trigger wrong-way reroute",
            com.example.viewmodel.SaudiGpsViewModel.isOffRouteOrWrongWay(
                snapDistanceMeters = 4.0,
                headingDiffDeg = 12f,
                speedKmh = 60f,
                isWalking = false,
                consecutiveWrongWayTicks = 0
            )
        )
    }

    @Test
    fun `AppUpdateChecker compares versionCode and semver accurately and parses version json`() {
        assertTrue(com.example.engine.AppUpdateChecker.isUpdateAvailable(8, "6.0.0", 9, "6.0.1"))
        assertTrue(com.example.engine.AppUpdateChecker.isUpdateAvailable(8, "6.0.0", 8, "6.1.0"))
        assertFalse(com.example.engine.AppUpdateChecker.isUpdateAvailable(9, "6.0.1", 9, "6.0.1"))
        assertFalse(com.example.engine.AppUpdateChecker.isUpdateAvailable(10, "6.1.0", 9, "6.0.1"))

        val parsed = com.example.engine.AppUpdateChecker.parseVersionJson(
            """{"versionCode":9,"versionName":"6.0.1","downloadUrl":"https://albrhe1466-dotcom.github.io/Saudi-GPS/","notesAr":"تحديث جديد","notesEn":"New update"}"""
        )
        assertNotNull(parsed)
        assertEquals(9, parsed!!.versionCode)
        assertEquals("6.0.1", parsed.versionName)
        assertEquals("https://albrhe1466-dotcom.github.io/Saudi-GPS/", parsed.downloadUrl)
    }

    @Test
    fun `LiveNeighborhoodPoiEngine classifies cemeteries in ArcGIS and OSM landuse tags`() {
        assertEquals(
            PlaceCategory.CEMETERY,
            com.example.engine.LiveNeighborhoodPoiEngine.classifyArcGisCategory("Cemetery", "Al Owd Cemetery")
        )
        assertEquals(
            PlaceCategory.CEMETERY,
            com.example.engine.LiveNeighborhoodPoiEngine.classifyArcGisCategory("Landmark", "مقبرة الشمال")
        )
        assertEquals(
            PlaceCategory.CEMETERY,
            com.example.engine.LiveNeighborhoodPoiEngine.classifyOsmPoiTags("", "", "", "", "مقبرة النسيم", landuse = "cemetery")
        )
        assertEquals(
            PlaceCategory.CEMETERY,
            com.example.engine.LiveNeighborhoodPoiEngine.classifyOsmPoiTags("grave_yard", "", "", "", "Al-Baqi")
        )
        assertTrue(
            "Offline SaudiAtlasData must bundle major Saudi cemeteries",
            com.example.data.saudi.SaudiAtlasData.allPlaces.count { it.category == PlaceCategory.CEMETERY } >= 6
        )
    }

    @Test
    fun `official Riyadh Metro has exact 85 unique stations, Yellow line Governmental and Military complexes, and curved trackPoints`() {
        assertEquals(85, com.example.data.saudi.RiyadhMetroData.uniqueStationCount)
        assertEquals(85, com.example.data.saudi.RiyadhMetroData.uniqueStations.size)

        val yellow = com.example.data.saudi.RiyadhMetroData.lines.first { it.id == "metro_yellow" }
        val yellowNames = yellow.stations.map { it.nameEn }
        assertTrue(yellowNames.contains("PNU"))
        assertTrue(yellowNames.contains("Governmental Complex"))
        assertTrue(yellowNames.contains("Military Medical Complex"))
        assertTrue(yellowNames.contains("Airport T5"))
        assertTrue(yellow.trackPoints.size > yellow.stations.size + 10)

        val green = com.example.data.saudi.RiyadhMetroData.lines.first { it.id == "metro_green" }
        val greenNames = green.stations.map { it.nameEn }
        assertTrue(greenNames.contains("Salahuddin"))
        assertTrue(greenNames.contains("National Hospital"))

        val purple = com.example.data.saudi.RiyadhMetroData.lines.first { it.id == "metro_purple" }
        assertTrue(purple.trackPoints.size > purple.stations.size + 10)

        val scratch = DoubleArray(6)
        assertTrue(com.example.data.saudi.RiyadhMetroData.sampleTrackSegment(3, 0.5f, scratch))
        assertTrue(GeoMath.isInsideSaudiArabia(GeoPoint(scratch[0], scratch[1])))
    }
}


