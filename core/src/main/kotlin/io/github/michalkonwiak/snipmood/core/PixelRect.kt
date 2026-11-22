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
