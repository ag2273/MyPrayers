package app.mawaqeet.core

/** One verse's entry in a Study Book (a tafsir, asbab al-nuzul, ahkam or i'rab book), as Quranpedia's dumps give it. */
data class StudyRecord(val verse: VerseKey, val text: String)

/** A book read beside the Mushaf, by its Quranpedia book id. */
data class StudyBook(
    val id: Int,
    val nameAr: String,
    val nameEn: String,
    val authorAr: String,
    val authorEn: String,
    /** Its size on the phone, in bytes (measured from the dump). */
    val bytes: Long,
) {
    fun name(arabic: Boolean) = if (arabic) nameAr else nameEn
    fun author(arabic: Boolean) = if (arabic) authorAr else authorEn
}

/** The Study Books the app knows. Muyassar comes with the Mushaf; the others are optional packs (#121). */
object StudyBooks {
    /** Al-Tafsir al-Muyassar, the King Fahd Complex edition (Quranpedia book 2012, dump of 2026-08-10). */
    val MUYASSAR = StudyBook(
        2012,
        "التفسير الميسر", "Al-Tafsir al-Muyassar",
        "نخبة من العلماء، مجمع الملك فهد", "Scholars of the King Fahd Complex",
        bytes = 2_544_478L,
    )

    val all: List<StudyBook> = listOf(MUYASSAR)

    fun byId(id: Int): StudyBook? = all.firstOrNull { it.id == id }
}

/**
 * What a Study Book says about a verse. Books often explain a few verses together: [verses] are the ayat of [surah]
 * this text covers, which may be more than the verse asked about.
 */
data class StudyEntry(val book: StudyBook, val surah: Int, val verses: IntRange, val text: String) {
    val grouped: Boolean get() = verses.first != verses.last
}
