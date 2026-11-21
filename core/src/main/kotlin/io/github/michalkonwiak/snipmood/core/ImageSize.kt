package io.github.michalkonwiak.snipmood.core

data class ImageSize(val width: Int, val height: Int) {
	init {
		require(width > 0 && height > 0) { "ImageSize must be positive, was ${width}x$height" }
	}

	val pixelCount: Long get() = width.toLong() * height
}
