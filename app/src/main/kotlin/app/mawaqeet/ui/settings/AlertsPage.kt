package app.mawaqeet.ui.settings

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.mawaqeet.ui.components.Card
import app.mawaqeet.ui.components.NavRow
import app.mawaqeet.ui.components.RowDivider
import app.mawaqeet.ui.components.RowText
import app.mawaqeet.ui.components.SectionTitle
import app.mawaqeet.ui.components.SwitchRow
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.ui.semantics.stateDescription
import android.media.AudioManager
import kotlin.math.roundToInt
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.mawaqeet.R
import app.mawaqeet.alerts.AdhanPreview
import app.mawaqeet.alerts.AdhanLevel
import app.mawaqeet.alerts.AdhanSounds
import app.mawaqeet.alerts.CustomAdhanFiles
import app.mawaqeet.core.AdhanRecording
import app.mawaqeet.core.AdhanSoundChoice
import app.mawaqeet.core.AdhanVolume
import app.mawaqeet.core.AlertSettings
import app.mawaqeet.core.AlertSound
import app.mawaqeet.core.Prayer
import app.mawaqeet.core.PrayerAlertSettings
import app.mawaqeet.alerts.SilenceLog
import app.mawaqeet.core.PrayerSilence
import app.mawaqeet.core.AdhkarReminder
import app.mawaqeet.core.AdhkarSetId
import app.mawaqeet.core.DhikrHours
import app.mawaqeet.core.DhikrReminder
import app.mawaqeet.core.RamadanSettings
import app.mawaqeet.core.SuhoorReminder
import app.mawaqeet.core.DuhaReminder
import app.mawaqeet.core.QiyamStyle
import app.mawaqeet.core.FastReminders
import app.mawaqeet.core.SunnahPrayerReminders
import app.mawaqeet.core.SunnahFast
import app.mawaqeet.core.SilenceMode
import app.mawaqeet.ui.components.Segment
import app.mawaqeet.ui.components.SegmentedChoice
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextAlign
import app.mawaqeet.ui.LocalDisplayFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lead times offered for a Prayer Reminder; the core rejects anything below [PrayerAlertSettings.MIN_REMINDER_MINUTES]. */
private val REMINDER_MINUTES = listOf(10, 15, 20, 30, 45, 60)

/**
 * Settings → Alerts & adhan: the All alerts master switch, then one row per Prayer with its Adhan Alert switch (the row opens the Prayer's own page), how
 * the Worship Reminders, how alerts behave (alarm-clock mode, play on silent, vibration), the adhan's volume (alarm or media), then the Custom
 * Adhan files.
 */
@Composable
internal fun AlertsPage(alerts: AlertSettings, actions: SettingsActions, onOpenPrayer: (Prayer) -> Unit) {
    // The master switch. Off, nothing below applies, so it is hidden until alerts are turned back on.
    Card {
        SwitchRow(
            title = stringResource(R.string.alerts_all),
            description = stringResource(if (alerts.enabled) R.string.alerts_all_on_description else R.string.alerts_all_off_description),
            checked = alerts.enabled,
            onChange = actions::setAlertsEnabled,
        )
    }
    PrayerSilenceRows(alerts, actions)
    // Whether Prayer Silence is on now or not: someone turns it off when the sound did not come back, and the log of
    // that time is what they would send.
    SilenceLogRow()
    if (!alerts.enabled) {
        // Today's Ramadan card uses Imsak whatever the alerts: it stays editable with the master switch off (#91).
        RamadanRows(alerts.ramadan, actions, reminders = false)
        return
    }
    SectionTitle(stringResource(R.string.alerts_each_prayer))
    Card {
        Prayer.entries.forEachIndexed { index, prayer ->
            if (index > 0) RowDivider()
            val alert = alerts.of(prayer)
            PrayerAlertRow(
                name = stringResource(prayer.nameRes),
                summary = summary(prayer, alert),
                on = alert.adhanAlert,
                onToggle = { on -> actions.updatePrayerAlert(prayer) { it.copy(adhanAlert = on) } },
                onOpen = { onOpenPrayer(prayer) },
            )
        }
    }
    WorshipReminderRows(alerts, actions)
    SectionTitle(stringResource(R.string.alerts_behaviour))
    Card {
        SwitchRow(
            title = stringResource(R.string.alerts_alarm_clock),
            description = stringResource(R.string.alerts_alarm_clock_description),
            checked = alerts.alarmClockMode,
            onChange = actions::setAlarmClockMode,
        )
        if (alerts.alarmClockMode) LockScreenPermissionRow(actions)
        RowDivider()
        TryAlertRow(actions)
        RowDivider()
        SwitchRow(
            title = stringResource(R.string.alerts_play_on_silent),
            description = stringResource(R.string.alerts_play_on_silent_description),
            checked = alerts.playOnSilent,
            onChange = actions::setPlayOnSilent,
        )
        RowDivider()
        SwitchRow(
            title = stringResource(R.string.alerts_vibration),
            description = "",
            checked = alerts.vibration,
            onChange = actions::setVibration,
        )
    }
    AdhanVolumeRows(alerts, actions)
    CustomAdhanRows(alerts, actions)
}

