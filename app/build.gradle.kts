plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "io.github.boulea7.spatialfiles"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.boulea7.spatialfiles"
        // Vibe Lab cloud rule: minSdk <= 35. 32 is the team-verified floor for
        // PICO Spatial SDK 6.3.x (same BOM used by the cloud-proven sibling apps).
        minSdk = 32
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        ndk { abiFilters.add("arm64-v8a") }
        androidResources { noCompress += listOf(".bundle", ".glb", ".ktx", ".usdz") }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            // Vibe Lab signs every release APK with the platform key in the cloud.
            // By default (CI / cloud / plain `./gradlew assembleRelease`) NO signing
            // config is attached, so AGP emits app-release-unsigned.apk and the build
            // never needs a keystore or any secret.
            //
            // Local headset testing only:
            //   ./gradlew assembleRelease -Pvibelab.localDebugSigning=true
            // This signs the release variant with the auto-generated Android debug
            // keystore (signingConfigs.debug), producing app-release.apk that can be
            // `adb install`-ed on a headset. The flag defaults OFF and is never set
            // by .github/workflows/ci.yml or the Vibe Lab cloud build.
            if ((project.findProperty("vibelab.localDebugSigning") as? String)?.toBoolean() == true) {
                signingConfig = signingConfigs.getByName("debug")
            }
        }
    }

    // Keep native arm64-v8a .so libraries uncompressed and 16 KB ELF page-aligned
    // (Android 16 / PICO Space Pro / Vibe Lab starter checker enforces p_align >= 0x4000).
    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    compileOptions {
        // Cloud builds run JDK 17; bytecode targets must stay <= 17. 11 is the
        // team-verified safe baseline for the PICO Spatial Compose stack.
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
    }

    testOptions {
        // Robolectric screenshot tests need the merged manifest/resources and
        // the real Android asset pipeline on the unit-test classpath.
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.documentfile)
    implementation(platform(libs.spatial.bom))
    implementation(libs.spatial.core)
    implementation(libs.spatial.foundation)
    implementation(libs.spatial.ui.platform)
    implementation(libs.spatial.ui.foundation)
    implementation(libs.spatial.ui.design)
    implementation(libs.spatial.ui.sense)
    implementation(libs.spatial.ui.tracking)

    // JVM Compose screenshot pipeline for the real store screens
    // (app/src/test/kotlin/io/github/boulea7/spatialfiles/screenshot/).
    // Roborazzi hosts the real inner Compose content in a Robolectric runner and
    // writes PNGs; every artifact here is testImplementation only and never
    // reaches the debug/release APK.
    testImplementation(libs.junit)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}

// Directory the screenshot tests write real-*.png into. The recordStoreScreens
// task points it at store/screens (committed store assets); plain
// testDebugUnitTest runs keep the default under app/build/store-screens so the
// normal unit-test task never mutates tracked store images.
val storeScreensDir: String =
    (project.findProperty("storeScreensDir")?.toString()
        ?: layout.buildDirectory.dir("store-screens").get().asFile.absolutePath)

tasks.withType<Test>().configureEach {
    // Robolectric's interceptors reflect on JDK internals (FileDescriptor etc.)
    // when running on JDK 21; open the modules they touch.
    jvmArgs(
        "--add-opens=java.base/java.io=ALL-UNNAMED",
        "--add-opens=java.base/java.lang=ALL-UNNAMED",
        "--add-opens=java.base/java.util=ALL-UNNAMED",
    )
    // Roborazzi only rasterizes when the task type is Record/Verify; without
    // the Roborazzi Gradle plugin these properties are not set and
    // captureRoboImage() silently no-ops. The screenshot tests always capture
    // (their assertions fail if no PNG is produced).
    systemProperty("roborazzi.test.record", "true")
    if (name == "testDebugUnitTest") {
        systemProperty("store.screens.dir", storeScreensDir)
    }
}

// Convenience entry point: render only the Roborazzi store-screen tests and
// write the PNGs straight into store/screens/. Usage:
//   JAVA_HOME=... ANDROID_HOME=... ./gradlew :app:recordStoreScreens
tasks.register<Test>("recordStoreScreens") {
    group = "store"
    description = "Render the real SpatialFiles Compose screens on the JVM into store/screens/real-*.png."
    val unitTest = tasks.named("testDebugUnitTest").get() as Test
    testClassesDirs = unitTest.testClassesDirs
    classpath = unitTest.classpath
    workingDir = project.projectDir
    useJUnit()
    filter {
        includeTestsMatching("io.github.boulea7.spatialfiles.screenshot.*")
    }
    systemProperty("store.screens.dir", rootProject.file("store/screens").absolutePath)
    jvmArgs("-Xmx2048m", "-Dfile.encoding=UTF-8")
    testLogging {
        events(org.gradle.api.tasks.testing.logging.TestLogEvent.PASSED,
            org.gradle.api.tasks.testing.logging.TestLogEvent.FAILED,
            org.gradle.api.tasks.testing.logging.TestLogEvent.SKIPPED)
        showStandardStreams = true
    }
}

// Required by PICO Spatial BOM so upstream Compose UI artifacts do not collide with Spatial UI.
configurations.all {
    resolutionStrategy {
        exclude("androidx.compose.ui", "ui")
        exclude("androidx.compose.ui", "ui-graphics")
        exclude("androidx.compose.ui", "ui-text")
        exclude("androidx.compose.foundation", "foundation")
    }
}
