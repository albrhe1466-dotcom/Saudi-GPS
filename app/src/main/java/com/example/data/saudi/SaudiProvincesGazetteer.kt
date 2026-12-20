package com.example.data.saudi

import com.example.model.GeoPoint
import com.example.model.PlaceCategory
import com.example.model.SaudiPlace
import com.example.model.SaudiSpeedCamera

/**
 * Comprehensive Offline All-Saudi Gazetteer covering all 13 Provinces, Governorates,
 * Cities, Towns, Villages, Megaprojects, and Major Highway Speed-Camera Corridors (Saher).
 * 100% offline-bundled for instant bilingual Arabic & English search and GPS routing.
 */
object SaudiProvincesGazetteer {

    val allProvincesAndTowns: List<SaudiPlace> = listOf(
        // === 1. RIYADH PROVINCE (منطقة الرياض) ===
        town("t_alkharj", "Al Kharj", "الخرج", "Riyadh", "الرياض", 24.1556, 47.3346, listOf("kharj", "السيح")),
        town("t_diriyah", "Diriyah", "الدرعية", "Riyadh", "الرياض", 24.7341, 46.5772, listOf("addariyah", "ad diriyah")),
        town("t_majmaah", "Al Majma'ah", "المجمعة", "Riyadh", "الرياض", 25.9039, 45.3456, listOf("majmaah", "sudair", "سدير")),
        town("t_dawadmi", "Al Dawadmi", "الدوادمي", "Riyadh", "الرياض", 24.5071, 44.3924, listOf("dawadmi")),
        town("t_zulfi", "Al Zulfi", "الزلفي", "Riyadh", "الرياض", 26.2994, 44.8154, listOf("zulfi")),
        town("t_shaqra", "Shaqra", "شقراء", "Riyadh", "الرياض", 25.2475, 45.2525, listOf("washm", "الوشم")),
        town("t_quwayiyah", "Al Quway'iyah", "القويعية", "Riyadh", "الرياض", 24.0737, 45.2806, listOf("quwayiyah")),
        town("t_wadi_dawasir", "Wadi Al Dawasir", "وادي الدواسر", "Riyadh", "الرياض", 20.4648, 44.7824, listOf("dawasir")),
        town("t_aflaj", "Al Aflaj (Layla)", "الأفلاج (ليلى)", "Riyadh", "الرياض", 22.2896, 46.7347, listOf("layla", "aflaj")),
        town("t_afif", "Afif", "عفيف", "Riyadh", "الرياض", 23.9065, 42.9172, listOf("afif")),
        town("t_hotat", "Hotat Bani Tamim", "حوطة بني تميم", "Riyadh", "الرياض", 23.4682, 46.8440, listOf("hawtah", "حوطة")),
        town("t_hariq", "Al Hariq", "الحريق", "Riyadh", "الرياض", 23.6258, 46.5177, listOf("hariq")),
        town("t_muzahimiyah", "Al Muzahimiyah", "المزاحمية", "Riyadh", "الرياض", 24.4748, 46.2712, listOf("qiddiya", "القدية")),
        town("t_qiddiya", "Qiddiya City", "القدية", "Riyadh", "الرياض", 24.5975, 46.3455, listOf("qiddiya", "six flags")),
        town("t_huraymla", "Huraymla", "حريملاء", "Riyadh", "الرياض", 25.1257, 46.1243, listOf("huraymila")),
        town("t_thadiq", "Thadiq", "ثادق", "Riyadh", "الرياض", 25.2916, 45.8712, listOf("thadiq")),
        town("t_rumah", "Rumah", "رماح", "Riyadh", "الرياض", 25.5612, 47.1636, listOf("rumah", "rawdat khuraim")),
        town("t_marat", "Marat", "مرات", "Riyadh", "الرياض", 25.0702, 45.4616, listOf("marat")),
        town("t_ghat", "Al Ghat", "الغاط", "Riyadh", "الرياض", 26.0268, 44.9609, listOf("ghat")),
        town("t_sulayyil", "As Sulayyil", "السليل", "Riyadh", "الرياض", 20.4596, 45.5735, listOf("sulayyil")),
        town("t_dilam", "Al Dilam", "الدلم", "Riyadh", "الرياض", 23.9896, 47.1627, listOf("dilam")),
        town("t_dharma", "Dhurma", "ضرما", "Riyadh", "الرياض", 24.6114, 46.1268, listOf("dhurma")),
        town("t_rain", "Al Rayn", "الرين", "Riyadh", "الرياض", 23.5484, 45.4979, listOf("rayn")),

        // === 2. MAKKAH PROVINCE (منطقة مكة المكرمة) ===
        town("t_rabigh", "Rabigh", "رابغ", "Makkah", "مكة المكرمة", 22.7986, 39.0349, listOf("rabigh")),
        town("t_kaec", "King Abdullah Economic City", "مدينة الملك عبدالله الاقتصادية", "Makkah", "مكة المكرمة", 22.4322, 39.1045, listOf("kaec", "bay la sun")),
        town("t_qunfudhah", "Al Qunfudhah", "القنفذة", "Makkah", "مكة المكرمة", 19.1281, 41.0787, listOf("qunfudhah")),
        town("t_lith", "Al Lith", "الليث", "Makkah", "مكة المكرمة", 20.1494, 40.2722, listOf("lith")),
        town("t_khulais", "Khulais", "خليص", "Makkah", "مكة المكرمة", 22.1539, 39.3189, listOf("khulais")),
        town("t_jumum", "Al Jumum", "الجموم", "Makkah", "مكة المكرمة", 21.6169, 39.6981, listOf("jumum")),
        town("t_kamil", "Al Kamil", "الكامل", "Makkah", "مكة المكرمة", 22.2125, 39.9462, listOf("kamil")),
        town("t_ranyah", "Ranyah", "رنية", "Makkah", "مكة المكرمة", 21.2535, 42.8453, listOf("ranyah")),
        town("t_turbah", "Turbah", "تربة", "Makkah", "مكة المكرمة", 21.2133, 41.6331, listOf("turbah")),
        town("t_khurma", "Al Khurma", "الخرمة", "Makkah", "مكة المكرمة", 21.9086, 42.0339, listOf("khurma")),
        town("t_muwayh", "Al Muwayh", "المويه", "Makkah", "مكة المكرمة", 22.4333, 41.7583, listOf("muwayh")),
        town("t_adham", "Adham", "أضم", "Makkah", "مكة المكرمة", 20.4744, 40.8622, listOf("adham")),
        town("t_bahrah", "Bahrah", "بحرة", "Makkah", "مكة المكرمة", 21.4017, 39.4508, listOf("bahrah")),
        town("t_thuwal", "Thuwal", "ثول", "Makkah", "مكة المكرمة", 22.2836, 39.1041, listOf("thuwal")),
        town("t_alhada", "Al Hada", "الهدا", "Makkah", "مكة المكرمة", 21.3653, 40.2785, listOf("hada", "taif mountain")),
        town("t_shafa", "Al Shafa", "الشفا", "Makkah", "مكة المكرمة", 21.0764, 40.3652, listOf("shafa")),

        // === 3. MADINAH PROVINCE (منطقة المدينة المنورة) ===
        town("t_yanbu", "Yanbu", "ينبع", "Madinah", "المدينة المنورة", 24.0895, 38.0618, listOf("yanbu industrial", "ينبع الصناعية")),
        town("t_badr", "Badr", "بدر", "Madinah", "المدينة المنورة", 23.7805, 38.7905, listOf("badr")),
        town("t_khaybar", "Khaybar", "خيبر", "Madinah", "المدينة المنورة", 25.6986, 39.2939, listOf("khaybar")),
        town("t_henakiyah", "Al Henakiyah", "الحناكية", "Madinah", "المدينة المنورة", 24.8569, 40.5061, listOf("hinakiyah")),
        town("t_mahd", "Mahd Al Dhahab", "مهد الذهب", "Madinah", "المدينة المنورة", 23.5050, 40.8586, listOf("mahd")),
        town("t_ais", "Al Ais", "العيص", "Madinah", "المدينة المنورة", 25.0753, 38.0975, listOf("ais")),
        town("t_wadi_fara", "Wadi Al Fara", "وادي الفرع", "Madinah", "المدينة المنورة", 23.3461, 39.6714, listOf("wadi fara")),

        // === 4. EASTERN PROVINCE (المنطقة الشرقية) ===
        town("t_jubail", "Al Jubail", "الجبيل", "Eastern Province", "المنطقة الشرقية", 27.0174, 49.6225, listOf("jubail industrial", "الجبيل الصناعية")),
        town("t_qatif", "Al Qatif", "القطيف", "Eastern Province", "المنطقة الشرقية", 26.5196, 50.0115, listOf("qatif")),
        town("t_ras_tanura", "Ras Tanura", "رأس تنورة", "Eastern Province", "المنطقة الشرقية", 26.7097, 50.0628, listOf("ras tanura")),
        town("t_safwa", "Safwa", "صفوى", "Eastern Province", "المنطقة الشرقية", 26.6524, 49.9565, listOf("safwa")),
        town("t_saihat", "Saihat", "سيهات", "Eastern Province", "المنطقة الشرقية", 26.4750, 50.0417, listOf("saihat")),
        town("t_tarout", "Tarout Island", "جزيرة تاروت", "Eastern Province", "المنطقة الشرقية", 26.5718, 50.0680, listOf("tarout")),
        town("t_khafji", "Al Khafji", "الخفجي", "Eastern Province", "المنطقة الشرقية", 28.4391, 48.4913, listOf("khafji")),
        town("t_hafr", "Hafr Al Batin", "حفر الباطن", "Eastern Province", "المنطقة الشرقية", 28.4328, 45.9708, listOf("hafr al batin", "hafar")),
        town("t_qaisumah", "Al Qaisumah", "القيصومة", "Eastern Province", "المنطقة الشرقية", 28.3112, 46.1273, listOf("qaisumah")),
        town("t_abqaiq", "Buqayq (Abqaiq)", "بقيق", "Eastern Province", "المنطقة الشرقية", 25.9371, 49.6672, listOf("abqaiq", "buqayq")),
        town("t_nairyah", "Al Nairyah", "النعيرية", "Eastern Province", "المنطقة الشرقية", 27.4694, 48.4883, listOf("nairyah")),
        town("t_qaryat_ulya", "Qaryat Al Ulya", "قرية العليا", "Eastern Province", "المنطقة الشرقية", 27.5586, 47.7058, listOf("qaryat")),
        town("t_mubarraz", "Al Mubarraz", "المبرز", "Eastern Province", "المنطقة الشرقية", 25.4077, 49.5903, listOf("mubarraz", "ahsa")),
        town("t_oyoun", "Al Oyoun", "العيون", "Eastern Province", "المنطقة الشرقية", 25.5886, 49.5986, listOf("oyoun")),
        town("t_udeid", "Al Udeid (Salwa)", "العديد (سلوى)", "Eastern Province", "المنطقة الشرقية", 24.7392, 50.7422, listOf("salwa", "udeid")),

        // === 5. AL-QASSIM PROVINCE (منطقة القصيم) ===
        town("t_unaizah", "Unaizah", "عنيزة", "Al-Qassim", "القصيم", 26.0840, 43.9935, listOf("onaizah", "unaizah")),
        town("t_arrass", "Ar Rass", "الرس", "Al-Qassim", "القصيم", 25.8694, 43.4973, listOf("rass")),
        town("t_bukayriyah", "Al Bukayriyah", "البكيرية", "Al-Qassim", "القصيم", 26.1444, 43.6593, listOf("bukayriyah")),
        town("t_mithnab", "Al Mithnab", "المذنب", "Al-Qassim", "القصيم", 25.8601, 44.2223, listOf("mithnab")),
        town("t_badayi", "Al Badayi", "البدائع", "Al-Qassim", "القصيم", 26.0005, 43.7269, listOf("badayi")),
        town("t_asyah", "Al Asyah", "الأسياح", "Al-Qassim", "القصيم", 26.7591, 44.2055, listOf("asyah")),
        town("t_uyun_jiwa", "Uyun Al Jiwa", "عيون الجواء", "Al-Qassim", "القصيم", 26.5025, 43.6358, listOf("uyun")),
        town("t_riyadh_khabra", "Riyadh Al Khabra", "رياض الخبراء", "Al-Qassim", "القصيم", 26.0642, 43.5503, listOf("khabra")),
        town("t_nabhaniyah", "Al Nabhaniyah", "النبهانية", "Al-Qassim", "القصيم", 25.8548, 43.0631, listOf("nabhaniyah")),

        // === 6. ASIR PROVINCE (منطقة عسير) ===
        town("t_khamis", "Khamis Mushait", "خميس مشيط", "Asir", "عسير", 18.3066, 42.7296, listOf("khamis")),
        town("t_bisha", "Bisha", "بيشة", "Asir", "عسير", 20.0005, 42.6052, listOf("bisha")),
        town("t_mahayil", "Mahayil Asir", "محايل عسير", "Asir", "عسير", 18.5458, 42.0493, listOf("mahayil", "muhayil")),
        town("t_namas", "Al Namas", "النماص", "Asir", "عسير", 19.1211, 42.1325, listOf("namas")),
        town("t_sarat_abidah", "Sarat Abidah", "سراة عبيدة", "Asir", "عسير", 18.0819, 43.1333, listOf("sarat")),
        town("t_dhahran_janub", "Dhahran Al Janub", "ظهران الجنوب", "Asir", "عسير", 17.6697, 43.5122, listOf("dhahran janub")),
        town("t_ahad_rufaidah", "Ahad Rufaidah", "أحد رفيدة", "Asir", "عسير", 18.2068, 42.8384, listOf("rufaidah")),
        town("t_tathlith", "Tathlith", "تثليث", "Asir", "عسير", 19.5381, 43.5144, listOf("tathlith")),
        town("t_tanomah", "Tanomah", "تنومة", "Asir", "عسير", 18.9261, 42.1722, listOf("tanomah")),
        town("t_bareq", "Bareq", "بارق", "Asir", "عسير", 18.9261, 41.9369, listOf("bareq")),
        town("t_majardah", "Al Majardah", "المجاردة", "Asir", "عسير", 19.1244, 41.9231, listOf("majardah")),

        // === 7. TABUK PROVINCE (منطقة تبوك) ===
        town("t_neom", "NEOM / The Line", "نيوم / ذا لاين", "Tabuk", "تبوك", 28.2500, 35.1100, listOf("neom", "the line", "oxagon", "sharma")),
        town("t_trojena", "Trojena (NEOM)", "تروجينا (نيوم)", "Tabuk", "تبوك", 28.6500, 35.3300, listOf("trojena")),
        town("t_umluj", "Umluj", "أملج", "Tabuk", "تبوك", 25.0213, 37.2685, listOf("umluj", "red sea", "البحر الأحمر")),
        town("t_alwajh", "Al Wajh", "الوجه", "Tabuk", "تبوك", 26.2455, 36.4525, listOf("wajh", "amaala")),
        town("t_duba", "Duba", "ضباء", "Tabuk", "تبوك", 27.3513, 35.6901, listOf("duba")),
        town("t_haql", "Haql", "حقل", "Tabuk", "تبوك", 29.2916, 34.9462, listOf("haql")),
        town("t_tayma", "Tayma", "تيماء", "Tabuk", "تبوك", 27.6226, 38.5439, listOf("tayma")),
        town("t_albada", "Al Bada", "البدع", "Tabuk", "تبوك", 28.4975, 35.0128, listOf("bada", "magna")),

        // === 8. HAIL PROVINCE (منطقة حائل) ===
        town("t_baqaa", "Baqaa", "بقعاء", "Hail", "حائل", 27.8936, 42.3922, listOf("baqaa")),
        town("t_ghazalah", "Al Ghazalah", "الغزالة", "Hail", "حائل", 26.7897, 41.3125, listOf("ghazalah")),
        town("t_shinan", "Al Shinan", "الشنان", "Hail", "حائل", 27.1717, 42.4419, listOf("shinan")),
        town("t_mawqaq", "Mawqaq", "موقق", "Hail", "حائل", 27.3814, 41.1869, listOf("mawqaq")),
        town("t_hait", "Al Hait", "الحائط", "Hail", "حائل", 25.9889, 40.4686, listOf("hait")),
        town("t_shamli", "Al Shamli", "الشملي", "Hail", "حائل", 26.8511, 40.2511, listOf("shamli")),
        town("t_samira", "Samira", "سميراء", "Hail", "حائل", 26.4892, 42.1269, listOf("samira")),

        // === 9. NORTHERN BORDERS PROVINCE (منطقة الحدود الشمالية) ===
        town("t_rafha", "Rafha", "رفحاء", "Northern Borders", "الحدود الشمالية", 29.6274, 43.4950, listOf("rafha")),
        town("t_turaif", "Turaif", "طريف", "Northern Borders", "الحدود الشمالية", 31.6778, 38.6637, listOf("turaif", "waad al shamal")),
        town("t_uwayqilah", "Al Uwayqilah", "العويقيلة", "Northern Borders", "الحدود الشمالية", 30.3358, 42.2481, listOf("uwayqilah")),

        // === 10. JAZAN PROVINCE (منطقة جازان) ===
        town("t_sabya", "Sabya", "صبيا", "Jazan", "جازان", 17.1495, 42.6254, listOf("sabya")),
        town("t_abu_arish", "Abu Arish", "أبو عريش", "Jazan", "جازان", 16.9689, 42.8325, listOf("abu arish")),
        town("t_samtah", "Samtah", "صامطة", "Jazan", "جازان", 16.5967, 42.9439, listOf("samtah")),
        town("t_baysh", "Baysh", "بيش", "Jazan", "جازان", 17.3764, 42.5408, listOf("baysh")),
        town("t_addarb", "Ad Darb", "الدرب", "Jazan", "جازان", 17.7219, 42.2539, listOf("darb")),
        town("t_ahad_masarihah", "Ahad Al Masarihah", "أحد المسارحة", "Jazan", "جازان", 16.7097, 42.9553, listOf("masarihah")),
        town("t_farasan", "Farasan Island", "جزر فرسان", "Jazan", "جازان", 16.7022, 42.1183, listOf("farasan")),
        town("t_fayfa", "Fayfa Mountains", "جبال فيفاء", "Jazan", "جازان", 17.2650, 43.1061, listOf("fayfa", "faifa")),
        town("t_damad", "Damad", "ضمد", "Jazan", "جازان", 17.1050, 42.7717, listOf("damad")),
        town("t_dayer", "Al Dayer", "الداير (بني مالك)", "Jazan", "جازان", 17.3408, 43.1511, listOf("dayer")),

        // === 11. NAJRAN PROVINCE (منطقة نجران) ===
        town("t_sharurah", "Sharurah", "شرورة", "Najran", "نجران", 17.4851, 47.1162, listOf("sharurah")),
        town("t_habuna", "Habuna", "حبونا", "Najran", "نجران", 17.8586, 44.0358, listOf("habuna")),
        town("t_badr_janub", "Badr Al Janub", "بدر الجنوب", "Najran", "نجران", 17.7911, 43.7339, listOf("badr janub")),
        town("t_yadamah", "Yadamah", "يدمة", "Najran", "نجران", 18.4369, 44.1603, listOf("yadamah")),
        town("t_thar", "Thar", "ثار", "Najran", "نجران", 17.9519, 44.1725, listOf("thar")),
        town("t_khubash", "Khubash", "خباش", "Najran", "نجران", 17.5472, 44.7169, listOf("khubash")),

        // === 12. AL-BAHA PROVINCE (منطقة الباحة) ===
        town("t_baljurashi", "Baljurashi", "بلجرشي", "Al-Baha", "الباحة", 19.8594, 41.5572, listOf("baljurashi")),
        town("t_mandaq", "Al Mandaq", "المندق", "Al-Baha", "الباحة", 20.1578, 41.2875, listOf("mandaq")),
        town("t_makhwah", "Al Makhwah", "المخواة", "Al-Baha", "الباحة", 19.7789, 41.4394, listOf("makhwah")),
        town("t_qilwah", "Qilwah", "قلوة", "Al-Baha", "الباحة", 19.9514, 41.2414, listOf("qilwah")),
        town("t_aqiq", "Al Aqiq", "العقيق", "Al-Baha", "الباحة", 20.2683, 41.6589, listOf("aqiq")),
        town("t_qura", "Al Qura", "القرى", "Al-Baha", "الباحة", 20.1419, 41.4258, listOf("qura")),

        // === 13. AL-JOUF PROVINCE (منطقة الجوف) ===
        town("t_dumat", "Dumat Al Jandal", "دومة الجندل", "Al-Jouf", "الجوف", 29.8117, 39.8672, listOf("dumat", "domat")),
        town("t_qurayyat", "Al Qurayyat", "القريات", "Al-Jouf", "الجوف", 31.3318, 37.3428, listOf("qurayyat", "gurayat")),
        town("t_tubarjal", "Tubarjal", "طبرجل", "Al-Jouf", "الجوف", 30.4997, 38.2156, listOf("tubarjal")),
        town("t_suwayr", "Suwayr", "صوير", "Al-Jouf", "الجوف", 30.1231, 40.3711, listOf("suwayr")),
        town("t_haditha", "Al Haditha", "الحديثة", "Al-Jouf", "الجوف", 31.4642, 37.1367, listOf("haditha", "jordan border")),
        town("t_mayqu", "Mayqu", "ميقوع", "Al-Jouf", "الجوف", 29.8780, 38.4930, listOf("mayqu")),

        // === ADDITIONAL TOWNS, VILLAGES & DISTRICTS ACROSS ALL 13 PROVINCES ===
        // Riyadh Villages & Sub-districts
        town("t_sajir", "Sajir", "ساجر", "Riyadh", "الرياض", 25.1825, 44.5997, listOf("sajir")),
        town("t_tumair", "Tumair", "تمير", "Riyadh", "الرياض", 25.7028, 45.8658, listOf("tumair")),
        town("t_hautat_sudair", "Hautat Sudair", "حوطة سدير", "Riyadh", "الرياض", 25.5950, 45.6236, listOf("sudair", "hautat sudair")),
        town("t_artawiyah", "Al Artawiyah", "الأرطاوية", "Riyadh", "الرياض", 26.5050, 45.3442, listOf("artawiyah")),
        town("t_nufi", "Al Nafi", "نفي", "Riyadh", "الرياض", 25.1342, 43.9478, listOf("nafi", "nufi")),
        town("t_albijadiyah", "Al Bijadiyah", "البجادية", "Riyadh", "الرياض", 24.3078, 43.7336, listOf("bijadiyah")),
        town("t_hayathim", "Al Hayathim", "الهياثم", "Riyadh", "الرياض", 24.1672, 47.2417, listOf("hayathim")),
        town("t_uyaynah", "Al Uyaynah", "العيينة", "Riyadh", "الرياض", 24.9061, 46.3894, listOf("uyaynah", "jubailah")),
        town("t_ushayqir", "Ushaiger Heritage Village", "أشيقر", "Riyadh", "الرياض", 25.3422, 45.1856, listOf("ushaiger", "ushayqir")),
        town("t_jalajil", "Jalajil", "جلاجل", "Riyadh", "الرياض", 25.6761, 45.4561, listOf("jalajil")),
        // Makkah Smaller Towns & Villages
        town("t_masturah", "Masturah", "مستورة", "Makkah", "مكة المكرمة", 23.0919, 38.8553, listOf("masturah")),
        town("t_mudhaylif", "Al Mudhaylif", "المظيلف", "Makkah", "مكة المكرمة", 19.5322, 41.0531, listOf("mudhaylif")),
        town("t_qouz", "Al Qouz", "القوز", "Makkah", "مكة المكرمة", 18.9261, 41.3264, listOf("qouz")),
        town("t_hali", "Hali", "حلي", "Makkah", "مكة المكرمة", 18.7583, 41.4092, listOf("hali")),
        town("t_maysan", "Maysan", "ميسان", "Makkah", "مكة المكرمة", 20.7458, 40.8222, listOf("maysan")),
        town("t_ashirah", "Ashirah", "عشيرة", "Makkah", "مكة المكرمة", 21.7586, 40.6319, listOf("ashirah")),
        town("t_dhalam", "Dhalam", "ظلم", "Makkah", "مكة المكرمة", 22.7219, 42.1714, listOf("dhalam")),
        // Madinah Smaller Towns & Villages
        town("t_yanbu_nakhl", "Yanbu Al Nakhl", "ينبع النخل", "Madinah", "المدينة المنورة", 24.3831, 38.4272, listOf("yanbu nakhl")),
        town("t_um_lajj_alula", "Al Ula Old Town", "العلا", "Madinah", "المدينة المنورة", 26.6084, 37.9232, listOf("alula", "hegra", "مدائن صالح")),
        town("t_salsalah", "As Salsalah", "الصلصلة", "Madinah", "المدينة المنورة", 25.3247, 39.3278, listOf("salsalah")),
        town("t_musayjid", "Al Musayjid", "المسيجيد", "Madinah", "المدينة المنورة", 24.0886, 39.0922, listOf("musayjid")),
        town("t_rayyis", "Ar Rayyis", "الرايس", "Madinah", "المدينة المنورة", 23.5886, 38.6108, listOf("rayyis")),
        // Eastern Province Villages & Coastal Towns
        town("t_anak", "Anak", "عنك", "Eastern Province", "المنطقة الشرقية", 26.5214, 50.0369, listOf("anak")),
        town("t_awamiyah", "Al Awamiyah", "العوامية", "Eastern Province", "المنطقة الشرقية", 26.5881, 49.9839, listOf("awamiyah")),
        town("t_haradh", "Haradh", "حرض", "Eastern Province", "المنطقة الشرقية", 24.1456, 49.0653, listOf("haradh")),
        town("t_shubah", "Uthmaniyah", "العثمانية", "Eastern Province", "المنطقة الشرقية", 25.1844, 49.3075, listOf("uthmaniyah")),
        town("t_sarrar", "As Sarrar", "الصرار", "Eastern Province", "المنطقة الشرقية", 26.9814, 48.3686, listOf("sarrar")),
        town("t_khurais", "Khurais", "خريص", "Eastern Province", "المنطقة الشرقية", 25.0764, 48.0342, listOf("khurais")),
        town("t_batha", "Al Batha", "البطحاء", "Eastern Province", "المنطقة الشرقية", 24.1328, 51.5944, listOf("batha", "uae border")),
        // Qassim Villages
        town("t_dariyah_q", "Dariyah (Qassim)", "ضرية", "Al-Qassim", "القصيم", 24.7169, 42.9122, listOf("dariyah qassim")),
        town("t_uqla_suqur", "Uqlat As Suqur", "عقلة الصقور", "Al-Qassim", "القصيم", 25.8389, 42.1922, listOf("uqlat")),
        town("t_shimasiah", "Ash Shimasiyah", "الشماسية", "Al-Qassim", "القصيم", 26.3228, 44.2703, listOf("shimasiyah")),
        town("t_fawarah", "Al Fawwarah", "الفوارة", "Al-Qassim", "القصيم", 26.0772, 42.6606, listOf("fawwarah")),
        town("t_qubah", "Qubah", "قبة", "Al-Qassim", "القصيم", 27.4050, 44.3311, listOf("qubah")),
        // Asir Villages & Highland Towns
        town("t_rijal_almaa", "Rijal Almaa", "رجال ألمع", "Asir", "عسير", 18.2108, 42.2736, listOf("rijal almaa", "heritage")),
        town("t_balqarn", "Balqarn (Sabt Al Alaya)", "بلقرن (سبت العلايا)", "Asir", "عسير", 19.5858, 41.9469, listOf("balqarn", "sabt al alaya")),
        town("t_harajah", "Al Harajah", "الحرجة", "Asir", "عسير", 17.9261, 43.3622, listOf("harajah")),
        town("t_birk", "Al Birk", "البرك", "Asir", "عسير", 18.2156, 41.5297, listOf("birk")),
        town("t_amwah", "Al Amwah", "الأمواه", "Asir", "عسير", 18.7025, 43.5886, listOf("amwah")),
        town("t_billahmar", "Billasmar & Billahmar", "بللحمر وبللسمر", "Asir", "عسير", 18.7867, 42.2533, listOf("billasmar", "billahmar")),
        // Tabuk, Hail, Northern Borders Villages
        town("t_sharma", "Sharma", "شرما", "Tabuk", "تبوك", 28.0197, 35.2494, listOf("sharma")),
        town("t_qaliba", "Al Qalibah", "القليبة", "Tabuk", "تبوك", 28.3958, 37.6844, listOf("qalibah")),
        town("t_halat_ammar", "Halat Ammar", "حالة عمار", "Tabuk", "تبوك", 29.1583, 36.0711, listOf("halat ammar")),
        town("t_jubbah", "Jubbah", "جبة", "Hail", "حائل", 28.0108, 40.9389, listOf("jubbah", "rock art")),
        town("t_sulaymi", "As Sulaymi", "السليمي", "Hail", "حائل", 26.2086, 41.3631, listOf("sulaymi")),
        town("t_fayd", "Fayd", "فيد", "Hail", "حائل", 27.1169, 42.5214, listOf("fayd")),
        town("t_linah", "Linah", "لينة", "Northern Borders", "الحدود الشمالية", 28.7611, 43.7436, listOf("linah")),
        town("t_hazm_jalamid", "Hazm Al Jalamid", "حزم الجلاميد", "Northern Borders", "الحدود الشمالية", 31.2928, 40.0725, listOf("jalamid")),
        // Jazan, Najran, Al-Baha Villages
        town("t_harub", "Harub", "هروب", "Jazan", "جازان", 17.4369, 42.8669, listOf("harub")),
        town("t_aidabi", "Al Aidabi", "العيدابي", "Jazan", "جازان", 17.2439, 42.9447, listOf("aidabi")),
        town("t_tiwal", "Al Tuwal", "الطوال", "Jazan", "جازان", 16.5356, 42.9631, listOf("tuwal")),
        town("t_al_ardah", "Al Aridhah", "العارضة", "Jazan", "جازان", 17.0439, 43.0631, listOf("aridhah")),
        town("t_wadeeah", "Al Wadeeah", "الوديعة", "Najran", "نجران", 16.9600, 47.0900, listOf("wadeeah")),
        town("t_dhee_ain", "Thee Ain Heritage Village", "قرية ذي عين التراثية", "Al-Baha", "الباحة", 19.9294, 41.4419, listOf("thee ain", "dhee ain")),
        town("t_ghamid_zinad", "Ghamid Al Zinad", "غامد الزناد", "Al-Baha", "الباحة", 19.5911, 41.5236, listOf("ghamid zinad")),

        // === KEY RIYADH METRO TRANSIT HUBS ===
        town("m_kafd_hub", "KAFD Metro Station", "محطة مترو كافد", "Riyadh", "الرياض", 24.7654, 46.6409, listOf("metro", "مترو", "blue line", "yellow line", "purple line")),
        town("m_qasr_hokm_hub", "Qasr Al Hokm Metro Station", "محطة مترو قصر الحكم", "Riyadh", "الرياض", 24.6305, 46.7132, listOf("metro", "مترو", "blue line", "orange line")),
        town("m_stc_hub", "STC Metro Station (Olaya)", "محطة مترو STC العليا", "Riyadh", "الرياض", 24.7115, 46.6744, listOf("metro", "مترو", "olaya", "blue line", "red line")),
        town("m_western_hub", "Western Metro Station", "المحطة الغربية — مترو الرياض", "Riyadh", "الرياض", 24.5968, 46.5872, listOf("metro", "مترو", "orange line"))
    )

