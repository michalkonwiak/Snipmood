package io.github.michalkonwiak.snipmood

import io.github.michalkonwiak.snipmood.render.RenderExecutor
import io.github.michalkonwiak.snipmood.export.labelText
import io.github.michalkonwiak.snipmood.core.CloseContact
import io.github.michalkonwiak.snipmood.core.planRender
import io.github.michalkonwiak.snipmood.core.RenderTarget
import android.graphics.Bitmap
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.michalkonwiak.snipmood.core.Coverage
import io.github.michalkonwiak.snipmood.core.DetectionConfidence
import io.github.michalkonwiak.snipmood.core.DetectionFinding
import io.github.michalkonwiak.snipmood.core.DetectionRun
import io.github.michalkonwiak.snipmood.core.DetectorRef
import io.github.michalkonwiak.snipmood.core.EditHistory
import io.github.michalkonwiak.snipmood.core.FindingId
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.OpaqueColor
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.PrivacyRule
import io.github.michalkonwiak.snipmood.core.RedactionMethod
import io.github.michalkonwiak.snipmood.core.RedactionRegion
import io.github.michalkonwiak.snipmood.core.RegionId
import io.github.michalkonwiak.snipmood.core.RuleKind
import io.github.michalkonwiak.snipmood.core.SensitiveCategory
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SessionState
import io.github.michalkonwiak.snipmood.core.SourceFormat
import io.github.michalkonwiak.snipmood.core.SourceImage
import io.github.michalkonwiak.snipmood.core.UserDecision
import io.github.michalkonwiak.snipmood.editor.Previews
import io.github.michalkonwiak.snipmood.help.ContactActions
import io.github.michalkonwiak.snipmood.help.ContactForm
import io.github.michalkonwiak.snipmood.help.ContactState
import io.github.michalkonwiak.snipmood.identity.IdentityState
import io.github.michalkonwiak.snipmood.settings.Appearance
import io.github.michalkonwiak.snipmood.settings.AppLanguage
import io.github.michalkonwiak.snipmood.settings.SettingsActions
import io.github.michalkonwiak.snipmood.ui.SnipmoodTheme
import java.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every screen on a made-up chat, as a phone user in Poland sees it. These are the images a design review looks at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "pl-w411dp-h891dp-xxhdpi")
@OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
class DesignGalleryTest {
	@get:Rule
	val compose = createComposeRule()

	private val font = ResourcesCompat.getFont(ApplicationProvider.getApplicationContext(), R.font.atkinson_hyperlegible_bold)!!
	private val chat = Transcript(
		listOf(
			TranscriptItem.Message(Side.THEM, "kochanie, masz chwilę?"),
			TranscriptItem.Message(Side.ME, "jasne babciu, co tam?"),
			TranscriptItem.Message(Side.THEM, "lekarz wyśle mi wyniki na hela@example.com"),
			TranscriptItem.Message(Side.ME, "super, zaraz pomogę"),
			TranscriptItem.Message(Side.THEM, "a mogę wysłać cioci zrzut? jest tam mój adres"),
			TranscriptItem.Message(Side.ME, "najpierw zakryj adres"),
			TranscriptItem.Message(Side.THEM, "dobrze, że pytam 😊"),
		),
	)
	private val screenshot: Bitmap by lazy { TranscriptRenderer.render(chat, ChatLook(themName = "Babcia"), font).bitmap }
	private val source by lazy { SourceImage(SessionId("00000000-0000-4000-8000-000000000001"), ImageSize(screenshot.width, screenshot.height), SourceFormat.PNG, 1000) }

	private fun history(covers: Boolean): EditHistory {
		val region = RedactionRegion(RegionId("a"), PixelRect.within(source.size, 146, 58, 280, 98)!!, RedactionMethod.SolidFill(OpaqueColor.Black))
		val second = region.copy(id = RegionId("b"), rect = PixelRect.within(source.size, 166, 488, 590, 548)!!)
		val start = EditHistory.start(source)
		return if (covers) EditHistory.of(start.current.copy(redactions = listOf(region, second), revision = 2)) else start
	}

