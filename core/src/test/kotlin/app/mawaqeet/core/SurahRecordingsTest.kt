package app.mawaqeet.core

import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Downloading a reciter's surah recordings to the phone and playing them without internet (#128). */
class SurahRecordingsTest {
    private val site = FakeQuranSite()
    private val files = InMemoryQuranFiles()
    private val library = QuranLibrary(site, files)

    @Test
    fun aDownloadedSurahPlaysFromThePhoneWithItsTimingsWhenOffline() {
        library.downloadRecording(Reciters.HUSARY, 36)
        assertTrue(library.hasRecording(Reciters.HUSARY, 36))
        site.online = false
        // A fresh library, as after the app restarts: nothing is cached in memory.
        val offline = QuranLibrary(site, files)
        val audio = offline.chapterAudio(Reciters.HUSARY, 36)
        assertTrue(audio.url.startsWith("memory:"), audio.url)
        assertEquals(QuranIndex.versesIn(36), audio.verses.size)
        assertEquals(VerseKey(36, 2).ayah, audio.verseAt(4_500))
        // Another reciter's recording of it was never downloaded.
        assertFailsWith<IOException> { offline.chapterAudio(Reciters.AFASY, 36) }
    }

    @Test
    fun aSurahStreamedBeforeIsTakenFromThePhoneOnceDownloaded() {
        assertTrue(library.chapterAudio(Reciters.AFASY, 1).url.startsWith("https://"))
        library.downloadRecording(Reciters.AFASY, 1)
        assertTrue(library.chapterAudio(Reciters.AFASY, 1).url.startsWith("memory:"))
    }

    @Test
    fun theRecordingsOnThePhoneAreListedByReciterWithTheirSizes() {
        site.recordingBytes = 2_500
        library.downloadRecording(Reciters.SUDAIS, 2)
        library.downloadRecording(Reciters.AFASY, 112)
        library.downloadRecording(Reciters.AFASY, 1)
        val listed = library.recordingsOnPhone()
        assertEquals(
            listOf(Reciters.AFASY to 1, Reciters.AFASY to 112, Reciters.SUDAIS to 2),
            listed.map { it.reciter to it.surah },
        )
        assertTrue(listed.all { it.bytes >= 2_500 })
    }

    @Test
    fun aDroppedDownloadLeavesNothingHalfDone() {
        site.dropRecordingAt = 1_200
        assertFailsWith<IOException> { library.downloadRecording(Reciters.AFASY, 18) }
        assertFalse(library.hasRecording(Reciters.AFASY, 18))
        assertTrue(library.recordingsOnPhone().isEmpty())
        assertTrue(files.stored.keys.none { it.startsWith("audio/") }, files.stored.keys.toString())
    }

    @Test
    fun deletingASurahOrAReciterFreesTheSpace() {
        library.downloadRecording(Reciters.AFASY, 1)
        library.downloadRecording(Reciters.AFASY, 2)
        library.downloadRecording(Reciters.HUSARY, 1)
        library.deleteRecording(Reciters.AFASY, 1)
        assertEquals(listOf(Reciters.AFASY to 2, Reciters.HUSARY to 1), library.recordingsOnPhone().map { it.reciter to it.surah })
        library.deleteRecordings(Reciters.AFASY)
        assertEquals(listOf(Reciters.HUSARY to 1), library.recordingsOnPhone().map { it.reciter to it.surah })
        assertTrue(files.stored.keys.none { it.startsWith("audio/afasy/") }, files.stored.keys.toString())
    }

    @Test
    fun theSizeShownBeforeADownloadFallsBackToTheLengthWhenTheStatedSizeIsImplausible() {
        site.statedBytes = 2_048
        val audio = library.chapterAudio(Reciters.HUSARY, 2)
        // 286 verses of 4 seconds at 128 kbit/s.
        assertEquals(286 * 4_000L * 16, audio.downloadBytes)
        site.statedBytes = 9_000_000
        assertEquals(9_000_000, QuranLibrary(site, files).chapterAudio(Reciters.HUSARY, 3).downloadBytes)
    }
}
