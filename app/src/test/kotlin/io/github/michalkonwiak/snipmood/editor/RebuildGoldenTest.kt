package io.github.michalkonwiak.snipmood.editor

import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.michalkonwiak.snipmood.R
import io.github.michalkonwiak.snipmood.core.Side
import io.github.michalkonwiak.snipmood.core.Transcript
import io.github.michalkonwiak.snipmood.core.TranscriptItem.Message
import io.github.michalkonwiak.snipmood.core.TranscriptItem.Separator
import io.github.michalkonwiak.snipmood.render.RebuildOptions
import io.github.michalkonwiak.snipmood.render.TranscriptRenderer
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Goldens of the neutral rebuilt chat (SNIP-M7-002), in the bundled font. The conversation is invented. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RebuildGoldenTest {
	private val font = ResourcesCompat.getFont(ApplicationProvider.getApplicationContext(), R.font.atkinson_hyperlegible_bold)!!
	private val chat = Transcript(
		listOf(
			Separator("Wczoraj"),
			Message(Side.THEM, "hej! widzimy się jutro na koncercie?"),
			Message(Side.THEM, "mam dwa bilety, ale nie wiem o której otwierają bramy, napisz jak się dowiesz"),
			Message(Side.ME, "jasne 😄"),
			Message(Side.ME, "otwierają o 18:30, będę pod wejściem od strony parku"),
			Message(Side.THEM, "super, do zobaczenia"),
		),
	)

	@Test
	fun lightRebuild() = TranscriptRenderer.render(chat, RebuildOptions(), font).bitmap.captureRoboImage("src/test/snapshots/RebuildChatLight.png")

	@Test
	fun darkRebuildWithSeparators() =
		TranscriptRenderer.render(chat, RebuildOptions(showSeparators = true, dark = true), font).bitmap.captureRoboImage("src/test/snapshots/RebuildChatDark.png")

	@Test
	fun groupRebuild() = TranscriptRenderer.render(
		Transcript(
			listOf(
				Message(Side.THEM, "kto jutro na rowery?", 0),
				Message(Side.THEM, "ja! o której?", 1),
				Message(Side.THEM, "pasuje mi po 10", 1),
				Message(Side.ME, "też jadę, zbiórka pod szkołą"),
				Message(Side.THEM, "super, biorę wodę dla wszystkich", 2),
			),
		),
		RebuildOptions(),
		font,
	).bitmap.captureRoboImage("src/test/snapshots/RebuildGroupLight.png")

	@Test
	fun textRebuild() = io.github.michalkonwiak.snipmood.render.TextCardRenderer.render(
		listOf(
			io.github.michalkonwiak.snipmood.core.TextBlock("Ustawienia", heading = true),
			io.github.michalkonwiak.snipmood.core.TextBlock("Wyświetlacz Jasność, tryb ciemny, rozmiar czcionki", heading = false),
			io.github.michalkonwiak.snipmood.core.TextBlock("Bateria 82%, około 1 dzień", heading = false),
			io.github.michalkonwiak.snipmood.core.TextBlock("Prywatność Uprawnienia, historia lokalizacji", heading = false),
		),
		RebuildOptions(),
		font,
	).bitmap.captureRoboImage("src/test/snapshots/RebuildTextLight.png")
}
