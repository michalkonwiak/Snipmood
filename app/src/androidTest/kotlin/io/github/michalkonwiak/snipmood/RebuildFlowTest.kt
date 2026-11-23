package io.github.michalkonwiak.snipmood

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.michalkonwiak.snipmood.core.PresetId
import io.github.michalkonwiak.snipmood.settings.AppSettings
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** SNIP-M7-003: a synthetic chat is read, reviewed, and rebuilt as a neutral image that replaces the session. */
@RunWith(AndroidJUnit4::class)
class RebuildFlowTest {
	@get:Rule
	val compose = createEmptyComposeRule()

	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val sessions = File(context.noBackupFilesDir, "sessions")

	@Before
	fun startWithEmptyStorage() {
		sessions.deleteRecursively()
		AppSettings(context).markFirstRunSeen()
		AppSettings(context).setLastPreset(PresetId.STORY_9_16)
	}

	@After
	fun clearStorage() {
		sessions.deleteRecursively()
	}

	private fun waitFor(text: String, timeout: Long = 30_000) = compose.waitUntil(timeout) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

	@Test
	fun aChatIsReviewedAndRebuiltIntoANewNeutralSource() {
		val intent = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, FixtureProvider.uri("chat.png"))
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		ActivityScenario.launch<MainActivity>(intent).use {
			waitFor("Rebuild")
			val originalSession = sessions.listFiles()!!.single()
			compose.onNodeWithText("Rebuild").performClick()
			waitFor("Use this image")
			waitFor("jasne o ktorej")
			// Four messages, alternating sides, in order. The header name and the input hint are not messages.
			assertEquals(2, compose.onAllNodesWithText("Them").fetchSemanticsNodes().size)
			assertEquals(2, compose.onAllNodesWithText("Me").fetchSemanticsNodes().size)
			assertTrue(compose.onAllNodesWithText("Example Header Name", substring = true).fetchSemanticsNodes().isEmpty())
			assertTrue(compose.onAllNodesWithText("hej widzimy", substring = true).fetchSemanticsNodes().isNotEmpty())
			assertTrue(compose.onAllNodesWithText("super do zobaczenia", substring = true).fetchSemanticsNodes().isNotEmpty())

			useImage()
			compose.waitUntil(30_000) { sessions.listFiles().orEmpty().any { it.name != originalSession.name && File(it, "source").isFile } }
			waitFor("Rebuild")
			compose.waitUntil(10_000) { !originalSession.exists() }
			val source = BitmapFactory.decodeFile(File(sessions.listFiles()!!.single(), "source").path)
			assertEquals(1080, source.width)
			// The neutral background of the rebuilt chat, not the fixture's near-white page.
			assertEquals(0xFFF4F4F2.toInt(), source.getPixel(4, 4))
		}
	}

	@Test
	fun aFeedPostIsRebuiltAsANeutralCardWithItsPhotoAndCaption() {
		val intent = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, FixtureProvider.uri("post.png"))
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		ActivityScenario.launch<MainActivity>(intent).use {
			waitFor("Rebuild")
			val originalSession = sessions.listFiles()!!.single()
			compose.onNodeWithText("Rebuild").performClick()
			waitFor("Use this image")
			waitFor("Caption")
			// The caption is read without the author's name, the likes, the comments link, or the time.
			waitFor("sunset over the lake tonight")
			assertTrue(compose.onAllNodesWithText("examplemaker42", substring = true).fetchSemanticsNodes().isEmpty())
			assertTrue(compose.onAllNodesWithText("likes", substring = true).fetchSemanticsNodes().isEmpty())
			assertTrue(compose.onAllNodesWithText("comments", substring = true).fetchSemanticsNodes().isEmpty())
			assertTrue(compose.onAllNodesWithText("Chat").fetchSemanticsNodes().isNotEmpty())

			useImage()
			compose.waitUntil(30_000) { sessions.listFiles().orEmpty().any { it.name != originalSession.name && File(it, "source").isFile } }
			waitFor("Rebuild")
			compose.waitUntil(10_000) { !originalSession.exists() }
			val source = BitmapFactory.decodeFile(File(sessions.listFiles()!!.single(), "source").path)
			assertEquals(1080, source.width)
			assertEquals(0xFFF4F4F2.toInt(), source.getPixel(4, 4))
			// The sun from the media survives at the card's scale; the white page and header of the source do not.
			var sun = 0
			for (y in 0 until source.height step 8) for (x in 0 until source.width step 8) if (source.getPixel(x, y) == android.graphics.Color.rgb(250, 210, 120)) sun++
			assertTrue("media missing from the card", sun > 100)
		}
	}

	@Test
	fun aGroupChatKeepsItsSpeakersApartUnderAnonymousNames() {
		val intent = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, FixtureProvider.uri("group.png"))
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		ActivityScenario.launch<MainActivity>(intent).use {
			waitFor("Rebuild")
			compose.onNodeWithText("Rebuild").performClick()
			waitFor("Use this image")
			waitFor("People in this chat")
			waitFor("kto jutro na rowery")
			// Olaf speaks twice and Kuba once; each message button shows the anonymous name of its speaker.
			// Each name shows in its field and on every message by that speaker.
			assertTrue(compose.onAllNodesWithText("Person A").fetchSemanticsNodes().size >= 3)
			assertTrue(compose.onAllNodesWithText("Person B").fetchSemanticsNodes().size >= 2)
			assertEquals(1, compose.onAllNodesWithText("Me").fetchSemanticsNodes().size)
			assertTrue(compose.onAllNodesWithText("Example", substring = true).fetchSemanticsNodes().isEmpty())
		}
	}

	@Test
	fun aSettingsScreenRebuildsAsTextNotAsAChat() {
		val intent = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, FixtureProvider.uri("settings.png"))
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		ActivityScenario.launch<MainActivity>(intent).use {
			waitFor("Rebuild")
			val originalSession = sessions.listFiles()!!.single()
			compose.onNodeWithText("Rebuild").performClick()
			waitFor("Use this image")
			// The text reading is chosen on its own: a heading and paragraph blocks, no chat sides.
			waitFor("Heading")
			waitFor("Brightness and dark theme")
			assertTrue(compose.onAllNodesWithText("Paragraph").fetchSemanticsNodes().size >= 4)
			assertTrue(compose.onAllNodesWithText("Them").fetchSemanticsNodes().isEmpty())
			assertTrue(compose.onAllNodesWithText("Me").fetchSemanticsNodes().isEmpty())
			assertTrue(compose.onAllNodesWithText("12:30").fetchSemanticsNodes().isEmpty())

			useImage()
			compose.waitUntil(30_000) { sessions.listFiles().orEmpty().any { it.name != originalSession.name && File(it, "source").isFile } }
			waitFor("Rebuild")
			val source = BitmapFactory.decodeFile(File(sessions.listFiles()!!.single { it.name != originalSession.name }, "source").path)
			assertEquals(0xFFF4F4F2.toInt(), source.getPixel(4, 4))
		}
	}

	@Test
	fun coveredTextNeverReachesTheRebuild() {
		val intent = Intent(Intent.ACTION_SEND)
			.setClass(context, MainActivity::class.java)
			.setType("image/png")
			.putExtra(Intent.EXTRA_STREAM, FixtureProvider.uri("settings.png"))
			.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		ActivityScenario.launch<MainActivity>(intent).use {
			waitFor("Rebuild")
			// A cover over the middle of the screenshot hides some rows and leaves others.
			val canvas = compose.onNodeWithContentDescription("Imported screenshot")
			canvas.runCustomAction("Add cover")
			compose.waitForIdle()
			repeat(20) { compose.runOnIdle { compose.onNodeWithContentDescription("Imported screenshot").runCustomAction("Make cover bigger") } }
			compose.waitForIdle()
			val document = sessions.walkTopDown().first { it.name == "document.json" }
			compose.waitUntil(5_000) { document.isFile }
			Thread.sleep(500)
			val decoded = io.github.michalkonwiak.snipmood.core.DocumentCodec.decode(document.readText()) as io.github.michalkonwiak.snipmood.core.DocumentDecoding.Decoded
			val rect = decoded.document.redactions.single().rect
			// Row i of the fixture spans 320 + 200 i to 490 + 200 i.
			val rows = listOf("Display", "Battery", "Privacy", "Storage", "About phone")
			val covered = rows.filterIndexed { i, _ -> 320 + 200 * i >= rect.top && 490 + 200 * i <= rect.bottom }
			assertTrue("the cover $rect hides no row", covered.isNotEmpty() && covered.size < rows.size)
			compose.onNodeWithText("Rebuild").performClick()
			waitFor("Use this image")
			for (row in covered) assertTrue("$row came back", compose.onAllNodesWithText(row, substring = true).fetchSemanticsNodes().isEmpty())
			val read = compose.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.EditableText)?.text }
			assertTrue("the cover $rect left $read", read.any { "Display" in it })
		}
	}

	/** The button waits for the preview of the draft as it is now. */
	private fun useImage() {
		compose.waitUntil(10_000) { compose.onAllNodes(hasText("Use this image") and isEnabled()).fetchSemanticsNodes().size == 1 }
		compose.onNodeWithText("Use this image").performClick()
	}
}
