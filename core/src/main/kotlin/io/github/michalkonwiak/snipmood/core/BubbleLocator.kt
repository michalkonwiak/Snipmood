package io.github.michalkonwiak.snipmood.core

import kotlin.math.abs
import kotlin.math.max

/** What a line of text sits on. Known only for screens with a wallpaper, where one page color says nothing. */
sealed interface LineGround {
	data object Unknown : LineGround

	/** Straight on the wallpaper, as names and dates are. */
	data object Page : LineGround

	data class Bubble(val rect: PixelRect) : LineGround
}

/**
 * Finds the bubble behind a line from the pixels around it: one even color that ends at a sharp, straight edge on both
 * sides. Text on a wallpaper has neither, whether the wallpaper is busy or a smooth gradient.
 */
object BubbleLocator {
	/** With less than this share of the sides near one color, the screen has a wallpaper. */
	private const val FLAT = 0.5f
	private const val NEAR = 20

	private const val SAME = 16
	private const val EVEN = 0.4f
	private const val ROWS = 7
	private const val AGREE = 5
	private const val EDGE_SPREAD = 0.015f
	private const val LANE = 0.012f
	private const val SAME_TEXT = 0.008f
	private const val OUTGOING = 0.18f
	private const val OUTGOING_RIGHT = 0.1f
	private const val TWIN = 10
	private const val MAX_PADDING = 0.09f

	/**
	 * A page shows its color along both sides of the screen, whatever the pictures and bubbles between them. A wallpaper
	 * reaches the sides. Covers rarely do, so they hardly change the answer.
	 */
	fun hasWallpaper(argb: IntArray, width: Int, height: Int): Boolean {
		require(argb.size == width * height) { "pixel count does not match the size" }
		val side = width / 100
		val sides = IntArray((height - height / 5).coerceAtLeast(1) * 2) { i ->
			val y = (height / 10 + i / 2).coerceAtMost(height - 1)
			argb[y * width + if (i % 2 == 0) side else width - 1 - side]
		}
		val page = Pixels.pageColor(sides)
		return sides.count { distance(it, page) <= NEAR } < sides.size * FLAT
	}

	/** The ground of each line, in the order of [lines]. */
	fun grounds(argb: IntArray, width: Int, height: Int, lines: List<ChatLine>): List<LineGround> {
		require(argb.size == width * height) { "pixel count does not match the size" }
		val rects = lines.map { bubble(argb, width, height, it.box, it.background.argb) }
		// Incoming bubbles stand in one lane: they share a left edge, and their text starts at one distance from it.
		// Text on a wallpaper can look enclosed by its shapes, but not in the lane.
		val incoming = lines.indices.filter { i -> rects[i]?.let { !isOutgoing(it, width) } == true }
		fun lane(seed: Int): List<Int> = incoming.filter { i ->
			abs(rects[i]!!.left - rects[seed]!!.left) <= width * LANE && abs(lines[i].box.left - lines[seed].box.left) <= width * SAME_TEXT
		}
		val lane = incoming.map(::lane).maxByOrNull { it.size }.orEmpty().toSet().takeIf { it.size >= 2 }.orEmpty()
		// Apps pad the text alike on both sides of the conversation. An emoji at the end hides the right padding.
		val padding = lane.map { lines[it].box.left - rects[it]!!.left }.sorted().let { it.getOrNull(it.size / 2) }
		fun padded(i: Int, rect: PixelRect): Boolean {
			val left = lines[i].box.left - rect.left
			return abs(left - (rect.right - lines[i].box.right)) <= width * LANE || padding != null && abs(left - padding) <= width * LANE
		}
		val kept = rects.mapIndexed { i, rect -> rect?.takeIf { i in lane || (isOutgoing(it, width) || lane.isEmpty()) && padded(i, it) } }
		return lines.mapIndexed { index, line ->
			val rect = kept[index] ?: merged(argb, width, height, line, lines, kept)
			if (rect != null) LineGround.Bubble(rect) else LineGround.Page
		}
	}

