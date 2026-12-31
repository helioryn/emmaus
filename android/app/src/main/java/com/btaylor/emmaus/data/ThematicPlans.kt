package com.btaylor.emmaus.data

/** One day of a thematic plan: readings plus what to notice and carry into the day. */
data class ThematicDay(
    val focus: String,
    val readings: List<ReadingLocation>,
    val prompt: String
)

/**
 * Built-in thematic/application plans. Prompts are original to Emmaus and
 * point at what the passage says and how it lands in ordinary life; no
 * devotional text is copied from any published source.
 */
object ThematicPlans {
    private fun d(focus: String, prompt: String, vararg readings: Pair<Int, Int>) =
        ThematicDay(focus, readings.map { ReadingLocation(it.first, it.second) }, prompt)

    val plans: Map<String, List<ThematicDay>> = mapOf(
        "theme-anxiety" to listOf(
            d("God hears", "Name the worry out loud in prayer, the way the psalm does, instead of rehearsing it silently.", 19 to 13, 19 to 42),
            d("Do not be anxious", "Pick one thing you keep gripping and practice handing it over today.", 40 to 6),
            d("Peace that guards", "Swap one round of scrolling for prayer with thanksgiving.", 50 to 4),
            d("Cast your cares", "Tell a trusted person one burden instead of carrying it alone.", 60 to 5, 19 to 55),
            d("God is near", "When fear spikes, slow down and remember who is in the room.", 23 to 41, 5 to 31),
            d("Be still", "Sit quietly for five minutes. No fixing, no planning.", 19 to 46, 19 to 62),
            d("Jesus calms storms", "What storm are you treating as bigger than Jesus?", 41 to 4, 19 to 107)
        ),
        "theme-forgiveness" to listOf(
            d("Forgiven people forgive", "Where are you collecting a debt God already cancelled for you?", 40 to 18),
            d("Joseph forgives", "What would it cost you to bless instead of punish?", 1 to 45, 1 to 50),
            d("The prodigal father", "Who needs you to run toward them, not wait for an apology?", 42 to 15),
            d("Bless your enemies", "Pray by name for one person who has wronged you.", 42 to 6, 45 to 12),
            d("Confession frees", "Confess one hidden thing to God, and to a person if needed.", 19 to 32, 62 to 1),
            d("Reconcile quickly", "Send the message you have been avoiding.", 40 to 5, 49 to 4),
            d("Forgive as forgiven", "Let the size of God's mercy set the size of yours today.", 51 to 3, 19 to 103)
        ),
        "theme-money" to listOf(
            d("Money is a tool", "Check one account and ask what it says about your trust.", 40 to 6, 54 to 6),
            d("The rich fool", "What are you storing up that cannot follow you?", 42 to 12),
            d("Generosity loosens grip", "Give something away today on purpose, quietly.", 47 to 9, 44 to 20),
            d("Contentment learned", "List three things you already have that money did not buy.", 50 to 4, 58 to 13),
            d("Honest work, honest weights", "Is there a corner you cut that needs straightening?", 20 to 11, 20 to 16),
            d("Care for the poor", "Notice one person in need and meet a concrete need.", 20 to 19, 59 to 2),
            d("Treasure in heaven", "Spend time or money today on something that outlasts you.", 40 to 6, 19 to 49)
        ),
        "theme-marriage-family" to listOf(
            d("One flesh", "Treat your spouse as your own body today, not an opponent.", 1 to 2, 49 to 5),
            d("Love that lays down", "Do one unseen act of service at home.", 49 to 5, 43 to 13),
            d("Words that build", "Replace one criticism with a specific encouragement.", 49 to 4, 20 to 15),
            d("Patience at home", "Slow your reply. Listen twice as long as you speak.", 59 to 1, 51 to 3),
            d("Raising children", "Teach one true thing in an ordinary moment today.", 5 to 6, 19 to 127),
            d("Honor your parents", "Call, thank, or forgive a parent today.", 2 to 20, 49 to 6),
            d("A house on rock", "What is your home actually built on this week?", 40 to 7, 19 to 101)
        ),
        "theme-work" to listOf(
            d("Work as worship", "Do today's plainest task as an offering, not a performance.", 51 to 3, 1 to 2),
            d("Diligence without panic", "Work steadily; leave the outcome where it belongs.", 20 to 6, 19 to 127),
            d("Rest is commanded", "Stop working at a set time and trust God with the rest.", 2 to 20, 40 to 11),
            d("Integrity when unseen", "Refuse one shortcut nobody would catch.", 20 to 10, 20 to 11),
            d("Serving people, not ego", "Help a coworker succeed at your own expense of credit.", 41 to 10, 50 to 2),
            d("When work is hard", "Bring the unfairness to God before bringing it to everyone else.", 19 to 73, 21 to 3),
            d("Fruit that lasts", "Ask what your work is building that will still matter.", 43 to 15, 19 to 90)
        ),
        "theme-grief" to listOf(
            d("God keeps tears", "Let yourself grieve honestly; God is not embarrassed by it.", 19 to 56, 19 to 34),
            d("Jesus wept", "Bring your loss to Jesus as it is, not tidied up.", 43 to 11),
            d("Hope in the valley", "Walk, do not camp. Name one next small step.", 19 to 23, 19 to 42),
            d("Lament is prayer", "Pray the complaint instead of swallowing it.", 25 to 3, 19 to 13),
            d("Comfort received, comfort given", "Accept help today; offer it when you can.", 47 to 1),
            d("Death is not the end", "Let resurrection, not the grave, have the last word today.", 46 to 15, 52 to 4),
            d("All things new", "Picture the ending God promised and rest in it.", 66 to 21, 66 to 22)
        ),
        "theme-prayer" to listOf(
            d("The Lord's prayer", "Pray it slowly, one line at a time, meaning each.", 40 to 6),
            d("Pray in secret", "Find a hidden place and be honest there.", 40 to 6, 19 to 139),
            d("Persist", "Ask again for the thing you gave up asking for.", 42 to 18, 42 to 11),
            d("Pray Scripture back", "Turn one verse from today into your own prayer.", 19 to 19, 19 to 119),
            d("Intercede for others", "Pray by name for three people who cannot repay you.", 54 to 2, 49 to 6),
            d("When words fail", "Sit in silence and let the Spirit carry it.", 45 to 8, 19 to 62),
            d("Thanksgiving first", "Thank God for five specific things before asking for one.", 52 to 5, 19 to 100)
        ),
        "theme-following-jesus" to listOf(
            d("Come and see", "Follow first; understanding grows on the road.", 43 to 1, 41 to 1),
            d("Count the cost", "What is following Jesus asking you to release?", 42 to 14, 41 to 8),
            d("Deny yourself", "Choose someone else's good over your comfort once today.", 40 to 16, 50 to 2),
            d("Abide", "Stay close instead of striving. Read slowly, pray honestly.", 43 to 15),
            d("Love your neighbor", "Do a concrete kindness for a literal neighbor.", 42 to 10, 43 to 13),
            d("Make disciples", "Share one true thing about Jesus with one person.", 40 to 28, 44 to 1),
            d("Endure to the end", "Keep going. Faithfulness over feelings.", 58 to 12, 66 to 2)
        )
    )

    val definitions: List<PlanDefinition> = listOf(
        PlanDefinition("theme-anxiety", "When You're Anxious", "Seven days of Scripture for a worried heart", 7, 1..66),
        PlanDefinition("theme-forgiveness", "Learning to Forgive", "Mercy received, mercy given", 7, 1..66),
        PlanDefinition("theme-money", "Money and the Heart", "What your spending says about your trust", 7, 1..66),
        PlanDefinition("theme-marriage-family", "Marriage & Family", "Love at home, in ordinary moments", 7, 1..66),
        PlanDefinition("theme-work", "Work That Matters", "Diligence, rest, and integrity", 7, 1..66),
        PlanDefinition("theme-grief", "Walking Through Grief", "Lament, hope, and the God who keeps tears", 7, 1..66),
        PlanDefinition("theme-prayer", "Learning to Pray", "Seven days of honest prayer", 7, 1..66),
        PlanDefinition("theme-following-jesus", "Following Jesus", "The cost and the joy of discipleship", 7, 1..66)
    )
}
