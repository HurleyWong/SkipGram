plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val releaseVersion = providers.gradleProperty("releaseVersion").orElse("1.0.0").get()
val parts = releaseVersion.split(".").map(String::toInt)
require(parts.size == 3 && parts[0] in 0..2099 && parts.drop(1).all { it in 0..999 })
val localStore = rootProject.file(".local-signing/skipgram.p12")
val localPassword = rootProject.file(".local-signing/password")
val signingFile = System.getenv("SKIPGRAM_STORE_FILE") ?: localStore.takeIf { it.isFile }?.absolutePath
val password = if (System.getenv("SKIPGRAM_STORE_FILE") == null && localPassword.isFile)
    localPassword.readText().trim() else null

android {
    namespace = "com.hurleywong.skipgram"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.hurleywong.skipgram"
        minSdk = 26
        targetSdk = 35
        versionName = releaseVersion
        versionCode = parts[0] * 1_000_000 + parts[1] * 1000 + parts[2]
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    if (signingFile != null) {
        signingConfigs.create("distribution") {
            storeFile = file(signingFile)
            storePassword = System.getenv("SKIPGRAM_STORE_PASSWORD") ?: password
            keyAlias = System.getenv("SKIPGRAM_KEY_ALIAS") ?: "skipgram"
            keyPassword = System.getenv("SKIPGRAM_KEY_PASSWORD") ?: password
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName(if (signingFile == null) "debug" else "distribution")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.window:window:1.5.1")
    implementation("androidx.window:window-core:1.5.1")
    implementation("androidx.room:room-runtime:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("androidx.work:work-runtime-ktx:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("de.marhali:json5-java:3.0.0")
    implementation("com.google.re2j:re2j:1.8")
    testImplementation("junit:junit:4.13.2")
}
