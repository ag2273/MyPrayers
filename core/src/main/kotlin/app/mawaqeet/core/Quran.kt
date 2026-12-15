package app.mawaqeet.core

import java.io.IOException

/** One verse of the Quran, as «سورة:آية» (2:255). */
data class VerseKey(val surah: Int, val ayah: Int) : Comparable<VerseKey> {
    init {
        require(surah in 1..QuranIndex.SURAHS) { "No surah $surah" }
        require(ayah in 1..QuranIndex.versesIn(surah)) { "Surah $surah has no verse $ayah" }
    }

    override fun compareTo(other: VerseKey): Int = compareValuesBy(this, other, { it.surah }, { it.ayah })

    override fun toString(): String = "$surah:$ayah"

    companion object {
        /** `"2:255"` as a [VerseKey], or null when it names no verse. */
        fun parse(text: String): VerseKey? {
            val parts = text.trim().split(':')
            if (parts.size != 2) return null
            val surah = parts[0].toIntOrNull() ?: return null
            val ayah = parts[1].toIntOrNull() ?: return null
            if (surah !in 1..QuranIndex.SURAHS || ayah !in 1..QuranIndex.versesIn(surah)) return null
            return VerseKey(surah, ayah)
        }
    }
}

/** Facts of the Quran that never change: 114 surahs, 6,236 verses, and the canonical verse numbering. */
object QuranIndex {
    const val SURAHS = 114
    const val VERSES = 6236

    /** Pages of the Madinah Mushaf (King Fahd Complex, 1421H print). */
    const val PAGES = 604

    private val COUNTS = intArrayOf(
        7, 286, 200, 176, 120, 165, 206, 75, 129, 109, 123, 111, 43, 52, 99, 128, 111, 110, 98, 135,
        112, 78, 118, 64, 77, 227, 93, 88, 69, 60, 34, 30, 73, 54, 45, 83, 182, 88, 75, 85,
        54, 53, 89, 59, 37, 35, 38, 29, 18, 45, 60, 49, 62, 55, 78, 96, 29, 22, 24, 13,
        14, 11, 11, 18, 12, 12, 30, 52, 52, 44, 28, 28, 20, 56, 40, 31, 50, 40, 46, 42,
        29, 19, 36, 25, 22, 17, 19, 26, 30, 20, 15, 21, 11, 8, 8, 19, 5, 8, 8, 11,
        11, 8, 3, 9, 5, 4, 7, 3, 6, 3, 5, 4, 5, 6,
    )

    /** Verse ids before each surah: the canonical id of [surah]'s first verse is `before[surah - 1] + 1`. */
    private val BEFORE = IntArray(SURAHS + 1).also { for (s in 1..SURAHS) it[s] = it[s - 1] + COUNTS[s - 1] }

    fun versesIn(surah: Int): Int = COUNTS[surah - 1]

    /** The canonical verse id each of the 240 quarters (رُبع الحزب) begins with; 8 quarters make a juz, 4 a hizb. */
    private val RUB_STARTS = intArrayOf(
        1, 33, 51, 67, 82, 99, 113, 131, 149, 165, 184, 196, 210, 226, 240, 250,
        260, 270, 279, 290, 308, 326, 345, 368, 386, 406, 426, 446, 464, 479, 494, 505,
        517, 529, 551, 567, 581, 593, 607, 628, 641, 656, 670, 681, 696, 710, 720, 736,
        751, 766, 778, 802, 825, 848, 863, 884, 900, 916, 930, 940, 955, 985, 1001, 1019,
        1042, 1071, 1096, 1110, 1125, 1143, 1161, 1182, 1201, 1221, 1236, 1254, 1269, 1281, 1295, 1310,
        1328, 1346, 1357, 1375, 1390, 1417, 1435, 1454, 1479, 1497, 1514, 1534, 1557, 1581, 1603, 1626,
        1649, 1673, 1697, 1712, 1726, 1742, 1760, 1778, 1803, 1851, 1902, 1931, 1952, 1976, 1991, 2012,
        2030, 2052, 2079, 2099, 2128, 2157, 2172, 2191, 2215, 2239, 2272, 2309, 2349, 2403, 2431, 2459,
        2484, 2512, 2534, 2566, 2596, 2614, 2633, 2655, 2674, 2709, 2748, 2792, 2812, 2826, 2844, 2856,
        2876, 2908, 2933, 2984, 3043, 3113, 3160, 3186, 3215, 3241, 3264, 3281, 3303, 3328, 3341, 3366,
        3386, 3410, 3440, 3463, 3491, 3514, 3534, 3551, 3564, 3584, 3593, 3616, 3630, 3652, 3675, 3701,
        3733, 3765, 3810, 3871, 3933, 3991, 4022, 4066, 4090, 4111, 4134, 4154, 4174, 4199, 4227, 4243,
        4265, 4285, 4299, 4323, 4349, 4382, 4431, 4485, 4511, 4531, 4555, 4578, 4601, 4613, 4626, 4657,
        4706, 4759, 4810, 4855, 4902, 4980, 5054, 5091, 5105, 5118, 5137, 5157, 5178, 5192, 5218, 5230,
        5242, 5272, 5324, 5394, 5448, 5495, 5552, 5610, 5673, 5759, 5830, 5885, 5949, 6024, 6091, 6155,
    )

    /** Where [verse] stands in the divisions of the Quran. */
    /** The first verse of hizb quarter [rub] (1..240). */
    fun rubStart(rub: Int): VerseKey = verseOf(RUB_STARTS[rub - 1])

