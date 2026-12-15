package app.mawaqeet.quran

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.mawaqeet.core.ChapterAudio
import app.mawaqeet.core.QuranIndex
import app.mawaqeet.core.QuranLibrary
import app.mawaqeet.core.RecitationCursor
import app.mawaqeet.core.RecitationStep
import app.mawaqeet.core.Reciter
import app.mawaqeet.core.Reciters
import app.mawaqeet.core.RepeatRange
import app.mawaqeet.core.VerseKey
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Where recitation stands, for the reader's player bar and highlight. */
data class RecitationState(
    val reciter: Reciter = Reciters.DEFAULT,
    /** Recitation is under way (playing or paused); false once stopped. */
    val active: Boolean = false,
    val playing: Boolean = false,
    /** A surah's recording is being fetched or buffered. */
    val loading: Boolean = false,
    /** The surah open, and the verse being recited (null during the basmala). */
    val surah: Int? = null,
    val verse: VerseKey? = null,
    /** The recording couldn't be had (no internet, or the source failed). */
    val failed: Boolean = false,
    /** The range being repeated (#129), which time through it this is, and which time through the verse. */
    val repeat: RepeatRange? = null,
    val round: Int = 1,
    val verseRound: Int = 1,
)

/**
 * Recitation (#126): plays a reciter's surah recordings from a chosen verse, follows the verse being recited with
 * [RecitationCursor] and turns into the next surah at a surah's end. It keeps playing in the background through
 * [RecitationService], which shows the media notification and lock-screen controls. A call or the adhan pauses it,
 * and so do unplugged headphones; it stays paused until the reader plays again.
 */
