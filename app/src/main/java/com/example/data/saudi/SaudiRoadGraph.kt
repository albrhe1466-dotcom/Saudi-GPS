package com.example.data.saudi

import com.example.model.*
import java.util.PriorityQueue
import kotlin.math.abs

enum class RoadClass {
    HIGHWAY,
    ARTERIAL,
    ELEVATED_BRIDGE,
    TUNNEL,
    RURAL_DESERT,
    RAIL_TRANSIT
}

data class RoadNode(
    val id: String,
    val nameEn: String,
    val nameAr: String,
    val point: GeoPoint
)

data class RoadEdge(
    val fromId: String,
    val toId: String,
    val roadNameEn: String,
    val roadNameAr: String,
    val roadClass: RoadClass,
    val speedLimitKmh: Double,
    val isToll: Boolean = false,
    val waypoints: List<GeoPoint> = emptyList()
)

/**
 * Genuine Saudi National Highway, Urban Arterial, Bridge/Tunnel, and Rail Transit Graph.
 * Used both for crisp offline vector road rendering AND offline Dijkstra/A* routing
 * when mobile internet is unavailable.
 */
object SaudiRoadGraph {

    val nodes: Map<String, RoadNode> = listOf(
        // Major intercity & dense Riyadh arterial junctions (accurate WGS84 intersections)
        RoadNode("riyadh_center", "Riyadh (King Fahd Rd)", "الرياض (طريق الملك فهد)", GeoPoint(24.7136, 46.6753)),
        RoadNode("riyadh_north", "Riyadh Northern Ring", "الدائري الشمالي الرياض", GeoPoint(24.7650, 46.6410)),
        RoadNode("riyadh_narjis_salman", "King Salman Rd (Al Narjis)", "طريق الملك سلمان (النرجس)", GeoPoint(24.8350, 46.6635)),
        RoadNode("riyadh_narjis_faisal", "King Faisal / Al-Qassim Corridor", "طريق الملك فيصل (شمال الرياض)", GeoPoint(24.8510, 46.6780)),
        RoadNode("riyadh_malqa_salman", "King Salman Rd (Al Malqa)", "طريق الملك سلمان (الملقا)", GeoPoint(24.8195, 46.6095)),
        RoadNode("riyadh_narjis_anas", "Anas Ibn Malik Rd (Al Narjis)", "طريق أنس بن مالك (النرجس)", GeoPoint(24.8255, 46.6675)),
        RoadNode("riyadh_yasmin_thumamah", "Al Thumamah Rd (Al Yasmin)", "طريق الثمامة (الياسمين)", GeoPoint(24.8125, 46.6600)),
        RoadNode("riyadh_imam_saud_kingfahd", "Imam Saud Rd (King Fahd)", "طريق الإمام سعود (الملك فهد)", GeoPoint(24.7560, 46.6525)),
        RoadNode("riyadh_imam_saud_uthman", "Imam Saud Rd (Uthman)", "طريق الإمام سعود (عثمان بن عفان)", GeoPoint(24.7735, 46.7010)),
        RoadNode("riyadh_kingabdulaziz_nring", "King Abdulaziz (Northern Ring)", "طريق الملك عبدالعزيز (الدائري الشمالي)", GeoPoint(24.7745, 46.6800)),
        RoadNode("riyadh_uthman_nring", "Uthman Ibn Affan (Northern Ring)", "عثمان بن عفان (الدائري الشمالي)", GeoPoint(24.7820, 46.6875)),
        RoadNode("riyadh_abubakr_nring", "Abu Bakr As-Siddiq (Northern Ring)", "أبو بكر الصديق (الدائري الشمالي)", GeoPoint(24.7765, 46.6730)),
        RoadNode("riyadh_western_ring", "Western Ring Rd", "الطريق الدائري الغربي", GeoPoint(24.6750, 46.5780)),
        RoadNode("riyadh_olaya_kingabdullah", "King Abdullah Rd (Olaya)", "طريق الملك عبدالله (العليا)", GeoPoint(24.7365, 46.6695)),
        RoadNode("riyadh_kafd_kingfahd", "King Fahd Rd (KAFD)", "طريق الملك فهد (كافد)", GeoPoint(24.7652, 46.6415)),
        RoadNode("riyadh_batha_center", "Al Batha Center", "وسط البطحاء", GeoPoint(24.6340, 46.7162)),
        RoadNode("riyadh_exit9_ering", "Eastern Ring (Exit 9)", "الدائري الشرقي (مخرج 9)", GeoPoint(24.7695, 46.7275)),
        RoadNode("riyadh_khurais_ering", "Eastern Ring (Khurais)", "الدائري الشرقي (خريص)", GeoPoint(24.7250, 46.7620)),
        RoadNode("riyadh_airport", "Airport Rd (RUH)", "طريق مطار الملك خالد", GeoPoint(24.9576, 46.6988)),
        RoadNode("riyadh_diriyah", "Diriyah Gate", "بوابة الدرعية", GeoPoint(24.7341, 46.5753)),
        RoadNode("riyadh_east", "Khurais Rd East", "طريق خريص شرقاً", GeoPoint(24.7210, 46.8450)),
        RoadNode("riyadh_south", "Riyadh Southern Ring", "الدائري الجنوبي الرياض", GeoPoint(24.5900, 46.7100)),
        RoadNode("alkharj", "Al-Kharj", "الخرج", GeoPoint(24.1556, 47.3346)),
        RoadNode("majmaah", "Al Majma'ah", "المجمعة", GeoPoint(25.9039, 45.3446)),
        RoadNode("buraydah", "Buraydah", "بريدة", GeoPoint(26.3260, 43.9750)),
        RoadNode("unaizah", "Unaizah", "عنيزة", GeoPoint(26.0844, 43.9935)),
        RoadNode("hail", "Hail", "حائل", GeoPoint(27.5114, 41.7208)),
        RoadNode("sakaka", "Sakaka (Al-Jouf)", "سكاكا (الجوف)", GeoPoint(29.9697, 40.2064)),
        RoadNode("arar", "Arar", "عرعر", GeoPoint(30.9753, 41.0381)),
        RoadNode("rafha", "Rafha", "رفحاء", GeoPoint(29.6264, 43.4906)),
        RoadNode("hafr", "Hafr Al-Batin", "حفر الباطن", GeoPoint(28.4328, 45.9708)),
        RoadNode("jubail", "Jubail", "الجبيل", GeoPoint(27.0174, 49.6225)),
        RoadNode("dammam", "Dammam", "الدمام", GeoPoint(26.4207, 50.0888)),
        RoadNode("dhahran", "Dhahran", "الظهران", GeoPoint(26.2361, 50.0393)),
        RoadNode("khobar", "Al Khobar", "الخبر", GeoPoint(26.2172, 50.1971)),
        RoadNode("qatif", "Qatif", "القطيف", GeoPoint(26.5654, 50.0089)),
        RoadNode("alahsa", "Al Ahsa (Hofuf)", "الأحساء (الهفوف)", GeoPoint(25.3800, 49.5888)),
        RoadNode("khurais", "Khurais", "خريص", GeoPoint(25.0760, 48.0340)),
        RoadNode("dawadmi", "Al Dawadmi", "الدوادمي", GeoPoint(24.5077, 44.3924)),
        RoadNode("afif", "Afif", "عفيف", GeoPoint(23.9065, 42.9172)),
        RoadNode("zalm", "Zalm (Highway 40)", "ظلم (طريق 40)", GeoPoint(22.7228, 42.1731)),
        RoadNode("taif", "Taif", "الطائف", GeoPoint(21.2703, 40.4158)),
        RoadNode("makkah", "Makkah", "مكة المكرمة", GeoPoint(21.4225, 39.8262)),
        RoadNode("jeddah", "Jeddah", "جدة", GeoPoint(21.4858, 39.1925)),
        RoadNode("jeddah_north", "Jeddah North Corniche", "الكورنيش الشمالي جدة", GeoPoint(21.6391, 39.1080)),
        RoadNode("rabigh", "Rabigh", "رابغ", GeoPoint(22.7986, 39.0349)),
        RoadNode("yanbu", "Yanbu", "ينبع", GeoPoint(24.0895, 38.0618)),
        RoadNode("madinah", "Madinah", "المدينة المنورة", GeoPoint(24.4672, 39.6112)),
        RoadNode("umluj", "Umluj", "أملج", GeoPoint(25.0213, 37.2685)),
        RoadNode("alwajh", "Al Wajh", "الوجه", GeoPoint(26.2455, 36.4525)),
        RoadNode("alula", "AlUla", "العلا", GeoPoint(26.6084, 37.9232)),
        RoadNode("tabuk", "Tabuk", "تبوك", GeoPoint(28.3838, 36.5550)),
        RoadNode("neom", "NEOM (Sharma)", "نيوم (شرما)", GeoPoint(28.0871, 35.1972)),
        RoadNode("albaha", "Al-Baha", "الباحة", GeoPoint(20.0129, 41.4677)),
        RoadNode("bisha", "Bisha", "بيشة", GeoPoint(19.9844, 42.5960)),
        RoadNode("abha", "Abha", "أبها", GeoPoint(18.2164, 42.5053)),
        RoadNode("khamis", "Khamis Mushait", "خميس مشيط", GeoPoint(18.3000, 42.7333)),
        RoadNode("jazan", "Jazan", "جازان", GeoPoint(16.8892, 42.5511)),
        RoadNode("qunfudhah", "Al Qunfudhah", "القنفذة", GeoPoint(19.1281, 41.0787)),
        RoadNode("wadi_dawasir", "Wadi Al-Dawasir", "وادي الدواسر", GeoPoint(20.4646, 44.7830)),
        RoadNode("najran", "Najran", "نجران", GeoPoint(17.5656, 44.2289)),
        RoadNode("sharurah", "Sharurah", "شرورة", GeoPoint(17.4840, 47.1100))
    ).associateBy { it.id }