	private fun editor(covers: Boolean = true, detection: DetectionRun = DetectionRun.NotRun): HomeState.Open {
		val history = history(covers)
		return HomeState.Open(
			SessionState.Editing(source, history),
			Previews.render(screenshot, history.current),
			selected = if (covers && detection == DetectionRun.NotRun) RegionId("b") else null,
			detection = detection,
		)
	}

	private fun show(
		state: HomeState = HomeState.Idle(resumable = null),
		appearance: Appearance = Appearance.DARK,
		intro: Boolean = false,
		settings: Boolean = false,
		identity: IdentityState = IdentityState.Closed,
		contact: ContactState = ContactState.Ready(null),
		contactVisible: Boolean = false,
		contactActions: ContactActions = ContactActions(),
		legal: Boolean = false,
	) = compose.setContent {
		SnipmoodApp(
			intro, {}, {}, state, {}, {}, {}, {}, {},
			appearance = appearance,
			identity = identity,
			contact = contact,
			contactVisible = contactVisible,
			contactActions = contactActions,
			legalVisible = legal,
			settingsVisible = settings,
			settings = SettingsActions(language = AppLanguage.SYSTEM),
		)
	}

	private fun capture(name: String) {
		compose.waitForIdle()
		compose.onRoot().captureRoboImage("src/test/snapshots/design/$name.png")
	}

