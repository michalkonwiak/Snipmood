package io.github.michalkonwiak.snipmood.core

import java.util.UUID

@JvmInline
value class RegionId(val value: String) {
	companion object {
		fun random(): RegionId = RegionId(UUID.randomUUID().toString())
	}
}

enum class QuarterTurn(val degrees: Int) {
	R0(0),
	R90(90),
	R180(180),
	R270(270),
	;

	operator fun plus(other: QuarterTurn): QuarterTurn = entries[(ordinal + other.ordinal) % entries.size]
}

sealed interface RedactionMethod {
	data class SolidFill(val color: OpaqueColor) : RedactionMethod
}

sealed interface RegionOrigin {
	data object Manual : RegionOrigin

	data class FromFinding(val findingId: FindingId) : RegionOrigin
}

data class RedactionRegion(
	val id: RegionId,
	val rect: PixelRect,
	val method: RedactionMethod,
	val origin: RegionOrigin = RegionOrigin.Manual,
)

enum class PresetId { STORY_9_16, SQUARE_1_1, CHAT_CARD }

sealed interface Background {
	data class Solid(val color: OpaqueColor) : Background

	data class LinearGradient(val start: OpaqueColor, val end: OpaqueColor, val angleDegrees: Int) : Background {
		init {
			require(angleDegrees in 0 until 360) { "gradient angle must be in 0..359, was $angleDegrees" }
		}
	}
}

@JvmInline
value class Caption(val text: String) {
	init {
		require(text.isNotBlank()) { "caption must not be blank" }
		require(text.length <= MAX_LENGTH) { "caption is longer than $MAX_LENGTH characters" }
	}

	companion object {
		const val MAX_LENGTH: Int = 120
	}
}

data class Style(
	val background: Background,
	val paddingFraction: Float,
	val cornerRadiusFraction: Float,
	val shadow: Boolean,
	val caption: Caption?,
) {
	init {
		require(paddingFraction in 0f..MAX_PADDING) { "padding must be in 0..$MAX_PADDING, was $paddingFraction" }
		require(cornerRadiusFraction in 0f..MAX_CORNER_RADIUS) { "corner radius must be in 0..$MAX_CORNER_RADIUS, was $cornerRadiusFraction" }
	}

	companion object {
		const val MAX_PADDING: Float = 0.2f
		const val MAX_CORNER_RADIUS: Float = 0.1f
		val Default: Style = Style(Background.Solid(OpaqueColor(0xFF1B1B2F.toInt())), 0.06f, 0.04f, shadow = true, caption = null)
	}
}

data class EditDocument(
	val sourceSize: ImageSize,
	val sourceFormat: SourceFormat,
	val redactions: List<RedactionRegion>,
	val crop: PixelRect?,
	val rotation: QuarterTurn,
	val preset: PresetId,
	val style: Style,
	val revision: Long,
) {
	companion object {
		const val SCHEMA_VERSION: Int = 1
		const val MIN_CROP_SIDE: Int = 16

		fun empty(source: SourceImage): EditDocument = EditDocument(
			sourceSize = source.size,
			sourceFormat = source.format,
			redactions = emptyList(),
			crop = null,
			rotation = QuarterTurn.R0,
			preset = PresetId.STORY_9_16,
			style = Style.Default,
			revision = 0,
		)
	}
}

sealed interface EditCommand {
	data class AddRegion(
		val id: RegionId,
		val rect: PixelRect,
		val method: RedactionMethod,
		val origin: RegionOrigin = RegionOrigin.Manual,
	) : EditCommand

	data class UpdateRegion(val id: RegionId, val rect: PixelRect) : EditCommand

	data class SetMethod(val id: RegionId, val method: RedactionMethod) : EditCommand

	data class RemoveRegion(val id: RegionId) : EditCommand

	data class SetCrop(val crop: PixelRect?) : EditCommand

	data class Rotate(val turn: QuarterTurn) : EditCommand

	data class SelectPreset(val preset: PresetId) : EditCommand

	data class SetStyle(val style: Style) : EditCommand
}

sealed interface EditError {
	data class RectOutsideSource(val rect: PixelRect) : EditError

	data class DuplicateRegion(val id: RegionId) : EditError

	data class RegionNotFound(val id: RegionId) : EditError

	data class CropTooSmall(val crop: PixelRect) : EditError

	data object NoChange : EditError
}

sealed interface EditOutcome {
	data class Applied(val document: EditDocument) : EditOutcome

