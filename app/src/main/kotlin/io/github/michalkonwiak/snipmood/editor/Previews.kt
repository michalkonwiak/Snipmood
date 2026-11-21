package io.github.michalkonwiak.snipmood.editor

import android.graphics.Bitmap
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.RenderTarget
import io.github.michalkonwiak.snipmood.core.planRender
import io.github.michalkonwiak.snipmood.render.RenderExecutor

class Previews private constructor(val base: Bitmap, val rendered: Bitmap) {
	fun rerender(document: EditDocument): Previews = render(base, document)

	companion object {
		fun render(base: Bitmap, document: EditDocument): Previews {
			val plan = planRender(document, RenderTarget.Preview(ImageSize(base.width, base.height), template = false))
			return Previews(base, RenderExecutor.execute(plan, base))
		}
	}
}
