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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.ViewPoint
import io.github.michalkonwiak.snipmood.core.ViewTransform
import io.github.michalkonwiak.snipmood.core.ViewportSize
import kotlin.math.roundToInt

@Composable
fun ZoomableImage(preview: Bitmap, sourceSize: ImageSize, description: String, modifier: Modifier = Modifier) {
	val image = remember(preview) { preview.asImageBitmap() }
	var transform by remember(sourceSize) { mutableStateOf<ViewTransform?>(null) }
	val zoomPercent = ((transform?.zoom ?: 1f) * 100).roundToInt()
	val zoomLabel = stringResource(R.string.zoom_level, zoomPercent)
	Canvas(
		modifier
			.clipToBounds()
			.onSizeChanged { size ->
				if (size.width > 0 && size.height > 0) {
					transform = ViewTransform.fit(sourceSize, ViewportSize(size.width.toFloat(), size.height.toFloat()))
				}
			}
			.pointerInput(sourceSize) {
				detectTwoFingerTransform { centroid, pan, zoom ->
					transform = transform?.zoomedBy(zoom, ViewPoint(centroid.x, centroid.y))?.pannedBy(pan.x, pan.y)
				}
			}
			.semantics {
				contentDescription = description
				stateDescription = zoomLabel
			},
	) {
		val current = transform ?: return@Canvas
		val scaleX = current.scale * sourceSize.width / preview.width
		val scaleY = current.scale * sourceSize.height / preview.height
		withTransform({
			translate(current.offsetX, current.offsetY)
			scale(scaleX, scaleY, pivot = Offset.Zero)
		}) {
			drawImage(image, filterQuality = if (current.zoom > 2f) FilterQuality.None else FilterQuality.Low)
		}
	}
}

internal suspend fun PointerInputScope.detectTwoFingerTransform(onGesture: (centroid: Offset, pan: Offset, zoom: Float) -> Unit) {
	awaitEachGesture {
		awaitFirstDown(requireUnconsumed = false)
		do {
			val event = awaitPointerEvent()
			if (event.changes.count { it.pressed } >= 2) {
				val zoom = event.calculateZoom()
				val pan = event.calculatePan()
				if (zoom != 1f || pan != Offset.Zero) {
					onGesture(event.calculateCentroid(useCurrent = true), pan, zoom)
					event.changes.forEach { if (it.positionChanged()) it.consume() }
				}
			}
		} while (event.changes.any { it.pressed })
	}
}
