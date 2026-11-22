package io.github.michalkonwiak.snipmood.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.render.PostCardRenderer
import io.github.michalkonwiak.snipmood.render.RebuildOptions
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Goldens of the neutral post card (SNIP-M7-004). The media is a generated gradient. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PostCardGoldenTest {
	private val font = ResourcesCompat.getFont(ApplicationProvider.getApplicationContext(), R.font.atkinson_hyperlegible_bold)!!
	private val media = Bitmap.createBitmap(1080, 1350, Bitmap.Config.ARGB_8888).also { bitmap ->
		val canvas = Canvas(bitmap)
		canvas.drawRect(0f, 0f, 1080f, 1350f, Paint().apply { shader = LinearGradient(0f, 0f, 0f, 1350f, Color.rgb(230, 120, 80), Color.rgb(60, 40, 140), Shader.TileMode.CLAMP) })
		canvas.drawCircle(700f, 500f, 220f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(250, 210, 120) })
	}
	private val caption = "zachód słońca nad jeziorem, najlepszy wieczór tego lata 🌅"

	@Test
	fun lightPostCard() = PostCardRenderer.render(media, caption, RebuildOptions(), font).bitmap.captureRoboImage("src/test/snapshots/RebuildPostLight.png")

	@Test
	fun darkPostCardWithoutHeader() =
		PostCardRenderer.render(media, caption, RebuildOptions(showAvatars = false, dark = true), font).bitmap.captureRoboImage("src/test/snapshots/RebuildPostDark.png")
}
