package io.github.michalkonwiak.snipmood.core

import com.google.i18n.phonenumbers.PhoneNumberUtil

enum class SensitiveCategory { ONE_TIME_CODE, ACCOUNT_NUMBER, CARD_NUMBER, PESEL, PASSWORD, ADDRESS, EMAIL, PHONE, URL, INVITE_LINK, HANDLE, QR_CODE, BARCODE, FACE, AVATAR, MY_IDENTITY_MATCH }

enum class DetectionConfidence { HIGH, MEDIUM, LOW }

data class RecognizedWord(val text: String, val box: PixelRect)

data class RecognizedLine(val words: List<RecognizedWord>) {
	val text: String = words.joinToString(" ") { it.text }

	private val starts: IntArray = IntArray(words.size).also { starts ->
		var offset = 0
		words.forEachIndexed { index, word ->
			starts[index] = offset
			offset += word.text.length + 1
		}
	}

	fun boxOf(start: Int, end: Int, bounds: ImageSize): PixelRect? {
		val covered = words.indices.filter { index ->
			val wordStart = starts[index]
			val wordEnd = wordStart + words[index].text.length
			wordStart < end && start < wordEnd
		}
		if (covered.isEmpty()) return null
		val boxes = covered.map { words[it].box }
		return PixelRect.within(bounds, boxes.minOf { it.left }, boxes.minOf { it.top }, boxes.maxOf { it.right }, boxes.maxOf { it.bottom })
	}
}

data class TextMatch(val category: SensitiveCategory, val text: String, val box: PixelRect, val confidence: DetectionConfidence)

object TextMatchers {
	private val phoneUtil: PhoneNumberUtil = PhoneNumberUtil.getInstance()

	private val email = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)*\.[A-Za-z]{2,}""")
	private val invite = Regex(
		"""(?:https?://)?(?:www\.)?(?:discord\.gg|discord(?:app)?\.com/invite|t\.me|telegram\.me|chat\.whatsapp\.com|wa\.me|signal\.group|m\.me|join\.skype\.com|zoom\.us/j)/[\w\-+#.?=/%]+""",
		RegexOption.IGNORE_CASE,
	)
	private val schemeUrl = Regex("""(?:https?://|www\.)[^\s]+""", RegexOption.IGNORE_CASE)
	private val bareUrl = Regex("""\b[a-z0-9-]+(?:\.[a-z0-9-]+)*\.(?:com|org|net|pl|io|gg|me|co|app|dev|eu|de|uk|tv|ly|link)(?:/[^\s]*)?\b""", RegexOption.IGNORE_CASE)
	private val handle = Regex("""(?<![\w@.])@[A-Za-z0-9_.]{2,30}""")
	/** Day, month, and year in either order, or an ISO date. A phone reading that touches one is dropped. */
	private val date = Regex("""(?<![\d.,/-])(?:(\d{1,2})[./-](\d{1,2})[./-](?:\d{4}|\d{2})|\d{4}-(\d{1,2})-(\d{1,2}))(?![\d]|[./-]\d)""")
	private val trailing = charArrayOf('.', ',', '!', '?', ')', ';', ':')

	/**
	 * [phoneRegions] are the regions whose national number formats are read, most likely first. A number written
	 * without a country code can only be read with its region, so the caller passes the device's region next to PL.
	 * When two regions read overlapping numbers, the longer reading wins.
	 */
	fun find(line: RecognizedLine, bounds: ImageSize, phoneRegions: List<String> = listOf("PL")): List<TextMatch> =
		findAll(listOf(line), bounds, phoneRegions).single()

	/** The matches of each line, in the order of [lines]. A code or number wrapped onto the next line is found too. */
	fun findAll(lines: List<RecognizedLine>, bounds: ImageSize, phoneRegions: List<String> = listOf("PL")): List<List<TextMatch>> {
		require(phoneRegions.isNotEmpty()) { "at least one phone region" }
		return lines.zip(MoneyMatchers.spans(lines)) { line, money -> find(line, bounds, phoneRegions, money) }
	}

	private fun find(line: RecognizedLine, bounds: ImageSize, phoneRegions: List<String>, money: List<TextSpan>): List<TextMatch> {
		val text = line.text
		val spans = mutableListOf<Pair<IntRange, Pair<SensitiveCategory, DetectionConfidence>>>()
		fun claim(start: Int, end: Int, category: SensitiveCategory, confidence: DetectionConfidence) {
			var stop = end
			while (stop > start && text[stop - 1] in trailing) stop--
			if (stop <= start) return
			val range = start until stop
			if (spans.none { (taken, _) -> taken.first <= range.last && range.first <= taken.last }) spans += range to (category to confidence)
		}
		email.findAll(text).forEach { claim(it.range.first, it.range.last + 1, SensitiveCategory.EMAIL, DetectionConfidence.HIGH) }
		invite.findAll(text).forEach { claim(it.range.first, it.range.last + 1, SensitiveCategory.INVITE_LINK, DetectionConfidence.HIGH) }
		schemeUrl.findAll(text).forEach { claim(it.range.first, it.range.last + 1, SensitiveCategory.URL, DetectionConfidence.HIGH) }
		bareUrl.findAll(text).forEach { claim(it.range.first, it.range.last + 1, SensitiveCategory.URL, DetectionConfidence.MEDIUM) }
		money.forEach { claim(it.range.first, it.range.last + 1, it.category, it.confidence) }
		PasswordMatchers.spans(text).forEach { claim(it.range.first, it.range.last + 1, it.category, it.confidence) }
		AddressMatchers.spans(text).forEach { claim(it.range.first, it.range.last + 1, it.category, it.confidence) }
		val dates = date.findAll(text).filter(::isDate).map { it.range }.toList()
		phoneRegions.distinct()
			.flatMap { region -> phoneUtil.findNumbers(text, region, PhoneNumberUtil.Leniency.POSSIBLE, Long.MAX_VALUE) }
			.filter { match -> dates.none { it.first < match.end() && match.start() <= it.last } }
			.sortedByDescending { it.end() - it.start() }
			.forEach { match ->
				val confidence = if (phoneUtil.isValidNumber(match.number())) DetectionConfidence.HIGH else DetectionConfidence.MEDIUM
				claim(match.start(), match.end(), SensitiveCategory.PHONE, confidence)
			}
		handle.findAll(text).forEach { claim(it.range.first, it.range.last + 1, SensitiveCategory.HANDLE, DetectionConfidence.HIGH) }
		return spans.sortedBy { it.first.first }.mapNotNull { (range, kind) ->
			line.boxOf(range.first, range.last + 1, bounds)?.let { TextMatch(kind.first, text.substring(range), it, kind.second) }
		}
	}

	private fun isDate(match: MatchResult): Boolean {
		val (first, second) = if (match.groupValues[1].isNotEmpty()) {
			match.groupValues[1].toInt() to match.groupValues[2].toInt()
		} else {
			match.groupValues[4].toInt() to match.groupValues[3].toInt()
		}
		// Day then month, or month then day as written in the United States.
		return (first in 1..31 && second in 1..12) || (first in 1..12 && second in 1..31)
	}
}
