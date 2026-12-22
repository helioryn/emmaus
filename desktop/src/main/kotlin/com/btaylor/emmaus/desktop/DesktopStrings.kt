package com.btaylor.emmaus.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.LayoutDirection
import org.json.JSONObject
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Declared placeholder argument (`name`, type `string` or `int`) from localization/en.json. */
internal data class DesktopArg(val name: String, val type: String)

/** One string-table entry: either a plain [text] or a [plural] map keyed by CLDR quantity. */
internal data class DesktopString(
    val args: List<DesktopArg> = emptyList(),
    val text: String? = null,
    val plural: Map<String, String>? = null
)

internal data class DesktopLocaleOption(val id: String, val nativeName: String)

/**
 * Locale resolution for the desktop app. Order: `EMMAUS_LOCALE` QA override
 * (supports the `en-XA` pseudo-locale), then the stored `locale` setting
 * (`system` follows the OS locale), then the OS locale, then English.
 *
 * Locale ids are the shared BCP 47 tags from `localization/<locale>.json`:
 * `en`, `es`, `pt-BR`, `fr`, `de`. Any regional OS locale maps by language
 * (`pt-PT` -> `pt-BR`, `es-MX` -> `es`); unsupported languages fall back to
 * English.
 */
internal object DesktopLocales {
    const val SYSTEM = "system"
    const val EN = "en"
    const val ES = "es"
    const val PT_BR = "pt-BR"
    const val FR = "fr"
    const val DE = "de"
    const val PSEUDO = "en-XA"

    val translated = listOf(EN, ES, PT_BR, FR, DE)

    /** First-wave languages in the selector; native names are never translated. */
    val options: List<DesktopLocaleOption> = listOf(
        DesktopLocaleOption(SYSTEM, ""),
        DesktopLocaleOption(EN, "English"),
        DesktopLocaleOption(ES, "Español"),
        DesktopLocaleOption(PT_BR, "Português (Brasil)"),
        DesktopLocaleOption(FR, "Français"),
        DesktopLocaleOption(DE, "Deutsch")
    )

    const val PSEUDO_NAME = "Pseudo-locale (en-XA)"

    fun nativeName(id: String): String = when (id) {
        PSEUDO -> PSEUDO_NAME
        SYSTEM -> ""
        else -> options.firstOrNull { it.id == id }?.nativeName ?: id
    }

    /** Visible label for a selector option: native language names, System translated. */
    fun optionLabel(id: String, strings: DesktopStringsState): String =
        if (id == SYSTEM) {
            strings.text(DesktopStringKeys.desktop_settings_language_system)
        } else {
            nativeName(id)
        }

    /** Canonicalises a stored/explicit locale id; null when unknown. */
    fun canonical(raw: String?): String? {
        val clean = raw?.trim()?.replace('_', '-')?.lowercase(Locale.ROOT) ?: return null
        if (clean.isEmpty() || clean == "system") return SYSTEM
        if (clean == "en-xa") return PSEUDO
        return when (clean.substringBefore('-')) {
            "en" -> EN
            "es" -> ES
            "pt" -> PT_BR
            "fr" -> FR
            "de" -> DE
            else -> null
        }
    }

    /** Maps an OS locale (`es-MX`, `pt-PT`, `de-AT`) to the best supported locale. */
    fun matchOsLocale(osLocale: String?): String {
        val clean = osLocale?.trim()?.replace('_', '-')?.lowercase(Locale.ROOT).orEmpty()
        if (clean.isEmpty()) return EN
        return when (clean.substringBefore('-')) {
            "es" -> ES
            "pt" -> PT_BR
            "fr" -> FR
            "de" -> DE
            "en" -> EN
            else -> EN
        }
    }

    fun resolve(setting: String?, osLocale: String?, envLocale: String? = null): String {
        val env = canonical(envLocale)
        if (env != null && env != SYSTEM) return env
        val chosen = canonical(setting)
        return when (chosen) {
            null, SYSTEM -> matchOsLocale(osLocale)
            else -> chosen
        }
    }
}

