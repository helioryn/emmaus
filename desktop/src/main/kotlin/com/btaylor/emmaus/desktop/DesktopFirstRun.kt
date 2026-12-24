package com.btaylor.emmaus.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/**
 * First-run screen shown when no Bible library (`bible.db`) is installed:
 * explains what is needed, offers a Download from the official release and a
 * file picker for an existing library, and keeps honest manual instructions
 * when the download fails.
 */
@Composable
fun DesktopFirstRunScreen(
    explicitPath: String? = null,
    target: File,
    onLibraryReady: (String) -> Unit
) {
    val c = Emmaus.colors
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(DesktopLibrary.DownloadProgress(0L, -1L)) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun chooseExisting() {
        val starting = target.parentFile?.parentFile?.takeIf { it.isDirectory } ?: File(System.getProperty("user.home"))
        val picked = openLibraryDialog(starting) ?: return
        if (!DesktopLibrary.isSqliteDatabase(picked)) {
            error = DesktopStrings.text(DesktopStringKeys.desktop_first_run_not_sqlite, picked.path)
            return
        }
        error = null
        DesktopLibrary.saveChoice(target, picked)
        onLibraryReady(picked.path)
    }

    DesktopTheme {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(c.background)
                .padding(horizontal = 36.dp, vertical = 30.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier
                    .widthIn(max = 780.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.surface)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 48.dp, vertical = 44.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Text(
                    DesktopStrings.text(DesktopStringKeys.app_name),
                    color = c.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.8.sp
                )
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_first_run_welcome),
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 48.sp,
                    lineHeight = 56.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    DesktopStrings.text(
                        DesktopStringKeys.desktop_first_run_intro,
                        DesktopLibrary.APPROX_LABEL
                    ),
                    color = c.ink.copy(alpha = 0.9f),
                    fontSize = 17.5.sp,
                    lineHeight = 28.sp
                )
                explicitPath?.let { missing ->
                    Text(
                        DesktopStrings.text(DesktopStringKeys.desktop_first_run_missing, missing),
                        color = c.red,
                        fontSize = 15.sp,
                        lineHeight = 22.sp
                    )
                }

                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            downloading = true
                            error = null
                            progress = DesktopLibrary.DownloadProgress(0L, -1L)
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    DesktopLibrary.download(target) { next -> progress = next }
                                }
                                downloading = false
                                result.fold(
                                    onSuccess = { file -> onLibraryReady(file.path) },
                                    onFailure = { failure ->
                                        error = failure.message?.takeIf { it.isNotBlank() }
                                            ?: DesktopStrings.text(
                                                DesktopStringKeys.desktop_first_run_download_failed,
                                                failure.javaClass.simpleName
                                            )
                                    }
                                )
                            }
                        },
                        enabled = !downloading,
                        modifier = Modifier.heightIn(min = 50.dp),
                        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.accent,
                            contentColor = c.background
                        )
                    ) {
                        Text(
                            if (downloading) {
                                DesktopStrings.text(DesktopStringKeys.common_action_downloading)
                            } else {
                                DesktopStrings.text(
                                    DesktopStringKeys.desktop_first_run_download_library,
                                    DesktopLibrary.APPROX_LABEL
                                )
                            },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    OutlinedButton(
                        onClick = { chooseExisting() },
                        enabled = !downloading,
                        modifier = Modifier.heightIn(min = 50.dp),
                        contentPadding = PaddingValues(horizontal = 26.dp, vertical = 14.dp),
                        border = BorderStroke(1.dp, c.border)
                    ) {
                        Text(
                            DesktopStrings.text(DesktopStringKeys.desktop_first_run_choose_file),
                            color = c.ink,
                            fontSize = 16.sp
                        )
                    }
                }

                if (downloading) {
                    val fraction = progress.fraction
                    LinearProgressIndicator(
                        progress = { fraction ?: 0f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .semantics {
                                contentDescription = DesktopStrings.text(DesktopStringKeys.desktop_first_run_downloading_a11y)
                            },
                        color = c.accent,
                        trackColor = c.border.copy(alpha = 0.6f)
                    )
                    Text(
                        DesktopLibrary.progressLabel(progress.bytes, progress.total),
                        color = c.muted,
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp
                    )
                }

                error?.let { message ->
                    Text(message, color = c.red, fontSize = 15.sp, lineHeight = 22.sp)
                    Text(
                        DesktopStrings.text(DesktopStringKeys.desktop_first_run_download_help, target.path),
                        color = c.ink.copy(alpha = 0.9f),
                        fontSize = 14.5.sp,
                        lineHeight = 22.sp
                    )
                    Text(
                        DesktopLibrary.DOWNLOAD_URL,
                        color = c.accent,
                        fontSize = 14.5.sp,
                        lineHeight = 22.sp
                    )
                }

                Spacer(Modifier.height(2.dp))
                Text(
                    DesktopStrings.text(DesktopStringKeys.desktop_first_run_saved_note, target.path),
                    color = c.muted,
                    fontSize = 13.5.sp,
                    lineHeight = 21.sp
                )
            }
        }
    }
}

private fun openLibraryDialog(startingDirectory: File): File? {
    val dialog = FileDialog(
        null as Frame?,
        DesktopStrings.text(DesktopStringKeys.desktop_first_run_choose_dialog),
        FileDialog.LOAD
    )
    if (startingDirectory.isDirectory) dialog.directory = startingDirectory.absolutePath
    dialog.isVisible = true
    val name = dialog.file ?: return null
    val directory = dialog.directory ?: return null
    return File(directory, name)
}
