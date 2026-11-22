package io.github.michalkonwiak.snipmood.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R

data class SettingsActions(
	val language: AppLanguage = AppLanguage.SYSTEM,
	val open: () -> Unit = {},
	val close: () -> Unit = {},
	val setLanguage: (AppLanguage) -> Unit = {},
)

@Composable
internal fun SettingsScreen(settings: SettingsActions, appearanceControl: @Composable () -> Unit) {
	BackHandler(onBack = settings.close)
	Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
		FlowRow(
			Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.SpaceBetween,
			itemVerticalAlignment = Alignment.CenterVertically,
		) {
			TextButton(onClick = settings.close) { Text(stringResource(R.string.back_to_editing)) }
			Text(stringResource(R.string.settings), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
			appearanceControl()
		}
		HorizontalDivider()
		Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
			Text(
				stringResource(R.string.language),
				style = MaterialTheme.typography.titleMedium,
				modifier = Modifier.padding(bottom = 8.dp).semantics { heading() },
			)
			Column(Modifier.selectableGroup()) {
				AppLanguage.entries.forEach { option ->
					Row(
						Modifier
							.fillMaxWidth()
							.heightIn(min = 56.dp)
							.selectable(selected = option == settings.language, role = Role.RadioButton, onClick = { settings.setLanguage(option) }),
						verticalAlignment = Alignment.CenterVertically,
					) {
						// The row handles the click, so the radio button stays out of the accessibility tree on its own.
						RadioButton(selected = option == settings.language, onClick = null)
						Text(stringResource(option.label()), Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
					}
				}
			}
		}
	}
}

private fun AppLanguage.label(): Int = when (this) {
	AppLanguage.SYSTEM -> R.string.language_system
	AppLanguage.ENGLISH -> R.string.language_english
	AppLanguage.POLISH -> R.string.language_polish
}
