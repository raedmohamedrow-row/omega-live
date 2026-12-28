package com.omega.live.feed

/** Arabic names of well-known clubs. A club that is not here keeps the name from the source. */
private val ARABIC = mapOf(
    "barcelona" to "برشلونة",
    "realmadrid" to "ريال مدريد",
    "atleticomadrid" to "أتلتيكو مدريد",
    "athleticbilbao" to "أتلتيك بلباو",
    "realsociedad" to "ريال سوسيداد",
    "realbetis" to "ريال بيتيس",
    "sevilla" to "إشبيلية",
    "valencia" to "فالنسيا",
    "villarreal" to "فياريال",
    "girona" to "جيرونا",
    "getafe" to "خيتافي",
    "espanyol" to "إسبانيول",
    "celtavigo" to "سيلتا فيغو",
    "osasuna" to "أوساسونا",
    "mallorca" to "مايوركا",
    "liverpool" to "ليفربول",
    "arsenal" to "أرسنال",
    "chelsea" to "تشيلسي",
    "manchestercity" to "مانشستر سيتي",
    "manchesterunited" to "مانشستر يونايتد",
    "tottenhamhotspur" to "توتنهام",
    "newcastleunited" to "نيوكاسل",
    "astonvilla" to "أستون فيلا",
    "everton" to "إيفرتون",
    "westhamunited" to "وست هام",
    "brightonandhovealbion" to "برايتون",
    "bayernmunich" to "بايرن ميونخ",
    "borussiadortmund" to "دورتموند",
    "bayerleverkusen" to "ليفركوزن",
    "parissg" to "باريس سان جيرمان",
    "parissaintgermain" to "باريس سان جيرمان",
    "juventus" to "يوفنتوس",
    "intermilan" to "إنتر ميلان",
    "acmilan" to "ميلان",
    "napoli" to "نابولي",
    "benfica" to "بنفيكا",
    "porto" to "بورتو",
    "ajax" to "أياكس",
    "alhilal" to "الهلال",
    "alnassr" to "النصر",
    "alittihad" to "الاتحاد",
    "alahli" to "الأهلي",
    "alshabab" to "الشباب",
    "alettifaq" to "الاتفاق",
    "altaawoun" to "التعاون",
    "alfateh" to "الفتح",
    "alqadsiah" to "القادسية",
    "alriyadh" to "الرياض",
    "alkhaleej" to "الخليج",
    "damac" to "ضمك",
    "alfayha" to "الفيحاء",
    "alahly" to "الأهلي",
    "zamalek" to "الزمالك",
    "pyramids" to "بيراميدز",
    "almasry" to "المصري",
    "ismaily" to "الإسماعيلي",
    "smouha" to "سموحة",
)

private fun key(name: String) = name.lowercase()
    .replace(Regex("\\b(fc|cf|sc|club|saudi)\\b"), "")
    .replace("é", "e").replace(Regex("[^a-z]"), "")

fun teamName(name: String, arabic: Boolean): String = if (arabic) ARABIC[key(name)] ?: name else name

/** Finds a team by what the user typed, in Arabic or in English. */
fun isTeam(name: String, typed: String): Boolean =
    name.contains(typed, ignoreCase = true) || ARABIC[key(name)]?.contains(typed) == true ||
        key(typed).let { it.isNotEmpty() && it in key(name) }