    fun placeOf(verse: VerseKey): Place {
        val id = verseId(verse)
        var lo = 0
        var hi = RUB_STARTS.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (RUB_STARTS[mid] <= id) lo = mid else hi = mid - 1
        }
        return Place(rub = lo + 1)
    }

    /** Each surah's Arabic name, as the Mushaf titles it (without «سورة»). */
    val SURAH_NAMES_AR: List<String> = listOf(
        "الفاتحة", "البقرة", "آل عمران", "النساء", "المائدة", "الأنعام", "الأعراف", "الأنفال", "التوبة", "يونس",
        "هود", "يوسف", "الرعد", "إبراهيم", "الحجر", "النحل", "الإسراء", "الكهف", "مريم", "طه", "الأنبياء", "الحج",
        "المؤمنون", "النور", "الفرقان", "الشعراء", "النمل", "القصص", "العنكبوت", "الروم", "لقمان", "السجدة",
        "الأحزاب", "سبأ", "فاطر", "يس", "الصافات", "ص", "الزمر", "غافر", "فصلت", "الشورى", "الزخرف", "الدخان",
        "الجاثية", "الأحقاف", "محمد", "الفتح", "الحجرات", "ق", "الذاريات", "الطور", "النجم", "القمر", "الرحمن",
        "الواقعة", "الحديد", "المجادلة", "الحشر", "الممتحنة", "الصف", "الجمعة", "المنافقون", "التغابن", "الطلاق",
        "التحريم", "الملك", "القلم", "الحاقة", "المعارج", "نوح", "الجن", "المزمل", "المدثر", "القيامة", "الإنسان",
        "المرسلات", "النبأ", "النازعات", "عبس", "التكوير", "الانفطار", "المطففين", "الانشقاق", "البروج", "الطارق",
        "الأعلى", "الغاشية", "الفجر", "البلد", "الشمس", "الليل", "الضحى", "الشرح", "التين", "العلق", "القدر",
        "البينة", "الزلزلة", "العاديات", "القارعة", "التكاثر", "العصر", "الهمزة", "الفيل", "قريش", "الماعون",
        "الكوثر", "الكافرون", "النصر", "المسد", "الإخلاص", "الفلق", "الناس",
    )

    /** Each surah's name in Latin letters, for the English interface. */
    val SURAH_NAMES_EN: List<String> = listOf(
        "Al-Fatihah", "Al-Baqarah", "Ali 'Imran", "An-Nisa", "Al-Ma'idah", "Al-An'am", "Al-A'raf", "Al-Anfal",
        "At-Tawbah", "Yunus", "Hud", "Yusuf", "Ar-Ra'd", "Ibrahim", "Al-Hijr", "An-Nahl", "Al-Isra", "Al-Kahf",
        "Maryam", "Taha", "Al-Anbya", "Al-Hajj", "Al-Mu'minun", "An-Nur", "Al-Furqan", "Ash-Shu'ara", "An-Naml",
        "Al-Qasas", "Al-'Ankabut", "Ar-Rum", "Luqman", "As-Sajdah", "Al-Ahzab", "Saba", "Fatir", "Ya-Sin",
        "As-Saffat", "Sad", "Az-Zumar", "Ghafir", "Fussilat", "Ash-Shuraa", "Az-Zukhruf", "Ad-Dukhan", "Al-Jathiyah",
        "Al-Ahqaf", "Muhammad", "Al-Fath", "Al-Hujurat", "Qaf", "Adh-Dhariyat", "At-Tur", "An-Najm", "Al-Qamar",
        "Ar-Rahman", "Al-Waqi'ah", "Al-Hadid", "Al-Mujadila", "Al-Hashr", "Al-Mumtahanah", "As-Saf", "Al-Jumu'ah",
        "Al-Munafiqun", "At-Taghabun", "At-Talaq", "At-Tahrim", "Al-Mulk", "Al-Qalam", "Al-Haqqah", "Al-Ma'arij",
        "Nuh", "Al-Jinn", "Al-Muzzammil", "Al-Muddaththir", "Al-Qiyamah", "Al-Insan", "Al-Mursalat", "An-Naba",
        "An-Nazi'at", "'Abasa", "At-Takwir", "Al-Infitar", "Al-Mutaffifin", "Al-Inshiqaq", "Al-Buruj", "At-Tariq",
        "Al-A'la", "Al-Ghashiyah", "Al-Fajr", "Al-Balad", "Ash-Shams", "Al-Layl", "Ad-Duhaa", "Ash-Sharh", "At-Tin",
        "Al-'Alaq", "Al-Qadr", "Al-Bayyinah", "Az-Zalzalah", "Al-'Adiyat", "Al-Qari'ah", "At-Takathur", "Al-'Asr",
        "Al-Humazah", "Al-Fil", "Quraysh", "Al-Ma'un", "Al-Kawthar", "Al-Kafirun", "An-Nasr", "Al-Masad",
        "Al-Ikhlas", "Al-Falaq", "An-Nas",
    )

    /** Where each surah was revealed: M (Makkah) or D (Madinah). */
    private const val REVEALED = "MDDDDMMDDMMMDMMMMMMMMDMDMMMMMMMMDMMMMMMMMMMMMMDDDMMMMMDMDDDDDDDDDDMMMMMMMMMDMMMMMMMMMMMMMMMMMMMMMDDMMMMMMMMMMDMMMM"

    fun isMakki(surah: Int): Boolean = REVEALED[surah - 1] == 'M'

    fun surahName(surah: Int, arabic: Boolean): String = (if (arabic) SURAH_NAMES_AR else SURAH_NAMES_EN)[surah - 1]

    /** The canonical verse id (1 = 1:1 … 6236 = 114:6), as Quran Foundation numbers verses. */
    fun verseId(key: VerseKey): Int = BEFORE[key.surah - 1] + key.ayah

    fun verseOf(id: Int): VerseKey {
        require(id in 1..VERSES) { "No verse id $id" }
        var lo = 1
        var hi = SURAHS
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (BEFORE[mid] < id) lo = mid + 1 else hi = mid
        }
        return VerseKey(lo, id - BEFORE[lo - 1])
    }

    /** Whether «بسم الله الرحمن الرحيم» is printed above [surah] as its own line (not for At-Tawbah, and Al-Fatiha's is verse 1). */
    fun hasBismillahLine(surah: Int): Boolean = surah != 1 && surah != 9
}

