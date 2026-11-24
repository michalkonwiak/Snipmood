package io.github.michalkonwiak.snipmood.core

import kotlin.math.abs

/** What a screenshot shows, for Rebuild (ADR-0008). `TEXT` always has a reading and is the fallback. */
enum class ScreenKind { CHAT, POST, HOME, TEXT }

/** A run of text in reading order: a heading, or a paragraph that may span several lines. */
data class TextBlock(val text: String, val heading: Boolean)

/**
 * Scores a screenshot for each [ScreenKind] from layout alone (ADR-0008). A chat has most of its lines on bubbles that
 * differ from the page, and a conversation: lines on both sides, or speaker names above bubbles. Cards in settings or
 * notifications also differ from the page, but they all sit on one side and carry no names. A post has a large media
 * region. Text is the fallback with a fixed middle score.
 */
object ScreenClassifier {
	private const val TEXT_SCORE = 0.35f
	private const val SAME = 48
	private const val MIN_MEDIA_SHARE = 0.2f
	private const val OUTGOING_LEFT = 0.2f

	fun scores(
		lines: List<ChatLine>, size: ImageSize, page: OpaqueColor, media: PixelRect?, homeIcons: Int = 0, avatars: List<PixelRect> = emptyList(),
	): Map<ScreenKind, Float> {
		val content = lines.filter { line ->
			val middle = (line.box.top + line.box.bottom) / 2f
			middle in size.height * 0.06f..size.height * 0.91f && line.text.count { it.isLetterOrDigit() } >= 2
		}
		val bubbles = content.filter { distance(it.background, page) >= SAME }
		val bubbleShare = if (content.isEmpty()) 0f else bubbles.size.toFloat() / content.size
		// An outgoing bubble starts well away from the left edge. A long line on a full-width card does not, so it
		// does not count as "mine" even when its right margin is small.
		val mine = bubbles.count { it.box.left > size.width * OUTGOING_LEFT && it.box.left > size.width - it.box.right }
		val theirs = bubbles.size - mine
		val labels = content.zipWithNext().count { (a, b) ->
			distance(a.background, page) < SAME && distance(b.background, page) >= SAME &&
				b.box.top - a.box.bottom in 0..(3 * (b.box.bottom - b.box.top)) &&
				a.text.trim().split(Regex("\\s+")).size <= 4 && a.box.left < size.width - a.box.right &&
				// A name is no taller than the message below it; a screen title above the first card is.
				a.box.bottom - a.box.top <= b.box.bottom - b.box.top
		}
		val onWallpaper = isWallpaperChat(content, size, avatars)
		val conversation = when {
			mine > 0 && theirs > 0 -> 1f
			labels >= 1 -> 0.9f
			else -> 0.3f
		}
		val mediaShare = media?.let { it.width.toFloat() * it.height / (size.width.toFloat() * size.height) } ?: 0f
		return mapOf(
			ScreenKind.CHAT to if (onWallpaper) WALLPAPER_CHAT else bubbleShare * conversation,
			ScreenKind.POST to if (mediaShare >= MIN_MEDIA_SHARE) 0.55f + 0.5f * minOf(mediaShare, 0.6f) else 0f,
			ScreenKind.HOME to if (homeIcons >= 4) 0.95f else 0f,
			ScreenKind.TEXT to TEXT_SCORE,
		)
	}

	/**
	 * A chat over a wallpaper, where the wallpaper itself looks like media. Bubbles hug their text, so their widths vary,
	 * and they are not as wide as cards. Two sides make a conversation. With one side only, an avatar outside a bubble or a
	 * name above one must show that the bubbles are messages.
	 */
	private fun isWallpaperChat(content: List<ChatLine>, size: ImageSize, avatars: List<PixelRect>): Boolean {
		val rects = content.mapNotNull { (it.ground as? LineGround.Bubble)?.rect }.filter { it.width < size.width * CARD }
		val bubbles = rects.fold(emptyList<PixelRect>()) { kept, rect -> if (kept.any { it.top < rect.bottom && rect.top < it.bottom && abs(it.left - rect.left) < rect.height }) kept else kept + rect }
		val left = bubbles.filterNot { BubbleLocator.isOutgoing(it, size.width) }
		val right = bubbles - left.toSet()
		if (bubbles.size < MIN_BUBBLES) return false
		// Badges on a picture or a map are few among the screen's lines and sit close together.
		val spread = bubbles.maxOf { it.bottom } - bubbles.minOf { it.top }
		val most = content.count { it.ground is LineGround.Bubble } >= content.size * MOST && spread >= size.height * SPREAD
		if (left.isNotEmpty() && right.isNotEmpty()) return most
		if (right.isNotEmpty()) {
			val edge = right.maxOf { a -> right.count { abs(it.right - a.right) <= size.width * LANE } }
			return most && edge >= MIN_BUBBLES && right.maxOf { it.width } - right.minOf { it.width } >= size.width * VARIED
		}
		val lane = left.maxOf { a -> left.count { abs(it.left - a.left) <= size.width * LANE } }
		val varied = left.maxOf { it.width } - left.minOf { it.width } >= size.width * VARIED
		if (lane < MIN_BUBBLES || !varied) return false
		val beside = avatars.any { avatar -> left.any { avatar.right <= it.left + size.width * LANE / 2 && avatar.bottom > it.top && avatar.top < it.bottom } }
		val named = content.zipWithNext().any { (a, b) ->
			val ground = b.ground as? LineGround.Bubble
			a.ground is LineGround.Page && ground != null && abs(a.box.left - b.box.left) <= size.width * LANE * 2 &&
				b.box.top - a.box.bottom in 0..(3 * (b.box.bottom - b.box.top))
		}
		return beside || named
	}

