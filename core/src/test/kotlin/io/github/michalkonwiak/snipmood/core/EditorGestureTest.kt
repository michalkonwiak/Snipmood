package io.github.michalkonwiak.snipmood.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EditorGestureTest {
	private val size = ImageSize(1000, 2000)
	private val transform = EditorProjection.of(ViewTransform.fit(size, ViewportSize(500f, 1000f)), size, crop = null, rotation = QuarterTurn.R0)
	private val rules = GestureRules(handleRadius = 24f, tapSlop = 8f)
	private val fill = OpaqueColor.Black
	private val a = RegionId("a")
	private val regionA = RedactionRegion(a, PixelRect.within(size, 100, 200, 300, 400)!!, RedactionMethod.SolidFill(fill))
	private val doc = EditDocument.empty(SourceImage(SessionId("s"), size, SourceFormat.PNG, 1)).copy(redactions = listOf(regionA))

	private fun run(selected: RegionId?, from: ViewPoint, to: ViewPoint): GestureResult =
		beginGesture(doc, selected, transform, from, rules).movedTo(to).finish(doc, transform, rules, fill) { RegionId("new") }

	private fun rect(l: Int, t: Int, r: Int, b: Int) = PixelRect.within(size, l, t, r, b)!!

	@Test
	fun `a drag on empty space adds one region in source pixels`() {
		val result = run(null, ViewPoint(200f, 300f), ViewPoint(260f, 350f))
		assertEquals(GestureResult.Command(EditCommand.AddRegion(RegionId("new"), rect(400, 600, 520, 700), RedactionMethod.SolidFill(fill))), result)
	}

	@Test
	fun `a drag backwards draws the same normalized rect`() {
		val result = run(null, ViewPoint(260f, 350f), ViewPoint(200f, 300f))
		assertEquals(rect(400, 600, 520, 700), ((result as GestureResult.Command).command as EditCommand.AddRegion).rect)
	}

	@Test
	fun `a drag past the image edge is clamped to the image`() {
		val result = run(null, ViewPoint(450f, 900f), ViewPoint(900f, 1500f))
		assertEquals(rect(900, 1800, 1000, 2000), ((result as GestureResult.Command).command as EditCommand.AddRegion).rect)
	}

	@Test
	fun `a short drag is a tap that selects the topmost region or clears the selection`() {
		assertEquals(GestureResult.Select(a), run(null, ViewPoint(100f, 150f), ViewPoint(105f, 154f)))
		assertEquals(GestureResult.Select(null), run(a, ViewPoint(400f, 800f), ViewPoint(402f, 801f)))
	}

	@Test
	fun `dragging an unselected region draws instead of moving it`() {
		val result = run(null, ViewPoint(100f, 150f), ViewPoint(140f, 190f))
		assertTrue((result as GestureResult.Command).command is EditCommand.AddRegion)
	}

	@Test
	fun `dragging the selected body moves it by the drag in source pixels`() {
		val result = run(a, ViewPoint(100f, 150f), ViewPoint(130f, 170f))
		assertEquals(GestureResult.Command(EditCommand.UpdateRegion(a, rect(160, 240, 360, 440))), result)
	}

	@Test
	fun `a move keeps the region size and stops at the image edge`() {
		val result = run(a, ViewPoint(100f, 150f), ViewPoint(-400f, -400f))
		assertEquals(GestureResult.Command(EditCommand.UpdateRegion(a, rect(0, 0, 200, 200))), result)
	}

	@Test
	fun `each corner handle resizes from that corner`() {
		val cases = listOf(
			Triple(ViewPoint(50f, 100f), ViewPoint(30f, 80f), rect(60, 160, 300, 400)),
			Triple(ViewPoint(150f, 100f), ViewPoint(180f, 80f), rect(100, 160, 360, 400)),
			Triple(ViewPoint(50f, 200f), ViewPoint(30f, 230f), rect(60, 200, 300, 460)),
			Triple(ViewPoint(150f, 200f), ViewPoint(180f, 230f), rect(100, 200, 360, 460)),
		)
		for ((corner, target, expected) in cases) {
			assertEquals(GestureResult.Command(EditCommand.UpdateRegion(a, expected)), run(a, corner, target), corner.toString())
		}
	}

	@Test
	fun `dragging a corner past the opposite corner flips into a normalized rect`() {
		val result = run(a, ViewPoint(50f, 100f), ViewPoint(200f, 250f))
		assertEquals(GestureResult.Command(EditCommand.UpdateRegion(a, rect(300, 400, 400, 500))), result)
	}

	@Test
	fun `the middle of a small region moves it even inside handle reach`() {
		val small = RedactionRegion(a, rect(100, 200, 140, 240), RedactionMethod.SolidFill(fill))
		val document = doc.copy(redactions = listOf(small))
		val gesture = beginGesture(document, a, transform, ViewPoint(60f, 110f), rules)
		assertTrue(gesture is Gesture.Move, gesture.toString())
	}

	@Test
	fun `a handle wins over the body when both are under the finger`() {
		val gesture = beginGesture(doc, a, transform, ViewPoint(60f, 110f), rules)
		assertEquals(Handle.TOP_LEFT, (gesture as Gesture.Resize).handle)
	}

	@Test
	fun `a move blocked by the image edge changes nothing`() {
		val corner = RedactionRegion(a, rect(0, 0, 200, 200), RedactionMethod.SolidFill(fill))
		val atEdge = doc.copy(redactions = listOf(corner))
		val result = beginGesture(atEdge, a, transform, ViewPoint(50f, 50f), rules)
			.movedTo(ViewPoint(10f, 10f))
			.finish(atEdge, transform, rules, fill) { RegionId("x") }
		assertEquals(GestureResult.Nothing, result)
	}

	private val rotated = EditorProjection.of(ViewTransform.fit(ImageSize(2000, 1000), ViewportSize(1000f, 500f)), size, crop = null, rotation = QuarterTurn.R90)

	@Test
	fun `drawing on a rotated view stores the rect in source space`() {
		val result = beginGesture(doc, null, rotated, ViewPoint(100f, 100f), rules).movedTo(ViewPoint(200f, 150f))
			.finish(doc, rotated, rules, fill) { RegionId("new") }
		assertEquals(rect(200, 1600, 300, 1800), ((result as GestureResult.Command).command as EditCommand.AddRegion).rect)
	}

	@Test
	fun `moving right on a quarter-turned view moves the region up in source space`() {
		val center = rotated.toViewport(ViewPoint(200f, 300f))
		val result = beginGesture(doc, a, rotated, center, rules).movedTo(ViewPoint(center.x + 50f, center.y))
			.finish(doc, rotated, rules, fill) { RegionId("x") }
		assertEquals(GestureResult.Command(EditCommand.UpdateRegion(a, rect(100, 100, 300, 300))), result)
	}

	@Test
	fun `crop mode turns gestures on the crop rect into SetCrop`() {
		val cropped = doc.copy(crop = rect(0, 0, 500, 1000))
		val editing = cropped.asCropEditing()
		assertEquals(listOf(rect(0, 0, 500, 1000)), editing.redactions.map { it.rect })
		val resized = beginGesture(editing, CROP_REGION_ID, transform, ViewPoint(250f, 500f), rules).movedTo(ViewPoint(300f, 600f))
			.finish(editing, transform, rules, fill) { RegionId("x") }
		assertEquals(EditCommand.SetCrop(rect(0, 0, 600, 1200)), resized.asCropCommand())
		val drawn = beginGesture(editing, CROP_REGION_ID, transform, ViewPoint(400f, 800f), rules).movedTo(ViewPoint(450f, 900f))
			.finish(editing, transform, rules, fill) { RegionId("x") }
		assertEquals(EditCommand.SetCrop(rect(800, 1600, 900, 1800)), drawn.asCropCommand())
		assertEquals(null, GestureResult.Select(null).asCropCommand())
	}

	@Test
	fun `drawing on the template view maps through the placement into source space`() {
		val story = doc.copy(redactions = emptyList(), style = Style.Default.copy(paddingFraction = 0.1f))
		val frame = editorFrame(story, template = true)
		assertEquals(ImageSize(1080, 1920), frame.size)
		val projection = EditorProjection.of(ViewTransform.fit(frame.size, ViewportSize(540f, 960f)), story, frame)
		val placement = layout(story).placement
		val start = projection.toViewport(ViewPoint(200f, 400f))
		val end = projection.toViewport(ViewPoint(600f, 800f))
		assertTrue(start.x > placement.left / 2 && start.y > placement.top / 2, "$start inside the padding")
		val result = beginGesture(story, null, projection, start, rules).movedTo(end).finish(story, projection, rules, fill) { RegionId("t") }
		assertEquals(rect(200, 400, 600, 800), ((result as GestureResult.Command).command as EditCommand.AddRegion).rect)
	}
}
