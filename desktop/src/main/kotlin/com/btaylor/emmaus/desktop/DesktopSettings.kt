package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.audio.ReadingSpeed
import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.SearchScope
import com.btaylor.emmaus.data.SearchScopeKind

/** The reader position restored on launch. Keys match Android/macOS `settings`. */
data class DesktopPosition(
    val translationCode: String,
    val book: Int,
    val chapter: Int,
    val verse: Int?
)

/**
 * Settings keys and parsing shared by the desktop reader, Home and Settings.
 * Keys use the same names as Android and macOS (`translation`, `book`,
 * `chapter`, `selectedVerse`, `panelScale`, `searchTranslation`, `theme`,
 * `readingSpeed`) so a `user.json` moved between platforms keeps its choices.
 */
object DesktopSettings {
    const val KEY_TRANSLATION = "translation"
    const val KEY_READING_SPEED = "readingSpeed"
    const val KEY_BOOK = "book"
    const val KEY_CHAPTER = "chapter"
    const val KEY_VERSE = "selectedVerse"
    const val KEY_PANEL_SCALE = "panelScale"
    const val KEY_SEARCH_SCOPE = "searchScope"
    const val KEY_SEARCH_BOOK = "searchBook"
    const val KEY_SEARCH_TRANSLATION = "searchTranslation"
    /** Legacy Road/Garden toggle; the merged Journey scene ignores the value but keeps it stored. */
    const val KEY_JOURNEY_VIEW = "journeyView"
    /** Optional reduce-motion override ("1"/"0"); when absent the OS setting is used. */
    const val KEY_REDUCE_MOTION = "reduceMotion"
    const val KEY_RED_LETTER = "redLetter"
    const val KEY_ONBOARDED = "onboarded"
    const val KEY_AUTO_UPDATE_CHECK = "autoUpdateCheck"
    const val KEY_LAST_UPDATE_CHECK = "lastUpdateCheck"
    /** UI language: `system` (follow the OS) or a supported BCP 47 tag (`en`, `es`, `pt-BR`, `fr`, `de`; `en-XA` for QA). */
    const val KEY_LOCALE = "locale"
    const val DEFAULT_LOCALE = "system"
    const val UPDATE_CHECK_INTERVAL_SECONDS = 24L * 60L * 60L

    const val DEFAULT_TRANSLATION = "BSB"
    const val DEFAULT_BOOK = 43
    const val DEFAULT_CHAPTER = 1
    const val DEFAULT_PANEL_SCALE = 1f
    const val MIN_PANEL_SCALE = 0.85f
    const val MAX_PANEL_SCALE = 1.5f

    /** Reads Android/macOS `readingSpeed` (`0.75` style) and snaps it to the slider step. */
    fun parseReadingSpeed(raw: String?): Float = ReadingSpeed.fromSetting(raw?.trim())

    fun loadReadingSpeed(store: DesktopUserStore): Float =
        parseReadingSpeed(store.setting(KEY_READING_SPEED))

    /** Clamps, stores in the shared `0.75` format and returns the value applied. */
    fun saveReadingSpeed(store: DesktopUserStore, multiplier: Float): Float {
        val next = ReadingSpeed.clamp(multiplier)
        val stored = ReadingSpeed.storageValue(next)
        if (store.setting(KEY_READING_SPEED) != stored) {
            store.setSetting(KEY_READING_SPEED, stored)
        }
        return next
    }

    fun parsePanelScale(raw: String?): Float =
        (raw?.trim()?.toFloatOrNull() ?: DEFAULT_PANEL_SCALE)
            .coerceIn(MIN_PANEL_SCALE, MAX_PANEL_SCALE)

    fun loadPanelScale(store: DesktopUserStore): Float =
        parsePanelScale(store.setting(KEY_PANEL_SCALE))

    /** Clamps and persists a panel scale change, returning the stored value. */
    fun adjustPanelScale(store: DesktopUserStore, current: Float, delta: Float): Float {
        val next = (current + delta).coerceIn(MIN_PANEL_SCALE, MAX_PANEL_SCALE)
        if (next != current) store.setSetting(KEY_PANEL_SCALE, next.toString())
        return next
    }

    fun resolveTranslation(stored: String?, installed: Collection<String>): String {
        val available = installed.toSet()
        val clean = stored?.trim().orEmpty()
        return when {
            clean.isNotEmpty() && clean in available -> clean
            DEFAULT_TRANSLATION in available -> DEFAULT_TRANSLATION
            else -> available.minOrNull() ?: DEFAULT_TRANSLATION
        }
    }

    /**
     * Reads the saved position and repairs anything a different library or an
     * older version left behind: missing/uninstalled translation falls back to
     * an installed one, the book must exist and the chapter stays in range.
     */
    fun loadPosition(
        store: DesktopUserStore,
        books: List<Book>,
        installedTranslations: Collection<String>
    ): DesktopPosition {
        val translation = resolveTranslation(store.setting(KEY_TRANSLATION), installedTranslations)
        val storedBook = store.setting(KEY_BOOK).toIntOrNull()
        val book = books.firstOrNull { it.id == storedBook }
            ?: books.firstOrNull { it.id == DEFAULT_BOOK }
            ?: books.firstOrNull()
        val storedChapter = store.setting(KEY_CHAPTER).toIntOrNull()
        val chapter = when {
            storedChapter == null || storedChapter < 1 -> DEFAULT_CHAPTER
            book != null -> storedChapter.coerceAtMost(book.chapters.coerceAtLeast(1))
            else -> storedChapter
        }
        val verse = store.setting(KEY_VERSE).toIntOrNull()?.takeIf { it > 0 }
        return DesktopPosition(
            translationCode = translation,
            book = book?.id ?: storedBook?.takeIf { it in 1..66 } ?: DEFAULT_BOOK,
            chapter = chapter.coerceAtLeast(1),
            verse = verse
        )
    }