/** A quarter of a hizb (1–240), with the juz (1–30), the hizb (1–60) and the quarter within it (1–4) it belongs to. */
data class Place(val rub: Int) {
    val juz: Int get() = (rub - 1) / 8 + 1
    val hizb: Int get() = (rub - 1) / 4 + 1
    val quarter: Int get() = (rub - 1) % 4 + 1
}

/** One positioned word of a Mushaf Page: its glyph in the page's own font, its verse, and whether it is the verse-end ornament. */
data class PageWord(val glyph: String, val verse: VerseKey, val isVerseEnd: Boolean)

/** One of the 15 lines of a Mushaf Page (pages 1 and 2 have 8). */
sealed interface PageLine {
    val number: Int

    data class Words(override val number: Int, val words: List<PageWord>) : PageLine

    /** The decorated surah title. */
    data class SurahTitle(override val number: Int, val surah: Int) : PageLine

    data class Bismillah(override val number: Int) : PageLine

    data class Blank(override val number: Int) : PageLine
}

/** A page of the Madinah Mushaf, line by line, as printed. */
data class MushafPage(val number: Int, val lines: List<PageLine>) {
    val verses: List<VerseKey>
        get() = lines.filterIsInstance<PageLine.Words>().flatMap { l -> l.words.map { it.verse } }.distinct()
}

/** A page ready to draw: its layout, and the stored name ([QuranFiles]) of its font (the page's QCF V2 TrueType font). */
data class ReadyPage(val page: MushafPage, val fontFile: String)

/** What [QuranLibrary.page] found. */
sealed interface PageResult {
    data class Ready(val ready: ReadyPage) : PageResult

    /** The page isn't on the phone and the site couldn't be reached. */
    data object Unavailable : PageResult
}

/** One record of the Mushaf layout as Quran Foundation's Content Sync serves it (resource `mushafs:1`, QCF V2). */
sealed interface MushafRecord {
    /** Which verses a page holds: surah → verse range. */
    data class Page(val number: Int, val verses: Map<Int, IntRange>) : MushafRecord

    data class Word(
        val page: Int,
        val line: Int,
        val positionInPage: Int,
        val verseId: Int,
        val glyph: String,
        /** `word` or `end` (the verse-end ornament); other kinds are kept as given. */
        val kind: String,
    ) : MushafRecord
}

/** Where the Quran comes from: Quran Foundation, through the app's token proxy. Calls block; they may throw [IOException]. */
interface QuranRemote {
    /** Streams every record of the Madinah Mushaf layout to [sink], in any order. */
    @Throws(IOException::class)
    fun mushafLayout(sink: (MushafRecord) -> Unit)

    /** Streams the Quran's text (verses in the Uthmani script, words in the simple script) to [sink], in any order. */
    @Throws(IOException::class)
    fun quranText(sink: (TextRecord) -> Unit)

    /** The QCF V2 TrueType font of [page]. */
    @Throws(IOException::class)
    fun pageFont(page: Int): ByteArray

    /** Streams every verse entry of Study Book [book] to [sink], in any order. */
    @Throws(IOException::class)
    fun studyBook(book: StudyBook, sink: (StudyRecord) -> Unit)

    /** What Quranpedia corrected or withdrew since [since] (a dump version or the last answer's [StudyChanges.until]). */
    @Throws(IOException::class)
    fun studyChanges(since: String): StudyChanges = throw IOException("No changes feed")

    /** [reciter]'s recording of [surah]: where it streams from, its size, and each verse's timing (#126). */
    @Throws(IOException::class)
    fun chapterAudio(reciter: Reciter, surah: Int): ChapterAudio = throw IOException("No recitations")

    /** Writes the recording at [url] to [out], telling [progress] the bytes so far now and then (#128). */
    @Throws(IOException::class)
    fun recording(url: String, out: java.io.OutputStream, progress: (Long) -> Unit): Unit = throw IOException("No recordings")
}

/** What a [QuranLibrary.sync] did: what it fetched again, the books it removed, and whether any step failed. */
data class QuranSyncResult(val refreshed: List<String>, val withdrawn: List<StudyBook>, val failed: Boolean)

/** The Quran's files on this phone (app-private storage). Names are relative paths like `layout/p003.tsv`. */
interface QuranFiles {
    fun read(name: String): ByteArray?

    /** Writes [bytes] so a reader never sees half a file. */
    fun write(name: String, bytes: ByteArray)

    fun exists(name: String): Boolean

    /** The size of [name] in bytes, 0 when it isn't there. */
    fun size(name: String): Long

    fun delete(name: String)

    /** Where a player can open [name] (a file URI), or null when it isn't there or can't be opened by URI. */
    fun uri(name: String): String? = null

    /** Writes what [fill] puts out as [name], all or nothing: when [fill] throws, no file is left. */
    fun writeStream(name: String, fill: (java.io.OutputStream) -> Unit) {
        val out = java.io.ByteArrayOutputStream()
        fill(out)
        write(name, out.toByteArray())
    }

    /** [length] bytes of [name] from [offset], or null when it isn't there. */
    fun readRange(name: String, offset: Long, length: Int): ByteArray? =
        read(name)?.takeIf { offset + length <= it.size }?.copyOfRange(offset.toInt(), offset.toInt() + length)
}

