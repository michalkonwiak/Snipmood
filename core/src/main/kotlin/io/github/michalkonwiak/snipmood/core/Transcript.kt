package io.github.michalkonwiak.snipmood.core

import kotlin.math.abs

/** Which side of the conversation a message is on. `ME` is the person who took the screenshot. */
enum class Side { THEM, ME }

sealed interface TranscriptItem {
	/** [speaker] numbers the other people in a group chat in order of appearance. It is 0 in a two-person chat and for `ME`. */
	data class Message(val side: Side, val text: String, val speaker: Int = 0) : TranscriptItem

	/** A line that belongs to no one, such as a date between messages. */
	data class Separator(val text: String) : TranscriptItem
}

/** The content of a chat screenshot, in reading order, with nothing of the source app's design. */
data class Transcript(val items: List<TranscriptItem>)

/** One recognized line of a chat screenshot and the color behind it. */
data class ChatLine(val text: String, val box: PixelRect, val background: OpaqueColor, val ground: LineGround = LineGround.Unknown)

/**
 * Reads OCR lines of a chat screenshot into a [Transcript] (ADR-0007). It knows nothing about the source app: it uses
 * only where each line sits and the color behind it. It never changes recognized text, only groups and orders it.
 */
object ChatReader {
	/**
	 * Lines whose middle lies in the top or bottom band are app chrome: status bar and header at the top, the input
	 * field and the home indicator at the bottom. Phones with gesture navigation put the input field about 8% up.
	 */
	private const val TOP_BAND = 0.09f
	private const val BOTTOM_BAND = 0.09f

	/** A separator sits within this fraction of the width from the middle and leaves both side margins free. */
	private const val CENTER_TOLERANCE = 0.06f
	private const val SIDE_MARGIN = 0.2f

	/** Two lines join one message when the gap between them is under this many line heights. */
	private const val JOIN_GAP = 0.8f

	/** A speaker label is set no larger than message text and holds a short name. */
	private const val LABEL_HEIGHT = 1.0f
	private const val LABEL_WORDS = 4
	private const val LABEL_GAP = 2.5f

	/** Backgrounds closer than this summed RGB distance count as the same bubble color. */
	private const val SAME_BACKGROUND = 48

	private const val UNNAMED = "\u0000unnamed"

	/** The line that says who answered whom, above a quote: "Ola replied to Jan", "Ola odpowiedziała użytkownikowi Jan". */
	private val reply = Regex("""^(.*?)\s*(?:replied to|odpowiedzia(?:ł\(a\)|ła|ł|l\(a\)|la|l)(?:\s+(?:użytkownikowi|użytkowniczce|na))?)(?:\s+.*)?$""", RegexOption.IGNORE_CASE)
	private val mine = setOf("you", "ty")
	private const val SAME_LEFT = 0.08f
	private const val NAME_GAP = 3f

	fun read(lines: List<ChatLine>, size: ImageSize): Transcript {
		val content = lines
			// Read receipt avatars, reaction counts, and icons read as stray symbols; a message has two letters or digits.
			.filter { line -> line.text.count { it.isLetterOrDigit() } >= 2 }
			.filter { line ->
				val middle = (line.box.top + line.box.bottom) / 2f
				middle >= size.height * TOP_BAND && middle <= size.height * (1 - BOTTOM_BAND)
			}
			.sortedWith(compareBy({ it.box.top }, { it.box.left }))
		if (content.any { it.ground is LineGround.Bubble }) return readOnWallpaper(content, size)
		val items = mutableListOf<TranscriptItem>()
		val speakers = mutableListOf<String>()
		var speaker = 0
		var previous: ChatLine? = null
		for ((index, line) in content.withIndex()) {
			val placement = placementOf(line, size)
			val next = content.getOrNull(index + 1)
			if (placement == Side.THEM && next != null && isSpeakerLabel(line, next, size)) {
				// A group chat name label: it only tells speakers apart and never enters the transcript.
				val key = line.text.trim().lowercase()
				// Messages before the first visible name belong to someone whose name scrolled away: a speaker of their own.
				if (speakers.isEmpty() && items.any { it is TranscriptItem.Message && it.side == Side.THEM }) speakers += UNNAMED
				if (key !in speakers) speakers += key
				speaker = speakers.indexOf(key)
				previous = null
				continue
			}
			val last = items.lastOrNull()
			if (placement == null) {
				items += TranscriptItem.Separator(line.text)
			} else if (last is TranscriptItem.Message && last.side == placement && previous != null && continues(previous, line)) {
				items[items.lastIndex] = last.copy(text = last.text + " " + line.text)
			} else {
				items += TranscriptItem.Message(placement, line.text, if (placement == Side.THEM) speaker else 0)
			}
			previous = line
		}
		return Transcript(items)
	}