    val edges: List<RoadEdge> = listOf(
        // Riyadh Urban Arterial, Elevated Bridges & Tunnels (dense junctions -> real avenues, no diagonal chords)
        RoadEdge("riyadh_narjis_salman", "riyadh_airport", "King Salman Rd to Airport", "طريق الملك سلمان نحو المطار", RoadClass.HIGHWAY, 120.0, waypoints = listOf(GeoPoint(24.8590, 46.6850), GeoPoint(24.9060, 46.6960))),
        RoadEdge("riyadh_narjis_salman", "riyadh_narjis_faisal", "Othman Bin Affan Rd North", "طريق عثمان بن عفان شمالاً", RoadClass.ARTERIAL, 90.0),
        RoadEdge("riyadh_narjis_faisal", "riyadh_airport", "Airport Corridor North", "محور المطار شمالاً", RoadClass.HIGHWAY, 110.0),
        RoadEdge("riyadh_narjis_salman", "riyadh_malqa_salman", "King Salman Rd West", "طريق الملك سلمان غرباً", RoadClass.HIGHWAY, 110.0),
        RoadEdge("riyadh_malqa_salman", "riyadh_kafd_kingfahd", "King Fahd Rd North", "طريق الملك فهد شمالاً", RoadClass.HIGHWAY, 110.0),
        RoadEdge("riyadh_narjis_salman", "riyadh_narjis_anas", "Abu Bakr As-Siddiq Rd", "طريق أبو بكر الصديق", RoadClass.ARTERIAL, 90.0),
        RoadEdge("riyadh_narjis_anas", "riyadh_yasmin_thumamah", "Al Thumamah / Abu Bakr Rd", "طريق الثمامة / أبو بكر الصديق", RoadClass.ARTERIAL, 90.0),
        RoadEdge("riyadh_yasmin_thumamah", "riyadh_abubakr_nring", "Abu Bakr As-Siddiq Rd South", "طريق أبو بكر الصديق جنوباً", RoadClass.ARTERIAL, 90.0),
        RoadEdge("riyadh_narjis_anas", "riyadh_uthman_nring", "Uthman Ibn Affan Rd", "طريق عثمان بن عفان", RoadClass.ARTERIAL, 90.0),
        RoadEdge("riyadh_uthman_nring", "riyadh_kingabdulaziz_nring", "Northern Ring Rd", "الطريق الدائري الشمالي", RoadClass.HIGHWAY, 110.0),
        RoadEdge("riyadh_kingabdulaziz_nring", "riyadh_abubakr_nring", "Northern Ring Rd", "الطريق الدائري الشمالي", RoadClass.HIGHWAY, 110.0),
        RoadEdge("riyadh_uthman_nring", "riyadh_imam_saud_uthman", "Uthman Ibn Affan Rd South", "طريق عثمان بن عفان جنوباً", RoadClass.ARTERIAL, 90.0),
        RoadEdge("riyadh_imam_saud_uthman", "riyadh_imam_saud_kingfahd", "Imam Saud Bin Abdulaziz Rd", "طريق الإمام سعود بن عبدالعزيز", RoadClass.ARTERIAL, 90.0),
        RoadEdge("riyadh_imam_saud_kingfahd", "riyadh_olaya_kingabdullah", "King Fahd Rd", "طريق الملك فهد", RoadClass.HIGHWAY, 100.0),
        RoadEdge("riyadh_imam_saud_kingfahd", "riyadh_north", "King Fahd Rd North", "طريق الملك فهد شمالاً", RoadClass.HIGHWAY, 100.0),
        RoadEdge("riyadh_imam_saud_uthman", "riyadh_exit9_ering", "Imam Saud Rd East", "طريق الإمام سعود شرقاً", RoadClass.ARTERIAL, 90.0),
        RoadEdge("riyadh_diriyah", "riyadh_western_ring", "Western Ring Rd", "الطريق الدائري الغربي", RoadClass.HIGHWAY, 110.0),
        RoadEdge("riyadh_western_ring", "riyadh_south", "Western Ring Rd South", "الدائري الغربي جنوباً", RoadClass.HIGHWAY, 110.0),
        RoadEdge("riyadh_abubakr_nring", "riyadh_kafd_kingfahd", "Northern Ring Rd West", "الطريق الدائري الشمالي غرباً", RoadClass.HIGHWAY, 110.0),
        RoadEdge("riyadh_kafd_kingfahd", "riyadh_north", "King Fahd Rd (KAFD Interchange)", "طريق الملك فهد (تقاطع كافد)", RoadClass.HIGHWAY, 100.0),
        RoadEdge("riyadh_uthman_nring", "riyadh_exit9_ering", "Northern Ring Rd East", "الطريق الدائري الشمالي شرقاً", RoadClass.HIGHWAY, 110.0),
        RoadEdge("riyadh_exit9_ering", "riyadh_khurais_ering", "Eastern Ring Rd", "الطريق الدائري الشرقي", RoadClass.HIGHWAY, 110.0),
        RoadEdge("riyadh_khurais_ering", "riyadh_east", "Khurais Rd East", "طريق خريص شرقاً", RoadClass.HIGHWAY, 100.0),
        RoadEdge("riyadh_olaya_kingabdullah", "riyadh_north", "King Fahd Rd North", "طريق الملك فهد شمالاً", RoadClass.ELEVATED_BRIDGE, 100.0),
        RoadEdge("riyadh_olaya_kingabdullah", "riyadh_center", "King Fahd Rd Central", "طريق الملك فهد", RoadClass.ELEVATED_BRIDGE, 100.0),
        RoadEdge("riyadh_center", "riyadh_batha_center", "King Fahd Rd to Al Batha", "طريق الملك فهد نحو البطحاء", RoadClass.ARTERIAL, 80.0, waypoints = listOf(GeoPoint(24.6750, 46.6910), GeoPoint(24.6480, 46.7090))),
        RoadEdge("riyadh_batha_center", "riyadh_south", "King Fahd Rd South", "طريق الملك فهد جنوباً", RoadClass.HIGHWAY, 100.0),
        RoadEdge("riyadh_center", "riyadh_north", "King Fahd Rd (Elevated)", "طريق الملك فهد (الجسر المعلق)", RoadClass.ELEVATED_BRIDGE, 100.0),
        RoadEdge("riyadh_north", "riyadh_airport", "Airport Rd (Highway 539)", "طريق مطار الملك خالد", RoadClass.HIGHWAY, 120.0, waypoints = listOf(GeoPoint(24.8150, 46.6630), GeoPoint(24.8880, 46.6880))),
        RoadEdge("riyadh_north", "riyadh_diriyah", "Northern Ring Rd", "الطريق الدائري الشمالي", RoadClass.HIGHWAY, 110.0),
        RoadEdge("riyadh_center", "riyadh_diriyah", "Makkah Al Mukarramah Rd", "طريق مكة المكرمة", RoadClass.ARTERIAL, 80.0),
        RoadEdge("riyadh_center", "riyadh_east", "Khurais Rd (Tunnel)", "طريق خريص (النفق)", RoadClass.TUNNEL, 90.0),
        RoadEdge("riyadh_center", "riyadh_south", "King Fahd Rd South", "طريق الملك فهد جنوباً", RoadClass.HIGHWAY, 100.0),
        RoadEdge("riyadh_south", "alkharj", "Highway 65 (Al-Kharj Rd)", "طريق 65 (طريق الخرج)", RoadClass.HIGHWAY, 120.0, waypoints = listOf(GeoPoint(24.4750, 46.8450), GeoPoint(24.3100, 47.0950))),

        // Highway 40: Dammam <-> Riyadh <-> Taif <-> Makkah <-> Jeddah
        RoadEdge("dammam", "khurais", "Highway 40 (Dammam–Riyadh Expwy)", "طريق 40 (الدمام - الرياض السريع)", RoadClass.HIGHWAY, 140.0),
        RoadEdge("khurais", "riyadh_east", "Highway 40 (Dammam–Riyadh Expwy)", "طريق 40 (الدمام - الرياض السريع)", RoadClass.HIGHWAY, 140.0),
        RoadEdge("riyadh_diriyah", "zalm", "Highway 40 (Riyadh–Taif Expwy)", "طريق 40 (الرياض - الطائف السريع)", RoadClass.HIGHWAY, 140.0),
        RoadEdge("zalm", "taif", "Highway 40 (Al-Sail Corridor)", "طريق 40 (السيل الكبير)", RoadClass.HIGHWAY, 120.0),
        RoadEdge("taif", "makkah", "Highway 15 (Al-Hada Escarpment)", "طريق 15 (عقبة الهدا)", RoadClass.ELEVATED_BRIDGE, 80.0),
        RoadEdge("makkah", "jeddah", "Highway 40 (Makkah–Jeddah Expwy)", "طريق 40 (طريق الحرمين مكة - جدة)", RoadClass.HIGHWAY, 120.0),

        // Alternative Riyadh–Taif via Dawadmi & Afif (Highway 50 / Non-Highway Desert Route)
        RoadEdge("riyadh_diriyah", "dawadmi", "Route 50 (Hijaz Old Rd)", "طريق 50 (طريق الحجاز القديم)", RoadClass.RURAL_DESERT, 100.0),
        RoadEdge("dawadmi", "afif", "Route 50 (Dawadmi–Afif)", "طريق 50 (الدوادمي - عفيف)", RoadClass.RURAL_DESERT, 100.0),
        RoadEdge("afif", "zalm", "Route 50 (Afif–Zalm)", "طريق 50 (عفيف - ظلم)", RoadClass.RURAL_DESERT, 100.0),

        // Eastern Province Network
        RoadEdge("dammam", "dhahran", "King Fahd Rd Eastern", "طريق الملك فهد الشرقية", RoadClass.ARTERIAL, 100.0),
        RoadEdge("dhahran", "khobar", "King Faisal Rd", "طريق الملك فيصل", RoadClass.ARTERIAL, 90.0),
        RoadEdge("dammam", "qatif", "Gulf Coastal Rd", "طريق الخليج الساحلي", RoadClass.ARTERIAL, 90.0),
        RoadEdge("qatif", "jubail", "Highway 613 (Jubail–Dammam)", "طريق 613 (الجبيل - الدمام)", RoadClass.HIGHWAY, 120.0),
        RoadEdge("dhahran", "alahsa", "Highway 95 (Abqaiq–Al Ahsa)", "طريق 95 (بقيق - الأحساء)", RoadClass.HIGHWAY, 120.0),
        RoadEdge("alahsa", "khurais", "Route 10 (Al Ahsa–Khurais)", "طريق 10 (الأحساء - خريص)", RoadClass.RURAL_DESERT, 110.0),
        RoadEdge("alahsa", "alkharj", "Highway 10 (Haradh Corridor)", "طريق 10 (طريق حرض)", RoadClass.RURAL_DESERT, 110.0),
        RoadEdge("jubail", "hafr", "Highway 85 (Abu Hadriyah–Hafr)", "طريق 85 (أبو حدرية - حفر الباطن)", RoadClass.HIGHWAY, 120.0),

        // Highway 65 North: Riyadh -> Majmaah -> Qassim -> Hail -> Sakaka -> Arar
        RoadEdge("riyadh_north", "majmaah", "Highway 65 (Riyadh–Qassim Expwy)", "طريق 65 (الرياض - القصيم السريع)", RoadClass.HIGHWAY, 140.0),
        RoadEdge("majmaah", "buraydah", "Highway 65 (Qassim Expwy)", "طريق 65 (سريع القصيم)", RoadClass.HIGHWAY, 140.0),
        RoadEdge("buraydah", "unaizah", "King Abdulaziz Rd Qassim", "طريق الملك عبدالعزيز القصيم", RoadClass.ARTERIAL, 100.0),
        RoadEdge("majmaah", "hafr", "Highway 50 North", "طريق 50 (المجمعة - حفر الباطن)", RoadClass.RURAL_DESERT, 110.0),
        RoadEdge("buraydah", "hail", "Highway 65 (Qassim–Hail Expwy)", "طريق 65 (القصيم - حائل السريع)", RoadClass.HIGHWAY, 140.0),
        RoadEdge("hail", "sakaka", "Highway 65 (Hail–Al-Jouf Expwy)", "طريق 65 (حائل - الجوف السريع)", RoadClass.HIGHWAY, 120.0),
        RoadEdge("sakaka", "arar", "Highway 85 (Northern Corridor)", "طريق 85 (طريق الشمال الدولي)", RoadClass.HIGHWAY, 120.0),
        RoadEdge("arar", "rafha", "Highway 85 (Arar–Rafha)", "طريق 85 (عرعر - رفحاء)", RoadClass.HIGHWAY, 120.0),
        RoadEdge("rafha", "hafr", "Highway 85 (Rafha–Hafr Al-Batin)", "طريق 85 (رفحاء - حفر الباطن)", RoadClass.HIGHWAY, 120.0),

        // Highway 15 / Red Sea Highway 5: Jeddah -> Rabigh -> Madinah / Yanbu -> AlUla -> Tabuk -> NEOM
        RoadEdge("jeddah", "jeddah_north", "King Abdulaziz / Corniche Rd", "طريق الملك عبدالعزيز والكورنيش", RoadClass.ARTERIAL, 80.0),
        RoadEdge("jeddah_north", "rabigh", "Highway 5 (Red Sea Coastal)", "طريق 5 (طريق الساحل الغربي)", RoadClass.HIGHWAY, 120.0),
        RoadEdge("rabigh", "madinah", "Highway 15 (Hijrah Expwy)", "طريق 15 (طريق الهجرة السريع)", RoadClass.HIGHWAY, 140.0),
        RoadEdge("rabigh", "yanbu", "Highway 5 (Rabigh–Yanbu)", "طريق 5 (رابغ - ينبع)", RoadClass.HIGHWAY, 120.0),
        RoadEdge("yanbu", "madinah", "Highway 60 (Yanbu–Madinah Expwy)", "طريق 60 (ينبع - المدينة السريع)", RoadClass.HIGHWAY, 120.0),
        RoadEdge("madinah", "buraydah", "Highway 60 (Madinah–Qassim Expwy)", "طريق 60 (المدينة - القصيم السريع)", RoadClass.HIGHWAY, 140.0),
        RoadEdge("madinah", "hail", "Highway 70 (Madinah–Hail)", "طريق 70 (المدينة - حائل)", RoadClass.HIGHWAY, 120.0),
        RoadEdge("madinah", "alula", "Highway 15 / Route 375 (Khaybar–AlUla)", "طريق 15 / 375 (خيبر - العلا)", RoadClass.RURAL_DESERT, 110.0),
        RoadEdge("yanbu", "umluj", "Highway 5 (Red Sea Coastal)", "طريق 5 (ينبع - أملج الساحلي)", RoadClass.HIGHWAY, 110.0),
        RoadEdge("umluj", "alwajh", "Highway 5 (Umluj–Al Wajh)", "طريق 5 (أملج - الوجه)", RoadClass.HIGHWAY, 110.0),
        RoadEdge("alwajh", "alula", "Route 375 (Al Wajh–AlUla)", "طريق 375 (الوجه - العلا)", RoadClass.RURAL_DESERT, 100.0),
        RoadEdge("alwajh", "neom", "Highway 5 (Duba–NEOM Coastal)", "طريق 5 (ضباء - نيوم الساحلي)", RoadClass.HIGHWAY, 120.0),
        RoadEdge("alula", "tabuk", "Highway 15 (AlUla–Tabuk)", "طريق 15 (العلا - تبوك)", RoadClass.HIGHWAY, 120.0),
        RoadEdge("tabuk", "neom", "Highway 394 (Tabuk–NEOM)", "طريق 394 (تبوك - نيوم)", RoadClass.HIGHWAY, 120.0),
        RoadEdge("tabuk", "hail", "Highway 70 (Tayma–Hail)", "طريق 70 (تيماء - حائل)", RoadClass.RURAL_DESERT, 110.0),
        RoadEdge("tabuk", "sakaka", "Highway 80 (Tabuk–Al-Jouf)", "طريق 80 (تبوك - الجوف)", RoadClass.HIGHWAY, 120.0),

        // Southern Mountains & Desert Corridors: Taif -> Al-Baha -> Abha -> Jazan & Najran -> Riyadh
        RoadEdge("taif", "albaha", "Highway 15 (Sarawat Scenic Rd)", "طريق 15 (طريق السراة السياحي)", RoadClass.ARTERIAL, 90.0),
        RoadEdge("albaha", "abha", "Highway 15 (Al-Baha–Abha)", "طريق 15 (الباحة - أبها)", RoadClass.ARTERIAL, 90.0),
        RoadEdge("albaha", "bisha", "Route 211 (Al-Baha–Bisha)", "طريق 211 (الباحة - بيشة)", RoadClass.RURAL_DESERT, 100.0),
        RoadEdge("bisha", "khamis", "Highway 15 East (Bisha–Khamis)", "طريق بيشة - خميس مشيط", RoadClass.HIGHWAY, 110.0),
        RoadEdge("abha", "khamis", "King Fahd Rd Asir", "طريق الملك فهد عسير", RoadClass.ARTERIAL, 90.0),
        RoadEdge("abha", "jazan", "Highway 55 (Al-Darb Escarpment)", "طريق 55 (عقبة ضلع - الدرب)", RoadClass.ELEVATED_BRIDGE, 80.0),
        RoadEdge("jeddah", "qunfudhah", "Highway 5 South (Coastal)", "طريق 5 (الساحل الجنوبي)", RoadClass.HIGHWAY, 110.0),
        RoadEdge("qunfudhah", "jazan", "Highway 5 (Qunfudhah–Jazan)", "طريق 5 (القنفذة - جازان)", RoadClass.HIGHWAY, 110.0),
        RoadEdge("khamis", "najran", "Highway 15 (Asir–Najran)", "طريق 15 (عسير - نجران)", RoadClass.HIGHWAY, 110.0),
        RoadEdge("najran", "sharurah", "Route 177 (Empty Quarter)", "طريق 177 (الربع الخالي)", RoadClass.RURAL_DESERT, 110.0),
        RoadEdge("najran", "wadi_dawasir", "Highway 177 / 30 (Najran–Wadi)", "طريق 177 / 30 (نجران - وادي الدواسر)", RoadClass.HIGHWAY, 120.0),
        RoadEdge("wadi_dawasir", "alkharj", "Highway 10 / 65 (Wadi–Riyadh)", "طريق 65 (وادي الدواسر - الخرج)", RoadClass.HIGHWAY, 120.0),
        RoadEdge("bisha", "wadi_dawasir", "Route 30 (Bisha–Wadi Al-Dawasir)", "طريق 30 (بيشة - وادي الدواسر)", RoadClass.RURAL_DESERT, 100.0)
    )

