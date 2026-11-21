plugins {
	base
	alias(libs.plugins.android.application) apply false
	alias(libs.plugins.android.library) apply false
	alias(libs.plugins.kotlin.jvm) apply false
	alias(libs.plugins.kotlin.compose) apply false
	alias(libs.plugins.roborazzi) apply false
	alias(libs.plugins.kotlin.serialization) apply false
}

val checkNoRawLogging = tasks.register("checkNoRawLogging") {
	description = "Fails if source code logs outside SafeLog. See docs/architecture.md#logging."
	val sources = fileTree(rootDir) {
		include("*/src/**/*.kt", "*/src/**/*.java")
		exclude("**/build/**", "**/log/SafeLog.kt")
	}
	val root = rootDir
	inputs.files(sources)
	doLast {
		val rawLogging = Regex("""\bandroid\.util\.Log\b|\bLog\.(v|d|i|w|e|wtf)\(|\bprintln\(|\bSystem\.(out|err)\b|\.printStackTrace\(""")
		val hits = sources.files.sorted().flatMap { file ->
			file.readLines().mapIndexedNotNull { index, line ->
				if (rawLogging.containsMatchIn(line)) "${file.relativeTo(root)}:${index + 1}: ${line.trim()}" else null
			}
		}
		if (hits.isNotEmpty()) {
			throw GradleException("Logging outside SafeLog. Use SafeLog with a LogEvent (docs/architecture.md#logging):\n" + hits.joinToString("\n"))
		}
	}
}

tasks.check {
	dependsOn(checkNoRawLogging)
}
