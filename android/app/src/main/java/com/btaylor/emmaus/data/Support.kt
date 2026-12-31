package com.btaylor.emmaus.data

/**
 * Where to send people who want to support the app. Optional and quiet:
 * donating unlocks nothing and the app never nags about it (covenant).
 */
object Support {
    const val DONATION_URL = "https://paypal.me/nordicnomad73"
    const val PROJECT_URL = "https://github.com/helioryn/emmaus"
    const val LICENSING_URL = "$PROJECT_URL/blob/main/COMMERCIAL.md"
    const val SPONSORS_URL = "$PROJECT_URL/blob/main/SPONSORS.md"

    val hasDonationPage: Boolean get() = DONATION_URL.isNotBlank()
}
