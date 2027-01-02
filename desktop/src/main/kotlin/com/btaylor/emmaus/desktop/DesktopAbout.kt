package com.btaylor.emmaus.desktop

import com.btaylor.emmaus.data.Support

/**
 * Copy and link targets for the About & Support surface. Kept pure so wording,
 * the generated version and the required attribution notices can be checked by
 * unit tests without launching the UI.
 */
object DesktopAbout {
    const val APP_NAME = "Emmaus"
    val PLATFORM_LINE: String get() = DesktopPlatform.previewLabel()
    const val REPOSITORY_URL = Support.PROJECT_URL
    const val LICENSING_URL = Support.LICENSING_URL
    const val SPONSORS_URL = Support.SPONSORS_URL

    const val LICENSE_SUMMARY =
        "The code is source-available under the PolyForm Noncommercial License 1.0.0. " +
            "Free for personal, church, school, charity and government use; " +
            "businesses and other commercial use require a paid commercial licence."

    const val YTC_ATTRIBUTION =
        "Yorumsuz Türkçe Çeviri (YTC), © 2023-2025 İsmail Serinken and eBible.org, " +
            "CC BY-ND 4.0. Source: https://ebible.org/turytc/ " +
            "(licence: https://creativecommons.org/licenses/by-nd/4.0/)."

    const val YTC_SOURCE_URL = "https://ebible.org/turytc/"
    const val CC_BY_ND_URL = "https://creativecommons.org/licenses/by-nd/4.0/"

    val DATA_ATTRIBUTION =
        "78 offline Bibles: KJV with Strong's and red letters, BSB, WEB, ASV, YLT, Geneva, " +
            "Douay-Rheims, Darby, BBE, plus Chinese, Spanish, French, German, Portuguese, " +
            "Russian, Korean, Japanese, Turkish, Vietnamese, Thai and more. Hebrew WLC, Greek " +
            "New Testament, Vulgate and Arabic Van Dyck. Public-domain texts courtesy of " +
            "eBible.org.\n\n" +
            "$YTC_ATTRIBUTION The Turkish pack is distributed verbatim with this notice.\n\n" +
            "Study data: STEPBible (CC BY 4.0, Tyndale House Cambridge) lexicons, interlinear " +
            "and morphology; Open Scriptures Strong's dictionaries (CC BY-SA); openbible.info " +
            "cross-references (CC BY 4.0); Matthew Henry, Jamieson–Fausset–Brown, Geneva notes, " +
            "John Gill, John Lightfoot, Adam Clarke, Keil & Delitzsch and Barnes (public domain); " +
            "Tyndale Open Study Notes, " +
            "Copyright © 2022 by Tyndale House Publishers, CC BY-SA 4.0 " +
            "(https://creativecommons.org/licenses/by-sa/4.0/), https://tyndaleopenresources.com/; " +
            "NEUU Bible Dictionary Dataset (Biblical Dictionaries from CCEL), © 2026 NEUU, " +
            "CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/, " +
            "https://github.com/neuu-org/bible-dictionary-dataset); Hitchcock's Bible Names " +
            "Dictionary and Nave's Topical Dictionary from BibleData by Brady Stephenson, " +
            "© 2021–2026 Brady Stephenson, CC BY 4.0 " +
            "(https://creativecommons.org/licenses/by/4.0/, " +
            "https://github.com/bradystephenson/bible-data); Easton's Bible Dictionary (1897) " +
            "and Smith's Bible Dictionary (1863) are public domain."

    /** Support copy is user-facing and localized. */
    val SUPPORT_SUMMARY: String
        get() = DesktopStrings.text(DesktopStringKeys.desktop_support_summary)

    val NO_DONATION_PAGE: String
        get() = DesktopStrings.text(DesktopStringKeys.desktop_support_no_donation_page)

    val versionLine: String
        get() = DesktopStrings.text(
            DesktopStringKeys.desktop_version_line,
            DesktopStrings.text(DesktopStringKeys.app_name),
            AppVersion.VERSION,
            PLATFORM_LINE
        )

    fun supportPrimaryLabel(): String =
        if (Support.hasDonationPage) {
            DesktopStrings.text(DesktopStringKeys.support_open_project)
        } else {
            DesktopStrings.text(DesktopStringKeys.support_ways)
        }

    fun supportPrimaryUrl(): String =
        if (Support.hasDonationPage) Support.PROJECT_URL else Support.SPONSORS_URL

    fun versionLineFor(version: String, osName: String = DesktopPlatform.currentOsName()): String =
        DesktopStrings.text(
            DesktopStringKeys.desktop_version_line,
            DesktopStrings.text(DesktopStringKeys.app_name),
            version,
            DesktopPlatform.previewLabel(osName)
        )
}
