package io.github.michalkonwiak.snipmood.core

import kotlin.math.abs
import kotlin.math.roundToInt

enum class Handle { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

sealed interface Gesture {
	val startView: ViewPoint
	val currentView: ViewPoint

	data class Draw(override val startView: ViewPoint, override val currentView: ViewPoint) : Gesture

	data class Move(val region: RedactionRegion, override val startView: ViewPoint, override val currentView: ViewPoint) : Gesture

	data class Resize(val region: RedactionRegion, val handle: Handle, override val startView: ViewPoint, override val currentView: ViewPoint) : Gesture
}

sealed interface GestureResult {
	data class Command(val command: EditCommand) : GestureResult

	data class Select(val regionId: RegionId?) : GestureResult

	data object Nothing : GestureResult
}

data class GestureRules(val handleRadius: Float, val tapSlop: Float)

fun beginGesture(document: EditDocument, selected: RegionId?, transform: ViewTransform, at: ViewPoint, rules: GestureRules): Gesture {
	val region = document.redactions.firstOrNull { it.id == selected } ?: return Gesture.Draw(at, at)
	val source = transform.toSource(at)
	if (region.rect.innerHalf().contains(source)) return Gesture.Move(region, at, at)
	val corners = corners(region.rect).mapValues { (_, point) -> transform.toViewport(point) }
	val handle = corners.entries
		.filter { (_, point) -> abs(point.x - at.x) <= rules.handleRadius && abs(point.y - at.y) <= rules.handleRadius }
		.minByOrNull { (_, point) -> abs(point.x - at.x) + abs(point.y - at.y) }
		?.key
	if (handle != null) return Gesture.Resize(region, handle, at, at)
	return if (region.rect.contains(source)) Gesture.Move(region, at, at) else Gesture.Draw(at, at)
}

fun Gesture.movedTo(at: ViewPoint): Gesture = when (this) {
	is Gesture.Draw -> copy(currentView = at)
	is Gesture.Move -> copy(currentView = at)
	is Gesture.Resize -> copy(currentView = at)
}

fun Gesture.isTap(rules: GestureRules): Boolean =
	abs(currentView.x - startView.x) < rules.tapSlop && abs(currentView.y - startView.y) < rules.tapSlop

fun Gesture.currentRect(transform: ViewTransform): PixelRect? {
	val size = transform.source
	return when (this) {
		is Gesture.Draw -> transform.toSourceRect(startView, currentView)
		is Gesture.Move -> {
			val dx = ((currentView.x - startView.x) / transform.scale).roundToInt()
			val dy = ((currentView.y - startView.y) / transform.scale).roundToInt()
			val r = region.rect
			val left = (r.left + dx).coerceIn(0, size.width - r.width)
			val top = (r.top + dy).coerceIn(0, size.height - r.height)
			PixelRect.within(size, left, top, left + r.width, top + r.height)
		}
		is Gesture.Resize -> {
			val point = transform.toSource(currentView)
			val x = point.x.roundToInt()
			val y = point.y.roundToInt()
			val r = region.rect
			when (handle) {
				Handle.TOP_LEFT -> PixelRect.within(size, x, y, r.right, r.bottom)
				Handle.TOP_RIGHT -> PixelRect.within(size, r.left, y, x, r.bottom)
				Handle.BOTTOM_LEFT -> PixelRect.within(size, x, r.top, r.right, y)
				Handle.BOTTOM_RIGHT -> PixelRect.within(size, r.left, r.top, x, y)
			}
		}
	}
}

fun Gesture.finish(
	document: EditDocument,
	transform: ViewTransform,
	rules: GestureRules,
	fill: OpaqueColor,
	newId: () -> RegionId,
): GestureResult {
	if (isTap(rules)) {
		val point = transform.toSource(startView)
		return GestureResult.Select(document.redactions.lastOrNull { it.rect.contains(point) }?.id)
	}
	val rect = currentRect(transform) ?: return GestureResult.Nothing
	return when (this) {
		is Gesture.Draw -> GestureResult.Command(EditCommand.AddRegion(newId(), rect, RedactionMethod.SolidFill(fill)))
		is Gesture.Move -> updated(region, rect)
		is Gesture.Resize -> updated(region, rect)
	}
}

private fun updated(region: RedactionRegion, rect: PixelRect): GestureResult =
	if (rect == region.rect) GestureResult.Nothing else GestureResult.Command(EditCommand.UpdateRegion(region.id, rect))

private fun PixelRect.innerHalf(): FloatRect =
	FloatRect(left + width / 4f, top + height / 4f, right - width / 4f, bottom - height / 4f)

private fun FloatRect.contains(point: ViewPoint): Boolean = point.x >= left && point.x < right && point.y >= top && point.y < bottom

fun PixelRect.contains(point: ViewPoint): Boolean = point.x >= left && point.x < right && point.y >= top && point.y < bottom

private fun corners(rect: PixelRect): Map<Handle, ViewPoint> = mapOf(
	Handle.TOP_LEFT to ViewPoint(rect.left.toFloat(), rect.top.toFloat()),
	Handle.TOP_RIGHT to ViewPoint(rect.right.toFloat(), rect.top.toFloat()),
	Handle.BOTTOM_LEFT to ViewPoint(rect.left.toFloat(), rect.bottom.toFloat()),
	Handle.BOTTOM_RIGHT to ViewPoint(rect.right.toFloat(), rect.bottom.toFloat()),
)
