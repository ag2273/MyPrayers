package app.mawaqeet.core

import java.time.Instant

/** The four highlight colours of the Mushaf (#122). Stored by name, so a colour keeps its name forever. */
enum class HighlightColour { AMBER, TEAL, ROSE, SKY }

/**
 * What the reader keeps about one verse (#122): a highlight colour, a bookmark and a private note, any of them. They
 * live only on this phone and travel in the Backup File; [editedAt] is the last change, which wins a restore.
 */
data class VerseAnnotation(
    val verse: VerseKey,
    val colour: HighlightColour? = null,
    val bookmarked: Boolean = false,
    val note: String? = null,
    val editedAt: Instant,
) {
    /** Nothing kept: the annotation is removed. */
    val isEmpty: Boolean get() = colour == null && !bookmarked && note.isNullOrBlank()
}

/** The rules of Verse Annotations, apart from where they are stored. */
object VerseAnnotations {
    /**
     * A restore's merge: every verse annotated on either side stays; for a verse on both, the newer edit wins (the
     * phone's on a tie).
     */
    fun merge(file: List<VerseAnnotation>, phone: List<VerseAnnotation>): List<VerseAnnotation> {
        val byVerse = LinkedHashMap<VerseKey, VerseAnnotation>()
        for (a in file) byVerse.merge(a.verse, a) { x, y -> if (y.editedAt > x.editedAt) y else x }
        for (a in phone) byVerse.merge(a.verse, a) { x, y -> if (y.editedAt >= x.editedAt) y else x }
        return byVerse.values.filterNot { it.isEmpty }.sortedBy { it.verse }
    }

    /** "2:255" as a verse, or null when it names no verse. */
    fun parseVerse(text: String): VerseKey? {
        val parts = text.split(':')
        if (parts.size != 2) return null
        val surah = parts[0].toIntOrNull() ?: return null
        val ayah = parts[1].toIntOrNull() ?: return null
        if (surah !in 1..QuranIndex.SURAHS || ayah !in 1..QuranIndex.versesIn(surah)) return null
        return VerseKey(surah, ayah)
    }
}
