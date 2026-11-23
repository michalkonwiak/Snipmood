package io.github.michalkonwiak.snipmood.editor

import android.graphics.Bitmap
import android.graphics.Typeface
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.RenderTarget
import io.github.michalkonwiak.snipmood.core.planRender
import io.github.michalkonwiak.snipmood.render.RenderExecutor

/**
 * The editor preview: template, crop, rotation, and caption, without covers. The editor canvas draws the covers live
 * on top (ADR-0009), so moving one never waits for a render.
 */
class Previews private constructor(val base: Bitmap, val rendered: Bitmap, val shown: EditDocument, private val captionTypeface: Typeface) {
	fun rerender(document: EditDocument, template: Boolean): Previews = render(base, document, template, captionTypeface)

	companion object {
		fun render(base: Bitmap, document: EditDocument, template: Boolean, captionTypeface: Typeface = Typeface.DEFAULT): Previews =
			Previews(base, burned(base, document.withoutCovers(), template, captionTypeface), document.withoutCovers(), captionTypeface)

		/** A preview with the covers burned in, for bitmaps shown outside the editor such as the resume thumbnail. */
		fun burned(base: Bitmap, document: EditDocument, template: Boolean, captionTypeface: Typeface = Typeface.DEFAULT): Bitmap {
			val plan = planRender(document, RenderTarget.Preview(ImageSize(base.width, base.height), template))
			return RenderExecutor.execute(plan, base, captionTypeface)
		}
	}
}

/** The document as the editor preview renders it: everything except the covers, whose edits also move the revision. */
fun EditDocument.withoutCovers(): EditDocument = copy(redactions = emptyList(), revision = 0)
