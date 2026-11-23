package io.github.michalkonwiak.snipmood.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import io.github.michalkonwiak.snipmood.ui.IconAction
import io.github.michalkonwiak.snipmood.ui.Icons
import io.github.michalkonwiak.snipmood.ui.ListRow
import io.github.michalkonwiak.snipmood.ui.Notice
import io.github.michalkonwiak.snipmood.ui.PrimaryButton
import io.github.michalkonwiak.snipmood.ui.TonalButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.DetectionConfidence
import io.github.michalkonwiak.snipmood.core.DetectionFailure
import io.github.michalkonwiak.snipmood.core.DetectionFinding
import io.github.michalkonwiak.snipmood.core.DetectionRun
import io.github.michalkonwiak.snipmood.core.SensitiveCategory
import io.github.michalkonwiak.snipmood.core.UserDecision

@Composable
internal fun SmartHideReview(
	run: DetectionRun,
	pending: List<DetectionFinding>,
	index: Int,
	onSelected: (Int) -> Unit,
	onRetry: () -> Unit,
	actions: EditorActions,
	modifier: Modifier,
	onIdentity: () -> Unit,
	batching: Boolean = false,
	onBatch: (Boolean) -> Unit = {},
) {
	Column(
		modifier.heightIn(min = 208.dp).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 8.dp),
		verticalArrangement = Arrangement.spacedBy(12.dp),
	) {
		when (run) {
			is DetectionRun.Completed -> {
				val finding = pending.getOrNull(index)
				if (run.coverage.failed.isNotEmpty()) {
					// A gap stands next to the decision it weakens.
					val names = run.coverage.failed.sortedBy { it.ordinal }.map { stringResource(it.label()) }.joinToString()
					Notice(Icons.Info, stringResource(R.string.smart_hide_failed_categories, names), Modifier.fillMaxWidth(), MaterialTheme.colorScheme.error)
				}
				when {
					finding == null -> Finished(run, actions)
					batching -> Batch(pending, actions) { onBatch(false) }
					else -> Suggestion(finding, index, pending, onSelected, actions) { onBatch(true) }
				}
				Coverage(run, onIdentity)
			}
			is DetectionRun.Failed -> {
				ReviewStatus(run)
				PrimaryButton(stringResource(R.string.smart_hide_retry), onRetry, Modifier.fillMaxWidth())
				ListRow(Icons.Person, stringResource(R.string.identity_title), onIdentity)
			}
			else -> {
				ReviewStatus(run)
				TonalButton(stringResource(R.string.cancel_export), actions.onCloseDetection, Modifier.fillMaxWidth())
			}
		}
	}
}

@Composable
private fun Suggestion(finding: DetectionFinding, index: Int, pending: List<DetectionFinding>, onSelected: (Int) -> Unit, actions: EditorActions, onBatch: () -> Unit) {
	Row(verticalAlignment = Alignment.CenterVertically) {
		Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
			Text(stringResource(finding.category.label()), style = MaterialTheme.typography.headlineSmall)
			Text(
				stringResource(R.string.smart_hide_finding, index + 1, pending.size),
				style = MaterialTheme.typography.bodyMedium,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}
		if (pending.size > 1) {
			IconAction(Icons.Previous, stringResource(R.string.smart_hide_previous), { onSelected(index - 1) }, enabled = index > 0)
			IconAction(Icons.Next, stringResource(R.string.smart_hide_next), { onSelected(index + 1) }, enabled = index < pending.lastIndex)
		}
	}
	Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
		TonalButton(stringResource(R.string.smart_hide_reject), { actions.onRejectFinding(finding.id) }, Modifier.weight(1f).heightIn(min = 56.dp))
		PrimaryButton(stringResource(R.string.smart_hide_accept), { actions.onAcceptFinding(finding.id) }, Modifier.weight(1f))
	}
	val likely = pending.count { it.confidence == DetectionConfidence.HIGH }
	if (likely > 0 && pending.size > 1) {
		TonalButton(stringResource(R.string.smart_hide_accept_high, likely), onBatch, Modifier.fillMaxWidth(), icon = Icons.Check)
	}
}

