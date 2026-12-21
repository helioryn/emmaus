package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.BookNote
import com.btaylor.emmaus.data.Handout
import com.btaylor.emmaus.data.HandoutInputs
import com.btaylor.emmaus.data.NoteExport
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopExportsTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempDir(): File =
        Files.createTempDirectory("emmaus-desktop-exports-test").toFile().also { tempDirs += it }

    private val bookNames = mapOf(1 to "Genesis", 19 to "Psalms", 43 to "John", 45 to "Romans")
    private fun name(id: Int): String = bookNames[id] ?: "Book $id"

    private val day = LocalDate.of(2026, 12, 17)

    // Notebook Markdown

    @Test
    fun notesMarkdownIncludesTagsBacklinksHighlightsAndBookmarks() {
        val notes = listOf(
            BookNote(43, 3, 17, "This echoes John 3:16.", 30L),
            BookNote(43, 3, 16, "  For God so loved the world  ", 20L),
            BookNote(19, 23, 1, "The Lord is my shepherd.", 10L)
        )
        val tags = mapOf("43-3-16" to listOf("grace", "love"))
        val highlights = mapOf("43-3-16" to 2, "19-23-1" to 0)
        val bookmarks = listOf("19-23-1", "43-3-16")
        val md = DesktopExports.notesMarkdown(
            notes = notes,
            bookmarkKeys = bookmarks,
            highlights = highlights,
            noteTags = tags,
            allNotes = notes,
            bookName = ::name,
            today = day
        )
        assertTrue(md.startsWith("# Emmaus Study Notes\n\n_Exported 2026-12-17_\n\n"))
        assertTrue(md.indexOf("## Psalms") < md.indexOf("## John"))
        assertTrue(md.indexOf("### John 3:16") < md.indexOf("### John 3:17"))
        assertTrue(md.contains("### John 3:16\n\nFor God so loved the world\n\nTags: #grace #love\n\nMentioned in: John 3:17\n"))
        assertTrue(md.contains("### Psalms 23:1\n\nThe Lord is my shepherd.\n"))
        assertTrue(md.contains("## Highlights\n\n- Psalms 23:1 — amber\n- John 3:16 — sage\n"))
        assertTrue(md.contains("## Bookmarks\n\n- Psalms 23:1\n- John 3:16\n"))
        assertEquals(md, DesktopExports.notesMarkdown(notes, bookmarks, highlights, tags, notes, ::name, day))

        // Without extras the wrapper is byte-for-byte the shared builder.
        assertEquals(
            NoteExport.markdown(notes, bookmarks, ::name, day),
            DesktopExports.notesMarkdown(notes, bookmarks, emptyMap(), emptyMap(), emptyList(), ::name, day)
        )
    }

    @Test
    fun selectedNoteKeepsItsOwnTagsAndBacklinksOnly() {
        val target = BookNote(43, 3, 16, "For God so loved the world", 20L)
        val other = BookNote(45, 8, 28, "Like John 3:16, this is love.", 30L)
        val md = DesktopExports.notesMarkdown(
            notes = listOf(target),
            bookmarkKeys = emptyList(),
            highlights = emptyMap(),
            noteTags = mapOf("43-3-16" to listOf("love")),
            allNotes = listOf(target, other),
            bookName = ::name,
            today = day
        )
        assertTrue(md.contains("### John 3:16\n\nFor God so loved the world\n\nTags: #love\n\nMentioned in: Romans 8:28\n"))
        assertFalse(md.contains("### Romans 8:28"))
        assertFalse(md.contains("## Highlights"))
        assertFalse(md.contains("## Bookmarks"))
    }

    @Test
    fun backlinksAreSortedCaseInsensitiveAndExcludeSelf() {
        val notes = listOf(
            BookNote(43, 3, 16, "self mention John 3:16", 0L),
            BookNote(45, 8, 28, "see john 3:16 for this", 0L),
            BookNote(1, 1, 1, "also JOHN 3:16", 0L)
        )
        val links = DesktopExports.backlinks(notes, ::name)
        assertEquals(mapOf("43-3-16" to listOf("Genesis 1:1", "Romans 8:28")), links)
    }

    // Handout Markdown and PDF

    private fun sampleHandout(verses: List<Pair<Int, String>> = listOf(
        1 to "There was a man of the Pharisees named Nicodemus.",
        16 to "For God so loved the world."
    )): HandoutInputs = HandoutInputs(
        reference = "John 3",
        translationName = "Berean Standard Bible",
        credit = "Public domain",
        verses = verses,
        notes = mapOf(16 to "God's love for the world"),
        exportedOn = day
    )

    @Test
    fun handoutMarkdownUsesSharedBuilderAndWritesThroughValidation() {
        val inputs = sampleHandout()
        val md = DesktopExports.handoutMarkdown(inputs)
        assertEquals(Handout.chapter(inputs), md)
        assertTrue(md.startsWith("# John 3\n\n*Berean Standard Bible*\n\n"))
        assertTrue(md.contains("**16** For God so loved the world.\n\n"))
        assertTrue(md.contains("## Notes\n\n- **16** God's love for the world\n"))
        assertTrue(md.contains("Scripture: Public domain\nPrepared with Emmaus on 2026-12-17."))

        val dir = tempDir()
        val target = File(dir, "John 3 Handout.md")
        assertNull(DesktopExports.writeHandoutMarkdown(inputs, target))
        assertEquals(md, target.readText(Charsets.UTF_8))
        assertEquals(
            "That path is a folder. Choose a file name ending in .md.",
            DesktopExports.writeHandoutMarkdown(inputs, dir)
        )
    }

    @Test
    fun handoutPdfIsValidWithContentNotesAndPageNumber() {
        val inputs = sampleHandout()
        val bytes = DesktopHandoutPdf.bytes(inputs)
        assertTrue(bytes.size > 500)
        assertTrue(String(bytes, 0, 5, Charsets.ISO_8859_1).startsWith("%PDF-"))

        val file = File(tempDir(), "John 3.pdf")
        file.writeBytes(bytes)
        PDDocument.load(file).use { document ->
            assertEquals(1, document.numberOfPages)
            val text = PDFTextStripper().getText(document)
            assertTrue(text.contains("John 3"), text)
            assertTrue(text.contains("Berean Standard Bible"), text)
            assertTrue(text.contains("Nicodemus"), text)
            assertTrue(text.contains("1 "), text)
            assertTrue(text.contains("16 For God so loved the world."), text)
            assertTrue(text.contains("Notes"), text)
            assertTrue(text.contains("God's love for the world"), text)
            assertTrue(text.contains("Scripture: Public domain"), text)
            assertTrue(text.contains("Prepared with Emmaus on 2026-12-17."), text)
            assertTrue(text.contains("Page 1 of 1"), text)
        }
        // Same content gives the same extracted text.
        val second = File(tempDir(), "again.pdf").also { it.writeBytes(DesktopHandoutPdf.bytes(inputs)) }
        val firstText = PDDocument.load(file).use { PDFTextStripper().getText(it) }
        val secondText = PDDocument.load(second).use { PDFTextStripper().getText(it) }
        assertEquals(firstText, secondText)
    }

    @Test
    fun handoutPdfPaginatesNumbersPagesAndWrapsLongContent() {
        val longWord = "faith".repeat(90)
        val verses = (1..180).map { number ->
            number to if (number == 12) "A very long word: $longWord" else
                "Verse $number with enough words to wrap across a couple of lines on the page so pagination is exercised."
        }
        val inputs = sampleHandout(verses = verses)
        val file = File(tempDir(), "long.pdf")
        file.writeBytes(DesktopHandoutPdf.bytes(inputs))
        PDDocument.load(file).use { document ->
            val pages = document.numberOfPages
            assertTrue(pages >= 2, "expected multiple pages, got $pages")
            val text = PDFTextStripper().getText(document)
            for (page in 1..pages) {
                assertTrue(text.contains("Page $page of $pages"), "missing footer for page $page")
            }
            assertTrue(text.contains("Verse 180"), "last verse should be present")
            val squeezed = text.filterNot { it.isWhitespace() }
            assertTrue(squeezed.contains(longWord), "long word should wrap without losing letters")
        }
    }

    @Test
    fun handoutPdfHandlesUnicodeAndFallbackCharacters() {
        val inputs = HandoutInputs(
            reference = "John 1",
            translationName = "Test — Edition",
            credit = "© Example",
            verses = listOf(1 to "Ἐν ἀρχῇ ἦν ὁ λόγος — “light” שלום"),
            notes = mapOf(1 to "Note with em dash — and ellipsis…"),
            exportedOn = day
        )
        val file = File(tempDir(), "unicode.pdf")
        assertNull(DesktopExports.writeHandoutPdf(inputs, file))
        PDDocument.load(file).use { document ->
            assertEquals(1, document.numberOfPages)
            val text = PDFTextStripper().getText(document)
            assertTrue(text.contains("John 1"), text)
            assertTrue(text.contains("Ἐν ἀρχῇ ἦν ὁ λόγος"), text)
            assertTrue(text.contains("שלום"), text)
            assertTrue(text.contains("Note with em dash"), text)
            assertTrue(text.contains("Page 1 of 1"), text)
        }
    }

    @Test
    fun handoutPdfEmbedsCommonNonLatinScriptsForExtraction() {
        val greek = "Ἐν ἀρχῇ ἦν ὁ λόγος"
        val hebrew = "בְּרֵאשִׁית בָּרָא אֱלֹהִים"
        val cyrillic = "В начале было Слово"
        val turkish = "Yorumsuz Türkçe Çeviri: ı ş ğ İ"
        val arabic = "في البدء كان الكلمة"
        val persian = "در ابتدا کلمه بود"
        val inputs = HandoutInputs(
            reference = "Unicode 1",
            translationName = "Multi-script Edition",
            credit = "Public domain",
            verses = listOf(
                1 to greek,
                2 to hebrew,
                3 to cyrillic,
                4 to turkish,
                5 to arabic,
                6 to persian,
                7 to "Latin with — em dash, “quotes” and ellipsis…"
            ),
            notes = emptyMap(),
            exportedOn = day
        )
        val file = File(tempDir(), "scripts.pdf")
        assertNull(DesktopExports.writeHandoutPdf(inputs, file))
        PDDocument.load(file).use { document ->
            val text = PDFTextStripper().getText(document)
            assertTrue(text.contains(greek), text)
            assertTrue(text.contains(hebrew), text)
            assertTrue(text.contains(cyrillic), text)
            assertTrue(text.contains(turkish), text)
            assertTrue(text.contains(arabic), text)
            assertTrue(text.contains(persian), text)
            assertTrue(text.contains("Latin with — em dash, “quotes” and ellipsis…"), text)
            assertFalse(text.contains("could not be rendered"), text)
            assertFalse(text.contains("?"), text)
        }
    }

    @Test
    fun handoutPdfHandlesUnicodeWhitespaceWithoutHanging() {
        val inputs = HandoutInputs(
            reference = "John 3",
            translationName = "Berean Standard Bible",
            credit = "Public domain",
            verses = listOf(
                1 to "A\u00A0B",
                2 to "A\u2009B",
                3 to "A\u3000B",
                4 to "Mixed\u00A0one\u2009two\u3000three"
            ),
            notes = mapOf(
                16 to "God's love\u00A0for\u2009the\u3000world",
                1 to "Note\u00A0with\u2009space\u3000here"
            ),
            exportedOn = day
        )
        val file = File(tempDir(), "whitespace.pdf")
        assertNull(DesktopExports.writeHandoutPdf(inputs, file))
        PDDocument.load(file).use { document ->
            val text = PDFTextStripper().getText(document)
            val normalized = text.replace(Regex("\\s+"), " ")
            assertTrue(normalized.contains("1 A B"), text)
            assertTrue(normalized.contains("2 A B"), text)
            assertTrue(normalized.contains("3 A B"), text)
            assertTrue(normalized.contains("4 Mixed one two three"), text)
            assertTrue(normalized.contains("Note with space here"), text)
            assertTrue(text.contains("Page 1 of 1"), text)
        }
    }

    @Test
    fun handoutPdfMirrorsBracketsInRtlText() {
        val parentheses = "(בראשית)"
        val mixed = "ראה (John 3:16) כאן"
        val brackets = "ראה [John 3:16] כאן"
        val inputs = sampleHandout(
            verses = listOf(
                1 to parentheses,
                2 to mixed,
                3 to brackets
            )
        )
        val file = File(tempDir(), "rtl-brackets.pdf")
        assertNull(DesktopExports.writeHandoutPdf(inputs, file))
        PDDocument.load(file).use { document ->
            val text = PDFTextStripper().getText(document)
            assertTrue(text.contains(parentheses), text)
            assertTrue(text.contains(mixed), text)
            assertTrue(text.contains(brackets), text)
            assertFalse(text.contains(")בראשית("), text)
        }
    }

    @Test
    fun handoutPdfPreservesCurlyQuotesInRtlRuns() {
        val hebrewQuotes = "“שלום”"
        val mixed = "ראה “John 3:16” כאן"
        val pesGuillemets = "و خدا گفت: «روشنایی بشود.» و روشنایی شد."
        val pesQuotes = "گویند: “این زوجه اوست.”"
        val inputs = sampleHandout(
            verses = listOf(
                1 to hebrewQuotes,
                2 to mixed,
                3 to pesGuillemets,
                4 to pesQuotes
            )
        )
        val file = File(tempDir(), "rtl-quotes.pdf")
        assertNull(DesktopExports.writeHandoutPdf(inputs, file))
        PDDocument.load(file).use { document ->
            val text = PDFTextStripper().getText(document)
            val normalized = text.replace(Regex("\\s+"), " ")
            assertTrue(normalized.contains(hebrewQuotes), text)
            assertTrue(normalized.contains(mixed), text)
            assertTrue(normalized.contains(pesGuillemets), text)
            assertTrue(normalized.contains(pesQuotes), text)
            assertFalse(normalized.contains("”שלום“"), text)
            assertFalse(normalized.contains("”John 3:16“"), text)
        }
    }

    @Test
    fun handoutPdfDropsUnsupportedHebrewCantillationMarks() {
        val verse = "בְּרֵאשִׁ֖ית בָּרָ֣א אֱלֹהִ֑ים אֵ֥ת הַשָּׁמַ֖יִם וְאֵ֥ת הָאָֽרֶץ׃"
        val expected = verse.filterNot {
            it in '\u0591'..'\u05AE' || it == '\u05C4' || it == '\u05C5'
        }
        val inputs = sampleHandout(verses = listOf(1 to verse))
        val file = File(tempDir(), "hebrew-genesis.pdf")
        assertNull(DesktopExports.writeHandoutPdf(inputs, file))
        PDDocument.load(file).use { document ->
            val text = PDFTextStripper().getText(document)
            val normalized = text.replace(Regex("\\s+"), " ")
            assertTrue(normalized.contains(expected), text)
            assertTrue(normalized.contains("בְּרֵאשִׁית"), text)
            assertFalse(normalized.contains("?"), text)
            assertFalse(normalized.contains("could not be rendered"), text)
        }
    }

    @Test
    fun handoutPdfFoldsAlifWaslaAndPersianHehInRealArabicText() {
        val arabic = "فِي ٱلْبَدْءِ خَلَقَ ٱللهُ ٱلسَّمَاوَاتِ وَٱلْأَرْضَ."
        val arabicExpected = arabic.replace('\u0671', '\u0627')
        val persian = "دیوها از وی استدعا نموده، گفتند: “هرگاه ما را بیرون کنی، در گلۀ گرازان ما را بفرست.”"
        val persianExpected = persian.replace('\u06C0', '\u0647')
        val inputs = sampleHandout(
            verses = listOf(
                1 to arabic,
                2 to persian
            )
        )
        val file = File(tempDir(), "arabic-genesis.pdf")
        assertNull(DesktopExports.writeHandoutPdf(inputs, file))
        PDDocument.load(file).use { document ->
            val text = PDFTextStripper().getText(document)
            val normalized = text.replace(Regex("\\s+"), " ")
            assertTrue(normalized.contains(arabicExpected), text)
            assertTrue(normalized.contains(persianExpected), text)
            assertTrue(normalized.contains("گله"), text)
            assertFalse(normalized.contains("?"), text)
            assertFalse(normalized.contains("could not be rendered"), text)
        }
    }

    @Test
    fun handoutPdfMirrorsCommonMathSymbolsInRtlText() {
        val lessOrEqual = "ראה ≤ כאן"
        val greaterOrEqual = "ראה ≥ כאן"
        val elementOf = "ראה ∈ כאן"
        val inputs = sampleHandout(
            verses = listOf(
                1 to lessOrEqual,
                2 to greaterOrEqual,
                3 to elementOf
            )
        )
        val file = File(tempDir(), "rtl-math.pdf")
        assertNull(DesktopExports.writeHandoutPdf(inputs, file))
        PDDocument.load(file).use { document ->
            val text = PDFTextStripper().getText(document)
            assertTrue(text.contains(lessOrEqual), text)
            assertTrue(text.contains(greaterOrEqual), text)
            assertTrue(text.contains(elementOf), text)
        }
    }

    @Test
    fun handoutPdfNamesArabicScriptForUnsupportedCharacters() {
        val unsupported = "\u08A0"
        val inputs = sampleHandout(verses = listOf(1 to "Probe $unsupported"))
        val file = File(tempDir(), "arabic-unsupported.pdf")
        assertNull(DesktopExports.writeHandoutPdf(inputs, file))
        PDDocument.load(file).use { document ->
            val text = PDFTextStripper().getText(document)
            val normalized = text.replace(Regex("\\s+"), " ")
            assertTrue(normalized.contains("unsupported scripts (Arabic/Persian)"), text)
            assertTrue(normalized.contains("U+08A0"), text)
            assertTrue(normalized.contains("replaced with \"?\""), text)
        }
    }

    @Test
    fun handoutPdfUnsupportedNoticeCountsDistinctCodePoints() {
        val inputs = sampleHandout(verses = listOf(1 to "中中"))
        val file = File(tempDir(), "distinct-codepoints.pdf")
        assertNull(DesktopExports.writeHandoutPdf(inputs, file))
        PDDocument.load(file).use { document ->
            val text = PDFTextStripper().getText(document)
            val normalized = text.replace(Regex("\\s+"), " ")
            assertTrue(normalized.contains("1 distinct code point"), text)
            assertTrue(normalized.contains("U+4E2D"), text)
            assertTrue(normalized.contains("replaced with \"?\""), text)
        }
    }

    @Test
    fun handoutPdfWarnsForScriptsOutsideTheBundledFont() {
        val chinese = "起初，神创造天地"
        val inputs = sampleHandout(
            verses = listOf(
                1 to "In the beginning $chinese",
                2 to "Regular text stays"
            )
        )
        val file = File(tempDir(), "unsupported.pdf")
        assertNull(DesktopExports.writeHandoutPdf(inputs, file))
        PDDocument.load(file).use { document ->
            val text = PDFTextStripper().getText(document)
            val normalized = text.replace(Regex("\\s+"), " ")
            assertTrue(text.contains("In the beginning"), text)
            assertTrue(text.contains("Regular text stays"), text)
            assertFalse(text.contains(chinese), text)
            assertTrue(normalized.contains("replaced with \"?\""), text)
            assertTrue(normalized.contains("unsupported scripts (CJK)"), text)
            assertTrue(text.contains("U+8D77"), text)
        }
    }

    @Test
    fun handoutPdfFallsBackGracefullyWhenUnicodeFontIsMissing() {
        val inputs = sampleHandout(
            verses = listOf(1 to "Ἐν ἀρχῇ καὶ שלום ı ş ğ", 2 to "Plain Latin survives")
        )
        val file = File(tempDir(), "no-font.pdf")
        file.writeBytes(DesktopHandoutPdf.bytes(inputs) { null })
        PDDocument.load(file).use { document ->
            val text = PDFTextStripper().getText(document)
            val normalized = text.replace(Regex("\\s+"), " ")
            assertTrue(text.contains("John 3"), text)
            assertTrue(text.contains("Plain Latin survives"), text)
            assertTrue(normalized.contains("bundled Unicode font was not found"), text)
            assertTrue(text.contains("?"), text)
            assertTrue(text.contains("Page 1 of 1"), text)
        }
    }

    @Test
    fun exportWritesAreAtomicAndKeepExistingFilesOnFailure() {
        val dir = tempDir()
        val markdown = File(dir, "handout.md")
        markdown.writeText("old markdown")
        assertNull(DesktopExports.writeText("new markdown — ✓", markdown))
        assertEquals("new markdown — ✓", markdown.readText(Charsets.UTF_8))
        assertTrue(dir.listFiles().orEmpty().none { it.name.contains(".tmp-") }, "temp file left behind")

        val pdf = File(dir, "handout.pdf")
        pdf.writeBytes("old bytes".toByteArray())
        val inputs = sampleHandout()
        assertNull(DesktopExports.writeHandoutPdf(inputs, pdf))
        assertTrue(String(pdf.readBytes(), 0, 5, Charsets.ISO_8859_1).startsWith("%PDF-"))
        assertTrue(dir.listFiles().orEmpty().none { it.name.contains(".tmp-") }, "temp file left behind")

        val lockedDir = tempDir()
        val existingMd = File(lockedDir, "existing.md").also { it.writeText("keep me") }
        val existingPdf = File(lockedDir, "existing.pdf").also { it.writeBytes("old pdf bytes".toByteArray()) }
        // Windows has no read-only directory attribute (setWritable returns
        // false), so the failed-write branch below runs on POSIX only.
        if (lockedDir.setWritable(false)) try {
            val textError = DesktopExports.writeText("replacement", existingMd)
            assertNotNull(textError)
            assertTrue(textError.contains("Could not save existing.md"), textError)
            assertEquals("keep me", existingMd.readText())

            val pdfError = DesktopExports.writeHandoutPdf(inputs, existingPdf)
            assertNotNull(pdfError)
            assertTrue(pdfError.contains("Could not save existing.pdf"), pdfError)
            assertEquals("old pdf bytes", existingPdf.readText())
            assertTrue(
                lockedDir.listFiles().orEmpty().none { it.name.contains(".tmp-") },
                "failed export should clean up its temp file"
            )
        } finally {
            lockedDir.setWritable(true)
        }
    }

    // Filenames and validation

    @Test
    fun fileNamesAreSanitisedAndBounded() {
        assertEquals("Emmaus Notes.md", DesktopExports.notesFileName())
        assertEquals(
            "Emmaus Note - John 3.16.md",
            DesktopExports.noteFileName("John", 3, 16)
        )
        assertEquals("John 3 Handout.pdf", DesktopExports.handoutFileName("John 3", "pdf"))
        assertEquals("John 3 Handout.md", DesktopExports.handoutFileName("John 3", "md"))
        assertEquals("Chapter Handout.pdf", DesktopExports.handoutFileName("   ", "pdf"))
        assertEquals(
            "Emmaus-backup-2026-12-17.json",
            DesktopBackup.fileName(LocalDate.of(2026, 12, 17))
        )

        val unsafe = DesktopExports.handoutFileName("A/B\\C:D*E?F\"G<H>I|J\nK", "pdf")
        assertEquals("A B C D E F G H I J K Handout.pdf", unsafe)
        assertFalse(unsafe.contains('/'))
        assertFalse(unsafe.contains('\\'))
        assertFalse(unsafe.contains('\n'))
        val long = DesktopExports.handoutFileName("verylong ".repeat(30), "md")
        assertTrue(long.length <= 95, "filename should be bounded: ${long.length}")
        assertTrue(long.endsWith(".md"))
    }

    @Test
    fun exportValidationReportsClearPathErrors() {
        val dir = tempDir()
        assertNull(DesktopExports.markdownExportError(File(dir, "out.md")))
        assertNull(DesktopExports.pdfExportError(File(dir, "out.pdf")))
        assertNull(DesktopExports.backupExportError(File(dir, "out.json")))

        assertEquals("Choose where to save the Markdown file.", DesktopExports.markdownExportError(null))
        assertEquals("Choose where to save the PDF file.", DesktopExports.pdfExportError(null))
        assertEquals("Choose where to save the backup file.", DesktopExports.backupExportError(null))
        assertEquals("Choose where to save the backup file.", DesktopExports.backupExportError(File("")))
        assertEquals(
            "That path is a folder. Choose a file name ending in .pdf.",
            DesktopExports.pdfExportError(dir)
        )
        assertEquals(
            "That path is a folder. Choose a file name ending in .json.",
            DesktopExports.backupExportError(File("/"))
        )
        val missing = File(dir, "missing").resolve("out.json")
        assertEquals(
            "The folder does not exist: ${File(dir, "missing").absolutePath}",
            DesktopExports.backupExportError(missing)
        )
        val fileAsParent = File(dir, "not-a-folder").also { it.writeText("x") }
        assertEquals(
            "That folder path is not a folder: ${fileAsParent.absolutePath}",
            DesktopExports.pdfExportError(File(fileAsParent, "out.pdf"))
        )

        val target = File(dir, "backup.json")
        assertNull(DesktopExports.writeBackup("{}", target))
        assertEquals("{}", target.readText())
        assertEquals(
            "That path is a folder. Choose a file name ending in .json.",
            DesktopExports.writeBackup("{}", dir)
        )
    }
}
