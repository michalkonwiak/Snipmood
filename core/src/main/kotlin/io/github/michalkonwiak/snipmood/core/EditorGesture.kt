package io.github.michalkonwiak.snipmood.core

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** A resize handle, named by the source-space edges it moves: [x] and [y] are -1 for left or top, 1 for right or bottom, 0 for none. */
enum class Handle(val x: Int, val y: Int) {
	TOP_LEFT(-1, -1),
	TOP(0, -1),
	TOP_RIGHT(1, -1),
	RIGHT(1, 0),
	BOTTOM_RIGHT(1, 1),
	BOTTOM(0, 1),
	BOTTOM_LEFT(-1, 1),
	LEFT(-1, 0),
}

sealed interface Gesture {
	val startView: ViewPoint
	val currentView: ViewPoint

	data class Draw(override val startView: ViewPoint, override val currentView: ViewPoint) : Gesture

	data class Move(val region: RedactionRegion, override val startView: ViewPoint, override val currentView: ViewPoint) : Gesture

	data class Resize(val region: RedactionRegion, val handle: Handle, override val startView: ViewPoint, override val currentView: ViewPoint) : Gesture

	/** Two fingers on one cover, [startA] and [startB] when the second one landed. */
	data class Scale(val region: RedactionRegion, val startA: ViewPoint, val startB: ViewPoint, val currentA: ViewPoint, val currentB: ViewPoint) : Gesture {
		override val startView: ViewPoint get() = middle(startA, startB)
		override val currentView: ViewPoint get() = middle(currentA, currentB)
		val factor: Float get() = distance(currentA, currentB) / distance(startA, startB).coerceAtLeast(1f)
	}
}

/** The existing cover this gesture changes, or null while a new one is drawn. */
val Gesture.target: RedactionRegion?
	get() = when (this) {
		is Gesture.Draw -> null
		is Gesture.Move -> region
		is Gesture.Resize -> region
		is Gesture.Scale -> region
	}

private fun middle(a: ViewPoint, b: ViewPoint) = ViewPoint((a.x + b.x) / 2f, (a.y + b.y) / 2f)

private fun distance(a: ViewPoint, b: ViewPoint): Float = hypot(a.x - b.x, a.y - b.y)

sealed interface GestureResult {
	/** [select] is the region to select after the command: the region that was moved, resized, or drawn. */
	data class Command(val command: EditCommand, val select: RegionId? = null) : GestureResult

	data class Select(val regionId: RegionId?) : GestureResult

	data object Nothing : GestureResult
}

/**
 * Touch rules in viewport pixels. [handleRadius] is how far outside a cover its handles reach, [tapSlop] how far a
 * finger may move and still tap, and [minSize] the smallest side a resize leaves on screen.
 */
data class GestureRules(
	val handleRadius: Float,
	val tapSlop: Float,
	val minSize: Float = 0f,
	/** A cover with a side shorter than this on screen has one grip, at its bottom right. */
	val thinSide: Float = 0f,
	/** An edge shorter than this on screen has no handle of its own. */
	val edgeRoom: Float = 0f,
)

/** The handles [rect] has at its size on screen. What is drawn and what can be grabbed is the same set. */
fun visibleHandles(rect: PixelRect, projection: EditorProjection, rules: GestureRules): List<Handle> {
	val area = projection.viewportOf(rect)
	val width = area.right - area.left
	val height = area.bottom - area.top
	if (minOf(width, height) < rules.thinSide) {
		return listOf(Handle.entries.filter { it.x != 0 && it.y != 0 }.maxBy { handle -> projection.toViewport(handlePoint(rect, handle)).let { it.x + it.y } })
	}
	return Handle.entries.filter { handle ->
		if (handle.x != 0 && handle.y != 0) return@filter true
		// Where the handle lands says which edge it is on, at any rotation.
		val point = projection.toViewport(handlePoint(rect, handle))
		val onSide = abs(point.x - area.left) < 1f || abs(point.x - area.right) < 1f
		(if (onSide) height else width) >= rules.edgeRoom
	}
}

/** The trash shown while a cover is dragged: dropping the cover with the finger inside it deletes the cover. */
data class TrashZone(val center: ViewPoint, val radius: Float) {
	fun contains(point: ViewPoint): Boolean {
		val dx = point.x - center.x
		val dy = point.y - center.y
		return dx * dx + dy * dy <= radius * radius
	}
}

/**
 * True while a cover is dragged with the finger over the trash, so letting go would delete it. A cover picked up inside
 * the trash area is only being moved, so it is never deleted there by accident.
 */
fun Gesture.isOverTrash(trash: TrashZone?, rules: GestureRules): Boolean =
	this is Gesture.Move && trash != null && !isTap(rules) && trash.contains(currentView) && !trash.contains(startView)

/**
 * Decides what a finger that lands at [at] will do (ADR-0009). A handle of the selected cover resizes it. Otherwise a
 * finger on any cover moves it, the selected one first, then the topmost. Anywhere else, it draws a new cover.
 */
