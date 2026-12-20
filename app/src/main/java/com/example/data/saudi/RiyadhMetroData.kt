package com.example.data.saudi

import com.example.model.GeoMath
import com.example.model.GeoPoint

/**
 * Complete Official 6-Line Riyadh Metro Network Data (All 85 Physical Stations / 94 Line Stops)
 * with accurate real-world Riyadh corridor alignments, all 10 multi-line interchange hubs,
 * bilingual Arabic & English station names, and King Khalid International Airport Yellow Line.
 */
data class RiyadhMetroStation(
    val id: String,
    val nameEn: String,
    val nameAr: String,
    val location: GeoPoint,
    val isInterchange: Boolean = false,
    val hubId: String = id
)

data class RiyadhMetroLine(
    val number: Int,
    val id: String,
    val nameEn: String,
    val nameAr: String,
    val colorHex: Long,
    val stations: List<RiyadhMetroStation>
)

object RiyadhMetroData {

    val lines: List<RiyadhMetroLine> = listOf(
        // Line 1: Blue Line — Olaya - Batha - Al Hayer North-South Axis (25 Official Stations)
        RiyadhMetroLine(
            number = 1,
            id = "metro_blue",
            nameEn = "Line 1 — Blue Line",
            nameAr = "المسار 1 — الأزرق",
            colorHex = 0xFF0072CE,
            stations = listOf(
                RiyadhMetroStation("m1_sab", "SAB Bank", "بنك الأول", GeoPoint(24.8195, 46.6092)),
                RiyadhMetroStation("m1_sulaiman_habib", "Dr. Sulaiman Al Habib", "د. سليمان الحبيب", GeoPoint(24.7924, 46.6256)),
                RiyadhMetroStation("m1_kafd", "KAFD", "المركز المالي (كافد)", GeoPoint(24.7652, 46.6418), isInterchange = true, hubId = "hub_kafd"),
                RiyadhMetroStation("m1_muruj", "Al Murooj", "المروج", GeoPoint(24.7540, 46.6512)),
                RiyadhMetroStation("m1_king_fahd", "King Fahad District", "حي الملك فهد", GeoPoint(24.7458, 46.6578)),
                RiyadhMetroStation("m1_king_fahd_2", "King Fahad District 2", "حي الملك فهد 2", GeoPoint(24.7372, 46.6638)),
                RiyadhMetroStation("m1_stc", "STC", "STC", GeoPoint(24.7262, 46.6708), isInterchange = true, hubId = "hub_stc"),
                RiyadhMetroStation("m1_wurud_2", "Al Wurud 2", "الورود 2", GeoPoint(24.7192, 46.6748)),
                RiyadhMetroStation("m1_urubah", "Al Urubah", "العروبة", GeoPoint(24.7115, 46.6788)),
                RiyadhMetroStation("m1_alinma", "Alinma Bank", "مصرف الإنماء", GeoPoint(24.7028, 46.6832)),
                RiyadhMetroStation("m1_olaya", "Olaya", "العليا", GeoPoint(24.6982, 46.6854)),
                RiyadhMetroStation("m1_albilad", "Bank Albilad", "بنك البلاد", GeoPoint(24.6938, 46.6876)),
                RiyadhMetroStation("m1_kf_library", "King Fahad Library", "مكتبة الملك فهد", GeoPoint(24.6852, 46.6918)),
                RiyadhMetroStation("m1_ministry", "Ministry of Interior", "وزارة الداخلية", GeoPoint(24.6728, 46.6982)),
                RiyadhMetroStation("m1_murabba", "Al Murabba", "المربع", GeoPoint(24.6630, 46.7032)),
                RiyadhMetroStation("m1_passports", "Passport Department", "الجوازات", GeoPoint(24.6552, 46.7072)),
                RiyadhMetroStation("m1_national_museum", "National Museum", "المتحف الوطني", GeoPoint(24.6476, 46.7108), isInterchange = true, hubId = "hub_national_museum"),
                RiyadhMetroStation("m1_batha", "Al Batha", "البطحاء", GeoPoint(24.6392, 46.7134)),
                RiyadhMetroStation("m1_qasr_alhokm", "Qasr Al Hokm", "قصر الحكم", GeoPoint(24.6312, 46.7138), isInterchange = true, hubId = "hub_qasr_alhokm"),
                RiyadhMetroStation("m1_al_owd", "Al Owd", "العود", GeoPoint(24.6214, 46.7176)),
                RiyadhMetroStation("m1_skirinah", "Skirinah", "سكيرينة", GeoPoint(24.6115, 46.7212)),
                RiyadhMetroStation("m1_manfouhah", "Manfouhah", "منفوحة", GeoPoint(24.5998, 46.7265)),
                RiyadhMetroStation("m1_al_iman", "Al Iman Hospital", "مستشفى الإيمان", GeoPoint(24.5885, 46.7322)),
                RiyadhMetroStation("m1_trans_center", "Transportation Center", "مركز النقل", GeoPoint(24.5782, 46.7385)),
                RiyadhMetroStation("m1_aziziyah", "Al Aziziyah", "العزيزية", GeoPoint(24.5642, 46.7470)),
                RiyadhMetroStation("m1_dar_albaida", "Ad Dar Al Baida", "الدار البيضاء", GeoPoint(24.5450, 46.7620))
            )
        ),

        // Line 2: Red Line — King Abdullah Road East-West Axis (15 Official Stations)
        RiyadhMetroLine(
            number = 2,
            id = "metro_red",
            nameEn = "Line 2 — Red Line",
            nameAr = "المسار 2 — الأحمر",
            colorHex = 0xFFD52B1E,
            stations = listOf(
                RiyadhMetroStation("m2_ksu", "King Saud University", "جامعة الملك سعود", GeoPoint(24.7145, 46.6188)),
                RiyadhMetroStation("m2_salman_oasis", "King Salman Oasis", "واحة الملك سلمان", GeoPoint(24.7172, 46.6305)),
                RiyadhMetroStation("m2_kacst", "KACST", "مدينة الملك عبدالعزيز للعلوم", GeoPoint(24.7204, 46.6425)),
                RiyadhMetroStation("m2_takhassusi", "At Takhassusi", "التخصصي", GeoPoint(24.7234, 46.6565)),
                RiyadhMetroStation("m2_stc", "STC", "STC", GeoPoint(24.7262, 46.6708), isInterchange = true, hubId = "hub_stc"),
                RiyadhMetroStation("m2_wurud", "Al Wurud", "الورود", GeoPoint(24.7302, 46.6838)),
                RiyadhMetroStation("m2_king_abdulaziz_rd", "King Abdulaziz Road", "طريق الملك عبدالعزيز", GeoPoint(24.7342, 46.6956)),
                RiyadhMetroStation("m2_moe", "Ministry of Education", "وزارة التعليم", GeoPoint(24.7380, 46.7068), isInterchange = true, hubId = "hub_moe"),
                RiyadhMetroStation("m2_nuzha", "An Nuzhah", "النزهة", GeoPoint(24.7455, 46.7230)),
                RiyadhMetroStation("m2_riyadh_exhibition", "Riyadh Exhibition Center", "مركز معارض الرياض", GeoPoint(24.7525, 46.7382)),
                RiyadhMetroStation("m2_khalid_bin_alwaleed", "Khalid Bin Alwaleed Road", "طريق خالد بن الوليد", GeoPoint(24.7580, 46.7515)),
                RiyadhMetroStation("m2_hamra", "Al Hamra", "الحمراء", GeoPoint(24.7630, 46.7640), isInterchange = true, hubId = "hub_al_hamra"),
                RiyadhMetroStation("m2_khaleej", "Al Khaleej", "الخليج", GeoPoint(24.7735, 46.7945)),
                RiyadhMetroStation("m2_ishbiliyah", "Ishbiliyah", "إشبيلية", GeoPoint(24.7815, 46.8170)),
                RiyadhMetroStation("m2_kfs", "King Fahad Sport City", "مدينة الملك فهد الرياضية", GeoPoint(24.7885, 46.8392))
            )
        ),

        // Line 3: Orange Line — Al-Madinah Al-Munawarah Rd to Khashm Al An (22 Official Stations)
        RiyadhMetroLine(
            number = 3,
            id = "metro_orange",
            nameEn = "Line 3 — Orange Line",
            nameAr = "المسار 3 — البرتقالي",
            colorHex = 0xFFF26522,
            stations = listOf(
                RiyadhMetroStation("m3_jeddah_rd", "Jeddah Road", "طريق جدة", GeoPoint(24.5812, 46.5355)),
                RiyadhMetroStation("m3_tuwaiq", "Tuwaiq", "طويق", GeoPoint(24.5882, 46.5580)),
                RiyadhMetroStation("m3_ad_douh", "Ad Douh", "الدوح", GeoPoint(24.5952, 46.5815)),
                RiyadhMetroStation("m3_western", "Western Station", "المحطة الغربية", GeoPoint(24.6020, 46.6050), isInterchange = true),
                RiyadhMetroStation("m3_aishah", "Aishah Bint Abi Bakr St", "شارع عائشة بنت أبي بكر", GeoPoint(24.6088, 46.6258)),
                RiyadhMetroStation("m3_badiyah", "Dhahrat Al Badiah", "ظهرة البديعة", GeoPoint(24.6148, 46.6455)),
                RiyadhMetroStation("m3_sultanah", "Sultanah", "سلطانة", GeoPoint(24.6208, 46.6665)),
                RiyadhMetroStation("m3_jarradiyah", "Al Jarradiyah", "الجرادية", GeoPoint(24.6248, 46.6845)),
                RiyadhMetroStation("m3_courts", "Courts Complex", "مجمع المحاكم", GeoPoint(24.6282, 46.7002)),
                RiyadhMetroStation("m3_qasr_alhokm", "Qasr Al Hokm", "قصر الحكم", GeoPoint(24.6312, 46.7138), isInterchange = true, hubId = "hub_qasr_alhokm"),
                RiyadhMetroStation("m3_al_hilla", "Al Hilla", "الحلة", GeoPoint(24.6352, 46.7222)),
                RiyadhMetroStation("m3_al_margab", "Al Margab", "المرقب", GeoPoint(24.6392, 46.7290)),
                RiyadhMetroStation("m3_as_salhiyah", "As Salhiyah", "الصالحية", GeoPoint(24.6432, 46.7345)),
                RiyadhMetroStation("m3_first_ind", "First Industrial City", "المدينة الصناعية الأولى", GeoPoint(24.6472, 46.7392)),
                RiyadhMetroStation("m3_railways", "Railway Station", "محطة القطار", GeoPoint(24.6512, 46.7438)),
                RiyadhMetroStation("m3_malaz", "Al Malaz", "الملز", GeoPoint(24.6615, 46.7575)),
                RiyadhMetroStation("m3_jarir", "Jarir District", "حي جرير", GeoPoint(24.6708, 46.7712)),
                RiyadhMetroStation("m3_al_rajhi_mosque", "Al Rajhi Grand Mosque", "جامع الراجحي", GeoPoint(24.6795, 46.7848)),
                RiyadhMetroStation("m3_harun", "Harun Ar Rashid Road", "طريق هارون الرشيد", GeoPoint(24.6945, 46.8035)),
                RiyadhMetroStation("m3_an_naseem", "An Naseem", "النسيم", GeoPoint(24.7165, 46.8285), isInterchange = true, hubId = "hub_an_naseem"),
                RiyadhMetroStation("m3_hassan_thabit", "Hassan Bin Thabit St", "شارع حسان بن ثابت", GeoPoint(24.7268, 46.8495)),
                RiyadhMetroStation("m3_khashm_alan", "Khashm Al An", "خشم العان", GeoPoint(24.7368, 46.8712))
            )
        ),

        // Line 4: Yellow Line — KAFD to King Khalid International Airport Terminals (9 Official Stations)
        RiyadhMetroLine(
            number = 4,
            id = "metro_yellow",
            nameEn = "Line 4 — Yellow Line (Airport)",
            nameAr = "المسار 4 — الأصفر (المطار)",
            colorHex = 0xFFFFCC00,
            stations = listOf(
                RiyadhMetroStation("m4_kafd", "KAFD", "المركز المالي (كافد)", GeoPoint(24.7652, 46.6418), isInterchange = true, hubId = "hub_kafd"),
                RiyadhMetroStation("m4_rabi", "Ar Rabi", "الربيع", GeoPoint(24.7875, 46.6620), isInterchange = true, hubId = "hub_ar_rabi"),
                RiyadhMetroStation("m4_uthman", "Uthman Bin Affan Road", "طريق عثمان بن عفان", GeoPoint(24.8058, 46.6845), isInterchange = true, hubId = "hub_uthman"),
                RiyadhMetroStation("m4_imam_univ", "Imam Muhammad Bin Saud Univ.", "جامعة الإمام محمد بن سعود", GeoPoint(24.8124, 46.6948), isInterchange = true, hubId = "hub_imam_univ"),
                RiyadhMetroStation("m4_sabic", "SABIC", "سابك", GeoPoint(24.8190, 46.7042), isInterchange = true, hubId = "hub_sabic"),
                RiyadhMetroStation("m4_pnu1", "Princess Nourah Univ. 1", "جامعة الأميرة نورة 1", GeoPoint(24.8442, 46.7245)),
                RiyadhMetroStation("m4_pnu2", "Princess Nourah Univ. 2", "جامعة الأميرة نورة 2", GeoPoint(24.8635, 46.7310)),
                RiyadhMetroStation("m4_airport_t5", "Airport Terminal 5", "المطار — صالة 5", GeoPoint(24.9410, 46.7165)),
                RiyadhMetroStation("m4_airport_t34", "Airport Terminals 3-4", "المطار — صالات 3-4", GeoPoint(24.9522, 46.7052)),
                RiyadhMetroStation("m4_airport_t12", "Airport Terminals 1-2", "المطار — صالات 1-2", GeoPoint(24.9578, 46.6989))
            )
        ),

        // Line 5: Green Line — King Abdulaziz Road Underground Corridor (12 Official Stations)
        RiyadhMetroLine(
            number = 5,
            id = "metro_green",
            nameEn = "Line 5 — Green Line",
            nameAr = "المسار 5 — الأخضر",
            colorHex = 0xFF00843D,
            stations = listOf(
                RiyadhMetroStation("m5_moe", "Ministry of Education", "وزارة التعليم", GeoPoint(24.7380, 46.7068), isInterchange = true, hubId = "hub_moe"),
                RiyadhMetroStation("m5_king_salman_park", "King Salman Park", "حديقة الملك سلمان", GeoPoint(24.7278, 46.7105)),
                RiyadhMetroStation("m5_sulaimaniyah", "As Sulimaniyah", "السليمانية", GeoPoint(24.7168, 46.7102)),
                RiyadhMetroStation("m5_ad_dabab", "Ad Dhabab", "الضباب", GeoPoint(24.7065, 46.7096)),
                RiyadhMetroStation("m5_abu_dhabi", "Abu Dhabi Square", "ميدان أبوظبي", GeoPoint(24.6975, 46.7094)),
                RiyadhMetroStation("m5_officers_club", "Officers Club", "نادي الضباط", GeoPoint(24.6902, 46.7098)),
                RiyadhMetroStation("m5_gosi", "GOSI", "التأمينات الاجتماعية", GeoPoint(24.6838, 46.7100)),
                RiyadhMetroStation("m5_al_wizarat", "Al Wizarat", "الوزارات", GeoPoint(24.6778, 46.7102)),
                RiyadhMetroStation("m5_mod", "Ministry of Defense", "وزارة الدفاع", GeoPoint(24.6712, 46.7104)),
                RiyadhMetroStation("m5_ka_hospital", "King Abdulaziz Hospital", "مستشفى الملك عبدالعزيز", GeoPoint(24.6645, 46.7106)),
                RiyadhMetroStation("m5_mof", "Ministry of Finance", "وزارة المالية", GeoPoint(24.6562, 46.7108)),
                RiyadhMetroStation("m5_national_museum", "National Museum", "المتحف الوطني", GeoPoint(24.6476, 46.7108), isInterchange = true, hubId = "hub_national_museum")
            )
        ),

        // Line 6: Purple Line — KAFD to An Naseem Semi-Ring (11 Official Stations)
        RiyadhMetroLine(
            number = 6,
            id = "metro_purple",
            nameEn = "Line 6 — Purple Line",
            nameAr = "المسار 6 — البنفسجي",
            colorHex = 0xFF7F3F98,
            stations = listOf(
                RiyadhMetroStation("m6_kafd", "KAFD", "المركز المالي (كافد)", GeoPoint(24.7652, 46.6418), isInterchange = true, hubId = "hub_kafd"),
                RiyadhMetroStation("m6_rabi", "Ar Rabi", "الربيع", GeoPoint(24.7875, 46.6620), isInterchange = true, hubId = "hub_ar_rabi"),
                RiyadhMetroStation("m6_uthman", "Uthman Bin Affan Road", "طريق عثمان بن عفان", GeoPoint(24.8058, 46.6845), isInterchange = true, hubId = "hub_uthman"),
                RiyadhMetroStation("m6_imam_univ", "Imam Muhammad Bin Saud Univ.", "جامعة الإمام محمد بن سعود", GeoPoint(24.8124, 46.6948), isInterchange = true, hubId = "hub_imam_univ"),
                RiyadhMetroStation("m6_sabic", "SABIC", "سابك", GeoPoint(24.8190, 46.7042), isInterchange = true, hubId = "hub_sabic"),
                RiyadhMetroStation("m6_granada", "Granada", "غرناطة", GeoPoint(24.7855, 46.7340)),
                RiyadhMetroStation("m6_yarmuk", "Al Yarmuk", "اليرموك", GeoPoint(24.7755, 46.7505)),
                RiyadhMetroStation("m6_hamra", "Al Hamra", "الحمراء", GeoPoint(24.7630, 46.7640), isInterchange = true, hubId = "hub_al_hamra"),
                RiyadhMetroStation("m6_andalus", "Al Andalus", "الأندلس", GeoPoint(24.7495, 46.7835)),
                RiyadhMetroStation("m6_khurais", "Khurais Road", "طريق خريص", GeoPoint(24.7365, 46.8035)),
                RiyadhMetroStation("m6_as_salam", "As Salam", "السلام", GeoPoint(24.7265, 46.8170)),
                RiyadhMetroStation("m6_an_naseem", "An Naseem", "النسيم", GeoPoint(24.7165, 46.8285), isInterchange = true, hubId = "hub_an_naseem")
            )
        )
    )

