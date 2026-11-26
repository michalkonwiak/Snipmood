import javax.inject.Inject
import java.io.ByteArrayOutputStream
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations

/**
 * Measures what Google Play delivers to one phone, per ABI, with `bundletool get-size total`, and fails when the
 * largest ABI is over the budget in docs/performance.md. The universal APK holds every ABI and is never shipped.
 */
abstract class DownloadSizeTask : DefaultTask() {
	@get:InputFile
	@get:PathSensitive(PathSensitivity.NONE)
	abstract val bundle: RegularFileProperty

	@get:Classpath
	abstract val bundletool: ConfigurableFileCollection

	/** The SDK's aapt2. The bundletool jar on Maven does not carry one. */
	@get:InputFile
	@get:PathSensitive(PathSensitivity.NONE)
	abstract val aapt2: RegularFileProperty

	@get:Input
	abstract val budgetBytes: Property<Long>

	@get:OutputFile
	abstract val report: RegularFileProperty

	@get:Inject
	abstract val exec: ExecOperations

	@TaskAction
	fun measure() {
		val apks = temporaryDir.resolve("app.apks")
		bundletool("build-apks", "--bundle=${bundle.get().asFile}", "--output=$apks", "--overwrite", "--aapt2=${aapt2.get().asFile}")
		val csv = bundletool("get-size", "total", "--apks=$apks", "--dimensions=ABI")
		report.get().asFile.writeText(csv)
		// Rows are ABI,MIN,MAX in bytes, after a header.
		val rows = csv.lines().drop(1).filter { it.isNotBlank() }.map { it.split(',') }
		if (rows.isEmpty()) throw GradleException("bundletool reported no sizes:\n$csv")
		val budget = budgetBytes.get()
		for (row in rows) logger.lifecycle("Download size ${row[0]}: ${row[2].toLong() / 1_000_000} MB (budget ${budget / 1_000_000} MB)")
		val over = rows.filter { it[2].toLong() > budget }
		if (over.isNotEmpty()) throw GradleException("Download size over budget: ${over.joinToString { "${it[0]} ${it[2]} bytes" }}")
	}

	private fun bundletool(vararg args: String): String {
		val output = ByteArrayOutputStream()
		exec.javaexec {
			classpath = bundletool
			mainClass.set("com.android.tools.build.bundletool.BundleToolMain")
			args(*args)
			standardOutput = output
		}
		return output.toString()
	}
}