	/**
	 * With a wallpaper every message is on a bubble, so a line straight on the wallpaper is a name, a date, or a reply
	 * note, however long it is. A reply note says who speaks, and the bubble right below it repeats an older message.
	 */
	private fun readOnWallpaper(content: List<ChatLine>, size: ImageSize): Transcript {
		val items = mutableListOf<TranscriptItem>()
		val speakers = mutableListOf<String>()
		var speaker = 0
		var previous: ChatLine? = null
		fun speak(name: String) {
			val key = name.trim().lowercase()
			if (key.isEmpty()) return
			if (speakers.isEmpty() && items.any { it is TranscriptItem.Message && it.side == Side.THEM }) speakers += UNNAMED
			if (key !in speakers) speakers += key
			speaker = speakers.indexOf(key)
		}
		var index = 0
		while (index < content.size) {
			val line = content[index]
			val ground = line.ground
			if (ground !is LineGround.Bubble || isNote(content, index, size)) {
				previous = null
				// A name or a note can wrap onto a second line.
				var end = index + 1
				while (end < content.size && content[end].ground !is LineGround.Bubble && wraps(content[end - 1], content[end], size)) end++
				val text = content.subList(index, end).joinToString(" ") { it.text.trim() }
				val note = reply.matchEntire(text)
				when {
					note != null -> {
						val name = note.groupValues[1].trim()
						if (name.lowercase() !in mine) speak(name)
						end += quoteLength(content, end, size)
					}
					nameAbove(content, index, end, size) -> speak(text)
					placementOf(line, size) == null -> items += TranscriptItem.Separator(text)
					// Better a stray line the user can remove than a message lost without a trace.
					else -> placementOf(line, size)?.let { items += TranscriptItem.Message(it, text, if (it == Side.THEM) speaker else 0) }
				}
				index = end
				continue
			}
			val side = sideOf(ground.rect, size)
			val last = items.lastOrNull()
			if (last is TranscriptItem.Message && previous != null && sameBubble(previous, line)) {
				items[items.lastIndex] = last.copy(text = last.text + " " + line.text)
			} else {
				items += TranscriptItem.Message(side, line.text, if (side == Side.THEM) speaker else 0)
			}
			previous = line
			index++
		}
		return Transcript(items)
	}

	/** A reply note that wallpaper shapes enclose like a bubble: its words, and a quote with its answer right below. */
	private fun isNote(content: List<ChatLine>, index: Int, size: ImageSize): Boolean {
		val ground = content[index].ground as? LineGround.Bubble ?: return false
		// Wallpaper shapes were never taken for a bubble in the incoming lane, so words alone never drop one from it.
		if (sideOf(ground.rect, size) == Side.THEM || !reply.matches(content[index].text)) return false
		var next = index + 1
		if (next < content.size && content[next].ground !is LineGround.Bubble && wraps(content[index], content[next], size)) next++
		val quote = content.getOrNull(next)?.ground as? LineGround.Bubble ?: return false
		return sideOf(quote.rect, size) == Side.THEM && quoteLength(content, next, size) > 0
	}

	private fun sideOf(bubble: PixelRect, size: ImageSize): Side = if (BubbleLocator.isOutgoing(bubble, size.width)) Side.ME else Side.THEM

	private fun wraps(above: ChatLine, below: ChatLine, size: ImageSize): Boolean {
		val height = above.box.bottom - above.box.top
		return below.box.top - above.box.bottom <= height * JOIN_GAP && below.box.left - above.box.left in -(size.width * SAME_LEFT).toInt()..(size.width * SAME_LEFT).toInt()
	}

