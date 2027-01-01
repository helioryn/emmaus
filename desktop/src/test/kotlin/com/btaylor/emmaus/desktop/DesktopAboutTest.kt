package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Support
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopAboutTest {
    @Test
    fun versionLineUsesGeneratedGradleVersion() {
        val version = AppVersion.VERSION
        assertTrue(Regex("""\d+\.\d+\.\d+""").matches(version), "unexpected version: $version")
        assertEquals("Emmaus $version · ${DesktopPlatform.previewLabel()}", DesktopAbout.versionLine)
        assertEquals(DesktopAbout.versionLine, DesktopAbout.versionLineFor(version))
        assertEquals("Emmaus 9.9.9 · Linux preview", DesktopAbout.versionLineFor("9.9.9", "Linux"))
        assertEquals("Emmaus 9.9.9 · Windows preview", DesktopAbout.versionLineFor("9.9.9", "Windows 11"))
        assertEquals("Emmaus 9.9.9 · macOS preview", DesktopAbout.versionLineFor("9.9.9", "Mac OS X"))
        assertFalse(DesktopAbout.versionLine.contains("1.0.2"))
        assertFalse(DesktopAbout.versionLine.contains("1.1.1"))
    }

    @Test
    fun licenceSummaryMatchesPolyFormNoncommercialTerms() {
        val copy = DesktopAbout.LICENSE_SUMMARY
        assertTrue(copy.contains("PolyForm Noncommercial License 1.0.0"))
        assertTrue(copy.contains("source-available"))
        for (use in listOf("personal", "church", "school", "charity", "government")) {
            assertTrue(copy.contains(use), "missing $use in licence summary")
        }
        assertTrue(copy.contains("businesses", ignoreCase = true))
        assertTrue(copy.contains("commercial licence", ignoreCase = true))
    }

    @Test
    fun dataAttributionIncludesTurkishYtcAndStudySources() {
        assertTrue(DesktopAbout.DATA_ATTRIBUTION.contains("Yorumsuz Türkçe Çeviri (YTC)"))
        assertTrue(DesktopAbout.DATA_ATTRIBUTION.contains("© 2023-2025 İsmail Serinken and eBible.org"))
        assertTrue(DesktopAbout.DATA_ATTRIBUTION.contains("CC BY-ND 4.0"))
        assertTrue(DesktopAbout.DATA_ATTRIBUTION.contains("https://ebible.org/turytc/"))
        assertTrue(DesktopAbout.DATA_ATTRIBUTION.contains("https://creativecommons.org/licenses/by-nd/4.0/"))
        for (source in listOf(
            "eBible.org", "STEPBible", "Open Scriptures", "openbible.info",
            "Tyndale Open Study Notes", "Copyright © 2022 by Tyndale House Publishers",
            "https://creativecommons.org/licenses/by-sa/4.0/", "https://tyndaleopenresources.com/",
            "John Gill", "John Lightfoot", "Nave's", "Easton", "Smith", "Hitchcock",
            "NEUU Bible Dictionary Dataset", "© 2026 NEUU", "CC BY 4.0",
            "https://github.com/neuu-org/bible-dictionary-dataset",
            "BibleData", "Brady Stephenson", "© 2021–2026 Brady Stephenson",
            "https://github.com/bradystephenson/bible-data",
            "https://creativecommons.org/licenses/by/4.0/",
            "Hitchcock's Bible Names Dictionary", "Nave's Topical Dictionary"
        )) {
            assertTrue(DesktopAbout.DATA_ATTRIBUTION.contains(source), "missing attribution for $source")
        }
        assertTrue(DesktopAbout.DATA_ATTRIBUTION.contains(DesktopAbout.YTC_ATTRIBUTION))
    }

    @Test
    fun supportCopyIsOptionalAndLinksAreRealPages() {
        assertTrue(Support.hasDonationPage, "the configured donation page should be available")
        assertEquals("https://paypal.me/nordicnomad73", Support.DONATION_URL)
        assertEquals(Support.PROJECT_URL, DesktopAbout.REPOSITORY_URL)
        assertEquals("https://github.com/helioryn/emmaus", DesktopAbout.REPOSITORY_URL)
        assertEquals("https://github.com/helioryn/emmaus/blob/main/COMMERCIAL.md", DesktopAbout.LICENSING_URL)
        assertEquals("https://github.com/helioryn/emmaus/blob/main/SPONSORS.md", DesktopAbout.SPONSORS_URL)
        assertEquals("Open the project", DesktopAbout.supportPrimaryLabel())
        assertEquals(DesktopAbout.REPOSITORY_URL, DesktopAbout.supportPrimaryUrl())

        val copy = DesktopAbout.SUPPORT_SUMMARY
        assertTrue(copy.contains("no ads"))
        assertTrue(copy.contains("no account"))
        assertTrue(copy.contains("no tracking"))
        assertTrue(copy.contains("optional"))
        assertTrue(copy.contains("does not unlock features", ignoreCase = true))

        for (url in listOf(
            DesktopAbout.REPOSITORY_URL,
            DesktopAbout.LICENSING_URL,
            DesktopAbout.SPONSORS_URL,
            DesktopAbout.YTC_SOURCE_URL,
            DesktopAbout.CC_BY_ND_URL
        )) {
            val uri = URI(url)
            assertEquals("https", uri.scheme)
            assertTrue(uri.host.isNotBlank())
        }
    }
}
