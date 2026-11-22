package io.github.michalkonwiak.snipmood.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import io.github.michalkonwiak.snipmood.core.TextBlock
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Where each block landed, for tests and the review screen. */
public class RenderedText(public val bitmap: Bitmap, public val blocks: List<RectF>)

/**
 * Draws text blocks as a neutral card (ADR-0008): headings larger, paragraphs wrapped, in reading order, in
 * Snipmood's own style. It reads only the blocks, so nothing of the source app's design reaches the card.
 */
public object TextCardRenderer {
	public const val WIDTH: Int = 1080
	public const val MAX_HEIGHT: Int = 20_000
	private const val MARGIN = 56f
	private const val PAD = 48f
	private const val RADIUS = 40f
	private const val BODY = 40f
	private const val HEADING = 56f
	private const val GAP = 28f

	public fun render(blocks: List<TextBlock>, options: RebuildOptions, typeface: Typeface): RenderedText {
		val page = if (options.dark) 0xFF0F0F10.toInt() else 0xFFF4F4F2.toInt()
		val card = if (options.dark) 0xFF1C1C1E.toInt() else 0xFFFFFFFF.toInt()
		val ink = if (options.dark) 0xFFF2F2F2.toInt() else 0xFF151515.toInt()
		val border = if (options.dark) 0xFF34343A.toInt() else 0xFFD6D6D2.toInt()
		val inner = (WIDTH - 2 * MARGIN - 2 * PAD).toInt()
		val layouts = blocks.filter { it.text.isNotBlank() }.map { block ->
			val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textSize = if (block.heading) HEADING else BODY; color = ink }
			StaticLayout.Builder.obtain(block.text, 0, block.text.length, paint, inner).setAlignment(Layout.Alignment.ALIGN_NORMAL)
				.setLineSpacing(0f, if (block.heading) 1.05f else 1.2f).setIncludePad(false).build()
		}
		val contentHeight = layouts.sumOf { it.height.toDouble() }.toFloat() + GAP * max(0, layouts.size - 1)
		val cardBottom = MARGIN + PAD + contentHeight + PAD
		val height = min(MAX_HEIGHT, max(ceil(cardBottom + MARGIN).toInt(), 400))
		val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(bitmap)
		canvas.drawColor(page)
		val fill = Paint(Paint.ANTI_ALIAS_FLAG)
		fill.color = border
		canvas.drawRoundRect(MARGIN - 2, MARGIN - 2, WIDTH - MARGIN + 2, min(cardBottom, height - MARGIN) + 2, RADIUS + 2, RADIUS + 2, fill)
		fill.color = card
		canvas.drawRoundRect(MARGIN, MARGIN, WIDTH - MARGIN, min(cardBottom, height - MARGIN), RADIUS, RADIUS, fill)
		val placed = mutableListOf<RectF>()
		var y = MARGIN + PAD
		for (layout in layouts) {
			if (y + layout.height > height - MARGIN - PAD) break
			canvas.save()
			canvas.translate(MARGIN + PAD, y)
			layout.draw(canvas)
			canvas.restore()
			val width = (0 until layout.lineCount).maxOf { layout.getLineWidth(it) }
			placed += RectF(MARGIN + PAD, y, MARGIN + PAD + width, y + layout.height)
			y += layout.height + GAP
		}
		return RenderedText(bitmap, placed)
	}
}
