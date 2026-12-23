package dev.pocketrouter

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ENGLISH("en"),
    TURKISH("tr"),
    CHINESE("zh-CN");

    companion object {
        fun fromTag(tag: String?): AppLanguage = when {
            tag.isNullOrBlank() -> SYSTEM
            tag.lowercase(Locale.ROOT).startsWith("zh") -> CHINESE
            tag.lowercase(Locale.ROOT).startsWith("tr") -> TURKISH
            tag.lowercase(Locale.ROOT).startsWith("en") -> ENGLISH
            else -> SYSTEM
        }
    }
}

/**
 * Runtime locale manager backed by SharedPreferences and Android 13+ [LocaleManager].
 * Exposes Compose-observable [currentLanguage] so changing the language recomposes the UI immediately.
 */
object AppLocale {
    private const val PREFS_NAME = "pocket_router_locale"
    private const val KEY_LANGUAGE = "app_language"

    var currentLanguage by mutableStateOf(AppLanguage.SYSTEM)
        private set

    @Volatile
    private var testOverride: AppLanguage? = null

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storedTag = if (prefs.contains(KEY_LANGUAGE)) prefs.getString(KEY_LANGUAGE, "") else null
        val resolved = when {
            storedTag != null -> AppLanguage.fromTag(storedTag)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                val appLocales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
                val firstTag = if (appLocales != null && !appLocales.isEmpty) appLocales[0]?.language else null
                AppLanguage.fromTag(firstTag)
            }
            else -> AppLanguage.SYSTEM
        }
        currentLanguage = resolved
        if (resolved != AppLanguage.SYSTEM) {
            Locale.setDefault(locale())
        }
    }

    fun setLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.tag)
            .apply()
        currentLanguage = language
        if (language == AppLanguage.SYSTEM) {
            val systemLocale = runCatching { Resources.getSystem().configuration.locales[0] }.getOrNull()
            if (systemLocale != null) {
                Locale.setDefault(systemLocale)
            }
        } else {
            Locale.setDefault(locale())
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeList = if (language == AppLanguage.SYSTEM) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(language.tag)
            }
            context.getSystemService(LocaleManager::class.java)?.applicationLocales = localeList
        }
    }

    fun isTurkish(): Boolean = when (testOverride ?: currentLanguage) {
        AppLanguage.TURKISH -> true
        AppLanguage.ENGLISH, AppLanguage.CHINESE -> false
        AppLanguage.SYSTEM -> Locale.getDefault().language.equals("tr", ignoreCase = true)
    }

    fun isChinese(): Boolean = when (testOverride ?: currentLanguage) {
        AppLanguage.CHINESE -> true
        AppLanguage.ENGLISH, AppLanguage.TURKISH -> false
        AppLanguage.SYSTEM -> Locale.getDefault().language.equals("zh", ignoreCase = true)
    }

    fun locale(): Locale = when {
        isChinese() -> Locale.forLanguageTag("zh-CN")
        isTurkish() -> Locale.forLanguageTag("tr-TR")
        else -> Locale.US
    }

    fun applyContext(base: Context): Context {
        val prefs = base.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val language = AppLanguage.fromTag(prefs.getString(KEY_LANGUAGE, ""))
        if (language == AppLanguage.SYSTEM) return base
        val targetLocale = Locale.forLanguageTag(
            when (language) {
                AppLanguage.CHINESE -> "zh-CN"
                AppLanguage.TURKISH -> "tr-TR"
                else -> "en-US"
            }
        )
        Locale.setDefault(targetLocale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(targetLocale)
        config.setLocales(LocaleList(targetLocale))
        return base.createConfigurationContext(config)
    }

    fun overrideForTest(language: AppLanguage?) {
        testOverride = language
    }
}

internal fun loc(en: String, tr: String, zh: String): String = when {
    AppLocale.isChinese() -> zh
    AppLocale.isTurkish() -> tr
    else -> en
}
