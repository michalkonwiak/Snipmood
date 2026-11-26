package io.github.michalkonwiak.snipmood.core

/**
 * Street addresses and Polish postal codes with a town. Only written forms with a clear marker are found: a street
 * word such as `ul.` or `Street` next to a house number, or `NN-NNN` followed by a capitalized word. Anything else,
 * such as a town alone or a street without a number, is missed.
 *
 * Patterns avoid `\b` and `\w` next to letters: the JVM and Android disagree on whether Polish letters count.
 */
internal object AddressMatchers {
	private const val NAME = """\p{Lu}[\p{L}'.-]*"""
	private const val NUMBER = """\d{1,4}\p{L}?(?:\s?/\s?\d{1,4}\p{L}?|\s?(?:m\.?|lok\.?|apt\.?)\s?\d{1,4})?(?![\p{L}\d])"""

	/** `ul. Kwiatowa 12/3`, `al. 3 Maja 5`, `os. Piastów 7 m. 12`. The street name may start with a number of a date. */
	private val polishStreet = Regex(
		"""(?<!\p{L})(?i:ul\.?|ulica|ulicy|al\.?|aleja|alei|aleje|os\.?|osiedle|osiedlu|pl\.?|plac|placu)\s+(?:\d{1,2}\s+)?$NAME(?:\s+$NAME){0,3}\s+$NUMBER""",
	)

	/** `221B Baker Street`, `12 Oak Rd.` */
	private val englishStreet = Regex(
		"""(?<![\p{L}\d])\d{1,5}\p{L}?\s+$NAME(?:\s+$NAME){0,3}\s+(?:Street|St\.?|Road|Rd\.?|Avenue|Ave\.?|Lane|Ln\.?|Drive|Dr\.?|Boulevard|Blvd\.?|Court|Ct\.?|Way|Place|Square|Close|Crescent)(?!\p{L})""",
	)

	/** `00-950 Warszawa`, `31-001 Kraków-Podgórze`. */
	private val postalTown = Regex("""(?<![\d-])\d{2}-\d{3}\s+$NAME(?:\s+$NAME)?""")

	fun spans(text: String): List<TextSpan> = buildList {
		fun add(range: IntRange, confidence: DetectionConfidence) {
			if (none { it.range.first <= range.last && range.first <= it.range.last }) add(TextSpan(range, SensitiveCategory.ADDRESS, confidence))
		}
		polishStreet.findAll(text).forEach { add(it.range, DetectionConfidence.HIGH) }
		englishStreet.findAll(text).forEach { add(it.range, DetectionConfidence.HIGH) }
		postalTown.findAll(text).forEach { add(it.range, DetectionConfidence.MEDIUM) }
	}
}
