package io.github.michalkonwiak.snipmood.core

import java.util.UUID

@JvmInline
value class SessionId(val value: String) {
	companion object {
		fun random(): SessionId = SessionId(UUID.randomUUID().toString())
	}
}

@JvmInline
value class OpaqueColor(val argb: Int) {
	init {
		require(argb ushr 24 == 0xFF) { "OpaqueColor needs alpha 255, was ${argb ushr 24}" }
	}

	companion object {
		val Black = OpaqueColor(0xFF000000.toInt())
	}
}

enum class SourceFormat { PNG, JPEG, WEBP, HEIF }

object SourceLimits {
	const val MAX_SOURCE_PIXELS: Long = 25_000_000
	const val MAX_SOURCE_BYTES: Long = 50L * 1024 * 1024
}
