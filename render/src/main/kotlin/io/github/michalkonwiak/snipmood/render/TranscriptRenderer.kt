package io.github.michalkonwiak.snipmood.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import io.github.michalkonwiak.snipmood.core.Side
import io.github.michalkonwiak.snipmood.core.Transcript
import io.github.michalkonwiak.snipmood.core.TranscriptItem
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** How a rebuilt chat looks. Names are what the user chose; the screenshot's names are never used. */
public data class RebuildOptions(
	/** The word for an anonymous speaker in the user's language: "Person" gives "Person A", "Person B", and so on. */
	public val person: String = "Person",
	public val themName: String = "$person A",
	/** Names for the other speakers of a group chat, by speaker index. Missing or blank entries use a default. */
	public val speakerNames: List<String> = emptyList(),
	public val showSeparators: Boolean = false,
	public val showAvatars: Boolean = true,
	public val dark: Boolean = false,
) {
	/** The name shown for a speaker: the user's choice, or "Person A", "Person B", and so on. */
	public fun nameOf(speaker: Int): String =
		speakerNames.getOrNull(speaker)?.takeIf { it.isNotBlank() } ?: if (speaker == 0) themName else "$person ${'A' + speaker % 26}"
}

/** Where one item ended up, for tests and for the review screen. */
public data class PlacedItem(public val item: TranscriptItem, public val bubble: RectF, public val text: RectF)

public class RenderedTranscript(public val bitmap: Bitmap, public val placed: List<PlacedItem>)

/**
 * Draws a [Transcript] as a neutral chat image in Snipmood's own style (ADR-0007). It reads only the transcript, so
 * nothing of the original screenshot can reach the output. The style copies no chat app: monochrome bubbles, the
 * app's font, and a plain background.
 */
public object TranscriptRenderer {
	public const val WIDTH: Int = 1080
	public const val MAX_HEIGHT: Int = 20_000

	private const val PADDING = 56f
	private const val TEXT_SIZE = 40f
	private const val SMALL_TEXT = 30f
	private const val BUBBLE_PAD_X = 34f
	private const val BUBBLE_PAD_Y = 24f
	private const val RADIUS = 34f
	private const val GAP_SAME = 12f
	private const val GAP_CHANGE = 36f
	private const val AVATAR = 72f
	private const val MAX_BUBBLE = 0.7f

	private class Palette(val background: Int, val them: Int, val themBorder: Int, val themText: Int, val me: Int, val meText: Int, val muted: Int)

	private val LIGHT = Palette(0xFFF4F4F2.toInt(), 0xFFFFFFFF.toInt(), 0xFFD6D6D2.toInt(), 0xFF151515.toInt(), 0xFF1C1C1C.toInt(), 0xFFFFFFFF.toInt(), 0xFF6E6E6A.toInt())
	private val DARK = Palette(0xFF0F0F10.toInt(), 0xFF202022.toInt(), 0xFF34343A.toInt(), 0xFFF2F2F2.toInt(), 0xFFF2F2F2.toInt(), 0xFF111111.toInt(), 0xFF9A9A9E.toInt())

