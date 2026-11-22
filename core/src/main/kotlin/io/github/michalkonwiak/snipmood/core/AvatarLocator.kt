package io.github.michalkonwiak.snipmood.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Finds round profile pictures in a screenshot from pixels alone: the avatars beside messages, in headers, and in
 * read receipts. Many avatars hold no face at all (a silhouette, a landscape, initials), so a face detector misses
 * them; their shape does not change.
 *
 * Pixels that differ from the page color form connected regions. An avatar region is about as wide as it is tall,
 * fills close to π/4 of its box, as a disk does, leaves the box corners at the page color, and has a filled middle.
 * Bubbles fill nearly all of their box, letters are small, irregular, or hollow, and the input field's round icons
 * are left out. Square avatars and overlapping group avatars are not found.
 */
object AvatarLocator {
	private const val MIN_SIZE = 0.03f
	private const val MAX_SIZE = 0.16f
	private const val MAX_ASPECT_DIFF = 0.18f
	private const val MIN_FILL = 0.66f
	private const val MAX_FILL = 0.88f
	private const val CORNER = 0.14f
	private const val MAX_CORNER_INK = 0.15f
	private const val SAME = 40

	/** The middle of a disk is filled: a photo, a silhouette, or initials. Round letters such as "o" are hollow. */
	private const val MIN_CENTER_INK = 0.7f
	private const val CENTER = 0.3f

	/** The input field at the bottom holds round icons, never avatars. */
	private const val BOTTOM_BAND = 0.08f

	/** [argb] holds [width] by [height] pixels, row by row. */
	fun find(argb: IntArray, width: Int, height: Int): List<PixelRect> {
		require(argb.size == width * height) { "pixel count does not match the size" }
		val page = pageColor(argb)
		val ink = BooleanArray(argb.size) { distance(argb[it], page) > SAME }
		val seen = BooleanArray(argb.size)
		val queue = IntArray(argb.size)
		val found = mutableListOf<PixelRect>()
		val bounds = ImageSize(width, height)
		val minSide = width * MIN_SIZE
		val maxSide = width * MAX_SIZE
		for (start in argb.indices) {
			if (!ink[start] || seen[start]) continue
			var head = 0
			var tail = 0
			queue[tail++] = start
			seen[start] = true
			var left = width
			var top = height
			var right = -1
			var bottom = -1
			while (head < tail) {
				val i = queue[head++]
				val x = i % width
				val y = i / width
				left = min(left, x); right = max(right, x); top = min(top, y); bottom = max(bottom, y)
				if (x > 0 && ink[i - 1] && !seen[i - 1]) { seen[i - 1] = true; queue[tail++] = i - 1 }
				if (x < width - 1 && ink[i + 1] && !seen[i + 1]) { seen[i + 1] = true; queue[tail++] = i + 1 }
				if (y > 0 && ink[i - width] && !seen[i - width]) { seen[i - width] = true; queue[tail++] = i - width }
				if (y < height - 1 && ink[i + width] && !seen[i + width]) { seen[i + width] = true; queue[tail++] = i + width }
			}
			val w = right - left + 1
			val h = bottom - top + 1
			if (w < minSide || h < minSide || w > maxSide || h > maxSide) continue
			if (abs(w - h) > max(w, h) * MAX_ASPECT_DIFF) continue
			val fill = tail.toFloat() / (w * h)
			if (fill < MIN_FILL || fill > MAX_FILL) continue
			if (!cornersClear(ink, width, left, top, w, h)) continue
			if (!centerFilled(ink, width, left, top, w, h)) continue
			if ((top + bottom) / 2f > height * (1 - BOTTOM_BAND)) continue
			PixelRect.within(bounds, left, top, right + 1, bottom + 1)?.let { found += it }
		}
		return found
	}

	/** A disk leaves its box corners empty. Each corner square of [CORNER] of the side must be almost all page. */
	private fun cornersClear(ink: BooleanArray, width: Int, left: Int, top: Int, w: Int, h: Int): Boolean {
		val cw = max(1, (w * CORNER).toInt())
		val ch = max(1, (h * CORNER).toInt())
		for ((cx, cy) in listOf(left to top, left + w - cw to top, left to top + h - ch, left + w - cw to top + h - ch)) {
			var count = 0
			for (y in cy until cy + ch) for (x in cx until cx + cw) if (ink[y * width + x]) count++
			if (count > cw * ch * MAX_CORNER_INK) return false
		}
		return true
	}

	private fun centerFilled(ink: BooleanArray, width: Int, left: Int, top: Int, w: Int, h: Int): Boolean {
		val x0 = left + (w * CENTER).toInt()
		val x1 = left + (w * (1 - CENTER)).toInt()
		val y0 = top + (h * CENTER).toInt()
		val y1 = top + (h * (1 - CENTER)).toInt()
		var count = 0
		var total = 0
		for (y in y0 until y1) for (x in x0 until x1) {
			total++
			if (ink[y * width + x]) count++
		}
		return total > 0 && count >= total * MIN_CENTER_INK
	}

	private fun pageColor(argb: IntArray): Int {
		val counts = HashMap<Int, LongArray>()
		for (i in argb.indices step 7) {
			val p = argb[i]
			val key = (p shr 20 and 0xF shl 8) or (p shr 12 and 0xF shl 4) or (p shr 4 and 0xF)
			val sums = counts.getOrPut(key) { LongArray(4) }
			sums[0]++
			sums[1] += (p shr 16 and 0xFF).toLong()
			sums[2] += (p shr 8 and 0xFF).toLong()
			sums[3] += (p and 0xFF).toLong()
		}
		val s = counts.values.maxBy { it[0] }
		return (0xFF shl 24) or ((s[1] / s[0]).toInt() shl 16) or ((s[2] / s[0]).toInt() shl 8) or (s[3] / s[0]).toInt()
	}

	private fun distance(a: Int, b: Int): Int =
		abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) + abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) + abs((a and 0xFF) - (b and 0xFF))
}
