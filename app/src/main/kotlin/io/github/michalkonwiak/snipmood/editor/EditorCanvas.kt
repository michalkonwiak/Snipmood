package io.github.michalkonwiak.snipmood.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.core.Gesture
import io.github.michalkonwiak.snipmood.core.GestureResult
import io.github.michalkonwiak.snipmood.core.GestureRules
import io.github.michalkonwiak.snipmood.core.OpaqueColor
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.RegionId
import io.github.michalkonwiak.snipmood.core.ViewPoint
import io.github.michalkonwiak.snipmood.core.ViewTransform
import io.github.michalkonwiak.snipmood.core.ViewportSize
import io.github.michalkonwiak.snipmood.core.beginGesture
import io.github.michalkonwiak.snipmood.core.currentRect
import io.github.michalkonwiak.snipmood.core.finish
import io.github.michalkonwiak.snipmood.core.movedTo
import kotlin.math.roundToInt

@Composable
fun EditorCanvas(
	rendered: Bitmap,
	document: EditDocument,
	selected: RegionId?,
	fill: OpaqueColor,
	description: String,
	onGesture: (GestureResult) -> Unit,
	modifier: Modifier = Modifier,
) {
	val sourceSize = document.sourceSize
	val image = remember(rendered) { rendered.asImageBitmap() }
	val density = LocalDensity.current
	val rules = remember(density) { with(density) { GestureRules(handleRadius = 24.dp.toPx(), tapSlop = 8.dp.toPx()) } }
	var transform by remember(sourceSize) { mutableStateOf<ViewTransform?>(null) }
	var gesture by remember { mutableStateOf<Gesture?>(null) }
	val currentDocument by rememberUpdatedState(document)
	val currentSelected by rememberUpdatedState(selected)
	val currentFill by rememberUpdatedState(fill)
	val currentOnGesture by rememberUpdatedState(onGesture)
	val zoomLabel = stringResource(R.string.zoom_level, ((transform?.zoom ?: 1f) * 100).roundToInt())
	Canvas(
		modifier
			.clipToBounds()
			.onSizeChanged { size ->
				if (size.width > 0 && size.height > 0) {
					transform = ViewTransform.fit(sourceSize, ViewportSize(size.width.toFloat(), size.height.toFloat()))
				}
			}
			.pointerInput(sourceSize, rules) {
				detectEditorGestures(
					onTransform = { centroid, pan, zoom ->
						transform = transform?.zoomedBy(zoom, ViewPoint(centroid.x, centroid.y))?.pannedBy(pan.x, pan.y)
					},
					onEditStart = { at ->
						val t = transform
						gesture = t?.let { beginGesture(currentDocument, currentSelected, it, ViewPoint(at.x, at.y), rules) }
					},
					onEditMove = { at -> gesture = gesture?.movedTo(ViewPoint(at.x, at.y)) },
					onEditEnd = {
						val g = gesture
						val t = transform
						gesture = null
						if (g != null && t != null) {
							currentOnGesture(g.finish(currentDocument, t, rules, currentFill) { RegionId.random() })
						}
					},
					onEditCancel = { gesture = null },
				)
			}
			.semantics {
				contentDescription = description
				stateDescription = zoomLabel
			},
	) {
		val t = transform ?: return@Canvas
		withTransform({
			translate(t.offsetX, t.offsetY)
			scale(t.scale * sourceSize.width / rendered.width, t.scale * sourceSize.height / rendered.height, pivot = Offset.Zero)
		}) {
			drawImage(image, filterQuality = if (t.zoom > 2f) FilterQuality.None else FilterQuality.Low)
		}
		val g = gesture
		val moving = (g as? Gesture.Move)?.region?.id ?: (g as? Gesture.Resize)?.region?.id
		val live = g?.currentRect(t)
		if (g is Gesture.Draw && live != null) drawRegion(t, live, Color(currentFill.argb), selected = false)
		document.redactions.firstOrNull { it.id == selected && it.id != moving }?.let { drawRegion(t, it.rect, null, selected = true) }
		if (moving != null && live != null) drawRegion(t, live, null, selected = true)
	}
}

private fun DrawScope.drawRegion(transform: ViewTransform, rect: PixelRect, fill: Color?, selected: Boolean) {
	val topLeft = transform.toViewport(ViewPoint(rect.left.toFloat(), rect.top.toFloat()))
	val bottomRight = transform.toViewport(ViewPoint(rect.right.toFloat(), rect.bottom.toFloat()))
	val offset = Offset(topLeft.x, topLeft.y)
	val size = Size(bottomRight.x - topLeft.x, bottomRight.y - topLeft.y)
	if (fill != null) drawRect(fill, offset, size)
	val outer = 3.dp.toPx()
	drawRect(Color.White, offset, size, style = Stroke(outer))
	drawRect(Color.Black, offset, size, style = Stroke(outer / 2))
	if (!selected) return
	val handle = 10.dp.toPx()
	for (corner in listOf(offset, Offset(bottomRight.x, topLeft.y), Offset(topLeft.x, bottomRight.y), Offset(bottomRight.x, bottomRight.y))) {
		val handleOffset = Offset(corner.x - handle / 2, corner.y - handle / 2)
		drawRect(Color.White, handleOffset, Size(handle, handle))
		drawRect(Color.Black, handleOffset, Size(handle, handle), style = Stroke(outer / 2))
	}
}

internal suspend fun PointerInputScope.detectEditorGestures(
	onTransform: (centroid: Offset, pan: Offset, zoom: Float) -> Unit,
	onEditStart: (Offset) -> Unit,
	onEditMove: (Offset) -> Unit,
	onEditEnd: () -> Unit,
	onEditCancel: () -> Unit,
) {
	awaitEachGesture {
		val down = awaitFirstDown(requireUnconsumed = false)
		var editing = true
		onEditStart(down.position)
		do {
			val event = awaitPointerEvent()
			if (event.changes.count { it.pressed } >= 2) {
				if (editing) {
					editing = false
					onEditCancel()
				}
				val zoom = event.calculateZoom()
				val pan = event.calculatePan()
				if (zoom != 1f || pan != Offset.Zero) {
					onTransform(event.calculateCentroid(useCurrent = true), pan, zoom)
					event.changes.forEach { if (it.positionChanged()) it.consume() }
				}
			} else if (editing) {
				event.changes.firstOrNull { it.id == down.id && it.positionChanged() }?.let {
					onEditMove(it.position)
					it.consume()
				}
			}
		} while (event.changes.any { it.pressed })
		if (editing) onEditEnd()
	}
}
