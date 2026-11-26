package io.github.michalkonwiak.snipmood.core

import java.time.Instant
import java.util.UUID

@JvmInline
value class FindingId(val value: String) {
	companion object {
		fun random(): FindingId = FindingId(UUID.randomUUID().toString())
	}
}

/** Detector id plus version, for example `ocr.ppocrv5-latin@2026-11-21`, so a regression can be traced to one model. */
data class DetectorRef(val id: String, val version: String)

sealed interface UserDecision {
	data object Pending : UserDecision

	data class Accepted(val region: RegionId) : UserDecision

	data object Rejected : UserDecision
}

data class DetectionFinding(
	val id: FindingId,
	val category: SensitiveCategory,
	val rect: PixelRect,
	val confidence: DetectionConfidence,
	val detector: DetectorRef,
	val decision: UserDecision = UserDecision.Pending,
)

enum class DetectionFailure { TIMEOUT, ENGINE_ERROR, NO_DETECTOR }

data class Coverage(
	val evaluated: Set<SensitiveCategory>,
	val failed: Set<SensitiveCategory>,
	val notEvaluated: Set<SensitiveCategory>,
) {
	init {
		require(evaluated.intersect(failed).isEmpty() && evaluated.intersect(notEvaluated).isEmpty() && failed.intersect(notEvaluated).isEmpty()) {
			"a category has exactly one coverage state"
		}
		require(evaluated + failed + notEvaluated == SensitiveCategory.entries.toSet()) { "every category has a coverage state" }
	}
}

sealed interface DetectionRun {
	data object NotRun : DetectionRun

	data class Running(val started: Instant) : DetectionRun

	data class Completed(val findings: List<DetectionFinding>, val coverage: Coverage) : DetectionRun

	data class Failed(val reason: DetectionFailure) : DetectionRun
}

/** What one detector produced. A detector that throws or times out is [Outcome.Failed], never an empty [Outcome.Found]. */
data class DetectorResult(val detector: DetectorRef, val categories: Set<SensitiveCategory>, val outcome: Outcome) {
	sealed interface Outcome {
		data class Found(val findings: List<DetectionFinding>) : Outcome

		data class Failed(val reason: DetectionFailure) : Outcome
	}
}

object DetectionRuns {
	/**
	 * Combines detector results into one run. A category is `failed` when any detector for it failed, even if another
	 * one succeeded, because a partial check must not read as a full one. Findings are kept from every detector that
	 * finished. The run fails as a whole only when no detector finished.
	 */
	fun complete(results: List<DetectorResult>): DetectionRun {
		if (results.isEmpty()) return DetectionRun.Failed(DetectionFailure.NO_DETECTOR)
		val failures = results.mapNotNull { it.outcome as? DetectorResult.Outcome.Failed }
		if (failures.size == results.size) return DetectionRun.Failed(failures.first().reason)
		val failed = results.filter { it.outcome is DetectorResult.Outcome.Failed }.flatMap { it.categories }.toSet()
		val evaluated = results.filter { it.outcome is DetectorResult.Outcome.Found }.flatMap { it.categories }.toSet() - failed
		val findings = results.flatMap { (it.outcome as? DetectorResult.Outcome.Found)?.findings.orEmpty() }
		return DetectionRun.Completed(
			findings = facesInAvatars(findings),
			coverage = Coverage(evaluated, failed, SensitiveCategory.entries.toSet() - evaluated - failed),
		)
	}
}

/**
 * A face inside a round avatar is found by both the face and the avatar detector. The two become one avatar
 * suggestion over both rects, so nothing either would have covered is lost and the person is asked once.
 */
private fun facesInAvatars(findings: List<DetectionFinding>): List<DetectionFinding> {
	val faces = findings.filter { it.category == SensitiveCategory.FACE }
	val merged = mutableSetOf<FindingId>()
	val avatars = findings.filter { it.category == SensitiveCategory.AVATAR }.associate { avatar ->
		val same = faces.filter { face -> face.id !in merged && sameThing(face.rect, avatar.rect) }
		merged += same.map { it.id }
		avatar.id to same.fold(avatar) { joined, face ->
			joined.copy(rect = joined.rect.span(face.rect), confidence = minOf(joined.confidence, face.confidence))
		}
	}
	return findings.mapNotNull { finding -> if (finding.id in merged) null else avatars[finding.id] ?: finding }
}

/** Most of the smaller rect lies in the larger one. */
private fun sameThing(a: PixelRect, b: PixelRect): Boolean {
	val shared = a.intersect(b)?.area ?: return false
	return shared * 2 >= minOf(a.area, b.area)
}

/** True when some part of [rect] that the picture shows is not under a cover yet. */
fun EditDocument.shows(rect: PixelRect): Boolean {
	val visible = (if (crop == null) rect else rect.intersect(crop)) ?: return false
	return !visible.isHiddenBy(redactions.map { it.rect })
}

/** The suggestions still to decide: not answered, and still showing something in [document]. */
fun DetectionRun.Completed.pendingIn(document: EditDocument): List<DetectionFinding> =
	findings.filter { it.decision == UserDecision.Pending && document.shows(it.rect) }
