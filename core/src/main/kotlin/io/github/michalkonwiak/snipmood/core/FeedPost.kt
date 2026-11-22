package io.github.michalkonwiak.snipmood.core

/** The content of a feed post screenshot: the media region of the source and the caption, without the author. */
data class FeedPost(val media: PixelRect, val caption: String)

/**
 * Reads a feed post screenshot into a [FeedPost] (ADR-0007), given the OCR lines and the media region. Everything
 * that is not media or caption is app chrome and is dropped: the header with the author, counters, links to
 * comments, and times. The caption's leading author name is removed, because feeds print it there.
 */
object FeedReader {
	private const val BOTTOM_BAND = 0.05f

	/** Lines this close above the media are the post header, which holds the author's name. */
	private const val HEADER_REACH = 200

	private val chrome = listOf(
		Regex("""^\d[\d\s.,]*\s*(likes?|polubie\S*|reakcj\S*|views?|wyświetle\S*)""", RegexOption.IGNORE_CASE),
		Regex("""^(liked by|lubi to|polubione przez)\b""", RegexOption.IGNORE_CASE),
		Regex("""^(view|see|zobacz|wyświetl)\b.*\b(comments?|komentarz\S*|replies|odpowiedzi)""", RegexOption.IGNORE_CASE),
		Regex("""^(see|zobacz) (translation|tłumaczenie|more|więcej)$""", RegexOption.IGNORE_CASE),
		Regex("""\b(ago|temu)$""", RegexOption.IGNORE_CASE),
		Regex("""^\d+\s*(min|minutes?|h|hours?|godz\.?|d|days?|dni)\b""", RegexOption.IGNORE_CASE),
	)

	fun read(lines: List<ChatLine>, media: PixelRect, size: ImageSize): FeedPost {
		// Every word of the header lines is a candidate: OCR often reads the avatar beside the name as a letter.
		val headerWords = lines
			.filter { it.box.bottom <= media.top && it.box.bottom >= media.top - HEADER_REACH }
			.flatMap { it.text.trim().split(Regex("\\s+")) }
			.filter { it.length >= 3 }
			.map { it.lowercase() }
			.toSet()
		val caption = lines
			.filter { it.box.top >= media.bottom }
			.filter { (it.box.top + it.box.bottom) / 2f <= size.height * (1 - BOTTOM_BAND) }
			.filter { line -> chrome.none { it.containsMatchIn(line.text.trim()) } }
			// Icons under the media often read as "00" or "O"; a caption line has at least two letters.
			.filter { line -> line.text.count { it.isLetter() } >= 2 }
			.sortedWith(compareBy({ it.box.top }, { it.box.left }))
			.joinToString(" ") { it.text.trim() }
		return FeedPost(media, stripLeading(caption, headerWords))
	}

	private fun stripLeading(caption: String, author: Set<String>): String {
		val first = caption.substringBefore(' ')
		return if (first.lowercase() in author) caption.substringAfter(' ', "").trim() else caption
	}
}
