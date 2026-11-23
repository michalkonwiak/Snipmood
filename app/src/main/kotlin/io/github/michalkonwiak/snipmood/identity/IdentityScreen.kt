package io.github.michalkonwiak.snipmood.identity

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import io.github.michalkonwiak.snipmood.ui.IconAction
import io.github.michalkonwiak.snipmood.ui.Icons
import io.github.michalkonwiak.snipmood.ui.Notice
import io.github.michalkonwiak.snipmood.ui.PrimaryButton
import io.github.michalkonwiak.snipmood.ui.ScreenBar
import io.github.michalkonwiak.snipmood.ui.Segmented
import io.github.michalkonwiak.snipmood.ui.TonalButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.PrivacyRule
import io.github.michalkonwiak.snipmood.core.RuleId
import io.github.michalkonwiak.snipmood.core.RuleKind

sealed interface IdentityState {
	data object Closed : IdentityState
	data object Loading : IdentityState
	data class Ready(val rules: List<PrivacyRule>, val saveFailed: Boolean = false) : IdentityState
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
internal fun IdentityScreen(state: IdentityState, actions: IdentityActions) {
	BackHandler(onBack = actions.close)
	Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 8.dp)) {
		ScreenBar(stringResource(R.string.identity_title), Icons.Back, stringResource(R.string.back_to_editing), actions.close)
		when (state) {
			IdentityState.Closed -> Unit
			IdentityState.Loading -> CircularProgressIndicator(Modifier.padding(16.dp))
			IdentityState.Failed -> {
				Text(stringResource(R.string.identity_unavailable), Modifier.padding(top = 16.dp))
				TextButton(onClick = actions.open) { Text(stringResource(R.string.smart_hide_retry)) }
			}
			// One call, so what is being typed survives the save.
			is IdentityState.Ready, is IdentityState.Updating -> RuleEditor(state, actions)
		}
	}
}

@Composable
private fun RuleEditor(state: IdentityState, actions: IdentityActions) {
	val ready = state as? IdentityState.Ready
	val enabled = ready != null
	val rules = ready?.rules ?: (state as? IdentityState.Updating)?.rules.orEmpty()
	var kind by remember { mutableStateOf(RuleKind.EXACT_TEXT) }
	var draft by remember { mutableStateOf("") }
	var editing by remember { mutableStateOf<RuleId?>(null) }
	var invalid by remember { mutableStateOf(false) }
	var submitted by remember { mutableStateOf(false) }
	// The form is cleared when the rule is stored, not when the button is tapped.
	LaunchedEffect(state) {
		if (submitted && ready != null) {
			submitted = false
			if (!ready.saveFailed) {
				draft = ""
				editing = null
			}
		}
	}
	val list = rememberLazyListState()
	val scope = rememberCoroutineScope()
	LazyColumn(state = list, modifier = Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
		item {
			Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
				Text(stringResource(R.string.identity_description), color = MaterialTheme.colorScheme.onSurfaceVariant)
				Segmented(RuleKind.entries, kind, { stringResource(it.label()) }, {
					if (enabled) {
						kind = it
						invalid = false
					}
				})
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
				if (ready?.saveFailed == true) Notice(Icons.Info, stringResource(R.string.identity_unavailable), Modifier.fillMaxWidth(), MaterialTheme.colorScheme.error)
				PrimaryButton(
					stringResource(if (!enabled) R.string.saving else if (editing == null) R.string.identity_add else R.string.identity_save),
					onClick = {
						submitted = true
						invalid = !actions.save(editing, kind, draft)
						if (invalid) submitted = false
					},
					enabled = enabled && draft.isNotBlank(),
					modifier = Modifier.fillMaxWidth(),
				)
				if (editing != null) {
					TonalButton(stringResource(R.string.cancel_export), { editing = null; draft = ""; invalid = false }, Modifier.fillMaxWidth())
				}
			}
		}
		items(rules, key = { it.id.value }) { rule ->
			Row(
				Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
				verticalAlignment = Alignment.CenterVertically,
			) {
				Column(Modifier.weight(1f)) {
					Text(if (rule.kind == RuleKind.HANDLE) "@${rule.value}" else rule.value, style = MaterialTheme.typography.titleMedium)
					Text(stringResource(rule.kind.label()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
				}
				IconAction(
					Icons.Pen,
					stringResource(R.string.identity_edit),
					onClick = {
						kind = rule.kind
						draft = rule.value
						editing = rule.id
						invalid = false
						scope.launch { list.animateScrollToItem(0) }
					},
					enabled = enabled,
				)
				IconAction(
					Icons.Trash,
					stringResource(R.string.identity_delete),
					onClick = {
						if (editing == rule.id) {
							editing = null
							draft = ""
						}
						actions.delete(rule.id)
					},
					enabled = enabled,
				)
			}
		}
		if (rules.isEmpty()) item { Notice(Icons.Person, stringResource(R.string.identity_empty), Modifier.fillMaxWidth()) }
	}
}

private fun RuleKind.label(): Int = when (this) {
	RuleKind.EXACT_TEXT -> R.string.identity_exact
	RuleKind.HANDLE -> R.string.identity_handle
}
