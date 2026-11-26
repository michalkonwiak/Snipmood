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

	private val faces = DetectorRef("face.test", "1")
	private val avatars = DetectorRef("avatar.test", "1")
	private val size = ImageSize(400, 400)

	private fun finding(id: String, category: SensitiveCategory, left: Int, top: Int, right: Int, bottom: Int, detector: DetectorRef) =
		DetectionFinding(FindingId(id), category, PixelRect.within(size, left, top, right, bottom)!!, DetectionConfidence.HIGH, detector)

	private fun run(vararg found: DetectionFinding): List<DetectionFinding> {
		val results = listOf(
			DetectorResult(faces, setOf(SensitiveCategory.FACE), Outcome.Found(found.filter { it.detector == faces })),
			DetectorResult(avatars, setOf(SensitiveCategory.AVATAR), Outcome.Found(found.filter { it.detector == avatars })),
		)
		return (DetectionRuns.complete(results) as DetectionRun.Completed).findings
	}

	@Test
	fun `a face in an avatar is suggested once, over both rects`() {
		val avatar = finding("avatar", SensitiveCategory.AVATAR, 10, 10, 60, 60, avatars)
		val face = finding("face", SensitiveCategory.FACE, 5, 8, 62, 65, faces)
		val joined = run(face, avatar).single()
		assertEquals(SensitiveCategory.AVATAR, joined.category)
		assertEquals(FindingId("avatar"), joined.id)
		assertEquals(PixelRect.within(size, 5, 8, 62, 65), joined.rect)
	}

	@Test
	fun `faces outside avatars and avatars without faces stay separate`() {
		val avatar = finding("avatar", SensitiveCategory.AVATAR, 10, 10, 60, 60, avatars)
		val faceInPhoto = finding("photo", SensitiveCategory.FACE, 200, 200, 320, 320, faces)
		// A large face that only touches the avatar's corner.
		val touching = finding("touching", SensitiveCategory.FACE, 50, 50, 150, 150, faces)
		val logo = finding("logo", SensitiveCategory.AVATAR, 10, 300, 60, 350, avatars)
		assertEquals(listOf("photo", "touching", "avatar", "logo"), run(faceInPhoto, touching, avatar, logo).map { it.id.value })
	}

	@Test
	fun `one face joins only one avatar`() {
		val first = finding("first", SensitiveCategory.AVATAR, 10, 10, 60, 60, avatars)
		val second = finding("second", SensitiveCategory.AVATAR, 12, 12, 58, 58, avatars)
		val face = finding("face", SensitiveCategory.FACE, 10, 10, 60, 60, faces)
		assertEquals(listOf("first", "second"), run(face, first, second).map { it.id.value })
	}
}
