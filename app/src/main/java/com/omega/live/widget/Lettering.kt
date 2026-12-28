package com.omega.live.widget

/**
 * Arabic words with their vowel signs. The bar shows where the long stroke may go: always between two letters that
 * join, and after the signs of the first one.
 */
val DAY_LETTERS = listOf("الاِثْنَ|يْنِ", "الثُّلَاثَ|اءُ", "الأَرْبِ|عَاءُ", "الخَمِ|يسُ", "الجُمُ|عَةُ", "السَّ|بْتُ", "الأَحَ|دُ")
val GREGORIAN_LETTERS = listOf(
    "يَنَ|ايِرُ", "فِ|بْرَايِرُ", "مَ|ارِسُ", "أَبْرِ|يلُ", "مَ|ايُو", "يُونِ|يُو", "يُولِ|يُو", "أُغُسْ|طُسُ", "سِبْتَ|مْبِرُ", "أُكْتُ|وبَرُ", "نُوفَ|مْبِرُ", "دِيسَ|مْبِرُ",
)
val HIJRI_LETTERS = listOf(
    "المُحَ|رَّمُ", "صَ|فَرٌ", "رَبِ|يعٌ الأَوَّلُ", "رَبِ|يعٌ الآخِرُ", "جُمَ|ادَى الأُولَى", "جُمَ|ادَى الآخِرَةُ", "رَجَ|بٌ", "شَعْ|بَانُ", "رَمَضَ|انُ", "شَ|وَّالٌ", "ذُو القَعْ|دَةِ", "ذُو الحِ|جَّةِ",
)
val PRAYER_LETTERS = mapOf(
    Prayer.FAJR to "الفَجْ|رُ", Prayer.DHUHR to "الظُّ|هْرُ", Prayer.ASR to "العَصْ|رُ", Prayer.MAGHRIB to "المَغْ|رِبُ", Prayer.ISHA to "العِشَ|اءُ",
)

private const val JOINER = '\u200D'

fun withoutMarks(value: String) = value.filterNot { it in '\u064B'..'\u0655' || it == '\u0670' }

fun plainWord(value: String) = withoutMarks(value).replace("|", "")

/** The two halves of a word, each still shaped as if the other one followed it. */
fun halvesOf(value: String): Pair<String, String> =
    value.substringBefore('|') + JOINER to JOINER + value.substringAfter('|')
