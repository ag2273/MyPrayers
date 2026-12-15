package app.mawaqeet.about

import androidx.annotation.StringRes
import app.mawaqeet.R
import app.mawaqeet.core.Reciter
import app.mawaqeet.core.Reciters
import app.mawaqeet.core.StudyBook
import app.mawaqeet.core.StudyBooks
import app.mawaqeet.core.StudyKind
import app.mawaqeet.core.StudySource

/** What a [Credit] is: the About screen lists them in this order. */
enum class CreditKind(@param:StringRes val title: Int) {
    LIBRARY(R.string.about_libraries),
    DATASET(R.string.about_datasets),
    TEXT(R.string.about_texts),
    QURAN(R.string.about_quran_sources),
    FONT(R.string.about_fonts),
}

/**
 * One thing the app is built from or ships, with its licence (#33). Names and licences are proper names, so they are
 * not translated; [use] says what the app takes from it.
 */
data class Credit(
    val name: String,
    val kind: CreditKind,
    val licence: String,
    val url: String,
    @param:StringRes val use: Int,
    /** Maven groups (or `group:artifact`) this credit covers, so a test can check every shipped dependency is listed. */
    val modules: List<String> = emptyList(),
    /** The name in the app's language, for a work with an Arabic title (a book), instead of [name]. */
    @param:StringRes val nameRes: Int? = null,
    /** The licence line in the app's language when it is a description rather than a licence's proper name. */
    @param:StringRes val licenceRes: Int? = null,
    /** A Study Book (#125): its name and author come from the book, in the app's language, and [use] says what it is. */
    val book: StudyBook? = null,
    /** A Reciter (#127): the name comes from the reciter, in the app's language. */
    val reciter: Reciter? = null,
)

