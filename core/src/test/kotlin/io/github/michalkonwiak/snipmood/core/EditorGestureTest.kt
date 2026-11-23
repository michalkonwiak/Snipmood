package io.github.michalkonwiak.snipmood.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EditorGestureTest {
	private val size = ImageSize(1000, 2000)
	private val transform = EditorProjection.of(ViewTransform.fit(size, ViewportSize(500f, 1000f)), size, crop = null, rotation = QuarterTurn.R0)
	private val rules = GestureRules(handleRadius = 24f, tapSlop = 8f, minSize = 16f)
	private val fill = OpaqueColor.Black
	private val a = RegionId("a")
	private val regionA = RedactionRegion(a, PixelRect.within(size, 100, 200, 300, 400)!!, RedactionMethod.SolidFill(fill))
	private val doc = EditDocument.empty(SourceImage(SessionId("s"), size, SourceFormat.PNG, 1)).copy(redactions = listOf(regionA))

	private fun run(selected: RegionId?, from: ViewPoint, to: ViewPoint): GestureResult =
		beginGesture(doc, selected, transform, from, rules).movedTo(to).finish(doc, transform, rules, fill) { RegionId("new") }

	private fun rect(l: Int, t: Int, r: Int, b: Int) = PixelRect.within(size, l, t, r, b)!!

	@Test
	fun `a drag on empty space adds one region in source pixels and selects it`() {
		val result = run(null, ViewPoint(200f, 300f), ViewPoint(260f, 350f))
		assertEquals(GestureResult.Command(EditCommand.AddRegion(RegionId("new"), rect(400, 600, 520, 700), RedactionMethod.SolidFill(fill)), select = RegionId("new")), result)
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
	fun `dragging an unselected region moves it and selects it, with no tap first`() {
		val result = run(null, ViewPoint(100f, 150f), ViewPoint(130f, 170f))
		assertEquals(GestureResult.Command(EditCommand.UpdateRegion(a, rect(160, 240, 360, 440)), select = a), result)
	}

	@Test
	fun `a drag on overlapping regions moves the selected one, or else the topmost`() {
		val b = RegionId("b")
		val regionB = RedactionRegion(b, rect(200, 300, 400, 500), RedactionMethod.SolidFill(fill))
		val both = doc.copy(redactions = listOf(regionA, regionB))
		val overlap = ViewPoint(125f, 175f)
		assertEquals(b, (beginGesture(both, null, transform, overlap, rules) as Gesture.Move).region.id)
		assertEquals(a, (beginGesture(both, a, transform, overlap, rules) as Gesture.Move).region.id)
	}

	@Test
	fun `dragging the selected body moves it by the drag in source pixels`() {
		val result = run(a, ViewPoint(100f, 150f), ViewPoint(130f, 170f))
		assertEquals(GestureResult.Command(EditCommand.UpdateRegion(a, rect(160, 240, 360, 440)), select = a), result)
	}

	@Test
	fun `a move keeps the region size and stops at the image edge`() {
		val result = run(a, ViewPoint(100f, 150f), ViewPoint(-400f, -400f))
		assertEquals(GestureResult.Command(EditCommand.UpdateRegion(a, rect(0, 0, 200, 200)), select = a), result)
	}

	@Test
	fun `each of the eight handles resizes only its own edges`() {
		// Region a is 100..300 by 200..400 in source pixels, 50..150 by 100..200 on screen. Each drag is 20 px right and
		// 20 px down on screen, which is 40 source pixels.
		val cases = mapOf(
			ViewPoint(50f, 100f) to rect(140, 240, 300, 400),
			ViewPoint(100f, 100f) to rect(100, 240, 300, 400),
			ViewPoint(150f, 100f) to rect(100, 240, 340, 400),
			ViewPoint(150f, 150f) to rect(100, 200, 340, 400),
			ViewPoint(150f, 200f) to rect(100, 200, 340, 440),
			ViewPoint(100f, 200f) to rect(100, 200, 300, 440),
			ViewPoint(50f, 200f) to rect(140, 200, 300, 440),
			ViewPoint(50f, 150f) to rect(140, 200, 300, 400),
		)
		for ((handle, expected) in cases) {
			val to = ViewPoint(handle.x + 20f, handle.y + 20f)
			assertEquals(GestureResult.Command(EditCommand.UpdateRegion(a, expected), select = a), run(a, handle, to), handle.toString())
		}
	}

	@Test
	fun `a handle can be grabbed just outside the cover and follows the finger without jumping`() {
		val gesture = beginGesture(doc, a, transform, ViewPoint(40f, 90f), rules)
		assertEquals(Handle.TOP_LEFT, (gesture as Gesture.Resize).handle)
		val result = gesture.movedTo(ViewPoint(30f, 90f)).finish(doc, transform, rules, fill) { RegionId("x") }
		assertEquals(GestureResult.Command(EditCommand.UpdateRegion(a, rect(80, 200, 300, 400)), select = a), result)
	}

	@Test
	fun `a resize stops at the minimum size instead of flipping`() {
		val result = run(a, ViewPoint(50f, 100f), ViewPoint(200f, 250f))
		// 16 px on screen is 32 source pixels.
		assertEquals(GestureResult.Command(EditCommand.UpdateRegion(a, rect(268, 368, 300, 400)), select = a), result)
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
	fun `a move blocked by the image edge changes nothing and selects the region`() {
		val corner = RedactionRegion(a, rect(0, 0, 200, 200), RedactionMethod.SolidFill(fill))
		val atEdge = doc.copy(redactions = listOf(corner))
		val result = beginGesture(atEdge, a, transform, ViewPoint(50f, 50f), rules)
			.movedTo(ViewPoint(10f, 10f))
			.finish(atEdge, transform, rules, fill) { RegionId("x") }
		assertEquals(GestureResult.Select(a), result)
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
		assertEquals(GestureResult.Command(EditCommand.UpdateRegion(a, rect(100, 100, 300, 300)), select = a), result)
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

	private val trash = TrashZone(ViewPoint(250f, 940f), radius = 40f)

	@Test
	fun `dropping a dragged cover on the trash deletes it`() {
		val gesture = beginGesture(doc, null, transform, ViewPoint(100f, 150f), rules).movedTo(ViewPoint(260f, 930f))
		assertTrue(gesture.isOverTrash(trash, rules))
		assertEquals(GestureResult.Command(EditCommand.RemoveRegion(a)), gesture.finish(doc, transform, rules, fill, trash) { RegionId("x") })
	}

	@Test
	fun `a cover dropped next to the trash only moves`() {
		val gesture = beginGesture(doc, null, transform, ViewPoint(100f, 150f), rules).movedTo(ViewPoint(250f, 880f))
		assertEquals(false, gesture.isOverTrash(trash, rules))
		assertTrue((gesture.finish(doc, transform, rules, fill, trash) { RegionId("x") } as GestureResult.Command).command is EditCommand.UpdateRegion)
	}

	@Test
	fun `drawing or resizing over the trash never deletes`() {
		val drawn = beginGesture(doc, null, transform, ViewPoint(240f, 800f), rules).movedTo(ViewPoint(250f, 940f))
		assertEquals(false, drawn.isOverTrash(trash, rules))
		assertTrue((drawn.finish(doc, transform, rules, fill, trash) { RegionId("x") } as GestureResult.Command).command is EditCommand.AddRegion)
		val resized = beginGesture(doc, a, transform, ViewPoint(150f, 200f), rules).movedTo(ViewPoint(250f, 940f))
		assertEquals(false, resized.isOverTrash(trash, rules))
	}

	@Test
	fun `a cover smaller than the minimum can still be resized at the image edge`() {
		// A thin Smart Hide cover in the top left corner: 20 by 10 source pixels, with a minimum of 32.
		val thin = RedactionRegion(a, rect(0, 0, 20, 10), RedactionMethod.SolidFill(fill))
		val document = doc.copy(redactions = listOf(thin))
		for (handle in Handle.entries) for (delta in listOf(-30f, 30f)) {
			val at = transform.toViewport(handlePoint(thin.rect, handle))
			val resized = Gesture.Resize(thin, handle, at, ViewPoint(at.x + delta, at.y + delta)).currentRect(transform, rules)!!
			assertTrue(resized.width >= 20 && resized.height >= 10, "$handle $delta gave $resized")
		}
	}

	@Test
	fun `a cover picked up inside the trash area is moved, not deleted`() {
		val low = RedactionRegion(a, rect(400, 1800, 600, 1960), RedactionMethod.SolidFill(fill))
		val document = doc.copy(redactions = listOf(low))
		val gesture = beginGesture(document, null, transform, ViewPoint(250f, 940f), rules).movedTo(ViewPoint(250f, 925f))
		assertEquals(false, gesture.isOverTrash(trash, rules))
		assertTrue((gesture.finish(document, transform, rules, fill, trash) { RegionId("x") } as GestureResult.Command).command is EditCommand.UpdateRegion)
	}

	@Test
	fun `two fingers on a cover scale it around the point between them`() {
		// Region a is 50..150 by 100..200 on screen. The fingers spread to twice the distance around its middle.
		val move = beginGesture(doc, null, transform, ViewPoint(80f, 150f), rules)
		val scale = move.pinchedBy(ViewPoint(80f, 150f), ViewPoint(120f, 150f), transform, rules)!!
			.copy(currentA = ViewPoint(60f, 150f), currentB = ViewPoint(140f, 150f))
		assertEquals(
			GestureResult.Command(EditCommand.UpdateRegion(a, rect(0, 100, 400, 500)), select = a),
			scale.finish(doc, transform, rules, fill, trash) { RegionId("x") },
		)
		// Moving both fingers without spreading moves the cover.
		val shifted = scale.copy(currentA = ViewPoint(100f, 160f), currentB = ViewPoint(140f, 160f))
		assertEquals(rect(140, 220, 340, 420), shifted.currentRect(transform, rules))
	}

	@Test
	fun `a scaled cover stays inside the image and above the minimum`() {
		val scale = Gesture.Scale(regionA, ViewPoint(80f, 150f), ViewPoint(120f, 150f), ViewPoint(80f, 150f), ViewPoint(120f, 150f))
		assertEquals(rect(0, 0, 1000, 2000), scale.copy(currentA = ViewPoint(-5000f, 150f), currentB = ViewPoint(5000f, 150f)).currentRect(transform, rules))
		val smallest = scale.copy(currentA = ViewPoint(100f, 150f), currentB = ViewPoint(100f, 150f)).currentRect(transform, rules)!!
		assertEquals(32, smallest.width)
		assertEquals(32, smallest.height)
	}

	@Test
	fun `two fingers zoom the image unless both are on the same cover`() {
		val onCover = beginGesture(doc, a, transform, ViewPoint(100f, 150f), rules)
		assertEquals(null, onCover.pinchedBy(ViewPoint(100f, 150f), ViewPoint(400f, 800f), transform, rules))
		val drawing = beginGesture(doc, a, transform, ViewPoint(400f, 800f), rules)
		assertEquals(null, drawing.pinchedBy(ViewPoint(400f, 800f), ViewPoint(100f, 150f), transform, rules))
	}

	@Test
	fun `scrolling the view under a held cover carries the cover along`() {
		val view = ViewTransform.fit(size, ViewportSize(500f, 1000f)).zoomedTo(2f, ViewPoint(0f, 0f))
		fun projection(v: ViewTransform) = EditorProjection.of(v, size, crop = null, rotation = QuarterTurn.R0)
		val held = beginGesture(doc, null, projection(view), ViewPoint(200f, 300f), rules).movedTo(ViewPoint(495f, 300f))
		val before = held.currentRect(projection(view), rules)!!
		val scrolled = view.scrolledTowardEdge(held.currentView, band = 50f, step = 40f)
		assertTrue(scrolled.offsetX < view.offsetX && scrolled.offsetY == view.offsetY)
		val after = held.scrolledBy(scrolled.offsetX - view.offsetX, scrolled.offsetY - view.offsetY).currentRect(projection(scrolled), rules)!!
		// 36 px of scrolling at one screen pixel per source pixel moves the cover 36 source pixels further.
		assertEquals(before.left + 36, after.left)
		assertEquals(before.top, after.top)
	}

	@Test
	fun `a thin cover has one grip, and only drawn handles can be grabbed`() {
		val rules = rules.copy(thinSide = 36f, edgeRoom = 64f)
		val thin = RedactionRegion(a, rect(100, 200, 500, 240), RedactionMethod.SolidFill(fill))
		val document = doc.copy(redactions = listOf(thin))
		assertEquals(listOf(Handle.BOTTOM_RIGHT), visibleHandles(thin.rect, transform, rules))
		assertTrue(beginGesture(document, a, transform, ViewPoint(50f, 95f), rules) is Gesture.Draw)
		assertEquals(Handle.BOTTOM_RIGHT, (beginGesture(document, a, transform, ViewPoint(255f, 125f), rules) as Gesture.Resize).handle)
		// 200 by 50 px on screen: corners, and the long edges only.
		val wide = rect(100, 200, 500, 300)
		assertEquals(setOf(Handle.TOP_LEFT, Handle.TOP, Handle.TOP_RIGHT, Handle.BOTTOM_RIGHT, Handle.BOTTOM, Handle.BOTTOM_LEFT), visibleHandles(wide, transform, rules).toSet())
		// On a quarter turn the grip is still the one at the bottom right of the screen.
		val turned = visibleHandles(rect(100, 200, 120, 600), rotated, rules).single()
		val at = rotated.toViewport(handlePoint(rect(100, 200, 120, 600), turned))
		val area = rotated.viewportOf(rect(100, 200, 120, 600))
		assertEquals(area.right, at.x, 1f)
		assertEquals(area.bottom, at.y, 1f)
	}

	@Test
	fun `the place of a cover follows what the user sees`() {
		assertEquals(Place(-1, -1), doc.placeOf(rect(0, 0, 100, 100)))
		assertEquals(Place(0, 1), doc.placeOf(rect(450, 1800, 550, 1900)))
		assertEquals(Place(1, -1), doc.copy(rotation = QuarterTurn.R90).placeOf(rect(0, 0, 100, 100)))
	}

	@Test
	fun `a crop edge moves on the side the user sees, at any rotation`() {
		val full = rect(0, 0, 1000, 2000)
		assertEquals(rect(0, 25, 1000, 2000), doc.withEdgeMoved(full, Handle.TOP, 25, 16))
		assertEquals(null, doc.withEdgeMoved(full, Handle.TOP, -25, 16))
		assertEquals(rect(0, 1, 1000, 2000), doc.withEdgeMoved(full, Handle.TOP, 1, 16))
		// Turned once, the left edge of the source is on top of the screen. The mapping the canvas uses agrees.
		val turned = doc.copy(rotation = QuarterTurn.R90)
		val moved = turned.withEdgeMoved(full, Handle.TOP, 25, 16)!!
		assertEquals(rect(25, 0, 1000, 2000), moved)
		assertTrue(contentMapping(size, null, QuarterTurn.R90).toOutput(moved).top > 0f)
	}

	@Test
	fun `two covers can hide a spot together, and a gap of one pixel does not`() {
		val spot = rect(100, 100, 300, 200)
		assertEquals(true, spot.isHiddenBy(listOf(rect(50, 50, 200, 250), rect(200, 90, 400, 210))))
		assertEquals(false, spot.isHiddenBy(listOf(rect(50, 50, 200, 250), rect(201, 90, 400, 210))))
		assertEquals(false, spot.isHiddenBy(emptyList()))
	}

	@Test
	fun `a suggestion is done once the part the crop leaves is covered`() {
		val spot = rect(200, 350, 600, 450)
		assertEquals(true, doc.shows(spot))
		// Region a covers 100..300 by 200..400. Cropped to it, nothing of the spot shows.
		assertEquals(false, doc.copy(crop = rect(100, 200, 300, 400)).shows(spot))
		assertEquals(true, doc.copy(crop = rect(100, 200, 400, 400)).shows(spot))
		assertEquals(false, doc.copy(crop = rect(700, 700, 900, 900)).shows(spot))
	}
}
