package com.example.model

/**
 * Deterministic, zero-API-key bidirectional Arabic/English Language Purifier for Saudi GPS.
 *
 * Guarantees strict single-language purity across live OSRM road names, Nominatim/ArcGIS/Photon
 * geocoding results, turn-by-turn steps, map labels, notifications, widgets, and Android Auto:
 * - [toPureArabic]: Translates Saudi road/city/navigation terms and transliterates any remaining
 *   Latin characters so **ZERO** `[A-Za-z]` letters ever appear in Arabic mode.
 * - [toPureEnglish]: Translates Arabic road/city/navigation terms, converts Arabic-Indic digits
 *   (`٠-٩`) to Western digits (`0-9`), and transliterates any remaining Arabic characters so
 *   **ZERO** `[\u0600-\u06FF]` letters ever appear in English mode.
 */
object SaudiLanguagePurifier {

    private val latinRegex = Regex("[A-Za-z]")
    private val arabicRegex = Regex("[\u0600-\u06FF]")
    private val multiSpaceRegex = Regex("\\s{2,}")

    // Ordered longest-first phrase dictionary (English -> Arabic)
    private val enToArPhrases: List<Pair<Regex, String>> = listOf(
        "king fahd international airport" to "مطار الملك فهد الدولي",
        "king khalid international airport" to "مطار الملك خالد الدولي",
        "king abdulaziz international airport" to "مطار الملك عبدالعزيز الدولي",
        "kingdom of saudi arabia" to "المملكة العربية السعودية",
        "saudi arabia" to "المملكة العربية السعودية",
        "saudi gps" to "جي بي إس السعودي",
        "android auto" to "شاشة السيارة",
        "northern ring road" to "الطريق الدائري الشمالي",
        "northern ring rd" to "الطريق الدائري الشمالي",
        "northern ring" to "الدائري الشمالي",
        "southern ring road" to "الطريق الدائري الجنوبي",
        "southern ring rd" to "الطريق الدائري الجنوبي",
        "southern ring" to "الدائري الجنوبي",
        "eastern ring road" to "الطريق الدائري الشرقي",
        "eastern ring rd" to "الطريق الدائري الشرقي",
        "eastern ring" to "الدائري الشرقي",
        "western ring road" to "الطريق الدائري الغربي",
        "western ring rd" to "الطريق الدائري الغربي",
        "western ring" to "الدائري الغربي",
        "first ring road" to "الطريق الدائري الأول",
        "second ring road" to "الطريق الدائري الثاني",
        "third ring road" to "الطريق الدائري الثالث",
        "fourth ring road" to "الطريق الدائري الرابع",
        "ring road" to "الطريق الدائري",
        "ring rd" to "الطريق الدائري",
        "abu bakr as-siddiq" to "أبو بكر الصديق",
        "abu bakr al-siddiq" to "أبو بكر الصديق",
        "abi bakr as-siddiq" to "أبي بكر الصديق",
        "abi bakr al-siddiq" to "أبي بكر الصديق",
        "abu bakr as siddiq" to "أبو بكر الصديق",
        "abi bakr as siddiq" to "أبي بكر الصديق",
        "uthman ibn affan" to "عثمان بن عفان",
        "othman bin affan" to "عثمان بن عفان",
        "othman ibn affan" to "عثمان بن عفان",
        "umar ibn al-khattab" to "عمر بن الخطاب",
        "omar bin al-khattab" to "عمر بن الخطاب",
        "umar ibn al khattab" to "عمر بن الخطاب",
        "omar bin al khattab" to "عمر بن الخطاب",
        "ali ibn abi talib" to "علي بن أبي طالب",
        "ali bin abi talib" to "علي بن أبي طالب",
        "khalid ibn al-walid" to "خالد بن الوليد",
        "khalid bin al-walid" to "خالد بن الوليد",
        "khalid bin al walid" to "خالد بن الوليد",
        "anas ibn malik" to "أنس بن مالك",
        "anas bin malik" to "أنس بن مالك",
        "salah ad-din" to "صلاح الدين",
        "salah al-din" to "صلاح الدين",
        "salah ad din" to "صلاح الدين",
        "saad ibn abi waqqas" to "سعد بن أبي وقاص",
        "saad bin abi waqqas" to "سعد بن أبي وقاص",
        "harun ar-rashid" to "هارون الرشيد",
        "harun al-rashid" to "هارون الرشيد",
        "madinah road" to "طريق المدينة المنورة",
        "king fahd" to "الملك فهد",
        "king fahad" to "الملك فهد",
        "king abdullah" to "الملك عبدالله",
        "king salman" to "الملك سلمان",
        "king khalid" to "الملك خالد",
        "king khaled" to "الملك خالد",
        "king abdulaziz" to "الملك عبدالعزيز",
        "king abdul aziz" to "الملك عبدالعزيز",
        "king faisal" to "الملك فيصل",
        "king saud" to "الملك سعود",
        "prince mohammed bin salman" to "الأمير محمد بن سلمان",
        "prince muhammad bin salman" to "الأمير محمد بن سلمان",
        "prince turki" to "الأمير تركي",
        "prince sultan" to "الأمير سلطان",
        "prince faisal" to "الأمير فيصل",
        "prince bandar" to "الأمير بندر",
        "prince mansour" to "الأمير منصور",
        "prince majid" to "الأمير ماجد",
        "prince naif" to "الأمير نايف",
        "prince nayef" to "الأمير نايف",
        "imam saud" to "الإمام سعود",
        "imam abdullah" to "الإمام عبدالله",
        "imam mohammed" to "الإمام محمد",
        "al-thumamah" to "الثمامة",
        "al thumamah" to "الثمامة",
        "thumamah" to "الثمامة",
        "al-takhassusi" to "التخصصي",
        "al takhassusi" to "التخصصي",
        "takhassusi" to "التخصصي",
        "al-urubah" to "العروبة",
        "al urubah" to "العروبة",
        "al oroubah" to "العروبة",
        "al-wailan" to "الوايلان",
        "al wailan" to "الوايلان",
        "wailan" to "الوايلان",
        "al-narjis" to "النرجس",
        "al narjis" to "النرجس",
        "narjis" to "النرجس",
        "al-yasmin" to "الياسمين",
        "al yasmin" to "الياسمين",
        "yasmin" to "الياسمين",
        "al-malqa" to "الملقا",
        "al malqa" to "الملقا",
        "malqa" to "الملقا",
        "al-aqiq" to "العقيق",
        "al aqiq" to "العقيق",
        "aqiq" to "العقيق",
        "al-sahafah" to "الصحافة",
        "al sahafah" to "الصحافة",
        "sahafah" to "الصحافة",
        "hittin" to "حطين",
        "qurtubah" to "قرطبة",
        "ghirnatah" to "غرناطة",
        "al-nakheel" to "النخيل",
        "al nakheel" to "النخيل",
        "nakheel" to "النخيل",
        "al-muruj" to "المروج",
        "al muruj" to "المروج",
        "muruj" to "المروج",
        "al-rimal" to "الرمال",
        "al rimal" to "الرمال",
        "rimal" to "الرمال",
        "al-rawdah" to "الروضة",
        "al rawdah" to "الروضة",
        "rawdah" to "الروضة",
        "al-aziziyah" to "العزيزية",
        "al aziziyah" to "العزيزية",
        "aziziyah" to "العزيزية",
        "al-hamra" to "الحمراء",
        "al hamra" to "الحمراء",
        "hamra" to "الحمراء",
        "al-shati" to "الشاطئ",
        "al shati" to "الشاطئ",
        "shati" to "الشاطئ",
        "al-nuzhah" to "النزهة",
        "al nuzhah" to "النزهة",
        "nuzhah" to "النزهة",
        "al-sulimaniyah" to "السليمانية",
        "al sulimaniyah" to "السليمانية",
        "sulimaniyah" to "السليمانية",
        "al-suwaidi" to "السويدي",
        "al suwaidi" to "السويدي",
        "suwaidi" to "السويدي",
        "al-badi'ah" to "البديعة",
        "al badi'ah" to "البديعة",
        "tuwaiq" to "طويق",
        "labn" to "لبن",
        "irqah" to "عرقة",
        "al-malaz" to "الملز",
        "al malaz" to "الملز",
        "malaz" to "الملز",
        "al-batha" to "البطحاء",
        "al batha" to "البطحاء",
        "batha" to "البطحاء",
        "obhur" to "أبحر",
        "palestine" to "فلسطين",
        "sari" to "صاري",
        "hira" to "حراء",
        "al olaya" to "العليا",
        "olaya" to "العليا",
        "tahlia" to "التحلية",
        "khurais" to "خريص",
        "makkah al mukarramah" to "مكة المكرمة",
        "madinah al munawwarah" to "المدينة المنورة",
        "al madinah" to "المدينة المنورة",
        "al khobar" to "الخبر",
        "khobar" to "الخبر",
        "riyadh" to "الرياض",
        "jeddah" to "جدة",
        "makkah" to "مكة المكرمة",
        "mecca" to "مكة المكرمة",
        "madinah" to "المدينة المنورة",
        "medina" to "المدينة المنورة",
        "dammam" to "الدمام",
        "dhahran" to "الظهران",
        "jubail" to "الجبيل",
        "yanbu" to "ينبع",
        "taif" to "الطائف",
        "abha" to "أبها",
        "khamis mushait" to "خميس مشيط",
        "tabuk" to "تبوك",
        "hail" to "حائل",
        "buraydah" to "بريدة",
        "buraidah" to "بريدة",
        "qassim" to "القصيم",
        "najran" to "نجران",
        "jazan" to "جازان",
        "jizan" to "جازان",
        "al ahsa" to "الأحساء",
        "hofuf" to "الهفوف",
        "al ula" to "العلا",
        "alula" to "العلا",
        "diriyah" to "الدرعية",
        "neom" to "نيوم",
        "qiddiya" to "القدية",
        "boulevard" to "بوليفارد",
        "corniche" to "الكورنيش",
        "service road" to "طريق الخدمة",
        "branch road" to "طريق فرعي",
        "main road" to "الطريق الرئيسي",
        "collector road" to "طريق فرعي",
        "collector" to "فرعي",
        "internal" to "الداخلي",
        "branch" to "الفرعي",
        "main" to "الرئيسي",
        "corridor" to "محور",
        "expressway" to "طريق سريع",
        "motorway" to "طريق سريع",
        "freeway" to "طريق سريع",
        "highway" to "طريق سريع",
        "hwy" to "طريق سريع",
        "avenue" to "جادة",
        "ave" to "جادة",
        "street no." to "شارع رقم",
        "street no" to "شارع رقم",
        "road no." to "طريق رقم",
        "road no" to "طريق رقم",
        "street" to "شارع",
        "st." to "شارع",
        "st" to "شارع",
        "road" to "طريق",
        "rd." to "طريق",
        "rd" to "طريق",
        "route" to "طريق",
        "alley" to "زقاق",
        "lane" to "ممر",
        "drive" to "طريق",
        "dr" to "طريق",
        "way" to "طريق",
        "bridge" to "جسر",
        "tunnel" to "نفق",
        "underpass" to "نفق",
        "overpass" to "جسر",
        "roundabout" to "دوار",
        "intersection" to "تقاطع",
        "exit" to "مخرج",
        "gate" to "بوابة",
        "district" to "حي",
        "neighborhood" to "حي",
        "quarter" to "حي",
        "metro" to "المترو",
        "station" to "محطة",
        "bus" to "الحافلة",
        "airport" to "مطار",
        "hospital" to "مستشفى",
        "university" to "جامعة",
        "school" to "مدرسة",
        "mosque" to "مسجد",
        "mall" to "مول",
        "park" to "حديقة",
        "hotel" to "فندق",
        "tower" to "برج",
        "center" to "مركز",
        "centre" to "مركز",
        "city" to "مدينة",
        "north" to "شمال",
        "south" to "جنوب",
        "east" to "شرق",
        "west" to "غرب",
        "prince" to "الأمير",
        "king" to "الملك",
        "imam" to "الإمام",
        "sheikh" to "الشيخ",
        "bin" to "بن",
        "ibn" to "بن",
        "al-" to "ال",
        "no." to "رقم",
        "no" to "رقم",
        "km/h" to "كم/س",
        "mph" to "ميل/س",
        "km" to "كم",
        "mb" to "ميجابايت",
        "gb" to "جيجابايت",
        "gps" to "الأقمار الصناعية",
        "gnss" to "الأقمار الملاحية",
        "pip" to "النافذة العائمة",
        "api" to "واجهة",
        "3d" to "ثلاثي",
        "2d" to "ثنائي",
        "ar" to "الواقع المعزز",
        "am" to "ص",
        "pm" to "م"
    ).map { (k, v) ->
        val pattern = if (k.endsWith(".") || k.endsWith("-")) {
            Regex("(?i)(?<![A-Za-z])${Regex.escape(k)}")
        } else {
            Regex("(?i)(?<![A-Za-z])${Regex.escape(k)}(?![A-Za-z])")
        }
        pattern to v
    }

