import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val keystore = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { f -> Properties().apply { f.inputStream().use(::load) } }

android {
    namespace = "com.orion.store"
    compileSdk = 37
    defaultConfig {
        applicationId = "app.mjstore.android"
        minSdk = 24
        targetSdk = 35
        versionCode = 13
        versionName = "5.3.0"
        // Include x86_64 alongside ARM ABIs for Waydroid, Chromebooks, and x86_64 Android devices
        // ABI splits below define the filters (Prism core is per-ABI)
    }
    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = rootProject.file(keystore.getProperty("storeFile"))
            storePassword = System.getenv("MJ_STORE_PASSWORD") ?: keystore.getProperty("storePassword")
            keyAlias = keystore.getProperty("keyAlias")
            keyPassword = System.getenv("MJ_KEY_PASSWORD") ?: System.getenv("MJ_STORE_PASSWORD") ?: keystore.getProperty("keyPassword")
            enableV1Signing = true
            enableV2Signing = true
        }
    }
    // ABI splits (5.2.0): libprism_mobile.so is 25-42 MB per ABI, so a universal APK
    // would carry ~104 MB of native core for one device. One APK per ABI instead;
    // arm64-v8a is the primary download. All splits keep the same versionCode (same release,
    // install-over works per ABI; OTA picks the asset matching the device ABI).
    // See docs/PRISM_BRIDGE.md.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures { compose = true; buildConfig = true; aidl = false }
    packaging {
        // MJ Store ships as a GitHub download, so the download size wins over install-time extraction of the .so files
        jniLibs.useLegacyPackaging = true
        // BouncyCastle data for algorithms Orion never touches (post-quantum Picnic tables, PKIX reviewer messages)
        resources.excludes += listOf("org/bouncycastle/pqc/**", "org/bouncycastle/x509/CertPathReviewerMessages*", "org/bouncycastle/pkix/CertPathReviewerMessages*")
    }
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3:1.5.0-beta01")
    implementation("androidx.compose.material3:material3-adaptive-navigation-suite:1.5.0-beta01")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    // Ready-made animation runtime (Airbnb Lottie, Apache-2.0, see CREDITS.md)
    implementation("com.airbnb.android:lottie-compose:6.7.1") {
        // Compose API needs neither AppCompat (only LottieAnimationView does)
        // nor okio 1.x (OkHttp already brings okio 3)
        exclude(group = "androidx.appcompat", module = "appcompat")
        exclude(group = "com.squareup.okio", module = "okio")
    }
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
    implementation("com.squareup.okhttp3:okhttp:5.5.0")
    implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:5.5.0")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("io.github.iamr0s:Dhizuku-API:2.6.0")
    // Built-in wireless ADB: installs as the shell user, which skips the unverified-developer 24-hour wait
    implementation("com.github.MuntashirAkon:libadb-android:3.1.1")
    implementation("org.bouncycastle:bcpkix-jdk15to18:1.81")
    implementation("org.conscrypt:conscrypt-android:2.7.0")
    implementation("androidx.fragment:fragment:1.8.9")
    // Prism Rust core (docs/PRISM_BRIDGE.md): UniFFI bindings call through JNA;
    // rustls-platform-verifier is the Kotlin half of the core's TLS certificate
    // check. Versions match Prism's mobile/android (jna 5.19.1 in its
    // libs.versions.toml; rustls 0.2.0 = rustls-platform-verifier-android crate
    // in Prism's Cargo.lock). Apache-2.0 / MIT-or-Apache-2.0, see CREDITS.md.
    implementation("net.java.dev.jna:jna:5.19.1") { artifact { type = "aar" } }
    implementation("org.rustls:rustls-platform-verifier:0.2.0")
    // The generated UniFFI bindings use coroutines directly (suspend functions).
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation("junit:junit:4.13.2")
    // Screenshot harness (ShotsTest): ./gradlew :app:testDebugUnitTest --tests "*ShotsTest*" -Pshots
    testImplementation(platform("androidx.compose:compose-bom:2026.09.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("org.robolectric:robolectric:4.17")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.76.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.76.0")
}

// conscrypt-android's JNI only exists on devices; under Robolectric it shadows the JVM Conscrypt Robolectric ships and every test fails to boot
configurations.configureEach { if (name.endsWith("UnitTestRuntimeClasspath")) exclude(group = "org.conscrypt", module = "conscrypt-android") }

tasks.withType<Test>().configureEach {
    systemProperty("roborazzi.test.record", "true")
    systemProperty("orion.shots", providers.gradleProperty("shots").getOrElse(""))
}

kotlin {
    compilerOptions {
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "androidx.compose.animation.ExperimentalSharedTransitionApi",
            "kotlinx.coroutines.ExperimentalCoroutinesApi",
        )
    }
}
