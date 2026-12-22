package com.btaylor.emmaus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PackInstallPolicyTest {

    private fun tempDir(): File =
        Files.createTempDirectory("emmaus-pack-policy-test").toFile().also { it.deleteOnExit() }

    @Test
    fun acceptsOnlyUppercaseCodesOfTwoToEightCharacters() {
        assertTrue(PackInstallPolicy.isValidCode("WEB"))
        assertTrue(PackInstallPolicy.isValidCode("ZZT"))
        assertTrue(PackInstallPolicy.isValidCode("WEBPACK9"))

        for (bad in listOf(
            "",
            "W",
            "ABCDEFGHI",
            "web",
            "WEB-1",
            "WEB.DB",
            "WEB/..",
            "../bible",
            "../user",
            "WEB\\\\USER",
            "W E B",
            "WEB\n"
        )) {
            assertFalse("should reject '$bad'", PackInstallPolicy.isValidCode(bad))
        }
    }

    @Test
    fun destinationStaysStrictlyInsideThePacksDirectory() {
        val dir = tempDir()
        val packs = File(dir, "packs").apply { mkdirs() }
        val target = PackInstallPolicy.destinationFor(packs, "WEB")
        assertNotNull(target)
        assertEquals(File(packs.canonicalFile, "WEB.db"), target)
        assertEquals(packs.canonicalFile, target!!.parentFile)

        // Traversal and malformed stems never resolve, so they cannot reach
        // filesDir/bible.db or Application Support/Emmaus/user.db.
        for (bad in listOf("../bible", "../user", "..", "/abs", "WEB/../USER", "web")) {
            assertNull("should reject '$bad'", PackInstallPolicy.destinationFor(packs, bad))
        }
        assertFalse(File(dir, "bible.db").exists())
        assertFalse(File(dir, "user.db").exists())
    }

    @Test
    fun downloadsMustMatchTheirCatalogueCode() {
        // Imports have no catalogue entry and are allowed through.
        PackInstallPolicy.requireExpectedCode(null, "WEB", "import.db")
        PackInstallPolicy.requireExpectedCode("WEB", "WEB", "download.db")

        val error = assertThrows(IllegalArgumentException::class.java) {
            PackInstallPolicy.requireExpectedCode("ASV", "WEB", "World English Bible")
        }
        assertTrue(error.message.orEmpty().contains("ASV"))
        assertTrue(error.message.orEmpty().contains("WEB"))
    }
}
