package app.mawaqeet.core

import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QuranLibraryTest {
    private val site = FakeQuranSite()
    private val files = InMemoryQuranFiles()
    private val library = QuranLibrary(site, files)

    private fun ready(page: Int): ReadyPage = assertIs<PageResult.Ready>(library.page(page)).ready

    @Test
    fun theWholeMushafDownloadsAndThenEveryPageOpensOffline() {
        val heard = mutableListOf<MushafOnPhone>()
        library.downloadMushaf(onPage = { heard += it })

        val onPhone = library.onPhone()
        assertTrue(onPhone.complete)
        assertEquals(QuranIndex.PAGES, onPhone.pagesReady)
        assertEquals(onPhone, heard.last())
        assertEquals((1..QuranIndex.PAGES).toList(), site.fontCalls)
        site.online = false
        for (page in 1..QuranIndex.PAGES) assertIs<PageResult.Ready>(library.page(page), "page $page")
    }

    @Test
    fun anInterruptedDownloadCarriesOnWithoutFetchingFinishedPagesAgain() {
        library.page(5)
        site.dropAtFont = 300
        assertFailsWith<IOException> { library.downloadMushaf() }
        assertEquals(299, library.onPhone().pagesReady)

        site.dropAtFont = null
        site.fontCalls.clear()
        library.downloadMushaf()
        assertEquals((300..QuranIndex.PAGES).toList(), site.fontCalls)
        assertEquals(1, site.layoutCalls)
        assertTrue(library.onPhone().complete)
    }

    @Test
    fun aStoppedDownloadKeepsWhatItHas() {
        var pages = 0
        library.downloadMushaf(onPage = { pages = it.pagesReady }, keepGoing = { pages < 10 })
        assertEquals(10, library.onPhone().pagesReady)
        assertFalse(library.onPhone().complete)
    }

    @Test
    fun deletingTheMushafFreesTheSpaceAndPagesComeBackOneByOne() {
        library.downloadMushaf()
        library.deleteMushaf()

        assertEquals(MushafOnPhone(hasLayout = false, pagesReady = 0, bytes = 0), library.onPhone())
        assertTrue(files.stored.isEmpty())
        assertFalse(library.isOnPhone(1))
        site.fontCalls.clear()
        assertIs<PageResult.Ready>(library.page(7))
        assertEquals(listOf(7), site.fontCalls)
        assertEquals(1, library.onPhone().pagesReady)
    }

    @Test
    fun theMushafSizeIsAboutTwoHundredAndTenMegabytes() {
        assertTrue(QuranLibrary.MUSHAF_BYTES in 200_000_000L..220_000_000L)
    }

    @Test
    fun searchFindsWordsTypedWithoutTashkeel() {
        val hits = library.search("بالغيب")
        assertEquals(listOf(VerseKey(2, 3)), hits.map { it.verse })
        assertEquals(2, hits.single().page)
        assertEquals(setOf(2), hits.single().matched)
        assertEquals("بِٱلۡغَيۡبِ", hits.single().words[2])
    }

    @Test
    fun searchFoldsHamzaAndAlefFormsAndNeedsEveryWord() {
        assertEquals(listOf(VerseKey(2, 3), VerseKey(2, 4)), library.search("يؤمنون").map { it.verse })
        assertEquals(listOf(VerseKey(2, 4)), library.search("انزل اليك").map { it.verse })
        assertEquals(listOf(VerseKey(2, 4)), library.search("أُنزِلَ").map { it.verse })
        // The simple script spells الصلاة as it is typed (the Uthmani one has ٱلصَّلَوٰةَ).
        assertEquals(listOf(VerseKey(2, 3)), library.search("الصلاة").map { it.verse })
        assertTrue(library.search("الصلاة اليك").isEmpty())
        assertTrue(library.search("  ").isEmpty())
    }

    @Test
    fun afterTheDownloadSearchWorksOffline() {
        library.downloadMushaf()
        site.online = false
        assertEquals(listOf(VerseKey(2, 3)), library.search("بالغيب").map { it.verse })
        assertEquals(1, site.textCalls)
    }

    @Test
    fun afterTheDownloadMuyassarExplainsEveryVerseOffline() {
        library.downloadMushaf()
        site.online = false
        val entry = assertNotNull(library.study(StudyBooks.MUYASSAR, VerseKey(114, 6)))
        assertEquals("tafsir of 114:6", entry.text)
        assertEquals(6..6, entry.verses)
        assertEquals(1, site.bookCalls)
    }

    @Test
    fun versesExplainedTogetherNameEveryVerseTheyCover() {
        library.ensureBook(StudyBooks.MUYASSAR)
        for (ayah in 3..5) {
            val entry = assertNotNull(library.study(StudyBooks.MUYASSAR, VerseKey(2, ayah)))
            assertEquals(3..5, entry.verses)
            assertTrue(entry.grouped)
        }
        assertEquals(2..2, assertNotNull(library.study(StudyBooks.MUYASSAR, VerseKey(2, 2))).verses)
        assertEquals(6..6, assertNotNull(library.study(StudyBooks.MUYASSAR, VerseKey(2, 6))).verses)
    }

    @Test
    fun studyTextKeepsItsLineBreaks() {
        library.ensureBook(StudyBooks.MUYASSAR)
        assertEquals("first line\nsecond line \\ end", assertNotNull(library.study(StudyBooks.MUYASSAR, VerseKey(1, 2))).text)
    }

    @Test
    fun withoutTheBookThereIsNoStudyAndDeletingTheMushafRemovesIt() {
        assertEquals(null, library.study(StudyBooks.MUYASSAR, VerseKey(1, 1)))
        library.downloadMushaf()
        assertTrue(library.hasBook(StudyBooks.MUYASSAR))
        assertEquals(REAL_TEXT.getValue(11).first, library.verseText(VerseKey(2, 4)))
        library.deleteMushaf()
        assertEquals(false, library.hasBook(StudyBooks.MUYASSAR))
        assertEquals(null, library.study(StudyBooks.MUYASSAR, VerseKey(1, 1)))
    }

    @Test
    fun anOptionalPackIsDownloadedAndDeletedOnItsOwn() {
        library.downloadMushaf()
        assertFalse(library.hasBook(StudyBooks.SAADI))
        assertNull(library.study(StudyBooks.SAADI, VerseKey(2, 2)))
        library.ensureBook(StudyBooks.SAADI)
        assertTrue(library.hasBook(StudyBooks.SAADI))
        assertTrue(library.bookBytes(StudyBooks.SAADI) > 0)
        site.online = false
        assertEquals("tafsir of 2:2", assertNotNull(library.study(StudyBooks.SAADI, VerseKey(2, 2))).text)
        library.deleteBook(StudyBooks.SAADI)
        assertFalse(library.hasBook(StudyBooks.SAADI))
        assertEquals(0, library.bookBytes(StudyBooks.SAADI))
        assertNull(library.study(StudyBooks.SAADI, VerseKey(2, 2)))
        assertNotNull(library.study(StudyBooks.MUYASSAR, VerseKey(2, 2)))
    }

    @Test
    fun asbabAlNuzulHasNoEntryForAVerseWithoutANarration() {
        library.ensureBook(StudyBooks.WAHIDI)
        assertNull(library.study(StudyBooks.WAHIDI, VerseKey(2, 5)))
        val entry = assertNotNull(library.study(StudyBooks.WAHIDI, VerseKey(2, 7)))
        assertEquals(6..7, entry.verses)
        assertEquals("narration\nof 2:6 & 2:7", entry.text)
    }

    @Test
    fun anIrabBookSaysNothingAboutAVerseItDoesNotCover() {
        library.ensureBook(StudyBooks.MUJTABA)
        assertEquals("i'rab of 1:6", assertNotNull(library.study(StudyBooks.MUJTABA, VerseKey(1, 6))).text)
        assertNull(library.study(StudyBooks.MUJTABA, VerseKey(1, 7)))
        assertFalse(library.hasBook(StudyBooks.NAHHAS))
    }

    @Test
    fun wordByWordGivesEachWordItsPartsAndRoles() {
        assertNull(library.words(VerseKey(2, 14)))
        library.ensureBook(StudyBooks.WORDS)
        val words = assertNotNull(library.words(VerseKey(2, 14)))
        assertEquals(listOf("وَإِذَا", "لَقُوا"), words.map { it.text })

        // A conjunction before the stem: two parts, and no role of its own in the sentence.
        val first = words[0]
        assertEquals(listOf(WordPartKind.PREFIX, WordPartKind.STEM), first.parts.map { it.kind })
        assertEquals(emptyList(), first.roles)

        // A pronoun after the stem: the verb and its subject, each linked to what it depends on.
        val second = words[1]
        assertEquals("they meet", second.translation)
        assertEquals("لقي", second.parts[0].root)
        assertEquals("فَعَلَ", second.parts[0].pattern)
        assertNull(second.parts[1].root)
        assertEquals(WordRole("وا", "ضمير", "فاعل", "لَقُ"), second.roles[1])
        assertEquals("وَإِذَا", second.roles[0].head)
    }

    @Test
    fun wordByWordHasNoWordsForAVerseItDoesNotCover() {
        library.ensureBook(StudyBooks.WORDS)
        assertEquals(emptyList(), library.words(VerseKey(2, 15)))
        library.deleteBook(StudyBooks.WORDS)
        assertNull(library.words(VerseKey(2, 14)))
    }

    @Test
    fun verseWordsSurviveFieldsWithTabsAndMissingValues() {
        val words = listOf(VerseWord(1, "a\tb", null, listOf(WordPart("x", WordPartKind.STEM, "p", "d")), listOf(WordRole("x", "p", "r"))))
        val back = VerseWords.decode(VerseWords.encode(words))
        assertEquals(listOf(VerseWord(1, "a b", null, listOf(WordPart("x", WordPartKind.STEM, "p", "d")), listOf(WordRole("x", "p", "r")))), back)
    }

    @Test
    fun syncFetchesACorrectedBookAndAsksFromItsLastAnswerNextTime() {
        library.ensureBook(StudyBooks.SAADI)
        library.ensureBook(StudyBooks.TABARI)
        site.corrected += StudyBooks.SAADI.id
        site.changes = StudyChanges("2026-12-20T10:00:00+00:00", changed = setOf(StudyBooks.SAADI.id))
        val result = library.sync()

        assertFalse(result.failed)
        assertEquals("corrected tafsir of 2:255", assertNotNull(library.study(StudyBooks.SAADI, VerseKey(2, 255))).text)
        // A book the feed doesn't name isn't fetched again.
        assertTrue(StudyBooks.SAADI.key in result.refreshed && StudyBooks.TABARI.key !in result.refreshed)
        assertEquals("tafsir of 2:255", assertNotNull(library.study(StudyBooks.TABARI, VerseKey(2, 255))).text)

        site.changes = StudyChanges("2026-12-27")
        library.sync()
        assertEquals(listOf(StudyBooks.DUMP_VERSION, "2026-12-20T10:00:00+00:00"), site.changesAsked)
        // A second refresh switches back to the book's first text file, and nothing is left behind.
        site.changes = StudyChanges("2027-01-03", changed = setOf(StudyBooks.SAADI.id))
        library.sync()
        assertEquals("corrected tafsir of 1:1", assertNotNull(library.study(StudyBooks.SAADI, VerseKey(1, 1))).text)
        library.deleteBook(StudyBooks.SAADI)
        assertEquals(0, library.bookBytes(StudyBooks.SAADI))
        assertTrue(files.stored.keys.none { it.startsWith("books/3.") })
    }

    @Test
    fun syncFetchesTheQuranFoundationTextAgain() {
        library.ensureText()
        library.ensureLayout()
        site.correctedVerses[QuranIndex.verseId(VerseKey(1, 1))] = "fixed text"
        val result = library.sync()
        assertEquals("fixed text", library.verseText(VerseKey(1, 1)))
        assertTrue("layout" in result.refreshed && "text" in result.refreshed)
    }

    @Test
    fun aWithdrawnBookIsRemovedAndNoLongerOffered() {
        library.ensureBook(StudyBooks.TABARI)
        library.ensureBook(StudyBooks.SAADI)
        site.changes = StudyChanges("2026-12-20", removed = setOf(StudyBooks.TABARI.id, 99_999))
        val result = library.sync()

        assertEquals(listOf(StudyBooks.TABARI), result.withdrawn)
        assertFalse(library.hasBook(StudyBooks.TABARI))
        assertTrue(library.hasBook(StudyBooks.SAADI))
        assertEquals(setOf(StudyBooks.TABARI.id, 99_999), library.withdrawn())
        assertFailsWith<IOException> { library.ensureBook(StudyBooks.TABARI) }
    }

    @Test
    fun aFailedSyncLeavesEverythingReadableAndAsksFromTheSamePointAgain() {
        library.ensureText()
        library.ensureBook(StudyBooks.SAADI)
        site.online = false
        assertTrue(library.sync().failed)
        assertEquals("tafsir of 1:1", assertNotNull(library.study(StudyBooks.SAADI, VerseKey(1, 1))).text)
        assertNotNull(library.verseText(VerseKey(1, 1)))

        // The connection drops halfway through a corrected book: the old copy stays and the next sync tries again.
        site.online = true
        site.changes = StudyChanges("2026-12-20", changed = setOf(StudyBooks.SAADI.id))
        site.failBookAfter = 3
        assertTrue(library.sync().failed)
        assertEquals("tafsir of 1:1", assertNotNull(library.study(StudyBooks.SAADI, VerseKey(1, 1))).text)
        site.failBookAfter = null
        library.sync()
        assertEquals(listOf(StudyBooks.DUMP_VERSION, StudyBooks.DUMP_VERSION, StudyBooks.DUMP_VERSION), site.changesAsked)
    }

    @Test
    fun aBrokenPackDownloadLeavesNothingBehind() {
        site.failBookAfter = 3
        assertFailsWith<IOException> { library.ensureBook(StudyBooks.IBN_KATHIR) }
        assertFalse(library.hasBook(StudyBooks.IBN_KATHIR))
        assertEquals(0, library.bookBytes(StudyBooks.IBN_KATHIR))
        site.failBookAfter = null
        library.ensureBook(StudyBooks.IBN_KATHIR)
        assertEquals("tafsir of 1:1", assertNotNull(library.study(StudyBooks.IBN_KATHIR, VerseKey(1, 1))).text)
    }

    @Test
    fun textExplainingSeveralVersesIsKeptOnce() {
        library.ensureBook(StudyBooks.MUYASSAR)
        val once = "tafsir of 2:3-5".toByteArray().size
        val perVerse = (1..QuranIndex.VERSES).sumOf { id ->
            val v = QuranIndex.verseOf(id)
            when {
                v.surah == 2 && v.ayah in 3..5 -> 0
                v == VerseKey(1, 2) -> "first line\nsecond line \\ end".toByteArray().size
                else -> "tafsir of $v".toByteArray().size
            }
        }
        assertEquals((perVerse + once).toLong(), files.size("books/2012.txt"))
    }

    @Test
    fun studyHtmlBecomesPlainParagraphs() {
        assertEquals(
            "Title\nline one & two\n\ncell a cell b",
            StudyText.clean("<span class=\"x\">Title</span><br />\r\nline&nbsp;one &amp; two<br/><br/><br/><table><tr><td>cell a</td><td>cell b</td></tr></table>"),
        )
        assertEquals("﴿قال﴾", StudyText.clean("&#64831;قال&#xFD3E;"))
    }

    @Test
    fun theIndexOpensEachSurahJuzAndQuarterOnItsPage() {
        library.ensureLayout()
        assertEquals(1, library.surahPage(1))
        assertEquals(2, library.surahPage(2))
        assertEquals(50, library.surahPage(3))
        assertEquals(604, library.surahPage(114))
        // Juz 2 (quarter 9) opens at Al-Baqarah 142, on page 22.
        assertEquals(VerseKey(2, 142), QuranIndex.rubStart(9))
        assertEquals(22, library.rubPage(9))
        for (rub in 1..240) {
            val page = assertNotNull(library.rubPage(rub), "quarter $rub")
            assertTrue(QuranIndex.rubStart(rub) in assertNotNull(library.versesOn(page)), "quarter $rub")
        }
    }

    @Test
    fun pageNumbersAreReadInEitherDigits() {
        assertEquals(293, ArabicText.parseNumber("٢٩٣"))
        assertEquals(293, ArabicText.parseNumber("293"))
        assertNull(ArabicText.parseNumber("29a"))
        assertNull(ArabicText.parseNumber(""))
    }

    @Test
    fun anArabicPhoneKeepsEveryPageApart() {
        // Formatting numbers on an Arabic phone writes Arabic digits; the Mushaf's file names must not depend on it.
        val before = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ar-EG"))
        try {
            assertEquals((1..7).map { VerseKey(1, it) }, ready(1).page.verses)
            assertEquals(VerseKey(114, 6), ready(604).page.verses.last())
            assertTrue(files.stored.keys.all { name -> name.all { it.code < 128 } }, files.stored.keys.toString())
        } finally {
            java.util.Locale.setDefault(before)
        }
    }

    @Test
    fun firstPageIsAlFatihaWithItsTitleAbove() {
        val page = ready(1).page
        assertEquals((1..7).map { VerseKey(1, it) }, page.verses)
        assertEquals(PageLine.SurahTitle(1, 1), page.lines.first())
        // Al-Fatiha's bismillah is its first verse, so there is no separate bismillah line.
        assertTrue(page.lines.none { it is PageLine.Bismillah })
        assertEquals(8, page.lines.size)
    }

    @Test
    fun secondPageStartsAlBaqarahWithTitleAndBismillah() {
        val page = ready(2).page
        assertEquals(VerseKey(2, 1), page.verses.first())
        assertEquals(PageLine.SurahTitle(1, 2), page.lines[0])
        assertEquals(PageLine.Bismillah(2), page.lines[1])
        assertIs<PageLine.Words>(page.lines[2])
    }

    @Test
    fun aFullPageHasFifteenLinesOfWords() {
        val page = ready(3).page
        assertEquals(15, page.lines.size)
        assertTrue(page.lines.all { it is PageLine.Words })
        assertEquals(VerseKey(2, 6), page.verses.first())
        assertEquals(VerseKey(2, 16), page.verses.last())
    }

    @Test
    fun theLastPageHoldsTheLastThreeSurahs() {
        val page = ready(604).page
        assertEquals(VerseKey(112, 1), page.verses.first())
        assertEquals(VerseKey(114, 6), page.verses.last())
        assertEquals(listOf(112, 113, 114), page.lines.filterIsInstance<PageLine.SurahTitle>().map { it.surah })
        assertEquals(3, page.lines.count { it is PageLine.Bismillah })
    }

    @Test
    fun aTitleOnTheLastLineLeavesTheBismillahToTheNextPage() {
        // An-Nisa begins on page 77: its title closes page 76 and its bismillah opens page 77.
        assertEquals(PageLine.SurahTitle(15, 4), ready(76).page.lines.last())
        assertEquals(PageLine.Bismillah(1), ready(77).page.lines.first())
    }

    @Test
    fun atTawbahHasATitleButNoBismillah() {
        val page = ready(187).page
        assertEquals(PageLine.SurahTitle(1, 9), page.lines.first())
        assertTrue(page.lines.none { it is PageLine.Bismillah })
    }

    @Test
    fun verseEndOrnamentsAreMarked() {
        val words = ready(1).page.lines.filterIsInstance<PageLine.Words>().flatMap { it.words }
        assertEquals(7, words.count { it.isVerseEnd })
        assertTrue(words.last().isVerseEnd)
    }

    @Test
    fun knowsWhichPageHoldsAVerse() {
        library.ensureLayout()
        assertEquals(1, library.pageOf(VerseKey(1, 7)))
        assertEquals(2, library.pageOf(VerseKey(2, 1)))
        assertEquals(42, library.pageOf(VerseKey(2, 255)))
        assertEquals(604, library.pageOf(VerseKey(114, 6)))
        assertEquals((6..16).map { VerseKey(2, it) }, library.versesOn(3))
    }

    @Test
    fun beforeTheLayoutNothingIsKnown() {
        assertFalse(library.hasLayout)
        assertNull(library.pageOf(VerseKey(2, 255)))
    }

    @Test
    fun theLayoutComesOnceAndEachFontWhenItsPageOpens() {
        ready(3)
        ready(3)
        ready(4)
        assertEquals(1, site.layoutCalls)
        assertEquals(listOf(3, 4), site.fontCalls)
        assertContentEquals(site.fontOf(3), files.read(ready(3).fontFile))
    }

    @Test
    fun aPageSeenOnceOpensOffline() {
        ready(50)
        site.online = false
        assertTrue(library.isOnPhone(50))
        assertIs<PageResult.Ready>(library.page(50))
    }

    @Test
    fun anUnseenPageOfflineIsUnavailable() {
        ready(50)
        site.online = false
        assertFalse(library.isOnPhone(51))
        assertEquals(PageResult.Unavailable, library.page(51))
    }

    @Test
    fun withoutInternetBeforeAnyLayoutEveryPageIsUnavailable() {
        site.online = false
        assertEquals(PageResult.Unavailable, library.page(1))
        assertFalse(library.hasLayout)
    }

    @Test
    fun anInterruptedLayoutDownloadLeavesNothingHalfDone() {
        site.failAfterRecords = 500
        assertEquals(PageResult.Unavailable, library.page(1))
        assertFalse(library.hasLayout)
        site.failAfterRecords = null
        assertIs<PageResult.Ready>(library.page(1))
        assertTrue(library.hasLayout)
    }

    @Test
    fun knowsTheJuzHizbAndQuarterOfAVerse() {
        assertEquals(Place(1), QuranIndex.placeOf(VerseKey(1, 1)))
        assertEquals(Place(2), QuranIndex.placeOf(VerseKey(2, 26)))
        // Juz 2 begins at 2:142 (سيقول السفهاء).
        assertEquals(2, QuranIndex.placeOf(VerseKey(2, 142)).juz)
        assertEquals(1, QuranIndex.placeOf(VerseKey(2, 141)).juz)
        // Juz 30 begins at An-Naba.
        assertEquals(30, QuranIndex.placeOf(VerseKey(78, 1)).juz)
        val last = QuranIndex.placeOf(VerseKey(114, 6))
        assertEquals(listOf(240, 30, 60, 4), listOf(last.rub, last.juz, last.hizb, last.quarter))
    }

    @Test
    fun verseIdsFollowTheCanonicalNumbering() {
        assertEquals(1, QuranIndex.verseId(VerseKey(1, 1)))
        assertEquals(8, QuranIndex.verseId(VerseKey(2, 1)))
        assertEquals(6236, QuranIndex.verseId(VerseKey(114, 6)))
        assertEquals(VerseKey(2, 255), QuranIndex.verseOf(QuranIndex.verseId(VerseKey(2, 255))))
        assertEquals(QuranIndex.VERSES, (1..QuranIndex.SURAHS).sumOf { QuranIndex.versesIn(it) })
        assertNull(VerseKey.parse("2:287"))
        assertEquals(VerseKey(36, 1), VerseKey.parse(" 36:1 "))
    }
}