	private fun tap(text: String) {
		// Not a touch: the ripple a touch leaves fades by the wall clock, so it would differ between runs.
		compose.onNode(hasText(text) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
		compose.waitForIdle()
	}

	private fun intro(appearance: Appearance, suffix: String) {
		show(appearance = appearance, intro = true)
		for (page in 1..3) {
			capture("Intro$page$suffix")
			if (page < 3) tap("Dalej")
		}
	}

	@Test
	fun introLight() = intro(Appearance.LIGHT, "Light")

	@Test
	fun introDark() = intro(Appearance.DARK, "Dark")

	@Test
	fun homeLight() {
		show(appearance = Appearance.LIGHT)
		capture("HomeLight")
	}

	@Test
	fun homeDark() {
		show()
		capture("HomeDark")
	}

	private val closePerson = requireNotNull(CloseContact.create("Helena Przykładowa", "+48 600 100 200"))

	@Test
	fun homeWithACloseContact() {
		show(appearance = Appearance.LIGHT, contact = ContactState.Ready(closePerson))
		capture("HomeContactLight")
	}

	/** A common phone, where the picture does not fit next to the card. The card sits above the main button. */
	@Test
	@Config(qualifiers = "pl-w393dp-h851dp-xxhdpi")
	fun homeWithACloseContactOnACommonPhone() {
		show(appearance = Appearance.LIGHT, contact = ContactState.Ready(closePerson))
		capture("HomeContactPhoneLight")
	}

	@Test
	fun homeWithACloseContactDark() {
		show(contact = ContactState.Ready(closePerson))
		capture("HomeContactDark")
	}

	@Test
	fun aPhoneWithoutADialerSaysSo() {
		show(contact = ContactState.Ready(closePerson), contactActions = ContactActions(call = { false }))
		tap("Zadzwoń")
		compose.onNodeWithText("Ten telefon nie ma aplikacji do dzwonienia.").assertExists()
	}

	@Test
	fun legalScreen() {
		show(appearance = Appearance.LIGHT, legal = true)
		compose.waitUntil(5_000) { compose.onAllNodesWithText("Atkinson Hyperlegible", substring = true).fetchSemanticsNodes().isNotEmpty() }
		capture("LegalLight")
		tap("Licencja Snipmood")
		compose.waitUntil(5_000) { compose.onAllNodesWithText("Apache License", substring = true).fetchSemanticsNodes().isNotEmpty() }
		capture("LegalLicenseLight")
	}

	@Test
	fun closeContactForm() {
		val form = ContactForm().apply { fill(closePerson) }
		show(appearance = Appearance.LIGHT, contact = ContactState.Ready(closePerson), contactVisible = true, contactActions = ContactActions(form = form))
		capture("ContactLight")
	}

	@Test
	fun closeContactWithAWrongNumber() {
		val form = ContactForm().apply {
			name = "Helena"
			number = "12"
		}
		show(contact = ContactState.Ready(null), contactVisible = true, contactActions = ContactActions(form = form))
		tap("Zapisz")
		capture("ContactInvalidDark")
	}

	@Test
	fun homeWithAnEditToContinue() {
		val thumbnail = Previews.burned(Bitmap.createScaledBitmap(screenshot, screenshot.width / 3, screenshot.height / 3, true), history(true).current)
		show(HomeState.Idle(SessionId("00000000-0000-4000-8000-000000000001"), thumbnail), Appearance.LIGHT)
		capture("HomeResumeLight")
	}

	@Test
	fun homeAfterAFailure() {
		show(HomeState.Failed(io.github.michalkonwiak.snipmood.core.FailureReason.CorruptImage))
		capture("HomeFailedDark")
	}

	@Test
	fun editorDark() {
		show(editor())
		capture("EditorCoverDark")
	}

	@Test
	fun editorLight() {
		show(editor(), Appearance.LIGHT)
		capture("EditorCoverLight")
	}

	@Test
	fun editorBeforeTheFirstCover() {
		show(editor(covers = false), Appearance.LIGHT)
		capture("EditorEmptyLight")
	}

	@Test
	fun editorMagnifierWhileDrawing() {
		show(editor(covers = false), Appearance.LIGHT)
		val canvas = compose.onNodeWithContentDescription("Zaimportowany zrzut ekranu")
		canvas.performTouchInput {
			down(percentOffset(0.3f, 0.56f))
			moveTo(percentOffset(0.5f, 0.58f))
			moveTo(percentOffset(0.68f, 0.6f))
		}
		capture("EditorMagnifierLight")
		canvas.performTouchInput { up() }
	}

	private fun dialog(name: String, appearance: Appearance, content: @androidx.compose.runtime.Composable () -> Unit) {
		compose.setContent { SnipmoodTheme(appearance) { content() } }
		compose.waitForIdle()
		com.github.takahirom.roborazzi.captureScreenRoboImage("src/test/snapshots/design/$name.png")
	}

	@Test
	fun editorZoomedIn() {
		show(editor(), Appearance.LIGHT)
		compose.onNodeWithContentDescription("Zaimportowany zrzut ekranu").performTouchInput { doubleClick(percentOffset(0.5f, 0.45f)) }
		capture("EditorZoomedLight")
	}

	@Test
	fun editorAdjustingEdges() {
		show(editor())
		compose.onNodeWithContentDescription("Zakrycia i powiększenie").performSemanticsAction(SemanticsActions.OnClick)
		compose.waitForIdle()
		tap("Dopasuj krawędzie")
		capture("EditorEdgesDark")
	}

	@Test
	fun canvasMenu() {
		show(editor(), Appearance.LIGHT)
		compose.onNodeWithContentDescription("Zakrycia i powiększenie").performSemanticsAction(SemanticsActions.OnClick)
		compose.waitForIdle()
		com.github.takahirom.roborazzi.captureScreenRoboImage("src/test/snapshots/design/EditorMenuLight.png")
	}

	@Test
	fun closeDialog() = dialog("DialogCloseLight", Appearance.LIGHT) {
		ChoiceDialog("Zostawić ten zrzut?", "Możesz do niego wrócić ze strony głównej.", "Zachowaj na później", "Odrzuć", {}, {}, {})
	}

	@Test
	fun editorCropping() {
		val editing = editor()
		show(editing.copy(cropping = true, selected = null, previews = Previews.render(screenshot, history(true).current)))
		capture("EditorCropDark")
	}

	@Test
	@Config(qualifiers = "pl-w1000dp-h700dp-land-xhdpi")
	fun editorOnATablet() {
		show(editor(), Appearance.LIGHT)
		capture("EditorTabletLight")
	}

	@Test
	fun largeText() {
		RuntimeEnvironment.setFontScale(2f)
		show(editor(), Appearance.LIGHT)
		capture("EditorLargeTextLight")
	}

	private fun completed(): DetectionRun.Completed {
		val detector = DetectorRef("fixture", "1")
		val findings = listOf(
			DetectionFinding(FindingId("email"), SensitiveCategory.EMAIL, PixelRect.within(source.size, 166, 488, 590, 548)!!, DetectionConfidence.HIGH, detector),
			DetectionFinding(FindingId("avatar"), SensitiveCategory.AVATAR, PixelRect.within(source.size, 50, 118, 132, 200)!!, DetectionConfidence.HIGH, detector),
			DetectionFinding(FindingId("name"), SensitiveCategory.MY_IDENTITY_MATCH, PixelRect.within(source.size, 146, 58, 280, 98)!!, DetectionConfidence.MEDIUM, detector),
		)
		val all = SensitiveCategory.entries.toSet()
		return DetectionRun.Completed(findings, Coverage(all, emptySet(), emptySet()))
	}

	@Test
	fun smartHideSuggestion() {
		show(editor(covers = false, detection = completed()))
		capture("SmartHideSuggestionDark")
	}

	@Test
	fun smartHideSuggestionLight() {
		show(editor(covers = false, detection = completed()), Appearance.LIGHT)
		capture("SmartHideSuggestionLight")
	}

	@Test
	fun smartHideAfterASkip() {
		val run = completed()
		val skipped = run.copy(findings = run.findings.map { if (it.id.value == "avatar") it.copy(decision = UserDecision.Rejected) else it })
		show(editor(covers = false, detection = skipped).copy(answers = listOf(setOf(FindingId("avatar")))), Appearance.LIGHT)
		capture("SmartHideSkippedLight")
	}

	@Test
	fun smartHideBatch() {
		show(editor(covers = false, detection = completed()))
		tap("Pokaż 2 pewniejsze sugestie")
		capture("SmartHideBatchDark")
	}

	@Test
	fun smartHideRunning() {
		show(editor(covers = false, detection = DetectionRun.Running(Instant.EPOCH)))
		capture("SmartHideRunningDark")
	}

	@Test
	fun smartHideNothingFound() {
		show(editor(covers = false, detection = completed().copy(findings = emptyList())))
		capture("SmartHideNothingDark")
	}

	@Test
	fun settingsLight() {
		show(appearance = Appearance.LIGHT, settings = true)
		capture("SettingsLight")
	}

	@Test
	fun settingsDark() {
		show(settings = true)
		capture("SettingsDark")
	}

	@Test
	fun identityWithRules() {
		val rules = listOfNotNull(PrivacyRule.create(RuleKind.EXACT_TEXT, "Helena Przykładowa"), PrivacyRule.create(RuleKind.HANDLE, "kuba.example"))
		show(appearance = Appearance.LIGHT, identity = IdentityState.Ready(rules))
		capture("IdentityLight")
	}

	@Test
	fun identityEmpty() {
		show(identity = IdentityState.Ready(emptyList()))
		capture("IdentityEmptyDark")
	}

	@Test
	fun croppingAnEdgeAtTheBorder() {
		val editing = editor()
		show(editing.copy(cropping = true, selected = null, previews = Previews.render(screenshot, history(true).current)))
		compose.onNodeWithContentDescription("Krawędzie przycięcia").performSemanticsAction(SemanticsActions.OnClick)
		compose.waitForIdle()
		tap("Lewa")
		capture("EditorCropEdgesDark")
	}

	private fun export(outcome: SaveOutcome?, appearance: Appearance, name: String) {
		val exported = RenderExecutor.execute(planRender(history(true).current, RenderTarget.Export), screenshot, labelText(ApplicationProvider.getApplicationContext()))
		compose.setContent {
			SnipmoodTheme(appearance) {
				androidx.compose.material3.Surface { ExportPreviewScreen(exported, outcome, {}, {}, {}, {}, covered = true) }
			}
		}
		capture(name)
	}

	@Test
	fun exportReady() = export(null, Appearance.DARK, "ExportDark")

	@Test
	fun exportSaved() = export(SaveOutcome.SAVED_TO_GALLERY, Appearance.LIGHT, "ExportSavedLight")
}
