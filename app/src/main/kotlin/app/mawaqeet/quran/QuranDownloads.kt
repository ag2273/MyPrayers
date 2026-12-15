package app.mawaqeet.quran

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.mawaqeet.MawaqeetApplication
import app.mawaqeet.core.MushafOnPhone
import app.mawaqeet.core.QuranLibrary
import app.mawaqeet.core.QuranSyncResult
import app.mawaqeet.core.Reciter
import app.mawaqeet.core.Reciters
import app.mawaqeet.core.SurahRecording
import app.mawaqeet.core.StudyBook
import app.mawaqeet.core.StudyBooks
import androidx.work.workDataOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.TimeUnit

/** The reader's download choices (Settings → «تنزيلات القرآن»), in their own small preferences file. */
data class QuranDownloadPrefs(
    /** Downloads wait for Wi-Fi (an unmetered network); off, they may use mobile data. */
    val wifiOnly: Boolean = true,
    /** The reader answered the offer on first opening the Quran tab (download or later), so it shows no more. */
    val offerAnswered: Boolean = false,
)

/** Where the whole-Mushaf download stands; [onPhone] is null until the first look at the phone's files. */
data class MushafDownloadState(val onPhone: MushafOnPhone?, val phase: Phase) {
    enum class Phase { IDLE, WAITING, DOWNLOADING, FAILED }

    val complete: Boolean get() = onPhone?.complete == true
    val active: Boolean get() = phase == Phase.WAITING || phase == Phase.DOWNLOADING
}

/** Where an optional Study Book pack (#121) stands: on the phone (taking [bytes]) or not, and its download. */
data class PackState(val onPhone: Boolean, val bytes: Long, val phase: MushafDownloadState.Phase = MushafDownloadState.Phase.IDLE) {
    val active: Boolean get() = phase == MushafDownloadState.Phase.WAITING || phase == MushafDownloadState.Phase.DOWNLOADING
}

/** A surah recording's download under way (#128): waiting for a network, or [done] of [total] bytes, or failed. */
data class RecordingDownload(val phase: MushafDownloadState.Phase, val done: Long = 0, val total: Long = 0) {
    val active: Boolean get() = phase == MushafDownloadState.Phase.WAITING || phase == MushafDownloadState.Phase.DOWNLOADING

    /** How far along, 0 to 100, once the size is known. */
    val percent: Int get() = if (total <= 0) 0 else (done * 100 / total).toInt().coerceIn(0, 100)
}

/**
 * The whole-Mushaf download: start (queued until a network the reader allows is up), stop, delete, and its state.
 * One per process, from [MawaqeetApplication.quranDownloads]. Reading still fetches single pages on demand whatever
 * these choices are.
 */
