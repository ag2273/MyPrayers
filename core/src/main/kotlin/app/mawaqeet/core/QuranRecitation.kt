package app.mawaqeet.core

/** A reciter whose Murattal recitation the app plays (#126). [id] is the reciter's Quran Foundation chapter-reciter id. */
data class Reciter(val id: Int, val key: String, val nameAr: String, val nameEn: String) {
    fun name(arabic: Boolean) = if (arabic) nameAr else nameEn
}

/** The reciters the app offers, al-Afasy first as the default. */
object Reciters {
    val AFASY = Reciter(7, "afasy", "مشاري راشد العفاسي", "Mishari Rashid al-Afasy")
    val HUSARY = Reciter(6, "husary", "محمود خليل الحصري", "Mahmoud Khalil al-Husary")
    val SUDAIS = Reciter(3, "sudais", "عبد الرحمن السديس", "Abdur-Rahman al-Sudais")

    val all = listOf(AFASY, HUSARY, SUDAIS)

    val DEFAULT = AFASY

    fun byKey(key: String?): Reciter = all.firstOrNull { it.key == key } ?: DEFAULT
}

/** Where verse [ayah] is in a surah's recording, in milliseconds from its start. */
data class VerseTiming(val ayah: Int, val fromMs: Long, val toMs: Long)

/**
 * One reciter's recording of a whole surah, with where each verse starts and ends. [bytes] is the file's size, shown
 * before a download.
 */
data class ChapterAudio(val reciter: Reciter, val surah: Int, val url: String, val bytes: Long, val verses: List<VerseTiming>) {
    /**
     * The verse being recited at [positionMs]: the one whose span holds it, the one just finished during a pause
     * between verses, or null before the first verse (the isti'adha and basmala).
     */
    fun verseAt(positionMs: Long): Int? {
        var current: Int? = null
        for (v in verses) {
            if (positionMs < v.fromMs) break
            current = v.ayah
        }
        return current
    }

    /** Where verse [ayah] starts, or null when the recording has no timing for it. */
    fun startOf(ayah: Int): Long? = verses.firstOrNull { it.ayah == ayah }?.fromMs

    /** Where verse [ayah] ends. */
    fun endOf(ayah: Int): Long? = verses.firstOrNull { it.ayah == ayah }?.toMs

    /**
     * The size to show before a download (#128): the stated [bytes], or, where the source states a size too small to
     * be a surah's recording, one worked out from its length at 128 kbit/s.
     */
    val downloadBytes: Long
        get() = if (bytes >= PLAUSIBLE_BYTES) bytes else (verses.maxOfOrNull { it.toMs } ?: 0) * BYTES_PER_MS

    private companion object {
        const val PLAUSIBLE_BYTES = 64L * 1024
        const val BYTES_PER_MS = 16L
    }
}

/** A reciter's recording of a surah on the phone (#128), taking [bytes]. */
data class SurahRecording(val reciter: Reciter, val surah: Int, val bytes: Long)

/**
 * One verse or a few verses of one surah played over, then playback stops (#129): each verse [verseTimes] times before
 * the next, the whole range [times] times, waiting [pauseMs] before each time over. [FOREVER] repeats until the reader
 * stops. Nothing about a repeat is kept.
 */
data class RepeatRange(
    val surah: Int,
    val from: Int,
    val to: Int,
    val times: Int,
    val verseTimes: Int = 1,
    val pauseMs: Long = 0,
) {
    init {
        require(from in 1..to && times >= 1 && verseTimes >= 1 && pauseMs >= 0) { "Bad repeat range" }
    }

    fun contains(verse: VerseKey) = verse.surah == surah && verse.ayah in from..to

    companion object {
        /** Repeat until the reader stops. */
        const val FOREVER = Int.MAX_VALUE
    }
}

/** What the player should do next, as the [RecitationCursor] decides. */
sealed interface RecitationStep {
    /** Nothing to do: keep playing. */
    data object Continue : RecitationStep

    /**
     * Open [surah]'s recording and play from verse [ayah]'s start ([ChapterAudio.startOf]); from the top for its
     * first verse, so the basmala is heard too.
     */
    data class Open(val surah: Int, val ayah: Int = 1) : RecitationStep

    /** Move to [positionMs] in the recording that is open, after a silence of [pauseFirstMs] (between repeats). */
    data class Seek(val positionMs: Long, val pauseFirstMs: Long = 0) : RecitationStep

    /** Stop: the Quran's end, or the repeats are done. */
    data object Stop : RecitationStep
}

/**
 * Follows recitation verse by verse (#126, #129): which verse is being recited at a playback position, where the next
 * and previous verses are, what happens at a surah's end (the next surah), and repeating a range. It holds no clock
 * and plays nothing: the player reports positions and carries out the [RecitationStep]s, so the logic is tested with
 * made-up timings.
 */
