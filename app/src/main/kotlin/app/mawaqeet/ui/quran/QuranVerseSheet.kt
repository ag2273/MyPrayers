package app.mawaqeet.ui.quran

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.text.style.TextDirection
import app.mawaqeet.core.StudyKind
import app.mawaqeet.quran.MushafDownloadState
import app.mawaqeet.quran.PackState
import app.mawaqeet.ui.adhkar.megabytes
import app.mawaqeet.ui.components.Segment
import app.mawaqeet.ui.components.SegmentedChoice
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mawaqeet.R
import app.mawaqeet.core.QuranIndex
import app.mawaqeet.core.QuranLibrary
import app.mawaqeet.core.StudyBook
import app.mawaqeet.core.StudyBooks
import app.mawaqeet.core.StudyEntry
import app.mawaqeet.core.VerseKey
import app.mawaqeet.ui.LocalDisplayFormatter
import app.mawaqeet.ui.theme.LocalSkin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** What the verse sheet reads: a verse's text and what the Study Books say about it. Calls block and may go online. */
interface VerseStudy {
    /** The verse's Uthmani text, fetching the Quran's text once if needed; null when that fails. */
    fun text(verse: VerseKey): String?

    /**
     * What [book] says about [verse]; null when it says nothing. Al-Muyassar is fetched once if needed; an optional pack
     * is read only once it is downloaded.
     */
    @Throws(IOException::class)
    fun study(book: StudyBook, verse: VerseKey): StudyEntry?
}

/** The verse sheet and tafsir over the app's [library]. */
fun libraryStudy(library: QuranLibrary): VerseStudy = object : VerseStudy {
    override fun text(verse: VerseKey): String? =
        library.verseText(verse) ?: runCatching { library.ensureText() }.getOrNull()?.let { library.verseText(verse) }

    override fun study(book: StudyBook, verse: VerseKey): StudyEntry? {
        if (book == StudyBooks.MUYASSAR) library.ensureBook(book)
        else if (!library.hasBook(book)) throw IOException("${book.key} isn't downloaded")
        return library.study(book, verse)
    }
}

/** The study view's sections; each opens from its own button in the verse sheet. English meanings sit with tafsir. */
enum class StudySection(@StringRes val label: Int, val kinds: Set<StudyKind>) {
    TAFSIR(R.string.quran_verse_tafsir, setOf(StudyKind.TAFSIR, StudyKind.TRANSLATION)),
    ASBAB(R.string.quran_verse_asbab, setOf(StudyKind.ASBAB)),
    AHKAM(R.string.quran_verse_ahkam, setOf(StudyKind.AHKAM)),
    ;

    val books: List<StudyBook> get() = StudyBooks.all.filter { it.kind in kinds }
}

/** The optional packs as the verse sheet sees them: what is on the phone, the downloads, and how to start one. */
data class StudyPacks(
    val states: Map<String, PackState> = emptyMap(),
    val wifiOnly: Boolean = true,
    val onDownload: (StudyBook) -> Unit = {},
) {
    /** Whether [book] can be read now; al-Muyassar comes with the Mushaf (or is fetched the first time). */
    fun ready(book: StudyBook): Boolean = book == StudyBooks.MUYASSAR || states[book.key]?.onPhone == true
}

private val HafsVerse = FontFamily(Font(R.font.kfgqpc_hafs))

/** «﴿…﴾ [البقرة: ٢٥٥]»: the verse as it is copied and shared. */
@Composable
private fun shareText(verse: VerseKey, text: String): String {
    val f = LocalDisplayFormatter.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    return stringResource(R.string.quran_verse_share_text, text, QuranIndex.surahName(verse.surah, arabic), f.number(verse.ayah))
}

/**
 * The sheet a long press on a verse opens: the verse, then tafsir, asbab al-nuzul, rulings, copy and share. Each study
 * button opens the study view in the same sheet on its section; tafsir opens on the reader's default book
 * ([defaultTafsir]). [onVerse] moves the sheet to a neighbouring verse.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuranVerseSheet(
    verse: VerseKey,
    study: VerseStudy,
    defaultTafsir: Int,
    packs: StudyPacks,
    onVerse: (VerseKey) -> Unit,
    onDismiss: () -> Unit,
) {
    var section by rememberSaveable { mutableStateOf<StudySection?>(null) }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = section != null)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        VerseSheetContent(verse, study, defaultTafsir, packs, section, onSection = { section = it }, onVerse = onVerse)
    }
}

/** What the verse sheet holds: the verse and its tools, or the study view on [section]. */
@Composable
internal fun VerseSheetContent(
    verse: VerseKey,
    study: VerseStudy,
    defaultTafsir: Int,
    packs: StudyPacks,
    section: StudySection?,
    onSection: (StudySection) -> Unit,
    onVerse: (VerseKey) -> Unit,
) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
        if (section != null) {
            StudyView(verse, study, section, defaultTafsir, packs, onSection = onSection, onVerse = onVerse)
        } else {
            VerseActions(verse, study, onStudy = onSection)
        }
    }
}

