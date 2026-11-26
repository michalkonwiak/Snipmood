package io.github.michalkonwiak.snipmood

import android.view.WindowManager
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.settings.AppSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HideInRecentsTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val context = InstrumentationRegistry.getInstrumentation().targetContext

	@Before
	fun setUp() {
		AppSettings(context).markFirstRunSeen()
		reset()
	}

	@After
	fun reset() {
		context.getSharedPreferences("snipmood_settings", 0).edit().remove("hide_in_recents").commit()
	}

	@Test
	fun theScreensAreHiddenUntilTheUserAllowsThemAndTheChoiceSurvivesARestart() {
		ActivityScenario.launch(MainActivity::class.java).use { scenario ->
			assertSecure(scenario, true)
			openSettings()
			compose.onNodeWithText("Hide in recent apps").performScrollTo().assertIsOn().performClick().assertIsOff()
			assertSecure(scenario, false)
		}
		ActivityScenario.launch(MainActivity::class.java).use { scenario ->
			assertSecure(scenario, false)
			openSettings()
			compose.onNodeWithText("Hide in recent apps").performScrollTo().assertIsOff().performClick().assertIsOn()
			assertSecure(scenario, true)
			scenario.recreate()
			assertSecure(scenario, true)
		}
	}

	private fun assertSecure(scenario: ActivityScenario<MainActivity>, expected: Boolean) = scenario.onActivity {
		assertEquals(expected, it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
	}

	private fun openSettings() {
		compose.waitUntil(10_000) { compose.onAllNodesWithContentDescriptionCount("Settings") == 1 }
		compose.onNodeWithContentDescription("Settings").performClick()
		compose.waitForIdle()
	}
}
