package app.mawaqeet.ui.quran

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import app.mawaqeet.ui.components.FitsLine
import app.mawaqeet.R
import app.mawaqeet.core.ArabicText
import app.mawaqeet.core.QuranIndex
import app.mawaqeet.core.SearchHit
import app.mawaqeet.core.VerseKey
import app.mawaqeet.ui.LocalDisplayFormatter
import app.mawaqeet.ui.theme.LocalSkin
import app.mawaqeet.ui.theme.NotoKufiArabic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Where the reader is sent: a page and, when they came for a verse, that verse to mark on it. */
data class QuranJump(val page: Int, val verse: VerseKey? = null, val serial: Long = System.nanoTime())

/** The page each surah and each hizb quarter opens on, read from the Mushaf layout. */
class QuranPages(private val surahs: List<Int>, private val rubs: List<Int>) {
    fun surah(surah: Int): Int = surahs[surah - 1]
    fun rub(rub: Int): Int = rubs[rub - 1]

    /** The surah being read on [page]: the last one that opens on it or before it. */
    fun surahOn(page: Int): Int = surahs.indexOfLast { it <= page } + 1

    /** The juz [page] belongs to: the last quarter that opens on it or before it. */
    fun juzOn(page: Int): Int = (rubs.indexOfLast { it <= page }.coerceAtLeast(0)) / 8 + 1
}

/** What the index and search read from the Quran Library. Both run off the main thread and may fail offline. */
interface QuranFinder {
    /** The pages of every surah and quarter, or null when the layout isn't on the phone and can't be fetched. */
    fun pages(): QuranPages?

    /** Verses holding every typed word. Throws when the text isn't on the phone and can't be fetched. */
    fun search(query: String): List<SearchHit>
}

/** How many results a search shows at most. */
const val SEARCH_LIMIT = 200

internal val HafsText = FontFamily(Font(R.font.kfgqpc_hafs))

/** The bar over the page once it is tapped: where the reader is, and the way to the index, search, «علاماتي» and text mode. */
@Composable
fun QuranToolsBar(
    title: String,
    /** A second, smaller line under [title]: the juz. */
    subtitle: String? = null,
    onIndex: () -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    onMarks: () -> Unit = {},
    onTextMode: () -> Unit = {},
    /** Recites from the top of the page (#126); null hides the button. */
    onRecite: (() -> Unit)? = null,
) {
    val skin = LocalSkin.current
    Row(
        modifier
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            // Opaque: the page's own header must not show through.
            .background(MaterialTheme.colorScheme.surface)
            .background(skin.surface)
            .border(1.dp, skin.line, RoundedCornerShape(20.dp))
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The surah over its juz, each on its own line and stepped down to fit whole: five buttons share the bar, so one
        // line holding both was cut off. The column is one item for screen readers.
        Column(
            Modifier.weight(1f).padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.Center,
        ) {
            val titleStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold, lineHeight = TextUnit.Unspecified)
            Text(title, style = titleStyle, maxLines = 1, autoSize = FitsLine(titleStyle.fontSize * 0.7f, titleStyle.fontSize))
            if (subtitle != null) {
                val subStyle = MaterialTheme.typography.labelMedium.copy(lineHeight = TextUnit.Unspecified)
                Text(
                    subtitle,
                    style = subStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    autoSize = FitsLine(subStyle.fontSize * 0.75f, subStyle.fontSize),
                )
            }
        }
        IconButton(onClick = onIndex) {
            Icon(painterResource(R.drawable.ic_list), contentDescription = stringResource(R.string.quran_tools_index), modifier = Modifier.size(22.dp))
        }
        IconButton(onClick = onSearch) {
            Icon(painterResource(R.drawable.ic_search), contentDescription = stringResource(R.string.quran_tools_search), modifier = Modifier.size(22.dp))
        }
        IconButton(onClick = onMarks) {
            Icon(painterResource(R.drawable.ic_bookmark), contentDescription = stringResource(R.string.quran_tools_marks), modifier = Modifier.size(22.dp))
        }
        if (onRecite != null) {
            IconButton(onClick = onRecite) {
                Icon(painterResource(R.drawable.ic_headphones), contentDescription = stringResource(R.string.quran_tools_recite), modifier = Modifier.size(22.dp))
            }
        }
        IconButton(onClick = onTextMode) {
            Icon(painterResource(R.drawable.ic_text_mode), contentDescription = stringResource(R.string.quran_tools_text_mode), modifier = Modifier.size(22.dp))
        }
    }
}

/** «سورة البقرة · الجزء الأول» for [page], or the page number until the layout is known. */
@Composable
fun quranPlaceTitle(page: Int, pages: QuranPages?): String {
    val f = LocalDisplayFormatter.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    if (pages == null) return stringResource(R.string.quran_page_number, f.number(page))
    val surah = stringResource(R.string.quran_surah_title, QuranIndex.surahName(pages.surahOn(page), arabic))
    val juz = stringArrayResource(R.array.quran_juz_names)[pages.juzOn(page) - 1]
    return stringResource(R.string.quran_place, surah, juz)
}

