package app.mawaqeet.ui.quran

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mawaqeet.R
import app.mawaqeet.core.HighlightColour
import app.mawaqeet.core.QuranDisplay
import app.mawaqeet.core.QuranIndex
import app.mawaqeet.core.VerseKey
import app.mawaqeet.ui.LocalDisplayFormatter
import app.mawaqeet.ui.theme.NotoKufiArabic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/** One Mushaf Page's verses with their Uthmani text, for text mode. */
data class TextPage(val page: Int, val verses: List<Pair<VerseKey, String>>)

/** Where text mode reads from; blocks, may go online once for the text and layout, null when it can't. */
fun interface TextPages {
    fun load(page: Int): TextPage?
}

/** Text mode over the app's [library]: the layout says which verses a page holds, the text what they say. */
fun libraryTextPages(library: app.mawaqeet.core.QuranLibrary): TextPages = TextPages { page ->
    runCatching { library.ensureLayout(); library.ensureText() }
    val verses = library.versesOn(page) ?: return@TextPages null
    TextPage(page, verses.map { v -> v to hafsDisplay(library.verseText(v) ?: return@TextPages null) })
}

/**
 * Text mode (#123): the Quran as reflowed Uthmani text in the Hafs font, page after page, with surah headers and verse
 * numbers, sized by the reader ([sizeStep] of [QuranDisplay.TEXT_SIZES]). It opens on [startPage] and reports the page
 * at the top as the reader scrolls ([onPageSettled]), so switching back to pages keeps the place. A long press on a
 * verse opens its sheet; highlights show as on the page.
 */
@Composable
fun QuranTextMode(
    pages: TextPages,
    startPage: Int,
    paper: PagePaper,
    sizeStep: Int,
    onSizeStep: (Int) -> Unit,
    onPageSettled: (Int) -> Unit,
    onPagesMode: () -> Unit,
    onTap: () -> Unit = {},
    selected: VerseKey? = null,
    /** The verse being recited (#126), marked like a chosen verse. */
    reciting: VerseKey? = null,
    highlights: Map<VerseKey, HighlightColour> = emptyMap(),
    onVerseLongPress: (VerseKey) -> Unit = {},
    jump: QuranJump? = null,
    /** Where each surah starts, for the header; null until the layout is known. */
    place: QuranPages? = null,
    modifier: Modifier = Modifier,
) {
    val f = LocalDisplayFormatter.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (startPage - 1).coerceIn(0, QuranIndex.PAGES - 1))
    val settled by rememberUpdatedState(onPageSettled)
    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex + 1 }.distinctUntilChanged().collect { settled(it) }
    }
    var handledJump by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(jump?.serial) {
        val j = jump ?: return@LaunchedEffect
        if (handledJump == j.serial) return@LaunchedEffect
        handledJump = j.serial
        list.scrollToItem(j.page - 1)
    }
    val page = list.firstVisibleItemIndex + 1
    val step = sizeStep.coerceIn(QuranDisplay.TEXT_SIZES.indices)
    val fontSize = QuranDisplay.TEXT_SIZES[step].sp
    Column(modifier.fillMaxSize().background(paper.paper)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 10.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPagesMode, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(R.drawable.ic_tab_quran), contentDescription = stringResource(R.string.quran_pages_mode), tint = paper.ink)
            }
            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                if (place != null) {
                    Text(
                        stringResource(R.string.quran_surah_title, QuranIndex.surahName(place.surahOn(page), arabic)),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = paper.ink,
                        maxLines = 1,
                    )
                }
                Text(
                    stringResource(R.string.quran_text_mode_title, f.number(page)),
                    style = MaterialTheme.typography.labelMedium,
                    color = paper.margin,
                    maxLines = 1,
                )
            }
            SizeControl(step, paper, onSizeStep)
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        ) {
            items(QuranIndex.PAGES, key = { it }) { i ->
                TextPageBlock(i + 1, pages, paper, fontSize.value, arabic, selected ?: reciting, highlights, onTap, onVerseLongPress)
            }
        }
    }
}

/** «A−  |  A+»: steps text mode's size down or up. */
@Composable
private fun SizeControl(step: Int, paper: PagePaper, onSizeStep: (Int) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(14.dp)).border(1.dp, paper.rule.copy(alpha = 0.7f), RoundedCornerShape(14.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val smaller = stringResource(R.string.quran_text_smaller)
        val larger = stringResource(R.string.quran_text_larger)
        IconButton(
            onClick = { onSizeStep(step - 1) },
            enabled = step > 0,
            modifier = Modifier.size(48.dp).semantics { contentDescription = smaller },
        ) {
            Text("A−", style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.Ltr), color = paper.ink.copy(alpha = if (step > 0) 1f else 0.35f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clearAndSetSemantics {})
        }
        Box(Modifier.width(1.dp).height(24.dp).background(paper.rule.copy(alpha = 0.7f)))
        val canGrow = step < QuranDisplay.TEXT_SIZES.lastIndex
        IconButton(
            onClick = { onSizeStep(step + 1) },
            enabled = canGrow,
            modifier = Modifier.size(48.dp).semantics { contentDescription = larger },
        ) {
            Text("A+", style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.Ltr), color = paper.ink.copy(alpha = if (canGrow) 1f else 0.35f), fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clearAndSetSemantics {})
        }
    }
}

