package com.btaylor.emmaus.desktop

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import com.btaylor.emmaus.data.Book
import com.btaylor.emmaus.data.ChapterData
import com.btaylor.emmaus.data.CommentaryEntry
import com.btaylor.emmaus.data.CrossRef
import com.btaylor.emmaus.data.DictionaryEntry
import com.btaylor.emmaus.data.HandoutInputs
import com.btaylor.emmaus.data.InterlinearWord
import com.btaylor.emmaus.data.Morphology
import com.btaylor.emmaus.data.PassageHistory
import com.btaylor.emmaus.data.FirstRunLanguage
import com.btaylor.emmaus.data.StrongsEntry
import com.btaylor.emmaus.data.TopicEntry
import com.btaylor.emmaus.data.TrailLocation
import com.btaylor.emmaus.data.Verse
import com.btaylor.emmaus.data.refLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.Locale

internal enum class DesktopScreen(val titleKey: String, val inSidebar: Boolean = true) {
    HOME(DesktopStringKeys.app_tab_home),
    STUDY(DesktopStringKeys.desktop_nav_study), READ(DesktopStringKeys.app_tab_read),
    JOURNEY(DesktopStringKeys.library_journey_title),
    GUIDES(DesktopStringKeys.desktop_nav_chapter_guides), FOLLOW(DesktopStringKeys.library_follow_title),
    MEMORY(DesktopStringKeys.desktop_nav_memory), SERMONS(DesktopStringKeys.library_sermons_title),
    NOTES(DesktopStringKeys.notebook_title),
    DICTIONARY(DesktopStringKeys.dictionary_title), TOPICS(DesktopStringKeys.topics_title),
    PACKS(DesktopStringKeys.library_packs_title), PLANS(DesktopStringKeys.library_plans_title),
    SERMON_NOTES(DesktopStringKeys.sermon_notes_title), SYNC(DesktopStringKeys.desktop_nav_sync), SETTINGS(DesktopStringKeys.settings_title),
    GUIDE(DesktopStringKeys.guide_title, inSidebar = false),
    SEARCH(DesktopStringKeys.app_tab_search, inSidebar = false), ABOUT(DesktopStringKeys.desktop_screen_about, inSidebar = false);

    val title: String get() = DesktopStrings.text(titleKey)

    fun label(strings: DesktopStringsState = DesktopStrings.state): String = strings.text(titleKey)
}

@Composable
fun DesktopApp(
    dbPath: String? = null,
    window: FrameWindowScope? = null,
    shortcutHandler: DesktopKeyHandler? = null,
    onQuit: () -> Unit = {}
) {
    val resolution = remember(dbPath) { DesktopLibrary.resolve(dbPath, System.getenv("EMMAUS_DB")) }
    val store = remember { DesktopUserStore() }
    // Resolve the stored language before the first composition so the opening
    // window title and chrome use it immediately (no English first frame).
    remember(store) { DesktopStrings.applyStored(store) }
    var libraryPath by remember { mutableStateOf(resolution.existing?.path) }
    val activePath = libraryPath
    if (activePath == null) {
        SideEffect { window?.window?.title = DesktopWindowTitle.firstRun(AppVersion.VERSION) }
        val target = remember { DesktopLibrary.standardTarget(File(System.getProperty("user.home"))) }
        DesktopFirstRunScreen(
            explicitPath = resolution.explicit?.path,
            target = target,
            onLibraryReady = { libraryPath = it }
        )
    } else {
        DesktopMain(activePath, window, shortcutHandler, onQuit, store)
    }
}

@Composable
private fun DesktopMain(
    dbPath: String,
    window: FrameWindowScope?,
    shortcutHandler: DesktopKeyHandler?,
    onQuit: () -> Unit,
    store: DesktopUserStore
) {
    var bible by remember(dbPath) { mutableStateOf<DesktopBible?>(null) }
    var startupError by remember(dbPath) { mutableStateOf<String?>(null) }
    SideEffect {
        if (bible == null) {
            window?.window?.title = if (startupError != null) {
                DesktopWindowTitle.libraryError(AppVersion.VERSION)
            } else {
                DesktopWindowTitle.opening(AppVersion.VERSION)
            }
        }
    }

    LaunchedEffect(dbPath) {
        val result = withContext(Dispatchers.IO) {
            // Open the core library, validate installed packs and load the
            // cached lookups off the Compose UI thread.
            runCatching { DesktopBible(dbPath).also { it.prewarm() } }
        }
        result.onSuccess { opened ->
            if (isActive) {
                bible = opened
            } else {
                opened.close()
            }
        }.onFailure { error ->
            if (isActive) {
                startupError = error.message?.takeIf { it.isNotBlank() }
                    ?: error.javaClass.simpleName
            }
        }
    }
    DisposableEffect(bible) {
        val current = bible
        onDispose { current?.close() }
    }

    val opened = bible
    if (opened == null) {
        DesktopTheme {
            val c = Emmaus.colors
            Box(Modifier.fillMaxSize().background(c.background), contentAlignment = Alignment.Center) {
                Text(
                    startupError?.let {
                        DesktopStrings.text(DesktopStringKeys.desktop_reader_err_open_library, it)
                    } ?: DesktopStrings.text(DesktopStringKeys.desktop_reader_opening_library),
                    color = if (startupError != null) c.red else c.muted,
                    fontSize = 15.sp
                )
            }
        }
    } else {
        DesktopMainContent(opened, dbPath, window, shortcutHandler, onQuit, store)
    }
}

