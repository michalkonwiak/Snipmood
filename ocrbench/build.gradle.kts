plugins {
	alias(libs.plugins.android.library)
}

android {
	namespace = "io.github.michalkonwiak.snipmood.ocrbench"
	compileSdk {
		version = release(37) {
			minorApiLevel = 1
		}
	}

	defaultConfig {
		minSdk = 28
		testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
	}

	sourceSets["androidTest"].assets.directories.add("models")
}

kotlin {
	jvmToolchain(21)
}

dependencies {
	implementation(project(":core"))
	implementation(libs.mlkit.text.recognition)
	implementation(libs.mlkit.face.detection)
	implementation(libs.onnxruntime.android)

	androidTestImplementation(libs.androidx.test.ext.junit)
	androidTestImplementation(libs.androidx.test.runner)
}