/**
 * Quran Foundation as the tests see it: the real page-to-verse map of the Madinah Mushaf, the real line layout of a few
 * pages (`quran/mushaf-v2-lines.tsv`: page, line, verse id, kind; glyphs are made up), and one word per verse on the
 * remaining pages. No network.
 */
/** Al-Baqarah 3 and 4 (verse ids 10 and 11): the Uthmani text, and the simple-script words. */
private val REAL_TEXT = mapOf(
    10 to ("ٱلَّذِينَ يُؤۡمِنُونَ بِٱلۡغَيۡبِ وَيُقِيمُونَ ٱلصَّلَوٰةَ وَمِمَّا رَزَقۡنَٰهُمۡ يُنفِقُونَ" to
        listOf("الَّذِينَ", "يُؤْمِنُونَ", "بِالْغَيْبِ", "وَيُقِيمُونَ", "الصَّلَاةَ", "وَمِمَّا", "رَزَقْنَاهُمْ", "يُنفِقُونَ")),
    11 to ("وَٱلَّذِينَ يُؤۡمِنُونَ بِمَآ أُنزِلَ إِلَيۡكَ" to listOf("وَالَّذِينَ", "يُؤْمِنُونَ", "بِمَا", "أُنزِلَ", "إِلَيْكَ")),
)

