package io.github.michalkonwiak.snipmood.core

import io.github.michalkonwiak.snipmood.core.TranscriptItem.Message
import io.github.michalkonwiak.snipmood.core.TranscriptItem.Separator
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ChatReaderTest {
	private val size = ImageSize(1080, 2400)
	private val gray = OpaqueColor(0xFFE1E1E8.toInt())
	private val blue = OpaqueColor(0xFF466EF0.toInt())
	private val page = OpaqueColor(0xFFF5F5F8.toInt())

	private fun line(text: String, left: Int, top: Int, right: Int, background: OpaqueColor, height: Int = 40) =
		ChatLine(text, PixelRect.within(size, left, top, right, top + height)!!, background)

	@Test
	fun `every synthetic chat is read back to its true messages`() {
		val fixture = Json.parseToJsonElement(javaClass.getResource("/chat-fixture.json")!!.readText()).jsonObject
		val chats = fixture["chats"]!!.jsonArray
		for ((index, chat) in chats.withIndex()) {
			val c = chat.jsonObject
			val chatSize = ImageSize(c["width"]!!.jsonPrimitive.int, c["height"]!!.jsonPrimitive.int)
			val lines = c["lines"]!!.jsonArray.map { l ->
				val o = l.jsonObject
				val b = o["box"]!!.jsonArray.map { it.jsonPrimitive.int }
				val rgb = o["background"]!!.jsonArray.map { it.jsonPrimitive.int }
				ChatLine(o["text"]!!.jsonPrimitive.content, PixelRect.within(chatSize, b[0], b[1], b[2], b[3])!!, OpaqueColor((0xFF shl 24) or (rgb[0] shl 16) or (rgb[1] shl 8) or rgb[2]))
			}
			val truth = c["messages"]!!.jsonArray.map { m ->
				val o = m.jsonObject
				Message(Side.valueOf(o["side"]!!.jsonPrimitive.content), o["text"]!!.jsonPrimitive.content)
			}
			assertEquals(truth, ChatReader.read(lines, chatSize).items, "chat $index")
		}
		assertEquals(40, chats.size)
	}

	@Test
	fun `every synthetic group chat keeps its speakers apart and drops their names`() {
		val fixture = Json.parseToJsonElement(javaClass.getResource("/group-chat-fixture.json")!!.readText()).jsonObject
		for ((index, chat) in fixture["chats"]!!.jsonArray.withIndex()) {
			val c = chat.jsonObject
			val chatSize = ImageSize(c["width"]!!.jsonPrimitive.int, c["height"]!!.jsonPrimitive.int)
			val lines = c["lines"]!!.jsonArray.map { l ->
				val o = l.jsonObject
				val b = o["box"]!!.jsonArray.map { it.jsonPrimitive.int }
				val rgb = o["background"]!!.jsonArray.map { it.jsonPrimitive.int }
				ChatLine(o["text"]!!.jsonPrimitive.content, PixelRect.within(chatSize, b[0], b[1], b[2], b[3])!!, OpaqueColor((0xFF shl 24) or (rgb[0] shl 16) or (rgb[1] shl 8) or rgb[2]))
			}
			val truth = c["messages"]!!.jsonArray.map { m ->
				val o = m.jsonObject
				Message(Side.valueOf(o["side"]!!.jsonPrimitive.content), o["text"]!!.jsonPrimitive.content, o["speaker"]?.jsonPrimitive?.int ?: 0)
			}
			val read = ChatReader.read(lines, chatSize).items
			assertEquals(truth, read, "group chat $index")
		}
	}

	@Test
	fun `lines of one bubble join, a gap or a new color starts a new message`() {
		val items = ChatReader.read(
			listOf(
				line("Zażółć gęślą", 40, 400, 600, gray),
				line("jaźń jutro?", 40, 448, 420, gray),
				line("ok", 40, 600, 140, gray),
				line("jasne", 800, 660, 1040, blue),
				line("o 18", 900, 708, 1040, blue),
			),
			size,
		).items
		assertEquals(
			listOf(Message(Side.THEM, "Zażółć gęślą jaźń jutro?"), Message(Side.THEM, "ok"), Message(Side.ME, "jasne o 18")),
			items,
		)
	}

	@Test
	fun `a centered date is a separator and the app chrome is dropped`() {
		val items = ChatReader.read(
			listOf(
				line("12:41", 40, 20, 140, page),
				line("Ala Kowalska", 160, 120, 500, page),
				line("Wczoraj", 470, 500, 610, page),
				line("hej", 40, 600, 160, gray),
				line("Napisz wiadomość", 60, 2300, 600, page),
			),
			size,
		).items
		assertEquals(listOf(Separator("Wczoraj"), Message(Side.THEM, "hej")), items)
	}

	@Test
	fun `a long line from the left edge is not mistaken for a separator`() {
		val items = ChatReader.read(listOf(line("bardzo długa wiadomość przez cały ekran", 40, 600, 1000, gray)), size).items
		assertEquals(listOf(Message(Side.THEM, "bardzo długa wiadomość przez cały ekran")), items)
	}

	@Test
	fun `stray symbols, an unnamed first speaker, and the input field are handled like a real group chat`() {
		val page = OpaqueColor(0xFF000000.toInt())
		val bubble = OpaqueColor(0xFF333335.toInt())
		val items = ChatReader.read(
			listOf(
				line("Kończymy o 14:00", 150, 300, 600, bubble),
				line("0", 1000, 380, 1060, page, 30),
				line("Kuba", 190, 600, 300, page, 30),
				line("Czesc w ktorej sali", 180, 640, 720, bubble),
				line("9", 1000, 720, 1060, page, 30),
				line("Paulina", 190, 900, 330, page, 30),
				line("W planie jest 26", 180, 940, 700, bubble),
				line("Aa", 580, 2210, 660, bubble),
			),
			size,
		).items
		assertEquals(
			listOf(
				Message(Side.THEM, "Kończymy o 14:00", 0),
				Message(Side.THEM, "Czesc w ktorej sali", 1),
				Message(Side.THEM, "W planie jest 26", 2),
			),
			items,
		)
	}
}
