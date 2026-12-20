package com.example.data.saudi

import com.example.model.GeoMath
import com.example.model.GeoPoint

/**
 * Complete RCRC Riyadh Bus Network Dataset (100% Offline):
 * Covers all Core BRT & Primary Arterials (7, 8, 9, 10, 11, 16, 17),
 * Three-Digit Community Bus Lines (150–730 series),
 * and 900-Series District & Feeder Bus Lines (925, 928, 936, 940, 941, 951, 952, 953, 980, 984)
 * with realistic Riyadh corridor stop sequences, headway frequencies, and bilingual names.
 */
enum class BusServiceTier(val labelEn: String, val labelAr: String) {
    BRT_PRIMARY("BRT / Primary Corridor", "مسار سريع / رئيسي"),
    COMMUNITY("Community Corridor", "مسار أحياء"),
    FEEDER("District Feeder", "مسار مغذّي للمترو")
}

data class RiyadhBusStop(
    val id: String,
    val nameEn: String,
    val nameAr: String,
    val location: GeoPoint
)

data class RiyadhBusLine(
    val routeNumber: String,
    val tier: BusServiceTier,
    val corridorEn: String,
    val corridorAr: String,
    val headwayMinutes: Int,
    val stops: List<RiyadhBusStop>,
    val colorHex: Long = 0xFF689F38 // Official Riyadh Bus green pill
)

object RiyadhBusData {