class FakeQuranSite : QuranRemote {
    var online = true

    /** Surah recordings (#128): each verse 4 seconds, the file [recordingBytes] long, and the size QF states. */
    var recordingBytes = 3_000
    var statedBytes = 3_000L
    val recordingCalls = mutableListOf<String>()

    /** The connection drops after this many bytes of a recording. */
    var dropRecordingAt: Int? = null

    override fun chapterAudio(reciter: Reciter, surah: Int): ChapterAudio {
        if (!online) throw IOException("offline")
        return ChapterAudio(
            reciter, surah, "https://audio.test/${reciter.key}/$surah.mp3", statedBytes,
            (1..QuranIndex.versesIn(surah)).map { a -> VerseTiming(a, (a - 1) * 4_000L, a * 4_000L) },
        )
    }

    override fun recording(url: String, out: java.io.OutputStream, progress: (Long) -> Unit) {
        if (!online) throw IOException("offline")
        recordingCalls += url
        for (i in 0 until recordingBytes) {
            if (i == dropRecordingAt) throw IOException("dropped")
            out.write(i and 0xFF)
            if (i % 1000 == 999) progress(i + 1L)
        }
    }
    var failAfterRecords: Int? = null
    var layoutCalls = 0
    val fontCalls = mutableListOf<Int>()

