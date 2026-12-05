import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val embeddedDebugKeystoreB64 = """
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
""".trimIndent().replace("\n", "")

val resolvedKeystoreFile: File = run {
    val repoKs = file("debug.keystore")
    if (repoKs.exists() && repoKs.length() > 0L) {
        repoKs
    } else {
        val generatedKs = layout.buildDirectory.file("signing/fixed-debug.keystore").get().asFile
        if (!generatedKs.exists() || generatedKs.length() == 0L) {
            generatedKs.parentFile.mkdirs()
            generatedKs.writeBytes(Base64.getDecoder().decode(embeddedDebugKeystoreB64))
        }
        generatedKs
    }
}

android {
    namespace = "app.s0me1.bitrate"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.s0me1.bench.materialdisk"
        minSdk = 27
        targetSdk = 35
        versionCode = 6
        versionName = "1.1.1"
    }

    signingConfigs {
        create("fixedDebug") {
            storeFile = resolvedKeystoreFile
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        val fixedSigning = signingConfigs.getByName("fixedDebug")
        debug {
            signingConfig = fixedSigning
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = fixedSigning
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    lint {
        checkReleaseBuilds = false
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3:1.4.0-alpha15")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.3")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
