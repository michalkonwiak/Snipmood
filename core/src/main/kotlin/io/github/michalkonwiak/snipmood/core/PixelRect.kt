package io.github.michalkonwiak.snipmood.core

class PixelRect private constructor(val left: Int, val top: Int, val right: Int, val bottom: Int) {
	val width: Int get() = right - left
	val height: Int get() = bottom - top

	fun intersect(other: PixelRect): PixelRect? {
		val left = maxOf(left, other.left)
		val top = maxOf(top, other.top)
		val right = minOf(right, other.right)
		val bottom = minOf(bottom, other.bottom)
		return if (left < right && top < bottom) PixelRect(left, top, right, bottom) else null
	}

	/** The smallest rect that holds both. */
	fun span(other: PixelRect): PixelRect =
		PixelRect(minOf(left, other.left), minOf(top, other.top), maxOf(right, other.right), maxOf(bottom, other.bottom))

	val area: Long get() = width.toLong() * height

	override fun equals(other: Any?): Boolean =
		other is PixelRect && left == other.left && top == other.top && right == other.right && bottom == other.bottom

	override fun hashCode(): Int = ((left * 31 + top) * 31 + right) * 31 + bottom

	override fun toString(): String = "PixelRect($left, $top, $right, $bottom)"

	companion object {
		fun within(size: ImageSize, left: Int, top: Int, right: Int, bottom: Int): PixelRect? {
			val clampedLeft = minOf(left, right).coerceIn(0, size.width)
			val clampedRight = maxOf(left, right).coerceIn(0, size.width)
			val clampedTop = minOf(top, bottom).coerceIn(0, size.height)
			val clampedBottom = maxOf(top, bottom).coerceIn(0, size.height)
			if (clampedLeft == clampedRight || clampedTop == clampedBottom) return null
			return PixelRect(clampedLeft, clampedTop, clampedRight, clampedBottom)
		}
	}
}

/** True when [covers] together hide every pixel of this rect, even if none of them does alone. */
fun PixelRect.isHiddenBy(covers: List<PixelRect>): Boolean {
	val parts = covers.mapNotNull { it.intersect(this) }
	val xs = (parts.flatMap { listOf(it.left, it.right) } + left + right).distinct().sorted()
	val ys = (parts.flatMap { listOf(it.top, it.bottom) } + top + bottom).distinct().sorted()
	// Between neighboring edges every cell is either fully inside a part or fully outside it.
	return xs.zipWithNext().all { (x0, x1) -> ys.zipWithNext().all { (y0, y1) -> parts.any { it.left <= x0 && it.right >= x1 && it.top <= y0 && it.bottom >= y1 } } }
}
