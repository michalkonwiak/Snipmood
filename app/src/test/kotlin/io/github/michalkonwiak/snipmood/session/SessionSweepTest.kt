package io.github.michalkonwiak.snipmood.session

import io.github.michalkonwiak.snipmood.core.SessionId
import java.io.File
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SessionSweepTest {
	@get:Rule
	val folder = TemporaryFolder()

	private val now: Instant = Instant.parse("2026-11-21T12:00:00Z")
	private val noBackup get() = folder.root.resolve("no_backup")
	private val cache get() = folder.root.resolve("cache")
	private val store get() = SessionStore(noBackup, cache)

	private fun session(id: String, age: Duration, files: Map<String, String> = mapOf("source" to "pixels")): String {
		val dir = noBackup.resolve("sessions/$id").apply { mkdirs() }
		for ((name, content) in files) {
			dir.resolve(name).apply { writeText(content); setLastModified(now.minus(age).toEpochMilli()) }
		}
		return id
	}

	private fun listing(): Set<String> =
		folder.root.walkTopDown().filter { it.isFile }.map { it.relativeTo(folder.root).path }.toSet()

	@Test
	fun keepsOnlyTheNewestCompleteSessionUnderADayOld() {
		val newest = session(id(1), Duration.ofMinutes(5))
		session(id(2), Duration.ofHours(2))
		session(id(3), Duration.ofHours(25))
		session(id(4), Duration.ofMinutes(1), mapOf("source.partial" to "half"))
		session(id(5), Duration.ofMinutes(1), mapOf("source" to ""))
		noBackup.resolve("sessions/not-a-session").mkdirs()
		noBackup.resolve("sessions/stray.txt").writeText("x")
		cache.resolve("exports/${id(1)}").mkdirs()
		cache.resolve("exports/${id(1)}/a.png").writeText("export")

		assertEquals(SessionId(newest), store.sweep(now))
		assertEquals(setOf("no_backup/sessions/$newest/source"), listing())
	}

	@Test
	fun leftoverPartialFileInsideAKeptSessionIsRemoved() {
		val id = session(id(1), Duration.ofMinutes(5), mapOf("source" to "pixels", "source.partial" to "stale"))
		assertEquals(SessionId(id), store.sweep(now))
		assertEquals(setOf("no_backup/sessions/$id/source"), listing())
	}

	@Test
	fun keptSessionKeepsItsDocumentButNotAHalfWrittenOne() {
		val id = session(id(1), Duration.ofMinutes(5), mapOf("source" to "pixels", "document.json" to "{}", "document.json.tmp" to "{"))
		assertEquals(SessionId(id), store.sweep(now))
		assertEquals(setOf("no_backup/sessions/$id/source", "no_backup/sessions/$id/document.json"), listing())
	}

	@Test
	fun documentWriteReplacesTheWholeFileAndSkipsDeletedSessions() {
		val id = SessionId(session(id(1), Duration.ofMinutes(5)))
		store.writeDocument(id, "first")
		store.writeDocument(id, "second")
		assertEquals("second", store.readDocument(id))
		assertEquals(setOf("no_backup/sessions/${id.value}/source", "no_backup/sessions/${id.value}/document.json"), listing())
		store.delete(id)
		store.writeDocument(id, "late")
		assertEquals(emptySet<String>(), listing())
	}

	@Test
	fun backgroundCleanupKeepsOnlyTheCurrentExport() {
		val a = id(1)
		val b = id(2)
		val keepName = "00000000-0000-4000-8000-00000000aaaa.png"
		for ((session, name) in listOf(a to keepName, a to "00000000-0000-4000-8000-00000000bbbb.png", b to "00000000-0000-4000-8000-00000000cccc.png")) {
			cache.resolve("exports/$session").mkdirs()
			cache.resolve("exports/$session/$name").writeText(name)
		}
		val current = io.github.michalkonwiak.snipmood.core.ExportArtifact(SessionId(a), 3, io.github.michalkonwiak.snipmood.core.ImageSize(1, 1), "x", keepName)
		store.exportsExcept(current).forEach { it.delete() }
		assertEquals(setOf("cache/exports/$a/$keepName"), listing())
		store.exportsExcept(null).forEach { it.delete() }
		assertEquals(emptySet<String>(), listing())
	}

	@Test
	fun sweepIsIdempotent() {
		session(id(1), Duration.ofMinutes(5))
		session(id(2), Duration.ofHours(30))
		val first = store.sweep(now)
		val afterFirst = listing()
		val second = store.sweep(now)
		assertEquals(first, second)
		assertEquals(afterFirst, listing())
	}

	@Test
	fun emptyStateSweepsToNothing() {
		assertEquals(null, store.sweep(now))
		assertEquals(emptySet<String>(), listing())
	}

	@Test
	fun deleteRemovesTheWholeSession() {
		val id = session(id(1), Duration.ofMinutes(5), mapOf("source" to "pixels", "document.json" to "{}"))
		store.delete(SessionId(id))
		assertEquals(emptySet<String>(), listing())
	}

	private fun id(n: Int): String = "00000000-0000-4000-8000-%012d".format(n)
}
