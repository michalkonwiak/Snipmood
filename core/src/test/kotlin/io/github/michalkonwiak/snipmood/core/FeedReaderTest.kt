package io.github.michalkonwiak.snipmood.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class FeedReaderTest {
	private val size = ImageSize(1080, 2400)
	private val page = OpaqueColor(0xFFFFFFFF.toInt())
	private fun line(text: String, top: Int, left: Int = 40) = ChatLine(text, PixelRect.within(size, left, top, left + 600, top + 40)!!, page)
	private val media = PixelRect.within(size, 0, 400, 1080, 1480)!!

	@Test
	fun `every synthetic post gives its caption without the author or the chrome`() {
		val posts = Json.parseToJsonElement(javaClass.getResource("/feed-fixture.json")!!.readText()).jsonObject["posts"]!!.jsonArray
		for ((index, post) in posts.withIndex()) {
			val p = post.jsonObject
			val postSize = ImageSize(p["width"]!!.jsonPrimitive.int, p["height"]!!.jsonPrimitive.int)
			val m = p["media"]!!.jsonArray.map { it.jsonPrimitive.int }
			val mediaRect = PixelRect.within(postSize, m[0], m[1], m[2], m[3])!!
			val lines = p["lines"]!!.jsonArray.map { l ->
				val o = l.jsonObject
				val b = o["box"]!!.jsonArray.map { it.jsonPrimitive.int }
				ChatLine(o["text"]!!.jsonPrimitive.content, PixelRect.within(postSize, b[0], b[1], b[2], b[3])!!, page)
			}
			val read = FeedReader.read(lines, mediaRect, postSize)
			assertEquals(p["caption"]!!.jsonPrimitive.content, read.caption, "post $index")
			assertEquals(mediaRect, read.media)
		}
		assertEquals(30, posts.size)
	}

	@Test
	fun `the author is removed only from the start of the caption`() {
		val post = FeedReader.read(
			listOf(line("lena.k22", 300), line("lena.k22 o 18 z lena.k22", 1520), line("12 polubień", 1600), line("2 godz. temu", 1660)),
			media,
			size,
		)
		assertEquals("o 18 z lena.k22", post.caption)
	}

	@Test
	fun `an avatar read as a letter next to the name does not hide the author`() {
		val post = FeedReader.read(listOf(line("O lena.k22", 300), line("lena.k22 zachód słońca", 1520)), media, size)
		assertEquals("zachód słońca", post.caption)
	}

	@Test
	fun `action icons read as symbols are not part of the caption`() {
		val post = FeedReader.read(listOf(line("lena.k22", 300), line("00", 1500), line("1 234 likes", 1560), line("lena.k22 zachód", 1620)), media, size)
		assertEquals("zachód", post.caption)
	}

	@Test
	fun `a post without a caption reads as an empty caption`() {
		val post = FeedReader.read(listOf(line("lena.k22", 300), line("1 234 likes", 1520), line("View all 3 comments", 1580)), media, size)
		assertEquals("", post.caption)
		assertFalse(post.caption.contains("lena"))
	}
}
