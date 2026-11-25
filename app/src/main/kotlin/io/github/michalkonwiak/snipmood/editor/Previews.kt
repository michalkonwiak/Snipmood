package io.github.michalkonwiak.snipmood.editor

import android.graphics.Bitmap
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.RenderTarget
import io.github.michalkonwiak.snipmood.core.planRender
import io.github.michalkonwiak.snipmood.render.RenderExecutor

/**
 * The editor preview: crop and rotation, without covers and without the label of an export. The editor canvas draws the covers live
 * on top (ADR-0009), so moving one never waits for a render.
 */
class Previews private constructor(val base: Bitmap, val rendered: Bitmap, val shown: EditDocument) {
	fun rerender(document: EditDocument): Previews = render(base, document)

	companion object {
		fun render(base: Bitmap, document: EditDocument): Previews =
			Previews(base, burned(base, document.withoutCovers()), document.withoutCovers())

		/** A preview with the covers burned in, for bitmaps shown outside the editor such as the resume thumbnail. */
		fun burned(base: Bitmap, document: EditDocument): Bitmap {
			val plan = planRender(document, RenderTarget.Preview(ImageSize(base.width, base.height)))
			return RenderExecutor.execute(plan, base)
		}
	}
}

/** The document as the editor preview renders it: everything except the covers, whose edits also move the revision. */
fun EditDocument.withoutCovers(): EditDocument = copy(redactions = emptyList(), revision = 0)
