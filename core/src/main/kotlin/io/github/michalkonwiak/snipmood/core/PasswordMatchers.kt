package io.github.michalkonwiak.snipmood.core

/**
 * Passwords and codes with letters, found only right after a word that names them, such as `hasło:` or `password is`.
 * A word with digits or symbols is likely a secret. A plain word is proposed only after a colon or an equals sign,
 * because "hasło jest bezpieczne" names no password. Digits alone are left to the one-time code rules.
 *
 * Patterns avoid `\b` and `\w` next to letters: the JVM and Android disagree on whether Polish letters count.
 */
internal object PasswordMatchers {
	private val secret = Regex(
		"""(?<!\p{L})(?i:has[łl](?:o|a|em)?|password|passcode|pwd|kod(?:u|em)?|code|pin)""" +
			"""(?:\s*(:|=)\s*|\s+(?i:(to|is|jest|wynosi))\s+|\s+)""" +
			"""([^\s]{4,40})""",
	)
	private val letter = Regex("""\p{L}""")
	private val digitOrSymbol = Regex("""[\d!@#$%^&*?_+=~]""")
	private val notSecrets = setOf("jest", "został", "zostało", "wygasł", "wygasło", "reset", "resetu", "zmiana", "zmień", "pocztowy", "rabatowy", "review", "expired", "changed", "sent", "wysłany", "wysłano")

	fun spans(text: String): List<TextSpan> = secret.findAll(text).mapNotNull { match ->
		val token = match.groups[3]!!
		val value = token.value.trimEnd('.', ',', '!', '?', ')', ';')
		val stated = match.groups[1] != null || match.groups[2] != null
		val colon = match.groups[1] != null
		val confidence = when {
			!letter.containsMatchIn(value) || value.lowercase() in notSecrets -> return@mapNotNull null
			digitOrSymbol.containsMatchIn(value) -> if (stated) DetectionConfidence.HIGH else DetectionConfidence.MEDIUM
			colon && value.length >= 4 -> DetectionConfidence.MEDIUM
			else -> return@mapNotNull null
		}
		TextSpan(token.range, SensitiveCategory.PASSWORD, confidence)
	}.toList()
}
