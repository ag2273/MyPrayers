package app.mawaqeet.core

/** One record of the Quran's text as Quran Foundation's Content Sync serves it (resource `quran_core:1`). */
sealed interface TextRecord {
    /** A verse with its text in the Uthmani script of the Madinah Mushaf. */
    data class Verse(val id: Int, val uthmani: String) : TextRecord

    /** One word of a verse in the simple (Imla'i) script; [kind] is `word` or `end` (the verse-end marker). */
    data class Word(val verseId: Int, val position: Int, val imlaei: String, val kind: String) : TextRecord
}

/** A verse that matches a search: its Uthmani text, its words (in order) and which of them matched. */
data class SearchHit(val verse: VerseKey, val page: Int?, val words: List<String>, val matched: Set<Int>)

/**
 * Arabic as a reader types it: without tashkeel, and with the hamza and alef forms people use interchangeably. Both
 * the Quran's text and what is typed are reduced the same way before they are compared.
 */
object ArabicText {
    /** [text] without diacritics, Quranic marks or tatweel, with alef/hamza/yaa/taa marbuta forms folded. */
    fun normalize(text: String): String {
        val out = StringBuilder(text.length)
        for (c in text) {
            when (c) {
                in 'ً'..'ٟ', 'ٰ', in 'ۖ'..'ۭ', 'ـ' -> Unit
                'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ' -> out.append('ا')
                'ى', 'ئ', 'ی' -> out.append('ي')
                'ؤ' -> out.append('و')
                'ة' -> out.append('ه')
                'ك', 'ک' -> out.append('ك')
                else -> out.append(if (c.isWhitespace()) ' ' else c)
            }
        }
        return out.toString().replace(Regex(" +"), " ").trim()
    }

    /** Western and Arabic-Indic digits as a number, or null: «٢٩٣» and "293" are both 293. */
    fun parseNumber(text: String): Int? {
        val digits = text.trim().map { c ->
            when (c) {
                in '0'..'9' -> c
                in '٠'..'٩' -> '0' + (c - '٠')
                in '۰'..'۹' -> '0' + (c - '۰')
                else -> return null
            }
        }.joinToString("")
        return digits.takeIf { it.isNotEmpty() && it.length <= 6 }?.toInt()
    }
}
