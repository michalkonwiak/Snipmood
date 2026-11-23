package io.github.michalkonwiak.snipmood.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Snipmood's own icons, drawn for this app on a 24 unit grid with one stroke width. A filled part is a cover. */
internal object Icons {
	val Close = icon("M6 6 L18 18 M18 6 L6 18")
	val Back = icon("M20 12 H4 M10 6 L4 12 L10 18")
	val Next = icon("M9 5 L16 12 L9 19")
	val Previous = icon("M15 5 L8 12 L15 19")
	val Down = icon("M5 9 L12 16 L19 9")
	val Check = icon("M4.5 12.5 L9.5 17.5 L19.5 7")
	val Plus = icon("M12 5 V19 M5 12 H19")
	val Minus = icon("M5 12 H19")
	val Adjust = icon("M12 3 V21 M3 12 H21 M9.5 5.5 L12 3 L14.5 5.5 M9.5 18.5 L12 21 L14.5 18.5 M5.5 9.5 L3 12 L5.5 14.5 M18.5 9.5 L21 12 L18.5 14.5")
	val Up = icon("M5 15 L12 8 L19 15")
	val Undo = icon("M8 4 L4 8 L8 12 M4 8 H14 A5.5 5.5 0 0 1 14 19 H9")
	val Redo = icon("M16 4 L20 8 L16 12 M20 8 H10 A5.5 5.5 0 0 0 10 19 H15")
	val Trash = icon("M4 7 H20 M9.5 7 V4.5 H14.5 V7 M6 7 L7 20 H17 L18 7 M10 11 V16 M14 11 V16")
	val Rotate = icon("M20 4 V9 H15 M19.4 9 A8 8 0 1 0 20 13.5")
	val Crop = icon("M7 2 V17 H22 M2 7 H17 V22")
	val Cover = icon("M4 4 H20 V20 H4 Z M7 8 H12", fill = "M6.5 11 H17.5 V16.5 H6.5 Z")
	val Format = icon("M3.5 3.5 H12 V20.5 H3.5 Z M15.5 9 H21 V20.5 H15.5")
	val Background = icon("M4 4 H20 V20 H4 Z M4 16 L16 4 M9.5 20 L20 9.5", fill = null)
	val Frame = icon("M3.5 3.5 H20.5 V20.5 H3.5 Z M9.5 7.5 H14.5 A2 2 0 0 1 16.5 9.5 V14.5 A2 2 0 0 1 14.5 16.5 H9.5 A2 2 0 0 1 7.5 14.5 V9.5 A2 2 0 0 1 9.5 7.5 Z")
	val Caption = icon("M5 7.5 V5 H19 V7.5 M12 5 V19 M9 19 H15")
	val Find = icon("M4 9 V4 H9 M15 4 H20 V9 M20 15 V20 H15 M9 20 H4 V15", fill = "M8 10 H16 V14 H8 Z")
	val Redraw = icon("M4 5 H14 V11 H8 L4 14 Z M10 14.5 H16 L20 18 V9 H17")
	val Settings = icon("M4 7 H13 M19 7 H20 M4 17 H5 M11 17 H20 M16 4.5 A2.5 2.5 0 1 1 15.99 4.5 M8 14.5 A2.5 2.5 0 1 1 7.99 14.5")
	val Share = icon("M12 15 V3.5 M7.5 8 L12 3.5 L16.5 8 M5 12 V20.5 H19 V12")
	val Save = icon("M12 3.5 V15 M7.5 10.5 L12 15 L16.5 10.5 M5 16 V20.5 H19 V16")
	val File = icon("M6 3 H14 L19 8 V21 H6 Z M14 3 V8 H19")
	val Phone = icon("M7 2.5 H17 V21.5 H7 Z M10.5 18.5 H13.5")
	val Look = icon("M2.5 12 C6 5.5 18 5.5 21.5 12 C18 18.5 6 18.5 2.5 12 Z M12 9 A3 3 0 1 1 11.99 9")
	val Ask = icon("M3.5 4.5 H20.5 V16.5 H11 L6 20.5 V16.5 H3.5 Z M8 10.5 H8.01 M12 10.5 H12.01 M16 10.5 H16.01")
	val Person = icon("M12 4 A4 4 0 1 1 11.99 4 M4 20.5 C5 14 19 14 20 20.5")
	val Language = icon("M12 3 A9 9 0 1 1 11.99 3 M3.5 9 H20.5 M3.5 15 H20.5 M12 3 C7 8 7 16 12 21 C17 16 17 8 12 3")
	val Theme = icon("M12 3.5 A8.5 8.5 0 1 1 11.99 3.5", fill = "M12 3.5 A8.5 8.5 0 0 1 12 20.5 Z")
	val Info = icon("M12 3 A9 9 0 1 1 11.99 3 M12 11 V16.5 M12 7.5 H12.01")
	val Fit = icon("M9 4 V9 H4 M15 4 V9 H20 M9 20 V15 H4 M15 20 V15 H20")
	val Expand = icon("M14 4 H20 V10 M20 4 L13.5 10.5 M10 20 H4 V14 M4 20 L10.5 13.5")
	val AddAbove = icon("M4 13 H20 V20 H4 Z M12 3 V9 M9 6 H15")
	val AddBelow = icon("M4 4 H20 V11 H4 Z M12 15 V21 M9 18 H15")
	val More = icon("M5 12 H5.01 M12 12 H12.01 M19 12 H19.01", fill = "M3.2 12 A1.8 1.8 0 1 0 6.8 12 A1.8 1.8 0 1 0 3.2 12 Z M10.2 12 A1.8 1.8 0 1 0 13.8 12 A1.8 1.8 0 1 0 10.2 12 Z M17.2 12 A1.8 1.8 0 1 0 20.8 12 A1.8 1.8 0 1 0 17.2 12 Z")
	val Pen = icon("M4 20 L5 15.5 L16.5 4 L20 7.5 L8.5 19 Z")

	private fun icon(stroke: String, fill: String? = null): ImageVector =
		ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
			addPath(
				addPathNodes(stroke),
				stroke = SolidColor(Color.Black),
				strokeLineWidth = 1.9f,
				strokeLineCap = StrokeCap.Round,
				strokeLineJoin = StrokeJoin.Round,
			)
			fill?.let { addPath(addPathNodes(it), fill = SolidColor(Color.Black)) }
		}.build()
}