    // Ordered longest-first phrase dictionary (Arabic -> English)
    private val arToEnPhrases: List<Pair<String, String>> = listOf(
        "المملكة العربية السعودية" to "Saudi Arabia",
        "جي بي إس السعودي" to "Saudi GPS",
        "شاشة السيارة" to "Car Display",
        "الطريق الدائري الشمالي" to "Northern Ring Road",
        "الطريق الدائري الجنوبي" to "Southern Ring Road",
        "الطريق الدائري الشرقي" to "Eastern Ring Road",
        "الطريق الدائري الغربي" to "Western Ring Road",
        "الدائري الشمالي" to "Northern Ring",
        "الدائري الجنوبي" to "Southern Ring",
        "الدائري الشرقي" to "Eastern Ring",
        "الدائري الغربي" to "Western Ring",
        "الطريق الدائري" to "Ring Road",
        "طريق الخدمة" to "Service Road",
        "طريق المدينة المنورة" to "Madinah Road",
        "طريق المدينة" to "Madinah Road",
        "طريق سريع" to "Highway",
        "مطار الملك خالد الدولي" to "King Khalid International Airport",
        "مطار الملك عبدالعزيز الدولي" to "King Abdulaziz International Airport",
        "مطار الملك فهد الدولي" to "King Fahd International Airport",
        "أبو بكر الصديق" to "Abu Bakr As-Siddiq",
        "أبي بكر الصديق" to "Abi Bakr As-Siddiq",
        "عثمان بن عفان" to "Uthman Ibn Affan",
        "عمر بن الخطاب" to "Umar Ibn Al-Khattab",
        "علي بن أبي طالب" to "Ali Ibn Abi Talib",
        "خالد بن الوليد" to "Khalid Ibn Al-Walid",
        "أنس بن مالك" to "Anas Ibn Malik",
        "صلاح الدين" to "Salah Ad-Din",
        "سعد بن أبي وقاص" to "Saad Ibn Abi Waqqas",
        "هارون الرشيد" to "Harun Ar-Rashid",
        "الملك عبدالعزيز" to "King Abdulaziz",
        "الملك عبد العزيز" to "King Abdulaziz",
        "الملك عبدالله" to "King Abdullah",
        "الملك عبد الله" to "King Abdullah",
        "الملك فهد" to "King Fahd",
        "الملك سلمان" to "King Salman",
        "الملك خالد" to "King Khalid",
        "الملك فيصل" to "King Faisal",
        "الملك سعود" to "King Saud",
        "الأمير محمد بن سلمان" to "Prince Mohammed bin Salman",
        "الأمير تركي" to "Prince Turki",
        "الأمير سلطان" to "Prince Sultan",
        "الأمير فيصل" to "Prince Faisal",
        "الأمير بندر" to "Prince Bandar",
        "الإمام سعود" to "Imam Saud",
        "الإمام عبدالله" to "Imam Abdullah",
        "مكة المكرمة" to "Makkah",
        "المدينة المنورة" to "Madinah",
        "الرياض" to "Riyadh",
        "جدة" to "Jeddah",
        "الدمام" to "Dammam",
        "الخبر" to "Al Khobar",
        "الظهران" to "Dhahran",
        "الجبيل" to "Jubail",
        "ينبع" to "Yanbu",
        "الطائف" to "Taif",
        "أبها" to "Abha",
        "خميس مشيط" to "Khamis Mushait",
        "تبوك" to "Tabuk",
        "حائل" to "Hail",
        "بريدة" to "Buraydah",
        "القصيم" to "Qassim",
        "نجران" to "Najran",
        "جازان" to "Jazan",
        "الأحساء" to "Al Ahsa",
        "الهفوف" to "Hofuf",
        "العلا" to "AlUla",
        "الدرعية" to "Diriyah",
        "العليا" to "Al Olaya",
        "التحلية" to "Tahlia",
        "التخصصي" to "Al-Takhassusi",
        "الثمامة" to "Al-Thumamah",
        "خريص" to "Khurais",
        "العروبة" to "Al-Urubah",
        "الوايلان" to "Al-Wailan",
        "النرجس" to "Al-Narjis",
        "الياسمين" to "Al-Yasmin",
        "الملقا" to "Al-Malqa",
        "العقيق" to "Al-Aqiq",
        "الصحافة" to "Al-Sahafah",
        "حطين" to "Hittin",
        "قرطبة" to "Qurtubah",
        "غرناطة" to "Ghirnatah",
        "النخيل" to "Al-Nakheel",
        "المروج" to "Al-Muruj",
        "الرمال" to "Al-Rimal",
        "الروضة" to "Al-Rawdah",
        "العزيزية" to "Al-Aziziyah",
        "الحمراء" to "Al-Hamra",
        "الشاطئ" to "Al-Shati",
        "النزهة" to "Al-Nuzhah",
        "السليمانية" to "Al-Sulimaniyah",
        "السويدي" to "Al-Suwaidi",
        "البديعة" to "Al-Badi'ah",
        "طويق" to "Tuwaiq",
        "لبن" to "Labn",
        "عرقة" to "Irqah",
        "الملز" to "Al-Malaz",
        "البطحاء" to "Al-Batha",
        "أبحر" to "Obhur",
        "فلسطين" to "Palestine",
        "صاري" to "Sari",
        "حراء" to "Hira",
        "الكورنيش" to "Corniche",
        "بوليفارد" to "Boulevard",
        "شارع رقم" to "Street No.",
        "طريق رقم" to "Road No.",
        "مخرج رقم" to "Exit No.",
        "الفرعي" to "Branch",
        "فرعي" to "Branch",
        "الرئيسي" to "Main",
        "الداخلي" to "Internal",
        "الدائري" to "Ring",
        "محور" to "Corridor",
        "زقاق" to "Alley",
        "طريق" to "Road",
        "شارع" to "Street",
        "جادة" to "Avenue",
        "مخرج" to "Exit",
        "رقم" to "No.",
        "جسر" to "Bridge",
        "نفق" to "Tunnel",
        "دوار" to "Roundabout",
        "تقاطع" to "Intersection",
        "حي" to "District",
        "محطة" to "Station",
        "مترو" to "Metro",
        "المترو" to "Metro",
        "الحافلة" to "Bus",
        "مطار" to "Airport",
        "مستشفى" to "Hospital",
        "جامعة" to "University",
        "مدرسة" to "School",
        "مسجد" to "Mosque",
        "جامع" to "Grand Mosque",
        "مول" to "Mall",
        "حديقة" to "Park",
        "فندق" to "Hotel",
        "برج" to "Tower",
        "مركز" to "Center",
        "مدينة" to "City",
        "بوابة" to "Gate",
        "الأمير" to "Prince",
        "الملك" to "King",
        "الإمام" to "Imam",
        "الشيخ" to "Sheikh",
        "شمال" to "North",
        "جنوب" to "South",
        "شرق" to "East",
        "غرب" to "West",
        "كم/س" to "km/h",
        "ميجابايت" to "MB",
        "جيجابايت" to "GB",
        "العربية" to "Arabic",
        "الإنجليزية" to "English"
    )

