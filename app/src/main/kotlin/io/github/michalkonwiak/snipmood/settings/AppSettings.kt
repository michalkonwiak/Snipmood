package io.github.michalkonwiak.snipmood.settings

import android.content.Context
import io.github.michalkonwiak.snipmood.core.PresetId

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

	private companion object {
		const val KEY_FIRST_RUN_SEEN = "first_run_seen"
		const val KEY_LAST_PRESET = "last_preset"
	}
}
