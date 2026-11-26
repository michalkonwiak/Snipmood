package io.github.michalkonwiak.snipmood.core

import io.github.michalkonwiak.snipmood.core.SensitiveCategory.ACCOUNT_NUMBER
import io.github.michalkonwiak.snipmood.core.SensitiveCategory.ADDRESS
import io.github.michalkonwiak.snipmood.core.SensitiveCategory.CARD_NUMBER
import io.github.michalkonwiak.snipmood.core.SensitiveCategory.EMAIL
import io.github.michalkonwiak.snipmood.core.SensitiveCategory.HANDLE
import io.github.michalkonwiak.snipmood.core.SensitiveCategory.INVITE_LINK
import io.github.michalkonwiak.snipmood.core.SensitiveCategory.ONE_TIME_CODE
import io.github.michalkonwiak.snipmood.core.SensitiveCategory.PASSWORD
import io.github.michalkonwiak.snipmood.core.SensitiveCategory.PESEL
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

	private fun line(text: String, top: Int = 0): RecognizedLine {
		var x = 0
		return RecognizedLine(
			text.split(" ").map { word ->
				val width = maxOf(1, word.length * 10)
				RecognizedWord(word, PixelRect.within(bounds, x, top, x + width, top + 20)!!).also { x += width + 10 }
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
	fun `codes, account numbers, and card numbers`() {
		val corpus = mapOf(
			"Twój kod to 482913" to listOf(ONE_TIME_CODE to "482913"),
			"Kod BLIK: 123 456 wazny 2 min" to listOf(ONE_TIME_CODE to "123 456"),
			"haslo SMS nr 1 do przelewu: 73920144" to listOf(ONE_TIME_CODE to "73920144"),
			"482-913 is your verification code" to listOf(ONE_TIME_CODE to "482-913"),
			"G-482913 is your code" to listOf(ONE_TIME_CODE to "G-482913"),
			"podaj PIN 4821 do karty *9921" to listOf(ONE_TIME_CODE to "4821"),
			"konto 61 1090 1014 0000 0712 1981 2874 dzieki" to listOf(ACCOUNT_NUMBER to "61 1090 1014 0000 0712 1981 2874"),
			"PL61109010140000071219812874" to listOf(ACCOUNT_NUMBER to "PL61109010140000071219812874"),
			"GB82 WEST 1234 5698 7654 32 OK" to listOf(ACCOUNT_NUMBER to "GB82 WEST 1234 5698 7654 32"),
			"karta 4111 1111 1111 1111 12/27" to listOf(CARD_NUMBER to "4111 1111 1111 1111"),
		)
		for ((text, expected) in corpus) assertEquals(expected, found(text), text)
	}

	@Test
	fun `other numbers near a cue are not codes`() {
		for (text in listOf(
			"kod pocztowy 00-950 Warszawa",
			"kod rabatowy 2026",
			"postal code 12345",
			"zaplac BLIK 1500 zł",
			"kod wazny do 12:30",
			"kod z 24.11.2026",
			"kod wyslano w dniu 24 listopada 2026",
			"kodeks 1234",
			"zamowienie 12345678",
			"spinka 4821",
		)) {
			assertTrue(found(text).none { it.first == ONE_TIME_CODE }, "$text: ${found(text)}")
		}
		assertEquals(listOf(PHONE to "600 700 800"), found("BLIK na telefon 600 700 800"))
	}

	@Test
	fun `PESEL numbers with a valid date and check digit`() {
		val corpus = mapOf(
			"PESEL: 44051401359" to listOf(PESEL to "44051401359"),
			"mój pesel 02270803624, dzięki" to listOf(PESEL to "02270803624"),
			"05212904564" to listOf(PESEL to "05212904564"),
			"ID 85123101236 ok" to listOf(PESEL to "85123101236"),
		)
		for ((text, expected) in corpus) assertEquals(expected, found(text), text)
		assertEquals(DetectionConfidence.HIGH, TextMatchers.find(line("44051401359"), bounds).single().confidence)
	}

	@Test
	fun `a PESEL that fails its check is proposed only next to the word PESEL`() {
		val misread = TextMatchers.find(line("PESEL 44051401358"), bounds).single()
		assertEquals(PESEL to "44051401358", misread.category to misread.text)
		assertEquals(DetectionConfidence.MEDIUM, misread.confidence)
		// A valid check digit on a day that does not exist, and eleven digits that are not a PESEL.
		for (text in listOf("nr 90022912344", "zamówienie 44051401358", "440514013591", "4405140135")) {
			assertTrue(found(text).none { it.first == PESEL }, "$text: ${found(text)}")
		}
	}

	@Test
	fun `passwords and codes with letters right after their name`() {
		val corpus = mapOf(
			// A closing mark is dropped from the text, and the cover still takes the whole word.
			"Hasło: Kot2026!" to listOf(PASSWORD to "Kot2026"),
			"twoje haslo to xq7Lp9" to listOf(PASSWORD to "xq7Lp9"),
			"password is Summer#24" to listOf(PASSWORD to "Summer#24"),
			"kod: AB7K9Q, nie podawaj" to listOf(PASSWORD to "AB7K9Q"),
			"Hasło: Kwiatuszek" to listOf(PASSWORD to "Kwiatuszek"),
			"pwd=s3cret" to listOf(PASSWORD to "s3cret"),
		)
		for ((text, expected) in corpus) assertEquals(expected, found(text), text)
		assertEquals(DetectionConfidence.HIGH, TextMatchers.find(line("Hasło: Kot2026!"), bounds).single().confidence)
		assertEquals(DetectionConfidence.MEDIUM, TextMatchers.find(line("Hasło: Kwiatuszek"), bounds).single().confidence)
		assertEquals(DetectionConfidence.MEDIUM, TextMatchers.find(line("hasło xq7Lp9"), bounds).single().confidence)
	}

	@Test
	fun `talk about passwords is not a password`() {
		for (text in listOf(
			"zmień hasło do konta",
			"hasło jest bezpieczne",
			"hasło zostało zmienione",
			"Twoje hasło wygasło",
			"password reset link sent",
			"kod pocztowy 00-950",
			"code review tomorrow",
			"podaj kod z SMS",
			"kodem QR zapłacisz",
			"pinezka 12",
		)) {
			assertTrue(found(text).none { it.first == PASSWORD }, "$text: ${found(text)}")
		}
		assertEquals(listOf(ONE_TIME_CODE to "482913"), found("Twój kod to 482913"))
	}

	@Test
	fun `street addresses and postal codes with a town`() {
		val corpus = mapOf(
			"mieszkam na ul. Kwiatowej 12/3, wpadnij" to listOf(ADDRESS to "ul. Kwiatowej 12/3"),
			"Adres: ul. Jana Pawła II 7 m. 12" to listOf(ADDRESS to "ul. Jana Pawła II 7 m. 12"),
			"al. 3 Maja 5a" to listOf(ADDRESS to "al. 3 Maja 5a"),
			"os. Piastów 14" to listOf(ADDRESS to "os. Piastów 14"),
			"Plac Wolności 2" to listOf(ADDRESS to "Plac Wolności 2"),
			"00-950 Warszawa" to listOf(ADDRESS to "00-950 Warszawa"),
			"ul. Długa 5, 31-001 Kraków" to listOf(ADDRESS to "ul. Długa 5", ADDRESS to "31-001 Kraków"),
			"I live at 221B Baker Street now" to listOf(ADDRESS to "221B Baker Street"),
			"send it to 12 Oak Rd." to listOf(ADDRESS to "12 Oak Rd"),
		)
		for ((text, expected) in corpus) assertEquals(expected, found(text), text)
		assertEquals(DetectionConfidence.HIGH, TextMatchers.find(line("ul. Kwiatowa 12"), bounds).single().confidence)
		assertEquals(DetectionConfidence.MEDIUM, TextMatchers.find(line("00-950 Warszawa"), bounds).single().confidence)
	}

	@Test
	fun `streets without a number and ordinary words are not addresses`() {
		for (text in listOf(
			"idę na ulicę po zakupy",
			"spotkajmy się na placu zabaw o 12",
			"ul. Kwiatowa jest zamknięta",
			"pl. 5",
			"kupiłam 12 jajek",
			"2 Big Macs",
			"the 3 Little Pigs",
			"wynik 12-345 dla nas",
			"Allegro 12 zł",
		)) {
			assertTrue(found(text).none { it.first == ADDRESS }, "$text: ${found(text)}")
		}
	}

	@Test
	fun `dates are not phone numbers`() {
		for (text in listOf(
			"spotkanie 24.11.2026 o 12:30",
			"termin 24/11/2026",
			"data 2026-11-24",
			"od 01.12.2026 do 15.12.2026",
			"wyslano 24-11-2026",
			"24.11.26 r.",
			"November 24, 2026",
		)) {
			assertEquals(emptyList<Pair<SensitiveCategory, String>>(), found(text), text)
		}
		assertEquals(listOf(PHONE to "600 700 800"), found("24.11.2026 zadzwon 600 700 800"))
	}

	@Test
	fun `a misread account number is proposed with less confidence`() {
		assertEquals(DetectionConfidence.HIGH, TextMatchers.find(line("61 1090 1014 0000 0712 1981 2874"), bounds).single().confidence)
		val misread = TextMatchers.find(line("61 1090 1014 0000 0712 1981 2875"), bounds).single()
		assertEquals(ACCOUNT_NUMBER to DetectionConfidence.MEDIUM, misread.category to misread.confidence)
	}

	@Test
	fun `a number wrapped onto the next line is covered on both`() {
		fun pair(first: String, second: String, gap: Int = 5) =
			TextMatchers.findAll(listOf(line(first), line(second, 20 + gap)), bounds).map { matches -> matches.map { it.category to it.text } }
		assertEquals(
			listOf(listOf(ACCOUNT_NUMBER to "61 1090 1014 0000"), listOf(ACCOUNT_NUMBER to "0712 1981 2874")),
			pair("konto 61 1090 1014 0000", "0712 1981 2874 dzieki"),
		)
		assertEquals(listOf(listOf(CARD_NUMBER to "4111 1111"), listOf(CARD_NUMBER to "1111 1111")), pair("karta 4111 1111", "1111 1111"))
		assertEquals(listOf(emptyList(), listOf(ONE_TIME_CODE to "482913")), pair("Twój kod autoryzacyjny to", "482913. Nie podawaj go nikomu"))
		assertEquals(listOf(listOf(ONE_TIME_CODE to "482913"), emptyList()), pair("482913", "to Twój kod"))
		assertTrue(pair("Twój kod", "482913", gap = 80).flatten().none { it.first == ONE_TIME_CODE }, "too far apart to belong together")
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
		val pieces = listOf("a", "@", ".", "com", "+48", "600", "700", "800", "www.", "/", "x@y.pl", "discord.gg/", "12:30", "-", "(", ")", "ok", "@abc", "http://", "kod", "482913", "61", "1090", "PL61", "4111", "1111")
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
