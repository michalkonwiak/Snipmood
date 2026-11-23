package io.github.michalkonwiak.snipmood.core

/** The source edge that the user sees on [side] of the screen: a quarter turn clockwise brings the left edge to the top. */
fun QuarterTurn.sourceEdge(side: Handle): Handle {
	val edges = listOf(Handle.TOP, Handle.RIGHT, Handle.BOTTOM, Handle.LEFT)
	return edges[(edges.indexOf(side) - ordinal + edges.size) % edges.size]
}

/** [rect] with one visible edge moved in or out by a step, or null when it cannot move further. */
fun EditDocument.withEdgeMoved(rect: PixelRect, side: Handle, inward: Boolean): PixelRect? {
	val step = (minOf(sourceSize.width, sourceSize.height) / 40).coerceAtLeast(1) * if (inward) 1 else -1
	val edge = rotation.sourceEdge(side)
	val moved = PixelRect.within(
		sourceSize,
		rect.left + if (edge == Handle.LEFT) step else 0,
		rect.top + if (edge == Handle.TOP) step else 0,
		rect.right - if (edge == Handle.RIGHT) step else 0,
		rect.bottom - if (edge == Handle.BOTTOM) step else 0,
	) ?: return null
	return moved.takeIf { it != rect && it.width >= EditDocument.MIN_CROP_SIDE && it.height >= EditDocument.MIN_CROP_SIDE }
}

/** Where something is in the picture as the user sees it, in thirds: -1, 0, or 1 across and down. */
data class Place(val across: Int, val down: Int)

fun EditDocument.placeOf(rect: PixelRect): Place {
	val content = contentSize(sourceSize, crop, rotation)
	val area = contentMapping(sourceSize, crop, rotation).toOutput(rect)
	fun third(middle: Float, length: Int) = when {
		middle < length / 3f -> -1
		middle > length * 2 / 3f -> 1
		else -> 0
	}
	return Place(third((area.left + area.right) / 2f, content.width), third((area.top + area.bottom) / 2f, content.height))
}

enum class Nudge { UP, DOWN, LEFT, RIGHT, GROW, SHRINK }

fun EditDocument.centeredCoverRect(): PixelRect {
	val area = crop ?: PixelRect.within(sourceSize, 0, 0, sourceSize.width, sourceSize.height)!!
	val width = maxOf(1, area.width / 3)
	val height = maxOf(1, area.height / 12)
	val left = area.left + (area.width - width) / 2
	val top = area.top + (area.height - height) / 2
	return PixelRect.within(sourceSize, left, top, left + width, top + height)!!
}

fun EditDocument.nudgeStep(): Int {
	val area = crop ?: PixelRect.within(sourceSize, 0, 0, sourceSize.width, sourceSize.height)!!
	return maxOf(1, minOf(area.width, area.height) / 40)
}

fun EditDocument.nudged(rect: PixelRect, nudge: Nudge): PixelRect? {
	val step = nudgeStep()
	val size = sourceSize
	fun moved(dx: Int, dy: Int): PixelRect? {
		val (sx, sy) = rotation.visualToSourceDelta(dx, dy)
		val left = (rect.left + sx).coerceIn(0, size.width - rect.width)
		val top = (rect.top + sy).coerceIn(0, size.height - rect.height)
		return PixelRect.within(size, left, top, left + rect.width, top + rect.height)
	}
	return when (nudge) {
		Nudge.UP -> moved(0, -step)
		Nudge.DOWN -> moved(0, step)
		Nudge.LEFT -> moved(-step, 0)
		Nudge.RIGHT -> moved(step, 0)
		Nudge.GROW -> PixelRect.within(size, rect.left - step, rect.top - step, rect.right + step, rect.bottom + step)
		Nudge.SHRINK -> if (rect.width <= 2 * step + MIN_SIDE || rect.height <= 2 * step + MIN_SIDE) {
			null
		} else {
			PixelRect.within(size, rect.left + step, rect.top + step, rect.right - step, rect.bottom - step)
		}
	}
}

private const val MIN_SIDE = 4

fun QuarterTurn.visualToSourceDelta(dx: Int, dy: Int): Pair<Int, Int> = when (this) {
	QuarterTurn.R0 -> dx to dy
	QuarterTurn.R90 -> dy to -dx
	QuarterTurn.R180 -> -dx to -dy
	QuarterTurn.R270 -> -dy to dx
}
