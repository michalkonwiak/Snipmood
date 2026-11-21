package io.github.michalkonwiak.snipmood.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import io.github.michalkonwiak.snipmood.core.ImageSize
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
		val crop = Rect(plan.crop.left, plan.crop.top, plan.crop.right, plan.crop.bottom)
		val destination = Rect(0, 0, plan.outputSize.width, plan.outputSize.height)
		Canvas(output).drawBitmap(working, crop, destination, Paint(Paint.FILTER_BITMAP_FLAG))
		working.recycle()
		return output
	}
}

public object PngEncoder {
	public fun encode(bitmap: Bitmap, output: OutputStream) {
		check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) { "PNG encoding failed" }
	}
}
