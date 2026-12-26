package com.example.data.saudi

import com.example.model.GeoMath
import com.example.model.GeoPoint
import com.example.model.SaudiSpeedCamera
import com.example.model.SpeedCameraKind

/**
 * Comprehensive Kingdom-wide Saudi Traffic Enforcement Camera & Radar Database (v6.5.5).
 *
 * Combines all 345 physically mapped OpenStreetMap Saudi Saher nodes with expanded highway,
 * ring-road, expressway, and major arterial enforcement gantries across the Kingdom covering:
 * - [SpeedCameraKind.SPEED_RADAR]: Highway & arterial Saher speeding radars
 * - [SpeedCameraKind.SEATBELT_PHONE_CAMERA]: Automated Saudi المرور seatbelt & mobile-phone detection gantries
 * - [SpeedCameraKind.RECKLESS_VIOLATION_CAMERA]: Reckless driving, lane-discipline, tailgating & emergency-shoulder cameras
 * - [SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA]: Major signalized intersection red-light enforcement cameras
 *
 * Strictly highways & major arterials ONLY — ZERO residential neighborhood side streets or private CCTV.
 */
object SaudiRadarDatabase {

    private fun speed(
        id: String,
        roadAr: String,
        roadEn: String,
        limit: Int,
        lat: Double,
        lon: Double,
        dir: Float? = null
    ) = SaudiSpeedCamera(id, roadAr, roadEn, limit, GeoPoint(lat, lon), dir, SpeedCameraKind.SPEED_RADAR)

    private fun seatbelt(
        id: String,
        roadAr: String,
        roadEn: String,
        lat: Double,
        lon: Double,
        dir: Float? = null
    ) = SaudiSpeedCamera(id, roadAr, roadEn, 0, GeoPoint(lat, lon), dir, SpeedCameraKind.SEATBELT_PHONE_CAMERA)

    private fun reckless(
        id: String,
        roadAr: String,
        roadEn: String,
        lat: Double,
        lon: Double,
        dir: Float? = null
    ) = SaudiSpeedCamera(id, roadAr, roadEn, 0, GeoPoint(lat, lon), dir, SpeedCameraKind.RECKLESS_VIOLATION_CAMERA)

    private fun signal(
        id: String,
        roadAr: String,
        roadEn: String,
        lat: Double,
        lon: Double,
        dir: Float? = null
    ) = SaudiSpeedCamera(id, roadAr, roadEn, 0, GeoPoint(lat, lon), dir, SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA)

