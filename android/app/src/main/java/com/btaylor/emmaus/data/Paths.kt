package com.btaylor.emmaus.data

/** One stop on a guided path. */
data class PathStop(
    val book: Int,
    val chapter: Int,
    val verse: Int? = null,
    val prompt: String = ""
)

/** A short curated reading path with a clear theme. */
data class GuidedPath(
    val id: String,
    val title: String,
    val subtitle: String,
    val intro: String,
    val stops: List<PathStop>,
    val completionTitle: String,
    val completionLine: String
)

/**
 * Curated paths, kept free of platform views so macOS, Android and the desktop
 * preview share the same stops and wording.
 */
object GuidedPaths {
    val all: List<GuidedPath> = listOf(
        GuidedPath(
            id = "emmaus-road",
            title = "The Emmaus Road",
            subtitle = "Luke 24 · Walking with the risen Christ",
            intro = "Two travellers meet a stranger on the road and find their hearts burning as he opens the Scriptures.",
            stops = listOf(
                PathStop(42, 24, 13, "The road and the stranger"),
                PathStop(42, 24, 17, "He opens the Scriptures"),
                PathStop(42, 24, 25, "Slow of heart to believe"),
                PathStop(42, 24, 27, "Moses and all the prophets"),
                PathStop(42, 24, 30, "He breaks the bread"),
                PathStop(42, 24, 32, "Their eyes were opened"),
                PathStop(42, 24, 33, "Back to Jerusalem")
            ),
            completionTitle = "Road Walker",
            completionLine = "You walked the Emmaus road."
        ),
        GuidedPath(
            id = "anxious-days",
            title = "Psalms for Anxious Days",
            subtitle = "Eight quiet places to breathe",
            intro = "A slow walk through the Psalms for days when the heart is heavy or the mind will not settle.",
            stops = listOf(
                PathStop(19, 23, 1, "The Lord is my shepherd"),
                PathStop(19, 4, 8, "Lie down in peace"),
                PathStop(19, 27, 1, "The Lord is my light"),
                PathStop(19, 34, 4, "He heard me"),
                PathStop(19, 42, 11, "Hope in God"),
                PathStop(19, 46, 1, "A present help in trouble"),
                PathStop(19, 55, 22, "Cast your burden"),
                PathStop(19, 94, 19, "When anxiety is great within me"),
                PathStop(19, 121, 1, "I lift my eyes")
            ),
            completionTitle = "Quiet Heart",
            completionLine = "You made room for peace."
        ),
        GuidedPath(
            id = "sermon-mount",
            title = "The Sermon on the Mount",
            subtitle = "Matthew 5–7 · The way of the kingdom",
            intro = "Jesus sits down on the mountain and describes a life turned toward God and neighbour.",
            stops = listOf(
                PathStop(40, 5, 3, "Blessed are the poor in spirit"),
                PathStop(40, 5, 13, "Salt and light"),
                PathStop(40, 5, 43, "Love your enemies"),
                PathStop(40, 6, 9, "How to pray"),
                PathStop(40, 6, 25, "Do not be anxious"),
                PathStop(40, 7, 7, "Ask, seek, knock"),
                PathStop(40, 7, 24, "The house on the rock")
            ),
            completionTitle = "Mountain Listener",
            completionLine = "You sat with the Sermon on the Mount."
        ),
        GuidedPath(
            id = "heroes-of-faith",
            title = "Heroes of Faith",
            subtitle = "Hebrews 11 · Faith that acted",
            intro = "A roll call of people who trusted God before they could see the end of the story.",
            stops = listOf(
                PathStop(58, 11, 1, "What faith is"),
                PathStop(58, 11, 4, "Abel offered"),
                PathStop(58, 11, 8, "Abraham went out"),
                PathStop(58, 11, 17, "Abraham offered Isaac"),
                PathStop(58, 11, 24, "Moses chose"),
                PathStop(58, 11, 30, "The walls fell"),
                PathStop(58, 11, 39, "Commended by faith")
            ),
            completionTitle = "Faith Walker",
            completionLine = "You walked with the heroes of faith."
        ),
        GuidedPath(
            id = "i-am",
            title = "The I AM Statements",
            subtitle = "John · Seven windows into Jesus",
            intro = "Seven times in John's Gospel Jesus says 'I am' and shows what he gives.",
            stops = listOf(
                PathStop(43, 6, 35, "The bread of life"),
                PathStop(43, 8, 12, "The light of the world"),
                PathStop(43, 10, 9, "The door"),
                PathStop(43, 10, 11, "The good shepherd"),
                PathStop(43, 11, 25, "The resurrection and the life"),
                PathStop(43, 14, 6, "The way, the truth and the life"),
                PathStop(43, 15, 1, "The true vine")
            ),
            completionTitle = "Seven Windows",
            completionLine = "You looked through all seven I AM windows."
        ),
        GuidedPath(
            id = "romans-road",
            title = "Romans: The Heart of the Gospel",
            subtitle = "Romans 1–12 · From need to new life",
            intro = "Paul lays out the problem, the gift and the shape of a life lived in response.",
            stops = listOf(
                PathStop(45, 1, 16, "Not ashamed"),
                PathStop(45, 3, 23, "All have sinned"),
                PathStop(45, 5, 8, "God shows his love"),
                PathStop(45, 6, 23, "The free gift"),
                PathStop(45, 8, 1, "No condemnation"),
                PathStop(45, 8, 28, "All things work together"),
                PathStop(45, 10, 9, "Confess and believe"),
                PathStop(45, 12, 1, "Living sacrifice")
            ),
            completionTitle = "Gospel Traveller",
            completionLine = "You walked through Romans."
        )
    )

    fun path(id: String): GuidedPath? = all.firstOrNull { it.id == id }
}