    val lines: List<RiyadhBusLine> = listOf(
        // === 1. CORE SINGLE- & TWO-DIGIT BUS LINES (BRT & PRIMARY ARTERIALS) ===
        RiyadhBusLine(
            routeNumber = "7",
            tier = BusServiceTier.BRT_PRIMARY,
            corridorEn = "Al Batha ↔ King Saud University / KKUH",
            corridorAr = "البطحاء ↔ جامعة الملك سعود / المستشفى الجامعي",
            headwayMinutes = 8,
            stops = listOf(
                RiyadhBusStop("b7_1", "Public Transportation Center (Al Batha)", "مركز النقل العام (البطحاء)", GeoPoint(24.6336, 46.7165)),
                RiyadhBusStop("b7_2", "Qasr Al Hokm 102", "قصر الحكم 102", GeoPoint(24.6318, 46.7128)),
                RiyadhBusStop("b7_3", "Al Murabba / National Museum", "المربع / المتحف الوطني", GeoPoint(24.6480, 46.7098)),
                RiyadhBusStop("b7_4", "Olaya / Al Faisaliah", "العليا / برج الفيصلية", GeoPoint(24.6904, 46.6854)),
                RiyadhBusStop("b7_5", "King Saud University East", "جامعة الملك سعود شرق", GeoPoint(24.7140, 46.6380)),
                RiyadhBusStop("b7_6", "King Khalid University Hospital", "مستشفى الملك خالد الجامعي", GeoPoint(24.7192, 46.6215))
            )
        ),
        RiyadhBusLine(
            routeNumber = "8",
            tier = BusServiceTier.BRT_PRIMARY,
            corridorEn = "Al Batha ↔ Dallah Driving School (via KAFD & MOFA)",
            corridorAr = "البطحاء ↔ مدرسة دلة (عبر كافد والخارجية)",
            headwayMinutes = 8,
            stops = listOf(
                RiyadhBusStop("b8_1", "Al Batha Terminal", "محطة البطحاء", GeoPoint(24.6340, 46.7162)),
                RiyadhBusStop("b8_2", "Ministry of Foreign Affairs", "وزارة الخارجية", GeoPoint(24.6615, 46.6960)),
                RiyadhBusStop("b8_3", "King Fahd Rd / Olaya 204", "طريق الملك فهد / العليا 204", GeoPoint(24.7020, 46.6780)),
                RiyadhBusStop("b8_4", "KAFD Bus Hub", "محطة حافلات كافد", GeoPoint(24.7652, 46.6418)),
                RiyadhBusStop("b8_5", "Al Aqeeq / Al Murooj", "العقيق / المروج", GeoPoint(24.7785, 46.6315)),
                RiyadhBusStop("b8_6", "Dallah Driving School", "مدرسة دلة لتعليم القيادة", GeoPoint(24.8012, 46.6525))
            )
        ),
        RiyadhBusLine(
            routeNumber = "9",
            tier = BusServiceTier.BRT_PRIMARY,
            corridorEn = "Public Transportation Center ↔ Northern Vegetable Market (via Faisaliyah & Kingdom Tower)",
            corridorAr = "مركز النقل العام ↔ سوق الخضار الشمالي (عبر الفيصلية والمملكة)",
            headwayMinutes = 7,
            stops = listOf(
                RiyadhBusStop("b9_1", "Public Transportation Center", "مركز النقل العام", GeoPoint(24.6336, 46.7165)),
                RiyadhBusStop("b9_2", "Al Batha North", "البطحاء شمال", GeoPoint(24.6485, 46.7115)),
                RiyadhBusStop("b9_3", "Al Faisaliah Tower", "برج الفيصلية", GeoPoint(24.6904, 46.6852)),
                RiyadhBusStop("b9_4", "Kingdom Centre 208", "برج المملكة 208", GeoPoint(24.7114, 46.6744)),
                RiyadhBusStop("b9_5", "Al Murooj / Olaya North", "المروج / العليا شمال", GeoPoint(24.7565, 46.6572)),
                RiyadhBusStop("b9_6", "Northern Vegetable Market", "سوق الخضار الشمالي", GeoPoint(24.7628, 46.6645))
            )
        ),
        RiyadhBusLine(
            routeNumber = "10",
            tier = BusServiceTier.BRT_PRIMARY,
            corridorEn = "Al Batha ↔ Khalid Bin Alwaleed Rd / Al Hamra / Al Rawdah",
            corridorAr = "البطحاء ↔ طريق خالد بن الوليد / الحمراء / الروضة",
            headwayMinutes = 9,
            stops = listOf(
                RiyadhBusStop("b10_1", "Al Batha", "البطحاء", GeoPoint(24.6338, 46.7165)),
                RiyadhBusStop("b10_2", "Riyadh Zoo / Al Malaz", "حديقة الحيوان / الملز", GeoPoint(24.6762, 46.7368)),
                RiyadhBusStop("b10_3", "King Faisal bin Fahd Stadium", "استاد الأمير فيصل بن فهد", GeoPoint(24.6632, 46.7396)),
                RiyadhBusStop("b10_4", "Al Rawdah", "الروضة", GeoPoint(24.7482, 46.7745)),
                RiyadhBusStop("b10_5", "Al Hamra / Metro Red", "الحمراء / مترو الأحمر", GeoPoint(24.7630, 46.7640)),
                RiyadhBusStop("b10_6", "Khalid Bin Alwaleed Terminal", "محطة خالد بن الوليد", GeoPoint(24.7825, 46.7742))
            )
        ),
        RiyadhBusLine(
            routeNumber = "11",
            tier = BusServiceTier.BRT_PRIMARY,
            corridorEn = "Ar Rabi ↔ Ali Ibn Abi Talib / Al Kharj Terminal (via Hayat & Sahara Mall)",
            corridorAr = "الربيع ↔ علي بن أبي طالب / محطة الخرج (عبر حياة مول وصحارى)",
            headwayMinutes = 8,
            stops = listOf(
                RiyadhBusStop("b11_1", "Ar Rabi Terminal", "محطة الربيع", GeoPoint(24.7912, 46.6552)),
                RiyadhBusStop("b11_2", "Hayat Mall", "حياة مول", GeoPoint(24.7429, 46.6805)),
                RiyadhBusStop("b11_3", "Sahara Mall", "صحارى مول", GeoPoint(24.7392, 46.6828)),
                RiyadhBusStop("b11_4", "Security Forces Hospital", "مستشفى قوى الأمن", GeoPoint(24.6822, 46.7262)),
                RiyadhBusStop("b11_5", "Ali Ibn Abi Talib Street", "شارع علي بن أبي طالب", GeoPoint(24.6420, 46.7420)),
                RiyadhBusStop("b11_6", "Al Kharj Road Terminal", "محطة طريق الخرج", GeoPoint(24.5985, 46.7610))
            )
        ),
        RiyadhBusLine(
            routeNumber = "16",
            tier = BusServiceTier.BRT_PRIMARY,
            corridorEn = "Al Batha ↔ Tuwaiq / Jeddah Road Bridge",
            corridorAr = "البطحاء ↔ طويق / جسر طريق جدة",
            headwayMinutes = 10,
            stops = listOf(
                RiyadhBusStop("b16_1", "Al Batha", "البطحاء", GeoPoint(24.6336, 46.7165)),
                RiyadhBusStop("b16_2", "Al Badiah", "البديعة", GeoPoint(24.6148, 46.6455)),
                RiyadhBusStop("b16_3", "Western Station", "المحطة الغربية", GeoPoint(24.6020, 46.6050)),
                RiyadhBusStop("b16_4", "Tuwaiq District", "حي طويق", GeoPoint(24.5885, 46.5540)),
                RiyadhBusStop("b16_5", "Jeddah Road Bridge", "جسر طريق جدة", GeoPoint(24.5762, 46.5190))
            )
        ),
        RiyadhBusLine(
            routeNumber = "17",
            tier = BusServiceTier.BRT_PRIMARY,
            corridorEn = "Al Batha ↔ New Industrial City (via Al Kharj Rd)",
            corridorAr = "البطحاء ↔ المدينة الصناعية الجديدة (عبر طريق الخرج)",
            headwayMinutes = 12,
            stops = listOf(
                RiyadhBusStop("b17_1", "Al Batha", "البطحاء", GeoPoint(24.6336, 46.7165)),
                RiyadhBusStop("b17_2", "Manfouhah", "منفوحة", GeoPoint(24.5940, 46.7295)),
                RiyadhBusStop("b17_3", "Al Aziziyah", "العزيزية", GeoPoint(24.5682, 46.7445)),
                RiyadhBusStop("b17_4", "Ad Dar Al Baida", "الدار البيضاء", GeoPoint(24.5450, 46.7620)),
                RiyadhBusStop("b17_5", "New Industrial City", "المدينة الصناعية الثانية", GeoPoint(24.5245, 46.8490))
            )
        ),

        // === 2. THREE-DIGIT COMMUNITY BUS LINES (100–700 SERIES) ===
        RiyadhBusLine(
            routeNumber = "150",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "Al-Wisham ↔ National Guard Hospital",
            corridorAr = "الوشم ↔ مستشفى الحرس الوطني",
            headwayMinutes = 12,
            stops = listOf(
                RiyadhBusStop("b150_1", "Al-Wisham", "الوشم", GeoPoint(24.6442, 46.7042)),
                RiyadhBusStop("b150_2", "Al Malaz Central", "الملز وسط", GeoPoint(24.6680, 46.7460)),
                RiyadhBusStop("b150_3", "Khurais Rd / Al Naseem", "طريق خريص / النسيم", GeoPoint(24.7140, 46.8220)),
                RiyadhBusStop("b150_4", "National Guard Hospital (NGHA)", "مدينة الملك عبدالعزيز الطبية (الحرس الوطني)", GeoPoint(24.7495, 46.8615))
            )
        ),
        RiyadhBusLine(
            routeNumber = "151",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "Ali Ibn Abi Talib St ↔ Al-Faiha",
            corridorAr = "شارع علي بن أبي طالب ↔ الفيحاء",
            headwayMinutes = 14,
            stops = listOf(
                RiyadhBusStop("b151_1", "Ali Ibn Abi Talib St", "شارع علي بن أبي طالب", GeoPoint(24.6460, 46.7395)),
                RiyadhBusStop("b151_2", "Al Jazirah", "الجزيرة", GeoPoint(24.6625, 46.7845)),
                RiyadhBusStop("b151_3", "Al-Faiha", "الفيحاء", GeoPoint(24.6795, 46.8140))
            )
        ),
        RiyadhBusLine(
            routeNumber = "160",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "Al Batha ↔ Al-Masani (via Madina Rd & Al Haeer)",
            corridorAr = "البطحاء ↔ المصانع (عبر طريق المدينة والحائر)",
            headwayMinutes = 14,
            stops = listOf(
                RiyadhBusStop("b160_1", "Al Batha", "البطحاء", GeoPoint(24.6336, 46.7165)),
                RiyadhBusStop("b160_2", "Madina Munawarah Rd", "طريق المدينة المنورة", GeoPoint(24.6180, 46.6950)),
                RiyadhBusStop("b160_3", "Al Haeer Rd Junction", "تقاطع طريق الحائر", GeoPoint(24.5790, 46.7215)),
                RiyadhBusStop("b160_4", "Al-Masani", "المصانع", GeoPoint(24.5625, 46.7355))
            )
        ),
        RiyadhBusLine(
            routeNumber = "170",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "Qasr Al Hokm ↔ Al-Suwaidi Al-Gharbi",
            corridorAr = "قصر الحكم ↔ السويدي الغربي",
            headwayMinutes = 12,
            stops = listOf(
                RiyadhBusStop("b170_1", "Qasr Al Hokm", "قصر الحكم", GeoPoint(24.6312, 46.7138)),
                RiyadhBusStop("b170_2", "Sultanah", "سلطانة", GeoPoint(24.6185, 46.6810)),
                RiyadhBusStop("b170_3", "Al-Suwaidi", "السويدي", GeoPoint(24.5975, 46.6520)),
                RiyadhBusStop("b170_4", "Al-Suwaidi Al-Gharbi", "السويدي الغربي", GeoPoint(24.5810, 46.6195))
            )
        ),
        RiyadhBusLine(
            routeNumber = "180",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "Qasr Al Hokm ↔ Olaishah (via Ad-Dirah & King Saud Medical City)",
            corridorAr = "قصر الحكم ↔ عليشة (عبر الديرة ومدينة الملك سعود الطبية)",
            headwayMinutes = 12,
            stops = listOf(
                RiyadhBusStop("b180_1", "Qasr Al Hokm", "قصر الحكم", GeoPoint(24.6312, 46.7138)),
                RiyadhBusStop("b180_2", "Ad-Dirah", "الديرة", GeoPoint(24.6328, 46.7065)),
                RiyadhBusStop("b180_3", "King Saud Medical City (Al Shumaisi)", "مدينة الملك سعود الطبية (الشميسي)", GeoPoint(24.6395, 46.6922)),
                RiyadhBusStop("b180_4", "Olaishah", "عليشة", GeoPoint(24.6512, 46.6788))
            )
        ),
        RiyadhBusLine(
            routeNumber = "230",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "Al-Woroud ↔ Ar Rabi (via King Abdullah & Abi Bakr Alsiddiq Rd)",
            corridorAr = "الورود ↔ الربيع (عبر طريق الملك عبدالله وأبي بكر الصديق)",
            headwayMinutes = 10,
            stops = listOf(
                RiyadhBusStop("b230_1", "Al-Woroud", "الورود", GeoPoint(24.7235, 46.6780)),
                RiyadhBusStop("b230_2", "King Abdullah Rd / Al Mursalat", "طريق الملك عبدالله / المرسلات", GeoPoint(24.7390, 46.6975)),
                RiyadhBusStop("b230_3", "Abi Bakr Alsiddiq Rd / Al Wadi", "طريق أبي بكر الصديق / الوادي", GeoPoint(24.7795, 46.6820)),
                RiyadhBusStop("b230_4", "Ar Rabi", "الربيع", GeoPoint(24.7920, 46.6585))
            )
        ),
        RiyadhBusLine(
            routeNumber = "231",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "Riyadh Exhibition Center ↔ Al Arid (via Uthman Bin Affan & Anas Bin Malik)",
            corridorAr = "مركز معارض الرياض ↔ العارض (عبر عثمان بن عفان وأنس بن مالك)",
            headwayMinutes = 10,
            stops = listOf(
                RiyadhBusStop("b231_1", "Riyadh Exhibition Center", "مركز معارض الرياض", GeoPoint(24.7532, 46.7398)),
                RiyadhBusStop("b231_2", "Al Taawun / Uthman Bin Affan 201", "التعاون / عثمان بن عفان 201", GeoPoint(24.7810, 46.7060)),
                RiyadhBusStop("b231_3", "Al Nada / Uthman Bin Affan", "الندى / عثمان بن عفان", GeoPoint(24.8058, 46.6845)),
                RiyadhBusStop("b231_4", "Anas Bin Malik 412 / Al Narjis", "أنس بن مالك 412 / النرجس", GeoPoint(24.8320, 46.6480)),
                RiyadhBusStop("b231_5", "Olaya 201 / SAB Bank Metro", "العليا 201 / مترو بنك الأول", GeoPoint(24.8195, 46.6092)),
                RiyadhBusStop("b231_6", "Al Arid", "العارض", GeoPoint(24.8725, 46.6150))
            )
        ),
        RiyadhBusLine(
            routeNumber = "250",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "As-Sulaimanyah ↔ National Guard Hospital",
            corridorAr = "السليمانية ↔ مستشفى الحرس الوطني",
            headwayMinutes = 12,
            stops = listOf(
                RiyadhBusStop("b250_1", "As-Sulaimanyah", "السليمانية", GeoPoint(24.7072, 46.7042)),
                RiyadhBusStop("b250_2", "King Abdulaziz Rd / Al Wurud", "طريق الملك عبدالعزيز / الورود", GeoPoint(24.7245, 46.7112)),
                RiyadhBusStop("b250_3", "Khurais Rd / Al Rawdah", "طريق خريص / الروضة", GeoPoint(24.7365, 46.7885)),
                RiyadhBusStop("b250_4", "National Guard Hospital", "مستشفى الحرس الوطني", GeoPoint(24.7495, 46.8615))
            )
        ),
        RiyadhBusLine(
            routeNumber = "340",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "North Riyadh / Al Imam Saud Bin Faisal / Al-Thumamah",
            corridorAr = "شمال الرياض / الإمام سعود بن فيصل / الثمامة",
            headwayMinutes = 12,
            stops = listOf(
                RiyadhBusStop("b340_1", "Al Malqa / Imam Saud Bin Faisal", "الملقا / الإمام سعود بن فيصل", GeoPoint(24.8015, 46.6050)),
                RiyadhBusStop("b340_2", "Al Sahafah / Olaya North", "الصحافة / العليا شمال", GeoPoint(24.7985, 46.6440)),
                RiyadhBusStop("b340_3", "Al Yasmin / Al-Thumamah Rd", "الياسمين / طريق الثمامة", GeoPoint(24.8195, 46.6780)),
                RiyadhBusStop("b340_4", "Qurtubah / Al-Thumamah East", "قرطبة / الثمامة شرق", GeoPoint(24.8210, 46.7365))
            )
        ),
        RiyadhBusLine(
            routeNumber = "341",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "King Saud University ↔ Al-Andalus (via King Abdullah & Khalid Bin Alwaleed)",
            corridorAr = "جامعة الملك سعود ↔ الأندلس (عبر الملك عبدالله وخالد بن الوليد)",
            headwayMinutes = 10,
            stops = listOf(
                RiyadhBusStop("b341_1", "King Saud University", "جامعة الملك سعود", GeoPoint(24.7145, 46.6188)),
                RiyadhBusStop("b341_2", "STC Metro / King Abdullah Rd", "مترو STC / طريق الملك عبدالله", GeoPoint(24.7262, 46.6708)),
                RiyadhBusStop("b341_3", "Al Nuzha / King Abdullah Rd", "النزهة / طريق الملك عبدالله", GeoPoint(24.7455, 46.7230)),
                RiyadhBusStop("b341_4", "Al Hamra / Khalid Bin Alwaleed", "الحمراء / خالد بن الوليد", GeoPoint(24.7630, 46.7640)),
                RiyadhBusStop("b341_5", "Al-Andalus", "الأندلس", GeoPoint(24.7495, 46.7885))
            )
        ),
        RiyadhBusLine(
            routeNumber = "342",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "Ar Rabi ↔ Al Yarmuk / Ishbiliyah",
            corridorAr = "الربيع ↔ اليرموك / إشبيلية",
            headwayMinutes = 12,
            stops = listOf(
                RiyadhBusStop("b342_1", "Ar Rabi", "الربيع", GeoPoint(24.7875, 46.6620)),
                RiyadhBusStop("b342_2", "Granada Mall", "غرناطة مول", GeoPoint(24.7825, 46.7302)),
                RiyadhBusStop("b342_3", "Al Yarmuk", "اليرموك", GeoPoint(24.8012, 46.7745)),
                RiyadhBusStop("b342_4", "Ishbiliyah", "إشبيلية", GeoPoint(24.7815, 46.8170))
            )
        ),
        RiyadhBusLine(
            routeNumber = "350",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "Al Awwal Park (KSU) ↔ Al-Faiha (via KFSH & National Museum)",
            corridorAr = "الأول بارك (جامعة الملك سعود) ↔ الفيحاء (عبر التخصصي والمتحف الوطني)",
            headwayMinutes = 11,
            stops = listOf(
                RiyadhBusStop("b350_1", "Al Awwal Park (KSU)", "الأول بارك (جامعة الملك سعود)", GeoPoint(24.7285, 46.6238)),
                RiyadhBusStop("b350_2", "King Faisal Specialist Hospital", "مستشفى الملك فيصل التخصصي", GeoPoint(24.6708, 46.6788)),
                RiyadhBusStop("b350_3", "National Museum", "المتحف الوطني", GeoPoint(24.6476, 46.7108)),
                RiyadhBusStop("b350_4", "Al-Faiha", "الفيحاء", GeoPoint(24.6795, 46.8140))
            )
        ),
        RiyadhBusLine(
            routeNumber = "430",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "Khalid Bin Alwaleed Terminal ↔ Al Awwal Park (via Al-Hamra, Uthman & Digital City)",
            corridorAr = "محطة خالد بن الوليد ↔ الأول بارك (عبر الحمراء وعثمان والمدينة الرقمية)",
            headwayMinutes = 11,
            stops = listOf(
                RiyadhBusStop("b430_1", "Khalid Bin Alwaleed Terminal", "محطة خالد بن الوليد", GeoPoint(24.7825, 46.7742)),
                RiyadhBusStop("b430_2", "Al-Hamra", "الحمراء", GeoPoint(24.7630, 46.7640)),
                RiyadhBusStop("b430_3", "Uthman Bin Affan Rd / Al Taawun", "طريق عثمان بن عفان / التعاون", GeoPoint(24.7755, 46.7095)),
                RiyadhBusStop("b430_4", "Digital City", "المدينة الرقمية", GeoPoint(24.7485, 46.6255)),
                RiyadhBusStop("b430_5", "Al Awwal Park", "الأول بارك", GeoPoint(24.7285, 46.6238))
            )
        ),
        RiyadhBusLine(
            routeNumber = "540",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "Hassan Bin Thabit Rd / Al Jazeera Hospital ↔ Al Khaleej / King Abdullah Rd",
            corridorAr = "شارع حسان بن ثابت / مستشفى الجزيرة ↔ الخليج / طريق الملك عبدالله",
            headwayMinutes = 13,
            stops = listOf(
                RiyadhBusStop("b540_1", "Al Jazeera Hospital / Hassan Bin Thabit", "مستشفى الجزيرة / حسان بن ثابت", GeoPoint(24.7145, 46.8155)),
                RiyadhBusStop("b540_2", "An Naseem West", "النسيم الغربي", GeoPoint(24.7285, 46.8110)),
                RiyadhBusStop("b540_3", "Al Rawdah East", "الروضة شرق", GeoPoint(24.7520, 46.7985)),
                RiyadhBusStop("b540_4", "Al Khaleej / King Abdullah Rd", "الخليج / طريق الملك عبدالله", GeoPoint(24.7735, 46.7945))
            )
        ),
        RiyadhBusLine(
            routeNumber = "660",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "Public Transportation Center ↔ Dirab",
            corridorAr = "مركز النقل العام ↔ ديراب",
            headwayMinutes = 15,
            stops = listOf(
                RiyadhBusStop("b660_1", "Public Transportation Center", "مركز النقل العام", GeoPoint(24.6336, 46.7165)),
                RiyadhBusStop("b660_2", "Shubra / Al Shifa", "شبرا / الشفا", GeoPoint(24.5680, 46.6915)),
                RiyadhBusStop("b660_3", "Nammar / Dirab Rd", "نمار / طريق ديراب", GeoPoint(24.5445, 46.6340)),
                RiyadhBusStop("b660_4", "Dirab", "ديراب", GeoPoint(24.4925, 46.5820))
            )
        ),
        RiyadhBusLine(
            routeNumber = "680",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "Public Transportation Center ↔ Irqah (via Al Haeer, Southern Ring & KFSH)",
            corridorAr = "مركز النقل العام ↔ عرقة (عبر الحائر والدائري الجنوبي والتخصصي)",
            headwayMinutes = 14,
            stops = listOf(
                RiyadhBusStop("b680_1", "Public Transportation Center", "مركز النقل العام", GeoPoint(24.6336, 46.7165)),
                RiyadhBusStop("b680_2", "Southern Ring Rd", "الطريق الدائري الجنوبي", GeoPoint(24.5965, 46.6950)),
                RiyadhBusStop("b680_3", "King Faisal Specialist Hospital", "مستشفى الملك فيصل التخصصي", GeoPoint(24.6708, 46.6788)),
                RiyadhBusStop("b680_4", "Diplomatic Quarter Gate", "بوابة الحي الدبلوماسي", GeoPoint(24.6795, 46.6250)),
                RiyadhBusStop("b680_5", "Irqah", "عرقة", GeoPoint(24.6885, 46.5920))
            )
        ),
        RiyadhBusLine(
            routeNumber = "730",
            tier = BusServiceTier.COMMUNITY,
            corridorEn = "West Al-Uraija ↔ Ar Rabi (via Western Ring, KSU, KAFD & Ath Thumamah)",
            corridorAr = "العريجاء الغربية ↔ الربيع (عبر الدائري الغربي وجامعة الملك سعود وكافد والثمامة)",
            headwayMinutes = 10,
            stops = listOf(
                RiyadhBusStop("b730_1", "West Al-Uraija", "العريجاء الغربية", GeoPoint(24.6055, 46.5945)),
                RiyadhBusStop("b730_2", "Western Ring Rd / Laban", "الدائري الغربي / لبن", GeoPoint(24.6525, 46.5960)),
                RiyadhBusStop("b730_3", "King Saud University", "جامعة الملك سعود", GeoPoint(24.7145, 46.6188)),
                RiyadhBusStop("b730_4", "KAFD", "المركز المالي (كافد)", GeoPoint(24.7652, 46.6418)),
                RiyadhBusStop("b730_5", "Ar Rabi / Ath Thumamah", "الربيع / الثمامة", GeoPoint(24.7925, 46.6620))
            )
        ),

        // === 3. 900-SERIES DISTRICT & FEEDER BUS LINES ===
        RiyadhBusLine(
            routeNumber = "925",
            tier = BusServiceTier.FEEDER,
            corridorEn = "Olaya 215 ↔ Musa Bin Nusair 406 / King Fahd 202",
            corridorAr = "العليا 215 ↔ موسى بن نصير 406 / الملك فهد 202",
            headwayMinutes = 10,
            stops = listOf(
                RiyadhBusStop("b925_1", "Olaya 215", "العليا 215", GeoPoint(24.7035, 46.6815)),
                RiyadhBusStop("b925_2", "Musa Bin Nusair 406", "موسى بن نصير 406", GeoPoint(24.7062, 46.6880)),
                RiyadhBusStop("b925_3", "King Fahd 202", "الملك فهد 202", GeoPoint(24.7120, 46.6730))
            )
        ),
        RiyadhBusLine(
            routeNumber = "928",
            tier = BusServiceTier.FEEDER,
            corridorEn = "Hisham Ibn Abd Al Malek St ↔ Kingdom Center (via King Abdullah & Taiba Markets)",
            corridorAr = "شارع هشام بن عبدالملك ↔ برج المملكة (عبر الملك عبدالله وأسواق طيبة)",
            headwayMinutes = 12,
            stops = listOf(
                RiyadhBusStop("b928_1", "Hisham Ibn Abd Al Malek St", "شارع هشام بن عبدالملك", GeoPoint(24.7490, 46.6940)),
                RiyadhBusStop("b928_2", "Taiba Markets", "أسواق طيبة", GeoPoint(24.7405, 46.6762)),
                RiyadhBusStop("b928_3", "King Abdullah Rd / Olaya", "طريق الملك عبدالله / العليا", GeoPoint(24.7262, 46.6708)),
                RiyadhBusStop("b928_4", "Kingdom Center", "برج المملكة", GeoPoint(24.7114, 46.6744))
            )
        ),
        RiyadhBusLine(
            routeNumber = "936",
            tier = BusServiceTier.FEEDER,
            corridorEn = "RCRC District Feeder 936 (East Riyadh Metro Feeder)",
            corridorAr = "حافلة الأحياء 936 (مغذّي شرق الرياض)",
            headwayMinutes = 15,
            stops = listOf(
                RiyadhBusStop("b936_1", "Al Quds / East Ring Rd", "القدس / الدائري الشرقي", GeoPoint(24.7565, 46.7545)),
                RiyadhBusStop("b936_2", "Al Hamra Metro Feeder", "مغذّي مترو الحمراء", GeoPoint(24.7630, 46.7640)),
                RiyadhBusStop("b936_3", "Al Yarmuk Feeder Stop", "محطة اليرموك المغذّية", GeoPoint(24.7910, 46.7810))
            )
        ),
        RiyadhBusLine(
            routeNumber = "940",
            tier = BusServiceTier.FEEDER,
            corridorEn = "Abdulrahman Al Nasser St ↔ Saybawiyyah (via Rawdah Park & Riyadh Mall)",
            corridorAr = "شارع عبدالرحمن الناصر ↔ سيبويه (عبر حديقة الروضة والرياض مول)",
            headwayMinutes = 12,
            stops = listOf(
                RiyadhBusStop("b940_1", "Abdulrahman Al Nasser St", "شارع عبدالرحمن الناصر", GeoPoint(24.7395, 46.7795)),
                RiyadhBusStop("b940_2", "Rawdah Park", "حديقة الروضة", GeoPoint(24.7448, 46.7765)),
                RiyadhBusStop("b940_3", "Riyadh Mall / Khurais", "الرياض مول / خريص", GeoPoint(24.7492, 46.7920)),
                RiyadhBusStop("b940_4", "Saybawiyyah", "سيبويه", GeoPoint(24.7545, 46.8015))
            )
        ),
        RiyadhBusLine(
            routeNumber = "941",
            tier = BusServiceTier.FEEDER,
            corridorEn = "King Faisal District ↔ Al Quds District",
            corridorAr = "حي الملك فيصل ↔ حي القدس",
            headwayMinutes = 12,
            stops = listOf(
                RiyadhBusStop("b941_1", "King Faisal District", "حي الملك فيصل", GeoPoint(24.7635, 46.7855)),
                RiyadhBusStop("b941_2", "Al Hamra North", "الحمراء شمال", GeoPoint(24.7685, 46.7680)),
                RiyadhBusStop("b941_3", "Al Quds District", "حي القدس", GeoPoint(24.7540, 46.7510))
            )
        ),
        RiyadhBusLine(
            routeNumber = "951",
            tier = BusServiceTier.FEEDER,
            corridorEn = "Riyadh Care Hospital ↔ Prince Muhammad bin AbdulAziz Hospital",
            corridorAr = "مستشفى رعاية الرياض ↔ مستشفى الأمير محمد بن عبدالعزيز",
            headwayMinutes = 12,
            stops = listOf(
                RiyadhBusStop("b951_1", "Riyadh Care Hospital", "مستشفى رعاية الرياض", GeoPoint(24.6968, 46.7875)),
                RiyadhBusStop("b951_2", "Al Rawabi", "الروابي", GeoPoint(24.6930, 46.7995)),
                RiyadhBusStop("b951_3", "Prince Muhammad bin AbdulAziz Hospital", "مستشفى الأمير محمد بن عبدالعزيز", GeoPoint(24.6875, 46.8145))
            )
        ),
        RiyadhBusLine(
            routeNumber = "952",
            tier = BusServiceTier.FEEDER,
            corridorEn = "Al Naseem Cemetery ↔ Saudi Investment Bank (via Abdulrahman Bin Awf Rd)",
            corridorAr = "مقبرة النسيم ↔ البنك السعودي للاستثمار (عبر طريق عبدالرحمن بن عوف)",
            headwayMinutes = 14,
            stops = listOf(
                RiyadhBusStop("b952_1", "Al Naseem Cemetery", "مقبرة النسيم", GeoPoint(24.7025, 46.8425)),
                RiyadhBusStop("b952_2", "Abdulrahman Bin Awf Rd", "طريق عبدالرحمن بن عوف", GeoPoint(24.7210, 46.8260)),
                RiyadhBusStop("b952_3", "Saudi Investment Bank / Khurais", "البنك السعودي للاستثمار / خريص", GeoPoint(24.7365, 46.8035))
            )
        ),
        RiyadhBusLine(
            routeNumber = "953",
            tier = BusServiceTier.FEEDER,
            corridorEn = "Sky Mall ↔ Multi Brands / Southern Ring Rd (via Imam Al Shafi St & Al-Sulai)",
            corridorAr = "سكاي مول ↔ ملتي براندز / الدائري الجنوبي (عبر الإمام الشافعي والسلي)",
            headwayMinutes = 13,
            stops = listOf(
                RiyadhBusStop("b953_1", "Sky Mall / Al Rawabi", "سكاي مول / الروابي", GeoPoint(24.6980, 46.7845)),
                RiyadhBusStop("b953_2", "Imam Al Shafi Street", "شارع الإمام الشافعي", GeoPoint(24.6835, 46.8015)),
                RiyadhBusStop("b953_3", "Al-Sulai", "السلي", GeoPoint(24.6555, 46.8265)),
                RiyadhBusStop("b953_4", "Multi Brands / Southern Ring Rd", "ملتي براندز / الدائري الجنوبي", GeoPoint(24.6365, 46.8115))
            )
        ),
        RiyadhBusLine(
            routeNumber = "980",
            tier = BusServiceTier.FEEDER,
            corridorEn = "RCRC Feeder Corridor 980 (West Riyadh — Al Badiah & Tuwaiq)",
            corridorAr = "مسار الحافلات 980 (غرب الرياض — البديعة وطويق)",
            headwayMinutes = 14,
            stops = listOf(
                RiyadhBusStop("b980_1", "Western Station Hub", "المحطة الغربية", GeoPoint(24.6020, 46.6050)),
                RiyadhBusStop("b980_2", "Al Badiah West", "البديعة غرب", GeoPoint(24.6115, 46.6250)),
                RiyadhBusStop("b980_3", "Tuwaiq Feeder", "طويق المغذّي", GeoPoint(24.5915, 46.5642))
            )
        ),
        RiyadhBusLine(
            routeNumber = "984",
            tier = BusServiceTier.FEEDER,
            corridorEn = "Laban ↔ Daharat Laban / Jeddah Road",
            corridorAr = "لبن ↔ ظهرة لبن / طريق جدة",
            headwayMinutes = 12,
            stops = listOf(
                RiyadhBusStop("b984_1", "Laban District", "حي لبن", GeoPoint(24.6445, 46.5685)),
                RiyadhBusStop("b984_2", "Daharat Laban Central", "ظهرة لبن وسط", GeoPoint(24.6325, 46.5440)),
                RiyadhBusStop("b984_3", "Jeddah Road / Metro Orange", "طريق جدة / مترو البرتقالي", GeoPoint(24.5812, 46.5355))
            )
        )
    )

