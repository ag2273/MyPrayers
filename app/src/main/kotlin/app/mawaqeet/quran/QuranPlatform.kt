package app.mawaqeet.quran

import android.util.JsonReader
import android.util.JsonToken
import app.mawaqeet.core.MushafRecord
import app.mawaqeet.core.QuranFiles
import app.mawaqeet.core.QuranRemote
import app.mawaqeet.core.TextRecord
import app.mawaqeet.core.QuranIndex
import app.mawaqeet.core.StudyBook
import app.mawaqeet.core.StudyRecord
import app.mawaqeet.core.StudySource
import app.mawaqeet.core.VerseKey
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
        StudySource.QF_TRANSLATION -> {
            val t = token()
            open(t.apiBase.trimEnd('/') + "/quran/translations/${book.id}?fields=verse_key", t).use { readTranslation(it, sink) }
        }
    }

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
