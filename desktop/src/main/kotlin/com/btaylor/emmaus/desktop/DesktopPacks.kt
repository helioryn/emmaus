package com.btaylor.emmaus.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.data.PackCatalog
import com.btaylor.emmaus.data.RemotePack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * "Translations & packs": the catalogue from `packs-v2` with sizes, Download
 * (progress, cancel, honest offline/error messages), import from a local file,
 * and the list of installed packs with Remove.
 *
 * Network and database work runs on [Dispatchers.IO]; the UI only handles
 * state and the file chooser.
 */
@Composable
fun DesktopPacksScreen(bible: DesktopBible, onPacksChanged: () -> Unit) {
    val c = Emmaus.colors
    val scope = rememberCoroutineScope()
    var catalog by remember { mutableStateOf<List<RemotePack>>(emptyList()) }
    var installed by remember { mutableStateOf<List<DesktopPackStore.Pack>>(emptyList()) }
    var bundledCodes by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loading by remember { mutableStateOf(true) }
    var catalogError by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf<Map<String, Float>>(emptyMap()) }
    var downloading by remember { mutableStateOf<Set<String>>(emptySet()) }
    var packErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var message by remember { mutableStateOf<String?>(null) }
    val cancelFlags = remember { ConcurrentHashMap<String, AtomicBoolean>() }

    suspend fun reloadInstalled() {
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                bible.reloadPacks()
                val packs = bible.packs.installed()
                val bundled = bible.translations.map { it.code }.filter { bible.isInstalled(it) }.toSet()
                packs to bundled
            }
        }.getOrNull()
        if (loaded != null) {
            installed = loaded.first
            bundledCodes = loaded.second
        }
    }

    fun refreshCatalog() {
        loading = true
        catalogError = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { PackCatalog.fetch() } }
            val packs = result.getOrNull()
            if (packs != null) {
                catalog = packs
            } else {
                catalogError = friendlyPackError(result.exceptionOrNull(), "Could not load the catalogue")
            }
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        reloadInstalled()
        refreshCatalog()
    }

    DisposableEffect(Unit) {
        onDispose {
            // Leaving this screen cancels in-flight downloads instead of
            // letting one finish after the UI that reports it has gone.
            cancelFlags.values.forEach { it.set(true) }
        }
    }

    fun startDownload(pack: RemotePack) {
        if (pack.code in downloading) return
        val cancel = AtomicBoolean(false)
        cancelFlags[pack.code] = cancel
        downloading = downloading + pack.code
        progress = progress + (pack.code to 0f)
        packErrors = packErrors - pack.code
        message = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    bible.packs.download(
                        pack,
                        onProgress = { fraction ->
                            scope.launch {
                                if (pack.code in downloading) {
                                    progress = progress + (pack.code to fraction)
                                }
                            }
                        },
                        isCancelled = { cancel.get() }
                    )
                }
            }
            downloading = downloading - pack.code
            progress = progress - pack.code
            cancelFlags.remove(pack.code)
            val code = result.getOrNull()
            if (code != null) {
                message = "Installed $code."
                reloadInstalled()
                onPacksChanged()
            } else {
                val error = result.exceptionOrNull()
                if (error is DesktopPackStore.DownloadCancelled) {
                    message = "Download cancelled."
                } else {
                    packErrors = packErrors + (pack.code to friendlyPackError(error, "Download failed"))
                }
            }
        }
    }

    fun removePack(code: String) {
        message = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { bible.packs.remove(code) } }
            val removed = result.getOrNull()
            val error = result.exceptionOrNull()
            if (removed == true) {
                message = "Removed the $code pack."
                packErrors = packErrors - code
                reloadInstalled()
                onPacksChanged()
            } else if (error != null) {
                message = "Could not remove $code: ${error.message ?: error.javaClass.simpleName}"
            } else {
                message = "Could not remove $code: the pack file could not be deleted."
            }
        }
    }

    fun importPack() {
        val picked = choosePackFile() ?: return
        message = "Importing ${picked.name}…"
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { bible.packs.install(picked, picked.name) }
            }
            val code = result.getOrNull()
            if (code != null) {
                message = "Imported $code."
                packErrors = packErrors - code
                reloadInstalled()
                onPacksChanged()
            } else {
                val error = result.exceptionOrNull()
                message = "Could not import: ${error?.message ?: "unknown error"}"
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Translations & packs",
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = DesktopType.title,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "42 offline Bibles. The core is built in; add the rest as packs.",
                    color = c.muted,
                    fontSize = 14.5.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Spacer(Modifier.width(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PackPill(
                    "Import file…",
                    description = "Import a translation pack file"
                ) { importPack() }
                PackPill(if (loading) "Refreshing…" else "Refresh catalog", enabled = !loading) { refreshCatalog() }
            }
        }
        message?.let { text ->
            Spacer(Modifier.height(10.dp))
            Text(
                text,
                color = c.ink.copy(alpha = 0.9f),
                fontSize = DesktopType.body,
                lineHeight = 21.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.accent.copy(alpha = 0.09f))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        LazyColumn(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            item { SectionLabel("Installed") }
            if (installed.isEmpty()) {
                item {
                    Text(
                        "No extra packs installed yet. Download one below, or import a pack file you already have.",
                        color = c.muted,
                        fontSize = DesktopType.body,
                        lineHeight = 21.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.surface)
                            .padding(16.dp)
                    )
                }
            } else {
                items(installed, key = { "installed-${it.code}" }) { pack ->
                    InstalledPackRow(
                        pack = pack,
                        name = bible.translation(pack.code)?.name ?: pack.name,
                        onRemove = { removePack(pack.code) }
                    )
                }
            }
            item {
                Text(
                    "Bundled with this build: KJV, BSB, Hebrew (WLC), Greek NT and the reference library.",
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp)
                )
            }
            item {
                Spacer(Modifier.height(8.dp))
                SectionLabel("Available packs")
            }
            if (loading && catalog.isEmpty() && catalogError == null) {
                item {
                    Row(
                        Modifier.padding(vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = c.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        Text("Loading the pack catalogue…", color = c.muted, fontSize = DesktopType.body)
                    }
                }
            }
            catalogError?.let { err ->
                item {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surface).padding(16.dp)
                    ) {
                        Text(
                            "Could not load the catalogue",
                            color = c.ink,
                            fontSize = DesktopType.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(err, color = c.muted, fontSize = DesktopType.body, lineHeight = 21.sp)
                        Spacer(Modifier.height(12.dp))
                        PackPill("Try again", primary = true, enabled = !loading) { refreshCatalog() }
                    }
                }
            }
            items(catalog, key = { "catalog-${it.code}" }) { pack ->
                val packInstalled = installed.any { it.code == pack.code }
                val bundled = !packInstalled && pack.code in bundledCodes
                CatalogPackRow(
                    pack = pack,
                    installed = packInstalled,
                    bundled = bundled,
                    progress = progress[pack.code],
                    downloading = pack.code in downloading,
                    error = packErrors[pack.code],
                    onDownload = { startDownload(pack) },
                    onCancel = { cancelFlags[pack.code]?.set(true) }
                )
            }
            if (catalog.isNotEmpty()) {
                item {
                    Text(
                        "Packs are data files with the same verses and search tables as the library. " +
                            "Downloads are checked against the manifest hash before they are installed.",
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun InstalledPackRow(pack: DesktopPackStore.Pack, name: String, onRemove: () -> Unit) {
    val c = Emmaus.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopMetrics.rowRadius))
            .background(c.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            pack.code,
            color = c.accent,
            fontFamily = FontFamily.Monospace,
            fontSize = DesktopType.label,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(52.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(
                name,
                color = c.ink,
                fontSize = DesktopType.body,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                formatPackBytes(pack.file.length()),
                color = c.muted,
                fontSize = DesktopType.caption,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        PackPill(
            "Remove",
            destructive = true,
            description = "Remove ${pack.code} from installed packs",
            onClick = onRemove
        )
    }
}

@Composable
private fun CatalogPackRow(
    pack: RemotePack,
    installed: Boolean,
    bundled: Boolean,
    progress: Float?,
    downloading: Boolean,
    error: String?,
    onDownload: () -> Unit,
    onCancel: () -> Unit
) {
    val c = Emmaus.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesktopMetrics.rowRadius))
            .background(c.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                pack.code,
                color = c.accent,
                fontFamily = FontFamily.Monospace,
                fontSize = DesktopType.label,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(52.dp)
            )
            Column(Modifier.weight(1f)) {
                Text(
                    pack.name,
                    color = c.ink,
                    fontSize = DesktopType.body,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                when {
                    downloading -> Text(
                        progressLabel(progress),
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        modifier = Modifier.semantics {
                            contentDescription = DesktopA11y.packStatusLabel(pack.name, progressLabel(progress))
                        }
                    )
                    installed -> Text(
                        "Installed · ${pack.sizeLabel}",
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        modifier = Modifier.semantics {
                            contentDescription = DesktopA11y.packStatusLabel(pack.name, "installed")
                        }
                    )
                    bundled -> Text(
                        "Bundled with this build",
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        modifier = Modifier.semantics {
                            contentDescription = DesktopA11y.packStatusLabel(pack.name, "bundled")
                        }
                    )
                    else -> Text(
                        pack.sizeLabel,
                        color = c.muted,
                        fontSize = DesktopType.caption,
                        modifier = Modifier.semantics {
                            contentDescription = DesktopA11y.packStatusLabel(pack.name, "not installed")
                        }
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            when {
                downloading -> PackPill(
                    "Cancel",
                    description = "Cancel download of ${pack.code}",
                    onClick = onCancel
                )
                installed -> Text(
                    "Installed ✓",
                    color = c.accent,
                    fontSize = DesktopType.caption,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics {
                        contentDescription = DesktopA11y.packStatusLabel(pack.name, "installed")
                    }
                )
                bundled -> Text(
                    "Bundled",
                    color = c.muted,
                    fontSize = DesktopType.caption,
                    modifier = Modifier.semantics {
                        contentDescription = DesktopA11y.packStatusLabel(pack.name, "bundled")
                    }
                )
                else -> PackPill(
                    "Download",
                    primary = true,
                    description = "Download ${pack.code} pack",
                    onClick = onDownload
                )
            }
        }
        if (downloading) {
            Spacer(Modifier.height(8.dp))
            val fraction = (progress ?: 0f).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .semantics {
                        contentDescription = "Downloading ${pack.code}"
                        stateDescription = "${(fraction * 100).toInt()}%"
                    },
                color = c.accent,
                trackColor = c.border.copy(alpha = 0.6f)
            )
        }
        error?.let { text ->
            Spacer(Modifier.height(6.dp))
            Text(text, color = c.red, fontSize = DesktopType.caption, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun PackPill(
    label: String,
    primary: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    description: String = label,
    onClick: () -> Unit
) {
    val c = Emmaus.colors
    Text(
        label,
        color = when {
            !enabled -> c.muted.copy(alpha = 0.55f)
            primary -> c.background
            destructive -> c.red
            else -> c.ink.copy(alpha = 0.9f)
        },
        fontSize = DesktopType.label,
        fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (primary) c.accent else c.surfaceAlt)
            .controlFocusRing()
            .semantics {
                role = Role.Button
                contentDescription = description
                stateDescription = if (enabled) "Available" else "Unavailable"
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    )
}

private fun progressLabel(progress: Float?): String {
    val value = (progress ?: 0f).coerceIn(0f, 1f)
    return if (value <= 0f) "Downloading…" else "${(value * 100).toInt()}%"
}

private fun formatPackBytes(bytes: Long): String =
    String.format(Locale.getDefault(), "%.1f MB", bytes / 1048576.0)

private fun friendlyPackError(error: Throwable?, fallback: String): String {
    if (error == null) return fallback
    val chain = generateSequence(error) { it.cause }.take(6).toList()
    return when {
        chain.any { it is UnknownHostException } ->
            "$fallback: could not reach GitHub. Check that you are online and try again."
        chain.any { it is ConnectException } ->
            "$fallback: could not connect to GitHub. Check that you are online and try again."
        chain.any { it is SocketTimeoutException } ->
            "$fallback: the connection timed out. Check that you are online and try again."
        else -> error.message?.takeIf { it.isNotBlank() }
            ?: "$fallback (${error.javaClass.simpleName})."
    }
}

private fun choosePackFile(): File? {
    val home = File(System.getProperty("user.home"))
    val downloads = File(home, "Downloads")
    val starting = if (downloads.isDirectory) downloads else home
    val dialog = FileDialog(null as Frame?, "Import translation pack", FileDialog.LOAD)
    if (starting.isDirectory) dialog.directory = starting.absolutePath
    dialog.isVisible = true
    val name = dialog.file ?: return null
    val directory = dialog.directory ?: return null
    return File(directory, name)
}
