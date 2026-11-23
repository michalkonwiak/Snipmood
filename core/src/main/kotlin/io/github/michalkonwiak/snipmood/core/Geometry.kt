package io.github.michalkonwiak.snipmood.core

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

data class FloatRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
	val width: Float get() = right - left
	val height: Float get() = bottom - top

	fun outwardPixels(bounds: ImageSize): PixelRect? = PixelRect.within(
		bounds,
		floor(left.toDouble()).toInt(),
		floor(top.toDouble()).toInt(),
		ceil(right.toDouble()).toInt(),
		ceil(bottom.toDouble()).toInt(),
	)
}

fun PixelRect.scaledOutward(from: ImageSize, to: ImageSize): PixelRect {
	require(to.width <= from.width && to.height <= from.height) { "target $to is larger than $from" }
	val sx = to.width.toDouble() / from.width
	val sy = to.height.toDouble() / from.height
	return requireNotNull(
		PixelRect.within(to, floor(left * sx).toInt(), floor(top * sy).toInt(), ceil(right * sx).toInt(), ceil(bottom * sy).toInt()),
	) { "$this scaled from $from to $to is empty" }
}

fun previewSize(source: ImageSize, maxSide: Int): ImageSize {
	require(maxSide > 0) { "maxSide must be positive" }
	val scale = maxSide.toDouble() / maxOf(source.width, source.height)
	if (scale >= 1.0) return source
	return ImageSize((source.width * scale).roundToInt().coerceAtLeast(1), (source.height * scale).roundToInt().coerceAtLeast(1))
}

data class ContentMapping(val crop: PixelRect, val rotation: QuarterTurn, val placement: FloatRect) {
	private val cropWidth = crop.width.toFloat()
	private val cropHeight = crop.height.toFloat()
	private val sideways = rotation == QuarterTurn.R90 || rotation == QuarterTurn.R270
	private val scaleX = placement.width / if (sideways) cropHeight else cropWidth
	private val scaleY = placement.height / if (sideways) cropWidth else cropHeight

	fun toOutput(point: ViewPoint): ViewPoint {
		val x = point.x - crop.left
		val y = point.y - crop.top
		val (rx, ry) = when (rotation) {
			QuarterTurn.R0 -> x to y
			QuarterTurn.R90 -> (cropHeight - y) to x
			QuarterTurn.R180 -> (cropWidth - x) to (cropHeight - y)
			QuarterTurn.R270 -> y to (cropWidth - x)
		}
		return ViewPoint(placement.left + rx * scaleX, placement.top + ry * scaleY)
	}

	fun toSource(point: ViewPoint): ViewPoint {
		val rx = (point.x - placement.left) / scaleX
		val ry = (point.y - placement.top) / scaleY
		val (x, y) = when (rotation) {
			QuarterTurn.R0 -> rx to ry
			QuarterTurn.R90 -> ry to (cropHeight - rx)
			QuarterTurn.R180 -> (cropWidth - rx) to (cropHeight - ry)
			QuarterTurn.R270 -> (cropWidth - ry) to rx
		}
		return ViewPoint(x + crop.left, y + crop.top)
	}

	fun toOutput(rect: PixelRect): FloatRect {
		val a = toOutput(ViewPoint(rect.left.toFloat(), rect.top.toFloat()))
		val b = toOutput(ViewPoint(rect.right.toFloat(), rect.bottom.toFloat()))
		return FloatRect(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y))
	}
}

fun contentSize(sourceSize: ImageSize, crop: PixelRect?, rotation: QuarterTurn): ImageSize {
	val width = crop?.width ?: sourceSize.width
	val height = crop?.height ?: sourceSize.height
	return if (rotation == QuarterTurn.R90 || rotation == QuarterTurn.R270) ImageSize(height, width) else ImageSize(width, height)
}

fun contentMapping(sourceSize: ImageSize, crop: PixelRect?, rotation: QuarterTurn): ContentMapping {
	val content = contentSize(sourceSize, crop, rotation)
	val cropRect = crop ?: PixelRect.within(sourceSize, 0, 0, sourceSize.width, sourceSize.height)!!
	return ContentMapping(cropRect, rotation, FloatRect(0f, 0f, content.width.toFloat(), content.height.toFloat()))
}

data class EditorFrame(val size: ImageSize, val mapping: ContentMapping)

fun editorFrame(document: EditDocument, template: Boolean): EditorFrame {
	if (!template) {
		return EditorFrame(contentSize(document.sourceSize, document.crop, document.rotation), contentMapping(document.sourceSize, document.crop, document.rotation))
	}
	val layout = layout(document)
	val crop = document.crop ?: PixelRect.within(document.sourceSize, 0, 0, document.sourceSize.width, document.sourceSize.height)!!
	return EditorFrame(layout.canvas, ContentMapping(crop, document.rotation, layout.placement))
}

data class EditorProjection(val view: ViewTransform, val mapping: ContentMapping, val sourceSize: ImageSize) {
	fun toSource(point: ViewPoint): ViewPoint = mapping.toSource(view.toContent(point))

	fun toViewport(point: ViewPoint): ViewPoint = view.toViewport(mapping.toOutput(point))

	fun viewportOf(rect: PixelRect): FloatRect {
		val a = toViewport(ViewPoint(rect.left.toFloat(), rect.top.toFloat()))
		val b = toViewport(ViewPoint(rect.right.toFloat(), rect.bottom.toFloat()))
		return FloatRect(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y))
	}

	fun toSourceRect(a: ViewPoint, b: ViewPoint): PixelRect? {
		val start = toSource(a)
		val end = toSource(b)
		return PixelRect.within(sourceSize, start.x.roundToInt(), start.y.roundToInt(), end.x.roundToInt(), end.y.roundToInt())
	}

	companion object {
		fun of(view: ViewTransform, sourceSize: ImageSize, crop: PixelRect?, rotation: QuarterTurn): EditorProjection =
			EditorProjection(view, contentMapping(sourceSize, crop, rotation), sourceSize)

		fun of(view: ViewTransform, document: EditDocument, frame: EditorFrame): EditorProjection =
			EditorProjection(view, frame.mapping, document.sourceSize)
	}
}