object Credits {
    val all: List<Credit> = listOf(
        Credit(
            "adhan-kotlin (Batoul Apps)", CreditKind.LIBRARY, "MIT",
            "https://github.com/batoulapps/adhan-kotlin", R.string.about_use_adhan,
            modules = listOf("com.batoulapps.adhan"),
        ),
        Credit(
            "kotlinx-datetime (JetBrains)", CreditKind.LIBRARY, "Apache 2.0",
            "https://github.com/Kotlin/kotlinx-datetime", R.string.about_use_datetime,
            modules = listOf("org.jetbrains.kotlinx:kotlinx-datetime"),
        ),
        Credit(
            "kotlinx.serialization (JetBrains)", CreditKind.LIBRARY, "Apache 2.0",
            "https://github.com/Kotlin/kotlinx.serialization", R.string.about_use_serialization,
            modules = listOf("org.jetbrains.kotlinx:kotlinx-serialization"),
        ),
        Credit(
            "Android Jetpack (AndroidX): Core, AppCompat, Activity, Lifecycle, Compose, Material 3, Room, DataStore, Glance",
            CreditKind.LIBRARY, "Apache 2.0",
            "https://developer.android.com/jetpack/androidx", R.string.about_use_androidx,
            modules = listOf("androidx."),
        ),
        Credit(
            "Media3 (Android Jetpack)", CreditKind.LIBRARY, "Apache 2.0",
            "https://developer.android.com/media/media3", R.string.about_use_media3, listOf("androidx.media3"),
        ),
        Credit(
            "GeoNames", CreditKind.DATASET, "CC BY 4.0",
            "https://www.geonames.org/", R.string.about_use_geonames,
        ),
        Credit(
            "Natural Earth", CreditKind.DATASET, "Public domain",
            "https://www.naturalearthdata.com/", R.string.about_use_natural_earth,
        ),
        // The compilation is not openly licensed (#72): the texts are taken from the hadith collections it cites,
        // and the book is credited for the selection, order and counts.
        Credit(
            "Hisn al-Muslim (Sa'id ibn Ali ibn Wahf al-Qahtani)", CreditKind.TEXT, "Hadith texts from their primary sources",
            "https://sunnah.com/hisn", R.string.about_use_hisn,
            nameRes = R.string.about_name_hisn, licenceRes = R.string.about_licence_hisn,
        ),
        Credit(
            "Noto Kufi Arabic (Google)", CreditKind.FONT, "SIL Open Font License 1.1",
            "https://fonts.google.com/noto/specimen/Noto+Kufi+Arabic", R.string.about_use_kufi,
        ),
        Credit(
            "Noto Sans Arabic (Google)", CreditKind.FONT, "SIL Open Font License 1.1",
            "https://fonts.google.com/noto/specimen/Noto+Sans+Arabic", R.string.about_use_sans,
        ),
        // Bundled unmodified, as the Complex allows; the Mushaf pages' own fonts are downloaded, not bundled.
        Credit(
            "KFGQPC HAFS Uthmanic Script (King Fahd Glorious Quran Printing Complex)", CreditKind.FONT,
            "KFGQPC licence: free to use and share unmodified",
            "https://qurancomplex.gov.sa/", R.string.about_use_hafs,
        ),
        // The printed Mushaf the pages reproduce.
        Credit(
            "Madinah Mushaf (King Fahd Glorious Quran Printing Complex)", CreditKind.QURAN, "KFGQPC",
            "https://qurancomplex.gov.sa/", R.string.about_use_madinah_mushaf, nameRes = R.string.about_name_madinah_mushaf,
        ),
        // Downloaded on the phone, never bundled: the Madinah Mushaf's pages, layout and text.
        Credit(
            "Quran Foundation", CreditKind.QURAN, "Quran Foundation API terms",
            "https://quran.foundation/", R.string.about_use_quran_foundation,
        ),
        // Free to use in apps; the dumps are versioned and corrected over time (al-Muyassar: 2026-08-10).
        Credit(
            "Quranpedia (الموسوعة القرآنية)", CreditKind.QURAN, "Free to use in apps",
            "https://quranpedia.net/", R.string.about_use_quranpedia,
        ),
        // The word by word pack (#131) comes through Quranpedia; the corpus asks every use to name it with a link.
        Credit(
            "Quranic Arabic Corpus (Kais Dukes, University of Leeds)", CreditKind.QURAN, "GNU General Public License",
            "https://corpus.quran.com", R.string.about_use_quran_corpus,
        ),
        Credit(
            "The Quranic Treebank (NoorBayan)", CreditKind.QURAN, "MIT License",
            "https://github.com/NoorBayan/Quranic", R.string.about_use_quran_treebank,
        ),
    ) + Reciters.all.map(::reciterCredit) + StudyBooks.all.map(::bookCredit)

    /** Each Reciter, whose recordings and verse timings come from Quran Foundation. */
    private fun reciterCredit(reciter: Reciter) = Credit(
        reciter.nameEn, CreditKind.QURAN, "Quran Foundation API terms", "https://quran.foundation/",
        R.string.about_use_reciter, reciter = reciter,
    )

    /** Each Study Book with its author, where it comes from and its licence. */
    private fun bookCredit(book: StudyBook) = Credit(
        "${book.nameEn} (${book.authorEn})", CreditKind.QURAN,
        when (book.source) {
            StudySource.QF_TRANSLATION -> "Quran Foundation API terms"
            StudySource.QURANPEDIA_WORDS -> "GNU General Public License (morphology), MIT (syntax)"
            else -> "Quranpedia: free to use in apps"
        },
        when (book.source) {
            StudySource.QF_TRANSLATION -> "https://quran.foundation/"
            StudySource.QURANPEDIA_WORDS -> "https://corpus.quran.com"
            else -> "https://quranpedia.net/book/${book.id}"
        },
        when (book.kind) {
            StudyKind.TAFSIR -> R.string.about_book_tafsir
            StudyKind.IRAB -> R.string.about_book_irab
            StudyKind.ASBAB -> R.string.about_book_asbab
            StudyKind.AHKAM -> R.string.about_book_ahkam
            StudyKind.TRANSLATION -> R.string.about_book_translation
            StudyKind.WORDS -> R.string.about_book_words
        },
        book = book,
    )

    /** The credits of [kind], in list order. The adhan recordings are deliberately not credited, so there is no kind for them. */
    fun of(kind: CreditKind) = all.filter { it.kind == kind }
}