/** How much of the Mushaf is on the phone: the layout, and the fonts of [pagesReady] of the 604 pages. */
data class MushafOnPhone(val hasLayout: Boolean, val pagesReady: Int, val bytes: Long) {
    val complete: Boolean get() = hasLayout && pagesReady == QuranIndex.PAGES
}

/**
 * The Quran on this phone: the one place the app asks for Mushaf Pages and what they hold. The layout of all 604
 * pages comes in one go the first time it is needed (a few megabytes); each page's font is fetched the first time
 * that page is opened and kept, so a page seen once opens without internet.
 */
class QuranLibrary(private val remote: QuranRemote, private val files: QuranFiles) {
    @Volatile
    private var index: Map<Int, Map<Int, IntRange>>? = null

    /** Whether the layout of the Mushaf is on the phone. */
    val hasLayout: Boolean get() = loadIndex() != null

    /** Fetches the Mushaf layout if it isn't on the phone yet. */
    @Throws(IOException::class)
    fun ensureLayout() {
        if (loadIndex() != null) return
        // Pages next to each other load together; only one of them fetches the layout.
        synchronized(layoutLock) { if (loadIndex() == null) fetchLayout() }
    }

    private val layoutLock = Any()

    private fun fetchLayout() {
        val pages = HashMap<Int, Map<Int, IntRange>>()
        val words = HashMap<Int, MutableList<MushafRecord.Word>>()
        remote.mushafLayout { record ->
            when (record) {
                is MushafRecord.Page -> pages[record.number] = record.verses
                is MushafRecord.Word -> words.getOrPut(record.page) { mutableListOf() } += record
            }
        }
        if (pages.size != QuranIndex.PAGES || (1..QuranIndex.PAGES).any { it !in words }) {
            throw IOException("Incomplete Mushaf layout: ${pages.size} pages, words on ${words.size}")
        }
        for ((page, list) in words) {
            val text = list.sortedBy { it.positionInPage }.joinToString("\n") {
                listOf(it.line, it.verseId, it.kind, it.glyph).joinToString("\t")
            }
            files.write(pageFile(page), text.toByteArray(Charsets.UTF_8))
        }
        // The index goes last: its presence means the whole layout is on the phone.
        val indexText = pages.toSortedMap().entries.joinToString("\n") { (page, verses) ->
            page.toString() + "\t" + verses.toSortedMap().entries.joinToString(",") { (s, r) -> "$s:${r.first}-${r.last}" }
        }
        files.write(INDEX, indexText.toByteArray(Charsets.UTF_8))
        index = null
    }

    /** The Mushaf Page that holds [verse], or null before the layout is on the phone. */
    fun pageOf(verse: VerseKey): Int? {
        val idx = loadIndex() ?: return null
        return idx.entries.firstOrNull { (_, v) -> v[verse.surah]?.contains(verse.ayah) == true }?.key
    }

    /** The page that opens surah [surah], or null before the layout is on the phone. */
    fun surahPage(surah: Int): Int? = pageOf(VerseKey(surah, 1))

    /** The page that opens hizb quarter [rub] (1..240; juz j opens at quarter 8j-7), or null before the layout. */
    fun rubPage(rub: Int): Int? = pageOf(QuranIndex.rubStart(rub))

    /** The verses on [page], or null before the layout is on the phone. */
    fun versesOn(page: Int): List<VerseKey>? {
        val idx = loadIndex() ?: return null
        return idx[page]?.toSortedMap()?.flatMap { (s, r) -> r.map { VerseKey(s, it) } }
    }

    @Volatile
    private var verses: List<StoredVerse>? = null

    private class StoredVerse(val key: VerseKey, val words: List<String>, val searchable: List<String>)

    /** Whether the Quran's text (for search) is on the phone. */
    val hasText: Boolean get() = files.exists(TEXT)

    /** Fetches the Quran's text if it isn't on the phone yet. */
    @Throws(IOException::class)
    fun ensureText() {
        if (files.exists(TEXT)) return
        synchronized(textLock) { if (!files.exists(TEXT)) fetchText() }
    }

    private fun fetchText() {
        val uthmani = HashMap<Int, String>()
        val words = HashMap<Int, MutableList<TextRecord.Word>>()
        remote.quranText { record ->
            when (record) {
                is TextRecord.Verse -> uthmani[record.id] = record.uthmani
                is TextRecord.Word -> if (record.kind == "word") words.getOrPut(record.verseId) { mutableListOf() } += record
            }
        }
        if (uthmani.size != QuranIndex.VERSES) throw IOException("Incomplete Quran text: ${uthmani.size} verses")
        // One verse a line: id, the Uthmani words, and the simple-script words, each word list split by '|'.
        val text = (1..QuranIndex.VERSES).joinToString("\n") { id ->
            val simple = words[id].orEmpty().sortedBy { it.position }.joinToString("|") { it.imlaei.replace('|', ' ') }
            id.toString() + "\t" + uthmani.getValue(id).trim().split(Regex("\\s+")).joinToString("|") + "\t" + simple
        }
        files.write(TEXT, text.toByteArray(Charsets.UTF_8))
        verses = null
    }

    private val textLock = Any()

    private fun loadVerses(): List<StoredVerse>? {
        verses?.let { return it }
        val text = files.read(TEXT)?.toString(Charsets.UTF_8) ?: return null
        val parsed = text.lineSequence().filter { it.isNotBlank() }.map { row ->
            val c = row.split('\t')
            val uthmani = c[1].split('|')
            val simple = c.getOrNull(2)?.split('|').orEmpty()
            // Search the simple script word by word; a verse without it falls back to its Uthmani words.
            val searchable = (if (simple.size == uthmani.size) simple else uthmani).map(ArabicText::normalize)
            StoredVerse(QuranIndex.verseOf(c[0].toInt()), uthmani, searchable)
        }.toList()
        verses = parsed
        return parsed
    }

