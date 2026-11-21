package io.github.michalkonwiak.snipmood.settings

import android.content.Context

class FirstRunStore(context: Context) {
	private val preferences = context.getSharedPreferences("snipmood_settings", Context.MODE_PRIVATE)

	fun isSeen(): Boolean = preferences.getBoolean(KEY_SEEN, false)

	fun markSeen() {
		preferences.edit().putBoolean(KEY_SEEN, true).apply()
	}

	private companion object {
		const val KEY_SEEN = "first_run_seen"
	}
}