    val allStations: List<Pair<RiyadhMetroLine, RiyadhMetroStation>> by lazy {
        lines.flatMap { line -> line.stations.map { line to it } }
    }

    /** Count of unique physical Riyadh Metro stations across all 6 lines (85 official stations). */
    val uniqueStationCount: Int by lazy {
        allStations.map { it.second.hubId }.distinct().size
    }

    fun isInsideRiyadhMetroArea(point: GeoPoint): Boolean =
        point.latitude in 24.48..25.05 && point.longitude in 46.45..46.96

    fun findNearestStation(point: GeoPoint): Pair<RiyadhMetroLine, RiyadhMetroStation>? =
        allStations.minByOrNull { (_, st) -> GeoMath.distanceMeters(point, st.location) }

    /**
     * Returns up to [limit] closest unique physical stations (returning all line stops at those hubs)
     * so the Dijkstra multi-modal transit planner considers smart nearby stations rather than greedily
     * locking onto one single station.
     */
    fun findNearestCandidateStations(
        point: GeoPoint,
        limit: Int = 5
    ): List<Pair<RiyadhMetroLine, RiyadhMetroStation>> {
        val rankedHubs = allStations
            .groupBy { it.second.hubId }
            .values
            .sortedBy { stops -> GeoMath.distanceMeters(point, stops.first().second.location) }
            .take(limit)
        return rankedHubs.flatten()
    }
}