    /** The connection drops when this page's font is asked for. */
    var dropAtFont: Int? = null

    private val pages: Map<Int, Map<Int, IntRange>> = resource("quran/mushaf-v2-pages.tsv").lines().filter { it.isNotBlank() }.associate { row ->
        val (page, list) = row.split('\t')
        page.toInt() to list.split(',').associate { part ->
            val (s, r) = part.split(':')
            val (a, b) = r.split('-')
            s.toInt() to a.toInt()..b.toInt()
        }
    }

    private val realLines: Map<Int, List<MushafRecord.Word>> =
        resource("quran/mushaf-v2-lines.tsv").lines().filter { it.isNotBlank() && !it.startsWith("#") }.mapIndexed { i, row ->
            val (page, line, verseId, kind) = row.split('\t')
            MushafRecord.Word(page.toInt(), line.toInt(), i, verseId.toInt(), "g$i", kind)
        }.groupBy { it.page }

    fun fontOf(page: Int): ByteArray = "font-of-page-$page".toByteArray()

    override fun mushafLayout(sink: (MushafRecord) -> Unit) {
        layoutCalls++
        if (!online) throw IOException("offline")
        var sent = 0
        fun send(r: MushafRecord) {
            if (failAfterRecords?.let { sent >= it } == true) throw IOException("connection reset")
            sent++
            sink(r)
        }
        for ((page, verses) in pages) {
            send(MushafRecord.Page(page, verses))
            val words = realLines[page] ?: verses.toSortedMap().flatMap { (s, r) -> r.map { VerseKey(s, it) } }.mapIndexed { i, v ->
                MushafRecord.Word(page, 1 + i % 15, i, QuranIndex.verseId(v), "v$i", "end")
            }
            words.forEach(::send)
        }
    }

