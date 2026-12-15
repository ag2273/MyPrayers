package app.mawaqeet.ui.quran

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mawaqeet.R
import app.mawaqeet.core.QuranIndex
import app.mawaqeet.core.Reciter
import app.mawaqeet.core.Reciters
import app.mawaqeet.quran.RecordingDownload
import app.mawaqeet.ui.LocalDisplayFormatter
import app.mawaqeet.ui.adhkar.megabytes
import app.mawaqeet.ui.theme.LocalSkin

/** The surah being recited, and for each reciter its download size (null until known) and where its download stands. */
data class ReciterChoices(
    val surah: Int,
    val chosen: Reciter,
    val sizes: Map<Reciter, Long?>,
    val onPhone: Set<Reciter>,
    val downloads: Map<Reciter, RecordingDownload>,
    val wifiOnly: Boolean,
)

/** The reciter sheet over the reader, opened from the player bar (#127, #128). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuranReciterSheet(
    choices: ReciterChoices,
    onPick: (Reciter) -> Unit,
    onDownload: (Reciter) -> Unit,
    onStop: (Reciter) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        ReciterSheetContent(choices, onPick, onDownload, onStop)
    }
}

/**
 * What the reciter sheet holds: each reciter to switch to, with «تحميل السورة» to keep the surah being recited on the
 * phone so it plays without internet (#128), its progress, or that it is on the phone.
 */
@Composable
fun ReciterSheetContent(
    choices: ReciterChoices,
    onPick: (Reciter) -> Unit,
    onDownload: (Reciter) -> Unit,
    onStop: (Reciter) -> Unit,
) {
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    val surahName = QuranIndex.surahName(choices.surah, arabic)
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 16.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column {
            Text(
                stringResource(R.string.quran_reciter_default),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.quran_repeat_surah, surahName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Reciters.all.forEach { reciter ->
                ReciterRow(reciter, choices, surahName, arabic, onPick, onDownload, onStop)
            }
        }
        Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(painterResource(R.drawable.ic_download), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Text(
                stringResource(if (choices.wifiOnly) R.string.quran_reciter_offline_note_wifi else R.string.quran_reciter_offline_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReciterRow(
    reciter: Reciter,
    choices: ReciterChoices,
    surahName: String,
    arabic: Boolean,
    onPick: (Reciter) -> Unit,
    onDownload: (Reciter) -> Unit,
    onStop: (Reciter) -> Unit,
) {
    val f = LocalDisplayFormatter.current
    val skin = LocalSkin.current
    val colors = MaterialTheme.colorScheme
    val chosen = reciter == choices.chosen
    val shape = RoundedCornerShape(18.dp)
    val name = reciter.name(arabic)
    val download = choices.downloads[reciter]
    val onPhone = reciter in choices.onPhone
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (chosen) Modifier.background(skin.accentSoft) else Modifier.border(1.dp, skin.line, shape))
            .heightIn(min = 64.dp)
            .padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .selectable(selected = chosen, role = Role.RadioButton) { onPick(reciter) }
                .heightIn(min = 64.dp)
                .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(22.dp).border(2.dp, if (chosen) colors.primary else colors.onSurfaceVariant, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (chosen) Box(Modifier.size(11.dp).background(colors.primary, CircleShape))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                val size = choices.sizes[reciter]
                val detail = when {
                    onPhone -> stringResource(R.string.quran_reciter_detail_on_phone)
                    download?.phase == app.mawaqeet.quran.MushafDownloadState.Phase.WAITING ->
                        stringResource(if (choices.wifiOnly) R.string.quran_mushaf_waiting_wifi else R.string.quran_mushaf_waiting)
                    download?.phase == app.mawaqeet.quran.MushafDownloadState.Phase.FAILED -> stringResource(R.string.quran_mushaf_failed)
                    size != null -> stringResource(R.string.quran_reciter_detail_size, f.megabytes(size))
                    else -> stringResource(R.string.quran_reciter_style)
                }
                Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
        when {
            onPhone -> Row(
                Modifier.padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                Text(stringResource(R.string.quran_reciter_surah_ready), style = MaterialTheme.typography.labelLarge, color = colors.primary)
            }
            download?.active == true -> Row(verticalAlignment = Alignment.CenterVertically) {
                if (download.phase == app.mawaqeet.quran.MushafDownloadState.Phase.DOWNLOADING) {
                    Text(
                        stringResource(R.string.quran_reciter_percent, f.number(download.percent)),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary,
                    )
                }
                IconButton(onClick = { onStop(reciter) }) {
                    Icon(
                        painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.quran_reciter_stop_named, surahName, name),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            else -> {
                val described = stringResource(R.string.quran_reciter_download_named, surahName, name)
                OutlinedButton(
                    onClick = { onDownload(reciter) },
                    modifier = Modifier.heightIn(min = 44.dp).semantics { contentDescription = described },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_download), contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.quran_reciter_download), modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}
