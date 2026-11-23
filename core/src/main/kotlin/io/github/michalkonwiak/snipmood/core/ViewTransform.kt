package io.github.michalkonwiak.snipmood.core

data class ViewPoint(val x: Float, val y: Float)

data class ViewportSize(val width: Float, val height: Float) {
	init {
		require(width > 0f && height > 0f) { "viewport must be positive, was ${width}x$height" }
	}
}

data class ViewTransform private constructor(
	val content: ImageSize,
	val viewport: ViewportSize,
	val scale: Float,
	val offsetX: Float,
	val offsetY: Float,
) {
	val fitScale: Float get() = fitScale(content, viewport)

	val zoom: Float get() = scale / fitScale

	fun toViewport(point: ViewPoint): ViewPoint = ViewPoint(point.x * scale + offsetX, point.y * scale + offsetY)

	fun toContent(point: ViewPoint): ViewPoint = ViewPoint((point.x - offsetX) / scale, (point.y - offsetY) / scale)

	fun zoomedBy(factor: Float, focus: ViewPoint): ViewTransform {
		val newScale = (scale * factor).coerceIn(fitScale * MIN_ZOOM, fitScale * MAX_ZOOM)
		val anchor = toContent(focus)
		return copy(scale = newScale, offsetX = focus.x - anchor.x * newScale, offsetY = focus.y - anchor.y * newScale).clamped()
	}

	/** Zooms to [target] (1 is fit) keeping [focus] still, as far as the edges allow. */
	fun zoomedTo(target: Float, focus: ViewPoint): ViewTransform = zoomedBy(target * fitScale / scale, focus)

	/**
	 * Brings a part of the content, given in content coordinates, to the middle at a readable size: it fills at most
	 * 60% of the viewport, and the zoom stays within [maxZoom].
	 */
	fun showing(area: FloatRect, maxZoom: Float): ViewTransform {
		val fit = fit(content, viewport)
		val fill = 0.6f * minOf(viewport.width / (area.right - area.left).coerceAtLeast(1f), viewport.height / (area.bottom - area.top).coerceAtLeast(1f))
		val target = fill.coerceIn(fit.scale, fit.scale * minOf(maxZoom, MAX_ZOOM))
		val x = (area.left + area.right) / 2f
		val y = (area.top + area.bottom) / 2f
		return fit.copy(scale = target, offsetX = viewport.width / 2f - x * target, offsetY = viewport.height / 2f - y * target).clamped()
	}

	/** Part of the way from this view to [end], for an animation. */
	fun toward(end: ViewTransform, part: Float): ViewTransform = copy(
		scale = scale + (end.scale - scale) * part,
		offsetX = offsetX + (end.offsetX - offsetX) * part,
		offsetY = offsetY + (end.offsetY - offsetY) * part,
	)

	/** A double tap zooms in on the tapped point, and zooms back out to fit when already zoomed in. */
	fun doubleTapZoom(): Float = if (zoom > 1.05f) MIN_ZOOM else DOUBLE_TAP_ZOOM

		fun pannedBy(dx: Float, dy: Float): ViewTransform = copy(offsetX = offsetX + dx, offsetY = offsetY + dy).clamped()

	/**
	 * One step of scrolling toward the edge that a finger at [at] is dragging against: nothing outside [band] of an
	 * edge, up to [step] at the edge or past it. It stops at the end of the content, and at fit there is nothing to scroll.
	 */
	fun scrolledTowardEdge(at: ViewPoint, band: Float, step: Float): ViewTransform {
		fun push(position: Float, length: Float): Float = when {
			position < band -> ((band - position) / band).coerceAtMost(1f) * step
			position > length - band -> -((position - (length - band)) / band).coerceAtMost(1f) * step
			else -> 0f
		}
		return pannedBy(push(at.x, viewport.width), push(at.y, viewport.height))
	}

	/**
	 * The same view after the viewport or the content changed. A new viewport keeps the zoom and the point in its
	 * middle. New content, such as another template, has no matching point, so it starts fitted.
	 */
	fun adaptedTo(newContent: ImageSize, newViewport: ViewportSize): ViewTransform {
		if (newContent == content && newViewport == viewport) return this
		val fit = fit(newContent, newViewport)
		if (newContent != content) return fit
		val middle = toContent(ViewPoint(viewport.width / 2f, viewport.height / 2f))
		val scale = fit.scale * zoom
		return fit.copy(scale = scale, offsetX = newViewport.width / 2f - middle.x * scale, offsetY = newViewport.height / 2f - middle.y * scale).clamped()
	}

	private fun clamped(): ViewTransform = copy(
		offsetX = clampAxis(offsetX, content.width * scale, viewport.width),
		offsetY = clampAxis(offsetY, content.height * scale, viewport.height),
	)

	companion object {
		const val MIN_ZOOM: Float = 1f
		const val MAX_ZOOM: Float = 8f
		const val DOUBLE_TAP_ZOOM: Float = 2.5f

		fun fit(content: ImageSize, viewport: ViewportSize): ViewTransform {
			val scale = fitScale(content, viewport)
			return ViewTransform(
				content,
				viewport,
				scale,
				offsetX = (viewport.width - content.width * scale) / 2f,
				offsetY = (viewport.height - content.height * scale) / 2f,
			)
		}

		private fun fitScale(content: ImageSize, viewport: ViewportSize): Float =
			minOf(viewport.width / content.width, viewport.height / content.height)

		private fun clampAxis(offset: Float, content: Float, viewport: Float): Float =
			if (content <= viewport) (viewport - content) / 2f else offset.coerceIn(viewport - content, 0f)
	}
}
