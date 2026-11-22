package io.github.michalkonwiak.snipmood.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
) {
	Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
		ReviewStatus(run)
		Column(
			Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
			verticalArrangement = Arrangement.spacedBy(6.dp),
		) {
			when (run) {
				is DetectionRun.Failed -> TextButton(onClick = onRetry) { Text(stringResource(R.string.smart_hide_retry)) }
				is DetectionRun.Completed -> {
					val finding = pending.getOrNull(index)
					if (finding == null) {
						Text(stringResource(if (run.findings.isEmpty()) R.string.smart_hide_none_found else R.string.smart_hide_reviewed))
					} else {
						FlowRow(
							horizontalArrangement = Arrangement.spacedBy(8.dp),
							itemVerticalAlignment = Alignment.CenterVertically,
						) {
							Text(
								stringResource(R.string.smart_hide_finding, index + 1, pending.size, stringResource(finding.category.label())),
								style = MaterialTheme.typography.titleMedium,
							)
							if (pending.size > 1) {
								TextButton(onClick = { onSelected(index - 1) }, enabled = index > 0) {
									Text(stringResource(R.string.smart_hide_previous))
								}
								TextButton(onClick = { onSelected(index + 1) }, enabled = index < pending.lastIndex) {
									Text(stringResource(R.string.smart_hide_next))
								}
							}
						}
						FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
							Button(onClick = { actions.onAcceptFinding(finding.id) }, shape = MaterialTheme.shapes.small) {
								Text(stringResource(R.string.smart_hide_accept))
							}
							TextButton(onClick = { actions.onRejectFinding(finding.id) }) {
								Text(stringResource(R.string.smart_hide_reject))
							}
						}
						if (pending.any { it.confidence == DetectionConfidence.HIGH }) {
							TextButton(onClick = actions.onAcceptHighConfidence) { Text(stringResource(R.string.smart_hide_accept_high)) }
						}
					}
					Categories(R.string.smart_hide_checked, run.coverage.evaluated)
					Categories(R.string.smart_hide_failed_categories, run.coverage.failed)
					Categories(R.string.smart_hide_not_checked, run.coverage.notEvaluated)
				}
				else -> Unit
			}
			if (run is DetectionRun.Completed || run is DetectionRun.Failed) {
				TextButton(onClick = onIdentity) { Text(stringResource(R.string.identity_title)) }
			}
		}
	}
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
			R.string.smart_hide_coverage, run.coverage.evaluated.size, run.coverage.failed.size, run.coverage.notEvaluated.size,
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
