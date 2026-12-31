import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.kapt")
}

// Secrets come from local.properties (not committed) or environment variables.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val statsTrackKey: String =
    localProperties.getProperty("stats.track.key") ?: System.getenv("NURA_STATS_TRACK_KEY") ?: ""
val googleWebClientId: String =
    localProperties.getProperty("google.web.client.id") ?: System.getenv("NURA_GOOGLE_WEB_CLIENT_ID") ?: ""
val authBaseUrl: String =
    localProperties.getProperty("auth.base.url") ?: System.getenv("NURA_AUTH_BASE_URL") ?: ""

// Release signing key: key.properties and *.jks / *.keystore are git-ignored, never committed.
val keyProperties = Properties().apply {
    val file = rootProject.file("key.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val sharedSigning: Triple<File, String, String>? = run {
    val storeFile = keyProperties.getProperty("storeFile")
        ?.takeIf { it.isNotBlank() }
        ?.let { rootProject.file(it) }
        ?.takeIf { it.exists() }
    val storePassword = keyProperties.getProperty("storePassword")?.takeIf { it.isNotBlank() }
    val keyAlias = keyProperties.getProperty("keyAlias")?.takeIf { it.isNotBlank() }
    if (storeFile != null && storePassword != null && keyAlias != null) {
        Triple(storeFile, storePassword, keyAlias)
    } else {
        null
    }
}

android {
    namespace = "com.nurababy.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nurababy.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "STATS_TRACK_KEY", "\"$statsTrackKey\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
        buildConfigField("String", "AUTH_BASE_URL", "\"$authBaseUrl\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets {
        // Exposes the Room schema JSON files to instrumented migration tests.
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }

    // debug and release share one keystore so a single SHA-1 works for Google sign-in everywhere.
    signingConfigs {
        sharedSigning?.let { (file, password, alias) ->
            create("shared") {
                storeFile = file
                storePassword = password
                keyAlias = alias
                keyPassword = keyProperties.getProperty("keyPassword")?.takeIf { it.isNotBlank() }
                    ?: password
            }
        }
    }

    buildTypes {
        if (sharedSigning != null) {
            getByName("debug") {
                signingConfig = signingConfigs.getByName("shared")
            }
            getByName("release") {
                signingConfig = signingConfigs.getByName("shared")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

kapt {
    correctErrorTypes = true
    arguments {
        arg("room.schemaLocation", "$projectDir/schemas")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.00")
    implementation(composeBom)

    implementation("androidx.activity:activity-compose:1.12.0")
    implementation("androidx.activity:activity-ktx:1.12.0")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    kapt("androidx.room:room-compiler:2.8.4")

    debugImplementation("androidx.compose.ui:ui-tooling")
    // Keeps kotlinx-serialization-core in line with the 1.8.1 json parser used by room-testing's
    // schema reader (lifecycle-viewmodel-savedstate pulls 1.7.3 for the debug classpath).
    debugImplementation("org.jetbrains.kotlinx:kotlinx-serialization-core:1.8.1")
    testImplementation("junit:junit:4.13.2")

    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.room:room-testing:2.8.4")
}
