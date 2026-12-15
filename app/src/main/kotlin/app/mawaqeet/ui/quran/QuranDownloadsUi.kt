package app.mawaqeet.ui.quran

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import app.mawaqeet.R
import app.mawaqeet.MawaqeetApplication
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import app.mawaqeet.core.QuranIndex
import app.mawaqeet.core.StudyBook
import app.mawaqeet.core.StudyBooks
import app.mawaqeet.core.StudyKind
import app.mawaqeet.quran.PackState
import androidx.compose.ui.platform.LocalConfiguration
import app.mawaqeet.quran.MushafDownloadState
import app.mawaqeet.quran.QuranDownloads
import app.mawaqeet.ui.LocalDisplayFormatter
import app.mawaqeet.ui.adhkar.megabytes
import app.mawaqeet.ui.components.Card
import app.mawaqeet.ui.components.RowDivider
import app.mawaqeet.ui.components.RowText
import app.mawaqeet.ui.components.SectionTitle
import app.mawaqeet.ui.components.SwitchRow
import app.mawaqeet.ui.theme.LocalSkin
import app.mawaqeet.core.Reciters
import app.mawaqeet.core.SurahRecording
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** This process' whole-Mushaf download. */
@Composable
fun rememberQuranDownloads(): QuranDownloads {
    val context = LocalContext.current
    return remember { (context.applicationContext as MawaqeetApplication).quranDownloads }
}

/**
 * The offer on first opening the Quran tab: download the whole Mushaf now (with its size and the Wi-Fi rule), or read
 * page by page. Either answer is final; the download stays in Settings → «تنزيلات القرآن».
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuranDownloadOffer(downloads: QuranDownloads) {
    val prefs by downloads.prefs.collectAsState()
    val state by downloads.state.collectAsState()
    // Shown once the phone's files were looked at, and only if the Mushaf isn't all there.
    if (prefs.offerAnswered || state.onPhone == null || state.complete || state.active) return
    val format = LocalDisplayFormatter.current
    val skin = LocalSkin.current
    val answer = { download: Boolean ->
        downloads.updatePrefs { it.copy(offerAnswered = true) }
        if (download) downloads.start()
    }
    ModalBottomSheet(
        onDismissRequest = { answer(false) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Tile(R.drawable.ic_tab_quran, big = true)
            Text(stringResource(R.string.quran_offer_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.quran_offer_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.fillMaxWidth().background(skin.surfaceStrong, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.quran_offer_size), style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(R.string.quran_downloads_megabytes, format.megabytes(downloads.totalBytes)),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(prefs.wifiOnly, role = Role.Switch) { on -> downloads.updatePrefs { it.copy(wifiOnly = on) } },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.quran_downloads_wifi_only), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = prefs.wifiOnly, onCheckedChange = null)
            }
            Button(onClick = { answer(true) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.quran_offer_download))
            }
            OutlinedButton(onClick = { answer(false) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.quran_offer_later))
            }
            Text(
                stringResource(R.string.quran_offer_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Settings → «تنزيلات القرآن»: the space used, the Wi-Fi rule, and the Mushaf with its download, stop and delete. */