    fun purify(text: String, language: AppLanguage): String =
        if (language == AppLanguage.ARABIC) toPureArabic(text) else toPureEnglish(text)

    /**
     * Converts any string into 100% pure Arabic script (with digits/punctuation preserved),
     * guaranteeing zero Latin `[A-Za-z]` letters remain.
     */
    fun toPureArabic(raw: String): String {
        if (raw.isBlank()) return ""
        var text = raw.trim()
        if (!latinRegex.containsMatchIn(text)) {
            return text.replace(multiSpaceRegex, " ").trim()
        }

        // Step 0: Normalize common English numeric street patterns first ("492 Street", "Street 492", "St. 492")
        text = text.replace(Regex("(?i)\\b(?:street|st\\.?)\\s*(?:no\\.?\\s*)?(\\d+)\\b"), "شارع رقم $1")
        text = text.replace(Regex("(?i)\\b(\\d+)\\s+(?:street|st\\.?)\\b"), "شارع رقم $1")
        text = text.replace(Regex("(?i)\\b(?:road|rd\\.?)\\s*(?:no\\.?\\s*)?(\\d+)\\b"), "طريق رقم $1")
        text = text.replace(Regex("(?i)\\b(\\d+)\\s+(?:road|rd\\.?)\\b"), "طريق رقم $1")
        text = text.replace(Regex("(?i)\\bno\\.?\\s*(\\d+)\\b"), "رقم $1")

        // Step 1: Dictionary replacement for known Saudi roads, cities, and navigation words
        for ((regex, arReplacement) in enToArPhrases) {
            if (regex.containsMatchIn(text)) {
                text = regex.replace(text, arReplacement)
            }
        }

        // Step 2: Reorder common English "<Name> طريق/شارع/حي" -> "طريق/شارع/حي <Name>" when clean
        text = text.replace(Regex("([A-Za-z][A-Za-z\\s'-]{1,28})\\s+(طريق سريع|طريق|شارع|جادة|جسر|نفق|حي)"), "$2 $1")

        // Step 3: Phonetic transliteration of any remaining Latin words into Arabic letters
        if (latinRegex.containsMatchIn(text)) {
            text = Regex("[A-Za-z]+").replace(text) { match ->
                transliterateLatinWordToArabic(match.value)
            }
        }

        // Step 4: Hard zero-Latin guarantee
        text = text.replace(latinRegex, "")
            .replace(Regex("\\(\\s*\\)"), "")
            .replace(multiSpaceRegex, " ")
            .trim()
        return text
    }

