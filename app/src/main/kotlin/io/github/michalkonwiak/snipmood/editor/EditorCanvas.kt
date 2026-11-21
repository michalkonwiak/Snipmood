package io.github.michalkonwiak.snipmood.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.DetectionFinding
import io.github.michalkonwiak.snipmood.core.FindingId
import io.github.michalkonwiak.snipmood.core.EditCommand
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.core.Nudge
import io.github.michalkonwiak.snipmood.core.RedactionMethod
import io.github.michalkonwiak.snipmood.core.centeredCoverRect
import io.github.michalkonwiak.snipmood.core.nudged
import io.github.michalkonwiak.snipmood.core.EditorProjection
import io.github.michalkonwiak.snipmood.core.editorFrame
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
	dimOutsideSelection: Boolean = false,
	coverActions: Boolean = !dimOutsideSelection,
	template: Boolean = false,
	editingEnabled: Boolean = true,
	findings: List<DetectionFinding> = emptyList(),
	focusedFinding: FindingId? = null,
) {
	val frame = editorFrame(document, template)
	val content = frame.size
	val image = remember(rendered) { rendered.asImageBitmap() }
	val density = LocalDensity.current
	val rules = remember(density) { with(density) { GestureRules(handleRadius = 24.dp.toPx(), tapSlop = 8.dp.toPx()) } }
	var viewport by remember { mutableStateOf<ViewportSize?>(null) }
	var transform by remember(content, viewport) { mutableStateOf(viewport?.let { ViewTransform.fit(content, it) }) }
	var gesture by remember { mutableStateOf<Gesture?>(null) }
	val currentDocument by rememberUpdatedState(document)
	val currentSelected by rememberUpdatedState(selected)
	val currentFill by rememberUpdatedState(fill)
	val currentOnGesture by rememberUpdatedState(onGesture)
	val handleZones: List<Rect> = transform?.let { t ->
		val region = document.redactions.firstOrNull { it.id == selected } ?: return@let emptyList()
		val projection = projectionOf(t, document, template)
		val r = region.rect
		listOf(r.left to r.top, r.right to r.top, r.left to r.bottom, r.right to r.bottom).map { (x, y) ->
			val corner = projection.toViewport(ViewPoint(x.toFloat(), y.toFloat()))
			Rect(Offset(corner.x, corner.y), rules.handleRadius)
		}
	}.orEmpty()
	val zoomLabel = stringResource(R.string.zoom_level, ((transform?.zoom ?: 1f) * 100).roundToInt())
	val coversLabel = pluralStringResource(R.plurals.cover_count, document.redactions.size, document.redactions.size)
	val addLabel = stringResource(R.string.action_add_cover)
	val nudgeLabels = Nudge.entries.associateWith { stringResource(it.label()) }
	val selectedRegion = document.redactions.firstOrNull { it.id == selected }
	val actions = buildList {
		if (coverActions) {
			add(
				CustomAccessibilityAction(addLabel) {
					val id = RegionId.random()
					onGesture(GestureResult.Command(EditCommand.AddRegion(id, document.centeredCoverRect(), RedactionMethod.SolidFill(fill))))
					onGesture(GestureResult.Select(id))
					true
				},
			)
			if (selectedRegion != null) {
				for ((nudge, label) in nudgeLabels) {
					add(
						CustomAccessibilityAction(label) {
							document.nudged(selectedRegion.rect, nudge)?.let {
								onGesture(GestureResult.Command(EditCommand.UpdateRegion(selectedRegion.id, it)))
							}
							true
						},
					)
				}
			}
		}
	}
	Canvas(
		modifier
			.handleGestureExclusion(0) { handleZones }
			.handleGestureExclusion(1) { handleZones }
			.handleGestureExclusion(2) { handleZones }
			.handleGestureExclusion(3) { handleZones }
			.clipToBounds()
			.onSizeChanged { size ->
				if (size.width > 0 && size.height > 0) viewport = ViewportSize(size.width.toFloat(), size.height.toFloat())
			}
			.pointerInput(rules, template, editingEnabled) {
				detectEditorGestures(
					onTransform = { centroid, pan, zoom ->
						transform = transform?.zoomedBy(zoom, ViewPoint(centroid.x, centroid.y))?.pannedBy(pan.x, pan.y)
					},
					onEditStart = { at ->
						gesture = transform?.takeIf { editingEnabled }?.let { beginGesture(currentDocument, currentSelected, projectionOf(it, currentDocument, template), ViewPoint(at.x, at.y), rules) }
					},
					onEditMove = { at -> gesture = gesture?.movedTo(ViewPoint(at.x, at.y)) },
					onEditEnd = {
						val g = gesture
						val t = transform
						gesture = null
						if (g != null && t != null) {
							currentOnGesture(g.finish(currentDocument, projectionOf(t, currentDocument, template), rules, currentFill) { RegionId.random() })
						}
					},
					onEditCancel = { gesture = null },
				)
			}
			.semantics {
				contentDescription = description
				stateDescription = "$zoomLabel. $coversLabel"
				customActions = actions
			},
	) {
		val t = transform ?: return@Canvas
		val projection = projectionOf(t, document, template)
		withTransform({
			translate(t.offsetX, t.offsetY)
			scale(t.scale * content.width / rendered.width, t.scale * content.height / rendered.height, pivot = Offset.Zero)
		}) {
			drawImage(image, filterQuality = if (t.zoom > 2f) FilterQuality.None else FilterQuality.Low)
		}
		if (dimOutsideSelection) document.redactions.firstOrNull { it.id == selected }?.let { dimOutside(projection, it.rect) }
		for (finding in findings) {
			val visible = finding.rect.intersect(projection.mapping.crop) ?: continue
			val (offset, size) = viewportRect(projection, visible)
			val width = if (finding.id == focusedFinding) 4.dp.toPx() else 2.dp.toPx()
			drawRect(Color.Black, offset, size, style = Stroke(width))
			drawRect(Color.White, offset, size, style = Stroke(width / 2))
		}
		val g = gesture
		val moving = (g as? Gesture.Move)?.region?.id ?: (g as? Gesture.Resize)?.region?.id
		val live = g?.currentRect(projection)
		if (g is Gesture.Draw && live != null) drawRegion(projection, live, Color(currentFill.argb), selected = false)
		document.redactions.firstOrNull { it.id == selected && it.id != moving }?.let { drawRegion(projection, it.rect, null, selected = true) }
		if (moving != null && live != null) drawRegion(projection, live, null, selected = true)
	}
}

