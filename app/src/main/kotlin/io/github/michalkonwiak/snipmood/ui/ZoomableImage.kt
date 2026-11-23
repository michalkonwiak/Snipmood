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
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** An image to look at closely: pinch, drag, or double tap. It zooms to 8 times, where single pixels show. */
@Composable
internal fun ZoomableImage(image: ImageBitmap, description: String, modifier: Modifier = Modifier) {
	val content = remember(image) { ImageSize(image.width, image.height) }
	var viewport by remember { mutableStateOf<ViewportSize?>(null) }
	var stored by remember { mutableStateOf<ViewTransform?>(null) }
	val scope = rememberCoroutineScope()
	fun view(): ViewTransform? = viewport?.let { v -> stored?.adaptedTo(content, v) ?: ViewTransform.fit(content, v) }
	val zoom = stringResource(R.string.zoom_level, ((view()?.zoom ?: 1f) * 100).roundToInt())
	Canvas(
		modifier
			.clipToBounds()
			.onSizeChanged { if (it.width > 0 && it.height > 0) viewport = ViewportSize(it.width.toFloat(), it.height.toFloat()) }
			.pointerInput(image) {
				detectTransformGestures { centroid, pan, factor, _ ->
					stored = view()?.zoomedBy(factor, ViewPoint(centroid.x, centroid.y))?.pannedBy(pan.x, pan.y)
				}
			}
			.pointerInput(image) {
				detectTapGestures(
					onDoubleTap = { at ->
						val start = view() ?: return@detectTapGestures
						val end = start.zoomedTo(start.doubleTapZoom(), ViewPoint(at.x, at.y))
						scope.launch { animate(0f, 1f, animationSpec = tween(260)) { t, _ -> stored = start.toward(end, t) } }
					},
				)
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
		}) { drawImage(image, filterQuality = if (t.zoom > 3f) FilterQuality.None else FilterQuality.Medium) }
	}
}
