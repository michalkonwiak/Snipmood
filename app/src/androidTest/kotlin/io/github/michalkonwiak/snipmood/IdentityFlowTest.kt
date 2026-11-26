package io.github.michalkonwiak.snipmood

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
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
			compose.waitUntil(20_000) { compose.onAllNodesWithContentDescriptionCount("Settings") == 1 }
			compose.onNodeWithContentDescription("Settings").performClick()
			compose.onNodeWithText("My Identity").performScrollTo().performClick()
			waitForText("Identifier")
			val original = "sample.draft@example.org"
			compose.onNodeWithText("Identifier").performTextInput(original)
			compose.onNodeWithText("Add rule").performScrollTo().performClick()
			showRule(original)
			compose.onNodeWithContentDescription("Edit rule").performScrollTo().performClick()
			compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
			compose.onNodeWithText("Identifier").performScrollTo().performTextReplacement(identifier)
			compose.onNodeWithText("Save rule").performScrollTo().performClick()
			showRule(identifier)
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
			waitForText("My Identity match")
			compose.onNodeWithText("1 of 3", substring = true).assertIsDisplayed()
			compose.onNodeWithText("Checked 16 of 16 kinds of details").performScrollTo().assertIsDisplayed().performClick()

			compose.onNodeWithText("My Identity").performScrollTo().performClick()
			showRule(identifier)
			compose.onNodeWithContentDescription("Delete rule").performScrollTo().performClick()
			compose.waitUntil(10_000) { !ruleFile.exists() }
			compose.onNodeWithContentDescription("Back").performClick()
			// The review is still there, and a new check uses the new rules.
			compose.onNodeWithText("Check again").performClick()
			waitForText("Email")
			compose.onNodeWithText("1 of 3", substring = true).assertIsDisplayed()
			compose.onNodeWithText("Checked 15 of 16 kinds of details").performScrollTo().assertIsDisplayed()
		}
	}

	/** The list is lazy, so a rule below the form of a short window exists only after scrolling. */
	private fun showRule(value: String) {
		compose.waitUntil(20_000) {
			runCatching { compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(value) and !hasSetTextAction()) }.isSuccess
		}
	}

	private fun click(text: String) = compose.onNodeWithText(text).performClick()

	private fun waitForText(text: String) {
		compose.waitUntil(20_000) { compose.onAllNodesWithTextCount(text) == 1 }
	}
}
