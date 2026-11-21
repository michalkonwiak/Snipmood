package io.github.michalkonwiak.snipmood.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EditReducerTest {
	private val size = ImageSize(1080, 2400)
	private val doc = EditDocument.empty(SourceImage(SessionId("s"), size, SourceFormat.PNG, byteLength = 1))
	private val black = RedactionMethod.SolidFill(OpaqueColor.Black)
	private val a = RegionId("a")
	private val rect = PixelRect.within(size, 10, 20, 110, 70)!!
	private val other = PixelRect.within(size, 500, 600, 700, 900)!!

	private fun EditDocument.applied(command: EditCommand): EditDocument = (apply(command) as EditOutcome.Applied).document

	private fun EditDocument.rejection(command: EditCommand): EditError = (apply(command) as EditOutcome.Rejected).error

	@Test
	fun `add update and remove a region, each raising the revision by one`() {
		val added = doc.applied(EditCommand.AddRegion(a, rect, black))
		assertEquals(listOf(RedactionRegion(a, rect, black)), added.redactions)
		assertEquals(1, added.revision)
		val moved = added.applied(EditCommand.UpdateRegion(a, other))
		assertEquals(other, moved.redactions.single().rect)
		assertEquals(2, moved.revision)
		val removed = moved.applied(EditCommand.RemoveRegion(a))
		assertTrue(removed.redactions.isEmpty())
		assertEquals(3, removed.revision)
	}

	@Test
	fun `regions keep draw order and update in place`() {
		val b = RegionId("b")
		val two = doc.applied(EditCommand.AddRegion(a, rect, black)).applied(EditCommand.AddRegion(b, other, black))
		val updated = two.applied(EditCommand.UpdateRegion(a, other))
		assertEquals(listOf(a, b), updated.redactions.map { it.id })
	}

	@Test
	fun `every invalid command is rejected and leaves the document unchanged`() {
		val withA = doc.applied(EditCommand.AddRegion(a, rect, black))
		val foreign = PixelRect.within(ImageSize(4000, 4000), 3000, 3000, 3500, 3500)!!
		val tiny = PixelRect.within(size, 0, 0, 15, 300)!!
		val cases = listOf(
			doc to EditCommand.AddRegion(a, foreign, black) to EditError.RectOutsideSource(foreign),
			withA to EditCommand.AddRegion(a, other, black) to EditError.DuplicateRegion(a),
			doc to EditCommand.UpdateRegion(a, other) to EditError.RegionNotFound(a),
			withA to EditCommand.UpdateRegion(a, foreign) to EditError.RectOutsideSource(foreign),
			doc to EditCommand.RemoveRegion(a) to EditError.RegionNotFound(a),
			doc to EditCommand.SetCrop(tiny) to EditError.CropTooSmall(tiny),
			doc to EditCommand.SetCrop(foreign) to EditError.RectOutsideSource(foreign),
			doc to EditCommand.SetCrop(null) to EditError.NoChange,
			doc to EditCommand.Rotate(QuarterTurn.R0) to EditError.NoChange,
			doc to EditCommand.SelectPreset(PresetId.STORY_9_16) to EditError.NoChange,
			doc to EditCommand.SetStyle(Style.Default) to EditError.NoChange,
			withA to EditCommand.UpdateRegion(a, rect) to EditError.NoChange,
		)
		for ((input, expected) in cases) {
			val (document, command) = input
			assertEquals(expected, document.rejection(command), command.toString())
		}
	}

	@Test
	fun `crop preset style and rotation commands`() {
		val crop = PixelRect.within(size, 0, 100, 1080, 1100)!!
		assertEquals(crop, doc.applied(EditCommand.SetCrop(crop)).crop)
		assertEquals(PresetId.SQUARE_1_1, doc.applied(EditCommand.SelectPreset(PresetId.SQUARE_1_1)).preset)
		val style = Style.Default.copy(shadow = false, caption = Caption("hello"))
		assertEquals(style, doc.applied(EditCommand.SetStyle(style)).style)
		var rotated = doc
		repeat(4) { rotated = rotated.applied(EditCommand.Rotate(QuarterTurn.R90)) }
		assertEquals(QuarterTurn.R0, rotated.rotation)
		assertEquals(4, rotated.revision)
	}

	@Test
	fun `invalid styles and captions cannot be constructed`() {
		val failures = listOf(
			{ Style.Default.copy(paddingFraction = 0.3f) },
			{ Style.Default.copy(cornerRadiusFraction = -0.1f) },
			{ Caption("x".repeat(121)) },
			{ Caption("   ") },
			{ Background.LinearGradient(OpaqueColor.Black, OpaqueColor.Black, 360) },
		)
		for (build in failures) {
			assertTrue(runCatching { build() }.exceptionOrNull() is IllegalArgumentException)
		}
	}
}
