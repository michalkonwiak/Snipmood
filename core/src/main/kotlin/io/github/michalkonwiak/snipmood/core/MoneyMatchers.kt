package io.github.michalkonwiak.snipmood.core

import java.math.BigInteger
import java.time.DateTimeException
import java.time.LocalDate

internal data class TextSpan(val range: IntRange, val category: SensitiveCategory, val confidence: DetectionConfidence)

/**
 * Account numbers, card numbers, and one-time codes. They look at neighboring lines, because a chat bubble wraps a
 * long number and often puts a code under its label.
 *
 * Patterns avoid `\b` and `\w` next to letters: the JVM and Android disagree on whether Polish letters count.
 */
internal object MoneyMatchers {
	private const val ACCOUNT_DIGITS = 26
	private const val CARD_DIGITS = 16
	private const val NEAR = 25
	private const val BESIDE = 12

	private val polishAccount = Regex("""(?<![\d*])(?:PL ?)?\d(?:[ -]?\d){25}(?!\d)""")
	private val iban = Regex("""(?<![\p{L}\d])[A-Z]{2}\d{2}(?:[ -]?[A-Z0-9]{4}){2,7}(?:[ -]?[A-Z0-9]{1,3})?(?![\p{L}\d])""")
	private val card = Regex("""(?<![\d*])(?:\d{4}(?:[ -]?\d{4}){3}|3[47]\d{2}[ -]?\d{6}[ -]?\d{5})(?!\d)""")
	private val pesel = Regex("""(?<![\d*,.-])\d{11}(?![\d,.-]\d|\d)""")
	private val peselCue = Regex("""(?<!\p{L})pesel(?!\p{L})""", RegexOption.IGNORE_CASE)
	private val tail = Regex("""(?<![\d*.,:/])(?:PL ?)?\d(?:[ -]?\d)*$""")

	private val cue = Regex(
		"""(?<!\p{L})(?<!postal |zip |promo |discount |error |country |area |qr )""" +
			"""(?:kod(?:u|em|zie|y|ów)?|has[łl](?:o|em|a)|pin|blik(?:iem|a|u)?|otp|passcode|password|codes?)(?!\p{L})""" +
			"""(?!\s+(?:pocztow|rabatow|promocyj|kierunkow|qr|kreskow|produkt|b[łl][ęe]d|zam[óo]wieni))""",
		RegexOption.IGNORE_CASE,
	)
	private val code = Regex(
		"""(?<![\p{L}\d.,:/*#+$€-])(?:[A-Z]-)?(?:\d{4,8}|(?<!\d[ -])\d{3}[ -]\d{3}(?![ -]\d)|(?<!\d[ -])\d{2}[ -]\d{2}[ -]\d{2}(?![ -]\d))""" +
			"""(?!\d|\p{L}|[.,:/-]\d|\s?(?:z[łl]|PLN|EUR|USD|GBP|euro|€|\$|%))""",
	)
	private val year = Regex("""(?:19|20)\d\d""")

	/** The spans of each line, in the order of [lines]. Account numbers come first and win an overlap. */
	fun spans(lines: List<RecognizedLine>): List<List<TextSpan>> {
		val found = lines.map { accountsAndCards(it.text).toMutableList() }
		val below = lines.map { line -> lines.indices.firstOrNull { line.continuesIn(lines[it]) } }
		below.forEachIndexed { index, next ->
			if (next == null) return@forEachIndexed
			wrapped(lines[index].text, lines[next].text)?.let { (first, second) ->
				found[index] += first
				found[next] += second
			}
		}
		val taken = found.map { spans -> spans.map { it.range } }
		val own = lines.mapIndexed { index, line -> codesBesideCue(line.text, taken[index]) }
		own.forEachIndexed { index, spans -> found[index] += spans }
		below.forEachIndexed { index, next ->
			if (next != null) {
				val label = cue.findAll(lines[index].text).lastOrNull()
				if (label != null && own[index].isEmpty()) {
					firstCode(lines[next].text, taken[next])?.let { found[next] += it }
				}
				val explained = cue.find(lines[next].text)
				if (explained != null && explained.range.first <= NEAR && own[next].isEmpty()) {
					lastCode(lines[index].text, taken[index])?.let { found[index] += it }
				}
			}
		}
		return found
	}