    /**
     * Major Saudi Highway Speed Cameras (Saher) across major urban expressways & intercity corridors
     * so drivers receive visible orange camera badges and the distinct radar camera chime.
     */
    val knownSpeedCameras: List<SaudiSpeedCamera> = listOf(
        // Riyadh Corridors
        SaudiSpeedCamera("cam_ruh_kfr_1", "طريق الملك فهد — العليا", "King Fahd Rd — Olaya", 100, GeoPoint(24.7185, 46.6710)),
        SaudiSpeedCamera("cam_ruh_kfr_2", "طريق الملك فهد — الملك عبدالله المالي", "King Fahd Rd — KAFD", 100, GeoPoint(24.7565, 46.6470)),
        SaudiSpeedCamera("cam_ruh_nring", "الطريق الدائري الشمالي", "Northern Ring Road", 120, GeoPoint(24.7675, 46.6950)),
        SaudiSpeedCamera("cam_ruh_ering", "الطريق الدائري الشرقي", "Eastern Ring Road", 120, GeoPoint(24.7320, 46.7745)),
        SaudiSpeedCamera("cam_ruh_airport", "طريق مطار الملك خالد", "King Khalid Airport Rd", 120, GeoPoint(24.8720, 46.7265)),
        SaudiSpeedCamera("cam_ruh_khurais", "طريق خريص — الرياض", "Khurais Rd — Riyadh", 100, GeoPoint(24.7160, 46.7420)),
        // Jeddah & Makkah Corridors
        SaudiSpeedCamera("cam_jed_kaf", "طريق الملك عبدالعزيز — جدة", "King Abdulaziz Rd — Jeddah", 100, GeoPoint(21.5760, 39.1240)),
        SaudiSpeedCamera("cam_jed_madinah", "طريق المدينة المنورة — جدة", "Madinah Rd — Jeddah", 100, GeoPoint(21.5920, 39.1630)),
        SaudiSpeedCamera("cam_jed_haramain", "طريق الحرمين السريع", "Al Haramain Expressway", 120, GeoPoint(21.5450, 39.2180)),
        SaudiSpeedCamera("cam_mak_jed", "طريق مكة — جدة السريع", "Makkah–Jeddah Expressway", 120, GeoPoint(21.4340, 39.5910)),
        SaudiSpeedCamera("cam_taif_hada", "طريق الهدا — الطائف", "Al Hada Highway — Taif", 80, GeoPoint(21.3320, 40.3110)),
        // Eastern Province Corridors
        SaudiSpeedCamera("cam_dmm_kfr", "طريق الملك فهد — الدمام", "King Fahd Rd — Dammam", 120, GeoPoint(26.4040, 50.0680)),
        SaudiSpeedCamera("cam_khb_dhr", "طريق الظهران — الخبر السريع", "Dhahran–Khobar Highway", 120, GeoPoint(26.3080, 50.1720)),
        SaudiSpeedCamera("cam_dmm_jubail", "طريق الجبيل — الدمام السريع", "Jubail–Dammam Expressway", 120, GeoPoint(26.6400, 49.9100)),
        // Madinah, Qassim, Asir & Tabuk Corridors
        SaudiSpeedCamera("cam_med_ring", "طريق الملك عبدالله الدائري — المدينة", "King Abdullah Ring Rd — Madinah", 100, GeoPoint(24.4920, 39.6350)),
        SaudiSpeedCamera("cam_qas_bur", "طريق الملك عبدالعزيز — بريدة", "King Abdulaziz Rd — Buraydah", 100, GeoPoint(26.3510, 43.9680)),
        SaudiSpeedCamera("cam_abh_khm", "طريق الملك فهد — أبها خميس مشيط", "King Fahd Rd — Abha–Khamis", 100, GeoPoint(18.2580, 42.6150)),
        SaudiSpeedCamera("cam_tbk_kf", "طريق الملك فيصل — تبوك", "King Faisal Rd — Tabuk", 100, GeoPoint(28.3970, 36.5540))
    )

    private fun town(
        id: String,
        nameEn: String,
        nameAr: String,
        regionEn: String,
        regionAr: String,
        lat: Double,
        lon: Double,
        aliases: List<String> = emptyList()
    ): SaudiPlace = SaudiPlace(
        id = id,
        nameEn = nameEn,
        nameAr = nameAr,
        subtitleEn = "$regionEn Province • Governorate & Town",
        subtitleAr = "منطقة $regionAr • محافظة ومدينة",
        regionEn = regionEn,
        regionAr = regionAr,
        category = PlaceCategory.CITY,
        location = GeoPoint(lat, lon),
        aliases = aliases + listOf(regionEn.lowercase(), regionAr)
    )
}