    /**
     * Verses whose words hold every word of [query], typed with or without tashkeel, in Quran order, at most [limit].
     * Fetches the text first when it isn't on the phone.
     */
    @Throws(IOException::class)
    fun search(query: String, limit: Int = 200): List<SearchHit> {
        val terms = ArabicText.normalize(query).split(' ').filter { it.isNotEmpty() }
        if (terms.isEmpty()) return emptyList()
        ensureText()
        // Results show their page, so fetch the layout too; search still works without it.
        runCatching { ensureLayout() }
        val all = loadVerses() ?: return emptyList()
        val hits = ArrayList<SearchHit>()
        for (v in all) {
            val matched = HashSet<Int>()
            var everyTerm = true
            for (term in terms) {
                val at = v.searchable.indices.filter { v.searchable[it].contains(term) }
                if (at.isEmpty()) {
                    everyTerm = false
                    break
                }
                matched += at
            }
            if (!everyTerm) continue
            hits += SearchHit(v.key, pageOf(v.key), v.words, matched)
            if (hits.size >= limit) break
        }
        return hits
    }

    /** The verse's Uthmani text, or null while the Quran's text isn't on the phone. */
    fun verseText(verse: VerseKey): String? = loadVerses()?.getOrNull(QuranIndex.verseId(verse) - 1)?.words?.joinToString(" ")

    /** Whether Study Book [book] is on the phone. */
    fun hasBook(book: StudyBook): Boolean = files.exists(bookIndexFile(book))

    /** What Study Book [book] takes on the phone, in bytes (0 when it isn't there). */
    fun bookBytes(book: StudyBook): Long = if (!hasBook(book)) 0 else files.size(bookIndexFile(book)) + files.size(textFileOf(book))

    /**
     * Fetches Study Book [book] if it isn't on the phone yet. Its text is kept once per distinct entry (books often
     * repeat one explanation for several verses) with an index of where each verse's entry is, so even the largest
     * book is read a verse at a time, never held in memory.
     */
    @Throws(IOException::class)
    fun ensureBook(book: StudyBook) {
        if (hasBook(book)) return
        synchronized(bookLock) {
            if (hasBook(book)) return
            if (book.id in withdrawn() && book in StudyBooks.fromQuranpedia) throw IOException("Withdrawn study book ${book.key}")
            fetchBook(book, bookTextFile(book))
        }
    }

    /**
     * Fetches [book] again over the copy on the phone, which stays readable until the new one is whole: the new text
     * goes to the other of the book's two text files, then the index switches to it.
     */
    @Throws(IOException::class)
    private fun refreshBook(book: StudyBook) {
        synchronized(bookLock) {
            if (!hasBook(book)) return
            val current = textFileOf(book)
            val next = if (current == bookTextFile(book)) bookSpareFile(book) else bookTextFile(book)
            fetchBook(book, next)
            if (current != next) files.delete(current)
        }
    }

    private fun fetchBook(book: StudyBook, textName: String) {
        // Distinct entries are told apart by a digest, so a large book's text never sits in memory.
        val seen = HashMap<String, Long>()
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        val entries = java.util.TreeMap<Int, Long>()
        var position = 0L
        files.writeStream(textName) { out ->
            remote.studyBook(book) { r ->
                // Word by word entries are already plain lines; cleaning would fold their tabs.
                val text = if (book.kind == StudyKind.WORDS) r.text.trim() else StudyText.clean(r.text)
                if (text.isNotEmpty()) {
                    // An entry is its offset (high 40 bits) and length (low 24 bits) in the text file.
                    val bytes = text.toByteArray(Charsets.UTF_8)
                    val key = java.util.Base64.getEncoder().encodeToString(digest.digest(bytes))
                    entries[QuranIndex.verseId(r.verse)] = seen.getOrPut(key) {
                        out.write(bytes)
                        val entry = (position shl 24) or bytes.size.toLong()
                        position += bytes.size
                        entry
                    }
                }
            }
        }
        if (entries.isEmpty()) {
            files.delete(textName)
            throw IOException("Empty study book ${book.key}")
        }
        // The index goes last: its presence means the whole book is on the phone. It names its text file when that
        // is the spare one.
        val header = if (textName == bookTextFile(book)) "" else "$TEXT_HEADER\t$textName\n"
        val index = header + entries.entries.joinToString("\n") { (id, entry) -> "$id\t$entry" }
        files.write(bookIndexFile(book), index.toByteArray(Charsets.UTF_8))
        bookIndexes.remove(book.key)
        bookTexts.remove(book.key)
    }

    /** Removes Study Book [book] from the phone. */
    fun deleteBook(book: StudyBook) {
        synchronized(bookLock) {
            files.delete(bookIndexFile(book))
            files.delete(bookTextFile(book))
            files.delete(bookSpareFile(book))
            bookIndexes.remove(book.key)
            bookTexts.remove(book.key)
        }
    }

    private val bookLock = Any()
    private val bookIndexes = java.util.concurrent.ConcurrentHashMap<String, Map<Int, Long>>()
    private val bookTexts = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** The file that holds [book]'s text now: its own, or the spare one a refresh switched to. */
    private fun textFileOf(book: StudyBook): String {
        bookTexts[book.key]?.let { return it }
        bookIndex(book)
        return bookTexts[book.key] ?: bookTextFile(book)
    }

