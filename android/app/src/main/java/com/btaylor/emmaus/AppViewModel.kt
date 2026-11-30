package com.btaylor.emmaus

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.btaylor.emmaus.audio.TtsManager
import com.btaylor.emmaus.data.ApiBible
import com.btaylor.emmaus.data.ApiBibleException
import com.btaylor.emmaus.data.ApiKeyStore
import com.btaylor.emmaus.data.BibleDb
import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.BookNote
import com.btaylor.emmaus.data.ChapterData
import com.btaylor.emmaus.data.CommentaryEntry
import com.btaylor.emmaus.data.CrossRef
import com.btaylor.emmaus.data.DailyVerse
import com.btaylor.emmaus.data.InterlinearWord
import com.btaylor.emmaus.data.PlanDay
import com.btaylor.emmaus.data.PlanDefinition
import com.btaylor.emmaus.data.PlanLibrary
import com.btaylor.emmaus.data.ReadingLocation
import com.btaylor.emmaus.data.ReadingPlan
import com.btaylor.emmaus.data.SearchHit
import com.btaylor.emmaus.data.SearchScope
import com.btaylor.emmaus.data.StrongsEntry
import com.btaylor.emmaus.data.Translation
import com.btaylor.emmaus.data.Token
import com.btaylor.emmaus.data.UserStore
import com.btaylor.emmaus.data.Verse
import com.btaylor.emmaus.data.refLabel
import com.btaylor.emmaus.data.verseKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

enum class Screen { HOME, READ, SEARCH, WORD, NOTEBOOK, PLANS }
enum class SheetTab(val label: String) {
    STUDY("Study"), WORD("Word"), ORIGINAL("Original"), COMPARE("Compare"), NOTES("Notes")
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val bible = BibleDb(app)
    val user = UserStore(app)
    val tts = TtsManager(app)
    private val api = ApiBible(app)

    /** False until the bundled library has been unpacked on first launch. */
    var prepared by mutableStateOf(false)
        private set
    var preparing by mutableStateOf(true)
        private set
    /** 0..1 while the bundled library is being unpacked. */
    val prepareProgress = MutableStateFlow(0f)

    private val apiKeys = ApiKeyStore(app)
    var apiKey by mutableStateOf(apiKeys.read().ifEmpty { migrateLegacyKey() })
        private set
    var apiStatus by mutableStateOf<String?>(null)
        private set
    var apiBusy by mutableStateOf(false)
        private set
    var apiCopyright by mutableStateOf<String?>(null)

    var screen by mutableStateOf(Screen.HOME)
    var translationCode by mutableStateOf(user.setting("translation", "KJV"))
    var bookId by mutableStateOf(user.intSetting("book", 43))
    var chapter by mutableStateOf(user.intSetting("chapter", 1))