	/** A bubble whose edge melts into a dark part of the wallpaper: in the lane of another, with its color behind the text. */
	private fun merged(argb: IntArray, width: Int, height: Int, line: ChatLine, lines: List<ChatLine>, rects: List<PixelRect?>): PixelRect? {
		if (evenness(argb, width, line.box, line.background.argb) < EVEN) return null
		val twin = lines.indices.firstOrNull { i ->
			val rect = rects[i] ?: return@firstOrNull false
			abs(lines[i].box.left - line.box.left) <= width * SAME_TEXT && distance(lines[i].background.argb, line.background.argb) <= TWIN &&
				rect.left < width - rect.right
		} ?: return null
		val pad = line.box.height / 3
		return PixelRect.within(
			ImageSize(width, height), rects[twin]!!.left, (line.box.top - pad).coerceAtLeast(0),
			(line.box.right + line.box.left - rects[twin]!!.left).coerceAtMost(width), (line.box.bottom + pad).coerceAtMost(height),
		)
	}

	private fun evenness(argb: IntArray, width: Int, box: PixelRect, color: Int): Float {
		var same = 0
		var count = 0
		for (y in box.top until box.bottom step 2) for (x in box.left until box.right step 2) {
			count++
			if (distance(argb[y * width + x], color) <= SAME) same++
		}
		return same.toFloat() / count
	}

	/** A bubble of the person who took the screenshot starts well away from the left edge and ends near the right one. */
	internal fun isOutgoing(bubble: PixelRect, width: Int): Boolean = 
		bubble.left > width * OUTGOING && width - bubble.right <= width * OUTGOING_RIGHT

	private fun bubble(argb: IntArray, width: Int, height: Int, box: PixelRect, color: Int): PixelRect? {
		if (evenness(argb, width, box, color) < EVEN) return null
		val rows = List(ROWS) { box.top + (box.height * (it + 1)) / (ROWS + 1) }
		val reach = (width * MAX_PADDING).toInt()
		val left = agreed(rows.map { y -> exit(box.left, -1, reach) { x -> inside(argb, width, height, x, y, color) } }, width) ?: return null
		// A short line in a wide bubble ends far from its edge, so the right side may be anywhere.
		val right = agreed(rows.map { y -> exit(box.right - 1, 1, width) { x -> inside(argb, width, height, x, y, color) } }, width) ?: return null
		if (left <= 1 || right >= width - 2) return null
		// The padding beside the text holds no letters, so it runs up and down to the bubble's own edges.
		val padding = (left + box.left) / 2
		val middle = (box.top + box.bottom) / 2
		val top = exit(middle, -1, height) { y -> inside(argb, width, height, padding, y, color) } ?: return null
		val bottom = exit(middle, 1, height) { y -> inside(argb, width, height, padding, y, color) } ?: return null
		return PixelRect.within(
			ImageSize(width, height), left, minOf(top + 1, box.top).coerceAtLeast(0), right, max(bottom, box.bottom).coerceAtMost(height),
		)
	}

	private fun inside(argb: IntArray, width: Int, height: Int, x: Int, y: Int, color: Int): Boolean? =
		if (x < 0 || y < 0 || x >= width || y >= height) null else distance(argb[y * width + x], color) <= SAME

	/** The first of two outside pixels in a row, or null when none is within [reach] or the screen ends first. */
	private fun exit(from: Int, step: Int, reach: Int, inside: (Int) -> Boolean?): Int? {
		var at = from
		// OCR boxes can end inside a letter, so leave the letters first.
		var moved = 0
		while (moved <= reach && inside(at) == false && moved < GLYPH) {
			at += step
			moved++
		}
		var seenInside = false
		while (moved <= reach) {
			val here = inside(at) ?: return null
			val next = inside(at + step) ?: return null
			if (here) seenInside = true
			if (seenInside && !here && !next) return at
			at += step
			moved++
		}
		return null
	}

	private fun agreed(exits: List<Int?>, width: Int): Int? {
		val sorted = exits.filterNotNull().sorted()
		if (sorted.size < AGREE) return null
		val middle = sorted[sorted.size / 2]
		return middle.takeIf { sorted.count { abs(it - middle) <= width * EDGE_SPREAD } >= AGREE }
	}

	private fun distance(a: Int, b: Int): Int =
		abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) + abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) + abs((a and 0xFF) - (b and 0xFF))

	private const val GLYPH = 6
}
