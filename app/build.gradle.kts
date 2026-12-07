plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.volya.vpn"
    compileSdk = 36

    defaultConfig {
        // Differs from `namespace` on purpose: com.volya.vpn is taken on Google Play,
        // so the published package is com.volyavpn.app. The namespace only names the
        // R/BuildConfig classes and stays put to avoid moving every source file.
        applicationId = "com.volyavpn.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 13
        versionName = "1.0.12"

        // Web (server) OAuth client ID used to request a Google ID token for the
        // backend. Set GOOGLE_SERVER_CLIENT_ID in gradle.properties (or ~/.gradle/
        // gradle.properties). Must be one of the server's GOOGLE_CLIENT_IDS.
        buildConfigField(
            "String",
            "GOOGLE_SERVER_CLIENT_ID",
            "\"${project.findProperty("GOOGLE_SERVER_CLIENT_ID") ?: ""}\""
        )

        // The single Google Play subscription product id (its base plans are the
        // monthly/annual/two-year tiers). Matches the backend's PLAY_PRODUCT_ID.
        // Set PLAY_PRODUCT_ID in gradle.properties; defaults to "premium".
        buildConfigField(
            "String",
            "PLAY_PRODUCT_ID",
            "\"${project.findProperty("PLAY_PRODUCT_ID") ?: "premium"}\""
        )
    }

    signingConfigs {
        // Self-signed release key. Credentials come from gradle properties
        // (root gradle.properties is gitignored, or ~/.gradle/gradle.properties) —
        // never hard-code them here. Keep the .jks file OUTSIDE version control.
        create("release") {
            val storePath = project.findProperty("RELEASE_STORE_FILE") as String?
            if (storePath != null) {
                storeFile = file(storePath)
                storePassword = project.findProperty("RELEASE_STORE_PASSWORD") as String?
                keyAlias = project.findProperty("RELEASE_KEY_ALIAS") as String?
                keyPassword = project.findProperty("RELEASE_KEY_PASSWORD") as String?
            }
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            buildConfigField("String[]", "API_BASE_URLS", "{\"http://10.0.2.2:4000\"}")
        }
        release {
            buildConfigField(
                "String[]",
                "API_BASE_URLS",
                "{\"https://feed.littleplanespotter.com\", \"https://volyavpn.com\"}"
            )
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Only sign with the release key when its properties are configured,
            // so builds without the keystore (e.g. CI lint) still configure.
            if (project.hasProperty("RELEASE_STORE_FILE")) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            // WireGuard ships native .so files. Modern AGP defaults to
            // extractNativeLibs="false" (uncompressed, page-aligned libs inside the
            // APK), which some Android 10/11 package installers reject when
            // sideloading with a bare "App not installed". Legacy packaging
            // compresses them and is installed/extracted the old way, which those
            // installers accept. Costs a little APK size; safe on all API levels.
            useLegacyPackaging = true
        }
    }
}

dependencies {
    // Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.ui.tooling)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.moshi)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.moshi)
    ksp(libs.moshi.codegen)

    // Security
    implementation(libs.androidx.security.crypto)

    // Google Sign-In via Credential Manager
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    // Google Play Billing (in-app subscriptions)
    implementation(libs.billing.ktx)

    // Firebase / Google Analytics — BOM keeps Firebase artifact versions aligned.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)

    // AmneziaWG tunnel — vendored prebuilt AAR built from amnezia-vpn/amneziawg-android
    // (not published to Maven/JitPack). Flat AARs don't carry POM transitives, so the
    // tunnel module's runtime deps are declared explicitly.
    implementation(files("libs/amneziawg-tunnel.aar"))
    implementation("androidx.annotation:annotation:1.9.1")
    implementation("androidx.collection:collection:1.4.5")

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.test.manifest)
}
