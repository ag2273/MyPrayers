package app.mawaqeet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.testing.WorkManagerTestInitHelper
import app.mawaqeet.core.DigitStyle
import app.mawaqeet.core.PageMode
import app.mawaqeet.core.PaperColour
import app.mawaqeet.core.QuranDisplay
import app.mawaqeet.core.QuranNight
import app.mawaqeet.core.Reciters
import app.mawaqeet.core.SettingValue
import app.mawaqeet.ui.ProvideDisplayFormatter
import app.mawaqeet.ui.quran.QuranSettingsPage
import app.mawaqeet.ui.theme.MawaqeetTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** How Mushaf Pages show (#118): one or two at a time by the screen's shape and the reader's choice. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class QuranPagesTest {
    @get:Rule(order = 0)
    val permissions = AlertPermissionsRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<MawaqeetApplication>()

    private fun open(mode: PageMode, lastRead: Int = 1) {
        runBlocking {
            app.settings.setLastReadPage(lastRead)
            app.settings.setQuranPageMode(mode)
        }
        app.getSharedPreferences("quran_downloads", 0).edit().putBoolean("offer_answered", true).commit()
        app.quranRemoteOverride = SyntheticMushaf()
        compose.onNode(hasText("القرآن") and hasClickAction()).performClick()
    }

    private fun pageShown(number: String) =
        compose.onAllNodes(hasContentDescription("صفحة $number من المصحف", substring = true)).fetchSemanticsNodes()

    private fun waitForPage(number: String) = compose.waitUntil(10_000) { pageShown(number).isNotEmpty() }

    @Test
    @Config(qualifiers = "ar-w852dp-h393dp-land")
    fun `sideways, Automatic shows two facing pages with the odd page on the right`() {
        open(PageMode.AUTO, lastRead = 4)
        waitForPage("٣")
        waitForPage("٤")
        val right = pageShown("٣").single().boundsInRoot
        val left = pageShown("٤").single().boundsInRoot
        assertTrue("page 3 is right of page 4", right.left > left.left)
    }

    /** Whether page [number] is on the screen (pages beside it are laid out off screen, ready for a swipe). */
    private fun onScreen(number: String): Boolean {
        val screen = compose.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().first().boundsInRoot
        return pageShown(number).any { it.boundsInRoot.left < screen.right - 1 && it.boundsInRoot.right > screen.left + 1 }
    }

    @Test
    @Config(qualifiers = "ar-w852dp-h393dp-land")
    fun `sideways, Always one page shows one page`() {
        open(PageMode.ONE, lastRead = 4)
        waitForPage("٤")
        compose.waitForIdle()
        assertTrue(onScreen("٤"))
        assertTrue(!onScreen("٣"))
    }

    @Test
    @Config(qualifiers = "ar-w393dp-h852dp")
    fun `upright, Always two pages still shows one page`() {
        open(PageMode.TWO, lastRead = 3)
        waitForPage("٣")
        compose.waitForIdle()
        assertTrue(onScreen("٣"))
        assertTrue(!onScreen("٤"))
    }
}

/** Settings → القرآن (#118): each choice is kept and travels in the Backup File. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class QuranSettingsPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<MawaqeetApplication>()

    @Test
    @Config(qualifiers = "ar")
    fun `the choices are kept and go into the Backup File`() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        runBlocking {
            app.settings.setQuranPageMode(PageMode.AUTO)
            app.settings.setQuranPaper(PaperColour.BEIGE)
            app.settings.setQuranNight(QuranNight.FOLLOW_APP)
            app.settings.setQuranReciter(Reciters.AFASY)
        }
        compose.setContent {
            MawaqeetTheme { ProvideDisplayFormatter(DigitStyle.AUTOMATIC) { Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) { QuranSettingsPage(onOpenDownloads = {}) } } }
        }
        compose.onNodeWithText("صفحة واحدة دائمًا").performScrollTo().performClick()
        compose.onNodeWithText("ليلي دائمًا").performScrollTo().performClick()
        compose.onNodeWithText("أبيض").performScrollTo().performClick()
        compose.onNodeWithText("عبد الرحمن السديس").performScrollTo().performClick()

        compose.waitUntil(5_000) {
            runBlocking { app.settings.quranDisplay.first() } == QuranDisplay(PageMode.ONE, PaperColour.WHITE, QuranNight.ALWAYS_NIGHT, reciter = Reciters.SUDAIS)
        }
        val backup = runBlocking { app.settings.backupSettings() }
        assertEquals(SettingValue.Text("ONE"), backup["quran_page_mode"])
        assertEquals(SettingValue.Text("WHITE"), backup["quran_paper"])
        assertEquals(SettingValue.Text("ALWAYS_NIGHT"), backup["quran_night"])
        assertEquals(SettingValue.Text("sudais"), backup["quran_reciter"])
    }
}
