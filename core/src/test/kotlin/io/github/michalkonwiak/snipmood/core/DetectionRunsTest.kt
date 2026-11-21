package io.github.michalkonwiak.snipmood.core

import io.github.michalkonwiak.snipmood.core.DetectorResult.Outcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class DetectionRunsTest {
	private val text = DetectorRef("ocr.test", "1")
	private val qr = DetectorRef("qr.test", "1")
	private val textCategories = setOf(SensitiveCategory.EMAIL, SensitiveCategory.PHONE)
	private val email = DetectionFinding(
		FindingId("a"), SensitiveCategory.EMAIL, PixelRect.within(ImageSize(100, 100), 0, 0, 10, 10)!!, DetectionConfidence.HIGH, text,
	)

	@Test
	fun `a finished detector marks its categories evaluated and everything else not evaluated`() {
		val run = DetectionRuns.complete(listOf(DetectorResult(text, textCategories, Outcome.Found(listOf(email)))))
		run as DetectionRun.Completed
		assertEquals(listOf(email), run.findings)
		assertEquals(textCategories, run.coverage.evaluated)
		assertEquals(emptySet<SensitiveCategory>(), run.coverage.failed)
		assertEquals(SensitiveCategory.entries.toSet() - textCategories, run.coverage.notEvaluated)
	}

	@Test
	fun `a failed detector marks its categories failed, not evaluated with nothing found`() {
		val run = DetectionRuns.complete(
			listOf(
				DetectorResult(text, textCategories, Outcome.Failed(DetectionFailure.TIMEOUT)),
				DetectorResult(qr, setOf(SensitiveCategory.QR_CODE), Outcome.Found(emptyList())),
			),
		)
		run as DetectionRun.Completed
		assertEquals(textCategories, run.coverage.failed)
		assertEquals(setOf(SensitiveCategory.QR_CODE), run.coverage.evaluated)
	}

	@Test
	fun `a category one detector checked and another failed counts as failed but keeps its findings`() {
		val run = DetectionRuns.complete(
			listOf(
				DetectorResult(text, setOf(SensitiveCategory.EMAIL), Outcome.Found(listOf(email))),
				DetectorResult(qr, setOf(SensitiveCategory.EMAIL), Outcome.Failed(DetectionFailure.ENGINE_ERROR)),
			),
		)
		run as DetectionRun.Completed
		assertEquals(setOf(SensitiveCategory.EMAIL), run.coverage.failed)
		assertEquals(emptySet<SensitiveCategory>(), run.coverage.evaluated)
		assertEquals(listOf(email), run.findings)
	}

	@Test
	fun `the run fails when every detector failed or none ran`() {
		assertEquals(
			DetectionRun.Failed(DetectionFailure.ENGINE_ERROR),
			DetectionRuns.complete(listOf(DetectorResult(text, textCategories, Outcome.Failed(DetectionFailure.ENGINE_ERROR)))),
		)
		assertEquals(DetectionRun.Failed(DetectionFailure.NO_DETECTOR), DetectionRuns.complete(emptyList()))
	}

	@Test
	fun `coverage rejects a category in two states or a missing category`() {
		assertThrows<IllegalArgumentException> {
			Coverage(setOf(SensitiveCategory.EMAIL), setOf(SensitiveCategory.EMAIL), SensitiveCategory.entries.toSet() - SensitiveCategory.EMAIL)
		}
		assertThrows<IllegalArgumentException> { Coverage(emptySet(), emptySet(), emptySet()) }
	}
}