@Composable
private fun TextPageBlock(
    page: Int,
    pages: TextPages,
    paper: PagePaper,
    fontSize: Float,
    arabic: Boolean,
    selected: VerseKey?,
    highlights: Map<VerseKey, HighlightColour>,
    onTap: () -> Unit,
    onVerseLongPress: (VerseKey) -> Unit,
) {
    val f = LocalDisplayFormatter.current
    val loaded by produceState<TextPage?>(null, page) { value = withContext(Dispatchers.IO) { pages.load(page) } }
    Column(Modifier.fillMaxWidth()) {
        // Where each Mushaf Page starts, so the reader keeps their bearings.
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(1.dp).background(paper.rule.copy(alpha = 0.45f)))
            Text(
                stringResource(R.string.quran_page_number, f.number(page)),
                style = MaterialTheme.typography.labelMedium,
                color = paper.margin,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
            Box(Modifier.weight(1f).height(1.dp).background(paper.rule.copy(alpha = 0.45f)))
        }
        val p = loaded
        if (p == null) {
            Box(Modifier.fillMaxWidth().heightIn(min = 240.dp))
            return@Column
        }
        // Paragraphs run until a surah begins; each surah opens with its header and, but for two, the basmala.
        val runs = mutableListOf<MutableList<Pair<VerseKey, String>>>()
        p.verses.forEach { v ->
            if (v.first.ayah == 1 || runs.isEmpty()) runs += mutableListOf<Pair<VerseKey, String>>()
            runs.last() += v
        }
        runs.forEach { run ->
            val first = run.first().first
            if (first.ayah == 1) {
                SurahHeader(first.surah, paper, fontSize, arabic)
                if (QuranIndex.hasBismillahLine(first.surah)) {
                    Text(
                        BISMILLAH,
                        fontFamily = HafsFont,
                        fontSize = (fontSize * 0.95f).sp,
                        color = paper.ink,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    )
                }
            }
            VerseParagraph(run, paper, fontSize, arabic, selected, highlights, onTap, onVerseLongPress)
        }
    }
}

@Composable
private fun SurahHeader(surah: Int, paper: PagePaper, fontSize: Float, arabic: Boolean) {
    Box(
        Modifier
            .padding(vertical = 8.dp)
            .fillMaxWidth()
            .border(1.5.dp, paper.rule, RoundedCornerShape(50))
            .padding(3.dp)
            .border(1.dp, paper.rule, RoundedCornerShape(50))
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.quran_surah_title, QuranIndex.surahName(surah, arabic)),
            color = paper.ink,
            fontFamily = NotoKufiArabic,
            fontWeight = FontWeight.SemiBold,
            fontSize = (fontSize * 0.62f).coerceAtLeast(16f).sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** The verses of [run] as one justified paragraph, each ending with its number. */
@Composable
private fun VerseParagraph(
    run: List<Pair<VerseKey, String>>,
    paper: PagePaper,
    fontSize: Float,
    arabic: Boolean,
    selected: VerseKey?,
    highlights: Map<VerseKey, HighlightColour>,
    onTap: () -> Unit,
    onVerseLongPress: (VerseKey) -> Unit,
) {
    val night = paper == PagePaper.Night
    val mark = paper.rule.copy(alpha = 0.3f)
    // Each verse's character range in the paragraph, to find the verse under a long press.
    val ranges = ArrayList<Pair<IntRange, VerseKey>>()
    val text: AnnotatedString = buildAnnotatedString {
        run.forEachIndexed { i, (verse, words) ->
            if (i > 0) append(' ')
            val start = length
            val bg = when {
                verse == selected -> mark
                else -> highlights[verse]?.onPaper(night)
            }
            if (bg != null) pushStyle(SpanStyle(background = bg))
            append(words)
            append(' ')
            append(verseNumber(verse.ayah))
            if (bg != null) pop()
            ranges += (start until length) to verse
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val tap by rememberUpdatedState(onTap)
    val press by rememberUpdatedState(onVerseLongPress)
    val surahName = QuranIndex.surahName(run.first().first.surah, arabic)
    val actionLabel = stringResource(R.string.quran_verse_action, "%1\$s", surahName)
    val f = LocalDisplayFormatter.current
    Text(
        text,
        fontFamily = HafsFont,
        fontSize = fontSize.sp,
        lineHeight = (fontSize * 2.0f).sp,
        color = paper.ink,
        // Justified like a printed page at reading sizes; at the largest, few words fit a line and justifying gapes.
        textAlign = if (fontSize <= 36f) TextAlign.Justify else TextAlign.Start,
        style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Rtl),
        onTextLayout = { layout = it },
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(ranges) {
                detectTapGestures(
                    onTap = { tap() },
                    onLongPress = { at ->
                        val offset = layout?.getOffsetForPosition(at) ?: return@detectTapGestures
                        ranges.firstOrNull { offset in it.first }?.let { press(it.second) }
                    },
                )
            }
            .semantics {
                // Screen readers reach each verse's sheet as an action, as on the page.
                customActions = ranges.map { (_, verse) ->
                    CustomAccessibilityAction(actionLabel.replace("%1\$s", f.number(verse.ayah))) { press(verse); true }
                }
            },
    )
}

/** The end-of-verse ornament with the verse's number in Arabic-Indic digits, as the Hafs font draws it. */
private fun verseNumber(ayah: Int): String = "۝" + ayah.toString().map { '٠' + (it - '0') }.joinToString("")

/**
 * Quran Foundation's Uthmani text written the way the KFGQPC Hafs font expects (its own QPC encoding): the plain
 * sukun becomes the jazm (U+06E1), and the small high rounded zero (U+06DF) the font's rounded zero (U+0652), which it
 * otherwise draws as a loose ring after the letter. For display only; copied text stays as Quran Foundation gives it.
 */
fun hafsDisplay(uthmani: String): String = buildString(uthmani.length) {
    for (c in uthmani) {
        append(
            when (c) {
                'ْ' -> 'ۡ'
                '۟' -> 'ْ'
                else -> c
            },
        )
    }
}
