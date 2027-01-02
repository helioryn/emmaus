package com.btaylor.emmaus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R
import com.btaylor.emmaus.Screen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun EmmausApp(vm: AppViewModel) {
    EmmausTheme(vm.themeName) {
        val c = Emmaus.colors
        if (!vm.prepared) {
            PreparingScreen(vm)
            return@EmmausTheme
        }
        if (vm.onboarding) {
            OnboardingScreen(vm)
            return@EmmausTheme
        }
        val listState = rememberLazyListState()
        // Tablets and foldables get the study panel docked beside the text.
        val wide = LocalConfiguration.current.screenWidthDp >= 840
        val paneOpen = wide && vm.screen == Screen.READ && !vm.overviewOpen &&
            vm.sheetOpen && vm.selectedVerse != null

        // Restore the exact reading position once per navigation, then keep it.
        // Keyed by the navigation token (not ChapterData equality) so
        // same-chapter verse jumps scroll too. Programmatic landings are
        // never saved back: only a position the user actually scrolled to
        // may overwrite a chapter's saved mark, so peeking at a verse or
        // landing at a restored mark cannot destroy it.
        var restoredSeq by remember { mutableStateOf(-1) }
        var userScrolled by remember { mutableStateOf(false) }
        LaunchedEffect(vm.restoreSeq, vm.chapterData) {
            val data = vm.chapterData
            if (data != null && data.book == vm.bookId && data.chapter == vm.chapter &&
                restoredSeq != vm.restoreSeq
            ) {
                val (index, offset) = vm.resumeScrollPosition()
                listState.scrollToItem(index, offset)
                userScrolled = false
                restoredSeq = vm.restoreSeq
            }
        }
        // Undelayed: the debounced saver below would swallow the
        // scroll-in-progress emissions and only see the final resting state.
        LaunchedEffect(listState) {
            snapshotFlow { listState.isScrollInProgress }
                .collect { if (it) userScrolled = true }
        }
        LaunchedEffect(listState) {
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .distinctUntilChanged()
                .debounce(500)
                .collect { (index, offset) ->
                    val data = vm.chapterData
                    if (userScrolled && restoredSeq == vm.restoreSeq && data != null &&
                        data.book == vm.bookId && data.chapter == vm.chapter
                    ) {
                        vm.saveReadingPosition(data.book, data.chapter, index, offset)
                    }
                }
        }
        // Keyed to screen/chapter so the pending position is flushed whenever the
        // reader is left or the chapter changes (not only on app teardown), which
        // closes the 500 ms debounce gap on quick navigation. Capture the chapter
        // and reading state at creation time so we save to the chapter that was
        // actually on screen (state has already advanced by dispose time).
        DisposableEffect(vm.screen, vm.chapterData) {
            val data = vm.chapterData
            val wasReading = vm.screen == Screen.READ
            onDispose {
                if (userScrolled && wasReading && data != null) {
                    vm.user.setReadingPosition(
                        data.book, data.chapter,
                        listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset
                    )
                }
            }
        }

        BackHandler(enabled = vm.settingsOpen) { vm.settingsOpen = false }
        BackHandler(enabled = vm.bookPickerOpen) { vm.bookPickerOpen = false }
        BackHandler(enabled = vm.morphOpen) { vm.morphOpen = false }
        BackHandler(enabled = vm.sheetOpen) { vm.sheetOpen = false }
        BackHandler(
            enabled = vm.overviewOpen && !vm.sheetOpen && !vm.bookPickerOpen && !vm.settingsOpen
        ) { vm.closeOverview() }
        BackHandler(enabled = vm.screen != Screen.HOME && !vm.sheetOpen && !vm.bookPickerOpen && !vm.settingsOpen) {
            // Study tools live under Library, so back returns there rather than Home.
            vm.screen = when (vm.screen) {
                Screen.WORD, Screen.PLANS, Screen.PACKS, Screen.SERMONS, Screen.SERMON_NOTES,
                Screen.DICTIONARY, Screen.TOPICS, Screen.MEMORY, Screen.STUDY, Screen.GUIDES ->
                    Screen.LIBRARY
                Screen.READING_LOG -> Screen.JOURNEY
                else -> Screen.HOME
            }
        }
        BackHandler(
            enabled = vm.screen == Screen.PLANS && vm.openPlanId != null &&
                !vm.sheetOpen && !vm.bookPickerOpen && !vm.settingsOpen
        ) { vm.openPlanId = null }

        Scaffold(
            containerColor = c.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                NavigationBar(containerColor = c.surfaceAlt, contentColor = c.ink) {
                    // Five is the practical limit. Plans, packs and word study live in Library.
                    val items = listOf(
                        Triple(Screen.HOME, stringResource(R.string.app_tab_home), Icons.Filled.Home),
                        Triple(Screen.READ, stringResource(R.string.app_tab_read), Icons.Filled.MenuBook),
                        Triple(Screen.SEARCH, stringResource(R.string.app_tab_search), Icons.Outlined.Search),
                        Triple(Screen.LIBRARY, stringResource(R.string.app_tab_library), Icons.Outlined.LibraryBooks),
                        Triple(Screen.NOTEBOOK, stringResource(R.string.app_tab_notes), Icons.Outlined.Create)
                    )
                    items.forEach { (screen, label, icon) ->
                        NavigationBarItem(
                            selected = vm.screen == screen,
                            onClick = {
                                if (screen == Screen.READ && vm.screen == Screen.READ) vm.closeOverview()
                                vm.screen = screen
                            },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, fontSize = 10.sp, fontWeight = FontWeight.Medium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = c.accent,
                                selectedTextColor = c.accent,
                                indicatorColor = c.accent.copy(alpha = 0.12f),
                                unselectedIconColor = c.muted,
                                unselectedTextColor = c.muted
                            )
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                if (paneOpen) {
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f)) { ReaderScreen(vm, listState) }
                        Surface(
                            Modifier.width(380.dp).fillMaxHeight(),
                            color = c.surface,
                            shadowElevation = 8.dp
                        ) {
                            StudySheetBody(vm)
                        }
                    }
                } else {
                    when (vm.screen) {
                        Screen.HOME -> HomeScreen(vm)
                        Screen.JOURNEY -> JourneyScreen(vm)
                        Screen.FOLLOW -> FollowScreen(vm)
                        Screen.READ -> if (vm.overviewOpen) BookOverviewScreen(vm) else ReaderScreen(vm, listState)
                        Screen.SEARCH -> SearchScreen(vm)
                        Screen.PLANS -> PlansScreen(vm)
                        Screen.PACKS -> PacksScreen(vm)
                        Screen.LIBRARY -> LibraryScreen(vm)
                        Screen.WORD -> WordStudyScreen(vm)
                        Screen.SERMONS -> SermonsScreen(vm)
                        Screen.SERMON_NOTES -> SermonNotesScreen(vm)
                        Screen.DICTIONARY -> DictionaryScreen(vm)
                        Screen.TOPICS -> TopicsScreen(vm)
                        Screen.NOTEBOOK -> NotebookScreen(vm)
                        Screen.MEMORY -> MemoryScreen(vm)
                        Screen.READING_LOG -> ReadingLogScreen(vm)
                        Screen.STUDY -> key(vm.studyRequest) { StudyDeskScreen(vm) }
                        Screen.GUIDES -> key(vm.guidesRequest) { ChapterGuidesScreen(vm) }
                        Screen.GUIDE -> GuideScreen(vm)
                    }
                }
            }
        }

        when {
            vm.settingsOpen -> SettingsSheet(vm)
            vm.bookPickerOpen -> BookPickerSheet(vm)
            vm.sheetOpen && !paneOpen -> StudySheet(vm)
        }

        vm.celebrationQueue.firstOrNull()?.let { milestone ->
            MilestoneCelebration(milestone) { vm.dismissCelebration() }
        }

        if (vm.morphOpen) {
            Surface(Modifier.fillMaxSize(), color = c.background) {
                MorphSearchScreen(vm)
            }
        }

        if (vm.syncOpen) {
            Surface(Modifier.fillMaxSize(), color = c.background) {
                SyncScreen(vm)
            }
        }

        if (vm.availableUpdate != null) UpdateDialog(vm)
        if (vm.dictionaryDetail != null) DictionaryDetailDialog(vm)

        val actionBarVisible = vm.screen == Screen.READ && !vm.overviewOpen && !vm.sheetOpen &&
            !paneOpen && !vm.bookPickerOpen && !vm.settingsOpen && vm.selectedVerse != null
        // Keep notices clear of the action bar, which sits in the same slot.
        val noticeLift = if (actionBarVisible) 154.dp else 92.dp

        if (actionBarVisible) {
            Box(
                Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 92.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                VerseActionBar(vm)
            }
        }

        StorageBanner(vm, bottomPadding = noticeLift)

        vm.toast?.let { message ->
            LaunchedEffect(message, vm.noteUndo) {
                delay(if (vm.noteUndo != null) 6000 else 2200)
                if (vm.toast == message) vm.toast = null
                vm.noteUndo = null
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(bottom = noticeLift),
                contentAlignment = Alignment.BottomCenter
            ) {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(c.ink.copy(alpha = 0.94f))
                        .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        message,
                        color = c.background,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(vertical = 5.dp)
                    )
                    if (vm.noteUndo != null) {
                        TextButton(onClick = { vm.undoNoteDeletion() }) {
                            Text(stringResource(R.string.common_action_undo), color = c.accent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageBanner(vm: AppViewModel, bottomPadding: Dp) {
    val c = Emmaus.colors
    val saveError = vm.user.saveError
    val readError = vm.user.readError
    if (saveError == null && readError == null) return
    Box(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = bottomPadding),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(c.background)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                saveError ?: readError.orEmpty(),
                color = c.red,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            if (saveError != null) {
                TextButton(onClick = { vm.user.retrySave() }) {
                    Text(stringResource(R.string.common_action_retry), color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                TextButton(onClick = { vm.user.dismissReadError() }) {
                    Text(stringResource(R.string.common_action_ok), color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PreparingScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    Box(
        Modifier.fillMaxSize().background(c.background),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.app_name), color = c.ink, fontFamily = ReadingFont, fontSize = 36.sp, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.app_tagline), color = c.muted, fontSize = 10.5.sp)
            Spacer(Modifier.height(30.dp))
            val problem = vm.error
            when {
                problem != null -> {
                    Text(
                        problem,
                        color = c.red,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 36.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(onClick = { vm.retryPrepare() }, shape = RoundedCornerShape(9.dp)) {
                        Text(stringResource(R.string.common_action_try_again), color = c.ink, fontSize = 12.sp)
                    }
                }
                else -> {
                    val progress by vm.prepareProgress.collectAsState()
                    if (progress > 0f) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.width(190.dp).height(3.dp),
                            color = c.accent,
                            trackColor = c.border
                        )
                    } else {
                        CircularProgressIndicator(color = c.accent)
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(
                        if (progress > 0f) stringResource(R.string.app_preparing_progress, (progress * 100).toInt())
                        else stringResource(R.string.app_preparing),
                        color = c.ink,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.app_preparing_detail),
                        color = c.muted,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 44.dp)
                    )
                }
            }
        }
    }
}
