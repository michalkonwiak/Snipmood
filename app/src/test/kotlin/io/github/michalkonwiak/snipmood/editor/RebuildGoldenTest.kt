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
}
