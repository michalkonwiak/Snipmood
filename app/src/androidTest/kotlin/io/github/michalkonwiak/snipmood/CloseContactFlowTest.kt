package io.github.michalkonwiak.snipmood

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.anyIntent
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasData
import androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.settings.AppSettings
import java.io.File
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CloseContactFlowTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val contactFile = File(context.noBackupFilesDir, "close-contact")

	@Before
	fun setUp() {
		reset()
		AppSettings(context).markFirstRunSeen()
	}

	@After
	fun reset() {
		contactFile.delete()
		File(context.noBackupFilesDir, "sessions").deleteRecursively()
	}

	@Test
	fun aCloseContactIsAddedCalledAskedAndRemoved() {
		ActivityScenario.launch(MainActivity::class.java).use {
			waitForText("Add a close person")
			compose.onNodeWithText("Add a close person").performScrollTo().performClick()
			waitForText("Phone number")
			compose.onNodeWithText("Name").performTextInput("Sample Person")
			compose.onNodeWithText("Phone number").performTextInput("12")
			compose.onNodeWithText("Save").performScrollTo().performClick()
			waitForText("Enter a phone number of 3 to 15 digits.")
			assertFalse(contactFile.exists())
			compose.onNodeWithText("12").performTextReplacement("+48 600 100 200")
			compose.onNodeWithText("Save").performScrollTo().performClick()
			waitForText("Sample Person")
			assertTrue(contactFile.isFile)
			assertFalse(contactFile.readBytes().decodeToString().contains("Sample"))

			Intents.init()
			try {
				intending(anyIntent()).respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, null))
				compose.onNodeWithText("Call").performScrollTo().performClick()
				intended(allOf(hasAction(Intent.ACTION_DIAL), hasData(Uri.fromParts("tel", "+48600100200", null))))
				compose.onNodeWithText("Ask them to call me").performScrollTo().performClick()
				intended(
					allOf(
						hasAction(Intent.ACTION_SENDTO),
						hasData(Uri.fromParts("smsto", "+48600100200", null)),
						hasExtra("sms_body", "Please call me when you can. I want to ask you about something."),
					),
				)
				assertTrue(Intents.getIntents().none { it.action == Intent.ACTION_CALL || it.action == Intent.ACTION_SEND })
			} finally {
				Intents.release()
			}
		}

		ActivityScenario.launch(MainActivity::class.java).use {
			waitForText("Sample Person")
			compose.onNodeWithContentDescription("Settings").performClick()
			compose.onNodeWithText("Close person").performScrollTo().performClick()
			waitForText("Remove close person")
			compose.onNodeWithText("Remove close person").performScrollTo().performClick()
			compose.waitUntil(10_000) { !contactFile.exists() }
			compose.onNodeWithContentDescription("Back").performClick()
			compose.onNodeWithContentDescription("Back").performClick()
			waitForText("Add a close person")
		}
	}

	private fun waitForText(text: String) {
		compose.waitUntil(20_000) { compose.onAllNodesWithTextCount(text) > 0 }
	}
}