    // Public Transit Rail Lines (Haramain HSR + SAR East + SAR North) for Public Transit Layer
    val transitCorridors: List<Pair<String, List<GeoPoint>>> = listOf(
        "Haramain High-Speed Rail" to listOf(
            GeoPoint(21.4167, 39.7867), // Makkah
            GeoPoint(21.4998, 39.2456), // Jeddah
            GeoPoint(21.6796, 39.1565), // KAIA
            GeoPoint(22.4326, 39.1235), // KAEC
            GeoPoint(24.4694, 39.6997)  // Madinah
        ),
        "SAR Eastern Line" to listOf(
            GeoPoint(24.6515, 46.7425), // Riyadh East
            GeoPoint(25.3820, 49.5910), // Hofuf
            GeoPoint(25.9320, 49.6710), // Abqaiq
            GeoPoint(26.4227, 50.0686)  // Dammam
        ),
        "SAR Northern Line" to listOf(
            GeoPoint(24.8355, 46.7277), // Riyadh North
            GeoPoint(25.8850, 45.3600), // Majmaah
            GeoPoint(26.3510, 44.0200), // Qassim
            GeoPoint(27.5420, 41.7600), // Hail
            GeoPoint(29.9200, 40.2100)  // Al-Jouf
        )
    )

    private val adjacency: Map<String, List<Pair<String, RoadEdge>>> by lazy {
        val map = HashMap<String, MutableList<Pair<String, RoadEdge>>>()
        for (edge in edges) {
            map.getOrPut(edge.fromId) { mutableListOf() }.add(edge.toId to edge)
            map.getOrPut(edge.toId) { mutableListOf() }.add(edge.fromId to edge)
        }
        map
    }

