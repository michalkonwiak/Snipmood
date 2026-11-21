package io.github.michalkonwiak.snipmood.session

import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SourceLimits
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SessionStoreTest {
	@get:Rule
	val folder = TemporaryFolder()

	private fun store() = SessionStore(folder.root, folder.root.resolve("cache"))

	private fun sessionDirs(): List<String> = File(folder.root, "sessions").list()?.toList().orEmpty()

	@Test
	fun copyKeepsBytesIdentical() {
		val bytes = Random(7).nextBytes(300_000)
		val store = store()
		val id = store.create()
		val result = store.copySource(id, ByteArrayInputStream(bytes))
		assertEquals(CopyResult.Copied(bytes.size.toLong()), result)
		assertArrayEquals(bytes, store.sourceFile(id).readBytes())
		assertEquals(listOf("source"), File(folder.root, "sessions/${id.value}").list()!!.toList())
	}

	@Test
	fun sixtyMegabyteSourceIsRejectedAndLeavesNothing() {
		val store = store()
		val id = store.create()
		val result = store.copySource(id, ZeroStream(60L * 1024 * 1024))
		assertEquals(CopyResult.TooLarge, result)
		assertFalse(store.exists(id))
		assertTrue(sessionDirs().isEmpty())
	}

	@Test
	fun sourceExactlyAtTheLimitIsAccepted() {
		val store = store()
		val id = store.create()
		assertEquals(CopyResult.Copied(SourceLimits.MAX_SOURCE_BYTES), store.copySource(id, ZeroStream(SourceLimits.MAX_SOURCE_BYTES)))
	}

	@Test
	fun readFailureDeletesThePartialCopy() {
		val store = store()
		val id = store.create()
		assertThrows(IOException::class.java) { store.copySource(id, FailingStream(100_000)) }
		assertTrue(sessionDirs().isEmpty())
	}

	@Test
	fun sessionIdThatEscapesTheDirectoryIsRejected() {
		assertThrows(IllegalArgumentException::class.java) { store().sourceFile(SessionId("../../shared_prefs")) }
	}

	private class ZeroStream(private var remaining: Long) : InputStream() {
		override fun read(): Int = if (remaining-- > 0) 0 else -1

		override fun read(b: ByteArray, off: Int, len: Int): Int {
			if (remaining <= 0) return -1
			val count = minOf(len.toLong(), remaining).toInt()
			b.fill(0, off, off + count)
			remaining -= count
			return count
		}
	}

	private class FailingStream(private var remaining: Int) : InputStream() {
		override fun read(): Int = if (remaining-- > 0) 1 else throw IOException("connection reset")
	}
}
