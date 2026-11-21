package io.github.michalkonwiak.snipmood

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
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
	fun themePersistsAcrossLaunchesAndCanChangeDuringEditing() {
		ActivityScenario.launch(MainActivity::class.java).use { scenario ->
			waitForAppearance()
			choose("Light")
			assertAppearance("Light")
			scenario.onActivity { assertTrue(WindowCompat.getInsetsController(it.window, it.window.decorView).isAppearanceLightStatusBars) }
		}

		val intent = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, FixtureProvider.uri("white-540x1200.png"))
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		ActivityScenario.launch<MainActivity>(intent).use { scenario ->
			compose.waitUntil(15_000) { compose.onAllNodesWithContentDescriptionCount("Imported screenshot") == 1 }
			assertAppearance("Light")
			compose.onNodeWithContentDescription("Imported screenshot").runCustomAction("Add cover")
			choose("Dark")
			assertAppearance("Dark")
			compose.onNodeWithText("Delete cover").assertIsDisplayed()
			scenario.onActivity { assertFalse(WindowCompat.getInsetsController(it.window, it.window.decorView).isAppearanceLightStatusBars) }
		}

		ActivityScenario.launch(MainActivity::class.java).use {
			waitForAppearance()
			assertAppearance("Dark")
		}
	}

	private fun waitForAppearance() {
		compose.waitUntil(10_000) { compose.onAllNodesWithContentDescriptionCount("Appearance") == 1 }
	}

	private fun choose(name: String) {
		compose.onNodeWithContentDescription("Appearance").performClick()
		compose.onNodeWithText(name).performClick()
	}

	private fun assertAppearance(name: String) {
		compose.onNodeWithContentDescription("Appearance")
			.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, name))
	}
}
