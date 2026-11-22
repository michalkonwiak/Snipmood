package io.github.michalkonwiak.snipmood.detect

import android.graphics.Bitmap
import io.github.michalkonwiak.snipmood.core.DetectionConfidence
import io.github.michalkonwiak.snipmood.core.DetectionFailure
import io.github.michalkonwiak.snipmood.core.DetectionFinding
import io.github.michalkonwiak.snipmood.core.DetectionRun
import io.github.michalkonwiak.snipmood.core.DetectorRef
import io.github.michalkonwiak.snipmood.core.FindingId
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.SensitiveCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** T-DET-COVERAGE: a detector that throws or times out shows up as failed coverage, never as "nothing found". */
@RunWith(RobolectricTestRunner::class)
class SmartHideTest {
	private val source = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888)

	private class FakeDetector(
		name: String,
		override val categories: Set<SensitiveCategory>,
		private val body: (DetectorRef) -> List<DetectionFinding>,
	) : Detector {
		override val ref = DetectorRef(name, "1")

		override fun detect(source: Bitmap): List<DetectionFinding> = body(ref)
	}

	private val qrFinding = { ref: DetectorRef ->
		listOf(DetectionFinding(FindingId("qr"), SensitiveCategory.QR_CODE, PixelRect.within(ImageSize(40, 40), 0, 0, 10, 10)!!, DetectionConfidence.HIGH, ref))
	}
	private val text = setOf(SensitiveCategory.EMAIL, SensitiveCategory.PHONE)

	@Test
	fun throwingDetectorMarksItsCategoriesFailedAndKeepsTheOthers() {
		val throwing = FakeDetector("text", text) { error("engine crashed") }
		val qr = FakeDetector("qr", setOf(SensitiveCategory.QR_CODE), qrFinding)
		val run = SmartHide(listOf(throwing, qr), timeoutMillis = 2_000).use { it.run(source) }
		run as DetectionRun.Completed
		assertEquals(text, run.coverage.failed)
		assertEquals(setOf(SensitiveCategory.QR_CODE), run.coverage.evaluated)
		assertEquals(listOf("qr"), run.findings.map { it.id.value })
	}

	@Test
	fun slowDetectorTimesOutWithoutHoldingUpTheRun() {
		val slow = FakeDetector("text", text) {
			Thread.sleep(10_000)
			emptyList()
		}
		val qr = FakeDetector("qr", setOf(SensitiveCategory.QR_CODE), qrFinding)
		val started = System.nanoTime()
		val run = SmartHide(listOf(slow, qr), timeoutMillis = 300).use { it.run(source) }
		val elapsedMs = (System.nanoTime() - started) / 1_000_000
		assertTrue("run took $elapsedMs ms", elapsedMs < 3_000)
		run as DetectionRun.Completed
		assertEquals(text, run.coverage.failed)
	}

	@Test
	fun everyDetectorFailingFailsTheRun() {
		val throwing = FakeDetector("text", text) { throw OutOfMemoryError("synthetic") }
		assertEquals(DetectionRun.Failed(DetectionFailure.ENGINE_ERROR), SmartHide(listOf(throwing), 2_000).use { it.run(source) })
	}

	@Test
	fun emptyResultFromAFinishedDetectorIsEvaluatedWithNoFindings() {
		val clean = FakeDetector("text", text) { emptyList() }
		val run = SmartHide(listOf(clean), 2_000).use { it.run(source) } as DetectionRun.Completed
		assertEquals(text, run.coverage.evaluated)
		assertTrue(run.findings.isEmpty())
	}
}
