package io.github.michalkonwiak.snipmood.render

import android.graphics.Typeface
import io.github.michalkonwiak.snipmood.core.ExportLabel

object TestLabels {
	val english = LabelText(Typeface.DEFAULT_BOLD) { if (it == ExportLabel.COPY) "Copy from Snipmood." else "Copy from Snipmood. Parts of the image were hidden." }
	val polish = LabelText(Typeface.DEFAULT_BOLD) { if (it == ExportLabel.COPY) "Kopia ze Snipmood." else "Kopia ze Snipmood. Część obrazu ukryto." }
}
