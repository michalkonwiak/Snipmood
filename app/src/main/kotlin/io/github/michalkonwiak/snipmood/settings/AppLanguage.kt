package io.github.michalkonwiak.snipmood.settings

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/** The interface language. [SYSTEM] follows the phone, which is the default. */
enum class AppLanguage(val tag: String?) {
	SYSTEM(null),
	ENGLISH("en"),
	POLISH("pl"),
	;

	companion object {
		fun of(tag: String?): AppLanguage {
			val language = tag?.let { Locale.forLanguageTag(it).language }
			return entries.firstOrNull { it.tag != null && it.tag == language } ?: SYSTEM
		}
	}
}

/**
 * Reads and changes the interface language. Android 13 and later keep the choice per app, so it also shows in the
 * phone's own settings and the system recreates the activity. Earlier versions have no per-app language, so the
 * choice is saved here and applied to each activity's context in [wrap].
 */
object Languages {
	private const val PREFERENCES = "snipmood_settings"
	private const val KEY_LANGUAGE = "language"

	fun current(context: Context): AppLanguage =
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
			AppLanguage.of(context.getSystemService(LocaleManager::class.java).applicationLocales.get(0)?.toLanguageTag())
		} else {
			AppLanguage.of(saved(context))
		}

	fun set(activity: Activity, language: AppLanguage) {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
			val locales = language.tag?.let { LocaleList.forLanguageTags(it) } ?: LocaleList.getEmptyLocaleList()
			activity.getSystemService(LocaleManager::class.java).applicationLocales = locales
		} else {
			if (language == current(activity)) return
			activity.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putString(KEY_LANGUAGE, language.tag).apply()
			activity.recreate()
		}
	}

	/** Gives [base] the chosen language on Android 12 and earlier. Later versions apply it themselves. */
	fun wrap(base: Context): Context {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
		return saved(base)?.let { localized(base, it) } ?: base
	}

	internal fun localized(base: Context, tag: String): Context {
		val configuration = Configuration(base.resources.configuration)
		configuration.setLocales(LocaleList(Locale.forLanguageTag(tag)))
		return base.createConfigurationContext(configuration)
	}

	private fun saved(context: Context): String? =
		context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getString(KEY_LANGUAGE, null)
}
