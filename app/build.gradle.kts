import com.android.build.api.artifact.SingleArtifact

plugins {
	alias(libs.plugins.android.application)
	alias(libs.plugins.kotlin.compose)
	alias(libs.plugins.roborazzi)
}

android {
	namespace = "io.github.michalkonwiak.snipmood"
	compileSdk {
		version = release(37) {
			minorApiLevel = 1
		}
	}

	defaultConfig {
		applicationId = "io.github.michalkonwiak.snipmood"
		minSdk = 28
		targetSdk = 36
		versionCode = 1
		versionName = "0.1.0"
		testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
	}

	buildTypes {
		release {
			isMinifyEnabled = true
			proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
		}
	}

	buildFeatures {
		compose = true
	}

	testOptions {
		unitTests.isIncludeAndroidResources = true
		managedDevices {
			localDevices {
				create("api36") {
					device = "Pixel 5"
					apiLevel = 36
					systemImageSource = "google"
					testedAbi = "x86_64"
				}
				create("api34") {
					device = "Pixel 5"
					apiLevel = 34
					systemImageSource = "aosp-atd"
					testedAbi = "x86_64"
				}
				create("api31") {
					device = "Pixel 5"
					apiLevel = 31
					systemImageSource = "aosp-atd"
					testedAbi = "x86_64"
				}
				create("api28") {
					device = "Pixel 5"
					apiLevel = 28
					systemImageSource = "aosp"
					testedAbi = "x86_64"
				}
			}
			groups {
				create("matrix") {
					targetDevices.add(localDevices["api28"])
					targetDevices.add(localDevices["api31"])
					targetDevices.add(localDevices["api34"])
					targetDevices.add(localDevices["api36"])
				}
			}
		}
	}
}

roborazzi {
	outputDir.set(file("src/test/snapshots"))
}

kotlin {
	jvmToolchain(21)
}

dependencies {
	implementation(project(":core"))
	implementation(project(":render"))
	implementation(project(":detect"))
	implementation(platform(libs.compose.bom))
	implementation(libs.compose.ui)
	implementation(libs.compose.material3)
	implementation(libs.androidx.activity.compose)
	implementation(libs.lifecycle.viewmodel.compose)
	implementation(libs.lifecycle.runtime.compose)

	testImplementation(libs.junit4)
	testImplementation(libs.robolectric)
	testImplementation(libs.androidx.test.core)
	testImplementation(libs.roborazzi)
	testImplementation(libs.roborazzi.compose)
	testImplementation(platform(libs.compose.bom))
	testImplementation(libs.compose.ui.test.junit4)
	androidTestImplementation(libs.androidx.test.ext.junit)
	androidTestImplementation(libs.androidx.test.runner)
	androidTestImplementation(libs.espresso.intents)
	androidTestImplementation(libs.zxing.core)
	androidTestImplementation(platform(libs.compose.bom))
	androidTestImplementation(libs.compose.ui.test.junit4)
	debugImplementation(platform(libs.compose.bom))
	debugImplementation(libs.compose.ui.test.manifest)
}

val bundletoolClasspath: Configuration = configurations.create("bundletool") {
	isCanBeConsumed = false
}

dependencies {
	"bundletool"(libs.bundletool)
}

val fetchTestFixtures = tasks.register<FetchModelsTask>("fetchTestFixtures") {
	description = "Downloads the synthetic instrumented-test fixtures in src/androidTest/fixtures.lock and verifies their SHA-256."
	lockFile.set(layout.projectDirectory.file("src/androidTest/fixtures.lock"))
	cacheDirectory.set(rootProject.layout.projectDirectory.dir(".cache/models"))
	outputDirectory.set(layout.buildDirectory.dir("generated/testFixtures"))
}

androidComponents {
	onVariants { variant ->
		variant.androidTest?.sources?.assets?.addGeneratedSourceDirectory(fetchTestFixtures, FetchModelsTask::outputDirectory)
		// The license texts and the list that license-report writes, shown under Settings, Licenses and legal.
		variant.sources.assets?.addStaticSourceDirectory(rootProject.layout.projectDirectory.dir("licenses").asFile.path)
		val variantName = variant.name.replaceFirstChar { it.uppercase() }
		if (variant.buildType == "release") {
			tasks.register<DownloadSizeTask>("check${variantName}DownloadSize") {
				description = "Builds the release bundle and fails when one phone's download is over the budget in docs/performance.md."
				bundle.set(variant.artifacts.get(SingleArtifact.BUNDLE))
				bundletool.from(bundletoolClasspath)
				aapt2.set(androidComponents.sdkComponents.aapt2.flatMap { it.executable })
				budgetBytes.set(40_000_000L)
				report.set(layout.buildDirectory.file("reports/download-size-${variant.name}.csv"))
			}
		}
		tasks.register<CheckManifestTask>("verify${variantName}Manifest") {
			description = "Checks permissions, exported components, debuggable, and backup rules in the merged manifest."
			mergedManifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
			applicationId.set(variant.applicationId)
			requireNotDebuggable.set(variant.buildType == "release")
			permissionAllowlist.set(rootProject.layout.projectDirectory.file("tools/manifest_permissions_allowlist.txt"))
			exportedAllowlist.set(rootProject.layout.projectDirectory.file("tools/manifest_exported_components.txt"))
			forbiddenComponents.set(rootProject.layout.projectDirectory.file("tools/manifest_forbidden_components.txt"))
			dataExtractionRules.set(layout.projectDirectory.file("src/main/res/xml/data_extraction_rules.xml"))
			fullBackupRules.set(layout.projectDirectory.file("src/main/res/xml/backup_rules.xml"))
		}
	}
}

tasks.named("check") {
	dependsOn("verifyDebugManifest", "verifyReleaseManifest")
}
