package app.mawaqeet.core

/** One verse's entry in a Study Book, as its source gives it (it may hold simple HTML: see [StudyText.clean]). */
data class StudyRecord(val verse: VerseKey, val text: String)

/**
 * What Quranpedia changed since [since] (its `/v1/changes` feed), as far as Study Books go: books whose content was
 * corrected ([changed]; [everything] when the feed's list was cut short), books withdrawn for good ([removed]), and the
 * time to ask from next ([until]).
 */
data class StudyChanges(
    val until: String,
    val changed: Set<Int> = emptySet(),
    val removed: Set<Int> = emptySet(),
    val everything: Boolean = false,
)

/** What a Study Book is read for: the verse sheet opens each kind from its own button. */
enum class StudyKind {
    TAFSIR, IRAB, ASBAB, AHKAM, TRANSLATION,

    /** Word by word i'rab (#131): each verse's words with their role and morphology, read as [VerseWords]. */
    WORDS,
}

/** Where a Study Book is downloaded from. */
enum class StudySource {
    /** A Quranpedia tafsir dump (`tafsir-book-{id}`), also used for the rulings books. */
    QURANPEDIA_TAFSIR,

    /** A Quranpedia asbab al-nuzul dump (`asbab-book-{id}`). */
    QURANPEDIA_ASBAB,

    /** A Quranpedia i'rab dump (`e3rab-book-{id}`). */
    QURANPEDIA_IRAB,

    /** A Quran Foundation translation (Content API `quran/translations/{id}`). */
    QF_TRANSLATION,

    /** Quranpedia's `syntax` and `morphology` dumps together: the Quranic Treebank and the Quranic Arabic Corpus. */
    QURANPEDIA_WORDS,
}

/** A book read beside the Mushaf. [id] is the book's id at its [source]. */
data class StudyBook(
    val id: Int,
    val nameAr: String,
    val nameEn: String,
    val authorAr: String,
    val authorEn: String,
    val kind: StudyKind,
    val source: StudySource,
    /** What the download weighs, in bytes (the compressed dump, measured 2026-12-15). */
    val downloadBytes: Long,
    /** Its size on the phone once downloaded, in bytes (measured from the same dump). */
    val bytes: Long,
) {
    fun name(arabic: Boolean) = if (arabic) nameAr else nameEn
    fun author(arabic: Boolean) = if (arabic) authorAr else authorEn

    /** The book's files on the phone are named by this. */
    val key: String get() = when (source) {
        StudySource.QF_TRANSLATION -> "qf-t$id"
        StudySource.QURANPEDIA_WORDS -> "words"
        else -> id.toString()
    }
}

/**
 * The Study Books the app offers. Al-Muyassar comes with the Mushaf; the others are optional packs (#121) from
 * Quranpedia's dumps (version 2026-08-10) and, for English meanings, Quran Foundation.
 */
/** The word by word pack on the phone (measured from the 2026-12-12 dumps). */
private const val WORDS_BYTES = 19_228_557L

object StudyBooks {
    private fun tafsir(id: Int, ar: String, en: String, authorAr: String, authorEn: String, download: Long, bytes: Long, kind: StudyKind = StudyKind.TAFSIR) =
        StudyBook(id, ar, en, authorAr, authorEn, kind, StudySource.QURANPEDIA_TAFSIR, download, bytes)

    val MUYASSAR = tafsir(2012, "التفسير الميسر", "Al-Tafsir al-Muyassar", "نخبة من العلماء، مجمع الملك فهد", "Scholars of the King Fahd Complex", 630_294, 2_119_909)
    val SAADI = tafsir(3, "تفسير السعدي", "Tafsir al-Sa'di", "عبد الرحمن السعدي", "Abd al-Rahman al-Sa'di", 4_053_629, 7_418_760)
    val IBN_KATHIR = tafsir(136, "تفسير ابن كثير", "Tafsir Ibn Kathir", "ابن كثير", "Ibn Kathir", 8_335_420, 37_586_572)
    val TABARI = tafsir(4, "تفسير الطبري", "Tafsir al-Tabari", "ابن جرير الطبري", "Ibn Jarir al-Tabari", 10_025_398, 38_329_326)
    val BAGHAWI = tafsir(2, "تفسير البغوي", "Tafsir al-Baghawi", "الحسين بن مسعود البغوي", "Al-Husayn al-Baghawi", 4_558_115, 16_365_235)
    val JALALAYN = tafsir(272, "تفسير الجلالين", "Tafsir al-Jalalayn", "المحلي والسيوطي", "Al-Mahalli and al-Suyuti", 857_648, 3_119_170)
    val WAHIDI = StudyBook(
        2919, "أسباب النزول", "Asbab al-Nuzul", "الواحدي", "Al-Wahidi",
        StudyKind.ASBAB, StudySource.QURANPEDIA_ASBAB, 253_782, 988_965,
    )
    val QURTUBI = tafsir(366, "الجامع لأحكام القرآن", "Al-Jami' li-Ahkam al-Qur'an", "القرطبي", "Al-Qurtubi", 12_862_403, 36_476_242, StudyKind.AHKAM)
    val JASSAS = tafsir(314, "أحكام القرآن", "Ahkam al-Qur'an", "الجصاص", "Al-Jassas", 2_518_423, 11_621_002, StudyKind.AHKAM)
    private fun irab(id: Int, ar: String, en: String, authorAr: String, authorEn: String, download: Long, bytes: Long) =
        StudyBook(id, ar, en, authorAr, authorEn, StudyKind.IRAB, StudySource.QURANPEDIA_IRAB, download, bytes)

