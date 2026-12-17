package com.btaylor.emmaus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.Screen
import com.btaylor.emmaus.data.GuidedPath
import com.btaylor.emmaus.data.GuidedPaths
import com.btaylor.emmaus.data.SavedThread
import com.btaylor.emmaus.data.TrailLocation
import com.btaylor.emmaus.data.refLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FollowScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    var selectedPath by remember { mutableStateOf<GuidedPath?>(null) }
    var renaming by remember { mutableStateOf<SavedThread?>(null) }
    val user = vm.user

    Column(Modifier.fillMaxSize().background(c.background)) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp)
        ) {
            Text(
                "← Home",
                color = c.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { vm.screen = Screen.HOME }
                    .padding(vertical = 5.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text("Follow", color = c.ink, fontFamily = ReadingFont, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Follow a thread through Scripture, or walk a guided path.",
                color = c.muted,
                fontSize = 10.5.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
        val path = selectedPath
        if (path != null) {
            PathDetail(
                vm = vm,
                path = path,
                onBack = { selectedPath = null }
            )
        } else {
            LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, end = 18.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SectionLabel("Threads")
                            Spacer(Modifier.weight(1f))
                            if (user.activeThread != null) {
                                Text(
                                    "New thread",
                                    color = c.accent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { vm.newThread() }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                        val active = user.activeThread
                        if (active != null) {
                            ThreadCard(
                                vm = vm,
                                thread = active,
                                active = true,
                                onOpen = { vm.openThread(active.id) },
                                onRename = { renaming = active },
                                onDelete = { vm.deleteThread(active.id) }
                            )
                        } else {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.surface)
                                    .border(0.6.dp, c.border, RoundedCornerShape(12.dp))
                                    .padding(14.dp)
                            ) {
                                Text(
                                    "Open a verse, then tap a cross-reference or choose “Follow from this verse” in Study to begin a thread. Threads are saved as you go.",
                                    color = c.muted,
                                    fontSize = 10.5.sp,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                        val others = user.threads.filter { it.id != user.activeThreadId }
                        others.forEach { thread ->
                            ThreadCard(
                                vm = vm,
                                thread = thread,
                                active = false,
                                onOpen = { vm.openThread(thread.id) },
                                onRename = { renaming = thread },
                                onDelete = { vm.deleteThread(thread.id) }
                            )
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("Guided paths")
                        GuidedPaths.all.forEach { item ->
                            val done = user.completedPathStops(item)
                            val total = item.stops.size
                            val complete = user.isPathComplete(item)
                            PathRow(item, done, total, complete) { selectedPath = item }
                        }
                    }
                }
            }
        }
    }
    renaming?.let { thread ->
        var title by remember(thread.id) { mutableStateOf(thread.title) }
        Dialog(onDismissRequest = { renaming = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surface)
                    .padding(20.dp)
            ) {
                Text("Rename thread", color = c.ink, fontFamily = ReadingFont, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                TextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = c.surfaceAlt,
                        unfocusedContainerColor = c.surfaceAlt,
                        focusedTextColor = c.ink,
                        unfocusedTextColor = c.ink,
                        cursorColor = c.accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.weight(1f))
                    Text(
                        "Cancel",
                        color = c.muted,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { renaming = null }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                    Text(
                        "Save",
                        color = c.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                vm.renameThread(thread.id, title)
                                renaming = null
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThreadCard(
    vm: AppViewModel,
    thread: SavedThread,
    active: Boolean,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(if (active) c.accent.copy(alpha = 0.06f) else c.surface)
            .border(
                0.7.dp,
                if (active) c.accent.copy(alpha = 0.35f) else c.border,
                RoundedCornerShape(13.dp)
            )
            .clickable(onClick = onOpen)
            .padding(13.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                thread.title,
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (active) {
                Text("Following", color = c.accent, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                "Rename",
                color = c.muted,
                fontSize = 9.5.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .clickable(onClick = onRename)
                    .padding(horizontal = 4.dp, vertical = 3.dp)
            )
            Text(
                "Delete",
                color = c.muted,
                fontSize = 9.5.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .clickable(onClick = onDelete)
                    .padding(horizontal = 4.dp, vertical = 3.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        if (thread.stops.isEmpty()) {
            Text("No stops yet", color = c.muted, fontSize = 10.sp)
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                thread.stops.forEachIndexed { index, location ->
                    TrailChip(vm, index + 1, location) {
                        vm.open(location.book, location.chapter, location.verse)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrailChip(vm: AppViewModel, number: Int, location: TrailLocation, onClick: () -> Unit) {
    val c = Emmaus.colors
    Row(
        Modifier
            .clip(CircleShape)
            .background(c.surfaceAlt)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$number", color = c.accent, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(4.dp))
        Text(
            refLabel(vm.bible.book(location.book), location.chapter, location.verse ?: 1),
            color = c.ink.copy(alpha = 0.9f),
            fontSize = 10.sp
        )
    }
}

@Composable
private fun PathRow(item: GuidedPath, done: Int, total: Int, complete: Boolean, onClick: () -> Unit) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(c.surface)
            .border(
                0.6.dp,
                if (complete) c.accent.copy(alpha = 0.4f) else c.border,
                RoundedCornerShape(13.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.title,
                color = c.ink,
                fontFamily = ReadingFont,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (complete) {
                Text("✓", color = c.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            } else {
                Text("$done / $total", color = c.muted, fontSize = 9.5.sp)
            }
        }
        Text(item.subtitle, color = c.muted, fontSize = 9.5.sp, modifier = Modifier.padding(top = 3.dp))
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { if (total == 0) 0f else done.toFloat() / total },
            modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
            color = c.accent,
            trackColor = c.border.copy(alpha = 0.55f)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PathDetail(vm: AppViewModel, path: GuidedPath, onBack: () -> Unit) {
    val c = Emmaus.colors
    val user = vm.user
    val done = user.completedPathStops(path)
    val total = path.stops.size
    val complete = user.isPathComplete(path)
    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, end = 18.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                "← All paths",
                color = c.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onBack)
                    .padding(vertical = 5.dp)
            )
        }
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surface)
                    .border(0.7.dp, c.accent.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                    .padding(18.dp)
            ) {
                Text(path.title, color = c.ink, fontFamily = ReadingFont, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
                Text(path.subtitle, color = c.accent, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(10.dp))
                Text(path.intro, color = c.muted, fontSize = 12.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(14.dp))
                LinearProgressIndicator(
                    progress = { if (total == 0) 0f else done.toFloat() / total },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    color = c.accent,
                    trackColor = c.border.copy(alpha = 0.55f)
                )
                Spacer(Modifier.height(6.dp))
                Text("$done of $total stops", color = c.muted, fontSize = 10.sp)
                if (complete) {
                    Spacer(Modifier.height(12.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.accent.copy(alpha = 0.09f))
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(path.completionTitle, color = c.accent, fontFamily = ReadingFont, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(path.completionLine, color = c.muted, fontSize = 10.5.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }
        }
        items(path.stops.size) { index ->
            val stop = path.stops[index]
            val checked = user.isPathStopDone(path.id, index)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface)
                    .border(
                        0.6.dp,
                        if (checked) c.accent.copy(alpha = 0.3f) else c.border,
                        RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (checked) c.accent.copy(alpha = 0.16f) else c.surfaceAlt)
                        .border(1.dp, if (checked) c.accent.copy(alpha = 0.6f) else c.border, CircleShape)
                        .clickable { vm.togglePathStop(path.id, index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (checked) "✓" else "${index + 1}",
                        color = if (checked) c.accent else c.muted,
                        fontSize = if (checked) 11.sp else 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).clickable { vm.openPathStop(path, index) }) {
                    Text(
                        refLabel(vm.bible.book(stop.book), stop.chapter, stop.verse ?: 1),
                        color = c.accent,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (stop.prompt.isNotBlank()) {
                        Text(stop.prompt, color = c.ink, fontFamily = ReadingFont, fontSize = 13.sp)
                    }
                }
                Text(
                    "Open →",
                    color = c.accent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { vm.openPathStop(path, index) }
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                )
            }
        }
    }
}
