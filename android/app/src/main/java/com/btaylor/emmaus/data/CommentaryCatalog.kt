package com.btaylor.emmaus.data

/**
 * Metadata for the bundled commentary library: author, dates, era, a one-line
 * description, licence and attribution for every shipped work. Pure Kotlin so
 * Android, the Compose desktop preview (via the Gradle shared-data sync) and
 * unit tests all read the same catalogue.
 *
 * Licence evidence for each work lives in DATA-LICENSES.md and
 * docs/commentary-expansion.md.
 */
enum class CommentaryEra(val label: String) {
    EARLY_CHURCH("Early Church"),
    REFORMATION("Reformation"),
    PURITANS("Puritans"),
    EIGHTEENTH_NINETEENTH("18th–19th century"),
    MODERN("Modern"),
    OTHER("Other")
}

data class CommentaryWork(
    val id: String,
    val title: String,
    val shortName: String,
    val author: String,
    val dates: String,
    val era: CommentaryEra,
    val about: String,
    val license: String,
    val sourceUrl: String,
    val attribution: String
)

data class CommentaryGroup(
    val era: CommentaryEra,
    val works: List<CommentaryWork>
)

object CommentaryCatalog {
    const val TYNDALE_ATTRIBUTION =
        "Tyndale Open Study Notes, Copyright © 2022 by Tyndale House Publishers, " +
            "licensed under CC BY-SA 4.0 (https://creativecommons.org/licenses/by-sa/4.0/). " +
            "Source: https://tyndaleopenresources.com/. Format converted to JSON by the " +
            "Free Use Bible API without wording changes."

    val WORKS: List<CommentaryWork> = listOf(
        CommentaryWork(
            id = "geneva",
            title = "Geneva Bible Notes",
            shortName = "Geneva Bible Notes",
            author = "Geneva translators",
            dates = "1560 / 1599",
            era = CommentaryEra.REFORMATION,
            about = "Reformation marginal notes from the 1560 and 1599 Geneva Bible.",
            license = "Public domain",
            sourceUrl = "https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Geneva",
            attribution = "Geneva Bible translation notes (1560, 1599), public domain."
        ),
        CommentaryWork(
            id = "lightfoot",
            title = "John Lightfoot's Commentary",
            shortName = "John Lightfoot",
            author = "John Lightfoot",
            dates = "1602–1675",
            era = CommentaryEra.PURITANS,
            about = "Notes on Matthew to John from the Talmud and Hebraica.",
            license = "Public domain",
            sourceUrl = "https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Lightfoot",
            attribution = "John Lightfoot, A Commentary on the New Testament from the Talmud " +
                "and Hebraica (English translation 1859), public domain."
        ),
        CommentaryWork(
            id = "matthew-henry",
            title = "Matthew Henry's Commentary",
            shortName = "Matthew Henry",
            author = "Matthew Henry",
            dates = "1662–1714",
            era = CommentaryEra.PURITANS,
            about = "Devotional exposition and practical observations on the whole Bible.",
            license = "Public domain",
            sourceUrl = "https://creativecommons.org/publicdomain/mark/1.0/",
            attribution = "Matthew Henry, Exposition of the Old and New Testaments " +
                "(1706–1710), public domain."
        ),
        CommentaryWork(
            id = "john-gill",
            title = "John Gill's Exposition of the Bible",
            shortName = "John Gill",
            author = "John Gill",
            dates = "1697–1771",
            era = CommentaryEra.PURITANS,
            about = "Verse-by-verse exposition of the whole Bible by an English Baptist scholar.",
            license = "Public domain",
            sourceUrl = "https://creativecommons.org/publicdomain/mark/1.0/",
            attribution = "John Gill, An Exposition of the Old and New Testaments " +
                "(1746–1763), public domain."
        ),
        CommentaryWork(
            id = "adam-clarke",
            title = "Adam Clarke's Commentary",
            shortName = "Adam Clarke",
            author = "Adam Clarke",
            dates = "c. 1762–1832",
            era = CommentaryEra.EIGHTEENTH_NINETEENTH,
            about = "Commentary and critical notes on the whole Bible by a Methodist scholar.",
            license = "Public domain",
            sourceUrl = "https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Clarke",
            attribution = "Adam Clarke, Commentary and Critical Notes on the Bible " +
                "(1810–1826), public domain."
        ),
        CommentaryWork(
            id = "jamieson-fausset-brown",
            title = "Jamieson–Fausset–Brown",
            shortName = "Jamieson–Fausset–Brown",
            author = "Jamieson, Fausset & Brown",
            dates = "1871",
            era = CommentaryEra.EIGHTEENTH_NINETEENTH,
            about = "Concise chapter and verse notes from three 19th-century commentators.",
            license = "Public domain",
            sourceUrl = "https://creativecommons.org/publicdomain/mark/1.0/",
            attribution = "Robert Jamieson, A. R. Fausset and David Brown, A Commentary on " +
                "the Old and New Testaments (1871), public domain."
        ),
        CommentaryWork(
            id = "keil-delitzsch",
            title = "Keil & Delitzsch Commentary on the Old Testament",
            shortName = "Keil & Delitzsch",
            author = "C. F. Keil & F. Delitzsch",
            dates = "c. 1861–1891",
            era = CommentaryEra.EIGHTEENTH_NINETEENTH,
            about = "Scholarly verse commentary on the Old Testament by Keil and Delitzsch.",
            license = "Public domain",
            sourceUrl = "https://creativecommons.org/publicdomain/mark/1.0/",
            attribution = "C. F. Keil and F. Delitzsch, Commentary on the Old Testament " +
                "(English translation, 19th century), public domain."
        ),
        CommentaryWork(
            id = "barnes",
            title = "Barnes' Notes on the New Testament",
            shortName = "Barnes' Notes",
            author = "Albert Barnes",
            dates = "1798–1870",
            era = CommentaryEra.EIGHTEENTH_NINETEENTH,
            about = "Explanatory and practical notes on the New Testament by Albert Barnes.",
            license = "Public domain",
            sourceUrl = "https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Barnes",
            attribution = "Albert Barnes, Notes, Explanatory and Practical, on the New " +
                "Testament (19th century), public domain."
        ),
        CommentaryWork(
            id = "scofield",
            title = "Scofield Reference Notes",
            shortName = "Scofield Reference Notes",
            author = "C. I. Scofield",
            dates = "1909 / 1917",
            era = CommentaryEra.MODERN,
            about = "Reference notes from the 1917 edition of the Scofield Reference Bible.",
            license = "Public domain",
            sourceUrl = "https://www.crosswire.org/sword/modules/ModInfo.jsp?modName=Scofield",
            attribution = "C. I. Scofield, Scofield Reference Notes (1917 edition), public domain."
        ),
        CommentaryWork(
            id = "tyndale",
            title = "Tyndale Open Study Notes",
            shortName = "Tyndale Open Study Notes",
            author = "Tyndale House Publishers",
            dates = "2022",
            era = CommentaryEra.MODERN,
            about = "Open-licensed study notes for every book of the Bible.",
            license = "CC BY-SA 4.0",
            sourceUrl = "https://tyndaleopenresources.com/",
            attribution = TYNDALE_ATTRIBUTION
        )
    )

