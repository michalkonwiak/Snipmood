package io.github.michalkonwiak.snipmood.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import io.github.michalkonwiak.snipmood.core.ExportLabel
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.LABEL_MAX_LINES
import io.github.michalkonwiak.snipmood.core.LabelStrip
import io.github.michalkonwiak.snipmood.core.QuarterTurn
import io.github.michalkonwiak.snipmood.core.RenderPlan
import java.io.OutputStream

/** The wording of the strip under an export. */
public class LabelText(public val typeface: Typeface, private val text: (ExportLabel) -> String) {
	internal fun of(label: ExportLabel): String = text(label)
}

public object RenderExecutor {
	/**
	 * A plan with a strip needs [labels]. With [reuseInput] the covers are burned into [input] itself, which is then
	 * recycled: an export would otherwise hold three full-size images at once.
	 */
	public fun execute(plan: RenderPlan, input: Bitmap, labels: LabelText? = null, reuseInput: Boolean = false): Bitmap {
		require(ImageSize(input.width, input.height) == plan.inputSize) {
			"input is ${input.width}x${input.height}, plan expects ${plan.inputSize}"
		}
		val working = if (reuseInput && input.isMutable && input.config == Bitmap.Config.ARGB_8888) input else input.copy(Bitmap.Config.ARGB_8888, true)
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
		val matrix = cropAndRotate(plan)
		val strip = plan.strip
		if (strip != null) {
			canvas.drawColor(STRIP_COLOR)
			val content = Rect(strip.content.left, strip.content.top, strip.content.right, strip.content.bottom)
			// Only transparent pixels show it. The crop ends at the content, so the strip holds no pixel of the screenshot.
			canvas.drawRect(content, Paint().apply { color = Color.WHITE })
			canvas.save()
			canvas.clipRect(content)
			matrix.postTranslate(content.left.toFloat(), content.top.toFloat())
			canvas.drawBitmap(working, matrix, Paint())
			canvas.restore()
			drawLabel(canvas, strip, requireNotNull(labels) { "an export needs a label" })
		} else {
			canvas.drawBitmap(working, matrix, Paint())
		}
		working.recycle()
		return output
	}

	private fun drawLabel(canvas: Canvas, strip: LabelStrip, labels: LabelText) {
		val area = strip.area
		val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
			color = Color.WHITE
			textSize = strip.textSize
			typeface = labels.typeface
		}
		val text = labels.of(strip.label)
		val lines = StaticLayout.Builder.obtain(text, 0, text.length, paint, (area.width - 2 * strip.textSize).toInt())
			.setAlignment(Layout.Alignment.ALIGN_CENTER)
			.setMaxLines(LABEL_MAX_LINES)
			.build()
		canvas.save()
		canvas.clipRect(area.left, area.top, area.right, area.bottom)
		canvas.translate(area.left + strip.textSize, area.top + (area.height - lines.height) / 2f)
		lines.draw(canvas)
		canvas.restore()
	}

	private const val STRIP_COLOR = 0xFF1B1B2F.toInt()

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
