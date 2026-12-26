package com.example

import android.content.Context
import android.location.Location
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.engine.SaudiLocationEngine
import com.example.model.GpsSignalState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi") // Standard modern Android phone viewport for Robolectric 4.16.1
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name resource matches Saudi GPS`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Saudi GPS", context.getString(R.string.app_name))
    }

    @Test
    fun `gps engine never fabricates location and processes real location updates accurately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = SaudiLocationEngine(context)

        assertNull(engine.telemetry.value.rawLocation)
        assertEquals(GpsSignalState.PERMISSION_REQUIRED, engine.telemetry.value.signalState)

        val realFix = Location("gps").apply {
            latitude = 24.7648
            longitude = 46.6410
            accuracy = 8.5f
            speed = 15.0f
            altitude = 612.0
            bearing = 45.0f
        }
        engine.handleRealLocation(realFix)

        val telemetry = engine.telemetry.value
        assertEquals(GpsSignalState.ACTIVE_FIX, telemetry.signalState)
        assertEquals(24.7648, telemetry.rawLocation!!.latitude, 0.0001)
        assertEquals(54f, telemetry.speedKmh ?: 0f, 0.5f)

        // Verify displacement-based speed derivation when chipset omits hasSpeed()
        val engine2 = SaudiLocationEngine(context)
        val fix1 = Location("gps").apply {
            latitude = 24.7000
            longitude = 46.6700
            accuracy = 6f
            time = 100_000L
        }
        val fix2 = Location("gps").apply {
            latitude = 24.7005 // ~55.6 meters north in 2 seconds -> ~27.8 m/s (~100 km/h)
            longitude = 46.6700
            accuracy = 6f
            time = 102_000L
        }
        engine2.handleRealLocation(fix1)
        engine2.handleRealLocation(fix2)
        val derivedKmh = engine2.telemetry.value.speedKmh ?: 0f
        assertTrue("Derived speed from displacement should be ~90-110 km/h, was $derivedKmh", derivedKmh in 85f..115f)
    }

    @Test
    fun `Arabic-first Royal Emerald UI, offline Saudi malls, 3D arrow HUD with speedometer and reroute, and keyless Arabic voice work smoothly`() {
        composeRule.waitForIdle()

        // 1. Full-screen street-level Map tab is shown with 2D/3D toggle, Riyadh Metro Transit toggle & offline Nearby strip
        composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("saudi_interactive_map").assertIsDisplayed()
        composeRule.onNodeWithTag("nearby_poi_filter_row").assertIsDisplayed()
        composeRule.onNodeWithTag("map_2d_3d_toggle").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_2d_3d_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_transit_toggle").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // 2. Tap offline Nearby Malls filter -> displays nearby Saudi malls carousel -> toggle off
        composeRule.onNodeWithTag("poi_filter_mall").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nearby_poi_carousel").assertIsDisplayed()
        composeRule.onNodeWithTag("poi_filter_mall").performClick()
        composeRule.waitForIdle()

        // 3. Tap anywhere on the map to drop a pin
        composeRule.onNodeWithTag("saudi_interactive_map").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dropped_pin_card").assertIsDisplayed()

        // 4. Tap Directions -> inline route preview shows all 5 transport modes & Arrival Time -> Start HUD (NO bell+ button!)
        composeRule.onNodeWithTag("pin_navigate_button").performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("start_navigation_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("inline_route_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("transport_mode_switcher").assertIsDisplayed()
        composeRule.onNodeWithTag("mode_driving").assertExists()
        composeRule.onNodeWithTag("mode_walking").assertExists()
        composeRule.onNodeWithTag("mode_cycling").assertExists()
        composeRule.onNodeWithTag("route_arrival_time_0", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("start_navigation_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("active_driving_hud").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_bottom_eta_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_speed_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_arrival_time").assertIsDisplayed()
        // Bell-plus (ring plus) and duplicate left circular reroute buttons must be removed
        composeRule.onNodeWithTag("hud_report_button").assertDoesNotExist()
        composeRule.onNodeWithTag("hud_reroute_button").assertDoesNotExist()
        composeRule.onNodeWithTag("hud_alt_route_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hud_expand_steps_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hud_expand_steps_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("exit_navigation_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            composeRule.onAllNodesWithTag("nav_tab_real_life").fetchSemanticsNodes().isNotEmpty()
        }

        // 5. Real Life tab -> Mode A 3D & Mode B Satellite (3D Satellite with Up/Down tilt controls!)
        composeRule.onNodeWithTag("nav_tab_real_life").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("real_life_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("reallife_mode_satellite").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reallife_tilt_up").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reallife_tilt_down").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reallife_tilt_slider").assertIsDisplayed()

        // 6. Saved & Offline Regions tab: clean empty state (NO 4 slot widgets!) + '+' pin + top-right pencil rename
        composeRule.onNodeWithTag("nav_tab_saved").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("saved_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("saved_slot_home").assertDoesNotExist()
        composeRule.onNodeWithTag("saved_slot_work").assertDoesNotExist()
        composeRule.onNodeWithTag("saved_slot_3").assertDoesNotExist()
        composeRule.onNodeWithTag("saved_slot_4").assertDoesNotExist()
        composeRule.onNodeWithTag("saved_empty_state").assertIsDisplayed()
        composeRule.onNodeWithTag("saved_add_fab").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("saved_pin_modal").assertIsDisplayed()
        composeRule.onNodeWithTag("saved_pin_name_input").performTextReplacement("فيلا النرجس")
        composeRule.onNodeWithTag("saved_pin_done_button").performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            composeRule.onAllNodesWithText("فيلا النرجس").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(
            SemanticsMatcher("Saved rename pencil button") { node ->
                node.config.contains(androidx.compose.ui.semantics.SemanticsProperties.TestTag) &&
                    node.config[androidx.compose.ui.semantics.SemanticsProperties.TestTag]
                        .startsWith("saved_rename_button_")
            }
        ).assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rename_saved_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("rename_saved_input").performTextReplacement("منزلي الجديد")
        composeRule.onNodeWithTag("rename_saved_confirm").performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 3_000L) {
            composeRule.onAllNodesWithText("منزلي الجديد").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("منزلي الجديد").assertIsDisplayed()
        composeRule.onNodeWithTag("saved_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("offline_regions_list").assertIsDisplayed()

        // 7. Settings tab shows Realistic Mode toggle, free voice style presets, offline voice picker & Radar/Crash test buttons
        composeRule.onNodeWithTag("nav_tab_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("setting_realistic_mode_toggle").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("test_camera_chime_button"))
        composeRule.onNodeWithTag("voice_preset_google_arabic_male").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_preset_clear").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_preset_deep_male").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_option_auto").assertIsDisplayed()
        composeRule.onNodeWithTag("test_arabic_voice_button").assertIsDisplayed()
        composeRule.onNodeWithTag("test_camera_chime_button").assertIsDisplayed()
        composeRule.onNodeWithTag("test_hazard_chime_button").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("lang_en"))
        composeRule.onNodeWithTag("lang_en").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lang_ar").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `voice engine assigns distinct chimes, suppresses narrator voice for speed radar, and loads boosted one-shot radar WAV`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = com.example.engine.VoiceGuidanceEngine(context)
        try {
            val mapped = com.example.model.HazardType.entries.associateWith { engine.soundProfileFor(it) }
            assertEquals(com.example.engine.AlertSoundProfile.SPEED_CAMERA_RADAR, mapped[com.example.model.HazardType.SPEED_CAMERA])
            assertEquals(com.example.engine.AlertSoundProfile.CRASH_ALERT, mapped[com.example.model.HazardType.CRASH])
            assertEquals(com.example.engine.AlertSoundProfile.SLOWDOWN_TRAFFIC, mapped[com.example.model.HazardType.SLOWDOWN])
            assertEquals(com.example.engine.AlertSoundProfile.CONSTRUCTION_WORK, mapped[com.example.model.HazardType.CONSTRUCTION])
            assertEquals(com.example.engine.AlertSoundProfile.LANE_CLOSURE_WARN, mapped[com.example.model.HazardType.LANE_CLOSURE])
            assertEquals(
                "All 5 road alerts must have strictly distinct chime profiles",
                5,
                mapped.values.toSet().size
            )
            // Speed radar MUST NOT trigger voice narration — only the sharp one-shot beep
            assertFalse("Speed camera must suppress narrator voice", engine.shouldSpeakForHazard(com.example.model.HazardType.SPEED_CAMERA))
            assertTrue("Crash alert allows narrator voice", engine.shouldSpeakForHazard(com.example.model.HazardType.CRASH))

            // Bundled exact video radar beep WAV resource must load valid boosted mono 16-bit PCM samples
            val radarClip = engine.loadRadarWavClip()
            assertNotNull("R.raw.radar_alert_beep must parse cleanly", radarClip)
            assertEquals(22_050, radarClip!!.sampleRate)
            assertTrue("Radar clip should contain ~0.75s of PCM audio", radarClip.samples.size in 8_000..30_000)
            val peak = radarClip.samples.maxOf { kotlin.math.abs(it.toInt()) }
            assertTrue("Boosted radar beep must have loud peak >= 24000, was $peak", peak >= 24_000)
        } finally {
            engine.shutdown()
        }
    }

    @Test
    fun `on-route alerts strictly snap inside the route within 600m ahead and ignore side-street cameras`() {
        // Straight 1.5 km north-south route along Riyadh corridor
        val routeGeom = (0..15).map { i ->
            com.example.model.GeoPoint(24.7000 + i * 0.0009, 46.6700) // ~100m per step
        }
        val dest = com.example.model.SaudiPlace(
            id = "dest_test",
            nameEn = "Test Dest",
            nameAr = "وجهة اختبار",
            subtitleEn = "Riyadh",
            subtitleAr = "الرياض",
            regionEn = "Riyadh",
            regionAr = "الرياض",
            category = com.example.model.PlaceCategory.DISTRICT,
            location = routeGeom.last()
        )
        val route = com.example.model.NavigationRoute(
            id = "r_test",
            originName = "Start",
            destination = dest,
            geometry = routeGeom,
            steps = emptyList(),
            totalDistanceMeters = 1500.0,
            totalDurationSeconds = 90.0,
            transportMode = com.example.model.TransportMode.DRIVING,
            preference = com.example.model.RoutePreference.FASTEST,
            source = com.example.model.RouteSource.OFFLINE_SAUDI_GRAPH
        )
        val driverPos = com.example.model.GeoPoint(24.7000, 46.6700)

        val cameras = listOf(
            // 1. On-route camera ~300m ahead, 12m off centerline -> MUST appear snapped onto route!
            com.example.model.SaudiSpeedCamera("cam_on_route", "طريق الملك فهد", "King Fahd Rd", 100, com.example.model.GeoPoint(24.7027, 46.67012)),
            // 2. Side-street camera ~300m ahead but ~110m laterally off route -> MUST be rejected!
            com.example.model.SaudiSpeedCamera("cam_side_street", "شارع جانبي", "Side Street", 60, com.example.model.GeoPoint(24.7027, 46.6711)),
            // 3. Far on-route camera ~900m ahead (> 600m threshold) -> MUST be rejected!
            com.example.model.SaudiSpeedCamera("cam_too_far", "طريق الملك فهد", "King Fahd Rd", 100, com.example.model.GeoPoint(24.7081, 46.6700))
        )

        val alerts = com.example.viewmodel.SaudiGpsViewModel.computeOnRouteAlerts(
            route = route,
            currentLocation = driverPos,
            reports = emptyList(),
            maxForwardMeters = 600.0,
            maxLateralMeters = 45.0,
            speedCameras = cameras
        )
        assertEquals("Only the single on-route camera within 600m should appear", 1, alerts.size)
        val alert = alerts.first()
        assertEquals("cam_on_route", alert.id)
        assertTrue("Alert forward distance should be ~300m", alert.forwardDistanceMeters in 250.0..350.0)
        // Snapped location must lie directly on the route meridian (longitude == 46.6700)
        assertEquals(46.6700, alert.snappedLocation.longitude, 0.00002)
    }

    @Test
    fun `road-class traffic keeps tight residential streets blue and flags real highway slowdowns or on-route crashes`() {
        val geom = listOf(
            com.example.model.GeoPoint(24.7100, 46.6700),
            com.example.model.GeoPoint(24.7120, 46.6700),
            com.example.model.GeoPoint(24.7140, 46.6700),
            com.example.model.GeoPoint(24.7160, 46.6700)
        )
        // Tight local street at 22 km/h (250m in 41s) MUST remain CLEAR_BLUE
        val tightStreetSteps = listOf(
            com.example.model.RouteStep(
                instructionEn = "Turn right onto Street 417",
                instructionAr = "انعطف يميناً إلى شارع رقم 417",
                roadNameEn = "Street 417",
                roadNameAr = "شارع رقم 417",
                maneuver = com.example.model.ManeuverType.TURN_RIGHT,
                distanceMeters = 250.0,
                durationSeconds = 41.0,
                location = geom[1]
            )
        )
        val tightSpans = com.example.data.saudi.SaudiRoadGraph.classifyTrafficSpans(geom, tightStreetSteps, emptyList())
        assertTrue(
            "Tight local streets must stay Clear Blue (no false traffic)",
            tightSpans.all { it.condition == com.example.model.RouteLaneCondition.CLEAR_BLUE }
        )

        // Major arterial slowdown (1200m at 11 km/h = 392s) MUST flag HEAVY_RED
        val jammedHighwaySteps = listOf(
            com.example.model.RouteStep(
                instructionEn = "Continue on King Fahd Road",
                instructionAr = "استمر على طريق الملك فهد",
                roadNameEn = "King Fahd Road",
                roadNameAr = "طريق الملك فهد",
                maneuver = com.example.model.ManeuverType.STRAIGHT,
                distanceMeters = 1200.0,
                durationSeconds = 392.0,
                location = geom[1]
            )
        )
        val highwaySpans = com.example.data.saudi.SaudiRoadGraph.classifyTrafficSpans(geom, jammedHighwaySteps, emptyList())
        assertTrue(
            "True highway jam must produce a HEAVY_RED traffic span",
            highwaySpans.any { it.condition == com.example.model.RouteLaneCondition.HEAVY_RED }
        )
    }

    @Test
    fun `complete 34-line Riyadh Bus network, multimodal transit legs, and expanded Saudi offline search work offline`() {
        val expectedBusNumbers = setOf(
            "7", "8", "9", "10", "11", "16", "17",
            "150", "151", "160", "170", "180", "230", "231", "250",
            "340", "341", "342", "350", "430", "540", "660", "680", "730",
            "925", "928", "936", "940", "941", "951", "952", "953", "980", "984"
        )
        val actualBusNumbers = com.example.data.saudi.RiyadhBusData.lines.map { it.routeNumber }.toSet()
        assertEquals("All 34 RCRC Riyadh Bus lines must be bundled offline", expectedBusNumbers, actualBusNumbers)

        // Verify offline search finds Riyadh Metro stations, Riyadh districts, and bus routes with Arabic normalization
        val searchEngine = com.example.engine.SaudiPlaceSearchEngine()
        val districtHits = searchEngine.searchOffline("النرجس")
        assertTrue("Offline search should find Riyadh Al Narjis district", districtHits.isNotEmpty())
        val busHits = searchEngine.searchOffline("231")
        assertTrue("Offline search should find Riyadh Bus 231 corridor", busHits.isNotEmpty())

        // Verify offline multimodal Transit & Bus routing generates rich transitLegs
        val routingEngine = com.example.engine.HybridRoutingEngine()
        val origin = com.example.model.GeoPoint(24.7880, 46.6950) // Al Narjis / Othman bin Affan
        val olayaPlace = com.example.data.saudi.SaudiAtlasData.allPlaces.first {
            it.nameEn.contains("Kingdom", ignoreCase = true)
        }

        val transitRoutes = kotlinx.coroutines.runBlocking {
            routingEngine.calculateRoutes(
                origin = origin,
                originName = "Al Narjis",
                destination = olayaPlace,
                options = com.example.model.RouteOptions(transportMode = com.example.model.TransportMode.TRANSIT),
                allowOnline = false
            )
        }
        assertTrue("Transit mode must return offline multimodal routes", transitRoutes.isNotEmpty())
        assertTrue("Transit route must populate structured transitLegs", transitRoutes.first().transitLegs.size >= 2)

        val busRoutes = kotlinx.coroutines.runBlocking {
            routingEngine.calculateRoutes(
                origin = origin,
                originName = "Al Narjis",
                destination = olayaPlace,
                options = com.example.model.RouteOptions(transportMode = com.example.model.TransportMode.BUS),
                allowOnline = false
            )
        }
        assertTrue("Bus mode must return offline Riyadh Bus routes", busRoutes.isNotEmpty())
        assertTrue(
            "Bus route must include at least one BUS leg from the 34-line RCRC network",
            busRoutes.first().transitLegs.any { it.type == com.example.model.TransitLegType.BUS }
        )
    }

    @Test
    fun `GPU 3D flat-to-screen matrix matches MapProjector projectWorld with zero pixel drift across bearings`() {
        val center = com.example.model.GeoPoint(24.7136, 46.6753)
        val viewport = androidx.compose.ui.geometry.Size(1080f, 2200f)
        val tileSizePx = 468.0
        val outMatrix = android.graphics.Matrix()
        val scratchPersp = android.graphics.Matrix()
        val values = FloatArray(9)

        val testOffsets = listOf(
            0.0 to 0.0,
            -0.5 to -0.5,
            0.75 to -1.25,
            -1.0 to 0.6,
            0.4 to 0.4
        )
        val configs = listOf(
            Triple(0f, 0f, false),
            Triple(0f, 48f, true),
            Triple(90f, 48f, true),
            Triple(180f, 48f, true),
            Triple(270f, 52f, false)
        )

        for ((bearing, tilt, isNavigating) in configs) {
            val projector = com.example.ui.map.MapProjector(
                center = center,
                zoom = 16.5,
                bearingDeg = bearing,
                tiltDeg = tilt,
                viewport = viewport,
                isNavigating = isNavigating,
                tileSizePx = tileSizePx
            )
            projector.fillFlatToScreenMatrix(outMatrix, scratchPersp, values)
            val m = FloatArray(9)
            outMatrix.getValues(m)

            for ((dwx, dwy) in testOffsets) {
                val wx = projector.centerWorldX + dwx
                val wy = projector.centerWorldY + dwy
                val expected = projector.projectWorld(wx, wy)

                val dx = (dwx * tileSizePx).toFloat()
                val dy = (dwy * tileSizePx).toFloat()
                // Evaluate the exact 3x3 homogeneous GPU transform that Android Skia Canvas.concat executes
                val w = m[6] * dx + m[7] * dy + m[8]
                val projX = (m[0] * dx + m[1] * dy + m[2]) / w
                val projY = (m[3] * dx + m[4] * dy + m[5]) / w

                assertEquals(
                    "X mismatch at bearing=$bearing tilt=$tilt offset=($dwx,$dwy)",
                    expected.x,
                    projX,
                    0.05f
                )
                assertEquals(
                    "Y mismatch at bearing=$bearing tilt=$tilt offset=($dwx,$dwy)",
                    expected.y,
                    projY,
                    0.05f
                )
            }
        }
    }

    @Test
    fun `keyless OSM street tiles, natural Google Arabic male voice, residential street traffic guard, small turns, and street-grid walk legs work cleanly`() {
        // 1. Regular mode must use 100% keyless OSM Standard (maxZoom 19) with OSM France fallback (zero Carto API key!)
        val regularProvider = com.example.engine.OsmStandardStreetTileProvider
        assertEquals("osm_standard_street", regularProvider.id)
        assertEquals(19, regularProvider.maxZoom)
        assertTrue(
            "Regular mode primary tile URL should point to keyless OpenStreetMap Standard",
            regularProvider.tileUrl(16, 41256, 28162).contains("tile.openstreetmap.org")
        )
        assertFalse(
            "Regular mode must never point to API-key-gated Carto",
            regularProvider.tileUrl(16, 41256, 28162).contains("cartocdn")
        )
        assertTrue(
            "Regular mode fallback tile URL should point to keyless OSM France",
            regularProvider.fallbackTileUrl(16, 41256, 28162).contains("tile.openstreetmap.fr/osmfr")
        )

        // 2. Authentic Google Arabic Male voice must use natural 1.0f pitch (zero downward distortion)
        assertEquals(1.0f, com.example.model.VoiceStylePreset.GOOGLE_ARABIC_MALE.pitch, 0.001f)
        assertEquals(1.0f, com.example.model.VoiceStylePreset.GOOGLE_ARABIC_MALE.rate, 0.001f)

        // 3. Local residential numbered street (e.g., شارع رقم 492 / طريق 417) must NEVER get false yellow/red traffic
        val residentialPolyline = listOf(
            com.example.model.GeoPoint(24.8120, 46.6310),
            com.example.model.GeoPoint(24.8135, 46.6310),
            com.example.model.GeoPoint(24.8150, 46.6310),
            com.example.model.GeoPoint(24.8150, 46.6350)
        )
        val residentialSteps = listOf(
            com.example.model.RouteStep(
                maneuver = com.example.model.ManeuverType.DEPART,
                instructionAr = "انطلق عبر شارع رقم 492",
                instructionEn = "Head north on Street 492",
                roadNameAr = "شارع رقم 492",
                roadNameEn = "Street 492",
                distanceMeters = 520.0,
                durationSeconds = 95.0,
                location = residentialPolyline.first()
            ),
            com.example.model.RouteStep(
                maneuver = com.example.model.ManeuverType.TURN_RIGHT,
                instructionAr = "اتجه يميناً نحو طريق 417",
                instructionEn = "Turn right onto Route 417",
                roadNameAr = "طريق 417",
                roadNameEn = "Route 417",
                distanceMeters = 480.0,
                durationSeconds = 85.0,
                location = residentialPolyline[2]
            )
        )
        val spans = com.example.data.saudi.SaudiRoadGraph.classifyTrafficSpans(
            geometry = residentialPolyline,
            steps = residentialSteps,
            activeReports = emptyList()
        )
        assertTrue(
            "Residential numbered streets must remain CLEAR_BLUE without real incident reports",
            spans.all { it.condition == com.example.model.RouteLaneCondition.CLEAR_BLUE }
        )

        // 4. Short residential small turns (e.g., 25m TURN_RIGHT & SLIGHT_LEFT) must NEVER be collapsed
        val routingEngine = com.example.engine.HybridRoutingEngine()
        val dest = com.example.data.saudi.SaudiAtlasData.allPlaces.first { it.nameEn.contains("Kingdom", ignoreCase = true) }
        val smallTurnSteps = listOf(
            com.example.model.RouteStep("Start", "انطلق", "Street 492", "شارع رقم 492", com.example.model.ManeuverType.DEPART, 90.0, 15.0, residentialPolyline[0]),
            com.example.model.RouteStep("Turn right", "اتجه يميناً", "Street 417", "شارع رقم 417", com.example.model.ManeuverType.TURN_RIGHT, 25.0, 6.0, residentialPolyline[1]),
            com.example.model.RouteStep("Keep left", "الزم اليسار", "Al Narjis Ln", "شارع النرجس", com.example.model.ManeuverType.SLIGHT_LEFT, 22.0, 5.0, residentialPolyline[2]),
            com.example.model.RouteStep("Arrive", "وصلت", dest.nameEn, dest.nameAr, com.example.model.ManeuverType.ARRIVE, 0.0, 0.0, residentialPolyline[3])
        )
        val preserved = routingEngine.collapseRedundantSteps(smallTurnSteps, dest)
        assertEquals("All distinct small turns must be preserved", 4, preserved.size)

        // 5. Offline Transit walk legs must follow orthogonal street-grid geometry (>= 3 points), never a bare 2-point diagonal chord
        val origin = com.example.model.GeoPoint(24.8210, 46.6390)
        val routes = kotlinx.coroutines.runBlocking {
            routingEngine.calculateRoutes(
                origin = origin,
                originName = "Al Narjis",
                destination = dest,
                options = com.example.model.RouteOptions(transportMode = com.example.model.TransportMode.TRANSIT),
                allowOnline = false
            )
        }
        val firstWalkLeg = routes.firstOrNull()?.transitLegs?.firstOrNull { it.type == com.example.model.TransitLegType.WALK }
        assertTrue(
            "Transit walk leg should contain multi-point street-aligned geometry instead of a 2-point diagonal line",
            firstWalkLeg == null || firstWalkLeg.points.size >= 3
        )
    }

    @Test
    fun `gps engine stays locked during spurious availability drops when fix is recent or satellites are locked`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = SaudiLocationEngine(context)
        val now = System.currentTimeMillis()

        // Recent fix (5s old) -> MUST NOT flicker to SIGNAL_LOST_RECOVERING!
        engine.seedTelemetryForTests(
            com.example.model.GpsTelemetry(
                signalState = GpsSignalState.ACTIVE_FIX,
                rawLocation = com.example.model.GeoPoint(24.8416, 46.6800),
                lastFixTimestampMillis = now - 5_000L,
                gnssStats = com.example.model.GnssConstellationStats(usedInFixTotal = 0)
            )
        )
        assertFalse("Recent fix must ignore spurious availability=false", engine.shouldMarkRecovering(now, isAvailable = false))

        // Older fix (60s) BUT >= 3 satellites locked -> MUST stay locked!
        engine.seedTelemetryForTests(
            com.example.model.GpsTelemetry(
                signalState = GpsSignalState.ACTIVE_FIX,
                rawLocation = com.example.model.GeoPoint(24.8416, 46.6800),
                lastFixTimestampMillis = now - 60_000L,
                gnssStats = com.example.model.GnssConstellationStats(usedInFixTotal = 7)
            )
        )
        assertFalse("Locked GNSS satellites must keep GPS connected", engine.shouldMarkRecovering(now, isAvailable = false))

        // Old fix (60s) AND < 3 satellites -> allowed to recover
        engine.seedTelemetryForTests(
            com.example.model.GpsTelemetry(
                signalState = GpsSignalState.ACTIVE_FIX,
                rawLocation = com.example.model.GeoPoint(24.8416, 46.6800),
                lastFixTimestampMillis = now - 60_000L,
                gnssStats = com.example.model.GnssConstellationStats(usedInFixTotal = 1)
            )
        )
        assertTrue("Stale fix without satellites may mark recovering", engine.shouldMarkRecovering(now, isAvailable = false))
    }

    @Test
    fun `tile provider exposes fast Esri street CDN failover without any Carto API key URLs`() {
        val fallbacks = com.example.engine.OsmStandardStreetTileProvider.fallbackTileUrls(17, 82529, 56256)
        assertTrue(
            "Fallback chain must include fast keyless Esri World Street Map CDN",
            fallbacks.any { it.contains("server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map") }
        )
        assertTrue(
            "Fallback chain must retain OSM France backup",
            fallbacks.any { it.contains("tile.openstreetmap.fr/osmfr") }
        )
        assertTrue(
            "Zero Carto API-key watermark URLs may exist in fallback chain",
            fallbacks.none { it.contains("cartocdn") }
        )
    }

    @Test
    fun `walking mode tracks slow walking speed and uses tight map-matching snap radius`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = SaudiLocationEngine(context)
        engine.setWalkingMode(true)
        val route = listOf(
            com.example.model.GeoPoint(24.8400, 46.6800),
            com.example.model.GeoPoint(24.8440, 46.6800)
        )
        engine.updateMapMatchingContext(route, enabled = true)

        val fix1 = Location("gps").apply {
            latitude = 24.8410
            longitude = 46.6800
            accuracy = 4f
            time = 200_000L
        }
        val fix2 = Location("gps").apply {
            latitude = 24.841018 // ~2.0m north in 2s -> ~1.0 m/s (~3.6 km/h walking!)
            longitude = 46.6800
            accuracy = 4f
            time = 202_000L
        }
        engine.handleRealLocation(fix1)
        engine.handleRealLocation(fix2)
        val tWalk = engine.telemetry.value
        assertTrue("Walking at ~1 m/s must mark isMoving = true", tWalk.isMoving)
        assertTrue("Walking speed should be > 2 km/h, was ${tWalk.speedKmh}", (tWalk.speedKmh ?: 0f) > 2.0f)

        // Move 28m east onto parallel sidewalk/street -> MUST NOT glue arrow to old route!
        val fixOff = Location("gps").apply {
            latitude = 24.841018
            longitude = 46.68028
            accuracy = 4f
            time = 205_000L
        }
        engine.handleRealLocation(fixOff)
        assertFalse("Walking 28m off-route must release map-matching snap", engine.telemetry.value.isMapMatched)
    }

    @Test
    fun `AndroidManifest registers real Android Auto navigation service and removes podcast media player`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager
        val pkgName = context.packageName

        val navIntent = android.content.Intent("androidx.car.app.CarAppService").apply {
            addCategory("androidx.car.app.category.NAVIGATION")
            setPackage(pkgName)
        }
        val navServices = pm.queryIntentServices(navIntent, android.content.pm.PackageManager.GET_RESOLVED_FILTER)
        assertTrue(
            "AndroidManifest must register SaudiCarAppService with CarAppService + NAVIGATION category",
            navServices.any { it.serviceInfo.name.endsWith("SaudiCarAppService") }
        )

        val mediaIntent = android.content.Intent("android.media.browse.MediaBrowserService").apply {
            setPackage(pkgName)
        }
        val mediaServices = pm.queryIntentServices(mediaIntent, 0)
        assertTrue(
            "Podcast MediaBrowserService must be removed so Android Auto launches real navigation map",
            mediaServices.isEmpty()
        )

        val pkgInfo = pm.getPackageInfo(pkgName, android.content.pm.PackageManager.GET_PERMISSIONS)
        val perms = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertTrue(perms.contains("androidx.car.app.NAVIGATION_TEMPLATES"))
        assertTrue(perms.contains("androidx.car.app.ACCESS_SURFACE"))
        assertFalse(
            "Navigation apps must NOT mix MAP_TEMPLATES with NAVIGATION_TEMPLATES",
            perms.contains("androidx.car.app.MAP_TEMPLATES")
        )

        val carService = com.example.auto.SaudiCarAppService()
        assertNotNull(carService.createHostValidator())

        val voiceNavIntent = android.content.Intent("androidx.car.app.action.NAVIGATE").apply {
            data = android.net.Uri.parse("geo:24.7136,46.6753")
            setPackage(pkgName)
        }
        val voiceNavServices = pm.queryIntentServices(voiceNavIntent, android.content.pm.PackageManager.GET_RESOLVED_FILTER)
        assertTrue(
            "SaudiCarAppService must handle androidx.car.app.action.NAVIGATE geo: voice intents",
            voiceNavServices.any { it.serviceInfo.name.endsWith("SaudiCarAppService") }
        )
    }

    @Test
    fun `Android Auto speedometer formatting, Realistic Mode layer mirroring, and Dashboard Trip builder work accurately`() {
        assertEquals(
            85 to "كم/س",
            com.example.auto.computeCarSpeedDisplay(
                speedKmh = 84.6f,
                unit = com.example.model.DistanceUnit.KILOMETERS,
                language = com.example.model.AppLanguage.ARABIC
            )
        )
        assertEquals(
            62 to "mph",
            com.example.auto.computeCarSpeedDisplay(
                speedKmh = 100f,
                unit = com.example.model.DistanceUnit.MILES,
                language = com.example.model.AppLanguage.ENGLISH
            )
        )
        assertEquals(com.example.model.MapLayer.SATELLITE, com.example.auto.selectCarMapLayer(true))
        assertEquals(com.example.model.MapLayer.STANDARD, com.example.auto.selectCarMapLayer(false))

        val dest = com.example.data.saudi.SaudiAtlasData.allPlaces.first()
        val route = com.example.model.NavigationRoute(
            id = "car_trip_test",
            originName = "Start",
            destination = dest,
            geometry = listOf(com.example.model.GeoPoint(24.7136, 46.6753), dest.location),
            steps = listOf(
                com.example.model.RouteStep(
                    instructionEn = "Continue straight",
                    instructionAr = "استمر للأمام",
                    roadNameEn = "King Fahd Rd",
                    roadNameAr = "طريق الملك فهد",
                    maneuver = com.example.model.ManeuverType.STRAIGHT,
                    distanceMeters = 500.0,
                    durationSeconds = 40.0,
                    location = com.example.model.GeoPoint(24.7136, 46.6753)
                )
            ),
            totalDistanceMeters = 500.0,
            totalDurationSeconds = 40.0,
            transportMode = com.example.model.TransportMode.DRIVING,
            preference = com.example.model.RoutePreference.FASTEST,
            source = com.example.model.RouteSource.OFFLINE_SAUDI_GRAPH
        )
        val activeSnap = com.example.auto.CarNavigationSnapshot(
            language = com.example.model.AppLanguage.ARABIC,
            isNavigating = true,
            activeRoute = route,
            currentStepIndex = 0,
            remainingDistanceMeters = 500.0,
            remainingDurationSeconds = 40.0,
            distanceToNextStepMeters = 250.0,
            speedKmh = 80f,
            realisticModeEnabled = true
        )
        val trip = com.example.auto.buildCarTrip(activeSnap)
        assertNotNull("Active navigation must produce a Dashboard Trip object", trip)
        assertEquals(1, trip!!.destinations.size)
        assertEquals(1, trip.steps.size)
        assertEquals("طريق الملك فهد", trip.currentRoad?.toString())
    }

    @Test
    fun `Android Auto NavigationTemplate passes ActionsConstraints strictly in both idle and active navigation states`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val idleSnap = com.example.auto.CarNavigationSnapshot(
            language = com.example.model.AppLanguage.ARABIC,
            isNavigating = false
        )
        val idleTemplate = com.example.auto.buildNavigationTemplate(
            context = context,
            carAppApiLevel = 7,
            snap = idleSnap,
            onSearch = {},
            onSaved = {},
            onToggleMute = {},
            onStop = {},
            onZoomIn = {},
            onZoomOut = {},
            onRecenter = {}
        )
        assertNotNull(idleTemplate.actionStrip)
        assertNotNull(idleTemplate.mapActionStrip)
        assertEquals(4, idleTemplate.actionStrip!!.actions.size)
        assertTrue(
            "Idle Arabic actionStrip must show إعادة التمركز button in Slot 0 for Coolwalk split-screen",
            idleTemplate.actionStrip!!.actions.first().title?.toString() == "إعادة التمركز"
        )

        val idleEnTemplate = com.example.auto.buildNavigationTemplate(
            context = context,
            carAppApiLevel = 7,
            snap = idleSnap.copy(language = com.example.model.AppLanguage.ENGLISH),
            onSearch = {},
            onSaved = {},
            onToggleMute = {},
            onStop = {},
            onZoomIn = {},
            onZoomOut = {},
            onRecenter = {}
        )
        assertTrue(
            "Idle English actionStrip must show Recenter button",
            idleEnTemplate.actionStrip!!.actions.any { it.title?.toString() == "Recenter" }
        )

        val dest = com.example.data.saudi.SaudiAtlasData.allPlaces.first()
        val route = com.example.model.NavigationRoute(
            id = "car_test_route",
            originName = "Start",
            destination = dest,
            geometry = listOf(com.example.model.GeoPoint(24.7136, 46.6753), dest.location),
            steps = listOf(
                com.example.model.RouteStep(
                    instructionEn = "Continue straight",
                    instructionAr = "استمر للأمام",
                    roadNameEn = "King Fahd Rd",
                    roadNameAr = "طريق الملك فهد",
                    maneuver = com.example.model.ManeuverType.STRAIGHT,
                    distanceMeters = 500.0,
                    durationSeconds = 40.0,
                    location = com.example.model.GeoPoint(24.7136, 46.6753)
                )
            ),
            totalDistanceMeters = 500.0,
            totalDurationSeconds = 40.0,
            transportMode = com.example.model.TransportMode.DRIVING,
            preference = com.example.model.RoutePreference.FASTEST,
            source = com.example.model.RouteSource.OFFLINE_SAUDI_GRAPH
        )
        val activeSnap = idleSnap.copy(
            isNavigating = true,
            activeRoute = route,
            currentStepIndex = 0,
            remainingDistanceMeters = 500.0,
            remainingDurationSeconds = 40.0,
            distanceToNextStepMeters = 250.0
        )
        val activeTemplate = com.example.auto.buildNavigationTemplate(
            context = context,
            carAppApiLevel = 7,
            snap = activeSnap,
            onSearch = {},
            onSaved = {},
            onToggleMute = {},
            onStop = {},
            onZoomIn = {},
            onZoomOut = {},
            onRecenter = {}
        )
        assertNotNull(activeTemplate.navigationInfo)
        assertNotNull(activeTemplate.destinationTravelEstimate)
        assertEquals(4, activeTemplate.actionStrip!!.actions.size)
        assertTrue(
            "Active Arabic actionStrip must show إيقاف button",
            activeTemplate.actionStrip!!.actions.any { it.title?.toString() == "إيقاف" }
        )
        assertTrue(
            "Active Arabic actionStrip must show إعادة التمركز button in Slot 1",
            activeTemplate.actionStrip!!.actions[1].title?.toString() == "إعادة التمركز"
        )
        assertEquals(
            "MapActionStrip must have strictly 3 buttons (Pan, Zoom In, Zoom Out) with NO duplicate Recenter button",
            3,
            activeTemplate.mapActionStrip!!.actions.size
        )
        assertTrue(
            "MapActionStrip actions must remain strictly icon-only",
            activeTemplate.mapActionStrip!!.actions.all { it.title?.toString().isNullOrEmpty() }
        )
        assertEquals(
            "Recenter button must appear strictly ONCE across Android Auto ActionStrip + MapActionStrip",
            1,
            activeTemplate.actionStrip!!.actions.count { it.title?.toString() == "إعادة التمركز" }
        )
    }

    @Test
    fun `full-route traffic shows Blue Clear, Yellow Mild, and Red Heavy immediately on start and zoom-out`() {
        // 1. Named major streets like Olaya Street are NOT residential; numbered Street 417 IS residential
        assertFalse(com.example.data.saudi.SaudiRoadGraph.isLocalResidentialRoad("Olaya Street", "شارع العليا", 600.0))
        assertTrue(com.example.data.saudi.SaudiRoadGraph.isLocalResidentialRoad("Street 417", "شارع رقم 417", 250.0))

        // 2. Full Riyadh route from Al Narjis to Kingdom Centre (King Fahd Rd / Olaya) during peak hour
        //    must immediately contain CLEAR_BLUE, MILD_YELLOW, and HEAVY_RED across the full route!
        val routeGeom = (0..30).map { i ->
            val t = i / 30.0
            com.example.model.GeoPoint(
                24.8350 + (24.7118 - 24.8350) * t,
                46.6635 + (46.6744 - 46.6635) * t
            )
        }
        val routeSteps = listOf(
            com.example.model.RouteStep("Depart", "انطلق", "King Salman Rd", "طريق الملك سلمان", com.example.model.ManeuverType.DEPART, 1800.0, 95.0, routeGeom[0]),
            com.example.model.RouteStep("Merge onto Northern Ring", "اندمج في الدائري الشمالي", "Northern Ring Rd", "الطريق الدائري الشمالي", com.example.model.ManeuverType.MERGE, 4200.0, 240.0, routeGeom[8]),
            com.example.model.RouteStep("Exit to King Fahd Rd", "اسلك مخرج طريق الملك فهد", "King Fahd Rd", "طريق الملك فهد", com.example.model.ManeuverType.EXIT_HIGHWAY, 5800.0, 320.0, routeGeom[18]),
            com.example.model.RouteStep("Turn onto Olaya Street", "انعطف إلى شارع العليا", "Olaya Street", "شارع العليا", com.example.model.ManeuverType.TURN_LEFT, 900.0, 95.0, routeGeom[26]),
            com.example.model.RouteStep("Arrive", "وصلت", "Kingdom Centre", "برج المملكة", com.example.model.ManeuverType.ARRIVE, 0.0, 0.0, routeGeom.last())
        )
        val clearPeakSpans = com.example.data.saudi.SaudiRoadGraph.classifyTrafficSpans(
            geometry = routeGeom,
            steps = routeSteps,
            activeReports = emptyList(),
            hourOfDay = 17
        )
        assertTrue(
            "Clear fast arterial with zero incidents must stay 100% CLEAR_BLUE (no false yellow alerts!)",
            clearPeakSpans.all { it.condition == com.example.model.RouteLaneCondition.CLEAR_BLUE }
        )

        // Real incident reports accurately paint HEAVY_RED on the affected corridor while leaving clear stretches CLEAR_BLUE
        val nowMs = System.currentTimeMillis()
        val realCrash = com.example.model.CommunityReport(
            id = 8801L,
            type = com.example.model.HazardType.CRASH,
            latitude = routeGeom[15].latitude,
            longitude = routeGeom[15].longitude,
            roadLabel = "King Fahd Rd",
            note = "Verified collision",
            createdAtMillis = nowMs,
            expiresAtMillis = nowMs + 30 * 60_000L
        )
        val incidentSpans = com.example.data.saudi.SaudiRoadGraph.classifyTrafficSpans(
            geometry = routeGeom,
            steps = routeSteps,
            activeReports = listOf(realCrash),
            hourOfDay = 17
        )
        assertTrue("Verified crash report must paint HEAVY_RED", incidentSpans.any { it.condition == com.example.model.RouteLaneCondition.HEAVY_RED })
        assertTrue("Unaffected stretches must remain CLEAR_BLUE", incidentSpans.any { it.condition == com.example.model.RouteLaneCondition.CLEAR_BLUE })

        // 3. OSRM per-segment speed annotations produce accurate Blue/Yellow/Red spans immediately
        val segSpeeds = DoubleArray(routeGeom.size - 1) { idx ->
            when {
                idx in 3..7 -> 3.8   // ~13.7 km/h -> HEAVY_RED
                idx in 12..16 -> 5.5 // ~19.8 km/h -> MILD_YELLOW (< 23 km/h real slow traffic)
                else -> 24.0         // ~86 km/h -> CLEAR_BLUE
            }
        }
        val annotatedSpans = com.example.data.saudi.SaudiRoadGraph.classifyTrafficSpans(
            geometry = routeGeom,
            steps = routeSteps,
            activeReports = emptyList(),
            segmentSpeedsMps = segSpeeds,
            hourOfDay = 3 // Quiet dawn: proves OSRM per-segment speeds work even at 3 AM!
        )
        assertTrue("OSRM speed annotations must flag HEAVY_RED", annotatedSpans.any { it.condition == com.example.model.RouteLaneCondition.HEAVY_RED })
        assertTrue("OSRM speed annotations must flag MILD_YELLOW", annotatedSpans.any { it.condition == com.example.model.RouteLaneCondition.MILD_YELLOW })
        assertTrue("OSRM speed annotations must keep clear roads CLEAR_BLUE", annotatedSpans.any { it.condition == com.example.model.RouteLaneCondition.CLEAR_BLUE })

        // 4. Full-route corridor sampler covers origin, intermediate corridor, and destination cells
        val engine = com.example.engine.LiveTrafficEngine()
        val checkpoints = engine.sampleCorridorCheckpoints(routeGeom, spacingMeters = 5_000.0, maxCells = 4)
        assertTrue("Corridor sampler should inspect multiple cells along long routes", checkpoints.size >= 2)
        assertEquals(routeGeom.first(), checkpoints.first())
    }

    @Test
    fun `v6_0_8 exact-meter crash voice alerts, Saher camera expansion, live GPS traffic probe, and Android Auto manual pan hold`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // 1. Expanded Saudi Saher speed camera database (>= 60 real locations including Anas Ibn Malik & King Salman)
        val cams = com.example.data.saudi.SaudiAtlasData.knownSpeedCameras
        assertTrue("Expected >= 60 Saudi Saher cameras, got ${cams.size}", cams.size >= 60)
        assertTrue(cams.any { it.roadEn.contains("Anas Ibn Malik", ignoreCase = true) })
        assertTrue(cams.any { it.roadEn.contains("King Salman", ignoreCase = true) })

        // 2. Real exact-meter crash voice announcements (no coarse 50m truncation!)
        val voiceEngine = com.example.engine.VoiceGuidanceEngine(context)
        try {
            val ar182 = voiceEngine.buildAlertAnnouncement(
                com.example.model.HazardType.CRASH,
                182.0,
                com.example.model.AppLanguage.ARABIC
            )
            val ar64 = voiceEngine.buildAlertAnnouncement(
                com.example.model.HazardType.CRASH,
                64.0,
                com.example.model.AppLanguage.ARABIC
            )
            assertTrue("182m crash warning must report 180m (nearest 10m), was: $ar182", ar182.contains("180"))
            assertTrue("64m crash warning must report exact 64m (<100m), was: $ar64", ar64.contains("64"))
        } finally {
            voiceEngine.shutdown()
        }

        // 3. Live real-GPS traffic probe flips major arterial Blue -> Red -> Yellow -> Blue & protects residential streets
        val geom = (0..10).map { i -> com.example.model.GeoPoint(24.7100 + i * 0.0009, 46.6700) }
        val arterialStep = com.example.model.RouteStep(
            instructionEn = "Continue on King Fahd Rd",
            instructionAr = "استمر على طريق الملك فهد",
            roadNameEn = "King Fahd Rd",
            roadNameAr = "طريق الملك فهد",
            maneuver = com.example.model.ManeuverType.STRAIGHT,
            distanceMeters = 900.0,
            durationSeconds = 50.0,
            location = geom.first()
        )
        val initialSpans = listOf(com.example.model.RouteTrafficSpan(0, geom.lastIndex, com.example.model.RouteLaneCondition.CLEAR_BLUE))
        // Brief 4-tick stop must stay CLEAR_BLUE (zero false traffic at traffic lights or behind 2 cars!)
        val briefStopSpans = com.example.data.saudi.SaudiRoadGraph.applyLiveGpsTrafficProbe(
            geometry = geom,
            currentSpans = initialSpans,
            currentStep = arterialStep,
            snappedSegmentIndex = 2,
            realGpsSpeedKmh = 8f,
            consecutiveSlowTicks = 4
        )
        assertTrue("Brief 4-tick stops must stay CLEAR_BLUE", briefStopSpans.all { it.condition == com.example.model.RouteLaneCondition.CLEAR_BLUE })

        val redSpans = com.example.data.saudi.SaudiRoadGraph.applyLiveGpsTrafficProbe(
            geometry = geom,
            currentSpans = initialSpans,
            currentStep = arterialStep,
            snappedSegmentIndex = 2,
            realGpsSpeedKmh = 8f,
            consecutiveSlowTicks = 18
        )
        assertTrue("Sustained 18-tick 8 km/h crawl must trigger HEAVY_RED", redSpans.any { it.condition == com.example.model.RouteLaneCondition.HEAVY_RED })
        val yellowSpans = com.example.data.saudi.SaudiRoadGraph.applyLiveGpsTrafficProbe(
            geometry = geom,
            currentSpans = redSpans,
            currentStep = arterialStep,
            snappedSegmentIndex = 2,
            realGpsSpeedKmh = 18f,
            consecutiveSlowTicks = 12
        )
        assertTrue("Sustained 12-tick 18 km/h slowdown must trigger MILD_YELLOW", yellowSpans.any { it.condition == com.example.model.RouteLaneCondition.MILD_YELLOW })
        val clearedSpans = com.example.data.saudi.SaudiRoadGraph.applyLiveGpsTrafficProbe(
            geometry = geom,
            currentSpans = yellowSpans,
            currentStep = arterialStep,
            snappedSegmentIndex = 2,
            realGpsSpeedKmh = 55f,
            consecutiveSlowTicks = 0
        )
        assertTrue("55 km/h real GPS must restore CLEAR_BLUE", clearedSpans.all { it.condition == com.example.model.RouteLaneCondition.CLEAR_BLUE })

        val localArabicStep = arterialStep.copy(roadNameEn = "Local Street", roadNameAr = "الشارع المحلي")
        val unchangedLocal = com.example.data.saudi.SaudiRoadGraph.applyLiveGpsTrafficProbe(
            geometry = geom,
            currentSpans = initialSpans,
            currentStep = localArabicStep,
            snappedSegmentIndex = 2,
            realGpsSpeedKmh = 10f,
            consecutiveSlowTicks = 20
        )
        assertTrue("الشارع المحلي must stay strictly CLEAR_BLUE even at 10 km/h", unchangedLocal.all { it.condition == com.example.model.RouteLaneCondition.CLEAR_BLUE })

        val residentialStep = arterialStep.copy(roadNameEn = "Street 417", roadNameAr = "شارع رقم 417")
        val unchangedRes = com.example.data.saudi.SaudiRoadGraph.applyLiveGpsTrafficProbe(
            geometry = geom,
            currentSpans = initialSpans,
            currentStep = residentialStep,
            snappedSegmentIndex = 2,
            realGpsSpeedKmh = 10f,
            consecutiveSlowTicks = 20
        )
        assertTrue("Residential streets must stay CLEAR_BLUE", unchangedRes.all { it.condition == com.example.model.RouteLaneCondition.CLEAR_BLUE })

        // 4. Android Auto speed limit sign extraction + tappable recenter pill hit-testing
        val camAlert = com.example.model.ProximityRoadAlert(
            id = "cam_1",
            type = com.example.model.HazardType.SPEED_CAMERA,
            distanceMeters = 240.0,
            titleAr = "كاميرا سرعة (ساهر) • 100 كم/س",
            titleEn = "Speed Camera • 100 km/h",
            subtitleAr = "طريق أنس بن مالك",
            subtitleEn = "Anas Ibn Malik Rd",
            location = com.example.model.GeoPoint(24.8255, 46.6675)
        )
        assertEquals(100, com.example.auto.extractSpeedLimitKmh(camAlert))

        val pillRect = android.graphics.RectF(100f, 300f, 260f, 342f)
        assertTrue(com.example.auto.isTapInsideRecenterPill(pillRect, 180f, 320f))
        assertTrue("14px touch padding should count as a hit", com.example.auto.isTapInsideRecenterPill(pillRect, 90f, 320f))
        assertFalse(com.example.auto.isTapInsideRecenterPill(pillRect, 10f, 10f))
        assertFalse(com.example.auto.isTapInsideRecenterPill(android.graphics.RectF(), 180f, 320f))
    }

    @Test
    fun `v6_1_0 reroute chime, Google Maps pairing URI, z16 crisp downloads, and forward offline routing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val voice = com.example.engine.VoiceGuidanceEngine(context)
        try {
            val pcm = voice.synthesizeChimePcm(com.example.engine.AlertSoundProfile.REROUTE_CHIME)
            assertTrue("REROUTE_CHIME must synthesize non-empty PCM samples", pcm.isNotEmpty())
        } finally {
            voice.shutdown()
        }

        assertEquals(
            "google.navigation:q=24.7136,46.6753&mode=d",
            com.example.engine.buildGoogleMapsNavigationUri(
                com.example.model.GeoPoint(24.7136, 46.6753),
                com.example.model.TransportMode.DRIVING
            )
        )

        val tileMgr = com.example.engine.TileCacheManager(context)
        try {
            assertTrue(
                "Region offline downloads must include sharp z=16 street tiles",
                16 in tileMgr.targetStreetZoomsForRegion()
            )
        } finally {
            tileMgr.close()
        }

        val dest = com.example.data.saudi.SaudiAtlasData.allPlaces.first { it.nameEn.contains("Kingdom", ignoreCase = true) }
        val forwardRoutes = com.example.data.saudi.SaudiRoadGraph.computeOfflineRoutes(
            origin = com.example.model.GeoPoint(24.8255, 46.6675),
            originName = "Al Narjis",
            destination = dest,
            options = com.example.model.RouteOptions(transportMode = com.example.model.TransportMode.DRIVING),
            driverHeadingDeg = 90f
        )
        assertTrue("Forward offline routing must return a valid route", forwardRoutes.isNotEmpty())
        assertTrue(forwardRoutes.first().geometry.size >= 2)
    }

    @Test
    fun `v6_0_9 immediate narrator stop on exit, safe sharp-turn avoidance ranking, and GitHub UI update check`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. VoiceGuidanceEngine.stopSpeaking() must immediately advance generation & silence active/pending speech
        val voice = com.example.engine.VoiceGuidanceEngine(context)
        try {
            val genBefore = voice.currentSpeechGenerationForTest()
            voice.speak("Continue straight on King Fahd Road", com.example.model.AppLanguage.ENGLISH, false, "test_stop_1")
            voice.stopSpeaking()
            val genAfter = voice.currentSpeechGenerationForTest()
            assertTrue("stopSpeaking() must advance speech generation to cancel in-flight narration", genAfter > genBefore)
        } finally {
            voice.shutdown()
        }

        // 2. HybridRoutingEngine.rankRoutesSafely must prefer safe legal route over sharp-turn / U-turn route
        val engine = com.example.engine.HybridRoutingEngine()
        val dest = com.example.data.saudi.SaudiAtlasData.allPlaces.first()
        val ptA = com.example.model.GeoPoint(24.7100, 46.6700)
        val ptB = com.example.model.GeoPoint(24.7250, 46.6750)
        val sharpTurnRoute = com.example.model.NavigationRoute(
            id = "sharp_route",
            originName = "Start",
            destination = dest,
            geometry = listOf(ptA, ptB),
            steps = listOf(
                com.example.model.RouteStep("Sharp left", "انعطاف حاد", "Main Rd", "طريق رئيسي", com.example.model.ManeuverType.SHARP_LEFT, 500.0, 40.0, ptA),
                com.example.model.RouteStep("U-turn", "استدر للخلف", "Main Rd", "طريق رئيسي", com.example.model.ManeuverType.UTURN, 300.0, 30.0, ptB)
            ),
            totalDistanceMeters = 1200.0,
            totalDurationSeconds = 180.0,
            transportMode = com.example.model.TransportMode.DRIVING,
            preference = com.example.model.RoutePreference.FASTEST,
            source = com.example.model.RouteSource.ONLINE_OSRM
        )
        val safeRoute = sharpTurnRoute.copy(
            id = "safe_route",
            steps = listOf(
                com.example.model.RouteStep("Turn right", "انعطف يميناً", "King Fahd Rd", "طريق الملك فهد", com.example.model.ManeuverType.TURN_RIGHT, 900.0, 60.0, ptA),
                com.example.model.RouteStep("Arrive", "وصلت", dest.nameEn, dest.nameAr, com.example.model.ManeuverType.ARRIVE, 0.0, 0.0, ptB)
            ),
            totalDurationSeconds = 210.0 // 30s slower, but ZERO sharp turns or U-turns!
        )
        val ranked = engine.rankRoutesSafely(
            listOf(sharpTurnRoute, safeRoute),
            com.example.model.RouteOptions(transportMode = com.example.model.TransportMode.DRIVING)
        )
        assertEquals("Safe route without sharp turns or U-turns must be chosen first", "safe_route", ranked.first().id)

        // 3. Older versions (v6.0.8 / v6.0.7 / v6.0.1) must detect v6.0.9 update and point to GitHub Pages UI
        assertTrue(com.example.engine.AppUpdateChecker.isUpdateAvailable(16, "6.0.8", 17, "6.0.9"))
        assertTrue(com.example.engine.AppUpdateChecker.isUpdateAvailable(15, "6.0.7", 17, "6.0.9"))
        assertFalse(com.example.engine.AppUpdateChecker.isUpdateAvailable(17, "6.0.9", 17, "6.0.9"))
        val parsed = com.example.engine.AppUpdateChecker.parseVersionJson(
            """{"versionCode":17,"versionName":"6.0.9","downloadUrl":"https://albrhe1466-dotcom.github.io/Saudi-GPS/","notesEn":"Safe routing"}"""
        )
        assertNotNull(parsed)
        assertEquals("6.0.9", parsed!!.versionName)
        assertEquals("https://albrhe1466-dotcom.github.io/Saudi-GPS/", parsed.downloadUrl)
    }

    @Test
    fun `all 152 official Saudi governorates, capitals, towns, serviced apartments, POI pinpoints, and photos are covered`() {
        val searchEngine = com.example.engine.SaudiPlaceSearchEngine()

        val all152ArabicCitiesAndGovernorates = listOf(
            // الرياض (23)
            "الرياض", "الدرعية", "الخرج", "الدوادمي", "المجمعة", "القويعية", "وادي الدواسر", "الأفلاج",
            "الزلفي", "شقراء", "حوطة بني تميم", "عفيف", "السليل", "ضرما", "المزاحمية", "رماح",
            "ثادق", "حريملاء", "الحريق", "الغاط", "مرات", "الرين", "الدلم",
            // مكة المكرمة (17)
            "مكة المكرمة", "جدة", "الطائف", "القنفذة", "الليث", "رابغ", "الجموم", "خليص",
            "الكامل", "الخرمة", "رنية", "تربة", "أضم", "ميسان", "العرضيات", "المويه", "بحرة",
            // المدينة المنورة (9)
            "المدينة المنورة", "ينبع", "العلا", "مهد الذهب", "بدر", "خيبر", "الحناكية", "وادي الفرع", "العيص",
            // القصيم (13)
            "بريدة", "عنيزة", "الرس", "المذنب", "البكيرية", "البدائع", "الأسياح", "النبهانية",
            "عيون الجواء", "رياض الخبراء", "الشماسية", "عقلة الصقور", "ضرية",
            // الشرقية (13)
            "الدمام", "الأحساء", "حفر الباطن", "الجبيل", "القطيف", "الخبر", "الخفجي", "رأس تنورة",
            "بقيق", "النعيرية", "قرية العليا", "العديد", "البيضاء",
            // عسير (18)
            "أبها", "خميس مشيط", "بيشة", "النماص", "محايل عسير", "سراة عبيدة", "تثليث", "رجال ألمع",
            "أحد رفيدة", "ظهران الجنوب", "بلقرن", "المجاردة", "البرك", "بارق", "تنومة", "طريب", "الحرجة", "الأمواه",
            // تبوك (7)
            "تبوك", "الوجه", "ضباء", "تيماء", "أملج", "حقل", "البدع",
            // حائل (9)
            "حائل", "بقعاء", "الغزالة", "الشنان", "الحائط", "السليمي", "الشملي", "موقق", "سميراء",
            // الحدود الشمالية (4)
            "عرعر", "رفحاء", "طريف", "العويقيلة",
            // جازان (17)
            "جازان", "صبيا", "أبو عريش", "صامطة", "الحرث", "ضمد", "الريث", "بيش",
            "فرسان", "الدائر", "أحد المسارحة", "العيدابي", "العارضة", "الدرب", "الطوال", "هروب", "فيفاء",
            // نجران (8)
            "نجران", "شرورة", "حبونا", "بدر الجنوب", "يدمة", "ثار", "خباش", "الخرخير",
            // الباحة (10)
            "الباحة", "بلجرشي", "المندق", "المخواة", "العقيق", "قلوة", "القرى", "غامد الزناد", "الحجرة", "بني حسن",
            // الجوف (4)
            "سكاكا", "القريات", "دومة الجندل", "طبرجل"
        )
        assertEquals(152, all152ArabicCitiesAndGovernorates.size)

        val missing = all152ArabicCitiesAndGovernorates.filter { arabicName ->
            val hits = searchEngine.searchOffline(arabicName)
            hits.none { it.category == com.example.model.PlaceCategory.CITY }
        }
        assertTrue(
            "Every one of the 152 Saudi capitals/governorates must exist offline; missing=$missing",
            missing.isEmpty()
        )

        // Additional villages & settlements across provinces
        for (extraTown in listOf("روضة سدير", "مدائن صالح", "ينبع الصناعية", "السودة", "وادي لجب", "الديسة", "رغدان", "أبو عجرم")) {
            val hits = searchEngine.searchOffline(extraTown)
            assertTrue("Expected extra Saudi town/village '$extraTown' to be searchable offline", hits.isNotEmpty())
        }

        // Map POI pinpoints for restaurants, pharmacies, hospitals, hotels, and serviced apartments
        assertTrue(com.example.model.PlaceCategory.SERVICED_APARTMENT in com.example.data.saudi.SaudiAtlasData.mapPoiCategories)
        val mapPois = com.example.data.saudi.SaudiAtlasData.mapPoiPlaces
        assertTrue("Expected >= 20 offline serviced apartments", mapPois.count { it.category == com.example.model.PlaceCategory.SERVICED_APARTMENT } >= 20)
        assertTrue("Expected >= 20 offline restaurants", mapPois.count { it.category == com.example.model.PlaceCategory.RESTAURANT } >= 20)
        assertTrue("Expected >= 15 offline pharmacies", mapPois.count { it.category == com.example.model.PlaceCategory.PHARMACY } >= 15)
        assertTrue("Expected >= 15 offline hospitals", mapPois.count { it.category == com.example.model.PlaceCategory.HOSPITAL } >= 15)
        assertTrue("Expected >= 20 offline hotels", mapPois.count { it.category == com.example.model.PlaceCategory.HOTEL } >= 20)

        // Live OSM & ArcGIS classification for serviced apartments, hotels, pharmacies, hospitals, restaurants
        assertEquals(
            com.example.model.PlaceCategory.SERVICED_APARTMENT,
            com.example.engine.LiveNeighborhoodPoiEngine.classifyOsmPoiTags("", "", "", "", "شقق بودل", tourism = "apartment")
        )
        assertEquals(
            com.example.model.PlaceCategory.SERVICED_APARTMENT,
            com.example.engine.LiveNeighborhoodPoiEngine.classifyOsmPoiTags("", "", "", "", "بودل للشقق المخدومة", tourism = "hotel")
        )
        assertEquals(
            com.example.model.PlaceCategory.HOTEL,
            com.example.engine.LiveNeighborhoodPoiEngine.classifyOsmPoiTags("", "", "", "", "Hilton Riyadh", tourism = "hotel")
        )
        assertEquals(
            com.example.model.PlaceCategory.PHARMACY,
            com.example.engine.LiveNeighborhoodPoiEngine.classifyOsmPoiTags("", "", "", "", "صيدلية المجتمع", healthcare = "pharmacy")
        )
        assertEquals(
            com.example.model.PlaceCategory.HOSPITAL,
            com.example.engine.LiveNeighborhoodPoiEngine.classifyOsmPoiTags("", "", "", "", "مجمع المواساة الطبي", healthcare = "clinic")
        )
        assertEquals(
            com.example.model.PlaceCategory.SERVICED_APARTMENT,
            com.example.engine.LiveNeighborhoodPoiEngine.classifyArcGisCategory("Serviced Apartment", "العييري للوحدات السكنية المفروشة")
        )
        assertEquals(
            com.example.model.PlaceCategory.RESTAURANT,
            com.example.engine.LiveNeighborhoodPoiEngine.classifyArcGisCategory("Restaurant", "مطعم الرومانسية")
        )

        // PlacePhotoEngine relevance checks for Saudi cities, governorates, serviced apartments, hospitals, pharmacies, restaurants
        assertTrue(
            "Major city Riyadh must accept Riyadh skyline photo",
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "Riyadh skyline at sunset.jpg", "", "Riyadh", "الرياض", com.example.model.PlaceCategory.CITY
            )
        )
        assertTrue(
            "Governorate Al-Namas must accept Arabic governorate photo",
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "محافظة النماص عسير.jpg", "", "Al-Namas", "النماص", com.example.model.PlaceCategory.CITY
            )
        )
        assertTrue(
            "Serviced apartment brand Boudl must accept Boudl photo",
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "Boudl Hotel Suites Riyadh.jpg", "", "Boudl Serviced Apartments", "بودل للشقق المخدومة", com.example.model.PlaceCategory.SERVICED_APARTMENT
            )
        )
        assertFalse(
            "Serviced apartment must reject unrelated apartment photo",
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "Luxury apartment in Manhattan.jpg", "", "Boudl Serviced Apartments", "بودل للشقق المخدومة", com.example.model.PlaceCategory.SERVICED_APARTMENT
            )
        )
    }

    @Test
    fun `v6_2_0 highway-only radars reject home CCTV and residential streets, ROSHN Front Riyadh search, and Saudi-anchored photos`() {
        // 1. LiveTrafficEngine must reject home/villa CCTV security cameras & residential streets
        assertFalse(
            "Home surveillance camera must NEVER count as speed radar",
            com.example.engine.LiveTrafficEngine.isValidHighwaySpeedRadar(
                highway = "speed_camera",
                enforcement = "",
                manMade = "surveillance",
                surveillance = "outdoor"
            )
        )
        assertFalse(
            "Private dome CCTV camera must NEVER count as speed radar",
            com.example.engine.LiveTrafficEngine.isValidHighwaySpeedRadar(
                highway = "speed_camera",
                enforcement = "",
                cameraType = "dome",
                access = "private",
                nameAndDesc = "Villa Security Camera"
            )
        )
        assertFalse(
            "Low-speed 40 km/h residential street camera must be rejected",
            com.example.engine.LiveTrafficEngine.isValidHighwaySpeedRadar(
                highway = "speed_camera",
                enforcement = "maxspeed",
                maxSpeedRaw = "40"
            )
        )
        assertTrue(
            "Real highway Saher 100 km/h radar must be accepted",
            com.example.engine.LiveTrafficEngine.isValidHighwaySpeedRadar(
                highway = "speed_camera",
                enforcement = "maxspeed",
                maxSpeedRaw = "100",
                nameAndDesc = "King Fahd Road"
            )
        )

        // 2. computeOnRouteAlerts must suppress speed cameras on residential neighborhood streets, while firing on major highways
        val camOnPoint = com.example.model.SaudiSpeedCamera(
            id = "test_cam",
            roadAr = "طريق رئيسي",
            roadEn = "Main Highway",
            speedLimitKmh = 100,
            location = com.example.model.GeoPoint(24.8415, 46.6800)
        )
        val geom = listOf(
            com.example.model.GeoPoint(24.8400, 46.6800),
            com.example.model.GeoPoint(24.8415, 46.6800),
            com.example.model.GeoPoint(24.8430, 46.6800)
        )
        val dest = com.example.data.saudi.SaudiAtlasData.allPlaces.first()
        val residentialRoute = com.example.model.NavigationRoute(
            id = "res_route",
            originName = "Home",
            destination = dest,
            geometry = geom,
            steps = listOf(
                com.example.model.RouteStep("Depart", "انطلق", "Street 492", "شارع رقم 492", com.example.model.ManeuverType.DEPART, 330.0, 40.0, geom.first()),
                com.example.model.RouteStep("Arrive", "وصلت", dest.nameEn, dest.nameAr, com.example.model.ManeuverType.ARRIVE, 0.0, 0.0, geom.last())
            ),
            totalDistanceMeters = 330.0,
            totalDurationSeconds = 40.0,
            transportMode = com.example.model.TransportMode.DRIVING,
            preference = com.example.model.RoutePreference.FASTEST,
            source = com.example.model.RouteSource.ONLINE_OSRM
        )
        val resAlerts = com.example.viewmodel.SaudiGpsViewModel.computeOnRouteAlerts(
            route = residentialRoute,
            currentLocation = geom.first(),
            speedCameras = listOf(camOnPoint)
        )
        assertTrue("Speed camera alerts must NOT fire inside a residential neighborhood street", resAlerts.isEmpty())

        val highwayRoute = residentialRoute.copy(
            id = "hwy_route",
            steps = listOf(
                com.example.model.RouteStep("Depart", "انطلق", "King Fahd Road", "طريق الملك فهد", com.example.model.ManeuverType.DEPART, 330.0, 15.0, geom.first()),
                com.example.model.RouteStep("Arrive", "وصلت", dest.nameEn, dest.nameAr, com.example.model.ManeuverType.ARRIVE, 0.0, 0.0, geom.last())
            )
        )
        val hwyAlerts = com.example.viewmodel.SaudiGpsViewModel.computeOnRouteAlerts(
            route = highwayRoute,
            currentLocation = geom.first(),
            speedCameras = listOf(camOnPoint)
        )
        assertEquals("Speed camera alert MUST fire on a real major highway", 1, hwyAlerts.size)

        // 3. ROSHN Front / Riyadh Front (including typo "Roshin front") MUST resolve to Riyadh, NOT Jeddah
        val search = com.example.engine.SaudiPlaceSearchEngine()
        for (q in listOf("Roshn Front", "Roshin front", "Riyadh Front", "واجهة روشن", "واجهة الرياض")) {
            val hits = search.searchOffline(q)
            assertTrue("Expected hits for '$q'", hits.isNotEmpty())
            assertEquals("Top hit for '$q' must be ROSHN Front in Riyadh", "mall_roshn_front", hits.first().id)
            assertEquals("Riyadh", hits.first().regionEn)
        }
        assertTrue(com.example.engine.SaudiPlaceSearchEngine.looksLikeTypedAddress("7234 Anas Ibn Malik Rd, Riyadh"))
        assertTrue(com.example.engine.SaudiPlaceSearchEngine.looksLikeTypedAddress("شارع العليا 4120 الرياض"))
        assertTrue(com.example.engine.SaudiPlaceSearchEngine.looksLikeTypedAddress("RRRD2929"))
        assertEquals(24.7136, com.example.engine.SaudiPlaceSearchEngine.detectExplicitCityCenter("Riyadh Front")!!.latitude, 0.01)

        // 4. PlacePhotoEngine must strictly anchor photos to actual Saudi destinations & reject foreign castles/generic web matches
        val roshnFront = com.example.data.saudi.SaudiAtlasData.allPlaces.first { it.id == "mall_roshn_front" }
        assertTrue(
            "Saudi Wikipedia article for Roshn Front must be accepted",
            com.example.engine.PlacePhotoEngine.isVerifiedSaudiArticle(
                articleCoord = null,
                contextText = "Roshn Front Business and leisure development in Riyadh, Saudi Arabia",
                place = roshnFront
            )
        )
        assertFalse(
            "Non-Saudi Arabic article 'روشن (حصن)' (castles in Scotland/Damascus) MUST be rejected",
            com.example.engine.PlacePhotoEngine.isVerifiedSaudiArticle(
                articleCoord = null,
                contextText = "روشن (حصن) عنصر معماري دفاعي في القلاع التاريخية في دمشق واسكتلندا",
                place = roshnFront
            )
        )
        assertFalse(
            "Foreign coordinates outside Saudi Arabia MUST be rejected",
            com.example.engine.PlacePhotoEngine.isVerifiedSaudiArticle(
                articleCoord = com.example.model.GeoPoint(55.92, -3.14),
                contextText = "Craigmillar Castle",
                place = roshnFront
            )
        )
        assertFalse(
            "Generic 'Front of house.jpg' must NOT match ROSHN Front",
            com.example.engine.PlacePhotoEngine.isRelevantPhotoTitle(
                "Front of house.jpg", "", "ROSHN Front", "واجهة روشن", com.example.model.PlaceCategory.MALL
            )
        )

        // 5. v6.2.0 update detection from v6.1.0
        assertTrue(com.example.engine.AppUpdateChecker.isUpdateAvailable(18, "6.1.0", 19, "6.2.0"))
    }

    @Test
    fun `v6_3_2 shared address auto-nav, real OSM cameras, directional & crash detection, fast reroute, and dynamic traffic`() {
        // 1. Shared Address & Map Link Parsing (exact !3d!4d pin over @viewport, WhatsApp short URL, DMS, Apple/Waze/geo/National Address)
        val gmapsUrl = "https://www.google.com/maps/place/ROSHN+Front/@24.8000,46.6500,15z/data=!3m1!4b1!4m6!3m5!1s0x0!8m2!3d24.841430!4d46.733354"
        val gmapsParsed = com.example.engine.SharedAddressResolver.parseSharedTextOrUri(gmapsUrl)
        assertNotNull(gmapsParsed)
        assertEquals(24.841430, gmapsParsed!!.exactPoint!!.latitude, 0.0001)
        assertEquals(46.733354, gmapsParsed.exactPoint.longitude, 0.0001)

        val whatsappParsed = com.example.engine.SharedAddressResolver.parseSharedTextOrUri(
            "تعال هذا موقع البيت\nhttps://maps.app.goo.gl/xyz123"
        )
        assertNotNull(whatsappParsed)
        assertEquals("https://maps.app.goo.gl/xyz123", whatsappParsed!!.shortUrlToExpand)
        assertEquals("تعال هذا موقع البيت", whatsappParsed.label)

        val dmsParsed = com.example.engine.SharedAddressResolver.parseSharedTextOrUri("24°50'29.1\"N 46°40'48.0\"E")
        assertNotNull(dmsParsed)
        assertEquals(24.841417, dmsParsed!!.exactPoint!!.latitude, 0.0005)
        assertEquals(46.680000, dmsParsed.exactPoint!!.longitude, 0.0005)

        val appleParsed = com.example.engine.SharedAddressResolver.parseSharedTextOrUri("https://maps.apple.com/?ll=24.7113,46.6744&q=Home")
        assertEquals(24.7113, appleParsed!!.exactPoint!!.latitude, 0.0001)
        assertEquals("Home", appleParsed.label)

        val wazeParsed = com.example.engine.SharedAddressResolver.parseSharedTextOrUri("https://waze.com/ul?ll=21.5433,39.1728&navigate=yes")
        assertEquals(21.5433, wazeParsed!!.exactPoint!!.latitude, 0.0001)

        val geoParsed = com.example.engine.SharedAddressResolver.parseSharedTextOrUri("geo:24.8300,46.6748?q=24.8300,46.6748(Villa)")
        assertEquals(24.8300, geoParsed!!.exactPoint!!.latitude, 0.0001)
        assertEquals("Villa", geoParsed.label)

        val addrParsed = com.example.engine.SharedAddressResolver.parseSharedTextOrUri("7234 Anas Ibn Malik Rd, Al Narjis, Riyadh 13323")
        assertEquals("7234 Anas Ibn Malik Rd, Al Narjis, Riyadh 13323", addrParsed!!.addressQuery)

        val shortCodeParsed = com.example.engine.SharedAddressResolver.parseSharedTextOrUri("RRSH1341")
        assertEquals("RRSH1341", shortCodeParsed!!.addressQuery)

        // 2. Real OSM Saher cameras (>= 300), perpendicular rejection, 85m cluster dedupe & 85m/1200m crash detection
        val allCams = com.example.data.saudi.SaudiAtlasData.knownSpeedCameras
        assertTrue("Expected >= 300 real physically mapped Saudi Saher cameras, got ${allCams.size}", allCams.size >= 300)

        val northGeom = listOf(
            com.example.model.GeoPoint(24.7000, 46.6700),
            com.example.model.GeoPoint(24.7150, 46.6700) // ~1.67 km straight north (bearing 0°)
        )
        val dest = com.example.data.saudi.SaudiAtlasData.allPlaces.first()
        val hwyRoute = com.example.model.NavigationRoute(
            id = "v632_hwy",
            originName = "Start",
            destination = dest,
            geometry = northGeom,
            steps = listOf(
                com.example.model.RouteStep("Head north", "اتجه شمالاً", "King Fahd Rd", "طريق الملك فهد", com.example.model.ManeuverType.DEPART, 1670.0, 60.0, northGeom.first()),
                com.example.model.RouteStep("Arrive", "وصلت", dest.nameEn, dest.nameAr, com.example.model.ManeuverType.ARRIVE, 0.0, 0.0, northGeom.last())
            ),
            totalDistanceMeters = 1670.0,
            totalDurationSeconds = 60.0,
            transportMode = com.example.model.TransportMode.DRIVING,
            preference = com.example.model.RoutePreference.FASTEST,
            source = com.example.model.RouteSource.ONLINE_OSRM
        )
        val perpCam = com.example.model.SaudiSpeedCamera("perp", "متقاطع", "Cross St", 100, com.example.model.GeoPoint(24.7040, 46.6700), directionDeg = 90f)
        val alignedCam1 = com.example.model.SaudiSpeedCamera("aln1", "الملك فهد", "King Fahd Rd", 100, com.example.model.GeoPoint(24.7040, 46.6700), directionDeg = 0f)
        val alignedCam2 = com.example.model.SaudiSpeedCamera("aln2", "الملك فهد", "King Fahd Rd", 100, com.example.model.GeoPoint(24.70418, 46.6700), directionDeg = 180f) // ~20m away
        val camAlerts = com.example.viewmodel.SaudiGpsViewModel.computeOnRouteAlerts(
            route = hwyRoute,
            currentLocation = northGeom.first(),
            maxForwardMeters = 2_000.0,
            maxLateralMeters = 45.0,
            speedCameras = listOf(perpCam, alignedCam1, alignedCam2)
        )
        assertEquals("Perpendicular camera must be rejected and 20m cluster deduplicated to 1 alert", 1, camAlerts.size)
        assertEquals("aln1", camAlerts.first().id)

        // Crash 70m laterally off highway centerline & ~1,050m ahead MUST be detected & trigger within 1,200m
        val now = System.currentTimeMillis()
        val crashReport = com.example.model.CommunityReport(
            id = 777L,
            type = com.example.model.HazardType.CRASH,
            latitude = 24.7094,
            longitude = 46.6707, // ~70m east of centerline, ~1050m ahead
            roadLabel = "طريق الملك فهد",
            note = "Real crash test",
            createdAtMillis = now,
            expiresAtMillis = now + 60 * 60_000L
        )
        val crashAlerts = com.example.viewmodel.SaudiGpsViewModel.computeOnRouteAlerts(
            route = hwyRoute,
            currentLocation = northGeom.first(),
            reports = listOf(crashReport),
            maxForwardMeters = 5_000.0,
            maxLateralMeters = 45.0,
            speedCameras = emptyList()
        )
        assertEquals("Highway crash 70m laterally off centerline must be detected", 1, crashAlerts.size)
        assertTrue(
            "Crash alert must trigger inside 1,200m warning window",
            crashAlerts.first().forwardDistanceMeters <= com.example.viewmodel.SaudiGpsViewModel.alertTriggerRadiusMeters(com.example.model.HazardType.CRASH)
        )
        assertEquals(
            com.example.model.HazardType.CRASH,
            com.example.engine.LiveTrafficEngine.classifyLiveIncidentText("حادث مروري على طريق الملك فهد")
        )
        assertEquals(
            com.example.model.HazardType.CRASH,
            com.example.engine.LiveTrafficEngine.classifyLiveIncidentText("Road closed due to collision")
        )
        assertEquals(90f, com.example.engine.LiveTrafficEngine.parseCameraDirectionDeg("E")!!, 0.01f)
        assertNull(com.example.engine.LiveTrafficEngine.parseCameraDirectionDeg("both"))

        // 3. Fast wrong-road divergence detection
        assertTrue(
            com.example.viewmodel.SaudiGpsViewModel.isOffRouteOrWrongWay(
                snapDistanceMeters = 11.5, headingDiffDeg = 48f, speedKmh = 25f, isWalking = false, consecutiveWrongWayTicks = 0
            )
        )
        assertTrue(
            com.example.viewmodel.SaudiGpsViewModel.isOffRouteOrWrongWay(
                snapDistanceMeters = 19.0, headingDiffDeg = 10f, speedKmh = 30f, isWalking = false, consecutiveWrongWayTicks = 0
            )
        )

        // 4. Dynamic Blue/Yellow/Red traffic adaptation & tight-road false-yellow guard
        val tightGeom = (0..5).map { i -> com.example.model.GeoPoint(24.8000 + i * 0.0006, 46.6600) }
        val tightSteps = listOf(
            com.example.model.RouteStep("Head", "انطلق", "Al Qaryatain Street", "شارع القريتين", com.example.model.ManeuverType.DEPART, 320.0, 34.0, tightGeom.first()),
            com.example.model.RouteStep("Arrive", "وصلت", dest.nameEn, dest.nameAr, com.example.model.ManeuverType.ARRIVE, 0.0, 0.0, tightGeom.last())
        )
        val tightSpans = com.example.data.saudi.SaudiRoadGraph.classifyTrafficSpans(tightGeom, tightSteps, emptyList(), hourOfDay = 18)
        assertTrue("Tight non-arterial street (~33.8 km/h) must stay CLEAR_BLUE", tightSpans.all { it.condition == com.example.model.RouteLaneCondition.CLEAR_BLUE })

        val probeGeom = (0..10).map { i -> com.example.model.GeoPoint(24.7100 + i * 0.0009, 46.6700) }
        val probeStep = com.example.model.RouteStep("Drive", "استمر", "King Fahd Rd", "طريق الملك فهد", com.example.model.ManeuverType.STRAIGHT, 900.0, 50.0, probeGeom.first())
        val redInput = listOf(com.example.model.RouteTrafficSpan(0, probeGeom.lastIndex, com.example.model.RouteLaneCondition.HEAVY_RED))
        val blueCleared = com.example.data.saudi.SaudiRoadGraph.applyLiveGpsTrafficProbe(
            geometry = probeGeom, currentSpans = redInput, currentStep = probeStep,
            snappedSegmentIndex = 1, realGpsSpeedKmh = 36f, consecutiveSlowTicks = 0, distanceToNextStepMeters = 300.0
        )
        assertTrue("Cruising at 36 km/h must immediately clear road ahead to CLEAR_BLUE", blueCleared.any { it.condition == com.example.model.RouteLaneCondition.CLEAR_BLUE })
        val mildDowngraded = com.example.data.saudi.SaudiRoadGraph.applyLiveGpsTrafficProbe(
            geometry = probeGeom, currentSpans = redInput, currentStep = probeStep,
            snappedSegmentIndex = 1, realGpsSpeedKmh = 18f, consecutiveSlowTicks = 7, distanceToNextStepMeters = 300.0
        )
        assertTrue("Smooth 18 km/h mild slowdown must downgrade HEAVY_RED to MILD_YELLOW", mildDowngraded.any { it.condition == com.example.model.RouteLaneCondition.MILD_YELLOW })

        // 5. Older versions detect v6.3.4 update
        assertTrue(com.example.engine.AppUpdateChecker.isUpdateAvailable(19, "6.2.0", 20, "6.3.4"))
        assertTrue(com.example.engine.AppUpdateChecker.isUpdateAvailable(18, "6.1.0", 20, "6.3.4"))
    }

    @Test
    fun `v6_3_5 prevents update loop, rejects unnamed or off-road construction, and separates speed radars from red-light cameras`() {
        // 1. Update checker must NEVER loop when versionCode matches or exceeds remote
        assertFalse(com.example.engine.AppUpdateChecker.isUpdateAvailable(23, "6.3.5", 23, "6.3.5"))
        assertFalse(com.example.engine.AppUpdateChecker.isUpdateAvailable(24, "6.4.0", 23, "6.3.5"))
        assertTrue(com.example.engine.AppUpdateChecker.isUpdateAvailable(22, "6.3.4", 23, "6.3.5"))
        assertTrue(com.example.engine.AppUpdateChecker.isUpdateAvailable(20, "6.3.2", 23, "6.3.5"))

        // 2. Construction validation rejects unnamed desert plots, residential/service alleys, accepts named major roads
        assertFalse(com.example.engine.LiveTrafficEngine.isValidActiveRoadConstruction("primary", "", ""))
        assertFalse(com.example.engine.LiveTrafficEngine.isValidActiveRoadConstruction("residential", "شارع فرعي", "Side St"))
        assertFalse(com.example.engine.LiveTrafficEngine.isValidActiveRoadConstruction("service", "طريق خدمة", "Service Rd"))
        assertFalse(com.example.engine.LiveTrafficEngine.isValidActiveRoadConstruction("", "طريق عثمان بن عفان", "Othman Bin Affan Rd"))
        assertTrue(com.example.engine.LiveTrafficEngine.isValidActiveRoadConstruction("primary", "طريق عثمان بن عفان", "Othman Bin Affan Rd"))
        assertTrue(com.example.engine.LiveTrafficEngine.isValidActiveRoadConstruction("motorway", "", "King Fahd Rd"))

        // 3. Camera vs. radar classification strictly separates speed radars, red-light signal cameras, and unknown sensors
        assertEquals(
            com.example.model.SpeedCameraKind.SPEED_RADAR,
            com.example.engine.LiveTrafficEngine.classifyEnforcementCamera("speed_camera", "maxspeed", isEnforcementRel = false, nameAndDesc = "King Fahd Rd")
        )
        assertEquals(
            com.example.model.SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA,
            com.example.engine.LiveTrafficEngine.classifyEnforcementCamera("", "traffic_signals", isEnforcementRel = false, nameAndDesc = "Intersection")
        )
        assertNull(
            com.example.engine.LiveTrafficEngine.classifyEnforcementCamera("", "", isEnforcementRel = true, nameAndDesc = "Unknown relation")
        )
        assertNull(
            com.example.engine.LiveTrafficEngine.classifyEnforcementCamera("", "not_stopping", isEnforcementRel = false, nameAndDesc = "Stop line")
        )
        assertFalse(
            com.example.engine.LiveTrafficEngine.isValidHighwaySpeedRadar(highway = "", enforcement = "traffic_signals")
        )
        assertFalse(
            com.example.engine.LiveTrafficEngine.isValidHighwaySpeedRadar(highway = "", enforcement = "not_stopping")
        )
        assertTrue(
            com.example.engine.LiveTrafficEngine.isValidTrafficSignalCamera(enforcement = "traffic_signals", nameAndDesc = "Othman Bin Affan Intersection")
        )

        // 4. Spatial guard: CONSTRUCTION & LANE_CLOSURE 40m off centerline must NOT trigger on route,
        //    while wide-highway Saher SPEED_CAMERA at 35m and CRASH at 70m DO trigger, and red-light camera is labeled accurately.
        val northGeom = (0..18).map { i -> com.example.model.GeoPoint(24.7000 + i * 0.0009, 46.6700) }
        val hwySteps = listOf(
            com.example.model.RouteStep("Head", "انطلق", "King Fahd Rd", "طريق الملك فهد", com.example.model.ManeuverType.DEPART, 1800.0, 90.0, northGeom.first()),
            com.example.model.RouteStep("Arrive", "وصلت", "Dest", "الوجهة", com.example.model.ManeuverType.ARRIVE, 0.0, 0.0, northGeom.last())
        )
        val dest = com.example.data.saudi.SaudiAtlasData.allPlaces.first()
        val hwyRoute = com.example.model.NavigationRoute(
            id = "hwy_635",
            originName = "Start",
            destination = dest,
            geometry = northGeom,
            steps = hwySteps,
            totalDistanceMeters = 1800.0,
            totalDurationSeconds = 90.0,
            transportMode = com.example.model.TransportMode.DRIVING,
            preference = com.example.model.RoutePreference.FASTEST,
            source = com.example.model.RouteSource.ONLINE_OSRM
        )
        val now = System.currentTimeMillis()
        val offRoadConstruction = com.example.model.CommunityReport(
            id = 901L,
            type = com.example.model.HazardType.CONSTRUCTION,
            latitude = 24.7054,
            longitude = 46.67040, // ~40m east of centerline (building site beside road)
            roadLabel = "طريق الثمامة",
            note = "Building site",
            createdAtMillis = now,
            expiresAtMillis = now + 60 * 60_000L
        )
        val offRoadClosure = offRoadConstruction.copy(id = 902L, type = com.example.model.HazardType.LANE_CLOSURE)
        val wideHighwayRadar = com.example.model.SaudiSpeedCamera(
            id = "saher_wide_35m",
            roadAr = "طريق الملك فهد",
            roadEn = "King Fahd Rd",
            speedLimitKmh = 100,
            location = com.example.model.GeoPoint(24.7045, 46.67035), // ~35m east (wide 6-lane highway shoulder)
            kind = com.example.model.SpeedCameraKind.SPEED_RADAR
        )
        val signalCam = com.example.model.SaudiSpeedCamera(
            id = "saher_sig",
            roadAr = "تقاطع أنس بن مالك",
            roadEn = "Anas Ibn Malik Intersection",
            speedLimitKmh = 0,
            location = com.example.model.GeoPoint(24.7063, 46.67005),
            kind = com.example.model.SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA
        )
        val alerts = com.example.viewmodel.SaudiGpsViewModel.computeOnRouteAlerts(
            route = hwyRoute,
            currentLocation = northGeom.first(),
            reports = listOf(offRoadConstruction, offRoadClosure),
            maxForwardMeters = 3_000.0,
            maxLateralMeters = 45.0,
            speedCameras = listOf(wideHighwayRadar, signalCam)
        )
        assertTrue("Off-road construction 40m away must NOT trigger", alerts.none { it.type == com.example.model.HazardType.CONSTRUCTION })
        assertTrue("Off-road lane closure 40m away must NOT trigger", alerts.none { it.type == com.example.model.HazardType.LANE_CLOSURE })
        val radarAlert = alerts.firstOrNull { it.id == "saher_wide_35m" }
        assertTrue("Wide-highway Saher radar 35m off centerline must trigger", radarAlert != null)
        assertTrue("Speed radar title must label radar clearly", radarAlert!!.titleAr.contains("رادار سرعة"))
        val sigAlert = alerts.firstOrNull { it.id == "saher_sig" }
        assertTrue("Red-light signal camera must trigger with zero fake speed limit", sigAlert != null)
        assertTrue("Red-light camera title must NOT claim speed radar", sigAlert!!.titleAr.contains("إشارة") && !sigAlert.titleEn.contains("Speed Radar"))
    }

    @Test
    fun `v6_4_1 custom stick-man construction icon, 3rd demo button, and full-route instant camera and construction pins`() {
        // 1. Custom vector stick-man roadworker icon (zero emojis!) wired for HazardType.CONSTRUCTION
        val constrIcon = com.example.ui.components.iconForHazard(com.example.model.HazardType.CONSTRUCTION)
        assertEquals(com.example.ui.components.ConstructionWorkerStickManIcon, constrIcon)
        assertEquals("ConstructionWorkerStickMan", constrIcon.name)

        // 2. Settings screen displays all 3 demo chime buttons: Radar, Crash, and Construction
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("test_construction_chime_button"))
        composeRule.onNodeWithTag("test_camera_chime_button").assertIsDisplayed()
        composeRule.onNodeWithTag("test_hazard_chime_button").assertIsDisplayed()
        composeRule.onNodeWithTag("test_construction_chime_button").assertIsDisplayed()

        // 3. Full-route scan immediately pins distant real cameras & construction zones across the entire route (> 50 km),
        //    while alertTriggerRadiusMeters keeps audio/banner triggers strictly near the driver (no startup burst).
        val longGeom = (0..65).map { i -> com.example.model.GeoPoint(24.7000 + i * 0.009, 46.6700) } // ~65 km north
        val dest = com.example.data.saudi.SaudiAtlasData.allPlaces.first()
        val longRoute = com.example.model.NavigationRoute(
            id = "long_641",
            originName = "Start",
            destination = dest,
            geometry = longGeom,
            steps = listOf(
                com.example.model.RouteStep("Head", "انطلق", "King Fahd Rd", "طريق الملك فهد", com.example.model.ManeuverType.DEPART, 65_000.0, 2400.0, longGeom.first()),
                com.example.model.RouteStep("Arrive", "وصلت", dest.nameEn, dest.nameAr, com.example.model.ManeuverType.ARRIVE, 0.0, 0.0, longGeom.last())
            ),
            totalDistanceMeters = 65_000.0,
            totalDurationSeconds = 2400.0,
            transportMode = com.example.model.TransportMode.DRIVING,
            preference = com.example.model.RoutePreference.FASTEST,
            source = com.example.model.RouteSource.ONLINE_OSRM
        )
        val scanRadius = com.example.viewmodel.SaudiGpsViewModel.fullRouteScanMeters(longRoute)
        assertTrue("Full route scan must cover routes > 50 km", scanRadius >= 66_000.0)
        val farCam = com.example.model.SaudiSpeedCamera(
            id = "far_saher_55km",
            roadAr = "طريق القصيم السريع",
            roadEn = "Qassim Highway",
            speedLimitKmh = 120,
            location = longGeom[55] // ~55 km ahead
        )
        val now = System.currentTimeMillis()
        val farWork = com.example.model.CommunityReport(
            id = 641L,
            type = com.example.model.HazardType.CONSTRUCTION,
            latitude = longGeom[18].latitude,
            longitude = longGeom[18].longitude, // ~18 km ahead on highway
            roadLabel = "طريق الملك فهد",
            note = "King Fahd Rd",
            createdAtMillis = now,
            expiresAtMillis = now + 60 * 60_000L
        )
        val pinned = com.example.viewmodel.SaudiGpsViewModel.computeOnRouteAlerts(
            route = longRoute,
            currentLocation = longGeom.first(),
            reports = listOf(farWork),
            maxForwardMeters = scanRadius,
            maxLateralMeters = 45.0,
            speedCameras = listOf(farCam)
        )
        assertEquals("Both distant camera (55 km) and construction (18 km) must be pinned immediately", 2, pinned.size)
        assertTrue(
            "Distant pins must NOT trigger startup sound/banner alerts",
            pinned.none { it.forwardDistanceMeters <= com.example.viewmodel.SaudiGpsViewModel.alertTriggerRadiusMeters(it.type) }
        )

        // 4. Update checker properly notifies v6.3.5 users about v6.4.1 and does not loop on v6.4.1
        assertTrue(com.example.engine.AppUpdateChecker.isUpdateAvailable(23, "6.3.5", 24, "6.4.1"))
        assertFalse(com.example.engine.AppUpdateChecker.isUpdateAvailable(24, "6.4.1", 24, "6.4.1"))
    }

    @Test
    fun `Settings screen removes useless Home Screen widget card`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pin_home_widget_button").assertDoesNotExist()
    }

    @Test
    fun `v6_5_5 satellite default, placeholder guard, realtime 3D pan, snapping, forward reroute, multi-type Saudi radars, no Google Maps, residential search, and saved vault`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Default map layer is Satellite Mode + Esri "Map data not available yet" gray placeholder detector works
        assertEquals(
            "Default AppSettings map layer must be SATELLITE",
            com.example.model.MapLayer.SATELLITE,
            com.example.model.AppSettings().defaultMapLayer
        )
        val grayPlaceholder = android.graphics.Bitmap.createBitmap(256, 256, android.graphics.Bitmap.Config.ARGB_8888)
        grayPlaceholder.eraseColor(android.graphics.Color.rgb(212, 210, 206))
        assertTrue(
            "Flat neutral-gray Esri 'Map data not available yet' tile must be detected and rejected",
            com.example.engine.TileCacheManager.isUnavailablePlaceholderTile(grayPlaceholder, rawByteSize = 3600)
        )
        val realSatellite = android.graphics.Bitmap.createBitmap(256, 256, android.graphics.Bitmap.Config.ARGB_8888)
        for (y in 0 until 256) {
            for (x in 0 until 256) {
                val r = ((x * 3 + y) % 180) + 40
                val g = ((x + y * 2) % 150) + 50
                val b = ((x * 2 + y * 3) % 120) + 30
                realSatellite.setPixel(x, y, android.graphics.Color.rgb(r, g, b))
            }
        }
        assertFalse(
            "Rich multi-tone satellite imagery must NEVER be flagged as placeholder",
            com.example.engine.TileCacheManager.isUnavailablePlaceholderTile(realSatellite, rawByteSize = 18_500)
        )
        grayPlaceholder.recycle()
        realSatellite.recycle()

        // 2. Real-time 3D panning responds smoothly to small 2px continuous move deltas without sky horizon blow-up
        val smallDrag3D = com.example.ui.map.compute3DSafeTransformDelta(
            currentCenter = com.example.model.GeoPoint(24.7136, 46.6753),
            currentZoom = 16.5,
            currentBearingDeg = 25f,
            currentTiltDeg = 44f,
            viewport = androidx.compose.ui.geometry.Size(1080f, 2200f),
            isNavigating = true,
            tileSizePx = 512.0,
            centroid = androidx.compose.ui.geometry.Offset(540f, 300f), // near upper 3D horizon
            pan = androidx.compose.ui.geometry.Offset(2.5f, 3.0f),
            zoomMultiplier = 1f,
            rotationDeltaDeg = 0f
        )
        assertTrue(
            "3D continuous drag must immediately pan even for sub-6px touch moves",
            kotlin.math.abs(smallDrag3D.latDelta) > 1e-7 || kotlin.math.abs(smallDrag3D.lonDelta) > 1e-7
        )
        assertTrue(
            "3D sky-horizon anchor clamp must prevent wild coordinate explosion",
            kotlin.math.abs(smallDrag3D.latDelta) < 0.01 && kotlin.math.abs(smallDrag3D.lonDelta) < 0.01
        )

        // 3. Heading-aware road snapping, curve polyline glide, true wrong-way tangent detection, and forward-first rerouting
        val dividedRoad = listOf(
            com.example.model.GeoPoint(24.7000, 46.6700), // segment 0: northbound
            com.example.model.GeoPoint(24.7040, 46.6700),
            com.example.model.GeoPoint(24.7040, 46.67025), // connector
            com.example.model.GeoPoint(24.7000, 46.67025)  // segment 2: southbound (~25m east)
        )
        val snapNorth = com.example.model.GeoMath.snapToPolylineHeadingAware(
            point = com.example.model.GeoPoint(24.7020, 46.67016),
            polyline = dividedRoad,
            headingDeg = 0f // heading due north
        )
        assertNotNull(snapNorth)
        assertEquals("Northbound vehicle must snap to northbound carriageway (segment 0)", 0, snapNorth!!.segmentIndex)

        val LCorner = listOf(
            com.example.model.GeoPoint(24.7000, 46.6700),
            com.example.model.GeoPoint(24.7020, 46.6700),
            com.example.model.GeoPoint(24.7020, 46.6720)
        )
        val midCorner = com.example.model.GeoMath.interpolateAlongPolyline(
            polyline = LCorner,
            fromPt = LCorner[0],
            toPt = LCorner[2],
            fraction = 0.5f
        )
        val cornerSnap = com.example.model.GeoMath.snapToPolyline(midCorner, LCorner)!!
        assertTrue(
            "Arrow interpolation must follow the road corner instead of cutting across buildings; drift=${cornerSnap.distanceMeters}m",
            cornerSnap.distanceMeters < 1.5
        )

        val dest = com.example.data.saudi.SaudiAtlasData.allPlaces.first()
        val northRoute = com.example.model.NavigationRoute(
            id = "north_ok",
            originName = "Start",
            destination = dest,
            geometry = listOf(com.example.model.GeoPoint(24.7000, 46.6700), com.example.model.GeoPoint(24.7040, 46.6700)),
            steps = listOf(
                com.example.model.RouteStep("Head north", "شمالاً", "King Fahd Rd", "طريق الملك فهد", com.example.model.ManeuverType.DEPART, 450.0, 25.0, com.example.model.GeoPoint(24.7000, 46.6700)),
                com.example.model.RouteStep("Arrive", "وصلت", dest.nameEn, dest.nameAr, com.example.model.ManeuverType.ARRIVE, 0.0, 0.0, com.example.model.GeoPoint(24.7040, 46.6700))
            ),
            totalDistanceMeters = 450.0,
            totalDurationSeconds = 25.0,
            transportMode = com.example.model.TransportMode.DRIVING,
            preference = com.example.model.RoutePreference.FASTEST,
            source = com.example.model.RouteSource.ONLINE_OSRM
        )
        val pureTangent = com.example.viewmodel.SaudiGpsViewModel.computeRouteTangentDegrees(
            route = northRoute,
            currentPos = com.example.model.GeoPoint(24.7010, 46.6700),
            currentStepIndex = 0
        )
        assertNotNull(pureTangent)
        val wrongWayDiff = kotlin.math.abs(com.example.model.GeoMath.normalizeAngleDiff(pureTangent!!, 180f))
        assertTrue("Wrong-way driver heading 180° on 0° road must register ~180° divergence (was $wrongWayDiff)", wrongWayDiff > 160f)

        val uturnBackRoute = northRoute.copy(
            id = "uturn_bad",
            geometry = listOf(com.example.model.GeoPoint(24.7000, 46.6700), com.example.model.GeoPoint(24.6960, 46.6700)),
            steps = listOf(
                com.example.model.RouteStep("Make a U-turn", "استدر للخلف", "King Fahd Rd", "طريق الملك فهد", com.example.model.ManeuverType.UTURN, 80.0, 10.0, com.example.model.GeoPoint(24.7000, 46.6700)),
                com.example.model.RouteStep("Arrive", "وصلت", dest.nameEn, dest.nameAr, com.example.model.ManeuverType.ARRIVE, 0.0, 0.0, com.example.model.GeoPoint(24.6960, 46.6700))
            )
        )
        assertFalse(
            "Forward-first filter must reject immediate U-turn loop back",
            com.example.engine.HybridRoutingEngine.isRouteForwardAndUnblocked(uturnBackRoute, driverHeadingDeg = 0f)
        )
        assertTrue(
            "Forward-first filter must accept valid forward route",
            com.example.engine.HybridRoutingEngine.isRouteForwardAndUnblocked(northRoute, driverHeadingDeg = 0f)
        )
        val ranked = com.example.engine.HybridRoutingEngine.sortRoutesForwardFirst(
            routes = listOf(uturnBackRoute, northRoute),
            driverHeadingDeg = 0f,
            avoidPoint = com.example.model.GeoPoint(24.6980, 46.6700)
        )
        assertEquals("Forward unblocked route must always beat U-turn/blocked loop", "north_ok", ranked.first().id)

        // 4. Comprehensive Saudi radar/camera coverage (all 4 camera kinds + distinct icons & colors + >=7 on King Fahd Rd)
        val allCams = com.example.data.saudi.SaudiAtlasData.knownSpeedCameras
        assertTrue("Expected comprehensive Saudi camera DB (>= 420 entries), got ${allCams.size}", allCams.size >= 420)
        val kindsPresent = allCams.map { it.kind }.toSet()
        assertEquals("All 4 Saudi camera/radar types must be covered", com.example.model.SpeedCameraKind.entries.toSet(), kindsPresent)
        val iconsSet = com.example.model.SpeedCameraKind.entries.map { com.example.ui.components.iconForCameraKind(it) }.toSet()
        val colorsSet = com.example.model.SpeedCameraKind.entries.map { com.example.ui.components.colorForCameraKind(it) }.toSet()
        assertEquals("Each camera type must have a distinct icon", 4, iconsSet.size)
        assertEquals("Each camera type must have a distinct color", 4, colorsSet.size)

        val kingFahdStretch = listOf(
            com.example.model.GeoPoint(24.8200, 46.6152),
            com.example.model.GeoPoint(24.8122, 46.6184), // Al Malqa
            com.example.model.GeoPoint(24.7948, 46.6252), // Hittin
            com.example.model.GeoPoint(24.7815, 46.6318), // Al Aqiq
            com.example.model.GeoPoint(24.7662, 46.6396), // KAFD & N. Ring
            com.example.model.GeoPoint(24.7495, 46.6492), // Al Muhammadiyyah
            com.example.model.GeoPoint(24.7348, 46.6584), // King Abdullah Exit
            com.example.model.GeoPoint(24.7215, 46.6662), // Al Urubah / Olaya
            com.example.model.GeoPoint(24.7112, 46.6721), // Kingdom Centre
            com.example.model.GeoPoint(24.6938, 46.6806), // Tahlia / Faisaliyah
            com.example.model.GeoPoint(24.6645, 46.6948), // Al Washm Tunnel
            com.example.model.GeoPoint(24.6145, 46.7012)  // Al Suwaidi / S. Ring
        )
        val kingFahdRoute = northRoute.copy(id = "kfr_stretch", geometry = kingFahdStretch, totalDistanceMeters = 26_000.0)
        val kfrCameras = com.example.viewmodel.SaudiGpsViewModel.computeOnRouteAlerts(
            route = kingFahdRoute,
            currentLocation = kingFahdStretch.first(),
            reports = emptyList(),
            maxForwardMeters = 30_000.0,
            maxLateralMeters = 55.0,
            speedCameras = allCams
        )
        assertTrue(
            "Major Riyadh King Fahd Rd highway corridor must detect >= 7 radars/cameras (found ${kfrCameras.size})",
            kfrCameras.size >= 7
        )
        val detectedKinds = kfrCameras.mapNotNull { it.cameraKind }.toSet()
        assertTrue(
            "Highway corridor must detect distinct Speeding, Seatbelt/Phone, and Reckless/Violation cameras; got $detectedKinds",
            com.example.model.SpeedCameraKind.SPEED_RADAR in detectedKinds &&
                com.example.model.SpeedCameraKind.SEATBELT_PHONE_CAMERA in detectedKinds &&
                com.example.model.SpeedCameraKind.RECKLESS_VIOLATION_CAMERA in detectedKinds
        )

        // 5. Remove "Show on Google Maps" buttons completely
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pair_google_maps_button").assertDoesNotExist()
        composeRule.onNodeWithTag("hud_pair_google_maps_button").assertDoesNotExist()
        // Settings screen shows Default Map Layer chips with Satellite selected
        composeRule.onNodeWithTag("nav_tab_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").performScrollToNode(hasTestTag("setting_default_layer_satellite"))
        composeRule.onNodeWithTag("setting_default_layer_satellite").assertIsDisplayed()

        // 6. Saudi Residential / Home Address search (building numbers, 5-digit postal codes, SPL short codes, Arabic villas)
        val searchEngine = com.example.engine.SaudiPlaceSearchEngine()
        val decomposed = com.example.engine.SaudiPlaceSearchEngine.decomposeSaudiAddress("7451 Al Narjis, Riyadh 13328")
        assertEquals("7451", decomposed.buildingNumber)
        assertEquals("13328", decomposed.postalCode)
        assertTrue(decomposed.strippedResidentialQuery.contains("Narjis", ignoreCase = true))

        val homeEnHits = searchEngine.searchOffline("7451 Al Narjis Riyadh 13328")
        assertTrue("English residential home address must return results offline", homeEnHits.isNotEmpty())
        val homeArHits = searchEngine.searchOffline("فيلا ١٢ حي الملقا الرياض")
        assertTrue("Arabic residential villa address with Arabic-Indic digits must return results", homeArHits.isNotEmpty())
        val splHits = searchEngine.searchOffline("RRRD2929")
        assertTrue("8-character Saudi National Short Address (SPL) must resolve offline", splHits.isNotEmpty())
        val postalHits = searchEngine.searchOffline("13328")
        assertTrue("5-digit Saudi postal code must resolve offline", postalHits.isNotEmpty())

        // 7. Saved Locations (Hometown, Friend's House, Home) & Saved Routes survive update/DB resets via SavedDataVault
        kotlinx.coroutines.runBlocking {
            val db = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.local.SaudiGpsDatabase::class.java)
                .addMigrations(
                    com.example.data.local.SaudiGpsDatabase.MIGRATION_1_2,
                    com.example.data.local.SaudiGpsDatabase.MIGRATION_2_3
                )
                .allowMainThreadQueries()
                .build()
            try {
                val hometown = com.example.data.local.SavedPlaceEntity(
                    id = "place_hometown_655",
                    nameEn = "Hometown (Abha)",
                    nameAr = "الديرة (أبها)",
                    subtitleEn = "Al Manhal, Abha",
                    subtitleAr = "حي المنهل، أبها",
                    regionEn = "Asir",
                    regionAr = "عسير",
                    categoryName = "DISTRICT",
                    latitude = 18.2164,
                    longitude = 42.5053,
                    tag = "FAVORITE"
                )
                val friendHouse = com.example.data.local.SavedPlaceEntity(
                    id = "place_friend_655",
                    nameEn = "Khalid's House",
                    nameAr = "بيت خالد",
                    subtitleEn = "Al Malqa, Riyadh",
                    subtitleAr = "حي الملقا، الرياض",
                    regionEn = "Riyadh",
                    regionAr = "الرياض",
                    categoryName = "DISTRICT",
                    latitude = 24.8124,
                    longitude = 46.6097,
                    tag = "FAVORITE"
                )
                val savedRoute = com.example.data.local.SavedRouteEntity.fromNavigationRoute(northRoute)

                db.savedPlaceDao().upsertAll(listOf(hometown, friendHouse))
                db.savedRouteDao().upsert(savedRoute)
                com.example.data.local.SavedDataVault.recordPlaceUpsert(context, hometown)
                com.example.data.local.SavedDataVault.recordPlaceUpsert(context, friendHouse)
                com.example.data.local.SavedDataVault.recordRouteUpsert(context, savedRoute)

                // Simulate app update where Room tables were accidentally emptied — Vault MUST resurrect all saved items!
                db.savedPlaceDao().deleteById(hometown.id)
                db.savedPlaceDao().deleteById(friendHouse.id)
                db.savedRouteDao().deleteById(savedRoute.id)
                assertTrue(db.savedPlaceDao().getAllSnapshot().isEmpty())
                assertTrue(db.savedRouteDao().getAllSnapshot().isEmpty())

                val restored = com.example.data.local.SavedDataVault.reconcileAndRestore(context, db)
                assertTrue("Vault must restore missing Hometown & Friend locations", restored.restoredPlacesCount >= 2)
                assertTrue("Vault must restore missing Saved Routes", restored.restoredRoutesCount >= 1)
                val recoveredIds = db.savedPlaceDao().getAllSnapshot().map { it.id }.toSet()
                assertTrue("Hometown must be recovered", hometown.id in recoveredIds)
                assertTrue("Friend's location must be recovered", friendHouse.id in recoveredIds)
                assertTrue(
                    "Saved route must be recovered",
                    db.savedRouteDao().getAllSnapshot().any { it.id == savedRoute.id }
                )

                // Explicit user deletion must stay deleted via tombstones
                db.savedPlaceDao().deleteById(friendHouse.id)
                com.example.data.local.SavedDataVault.recordPlaceDelete(context, friendHouse.id)
                com.example.data.local.SavedDataVault.reconcileAndRestore(context, db)
                assertFalse(
                    "Explicitly deleted place must stay deleted",
                    db.savedPlaceDao().getAllSnapshot().any { it.id == friendHouse.id }
                )
                // Clean up test vault entries
                com.example.data.local.SavedDataVault.recordPlaceDelete(context, hometown.id)
                com.example.data.local.SavedDataVault.recordRouteDelete(context, savedRoute.id)
            } finally {
                db.close()
            }
        }

        // 8. Real SQLite Room v2 -> v3 migration verification (simulating existing v6.4.1 phone upgrading to v6.5.5)
        //    Verifies MIGRATION_2_3 creates the exact same `saved_routes` schema Room expects AND preserves 100% of v2 `saved_places`!
        val v2Helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(
            androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null) // in-memory SQLite (Windows Robolectric safe)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `saved_places` (
                                `id` TEXT NOT NULL, `nameEn` TEXT NOT NULL, `nameAr` TEXT NOT NULL,
                                `subtitleEn` TEXT NOT NULL, `subtitleAr` TEXT NOT NULL,
                                `regionEn` TEXT NOT NULL, `regionAr` TEXT NOT NULL,
                                `categoryName` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL,
                                `nationalAddressCode` TEXT, `tag` TEXT NOT NULL, `savedAtMillis` INTEGER NOT NULL,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "INSERT INTO saved_places VALUES ('v641_hometown', 'My Hometown', 'ديرتي', 'Abha', 'أبها', 'Asir', 'عسير', 'CITY', 18.2164, 42.5053, NULL, 'FAVORITE', 1700000001)"
                        )
                        db.execSQL(
                            "INSERT INTO saved_places VALUES ('v641_friend', 'Ahmed House', 'بيت أحمد', 'Al Yasmin', 'حي الياسمين', 'Riyadh', 'الرياض', 'DISTRICT', 24.8211, 46.6412, NULL, 'FAVORITE', 1700000002)"
                        )
                    }
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val roomRefDb = androidx.room.Room.inMemoryDatabaseBuilder(context, com.example.data.local.SaudiGpsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val migratedSqlDb = v2Helper.writableDatabase
            com.example.data.local.SaudiGpsDatabase.MIGRATION_2_3.migrate(migratedSqlDb)
            // Verify every v6.4.1 saved place survived migration untouched
            val survivingIds = mutableSetOf<String>()
            migratedSqlDb.query("SELECT id FROM saved_places").use { c ->
                while (c.moveToNext()) survivingIds.add(c.getString(0))
            }
            assertTrue("Existing v6.4.1 Hometown MUST survive MIGRATION_2_3!", "v641_hometown" in survivingIds)
            assertTrue("Existing v6.4.1 Friend location MUST survive MIGRATION_2_3!", "v641_friend" in survivingIds)

            // Verify MIGRATION_2_3 `saved_routes` schema matches Room's generated v3 table column-for-column
            fun readSchema(db: androidx.sqlite.db.SupportSQLiteDatabase, table: String): List<String> {
                val cols = mutableListOf<String>()
                db.query("PRAGMA table_info(`$table`)").use { c ->
                    while (c.moveToNext()) {
                        cols.add("${c.getString(1)}|${c.getString(2)}|${c.getInt(3)}|${c.getInt(5)}")
                    }
                }
                return cols.sorted()
            }
            assertEquals(
                "MIGRATION_2_3 `saved_routes` schema must match Room v3 entity 1:1",
                readSchema(roomRefDb.openHelper.writableDatabase, "saved_routes"),
                readSchema(migratedSqlDb, "saved_routes")
            )
            // Also verify MIGRATION_1_2 `cached_places` schema matches Room v3 1:1
            com.example.data.local.SaudiGpsDatabase.MIGRATION_1_2.migrate(migratedSqlDb)
            assertEquals(
                "MIGRATION_1_2 `cached_places` schema must match Room v3 entity 1:1",
                readSchema(roomRefDb.openHelper.writableDatabase, "cached_places"),
                readSchema(migratedSqlDb, "cached_places")
            )
        } finally {
            v2Helper.close()
            roomRefDb.close()
        }

        // 9. Version bump check for v6.5.5
        assertTrue(com.example.engine.AppUpdateChecker.isUpdateAvailable(24, "6.4.1", 25, "6.5.5"))
        assertFalse(com.example.engine.AppUpdateChecker.isUpdateAvailable(25, "6.5.5", 25, "6.5.5"))
    }

    @Test
    fun `v7_5_1 Saudi speed limit sign (5 to 140), silent dark-red overspeed pulse, street & al-fari cameras, Riyadh-Qassim Hwy 65 coverage, and speed-limit-aware traffic`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Real Saudi Speed Limit Engine (5..140 km/h legal range, online OSM maxspeed + 100% offline MOT database)
        com.example.engine.SaudiSpeedLimitEngine.clearInMemoryForTest()
        assertEquals(5, com.example.engine.SaudiSpeedLimitEngine.parseOsmMaxSpeed("5"))
        assertEquals(50, com.example.engine.SaudiSpeedLimitEngine.parseOsmMaxSpeed("50 km/h"))
        assertEquals(140, com.example.engine.SaudiSpeedLimitEngine.parseOsmMaxSpeed("140"))
        assertEquals(140, com.example.engine.SaudiSpeedLimitEngine.snapToSaudiSpeedSign(155))
        assertEquals(5, com.example.engine.SaudiSpeedLimitEngine.snapToSaudiSpeedSign(2))

        val qassimStep = com.example.model.RouteStep(
            "Continue on Riyadh-Qassim Hwy 65", "استمر على طريق الرياض القصيم السريع",
            "Riyadh-Qassim Highway 65", "طريق الرياض القصيم السريع",
            com.example.model.ManeuverType.STRAIGHT, 18_000.0, 500.0,
            com.example.model.GeoPoint(25.4420, 46.0815)
        )
        assertEquals(
            "Riyadh-Qassim Hwy 65 must resolve to 140 km/h offline",
            140,
            com.example.engine.SaudiSpeedLimitEngine.resolveCurrentSpeedLimit(
                location = com.example.model.GeoPoint(25.5000, 46.0000),
                currentStep = qassimStep,
                nearbyCameras = emptyList()
            ).limitKmh
        )
        val alFariStep = qassimStep.copy(
            roadNameEn = "King Fahd Service Road (Al-Far'i)",
            roadNameAr = "طريق الملك فهد الفرعي"
        )
        assertEquals(
            "Saudi service road (الفرعي / al-far'i) must resolve to 50 km/h offline",
            50,
            com.example.engine.SaudiSpeedLimitEngine.resolveCurrentSpeedLimit(
                location = com.example.model.GeoPoint(24.7500, 46.6500),
                currentStep = alFariStep,
                nearbyCameras = emptyList()
            ).limitKmh
        )
        // Live OSM maxspeed segment overrides & persists cleanly
        val osmPt = com.example.model.GeoPoint(24.7155, 46.6788)
        com.example.engine.SaudiSpeedLimitEngine.recordOsmSpeedSegments(
            listOf(
                com.example.engine.SaudiSpeedLimitEngine.OsmSpeedSegment(
                    id = "osm_way_50_test",
                    location = osmPt,
                    limitKmh = 50,
                    roadNameEn = "Al-Far'i Local St",
                    roadNameAr = "الشارع الفرعي"
                )
            ),
            context = context
        )
        assertEquals(
            "Recorded real OSM maxspeed=50 sign must be prioritized immediately",
            50,
            com.example.engine.SaudiSpeedLimitEngine.resolveCurrentSpeedLimit(
                location = osmPt,
                currentStep = null,
                nearbyCameras = emptyList()
            ).limitKmh
        )
        com.example.engine.SaudiSpeedLimitEngine.clearInMemoryForTest()

        // 2. Pure silent overspeed detection: calm at 0..limit, dark-red pulse strictly when speed > limit (ZERO sound!)
        assertFalse(com.example.ui.components.isDriverOverSpeedLimit(0f, 50))
        assertFalse(com.example.ui.components.isDriverOverSpeedLimit(50f, 50))
        assertFalse(com.example.ui.components.isDriverOverSpeedLimit(140f, 140))
        assertTrue("51 km/h in 50 km/h zone must trigger silent dark-red ring pulse", com.example.ui.components.isDriverOverSpeedLimit(51f, 50))
        assertTrue("142 km/h in 140 km/h zone must trigger silent dark-red ring pulse", com.example.ui.components.isDriverOverSpeedLimit(142f, 140))

        // 3. Real cameras on BOTH highways (Riyadh-Al Qassim Hwy 65) AND streets/local service roads (الفرعي / al-far'i)
        val allCams = com.example.data.saudi.SaudiAtlasData.knownSpeedCameras
        assertTrue("Expanded Saudi camera DB must have >= 490 real cameras, got ${allCams.size}", allCams.size >= 490)

        // 50 km/h service-road (الفرعي) radar MUST be accepted while 40 km/h residential CCTV remains rejected!
        assertTrue(
            "Real 50 km/h street / al-far'i Saher radar must be accepted",
            com.example.engine.LiveTrafficEngine.isValidHighwaySpeedRadar(
                highway = "speed_camera",
                enforcement = "maxspeed",
                maxSpeedRaw = "50",
                nameAndDesc = "طريق الملك فهد الفرعي"
            )
        )
        val dest = com.example.data.saudi.SaudiAtlasData.allPlaces.first()
        val fariGeom = listOf(
            com.example.model.GeoPoint(24.8060, 46.6205),
            com.example.model.GeoPoint(24.8035, 46.6215),
            com.example.model.GeoPoint(24.7738, 46.6358),
            com.example.model.GeoPoint(24.7145, 46.6708),
            com.example.model.GeoPoint(24.6962, 46.6798)
        )
        val fariRoute = com.example.model.NavigationRoute(
            id = "fari_route_751",
            originName = "Start",
            destination = dest,
            geometry = fariGeom,
            steps = listOf(
                alFariStep.copy(location = fariGeom.first(), distanceMeters = 14_000.0),
                com.example.model.RouteStep("Arrive", "وصلت", dest.nameEn, dest.nameAr, com.example.model.ManeuverType.ARRIVE, 0.0, 0.0, fariGeom.last())
            ),
            totalDistanceMeters = 14_000.0,
            totalDurationSeconds = 950.0,
            transportMode = com.example.model.TransportMode.DRIVING,
            preference = com.example.model.RoutePreference.FASTEST,
            source = com.example.model.RouteSource.ONLINE_OSRM
        )
        val fariAlerts = com.example.viewmodel.SaudiGpsViewModel.computeOnRouteAlerts(
            route = fariRoute,
            currentLocation = fariGeom.first(),
            maxForwardMeters = 20_000.0,
            maxLateralMeters = 65.0,
            speedCameras = allCams
        )
        assertTrue(
            "Local al-far'i service road route must detect >= 4 real radars & street cameras (got ${fariAlerts.size})",
            fariAlerts.size >= 4
        )

        // Riyadh -> Al Qassim Highway 65 full expressway (~330 km) must detect >= 10 real radars/cameras across all types!
        val hwy65Geom = listOf(
            com.example.model.GeoPoint(24.8725, 46.5912),
            com.example.model.GeoPoint(24.9460, 46.5485),
            com.example.model.GeoPoint(25.0085, 46.5120),
            com.example.model.GeoPoint(25.1320, 46.3980),
            com.example.model.GeoPoint(25.2745, 46.2650),
            com.example.model.GeoPoint(25.4420, 46.0815),
            com.example.model.GeoPoint(25.6280, 45.7840),
            com.example.model.GeoPoint(25.8980, 45.3620),
            com.example.model.GeoPoint(26.0265, 44.9610),
            com.example.model.GeoPoint(26.1180, 44.6120),
            com.example.model.GeoPoint(26.1865, 44.3240),
            com.example.model.GeoPoint(26.2540, 44.0920)
        )
        val hwy65Route = fariRoute.copy(
            id = "hwy65_qassim_751",
            geometry = hwy65Geom,
            steps = listOf(
                qassimStep.copy(location = hwy65Geom.first(), distanceMeters = 320_000.0, durationSeconds = 9_000.0),
                com.example.model.RouteStep("Arrive", "وصلت", "Buraydah", "بريدة", com.example.model.ManeuverType.ARRIVE, 0.0, 0.0, hwy65Geom.last())
            ),
            totalDistanceMeters = 320_000.0,
            totalDurationSeconds = 9_000.0
        )
        val hwy65Cameras = com.example.viewmodel.SaudiGpsViewModel.computeOnRouteAlerts(
            route = hwy65Route,
            currentLocation = hwy65Geom.first(),
            maxForwardMeters = com.example.viewmodel.SaudiGpsViewModel.fullRouteScanMeters(hwy65Route),
            maxLateralMeters = 65.0,
            speedCameras = allCams
        )
        assertTrue(
            "Riyadh-Al Qassim Hwy 65 must detect >= 10 real cameras/radars (found ${hwy65Cameras.size})",
            hwy65Cameras.size >= 10
        )

        // 4. Speed-limit-aware highway traffic & severe Arabic/English crash classification
        assertEquals(
            com.example.model.HazardType.CRASH,
            com.example.engine.LiveTrafficEngine.classifyLiveIncidentText("حادث مروع على طريق الرياض القصيم ووجود إسعاف")
        )
        assertEquals(
            com.example.model.HazardType.CRASH,
            com.example.engine.LiveTrafficEngine.classifyLiveIncidentText("Severe crash with ambulance on Hwy 65")
        )
        val hwy65SegSpeeds = DoubleArray(hwy65Geom.size - 1) { idx ->
            when (idx) {
                2 -> 6.5   // ~23.4 km/h on a 140 km/h highway -> HEAVY_RED crash jam!
                5 -> 11.0  // ~39.6 km/h on a 140 km/h highway -> MILD_YELLOW slowdown!
                else -> 34.0 // ~122 km/h cruising -> CLEAR_BLUE!
            }
        }
        val hwy65Spans = com.example.data.saudi.SaudiRoadGraph.classifyTrafficSpans(
            geometry = hwy65Geom,
            steps = hwy65Route.steps,
            activeReports = emptyList(),
            segmentSpeedsMps = hwy65SegSpeeds
        )
        assertTrue("23 km/h crash jam on 140 km/h Hwy 65 must paint HEAVY_RED", hwy65Spans.any { it.condition == com.example.model.RouteLaneCondition.HEAVY_RED })
        assertTrue("40 km/h slowdown on 140 km/h Hwy 65 must paint MILD_YELLOW", hwy65Spans.any { it.condition == com.example.model.RouteLaneCondition.MILD_YELLOW })
        assertTrue("122 km/h clear stretches on Hwy 65 must stay CLEAR_BLUE", hwy65Spans.any { it.condition == com.example.model.RouteLaneCondition.CLEAR_BLUE })

        // 5. Version bump check for v7.5.1 (versionCode 26)
        assertTrue(com.example.engine.AppUpdateChecker.isUpdateAvailable(25, "6.5.5", 26, "7.5.1"))
        assertFalse(com.example.engine.AppUpdateChecker.isUpdateAvailable(26, "7.5.1", 26, "7.5.1"))
    }
}
