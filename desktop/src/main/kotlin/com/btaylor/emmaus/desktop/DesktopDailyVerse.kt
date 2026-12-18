package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.DailyVerse
import java.time.LocalDate

/**
 * Deterministic "Verse for today" selection, using the same 45 references as
 * the Android and macOS apps (`dayOfYear % references.size`). Keeping the list
 * in one pure object makes the daily choice reproducible and testable without
 * opening the library.
 */
object DesktopDailyVerse {
    data class Reference(val book: Int, val chapter: Int, val verse: Int)

    val references: List<Reference> = listOf(
        Reference(43, 3, 16), Reference(45, 8, 28), Reference(19, 23, 1), Reference(23, 40, 31),
        Reference(24, 29, 11), Reference(40, 11, 28), Reference(50, 4, 13), Reference(48, 2, 8),
        Reference(49, 2, 8), Reference(58, 11, 1), Reference(20, 3, 5), Reference(19, 46, 1),
        Reference(19, 27, 1), Reference(19, 91, 1), Reference(19, 121, 1), Reference(23, 53, 5),
        Reference(26, 36, 26), Reference(43, 14, 6), Reference(43, 15, 5), Reference(44, 1, 8),
        Reference(45, 12, 1), Reference(46, 13, 4), Reference(47, 5, 17), Reference(48, 5, 22),
        Reference(50, 4, 6), Reference(51, 3, 23), Reference(52, 5, 16), Reference(53, 2, 16),
        Reference(55, 1, 7), Reference(58, 4, 12), Reference(59, 1, 5), Reference(60, 5, 7),
        Reference(62, 1, 9), Reference(62, 4, 18), Reference(63, 1, 7), Reference(65, 1, 24),
        Reference(66, 21, 4), Reference(42, 6, 31), Reference(41, 10, 45), Reference(40, 6, 33),
        Reference(19, 34, 8), Reference(19, 37, 4), Reference(19, 119, 105), Reference(23, 41, 10),
        Reference(24, 33, 3)
    )

    fun referenceFor(date: LocalDate): Reference = references[date.dayOfYear % references.size]

    /**
     * Resolves the daily verse text in [translationCode], falling back to KJV
     * when that translation does not cover the reference (matching Android).
     */
    fun resolve(
        date: LocalDate,
        translationCode: String,
        lookup: (translation: String, book: Int, chapter: Int, verse: Int) -> String?
    ): DailyVerse {
        val ref = referenceFor(date)
        val text = lookup(translationCode, ref.book, ref.chapter, ref.verse)
            ?: lookup("KJV", ref.book, ref.chapter, ref.verse)
            ?: ""
        return DailyVerse(ref.book, ref.chapter, ref.verse, text)
    }
}
