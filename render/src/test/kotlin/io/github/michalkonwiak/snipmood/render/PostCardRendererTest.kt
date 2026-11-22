package io.github.michalkonwiak.snipmood.render

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PostCardRendererTest {
	private val media = Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(30, 160, 90)) }

	@Test
	fun theMediaKeepsItsAspectRatioAndTheCaptionSitsBelowIt() {
		val post = PostCardRenderer.render(media, "Zażółć gęślą jaźń. " + "Długi podpis pod zdjęciem. ".repeat(6), RebuildOptions(), Typeface.DEFAULT)
		assertEquals(1350f / 1080f, post.media.height() / post.media.width(), 0.01f)
		val caption = post.caption!!
		assertTrue(caption.top > post.media.bottom)
		assertTrue(caption.height() > 3 * 40f)
		assertTrue(post.bitmap.height >= caption.bottom.toInt())
		assertEquals(Color.rgb(30, 160, 90), post.bitmap.getPixel(post.media.centerX().toInt(), post.media.centerY().toInt()))
	}

	@Test
	fun anEmptyCaptionLeavesNoTextAndTallMediaIsCapped() {
		val tall = Bitmap.createBitmap(500, 3000, Bitmap.Config.ARGB_8888)
		val post = PostCardRenderer.render(tall, "   ", RebuildOptions(showAvatars = false), Typeface.DEFAULT)
		assertNull(post.caption)
		assertTrue(post.media.height() <= 1600f + 1)
	}
}
