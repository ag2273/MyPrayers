package app.mawaqeet.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Following recitation verse by verse with made-up timings (#126, #129). */
class RecitationCursorTest {
    /** Each surah: a 3-second basmala, then each verse 4 seconds with half a second's pause after it. */
    private fun chapter(surah: Int) = ChapterAudio(
        Reciters.AFASY, surah, "https://example.test/$surah.mp3", 1_000,
        (1..QuranIndex.versesIn(surah)).map { a -> VerseTiming(a, 3_000L + (a - 1) * 4_500L, 3_000L + (a - 1) * 4_500L + 4_000L) },
    )

    private val cursor = RecitationCursor(::chapter)

    @Test
    fun theVerseFollowsThePlaybackPosition() {
        assertEquals(RecitationStep.Open(2, 1), cursor.start(VerseKey(2, 1)))
        cursor.position(1_000)
        // The basmala before the first verse belongs to no verse.
        assertNull(cursor.verse)
        cursor.position(3_000)
        assertEquals(VerseKey(2, 1), cursor.verse)
        // In the pause after verse 1 it is still verse 1.
        cursor.position(7_200)
        assertEquals(VerseKey(2, 1), cursor.verse)
        cursor.position(7_500)
        assertEquals(VerseKey(2, 2), cursor.verse)
    }

    @Test
    fun startingMidSurahOpensAtThatVerse() {
        assertEquals(RecitationStep.Open(2, 255), cursor.start(VerseKey(2, 255)))
        assertEquals(VerseKey(2, 255), cursor.verse)
    }

    @Test
    fun aSurahsEndOpensTheNextAndTheQuransEndStops() {
        cursor.start(VerseKey(1, 7))
        assertEquals(RecitationStep.Open(2), cursor.ended())
        assertEquals(2, cursor.surah)
        cursor.start(VerseKey(114, 6))
        assertEquals(RecitationStep.Stop, cursor.ended())
    }

    @Test
    fun nextAndPreviousMoveVerseByVerseAcrossSurahs() {
        cursor.start(VerseKey(1, 6))
        cursor.position(3_000L + 5 * 4_500L)
        assertEquals(RecitationStep.Seek(3_000L + 6 * 4_500L), cursor.next())
        assertEquals(VerseKey(1, 7), cursor.verse)
        assertEquals(RecitationStep.Open(2, 1), cursor.next())
        assertEquals(RecitationStep.Open(1, 7), cursor.previous())
        assertEquals(RecitationStep.Seek(3_000L + 5 * 4_500L), cursor.previous())
        assertEquals(VerseKey(1, 6), cursor.verse)
    }

    @Test
    fun aRangeRepeatsTheChosenNumberOfTimesThenStops() {
        val range = RepeatRange(2, 3, 4, times = 3)
        cursor.start(VerseKey(2, 3), range)
        val endOf4 = 3_000L + 3 * 4_500L + 4_000L
        val startOf3 = 3_000L + 2 * 4_500L
        assertEquals(RecitationStep.Continue, cursor.position(endOf4 - 1))
        assertEquals(VerseKey(2, 4), cursor.verse)
        assertEquals(RecitationStep.Seek(startOf3), cursor.position(endOf4))
        assertEquals(2, cursor.round)
        assertEquals(VerseKey(2, 3), cursor.verse)
        assertEquals(RecitationStep.Seek(startOf3), cursor.position(endOf4))
        assertEquals(3, cursor.round)
        assertEquals(RecitationStep.Stop, cursor.position(endOf4))
        assertNull(cursor.repeat)
    }

    @Test
    fun oneVerseRepeatedOnceStopsAtItsEnd() {
        cursor.start(VerseKey(1, 2), RepeatRange(1, 2, 2, times = 1))
        assertEquals(RecitationStep.Stop, cursor.position(3_000L + 4_500L + 4_000L))
        assertEquals(VerseKey(1, 2), cursor.verse)
    }

    @Test
    fun skippingLeavesTheRepeatBehind() {
        cursor.start(VerseKey(2, 3), RepeatRange(2, 3, 3, times = 5))
        cursor.next()
        assertNull(cursor.repeat)
    }

    private fun startOf(a: Int) = 3_000L + (a - 1) * 4_500L
    private fun endOf(a: Int) = startOf(a) + 4_000L

    @Test
    fun eachVerseRepeatsItsTimesBeforeTheNextThenTheRangeRepeats() {
        cursor.start(VerseKey(2, 3), RepeatRange(2, 3, 4, times = 2, verseTimes = 3))
        // Verse 3 three times over.
        assertEquals(RecitationStep.Seek(startOf(3)), cursor.position(endOf(3)))
        assertEquals(2, cursor.verseRound)
        assertEquals(RecitationStep.Seek(startOf(3)), cursor.position(endOf(3)))
        assertEquals(3, cursor.verseRound)
        // Then on to verse 4, also three times.
        assertEquals(RecitationStep.Continue, cursor.position(endOf(3)))
        assertEquals(VerseKey(2, 4), cursor.verse)
        assertEquals(1, cursor.verseRound)
        assertEquals(RecitationStep.Seek(startOf(4)), cursor.position(endOf(4)))
        assertEquals(RecitationStep.Seek(startOf(4)), cursor.position(endOf(4)))
        // The range's second time starts again at verse 3; after it, playback stops at verse 4.
        assertEquals(RecitationStep.Seek(startOf(3)), cursor.position(endOf(4)))
        assertEquals(2, cursor.round)
        assertEquals(VerseKey(2, 3), cursor.verse)
        repeat(2) { cursor.position(endOf(3)) }
        cursor.position(endOf(3))
        repeat(2) { cursor.position(endOf(4)) }
        assertEquals(RecitationStep.Stop, cursor.position(endOf(4)))
        assertEquals(VerseKey(2, 4), cursor.verse)
    }

    @Test
    fun aRepeatCanWaitBeforeEachTimeOver() {
        cursor.start(VerseKey(1, 2), RepeatRange(1, 2, 3, times = 2, verseTimes = 2, pauseMs = 2_000))
        assertEquals(RecitationStep.Seek(startOf(2), pauseFirstMs = 2_000), cursor.position(endOf(2)))
        cursor.position(endOf(2))
        cursor.position(endOf(3))
        assertEquals(RecitationStep.Seek(startOf(2), pauseFirstMs = 2_000), cursor.position(endOf(3)))
    }

    @Test
    fun anEndlessRepeatNeverStopsOnItsOwn() {
        cursor.start(VerseKey(1, 5), RepeatRange(1, 5, 5, times = RepeatRange.FOREVER))
        repeat(500) { assertEquals(RecitationStep.Seek(startOf(5)), cursor.position(endOf(5))) }
        assertEquals(501, cursor.round)
    }

    @Test
    fun theRecordingsEndCountsAsTheLastVersesEnd() {
        cursor.start(VerseKey(1, 7), RepeatRange(1, 7, 7, times = 2))
        assertEquals(RecitationStep.Seek(startOf(7)), cursor.ended())
        assertEquals(RecitationStep.Stop, cursor.ended())
    }
}
