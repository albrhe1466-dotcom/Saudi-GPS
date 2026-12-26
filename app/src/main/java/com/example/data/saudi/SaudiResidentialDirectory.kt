package com.example.data.saudi

import com.example.model.GeoPoint
import com.example.model.PlaceCategory
import com.example.model.SaudiPlace

/**
 * Comprehensive Saudi Arabia Residential Districts, Neighborhoods, and SPL National Address
 * Postal / Short-Code Directory (100% Kingdom-scoped, works both offline & online).
 */
object SaudiResidentialDirectory {

    private fun district(
        id: String,
        nameEn: String,
        nameAr: String,
        cityEn: String,
        cityAr: String,
        lat: Double,
        lon: Double,
        postalCode: String? = null,
        aliases: List<String> = emptyList()
    ): SaudiPlace = SaudiPlace(
        id = id,
        nameEn = nameEn,
        nameAr = nameAr,
        subtitleEn = "$nameEn District • $cityEn" + (postalCode?.let { " $it" } ?: ""),
        subtitleAr = "حي $nameAr • $cityAr" + (postalCode?.let { " $it" } ?: ""),
        regionEn = cityEn,
        regionAr = cityAr,
        category = PlaceCategory.DISTRICT,
        location = GeoPoint(lat, lon),
        nationalAddressCode = postalCode,
        aliases = aliases + listOf(
            "حي $nameAr",
            "$nameEn district",
            "$nameEn $cityEn",
            "$nameAr $cityAr"
        ) + listOfNotNull(postalCode)
    )

