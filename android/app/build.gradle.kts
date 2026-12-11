import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseKeystoreBase64 = System.getenv("AQARI_RELEASE_KEYSTORE_BASE64")
val releaseStorePassword = System.getenv("AQARI_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = System.getenv("AQARI_RELEASE_KEY_ALIAS")
val releaseKeyPassword = System.getenv("AQARI_RELEASE_KEY_PASSWORD")
val releaseSigningReady = listOf(releaseKeystoreBase64, releaseStorePassword, releaseKeyAlias, releaseKeyPassword).all { !it.isNullOrBlank() }
val releaseKeystoreFile = if (releaseSigningReady) {
    layout.buildDirectory.file("aqari-release.jks").get().asFile.apply {
        parentFile.mkdirs()
        writeBytes(Base64.getDecoder().decode(releaseKeystoreBase64))
    }
} else null

android {
    namespace = "com.aqari.ai"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.aqari.ai"
        minSdk = 24
        targetSdk = 35
        versionCode = 101
        versionName = "1.01"
    }
    signingConfigs {
        if (releaseSigningReady) create("release") {
            storeFile = releaseKeystoreFile
            storePassword = releaseStorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            if (releaseSigningReady) signingConfig = signingConfigs.getByName("release")
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}


// Generate the launcher bitmap from the repository's original Aqari logo.
val prepareLauncherIcon by tasks.registering {
    val encodedLogo = layout.projectDirectory.file("src/main/assets/aqari-logo.jpg.b64")
    val launcherLogo = layout.projectDirectory.file("src/main/res/drawable-nodpi/aqari_launcher.jpg")
    inputs.file(encodedLogo)
    outputs.file(launcherLogo)
    doLast {
        val encoded = encodedLogo.asFile.readText().filterNot { it.isWhitespace() }
        launcherLogo.asFile.parentFile.mkdirs()
        launcherLogo.asFile.writeBytes(Base64.getDecoder().decode(encoded))
    }
}
tasks.named("preBuild").configure {
    dependsOn(prepareLauncherIcon)
}
