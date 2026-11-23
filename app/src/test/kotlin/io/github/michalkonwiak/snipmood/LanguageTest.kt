package io.github.michalkonwiak.snipmood

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.michalkonwiak.snipmood.render.RebuildOptions
import io.github.michalkonwiak.snipmood.settings.AppLanguage
import io.github.michalkonwiak.snipmood.settings.Appearance
import io.github.michalkonwiak.snipmood.settings.Languages
import io.github.michalkonwiak.snipmood.settings.SettingsActions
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
class LanguageTest {
	@get:Rule
	val compose = createComposeRule()

	@Test
	fun languageTagsMapToTheSupportedLanguages() {
		assertEquals(AppLanguage.POLISH, AppLanguage.of("pl"))
		assertEquals(AppLanguage.POLISH, AppLanguage.of("pl-PL"))
		assertEquals(AppLanguage.ENGLISH, AppLanguage.of("en-GB"))
		assertEquals(AppLanguage.SYSTEM, AppLanguage.of("de-DE"))
		assertEquals(AppLanguage.SYSTEM, AppLanguage.of(null))
	}

	@Test
	fun savedLanguageReplacesThePhoneLanguageOnOlderAndroid() {
		// Android 12 and earlier have no per-app language, so Snipmood builds the activity context in the chosen one.
		val context = ApplicationProvider.getApplicationContext<Context>()
		assertEquals("Share the chat. Hide the rest.", context.getString(R.string.home_title))
		assertEquals("Pokaż rozmowę. Ukryj resztę.", Languages.localized(context, "pl").getString(R.string.home_title))
		assertEquals("Share the chat. Hide the rest.", Languages.localized(context, "en").getString(R.string.home_title))
	}

	@Test
	fun anonymousNamesUseTheInterfaceLanguage() {
		val options = RebuildOptions(person = "Osoba")
		assertEquals("Osoba A", options.nameOf(0))
		assertEquals("Osoba C", options.nameOf(2))
		assertEquals("Person B", RebuildOptions().nameOf(1))
	}

	@Test
	@Config(qualifiers = "pl-w411dp-h891dp-xxhdpi")
	fun homeInPolish() {
		compose.setContent { SnipmoodApp(false, {}, {}, HomeState.Idle(resumable = null), {}, {}, {}, {}, {}, appearance = Appearance.LIGHT) }
		compose.onNodeWithText("Pokaż rozmowę. Ukryj resztę.").assertIsDisplayed()
		compose.onNodeWithContentDescription("Ustawienia").assertIsDisplayed()
		compose.onRoot().captureRoboImage("src/test/snapshots/HomePolishLight.png")
	}

	@Test
	@Config(qualifiers = "pl-w411dp-h891dp-xxhdpi")
	fun firstRunInPolish() {
		compose.setContent { SnipmoodApp(true, {}, {}, HomeState.Idle(resumable = null), {}, {}, {}, {}, {}) }
		compose.onNodeWithText("Zakryj jednym ruchem").assertIsDisplayed()
		compose.onRoot().captureRoboImage("src/test/snapshots/FirstRunPolish.png")
	}

	@Test
	fun settingsShowTheChosenLanguage() {
		compose.setContent {
			SnipmoodApp(
				false, {}, {}, HomeState.Idle(resumable = null), {}, {}, {}, {}, {},
				settingsVisible = true,
				settings = SettingsActions(language = AppLanguage.POLISH),
			)
		}
		compose.onNodeWithText("Polski").assertIsSelected()
		compose.onNodeWithText("Phone’s").assertIsDisplayed()
		compose.onRoot().captureRoboImage("src/test/snapshots/Settings.png")
	}
}
