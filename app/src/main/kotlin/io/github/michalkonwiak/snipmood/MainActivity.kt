package io.github.michalkonwiak.snipmood

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.michalkonwiak.snipmood.log.LogEvent
import io.github.michalkonwiak.snipmood.log.SafeLog

class MainActivity : ComponentActivity() {
	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		SafeLog.info(LogEvent.APP_STARTED)
		setContent {
			MaterialTheme {
				Surface(Modifier.fillMaxSize()) {
					Box(contentAlignment = Alignment.Center) {
						Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
					}
				}
			}
		}
	}
}
