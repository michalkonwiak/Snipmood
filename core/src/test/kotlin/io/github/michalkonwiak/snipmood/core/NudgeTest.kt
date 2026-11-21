package io.github.michalkonwiak.snipmood.core

import io.kotest.property.Arb
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NudgeTest {
	private val size = ImageSize(1000, 2000)
	private val doc = EditDocument.empty(SourceImage(SessionId("s"), size, SourceFormat.PNG, 1))
	private fun rect(l: Int, t: Int, r: Int, b: Int) = PixelRect.within(size, l, t, r, b)!!

	@Test
	fun `centered cover sits in the middle of the visible area`() {
		assertEquals(rect(333, 917, 666, 1083), doc.centeredCoverRect())
		assertEquals(rect(200, 192, 300, 208), doc.copy(crop = rect(100, 100, 400, 300)).centeredCoverRect())
	}

	@Test
	fun `moves follow the screen direction at every rotation`() {
		val r = rect(400, 900, 600, 1100)
		val step = doc.nudgeStep()
		assertEquals(25, step)
		assertEquals(rect(400, 875, 600, 1075), doc.nudged(r, Nudge.UP))
		assertEquals(rect(425, 900, 625, 1100), doc.nudged(r, Nudge.RIGHT))
		val rotated = doc.copy(rotation = QuarterTurn.R90)
		for (nudge in listOf(Nudge.UP, Nudge.DOWN, Nudge.LEFT, Nudge.RIGHT)) {
			val moved = rotated.nudged(r, nudge)!!
			val mapping = contentMapping(size, null, QuarterTurn.R90)
			val before = mapping.toOutput(ViewPoint(r.left.toFloat(), r.top.toFloat()))
			val after = mapping.toOutput(ViewPoint(moved.left.toFloat(), moved.top.toFloat()))
			val (dx, dy) = after.x - before.x to after.y - before.y
			when (nudge) {
				Nudge.UP -> assertTrue(dy < 0 && dx == 0f, "$nudge $dx $dy")
				Nudge.DOWN -> assertTrue(dy > 0 && dx == 0f, "$nudge $dx $dy")
				Nudge.LEFT -> assertTrue(dx < 0 && dy == 0f, "$nudge $dx $dy")
				else -> assertTrue(dx > 0 && dy == 0f, "$nudge $dx $dy")
			}
		}
	}

	@Test
	fun `grow and shrink change every side and stop at a minimum size`() {
		assertEquals(rect(375, 875, 625, 1125), doc.nudged(rect(400, 900, 600, 1100), Nudge.GROW))
		assertEquals(rect(425, 925, 575, 1075), doc.nudged(rect(400, 900, 600, 1100), Nudge.SHRINK))
		assertNull(doc.nudged(rect(400, 900, 450, 950), Nudge.SHRINK))
	}

	@Test
	fun `nudged rects always stay inside the image`() = runTest {
		checkAll(10_000, Arb.int(0..999), Arb.int(0..1999), Arb.int(1..1000), Arb.int(1..2000), Arb.enum<Nudge>(), Arb.enum<QuarterTurn>()) { l, t, w, h, nudge, turn ->
			val r = PixelRect.within(size, l, t, l + w, t + h) ?: return@checkAll
			val moved = doc.copy(rotation = turn).nudged(r, nudge) ?: return@checkAll
			assertTrue(moved.left >= 0 && moved.top >= 0 && moved.right <= 1000 && moved.bottom <= 2000)
			if (nudge != Nudge.GROW && nudge != Nudge.SHRINK && r.width < 1000 && r.height < 2000) {
				assertEquals(r.width, moved.width)
				assertEquals(r.height, moved.height)
			}
		}
	}
}
