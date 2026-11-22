package io.github.michalkonwiak.snipmood.identity

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.PrivacyRule
import io.github.michalkonwiak.snipmood.core.RuleId
import io.github.michalkonwiak.snipmood.core.RuleKind

sealed interface IdentityState {
	data object Closed : IdentityState
	data object Loading : IdentityState
	data class Ready(val rules: List<PrivacyRule>) : IdentityState
	data class Updating(val rules: List<PrivacyRule>) : IdentityState
	data object Failed : IdentityState
}

data class IdentityActions(
	val open: () -> Unit = {},
	val close: () -> Unit = {},
	val save: (RuleId?, RuleKind, String) -> Boolean = { _, _, _ -> false },
	val delete: (RuleId) -> Unit = {},
)

@Composable
internal fun IdentityScreen(state: IdentityState, actions: IdentityActions, appearanceControl: @Composable () -> Unit) {
	BackHandler(onBack = actions.close)
	Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
		FlowRow(
			Modifier.fillMaxWidth(),
			horizontalArrangement = Arrangement.SpaceBetween,
			itemVerticalAlignment = Alignment.CenterVertically,
		) {
			TextButton(onClick = actions.close) { Text(stringResource(R.string.back_to_editing)) }
			Text(
				stringResource(R.string.identity_title),
				style = MaterialTheme.typography.titleLarge,
				modifier = Modifier.semantics { heading() },
			)
			appearanceControl()
		}
		HorizontalDivider()
		when (state) {
			IdentityState.Closed -> Unit
			IdentityState.Loading -> CircularProgressIndicator(Modifier.padding(16.dp))
			IdentityState.Failed -> {
				Text(stringResource(R.string.identity_unavailable), Modifier.padding(top = 16.dp))
				TextButton(onClick = actions.open) { Text(stringResource(R.string.smart_hide_retry)) }
			}
			is IdentityState.Ready -> RuleEditor(state.rules, enabled = true, actions)
			is IdentityState.Updating -> RuleEditor(state.rules, enabled = false, actions)
		}
	}
}

@Composable
private fun RuleEditor(rules: List<PrivacyRule>, enabled: Boolean, actions: IdentityActions) {
	var kind by remember { mutableStateOf(RuleKind.EXACT_TEXT) }
	var draft by remember { mutableStateOf("") }
	var editing by remember { mutableStateOf<RuleId?>(null) }
	var invalid by remember { mutableStateOf(false) }
	val list = rememberLazyListState()
	val scope = rememberCoroutineScope()
	LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
		item {
			Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
				Text(stringResource(R.string.identity_description), color = MaterialTheme.colorScheme.onSurfaceVariant)
				FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					for (option in RuleKind.entries) {
						FilterChip(
							selected = kind == option,
							onClick = { kind = option; invalid = false },
							label = { Text(stringResource(option.label())) },
							enabled = enabled,
						)
					}
				}
				OutlinedTextField(
					value = draft,
					onValueChange = { if (it.length <= PrivacyRule.MAX_LENGTH + 1) draft = it; invalid = false },
					label = { Text(stringResource(R.string.identity_value)) },
					supportingText = if (invalid) ({ Text(stringResource(R.string.identity_invalid)) }) else null,
					modifier = Modifier.fillMaxWidth(),
					keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
					singleLine = true,
					isError = invalid,
					enabled = enabled,
				)
				FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					Button(
						onClick = {
							invalid = !actions.save(editing, kind, draft)
							if (!invalid) {
								draft = ""
								editing = null
							}
						},
						enabled = enabled && draft.isNotBlank(),
						shape = MaterialTheme.shapes.small,
					) {
						Text(stringResource(if (editing == null) R.string.identity_add else R.string.identity_save))
					}
					if (editing != null) {
						TextButton(onClick = { editing = null; draft = ""; invalid = false }) {
							Text(stringResource(R.string.cancel_export))
						}
					}
				}
			}
		}
		items(rules, key = { it.id.value }) { rule ->
			HorizontalDivider()
			Text(if (rule.kind == RuleKind.HANDLE) "@${rule.value}" else rule.value, style = MaterialTheme.typography.titleMedium)
			Text(stringResource(rule.kind.label()), color = MaterialTheme.colorScheme.onSurfaceVariant)
			FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				TextButton(
					onClick = {
						kind = rule.kind
						draft = rule.value
						editing = rule.id
						invalid = false
						scope.launch { list.animateScrollToItem(0) }
					},
					enabled = enabled,
				) { Text(stringResource(R.string.identity_edit)) }
				TextButton(
					onClick = {
						if (editing == rule.id) {
							editing = null
							draft = ""
						}
						actions.delete(rule.id)
					},
					enabled = enabled,
				) { Text(stringResource(R.string.identity_delete)) }
			}
		}
	}
}

private fun RuleKind.label(): Int = when (this) {
	RuleKind.EXACT_TEXT -> R.string.identity_exact
	RuleKind.HANDLE -> R.string.identity_handle
}
