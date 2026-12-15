package app.mawaqeet

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The Quran index, «اذهب إلى صفحة» and search (#119), reached from the bar a tap on the page shows. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "ar")
class QuranIndexTest {
    @get:Rule(order = 0)
    val permissions = AlertPermissionsRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<MawaqeetApplication>()

    private fun openReader(site: SyntheticMushaf = SyntheticMushaf()) {
        runBlocking { app.settings.setLastReadPage(1) }
        app.getSharedPreferences("quran_downloads", 0).edit().putBoolean("offer_answered", true).commit()
        app.quranRemoteOverride = site
        compose.onNode(hasText("القرآن") and hasClickAction()).performClick()
        waitFor(hasContentDescription("صفحة ١ من", substring = true))
        compose.onNode(hasContentDescription("صفحة ١ من", substring = true)).performClick()
    }

    private fun waitFor(matcher: androidx.compose.ui.test.SemanticsMatcher) =
        compose.waitUntil(10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    private fun lastReadPage() = runBlocking { app.settings.lastReadPage.first() }

    @Test
    fun `a surah in the index opens on its page`() {
        openReader()
        compose.onNode(hasContentDescription("الفهرس")).performClick()
        waitFor(hasText("سورة البقرة"))
        compose.onNode(hasText("مدنية · آياتها ٢٨٦") and hasClickAction()).performClick()
        waitFor(hasContentDescription("صفحة ٢ من", substring = true))
        compose.waitUntil(5_000) { lastReadPage() == 2 }
    }

    @Test
    fun `a hizb quarter opens on its page`() {
        openReader()
        compose.onNode(hasContentDescription("الفهرس")).performClick()
        waitFor(hasText("الأجزاء والأحزاب"))
        compose.onNode(hasText("الأجزاء والأحزاب")).performClick()
        // In the synthetic Mushaf every verse after the Fatihah has its own page: quarter 2 opens at Al-Baqarah 26.
        val second = hasContentDescription("الربع ٢ من الحزب ١", substring = true)
        waitFor(second)
        compose.onNode(second).performClick()
        waitFor(hasContentDescription("صفحة ٢٧ من", substring = true))
    }

    @Test
    fun `go to page takes either digits and names the place first`() {
        openReader()
        compose.onNode(hasContentDescription("الفهرس")).performClick()
        waitFor(hasText("اذهب إلى صفحة") and hasClickAction())
        compose.onNode(hasText("اذهب إلى صفحة") and hasClickAction()).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("50")
        compose.onNode(hasText("سورة البقرة · الجزء الأول")).assertExists()
        compose.onNode(hasText("افتح") and hasClickAction()).performClick()
        waitFor(hasContentDescription("صفحة ٥٠ من", substring = true))
        compose.waitUntil(5_000) { lastReadPage() == 50 }
    }

    @Test
    fun `search finds words typed without tashkeel and opens the verse`() {
        openReader()
        compose.onNode(hasContentDescription("البحث")).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("الرَّحمن")
        waitFor(hasText("عدد النتائج: ٢"))
        compose.onNode(hasText("الفاتحة · الآية ٣")).performClick()
        waitFor(hasContentDescription("صفحة ١ من", substring = true))
        assertEquals(1, lastReadPage())
    }

    @Test
    fun `a search with no match says so`() {
        openReader()
        compose.onNode(hasContentDescription("البحث")).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("الرحمن كلمة")
        waitFor(hasText("لا توجد آية تجمع هذه الكلمات"))
    }

    @Test
    fun `search says it needs the internet once when the text is not on the phone`() {
        val site = SyntheticMushaf()
        openReader(site)
        site.online = false
        compose.onNode(hasContentDescription("البحث")).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("الله")
        waitFor(hasText("البحث يحتاج إلى نص القرآن"))
        site.online = true
        compose.onAllNodes(hasText("إعادة المحاولة") and hasClickAction()).onFirst().performClick()
        waitFor(hasText("الفاتحة · الآية ١"))
    }
}
