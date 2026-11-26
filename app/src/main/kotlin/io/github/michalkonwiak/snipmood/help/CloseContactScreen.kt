package io.github.michalkonwiak.snipmood.help

import android.telephony.PhoneNumberUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.CloseContact
import io.github.michalkonwiak.snipmood.core.PhoneNumber
import io.github.michalkonwiak.snipmood.ui.Icons
import io.github.michalkonwiak.snipmood.ui.Notice
import io.github.michalkonwiak.snipmood.ui.PrimaryButton
import io.github.michalkonwiak.snipmood.ui.ScreenBar
import io.github.michalkonwiak.snipmood.ui.TonalButton

sealed interface ContactState {
	data object Loading : ContactState

	/** The stored contact could not be read. It stays on disk, and nothing replaces it without the user. */
	data object Unavailable : ContactState

	data class Ready(val contact: CloseContact?, val saveFailed: Boolean = false) : ContactState

	data class Updating(val contact: CloseContact?) : ContactState
}

val ContactState.contact: CloseContact?
	get() = when (this) {
		is ContactState.Ready -> contact
		is ContactState.Updating -> contact
		ContactState.Loading, ContactState.Unavailable -> null
	}

/** What is being typed. In memory only, like the My Identity form. */
class ContactForm {
	var name by mutableStateOf("")
	var number by mutableStateOf("")
	var nameInvalid by mutableStateOf(false)
	var numberInvalid by mutableStateOf(false)

	fun fill(contact: CloseContact?) {
		name = contact?.name.orEmpty()
		number = contact?.phone?.value.orEmpty()
		nameInvalid = false
		numberInvalid = false
	}
}

data class ContactActions(
	val open: () -> Unit = {},
	val close: () -> Unit = {},
	val retry: () -> Unit = {},
	val save: (String, String) -> Boolean = { _, _ -> false },
	val remove: () -> Unit = {},
	val call: (CloseContact) -> Boolean = { false },
	val askToCallBack: (CloseContact) -> Boolean = { false },
	val form: ContactForm = ContactForm(),
)

/** The number as the phone's own apps would show it, with the digits that are dialled when that is not possible. */
@Composable
internal fun PhoneNumber.shown(): String {
	val country = LocalConfiguration.current.locales[0].country.ifEmpty { "PL" }
	return remember(value, country) { PhoneNumberUtils.formatNumber(value, country) ?: value }
}

@Composable
internal fun CloseContactScreen(state: ContactState, actions: ContactActions) {
	BackHandler(onBack = actions.close)
	val form = actions.form
	val ready = state as? ContactState.Ready
	val enabled = ready != null
	Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 8.dp)) {
		ScreenBar(stringResource(R.string.contact_title), Icons.Back, stringResource(R.string.back_to_editing), actions.close)
		Column(
			Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 12.dp),
			verticalArrangement = Arrangement.spacedBy(14.dp),
		) {
			when (state) {
				ContactState.Loading -> CircularProgressIndicator()
				ContactState.Unavailable -> {
					Notice(Icons.Info, stringResource(R.string.contact_unavailable), Modifier.fillMaxWidth(), MaterialTheme.colorScheme.error)
					TextButton(onClick = actions.retry) { Text(stringResource(R.string.smart_hide_retry)) }
				}
				is ContactState.Ready, is ContactState.Updating -> {
					Text(stringResource(R.string.contact_description), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
					OutlinedTextField(
						value = form.name,
						onValueChange = {
							if (it.length <= CloseContact.MAX_NAME_LENGTH + 1) form.name = it
							form.nameInvalid = false
						},
						label = { Text(stringResource(R.string.contact_name)) },
						supportingText = if (form.nameInvalid) ({ Text(stringResource(R.string.contact_name_invalid)) }) else null,
						isError = form.nameInvalid,
						singleLine = true,
						enabled = enabled,
						keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
						modifier = Modifier.fillMaxWidth(),
					)
					OutlinedTextField(
						value = form.number,
						onValueChange = {
							if (it.length <= MAX_NUMBER_INPUT) form.number = it
							form.numberInvalid = false
						},
						label = { Text(stringResource(R.string.contact_number)) },
						supportingText = { Text(stringResource(if (form.numberInvalid) R.string.contact_number_invalid else R.string.contact_number_hint)) },
						isError = form.numberInvalid,
						singleLine = true,
						enabled = enabled,
						keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
						modifier = Modifier.fillMaxWidth(),
					)
					if (ready?.saveFailed == true) {
						Notice(
							Icons.Info,
							stringResource(R.string.contact_save_failed),
							Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
							MaterialTheme.colorScheme.error,
						)
					}
					PrimaryButton(
						stringResource(if (enabled) R.string.contact_save else R.string.saving),
						onClick = {
							form.nameInvalid = CloseContact.parseName(form.name) == null
							form.numberInvalid = PhoneNumber.parse(form.number) == null
							if (!form.nameInvalid && !form.numberInvalid) actions.save(form.name, form.number)
						},
						enabled = enabled && form.name.isNotBlank() && form.number.isNotBlank(),
						modifier = Modifier.fillMaxWidth(),
					)
					if (state.contact != null) {
						TonalButton(stringResource(R.string.contact_remove), actions.remove, Modifier.fillMaxWidth(), enabled = enabled, color = MaterialTheme.colorScheme.error)
					}
				}
			}
		}
	}
}

/** Shown on the home screen: who will be called, with both ways to reach them. */
@Composable
internal fun CloseContactCard(contact: CloseContact, actions: ContactActions, modifier: Modifier = Modifier) {
	var failed by remember { mutableStateOf<Handoff?>(null) }
	Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
		// Names are not declined in Polish copy, so the name stands on its own line.
		Text(stringResource(R.string.help_title), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
		Column {
			Text(contact.name, style = MaterialTheme.typography.titleLarge)
			Text(contact.phone.shown(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
		}
		TonalButton(stringResource(R.string.help_call), { failed = if (actions.call(contact)) null else Handoff.CALL }, Modifier.fillMaxWidth(), icon = Icons.Phone)
		TonalButton(stringResource(R.string.help_ask_to_call_back), { failed = if (actions.askToCallBack(contact)) null else Handoff.ASK_TO_CALL_BACK }, Modifier.fillMaxWidth(), icon = Icons.Ask)
		failed?.let {
			Notice(
				Icons.Info,
				stringResource(if (it == Handoff.CALL) R.string.help_no_dialer else R.string.help_no_messages),
				Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
				MaterialTheme.colorScheme.error,
			)
		}
	}
}

private const val MAX_NUMBER_INPUT = 32
