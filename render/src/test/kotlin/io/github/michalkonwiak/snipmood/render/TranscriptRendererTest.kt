package io.github.michalkonwiak.snipmood.render

import android.graphics.Color
import android.graphics.Typeface
import io.github.michalkonwiak.snipmood.core.Side
import io.github.michalkonwiak.snipmood.core.Transcript
import io.github.michalkonwiak.snipmood.core.TranscriptItem.Message
import io.github.michalkonwiak.snipmood.core.TranscriptItem.Separator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TranscriptRendererTest {
	private val chat = Transcript(
		listOf(
			Separator("Wczoraj"),
			Message(Side.THEM, "hej, widzimy się jutro?"),
			Message(Side.THEM, "Zażółć gęślą jaźń. " + "To jest bardzo długa wiadomość, która musi się zawinąć w kilka linii. ".repeat(3)),
			Message(Side.ME, "jasne"),
			Message(Side.ME, "o 18:30 pod kinem"),
			Message(Side.THEM, "ok"),
		),
	)

	private fun render(options: RebuildOptions = RebuildOptions()) = TranscriptRenderer.render(chat, options, Typeface.DEFAULT)

	@Test
	fun textStaysInsideBubblesAndSidesSitAtTheirEdges() {
		val placed = render().placed
		assertEquals(5, placed.size)
		for (p in placed) {
			assertTrue("text ${p.text} outside bubble ${p.bubble}", p.bubble.contains(p.text))
			val side = (p.item as Message).side
			if (side == Side.ME) assertEquals(TranscriptRenderer.WIDTH - 56f, p.bubble.right, 0.5f)
			else assertTrue(p.bubble.left < TranscriptRenderer.WIDTH / 2f)
			assertTrue("bubble too wide: ${p.bubble}", p.bubble.width() <= TranscriptRenderer.WIDTH * 0.7f + 1)
		}
		assertTrue(placed.zipWithNext().all { (a, b) -> a.bubble.bottom <= b.bubble.top })
	}

	@Test
	fun theLongMessageWrapsAndTheBitmapFitsTheConversation() {
		val rendered = render()
		val long = rendered.placed.first { (it.item as Message).text.startsWith("Zażółć") }
		assertTrue(long.text.height() > 3 * 40f)
		assertTrue(rendered.bitmap.height >= rendered.placed.last().bubble.bottom.toInt())
		assertEquals(TranscriptRenderer.WIDTH, rendered.bitmap.width)
	}

	@Test
	fun separatorsAreHiddenUnlessAskedFor() {
		assertTrue(render().placed.none { it.item is Separator })
		assertEquals(1, render(RebuildOptions(showSeparators = true)).placed.count { it.item is Separator })
	}

	@Test
	fun textIsActuallyDrawnInEveryBubble() {
		val rendered = render()
		for (p in rendered.placed) {
			val bubbleColor = rendered.bitmap.getPixel(p.bubble.left.toInt() + 6, p.bubble.centerY().toInt())
			var ink = 0
			for (y in p.text.top.toInt() until p.text.bottom.toInt() step 2) for (x in p.text.left.toInt() until p.text.right.toInt() step 2) {
				if (rendered.bitmap.getPixel(x, y) != bubbleColor) ink++
			}
			assertTrue("no text drawn in ${p.item}", ink > 20)
		}
		assertEquals(Color.alpha(rendered.bitmap.getPixel(0, 0)), 255)
	}

	@Test
	fun groupSpeakersGetTheirOwnNamesAndRuns() {
		val group = Transcript(
			listOf(
				Message(Side.THEM, "hej wszystkim", 0),
				Message(Side.THEM, "kto idzie?", 1),
				Message(Side.THEM, "ja!", 1),
				Message(Side.ME, "ja też"),
			),
		)
		val placed = TranscriptRenderer.render(group, RebuildOptions(speakerNames = listOf("", "Ola")), Typeface.DEFAULT).placed
		assertEquals(4, placed.size)
		// A new speaker starts a new run, so the gap before "kto idzie?" is wider than between Ola's two messages.
		val gapNewSpeaker = placed[1].bubble.top - placed[0].bubble.bottom
		val gapSameSpeaker = placed[2].bubble.top - placed[1].bubble.bottom
		assertTrue(gapNewSpeaker > gapSameSpeaker)
		assertEquals("Person A", RebuildOptions().nameOf(0))
		assertEquals("Person C", RebuildOptions().nameOf(2))
		assertEquals("Ola", RebuildOptions(speakerNames = listOf("", "Ola")).nameOf(1))
	}
}
