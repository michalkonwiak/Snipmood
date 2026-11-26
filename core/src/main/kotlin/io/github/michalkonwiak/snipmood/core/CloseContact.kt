package io.github.michalkonwiak.snipmood.core

/** Digits with an optional leading plus, as a dialer takes them. */
@JvmInline
value class PhoneNumber private constructor(val value: String) {
	companion object {
		const val MIN_DIGITS = 3
		const val MAX_DIGITS = 15
		private const val SEPARATORS = " -.()/"

		/** Accepts what people type: spaces, dashes, dots, slashes, and brackets between digits. */
		fun parse(input: String): PhoneNumber? {
			val trimmed = input.trim()
			val plus = trimmed.startsWith("+")
			val rest = if (plus) trimmed.drop(1) else trimmed
			if (rest.any { !it.isAsciiDigit() && it !in SEPARATORS }) return null
			val digits = rest.filter { it.isAsciiDigit() }
			if (digits.length !in MIN_DIGITS..MAX_DIGITS) return null
			return PhoneNumber(if (plus) "+$digits" else digits)
		}

		private fun Char.isAsciiDigit() = this in '0'..'9'
	}
}

/** The one person the user chose to call or ask ([ADR-0010]). Typed by the user only. */
class CloseContact private constructor(val name: String, val phone: PhoneNumber) {
	override fun equals(other: Any?): Boolean = other is CloseContact && other.name == name && other.phone == phone

	override fun hashCode(): Int = 31 * name.hashCode() + phone.hashCode()

	companion object {
		const val MAX_NAME_LENGTH = 40

		fun create(name: String, phone: String): CloseContact? =
			CloseContact(parseName(name) ?: return null, PhoneNumber.parse(phone) ?: return null)

		/** The name without surrounding spaces, or null when it is empty, too long, or holds a line break. */
		fun parseName(input: String): String? {
			val trimmed = input.trim()
			if (trimmed.isEmpty() || trimmed.length > MAX_NAME_LENGTH || trimmed.any { it.isISOControl() }) return null
			return trimmed
		}
	}
}