@Composable
fun ColumnScope.QuranDownloadsPage(downloads: QuranDownloads) {
    LaunchedEffect(downloads) { downloads.refresh() }
    val state by downloads.state.collectAsState()
    val prefs by downloads.prefs.collectAsState()
    val format = LocalDisplayFormatter.current
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val name = stringResource(R.string.quran_mushaf_name)
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.quran_mushaf_delete_title)) },
            text = { Text(stringResource(R.string.quran_mushaf_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    downloads.delete()
                }) { Text(stringResource(R.string.quran_mushaf_delete_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    val packs by downloads.packs.collectAsState()
    val recordings by downloads.recordings.collectAsState()
    val used = (state.onPhone?.bytes ?: 0L) + packs.values.sumOf { it.bytes } + recordings.sumOf { it.bytes }
    Card {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.quran_downloads_used), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(R.string.quran_downloads_megabytes, format.megabytes(used)), style = MaterialTheme.typography.titleSmall)
            }
            LinearProgressIndicator(
                progress = { (used.toFloat() / maxOf(downloads.totalBytes, used)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                drawStopIndicator = {},
            )
        }
        RowDivider()
        SwitchRow(
            stringResource(R.string.quran_downloads_wifi_only),
            stringResource(R.string.quran_downloads_wifi_only_summary),
            prefs.wifiOnly,
        ) { on -> downloads.updatePrefs { it.copy(wifiOnly = on) } }
    }
    SectionTitle(stringResource(R.string.quran_downloads_mushaf_group))
    Card {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val onPhone = state.onPhone
            val ready = onPhone?.pagesReady ?: 0
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                val detail = when {
                    state.phase == MushafDownloadState.Phase.DOWNLOADING ->
                        stringResource(R.string.quran_mushaf_downloading, format.number(ready * 100 / QuranIndex.PAGES))
                    state.phase == MushafDownloadState.Phase.WAITING ->
                        stringResource(if (prefs.wifiOnly) R.string.quran_mushaf_waiting_wifi else R.string.quran_mushaf_waiting)
                    state.phase == MushafDownloadState.Phase.FAILED -> stringResource(R.string.quran_mushaf_failed)
                    ready in 1 until QuranIndex.PAGES ->
                        stringResource(R.string.quran_mushaf_partial, format.number(ready), format.number(QuranIndex.PAGES))
                    else -> stringResource(R.string.quran_mushaf_detail, format.number(QuranIndex.PAGES), format.megabytes(downloads.totalBytes))
                }
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (state.active) {
                    LinearProgressIndicator(
                        progress = { ready.toFloat() / QuranIndex.PAGES },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        drawStopIndicator = {},
                    )
                }
            }
            when {
                state.active -> OutlinedButton(onClick = downloads::stop, modifier = Modifier.heightIn(min = 44.dp)) {
                    Text(stringResource(R.string.quran_mushaf_stop))
                }
                state.complete -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text(stringResource(R.string.quran_mushaf_ready), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
                state.phase == MushafDownloadState.Phase.FAILED -> Button(onClick = downloads::start, modifier = Modifier.heightIn(min = 44.dp)) {
                    Text(stringResource(R.string.quran_mushaf_retry))
                }
                ready > 0 -> Button(onClick = downloads::start, modifier = Modifier.heightIn(min = 44.dp)) {
                    Text(stringResource(R.string.quran_mushaf_continue))
                }
                onPhone != null -> FilledTonalIconButton(onClick = downloads::start, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ic_download), contentDescription = stringResource(R.string.quran_mushaf_download_named, name))
                }
            }
            if (!state.active && (onPhone?.bytes ?: 0L) > 0) {
                IconButton(onClick = { confirmDelete = true }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_trash),
                        contentDescription = stringResource(R.string.quran_mushaf_delete_named, name),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    // Books Quranpedia withdrew (#125) are no longer offered.
    val gone by downloads.withdrawn.collectAsState()
    SectionTitle(stringResource(R.string.quran_downloads_tafsir_group))
    PackGroup(StudyBooks.optional.filter { (it.kind == StudyKind.TAFSIR || it.kind == StudyKind.TRANSLATION) && it.key !in gone }, packs, prefs.wifiOnly, downloads)
    SectionTitle(stringResource(R.string.quran_downloads_irab_group))
    PackGroup(StudyBooks.optional.filter { (it.kind == StudyKind.IRAB || it.kind == StudyKind.WORDS) && it.key !in gone }, packs, prefs.wifiOnly, downloads)
    SectionTitle(stringResource(R.string.quran_downloads_study_group))
    PackGroup(StudyBooks.optional.filter { (it.kind == StudyKind.ASBAB || it.kind == StudyKind.AHKAM) && it.key !in gone }, packs, prefs.wifiOnly, downloads)
    SectionTitle(stringResource(R.string.quran_downloads_recitations_group))
    RecordingGroups(recordings, downloads)
}

/** The surah recordings on the phone (#128), a card per reciter, each surah with its size and delete. */
@Composable
private fun RecordingGroups(recordings: List<SurahRecording>, downloads: QuranDownloads) {
    val format = LocalDisplayFormatter.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    if (recordings.isEmpty()) {
        Card {
            Text(
                stringResource(R.string.quran_downloads_recitations_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        return
    }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    Reciters.all.firstOrNull { it.key == deleting }?.let { reciter ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.quran_recordings_delete_title, reciter.name(arabic))) },
            text = { Text(stringResource(R.string.quran_recordings_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    downloads.deleteRecordings(reciter)
                }) { Text(stringResource(R.string.quran_mushaf_delete_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        recordings.groupBy { it.reciter }.forEach { (reciter, surahs) ->
            val name = reciter.name(arabic)
            Card {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(
                                R.string.quran_recordings_reciter_detail,
                                pluralStringResource(R.plurals.quran_recordings_surahs, surahs.size, format.number(surahs.size)),
                                format.megabytes(surahs.sumOf { it.bytes }),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val all = stringResource(R.string.quran_recordings_delete_all_named, name)
                    TextButton(
                        onClick = { deleting = reciter.key },
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = all },
                    ) { Text(stringResource(R.string.quran_recordings_delete_all), color = MaterialTheme.colorScheme.error) }
                }
                surahs.forEach { recording ->
                    RowDivider()
                    val surahName = QuranIndex.surahName(recording.surah, arabic)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(surahName, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(
                            stringResource(R.string.quran_recordings_surah_detail, format.megabytes(recording.bytes)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        IconButton(onClick = { downloads.deleteRecording(reciter, recording.surah) }, modifier = Modifier.size(48.dp)) {
                            Icon(
                                painterResource(R.drawable.ic_trash),
                                contentDescription = stringResource(R.string.quran_recordings_delete_named, surahName, name),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Optional Study Books, each with its size and download, stop or delete. */
@Composable
private fun PackGroup(books: List<StudyBook>, packs: Map<String, PackState>, wifiOnly: Boolean, downloads: QuranDownloads) {
    val format = LocalDisplayFormatter.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    StudyBooks.byKey(deleting ?: "")?.let { book ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.quran_pack_delete_title, book.name(arabic))) },
            text = { Text(stringResource(R.string.quran_pack_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    downloads.deletePack(book)
                }) { Text(stringResource(R.string.quran_mushaf_delete_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    Card {
        books.forEachIndexed { i, book ->
            if (i > 0) RowDivider()
            val pack = packs[book.key]
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(book.name(arabic), style = MaterialTheme.typography.titleMedium)
                    val detail = when {
                        pack?.phase == MushafDownloadState.Phase.DOWNLOADING -> stringResource(R.string.quran_pack_downloading)
                        pack?.phase == MushafDownloadState.Phase.WAITING ->
                            stringResource(if (wifiOnly) R.string.quran_mushaf_waiting_wifi else R.string.quran_mushaf_waiting)
                        pack?.phase == MushafDownloadState.Phase.FAILED -> stringResource(R.string.quran_mushaf_failed)
                        pack?.onPhone == true -> stringResource(R.string.quran_pack_detail, book.author(arabic), format.megabytes(pack.bytes))
                        else -> stringResource(R.string.quran_pack_detail, book.author(arabic), format.megabytes(book.downloadBytes))
                    }
                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                when {
                    pack?.active == true -> OutlinedButton(onClick = { downloads.stopPack(book) }, modifier = Modifier.heightIn(min = 44.dp)) {
                        Text(stringResource(R.string.quran_mushaf_stop))
                    }
                    pack?.onPhone == true -> IconButton(onClick = { deleting = book.key }, modifier = Modifier.size(48.dp)) {
                        Icon(
                            painterResource(R.drawable.ic_trash),
                            contentDescription = stringResource(R.string.quran_mushaf_delete_named, book.name(arabic)),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    pack != null -> FilledTonalIconButton(onClick = { downloads.startPack(book) }, modifier = Modifier.size(48.dp)) {
                        Icon(painterResource(R.drawable.ic_download), contentDescription = stringResource(R.string.quran_mushaf_download_named, book.name(arabic)))
                    }
                }
            }
        }
    }
}

@Composable
private fun Tile(@DrawableRes icon: Int, big: Boolean = false) {
    val size = if (big) 52.dp else 40.dp
    Box(Modifier.size(size).background(LocalSkin.current.accentSoft, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(size / 2))
    }
}