private const val PSEUDO_FROM = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
private const val PSEUDO_TO = "ÅƁÇÐÉƑĜĤÎĴĶĿḾÑÖÞǪŔŠŢÛṼŴẊÝŽåƀçðéƒĝĥîĵķŀḿñöþǫŕšţûṽŵẋýž"
private val PSEUDO_MAP: Map<Char, Char> = PSEUDO_FROM.zip(PSEUDO_TO).toMap()
private val PLACEHOLDER = Regex("\\{([a-zA-Z][a-zA-Z0-9_]*)\\}")

/** Same transform as the Android exporter's `--pseudo en-XA`: accents literal segments, wraps in [ ]. */
internal fun pseudoText(value: String): String {
    val out = StringBuilder("[")
    var pos = 0
    for (match in PLACEHOLDER.findAll(value)) {
        for (i in pos until match.range.first) out.append(PSEUDO_MAP[value[i]] ?: value[i])
        out.append(match.value)
        pos = match.range.last + 1
    }
    for (i in pos until value.length) out.append(PSEUDO_MAP[value[i]] ?: value[i])
    out.append("]")
    return out.toString()
}

/** CLDR cardinal plural categories for the first-wave languages. */
internal object DesktopPluralRules {
    fun quantity(language: String, count: Int): String {
        val n = kotlin.math.abs(count)
        return when (language.lowercase(Locale.ROOT)) {
            // French and Portuguese treat 0 as singular ("0 jour", "0 dia").
            "fr", "pt" -> if (n == 0 || n == 1) "one" else "other"
            // English, Spanish and German use singular only for 1.
            else -> if (n == 1) "one" else "other"
        }
    }
}

/**
 * Immutable resolved string state. Pure enough to unit-test without Compose:
 * every lookup falls back per key to the compiled-in English table, formats
 * declared `{name}` placeholders with locale-aware numbers, selects plurals
 * with [DesktopPluralRules], and applies the `en-XA` pseudo-locale on demand.
 */
