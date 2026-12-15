package app.mawaqeet.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QuranDisplayTest {
    @Test
    fun autoShowsOnePageUprightAndTwoWhenWide() {
        assertFalse(PageMode.AUTO.facingPages(wide = false))
        assertTrue(PageMode.AUTO.facingPages(wide = true))
    }

    @Test
    fun eachPageModeOverridesAsNamed() {
        assertFalse(PageMode.ONE.facingPages(wide = true))
        assertTrue(PageMode.TWO.facingPages(wide = true))
        assertFalse(PageMode.TWO.facingPages(wide = false))
    }

    @Test
    fun facingPagesPutTheOddPageOnTheRight() {
        assertEquals(1 to 2, Spreads.pages(1))
        assertEquals(603 to 604, Spreads.pages(302))
        assertEquals(302, Spreads.COUNT)
        for (page in 1..QuranIndex.PAGES) {
            val (right, left) = Spreads.pages(Spreads.of(page))
            assertTrue(page == right || page == left)
            assertEquals(1, right % 2)
        }
    }

    @Test
    fun quranNightModeIsApartFromTheApp() {
        assertTrue(QuranNight.FOLLOW_APP.night(appDark = true))
        assertFalse(QuranNight.FOLLOW_APP.night(appDark = false))
        assertTrue(QuranNight.ALWAYS_NIGHT.night(appDark = false))
        assertFalse(QuranNight.ALWAYS_LIGHT.night(appDark = true))
    }
}
