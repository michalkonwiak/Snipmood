plugins {
	alias(libs.plugins.kotlin.jvm)
	alias(libs.plugins.kotlin.serialization)
}

kotlin {
	jvmToolchain(21)
}

val androidGroupPrefixes = listOf("androidx.", "com.android.", "com.google.android.", "android.")

configurations.configureEach {
	dependencies.configureEach {
		val coordinate = "$group:$name"
		if (androidGroupPrefixes.any { coordinate.startsWith(it) }) {
			throw GradleException(
				"core must not depend on Android ($coordinate). Move Android code to render or app. See docs/architecture.md#rules.",
			)
		}
	}
}

dependencies {
	implementation(libs.kotlinx.serialization.json)
	implementation(libs.libphonenumber)

	testImplementation(platform(libs.junit.bom))
	testImplementation(libs.junit.jupiter)
	testImplementation(libs.kotest.property)
	testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
	useJUnitPlatform()
}