    var textCalls = 0

    /** Every verse as made-up words, except Al-Baqarah 3 and 4, with their real text to search. */
    var bookCalls = 0

    /** When set, a book download breaks after this many verses. */
    var failBookAfter: Int? = null

    /** Books corrected since the dumps (by id): their entries read «corrected …». */
    val corrected = mutableSetOf<Int>()

    /** A verse whose text was corrected, by verse id. */
    val correctedVerses = mutableMapOf<Int, String>()

    /** What the changes feed answers; null fails the call. */
    var changes: StudyChanges? = StudyChanges("2026-12-12")

    /** The `since` of every changes call. */
    val changesAsked = mutableListOf<String>()

    override fun studyChanges(since: String): StudyChanges {
        changesAsked += since
        if (!online) throw IOException("offline")
        return changes ?: throw IOException("feed down")
    }

    /** A made-up tafsir: one line per verse, except Al-Baqarah 3 to 5 explained together and a two-line entry at 1:2. */
    override fun studyBook(book: StudyBook, sink: (StudyRecord) -> Unit) {
        bookCalls++
        if (!online) throw IOException("offline")
        if (failBookAfter != null) {
            // Hands over a few verses, then the connection drops.
            repeat(failBookAfter!!) { sink(StudyRecord(QuranIndex.verseOf(it + 1), "partial $it")) }
            throw IOException("dropped")
        }
        if (book.kind == StudyKind.IRAB) {
            // I'rab for every verse of Al-Fatihah but its last.
            for (ayah in 1..6) sink(StudyRecord(VerseKey(1, ayah), "i'rab of 1:$ayah"))
            return
        }
        if (book.kind == StudyKind.WORDS) {
            // The first two words of 2:14, each a stem with a clitic: a conjunction before, a pronoun after.
            val words = listOf(
                VerseWord(
                    1, "وَإِذَا", "And when",
                    listOf(
                        WordPart("وَ", WordPartKind.PREFIX, "حرف عطف", "حرف عطف", lemma = "و"),
                        WordPart("إِذَا", WordPartKind.STEM, "ظرف زمان", "ظرف زمان", lemma = "إِذا"),
                    ),
                ),
                VerseWord(
                    2, "لَقُوا", "they meet",
                    listOf(
                        WordPart("لَقُ", WordPartKind.STEM, "فعل ماضٍ", "فعل ماضٍ، الجذر (لقي)", root = "لقي", pattern = "فَعَلَ"),
                        WordPart("وا", WordPartKind.SUFFIX, "ضمير متصل", "ضمير متصل، للغائبين"),
                    ),
                    listOf(WordRole("لَقُ", "فعل", "شرط", "وَإِذَا"), WordRole("وا", "ضمير", "فاعل", "لَقُ")),
                ),
            )
            sink(StudyRecord(VerseKey(2, 14), VerseWords.encode(words)))
            return
        }
        if (book.kind == StudyKind.ASBAB) {
            // A narration for a few verses only, in HTML as Quranpedia gives it.
            sink(StudyRecord(VerseKey(2, 6), "<span>narration</span><br />\r\nof 2:6 &amp; 2:7"))
            sink(StudyRecord(VerseKey(2, 7), "<span>narration</span><br />\r\nof 2:6 &amp; 2:7"))
            return
        }
        for (id in 1..QuranIndex.VERSES) {
            val verse = QuranIndex.verseOf(id)
            val text = when {
                book.id in corrected -> "corrected tafsir of $verse"
                verse.surah == 2 && verse.ayah in 3..5 -> "tafsir of 2:3-5"
                verse == VerseKey(1, 2) -> "first line\nsecond\tline \\ end"
                else -> "tafsir of $verse"
            }
            sink(StudyRecord(verse, text))
        }
    }

