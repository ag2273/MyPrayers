package app.mawaqeet

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import app.mawaqeet.core.DigitStyle
import app.mawaqeet.core.PageResult
import app.mawaqeet.core.QuranIndex
import app.mawaqeet.core.StudyBooks
import app.mawaqeet.core.StudyChanges
import app.mawaqeet.quran.QuranDownloads
import app.mawaqeet.ui.ProvideDisplayFormatter
import app.mawaqeet.ui.quran.QuranDownloadsPage
import app.mawaqeet.ui.theme.MawaqeetTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import app.mawaqeet.core.Reciters
import java.io.File
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The whole-Mushaf download (#117): the first-visit offer, the Wi-Fi rule, and Settings → «تنزيلات القرآن». */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class QuranDownloadsTest {
    @get:Rule(order = 0)
    val permissions = AlertPermissionsRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<MawaqeetApplication>()
    private val site = SyntheticMushaf()

    private fun openQuranTab() {
        // Robolectric doesn't run App Startup, which sets WorkManager up on a phone.
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        app.getSharedPreferences("quran_downloads", 0).edit().clear().commit()
        runBlocking { app.settings.setLastReadPage(1) }
        app.quranRemoteOverride = site
        compose.onNode(hasText("القرآن") and hasClickAction()).performClick()
    }

    private fun waitForText(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun queuedDownload(): WorkInfo? =
        WorkManager.getInstance(app).getWorkInfosForUniqueWork(QuranDownloads.WORK).get().singleOrNull()

    /** The network the queued download waits for (read from WorkManager's own record of the work). */
    @Suppress("RestrictedApi")
    private fun requiredNetwork(): NetworkType {
        val id = queuedDownload()!!.id.toString()
        val spec = androidx.work.impl.WorkManagerImpl.getInstance(app).workDatabase.workSpecDao().getWorkSpec(id)!!
        return spec.constraints.requiredNetworkType
    }

    @Test
    @Config(qualifiers = "ar")
    fun `the first visit offers the whole Mushaf with its size, and Later answers it for good`() {
        openQuranTab()
        waitForText("اقرأ المصحف دون إنترنت")
        compose.onNodeWithText("٢١٤٫٣ ميجابايت").assertExists()

        compose.onNodeWithText("لاحقًا، أثناء القراءة صفحة بصفحة").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("اقرأ المصحف دون إنترنت")).fetchSemanticsNodes().isEmpty() }
        assertTrue(app.quranDownloads.prefs.value.offerAnswered)
        assertEquals(null, queuedDownload())
    }

    @Test
    @Config(qualifiers = "ar")
    fun `downloading from the offer waits for Wi-Fi`() {
        openQuranTab()
        waitForText("اقرأ المصحف دون إنترنت")
        compose.onNodeWithText("تنزيل المصحف كاملًا").performClick()

        compose.waitUntil(5_000) { queuedDownload() != null }
        assertEquals(NetworkType.UNMETERED, requiredNetwork())
        assertTrue(app.quranDownloads.prefs.value.offerAnswered)
    }

    @Test
    @Config(qualifiers = "ar")
    fun `with Wi-Fi only off the download may use mobile data`() {
        openQuranTab()
        waitForText("اقرأ المصحف دون إنترنت")
        compose.onNodeWithText("التنزيل عبر Wi‑Fi فقط").performClick()
        compose.waitUntil(5_000) { !app.quranDownloads.prefs.value.wifiOnly }
        compose.onNodeWithText("تنزيل المصحف كاملًا").performClick()

        compose.waitUntil(5_000) { queuedDownload() != null }
        assertEquals(NetworkType.CONNECTED, requiredNetwork())
    }
}

