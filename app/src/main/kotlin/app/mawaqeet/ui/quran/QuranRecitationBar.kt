package app.mawaqeet.ui.quran

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import app.mawaqeet.core.Reciter
import app.mawaqeet.core.Reciters
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mawaqeet.R
import app.mawaqeet.core.QuranIndex
import app.mawaqeet.quran.RecitationState
import app.mawaqeet.ui.LocalDisplayFormatter
import app.mawaqeet.ui.theme.LocalSkin

/**
 * The player bar over the reader while recitation is under way (#126): the reciter and the verse being recited, the
 * previous and next verse, play or pause, and stop. Tapping the reciter switches to another one (#127). When the recording can't be had it says so and play tries again.
 */
@Composable
fun QuranRecitationBar(
    state: RecitationState,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    onReciter: (Reciter) -> Unit = {},
) {
    val skin = LocalSkin.current
    val f = LocalDisplayFormatter.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    Row(
        modifier
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .background(skin.surface)
            .border(1.dp, skin.line, RoundedCornerShape(20.dp))
            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // The place and reciter together open the reciter menu (#127): the widest target in the bar.
        var menu by remember { mutableStateOf(false) }
        val change = stringResource(R.string.quran_recite_change_reciter)
        Box(Modifier.weight(1f)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = change, role = Role.Button) { menu = true }
                    .heightIn(min = 48.dp)
                    .padding(vertical = 2.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.Center,
            ) {
                val surah = state.surah
                val place = when {
                    state.failed -> stringResource(R.string.quran_recite_failed)
                    surah == null -> ""
                    state.verse != null -> stringResource(R.string.quran_recite_verse, QuranIndex.surahName(surah, arabic), f.number(state.verse.ayah))
                    else -> stringResource(R.string.quran_recite_surah, QuranIndex.surahName(surah, arabic))
                }
                Text(
                    place,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val detail = state.repeat?.let { r ->
                    stringResource(R.string.quran_recite_repeat_round, state.reciter.name(arabic), f.number(state.round), f.number(r.times))
                } ?: state.reciter.name(arabic)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(
                        painterResource(R.drawable.ic_expand),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 2.dp).size(16.dp),
                    )
                }
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                Reciters.all.forEach { reciter ->
                    val chosen = reciter == state.reciter
                    DropdownMenuItem(
                        text = { Text(reciter.name(arabic), fontWeight = if (chosen) FontWeight.SemiBold else null) },
                        trailingIcon = {
                            if (chosen) Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(20.dp))
                        },
                        onClick = {
                            menu = false
                            onReciter(reciter)
                        },
                        modifier = Modifier.heightIn(min = 48.dp).semantics { selected = chosen },
                    )
                }
            }
        }
        BarButton(R.drawable.ic_skip_previous, R.string.quran_recite_previous, onPrevious)
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            if (state.loading && !state.failed) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp)
            } else {
                FilledIconButton(onClick = onToggle, modifier = Modifier.size(44.dp)) {
                    Icon(
                        painterResource(if (state.playing) R.drawable.ic_pause else R.drawable.ic_play),
                        contentDescription = stringResource(if (state.playing) R.string.quran_recite_pause else R.string.quran_recite_play),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        BarButton(R.drawable.ic_skip_next, R.string.quran_recite_next, onNext)
        BarButton(R.drawable.ic_stop, R.string.quran_recite_stop, onStop)
    }
}

@Composable
private fun BarButton(@DrawableRes icon: Int, label: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(painterResource(icon), contentDescription = stringResource(label), modifier = Modifier.size(22.dp))
    }
}
