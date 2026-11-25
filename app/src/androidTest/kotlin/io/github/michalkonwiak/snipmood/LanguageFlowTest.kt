package io.github.michalkonwiak.snipmood

import android.app.LocaleManager
import android.os.LocaleList
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.settings.AppSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Android 13 and later keep the language per app, so the phone settings and Snipmood show the same choice. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 33)
class LanguageFlowTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val locales = context.getSystemService(LocaleManager::class.java)

	@Before
	fun setUp() {
		AppSettings(context).markFirstRunSeen()
		reset()
	}

	@After
	fun reset() {
		InstrumentationRegistry.getInstrumentation().runOnMainSync { locales.applicationLocales = LocaleList.getEmptyLocaleList() }
	}

	@Test
	fun languageChangesNowFollowsThePhoneAgainAndSurvivesARestart() {
		ActivityScenario.launch(MainActivity::class.java).use {
			waitForDescription("Settings")
			compose.onNodeWithContentDescription("Settings").performClick()
			compose.onNodeWithText("Phone’s").assertIsSelected()

			compose.onNodeWithText("Polski").performClick()
			// The activity is recreated in Polish, and Settings stays open.
			waitForText("Ustawienia")
			compose.onNodeWithText("Polski").assertIsSelected()
			assertEquals("pl", locales.applicationLocales.toLanguageTags())
			// An export is labeled from the application context, so it has to follow too.
			assertEquals("Kopia ze Snipmood.", context.applicationContext.getString(R.string.export_label_copy))
		}

		ActivityScenario.launch(MainActivity::class.java).use {
			waitForText("Wybierz zrzut ekranu")
			compose.onNodeWithContentDescription("Ustawienia").performClick()
			compose.onNodeWithText("Z telefonu").performClick()
			waitForText("Settings")
			compose.onNodeWithText("Phone’s").assertIsSelected()
			assertEquals("", locales.applicationLocales.toLanguageTags())
		}
	}

	private fun waitForDescription(text: String) {
		compose.waitUntil(15_000) { compose.onAllNodesWithContentDescriptionCount(text) == 1 }
	}

	private fun waitForText(text: String) {
		compose.waitUntil(15_000) { compose.onAllNodesWithTextCount(text) == 1 }
	}
}
