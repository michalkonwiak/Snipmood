package io.github.michalkonwiak.snipmood.editor

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import io.github.michalkonwiak.snipmood.core.PresetId
import io.github.michalkonwiak.snipmood.core.Style
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class StylePanelTest {
	@get:Rule
	val compose = createComposeRule()

	private val presets = mutableListOf<PresetId>()
	private val styles = mutableListOf<Style>()

	private fun show(style: Style = Style.Default) {
		compose.setContent {
			androidx.compose.foundation.layout.Column {
				FormatPanel(PresetId.STORY_9_16, EditorActions(onPreset = { presets += it }))
				BackgroundPanel(style) { styles += it }
				FramePanel(style, {}) { styles += it }
				CaptionField(style, {}) { styles += it }
			}
		}
	}

	@Test
	fun presetChipSelectsThePreset() {
		show()
		compose.onNodeWithText("Square").performClick()
		assertEquals(listOf(PresetId.SQUARE_1_1), presets)
	}

	@Test
	fun backgroundSwatchChangesOnlyTheBackground() {
		show()
		compose.onNodeWithContentDescription("Sunset gradient").performClick()
		val sunset = backgroundOptions.single { it.name == io.github.michalkonwiak.snipmood.R.string.background_sunset }.background
		assertEquals(listOf(Style.Default.copy(background = sunset)), styles)
	}

	@Test
	fun eightGradientsAreOffered() {
		assertEquals(8, backgroundOptions.count { it.background is io.github.michalkonwiak.snipmood.core.Background.LinearGradient })
	}

	@Test
	fun sliderCommitsOneStyleChange() {
		show()
		compose.onNodeWithContentDescription("Padding").performSemanticsAction(SemanticsActions.SetProgress) { it(0.15f) }
		compose.waitForIdle()
		assertEquals(1, styles.size)
		assertEquals(0.15f, styles.single().paddingFraction, 0.001f)
	}

	@Test
	fun shadowSwitchTogglesTheShadow() {
		show(Style.Default.copy(shadow = true))
		compose.onNodeWithText("Shadow").assertExists()
		compose.onNode(androidx.compose.ui.test.isToggleable()).performClick()
		assertEquals(listOf(Style.Default.copy(shadow = false)), styles)
	}

	@Test
	fun typingACaptionAndPressingDoneCommitsIt() {
		show()
		compose.onNodeWithText("Caption").performTextInput("Zażółć gęślą jaźń")
		compose.onNode(hasText("Caption") and hasSetTextAction()).performImeAction()
		assertEquals(listOf(Style.Default.copy(caption = io.github.michalkonwiak.snipmood.core.Caption("Zażółć gęślą jaźń"))), styles)
	}

	@Test
	fun captionStopsAt120Characters() {
		show()
		compose.onNodeWithText("Caption").performTextInput("x".repeat(121))
		compose.onNodeWithText("0/120").assertExists()
		compose.onNodeWithText("Caption").performTextInput("y".repeat(120))
		compose.onNodeWithText("120/120").assertExists()
	}

	@Test
	fun clearingTheCaptionRemovesIt() {
		show(Style.Default.copy(caption = io.github.michalkonwiak.snipmood.core.Caption("old")))
		compose.onNodeWithText("old").performTextClearance()
		compose.onNode(hasText("Caption") and hasSetTextAction()).performImeAction()
		assertEquals(listOf(Style.Default), styles)
	}
}
