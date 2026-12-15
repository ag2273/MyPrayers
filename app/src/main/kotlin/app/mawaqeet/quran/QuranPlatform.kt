package app.mawaqeet.quran

import android.util.JsonReader
import android.util.JsonToken
import app.mawaqeet.core.MushafRecord
import app.mawaqeet.core.QuranFiles
import app.mawaqeet.core.QuranRemote
import app.mawaqeet.core.TextRecord
import app.mawaqeet.core.QuranIndex
import app.mawaqeet.core.ChapterAudio
import app.mawaqeet.core.Reciter
import app.mawaqeet.core.StudyBook
import app.mawaqeet.core.VerseTiming
import app.mawaqeet.core.StudyChanges
import app.mawaqeet.core.StudyRecord
import app.mawaqeet.core.StudySource
import app.mawaqeet.core.VerseKey
import app.mawaqeet.core.VerseWord
import app.mawaqeet.core.VerseWords
import app.mawaqeet.core.WordPart
import app.mawaqeet.core.WordPartKind
import app.mawaqeet.core.WordRole
import java.util.zip.GZIPInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL

/** The Quran's files in [dir] (app-private, left out of backups: everything here can be downloaded again). */
class FileQuranFiles(val dir: File) : QuranFiles {
    fun file(name: String): File = File(dir, name)

    override fun read(name: String): ByteArray? = file(name).takeIf { it.isFile }?.readBytes()

    override fun write(name: String, bytes: ByteArray) {
        val target = file(name)
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            tmp.delete()
            throw IOException("Can't save $name")
        }
    }

    override fun exists(name: String): Boolean = file(name).isFile

    override fun uri(name: String): String? = file(name).takeIf { it.isFile }?.toURI()?.toString()

    override fun size(name: String): Long = file(name).length()

    override fun delete(name: String) {
        file(name).delete()
    }

    override fun writeStream(name: String, fill: (OutputStream) -> Unit) {
        val target = file(name)
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        try {
            tmp.outputStream().buffered().use(fill)
        } catch (e: Throwable) {
            tmp.delete()
            throw e
        }
        if (!tmp.renameTo(target)) {
            tmp.delete()
            throw IOException("Can't save $name")
        }
    }

    override fun readRange(name: String, offset: Long, length: Int): ByteArray? {
        val f = file(name)
        if (!f.isFile || offset < 0 || offset + length > f.length()) return null
        return RandomAccessFile(f, "r").use { raf ->
            raf.seek(offset)
            ByteArray(length).also { raf.readFully(it) }
        }
    }
}

/** A Quran Foundation access token, from the app's own token proxy (the client secret never reaches the phone). */
data class QfToken(val accessToken: String, val clientId: String, val apiBase: String, val expiresAtMillis: Long)

/**
 * Quran Foundation, reached with tokens from [tokenUrl] (the site's `/api/quran-token`, see `tools/quran-token`).
 * The Mushaf layout comes from Content Sync (`mushafs:1`, the QCF V2 Madinah Mushaf), streamed so its tens of
 * thousands of words never sit in memory as one JSON tree; page fonts come from Quran Foundation's font CDN.
 */
