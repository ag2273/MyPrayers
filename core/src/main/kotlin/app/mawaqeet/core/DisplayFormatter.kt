package app.mawaqeet.core

import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.Locale

/** How digits look on screens, notifications and widgets. Stored by name, so entries are never renamed. */
enum class DigitStyle {
    /** The locale's own numbering system, including its `-u-nu-` extension (Android 14 regional preferences). */
    AUTOMATIC,

    /** ٠١٢٣٤٥٦٧٨٩ */
    ARABIC_INDIC,

    /** 0123456789 */
    WESTERN,
}

/**
 * The one formatter for every time, date, countdown and number the user sees: screens, notifications and widgets
 * all use it, so the language and digit setting look the same everywhere.
 *
 * [locale] is the app's current locale: Arabic when its language is `ar`, English otherwise. Hijri dates are written
 * from their numbers with our own month names; the platform's Islamic-calendar formatter is never used. Display only:
 * never use the output for storage or machine strings.
 */
class DisplayFormatter(locale: Locale, digits: DigitStyle) {
    private val arabic = locale.language == "ar"

    /** The locale with the digit choice applied as a numbering-system extension. */
    private val formattingLocale: Locale = when (digits) {
        DigitStyle.AUTOMATIC -> locale
        DigitStyle.ARABIC_INDIC -> Locale.Builder().setLocale(locale).setUnicodeLocaleKeyword("nu", "arab").build()
        DigitStyle.WESTERN -> Locale.Builder().setLocale(locale).setUnicodeLocaleKeyword("nu", "latn").build()
    }