    /**
     * Computes genuine shortest/fastest routes across the Saudi road graph completely offline
     * using Dijkstra's algorithm, with alternative route generation by penalizing primary edges.
     */
    fun computeOfflineRoutes(
        origin: GeoPoint,
        originName: String,
        destination: SaudiPlace,
        options: RouteOptions,
        driverHeadingDeg: Float? = null
    ): List<NavigationRoute> {
        val directDist = GeoMath.distanceMeters(origin, destination.location)
        val startNode = findForwardStartNode(origin, destination.location, driverHeadingDeg)
            ?: return listOf(
                buildLocalUrbanRoute(origin, originName, destination, options, variant = 0),
                buildLocalUrbanRoute(origin, originName, destination, options, variant = 1)
            )
        val endNode = findNearestNode(destination.location)

        // Only use the simple 2-leg street-grid fallback for very short neighborhood hops (< 1.8 km)
        // or when origin & destination share the same nearest arterial junction.
        // All intra-city Riyadh/Jeddah/Dammam trips >= 1.8 km route via real arterial junctions via Dijkstra!
        if (startNode.id == endNode.id || directDist < 1_800.0) {
            val primary = buildLocalUrbanRoute(origin, originName, destination, options, variant = 0)
            val alt = buildLocalUrbanRoute(origin, originName, destination, options, variant = 1)
            return listOf(primary, alt)
        }

        val primaryEdgePath = runDijkstra(startNode.id, endNode.id, options, penalizedEdges = emptySet())
            ?: return listOf(buildLocalUrbanRoute(origin, originName, destination, options, variant = 0))

        val assembledPrimary = assembleRoute(
            id = "offline_primary_${System.currentTimeMillis()}",
            origin = origin,
            originName = originName,
            destination = destination,
            edgePath = primaryEdgePath,
            options = options,
            labelEn = when (options.preference) {
                RoutePreference.FASTEST -> "Fastest Offline Route"
                RoutePreference.SHORTEST -> "Shortest Offline Route"
                RoutePreference.SIMPLER -> "Simpler Highway Route"
            },
            labelAr = when (options.preference) {
                RoutePreference.FASTEST -> "أسرع مسار دون إنترنت"
                RoutePreference.SHORTEST -> "أقصر مسار دون إنترنت"
                RoutePreference.SIMPLER -> "أبسط مسار دون إنترنت"
            }
        )

        // Sanity guard: if arterial Dijkstra detours wildly (> 2.4x + 2.5 km), fall back to grid-aligned urban route
        if (assembledPrimary.totalDistanceMeters > directDist * 2.4 + 2_500.0) {
            val primary = buildLocalUrbanRoute(origin, originName, destination, options, variant = 0)
            val alt = buildLocalUrbanRoute(origin, originName, destination, options, variant = 1)
            return listOf(primary, alt)
        }

        val routes = mutableListOf<NavigationRoute>()
        routes.add(assembledPrimary)

        // Attempt an alternative path by penalizing middle edges of the primary path
        val penalized = primaryEdgePath.map { edgeKey(it.first, it.second) }.toSet()
        val altEdgePath = runDijkstra(startNode.id, endNode.id, options, penalizedEdges = penalized)
        if (altEdgePath != null && altEdgePath.map { it.second } != primaryEdgePath.map { it.second }) {
            routes.add(
                assembleRoute(
                    id = "offline_alt_${System.currentTimeMillis()}",
                    origin = origin,
                    originName = originName,
                    destination = destination,
                    edgePath = altEdgePath,
                    options = options,
                    labelEn = "Alternative Corridor",
                    labelAr = "مسار بديل"
                )
            )
        }
        return routes
    }

    private fun edgeKey(a: String, b: String): String = if (a < b) "$a|$b" else "$b|$a"

    private fun findNearestNode(point: GeoPoint): RoadNode {
        return nodes.values.minBy { GeoMath.distanceMeters(point, it.point) }
    }

    /**
     * Picks the nearest arterial junction strictly AHEAD of [origin] toward [destination]
     * (rejecting nodes > 115° behind [driverHeadingDeg] or > 350 m farther from destination)
     * so offline routing NEVER pulls the driver backwards into a reverse/house-cutting V-triangle.
     */
    private fun findForwardStartNode(
        origin: GeoPoint,
        destination: GeoPoint,
        driverHeadingDeg: Float?
    ): RoadNode? {
        val originToDest = GeoMath.distanceMeters(origin, destination)
        val forwardCandidates = nodes.values.filter { node ->
            val dOrigin = GeoMath.distanceMeters(origin, node.point)
            if (dOrigin < 35.0) return@filter true
            val dDest = GeoMath.distanceMeters(node.point, destination)
            if (dDest > originToDest + 350.0) return@filter false
            if (driverHeadingDeg != null && driverHeadingDeg.isFinite()) {
                val bearing = GeoMath.bearingDegrees(origin, node.point)
                val diff = abs(GeoMath.normalizeAngleDiff(bearing, driverHeadingDeg))
                if (diff > 115f) return@filter false
            }
            true
        }
        return forwardCandidates.minByOrNull { GeoMath.distanceMeters(origin, it.point) }
    }

    private fun runDijkstra(
        startId: String,
        endId: String,
        options: RouteOptions,
        penalizedEdges: Set<String>
    ): List<Triple<String, String, RoadEdge>>? {
        data class QueueEntry(val nodeId: String, val cost: Double)
        val dist = HashMap<String, Double>().apply { put(startId, 0.0) }
        val prev = HashMap<String, Pair<String, RoadEdge>>()
        val pq = PriorityQueue<QueueEntry>(compareBy { it.cost })
        pq.add(QueueEntry(startId, 0.0))

        while (pq.isNotEmpty()) {
            val (u, d) = pq.poll() ?: break
            if (u == endId) break
            if (d > (dist[u] ?: Double.MAX_VALUE)) continue

            val neighbors = adjacency[u].orEmpty()
            for ((v, edge) in neighbors) {
                val uNode = nodes[u] ?: continue
                val vNode = nodes[v] ?: continue
                val segDistMeters = GeoMath.distanceMeters(uNode.point, vNode.point) * 1.12 // road curvature factor
                val effectiveSpeedKmh = when (options.transportMode) {
                    TransportMode.DRIVING -> edge.speedLimitKmh
                    TransportMode.WALKING -> 4.8
                    TransportMode.CYCLING -> 16.0
                    TransportMode.TRANSIT -> edge.speedLimitKmh * 0.85
                    TransportMode.BUS -> (edge.speedLimitKmh * 0.55).coerceAtMost(48.0)
                }

                var weight = when (options.preference) {
                    RoutePreference.FASTEST -> segDistMeters / (effectiveSpeedKmh / 3.6)
                    RoutePreference.SHORTEST -> segDistMeters
                    RoutePreference.SIMPLER -> {
                        val base = segDistMeters / (effectiveSpeedKmh / 3.6)
                        if (edge.roadClass == RoadClass.HIGHWAY) base * 0.85 else base * 1.25
                    }
                }
                if (options.avoidHighways && edge.roadClass == RoadClass.HIGHWAY) {
                    weight *= 2.4
                }
                if (options.avoidTolls && edge.isToll) {
                    weight *= 3.0
                }
                if (penalizedEdges.contains(edgeKey(u, v))) {
                    weight *= 1.85
                }

                val nextCost = d + weight
                if (nextCost < (dist[v] ?: Double.MAX_VALUE)) {
                    dist[v] = nextCost
                    prev[v] = u to edge
                    pq.add(QueueEntry(v, nextCost))
                }
            }
        }

        if (!prev.containsKey(endId)) return null
        val path = mutableListOf<Triple<String, String, RoadEdge>>()
        var curr = endId
        while (curr != startId) {
            val p = prev[curr] ?: break
            path.add(Triple(p.first, curr, p.second))
            curr = p.first
        }
        return path.reversed()
    }

    private fun assembleRoute(
        id: String,
        origin: GeoPoint,
        originName: String,
        destination: SaudiPlace,
        edgePath: List<Triple<String, String, RoadEdge>>,
        options: RouteOptions,
        labelEn: String,
        labelAr: String
    ): NavigationRoute {
        val geometry = mutableListOf<GeoPoint>()
        val steps = mutableListOf<RouteStep>()
        var totalDist = 0.0
        var totalDur = 0.0

        val firstNode = nodes[edgePath.first().first]!!
        val speedApproach = speedMetersPerSec(options.transportMode, 50.0)
        val approachDist = GeoMath.distanceMeters(origin, firstNode.point)
        if (approachDist > 40.0) {
            // Strictly orthogonal street-grid approach — NEVER a 9 km diagonal chord cutting across houses!
            val approachPts = buildOrthogonalGridPoints(origin, firstNode.point)
            geometry.addAll(approachPts)
            val approachLen = GeoMath.polylineLengthMeters(approachPts)
            val dur = approachLen / speedApproach
            totalDist += approachLen
            totalDur += dur
            steps.addAll(
                buildStepsForOrthogonalConnector(
                    connector = approachPts,
                    speedMps = speedApproach,
                    rejoinRoadEn = firstNode.nameEn,
                    rejoinRoadAr = firstNode.nameAr
                )
            )
        } else {
            geometry.add(origin)
            if (approachDist > 2.0) geometry.add(firstNode.point)
        }

        var prevBearing: Float? = if (geometry.size >= 2) {
            GeoMath.bearingDegrees(geometry[geometry.size - 2], geometry.last())
        } else null

        for ((idx, triple) in edgePath.withIndex()) {
            val fromNode = nodes[triple.first]!!
            val toNode = nodes[triple.second]!!
            val edge = triple.third
            val orderedWaypoints = if (edge.fromId == triple.first) edge.waypoints else edge.waypoints.reversed()
            val edgeChain = buildList {
                add(fromNode.point)
                addAll(orderedWaypoints)
                add(toNode.point)
            }
            val segDist = GeoMath.polylineLengthMeters(edgeChain) * 1.05
            val segDur = segDist / speedMetersPerSec(options.transportMode, edge.speedLimitKmh)
            totalDist += segDist
            totalDur += segDur

            val nextHeadingPt = edgeChain.getOrNull(1) ?: toNode.point
            val bearing = GeoMath.bearingDegrees(fromNode.point, nextHeadingPt)
            val maneuver = if (idx == 0 && steps.isEmpty()) {
                ManeuverType.DEPART
            } else {
                classifyTurn(prevBearing, bearing, edge.roadClass)
            }
            prevBearing = GeoMath.bearingDegrees(edgeChain[edgeChain.lastIndex - 1], toNode.point)

            val (enPrefix, arPrefix) = maneuverText(maneuver)
            steps.add(
                RouteStep(
                    instructionEn = "$enPrefix onto ${edge.roadNameEn} toward ${toNode.nameEn}",
                    instructionAr = "$arPrefix إلى ${edge.roadNameAr} باتجاه ${toNode.nameAr}",
                    roadNameEn = edge.roadNameEn,
                    roadNameAr = edge.roadNameAr,
                    maneuver = maneuver,
                    distanceMeters = segDist,
                    durationSeconds = segDur,
                    location = fromNode.point,
                    isBridge = edge.roadClass == RoadClass.ELEVATED_BRIDGE,
                    isTunnel = edge.roadClass == RoadClass.TUNNEL
                )
            )
            for (k in 0 until edgeChain.lastIndex) {
                geometry.addAll(interpolatePoints(edgeChain[k], edgeChain[k + 1], 4))
            }
        }

        val lastNode = nodes[edgePath.last().second]!!
        val finalLeg = GeoMath.distanceMeters(lastNode.point, destination.location)
        if (finalLeg > 40.0) {
            val egressPts = buildOrthogonalGridPoints(lastNode.point, destination.location)
            geometry.addAll(egressPts.drop(1))
            val egressLen = GeoMath.polylineLengthMeters(egressPts)
            val dur = egressLen / speedMetersPerSec(options.transportMode, 50.0)
            totalDist += egressLen
            totalDur += dur
            steps.addAll(
                buildStepsForOrthogonalConnector(
                    connector = egressPts,
                    speedMps = speedMetersPerSec(options.transportMode, 50.0),
                    rejoinRoadEn = destination.nameEn,
                    rejoinRoadAr = destination.nameAr
                )
            )
        } else if (finalLeg > 2.0) {
            geometry.add(destination.location)
        }
        steps.add(
            RouteStep(
                instructionEn = "Arrive at ${destination.nameEn}",
                instructionAr = "وصلت إلى ${destination.nameAr}",
                roadNameEn = destination.nameEn,
                roadNameAr = destination.nameAr,
                maneuver = ManeuverType.ARRIVE,
                distanceMeters = finalLeg,
                durationSeconds = 0.0,
                location = destination.location
            )
        )

        return NavigationRoute(
            id = id,
            originName = originName,
            destination = destination,
            geometry = geometry,
            steps = steps,
            totalDistanceMeters = totalDist,
            totalDurationSeconds = totalDur,
            transportMode = options.transportMode,
            preference = options.preference,
            source = RouteSource.OFFLINE_SAUDI_GRAPH,
            hasTolls = edgePath.any { it.third.isToll },
            hasHighways = edgePath.any { it.third.roadClass == RoadClass.HIGHWAY },
            labelEn = labelEn,
            labelAr = labelAr
        )
    }