    /**
     * Converts any string into 100% pure English script (with Western digits preserved),
     * guaranteeing zero Arabic `[\u0600-\u06FF]` letters remain.
     */
    fun toPureEnglish(raw: String): String {
        if (raw.isBlank()) return ""
        var text = convertArabicIndicDigits(raw.trim())
        if (!arabicRegex.containsMatchIn(text)) {
            return text.replace(multiSpaceRegex, " ").trim()
        }

        // Strip Arabic diacritics (Tashkeel) and Tatweel
        text = text.replace(Regex("[\u064B-\u065F\u0670\u0640]"), "")

        // Step 0: Handle numbered Arabic street/road/exit phrases cleanly BEFORE generic replacement
        text = text.replace(Regex("شارع\\s+رقم\\s*(\\d+)"), "Street No. $1")
        text = text.replace(Regex("طريق\\s+رقم\\s*(\\d+)"), "Road No. $1")
        text = text.replace(Regex("مخرج\\s+رقم\\s*(\\d+)"), "Exit No. $1")

        // Step 1: Dictionary replacement for known Saudi roads, cities, and terms
        for ((arTerm, enReplacement) in arToEnPhrases) {
            if (text.contains(arTerm)) {
                text = text.replace(arTerm, " $enReplacement ")
            }
        }

        // Step 2: Phonetic transliteration of any remaining Arabic words into clean Latin text
        if (arabicRegex.containsMatchIn(text)) {
            text = Regex("[\u0600-\u06FF]+").replace(text) { match ->
                transliterateArabicWordToLatin(match.value)
            }
        }

        // Step 3: Clean punctuation & spacing, hard zero-Arabic guarantee
        text = text.replace(arabicRegex, "")
            .replace(Regex("\\(\\s*\\)"), "")
            .replace(Regex("\\s+([,.:])"), "$1")
            .replace(multiSpaceRegex, " ")
            .trim()

        // Step 4: Reorder leading Arabic road-type prefixes into natural English word order:
        // "Road King Fahd" -> "King Fahd Road", "Street Al-Wailan" -> "Al-Wailan Street",
        // "Road King Salman Branch" -> "King Salman Branch Road", "District Al-Narjis" -> "Al-Narjis District"
        // while preserving numbered labels like "Street No. 492" and "Road No. 65".
        text = reorderEnglishRoadType(text)
        return text
    }

