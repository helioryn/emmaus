package com.btaylor.emmaus.audio

/**
 * Android gives voices machine names such as `en-us-x-sfg#male_1-local`. There is
 * no gender API, so the only honest signal is the name itself. When it says
 * nothing, the menu falls back to the voice's name rather than guessing.
 */
object VoiceNaming {
    fun gender(name: String): String? {
        val n = name.lowercase()
        return when {
            "female" in n -> "Female"
            "male" in n -> "Male"
            else -> null
        }
    }

    /** A readable label, numbering voices that would otherwise read the same. */
    fun labels(names: List<String>): List<String> {
        val counts = mutableMapOf<String, Int>()
        return names.map { name ->
            val base = gender(name)?.let { "$it voice" }
                ?: name.removeSuffix("-local").replace("#", " · ")
            val seen = (counts[base] ?: 0) + 1
            counts[base] = seen
            if (seen == 1) base else "$base $seen"
        }
    }
}
