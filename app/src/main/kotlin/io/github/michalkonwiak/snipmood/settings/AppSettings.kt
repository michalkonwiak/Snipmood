package io.github.michalkonwiak.snipmood.settings

import android.content.Context
import io.github.michalkonwiak.snipmood.core.PresetId

enum class Appearance { SYSTEM, LIGHT, DARK }

class AppSettings(context: Context) {
	private val preferences = context.getSharedPreferences("snipmood_settings", Context.MODE_PRIVATE)

	fun isFirstRunSeen(): Boolean = preferences.getBoolean(KEY_FIRST_RUN_SEEN, false)

	fun markFirstRunSeen() {
		preferences.edit().putBoolean(KEY_FIRST_RUN_SEEN, true).apply()
	}

	fun lastPreset(): PresetId = preferences.getString(KEY_LAST_PRESET, null)
		?.let { name -> PresetId.entries.firstOrNull { it.name == name } }
		?: PresetId.STORY_9_16

	fun setLastPreset(preset: PresetId) {
		preferences.edit().putString(KEY_LAST_PRESET, preset.name).apply()
	}

	fun appearance(): Appearance {
		val saved = preferences.getString(KEY_APPEARANCE, null)
		return Appearance.entries.firstOrNull { it.name == saved } ?: Appearance.SYSTEM
	}

	fun setAppearance(appearance: Appearance) {
		preferences.edit().putString(KEY_APPEARANCE, appearance.name).apply()
	}

	fun isHiddenInRecents(): Boolean = preferences.getBoolean(KEY_HIDE_IN_RECENTS, true)

	fun setHiddenInRecents(hidden: Boolean) {
		preferences.edit().putBoolean(KEY_HIDE_IN_RECENTS, hidden).apply()
	}

	private companion object {
		const val KEY_FIRST_RUN_SEEN = "first_run_seen"
		const val KEY_LAST_PRESET = "last_preset"
		const val KEY_APPEARANCE = "appearance"
		const val KEY_HIDE_IN_RECENTS = "hide_in_recents"
	}
}
