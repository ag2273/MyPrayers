package app.mawaqeet.ui.quran

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mawaqeet.R
import app.mawaqeet.core.VerseKey
import app.mawaqeet.core.VerseWord
import app.mawaqeet.ui.LocalDisplayFormatter
import app.mawaqeet.ui.theme.LocalSkin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The corpus asks that every use of its morphology links here. */
private const val CORPUS_URL = "https://corpus.quran.com"

/**
 * Word by word i'rab (#131): the verse's words as touch targets, and for the chosen word its role in the sentence
 * (Quranic Treebank) and its morphology (Quranic Arabic Corpus), with the corpus credit and link under the card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoxScope.WordByWord(verse: VerseKey, study: VerseStudy) {
    val words by produceState<List<VerseWord>?>(null, verse) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { study.words(verse) }.getOrNull().orEmpty() }
    }
    var picked by rememberSaveable(verse) { mutableIntStateOf(1) }
    var touched by remember(verse) { mutableStateOf(false) }
    val card = remember { BringIntoViewRequester() }
    // A word chosen further down the list brings its card into view; the first look stays on the words.
    LaunchedEffect(picked, touched) { if (touched) card.bringIntoView() }
    val list = words
    when {
        list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
        list.isEmpty() -> Text(
            stringResource(R.string.quran_words_none),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center),
        )
        else -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.quran_words_pick), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                list.forEach { word ->
                    WordChip(word, word.number == picked) {
                        picked = word.number
                        touched = true
                    }
                }
            }
            WordCard(list.firstOrNull { it.number == picked } ?: list.first(), Modifier.bringIntoViewRequester(card))
            WordCredit()
        }
    }
}

@Composable
private fun WordChip(word: VerseWord, selected: Boolean, onClick: () -> Unit) {
    val skin = LocalSkin.current
    val colors = MaterialTheme.colorScheme
    val f = LocalDisplayFormatter.current
    val label = stringResource(R.string.quran_words_word, f.number(word.number))
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.primary else androidx.compose.ui.graphics.Color.Transparent)
            .border(1.dp, if (selected) colors.primary else skin.line, RoundedCornerShape(12.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .padding(horizontal = 10.dp)
            .semantics { contentDescription = "$label: ${word.text}" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            hafsDisplay(word.text),
            fontFamily = HafsFont,
            fontSize = 22.sp,
            color = if (selected) colors.onPrimary else colors.onSurface,
        )
    }
}

@Composable
private fun WordCard(word: VerseWord, modifier: Modifier = Modifier) {
    val skin = LocalSkin.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    Column(
        modifier
            .fillMaxWidth()
            .border(1.dp, skin.line, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(hafsDisplay(word.text), fontFamily = HafsFont, fontSize = 30.sp, lineHeight = 52.sp)
        // The corpus's English gloss helps an English reader; the Arabic card needs none.
        if (!arabic && word.translation != null) {
            Text(word.translation!!, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        CardHeading(stringResource(R.string.quran_words_role))
        if (word.roles.isEmpty()) {
            Text(stringResource(R.string.quran_words_no_role), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        word.roles.forEach { role ->
            PartRow(role.text) {
                Text(role.role, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                role.head?.let { head ->
                    Text(
                        stringResource(R.string.quran_words_linked, hafsDisplay(head)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        CardHeading(stringResource(R.string.quran_words_morphology))
        word.parts.forEach { part ->
            PartRow(part.form) {
                Text(part.description, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun CardHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { heading() },
    )
}

/** A part of the word (in the Mushaf's script) beside what is said about it. */
@Composable
private fun PartRow(form: String, detail: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            hafsDisplay(form),
            fontFamily = HafsFont,
            fontSize = 22.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 56.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { detail() }
    }
}

/** The corpus's required credit, with its link, and the Treebank's. */
@Composable
private fun WordCredit() {
    val corpus = stringResource(R.string.quran_words_credit_corpus)
    val treebank = stringResource(R.string.quran_words_credit_treebank)
    val link = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    Text(
        buildAnnotatedString {
            withLink(LinkAnnotation.Url(CORPUS_URL, link)) { append(corpus) }
            append(' ')
            append(treebank)
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