class RecitationCursor(private val audio: (surah: Int) -> ChapterAudio?) {
    /** The verse being recited, or null before the first verse of the open surah. */
    var verse: VerseKey? = null
        private set

    /** The surah whose recording is open. */
    var surah: Int? = null
        private set

    /** The range being repeated, if any. */
    var repeat: RepeatRange? = null
        private set

    /** How many times the range has been played through, counting the one playing. */
    var round: Int = 1
        private set

    /** How many times the verse being repeated has been played, counting the one playing. */
    var verseRound: Int = 1
        private set

    /** Starts at [start]; with [range] (which must hold [start]), repeats it. */
    fun start(start: VerseKey, range: RepeatRange? = null): RecitationStep {
        require(range == null || range.contains(start)) { "The range must hold the first verse" }
        repeat = range
        round = 1
        verseRound = 1
        verse = start
        surah = start.surah
        return RecitationStep.Open(start.surah, start.ayah)
    }

    /** The player is at [positionMs] in the open surah. */
    fun position(positionMs: Long): RecitationStep {
        val open = surah ?: return RecitationStep.Continue
        val chapter = audio(open) ?: return RecitationStep.Continue
        val r = repeat
        if (r != null) {
            // In a repeat the cursor moves verse by verse itself, so a verse can be heard again before the next.
            while (true) {
                val at = verse ?: VerseKey(r.surah, r.from).also { verse = it }
                val end = chapter.endOf(at.ayah) ?: return RecitationStep.Continue
                if (positionMs < end) return RecitationStep.Continue
                versePlayed(chapter, r, at)?.let { return it }
            }
        }
        verse = chapter.verseAt(positionMs)?.let { VerseKey(open, it) }
        return RecitationStep.Continue
    }

    /** The open surah's recording played to its end. */
    fun ended(): RecitationStep {
        val open = surah ?: return RecitationStep.Stop
        repeat?.let { r ->
            audio(open)?.let { chapter ->
                // The recording's end is the end of whatever verses are left in the range.
                while (true) {
                    val at = verse ?: VerseKey(r.surah, r.from)
                    versePlayed(chapter, r, at)?.let { return it }
                }
            }
        }
        if (open == QuranIndex.SURAHS) {
            verse = null
            return RecitationStep.Stop
        }
        surah = open + 1
        verse = null
        return RecitationStep.Open(open + 1)
    }

    /**
     * Verse [at] of the range was just heard to its end: hear it again, move to the next verse (null: carry on
     * playing), start the range again, or stop.
     */
    private fun versePlayed(chapter: ChapterAudio, r: RepeatRange, at: VerseKey): RecitationStep? {
        if (verseRound < r.verseTimes) {
            verseRound++
            return RecitationStep.Seek(chapter.startOf(at.ayah) ?: 0, r.pauseMs)
        }
        verseRound = 1
        if (at.ayah >= r.to) return endOfRange(chapter, r)
        verse = VerseKey(r.surah, at.ayah + 1)
        return null
    }

    private fun endOfRange(chapter: ChapterAudio, r: RepeatRange): RecitationStep {
        if (round >= r.times) {
            repeat = null
            verse = VerseKey(r.surah, r.to)
            return RecitationStep.Stop
        }
        round++
        verse = VerseKey(r.surah, r.from)
        return RecitationStep.Seek(chapter.startOf(r.from) ?: 0, r.pauseMs)
    }

    /** Ends the repeat; playback carries on from the verse being recited. */
    fun endRepeat() {
        repeat = null
        round = 1
        verseRound = 1
    }

    /** Skips to the next verse, into the next surah after a surah's last verse. */
    fun next(): RecitationStep {
        val open = surah ?: return RecitationStep.Continue
        val now = verse ?: VerseKey(open, 0)
        // Skipping leaves any repeat behind.
        repeat = null
        if (now.ayah >= QuranIndex.versesIn(open)) {
            if (open == QuranIndex.SURAHS) return RecitationStep.Continue
            return start(VerseKey(open + 1, 1))
        }
        val target = VerseKey(open, now.ayah + 1)
        verse = target
        return audio(open)?.startOf(target.ayah)?.let { RecitationStep.Seek(it) } ?: RecitationStep.Continue
    }

    /** Skips to the previous verse, into the previous surah's last verse from a surah's first. */
    fun previous(): RecitationStep {
        val open = surah ?: return RecitationStep.Continue
        val now = verse ?: VerseKey(open, 1)
        repeat = null
        if (now.ayah <= 1) {
            if (open == 1) return RecitationStep.Seek(0)
            return start(VerseKey(open - 1, QuranIndex.versesIn(open - 1)))
        }
        val target = VerseKey(open, now.ayah - 1)
        verse = target
        return audio(open)?.startOf(target.ayah)?.let { RecitationStep.Seek(it) } ?: RecitationStep.Continue
    }
}
