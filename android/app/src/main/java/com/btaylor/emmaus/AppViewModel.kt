package com.btaylor.emmaus

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.btaylor.emmaus.audio.ReadingSpeed
import com.btaylor.emmaus.audio.TtsManager
import com.btaylor.emmaus.data.BibleDb
import com.btaylor.emmaus.data.DictionaryEntry
import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.BookNote
import com.btaylor.emmaus.data.ChapterData
import com.btaylor.emmaus.data.CommentaryCatalog
import com.btaylor.emmaus.data.GuidesRequest
import com.btaylor.emmaus.data.StudyRequest
import com.btaylor.emmaus.data.CommentaryEntry
import com.btaylor.emmaus.data.CrossRef
import com.btaylor.emmaus.data.DailyVerse
import com.btaylor.emmaus.data.InterlinearWord
import com.btaylor.emmaus.data.Morphology
import com.btaylor.emmaus.data.Milestone
import com.btaylor.emmaus.data.MilestoneSnapshot
import com.btaylor.emmaus.data.Milestones
import com.btaylor.emmaus.data.GuidedPath
import com.btaylor.emmaus.data.GuidedPaths
import com.btaylor.emmaus.data.Occurrence
import com.btaylor.emmaus.data.PackCatalog
import com.btaylor.emmaus.data.PassageHistory
import com.btaylor.emmaus.data.PlanDay
import com.btaylor.emmaus.data.PlanDefinition
import com.btaylor.emmaus.data.PlanLibrary
import com.btaylor.emmaus.data.SavedCustomPlan
import com.btaylor.emmaus.data.SavedCustomPlans
import com.btaylor.emmaus.data.SavedThemeDay
import com.btaylor.emmaus.data.ReadingLocation
import com.btaylor.emmaus.data.ReadingPlan
import com.btaylor.emmaus.data.ReferenceParser
import com.btaylor.emmaus.data.AvailableUpdate
import com.btaylor.emmaus.data.RemotePack
import com.btaylor.emmaus.data.UpdateChecker
import com.btaylor.emmaus.data.UpdateInstaller
import com.btaylor.emmaus.data.SearchHit
import com.btaylor.emmaus.data.SearchScope
import com.btaylor.emmaus.data.Sermon
import com.btaylor.emmaus.data.SermonBuilder
import com.btaylor.emmaus.data.SermonNote
import com.btaylor.emmaus.data.SermonNotes
import com.btaylor.emmaus.data.StrongsEntry
import com.btaylor.emmaus.data.Translation
import com.btaylor.emmaus.data.Token
import com.btaylor.emmaus.data.TopicEntry
import com.btaylor.emmaus.data.Trail
import com.btaylor.emmaus.data.TrailLocation
import com.btaylor.emmaus.data.UserStore
import com.btaylor.emmaus.data.Verse
import com.btaylor.emmaus.data.refLabel
import com.btaylor.emmaus.data.verseKey
import com.btaylor.emmaus.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

enum class Screen {
    HOME, JOURNEY, FOLLOW, READ, SEARCH, LIBRARY, WORD, NOTEBOOK, PLANS, PACKS, SERMONS, SERMON_NOTES,
    DICTIONARY, TOPICS, MEMORY, READING_LOG, STUDY, GUIDES, GUIDE
}
enum class SheetTab {
    STUDY, WORD, ORIGINAL, COMPARE, NOTES
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val bible = BibleDb(app)
    val user = UserStore(app)
    val tts = TtsManager(app)

    private fun str(@StringRes id: Int): String = getApplication<Application>().getString(id)
    private fun str(@StringRes id: Int, vararg args: Any): String =
        getApplication<Application>().getString(id, *args)

    /** Public string lookup for screens that build copy outside composition. */
    fun text(@StringRes id: Int, vararg args: Any): String =
        getApplication<Application>().getString(id, *args)
    private fun qty(@StringRes id: Int, count: Int, vararg args: Any): String =
        getApplication<Application>().resources.getQuantityString(id, count, *args)

    /** False until the bundled library has been unpacked on first launch. */
    var prepared by mutableStateOf(false)
        private set
    var preparing by mutableStateOf(true)
        private set
    /** 0..1 while the bundled library is being unpacked. */
    val prepareProgress = MutableStateFlow(0f)

    var screen by mutableStateOf(Screen.HOME)
    var translationCode by mutableStateOf(user.setting("translation", "BSB"))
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
    var syncOpen by mutableStateOf(false)

    // Reader back/forward history

    private val passageHistory = PassageHistory().apply {
        start(PassageHistory.Entry(bookId, chapter, null))
    }
    var canGoBackInHistory by mutableStateOf(false)
        private set
    var canGoForwardInHistory by mutableStateOf(false)
        private set

    var selectedStrongs by mutableStateOf<StrongsEntry?>(null)
    /** Exact surface text of the deliberately selected word, as tapped. */
    var selectedWordSurface by mutableStateOf<String?>(null)
        private set
    /** Every Strong's ID attached to the tapped token (a token can carry several). */
    var selectedWordIds by mutableStateOf<List<String>>(emptyList())
        private set
    /** Morphology codes of the tapped token occurrence itself. */
    var selectedWordMorph by mutableStateOf<List<String>>(emptyList())
        private set
    var crossRefs by mutableStateOf<List<CrossRef>>(emptyList())
    var commentary by mutableStateOf<List<CommentaryEntry>>(emptyList())
    var interlinear by mutableStateOf<List<InterlinearWord>>(emptyList())
    var studyWords by mutableStateOf<List<StrongsEntry>>(emptyList())
    var selectedWork by mutableStateOf("tyndale")

    /** Where the Study desk opens next; the reader's Study panel passes its verse and work. */
    var studyRequest by mutableStateOf(StudyRequest(bookId, chapter, 1, null))

    /** Where the Chapter guides screen opens next. */
    var guidesRequest by mutableStateOf(GuidesRequest(bookId, chapter))

    fun openStudyDesk(
        book: Int = bookId,
        chapter: Int = this.chapter,
        verse: Int? = selectedVerse,
        work: String? = null
    ) {
        studyRequest = StudyRequest(
            book = book.coerceIn(1, 66),
            chapter = chapter.coerceAtLeast(1),
            verse = (verse ?: 1).coerceAtLeast(1),
            work = work
        )
        sheetOpen = false
        screen = Screen.STUDY
    }

    fun openChapterGuides(
        book: Int = bookId,
        chapter: Int = this.chapter
    ) {
        guidesRequest = GuidesRequest(
            book = book.coerceIn(1, 66),
            chapter = chapter.coerceAtLeast(1)
        )
        sheetOpen = false
        screen = Screen.GUIDES
    }

    // Reading plans

    /** Which plan the Plans screen is showing; null means the list. */
    var openPlanId by mutableStateOf<String?>(null)
    var activePlanId by mutableStateOf(user.setting("activePlan", "bible-year"))
        private set
    private val planCache = mutableMapOf<String, ReadingPlan>()