@Composable
private fun DesktopMainContent(
    bible: DesktopBible,
    dbPath: String,
    window: FrameWindowScope?,
    shortcutHandler: DesktopKeyHandler?,
    onQuit: () -> Unit,
    store: DesktopUserStore
) {
    // Read the active locale during composition so the window title and menu
    // bar recompose as soon as the language changes in Settings.
    val activeLocale = DesktopStrings.locale
    var showTour by remember { mutableStateOf(!DesktopOnboarding.isDone(store)) }
    val firstRunTranslation = remember(bible, store) {
        if (DesktopOnboarding.isDone(store)) null
        else FirstRunLanguage.suggest(Locale.getDefault(), bible.translations)
            ?.takeIf { !bible.isInstalled(it.code) }
    }
    var updateChecking by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateCheckResult?>(null) }
    val speech = remember { DesktopSpeechController() }
    DisposableEffect(speech) {
        onDispose { speech.shutdown() }
    }
    val books = remember { bible.books }
    val installedCodes = remember {
        bible.translations.map { it.code }.filter { bible.isInstalled(it) }
    }
    val initialPosition = remember {
        DesktopSettings.loadPosition(store, books, installedCodes)
    }

    var screen by remember { mutableStateOf(DesktopScreen.HOME) }
    var translationCode by remember { mutableStateOf(initialPosition.translationCode) }
    var bookId by remember { mutableStateOf(initialPosition.book) }
    var chapter by remember { mutableStateOf(initialPosition.chapter) }
    var data by remember { mutableStateOf<ChapterData?>(null) }
    var selectedVerse by remember { mutableStateOf<Int?>(initialPosition.verse) }
    var selectedWordStrongs by remember { mutableStateOf(emptyList<String>()) }
    var studyRequest by remember {
        mutableStateOf(StudyRequest(initialPosition.book, initialPosition.chapter, initialPosition.verse ?: 1, null))
    }
    var panelScale by remember { mutableStateOf(DesktopSettings.loadPanelScale(store)) }
    var packsVersion by remember { mutableStateOf(0) }
    var appearance by remember(store) { mutableStateOf(ReadingAppearance.load(store)) }
    var readingSpeed by remember(store) { mutableStateOf(DesktopSettings.loadReadingSpeed(store)) }
    val passageHistory = remember {
        PassageHistory().apply {
            start(PassageHistory.Entry(initialPosition.book, initialPosition.chapter, initialPosition.verse))
        }
    }
    var historyTick by remember { mutableStateOf(0) }
    var packPrompt by remember { mutableStateOf<PendingJump?>(null) }
    var showGoTo by remember { mutableStateOf(false) }
    var menuNotice by remember { mutableStateOf<String?>(null) }
    val navScope = rememberCoroutineScope()
    val navGeneration = remember { mutableStateOf(0) }

    fun checkForUpdates() {
        if (updateChecking) return
        updateChecking = true
        navScope.launch {
            val result = try {
                withContext(Dispatchers.IO) { DesktopUpdates.check(AppVersion.VERSION) }
            } finally {
                updateChecking = false
            }
            DesktopSettings.recordUpdateCheck(store, System.currentTimeMillis() / 1000)
            updateResult = result
        }
    }

    fun persistPosition() {
        DesktopSettings.savePosition(store, translationCode, bookId, chapter, selectedVerse)
    }

    fun applyReadingSpeed(multiplier: Float) {
        readingSpeed = DesktopSettings.saveReadingSpeed(store, multiplier)
    }

    fun selectTranslation(code: String) {
        if (translationCode == code) return
        translationCode = code
        persistPosition()
    }

    fun selectVerse(verse: Int?) {
        if (selectedVerse == verse) return
        selectedVerse = verse
        persistPosition()
    }

    LaunchedEffect(Unit) {
        // Only when the reader turned on the optional daily check. Off by default.
        if (DesktopSettings.shouldAutoCheckForUpdates(store, System.currentTimeMillis() / 1000)) {
            checkForUpdates()
        }
    }

    LaunchedEffect(packsVersion) {
        val loaded = withContext(Dispatchers.IO) {
            val allBooks = bible.books
            val installedPacks = bible.packs.installed().size
            allBooks to installedPacks
        }
        store.updateBooks(loaded.first)
        store.updateInstalledPacks(loaded.second)
        store.refreshMilestones(loaded.first)
    }

    LaunchedEffect(translationCode, bookId, chapter, packsVersion) {
        selectedWordStrongs = emptyList()
        val loaded = withContext(Dispatchers.IO) { bible.chapter(translationCode, bookId, chapter) }
        data = loaded
        // Keep a verse chosen by a reference jump or history step, but drop a
        // selection that does not exist in the chapter that just loaded.
        val chosen = selectedVerse
        if (chosen != null && loaded != null && loaded.verses.none { it.number == chosen }) {
            selectedVerse = null
            persistPosition()
        }
        if (loaded != null && loaded.verses.isNotEmpty()) {
            val loadedBooks = withContext(Dispatchers.IO) { bible.books }
            store.updateBooks(loadedBooks)
            store.recordTranslationUse(translationCode)
            store.recordRead(bookId, chapter)
        }
    }

    fun open(book: Int, ch: Int, verse: Int? = null) {
        navGeneration.value++
        bookId = book
        chapter = ch
        selectedVerse = verse
        screen = DesktopScreen.READ
        passageHistory.push(PassageHistory.Entry(book, ch, verse))
        historyTick++
        persistPosition()
    }

    /**
     * Opens a passage in [code]. A missing verse (for example "John 3:99")
     * is dropped before it reaches history or the reader selection.
     */
    fun openValidated(code: String, book: Int, ch: Int, verse: Int?) {
        if (!bible.isInstalled(code)) {
            packPrompt = PendingJump(code, book, ch, verse)
            return
        }
        val generation = navGeneration.value + 1
        navGeneration.value = generation
        if (verse == null) {
            translationCode = code
            open(book, ch, null)
            return
        }
        navScope.launch {
            val validated = withContext(Dispatchers.IO) {
                DesktopSearchEngine.validatedReference(
                    bible,
                    code,
                    SearchReference(book, ch, verse)
                )
            }
            if (generation != navGeneration.value) return@launch
            if (!bible.isInstalled(code)) {
                packPrompt = PendingJump(code, book, ch, verse)
                return@launch
            }
            translationCode = code
            open(validated.book, validated.chapter, validated.verse)
        }
    }

    fun openWithPackPrompt(book: Int, ch: Int, verse: Int? = null) {
        openValidated(translationCode, book, ch, verse)
    }

    fun applyHistoryEntry(entry: PassageHistory.Entry) {
        bookId = entry.book
        chapter = entry.chapter
        selectedVerse = entry.verse
        screen = DesktopScreen.READ
        historyTick++
        persistPosition()
    }

    val canGoBack = historyTick >= 0 && passageHistory.canGoBack
    val canGoForward = historyTick >= 0 && passageHistory.canGoForward
    val speaking = speech.state is DesktopSpeechState.Speaking

    fun closeTour() {
        if (showTour) {
            DesktopOnboarding.markDone(store)
            showTour = false
        }
    }

    fun toggleChapterSpeech() {
        if (speech.state is DesktopSpeechState.Speaking) {
            speech.stop()
            return
        }
        val chapterData = data ?: return
        val rawText = chapterData.verses.joinToString(" ") { it.text }
        if (rawText.isBlank()) return
        speech.speak(
            rawText,
            bible.translation(translationCode)?.langCode,
            readingSpeed,
            "${bible.book(bookId)?.name ?: DesktopStrings.text(DesktopStringKeys.desktop_notebook_book_fallback, bookId)} $chapter"
        )
    }

    fun openMenuUrl(url: String) {
        menuNotice = if (DesktopLinks.openUrl(url)) {
            null
        } else {
            DesktopStrings.text(DesktopStringKeys.desktop_menu_url_failed, url)
        }
    }

    val menuState = DesktopMenuState(
        libraryReady = true,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
        chapterLoaded = data != null,
        speaking = speaking,
        checkingUpdates = updateChecking
    )

    fun performMenuAction(action: DesktopMenuAction) {
        when (action) {
            DesktopMenuAction.NAV_HOME -> { closeTour(); screen = DesktopScreen.HOME }
            DesktopMenuAction.NAV_READ -> { closeTour(); screen = DesktopScreen.READ }
            DesktopMenuAction.NAV_STUDY -> {
                closeTour()
                studyRequest = StudyRequest(bookId, chapter, selectedVerse ?: 1, null)
                screen = DesktopScreen.STUDY
            }
            DesktopMenuAction.NAV_GUIDES -> { closeTour(); screen = DesktopScreen.GUIDES }
            DesktopMenuAction.NAV_SEARCH -> { closeTour(); screen = DesktopScreen.SEARCH }
            DesktopMenuAction.NAV_NOTES -> { closeTour(); screen = DesktopScreen.NOTES }
            DesktopMenuAction.NAV_DICTIONARY -> { closeTour(); screen = DesktopScreen.DICTIONARY }
            DesktopMenuAction.NAV_TOPICS -> { closeTour(); screen = DesktopScreen.TOPICS }
            DesktopMenuAction.NAV_PACKS -> { closeTour(); screen = DesktopScreen.PACKS }
            DesktopMenuAction.NAV_PLANS -> { closeTour(); screen = DesktopScreen.PLANS }
            DesktopMenuAction.NAV_SERMONS -> { closeTour(); screen = DesktopScreen.SERMONS }
            DesktopMenuAction.NAV_SERMON_NOTES -> { closeTour(); screen = DesktopScreen.SERMON_NOTES }
            DesktopMenuAction.NAV_MEMORY -> { closeTour(); screen = DesktopScreen.MEMORY }
            DesktopMenuAction.NAV_JOURNEY -> { closeTour(); screen = DesktopScreen.JOURNEY }
            DesktopMenuAction.NAV_FOLLOW -> { closeTour(); screen = DesktopScreen.FOLLOW }
            DesktopMenuAction.NAV_SETTINGS -> { closeTour(); screen = DesktopScreen.SETTINGS }
            DesktopMenuAction.NAV_ABOUT -> { closeTour(); screen = DesktopScreen.ABOUT }
            DesktopMenuAction.GO_TO_REFERENCE -> { closeTour(); showGoTo = true }
            DesktopMenuAction.HISTORY_BACK -> {
                closeTour()
                if (canGoBack) passageHistory.back()?.let { applyHistoryEntry(it) }
            }
            DesktopMenuAction.HISTORY_FORWARD -> {
                closeTour()
                if (canGoForward) passageHistory.forward()?.let { applyHistoryEntry(it) }
            }
            DesktopMenuAction.TOGGLE_READ_ALOUD -> { closeTour(); toggleChapterSpeech() }
            DesktopMenuAction.WELCOME_TOUR -> { showTour = true }
            DesktopMenuAction.CHECK_UPDATES -> {
                closeTour()
                if (screen != DesktopScreen.SETTINGS && screen != DesktopScreen.ABOUT) {
                    screen = DesktopScreen.SETTINGS
                }
                checkForUpdates()
            }
            DesktopMenuAction.OPEN_REPOSITORY -> openMenuUrl(DesktopAbout.REPOSITORY_URL)
            DesktopMenuAction.OPEN_LICENCE -> openMenuUrl(DesktopAbout.LICENSING_URL)
            DesktopMenuAction.QUIT -> onQuit()
        }
    }

    fun handleShortcut(event: KeyEvent): Boolean {
        val native = event.nativeKeyEvent
        if (native is java.awt.event.KeyEvent && native.isConsumed) return false
        val action = DesktopKeybindings.actionFor(event) ?: return false
        if (DesktopMenuModel.isEnabled(action, menuState)) {
            performMenuAction(action)
        }
        if (native is java.awt.event.KeyEvent) native.consume()
        return true
    }

    val windowTitle = if (showTour) {
        DesktopWindowTitle.welcomeTour(AppVersion.VERSION)
    } else {
        DesktopWindowTitle.title(screen.title, AppVersion.VERSION)
    }
    SideEffect {
        shortcutHandler?.handler = { event -> handleShortcut(event) }
        window?.window?.title = windowTitle
    }
    DisposableEffect(shortcutHandler) {
        onDispose { shortcutHandler?.handler = null }
    }

    if (window != null) {
        window.MenuBar {
            DesktopMenuModel.menus.forEach { menu ->
                Menu(menu.title, mnemonic = menu.mnemonic) {
                    menu.entries.forEach { entry ->
                        when (entry) {
                            DesktopMenuSeparator -> Separator()
                            is DesktopMenuItem -> {
                                val action = entry.action
                                Item(
                                    text = DesktopMenuModel.labelFor(action, speaking),
                                    enabled = DesktopMenuModel.isEnabled(action, menuState),
                                    shortcut = DesktopKeybindings.shortcutFor(action),
                                    onClick = { performMenuAction(action) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    DesktopTheme(DesktopThemes.parse(store.setting(DesktopThemes.KEY, DesktopThemes.DEFAULT))) {
        if (showTour) {
            DesktopOnboardingScreen(
                suggestedTranslation = firstRunTranslation,
                onOpenPacks = {
                    DesktopOnboarding.markDone(store)
                    showTour = false
                    screen = DesktopScreen.PACKS
                },
                onSkip = {
                    DesktopOnboarding.markDone(store)
                    showTour = false
                },
                onFinish = {
                    DesktopOnboarding.markDone(store)
                    showTour = false
                }
            )
        } else {
        val c = Emmaus.colors
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().background(c.background)) {
                menuNotice?.let { message ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(c.red.copy(alpha = 0.10f))
                            .padding(horizontal = 18.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            message,
                            color = c.red,
                            fontSize = DesktopType.label,
                            lineHeight = 20.sp,
                            modifier = Modifier
                                .weight(1f)
                                .semantics { contentDescription = message }
                        )
                        Spacer(Modifier.width(12.dp))
                        DesktopActionPill(DesktopStrings.text(DesktopStringKeys.common_action_ok)) { menuNotice = null }
                    }
                }
                DesktopStorageBanner(store)
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Sidebar(screen, store) { picked ->
                        if (picked == DesktopScreen.STUDY) {
                            studyRequest = StudyRequest(bookId, chapter, selectedVerse ?: 1, null)
                        }
                        screen = picked
                    }
                    Box(Modifier.width(1.dp).fillMaxHeight().background(c.border))
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        when (screen) {
                        DesktopScreen.HOME -> DesktopHomeScreen(
                            store = store,
                            bible = bible,
                            translationCode = translationCode,
                            onContinue = { b, ch -> openWithPackPrompt(b, ch, null) },
                            onOpenReference = { ref ->
                                openWithPackPrompt(ref.book, ref.chapter, ref.verse)
                            },
                            onOpenJourney = { screen = DesktopScreen.JOURNEY },
                            onOpenFollow = { screen = DesktopScreen.FOLLOW },
                            onOpenSearch = { screen = DesktopScreen.SEARCH },
                            onOpenNotes = { screen = DesktopScreen.NOTES },
                            onOpenPacks = { screen = DesktopScreen.PACKS },
                            onOpenSettings = { screen = DesktopScreen.SETTINGS },
                            onOpenPlans = { screen = DesktopScreen.PLANS },
                            onOpenSermons = { screen = DesktopScreen.SERMONS },
                            onOpenSermonNotes = { screen = DesktopScreen.SERMON_NOTES },
                            onOpenMemory = { screen = DesktopScreen.MEMORY }
                        )
                        DesktopScreen.NOTES -> DesktopNotebookScreen(
                            bible = bible,
                            store = store,
                            translationCode = translationCode,
                            onOpen = { b, ch, v -> openWithPackPrompt(b, ch, v) },
                            onOpenRead = { screen = DesktopScreen.READ }
                        )
                        DesktopScreen.JOURNEY -> DesktopJourneyScreen(
                            store = store,
                            bible = bible,
                            onOpen = { b, ch, v -> openWithPackPrompt(b, ch, v) }
                        ) {
                            screen = DesktopScreen.HOME
                        }
                        DesktopScreen.FOLLOW -> DesktopFollowScreen(
                            store = store,
                            bible = bible,
                            currentBook = bookId,
                            currentChapter = chapter,
                            onOpen = { b, ch, v -> openWithPackPrompt(b, ch, v) },
                            onBack = { screen = DesktopScreen.HOME }
                        )
                        DesktopScreen.READ -> Reader(
                            bible = bible,
                            store = store,
                            translationCode = translationCode,
                            onTranslation = { selectTranslation(it) },
                            bookId = bookId,
                            chapter = chapter,
                            data = data,
                            screen = screen,
                            selectedVerse = selectedVerse,
                            selectedWordStrongs = selectedWordStrongs,
                            appearance = appearance,
                            onAppearance = { next -> appearance = next; next.save(store) },
                            panelScale = panelScale,
                            onPanelScale = { delta ->
                                panelScale = DesktopSettings.adjustPanelScale(store, panelScale, delta)
                            },
                            speech = speech,
                            readingSpeed = readingSpeed,
                            onReadingSpeed = { applyReadingSpeed(it) },
                            onSelectVerse = { selectedWordStrongs = emptyList(); selectVerse(it) },
                            onSelectWord = { verse, ids ->
                                selectedVerse = verse
                                selectedWordStrongs = ids
                                persistPosition()
                            },
                            onOpen = { b, ch, v -> openWithPackPrompt(b, ch, v) },
                            onFollow = { b, ch, v ->
                                store.followLocation(TrailLocation(b, ch, v))
                                store.refreshMilestones(bible.books)
                            },
                            onOpenPacks = { screen = DesktopScreen.PACKS },
                            onOpenStudy = { b, ch, v, work ->
                                studyRequest = StudyRequest(b, ch, v, work)
                                screen = DesktopScreen.STUDY
                            },
                            onBook = { open(it, 1, null) },
                            onChapter = { open(bookId, it, null) },
                            canGoBack = canGoBack,
                            canGoForward = canGoForward,
                            onBack = { passageHistory.back()?.let { applyHistoryEntry(it) } },
                            onForward = { passageHistory.forward()?.let { applyHistoryEntry(it) } },
                            onToggleReadAloud = { toggleChapterSpeech() }
                        )
                        DesktopScreen.STUDY -> androidx.compose.runtime.key(studyRequest) {
                            DesktopStudyScreen(
                                bible = bible,
                                store = store,
                                translationCode = translationCode,
                                initial = studyRequest,
                                onOpenReader = { b, ch, v -> openWithPackPrompt(b, ch, v) }
                            )
                        }
                        DesktopScreen.GUIDES -> DesktopChapterGuidesScreen(
                            bible = bible,
                            translationCode = translationCode,
                            initialBook = bookId,
                            initialChapter = chapter,
                            onOpenReader = { b, ch, v -> openWithPackPrompt(b, ch, v) }
                        )
                        DesktopScreen.SEARCH -> DesktopSearchScreen(
                            bible = bible,
                            store = store,
                            currentBook = bible.book(bookId),
                            currentTranslation = translationCode,
                            packsVersion = packsVersion,
                            onOpenHit = { code, b, ch, v ->
                                openValidated(code, b, ch, v)
                            },
                            onOpenVerse = { b, ch, v -> openWithPackPrompt(b, ch, v) },
                            onOpenPacks = { screen = DesktopScreen.PACKS }
                        )
                        DesktopScreen.DICTIONARY -> DictionaryScreen(bible)
                        DesktopScreen.TOPICS -> TopicsScreen(bible)
                        DesktopScreen.PACKS -> DesktopPacksScreen(bible) { packsVersion++ }
                        DesktopScreen.SETTINGS -> DesktopSettingsScreen(
                            store = store,
                            bible = bible,
                            translationCode = translationCode,
                            onTranslation = { selectTranslation(it) },
                            appearance = appearance,
                            onAppearance = { next -> appearance = next; next.save(store) },
                            panelScale = panelScale,
                            onPanelScale = { delta ->
                                panelScale = DesktopSettings.adjustPanelScale(store, panelScale, delta)
                            },
                            speech = speech,
                            readingSpeed = readingSpeed,
                            onReadingSpeed = { applyReadingSpeed(it) },
                            libraryPath = dbPath,
                            onOpenPacks = { screen = DesktopScreen.PACKS },
                            onOpenAbout = { screen = DesktopScreen.ABOUT },
                            onOpenGuide = { screen = DesktopScreen.GUIDE },
                            updateChecking = updateChecking,
                            updateResult = updateResult,
                            onCheckForUpdates = { checkForUpdates() },
                            onShowTour = { showTour = true },
                            onImported = {
                                appearance = ReadingAppearance.load(store)
                                panelScale = DesktopSettings.loadPanelScale(store)
                                readingSpeed = DesktopSettings.loadReadingSpeed(store)
                                val restored = DesktopSettings.loadPosition(store, books, installedCodes)
                                translationCode = restored.translationCode
                                bookId = restored.book
                                chapter = restored.chapter
                                selectedVerse = restored.verse
                            }
                        )
                        DesktopScreen.SYNC -> DesktopSyncScreen(
                            store = store,
                            onOpenSettings = { screen = DesktopScreen.SETTINGS },
                            onImported = {
                                appearance = ReadingAppearance.load(store)
                                panelScale = DesktopSettings.loadPanelScale(store)
                                readingSpeed = DesktopSettings.loadReadingSpeed(store)
                                val restored = DesktopSettings.loadPosition(store, books, installedCodes)
                                translationCode = restored.translationCode
                                bookId = restored.book
                                chapter = restored.chapter
                                selectedVerse = restored.verse
                            }
                        )
                        DesktopScreen.GUIDE -> DesktopFeatureGuideScreen(onBack = { screen = DesktopScreen.SETTINGS })
                        DesktopScreen.ABOUT -> DesktopAboutScreen(
                            bible = bible,
                            translationCode = translationCode,
                            store = store,
                            updateChecking = updateChecking,
                            updateResult = updateResult,
                            onCheckForUpdates = { checkForUpdates() },
                            onShowTour = { showTour = true },
                            onBack = { screen = DesktopScreen.SETTINGS }
                        )
                        DesktopScreen.PLANS -> DesktopPlansScreen(
                            store = store,
                            bible = bible,
                            onOpen = { b, ch, v -> openWithPackPrompt(b, ch, v) }
                        )
                        DesktopScreen.SERMONS -> DesktopSermonsScreen(
                            store = store,
                            bible = bible,
                            translationCode = translationCode
                        )
                        DesktopScreen.SERMON_NOTES -> DesktopSermonNotesScreen(
                            store = store,
                            bible = bible,
                            translationCode = translationCode,
                            onOpenVerse = { b, ch, v -> openWithPackPrompt(b, ch, v) },
                            onOpenNotebook = { screen = DesktopScreen.NOTES }
                        )
                        DesktopScreen.MEMORY -> DesktopMemoryScreen(
                            store = store,
                            bible = bible,
                            translationCode = translationCode
                        )
                        }
                    }
                }
            }
            store.celebrationQueue.firstOrNull()?.let { milestone ->
                DesktopMilestoneCelebration(milestone) { store.dismissCelebration() }
            }
            packPrompt?.let { prompt ->
                val fallbackCode = DesktopSearchEngine.fallbackTranslation(bible)
                    ?.takeIf { it != prompt.translationCode }
                val translation = bible.translation(prompt.translationCode)
                PackPromptDialog(
                    translationCode = prompt.translationCode,
                    translationLabel = translation?.short ?: prompt.translationCode,
                    targetLabel = DesktopReferenceParser.label(
                        bible.book(prompt.book),
                        prompt.chapter,
                        prompt.verse
                    ),
                    fallbackCode = fallbackCode,
                    fallbackLabel = fallbackCode?.let { bible.translation(it)?.short ?: it },
                    onOpenPacks = {
                        packPrompt = null
                        screen = DesktopScreen.PACKS
                    },
                    onUseFallback = {
                        if (fallbackCode != null) {
                            packPrompt = null
                            openValidated(fallbackCode, prompt.book, prompt.chapter, prompt.verse)
                        }
                    },
                    onDismiss = { packPrompt = null }
                )
            }
            if (showGoTo) {
                ReferenceJumpDialog(
                    bible = bible,
                    subtitle = "${bible.book(bookId)?.name ?: ""} $chapter · ${bible.translation(translationCode)?.short ?: translationCode}",
                    onDismiss = { showGoTo = false },
                    onGo = { reference -> openWithPackPrompt(reference.book, reference.chapter, reference.verse) }
                )
            }
        }
        }
    }
}

@Composable
private fun Sidebar(current: DesktopScreen, store: DesktopUserStore, onPick: (DesktopScreen) -> Unit) {
    DesktopSidebarPane(
        current = current,
        notebookCount = store.notes.size + store.highlights.size + store.bookmarks.size,
        versionLine = "${AppVersion.VERSION} · ${DesktopAbout.PLATFORM_LINE}",
        onPick = onPick
    )
}

/**
 * The desktop sidebar: pinned brand header, scrollable navigation, and a pinned
 * footer holding the Settings gear row and version line. Rendered with the
 * shared Compose code on Linux and Windows.
 */
@Composable
internal fun DesktopSidebarPane(
    current: DesktopScreen,
    notebookCount: Int,
    versionLine: String,
    onPick: (DesktopScreen) -> Unit,
    navScroll: ScrollState = rememberScrollState()
) {
    val c = Emmaus.colors
    val density = LocalDensity.current
    val scrollable = DesktopSidebar.scrollableItems(DesktopScreen.entries)
    val pinned = DesktopSidebar.pinnedItems(DesktopScreen.entries)
    // When the window is too short to show every destination (small size or a
    // high display scale), the active destination is scrolled fully into view.
    val navViewport = navScroll.viewportSize
    LaunchedEffect(current, navViewport) {
        val index = scrollable.indexOf(current)
        if (index < 0) return@LaunchedEffect
        val rowPx = with(density) { DesktopSidebar.itemMinHeightDp.dp.roundToPx() }
        val spacingPx = with(density) { DesktopSidebar.itemSpacingDp.dp.roundToPx() }
        DesktopSidebar.scrollTarget(
            index = index,
            currentScroll = navScroll.value,
            viewport = navViewport,
            rowHeight = rowPx,
            spacing = spacingPx,
            maxScroll = navScroll.maxValue
        )?.let { target -> navScroll.scrollTo(target) }
    }
    Column(
        Modifier
            .width(DesktopMetrics.sidebarWidth)
            .fillMaxHeight()
            .background(c.surfaceAlt)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 12.dp, top = 20.dp, bottom = 12.dp)
        ) {
            Text(
                DesktopStrings.text(DesktopStringKeys.app_name),
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
            Text(
                DesktopStrings.text(DesktopStringKeys.app_tagline),
                color = c.muted,
                fontSize = DesktopType.caption,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
            )
        }
        // Navigation scrolls when the window is short (small size or high display
        // scale) so every destination, including the last one, stays reachable.
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(navScroll)
                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                scrollable.forEach { item ->
                    val active = DesktopSidebar.isSelected(item, current)
                    DesktopSidebarRow(
                        label = item.title,
                        selected = active,
                        notebookCount = if (item == DesktopScreen.NOTES) notebookCount else null,
                        contentDescription = DesktopSidebar.itemLabel(
                            item,
                            if (item == DesktopScreen.NOTES) notebookCount else null
                        ),
                        onClick = { onPick(item) }
                    )
                }
            }
            VerticalScrollbar(
                adapter = rememberScrollbarAdapter(navScroll),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(vertical = 2.dp)
                    .width(10.dp),
                style = ScrollbarStyle(
                    minimalHeight = 24.dp,
                    thickness = 6.dp,
                    shape = RoundedCornerShape(3.dp),
                    hoverDurationMillis = 300,
                    unhoverColor = c.ink.copy(alpha = 0.22f),
                    hoverColor = c.ink.copy(alpha = 0.45f)
                )
            )
        }
        // Pinned footer: Settings gear and the version line never scroll and never
        // draw past the bottom edge under the window frame.
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 16.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .height(1.dp)
                    .background(c.border.copy(alpha = 0.6f))
            )
            Spacer(Modifier.height(8.dp))
            pinned.forEach { item ->
                val active = DesktopSidebar.isSelected(item, current)
                DesktopSidebarRow(
                    label = item.title,
                    selected = active,
                    contentDescription = DesktopSidebar.itemLabel(item),
                    onClick = { onPick(item) },
                    leading = {
                        DesktopSettingsGear(
                            color = if (active) c.background else c.ink.copy(alpha = 0.88f)
                        )
                    }
                )
            }
            Text(
                versionLine,
                color = c.muted,
                fontSize = DesktopType.caption,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
    }
}

