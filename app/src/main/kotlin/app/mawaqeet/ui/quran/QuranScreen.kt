package app.mawaqeet.ui.quran

import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mawaqeet.R
import app.mawaqeet.core.HighlightColour
import app.mawaqeet.core.Spreads
import app.mawaqeet.core.PageMode
import androidx.compose.runtime.key
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import app.mawaqeet.core.MushafPage
import app.mawaqeet.core.PageLine
import app.mawaqeet.core.PageResult
import app.mawaqeet.core.QuranIndex
import app.mawaqeet.ui.LocalDisplayFormatter
import app.mawaqeet.ui.theme.NotoKufiArabic
import androidx.compose.ui.text.font.Font
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import java.io.File

/** The colours of a Mushaf Page: the paper, the text, the gold rules and the quiet text in the margins. */
data class PagePaper(val paper: Color, val ink: Color, val rule: Color, val margin: Color) {
    companion object {
        val Beige = PagePaper(Color(0xFFF7EEDB), Color(0xFF1C1A16), Color(0xFFC9A86A), Color(0xFF7A6A4C))
        val White = PagePaper(Color(0xFFFFFFFF), Color(0xFF151515), Color(0xFFB9C9C5), Color(0xFF6E7F7B))
        val Night = PagePaper(Color(0xFF111B19), Color(0xFFECE6D6), Color(0xFF3E5E58), Color(0xFF9DB0AB))
    }
}

/** Opens a page: its layout and the file of its font, or why it can't be shown. Runs off the main thread. */
fun interface PageSource {
    fun load(page: Int): PageResult
}

/** Where a ready page's font lives on the phone. */
fun interface FontFiles {
    fun file(name: String): File
}

internal val HafsFont = FontFamily(Font(R.font.kfgqpc_hafs))

/** «بسم الله الرحمن الرحيم» in the King Fahd Complex's Hafs encoding. */
internal const val BISMILLAH = "بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ"

/**
 * The Quran tab: the Madinah Mushaf one page at a time, opened at [startPage] (the Last Read Page). Pages turn like an
 * Arabic book in either interface language: a left-to-right swipe brings the next page. [onPageSettled] gets each page
 * the reader stays on. A tap on the page calls [onTap] (to show or hide the bars).
 */
@Composable
fun QuranScreen(
    source: PageSource,
    fonts: FontFiles,
    startPage: Int,
    paper: PagePaper,
    onPageSettled: (Int) -> Unit,
    onTap: () -> Unit = {},
    pageMode: PageMode = PageMode.AUTO,
    jump: QuranJump? = null,
    /** The verse a long press chose; it is marked while its sheet is open. */
    selected: app.mawaqeet.core.VerseKey? = null,
    onVerseLongPress: (app.mawaqeet.core.VerseKey) -> Unit = {},
    /** The reader's highlighted verses (#122), drawn behind their words. */
    highlights: Map<app.mawaqeet.core.VerseKey, HighlightColour> = emptyMap(),
    /** The verse being recited (#126), marked like a chosen verse. */
    reciting: app.mawaqeet.core.VerseKey? = null,
    modifier: Modifier = Modifier,
) {
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onVerseLongPress)
    val handlers = remember { VerseHandlers({ tap() }, { longPress(it) }) }
    CompositionLocalProvider(LocalMarkedVerse provides (selected ?: reciting ?: jump?.verse), LocalVerseHandlers provides handlers, LocalHighlights provides highlights) {
    BoxWithConstraints(modifier.fillMaxSize().background(paper.paper)) {
        val facing = pageMode.facingPages(wide = maxWidth > maxHeight)
        // A new pager when the layout changes (turning the phone), opening where the reader is now.
        var current by remember { mutableIntStateOf(startPage.coerceIn(1, QuranIndex.PAGES)) }
        // Each jump moves the pager once; turning the phone afterwards keeps the page the reader is on.
        var handledJump by remember { mutableStateOf<Long?>(null) }
        key(facing) {
            val pager = rememberPagerState(initialPage = (if (facing) Spreads.of(current) else current) - 1) {
                if (facing) Spreads.COUNT else QuranIndex.PAGES
            }
            val settled by rememberUpdatedState(onPageSettled)
            // The index or search sent the reader to a page.
            LaunchedEffect(pager, jump) {
                val j = jump ?: return@LaunchedEffect
                if (j.serial == handledJump) return@LaunchedEffect
                handledJump = j.serial
                val target = j.page.coerceIn(1, QuranIndex.PAGES)
                current = target
                pager.scrollToPage((if (facing) Spreads.of(target) else target) - 1)
            }
            LaunchedEffect(pager) {
                snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { index ->
                    val page = if (facing) Spreads.pages(index + 1).first else index + 1
                    // On a spread the reader may be on either page; keep the one they came from when it is there.
                    if (!facing || Spreads.of(current) != index + 1) current = page
                    settled(current)
                }
            }
            // The Mushaf always reads right to left, whatever the interface language.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                HorizontalPager(state = pager, beyondViewportPageCount = 1, modifier = Modifier.fillMaxSize(), key = { it }) { index ->
                    if (facing) {
                        val (right, left) = Spreads.pages(index + 1)
                        FacingPages(right, left, source, fonts, paper, onTap)
                    } else {
                        SinglePage(index + 1, source, fonts, paper, onTap)
                    }
                }
            }
        }
    }
    }
}