    /** The plan behind an id, including the user-built "custom" plan. */
    fun planDefinition(id: String): PlanDefinition? =
        PlanLibrary.definition(id) ?: customPlanDefinitions().firstOrNull { it.id == id }

    fun customPlanDefinitions(): List<PlanDefinition> =
        SavedCustomPlans.decode(user.setting("customPlans")).map { saved ->
            if (saved.themeDays.isEmpty()) PlanLibrary.customDefinition(saved.scope, saved.days, saved.name, saved.id)
            else PlanDefinition(saved.id, saved.name, str(R.string.plans_custom_theme_subtitle), saved.days, saved.scope)
        } + listOfNotNull(customPlanDefinition())

    fun customPlanDefinition(): PlanDefinition? {
        val scope = PlanLibrary.parseScope(user.setting("customPlan.scope")) ?: return null
        val days = user.intSetting("customPlan.days", 0)
        if (days <= 0) return null
        return PlanLibrary.customDefinition(scope, days, user.setting("customPlan.name", ""))
    }

    /** Adds a named plan without replacing another plan's days or progress. */
    fun createCustomPlan(scope: IntRange, days: Int, name: String = "") {
        val id = "custom-${java.util.UUID.randomUUID()}"
        val definition = PlanLibrary.customDefinition(scope, days, name, id)
        val saved = SavedCustomPlans.decode(user.setting("customPlans")) +
            SavedCustomPlan(id, definition.name, definition.bookRange, definition.days)
        user.setSetting("customPlans", SavedCustomPlans.encode(saved))
        selectPlan(definition)
        openPlanId = null
    }

    fun deleteCustomPlan(id: String) {
        if (id == PlanLibrary.CUSTOM_PLAN_ID) {
            listOf("customPlan.name", "customPlan.scope", "customPlan.days").forEach(user::removeSetting)
        } else {
            val remaining = SavedCustomPlans.decode(user.setting("customPlans")).filterNot { it.id == id }
            user.setSetting("customPlans", SavedCustomPlans.encode(remaining))
        }
        user.clearPlanDays(id)
        planCache.remove(id)
        if (activePlanId == id) {
            activePlanId = "bible-year"
            user.setSetting("activePlan", activePlanId)
        }
        openPlanId = null
    }

    fun createCustomThematicPlan(name: String, days: List<SavedThemeDay>): Boolean {
        if (name.isBlank() || days.isEmpty() || days.size > 14 || days.any { day ->
                day.book !in 1..66 || day.chapter !in 1..(bible.book(day.book)?.chapters ?: 0) ||
                    day.focus.isBlank() || day.prompt.isBlank()
            }) return false
        val id = "custom-${java.util.UUID.randomUUID()}"
        val scope = days.minOf { it.book }..days.maxOf { it.book }
        val saved = SavedCustomPlans.decode(user.setting("customPlans")) +
            SavedCustomPlan(id, name.trim().take(60), scope, days.size, days)
        user.setSetting("customPlans", SavedCustomPlans.encode(saved))
        selectPlan(PlanDefinition(id, name.trim().take(60), str(R.string.plans_custom_theme_subtitle), days.size, scope))
        openPlanId = null
        return true
    }

    fun readingPlan(definition: PlanDefinition): ReadingPlan =
        planCache.getOrPut(definition.id) {
            val themed = SavedCustomPlans.decode(user.setting("customPlans"))
                .firstOrNull { it.id == definition.id }?.themeDays.orEmpty()
            if (themed.isEmpty()) PlanLibrary.plan(definition, bible.books)
            else ReadingPlan(definition.id, definition.name, definition.subtitle,
                themed.mapIndexed { index, day ->
                    val readings = listOf(com.btaylor.emmaus.data.ReadingLocation(day.book, day.chapter))
                    PlanDay(definition.id, index + 1, readings,
                        PlanLibrary.label(readings, bible.books), day.focus, day.prompt)
                })
        }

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

    /** Adds or removes one verse from memory practice for the reader's verse action. */
    fun toggleMemoryForVerse(book: Int, chapter: Int, verse: Int): Boolean {
        val translation = translationCode
        val added = user.toggleMemoryVerse(book, chapter, verse, translation)
        val reference = refLabel(bible.book(book), chapter, verse)
        toast = if (added) {
            str(R.string.memory_saved_notice, reference, translation)
        } else {
            str(R.string.memory_removed_notice, reference)
        }
        return added
    }

    fun openPlanDay(day: PlanDay) {
        val first = day.readings.firstOrNull() ?: return
        open(first.book, first.chapter)
    }

    var searchQuery by mutableStateOf("")
    var searchScope by mutableStateOf(SearchScope.All)
    var searchResults by mutableStateOf<List<SearchHit>>(emptyList())
    /** The spelling-corrected query that produced [searchResults], if any. */
    var searchCorrectedQuery by mutableStateOf<String?>(null)
        private set
    /** The same query across the pastor's own notes, commentary and the dictionary. */
    var noteHits by mutableStateOf<List<BookNote>>(emptyList())
        private set
    var commentaryHits by mutableStateOf<List<CommentaryEntry>>(emptyList())
        private set
    var dictionaryHits by mutableStateOf<List<DictionaryEntry>>(emptyList())
        private set
    /** Set when the last search failed. Distinct from "no results". */
    var searchError by mutableStateOf<String?>(null)
        private set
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
    var serif by mutableStateOf(user.boolSetting("serif", true))
    var lineSpacing by mutableStateOf(user.intSetting("lineSpacing", 8))
    var verseNumbers by mutableStateOf(user.boolSetting("verseNumbers", true))
    /** Text scale for the study sheet and other panels; the reader has its own size. */
    var panelScale by mutableStateOf(
        (user.setting("panelScale", "1").toFloatOrNull() ?: 1f).coerceIn(0.85f, 1.5f)
    )
        private set

    /** Read-aloud pace multiplier; 1.0 is the pace before this setting existed. */
    var readingSpeed by mutableStateOf(ReadingSpeed.fromSetting(user.setting("readingSpeed")))
        private set

    /** English gloss for every word, under each verse in the reader. */
    var glossReader by mutableStateOf(user.boolSetting("glossReader", false))
        private set
    var chapterGlosses by mutableStateOf<Map<Int, List<String>>>(emptyMap())
        private set

    fun updateGlossReader(on: Boolean) {
        glossReader = on
        user.setSetting("glossReader", on)
        refreshGlosses()
    }

    private fun refreshGlosses() {
        val data = if (glossReader) chapterData else null
        if (data == null) {
            chapterGlosses = emptyMap()
            return
        }
        val book = data.book
        val chapter = data.chapter
        viewModelScope.launch {
            val glosses = withContext(Dispatchers.IO) {
                runCatching { bible.chapterGlosses(book, chapter) }.getOrDefault(emptyMap())
            }
            val current = chapterData
            if (current?.book == book && current.chapter == chapter) chapterGlosses = glosses
        }
    }

