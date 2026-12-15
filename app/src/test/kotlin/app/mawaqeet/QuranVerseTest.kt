package app.mawaqeet

import android.content.ClipboardManager
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import app.mawaqeet.core.Reciters
import app.mawaqeet.core.RepeatRange
import app.mawaqeet.core.StudyBooks
import app.mawaqeet.core.VerseKey
import app.mawaqeet.quran.QuranDownloads
import org.junit.Assert.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The verse sheet (#120, #121): a long press on a verse, its tafsir, asbab al-nuzul and rulings, copy and share. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "ar-w393dp-h852dp")
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
class QuranVerseTest {
    @get:Rule(order = 0)
    val permissions = AlertPermissionsRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<MawaqeetApplication>()

    private val page1 = hasContentDescription("صفحة ١ من", substring = true)

    private fun openVerse(ayah: Int) {
        runBlocking {
            app.settings.setLastReadPage(1)
            app.settings.setQuranDefaultTafsir(StudyBooks.MUYASSAR.id)
            app.settings.setQuranIrabWords(false)
        }
        app.getSharedPreferences("quran_downloads", 0).edit().putBoolean("offer_answered", true).commit()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        app.quranRemoteOverride = SyntheticMushaf()
        compose.onNode(hasText("القرآن") and hasClickAction()).performClick()
        waitFor(page1)
        compose.onNode(page1).performCustomAccessibilityActionWithLabel("خيارات الآية ${"٠١٢٣٤٥٦٧٨٩"[ayah]} من سورة الفاتحة")
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        compose.waitUntil(10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun `a verse opens its sheet, and tafsir shows al-Muyassar with its author`() {
        openVerse(1)
        waitFor(hasText("سورة الفاتحة · الآية ١"))
        waitFor(hasText("بسم الله الرحمن الرحيم"))
        compose.onNode(hasText("التفسير") and hasClickAction()).performClick()
        waitFor(hasText("تفسير الآية 1"))
        compose.onNode(hasText("التفسير الميسر")).assertExists()
        compose.onNode(hasText("نخبة من العلماء، مجمع الملك فهد")).assertExists()

        compose.onNode(hasText("الآية التالية") and hasClickAction()).performClick()
        waitFor(hasText("تفسير الآية 2"))
        compose.onNode(hasText("سورة الفاتحة · الآية ٢")).assertExists()
    }

    @Test
    fun `verses explained together say which verses the tafsir covers`() {
        openVerse(7)
        compose.onNode(hasText("التفسير") and hasClickAction()).performClick()
        waitFor(hasText("تفسير الآيتين"))
        compose.onNode(hasText("تفسير الآيات من ٦ إلى ٧")).assertExists()
    }

    @Test
    fun `copy gives the verse with its surah and number`() {
        openVerse(1)
        waitFor(hasText("بسم الله الرحمن الرحيم"))
        compose.onNode(hasText("نسخ ومشاركة") and hasClickAction()).performClick()
        waitFor(hasText("نسخ") and hasClickAction())
        compose.onNode(hasText("نسخ") and hasClickAction()).performClick()
        val clip = app.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertEquals("﴿بسم الله الرحمن الرحيم﴾ [الفاتحة: ١]", clip)
    }

    private fun downloaded(vararg books: app.mawaqeet.core.StudyBook) {
        // The packs as the download worker leaves them.
        books.forEach { app.quranDownloads.runPack(it) }
    }

    @Test
    fun `asbab al-nuzul offers its download, then shows the narration or says there is none`() {
        openVerse(1)
        compose.onNode(hasText("أسباب النزول") and hasClickAction()).performClick()
        waitFor(hasText("كتاب أسباب النزول غير محمّل بعد", substring = true))
        compose.onNodeWithContentDescription("تنزيل أسباب النزول").performClick()
        compose.waitUntil(5_000) {
            WorkManager.getInstance(app).getWorkInfosForUniqueWork(QuranDownloads.packWork(StudyBooks.WAHIDI)).get().isNotEmpty()
        }

        downloaded(StudyBooks.WAHIDI)
        waitFor(hasText("سبب نزول الآية الأولى"))
        compose.onNode(hasText("الآية التالية") and hasClickAction()).performClick()
        waitFor(hasText("لا توجد رواية في سبب نزول هذه الآية."))
    }

    @Test
    fun `rulings show each downloaded book with the others still to download`() {
        openVerse(2)
        downloaded(StudyBooks.QURTUBI)
        compose.onNode(hasText("الأحكام") and hasClickAction()).performClick()
        waitFor(hasText("الجامع لأحكام القرآن: تفسير الآية 2"))
        compose.onNode(hasText("كتب أخرى") and hasClickAction()).performClick()
        waitFor(hasText("أحكام القرآن"))
        compose.onNodeWithContentDescription("تنزيل أحكام القرآن").assertExists()
    }

    @Test
    fun `a downloaded tafsir and the English meanings join al-Muyassar`() {
        openVerse(3)
        downloaded(StudyBooks.SAADI, StudyBooks.SAHEEH)
        compose.onNode(hasText("التفسير") and hasClickAction()).performClick()
        waitFor(hasText("تفسير الآية 3"))
        compose.onNode(hasText("تفسير السعدي") and hasClickAction()).performClick()
        waitFor(hasText("تفسير السعدي: تفسير الآية 3"))
        compose.onNode(hasText("صحيح إنترناشونال (إنجليزي)") and hasClickAction()).performClick()
        waitFor(hasText("Meaning of verse 3"))
        assertTrue(app.quran.hasBook(StudyBooks.SAHEEH))
    }

    @Test
    fun `i'rab opens on al-Mujtaba beside the other downloaded books, and says when a verse has none`() {
        openVerse(6)
        downloaded(StudyBooks.NAHHAS, StudyBooks.MUJTABA)
        compose.onNode(hasText("الإعراب") and hasClickAction()).performClick()
        waitFor(hasText("المجتبى من مشكل إعراب القرآن: إعراب الآية 6"))
        compose.onNode(hasText("إعراب القرآن") and hasClickAction()).performClick()
        waitFor(hasText("إعراب القرآن: إعراب الآية 6"))
        compose.onNode(hasText("المجتبى من مشكل إعراب القرآن") and hasClickAction()).performClick()
        compose.onNode(hasText("الآية التالية") and hasClickAction()).performClick()
        waitFor(hasText("لا يوجد إعراب لهذه الآية في هذا الكتاب."))
        compose.onNode(hasText("كتب أخرى") and hasClickAction()).performClick()
        compose.onNodeWithContentDescription("تنزيل التبيان في إعراب القرآن").assertExists()
    }

    @Test
    fun `with no i'rab book the section offers the downloads in place`() {
        openVerse(1)
        compose.onNode(hasText("الإعراب") and hasClickAction()).performClick()
        waitFor(hasText("كتب الإعراب غير محمّلة بعد", substring = true))
        compose.onNodeWithContentDescription("تنزيل المجتبى من مشكل إعراب القرآن").assertExists()
    }

    @Test
    fun `word by word offers its pack, then shows each word's role and morphology, and is remembered`() {
        openVerse(1)
        compose.onNode(hasText("الإعراب") and hasClickAction()).performClick()
        compose.onNode(hasText("كلمة بكلمة") and hasClickAction()).performClick()
        waitFor(hasText("يعرض الإعراب كلمة بكلمة", substring = true))
        compose.onNodeWithContentDescription("تنزيل الإعراب كلمة بكلمة").assertExists()
        compose.waitUntil(5_000) { runBlocking { app.settings.quranDisplay.first().irabWords } }

        downloaded(StudyBooks.WORDS)
        // The first word is chosen at first: its noun is genitive after the preposition.
        waitFor(hasText("موقعها من الإعراب"))
        compose.onNode(hasText("مجرور")).assertExists()
        compose.onNode(hasText("متعلّقة بـ «بِ»")).assertExists()
        compose.onNode(hasText("اسم مجرور، الجذر (سمو)")).assertExists()
        compose.onNode(hasText("الصرف من المدونة القرآنية العربية", substring = true)).assertExists()

        compose.onNodeWithContentDescription("الكلمة ٢", substring = true).performClick()
        waitFor(hasText("مضاف إليه"))
        compose.onNode(hasText("لفظ الجلالة مجرور")).assertExists()
    }

    @Test
    fun `listen from here starts recitation at the verse and shows the player bar`() {
        openVerse(3)
        app.recitationInBackground = false
        compose.onNode(hasText("استمع من هنا") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { app.recitation.state.value.active }
        assertEquals(VerseKey(1, 3), app.recitation.state.value.verse)
        // The sheet closes and the bar names the verse (or, with no network here, says the recitation couldn't load).
        waitFor(hasContentDescription("إيقاف التلاوة"))
        compose.onNodeWithContentDescription("الآية التالية").performClick()
        compose.waitUntil(5_000) { app.recitation.state.value.verse == VerseKey(1, 4) }
        compose.onNodeWithContentDescription("إيقاف التلاوة").performClick()
        compose.waitUntil(5_000) { !app.recitation.state.value.active }
    }

    @Test
    fun `listening starts with the default reciter and the player switches reciter at the same verse`() {
        runBlocking { app.settings.setQuranReciter(Reciters.HUSARY) }
        openVerse(2)
        app.recitationInBackground = false
        compose.onNode(hasText("استمع من هنا") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { app.recitation.state.value.active }
        assertEquals(Reciters.HUSARY, app.recitation.state.value.reciter)

        compose.onNode(
            SemanticsMatcher("opens the reciter menu") {
                androidx.compose.ui.semantics.SemanticsActions.OnClick in it.config && it.config[androidx.compose.ui.semantics.SemanticsActions.OnClick].label == "تغيير القارئ"
            },
        ).performClick()
        compose.onNode(hasText("عبد الرحمن السديس") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { app.recitation.state.value.reciter == Reciters.SUDAIS }
        assertEquals(VerseKey(1, 2), app.recitation.state.value.verse)
        assertTrue(app.recitation.state.value.active)
        // Switching in the player leaves the default for the next time alone.
        assertEquals(Reciters.HUSARY, runBlocking { app.settings.quranDisplay.first() }.reciter)
        app.recitation.stop()
        runBlocking { app.settings.setQuranReciter(Reciters.AFASY) }
    }

    @Test
    fun `the player repeats the verse being recited as set, then the repeat can be ended`() {
        openVerse(3)
        app.recitationInBackground = false
        compose.onNode(hasText("استمع من هنا") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { app.recitation.state.value.active }
        waitFor(hasContentDescription("تكرار"))
        compose.onNodeWithContentDescription("تكرار").performClick()
        waitFor(hasText("ابدأ التكرار"))
        // From and to start at the verse being recited; the passage ends one verse later, each verse 5 times, no pause.
        compose.onNodeWithContentDescription("إلى الآية: الآية التالية").performClick()
        compose.onNode(hasText("٥") and hasClickAction()).performClick()
        compose.onNode(hasText("بدون") and hasClickAction()).performClick()
        compose.onNode(hasText("ابدأ التكرار") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { app.recitation.state.value.repeat != null }
        assertEquals(RepeatRange(1, 3, 4, times = 1, verseTimes = 5, pauseMs = 0), app.recitation.state.value.repeat)
        assertEquals(VerseKey(1, 3), app.recitation.state.value.verse)

        compose.onNodeWithContentDescription("تكرار").performClick()
        compose.onNode(hasText("إلغاء التكرار") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { app.recitation.state.value.repeat == null }
        assertTrue(app.recitation.state.value.active)
        app.recitation.stop()
    }

    @Test
    fun `the reciter sheet downloads the surah being recited, which then shows as on the phone`() {
        openVerse(2)
        app.recitationInBackground = false
        compose.onNode(hasText("استمع من هنا") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { app.recitation.state.value.active }
        compose.onNode(
            SemanticsMatcher("opens the reciter sheet") {
                androidx.compose.ui.semantics.SemanticsActions.OnClick in it.config && it.config[androidx.compose.ui.semantics.SemanticsActions.OnClick].label == "تغيير القارئ"
            },
        ).performClick()
        waitFor(hasContentDescription("تحميل سورة الفاتحة بصوت عبد الرحمن السديس"))
        compose.onNodeWithContentDescription("تحميل سورة الفاتحة بصوت عبد الرحمن السديس").performClick()
        compose.waitUntil(5_000) {
            WorkManager.getInstance(app).getWorkInfosForUniqueWork(QuranDownloads.recordingWork(Reciters.SUDAIS, 1)).get().isNotEmpty()
        }
        app.quranDownloads.runRecording(Reciters.SUDAIS, 1)
        waitFor(hasText("السورة محمّلة"))
        assertTrue(app.quran.hasRecording(Reciters.SUDAIS, 1))
        app.recitation.stop()
    }
}
