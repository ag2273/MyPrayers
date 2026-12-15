package app.mawaqeet

import app.mawaqeet.core.VerseWord
import app.mawaqeet.core.VerseWords
import app.mawaqeet.core.WordPart
import app.mawaqeet.core.WordPartKind
import app.mawaqeet.core.WordRole
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mawaqeet.core.MushafRecord
import app.mawaqeet.core.QuranIndex
import app.mawaqeet.core.QuranRemote
import app.mawaqeet.core.TextRecord
import app.mawaqeet.core.StudyBook
import app.mawaqeet.core.StudyBooks
import app.mawaqeet.core.StudyKind
import app.mawaqeet.core.StudyRecord
import app.mawaqeet.core.VerseKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/** The «القرآن» tab (#116): it opens on the Last Read Page, turns pages right to left and remembers where it stopped. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class QuranTabTest {
    @get:Rule(order = 0)
    val permissions = AlertPermissionsRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<MawaqeetApplication>()

    private fun useSite(site: QuranRemote, lastRead: Int = 1) {
        // The settings store outlives a test in this process, so each test sets where reading stopped.
        runBlocking { app.settings.setLastReadPage(lastRead) }
        // The whole-Mushaf offer has its own tests (QuranDownloadsTest).
        app.getSharedPreferences("quran_downloads", 0).edit().putBoolean("offer_answered", true).commit()
        app.quranRemoteOverride = site
    }

    private fun openQuranTab() {
        compose.onNode(hasText("القرآن") and hasClickAction()).performClick()
    }

    private fun waitForPage(description: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasContentDescription(description, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun lastReadPage() = runBlocking { app.settings.lastReadPage.first() }

    @Test
    @Config(qualifiers = "ar")
    fun `the tab opens on page 1 and a swipe to the right turns to the next page and is remembered`() {
        useSite(SyntheticMushaf())
        openQuranTab()
        waitForPage("الفاتحة")

        compose.onRoot().performTouchInput { swipeRight() }
        waitForPage("البقرة")
        compose.waitUntil(5_000) { lastReadPage() == 2 }

        compose.onRoot().performTouchInput { swipeLeft() }
        waitForPage("الفاتحة")
        compose.waitUntil(5_000) { lastReadPage() == 1 }
    }

    @Test
    @Config(qualifiers = "ar")
    fun `the tab opens on the Last Read Page`() {
        useSite(SyntheticMushaf(), lastRead = 50)
        openQuranTab()
        // Page 50 of the synthetic Mushaf holds the 56th verse: Al-Baqarah 49.
        waitForPage("صفحة ٥٠")
        assertEquals(50, lastReadPage())
    }

    @Test
    @Config(qualifiers = "ar")
    fun `the page fills the screen, a tap shows the tab bar and another tap hides it`() {
        useSite(SyntheticMushaf())
        openQuranTab()
        waitForPage("الفاتحة")
        val tabBar = hasText("القرآن") and hasClickAction()
        compose.waitUntil(3_000) { compose.onAllNodes(tabBar).fetchSemanticsNodes().isEmpty() }

        val page = hasContentDescription("صفحة ١ من", substring = true)
        compose.onNode(page).performClick()
        compose.waitUntil(3_000) { compose.onAllNodes(tabBar).fetchSemanticsNodes().size == 1 }
        compose.onNode(tabBar).assertIsDisplayed()

        // The bar's place title loads after it shows; let it settle before the second tap.
        compose.waitForIdle()
        compose.waitUntil(3_000) { compose.onAllNodes(page).fetchSemanticsNodes().size == 1 }
        compose.onNode(page).performClick()
        compose.waitUntil(3_000) { compose.onAllNodes(tabBar).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    @Config(qualifiers = "ar-w393dp-h852dp")
    fun `showing the bars keeps the page where it was and names the surah and the juz in full`() {
        useSite(SyntheticMushaf(), lastRead = 50)
        openQuranTab()
        val page = hasContentDescription("صفحة ٥٠ من", substring = true)
        waitForPage("صفحة ٥٠")
        val before = compose.onNode(page).fetchSemanticsNode().boundsInRoot

        compose.onNode(page).performClick()
        val tabBar = hasText("القرآن") and hasClickAction()
        compose.waitUntil(3_000) { compose.onAllNodes(tabBar).fetchSemanticsNodes().size == 1 }
        // The tab bar floats over the page: the page (and its header) neither shrinks nor moves.
        assertEquals(before, compose.onNode(page).fetchSemanticsNode().boundsInRoot)

        // The surah and the juz each have their own line, so neither is cut off.
        val place = SemanticsMatcher("the bar's place title") { node ->
            node.config.getOrElseNullable(SemanticsProperties.Text) { null }?.map { it.text } == listOf("سورة البقرة", "الجزء الأول")
        }
        compose.waitUntil(5_000) { compose.onAllNodes(place).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(place).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "ar")
    fun `with no internet the page says so and tries again on request`() {
        val site = SyntheticMushaf(online = false)
        useSite(site)
        openQuranTab()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("هذه الصفحة غير محمّلة بعد").fetchSemanticsNodes().isNotEmpty() }

        site.online = true
        // The page beside it is offline too; retry the one on screen.
        compose.onAllNodes(hasText("إعادة المحاولة") and hasClickAction()).onFirst().performClick()
        waitForPage("الفاتحة")
    }

    @Test
    @Config(qualifiers = "en")
    fun `in English the page is still a right-to-left Mushaf page`() {
        useSite(SyntheticMushaf())
        compose.onNode(hasText("Quran") and hasClickAction()).performClick()
        waitForPage("Al-Fatihah")
        compose.onRoot().performTouchInput { swipeRight() }
        waitForPage("Al-Baqarah")
    }
}

/**
 * A stand-in for Quran Foundation: a made-up Mushaf of 604 pages that holds the first 610 verses, one per page after
 * the Fatihah (the last page lists the rest so the index is whole), with placeholder words drawn in the app's own Hafs font (no real Mushaf data in the repository).
 */
