package io.github.michalkonwiak.snipmood.core

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed interface DocumentDecoding {
	data class Decoded(val document: EditDocument) : DocumentDecoding

	data class UnknownSchemaVersion(val version: Int) : DocumentDecoding

	data object Malformed : DocumentDecoding
}

object DocumentCodec {
	private val json = Json { encodeDefaults = true }

	fun encode(document: EditDocument): String = json.encodeToString(DocumentJson.serializer(), DocumentJson.from(document))

	fun decode(text: String): DocumentDecoding = try {
		val version = json.parseToJsonElement(text).jsonObject["schemaVersion"]?.jsonPrimitive?.int
		when (version) {
			null -> DocumentDecoding.Malformed
			EditDocument.SCHEMA_VERSION -> DocumentDecoding.Decoded(json.decodeFromString(DocumentJson.serializer(), text).toDocument())
			else -> DocumentDecoding.UnknownSchemaVersion(version)
		}
	} catch (_: SerializationException) {
		DocumentDecoding.Malformed
	} catch (_: IllegalArgumentException) {
		DocumentDecoding.Malformed
	} catch (_: NullPointerException) {
		DocumentDecoding.Malformed
	}
}

@Serializable
private data class RectJson(val left: Int, val top: Int, val right: Int, val bottom: Int) {
	fun toRect(size: ImageSize): PixelRect {
		val rect = requireNotNull(PixelRect.within(size, left, top, right, bottom)) { "empty rect" }
		require(rect.left == left && rect.top == top && rect.right == right && rect.bottom == bottom) { "rect outside the source" }
		return rect
	}

	companion object {
		fun from(rect: PixelRect) = RectJson(rect.left, rect.top, rect.right, rect.bottom)
	}
}

@Serializable
@OptIn(ExperimentalSerializationApi::class)
private data class RegionJson(
	val id: String,
	val rect: RectJson,
	val fillArgb: Int,
	@EncodeDefault(EncodeDefault.Mode.NEVER) val findingId: String? = null,
)

@Serializable
private sealed interface BackgroundJson {
	@Serializable
	@SerialName("solid")
	data class Solid(val argb: Int) : BackgroundJson

	@Serializable
	@SerialName("linearGradient")
	data class LinearGradient(val startArgb: Int, val endArgb: Int, val angleDegrees: Int) : BackgroundJson
}

@Serializable
private data class StyleJson(
	val background: BackgroundJson,
	val paddingFraction: Float,
	val cornerRadiusFraction: Float,
	val shadow: Boolean,
	val caption: String?,
)

@Serializable
private data class DocumentJson(
	val schemaVersion: Int,
	val sourceWidth: Int,
	val sourceHeight: Int,
	val sourceFormat: SourceFormat,
	val redactions: List<RegionJson>,
	val crop: RectJson?,
	val rotation: QuarterTurn,
	val preset: PresetId,
	val style: StyleJson,
	val revision: Long,
) {
	fun toDocument(): EditDocument {
		val size = ImageSize(sourceWidth, sourceHeight)
		val regions = redactions.map {
			val origin = it.findingId?.let { id -> RegionOrigin.FromFinding(FindingId(id)) } ?: RegionOrigin.Manual
			RedactionRegion(RegionId(it.id), it.rect.toRect(size), RedactionMethod.SolidFill(OpaqueColor(it.fillArgb)), origin)
		}
		require(regions.map { it.id }.toSet().size == regions.size) { "duplicate region ids" }
		require(revision >= 0) { "negative revision" }
		val background = when (val b = style.background) {
			is BackgroundJson.Solid -> Background.Solid(OpaqueColor(b.argb))
			is BackgroundJson.LinearGradient -> Background.LinearGradient(OpaqueColor(b.startArgb), OpaqueColor(b.endArgb), b.angleDegrees)
		}
		val cropRect = crop?.toRect(size)
		require(cropRect == null || (cropRect.width >= EditDocument.MIN_CROP_SIDE && cropRect.height >= EditDocument.MIN_CROP_SIDE)) { "crop too small" }
		return EditDocument(
			sourceSize = size,
			sourceFormat = sourceFormat,
			redactions = regions,
			crop = cropRect,
			rotation = rotation,
			preset = preset,
			style = Style(background, style.paddingFraction, style.cornerRadiusFraction, style.shadow, style.caption?.let(::Caption)),
			revision = revision,
		)
	}

	companion object {
		fun from(document: EditDocument) = DocumentJson(
			schemaVersion = EditDocument.SCHEMA_VERSION,
			sourceWidth = document.sourceSize.width,
			sourceHeight = document.sourceSize.height,
			sourceFormat = document.sourceFormat,
			redactions = document.redactions.map { region ->
				val fill = when (val method = region.method) {
					is RedactionMethod.SolidFill -> method.color.argb
				}
				val findingId = (region.origin as? RegionOrigin.FromFinding)?.findingId?.value
				RegionJson(region.id.value, RectJson.from(region.rect), fill, findingId)
			},
			crop = document.crop?.let(RectJson::from),
			rotation = document.rotation,
			preset = document.preset,
			style = StyleJson(
				background = when (val b = document.style.background) {
					is Background.Solid -> BackgroundJson.Solid(b.color.argb)
					is Background.LinearGradient -> BackgroundJson.LinearGradient(b.start.argb, b.end.argb, b.angleDegrees)
				},
				paddingFraction = document.style.paddingFraction,
				cornerRadiusFraction = document.style.cornerRadiusFraction,
				shadow = document.style.shadow,
				caption = document.style.caption?.text,
			),
			revision = document.revision,
		)
	}
}
