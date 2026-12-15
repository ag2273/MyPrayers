package app.mawaqeet.data

import app.mawaqeet.core.HighlightColour
import app.mawaqeet.core.VerseAnnotation
import app.mawaqeet.core.VerseKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Clock
import java.time.Instant

/**
 * The reader's Verse Annotations (#122) in the local database (the Prayer Log's file, so the same backup and
 * device-transfer rules apply). [annotations] holds them all once [load] ran; writes block, so call them off the
 * main thread.
 */
class RoomVerseAnnotations(db: PrayerLogDatabase, private val clock: Clock) {
    private val dao = db.annotationDao()
    private val state = MutableStateFlow<Map<VerseKey, VerseAnnotation>?>(null)

    /** Every annotated verse, or null until [load]. */
    val annotations: StateFlow<Map<VerseKey, VerseAnnotation>?> = state.asStateFlow()

    /** Reads them from the database (once; later calls change nothing). Blocks. */
    fun load() {
        if (state.value == null) state.value = all().associateBy { it.verse }
    }

    fun all(): List<VerseAnnotation> = dao.all().mapNotNull { it.toAnnotation() }

    /** Changes what is kept about [verse], stamped now; nothing left removes it. Blocks. */
    fun edit(verse: VerseKey, change: (VerseAnnotation) -> VerseAnnotation) {
        load()
        val before = state.value?.get(verse) ?: VerseAnnotation(verse, editedAt = clock.instant())
        val after = change(before).copy(verse = verse, editedAt = clock.instant())
        if (after.isEmpty) dao.delete(verse.surah, verse.ayah) else dao.put(after.toEntry())
        state.value = state.value.orEmpty().let { if (after.isEmpty) it - verse else it + (verse to after) }
    }

    /**
     * Stores a restore's merged annotations ([app.mawaqeet.core.Backup.restore]) in place of the phone's; call it inside
     * the restore's transaction ([BackupFiles.restore]). Blocks.
     */
    fun restore(merged: List<VerseAnnotation>) {
        dao.deleteAll()
        merged.filterNot { it.isEmpty }.forEach { dao.put(it.toEntry()) }
        state.value = merged.filterNot { it.isEmpty }.associateBy { it.verse }
    }

    private fun VerseAnnotation.toEntry() =
        VerseAnnotationEntry(verse.surah, verse.ayah, colour?.name, bookmarked, note?.takeIf { it.isNotBlank() }, editedAt.toEpochMilli())

    private fun VerseAnnotationEntry.toAnnotation(): VerseAnnotation? {
        val verse = runCatching { VerseKey(surah, ayah) }.getOrNull() ?: return null
        val colour = colour?.let { name -> HighlightColour.entries.firstOrNull { it.name == name } }
        return VerseAnnotation(verse, colour, bookmarked, note, Instant.ofEpochMilli(editedAt))
    }
}
