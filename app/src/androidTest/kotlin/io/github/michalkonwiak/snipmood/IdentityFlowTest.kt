package io.github.michalkonwiak.snipmood

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.settings.AppSettings
import java.io.File
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IdentityFlowTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val ruleFile = File(context.noBackupFilesDir, "identity-rules")

	@Before
	fun setUp() {
		reset()
		AppSettings(context).markFirstRunSeen()
	}

	@After
	fun reset() {
		ruleFile.delete()
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
	}

	@Test
	fun encryptedRuleSurvivesRelaunchAndStopsMatchingAfterDeletion() {
		val identifier = "sample.one@example.com"
		ActivityScenario.launch(MainActivity::class.java).use {
			waitForText("My Identity")
			click("My Identity")
			waitForText("Identifier")
			val original = "sample.draft@example.org"
			compose.onNodeWithText("Identifier").performTextInput(original)
			compose.onNodeWithText("Add rule").performScrollTo().performClick()
			waitForText(original)
			compose.onNodeWithText("Edit rule").performScrollTo().performClick()
			compose.onNodeWithText("Identifier").performScrollTo().performTextReplacement(identifier)
			compose.onNodeWithText("Save rule").performScrollTo().performClick()
			waitForText(identifier)
			assertTrue(ruleFile.isFile)
			assertFalse(ruleFile.readBytes().decodeToString().contains(identifier))
		}

		val intent = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, FixtureProvider.uri("smart-hide.png"))
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		ActivityScenario.launch<MainActivity>(intent).use {
			waitForText("Smart Hide")
			click("Smart Hide")
			waitForText("1 of 3 · My Identity match")
			compose.onNodeWithText("Checked 10 · Failed 0 · Not checked 0").assertIsDisplayed()

			compose.onNodeWithText("My Identity").performScrollTo().performClick()
			waitForText(identifier)
			compose.onNodeWithText("Delete rule").performScrollTo().performClick()
			compose.waitUntil(10_000) { !ruleFile.exists() }
			click("Back")
			click("Smart Hide")
			waitForText("1 of 3 · Email")
			compose.onNodeWithText("Checked 9 · Failed 0 · Not checked 1").assertIsDisplayed()
		}
	}

	private fun click(text: String) = compose.onNodeWithText(text).performClick()

	private fun waitForText(text: String) {
		compose.waitUntil(20_000) { compose.onAllNodesWithTextCount(text) == 1 }
	}
}