    private fun bookIndex(book: StudyBook): Map<Int, Long>? {
        bookIndexes[book.key]?.let { return it }
        val text = files.read(bookIndexFile(book))?.toString(Charsets.UTF_8) ?: return null
        val parsed = HashMap<Int, Long>()
        var textName = bookTextFile(book)
        for (row in text.lineSequence()) {
            val tab = row.indexOf('\t')
            if (tab <= 0) continue
            val head = row.substring(0, tab)
            if (head == TEXT_HEADER) textName = row.substring(tab + 1) else parsed[head.toInt()] = row.substring(tab + 1).toLong()
        }
        bookTexts[book.key] = textName
        bookIndexes[book.key] = parsed
        return parsed
    }

    /**
     * What [book] says about [verse], or null when the book says nothing about it or isn't on the phone. When the book
     * explains neighbouring verses of the surah in one text, the entry names all of them.
     */
    fun study(book: StudyBook, verse: VerseKey): StudyEntry? {
        val index = bookIndex(book) ?: return null
        val id = QuranIndex.verseId(verse)
        val entry = index[id] ?: return null
        val bytes = files.readRange(textFileOf(book), entry ushr 24, (entry and 0xFFFFFF).toInt()) ?: return null
        var first = verse.ayah
        while (first > 1 && index[id - (verse.ayah - first) - 1] == entry) first--
        var last = verse.ayah
        val count = QuranIndex.versesIn(verse.surah)
        while (last < count && index[id + (last - verse.ayah) + 1] == entry) last++
        return StudyEntry(book, verse.surah, first..last, bytes.toString(Charsets.UTF_8))
    }

    /** The words of [verse] with their i'rab and morphology (#131), or null while the word by word pack isn't on the phone. */
    fun words(verse: VerseKey): List<VerseWord>? {
        if (!hasBook(StudyBooks.WORDS)) return null
        return study(StudyBooks.WORDS, verse)?.let { VerseWords.decode(it.text) }.orEmpty()
    }

    private val chapters = java.util.concurrent.ConcurrentHashMap<String, ChapterAudio>()

    /**
     * [reciter]'s recording of [surah] with its verse timings: the one downloaded to the phone if there is one (it
     * plays without internet), otherwise asked for once per run of the app (they are small) and streamed from
     * [ChapterAudio.url].
     */
    @Throws(IOException::class)
    fun chapterAudio(reciter: Reciter, surah: Int): ChapterAudio {
        require(surah in 1..QuranIndex.SURAHS) { "No surah $surah" }
        val key = "${reciter.key}/$surah"
        localRecording(reciter, surah)?.let { local ->
            chapters[key] = local
            return local
        }
        chapters[key]?.let { return it }
        val audio = remoteChapter(reciter, surah)
        chapters[key] = audio
        return audio
    }

    private fun remoteChapter(reciter: Reciter, surah: Int): ChapterAudio {
        val audio = remote.chapterAudio(reciter, surah)
        if (audio.verses.isEmpty()) throw IOException("No timings for ${reciter.key}/$surah")
        return audio
    }

    /** [reciter]'s recording of [surah] if it was asked for already, without going online. */
    fun chapterAudioIfKnown(reciter: Reciter, surah: Int): ChapterAudio? = chapters["${reciter.key}/$surah"]

    /** Whether [reciter]'s recording of [surah] is on the phone (#128). */
    fun hasRecording(reciter: Reciter, surah: Int): Boolean =
        files.exists(timingsFile(reciter, surah)) && files.exists(recordingFile(reciter, surah))

    /** The surah recordings on the phone, by reciter (in [Reciters.all] order) then surah, with their sizes. */
    fun recordingsOnPhone(): List<SurahRecording> = Reciters.all.flatMap { reciter ->
        (1..QuranIndex.SURAHS).filter { hasRecording(reciter, it) }.map { surah ->
            SurahRecording(reciter, surah, files.size(recordingFile(reciter, surah)) + files.size(timingsFile(reciter, surah)))
        }
    }

    /**
     * Downloads [reciter]'s recording of [surah] to the phone (#128), telling [progress] the bytes so far and the size
     * expected. The timings are written last, so a dropped download leaves nothing that counts as on the phone.
     */
    @Throws(IOException::class)
    fun downloadRecording(reciter: Reciter, surah: Int, progress: (done: Long, total: Long) -> Unit = { _, _ -> }) {
        val audio = chapters["${reciter.key}/$surah"]?.takeIf { it.url.startsWith("http") } ?: remoteChapter(reciter, surah)
        files.delete(timingsFile(reciter, surah))
        try {
            files.writeStream(recordingFile(reciter, surah)) { out ->
                remote.recording(audio.url, out) { done -> progress(done, audio.downloadBytes) }
            }
        } catch (e: IOException) {
            files.delete(recordingFile(reciter, surah))
            throw e
        }
        val timings = buildString {
            append("bytes\t").append(audio.bytes).append('\n')
            audio.verses.forEach { v -> append(v.ayah).append('\t').append(v.fromMs).append('\t').append(v.toMs).append('\n') }
        }
        files.write(timingsFile(reciter, surah), timings.toByteArray())
        chapters.remove("${reciter.key}/$surah")
    }

    /** Removes [reciter]'s recording of [surah] from the phone; it streams again. */
    fun deleteRecording(reciter: Reciter, surah: Int) {
        files.delete(timingsFile(reciter, surah))
        files.delete(recordingFile(reciter, surah))
        chapters.remove("${reciter.key}/$surah")
    }

    /** Removes every recording of [reciter] from the phone. */
    fun deleteRecordings(reciter: Reciter) = (1..QuranIndex.SURAHS).forEach { deleteRecording(reciter, it) }