private fun Nudge.label(): Int = when (this) {
	Nudge.UP -> R.string.action_move_up
	Nudge.DOWN -> R.string.action_move_down
	Nudge.LEFT -> R.string.action_move_left
	Nudge.RIGHT -> R.string.action_move_right
	Nudge.GROW -> R.string.action_grow
	Nudge.SHRINK -> R.string.action_shrink
}

private fun Modifier.handleGestureExclusion(index: Int, zones: () -> List<Rect>): Modifier =
	systemGestureExclusion { zones().getOrElse(index) { Rect.Zero } }

private fun projectionOf(transform: ViewTransform, document: EditDocument, template: Boolean): EditorProjection =
	EditorProjection.of(transform, document, editorFrame(document, template))

private fun DrawScope.viewportRect(projection: EditorProjection, rect: PixelRect): Pair<Offset, Size> {
	val a = projection.toViewport(ViewPoint(rect.left.toFloat(), rect.top.toFloat()))
	val b = projection.toViewport(ViewPoint(rect.right.toFloat(), rect.bottom.toFloat()))
	return Offset(minOf(a.x, b.x), minOf(a.y, b.y)) to Size(kotlin.math.abs(b.x - a.x), kotlin.math.abs(b.y - a.y))
}

private fun DrawScope.dimOutside(projection: EditorProjection, rect: PixelRect) {
	val (offset, size) = viewportRect(projection, rect)
	val shade = Color.Black.copy(alpha = 0.55f)
	drawRect(shade, Offset.Zero, Size(this.size.width, offset.y))
	drawRect(shade, Offset(0f, offset.y + size.height), Size(this.size.width, this.size.height - offset.y - size.height))
	drawRect(shade, Offset(0f, offset.y), Size(offset.x, size.height))
	drawRect(shade, Offset(offset.x + size.width, offset.y), Size(this.size.width - offset.x - size.width, size.height))
}

private fun DrawScope.drawRegion(projection: EditorProjection, rect: PixelRect, fill: Color?, selected: Boolean) {
	val (offset, size) = viewportRect(projection, rect)
	val bottomRight = Offset(offset.x + size.width, offset.y + size.height)
	if (fill != null) drawRect(fill, offset, size)
	val outer = 3.dp.toPx()
	drawRect(Color.White, offset, size, style = Stroke(outer))
	drawRect(Color.Black, offset, size, style = Stroke(outer / 2))
	if (!selected) return
	val handle = 10.dp.toPx()
	for (corner in listOf(offset, Offset(bottomRight.x, offset.y), Offset(offset.x, bottomRight.y), bottomRight)) {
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
