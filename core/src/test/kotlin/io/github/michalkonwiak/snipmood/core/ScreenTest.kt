package io.github.michalkonwiak.snipmood.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ScreenTest {
	private fun color(rgb: List<Int>) = OpaqueColor((0xFF shl 24) or (rgb[0] shl 16) or (rgb[1] shl 8) or rgb[2])

	private fun lines(o: JsonObject, size: ImageSize): List<ChatLine> = o["lines"]!!.jsonArray.map { l ->
		val x = l.jsonObject
		val b = x["box"]!!.jsonArray.map { it.jsonPrimitive.int }
		ChatLine(x["text"]!!.jsonPrimitive.content, PixelRect.within(size, b[0], b[1], b[2], b[3])!!, color(x["background"]!!.jsonArray.map { it.jsonPrimitive.int }))
	}

	@Test
	fun `synthetic chats, posts, and text screens are classified by kind`() {
		val samples = Json.parseToJsonElement(javaClass.getResource("/kinds-fixture.json")!!.readText()).jsonObject["samples"]!!.jsonArray
		val wrong = mutableListOf<String>()
		for ((index, sample) in samples.withIndex()) {
			val o = sample.jsonObject
			val size = ImageSize(o["width"]!!.jsonPrimitive.int, o["height"]!!.jsonPrimitive.int)
			val media = o["media"]?.takeIf { it != JsonNull }?.jsonArray?.map { it.jsonPrimitive.int }?.let { PixelRect.within(size, it[0], it[1], it[2], it[3]) }
			val kind = ScreenClassifier.classify(lines(o, size), size, color(o["page"]!!.jsonArray.map { it.jsonPrimitive.int }), media)
			val truth = ScreenKind.valueOf(o["kind"]!!.jsonPrimitive.content)
			if (kind != truth) wrong += "$index: $truth read as $kind"
		}
		assertEquals(emptyList<String>(), wrong)
		assertEquals(60, samples.size)
	}

	@Test
	fun `text screens read into their headings and blocks in order`() {
		val screens = Json.parseToJsonElement(javaClass.getResource("/text-fixture.json")!!.readText()).jsonObject["screens"]!!.jsonArray
		for ((index, screen) in screens.withIndex()) {
			val o = screen.jsonObject
			val size = ImageSize(o["width"]!!.jsonPrimitive.int, o["height"]!!.jsonPrimitive.int)
			val truth = o["blocks"]!!.jsonArray.map { b -> TextBlock(b.jsonObject["text"]!!.jsonPrimitive.content, b.jsonObject["heading"]!!.jsonPrimitive.boolean) }
			assertEquals(truth, DocumentReader.read(lines(o, size), size), "screen $index")
		}
	}
}