    private fun reorderEnglishRoadType(text: String): String {
        val parts = text.split(Regex("(\\s*[•\\-|,]\\s*)")).toList()
        if (parts.size > 1) {
            val reorderedSegments = text.split(" • ").joinToString(" • ") { seg ->
                reorderSingleEnglishRoadSegment(seg.trim())
            }
            return reorderedSegments
        }
        return reorderSingleEnglishRoadSegment(text)
    }

    private fun reorderSingleEnglishRoadSegment(seg: String): String {
        val match = Regex("^(Road|Street|Avenue|Highway|Bridge|Tunnel|District)\\s+(?!No\\.|\\d)(.+)$")
            .matchEntire(seg) ?: return seg
        val typeWord = match.groupValues[1]
        val rest = match.groupValues[2].trim()
        if (rest.isBlank() || rest.endsWith(typeWord, ignoreCase = true)) return seg
        // Avoid reordering whole sentences like "Road closed ahead" or "Street 417 ..."
        if (rest.split(' ').size > 6) return seg
        val lowerRest = rest.lowercase()
        if (lowerRest.startsWith("closed") || lowerRest.startsWith("clear") || lowerRest.startsWith("work")) return seg
        return "$rest $typeWord"
    }

    fun containsLatinLetters(text: String): Boolean = latinRegex.containsMatchIn(text)

