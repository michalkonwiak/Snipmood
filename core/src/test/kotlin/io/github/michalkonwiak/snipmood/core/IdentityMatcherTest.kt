package io.github.michalkonwiak.snipmood.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class IdentityMatcherTest {
	private val bounds = ImageSize(400, 40)

	private fun line(vararg words: String) = RecognizedLine(words.mapIndexed { index, word ->
		val left = index * 40
		RecognizedWord(word, PixelRect.within(bounds, left, 0, left + 30, 20)!!)
	})

	@Test
	fun `exact matching spans multiple words without matching their prefixes`() {
		val rule = PrivacyRule.create(RuleKind.EXACT_TEXT, "żółty fox")!!
		val screenshot = line("ŻÓŁTY", "Fox,", "żółty", "foxes")
		assertEquals(listOf(PixelRect.within(bounds, 0, 0, 70, 20)), IdentityMatcher.find(screenshot, bounds, listOf(rule)))
	}

	@Test
	fun `handles match without the at sign and skip email addresses and longer handles`() {
		val rule = PrivacyRule.create(RuleKind.HANDLE, "@Fixture")!!
		val duplicate = PrivacyRule.create(RuleKind.HANDLE, "fixture")!!
		val screenshot = line("@FIXTURE,", "fixture.", "other@fixture.net", "@fixture.other", "@fixtures")
		assertEquals(listOf(screenshot.words[0].box, screenshot.words[1].box), IdentityMatcher.find(screenshot, bounds, listOf(rule, duplicate)))
	}

	@Test
	fun `empty rules and malformed handles are rejected`() {
		assertNull(PrivacyRule.create(RuleKind.EXACT_TEXT, " "))
		assertNull(PrivacyRule.create(RuleKind.HANDLE, "@two handles"))
		assertNull(PrivacyRule.create(RuleKind.HANDLE, "@..."))
	}
}
