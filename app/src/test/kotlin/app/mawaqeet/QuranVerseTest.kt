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
import app.mawaqeet.core.StudyBooks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The verse sheet (#120): a long press on a verse, its tafsir, copy and share. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "ar")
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
        }
        app.getSharedPreferences("quran_downloads", 0).edit().putBoolean("offer_answered", true).commit()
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
        compose.onNode(hasText("نسخ") and hasClickAction()).performClick()
        val clip = app.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertEquals("﴿بسم الله الرحمن الرحيم﴾ [الفاتحة: ١]", clip)
    }
}
