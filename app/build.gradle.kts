plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "io.m365"
    compileSdk = 35
    defaultConfig {
        applicationId = "io.m365.telemetry"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "1.2"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

// Fail the build instead of shipping an APK that has no dashboard in it.
tasks.matching { it.name == "preBuild" }.configureEach {
    val dashboard = file("src/main/assets/index.html")
    doFirst {
        check(dashboard.isFile) { "Missing $dashboard. Run `npm ci && npm run build` and copy dist/index.html there." }
    }
}
