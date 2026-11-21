package io.github.michalkonwiak.snipmood.core

data class ViewPoint(val x: Float, val y: Float)

data class ViewportSize(val width: Float, val height: Float) {
	init {
		require(width > 0f && height > 0f) { "viewport must be positive, was ${width}x$height" }
	}
}

data class ViewTransform private constructor(
	val source: ImageSize,
	val viewport: ViewportSize,
	val scale: Float,
	val offsetX: Float,
	val offsetY: Float,
) {
	val fitScale: Float get() = fitScale(source, viewport)

	val zoom: Float get() = scale / fitScale

	fun toViewport(point: ViewPoint): ViewPoint = ViewPoint(point.x * scale + offsetX, point.y * scale + offsetY)

	fun toSource(point: ViewPoint): ViewPoint = ViewPoint((point.x - offsetX) / scale, (point.y - offsetY) / scale)

	fun zoomedBy(factor: Float, focus: ViewPoint): ViewTransform {
		val newScale = (scale * factor).coerceIn(fitScale * MIN_ZOOM, fitScale * MAX_ZOOM)
		val anchor = toSource(focus)
		return copy(scale = newScale, offsetX = focus.x - anchor.x * newScale, offsetY = focus.y - anchor.y * newScale).clamped()
	}

	fun pannedBy(dx: Float, dy: Float): ViewTransform = copy(offsetX = offsetX + dx, offsetY = offsetY + dy).clamped()

	private fun clamped(): ViewTransform = copy(
		offsetX = clampAxis(offsetX, source.width * scale, viewport.width),
		offsetY = clampAxis(offsetY, source.height * scale, viewport.height),
	)

	companion object {
		const val MIN_ZOOM: Float = 1f
		const val MAX_ZOOM: Float = 8f

		fun fit(source: ImageSize, viewport: ViewportSize): ViewTransform {
			val scale = fitScale(source, viewport)
			return ViewTransform(
				source,
				viewport,
				scale,
				offsetX = (viewport.width - source.width * scale) / 2f,
				offsetY = (viewport.height - source.height * scale) / 2f,
			)
		}

		private fun fitScale(source: ImageSize, viewport: ViewportSize): Float =
			minOf(viewport.width / source.width, viewport.height / source.height)

		private fun clampAxis(offset: Float, content: Float, viewport: Float): Float =
			if (content <= viewport) (viewport - content) / 2f else offset.coerceIn(viewport - content, 0f)
	}
}
