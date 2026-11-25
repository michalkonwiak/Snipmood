package io.github.michalkonwiak.snipmood.export

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.ExportLabel
import io.github.michalkonwiak.snipmood.render.LabelText
import io.github.michalkonwiak.snipmood.settings.Languages

/** The label of an export, in the language of the interface. */
fun labelText(context: Context): LabelText {
	val localized = Languages.wrap(context)
	val typeface = ResourcesCompat.getFont(context, R.font.atkinson_hyperlegible_bold) ?: Typeface.DEFAULT
	return LabelText(typeface) { label ->
		localized.getString(
			when (label) {
				ExportLabel.COPY -> R.string.export_label_copy
				ExportLabel.COPY_WITH_HIDDEN_PARTS -> R.string.export_label_hidden
			},
		)
	}
}
