package io.github.michalkonwiak.snipmood.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.QuarterTurn
import io.github.michalkonwiak.snipmood.core.RenderPlan
import java.io.OutputStream

public object RenderExecutor {
	public fun execute(plan: RenderPlan, input: Bitmap): Bitmap {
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
		Canvas(output).drawBitmap(working, cropAndRotate(plan), Paint())
		working.recycle()
		return output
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