/** The surah of [page] and its juz on two lines for the tools bar, or the page number alone until the layout is known. */
@Composable
fun quranPlaceLines(page: Int, pages: QuranPages?): Pair<String, String?> {
    val f = LocalDisplayFormatter.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    if (pages == null) return stringResource(R.string.quran_page_number, f.number(page)) to null
    val surah = stringResource(R.string.quran_surah_title, QuranIndex.surahName(pages.surahOn(page), arabic))
    val juz = stringArrayResource(R.array.quran_juz_names)[pages.juzOn(page) - 1]
    return surah to juz
}

@Composable
internal fun PanelHeader(title: String, onClose: () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.quran_close), modifier = Modifier.size(22.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() },
        )
        actions()
    }
}

@Composable
private fun Unavailable(title: Int, body: Int, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            stringResource(body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        FilledTonalButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.quran_retry)) }
    }
}

@Composable
private fun Loading(text: String? = null) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        if (text != null) Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Loads the surah and quarter pages, again on each retry. Null while loading; Result.failure when offline. */
@Composable
private fun rememberPages(finder: QuranFinder, attempt: Int): Result<QuranPages>? {
    val state by produceState<Result<QuranPages>?>(null, finder, attempt) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching { finder.pages() }.getOrNull()?.let { Result.success(it) } ?: Result.failure(IllegalStateException())
        }
    }
    return state
}

/**
 * The index: every surah with where it was revealed, its verse count and its page; every juz with its two hizbs and
 * their quarters; and «اذهب إلى صفحة». Choosing one calls [onOpen] with its page.
 */
@Composable
fun QuranIndexScreen(finder: QuranFinder, onOpen: (QuranJump) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    var attempt by remember { mutableIntStateOf(0) }
    val pages = rememberPages(finder, attempt)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var goTo by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        PanelHeader(stringResource(R.string.quran_tools_index), onClose) {
            if (pages?.isSuccess == true) {
                TextButton(onClick = { goTo = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.quran_index_go_to_page))
                }
            }
        }
        when {
            pages == null -> Loading()
            pages.isFailure -> Unavailable(R.string.quran_index_unavailable_title, R.string.quran_index_unavailable_body) { attempt++ }
            else -> {
                val p = pages.getOrThrow()
                PrimaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
                    Tab(tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.quran_index_surahs)) })
                    Tab(tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.quran_index_juz)) })
                }
                if (tab == 0) SurahList(p, onOpen) else JuzList(p, onOpen)
                if (goTo) GoToPageDialog(p, onDismiss = { goTo = false }) { page -> goTo = false; onOpen(QuranJump(page)) }
            }
        }
    }
}

