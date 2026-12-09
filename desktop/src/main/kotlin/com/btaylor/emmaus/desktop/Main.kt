package com.btaylor.emmaus.desktop

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

fun main(args: Array<String>) {
    val dbPath = args.firstOrNull { it.startsWith("--db=") }?.substringAfter("=")?.takeIf { it.isNotBlank() }
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Emmaus",
            state = rememberWindowState(size = DpSize(1280.dp, 860.dp))
        ) {
            DesktopApp(dbPath)
        }
    }
}