class SyntheticMushaf(@Volatile var online: Boolean = true) : QuranRemote {
    /** What Quranpedia's changes feed answers (#125). */
    @Volatile
    var changes = app.mawaqeet.core.StudyChanges("2026-12-12")

    /** Each surah as a made-up recording, every verse four seconds; the address doesn't play (no network in tests). */
    override fun chapterAudio(reciter: app.mawaqeet.core.Reciter, surah: Int): app.mawaqeet.core.ChapterAudio {
        if (!online) throw IOException("offline")
        val verses = (1..QuranIndex.versesIn(surah)).map { app.mawaqeet.core.VerseTiming(it, (it - 1) * 4_000L, it * 4_000L) }
        return app.mawaqeet.core.ChapterAudio(reciter, surah, "file:///nonexistent/${reciter.key}/$surah.mp3", 1_000, verses)
    }

    /** A made-up recording to download (#128): a few kilobytes, as the test only checks where it goes. */
    override fun recording(url: String, out: java.io.OutputStream, progress: (Long) -> Unit) {
        if (!online) throw IOException("offline")
        out.write(ByteArray(4_096) { it.toByte() })
        progress(4_096)
    }

    override fun studyChanges(since: String): app.mawaqeet.core.StudyChanges {
        if (!online) throw IOException("offline")
        return changes
    }

    private val font: ByteArray by lazy { File("src/main/res/font/kfgqpc_hafs.ttf").readBytes() }

    override fun mushafLayout(sink: (MushafRecord) -> Unit) {
        if (!online) throw IOException("offline")
        var position = 0
        fun word(page: Int, line: Int, verseId: Int, kind: String = "word") =
            sink(MushafRecord.Word(page, line, ++position, verseId, if (kind == "end") "١" else "كلمة", kind))
        // Page 1: the title on line 1, then the seven verses of the Fatihah on lines 2 to 8.
        sink(MushafRecord.Page(1, mapOf(1 to 1..7)))
        for (v in 1..7) { word(1, v + 1, v); word(1, v + 1, v, "end") }
        for (page in 2..QuranIndex.PAGES) {
            position = 0
            val id = page + 6
            val verse = QuranIndex.verseOf(id)
            // The last page also lists every later verse, so each surah and quarter has a page in the index.
            val verses = if (page < QuranIndex.PAGES) mapOf(verse.surah to verse.ayah..verse.ayah) else
                (id..QuranIndex.VERSES).map { QuranIndex.verseOf(it) }.groupBy { it.surah }
                    .mapValues { (_, keys) -> keys.first().ayah..keys.last().ayah }
            sink(MushafRecord.Page(page, verses))
            val first = when {
                verse.ayah != 1 -> 1
                QuranIndex.hasBismillahLine(verse.surah) -> 3
                else -> 2
            }
            val last = if (page == 2) 8 else 15
            for (line in first..last) word(page, line, id)
            word(page, last, id, "end")
            // Each later surah opens with a word on the last page, so the page has no gaps that need a title.
            if (page == QuranIndex.PAGES) {
                for (surah in verse.surah + 1..QuranIndex.SURAHS) word(page, 1 + surah % 15, QuranIndex.verseId(VerseKey(surah, 1)))
            }
        }
    }