@Composable
private fun SurahList(pages: QuranPages, onOpen: (QuranJump) -> Unit) {
    val f = LocalDisplayFormatter.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
        items((1..QuranIndex.SURAHS).toList(), key = { it }) { surah ->
            val page = pages.surah(surah)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(QuranJump(page, VerseKey(surah, 1))) }
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                NumberBadge(f.number(surah))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.quran_surah_title, QuranIndex.surahName(surah, arabic)),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = if (arabic) NotoKufiArabic else null,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        stringResource(
                            R.string.quran_index_surah_detail,
                            stringResource(if (QuranIndex.isMakki(surah)) R.string.quran_makki else R.string.quran_madani),
                            f.number(QuranIndex.versesIn(surah)),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(f.number(page), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun NumberBadge(text: String) {
    val skin = LocalSkin.current
    Box(
        Modifier.size(38.dp).border(1.5.dp, skin.line, CircleShape).background(skin.surface, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun JuzList(pages: QuranPages, onOpen: (QuranJump) -> Unit) {
    val f = LocalDisplayFormatter.current
    val juzNames = stringArrayResource(R.array.quran_juz_names)
    val skin = LocalSkin.current
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items((1..30).toList(), key = { it }) { juz ->
            val first = 8 * juz - 7
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(skin.surface)
                    .border(1.dp, skin.line, RoundedCornerShape(18.dp)),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(QuranJump(pages.rub(first), QuranIndex.rubStart(first))) }
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(juzNames[juz - 1], style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(f.number(pages.rub(first)), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                for (h in 0..1) {
                    val hizb = 2 * juz - 1 + h
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            stringResource(R.string.quran_hizb, f.number(hizb)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.widthIn(min = 64.dp),
                        )
                        for (q in 1..4) {
                            val rub = 4 * (hizb - 1) + q
                            QuarterChip(q, hizb, pages.rub(rub), Modifier.weight(1f)) {
                                onOpen(QuranJump(pages.rub(rub), QuranIndex.rubStart(rub)))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuarterChip(quarter: Int, hizb: Int, page: Int, modifier: Modifier, onClick: () -> Unit) {
    val f = LocalDisplayFormatter.current
    val skin = LocalSkin.current
    val description = stringResource(R.string.quran_index_quarter, f.number(quarter), f.number(hizb), f.number(page))
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, skin.line, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .heightIn(min = 44.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
    ) {
        QuarterPie(quarter, MaterialTheme.colorScheme.primary, 14.dp)
        Text(f.number(page), style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
private fun GoToPageDialog(pages: QuranPages, onDismiss: () -> Unit, onGo: (Int) -> Unit) {
    val f = LocalDisplayFormatter.current
    var text by rememberSaveable { mutableStateOf("") }
    val number = ArabicText.parseNumber(text)
    val valid = number != null && number in 1..QuranIndex.PAGES
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.quran_index_go_to_page)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(4) },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.quran_go_range, f.number(1), f.number(QuranIndex.PAGES))) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { if (valid) onGo(number!!) }),
                    isError = text.isNotEmpty() && !valid,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                val note = when {
                    valid -> quranPlaceTitle(number!!, pages)
                    text.isNotEmpty() -> stringResource(R.string.quran_go_invalid, f.number(1), f.number(QuranIndex.PAGES))
                    else -> null
                }
                if (note != null) {
                    Text(
                        note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (valid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onGo(number!!) }, enabled = valid) { Text(stringResource(R.string.quran_go_open)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.quran_go_cancel)) } },
    )
}

/**
 * Search: verses that hold every typed word, typed without tashkeel. Each result shows its surah, verse and page,
 * with the matching words marked in the Uthmani text; choosing one calls [onOpen] with that verse to mark.
 */
@Composable
fun QuranSearchScreen(finder: QuranFinder, onOpen: (QuranJump) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val f = LocalDisplayFormatter.current
    var query by rememberSaveable { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val terms = ArabicText.normalize(query)
    // Null while searching; failure when the text can't be had.
    val results by produceState<Result<List<SearchHit>>?>(Result.success(emptyList()), terms, attempt) {
        if (terms.length < 2) {
            value = Result.success(emptyList())
            return@produceState
        }
        value = null
        delay(250)
        value = withContext(Dispatchers.IO) { runCatching { finder.search(query) } }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        PanelHeader(stringResource(R.string.quran_tools_search), onClose)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.quran_search_field)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(20.dp)) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.quran_close), modifier = Modifier.size(18.dp))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focus),
        )
        val r = results
        when {
            terms.length < 2 -> Text(
                stringResource(R.string.quran_search_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            r == null -> Loading(stringResource(R.string.quran_searching))
            r.isFailure -> Unavailable(R.string.quran_search_unavailable_title, R.string.quran_search_unavailable_body) { attempt++ }
            else -> {
                val hits = r.getOrThrow()
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Text(
                            when {
                                hits.isEmpty() -> stringResource(R.string.quran_search_none)
                                hits.size >= SEARCH_LIMIT -> stringResource(R.string.quran_search_more, f.number(SEARCH_LIMIT))
                                else -> stringResource(R.string.quran_search_count, f.number(hits.size))
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                    items(hits, key = { it.verse.toString() }) { hit -> SearchResult(hit, onOpen) }
                }
            }
        }
    }
}

@Composable
private fun SearchResult(hit: SearchHit, onOpen: (QuranJump) -> Unit) {
    val f = LocalDisplayFormatter.current
    val skin = LocalSkin.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    val mark = MaterialTheme.colorScheme.primary
    val text = remember(hit, mark) { markedVerse(hit, mark) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(skin.surface)
            .border(1.dp, skin.line, RoundedCornerShape(18.dp))
            .clickable(enabled = hit.page != null) { onOpen(QuranJump(hit.page!!, hit.verse)) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.quran_verse_ref, QuranIndex.surahName(hit.verse.surah, arabic), f.number(hit.verse.ayah)),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (hit.page != null) {
                Text(
                    stringResource(R.string.quran_page_number, f.number(hit.page!!)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.heightIn(min = 0.dp))
        Text(
            text,
            fontFamily = HafsText,
            fontSize = 22.sp,
            lineHeight = 40.sp,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyLarge.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Rtl),
        )
    }
}

/** The verse's words with the matching ones in [mark]. */
private fun markedVerse(hit: SearchHit, mark: Color): AnnotatedString = buildAnnotatedString {
    hit.words.forEachIndexed { i, word ->
        if (i > 0) append(' ')
        if (i in hit.matched) {
            pushStyle(SpanStyle(color = mark, background = mark.copy(alpha = 0.12f)))
            append(hafsDisplay(word))
            pop()
        } else {
            append(hafsDisplay(word))
        }
    }
}

/** The index and search over the app's [library]: the layout and the text are fetched on first use if missing. */
fun libraryFinder(library: app.mawaqeet.core.QuranLibrary): QuranFinder = object : QuranFinder {
    override fun pages(): QuranPages? {
        runCatching { library.ensureLayout() }
        val surahs = (1..QuranIndex.SURAHS).map { library.surahPage(it) ?: return null }
        val rubs = (1..240).map { library.rubPage(it) ?: return null }
        return QuranPages(surahs, rubs)
    }

    override fun search(query: String): List<SearchHit> = library.search(query, SEARCH_LIMIT)
}