class Recitation(
    private val context: Context,
    private val library: QuranLibrary,
    private val scope: CoroutineScope,
    /** Whether to bind [RecitationService] for background playback; tests without a service host turn it off. */
    private val inBackground: () -> Boolean = { true },
) {
    private val _state = MutableStateFlow(RecitationState())
    val state: StateFlow<RecitationState> = _state.asStateFlow()

    private var cursor = RecitationCursor { surah -> library.chapterAudioIfKnown(_state.value.reciter, surah) }
    private var exo: ExoPlayer? = null
    private var controller: ListenableFuture<MediaController>? = null
    private var ticker: Job? = null
    private var opening: Job? = null

    /** The silence between repeats (#129): the player is paused but recitation counts as playing. */
    private var resting: Job? = null

    /** The player as the media session shows it: next and previous move by verse, stop ends recitation. */
    internal val sessionPlayer: Player by lazy {
        object : ForwardingPlayer(player()) {
            override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
                .add(Player.COMMAND_SEEK_TO_NEXT).add(Player.COMMAND_SEEK_TO_PREVIOUS).add(Player.COMMAND_STOP).build()

            override fun isCommandAvailable(command: Int): Boolean =
                command == Player.COMMAND_SEEK_TO_NEXT || command == Player.COMMAND_SEEK_TO_PREVIOUS || super.isCommandAvailable(command)

            override fun seekToNext() = next()
            override fun seekToNextMediaItem() = next()
            override fun seekToPrevious() = previous()
            override fun seekToPreviousMediaItem() = previous()
            override fun stop() = this@Recitation.stop()
        }
    }

    private fun player(): ExoPlayer = exo ?: ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
            /* handleAudioFocus = */ true,
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()
        .also { p ->
            p.addListener(listener)
            exo = p
        }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val rest = resting?.isActive == true
            _state.update { it.copy(playing = isPlaying || rest, loading = if (isPlaying) false else it.loading) }
            if (isPlaying) tick() else ticker?.cancel()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> _state.update { it.copy(loading = true) }
                Player.STATE_READY -> _state.update { it.copy(loading = false) }
                Player.STATE_ENDED -> apply(cursor.ended())
            }
        }

        // A call or the adhan takes the audio for a while: stay paused afterwards rather than carry on by surprise.
        override fun onPlaybackSuppressionReasonChanged(reason: Int) {
            if (reason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) exo?.pause()
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(playing = false, loading = false, failed = true) }
        }
    }

    /** Repeats [range] with the reciter under way (or the last one), from its first verse (#129). */
    fun repeat(range: RepeatRange) = play(VerseKey(range.surah, range.from), _state.value.reciter, range)

    /** Ends the repeat under way; recitation carries on from the verse being recited. */
    fun endRepeat() {
        cursor.endRepeat()
        sync()
    }

    /** Recites from [from] with [reciter]; with [range], repeats it (#129). */
    fun play(from: VerseKey, reciter: Reciter = _state.value.reciter, range: RepeatRange? = null) {
        resting?.cancel()
        if (reciter != _state.value.reciter) cursor = RecitationCursor { surah -> library.chapterAudioIfKnown(reciter, surah) }
        _state.value = RecitationState(reciter = reciter, active = true, loading = true, surah = from.surah, verse = from, repeat = range)
        connect()
        apply(cursor.start(from, range))
    }

    /**
     * Switches the recitation under way to [reciter] (#127), from the verse being recited (or the surah's start during
     * its opening), keeping any repeat. Does nothing when nothing is being recited.
     */
    fun switchReciter(reciter: Reciter) {
        val now = _state.value
        if (!now.active || reciter == now.reciter) return
        val surah = now.surah ?: return
        play(now.verse ?: VerseKey(surah, 1), reciter, now.repeat)
    }

    /** Pauses, or plays on from where it paused. */
    fun toggle() {
        val p = exo ?: return
        if (resting?.isActive == true) {
            // Paused during the silence between repeats: stay paused here.
            resting?.cancel()
            _state.update { it.copy(playing = false) }
        } else if (p.isPlaying) {
            p.pause()
        } else if (_state.value.failed) {
            _state.value.verse?.let { play(it, range = _state.value.repeat) }
        } else {
            if (p.playbackState == Player.STATE_IDLE) p.prepare()
            p.play()
        }
    }

    fun next() {
        wake()
        apply(cursor.next())
    }

    fun previous() {
        wake()
        apply(cursor.previous())
    }

    /** Skipping during the silence between repeats plays on at once. */
    private fun wake() {
        if (resting?.isActive != true) return
        resting?.cancel()
        resting = null
        exo?.play()
    }

    /** Stops recitation: the notification goes and the next play starts afresh. */
    fun stop() {
        resting?.cancel()
        opening?.cancel()
        ticker?.cancel()
        exo?.let { it.stop(); it.clearMediaItems() }
        _state.update { RecitationState(reciter = it.reciter) }
        controller?.let { MediaController.releaseFuture(it) }
        controller = null
        context.stopService(Intent(context, RecitationService::class.java))
    }

    /** Binds the media session service so playback carries on in the background with its notification. */
    private fun connect() {
        if (controller != null || !inBackground()) return
        controller = MediaController.Builder(context, SessionToken(context, ComponentName(context, RecitationService::class.java))).buildAsync()
    }

    private fun apply(step: RecitationStep) {
        when (step) {
            RecitationStep.Continue -> Unit
            is RecitationStep.Seek -> exo?.let { p ->
                p.seekTo(step.positionMs)
                if (step.pauseFirstMs > 0 && p.isPlaying) {
                    resting?.cancel()
                    resting = scope.launch {
                        delay(step.pauseFirstMs)
                        resting = null
                        p.play()
                    }
                    p.pause()
                }
            }
            is RecitationStep.Open -> open(step.surah, step.ayah)
            RecitationStep.Stop -> {
                exo?.pause()
                _state.update { it.copy(playing = false, repeat = null) }
            }
        }
        sync()
    }

    private fun sync() = _state.update {
        it.copy(surah = cursor.surah, verse = cursor.verse, repeat = cursor.repeat, round = cursor.round, verseRound = cursor.verseRound)
    }

    private fun open(surah: Int, ayah: Int) {
        opening?.cancel()
        val reciter = _state.value.reciter
        _state.update { it.copy(loading = true, failed = false) }
        opening = scope.launch {
            val audio: ChapterAudio = try {
                withContext(Dispatchers.IO) { library.chapterAudio(reciter, surah) }
            } catch (e: IOException) {
                _state.update { it.copy(loading = false, playing = false, failed = true) }
                return@launch
            }
            val p = player()
            val arabic = context.resources.configuration.locales[0].language == "ar"
            val item = MediaItem.Builder()
                .setUri(audio.url)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(QuranIndex.surahName(surah, arabic))
                        .setArtist(reciter.name(arabic))
                        .build(),
                )
                .build()
            p.setMediaItem(item, if (ayah <= 1) 0L else audio.startOf(ayah) ?: 0L)
            p.prepare()
            p.play()
        }
    }

    /** Follows the playback position while playing, a few times a second. */
    private fun tick() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val p = exo ?: break
                val step = cursor.position(p.currentPosition)
                apply(step)
                delay(TICK_MS)
            }
        }
    }

    private companion object {
        const val TICK_MS = 150L
    }
}