    /**
     * Returns the regional urban street-grid bearing (in degrees [0, 90)) for major Saudi cities
     * so offline street routing follows the real rotated street grid instead of raw North/East lines.
     */
    fun defaultGridBearingFor(point: GeoPoint): Float {
        return when {
            // North & East Riyadh residential blocks (exact OSM-measured Al-Narjis/Al-Yasmin/Al-Malqa grid: 65.4° mod 90°)
            point.latitude in 24.74..25.05 && point.longitude in 46.55..46.90 -> 65.4f
            // Central & West Riyadh street grid (~19° West of North)
            point.latitude in 24.48..24.74 && point.longitude in 46.45..46.95 -> 71f
            // Jeddah coastal grid (~12° West of North)
            point.latitude in 21.30..21.85 && point.longitude in 39.00..39.35 -> 78f
            // Dammam / Khobar / Dhahran grid (~15° West of North)
            point.latitude in 26.10..26.55 && point.longitude in 49.90..50.30 -> 75f
            else -> 0f
        }
    }

    /**
     * Builds a strictly orthogonal 90° street-grid polyline aligned to [gridBearingDeg]
     * (with zero diagonal "chess bishop" shortcuts or house-cutting corner chamfers!).
     */
    fun buildOrthogonalGridPoints(
        from: GeoPoint,
        to: GeoPoint,
        gridBearingDeg: Float = com.example.engine.OfflineRouteCache.inferLocalStreetBearingDeg(from)
            ?: defaultGridBearingFor(from),
        preferredStartHeadingDeg: Float? = null,
        preferSecondLegFirst: Boolean = false
    ): List<GeoPoint> {
        val directDist = GeoMath.distanceMeters(from, to)
        if (directDist < 8.0) return listOf(from, to)

        val latRad = Math.toRadians((from.latitude + to.latitude) * 0.5)
        val metersPerDegLat = 111_132.92
        val metersPerDegLon = 111_412.84 * kotlin.math.cos(latRad).coerceAtLeast(0.1)

        // Displacement in local East/North meters
        val dxEast = (to.longitude - from.longitude) * metersPerDegLon
        val dyNorth = (to.latitude - from.latitude) * metersPerDegLat

        // Unit axes u (gridBearingDeg) and v (gridBearingDeg + 90°)
        val radU = Math.toRadians(gridBearingDeg.toDouble())
        val ux = kotlin.math.sin(radU)
        val uy = kotlin.math.cos(radU)
        val vx = kotlin.math.cos(radU)
        val vy = -kotlin.math.sin(radU)

        val projU = dxEast * ux + dyNorth * uy
        val projV = dxEast * vx + dyNorth * vy

        if (abs(projU) < 6.0 || abs(projV) < 6.0) {
            return listOf(from) + interpolatePoints(from, to, (directDist / 35.0).toInt().coerceIn(1, 6))
        }

        // Corner A: travel along U first, then V
        val cornerA = GeoPoint(
            from.latitude + (projU * uy) / metersPerDegLat,
            from.longitude + (projU * ux) / metersPerDegLon
        )
        // Corner B: travel along V first, then U
        val cornerB = GeoPoint(
            from.latitude + (projV * vy) / metersPerDegLat,
            from.longitude + (projV * vx) / metersPerDegLon
        )

        val corner = when {
            preferredStartHeadingDeg != null -> {
                val bA = GeoMath.bearingDegrees(from, cornerA)
                val bB = GeoMath.bearingDegrees(from, cornerB)
                val diffA = abs(GeoMath.normalizeAngleDiff(bA, preferredStartHeadingDeg))
                val diffB = abs(GeoMath.normalizeAngleDiff(bB, preferredStartHeadingDeg))
                if (diffA <= diffB) cornerA else cornerB
            }
            preferSecondLegFirst -> cornerB
            else -> cornerA
        }

        val leg1Steps = (GeoMath.distanceMeters(from, corner) / 40.0).toInt().coerceIn(1, 6)
        val leg2Steps = (GeoMath.distanceMeters(corner, to) / 40.0).toInt().coerceIn(1, 6)
        val pts = mutableListOf<GeoPoint>()
        pts.add(from)
        pts.addAll(interpolatePoints(from, corner, leg1Steps))
        pts.addAll(interpolatePoints(corner, to, leg2Steps))
        return pts
    }

    /**
     * Generates clean bilingual left/right turn [RouteStep]s for an orthogonal street-grid connector.
     * NEVER puts raw lat/lon coordinates into roadNameEn/roadNameAr.
     */
    fun buildStepsForOrthogonalConnector(
        connector: List<GeoPoint>,
        speedMps: Double,
        rejoinRoadEn: String? = null,
        rejoinRoadAr: String? = null
    ): List<RouteStep> {
        if (connector.size < 2) return emptyList()
        val firstPt = connector.first()
        val lastPt = connector.last()

        // Detect the sharpest 90° corner vertex (if any)
        var cornerIdx = -1
        var maxTurn = 0f
        for (i in 1 until connector.lastIndex) {
            val b1 = GeoMath.bearingDegrees(connector[i - 1], connector[i])
            val b2 = GeoMath.bearingDegrees(connector[i], connector[i + 1])
            val turnAbs = abs(GeoMath.normalizeAngleDiff(b2, b1))
            if (turnAbs > maxTurn && turnAbs >= 28f) {
                maxTurn = turnAbs
                cornerIdx = i
            }
        }

        val cleanRejoinEn = rejoinRoadEn?.takeIf { it.isNotBlank() && !it.contains("•") } ?: "Local Street"
        val cleanRejoinAr = rejoinRoadAr?.takeIf { it.isNotBlank() && !it.contains("•") } ?: "الشارع المحلي"

        if (cornerIdx == -1) {
            val dist = GeoMath.polylineLengthMeters(connector)
            return listOf(
                RouteStep(
                    instructionEn = "Continue straight to $cleanRejoinEn",
                    instructionAr = "استمر للأمام نحو $cleanRejoinAr",
                    roadNameEn = "Local Street",
                    roadNameAr = "الشارع المحلي",
                    maneuver = ManeuverType.DEPART,
                    distanceMeters = dist,
                    durationSeconds = (dist / speedMps).coerceAtLeast(5.0),
                    location = firstPt
                )
            )
        }

        val cornerPt = connector[cornerIdx]
        val leg1Dist = GeoMath.distanceMeters(firstPt, cornerPt)
        val leg2Dist = GeoMath.distanceMeters(cornerPt, lastPt)
        val b1 = GeoMath.bearingDegrees(firstPt, cornerPt)
        val b2 = GeoMath.bearingDegrees(cornerPt, lastPt)
        val turn = classifyTurn(b1, b2, RoadClass.ARTERIAL)
        val (enTurn, arTurn) = maneuverText(turn)

        return listOf(
            RouteStep(
                instructionEn = "Continue along the local street",
                instructionAr = "استمر على الشارع المحلي",
                roadNameEn = "Local Street",
                roadNameAr = "الشارع المحلي",
                maneuver = ManeuverType.DEPART,
                distanceMeters = leg1Dist,
                durationSeconds = (leg1Dist / speedMps).coerceAtLeast(5.0),
                location = firstPt
            ),
            RouteStep(
                instructionEn = "$enTurn onto $cleanRejoinEn",
                instructionAr = "$arTurn إلى $cleanRejoinAr",
                roadNameEn = cleanRejoinEn,
                roadNameAr = cleanRejoinAr,
                maneuver = turn,
                distanceMeters = leg2Dist,
                durationSeconds = (leg2Dist / speedMps).coerceAtLeast(5.0),
                location = cornerPt
            )
        )
    }

    private fun buildLocalUrbanRoute(
        origin: GeoPoint,
        originName: String,
        destination: SaudiPlace,
        options: RouteOptions,
        variant: Int
    ): NavigationRoute {
        // Strictly orthogonal street-grid corridor aligned to the real local road orientation
        // (zero diagonal "bishop" shortcuts, zero corner-cutting chamfers over houses!).
        val gridBearing = com.example.engine.OfflineRouteCache.inferLocalStreetBearingDeg(origin)
            ?: com.example.engine.OfflineRouteCache.inferLocalStreetBearingDeg(destination.location)
            ?: defaultGridBearingFor(origin)

        val pts = buildOrthogonalGridPoints(
            from = origin,
            to = destination.location,
            gridBearingDeg = gridBearing,
            preferSecondLegFirst = variant != 0
        )

        val totalDist = GeoMath.polylineLengthMeters(pts).coerceAtLeast(60.0)
        val speedMps = speedMetersPerSec(options.transportMode, if (variant == 0) 48.0 else 40.0)
        val totalDur = totalDist / speedMps

        val connectorSteps = buildStepsForOrthogonalConnector(
            connector = pts,
            speedMps = speedMps,
            rejoinRoadEn = if (variant == 0) "Local Street" else "Neighborhood Collector Road",
            rejoinRoadAr = if (variant == 0) "الشارع المحلي" else "طريق الحي الفرعي"
        )
        val destEn = SaudiLanguagePurifier.toPureEnglish(destination.nameEn)
        val destAr = SaudiLanguagePurifier.toPureArabic(destination.nameAr)
        val steps = connectorSteps + RouteStep(
            instructionEn = "Arrive at $destEn",
            instructionAr = "وصلت إلى $destAr",
            roadNameEn = destEn,
            roadNameAr = destAr,
            maneuver = ManeuverType.ARRIVE,
            distanceMeters = 0.0,
            durationSeconds = 0.0,
            location = destination.location
        )

        return NavigationRoute(
            id = "offline_urban_${variant}_${System.currentTimeMillis()}",
            originName = originName,
            destination = destination,
            geometry = pts,
            steps = steps,
            totalDistanceMeters = totalDist,
            totalDurationSeconds = totalDur,
            transportMode = options.transportMode,
            preference = options.preference,
            source = RouteSource.OFFLINE_SAUDI_GRAPH,
            hasHighways = false,
            labelEn = if (variant == 0) "Primary Street Route" else "Alternative Street Route",
            labelAr = if (variant == 0) "المسار الحضري الرئيسي" else "مسار شوارع بديل",
            trafficSpans = classifyTrafficSpans(pts, steps, emptyList())
        )
    }

