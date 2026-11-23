package io.github.michalkonwiak.snipmood.editor

import android.graphics.Bitmap
import android.graphics.Color
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.Background
import io.github.michalkonwiak.snipmood.core.Caption
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.OpaqueColor
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.PresetId
import io.github.michalkonwiak.snipmood.core.RedactionMethod
import io.github.michalkonwiak.snipmood.core.RedactionRegion
import io.github.michalkonwiak.snipmood.core.RegionId
import io.github.michalkonwiak.snipmood.core.RenderTarget
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SourceFormat
import io.github.michalkonwiak.snipmood.core.SourceImage
import io.github.michalkonwiak.snipmood.core.Style
import io.github.michalkonwiak.snipmood.core.planRender
import io.github.michalkonwiak.snipmood.render.RenderExecutor
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TemplateGoldenTest {
	private val size = ImageSize(540, 1200)

	private fun chatScreenshot(): Bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888).apply {
		eraseColor(Color.rgb(245, 245, 248))
		val bubble = android.graphics.Canvas(this)
		val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
		for (row in 0 until 9) {
			val mine = row % 2 == 1
			paint.color = if (mine) Color.rgb(70, 110, 240) else Color.rgb(225, 225, 232)
			val top = 60f + row * 125f
			if (mine) bubble.drawRoundRect(200f, top, 510f, top + 90f, 30f, 30f, paint) else bubble.drawRoundRect(30f, top, 360f, top + 90f, 30f, 30f, paint)
		}
	}

	private fun document(preset: PresetId, style: Style) = EditDocument.empty(SourceImage(SessionId("golden"), size, SourceFormat.PNG, 1)).copy(
		preset = preset,
		style = style,
		redactions = listOf(RedactionRegion(RegionId("a"), PixelRect.within(size, 40, 70, 300, 130)!!, RedactionMethod.SolidFill(OpaqueColor.Black))),
	)

	private val gradient = Style.Default.copy(background = Background.LinearGradient(OpaqueColor(0xFF7F5AF0.toInt()), OpaqueColor(0xFFFF8E53.toInt()), 135))

	@Test
	fun storySquareAndChatCard() {
		val source = chatScreenshot()
		val font = ResourcesCompat.getFont(ApplicationProvider.getApplicationContext(), R.font.atkinson_hyperlegible_bold)!!
		for ((name, doc) in listOf(
			"Story" to document(PresetId.STORY_9_16, gradient),
			"Square" to document(PresetId.SQUARE_1_1, Style.Default),
			"ChatCard" to document(PresetId.CHAT_CARD, gradient.copy(shadow = false, cornerRadiusFraction = 0.08f)),
			"StoryCaption" to document(PresetId.STORY_9_16, gradient.copy(caption = Caption("Uważajcie, to oszustwo. Żadnych kodów, pokażcie to też dziadkom!"))),
		)) {
			RenderExecutor.execute(planRender(doc, RenderTarget.Export), source, font).captureRoboImage("src/test/snapshots/Template$name.png")
		}
	}
}