    override fun pageFont(page: Int): ByteArray {
        if (!online) throw IOException("offline")
        return font
    }

    /** The Study Books fetched so far, by key. */
    val booksFetched = mutableListOf<String>()

    /**
     * Made-up Study Books. Al-Muyassar: «تفسير الآية n», with Al-Fatihah 6 and 7 explained together; other tafsir and
     * rulings books put their name first; asbab al-nuzul has a narration for Al-Fatihah 1 only; the translation is English.
     */
    override fun studyBook(book: StudyBook, sink: (StudyRecord) -> Unit) {
        if (!online) throw IOException("offline")
        booksFetched += book.key
        if (book.kind == StudyKind.WORDS) {
            // Every verse of Al-Fatihah as the same two words: a preposition with its noun, then a word in iḍāfa.
            val words = listOf(
                VerseWord(
                    1, "بِسۡمِ", "In (the) name",
                    listOf(
                        WordPart("بِ", WordPartKind.PREFIX, "حرف جر", "حرف جر"),
                        WordPart("سْمِ", WordPartKind.STEM, "اسم", "اسم مجرور، الجذر (سمو)", root = "سمو"),
                    ),
                    listOf(WordRole("سْمِ", "اسم", "مجرور", "بِ")),
                ),
                VerseWord(
                    2, "ٱللَّهِ", "(of) Allah",
                    listOf(WordPart("ٱللَّهِ", WordPartKind.STEM, "لفظ الجلالة", "لفظ الجلالة مجرور")),
                    listOf(WordRole("ٱللَّهِ", "لفظ الجلالة", "مضاف إليه", "بِسْمِ")),
                ),
            )
            for (ayah in 1..7) sink(StudyRecord(VerseKey(1, ayah), VerseWords.encode(words)))
            return
        }
        for (id in 1..QuranIndex.VERSES) {
            val verse = QuranIndex.verseOf(id)
            val text = when (book.kind) {
                StudyKind.ASBAB -> if (verse == VerseKey(1, 1)) "سبب نزول الآية الأولى" else null
                // I'rab books cover Al-Fatihah but its last verse.
                StudyKind.IRAB -> if (verse.surah == 1 && verse.ayah < 7) "${book.nameAr}: إعراب الآية ${verse.ayah}" else null
                StudyKind.TRANSLATION -> "Meaning of verse ${verse.ayah}"
                else -> {
                    val base = if (verse.surah == 1 && verse.ayah >= 6) "تفسير الآيتين" else "تفسير الآية ${verse.ayah}"
                    if (book == StudyBooks.MUYASSAR) base else "${book.nameAr}: $base"
                }
            }
            if (text != null) sink(StudyRecord(verse, text))
        }
    }

    /** Placeholder text for every verse, except two short typed verses that searches can find. */
    override fun quranText(sink: (TextRecord) -> Unit) {
        if (!online) throw IOException("offline")
        for (id in 1..QuranIndex.VERSES) {
            val text = TEXT[id] ?: "كلمة"
            sink(TextRecord.Verse(id, text))
            text.split(' ').forEachIndexed { i, w -> sink(TextRecord.Word(id, i + 1, w, "word")) }
            sink(TextRecord.Word(id, text.split(' ').size + 1, "١", "end"))
        }
    }

    private companion object {
        val TEXT = mapOf(1 to "بسم الله الرحمن الرحيم", 3 to "الرحمن الرحيم")
    }
}
