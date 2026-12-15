package app.mawaqeet

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.lifecycleScope
import app.mawaqeet.alerts.AdhanNotification
import app.mawaqeet.alerts.AlertPermissions
import app.mawaqeet.alerts.AlertRescheduler
import app.mawaqeet.alerts.AlertScheduler
import app.mawaqeet.core.AdhanRecording
import app.mawaqeet.core.AdhkarSlot
import app.mawaqeet.core.AlertSound
import app.mawaqeet.alerts.CustomAdhanFiles
import app.mawaqeet.data.RestoreOutcome
import app.mawaqeet.alerts.PrayerSilencer
import app.mawaqeet.core.AsrConvention
import app.mawaqeet.core.CalculationMethod
import app.mawaqeet.core.CityDirectory
import app.mawaqeet.core.DigitStyle
import app.mawaqeet.core.HijriCalendar
import app.mawaqeet.core.LocationChangeCheck
import app.mawaqeet.core.LocationSource
import app.mawaqeet.core.LocationUpdate
import app.mawaqeet.core.PrayerCore
import app.mawaqeet.core.SavedLocation
import app.mawaqeet.data.LocationCheckResult
import app.mawaqeet.location.DeviceLocation
import app.mawaqeet.ui.ProvideDisplayFormatter
import app.mawaqeet.ui.components.MainScaffold
import app.mawaqeet.ui.components.Tab
import app.mawaqeet.ui.home.HomeScreen
import app.mawaqeet.ui.home.ToolsRow
import app.mawaqeet.ui.quran.PagePaper
import app.mawaqeet.core.PaperColour
import app.mawaqeet.core.QuranDisplay
import app.mawaqeet.ui.quran.QuranDownloadOffer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import app.mawaqeet.ui.quran.QuranJump
import app.mawaqeet.core.VerseKey
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import app.mawaqeet.ui.quran.QuranRecitationBar
import app.mawaqeet.ui.quran.QuranRepeatSheet
import app.mawaqeet.core.Reciters
import app.mawaqeet.quran.QuranDownloads
import app.mawaqeet.ui.quran.QuranReciterSheet
import app.mawaqeet.ui.quran.ReciterChoices
import app.mawaqeet.ui.home.ContinueReading
import app.mawaqeet.quran.ContinueReadingShortcut
import app.mawaqeet.ui.quran.QuranVerseSheet
import app.mawaqeet.ui.quran.libraryStudy
import app.mawaqeet.ui.quran.StudyPacks
import app.mawaqeet.ui.quran.QuranMarksScreen
import app.mawaqeet.ui.quran.libraryMarks
import app.mawaqeet.ui.quran.QuranTextMode
import app.mawaqeet.ui.quran.libraryTextPages
import androidx.compose.ui.semantics.clearAndSetSemantics
import app.mawaqeet.ui.quran.QuranPages
import app.mawaqeet.ui.quran.QuranToolsBar
import app.mawaqeet.ui.components.LocalTabBarCover
import app.mawaqeet.ui.quran.quranPlaceLines
import app.mawaqeet.ui.quran.QuranIndexScreen
import app.mawaqeet.ui.quran.QuranSearchScreen
import app.mawaqeet.ui.quran.libraryFinder
import app.mawaqeet.ui.quran.QuranScreen
import app.mawaqeet.mosques.NearbyMosques
import app.mawaqeet.qibla.SensorHeadings
import app.mawaqeet.ui.qibla.QiblaScreen
import app.mawaqeet.ui.calendar.CalendarScreen
import app.mawaqeet.ui.fixalerts.FixAlerts
import app.mawaqeet.ui.fixalerts.FixAlertsScreen
import app.mawaqeet.ui.location.LocationScreen
import app.mawaqeet.ui.onboarding.OnboardingActions
import app.mawaqeet.ui.onboarding.OnboardingScreen
import app.mawaqeet.ui.log.PrayerLogScreen
import app.mawaqeet.ui.adhkar.AdhkarScreen
import app.mawaqeet.core.Adhkar
import app.mawaqeet.core.AdhkarCatalog
import app.mawaqeet.ui.location.locationName
import app.mawaqeet.ui.permissions.GrantScreen
import app.mawaqeet.ui.settings.SettingsActions
import app.mawaqeet.ui.settings.SettingsHub
import app.mawaqeet.ui.settings.SettingsPageScreen
import app.mawaqeet.ui.settings.SettingsRoute
import app.mawaqeet.widget.WidgetAppearance
import app.mawaqeet.widget.WidgetColors
import app.mawaqeet.ui.theme.MawaqeetTheme
import app.mawaqeet.ui.theme.SkyBackground
import app.mawaqeet.ui.theme.SkyPhase
import app.mawaqeet.ui.theme.ThemeMode
import app.mawaqeet.ui.theme.isDark
import app.mawaqeet.ui.components.TopBar
import app.mawaqeet.ui.adhkar.TasbeehHand
import app.mawaqeet.ui.settings.SettingsPage
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock

/** AppCompatActivity (not ComponentActivity) so the per-app language backport works on Android 8–12. */
class MainActivity : AppCompatActivity() {
    /** Which screen a widget tap asked for (and which Adhkar Set a reminder's tap); [OpenRequest.id] makes the same request twice still count. */
    private data class OpenRequest(val opens: Opens, val slot: AdhkarSlot? = null, val id: Long = System.nanoTime())

