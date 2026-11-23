package io.github.michalkonwiak.snipmood.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import io.github.michalkonwiak.snipmood.core.FloatRect
import io.github.michalkonwiak.snipmood.core.Gesture
import io.github.michalkonwiak.snipmood.core.GestureResult
import io.github.michalkonwiak.snipmood.core.GestureRules
import io.github.michalkonwiak.snipmood.core.OpaqueColor
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.RegionId
import io.github.michalkonwiak.snipmood.core.ViewPoint
import io.github.michalkonwiak.snipmood.core.ViewTransform
import io.github.michalkonwiak.snipmood.core.ViewportSize
import io.github.michalkonwiak.snipmood.core.Handle
import io.github.michalkonwiak.snipmood.core.RedactionRegion
import io.github.michalkonwiak.snipmood.core.TrashZone
import io.github.michalkonwiak.snipmood.core.beginGesture
import io.github.michalkonwiak.snipmood.core.isOverTrash
import io.github.michalkonwiak.snipmood.core.isTap
import io.github.michalkonwiak.snipmood.core.pinchedBy
import io.github.michalkonwiak.snipmood.core.scrolledBy
import io.github.michalkonwiak.snipmood.core.target
import io.github.michalkonwiak.snipmood.core.handlePoint
import io.github.michalkonwiak.snipmood.core.currentRect
import io.github.michalkonwiak.snipmood.core.finish
import io.github.michalkonwiak.snipmood.core.movedTo
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap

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
	/** The covers drawn over the preview (ADR-0009). In crop mode [document] holds only the crop rect, so they differ. */
	covers: List<RedactionRegion> = if (dimOutsideSelection) emptyList() else document.redactions,
) {
	val frame = editorFrame(document, template)
	val content = frame.size
	val image = remember(rendered) { rendered.asImageBitmap() }
	val density = LocalDensity.current
	val rules = remember(density) { with(density) { GestureRules(handleRadius = 24.dp.toPx(), tapSlop = 8.dp.toPx(), minSize = 16.dp.toPx()) } }
	val haptics = LocalHapticFeedback.current
	var viewport by remember { mutableStateOf<ViewportSize?>(null) }
	// Touch handling starts once and lives on, so the view is one state object that never gets replaced. Keying it on the
	// size would leave touch handling with the old object: pinches would zoom a view nobody sees.
	var storedView by remember { mutableStateOf<ViewTransform?>(null) }
	val currentContent by rememberUpdatedState(content)
	fun view(): ViewTransform? = viewport?.let { v -> storedView?.adaptedTo(currentContent, v) ?: ViewTransform.fit(currentContent, v) }
	var gesture by remember { mutableStateOf<Gesture?>(null) }
	val scope = rememberCoroutineScope()
	var zoomAnimation by remember { mutableStateOf<Job?>(null) }
	// The trash sits at the bottom middle of the canvas and appears only while a cover is dragged.
	val trash = viewport?.takeIf { coverActions }?.let { v -> with(density) { TrashZone(ViewPoint(v.width / 2f, v.height - 64.dp.toPx()), 44.dp.toPx()) } }
	val currentTrash by rememberUpdatedState(trash)
	var overTrash by remember { mutableStateOf(false) }
	/** Zooms smoothly to [target], keeping [focus] still. A pinch cancels it. */
	fun animateZoom(target: Float, focus: ViewPoint) {
		val start = view() ?: return
		zoomAnimation?.cancel()
		zoomAnimation = scope.launch {
			animate(0f, 1f, animationSpec = tween(260)) { t, _ ->
				storedView = start.zoomedTo(start.zoom * (target / start.zoom).pow(t), focus)
			}
		}
	}
	val currentDocument by rememberUpdatedState(document)
	// Reviewing a suggestion brings it up close; leaving the review shows the whole image again.
	val focus = findings.firstOrNull { it.id == focusedFinding }
	var wasFocused by remember { mutableStateOf(false) }
	LaunchedEffect(focus?.id, viewport == null) {
		val start = view() ?: return@LaunchedEffect
		if (focus == null && !wasFocused) return@LaunchedEffect
		wasFocused = focus != null
		val end = if (focus == null) {
			ViewTransform.fit(start.content, start.viewport)
		} else {
			val projection = projectionOf(start, currentDocument, template)
			val a = start.toContent(projection.toViewport(ViewPoint(focus.rect.left.toFloat(), focus.rect.top.toFloat())))
			val b = start.toContent(projection.toViewport(ViewPoint(focus.rect.right.toFloat(), focus.rect.bottom.toFloat())))
			start.showing(FloatRect(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y)), maxZoom = 2.6f)
		}
		animate(0f, 1f, animationSpec = tween(320)) { t, _ -> storedView = start.toward(end, t) }
	}
	val currentSelected by rememberUpdatedState(selected)
	val currentFill by rememberUpdatedState(fill)
	val currentOnGesture by rememberUpdatedState(onGesture)
	val currentScaling by rememberUpdatedState(coverActions)
	// Zoomed in, a cover or handle held against an edge scrolls the view toward it. Frames run only while it scrolls.
	val edgeBand = with(density) { 40.dp.toPx() }
	val edgeSpeed = with(density) { 480.dp.toPx() }
	fun scrolled(g: Gesture, step: Float): ViewTransform? = view()?.let { v ->
		val held = (g is Gesture.Move || g is Gesture.Resize) && !g.isTap(rules) && !overTrash
		if (held) v.scrolledTowardEdge(g.currentView, edgeBand, step).takeIf { it != v } else null
	}
	val scrolling = gesture?.let { scrolled(it, edgeSpeed / 60f) } != null
	LaunchedEffect(scrolling) {
		if (!scrolling) return@LaunchedEffect
		var last = withFrameNanos { it }
		while (true) {
			val now = withFrameNanos { it }
			val g = gesture ?: break
			val before = view() ?: break
			val after = scrolled(g, edgeSpeed * (now - last) / 1e9f) ?: break
			last = now
			storedView = after
			gesture = g.scrolledBy(after.offsetX - before.offsetX, after.offsetY - before.offsetY)
		}
	}
	val handleZones: List<Rect> = view()?.let { t ->
		val region = document.redactions.firstOrNull { it.id == selected } ?: return@let emptyList()
		val projection = projectionOf(t, document, template)
		val r = region.rect
		listOf(r.left to r.top, r.right to r.top, r.left to r.bottom, r.right to r.bottom).map { (x, y) ->
			val corner = projection.toViewport(ViewPoint(x.toFloat(), y.toFloat()))
			Rect(Offset(corner.x, corner.y), rules.handleRadius)
		}
	}.orEmpty()
	val zoomLabel = stringResource(R.string.zoom_level, ((view()?.zoom ?: 1f) * 100).roundToInt())
	val coversLabel = pluralStringResource(R.plurals.cover_count, document.redactions.size, document.redactions.size)
	val addLabel = stringResource(R.string.action_add_cover)
	val nudgeLabels = Nudge.entries.associateWith { stringResource(it.label()) }
	val selectLabels = List(document.redactions.size) { stringResource(R.string.action_select_cover, it + 1, document.redactions.size) }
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
			document.redactions.forEachIndexed { index, region ->
				if (region.id != selected) {
					add(
						CustomAccessibilityAction(selectLabels[index]) {
							onGesture(GestureResult.Select(region.id))
							true
						},
					)
				}
			}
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
	Box(modifier) {
		Canvas(
			Modifier
				.matchParentSize()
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
							zoomAnimation?.cancel()
							storedView = view()?.zoomedBy(zoom, ViewPoint(centroid.x, centroid.y))?.pannedBy(pan.x, pan.y)
						},
						onDoubleTap = { at -> view()?.let { animateZoom(it.doubleTapZoom(), ViewPoint(at.x, at.y)) } },
						onEditStart = { at ->
							gesture = view()?.takeIf { editingEnabled }?.let { beginGesture(currentDocument, currentSelected, projectionOf(it, currentDocument, template), ViewPoint(at.x, at.y), rules) }
						},
						onEditDrag = {
							// A light tick when a cover or handle is picked up, so the finger knows it has hold of it.
							if (gesture is Gesture.Move || gesture is Gesture.Resize) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
						},
						onEditMove = { at ->
							val moved = gesture?.movedTo(ViewPoint(at.x, at.y))
							gesture = moved
							val over = moved?.isOverTrash(currentTrash, rules) == true
							// A tick when the cover reaches the trash, so letting go is a clear decision.
							if (over && !overTrash) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
							overTrash = over
						},
						onPinchStart = { first, second ->
							val scale = view()?.takeIf { currentScaling }?.let { gesture?.pinchedBy(ViewPoint(first.x, first.y), ViewPoint(second.x, second.y), projectionOf(it, currentDocument, template), rules) }
							if (scale != null) {
								gesture = scale
								overTrash = false
								haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
							}
							scale != null
						},
						onPinchMove = { first, second ->
							gesture = (gesture as? Gesture.Scale)?.copy(currentA = ViewPoint(first.x, first.y), currentB = ViewPoint(second.x, second.y))
						},
						onEditEnd = {
							val g = gesture
							val t = view()
							gesture = null
							overTrash = false
							if (g != null && t != null) {
								currentOnGesture(g.finish(currentDocument, projectionOf(t, currentDocument, template), rules, currentFill, currentTrash) { RegionId.random() })
							}
						},
						onEditCancel = {
							gesture = null
							overTrash = false
						},
					)
				}
				.semantics {
					contentDescription = description
					stateDescription = "$zoomLabel. $coversLabel"
					customActions = actions
				},
		) {
			val t = view() ?: return@Canvas
			val projection = projectionOf(t, document, template)
			val g = gesture
			val moving = g?.target?.id
			val live = g?.currentRect(projection, rules)
			val visible = projection.mapping.crop
			val dropping = g?.isOverTrash(trash, rules) == true
			fun DrawScope.scene() {
				withTransform({
					translate(t.offsetX, t.offsetY)
					scale(t.scale * content.width / rendered.width, t.scale * content.height / rendered.height, pivot = Offset.Zero)
				}) {
					drawImage(image, filterQuality = if (t.zoom > 2f) FilterQuality.None else FilterQuality.Low)
				}
				// Covers are solid on screen as in the export. The one under the finger is drawn at its live place, and is
				// hidden while it is over the trash, which lights up instead.
				for (cover in covers) {
					if (cover.id == moving && dropping) continue
					val rect = if (cover.id == moving && live != null) live else cover.rect
					rect.intersect(visible)?.let { drawCover(projection, it, Color(cover.fill().argb)) }
				}
				if (g is Gesture.Draw && live != null) live.intersect(visible)?.let { drawCover(projection, it, Color(currentFill.argb)) }
			}
			scene()
			if (dimOutsideSelection) document.redactions.firstOrNull { it.id == selected }?.let { dimOutside(projection, live ?: it.rect, t) }
			// A spotlight on the suggestion under review: the rest of the image steps back.
			focus?.rect?.intersect(visible)?.let { dimOutside(projection, it, t) }
			for (finding in findings) finding.rect.intersect(visible)?.let { drawFinding(projection, it, finding.id == focusedFinding) }
			val outlined = if (moving != null && live != null) live else document.redactions.firstOrNull { it.id == selected }?.rect
			if (outlined != null && !dropping) drawSelection(projection, outlined)
			// The finger hides the edge it is placing, so a magnifier shows it above the finger.
			if ((g is Gesture.Draw || g is Gesture.Resize) && !g.isTap(rules)) drawMagnifier(Offset(g.currentView.x, g.currentView.y)) { scene() }
			if (g is Gesture.Move && trash != null && !g.isTap(rules)) drawTrash(trash, dropping)
		}
		val zoomed = (view()?.zoom ?: 1f) > 1.05f
		if (zoomed) {
			// Back to the whole image in one tap; a double tap on the image does the same.
			Surface(
				onClick = { animateZoom(1f, ViewPoint((viewport?.width ?: 0f) / 2f, (viewport?.height ?: 0f) / 2f)) },
				modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
				shape = MaterialTheme.shapes.small,
				color = Color(0xE6151515),
				contentColor = Color.White,
			) {
				Text(stringResource(R.string.zoom_fit), Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
			}
		}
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

/** Darkens the image around [rect], and only the image: the space beside it keeps the screen's own color. */
private fun DrawScope.dimOutside(projection: EditorProjection, rect: PixelRect, view: ViewTransform) {
	val (offset, size) = viewportRect(projection, rect)
	val shade = Path().apply {
		fillType = PathFillType.EvenOdd
		addRect(Rect(Offset(view.offsetX, view.offsetY), Size(view.content.width * view.scale, view.content.height * view.scale)))
		addRect(Rect(offset, size))
	}
	drawPath(shade, Color.Black.copy(alpha = 0.6f))
}

private fun DrawScope.drawFinding(projection: EditorProjection, rect: PixelRect, focused: Boolean) {
	val (offset, size) = viewportRect(projection, rect)
	val grow = if (focused) 5.dp.toPx() else 2.dp.toPx()
	val width = if (focused) 3.dp.toPx() else 1.5.dp.toPx()
	val at = Offset(offset.x - grow, offset.y - grow)
	val frame = Size(size.width + 2 * grow, size.height + 2 * grow)
	val corner = CornerRadius(6.dp.toPx())
	drawRoundRect(Color.Black, at, frame, corner, style = Stroke(width * 2))
	drawRoundRect(Color.White, at, frame, corner, style = Stroke(width))
}

/** A round lens that shows [scene] at twice its size around [finger], above the finger or beside it near the top. */
private fun DrawScope.drawMagnifier(finger: Offset, scene: DrawScope.() -> Unit) {
	val radius = 56.dp.toPx()
	val gap = 104.dp.toPx()
	val above = finger.y - gap - radius >= 0f
	val x = when {
		above -> finger.x
		finger.x > size.width / 2 -> finger.x - gap
		else -> finger.x + gap
	}
	val center = Offset(x.coerceIn(radius, (size.width - radius).coerceAtLeast(radius)), (if (above) finger.y - gap else finger.y).coerceAtLeast(radius))
	val lens = Path().apply { addOval(Rect(center, radius)) }
	drawCircle(Color.Black.copy(alpha = 0.3f), radius + 4.dp.toPx(), center)
	clipPath(lens) {
		drawCircle(Color(0xFF808080), radius, center)
		withTransform({
			translate(center.x - finger.x, center.y - finger.y)
			scale(2f, 2f, pivot = finger)
		}) { scene() }
		val arm = 7.dp.toPx()
		for ((color, width) in listOf(Color.White to 3.dp.toPx(), Color.Black to 1.dp.toPx())) {
			drawLine(color, center - Offset(arm, 0f), center + Offset(arm, 0f), width)
			drawLine(color, center - Offset(0f, arm), center + Offset(0f, arm), width)
		}
	}
	drawCircle(Color.White, radius, center, style = Stroke(2.5.dp.toPx()))
}

/** A round trash target with a drawn bin. It grows and turns light when a cover is over it. */
private fun DrawScope.drawTrash(trash: TrashZone, active: Boolean) {
	val center = Offset(trash.center.x, trash.center.y)
	val radius = if (active) 34.dp.toPx() else 28.dp.toPx()
	val background = if (active) Color.White else Color(0xE6151515)
	val ink = if (active) Color(0xFF151515) else Color.White
	drawCircle(Color.Black.copy(alpha = 0.25f), radius + 2.dp.toPx(), center)
	drawCircle(background, radius, center)
	val unit = radius / 28.dp.toPx() * 1.dp.toPx()
	val stroke = Stroke(2f * unit, cap = StrokeCap.Round)
	// Lid with a handle, then the can with three ribs.
	drawLine(ink, Offset(center.x - 9 * unit, center.y - 8 * unit), Offset(center.x + 9 * unit, center.y - 8 * unit), stroke.width, StrokeCap.Round)
	drawLine(ink, Offset(center.x - 3 * unit, center.y - 11 * unit), Offset(center.x + 3 * unit, center.y - 11 * unit), stroke.width, StrokeCap.Round)
	val can = Path().apply {
		moveTo(center.x - 7 * unit, center.y - 5 * unit)
		lineTo(center.x - 6 * unit, center.y + 10 * unit)
		lineTo(center.x + 6 * unit, center.y + 10 * unit)
		lineTo(center.x + 7 * unit, center.y - 5 * unit)
	}
	drawPath(can, ink, style = stroke)
	for (x in listOf(-3f, 0f, 3f)) drawLine(ink, Offset(center.x + x * unit, center.y - 2 * unit), Offset(center.x + x * unit, center.y + 7 * unit), 1.5f * unit, StrokeCap.Round)
}

private fun RedactionRegion.fill(): OpaqueColor = when (val m = method) {
	is RedactionMethod.SolidFill -> m.color
}

private fun DrawScope.drawCover(projection: EditorProjection, rect: PixelRect, fill: Color) {
	val (offset, size) = viewportRect(projection, rect)
	drawRect(fill, offset, size)
}

/**
 * A two-tone outline that shows on any image, with a round handle at each corner. The handles on the edges appear once
 * there is room for them, so they never hide a small cover. All of them can be grabbed either way.
 */
private fun DrawScope.drawSelection(projection: EditorProjection, rect: PixelRect) {
	val (offset, size) = viewportRect(projection, rect)
	drawRect(Color.Black, offset, size, style = Stroke(3.dp.toPx()))
	drawRect(Color.White, offset, size, style = Stroke(1.5.dp.toPx()))
	val room = 64.dp.toPx()
	for (handle in Handle.entries) {
		val p = projection.toViewport(handlePoint(rect, handle))
		val corner = handle.x != 0 && handle.y != 0
		// A quarter turn swaps which side an edge handle sits on, so compare with the edge's own length on screen.
		val along = if ((handle.y != 0) == (projection.mapping.rotation.degrees % 180 == 0)) size.width else size.height
		if (!corner && along < room) continue
		val radius = if (corner) 6.5.dp.toPx() else 4.5.dp.toPx()
		drawCircle(Color.Black.copy(alpha = 0.55f), radius + 1.5.dp.toPx(), Offset(p.x, p.y))
		drawCircle(Color.White, radius, Offset(p.x, p.y))
	}
}

internal suspend fun PointerInputScope.detectEditorGestures(
	onTransform: (centroid: Offset, pan: Offset, zoom: Float) -> Unit,
	onEditStart: (Offset) -> Unit,
	onDoubleTap: (Offset) -> Unit = {},
	onEditDrag: () -> Unit = {},
	onEditMove: (Offset) -> Unit,
	onPinchStart: (Offset, Offset) -> Boolean = { _, _ -> false },
	onPinchMove: (Offset, Offset) -> Unit = { _, _ -> },
	onEditEnd: () -> Unit,
	onEditCancel: () -> Unit,
) {
	// Time and place of the last plain tap, to recognize a double tap.
	var lastTap: Pair<Long, Offset>? = null
	awaitEachGesture {
		val down = awaitFirstDown(requireUnconsumed = false)
		var editing = true
		var dragging = false
		// The second finger of a pinch that scales a cover. Two fingers anywhere else zoom the image.
		var partner: PointerId? = null
		onEditStart(down.position)
		do {
			val event = awaitPointerEvent()
			val pressed = event.changes.filter { it.pressed }
			if (editing && partner == null && pressed.size >= 2) {
				val first = pressed.firstOrNull { it.id == down.id }
				val second = pressed.firstOrNull { it.id != down.id }
				if (first != null && second != null && onPinchStart(first.position, second.position)) partner = second.id
			}
			val with = partner
			if (with != null) {
				val first = pressed.firstOrNull { it.id == down.id }
				val second = pressed.firstOrNull { it.id == with }
				if (editing && first != null && second != null) {
					onPinchMove(first.position, second.position)
				} else if (editing) {
					// Either finger lifting ends the pinch, so the one left on the screen moves nothing.
					editing = false
					onEditEnd()
				}
				event.changes.forEach { if (it.positionChanged()) it.consume() }
			} else if (pressed.size >= 2) {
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
					if (!dragging && (it.position - down.position).getDistance() > viewConfiguration.touchSlop) {
						dragging = true
						onEditDrag()
					}
					onEditMove(it.position)
					it.consume()
				}
			}
		} while (event.changes.any { it.pressed })
		if (editing) onEditEnd()
		// Two quick taps close together zoom. Each tap still selects as usual, so a double tap never edits.
		val previous = lastTap
		val quick = previous != null && down.uptimeMillis - previous.first <= viewConfiguration.doubleTapTimeoutMillis &&
			(down.position - previous.second).getDistance() <= viewConfiguration.touchSlop * 4
		lastTap = if (editing && partner == null && !dragging && !quick) down.uptimeMillis to down.position else null
		if (editing && !dragging && quick) onDoubleTap(down.position)
	}
}
