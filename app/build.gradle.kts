import com.android.build.api.artifact.SingleArtifact

plugins {
	alias(libs.plugins.android.application)
	alias(libs.plugins.kotlin.compose)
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
}

kotlin {
	jvmToolchain(21)
}

dependencies {
	implementation(project(":core"))
	implementation(project(":render"))
	implementation(platform(libs.compose.bom))
	implementation(libs.compose.ui)
	implementation(libs.compose.material3)
	implementation(libs.androidx.activity.compose)
}

androidComponents {
	onVariants { variant ->
		val variantName = variant.name.replaceFirstChar { it.uppercase() }
		tasks.register<CheckManifestTask>("verify${variantName}Manifest") {
			description = "Checks permissions, exported components, debuggable, and backup rules in the merged manifest."
			mergedManifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
			applicationId.set(variant.applicationId)
			requireNotDebuggable.set(variant.buildType == "release")
			permissionAllowlist.set(rootProject.layout.projectDirectory.file("tools/manifest_permissions_allowlist.txt"))
			exportedAllowlist.set(rootProject.layout.projectDirectory.file("tools/manifest_exported_components.txt"))
			dataExtractionRules.set(layout.projectDirectory.file("src/main/res/xml/data_extraction_rules.xml"))
			fullBackupRules.set(layout.projectDirectory.file("src/main/res/xml/backup_rules.xml"))
		}
	}
}

tasks.named("check") {
	dependsOn("verifyDebugManifest", "verifyReleaseManifest")
}
