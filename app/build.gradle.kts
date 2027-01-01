import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The owner's own signing key, if they have given one: see README, "Signing".
val signing = Properties().apply {
    val file = rootProject.file("signing/keystore.properties")
    if (file.exists()) file.inputStream().use(::load)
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
        versionCode = 3
        versionName = "1.0"
    }
    signingConfigs {
        if (signing.isNotEmpty()) create("owner") {
            storeFile = rootProject.file("signing/${signing.getProperty("storeFile")}")
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("owner") ?: signingConfigs["debug"]
        }
    }
    buildFeatures { compose = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            System.getProperty("shots")?.let { names -> it.systemProperty("shots", names) }
            System.getProperty("store")?.let { name -> it.systemProperty("store", name) }
            System.getProperty("screen")?.let { name -> it.systemProperty("screen", name) }
        }
    }
    sourceSets["test"].kotlin.srcDir("../money/src/fixtures/kotlin")
}

kotlin {
    jvmToolchain(21)
}

// A release signed with this computer's debug key works, but no other computer can build an update for it.
tasks.matching { it.name == "packageRelease" }.configureEach {
    doFirst { if (signing.isEmpty()) logger.warn("Kere: no signing/keystore.properties, so this release is signed with the debug key. See README, Signing.") }
}

dependencies {
    implementation(project(":money"))
    implementation(project(":capture"))
    implementation(project(":importer"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.work.runtime)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    debugImplementation(libs.compose.ui.test.manifest)
}