	data class Rejected(val error: EditError) : EditOutcome
}

fun EditDocument.apply(command: EditCommand): EditOutcome {
	val next: EditDocument = when (command) {
		is EditCommand.AddRegion -> {
			if (!fits(command.rect)) return rejected(EditError.RectOutsideSource(command.rect))
			if (redactions.any { it.id == command.id }) return rejected(EditError.DuplicateRegion(command.id))
			copy(redactions = redactions + RedactionRegion(command.id, command.rect, command.method, command.origin))
		}
		is EditCommand.UpdateRegion -> {
			if (!fits(command.rect)) return rejected(EditError.RectOutsideSource(command.rect))
			val index = redactions.indexOfFirst { it.id == command.id }
			if (index < 0) return rejected(EditError.RegionNotFound(command.id))
			copy(redactions = redactions.toMutableList().also { it[index] = it[index].copy(rect = command.rect) })
		}
		is EditCommand.SetMethod -> {
			val index = redactions.indexOfFirst { it.id == command.id }
			if (index < 0) return rejected(EditError.RegionNotFound(command.id))
			copy(redactions = redactions.toMutableList().also { it[index] = it[index].copy(method = command.method) })
		}
		is EditCommand.RemoveRegion -> {
			if (redactions.none { it.id == command.id }) return rejected(EditError.RegionNotFound(command.id))
			copy(redactions = redactions.filterNot { it.id == command.id })
		}
		is EditCommand.SetCrop -> {
			val crop = command.crop
			if (crop != null && !fits(crop)) return rejected(EditError.RectOutsideSource(crop))
			if (crop != null && (crop.width < EditDocument.MIN_CROP_SIDE || crop.height < EditDocument.MIN_CROP_SIDE)) return rejected(EditError.CropTooSmall(crop))
			copy(crop = crop)
		}
		is EditCommand.Rotate -> copy(rotation = rotation + command.turn)
		is EditCommand.SelectPreset -> copy(preset = command.preset)
		is EditCommand.SetStyle -> copy(style = command.style)
	}
	if (next == this) return rejected(EditError.NoChange)
	return EditOutcome.Applied(next.copy(revision = revision + 1))
}

private fun EditDocument.fits(rect: PixelRect): Boolean = rect.right <= sourceSize.width && rect.bottom <= sourceSize.height

private fun rejected(error: EditError): EditOutcome = EditOutcome.Rejected(error)

data class EditHistory private constructor(
	val current: EditDocument,
	val past: List<EditDocument>,
	val future: List<EditDocument>,
) {
	val canUndo: Boolean get() = past.isNotEmpty()
	val canRedo: Boolean get() = future.isNotEmpty()

	fun commit(command: EditCommand): HistoryOutcome = when (val outcome = current.apply(command)) {
		is EditOutcome.Applied -> changed(outcome.document)
		is EditOutcome.Rejected -> HistoryOutcome.Unchanged(outcome.error)
	}

	fun commit(commands: List<EditCommand.AddRegion>): HistoryOutcome {
		require(commands.isNotEmpty())
		var document = current
		for (command in commands) {
			document = when (val outcome = document.apply(command)) {
				is EditOutcome.Applied -> outcome.document
				is EditOutcome.Rejected -> return HistoryOutcome.Unchanged(outcome.error)
			}
		}
		return changed(document)
	}

	private fun changed(document: EditDocument) = HistoryOutcome.Changed(
		EditHistory(document, (past + current).takeLast(MAX_ENTRIES), future = emptyList()),
	)

	fun undo(): EditHistory? {
		val previous = past.lastOrNull() ?: return null
		return EditHistory(previous.copy(revision = current.revision + 1), past.dropLast(1), listOf(current) + future)
	}

	fun redo(): EditHistory? {
		val next = future.firstOrNull() ?: return null
		return EditHistory(next.copy(revision = current.revision + 1), (past + current).takeLast(MAX_ENTRIES), future.drop(1))
	}

	fun accepts(next: EditHistory): Boolean =
		next.current.sourceSize == current.sourceSize && next.current.revision > current.revision

	companion object {
		const val MAX_ENTRIES: Int = 100

		fun start(source: SourceImage): EditHistory = of(EditDocument.empty(source))

		fun of(document: EditDocument): EditHistory = EditHistory(document, emptyList(), emptyList())
	}
}

sealed interface HistoryOutcome {
	data class Changed(val history: EditHistory) : HistoryOutcome

	data class Unchanged(val error: EditError) : HistoryOutcome
}
