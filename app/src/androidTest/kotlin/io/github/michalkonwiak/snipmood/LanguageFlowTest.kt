package io.github.michalkonwiak.snipmood

import android.app.LocaleManager
import android.os.LocaleList
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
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
			waitForText("Settings")
			compose.onNodeWithText("Settings").performClick()
			compose.onNodeWithText("Phone’s language").assertIsSelected()

			compose.onNodeWithText("Polski").performClick()
			// The activity is recreated in Polish, and Settings stays open.
			waitForText("Ustawienia")
			compose.onNodeWithText("Polski").assertIsSelected()
			assertEquals("pl", locales.applicationLocales.toLanguageTags())
		}

		ActivityScenario.launch(MainActivity::class.java).use {
			waitForText("Edytuj zrzut ekranu")
			compose.onNodeWithText("Ustawienia").performClick()
			compose.onNodeWithText("Jak w telefonie").performClick()
			waitForText("Settings")
			compose.onNodeWithText("Phone’s language").assertIsSelected()
			assertEquals("", locales.applicationLocales.toLanguageTags())
		}
	}

	private fun waitForText(text: String) {
		compose.waitUntil(15_000) { compose.onAllNodesWithTextCount(text) == 1 }
	}
}
