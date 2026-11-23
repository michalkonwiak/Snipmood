package io.github.michalkonwiak.snipmood

import android.content.Intent
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.view.WindowCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.settings.AppSettings
import io.github.michalkonwiak.snipmood.settings.Appearance
import java.io.File
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppearanceFlowTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val settings = AppSettings(context)

	@Before
	fun setUp() {
		settings.markFirstRunSeen()
		reset()
	}

	@After
	fun reset() {
		settings.setAppearance(Appearance.DARK)
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
	}

	@Test
	fun theThemeIsChosenInSettingsAndAppliesToTheEditorAndLaterLaunches() {
		ActivityScenario.launch(MainActivity::class.java).use { scenario ->
			openSettings()
			compose.onNodeWithText("Dark").assertIsSelected()
			compose.onNodeWithText("Light").performClick()
			compose.waitForIdle()
			compose.onNodeWithText("Light").assertIsSelected()
			scenario.onActivity { assertTrue(WindowCompat.getInsetsController(it.window, it.window.decorView).isAppearanceLightStatusBars) }
		}

		val intent = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, FixtureProvider.uri("white-540x1200.png"))
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		ActivityScenario.launch<MainActivity>(intent).use { scenario ->
			compose.waitUntil(15_000) { compose.onAllNodesWithContentDescriptionCount("Imported screenshot") == 1 }
			scenario.onActivity { assertTrue(WindowCompat.getInsetsController(it.window, it.window.decorView).isAppearanceLightStatusBars) }
		}

		ActivityScenario.launch(MainActivity::class.java).use { scenario ->
			openSettings()
			compose.onNodeWithText("Light").assertIsSelected()
			compose.onNodeWithText("Dark").performClick()
			compose.waitForIdle()
			scenario.onActivity { assertFalse(WindowCompat.getInsetsController(it.window, it.window.decorView).isAppearanceLightStatusBars) }
		}
	}

	private fun openSettings() {
		compose.waitUntil(10_000) { compose.onAllNodesWithContentDescriptionCount("Settings") == 1 }
		compose.onNodeWithContentDescription("Settings").performClick()
		compose.waitForIdle()
	}
}
