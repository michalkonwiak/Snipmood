package io.github.michalkonwiak.snipmood.core

import io.github.michalkonwiak.snipmood.core.SensitiveCategory.EMAIL
import io.github.michalkonwiak.snipmood.core.SensitiveCategory.HANDLE
import io.github.michalkonwiak.snipmood.core.SensitiveCategory.INVITE_LINK
import io.github.michalkonwiak.snipmood.core.SensitiveCategory.PHONE
import io.github.michalkonwiak.snipmood.core.SensitiveCategory.URL
import io.kotest.property.Arb
import io.kotest.property.arbitrary.element
import io.kotest.property.arbitrary.list
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TextMatchersTest {
	private val bounds = ImageSize(4000, 200)

	private fun line(text: String): RecognizedLine {
		var x = 0
		return RecognizedLine(
			text.split(" ").map { word ->
				val width = maxOf(1, word.length * 10)
				RecognizedWord(word, PixelRect.within(bounds, x, 0, x + width, 20)!!).also { x += width + 10 }
			},
		)
	}

	private fun found(text: String): List<Pair<SensitiveCategory, String>> = TextMatchers.find(line(text), bounds).map { it.category to it.text }

	@Test
	fun `T-DET-MATCHERS corpus`() {
		val corpus = mapOf(
			"pisz na jan.kowalski@example.com dzieki" to listOf(EMAIL to "jan.kowalski@example.com"),
			"mail: Ola_99+test@sub.example.org." to listOf(EMAIL to "Ola_99+test@sub.example.org"),
			"zadzwon +48 600 700 800 jutro" to listOf(PHONE to "+48 600 700 800"),
			"moj numer 600-700-800" to listOf(PHONE to "600-700-800"),
			"albo 600 700 800 ok" to listOf(PHONE to "600 700 800"),
			"biuro (22) 123 45 67 czynne" to listOf(PHONE to "(22) 123 45 67"),
			"uk +44 7700 900123 test" to listOf(PHONE to "+44 7700 900123"),
			"join discord.gg/abc123 now" to listOf(INVITE_LINK to "discord.gg/abc123"),
			"grupa https://chat.whatsapp.com/Kx9 tutaj" to listOf(INVITE_LINK to "https://chat.whatsapp.com/Kx9"),
			"kanal t.me/example_chat" to listOf(INVITE_LINK to "t.me/example_chat"),
			"zobacz https://example.com/a?b=1, serio" to listOf(URL to "https://example.com/a?b=1"),
			"strona www.example.pl/strona!" to listOf(URL to "www.example.pl/strona"),
			"wejdz na example.com/promo teraz" to listOf(URL to "example.com/promo"),
			"oznacz @kuba_gamer99 i @ola.k" to listOf(HANDLE to "@kuba_gamer99", HANDLE to "@ola.k"),
			"napisz do @nick lub nick@example.net" to listOf(HANDLE to "@nick", EMAIL to "nick@example.net"),
		)
		for ((text, expected) in corpus) assertEquals(expected, found(text), text)
	}

	@Test
	fun `ordinary text matches nothing`() {
		for (text in listOf(
			"widzimy sie o 12:30 w sobote",
			"rok 2026 bedzie super",
			"mam 50% baterii",
			"ok. dzieki, na razie!",
			"@ samotna malpa",
			"wynik 3:1 dla nas",
			"plik raport.txt gotowy",
		)) {
			assertEquals(emptyList<Pair<SensitiveCategory, String>>(), found(text), text)
		}
	}

	@Test
	fun `a match box covers exactly the words it touches`() {
		val l = line("tel 600 700 800 ok")
		val match = TextMatchers.find(l, bounds).single()
		assertEquals(PixelRect.within(bounds, l.words[1].box.left, 0, l.words[3].box.right, 20), match.box)
	}

	@Test
	fun `valid numbers are high confidence and merely possible ones medium`() {
		assertEquals(DetectionConfidence.HIGH, TextMatchers.find(line("numer +48 600 700 800"), bounds).single().confidence)
		assertEquals(DetectionConfidence.MEDIUM, TextMatchers.find(line("numer +48 000 000 000"), bounds).single().confidence)
	}

	@Test
	fun `a national number from another country needs its region, and the longer reading wins`() {
		val text = "call 07700 900455 tonight"
		val plOnly = TextMatchers.find(line(text), bounds).filter { it.category == PHONE }.map { it.text }
		assertTrue("07700 900455" !in plOnly, "PL alone cannot read a UK national number: $plOnly")
		val withGb = TextMatchers.find(line(text), bounds, phoneRegions = listOf("PL", "GB"))
		assertEquals(listOf(PHONE to "07700 900455"), withGb.map { it.category to it.text })
		assertEquals(listOf(PHONE to "+48 600 700 800"), TextMatchers.find(line("numer +48 600 700 800"), bounds, listOf("GB", "PL")).map { it.category to it.text })
	}

	@Test
	fun `random text never throws, stays in bounds, and matches come from the line`() = runTest {
		val pieces = listOf("a", "@", ".", "com", "+48", "600", "700", "800", "www.", "/", "x@y.pl", "discord.gg/", "12:30", "-", "(", ")", "ok", "@abc", "http://")
		checkAll(5_000, Arb.list(Arb.element(pieces), 1..12)) { words ->
			val l = line(words.joinToString(" "))
			val matches = TextMatchers.find(l, bounds)
			for (m in matches) {
				assertTrue(m.box.right <= bounds.width && m.box.bottom <= bounds.height, "$m")
				assertTrue(m.text.isNotEmpty() && l.text.contains(m.text), "$m in ${l.text}")
			}
		}
	}
}