    fun containsArabicLetters(text: String): Boolean = arabicRegex.containsMatchIn(text)

    private fun convertArabicIndicDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                '،' -> sb.append(',')
                '؛' -> sb.append(';')
                '؟' -> sb.append('?')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun transliterateLatinWordToArabic(word: String): String {
        val lower = word.lowercase()
        if (lower == "al") return "ال"
        if (lower == "el") return "ال"
        if (lower == "bin" || lower == "ibn") return "بن"
        if (lower == "abu") return "أبو"
        if (lower == "umm") return "أم"

        val sb = StringBuilder(lower.length * 2)
        var i = 0
        // Handle leading "al" prefix in compound words like "almalqa" -> "الملقا"
        if (lower.startsWith("al") && lower.length > 4) {
            sb.append("ال")
            i = 2
        }
        while (i < lower.length) {
            val remaining = lower.substring(i)
            val pair = when {
                remaining.startsWith("sh") -> "ش" to 2
                remaining.startsWith("kh") -> "خ" to 2
                remaining.startsWith("th") -> "ث" to 2
                remaining.startsWith("dh") -> "ذ" to 2
                remaining.startsWith("gh") -> "غ" to 2
                remaining.startsWith("ch") -> "تش" to 2
                remaining.startsWith("ph") -> "ف" to 2
                remaining.startsWith("oo") -> "و" to 2
                remaining.startsWith("ou") -> "و" to 2
                remaining.startsWith("ee") -> "ي" to 2
                remaining.startsWith("ai") -> "ي" to 2
                remaining.startsWith("ay") -> "ي" to 2
                remaining.startsWith("ah") && i + 2 == lower.length -> "ة" to 2
                else -> null
            }
            if (pair != null) {
                sb.append(pair.first)
                i += pair.second
                continue
            }
            val ch = lower[i]
            val mapped = when (ch) {
                'a' -> if (i == 0) "أ" else "ا"
                'b' -> "ب"
                'c' -> if (i + 1 < lower.length && lower[i + 1] in "eiy") "س" else "ك"
                'd' -> "د"
                'e' -> if (i == 0) "إ" else if (i == lower.lastIndex) "" else "ي"
                'f' -> "ف"
                'g' -> "ج"
                'h' -> "ه"
                'i' -> if (i == 0) "إ" else "ي"
                'j' -> "ج"
                'k' -> "ك"
                'l' -> "ل"
                'm' -> "م"
                'n' -> "ن"
                'o' -> if (i == 0) "أو" else "و"
                'p' -> "ب"
                'q' -> "ق"
                'r' -> "ر"
                's' -> "س"
                't' -> "ت"
                'u' -> if (i == 0) "أو" else "و"
                'v' -> "ف"
                'w' -> "و"
                'x' -> "كس"
                'y' -> "ي"
                'z' -> "ز"
                else -> ""
            }
            sb.append(mapped)
            i++
        }
        return sb.toString().ifBlank { "طريق" }
    }

