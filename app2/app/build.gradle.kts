import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.dxjzjj.kgconcept.autosign"
    // miuix 0.9.5 requires compiling against API 37.2.
    compileSdkVersion("android-37.2")
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.dxjzjj.kgconcept.autosign"
        minSdk = 26
        targetSdk = 36
        versionCode = 43
        versionName = "3.0.0"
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
    // Miuix 0.9.5 ships the real glass pipeline (lens refraction, vibrancy,
    // edge lighting). miuix-glass pulls in miuix-blur, miuix-material and
    // miuix-ui at the same version.
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc06")
    implementation("top.yukonga.miuix.kmp:miuix-preference-android:0.9.5-rc06")
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:0.9.5-rc06")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:0.9.5-rc06")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("dev.ffmpegkit-maintained:ffmpeg-kit-audio:8.1.9")
    // XZ reader for the Kugou public key asset (0BSD licensed).
    implementation(files(rootProject.file("app/libs/xz-1.10.jar")))
    compileOnly(files(rootProject.file("../tools/xposed-api-82.jar")))
    testImplementation("junit:junit:4.13.2")
}
