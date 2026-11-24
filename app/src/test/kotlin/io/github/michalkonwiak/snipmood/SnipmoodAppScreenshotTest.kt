package io.github.michalkonwiak.snipmood

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.michalkonwiak.snipmood.core.Coverage
import io.github.michalkonwiak.snipmood.core.DetectionConfidence
import io.github.michalkonwiak.snipmood.core.DetectionFailure
import io.github.michalkonwiak.snipmood.core.DetectionFinding
import io.github.michalkonwiak.snipmood.core.DetectionRun
import io.github.michalkonwiak.snipmood.core.DetectorRef
import io.github.michalkonwiak.snipmood.core.FindingId
import io.github.michalkonwiak.snipmood.core.SensitiveCategory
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
import io.github.michalkonwiak.snipmood.editor.EditorActions
import io.github.michalkonwiak.snipmood.editor.Previews
import io.github.michalkonwiak.snipmood.settings.Appearance
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
	fun openScreenshot() = recordEditor(Appearance.DARK, "OpenScreenshot")

	@Test
	fun openScreenshotLight() = recordEditor(Appearance.LIGHT, "OpenScreenshotLight")

	@Test
	@Config(qualifiers = "w680dp-h320dp-land-xhdpi")
	fun shortWideEditorPutsToolsBesideTheImage() {
		recordEditor(Appearance.LIGHT, "WideEditorLight")
		val image = compose.onNodeWithContentDescription("Imported screenshot").fetchSemanticsNode().boundsInRoot
		val style = compose.onNodeWithText("Frame").fetchSemanticsNode().boundsInRoot
		assertTrue("Tools must be beside the image", style.left >= image.right)
	}

	private fun recordEditor(appearance: Appearance, name: String) {
		val preview = Bitmap.createBitmap(270, 600, Bitmap.Config.ARGB_8888).apply {
			for (y in 0 until 600) for (x in 0 until 270) setPixel(x, y, if ((y / 50) % 2 == 0) Color.rgb(40, 60 + x / 3, 200) else Color.rgb(190, 60 + x / 3, 80))
		}
		val source = SourceImage(SessionId("00000000-0000-4000-8000-000000000001"), ImageSize(1080, 2400), SourceFormat.PNG, 1000)
		val region = RedactionRegion(RegionId("a"), PixelRect.within(source.size, 200, 500, 800, 700)!!, RedactionMethod.SolidFill(OpaqueColor.Black))
		val history = EditHistory.of(EditHistory.start(source).current.copy(redactions = listOf(region), revision = 1))
		val state = HomeState.Open(SessionState.Editing(source, history), Previews.render(preview, history.current, template = true), selected = region.id)
		compose.setContent { SnipmoodApp(false, {}, {}, state, {}, {}, {}, {}, {}, appearance = appearance) }
		compose.onRoot().captureRoboImage("src/test/snapshots/$name.png")
	}

	@Test
	fun smartHideReviewsTheFocusedSuggestion() {
		val source = SourceImage(SessionId("00000000-0000-4000-8000-000000000001"), ImageSize(1080, 2400), SourceFormat.PNG, 1000)
		val history = EditHistory.start(source)
		val preview = Bitmap.createBitmap(270, 600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
		val detector = DetectorRef("fixture", "1")
		val email = DetectionFinding(FindingId("email"), SensitiveCategory.EMAIL, PixelRect.within(source.size, 200, 500, 800, 620)!!, DetectionConfidence.HIGH, detector)
		val phone = DetectionFinding(FindingId("phone"), SensitiveCategory.PHONE, PixelRect.within(source.size, 200, 760, 710, 880)!!, DetectionConfidence.MEDIUM, detector)
		val checked = setOf(email.category, phone.category)
		val failed = setOf(SensitiveCategory.URL)
		val run = DetectionRun.Completed(listOf(email, phone), Coverage(checked, failed, SensitiveCategory.entries.toSet() - checked - failed))
		val state = HomeState.Open(SessionState.Editing(source, history), Previews.render(preview, history.current, template = true), detection = run)
		val accepted = mutableListOf<FindingId>()
		compose.setContent {
			SnipmoodApp(false, {}, {}, state, {}, {}, {}, {}, {}, editor = EditorActions(onAcceptFinding = { accepted.add(it) }))
		}
		compose.onNodeWithText("Checked 2 of 13 kinds of details").assertIsDisplayed()
		compose.onNodeWithText("1 of 2", substring = true).assertIsDisplayed()
		compose.onRoot().captureRoboImage("src/test/snapshots/SmartHideReview.png")
		compose.onNodeWithContentDescription("Next").performClick()
		compose.onNodeWithText("2 of 2", substring = true).assertIsDisplayed()
		compose.onNodeWithText("Accept").performClick()
		assertEquals(listOf(phone.id), accepted)
	}

	@Test
	fun smartHideTimeoutOffersRetry() {
		val source = SourceImage(SessionId("timeout"), ImageSize(32, 32), SourceFormat.PNG, 1000)
		val history = EditHistory.start(source)
		val preview = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
		val state = HomeState.Open(
			SessionState.Editing(source, history),
			Previews.render(preview, history.current, template = true),
			detection = DetectionRun.Failed(DetectionFailure.TIMEOUT),
		)
		var retries = 0
		compose.setContent {
			SnipmoodApp(false, {}, {}, state, {}, {}, {}, {}, {}, editor = EditorActions(onScan = { retries++ }))
		}
		compose.onNodeWithText("The check timed out. No results are available.").assertIsDisplayed()
		compose.onNodeWithText("Try again").performClick()
		assertEquals(1, retries)
	}

	@Test
	fun firstRun() {
		compose.setContent { SnipmoodApp(true, {}, {}, HomeState.Idle(resumable = null), {}, {}, {}, {}, {}) }
		compose.onRoot().captureRoboImage("src/test/snapshots/FirstRun.png")
	}

	@Test
	fun appNameScreen() = recordHome(Appearance.DARK, "SnipmoodApp")

	@Test
	fun appNameScreenLight() = recordHome(Appearance.LIGHT, "SnipmoodAppLight")

	private fun recordHome(appearance: Appearance, name: String) {
		compose.setContent {
			SnipmoodApp(false, {}, {}, HomeState.Idle(resumable = null), {}, {}, {}, {}, {}, appearance = appearance)
		}
		compose.onRoot().captureRoboImage("src/test/snapshots/$name.png")
	}
}
