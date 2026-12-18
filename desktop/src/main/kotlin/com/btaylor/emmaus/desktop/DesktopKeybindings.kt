package com.btaylor.emmaus.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

/** Holds the root window's shortcut handler so Main can wire Window-level key events. */
class DesktopKeyHandler {
    var handler: ((KeyEvent) -> Boolean)? = null
}

/** Bridges the pure [DesktopShortcuts] table to Compose `Key`/`KeyShortcut` values. */
object DesktopKeybindings {
    fun composeKey(name: String): Key? = when (name) {
        "A" -> Key.A
        "C" -> Key.C
        "F" -> Key.F
        "G" -> Key.G
        "Q" -> Key.Q
        "R" -> Key.R
        "V" -> Key.V
        "X" -> Key.X
        "Y" -> Key.Y
        "Z" -> Key.Z
        "1" -> Key.One
        "2" -> Key.Two
        "3" -> Key.Three
        "4" -> Key.Four
        "5" -> Key.Five
        "6" -> Key.Six
        "7" -> Key.Seven
        "8" -> Key.Eight
        "9" -> Key.Nine
        "0" -> Key.Zero
        "COMMA" -> Key.Comma
        "ARROW_LEFT" -> Key.DirectionLeft
        "ARROW_RIGHT" -> Key.DirectionRight
        "ARROW_UP" -> Key.DirectionUp
        "ARROW_DOWN" -> Key.DirectionDown
        "F1" -> Key.F1
        "F2" -> Key.F2
        "F3" -> Key.F3
        "F4" -> Key.F4
        "F5" -> Key.F5
        "F6" -> Key.F6
        "F7" -> Key.F7
        "F8" -> Key.F8
        "F9" -> Key.F9
        "F10" -> Key.F10
        "F11" -> Key.F11
        "F12" -> Key.F12
        else -> null
    }

    fun keyName(key: Key): String? = when (key) {
        Key.A -> "A"
        Key.C -> "C"
        Key.F -> "F"
        Key.G -> "G"
        Key.Q -> "Q"
        Key.R -> "R"
        Key.V -> "V"
        Key.X -> "X"
        Key.Y -> "Y"
        Key.Z -> "Z"
        Key.One -> "1"
        Key.Two -> "2"
        Key.Three -> "3"
        Key.Four -> "4"
        Key.Five -> "5"
        Key.Six -> "6"
        Key.Seven -> "7"
        Key.Eight -> "8"
        Key.Nine -> "9"
        Key.Zero -> "0"
        Key.Comma -> "COMMA"
        Key.DirectionLeft -> "ARROW_LEFT"
        Key.DirectionRight -> "ARROW_RIGHT"
        Key.DirectionUp -> "ARROW_UP"
        Key.DirectionDown -> "ARROW_DOWN"
        Key.F1 -> "F1"
        Key.F2 -> "F2"
        Key.F3 -> "F3"
        Key.F4 -> "F4"
        Key.F5 -> "F5"
        Key.F6 -> "F6"
        Key.F7 -> "F7"
        Key.F8 -> "F8"
        Key.F9 -> "F9"
        Key.F10 -> "F10"
        Key.F11 -> "F11"
        Key.F12 -> "F12"
        else -> null
    }

    fun shortcutFor(action: DesktopMenuAction): KeyShortcut? {
        val chord = DesktopShortcuts.chordFor(action) ?: return null
        val key = composeKey(chord.key) ?: return null
        return KeyShortcut(
            key = key,
            ctrl = chord.ctrl,
            meta = chord.meta,
            alt = chord.alt,
            shift = chord.shift
        )
    }

    fun actionFor(event: KeyEvent): DesktopMenuAction? {
        if (event.type != KeyEventType.KeyDown) return null
        val name = keyName(event.key) ?: return null
        return DesktopShortcuts.actionFor(
            key = name,
            ctrl = event.isCtrlPressed,
            alt = event.isAltPressed,
            shift = event.isShiftPressed,
            meta = event.isMetaPressed
        )
    }
}