fun beginGesture(document: EditDocument, selected: RegionId?, projection: EditorProjection, at: ViewPoint, rules: GestureRules): Gesture {
	val chosen = document.redactions.firstOrNull { it.id == selected }
	if (chosen != null) handleAt(chosen.rect, projection, at, rules)?.let { return Gesture.Resize(chosen, it, at, at) }
	val source = projection.toSource(at)
	val grabbed = chosen?.takeIf { it.rect.contains(source) } ?: document.redactions.lastOrNull { it.rect.contains(source) }
	return if (grabbed != null) Gesture.Move(grabbed, at, at) else Gesture.Draw(at, at)
}

/**
 * Turns a one-finger gesture on a cover into a [Gesture.Scale] when the second finger also lands on that cover, or
 * within reach of it. Null means the two fingers zoom the image instead.
 */
fun Gesture.pinchedBy(first: ViewPoint, second: ViewPoint, projection: EditorProjection, rules: GestureRules): Gesture.Scale? {
	val region = target ?: return null
	val a = projection.toViewport(ViewPoint(region.rect.left.toFloat(), region.rect.top.toFloat()))
	val b = projection.toViewport(ViewPoint(region.rect.right.toFloat(), region.rect.bottom.toFloat()))
	val reach = rules.handleRadius
	val onCover = second.x in minOf(a.x, b.x) - reach..maxOf(a.x, b.x) + reach && second.y in minOf(a.y, b.y) - reach..maxOf(a.y, b.y) + reach
	return if (onCover) Gesture.Scale(region, first, second, first, second) else null
}

/** Keeps the gesture on the same image points after the view moved by [dx], [dy]. The finger itself did not move. */
fun Gesture.scrolledBy(dx: Float, dy: Float): Gesture {
	val start = ViewPoint(startView.x + dx, startView.y + dy)
	return when (this) {
		is Gesture.Draw -> copy(startView = start)
		is Gesture.Move -> copy(startView = start)
		is Gesture.Resize -> copy(startView = start)
		is Gesture.Scale -> this
	}
}

/**
 * The handle under [at], if any. Outside the cover a handle reaches [GestureRules.handleRadius]. Inside, it reaches
 * only a quarter of the cover's shorter side on screen, so the middle of a small cover always moves it.
 */
fun handleAt(rect: PixelRect, projection: EditorProjection, at: ViewPoint, rules: GestureRules): Handle? {
	val a = projection.toViewport(ViewPoint(rect.left.toFloat(), rect.top.toFloat()))
	val b = projection.toViewport(ViewPoint(rect.right.toFloat(), rect.bottom.toFloat()))
	val inside = at.x in minOf(a.x, b.x)..maxOf(a.x, b.x) && at.y in minOf(a.y, b.y)..maxOf(a.y, b.y)
	val reach = if (inside) minOf(rules.handleRadius, minOf(abs(b.x - a.x), abs(b.y - a.y)) / 4f) else rules.handleRadius
	return visibleHandles(rect, projection, rules)
		.map { it to projection.toViewport(handlePoint(rect, it)) }
		.map { (handle, point) -> handle to maxOf(abs(point.x - at.x), abs(point.y - at.y)) }
		.filter { (_, distance) -> distance <= reach }
		.minByOrNull { (_, distance) -> distance }
		?.first
}

/** Where [handle] sits on [rect], in source space. */
fun handlePoint(rect: PixelRect, handle: Handle): ViewPoint = ViewPoint(
	when (handle.x) { -1 -> rect.left.toFloat(); 1 -> rect.right.toFloat(); else -> (rect.left + rect.right) / 2f },
	when (handle.y) { -1 -> rect.top.toFloat(); 1 -> rect.bottom.toFloat(); else -> (rect.top + rect.bottom) / 2f },
)

fun Gesture.movedTo(at: ViewPoint): Gesture = when (this) {
	is Gesture.Draw -> copy(currentView = at)
	is Gesture.Move -> copy(currentView = at)
	is Gesture.Resize -> copy(currentView = at)
	is Gesture.Scale -> this
}

fun Gesture.isTap(rules: GestureRules): Boolean =
	this !is Gesture.Scale && abs(currentView.x - startView.x) < rules.tapSlop && abs(currentView.y - startView.y) < rules.tapSlop

