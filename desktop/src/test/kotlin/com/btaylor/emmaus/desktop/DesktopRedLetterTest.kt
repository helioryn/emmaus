package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Token
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopRedLetterTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { it.deleteRecursively() }
    }

    private fun tempStore(): DesktopUserStore {
        val dir = Files.createTempDirectory("emmaus-red-letter-test").toFile().also { tempDirs += it }
        return DesktopUserStore(File(dir, "user.json"))
    }

    @Test
    fun spansCoverOnlyRedTokensInTheStoredText() {
        val tokens = listOf(
            Token("Jesus"),
            Token(" said", red = true),
            Token(", "),
            Token("\"I am", red = true),
            Token(" the way", red = true),
            Token(".\"")
        )
        val text = "Jesus said, \"I am the way.\""
        val spans = DesktopRedLetter.spans(text, tokens)

        // Whitespace between words (including the leading space of " said" and
        // " the way") stays plain; only the words themselves turn red.
        assertEquals(
            listOf("said", "\"I am", "the way"),
            spans.map { text.substring(it.start, it.end) }
        )
        var last = 0
        for (span in spans) {
            assertTrue(span.start >= last)
            assertTrue(span.start < span.end)
            assertTrue(span.end <= text.length)
            last = span.end
        }
    }

    @Test
    fun adjacentRedTokensAreMergedButSpacesStayPlain() {
        val joinedTokens = listOf(
            Token("and "),
            Token("Truly", red = true),
            Token(",", red = true),
            Token(" truly", red = true)
        )
        val joinedText = "and Truly, truly"
        val spans = DesktopRedLetter.spans(joinedText, joinedTokens)
        assertEquals(
            listOf(DesktopRedLetter.Span(4, 10), DesktopRedLetter.Span(11, 16)),
            spans
        )
        assertEquals("Truly,", joinedText.substring(spans[0].start, spans[0].end))
        assertEquals("truly", joinedText.substring(spans[1].start, spans[1].end))

        val spacedTokens = listOf(Token("Truly", red = true), Token(" truly", red = true))
        val spacedText = "Truly truly"
        assertEquals(
            listOf(DesktopRedLetter.Span(0, 5), DesktopRedLetter.Span(6, 11)),
            DesktopRedLetter.spans(spacedText, spacedTokens)
        )
    }

    @Test
    fun whitespaceIsNormalizedLikeTheImporter() {
        val tokens = listOf(
            Token("  For"),
            Token(" God\tso", red = true),
            Token("\n\nloved "),
            Token("the world", red = true),
            Token("  ")
        )
        val text = "For God so loved the world"
        val spans = DesktopRedLetter.spans(text, tokens)
        assertEquals(listOf("God so", "the world"), spans.map { text.substring(it.start, it.end) })
    }

    @Test
    fun leadingWhitespaceDoesNotShiftRedSpans() {
        val tokens = listOf(
            Token("  "),
            Token("red", red = true),
            Token(" plain")
        )
        val text = "red plain"
        assertEquals(listOf(0 to 3), DesktopRedLetter.spans(text, tokens).map { it.start to it.end })
    }

    @Test
    fun textIsUntouchedWhenTokensAreMissingOrOutOfSync() {
        val text = "Jesus wept."
        assertTrue(DesktopRedLetter.spans(text, null).isEmpty())
        assertTrue(DesktopRedLetter.spans(text, emptyList()).isEmpty())
        val different = listOf(Token("Jesus", red = true), Token(" smiled."))
        assertTrue(DesktopRedLetter.spans(text, different).isEmpty())
        // A trailing difference in punctuation also falls back instead of
        // guessing where the red words end.
        val trailing = listOf(Token("Jesus", red = true), Token(" wept"))
        assertTrue(DesktopRedLetter.spans("Jesus wept!", trailing).isEmpty())
    }

    @Test
    fun tokenRangesIdentifyTheExactWordInTheVerse() {
        val tokens = listOf(
            Token("In"),
            Token(" the beginning", strongs = listOf("H7225")),
            Token(" God", strongs = listOf("H430"))
        )
        val text = "In the beginning God"
        val ranges = DesktopRedLetter.tokenSpans(text, tokens)

        assertEquals(listOf("In", "the beginning", "God"), ranges.map { text.substring(it.start, it.end) })
        assertEquals(listOf("H7225"), ranges[1].token.strongs)
        assertTrue(DesktopRedLetter.tokenSpans("In the beginning God.", tokens).isEmpty())
    }

    @Test
    fun versesWithoutRedTokensReturnNoSpans() {
        val plain = listOf(Token("Jesus"), Token(" wept."))
        assertTrue(DesktopRedLetter.spans("Jesus wept.", plain).isEmpty())
        val blankRed = listOf(Token("Jesus"), Token("  ", red = true))
        assertTrue(DesktopRedLetter.spans("Jesus", blankRed).isEmpty())
    }

    @Test
    fun redLetterDefaultsOnAndPersistsBothWays() {
        val store = tempStore()
        assertTrue(DesktopSettings.loadRedLetter(store))

        DesktopSettings.saveRedLetter(store, false)
        assertEquals("0", store.setting(DesktopSettings.KEY_RED_LETTER))
        assertFalse(DesktopSettings.loadRedLetter(store))

        DesktopSettings.saveRedLetter(store, true)
        assertEquals("1", store.setting(DesktopSettings.KEY_RED_LETTER))
        assertTrue(DesktopSettings.loadRedLetter(store))

        // Shared `redLetter` values written by Android/macOS.
        store.setSetting(DesktopSettings.KEY_RED_LETTER, "true")
        assertTrue(DesktopSettings.loadRedLetter(store))
        store.setSetting(DesktopSettings.KEY_RED_LETTER, "0")
        assertFalse(DesktopSettings.loadRedLetter(store))
    }
}
