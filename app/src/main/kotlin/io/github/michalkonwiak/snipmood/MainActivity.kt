package io.github.michalkonwiak.snipmood

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import io.github.michalkonwiak.snipmood.log.LogEvent
import io.github.michalkonwiak.snipmood.log.SafeLog

class MainActivity : ComponentActivity() {
	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		SafeLog.info(LogEvent.APP_STARTED)
		android.util.Log.d("probe", "probe")
		setContent { SnipmoodApp() }
	}
}
