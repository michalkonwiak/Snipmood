import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * Copies the model files named in a lock file into [outputDirectory], downloading each one into [cacheDirectory] first
 * if it is missing. A file whose SHA-256 differs from the lock is deleted and fails the build, so the APK can only
 * ever contain the reviewed bytes. Lock lines are `file sha256 url`.
 */
@CacheableTask
abstract class FetchModelsTask : DefaultTask() {
	@get:InputFile
	@get:PathSensitive(PathSensitivity.NONE)
	abstract val lockFile: RegularFileProperty

	@get:Internal
	abstract val cacheDirectory: DirectoryProperty

	@get:OutputDirectory
	abstract val outputDirectory: DirectoryProperty

	@TaskAction
	fun fetch() {
		val cache = cacheDirectory.get().asFile.apply { mkdirs() }
		val output = outputDirectory.get().asFile.apply {
			deleteRecursively()
			mkdirs()
		}
		val entries = lockFile.get().asFile.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
		for (entry in entries) {
			val (name, sha, url) = entry.split(Regex("\\s+")).also { require(it.size == 3) { "bad lock line: $entry" } }
			val cached = File(cache, "$sha-$name")
			if (!cached.isFile || sha256(cached) != sha) {
				val partial = Files.createTempFile(cache.toPath(), "$sha-", ".part").toFile()
				try {
					URI(url).toURL().openStream().use { input -> partial.outputStream().use { input.copyTo(it) } }
					val actual = sha256(partial)
					if (actual != sha) throw GradleException("checksum mismatch for $name: expected $sha, got $actual ($url)")
					Files.move(partial.toPath(), cached.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
				} finally {
					Files.deleteIfExists(partial.toPath())
				}
			}
			cached.copyTo(File(output, name))
		}
	}

	private fun sha256(file: File): String {
		val digest = MessageDigest.getInstance("SHA-256")
		file.inputStream().use { input ->
			val buffer = ByteArray(1 shl 16)
			while (true) {
				val read = input.read(buffer)
				if (read < 0) break
				digest.update(buffer, 0, read)
			}
		}
		return digest.digest().joinToString("") { "%02x".format(it) }
	}
}