/** What a tap and a long press on a verse's words do. */
private class VerseHandlers(val onTap: () -> Unit, val onLongPress: (app.mawaqeet.core.VerseKey) -> Unit)

private val LocalVerseHandlers = androidx.compose.runtime.staticCompositionLocalOf<VerseHandlers?> { null }

private val LocalHighlights = androidx.compose.runtime.compositionLocalOf<Map<app.mawaqeet.core.VerseKey, HighlightColour>> { emptyMap() }

/** A highlight's colour on the page: see-through, so the words stay as readable as on bare paper. */
fun HighlightColour.onPaper(night: Boolean): Color = when (this) {
    HighlightColour.AMBER -> Color(0xFFE0A246).copy(alpha = if (night) 0.40f else 0.34f)
    HighlightColour.TEAL -> (if (night) Color(0xFF5FB3A6) else Color(0xFF1F6F66)).copy(alpha = if (night) 0.34f else 0.22f)
    HighlightColour.ROSE -> Color(0xFFC96A78).copy(alpha = if (night) 0.40f else 0.30f)
    HighlightColour.SKY -> Color(0xFF508CC8).copy(alpha = if (night) 0.42f else 0.27f)
}

/** The verse the reader came to from the index or search, or chose by a long press: its words are marked on its page. */
private val LocalMarkedVerse = androidx.compose.runtime.compositionLocalOf<app.mawaqeet.core.VerseKey?> { null }

/** The widest a Mushaf Page gets, width over height, before it would look stretched. */
private const val PAGE_ASPECT = 0.7f

/** One page: it fills the screen upright; on a wide screen it fills the width at the page's shape and scrolls. */
@Composable
private fun SinglePage(number: Int, source: PageSource, fonts: FontFiles, paper: PagePaper, onTap: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth / maxHeight > PAGE_ASPECT) {
            val pageHeight = maxWidth / PAGE_ASPECT
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                PageSlot(number, source, fonts, paper, onTap, Modifier.fillMaxWidth().height(pageHeight))
            }
        } else {
            PageSlot(number, source, fonts, paper, onTap, Modifier.fillMaxSize())
        }
    }
}

/** Two facing pages meeting at the spine: the odd page on the right, the even page on the left. */
@Composable
private fun FacingPages(right: Int, left: Int, source: PageSource, fonts: FontFiles, paper: PagePaper, onTap: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val pageWidth = minOf(maxWidth / 2, maxHeight * PAGE_ASPECT)
        // The Row runs right to left, so the first page is the right-hand one.
        Row(Modifier.fillMaxHeight(), horizontalArrangement = Arrangement.Center) {
            PageSlot(right, source, fonts, paper, onTap, Modifier.width(pageWidth).fillMaxHeight())
            Box(Modifier.width(1.dp).fillMaxHeight().background(paper.rule.copy(alpha = 0.5f)))
            PageSlot(left, source, fonts, paper, onTap, Modifier.width(pageWidth).fillMaxHeight())
        }
    }
}

@Composable
private fun PageSlot(
    number: Int,
    source: PageSource,
    fonts: FontFiles,
    paper: PagePaper,
    onTap: () -> Unit,
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    var attempt by remember { mutableIntStateOf(0) }
    val result by produceState<PageResult?>(null, number, attempt) {
        value = withContext(Dispatchers.IO) { source.load(number) }
    }
    val tap = Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = onTap)
    Box(modifier.background(paper.paper).then(tap)) {
        when (val r = result) {
            null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = paper.rule)
                Text(stringResource(R.string.quran_page_loading), color = paper.margin, style = MaterialTheme.typography.bodyMedium)
            }
            PageResult.Unavailable -> Unavailable(number, paper) { attempt++ }
            is PageResult.Ready -> {
                val typeface = remember(r.ready.fontFile) {
                    runCatching { Typeface.createFromFile(fonts.file(r.ready.fontFile)) }.getOrNull()
                }
                if (typeface == null) Unavailable(number, paper) { attempt++ } else MushafPageView(r.ready.page, FontFamily(typeface), paper)
            }
        }
    }
}

