package app.materialclock

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

/**
 * An in-app language override, for trying translations without changing the phone's language.
 *
 * It is a hidden setting (hold "Settings" in the top menu for five seconds). The choice is kept in
 * plain SharedPreferences because it has to be read synchronously in `attachBaseContext`, before
 * anything is drawn. Each activity wraps its base context with [wrap]; [Locale.setDefault] is moved
 * too, so dates, plurals and city names follow the same language as the strings do.
 *
 * It covers the screens. Notifications and the alarm service run on the application context and keep
 * the phone's language.
 */
object AppLanguage {
    private const val FILE = "app_language"
    private const val KEY = "tag"

    /** The language the phone is really set to, captured before any override is applied. */
    private val systemLocale: Locale = Locale.getDefault()

    /** One entry per `values-*` folder. Add a tag here when a language is added. */
    val tags: List<String> = listOf(
        "af",
        "am",
        "ar",
        "as",
        "az",
        "be",
        "bg",
        "bn",
        "bs",
        "ca",
        "cs",
        "da",
        "de",
        "el",
        "en",
        "es",
        "et",
        "eu",
        "fa",
        "fi",
        "fr",
        "gl",
        "gu",
        "he",
        "hi",
        "hr",
        "hu",
        "hy",
        "id",
        "is",
        "it",
        "ja",
        "ka",
        "kk",
        "km",
        "kn",
        "ko",
        "ky",
        "lo",
        "lt",
        "lv",
        "mk",
        "ml",
        "mn",
        "mr",
        "ms",
        "my",
        "nb",
        "ne",
        "nl",
        "or",
        "pa",
        "pl",
        "pt-BR",
        "pt-PT",
        "ro",
        "ru",
        "si",
        "sk",
        "sl",
        "sq",
        "sr",
        "sr-Latn",
        "sv",
        "sw",
        "ta",
        "te",
        "th",
        "tl",
        "tr",
        "uk",
        "ur",
        "uz",
        "vi",
        "zh-CN",
        "zh-HK",
        "zh-TW",
        "zu",
    )

    /** The saved tag, or an empty string for "follow the phone". */
    fun saved(context: Context): String =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()

    fun save(context: Context, tag: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, tag).apply()
    }

    fun wrap(base: Context): Context {
        val tag = saved(base)
        if (tag.isEmpty()) {
            Locale.setDefault(systemLocale)
            return base
        }
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }

    /** A language's name in that language: "Tiếng Việt", "日本語", "Português (Brasil)". */
    fun nameOf(tag: String): String {
        val locale = Locale.forLanguageTag(tag)
        return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
    }
}
