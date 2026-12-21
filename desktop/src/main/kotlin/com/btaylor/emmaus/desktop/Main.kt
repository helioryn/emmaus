package com.btaylor.emmaus.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main(args: Array<String>) {
    val dbPath = args.firstOrNull { it.startsWith("--db=") }?.substringAfter("=")?.takeIf { it.isNotBlank() }
    application {
        val shortcutHandler = remember { DesktopKeyHandler() }
        Window(
            onCloseRequest = ::exitApplication,
            title = "Emmaus ${AppVersion.VERSION}",
            icon = painterResource("icon.png"),
            state = rememberWindowState(size = DpSize(1280.dp, 860.dp)),
            onPreviewKeyEvent = { event -> shortcutHandler.handler?.invoke(event) ?: false }
        ) {
            DesktopApp(
                dbPath = dbPath,
                window = this,
                shortcutHandler = shortcutHandler,
                onQuit = ::exitApplication
            )
        }
    }
}
