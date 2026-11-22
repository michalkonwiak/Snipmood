package io.github.michalkonwiak.snipmood.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Where the parts of a rebuilt post landed, for tests and the review screen. */
public class RenderedPost(public val bitmap: Bitmap, public val media: RectF, public val caption: RectF?)

/**
 * Draws a feed post as a neutral card (ADR-0007): an optional header with the chosen name and an initial, the media,
 * and the caption. The media crop is the only part of the source that reaches the card; everything around it is
 * drawn here in Snipmood's style.
 */
public object PostCardRenderer {
	public const val WIDTH: Int = 1080
	private const val MARGIN = 56f
	private const val CARD_PAD = 32f
	private const val RADIUS = 40f
	private const val MEDIA_RADIUS = 28f
	private const val AVATAR = 72f
	private const val TEXT_SIZE = 40f
	private const val MAX_MEDIA_HEIGHT = 1600f

	public fun render(media: Bitmap, caption: String, options: RebuildOptions, typeface: Typeface): RenderedPost {
		val dark = options.dark
		val page = if (dark) 0xFF0F0F10.toInt() else 0xFFF4F4F2.toInt()
		val card = if (dark) 0xFF1C1C1E.toInt() else 0xFFFFFFFF.toInt()
		val ink = if (dark) 0xFFF2F2F2.toInt() else 0xFF151515.toInt()
		val muted = if (dark) 0xFF34343A.toInt() else 0xFFD6D6D2.toInt()
		val inner = WIDTH - 2 * MARGIN - 2 * CARD_PAD
		val scale = min(inner / media.width, MAX_MEDIA_HEIGHT / media.height)
		val mediaW = media.width * scale
		val mediaH = media.height * scale
		val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textSize = TEXT_SIZE; color = ink }
		val text = caption.trim()
		val layout = text.takeIf { it.isNotEmpty() }?.let {
			StaticLayout.Builder.obtain(it, 0, it.length, body, inner.toInt()).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.15f).setIncludePad(false).build()
		}
		val header = if (options.showAvatars) AVATAR + 24f else 0f
		val cardTop = MARGIN
		val mediaTop = cardTop + CARD_PAD + header
		val captionTop = mediaTop + mediaH + CARD_PAD
		val cardBottom = (layout?.let { captionTop + it.height } ?: (mediaTop + mediaH)) + CARD_PAD
		val height = (cardBottom + MARGIN).roundToInt()
		val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(bitmap)
		canvas.drawColor(page)
		val fill = Paint(Paint.ANTI_ALIAS_FLAG)
		fill.color = muted
		canvas.drawRoundRect(MARGIN - 2, cardTop - 2, WIDTH - MARGIN + 2, cardBottom + 2, RADIUS + 2, RADIUS + 2, fill)
		fill.color = card
		canvas.drawRoundRect(MARGIN, cardTop, WIDTH - MARGIN, cardBottom, RADIUS, RADIUS, fill)
		if (options.showAvatars) {
			val cx = MARGIN + CARD_PAD + AVATAR / 2
			val cy = cardTop + CARD_PAD + AVATAR / 2
			fill.color = muted
			canvas.drawCircle(cx, cy, AVATAR / 2, fill)
			val initial = options.themName.trim().split(Regex("\\s+")).lastOrNull()?.firstOrNull()?.uppercase() ?: "?"
			val letter = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textSize = 34f; color = ink; textAlign = Paint.Align.CENTER }
			canvas.drawText(initial, cx, cy - (letter.descent() + letter.ascent()) / 2, letter)
			canvas.drawText(options.themName, cx + AVATAR / 2 + 20f, cy - (body.descent() + body.ascent()) / 2, body)
		}
		val left = (WIDTH - mediaW) / 2
		val mediaRect = RectF(left, mediaTop, left + mediaW, mediaTop + mediaH)
		canvas.save()
		canvas.clipPath(Path().apply { addRoundRect(mediaRect, MEDIA_RADIUS, MEDIA_RADIUS, Path.Direction.CW) })
		canvas.drawBitmap(media, Rect(0, 0, media.width, media.height), mediaRect, Paint(Paint.FILTER_BITMAP_FLAG))
		canvas.restore()
		val captionRect = layout?.let {
			canvas.save()
			canvas.translate(MARGIN + CARD_PAD, captionTop)
			it.draw(canvas)
			canvas.restore()
			RectF(MARGIN + CARD_PAD, captionTop, MARGIN + CARD_PAD + max(1f, (0 until it.lineCount).maxOf { i -> it.getLineWidth(i) }), captionTop + it.height)
		}
		return RenderedPost(bitmap, mediaRect, captionRect)
	}
}