class QuranFoundationRemote(
    private val tokenUrl: String = TOKEN_URL,
    private val fontBase: String = FONT_BASE,
    private val studyBase: String = STUDY_BASE,
    private val changesUrl: String = CHANGES_URL,
    private val now: () -> Long = System::currentTimeMillis,
) : QuranRemote {
    @Volatile
    private var token: QfToken? = null

    @Synchronized
    private fun token(): QfToken {
        token?.takeIf { it.expiresAtMillis > now() }?.let { return it }
        val fresh = open(tokenUrl).use { input -> readToken(input, now()) }
        token = fresh
        return fresh
    }

    override fun mushafLayout(sink: (MushafRecord) -> Unit) {
        val t = token()
        open(t.apiBase.trimEnd('/') + "/resources/snapshots/mushafs/$MUSHAF_ID", t).use { readMushafSnapshot(it, sink) }
    }

    override fun quranText(sink: (TextRecord) -> Unit) {
        val t = token()
        open(t.apiBase.trimEnd('/') + "/resources/snapshots/quran_core/1", t).use { readQuranCore(it, sink) }
    }

    override fun studyBook(book: StudyBook, sink: (StudyRecord) -> Unit) = when (book.source) {
        StudySource.QURANPEDIA_TAFSIR ->
            open("${studyBase.trimEnd('/')}/tafsir-book-${book.id}.json.gz").use { readStudyDump(GZIPInputStream(it), sink) }
        StudySource.QURANPEDIA_ASBAB ->
            open("${studyBase.trimEnd('/')}/asbab-book-${book.id}.json.gz").use { readStudyDump(GZIPInputStream(it), sink) }
        StudySource.QURANPEDIA_IRAB ->
            open("${studyBase.trimEnd('/')}/e3rab-book-${book.id}.json.gz").use { readStudyDump(GZIPInputStream(it), sink) }
        StudySource.QURANPEDIA_WORDS -> {
            // The syntax comes first and stays in memory (about two MB of roles); the morphology then streams past it.
            val roles = open("${studyBase.trimEnd('/')}/syntax.json.gz").use { readSyntax(GZIPInputStream(it)) }
            open("${studyBase.trimEnd('/')}/morphology.json.gz").use { readMorphology(GZIPInputStream(it), roles, sink) }
        }
        StudySource.QF_TRANSLATION -> {
            val t = token()
            open(t.apiBase.trimEnd('/') + "/quran/translations/${book.id}?fields=verse_key", t).use { readTranslation(it, sink) }
        }
    }

    override fun chapterAudio(reciter: Reciter, surah: Int): ChapterAudio {
        val t = token()
        return open(t.apiBase.trimEnd('/') + "/chapter_recitations/${reciter.id}/$surah?segments=true", t).use { readChapterAudio(it, reciter, surah) }
    }

    override fun recording(url: String, out: OutputStream, progress: (Long) -> Unit) {
        open(url).use { input ->
            val buffer = ByteArray(64 * 1024)
            var done = 0L
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                done += n
                progress(done)
            }
        }
    }

    override fun studyChanges(since: String): StudyChanges =
        open(changesUrl + "?since=" + java.net.URLEncoder.encode(since, "UTF-8")).use { readChanges(it, since) }

    override fun pageFont(page: Int): ByteArray = open("${fontBase.trimEnd('/')}/p$page.ttf").use { it.readBytes() }

    private fun open(url: String, auth: QfToken? = null): InputStream {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 20_000
        connection.readTimeout = 60_000
        connection.setRequestProperty("User-Agent", "Mawaqeet-Android")
        if (auth != null) {
            connection.setRequestProperty("x-auth-token", auth.accessToken)
            connection.setRequestProperty("x-client-id", auth.clientId)
        }
        val code = connection.responseCode
        if (code == HttpURLConnection.HTTP_UNAUTHORIZED) token = null
        if (code != HttpURLConnection.HTTP_OK) {
            connection.disconnect()
            throw IOException("HTTP $code for $url")
        }
        return connection.inputStream
    }

    companion object {
        const val TOKEN_URL = "https://mawaqeet.nileorbit.com/api/quran-token"
        const val FONT_BASE = "https://verses.quran.foundation/fonts/quran/hafs/v2/ttf"

        /** Quranpedia's versioned open-data dumps: tafsir and other Study Books, free to use in apps. */
        const val STUDY_BASE = "https://api.quranpedia.net/dumps"

        /** Quranpedia's changes feed: what was corrected or withdrawn since a dump version. */
        const val CHANGES_URL = "https://api.quranpedia.net/v1/changes"

        /** QCF V2: the King Fahd Complex Madinah Mushaf, 1421H print. */
        const val MUSHAF_ID = 1

        fun readToken(input: InputStream, now: Long): QfToken {
            var access: String? = null
            var client: String? = null
            var base: String? = null
            var expiresIn = 0L
            JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    when (r.nextName()) {
                        "access_token" -> access = r.nextString()
                        "client_id" -> client = r.nextString()
                        "api_base" -> base = r.nextString()
                        "expires_in" -> expiresIn = r.nextLong()
                        else -> r.skipValue()
                    }
                }
                r.endObject()
            }
            if (access == null || client == null || expiresIn <= 0) throw IOException("Bad token answer")
            return QfToken(access!!, client!!, base ?: "https://apis.quran.foundation/content/api/v4", now + expiresIn * 1000)
        }

        /**
         * Reads a Quranpedia book dump (`{"book":…,"ayahs":[{"surah","ayah","content":[{"text"…}]}]}`), handing each
         * verse's entry to [sink]; an entry in several parts is joined with blank lines.
         */
        fun readStudyDump(input: InputStream, sink: (StudyRecord) -> Unit) {
            JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    if (r.nextName() != "ayahs") {
                        r.skipValue()
                        continue
                    }
                    r.beginArray()
                    while (r.hasNext()) {
                        var surah = 0
                        var ayah = 0
                        // Each part's place in the printed book (page, then part), to read them in the book's order.
                        val parts = mutableListOf<Triple<Int, Int, String>>()
                        r.beginObject()
                        while (r.hasNext()) {
                            when (r.nextName()) {
                                "surah" -> surah = r.nextInt()
                                "ayah" -> ayah = r.nextInt()
                                "content" -> {
                                    r.beginArray()
                                    while (r.hasNext()) {
                                        var text: String? = null
                                        var page = 0
                                        var part = 0
                                        r.beginObject()
                                        while (r.hasNext()) {
                                            val name = r.nextName()
                                            when {
                                                name == "text" && r.peek() == JsonToken.STRING -> text = r.nextString()
                                                name == "page" && r.peek() == JsonToken.NUMBER -> page = r.nextInt()
                                                name == "part" && r.peek() == JsonToken.NUMBER -> part = r.nextInt()
                                                else -> r.skipValue()
                                            }
                                        }
                                        r.endObject()
                                        text?.let { parts += Triple(page, part, it) }
                                    }
                                    r.endArray()
                                }
                                else -> r.skipValue()
                            }
                        }
                        r.endObject()
                        val text = parts.sortedWith(compareBy({ it.first }, { it.second }))
                            .map { it.third.trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")
                        if (surah in 1..QuranIndex.SURAHS && ayah in 1..QuranIndex.versesIn(surah) && text.isNotEmpty()) {
                            sink(StudyRecord(VerseKey(surah, ayah), text))
                        }
                    }
                    r.endArray()
                }
                r.endObject()
            }
        }

        /**
         * Reads Quranpedia's `syntax` dump (the Quranic Treebank): each verse's word roles by word number, each linked
         * to the word (or, inside one word, the part) it depends on.
         */
        fun readSyntax(input: InputStream): Map<Int, Map<Int, List<WordRole>>> {
            class Pending(val verse: Int, val word: Int, val text: String, val pos: String, val role: String, val head: Long?)
            val pending = ArrayList<Pending>()
            val wordTexts = HashMap<Long, String>()
            val tokenTexts = HashMap<Long, String>()
            // Labels repeat tens of thousands of times: keep one copy of each.
            val labels = HashMap<String, String>()
            fun label(s: String) = labels.getOrPut(s) { s }
            fun place(verse: Int, word: Int, token: Int = 0) = (verse.toLong() shl 20) or (word.toLong() shl 8) or token.toLong()
            JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    if (r.nextName() != "data") { r.skipValue(); continue }
                    r.beginArray()
                    while (r.hasNext()) {
                        var verse = 0
                        r.beginObject()
                        while (r.hasNext()) {
                            when (r.nextName()) {
                                "surah", "ayah" -> r.skipValue()
                                "syntax" -> {
                                    r.beginObject()
                                    while (r.hasNext()) {
                                        if (r.nextName() != "sentences") { r.skipValue(); continue }
                                        r.beginArray()
                                        while (r.hasNext()) {
                                            r.beginObject()
                                            var surah = 0
                                            var ayah = 0
                                            while (r.hasNext()) {
                                                when (r.nextName()) {
                                                    "surah" -> surah = r.nextInt()
                                                    "ayah" -> ayah = r.nextInt()
                                                    "words" -> {
                                                        verse = QuranIndex.verseId(VerseKey(surah, ayah))
                                                        r.beginArray()
                                                        while (r.hasNext()) readSyntaxWord(r, verse, ::label, ::place, wordTexts, tokenTexts) { word, text, pos, role, head ->
                                                            pending += Pending(verse, word, text, pos, role, head)
                                                        }
                                                        r.endArray()
                                                    }
                                                    else -> r.skipValue()
                                                }
                                            }
                                            r.endObject()
                                        }
                                        r.endArray()
                                    }
                                    r.endObject()
                                }
                                else -> r.skipValue()
                            }
                        }
                        r.endObject()
                    }
                    r.endArray()
                }
                r.endObject()
            }
            val roles = HashMap<Int, MutableMap<Int, MutableList<WordRole>>>()
            for (p in pending) {
                // A part linked to another part of its own word names that part; otherwise the head's whole word.
                val head = p.head?.let { h ->
                    val sameWord = (h ushr 8) == (place(p.verse, p.word) ushr 8)
                    if (sameWord) tokenTexts[h] else wordTexts[h and 0xFF.inv().toLong()]
                }
                roles.getOrPut(p.verse) { HashMap() }.getOrPut(p.word) { ArrayList() } += WordRole(p.text, p.pos, p.role, head)
            }
            return roles
        }

        private fun readSyntaxWord(
            r: JsonReader,
            verse: Int,
            label: (String) -> String,
            place: (Int, Int, Int) -> Long,
            wordTexts: MutableMap<Long, String>,
            tokenTexts: MutableMap<Long, String>,
            sink: (word: Int, text: String, pos: String, role: String, head: Long?) -> Unit,
        ) {
            var word = 0
            var text = ""
            r.beginObject()
            while (r.hasNext()) {
                when (r.nextName()) {
                    "number" -> word = r.nextInt()
                    "text" -> text = r.nextString()
                    "tokens" -> {
                        r.beginArray()
                        while (r.hasNext()) {
                            var number = 0
                            var tokenText = ""
                            var pos = ""
                            var role: String? = null
                            var head: Long? = null
                            r.beginObject()
                            while (r.hasNext()) {
                                when (r.nextName()) {
                                    "number" -> number = r.nextInt()
                                    "text" -> tokenText = r.nextString()
                                    "pos" -> pos = if (r.peek() == JsonToken.STRING) label(r.nextString()) else "".also { r.skipValue() }
                                    "rel_ar" -> role = if (r.peek() == JsonToken.STRING) label(r.nextString()) else null.also { r.skipValue() }
                                    "head" -> head = if (r.peek() == JsonToken.BEGIN_OBJECT) {
                                        var s = 0
                                        var a = 0
                                        var w = 0
                                        var t = 0
                                        r.beginObject()
                                        while (r.hasNext()) {
                                            when (r.nextName()) {
                                                "surah" -> s = r.nextInt()
                                                "ayah" -> a = r.nextInt()
                                                "word" -> w = r.nextInt()
                                                "token" -> t = r.nextInt()
                                                else -> r.skipValue()
                                            }
                                        }
                                        r.endObject()
                                        if (s in 1..QuranIndex.SURAHS && a in 1..QuranIndex.versesIn(s)) place(QuranIndex.verseId(VerseKey(s, a)), w, t) else null
                                    } else null.also { r.skipValue() }
                                    else -> r.skipValue()
                                }
                            }
                            r.endObject()
                            tokenTexts[place(verse, word, number)] = tokenText
                            // A part that points at itself has no head: it is the sentence's root.
                            if (role != null) sink(word, tokenText, pos, role, head?.takeIf { it != place(verse, word, number) })
                        }
                        r.endArray()
                    }
                    else -> r.skipValue()
                }
            }
            r.endObject()
            wordTexts[place(verse, word, 0)] = text
        }

        /**
         * Reads Quranpedia's `morphology` dump (the Quranic Arabic Corpus) and hands each verse's words, with their
         * [roles] from the syntax dump, to [sink] as [VerseWords] lines.
         */
        fun readMorphology(input: InputStream, roles: Map<Int, Map<Int, List<WordRole>>>, sink: (StudyRecord) -> Unit) {
            JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    if (r.nextName() != "data") { r.skipValue(); continue }
                    r.beginArray()
                    while (r.hasNext()) {
                        var surah = 0
                        var ayah = 0
                        val words = mutableListOf<VerseWord>()
                        r.beginObject()
                        while (r.hasNext()) {
                            when (r.nextName()) {
                                "surah" -> surah = r.nextInt()
                                "ayah" -> ayah = r.nextInt()
                                "morphology" -> {
                                    r.beginObject()
                                    while (r.hasNext()) {
                                        if (r.nextName() != "words") { r.skipValue(); continue }
                                        r.beginArray()
                                        while (r.hasNext()) words += readMorphologyWord(r)
                                        r.endArray()
                                    }
                                    r.endObject()
                                }
                                else -> r.skipValue()
                            }
                        }
                        r.endObject()
                        if (surah !in 1..QuranIndex.SURAHS || ayah !in 1..QuranIndex.versesIn(surah) || words.isEmpty()) continue
                        val verse = VerseKey(surah, ayah)
                        val verseRoles = roles[QuranIndex.verseId(verse)].orEmpty()
                        val full = words.map { it.copy(roles = verseRoles[it.number].orEmpty()) }
                        sink(StudyRecord(verse, VerseWords.encode(full)))
                    }
                    r.endArray()
                }
                r.endObject()
            }
        }

        private fun readMorphologyWord(r: JsonReader): VerseWord {
            var number = 0
            var text = ""
            var translation: String? = null
            val parts = mutableListOf<WordPart>()
            fun optional(): String? = if (r.peek() == JsonToken.STRING) r.nextString().takeIf { it.isNotBlank() } else null.also { r.skipValue() }
            r.beginObject()
            while (r.hasNext()) {
                when (r.nextName()) {
                    "number" -> number = r.nextInt()
                    "text" -> text = r.nextString()
                    // The glosses carry stray quote marks from the corpus's spreadsheet export.
                    "translation" -> translation = optional()?.replace("\"\"\"", "\"")?.trim('"', ' ')?.takeIf { it.isNotEmpty() }
                    "segments" -> {
                        r.beginArray()
                        while (r.hasNext()) {
                            var form = ""
                            var kind = WordPartKind.STEM
                            var pos = ""
                            var description: String? = null
                            var root: String? = null
                            var lemma: String? = null
                            var pattern: String? = null
                            r.beginObject()
                            while (r.hasNext()) {
                                when (r.nextName()) {
                                    "form" -> form = optional().orEmpty()
                                    "role" -> kind = when (optional()) {
                                        "prefix" -> WordPartKind.PREFIX
                                        "suffix" -> WordPartKind.SUFFIX
                                        else -> WordPartKind.STEM
                                    }
                                    "pos" -> pos = optional().orEmpty()
                                    "description" -> description = optional()
                                    "root" -> root = optional()
                                    "lemma" -> lemma = optional()
                                    "pattern" -> pattern = optional()
                                    else -> r.skipValue()
                                }
                            }
                            r.endObject()
                            parts += WordPart(form, kind, pos, description ?: pos, root, lemma, pattern)
                        }
                        r.endArray()
                    }
                    else -> r.skipValue()
                }
            }
            r.endObject()
            return VerseWord(number, text, translation, parts)
        }

        /**
         * Reads a chapter recitation (`{"audio_file":{"audio_url","file_size","timestamps":[{"verse_key":"2:255",
         * "timestamp_from","timestamp_to"}]}}`), keeping the verses of [surah] only.
         */
        fun readChapterAudio(input: InputStream, reciter: Reciter, surah: Int): ChapterAudio {
            var url: String? = null
            var size = 0L
            val verses = ArrayList<VerseTiming>()
            JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    if (r.nextName() != "audio_file" || r.peek() != JsonToken.BEGIN_OBJECT) { r.skipValue(); continue }
                    r.beginObject()
                    while (r.hasNext()) {
                        when (r.nextName()) {
                            "audio_url" -> url = if (r.peek() == JsonToken.STRING) r.nextString() else null.also { r.skipValue() }
                            "file_size" -> size = if (r.peek() == JsonToken.NUMBER) r.nextDouble().toLong() else 0L.also { r.skipValue() }
                            "timestamps" -> {
                                r.beginArray()
                                while (r.hasNext()) {
                                    var key: String? = null
                                    var from = -1L
                                    var to = -1L
                                    r.beginObject()
                                    while (r.hasNext()) {
                                        when (r.nextName()) {
                                            "verse_key" -> key = r.nextString()
                                            "timestamp_from" -> from = r.nextDouble().toLong()
                                            "timestamp_to" -> to = r.nextDouble().toLong()
                                            else -> r.skipValue()
                                        }
                                    }
                                    r.endObject()
                                    val parts = key?.split(':')
                                    val ayah = parts?.getOrNull(1)?.toIntOrNull()
                                    if (parts?.getOrNull(0)?.toIntOrNull() == surah && ayah != null && from >= 0 && to >= from) {
                                        verses += VerseTiming(ayah, from, to)
                                    }
                                }
                                r.endArray()
                            }
                            else -> r.skipValue()
                        }
                    }
                    r.endObject()
                }
                r.endObject()
            }
            val link = url?.takeIf { it.startsWith("https://") } ?: throw IOException("No audio for ${reciter.key} $surah")
            return ChapterAudio(reciter, surah, link, size, verses.sortedBy { it.ayah })
        }

        /**
         * Reads Quranpedia's changes feed (`{"until", "changes":{"books":{"truncated","rows":[{"book"…}]},
         * "ayah_book_contents":{…}}, "removed":[{"books":[…]}]}`): the books whose content changed and the books removed.
         * A list cut short counts as every book changed. Other kinds of change (fatwas, topics) don't touch Study Books.
         */
        fun readChanges(input: InputStream, since: String): StudyChanges {
            var until = since
            val changed = HashSet<Int>()
            val removed = HashSet<Int>()
            var everything = false
            JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    when (r.nextName()) {
                        "until" -> until = if (r.peek() == JsonToken.STRING) r.nextString() else since.also { r.skipValue() }
                        "changes" -> {
                            r.beginObject()
                            while (r.hasNext()) {
                                val kind = r.nextName()
                                if (kind != "books" && kind != "ayah_book_contents") { r.skipValue(); continue }
                                r.beginObject()
                                while (r.hasNext()) {
                                    when (r.nextName()) {
                                        "truncated" -> if (r.peek() != JsonToken.BOOLEAN) r.skipValue() else if (r.nextBoolean()) everything = true
                                        "rows" -> {
                                            r.beginArray()
                                            while (r.hasNext()) {
                                                r.beginObject()
                                                while (r.hasNext()) {
                                                    if (r.nextName() == "book" && r.peek() == JsonToken.NUMBER) changed += r.nextInt() else r.skipValue()
                                                }
                                                r.endObject()
                                            }
                                            r.endArray()
                                        }
                                        else -> r.skipValue()
                                    }
                                }
                                r.endObject()
                            }
                            r.endObject()
                        }
                        "removed" -> {
                            r.beginArray()
                            while (r.hasNext()) {
                                r.beginObject()
                                while (r.hasNext()) {
                                    if (r.nextName() == "books" && r.peek() == JsonToken.BEGIN_ARRAY) {
                                        r.beginArray()
                                        while (r.hasNext()) if (r.peek() == JsonToken.NUMBER) removed += r.nextInt() else r.skipValue()
                                        r.endArray()
                                    } else {
                                        r.skipValue()
                                    }
                                }
                                r.endObject()
                            }
                            r.endArray()
                        }
                        else -> r.skipValue()
                    }
                }
                r.endObject()
            }
            return StudyChanges(until, changed, removed, everything)
        }

        private val footnotes = Regex("(?is)<sup[^>]*>.*?</sup>")

        /**
         * Reads a Quran Foundation translation (`quran/translations/{id}`), one record per verse, without the footnote
         * marks the text carries.
         */
        fun readTranslation(input: InputStream, sink: (StudyRecord) -> Unit) {
            JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    if (r.nextName() != "translations") {
                        r.skipValue()
                        continue
                    }
                    r.beginArray()
                    while (r.hasNext()) {
                        var key: String? = null
                        var text: String? = null
                        r.beginObject()
                        while (r.hasNext()) {
                            when (r.nextName()) {
                                "verse_key" -> key = r.nextString()
                                "text" -> if (r.peek() == JsonToken.STRING) text = r.nextString() else r.skipValue()
                                else -> r.skipValue()
                            }
                        }
                        r.endObject()
                        val verse = key?.split(':')?.takeIf { it.size == 2 }?.let { (s, a) ->
                            val surah = s.toIntOrNull() ?: 0
                            val ayah = a.toIntOrNull() ?: 0
                            if (surah in 1..QuranIndex.SURAHS && ayah in 1..QuranIndex.versesIn(surah)) VerseKey(surah, ayah) else null
                        }
                        val clean = text?.let { footnotes.replace(it, "").trim() }
                        if (verse != null && !clean.isNullOrEmpty()) sink(StudyRecord(verse, clean))
                    }
                    r.endArray()
                }
                r.endObject()
            }
        }

        /** Reads the `quran_core` Content Sync snapshot, handing each verse and word record to [sink]. */
        fun readQuranCore(input: InputStream, sink: (TextRecord) -> Unit) {
            JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    if (r.nextName() != "records") {
                        r.skipValue()
                        continue
                    }
                    r.beginArray()
                    while (r.hasNext()) readTextRecord(r)?.let(sink)
                    r.endArray()
                }
                r.endObject()
            }
        }

        private fun readTextRecord(r: JsonReader): TextRecord? {
            var type: String? = null
            var id = 0
            var verseId = 0
            var position = 0
            var uthmani: String? = null
            var imlaei: String? = null
            var kind: String? = null
            r.beginObject()
            while (r.hasNext()) {
                val name = r.nextName()
                if (r.peek() == JsonToken.NULL) {
                    r.nextNull()
                    continue
                }
                when (name) {
                    "record_type" -> type = r.nextString()
                    "id" -> id = r.nextInt()
                    "verse_id" -> verseId = r.nextInt()
                    "position" -> position = r.nextInt()
                    "text_uthmani" -> uthmani = r.nextString()
                    "text_imlaei" -> imlaei = r.nextString()
                    "char_type_name" -> kind = r.nextString()
                    else -> r.skipValue()
                }
            }
            r.endObject()
            return when (type) {
                "verse" -> uthmani?.takeIf { id > 0 }?.let { TextRecord.Verse(id, it) }
                "word" -> imlaei?.takeIf { verseId > 0 }?.let { TextRecord.Word(verseId, position, it, kind ?: "word") }
                else -> null
            }
        }

        /** Reads a `mushafs` Content Sync snapshot, handing each page and word record to [sink]. */
        fun readMushafSnapshot(input: InputStream, sink: (MushafRecord) -> Unit) {
            JsonReader(InputStreamReader(input, Charsets.UTF_8)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    if (r.nextName() != "records") {
                        r.skipValue()
                        continue
                    }
                    r.beginArray()
                    while (r.hasNext()) readRecord(r)?.let(sink)
                    r.endArray()
                }
                r.endObject()
            }
        }

        private fun readRecord(r: JsonReader): MushafRecord? {
            var type: String? = null
            var page = 0
            var line = 0
            var position = 0
            var verseId = 0
            var text: String? = null
            var kind: String? = null
            var mapping: Map<Int, IntRange>? = null
            r.beginObject()
            while (r.hasNext()) {
                val name = r.nextName()
                if (r.peek() == JsonToken.NULL) {
                    r.nextNull()
                    continue
                }
                when (name) {
                    "record_type" -> type = r.nextString()
                    "page_number" -> page = r.nextInt()
                    "line_number" -> line = r.nextInt()
                    "position_in_page" -> position = r.nextInt()
                    "verse_id" -> verseId = r.nextInt()
                    "text" -> text = r.nextString()
                    "char_type_name" -> kind = r.nextString()
                    "verse_mapping" -> mapping = readMapping(r)
                    else -> r.skipValue()
                }
            }
            r.endObject()
            return when (type) {
                "mushaf_page" -> mapping?.let { MushafRecord.Page(page, it) }
                "mushaf_word" -> if (text != null && verseId > 0) MushafRecord.Word(page, line, position, verseId, text!!, kind ?: "word") else null
                else -> null
            }
        }

        /** `{"2": "1-5"}` → surah 2, verses 1..5. */
        private fun readMapping(r: JsonReader): Map<Int, IntRange> {
            val out = LinkedHashMap<Int, IntRange>()
            r.beginObject()
            while (r.hasNext()) {
                val surah = r.nextName().toInt()
                val range = r.nextString().split('-')
                out[surah] = range[0].trim().toInt()..range.last().trim().toInt()
            }
            r.endObject()
            return out
        }
    }
}