@OptIn(FlowPreview::class)
@Composable
private fun Reader(
    bible: DesktopBible,
    store: DesktopUserStore,
    translationCode: String,
    onTranslation: (String) -> Unit,
    bookId: Int,
    chapter: Int,
    data: ChapterData?,
    screen: DesktopScreen = DesktopScreen.READ,
    selectedVerse: Int?,
    selectedWordStrongs: List<String>,
    appearance: ReadingAppearance,
    onAppearance: (ReadingAppearance) -> Unit,
    panelScale: Float,
    onPanelScale: (Float) -> Unit,
    speech: DesktopSpeechController,
    readingSpeed: Float,
    onReadingSpeed: (Float) -> Unit,
    onSelectVerse: (Int?) -> Unit,
    onSelectWord: (Int, List<String>) -> Unit,
    onOpen: (Int, Int, Int?) -> Unit,
    onFollow: (Int, Int, Int?) -> Unit,
    onOpenStudy: (Int, Int, Int, String?) -> Unit,
    onOpenPacks: () -> Unit,
    onBook: (Int) -> Unit,
    onChapter: (Int) -> Unit,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onToggleReadAloud: () -> Unit
) {
    val c = Emmaus.colors
    var bookMenu by remember { mutableStateOf(false) }
    var chapterMenu by remember { mutableStateOf(false) }
    var translationMenu by remember { mutableStateOf(false) }
    var appearanceMenu by remember { mutableStateOf(false) }
    var showGoTo by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    var restored by remember { mutableStateOf(false) }

    LaunchedEffect(listState, bookId, chapter) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .debounce(500)
            .collect { (index, offset) ->
                if (restored) store.setReadingPosition(bookId, chapter, index, offset)
            }
    }
    // Keyed to screen/chapterData so the pending scroll position is flushed
    // whenever the reader is left or the chapter changes (not only on app
    // teardown), closing the 500 ms debounce gap on quick navigation. Capture
    // the book/chapter/data/restored state at creation time so we save to the
    // chapter that was actually on screen (state has already advanced by
    // dispose time).
    DisposableEffect(screen, data) {
        val savedBook = bookId
        val savedChapter = chapter
        val savedData = data
        val wasReading = screen == DesktopScreen.READ
        val savedRestored = restored
        onDispose {
            if (savedRestored && wasReading && savedData != null) {
                store.setReadingPosition(
                    savedBook, savedChapter,
                    listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset
                )
            }
        }
    }
    val book = bible.book(bookId)
    val translationShort = bible.translation(translationCode)?.short ?: translationCode
    val speaking = speech.state is DesktopSpeechState.Speaking
    val redLetter = DesktopSettings.loadRedLetter(store)

    DisposableEffect(speech) {
        onDispose { speech.stop() }
    }
    LaunchedEffect(bookId, chapter, translationCode) {
        speech.stop()
    }
    var exportMenu by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var exportFailed by remember { mutableStateOf(false) }
    var exportedFile by remember { mutableStateOf<File?>(null) }

    fun clearExportNotice() {
        exportMessage = null
        exportFailed = false
        exportedFile = null
    }

    fun exportHandout(extension: String) {
        val chapterData = data ?: return
        clearExportNotice()
        val reference = "${book?.name ?: DesktopStrings.text(DesktopStringKeys.desktop_notebook_book_fallback, bookId)} $chapter"
        val chapterNotes = linkedMapOf<Int, String>()
        for (key in store.notes.keys) {
            val (noteBook, noteChapter, noteVerse) = store.parseKey(key) ?: continue
            if (noteBook == bookId && noteChapter == chapter) {
                val body = store.note(noteBook, noteChapter, noteVerse).orEmpty()
                if (body.isNotBlank()) chapterNotes[noteVerse] = body
            }
        }
        val inputs = HandoutInputs(
            reference = reference,
            translationName = bible.translation(translationCode)?.name ?: translationCode,
            credit = bible.credit(translationCode),
            verses = chapterData.verses.map { it.number to it.text },
            notes = chapterNotes,
            exportedOn = java.time.LocalDate.now()
        )
        val dialog = FileDialog(
            null as Frame?,
            if (extension == "pdf") {
                DesktopStrings.text(DesktopStringKeys.desktop_reader_export_pdf_dialog)
            } else {
                DesktopStrings.text(DesktopStringKeys.desktop_reader_export_markdown_dialog)
            },
            FileDialog.SAVE
        )
        dialog.file = DesktopExports.handoutFileName(reference, extension)
        dialog.isVisible = true
        val chosenName = dialog.file ?: return
        val directory = dialog.directory
        val target = if (directory != null) File(directory, chosenName) else File(chosenName)
        val error = if (extension == "pdf") {
            DesktopExports.writeHandoutPdf(inputs, target)
        } else {
            DesktopExports.writeHandoutMarkdown(inputs, target)
        }
        if (error == null) {
            exportMessage = DesktopStrings.text(DesktopStringKeys.desktop_reader_exported_handout, target.absolutePath)
            exportedFile = target
            exportFailed = false
        } else {
            exportMessage = error
            exportedFile = null
            exportFailed = true
        }
    }

    LaunchedEffect(data, bookId, chapter) {
        clearExportNotice()
        if (data == null) {
            restored = false
            return@LaunchedEffect
        }
        if (selectedVerse != null) {
            restored = false
            return@LaunchedEffect
        }
        restored = false
        // Every chapter remembers exactly where the reader left it;
        // next/previous returns to that mark instead of the top.
        val pos = store.readingPosition(bookId, chapter)
        if (pos != null) {
            listState.scrollToItem(
                pos.first.coerceIn(0, data.verses.size + 1),
                pos.second.coerceAtLeast(0)
            )
        } else {
            listState.scrollToItem(0)
        }
        restored = true
    }
    LaunchedEffect(data, selectedVerse) {
        val target = selectedVerse ?: return@LaunchedEffect
        val verses = data?.verses ?: return@LaunchedEffect
        val index = verses.indexOfFirst { it.number == target }
        if (index >= 0) {
            val itemIndex = index + 1 // the chapter heading is item 0
            val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == itemIndex }
            if (!visible) listState.scrollToItem(itemIndex)
        }
        restored = true
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(c.surface).padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ChapterStepButton(
                glyph = "←",
                enabled = canGoBack,
                label = DesktopStrings.text(DesktopStringKeys.desktop_reader_back_history),
                onClick = onBack
            )
            ChapterStepButton(
                glyph = "→",
                enabled = canGoForward,
                label = DesktopStrings.text(DesktopStringKeys.desktop_reader_forward_history),
                onClick = onForward
            )
            Box {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .controlFocusRing(RoundedCornerShape(10.dp))
                        .semantics {
                            role = Role.Button
                            contentDescription = DesktopA11y.readerToolbarLabel(
                                DesktopStrings.text(DesktopStringKeys.home_book_fallback),
                                DesktopStrings.text(
                                    DesktopStringKeys.desktop_reader_change_book,
                                    book?.name ?: DesktopStrings.text(
                                        DesktopStringKeys.desktop_reader_select_book
                                    )
                                )
                            )
                        }
                        .clickable(role = Role.Button) { bookMenu = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        book?.name ?: DesktopStrings.text(DesktopStringKeys.home_book_fallback),
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("▾", color = c.muted, fontSize = 15.sp)
                }
                DropdownMenu(expanded = bookMenu, onDismissRequest = { bookMenu = false }, containerColor = c.surface) {
                    bible.books.forEach { b ->
                        DropdownMenuItem(
                            text = { Text(b.name, color = c.ink, fontSize = DesktopType.body) },
                            onClick = { bookMenu = false; onBook(b.id) },
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                        )
                    }
                }
            }
            Box {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceAlt)
                        .controlFocusRing(RoundedCornerShape(10.dp))
                        .semantics {
                            role = Role.Button
                            contentDescription = DesktopStrings.text(DesktopStringKeys.desktop_reader_change_chapter, chapter)
                        }
                        .clickable(role = Role.Button) { chapterMenu = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.desktop_reader_chapter, chapter),
                        color = c.ink.copy(alpha = 0.88f),
                        fontSize = DesktopType.label,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("▾", color = c.muted, fontSize = 13.sp)
                }
                DropdownMenu(expanded = chapterMenu, onDismissRequest = { chapterMenu = false }, containerColor = c.surface) {
                    (1..(book?.chapters ?: 1)).forEach { n ->
                        DropdownMenuItem(
                            text = {
                            Text(
                                DesktopStrings.text(DesktopStringKeys.desktop_reader_chapter, n),
                                color = c.ink,
                                fontSize = DesktopType.body
                            )
                        },
                            onClick = { chapterMenu = false; onChapter(n) },
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            DesktopActionPill(DesktopStrings.text(DesktopStringKeys.desktop_reader_go_to)) { showGoTo = true }
            Box {
                DesktopActionPill(
                    DesktopStrings.text(DesktopStringKeys.desktop_reader_export),
                    enabled = data != null
                ) { exportMenu = true }
                DropdownMenu(expanded = exportMenu, onDismissRequest = { exportMenu = false }, containerColor = c.surface) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                DesktopStrings.text(DesktopStringKeys.desktop_reader_handout_markdown_menu),
                                color = c.ink,
                                fontSize = DesktopType.body
                            )
                        },
                        onClick = {
                            exportMenu = false
                            exportHandout("md")
                        },
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                DesktopStrings.text(DesktopStringKeys.desktop_reader_handout_pdf_menu),
                                color = c.ink,
                                fontSize = DesktopType.body
                            )
                        },
                        onClick = {
                            exportMenu = false
                            exportHandout("pdf")
                        },
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                    )
                }
            }
            Box {
                Text(
                    "Aa",
                    color = c.ink.copy(alpha = 0.88f),
                    fontSize = DesktopType.body,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(c.surfaceAlt)
                        .controlFocusRing()
                        .semantics {
                            role = Role.Button
                            contentDescription = DesktopStrings.text(
                                DesktopStringKeys.desktop_reader_appearance_a11y,
                                appearance.fontSize,
                                appearance.lineSpacing,
                                DesktopStrings.text(
                                    if (appearance.serif) {
                                        DesktopStringKeys.desktop_reader_state_on
                                    } else {
                                        DesktopStringKeys.desktop_reader_state_off
                                    }
                                )
                            )
                        }
                        .clickable(role = Role.Button) { appearanceMenu = true }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                )
                DropdownMenu(expanded = appearanceMenu, onDismissRequest = { appearanceMenu = false }, containerColor = c.surface) {
                    AppearanceMenu(
                        appearance = appearance,
                        onAppearance = onAppearance,
                        redLetter = redLetter,
                        onRedLetter = { DesktopSettings.saveRedLetter(store, it) }
                    )
                }
            }
            Box {
                Text(
                    translationShort,
                    color = c.accent,
                    fontSize = DesktopType.label,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .background(c.accent.copy(alpha = 0.10f))
                        .controlFocusRing()
                        .semantics {
                            role = Role.Button
                            contentDescription = DesktopStrings.text(
                                DesktopStringKeys.desktop_reader_change_translation,
                                translationShort
                            )
                        }
                        .clickable(role = Role.Button) { translationMenu = true }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                )
                DropdownMenu(expanded = translationMenu, onDismissRequest = { translationMenu = false }, containerColor = c.surface) {
                    bible.translations.forEach { tr ->
                        val needsPack = bible.needsPack(tr.code)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (needsPack) {
                                        DesktopStrings.text(
                                            DesktopStringKeys.reader_translation_entry_not_installed,
                                            tr.short,
                                            tr.name
                                        )
                                    } else {
                                        DesktopStrings.text(
                                            DesktopStringKeys.reader_translation_entry,
                                            tr.short,
                                            tr.name
                                        )
                                    },
                                    color = c.ink,
                                    fontSize = DesktopType.body
                                )
                            },
                            onClick = {
                                translationMenu = false
                                if (needsPack) {
                                    // Choosing a translation that is not on disk
                                    // opens its installer instead of an empty
                                    // "not available" chapter.
                                    onTranslation(tr.code)
                                    onOpenPacks()
                                } else {
                                    onTranslation(tr.code)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                        )
                    }
                }
            }
            ReadingSpeedMenuPill(readingSpeed, onReadingSpeed)
            DesktopActionPill(
                label = if (speaking) {
                    DesktopStrings.text(DesktopStringKeys.desktop_menu_stop_reading)
                } else {
                    DesktopStrings.text(DesktopStringKeys.common_action_read_aloud)
                },
                primary = speaking,
                enabled = data != null || speaking
            ) { onToggleReadAloud() }
            ChapterStepButton(
                glyph = "‹",
                enabled = chapter > 1 || bookId > 1,
                label = DesktopStrings.text(DesktopStringKeys.desktop_reader_previous_chapter)
            ) {
                if (chapter > 1) onChapter(chapter - 1)
                else if (bookId > 1) onOpen(bookId - 1, bible.book(bookId - 1)?.chapters ?: 1, null)
            }
            ChapterStepButton(
                glyph = "›",
                enabled = chapter < (book?.chapters ?: 1) || bookId < 66,
                label = DesktopStrings.text(DesktopStringKeys.desktop_reader_next_chapter)
            ) {
                if (chapter < (book?.chapters ?: 1)) onChapter(chapter + 1)
                else if (bookId < 66) onOpen(bookId + 1, 1, null)
            }
        }
        SpeechStatusNotice(
            state = speech.state,
            readingSpeed = readingSpeed,
            onRetry = { speech.retry() },
            onStop = { speech.stop() }
        )
        exportMessage?.let { message ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(c.surface)
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    message,
                    color = if (exportFailed) c.red else c.accent,
                    fontSize = DesktopType.label,
                    lineHeight = 20.sp,
                    modifier = Modifier.weight(1f)
                )
                val target = exportedFile
                val folder = target?.absoluteFile?.parentFile
                if (!exportFailed && target != null && folder != null && folder.exists()) {
                    Text(
                        DesktopStrings.text(DesktopStringKeys.desktop_settings_open_folder_link),
                        color = c.accent,
                        fontSize = DesktopType.label,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .semantics {
                                role = Role.Button
                                contentDescription = DesktopStrings.text(
                                    DesktopStringKeys.desktop_notebook_open_folder_a11y
                                )
                            }
                            .clickable(role = Role.Button) {
                                if (!DesktopLinks.openFolder(folder)) {
                                    exportMessage = DesktopStrings.text(
                                        DesktopStringKeys.desktop_reader_open_folder_failed,
                                        folder.absolutePath,
                                        target.absolutePath
                                    )
                                    exportFailed = true
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = c.border.copy(alpha = 0.7f))
        Row(Modifier.fillMaxSize()) {
            if (data == null) {
                val notInstalled = bible.needsPack(translationCode)
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (notInstalled) {
                            Text(
                                DesktopStrings.text(
                                    DesktopStringKeys.reader_not_installed,
                                    bible.translation(translationCode)?.short ?: translationCode
                                ),
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                DesktopStrings.text(
                                    DesktopStringKeys.desktop_reader_not_installed_body
                                ),
                                color = c.muted,
                                fontSize = DesktopType.body,
                                lineHeight = 22.sp,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            Text(
                                DesktopStrings.text(DesktopStringKeys.desktop_reader_chapter_unavailable, translationShort),
                                color = c.muted,
                                fontSize = DesktopType.body,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (notInstalled) {
                                ReaderActionButton(
                                    DesktopStrings.text(DesktopStringKeys.library_packs_title),
                                    primary = true
                                ) { onOpenPacks() }
                            }
                            ReaderActionButton(
                                DesktopStrings.text(DesktopStringKeys.reader_open_kjv),
                                primary = !notInstalled
                            ) { onTranslation("KJV") }
                        }
                    }
                }
            } else {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .widthIn(max = DesktopMetrics.readingMaxWidth)
                            .fillMaxWidth()
                            .fillMaxHeight(),
                        contentPadding = PaddingValues(
                            horizontal = DesktopMetrics.readingColumnPadding,
                            vertical = 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        item {
                            ChapterHeading(book, chapter, translationShort)
                        }
                        items(data.verses, key = { it.number }) { verse ->
                            VerseBlock(
                                verse = verse,
                                selected = selectedVerse == verse.number,
                                appearance = appearance,
                                redLetter = redLetter,
                                highlightColor = DesktopHighlights.color(
                                    c.isDark,
                                    store.highlight(bookId, chapter, verse.number)
                                ),
                                onClick = { onSelectVerse(if (selectedVerse == verse.number) null else verse.number) },
                                onWordClick = { ids -> onSelectWord(verse.number, ids) }
                            )
                        }
                        item { Spacer(Modifier.height(28.dp)) }
                    }
                }
                if (selectedVerse != null) {
                    Box(Modifier.width(1.dp).fillMaxHeight().background(c.border))
                    StudyPanel(
                        bible = bible,
                        store = store,
                        translationCode = translationCode,
                        bookId = bookId,
                        chapter = chapter,
                        verse = selectedVerse,
                        selectedWordStrongs = selectedWordStrongs,
                        onSelectWord = { ids -> selectedVerse?.let { onSelectWord(it, ids) } },
                        panelScale = panelScale,
                        onPanelScale = onPanelScale,
                        speech = speech,
                        languageCode = bible.translation(translationCode)?.langCode ?: "en",
                        readingSpeed = readingSpeed,
                        onOpen = onOpen,
                        onFollow = onFollow,
                        onOpenStudy = onOpenStudy,
                        onClose = { onSelectVerse(null) }
                    )
                }
            }
        }
    }
    if (showGoTo) {
        ReferenceJumpDialog(
            bible = bible,
            subtitle = "${book?.name ?: ""} $chapter · $translationShort",
            onDismiss = { showGoTo = false },
            onGo = { reference -> onOpen(reference.book, reference.chapter, reference.verse) }
        )
    }
}