    /** Written verse by verse, so it is the default I'rab Book. */
    val MUJTABA = irab(180, "المجتبى من مشكل إعراب القرآن", "Al-Mujtaba min Mushkil I'rab al-Qur'an", "أحمد الخراط", "Ahmad al-Kharrat", 745_777, 3_109_527)
    val TIBYAN = irab(309, "التبيان في إعراب القرآن", "Al-Tibyan fi I'rab al-Qur'an", "أبو البقاء العكبري", "Abu al-Baqa' al-'Ukbari", 1_092_057, 7_192_656)

    /** Grouped by page: a verse shows the whole entry that covers it. */
    val NAHHAS = irab(318, "إعراب القرآن", "I'rab al-Qur'an", "ابن النحاس", "Ibn al-Nahhas", 1_716_340, 5_408_267)
    val SAHEEH = StudyBook(
        20, "صحيح إنترناشونال (إنجليزي)", "Saheeh International", "صحيح إنترناشونال", "Saheeh International",
        StudyKind.TRANSLATION, StudySource.QF_TRANSLATION, 1_300_000, 912_348,
    )

    /**
     * Word by word i'rab: one pack of two dumps. The morphology is the Quranic Arabic Corpus (GNU GPL: every use names
     * the corpus with a link to corpus.quran.com); the syntax is the Quranic Treebank (MIT).
     */
    val WORDS = StudyBook(
        0, "الإعراب كلمة بكلمة", "Word by word i'rab", "المدونة القرآنية العربية وشجرة النحو القرآنية",
        "Quranic Arabic Corpus and Quranic Treebank", StudyKind.WORDS, StudySource.QURANPEDIA_WORDS, 5_630_015, WORDS_BYTES,
    )

    val all: List<StudyBook> = listOf(MUYASSAR, SAADI, IBN_KATHIR, TABARI, BAGHAWI, JALALAYN, MUJTABA, TIBYAN, NAHHAS, WORDS, WAHIDI, QURTUBI, JASSAS, SAHEEH)

    /** The packs a reader may download or delete; al-Muyassar comes and goes with the Mushaf. */
    val optional: List<StudyBook> = all - MUYASSAR

    fun byId(id: Int): StudyBook? = all.firstOrNull { it.id == id && it.source != StudySource.QF_TRANSLATION && it.source != StudySource.QURANPEDIA_WORDS }

    fun byKey(key: String): StudyBook? = all.firstOrNull { it.key == key }

    /** The books Quranpedia's changes feed speaks of: its tafsir, i'rab and asbab dumps, by their Quranpedia id. */
    val fromQuranpedia: List<StudyBook> get() = all.filter {
        it.source == StudySource.QURANPEDIA_TAFSIR || it.source == StudySource.QURANPEDIA_ASBAB || it.source == StudySource.QURANPEDIA_IRAB
    }

    /** The dumps' version when the app was built: the first sync asks Quranpedia what changed since then. */
    const val DUMP_VERSION = "2026-12-12"

    fun of(kind: StudyKind): List<StudyBook> = all.filter { it.kind == kind }
}

/**
 * What a Study Book says about a verse. Books often explain a few verses together: [verses] are the ayat of [surah]
 * this text covers, which may be more than the verse asked about.
 */
data class StudyEntry(val book: StudyBook, val surah: Int, val verses: IntRange, val text: String) {
    val grouped: Boolean get() = verses.first != verses.last
}

/** Study text as the sources give it (simple HTML with line breaks and tables), as plain text with paragraphs. */
object StudyText {
    private val breaks = Regex("(?i)<\\s*(br|/p|/div|/tr|/h[1-6]|/li)\\s*/?\\s*>[ \\t]*\\n?")
    private val cells = Regex("(?i)<\\s*/td\\s*>")
    private val tags = Regex("<[^>]*>")
    private val entities = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);")
    private val spaces = Regex("[ \\t]+")
    private val lineEdges = Regex(" *\\n *")
    private val blankLines = Regex("\\n{3,}")
    private val named = mapOf("nbsp" to " ", "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'")

    fun clean(html: String): String {
        var t = html.replace("\r", "")
        t = breaks.replace(t, "\n")
        t = cells.replace(t, " ")
        t = tags.replace(t, "")
        t = entities.replace(t) { m ->
            val e = m.groupValues[1]
            when {
                e.startsWith("#x") || e.startsWith("#X") -> e.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: m.value
                e.startsWith("#") -> e.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value
                else -> named[e.lowercase()] ?: m.value
            }
        }
        t = t.replace(' ', ' ')
        t = spaces.replace(t, " ")
        t = lineEdges.replace(t, "\n")
        t = blankLines.replace(t, "\n\n")
        return t.trim()
    }
}
