package com.btaylor.emmaus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.R

/**
 * In-reader navigation: pick a book, then a chapter, without leaving the text.
 * The book overview is still one tap away from the chapter grid.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookPickerSheet(vm: AppViewModel) {
    val c = Emmaus.colors
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var testament by remember { mutableStateOf("OT") }
    var chosenBook by remember { mutableStateOf<Int?>(null) }

    ModalBottomSheet(
        onDismissRequest = { vm.bookPickerOpen = false },
        sheetState = sheet,
        containerColor = c.surface
    ) {
        val book = chosenBook?.let { vm.bible.book(it) }
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.86f)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (book != null) {
                        IconButton(onClick = { chosenBook = null }) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.book_picker_back_to_books),
                                tint = c.muted
                            )
                        }
                    }
                    Text(
                        book?.name ?: stringResource(R.string.book_picker_go_to),
                        color = c.ink,
                        fontFamily = ReadingFont,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (book != null) {
                        Text(
                            stringResource(R.string.book_picker_overview),
                            color = c.accent,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    vm.bookPickerOpen = false
                                    vm.showBookOverview(book.id)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
                Text(
                    if (book == null) stringResource(R.string.book_picker_prompt)
                    else stringResource(
                        R.string.book_picker_chapters_translation,
                        book.chapters,
                        vm.activeTranslation.short
                    ),
                    color = c.muted,
                    fontSize = 10.sp
                )
            }

            if (book == null) {
                TabRow(
                    selectedTabIndex = if (testament == "OT") 0 else 1,
                    containerColor = c.surface,
                    contentColor = c.accent
                ) {
                    Tab(selected = testament == "OT", onClick = { testament = "OT" }, text = { Text(stringResource(R.string.testament_old)) })
                    Tab(selected = testament == "NT", onClick = { testament = "NT" }, text = { Text(stringResource(R.string.testament_new)) })
                }
                LazyColumn(Modifier.fillMaxWidth()) {
                    items(vm.bible.books.filter { it.testament == testament }) { entry ->
                        val read = vm.readChapters(entry.id).size
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { chosenBook = entry.id }
                                .padding(horizontal = 22.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .width(38.dp)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(c.accent.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(entry.short, color = c.accent, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(entry.name, color = c.ink, fontSize = 14.sp, fontFamily = ReadingFont)
                                if (read > 0) {
                                    Text(
                                        stringResource(R.string.book_chapters_read, read, entry.chapters),
                                        color = c.muted,
                                        fontSize = 9.sp
                                    )
                                }
                            }
                            Text("${entry.chapters}", color = c.muted, fontSize = 10.sp)
                        }
                    }
                    item { Spacer(Modifier.height(40.dp)) }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items((1..book.chapters).toList()) { number ->
                        val current = book.id == vm.bookId && number == vm.chapter
                        Box(
                            Modifier
                                .aspectRatio(1.35f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (current) c.accent.copy(alpha = 0.14f) else c.background)
                                .border(
                                    1.dp,
                                    if (current) c.accent.copy(alpha = 0.55f) else c.muted.copy(alpha = 0.22f),
                                    RoundedCornerShape(9.dp)
                                )
                                .clickable {
                                    vm.bookPickerOpen = false
                                    vm.open(book.id, number)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "$number",
                                color = if (current) c.accent else c.ink,
                                fontSize = 13.sp,
                                fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