    private val byId: Map<String, CommentaryWork> = WORKS.associateBy { it.id }

    fun work(id: String): CommentaryWork? = byId[id]

    fun shortName(id: String): String = byId[id]?.shortName ?: prettifyUnknown(id)

    fun displayWork(id: String): CommentaryWork =
        byId[id] ?: CommentaryWork(
            id = id,
            title = prettifyUnknown(id),
            shortName = prettifyUnknown(id),
            author = "Unknown author",
            dates = "",
            era = CommentaryEra.OTHER,
            about = "A commentary work in this library.",
            license = "See DATA-LICENSES.md",
            sourceUrl = "",
            attribution = ""
        )

    /** Groups the given work ids by era, in catalogue order, skipping empty eras. */
    fun groupedByEra(workIds: Collection<String>): List<CommentaryGroup> {
        val present = workIds.toSet()
        val known = WORKS.filter { it.id in present }
        val groups = mutableListOf<CommentaryGroup>()
        for (era in CommentaryEra.entries) {
            val works = if (era == CommentaryEra.OTHER) {
                present.filter { byId[it] == null }.sorted().map { displayWork(it) }
            } else {
                known.filter { it.era == era }
            }
            if (works.isNotEmpty()) groups += CommentaryGroup(era, works)
        }
        return groups
    }

    /** Stable preference order used when a verse has notes in several works. */
    fun preferenceOrder(): List<String> = listOf(
        "tyndale", "matthew-henry", "jamieson-fausset-brown", "geneva", "scofield",
        "john-gill", "adam-clarke", "keil-delitzsch", "barnes", "lightfoot"
    )

    private fun prettifyUnknown(id: String): String =
        id.split('-', '_').filter { it.isNotBlank() }.joinToString(" ") { word ->
            word.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
        }.ifBlank { id }
}