    private data class SaudiTrafficHotspot(
        val center: GeoPoint,
        val radiusMeters: Double,
        val peakCondition: RouteLaneCondition,
        val activeCondition: RouteLaneCondition
    )

    private val NUMBERED_STREET_EN = Regex("""\b(street|st\.?)\s+\d+\b""", RegexOption.IGNORE_CASE)
    private val NUMBERED_ROUTE_EN = Regex("""\b(route|road|rd\.?)\s+\d+\b""", RegexOption.IGNORE_CASE)
    private val NUMBERED_ROUTE_AR = Regex("""طريق\s+\d+""")

    /**
     * Major known Saudi arterial bottlenecks & interchanges (Riyadh, Jeddah, Dammam/Khobar,
     * Makkah, Madinah) so driving routes show realistic full-route Blue/Yellow/Red traffic
     * immediately on navigation start and when zoomed out — even offline or on static OSM routers.
     */
    private val knownTrafficHotspots: List<SaudiTrafficHotspot> = listOf(
        // Riyadh core arterials & ring interchanges
        SaudiTrafficHotspot(GeoPoint(24.7118, 46.6744), 900.0, RouteLaneCondition.HEAVY_RED, RouteLaneCondition.MILD_YELLOW), // King Fahd / Olaya / Kingdom Centre
        SaudiTrafficHotspot(GeoPoint(24.7652, 46.6415), 850.0, RouteLaneCondition.HEAVY_RED, RouteLaneCondition.MILD_YELLOW), // King Fahd / KAFD / Northern Ring
        SaudiTrafficHotspot(GeoPoint(24.7250, 46.7620), 950.0, RouteLaneCondition.HEAVY_RED, RouteLaneCondition.MILD_YELLOW), // Khurais Rd / Eastern Ring Exit 13
        SaudiTrafficHotspot(GeoPoint(24.6915, 46.7225), 850.0, RouteLaneCondition.HEAVY_RED, RouteLaneCondition.MILD_YELLOW), // Khurais Gulf Bridge / Olaya-Makkah Rd
        SaudiTrafficHotspot(GeoPoint(24.7745, 46.6800), 800.0, RouteLaneCondition.HEAVY_RED, RouteLaneCondition.MILD_YELLOW), // Northern Ring Exit 5-6 (King Abdulaziz / Abu Bakr)
        SaudiTrafficHotspot(GeoPoint(24.7820, 46.6875), 750.0, RouteLaneCondition.MILD_YELLOW, RouteLaneCondition.MILD_YELLOW), // Northern Ring Exit 7 (Othman Ibn Affan)
        SaudiTrafficHotspot(GeoPoint(24.7695, 46.7275), 850.0, RouteLaneCondition.HEAVY_RED, RouteLaneCondition.MILD_YELLOW), // Eastern Ring Exit 9
        SaudiTrafficHotspot(GeoPoint(24.6340, 46.7162), 900.0, RouteLaneCondition.HEAVY_RED, RouteLaneCondition.MILD_YELLOW), // Al Batha Downtown
        SaudiTrafficHotspot(GeoPoint(24.6978, 46.6854), 700.0, RouteLaneCondition.HEAVY_RED, RouteLaneCondition.MILD_YELLOW), // Tahlia / Olaya commercial hub
        SaudiTrafficHotspot(GeoPoint(24.7365, 46.6695), 700.0, RouteLaneCondition.MILD_YELLOW, RouteLaneCondition.MILD_YELLOW), // King Abdullah Rd / Olaya
        SaudiTrafficHotspot(GeoPoint(24.7560, 46.6525), 700.0, RouteLaneCondition.MILD_YELLOW, RouteLaneCondition.MILD_YELLOW), // Imam Saud / King Fahd
        SaudiTrafficHotspot(GeoPoint(24.7735, 46.7010), 650.0, RouteLaneCondition.MILD_YELLOW, RouteLaneCondition.MILD_YELLOW), // Imam Saud / Uthman
        SaudiTrafficHotspot(GeoPoint(24.8125, 46.6600), 650.0, RouteLaneCondition.MILD_YELLOW, RouteLaneCondition.MILD_YELLOW), // Al Thumamah / Al Yasmin
        SaudiTrafficHotspot(GeoPoint(24.8255, 46.6675), 650.0, RouteLaneCondition.MILD_YELLOW, RouteLaneCondition.MILD_YELLOW), // Anas Ibn Malik / Al Narjis
        SaudiTrafficHotspot(GeoPoint(24.8350, 46.6635), 650.0, RouteLaneCondition.MILD_YELLOW, RouteLaneCondition.MILD_YELLOW), // King Salman Rd / Al Narjis
        SaudiTrafficHotspot(GeoPoint(24.5900, 46.7100), 800.0, RouteLaneCondition.MILD_YELLOW, RouteLaneCondition.MILD_YELLOW), // Southern Ring Rd
        SaudiTrafficHotspot(GeoPoint(24.6750, 46.5780), 750.0, RouteLaneCondition.MILD_YELLOW, RouteLaneCondition.MILD_YELLOW), // Western Ring Rd
        // Jeddah core arterials & Haramain Expressway interchanges
        SaudiTrafficHotspot(GeoPoint(21.5433, 39.1728), 950.0, RouteLaneCondition.HEAVY_RED, RouteLaneCondition.MILD_YELLOW), // Madinah Rd / Palestine-Tahlia
        SaudiTrafficHotspot(GeoPoint(21.5820, 39.1560), 850.0, RouteLaneCondition.MILD_YELLOW, RouteLaneCondition.MILD_YELLOW), // Madinah Rd / Hira
        SaudiTrafficHotspot(GeoPoint(21.5570, 39.2090), 900.0, RouteLaneCondition.HEAVY_RED, RouteLaneCondition.MILD_YELLOW), // Al-Haramain Expwy / Bani Malik
        SaudiTrafficHotspot(GeoPoint(21.5169, 39.1925), 800.0, RouteLaneCondition.MILD_YELLOW, RouteLaneCondition.MILD_YELLOW), // King Abdulaziz / Al-Balad
        // Dammam / Khobar / Dhahran
        SaudiTrafficHotspot(GeoPoint(26.4207, 50.0888), 900.0, RouteLaneCondition.HEAVY_RED, RouteLaneCondition.MILD_YELLOW), // Dammam King Fahd Rd
        SaudiTrafficHotspot(GeoPoint(26.2794, 50.2083), 850.0, RouteLaneCondition.MILD_YELLOW, RouteLaneCondition.MILD_YELLOW), // Al-Khobar King Fahd / Corniche
        SaudiTrafficHotspot(GeoPoint(26.3070, 50.1450), 800.0, RouteLaneCondition.MILD_YELLOW, RouteLaneCondition.MILD_YELLOW), // Dhahran–Khobar Interchange
        // Makkah & Madinah Haram approaches
        SaudiTrafficHotspot(GeoPoint(21.4225, 39.8262), 1100.0, RouteLaneCondition.HEAVY_RED, RouteLaneCondition.MILD_YELLOW), // Makkah Haram Ring
        SaudiTrafficHotspot(GeoPoint(24.4672, 39.6111), 950.0, RouteLaneCondition.HEAVY_RED, RouteLaneCondition.MILD_YELLOW)   // Madinah Haram Ring
    )

    internal fun isLocalResidentialRoad(
        roadNameEn: String,
        roadNameAr: String,
        stepDistanceMeters: Double
    ): Boolean {
        val combined = "$roadNameEn $roadNameAr".lowercase()
        if (combined.contains("alley") || combined.contains("lane") ||
            combined.contains("زقاق") || combined.contains("ممر") ||
            combined.contains("شارع رقم") ||
            combined.contains("الشارع المحلي") || combined.contains("local street") ||
            combined.contains("service") || combined.contains("ramp") ||
            combined.contains("exit") || combined.contains("link")
        ) return true
        if (NUMBERED_STREET_EN.containsMatchIn(roadNameEn)) return true
        if (NUMBERED_ROUTE_AR.containsMatchIn(roadNameAr) && stepDistanceMeters < 900.0) return true
        if (NUMBERED_ROUTE_EN.containsMatchIn(roadNameEn) && stepDistanceMeters < 900.0) return true
        return false
    }

    internal fun isMajorNamedArterial(roadNameEn: String, roadNameAr: String, stepDistanceMeters: Double): Boolean {
        val nameLower = "$roadNameEn $roadNameAr".lowercase()
        return stepDistanceMeters >= 450.0 ||
            nameLower.contains("king ") || nameLower.contains("الملك") ||
            nameLower.contains("ring") || nameLower.contains("الدائري") ||
            nameLower.contains("highway") || nameLower.contains("expressway") || nameLower.contains("motorway") ||
            nameLower.contains("khurais") || nameLower.contains("خريص") ||
            nameLower.contains("makkah") || nameLower.contains("مكة") ||
            nameLower.contains("madinah") || nameLower.contains("المدينة") ||
            nameLower.contains("corniche") || nameLower.contains("الكورنيش") ||
            nameLower.contains("olaya") || nameLower.contains("العليا") ||
            nameLower.contains("tahlia") || nameLower.contains("التحلية") ||
            nameLower.contains("thumamah") || nameLower.contains("الثمامة") ||
            nameLower.contains("anas ") || nameLower.contains("أنس") ||
            nameLower.contains("othman") || nameLower.contains("uthman") || nameLower.contains("عثمان") ||
            nameLower.contains("abu bakr") || nameLower.contains("أبو بكر") ||
            nameLower.contains("imam ") || nameLower.contains("الإمام") ||
            nameLower.contains("prince ") || nameLower.contains("الأمير") ||
            nameLower.contains("haramain") || nameLower.contains("الحرمين") ||
            nameLower.contains("salman") || nameLower.contains("سلمان") ||
            nameLower.contains("airport") || nameLower.contains("المطار") ||
            nameLower.contains("boulevard") || nameLower.contains("طريق ")
    }