/** Says exactly what one tap will cover and what is left after it. The image marks the same spots. */
@Composable
private fun Batch(pending: List<DetectionFinding>, actions: EditorActions, onBack: () -> Unit) {
	val count = pending.count { it.confidence == DetectionConfidence.HIGH }
	Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
		Text(pluralStringResource(R.plurals.batch_title, count, count), style = MaterialTheme.typography.headlineSmall)
		Text(
			stringResource(R.string.batch_rest, pending.size - count),
			style = MaterialTheme.typography.bodyMedium,
			color = MaterialTheme.colorScheme.onSurfaceVariant,
		)
	}
	Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
		TonalButton(stringResource(R.string.back_to_editing), onBack, Modifier.weight(1f).heightIn(min = 56.dp))
		PrimaryButton(stringResource(R.string.batch_cover, count), actions.onAcceptHighConfidence, Modifier.weight(1f))
	}
}

@Composable
private fun Finished(run: DetectionRun.Completed, actions: EditorActions) {
	Notice(
		if (run.findings.isEmpty()) Icons.Look else Icons.Check,
		if (run.findings.isEmpty()) {
			stringResource(R.string.smart_hide_none_found)
		} else {
			val covered = run.findings.count { it.decision is UserDecision.Accepted }
			stringResource(R.string.smart_hide_reviewed, covered, run.findings.size - covered)
		},
		Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
	)
	PrimaryButton(stringResource(R.string.smart_hide_back), actions.onCloseDetection, Modifier.fillMaxWidth())
}

/** What was and was not checked: one line, with the names one tap away. */
@Composable
private fun Coverage(run: DetectionRun.Completed, onIdentity: () -> Unit) {
	// A check that did not happen is not a detail: it opens on its own. Rules the user never added are not a gap.
	val gaps = run.coverage.failed.isNotEmpty() || (run.coverage.notEvaluated - SensitiveCategory.MY_IDENTITY_MATCH).isNotEmpty()
	var open by rememberSaveable { mutableStateOf(gaps) }
	Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { open = !open }.padding(horizontal = 4.dp, vertical = 6.dp)) {
		Row(Modifier.heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
			Box(Modifier.weight(1f)) { ReviewStatus(run) }
			Icon(Icons.Down, contentDescription = stringResource(R.string.smart_hide_details), modifier = Modifier.size(18.dp).rotate(if (open) 180f else 0f))
		}
		if (open) {
			Categories(R.string.smart_hide_checked, run.coverage.evaluated)
			Categories(R.string.smart_hide_failed_categories, run.coverage.failed)
			Categories(R.string.smart_hide_not_checked, run.coverage.notEvaluated)
		}
	}
	if (open) ListRow(Icons.Person, stringResource(R.string.identity_title), onIdentity)
}

@Composable
private fun ReviewStatus(run: DetectionRun) {
	val message = when (run) {
		DetectionRun.NotRun -> return
		is DetectionRun.Running -> stringResource(R.string.smart_hide_running)
		is DetectionRun.Failed -> stringResource(
			if (run.reason == DetectionFailure.TIMEOUT) R.string.smart_hide_timeout else R.string.smart_hide_failed,
		)
		is DetectionRun.Completed -> stringResource(
			R.string.smart_hide_coverage, run.coverage.evaluated.size, run.coverage.evaluated.size + run.coverage.failed.size + run.coverage.notEvaluated.size,
		)
	}
	Text(
		message,
		style = MaterialTheme.typography.bodySmall,
		color = MaterialTheme.colorScheme.onSurfaceVariant,
		modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
	)
}

@Composable
private fun Categories(label: Int, categories: Set<SensitiveCategory>) {
	if (categories.isEmpty()) return
	val names = categories.sortedBy { it.ordinal }.map { stringResource(it.label()) }.joinToString()
	Text(stringResource(label, names), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun SensitiveCategory.label(): Int = when (this) {
	SensitiveCategory.EMAIL -> R.string.smart_hide_email
	SensitiveCategory.PHONE -> R.string.smart_hide_phone
	SensitiveCategory.URL -> R.string.smart_hide_url
	SensitiveCategory.INVITE_LINK -> R.string.smart_hide_invite
	SensitiveCategory.HANDLE -> R.string.smart_hide_handle
	SensitiveCategory.QR_CODE -> R.string.smart_hide_qr
	SensitiveCategory.BARCODE -> R.string.smart_hide_barcode
	SensitiveCategory.FACE -> R.string.smart_hide_face
	SensitiveCategory.AVATAR -> R.string.smart_hide_avatar
	SensitiveCategory.MY_IDENTITY_MATCH -> R.string.smart_hide_identity
}
