package com.btaylor.emmaus.data

/**
 * Where to send people who want to support the app. Set [DONATION_URL] once a
 * page exists (GitHub Sponsors, Ko-fi, Liberapay). Until then the support card
 * only points at the project itself, so the app never shows a dead link.
 */
object Support {
    const val DONATION_URL = ""
    const val PROJECT_URL = "https://github.com/helioryn/emmaus"
    const val LICENSING_URL = "$PROJECT_URL/blob/main/COMMERCIAL.md"
    const val SPONSORS_URL = "$PROJECT_URL/blob/main/SPONSORS.md"

    val hasDonationPage: Boolean get() = DONATION_URL.isNotBlank()
}
