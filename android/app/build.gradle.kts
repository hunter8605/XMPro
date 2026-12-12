import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Every APK — debug or release — is signed with the project keystore and uses
// the same applicationId. A build signed with any other key cannot upgrade an
// installed copy: Android treats it as a different app, so testing a build and
// then shipping the release left two icons and lost data. Credentials come from
// the environment (CI) or android/keystore.properties (local, not committed).
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}

fun signingValue(name: String): String? =
    System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: keystoreProperties.getProperty(name)?.takeIf { it.isNotBlank() }

val signingValues = mapOf(
    "storeFile" to signingValue("ANDROID_KEYSTORE_PATH"),
    "storePassword" to signingValue("ANDROID_KEYSTORE_PASSWORD"),
    "keyAlias" to signingValue("ANDROID_KEY_ALIAS"),
    "keyPassword" to signingValue("ANDROID_KEY_PASSWORD"),
)
val apkRequested = gradle.startParameter.taskNames.any { name ->
    val lowered = name.lowercase()
    lowered.contains("assemble") || lowered.contains("bundle") || lowered.contains("install")
}
if (apkRequested) {
    require(signingValues.values.all { !it.isNullOrBlank() }) {
        "Every APK must be signed with the project keystore, otherwise it cannot upgrade an installed copy. " +
            "Provide ANDROID_KEYSTORE_PATH, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS and ANDROID_KEY_PASSWORD, " +
            "or put them in android/keystore.properties."
    }
    require(file(signingValues.getValue("storeFile")!!).isFile) { "Signing keystore does not exist" }
}

android {
    namespace = "teikengstudio.xmpro"
    compileSdk = 35

    defaultConfig {
        applicationId = "teikengstudio.xmpro"
        minSdk = 24
        targetSdk = 35
        versionCode = 30
        versionName = "0.1.28"
        ndk { abiFilters += listOf("arm64-v8a") }
        resourceConfigurations += listOf("zh", "en")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources.excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1")
    }

    signingConfigs {
        if (signingValues.values.all { !it.isNullOrBlank() }) {
            create("project") {
                storeFile = file(signingValues.getValue("storeFile")!!)
                storePassword = signingValues.getValue("storePassword")
                keyAlias = signingValues.getValue("keyAlias")
                keyPassword = signingValues.getValue("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Same id and same key as release: installing a debug build upgrades
            // an installed copy in place instead of adding a second app.
            signingConfig = signingConfigs.findByName("project")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("project")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    testOptions {
        unitTests.all { it.useJUnitPlatform() }
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.navigation:navigation-compose:2.8.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("androidx.media3:media3-exoplayer:1.8.0")
    implementation("androidx.media3:media3-exoplayer-hls:1.8.0")
    implementation("androidx.media3:media3-session:1.8.0")
    implementation("androidx.media3:media3-datasource-okhttp:1.8.0")
    implementation("io.coil-kt:coil-compose:2.7.0")

    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("org.jetbrains.kotlin:kotlin-test:2.0.20")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.0")
    // Android supplies org.json at runtime; unit tests need a JVM implementation.
    testImplementation("org.json:json:20240303")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