@Composable
private fun ReaderActionButton(label: String, primary: Boolean, onClick: () -> Unit) {
    val c = Emmaus.colors
    Text(
        label,
        color = if (primary) c.background else c.ink.copy(alpha = 0.9f),
        fontSize = DesktopType.label,
        fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (primary) c.accent else c.surfaceAlt)
            .controlFocusRing()
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp)
    )
}

@Composable
private fun ChapterStepButton(
    glyph: String,
    enabled: Boolean,
    label: String,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Box(
        Modifier
            .size(DesktopMetrics.chapterStepSize)
            .clip(RoundedCornerShape(10.dp))
            .controlFocusRing(RoundedCornerShape(10.dp))
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            glyph,
            color = if (enabled) c.muted else c.muted.copy(alpha = 0.35f),
            fontSize = 28.sp
        )
    }
}

@Composable
private fun AppearanceMenu(
    appearance: ReadingAppearance,
    onAppearance: (ReadingAppearance) -> Unit,
    redLetter: Boolean,
    onRedLetter: (Boolean) -> Unit
) {
    val c = Emmaus.colors
    Column(
        Modifier.width(290.dp).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            DesktopStrings.text(DesktopStringKeys.desktop_reader_reading_appearance),
            color = c.accent,
            fontSize = DesktopType.eyebrow,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp
        )
        AppearanceStepper(
            label = DesktopStrings.text(DesktopStringKeys.settings_reading_size),
            value = "${appearance.fontSize}",
            onMinus = { onAppearance(appearance.withFontSize(appearance.fontSize - 1)) },
            onPlus = { onAppearance(appearance.withFontSize(appearance.fontSize + 1)) },
            minusEnabled = appearance.fontSize > ReadingAppearance.MIN_FONT_SIZE,
            plusEnabled = appearance.fontSize < ReadingAppearance.MAX_FONT_SIZE
        )
        AppearanceStepper(
            label = DesktopStrings.text(DesktopStringKeys.settings_line_spacing),
            value = "${appearance.lineSpacing}",
            onMinus = { onAppearance(appearance.withLineSpacing(appearance.lineSpacing - 1)) },
            onPlus = { onAppearance(appearance.withLineSpacing(appearance.lineSpacing + 1)) },
            minusEnabled = appearance.lineSpacing > ReadingAppearance.MIN_LINE_SPACING,
            plusEnabled = appearance.lineSpacing < ReadingAppearance.MAX_LINE_SPACING
        )
        AppearanceToggle(DesktopStrings.text(DesktopStringKeys.settings_serif_type), appearance.serif) { onAppearance(appearance.withSerif(it)) }
        AppearanceToggle(DesktopStrings.text(DesktopStringKeys.settings_red_letters), redLetter, onRedLetter)
    }
}

