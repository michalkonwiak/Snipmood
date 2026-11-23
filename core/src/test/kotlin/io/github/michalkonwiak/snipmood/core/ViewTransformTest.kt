package io.github.michalkonwiak.snipmood.core

import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.map
import io.kotest.property.checkAll
import kotlin.math.abs
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ViewTransformTest {
	private val source = ImageSize(1080, 2400)
	private val viewport = ViewportSize(1080f, 1800f)

	@Test
	fun `fit shows the whole image centered`() {
		val fit = ViewTransform.fit(source, viewport)
		assertEquals(0.75f, fit.scale)
		assertEquals(1f, fit.zoom)
		assertEquals(ViewPoint(135f, 0f), fit.toViewport(ViewPoint(0f, 0f)))
		assertEquals(ViewPoint(945f, 1800f), fit.toViewport(ViewPoint(1080f, 2400f)))
	}

	@Test
	fun `zoom is clamped between fit and eight times fit`() {
		val fit = ViewTransform.fit(source, viewport)
		val center = ViewPoint(540f, 900f)
		assertEquals(8f, fit.zoomedBy(100f, center).zoom, 1e-4f)
		assertEquals(1f, fit.zoomedBy(0.01f, center).zoom, 1e-4f)
	}

	@Test
	fun `zoom keeps the source point under the fingers in place`() {
		val focus = ViewPoint(600f, 700f)
		val fit = ViewTransform.fit(source, viewport)
		val zoomed = fit.zoomedBy(3f, focus)
		val before = fit.toContent(focus)
		val after = zoomed.toContent(focus)
		assertEquals(before.x, after.x, 0.01f)
		assertEquals(before.y, after.y, 0.01f)
	}

	@Test
	fun `pan cannot move a zoomed image past its edges`() {
		val zoomed = ViewTransform.fit(source, viewport).zoomedBy(4f, ViewPoint(540f, 900f))
		val far = zoomed.pannedBy(100_000f, 100_000f)
		assertEquals(ViewPoint(0f, 0f), far.toViewport(ViewPoint(0f, 0f)))
		val other = zoomed.pannedBy(-100_000f, -100_000f)
		val corner = other.toViewport(ViewPoint(1080f, 2400f))
		assertEquals(1080f, corner.x, 0.01f)
		assertEquals(1800f, corner.y, 0.01f)
	}

	@Test
	fun `an axis narrower than the viewport stays centered while panning`() {
		val fit = ViewTransform.fit(source, viewport)
		assertEquals(fit, fit.pannedBy(300f, -300f))
	}

	@Test
	fun `viewport to source and back stays within one pixel at every zoom`() = runTest {
		checkAll(
			10_000,
			Arb.int(1..8000),
			Arb.int(1..8000),
			Arb.int(1_000..8_000).map { it / 1000f },
			Arb.int(0..10_000).map { it / 10_000f },
			Arb.int(0..10_000).map { it / 10_000f },
		) { width, height, zoom, fx, fy ->
			val size = ImageSize(width, height)
			val view = ViewportSize(1080f, 2000f)
			val transform = ViewTransform.fit(size, view).zoomedBy(zoom, ViewPoint(540f, 1000f))
			assertTrue(transform.zoom in 1f - 1e-4f..8f + 1e-4f)
			val point = ViewPoint(fx * view.width, fy * view.height)
			val back = transform.toViewport(transform.toContent(point))
			assertTrue(abs(back.x - point.x) <= 1f && abs(back.y - point.y) <= 1f, "$point -> $back")
			val sourcePoint = ViewPoint(fx * width, fy * height)
			val sourceBack = transform.toContent(transform.toViewport(sourcePoint))
			assertTrue(abs(sourceBack.x - sourcePoint.x) <= 1f && abs(sourceBack.y - sourcePoint.y) <= 1f, "$sourcePoint -> $sourceBack")
		}
	}

	@Test
	fun `a double tap zooms in on the tapped point, and a second one fits the image again`() {
		val fit = ViewTransform.fit(source, viewport)
		val tap = ViewPoint(300f, 500f)
		assertEquals(ViewTransform.DOUBLE_TAP_ZOOM, fit.doubleTapZoom())
		val zoomed = fit.zoomedTo(fit.doubleTapZoom(), tap)
		assertEquals(2.5f, zoomed.zoom, 1e-4f)
		// The tapped content stays under the finger.
		val before = fit.toContent(tap)
		val after = zoomed.toContent(tap)
		assertEquals(before.x, after.x, 0.5f)
		assertEquals(before.y, after.y, 0.5f)
		assertEquals(1f, zoomed.doubleTapZoom())
		assertEquals(fit, zoomed.zoomedTo(zoomed.doubleTapZoom(), tap))
	}

	@Test
	fun `a resized viewport keeps the zoom and the middle, and new content starts fitted`() {
		val fit = ViewTransform.fit(source, viewport)
		val smaller = ViewportSize(viewport.width, viewport.height * 0.9f)
		assertEquals(ViewTransform.fit(source, smaller), fit.adaptedTo(source, smaller))
		assertEquals(fit, fit.adaptedTo(source, viewport))
		val zoomed = fit.zoomedTo(4f, ViewPoint(viewport.width / 2f, viewport.height / 2f))
		val adapted = zoomed.adaptedTo(source, smaller)
		assertEquals(4f, adapted.zoom, 1e-3f)
		val before = zoomed.toContent(ViewPoint(viewport.width / 2f, viewport.height / 2f))
		val after = adapted.toContent(ViewPoint(smaller.width / 2f, smaller.height / 2f))
		assertEquals(before.x, after.x, 0.5f)
		assertEquals(before.y, after.y, 0.5f)
		val square = ImageSize(1080, 1080)
		assertEquals(ViewTransform.fit(square, viewport), zoomed.adaptedTo(square, viewport))
	}

	@Test
	fun `dragging against an edge scrolls only while zoomed in, and only near the edge`() {
		val fit = ViewTransform.fit(source, viewport)
		val edge = ViewPoint(viewport.width + 100f, viewport.height / 2f)
		assertEquals(fit, fit.scrolledTowardEdge(edge, 50f, 20f))
		val zoomed = fit.zoomedTo(4f, ViewPoint(viewport.width / 2f, viewport.height / 2f))
		assertEquals(zoomed.offsetX - 20f, zoomed.scrolledTowardEdge(edge, 50f, 20f).offsetX, 1e-3f)
		assertEquals(zoomed, zoomed.scrolledTowardEdge(ViewPoint(viewport.width / 2f, viewport.height / 2f), 50f, 20f))
	}

	@Test
	fun `a part of the content is centered, readable, and never past the zoom limit`() {
		val fit = ViewTransform.fit(source, viewport)
		val small = FloatRect(500f, 900f, 520f, 910f)
		val shown = fit.showing(small, maxZoom = 3f)
		assertEquals(3f, shown.zoom, 1e-3f)
		val middle = shown.toViewport(ViewPoint(510f, 905f))
		assertEquals(viewport.width / 2f, middle.x, 1f)
		assertEquals(viewport.height / 2f, middle.y, 1f)
		assertEquals(fit, fit.showing(FloatRect(0f, 0f, source.width.toFloat(), source.height.toFloat()), maxZoom = 3f))
		assertEquals(fit, fit.toward(shown, 0f))
		assertEquals(shown.scale, fit.toward(shown, 1f).scale, 1e-4f)
	}
}
