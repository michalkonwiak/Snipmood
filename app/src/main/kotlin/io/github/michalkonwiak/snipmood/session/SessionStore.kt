package io.github.michalkonwiak.snipmood.session

import io.github.michalkonwiak.snipmood.core.ExportArtifact
import io.github.michalkonwiak.snipmood.core.SessionId
import io.github.michalkonwiak.snipmood.core.SourceLimits
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.Duration
import java.time.Instant
import java.util.UUID

sealed interface CopyResult {
	data class Copied(val byteLength: Long) : CopyResult

	data object TooLarge : CopyResult
}

class SessionStore(
	noBackupFilesDir: File,
	cacheDir: File,
	private val maxSourceBytes: Long = SourceLimits.MAX_SOURCE_BYTES,
) {
	private val sessionsDir = File(noBackupFilesDir, "sessions")
	private val exportsDir = File(cacheDir, "exports")

	fun create(): SessionId {
		val id = SessionId.random()
		// A full disk is an ordinary failure, so it is one that callers already handle.
		if (!sessionDir(id).mkdirs()) throw IOException("could not create session directory")
		return id
	}

	/**
	 * Creates a session with its source and document in one step. Both are written in a directory the recovery at startup
	 * does not look at, and one rename publishes them, so an interruption leaves either the whole session or none of it.
	 * [document] makes the document for the written source, or returns null to give up.
	 */
	fun createComplete(source: ByteArray, document: (SessionId, File) -> String?): SessionId? {
		val id = SessionId.random()
		val staging = File(sessionsDir, "staging-${id.value}")
		try {
			if (!staging.mkdirs()) throw IOException("could not create staging directory")
			val file = File(staging, "source").apply { writeBytes(source) }
			File(staging, "document.json").writeText(document(id, file) ?: return null)
			if (!staging.renameTo(sessionDir(id))) throw IOException("could not publish the session")
			return id
		} finally {
			staging.deleteRecursively()
		}
	}

	fun copySource(id: SessionId, input: InputStream): CopyResult {
		val target = sourceFile(id)
		val partial = File(sessionDir(id), "source.partial")
		var copied = 0L
		try {
			partial.outputStream().use { output ->
				val buffer = ByteArray(64 * 1024)
				while (true) {
					val read = input.read(buffer)
					if (read < 0) break
					copied += read
					if (copied > maxSourceBytes) {
						return CopyResult.TooLarge.also { delete(id) }
					}
					output.write(buffer, 0, read)
				}
			}
			if (!partial.renameTo(target)) throw IOException("could not finish source copy")
			return CopyResult.Copied(copied)
		} catch (failure: Throwable) {
			delete(id)
			throw failure
		}
	}

	/** When the sweep at startup may remove this session. */
	fun keptUntil(id: SessionId): Instant = Instant.ofEpochMilli(sourceFile(id).lastModified()).plus(MAX_SESSION_AGE)

	fun sourceFile(id: SessionId): File = File(sessionDir(id), "source")

	fun writeDocument(id: SessionId, json: String) {
		val dir = sessionDir(id)
		if (!dir.isDirectory) return
		val temp = File(dir, "document.json.tmp")
		temp.writeText(json)
		if (!temp.renameTo(File(dir, "document.json"))) throw IOException("could not replace the document")
	}

	fun readDocument(id: SessionId): String? = File(sessionDir(id), "document.json").takeIf { it.isFile }?.readText()

	fun newExportFile(id: SessionId): File {
		val dir = File(exportsDir, sessionDir(id).name).apply { mkdirs() }
		return File(dir, "${UUID.randomUUID()}.png")
	}

	fun deleteExportsExcept(keep: ExportArtifact?) {
		val kept = keep?.let(::exportFile)
		exportsDir.walkBottomUp().filter { it != exportsDir && it != kept && it != kept?.parentFile }.forEach { it.delete() }
	}

	fun exportFile(artifact: ExportArtifact): File {
		require(artifact.fileName.matches(EXPORT_NAME_PATTERN)) { "invalid export file name" }
		return File(File(exportsDir, sessionDir(artifact.sessionId).name), artifact.fileName)
	}

	fun exists(id: SessionId): Boolean = sessionDir(id).isDirectory

	fun delete(id: SessionId) {
		sessionDir(id).deleteRecursively()
	}

	fun sweep(now: Instant, maxAge: Duration = MAX_SESSION_AGE): SessionId? {
		exportsDir.deleteRecursively()
		val keep = sessionsDir.listFiles().orEmpty()
			.filter { it.isDirectory && it.name.matches(SESSION_ID_PATTERN) }
			.map { it to File(it, "source") }
			.filter { (_, source) -> source.isFile && source.length() > 0 }
			.filter { (_, source) -> Duration.between(Instant.ofEpochMilli(source.lastModified()), now) < maxAge }
			.maxByOrNull { (_, source) -> source.lastModified() }
			?.first
		sessionsDir.listFiles().orEmpty().filter { it != keep }.forEach { it.deleteRecursively() }
		keep?.let {
			File(it, "source.partial").delete()
			File(it, "document.json.tmp").delete()
		}
		return keep?.let { SessionId(it.name) }
	}

	private fun sessionDir(id: SessionId): File {
		require(id.value.matches(SESSION_ID_PATTERN)) { "invalid session id" }
		return File(sessionsDir, id.value)
	}

	private companion object {
		val SESSION_ID_PATTERN = Regex("[0-9a-f-]{36}")
		val EXPORT_NAME_PATTERN = Regex("[0-9a-f-]{36}\\.png")
		val MAX_SESSION_AGE: Duration = Duration.ofHours(24)
	}
}