internal class DesktopStringsState(
    val requested: String,
    val locale: String,
    val pseudo: Boolean,
    private val table: Map<String, DesktopString>,
    private val english: Map<String, DesktopString> = DesktopStringsGenerated.english
) {
    val javaLocale: Locale = if (pseudo) Locale.ENGLISH else Locale.forLanguageTag(locale)
    val language: String = locale.substringBefore('-').lowercase(Locale.ROOT)
    val layoutDirection: LayoutDirection =
        if (language in RTL_LANGUAGES) LayoutDirection.Rtl else LayoutDirection.Ltr
    val isEnglish: Boolean get() = locale == DesktopLocales.EN && !pseudo

    /** True when the key has a translation or an English default. */
    fun has(key: String): Boolean = key in table || key in english

    fun text(key: String, vararg args: Any?): String {
        val entry = localEntry(key) ?: english[key] ?: return key
        val raw = entry.text ?: entry.plural?.get("other") ?: return key
        val template = if (pseudo) pseudoText(raw) else raw
        return format(template, entry.args, args.toList())
    }

    fun plural(key: String, count: Int, vararg args: Any?): String {
        val local = localEntry(key)
        val entry: DesktopString
        val quantity: String
        if (local != null && !local.plural.isNullOrEmpty()) {
            entry = local
            quantity = DesktopPluralRules.quantity(language, count)
        } else {
            entry = english[key] ?: return key
            quantity = DesktopPluralRules.quantity(DesktopLocales.EN, count)
        }
        val forms = entry.plural ?: return text(key, count, *args)
        val raw = forms[quantity]
            ?: forms["other"]
            ?: english[key]?.plural?.get(quantity)
            ?: english[key]?.plural?.get("other")
            ?: return key
        val template = if (pseudo) pseudoText(raw) else raw
        return format(template, entry.args, listOf(count) + args.toList())
    }

    private fun localEntry(key: String): DesktopString? {
        if (pseudo) return null
        val entry = table[key] ?: return null
        val valid = if (entry.plural == null) !entry.text.isNullOrEmpty() else entry.plural.isNotEmpty()
        return if (valid) entry else null
    }

    private fun format(template: String, declared: List<DesktopArg>, values: List<Any?>): String {
        if (declared.isEmpty() || values.isEmpty()) return template
        val byName = HashMap<String, Any?>()
        declared.forEachIndexed { index, arg ->
            if (index < values.size) byName[arg.name] = values[index]
        }
        val types = declared.associate { it.name to it.type }
        val out = StringBuilder()
        var pos = 0
        for (match in PLACEHOLDER.findAll(template)) {
            out.append(template, pos, match.range.first)
            val name = match.groupValues[1]
            val value = byName[name]
            val type = types[name]
            if (type != null && value != null) {
                out.append(formatValue(type, value))
            } else {
                out.append(match.value)
            }
            pos = match.range.last + 1
        }
        out.append(template, pos, template.length)
        return out.toString()
    }

    private fun formatValue(type: String, value: Any): String = when (type) {
        "int" -> when (value) {
            is Int -> formatNumber(value.toLong())
            is Long -> formatNumber(value)
            is Short -> formatNumber(value.toLong())
            is Byte -> formatNumber(value.toLong())
            is Number -> formatNumber(value.toLong())
            else -> value.toString().toLongOrNull()?.let { formatNumber(it) } ?: value.toString()
        }
        else -> value.toString()
    }

    fun formatNumber(value: Long): String = NumberFormat.getIntegerInstance(javaLocale).format(value)

    fun formatNumber(value: Int): String = formatNumber(value.toLong())

    fun formatDecimal(value: Double, fractionDigits: Int = 1): String {
        val digits = fractionDigits.coerceIn(0, 6)
        val pattern = if (digits == 0) "0" else "0." + "0".repeat(digits)
        val format = DecimalFormat(pattern, DecimalFormatSymbols(javaLocale))
        // Match the previous String.format("%.1f") HALF_UP rounding, not DecimalFormat's default HALF_EVEN.
        format.roundingMode = RoundingMode.HALF_UP
        return format.format(value)
    }

    fun megabytes(bytes: Long, fractionDigits: Int = 1): String =
        formatDecimal(bytes / 1048576.0, fractionDigits) + " MB"

    fun percent(fraction: Float, fractionDigits: Int = 1): String =
        formatDecimal(fraction.toDouble() * 100.0, fractionDigits) + "%"

    fun formatDate(
        instant: Instant,
        pattern: String = "EEE d MMM yyyy",
        zone: ZoneId = ZoneId.systemDefault()
    ): String = DateTimeFormatter.ofPattern(pattern, javaLocale).withZone(zone).format(instant)

    companion object {
        private val RTL_LANGUAGES = setOf("ar", "he", "fa", "ur")

        val english: DesktopStringsState = DesktopStringsState(
            requested = DesktopLocales.EN,
            locale = DesktopLocales.EN,
            pseudo = false,
            table = emptyMap()
        )

        fun load(
            locale: String,
            requested: String = locale,
            loader: ClassLoader? = DesktopStringsState::class.java.classLoader
        ): DesktopStringsState {
            if (locale == DesktopLocales.PSEUDO) {
                return DesktopStringsState(requested, locale, true, emptyMap())
            }
            val table = loadLocaleTable(locale, loader)
            return DesktopStringsState(requested, locale, false, table)
        }

        fun loadFromJson(locale: String, json: String, requested: String = locale): DesktopStringsState {
            val table = parseLocaleTable(locale, json) ?: emptyMap()
            return DesktopStringsState(
                requested = requested,
                locale = locale,
                pseudo = locale == DesktopLocales.PSEUDO,
                table = table
            )
        }

        fun loadLocaleTable(locale: String, loader: ClassLoader?): Map<String, DesktopString> {
            if (locale == DesktopLocales.EN) return emptyMap()
            val stream = loader?.getResourceAsStream("i18n/$locale.json") ?: return emptyMap()
            val text = runCatching {
                stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull() ?: return emptyMap()
            return parseLocaleTable(locale, text) ?: emptyMap()
        }

        fun parseLocaleTable(locale: String, json: String): Map<String, DesktopString>? {
            return runCatching {
                val root = JSONObject(json)
                if (root.optInt("schema", -1) != 1) return@runCatching null
                if (root.optString("locale") != locale) return@runCatching null
                val strings = root.optJSONObject("strings") ?: return@runCatching null
                val result = HashMap<String, DesktopString>()
                for (key in strings.keys()) {
                    val entry = strings.optJSONObject(key) ?: continue
                    val args = mutableListOf<DesktopArg>()
                    val rawArgs = entry.optJSONArray("args")
                    if (rawArgs != null) {
                        for (i in 0 until rawArgs.length()) {
                            val arg = rawArgs.optJSONObject(i) ?: continue
                            val name = arg.optString("name")
                            val type = arg.optString("type")
                            if (name.isNotEmpty() && (type == "string" || type == "int")) {
                                args += DesktopArg(name, type)
                            }
                        }
                    }
                    val text = if (entry.has("text")) entry.optString("text") else null
                    val pluralJson = entry.optJSONObject("plural")
                    val plural = pluralJson?.let { forms ->
                        val map = LinkedHashMap<String, String>()
                        for (quantity in listOf("zero", "one", "two", "few", "many", "other")) {
                            if (forms.has(quantity)) map[quantity] = forms.optString(quantity)
                        }
                        map
                    }
                    if (text != null) {
                        result[key] = DesktopString(args = args, text = text)
                    } else if (plural != null && plural.isNotEmpty()) {
                        result[key] = DesktopString(args = args, plural = plural)
                    }
                }
                result
            }.getOrNull()
        }
    }
}

/**
 * Live string access for Compose screens. [state] is a Compose snapshot state,
 * so changing the language in Settings recomposes every screen and the menu
 * bar immediately (no restart) — and tests can install a pure state.
 */
internal object DesktopStrings {
    var state: DesktopStringsState by mutableStateOf(DesktopStringsState.english)
        private set

    val javaLocale: Locale get() = state.javaLocale
    val layoutDirection: LayoutDirection get() = state.layoutDirection
    val locale: String get() = state.locale
    val requested: String get() = state.requested

    fun text(key: String, vararg args: Any?): String = state.text(key, *args)

    fun plural(key: String, count: Int, vararg args: Any?): String = state.plural(key, count, *args)

    fun formatNumber(value: Long): String = state.formatNumber(value)

    fun formatNumber(value: Int): String = state.formatNumber(value)

    fun formatDecimal(value: Double, fractionDigits: Int = 1): String =
        state.formatDecimal(value, fractionDigits)

    fun megabytes(bytes: Long, fractionDigits: Int = 1): String =
        state.megabytes(bytes, fractionDigits)

    fun percent(fraction: Float): String = state.percent(fraction)

    fun formatDate(
        instant: Instant,
        pattern: String = "EEE d MMM yyyy",
        zone: ZoneId = ZoneId.systemDefault()
    ): String = state.formatDate(instant, pattern, zone)

    /** Applies the stored setting (with the `EMMAUS_LOCALE` QA override) to the live UI. */
    fun applyStored(
        store: DesktopUserStore,
        osLocale: String = Locale.getDefault().toLanguageTag(),
        envLocale: String? = System.getenv("EMMAUS_LOCALE")
    ) {
        apply(DesktopSettings.loadLocale(store), osLocale, envLocale)
    }

    fun apply(
        setting: String?,
        osLocale: String = Locale.getDefault().toLanguageTag(),
        envLocale: String? = System.getenv("EMMAUS_LOCALE")
    ) {
        val resolved = DesktopLocales.resolve(setting, osLocale, envLocale)
        val canonicalSetting = DesktopLocales.canonical(setting) ?: DesktopLocales.SYSTEM
        state = DesktopStringsState.load(resolved, requested = canonicalSetting)
    }

    /** Test/QA hook: install an explicit resolved state. */
    internal fun install(newState: DesktopStringsState) {
        state = newState
    }

    internal fun reset() {
        state = DesktopStringsState.english
    }
}
