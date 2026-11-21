package io.github.michalkonwiak.snipmood

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FirstRunTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val context = InstrumentationRegistry.getInstrumentation().targetContext

	@Before
	fun resetFirstRun() {
		context.getSharedPreferences("snipmood_settings", Context.MODE_PRIVATE).edit().clear().commit()
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
	}

	@After
	fun cleanUp() {
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
	}

	@Test
	fun shownOnFirstLaunchOnly() {
		ActivityScenario.launch(MainActivity::class.java).use {
			waitForText("Got it")
			compose.onNodeWithText("Your screenshots stay on your phone. Snipmood has no internet access.").assertIsDisplayed()
			compose.onNodeWithText("Got it").assertIsDisplayed().performClick()
			compose.onNodeWithText("Pick a screenshot").assertIsDisplayed()
		}
		ActivityScenario.launch(MainActivity::class.java).use {
			waitForText("Pick a screenshot")
			assertEquals(0, compose.onAllNodesWithTextCount("Got it"))
		}
	}

	@Test
	fun onboardingHeadingStaysOutsideSystemBarsAndCutouts() {
		ActivityScenario.launch(MainActivity::class.java).use { scenario ->
			waitForText("Before you start")
			val heading = compose.onNodeWithText("Before you start").fetchSemanticsNode().boundsInWindow
			scenario.onActivity { activity ->
				val insets = requireNotNull(ViewCompat.getRootWindowInsets(activity.window.decorView))
					.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
				assertTrue("Heading starts at ${heading.top}px, safe area starts at ${insets.top}px", heading.top >= insets.top)
				assertTrue("Heading starts at ${heading.left}px, safe area starts at ${insets.left}px", heading.left >= insets.left)
			}
		}
	}

	@Test
	fun sharedImageOpensRightAfterFirstRun() {
		val uri = insertImage()
		val share = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, uri)
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		ActivityScenario.launch<MainActivity>(share).use {
			waitForText("Got it")
			compose.onNodeWithText("Got it").performClick()
			compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithContentDescriptionCount("Imported screenshot") == 1 }
		}
	}

	@Test
	fun canBeReopenedFromHome() {
		ActivityScenario.launch(MainActivity::class.java).use {
			waitForText("Got it")
			compose.onNodeWithText("Got it").performClick()
			compose.onNodeWithText("Privacy").performClick()
			compose.onNodeWithText("Check before you post. Snipmood can miss things.").performScrollTo().assertIsDisplayed()
		}
	}

	private fun waitForText(text: String) {
		compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodesWithTextCount(text) == 1 }
	}

	private fun insertImage(): Uri = FixtureProvider.uri("green-16x16.png")
}
