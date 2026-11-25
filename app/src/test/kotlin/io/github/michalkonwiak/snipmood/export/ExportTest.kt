package io.github.michalkonwiak.snipmood.export

import io.github.michalkonwiak.snipmood.core.planRender
import io.github.michalkonwiak.snipmood.core.RenderTarget
import android.content.Context
import android.content.Intent
import android.content.pm.ProviderInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import io.github.michalkonwiak.snipmood.core.SessionEvent
import io.github.michalkonwiak.snipmood.core.SessionState
import io.github.michalkonwiak.snipmood.core.Transition
import io.github.michalkonwiak.snipmood.core.on
import io.github.michalkonwiak.snipmood.importing.OpenResult
import io.github.michalkonwiak.snipmood.importing.importSource
import io.github.michalkonwiak.snipmood.importing.openStoredSession
import io.github.michalkonwiak.snipmood.importing.ImportResult
import io.github.michalkonwiak.snipmood.session.SessionStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.CRC32
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExportTest {
	private val context: Context = ApplicationProvider.getApplicationContext()
	private val store = SessionStore(context.noBackupFilesDir, context.cacheDir)
	private val authority = "${context.packageName}.exports"
	private val labels = labelText(context)
	private val marker = "LEAKMARKER-7f3a"
	private val allowedChunks = setOf("IHDR", "PLTE", "IDAT", "IEND", "sRGB", "gAMA", "cHRM", "iCCP", "pHYs", "sBIT")

	private fun open(bytes: ByteArray): SessionState.Editing {
		val uri = Uri.parse("content://fixtures/${System.nanoTime()}")
		shadowOf(context.contentResolver).registerInputStream(uri, ByteArrayInputStream(bytes))
		val copied = importSource(uri, context.contentResolver, store) as ImportResult.Copied
		return (openStoredSession(copied.sessionId, store, 4096) as OpenResult.Opened).editing
	}

	private fun export(editing: SessionState.Editing): Pair<SessionState.Exported, ByteArray> {
		val exporting = (editing.on(SessionEvent.ExportRequested) as Transition.Moved).state as SessionState.Exporting
		val artifact = (exportSession(exporting, store, labels) as ExportResult.Exported).artifact
		val exported = (exporting.on(SessionEvent.ExportSucceeded(artifact)) as Transition.Moved).state as SessionState.Exported
		return exported to store.exportFile(artifact).readBytes()
	}

	private fun gradient(width: Int, height: Int) = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
		for (y in 0 until height) for (x in 0 until width) setPixel(x, y, Color.rgb(x * 3 % 256, y * 5 % 256, 90))
	}

	@Test
	fun pngExportIsTheContentWithItsLabelAndRecordsAMatchingArtifact() {
		val source = gradient(60, 40)
		val editing = open(encode(source, Bitmap.CompressFormat.PNG))
		val (exported, bytes) = export(editing)
		val artifact = exported.artifact
		assertEquals(0L, artifact.documentRevision)
		assertTrue(artifact.fileName.matches(Regex("[0-9a-f-]{36}\\.png")))
		assertEquals(sha256(bytes), artifact.sha256)
		val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
		val canvas = planRender(editing.history.current, RenderTarget.Export).outputSize
		assertEquals(canvas, artifact.size)
		assertEquals(canvas, io.github.michalkonwiak.snipmood.core.ImageSize(decoded.width, decoded.height))
	}

	@Test
	fun cancellingAtAnyStepLeavesNoExportFile() {
		val editing = open(encode(gradient(60, 40), Bitmap.CompressFormat.PNG))
		val exporting = (editing.on(SessionEvent.ExportRequested) as Transition.Moved).state as SessionState.Exporting
		val exportsDir = context.cacheDir.resolve("exports")
		for (cancelAt in 1..3) {
			var checks = 0
			val result = exportSession(exporting, store, labels) { ++checks >= cancelAt }
			assertEquals("cancel at check $cancelAt", ExportResult.Cancelled, result)
			assertTrue("files left after cancel at $cancelAt", exportsDir.walkTopDown().none { it.isFile })
		}
		assertTrue(exportSession(exporting, store, labels) is ExportResult.Exported)
	}

	@Test
	fun saveAsFileWritesTheExactExportAndRefusesAChangedFile() {
		val (exported, bytes) = export(open(encode(gradient(30, 20), Bitmap.CompressFormat.PNG)))
		val target = java.io.File(context.cacheDir, "saved-target.png").apply { writeText("") }
		assertTrue(saveToDocument(context.contentResolver, store, exported.artifact, Uri.fromFile(target)) is SaveResult.Saved)
		assertArrayEquals(bytes, target.readBytes())
		store.exportFile(exported.artifact).appendBytes(byteArrayOf(1, 2, 3))
		target.writeText("untouched")
		assertEquals(SaveResult.Failed, saveToDocument(context.contentResolver, store, exported.artifact, Uri.fromFile(target)))
		assertEquals("untouched", target.readText())
	}

	@Test
	fun galleryFileNameHoldsOnlyTheDateAndTime() {
		assertEquals("Snipmood-20261121-093005.png", galleryFileName(java.time.LocalDateTime.of(2026, 11, 21, 9, 30, 5)))
	}

	@Test
	fun jpegExifAndPngTextNeverReachTheExport() {
		val jpeg = withExifMarker(encode(gradient(40, 30), Bitmap.CompressFormat.JPEG))
		assertTrue(String(jpeg, Charsets.ISO_8859_1).contains(marker))
		val png = withTextChunk(encode(gradient(40, 30), Bitmap.CompressFormat.PNG))
		assertTrue(String(png, Charsets.ISO_8859_1).contains(marker))
		for (source in listOf(jpeg, png)) {
			val (_, bytes) = export(open(source))
			val chunks = pngChunkTypes(bytes)
			assertTrue("unexpected chunks ${chunks - allowedChunks}", allowedChunks.containsAll(chunks))
			assertFalse(String(bytes, Charsets.ISO_8859_1).contains(marker))
		}
	}

	@Test
	fun shareIntentCarriesOnlyTheExportArtifact() {
		val info = ProviderInfo().apply {
			authority = this@ExportTest.authority
			grantUriPermissions = true
			exported = false
		}
		Robolectric.buildContentProvider(FileProvider::class.java).create(info)
		val (exported, bytes) = export(open(encode(gradient(20, 20), Bitmap.CompressFormat.PNG)))
		val chooser = shareIntent(context, store, exported.artifact)
		val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!
		val stream = IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java)!!
		assertEquals(authority, stream.authority)
		assertEquals(stream, send.clipData!!.getItemAt(0).uri)
		assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
		assertEquals("image/png", send.type)
		val shared = context.contentResolver.openInputStream(stream)!!.use { it.readBytes() }
		assertArrayEquals(bytes, shared)
		assertEquals(exported.artifact.sha256, sha256(shared))
	}

	@Test
	fun providerCannotExposeSessionFiles() {
		val editing = open(encode(gradient(10, 10), Bitmap.CompressFormat.PNG))
		assertThrows(IllegalArgumentException::class.java) {
			FileProvider.getUriForFile(context, authority, store.sourceFile(editing.source.sessionId))
		}
	}

	private fun encode(bitmap: Bitmap, format: Bitmap.CompressFormat): ByteArray =
		ByteArrayOutputStream().also { bitmap.compress(format, 95, it) }.toByteArray()

	private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

	private fun withExifMarker(jpeg: ByteArray): ByteArray {
		val text = (marker + "\u0000").toByteArray(Charsets.US_ASCII)
		val tiff = ByteBuffer.allocate(8 + 2 + 2 * 12 + 4 + text.size * 2).apply {
			put(byteArrayOf('M'.code.toByte(), 'M'.code.toByte(), 0, 42)); putInt(8)
			putShort(2)
			putShort(0x010F); putShort(2); putInt(text.size); putInt(8 + 2 + 24 + 4)
			putShort(0x010E); putShort(2); putInt(text.size); putInt(8 + 2 + 24 + 4 + text.size)
			putInt(0)
			put(text); put(text)
		}.array()
		val payload = "Exif".toByteArray() + byteArrayOf(0, 0) + tiff
		val length = payload.size + 2
		return jpeg.copyOfRange(0, 2) + byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte()) + payload +
			jpeg.copyOfRange(2, jpeg.size)
	}

	private fun withTextChunk(png: ByteArray): ByteArray {
		val data = "Comment\u0000$marker".toByteArray(Charsets.ISO_8859_1)
		val type = "tEXt".toByteArray(Charsets.US_ASCII)
		val crc = CRC32().apply { update(type); update(data) }.value.toInt()
		val chunk = ByteBuffer.allocate(12 + data.size).putInt(data.size).put(type).put(data).putInt(crc).array()
		val afterHeader = 8 + 25
		return png.copyOfRange(0, afterHeader) + chunk + png.copyOfRange(afterHeader, png.size)
	}

	private fun pngChunkTypes(png: ByteArray): Set<String> {
		val buffer = ByteBuffer.wrap(png)
		buffer.position(8)
		val types = mutableSetOf<String>()
		while (buffer.remaining() >= 12) {
			val length = buffer.int
			val type = ByteArray(4).also { buffer.get(it) }
			types += String(type, Charsets.US_ASCII)
			buffer.position(buffer.position() + length + 4)
		}
		return types
	}
}
