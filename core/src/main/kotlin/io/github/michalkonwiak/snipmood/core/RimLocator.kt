package io.github.michalkonwiak.snipmood.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Finds round profile pictures over a wallpaper, where [AvatarLocator] has no page color to tell them from. It looks
 * for circles of edges whose gradient points along the radius, only where chats put avatars: the left gutter, the
 * read receipts at the right edge, and the header.
 *
 * A textured wallpaper draws weak circles of its own, so one circle is not enough unless it is nearly perfect.
 * Avatars beside messages share a column and a size, and receipts share a row, and that is what is required.
 */
object RimLocator {
	private const val ANALYSIS_WIDTH = 540
	/** Taller than any phone. A taller image is several screens. */
	private const val MAX_ASPECT = 2.6f
	private const val RAYS = 48
	private const val STRONG_EDGE = 16f
	private const val RADIAL = 0.85f
	/** The rim of a photo beats circles inside the photo, which score about the same. */
	private const val OUTER = 6f
	/** Every second place is tried first. A circle next to one keeps most of its score. */
	private const val COARSE = 2
	private const val COARSE_LOSS = 0.25f
	private const val RADIUS_STEP = 0.75f
	private const val TOP = 0.11f
	private const val BOTTOM = 0.91f

	private const val SURE = 0.95f
	private const val LIKELY = 0.86f
	private const val IN_COLUMN = 0.82f
	private const val RECEIPT = 0.92f
	private const val RECEIPT_IN_ROW = 0.85f

	internal data class Circle(val x: Float, val y: Float, val r: Float, val score: Float)

	/**
	 * [argb] holds [width] by [height] pixels, row by row. A long scrolling capture is searched screen by screen, which
	 * bounds the memory. An interrupted thread stops with [InterruptedException].
	 */
	fun find(argb: IntArray, width: Int, height: Int): List<PixelRect> {
		require(argb.size == width * height) { "pixel count does not match the size" }
		val part = (width * MAX_ASPECT).toInt().coerceAtLeast(1)
		if (height <= part) return search(argb, width, 0, height, height)
		val step = (part - width / 5).coerceAtLeast(1)
		val found = mutableListOf<PixelRect>()
		var top = 0
		while (top < height) {
			val bottom = minOf(height, top + part)
			search(argb, width, top, bottom, height).forEach { rect ->
				if (found.none { it.left < rect.right && rect.left < it.right && it.top < rect.bottom && rect.top < it.bottom }) found += rect
			}
			if (bottom == height) break
			top += step
		}
		return found
	}

	private fun search(argb: IntArray, width: Int, top: Int, bottom: Int, height: Int): List<PixelRect> {
		val factor = (width + ANALYSIS_WIDTH - 1) / ANALYSIS_WIDTH
		val edges = Edges.of(argb, width, top, bottom, factor)
		if (edges.width < 100 || edges.height < 100) return emptyList()
		// The header and the input field are left out where the screen has them: at its very top and bottom.
		val screen = minOf(height, (width * MAX_ASPECT).toInt()) / factor
		val from = if (top == 0) TOP * screen else 0f
		val to = if (bottom == height) edges.height - (1 - BOTTOM) * screen else edges.height.toFloat()
		val bounds = ImageSize(width, height)
		val circles = gutter(edges, from, to) + receipts(edges, from, to) + if (top == 0) header(edges, screen) else emptyList()
		return circles.mapNotNull { c ->
			fun at(value: Float) = (value * factor).roundToInt()
			PixelRect.within(
				bounds,
				at(c.x - c.r).coerceAtLeast(0), (top + at(c.y - c.r)).coerceAtLeast(0),
				at(c.x + c.r + 1).coerceAtMost(width), (top + at(c.y + c.r + 1)).coerceAtMost(height),
			)
		}
	}

	/** The avatars beside messages: at least two share a column and a size, or one is a nearly perfect circle. */
	private fun gutter(edges: Edges, from: Float, to: Float): List<Circle> {
		val w = edges.width
		val zone = Zone(0.03f * w, 0.125f * w, from, to)
		val radii = radii(0.026f * w, 0.052f * w)
		val peaks = edges.peaks(zone, radii, LIKELY)
		val columns = peaks.map { seed -> peaks.filter { it.sharesColumn(seed, w) } }
		val column = columns.maxWithOrNull(compareBy({ it.size }, { group -> group.sumOf { it.score.toDouble() } })) ?: return emptyList()
		if (column.size < 2) return peaks.filter { it.score >= SURE }.take(1)
		val x = column.map { it.x }.sorted()[column.size / 2]
		val r = column.map { it.r }.sorted()[column.size / 2]
		// The column and the size are known now, so a dark photo with a faint rim is accepted with less.
		val lane = Zone(x - 0.008f * w, x + 0.008f * w + 1, zone.top, zone.bottom)
		return edges.peaks(lane, radii(r - 0.004f * w, r + 0.004f * w), IN_COLUMN)
	}

	private fun Circle.sharesColumn(other: Circle, w: Int) = abs(x - other.x) <= 0.012f * w && abs(r - other.r) <= 0.006f * w

