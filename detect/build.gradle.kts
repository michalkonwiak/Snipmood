plugins {
	alias(libs.plugins.android.library)
}

android {
	namespace = "io.github.michalkonwiak.snipmood.detect"
	compileSdk {
		version = release(37) {
			minorApiLevel = 1
		}
	}

	defaultConfig {
		minSdk = 28
	}

	testOptions {
		unitTests.isIncludeAndroidResources = true
	}
}

kotlin {
	jvmToolchain(21)
	explicitApi()
}

val fetchModels = tasks.register<FetchModelsTask>("fetchModels") {
	description = "Downloads the Smart Hide models in models.lock and verifies their SHA-256."
	lockFile.set(layout.projectDirectory.file("models.lock"))
	cacheDirectory.set(rootProject.layout.projectDirectory.dir(".cache/models"))
	outputDirectory.set(layout.buildDirectory.dir("generated/models"))
}

androidComponents {
	onVariants { variant ->
		variant.sources.assets?.addGeneratedSourceDirectory(fetchModels, FetchModelsTask::outputDirectory)
	}
}

dependencies {
	implementation(project(":core"))
	implementation(libs.onnxruntime.android)
	implementation(libs.zxing.core)

	testImplementation(libs.junit4)
	testImplementation(libs.robolectric)
}
