package app.mawaqeet

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mawaqeet.core.QuranDisplay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Text mode (#123): reflowed text that keeps the reading place, sizes, and opens the verse sheet. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "ar")
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
class QuranTextModeTest {
    @get:Rule(order = 0)
    val permissions = AlertPermissionsRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<MawaqeetApplication>()

    private fun waitFor(matcher: SemanticsMatcher) =
        compose.waitUntil(10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    private fun display() = runBlocking { app.settings.quranDisplay.first() }

    private fun lastRead() = runBlocking { app.settings.lastReadPage.first() }

    private fun openReader(page: Int, textMode: Boolean = false) {
        runBlocking {
            app.settings.setLastReadPage(page)
            app.settings.setQuranTextMode(textMode)
            app.settings.setQuranTextSize(1)
        }
        app.getSharedPreferences("quran_downloads", 0).edit().putBoolean("offer_answered", true).commit()
        app.quranRemoteOverride = SyntheticMushaf()
        compose.onNode(hasText("القرآن") and hasClickAction()).performClick()
    }

    @Test
    fun `text mode opens on the page being read and pages mode comes back to where text mode was`() {
        openReader(page = 5)
        val page5 = hasContentDescription("صفحة ٥ من", substring = true)
        waitFor(page5)
        compose.onNode(page5).performClick()
        compose.onNode(hasContentDescription("وضع النص")).performClick()
        waitFor(hasText("وضع النص · صفحة ٥"))
        assertEquals(true, display().textMode)

        compose.onNode(hasScrollAction()).performScrollToIndex(8)
        waitFor(hasText("وضع النص · صفحة ٩"))
        compose.waitUntil(5_000) { lastRead() == 9 }

        compose.onNode(hasContentDescription("وضع الصفحات")).performClick()
        waitFor(hasContentDescription("صفحة ٩ من", substring = true))
        assertEquals(false, display().textMode)
    }

    @Test
    fun `the size buttons step the text size and stop at the ends`() {
        openReader(page = 1, textMode = true)
        waitFor(hasText("وضع النص · صفحة ١"))
        // Each step waits for the saved size, so a slow machine doesn't drop taps while the setting is written.
        for (step in 2..QuranDisplay.TEXT_SIZES.lastIndex) {
            compose.onNode(hasContentDescription("تكبير الخط")).performClick()
            compose.waitUntil(10_000) { display().textSize == step }
        }
        repeat(3) { compose.onNode(hasContentDescription("تكبير الخط")).performClick() }
        compose.waitForIdle()
        assertEquals(QuranDisplay.TEXT_SIZES.lastIndex, display().textSize)
        for (step in QuranDisplay.TEXT_SIZES.lastIndex - 1 downTo 0) {
            compose.onNode(hasContentDescription("تصغير الخط")).performClick()
            compose.waitUntil(10_000) { display().textSize == step }
        }
    }

    @Test
    fun `a verse in text mode opens the same verse sheet`() {
        openReader(page = 1, textMode = true)
        val verse = SemanticsMatcher("has the verse action") { node ->
            node.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.CustomActions) { null }
                ?.any { it.label == "خيارات الآية ٢ من سورة الفاتحة" } == true
        }
        waitFor(verse)
        compose.onAllNodes(verse).onFirst().performCustomAccessibilityActionWithLabel("خيارات الآية ٢ من سورة الفاتحة")
        waitFor(hasText("سورة الفاتحة · الآية ٢"))
    }
}