    val allStops: List<Pair<RiyadhBusLine, RiyadhBusStop>> by lazy {
        lines.flatMap { line -> line.stops.map { line to it } }
    }

    fun isInsideRiyadhBusArea(point: GeoPoint): Boolean =
        point.latitude in 24.44..25.05 && point.longitude in 46.42..46.98

    fun findByNumber(number: String): RiyadhBusLine? =
        lines.firstOrNull { it.routeNumber.equals(number.trim(), ignoreCase = true) }

    fun findNearestStop(point: GeoPoint): Pair<RiyadhBusLine, RiyadhBusStop>? =
        allStops.minByOrNull { (_, stop) -> GeoMath.distanceMeters(point, stop.location) }

    /**
     * Finds the best direct Riyadh Bus line connecting origin & destination (minimizing total walk distance).
     */
    fun findBestDirectBusLine(origin: GeoPoint, destination: GeoPoint): Triple<RiyadhBusLine, Int, Int>? {
        var best: Triple<RiyadhBusLine, Int, Int>? = null
        var bestScore = Double.MAX_VALUE
        for (line in lines) {
            if (line.stops.size < 2) continue
            var startIdx = 0
            var minStart = Double.MAX_VALUE
            var endIdx = line.stops.lastIndex
            var minEnd = Double.MAX_VALUE
            line.stops.forEachIndexed { idx, stop ->
                val ds = GeoMath.distanceMeters(origin, stop.location)
                if (ds < minStart) {
                    minStart = ds
                    startIdx = idx
                }
                val de = GeoMath.distanceMeters(destination, stop.location)
                if (de < minEnd) {
                    minEnd = de
                    endIdx = idx
                }
            }
            if (startIdx == endIdx) continue
            val totalWalk = minStart + minEnd
            if (totalWalk < bestScore) {
                bestScore = totalWalk
                best = Triple(line, startIdx, endIdx)
            }
        }
        return best
    }
}