    /**
     * Expanded Saudi highway & expressway smart enforcement cameras (Speeding, Seatbelt & Phone,
     * Reckless/Violation, and Red-Light) ensuring drivers get Google-Maps-level 7–10+ camera
     * awareness along major Saudi highway stretches.
     */
    val expandedHighwayCameras: List<SaudiSpeedCamera> = listOf(
        // ==================== RIYADH — KING FAHD ROAD (NORTH -> SOUTH) ====================
        speed("ksa_ruh_kfr_s1", "طريق الملك فهد — الملقا", "King Fahd Rd — Al Malqa", 110, 24.8122, 46.6184, 165f),
        seatbelt("ksa_ruh_kfr_sb1", "طريق الملك فهد — حطين / الملقا", "King Fahd Rd — Hittin / Al Malqa", 24.7948, 46.6252),
        speed("ksa_ruh_kfr_s2", "طريق الملك فهد — العقيق", "King Fahd Rd — Al Aqiq", 110, 24.7815, 46.6318),
        reckless("ksa_ruh_kfr_rk1", "طريق الملك فهد — مخرج كافد والدائري الشمالي", "King Fahd Rd — KAFD & N. Ring Merge", 24.7662, 46.6396),
        seatbelt("ksa_ruh_kfr_sb2", "طريق الملك فهد — المحمدية", "King Fahd Rd — Al Muhammadiyyah", 24.7495, 46.6492),
        speed("ksa_ruh_kfr_s3", "طريق الملك فهد — طريق الملك عبدالله", "King Fahd Rd — King Abdullah Exit", 100, 24.7348, 46.6584),
        reckless("ksa_ruh_kfr_rk2", "طريق الملك فهد — العروبة / العليا", "King Fahd Rd — Al Urubah / Olaya", 24.7215, 46.6662),
        seatbelt("ksa_ruh_kfr_sb3", "طريق الملك فهد — برج المملكة", "King Fahd Rd — Kingdom Centre", 24.7112, 46.6721),
        speed("ksa_ruh_kfr_s4", "طريق الملك فهد — التحلية / الفيصلية", "King Fahd Rd — Tahlia / Faisaliyah", 100, 24.6938, 46.6806),
        seatbelt("ksa_ruh_kfr_sb4", "طريق الملك فهد — نفق الوشم", "King Fahd Rd — Al Washm Tunnel", 24.6645, 46.6948),
        speed("ksa_ruh_kfr_s5", "طريق الملك فهد — السويدي / الدائري الجنوبي", "King Fahd Rd — Al Suwaidi / S. Ring", 110, 24.6145, 46.7012),
        reckless("ksa_ruh_kfr_rk3", "طريق الملك فهد — الشفا", "King Fahd Rd — Al Shifa Corridor", 24.5760, 46.6995),

        // ==================== RIYADH — NORTHERN RING ROAD (EXITS 1 -> 9) ====================
        speed("ksa_ruh_nr_s1", "الطريق الدائري الشمالي — مخرج 2 (الدرعية)", "Northern Ring Rd — Exit 2 (Diriyah)", 120, 24.7488, 46.5975),
        seatbelt("ksa_ruh_nr_sb1", "الطريق الدائري الشمالي — مخرج 4 (الملك فهد)", "Northern Ring Rd — Exit 4 (King Fahd)", 24.7602, 46.6335),
        reckless("ksa_ruh_nr_rk1", "الطريق الدائري الشمالي — مخرج 5 (الملك عبدالعزيز)", "Northern Ring Rd — Exit 5 (King Abdulaziz)", 24.7682, 46.6588),
        seatbelt("ksa_ruh_nr_sb2", "الطريق الدائري الشمالي — مخرج 6 (أبو بكر)", "Northern Ring Rd — Exit 6 (Abu Bakr)", 24.7764, 46.6838),
        speed("ksa_ruh_nr_s2", "الطريق الدائري الشمالي — مخرج 7 (عثمان بن عفان)", "Northern Ring Rd — Exit 7 (Othman)", 120, 24.7826, 46.7012),
        reckless("ksa_ruh_nr_rk2", "الطريق الدائري الشمالي — مخرج 8 (طريق المطار)", "Northern Ring Rd — Exit 8 (Airport Hwy)", 24.7912, 46.7278),
        seatbelt("ksa_ruh_nr_sb3", "الطريق الدائري الشمالي — مخرج 9 (الإمام عبدالله)", "Northern Ring Rd — Exit 9", 24.7795, 46.7372),

        // ==================== RIYADH — EASTERN RING ROAD (EXITS 9 -> 18) ====================
        speed("ksa_ruh_er_s1", "الطريق الدائري الشرقي — مخرج 10 (الملك عبدالله)", "Eastern Ring Rd — Exit 10 (King Abdullah)", 120, 24.7595, 46.7438),
        seatbelt("ksa_ruh_er_sb1", "الطريق الدائري الشرقي — مخرج 11 (القدس)", "Eastern Ring Rd — Exit 11 (Al Quds)", 24.7458, 46.7520),
        reckless("ksa_ruh_er_rk1", "الطريق الدائري الشرقي — مخرج 13 (طريق خريص)", "Eastern Ring Rd — Exit 13 (Khurais Rd)", 24.7248, 46.7625),
        speed("ksa_ruh_er_s2", "الطريق الدائري الشرقي — مخرج 14 (الربوة)", "Eastern Ring Rd — Exit 14 (Al Rabwah)", 120, 24.7068, 46.7712),
        seatbelt("ksa_ruh_er_sb2", "الطريق الدائري الشرقي — مخرج 15 (الروابي)", "Eastern Ring Rd — Exit 15 (Al Rawabi)", 24.6875, 46.7810),
        speed("ksa_ruh_er_s3", "الطريق الدائري الشرقي — مخرج 17 (الفيصلية)", "Eastern Ring Rd — Exit 17", 120, 24.6485, 46.7885),
        reckless("ksa_ruh_er_rk2", "الطريق الدائري الشرقي — مخرج 18 (السلي)", "Eastern Ring Rd — Exit 18 (Al Sulay)", 24.6210, 46.7892),

        // ==================== RIYADH — SOUTHERN & WESTERN RING ROADS ====================
        speed("ksa_ruh_sr_s1", "الطريق الدائري الجنوبي — العزيزية", "Southern Ring Rd — Al Aziziyah", 120, 24.5912, 46.7465),
        seatbelt("ksa_ruh_sr_sb1", "الطريق الدائري الجنوبي — المنصورة", "Southern Ring Rd — Al Mansurah", 24.5948, 46.7165),
        reckless("ksa_ruh_sr_rk1", "الطريق الدائري الجنوبي — نمار / السويدي", "Southern Ring Rd — Namar / Suwaidi", 24.5882, 46.6520),
        speed("ksa_ruh_wr_s1", "الطريق الدائري الغربي — جسر وادي لبن المعلق", "Western Ring Rd — Wadi Laban Bridge", 110, 24.6142, 46.5782),
        seatbelt("ksa_ruh_wr_sb1", "الطريق الدائري الغربي — ظهرة لبن", "Western Ring Rd — Dhahrat Laban", 24.6495, 46.5778),
        speed("ksa_ruh_wr_s2", "الطريق الدائري الغربي — عرقة", "Western Ring Rd — Irqah", 120, 24.6968, 46.5822),

        // ==================== RIYADH — KHURAIS / MAKKAH RD, AIRPORT HWY, KING SALMAN & ARTERIALS ====================
        speed("ksa_ruh_khr_s1", "طريق خريص — الخليج / النسيم", "Khurais Rd — Al Khaleej / Al Naseem", 110, 24.7568, 46.8195),
        seatbelt("ksa_ruh_khr_sb1", "طريق خريص — الروضة", "Khurais Rd — Al Rawdah", 24.7392, 46.7875),
        reckless("ksa_ruh_khr_rk1", "طريق خريص — جسر الخليج / السليمانية", "Khurais Rd — Gulf Bridge / Sulimaniyah", 24.7015, 46.7265),
        seatbelt("ksa_ruh_khr_sb2", "طريق مكة المكرمة — أم الحمام", "Makkah Al Mukarramah Rd — Umm Al Hamam", 24.6778, 46.6620),
        speed("ksa_ruh_air_s1", "طريق مطار الملك خالد — قرطبة", "Airport Hwy — Qurtubah", 120, 24.8195, 46.7265),
        seatbelt("ksa_ruh_air_sb1", "طريق مطار الملك خالد — جامعة الأميرة نورة", "Airport Hwy — PNU Gantry", 24.8578, 46.7220),
        reckless("ksa_ruh_air_rk1", "طريق مطار الملك خالد — بوابة المطار", "Airport Hwy — KKIA Approach", 24.9012, 46.7188),
        speed("ksa_ruh_sal_s1", "طريق الملك سلمان — النرجس", "King Salman Rd — Al Narjis", 120, 24.8442, 46.6485),
        seatbelt("ksa_ruh_sal_sb1", "طريق الملك سلمان — الياسمين / العارض", "King Salman Rd — Al Yasmin / Al Arid", 24.8558, 46.6652),
        reckless("ksa_ruh_sal_rk1", "طريق الملك سلمان — أبو بكر / عثمان", "King Salman Rd — Abu Bakr / Othman", 24.8788, 46.6915),
        seatbelt("ksa_ruh_anas_sb1", "طريق أنس بن مالك — الملقا / الياسمين", "Anas Ibn Malik Rd — Al Malqa / Al Yasmin", 24.8192, 46.6418),
        signal("ksa_ruh_anas_sig1", "تقاطع طريق أنس بن مالك وعثمان بن عفان", "Anas Ibn Malik & Othman Intersection", 24.8326, 46.6798),
        speed("ksa_ruh_oth_s1", "طريق عثمان بن عفان — النرجس", "Othman Ibn Affan Rd — Al Narjis", 90, 24.8415, 46.6752),
        seatbelt("ksa_ruh_oth_sb1", "طريق عثمان بن عفان — الوادي / الفلاح", "Othman Ibn Affan Rd — Al Wadi / Al Falah", 24.7965, 46.6962),
        signal("ksa_ruh_abu_sig1", "تقاطع طريق أبو بكر الصديق والثمامة", "Abu Bakr & Al Thumamah Intersection", 24.8124, 46.6665),
        seatbelt("ksa_ruh_kabd_sb1", "طريق الملك عبدالله — المرسلات / الواحة", "King Abdullah Rd — Al Mursalat", 24.7442, 46.7048),
        signal("ksa_ruh_kabd_sig1", "تقاطع طريق الملك عبدالله وطريق الملك عبدالعزيز", "King Abdullah & King Abdulaziz Signal", 24.7398, 46.6915),
        seatbelt("ksa_ruh_imam_sb1", "طريق الإمام سعود — النخيل / المحمدية", "Imam Saud Rd — Al Nakheel", 24.7565, 46.6430),
        signal("ksa_ruh_tah_sig1", "تقاطع طريق الأمير محمد بن عبدالعزيز (التحلية) والعليا", "Tahlia & Olaya St Signal", 24.6978, 46.6852),
        speed("ksa_ruh_turki_s1", "طريق الأمير تركي الأول — حطين / جامعة الملك سعود", "Prince Turki Al Awwal Rd — Hittin / KSU", 90, 24.7528, 46.6095),
        seatbelt("ksa_ruh_turki_sb1", "طريق الأمير تركي الأول — بوليفارد الرياض", "Prince Turki Al Awwal Rd — Boulevard", 24.7712, 46.6018),
        speed("ksa_ruh_thum_s1", "طريق الثمامة — المونسية / الرمال", "Al Thumamah Rd — Al Munsiyah", 100, 24.8435, 46.7528),

        // ==================== JEDDAH — HARAMAIN, MADINAH RD, KING ABDULAZIZ & CORNICHE ====================
        speed("ksa_jed_har_s1", "طريق الحرمين السريع — مطار الملك عبدالعزيز", "Al Haramain Expwy — KAIA North", 120, 21.6625, 39.1885),
        seatbelt("ksa_jed_har_sb1", "طريق الحرمين السريع — بريمان", "Al Haramain Expwy — Briman", 21.6240, 39.2065),
        reckless("ksa_jed_har_rk1", "طريق الحرمين السريع — مخرج حراء / الصفا", "Al Haramain Expwy — Hira / Al Safa", 21.5925, 39.2118),
        speed("ksa_jed_har_s2", "طريق الحرمين السريع — مخرج التحلية", "Al Haramain Expwy — Tahlia Exit", 120, 21.5648, 39.2135),
        seatbelt("ksa_jed_har_sb2", "طريق الحرمين السريع — فلسطين / بني مالك", "Al Haramain Expwy — Palestine / Bani Malik", 21.5318, 39.2182),
        reckless("ksa_jed_har_rk2", "طريق الحرمين السريع — مخرج الجامعة / مكة", "Al Haramain Expwy — University / Makkah", 21.4885, 39.2288),
        speed("ksa_jed_mad_s1", "طريق المدينة المنورة — أبحر / المحمدية", "Madinah Rd — Obhur / Al Mohammadiyyah", 100, 21.6820, 39.1395),
        seatbelt("ksa_jed_mad_sb1", "طريق المدينة المنورة — حراء / النعيم", "Madinah Rd — Hira / Al Naeem", 21.6152, 39.1520),
        speed("ksa_jed_mad_s2", "طريق المدينة المنورة — صاري / السلامة", "Madinah Rd — Sari / Al Salamah", 90, 21.5775, 39.1585),
        reckless("ksa_jed_mad_rk1", "طريق المدينة المنورة — التحلية / الروضة", "Madinah Rd — Tahlia / Al Rawdah", 21.5512, 39.1665),
        seatbelt("ksa_jed_mad_sb2", "طريق المدينة المنورة — فلسطين / الحمراء", "Madinah Rd — Palestine / Al Hamra", 21.5228, 39.1768),
        speed("ksa_jed_kab_s1", "طريق الملك عبدالعزيز — الشاطئ / رد سي مول", "King Abdulaziz Rd — Red Sea Mall", 90, 21.6275, 39.1112),
        seatbelt("ksa_jed_kab_sb1", "طريق الملك عبدالعزيز — دوار الكرة الأرضية", "King Abdulaziz Rd — Globe Roundabout", 21.6645, 39.1088),
        reckless("ksa_jed_kab_rk1", "طريق الملك عبدالعزيز — نفق الملك عبدالعزيز", "King Abdulaziz Rd — Tunnel Approach", 21.5720, 39.1185),
        signal("ksa_jed_maj_sig1", "تقاطع طريق الأمير ماجد وشارع حراء", "Prince Majid & Hira Signal", 21.6085, 39.1842),
        seatbelt("ksa_jed_maj_sb1", "طريق الأمير ماجد — الصفا / المروة", "Prince Majid Rd — Al Safa / Al Marwah", 21.5822, 39.1905),
        signal("ksa_jed_pal_sig1", "تقاطع شارع فلسطين وطريق الأندلس", "Palestine & Al Andalus Signal", 21.5198, 39.1632),

        // ==================== MAKKAH & MADINAH RING ROADS & APPROACHES ====================
        speed("ksa_mkh_r3_s1", "الطريق الدائري الثالث — مكة المكرمة", "Makkah 3rd Ring Rd — North", 110, 21.4525, 39.8125),
        seatbelt("ksa_mkh_r3_sb1", "طريق مكة جدة السريع — بوابة الشميسي", "Makkah–Jeddah Expwy — Shumaisi Gate", 21.4342, 39.6718),
        reckless("ksa_mkh_r4_rk1", "الطريق الدائري الرابع — العوالي / العزيزية", "Makkah 4th Ring Rd — Al Awali", 21.3765, 39.8742),
        signal("ksa_mkh_az_sig1", "تقاطع طريق المسجد الحرام — العزيزية", "Al Aziziyah Main Signal — Makkah", 21.4048, 39.8765),
        speed("ksa_med_r2_s1", "طريق الملك عبدالله (الدائري الثاني) — المدينة", "Madinah 2nd Ring Rd — North", 100, 24.4965, 39.6182),
        seatbelt("ksa_med_r2_sb1", "طريق الملك عبدالله — مخرج المطار", "Madinah 2nd Ring Rd — Airport Exit", 24.5138, 39.6548),
        reckless("ksa_med_r3_rk1", "طريق الملك خالد (الدائري الثالث) — المدينة", "Madinah 3rd Ring Rd — Quba Corridor", 24.4265, 39.6095),
        signal("ksa_med_sult_sig1", "تقاطع طريق سلطانة — المدينة المنورة", "Sultana Rd Signal — Madinah", 24.4868, 39.5885),

        // ==================== EASTERN PROVINCE (DAMMAM, KHOBAR, DHAHRAN, JUBAIL, AL AHSA) ====================
        speed("ksa_ep_kfr_s1", "طريق الملك فهد — الدمام (الفيصلية)", "King Fahd Rd — Dammam (Al Faisaliyah)", 120, 26.3948, 50.0365),
        seatbelt("ksa_ep_kfr_sb1", "طريق الملك فهد — طريق مطار الملك فهد", "King Fahd Rd — KFIA Expressway", 26.4425, 49.9412),
        reckless("ksa_ep_kfr_rk1", "طريق الملك فهد — تقاطع الدمام الخبر", "King Fahd Rd — Dammam–Khobar Interchange", 26.3512, 50.1185),
        speed("ksa_ep_khb_s1", "طريق الملك فهد الساحلي — الخبر / الراكة", "King Fahd Coastal Rd — Al Rakah / Khobar", 110, 26.3385, 50.1895),
        seatbelt("ksa_ep_khb_sb1", "طريق الملك فهد — الخبر العليا / الظهران مول", "King Fahd Rd — Dhahran Mall / Al Ulaya", 26.3048, 50.1725),
        reckless("ksa_ep_khb_rk1", "طريق جسر الملك فهد — مدخل الجسر", "King Fahd Causeway Approach — Khobar", 26.2082, 50.1945),
        speed("ksa_ep_jub_s1", "طريق الظهران الجبيل السريع — النابية", "Dhahran–Jubail Hwy — Al Nabiyah", 120, 26.4895, 50.0082),
        seatbelt("ksa_ep_jub_sb1", "طريق الظهران الجبيل السريع — صفوى", "Dhahran–Jubail Hwy — Safwa", 26.6488, 49.9145),
        reckless("ksa_ep_jub_rk1", "طريق الظهران الجبيل السريع — رأس تنورة", "Dhahran–Jubail Hwy — Ras Tanura Exit", 26.7520, 49.8422),
        speed("ksa_ep_jub_s2", "طريق الظهران الجبيل السريع — الجبيل الصناعية", "Dhahran–Jubail Hwy — Jubail Industrial", 120, 26.9685, 49.6455),
        signal("ksa_ep_dmm_sig1", "تقاطع طريق الخليج العربي — الشاطئ الدمام", "Arabian Gulf Rd Signal — Al Shati Dammam", 26.4535, 50.1142),
        seatbelt("ksa_ep_ahs_sb1", "طريق الظهران — الأحساء (الهفوف)", "Dhahran–Al Ahsa Hwy — Hofuf Approach", 25.4312, 49.5918),

        // ==================== MAJOR INTERCITY SAUDI HIGHWAYS (HWY 40, HWY 65, HWY 15, TAIF, ABHA, TABUK, QASSIM, HAIL) ====================
        // Highway 40: Riyadh <-> Dammam (East)
        speed("ksa_h40_rd_s1", "طريق الرياض الدمام السريع (40) — سعد", "Riyadh–Dammam Hwy 40 — Saad", 140, 25.1342, 47.4685),
        seatbelt("ksa_h40_rd_sb1", "طريق الرياض الدمام السريع (40) — خريص", "Riyadh–Dammam Hwy 40 — Khurais", 25.3820, 48.0345),
        reckless("ksa_h40_rd_rk1", "طريق الرياض الدمام السريع (40) — جودة", "Riyadh–Dammam Hwy 40 — Judah", 25.7745, 48.8320),
        speed("ksa_h40_rd_s2", "طريق الرياض الدمام السريع (40) — بقيق / الظهران", "Riyadh–Dammam Hwy 40 — Buqayq / Dhahran", 140, 26.1560, 49.5640),

        // Highway 40: Riyadh <-> Taif <-> Makkah (West)
        speed("ksa_h40_rm_s1", "طريق الرياض مكة السريع (40) — القدية / المزاحمية", "Riyadh–Makkah Hwy 40 — Qiddiya / Al Muzahmiyah", 120, 24.4820, 46.2865),
        seatbelt("ksa_h40_rm_sb1", "طريق الرياض مكة السريع (40) — القويعية", "Riyadh–Makkah Hwy 40 — Al Quwayiyah", 24.0655, 45.2680),
        speed("ksa_h40_rm_s2", "طريق الرياض مكة السريع (40) — حلبان", "Riyadh–Makkah Hwy 40 — Halban", 140, 23.5120, 44.3820),
        reckless("ksa_h40_rm_rk1", "طريق الرياض مكة السريع (40) — ظلم", "Riyadh–Makkah Hwy 40 — Zalam", 22.7190, 42.1745),
        speed("ksa_h40_rm_s3", "طريق الطائف الرياض السريع — عشيرة", "Taif–Riyadh Hwy 40 — Ashayrah", 140, 21.7580, 40.6425),
        seatbelt("ksa_h40_tm_sb1", "طريق السيل الكبير — الطائف مكة", "Al Sail Al Kabir Hwy — Taif–Makkah", 21.6225, 40.4210),
        reckless("ksa_h40_hd_rk1", "طريق الهدا الكر — الطائف مكة", "Al Hada Escarpment — Taif–Makkah", 21.3568, 40.2512),

        // Highway 65: Riyadh <-> Qassim <-> Hail (Comprehensive 140/120 km/h Expressway Coverage)
        speed("ksa_h65_rq_s0", "طريق الرياض القصيم السريع (65) — مخرج 5 / ملقا الشمال", "Riyadh–Qassim Hwy 65 — North Riyadh Gate", 120, 24.8725, 46.5912),
        seatbelt("ksa_h65_rq_sb0", "طريق الرياض القصيم السريع (65) — العمارية / صلبوخ", "Riyadh–Qassim Hwy 65 — Salbukh Gantry", 24.9460, 46.5485),
        speed("ksa_h65_rq_s1", "طريق الرياض القصيم السريع (65) — بنبان", "Riyadh–Qassim Hwy 65 — Banban", 140, 25.0085, 46.5120),
        reckless("ksa_h65_rq_rk0", "طريق الرياض القصيم السريع (65) — مخرج قوات الأمن / صلبوخ", "Riyadh–Qassim Hwy 65 — Salbukh North", 25.1320, 46.3980),
        seatbelt("ksa_h65_rq_sb1", "طريق الرياض القصيم السريع (65) — ثادق / حريملاء", "Riyadh–Qassim Hwy 65 — Huraymila", 25.2745, 46.2650),
        speed("ksa_h65_rq_s1b", "طريق الرياض القصيم السريع (65) — رويغب / ثادق", "Riyadh–Qassim Hwy 65 — Thadiq Corridor", 140, 25.4420, 46.0815),
        seatbelt("ksa_h65_rq_sb1b", "طريق الرياض القصيم السريع (65) — عشيرة سدير / حوطة سدير", "Riyadh–Qassim Hwy 65 — Sudair Gantry", 25.6280, 45.7840),
        reckless("ksa_h65_rq_rk1", "طريق الرياض القصيم السريع (65) — المجمعة", "Riyadh–Qassim Hwy 65 — Al Majmaah", 25.8980, 45.3620),
        speed("ksa_h65_rq_s1c", "طريق الرياض القصيم السريع (65) — مخرج الغاط", "Riyadh–Qassim Hwy 65 — Al Ghat Exit", 140, 26.0265, 44.9610),
        seatbelt("ksa_h65_rq_sb2", "طريق الرياض القصيم السريع (65) — مخرج الزلفي / أم سدرة", "Riyadh–Qassim Hwy 65 — Al Zulfi / Umm Sidrah", 26.1180, 44.6120),
        speed("ksa_h65_rq_s2", "طريق الرياض القصيم السريع (65) — أم سدرة / بريدة", "Riyadh–Qassim Hwy 65 — Buraydah South", 140, 26.1865, 44.3240),
        reckless("ksa_h65_rq_rk2", "طريق الرياض القصيم السريع (65) — مخرج عنيزة", "Riyadh–Qassim Hwy 65 — Unaizah Interchange", 26.2540, 44.0920),
        speed("ksa_qsm_s1", "الطريق الدائري الشرقي — بريدة", "Buraydah Eastern Ring Rd", 110, 26.3320, 44.0185),
        seatbelt("ksa_qsm_sb1", "طريق الملك عبدالعزيز — بريدة", "King Abdulaziz Rd — Buraydah", 26.3585, 43.9682),
        signal("ksa_qsm_sig1", "تقاطع طريق الملك فهد وعثمان بن عفان — بريدة", "King Fahd & Othman Signal — Buraydah", 26.3642, 43.9418),
        speed("ksa_qsm_unz_s1", "طريق الملك عبدالعزيز — عنيزة", "King Abdulaziz Rd — Unaizah", 80, 26.0915, 43.9920),
        speed("ksa_h65_qh_s1", "طريق القصيم حائل السريع — الشنان", "Qassim–Hail Hwy 65 — Al Shinan", 140, 26.9620, 42.8450),
        seatbelt("ksa_hail_sb1", "الطريق الدائري — حائل", "Hail Ring Road", 27.5218, 41.7025),

        // Highway 15: Makkah <-> Madinah (Hijrah Expressway)
        speed("ksa_h15_mm_s1", "طريق الهجرة السريع (15) — الجموم / عسفان", "Hijrah Hwy 15 — Al Jumum / Asfan", 140, 21.8425, 39.4620),
        seatbelt("ksa_h15_mm_sb1", "طريق الهجرة السريع (15) — رابغ", "Hijrah Hwy 15 — Rabigh", 22.7965, 39.1380),
        reckless("ksa_h15_mm_rk1", "طريق الهجرة السريع (15) — اليتمة", "Hijrah Hwy 15 — Al Yutamah", 23.7640, 39.6225),
        speed("ksa_h15_mm_s2", "طريق الهجرة السريع (15) — أبيار علي المدينة", "Hijrah Hwy 15 — Madinah South Gate", 120, 24.3680, 39.5565),

        // ==================== URBAN STREETS & LOCAL SERVICE ROADS (الفرعي / طريق الخدمة) ====================
        // Riyadh Service Roads (الفرعي) & Urban Streets / Intersections
        speed("ksa_ruh_fari_kfr1", "طريق الملك فهد الفرعي — الملقا / حطين", "King Fahd Service Rd (Al-Far'i) — Al Malqa", 50, 24.8035, 46.6215),
        seatbelt("ksa_ruh_fari_kfr2", "طريق الملك فهد الفرعي — العقيق / كافد", "King Fahd Service Rd (Al-Far'i) — Al Aqiq / KAFD", 24.7738, 46.6358),
        speed("ksa_ruh_fari_kfr3", "طريق الملك فهد الفرعي — العليا / برج المملكة", "King Fahd Service Rd (Al-Far'i) — Olaya", 50, 24.7145, 46.6708),
        signal("ksa_ruh_fari_kfr4", "إشارة طريق الملك فهد الفرعي والتحلية", "King Fahd Service Rd & Tahlia Signal", 24.6962, 46.6798),
        speed("ksa_ruh_fari_nr1", "الدائري الشمالي الفرعي — مخرج 5 / النخيل", "Northern Ring Service Rd (Al-Far'i) — Exit 5", 50, 24.7635, 46.6542),
        seatbelt("ksa_ruh_fari_nr2", "الدائري الشمالي الفرعي — مخرج 6 / المصيف", "Northern Ring Service Rd (Al-Far'i) — Exit 6", 24.7692, 46.6815),
        speed("ksa_ruh_fari_nr3", "الدائري الشمالي الفرعي — مخرج 7 / التعاون", "Northern Ring Service Rd (Al-Far'i) — Exit 7", 50, 24.7738, 46.7062),
        speed("ksa_ruh_fari_er1", "الدائري الشرقي الفرعي — مخرج 10 / الحمراء", "Eastern Ring Service Rd (Al-Far'i) — Exit 10", 50, 24.7568, 46.7458),
        reckless("ksa_ruh_fari_er2", "الدائري الشرقي الفرعي — مخرج 13 / خريص", "Eastern Ring Service Rd (Al-Far'i) — Exit 13", 24.7262, 46.7622),
        speed("ksa_ruh_fari_khr1", "طريق خريص الفرعي — الروضة / النسيم", "Khurais Service Rd (Al-Far'i) — Al Rawdah", 50, 24.7420, 46.7935),
        signal("ksa_ruh_st_olaya1", "شارع العليا العام — تقاطع العروبة", "Olaya St & Al Urubah Signal", 24.7168, 46.6782),
        speed("ksa_ruh_st_olaya2", "شارع العليا العام — المروج / الصحافة", "Olaya St — Al Muruj / Al Sahafah", 80, 24.7795, 46.6525),
        signal("ksa_ruh_st_takh1", "شارع التخصصي — تقاطع التحلية", "Al Takhasusi St & Tahlia Signal", 24.6948, 46.6682),
        seatbelt("ksa_ruh_st_takh2", "شارع التخصصي — النخيل / المحمدية", "Al Takhasusi St — Al Nakheel", 24.7412, 46.6455),
        speed("ksa_ruh_st_urub1", "طريق العروبة — السليمانية / أم الحمام", "Al Urubah Rd — Sulimaniyah", 80, 24.7118, 46.6912),
        signal("ksa_ruh_st_kab1", "طريق الملك عبدالعزيز — تقاطع الإمام سعود", "King Abdulaziz & Imam Saud Signal", 24.7645, 46.6865),
        speed("ksa_ruh_st_imam1", "طريق الإمام عبدالله بن سعود — غرناطة / الشهداء", "Imam Abdullah Bin Saud Rd — Granada", 80, 24.7845, 46.7465),
        signal("ksa_ruh_st_yas1", "تقاطع طريق أنس بن مالك وأبو بكر الصديق", "Anas Ibn Malik & Abu Bakr Signal", 24.8258, 46.6625),
        speed("ksa_ruh_st_narj1", "طريق أبو بكر الصديق — النرجس / العارض", "Abu Bakr Al-Siddiq Rd — Al Narjis", 80, 24.8515, 46.6548),
        signal("ksa_ruh_st_salm1", "طريق الملك سلمان الفرعي — النرجس / الياسمين", "King Salman Service Rd (Al-Far'i) — Al Narjis", 24.8492, 46.6578),
        speed("ksa_ruh_st_khld1", "طريق الملك خالد الفرعي — عرقة / حطين", "King Khalid Service Rd (Al-Far'i) — Hittin", 60, 24.7565, 46.5945),
        signal("ksa_ruh_st_dir1", "شارع الأمير سطام — الدرعية", "Prince Sattam St — Diriyah", 24.7385, 46.5785),

        // Jeddah Service Roads (الفرعي) & Urban Streets / Intersections
        speed("ksa_jed_fari_mad1", "طريق المدينة الفرعي — حراء / السلامة", "Madinah Service Rd (Al-Far'i) — Al Salamah", 50, 21.5985, 39.1552),
        seatbelt("ksa_jed_fari_mad2", "طريق المدينة الفرعي — الروضة / التحلية", "Madinah Service Rd (Al-Far'i) — Al Rawdah", 21.5582, 39.1642),
        speed("ksa_jed_fari_har1", "طريق الحرمين الفرعي — الصفا / المروة", "Al Haramain Service Rd (Al-Far'i) — Al Safa", 50, 21.5842, 39.2125),
        signal("ksa_jed_st_tahl1", "شارع التحلية — تقاطع طريق الأمير سلطان", "Tahlia & Prince Sultan St Signal — Jeddah", 21.5648, 39.1415),
        speed("ksa_jed_st_sult1", "طريق الأمير سلطان — الشاطئ / المحمدية", "Prince Sultan Rd — Al Shati — Jeddah", 80, 21.6352, 39.1245),
        signal("ksa_jed_st_sari1", "شارع صاري — تقاطع طريق الملك عبدالعزيز", "Sari St & King Abdulaziz Signal — Jeddah", 21.5768, 39.1195),
        signal("ksa_jed_st_pal1", "شارع فلسطين — الحمراء / الشرفية", "Palestine St Signal — Jeddah", 21.5222, 39.1685),
        speed("ksa_jed_st_hira1", "شارع حراء — النهضة / النعيم", "Hira St — Al Nahdah — Jeddah", 70, 21.6125, 39.1422),

        // Makkah & Madinah Urban Streets & Service Roads (الفرعي)
        speed("ksa_mkh_fari_r3", "الدائري الثالث الفرعي — العزيزية مكة", "3rd Ring Service Rd (Al-Far'i) — Al Aziziyah Makkah", 50, 21.4045, 39.8742),
        signal("ksa_mkh_st_aziz1", "شارع المسجد الحرام — العزيزية مكة", "Al Aziziyah Main St Signal — Makkah", 21.4112, 39.8725),
        speed("ksa_mkh_st_shaw1", "طريق إبراهيم الجفالي — العوالي مكة", "Al Awali Arterial — Makkah", 80, 21.3518, 39.8825),
        speed("ksa_med_fari_r2", "الدائري الثاني الفرعي — المدينة المنورة", "2nd Ring Service Rd (Al-Far'i) — Madinah", 50, 24.4785, 39.6195),
        signal("ksa_med_st_quba1", "طريق قباء — المدينة المنورة", "Quba Rd Signal — Madinah", 24.4485, 39.6152),
        seatbelt("ksa_med_st_sult1", "طريق سلطانة — المدينة المنورة", "Sultana Rd — Madinah", 24.4925, 39.5895),

        // Eastern Province (Dammam / Khobar / Dhahran) Service Roads (الفرعي) & Streets
        speed("ksa_dmm_fari_kfr1", "طريق الملك فهد الفرعي — الدمام", "King Fahd Service Rd (Al-Far'i) — Dammam", 50, 26.4125, 50.0725),
        signal("ksa_dmm_st_kab1", "تقاطع طريق الخليج العربي — الشاطئ الدمام", "Gulf Rd Signal — Al Shati Dammam", 26.4565, 50.1185),
        speed("ksa_khb_fari_kf1", "طريق الملك فيصل الفرعي — الخبر", "King Faisal Service Rd (Al-Far'i) — Khobar", 50, 26.2985, 50.1945),
        signal("ksa_khb_st_khl1", "شارع الأمير تركي — الكورنيش الخبر", "Prince Turki St Signal — Khobar Corniche", 26.2945, 50.2145),
        seatbelt("ksa_dhr_st_kfupm", "طريق الملك سعود — الظهران", "King Saud Rd — Dhahran", 26.3145, 50.1485),

        // South & North Regional Highways (Abha, Khamis Mushait, Jazan, Najran, Tabuk, Yanbu, Taif)
        speed("ksa_taif_st_shaf", "طريق الشفا — الطائف", "Al Shafa Rd — Taif", 80, 21.2245, 40.3785),
        signal("ksa_taif_st_sheh", "شارع شهار — الطائف", "Shihar St Signal — Taif", 21.2565, 40.4085),
        speed("ksa_abha_s1", "طريق الملك فهد — أبها خميس مشيط", "King Fahd Rd — Abha to Khamis Mushait", 100, 18.2545, 42.6120),
        speed("ksa_abha_fari1", "طريق الملك فهد الفرعي — أبها / خميس مشيط", "King Fahd Service Rd (Al-Far'i) — Abha", 50, 18.2485, 42.5920),
        seatbelt("ksa_abha_sb1", "طريق الملك عبدالعزيز (الحزام الدائري) — أبها", "Abha Ring Road — Seatbelt & Phone", 18.2218, 42.5185),
        reckless("ksa_abha_rk1", "عقبة ضلع — أبها جازان", "Dila Escarpment — Abha–Jazan", 18.0842, 42.4418),
        seatbelt("ksa_jaz_sb1", "طريق الملك فهد — جازان", "King Fahd Rd — Jazan", 16.9065, 42.5682),
        seatbelt("ksa_naj_sb1", "طريق الملك عبدالعزيز — نجران", "King Abdulaziz Rd — Najran", 17.5582, 44.2125),
        speed("ksa_tbk_s1", "طريق الملك فهد — تبوك", "King Fahd Rd — Tabuk", 110, 28.4045, 36.5665),
        seatbelt("ksa_tbk_sb1", "طريق الملك خالد (الدائري) — تبوك", "King Khalid Ring Rd — Tabuk", 28.3920, 36.5320),
        speed("ksa_ynb_s1", "طريق الملك عبدالعزيز — ينبع الصناعية", "King Abdulaziz Rd — Yanbu Industrial", 110, 24.0225, 38.1985)
    )

    /**
     * Merged, deduplicated Saudi camera repository (345 OSM Saher nodes + 100+ verified Saudi
     * highway Speeding, Seatbelt/Phone, Reckless/Violation, and Red-Light cameras).
     * Never drops different camera kinds located on the same corridor (only dedupes identical kinds within 60m).
     */
    val allSaudiCameras: List<SaudiSpeedCamera> by lazy {
        val base = SaudiProvincesGazetteer.knownSpeedCameras
        val merged = ArrayList<SaudiSpeedCamera>(base.size + expandedHighwayCameras.size)
        merged.addAll(base)
        for (cam in expandedHighwayCameras) {
            val dupSameKind = merged.any {
                it.kind == cam.kind && GeoMath.distanceMeters(it.location, cam.location) < 60.0
            }
            if (!dupSameKind) {
                merged.add(cam)
            }
        }
        merged
    }
}
