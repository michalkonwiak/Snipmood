package io.github.michalkonwiak.snipmood

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val firstRunPoints = listOf(
	R.string.first_run_local,
	R.string.first_run_cover,
	R.string.first_run_check,
	R.string.first_run_consent,
)

@Composable
fun FirstRunScreen(onDone: () -> Unit, appearanceControl: @Composable () -> Unit = {}) {
	Column(
		modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().fillMaxHeight().padding(24.dp),
		verticalArrangement = Arrangement.spacedBy(20.dp),
	) {
		Column(
			Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(20.dp),
		) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				Text(
					stringResource(R.string.first_run_title),
					style = MaterialTheme.typography.headlineMedium,
					fontFamily = FontFamily.Serif,
					modifier = Modifier.weight(1f).semantics { heading() },
				)
				appearanceControl()
			}
			firstRunPoints.forEach {
				Text(
					stringResource(it),
					style = MaterialTheme.typography.bodyLarge,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
			}
		}
		Button(onClick = onDone, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.first_run_done)) }
	}
}
