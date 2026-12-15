package app.mawaqeet.quran

import android.content.Context
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import app.mawaqeet.MainActivity
import app.mawaqeet.R

/**
 * «تابع القراءة» on the launcher (long-press the app icon): opens the Quran tab on the Last Read Page. It is added the
 * first time the reader opens the Mushaf, so it never shows for someone who doesn't read here.
 */
object ContinueReadingShortcut {
    const val ID = "continue-reading"

    @Volatile
    private var published = false

    fun publish(context: Context) {
        if (published) return
        published = true
        val shortcut = ShortcutInfoCompat.Builder(context, ID)
            .setShortLabel(context.getString(R.string.shortcut_continue_reading))
            .setLongLabel(context.getString(R.string.shortcut_continue_reading_long))
            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_quran))
            .setIntent(MainActivity.openIntent(context, MainActivity.Opens.QURAN).setAction(android.content.Intent.ACTION_VIEW))
            .build()
        runCatching { ShortcutManagerCompat.pushDynamicShortcut(context, shortcut) }
    }
}
