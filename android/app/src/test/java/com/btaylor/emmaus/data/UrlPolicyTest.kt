package com.btaylor.emmaus.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlPolicyTest {

    @Test
    fun allowsOnlyHttpsUrlsWithAHost() {
        assertTrue(UrlPolicy.isAllowed("https://helioryn.com/emmaus"))
        assertTrue(UrlPolicy.isAllowed("  https://biblehub.com/john/3-16.htm  "))
        assertTrue(UrlPolicy.isAllowed("https://www.desiringgod.org/search/results?q=John"))

        for (bad in listOf(
            "",
            "   ",
            "http://helioryn.com/emmaus",
            "file:///etc/passwd",
            "javascript:alert(1)",
            "mailto:hello@example.com",
            "emmaus://open",
            "https://",
            "https:///path",
            "/relative/path",
            "https://exa mple.com",
            "https://example.com/a\nb"
        )) {
            assertFalse("should reject '$bad'", UrlPolicy.isAllowed(bad))
        }
    }
}