@Composable
internal fun AppearanceToggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    val c = Emmaus.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.ink, fontSize = DesktopType.label, modifier = Modifier.weight(1f))
        Text(
            DesktopA11y.toggleState(value),
            color = if (value) c.background else c.muted,
            fontSize = DesktopType.label,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(99.dp))
                .background(if (value) c.accent else c.surfaceAlt)
                .controlFocusRing()
                .toggleable(
                    value = value,
                    role = Role.Switch,
                    onValueChange = onChange
                )
                .semantics {
                    role = Role.Switch
                    contentDescription = label
                }
                .padding(horizontal = 16.dp, vertical = 9.dp)
        )
    }
}

@Composable
internal fun AppearanceStepper(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusEnabled: Boolean,
    plusEnabled: Boolean
) {
    val c = Emmaus.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = c.ink, fontSize = DesktopType.label)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AppearanceStep(
                label = "−",
                description = DesktopStrings.text(DesktopStringKeys.desktop_reader_decrease, label),
                enabled = minusEnabled,
                onClick = onMinus
            )
            Text(
                value,
                color = c.ink,
                fontSize = DesktopType.bodyLarge,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription = DesktopStrings.text(
                            DesktopStringKeys.desktop_reader_stepper_value,
                            label,
                            value
                        )
                    }
            )
            AppearanceStep(
                label = "+",
                description = DesktopStrings.text(DesktopStringKeys.desktop_reader_increase, label),
                enabled = plusEnabled,
                onClick = onPlus
            )
        }
    }
}

