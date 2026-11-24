package io.github.michalkonwiak.snipmood.detect

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.core.ChatReader
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.MediaLocator
import io.github.michalkonwiak.snipmood.core.OpaqueColor
import io.github.michalkonwiak.snipmood.core.Pixels
import io.github.michalkonwiak.snipmood.core.RimLocator
import io.github.michalkonwiak.snipmood.core.ScreenClassifier
import io.github.michalkonwiak.snipmood.core.ScreenKind
import io.github.michalkonwiak.snipmood.core.Side
import io.github.michalkonwiak.snipmood.core.TranscriptItem.Message
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** A synthetic group chat over a wallpaper, read by the real OCR and the real detectors. */
@RunWith(AndroidJUnit4::class)
class WallpaperChatTest {
	private val w = 1080
	private val h = 2400
	private val centers = mutableListOf<Pair<Float, Float>>()

	private fun screenshot(): Bitmap {
		val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(bitmap)
		val paint = Paint(Paint.ANTI_ALIAS_FLAG)
		paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), Color.rgb(74, 90, 96), Color.rgb(16, 19, 28), Shader.TileMode.CLAMP)
		canvas.drawPaint(paint)
		paint.shader = null
		val random = Random(7)
		repeat(120) {
			val shade = 30 + random.nextInt(25)
			paint.color = Color.rgb(shade, shade - 4, shade - 6)
			paint.strokeWidth = 2f + random.nextInt(7)
			val x = random.nextInt(w).toFloat()
			val y = random.nextInt(h).toFloat()
			canvas.drawLine(x, y, x + random.nextInt(-250, 250), y + random.nextInt(-250, 250), paint)
		}
		fun text(value: String, x: Float, y: Float, size: Float, color: Int = Color.WHITE) {
			paint.color = color
			paint.textSize = size
			canvas.drawText(value, x, y, paint)
		}
		fun avatar(y: Float) {
			centers += 72f to y
			paint.color = Color.rgb(90 + random.nextInt(120), 90 + random.nextInt(90), 120)
			canvas.drawCircle(72f, y, 40f, paint)
			paint.color = Color.rgb(40, 30, 35)
			canvas.drawCircle(72f, y - 8, 17f, paint)
		}
		fun bubble(value: String, top: Float, color: Int = Color.rgb(37, 38, 43), face: Boolean = true) {
			paint.textSize = 46f
			val right = 146f + 2 * 30f + paint.measureText(value)
			paint.color = color
			canvas.drawRoundRect(146f, top, right, top + 100f, 46f, 46f, paint)
			text(value, 176f, top + 66f, 46f)
			if (face) avatar(top + 60f)
		}
		text("kot", 190f, 372f, 36f)
		bubble("Kiedy nowy wyjazd", 396f)
		text("ten co zawsze gubi mape", 190f, 640f, 36f)
		bubble("Gdzie jest film", 664f)
		text("ten co zawsze gubi mape replied to kot", 210f, 1000f, 36f)
		bubble("Kiedy nowy wyjazd", 1030f, Color.rgb(24, 25, 31), face = false)
		bubble("Giewont", 1138f)
		bubble("Pasuje wszystkim", 1400f)
		return bitmap
	}

	@Test
	fun aThemedChatIsReadAndItsAvatarsAreFound() {
		val context = InstrumentationRegistry.getInstrumentation().targetContext
		val bitmap = screenshot()
		val size = ImageSize(w, h)
		val lines = ChatScanner(context).scan(bitmap)
		val pixels = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
		val kind = ScreenClassifier.classify(
			lines, size, OpaqueColor(Pixels.pageColor(pixels)), MediaLocator.find(pixels, w, h), avatars = RimLocator.find(pixels, w, h),
		)
		assertEquals("$lines", ScreenKind.CHAT, kind)
		assertEquals(
			listOf("Kiedy nowy wyjazd" to 0, "Gdzie jest film" to 1, "Giewont" to 1, "Pasuje wszystkim" to 1),
			ChatReader.read(lines, size).items.map { (it as Message).also { m -> assertEquals(Side.THEM, m.side) }.let { m -> m.text to m.speaker } },
		)
		val found = AvatarDetector().detect(bitmap).map { it.rect }
		for ((x, y) in centers) {
			assertTrue("$x,$y in $found", found.any { it.left <= x - 38 && it.right >= x + 38 && it.top <= y - 38 && it.bottom >= y + 38 })
		}
		assertEquals("$found", centers.size, found.size)
	}
}