	/** Small avatars at the right edge. Others in the same row stand to the left, each close to the next. */
	private fun receipts(edges: Edges, from: Float, to: Float): List<Circle> {
		val w = edges.width
		val peaks = edges.peaks(Zone(0.6f * w, 0.975f * w, from, to), radii(0.015f * w, 0.026f * w), RECEIPT_IN_ROW)
		val found = mutableListOf<Circle>()
		for (anchor in peaks.filter { it.x >= 0.9f * w && it.score >= RECEIPT }) {
			found += anchor
			var last = anchor
			while (true) {
				last = peaks.filter { it !in found && abs(it.y - anchor.y) <= 0.008f * w && last.x - it.x in anchor.r * 1.4f..anchor.r * 3.6f }
					.maxByOrNull { it.x } ?: break
				found += last
			}
		}
		return found.distinct()
	}

	private fun header(edges: Edges, screen: Int): List<Circle> {
		val w = edges.width
		return edges.peaks(Zone(0.08f * w, 0.3f * w, 0.04f * screen, TOP * screen), radii(0.03f * w, 0.065f * w), LIKELY).take(1)
	}

	private fun radii(from: Float, to: Float): List<Float> = generateSequence(from) { it + RADIUS_STEP }.takeWhile { it <= to }.toList()

	private data class Zone(val left: Float, val right: Float, val top: Float, val bottom: Float)

	private class Edges(val width: Int, val height: Int, private val gx: FloatArray, private val gy: FloatArray) {
		private val magnitude = FloatArray(gx.size) { hypot(gx[it], gy[it]) }

		/** The best circles in [zone], at most one per place, best first. */
		fun peaks(zone: Zone, radii: List<Float>, least: Float): List<Circle> {
			val found = mutableListOf<Circle>()
			for (r in radii) {
				val rim = Rim(r, width)
				val xs = max(rim.reach, zone.left.toInt())..min(width - 1 - rim.reach, zone.right.toInt())
				val ys = max(rim.reach, zone.top.toInt())..min(height - 1 - rim.reach, zone.bottom.toInt())
				for (y in ys step COARSE) {
					if (Thread.currentThread().isInterrupted) throw InterruptedException()
					for (x in xs step COARSE) {
						if (score(y * width + x, rim, least - COARSE_LOSS) == 0f) continue
						for (ny in max(ys.first, y - 1)..min(ys.last, y + 1)) for (nx in max(xs.first, x - 1)..min(xs.last, x + 1)) {
							val score = score(ny * width + nx, rim, least)
							if (score > 0f) found += Circle(nx.toFloat(), ny.toFloat(), r, score)
						}
					}
				}
			}
			val kept = mutableListOf<Circle>()
			for (c in found.sortedByDescending { it.score + OUTER * it.r / width }) {
				if (kept.none { hypot(it.x - c.x, it.y - c.y) < max(it.r, c.r) }) kept += c
			}
			return kept
		}

		/** The share of the rim with a strong edge across it, or 0 when it is under [least]. */
		private fun score(center: Int, rim: Rim, least: Float): Float {
			var sum = 0f
			val needed = least * RAYS
			for (k in 0 until RAYS) {
				val ray = rim.order[k]
				var best = 0f
				for (d in 0..2) {
					val i = center + rim.offsets[k * 3 + d]
					val across = abs(gx[i] * COS[ray] + gy[i] * SIN[ray])
					if (across > best && across > magnitude[i] * RADIAL) best = across
				}
				sum += if (best > STRONG_EDGE) 1f else best / STRONG_EDGE
				if (sum + (RAYS - 1 - k) < needed) return 0f
			}
			return sum / RAYS
		}

		/** Where the rim of a circle lies in the pixel array, relative to its center, so a score is lookups only. */
		private class Rim(r: Float, width: Int) {
			/** Far apart rays first, so a place with no circle is given up quickly. */
			val order = IntArray(RAYS) { it * 19 % RAYS }
			val offsets = IntArray(RAYS * 3) { i ->
				val ray = order[i / 3]
				val d = i % 3 - 1
				((r + d) * SIN[ray]).roundToInt() * width + ((r + d) * COS[ray]).roundToInt()
			}
			val reach = r.toInt() + 3
		}

		companion object {
			fun of(argb: IntArray, width: Int, top: Int, bottom: Int, factor: Int): Edges {
				val w = width / factor
				val h = (bottom - top) / factor
				val channels = Array(3) { FloatArray(w * h) }
				for (y in 0 until h) for (x in 0 until w) {
					var r = 0
					var g = 0
					var b = 0
					for (dy in 0 until factor) for (dx in 0 until factor) {
						val p = argb[(top + y * factor + dy) * width + x * factor + dx]
						r += p shr 16 and 0xFF
						g += p shr 8 and 0xFF
						b += p and 0xFF
					}
					val n = (factor * factor).toFloat()
					channels[0][y * w + x] = r / n
					channels[1][y * w + x] = g / n
					channels[2][y * w + x] = b / n
				}
				val gx = FloatArray(w * h)
				val gy = FloatArray(w * h)
				for (y in 1 until h - 1) for (x in 1 until w - 1) {
					val i = y * w + x
					for (c in channels) {
						val dx = (c[i + 1] - c[i - 1]) / 2
						val dy = (c[i + w] - c[i - w]) / 2
						if (abs(dx) + abs(dy) > abs(gx[i]) + abs(gy[i])) {
							gx[i] = dx
							gy[i] = dy
						}
					}
				}
				return Edges(w, h, gx, gy)
			}
		}
	}

	private val COS = FloatArray(RAYS) { cos((it + 0.5) * 2 * PI / RAYS).toFloat() }
	private val SIN = FloatArray(RAYS) { sin((it + 0.5) * 2 * PI / RAYS).toFloat() }
}
