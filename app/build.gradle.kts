import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.sags.german"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.sags.german"
        minSdk = 26
        targetSdk = 34
        versionCode = 4
        versionName = "1.3"
        // GitHub repo (owner/name) that hosts sentences and releases, set in gradle.properties
        buildConfigField("String", "UPDATE_REPO", "\"${project.findProperty("sags.repo") ?: ""}\"")
    }

    signingConfigs {
        create("release") {
            // key and passwords live only on this PC (local.properties + app/sags-release.jks, both git-ignored)
            val local = Properties().apply {
                rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
            }
            storeFile = file("sags-release.jks")
            storePassword = local.getProperty("sags.storePassword", "")
            keyAlias = "sags"
            keyPassword = local.getProperty("sags.keyPassword", "")
        }
    }

    buildTypes {
        release {
            // R8 stays off: the Anthropic SDK uses Jackson reflection.
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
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
        resources {
            excludes += setOf(
                "META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/INDEX.LIST",
                "META-INF/*.kotlin_module",
                "META-INF/versions/9/previous-compilation-data.bin",
            )
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Official Anthropic SDK (Claude grading + sentence generation)
    implementation("com.anthropic:anthropic-java:3.3.0")

    testImplementation("junit:junit:4.13.2")
}