    /**
     * Classifies the ENTIRE route geometry (from origin to destination) into:
     * - [RouteLaneCondition.CLEAR_BLUE]: Clear road / free-flowing traffic
     * - [RouteLaneCondition.MILD_YELLOW]: Mild traffic / short slowdown that clears soon
     * - [RouteLaneCondition.HEAVY_RED]: Heavy traffic / real jam, bottleneck, or on-route crash/closure
     *
     * Combines OSRM per-segment speed annotations, full-span step speeds, major Saudi congestion
     * corridors & signalized junction approaches, and live community / OSM roadwork & crash reports.
     */
    fun classifyTrafficSpans(
        geometry: List<GeoPoint>,
        steps: List<RouteStep>,
        activeReports: List<CommunityReport>,
        segmentSpeedsMps: DoubleArray? = null,
        hourOfDay: Int = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    ): List<RouteTrafficSpan> {
        if (geometry.size < 2) return emptyList()
        val segCount = geometry.size - 1
        val now = System.currentTimeMillis()
        val liveReports = activeReports.filter { !it.isExpired(now) && it.type != HazardType.SPEED_CAMERA }

        val segmentConditions = Array(segCount) { RouteLaneCondition.CLEAR_BLUE }
        val segmentLengths = DoubleArray(segCount) { i ->
            GeoMath.distanceMeters(geometry[i], geometry[i + 1])
        }
        val segmentIsResidential = BooleanArray(segCount)
        val segmentIsMajorArterial = BooleanArray(segCount)

        val isPeakHour = hourOfDay in 7..9 || hourOfDay in 12..14 || hourOfDay in 16..22
        val isActiveHour = isPeakHour || hourOfDay == 6 || hourOfDay in 10..11 || hourOfDay == 15 || hourOfDay == 23 || hourOfDay in 0..1
        val timeFactor = when {
            isPeakHour -> 1.28
            isActiveHour -> 1.15
            else -> 1.00
        }

        // Map steps monotonically onto the full geometry so long arterial stretches are NEVER truncated!
        val stepStartIndices = IntArray(steps.size)
        var searchCursor = 0
        for (sIdx in steps.indices) {
            val loc = steps[sIdx].location
            var bestIdx = searchCursor.coerceIn(0, geometry.lastIndex)
            var bestDist = Double.MAX_VALUE
            val windowEnd = geometry.lastIndex
            for (g in searchCursor..windowEnd) {
                val d = GeoMath.distanceMeters(geometry[g], loc)
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = g
                }
                if (d < 12.0 && g > searchCursor) break
            }
            stepStartIndices[sIdx] = bestIdx
            searchCursor = bestIdx
        }

        val nonTerminalSteps = steps.filter { it.maneuver != ManeuverType.ARRIVE && it.maneuver != ManeuverType.DEPART }
        val allStepsAreResidential = nonTerminalSteps.isNotEmpty() &&
            nonTerminalSteps.all { isLocalResidentialRoad(it.roadNameEn, it.roadNameAr, it.distanceMeters) }

        for (sIdx in steps.indices) {
            val step = steps[sIdx]
            if (step.maneuver == ManeuverType.ARRIVE) continue
            val from = stepStartIndices[sIdx].coerceIn(0, segCount - 1)
            val to = if (sIdx + 1 < steps.size) {
                (stepStartIndices[sIdx + 1] - 1).coerceIn(from, segCount - 1)
            } else {
                segCount - 1
            }
            val isRes = isLocalResidentialRoad(step.roadNameEn, step.roadNameAr, step.distanceMeters)
            if (isRes) {
                for (i in from..to) segmentIsResidential[i] = true
            } else if (isMajorNamedArterial(step.roadNameEn, step.roadNameAr, step.distanceMeters)) {
                for (i in from..to) segmentIsMajorArterial[i] = true
            }
        }

        fun promoteRange(startSeg: Int, endSeg: Int, cond: RouteLaneCondition, allowResidential: Boolean = false) {
            val s = startSeg.coerceIn(0, segCount - 1)
            val e = endSeg.coerceIn(s, segCount - 1)
            for (i in s..e) {
                if (!allowResidential && segmentIsResidential[i]) continue
                if (cond.ordinal > segmentConditions[i].ordinal) {
                    segmentConditions[i] = cond
                }
            }
        }

        fun promoteMetersAround(
            anchorSeg: Int,
            upstreamMeters: Double,
            downstreamMeters: Double,
            cond: RouteLaneCondition,
            allowResidential: Boolean = false
        ) {
            val safeAnchor = anchorSeg.coerceIn(0, segCount - 1)
            var s = safeAnchor
            var back = 0.0
            while (s > 0 && back < upstreamMeters) {
                s--
                back += segmentLengths[s]
            }
            var e = safeAnchor
            var fwd = segmentLengths[safeAnchor]
            while (e < segCount - 1 && fwd < downstreamMeters) {
                e++
                fwd += segmentLengths[e]
            }
            promoteRange(s, e, cond, allowResidential)
        }

        // 1. OSRM per-segment speed annotations across verified MAJOR arterials only (never false yellow on tight streets!)
        if (segmentSpeedsMps != null && segmentSpeedsMps.isNotEmpty() && !allStepsAreResidential) {
            val rawSegCond = Array(segCount) { RouteLaneCondition.CLEAR_BLUE }
            val limit = minOf(segCount, segmentSpeedsMps.size)
            for (i in 0 until limit) {
                if (segmentIsResidential[i] || !segmentIsMajorArterial[i]) continue
                val mps = segmentSpeedsMps[i]
                if (!mps.isFinite() || mps <= 0.1) continue
                val rawKmh = mps * 3.6
                val effKmh = rawKmh / timeFactor
                rawSegCond[i] = when {
                    rawKmh < 16.0 || effKmh < 15.0 -> RouteLaneCondition.HEAVY_RED
                    effKmh <= 27.5 -> RouteLaneCondition.MILD_YELLOW
                    else -> RouteLaneCondition.CLEAR_BLUE
                }
            }
            // Only keep genuine contiguous slowdown stretches (>= 140m) so isolated junctions don't speckle
            var runStart = 0
            while (runStart < segCount) {
                val c = rawSegCond[runStart]
                var runEnd = runStart
                var runMeters = 0.0
                while (runEnd < segCount && rawSegCond[runEnd] == c) {
                    runMeters += segmentLengths[runEnd]
                    runEnd++
                }
                if (c != RouteLaneCondition.CLEAR_BLUE && runMeters >= 140.0) {
                    promoteRange(runStart, runEnd - 1, c)
                }
                runStart = runEnd
            }
        }

        // 2. Full-route step speed & arterial bottleneck/interchange analysis (major arterials only!)
        if (steps.isNotEmpty() && !allStepsAreResidential) {
            for (sIdx in steps.indices) {
                val step = steps[sIdx]
                if (step.maneuver == ManeuverType.ARRIVE) continue
                if (step.maneuver == ManeuverType.DEPART && step.distanceMeters < 450.0) continue
                if (isLocalResidentialRoad(step.roadNameEn, step.roadNameAr, step.distanceMeters)) continue

                val from = stepStartIndices[sIdx].coerceIn(0, segCount - 1)
                val to = if (sIdx + 1 < steps.size) {
                    (stepStartIndices[sIdx + 1] - 1).coerceIn(from, segCount - 1)
                } else {
                    segCount - 1
                }
                val isMajor = isMajorNamedArterial(step.roadNameEn, step.roadNameAr, step.distanceMeters)

                if (isMajor && step.distanceMeters >= 450.0 && step.durationSeconds > 10.0) {
                    val speedKmh = (step.distanceMeters / step.durationSeconds) * 3.6
                    val cond = when {
                        speedKmh < 16.0 -> RouteLaneCondition.HEAVY_RED
                        speedKmh < 28.0 -> RouteLaneCondition.MILD_YELLOW
                        else -> RouteLaneCondition.CLEAR_BLUE
                    }
                    if (cond != RouteLaneCondition.CLEAR_BLUE) {
                        promoteRange(from, to, cond)
                    }
                }

                // Signalized major arterial turn / roundabout / highway exit / merge approach queues (Mild Yellow)
                if (isActiveHour && sIdx > 0 && isMajor) {
                    val isBottleneckManeuver = step.maneuver == ManeuverType.ROUNDABOUT ||
                        step.maneuver == ManeuverType.EXIT_HIGHWAY ||
                        step.maneuver == ManeuverType.MERGE ||
                        step.maneuver == ManeuverType.UTURN ||
                        step.maneuver == ManeuverType.TURN_LEFT ||
                        step.maneuver == ManeuverType.TURN_RIGHT ||
                        step.maneuver == ManeuverType.SHARP_LEFT ||
                        step.maneuver == ManeuverType.SHARP_RIGHT
                    if (isBottleneckManeuver) {
                        val queueMeters = if (isPeakHour) 340.0 else 220.0
                        promoteMetersAround(
                            anchorSeg = from,
                            upstreamMeters = queueMeters,
                            downstreamMeters = 70.0,
                            cond = RouteLaneCondition.MILD_YELLOW
                        )
                    }
                }
            }

            // 3. Known Saudi arterial congestion corridors & interchanges (NEVER bleed onto tight side streets!)
            if (isActiveHour) {
                for (i in 0 until segCount) {
                    if (segmentIsResidential[i] || !segmentIsMajorArterial[i]) continue
                    val midLat = (geometry[i].latitude + geometry[i + 1].latitude) * 0.5
                    val midLon = (geometry[i].longitude + geometry[i + 1].longitude) * 0.5
                    val midPt = GeoPoint(midLat, midLon)
                    for (spot in knownTrafficHotspots) {
                        // Fast bounding pre-filter (~0.012 deg ~ 1.3 km) before exact Haversine
                        if (abs(midLat - spot.center.latitude) > 0.013 ||
                            abs(midLon - spot.center.longitude) > 0.013
                        ) continue
                        val d = GeoMath.distanceMeters(midPt, spot.center)
                        if (d <= spot.radiusMeters) {
                            val spotCond = if (isPeakHour) spot.peakCondition else spot.activeCondition
                            // Inner core of heavy hotspot is Red, outer approach band is Mild Yellow
                            val applied = if (spotCond == RouteLaneCondition.HEAVY_RED && d > spot.radiusMeters * 0.62) {
                                RouteLaneCondition.MILD_YELLOW
                            } else {
                                spotCond
                            }
                            if (applied.ordinal > segmentConditions[i].ordinal) {
                                segmentConditions[i] = applied
                            }
                        }
                    }
                }
            }
        }

