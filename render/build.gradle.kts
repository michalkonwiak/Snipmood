plugins {
	alias(libs.plugins.android.library)
}

android {
	namespace = "io.github.michalkonwiak.snipmood.render"
	compileSdk {
		version = release(37) {
			minorApiLevel = 1
		}
	}

	defaultConfig {
		minSdk = 28
	}
}

kotlin {
	jvmToolchain(21)
	explicitApi()
}

dependencies {
	implementation(project(":core"))
}
