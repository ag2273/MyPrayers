package app.mawaqeet

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** «تابع القراءة» (#124): the row on Today and the launcher shortcut open the Last Read Page. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "ar-w393dp-h852dp")
class ContinueReadingTest {
    @get:Rule(order = 0)
    val permissions = AlertPermissionsRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<MawaqeetApplication>()

    private fun useSite() {
        app.getSharedPreferences("quran_downloads", 0).edit().putBoolean("offer_answered", true).commit()
        app.quranRemoteOverride = SyntheticMushaf()
    }

    @Test
    fun `before the Mushaf is opened Today has no continue reading row`() {
        useSite()
        runBlocking { app.settings.clearLastReadPage() }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("القبلة") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(compose.onAllNodes(hasText("تابع القراءة")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `the row names the surah and page and opens it`() {
        useSite()
        app.quran.ensureLayout()
        runBlocking { app.settings.setLastReadPage(50) }
        // Page 50 of the synthetic Mushaf holds Al-Baqarah 49.
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("البقرة · صفحة ٥٠")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("تابع القراءة", substring = true) and hasClickAction()).performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasContentDescription("صفحة ٥٠ من", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }
}

/** The launcher's «تابع القراءة» shortcut starts the app on the Quran tab, at the Last Read Page. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "ar-w393dp-h852dp")
class ContinueReadingShortcutTest {
    @get:Rule(order = 0)
    val permissions = AlertPermissionsRule()

    @get:Rule(order = 1)
    val compose = androidx.compose.ui.test.junit4.createEmptyComposeRule()

    @Test
    fun `the shortcut opens the Quran tab on the Last Read Page`() {
        val app = ApplicationProvider.getApplicationContext<MawaqeetApplication>()
        app.getSharedPreferences("quran_downloads", 0).edit().putBoolean("offer_answered", true).commit()
        app.quranRemoteOverride = SyntheticMushaf()
        runBlocking { app.settings.setLastReadPage(3) }
        val intent = MainActivity.openIntent(app, MainActivity.Opens.QURAN)
        androidx.test.core.app.ActivityScenario.launch<MainActivity>(intent).use {
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasContentDescription("صفحة ٣ من", substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }
}