	private fun accountsAndCards(text: String): List<TextSpan> {
		val spans = mutableListOf<TextSpan>()
		fun add(range: IntRange, category: SensitiveCategory, confidence: DetectionConfidence) {
			if (spans.none { it.range.overlaps(range) }) spans += TextSpan(range, category, confidence)
		}
		// A misread digit breaks the checksum, so a number of the right shape is still proposed.
		polishAccount.findAll(text).forEach { add(it.range, SensitiveCategory.ACCOUNT_NUMBER, if (validAccount(it.value)) DetectionConfidence.HIGH else DetectionConfidence.MEDIUM) }
		iban.findAll(text).forEach { match ->
			// The pattern can take in a word in capitals after the number, so shorter readings are tried too.
			generateSequence(match.value) { it.dropLast(1).trimEnd(' ', '-') }
				.takeWhile { it.length >= 15 }
				.firstOrNull { validAccount(it) && (it.length == match.value.length || match.value[it.length] in " -") }
				?.let { add(match.range.first until match.range.first + it.length, SensitiveCategory.ACCOUNT_NUMBER, DetectionConfidence.HIGH) }
		}
		pesel.findAll(text).forEach { match ->
			when {
				validPesel(match.value) -> add(match.range, SensitiveCategory.PESEL, DetectionConfidence.HIGH)
				// A misread digit breaks the check, so eleven digits right after the word are still proposed.
				peselCue.findAll(text).any { it.range.last < match.range.first && match.range.first - it.range.last <= NEAR } ->
					add(match.range, SensitiveCategory.PESEL, DetectionConfidence.MEDIUM)
			}
		}
		card.findAll(text).forEach { match ->
			if (luhn(match.value)) {
				add(match.range, SensitiveCategory.CARD_NUMBER, DetectionConfidence.HIGH)
			} else if (match.value.any { it == ' ' || it == '-' } && match.value[0] in '3'..'6') {
				add(match.range, SensitiveCategory.CARD_NUMBER, DetectionConfidence.MEDIUM)
			}
		}
		return spans
	}

	private fun wrapped(first: String, second: String): Pair<TextSpan, TextSpan>? {
		val start = tail.find(first) ?: return null
		val count = start.value.count { it.isDigit() }
		fun continuation(total: Int): MatchResult? =
			if (count < total) Regex("""^\d(?:[ -]?\d){${total - count - 1}}(?!\d)""").find(second) else null
		fun pair(next: MatchResult, category: SensitiveCategory, confidence: DetectionConfidence) =
			TextSpan(start.range, category, confidence) to TextSpan(next.range, category, confidence)

		continuation(ACCOUNT_DIGITS)?.let { next ->
			if (validAccount(start.value + next.value)) return pair(next, SensitiveCategory.ACCOUNT_NUMBER, DetectionConfidence.HIGH)
			if (count >= 10) return pair(next, SensitiveCategory.ACCOUNT_NUMBER, DetectionConfidence.MEDIUM)
		}
		continuation(CARD_DIGITS)?.let { next ->
			if (count % 4 == 0 && luhn(start.value + next.value)) return pair(next, SensitiveCategory.CARD_NUMBER, DetectionConfidence.HIGH)
		}
		return null
	}

	private fun codesBesideCue(text: String, taken: List<IntRange>): List<TextSpan> {
		val cues = cue.findAll(text).map { it.range }.toList()
		if (cues.isEmpty()) return emptyList()
		return codes(text, taken).mapNotNull { match ->
			val distance = cues.minOf { if (it.last < match.range.first) match.range.first - it.last - 1 else it.first - match.range.last - 1 }
			when {
				year.matches(match.value) && distance > BESIDE -> null
				distance <= NEAR -> TextSpan(match.range, SensitiveCategory.ONE_TIME_CODE, DetectionConfidence.HIGH)
				else -> TextSpan(match.range, SensitiveCategory.ONE_TIME_CODE, DetectionConfidence.MEDIUM)
			}
		}.toList()
	}