    var toast by mutableStateOf<String?>(null)
    data class NoteUndo(val book: Int, val chapter: Int, val verse: Int, val body: String, val updatedAt: Long)
    var noteUndo by mutableStateOf<NoteUndo?>(null)

    /** True until the first-run walkthrough is finished. */
    var onboarding by mutableStateOf(!user.boolSetting("onboarded", false))
        private set

    /** Codes of installed translation packs; updated after import/removal. */
    var installedPacks by mutableStateOf<List<String>>(emptyList())
        private set

    var catalog by mutableStateOf<List<RemotePack>>(emptyList())
        private set
    var catalogLoading by mutableStateOf(false)
        private set
    var catalogError by mutableStateOf<String?>(null)
        private set
    var downloadProgress by mutableStateOf<Map<String, Float>>(emptyMap())
        private set
    private val downloadLock = Any()

    var availableUpdate by mutableStateOf<AvailableUpdate?>(null)
        private set
    var updateChecking by mutableStateOf(false)
        private set
    var updateDownloading by mutableStateOf(false)
        private set
    var updateProgress by mutableStateOf(0f)
        private set
    var updateError by mutableStateOf<String?>(null)
        private set

    val activeTranslation: Translation
        get() = bible.translation(translationCode) ?: bible.translations.first()
    val activeBook: Book?
        get() = bible.book(bookId)

    /** Marks waiting to be celebrated, oldest first. */
    var celebrationQueue by mutableStateOf<List<Milestone>>(emptyList())
        private set

