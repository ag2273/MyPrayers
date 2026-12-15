package app.mawaqeet.quran

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.mawaqeet.MainActivity
import app.mawaqeet.MawaqeetApplication

/**
 * Keeps recitation (#126) playing in the background: its media session gives the notification and the lock screen
 * play and pause, next and previous verse; a tap opens the app. The player itself belongs to [Recitation].
 */
class RecitationService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val recitation = (application as MawaqeetApplication).recitation
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, recitation.sessionPlayer).setSessionActivity(open).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    // Swiping the app away while paused ends recitation; while playing it carries on.
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady) stopSelf()
    }

    override fun onDestroy() {
        // The player stays with Recitation, which may play again later.
        session?.release()
        session = null
        super.onDestroy()
    }
}
