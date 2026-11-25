package io.github.michalkonwiak.snipmood.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DocumentCodecTest {
	private val size = ImageSize(1080, 2400)
	private val black = RedactionMethod.SolidFill(OpaqueColor.Black)
	private val full = EditDocument(
		sourceSize = size,
		sourceFormat = SourceFormat.JPEG,
		redactions = listOf(
			RedactionRegion(RegionId("a"), PixelRect.within(size, 1, 2, 300, 400)!!, black),
			RedactionRegion(RegionId("b"), PixelRect.within(size, 10, 20, 30, 40)!!, RedactionMethod.SolidFill(OpaqueColor(0xFFFF0000.toInt()))),
		),
		crop = PixelRect.within(size, 0, 100, 1080, 2000),
		rotation = QuarterTurn.R270,
		revision = 42,
	)

	@Test
	fun `documents round trip exactly`() {
		assertEquals(DocumentDecoding.Decoded(full), DocumentCodec.decode(DocumentCodec.encode(full)))
		val empty = full.copy(redactions = emptyList(), crop = null)
		assertEquals(DocumentDecoding.Decoded(empty), DocumentCodec.decode(DocumentCodec.encode(empty)))
	}

	@Test
	fun `accepted findings persist and a bulk acceptance undoes as one change`() {
		val initial = EditHistory.of(full)
		val commands = listOf("first", "second").map { id ->
			EditCommand.AddRegion(
				RegionId(id), full.redactions.first().rect, black, RegionOrigin.FromFinding(FindingId(id)),
			)
		}
		val accepted = (initial.commit(commands) as HistoryOutcome.Changed).history
		assertEquals(DocumentDecoding.Decoded(accepted.current), DocumentCodec.decode(DocumentCodec.encode(accepted.current)))
		assertEquals(full.redactions + commands.map { RedactionRegion(it.id, it.rect, it.method, it.origin) }, accepted.current.redactions)
		assertEquals(full.redactions, accepted.undo()?.current?.redactions)
	}

	@Test
	fun `unknown schema version is a typed error`() {
		val future = DocumentCodec.encode(full).replace("\"schemaVersion\":2", "\"schemaVersion\":3")
		assertEquals(DocumentDecoding.UnknownSchemaVersion(3), DocumentCodec.decode(future))
	}

	@Test
	fun `tampered or broken documents are malformed, never invalid documents`() {
		val json = DocumentCodec.encode(full)
		val broken = listOf(
			"",
			"not json",
			"{}",
			json.dropLast(5),
			json.replace("\"right\":300", "\"right\":5000"),
			json.replace("\"left\":10,\"top\":20,\"right\":30", "\"left\":30,\"top\":20,\"right\":30"),
			json.replace("\"fillArgb\":-16777216", "\"fillArgb\":0"),
			json.replace("\"revision\":42", "\"revision\":42,\"preset\":\"SQUARE_1_1\""),
			json.replace("\"id\":\"b\"", "\"id\":\"a\""),
			json.replace("\"revision\":42", "\"revision\":-1"),
			json.replace("\"rotation\":\"R270\"", "\"rotation\":\"R45\""),
		)
		for (text in broken) {
			assertEquals(DocumentDecoding.Malformed, DocumentCodec.decode(text), text.take(80))
		}
	}

	@Test
	fun `a version 1 document keeps its covers, crop, and rotation and loses its look`() {
		val old = DocumentCodec.encode(full).replace("\"schemaVersion\":2", "\"schemaVersion\":1").replace(
			"\"revision\":42",
			"\"preset\":\"STORY_9_16\",\"style\":{\"background\":{\"type\":\"solid\",\"argb\":-14999505},\"paddingFraction\":0.06,\"cornerRadiusFraction\":0.04,\"shadow\":true,\"caption\":\"secret\"},\"revision\":42",
		)
		assertEquals(DocumentDecoding.Decoded(full), DocumentCodec.decode(old))
		assertEquals(DocumentDecoding.Malformed, DocumentCodec.decode(old.replace("\"right\":300", "\"right\":5000")))
	}
}