@Composable
private fun VerseTitle(verse: VerseKey) {
    val f = LocalDisplayFormatter.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    Text(
        stringResource(R.string.quran_verse_title, QuranIndex.surahName(verse.surah, arabic), f.number(verse.ayah)),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun VerseActions(verse: VerseKey, study: VerseStudy, onStudy: (StudySection) -> Unit) {
    val context = LocalContext.current
    val text by produceState<String?>(null, verse) { value = withContext(Dispatchers.IO) { study.text(verse) } }
    val shared = text?.let { shareText(verse, it) }
    val copied = stringResource(R.string.quran_verse_copied)
    val shareTitle = stringResource(R.string.quran_verse_share)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        VerseTitle(verse)
        if (text != null) {
            Text(
                text!!,
                fontFamily = HafsVerse,
                fontSize = 24.sp,
                lineHeight = 44.sp,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
            )
        }
        // Four to a row, as on the design; the later tools (i'rab, bookmarks, notes, recitation) join this grid.
        val tiles = listOf<@Composable (Modifier) -> Unit>(
            { m -> ActionTile(R.drawable.ic_book, stringResource(R.string.quran_verse_tafsir), true, m) { onStudy(StudySection.TAFSIR) } },
            { m -> ActionTile(R.drawable.ic_info, stringResource(R.string.quran_verse_asbab), true, m) { onStudy(StudySection.ASBAB) } },
            { m -> ActionTile(R.drawable.ic_scale, stringResource(R.string.quran_verse_ahkam), true, m) { onStudy(StudySection.AHKAM) } },
            { m ->
                // Copy and share share one tile, as on the design; it opens a small menu with both.
                var menu by remember { mutableStateOf(false) }
                Box(m) {
                    ActionTile(R.drawable.ic_share, stringResource(R.string.quran_verse_copy_share), shared != null, Modifier.fillMaxSize()) { menu = true }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.quran_verse_copy)) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                menu = false
                                copy(context, shared!!, copied)
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                        DropdownMenuItem(
                            text = { Text(shareTitle) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_share), contentDescription = null, modifier = Modifier.size(20.dp)) },
                            onClick = {
                                menu = false
                                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shared)
                                context.startActivity(Intent.createChooser(send, shareTitle))
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            },
        )
        tiles.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { tile -> tile(Modifier.weight(1f).fillMaxHeight()) }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private fun copy(context: Context, text: String, copied: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(copied, text))
    // Android 13 and later confirm a copy on their own.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
}

@Composable
private fun ActionTile(@DrawableRes icon: Int, label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val skin = LocalSkin.current
    val alpha = if (enabled) 1f else 0.4f
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, skin.line, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/**
 * The study view: the three sections, a tab per book of the section that can be read now (its name and author), what
 * it says about the verse, and the verses either side. Books not downloaded yet are listed under «كتب أخرى» with
 * their size and a download button; with none downloaded, the list is the whole view.
 */
@Composable
private fun StudyView(
    verse: VerseKey,
    study: VerseStudy,
    section: StudySection,
    defaultTafsir: Int,
    packs: StudyPacks,
    onSection: (StudySection) -> Unit,
    onVerse: (VerseKey) -> Unit,
) {
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    val ready = section.books.filter(packs::ready)
    val missing = section.books.filterNot(packs::ready)
    // A tab per readable book, then «كتب أخرى» while any book of the section is missing.
    val tabs: List<StudyBook?> = ready + if (missing.isNotEmpty()) listOf(null) else emptyList()
    var chosen by rememberSaveable(section) {
        mutableStateOf(if (section == StudySection.TAFSIR) ready.firstOrNull { it.id == defaultTafsir }?.key else null)
    }
    val book = ready.firstOrNull { it.key == chosen } ?: if (chosen == MORE) null else ready.firstOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        VerseTitle(verse)
        SegmentedChoice(StudySection.entries.map { s -> Segment(stringResource(s.label), s == section) { onSection(s) } })
        if (ready.isNotEmpty()) {
            val selected = tabs.indexOf(book).coerceAtLeast(0)
            PrimaryScrollableTabRow(selectedTabIndex = selected, containerColor = Color.Transparent, edgePadding = 0.dp) {
                tabs.forEachIndexed { i, b ->
                    Tab(i == selected, onClick = { chosen = b?.key ?: MORE }) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                b?.name(arabic) ?: stringResource(R.string.quran_study_more),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                            Text(
                                b?.author(arabic) ?: stringResource(R.string.quran_study_more_detail, missing.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 460.dp)) {
            if (book == null) {
                PackList(section, missing, packs, noneReady = ready.isEmpty())
            } else {
                StudyText(verse, study, book, section)
            }
        }
        // The verses either side, in reading order: in Arabic the next verse sits on the left.
        val id = QuranIndex.verseId(verse)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { onVerse(QuranIndex.verseOf(id - 1)) }, enabled = id > 1, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.quran_tafsir_previous))
            }
            TextButton(onClick = { onVerse(QuranIndex.verseOf(id + 1)) }, enabled = id < QuranIndex.VERSES, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.quran_tafsir_next))
            }
        }
    }
}

