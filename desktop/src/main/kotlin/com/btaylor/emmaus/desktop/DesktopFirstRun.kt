package com.btaylor.emmaus.desktop

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
            error = "${picked.path} is not a Bible library (bible.db). Choose an existing bible.db, or download one."
            return
        }
        error = null
        DesktopLibrary.saveChoice(target, picked)
        onLibraryReady(picked.path)
    }

    DesktopTheme {
        Box(
            Modifier.fillMaxSize().background(c.background).padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier
                    .width(600.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.surface)
                    .padding(horizontal = 30.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Emmaus", color = c.accent, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp)
                Text("Welcome to Emmaus", color = c.ink, fontFamily = ReadingFont, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Emmaus needs its Bible library to show Scripture. The library is one file, " +
                        "bible.db (about ${DesktopLibrary.APPROX_LABEL}), downloaded once and kept on this computer. " +
                        "Nothing is sent anywhere; the app reads the file offline.",
                    color = c.ink.copy(alpha = 0.9f), fontSize = 13.sp, lineHeight = 20.sp
                )
                explicitPath?.let { missing ->
                    Text(
                        "The library at $missing was not found, so Emmaus could not open it.",
                        color = c.red, fontSize = 12.sp
                    )
                }

                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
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
                                            ?: "Download failed (${failure.javaClass.simpleName})."
                                    }
                                )
                            }
                        },
                        enabled = !downloading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.accent,
                            contentColor = c.background
                        )
                    ) {
                        Text(
                            if (downloading) "Downloading…" else "Download library (${DesktopLibrary.APPROX_LABEL})",
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                        )
                    }
                    OutlinedButton(
                        onClick = { chooseExisting() },
                        enabled = !downloading,
                        border = BorderStroke(1.dp, c.border)
                    ) {
                        Text("Choose file…", color = c.ink, fontSize = 13.sp)
                    }
                }

                if (downloading) {
                    val fraction = progress.fraction
                    LinearProgressIndicator(
                        progress = { fraction ?: 0f },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                        color = c.accent,
                        trackColor = c.border.copy(alpha = 0.6f)
                    )
                    Text(
                        DesktopLibrary.progressLabel(progress.bytes, progress.total),
                        color = c.muted, fontSize = 11.sp
                    )
                }

                error?.let { message ->
                    Text(message, color = c.red, fontSize = 12.sp, lineHeight = 17.sp)
                    Text(
                        "If the download keeps failing, open this link in a browser, save the file as " +
                            "${target.path}, then restart Emmaus or use Choose file… to pick it:",
                        color = c.ink.copy(alpha = 0.9f), fontSize = 12.sp, lineHeight = 17.sp
                    )
                    Text(
                        DesktopLibrary.DOWNLOAD_URL,
                        color = c.accent, fontSize = 11.5.sp
                    )
                }

                Spacer(Modifier.height(2.dp))
                Text(
                    "Downloads are saved to ${target.path}. You can also launch Emmaus with --db=/path/to/bible.db " +
                        "or set EMMAUS_DB.",
                    color = c.muted, fontSize = 11.sp, lineHeight = 16.sp
                )
            }
        }
    }
}

private fun openLibraryDialog(startingDirectory: File): File? {
    val dialog = FileDialog(null as Frame?, "Choose bible.db", FileDialog.LOAD)
    if (startingDirectory.isDirectory) dialog.directory = startingDirectory.absolutePath
    dialog.isVisible = true
    val name = dialog.file ?: return null
    val directory = dialog.directory ?: return null
    return File(directory, name)
}