class QuranDownloads(context: Context, private val library: QuranLibrary, private val scope: CoroutineScope) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _prefs = MutableStateFlow(
        QuranDownloadPrefs(
            wifiOnly = preferences.getBoolean(KEY_WIFI_ONLY, true),
            offerAnswered = preferences.getBoolean(KEY_OFFER_ANSWERED, false),
        ),
    )
    val prefs: StateFlow<QuranDownloadPrefs> = _prefs.asStateFlow()

    private val _state = MutableStateFlow(MushafDownloadState(null, MushafDownloadState.Phase.IDLE))
    val state: StateFlow<MushafDownloadState> = _state.asStateFlow()

    val totalBytes: Long = QuranLibrary.MUSHAF_BYTES

    private val _packs = MutableStateFlow<Map<String, PackState>>(emptyMap())

    /** The optional Study Books by [StudyBook.key]; empty until the first look at the phone's files. Withdrawn books are left out. */
    val packs: StateFlow<Map<String, PackState>> = _packs.asStateFlow()

    private val _withdrawn = MutableStateFlow<Set<String>>(emptySet())

    /** The keys of the books Quranpedia withdrew (#125): removed from the phone and no longer offered. */
    val withdrawn: StateFlow<Set<String>> = _withdrawn.asStateFlow()

    private val _recordings = MutableStateFlow<List<SurahRecording>>(emptyList())

    /** The surah recordings on the phone (#128), by reciter then surah. */
    val recordings: StateFlow<List<SurahRecording>> = _recordings.asStateFlow()

    private val _recordingDownloads = MutableStateFlow<Map<String, RecordingDownload>>(emptyMap())

    /** The recording downloads under way or failed, by [recordingKey]. */
    val recordingDownloads: StateFlow<Map<String, RecordingDownload>> = _recordingDownloads.asStateFlow()

    init {
        refresh()
    }

    /** Looks at the phone's files again (off the main thread). */
    fun refresh() {
        scope.launch {
            val onPhone = library.onPhone()
            _state.update { it.copy(onPhone = onPhone) }
            val gone = library.withdrawn()
            val withdrawnBooks = StudyBooks.fromQuranpedia.filter { it.id in gone }.map { it.key }.toSet()
            _withdrawn.value = withdrawnBooks
            val looked = StudyBooks.optional.filter { it.key !in withdrawnBooks }
                .associate { it.key to (library.hasBook(it) to library.bookBytes(it)) }
            _packs.update { now ->
                looked.mapValues { (key, found) ->
                    PackState(found.first, found.second, now[key]?.phase ?: MushafDownloadState.Phase.IDLE)
                }
            }
            _recordings.value = library.recordingsOnPhone()
            if (onPhone.hasLayout || looked.values.any { it.first }) scheduleSync()
        }
    }

    /**
     * Keeps what is on the phone current (#125): once a week, on Wi-Fi only whatever the download setting, silently.
     * Scheduling again keeps the existing schedule.
     */
    fun scheduleSync() {
        val request = PeriodicWorkRequestBuilder<QuranSyncWorker>(7, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build(),
            )
            .setInitialDelay(7, TimeUnit.DAYS)
            .build()
        WorkManager.getInstance(appContext).enqueueUniquePeriodicWork(SYNC_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Runs the sync in the worker, then looks at the phone again (a withdrawn book is gone). */
    internal fun runSync(): QuranSyncResult {
        val result = library.sync()
        refresh()
        return result
    }

    private fun updatePack(book: StudyBook, change: (PackState) -> PackState) =
        _packs.update { it + (book.key to change(it[book.key] ?: PackState(false, 0))) }

    /** Queues the download of [book]; like the Mushaf, it runs when a network the reader allows is up. */
    fun startPack(book: StudyBook) {
        val request = OneTimeWorkRequestBuilder<QuranPackWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(networkType(_prefs.value)).build())
            .setInputData(workDataOf(QuranPackWorker.BOOK to book.key))
            .addTag(PACK_WORK)
            .build()
        updatePack(book) { if (it.onPhone) it else it.copy(phase = MushafDownloadState.Phase.WAITING) }
        WorkManager.getInstance(appContext).enqueueUniqueWork(packWork(book), ExistingWorkPolicy.REPLACE, request)
    }

    fun stopPack(book: StudyBook) {
        WorkManager.getInstance(appContext).cancelUniqueWork(packWork(book))
        updatePack(book) { it.copy(phase = MushafDownloadState.Phase.IDLE) }
    }

    fun deletePack(book: StudyBook) {
        WorkManager.getInstance(appContext).cancelUniqueWork(packWork(book))
        scope.launch {
            library.deleteBook(book)
            updatePack(book) { PackState(false, 0) }
        }
    }

    /** Downloads [book] in the worker. */
    internal fun runPack(book: StudyBook) {
        updatePack(book) { it.copy(phase = MushafDownloadState.Phase.DOWNLOADING) }
        library.ensureBook(book)
        updatePack(book) { PackState(true, library.bookBytes(book)) }
        scheduleSync()
    }

    internal fun markPack(book: StudyBook, phase: MushafDownloadState.Phase) = updatePack(book) { it.copy(phase = phase) }

    private fun updateRecording(reciter: Reciter, surah: Int, change: (RecordingDownload?) -> RecordingDownload?) =
        _recordingDownloads.update { all ->
            val key = recordingKey(reciter, surah)
            val next = change(all[key])
            if (next == null) all - key else all + (key to next)
        }

    /** Queues the download of [reciter]'s recording of [surah]; like the Mushaf, it runs when a network the reader allows is up. */
    fun startRecording(reciter: Reciter, surah: Int) {
        val request = OneTimeWorkRequestBuilder<QuranRecordingWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(networkType(_prefs.value)).build())
            .setInputData(workDataOf(QuranRecordingWorker.RECITER to reciter.key, QuranRecordingWorker.SURAH to surah))
            .addTag(RECORDING_WORK)
            .build()
        updateRecording(reciter, surah) { RecordingDownload(MushafDownloadState.Phase.WAITING, total = it?.total ?: 0) }
        WorkManager.getInstance(appContext).enqueueUniqueWork(recordingWork(reciter, surah), ExistingWorkPolicy.REPLACE, request)
    }

    fun stopRecording(reciter: Reciter, surah: Int) {
        WorkManager.getInstance(appContext).cancelUniqueWork(recordingWork(reciter, surah))
        updateRecording(reciter, surah) { null }
    }

    /** Removes [reciter]'s recording of [surah] from the phone; it streams again. */
    fun deleteRecording(reciter: Reciter, surah: Int) {
        stopRecording(reciter, surah)
        scope.launch {
            library.deleteRecording(reciter, surah)
            _recordings.value = library.recordingsOnPhone()
        }
    }

    /** Removes every recording of [reciter] from the phone. */
    fun deleteRecordings(reciter: Reciter) {
        _recordingDownloads.value.keys.filter { it.startsWith("${reciter.key}/") }.forEach { key ->
            stopRecording(reciter, key.substringAfter('/').toInt())
        }
        scope.launch {
            library.deleteRecordings(reciter)
            _recordings.value = library.recordingsOnPhone()
        }
    }

    /** Downloads a recording in the worker. */
    internal fun runRecording(reciter: Reciter, surah: Int, keepGoing: () -> Boolean = { true }) {
        updateRecording(reciter, surah) { RecordingDownload(MushafDownloadState.Phase.DOWNLOADING, total = it?.total ?: 0) }
        library.downloadRecording(reciter, surah) { done, total ->
            // Stopping ends the transfer; the half-written file is removed.
            if (!keepGoing()) throw IOException("Stopped")
            updateRecording(reciter, surah) { RecordingDownload(MushafDownloadState.Phase.DOWNLOADING, done, total) }
        }
        updateRecording(reciter, surah) { null }
        _recordings.value = library.recordingsOnPhone()
    }

    internal fun markRecording(reciter: Reciter, surah: Int, phase: MushafDownloadState.Phase) =
        updateRecording(reciter, surah) { (it ?: RecordingDownload(phase)).copy(phase = phase) }

    fun updatePrefs(change: (QuranDownloadPrefs) -> QuranDownloadPrefs) {
        val before = _prefs.value
        val next = change(before)
        preferences.edit()
            .putBoolean(KEY_WIFI_ONLY, next.wifiOnly)
            .putBoolean(KEY_OFFER_ANSWERED, next.offerAnswered)
            .apply()
        _prefs.value = next
        // A waiting download follows the new network rule.
        if (next.wifiOnly != before.wifiOnly) {
            if (_state.value.active) start()
            _packs.value.filterValues { it.active }.keys.mapNotNull(StudyBooks::byKey).forEach(::startPack)
            _recordingDownloads.value.filterValues { it.active }.keys.forEach { key ->
                startRecording(Reciters.byKey(key.substringBefore('/')), key.substringAfter('/').toInt())
            }
        }
    }

    /** Queues the download of what is missing; it runs when a network allowed by [QuranDownloadPrefs.wifiOnly] is up. */
    fun start() {
        val request = OneTimeWorkRequestBuilder<QuranDownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(networkType(_prefs.value)).build())
            .addTag(WORK)
            .build()
        _state.update { if (it.complete) it else it.copy(phase = MushafDownloadState.Phase.WAITING) }
        WorkManager.getInstance(appContext).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, request)
    }

    /** Stops the download; the pages already downloaded stay, and a later start carries on from there. */
    fun stop() {
        WorkManager.getInstance(appContext).cancelUniqueWork(WORK)
        _state.update { it.copy(phase = MushafDownloadState.Phase.IDLE) }
    }

    /** Removes the whole Mushaf from the phone; the reader goes back to downloading pages as they are read. */
    fun delete() {
        WorkManager.getInstance(appContext).cancelUniqueWork(WORK)
        scope.launch {
            library.deleteMushaf()
            _state.value = MushafDownloadState(library.onPhone(), MushafDownloadState.Phase.IDLE)
        }
    }

    /** Runs the download in the worker; true when the whole Mushaf is on the phone. */
    internal suspend fun runDownload(): Boolean {
        _state.update { it.copy(phase = MushafDownloadState.Phase.DOWNLOADING) }
        val context = currentCoroutineContext()
        library.downloadMushaf(
            onPage = { now -> _state.update { it.copy(onPhone = now) } },
            keepGoing = { context.isActive },
        )
        val onPhone = library.onPhone()
        _state.value = MushafDownloadState(onPhone, MushafDownloadState.Phase.IDLE)
        scheduleSync()
        return onPhone.complete
    }

    internal fun markWaiting() = _state.update { it.copy(phase = MushafDownloadState.Phase.WAITING) }

    internal fun markFailed() = _state.update { it.copy(phase = MushafDownloadState.Phase.FAILED) }

    companion object {
        private const val PREFS = "quran_downloads"
        private const val KEY_WIFI_ONLY = "wifi_only"
        private const val KEY_OFFER_ANSWERED = "offer_answered"
        const val WORK = "quran-mushaf-download"
        const val PACK_WORK = "quran-pack-download"
        const val SYNC_WORK = "quran-weekly-sync"

        const val RECORDING_WORK = "quran-recording-download"

        fun packWork(book: StudyBook) = "$PACK_WORK-${book.key}"

        fun recordingKey(reciter: Reciter, surah: Int) = "${reciter.key}/$surah"

        fun recordingWork(reciter: Reciter, surah: Int) = "$RECORDING_WORK-${reciter.key}-$surah"

        fun networkType(prefs: QuranDownloadPrefs): NetworkType = if (prefs.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
    }
}

