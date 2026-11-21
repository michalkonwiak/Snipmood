package io.github.michalkonwiak.snipmood

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.core.FloatRect
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.PresetId
import io.github.michalkonwiak.snipmood.core.QuarterTurn
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SourceFormat
import io.github.michalkonwiak.snipmood.core.SourceImage
import io.github.michalkonwiak.snipmood.core.Style
import io.github.michalkonwiak.snipmood.core.layout
import kotlin.math.ceil
import kotlin.math.floor
import org.junit.Assert.assertEquals

fun defaultPlacement(source: ImageSize, rotation: QuarterTurn = QuarterTurn.R0, preset: PresetId = PresetId.STORY_9_16): FloatRect =
	layout(EditDocument.empty(SourceImage(SessionId("expected"), source, SourceFormat.PNG, 1)).copy(rotation = rotation, preset = preset)).placement

fun innerArea(placement: FloatRect): Rect {
	val inset = 4 + ceil(placement.width * Style.Default.cornerRadiusFraction).toInt()
	return Rect(ceil(placement.left).toInt() + inset, ceil(placement.top).toInt() + inset, floor(placement.right).toInt() - inset, floor(placement.bottom).toInt() - inset)
}

fun blackBoundsIn(bitmap: Bitmap, area: Rect): Rect? {
	var bounds: Rect? = null
	for (y in area.top until area.bottom) for (x in area.left until area.right) {
		if (bitmap.getPixel(x, y) == Color.BLACK) {
			val current = bounds ?: Rect(x, y, x + 1, y + 1)
			current.left = minOf(current.left, x)
			current.top = minOf(current.top, y)
			current.right = maxOf(current.right, x + 1)
			current.bottom = maxOf(current.bottom, y + 1)
			bounds = current
		}
	}
	return bounds
}

fun assertSolidCover(bitmap: Bitmap, placement: FloatRect): Rect {
	val area = innerArea(placement)
	val cover = blackBoundsIn(bitmap, area)!!
	for (y in area.top until area.bottom) for (x in area.left until area.right) {
		val deepInside = x >= cover.left + 2 && x < cover.right - 2 && y >= cover.top + 2 && y < cover.bottom - 2
		val clearlyOutside = x < cover.left - 2 || x >= cover.right + 2 || y < cover.top - 2 || y >= cover.bottom + 2
		if (deepInside) assertEquals("pixel ($x, $y) inside the cover", Color.BLACK, bitmap.getPixel(x, y))
		if (clearlyOutside) assertEquals("pixel ($x, $y) outside the cover", Color.WHITE, bitmap.getPixel(x, y))
	}
	return cover
}