@Composable
internal fun AppearanceStep(
    label: String,
    enabled: Boolean,
    description: String = label,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Box(
        Modifier
            .size(width = 48.dp, height = 38.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(c.surfaceAlt)
            .controlFocusRing(RoundedCornerShape(9.dp))
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (enabled) c.ink else c.muted.copy(alpha = 0.45f),
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun ChapterHeading(book: Book?, chapter: Int, translationShort: String) {
    val c = Emmaus.colors
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                listOfNotNull(
                    book?.genre?.takeIf { it.isNotBlank() }?.uppercase(),
                    if (book?.testament == "OT") {
                        DesktopStrings.text(DesktopStringKeys.testament_old).uppercase()
                    } else {
                        DesktopStrings.text(DesktopStringKeys.testament_new).uppercase()
                    }
                ).joinToString("  ·  "),
                color = c.accent,
                fontSize = DesktopType.eyebrow,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.4.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                translationShort,
                color = c.accent,
                fontSize = DesktopType.caption,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(c.accent.copy(alpha = 0.10f))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                book?.name ?: "",
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = DesktopType.readerBook,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(12.dp))
            Text(
                "$chapter",
                color = c.accent.copy(alpha = 0.85f),
                fontFamily = ReadingFont,
                fontSize = DesktopType.readerChapter,
                fontWeight = FontWeight.Light
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(c.accent.copy(alpha = 0.55f), c.accent.copy(alpha = 0.02f))
                    )
                )
        )
        Spacer(Modifier.height(8.dp))
        Text(
            DesktopStrings.text(DesktopStringKeys.desktop_reader_select_verse_hint),
            color = c.muted,
            fontSize = DesktopType.caption
        )
    }
}

@Composable
private fun VerseBlock(
    verse: Verse,
    selected: Boolean,
    appearance: ReadingAppearance,
    redLetter: Boolean,
    highlightColor: Color?,
    onClick: () -> Unit,
    onWordClick: (List<String>) -> Unit
) {
    val c = Emmaus.colors
    val family = if (appearance.serif) ReadingFont else UiFont
    val text = buildAnnotatedString {
        withStyle(
            SpanStyle(
                color = c.accent,
                fontFamily = UiFont,
                fontSize = appearance.verseNumberSize.sp,
                fontWeight = FontWeight.SemiBold,
                baselineShift = BaselineShift.Superscript
            )
        ) {
            append("${verse.number}")
        }
        append("  ")
        val verseStart = length
        append(verse.text)
        DesktopRedLetter.tokenSpans(verse.text, verse.tokens).forEach { span ->
            if (span.token.strongs.isNotEmpty()) {
                addStringAnnotation(
                    tag = "strongs",
                    annotation = span.token.strongs.joinToString(","),
                    start = verseStart + span.start,
                    end = verseStart + span.end
                )
            }
        }
        if (redLetter) {
            DesktopRedLetter.spans(verse.text, verse.tokens).forEach { span ->
                addStyle(SpanStyle(color = c.red), verseStart + span.start, verseStart + span.end)
            }
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    selected -> c.selection
                    highlightColor != null -> highlightColor
                    else -> Color.Transparent
                }
            )
            .semantics {
                role = Role.Button
                this.selected = selected
            }
            .clickable(role = Role.Button, onClick = onClick)
            .height(IntrinsicSize.Min)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp)) {
            ClickableText(
                text,
                style = TextStyle(
                    color = c.ink,
                    fontFamily = family,
                    fontSize = appearance.fontSize.sp,
                    lineHeight = appearance.lineHeight.sp
                ),
                modifier = Modifier.weight(1f),
                onClick = { offset ->
                    val ids = text.getStringAnnotations("strongs", offset, offset)
                        .firstOrNull()?.item?.split(',')?.filter(String::isNotBlank).orEmpty()
                    if (ids.isEmpty()) onClick() else onWordClick(ids)
                }
            )
        }
        if (selected) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 8.dp)
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(c.accent)
            )
        }
    }
}