    override fun quranText(sink: (TextRecord) -> Unit) {
        textCalls++
        if (!online) throw IOException("offline")
        for (id in 1..QuranIndex.VERSES) {
            val real = REAL_TEXT[id]
            val uthmani = correctedVerses[id] ?: real?.first ?: "w${id}a w${id}b"
            val simple = real?.second ?: listOf("w${id}a", "w${id}b")
            sink(TextRecord.Verse(id, uthmani))
            simple.forEachIndexed { i, w -> sink(TextRecord.Word(id, i + 1, w, "word")) }
            sink(TextRecord.Word(id, simple.size + 1, "end$id", "end"))
        }
    }

    override fun pageFont(page: Int): ByteArray {
        if (!online || page == dropAtFont) throw IOException("offline")
        fontCalls += page
        return fontOf(page)
    }

    private fun resource(name: String): String =
        checkNotNull(javaClass.classLoader.getResourceAsStream(name)) { "Missing test resource $name" }.readBytes().toString(Charsets.UTF_8)
}

class InMemoryQuranFiles : QuranFiles {
    val stored = mutableMapOf<String, ByteArray>()

    override fun uri(name: String): String? = if (name in stored) "memory:$name" else null

    override fun read(name: String): ByteArray? = stored[name]

    override fun write(name: String, bytes: ByteArray) {
        stored[name] = bytes.copyOf()
    }

    override fun exists(name: String): Boolean = name in stored

    override fun size(name: String): Long = stored[name]?.size?.toLong() ?: 0

    override fun delete(name: String) {
        stored.remove(name)
    }
}
