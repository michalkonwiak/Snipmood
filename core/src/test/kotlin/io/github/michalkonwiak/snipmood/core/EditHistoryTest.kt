package io.github.michalkonwiak.snipmood.core

import io.kotest.property.Arb
import io.kotest.property.arbitrary.choice
import io.kotest.property.arbitrary.constant
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.map
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EditHistoryTest {
	private val size = ImageSize(400, 800)
	private val start = EditHistory.start(SourceImage(SessionId("s"), size, SourceFormat.PNG, byteLength = 1))
	private val black = RedactionMethod.SolidFill(OpaqueColor.Black)

	private fun EditHistory.then(command: EditCommand): EditHistory = (commit(command) as HistoryOutcome.Changed).history

	private fun addRegion(n: Int) = EditCommand.AddRegion(RegionId("r$n"), PixelRect.within(size, n % 300, n % 700, n % 300 + 10, n % 700 + 10)!!, black)

	@Test
	fun `undo and redo across one hundred steps`() {
		var history = start
		val documents = mutableListOf(start.current)
		for (n in 1..100) {
			history = history.then(addRegion(n))
			documents += history.current
		}
		for (n in 99 downTo 0) {
			history = history.undo()!!
			assertEquals(documents[n].redactions, history.current.redactions)
		}
		assertNull(history.undo())
		for (n in 1..100) {
			history = history.redo()!!
			assertEquals(documents[n].redactions, history.current.redactions)
		}
		assertNull(history.redo())
	}

	@Test
	fun `the cap drops the oldest entry`() {
		var history = start
		for (n in 1..101) history = history.then(addRegion(n))
		repeat(100) { history = history.undo()!! }
		assertFalse(history.canUndo)
		assertEquals(1, history.current.redactions.size)
	}

	@Test
	fun `revision keeps rising through undo and redo`() {
		var history = start.then(addRegion(1)).then(addRegion(2))
		val seen = mutableListOf(history.current.revision)
		history = history.undo()!!.also { seen += it.current.revision }
		history = history.undo()!!.also { seen += it.current.revision }
		history = history.redo()!!.also { seen += it.current.revision }
		assertEquals(seen.sorted(), seen)
		assertEquals(seen.toSet().size, seen.size)
	}

	@Test
	fun `a new command after undo clears redo`() {
		val history = start.then(addRegion(1)).then(addRegion(2)).undo()!!.then(EditCommand.Rotate(QuarterTurn.R90))
		assertFalse(history.canRedo)
	}

	@Test
	fun `a rejected command leaves history unchanged`() {
		assertTrue(start.commit(EditCommand.RemoveRegion(RegionId("missing"))) is HistoryOutcome.Unchanged)
	}

	@Test
	fun `applying commands then undoing all of them returns the starting content`() = runTest {
		val command = Arb.choice(
			Arb.int(0..10_000).map { addRegion(it) },
			Arb.enum<QuarterTurn>().map { EditCommand.Rotate(it) },
			Arb.enum<PresetId>().map { EditCommand.SelectPreset(it) },
			Arb.int(16..400).map { side -> EditCommand.SetCrop(PixelRect.within(size, 0, 0, side, side)) },
			Arb.constant(EditCommand.SetCrop(null)),
		)
		checkAll(500, Arb.list(command, 1..40)) { commands ->
			var history = start
			var applied = 0
			for (c in commands) {
				val outcome = history.commit(c)
				if (outcome is HistoryOutcome.Changed) {
					history = outcome.history
					applied++
				}
			}
			repeat(minOf(applied, EditHistory.MAX_ENTRIES)) { history = history.undo()!! }
			if (applied <= EditHistory.MAX_ENTRIES) {
				assertEquals(start.current, history.current.copy(revision = start.current.revision))
			}
		}
	}
}
