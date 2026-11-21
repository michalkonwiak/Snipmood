package io.github.michalkonwiak.snipmood.importing

import android.content.ContentResolver
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import android.graphics.Bitmap
import io.github.michalkonwiak.snipmood.core.FailureReason
import io.github.michalkonwiak.snipmood.core.ImageSize
import io.github.michalkonwiak.snipmood.core.SourceFormat
import java.io.ByteArrayOutputStream
import io.github.michalkonwiak.snipmood.session.SessionStore
import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImportSourceTest {
	@get:Rule
	val folder = TemporaryFolder()

	private val resolver: ContentResolver = ApplicationProvider.getApplicationContext<android.content.Context>().contentResolver

	private fun sessions(): List<String> = File(folder.root, "sessions").list()?.toList().orEmpty()

	@Test
	fun contentUriIsCopied() {
		val uri = Uri.parse("content://fixtures/screenshot.png")
		val bytes = ByteArray(4096) { it.toByte() }
		shadowOf(resolver).registerInputStream(uri, ByteArrayInputStream(bytes))
		val store = SessionStore(folder.root, folder.root.resolve("cache"))
		val result = importSource(uri, resolver, store) as ImportResult.Copied
		assertArrayEquals(bytes, store.sourceFile(result.sessionId).readBytes())
	}

	@Test
	fun fileUriIsRefusedWithoutCreatingASession() {
		val result = importSource(Uri.parse("file:///data/data/io.github.michalkonwiak.snipmood/shared_prefs/x.xml"), resolver, SessionStore(folder.root, folder.root.resolve("cache")))
		assertEquals(ImportResult.Failed(FailureReason.ReadDenied), result)
		assertTrue(sessions().isEmpty())
	}

	@Test
	fun unreadableUriIsReadDeniedAndLeavesNothing() {
		val result = importSource(Uri.parse("content://nobody/missing.png"), resolver, SessionStore(folder.root, folder.root.resolve("cache")))
		assertEquals(ImportResult.Failed(FailureReason.ReadDenied), result)
		assertTrue(sessions().isEmpty())
	}

	private fun share(name: String, bytes: ByteArray): Uri =
		Uri.parse("content://fixtures/$name").also { shadowOf(resolver).registerInputStream(it, ByteArrayInputStream(bytes)) }

	@Test
	fun validPngOpensAnEditingSessionWithABoundedPreview() {
		val bitmap = Bitmap.createBitmap(300, 1200, Bitmap.Config.ARGB_8888)
		val png = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
		val opened = openSession(share("tall.png", png), resolver, SessionStore(folder.root, folder.root.resolve("cache")), previewMaxSide = 600) as OpenResult.Opened
		assertEquals(ImageSize(300, 1200), opened.editing.source.size)
		assertEquals(SourceFormat.PNG, opened.editing.source.format)
		assertEquals(0L, opened.editing.history.current.revision)
		assertEquals(ImageSize(150, 600), ImageSize(opened.previews.rendered.width, opened.previews.rendered.height))
	}

	@Test
	fun undecodableBytesFailAndRemoveTheSession() {
		val result = openSession(share("fake.png", "plain text pretending to be a png".toByteArray()), resolver, SessionStore(folder.root, folder.root.resolve("cache")), 600)
		assertEquals(OpenResult.Failed(FailureReason.UnsupportedFormat), result)
		assertTrue(sessions().isEmpty())
	}

	@Test
	fun oversizedHeaderFailsAndRemovesTheSession() {
		val header = javaClass.classLoader!!.getResourceAsStream("huge-header.png")!!.readBytes()
		val result = openSession(share("huge.png", header), resolver, SessionStore(folder.root, folder.root.resolve("cache")), 600)
		assertEquals(OpenResult.Failed(FailureReason.TooLarge), result)
		assertTrue(sessions().isEmpty())
	}
}