/** The «كتب أخرى» tab's key. */
private const val MORE = "+"

@Composable
private fun BoxScope.StudyText(verse: VerseKey, study: VerseStudy, book: StudyBook, section: StudySection) {
    val f = LocalDisplayFormatter.current
    var attempt by remember { mutableIntStateOf(0) }
    // Null while loading; failure when the book can't be had.
    val entry by produceState<Result<StudyEntry?>?>(null, verse, book, attempt) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { study.study(book, verse) } }
    }
    val r = entry
    when {
        r == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
        r.isFailure -> Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.quran_tafsir_unavailable_title), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                stringResource(R.string.quran_tafsir_unavailable_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            FilledTonalButton(onClick = { attempt++ }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.quran_retry)) }
        }
        r.getOrNull() == null -> Text(
            stringResource(if (section == StudySection.ASBAB) R.string.quran_asbab_none else R.string.quran_tafsir_none),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center),
        )
        else -> {
            val e = r.getOrThrow()!!
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (e.grouped) {
                    val covers = if (section == StudySection.ASBAB) R.string.quran_asbab_covers else R.string.quran_tafsir_covers
                    Text(
                        stringResource(covers, f.number(e.verses.first), f.number(e.verses.last)),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                // English meanings read left to right whatever the app's language.
                Text(
                    e.text,
                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 30.sp, textDirection = TextDirection.Content),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** The books of [section] not on the phone yet, each with its download size and a download button. */
@Composable
private fun PackList(section: StudySection, missing: List<StudyBook>, packs: StudyPacks, noneReady: Boolean) {
    val f = LocalDisplayFormatter.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    val skin = LocalSkin.current
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val intro = when {
            !noneReady -> R.string.quran_study_more_intro
            section == StudySection.ASBAB -> R.string.quran_asbab_missing
            section == StudySection.AHKAM -> R.string.quran_ahkam_missing
            else -> R.string.quran_study_more_intro
        }
        Text(stringResource(intro), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        missing.forEach { book ->
            val state = packs.states[book.key]
            Row(
                Modifier
                    .fillMaxWidth()
                    .border(1.dp, skin.line, RoundedCornerShape(16.dp))
                    .heightIn(min = 64.dp)
                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(book.name(arabic), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val detail = when (state?.phase) {
                        MushafDownloadState.Phase.DOWNLOADING -> stringResource(R.string.quran_pack_downloading)
                        MushafDownloadState.Phase.WAITING ->
                            stringResource(if (packs.wifiOnly) R.string.quran_mushaf_waiting_wifi else R.string.quran_mushaf_waiting)
                        MushafDownloadState.Phase.FAILED -> stringResource(R.string.quran_mushaf_failed)
                        else -> stringResource(R.string.quran_pack_detail, book.author(arabic), f.megabytes(book.downloadBytes))
                    }
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (state?.active == true) {
                    CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.5.dp)
                } else {
                    FilledTonalIconButton(onClick = { packs.onDownload(book) }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_download),
                            contentDescription = stringResource(R.string.quran_mushaf_download_named, book.name(arabic)),
                        )
                    }
                }
            }
        }
        Text(
            stringResource(if (packs.wifiOnly) R.string.quran_pack_wifi_note else R.string.quran_pack_data_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