	private fun firstCode(text: String, taken: List<IntRange>): TextSpan? {
		val match = codes(text, taken).firstOrNull { it.range.first <= NEAR } ?: return null
		if (match.range.first > 0 && year.matches(match.value)) return null
		val confidence = if (match.range.first == 0) DetectionConfidence.HIGH else DetectionConfidence.MEDIUM
		return TextSpan(match.range, SensitiveCategory.ONE_TIME_CODE, confidence)
	}

	private fun lastCode(text: String, taken: List<IntRange>): TextSpan? {
		val match = codes(text, taken).lastOrNull { it.range.last == text.lastIndex } ?: return null
		if (match.range.first > 0 && year.matches(match.value)) return null
		return TextSpan(match.range, SensitiveCategory.ONE_TIME_CODE, DetectionConfidence.MEDIUM)
	}

	private fun codes(text: String, taken: List<IntRange>): Sequence<MatchResult> =
		code.findAll(text).filter { match -> taken.none { it.overlaps(match.range) } }

	/** The ISO 13616 check, with PL assumed for a number without a country. */
	private fun validAccount(text: String): Boolean {
		val compact = text.filter { it.isLetterOrDigit() }
		val number = if (compact[0].isLetter()) compact else "PL$compact"
		if (number.startsWith("PL") && number.length != ACCOUNT_DIGITS + 2) return false
		if (number.drop(4).any { it !in '0'..'9' && it !in 'A'..'Z' }) return false
		val digits = (number.drop(4) + number.take(4)).map { it.digitToInt(36).toString() }.joinToString("")
		return BigInteger(digits).mod(BigInteger.valueOf(97)) == BigInteger.ONE
	}

	/** The weighted check digit, and a birth date that exists. The month carries the century. */
	private fun validPesel(digits: String): Boolean {
		val number = digits.map { it.digitToInt() }
		val weights = intArrayOf(1, 3, 7, 9, 1, 3, 7, 9, 1, 3)
		if ((10 - weights.indices.sumOf { weights[it] * number[it] } % 10) % 10 != number[10]) return false
		val encoded = number[2] * 10 + number[3]
		val century = when (encoded / 20) {
			0 -> 1900
			1 -> 2000
			2 -> 2100
			3 -> 2200
			4 -> 1800
			else -> return false
		}
		return try {
			LocalDate.of(century + number[0] * 10 + number[1], encoded % 20, number[4] * 10 + number[5])
			true
		} catch (_: DateTimeException) {
			false
		}
	}

	private fun luhn(text: String): Boolean {
		val digits = text.filter { it.isDigit() }.map { it.digitToInt() }.reversed()
		if (digits.all { it == 0 }) return false
		return digits.withIndex().sumOf { (index, digit) -> if (index % 2 == 0) digit else (digit * 2).let { if (it > 9) it - 9 else it } } % 10 == 0
	}

	private fun RecognizedLine.continuesIn(other: RecognizedLine): Boolean {
		if (this === other || words.isEmpty() || other.words.isEmpty()) return false
		val bottom = words.maxOf { it.box.bottom }
		val top = words.minOf { it.box.top }
		val height = bottom - top
		val otherTop = other.words.minOf { it.box.top }
		val overlaps = words.minOf { it.box.left } < other.words.maxOf { it.box.right } && other.words.minOf { it.box.left } < words.maxOf { it.box.right }
		return overlaps && otherTop >= top + height / 2 && otherTop - bottom <= height * 6 / 5
	}

	private fun IntRange.overlaps(other: IntRange): Boolean = first <= other.last && other.first <= last
}
