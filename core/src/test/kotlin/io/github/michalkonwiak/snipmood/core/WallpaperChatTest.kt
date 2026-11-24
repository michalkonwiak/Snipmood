package io.github.michalkonwiak.snipmood.core

import java.awt.BasicStroke
import java.awt.Color
import java.awt.GradientPaint
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.TexturePaint
import java.awt.geom.Ellipse2D
import java.awt.geom.Rectangle2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import kotlin.random.Random
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Synthetic chats over wallpapers. Text is drawn as glyph-like blocks and its boxes stand in for OCR. */
class WallpaperChatTest {
	private class Screen(val width: Int, val height: Int, seed: Int, val dark: Boolean) {
		val random = Random(seed)
		val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
		val g: Graphics2D = image.createGraphics().apply { setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON) }
		val avatars = mutableListOf<PixelRect>()
		private val texts = mutableListOf<Triple<String, PixelRect, Int>>()
		val ink = if (dark) Color(240, 240, 240) else Color(20, 20, 20)
		fun u(value: Float) = (value * width).toInt()

		fun wallpaper(textured: Boolean) {
			val (a, b) = if (dark) Color(74, 90, 96) to Color(16, 19, 28) else Color(250, 214, 190) to Color(160, 190, 230)
			g.paint = GradientPaint(0f, 0f, a, 0f, height.toFloat(), b)
			g.fillRect(0, 0, width, height)
			if (textured) repeat(220) {
				g.color = if (dark) Color(30 + random.nextInt(30), 28 + random.nextInt(25), 28 + random.nextInt(25)) else Color(200 + random.nextInt(50), 190 + random.nextInt(40), 180 + random.nextInt(60))
				g.stroke = BasicStroke(width * (0.002f + random.nextFloat() * 0.008f))
				val x = random.nextInt(width)
				val y = random.nextInt(height)
				g.drawLine(x, y, x + random.nextInt(-width / 4, width / 4), y + random.nextInt(-width / 4, width / 4))
			}
		}

		fun text(value: String, x: Int, y: Int, color: Color = ink, size: Float = 0.045f): PixelRect {
			val h = u(size)
			val step = h * 11 / 20
			g.color = color
			value.forEachIndexed { i, c -> if (c != ' ') g.fillRect(x + i * step, y + h / 4, (step * 2) / 5, h / 2) }
			val box = PixelRect.within(ImageSize(width, height), x, y, minOf(width, x + value.length * step), y + h)!!
			texts += Triple(value, box, 0)
			return box
		}

