package com.example.data.saudi

import com.example.model.*

/**
 * Genuine WGS84 offline geospatial dataset for the Kingdom of Saudi Arabia.
 * Provides full-country outline, administrative region download packs, bilingual places across
 * all 19+ major cities, towns, villages, major Saudi malls & shopping centers, hotels, mosques,
 * hospitals, fuel stations, airports, railways, universities, and 3D architectural footprints.
 */
object SaudiAtlasData {

    val saudiBounds = BoundingBox(
        minLat = 16.20,
        maxLat = 32.30,
        minLon = 34.40,
        maxLon = 55.80
    )

    // Authentic WGS84 Saudi Arabia border & coastline polygon
    val saudiOutlinePolygon: List<GeoPoint> = listOf(
        GeoPoint(29.50, 34.95), // Gulf of Aqaba / Haql
        GeoPoint(29.18, 36.05), // Jordan border
        GeoPoint(30.40, 37.65),
        GeoPoint(31.50, 37.05),
        GeoPoint(32.15, 39.20), // Turaif / Northern border
        GeoPoint(31.20, 41.30), // Arar / Iraq border
        GeoPoint(29.95, 43.80),
        GeoPoint(29.10, 46.55), // Hafr Al-Batin / Kuwait border
        GeoPoint(28.53, 48.42), // Khafji Arabian Gulf coast
        GeoPoint(27.01, 49.65), // Jubail
        GeoPoint(26.43, 50.15), // Dammam / Al Khobar
        GeoPoint(25.60, 50.25),
        GeoPoint(24.75, 50.82), // Salwa / Qatar border
        GeoPoint(24.10, 51.58), // UAE border
        GeoPoint(22.70, 55.20), // Empty Quarter East
        GeoPoint(19.00, 52.00), // Oman border
        GeoPoint(17.45, 47.05), // Rub' al Khali / Sharurah
        GeoPoint(17.15, 44.15), // Najran South
        GeoPoint(16.40, 42.78), // Jazan / Yemen Red Sea border
        GeoPoint(18.00, 41.60), // Al Birk / Red Sea coast
        GeoPoint(19.12, 41.08), // Al Qunfudhah
        GeoPoint(20.15, 40.25), // Al Lith
        GeoPoint(21.48, 39.15), // Jeddah coast
        GeoPoint(22.80, 38.98), // Rabigh
        GeoPoint(24.08, 38.05), // Yanbu
        GeoPoint(25.05, 37.25), // Umluj
        GeoPoint(26.25, 36.45), // Al Wajh
        GeoPoint(27.35, 35.68), // Duba
        GeoPoint(28.05, 34.62), // Sharma / NEOM Red Sea
        GeoPoint(28.80, 34.82), // Magna
        GeoPoint(29.50, 34.95)
    )

    val offlineRegions: List<OfflineRegionPack> = listOf(
        OfflineRegionPack(
            id = "region_riyadh",
            nameEn = "Riyadh & Central Region",
            nameAr = "منطقة الرياض والوسطى",
            bounds = BoundingBox(23.80, 25.40, 45.80, 47.60),
            minZoom = 8, maxZoom = 12,
            estimatedSizeMb = 18.4
        ),
        OfflineRegionPack(
            id = "region_makkah_jeddah",
            nameEn = "Makkah, Jeddah & Taif",
            nameAr = "مكة المكرمة وجدة والطائف",
            bounds = BoundingBox(20.90, 22.10, 38.90, 40.80),
            minZoom = 8, maxZoom = 12,
            estimatedSizeMb = 21.2
        ),
        OfflineRegionPack(
            id = "region_madinah_yanbu",
            nameEn = "Madinah, Yanbu & AlUla",
            nameAr = "المدينة المنورة وينبع والعلا",
            bounds = BoundingBox(23.80, 27.10, 37.50, 40.20),
            minZoom = 7, maxZoom = 11,
            estimatedSizeMb = 16.5
        ),
        OfflineRegionPack(
            id = "region_eastern",
            nameEn = "Eastern Province (Dammam, Khobar, Dhahran, Jubail, Al Ahsa)",
            nameAr = "المنطقة الشرقية (الدمام، الخبر، الظهران، الجبيل، الأحساء)",
            bounds = BoundingBox(25.00, 27.20, 49.10, 50.40),
            minZoom = 8, maxZoom = 12,
            estimatedSizeMb = 19.0
        ),
        OfflineRegionPack(
            id = "region_neom_tabuk",
            nameEn = "NEOM & Tabuk North-West",
            nameAr = "نيوم ومنطقة تبوك",
            bounds = BoundingBox(27.20, 29.50, 34.60, 37.40),
            minZoom = 7, maxZoom = 11,
            estimatedSizeMb = 14.8
        ),
        OfflineRegionPack(
            id = "region_south",
            nameEn = "Asir, Abha, Jazan & Najran",
            nameAr = "عسير وأبها وجازان ونجران",
            bounds = BoundingBox(16.60, 19.00, 42.10, 44.60),
            minZoom = 7, maxZoom = 11,
            estimatedSizeMb = 17.6
        ),
        OfflineRegionPack(
            id = "region_qassim_hail",
            nameEn = "Qassim (Buraydah) & Hail",
            nameAr = "القصيم (بريدة) وحائل",
            bounds = BoundingBox(25.80, 27.90, 41.20, 44.50),
            minZoom = 7, maxZoom = 11,
            estimatedSizeMb = 13.4
        )
    )

