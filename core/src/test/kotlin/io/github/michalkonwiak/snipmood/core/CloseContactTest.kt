package io.github.michalkonwiak.snipmood.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class CloseContactTest {
	@Test
	fun numbersAreTypedTheWayPeopleWriteThem() {
		assertEquals("+48600100200", PhoneNumber.parse(" +48 600 100 200 ")?.value)
		assertEquals("600100200", PhoneNumber.parse("600-100-200")?.value)
		assertEquals("226001002", PhoneNumber.parse("(22) 600.10.02")?.value)
		assertEquals("+12025550143", PhoneNumber.parse("+1 (202) 555-0143")?.value)
		assertEquals("112", PhoneNumber.parse("112")?.value)
	}

	@Test
	fun anythingElseIsNotANumber() {
		for (input in listOf("", " ", "12", "+", "600 100 200 ext 3", "600*100", "#600", "600+100", "+48 6001002003004005", "٦٠٠١٠٠٢٠٠", "tel:600100200")) {
			assertNull(PhoneNumber.parse(input), input)
		}
	}

	@Test
	fun aContactNeedsANameAndANumber() {
		val contact = CloseContact.create("  Ania  ", "600 100 200")
		assertEquals("Ania", contact?.name)
		assertEquals("600100200", contact?.phone?.value)
		assertNull(CloseContact.create(" ", "600100200"))
		assertNull(CloseContact.create("A".repeat(CloseContact.MAX_NAME_LENGTH + 1), "600100200"))
		assertNull(CloseContact.create("Ania\nKowalska", "600100200"))
		assertNull(CloseContact.create("Ania", "Ania"))
		assertEquals(CloseContact.create("Ania", "600100200"), CloseContact.create("Ania", "600-100-200"))
	}
}
