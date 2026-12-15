package app.mawaqeet

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mawaqeet.core.HighlightColour
import app.mawaqeet.core.VerseKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Verse Annotations (#122): highlight, bookmark and note from the verse sheet, and «علاماتي». */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "ar")
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
class QuranMarksTest {
    @get:Rule(order = 0)
    val permissions = AlertPermissionsRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<MawaqeetApplication>()

    private val page1 = hasContentDescription("صفحة ١ من", substring = true)

    private fun openReader() {
        runBlocking { app.settings.setLastReadPage(1) }
        app.getSharedPreferences("quran_downloads", 0).edit().putBoolean("offer_answered", true).commit()
        app.quranRemoteOverride = SyntheticMushaf()
        compose.onNode(hasText("القرآن") and hasClickAction()).performClick()
        waitFor(page1)
    }

    private fun openVerse(ayah: Int) {
        openReader()
        compose.onNode(page1).performCustomAccessibilityActionWithLabel("خيارات الآية ${"٠١٢٣٤٥٦٧٨٩"[ayah]} من سورة الفاتحة")
        waitFor(hasText("سورة الفاتحة · الآية ${"٠١٢٣٤٥٦٧٨٩"[ayah]}"))
    }

    private fun waitFor(matcher: SemanticsMatcher) =
        compose.waitUntil(10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

    private fun kept(verse: VerseKey) = app.verseAnnotations.annotations.value?.get(verse)

    private fun annotate(verse: VerseKey, colour: HighlightColour? = null, bookmark: Boolean = false, note: String? = null) =
        runBlocking { withContext(Dispatchers.IO) { app.verseAnnotations.edit(verse) { it.copy(colour = colour, bookmarked = bookmark, note = note) } } }

    @Test
    fun `the verse sheet bookmarks and highlights a verse, and a second tap undoes each`() {
        openVerse(2)
        compose.onNode(hasText("علامة") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { kept(VerseKey(1, 2))?.bookmarked == true }
        waitFor(hasText("إزالة العلامة"))

        compose.onNode(hasContentDescription("تظليل أصفر")).performClick()
        compose.waitUntil(5_000) { kept(VerseKey(1, 2))?.colour == HighlightColour.AMBER }
        compose.onNode(hasContentDescription("تظليل أصفر")).performClick()
        compose.waitUntil(5_000) { kept(VerseKey(1, 2))?.colour == null }

        compose.onNode(hasText("إزالة العلامة") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { kept(VerseKey(1, 2)) == null }
        // Nothing left about the verse: nothing stored either.
        assertTrue(runBlocking { withContext(Dispatchers.IO) { app.verseAnnotations.all() } }.isEmpty())
    }

    @Test
    fun `a note is written, edited and deleted from the verse sheet`() {
        openVerse(3)
        compose.onNode(hasText("ملاحظة") and hasClickAction()).performClick()
        waitFor(hasText("ملاحظة · الفاتحة ٣"))
        compose.onNode(hasSetTextAction()).performTextInput("الرحمة قبل كل شيء")
        compose.onNode(hasText("حفظ") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { kept(VerseKey(1, 3))?.note == "الرحمة قبل كل شيء" }

        waitFor(hasText("تعديل الملاحظة"))
        compose.onNode(hasText("تعديل الملاحظة") and hasClickAction()).performClick()
        waitFor(hasContentDescription("حذف الملاحظة"))
        compose.onNode(hasContentDescription("حذف الملاحظة")).performClick()
        compose.waitUntil(5_000) { kept(VerseKey(1, 3)) == null }
    }

    @Test
    fun `my marks lists every kind, filters them, and opens a verse on its page`() {
        annotate(VerseKey(1, 4), colour = HighlightColour.TEAL)
        annotate(VerseKey(1, 6), bookmark = true)
        annotate(VerseKey(2, 3), note = "الإيمان بالغيب")
        openReader()
        compose.onNode(page1).performClick()
        compose.onNode(hasContentDescription("علاماتي")).performClick()
        waitFor(hasText("الفاتحة · ٤"))
        compose.onNode(hasText("الفاتحة · ٦")).assertExists()
        compose.onNode(hasText("ملاحظة: الإيمان بالغيب")).assertExists()

        compose.onNode(hasText("الملاحظات") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("الفاتحة · ٤")).fetchSemanticsNodes().isEmpty() }
        compose.onNode(hasText("ملاحظة: الإيمان بالغيب")).performClick()
        // Al-Baqarah 3 is on page 4 of the synthetic Mushaf.
        waitFor(hasContentDescription("صفحة ٤ من", substring = true))
        assertEquals(null, compose.onAllNodes(hasText("علاماتي")).fetchSemanticsNodes().firstOrNull())
    }
}