        // 4. Verified active Crash / Slowdown / Lane Closure reports strictly ON this route
        //    (CONSTRUCTION never paints yellow; LANE_CLOSURE tightened to 22m on carriageway only)
        for (report in liveReports) {
            if (report.type == HazardType.SPEED_CAMERA) continue
            val reportPt = GeoPoint(report.latitude, report.longitude)
            val snap = GeoMath.snapToPolyline(reportPt, geometry) ?: continue
            val maxReportLateral = if (report.type == HazardType.LANE_CLOSURE || report.type == HazardType.CONSTRUCTION) {
                22.0
            } else {
                85.0
            }
            if (snap.distanceMeters > maxReportLateral) continue
            val anchor = snap.segmentIndex.coerceIn(0, segCount - 1)
            when (report.type) {
                HazardType.CRASH, HazardType.LANE_CLOSURE -> {
                    // Upstream mild yellow queue feeding into vivid heavy red jam at the incident
                    promoteMetersAround(
                        anchorSeg = anchor,
                        upstreamMeters = 620.0,
                        downstreamMeters = 180.0,
                        cond = RouteLaneCondition.MILD_YELLOW,
                        allowResidential = true
                    )
                    promoteMetersAround(
                        anchorSeg = anchor,
                        upstreamMeters = 320.0,
                        downstreamMeters = 140.0,
                        cond = RouteLaneCondition.HEAVY_RED,
                        allowResidential = true
                    )
                }
                HazardType.SLOWDOWN -> {
                    promoteMetersAround(
                        anchorSeg = anchor,
                        upstreamMeters = 340.0,
                        downstreamMeters = 200.0,
                        cond = RouteLaneCondition.MILD_YELLOW,
                        allowResidential = true
                    )
                }
                HazardType.CONSTRUCTION -> Unit
                HazardType.SPEED_CAMERA -> Unit
            }
        }

        return mergeConditionArray(segmentConditions, geometry.size)
    }

    /**
     * Merges two span lists for the same geometry, preserving the highest traffic severity per segment
     * so async corridor Overpass refreshes never erase live GPS probe observations.
     */
    fun mergeTrafficSpans(
        geometrySize: Int,
        base: List<RouteTrafficSpan>,
        overlay: List<RouteTrafficSpan>
    ): List<RouteTrafficSpan> {
        if (geometrySize < 2) return emptyList()
        val lastSeg = geometrySize - 2
        val merged = Array(geometrySize - 1) { RouteLaneCondition.CLEAR_BLUE }
        for (span in base) {
            val s = span.startIndex.coerceIn(0, lastSeg)
            val e = (span.endIndex - 1).coerceIn(s, lastSeg)
            for (i in s..e) {
                if (span.condition.ordinal > merged[i].ordinal) merged[i] = span.condition
            }
        }
        for (span in overlay) {
            val s = span.startIndex.coerceIn(0, lastSeg)
            val e = (span.endIndex - 1).coerceIn(s, lastSeg)
            for (i in s..e) {
                if (span.condition.ordinal > merged[i].ordinal) merged[i] = span.condition
            }
        }
        return mergeConditionArray(merged, geometrySize)
    }

    /**
     * Real-GPS Dynamic Traffic Probe (100% genuine GPS speed, works offline!):
     * - Immediately flips a pre-predicted YELLOW or RED road back to CLEAR_BLUE (1,200 m ahead)
     *   when the driver drives smoothly (`>= 27 km/h` urban / `>= 35 km/h` major highway).
     * - Promotes/downgrades to MILD_YELLOW when real cars slow to `10..24 km/h` for >= 6 ticks
     *   away from turns/intersections (never false-yellows tight streets or red-light stops).
     * - Marks HEAVY_RED only on sustained crawls (`< 10 km/h` for >= 12 ticks away from turns).
     */
    fun applyLiveGpsTrafficProbe(
        geometry: List<GeoPoint>,
        currentSpans: List<RouteTrafficSpan>,
        currentStep: RouteStep?,
        snappedSegmentIndex: Int,
        realGpsSpeedKmh: Float,
        consecutiveSlowTicks: Int,
        distanceToNextStepMeters: Double = Double.MAX_VALUE
    ): List<RouteTrafficSpan> {
        if (geometry.size < 2 || currentStep == null) return currentSpans
        if (currentStep.maneuver == ManeuverType.ARRIVE) return currentSpans
        val lastSeg = geometry.lastIndex - 1
        if (lastSeg <= 1 || snappedSegmentIndex >= lastSeg - 1) return currentSpans

        if (isLocalResidentialRoad(currentStep.roadNameEn, currentStep.roadNameAr, currentStep.distanceMeters)) {
            return currentSpans
        }
        val isMajor = isMajorNamedArterial(currentStep.roadNameEn, currentStep.roadNameAr, currentStep.distanceMeters)
        val clearSpeedKmh = if (isMajor) 35f else 27f

        // Strict anti-false-traffic guard: stopping at a red light or tight corner NEVER paints yellow/red,
        // while smooth driving immediately clears overestimated yellow/red back to crisp BLUE!
        val targetCondition: RouteLaneCondition = when {
            realGpsSpeedKmh >= clearSpeedKmh -> RouteLaneCondition.CLEAR_BLUE
            !isMajor && currentStep.distanceMeters < 800.0 -> return currentSpans
            consecutiveSlowTicks >= 12 && realGpsSpeedKmh < 10f && distanceToNextStepMeters > 95.0 -> RouteLaneCondition.HEAVY_RED
            consecutiveSlowTicks >= 6 && realGpsSpeedKmh in 10f..24f && distanceToNextStepMeters > 80.0 -> RouteLaneCondition.MILD_YELLOW
            else -> return currentSpans
        }

        val segmentConditions = Array(geometry.size - 1) { RouteLaneCondition.CLEAR_BLUE }
        for (span in currentSpans) {
            val s = span.startIndex.coerceIn(0, lastSeg)
            val e = (span.endIndex - 1).coerceIn(s, lastSeg)
            for (i in s..e) segmentConditions[i] = span.condition
        }

        val from = if (targetCondition == RouteLaneCondition.CLEAR_BLUE) {
            (snappedSegmentIndex - 2).coerceIn(0, lastSeg)
        } else {
            snappedSegmentIndex.coerceIn(0, lastSeg)
        }
        val maxSegSpan = if (targetCondition == RouteLaneCondition.CLEAR_BLUE) 32 else 20
        val maxDistMeters = if (targetCondition == RouteLaneCondition.CLEAR_BLUE) 1_200.0 else 650.0
        var to = from
        var distAccum = 0.0
        while (to < lastSeg && (to - from) < maxSegSpan && distAccum < maxDistMeters) {
            distAccum += GeoMath.distanceMeters(geometry[to], geometry[to + 1])
            to++
        }

        var changed = false
        for (i in from..to) {
            if (segmentConditions[i] != targetCondition) {
                segmentConditions[i] = targetCondition
                changed = true
            }
        }
        return if (changed) mergeConditionArray(segmentConditions, geometry.size) else currentSpans
    }

    private fun mergeConditionArray(
        segmentConditions: Array<RouteLaneCondition>,
        geometrySize: Int
    ): List<RouteTrafficSpan> {
        val merged = mutableListOf<RouteTrafficSpan>()
        var spanStart = 0
        var currentCond = segmentConditions[0]
        for (i in 1 until segmentConditions.size) {
            if (segmentConditions[i] != currentCond) {
                merged.add(RouteTrafficSpan(spanStart, i, currentCond))
                spanStart = i
                currentCond = segmentConditions[i]
            }
        }
        merged.add(RouteTrafficSpan(spanStart, geometrySize - 1, currentCond))
        return merged
    }

    private fun interpolatePoints(a: GeoPoint, b: GeoPoint, count: Int): List<GeoPoint> {
        val list = ArrayList<GeoPoint>(count)
        for (i in 1..count) {
            val t = i.toDouble() / count.toDouble()
            list.add(
                GeoPoint(
                    a.latitude + (b.latitude - a.latitude) * t,
                    a.longitude + (b.longitude - a.longitude) * t
                )
            )
        }
        return list
    }

    private fun speedMetersPerSec(mode: TransportMode, roadSpeedKmh: Double): Double {
        val kmh = when (mode) {
            TransportMode.DRIVING -> roadSpeedKmh * 0.88
            TransportMode.WALKING -> 4.7
            TransportMode.CYCLING -> 15.8
            TransportMode.TRANSIT -> 56.0
            TransportMode.BUS -> (roadSpeedKmh * 0.45).coerceIn(22.0, 68.0)
        }
        return (kmh / 3.6).coerceAtLeast(1.0)
    }

    private fun classifyTurn(prevBearing: Float?, nextBearing: Float, roadClass: RoadClass): ManeuverType {
        if (prevBearing == null) return ManeuverType.STRAIGHT
        val diff = GeoMath.normalizeAngleDiff(nextBearing, prevBearing)
        val absDiff = abs(diff)
        return when {
            absDiff < 18f -> if (roadClass == RoadClass.HIGHWAY) ManeuverType.MERGE else ManeuverType.STRAIGHT
            absDiff < 55f -> if (diff > 0) ManeuverType.SLIGHT_RIGHT else ManeuverType.SLIGHT_LEFT
            absDiff < 148f -> if (diff > 0) ManeuverType.TURN_RIGHT else ManeuverType.TURN_LEFT
            absDiff < 168f -> if (diff > 0) ManeuverType.SHARP_RIGHT else ManeuverType.SHARP_LEFT
            else -> ManeuverType.UTURN
        }
    }

    private fun maneuverText(maneuver: ManeuverType): Pair<String, String> = when (maneuver) {
        ManeuverType.DEPART -> "Head" to "انطلق"
        ManeuverType.STRAIGHT -> "Continue straight" to "استمر للأمام"
        ManeuverType.TURN_LEFT -> "Turn left" to "انعطف يساراً"
        ManeuverType.TURN_RIGHT -> "Turn right" to "انعطف يميناً"
        ManeuverType.SLIGHT_LEFT -> "Keep left" to "الزم اليسار"
        ManeuverType.SLIGHT_RIGHT -> "Keep right" to "الزم اليمين"
        ManeuverType.SHARP_LEFT -> "Make a sharp left" to "انعطف بحدة لليسار"
        ManeuverType.SHARP_RIGHT -> "Make a sharp right" to "انعطف بحدة لليمين"
        ManeuverType.UTURN -> "Make a U-turn" to "استدر للخلف"
        ManeuverType.ROUNDABOUT -> "Enter roundabout" to "ادخل الدوار"
        ManeuverType.MERGE -> "Merge" to "اندمج"
        ManeuverType.EXIT_HIGHWAY -> "Take exit" to "اسلك المخرج"
        ManeuverType.ARRIVE -> "Arrive" to "وصلت"
    }
}
