package io.github.michalkonwiak.snipmood.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import io.github.michalkonwiak.snipmood.core.Background
import io.github.michalkonwiak.snipmood.core.CaptionBox
import io.github.michalkonwiak.snipmood.core.Composition
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.QuarterTurn
import io.github.michalkonwiak.snipmood.core.RenderPlan
import io.github.michalkonwiak.snipmood.core.contentSize
import java.io.OutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

public object RenderExecutor {
	public fun execute(plan: RenderPlan, input: Bitmap, captionTypeface: Typeface = Typeface.DEFAULT): Bitmap {
		require(ImageSize(input.width, input.height) == plan.inputSize) {
			"input is ${input.width}x${input.height}, plan expects ${plan.inputSize}"
		}
		val working = input.copy(Bitmap.Config.ARGB_8888, true)
		val fill = Paint().apply {
			isAntiAlias = false
			isDither = false
			style = Paint.Style.FILL
		}
		val workingCanvas = Canvas(working)
		for (redaction in plan.redactions) {
			fill.color = redaction.color.argb
			val r = redaction.rect
			workingCanvas.drawRect(Rect(r.left, r.top, r.right, r.bottom), fill)
		}
		val output = Bitmap.createBitmap(plan.outputSize.width, plan.outputSize.height, Bitmap.Config.ARGB_8888)
		val canvas = Canvas(output)
		val composition = plan.composition
		if (composition == null) {
			canvas.drawBitmap(working, cropAndRotate(plan), Paint())
		} else {
			compose(canvas, composition, plan, working, captionTypeface)
		}
		working.recycle()
		return output
	}

	private fun compose(canvas: Canvas, composition: Composition, plan: RenderPlan, working: Bitmap, captionTypeface: Typeface) {
		val size = composition.canvas
		drawBackground(canvas, composition.background, size)
		val p = composition.placement
		val placement = RectF(p.left, p.top, p.right, p.bottom)
		val radius = composition.cornerRadius
		if (composition.shadow) {
			val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
				color = 0xFF000000.toInt()
				setShadowLayer(size.width * 0.025f, 0f, size.width * 0.01f, 0x66000000)
			}
			canvas.drawRoundRect(placement, radius, radius, shadow)
		}
		val clip = Path().apply { addRoundRect(placement, radius, radius, Path.Direction.CW) }
		canvas.save()
		canvas.clipPath(clip)
		val matrix = cropAndRotate(plan)
		val content = contentSize(plan.inputSize, plan.crop, plan.rotation)
		matrix.postScale(placement.width() / content.width, placement.height() / content.height)
		matrix.postTranslate(placement.left, placement.top)
		canvas.drawBitmap(working, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
		canvas.restore()
		composition.caption?.let { drawCaption(canvas, it, captionTypeface) }
	}

	private fun drawCaption(canvas: Canvas, caption: CaptionBox, typeface: Typeface) {
		val area = caption.area
		val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
			color = caption.color.argb
			textSize = caption.textSize
			this.typeface = typeface
		}
		val width = area.width.toInt().coerceAtLeast(1)
		val text = StaticLayout.Builder.obtain(caption.text, 0, caption.text.length, paint, width)
			.setAlignment(Layout.Alignment.ALIGN_CENTER)
			.setMaxLines(MAX_CAPTION_LINES)
			.setEllipsize(TextUtils.TruncateAt.END)
			.build()
		canvas.save()
		canvas.clipRect(area.left, area.top, area.right, area.bottom)
		canvas.translate(area.left, area.top + (area.height - text.height) / 2f)
		text.draw(canvas)
		canvas.restore()
	}

	private const val MAX_CAPTION_LINES = 3

	private fun drawBackground(canvas: Canvas, background: Background, size: ImageSize) {
		when (background) {
			is Background.Solid -> canvas.drawColor(background.color.argb)
			is Background.LinearGradient -> {
				val angle = Math.toRadians(background.angleDegrees.toDouble())
				val dx = cos(angle).toFloat()
				val dy = sin(angle).toFloat()
				val half = (abs(dx) * size.width + abs(dy) * size.height) / 2f
				val cx = size.width / 2f
				val cy = size.height / 2f
				val paint = Paint().apply {
					shader = LinearGradient(
						cx - dx * half, cy - dy * half, cx + dx * half, cy + dy * half,
						background.start.argb, background.end.argb, Shader.TileMode.CLAMP,
					)
				}
				canvas.drawRect(0f, 0f, size.width.toFloat(), size.height.toFloat(), paint)
			}
		}
	}

	private fun cropAndRotate(plan: RenderPlan): Matrix {
		val crop = plan.crop
		val matrix = Matrix()
		matrix.setTranslate(-crop.left.toFloat(), -crop.top.toFloat())
		when (plan.rotation) {
			QuarterTurn.R0 -> Unit
			QuarterTurn.R90 -> {
				matrix.postRotate(90f)
				matrix.postTranslate(crop.height.toFloat(), 0f)
			}
			QuarterTurn.R180 -> {
				matrix.postRotate(180f)
				matrix.postTranslate(crop.width.toFloat(), crop.height.toFloat())
			}
			QuarterTurn.R270 -> {
				matrix.postRotate(270f)
				matrix.postTranslate(0f, crop.width.toFloat())
			}
		}
		return matrix
	}
}

public object PngEncoder {
	public fun encode(bitmap: Bitmap, output: OutputStream) {
		check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) { "PNG encoding failed" }
	}
}
