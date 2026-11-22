package io.github.michalkonwiak.snipmood.render

import android.graphics.Typeface
import io.github.michalkonwiak.snipmood.core.TextBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TextCardRendererTest {
	@Test
	fun blocksAreDrawnInOrderInsideTheCardAndBlankOnesAreSkipped() {
		val blocks = listOf(
			TextBlock("Ustawienia", heading = true),
			TextBlock("Wyświetlacz Jasność, tryb ciemny", heading = false),
			TextBlock("   ", heading = false),
			TextBlock("Zażółć gęślą jaźń. " + "Długi akapit, który się zawija. ".repeat(8), heading = false),
		)
		val rendered = TextCardRenderer.render(blocks, RebuildOptions(), Typeface.DEFAULT)
		assertEquals(3, rendered.blocks.size)
		assertTrue(rendered.blocks.zipWithNext().all { (a, b) -> a.bottom <= b.top })
		assertTrue(rendered.blocks.all { it.left >= 56f && it.right <= TextCardRenderer.WIDTH - 56f })
		assertTrue(rendered.blocks.last().height() > 3 * 40f)
		assertTrue(rendered.bitmap.height >= rendered.blocks.last().bottom.toInt())
	}
}
