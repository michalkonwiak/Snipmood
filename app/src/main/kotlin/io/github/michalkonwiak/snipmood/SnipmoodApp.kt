package io.github.michalkonwiak.snipmood

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.ui.diagnosticCode
import io.github.michalkonwiak.snipmood.ui.messageRes

@Composable
fun SnipmoodApp(state: HomeState, onPickScreenshot: () -> Unit, onResume: () -> Unit, onClose: () -> Unit) {
	MaterialTheme {
		Surface(Modifier.fillMaxSize()) {
			Column(
				modifier = Modifier.fillMaxSize().padding(24.dp),
				verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
				horizontalAlignment = Alignment.CenterHorizontally,
			) {
				Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
				when (state) {
					HomeState.Starting -> CircularProgressIndicator()
					is HomeState.Idle -> if (state.resumable != null) {
						OutlinedButton(onClick = onResume) { Text(stringResource(R.string.continue_editing)) }
					}
					HomeState.Importing -> CircularProgressIndicator()
					is HomeState.Editing -> Image(
						bitmap = state.preview.asImageBitmap(),
						contentDescription = stringResource(R.string.imported_screenshot),
						contentScale = ContentScale.Fit,
						modifier = Modifier.weight(1f, fill = false),
					)
					is HomeState.Failed -> Text(
						stringResource(R.string.failure_with_code, stringResource(state.reason.messageRes()), state.reason.diagnosticCode()),
						textAlign = TextAlign.Center,
					)
				}
				if (state is HomeState.Editing) {
					OutlinedButton(onClick = onClose) { Text(stringResource(R.string.close_screenshot)) }
				}
				Button(onClick = onPickScreenshot, enabled = state != HomeState.Importing && state != HomeState.Starting) {
					Text(stringResource(R.string.pick_screenshot))
				}
				Text(stringResource(R.string.share_hint), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
			}
		}
	}
}
