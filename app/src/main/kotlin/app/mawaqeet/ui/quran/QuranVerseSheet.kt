package app.mawaqeet.ui.quran

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.annotation.DrawableRes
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

    /** The Study Books the tafsir sheet offers, in tab order. */
    fun books(): List<StudyBook>

    /** What [book] says about [verse] (fetching the book once if needed); null when it says nothing. */
    @Throws(IOException::class)
    fun study(book: StudyBook, verse: VerseKey): StudyEntry?
}

/** The verse sheet and tafsir over the app's [library]. */
fun libraryStudy(library: QuranLibrary): VerseStudy = object : VerseStudy {
    override fun text(verse: VerseKey): String? =
        library.verseText(verse) ?: runCatching { library.ensureText() }.getOrNull()?.let { library.verseText(verse) }

    // Al-Muyassar is always offered (it comes with the Mushaf); optional packs (#121) join once downloaded.
    override fun books(): List<StudyBook> = StudyBooks.all.filter { it == StudyBooks.MUYASSAR || library.hasBook(it) }

    override fun study(book: StudyBook, verse: VerseKey): StudyEntry? {
        library.ensureBook(book)
        return library.study(book, verse)
    }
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
 * The sheet a long press on a verse opens: the verse, then tafsir, copy and share. Tafsir opens the study view in the
 * same sheet, on the reader's default book ([defaultTafsir]). [onVerse] moves the sheet to a neighbouring verse.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuranVerseSheet(
    verse: VerseKey,
    study: VerseStudy,
    defaultTafsir: Int,
    onVerse: (VerseKey) -> Unit,
    onDismiss: () -> Unit,
) {
    var tafsir by rememberSaveable { mutableStateOf(false) }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = tafsir)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            if (tafsir) {
                TafsirView(verse, study, defaultTafsir, onVerse)
            } else {
                VerseActions(verse, study, onTafsir = { tafsir = true })
            }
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
private fun VerseActions(verse: VerseKey, study: VerseStudy, onTafsir: () -> Unit) {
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionTile(R.drawable.ic_book, stringResource(R.string.quran_verse_tafsir), enabled = true, Modifier.weight(1f), onTafsir)
            ActionTile(R.drawable.ic_copy, stringResource(R.string.quran_verse_copy), enabled = shared != null, Modifier.weight(1f)) {
                copy(context, shared!!, copied)
            }
            ActionTile(R.drawable.ic_share, shareTitle, enabled = shared != null, Modifier.weight(1f)) {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shared)
                context.startActivity(Intent.createChooser(send, shareTitle))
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
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha), maxLines = 1)
    }
}

/** The study view: a tab per book (its name and author), what it says about the verse, and the verses either side. */
@Composable
private fun TafsirView(verse: VerseKey, study: VerseStudy, defaultTafsir: Int, onVerse: (VerseKey) -> Unit) {
    val f = LocalDisplayFormatter.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    val books = remember(study) { study.books() }
    var tab by rememberSaveable { mutableIntStateOf(books.indexOfFirst { it.id == defaultTafsir }.coerceAtLeast(0)) }
    var attempt by remember { mutableIntStateOf(0) }
    val book = books[tab.coerceIn(books.indices)]
    // Null while loading; failure when the book can't be had.
    val entry by produceState<Result<StudyEntry?>?>(null, verse, book, attempt) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { study.study(book, verse) } }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        VerseTitle(verse)
        PrimaryScrollableTabRow(selectedTabIndex = tab, containerColor = Color.Transparent, edgePadding = 0.dp) {
            books.forEachIndexed { i, b ->
                Tab(i == tab, onClick = { tab = i }) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(b.name(arabic), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(b.author(arabic), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 460.dp)) {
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
                    stringResource(R.string.quran_tafsir_none),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> {
                    val e = r.getOrThrow()!!
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (e.grouped) {
                            Text(
                                stringResource(R.string.quran_tafsir_covers, f.number(e.verses.first), f.number(e.verses.last)),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(e.text, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 30.sp))
                    }
                }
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
