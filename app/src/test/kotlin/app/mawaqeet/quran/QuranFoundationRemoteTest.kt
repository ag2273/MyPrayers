package app.mawaqeet.quran

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mawaqeet.core.ChapterAudio
import app.mawaqeet.core.MushafRecord
import app.mawaqeet.core.Reciters
import app.mawaqeet.core.VerseTiming
import app.mawaqeet.core.StudyChanges
import app.mawaqeet.core.StudyRecord
import app.mawaqeet.core.VerseKey
import app.mawaqeet.core.VerseWord
import app.mawaqeet.core.VerseWords
import app.mawaqeet.core.WordPart
import app.mawaqeet.core.WordPartKind
import app.mawaqeet.core.WordRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.IOException

/** Reading Quran Foundation's answers: the token proxy's token and a Content Sync `mushafs` snapshot. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class QuranFoundationRemoteTest {
    @Test
    fun `reads the token and when it runs out`() {
        val json = """{"access_token":"t0k","expires_in":3600,"client_id":"cid","api_base":"https://example.test/v4","token_type":"bearer"}"""
        val token = QuranFoundationRemote.readToken(json.byteInputStream(), now = 1_000)
        assertEquals(QfToken("t0k", "cid", "https://example.test/v4", 1_000 + 3_600_000), token)
    }

    @Test
    fun `a token answer without a token is an error`() {
        assertThrows(IOException::class.java) {
            QuranFoundationRemote.readToken("""{"error":"not_configured"}""".byteInputStream(), now = 0)
        }
    }

    @Test
    fun `reads pages and words from a snapshot and skips everything else`() {
        // The shape of Content Sync's records, with placeholder text in place of the real glyphs.
        val json = """
            {"resource":"mushafs","records":[
              {"record_type":"mushaf_page","page_number":3,"verse_mapping":{"2":"6-16"},"lines_count":15},
              {"record_type":"mushaf_word","page_number":3,"line_number":1,"position_in_page":1,"verse_id":13,"text":"a","char_type_name":"word","extra":{"x":[1,2]}},
              {"record_type":"mushaf_word","page_number":3,"line_number":1,"position_in_page":2,"verse_id":13,"text":"b","char_type_name":"end"},
              {"record_type":"mushaf_word","page_number":3,"line_number":2,"position_in_page":3,"verse_id":null,"text":"c","char_type_name":"word"},
              {"record_type":"something_new","page_number":3}
            ],"next_sync_token":"abc"}
        """.trimIndent()
        val records = mutableListOf<MushafRecord>()
        QuranFoundationRemote.readMushafSnapshot(json.byteInputStream(), records::add)
        assertEquals(
            listOf(
                MushafRecord.Page(3, mapOf(2 to 6..16)),
                MushafRecord.Word(3, 1, 1, 13, "a", "word"),
                MushafRecord.Word(3, 1, 2, 13, "b", "end"),
            ),
            records,
        )
    }

    @Test
    fun `a page that holds several surahs maps each of them`() {
        val json = """{"records":[{"record_type":"mushaf_page","page_number":604,"verse_mapping":{"112":"1-4","113":"1-5","114":"1-6"}}]}"""
        val records = mutableListOf<MushafRecord>()
        QuranFoundationRemote.readMushafSnapshot(json.byteInputStream(), records::add)
        assertEquals(listOf(MushafRecord.Page(604, mapOf(112 to 1..4, 113 to 1..5, 114 to 1..6))), records)
    }

    @Test
    fun `reads a Quranpedia book dump, joining parts and skipping empty or unknown verses`() {
        val json = """
            {"license":{"version":"x"},"book":{"id":2012},"schema":"/v1/ayah",
             "ayahs":[
              {"surah":1,"ayah":1,"content":[{"text":" one ","part":"1","page":1,"ayahs":"1"}]},
              {"surah":2,"ayah":3,"content":[{"text":"first"},{"text":"second","extra":{"a":1}}]},
              {"surah":2,"ayah":4,"content":[]},
              {"surah":115,"ayah":1,"content":[{"text":"nowhere"}]}
             ]}
        """.trimIndent()
        val records = mutableListOf<StudyRecord>()
        QuranFoundationRemote.readStudyDump(json.byteInputStream(), records::add)
        assertEquals(
            listOf(StudyRecord(VerseKey(1, 1), "one"), StudyRecord(VerseKey(2, 3), "first\n\nsecond")),
            records,
        )
    }

    @Test
    fun `a translation drops its footnote marks`() {
        val json = """
            {"translations":[
              {"resource_id":20,"verse_key":"1:1","text":"In the name of Allah<sup foot_note=1>1</sup>, the Merciful."},
              {"resource_id":20,"verse_key":"2:1","text":null},
              {"resource_id":20,"verse_key":"115:1","text":"nowhere"}
             ],"meta":{"translation_name":"Saheeh International"}}
        """.trimIndent()
        val records = mutableListOf<StudyRecord>()
        QuranFoundationRemote.readTranslation(json.byteInputStream(), records::add)
        assertEquals(listOf(StudyRecord(VerseKey(1, 1), "In the name of Allah, the Merciful.")), records)
    }

    @Test
    fun `a study entry's parts are read in the book's page order`() {
        val json = """
            {"ayahs":[{"surah":2,"ayah":1,"content":[
              {"text":"third","part":1,"page":12},
              {"text":"first","part":1,"page":11},
              {"text":"second","part":2,"page":11}
            ]}]}
        """.trimIndent()
        val records = mutableListOf<StudyRecord>()
        QuranFoundationRemote.readStudyDump(json.byteInputStream(), records::add)
        assertEquals(listOf(StudyRecord(VerseKey(2, 1), "first\n\nsecond\n\nthird")), records)
    }

    @Test
    fun `joins the treebank's roles to the corpus's words, linking each to its head`() {
        // The shape of Quranpedia's syntax and morphology dumps, with placeholder words.
        val syntax = """
            {"license":{},"data":[{"surah":2,"ayah":14,"syntax":{"source":{},"sentences":[{"number":1,"surah":2,"ayah":14,"words":[
              {"number":1,"text":"w1","tokens":[
                {"number":1,"text":"c","pos":"حرف عطف","rel":"NonRel","rel_ar":null,"head":{"surah":2,"ayah":14,"word":1,"token":1}},
                {"number":2,"text":"t","pos":"ظرف زمان","rel":"root","rel_ar":null,"head":{"surah":2,"ayah":14,"word":1,"token":2}}]},
              {"number":2,"text":"w2","tokens":[
                {"number":1,"text":"v","pos":"فعل","rel_ar":"شرط","head":{"surah":2,"ayah":14,"word":1,"token":2},"constituent":{"label":"x"}},
                {"number":2,"text":"s","pos":"ضمير","rel_ar":"فاعل","head":{"surah":2,"ayah":14,"word":2,"token":1}}]}
            ],"carried":[]}]}}]}
        """.trimIndent()
        val morphology = """
            {"license":{},"data":[{"surah":2,"ayah":14,"morphology":{"source":{},"words":[
              {"number":1,"text":"w1","translation":"And when","segments":[
                {"form":"c","role":"prefix","pos":"حرف عطف","description":"حرف عطف","root":null,"lemma":"و","pattern":null},
                {"form":"t","role":"stem","pos":"ظرف زمان","description":"ظرف زمان","root":null}]},
              {"number":2,"text":"w2","translation":"\"\"\"they meet.\"\"\"","segments":[
                {"form":"v","role":"stem","pos":"فعل ماضٍ","description":"فعل ماضٍ، الجذر (لقي)","root":"لقي","pattern":"فَعَلَ"},
                {"form":"s","role":"suffix","pos":"ضمير متصل","description":"ضمير متصل","qualifiers":["x"]}]}
            ]}}]}
        """.trimIndent()
        val roles = QuranFoundationRemote.readSyntax(syntax.byteInputStream())
        val records = mutableListOf<StudyRecord>()
        QuranFoundationRemote.readMorphology(morphology.byteInputStream(), roles, records::add)

        assertEquals(listOf(VerseKey(2, 14)), records.map { it.verse })
        val words = VerseWords.decode(records.single().text)
        assertEquals(
            listOf(
                VerseWord(
                    1, "w1", "And when",
                    listOf(
                        WordPart("c", WordPartKind.PREFIX, "حرف عطف", "حرف عطف", lemma = "و"),
                        WordPart("t", WordPartKind.STEM, "ظرف زمان", "ظرف زمان"),
                    ),
                ),
                VerseWord(
                    2, "w2", "they meet.",
                    listOf(
                        WordPart("v", WordPartKind.STEM, "فعل ماضٍ", "فعل ماضٍ، الجذر (لقي)", root = "لقي", pattern = "فَعَلَ"),
                        WordPart("s", WordPartKind.SUFFIX, "ضمير متصل", "ضمير متصل"),
                    ),
                    // The verb hangs on another word (named whole); its pronoun on a part of its own word.
                    listOf(WordRole("v", "فعل", "شرط", "w1"), WordRole("s", "ضمير", "فاعل", "v")),
                ),
            ),
            words,
        )
    }

    @Test
    fun `reads which books Quranpedia corrected or withdrew`() {
        val json = """
            {"since":"2026-12-12","until":"2026-12-20T03:17:51+00:00","note":"…","changes":{
              "ayahs":{"count":1,"truncated":true,"rows":[{"mushaf":6,"surah":"1","ayah":1}]},
              "ayah_book_contents":{"count":1,"truncated":false,"rows":[{"book":3,"surah":2,"ayah":255}]},
              "books":{"count":1,"truncated":false,"rows":[{"book":136,"changed_at":"2026-12-13"}]},
              "topics":{"count":1,"truncated":false,"rows":[{"topic":969}]}},
             "removed":[{"books":[206,284],"removed_at":"2026-11-30","reason":"copyright"}]}
        """.trimIndent()
        val changes = QuranFoundationRemote.readChanges(json.byteInputStream(), "2026-12-12")
        // A cut-short list of Quran text changes (another Mushaf's) doesn't mean every book changed.
        assertEquals(StudyChanges("2026-12-20T03:17:51+00:00", setOf(3, 136), setOf(206, 284), everything = false), changes)

        val cut = """{"until":"u","changes":{"books":{"truncated":true,"rows":[]}},"removed":[]}"""
        assertEquals(true, QuranFoundationRemote.readChanges(cut.byteInputStream(), "s").everything)
    }

    @Test
    fun `reads a surah recording with each verse's timing`() {
        val json = """
            {"audio_file":{"id":911,"chapter_id":1,"file_size":839808.0,"format":"mp3","audio_url":"https://audio.example.test/1.mp3",
             "timestamps":[
               {"verse_key":"1:2","timestamp_from":6090,"timestamp_to":11680,"duration":5590,"segments":[[1,6025,7025]]},
               {"verse_key":"1:1","timestamp_from":0,"timestamp_to":6090.0,"duration":6090,"segments":[[1],[2,580,1409]]},
               {"verse_key":"2:1","timestamp_from":1,"timestamp_to":2}
             ]}}
        """.trimIndent()
        val audio = QuranFoundationRemote.readChapterAudio(json.byteInputStream(), Reciters.AFASY, 1)
        assertEquals(
            ChapterAudio(Reciters.AFASY, 1, "https://audio.example.test/1.mp3", 839_808, listOf(VerseTiming(1, 0, 6_090), VerseTiming(2, 6_090, 11_680))),
            audio,
        )
        assertThrows(IOException::class.java) {
            QuranFoundationRemote.readChapterAudio("""{"audio_file":{"timestamps":[]}}""".byteInputStream(), Reciters.AFASY, 1)
        }
    }
}