    private fun openRequestOf(intent: Intent?): OpenRequest? = Opens.from(intent)?.let { OpenRequest(it, adhkarSlot(intent)) }

    private var openRequest by mutableStateOf<OpenRequest?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openRequest = openRequestOf(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // A recreated activity keeps its own screen; only a fresh launch follows the widget's request.
        if (savedInstanceState == null) openRequest = openRequestOf(intent)
        val clock = Clock.systemUTC()
        val app = application as MawaqeetApplication
        val prayerLog = app.prayerLog
        val settingsStore = app.settings
        lifecycleScope.launch(Dispatchers.IO) {
            PrayerCore(settingsStore.settings.first(), clock, prayerLog).recordFirstUse()
        }
        // AppCompat knows the per-app language here (the activity is recreated on every change, and on 13+ the system
        // may change it); widgets and receivers on 8–12 read this copy. A changed value refreshes the widgets.
        val languageTags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        app.appScope.launch {
            if (settingsStore.appLanguage.first() != languageTags) settingsStore.setAppLanguage(languageTags)
        }
        setContent {
            // Null until read, so a chosen theme never flashes the phone's first.
            val themeMode by settingsStore.themeMode.collectAsState(initial = null)
            val dark = (themeMode ?: return@setContent).isDark(isSystemInDarkTheme())
            // The status and gesture bars' icons follow the app's theme, which may differ from the phone's.
            LaunchedEffect(dark) {
                val transparent = android.graphics.Color.TRANSPARENT
                val bars = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            MawaqeetTheme(darkTheme = dark) {
                // Null until the stored settings are read, so the default method's times never flash.
                val settings by settingsStore.settings.collectAsState(initial = null)
                val storedDigits by settingsStore.digitStyle.collectAsState(initial = null)
                val widgetAppearance by settingsStore.widgetAppearance.collectAsState(initial = WidgetAppearance())
                // Wrapped in a list so "not read yet" (null) differs from "no location set" (empty): no default-name flash.
                val storedLocation by remember { settingsStore.savedLocation.map { listOfNotNull(it) } }.collectAsState(initial = null)
                val onboarded by settingsStore.onboardingDone.collectAsState(initial = null)
                val fixAlertsDone by settingsStore.fixAlertsDone.collectAsState(initial = true)
                val lastBackupExport by settingsStore.lastBackupExport.collectAsState(initial = null)
                val tasbeehHand by settingsStore.tasbeehHand.collectAsState(initial = TasbeehHand.RIGHT)
                val tasbeehSound by settingsStore.tasbeehSound.collectAsState(initial = true)
                val current = settings ?: return@MawaqeetTheme
                val onboardingDone = onboarded ?: return@MawaqeetTheme
                val digits = storedDigits ?: return@MawaqeetTheme
                val savedLocation = (storedLocation ?: return@MawaqeetTheme).firstOrNull()
                // A new core whenever the settings change: Home re-queries it, so times and next Prayer follow.
                val core = remember(current) { PrayerCore(current, clock, prayerLog) }
                // The living sky follows the prayer day: its phase is re-read every minute.
                var skyNow by remember { mutableStateOf(clock.instant()) }
                LaunchedEffect(clock) {
                    while (true) {
                        delay(60_000 - skyNow.toEpochMilli() % 60_000)
                        skyNow = clock.instant()
                    }
                }
                val skyPhase = remember(core, skyNow) { SkyPhase.of(core.displayDay(), skyNow) }
                val adhkarCatalog by produceState<AdhkarCatalog?>(null) { value = withContext(Dispatchers.IO) { app.adhkarCatalog } }
                val adhkar = remember(core, adhkarCatalog) { adhkarCatalog?.let { Adhkar(it, core, app.adhkar) } }
                var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
                // The Quran tab opens with the page filling the screen; a tap on the page shows the tab bar, the next hides it.
                var quranBars by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(tab) { if (tab == Tab.QURAN) quranBars = false }
                // The Quran tab's index or search, when open ("index" / "search"), and where they last sent the reader.
                var quranPanel by rememberSaveable { mutableStateOf<String?>(null) }
                var quranJump by remember { mutableStateOf<QuranJump?>(null) }
                // The verse a long press chose: its sheet is open while it is set.
                var quranSelected by remember { mutableStateOf<app.mawaqeet.core.VerseKey?>(null) }
                // The open Settings page, over the tabs (no bottom bar); null shows the tabs.
                var settingsRoute by rememberSaveable { mutableStateOf<SettingsRoute?>(null) }
                var showLocation by rememberSaveable { mutableStateOf(false) }
                var showFixAlerts by rememberSaveable { mutableStateOf(false) }
                // The Qibla screen, opened from the Tools Row on Today (#88).
                var showQibla by rememberSaveable { mutableStateOf(false) }
                // The Hijri Calendar, opened from the Tools Row and the Hijri date on Today (#93).
                var showCalendar by rememberSaveable { mutableStateOf(false) }
                val headings = remember { SensorHeadings(this@MainActivity) }
                // The Adhkar Set an adhkar reminder's tap asked for, until the Adhkar tab opens it.
                var adhkarToOpen by remember { mutableStateOf<AdhkarSlot?>(null) }
                // A widget tap opens today's Prayer Times (Home) or the Prayer Log, from whatever screen was open.
                LaunchedEffect(openRequest) {
                    val request = openRequest ?: return@LaunchedEffect
                    showLocation = false
                    showFixAlerts = false
                    showQibla = false
                    showCalendar = false
                    settingsRoute = null
                    tab = when (request.opens) {
                        Opens.PRAYER_LOG -> Tab.LOG
                        Opens.ADHKAR -> Tab.ADHKAR
                        Opens.TODAY -> Tab.TODAY
                        Opens.QURAN -> Tab.QURAN
                    }
                    adhkarToOpen = request.slot
                    openRequest = null
                }
                val scope = rememberCoroutineScope()
                // Re-checked on every resume, so a permission revoked in system settings brings the Grant screen back.
                var permissions by remember { mutableStateOf(AlertPermissions.of(this)) }
                LifecycleResumeEffect(Unit) {
                    permissions = AlertPermissions.of(this@MainActivity)
                    onPauseOrDispose { }
                }
                var askedNotifications by rememberSaveable { mutableStateOf(false) }
                val requestNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                    permissions = AlertPermissions.of(this@MainActivity)
                }
                // Travel check: on every resume, if approximate location was granted, read it (foreground only).
                var proposedMove by remember { mutableStateOf<SavedLocation?>(null) }
                // The short note after an automatic update, e.g. «تم تحديث الموقع إلى الإسكندرية», shown on Home.
                var updatedTo by remember { mutableStateOf<SavedLocation?>(null) }
                LaunchedEffect(updatedTo) {
                    if (updatedTo != null) {
                        delay(NOTE_MS)
                        updatedTo = null
                    }
                }
                LifecycleResumeEffect(Unit) {
                    val job = lifecycleScope.launch {
                        when (val result = checkTravel(app)) {
                            is LocationCheckResult.Updated -> updatedTo = result.saved
                            is LocationCheckResult.Ask -> proposedMove = result.proposed
                            else -> Unit
                        }
                    }
                    onPauseOrDispose { job.cancel() }
                }
                val locationMaybeStale by settingsStore.locationMaybeStale.collectAsState(initial = false)
                proposedMove?.let { proposed ->
                    MoveDialog(
                        proposed,
                        onUpdate = {
                            proposedMove = null
                            lifecycleScope.launch {
                                app.locationUpdater.change(proposed)
                                updatedTo = proposed
                            }
                        },
                        onKeep = {
                            proposedMove = null
                            app.declinedMove = proposed.location
                        },
                    )
                }
                LaunchedEffect(permissions.allGranted) {
                    if (permissions.allGranted) launch(Dispatchers.IO) { AlertRescheduler.reschedule(app) }
                }
                val grantNotifications = {
                    // The system dialog once; after a refusal it may not show again, so the settings page.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotifications) {
                        askedNotifications = true
                        requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        startActivity(AlertPermissions.notificationSettingsIntent(this@MainActivity))
                    }
                }
                if (!onboardingDone) {
                    // A fresh install opens in Arabic (ADR 0002), whatever the system language; the first screen switches.
                    LaunchedEffect(Unit) {
                        if (AppCompatDelegate.getApplicationLocales().isEmpty) {
                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ar"))
                        }
                    }
                }
                    val settingsActions = remember(settingsStore) {
                        object : SettingsActions {
                            override fun setCalculationMethod(method: CalculationMethod) {
                                scope.launch { settingsStore.setCalculationMethod(method) }
                            }

                            override fun setAsrConvention(convention: AsrConvention) {
                                scope.launch { settingsStore.setAsrConvention(convention) }
                            }

                            override fun setLanguage(languageTag: String) {
                                // Recreates the activity in the new language; the tab is saved, so Settings stays open.
                                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(languageTag))
                            }

                            override fun setWidgetTransparency(percent: Int) {
                                scope.launch { settingsStore.setWidgetTransparency(percent) }
                            }

                            override fun setWidgetColors(colors: WidgetColors) {
                                scope.launch { settingsStore.setWidgetColors(colors) }
                            }

                            override fun setWidgetNextPrayerLook(on: Boolean) {
                                scope.launch { settingsStore.setWidgetNextPrayerLook(on) }
                            }

                            override fun setDigitStyle(style: DigitStyle) {
                                scope.launch { settingsStore.setDigitStyle(style) }
                            }

                            override fun setThemeMode(mode: ThemeMode) {
                                scope.launch { settingsStore.setThemeMode(mode) }
                            }

                            override fun setTasbeehHand(hand: TasbeehHand) {
                                scope.launch { settingsStore.setTasbeehHand(hand) }
                            }

                            override fun setHijriOffsetDays(days: Int) {
                                scope.launch { settingsStore.setHijriOffsetDays(days) }
                            }

                            override fun stepAdjustment(prayer: app.mawaqeet.core.Prayer, step: Int) {
                                scope.launch { settingsStore.stepAdjustment(prayer, step) }
                            }

                            override fun setHighLatitudeRule(rule: app.mawaqeet.core.HighLatitudeRule) {
                                scope.launch { settingsStore.setHighLatitudeRule(rule) }
                            }

                            override fun openLocation() {
                                showLocation = true
                            }

                            override fun openFixAlerts() {
                                showFixAlerts = true
                            }

                            override fun updatePrayerAlert(prayer: app.mawaqeet.core.Prayer, change: (app.mawaqeet.core.PrayerAlertSettings) -> app.mawaqeet.core.PrayerAlertSettings) {
                                scope.launch { settingsStore.updatePrayerAlert(prayer, change) }
                            }

                            override fun setAlertsEnabled(on: Boolean) {
                                scope.launch { settingsStore.setAlertsEnabled(on) }
                            }

                            override fun setPrayerSilenceEnabled(on: Boolean) {
                                scope.launch { settingsStore.setPrayerSilenceEnabled(on) }
                            }

                            override fun setPrayerSilenceMode(mode: app.mawaqeet.core.SilenceMode) {
                                scope.launch { settingsStore.setPrayerSilenceMode(mode) }
                            }

                            override fun setPrayerSilencePrayer(prayer: app.mawaqeet.core.Prayer, on: Boolean) {
                                scope.launch { settingsStore.setPrayerSilencePrayer(prayer, on) }
                            }

                            override fun stepPrayerSilenceMinutes(jumuah: Boolean, step: Int) {
                                scope.launch { settingsStore.stepPrayerSilenceMinutes(jumuah, step) }
                            }

                            override fun setDhikrReminder(on: Boolean) {
                                scope.launch { settingsStore.setDhikrReminder(on) }
                            }

                            override fun setDhikrSound(on: Boolean) {
                                scope.launch { settingsStore.setDhikrSound(on) }
                            }

                            override fun setDhikrInterval(hours: Int) {
                                scope.launch { settingsStore.setDhikrInterval(hours) }
                            }

                            override fun setDhikrHours(hours: app.mawaqeet.core.DhikrHours?) {
                                scope.launch { settingsStore.setDhikrHours(hours) }
                            }

                            override fun setAdhkarReminder(set: app.mawaqeet.core.AdhkarSetId, on: Boolean) {
                                scope.launch { settingsStore.setAdhkarReminder(set, on) }
                            }

                            override fun setAdhkarReminderMinutes(set: app.mawaqeet.core.AdhkarSetId, minutes: Int) {
                                scope.launch { settingsStore.setAdhkarReminderMinutes(set, minutes) }
                            }

                            override fun setKahfReminder(on: Boolean) {
                                scope.launch { settingsStore.setKahfReminder(on) }
                            }

                            override fun setFastReminder(fast: app.mawaqeet.core.SunnahFast, on: Boolean) {
                                scope.launch { settingsStore.setFastReminder(fast, on) }
                            }

                            override fun setDuhaReminder(on: Boolean) {
                                scope.launch { settingsStore.setDuhaReminder(on) }
                            }

                            override fun setDuhaReminderMinutes(minutes: Int) {
                                scope.launch { settingsStore.setDuhaReminderMinutes(minutes) }
                            }

                            override fun setQiyamReminder(on: Boolean) {
                                scope.launch { settingsStore.setQiyamReminder(on) }
                            }

                            override fun setQiyamStyle(style: app.mawaqeet.core.QiyamStyle) {
                                scope.launch { settingsStore.setQiyamStyle(style) }
                            }

                            override fun stepImsakMinutes(step: Int) {
                                scope.launch { settingsStore.stepImsakMinutes(step) }
                            }

                            override fun setSuhoorReminder(on: Boolean) {
                                scope.launch { settingsStore.setSuhoorReminder(on) }
                            }

                            override fun setSuhoorReminderMinutes(minutes: Int) {
                                scope.launch { settingsStore.setSuhoorReminderMinutes(minutes) }
                            }

                            override fun setImsakAlert(on: Boolean) {
                                scope.launch { settingsStore.setImsakAlert(on) }
                            }

                            override fun hasDoNotDisturbAccess(): Boolean = PrayerSilencer.hasAccess(this@MainActivity)

                            override fun openDoNotDisturbAccess() {
                                runCatching {
                                    startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                                }
                            }

                            override fun setAlarmClockMode(on: Boolean) {
                                scope.launch { settingsStore.setAlarmClockMode(on) }
                            }

                            override fun tryAdhanAlert(): Boolean {
                                val alarms = getSystemService(android.app.AlarmManager::class.java)
                                if (!AlertScheduler.canScheduleExact(alarms)) return false
                                scope.launch(Dispatchers.IO) {
                                    // The settings as they are now (this object outlives a settings change).
                                    val now = settingsStore.settings.first()
                                    val next = PrayerCore(now, clock, prayerLog).displayDay().next
                                    AlertScheduler(this@MainActivity).scheduleTest(
                                        next.prayer,
                                        next.isJumuah,
                                        now.alerts.alarmClockMode,
                                        AdhanRecording.of(next.prayer, now.alerts.of(next.prayer).sound)
                                            ?.let { AlertSound.of(it, now.alerts) } ?: AlertSound.Silent,
                                        now.alerts.adhanVolume,
                                    )
                                }
                                return true
                            }

                            override fun canShowOverLockScreen(): Boolean = AdhanNotification.canShowOverLockScreen(this@MainActivity)

                            override fun openLockScreenPermission() {
                                if (android.os.Build.VERSION.SDK_INT >= 34) {
                                    runCatching {
                                        startActivity(
                                            android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                                                .setData(android.net.Uri.parse("package:$packageName")),
                                        )
                                    }
                                }
                            }

                            override fun setPlayOnSilent(on: Boolean) {
                                scope.launch { settingsStore.setPlayOnSilent(on) }
                            }

                            override fun setVibration(on: Boolean) {
                                scope.launch { settingsStore.setVibration(on) }
                            }

                            override fun setAdhanVolume(volume: app.mawaqeet.core.AdhanVolume) {
                                scope.launch { settingsStore.setAdhanVolume(volume) }
                            }

                            override fun deletePrayerLog() {
                                // A core from the stored settings: these actions outlive the composition's core.
                                scope.launch(Dispatchers.IO) {
                                    PrayerCore(settingsStore.settings.first(), clock, prayerLog).deletePrayerLog()
                                }
                            }

                            override fun deleteAdhkarRecord() {
                                scope.launch(Dispatchers.IO) {
                                    val prayers = PrayerCore(settingsStore.settings.first(), clock, prayerLog)
                                    Adhkar(app.adhkarCatalog, prayers, app.adhkar).deleteRecord()
                                }
                            }

                            override fun exportBackup(uri: Uri, onResult: (Boolean) -> Unit) {
                                scope.launch {
                                    onResult(app.backup.export { contentResolver.openOutputStream(uri, "w") })
                                }
                            }

                            override fun restoreBackup(uri: Uri, onResult: (RestoreOutcome) -> Unit) {
                                scope.launch {
                                    val outcome = app.backup.restore { contentResolver.openInputStream(uri) }
                                    onResult(outcome)
                                    // The restored language too: AppCompat holds it, so apply it (this recreates the screen).
                                    val language = settingsStore.appLanguage.first()
                                    if (outcome is RestoreOutcome.Restored && language != AppCompatDelegate.getApplicationLocales().toLanguageTags()) {
                                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language))
                                    }
                                }
                            }

                            override fun setCustomAdhan(recording: AdhanRecording, uri: Uri?) {
                                // Keep read access before storing, so the alert can open the file after a reboot.
                                if (uri != null) CustomAdhanFiles.keep(this@MainActivity, uri)
                                scope.launch {
                                    val unused = settingsStore.setCustomAdhan(recording, uri?.toString())
                                    CustomAdhanFiles.release(this@MainActivity, unused)
                                }
                            }
                        }
                    }
                ProvideDisplayFormatter(digits) {
                SkyBackground(skyPhase) {
                if (!onboardingDone) {
                    OnboardingScreen(
                        settings = current,
                        savedLocation = savedLocation,
                        loadCities = { app.cities },
                        permissions = permissions,
                        brand = FixAlerts.deviceBrand,
                        actions = object : OnboardingActions {
                            override fun setLanguage(languageTag: String) =
                                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(languageTag))

                            override fun chooseLocation(saved: SavedLocation) {
                                scope.launch { app.locationUpdater.change(saved) }
                            }

                            override fun setCalculationMethod(method: CalculationMethod) {
                                scope.launch { settingsStore.setCalculationMethod(method) }
                            }

                            override fun setAsrConvention(convention: AsrConvention) {
                                scope.launch { settingsStore.setAsrConvention(convention) }
                            }

                            override fun grantNotifications() = grantNotifications()

                            override fun grantExactAlarms() =
                                startActivity(AlertPermissions.exactAlarmSettingsIntent(this@MainActivity))

                            override suspend fun readDevicePosition() = DeviceLocation.current(this@MainActivity)

                            override fun finish(batteryDone: Boolean) {
                                scope.launch {
                                    if (batteryDone) settingsStore.setFixAlertsDone(true)
                                    settingsStore.setOnboardingDone(true)
                                }
                            }
                        },
                    )
                } else if (!permissions.allGranted) {
                    GrantScreen(
                        permissions,
                        onGrantNotifications = grantNotifications,
                        onGrantExactAlarms = { startActivity(AlertPermissions.exactAlarmSettingsIntent(this@MainActivity)) },
                    )
                } else if (showFixAlerts) {
                    FixAlertsScreen(
                        onDone = {
                            showFixAlerts = false
                            scope.launch { settingsStore.setFixAlertsDone(true) }
                        },
                        onBack = { showFixAlerts = false },
                    )
                } else if (showLocation) {
                    // The city list is read once per process, off the main thread, only when this screen opens.
                    val cities by produceState<CityDirectory?>(null) { value = withContext(Dispatchers.IO) { app.cities } }
                    LocationScreen(
                        cities = cities,
                        settings = current,
                        onChoose = { scope.launch { app.locationUpdater.change(it) } },
                        onAcceptSuggestion = {
                            scope.launch {
                                settingsStore.setCalculationMethod(it.method)
                                settingsStore.setAsrConvention(it.asrConvention)
                            }
                        },
                        onBack = { showLocation = false },
                        readDevicePosition = { DeviceLocation.current(this@MainActivity) },
                    )
                } else if (showQibla) {
                    // Only the stored location: the Qibla screen never asks for a permission.
                    QiblaScreen(
                        savedLocation?.location,
                        headings,
                        onSetLocation = { showLocation = true },
                        onMosques = { NearbyMosques.open(this@MainActivity) },
                        onBack = { showQibla = false },
                    )
                } else if (showCalendar) {
                    CalendarScreen(
                        remember(current.hijriOffsetDays) { HijriCalendar(current.hijriOffsetDays) },
                        today = core.calendarDate(),
                        onBack = { showCalendar = false },
                    )
                } else if (settingsRoute != null) {
                    SettingsPageScreen(
                        settingsRoute ?: return@SkyBackground,
                        current,
                        locationName(savedLocation),
                        digits,
                        core.displayDay().date,
                        settingsActions,
                        widgetAppearance,
                        onNavigate = { settingsRoute = it },
                        lastBackupExport = lastBackupExport,
                        themeMode = themeMode ?: ThemeMode.SYSTEM,
                        tasbeehHand = tasbeehHand,
                    )
                } else {
                    val arabic = LocalConfiguration.current.locales[0].language == "ar"
                    val topBar = TopBar(
                        locationName = locationName(savedLocation),
                        onOpenLocation = { showLocation = true },
                        arabic = arabic,
                        onToggleLanguage = { settingsActions.setLanguage(if (arabic) "en" else "ar") },
                        dark = dark,
                        onToggleTheme = { settingsActions.setThemeMode(if (dark) ThemeMode.LIGHT else ThemeMode.DARK) },
                    )
                    MainScaffold(
                        tab,
                        onSelect = { tab = it },
                        topBar = if (tab == Tab.QURAN) null else topBar,
                        showTabBar = tab != Tab.QURAN || (quranBars && quranPanel == null),
                        // Over the Mushaf the tab bar floats, so the page doesn't shrink and jump when the bars show.
                        tabBarOverContent = tab == Tab.QURAN,
                    ) {
                    when (tab) {
                    Tab.QURAN -> {
                        // The reader opens on the Last Read Page, so it waits for it before laying out the pages.
                        val startPage by produceState<Int?>(null) { value = settingsStore.lastReadPage.first() }
                        val quranDisplay by settingsStore.quranDisplay.collectAsState(initial = QuranDisplay())
                        var quranPage by remember { mutableIntStateOf(0) }
                        val finder = remember { libraryFinder(app.quran) }
                        // The surah and juz of each page for the tools bar; fetched once the layout is on the phone.
                        val quranPages by produceState<QuranPages?>(null, quranBars, quranPanel) {
                            if (value == null) value = withContext(Dispatchers.IO) { if (app.quran.hasLayout) runCatching { finder.pages() }.getOrNull() else null }
                        }
                        startPage?.let { start ->
                            Box(Modifier.fillMaxSize()) {
                            val annotationMap by app.verseAnnotations.annotations.collectAsState()
                            LaunchedEffect(Unit) { withContext(Dispatchers.IO) { app.verseAnnotations.load() } }
                            val highlights = remember(annotationMap) {
                                annotationMap.orEmpty().mapNotNull { (verse, a) -> a.colour?.let { verse to it } }.toMap()
                            }
                            val quranPaper = when {
                                quranDisplay.night.night(dark) -> PagePaper.Night
                                quranDisplay.paper == PaperColour.WHITE -> PagePaper.White
                                else -> PagePaper.Beige
                            }
                            val settle: (Int) -> Unit = { page ->
                                quranPage = page
                                scope.launch { settingsStore.setLastReadPage(page) }
                                ContinueReadingShortcut.publish(this@MainActivity)
                            }
                            // Switching between pages and text opens the other on the page the reader is on.
                            val openAt = quranPage.takeIf { it > 0 } ?: start
                            // Recitation (#126): its verse is marked, and the reader turns to its page as it goes.
                            val recitation by app.recitation.state.collectAsState()
                            var quranRepeat by rememberSaveable { mutableStateOf(false) }
                            var quranReciters by rememberSaveable { mutableStateOf(false) }
                            val recitingVerse = recitation.verse.takeIf { recitation.active }
                            // During a surah's basmala there is no verse yet: follow its first verse's page.
                            val follow = recitingVerse ?: recitation.surah?.takeIf { recitation.active }?.let { VerseKey(it, 1) }
                            LaunchedEffect(follow) {
                                if (follow == null) return@LaunchedEffect
                                val page = withContext(Dispatchers.IO) { app.quran.pageOf(follow) } ?: return@LaunchedEffect
                                if (page != quranPage) quranJump = QuranJump(page)
                            }
                            if (quranDisplay.textMode) {
                                QuranTextMode(
                                    pages = remember { libraryTextPages(app.quran) },
                                    startPage = openAt,
                                    paper = quranPaper,
                                    sizeStep = quranDisplay.textSize,
                                    onSizeStep = { step -> scope.launch { settingsStore.setQuranTextSize(step) } },
                                    onPageSettled = settle,
                                    onPagesMode = { scope.launch { settingsStore.setQuranTextMode(false) } },
                                    onTap = { quranBars = !quranBars },
                                    selected = quranSelected,
                                    reciting = recitingVerse,
                                    highlights = highlights,
                                    onVerseLongPress = { quranSelected = it; quranBars = false },
                                    jump = quranJump,
                                    place = quranPages,
                                    modifier = if (quranPanel != null) Modifier.clearAndSetSemantics {} else Modifier,
                                )
                            } else {
                            QuranScreen(
                                highlights = highlights,
                                source = { app.quran.page(it) },
                                fonts = { app.quranFiles.file(it) },
                                startPage = openAt,
                                paper = quranPaper,
                                pageMode = quranDisplay.pageMode,
                                onPageSettled = settle,
                                onTap = { quranBars = !quranBars; quranJump = quranJump?.copy(verse = null) },
                                jump = quranJump,
                                selected = quranSelected,
                                reciting = recitingVerse,
                                onVerseLongPress = { quranSelected = it; quranBars = false },
                                // Under the index or search the page is hidden from screen readers.
                                modifier = if (quranPanel != null) Modifier.clearAndSetSemantics {} else Modifier,
                            )
                            }
                            if (quranBars && quranPanel == null && !quranDisplay.textMode) {
                                val (placeTitle, placeSubtitle) = quranPlaceLines(quranPage.takeIf { it > 0 } ?: start, quranPages)
                                QuranToolsBar(
                                    title = placeTitle,
                                    subtitle = placeSubtitle,
                                    onIndex = { quranPanel = "index" },
                                    onSearch = { quranPanel = "search" },
                                    onMarks = { quranPanel = "marks" },
                                    onTextMode = { quranBars = false; scope.launch { settingsStore.setQuranTextMode(true) } },
                                    onRecite = {
                                        val page = quranPage.takeIf { it > 0 } ?: start
                                        scope.launch {
                                            val first = withContext(Dispatchers.IO) { app.quran.versesOn(page)?.firstOrNull() }
                                            if (first != null) app.recitation.play(first, quranDisplay.reciter)
                                        }
                                        quranBars = false
                                    },
                                )
                            }
                            if (recitation.active && quranPanel == null) {
                                QuranRecitationBar(
                                    recitation,
                                    onToggle = app.recitation::toggle,
                                    onNext = app.recitation::next,
                                    onPrevious = app.recitation::previous,
                                    onStop = app.recitation::stop,
                                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = LocalTabBarCover.current).navigationBarsPadding(),
                                    onReciters = { quranReciters = true },
                                    onRepeat = { quranRepeat = true },
                                )
                            }
                            val recitedSurah = recitation.surah
                            if (quranReciters && recitation.active && recitedSurah != null) {
                                // Each reciter's size for this surah, asked for once the sheet opens (#128).
                                val sizes by produceState(Reciters.all.associateWith { null as Long? }, recitedSurah) {
                                    Reciters.all.forEach { r ->
                                        val size = withContext(Dispatchers.IO) {
                                            runCatching { app.quran.chapterAudio(r, recitedSurah).downloadBytes }.getOrNull()
                                        }
                                        value = value + (r to size)
                                    }
                                }
                                val recordings by app.quranDownloads.recordings.collectAsState()
                                val recordingDownloads by app.quranDownloads.recordingDownloads.collectAsState()
                                val downloadPrefs by app.quranDownloads.prefs.collectAsState()
                                QuranReciterSheet(
                                    ReciterChoices(
                                        surah = recitedSurah,
                                        chosen = recitation.reciter,
                                        sizes = sizes,
                                        onPhone = recordings.filter { it.surah == recitedSurah }.map { it.reciter }.toSet(),
                                        downloads = Reciters.all.mapNotNull { r ->
                                            recordingDownloads[QuranDownloads.recordingKey(r, recitedSurah)]?.let { r to it }
                                        }.toMap(),
                                        wifiOnly = downloadPrefs.wifiOnly,
                                    ),
                                    onPick = { r -> quranReciters = false; app.recitation.switchReciter(r) },
                                    onDownload = { r -> app.quranDownloads.startRecording(r, recitedSurah) },
                                    onStop = { r -> app.quranDownloads.stopRecording(r, recitedSurah) },
                                    onDismiss = { quranReciters = false },
                                )
                            }
                            val repeatAt = recitation.verse ?: recitation.surah?.let { VerseKey(it, 1) }
                            if (quranRepeat && recitation.active && repeatAt != null) {
                                QuranRepeatSheet(
                                    verse = repeatAt,
                                    active = recitation.repeat,
                                    onStart = { range -> quranRepeat = false; app.recitation.repeat(range) },
                                    onEnd = { quranRepeat = false; app.recitation.endRepeat() },
                                    onDismiss = { quranRepeat = false },
                                )
                            }
                            val open: (QuranJump) -> Unit = { j -> quranJump = j; quranPanel = null; quranBars = false }
                            quranSelected?.let { verse ->
                                val study = remember { libraryStudy(app.quran) }
                                val packStates by app.quranDownloads.packs.collectAsState()
                                val downloadPrefs by app.quranDownloads.prefs.collectAsState()
                                val withdrawnBooks by app.quranDownloads.withdrawn.collectAsState()
                                QuranVerseSheet(
                                    verse, study, quranDisplay.defaultTafsir,
                                    packs = StudyPacks(packStates, downloadPrefs.wifiOnly, app.quranDownloads::startPack, withdrawnBooks),
                                    annotation = annotationMap?.get(verse),
                                    onAnnotate = { change -> scope.launch(Dispatchers.IO) { app.verseAnnotations.edit(verse, change) } },
                                    onVerse = { quranSelected = it },
                                    onDismiss = { quranSelected = null },
                                    irabWords = quranDisplay.irabWords,
                                    onIrabWords = { on -> scope.launch { settingsStore.setQuranIrabWords(on) } },
                                    onRecite = { from -> quranSelected = null; app.recitation.play(from, quranDisplay.reciter) },
                                )
                            }
                            when (quranPanel) {
                                "index" -> QuranIndexScreen(finder, onOpen = open, onClose = { quranPanel = null })
                                "search" -> QuranSearchScreen(finder, onOpen = open, onClose = { quranPanel = null })
                                "marks" -> QuranMarksScreen(
                                    annotationMap.orEmpty().values.toList(),
                                    remember { libraryMarks(app.quran) },
                                    onOpen = open,
                                    onClose = { quranPanel = null },
                                )
                            }
                            }
                        }
                        QuranDownloadOffer(app.quranDownloads)
                    }
                    Tab.SETTINGS -> {
                    SettingsHub(
                        current,
                        locationName(savedLocation),
                        digits,
                        widgetAppearance,
                        alertsAtRisk = !fixAlertsDone && FixAlerts.deviceBrand != null,
                        onOpen = { settingsRoute = it },
                        onOpenFixAlerts = { showFixAlerts = true },
                    )
                    }
                    Tab.LOG -> PrayerLogScreen(core, prayerLog.changes)
                    Tab.ADHKAR -> AdhkarScreen(
                        adhkar, app.adhkar.changes, openSlot = adhkarToOpen, onOpened = { adhkarToOpen = null },
                        tasbeehHand = tasbeehHand,
                        onChangeHand = { settingsRoute = SettingsRoute(SettingsPage.DISPLAY) },
                        tasbeehSound = tasbeehSound,
                        onTasbeehSound = { on -> scope.launch { settingsStore.setTasbeehSound(on) } },
                    )
                    Tab.TODAY -> HomeScreen(
                        core, clock, prayerLog.changes, locationName(savedLocation),
                        alerts = current.alerts,
                        onOpenLocation = { showLocation = true },
                        locationHint = when {
                            updatedTo != null -> stringResource(
                                R.string.location_updated,
                                updatedTo?.city?.displayName(LocalConfiguration.current.locales[0].language == "ar").orEmpty(),
                            )
                            locationMaybeStale -> stringResource(R.string.location_maybe_stale)
                            else -> null
                        },
                        onLocationHint = { showLocation = true },
                        showFixAlertsTip = !fixAlertsDone && FixAlerts.deviceBrand != null,
                        onOpenFixAlerts = { showFixAlerts = true },
                        onFixAlertsDone = { scope.launch { settingsStore.setFixAlertsDone(true) } },
                        tools = {
                            val lastRead by settingsStore.lastReadPageIfAny.collectAsState(initial = null)
                            // The surah of the Last Read Page, once the Mushaf layout is on the phone.
                            val lastReadSurah by produceState<Int?>(null, lastRead) {
                                value = lastRead?.let { page -> withContext(Dispatchers.IO) { app.quran.versesOn(page)?.firstOrNull()?.surah } }
                            }
                            ToolsRow(
                                onQibla = { showQibla = true },
                                onCalendar = { showCalendar = true },
                                onMosques = { NearbyMosques.open(this@MainActivity) },
                                continueReading = lastRead?.let { page -> ContinueReading(page, lastReadSurah) { tab = Tab.QURAN } },
                            )
                        },
                        onOpenCalendar = { showCalendar = true },
                    )
                    }
                    }
                }
                }
                }
            }
        }
    }

    /**
     * Reads the approximate position (if granted) and applies the travel rule: an automatic location is updated
     * (Updated: show the note); a manual one is only proposed (Ask), unless the user already declined that move.
     */
    private suspend fun checkTravel(app: MawaqeetApplication): LocationCheckResult? {
        val position = DeviceLocation.current(this) ?: return null
        val declined = app.declinedMove
        if (declined != null && LocationChangeCheck.check(
                SavedLocation(declined, LocationSource.MANUAL, null), position.latitude, position.longitude,
            ) == LocationUpdate.NOTHING
        ) {
            return null
        }
        return app.locationUpdater.onDevicePosition(position.latitude, position.longitude)
    }

    /** The screen a widget (or an adhkar reminder) opens. */
    enum class Opens {
        TODAY,
        PRAYER_LOG,
        ADHKAR,

        /** The Quran tab, on the Last Read Page (the launcher's «تابع القراءة» shortcut). */
        QURAN;

        companion object {
            fun from(intent: Intent?): Opens? = intent?.getStringExtra(EXTRA_OPENS)?.let { name -> entries.firstOrNull { it.name == name } }
        }
    }

    companion object {
        private const val NOTE_MS = 6_000L
        private const val EXTRA_OPENS = "app.mawaqeet.extra.OPENS"

        /**
         * What a widget tap starts: [opens] on top of the app's task, replacing whatever screen was showing (the
         * activity gets it in [onNewIntent] when it is already running).
         */
        fun openIntent(context: Context, opens: Opens): Intent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_OPENS, opens.name)
            // Distinct data per screen, so the two widgets' PendingIntents never replace each other's extras.
            .setData(Uri.parse("mawaqeet://open/${opens.name.lowercase()}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        private const val EXTRA_ADHKAR_SLOT = "app.mawaqeet.extra.ADHKAR_SLOT"

        /** What an adhkar Worship Reminder's tap starts (#75): the Adhkar tab with [slot] open in the reader. */
        fun openAdhkarIntent(context: Context, slot: AdhkarSlot): Intent = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_OPENS, Opens.ADHKAR.name)
            .putExtra(EXTRA_ADHKAR_SLOT, slot.key)
            .setData(Uri.parse("mawaqeet://open/adhkar/${slot.key}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** The Adhkar slot [intent] asks to open, if any. */
        fun adhkarSlot(intent: Intent?): AdhkarSlot? = intent?.getStringExtra(EXTRA_ADHKAR_SLOT)?.let(AdhkarSlot::ofKey)
    }

}

/** Manual location, but the device is more than 10 km away: ask before changing it (yes makes it automatic). */
@Composable
private fun MoveDialog(proposed: SavedLocation, onUpdate: () -> Unit, onKeep: () -> Unit) {
    val name = proposed.city?.displayName(LocalConfiguration.current.locales[0].language == "ar").orEmpty()
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(R.string.location_move_title)) },
        text = { Text(stringResource(R.string.location_move_question, name)) },
        confirmButton = { TextButton(onClick = onUpdate) { Text(stringResource(R.string.location_move_update)) } },
        dismissButton = { TextButton(onClick = onKeep) { Text(stringResource(R.string.location_move_keep)) } },
    )
}
