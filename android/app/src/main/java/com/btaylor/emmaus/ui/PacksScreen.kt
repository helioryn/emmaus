package com.btaylor.emmaus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btaylor.emmaus.AppViewModel
import com.btaylor.emmaus.data.RemotePack

@Composable
fun PacksScreen(vm: AppViewModel) {
    val c = Emmaus.colors
    LaunchedEffect(Unit) { vm.loadCatalog() }

    Column(Modifier.fillMaxSize().background(c.background)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 10.dp, top = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Translations",
                    color = c.ink,
                    fontFamily = ReadingFont,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "41 offline Bibles. The core is built in; add the rest as packs.",
                    color = c.muted,
                    fontSize = 10.5.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            IconButton(onClick = { vm.loadCatalog(force = true) }) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh catalog", tint = c.muted)
            }
        }

        when {
            vm.catalogLoading && vm.catalog.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = c.accent)
            }
            vm.catalogError != null && vm.catalog.isEmpty() -> Box(
                Modifier.fillMaxSize().padding(30.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Could not load the catalog", color = c.ink, fontFamily = ReadingFont, fontSize = 20.sp)
                    Text(vm.catalogError ?: "", color = c.muted, fontSize = 11.sp)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = { vm.loadCatalog(force = true) }) { Text("Try again") }
                }
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    Text(
                        "Bundled: KJV (Strong's), BSB, Hebrew WLC, Greek NT and the reference library.",
                        color = c.muted,
                        fontSize = 9.5.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }
                items(vm.catalog, key = { it.code }) { pack ->
                    PackRow(vm, pack)
                }
            }
        }
    }
}

@Composable
private fun PackRow(vm: AppViewModel, pack: RemotePack) {
    val c = Emmaus.colors
    val packInstalled = vm.installedPacks.contains(pack.code)
    val bundled = !packInstalled && vm.isPackInstalled(pack.code)
    val progress = vm.downloadProgress[pack.code]
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(c.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(pack.code, color = c.accent, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(7.dp))
                Text(
                    pack.name,
                    color = c.ink,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (packInstalled || bundled) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = if (packInstalled) "Installed" else "Bundled",
                        tint = c.accent,
                        modifier = Modifier.width(13.dp)
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            when {
                progress != null -> {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                        color = c.accent,
                        trackColor = c.border.copy(alpha = 0.6f)
                    )
                    Text(
                        if (progress <= 0f) "Downloading…" else "${(progress * 100).toInt()}%",
                        color = c.muted,
                        fontSize = 9.sp,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
                else -> Text(
                    if (bundled) "Bundled with this build" else pack.sizeLabel,
                    color = c.muted,
                    fontSize = 9.5.sp
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        if (packInstalled) {
            IconButton(onClick = { vm.removePack(pack.code) }) {
                Icon(Icons.Outlined.Delete, contentDescription = "Remove ${pack.name}", tint = c.muted)
            }
        } else if (!bundled && progress == null) {
            OutlinedButton(onClick = { vm.downloadPack(pack) }, shape = RoundedCornerShape(8.dp)) {
                Text("Download", fontSize = 10.5.sp)
            }
        }
    }
}