    // java.time ignores locale digits unless it is given the locale's decimal style explicitly.
    private val decimalStyle = DecimalStyle.of(formattingLocale)
    private val zero = decimalStyle.zeroDigit

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).withDecimalStyle(decimalStyle)
    private val clock12Formatter = DateTimeFormatter.ofPattern("h:mm", Locale.ROOT).withDecimalStyle(decimalStyle)
    private val gregorianFormatter = DateTimeFormatter
        .ofPattern(if (arabic) "EEEE، d MMMM y" else "EEEE, d MMMM y", locale)
        .withDecimalStyle(decimalStyle)

    private val narrowWeekdayFormatter = DateTimeFormatter.ofPattern("EEEEE", locale)
    private val weekdayFormatter = DateTimeFormatter.ofPattern("EEEE", locale)
    private val dayMonthFormatter = DateTimeFormatter
        .ofPattern(if (arabic) "d MMMM" else "d MMM", locale)
        .withDecimalStyle(decimalStyle)

    private val monthFormatter = DateTimeFormatter.ofPattern("LLLL", locale)
    private val monthYearFormatter = DateTimeFormatter.ofPattern("LLLL y", locale).withDecimalStyle(decimalStyle)

    private val shortGregorianFormatter = DateTimeFormatter
        .ofPattern(if (arabic) "EEEE d MMMM" else "EEE d MMM", locale)
        .withDecimalStyle(decimalStyle)

    /** A Prayer Time or other wall-clock time: `05:09` / `٠٥:٠٩`. */
    fun time(time: ZonedDateTime): String = timeFormatter.format(time)

    /** Time left until a Prayer, always with seconds: `1:05:09`. Negative durations read as zero. */
    fun countdown(remaining: Duration): String {
        val seconds = remaining.seconds.coerceAtLeast(0)
        return digits("%d:%02d:%02d".format(Locale.ROOT, seconds / 3600, seconds % 3600 / 60, seconds % 60))
    }

    /**
     * The Clock Widget's countdown: whole hours and minutes with short units, no seconds: `١ س ١٠ د` / `1h 10m`,
     * `٩ د` under an hour, `2h` on the hour. Seconds are dropped (callers round up first); negative reads as zero.
     */
    fun hoursMinutes(remaining: Duration): String {
        val minutes = remaining.toMinutes().coerceAtLeast(0)
        val hours = (minutes / 60).toInt()
        val rest = (minutes % 60).toInt()
        val h = if (arabic) "${number(hours)} س" else "${number(hours)}h"
        val m = if (arabic) "${number(rest)} د" else "${number(rest)}m"
        return when {
            hours == 0 -> m
            rest == 0 -> h
            else -> "$h $m"
        }
    }

    /**
     * A clock face's time, with no ص/م marker (the Clock Widget draws its own): `٣:٠٥` in 12-hour time,
     * `15:05` in 24-hour time.
     */
    fun clockTime(time: ZonedDateTime, twentyFourHour: Boolean): String =
        (if (twentyFourHour) timeFormatter else clock12Formatter).format(time)

    /** An hour of the day (0 to 23) on the 12-hour clock: `٩ م` / `9 PM`, midnight `١٢ ص` / `12 AM`. */
    fun hourOfDay(hour: Int): String {
        val twelve = number(if (hour % 12 == 0) 12 else hour % 12)
        val evening = hour >= 12
        return if (arabic) "$twelve ${if (evening) "م" else "ص"}" else "$twelve ${if (evening) "PM" else "AM"}"
    }

    /** Weekday, day, month and year:`الأحد، ٨ نوفمبر ٢٠٢٦` / `Sunday, 8 November 2026`. */
    fun gregorianDate(date: LocalDate): String = gregorianFormatter.format(date)

    /** A Prayer Log day label's Gregorian part: `الأحد ٨ نوفمبر` / `Sun 8 Nov`. */
    fun shortGregorianDate(date: LocalDate): String = shortGregorianFormatter.format(date)

    /** A weekday as one letter, for a week grid's column heads: `ح` / `S` for Sunday. */
    fun narrowWeekday(date: LocalDate): String = narrowWeekdayFormatter.format(date)

    /** A weekday's full name: `الإثنين` / `Monday`. */
    fun weekday(date: LocalDate): String = weekdayFormatter.format(date)

    /** Day and month: `٩ نوفمبر` / `9 Nov`. */
    fun dayMonth(date: LocalDate): String = dayMonthFormatter.format(date)

    /** A week's span: `٣ – ٩ نوفمبر`, or `٢٨ أكتوبر – ٣ نوفمبر` across two months. */
    fun dayRange(first: LocalDate, last: LocalDate): String =
        if (first.month == last.month) "${number(first.dayOfMonth)} – ${dayMonth(last)}" else "${dayMonth(first)} – ${dayMonth(last)}"

    /** A Prayer Log count such as `5/7`, in the chosen digits; left to right in both languages. */
    fun count(prayed: Int, possible: Int): String = "\u2066${number(prayed)}/${number(possible)}\u2069"

    /** Day, our month name, year and era: `٢٨ جمادى الأولى ١٤٤٨ هـ` / `28 Jumada al-Ula 1448 AH`. */
    fun hijriDate(date: HijriDate): String {
        val month = (if (arabic) ARABIC_HIJRI_MONTHS else ENGLISH_HIJRI_MONTHS)[date.month - 1]
        val era = if (arabic) "هـ" else "AH"
        return "${number(date.day)} $month ${number(date.year)} $era"
    }

    /** The Hijri day and our month name: `٢٨ جمادى الأولى` / `28 Jumada al-Ula`. */
    fun hijriDayMonth(date: HijriDate): String {
        val month = (if (arabic) ARABIC_HIJRI_MONTHS else ENGLISH_HIJRI_MONTHS)[date.month - 1]
        return "${number(date.day)} $month"
    }

    /** A Hijri month's title, our month name and the year: `جمادى الآخرة ١٤٤٨ هـ` / `Dhu al-Hijjah 1448 AH`. */
    fun hijriMonth(month: HijriMonth): String {
        val name = (if (arabic) ARABIC_HIJRI_MONTHS else ENGLISH_HIJRI_MONTHS)[month.month - 1]
        return "$name ${number(month.year)} ${if (arabic) "هـ" else "AH"}"
    }

    /**
     * The Gregorian months a Hijri month spans, from its [first] to its [last] day: `نوفمبر – ديسمبر ٢٠٢٦`, or
     * `December 2026 – January 2027` across a new year.
     */
    fun monthSpan(first: LocalDate, last: LocalDate): String = when {
        first.year != last.year -> "${monthYearFormatter.format(first)} – ${monthYearFormatter.format(last)}"
        first.month != last.month -> "${monthFormatter.format(first)} – ${monthYearFormatter.format(last)}"
        else -> monthYearFormatter.format(last)
    }

    /** The Hijri year and era: `١٤٤٨ هـ` / `1448 AH`. */
    fun hijriYear(date: HijriDate): String = "${number(date.year)} ${if (arabic) "هـ" else "AH"}"

    fun number(value: Int): String = digits(value.toString())

    /** A number with its sign, such as a Hijri offset: `+2`, `-1`, `0`. */
    fun signedNumber(value: Int): String = if (value > 0) "+${number(value)}" else number(value)

    private fun digits(western: String): String =
        if (zero == '0') western else String(CharArray(western.length) { i ->
            val c = western[i]
            if (c in '0'..'9') zero + (c - '0') else c
        })

    private companion object {
        val ARABIC_HIJRI_MONTHS = listOf(
            "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
            "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
        )
        val ENGLISH_HIJRI_MONTHS = listOf(
            "Muharram", "Safar", "Rabi al-Awwal", "Rabi al-Akhir", "Jumada al-Ula", "Jumada al-Akhirah",
            "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qa'dah", "Dhu al-Hijjah",
        )
    }
}