@Composable
private fun Unavailable(number: Int, paper: PagePaper, onRetry: () -> Unit) {
    val f = LocalDisplayFormatter.current
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.quran_page_number, f.number(number)), color = paper.margin, style = MaterialTheme.typography.labelLarge)
        Text(
            stringResource(R.string.quran_page_unavailable_title),
            color = paper.ink,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.quran_page_unavailable_body),
            color = paper.margin,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        FilledTonalButton(onClick = onRetry, modifier = Modifier.height(48.dp)) { Text(stringResource(R.string.quran_retry)) }
    }
}

/**
 * One Mushaf Page as printed: the surah's cartouche, the juz in words and the hizb quarter at the top; the fifteen
 * lines inside the double gold frame, each justified edge to edge in the page's own font; the page number in a
 * medallion at the foot.
 */
@Composable
fun MushafPageView(page: MushafPage, font: FontFamily, paper: PagePaper, modifier: Modifier = Modifier) {
    val f = LocalDisplayFormatter.current
    val juzNames = stringArrayResource(R.array.quran_juz_names)
    val firstVerse = page.verses.first()
    val place = QuranIndex.placeOf(firstVerse)
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    val surahName = stringResource(R.string.quran_surah_title, QuranIndex.surahName(firstVerse.surah, arabic))
    val description = stringResource(R.string.quran_page_description, f.number(page.number), surahName)
    // Screen readers reach each verse's sheet through an action, as a long press does by touch.
    val handlers = LocalVerseHandlers.current
    val actionLabel = stringResource(R.string.quran_verse_action)
    val actions = remember(page, handlers, actionLabel, arabic) {
        if (handlers == null) emptyList() else page.verses.map { v ->
            androidx.compose.ui.semantics.CustomAccessibilityAction(
                actionLabel.format(f.number(v.ayah), QuranIndex.surahName(v.surah, arabic)),
            ) { handlers.onLongPress(v); true }
        }
    }
    BoxWithConstraints(
        modifier.fillMaxSize().background(paper.paper).semantics {
            contentDescription = description
            if (actions.isNotEmpty()) customActions = actions
        },
    ) {
        // The margins grow with the page, as a printed page's do: a phone page is the measure.
        val m = minOf(maxWidth / 393.dp, maxHeight / 760.dp).coerceIn(0.8f, 2.2f)
        val sidePad = (maxWidth * 0.045f).coerceAtLeast(10.dp)
        val top = 40.dp * m
        val bottom = 42.dp * m
        // Top: the surah cartouche (right) and the juz with the hizb quarter (left).
        Row(
            Modifier.fillMaxWidth().padding(horizontal = sidePad + 2.dp).padding(top = 9.dp * m),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cartouche(surahName, paper, m)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(juzNames[place.juz - 1], color = paper.ink, fontFamily = NotoKufiArabic, fontWeight = FontWeight.SemiBold, fontSize = 12.sp * m)
                QuarterPie(place.quarter, paper.rule, 18.dp * m)
                Text(stringResource(R.string.quran_hizb, f.number(place.hizb)), color = paper.margin, fontSize = 12.sp * m)
            }
        }
        // The frame and the lines.
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = sidePad, end = sidePad, top = top, bottom = bottom)
                .border(1.5.dp, paper.rule, RoundedCornerShape(3.dp))
                .padding(4.dp)
                .border(1.dp, paper.rule, RoundedCornerShape(2.dp))
                .padding(horizontal = sidePad * 0.5f, vertical = sidePad * 0.5f),
        ) {
            PageLines(page, font, paper)
        }
        // Foot: the page number in a medallion.
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp * m)) {
            Medallion(f.number(page.number), paper, 30.dp * m)
        }
    }
}