fun Gesture.currentRect(projection: EditorProjection, rules: GestureRules = GestureRules(0f, 0f)): PixelRect? {
	val size = projection.sourceSize
	return when (this) {
		is Gesture.Draw -> projection.toSourceRect(startView, currentView)
		is Gesture.Move -> {
			val from = projection.toSource(startView)
			val to = projection.toSource(currentView)
			val dx = (to.x - from.x).roundToInt()
			val dy = (to.y - from.y).roundToInt()
			val r = region.rect
			val left = (r.left + dx).coerceIn(0, size.width - r.width)
			val top = (r.top + dy).coerceIn(0, size.height - r.height)
			PixelRect.within(size, left, top, left + r.width, top + r.height)
		}
		is Gesture.Resize -> {
			// The handle follows the finger by the drag, so grabbing it a little off its point does not make it jump.
			val from = projection.toSource(startView)
			val to = projection.toSource(currentView)
			val r = region.rect
			val min = minSourceSize(projection, rules)
			val (left, right) = resizedSpan(r.left, r.right, handle.x, to.x - from.x, min.x, size.width)
			val (top, bottom) = resizedSpan(r.top, r.bottom, handle.y, to.y - from.y, min.y, size.height)
			PixelRect.within(size, left, top, right, bottom)
		}
		is Gesture.Scale -> {
			// The image point between the fingers stays between them, so the cover grows around it and follows it.
			val from = projection.toSource(startView)
			val to = projection.toSource(currentView)
			val r = region.rect
			val least = minSourceSize(projection, rules).x.roundToInt()
			val width = (r.width * factor).roundToInt().coerceIn(minOf(least, r.width).coerceAtLeast(1), size.width)
			val height = (r.height * factor).roundToInt().coerceIn(minOf(least, r.height).coerceAtLeast(1), size.height)
			val x = to.x + ((r.left + r.right) / 2f - from.x) * width / r.width
			val y = to.y + ((r.top + r.bottom) / 2f - from.y) * height / r.height
			val left = (x - width / 2f).roundToInt().coerceIn(0, size.width - width)
			val top = (y - height / 2f).roundToInt().coerceIn(0, size.height - height)
			PixelRect.within(size, left, top, left + width, top + height)
		}
	}
}

fun Gesture.finish(
	document: EditDocument,
	projection: EditorProjection,
	rules: GestureRules,
	fill: OpaqueColor,
	trash: TrashZone? = null,
	newId: () -> RegionId,
): GestureResult {
	if (this is Gesture.Move && isOverTrash(trash, rules)) return GestureResult.Command(EditCommand.RemoveRegion(region.id))
	if (isTap(rules)) {
		val point = projection.toSource(startView)
		return GestureResult.Select(document.redactions.lastOrNull { it.rect.contains(point) }?.id)
	}
	val rect = currentRect(projection, rules) ?: return GestureResult.Nothing
	return when (this) {
		is Gesture.Draw -> newId().let { id -> GestureResult.Command(EditCommand.AddRegion(id, rect, RedactionMethod.SolidFill(fill)), select = id) }
		is Gesture.Move -> updated(region, rect)
		is Gesture.Resize -> updated(region, rect)
		is Gesture.Scale -> updated(region, rect)
	}
}

/** A grabbed region is selected even when the drag ends where it started, for example against the image edge. */
private fun updated(region: RedactionRegion, rect: PixelRect): GestureResult =
	if (rect == region.rect) GestureResult.Select(region.id) else GestureResult.Command(EditCommand.UpdateRegion(region.id, rect), select = region.id)

/** [GestureRules.minSize] in source pixels along each source axis. */
private fun minSourceSize(projection: EditorProjection, rules: GestureRules): ViewPoint {
	val origin = projection.toSource(ViewPoint(0f, 0f))
	val across = projection.toSource(ViewPoint(rules.minSize, 0f))
	val down = projection.toSource(ViewPoint(0f, rules.minSize))
	// A quarter turn swaps the axes, so take the larger component of both screen directions.
	val perPixel = maxOf(abs(across.x - origin.x) + abs(down.x - origin.x), abs(across.y - origin.y) + abs(down.y - origin.y))
	return ViewPoint(perPixel, perPixel)
}

/**
 * Moves one edge of the span [start, end] by [delta] when [side] is -1 (start) or 1 (end), and keeps it at least
 * [min] long and inside [0, limit]. The edge stops at the minimum instead of flipping past the other edge. A span
 * already shorter than [min], such as a thin line of text, may grow but not shrink.
 */
private fun resizedSpan(start: Int, end: Int, side: Int, delta: Float, min: Float, limit: Int): Pair<Int, Int> {
	val least = min.roundToInt().coerceIn(1, end - start)
	return when (side) {
		-1 -> (start + delta.roundToInt()).coerceIn(0, end - least).let { it to end }
		1 -> start to (end + delta.roundToInt()).coerceIn(start + least, limit)
		else -> start to end
	}
}

fun PixelRect.contains(point: ViewPoint): Boolean = point.x >= left && point.x < right && point.y >= top && point.y < bottom

val CROP_REGION_ID: RegionId = RegionId("crop")

fun EditDocument.asCropEditing(): EditDocument {
	val full = PixelRect.within(sourceSize, 0, 0, sourceSize.width, sourceSize.height)!!
	return copy(redactions = listOf(RedactionRegion(CROP_REGION_ID, crop ?: full, RedactionMethod.SolidFill(OpaqueColor.Black))), crop = null)
}

fun GestureResult.asCropCommand(): EditCommand? {
	val command = (this as? GestureResult.Command)?.command ?: return null
	return when (command) {
		is EditCommand.AddRegion -> EditCommand.SetCrop(command.rect)
		is EditCommand.UpdateRegion -> EditCommand.SetCrop(command.rect)
		else -> null
	}
}
