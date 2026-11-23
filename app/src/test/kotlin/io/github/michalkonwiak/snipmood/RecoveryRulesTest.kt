package io.github.michalkonwiak.snipmood

import android.graphics.Bitmap
import io.github.michalkonwiak.snipmood.core.EditHistory
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SessionState
import io.github.michalkonwiak.snipmood.core.SourceFormat
import io.github.michalkonwiak.snipmood.core.SourceImage
import io.github.michalkonwiak.snipmood.editor.Previews
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Rules that decide what is worth keeping and where removed things go back. */
@RunWith(RobolectricTestRunner::class)
class RecoveryRulesTest {
	private val source = SourceImage(SessionId("00000000-0000-4000-8000-000000000001"), ImageSize(40, 80), SourceFormat.PNG, 10)

	private fun open(revision: Long, exporting: Boolean): HomeState.Open {
		val history = EditHistory.of(EditHistory.start(source).current.copy(revision = revision))
		val editing = SessionState.Editing(source, history)
		return HomeState.Open(if (exporting) SessionState.Exporting(editing) else editing, Previews.render(Bitmap.createBitmap(40, 80, Bitmap.Config.ARGB_8888), history.current, template = true))
	}

	@Test
	fun anEditIsWorthKeepingAlsoWhileItIsBeingExported() {
		assertEquals(true, open(revision = 1, exporting = false).worthKeeping)
		assertEquals(true, open(revision = 1, exporting = true).worthKeeping)
		assertEquals(false, open(revision = 0, exporting = true).worthKeeping)
	}

	@Test
	fun removedMessagesGoBackBetweenTheirNeighborsAfterAnInsertion() {
		// From a b c d: c (place 2) is removed, then a (place 0). The list is b d.
		// Inserting x before d gives b x d, so undoing must give a b x d, then a b x c d or a b c x d.
		val places = shifted(listOf(2, 0), 1)
		val list = mutableListOf("b", "x", "d")
		list.add(places[1], "a")
		list.add(places[0], "c")
		assertEquals("a", list.first())
		assertEquals("d", list.last())
		assertEquals(setOf("b", "x", "c"), list.subList(1, 4).toSet())
		assertEquals("b", list[1])
		// Inserting x at the top moves every place down by one.
		assertEquals(listOf(3, 1), shifted(listOf(2, 0), 0))
	}
}