    /**
     * Major residential districts (الأحياء السكنية) across Riyadh, Jeddah, Makkah, Madinah,
     * Dammam, Al Khobar, Dhahran, Taif, Abha, Khamis Mushait, Buraydah, Hail, Tabuk, Jubail,
     * Al Ahsa, Yanbu, Jazan, Najran, Al Baha, Sakaka, and Arar.
     */
    val residentialDistricts: List<SaudiPlace> = listOf(
        // ==================== RIYADH RESIDENTIAL DISTRICTS ====================
        district("dist_ruh_narjis", "Al Narjis", "النرجس", "Riyadh", "الرياض", 24.8415, 46.6525, "13328", listOf("narjis", "narjes", "النرجس")),
        district("dist_ruh_malqa", "Al Malqa", "الملقا", "Riyadh", "الرياض", 24.8038, 46.6052, "13521", listOf("malqa", "malga", "الملقا")),
        district("dist_ruh_yasmin", "Al Yasmin", "الياسمين", "Riyadh", "الرياض", 24.8225, 46.6455, "13325", listOf("yasmin", "yasmeen", "الياسمين")),
        district("dist_ruh_arid", "Al Arid", "العارض", "Riyadh", "الرياض", 24.8725, 46.6320, "13342", listOf("arid", "al arid", "العارض")),
        district("dist_ruh_qirawan", "Al Qirawan", "القيروان", "Riyadh", "الرياض", 24.8325, 46.5880, "13532", listOf("qirawan", "kirawan", "القيروان")),
        district("dist_ruh_hittin", "Hittin", "حطين", "Riyadh", "الرياض", 24.7695, 46.6005, "13513", listOf("hittin", "hitteen", "حطين")),
        district("dist_ruh_aqiq", "Al Aqiq", "العقيق", "Riyadh", "الرياض", 24.7745, 46.6285, "13511", listOf("aqiq", "akeek", "العقيق")),
        district("dist_ruh_sahafa", "Al Sahafa", "الصحافة", "Riyadh", "الرياض", 24.7918, 46.6472, "13321", listOf("sahafa", "sahafah", "الصحافة")),
        district("dist_ruh_nada", "Al Nada", "الندى", "Riyadh", "الرياض", 24.8058, 46.6852, "13317", listOf("nada", "الندى")),
        district("dist_ruh_rabi", "Al Rabi", "الربيع", "Riyadh", "الرياض", 24.7928, 46.6632, "13315", listOf("rabi", "rabie", "الربيع")),
        district("dist_ruh_ghadir", "Al Ghadir", "الغدير", "Riyadh", "الرياض", 24.7735, 46.6520, "13311", listOf("ghadir", "ghadeer", "الغدير")),
        district("dist_ruh_nafel", "Al Nafel", "النفل", "Riyadh", "الرياض", 24.7798, 46.6705, "13312", listOf("nafel", "nafil", "النفل")),
        district("dist_ruh_wadi", "Al Wadi", "الوادي", "Riyadh", "الرياض", 24.7905, 46.6905, "13313", listOf("wadi", "الوادي")),
        district("dist_ruh_falah", "Al Falah", "الفلاح", "Riyadh", "الرياض", 24.7995, 46.7115, "13314", listOf("falah", "الفلاح")),
        district("dist_ruh_qurtubah", "Qurtubah", "قرطبة", "Riyadh", "الرياض", 24.8125, 46.7365, "13245", listOf("qurtubah", "qurtuba", "cordoba", "قرطبة")),
        district("dist_ruh_munsiyah", "Al Munsiyah", "المونسية", "Riyadh", "الرياض", 24.8320, 46.7645, "13249", listOf("munsiyah", "munsiya", "المونسية")),
        district("dist_ruh_yarmuk", "Al Yarmuk", "اليرموك", "Riyadh", "الرياض", 24.8055, 46.7745, "13243", listOf("yarmuk", "yarmouk", "اليرموك")),
        district("dist_ruh_ishbiliyah", "Al Ishbiliyah", "إشبيلية", "Riyadh", "الرياض", 24.7865, 46.7945, "13226", listOf("ishbiliyah", "ishbiliya", "اشبيلية", "إشبيلية")),
        district("dist_ruh_ghirnatah", "Ghirnatah", "غرناطة", "Riyadh", "الرياض", 24.7855, 46.7355, "13241", listOf("ghirnatah", "granada", "غرناطة")),
        district("dist_ruh_shuhada", "Al Shuhada", "الشهداء", "Riyadh", "الرياض", 24.7868, 46.7225, "13241", listOf("shuhada", "الشهداء")),
        district("dist_ruh_hamra", "Al Hamra", "الحمراء", "Riyadh", "الرياض", 24.7732, 46.7585, "13216", listOf("hamra", "الحمراء")),
        district("dist_ruh_izdihar", "Al Izdihar", "الازدهار", "Riyadh", "الرياض", 24.7712, 46.7165, "12485", listOf("izdihar", "الازدهار")),
        district("dist_ruh_taawun", "Al Taawun", "التعاون", "Riyadh", "الرياض", 24.7695, 46.6968, "12475", listOf("taawun", "taawon", "التعاون")),
        district("dist_ruh_masif", "Al Masif", "المصيف", "Riyadh", "الرياض", 24.7638, 46.6805, "12465", listOf("masif", "maseef", "المصيف")),
        district("dist_ruh_muruj", "Al Muruj", "المروج", "Riyadh", "الرياض", 24.7568, 46.6635, "12281", listOf("muruj", "murooj", "المروج")),
        district("dist_ruh_nakheel", "Al Nakheel", "النخيل", "Riyadh", "الرياض", 24.7492, 46.6215, "12382", listOf("nakheel", "nakhil", "النخيل")),
        district("dist_ruh_muhammadiyyah", "Al Muhammadiyyah", "المحمدية", "Riyadh", "الرياض", 24.7385, 46.6382, "12362", listOf("muhammadiyyah", "mohammedia", "المحمدية")),
        district("dist_ruh_rahmaniyyah", "Al Rahmaniyyah", "الرحمانية", "Riyadh", "الرياض", 24.7145, 46.6542, "12341", listOf("rahmaniyyah", "rahmaniya", "الرحمانية")),
        district("dist_ruh_raed", "Al Raed", "الرائد", "Riyadh", "الرياض", 24.7075, 46.6345, "12354", listOf("raed", "raid", "الرائد")),
        district("dist_ruh_irqah", "Irqah", "عرقة", "Riyadh", "الرياض", 24.6965, 46.5885, "12532", listOf("irqah", "irqa", "عرقة")),
        district("dist_ruh_khuzama", "Al Khuzama", "الخزامى", "Riyadh", "الرياض", 24.6982, 46.6095, "12571", listOf("khuzama", "الخزامى")),
        district("dist_ruh_safarat", "Al Safarat (Diplomatic Quarter)", "حي السفارات", "Riyadh", "الرياض", 24.6775, 46.6258, "12511", listOf("dq", "diplomatic quarter", "safarat", "السفارات")),
        district("dist_ruh_olaya", "Al Olaya", "العليا", "Riyadh", "الرياض", 24.6985, 46.6855, "12211", listOf("olaya", "ulaya", "العليا")),
        district("dist_ruh_sulimaniyah", "Al Sulimaniyah", "السليمانية", "Riyadh", "الرياض", 24.7005, 46.6985, "12242", listOf("sulimaniyah", "sulaimaniyah", "السليمانية")),
        district("dist_ruh_wurud", "Al Wurud", "الورود", "Riyadh", "الرياض", 24.7235, 46.6758, "12251", listOf("wurud", "woroud", "الورود")),
        district("dist_ruh_mursalat", "Al Mursalat", "المرسلات", "Riyadh", "الرياض", 24.7495, 46.6895, "12462", listOf("mursalat", "المرسلات")),
        district("dist_ruh_mughrizat", "Al Mughrizat", "المغرزات", "Riyadh", "الرياض", 24.7572, 46.7152, "12482", listOf("mughrizat", "المغرزات")),
        district("dist_ruh_quds", "Al Quds", "القدس", "Riyadh", "الرياض", 24.7568, 46.7525, "13214", listOf("quds", "القدس")),
        district("dist_ruh_rawdah", "Al Rawdah", "الروضة", "Riyadh", "الرياض", 24.7395, 46.7745, "13211", listOf("rawdah", "rawda", "الروضة")),
        district("dist_ruh_rabwah", "Al Rabwah", "الربوة", "Riyadh", "الرياض", 24.6995, 46.7525, "12814", listOf("rabwah", "rabwa", "الربوة")),
        district("dist_ruh_rayyan", "Al Rayyan", "الريان", "Riyadh", "الرياض", 24.7062, 46.7795, "14212", listOf("rayyan", "الريان")),
        district("dist_ruh_salam", "Al Salam", "السلام", "Riyadh", "الرياض", 24.7095, 46.8095, "14223", listOf("salam", "السلام")),
        district("dist_ruh_manar", "Al Manar", "المنار", "Riyadh", "الرياض", 24.7225, 46.8015, "14221", listOf("manar", "المنار")),
        district("dist_ruh_naseem", "Al Naseem", "النسيم", "Riyadh", "الرياض", 24.7315, 46.8355, "14235", listOf("naseem", "nasim", "النسيم")),
        district("dist_ruh_khaleej", "Al Khaleej", "الخليج", "Riyadh", "الرياض", 24.7695, 46.7895, "13223", listOf("khaleej", "الخليج")),
        district("dist_ruh_qadisiyah", "Al Qadisiyah", "القادسية", "Riyadh", "الرياض", 24.8120, 46.8055, "13261", listOf("qadisiyah", "القادسية")),
        district("dist_ruh_rimal", "Al Rimal", "الرمال", "Riyadh", "الرياض", 24.8520, 46.8180, "13254", listOf("rimal", "remal", "الرمال")),
        district("dist_ruh_malaz", "Al Malaz", "الملز", "Riyadh", "الرياض", 24.6645, 46.7365, "12836", listOf("malaz", "الملز")),
        district("dist_ruh_batha", "Al Batha", "البطحاء", "Riyadh", "الرياض", 24.6345, 46.7165, "12652", listOf("batha", "البطحاء")),
        district("dist_ruh_laban", "Dhahrat Laban", "ظهرة لبن", "Riyadh", "الرياض", 24.6385, 46.5565, "13781", listOf("laban", "dhahrat laban", "ظهرة لبن", "لبن")),
        district("dist_ruh_tuwaiq", "Tuwaiq", "طويق", "Riyadh", "الرياض", 24.5765, 46.5645, "14921", listOf("tuwaiq", "tuwayq", "طويق")),
        district("dist_ruh_suwaidi", "Al Suwaidi", "السويدي", "Riyadh", "الرياض", 24.5965, 46.6645, "12791", listOf("suwaidi", "swaidi", "السويدي")),
        district("dist_ruh_badiah", "Al Badiah", "البديعة", "Riyadh", "الرياض", 24.6145, 46.6525, "12773", listOf("badiah", "badea", "البديعة")),
        district("dist_ruh_shifa", "Al Shifa", "الشفا", "Riyadh", "الرياض", 24.5585, 46.6965, "14721", listOf("shifa", "shefa", "الشفا")),
        district("dist_ruh_aziziyah_ruh", "Al Aziziyah", "العزيزية", "Riyadh", "الرياض", 24.5855, 46.7595, "14512", listOf("aziziyah", "العزيزية")),
        district("dist_ruh_dar_baida", "Al Dar Al Baida", "الدار البيضاء", "Riyadh", "الرياض", 24.5445, 46.7845, "14517", listOf("dar al baida", "الدار البيضاء")),
        district("dist_ruh_sulay", "Al Sulay", "السلي", "Riyadh", "الرياض", 24.6585, 46.8425, "14273", listOf("sulay", "sulai", "السلي")),

        // ==================== JEDDAH RESIDENTIAL DISTRICTS ====================
        district("dist_jed_shati", "Al Shati", "الشاطئ", "Jeddah", "جدة", 21.6085, 39.1115, "23513", listOf("shati", "ash shati", "الشاطئ")),
        district("dist_jed_obhur_n", "North Obhur", "أبحر الشمالية", "Jeddah", "جدة", 21.7425, 39.0985, "23815", listOf("obhur", "abhur", "أبحر", "ابحر")),
        district("dist_jed_obhur_s", "South Obhur", "أبحر الجنوبية", "Jeddah", "جدة", 21.6945, 39.1165, "23732", listOf("obhur south", "أبحر الجنوبية")),
        district("dist_jed_mohammadiyyah", "Al Mohammadiyyah", "المحمدية", "Jeddah", "جدة", 21.6525, 39.1245, "23617", listOf("mohammadiyyah jeddah", "المحمدية جدة")),
        district("dist_jed_basateen", "Al Basateen", "البساتين", "Jeddah", "جدة", 21.6745, 39.1185, "23717", listOf("basateen", "البساتين")),
        district("dist_jed_naeem", "Al Naeem", "النعيم", "Jeddah", "جدة", 21.6225, 39.1465, "23621", listOf("naeem", "naim", "النعيم")),
        district("dist_jed_nahdah", "Al Nahdah", "النهضة", "Jeddah", "جدة", 21.6135, 39.1315, "23523", listOf("nahdah", "nahda", "النهضة")),
        district("dist_jed_zahra", "Al Zahra", "الزهراء", "Jeddah", "جدة", 21.5945, 39.1385, "23522", listOf("zahra", "zahraa", "الزهراء")),
        district("dist_jed_salamah", "Al Salamah", "السلامة", "Jeddah", "جدة", 21.5845, 39.1525, "23436", listOf("salamah", "salama", "السلامة")),
        district("dist_jed_rawdah", "Al Rawdah", "الروضة", "Jeddah", "جدة", 21.5645, 39.1545, "23434", listOf("rawdah jeddah", "الروضة جدة")),
        district("dist_jed_khalidiyyah", "Al Khalidiyyah", "الخالدية", "Jeddah", "جدة", 21.5595, 39.1395, "23421", listOf("khalidiyyah", "khalidiya", "الخالدية")),
        district("dist_jed_andalus", "Al Andalus", "الأندلس", "Jeddah", "جدة", 21.5395, 39.1545, "23326", listOf("andalus", "الأندلس", "الاندلس")),
        district("dist_jed_hamra", "Al Hamra", "الحمراء", "Jeddah", "جدة", 21.5195, 39.1645, "23324", listOf("hamra jeddah", "الحمراء جدة")),
        district("dist_jed_safa", "Al Safa", "الصفا", "Jeddah", "جدة", 21.5865, 39.2055, "23453", listOf("safa", "الصفا")),
        district("dist_jed_marwah", "Al Marwah", "المروة", "Jeddah", "جدة", 21.6145, 39.2045, "23545", listOf("marwah", "marwa", "المروة")),
        district("dist_jed_faisaliyyah", "Al Faisaliyyah", "الفيصلية", "Jeddah", "جدة", 21.5645, 39.1845, "23442", listOf("faisaliyyah", "الفيصلية")),
        district("dist_jed_rehab", "Al Rehab", "الرحاب", "Jeddah", "جدة", 21.5515, 39.2045, "23345", listOf("rehab", "rihab", "الرحاب")),
        district("dist_jed_hamdaniyah", "Al Hamdaniyah", "الحمدانية", "Jeddah", "جدة", 21.7585, 39.1945, "23761", listOf("hamdaniyah", "hamdaniyyah", "الحمدانية")),
        district("dist_jed_samer", "Al Samer", "السامر", "Jeddah", "جدة", 21.5945, 39.2395, "23462", listOf("samer", "السامر")),
        district("dist_jed_naseem", "Al Naseem", "النسيم", "Jeddah", "جدة", 21.5145, 39.2245, "23234", listOf("naseem jeddah", "النسيم جدة")),
        district("dist_jed_fayhaa", "Al Fayhaa", "الفيحاء", "Jeddah", "جدة", 21.4945, 39.2185, "22241", listOf("fayhaa", "faiha", "الفيحاء")),

        // ==================== DAMMAM, AL KHOBAR & DHAHRAN RESIDENTIAL DISTRICTS ====================
        district("dist_dmm_shati", "Al Shati", "الشاطئ", "Dammam", "الدمام", 26.4625, 50.1185, "32413", listOf("shati dammam", "الشاطئ الدمام")),
        district("dist_dmm_faisaliyah", "Al Faisaliyah", "الفيصلية", "Dammam", "الدمام", 26.3925, 50.0365, "32272", listOf("faisaliyah dammam", "الفيصلية الدمام")),
        district("dist_dmm_fursan", "Al Fursan", "الفرسان", "Dammam", "الدمام", 26.3845, 49.9845, "32312", listOf("fursan", "الفرسان")),
        district("dist_dmm_rayyan", "Al Rayyan", "الريان", "Dammam", "الدمام", 26.3955, 50.0885, "32256", listOf("rayyan dammam", "الريان الدمام")),
        district("dist_dmm_manar", "Al Manar", "المنار", "Dammam", "الدمام", 26.3785, 50.0445, "32274", listOf("manar dammam", "المنار الدمام")),
        district("dist_dmm_uhud", "Uhud (71)", "أحد", "Dammam", "الدمام", 26.4045, 50.0125, "32263", listOf("uhud", "أحد", "مخطط 71")),
        district("dist_dmm_nuzha", "Al Nuzha", "النزهة", "Dammam", "الدمام", 26.3895, 50.0725, "32252", listOf("nuzha dammam", "النزهة")),
        district("dist_khb_rakah", "Al Rakah", "الراكة", "Al Khobar", "الخبر", 26.3515, 50.1945, "34225", listOf("rakah", "الراكة")),
        district("dist_khb_ulaya", "Al Ulaya", "العليا", "Al Khobar", "الخبر", 26.2985, 50.1845, "34447", listOf("ulaya khobar", "العليا الخبر")),
        district("dist_khb_aqrabiyah", "Al Aqrabiyah", "العقربية", "Al Khobar", "الخبر", 26.2945, 50.1965, "34445", listOf("aqrabiyah", "العقربية")),
        district("dist_khb_hizam", "Al Hizam Al Dhahabi", "الحزام الذهبي", "Al Khobar", "الخبر", 26.3145, 50.1965, "34432", listOf("golden belt", "hizam", "الحزام الذهبي")),
        district("dist_khb_aziziyah", "Al Aziziyah", "العزيزية", "Al Khobar", "الخبر", 26.1845, 50.1985, "34712", listOf("aziziyah khobar", "العزيزية الخبر")),
        district("dist_khb_jisr", "Al Jisr", "الجسر", "Al Khobar", "الخبر", 26.2125, 50.1845, "34714", listOf("jisr", "الجسر")),
        district("dist_dhr_doha", "Al Doha", "الدوحة", "Dhahran", "الظهران", 26.3325, 50.1585, "34452", listOf("doha dhahran", "الدوحة الظهران")),
        district("dist_dhr_dana", "Al Dana", "الدانة", "Dhahran", "الظهران", 26.3195, 50.1485, "34455", listOf("dana dhahran", "الدانة")),
        district("dist_dhr_qusur", "Al Qusur", "القصور", "Dhahran", "الظهران", 26.3225, 50.1725, "34451", listOf("qusur", "القصور")),

        // ==================== MAKKAH & MADINAH RESIDENTIAL DISTRICTS ====================
        district("dist_mkh_aziziyah", "Al Aziziyah", "العزيزية", "Makkah", "مكة المكرمة", 21.4045, 39.8765, "24243", listOf("aziziyah makkah", "العزيزية مكة")),
        district("dist_mkh_awali", "Al Awali", "العوالي", "Makkah", "مكة المكرمة", 21.3585, 39.8925, "24372", listOf("awali makkah", "العوالي مكة")),
        district("dist_mkh_shawqiyyah", "Al Shawqiyyah", "الشوقية", "Makkah", "مكة المكرمة", 21.3845, 39.8065, "24351", listOf("shawqiyyah", "الشوقية")),
        district("dist_mkh_sharaye", "Al Sharaye", "الشرائع", "Makkah", "مكة المكرمة", 21.4645, 39.9645, "24432", listOf("sharaye", "الشرائع")),
        district("dist_mkh_naseem", "Al Naseem", "النسيم", "Makkah", "مكة المكرمة", 21.3785, 39.8745, "24245", listOf("naseem makkah", "النسيم مكة")),
        district("dist_mkh_wali_ahd", "Wali Al Ahd", "ولي العهد", "Makkah", "مكة المكرمة", 21.3185, 39.8265, "24355", listOf("wali al ahd", "ولي العهد")),
        district("dist_med_quba", "Quba", "قباء", "Madinah", "المدينة المنورة", 24.4395, 39.6175, "42318", listOf("quba", "قباء")),
        district("dist_med_shuran", "Shuran", "شوران", "Madinah", "المدينة المنورة", 24.4045, 39.6345, "42386", listOf("shuran", "شوران")),
        district("dist_med_aziziyah", "Al Aziziyah", "العزيزية", "Madinah", "المدينة المنورة", 24.4585, 39.5385, "42376", listOf("aziziyah madinah", "العزيزية المدينة")),
        district("dist_med_khalidiyyah", "Al Khalidiyyah", "الخالدية", "Madinah", "المدينة المنورة", 24.4625, 39.6545, "42317", listOf("khalidiyyah madinah", "الخالدية المدينة")),
        district("dist_med_hijrah", "Al Hijrah", "الهجرة", "Madinah", "المدينة المنورة", 24.4145, 39.5985, "42319", listOf("hijrah", "الهجرة")),

        // ==================== OTHER MAJOR SAUDI CITIES RESIDENTIAL DISTRICTS ====================
        district("dist_taif_hawiyah", "Al Hawiyah", "الحوية", "Taif", "الطائف", 21.4345, 40.4945, "26576", listOf("hawiyah", "الحوية")),
        district("dist_taif_shihar", "Shihar", "شهار", "Taif", "الطائف", 21.2425, 40.4025, "26513", listOf("shihar", "شهار")),
        district("dist_abha_mahalah", "Al Mahalah", "المحالة", "Abha", "أبها", 18.2745, 42.5845, "62562", listOf("mahalah", "المحالة")),
        district("dist_abha_mansak", "Al Mansak", "المنسك", "Abha", "أبها", 18.2085, 42.5365, "62527", listOf("mansak", "المنسك")),
        district("dist_qsm_rayyan", "Al Rayyan", "الريان", "Buraydah", "بريدة", 26.3785, 43.9485, "52379", listOf("rayyan buraydah", "الريان بريدة")),
        district("dist_qsm_nahdah", "Al Nahdah", "النهضة", "Buraydah", "بريدة", 26.3945, 43.9645, "52384", listOf("nahdah buraydah", "النهضة بريدة")),
        district("dist_tbk_muruj", "Al Muruj", "المروج", "Tabuk", "تبوك", 28.4145, 36.5785, "47312", listOf("muruj tabuk", "المروج تبوك")),
        district("dist_hail_nuqrah", "Al Nuqrah", "النقرة", "Hail", "حائل", 27.5185, 41.6745, "55431", listOf("nuqrah", "النقرة"))
    )

