import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "kere.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    defaultConfig {
        applicationId = "kere.app"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "0.1-step1"
        // Phones with Android 10 or later are almost all 64-bit ARM. x86_64 is for emulators.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Installed by hand on one phone, so the debug key is enough for the sample.
            signingConfig = signingConfigs["debug"]
        }
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":money"))
    implementation(project(":scene"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    debugImplementation(libs.compose.ui.test.manifest)
}

/** Fails the build if any library adds the INTERNET permission to the finished app. */
abstract class CheckNoInternet : DefaultTask() {
    @get:InputFile
    abstract val manifest: RegularFileProperty

    @TaskAction
    fun check() {
        val text = manifest.get().asFile.readText()
        if ("android.permission.INTERNET" in text) throw GradleException("Kere must not ask for INTERNET permission.")
    }
}

androidComponents {
    onVariants { variant ->
        val check = tasks.register<CheckNoInternet>("check${variant.name.replaceFirstChar(Char::uppercase)}NoInternet") {
            manifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        }
        tasks.named("check") { dependsOn(check) }
        tasks.matching { it.name == "assemble${variant.name.replaceFirstChar(Char::uppercase)}" }.configureEach { dependsOn(check) }
    }
}