    var chapterData by mutableStateOf<ChapterData?>(null)
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)

    var selectedVerse by mutableStateOf<Int?>(null)
    var sheetOpen by mutableStateOf(false)
    var sheetTab by mutableStateOf(SheetTab.STUDY)
    var overviewOpen by mutableStateOf(false)
    var bookPickerOpen by mutableStateOf(false)
    var settingsOpen by mutableStateOf(false)

    var selectedStrongs by mutableStateOf<StrongsEntry?>(null)
    var crossRefs by mutableStateOf<List<CrossRef>>(emptyList())
    var commentary by mutableStateOf<List<CommentaryEntry>>(emptyList())
    var interlinear by mutableStateOf<List<InterlinearWord>>(emptyList())
    var studyWords by mutableStateOf<List<StrongsEntry>>(emptyList())
    var selectedWork by mutableStateOf("tyndale")

    // Reading plans

    /** Which plan the Plans screen is showing; null means the list. */
    var openPlanId by mutableStateOf<String?>(null)
    var activePlanId by mutableStateOf(user.setting("activePlan", "bible-year"))
        private set
    private val planCache = mutableMapOf<String, ReadingPlan>()

    fun readingPlan(definition: PlanDefinition): ReadingPlan =
        planCache.getOrPut(definition.id) { PlanLibrary.plan(definition, bible.books) }

    fun planCompleted(definition: PlanDefinition): Int = user.completedPlanDays(definition.id)

    fun currentPlanDay(definition: PlanDefinition): PlanDay? {
        val plan = readingPlan(definition)
        return plan.days.firstOrNull { !user.isPlanDayDone(definition.id, it.day) }
    }

    fun togglePlanDay(definition: PlanDefinition, day: Int) {
        user.setPlanDay(definition.id, day, !user.isPlanDayDone(definition.id, day))
    }

    fun selectPlan(definition: PlanDefinition) {
        activePlanId = definition.id
        user.setSetting("activePlan", definition.id)
    }

    fun openPlanDay(day: PlanDay) {
        val first = day.readings.firstOrNull() ?: return
        open(first.book, first.chapter)
    }

    var searchQuery by mutableStateOf("")
    var searchScope by mutableStateOf(SearchScope.All)
    var searchResults by mutableStateOf<List<SearchHit>>(emptyList())
    var searching by mutableStateOf(false)
    var hasSearched by mutableStateOf(false)
    /** Guards against a slower earlier query landing after a newer one. */
    private var searchGeneration = 0

    var wordQuery by mutableStateOf("")
    var wordResults by mutableStateOf<List<StrongsEntry>>(emptyList())
    var wordSelected by mutableStateOf<StrongsEntry?>(null)

    var themeName by mutableStateOf(user.setting("theme", "parchment"))
    var fontSize by mutableStateOf(user.intSetting("fontSize", 19))
    var showStrongs by mutableStateOf(user.boolSetting("showStrongs", true))
    var redLetter by mutableStateOf(user.boolSetting("redLetter", true))

    var toast by mutableStateOf<String?>(null)

    /** Codes of installed translation packs; updated after import/removal. */
    var installedPacks by mutableStateOf<List<String>>(emptyList())
        private set

    val activeTranslation: Translation
        get() = bible.translation(translationCode) ?: bible.translations.first()
    val activeBook: Book?
        get() = bible.book(bookId)

    init {
        startPrepare()
    }

    private fun startPrepare() {
        viewModelScope.launch {
            preparing = true
            prepared = false
            error = null
            prepareProgress.value = 0f
            val failure = withContext(Dispatchers.IO) {
                runCatching {
                    bible.prepare { fraction -> prepareProgress.value = fraction }
                }.exceptionOrNull()
            }
            preparing = false
            if (failure != null) {
                this@AppViewModel.error = failure.message?.takeIf { it.isNotBlank() }
                    ?: "Could not open the Bible library."
                loading = false
                return@launch
            }
            prepared = true
            refreshPacks()
            loadChapter(record = true)
        }
    }

    private fun refreshPacks() {
        installedPacks = bible.installedPackCodes()
    }

    fun needsPack(code: String): Boolean = bible.needsPack(code)

    fun isPackInstalled(code: String): Boolean = bible.isInstalled(code)

    fun importPacks(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val results = withContext(Dispatchers.IO) {
                uris.map { uri -> runCatching { bible.installPack(uri, null) } }
            }
            bible.reloadPacks()
            refreshPacks()
            val imported = results.count { it.isSuccess }
            val failure = results.firstOrNull { it.isFailure }?.exceptionOrNull()
            toast = if (imported > 0) {
                "Imported $imported translation${if (imported == 1) "" else "s"}."
            } else {
                "Could not import: ${failure?.message ?: "unknown error"}"
            }
            if (bible.isInstalled(translationCode)) loadChapter(record = false)
        }
    }

    fun removePack(code: String) {
        bible.removePack(code)
        refreshPacks()
        toast = "Removed the $code pack."
        if (translationCode == code) loadChapter(record = false)
    }

    /** Try the first-run unpack again after an error, e.g. once space is freed. */
    fun retryPrepare() {
        if (preparing) return
        startPrepare()
    }

    fun loadChapter(record: Boolean = false) {
        if (!prepared) return
        loading = true
        error = null
        apiCopyright = null
        val requestedBook = bookId
        val requestedChapter = chapter
        val requestedTranslation = translationCode
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                try {
                    val tr = bible.translation(requestedTranslation)
                    if (tr != null && tr.source == "api") {
                        val result = api.chapter(
                            code = tr.code,
                            bibleId = tr.bibleId ?: "",
                            name = tr.name,
                            book = requestedBook,
                            chapter = requestedChapter,
                            key = user.setting("apiKey")
                        )
                        Outcome(
                            data = ChapterData(
                                translation = tr.code,
                                book = requestedBook,
                                chapter = requestedChapter,
                                verses = result.verses.map { Verse(it.first, it.second) }
                            ),
                            copyright = result.copyright,
                            error = null
                        )
                    } else {
                        Outcome(
                            data = bible.chapter(requestedTranslation, requestedBook, requestedChapter),
                            copyright = null,
                            error = null
                        )
                    }
                } catch (e: ApiBibleException) {
                    Outcome(null, null, e.message ?: "API.Bible is not available.")
                } catch (e: Exception) {
                    Outcome(null, null, e.message ?: "Could not load this chapter.")
                }
            }
            if (requestedBook != bookId || requestedChapter != chapter || requestedTranslation != translationCode) {
                return@launch
            }
            chapterData = outcome.data
            apiCopyright = outcome.copyright
            loading = false
            if (outcome.data == null) {
                error = outcome.error ?: "This chapter is not available in ${activeTranslation.short}."
            }
            user.setSetting("book", bookId)
            user.setSetting("chapter", chapter)
            user.setSetting("translation", translationCode)
            if (record) user.recordRead(requestedBook, requestedChapter)
            val verse = selectedVerse
            if (sheetOpen && verse != null) loadStudy(verse)
        }
    }

    private data class Outcome(
        val data: ChapterData?,
        val copyright: String?,
        val error: String?
    )

    // ---- API.Bible ---------------------------------------------------------

    /** Keys before 1.1 lived in user.json; move one into the keystore and forget it. */
    private fun migrateLegacyKey(): String {
        val legacy = user.setting("apiKey", "").trim()
        if (legacy.isEmpty()) return ""
        apiKeys.write(legacy)
        user.removeSetting("apiKey")
        return legacy
    }

    fun saveApiKey(value: String) {
        val clean = value.trim()
        apiKey = clean
        apiKeys.write(clean)
        apiStatus = null
    }

    fun testApiKey() {
        if (apiBusy) return
        val key = apiKey.trim()
        if (key.isEmpty()) {
            apiStatus = "Paste your key first."
            return
        }
        apiBusy = true
        apiStatus = "Checking…"
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { api.test(key) }
            }
            apiBusy = false
            apiStatus = result.fold(
                onSuccess = { "Connected — $it English Bibles available." },
                onFailure = { it.message ?: "That key did not work." }
            )
        }
    }

    fun clearApiCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { api.clearCache() }
            apiStatus = "Downloaded chapters cleared."
        }
    }

    fun showBookOverview(book: Int = bookId) {
        val target = book.coerceIn(1, 66)
        screen = Screen.READ
        sheetOpen = false
        selectedVerse = null
        selectedStrongs = null
        overviewOpen = true
        if (target != bookId) {
            bookId = target
            chapter = user.lastChapter(target) ?: 1
            user.setSetting("book", bookId)
            user.setSetting("chapter", chapter)
            loadChapter(record = false)
        }
    }

    fun closeOverview() {
        overviewOpen = false
    }

    fun open(book: Int, chapter: Int, verse: Int? = null) {
        overviewOpen = false
        bookId = book.coerceIn(1, 66)
        this.chapter = chapter.coerceAtLeast(1)
        selectedVerse = verse
        sheetOpen = false
        screen = Screen.READ
        loadChapter(record = true)
    }

    fun openNote(book: Int, chapter: Int, verse: Int) {
        open(book, chapter, verse)
        sheetTab = SheetTab.NOTES
        sheetOpen = true
        loadStudy(verse)
    }

    fun continueReading(book: Int) {
        open(book, user.lastChapter(book) ?: 1)
    }

    fun readChapters(book: Int): Set<Int> = user.readChapters(book)
    fun lastChapter(book: Int): Int? = user.lastChapter(book)
    fun chapterHasMarks(book: Int, chapter: Int): Boolean = user.chapterHasMarks(book, chapter)
    fun notesInBook(book: Int): List<BookNote> = user.notesInBook(book)
    fun recentNotes(limit: Int = 4): List<BookNote> = user.recentNotes(limit)
    fun recentReadings(limit: Int = 6): List<ReadingLocation> = user.recentReadings(limit)
    val streak: Int get() = user.streak
    val startedBooks: Int get() = user.startedBooks

    fun versePreview(book: Int, chapter: Int): String =
        bible.verseText(translationCode, book, chapter, 1)
            ?: bible.verseText("KJV", book, chapter, 1)
            ?: ""

    private val dailyReferences = listOf(
        Triple(43, 3, 16), Triple(45, 8, 28), Triple(19, 23, 1), Triple(23, 40, 31),
        Triple(24, 29, 11), Triple(40, 11, 28), Triple(50, 4, 13), Triple(48, 2, 8),
        Triple(49, 2, 8), Triple(58, 11, 1), Triple(20, 3, 5), Triple(19, 46, 1),
        Triple(19, 27, 1), Triple(19, 91, 1), Triple(19, 121, 1), Triple(23, 53, 5),
        Triple(26, 36, 26), Triple(43, 14, 6), Triple(43, 15, 5), Triple(44, 1, 8),
        Triple(45, 12, 1), Triple(46, 13, 4), Triple(47, 5, 17), Triple(48, 5, 22),
        Triple(50, 4, 6), Triple(51, 3, 23), Triple(52, 5, 16), Triple(53, 2, 16),
        Triple(55, 1, 7), Triple(58, 4, 12), Triple(59, 1, 5), Triple(60, 5, 7),
        Triple(62, 1, 9), Triple(62, 4, 18), Triple(63, 1, 7), Triple(65, 1, 24),
        Triple(66, 21, 4), Triple(42, 6, 31), Triple(41, 10, 45), Triple(40, 6, 33),
        Triple(19, 34, 8), Triple(19, 37, 4), Triple(19, 119, 105), Triple(23, 41, 10),
        Triple(24, 33, 3)
    )

    fun dailyVerse(): DailyVerse {
        val reference = dailyReferences[LocalDate.now().dayOfYear % dailyReferences.size]
        val (book, chapter, verse) = reference
        val text = bible.verseText(translationCode, book, chapter, verse)
            ?: bible.verseText("KJV", book, chapter, verse)
            ?: ""
        return DailyVerse(book, chapter, verse, text)
    }

    fun openReference(reference: String): Boolean {
        val r = parseReference(reference) ?: return false
        open(r.first, r.second, r.third)
        return true
    }

    fun nextChapter() {
        val book = activeBook ?: return
        if (chapter < book.chapters) open(bookId, chapter + 1)
        else if (bookId < 66) open(bookId + 1, 1)
    }

    fun previousChapter() {
        if (chapter > 1) open(bookId, chapter - 1)
        else if (bookId > 1) {
            val prev = bible.book(bookId - 1)
            open(bookId - 1, prev?.chapters ?: 1)
        }
    }

    fun changeTranslation(code: String) {
        if (bible.translation(code) == null) return
        translationCode = code
        selectedStrongs = null
        user.setSetting("translation", code)
        loadChapter()
    }

    fun selectVerse(verse: Int) {
        selectedVerse = verse
        selectedStrongs = null
        loadStudy(verse)
        sheetTab = SheetTab.STUDY
        sheetOpen = true
    }

    fun selectWord(verse: Int, strongsId: String) {
        selectedVerse = verse
        selectedStrongs = bible.strongs(strongsId)
        loadStudy(verse)
        sheetTab = SheetTab.WORD
        sheetOpen = true
    }

    fun openStrongs(id: String) {
        selectedStrongs = bible.strongs(id)
        sheetTab = SheetTab.WORD
        sheetOpen = true
    }

    private fun loadStudy(verse: Int) {
        selectedVerse = verse
        viewModelScope.launch {
            val b = bookId
            val c = chapter
            val result = withContext(Dispatchers.IO) {
                val refs = bible.crossReferences(b, c, verse, 30)
                val comm = bible.commentary(b, c, verse)
                val inter = bible.interlinear(b, c, verse)
                val v = chapterData?.verses?.firstOrNull { it.number == verse }
                val ids = v?.tokens?.flatMap { it.strongs }?.distinct() ?: emptyList()
                val words = ids.mapNotNull { bible.strongs(it) }
                Quad(refs, comm, inter, words)
            }
            crossRefs = result.refs
            commentary = result.commentary
            interlinear = result.interlinear
            studyWords = result.words
            if (commentary.isNotEmpty()) {
                val works = commentary.map { it.work }.distinct()
                if (selectedWork !in works) selectedWork = preferredWork(works)
            }
            if (selectedStrongs == null) studyWords.firstOrNull()?.let { selectedStrongs = it }
        }
    }

    fun selectTab(tab: SheetTab) {
        sheetTab = tab
        if (tab == SheetTab.WORD && selectedStrongs == null) {
            selectedStrongs = studyWords.firstOrNull()
        }
    }

    fun preferenceWork(work: String) {
        selectedWork = work
    }

    fun commentaryWorks(): List<String> = commentary.map { it.work }.distinct()

    fun commentaryForSelected(): List<CommentaryEntry> =
        commentary.filter { it.work == selectedWork }

    private fun preferredWork(works: List<String>): String {
        for (w in listOf("tyndale", "matthew-henry", "jamieson-fausset-brown", "geneva", "scofield")) {
            if (w in works) return w
        }
        return works.firstOrNull() ?: "tyndale"
    }

    // Search

    fun runSearch() {
        val q = searchQuery.trim()
        searchGeneration++
        if (q.isEmpty()) {
            searchResults = emptyList()
            hasSearched = false
            searching = false
            return
        }
        if (q.uppercase().matches(Regex("^[HG]\\s*0*\\d{1,5}[A-Z]?$"))) {
            searching = false
            wordQuery = q
            screen = Screen.WORD
            runWordStudy()
            return
        }
        if (parseReference(q) != null && q.any { it.isDigit() }) {
            searching = false
            openReference(q)
            return
        }
        val translation = translationCode
        val scope = searchScope
        val generation = searchGeneration
        searching = true
        hasSearched = true
        viewModelScope.launch {
            val hits = withContext(Dispatchers.IO) { bible.search(q, translation, scope) }
            if (generation != searchGeneration) return@launch
            searchResults = hits
            searching = false
        }
    }

    // Word study

    fun runWordStudy() {
        val q = wordQuery.trim()
        if (q.isEmpty()) {
            wordResults = emptyList()
            wordSelected = null
            return
        }
        val strongMatch = Regex("^[HG]\\s*0*\\d{1,5}[A-Z]?$").matches(q.uppercase())
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                if (strongMatch) {
                    listOfNotNull(bible.strongs(q))
                } else {
                    bible.searchStrongs(q)
                }
            }
            wordResults = result
            wordSelected = result.firstOrNull()
        }
    }

    // Notes & marks

    fun note(verse: Int): String = user.note(bookId, chapter, verse) ?: ""
    fun saveNote(verse: Int, text: String) = user.saveNote(bookId, chapter, verse, text)
    fun highlight(verse: Int): Int? = user.highlight(bookId, chapter, verse)
    fun setHighlight(verse: Int, color: Int?) = user.setHighlight(bookId, chapter, verse, color)
    fun isBookmarked(verse: Int): Boolean = user.isBookmarked(bookId, chapter, verse)
    fun toggleBookmark(verse: Int) {
        user.toggleBookmark(bookId, chapter, verse)
        toast = if (isBookmarked(verse)) "Bookmarked" else "Bookmark removed"
    }

    // Appearance

    fun setTheme(theme: String) {
        themeName = theme
        user.setSetting("theme", theme)
    }

    fun updateFontSize(size: Int) {
        fontSize = size.coerceIn(15, 28)
        user.setSetting("fontSize", fontSize)
    }

    fun updateShowStrongs(value: Boolean) {
        showStrongs = value
        user.setSetting("showStrongs", value)
    }

    fun updateRedLetter(value: Boolean) {
        redLetter = value
        user.setSetting("redLetter", value)
    }

    // Audio

    fun speakWord(text: String, lang: String, slow: Boolean = false) {
        tts.speakWord(text, lang, slow)
    }

    fun speakChapter() {
        val verses = chapterData?.verses ?: return
        if (verses.isEmpty()) return
        tts.speakChapter(verses.map { it.number to it.text }, activeTranslation.langCode)
    }

    fun toggleSpeech() {
        if (tts.speaking) tts.stop() else speakChapter()
    }

    // Reference parser

    private val aliases: Map<String, Int> = buildMap {
        bible.books.forEach { b ->
            put(b.name.lowercase(), b.id)
            put(b.short.lowercase(), b.id)
        }
        val extra = mapOf(
            "gen" to 1, "ge" to 1, "ex" to 2, "exo" to 2, "lev" to 3, "num" to 4, "deut" to 5,
            "josh" to 6, "judg" to 7, "ruth" to 8, "1sa" to 9, "2sa" to 10, "1ki" to 11, "2ki" to 12,
            "1ch" to 13, "2ch" to 14, "ezr" to 15, "neh" to 16, "est" to 17, "job" to 18,
            "ps" to 19, "psa" to 19, "prov" to 20, "eccl" to 21, "song" to 22, "isa" to 23,
            "jer" to 24, "lam" to 25, "ezek" to 26, "dan" to 27, "hos" to 28, "joel" to 29,
            "amos" to 30, "obad" to 31, "jonah" to 32, "mic" to 33, "nah" to 34, "hab" to 35,
            "zeph" to 36, "hag" to 37, "zech" to 38, "mal" to 39, "matt" to 40, "mt" to 40,
            "mark" to 41, "mk" to 41, "luke" to 42, "lk" to 42, "john" to 43, "jn" to 43,
            "acts" to 44, "rom" to 45, "1cor" to 46, "2cor" to 47, "gal" to 48, "eph" to 49,
            "phil" to 50, "col" to 51, "1thess" to 52, "2thess" to 53, "1tim" to 54, "2tim" to 55,
            "titus" to 56, "phlm" to 57, "heb" to 58, "jas" to 59, "1pet" to 60, "2pet" to 61,
            "1john" to 62, "2john" to 63, "3john" to 64, "jude" to 65, "rev" to 66
        )
        putAll(extra)
    }

    fun parseReference(input: String): Triple<Int, Int, Int?>? {
        val s = input.trim().lowercase().replace(Regex("\\s+"), " ")
        val m = Regex("^([1-3]?\\s*[a-z][a-z ]*?)\\s*(\\d+)(?:\\s*[:.]\\s*(\\d+))?$").find(s) ?: return null
        val rawBook = m.groupValues[1].trim()
        val book = aliases[rawBook] ?: aliases[rawBook.replace(" ", "")]
        val chapter = m.groupValues[2].toIntOrNull() ?: return null
        val verse = m.groupValues[3].toIntOrNull()
        if (book == null) return null
        return Triple(book, chapter, verse)
    }

    fun refLabel(verse: Int? = null): String = refLabel(activeBook, chapter, verse)

    fun openUrl(context: android.content.Context, url: String) {
        try {
            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
        } catch (_: Exception) {
        }
    }

    fun theologianUrl(name: String): String {
        val q = refLabel(selectedVerse).replace(" ", "+")
        return when (name) {
            "Grace to You" -> "https://www.gty.org/search?q=$q"
            "Desiring God" -> "https://www.desiringgod.org/search/results?q=$q"
            "Ligonier" -> "https://learn.ligonier.org/search?q=$q"
            "The Gospel Coalition" -> "https://www.thegospelcoalition.org/search/?q=$q"
            else -> "https://biblehub.com/search/?q=$q"
        }
    }

    override fun onCleared() {
        tts.shutdown()
        super.onCleared()
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D) {
        val refs: A get() = a
        val commentary: B get() = b
        val interlinear: C get() = c
        val words: D get() = d
    }
}
