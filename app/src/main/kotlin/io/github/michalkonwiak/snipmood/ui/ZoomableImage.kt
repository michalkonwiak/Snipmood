package io.github.michalkonwiak.snipmood.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.ViewPoint
import io.github.michalkonwiak.snipmood.core.ViewTransform
import io.github.michalkonwiak.snipmood.core.ViewportSize
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.michalkonwiak.snipmood.core.PixelRect
import kotlin.math.ceil
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Zoom without a gesture. */
@Composable
internal fun ZoomControls(zoom: Float, onZoom: (Float) -> Unit, modifier: Modifier = Modifier) {
	Row(
		modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
		verticalAlignment = Alignment.CenterVertically,
	) {
		CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
			IconAction(Icons.Minus, stringResource(R.string.zoom_out), { onZoom(zoom / ZOOM_STEP) }, enabled = zoom > 1.01f)
			IconAction(Icons.Fit, stringResource(R.string.zoom_fit), { onZoom(1f) }, enabled = zoom > 1.01f)
			IconAction(Icons.Plus, stringResource(R.string.zoom_in), { onZoom(zoom * ZOOM_STEP) }, enabled = zoom < ViewTransform.MAX_ZOOM - 0.01f)
		}
	}
}

/** Moving around a zoomed image without a gesture. */
@Composable
internal fun PanControls(modifier: Modifier = Modifier, onPan: (Int, Int) -> Unit) {
	Row(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)) {
		CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
			IconAction(Icons.Previous, stringResource(R.string.pan_left), { onPan(-1, 0) })
			IconAction(Icons.Up, stringResource(R.string.pan_up), { onPan(0, -1) })
			IconAction(Icons.Down, stringResource(R.string.pan_down), { onPan(0, 1) })
			IconAction(Icons.Next, stringResource(R.string.pan_right), { onPan(1, 0) })
		}
	}
}

private const val ZOOM_STEP = 1.6f

/**
 * An image to look at closely: pinch, drag, double tap, or the buttons, up to 8 times. [image] may be smaller than the
 * file, so [detail] loads the visible part at the file's own resolution, [full], once the view comes to rest.
 */
@Composable
internal fun ZoomableImage(
	image: ImageBitmap,
	description: String,
	modifier: Modifier = Modifier,
	full: ImageSize = ImageSize(image.width, image.height),
	detail: suspend (PixelRect) -> Bitmap? = { null },
) {
	var viewport by remember { mutableStateOf<ViewportSize?>(null) }
	var stored by remember(image) { mutableStateOf<ViewTransform?>(null) }
	var close by remember(image) { mutableStateOf<Pair<PixelRect, ImageBitmap>?>(null) }
	val scope = rememberCoroutineScope()
	var moving by remember { mutableStateOf<Job?>(null) }
	fun view(): ViewTransform? = viewport?.let { v -> stored?.adaptedTo(full, v) ?: ViewTransform.fit(full, v) }
	fun animateTo(end: ViewTransform) {
		val start = view() ?: return
		moving?.cancel()
		moving = scope.launch { animate(0f, 1f, animationSpec = tween(260)) { t, _ -> stored = start.toward(end, t) } }
	}
	val current = view()
	LaunchedEffect(current) {
		val v = current ?: return@LaunchedEffect
		// Worth loading only where the screen shows more than the preview holds.
		if (image.width >= full.width || v.zoom < 1.05f) {
			close = null
			return@LaunchedEffect
		}
		delay(140)
		val from = v.toContent(ViewPoint(0f, 0f))
		val to = v.toContent(ViewPoint(v.viewport.width, v.viewport.height))
		val part = PixelRect.within(full, from.x.toInt(), from.y.toInt(), ceil(to.x).toInt(), ceil(to.y).toInt()) ?: return@LaunchedEffect
		if (part.width.toLong() * part.height <= MAX_DETAIL_PIXELS) close = detail(part)?.let { part to it.asImageBitmap() }
	}
	val zoom = stringResource(R.string.zoom_level, ((current?.zoom ?: 1f) * 100).roundToInt())
	Column(modifier) {
		Canvas(
			Modifier
				.weight(1f)
				.fillMaxWidth()
				.clipToBounds()
				.onSizeChanged { if (it.width > 0 && it.height > 0) viewport = ViewportSize(it.width.toFloat(), it.height.toFloat()) }
				.pointerInput(image) {
					detectTransformGestures { centroid, pan, factor, _ ->
						moving?.cancel()
					stored = view()?.zoomedBy(factor, ViewPoint(centroid.x, centroid.y))?.pannedBy(pan.x, pan.y)
					}
				}
				.pointerInput(image) {
					detectTapGestures(onDoubleTap = { at -> view()?.let { animateTo(it.zoomedTo(it.doubleTapZoom(), ViewPoint(at.x, at.y))) } })
				}
				.semantics {
					contentDescription = description
					stateDescription = zoom
					role = Role.Image
				},
		) {
			val t = view() ?: return@Canvas
			withTransform({
				translate(t.offsetX, t.offsetY)
				scale(t.scale, t.scale, pivot = Offset.Zero)
			}) {
				val quality = if (t.zoom > 3f) FilterQuality.None else FilterQuality.Medium
				drawImage(image, dstSize = IntSize(full.width, full.height), filterQuality = quality)
				close?.let { (part, sharp) ->
					drawImage(sharp, dstOffset = IntOffset(part.left, part.top), dstSize = IntSize(part.width, part.height), filterQuality = quality)
				}
			}
		}
		// Below the image, so nothing covers what is being checked. Panning joins the row once there is something to pan.
		// The space it needs is there from the start, so the image never changes size while it is being checked.
		val zoomed = (current?.zoom ?: 1f) > 1.05f
		val pan: @Composable () -> Unit = { PanControls { x, y -> view()?.let { v -> animateTo(v.pannedBy(-x * v.viewport.width / 3f, -y * v.viewport.height / 3f)) } } }
		val zoomButtons: @Composable () -> Unit = {
			ZoomControls(current?.zoom ?: 1f, { target -> view()?.let { v -> animateTo(v.zoomedTo(target, ViewPoint(v.viewport.width / 2f, v.viewport.height / 2f))) } })
		}
		BoxWithConstraints(Modifier.fillMaxWidth().padding(8.dp)) {
			if (maxWidth >= 344.dp) {
				Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
					if (zoomed) pan()
					zoomButtons()
				}
			} else {
				Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
					Box(Modifier.height(48.dp)) { if (zoomed) pan() }
					zoomButtons()
				}
			}
		}
	}
}

private const val MAX_DETAIL_PIXELS = 8_000_000L