/**
 * «الصامت وقت الصلاة» (#61), shown whatever the master switch says. The switch reads on only while Prayer Silence is
 * turned on AND Do Not Disturb access is granted (checked on every resume). Turning it on without access first explains
 * why (a dialog), then opens the system page; the choice is stored only when the user comes back with access given.
 * Refused (or revoked later), the switch stays off and a Grant row explains why and asks again.
 */
@Composable
private fun PrayerSilenceRows(alerts: AlertSettings, actions: SettingsActions) {
    var access by remember { mutableStateOf(actions.hasDoNotDisturbAccess()) }
    // Sent to the system page to turn Prayer Silence on: stored on if the user comes back with access.
    var asking by rememberSaveable { mutableStateOf(false) }
    var refused by rememberSaveable { mutableStateOf(false) }
    var explaining by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        access = actions.hasDoNotDisturbAccess()
        if (asking) {
            asking = false
            if (access) actions.setPrayerSilenceEnabled(true) else refused = true
        }
        onPauseOrDispose { }
    }
    fun askForAccess() {
        asking = true
        actions.openDoNotDisturbAccess()
    }
    if (explaining) {
        AlertDialog(
            onDismissRequest = { explaining = false },
            title = { Text(stringResource(R.string.prayer_silence_access_title)) },
            text = { Text(stringResource(R.string.prayer_silence_access_explanation)) },
            confirmButton = {
                TextButton(onClick = { explaining = false; askForAccess() }) {
                    Text(stringResource(R.string.prayer_silence_access_continue))
                }
            },
            dismissButton = {
                TextButton(onClick = { explaining = false }) { Text(stringResource(R.string.not_now)) }
            },
        )
    }
    val wanted = alerts.prayerSilence.enabled
    Card {
        SwitchRow(
            title = stringResource(R.string.prayer_silence),
            description = stringResource(R.string.prayer_silence_description),
            checked = wanted && access,
            onChange = { on ->
                when {
                    !on -> actions.setPrayerSilenceEnabled(false)
                    access -> actions.setPrayerSilenceEnabled(true)
                    else -> explaining = true
                }
            },
        )
        if ((wanted || refused) && !access) {
            RowDivider()
            NavRow(
                stringResource(R.string.prayer_silence_access),
                stringResource(R.string.prayer_silence_access_summary),
                icon = R.drawable.ic_warning,
                trailing = { Text(stringResource(R.string.grant_button), color = MaterialTheme.colorScheme.primary) },
                onClick = { askForAccess() },
            )
        }
        if (wanted && access) {
            RowDivider()
            val mode = alerts.prayerSilence.mode
            SegmentedChoice(
                listOf(
                    Segment(stringResource(R.string.prayer_silence_mode_silent), mode == SilenceMode.SILENT) {
                        actions.setPrayerSilenceMode(SilenceMode.SILENT)
                    },
                    Segment(stringResource(R.string.prayer_silence_mode_vibrate), mode == SilenceMode.VIBRATE) {
                        actions.setPrayerSilenceMode(SilenceMode.VIBRATE)
                    },
                ),
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
    if (!wanted || !access) return
    val silence = alerts.prayerSilence
    SectionTitle(stringResource(R.string.prayer_silence_prayers))
    Card {
        Prayer.entries.forEachIndexed { index, prayer ->
            if (index > 0) RowDivider()
            SwitchRow(stringResource(prayer.nameRes), "", silence.isOn(prayer)) { on -> actions.setPrayerSilencePrayer(prayer, on) }
        }
    }
    Card {
        SilenceDurationRow(
            title = stringResource(R.string.prayer_silence_duration),
            summary = stringResource(R.string.prayer_silence_duration_summary),
            minutes = silence.minutes,
            range = PrayerSilence.MINUTES_RANGE,
            shorter = R.string.prayer_silence_shorter,
            longer = R.string.prayer_silence_longer,
        ) { step -> actions.stepPrayerSilenceMinutes(jumuah = false, step = step) }
        RowDivider()
        SilenceDurationRow(
            title = stringResource(R.string.prayer_silence_jumuah),
            summary = stringResource(R.string.prayer_silence_jumuah_summary),
            minutes = silence.jumuahMinutes,
            range = PrayerSilence.JUMUAH_MINUTES_RANGE,
            shorter = R.string.prayer_silence_jumuah_shorter,
            longer = R.string.prayer_silence_jumuah_longer,
        ) { step -> actions.stepPrayerSilenceMinutes(jumuah = true, step = step) }
    }
}

/** «نسخ سجل الصامت»: what Prayer Silence did lately, copied for a report when the sound did not come back. */
@Composable
private fun SilenceLogRow() {
    val context = LocalContext.current
    // Nothing logged yet (Prayer Silence never ran), nothing to copy.
    if (remember { SilenceLog.read(context).isBlank() }) return
    val copied = stringResource(R.string.prayer_silence_log_copied)
    Card {
        NavRow(stringResource(R.string.prayer_silence_log), stringResource(R.string.prayer_silence_log_summary)) {
            // The phone and its Android version first: what the phone does around silencing differs by maker.
            val phone = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})"
            val text = phone + "\n" + SilenceLog.read(context).ifEmpty { "-" }
            context.getSystemService(android.content.ClipboardManager::class.java)
                .setPrimaryClip(android.content.ClipData.newPlainText("Mawaqeet silence log", text))
            android.widget.Toast.makeText(context, copied, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}

/**
 * «تذكيرات العبادة» (#63): each Worship Reminder's switch, all off by default, with its choices once it is on. Shown
 * only with the master switch on, since none is planned without it.
 */
@Composable
private fun WorshipReminderRows(alerts: AlertSettings, actions: SettingsActions) {
    val dhikr = alerts.worshipReminders.dhikr
    SectionTitle(stringResource(R.string.worship_reminders))
    Card {
        val format = LocalDisplayFormatter.current
        SwitchRow(
            title = stringResource(R.string.dhikr_reminder),
            description = dhikr.hours?.let {
                stringResource(R.string.dhikr_reminder_description_hours, format.hourOfDay(it.startHour), format.hourOfDay(it.endHour))
            } ?: stringResource(R.string.dhikr_reminder_description),
            checked = dhikr.enabled,
            onChange = actions::setDhikrReminder,
        )
        if (dhikr.enabled) {
            RowDivider()
            SwitchRow(
                title = stringResource(R.string.dhikr_sound),
                description = stringResource(R.string.dhikr_sound_description),
                checked = dhikr.sound,
                onChange = actions::setDhikrSound,
            )
            RowDivider()
            val labels = mapOf(1 to R.string.dhikr_every_1, 2 to R.string.dhikr_every_2, 3 to R.string.dhikr_every_3)
            SegmentedChoice(
                DhikrReminder.INTERVAL_HOURS.map { hours ->
                    Segment(stringResource(labels.getValue(hours)), dhikr.intervalHours == hours) { actions.setDhikrInterval(hours) }
                },
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
            RowDivider()
            DhikrHoursRows(dhikr.hours, actions)
        }
        RowDivider()
        SwitchRow(
            title = stringResource(R.string.kahf_reminder),
            description = stringResource(R.string.kahf_reminder_description),
            checked = alerts.worshipReminders.kahf.enabled,
            onChange = actions::setKahfReminder,
        )
        RowDivider()
        AdhkarReminderRows(AdhkarSetId.MORNING, alerts.worshipReminders.morningAdhkar, actions)
        RowDivider()
        AdhkarReminderRows(AdhkarSetId.EVENING, alerts.worshipReminders.eveningAdhkar, actions)
    }
    SunnahPrayerRows(alerts.worshipReminders.sunnahPrayers, actions)
    FastReminderRows(alerts.worshipReminders.fasts, actions)
    RamadanRows(alerts.ramadan, actions, reminders = true)
}

/** The hours a new choice of «ساعات أختارها» starts from: 9 AM to 9 PM. */
private val DEFAULT_DHIKR_HOURS = DhikrHours(9, 21)

/**
 * «ساعات التذكير» of the dhikr reminder: «من الشروق إلى العشاء» (the default) or «ساعات أختارها», which shows a «من»
 * and an «إلى» row, each opening a list of the 24 hours. An end before the start runs past midnight.
 */
@Composable
private fun DhikrHoursRows(hours: DhikrHours?, actions: SettingsActions) {
    val format = LocalDisplayFormatter.current
    Text(
        stringResource(R.string.dhikr_hours),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
    )
    SegmentedChoice(
        listOf(
            Segment(stringResource(R.string.dhikr_hours_sun), hours == null) { actions.setDhikrHours(null) },
            Segment(stringResource(R.string.dhikr_hours_custom), hours != null) { if (hours == null) actions.setDhikrHours(DEFAULT_DHIKR_HOURS) },
        ),
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
    if (hours == null) return
    var picking by remember { mutableStateOf<Boolean?>(null) } // true: the start hour, false: the end hour
    SettingRow(stringResource(R.string.dhikr_hours_from), format.hourOfDay(hours.startHour)) { picking = true }
    SettingRow(stringResource(R.string.dhikr_hours_to), format.hourOfDay(hours.endHour)) { picking = false }
    if (hours.endHour < hours.startHour) {
        Text(
            stringResource(R.string.dhikr_hours_overnight),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        )
    }
    val start = picking ?: return
    val current = if (start) hours.startHour else hours.endHour
    val other = if (start) hours.endHour else hours.startHour
    AlertDialog(
        onDismissRequest = { picking = null },
        title = { Text(stringResource(if (start) R.string.dhikr_hours_from else R.string.dhikr_hours_to)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                // The other end's hour is left out: the start and end hour always differ.
                (0..23).filter { it != other }.forEach { hour ->
                    ChoiceRow(format.hourOfDay(hour), "", selected = hour == current) {
                        picking = null
                        actions.setDhikrHours(if (start) DhikrHours(hour, other) else DhikrHours(other, hour))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { picking = null }) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * «السنن» under «تذكيرات العبادة» (#96): «صلاة الضحى» (its minutes after Sunrise once on) and «قيام الليل», each off
 * by default. Shown with the other Worship Reminders, only while the master switch is on.
 */
@Composable
private fun SunnahPrayerRows(sunnah: SunnahPrayerReminders, actions: SettingsActions) {
    val format = LocalDisplayFormatter.current
    SectionTitle(stringResource(R.string.sunnah_prayer_reminders))
    Card {
        SwitchRow(
            title = stringResource(R.string.duha_reminder),
            description = stringResource(R.string.duha_reminder_description, format.number(sunnah.duha.minutes)),
            checked = sunnah.duha.enabled,
            onChange = actions::setDuhaReminder,
        )
        if (sunnah.duha.enabled) {
            RowDivider()
            // Five choices side by side: the numbers alone, the description says they are minutes after Sunrise.
            SegmentedChoice(
                DuhaReminder.MINUTES.map { minutes ->
                    Segment(format.number(minutes), sunnah.duha.minutes == minutes) { actions.setDuhaReminderMinutes(minutes) }
                },
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        RowDivider()
        SwitchRow(
            title = stringResource(R.string.qiyam_reminder),
            description = stringResource(R.string.qiyam_reminder_description),
            checked = sunnah.qiyam.enabled,
            onChange = actions::setQiyamReminder,
        )
        if (sunnah.qiyam.enabled) {
            RowDivider()
            // «إشعار» or «منبّه» (#97); the alarm's description says what it does, and that it is never the adhan.
            SegmentedChoice(
                listOf(QiyamStyle.NOTIFICATION to R.string.qiyam_style_notification, QiyamStyle.ALARM to R.string.qiyam_style_alarm)
                    .map { (style, label) -> Segment(stringResource(label), sunnah.qiyam.style == style) { actions.setQiyamStyle(style) } },
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
            if (sunnah.qiyam.style == QiyamStyle.ALARM) {
                Text(
                    stringResource(R.string.qiyam_style_alarm_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                )
                // Without it the alarm arrives as a notification only.
                LockScreenPermissionRow(actions)
            }
        }
    }
}

/** Each Sunnah Fast's switch title and description, in the order Settings lists them. */
private val FAST_REMINDER_ROWS = listOf(
    SunnahFast.MONDAY_THURSDAY to (R.string.fast_switch_monday_thursday to R.string.fast_switch_monday_thursday_description),
    SunnahFast.WHITE_DAYS to (R.string.fast_switch_white_days to R.string.fast_switch_white_days_description),
    SunnahFast.ARAFAH to (R.string.fast_switch_arafah to R.string.fast_switch_arafah_description),
    SunnahFast.ASHURA to (R.string.fast_switch_ashura to R.string.fast_switch_ashura_description),
    SunnahFast.SIX_OF_SHAWWAL to (R.string.fast_switch_six_of_shawwal to R.string.fast_switch_six_of_shawwal_description),
)

/**
 * «صيام السنة» under «تذكيرات العبادة» (#95): one switch per Sunnah Fast, all off by default, each a reminder the night
 * before, half an hour after Isha. Shown with the other Worship Reminders, only while the master switch is on.
 */
@Composable
private fun FastReminderRows(fasts: FastReminders, actions: SettingsActions) {
    SectionTitle(stringResource(R.string.fast_reminders))
    Text(
        stringResource(R.string.fast_reminders_description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 6.dp),
    )
    Card {
        FAST_REMINDER_ROWS.forEachIndexed { index, (fast, text) ->
            if (index > 0) RowDivider()
            SwitchRow(
                title = stringResource(text.first),
                description = stringResource(text.second),
                checked = fasts.isOn(fast),
                onChange = { on -> actions.setFastReminder(fast, on) },
            )
        }
    }
}

/**
 * «رمضان» under «تذكيرات العبادة»: with [reminders], the suhoor reminder and the Imsak alert (#91), each off by
 * default, shown with the other Worship Reminders only while the master switch is on; then how many minutes before Fajr
 * Imsak comes (#90), which Today's Ramadan card uses, so it is shown with the master switch off too.
 */
@Composable
private fun RamadanRows(ramadan: RamadanSettings, actions: SettingsActions, reminders: Boolean) {
    val format = LocalDisplayFormatter.current
    SectionTitle(stringResource(R.string.ramadan))
    Card {
        if (reminders) {
            val suhoor = ramadan.suhoorReminder
            SwitchRow(
                title = stringResource(R.string.suhoor_reminder),
                description = stringResource(R.string.suhoor_reminder_description, format.number(suhoor.minutes)),
                checked = suhoor.enabled,
                onChange = actions::setSuhoorReminder,
            )
            if (suhoor.enabled) {
                RowDivider()
                SegmentedChoice(
                    SuhoorReminder.MINUTES.map { minutes ->
                        Segment(stringResource(R.string.adhkar_reminder_minutes, format.number(minutes)), suhoor.minutes == minutes) {
                            actions.setSuhoorReminderMinutes(minutes)
                        }
                    },
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            RowDivider()
            SwitchRow(
                title = stringResource(R.string.imsak_alert),
                description = stringResource(R.string.imsak_alert_description),
                checked = ramadan.imsakAlert,
                onChange = actions::setImsakAlert,
            )
            RowDivider()
        }
        SilenceDurationRow(
            title = stringResource(R.string.ramadan_imsak),
            summary = stringResource(R.string.ramadan_imsak_summary),
            minutes = ramadan.imsakMinutes,
            range = RamadanSettings.IMSAK_MINUTES_RANGE,
            shorter = R.string.ramadan_imsak_closer,
            longer = R.string.ramadan_imsak_earlier,
            step = RamadanSettings.IMSAK_MINUTES_STEP,
        ) { step -> actions.stepImsakMinutes(step) }
    }
}

/** «أذكار الصباح» or «أذكار المساء» (#75): its switch, then its minutes after Fajr or Asr once it is on. */
@Composable
private fun AdhkarReminderRows(set: AdhkarSetId, reminder: AdhkarReminder, actions: SettingsActions) {
    val format = LocalDisplayFormatter.current
    val (title, description) = when (set) {
        AdhkarSetId.EVENING -> R.string.adhkar_evening to R.string.adhkar_evening_reminder_description
        else -> R.string.adhkar_morning to R.string.adhkar_morning_reminder_description
    }
    SwitchRow(
        title = stringResource(title),
        description = stringResource(description, format.number(reminder.minutes)),
        checked = reminder.enabled,
        onChange = { actions.setAdhkarReminder(set, it) },
    )
    if (reminder.enabled) {
        RowDivider()
        SegmentedChoice(
            AdhkarReminder.MINUTES.map { minutes ->
                Segment(stringResource(R.string.adhkar_reminder_minutes, format.number(minutes)), reminder.minutes == minutes) {
                    actions.setAdhkarReminderMinutes(set, minutes)
                }
            },
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

/** A duration in minutes (a Silence Window's, Imsak's): its title and summary, then −, the minutes and +, [step] per tap. */
@Composable
private fun SilenceDurationRow(
    title: String,
    summary: String,
    minutes: Int,
    range: IntRange,
    @StringRes shorter: Int,
    @StringRes longer: Int,
    step: Int = PrayerSilence.MINUTES_STEP,
    onStep: (Int) -> Unit,
) {
    val format = LocalDisplayFormatter.current
    val stepText = format.number(step)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        RowText(title, summary)
        StepButton(R.drawable.ic_minus, stringResource(shorter, stepText), enabled = minutes > range.first) { onStep(-1) }
        Text(
            pluralStringResource(R.plurals.prayer_silence_minutes, minutes, format.number(minutes)),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 80.dp),
        )
        StepButton(R.drawable.ic_plus, stringResource(longer, stepText), enabled = minutes < range.last) { onStep(+1) }
    }
}

/**
 * Adhan volume: whether the adhan follows the alarm volume or the media volume, a slider that sets that volume right
 * here (it is the phone's own volume, so it also changes alarms or media) and records it as the adhan's level
 * ([AdhanLevel]: the adhan plays at it even if the phone's volume moves later), and a button to hear the Short Adhan.
 */
@Composable
private fun AdhanVolumeRows(alerts: AlertSettings, actions: SettingsActions) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val volume = alerts.adhanVolume
    val stream = AdhanSounds.stream(volume)
    val max = remember(stream) { audio.getStreamMaxVolume(stream).coerceAtLeast(1) }
    val min = remember(stream) { if (android.os.Build.VERSION.SDK_INT >= 28) audio.getStreamMinVolume(stream) else 0 }
    val adhanLevel = remember { AdhanLevel(context) }
    // The adhan's own level once chosen (the player applies it while it plays), else the phone's volume now.
    fun current() = (adhanLevel.index(audio, volume) ?: audio.getStreamVolume(stream)).toFloat()
    var level by remember(stream) { mutableStateOf(current()) }
    LifecycleResumeEffect(stream) {
        level = current()
        onPauseOrDispose { }
    }
    val preview = remember { AdhanPreview(context) }
    var playing by remember { mutableStateOf(false) }
    DisposableEffect(preview) { onDispose { preview.stop() } }
    LaunchedEffect(volume) {
        preview.stop()
        playing = false
    }

    SectionTitle(stringResource(R.string.alerts_volume))
    Card {
        Column(Modifier.selectableGroup()) {
            ChoiceRow(
                stringResource(R.string.alerts_volume_alarm),
                stringResource(R.string.alerts_volume_alarm_description),
                volume == AdhanVolume.ALARM,
            ) { actions.setAdhanVolume(AdhanVolume.ALARM) }
            ChoiceRow(
                stringResource(R.string.alerts_volume_media),
                stringResource(R.string.alerts_volume_media_description),
                volume == AdhanVolume.MEDIA,
            ) { actions.setAdhanVolume(AdhanVolume.MEDIA) }
        }
        RowDivider()
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            val percent = ((level - min) / (max - min).coerceAtLeast(1) * 100).roundToInt().coerceIn(0, 100)
            val label = stringResource(R.string.alerts_volume_level_value, LocalDisplayFormatter.current.number(percent))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (volume == AdhanVolume.ALARM) R.string.alerts_volume_level_alarm else R.string.alerts_volume_level_media),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = level,
                onValueChange = { new ->
                    level = new.roundToInt().toFloat()
                    // Do Not Disturb can forbid changing a stream's volume: keep what the phone allows.
                    runCatching { audio.setStreamVolume(stream, level.toInt(), 0) }
                },
                onValueChangeFinished = {
                    level = audio.getStreamVolume(stream).toFloat()
                    adhanLevel.setIndex(audio, volume, level.toInt())
                },
                valueRange = min.toFloat()..max.toFloat(),
                steps = (max - min - 1).coerceAtLeast(0),
                modifier = Modifier.semantics { stateDescription = label },
            )
            Text(
                stringResource(R.string.alerts_volume_level_kept),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
                onClick = {
                    if (playing) {
                        preview.stop()
                        playing = false
                    } else {
                        playing = true
                        val sound = AlertSound.of(AdhanRecording.SHORT, alerts)
                        preview.play(AdhanSounds.uri(context, sound), volume) { playing = false }
                    }
                },
            ) {
                Text(stringResource(if (playing) R.string.alerts_custom_preview_stop else R.string.alerts_volume_test))
            }
        }
    }
}

/** A Prayer's row: tapping its name opens the Prayer's page; the switch beside it turns its Adhan Alert on or off. */
@Composable
private fun PrayerAlertRow(name: String, summary: String, on: Boolean, onToggle: (Boolean) -> Unit, onOpen: () -> Unit) {
    val switchLabel = stringResource(R.string.alerts_adhan_alert_of, name)
    Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clickable(role = Role.Button, onClick = onOpen)
                .heightIn(min = 60.dp)
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RowText(name, summary)
            Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(16.dp))
        }
        Switch(
            checked = on,
            onCheckedChange = onToggle,
            modifier = Modifier.semantics { contentDescription = switchLabel },
        )
    }
}

/** One Prayer's alerts on their own page: the Adhan Alert and its sound, then the Prayer Reminder and its lead time. */
@Composable
internal fun PrayerAlertPage(
    prayer: Prayer,
    alert: PrayerAlertSettings,
    /** Recordings replaced by a Custom Adhan: their choice names no reciter. */
    customised: Set<AdhanRecording> = emptySet(),
    onChange: ((PrayerAlertSettings) -> PrayerAlertSettings) -> Unit,
) {
    Card {
        SwitchRow(stringResource(R.string.alerts_adhan_alert), "", alert.adhanAlert) { on -> onChange { it.copy(adhanAlert = on) } }
    }
    if (alert.adhanAlert) {
        SectionTitle(stringResource(R.string.alerts_sound))
        Card {
            Column(Modifier.selectableGroup()) {
                AdhanSoundChoice.entries.forEach { sound ->
                    ChoiceRow(stringResource(soundLabel(prayer, sound)), soundReciter(prayer, sound, customised)?.let { stringResource(it) } ?: "", sound == alert.sound) { onChange { it.copy(sound = sound) } }
                }
            }
        }
    }
    Card {
        SwitchRow(stringResource(R.string.alerts_reminder), stringResource(R.string.alerts_reminder_description), alert.reminder) { on ->
            onChange { it.copy(reminder = on) }
        }
        if (alert.reminder) {
            RowDivider()
            Column(Modifier.selectableGroup()) {
                REMINDER_MINUTES.forEach { minutes ->
                    ChoiceRow(minutesLabel(minutes), "", minutes == alert.reminderMinutes) {
                        onChange { it.copy(reminderMinutes = minutes) }
                    }
                }
            }
        }
    }
}

@Composable
private fun summary(prayer: Prayer, alert: PrayerAlertSettings): String {
    val adhan = if (alert.adhanAlert) stringResource(soundLabel(prayer, alert.sound)) else stringResource(R.string.alerts_adhan_off)
    return if (alert.reminder) stringResource(R.string.alerts_summary_with_reminder, adhan, minutesLabel(alert.reminderMinutes)) else adhan
}

@Composable
private fun minutesLabel(minutes: Int): String =
    stringResource(R.string.alerts_reminder_minutes, LocalDisplayFormatter.current.number(minutes))

@StringRes
private fun soundLabel(prayer: Prayer, sound: AdhanSoundChoice): Int = when (sound) {
    AdhanSoundChoice.SHORT -> R.string.alerts_sound_short
    AdhanSoundChoice.FULL -> if (prayer == Prayer.FAJR) R.string.alerts_sound_full_fajr else R.string.alerts_sound_full
    AdhanSoundChoice.SILENT -> R.string.alerts_sound_silent
}

/** Who recites the bundled recording [sound] plays for [prayer]; null for silence or a [customised] recording. */
@StringRes
private fun soundReciter(prayer: Prayer, sound: AdhanSoundChoice, customised: Set<AdhanRecording>): Int? =
    if (AdhanRecording.of(prayer, sound) in customised) null else when (sound) {
    AdhanSoundChoice.SHORT -> R.string.alerts_reciter_short
    AdhanSoundChoice.FULL -> if (prayer == Prayer.FAJR) R.string.alerts_reciter_fajr else R.string.alerts_reciter_full
    AdhanSoundChoice.SILENT -> null
}

/**
 * Custom Adhan (#28): one row per [AdhanRecording], each chosen, previewed and cleared on its own. The Full Adhan's
 * never changes Fajr, which keeps its own adhan with «الصلاة خير من النوم» unless a Custom Adhan is chosen for Fajr.
 */
@Composable
private fun CustomAdhanRows(alerts: AlertSettings, actions: SettingsActions) {
    val context = LocalContext.current
    var editing by rememberSaveable { mutableStateOf<AdhanRecording?>(null) }
    // Each chosen file's name, or null once it can't be read; checked again on every resume (it may be deleted meanwhile).
    var names by remember { mutableStateOf<Map<AdhanRecording, String?>>(emptyMap()) }
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumes++
        onPauseOrDispose { }
    }
    LaunchedEffect(alerts.customAdhans, resumes) {
        names = withContext(Dispatchers.IO) {
            alerts.customAdhans.mapValues { (_, reference) -> CustomAdhanFiles.readableName(context, reference) }
        }
    }
    fun state(recording: AdhanRecording): CustomAdhanState {
        val reference = alerts.customAdhan(recording)
        val checked = reference != null && recording in names
        return CustomAdhanState(reference, names[recording], unreadable = checked && names[recording] == null)
    }

    SectionTitle(stringResource(R.string.alerts_custom_adhan))
    Text(
        stringResource(R.string.alerts_custom_adhan_description),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 6.dp),
    )
    Card {
        AdhanRecording.entries.forEachIndexed { index, recording ->
            if (index > 0) RowDivider()
            val current = state(recording)
            NavRow(
                title = stringResource(recording.labelRes),
                summary = current.summary(),
                onClick = { editing = recording },
            )
            if (current.unreadable) Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { UnreadableNotice() }
        }
        RowDivider()
        val openDownloads = rememberOpenAdhanDownloads()
        NavRow(
            title = stringResource(R.string.alerts_custom_download),
            summary = stringResource(R.string.alerts_custom_download_description),
            onClick = openDownloads,
        )
    }
    editing?.let { recording ->
        CustomAdhanDialog(recording, state(recording), alerts.adhanVolume, actions, onDismiss = { editing = null })
    }
}

/** Islamweb's free adhan collection, where people download a recording to choose as their Custom Adhan. */
internal const val ADHAN_DOWNLOADS_URL =
    "https://audio.islamweb.net/audio/adhan/%D9%85%D8%AE%D8%AA%D8%A7%D8%B1%D8%A7%D8%AA-%D9%85%D9%86-%D8%A7%D9%84%D8%A3%D8%B0%D8%A7%D9%86"

/** Opens [ADHAN_DOWNLOADS_URL] in the browser; does nothing on a phone with no browser. */
@Composable
private fun rememberOpenAdhanDownloads(): () -> Unit {
    val uriHandler = LocalUriHandler.current
    return remember(uriHandler) { { runCatching { uriHandler.openUri(ADHAN_DOWNLOADS_URL) }; Unit } }
}

/** A recording's Custom Adhan as Settings shows it: [name] is null until checked, or when [unreadable]. */
private data class CustomAdhanState(val reference: String?, val name: String?, val unreadable: Boolean)

@Composable
private fun CustomAdhanState.summary(): String = when {
    reference == null -> stringResource(R.string.alerts_custom_bundled)
    name != null -> name
    unreadable -> stringResource(R.string.alerts_custom_bundled)
    else -> stringResource(R.string.alerts_custom_chosen)
}

@Composable
private fun UnreadableNotice() {
    Text(
        stringResource(R.string.alerts_custom_unreadable),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
}

@Composable
private fun CustomAdhanDialog(
    recording: AdhanRecording,
    current: CustomAdhanState,
    volume: AdhanVolume,
    actions: SettingsActions,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val preview = remember { AdhanPreview(context) }
    var playing by remember { mutableStateOf(false) }
    DisposableEffect(preview) { onDispose { preview.stop() } }
    fun stopPreview() {
        preview.stop()
        playing = false
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            stopPreview()
            actions.setCustomAdhan(recording, uri)
        }
    }
    // What the Adhan Alert would play now: the chosen file, or the bundled recording when none is chosen or it's unreadable.
    val previewUri = current.reference?.takeIf { !current.unreadable }?.let(Uri::parse)
        ?: AdhanSounds.bundled(context, AlertSound.bundled(recording))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(recording.labelRes)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (recording == AdhanRecording.FULL) Text(
                    stringResource(R.string.alerts_custom_full_not_fajr),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(current.summary(), style = MaterialTheme.typography.bodyLarge)
                if (current.unreadable) UnreadableNotice()
                TextButton(onClick = { picker.launch(CustomAdhanFiles.MIME_TYPES) }) {
                    Text(stringResource(R.string.alerts_custom_choose))
                }
                val openDownloads = rememberOpenAdhanDownloads()
                TextButton(onClick = { stopPreview(); openDownloads() }) {
                    Text(stringResource(R.string.alerts_custom_download))
                }
                TextButton(
                    onClick = {
                        if (playing) {
                            stopPreview()
                        } else {
                            playing = true
                            preview.play(previewUri, volume) { playing = false }
                        }
                    },
                ) {
                    Text(stringResource(if (playing) R.string.alerts_custom_preview_stop else R.string.alerts_custom_preview))
                }
                if (current.reference != null) TextButton(
                    onClick = {
                        stopPreview()
                        actions.setCustomAdhan(recording, null)
                    },
                ) {
                    Text(stringResource(R.string.alerts_custom_clear))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } },
    )
}

@get:StringRes
private val AdhanRecording.labelRes: Int
    get() = when (this) {
        AdhanRecording.SHORT -> R.string.alerts_sound_short
        AdhanRecording.FULL -> R.string.alerts_custom_full
        AdhanRecording.FAJR_FULL -> R.string.alerts_custom_fajr_full
    }

@get:StringRes
internal val Prayer.nameRes: Int
    get() = when (this) {
        Prayer.FAJR -> R.string.prayer_fajr
        Prayer.DHUHR -> R.string.prayer_dhuhr
        Prayer.ASR -> R.string.prayer_asr
        Prayer.MAGHRIB -> R.string.prayer_maghrib
        Prayer.ISHA -> R.string.prayer_isha
    }

/**
 * In alarm-clock mode on Android 14+, where the user can stop an app showing over the lock screen: a row to allow it,
 * shown only while it's off. Checked again each time the page comes back.
 */
@Composable
private fun LockScreenPermissionRow(actions: SettingsActions) {
    var allowed by remember { mutableStateOf(actions.canShowOverLockScreen()) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) allowed = actions.canShowOverLockScreen()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    if (allowed) return
    RowDivider()
    NavRow(
        stringResource(R.string.alerts_lock_screen_permission),
        stringResource(R.string.alerts_lock_screen_permission_summary),
        icon = R.drawable.ic_warning,
        onClick = actions::openLockScreenPermission,
    )
}

/** Try it: an Adhan Alert for the next Prayer in 10 seconds, so the person can lock the phone and see how it arrives. */
@Composable
private fun TryAlertRow(actions: SettingsActions) {
    var state by rememberSaveable { mutableIntStateOf(0) } // 0 idle, 1 scheduled, 2 not allowed
    NavRow(
        stringResource(R.string.alerts_try),
        stringResource(
            when (state) {
                1 -> R.string.alerts_try_scheduled
                2 -> R.string.alerts_try_not_allowed
                else -> R.string.alerts_try_summary
            },
        ),
        icon = R.drawable.ic_bell,
        onClick = { state = if (actions.tryAdhanAlert()) 1 else 2 },
    )
}
