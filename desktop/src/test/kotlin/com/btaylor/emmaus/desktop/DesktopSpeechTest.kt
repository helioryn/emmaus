package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.audio.ReadingSpeed
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopSpeechTest {
    private val tempDirs = mutableListOf<File>()

    @AfterTest
    fun cleanUpTempDirs() {
        tempDirs.forEach { dir -> dir.deleteRecursively() }
    }

    private fun tempFile(): File {
        val dir = Files.createTempDirectory("emmaus-desktop-speech-test").toFile().also { tempDirs += it }
        return File(dir, "user.json")
    }

    private class FakeHandle(
        var exitCode: Int,
        var outputText: String = ""
    ) : SpeechProcessHandle {
        val exitLatch = CountDownLatch(1)
        var stopped = false
            private set

        override fun awaitExit(): Int? {
            exitLatch.await()
            return exitCode
        }

        override fun stop() {
            stopped = true
            exitLatch.countDown()
        }

        override fun output(): String = outputText

        fun finish(code: Int, output: String = outputText) {
            exitCode = code
            outputText = output
            exitLatch.countDown()
        }
    }

    private class FakeRuntime : SpeechRuntime {
        val available = mutableMapOf<String, String?>()
        val commands = mutableListOf<List<String>>()
        val handles = mutableListOf<FakeHandle>()
        var throwOnStart: IOException? = null
        var exitCode = 0
        var output = ""

        override fun findExecutable(command: String): String? = available[command]

        override fun start(command: List<String>): SpeechProcessHandle {
            commands += command
            throwOnStart?.let { throw it }
            val handle = FakeHandle(exitCode, output)
            // Speech Dispatcher cancel commands finish immediately; the
            // controller awaits them before starting the next utterance.
            if (command.size == 2 && command[1] == "-C") {
                handle.finish(0)
                return handle
            }
            handles += handle
            return handle
        }
    }

    private class Harness(
        val runtime: FakeRuntime = FakeRuntime(),
        isWindows: Boolean = false
    ) {
        private val pending = ArrayDeque<() -> Unit>()
        val controller = DesktopSpeechController(runtime, { task -> pending += task }, isWindows)

        fun runNextPending() {
            val task = pending.removeFirstOrNull()
                ?: error("no pending speech completion task")
            task()
        }
    }

    private fun runtimeWith(vararg installed: String): FakeRuntime {
        val runtime = FakeRuntime()
        installed.forEach { command -> runtime.available[command] = "/usr/bin/$command" }
        return runtime
    }

    @Test
    fun readingSpeedDefaultsRangesAndPresetsMatchAndroidAndMacOs() {
        assertEquals(0.6f, ReadingSpeed.MIN)
        assertEquals(1.3f, ReadingSpeed.MAX)
        assertEquals(0.05f, ReadingSpeed.STEP)
        assertEquals(0.75f, ReadingSpeed.DEFAULT)
        assertEquals("0.75×", ReadingSpeed.label(ReadingSpeed.DEFAULT))
        assertEquals("0.75", ReadingSpeed.storageValue(ReadingSpeed.DEFAULT))
        val presets = ReadingSpeed.presets.map { it.multiplier to it.name }
        assertEquals(
            listOf(
                0.6f to "Slower",
                0.75f to "Default",
                1.0f to "Original speed",
                1.25f to "Faster"
            ),
            presets
        )
        assertEquals(1.25f, ReadingSpeed.clamp(1.234f))
        assertEquals(1.3f, ReadingSpeed.clamp(9f))
        assertEquals(0.6f, ReadingSpeed.clamp(0.1f))
        assertEquals(0.75f, ReadingSpeed.clamp(Float.NaN))
        assertEquals(0.75f, ReadingSpeed.fromSetting("not a number"))
    }

    @Test
    fun readingSpeedPersistsUnderAndroidKeyAndLoadsSharedUserJson() {
        val file = tempFile()
        val store = DesktopUserStore(file)
        assertEquals(0.75f, DesktopSettings.loadReadingSpeed(store))

        assertEquals(1.25f, DesktopSettings.saveReadingSpeed(store, 1.234f))
        assertEquals("1.25", store.setting(DesktopSettings.KEY_READING_SPEED))
        val settings = JSONObject(file.readText()).getJSONObject("settings")
        assertEquals("1.25", settings.getString("readingSpeed"))

        val reopened = DesktopUserStore(file)
        assertEquals(1.25f, DesktopSettings.loadReadingSpeed(reopened))
        assertEquals(1.3f, DesktopSettings.saveReadingSpeed(reopened, 9f))
        assertEquals("1.30", DesktopUserStore(file).setting(DesktopSettings.KEY_READING_SPEED))

        val androidFile = tempFile()
        androidFile.writeText("""{"settings":{"readingSpeed":"0.90"}}""")
        assertEquals(0.9f, DesktopSettings.loadReadingSpeed(DesktopUserStore(androidFile)))
        val invalid = tempFile()
        invalid.writeText("""{"settings":{"readingSpeed":"oops"}}""")
        assertEquals(0.75f, DesktopSettings.loadReadingSpeed(DesktopUserStore(invalid)))
        val low = tempFile()
        low.writeText("""{"settings":{"readingSpeed":"0.1"}}""")
        assertEquals(0.6f, DesktopSettings.loadReadingSpeed(DesktopUserStore(low)))
    }

    @Test
    fun speedMapsToEspeakWordsPerMinuteAndSpeechDispatcherRate() {
        // 175 wpm * chapterRate(0.75 = 0.95 * 0.75) = 124.7 -> 125 wpm.
        assertEquals(125, DesktopSpeech.espeakWpm(0.75f))
        assertEquals(166, DesktopSpeech.espeakWpm(1.0f))
        assertEquals(100, DesktopSpeech.espeakWpm(0.6f))
        assertEquals(216, DesktopSpeech.espeakWpm(1.3f))

        assertEquals(-29, DesktopSpeech.spdSayRate(0.75f))
        assertEquals(-5, DesktopSpeech.spdSayRate(1.0f))
        assertEquals(-43, DesktopSpeech.spdSayRate(0.6f))
        assertEquals(23, DesktopSpeech.spdSayRate(1.3f))

        var previous = Int.MIN_VALUE
        for (step in 0..14) {
            val multiplier = 0.6f + step * 0.05f
            val wpm = DesktopSpeech.espeakWpm(multiplier)
            assertTrue(wpm > previous, "espeak wpm should rise with speed")
            previous = wpm
        }
    }

    @Test
    fun languageMappingMirrorsAndroidAndMacOs() {
        assertEquals("en", DesktopSpeech.spdLanguage(null))
        assertEquals("en", DesktopSpeech.spdLanguage(""))
        assertEquals("en", DesktopSpeech.spdLanguage("en"))
        assertEquals("he", DesktopSpeech.spdLanguage("he"))
        assertEquals("el", DesktopSpeech.spdLanguage("grc"))
        assertEquals("el", DesktopSpeech.spdLanguage("el"))
        assertEquals("ar", DesktopSpeech.spdLanguage("ar"))
        assertEquals("it", DesktopSpeech.spdLanguage("la"))
        assertEquals("zh", DesktopSpeech.spdLanguage("zh"))
        assertEquals("zh", DesktopSpeech.spdLanguage("zh-CN"))
        assertEquals("en-us", DesktopSpeech.espeakVoice("en"))
        assertEquals("en-us", DesktopSpeech.espeakVoice(null))
        assertEquals("he", DesktopSpeech.espeakVoice("he"))
        assertEquals("el", DesktopSpeech.espeakVoice("grc"))
        assertEquals("it", DesktopSpeech.espeakVoice("la"))
        assertEquals("cmn", DesktopSpeech.espeakVoice("zh"))
        assertEquals("cmn", DesktopSpeech.espeakVoice("zh-CN"))
    }

    @Test
    fun constructsSpeechDispatcherAndEspeakCommands() {
        assertEquals(
            listOf("/usr/bin/spd-say", "-w", "-r", "-29", "-l", "en", "--", "In the beginning"),
            DesktopSpeech.speakCommand(
                DesktopSpeechEngine.SPEECH_DISPATCHER,
                "/usr/bin/spd-say",
                "In the beginning",
                0.75f,
                "en"
            )
        )
        assertEquals(
            listOf("/usr/bin/spd-say", "-w", "-r", "-5", "-l", "he", "--", "בְּרֵאשִׁית"),
            DesktopSpeech.speakCommand(
                DesktopSpeechEngine.SPEECH_DISPATCHER,
                "/usr/bin/spd-say",
                "בְּרֵאשִׁית",
                1.0f,
                "he"
            )
        )
        assertEquals(
            listOf("/usr/bin/espeak-ng", "-s", "125", "-v", "en-us", "--", "In the beginning"),
            DesktopSpeech.speakCommand(
                DesktopSpeechEngine.ESPEAK_NG,
                "/usr/bin/espeak-ng",
                "In the beginning",
                0.75f,
                "en"
            )
        )
        assertEquals(
            listOf("/usr/bin/espeak", "-s", "216", "-v", "it", "--", "In principio"),
            DesktopSpeech.speakCommand(
                DesktopSpeechEngine.ESPEAK,
                "/usr/bin/espeak",
                "In principio",
                1.3f,
                "la"
            )
        )
        assertEquals(
            listOf("/usr/bin/espeak-ng", "-s", "125", "-v", "cmn", "--", "起初"),
            DesktopSpeech.speakCommand(
                DesktopSpeechEngine.ESPEAK_NG,
                "/usr/bin/espeak-ng",
                "起初",
                0.75f,
                "zh"
            )
        )
        assertEquals(
            listOf("/usr/bin/spd-say", "-w", "-r", "-29", "-l", "zh", "--", "起初"),
            DesktopSpeech.speakCommand(
                DesktopSpeechEngine.SPEECH_DISPATCHER,
                "/usr/bin/spd-say",
                "起初",
                0.75f,
                "zh"
            )
        )
        assertEquals(listOf("/usr/bin/spd-say", "-C"), DesktopSpeech.stopCommand(
            DesktopSpeechEngine.SPEECH_DISPATCHER,
            "/usr/bin/spd-say"
        ))
        assertNull(DesktopSpeech.stopCommand(DesktopSpeechEngine.ESPEAK_NG, "/usr/bin/espeak-ng"))
        assertNull(DesktopSpeech.stopCommand(DesktopSpeechEngine.ESPEAK, "/usr/bin/espeak"))
    }

    @Test
    fun plainTextStripsMarkupAndNotesBeforeSpeaking() {
        assertEquals(
            "For God so loved the world, that he gave his only begotten Son.",
            DesktopSpeech.plainText("For God so loved the world, that he gave his only begotten Son.")
        )
        assertEquals("love one another", DesktopSpeech.plainText("<i>love</i> <span>one</span> another"))
        assertEquals("beginning", DesktopSpeech.plainText("beginning <note>translator note</note>"))
        assertEquals("beginning", DesktopSpeech.plainText("beginning <!-- hidden -->"))
        assertEquals("love and peace", DesktopSpeech.plainText("**love** and _peace_"))
        assertEquals("Title verse", DesktopSpeech.plainText("# Title\nverse"))
        assertEquals("verse 1", DesktopSpeech.plainText("verse [1] {note}"))
        assertEquals("", DesktopSpeech.plainText("[]"))
        assertEquals("A & B \"quoted\" <C>", DesktopSpeech.plainText("A &amp; B &quot;quoted&quot; &lt;C&gt;"))
        assertEquals("line one line two", DesktopSpeech.plainText("  line one\n\n  line two\t"))
        assertEquals("", DesktopSpeech.plainText(" <note>only a note</note> "))
        assertEquals(
            "first verse second verse",
            DesktopSpeech.plainText(listOf("first <i>verse</i>", " ", "<note>x</note>", "second verse"))
        )
    }

    @Test
    fun plainTextKeepsBracketedScriptureFromRealCorpus() {
        val mark16v8 = "καὶ ἐξελθοῦσαι ταχὺ ἔφυγον ἀπὸ τοῦ μνημείου· εἶχεν γὰρ αὐτὰς τρόμος " +
            "καὶ ἔκστασις. καὶ οὐδενὶ οὐδὲν εἶπαν· ἐφοβοῦντο γάρ. [[Πάντα δὲ τὰ παρηγγελμένα " +
            "τοῖς περὶ τὸν Πέτρον συντόμως ἐξήγγειλαν. Μετὰ δὲ ταῦτα καὶ αὐτὸς ὁ Ἰησοῦς ἀπὸ " +
            "ἀνατολῆς καὶ ἄχρι δύσεως ἐξαπέστειλεν δι᾽ αὐτῶν τὸ ἱερὸν καὶ ἄφθαρτον κήρυγμα " +
            "τῆς αἰωνίου σωτηρίας. ἀμήν.]]"
        val mark16v9 = "[[Ἀναστὰς δὲ πρωῒ πρώτῃ σαββάτου ἐφάνη πρῶτον Μαρίᾳ τῇ Μαγδαληνῇ, " +
            "παρ᾽ ἧς ἐκβεβλήκει ἑπτὰ δαιμόνια."
        val mark16v20 = "ἐκεῖνοι δὲ ἐξελθόντες ἐκήρυξαν πανταχοῦ, τοῦ κυρίου συνεργοῦντος " +
            "καὶ τὸν λόγον βεβαιοῦντος διὰ τῶν ἐπακολουθούντων σημείων. ἀμήν.]]"
        val chapter = DesktopSpeech.plainText(listOf(mark16v8, mark16v9, mark16v20))

        assertTrue(chapter.contains("Πάντα δὲ τὰ παρηγγελμένα"))
        assertTrue(chapter.contains("Ἀναστὰς δὲ πρωῒ"))
        assertTrue(chapter.contains("ἐπακολουθούντων σημείων"))
        assertTrue(chapter.contains("ἐφοβοῦντο γάρ. Πάντα"))
        assertFalse(chapter.contains("["), "no open bracket debris: $chapter")
        assertFalse(chapter.contains("]"), "no close bracket debris: $chapter")
        assertEquals(chapter, DesktopSpeech.plainText(chapter))

        val verse = DesktopSpeech.plainText(mark16v9)
        assertTrue(verse.startsWith("Ἀναστὰς δὲ πρωῒ"))
        val last = DesktopSpeech.plainText(mark16v20)
        assertTrue(last.contains("ἐπακολουθούντων σημείων. ἀμήν."))
        assertFalse(last.contains("[") || last.contains("]"))

        val luke23v34 = DesktopSpeech.plainText(
            "[[ὁ δὲ Ἰησοῦς ἔλεγεν· πάτερ, ἄφες αὐτοῖς· οὐ γὰρ οἴδασιν τί ποιοῦσιν.]] " +
                "διαμεριζόμενοι δὲ τὰ ἱμάτια αὐτοῦ ἔβαλον κλήρους."
        )
        assertTrue(luke23v34.contains("πάτερ, ἄφες αὐτοῖς"))
        assertTrue(luke23v34.contains("διαμεριζόμενοι δὲ τὰ ἱμάτια"))
        assertFalse(luke23v34.contains("[") || luke23v34.contains("]"))

        val kjv = DesktopSpeech.plainText(
            "Whosoever denieth the Son, the same hath not the Father: [but] " +
                "he that acknowledgeth the Son hath the Father also."
        )
        assertTrue(kjv.contains("Father: but he that acknowledgeth the Son"))

        val dbyLand = DesktopSpeech.plainText(
            "And God said, Let the waters under the heavens be gathered together to one place, " +
                "and let the dry [land] appear. And it was so."
        )
        assertTrue(dbyLand.contains("let the dry land appear"))

        val dbySon = DesktopSpeech.plainText(
            "And he said, Take now thy son, thine only [son], whom thou lovest, Isaac, " +
                "and get thee into the land of Moriah"
        )
        assertTrue(dbySon.contains("thine only son, whom thou lovest"))

        val ylt = DesktopSpeech.plainText("and God saith, `Let light be;' and light is.")
        assertEquals("and God saith, Let light be;' and light is.", ylt)

        val tr = DesktopSpeech.plainText(
            "7 ερωτησατε αυτος περι αυτου 848 αυτου 846 {P-GSM} λαλησει"
        )
        assertTrue(tr.contains("λαλησει"))
        assertFalse(tr.contains("P-GSM"))
        assertFalse(tr.contains("{") || tr.contains("}"))

        // Unpaired/empty markers and pure chapter:verse markers.
        assertEquals("Many are they that say Selah", DesktopSpeech.plainText("Many are they that say [Selah"))
        assertEquals("", DesktopSpeech.plainText("[]"))
        assertEquals(
            "Des Morgens aber stand Laban früh auf",
            DesktopSpeech.plainText("[32:1] Des Morgens aber stand Laban früh auf")
        )
    }

    @Test
    fun detectionPrefersSpeechDispatcherThenEspeakAndFallsBackToNoEngine() {
        val spdController = DesktopSpeechController(runtimeWith("spd-say", "espeak-ng", "espeak"), { it() }, isWindows = false)
        assertEquals(DesktopSpeechEngine.SPEECH_DISPATCHER, spdController.detectEngine()?.engine)
        assertEquals("/usr/bin/spd-say", spdController.detectEngine()?.executable)

        val espeakNgController = DesktopSpeechController(runtimeWith("espeak-ng", "espeak"), { it() }, isWindows = false)
        assertEquals(DesktopSpeechEngine.ESPEAK_NG, espeakNgController.detectEngine()?.engine)

        val espeakController = DesktopSpeechController(runtimeWith("espeak"), { it() }, isWindows = false)
        assertEquals(DesktopSpeechEngine.ESPEAK, espeakController.detectEngine()?.engine)

        val noneController = DesktopSpeechController(runtimeWith(), { it() }, isWindows = false)
        assertNull(noneController.detectEngine())
        assertEquals(DesktopSpeechState.Idle, noneController.state)
        assertFalse(noneController.engineStatus().available)
        assertEquals(DesktopSpeech.NO_ENGINE_SUMMARY, noneController.engineSummary())
        assertTrue(engineStatusFor("spd-say").available)
    }

    private fun engineStatusFor(vararg installed: String): SpeechEngineStatus =
        DesktopSpeechController(runtimeWith(*installed), { it() }, isWindows = false).engineStatus()

    @Test
    fun controllerDoesNotAutoPlayAndSpeaksStrippedText() {
        val harness = Harness(runtimeWith("spd-say"))
        val controller = harness.controller
        assertEquals(DesktopSpeechState.Idle, controller.state)
        assertTrue(harness.runtime.commands.isEmpty(), "constructing the controller must not play audio")

        controller.speak("<i>In the beginning</i> [land]", "en", 0.75f, "Genesis 1:1")
        assertEquals(DesktopSpeechState.Speaking("Genesis 1:1"), controller.state)
        assertEquals(1, harness.runtime.commands.size)
        assertEquals(
            listOf("/usr/bin/spd-say", "-w", "-r", "-29", "-l", "en", "--", "In the beginning land"),
            harness.runtime.commands.single()
        )
        val handle = harness.runtime.handles.single()
        handle.finish(0)
        harness.runNextPending()
        assertEquals(DesktopSpeechState.Idle, controller.state)
    }

    @Test
    fun noEngineShowsInstallHintNotSpeechAndRetryRecovers() {
        val runtime = runtimeWith()
        val harness = Harness(runtime)
        val controller = harness.controller
        controller.speak("In the beginning", "en", 0.75f, "Genesis 1:1")
        val state = controller.state
        assertTrue(state is DesktopSpeechState.NoEngine)
        assertTrue(state.message.contains("sudo apt install speech-dispatcher"))
        assertTrue(state.message.contains("sudo apt install espeak-ng"))
        assertTrue(runtime.commands.isEmpty())

        runtime.available["espeak-ng"] = "/usr/bin/espeak-ng"
        controller.retry()
        assertEquals(DesktopSpeechState.Idle, controller.state)
        controller.speak("In the beginning", "en", 0.75f, "Genesis 1:1")
        assertTrue(controller.state is DesktopSpeechState.Speaking)
        assertEquals("/usr/bin/espeak-ng", runtime.commands.single().first())
        assertEquals("Genesis 1:1", (controller.state as DesktopSpeechState.Speaking).label)
    }

    @Test
    fun noEngineMessagesArePlatformAware() {
        assertTrue(DesktopSpeech.noEngineMessage(false).contains("sudo apt install speech-dispatcher"))
        assertTrue(DesktopSpeech.noEngineMessage(false).contains("sudo apt install espeak-ng"))
        val winMsg = DesktopSpeech.noEngineMessage(true)
        assertTrue(winMsg.contains("not available in the Windows preview yet"))
        assertFalse(winMsg.contains("apt"))
        assertFalse(winMsg.contains("sudo"))
        assertEquals(DesktopSpeech.NO_ENGINE_SUMMARY, DesktopSpeech.noEngineSummary(false))
        assertEquals(DesktopSpeech.WINDOWS_UNAVAILABLE_SUMMARY, DesktopSpeech.noEngineSummary(true))
        assertTrue(DesktopSpeech.engineDescription(false).contains("Speech Dispatcher (spd-say)"))
        val winDesc = DesktopSpeech.engineDescription(true)
        assertTrue(winDesc.contains("not available in the Windows preview yet"))
        assertFalse(winDesc.contains("apt"))
    }

    @Test
    fun readAloudSettingsSubtitleIsHonestOnWindowsAndUnchangedOnLinux() {
        val linuxSubtitle = "Offline local speech on this computer. Nothing is sent to a cloud voice."
        assertEquals(
            linuxSubtitle,
            DesktopSpeech.settingsSubtitle(isWindows = false, linuxSubtitle = linuxSubtitle)
        )
        val windowsSubtitle = DesktopSpeech.settingsSubtitle(isWindows = true, linuxSubtitle = linuxSubtitle)
        assertEquals(DesktopSpeech.WINDOWS_SETTINGS_SUBTITLE, windowsSubtitle)
        assertTrue(windowsSubtitle.contains("not available in the Windows preview yet", ignoreCase = true))
        assertTrue(windowsSubtitle.contains("reading speed", ignoreCase = true))
        assertFalse(windowsSubtitle.contains("Offline local speech"))
        assertFalse(windowsSubtitle.contains("Speech Dispatcher"))
        assertFalse(windowsSubtitle.contains("espeak"))
    }

    @Test
    fun windowsSpeechCleanlyReportsUnavailableWithoutAptInstructions() {
        // Even if Linux commands appear on PATH, the Windows preview does not probe them.
        val runtime = runtimeWith("spd-say", "espeak-ng", "espeak")
        val controller = DesktopSpeechController(runtime, { it() }, isWindows = true)
        assertNull(controller.detectEngine())
        assertFalse(controller.engineStatus().available)
        assertEquals(DesktopSpeech.WINDOWS_UNAVAILABLE_SUMMARY, controller.engineStatus().summary)
        assertEquals(DesktopSpeech.WINDOWS_UNAVAILABLE_SUMMARY, controller.engineSummary())

        controller.speak("In the beginning", "en", 0.75f, "Genesis 1:1")
        val state = controller.state
        assertTrue(state is DesktopSpeechState.NoEngine)
        assertTrue(state.message.contains("not available in the Windows preview yet"))
        assertFalse(state.message.contains("apt install"))
        assertFalse(state.message.contains("sudo"))
        assertTrue(runtime.commands.isEmpty())

        controller.retry()
        assertTrue(controller.state is DesktopSpeechState.NoEngine)
        assertTrue(runtime.commands.isEmpty())
    }

    @Test
    fun chapterSpeakCommandKeepsDoubleBracketedMarkPassage() {
        val harness = Harness(runtimeWith("espeak-ng"))
        val raw = listOf(
            "καὶ ἐξελθοῦσαι ταχὺ ἔφυγον ἀπὸ τοῦ μνημείου· ἐφοβοῦντο γάρ. [[Πάντα δὲ τὰ παρηγγελμένα]]",
            "[[Ἀναστὰς δὲ πρωῒ πρώτῃ σαββάτου ἐφάνη πρῶτον Μαρίᾳ τῇ Μαγδαληνῇ.",
            "τῶν ἐπακολουθούντων σημείων. ἀμήν.]]"
        ).joinToString(" ")
        harness.controller.speak(raw, "grc", 0.75f, "Mark 16")
        val spoken = harness.runtime.commands.single().last()
        assertTrue(spoken.contains("Ἀναστὰς δὲ πρωῒ"))
        assertTrue(spoken.contains("τῶν ἐπακολουθούντων σημείων"))
        assertFalse(spoken.contains("[") || spoken.contains("]"))
    }

    @Test
    fun blankTextDoesNotLaunchEngine() {
        val runtime = runtimeWith("spd-say")
        val controller = DesktopSpeechController(runtime)
        controller.speak("  <note>only note</note> ", "en", 0.75f, "Genesis 1:1")
        assertEquals(DesktopSpeechState.Idle, controller.state)
        assertTrue(runtime.commands.isEmpty())
    }

    @Test
    fun newUtteranceStopsPreviousAndCancelsSpeechDispatcher() {
        val harness = Harness(runtimeWith("spd-say"))
        val controller = harness.controller
        controller.speak("First verse", "en", 0.75f, "Verse 1")
        val first = harness.runtime.handles.single()
        controller.speak("Second verse", "en", 1.0f, "Verse 2")
        assertTrue(first.stopped)
        assertEquals(DesktopSpeechState.Speaking("Verse 2"), controller.state)
        assertEquals(
            listOf(
                listOf("/usr/bin/spd-say", "-w", "-r", "-29", "-l", "en", "--", "First verse"),
                listOf("/usr/bin/spd-say", "-C"),
                listOf("/usr/bin/spd-say", "-w", "-r", "-5", "-l", "en", "--", "Second verse")
            ),
            harness.runtime.commands
        )
        val second = harness.runtime.handles.last()
        // A late exit from the cancelled utterance must not overwrite the new state.
        first.finish(1, "cancelled")
        harness.runNextPending()
        assertEquals(DesktopSpeechState.Speaking("Verse 2"), controller.state)
        second.finish(0)
        harness.runNextPending()
        assertEquals(DesktopSpeechState.Idle, controller.state)
    }

    @Test
    fun stopCancelsSpeechAndIgnoresLateCompletion() {
        val harness = Harness(runtimeWith("spd-say"))
        val controller = harness.controller
        controller.speak("A long chapter", "en", 0.75f, "John 3")
        val handle = harness.runtime.handles.single()
        controller.stop()
        assertEquals(DesktopSpeechState.Idle, controller.state)
        assertTrue(handle.stopped)
        assertEquals(
            listOf("/usr/bin/spd-say", "-C"),
            harness.runtime.commands.drop(1).single()
        )
        handle.finish(3, "killed")
        harness.runNextPending()
        assertEquals(DesktopSpeechState.Idle, controller.state)
    }

    @Test
    fun espeakStopKillsProcessWithoutCancelCommand() {
        val harness = Harness(runtimeWith("espeak-ng"))
        val controller = harness.controller
        controller.speak("A verse", "he", 1.0f, "Genesis 1:1")
        assertEquals(
            listOf("/usr/bin/espeak-ng", "-s", "166", "-v", "he", "--", "A verse"),
            harness.runtime.commands.single()
        )
        val handle = harness.runtime.handles.single()
        controller.stop()
        assertTrue(handle.stopped)
        assertEquals(1, harness.runtime.commands.size)
        assertEquals(DesktopSpeechState.Idle, controller.state)
    }

    @Test
    fun launchFailureBecomesErrorStateAndDoesNotCrash() {
        val runtime = runtimeWith("spd-say")
        runtime.throwOnStart = IOException("cannot execute spd-say")
        val harness = Harness(runtime)
        val controller = harness.controller
        controller.speak("In the beginning", "en", 0.75f, "Genesis 1:1")
        val state = controller.state
        assertTrue(state is DesktopSpeechState.Error)
        assertTrue(state.message.contains("Could not start Speech Dispatcher"))
        assertTrue(state.message.contains("cannot execute spd-say"))
        assertNotNull(controller.engineSummary())
    }

    @Test
    fun engineExitFailureBecomesErrorMessageWithOutput() {
        val harness = Harness(runtimeWith("espeak-ng"))
        val controller = harness.controller
        controller.speak("In the beginning", "en", 0.75f, "Genesis 1:1")
        val handle = harness.runtime.handles.single()
        handle.finish(2, "ALSA: cannot open audio device")
        harness.runNextPending()
        val state = controller.state
        assertTrue(state is DesktopSpeechState.Error)
        assertTrue(state.message.contains("espeak-ng failed (exit 2)"))
        assertTrue(state.message.contains("cannot open audio device"))

        // Retry after an error clears it once an engine is present.
        controller.retry()
        assertEquals(DesktopSpeechState.Idle, controller.state)
        assertFalse(controller.state is DesktopSpeechState.Error)
    }
}
