package io.github.michalkonwiak.snipmood.core

import java.util.UUID

@JvmInline
value class RuleId(val value: String)

enum class RuleKind { EXACT_TEXT, HANDLE }

class PrivacyRule private constructor(val id: RuleId, val kind: RuleKind, val value: String) {
	companion object {
		const val MAX_LENGTH = 128
		private val validHandle = Regex("[A-Za-z0-9_.]{1,30}")

		fun create(kind: RuleKind, input: String): PrivacyRule? = restore(RuleId(UUID.randomUUID().toString()), kind, input)

		fun restore(id: RuleId, kind: RuleKind, input: String): PrivacyRule? {
			val trimmed = input.trim()
			if (trimmed.isEmpty() || trimmed.length > MAX_LENGTH || trimmed.any { it.isISOControl() }) return null
			val value = if (kind == RuleKind.HANDLE) trimmed.removePrefix("@") else trimmed
			if (kind == RuleKind.HANDLE && (!validHandle.matches(value) || value.none(Char::isLetterOrDigit))) return null
			return PrivacyRule(id, kind, value)
		}
	}
}

object IdentityMatcher {
	fun find(line: RecognizedLine, bounds: ImageSize, rules: List<PrivacyRule>): List<PixelRect> = buildSet {
		val text = line.text
		for (rule in rules) {
			var from = 0
			while (from < text.length) {
				val start = text.indexOf(rule.value, from, ignoreCase = true)
				if (start < 0) break
				val end = start + rule.value.length
				from = start + 1
				val matchStart = when (rule.kind) {
					RuleKind.EXACT_TEXT -> {
						if (rule.value.first().isWord() && text.getOrNull(start - 1)?.isWord() == true) continue
						if (rule.value.last().isWord() && text.getOrNull(end)?.isWord() == true) continue
						start
					}
					RuleKind.HANDLE -> {
						val withPrefix = if (text.getOrNull(start - 1) == '@') start - 1 else start
						val before = text.getOrNull(withPrefix - 1)
						val after = text.getOrNull(end)
						if (before?.let { it.isWord() || it == '@' || it == '.' } == true) continue
						if (after?.let { it.isWord() || it == '@' } == true) continue
						if (after == '.' && text.getOrNull(end + 1)?.isWord() == true) continue
						withPrefix
					}
				}
				line.boxOf(matchStart, end, bounds)?.let(::add)
			}
		}
	}.toList()

	private fun Char.isWord(): Boolean = isLetterOrDigit() || this == '_'
}
