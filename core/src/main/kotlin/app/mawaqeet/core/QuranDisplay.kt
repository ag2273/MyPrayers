package app.mawaqeet.core

/** How Mushaf Pages look, as the reader chose in Settings → القرآن. */
data class QuranDisplay(
    val pageMode: PageMode = PageMode.AUTO,
    val paper: PaperColour = PaperColour.BEIGE,
    val night: QuranNight = QuranNight.FOLLOW_APP,
    /** The Study Book the tafsir sheet opens on (a Quranpedia book id). */
    val defaultTafsir: Int = StudyBooks.MUYASSAR.id,
    /** Text mode (#123): the Quran as reflowed text instead of Mushaf Pages. */
    val textMode: Boolean = false,
    /** Text mode's size, a step of [TEXT_SIZES]. */
    val textSize: Int = 1,
    /** The i'rab section opens word by word (#131) rather than on a book's text. */
    val irabWords: Boolean = false,
    /** The Reciter a Recitation starts with (#127); the player can switch for the one under way. */
    val reciter: Reciter = Reciters.DEFAULT,
) {
    companion object {
        /** Text mode's sizes in sp, from normal to very large for weak eyesight. */
        val TEXT_SIZES = listOf(22, 26, 30, 36, 42, 50, 60)
    }
}

/** How many Mushaf Pages the reader shows at once (Settings → القرآن → عرض الصفحات). */
enum class PageMode {
    /** One page upright, two facing pages when the screen is wider than tall. */
    AUTO,

    /** Always one page; on a wide screen it fills the width and scrolls. */
    ONE,

    /** Two facing pages whenever the screen is wider than tall; upright it stays one page. */
    TWO;

    /** Whether a screen [wide] (wider than tall) shows two facing pages. */
    fun facingPages(wide: Boolean): Boolean = wide && this != ONE
}

/** The paper of a light Mushaf Page. A night page has its own dark paper. */
enum class PaperColour { BEIGE, WHITE }

/** Whether Mushaf Pages are light or night, apart from the app's own theme (Settings → «الوضع الليلي للمصحف»). */
enum class QuranNight {
    FOLLOW_APP,
    ALWAYS_LIGHT,
    ALWAYS_NIGHT;

    /** Whether pages are night pages while the app itself is [appDark]. */
    fun night(appDark: Boolean): Boolean = when (this) {
        FOLLOW_APP -> appDark
        ALWAYS_LIGHT -> false
        ALWAYS_NIGHT -> true
    }
}

/**
 * Two facing pages as printed: an odd page on the right and the next even page on the left. Spread 1 is pages 1 and
 * 2, spread 302 pages 603 and 604.
 */
object Spreads {
    const val COUNT = QuranIndex.PAGES / 2

    /** The spread that holds [page]. */
    fun of(page: Int): Int {
        require(page in 1..QuranIndex.PAGES) { "No page $page" }
        return (page + 1) / 2
    }

    /** The right and left pages of [spread]. */
    fun pages(spread: Int): Pair<Int, Int> {
        require(spread in 1..COUNT) { "No spread $spread" }
        return 2 * spread - 1 to 2 * spread
    }
}
