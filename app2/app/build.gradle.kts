import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.dxjzjj.kgconcept.autosign"
    compileSdk = 37
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.dxjzjj.kgconcept.autosign"
        minSdk = 26
        targetSdk = 36
        versionCode = 6
        versionName = "2.3.1"
    }

    signingConfigs {
        create("module") {
            storeFile = rootProject.file("../module/.signing/module.jks")
            storePassword = "kg-autosign-build"
            keyAlias = "kg-autosign"
            keyPassword = "kg-autosign-build"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("module")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_17
        }
    }

    buildFeatures {
        compose = true
    }

    // The KGM/VPR decoder needs the 78 MiB mask table; it ships xz-compressed
    // and is expanded once into app-private storage at first use.
    androidResources {
        noCompress += "mask"
    }

    packaging {
        resources.excludes += setOf("META-INF/*.version", "META-INF/*.kotlin_module")
    }
}

dependencies {
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.0")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.0")
    implementation("androidx.compose.foundation:foundation:1.10.5")
    implementation("androidx.compose.ui:ui:1.10.5")
    implementation("androidx.compose.runtime:runtime:1.10.5")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("dev.ffmpegkit-maintained:ffmpeg-kit-audio:8.1.9")
    // XZ container reader used to expand assets/kgm.mask (0BSD licensed).
    implementation(files(rootProject.file("app/libs/xz-1.10.jar")))
    compileOnly(files(rootProject.file("../tools/xposed-api-82.jar")))
    testImplementation("junit:junit:4.13.2")
}

