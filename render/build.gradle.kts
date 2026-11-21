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

	testOptions {
		unitTests.isIncludeAndroidResources = true
	}
}

kotlin {
	jvmToolchain(21)
	explicitApi()
}

dependencies {
	implementation(project(":core"))

	testImplementation(libs.junit4)
	testImplementation(libs.robolectric)
}

tasks.withType<Test>().configureEach {
	systemProperty("snipmood.seed", providers.gradleProperty("snipmood.seed").getOrElse(""))
}