@Composable
private fun PageLines(page: MushafPage, font: FontFamily, paper: PagePaper) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val lineCount = page.lines.size
        val fullPage = page.number > 2
        val lineHeight = maxHeight / (if (fullPage) lineCount else lineCount + 4)
        val widthPx = with(density) { maxWidth.toPx() }
        // One font size for the whole page: the widest line just fills the frame, and no line is taller than its slot.
        val fontSize = remember(page, font, widthPx, lineHeight) {
            val probe = 40.sp
            val widest = page.lines.filterIsInstance<PageLine.Words>().maxOf { line ->
                measurer.measure(line.words.joinToString("") { it.glyph }, TextStyle(fontFamily = font, fontSize = probe)).size.width
            }.coerceAtLeast(1)
            val byWidth = probe.value * widthPx * (if (fullPage) 0.97f else 0.8f) / widest
            val byHeight = with(density) { (lineHeight * 0.62f).toSp().value }
            minOf(byWidth, byHeight).sp
        }
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = if (fullPage) Arrangement.SpaceBetween else Arrangement.Center,
        ) {
            val marked = LocalMarkedVerse.current
            val handlers = LocalVerseHandlers.current
            val highlights = LocalHighlights.current
            val night = paper == PagePaper.Night
            page.lines.forEach { line ->
                Box(Modifier.fillMaxWidth().height(lineHeight), contentAlignment = Alignment.Center) {
                    when (line) {
                        is PageLine.Words -> Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = if (fullPage) Arrangement.SpaceBetween else Arrangement.spacedBy(fontSize.value.dp * 0.3f, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            line.words.forEach { w ->
                                val highlight = highlights[w.verse]
                                val mark = when {
                                    w.verse == marked -> Modifier.background(paper.rule.copy(alpha = 0.3f), RoundedCornerShape(4.dp))
                                    highlight != null -> Modifier.background(highlight.onPaper(night), RoundedCornerShape(4.dp))
                                    else -> Modifier
                                }
                                // A long press on any word of a verse opens that verse's sheet; a tap still shows the bars.
                                val press = if (handlers == null) Modifier else Modifier.pointerInput(w.verse) {
                                    detectTapGestures(onTap = { handlers.onTap() }, onLongPress = { handlers.onLongPress(w.verse) })
                                }
                                Text(w.glyph, fontFamily = font, fontSize = fontSize, color = paper.ink, softWrap = false, maxLines = 1, modifier = mark.then(press))
                            }
                        }
                        is PageLine.SurahTitle -> SurahTitleBand(line.surah, paper, lineHeight)
                        is PageLine.Bismillah -> Text(
                            BISMILLAH, fontFamily = HafsFont, fontSize = fontSize * 0.95f, color = paper.ink, softWrap = false, maxLines = 1,
                        )
                        is PageLine.Blank -> Spacer(Modifier.height(lineHeight))
                    }
                }
            }
        }
    }
}

@Composable
private fun SurahTitleBand(surah: Int, paper: PagePaper, lineHeight: Dp) {
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    val name = stringResource(R.string.quran_surah_title, QuranIndex.surahName(surah, arabic))
    Box(
        Modifier
            .fillMaxWidth(0.82f)
            .height(lineHeight * 0.82f)
            .border(1.5.dp, paper.rule, RoundedCornerShape(50))
            .padding(3.dp)
            .border(1.dp, paper.rule, RoundedCornerShape(50)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name,
            color = paper.ink,
            fontFamily = NotoKufiArabic,
            fontWeight = FontWeight.SemiBold,
            fontSize = (lineHeight.value * 0.36f).sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun Cartouche(text: String, paper: PagePaper, m: Float) {
    Box(
        Modifier
            .border(1.5.dp, paper.rule, RoundedCornerShape(50))
            .padding(2.dp)
            .border(1.dp, paper.rule, RoundedCornerShape(50))
            .padding(horizontal = 14.dp * m, vertical = 1.dp),
    ) {
        Text(text, color = paper.ink, fontFamily = NotoKufiArabic, fontWeight = FontWeight.SemiBold, fontSize = 12.sp * m, maxLines = 1)
    }
}

/** A small circle filled by [quarter] quarters: where the page stands in its hizb. */
@Composable
internal fun QuarterPie(quarter: Int, color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val stroke = 1.3.dp.toPx()
        val inset = stroke / 2
        drawCircle(color, radius = this.size.minDimension / 2 - inset, style = Stroke(stroke))
        drawArc(
            color, startAngle = -90f, sweepAngle = 90f * quarter, useCenter = true,
            topLeft = Offset(inset, inset), size = Size(this.size.width - stroke, this.size.height - stroke),
        )
    }
}

@Composable
private fun Medallion(text: String, paper: PagePaper, size: Dp) {
    Box(
        Modifier
            .size(size)
            .border(1.5.dp, paper.rule, CircleShape)
            .padding(2.dp)
            .border(1.dp, paper.rule, CircleShape)
            .background(paper.paper, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = paper.ink, fontFamily = NotoKufiArabic, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.37f).sp)
    }
}

