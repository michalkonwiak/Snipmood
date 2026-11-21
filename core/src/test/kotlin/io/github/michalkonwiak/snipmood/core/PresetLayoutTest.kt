package io.github.michalkonwiak.snipmood.core

import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.map
import io.kotest.property.checkAll
import kotlin.math.abs
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PresetLayoutTest {
	private fun doc(size: ImageSize, preset: PresetId, padding: Float = 0.06f, radius: Float = 0.04f) =
		EditDocument.empty(SourceImage(SessionId("s"), size, SourceFormat.PNG, 1))
			.copy(preset = preset, style = Style.Default.copy(paddingFraction = padding, cornerRadiusFraction = radius))

	@Test
	fun `registry lists each preset once`() {
		assertEquals(PresetId.entries.toList(), Presets.all.map { it.id })
	}

	@Test
	fun `T-TPL-LAYOUT each preset has its documented size`() {
		val screenshot = ImageSize(1080, 2400)
		assertEquals(ImageSize(1080, 1920), layout(doc(screenshot, PresetId.STORY_9_16)).canvas)
		assertEquals(ImageSize(1080, 1080), layout(doc(screenshot, PresetId.SQUARE_1_1)).canvas)
		assertEquals(ImageSize(1080, 900), layout(doc(ImageSize(1080, 900), PresetId.CHAT_CARD, padding = 0f)).canvas)
	}

	@Test
	fun `chat card height follows content and caps at 2400 by scaling down`() {
		val short = layout(doc(ImageSize(1080, 1000), PresetId.CHAT_CARD, padding = 0.05f))
		assertEquals(ImageSize(1080, 1008), short.canvas)
		assertEquals(FloatRect(54f, 54f, 1026f, 954f), short.placement)
		val tall = layout(doc(ImageSize(1080, 12000), PresetId.CHAT_CARD, padding = 0.05f))
		assertEquals(ImageSize(1080, 2400), tall.canvas)
		assertEquals(54f, tall.placement.top, 0.01f)
		assertEquals(2346f, tall.placement.bottom, 0.01f)
		assertEquals(1080f / 12000f, tall.placement.width / tall.placement.height, 1e-4f)
	}

	@Test
	fun `story fits a tall screenshot inside the padding and centers it`() {
		val story = layout(doc(ImageSize(1080, 2400), PresetId.STORY_9_16, padding = 0.1f))
		assertEquals(108f, story.placement.top, 0.01f)
		assertEquals(1812f, story.placement.bottom, 0.01f)
		assertEquals(540f, (story.placement.left + story.placement.right) / 2, 0.01f)
		assertEquals(0.04f * story.placement.width, story.cornerRadius, 0.01f)
	}

	@Test
	fun `crop and rotation change what is placed`() {
		val base = doc(ImageSize(1000, 2000), PresetId.SQUARE_1_1, padding = 0f)
		val rotated = layout(base.copy(rotation = QuarterTurn.R90))
		assertEquals(FloatRect(0f, 270f, 1080f, 810f), rotated.placement)
		val cropped = layout(base.copy(crop = PixelRect.within(ImageSize(1000, 2000), 0, 0, 500, 500)))
		assertEquals(FloatRect(0f, 0f, 1080f, 1080f), cropped.placement)
	}

	@Test
	fun `T-TPL-PROP-SIZE every layout matches its rule and keeps the content shape inside the padding`() = runTest {
		val fraction = Arb.int(0..200).map { it / 1000f }
		checkAll(10_000, Arb.int(1..5000), Arb.int(1..5000), Arb.enum<PresetId>(), Arb.enum<QuarterTurn>(), fraction, Arb.boolean()) { w, h, preset, turn, padding, captioned ->
			val plain = doc(ImageSize(w, h), preset, padding = padding).copy(rotation = turn)
			val document = if (captioned) plain.copy(style = plain.style.copy(caption = Caption("caption"))) else plain
			val result = layout(document)
			when (val rule = Presets.of(preset).canvas) {
				is CanvasRule.Fixed -> assertEquals(ImageSize(rule.width, rule.height), result.canvas)
				is CanvasRule.FitWidth -> assertTrue(result.canvas.width == rule.width && result.canvas.height in 1..rule.maxHeight)
			}
			val p = result.placement
			val pad = padding * result.canvas.width
			assertTrue(p.left >= pad - 0.5f && p.top >= pad - 0.5f - 1f, "$p pad $pad")
			val bottomLimit = (result.caption?.top ?: (result.canvas.height - pad)) + 1.5f
			assertTrue(p.right <= result.canvas.width - pad + 0.5f && p.bottom <= bottomLimit, "$p in ${result.canvas} caption ${result.caption}")
			val content = contentSize(ImageSize(w, h), null, turn)
			val expected = content.width.toFloat() / content.height
			assertTrue(abs(p.width / p.height - expected) <= expected * 1e-3f, "aspect ${p.width / p.height} vs $expected")
		}
	}

	@Test
	fun `a caption reserves a band below the image inside the padding`() {
		val base = doc(ImageSize(1080, 2400), PresetId.STORY_9_16, padding = 0.05f)
		val captioned = layout(base.copy(style = base.style.copy(caption = Caption("hello"))))
		val band = captioned.caption!!
		assertEquals(FloatRect(54f, 1920f - 54f - 172.8f, 1026f, 1866f), band)
		assertTrue(captioned.placement.bottom <= band.top + 0.01f, "${captioned.placement} above $band")
		assertTrue(captioned.placement.height < layout(base).placement.height)
		assertEquals(null, layout(base).caption)
	}

	@Test
	fun `a captioned chat card grows by the band`() {
		val base = doc(ImageSize(1080, 1000), PresetId.CHAT_CARD, padding = 0.05f)
		val plain = layout(base).canvas.height
		val captioned = layout(base.copy(style = base.style.copy(caption = Caption("hi")))).canvas.height
		assertEquals(plain + 173, captioned)
	}

	@Test
	fun `caption text is dark on light backgrounds and light on dark ones`() {
		assertTrue(Background.Solid(OpaqueColor(0xFFFFFFFF.toInt())).prefersDarkText())
		assertTrue(!Style.Default.background.prefersDarkText())
	}
}
