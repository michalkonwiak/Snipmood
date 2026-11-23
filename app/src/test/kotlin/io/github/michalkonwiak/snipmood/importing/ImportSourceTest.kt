package io.github.michalkonwiak.snipmood.importing

import android.content.ContentResolver
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import android.graphics.Bitmap
import io.github.michalkonwiak.snipmood.core.ContentMapping
import io.github.michalkonwiak.snipmood.core.DocumentCodec
import io.github.michalkonwiak.snipmood.core.QuarterTurn
import io.github.michalkonwiak.snipmood.core.RenderTarget
import io.github.michalkonwiak.snipmood.core.ViewPoint
import io.github.michalkonwiak.snipmood.core.planRender
import io.github.michalkonwiak.snipmood.core.EditDocument
import io.github.michalkonwiak.snipmood.core.FailureReason
import io.github.michalkonwiak.snipmood.core.OpaqueColor
import io.github.michalkonwiak.snipmood.core.PixelRect
import io.github.michalkonwiak.snipmood.core.RedactionMethod
import io.github.michalkonwiak.snipmood.core.RedactionRegion
import io.github.michalkonwiak.snipmood.core.RegionId
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SourceImage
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
		assertEquals(ImageSize(150, 600), ImageSize(opened.previews.base.width, opened.previews.base.height))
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

	private fun pngSession(store: SessionStore, width: Int, height: Int): SessionId {
		val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
		val png = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
		return (importSource(share("restore-${System.nanoTime()}.png", png), resolver, store) as ImportResult.Copied).sessionId
	}

	private fun savedDocument(id: SessionId, size: ImageSize, rect: PixelRect): EditDocument =
		EditDocument.empty(SourceImage(id, size, SourceFormat.PNG, 1)).copy(
			redactions = listOf(RedactionRegion(RegionId("a"), rect, RedactionMethod.SolidFill(OpaqueColor.Black))),
			revision = 3,
		)

	@Test
	fun savedDocumentIsRestoredAtItsRevision() {
		val store = SessionStore(folder.root, folder.root.resolve("cache"))
		val size = ImageSize(200, 400)
		val id = pngSession(store, size.width, size.height)
		val saved = savedDocument(id, size, PixelRect.within(size, 20, 40, 120, 140)!!)
		store.writeDocument(id, DocumentCodec.encode(saved))
		val opened = openStoredSession(id, store, 400) as OpenResult.Opened
		assertEquals(saved, opened.editing.history.current)
		// The editor preview leaves covers out and the canvas draws them live (ADR-0009). The resume thumbnail, shown
		// outside the editor, burns them in.
		assertEquals(android.graphics.Color.WHITE, opened.previews.rendered.getPixel(70, 90))
		fun blackPixels(bitmap: Bitmap) = IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
			.count { it == android.graphics.Color.BLACK }
		val covered = blackPixels(resumeThumbnail(id, store, 400)!!)
		store.writeDocument(id, DocumentCodec.encode(saved.copy(redactions = emptyList())))
		val uncovered = blackPixels(resumeThumbnail(id, store, 400)!!)
		assertTrue("the thumbnail burns the cover in: $covered black pixels with it, $uncovered without", covered > uncovered + 100)
	}

	@Test
	fun documentForAnotherImageOrBrokenJsonIsUnreadableAndRemovesTheSession() {
		val store = SessionStore(folder.root, folder.root.resolve("cache"))
		for (json in listOf(
			DocumentCodec.encode(savedDocument(SessionId("x"), ImageSize(999, 999), PixelRect.within(ImageSize(999, 999), 1, 1, 9, 9)!!)),
			"{\"schemaVersion\":1,",
			"{\"schemaVersion\":7}",
		)) {
			val id = pngSession(store, 200, 400)
			store.writeDocument(id, json)
			assertEquals(OpenResult.Failed(FailureReason.DocumentUnreadable), openStoredSession(id, store, 400))
			assertTrue(sessions().isEmpty())
		}
	}

	@Test
	fun resumeThumbnailShowsCoversNotTheRawSource() {
		val store = SessionStore(folder.root, folder.root.resolve("cache"))
		val size = ImageSize(400, 800)
		val id = pngSession(store, size.width, size.height)
		store.writeDocument(id, DocumentCodec.encode(savedDocument(id, size, PixelRect.within(size, 0, 0, 400, 400)!!)))
		val thumbnail = resumeThumbnail(id, store, maxSide = 200)!!
		val document = savedDocument(id, size, PixelRect.within(size, 0, 0, 400, 400)!!)
		val composition = planRender(document, RenderTarget.Preview(ImageSize(100, 200))).composition!!
		assertEquals(composition.canvas, ImageSize(thumbnail.width, thumbnail.height))
		val mapping = ContentMapping(PixelRect.within(size, 0, 0, 400, 800)!!, QuarterTurn.R0, composition.placement)
		for ((sx, sy) in listOf(100f to 100f, 200f to 200f, 300f to 300f)) {
			val p = mapping.toOutput(ViewPoint(sx, sy))
			assertEquals("cover at ($sx, $sy)", android.graphics.Color.BLACK, thumbnail.getPixel(p.x.toInt(), p.y.toInt()))
		}
		val outside = mapping.toOutput(ViewPoint(200f, 600f))
		assertEquals(android.graphics.Color.WHITE, thumbnail.getPixel(outside.x.toInt(), outside.y.toInt()))
	}

	@Test
	fun aGeneratedImageThatCannotBeWrittenIsAFailureAndLeavesNothingBehind() {
		// A file where the sessions directory should be makes every write fail, as a full disk does.
		folder.root.resolve("sessions").writeText("not a directory")
		val store = SessionStore(folder.root, folder.root.resolve("cache"))
		assertEquals(FailureReason.StorageFull, (openGeneratedSession(byteArrayOf(1, 2, 3), store, 400) as OpenResult.Failed).reason)
		assertTrue(folder.root.resolve("sessions").isFile)
	}

	@Test
	fun aGeneratedImageWhoseDocumentCannotBeWrittenLeavesNothingBehindAndARetryWorks() {
		val store = SessionStore(folder.root, folder.root.resolve("cache"))
		val bitmap = Bitmap.createBitmap(40, 80, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
		val png = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
		val failed = openGeneratedSession(png, store, 400, encode = { throw java.io.IOException("full") })
		assertEquals(FailureReason.StorageFull, (failed as OpenResult.Failed).reason)
		assertEquals(0, folder.root.resolve("sessions").listFiles().orEmpty().size)
		val retried = openGeneratedSession(png, store, 400) as OpenResult.Opened
		assertTrue(store.readDocument(retried.editing.source.sessionId) != null)
	}

	@Test
	fun anInterruptedGeneratedSessionNeverReplacesTheOriginalAtStartup() {
		val store = SessionStore(folder.root, folder.root.resolve("cache"))
		val original = pngSession(store, 40, 80)
		// A process that dies between the source and the document leaves the staging directory behind.
		val died = folder.root.resolve("sessions/staging-00000000-0000-4000-8000-00000000000f").apply { mkdirs() }
		died.resolve("source").writeBytes(byteArrayOf(1, 2, 3))
		died.resolve("source").setLastModified(System.currentTimeMillis() + 60_000)
		assertEquals(original, store.sweep(java.time.Instant.now()))
		assertEquals(listOf(original.value), folder.root.resolve("sessions").list()!!.toList())
	}
}