/** Runs the whole-Mushaf download: a network failure retries later (WorkManager's backoff), a few times at most. */
class QuranDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val downloads = (applicationContext as MawaqeetApplication).quranDownloads
        return try {
            if (downloads.runDownload()) Result.success() else Result.retry()
        } catch (e: IOException) {
            if (runAttemptCount < 4) {
                downloads.markWaiting()
                Result.retry()
            } else {
                downloads.markFailed()
                Result.failure()
            }
        }
    }
}

/** Downloads one optional Study Book pack; a network failure retries later, a few times at most. */
class QuranPackWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val book = inputData.getString(BOOK)?.let(StudyBooks::byKey) ?: return Result.failure()
        val downloads = (applicationContext as MawaqeetApplication).quranDownloads
        return try {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { downloads.runPack(book) }
            Result.success()
        } catch (e: IOException) {
            if (runAttemptCount < 4) {
                downloads.markPack(book, MushafDownloadState.Phase.WAITING)
                Result.retry()
            } else {
                downloads.markPack(book, MushafDownloadState.Phase.FAILED)
                Result.failure()
            }
        }
    }

    companion object {
        const val BOOK = "book"
    }
}

/** Downloads one surah recording (#128); a network failure retries later, a few times at most. */
class QuranRecordingWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val reciter = inputData.getString(RECITER)?.let { key -> Reciters.all.firstOrNull { it.key == key } } ?: return Result.failure()
        val surah = inputData.getInt(SURAH, 0).takeIf { it in 1..app.mawaqeet.core.QuranIndex.SURAHS } ?: return Result.failure()
        val downloads = (applicationContext as MawaqeetApplication).quranDownloads
        val context = currentCoroutineContext()
        return try {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { downloads.runRecording(reciter, surah) { context.isActive } }
            Result.success()
        } catch (e: IOException) {
            if (!context.isActive) {
                Result.failure()
            } else if (runAttemptCount < 4) {
                downloads.markRecording(reciter, surah, MushafDownloadState.Phase.WAITING)
                Result.retry()
            } else {
                downloads.markRecording(reciter, surah, MushafDownloadState.Phase.FAILED)
                Result.failure()
            }
        }
    }

    companion object {
        const val RECITER = "reciter"
        const val SURAH = "surah"
    }
}

/** The weekly sync (#125). A failed step tries again a few times; after that the next week's run asks again. */
class QuranSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val downloads = (applicationContext as MawaqeetApplication).quranDownloads
        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { downloads.runSync() }
        return if (result.failed && runAttemptCount < 3) Result.retry() else Result.success()
    }
}
