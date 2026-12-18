import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Versión: la del archivo VERSION de la raíz (se puede forzar con -PversionName=0.3.0).
val nombreVersion = (findProperty("versionName") as String?)
    ?: rootProject.file("VERSION").readText().trim()
val codigoVersion = nombreVersion.split(".").map { it.toIntOrNull() ?: 0 }
    .let { (it.getOrElse(0) { 0 } * 10000) + (it.getOrElse(1) { 0 } * 100) + it.getOrElse(2) { 0 } }

// Clave de firma fija: el archivo está en el repo y la contraseña es un secreto de GitHub.
// Sin la contraseña (por ejemplo en un PR) se firma con la clave debug.
val claveFirma: String? = System.getenv("ANILLO_KEY_PASSWORD")?.trim()?.takeIf { it.isNotEmpty() }

android {
    namespace = "app.anillo"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.anillo"
        minSdk = 26
        targetSdk = 35
        versionCode = codigoVersion
        versionName = nombreVersion
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("keystore/anillo-release.p12")
            storeType = "pkcs12"
            storePassword = claveFirma
            keyAlias = "anillo"
            keyPassword = claveFirma
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (claveFirma != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(project(":core"))

    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    // Copia en Google Sheets: permiso de Google y trabajo en segundo plano.
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    val room = "2.6.1"
    implementation("androidx.room:room-runtime:$room")
    implementation("androidx.room:room-ktx:$room")
    ksp("androidx.room:room-compiler:$room")
}