    private fun transliterateArabicWordToLatin(word: String): String {
        val sb = StringBuilder(word.length * 2)
        var start = 0
        if (word.startsWith("ال") && word.length > 2) {
            sb.append("Al-")
            start = 2
        }
        for (i in start until word.length) {
            val ch = word[i]
            val mapped = when (ch) {
                'ا', 'أ', 'إ', 'آ', 'ى' -> "a"
                'ب' -> "b"
                'ت' -> "t"
                'ث' -> "th"
                'ج' -> "j"
                'ح' -> "h"
                'خ' -> "kh"
                'د' -> "d"
                'ذ' -> "dh"
                'ر' -> "r"
                'ز' -> "z"
                'س' -> "s"
                'ش' -> "sh"
                'ص' -> "s"
                'ض' -> "d"
                'ط' -> "t"
                'ظ' -> "z"
                'ع' -> "a"
                'غ' -> "gh"
                'ف' -> "f"
                'ق' -> "q"
                'ك' -> "k"
                'ل' -> "l"
                'م' -> "m"
                'ن' -> "n"
                'ه' -> "h"
                'ة' -> "ah"
                'و', 'ؤ' -> "w"
                'ي', 'ئ' -> "y"
                'ء' -> ""
                else -> ""
            }
            sb.append(mapped)
        }
        val out = sb.toString().trim()
        return if (out.isEmpty()) "" else out.replaceFirstChar { it.uppercaseChar() }
    }
}
