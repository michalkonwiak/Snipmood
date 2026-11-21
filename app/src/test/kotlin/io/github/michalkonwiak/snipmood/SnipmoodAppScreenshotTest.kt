package io.github.michalkonwiak.snipmood

import androidx.compose.ui.test.junit4.v2.createComposeRule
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
	fun appNameScreen() {
		compose.setContent { SnipmoodApp(HomeState.Idle(resumable = null), onPickScreenshot = {}, onResume = {}, onClose = {}, onExport = {}, onShare = {}) }
		compose.onRoot().captureRoboImage("src/test/snapshots/SnipmoodApp.png")
	}
}
