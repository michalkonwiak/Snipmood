package io.github.michalkonwiak.snipmood.core

import kotlin.math.abs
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
}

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
data class GestureRules(val handleRadius: Float, val tapSlop: Float, val minSize: Float = 0f)

/** The trash shown while a cover is dragged: dropping the cover with the finger inside it deletes the cover. */
data class TrashZone(val center: ViewPoint, val radius: Float) {
	fun contains(point: ViewPoint): Boolean {
		val dx = point.x - center.x
		val dy = point.y - center.y
		return dx * dx + dy * dy <= radius * radius
	}
}

/** True while a cover is dragged with the finger over the trash, so letting go would delete it. */
fun Gesture.isOverTrash(trash: TrashZone?, rules: GestureRules): Boolean =
	this is Gesture.Move && trash != null && !isTap(rules) && trash.contains(currentView)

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
 * The handle under [at], if any. Outside the cover a handle reaches [GestureRules.handleRadius]. Inside, it reaches
 * only a quarter of the cover's shorter side on screen, so the middle of a small cover always moves it.
 */
fun handleAt(rect: PixelRect, projection: EditorProjection, at: ViewPoint, rules: GestureRules): Handle? {
	val a = projection.toViewport(ViewPoint(rect.left.toFloat(), rect.top.toFloat()))
	val b = projection.toViewport(ViewPoint(rect.right.toFloat(), rect.bottom.toFloat()))
	val inside = at.x in minOf(a.x, b.x)..maxOf(a.x, b.x) && at.y in minOf(a.y, b.y)..maxOf(a.y, b.y)
	val reach = if (inside) minOf(rules.handleRadius, minOf(abs(b.x - a.x), abs(b.y - a.y)) / 4f) else rules.handleRadius
	return Handle.entries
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
}

fun Gesture.isTap(rules: GestureRules): Boolean =
	abs(currentView.x - startView.x) < rules.tapSlop && abs(currentView.y - startView.y) < rules.tapSlop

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
 * [min] long and inside [0, limit]. The edge stops at the minimum instead of flipping past the other edge.
 */
private fun resizedSpan(start: Int, end: Int, side: Int, delta: Float, min: Float, limit: Int): Pair<Int, Int> {
	val least = min.roundToInt().coerceIn(1, limit)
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