/** Settings → «تنزيلات القرآن», on its own. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class QuranDownloadsPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<MawaqeetApplication>()
    private val site = SyntheticMushaf()

    private fun showPage() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        app.quranRemoteOverride = site
        compose.setContent {
            MawaqeetTheme {
                ProvideDisplayFormatter(DigitStyle.WESTERN) {
                    Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) { QuranDownloadsPage(app.quranDownloads) }
                }
            }
        }
    }

    private fun waitForText(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    @Config(qualifiers = "ar")
    fun `after the download every page opens offline, and delete brings back page by page`() {
        showPage()
        waitForText("604 صفحات")
        assertTrue(runBlocking { app.quranDownloads.runDownload() })
        waitForText("محمّل")

        site.online = false
        for (page in 1..QuranIndex.PAGES) assertTrue("page $page", app.quran.page(page) is PageResult.Ready)

        compose.onNodeWithContentDescription("حذف مصحف المدينة · حفص").performClick()
        compose.onNodeWithText("حذف").performClick()
        compose.waitUntil(10_000) { app.quranDownloads.state.value.onPhone?.bytes == 0L }
        assertFalse(app.quran.isOnPhone(1))
        assertTrue(app.quran.page(1) is PageResult.Unavailable)
        site.online = true
        assertTrue(app.quran.page(1) is PageResult.Ready)
    }

    @Test
    @Config(qualifiers = "ar")
    fun `the download button queues the download and Stop cancels it, keeping the pages`() {
        app.quranRemoteOverride = site
        app.quran.page(1)
        showPage()
        waitForText("1 من 604 صفحة")
        compose.onNodeWithContentDescription("تنزيل مصحف المدينة · حفص").assertDoesNotExist()
        compose.onNodeWithText("متابعة").performClick()
        compose.waitUntil(5_000) { app.quranDownloads.state.value.active }
        waitForText("ينتظر شبكة Wi‑Fi")
        compose.onNodeWithText("إيقاف").performClick()
        compose.waitUntil(5_000) { !app.quranDownloads.state.value.active }
        assertEquals(1, app.quran.onPhone().pagesReady)
    }

    @Test
    @Config(qualifiers = "ar")
    fun `an optional book downloads on its own, shows its size, and deletes`() {
        showPage()
        waitForText("تفسير السعدي")
        compose.onNodeWithText("أسباب النزول والأحكام").assertExists()
        compose.onNodeWithContentDescription("تنزيل تفسير السعدي").performClick()
        compose.waitUntil(5_000) {
            WorkManager.getInstance(app).getWorkInfosForUniqueWork(QuranDownloads.packWork(StudyBooks.SAADI)).get().isNotEmpty()
        }
        waitForText("ينتظر شبكة Wi‑Fi")

        app.quranDownloads.runPack(StudyBooks.SAADI)
        compose.onNodeWithContentDescription("حذف تفسير السعدي").performClick()
        compose.onNodeWithText("حذف").performClick()
        compose.waitUntil(10_000) { app.quranDownloads.packs.value[StudyBooks.SAADI.key]?.onPhone == false }
        assertFalse(app.quran.hasBook(StudyBooks.SAADI))
    }

    @Test
    @Config(qualifiers = "ar")
    fun `a surah recording downloads on Wi-Fi to private storage, plays offline, lists by reciter and deletes`() {
        showPage()
        waitForText("لا توجد سور محمّلة")
        app.quranDownloads.startRecording(Reciters.HUSARY, 36)
        val queued = WorkManager.getInstance(app).getWorkInfosForUniqueWork(QuranDownloads.recordingWork(Reciters.HUSARY, 36)).get().single()
        @Suppress("RestrictedApi")
        val spec = androidx.work.impl.WorkManagerImpl.getInstance(app).workDatabase.workSpecDao().getWorkSpec(queued.id.toString())!!
        assertEquals(NetworkType.UNMETERED, spec.constraints.requiredNetworkType)

        app.quranDownloads.runRecording(Reciters.HUSARY, 36)
        app.quranDownloads.runRecording(Reciters.HUSARY, 1)
        app.quranDownloads.runRecording(Reciters.AFASY, 112)
        waitForText("محمود خليل الحصري")
        waitForText("سورتان")

        // Offline, the surah plays from the app's own storage, which other apps and backups can't reach.
        site.online = false
        val audio = app.quran.chapterAudio(Reciters.HUSARY, 36)
        val file = File(java.net.URI(audio.url))
        assertTrue(file.path, file.canonicalPath.startsWith(app.noBackupFilesDir.canonicalPath))
        assertEquals(QuranIndex.versesIn(36), audio.verses.size)

        compose.onNodeWithContentDescription("حذف سورة يس بصوت محمود خليل الحصري").performScrollTo().performClick()
        compose.waitUntil(5_000) { app.quranDownloads.recordings.value.size == 2 }
        assertFalse(file.exists())
        compose.onNodeWithContentDescription("حذف كل سور مشاري راشد العفاسي").performScrollTo().performClick()
        compose.onNodeWithText("حذف").performClick()
        compose.waitUntil(5_000) { app.quranDownloads.recordings.value.map { it.reciter to it.surah } == listOf(Reciters.HUSARY to 1) }
        assertFalse(app.quran.hasRecording(Reciters.AFASY, 112))
    }

    @Test
    @Config(qualifiers = "ar")
    fun `a book on the phone schedules the weekly sync on Wi-Fi, and a withdrawn book leaves the downloads page`() {
        showPage()
        waitForText("تفسير الطبري")
        app.quranDownloads.runPack(StudyBooks.TABARI)
        val sync = WorkManager.getInstance(app).getWorkInfosForUniqueWork(QuranDownloads.SYNC_WORK).get().single()
        @Suppress("RestrictedApi")
        val spec = androidx.work.impl.WorkManagerImpl.getInstance(app).workDatabase.workSpecDao().getWorkSpec(sync.id.toString())!!
        assertEquals(NetworkType.UNMETERED, spec.constraints.requiredNetworkType)
        assertEquals(java.util.concurrent.TimeUnit.DAYS.toMillis(7), spec.intervalDuration)

        site.changes = StudyChanges("2026-12-20", removed = setOf(StudyBooks.TABARI.id))
        val result = app.quranDownloads.runSync()
        assertEquals(listOf(StudyBooks.TABARI), result.withdrawn)
        assertFalse(app.quran.hasBook(StudyBooks.TABARI))
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("تفسير الطبري")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("تفسير السعدي").assertExists()
    }
}