private data class StudyData(
    val crossRefs: List<CrossRef> = emptyList(),
    val commentary: List<CommentaryEntry> = emptyList(),
    val interlinear: List<InterlinearWord> = emptyList(),
    val parsings: List<String?> = emptyList(),
    val verseText: String = ""
)

@Composable
private fun StudyPanel(
    bible: DesktopBible,
    store: DesktopUserStore,
    translationCode: String,
    bookId: Int,
    chapter: Int,
    verse: Int,
    selectedWordStrongs: List<String>,
    onSelectWord: (List<String>) -> Unit,
    panelScale: Float,
    onPanelScale: (Float) -> Unit,
    speech: DesktopSpeechController,
    languageCode: String,
    readingSpeed: Float,
    onOpen: (Int, Int, Int?) -> Unit,
    onFollow: (Int, Int, Int?) -> Unit,
    onOpenStudy: (Int, Int, Int, String?) -> Unit,
    onClose: () -> Unit
) {
    val c = Emmaus.colors
    val density = LocalDensity.current
    var crossRefs by remember(bookId, chapter, verse) { mutableStateOf(emptyList<CrossRef>()) }
    var commentary by remember(bookId, chapter, verse) { mutableStateOf(emptyList<CommentaryEntry>()) }
    var interlinear by remember(bookId, chapter, verse) { mutableStateOf(emptyList<InterlinearWord>()) }
    var parsings by remember(bookId, chapter, verse) { mutableStateOf(emptyList<String?>()) }
    var verseText by remember(bookId, chapter, verse, translationCode) { mutableStateOf("") }
    var selectedWordEntries by remember { mutableStateOf(emptyList<StrongsEntry>()) }
    LaunchedEffect(selectedWordStrongs) {
        selectedWordEntries = withContext(Dispatchers.IO) {
            selectedWordStrongs.mapNotNull { bible.strongs(it) }
        }
    }
    LaunchedEffect(bookId, chapter, verse, translationCode) {
        val loaded = withContext(Dispatchers.IO) {
            val words = bible.interlinear(bookId, chapter, verse)
            val described = words.map { word ->
                Morphology.describe(word.lang, word.morph) { code -> bible.morphExpansion(code) }
            }
            StudyData(
                crossRefs = bible.crossReferences(bookId, chapter, verse, 18),
                commentary = bible.commentary(bookId, chapter, verse),
                interlinear = words,
                parsings = described,
                verseText = bible.verseText(translationCode, bookId, chapter, verse) ?: ""
            )
        }
        crossRefs = loaded.crossRefs
        commentary = loaded.commentary
        interlinear = loaded.interlinear
        parsings = loaded.parsings
        verseText = loaded.verseText
    }
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale * panelScale)
    ) {
        Column(
            Modifier
                .width(DesktopMetrics.studyPanelWidth)
                .fillMaxHeight()
                .background(c.surface)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${bible.book(bookId)?.name ?: ""} $chapter:$verse",
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        verseText,
                        color = c.muted,
                        fontFamily = ReadingFont,
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp
                    )
                }
            }
            DesktopVerseActionBar(
                store = store,
                bible = bible,
                translationCode = translationCode,
                bookId = bookId,
                chapter = chapter,
                verse = verse,
                verseText = verseText,
                speech = speech,
                languageCode = languageCode,
                readingSpeed = readingSpeed,
                onOpen = onOpen
            )
            if (selectedWordStrongs.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceAlt.copy(alpha = 0.65f)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedWordEntries.isEmpty()) {
                        Text(selectedWordStrongs.joinToString(" · "), color = c.accent, fontWeight = FontWeight.SemiBold)
                    }
                    selectedWordEntries.forEach { entry ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                "${entry.lemma} · ${entry.id}",
                                color = c.accent,
                                fontFamily = ReadingFont,
                                fontSize = DesktopType.label,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (entry.translit.isNotBlank()) {
                                Text(entry.translit, color = c.muted, fontSize = DesktopType.caption)
                            }
                            Text(entry.definition, color = c.ink.copy(alpha = 0.92f), fontSize = DesktopType.body, lineHeight = 21.sp)
                        }
                    }
                }
            }
            val noteBody = store.note(bookId, chapter, verse)
            if (!noteBody.isNullOrBlank()) {
                SectionLabel(DesktopStrings.text(DesktopStringKeys.study_your_note))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceAlt.copy(alpha = 0.65f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        noteBody,
                        color = c.ink.copy(alpha = 0.92f),
                        fontFamily = ReadingFont,
                        fontSize = DesktopType.body,
                        lineHeight = 23.sp
                    )
                    val tags = store.tags(bookId, chapter, verse)
                    if (tags.isNotEmpty()) {
                        Text(
                            tags.joinToString("  ") { "#$it" },
                            color = c.accent,
                            fontSize = DesktopType.caption,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
            val reference = refLabel(bible.book(bookId), chapter, verse)
            val mentions = store.notesMentioning(reference, bookId, chapter, verse, limit = Int.MAX_VALUE)
            if (mentions.isNotEmpty()) {
                SectionLabel(DesktopStrings.text(DesktopStringKeys.study_mentioned_in_notes))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    mentions.forEach { note ->
                        val mentionRef = refLabel(bible.book(note.book), note.chapter, note.verse)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.surfaceAlt.copy(alpha = 0.55f))
                                .controlFocusRing(RoundedCornerShape(10.dp))
                                .semantics { role = Role.Button }
                                .clickable(
                                    onClickLabel = DesktopStrings.text(
                                        DesktopStringKeys.desktop_reader_open_note_a11y,
                                        mentionRef
                                    ),
                                    role = Role.Button
                                ) {
                                    onOpen(note.book, note.chapter, note.verse)
                                }
                                .padding(12.dp)
                        ) {
                            Text(
                                refLabel(bible.book(note.book), note.chapter, note.verse),
                                color = c.accent,
                                fontSize = DesktopType.label,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                note.body,
                                color = c.ink.copy(alpha = 0.9f),
                                fontFamily = ReadingFont,
                                fontSize = DesktopType.body,
                                lineHeight = 22.sp,
                                maxLines = 3
                            )
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PanelAction(
                    "A−",
                    accent = false,
                    description = DesktopStrings.text(DesktopStringKeys.desktop_settings_panel_decrease)
                ) { onPanelScale(-0.1f) }
                PanelAction(
                    "A+",
                    accent = true,
                    description = DesktopStrings.text(DesktopStringKeys.desktop_settings_panel_increase)
                ) { onPanelScale(0.1f) }
                Spacer(Modifier.weight(1f))
                PanelAction(
                    DesktopStrings.text(DesktopStringKeys.common_action_close),
                    accent = false,
                    description = DesktopStrings.text(DesktopStringKeys.desktop_reader_close_study_panel),
                    onClick = onClose
                )
            }
            if (crossRefs.isNotEmpty()) {
                SectionLabel(DesktopStrings.text(DesktopStringKeys.study_cross_references))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    crossRefs.forEach { ref ->
                        val refTitle = "${bible.book(ref.toBook)?.name ?: ""} ${ref.toChapter}:${ref.toVerseStart}"
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .background(c.surfaceAlt.copy(alpha = 0.55f))
                                .controlFocusRing(RoundedCornerShape(10.dp))
                                .semantics { role = Role.Button }
                                .clickable(
                                    onClickLabel = DesktopStrings.text(
                                        DesktopStringKeys.desktop_reader_open_reference_a11y,
                                        refTitle
                                    ),
                                    role = Role.Button
                                ) {
                                    onFollow(ref.toBook, ref.toChapter, ref.toVerseStart)
                                    onOpen(ref.toBook, ref.toChapter, ref.toVerseStart)
                                }
                                .padding(12.dp)
                        ) {
                            Text(
                                "${bible.book(ref.toBook)?.name ?: ""} ${ref.toChapter}:${ref.toVerseStart}",
                                color = c.accent,
                                fontSize = DesktopType.label,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (ref.preview.isNotBlank()) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    ref.preview,
                                    color = c.muted,
                                    fontFamily = ReadingFont,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SectionLabel(DesktopStrings.text(DesktopStringKeys.study_commentary))
                Spacer(Modifier.weight(1f))
                StudyDeskButton(
                    label = DesktopStrings.text(DesktopStringKeys.desktop_nav_study),
                    description = DesktopStrings.text(
                        DesktopStringKeys.desktop_reader_open_study_desk_a11y,
                        reference
                    ),
                    primary = false
                ) { onOpenStudy(bookId, chapter, verse, null) }
            }
            if (commentary.isEmpty()) {
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_reader_no_commentary),
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    lineHeight = 18.sp
                )
            } else {
                val entriesByWork = commentary.groupBy { it.work }
                val byWork = DesktopCommentary.sortWorks(entriesByWork.keys)
                    .map { work -> work to entriesByWork.getValue(work) }
                byWork.forEach { (work, entries) ->
                    val info = DesktopCommentary.work(work)
                    val ranges = entries.map { DesktopCommentary.rangeLabel(it) }.distinct().joinToString(", ")
                    val openLabel = DesktopStrings.text(
                        DesktopStringKeys.desktop_reader_open_commentary_a11y,
                        info.shortName,
                        reference
                    )
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = DesktopCommentary.MIN_TARGET_DP.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceAlt.copy(alpha = 0.55f))
                            .controlFocusRing(RoundedCornerShape(10.dp))
                            .semantics {
                                role = Role.Button
                                contentDescription = openLabel
                            }
                            .clickable(role = Role.Button) { onOpenStudy(bookId, chapter, verse, work) }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                info.shortName,
                                color = c.accent,
                                fontSize = DesktopType.caption,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                ranges,
                                color = c.muted,
                                fontSize = DesktopType.caption
                            )
                        }
                        Text(
                            DesktopCommentary.plainSnippet(entries.joinToString("\n\n") { it.body }, 260),
                            color = c.ink.copy(alpha = 0.9f),
                            fontFamily = ReadingFont,
                            fontSize = DesktopType.body,
                            lineHeight = 22.sp,
                            maxLines = 4,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (interlinear.isNotEmpty()) {
                SectionLabel(
                    DesktopStrings.text(
                        if (interlinear.first().isHebrew) {
                            DesktopStringKeys.settings_lang_hebrew
                        } else {
                            DesktopStringKeys.settings_lang_greek
                        }
                    )
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    interlinear.forEachIndexed { index, word ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = word.strongs.isNotBlank()) { onSelectWord(listOf(word.strongs)) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                word.text,
                                color = c.ink,
                                fontFamily = ReadingFont,
                                fontSize = if (word.isHebrew) 24.sp else 19.sp,
                                modifier = Modifier.width(96.dp)
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    word.translit,
                                    color = c.accent,
                                    fontFamily = ReadingFont,
                                    fontSize = DesktopType.label,
                                    fontStyle = FontStyle.Italic
                                )
                                Text(word.gloss, color = c.muted, fontSize = 14.sp, lineHeight = 20.sp)
                                parsings.getOrNull(index)?.takeIf { it.isNotBlank() }?.let { parsing ->
                                    Spacer(Modifier.height(2.dp))
                                    Text(parsing, color = c.muted, fontSize = DesktopType.caption, lineHeight = 18.sp)
                                }
                            }
                            Text(
                                word.strongs,
                                color = c.accent,
                                fontSize = DesktopType.caption,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun PanelAction(label: String, accent: Boolean, description: String = label, onClick: () -> Unit) {
    val c = Emmaus.colors
    Text(
        label,
        color = if (accent) c.background else c.ink.copy(alpha = 0.85f),
        fontSize = DesktopType.label,
        fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (accent) c.accent else c.surfaceAlt)
            .controlFocusRing()
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DictionaryScreen(bible: DesktopBible) {
    val c = Emmaus.colors
    var query by remember { mutableStateOf("") }
    var source by remember { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf<List<DictionaryEntry>>(emptyList()) }
    var selected by remember { mutableStateOf<DictionaryEntry?>(null) }
    var sources by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(Unit) {
        sources = withContext(Dispatchers.IO) { bible.dictionarySources() }
    }
    LaunchedEffect(query, source) {
        entries = withContext(Dispatchers.IO) { bible.dictionarySearch(query, source) }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp)) {
        Text(DesktopStrings.text(DesktopStringKeys.dictionary_title), color = c.ink, fontFamily = ReadingFont, fontSize = DesktopType.title, fontWeight = FontWeight.SemiBold)
        Text(DesktopStrings.text(DesktopStringKeys.desktop_dictionary_subtitle), color = c.muted, fontSize = 14.5.sp, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = DesktopStrings.text(DesktopStringKeys.desktop_dictionary_search_a11y)
            },
            placeholder = {
                Text(DesktopStrings.text(DesktopStringKeys.dictionary_placeholder), fontSize = 15.5.sp)
            }, singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = DesktopType.bodyLarge, color = c.ink),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
                focusedIndicatorColor = c.accent, unfocusedIndicatorColor = c.border
            )
        )
        FlowRow(
            Modifier.padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Chip(DesktopStrings.text(DesktopStringKeys.common_action_all), source == null) { source = null }
            sources.forEach { name -> Chip(name, source == name) { source = name } }
        }
        Text(
            DesktopStrings.plural(DesktopStringKeys.dictionary_entries_count, entries.size),
            color = c.muted,
            fontSize = DesktopType.caption
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.id }) { entry ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surface)
                        .controlFocusRing(RoundedCornerShape(12.dp))
                        .semantics { role = Role.Button }
                        .clickable(
                            onClickLabel = DesktopStrings.text(
                                DesktopStringKeys.desktop_dictionary_open_entry_a11y,
                                entry.headword
                            ),
                            role = Role.Button
                        ) { selected = entry }.padding(14.dp)
                ) {
                    Row {
                        Text(entry.headword, color = c.ink, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Text(entry.source, color = c.muted, fontSize = DesktopType.caption)
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(entry.body, color = c.muted, fontSize = 14.5.sp, lineHeight = 21.sp, maxLines = 2)
                }
            }
        }
    }
    selected?.let { entry ->
        Dialog(onDismissRequest = { selected = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .semantics {
                        paneTitle = DesktopA11y.dialogTitle(
                            DesktopStrings.text(
                                DesktopStringKeys.desktop_dictionary_dialog_title,
                                entry.headword
                            )
                        )
                    }
                    .background(c.surface)
                    .padding(24.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        entry.headword,
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).semantics { heading() }
                    )
                    Text(
                        DesktopStrings.text(DesktopStringKeys.common_action_close),
                        color = c.accent, fontSize = DesktopType.label, fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .controlFocusRing()
                            .semantics {
                                role = Role.Button
                                contentDescription = DesktopStrings.text(
                                    DesktopStringKeys.desktop_dictionary_close_entry_a11y
                                )
                            }
                            .clickable(role = Role.Button) { selected = null }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    entry.body,
                    color = c.ink.copy(alpha = 0.92f),
                    fontSize = DesktopType.bodyLarge,
                    lineHeight = 25.sp,
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopicsScreen(bible: DesktopBible) {
    val c = Emmaus.colors
    var query by remember { mutableStateOf("") }
    var sections by remember { mutableStateOf<List<String>>(emptyList()) }
    var section by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<TopicEntry>>(emptyList()) }
    var selected by remember { mutableStateOf<TopicEntry?>(null) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) { bible.topicSections() }
        sections = loaded
        if (section.isBlank()) section = loaded.firstOrNull() ?: ""
    }
    LaunchedEffect(query, section) {
        entries = withContext(Dispatchers.IO) {
            if (query.isBlank()) bible.topics(section) else bible.topicSearch(query)
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp)) {
        Text(DesktopStrings.text(DesktopStringKeys.topics_title), color = c.ink, fontFamily = ReadingFont, fontSize = DesktopType.title, fontWeight = FontWeight.SemiBold)
        Text(DesktopStrings.text(DesktopStringKeys.desktop_topics_subtitle), color = c.muted, fontSize = 14.5.sp, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = DesktopStrings.text(DesktopStringKeys.desktop_topics_search_a11y)
            },
            placeholder = {
                Text(DesktopStrings.text(DesktopStringKeys.topics_placeholder), fontSize = 15.5.sp)
            }, singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = DesktopType.bodyLarge, color = c.ink),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
                focusedIndicatorColor = c.accent, unfocusedIndicatorColor = c.border
            )
        )
        if (query.isBlank()) {
            FlowRow(
                Modifier.padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                sections.forEach { name -> Chip(name, section == name) { section = name } }
            }
        }
        Text(
            DesktopStrings.plural(DesktopStringKeys.topics_subjects_count, entries.size),
            color = c.muted,
            fontSize = DesktopType.caption
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.id }) { entry ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surface)
                        .controlFocusRing(RoundedCornerShape(12.dp))
                        .semantics { role = Role.Button }
                        .clickable(
                            onClickLabel = DesktopStrings.text(
                                DesktopStringKeys.desktop_topics_open_a11y,
                                entry.subject
                            ),
                            role = Role.Button
                        ) { selected = entry }.padding(14.dp)
                ) {
                    Text(entry.subject, color = c.ink, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text(entry.entry.replace("\n", " "), color = c.muted, fontSize = 14.5.sp, lineHeight = 21.sp, maxLines = 2)
                }
            }
        }
    }
    selected?.let { entry ->
        Dialog(onDismissRequest = { selected = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .semantics {
                        paneTitle = DesktopA11y.dialogTitle(
                            DesktopStrings.text(
                                DesktopStringKeys.desktop_topics_dialog_title,
                                entry.subject
                            )
                        )
                    }
                    .background(c.surface)
                    .padding(24.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        entry.subject,
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).semantics { heading() }
                    )
                    Text(
                        DesktopStrings.text(DesktopStringKeys.common_action_close),
                        color = c.accent, fontSize = DesktopType.label, fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .controlFocusRing()
                            .semantics {
                                role = Role.Button
                                contentDescription = DesktopStrings.text(
                                    DesktopStringKeys.desktop_topics_close_a11y
                                )
                            }
                            .clickable(role = Role.Button) { selected = null }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    entry.entry,
                    color = c.ink.copy(alpha = 0.92f),
                    fontSize = DesktopType.bodyLarge,
                    lineHeight = 25.sp,
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            }
        }
    }
}

@Composable
private fun Chip(label: String, active: Boolean, onClick: () -> Unit) {
    val c = Emmaus.colors
    Text(
        label,
        color = if (active) c.background else c.muted,
        fontSize = DesktopType.label,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (active) c.accent else c.surface)
            .controlFocusRing()
            .selectable(selected = active, role = Role.Tab, onClick = onClick)
            .semantics {
                role = Role.Tab
                this.selected = active
                contentDescription = DesktopStrings.text(DesktopStringKeys.desktop_filter_a11y, label)
            }
            .padding(horizontal = 16.dp, vertical = 9.dp)
    )
}
