package app.mawaqeet.ui.quran

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.mawaqeet.MawaqeetApplication
import app.mawaqeet.R
import app.mawaqeet.core.PageMode
import app.mawaqeet.core.PaperColour
import app.mawaqeet.core.QuranDisplay
import app.mawaqeet.core.QuranNight
import app.mawaqeet.core.Reciters
import app.mawaqeet.core.StudyBooks
import app.mawaqeet.core.StudyKind
import app.mawaqeet.ui.LocalDisplayFormatter
import app.mawaqeet.ui.adhkar.megabytes
import app.mawaqeet.ui.components.Card
import app.mawaqeet.ui.components.NavRow
import app.mawaqeet.ui.components.RowDivider
import app.mawaqeet.ui.components.Segment
import app.mawaqeet.ui.components.SectionTitle
import app.mawaqeet.ui.components.SegmentedChoice
import app.mawaqeet.ui.settings.ChoiceRow
import kotlinx.coroutines.launch

@get:StringRes
val PageMode.label: Int
    get() = when (this) {
        PageMode.AUTO -> R.string.quran_page_mode_auto
        PageMode.ONE -> R.string.quran_page_mode_one
        PageMode.TWO -> R.string.quran_page_mode_two
    }

@get:StringRes
val PaperColour.label: Int
    get() = when (this) {
        PaperColour.BEIGE -> R.string.quran_paper_beige
        PaperColour.WHITE -> R.string.quran_paper_white
    }

/**
 * Settings → القرآن: how many pages show at once, the Quran's own night mode, the paper colour, and the way to
 * «تنزيلات القرآن» ([onOpenDownloads]).
 */
@Composable
fun ColumnScope.QuranSettingsPage(onOpenDownloads: () -> Unit) {
    val app = LocalContext.current.applicationContext as MawaqeetApplication
    val settings = app.settings
    val scope = rememberCoroutineScope()
    val display by settings.quranDisplay.collectAsState(initial = QuranDisplay())
    val downloads = rememberQuranDownloads()
    val downloadState by downloads.state.collectAsState()
    val format = LocalDisplayFormatter.current

    SectionTitle(stringResource(R.string.quran_page_mode))
    Card {
        Column(Modifier.selectableGroup().padding(vertical = 4.dp)) {
            PageMode.entries.forEach { mode ->
                ChoiceRow(
                    stringResource(mode.label),
                    if (mode == PageMode.AUTO) stringResource(R.string.quran_page_mode_auto_summary) else "",
                    selected = mode == display.pageMode,
                ) { scope.launch { settings.setQuranPageMode(mode) } }
            }
        }
    }
    SectionTitle(stringResource(R.string.quran_night))
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SegmentedChoice(
                listOf(
                    QuranNight.FOLLOW_APP to R.string.quran_night_follow,
                    QuranNight.ALWAYS_LIGHT to R.string.quran_night_light,
                    QuranNight.ALWAYS_NIGHT to R.string.quran_night_night,
                ).map { (night, label) ->
                    Segment(stringResource(label), night == display.night) { scope.launch { settings.setQuranNight(night) } }
                },
            )
            Text(
                stringResource(R.string.quran_night_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    SectionTitle(stringResource(R.string.quran_paper))
    Card {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PaperColour.entries.forEach { colour ->
                    PaperSwatch(colour, colour == display.paper) { scope.launch { settings.setQuranPaper(colour) } }
                }
            }
            Text(
                stringResource(R.string.quran_paper_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
    SectionTitle(stringResource(R.string.quran_tafsir_default))
    Card {
        val arabic = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "ar"
        Column(Modifier.selectableGroup().padding(vertical = 4.dp)) {
            StudyBooks.of(StudyKind.TAFSIR).forEach { book ->
                ChoiceRow(book.name(arabic), book.author(arabic), selected = book.id == display.defaultTafsir) {
                    scope.launch { settings.setQuranDefaultTafsir(book.id) }
                }
            }
        }
        Text(
            stringResource(R.string.quran_tafsir_default_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        )
    }
    SectionTitle(stringResource(R.string.quran_reciter_default))
    Card {
        val arabic = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "ar"
        Column(Modifier.selectableGroup().padding(vertical = 4.dp)) {
            Reciters.all.forEach { reciter ->
                ChoiceRow(reciter.name(arabic), stringResource(R.string.quran_reciter_style), selected = reciter == display.reciter) {
                    scope.launch { settings.setQuranReciter(reciter) }
                }
            }
        }
        Text(
            stringResource(R.string.quran_reciter_default_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        )
    }
    SectionTitle(stringResource(R.string.quran_reading_group))
    Card {
        NavRow(
            stringResource(R.string.quran_downloads_title),
            stringResource(R.string.quran_downloads_used_summary, format.megabytes(downloadState.onPhone?.bytes ?: 0L)),
            onClick = onOpenDownloads,
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.PaperSwatch(colour: PaperColour, selected: Boolean, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val paper = if (colour == PaperColour.WHITE) PagePaper.White else PagePaper.Beige
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .weight(1f)
            .clip(shape)
            .border(2.dp, if (selected) colors.primary else colors.outlineVariant, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 48.dp)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(paper.paper, RoundedCornerShape(10.dp))
                .border(1.dp, paper.rule, RoundedCornerShape(10.dp)),
        )
        Text(stringResource(colour.label), style = MaterialTheme.typography.bodyMedium)
    }
}