		fun bubble(lines: List<String>, y: Int, mine: Boolean = false, color: Color = if (dark) Color(36, 38, 44, 235) else Color(255, 255, 255, 235), x: Int = u(0.135f)): PixelRect {
			val step = u(0.045f) * 11 / 20
			val w = lines.maxOf { it.length } * step + u(0.055f)
			val h = lines.size * u(0.058f) + u(0.035f)
			val left = if (mine) width - u(0.03f) - w else x
			g.color = color
			g.fill(RoundRectangle2D.Float(left.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), u(0.08f).toFloat(), u(0.08f).toFloat()))
			lines.forEachIndexed { i, line -> text(line, left + u(0.027f), y + u(0.022f) + i * u(0.058f)) }
			return PixelRect.within(ImageSize(width, height), left, y, left + w, y + h)!!
		}

		fun avatar(cx: Int, cy: Int, r: Int) {
			// A texture, because a clip would leave a rim that is not anti-aliased, as no phone draws it.
			val photo = BufferedImage(2 * r, 2 * r, BufferedImage.TYPE_INT_RGB)
			val base = Color(80 + random.nextInt(140), 70 + random.nextInt(140), 70 + random.nextInt(140))
			photo.createGraphics().apply {
				color = base
				fillRect(0, 0, 2 * r, 2 * r)
				color = base.darker().darker()
				fillOval(r / 2, r / 3, r, r * 11 / 10)
				color = base.brighter()
				fillOval(r * 3 / 10, r * 4 / 3, r * 7 / 5, r)
			}
			g.paint = TexturePaint(photo, Rectangle2D.Float((cx - r).toFloat(), (cy - r).toFloat(), 2f * r, 2f * r))
			g.fill(Ellipse2D.Float((cx - r).toFloat(), (cy - r).toFloat(), r * 2f, r * 2f))
			avatars += PixelRect.within(ImageSize(width, height), cx - r, cy - r, cx + r, cy + r)!!
		}

		fun emoji(x: Int, y: Int, size: Int) {
			g.color = Color(255, 204, 60)
			g.fillOval(x, y, size, size)
			g.color = Color(120, 70, 10)
			g.fillOval(x + size / 4, y + size / 3, size / 8, size / 8)
			g.fillOval(x + size * 5 / 8, y + size / 3, size / 8, size / 8)
		}

		fun composer() {
			val y = height - u(0.2f)
			for (i in 0..3) {
				g.color = Color(200, 200, 195)
				g.fillOval(u(0.035f) + i * u(0.112f), y, u(0.06f), u(0.06f))
			}
			g.color = if (dark) Color(34, 40, 51) else Color(240, 240, 244)
			g.fillRoundRect(u(0.48f), y - u(0.02f), u(0.38f), u(0.1f), u(0.1f), u(0.1f))
			text("Aa", u(0.52f), y)
		}

		fun pixels(): IntArray = image.getRGB(0, 0, width, height, null, 0, width)

		fun lines(): List<ChatLine> {
			val px = pixels()
			val read = texts.map { (value, box, _) ->
				val colors = HashMap<Int, IntArray>()
				for (y in box.top until box.bottom step 2) for (x in box.left until box.right step 2) {
					val p = px[y * width + x]
					val sum = colors.getOrPut((p shr 20 and 15 shl 8) or (p shr 12 and 15 shl 4) or (p shr 4 and 15)) { IntArray(4) }
					sum[0]++; sum[1] += p shr 16 and 255; sum[2] += p shr 8 and 255; sum[3] += p and 255
				}
				val s = colors.values.maxBy { it[0] }
				ChatLine(value, box, OpaqueColor((255 shl 24) or (s[1] / s[0] shl 16) or (s[2] / s[0] shl 8) or s[3] / s[0]))
			}
			if (!BubbleLocator.hasWallpaper(px, width, height)) return read
			return read.zip(BubbleLocator.grounds(px, width, height, read)) { line, ground -> line.copy(ground = ground) }
		}

		fun kind(): ScreenKind {
			val px = pixels()
			val size = ImageSize(width, height)
			val avatars = if (BubbleLocator.hasWallpaper(px, width, height)) RimLocator.find(px, width, height) else emptyList()
			return ScreenClassifier.classify(lines(), size, OpaqueColor(Pixels.pageColor(px)), MediaLocator.find(px, width, height), avatars = avatars)
		}
	}

	/** Incoming only: two people with long nicknames, a standalone emoji, replies with quotes, receipts, and a composer. */
	private fun group(width: Int, height: Int, seed: Int, dark: Boolean, textured: Boolean): Screen = Screen(width, height, seed, dark).apply {
		wallpaper(textured)
		avatar(u(0.175f), u(0.166f), u(0.047f))
		text("Weekend w gorach", u(0.24f), u(0.12f))
		val r = u(0.036f)
		val cx = u(0.066f)
		fun name(value: String, y: Float) = text(value, u(0.17f), u(y), size = 0.036f)
		fun said(lines: List<String>, y: Float) = bubble(lines, u(y)).also { avatar(cx, it.bottom - r, r) }
		name("kot", 0.3f)
		said(listOf("Kiedy nastepny wyjazd?"), 0.345f)
		name("ten co zawsze gubi mape i klucze", 0.48f)
		bubble(listOf("Hej wszystkim"), u(0.525f))
		said(listOf("Gdzie jest film"), 0.63f)
		name("ten co zawsze gubi mape i klucze", 0.77f)
		emoji(u(0.175f), u(0.83f), u(0.13f))
		avatar(cx, u(0.95f), r)
		avatar(u(0.925f), u(1.0f), u(0.021f))
		text("ten co zawsze gubi mape i klucze replied", u(0.2f), u(1.1f), size = 0.034f)
		text("to kot", u(0.2f), u(1.14f), size = 0.034f)
		bubble(listOf("Kiedy nastepny wyjazd?"), u(1.19f), color = if (dark) Color(25, 27, 33) else Color(225, 225, 230))
		said(listOf("Giewont"), 1.285f)
		avatar(u(0.925f), u(1.42f), u(0.021f))
		text("kot odpowiedziała użytkownikowi ten co", u(0.2f), u(1.48f), size = 0.034f)
		text("zawsze gubi mape i klucze", u(0.2f), u(1.52f), size = 0.034f)
		bubble(listOf("Giewont"), u(1.57f), color = if (dark) Color(25, 27, 33) else Color(225, 225, 230))
		said(listOf("Obojetnie ale nie", "kazdy ma buty"), 1.665f)
		for (i in 0..3) avatar(u(0.925f) - i * u(0.05f), u(1.88f), u(0.021f))
		composer()
	}

	// Seeds 45 to 54, not used while the rules were made: 1416 of 1440 avatars, 0 extra, 120 of 120 chats read exactly.
	private val expected = listOf(
		TranscriptItem.Message(Side.THEM, "Kiedy nastepny wyjazd?", 0),
		TranscriptItem.Message(Side.THEM, "Hej wszystkim", 1),
		TranscriptItem.Message(Side.THEM, "Gdzie jest film", 1),
		TranscriptItem.Message(Side.THEM, "Giewont", 1),
		TranscriptItem.Message(Side.THEM, "Obojetnie ale nie kazdy ma buty", 0),
	)

	private fun all(action: (String, Screen) -> Unit) {
		for ((width, height) in listOf(465 to 1006, 1080 to 2400, 1440 to 3120)) for (seed in 1..4) for (dark in listOf(true, false)) for (textured in listOf(true, false)) {
			action("$width seed $seed dark $dark textured $textured", group(width, height, seed, dark, textured))
		}
	}

	@Test
	fun `avatars over a wallpaper are covered and little else is`() {
		var total = 0
		var missed = 0
		var extra = 0
		var screens = 0
		val notes = mutableListOf<String>()
		all { name, screen ->
			screens++
			val found = RimLocator.find(screen.pixels(), screen.width, screen.height)
			for (avatar in screen.avatars) {
				total++
				if (found.none { covers(it, avatar) }) {
					missed++
					notes += "$name missed $avatar"
				}
			}
			for (rect in found) if (screen.avatars.none { overlap(rect, it) > 0.2f }) {
				extra++
				notes += "$name extra $rect"
			}
		}
		val summary = "$total avatars on $screens screens, $missed missed, $extra extra\n${notes.joinToString("\n")}"
		assertTrue(missed <= total * 0.03, summary)
		assertTrue(extra <= screens * 0.1, summary)
	}

	@Test
	fun `a themed group chat is a chat and reads to its messages`() {
		val wrong = mutableListOf<String>()
		var screens = 0
		all { name, screen ->
			screens++
			val kind = screen.kind()
			val read = ChatReader.read(screen.lines(), ImageSize(screen.width, screen.height)).items
			assertEquals(ScreenKind.CHAT, kind, name)
			if (read != expected) wrong += "$name $kind ${(read - expected.toSet()).joinToString()} lacks ${(expected - read.toSet()).joinToString()}"
		}
		assertTrue(wrong.size <= screens * 0.03, "${wrong.size} of $screens\n${wrong.joinToString("\n")}")
	}

	@Test
	fun `a themed chat with two sides and no names is a chat`() {
		for (dark in listOf(true, false)) for (textured in listOf(true, false)) {
			val screen = Screen(1080, 2400, 3, dark).apply {
				wallpaper(textured)
				bubble(listOf("Czesc"), u(0.4f))
				bubble(listOf("Hej co tam"), u(0.55f), mine = true, color = Color(0, 90, 200))
				bubble(listOf("Idziemy dzis", "na spacer"), u(0.7f))
				composer()
			}
			assertEquals(ScreenKind.CHAT, screen.kind(), "$dark $textured" + screen.lines().joinToString { "\n" + it.text + " " + it.box + " " + it.ground })
			assertEquals(
				listOf(Side.THEM to "Czesc", Side.ME to "Hej co tam", Side.THEM to "Idziemy dzis na spacer"),
				ChatReader.read(screen.lines(), ImageSize(1080, 2400)).items.map { (it as TranscriptItem.Message).side to it.text },
			)
		}
	}

	@Test
	fun `notifications, lists, and plain photos over a wallpaper are not chats and hold few circles`() {
		val screens = listOf(465 to 1006, 1080 to 2400).flatMap { (w, h) -> (1..5).flatMap { seed -> listOf(true, false).flatMap { dark ->
			val notifications = Screen(w, h, seed, dark).apply {
				wallpaper(true)
				for (i in 0..4) {
					g.color = if (dark) Color(40, 42, 48) else Color(250, 250, 250)
					val y = u(0.5f + i * 0.28f)
					g.fillRoundRect(u(0.03f), y, u(0.94f), u(0.24f), u(0.06f), u(0.06f))
					text("Poczta", u(0.2f), y + u(0.04f))
					text("Nowa wiadomosc od sklepu", u(0.2f), y + u(0.12f))
				}
			}
			val contacts = Screen(w, h, seed, dark).apply {
				wallpaper(false)
				for (i in 0..7) {
					text("Osoba numer $i", u(0.2f), u(0.3f + i * 0.2f))
					text("ostatnio wczoraj", u(0.2f), u(0.36f + i * 0.2f), size = 0.034f)
				}
			}
			val photo = Screen(w, h, seed, dark).apply { wallpaper(true) }
			listOf("notifications" to notifications, "contacts" to contacts, "photo" to photo).map { (n, s) -> "$n $w $seed $dark" to s }
		} } }
		for ((name, screen) in screens) assertTrue(screen.kind() != ScreenKind.CHAT, name)
		val circles = screens.map { (name, screen) -> name to RimLocator.find(screen.pixels(), screen.width, screen.height) }.filter { it.second.isNotEmpty() }
		assertTrue(circles.sumOf { it.second.size } <= screens.size / 10, "$circles")
	}

	@Test
	fun `an ordinary message that mentions a reply stays a message`() {
		val screen = Screen(1080, 2400, 2, true).apply {
			wallpaper(true)
			bubble(listOf("Ola replied to me"), u(0.4f))
			bubble(listOf("nie odpowiedziala"), u(0.55f), mine = true)
			bubble(listOf("ok"), u(0.7f))
		}
		assertEquals(3, ChatReader.read(screen.lines(), ImageSize(1080, 2400)).items.size)
	}

	@Test
	fun `a flat chat with a large picture has no wallpaper`() {
		val screen = Screen(1080, 2400, 4, true).apply {
			g.color = Color.BLACK
			g.fillRect(0, 0, width, height)
			g.paint = GradientPaint(0f, 0f, Color.RED, 0f, height.toFloat(), Color.CYAN)
			g.fillRect(u(0.13f), u(0.3f), u(0.8f), u(1.4f))
			bubble(listOf("Czesc"), u(1.75f))
		}
		assertTrue(screen.lines().all { it.ground == LineGround.Unknown })
	}

	@Test
	fun `three messages in a row lose nothing to the words of a reply`() {
		val screen = Screen(1080, 2400, 2, true).apply {
			wallpaper(true)
			bubble(listOf("Ola replied to me"), u(0.5f))
			bubble(listOf("I sent the payment"), u(0.64f), color = Color(30, 32, 38))
			bubble(listOf("It was returned"), u(0.755f))
		}
		assertEquals(3, ChatReader.read(screen.lines(), ImageSize(1080, 2400)).items.size)
	}

	@Test
	fun `a single incoming bubble among outgoing ones is kept`() {
		for (seed in 1..6) {
			val screen = Screen(1080, 2400, seed, true).apply {
				wallpaper(true)
				bubble(listOf("Gdzie jestes"), u(0.5f))
				bubble(listOf("Juz jade"), u(0.7f), mine = true, color = Color(0, 90, 200))
				bubble(listOf("Bede za chwile"), u(0.9f), mine = true, color = Color(0, 90, 200))
			}
			val items = ChatReader.read(screen.lines(), ImageSize(1080, 2400)).items.map { (it as TranscriptItem.Message).side to it.text }
			assertEquals(listOf(Side.THEM to "Gdzie jestes", Side.ME to "Juz jade", Side.ME to "Bede za chwile"), items, "$seed")
		}
	}

	@Test
	fun `a long capture is searched to its end and an interrupted search stops`() {
		val screen = Screen(540, 4000, 1, true).apply {
			wallpaper(true)
			for (y in 300..3700 step 170) avatar(u(0.066f), y, u(0.036f))
		}
		val px = screen.pixels()
		val found = RimLocator.find(px, 540, 4000)
		val missed = screen.avatars.filter { avatar -> found.none { covers(it, avatar) } }
		assertTrue(missed.size <= 1, "$missed")
		Thread.currentThread().interrupt()
		assertThrows(InterruptedException::class.java) { RimLocator.find(px, 540, 4000) }
		Thread.interrupted()
	}

	@Test
	fun `a flat page has no wallpaper`() {
		val screen = Screen(1080, 2400, 1, true).apply {
			g.color = Color.BLACK
			g.fillRect(0, 0, width, height)
			bubble(listOf("Czesc"), u(0.4f))
		}
		assertTrue(screen.lines().all { it.ground == LineGround.Unknown })
	}

	private fun covers(found: PixelRect, avatar: PixelRect): Boolean = overlap(avatar, found) >= 0.9f && found.width <= avatar.width * 1.3f

	/** The share of [a] inside [b]. */
	private fun overlap(a: PixelRect, b: PixelRect): Float {
		val w = minOf(a.right, b.right) - maxOf(a.left, b.left)
		val h = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
		return if (w <= 0 || h <= 0) 0f else w.toFloat() * h / (a.width * a.height)
	}
}