    private fun localRecording(reciter: Reciter, surah: Int): ChapterAudio? {
        if (!files.exists(recordingFile(reciter, surah))) return null
        val text = files.read(timingsFile(reciter, surah))?.toString(Charsets.UTF_8) ?: return null
        val url = files.uri(recordingFile(reciter, surah)) ?: return null
        var bytes = 0L
        val verses = text.lineSequence().filter { it.isNotBlank() }.mapNotNull { line ->
            val parts = line.split('\t')
            if (parts[0] == "bytes") {
                bytes = parts.getOrNull(1)?.toLongOrNull() ?: 0
                null
            } else {
                VerseTiming(parts[0].toInt(), parts[1].toLong(), parts[2].toLong())
            }
        }.toList()
        if (verses.isEmpty()) return null
        return ChapterAudio(reciter, surah, url, bytes, verses)
    }

    /** The Quranpedia books withdrawn since the app was built (by id): they are removed and no longer offered. */
    fun withdrawn(): Set<Int> =
        files.read(WITHDRAWN)?.toString(Charsets.UTF_8)?.lineSequence()?.mapNotNull { it.trim().toIntOrNull() }?.toSet().orEmpty()

    /**
     * The weekly sync (#125): fetches again what came from Quran Foundation (the layout, the text, the English
     * meanings), asks Quranpedia what it corrected or withdrew since the last sync, fetches corrected books again
     * and removes withdrawn ones. Each step stands alone: one that fails leaves what is on the phone as it was, and
     * the next sync asks again from the same point.
     */
    fun sync(): QuranSyncResult {
        val refreshed = mutableListOf<String>()
        val withdrawnNow = mutableListOf<StudyBook>()
        var failed = false
        fun step(name: String, block: () -> Unit) {
            try {
                block()
                refreshed += name
            } catch (e: IOException) {
                failed = true
            }
        }
        if (hasLayout) step("layout") { synchronized(layoutLock) { fetchLayout() } }
        if (hasText) step("text") { synchronized(textLock) { fetchText() } }
        for (book in StudyBooks.all.filter { it.source == StudySource.QF_TRANSLATION && hasBook(it) }) step(book.key) { refreshBook(book) }
        try {
            val since = files.read(SINCE)?.toString(Charsets.UTF_8)?.trim()?.ifEmpty { null } ?: StudyBooks.DUMP_VERSION
            val changes = remote.studyChanges(since)
            if (changes.removed.isNotEmpty()) {
                val all = withdrawn() + changes.removed
                files.write(WITHDRAWN, all.sorted().joinToString("\n").toByteArray(Charsets.UTF_8))
                for (book in StudyBooks.fromQuranpedia.filter { it.id in changes.removed && hasBook(it) }) {
                    deleteBook(book)
                    withdrawnNow += book
                }
            }
            var allFetched = true
            for (book in StudyBooks.fromQuranpedia.filter { hasBook(it) && (changes.everything || it.id in changes.changed) }) {
                try {
                    refreshBook(book)
                    refreshed += book.key
                } catch (e: IOException) {
                    allFetched = false
                }
            }
            // Ask from this answer next time only when every correction is on the phone.
            if (allFetched) files.write(SINCE, changes.until.toByteArray(Charsets.UTF_8)) else failed = true
        } catch (e: IOException) {
            failed = true
        }
        return QuranSyncResult(refreshed, withdrawnNow, failed)
    }

    /** What of the Mushaf is on the phone now. */
    fun onPhone(): MushafOnPhone {
        val layout = loadIndex() != null
        var ready = 0
        var bytes = 0L
        for (page in 1..QuranIndex.PAGES) {
            val font = files.size(fontFile(page))
            if (font > 0) ready++
            bytes += font + files.size(pageFile(page))
        }
        return MushafOnPhone(layout, ready, bytes + files.size(INDEX) + files.size(TEXT) + bookBytes(StudyBooks.MUYASSAR))
    }

    /**
     * Downloads the whole Mushaf: the layout, then every page font that isn't on the phone yet, so an interrupted
     * download carries on where it stopped. [onPage] hears each page as it lands; [keepGoing] is asked between pages.
     */
    @Throws(IOException::class)
    fun downloadMushaf(onPage: (MushafOnPhone) -> Unit = {}, keepGoing: () -> Boolean = { true }) {
        ensureLayout()
        ensureText()
        // Al-Muyassar comes with the Mushaf, so every verse has its tafsir offline.
        ensureBook(StudyBooks.MUYASSAR)
        var now = onPhone()
        onPage(now)
        for (page in 1..QuranIndex.PAGES) {
            if (!keepGoing()) return
            val font = fontFile(page)
            if (files.exists(font)) continue
            val bytes = remote.pageFont(page)
            if (bytes.isEmpty()) throw IOException("Empty font for page $page")
            files.write(font, bytes)
            now = now.copy(pagesReady = now.pagesReady + 1, bytes = now.bytes + bytes.size)
            onPage(now)
        }
    }

    /** Removes every downloaded page and the layout; pages download again one by one as they are read. */
    fun deleteMushaf() {
        synchronized(layoutLock) {
            files.delete(INDEX)
            index = null
            files.delete(TEXT)
            verses = null
            deleteBook(StudyBooks.MUYASSAR)
            for (page in 1..QuranIndex.PAGES) {
                files.delete(fontFile(page))
                files.delete(pageFile(page))
            }
        }
    }

    /** Whether [page] opens without internet. */
    fun isOnPhone(page: Int): Boolean = loadIndex() != null && files.exists(fontFile(page))

