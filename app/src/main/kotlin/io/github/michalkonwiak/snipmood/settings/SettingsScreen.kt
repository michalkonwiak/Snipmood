package io.github.michalkonwiak.snipmood.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.ui.Icons
import io.github.michalkonwiak.snipmood.ui.ListRow
import io.github.michalkonwiak.snipmood.ui.ScreenBar
import io.github.michalkonwiak.snipmood.ui.Section
import io.github.michalkonwiak.snipmood.ui.Segmented

data class SettingsActions(
	val language: AppLanguage = AppLanguage.SYSTEM,
	val open: () -> Unit = {},
	val close: () -> Unit = {},
	val setLanguage: (AppLanguage) -> Unit = {},
	val openLegal: () -> Unit = {},
	val hiddenInRecents: Boolean = true,
	val setHiddenInRecents: (Boolean) -> Unit = {},
)

@Composable
internal fun SettingsScreen(
	settings: SettingsActions,
	appearance: Appearance,
	onAppearance: (Appearance) -> Unit,
	onIntro: () -> Unit,
	onIdentity: () -> Unit,
	onContact: () -> Unit = {},
) {
	BackHandler(onBack = settings.close)
	Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 8.dp)) {
		ScreenBar(stringResource(R.string.settings), Icons.Back, stringResource(R.string.back_to_editing), settings.close)
		Column(
			Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 16.dp),
			verticalArrangement = Arrangement.spacedBy(28.dp),
		) {
			Section(stringResource(R.string.appearance)) {
				Segmented(Appearance.entries, appearance, { stringResource(it.label()) }, onAppearance)
			}
			Section(stringResource(R.string.language)) {
				Segmented(AppLanguage.entries, settings.language, { stringResource(it.label()) }, settings.setLanguage)
			}
			Section(stringResource(R.string.help)) {
				Group { ListRow(Icons.Phone, stringResource(R.string.contact_title), onContact, detail = stringResource(R.string.contact_detail)) }
			}
			Section(stringResource(R.string.privacy)) {
				Group { HideInRecents(settings.hiddenInRecents, settings.setHiddenInRecents) }
			}
			Section(stringResource(R.string.smart_hide)) {
				Group { ListRow(Icons.Person, stringResource(R.string.identity_title), onIdentity, detail = stringResource(R.string.identity_detail)) }
			}
			Section(stringResource(R.string.about)) {
				Group {
					ListRow(Icons.Info, stringResource(R.string.how_it_works), onIntro, detail = stringResource(R.string.how_it_works_detail))
					ListRow(Icons.File, stringResource(R.string.legal_title), settings.openLegal, detail = stringResource(R.string.legal_detail))
				}
			}
			Text(
				stringResource(R.string.version, versionName()),
				style = MaterialTheme.typography.bodySmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
				modifier = Modifier.align(Alignment.CenterHorizontally),
			)
		}
	}
}

@Composable
private fun HideInRecents(hidden: Boolean, onChange: (Boolean) -> Unit) {
	Row(
		Modifier
			.fillMaxWidth()
			.clip(MaterialTheme.shapes.medium)
			.toggleable(value = hidden, role = Role.Switch, onValueChange = onChange)
			.heightIn(min = 64.dp)
			.padding(horizontal = 16.dp, vertical = 12.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(16.dp),
	) {
		Column(Modifier.weight(1f)) {
			Text(stringResource(R.string.hide_in_recents), style = MaterialTheme.typography.titleMedium)
			Text(
				stringResource(R.string.hide_in_recents_detail),
				style = MaterialTheme.typography.bodySmall,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}
		Switch(checked = hidden, onCheckedChange = null)
	}
}

@Composable
private fun Group(content: @Composable () -> Unit) {
	Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium)) { content() }
}

@Composable
private fun versionName(): String {
	val context = LocalContext.current
	return remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
}

private fun Appearance.label(): Int = when (this) {
	Appearance.SYSTEM -> R.string.appearance_system
	Appearance.LIGHT -> R.string.appearance_light
	Appearance.DARK -> R.string.appearance_dark
}

private fun AppLanguage.label(): Int = when (this) {
	AppLanguage.SYSTEM -> R.string.language_system
	AppLanguage.ENGLISH -> R.string.language_english
	AppLanguage.POLISH -> R.string.language_polish
}