	public fun render(transcript: Transcript, options: RebuildOptions, typeface: Typeface): RenderedTranscript {
		val palette = if (options.dark) DARK else LIGHT
		val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textSize = TEXT_SIZE }
		val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textSize = SMALL_TEXT; color = palette.muted }
		val items = transcript.items.filter { options.showSeparators || it !is TranscriptItem.Separator }
		val indent = if (options.showAvatars) AVATAR + 20f else 0f
		val maxText = (WIDTH * MAX_BUBBLE - 2 * BUBBLE_PAD_X).toInt()

		// Measure first, so the bitmap is exactly as tall as the conversation.
		class Planned(val item: TranscriptItem, val layout: StaticLayout, val label: Boolean, val top: Float)
		val planned = mutableListOf<Planned>()
		var y = PADDING
		var previousSide: Side? = null
		var previousSpeaker = -1
		for (item in items) {
			when (item) {
				is TranscriptItem.Separator -> {
					y += if (planned.isEmpty()) 0f else GAP_CHANGE
					val layout = layout(item.text, small, WIDTH - 2 * PADDING.toInt(), Layout.Alignment.ALIGN_CENTER)
					planned += Planned(item, layout, false, y)
					y += layout.height
					previousSide = null
					previousSpeaker = -1
				}
				is TranscriptItem.Message -> {
					val newRun = item.side != previousSide || (item.side == Side.THEM && item.speaker != previousSpeaker)
					y += if (planned.isEmpty()) 0f else if (newRun) GAP_CHANGE else GAP_SAME
					val label = newRun && item.side == Side.THEM
					if (label) y += small.fontSpacing + 6f
					val layout = layout(item.text, body, maxText - if (item.side == Side.THEM) indent.toInt() else 0, Layout.Alignment.ALIGN_NORMAL)
					planned += Planned(item, layout, label, y)
					y += layout.height + 2 * BUBBLE_PAD_Y
					previousSide = item.side
					previousSpeaker = item.speaker
				}
			}
		}
		val height = min(MAX_HEIGHT, max(ceil(y + PADDING).toInt(), 480))
		val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(bitmap)
		canvas.drawColor(palette.background)
		val fill = Paint(Paint.ANTI_ALIAS_FLAG)
		val placed = mutableListOf<PlacedItem>()
		for ((index, p) in planned.withIndex()) {
			if (p.top + p.layout.height > height - PADDING) break
			when (val item = p.item) {
				is TranscriptItem.Separator -> {
					val text = RectF(PADDING, p.top, WIDTH - PADDING, p.top + p.layout.height)
					draw(canvas, p.layout, text.left, text.top)
					placed += PlacedItem(item, text, text)
				}
				is TranscriptItem.Message -> {
					val textWidth = lineWidth(p.layout)
					val bubbleWidth = textWidth + 2 * BUBBLE_PAD_X
					val left = if (item.side == Side.ME) WIDTH - PADDING - bubbleWidth else PADDING + indent
					val bubble = RectF(left, p.top, left + bubbleWidth, p.top + p.layout.height + 2 * BUBBLE_PAD_Y)
					if (p.label) canvas.drawText(options.nameOf(item.speaker), PADDING + indent + 4f, p.top - 10f, small)
					if (item.side == Side.THEM) {
						fill.color = palette.themBorder
						canvas.drawRoundRect(bubble.left - 2, bubble.top - 2, bubble.right + 2, bubble.bottom + 2, RADIUS + 2, RADIUS + 2, fill)
						fill.color = palette.them
					} else {
						fill.color = palette.me
					}
					canvas.drawRoundRect(bubble, RADIUS, RADIUS, fill)
					body.color = if (item.side == Side.ME) palette.meText else palette.themText
					val text = RectF(bubble.left + BUBBLE_PAD_X, bubble.top + BUBBLE_PAD_Y, bubble.left + BUBBLE_PAD_X + textWidth, bubble.bottom - BUBBLE_PAD_Y)
					draw(canvas, p.layout, text.left, text.top)
					val lastOfRun = planned.getOrNull(index + 1)?.item.let { it !is TranscriptItem.Message || it.side != item.side || it.speaker != item.speaker }
					if (options.showAvatars && item.side == Side.THEM && lastOfRun) avatar(canvas, options.nameOf(item.speaker), bubble.bottom, palette, typeface)
					placed += PlacedItem(item, bubble, text)
				}
			}
		}
		return RenderedTranscript(bitmap, placed)
	}

	private fun layout(text: String, paint: TextPaint, width: Int, alignment: Layout.Alignment): StaticLayout =
		StaticLayout.Builder.obtain(text, 0, text.length, paint, max(1, width)).setAlignment(alignment).setLineSpacing(0f, 1.1f).setIncludePad(false).build()

	private fun lineWidth(layout: StaticLayout): Float = (0 until layout.lineCount).maxOf { layout.getLineWidth(it) }.let { ceil(it) }

	private fun draw(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
		canvas.save()
		canvas.translate(x, y)
		layout.draw(canvas)
		canvas.restore()
	}

	/** A plain circle with an initial of the chosen name, at the bottom of the run. */
	private fun avatar(canvas: Canvas, name: String, bottom: Float, palette: Palette, typeface: Typeface) {
		val cx = PADDING + AVATAR / 2
		val cy = bottom - AVATAR / 2
		canvas.drawCircle(cx, cy, AVATAR / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.themBorder })
		// "Person A" shows "A": the last word is the part that tells speakers apart.
		val letter = name.trim().split(Regex("\\s+")).lastOrNull()?.firstOrNull()?.uppercase() ?: "?"
		val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textSize = 34f; color = palette.themText; textAlign = Paint.Align.CENTER }
		canvas.drawText(letter, cx, cy - (paint.descent() + paint.ascent()) / 2, paint)
	}
}
