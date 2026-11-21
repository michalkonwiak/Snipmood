package io.github.michalkonwiak.snipmood

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.michalkonwiak.snipmood.core.EditHistory
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.OpaqueColor
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.RedactionMethod
import io.github.michalkonwiak.snipmood.core.RedactionRegion
import io.github.michalkonwiak.snipmood.core.RegionId
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SessionState
import io.github.michalkonwiak.snipmood.core.SourceFormat
import io.github.michalkonwiak.snipmood.core.SourceImage
import io.github.michalkonwiak.snipmood.editor.Previews
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class SnipmoodAppScreenshotTest {
	@get:Rule
	val compose = createComposeRule()

	@Test
	fun openScreenshot() {
		val preview = Bitmap.createBitmap(270, 600, Bitmap.Config.ARGB_8888).apply {
			for (y in 0 until 600) for (x in 0 until 270) setPixel(x, y, if ((y / 50) % 2 == 0) Color.rgb(40, 60 + x / 3, 200) else Color.rgb(190, 60 + x / 3, 80))
		}
		val source = SourceImage(SessionId("00000000-0000-4000-8000-000000000001"), ImageSize(1080, 2400), SourceFormat.PNG, 1000)
		val region = RedactionRegion(RegionId("a"), PixelRect.within(source.size, 200, 500, 800, 700)!!, RedactionMethod.SolidFill(OpaqueColor.Black))
		val history = EditHistory.of(EditHistory.start(source).current.copy(redactions = listOf(region), revision = 1))
		val state = HomeState.Open(SessionState.Editing(source, history), Previews.render(preview, history.current, template = true), selected = region.id)
		compose.setContent { SnipmoodApp(false, {}, {}, state, onPickScreenshot = {}, onResume = {}, onClose = {}, onExport = {}, onShare = {}) }
		compose.onRoot().captureRoboImage("src/test/snapshots/OpenScreenshot.png")
	}

	@Test
	fun firstRun() {
		compose.setContent { SnipmoodApp(true, {}, {}, HomeState.Idle(resumable = null), {}, {}, {}, {}, {}) }
		compose.onRoot().captureRoboImage("src/test/snapshots/FirstRun.png")
	}

	@Test
	fun appNameScreen() {
		compose.setContent { SnipmoodApp(false, {}, {}, HomeState.Idle(resumable = null), onPickScreenshot = {}, onResume = {}, onClose = {}, onExport = {}, onShare = {}) }
		compose.onRoot().captureRoboImage("src/test/snapshots/SnipmoodApp.png")
	}
}
