package io.github.michalkonwiak.snipmood

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.michalkonwiak.snipmood.ui.SnipmoodTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ExportPreviewScreenTest {
	@get:Rule
	val compose = createComposeRule()

	@Test
	fun showsTheExportWithTheNoteAndRoutesButtons() {
		val calls = mutableListOf<String>()
		val exported = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(127, 90, 240)) }
		compose.setContent {
			SnipmoodTheme {
				Surface {
					ExportPreviewScreen(
						exported, null,
						onBack = { calls += "back" },
						onShare = { calls += "share" },
						onSave = { calls += "save" },
						onSaveAsFile = { calls += "file" },
					)
				}
			}
		}
		compose.onNodeWithContentDescription("Exported image").assertExists()
		compose.onNodeWithText("This is the exact file. Zoom in to check the edges of your covers.").assertExists()
		compose.onRoot().captureRoboImage("src/test/snapshots/ExportPreview.png")
		compose.onNodeWithText("Share").performClick()
		compose.onNodeWithText("Save").performClick()
		compose.onNodeWithText("Save as file").performClick()
		compose.onNodeWithContentDescription("Back").performClick()
		assertEquals(listOf("share", "save", "file", "back"), calls)
	}
}