    /**
     * [number] ready to draw. Fetches the layout and the page's font when they aren't on the phone; when that fails
     * the page is [PageResult.Unavailable].
     */
    fun page(number: Int): PageResult {
        require(number in 1..QuranIndex.PAGES) { "No page $number" }
        return try {
            ensureLayout()
            val font = fontFile(number)
            if (!files.exists(font)) {
                val bytes = remote.pageFont(number)
                if (bytes.isEmpty()) throw IOException("Empty font for page $number")
                files.write(font, bytes)
            }
            PageResult.Ready(ReadyPage(layout(number), font))
        } catch (e: IOException) {
            PageResult.Unavailable
        }
    }

    private fun layout(number: Int): MushafPage {
        val idx = checkNotNull(loadIndex())
        val text = files.read(pageFile(number))?.toString(Charsets.UTF_8) ?: throw IOException("No layout for page $number")
        val byLine = text.lineSequence().filter { it.isNotBlank() }.map { row ->
            val c = row.split('\t', limit = 4)
            c[0].toInt() to PageWord(c[3], QuranIndex.verseOf(c[1].toInt()), c[2] == "end")
        }.groupBy({ it.first }, { it.second })
        val lineCount = if (number <= 2) byLine.keys.max() else LINES
        // Surahs that begin on this page, in order, with the line their first word is on.
        val starts = idx[number].orEmpty().filter { it.value.first == 1 }.keys.sorted().map { surah ->
            surah to byLine.entries.first { (_, ws) -> ws.any { it.verse == VerseKey(surah, 1) } }.key
        }
        val nextPageStart = idx[number + 1]?.entries?.firstOrNull { it.value.first == 1 }?.key
        // A surah that begins at the top of a page can have its title on the last line of the page before, and only
        // its bismillah above it.
        val titleOnPageBefore = number > 3 && LINES !in wordLines(number - 1)
        val bismillahOnPageAfter = number in 3 until QuranIndex.PAGES && 1 !in wordLines(number + 1)
        val lines = arrayOfNulls<PageLine>(lineCount + 1)
        for ((n, ws) in byLine) lines[n] = PageLine.Words(n, ws)
        // Every run of lines without words sits above the surah that begins after it: the title, then the bismillah.
        var n = 1
        while (n <= lineCount) {
            if (lines[n] != null) { n++; continue }
            val runStart = n
            while (n <= lineCount && lines[n] == null) n++
            val runEnd = n - 1
            val atEnd = runEnd == lineCount && starts.none { it.second > runEnd }
            val surah = if (atEnd) nextPageStart else starts.firstOrNull { it.second > runEnd }?.first
            var line = runEnd
            val title = surah != null && !(runStart == 1 && titleOnPageBefore)
            val bismillah = surah != null && QuranIndex.hasBismillahLine(surah) && !(atEnd && bismillahOnPageAfter)
            if (bismillah && line >= runStart) lines[line] = PageLine.Bismillah(line--)
            if (title && line >= runStart) lines[line] = PageLine.SurahTitle(line--, surah!!)
            for (b in runStart..line) lines[b] = PageLine.Blank(b)
        }
        return MushafPage(number, (1..lineCount).map { checkNotNull(lines[it]) })
    }

    /** The lines of [page] that hold words. */
    private fun wordLines(page: Int): Set<Int> =
        files.read(pageFile(page))?.toString(Charsets.UTF_8)?.lineSequence()?.filter { it.isNotBlank() }
            ?.map { it.substringBefore('\t').toInt() }?.toSet().orEmpty()

    private fun loadIndex(): Map<Int, Map<Int, IntRange>>? {
        index?.let { return it }
        val text = files.read(INDEX)?.toString(Charsets.UTF_8) ?: return null
        val parsed = text.lineSequence().filter { it.isNotBlank() }.associate { row ->
            val (page, list) = row.split('\t', limit = 2)
            page.toInt() to list.split(',').associate { part ->
                val (s, range) = part.split(':')
                val (a, b) = range.split('-')
                s.toInt() to a.toInt()..b.toInt()
            }
        }
        index = parsed
        return parsed
    }

    companion object {
        /**
         * The whole Mushaf on the phone, in bytes: the 604 QCF V2 page fonts (208,121,760 bytes, measured
         * 2026-12-14), the layout files written from Content Sync (about 1.4 MB) and the text for search (2.7 MB) and al-Muyassar (2.1 MB, Quranpedia dump 2026-08-10).
         */
        const val MUSHAF_BYTES: Long = 208_121_760L + 1_364_569L + 2_686_735L + 2_119_909L

        private const val LINES = 15
        private const val INDEX = "layout/index.tsv"
        private const val TEXT = "text/verses.tsv"

        // Built by hand, not with format(): on an Arabic phone format() writes Arabic digits.
        private fun bookTextFile(book: StudyBook) = "books/${book.key}.txt"

        private fun surahFile(surah: Int) = surah.toString().padStart(3, '0')

        private fun recordingFile(reciter: Reciter, surah: Int) = "audio/${reciter.key}/${surahFile(surah)}.mp3"

        private fun timingsFile(reciter: Reciter, surah: Int) = "audio/${reciter.key}/${surahFile(surah)}.tsv"

        private fun bookIndexFile(book: StudyBook) = "books/${book.key}.idx"

        /** Where a refreshed book's text goes while the old one is still read; the two take turns. */
        private fun bookSpareFile(book: StudyBook) = "books/${book.key}.b.txt"

        /** The index line that names the book's text file when it is the spare one. */
        private const val TEXT_HEADER = "text"
        private const val SINCE = "sync/quranpedia-since.txt"
        private const val WITHDRAWN = "sync/withdrawn.txt"

        private fun pageFile(page: Int) = "layout/p" + page.toString().padStart(3, '0') + ".tsv"

        private fun fontFile(page: Int) = "fonts/v2/p" + page.toString().padStart(3, '0') + ".ttf"
    }
}