    init {
        tts.setReadingSpeed(readingSpeed)
        user.recordAppOpen()
        user.onChange = { refreshMilestones() }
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
                    ?: str(R.string.app_could_not_open_library)
                loading = false
                return@launch
            }
            prepared = true
            refreshPacks()
            loadChapter(record = true)
            refreshMilestones()
            maybeCheckForUpdates()
        }
    }

    fun milestoneSnapshot(): MilestoneSnapshot {
        val history = user.history.keys.mapNotNull { key ->
            val parts = key.split("-")
            if (parts.size != 2) return@mapNotNull null
            val book = parts[0].toIntOrNull() ?: return@mapNotNull null
            val chapter = parts[1].toIntOrNull() ?: return@mapNotNull null
            book to chapter
        }
        val plansStarted = user.planDays.keys.map { it.substringBefore(":") }.distinct().size
        return Milestones.buildSnapshot(
            activityDays = user.activityDays.keys,
            currentStreak = user.streak,
            history = history,
            books = runCatching { bible.books }.getOrDefault(emptyList()),
            translationsUsed = user.translationsUsed.size,
            packsInstalled = installedPacks.size,
            notes = user.notes.size,
            highlights = user.highlights.size,
            bookmarks = user.bookmarks.size,
            wordStudies = user.eventCount("wordStudy"),
            parsingSearches = user.eventCount("parsingSearch"),
            threads = user.threads.count { it.stops.isNotEmpty() },
            sermons = user.sermons.size,
            plansStarted = plansStarted,
            pathsCompleted = user.completedPathCount()
        )
    }

    /** Re-checks milestones; queues any newly earned ones for celebration. */
    fun refreshMilestones() {
        if (!prepared) return
        val newly = user.syncMilestones(milestoneSnapshot())
        val pending = (newly + user.unseenMilestones()).distinctBy { it.id }
        if (pending.isNotEmpty()) {
            val seenIds = celebrationQueue.map { it.id }.toSet()
            celebrationQueue = (celebrationQueue + pending.filter { it.id !in seenIds }).distinctBy { it.id }
        }
    }

    fun dismissCelebration() {
        val first = celebrationQueue.firstOrNull() ?: return
        user.markMilestoneSeen(first.id)
        celebrationQueue = celebrationQueue.drop(1)
    }

    fun milestoneProgress() =
        Milestones.progress(milestoneSnapshot(), user.earnedMilestoneIds())

    private fun maybeCheckForUpdates() {
        val context = getApplication<Application>()
        if (UpdateInstaller.isPlayInstall(context)) return
        val last = user.setting("lastUpdateCheck", "0").toLongOrNull() ?: 0
        val now = System.currentTimeMillis() / 1000
        if (now - last > 24 * 60 * 60) checkForUpdates(manual = false)
    }

    fun checkForUpdates(manual: Boolean) {
        if (updateChecking || updateDownloading) return
        val context = getApplication<Application>()
        if (UpdateInstaller.isPlayInstall(context)) {
            if (manual) toast = str(R.string.app_update_play)
            return
        }
        updateChecking = true
        updateError = null
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { UpdateChecker.fetch(UpdateInstaller.currentVersion(context)) }
            }
            updateChecking = false
            user.setSetting("lastUpdateCheck", (System.currentTimeMillis() / 1000).toString())
            val update = result.getOrNull()
            val failure = result.exceptionOrNull()
            when {
                failure != null -> if (manual) {
                    toast = str(R.string.app_update_check_failed, failure.message ?: str(R.string.app_network_error))
                }
                update == null -> if (manual) toast = str(R.string.app_update_up_to_date)
                else -> availableUpdate = update
            }
        }
    }

    fun dismissUpdate() {
        availableUpdate = null
        updateError = null
    }

    fun installUpdate() {
        val update = availableUpdate ?: return
        if (updateDownloading) return
        updateDownloading = true
        updateProgress = 0f
        updateError = null
        viewModelScope.launch {
            val context = getApplication<Application>()
            val target = File(context.cacheDir, "updates/Emmaus-${update.version}.apk")
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    UpdateChecker.download(update, target) { fraction -> updateProgress = fraction }
                }
            }
            val file = result.getOrNull()
            if (file == null) {
                updateDownloading = false
                updateError = result.exceptionOrNull()?.message ?: str(R.string.app_update_download_failed)
                return@launch
            }
            val trusted = withContext(Dispatchers.IO) {
                UpdateInstaller.isTrustedUpdate(context, file)
            }
            updateDownloading = false
            if (!trusted) {
                file.delete()
                updateError = str(R.string.app_update_untrusted)
                return@launch
            }
            UpdateInstaller.install(context, file)
            availableUpdate = null
            updateProgress = 0f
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
            refreshMilestones()
            val imported = results.count { it.isSuccess }
            val failure = results.firstOrNull { it.isFailure }?.exceptionOrNull()
            toast = if (imported > 0) {
                qty(R.plurals.app_imported_packs, imported, imported)
            } else {
                str(R.string.app_import_failed, failure?.message ?: str(R.string.app_unknown_error))
            }
            if (bible.isInstalled(translationCode)) loadChapter(record = false)
        }
    }

    fun loadCatalog(force: Boolean = false) {
        if (catalogLoading) return
        if (catalog.isNotEmpty() && !force) return
        catalogLoading = true
        catalogError = null
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { PackCatalog.fetch() } }
            catalog = result.getOrDefault(emptyList())
            catalogError = result.exceptionOrNull()?.message
            catalogLoading = false
        }
    }

    fun downloadPack(pack: RemotePack) {
        synchronized(downloadLock) {
            if (downloadProgress.containsKey(pack.code)) return
            downloadProgress = downloadProgress + (pack.code to 0f)
        }
        viewModelScope.launch {
            val target = File(getApplication<Application>().cacheDir, "${pack.code}.db")
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    PackCatalog.download(pack, target) { fraction ->
                        synchronized(downloadLock) {
                            downloadProgress = downloadProgress + (pack.code to fraction)
                        }
                    }
                }
            }
            val downloaded = result.getOrNull()
            if (downloaded == null) {
                synchronized(downloadLock) { downloadProgress = downloadProgress - pack.code }
                toast = str(R.string.app_download_failed, result.exceptionOrNull()?.message ?: str(R.string.app_unknown_error))
                return@launch
            }
            val installed = withContext(Dispatchers.IO) {
                runCatching { bible.installPack(downloaded, pack.name, expectedCode = pack.code) }
            }
            downloaded.delete()
            synchronized(downloadLock) { downloadProgress = downloadProgress - pack.code }
            if (installed.isSuccess) {
                bible.reloadPacks()
                refreshPacks()
                refreshMilestones()
                toast = str(R.string.app_installed_pack, pack.code)
                if (pendingDefaultPack == pack.code) {
                    pendingDefaultPack = null
                    changeTranslation(pack.code)
                } else if (bible.isInstalled(translationCode)) loadChapter(record = false)
            } else {
                toast = str(R.string.app_could_not_install, pack.code, installed.exceptionOrNull()?.message ?: "")
            }
        }
    }

    /** Translation matching the device language, offered on first run. */
    fun suggestedTranslation(): com.btaylor.emmaus.data.Translation? =
        com.btaylor.emmaus.data.FirstRunLanguage.suggest(
            java.util.Locale.getDefault(), bible.translations
        )

    private var pendingDefaultPack: String? = null

    /**
     * User-action-only download of the suggested language pack; on success
     * it becomes the reading translation. Nothing downloads without a tap.
     */
    fun downloadSuggestedPack(code: String) {
        pendingDefaultPack = code
        val pack = catalog.firstOrNull { it.code == code }
        if (pack != null) {
            downloadPack(pack)
        } else {
            loadCatalog()
            viewModelScope.launch {
                // Wait briefly for the manifest, then start the download.
                repeat(50) {
                    val found = catalog.firstOrNull { it.code == code }
                    if (found != null) {
                        downloadPack(found)
                        return@launch
                    }
                    if (catalogError != null) return@launch
                    kotlinx.coroutines.delay(200)
                }
            }
        }
    }

    fun finishOnboarding() {
        user.setSetting("onboarded", true)
        onboarding = false
        screen = Screen.HOME
    }

    fun restartOnboarding() {
        user.setSetting("onboarded", false)
        onboarding = true
        settingsOpen = false
        sheetOpen = false
        bookPickerOpen = false
    }

    fun removePack(code: String) {
        bible.removePack(code)
        refreshPacks()
        toast = str(R.string.app_removed_pack, code)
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
        val requestedBook = bookId
        val requestedChapter = chapter
        val requestedTranslation = translationCode
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { bible.chapter(requestedTranslation, requestedBook, requestedChapter) }
            }
            if (requestedBook != bookId || requestedChapter != chapter || requestedTranslation != translationCode) {
                return@launch
            }
            chapterData = outcome.getOrNull()
            loading = false
            refreshParallel()
            refreshGlosses()
            if (chapterData == null) {
                error = outcome.exceptionOrNull()?.message ?: str(R.string.app_chapter_unavailable_named, activeTranslation.short)
            }
            user.setSetting("book", bookId)
            user.setSetting("chapter", chapter)
            user.setSetting("translation", translationCode)
            if (record) {
                user.recordRead(requestedBook, requestedChapter)
                user.recordTranslationUse(requestedTranslation)
            }
            val verse = selectedVerse
            if (sheetOpen && verse != null) loadStudy(verse)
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

    /**
     * Navigation token for reader scroll restore. Bumped on every explicit
     * navigation (open, next/previous, history, translation change) so the
     * reader restores exactly once per navigation — including same-chapter
     * verse jumps, where the loaded ChapterData compares equal and would
     * otherwise not retrigger a scroll.
     */
    var restoreSeq by mutableIntStateOf(0)
        private set

    /** Explicit verse target for the current navigation, if any. */
    private var restoreTargetVerse: Int? = null

    private fun beginNavigation(targetVerse: Int?) {
        restoreTargetVerse = targetVerse
        restoreSeq++
    }

    /**
     * Scroll position to restore for the current navigation, as a
     * (firstVisibleItemIndex, offset) pair for the reader's LazyColumn.
     * Every chapter remembers exactly where the reader left it; only an
     * explicit verse target for this navigation outranks the saved mark.
     * A lingering selectedVerse does not.
     */
    fun resumeScrollPosition(): Pair<Int, Int> {
        val data = chapterData ?: return 0 to 0
        val targetIndex = restoreTargetVerse?.let { verse ->
            data.verses.indexOfFirst { it.number == verse }.takeIf { it >= 0 }
        }
        return com.btaylor.emmaus.data.ReadingPosition.resolve(
            saved = user.readingPosition(data.book, data.chapter),
            targetVerseIndex = targetIndex,
            verseCount = data.verses.size
        )
    }

    /** Saves a scroll position for an explicit chapter (captured at emission time). */
    fun saveReadingPosition(book: Int, chapter: Int, index: Int, offset: Int) {
        user.setReadingPosition(book, chapter, index, offset)
    }

    fun open(book: Int, chapter: Int, verse: Int? = null) {
        beginNavigation(verse)
        overviewOpen = false
        bookId = book.coerceIn(1, 66)
        this.chapter = chapter.coerceAtLeast(1)
        selectedVerse = verse
        if (verse != null) user.setSetting("pos.${book.coerceIn(1, 66)}.${chapter.coerceAtLeast(1)}", verse)
        sheetOpen = false
        screen = Screen.READ
        passageHistory.push(PassageHistory.Entry(bookId, this.chapter, verse))
        syncPassageHistory()
        loadChapter(record = true)
    }

    /** Moves to the previous passage in the reader history. */
    fun goBackInHistory() {
        val entry = passageHistory.back() ?: return
        showHistoryEntry(entry)
    }

    /** Moves to the next passage in the reader history. */
    fun goForwardInHistory() {
        val entry = passageHistory.forward() ?: return
        showHistoryEntry(entry)
    }

    private fun showHistoryEntry(entry: PassageHistory.Entry) {
        overviewOpen = false
        bookId = entry.book
        chapter = entry.chapter
        selectedVerse = entry.verse
        if (entry.verse != null) user.setSetting("pos.${entry.book}.${entry.chapter}", entry.verse)
        sheetOpen = false
        screen = Screen.READ
        // A verse-specific stop reopens at that verse; a chapter stop returns
        // to the exact saved position in that chapter.
        beginNavigation(entry.verse)
        loadChapter(record = true)
        syncPassageHistory()
    }

    private fun syncPassageHistory() {
        canGoBackInHistory = passageHistory.canGoBack
        canGoForwardInHistory = passageHistory.canGoForward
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
    fun lastReadAt(book: Int, chapter: Int): java.time.LocalDate? = user.lastReadAt(book, chapter)
    fun catchUp(): List<com.btaylor.emmaus.data.CatchUp.Row> = user.catchUp(bible.books)
    fun chapterHasMarks(book: Int, chapter: Int): Boolean = user.chapterHasMarks(book, chapter)
    fun notesInBook(book: Int): List<BookNote> = user.notesInBook(book)

    /** The chapter on screen as the inputs shared by every handout format. */
    fun handoutInputs(): com.btaylor.emmaus.data.HandoutInputs? {
        val data = chapterData ?: return null
        val notes = user.noteKeys().mapNotNull { key ->
            val (book, chapter, verse) = user.parseKey(key) ?: return@mapNotNull null
            if (book == data.book && chapter == data.chapter) verse to user.note(book, chapter, verse).orEmpty() else null
        }.toMap()
        val translation = bible.translation(data.translation)
        return com.btaylor.emmaus.data.HandoutInputs(
            reference = "${bible.book(data.book)?.name ?: "Book ${data.book}"} ${data.chapter}",
            translationName = translation?.name ?: data.translation,
            credit = bible.credit(data.translation),
            verses = data.verses.map { it.number to it.text },
            notes = notes,
            exportedOn = LocalDate.now()
        )
    }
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
        val parsed = ReferenceParser.parse(reference, bible.books) ?: return false
        val r = ReferenceParser.validated(parsed) { book, chapter, verse ->
            bible.hasVerse(translationCode, book, chapter, verse)
        }
        open(r.book, r.chapter, r.verse)
        return true
    }

    fun nextChapter() {
        val book = activeBook ?: return
        if (chapter < book.chapters) {
            open(bookId, chapter + 1)
        } else if (bookId < 66) {
            open(bookId + 1, 1)
        }
    }

    fun previousChapter() {
        if (chapter > 1) {
            open(bookId, chapter - 1)
        } else if (bookId > 1) {
            val prev = bible.book(bookId - 1)
            open(bookId - 1, prev?.chapters ?: 1)
        }
    }

    /** Second translation shown beside the first. Blank means off. */
    var parallelCode by mutableStateOf(user.setting("parallel"))
        private set
    /** Verse number -> text of [parallelCode] for the chapter on screen. */
    var parallelVerses by mutableStateOf<Map<Int, String>>(emptyMap())
        private set

    fun setParallel(code: String) {
        parallelCode = code
        user.setSetting("parallel", code)
        refreshParallel()
    }

    private fun refreshParallel() {
        val code = parallelCode
        val book = bookId
        val ch = chapter
        val tr = bible.translation(code)
        if (code.isBlank() || code == translationCode || tr == null) {
            parallelVerses = emptyMap()
            return
        }
        viewModelScope.launch {
            val verses = withContext(Dispatchers.IO) {
                runCatching { bible.chapter(code, book, ch)?.verses?.associate { it.number to it.text } }
                    .getOrNull()
            }
            if (code == parallelCode && book == bookId && ch == chapter) {
                parallelVerses = verses ?: emptyMap()
            }
        }
    }

    fun changeTranslation(code: String) {
        if (bible.translation(code) == null) return
        translationCode = code
        selectedStrongs = null
        user.setSetting("translation", code)
        // Restore the chapter's exact saved position in the new translation;
        // a lingering verse selection must not yank the reader to verse-top.
        beginNavigation(null)
        loadChapter()
    }

    /** Clears the selected verse, so its tint and action bar go away. */
    fun clearSelection() {
        selectedVerse = null
    }

    /** Selects a verse and shows its actions. Tapping it again clears the selection. */
    fun pickVerse(verse: Int) {
        selectedVerse = if (selectedVerse == verse) null else verse
        selectedStrongs = null
    }

    /** A word lookup for translations without Strong's tags. */
    var wordTextQuery by mutableStateOf<String?>(null)
        private set
    var wordTextHits by mutableStateOf<List<SearchHit>>(emptyList())
        private set
    var wordTextDictionary by mutableStateOf<List<DictionaryEntry>>(emptyList())
        private set

    fun lookupWord(raw: String) {
        val cleaned = raw.trim { !it.isLetterOrDigit() }
        if (cleaned.isBlank()) return
        wordTextQuery = cleaned
        selectedWordSurface = cleaned
        selectedWordIds = emptyList()
        selectedWordMorph = emptyList()
        selectedStrongs = null
        sheetTab = SheetTab.WORD
        sheetOpen = true
        selectedVerse?.let { loadStudy(it) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { bible.search(cleaned, translationCode, limit = 40) to bible.dictionarySearch(cleaned, limit = 6) }
            }
            // Drop stale completions: a slower earlier lookup must not
            // overwrite the word the reader most recently chose.
            if (wordTextQuery != cleaned) return@launch
            result.getOrNull()?.let { (hits, dictionary) ->
                wordTextHits = hits
                wordTextDictionary = dictionary
            }
        }
    }

    /** Full text of a dictionary entry, shown when the inline preview is clipped. */
    var dictionaryDetail by mutableStateOf<DictionaryEntry?>(null)

    fun clearWordLookup() {
        wordTextQuery = null
        wordTextHits = emptyList()
        wordTextDictionary = emptyList()
        selectedWordSurface = null
        selectedWordIds = emptyList()
        selectedWordMorph = emptyList()
    }

    fun selectVerse(verse: Int) {
        clearWordLookup()
        selectedVerse = verse
        selectedStrongs = null
        loadStudy(verse)
        sheetTab = SheetTab.STUDY
        sheetOpen = true
    }

    /**
     * Deliberate word selection: the panel shows exactly the tapped run —
     * its surface text, its own morphology, and its Strong's entry. When a
     * token carries several IDs the Word tab offers each one; none is
     * silently dropped.
     */
    fun selectWord(verse: Int, run: com.btaylor.emmaus.data.WordRun) {
        clearWordLookup()
        selectedVerse = verse
        selectedWordSurface = run.text.trim { !it.isLetterOrDigit() }.ifBlank { run.text }
        selectedWordIds = run.strongs
        selectedWordMorph = run.morph
        selectedStrongs = run.strongs.firstOrNull()?.let { bible.strongs(it) }
        loadStudy(verse)
        sheetTab = SheetTab.WORD
        sheetOpen = true
        user.bumpEvent("wordStudy")
    }

    fun selectWord(verse: Int, strongsId: String) {
        selectWord(
            verse,
            com.btaylor.emmaus.data.WordRun(text = strongsId, strongs = listOf(strongsId))
        )
    }

    fun openStrongs(id: String) {
        // Keep the tapped surface/IDs when switching between a token's IDs;
        // otherwise clear any stale text lookup so it cannot leak in.
        if (id !in selectedWordIds) clearWordLookup()
        selectedStrongs = bible.strongs(id)
        sheetTab = SheetTab.WORD
        sheetOpen = true
        user.bumpEvent("wordStudy")
    }

    /**
     * Plain-English parsing for the selected Strong's word as it appears in the verse
     * on screen, using the interlinear morphology code. Null outside a verse.
     */
    fun selectedWordParsing(): String? {
        val entry = selectedStrongs ?: return null
        val verseNumber = selectedVerse ?: return null
        val target = bible.normalizeStrong(entry.id)

        // The tapped occurrence's own morphology outranks any other
        // occurrence of the same lemma in the verse.
        val morphIndex = selectedWordIds.indexOfFirst { bible.normalizeStrong(it) == target }
        val tappedCode = selectedWordMorph.getOrNull(morphIndex)
            ?: selectedWordMorph.firstOrNull()
        if (tappedCode != null) {
            return Morphology.describe(if (entry.isHebrew) "he" else "grc", tappedCode) { value ->
                bible.morphExpansion(value)
            }
        }

        val interlinearWord = interlinear.firstOrNull { candidate ->
            candidate.morph.isNotBlank() &&
                strongsIds(candidate.strongs).any { bible.normalizeStrong(it) == target }
        }
        if (interlinearWord != null) {
            return Morphology.describe(interlinearWord.lang, interlinearWord.morph) { code ->
                bible.morphExpansion(code)
            }
        }

        // Tagged translations also carry a morphology code next to each Strong's number.
        val token = chapterData?.verses?.firstOrNull { it.number == verseNumber }
            ?.tokens?.firstOrNull { candidate ->
                candidate.strongs.any { bible.normalizeStrong(it) == target }
            } ?: return null
        val index = token.strongs.indexOfFirst { bible.normalizeStrong(it) == target }
        val code = token.morph.getOrNull(index) ?: token.morph.firstOrNull() ?: return null
        return Morphology.describe(if (entry.isHebrew) "he" else "grc", code) { value ->
            bible.morphExpansion(value)
        }
    }

    private fun strongsIds(raw: String): List<String> =
        raw.split(' ', ',', '/', ';').map { it.trim() }.filter { it.isNotEmpty() }

    private fun loadStudy(verse: Int) {
        selectedVerse = verse
        val b = bookId
        val c = chapter
        val dataAtLaunch = chapterData
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val refs = bible.crossReferences(b, c, verse, 30)
                    val comm = bible.commentary(b, c, verse)
                    val inter = bible.interlinear(b, c, verse)
                    val v = dataAtLaunch?.verses?.firstOrNull { it.number == verse }
                    val ids = v?.tokens?.flatMap { it.strongs }?.distinct() ?: emptyList()
                    val words = ids.mapNotNull { bible.strongs(it) }
                    Quad(refs, comm, inter, words)
                }
            }.getOrElse {
                toast = str(R.string.app_study_notes_failed)
                return@launch
            }
            // Generation guard: a slower load for a previous verse must not
            // overwrite the study data of the verse now selected.
            if (b != bookId || c != chapter || verse != selectedVerse) return@launch
            crossRefs = result.refs
            commentary = result.commentary
            interlinear = result.interlinear
            studyWords = result.words
            if (commentary.isNotEmpty()) {
                val works = commentary.map { it.work }.distinct()
                if (selectedWork !in works) selectedWork = preferredWork(works)
            }
            // No first-word auto-select: a word is selected only when the
            // reader deliberately picks one.
        }
    }

    fun selectTab(tab: SheetTab) {
        sheetTab = tab
    }

    fun preferenceWork(work: String) {
        selectedWork = work
    }

    fun commentaryWorks(): List<String> = commentary.map { it.work }.distinct()

    fun commentaryForSelected(): List<CommentaryEntry> =
        commentary.filter { it.work == selectedWork }

    private fun preferredWork(works: List<String>): String {
        for (w in CommentaryCatalog.preferenceOrder()) {
            if (w in works) return w
        }
        return works.firstOrNull() ?: "tyndale"
    }

    // Trails

    /** The chain of passages followed out of the one being studied, newest last. */
    var trail by mutableStateOf<List<TrailLocation>>(user.activeThread?.stops ?: emptyList())
        private set

    fun addCurrentToTrail() {
        val verse = selectedVerse ?: return
        follow(bookId, chapter, verse)
    }

    fun follow(book: Int, chapter: Int, verse: Int?) {
        val location = TrailLocation(book, chapter, verse)
        val updated = Trail.add(trail, location)
        if (updated == trail) return
        trail = updated
        user.followLocation(location)
    }

    fun clearTrail() {
        trail = emptyList()
        user.clearActiveThread()
    }

    /** Leaves the current thread saved and starts ready for a new one. */
    fun newThread() {
        trail = emptyList()
        user.endActiveThread()
    }

    /** Opens a saved thread, making it the active one. */
    fun openThread(threadId: String) {
        user.activateThread(threadId)
        trail = user.activeThread?.stops ?: emptyList()
    }

    fun renameThread(threadId: String, title: String) {
        user.renameThread(threadId, title)
        if (user.activeThreadId == threadId) trail = user.activeThread?.stops ?: emptyList()
    }

    fun deleteThread(threadId: String) {
        user.deleteThread(threadId)
        trail = user.activeThread?.stops ?: emptyList()
    }

    fun followCurrentThreadFrom(book: Int, chapter: Int, verse: Int? = null) {
        openThreadIfNeeded()
        follow(book, chapter, verse)
    }

    private fun openThreadIfNeeded() {
        if (user.activeThread == null && trail.isNotEmpty()) {
            for (location in trail) user.followLocation(location)
        }
    }

    /** Appends the thread to this verse's note, so the path survives in a note. */
    fun saveTrailToNotes() {
        if (trail.isEmpty()) return
        val verse = selectedVerse ?: 1
        val existing = user.note(bookId, chapter, verse) ?: ""
        user.saveNote(
            bookId, chapter, verse,
            Trail.noteBody(existing, trail) { location ->
                refLabel(bible.book(location.book), location.chapter, location.verse ?: 1)
            }
        )
        toast = str(R.string.app_thread_saved_note)
    }

    // Guided paths

    fun togglePathStop(pathId: String, stop: Int) {
        user.togglePathStop(pathId, stop)
    }

    /** Opening a stop marks it done; the reader lands on the passage. */
    fun openPathStop(path: GuidedPath, stopIndex: Int) {
        val stop = path.stops.getOrNull(stopIndex) ?: return
        user.setPathStop(path.id, stopIndex, true)
        open(stop.book, stop.chapter, stop.verse)
    }

    // Search

    fun runSearch() {
        val q = searchQuery.trim()
        searchGeneration++
        searchError = null
        searchCorrectedQuery = null
        if (q.isEmpty()) {
            searchResults = emptyList()
            noteHits = emptyList()
            commentaryHits = emptyList()
            dictionaryHits = emptyList()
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
            // Typed book+verse: that verse first, study panel open on it.
            if (openReference(q)) {
                selectedVerse?.let { selectVerse(it) }
            }
            return
        }
        val translation = translationCode
        val scope = searchScope
        val generation = searchGeneration
        searching = true
        hasSearched = true
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val verses = bible.searchWithOutcome(q, translation, scope)
                    SearchBundle(
                        hits = verses.hits,
                        correctedQuery = verses.correctedQuery,
                        notes = user.notesMatching(q),
                        commentary = bible.searchCommentary(q),
                        dictionary = bible.dictionarySearch(q, limit = 8)
                    )
                }
            }
            if (generation != searchGeneration) return@launch
            val found = outcome.getOrNull()
            searchResults = found?.hits ?: emptyList()
            searchCorrectedQuery = found?.correctedQuery
            noteHits = found?.notes ?: emptyList()
            commentaryHits = found?.commentary ?: emptyList()
            dictionaryHits = found?.dictionary ?: emptyList()
            searchError = outcome.exceptionOrNull()?.let {
                it.message?.takeIf { m -> m.isNotBlank() } ?: str(R.string.app_search_failed)
            }
            searching = false
        }
    }

    private data class SearchBundle(
        val hits: List<SearchHit>,
        val correctedQuery: String?,
        val notes: List<BookNote>,
        val commentary: List<CommentaryEntry>,
        val dictionary: List<DictionaryEntry>
    )

    // Parsing search

    var morphOpen by mutableStateOf(false)
    var morphResults by mutableStateOf<List<Occurrence>>(emptyList())
        private set
    var morphSearched by mutableStateOf(false)
        private set
    var morphSearching by mutableStateOf(false)
        private set

    /** Opens the sheet and runs the unfiltered query the first time, like the Mac. */
    fun openMorphSearch() {
        morphOpen = true
        user.bumpEvent("parsingSearch")
        if (!morphSearched) runMorphSearch(Morphology.GreekFilter())
    }

    fun runMorphSearch(filter: Morphology.GreekFilter) {
        if (morphSearching) return
        morphSearching = true
        viewModelScope.launch {
            val results = withContext(Dispatchers.IO) {
                runCatching {
                    bible.morphologicalOccurrences(
                        filter.sqlPattern(),
                        filter.book,
                        Morphology.SEARCH_LIMIT
                    )
                }.getOrDefault(emptyList())
            }
            morphResults = results
            morphSearched = true
            morphSearching = false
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
                runCatching {
                    if (strongMatch) {
                        listOfNotNull(bible.strongs(q))
                    } else {
                        bible.searchStrongs(q)
                    }
                }
            }.getOrElse {
                toast = str(R.string.app_word_study_failed)
                return@launch
            }
            wordResults = result
            wordSelected = result.firstOrNull()
        }
    }

    // Notes & marks

    fun note(verse: Int): String = user.note(bookId, chapter, verse) ?: ""
    fun saveNote(verse: Int, text: String) = user.saveNote(bookId, chapter, verse, text)
    fun deleteNoteWithUndo(book: Int, chapter: Int, verse: Int) {
        val body = user.note(book, chapter, verse) ?: return
        val key = "$book-$chapter-$verse"
        noteUndo = NoteUndo(book, chapter, verse, body, user.noteTimes[key] ?: System.currentTimeMillis())
        user.saveNote(book, chapter, verse, "")
        toast = str(R.string.notebook_note_deleted)
    }
    fun undoNoteDeletion() {
        val deleted = noteUndo ?: return
        if (user.restoreNote(deleted.book, deleted.chapter, deleted.verse, deleted.body, deleted.updatedAt)) {
            noteUndo = null
            toast = null
        }
    }
    fun highlight(verse: Int): Int? = user.highlight(bookId, chapter, verse)
    fun setHighlight(verse: Int, color: Int?) {
        user.setHighlight(bookId, chapter, verse, color)
        toast = str(
            if (color != null) R.string.desktop_highlight_saved_feedback
            else R.string.desktop_highlight_removed_feedback
        )
    }
    fun setHighlightRange(first: Int, last: Int, color: Int?) {
        val end = chapterData?.verses?.lastOrNull()?.number ?: return
        if (first !in 1..end || last !in first..end) return
        user.setHighlightRange(bookId, chapter, first, last, color)
        toast = str(
            if (color != null) R.string.desktop_highlight_saved_feedback
            else R.string.desktop_highlight_removed_feedback
        )
    }
    fun isBookmarked(verse: Int): Boolean = user.isBookmarked(bookId, chapter, verse)
    fun toggleBookmark(verse: Int) {
        user.toggleBookmark(bookId, chapter, verse)
        toast = if (isBookmarked(verse)) str(R.string.app_bookmarked) else str(R.string.app_bookmark_removed)
    }

    // Dictionary and topics

    fun dictionarySources(): List<String> = bible.dictionarySources()

    fun dictionaryEntries(query: String, source: String?): List<DictionaryEntry> =
        bible.dictionarySearch(query, source, 200)

    fun topicSections(): List<String> = bible.topicSections()

    fun topics(section: String): List<TopicEntry> = bible.topics(section)

    fun searchTopics(query: String): List<TopicEntry> = bible.topicSearch(query)

    // Sermons

    fun saveSermon(sermon: Sermon): Sermon = user.saveSermon(sermon)

    fun deleteSermon(id: String) = user.deleteSermon(id)

    fun sermonMarkdown(sermon: Sermon): String =
        SermonBuilder.markdown(sermon, activeTranslation.short)

    // Sermon notes (during-service notes)

    fun saveSermonNote(note: SermonNote): SermonNote = user.saveSermonNote(note)

    fun deleteSermonNote(id: String) = user.deleteSermonNote(id)

    fun sermonNoteMarkdown(note: SermonNote): String = SermonNotes.markdown(note, bible.books)

    fun sermonNoteJson(note: SermonNote): String = SermonNotes.exportJson(note)

    private val sermonVerseCache = mutableMapOf<Triple<Int, Int, Int>, Boolean>()

    /** Whether a verse exists in the active translation, cached for chip validation. */
    fun sermonVerseExists(book: Int, chapter: Int, verse: Int): Boolean =
        sermonVerseCache.getOrPut(Triple(book, chapter, verse)) {
            bible.hasVerse(translationCode, book, chapter, verse)
        }

    data class SermonRange(val book: Int, val chapter: Int, val start: Int?, val end: Int?)

    data class SermonPassage(
        val verses: List<Pair<Int, String>>,
        val crossRefs: List<CrossRef>,
        val commentary: List<CommentaryEntry>
    )

    /** "John 15:1-11", "Psalm 23" or "1 Cor 13:4-7". */
    fun parseSermonRange(input: String): SermonRange? {
        val trimmed = input.trim()
        parseReference(trimmed)?.let { (book, chapter, verse) ->
            return SermonRange(book, chapter, verse, verse)
        }
        val m = Regex("""^(.+?)\s+(\d+)\s*:\s*(\d+)\s*[-–—]\s*(\d+)$""")
            .find(trimmed) ?: return null
        val book = parseReference("${m.groupValues[1]} ${m.groupValues[2]}")?.first ?: return null
        val chapter = m.groupValues[2].toIntOrNull() ?: return null
        val start = m.groupValues[3].toIntOrNull() ?: return null
        val end = m.groupValues[4].toIntOrNull() ?: return null
        return SermonRange(book, chapter, start, maxOf(start, end))
    }

    fun sermonPassage(reference: String): SermonPassage? {
        val range = parseSermonRange(reference) ?: return null
        val chapter = bible.chapter(translationCode, range.book, range.chapter) ?: return null
        val verses = chapter.verses
            .filter { verse ->
                val start = range.start ?: return@filter true
                val end = range.end ?: start
                verse.number in start..end
            }
            .map { it.number to it.text }
        val first = range.start ?: 1
        return SermonPassage(
            verses = verses,
            crossRefs = bible.crossReferences(range.book, range.chapter, first, 10),
            commentary = bible.commentary(range.book, range.chapter, first)
        )
    }

    fun sermonCrossRefNotes(refs: List<CrossRef>): String {
        val lines = refs.take(8).mapNotNull { ref ->
            val text = bible.verseText(
                translationCode, ref.toBook, ref.toChapter, ref.toVerseStart
            ).orEmpty()
            if (text.isBlank()) null
            else "• ${refLabel(bible.book(ref.toBook), ref.toChapter, ref.toVerseStart)} — $text"
        }
        if (lines.isEmpty()) return ""
        return "\n\nCross-references\n" + lines.joinToString("\n")
    }

    fun sermonCommentaryNote(entries: List<CommentaryEntry>): String {
        val entry = entries.firstOrNull() ?: return ""
        val body = entry.body.trim()
        val excerpt = if (body.length > 800) body.take(800).trimEnd() + "…" else body
        return "\n\n${entry.work}\n$excerpt"
    }

    // Tags and backlinks

    fun noteTags(verse: Int): List<String> = user.tags(bookId, chapter, verse)

    fun addNoteTag(verse: Int, tag: String): Boolean = user.addTag(bookId, chapter, verse, tag)

    fun removeNoteTag(verse: Int, tag: String) = user.removeTag(bookId, chapter, verse, tag)

    /** Other notes that cite this passage by reference. */
    fun notesMentioning(verse: Int): List<BookNote> =
        user.notesMentioning(refLabel(activeBook, chapter, verse), bookId, chapter, verse)

    // Appearance

    /** Reload settings/position after Nearby or file sync replaced personal data. */
    fun refreshFromUserAfterSync() {
        themeName = user.setting("theme", themeName)
        fontSize = user.intSetting("fontSize", fontSize)
        showStrongs = user.boolSetting("showStrongs", showStrongs)
        redLetter = user.boolSetting("redLetter", redLetter)
        translationCode = user.setting("translation", translationCode)
        bookId = user.intSetting("book", bookId)
        chapter = user.intSetting("chapter", chapter)
        loadChapter()
    }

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

    /** reading, study or teach. Studying and teaching start with word study marks on. */
    fun setRole(role: String) {
        user.setSetting("role", role)
        updateShowStrongs(role != "reading")
    }

    fun updateRedLetter(value: Boolean) {
        redLetter = value
        user.setSetting("redLetter", value)
    }

    fun updateSerif(value: Boolean) {
        serif = value
        user.setSetting("serif", value)
    }

    fun updateLineSpacing(value: Int) {
        lineSpacing = value.coerceIn(3, 16)
        user.setSetting("lineSpacing", lineSpacing)
    }

    fun updateVerseNumbers(value: Boolean) {
        verseNumbers = value
        user.setSetting("verseNumbers", value)
    }

    fun adjustPanelScale(delta: Float) {
        panelScale = (panelScale + delta).coerceIn(0.85f, 1.5f)
        user.setSetting("panelScale", panelScale.toString())
    }

    // Audio

    fun speakWord(text: String, lang: String, slow: Boolean = false) {
        tts.speakWord(text, lang, slow, voiceFor(lang))
    }

    /** The voice chosen for a language, or null for the engine's default. */
    fun voiceFor(lang: String): String? =
        user.setting("voice.${lang.take(2)}").takeIf { it.isNotBlank() }

    fun setVoice(lang: String, voiceId: String?) {
        val key = "voice.${lang.take(2)}"
        if (voiceId.isNullOrBlank()) user.removeSetting(key) else user.setSetting(key, voiceId)
    }

    fun updateReadingSpeed(multiplier: Float) {
        val next = ReadingSpeed.clamp(multiplier)
        if (next == readingSpeed) return
        readingSpeed = next
        tts.setReadingSpeed(readingSpeed)
        user.setSetting("readingSpeed", ReadingSpeed.storageValue(readingSpeed))
    }

    /** Offline voices for the language being read, as (id, label) pairs. */
    fun voiceChoices(lang: String): List<Pair<String, String>> =
        tts.voiceLabels(lang).map { (voice, label) -> voice.name to label }

    fun speakChapter() {
        val verses = chapterData?.verses ?: return
        if (verses.isEmpty()) return
        tts.speakChapter(verses.map { it.number to it.text }, activeTranslation.langCode, voiceFor(activeTranslation.langCode))
    }

    fun toggleSpeech() {
        if (tts.speaking) tts.stop() else speakChapter()
    }

    // Reference parser

    fun parseReference(input: String): Triple<Int, Int, Int?>? {
        val parsed = ReferenceParser.parse(input, bible.books) ?: return null
        return Triple(parsed.book, parsed.chapter, parsed.verse)
    }

    fun refLabel(verse: Int? = null): String = refLabel(activeBook, chapter, verse)

    fun openUrl(context: android.content.Context, url: String) {
        if (!com.btaylor.emmaus.data.UrlPolicy.isAllowed(url)) return
        try {
            context.startActivity(
                android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse(url.trim())
                )
            )
        } catch (_: Exception) {
        }
    }

    fun theologianUrl(name: String): String {
        val q = java.net.URLEncoder.encode(refLabel(selectedVerse), "UTF-8")
        val slug = activeBook?.name?.lowercase().orEmpty()
        val book = if (slug == "song of solomon") "songs" else slug.replace(" ", "_")
        val passage = selectedVerse?.let { "$chapter-$it" } ?: "$chapter"
        return when (name) {
            "Desiring God" -> "https://www.desiringgod.org/search/results?q=$q"
            "Ligonier" -> "https://search.ligonier.org/?query=$q"
            else -> "https://biblehub.com/$book/$passage.htm"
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