    fun positionSettings(
        translationCode: String,
        book: Int,
        chapter: Int,
        verse: Int?
    ): Map<String, String> = mapOf(
        KEY_TRANSLATION to translationCode,
        KEY_BOOK to book.toString(),
        KEY_CHAPTER to chapter.toString(),
        KEY_VERSE to (verse ?: 0).toString()
    )

    fun savePosition(
        store: DesktopUserStore,
        translationCode: String,
        book: Int,
        chapter: Int,
        verse: Int?
    ) {
        store.setSettings(positionSettings(translationCode, book, chapter, verse))
    }

    fun loadSearchScope(store: DesktopUserStore): SearchScope = when (
        store.setting(KEY_SEARCH_SCOPE, "all").trim().lowercase()
    ) {
        "old" -> SearchScope(SearchScopeKind.OLD)
        "new" -> SearchScope(SearchScopeKind.NEW)
        "book" -> store.setting(KEY_SEARCH_BOOK).toIntOrNull()
            ?.takeIf { it in 1..66 }
            ?.let { SearchScope(SearchScopeKind.BOOK, it) }
            ?: SearchScope.All
        else -> SearchScope.All
    }

    fun searchScopeSettings(scope: SearchScope): Map<String, String> = when (scope.kind) {
        SearchScopeKind.ALL -> mapOf(KEY_SEARCH_SCOPE to "all")
        SearchScopeKind.OLD -> mapOf(KEY_SEARCH_SCOPE to "old")
        SearchScopeKind.NEW -> mapOf(KEY_SEARCH_SCOPE to "new")
        SearchScopeKind.BOOK -> mapOf(
            KEY_SEARCH_SCOPE to "book",
            KEY_SEARCH_BOOK to (scope.book ?: 0).toString()
        )
    }

    fun saveSearchScope(store: DesktopUserStore, scope: SearchScope) {
        store.setSettings(searchScopeSettings(scope))
    }

    /** Android/macOS boolean settings are stored as `"1"`/`"0"` in `user.json`. */
    fun parseFlag(raw: String?): Boolean = when (raw?.trim()?.lowercase()) {
        "1", "true" -> true
        else -> false
    }

    private fun saveFlag(store: DesktopUserStore, key: String, enabled: Boolean) {
        val stored = if (enabled) "1" else "0"
        if (store.setting(key) != stored) store.setSetting(key, stored)
    }

    /** Welcome tour completion; shares Android/macOS `settings.onboarded`. */
    fun loadOnboarded(store: DesktopUserStore): Boolean = parseFlag(store.setting(KEY_ONBOARDED))

    fun saveOnboarded(store: DesktopUserStore, done: Boolean) =
        saveFlag(store, KEY_ONBOARDED, done)

    /**
     * Words of Christ in red letters. Matches Android/macOS `settings.redLetter`:
     * missing defaults on (true) and `"1"`/`"true"` enables it.
     */
    fun loadRedLetter(store: DesktopUserStore): Boolean =
        parseFlag(store.setting(KEY_RED_LETTER, "1"))

    fun saveRedLetter(store: DesktopUserStore, enabled: Boolean) =
        saveFlag(store, KEY_RED_LETTER, enabled)

    /** Optional daily update check; off by default so nothing runs unasked. */
    fun loadAutoUpdateCheck(store: DesktopUserStore): Boolean =
        parseFlag(store.setting(KEY_AUTO_UPDATE_CHECK))

    fun saveAutoUpdateCheck(store: DesktopUserStore, enabled: Boolean) =
        saveFlag(store, KEY_AUTO_UPDATE_CHECK, enabled)

    /**
     * Stored UI language choice. `system` means follow the OS; unknown values
     * fall back to `system` so an old or hand-edited `user.json` never breaks.
     * `en-XA` is accepted here as a hidden QA pseudo-locale.
     */
    fun loadLocale(store: DesktopUserStore): String =
        DesktopLocales.canonical(store.setting(KEY_LOCALE, DEFAULT_LOCALE)) ?: DEFAULT_LOCALE

    fun saveLocale(store: DesktopUserStore, value: String) {
        val canonical = DesktopLocales.canonical(value) ?: DEFAULT_LOCALE
        if (store.setting(KEY_LOCALE) != canonical) store.setSetting(KEY_LOCALE, canonical)
    }

    /**
     * True only when the reader opted into the daily check and at least 24
     * hours have passed since the last check (or the clock moved backwards).
     */
    fun shouldAutoCheckForUpdates(store: DesktopUserStore, nowSeconds: Long): Boolean {
        if (!loadAutoUpdateCheck(store)) return false
        val last = store.setting(KEY_LAST_UPDATE_CHECK).trim().toLongOrNull() ?: 0L
        if (last <= 0L) return true
        if (nowSeconds < last) return true
        return nowSeconds - last >= UPDATE_CHECK_INTERVAL_SECONDS
    }

    /** Records the check time in Android/macOS-compatible epoch seconds. */
    fun recordUpdateCheck(store: DesktopUserStore, nowSeconds: Long) {
        val stored = nowSeconds.coerceAtLeast(0L).toString()
        if (store.setting(KEY_LAST_UPDATE_CHECK) != stored) {
            store.setSetting(KEY_LAST_UPDATE_CHECK, stored)
        }
    }
}
