package io.github.michalkonwiak.snipmood.importing

import android.content.ContentResolver
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import io.github.michalkonwiak.snipmood.core.FailureReason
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

@RunWith(RobolectricTestRunner::class)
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
		val store = SessionStore(folder.root)
		val result = importSource(uri, resolver, store) as ImportResult.Copied
		assertArrayEquals(bytes, store.sourceFile(result.sessionId).readBytes())
	}

	@Test
	fun fileUriIsRefusedWithoutCreatingASession() {
		val result = importSource(Uri.parse("file:///data/data/io.github.michalkonwiak.snipmood/shared_prefs/x.xml"), resolver, SessionStore(folder.root))
		assertEquals(ImportResult.Failed(FailureReason.ReadDenied), result)
		assertTrue(sessions().isEmpty())
	}

	@Test
	fun unreadableUriIsReadDeniedAndLeavesNothing() {
		val result = importSource(Uri.parse("content://nobody/missing.png"), resolver, SessionStore(folder.root))
		assertEquals(ImportResult.Failed(FailureReason.ReadDenied), result)
		assertTrue(sessions().isEmpty())
	}
}
