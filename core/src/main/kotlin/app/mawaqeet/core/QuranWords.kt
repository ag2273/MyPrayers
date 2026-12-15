package app.mawaqeet.core

/** Where a part of a word sits: a prefix (و، ب، ال), the stem, or a suffix (an attached pronoun). */
enum class WordPartKind { PREFIX, STEM, SUFFIX }

/**
 * One part of a word as the Quranic Arabic Corpus describes it: [description] is its whole morphology in Arabic
 * («فعل ماضٍ، للغائبين، الجذر (لقي)، الوزن (فَعَلَ)»).
 */
data class WordPart(
    val form: String,
    val kind: WordPartKind,
    val pos: String,
    val description: String,
    val root: String? = null,
    val lemma: String? = null,
    val pattern: String? = null,
)

/**
 * A part of a word's role in its sentence, from the Quranic Treebank: «وا» is فاعل, linked to [head] («لَقُ»). A part
 * with no role of its own (a conjunction, the article) has no [WordRole].
 */
data class WordRole(val text: String, val pos: String, val role: String, val head: String? = null)

/** A word of a verse, numbered from 1, with its parts and roles. [translation] is the corpus's English gloss. */
data class VerseWord(
    val number: Int,
    val text: String,
    val translation: String? = null,
    val parts: List<WordPart> = emptyList(),
    val roles: List<WordRole> = emptyList(),
)

/**
 * A verse's words as kept in the word by word pack: a line per word (`W`), part (`P`) and role (`R`), fields split by
 * tabs, an empty field for none.
 */
object VerseWords {
    fun encode(words: List<VerseWord>): String = buildString {
        for (w in words) {
            line("W", w.number.toString(), w.text, w.translation)
            for (p in w.parts) line("P", p.kind.name, p.form, p.pos, p.description, p.root, p.lemma, p.pattern)
            for (r in w.roles) line("R", r.text, r.pos, r.role, r.head)
        }
    }.trimEnd('\n')

    fun decode(text: String): List<VerseWord> {
        val words = mutableListOf<VerseWord>()
        for (row in text.lineSequence()) {
            val f = row.split('\t')
            val field = { i: Int -> f.getOrNull(i)?.takeIf { it.isNotEmpty() } }
            when (f[0]) {
                "W" -> words += VerseWord(f[1].toInt(), f[2], field(3))
                "P" -> words.lastOrNull()?.let { w ->
                    val part = WordPart(f[2], WordPartKind.valueOf(f[1]), f[3], f[4], field(5), field(6), field(7))
                    words[words.lastIndex] = w.copy(parts = w.parts + part)
                }
                "R" -> words.lastOrNull()?.let { w ->
                    words[words.lastIndex] = w.copy(roles = w.roles + WordRole(f[1], f[2], f[3], field(4)))
                }
            }
        }
        return words
    }

    private fun StringBuilder.line(vararg fields: String?) {
        fields.joinTo(this, "\t") { it.orEmpty().replace('\t', ' ').replace('\n', ' ') }
        append('\n')
    }
}