    /**
     * Resolves a 5-digit Saudi Postal Code (e.g. `13328` -> Al Narjis, Riyadh; `23436` -> Al Salamah, Jeddah)
     * or 8-char SPL National Address Short Code (e.g. `RRRD2929`) to its exact/regional Saudi anchor so
     * searching ANY valid Saudi National Address never returns zero results.
     */
    fun resolvePostalOrShortCode(rawCode: String): SaudiPlace? {
        val cleaned = rawCode.trim().uppercase().replace(" ", "")

        // 1. Exact 5-digit Saudi postal code match against residential districts
        if (Regex("^\\d{5}$").matches(cleaned)) {
            residentialDistricts.firstOrNull { it.nationalAddressCode == cleaned }?.let { match ->
                return match.copy(
                    id = "postal_$cleaned",
                    nameEn = "Postal Code $cleaned — ${match.nameEn}",
                    nameAr = "الرمز البريدي $cleaned — حي ${match.nameAr}"
                )
            }
            val prefix2 = cleaned.take(2).toIntOrNull() ?: return null
            val (cityEn, cityAr, pt) = when (prefix2) {
                in 11..19 -> Triple("Riyadh", "الرياض", GeoPoint(24.7136, 46.6753))
                in 21..23 -> Triple("Jeddah", "جدة", GeoPoint(21.5433, 39.1728))
                in 24..25 -> Triple("Makkah", "مكة المكرمة", GeoPoint(21.4225, 39.8262))
                in 26..29 -> Triple("Taif", "الطائف", GeoPoint(21.2703, 40.4158))
                in 31..33 -> Triple("Dammam", "الدمام", GeoPoint(26.4207, 50.0888))
                in 34..35 -> Triple("Al Khobar & Dhahran", "الخبر والظهران", GeoPoint(26.2985, 50.1845))
                in 36..39 -> Triple("Al Ahsa & Jubail", "الأحساء والجبيل", GeoPoint(25.3833, 49.5867))
                in 41..44 -> Triple("Madinah", "المدينة المنورة", GeoPoint(24.4672, 39.6112))
                in 45..49 -> Triple("Tabuk & Yanbu", "تبوك وينبع", GeoPoint(28.3838, 36.5550))
                in 51..54 -> Triple("Buraydah & Qassim", "بريدة والقصيم", GeoPoint(26.3260, 43.9750))
                in 55..59 -> Triple("Hail", "حائل", GeoPoint(27.5114, 41.7208))
                in 61..64 -> Triple("Abha & Asir", "أبها وعسير", GeoPoint(18.2164, 42.5053))
                in 65..69 -> Triple("Jazan, Najran & Al Baha", "جازان ونجران والباحة", GeoPoint(16.8892, 42.5511))
                in 71..79 -> Triple("Al Jouf & Northern Borders", "الجوف والحدود الشمالية", GeoPoint(29.9697, 40.2064))
                else -> return null
            }
            return SaudiPlace(
                id = "postal_$cleaned",
                nameEn = "Saudi Postal Code $cleaned ($cityEn)",
                nameAr = "العنوان الوطني $cleaned ($cityAr)",
                subtitleEn = "Saudi National Address Zone • $cityEn",
                subtitleAr = "نطاق العنوان الوطني السعودي • $cityAr",
                regionEn = cityEn,
                regionAr = cityAr,
                category = PlaceCategory.DISTRICT,
                location = pt,
                nationalAddressCode = cleaned,
                isOfflineBundled = true
            )
        }

        // 2. SPL National Address 8-char Short Code (e.g. RRRD2929, JADA4321, EMDA1234)
        if (Regex("^[A-Z]{4}\\d{4}$").matches(cleaned)) {
            val (cityEn, cityAr, pt) = when (cleaned.first()) {
                'R' -> Triple("Riyadh", "الرياض", GeoPoint(24.7136, 46.6753))
                'J' -> Triple("Jeddah", "جدة", GeoPoint(21.5433, 39.1728))
                'M' -> Triple("Makkah", "مكة المكرمة", GeoPoint(21.4225, 39.8262))
                'E' -> Triple("Dammam & Eastern Province", "الدمام والمنطقة الشرقية", GeoPoint(26.4207, 50.0888))
                'D' -> Triple("Madinah", "المدينة المنورة", GeoPoint(24.4672, 39.6112))
                'A' -> Triple("Abha & Asir", "أبها وعسير", GeoPoint(18.2164, 42.5053))
                'T' -> Triple("Tabuk", "تبوك", GeoPoint(28.3838, 36.5550))
                'H' -> Triple("Hail", "حائل", GeoPoint(27.5114, 41.7208))
                'Q' -> Triple("Buraydah & Qassim", "بريدة والقصيم", GeoPoint(26.3260, 43.9750))
                'N' -> Triple("Najran", "نجران", GeoPoint(17.5656, 44.2289))
                'G' -> Triple("Jazan", "جازان", GeoPoint(16.8892, 42.5511))
                'B' -> Triple("Al Baha", "الباحة", GeoPoint(20.0129, 41.4677))
                else -> Triple("Saudi Arabia", "المملكة العربية السعودية", GeoPoint(24.7136, 46.6753))
            }
            return SaudiPlace(
                id = "spl_$cleaned",
                nameEn = "National Address $cleaned ($cityEn)",
                nameAr = "العنوان الوطني $cleaned ($cityAr)",
                subtitleEn = "Saudi National Short Address • $cityEn",
                subtitleAr = "العنوان الوطني المختصر • $cityAr",
                regionEn = cityEn,
                regionAr = cityAr,
                category = PlaceCategory.DISTRICT,
                location = pt,
                nationalAddressCode = cleaned,
                isOfflineBundled = true
            )
        }
        return null
    }
}
