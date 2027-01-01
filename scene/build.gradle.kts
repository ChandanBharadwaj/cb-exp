plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "kere.scene"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    defaultConfig {
        minSdk = 29
        consumerProguardFiles("consumer-rules.pro")
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.filament)
    testImplementation(libs.junit)
}
