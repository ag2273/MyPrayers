package app.mawaqeet.ui.quran

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mawaqeet.R
import app.mawaqeet.core.HighlightColour
import app.mawaqeet.core.QuranIndex
import app.mawaqeet.core.VerseAnnotation
import app.mawaqeet.core.VerseKey
import app.mawaqeet.ui.LocalDisplayFormatter
import app.mawaqeet.ui.theme.LocalSkin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What «علاماتي» lists. */
enum class MarksFilter(val label: Int) {
    ALL(R.string.quran_marks_all),
    HIGHLIGHTS(R.string.quran_marks_highlights),
    BOOKMARKS(R.string.quran_marks_bookmarks),
    NOTES(R.string.quran_marks_notes),
    ;

    fun keeps(a: VerseAnnotation): Boolean = when (this) {
        ALL -> true
        HIGHLIGHTS -> a.colour != null
        BOOKMARKS -> a.bookmarked
        NOTES -> !a.note.isNullOrBlank()
    }
}

/** Where a listed verse is and what it says, read off the main thread. */
interface MarksSource {
    fun page(verse: VerseKey): Int?

    fun text(verse: VerseKey): String?
}

/** The marks list over the app's [library]. */
fun libraryMarks(library: app.mawaqeet.core.QuranLibrary): MarksSource = object : MarksSource {
    override fun page(verse: VerseKey): Int? = runCatching { library.ensureLayout() }.getOrNull().let { library.pageOf(verse) }

    override fun text(verse: VerseKey): String? = library.verseText(verse)
}

/**
 * «علاماتي» (#122): the reader's highlights, bookmarks and notes in Mushaf order, filtered by kind. A row opens its
 * verse's page with the verse marked.
 */
@Composable
fun QuranMarksScreen(annotations: List<VerseAnnotation>, source: MarksSource, onOpen: (QuranJump) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    var filter by rememberSaveable { mutableStateOf(MarksFilter.ALL) }
    val shown = annotations.filter(filter::keeps).sortedBy { it.verse }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        PanelHeader(stringResource(R.string.quran_marks_title), onClose)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Chips, not segments: four labels don't fit side by side on a small phone or with large text.
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MarksFilter.entries.forEach { m ->
                    FilterChip(
                        selected = m == filter,
                        onClick = { filter = m },
                        label = { Text(stringResource(m.label)) },
                        modifier = Modifier.heightIn(min = 48.dp).semantics { role = Role.RadioButton },
                    )
                }
            }
            Text(
                stringResource(R.string.quran_marks_private),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (shown.isEmpty()) {
            Text(
                stringResource(R.string.quran_marks_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shown, key = { it.verse.toString() }) { a -> MarkRow(a, source, onOpen) }
            }
        }
    }
    }
}

@Composable
private fun MarkRow(a: VerseAnnotation, source: MarksSource, onOpen: (QuranJump) -> Unit) {
    val f = LocalDisplayFormatter.current
    val skin = LocalSkin.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    val place by produceState<Pair<Int?, String?>?>(null, a.verse) {
        value = withContext(Dispatchers.IO) { source.page(a.verse) to source.text(a.verse) }
    }
    val page = place?.first
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(skin.surface)
            .border(1.dp, skin.line, RoundedCornerShape(18.dp))
            .clickable(enabled = page != null) { onOpen(QuranJump(page!!, a.verse)) }
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
    ) {
        // The highlight colour as a band on the leading edge; none for a verse only bookmarked or noted.
        Box(Modifier.width(6.dp).fillMaxHeight().background(a.colour?.band() ?: Color.Transparent))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.quran_marks_place, QuranIndex.surahName(a.verse.surah, arabic), f.number(a.verse.ayah)),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (a.bookmarked) {
                    Icon(
                        painterResource(R.drawable.ic_bookmark_filled),
                        contentDescription = stringResource(R.string.quran_marks_bookmarked),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            place?.second?.let { text ->
                Text(
                    hafsDisplay(text),
                    fontFamily = HafsText,
                    fontSize = 20.sp,
                    lineHeight = 36.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Rtl),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            a.note?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    stringResource(R.string.quran_marks_note, note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun HighlightColour.band(): Color = when (this) {
    HighlightColour.AMBER -> Color(0xFFE9B867)
    HighlightColour.TEAL -> Color(0xFF7FB5AC)
    HighlightColour.ROSE -> Color(0xFFD99AA4)
    HighlightColour.SKY -> Color(0xFF8CB4DC)
}