    val allPlaces: List<SaudiPlace> = listOf(
        // === MAJOR CITIES & TOWNS ===
        SaudiPlace("city_riyadh", "Riyadh", "الرياض", "Capital City • Riyadh Region", "العاصمة • منطقة الرياض", "Riyadh", "الرياض", PlaceCategory.CITY, GeoPoint(24.7136, 46.6753), "RRRD2929", listOf("riyad", "ar riyadh", "capital")),
        SaudiPlace("city_jeddah", "Jeddah", "جدة", "Red Sea Port City • Makkah Region", "عروس البحر الأحمر • منطقة مكة", "Makkah", "مكة المكرمة", PlaceCategory.CITY, GeoPoint(21.4858, 39.1925), "JEDA4110", listOf("jiddah", "jidda")),
        SaudiPlace("city_makkah", "Makkah", "مكة المكرمة", "Holy City • Makkah Region", "العاصمة المقدسة • منطقة مكة", "Makkah", "مكة المكرمة", PlaceCategory.CITY, GeoPoint(21.4225, 39.8262), "MKKH2423", listOf("mecca", "makka", "makkah al mukarramah")),
        SaudiPlace("city_madinah", "Madinah", "المدينة المنورة", "Holy City • Madinah Region", "طيبة الطيبة • منطقة المدينة", "Madinah", "المدينة المنورة", PlaceCategory.CITY, GeoPoint(24.4672, 39.6112), "DMAD4231", listOf("medina", "al madinah", "madina")),
        SaudiPlace("city_dammam", "Dammam", "الدمام", "Capital of Eastern Province", "حاضرة المنطقة الشرقية", "Eastern Province", "المنطقة الشرقية", PlaceCategory.CITY, GeoPoint(26.4207, 50.0888), "EDMM3141", listOf("ad dammam")),
        SaudiPlace("city_khobar", "Al Khobar", "الخبر", "Coastal City • Eastern Province", "مدينة ساحلية • المنطقة الشرقية", "Eastern Province", "المنطقة الشرقية", PlaceCategory.CITY, GeoPoint(26.2172, 50.1971), "EKHB3442", listOf("khobar", "alkhobar")),
        SaudiPlace("city_dhahran", "Dhahran", "الظهران", "Energy & Tech Hub • Eastern Province", "مركز الطاقة والتقنية • الشرقية", "Eastern Province", "المنطقة الشرقية", PlaceCategory.CITY, GeoPoint(26.2361, 50.0393), "EDHR3126", listOf("az zahran")),
        SaudiPlace("city_taif", "Taif", "الطائف", "Mountain Resort City • Makkah Region", "مدينة الورد والمصايف • مكة", "Makkah", "مكة المكرمة", PlaceCategory.CITY, GeoPoint(21.2703, 40.4158), "MTTF2651", listOf("at taif", "al taif")),
        SaudiPlace("city_abha", "Abha", "أبها", "Highland Capital • Asir Region", "عاصمة عسير الجبلية", "Asir", "عسير", PlaceCategory.CITY, GeoPoint(18.2164, 42.5053), "AABH6252", listOf("asir")),
        SaudiPlace("city_tabuk", "Tabuk", "تبوك", "Northern Gateway • Tabuk Region", "بوابة الشمال • منطقة تبوك", "Tabuk", "تبوك", PlaceCategory.CITY, GeoPoint(28.3838, 36.5550), "TTBK4731", listOf("tabouk")),
        SaudiPlace("city_hail", "Hail", "حائل", "Mountain Heritage City • Hail Region", "عروس الشمال • منطقة حائل", "Hail", "حائل", PlaceCategory.CITY, GeoPoint(27.5114, 41.7208), "HHAL5542", listOf("ha'il")),
        SaudiPlace("city_buraydah", "Buraydah", "بريدة", "Regional Capital • Al-Qassim", "عاصمة منطقة القصيم", "Al-Qassim", "القصيم", PlaceCategory.CITY, GeoPoint(26.3260, 43.9750), "QBRD5234", listOf("buraidah", "qassim")),
        SaudiPlace("city_jazan", "Jazan", "جازان", "Southern Red Sea Port • Jazan Region", "لؤلؤة الجنوب • منطقة جازان", "Jazan", "جازان", PlaceCategory.CITY, GeoPoint(16.8892, 42.5511), "AJZN8272", listOf("jizan", "gizan")),
        SaudiPlace("city_najran", "Najran", "نجران", "Historic Oasis City • Najran Region", "مدينة الواحة والتاريخ • نجران", "Najran", "نجران", PlaceCategory.CITY, GeoPoint(17.5656, 44.2289), "NNJR6624", listOf("najran")),
        SaudiPlace("city_alahsa", "Al Ahsa (Hofuf)", "الأحساء (الهفوف)", "UNESCO Oasis • Eastern Province", "أكبر واحة نخيل • الشرقية", "Eastern Province", "المنطقة الشرقية", PlaceCategory.CITY, GeoPoint(25.3800, 49.5888), "EAHS3636", listOf("hofuf", "al hasa", "al-ahsa")),
        SaudiPlace("city_jubail", "Jubail", "الجبيل", "Industrial & Coastal City • Eastern Province", "الجبيل الصناعية والبلد • الشرقية", "Eastern Province", "المنطقة الشرقية", PlaceCategory.CITY, GeoPoint(27.0174, 49.6225), "EJBL3551", listOf("al jubail")),
        SaudiPlace("city_yanbu", "Yanbu", "ينبع", "Red Sea Industrial & Diving Port", "ينبع البحر والصناعية • المدينة", "Madinah", "المدينة المنورة", PlaceCategory.CITY, GeoPoint(24.0895, 38.0618), "DYNB4642", listOf("yanbu al bahr")),
        SaudiPlace("city_alula", "AlUla", "العلا", "Ancient Sandstone Oasis • Madinah Region", "متحف حي للتراث • منطقة المدينة", "Madinah", "المدينة المنورة", PlaceCategory.CITY, GeoPoint(26.6084, 37.9232), "DULA4351", listOf("al ula", "al-ula", "hegra")),
        SaudiPlace("city_neom", "NEOM (Sharma / The Line)", "نيوم (شرما / ذا لاين)", "Future Region • Tabuk Coast", "منطقة المستقبل • ساحل تبوك", "Tabuk", "تبوك", PlaceCategory.CITY, GeoPoint(28.0871, 35.1972), "TNEM4964", listOf("the line", "oxagon", "trojena", "sindalah", "sharma")),

        // Additional Saudi towns, rural hubs & desert settlements
        SaudiPlace("town_diriyah", "Diriyah", "الدرعية", "Historic Birthplace • Riyadh", "الدرعية التاريخية • الرياض", "Riyadh", "الرياض", PlaceCategory.CITY, GeoPoint(24.7341, 46.5753), "RDRY1371", listOf("ad diriyah", "at turaif")),
        SaudiPlace("town_alkharj", "Al-Kharj", "الخرج", "Agricultural Hub • South Riyadh", "محافظة الخرج • منطقة الرياض", "Riyadh", "الرياض", PlaceCategory.CITY, GeoPoint(24.1556, 47.3346), "RKRJ1627", listOf("kharj")),
        SaudiPlace("town_unaizah", "Unaizah", "عنيزة", "Oasis Town • Al-Qassim", "باريس نجد • منطقة القصيم", "Al-Qassim", "القصيم", PlaceCategory.CITY, GeoPoint(26.0844, 43.9935), "QUNZ5621", listOf("onaizah")),
        SaudiPlace("town_albaha", "Al-Baha", "الباحة", "Sarawat Mountain City", "مدينة الضباب • منطقة الباحة", "Al-Baha", "الباحة", PlaceCategory.CITY, GeoPoint(20.0129, 41.4677), "ABHA6552", listOf("baha")),
        SaudiPlace("town_sakaka", "Sakaka", "سكاكا", "Capital of Al-Jouf Region", "عاصمة منطقة الجوف", "Al-Jouf", "الجوف", PlaceCategory.CITY, GeoPoint(29.9697, 40.2064), "TSKK7234", listOf("al jouf", "jouf")),
        SaudiPlace("town_arar", "Arar", "عرعر", "Northern Borders Capital", "عاصمة الحدود الشمالية", "Northern Borders", "الحدود الشمالية", PlaceCategory.CITY, GeoPoint(30.9753, 41.0381), "TARR7331", listOf("northern borders")),
        SaudiPlace("town_khamis", "Khamis Mushait", "خميس مشيط", "Commercial Hub • Asir", "خميس مشيط • منطقة عسير", "Asir", "عسير", PlaceCategory.CITY, GeoPoint(18.3000, 42.7333), "AKHM6243", listOf("khamis")),
        SaudiPlace("town_hafr", "Hafr Al-Batin", "حفر الباطن", "North-East Crossroads • Eastern Province", "حفر الباطن • الشرقية", "Eastern Province", "المنطقة الشرقية", PlaceCategory.CITY, GeoPoint(28.4328, 45.9708), "EHFB3991", listOf("hafr")),
        SaudiPlace("town_umluj", "Umluj", "أملج", "Red Sea Archipelago • Tabuk", "جزر أملج • البحر الأحمر", "Tabuk", "تبوك", PlaceCategory.CITY, GeoPoint(25.0213, 37.2685), "TUML4832", listOf("red sea")),
        SaudiPlace("town_wadi_dawasir", "Wadi Al-Dawasir", "وادي الدواسر", "Desert Highway Oasis • South Riyadh", "واحة الصحراء • جنوب الرياض", "Riyadh", "الرياض", PlaceCategory.CITY, GeoPoint(20.4646, 44.7830), "RWAD1861", listOf("dawasir")),
        SaudiPlace("town_sharurah", "Sharurah", "شرورة", "Empty Quarter Gateway • Najran", "عروس الربع الخالي • نجران", "Najran", "نجران", PlaceCategory.CITY, GeoPoint(17.4840, 47.1100), "NSHR6834", listOf("rub al khali")),
        SaudiPlace("town_qatif", "Qatif", "القطيف", "Coastal Oasis • Eastern Province", "واحة القطيف • الشرقية", "Eastern Province", "المنطقة الشرقية", PlaceCategory.CITY, GeoPoint(26.5654, 50.0089), "EQTF3263", listOf("al qatif")),
        SaudiPlace("town_rabigh", "Rabigh", "رابغ", "Red Sea Coastal Town • Makkah", "مدينة رابغ الساحلية • مكة", "Makkah", "مكة المكرمة", PlaceCategory.CITY, GeoPoint(22.7986, 39.0349), "JRBG2572", listOf("kaec")),

        // === DISTRICTS & NEIGHBOURHOODS ===
        SaudiPlace("dist_olaya", "Al Olaya District", "حي العليا", "Central Business District • Riyadh", "المركز التجاري • الرياض", "Riyadh", "الرياض", PlaceCategory.DISTRICT, GeoPoint(24.6949, 46.6852), "ROLY1221", listOf("tahlia", "king fahd road")),
        SaudiPlace("dist_kafd", "KAFD (Al Aqeeq)", "مركز الملك عبدالله المالي (العقيق)", "Financial District • North Riyadh", "الحي المالي • شمال الرياض", "Riyadh", "الرياض", PlaceCategory.DISTRICT, GeoPoint(24.7648, 46.6410), "RKAF1351", listOf("king abdullah financial district", "aqeeq")),
        SaudiPlace("dist_albalad", "Al-Balad Historic District", "حي البلد التاريخي", "UNESCO Old Jeddah", "جدة التاريخية • اليونسكو", "Makkah", "مكة المكرمة", PlaceCategory.DISTRICT, GeoPoint(21.4844, 39.1869), "JBLD2223", listOf("old jeddah", "balad")),
        SaudiPlace("dist_alhamra", "Al Hamra & Corniche", "حي الحمراء والكورنيش", "Waterfront District • Jeddah", "الواجهة البحرية • جدة", "Makkah", "مكة المكرمة", PlaceCategory.DISTRICT, GeoPoint(21.5228, 39.1614), "JHAM2332", listOf("jeddah corniche")),
        SaudiPlace("dist_alaziziyah", "Al Aziziyah District", "حي العزيزية", "Major District • Makkah", "حي العزيزية • مكة المكرمة", "Makkah", "مكة المكرمة", PlaceCategory.DISTRICT, GeoPoint(21.4048, 39.8780), "MAZZ2424", listOf("aziziyah")),
        SaudiPlace("dist_alulaya_khobar", "Al Ulaya District", "حي العليا الخبر", "Central Commercial • Al Khobar", "المنطقة التجارية • الخبر", "Eastern Province", "المنطقة الشرقية", PlaceCategory.DISTRICT, GeoPoint(26.2921, 50.1818), "EKHU3444", listOf("khobar olaya")),

        // === SAUDI MALLS & SHOPPING CENTERS (Offline Tappable Map Icons!) ===
        SaudiPlace("tour_kingdom_tower", "Kingdom Centre Mall", "مول برج المملكة", "Al Olaya • Luxury Shopping & Sky Bridge", "العليا • تسوق فاخر وجسر المشاهدة", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.7113, 46.6744), "RKCT1221", listOf("al mamlaka", "kingdom mall", "مول المملكة")),
        SaudiPlace("mall_faisaliyah", "Al Faisaliyah Mall", "الفيصلية مول", "King Fahd Rd • Al Olaya, Riyadh", "طريق الملك فهد • العليا، الرياض", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.6905, 46.6853), "RFSM1221", listOf("faisaliyah", "mode mall", "مول الفيصلية")),
        SaudiPlace("mall_panorama", "Panorama Mall", "بانوراما مول", "Tahlia & Takhassusi St • Riyadh", "شارع التحلية والتخصصي • الرياض", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.6924, 46.6705), "RPNM1231", listOf("panorama", "tahlia mall", "بانوراما")),
        SaudiPlace("mall_centria", "Centria Mall", "سنتريا مول", "Olaya & Tahlia St • Riyadh", "شارع العليا والتحلية • الرياض", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.6970, 46.6838), "RCNM1221", listOf("centria", "سنتريا")),
        SaudiPlace("mall_riyadh_park", "Riyadh Park Mall", "الرياض بارك مول", "Northern Ring Rd • Riyadh", "الدائري الشمالي • الرياض", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.7562, 46.6302), "RRPK1351", listOf("riyadh park", "بارك مول")),
        SaudiPlace("mall_nakheel_riyadh", "Al Nakheel Mall Riyadh", "النخيل مول الرياض", "Al Mughrizat • Exit 9, Riyadh", "المغرزات • مخرج 9، الرياض", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.7681, 46.7145), "RNKM1248", listOf("nakheel mall", "النخيل مول")),
        SaudiPlace("mall_granada", "Granada Mall", "غرناطة مول", "Eastern Ring Rd • Riyadh", "الدائري الشرقي • الرياض", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.7811, 46.7302), "RGRN1324", listOf("granada center", "غرناطة")),
        SaudiPlace("mall_riyadh_gallery", "Riyadh Gallery Mall", "الرياض جاليري مول", "King Fahd Rd • Al Muruj, Riyadh", "طريق الملك فهد • المروج، الرياض", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.7438, 46.6584), "RRGM1226", listOf("riyadh gallery", "جاليري")),
        SaudiPlace("mall_hayat", "Hayat Mall", "حياة مول", "King Abdulaziz Rd • Riyadh", "طريق الملك عبدالعزيز • الرياض", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.7431, 46.6801), "RHYM1227", listOf("hayat mall", "حياة مول")),
        SaudiPlace("mall_park_avenue", "Park Avenue Mall", "بارك أفنيو مول", "Qurtubah • North East Riyadh", "قرطبة • شمال شرق الرياض", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.8235, 46.7310), "RPAV1324", listOf("park avenue", "بارك افنيو")),
        SaudiPlace("mall_roshn_front", "ROSHN Front (Riyadh Front)", "واجهة روشن (واجهة الرياض)", "Airport Rd • Qurtubah, Riyadh", "طريق المطار • قرطبة، الرياض", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.8414, 46.7333), "RRSH1341", listOf("roshn front", "roshin front", "riyadh front", "riyadh front mall", "roshn", "واجهة روشن", "واجهة الرياض", "واجهه روشن", "واجهه الرياض", "روشن فرونت")),
        SaudiPlace("tour_roshn_front_expo", "Riyadh Front Exhibition & Convention Center", "معرض ومؤتمرات واجهة روشن الرياض", "Airport Rd • Riyadh Front", "طريق المطار • واجهة الرياض", "Riyadh", "الرياض", PlaceCategory.TOURISM, GeoPoint(24.8350, 46.7303), "RRFX1341", listOf("roshn front expo", "riyadh front expo", "معرض واجهة الرياض", "واجهة روشن للمعارض")),
        SaudiPlace("tour_boulevard_city", "Boulevard Riyadh City", "بوليفارد رياض سيتي", "Hittin • Prince Turki I Rd, Riyadh", "حطين • طريق الأمير تركي الأول، الرياض", "Riyadh", "الرياض", PlaceCategory.TOURISM, GeoPoint(24.7662, 46.6038), "RBLV1351", listOf("boulevard city", "blvd riyadh", "بوليفارد سيتي", "البوليفارد")),
        SaudiPlace("tour_boulevard_world", "Boulevard World Riyadh", "بوليفارد وورلد الرياض", "Hittin • North Riyadh", "حطين • شمال الرياض", "Riyadh", "الرياض", PlaceCategory.TOURISM, GeoPoint(24.7692, 46.6052), "RBLW1351", listOf("boulevard world", "blvd world", "بوليفارد وورلد")),
        SaudiPlace("tour_bujairi_terrace", "Bujairi Terrace — Diriyah", "مطل البجيري — الدرعية", "At-Turaif • Diriyah, Riyadh", "الطريف • الدرعية، الرياض", "Riyadh", "الرياض", PlaceCategory.TOURISM, GeoPoint(24.7364, 46.5754), "RBUJ1371", listOf("bujairi terrace", "al bujairi", "البجيري", "مطل البجيري", "الدرعية")),
        SaudiPlace("mall_u_walk_riyadh", "U Walk Riyadh", "يو ووك الرياض", "Prince Turki I Rd • Al Nakheel, Riyadh", "طريق الأمير تركي الأول • النخيل، الرياض", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.7422, 46.6285), "RUWK1238", listOf("u walk", "uwalk", "يو ووك")),
        SaudiPlace("mall_the_zone_riyadh", "The Zone Riyadh", "ذا زون الرياض", "Al Takhassusi Rd • Al Mohammadiyyah, Riyadh", "طريق التخصصي • المحمدية، الرياض", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.7405, 46.6525), "RZON1236", listOf("the zone", "ذا زون")),
        SaudiPlace("mall_panorama_riyadh", "Panorama Mall Riyadh", "بانوراما مول الرياض", "Al Takhassusi & Tahlia St • Riyadh", "التخصصي والتحلية • الرياض", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.6919, 46.6808), "RPNM1233", listOf("panorama mall", "بانوراما مول")),
        SaudiPlace("mall_solitaire_riyadh", "Solitaire Riyadh", "سوليتير الرياض", "King Abdulaziz Rd • Al Sahafah, Riyadh", "طريق الملك عبدالعزيز • الصحافة، الرياض", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.7918, 46.6318), "RSLT1331", listOf("solitaire", "سوليتير")),
        SaudiPlace("mall_the_view_riyadh", "The View Mall Riyadh", "ذا فيو مول الرياض", "King Abdulaziz Rd • Al Wizarat, Riyadh", "طريق الملك عبدالعزيز • الرياض", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.7352, 46.6952), "RVWM1244", listOf("the view mall", "ذا فيو")),
        SaudiPlace("mall_via_riyadh", "VIA Riyadh", "فيا الرياض", "Al Hada • Luxury Dining & Shopping", "الهدا • تسوق ومطاعم فاخرة", "Riyadh", "الرياض", PlaceCategory.MALL, GeoPoint(24.6697, 46.6347), "RVIA1291", listOf("via riyadh", "فيا")),
        SaudiPlace("tour_roshn_waterfront_jeddah", "ROSHN Waterfront — Jeddah", "واجهة روشن البحرية — جدة", "Corniche Rd • North Jeddah", "طريق الكورنيش • شمال جدة", "Makkah", "مكة المكرمة", PlaceCategory.TOURISM, GeoPoint(21.6020, 39.1072), "JRWF2361", listOf("roshn waterfront", "jeddah waterfront", "واجهة جدة البحرية", "واجهة روشن البحرية")),
        SaudiPlace("tour_jeddah_yacht_club", "Jeddah Yacht Club & Marina", "نادي جدة لليخوت والمارينا", "Corniche Rd • Al Shati, Jeddah", "طريق الكورنيش • الشاطئ، جدة", "Makkah", "مكة المكرمة", PlaceCategory.TOURISM, GeoPoint(21.6085, 39.1045), "JJYC2361", listOf("jeddah yacht club", "نادي اليخوت جدة")),
        SaudiPlace("tour_ithra_dhahran", "Ithra — King Abdulaziz Center for World Culture", "إثراء — مركز الملك عبدالعزيز الثقافي العالمي", "Ring Rd • Dhahran, Eastern Province", "الظهران • المنطقة الشرقية", "Eastern Province", "المنطقة الشرقية", PlaceCategory.TOURISM, GeoPoint(26.3358, 50.1208), "EITH3131", listOf("ithra", "إثراء", "اثراء", "مركز اثراء")),
        SaudiPlace("tour_ajdan_walk_khobar", "Ajdan Walk — Al Khobar Corniche", "أجدان ووك — كورنيش الخبر", "Prince Turki St • Al Khobar", "شارع الأمير تركي • الخبر", "Eastern Province", "المنطقة الشرقية", PlaceCategory.TOURISM, GeoPoint(26.2908, 50.2196), "EAJD3441", listOf("ajdan walk", "أجدان ووك", "اجدان ووك", "كورنيش الخبر")),
        SaudiPlace("tour_maraya_alula", "Maraya — AlUla", "قاعة مرايا — العلا", "Ashar Valley • AlUla", "وادي عشار • العلا", "Madinah", "المدينة المنورة", PlaceCategory.TOURISM, GeoPoint(26.7875, 37.9592), "DMAR4351", listOf("maraya", "مرايا العلا", "قاعة مرايا")),
        SaudiPlace("mall_redsea", "Red Sea Mall", "رد سي مول", "King Abdulaziz Rd • Jeddah", "طريق الملك عبدالعزيز • جدة", "Makkah", "مكة المكرمة", PlaceCategory.MALL, GeoPoint(21.6275, 39.1112), "JRSM2361", listOf("jeddah mall", "رد سي")),
        SaudiPlace("mall_arabia_jeddah", "Mall of Arabia", "مجمع العرب جدة", "Madinah Rd • North Jeddah", "طريق المدينة • شمال جدة", "Makkah", "مكة المكرمة", PlaceCategory.MALL, GeoPoint(21.6326, 39.1560), "JMOA2352", listOf("mall of arabia", "مجمع العرب")),
        SaudiPlace("mall_stars_avenue", "Stars Avenue Mall", "ستارز أفنيو مول", "King Abdulaziz Rd • Al Zahra, Jeddah", "طريق الملك عبدالعزيز • الزهراء، جدة", "Makkah", "مكة المكرمة", PlaceCategory.MALL, GeoPoint(21.5720, 39.1286), "JSTA2352", listOf("stars avenue", "ستارز")),
        SaudiPlace("mall_salam_jeddah", "Al Salaam Mall Jeddah", "السلام مول جدة", "Prince Majid Rd • Jeddah", "طريق الأمير ماجد • جدة", "Makkah", "مكة المكرمة", PlaceCategory.MALL, GeoPoint(21.5082, 39.2191), "JSLM2224", listOf("salaam mall", "السلام مول")),
        SaudiPlace("mall_makkah", "Makkah Mall", "مكة مول", "King Abdullah Rd • Al Aziziyah, Makkah", "طريق الملك عبدالله • العزيزية، مكة", "Makkah", "مكة المكرمة", PlaceCategory.MALL, GeoPoint(21.3892, 39.8808), "MMKM2424", listOf("makkah mall", "مكة مول")),
        SaudiPlace("mall_alnoor_madinah", "Al Noor Mall Madinah", "النور مول المدينة", "King Abdullah Branch Rd • Madinah", "طريق الملك عبدالله • المدينة المنورة", "Madinah", "المدينة المنورة", PlaceCategory.MALL, GeoPoint(24.4962, 39.5960), "DNRM4233", listOf("al noor mall", "النور مول")),
        SaudiPlace("mall_dhahran", "Mall of Dhahran", "الظهران مول", "King Saud Rd • Dhahran", "طريق الملك سعود • الظهران", "Eastern Province", "المنطقة الشرقية", PlaceCategory.MALL, GeoPoint(26.3046, 50.1707), "EDHM3445", listOf("dhahran mall", "الظهران مول")),
        SaudiPlace("mall_rashid_khobar", "Al Rashid Mall Khobar", "الراشد مول الخبر", "Al Ulaya • Al Khobar", "حي العليا • الخبر", "Eastern Province", "المنطقة الشرقية", PlaceCategory.MALL, GeoPoint(26.2896, 50.1768), "ERHM3444", listOf("rashid mall", "الراشد مول")),
        SaudiPlace("mall_nakheel_dammam", "Al Nakheel Mall Dammam", "النخيل مول الدمام", "King Fahd Rd • Dammam", "طريق الملك فهد • الدمام", "Eastern Province", "المنطقة الشرقية", PlaceCategory.MALL, GeoPoint(26.3924, 50.0445), "ENKD3225", listOf("nakheel dammam", "النخيل الدمام")),
        SaudiPlace("mall_jouri_taif", "Jouri Mall Taif", "جوري مول الطائف", "Khalid Bin Al Walid Rd • Taif", "طريق خالد بن الوليد • الطائف", "Makkah", "مكة المكرمة", PlaceCategory.MALL, GeoPoint(21.2810, 40.4220), "MJRM2652", listOf("jouri mall", "جوري مول")),
        SaudiPlace("mall_asir_abha", "Asir Mall Abha", "عسير مول أبها", "King Fahd Rd • Abha", "طريق الملك فهد • أبها", "Asir", "عسير", PlaceCategory.MALL, GeoPoint(18.2348, 42.5812), "AASM6254", listOf("asir mall", "عسير مول")),
        SaudiPlace("mall_tabuk_park", "Tabuk Park Mall", "تبوك بارك مول", "King Faisal Rd • Tabuk", "طريق الملك فيصل • تبوك", "Tabuk", "تبوك", PlaceCategory.MALL, GeoPoint(28.4148, 36.5295), "TTPM4733", listOf("tabuk park", "تبوك بارك")),
        SaudiPlace("mall_othaim_hail", "Al Othaim Mall Hail", "العثيم مول حائل", "King Saud Rd • Hail", "طريق الملك سعود • حائل", "Hail", "حائل", PlaceCategory.MALL, GeoPoint(27.4950, 41.7030), "HOTH5542", listOf("othaim hail", "العثيم")),
        SaudiPlace("mall_nakheel_buraydah", "Al Nakheel Plaza Buraydah", "النخيل بلازا بريدة", "King Othman Rd • Buraydah", "طريق الملك عثمان • بريدة", "Al-Qassim", "القصيم", PlaceCategory.MALL, GeoPoint(26.3645, 43.9522), "QNKP5235", listOf("nakheel buraydah", "النخيل بلازا")),
        SaudiPlace("mall_kadi_jazan", "Kadi Mall Jazan", "كادي مول جازان", "Corniche Rd • Jazan", "طريق الكورنيش • جازان", "Jazan", "جازان", PlaceCategory.MALL, GeoPoint(16.8988, 42.5480), "AKDM8272", listOf("kadi mall", "كادي مول")),
        SaudiPlace("mall_alahsa", "Al Ahsa Mall", "الأحساء مول", "King Abdullah Rd • Hofuf", "طريق الملك عبدالله • الهفوف", "Eastern Province", "المنطقة الشرقية", PlaceCategory.MALL, GeoPoint(25.3446, 49.5785), "EAHM3637", listOf("ahsa mall", "الاحساء مول")),

        // === SAUDI HOTELS (Offline Tappable Map Icons!) ===
        SaudiPlace("hotel_fourseasons_riyadh", "Four Seasons Hotel Riyadh", "فندق فورسيزونز الرياض", "Kingdom Centre • Al Olaya, Riyadh", "برج المملكة • العليا، الرياض", "Riyadh", "الرياض", PlaceCategory.HOTEL, GeoPoint(24.7118, 46.6748), "RFSH1221", listOf("four seasons", "فورسيزونز")),
        SaudiPlace("hotel_narcissus_riyadh", "Narcissus Hotel & Spa Riyadh", "فندق نارسس الرياض", "Olaya & Tahlia St • Riyadh", "شارع العليا والتحلية • الرياض", "Riyadh", "الرياض", PlaceCategory.HOTEL, GeoPoint(24.6982, 46.6844), "RNRC1221", listOf("narcissus", "نارسس")),
        SaudiPlace("hotel_hyatt_olaya", "Hyatt Regency Riyadh Olaya", "فندق حياة ريجنسي الرياض العليا", "Olaya St • Central Riyadh", "شارع العليا • وسط الرياض", "Riyadh", "الرياض", PlaceCategory.HOTEL, GeoPoint(24.7024, 46.6815), "RHYT1221", listOf("hyatt regency", "حياة ريجنسي")),
        SaudiPlace("hotel_mandarin_faisaliyah", "Mandarin Oriental Al Faisaliah", "فندق ماندارين أورينتال الفيصلية", "King Fahd Rd • Al Olaya, Riyadh", "طريق الملك فهد • العليا، الرياض", "Riyadh", "الرياض", PlaceCategory.HOTEL, GeoPoint(24.6901, 46.6847), "RMOF1221", listOf("mandarin oriental", "فندق الفيصلية")),
        SaudiPlace("hotel_ritz_riyadh", "The Ritz-Carlton Riyadh", "فندق الريتز كارلتون الرياض", "Al Hada • Makkah Rd", "الهدا • طريق مكة المكرمة", "Riyadh", "الرياض", PlaceCategory.HOTEL, GeoPoint(24.6660, 46.6305), "RRTZ1291", listOf("ritz carlton", "الريتز")),
        SaudiPlace("hotel_fairmont_riyadh", "Fairmont Riyadh", "فندق فيرمونت الرياض", "Business Gate • Qurtubah, Riyadh", "بوابة الأعمال • قرطبة، الرياض", "Riyadh", "الرياض", PlaceCategory.HOTEL, GeoPoint(24.8105, 46.7361), "RFRM1324", listOf("fairmont riyadh", "فيرمونت")),
        SaudiPlace("hotel_clock_tower", "Fairmont Makkah Clock Royal Tower", "فندق فيرمونت ساعة مكة الملكي", "Abraj Al Bait • Makkah", "أبراج البيت • مكة المكرمة", "Makkah", "مكة المكرمة", PlaceCategory.HOTEL, GeoPoint(21.4187, 39.8261), "MCKT2423", listOf("clock tower", "abraj al bait", "ساعة مكة")),
        SaudiPlace("hotel_swissotel_makkah", "Swissôtel Al Maqam Makkah", "فندق سويس أوتيل المقام مكة", "Abraj Al Bait • Haram View", "أبراج البيت • إطلالة الحرم", "Makkah", "مكة المكرمة", PlaceCategory.HOTEL, GeoPoint(21.4182, 39.8253), "MSWS2423", listOf("swissotel", "سويس اوتيل")),
        SaudiPlace("hotel_oberoi_madinah", "The Oberoi Madinah", "فندق أوبروي المدينة المنورة", "Northern Central Area • Haram Steps", "المنطقة المركزية • خطوات للحرم النبوي", "Madinah", "المدينة المنورة", PlaceCategory.HOTEL, GeoPoint(24.4706, 39.6104), "DOBR4231", listOf("oberoi", "أوبروي")),
        SaudiPlace("hotel_shangrila_jeddah", "Shangri-La Jeddah", "فندق شانغريلا جدة", "Corniche Rd • Al Shati, Jeddah", "طريق الكورنيش • الشاطئ، جدة", "Makkah", "مكة المكرمة", PlaceCategory.HOTEL, GeoPoint(21.6085, 39.1088), "JSHG2361", listOf("shangri la", "شانغريلا")),
        SaudiPlace("hotel_waldorf_jeddah", "Waldorf Astoria Jeddah — Qasr Al Sharq", "فندق والدورف أستوريا قصر الشرق جدة", "North Corniche • Jeddah", "الكورنيش الشمالي • جدة", "Makkah", "مكة المكرمة", PlaceCategory.HOTEL, GeoPoint(21.5945, 39.1095), "JWLD2361", listOf("waldorf", "قصر الشرق")),
        SaudiPlace("hotel_kempinski_khobar", "Kempinski Al Othman Hotel Khobar", "فندق كمبينسكي العثمان الخبر", "King Saud Rd • Al Khobar", "طريق الملك سعود • الخبر", "Eastern Province", "المنطقة الشرقية", PlaceCategory.HOTEL, GeoPoint(26.3292, 50.1846), "EKMP3445", listOf("kempinski", "كمبينسكي")),
        SaudiPlace("hotel_sheraton_dammam", "Sheraton Dammam Hotel", "فندق شيراتون الدمام", "1st St • Al Mazruiyah, Dammam", "الشارع الأول • المزروعية، الدمام", "Eastern Province", "المنطقة الشرقية", PlaceCategory.HOTEL, GeoPoint(26.4408, 50.1195), "ESHR3241", listOf("sheraton", "شيراتون")),
        SaudiPlace("hotel_abha_palace", "Abha Palace Hotel", "فندق قصر أبها", "Lake Sadd • Abha", "بحيرة السد • أبها", "Asir", "عسير", PlaceCategory.HOTEL, GeoPoint(18.2102, 42.4906), "AAPH6252", listOf("abha palace", "قصر أبها")),
        SaudiPlace("hotel_banyan_alula", "Banyan Tree AlUla", "منتجع بانيان تري العلا", "Ashar Valley • AlUla", "وادي عشار • العلا", "Madinah", "المدينة المنورة", PlaceCategory.HOTEL, GeoPoint(26.6860, 37.9695), "DBNY4351", listOf("banyan tree", "بانيان تري")),

        // === MOSQUES ===
        SaudiPlace("mosq_haram", "Al-Masjid al-Haram (Grand Mosque)", "المسجد الحرام", "The Holy Kaaba • Makkah", "الكعبة المشرفة • مكة المكرمة", "Makkah", "مكة المكرمة", PlaceCategory.MOSQUE, GeoPoint(21.4225, 39.8262), "MHRM2423", listOf("kaaba", "haram", "grand mosque")),
        SaudiPlace("mosq_nabawi", "Al-Masjid an-Nabawi (Prophet's Mosque)", "المسجد النبوي الشريف", "Central Madinah", "قلب المدينة المنورة", "Madinah", "المدينة المنورة", PlaceCategory.MOSQUE, GeoPoint(24.4672, 39.6112), "DNBW4231", listOf("prophets mosque", "nabawi")),
        SaudiPlace("mosq_quba", "Quba Mosque", "مسجد قباء", "First Mosque in Islam • Madinah", "أول مسجد بني في الإسلام • المدينة", "Madinah", "المدينة المنورة", PlaceCategory.MOSQUE, GeoPoint(24.4392, 39.6173), "DQBA4231", listOf("quba")),
        SaudiPlace("mosq_king_khalid_riyadh", "King Khalid Grand Mosque", "جامع الملك خالد بالرياض", "Umm Al Hamam • Riyadh", "أم الحمام • الرياض", "Riyadh", "الرياض", PlaceCategory.MOSQUE, GeoPoint(24.6968, 46.6470), "RKKM1232", listOf("king khalid mosque", "جامع الملك خالد")),
        SaudiPlace("mosq_kafd_grand", "KAFD Grand Mosque", "جامع مركز الملك عبدالله المالي", "KAFD • North Riyadh", "العقيق • شمال الرياض", "Riyadh", "الرياض", PlaceCategory.MOSQUE, GeoPoint(24.7634, 46.6427), "RKFM1351", listOf("kafd mosque")),
        SaudiPlace("mosq_rajhi", "Al Rajhi Grand Mosque", "جامع الراجحي الكبير", "Al Jazirah • Riyadh", "حي الجزيرة • الرياض", "Riyadh", "الرياض", PlaceCategory.MOSQUE, GeoPoint(24.6775, 46.7794), "RRJH1425", listOf("rajhi mosque")),
        SaudiPlace("mosq_imam_turki", "Imam Turki bin Abdullah Grand Mosque", "جامع الإمام تركي بن عبدالله", "Al Dirah • Historic Riyadh", "حي الديرة • الرياض التاريخية", "Riyadh", "الرياض", PlaceCategory.MOSQUE, GeoPoint(24.6309, 46.7116), "RITM1263", listOf("imam turki mosque")),
        SaudiPlace("mosq_rahma", "Al-Rahma Floating Mosque", "مسجد الرحمة (المسجد العائم)", "North Corniche • Jeddah", "الكورنيش الشمالي • جدة", "Makkah", "مكة المكرمة", PlaceCategory.MOSQUE, GeoPoint(21.6391, 39.1031), "JRHM2361", listOf("floating mosque")),
        SaudiPlace("mosq_king_saud_jeddah", "King Saud Mosque Jeddah", "مسجد الملك سعود جدة", "Al Sharafiyah • Jeddah", "حي الشرفية • جدة", "Makkah", "مكة المكرمة", PlaceCategory.MOSQUE, GeoPoint(21.5112, 39.1802), "JKSM2223", listOf("king saud mosque")),

        // === HOSPITALS ===
        SaudiPlace("hosp_alhabib_olaya", "Dr. Sulaiman Al Habib Hospital Olaya", "مستشفى د. سليمان الحبيب العليا", "King Fahd Rd • Al Olaya, Riyadh", "طريق الملك فهد • العليا، الرياض", "Riyadh", "الرياض", PlaceCategory.HOSPITAL, GeoPoint(24.7064, 46.6776), "RSHH1221", listOf("al habib", "الحبيب")),
        SaudiPlace("hosp_kfsh_riyadh", "King Faisal Specialist Hospital (KFSH&RC)", "مستشفى الملك فيصل التخصصي", "Al Maathar • Riyadh", "المعذر • الرياض", "Riyadh", "الرياض", PlaceCategory.HOSPITAL, GeoPoint(24.6716, 46.6784), "RKFS1271", listOf("kfsh", "specialist hospital")),
        SaudiPlace("hosp_kfmc", "King Fahad Medical City", "مدينة الملك فهد الطبية", "Sulaimaniyah • Riyadh", "السليمانية • الرياض", "Riyadh", "الرياض", PlaceCategory.HOSPITAL, GeoPoint(24.6917, 46.7042), "RKFM1223", listOf("kfmc", "medical city")),
        SaudiPlace("hosp_kfsh_jeddah", "King Faisal Specialist Hospital Jeddah", "مستشفى الملك فيصل التخصصي جدة", "Al Rawdah • Jeddah", "حي الروضة • جدة", "Makkah", "مكة المكرمة", PlaceCategory.HOSPITAL, GeoPoint(21.5649, 39.1502), "JKFS2343", listOf("jeddah hospital")),
        SaudiPlace("hosp_fakeeh_jeddah", "Dr. Soliman Fakeeh Hospital", "مستشفى د. سليمان فقيه جدة", "Palestine St • Jeddah", "شارع فلسطين • جدة", "Makkah", "مكة المكرمة", PlaceCategory.HOSPITAL, GeoPoint(21.5236, 39.1670), "JFKH2332", listOf("fakeeh", "فقيه")),
        SaudiPlace("hosp_johns_dhahran", "Johns Hopkins Aramco Healthcare", "مركز جونز هوبكنز أرامكو الطبي", "Dhahran • Eastern Province", "الظهران • المنطقة الشرقية", "Eastern Province", "المنطقة الشرقية", PlaceCategory.HOSPITAL, GeoPoint(26.3106, 50.1304), "EJHA3131", listOf("aramco hospital")),
        SaudiPlace("hosp_kfsh_dammam", "King Fahad Specialist Hospital Dammam", "مستشفى الملك فهد التخصصي الدمام", "Al Muraikabat • Dammam", "حي المريكبات • الدمام", "Eastern Province", "المنطقة الشرقية", PlaceCategory.HOSPITAL, GeoPoint(26.4090, 50.0955), "EKFD3225", listOf("dammam hospital")),
        SaudiPlace("hosp_asir_abha", "Asir Central Hospital", "مستشفى عسير المركزي", "Abha • Asir Region", "أبها • منطقة عسير", "Asir", "عسير", PlaceCategory.HOSPITAL, GeoPoint(18.2212, 42.5175), "AACH6252", listOf("asir hospital")),
        SaudiPlace("clinic_narjis_med", "Al Narjis Medical Clinic", "عيادات النرجس الطبية", "Al Narjis • North Riyadh", "حي النرجس • شمال الرياض", "Riyadh", "الرياض", PlaceCategory.HOSPITAL, GeoPoint(24.8390, 46.6710), "RNMC1332", listOf("clinic", "عيادة", "مستوصف", "النرجس")),
        SaudiPlace("clinic_olaya_poly", "Olaya Medical Polyclinic", "مجمع عيادات العليا الطبي", "Al Olaya • Central Riyadh", "حي العليا • وسط الرياض", "Riyadh", "الرياض", PlaceCategory.HOSPITAL, GeoPoint(24.6962, 46.6805), "ROMC1221", listOf("polyclinic", "clinic", "عيادات العليا")),

        // === PHARMACIES (2D Pill Logo) ===
        SaudiPlace("pharm_nahdi_narjis", "Nahdi Pharmacy — Al Narjis", "صيدلية النهدي — النرجس", "Abu Bakr As-Siddiq Rd • Riyadh", "طريق أبو بكر الصديق • الرياض", "Riyadh", "الرياض", PlaceCategory.PHARMACY, GeoPoint(24.8365, 46.6740), "RPHN1332", listOf("nahdi", "النهدي", "صيدلية", "pharmacy")),
        SaudiPlace("pharm_dawaa_narjis", "Al-Dawaa Pharmacy — Al Narjis", "صيدلية الدواء — النرجس", "Anas Ibn Malik Rd • Riyadh", "طريق أنس بن مالك • الرياض", "Riyadh", "الرياض", PlaceCategory.PHARMACY, GeoPoint(24.8268, 46.6660), "RPHD1332", listOf("aldawaa", "الدواء", "صيدلية", "pharmacy")),
        SaudiPlace("pharm_nahdi_olaya", "Nahdi Pharmacy — Olaya", "صيدلية النهدي — العليا", "Tahlia St • Al Olaya, Riyadh", "شارع التحلية • العليا، الرياض", "Riyadh", "الرياض", PlaceCategory.PHARMACY, GeoPoint(24.6995, 46.6822), "RPHO1221", listOf("nahdi olaya", "النهدي العليا", "صيدلية")),
        SaudiPlace("pharm_dawaa_yasmin", "Al-Dawaa Pharmacy — Al Yasmin", "صيدلية الدواء — الياسمين", "Al Thumamah Rd • Riyadh", "طريق الثمامة • الرياض", "Riyadh", "الرياض", PlaceCategory.PHARMACY, GeoPoint(24.8155, 46.6525), "RPHY1332", listOf("aldawaa yasmin", "الدواء الياسمين", "صيدلية")),
        SaudiPlace("pharm_nahdi_jeddah", "Nahdi Pharmacy — Tahlia Jeddah", "صيدلية النهدي — التحلية جدة", "Prince Mohammed Rd • Jeddah", "طريق الأمير محمد • جدة", "Makkah", "مكة المكرمة", PlaceCategory.PHARMACY, GeoPoint(21.5592, 39.1560), "JPHN2343", listOf("nahdi jeddah", "النهدي جدة", "صيدلية")),
        SaudiPlace("pharm_dawaa_khobar", "Al-Dawaa Pharmacy — Al Khobar", "صيدلية الدواء — الخبر", "King Faisal Rd • Al Khobar", "طريق الملك فيصل • الخبر", "Eastern Province", "المنطقة الشرقية", PlaceCategory.PHARMACY, GeoPoint(26.2860, 50.1885), "EPHD3444", listOf("aldawaa khobar", "الدواء الخبر", "صيدلية")),
        SaudiPlace("pharm_nahdi_makkah", "Nahdi Pharmacy — Makkah", "صيدلية النهدي — مكة", "Al Aziziyah • Makkah", "حي العزيزية • مكة المكرمة", "Makkah", "مكة المكرمة", PlaceCategory.PHARMACY, GeoPoint(21.4062, 39.8745), "MPHN2424", listOf("nahdi makkah", "النهدي مكة", "صيدلية")),
        SaudiPlace("pharm_nahdi_madinah", "Nahdi Pharmacy — Madinah", "صيدلية النهدي — المدينة", "Sultana Rd • Madinah", "طريق سلطانة • المدينة المنورة", "Madinah", "المدينة المنورة", PlaceCategory.PHARMACY, GeoPoint(24.4820, 39.5890), "DPHN4231", listOf("nahdi madinah", "النهدي المدينة", "صيدلية")),

        // === FUEL STATIONS ===
        SaudiPlace("fuel_aldrees_olaya", "Aldrees Fuel & EV — Olaya Riyadh", "محطة الدريس — العليا الرياض", "King Fahd Rd • 24/7 Fuel & Coffee", "طريق الملك فهد • وقود 24 ساعة", "Riyadh", "الرياض", PlaceCategory.FUEL, GeoPoint(24.7168, 46.6718), "RALD1222", listOf("aldrees", "fuel", "بنزين")),
        SaudiPlace("fuel_aldrees_riyadh", "Aldrees Fuel Station — King Fahd Rd North", "محطة الدريس — طريق الملك فهد شمال", "Al Mursalat • 24/7 Petrol & EV Charge", "المرسلات • وقود وشحن كهربائي", "Riyadh", "الرياض", PlaceCategory.FUEL, GeoPoint(24.7310, 46.6632), "RALD1233", listOf("aldrees", "fuel", "ev charger")),
        SaudiPlace("fuel_sasco_ring_riyadh", "SASCO Palm Station — Northern Ring", "محطة ساسكو — الدائري الشمالي الرياض", "Northern Ring Rd • 24/7 Fuel & Services", "الدائري الشمالي • وقود وخدمات", "Riyadh", "الرياض", PlaceCategory.FUEL, GeoPoint(24.7595, 46.6680), "RSAS1352", listOf("sasco", "ساسكو")),
        SaudiPlace("fuel_sasco_hw40", "SASCO Highway 40 Service Plaza", "محطة ساسكو — طريق الدمام الرياض 40", "24/7 Fuel & Rest Stop • Highway 40", "وقود وخدمات 24 ساعة • طريق 40", "Riyadh", "الرياض", PlaceCategory.FUEL, GeoPoint(25.1250, 47.7420), "RSAS1192", listOf("sasco", "gas station", "petrol")),
        SaudiPlace("fuel_sasco_makkah_jed", "SASCO Haramain Highway Fuel Plaza", "محطة ساسكو — طريق مكة جدة السريع", "Al Shumaysi • Highway 40", "الشميسي • طريق مكة جدة", "Makkah", "مكة المكرمة", PlaceCategory.FUEL, GeoPoint(21.4480, 39.5890), "MSAS2429", listOf("sasco", "shumaysi")),
        SaudiPlace("fuel_aldrees_jeddah", "Aldrees Fuel Station — King Rd Jeddah", "محطة الدريس — طريق الملك جدة", "Al Shati • 24/7 Petrol", "حي الشاطئ • وقود 24 ساعة", "Makkah", "مكة المكرمة", PlaceCategory.FUEL, GeoPoint(21.5888, 39.1180), "JALD2351", listOf("aldrees jeddah")),
        SaudiPlace("fuel_aldrees_khobar", "Aldrees Fuel — Dhahran Khobar Rd", "محطة الدريس — طريق الظهران الخبر", "Al Khobar • 24/7 Service", "الخبر • وقود وخدمات", "Eastern Province", "المنطقة الشرقية", PlaceCategory.FUEL, GeoPoint(26.2795, 50.1710), "EALD3444", listOf("aldrees khobar")),
        SaudiPlace("fuel_sasco_madinah", "SASCO Hijrah Rd Station — Madinah", "محطة ساسكو — طريق الهجرة المدينة", "Highway 15 • Madinah", "طريق 15 • المدينة المنورة", "Madinah", "المدينة المنورة", PlaceCategory.FUEL, GeoPoint(24.4210, 39.5910), "DSAS4231", listOf("sasco madinah")),

        // === AIRPORTS ===
        SaudiPlace("air_ruh", "King Khalid International Airport (RUH)", "مطار الملك خالد الدولي", "International Hub • Riyadh", "المطار الدولي • الرياض", "Riyadh", "الرياض", PlaceCategory.AIRPORT, GeoPoint(24.9576, 46.6988), "RKKI1345", listOf("ruh", "riyadh airport", "kkia")),
        SaudiPlace("air_jed", "King Abdulaziz International Airport (JED)", "مطار الملك عبدالعزيز الدولي", "Gateway to Two Holy Mosques • Jeddah", "بوابة الحرمين • جدة", "Makkah", "مكة المكرمة", PlaceCategory.AIRPORT, GeoPoint(21.6796, 39.1565), "JKAIA2363", listOf("jed", "jeddah airport", "kaia")),
        SaudiPlace("air_dmm", "King Fahd International Airport (DMM)", "مطار الملك فهد الدولي", "Eastern Province Airport • Dammam", "مطار المنطقة الشرقية • الدمام", "Eastern Province", "المنطقة الشرقية", PlaceCategory.AIRPORT, GeoPoint(26.4712, 49.7979), "EKFI3256", listOf("dmm", "dammam airport", "kfia")),
        SaudiPlace("air_med", "Prince Mohammad Bin Abdulaziz Airport (MED)", "مطار الأمير محمد بن عبدالعزيز الدولي", "Madinah International Airport", "مطار المدينة المنورة الدولي", "Madinah", "المدينة المنورة", PlaceCategory.AIRPORT, GeoPoint(24.5534, 39.7051), "DMED4237", listOf("med", "madinah airport")),
        SaudiPlace("air_ahb", "Abha International Airport (AHB)", "مطار أبها الدولي", "Asir Regional Airport", "مطار منطقة عسير • أبها", "Asir", "عسير", PlaceCategory.AIRPORT, GeoPoint(18.2404, 42.6566), "AAHB6258", listOf("ahb", "abha airport")),
        SaudiPlace("air_ulh", "AlUla International Airport (ULH)", "مطار العلا الدولي", "Heritage Gateway Airport • AlUla", "مطار العلا الدولي", "Madinah", "المدينة المنورة", PlaceCategory.AIRPORT, GeoPoint(26.4792, 38.1169), "DULH4354", listOf("ulh", "alula airport")),
        SaudiPlace("air_num", "NEOM Bay Airport (NUM)", "مطار خليج نيوم", "NEOM Aviation Gateway", "مطار خليج نيوم • شرما", "Tabuk", "تبوك", PlaceCategory.AIRPORT, GeoPoint(27.9261, 35.2914), "TNUM4962", listOf("num", "neom airport")),

        // === RAILWAY STATIONS ===
        SaudiPlace("rail_haramain_makkah", "Haramain High-Speed Station — Makkah", "محطة قطار الحرمين السريع — مكة", "Al Rusayfah • 300 km/h Rail", "الرصيفة • قطار الحرمين السريع", "Makkah", "مكة المكرمة", PlaceCategory.RAILWAY, GeoPoint(21.4167, 39.7867), "MHRR2422", listOf("haramain train", "makkah train")),
        SaudiPlace("rail_haramain_jeddah", "Haramain Station — Al Sulaymaniyah Jeddah", "محطة قطار الحرمين — جدة السليمانية", "Central High-Speed Station • Jeddah", "محطة جدة الرئيسية للقطار السريع", "Makkah", "مكة المكرمة", PlaceCategory.RAILWAY, GeoPoint(21.4998, 39.2456), "JHRR2225", listOf("jeddah train", "haramain")),
        SaudiPlace("rail_haramain_madinah", "Haramain High-Speed Station — Madinah", "محطة قطار الحرمين السريع — المدينة", "King Abdulaziz Rd • Madinah", "طريق الملك عبدالعزيز • المدينة", "Madinah", "المدينة المنورة", PlaceCategory.RAILWAY, GeoPoint(24.4694, 39.6997), "DHRR4236", listOf("madinah train")),
        SaudiPlace("rail_sar_riyadh_north", "SAR Riyadh North Station", "محطة قطار سار — الرياض الشمال", "Riyadh–Qassim–Hail–Al-Jouf Line", "خط الرياض - القصيم - حائل - الجوف", "Riyadh", "الرياض", PlaceCategory.RAILWAY, GeoPoint(24.8355, 46.7277), "RSAR1341", listOf("sar train", "riyadh station")),
        SaudiPlace("rail_sar_dammam", "SAR Dammam Railway Station", "محطة قطار سار — الدمام", "Eastern Express to Al Ahsa & Riyadh", "خط الشرق السريع إلى الأحساء والرياض", "Eastern Province", "المنطقة الشرقية", PlaceCategory.RAILWAY, GeoPoint(26.4227, 50.0686), "ESAR3224", listOf("dammam train")),

        // === UNIVERSITIES & SCHOOLS ===
        SaudiPlace("uni_ksu", "King Saud University", "جامعة الملك سعود", "Diriyah Rd • Riyadh", "طريق الدرعية • الرياض", "Riyadh", "الرياض", PlaceCategory.UNIVERSITY, GeoPoint(24.7255, 46.6197), "RKSU1237", listOf("ksu")),
        SaudiPlace("uni_pnu", "Princess Nourah Bint Abdulrahman University", "جامعة الأميرة نورة بنت عبدالرحمن", "Airport Rd • Riyadh", "طريق المطار • الرياض", "Riyadh", "الرياض", PlaceCategory.UNIVERSITY, GeoPoint(24.8465, 46.7247), "RPNU1341", listOf("pnu")),
        SaudiPlace("uni_kaust", "KAUST (King Abdullah University)", "جامعة الملك عبدالله للعلوم والتقنية (كاوست)", "Thuwal • Red Sea Coast", "ثول • ساحل البحر الأحمر", "Makkah", "مكة المكرمة", PlaceCategory.UNIVERSITY, GeoPoint(22.3095, 39.1047), "JKAU2395", listOf("kaust", "thuwal")),
        SaudiPlace("uni_kfupm", "KFUPM (King Fahd University)", "جامعة الملك فهد للبترول والمعادن", "Dhahran • Eastern Province", "الظهران • المنطقة الشرقية", "Eastern Province", "المنطقة الشرقية", PlaceCategory.UNIVERSITY, GeoPoint(26.3071, 50.1459), "EKFU3126", listOf("kfupm")),
        SaudiPlace("sch_riyadh_schools", "Riyadh Schools (Misk)", "مدارس الرياض", "Al Nasiriyah • Riyadh", "الناصرية • الرياض", "Riyadh", "الرياض", PlaceCategory.SCHOOL, GeoPoint(24.6648, 46.6552), "RSCH1273", listOf("school")),

        // === TOURISM & CULTURAL LANDMARKS ===
        SaudiPlace("tour_boulevard", "Boulevard City & World", "بوليفارد سيتي وورلد", "Hittin • Riyadh Season Hub", "حطين • قلب موسم الرياض", "Riyadh", "الرياض", PlaceCategory.TOURISM, GeoPoint(24.7690, 46.6041), "RBLV1351", listOf("riyadh season", "hittin")),
        SaudiPlace("tour_turaif", "At-Turaif UNESCO World Heritage Site", "حي الطريف التاريخي", "Diriyah • Riyadh", "الدرعية التاريخية • اليونسكو", "Riyadh", "الرياض", PlaceCategory.TOURISM, GeoPoint(24.7336, 46.5746), "RTRF1371", listOf("diriyah heritage")),
        SaudiPlace("tour_hegra", "Hegra (Mada'in Salih)", "الحِجر (مدائن صالح)", "UNESCO Nabataean Tombs • AlUla", "موقع التراث العالمي • العلا", "Madinah", "المدينة المنورة", PlaceCategory.TOURISM, GeoPoint(26.7917, 37.9547), "DHGR4351", listOf("madain salih", "alula tombs")),
        SaudiPlace("tour_maraya", "Maraya Concert Hall", "قاعة مرايا", "Ashar Valley • AlUla", "وادي عشار • العلا", "Madinah", "المدينة المنورة", PlaceCategory.TOURISM, GeoPoint(26.6876, 37.9682), "DMRY4351", listOf("mirror building")),
        SaudiPlace("tour_ithra", "Ithra — King Abdulaziz Center for World Culture", "إثراء — مركز الملك عبدالعزيز الثقافي العالمي", "Dhahran • Eastern Province", "الظهران • المنطقة الشرقية", "Eastern Province", "المنطقة الشرقية", PlaceCategory.TOURISM, GeoPoint(26.3358, 50.1211), "EITH3131", listOf("ithra", "aramco center")),
        SaudiPlace("tour_rijal_almaa", "Rijal Almaa Heritage Village", "قرية رجال ألمع التراثية", "Asir Mountains • Near Abha", "جبال عسير • قرب أبها", "Asir", "عسير", PlaceCategory.TOURISM, GeoPoint(18.2133, 42.2731), "ARJL6344", listOf("asir heritage")),

        // === POPULAR SAUDI DISTRICTS & NEIGHBORHOODS (100% OFFLINE) ===
        SaudiPlace("dist_narjis", "Al Narjis District", "حي النرجس", "North Riyadh • Anas Bin Malik Rd", "شمال الرياض • طريق أنس بن مالك", "Riyadh", "الرياض", PlaceCategory.DISTRICT, GeoPoint(24.8425, 46.6520), "RNRJ1332", listOf("narjis", "النرجس", "anas bin malik")),
        SaudiPlace("dist_malqa", "Al Malqa District", "حي الملقا", "North Riyadh • King Salman Rd", "شمال الرياض • طريق الملك سلمان", "Riyadh", "الرياض", PlaceCategory.DISTRICT, GeoPoint(24.8055, 46.6085), "RMLQ1352", listOf("malqa", "الملقا")),
        SaudiPlace("dist_yasmin", "Al Yasmin District", "حي الياسمين", "North Riyadh • Olaya North", "شمال الرياض • العليا شمال", "Riyadh", "الرياض", PlaceCategory.DISTRICT, GeoPoint(24.8235, 46.6410), "RYSM1332", listOf("yasmin", "الياسمين")),
        SaudiPlace("dist_hittin", "Hittin District", "حي حطين", "North-West Riyadh • Boulevard", "شمال غرب الرياض • البوليفارد", "Riyadh", "الرياض", PlaceCategory.DISTRICT, GeoPoint(24.7645, 46.5985), "RHTN1351", listOf("hittin", "حطين")),
        SaudiPlace("dist_sahafah", "Al Sahafah District", "حي الصحافة", "North Riyadh • King Fahd Rd", "شمال الرياض • طريق الملك فهد", "Riyadh", "الرياض", PlaceCategory.DISTRICT, GeoPoint(24.7920, 46.6455), "RSHF1331", listOf("sahafah", "الصحافة")),
        SaudiPlace("dist_arid", "Al Arid District", "حي العارض", "Far North Riyadh • King Abdulaziz Rd", "أقصى شمال الرياض • طريق الملك عبدالعزيز", "Riyadh", "الرياض", PlaceCategory.DISTRICT, GeoPoint(24.8725, 46.6150), "RARD1334", listOf("arid", "العارض")),
        SaudiPlace("dist_olaya", "Al Olaya District", "حي العليا", "Central Riyadh • Business Core", "وسط الرياض • قلب الأعمال", "Riyadh", "الرياض", PlaceCategory.DISTRICT, GeoPoint(24.6980, 46.6850), "ROLY1221", listOf("olaya", "العليا")),
        SaudiPlace("dist_qurtubah", "Qurtubah District", "حي قرطبة", "North-East Riyadh • Airport Corridor", "شمال شرق الرياض • محور المطار", "Riyadh", "الرياض", PlaceCategory.DISTRICT, GeoPoint(24.8125, 46.7365), "RQRT1324", listOf("qurtubah", "قرطبة")),
        SaudiPlace("dist_laban", "Daharat Laban District", "حي ظهرة لبن", "West Riyadh • Western Ring Rd", "غرب الرياض • الدائري الغربي", "Riyadh", "الرياض", PlaceCategory.DISTRICT, GeoPoint(24.6345, 46.5515), "RLBN1378", listOf("laban", "لبن", "ظهرة لبن")),
        SaudiPlace("dist_batha", "Al Batha", "البطحاء", "Historic Downtown • Riyadh", "وسط الرياض التجاري", "Riyadh", "الرياض", PlaceCategory.DISTRICT, GeoPoint(24.6336, 46.7165), "RBTH1265", listOf("batha", "البطحاء")),
        SaudiPlace("dist_jed_hamra", "Al Hamra District — Jeddah", "حي الحمراء — جدة", "Red Sea Corniche • Jeddah", "كورنيش جدة • الحمراء", "Makkah", "مكة المكرمة", PlaceCategory.DISTRICT, GeoPoint(21.5168, 39.1665), "JHAM2321", listOf("hamra jeddah", "الحمراء جدة")),
        SaudiPlace("dist_jed_rawdah", "Al Rawdah District — Jeddah", "حي الروضة — جدة", "Central Jeddah • Tahlia St", "وسط جدة • شارع التحلية", "Makkah", "مكة المكرمة", PlaceCategory.DISTRICT, GeoPoint(21.5640, 39.1585), "JRWD2343", listOf("rawdah jeddah", "التحلية جدة")),
        SaudiPlace("dist_jed_obhur", "Obhur North — Jeddah", "أبحر الشمالية — جدة", "North Jeddah Coast", "شمال جدة الساحلي", "Makkah", "مكة المكرمة", PlaceCategory.DISTRICT, GeoPoint(21.7510, 39.0915), "JOBH2381", listOf("obhur", "أبحر")),
        SaudiPlace("dist_dam_shati", "Al Shati District — Dammam", "حي الشاطئ — الدمام", "Dammam Corniche • Eastern Province", "كورنيش الدمام • الشرقية", "Eastern Province", "المنطقة الشرقية", PlaceCategory.DISTRICT, GeoPoint(26.4585, 50.1180), "ESHT3241", listOf("shati dammam", "الشاطئ الدمام")),
        SaudiPlace("dist_khobar_corniche", "Al Khobar Waterfront", "واجهة الخبر البحرية", "Corniche Rd • Al Khobar", "طريق الكورنيش • الخبر", "Eastern Province", "المنطقة الشرقية", PlaceCategory.DISTRICT, GeoPoint(26.2905, 50.2190), "EKHB3441", listOf("khobar corniche", "واجهة الخبر"))
    ) + SaudiProvincesGazetteer.allProvincesAndTowns +
        RiyadhMetroData.allStations.distinctBy { it.second.nameEn }.map { (line, st) ->
            SaudiPlace(
                id = "metro_station_${st.id}",
                nameEn = "${st.nameEn} Metro Station",
                nameAr = "محطة مترو ${st.nameAr}",
                subtitleEn = "${line.nameEn} • Riyadh Metro",
                subtitleAr = "${line.nameAr} • مترو الرياض",
                regionEn = "Riyadh",
                regionAr = "الرياض",
                category = PlaceCategory.RAILWAY,
                location = st.location,
                aliases = listOf("metro", "مترو", "metro ${line.number}", "قطار الرياض", st.nameEn, st.nameAr)
            )
        } +
        RiyadhBusData.lines.flatMap { bus ->
            bus.stops.mapIndexed { idx, stop ->
                SaudiPlace(
                    id = "riyadh_bus_${bus.routeNumber}_${stop.id}_$idx",
                    nameEn = "Bus ${bus.routeNumber} • ${stop.nameEn}",
                    nameAr = "حافلة ${bus.routeNumber} • ${stop.nameAr}",
                    subtitleEn = bus.corridorEn,
                    subtitleAr = bus.corridorAr,
                    regionEn = "Riyadh",
                    regionAr = "الرياض",
                    category = PlaceCategory.BUS_STOP,
                    location = stop.location,
                    aliases = listOf(bus.routeNumber, "bus ${bus.routeNumber}", "حافلة ${bus.routeNumber}", "باص ${bus.routeNumber}", "rcrc", stop.nameEn, stop.nameAr)
                )
            }
        }.distinctBy { "${(it.location.latitude * 2500).toInt()}_${(it.location.longitude * 2500).toInt()}" } +
        listOf(
            // Curated Offline Bookstores, Parks, Restaurants, Cafés & Convenience/Grocery Stores
            SaudiPlace("book_jarir_narjis", "Jarir Bookstore — Al Narjis", "مكتبة جرير — النرجس", "Abu Bakr As-Siddiq Rd • Riyadh", "طريق أبو بكر الصديق • الرياض", "Riyadh", "الرياض", PlaceCategory.BOOKSTORE, GeoPoint(24.8325, 46.6788), aliases = listOf("jarir", "جرير", "مكتبة")),
            SaudiPlace("book_jarir_olaya", "Jarir Bookstore — Olaya", "مكتبة جرير — العليا", "Al Olaya St • Riyadh", "شارع العليا • الرياض", "Riyadh", "الرياض", PlaceCategory.BOOKSTORE, GeoPoint(24.6968, 46.6845), aliases = listOf("jarir", "جرير", "مكتبة")),
            SaudiPlace("book_jarir_granada", "Jarir Bookstore — Granada", "مكتبة جرير — غرناطة", "Eastern Ring Rd • Riyadh", "الدائري الشرقي • الرياض", "Riyadh", "الرياض", PlaceCategory.BOOKSTORE, GeoPoint(24.7815, 46.7295), aliases = listOf("jarir", "جرير")),
            SaudiPlace("book_obeikan_riyadh", "Obeikan Bookstore", "مكتبة العبيكان", "King Fahd Rd • Riyadh", "طريق الملك فهد • الرياض", "Riyadh", "الرياض", PlaceCategory.BOOKSTORE, GeoPoint(24.6889, 46.6868), aliases = listOf("obeikan", "العبيكان")),
            SaudiPlace("book_jarir_jeddah", "Jarir Bookstore — Jeddah", "مكتبة جرير — جدة", "Tahlia St • Jeddah", "شارع التحلية • جدة", "Makkah", "مكة المكرمة", PlaceCategory.BOOKSTORE, GeoPoint(21.5568, 39.1670), aliases = listOf("jarir jeddah", "جرير جدة")),
            SaudiPlace("book_jarir_khobar", "Jarir Bookstore — Khobar", "مكتبة جرير — الخبر", "King Faisal Rd • Al Khobar", "طريق الملك فيصل • الخبر", "Eastern Province", "المنطقة الشرقية", PlaceCategory.BOOKSTORE, GeoPoint(26.2830, 50.1930), aliases = listOf("jarir khobar", "جرير الخبر")),

            SaudiPlace("park_narjis", "Al Narjis Park", "حديقة النرجس", "Al Narjis District • Riyadh", "حي النرجس • الرياض", "Riyadh", "الرياض", PlaceCategory.PARK, GeoPoint(24.8355, 46.6745), aliases = listOf("narjis park", "حديقة النرجس")),
            SaudiPlace("park_king_abdullah", "King Abdullah Park", "حديقة الملك عبدالله", "Al Malaz • Riyadh", "الملز • الرياض", "Riyadh", "الرياض", PlaceCategory.PARK, GeoPoint(24.6668, 46.7368), aliases = listOf("king abdullah park", "حديقة الملك عبدالله")),
            SaudiPlace("park_salam", "Salam Park", "حديقة السلام", "Al Salam • Riyadh", "حي السلام • الرياض", "Riyadh", "الرياض", PlaceCategory.PARK, GeoPoint(24.6298, 46.7052), aliases = listOf("salam park", "حديقة السلام")),
            SaudiPlace("park_wadi_hanifah", "Wadi Hanifah Park", "منتزه وادي حنيفة", "Diriyah • Riyadh", "الدرعية • الرياض", "Riyadh", "الرياض", PlaceCategory.PARK, GeoPoint(24.7185, 46.5785), aliases = listOf("wadi hanifah", "وادي حنيفة")),
            SaudiPlace("park_jeddah_corniche", "Jeddah Waterfront Park", "حديقة واجهة جدة", "Corniche Rd • Jeddah", "طريق الكورنيش • جدة", "Makkah", "مكة المكرمة", PlaceCategory.PARK, GeoPoint(21.6085, 39.1072), aliases = listOf("corniche park", "واجهة جدة")),
            SaudiPlace("park_king_fahd_dammam", "King Fahd Park Dammam", "منتزه الملك فهد بالدمام", "King Fahd Rd • Dammam", "طريق الملك فهد • الدمام", "Eastern Province", "المنطقة الشرقية", PlaceCategory.PARK, GeoPoint(26.3956, 50.0365), aliases = listOf("king fahd park", "منتزه الملك فهد")),

            SaudiPlace("rest_mama_noura_narjis", "Mama Noura", "ماما نورة", "Al Narjis • Riyadh", "حي النرجس • الرياض", "Riyadh", "الرياض", PlaceCategory.RESTAURANT, GeoPoint(24.8300, 46.6748), aliases = listOf("mama noura", "ماما نورة", "شاورما")),
            SaudiPlace("rest_albaik_riyadh", "AlBaik — Olaya", "البيك — العليا", "King Fahd Rd • Riyadh", "طريق الملك فهد • الرياض", "Riyadh", "الرياض", PlaceCategory.RESTAURANT, GeoPoint(24.7038, 46.6782), aliases = listOf("albaik", "البيك", "بروست")),
            SaudiPlace("rest_albaik_jeddah", "AlBaik — Jeddah Corniche", "البيك — كورنيش جدة", "Corniche • Jeddah", "الكورنيش • جدة", "Makkah", "مكة المكرمة", PlaceCategory.RESTAURANT, GeoPoint(21.5512, 39.1180), aliases = listOf("albaik jeddah", "البيك جدة")),
            SaudiPlace("rest_najd_village", "Najd Village Restaurant", "مطعم القرية النجدية", "Al Olaya • Riyadh", "العليا • الرياض", "Riyadh", "الرياض", PlaceCategory.RESTAURANT, GeoPoint(24.7024, 46.6870), aliases = listOf("najd village", "القرية النجدية")),
            SaudiPlace("rest_almay_nature", "Almay Nature Restaurant", "مطعم طبيعة المي", "Al Narjis • Riyadh", "حي النرجس • الرياض", "Riyadh", "الرياض", PlaceCategory.RESTAURANT, GeoPoint(24.8342, 46.6778), aliases = listOf("almay", "طبيعة المي")),
            SaudiPlace("rest_romansiah_riyadh", "Al Romansiah Restaurant — Riyadh", "مطعم الرومانسية — الرياض", "King Abdulaziz Rd • Riyadh", "طريق الملك عبدالعزيز • الرياض", "Riyadh", "الرياض", PlaceCategory.RESTAURANT, GeoPoint(24.7615, 46.6820), aliases = listOf("romansiah", "الرومانسية", "مندي", "كبسة")),
            SaudiPlace("rest_albaik_dammam", "AlBaik — Dammam", "البيك — الدمام", "King Fahd Rd • Dammam", "طريق الملك فهد • الدمام", "Eastern Province", "المنطقة الشرقية", PlaceCategory.RESTAURANT, GeoPoint(26.4165, 50.0725), aliases = listOf("albaik dammam", "البيك الدمام")),
            SaudiPlace("rest_albaik_khobar", "AlBaik — Al Khobar", "البيك — الخبر", "King Faisal Rd • Al Khobar", "طريق الملك فيصل • الخبر", "Eastern Province", "المنطقة الشرقية", PlaceCategory.RESTAURANT, GeoPoint(26.2845, 50.1970), aliases = listOf("albaik khobar", "البيك الخبر")),
            SaudiPlace("rest_albaik_makkah", "AlBaik — Makkah Aziziyah", "البيك — العزيزية مكة", "Al Aziziyah • Makkah", "العزيزية • مكة المكرمة", "Makkah", "مكة المكرمة", PlaceCategory.RESTAURANT, GeoPoint(21.4045, 39.8742), aliases = listOf("albaik makkah", "البيك مكة")),
            SaudiPlace("rest_albaik_madinah", "AlBaik — Madinah Central", "البيك — المدينة المنورة", "King Faisal Rd • Madinah", "طريق الملك فيصل • المدينة المنورة", "Madinah", "المدينة المنورة", PlaceCategory.RESTAURANT, GeoPoint(24.4628, 39.6152), aliases = listOf("albaik madinah", "البيك المدينة")),
            SaudiPlace("rest_albaik_buraydah", "AlBaik — Buraydah", "البيك — بريدة", "King Abdullah Rd • Buraydah", "طريق الملك عبدالله • بريدة", "Al-Qassim", "القصيم", PlaceCategory.RESTAURANT, GeoPoint(26.3522, 43.9610), aliases = listOf("albaik buraydah", "البيك بريدة")),
            SaudiPlace("rest_albaik_abha", "AlBaik — Abha", "البيك — أبها", "King Fahd Rd • Abha", "طريق الملك فهد • أبها", "Asir", "عسير", PlaceCategory.RESTAURANT, GeoPoint(18.2295, 42.5590), aliases = listOf("albaik abha", "البيك أبها")),
            SaudiPlace("rest_albaik_tabuk", "AlBaik — Tabuk", "البيك — تبوك", "King Abdullah Rd • Tabuk", "طريق الملك عبدالله • تبوك", "Tabuk", "تبوك", PlaceCategory.RESTAURANT, GeoPoint(28.3995, 36.5480), aliases = listOf("albaik tabuk", "البيك تبوك")),
            SaudiPlace("rest_albaik_hail", "AlBaik — Hail", "البيك — حائل", "Ring Rd • Hail", "الدائري • حائل", "Hail", "حائل", PlaceCategory.RESTAURANT, GeoPoint(27.5180, 41.7010), aliases = listOf("albaik hail", "البيك حائل")),
            SaudiPlace("rest_albaik_jazan", "AlBaik — Jazan", "البيك — جازان", "Corniche Rd • Jazan", "طريق الكورنيش • جازان", "Jazan", "جازان", PlaceCategory.RESTAURANT, GeoPoint(16.8965, 42.5515), aliases = listOf("albaik jazan", "البيك جازان")),
            SaudiPlace("rest_romansiah_taif", "Al Romansiah — Taif", "مطعم الرومانسية — الطائف", "Shihar Rd • Taif", "شارع شهار • الطائف", "Makkah", "مكة المكرمة", PlaceCategory.RESTAURANT, GeoPoint(21.2555, 40.4090), aliases = listOf("romansiah taif", "الرومانسية الطائف")),
            SaudiPlace("rest_najran_heritage", "Al Akhdood Traditional Restaurant", "مطعم الأخدود الشعبي", "King Abdulaziz Rd • Najran", "طريق الملك عبدالعزيز • نجران", "Najran", "نجران", PlaceCategory.RESTAURANT, GeoPoint(17.5525, 44.2115), aliases = listOf("najran restaurant", "مطعم نجران")),
            SaudiPlace("rest_sakaka_aljouf", "Al Jouf Dates & Grill Restaurant", "مطعم مأكولات الجوف", "King Saud Rd • Sakaka", "طريق الملك سعود • سكاكا", "Al-Jouf", "الجوف", PlaceCategory.RESTAURANT, GeoPoint(29.9690, 40.2065), aliases = listOf("sakaka restaurant", "مطعم سكاكا")),
            SaudiPlace("rest_albaha_sarawat", "Al Sarawat Traditional Kitchen — Al-Baha", "مطعم السروات الشعبي — الباحة", "King Fahd Rd • Al-Baha", "طريق الملك فهد • الباحة", "Al-Baha", "الباحة", PlaceCategory.RESTAURANT, GeoPoint(20.0155, 41.4660), aliases = listOf("albaha restaurant", "مطعم الباحة")),
            SaudiPlace("rest_arar_shamali", "Northern Grill Restaurant — Arar", "مطعم مشويات الشمال — عرعر", "King Abdulaziz Rd • Arar", "طريق الملك عبدالعزيز • عرعر", "Northern Borders", "الحدود الشمالية", PlaceCategory.RESTAURANT, GeoPoint(30.9742, 41.0350), aliases = listOf("arar restaurant", "مطعم عرعر")),
            SaudiPlace("rest_albaik_yanbu", "AlBaik — Yanbu", "البيك — ينبع", "King Abdulaziz Rd • Yanbu", "طريق الملك عبدالعزيز • ينبع", "Madinah", "المدينة المنورة", PlaceCategory.RESTAURANT, GeoPoint(24.0885, 38.0630), aliases = listOf("albaik yanbu", "البيك ينبع")),
            SaudiPlace("rest_romansiah_ahsa", "Al Romansiah — Al Ahsa", "مطعم الرومانسية — الأحساء", "Al Hofuf • Al Ahsa", "الهفوف • الأحساء", "Eastern Province", "المنطقة الشرقية", PlaceCategory.RESTAURANT, GeoPoint(25.3835, 49.5855), aliases = listOf("romansiah ahsa", "الرومانسية الأحساء")),
            SaudiPlace("rest_albaik_jubail", "AlBaik — Jubail Industrial", "البيك — الجبيل الصناعية", "Al Fanateer • Jubail", "الفناتير • الجبيل", "Eastern Province", "المنطقة الشرقية", PlaceCategory.RESTAURANT, GeoPoint(27.1310, 49.5560), aliases = listOf("albaik jubail", "البيك الجبيل")),
            SaudiPlace("rest_herfy_khamis", "Herfy — Khamis Mushait", "هرفي — خميس مشيط", "King Fahd Rd • Khamis Mushait", "طريق الملك فهد • خميس مشيط", "Asir", "عسير", PlaceCategory.RESTAURANT, GeoPoint(18.3055, 42.7315), aliases = listOf("herfy", "هرفي", "مطعم خميس مشيط")),
            SaudiPlace("rest_suhail_alula", "Suhail Old Town Restaurant — AlUla", "مطعم سهيل — العلا", "Old Town • AlUla", "البلدة القديمة • العلا", "Madinah", "المدينة المنورة", PlaceCategory.RESTAURANT, GeoPoint(26.6175, 37.9195), aliases = listOf("suhail alula", "مطعم سهيل العلا")),

            // === SERVICED APARTMENTS ACROSS ALL 13 SAUDI PROVINCES (الشقق المخدومة والشقق الفندقية) ===
            SaudiPlace("apt_boudl_narjis", "Boudl Serviced Apartments — Al Narjis", "بودل للشقق المخدومة — النرجس", "King Salman Rd • Riyadh", "طريق الملك سلمان • الرياض", "Riyadh", "الرياض", PlaceCategory.SERVICED_APARTMENT, GeoPoint(24.8315, 46.6695), aliases = listOf("boudl", "بودل", "شقق مخدومة", "شقق فندقية", "serviced apartment")),
            SaudiPlace("apt_ascott_rafal", "Ascott Rafal Olaya Riyadh", "أسكوت رافال العليا — شقق مخدومة", "King Fahd Rd • Riyadh", "طريق الملك فهد • الرياض", "Riyadh", "الرياض", PlaceCategory.SERVICED_APARTMENT, GeoPoint(24.7924, 46.6316), aliases = listOf("ascott", "أسكوت", "شقق فندقية", "serviced apartment")),
            SaudiPlace("apt_fraser_olaya", "Fraser Suites Riyadh", "فريزر سويتس الرياض — شقق مخدومة", "Olaya St • Riyadh", "شارع العليا • الرياض", "Riyadh", "الرياض", PlaceCategory.SERVICED_APARTMENT, GeoPoint(24.6962, 46.6838), aliases = listOf("fraser suites", "فريزر", "شقق مخدومة")),
            SaudiPlace("apt_braira_qurtubah", "Braira Serviced Suites — Qurtubah", "برايرا للشقق الفندقية — قرطبة", "Qurtubah • Riyadh", "قرطبة • الرياض", "Riyadh", "الرياض", PlaceCategory.SERVICED_APARTMENT, GeoPoint(24.8105, 46.7325), aliases = listOf("braira", "برايرا", "شقق مخدومة")),
            SaudiPlace("apt_ascott_tahlia_jed", "Ascott Tahlia Jeddah", "أسكوت التحلية جدة — شقق مخدومة", "Tahlia St • Jeddah", "شارع التحلية • جدة", "Makkah", "مكة المكرمة", PlaceCategory.SERVICED_APARTMENT, GeoPoint(21.5592, 39.1565), aliases = listOf("ascott jeddah", "أسكوت جدة", "شقق مخدومة")),
            SaudiPlace("apt_citadines_jed", "Citadines Al Salamah Jeddah", "سيتادين السلامة جدة — شقق مخدومة", "Al Salamah • Jeddah", "حي السلامة • جدة", "Makkah", "مكة المكرمة", PlaceCategory.SERVICED_APARTMENT, GeoPoint(21.5945, 39.1475), aliases = listOf("citadines", "سيتادين", "شقق فندقية")),
            SaudiPlace("apt_boudl_makkah", "Boudl Serviced Apartments — Makkah", "بودل للشقق المخدومة — مكة المكرمة", "Al Aziziyah • Makkah", "العزيزية • مكة المكرمة", "Makkah", "مكة المكرمة", PlaceCategory.SERVICED_APARTMENT, GeoPoint(21.4085, 39.8705), aliases = listOf("boudl makkah", "شقق مخدومة مكة")),
            SaudiPlace("apt_alayyeri_taif", "Al Ayyeri Serviced Apartments — Taif", "العييري للشقق المخدومة — الطائف", "Al Shafa Rd • Taif", "طريق الشفا • الطائف", "Makkah", "مكة المكرمة", PlaceCategory.SERVICED_APARTMENT, GeoPoint(21.2645, 40.4190), aliases = listOf("alayyeri", "العييري", "شقق مخدومة الطائف")),
            SaudiPlace("apt_madinah_suites", "Al Madinah Serviced Suites", "أجنحة المدينة المخدومة", "King Abdulaziz Rd • Madinah", "طريق الملك عبدالعزيز • المدينة المنورة", "Madinah", "المدينة المنورة", PlaceCategory.SERVICED_APARTMENT, GeoPoint(24.4760, 39.6365), aliases = listOf("madinah apartments", "شقق مخدومة المدينة")),
            SaudiPlace("apt_yanbu_corniche", "Boudl Corniche Serviced Apartments — Yanbu", "بودل كورنيش ينبع — شقق مخدومة", "Royal Commission • Yanbu", "الهيئة الملكية • ينبع", "Madinah", "المدينة المنورة", PlaceCategory.SERVICED_APARTMENT, GeoPoint(24.0185, 38.1980), aliases = listOf("yanbu apartments", "شقق مخدومة ينبع")),
            SaudiPlace("apt_ascott_khobar", "Ascott Corniche Al Khobar", "أسكوت كورنيش الخبر — شقق مخدومة", "Corniche Rd • Al Khobar", "طريق الكورنيش • الخبر", "Eastern Province", "المنطقة الشرقية", PlaceCategory.SERVICED_APARTMENT, GeoPoint(26.2985, 50.2195), aliases = listOf("ascott khobar", "شقق مخدومة الخبر")),
            SaudiPlace("apt_boudl_dammam", "Boudl Al Shati Serviced Apartments — Dammam", "بودل الشاطئ الدمام — شقق مخدومة", "Al Shati • Dammam", "حي الشاطئ • الدمام", "Eastern Province", "المنطقة الشرقية", PlaceCategory.SERVICED_APARTMENT, GeoPoint(26.4555, 50.1145), aliases = listOf("boudl dammam", "شقق مخدومة الدمام")),
            SaudiPlace("apt_jubail_suites", "Boudl Al Fanateer Suites — Jubail", "بودل الفناتير الجبيل — شقق مخدومة", "Al Fanateer • Jubail", "الفناتير • الجبيل", "Eastern Province", "المنطقة الشرقية", PlaceCategory.SERVICED_APARTMENT, GeoPoint(27.1360, 49.5585), aliases = listOf("jubail apartments", "شقق مخدومة الجبيل")),
            SaudiPlace("apt_ahsa_suites", "Al Ahsa Royal Serviced Apartments", "أجنحة الأحساء المخدومة — الهفوف", "Al Hofuf • Al Ahsa", "الهفوف • الأحساء", "Eastern Province", "المنطقة الشرقية", PlaceCategory.SERVICED_APARTMENT, GeoPoint(25.3895, 49.5890), aliases = listOf("ahsa apartments", "شقق مخدومة الأحساء")),
            SaudiPlace("apt_boudl_buraydah", "Boudl Al Nakheel — Buraydah", "بودل النخيل بريدة — شقق مخدومة", "King Abdullah Rd • Buraydah", "طريق الملك عبدالله • بريدة", "Al-Qassim", "القصيم", PlaceCategory.SERVICED_APARTMENT, GeoPoint(26.3575, 43.9545), aliases = listOf("boudl buraydah", "شقق مخدومة بريدة")),
            SaudiPlace("apt_boudl_abha", "Boudl Abha Serviced Apartments", "بودل أبها — شقق مخدومة", "King Abdulaziz Rd • Abha", "طريق الملك عبدالعزيز • أبها", "Asir", "عسير", PlaceCategory.SERVICED_APARTMENT, GeoPoint(18.2215, 42.5190), aliases = listOf("boudl abha", "شقق مخدومة أبها")),
            SaudiPlace("apt_tabuk_suites", "Al Ayyeri Serviced Apartments — Tabuk", "العييري للشقق المخدومة — تبوك", "King Faisal Rd • Tabuk", "طريق الملك فيصل • تبوك", "Tabuk", "تبوك", PlaceCategory.SERVICED_APARTMENT, GeoPoint(28.3910, 36.5640), aliases = listOf("tabuk apartments", "شقق مخدومة تبوك")),
            SaudiPlace("apt_boudl_hail", "Boudl Hail Serviced Apartments", "بودل حائل — شقق مخدومة", "King Saud Rd • Hail", "طريق الملك سعود • حائل", "Hail", "حائل", PlaceCategory.SERVICED_APARTMENT, GeoPoint(27.5150, 41.7140), aliases = listOf("boudl hail", "شقق مخدومة حائل")),
            SaudiPlace("apt_arar_suites", "Arar Executive Serviced Apartments", "أجنحة عرعر المخدومة", "King Abdulaziz Rd • Arar", "طريق الملك عبدالعزيز • عرعر", "Northern Borders", "الحدود الشمالية", PlaceCategory.SERVICED_APARTMENT, GeoPoint(30.9780, 41.0315), aliases = listOf("arar apartments", "شقق مخدومة عرعر")),
            SaudiPlace("apt_jazan_suites", "Jazan Corniche Serviced Suites", "أجنحة كورنيش جازان المخدومة", "North Corniche • Jazan", "الكورنيش الشمالي • جازان", "Jazan", "جازان", PlaceCategory.SERVICED_APARTMENT, GeoPoint(16.9065, 42.5485), aliases = listOf("jazan apartments", "شقق مخدومة جازان")),
            SaudiPlace("apt_najran_suites", "Najran Park Serviced Apartments", "شقق نجران بارك المخدومة", "King Abdulaziz Rd • Najran", "طريق الملك عبدالعزيز • نجران", "Najran", "نجران", PlaceCategory.SERVICED_APARTMENT, GeoPoint(17.5610, 44.2195), aliases = listOf("najran apartments", "شقق مخدومة نجران")),
            SaudiPlace("apt_albaha_suites", "Al-Baha Highland Serviced Suites", "أجنحة الباحة المخدومة", "King Fahd Rd • Al-Baha", "طريق الملك فهد • الباحة", "Al-Baha", "الباحة", PlaceCategory.SERVICED_APARTMENT, GeoPoint(20.0145, 41.4640), aliases = listOf("albaha apartments", "شقق مخدومة الباحة")),
            SaudiPlace("apt_sakaka_suites", "Al-Jouf Executive Serviced Apartments", "شقق الجوف المخدومة — سكاكا", "King Khalid Rd • Sakaka", "طريق الملك خالد • سكاكا", "Al-Jouf", "الجوف", PlaceCategory.SERVICED_APARTMENT, GeoPoint(29.9665, 40.2095), aliases = listOf("sakaka apartments", "شقق مخدومة سكاكا")),

            // === ADDITIONAL REGIONAL HOSPITALS, PHARMACIES & HOTELS ACROSS ALL 13 PROVINCES ===
            SaudiPlace("hosp_king_fahd_buraydah", "King Fahd Specialist Hospital Buraydah", "مستشفى الملك فهد التخصصي ببريدة", "Buraydah • Al-Qassim", "بريدة • القصيم", "Al-Qassim", "القصيم", PlaceCategory.HOSPITAL, GeoPoint(26.3422, 43.9565), aliases = listOf("buraydah hospital", "مستشفى بريدة")),
            SaudiPlace("hosp_king_khalid_tabuk", "King Khalid Civil Hospital Tabuk", "مستشفى الملك خالد المدني بتبوك", "Tabuk • Tabuk Province", "تبوك • منطقة تبوك", "Tabuk", "تبوك", PlaceCategory.HOSPITAL, GeoPoint(28.3870, 36.5785), aliases = listOf("tabuk hospital", "مستشفى تبوك")),
            SaudiPlace("hosp_king_khalid_hail", "King Khalid Hospital Hail", "مستشفى الملك خالد بحائل", "Hail • Hail Province", "حائل • منطقة حائل", "Hail", "حائل", PlaceCategory.HOSPITAL, GeoPoint(27.5260, 41.6850), aliases = listOf("hail hospital", "مستشفى حائل")),
            SaudiPlace("hosp_arar_central", "Prince Abdulaziz Bin Musaad Hospital", "مستشفى الأمير عبدالعزيز بن مساعد بعرعر", "Arar • Northern Borders", "عرعر • الحدود الشمالية", "Northern Borders", "الحدود الشمالية", PlaceCategory.HOSPITAL, GeoPoint(30.9850, 41.0185), aliases = listOf("arar hospital", "مستشفى عرعر")),
            SaudiPlace("hosp_king_fahd_jazan", "King Fahd Central Hospital Jazan", "مستشفى الملك فهد المركزي بجازان", "Abu Arish Rd • Jazan", "طريق أبو عريش • جازان", "Jazan", "جازان", PlaceCategory.HOSPITAL, GeoPoint(16.9555, 42.7350), aliases = listOf("jazan hospital", "مستشفى جازان")),
            SaudiPlace("hosp_king_khalid_najran", "King Khalid Hospital Najran", "مستشفى الملك خالد بنجران", "Najran • Najran Province", "نجران • منطقة نجران", "Najran", "نجران", PlaceCategory.HOSPITAL, GeoPoint(17.5625, 44.2345), aliases = listOf("najran hospital", "مستشفى نجران")),
            SaudiPlace("hosp_king_fahd_albaha", "King Fahd Hospital Al-Baha", "مستشفى الملك فهد بالباحة", "Al-Baha • Al-Baha Province", "الباحة • منطقة الباحة", "Al-Baha", "الباحة", PlaceCategory.HOSPITAL, GeoPoint(20.0290, 41.4540), aliases = listOf("albaha hospital", "مستشفى الباحة")),
            SaudiPlace("hosp_prince_mutaib_sakaka", "Prince Mutaib Hospital Sakaka", "مستشفى الأمير متعب بن عبدالعزيز بسكاكا", "Sakaka • Al-Jouf", "سكاكا • الجوف", "Al-Jouf", "الجوف", PlaceCategory.HOSPITAL, GeoPoint(29.9615, 40.2195), aliases = listOf("sakaka hospital", "مستشفى سكاكا")),
            SaudiPlace("hosp_king_faisal_taif", "King Faisal Medical Complex Taif", "مجمع الملك فيصل الطبي بالطائف", "Taif • Makkah Province", "الطائف • مكة المكرمة", "Makkah", "مكة المكرمة", PlaceCategory.HOSPITAL, GeoPoint(21.2590, 40.4270), aliases = listOf("taif hospital", "مستشفى الطائف")),
            SaudiPlace("hosp_king_fahd_madinah", "King Fahd Hospital Madinah", "مستشفى الملك فهد بالمدينة المنورة", "Madinah • Madinah Province", "المدينة المنورة", "Madinah", "المدينة المنورة", PlaceCategory.HOSPITAL, GeoPoint(24.4425, 39.6315), aliases = listOf("madinah hospital", "مستشفى المدينة")),
            SaudiPlace("hosp_almoosa_ahsa", "Almoosa Specialist Hospital Al Ahsa", "مستشفى الموسى التخصصي بالأحساء", "Al Mubarraz • Al Ahsa", "المبرز • الأحساء", "Eastern Province", "المنطقة الشرقية", PlaceCategory.HOSPITAL, GeoPoint(25.4125, 49.5895), aliases = listOf("almoosa", "مستشفى الموسى")),

            SaudiPlace("pharm_nahdi_taif", "Nahdi Pharmacy — Taif", "صيدلية النهدي — الطائف", "Shihar • Taif", "شهار • الطائف", "Makkah", "مكة المكرمة", PlaceCategory.PHARMACY, GeoPoint(21.2580, 40.4105), aliases = listOf("nahdi taif", "النهدي الطائف")),
            SaudiPlace("pharm_nahdi_dammam", "Nahdi Pharmacy — Dammam", "صيدلية النهدي — الدمام", "Al Shati • Dammam", "حي الشاطئ • الدمام", "Eastern Province", "المنطقة الشرقية", PlaceCategory.PHARMACY, GeoPoint(26.4475, 50.1110), aliases = listOf("nahdi dammam", "النهدي الدمام")),
            SaudiPlace("pharm_dawaa_buraydah", "Al-Dawaa Pharmacy — Buraydah", "صيدلية الدواء — بريدة", "King Abdullah Rd • Buraydah", "طريق الملك عبدالله • بريدة", "Al-Qassim", "القصيم", PlaceCategory.PHARMACY, GeoPoint(26.3510, 43.9635), aliases = listOf("dawaa buraydah", "الدواء بريدة")),
            SaudiPlace("pharm_nahdi_abha", "Nahdi Pharmacy — Abha", "صيدلية النهدي — أبها", "King Abdulaziz Rd • Abha", "طريق الملك عبدالعزيز • أبها", "Asir", "عسير", PlaceCategory.PHARMACY, GeoPoint(18.2195, 42.5125), aliases = listOf("nahdi abha", "النهدي أبها")),
            SaudiPlace("pharm_nahdi_tabuk", "Nahdi Pharmacy — Tabuk", "صيدلية النهدي — تبوك", "King Faisal Rd • Tabuk", "طريق الملك فيصل • تبوك", "Tabuk", "تبوك", PlaceCategory.PHARMACY, GeoPoint(28.3935, 36.5555), aliases = listOf("nahdi tabuk", "النهدي تبوك")),
            SaudiPlace("pharm_dawaa_hail", "Al-Dawaa Pharmacy — Hail", "صيدلية الدواء — حائل", "King Saud Rd • Hail", "طريق الملك سعود • حائل", "Hail", "حائل", PlaceCategory.PHARMACY, GeoPoint(27.5120, 41.7185), aliases = listOf("dawaa hail", "الدواء حائل")),
            SaudiPlace("pharm_nahdi_jazan", "Nahdi Pharmacy — Jazan", "صيدلية النهدي — جازان", "Corniche Rd • Jazan", "الكورنيش • جازان", "Jazan", "جازان", PlaceCategory.PHARMACY, GeoPoint(16.8935, 42.5535), aliases = listOf("nahdi jazan", "النهدي جازان")),
            SaudiPlace("pharm_nahdi_najran", "Nahdi Pharmacy — Najran", "صيدلية النهدي — نجران", "King Abdulaziz Rd • Najran", "طريق الملك عبدالعزيز • نجران", "Najran", "نجران", PlaceCategory.PHARMACY, GeoPoint(17.5585, 44.2225), aliases = listOf("nahdi najran", "النهدي نجران")),
            SaudiPlace("pharm_nahdi_albaha", "Nahdi Pharmacy — Al-Baha", "صيدلية النهدي — الباحة", "King Fahd Rd • Al-Baha", "طريق الملك فهد • الباحة", "Al-Baha", "الباحة", PlaceCategory.PHARMACY, GeoPoint(20.0135, 41.4660), aliases = listOf("nahdi albaha", "النهدي الباحة")),
            SaudiPlace("pharm_dawaa_sakaka", "Al-Dawaa Pharmacy — Sakaka", "صيدلية الدواء — سكاكا", "King Saud Rd • Sakaka", "طريق الملك سعود • سكاكا", "Al-Jouf", "الجوف", PlaceCategory.PHARMACY, GeoPoint(29.9695, 40.2045), aliases = listOf("dawaa sakaka", "الدواء سكاكا")),
            SaudiPlace("pharm_dawaa_arar", "Al-Dawaa Pharmacy — Arar", "صيدلية الدواء — عرعر", "King Abdulaziz Rd • Arar", "طريق الملك عبدالعزيز • عرعر", "Northern Borders", "الحدود الشمالية", PlaceCategory.PHARMACY, GeoPoint(30.9755, 41.0365), aliases = listOf("dawaa arar", "الدواء عرعر")),

            SaudiPlace("hotel_intercon_taif", "InterContinental Taif", "فندق إنتركونتيننتال الطائف", "Airport Rd • Taif", "طريق المطار • الطائف", "Makkah", "مكة المكرمة", PlaceCategory.HOTEL, GeoPoint(21.3325, 40.4645), aliases = listOf("intercontinental taif", "إنتركونتيننتال الطائف")),
            SaudiPlace("hotel_radisson_buraydah", "Radisson Blu Hotel Buraydah", "فندق راديسون بلو بريدة", "King Abdullah Rd • Buraydah", "طريق الملك عبدالله • بريدة", "Al-Qassim", "القصيم", PlaceCategory.HOTEL, GeoPoint(26.3640, 43.9380), aliases = listOf("radisson buraydah", "راديسون بريدة")),
            SaudiPlace("hotel_hilton_tabuk", "Hilton Garden Inn Tabuk", "فندق هيلتون جاردن إن تبوك", "King Faisal Rd • Tabuk", "طريق الملك فيصل • تبوك", "Tabuk", "تبوك", PlaceCategory.HOTEL, GeoPoint(28.4045, 36.5390), aliases = listOf("hilton tabuk", "هيلتون تبوك")),
            SaudiPlace("hotel_millennium_hail", "Millennium Hail Hotel", "فندق ميلينيوم حائل", "Madinah Rd • Hail", "طريق المدينة • حائل", "Hail", "حائل", PlaceCategory.HOTEL, GeoPoint(27.4985, 41.6780), aliases = listOf("millennium hail", "ميلينيوم حائل")),
            SaudiPlace("hotel_radisson_jazan", "Radisson Blu Resort Jazan", "منتجع راديسون بلو جازان", "Corniche Rd • Jazan", "الكورنيش • جازان", "Jazan", "جازان", PlaceCategory.HOTEL, GeoPoint(16.9245, 42.5480), aliases = listOf("radisson jazan", "راديسون جازان")),
            SaudiPlace("hotel_hyatt_najran", "Park Inn by Radisson Najran", "فندق بارك إن نجران", "King Abdulaziz Rd • Najran", "طريق الملك عبدالعزيز • نجران", "Najran", "نجران", PlaceCategory.HOTEL, GeoPoint(17.5515, 44.2365), aliases = listOf("park inn najran", "فندق نجران")),
            SaudiPlace("hotel_swiss_albaha", "Swiss Spirit Hotel Al-Baha", "فندق سويس سبيريت الباحة", "King Abdulaziz Rd • Al-Baha", "طريق الملك عبدالعزيز • الباحة", "Al-Baha", "الباحة", PlaceCategory.HOTEL, GeoPoint(20.0175, 41.4590), aliases = listOf("swiss spirit albaha", "فندق الباحة")),
            SaudiPlace("hotel_raoum_sakaka", "Raoum Inn Sakaka", "فندق رؤوم إن سكاكا", "King Khalid Rd • Sakaka", "طريق الملك خالد • سكاكا", "Al-Jouf", "الجوف", PlaceCategory.HOTEL, GeoPoint(29.9725, 40.2140), aliases = listOf("raoum sakaka", "فندق سكاكا")),
            SaudiPlace("hotel_arar_palace", "Al-Jazeera Palace Hotel Arar", "فندق قصر الجزيرة عرعر", "Northern Ring • Arar", "عرعر • الحدود الشمالية", "Northern Borders", "الحدود الشمالية", PlaceCategory.HOTEL, GeoPoint(30.9765, 41.0335), aliases = listOf("arar hotel", "فندق عرعر")),

            SaudiPlace("cafe_half_million_narjis", "Half Million Coffee", "هاف مليون كافيه", "Al Narjis • Riyadh", "حي النرجس • الرياض", "Riyadh", "الرياض", PlaceCategory.CAFE, GeoPoint(24.8285, 46.6710), aliases = listOf("half million", "هاف مليون", "قهوة", "cafe")),
            SaudiPlace("cafe_starbucks_olaya", "Starbucks — Olaya", "ستاربكس — العليا", "Tahlia St • Riyadh", "شارع التحلية • الرياض", "Riyadh", "الرياض", PlaceCategory.CAFE, GeoPoint(24.6982, 46.6852), aliases = listOf("starbucks", "ستاربكس", "coffee")),
            SaudiPlace("cafe_dunkin_riyadh", "Dunkin' — Northern Ring", "دانكن — الدائري الشمالي", "Northern Ring • Riyadh", "الدائري الشمالي • الرياض", "Riyadh", "الرياض", PlaceCategory.CAFE, GeoPoint(24.7690, 46.6512), aliases = listOf("dunkin", "دانكن", "coffee")),
            SaudiPlace("cafe_barns_jeddah", "Barn's Coffee — Jeddah", "بارنز كافيه — جدة", "King Abdulaziz Rd • Jeddah", "طريق الملك عبدالعزيز • جدة", "Makkah", "مكة المكرمة", PlaceCategory.CAFE, GeoPoint(21.5842, 39.1245), aliases = listOf("barns", "بارنز", "قهوة")),

            SaudiPlace("groc_tamimi_narjis", "Tamimi Markets — Al Narjis", "أسواق التميمي — النرجس", "King Salman Rd • Riyadh", "طريق الملك سلمان • الرياض", "Riyadh", "الرياض", PlaceCategory.GROCERY, GeoPoint(24.8368, 46.6650), aliases = listOf("tamimi", "التميمي", "تموينات", "سوبرماركت")),
            SaudiPlace("groc_othaim_riyadh", "Al Othaim Markets", "أسواق عبدالله العثيم", "Al Yasmin • Riyadh", "حي الياسمين • الرياض", "Riyadh", "الرياض", PlaceCategory.GROCERY, GeoPoint(24.8190, 46.6540), aliases = listOf("othaim", "العثيم", "بقالة", "تموينات")),
            SaudiPlace("groc_panda_riyadh", "Hyper Panda — Olaya", "هايبر بنده — العليا", "Al Olaya • Riyadh", "العليا • الرياض", "Riyadh", "الرياض", PlaceCategory.GROCERY, GeoPoint(24.7395, 46.6780), aliases = listOf("panda", "بنده", "grocery")),
            SaudiPlace("groc_danube_jeddah", "Danube Market — Jeddah", "أسواق الدانوب — جدة", "Tahlia St • Jeddah", "شارع التحلية • جدة", "Makkah", "مكة المكرمة", PlaceCategory.GROCERY, GeoPoint(21.5648, 39.1520), aliases = listOf("danube", "الدانوب", "سوبرماركت")),

            // Offline Major Saudi Cemeteries
            SaudiPlace("cem_al_owd", "Al Owd Cemetery", "مقبرة العود", "Al Owd • Riyadh", "حي العود • الرياض", "Riyadh", "الرياض", PlaceCategory.CEMETERY, GeoPoint(24.6238, 46.7276), aliases = listOf("cemetery", "مقبرة", "العود")),
            SaudiPlace("cem_al_shamal", "Al Shamal Cemetery", "مقبرة الشمال", "North Riyadh • King Fahd Rd", "شمال الرياض • طريق الملك فهد", "Riyadh", "الرياض", PlaceCategory.CEMETERY, GeoPoint(24.8442, 46.6095), aliases = listOf("north cemetery", "مقبرة الشمال", "مقبرة")),
            SaudiPlace("cem_al_naseem", "Al Naseem Cemetery", "مقبرة النسيم", "East Riyadh • Al Naseem", "شرق الرياض • النسيم", "Riyadh", "الرياض", PlaceCategory.CEMETERY, GeoPoint(24.7254, 46.8475), aliases = listOf("naseem cemetery", "مقبرة النسيم", "مقبرة")),
            SaudiPlace("cem_south_riyadh", "South Riyadh Cemetery", "مقبرة جنوب الرياض", "Al Mansouriyah • Riyadh", "المنصورية • الرياض", "Riyadh", "الرياض", PlaceCategory.CEMETERY, GeoPoint(24.5732, 46.7478), aliases = listOf("south cemetery", "مقبرة جنوب الرياض")),
            SaudiPlace("cem_al_baqi", "Al-Baqi Cemetery", "مقبرة البقيع", "Al-Haram • Madinah", "المنطقة المركزية • المدينة المنورة", "Madinah", "المدينة المنورة", PlaceCategory.CEMETERY, GeoPoint(24.4673, 39.6164), aliases = listOf("baqi", "البقيع", "جنت البقيع", "مقبرة")),
            SaudiPlace("cem_al_mualla", "Al-Mu'alla Cemetery", "مقبرة المعلاة", "Al Hajun • Makkah", "الحجون • مكة المكرمة", "Makkah", "مكة المكرمة", PlaceCategory.CEMETERY, GeoPoint(21.4342, 39.8300), aliases = listOf("mualla", "المعلاة", "مقبرة")),
            SaudiPlace("cem_jeddah_faisaliyah", "Al Faisaliyah Cemetery", "مقبرة الفيصلية", "Al Faisaliyah • Jeddah", "حي الفيصلية • جدة", "Makkah", "مكة المكرمة", PlaceCategory.CEMETERY, GeoPoint(21.5594, 39.1765), aliases = listOf("jeddah cemetery", "مقبرة الفيصلية", "مقبرة")),
            SaudiPlace("cem_dammam", "Dammam Cemetery", "مقبرة الدمام", "Al Mazruiyah • Dammam", "الدمام • المنطقة الشرقية", "Eastern Province", "المنطقة الشرقية", PlaceCategory.CEMETERY, GeoPoint(26.4258, 50.1072), aliases = listOf("dammam cemetery", "مقبرة الدمام", "مقبرة"))
        ) + SaudiResidentialDirectory.residentialDistricts

    val knownSpeedCameras: List<SaudiSpeedCamera>
        get() = SaudiRadarDatabase.allSaudiCameras

    /**
     * All interactive custom-vector POI pinpoint categories rendered directly on the map.
     */
    val mapPoiCategories: Set<PlaceCategory> = setOf(
        PlaceCategory.MALL,
        PlaceCategory.GROCERY,
        PlaceCategory.RESTAURANT,
        PlaceCategory.CAFE,
        PlaceCategory.BOOKSTORE,
        PlaceCategory.PARK,
        PlaceCategory.HOTEL,
        PlaceCategory.SERVICED_APARTMENT,
        PlaceCategory.MOSQUE,
        PlaceCategory.HOSPITAL,
        PlaceCategory.PHARMACY,
        PlaceCategory.SCHOOL,
        PlaceCategory.UNIVERSITY,
        PlaceCategory.FUEL,
        PlaceCategory.AIRPORT,
        PlaceCategory.RAILWAY,
        PlaceCategory.BUS_STOP,
        PlaceCategory.CEMETERY
    )

    val mapPoiPlaces: List<SaudiPlace> by lazy {
        allPlaces.filter { it.category in mapPoiCategories }
    }

    // Real 3D Landmark & Urban District Building Footprints for Mode A 3D Navigation
    val buildings3D: List<BuildingFootprint3D> = listOf(
        BuildingFootprint3D("b_kingdom", "Kingdom Centre", "برج المملكة", GeoPoint(24.7113, 46.6744), 75.0, 55.0, 302.0, 0xFF0B6B4F),
        BuildingFootprint3D("b_faisaliyah", "Al Faisaliyah Tower", "برج الفيصلية", GeoPoint(24.6905, 46.6853), 65.0, 65.0, 267.0, 0xFFC59632),
        BuildingFootprint3D("b_kafd_pif", "PIF Tower KAFD", "برج صندوق الاستثمارات العامة", GeoPoint(24.7648, 46.6410), 70.0, 70.0, 385.0, 0xFF0B6B4F),
        BuildingFootprint3D("b_kafd_2", "KAFD Parcel 3.04", "مركز الملك عبدالله المالي", GeoPoint(24.7670, 46.6435), 55.0, 55.0, 210.0, 0xFFC59632),
        BuildingFootprint3D("b_kafd_3", "KAFD CMA Tower", "برج هيئة السوق المالية", GeoPoint(24.7628, 46.6392), 58.0, 58.0, 240.0, 0xFF0B6B4F),
        BuildingFootprint3D("b_olaya_1", "Olaya Towers", "أبراج العليا", GeoPoint(24.6980, 46.6820), 50.0, 45.0, 170.0, 0xFFC59632),
        BuildingFootprint3D("b_olaya_2", "Al Rajhi Tower", "برج الراجحي", GeoPoint(24.7180, 46.6710), 52.0, 48.0, 205.0, 0xFF0B6B4F),
        BuildingFootprint3D("b_majdoul", "Burj Al Majdoul", "برج مجدول", GeoPoint(24.7458, 46.6525), 55.0, 55.0, 244.0, 0xFFC59632),
        BuildingFootprint3D("b_clock_tower", "Makkah Clock Royal Tower", "برج ساعة مكة الملكي", GeoPoint(21.4187, 39.8261), 95.0, 95.0, 601.0, 0xFF0B6B4F),
        BuildingFootprint3D("b_haram_north", "Grand Mosque Expansion", "توسعة المسجد الحرام", GeoPoint(21.4252, 39.8258), 160.0, 120.0, 75.0, 0xFFC59632),
        BuildingFootprint3D("b_jed_headquarters", "Headquarters Business Park", "برج الهيدكوارترز", GeoPoint(21.6050, 39.1086), 60.0, 50.0, 240.0, 0xFF0B6B4F),
        BuildingFootprint3D("b_jed_aljawharah", "Al Jawharah Tower", "برج الجوهرة", GeoPoint(21.5880, 39.1105), 50.0, 50.0, 187.0, 0xFFC59632),
        BuildingFootprint3D("b_madinah_haram", "Prophet's Mosque Complex", "المسجد النبوي الشريف", GeoPoint(24.4672, 39.6112), 180.0, 150.0, 85.0, 0xFF0B6B4F),
        BuildingFootprint3D("b_ithra", "Ithra Cultural Center", "مركز إثراء", GeoPoint(26.3358, 50.1211), 90.0, 70.0, 90.0, 0xFF0B6B4F),
        BuildingFootprint3D("b_khobar_water", "Khobar Waterfront Towers", "أبراج واجهة الخبر", GeoPoint(26.2905, 50.2190), 55.0, 45.0, 145.0, 0xFFC59632),
        BuildingFootprint3D("b_maraya", "Maraya Mirrored Hall", "قاعة مرايا", GeoPoint(26.6876, 37.9682), 97.0, 97.0, 26.0, 0xFFC59632),
        BuildingFootprint3D("b_tamkeen", "Tamkeen Tower", "برج تمكين", GeoPoint(24.8102, 46.6388), 54.0, 50.0, 258.0, 0xFF0B6B4F),
        BuildingFootprint3D("b_rafal", "Burj Rafal", "برج رافال", GeoPoint(24.7924, 46.6316), 56.0, 52.0, 308.0, 0xFFC59632),
        BuildingFootprint3D("b_nakheel_tower", "Al Nakheel Tower", "برج النخيل", GeoPoint(24.7695, 46.6212), 52.0, 48.0, 200.0, 0xFF0B6B4F),
        BuildingFootprint3D("b_kafd_wtc", "KAFD World Trade Center", "مركز التجارة العالمي كافد", GeoPoint(24.7662, 46.6422), 54.0, 52.0, 304.0, 0xFFC59632),
        BuildingFootprint3D("b_kafd_tadawul", "KAFD Tadawul Tower", "برج تداول كافد", GeoPoint(24.7640, 46.6398), 52.0, 48.0, 219.0, 0xFF0B6B4F),
        BuildingFootprint3D("b_riyadh_tv", "Riyadh TV Tower", "برج تلفزيون الرياض", GeoPoint(24.6447, 46.6968), 32.0, 32.0, 170.0, 0xFFC59632),
        BuildingFootprint3D("b_hamad_tower", "Hamad Tower", "برج حمد", GeoPoint(24.6962, 46.6876), 48.0, 46.0, 170.0, 0xFF0B6B4F),
        BuildingFootprint3D("b_jed_kings_road", "King's Road Tower", "برج طريق الملك", GeoPoint(21.5646, 39.1180), 56.0, 50.0, 165.0, 0xFF0B6B4F),
        BuildingFootprint3D("b_jed_lamar", "Lamar Towers Jeddah", "أبراج لمار جدة", GeoPoint(21.6001, 39.1088), 58.0, 52.0, 300.0, 0xFFC59632),
        BuildingFootprint3D("b_makkah_safa", "Abraj Al Bait Safa Tower", "برج الصفا أبراج البيت", GeoPoint(21.4193, 39.8276), 54.0, 50.0, 260.0, 0xFFC59632),
        BuildingFootprint3D("b_makkah_marwa", "Abraj Al Bait Marwa Tower", "برج المروة أبراج البيت", GeoPoint(21.4191, 39.8245), 54.0, 50.0, 260.0, 0xFFC59632),
        BuildingFootprint3D("b_khobar_alturki", "Al Turki Business Park", "برج التركي للأعمال", GeoPoint(26.3162, 50.1945), 52.0, 48.0, 125.0, 0xFF0B6B4F)
    )
}