	/**
	 * The lines of the quote under a reply note: the first bubble, when the answer's own bubble in another shade follows
	 * right below.
	 * A quoted picture has no bubble of text, and then the bubble is the answer itself.
	 */
	private fun quoteLength(content: List<ChatLine>, from: Int, size: ImageSize): Int {
		val first = content.getOrNull(from)?.takeIf { it.ground is LineGround.Bubble } ?: return 0
		var end = from + 1
		while (end < content.size && sameBubble(content[end - 1], content[end])) end++
		val answer = content.getOrNull(end) ?: return 0
		val answerGround = answer.ground as? LineGround.Bubble ?: return 0
		val quoteGround = content[end - 1].ground as LineGround.Bubble
		val close = answerGround.rect.top - quoteGround.rect.bottom <= size.width * QUOTE_GAP
		val dimmed = distance(first.background, answer.background) >= DIMMED
		return if (close && dimmed && sideOf(answerGround.rect, size) == sideOf((first.ground as LineGround.Bubble).rect, size)) end - from else 0
	}

	private const val QUOTE_GAP = 0.035f

	/** Apps dim the quote against the answer. Two messages in a row have one color. */
	private const val DIMMED = 10

	private fun nameAbove(content: List<ChatLine>, from: Int, end: Int, size: ImageSize): Boolean {
		val line = content[from]
		if (line.box.left > size.width * 0.3f) return false
		val next = content.getOrNull(end) ?: return true
		val ground = next.ground as? LineGround.Bubble ?: return true
		return sideOf(ground.rect, size) == Side.THEM && abs(line.box.left - next.box.left) <= size.width * SAME_LEFT &&
			next.box.top - content[end - 1].box.bottom <= (next.box.bottom - next.box.top) * NAME_GAP
	}

	private fun sameBubble(above: ChatLine, below: ChatLine): Boolean {
		val a = above.ground as? LineGround.Bubble ?: return false
		val b = below.ground as? LineGround.Bubble ?: return false
		if (distance(above.background, below.background) >= SAME_BUBBLE) return false
		return a.rect.bottom > b.rect.top && a.rect.left < b.rect.right && b.rect.left < a.rect.right
	}

	/** A quote and its answer differ by less than two bubbles of different people do. */
	private const val SAME_BUBBLE = 24

	/** A short line on the incoming side, on another background, right above the first line of an incoming bubble. */
	private fun isSpeakerLabel(line: ChatLine, next: ChatLine, size: ImageSize): Boolean {
		if (placementOf(next, size) != Side.THEM) return false
		val height = line.box.bottom - line.box.top
		val nextHeight = next.box.bottom - next.box.top
		val gap = next.box.top - line.box.bottom
		// Ink boxes vary with the letters in a line, so the label only has to be no taller than the line below it,
		// and short. The background test is what tells it from a line inside a bubble.
		return height <= nextHeight * LABEL_HEIGHT &&
			line.text.trim().split(Regex("\\s+")).size <= LABEL_WORDS &&
			// The gap includes the bubble's inner padding, so it is measured against the taller of the two lines.
			gap in 0..(maxOf(height, nextHeight) * LABEL_GAP).toInt() &&
			distance(line.background, next.background) >= SAME_BACKGROUND
	}

	/** The side a line belongs to, or null for a centered separator. */
	private fun placementOf(line: ChatLine, size: ImageSize): Side? {
		val middle = (line.box.left + line.box.right) / 2f
		val centered = abs(middle - size.width / 2f) <= size.width * CENTER_TOLERANCE &&
			line.box.left >= size.width * SIDE_MARGIN && line.box.right <= size.width * (1 - SIDE_MARGIN)
		// A long incoming line can pass the middle of the screen, so compare the free margin on each side instead.
		return when {
			centered -> null
			line.box.left < size.width - line.box.right -> Side.THEM
			else -> Side.ME
		}
	}

	private fun continues(above: ChatLine, below: ChatLine): Boolean {
		val height = (above.box.bottom - above.box.top).coerceAtLeast(1)
		val gap = below.box.top - above.box.bottom
		return gap < height * JOIN_GAP && distance(above.background, below.background) < SAME_BACKGROUND
	}

	private fun distance(a: OpaqueColor, b: OpaqueColor): Int =
		abs((a.argb shr 16 and 0xFF) - (b.argb shr 16 and 0xFF)) +
			abs((a.argb shr 8 and 0xFF) - (b.argb shr 8 and 0xFF)) +
			abs((a.argb and 0xFF) - (b.argb and 0xFF))
}