	private const val WALLPAPER_CHAT = 0.95f
	private const val CARD = 0.85f
	private const val MIN_BUBBLES = 3
	private const val MOST = 0.4f
	private const val SPREAD = 0.15f
	private const val LANE = 0.025f
	private const val VARIED = 0.12f

	fun classify(
		lines: List<ChatLine>, size: ImageSize, page: OpaqueColor, media: PixelRect?, homeIcons: Int = 0, avatars: List<PixelRect> = emptyList(),
	): ScreenKind =
		scores(lines, size, page, media, homeIcons, avatars).maxBy { it.value }.key

	internal fun distance(a: OpaqueColor, b: OpaqueColor): Int =
		abs((a.argb shr 16 and 0xFF) - (b.argb shr 16 and 0xFF)) +
			abs((a.argb shr 8 and 0xFF) - (b.argb shr 8 and 0xFF)) +
			abs((a.argb and 0xFF) - (b.argb and 0xFF))
}

/**
 * Reads any screen as text blocks in reading order (ADR-0008). The status bar and navigation bar bands are left out.
 * Lines join a block when they share its left edge and background and follow closely; a line much taller than the
 * typical line is a heading.
 */
object DocumentReader {
	private const val TOP_BAND = 0.045f
	private const val BOTTOM_BAND = 0.93f
	private const val SAME_ROW = 0.5f
	private const val JOIN_GAP = 1.6f
	private const val PARAGRAPH = 1.8f
	private const val SAME_LEFT = 0.04f
	private const val HEADING = 1.3f

	fun read(lines: List<ChatLine>, size: ImageSize): List<TextBlock> {
		val content = lines
			.filter { line ->
				val middle = (line.box.top + line.box.bottom) / 2f
				middle >= size.height * TOP_BAND && middle <= size.height * BOTTOM_BAND && line.text.count { it.isLetterOrDigit() } >= 2
			}
			.sortedWith(compareBy({ it.box.top }, { it.box.left }))
		if (content.isEmpty()) return emptyList()
		val typical = content.map { it.box.bottom - it.box.top }.sorted()[content.size / 2].coerceAtLeast(1)
		val blocks = mutableListOf<Pair<MutableList<ChatLine>, Boolean>>()
		for (line in rows(content)) {
			val height = line.box.bottom - line.box.top
			val heading = height >= typical * HEADING
			val current = blocks.lastOrNull()
			val last = current?.first?.last()
			val gap = last?.let { line.box.top - it.box.bottom } ?: 0
			// The first gap inside a block sets its line spacing; a clearly wider gap starts a new paragraph.
			val rhythm = current?.first?.let { group -> if (group.size >= 2) group[1].box.top - group[0].box.bottom else null }
			val joins = current != null && last != null && !heading && !current.second &&
				gap <= (last.box.bottom - last.box.top) * JOIN_GAP &&
				(rhythm == null || gap <= rhythm * PARAGRAPH + height / 4) &&
				abs(line.box.left - current.first.first().box.left) <= size.width * SAME_LEFT &&
				ScreenClassifier.distance(line.background, last.background) < 48
			if (joins) current!!.first += line else blocks += mutableListOf(line) to heading
		}
		return blocks.map { (group, heading) ->
			// Lines of one size reflow as a paragraph; a change of size, such as a label and its description, keeps
			// its own line.
			val text = StringBuilder(group.first().text.trim())
			group.zipWithNext().forEach { (a, b) ->
				val ratio = (b.box.bottom - b.box.top).toFloat() / (a.box.bottom - a.box.top).coerceAtLeast(1)
				text.append(if (ratio in 0.85f..1.18f) " " else "\n").append(b.text.trim())
			}
			TextBlock(text.toString(), heading)
		}
	}

	/** Lines on the same row, such as a label and its value, read as one line from left to right. */
	private fun rows(lines: List<ChatLine>): List<ChatLine> {
		val rows = mutableListOf<ChatLine>()
		for (line in lines) {
			val last = rows.lastOrNull()
			val height = (line.box.bottom - line.box.top).coerceAtLeast(1)
			if (last != null && abs(line.box.top - last.box.top) < height * SAME_ROW && line.box.left > last.box.left) {
				val box = PixelRect.within(
					ImageSize(maxOf(last.box.right, line.box.right), maxOf(last.box.bottom, line.box.bottom)),
					last.box.left, minOf(last.box.top, line.box.top), maxOf(last.box.right, line.box.right), maxOf(last.box.bottom, line.box.bottom),
				) ?: last.box
				rows[rows.lastIndex] = ChatLine(last.text.trim() + " " + line.text.trim(), box, last.background)
			} else {
				rows += line
			}
		}
		return rows
	}
}
