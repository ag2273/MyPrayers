package app.mawaqeet.ui.quran

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mawaqeet.R
import app.mawaqeet.core.QuranIndex
import app.mawaqeet.core.RepeatRange
import app.mawaqeet.core.VerseKey
import app.mawaqeet.ui.LocalDisplayFormatter
import app.mawaqeet.ui.components.Segment
import app.mawaqeet.ui.components.SegmentedChoice
import app.mawaqeet.ui.theme.LocalSkin

/** The repeat choices on the design (#129): each verse, the whole passage (∞ for no end), and the pause between. */
private val VERSE_TIMES = listOf(1, 3, 5, 10, RepeatRange.FOREVER)
private val RANGE_TIMES = listOf(1, 2, 3, RepeatRange.FOREVER)
private val PAUSES = listOf(0L, 2_000L, 5_000L)

/** The repeat sheet over the reader, opened from the player bar's repeat button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuranRepeatSheet(
    verse: VerseKey,
    active: RepeatRange?,
    onStart: (RepeatRange) -> Unit,
    onEnd: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        RepeatSheetContent(verse, active, onStart, onEnd)
    }
}

/**
 * What the repeat sheet holds (#129): the passage in the surah being recited, from [verse] by default, how many times
 * each verse and the whole passage play, and the pause between times. Starting replaces any repeat under way; nothing
 * chosen here is kept once the sheet closes.
 */
@Composable
fun RepeatSheetContent(
    verse: VerseKey,
    active: RepeatRange?,
    onStart: (RepeatRange) -> Unit,
    onEnd: () -> Unit,
) {
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    val f = LocalDisplayFormatter.current
    val surah = active?.surah ?: verse.surah
    val last = QuranIndex.versesIn(surah)
    var from by rememberSaveable { mutableIntStateOf(active?.from ?: verse.ayah) }
    var to by rememberSaveable { mutableIntStateOf(active?.to ?: verse.ayah) }
    var verseTimes by rememberSaveable { mutableIntStateOf(active?.verseTimes ?: 3) }
    var times by rememberSaveable { mutableIntStateOf(active?.times ?: 1) }
    var pause by rememberSaveable { mutableLongStateOf(active?.pauseMs ?: 2_000L) }
    fun count(n: Int) = if (n == RepeatRange.FOREVER) "∞" else f.number(n)

    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 16.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column {
            Text(
                stringResource(R.string.quran_repeat_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.quran_repeat_surah, QuranIndex.surahName(surah, arabic)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VerseStepper(stringResource(R.string.quran_repeat_from), from, 1..last, Modifier.weight(1f)) { v ->
                from = v
                if (to < v) to = v
            }
            VerseStepper(stringResource(R.string.quran_repeat_to), to, 1..last, Modifier.weight(1f)) { v ->
                to = v
                if (from > v) from = v
            }
        }
        Choice(stringResource(R.string.quran_repeat_verse_times)) {
            SegmentedChoice(VERSE_TIMES.map { n -> Segment(count(n), n == verseTimes) { verseTimes = n } })
        }
        Choice(stringResource(R.string.quran_repeat_range_times)) {
            SegmentedChoice(RANGE_TIMES.map { n -> Segment(count(n), n == times) { times = n } })
        }
        Choice(stringResource(R.string.quran_repeat_pause)) {
            SegmentedChoice(
                PAUSES.map { ms ->
                    val label = if (ms == 0L) stringResource(R.string.quran_repeat_pause_none)
                    else stringResource(R.string.quran_repeat_seconds, f.number((ms / 1000).toInt()))
                    Segment(label, ms == pause) { pause = ms }
                },
            )
        }
        Button(
            onClick = { onStart(RepeatRange(surah, from, to, times, verseTimes, pause)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) {
            Text(stringResource(R.string.quran_repeat_start), style = MaterialTheme.typography.titleMedium)
        }
        if (active != null) {
            TextButton(onClick = onEnd, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.quran_repeat_end))
            }
        }
    }
}

@Composable
private fun Choice(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

/** A verse number with buttons for the verse before and after, kept within [range]. */
@Composable
private fun VerseStepper(label: String, value: Int, range: IntRange, modifier: Modifier, onChange: (Int) -> Unit) {
    val f = LocalDisplayFormatter.current
    val skin = LocalSkin.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            Modifier
                .fillMaxWidth()
                .border(1.dp, skin.line, RoundedCornerShape(14.dp))
                .heightIn(min = 52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { onChange(value - 1) }, enabled = value > range.first) {
                Icon(painterResource(R.drawable.ic_minus), stringResource(R.string.quran_repeat_earlier, label), Modifier.size(20.dp))
            }
            Text(
                f.number(value),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.weight(1f).semantics { contentDescription = "$label ${f.number(value)}" },
            )
            IconButton(onClick = { onChange(value + 1) }, enabled = value < range.last) {
                Icon(painterResource(R.drawable.ic_plus), stringResource(R.string.quran_repeat_later, label), Modifier.size(20.dp))
            }
        }
    }
}
