plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.benbrowser"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.benbrowser"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "2.0.0"

        val buildEpoch = System.currentTimeMillis()
        buildConfigField("long", "BUILD_TIME", "${buildEpoch}L")

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        getByName("debug") {
            val ksFile = rootProject.file("keystore/debug.keystore")
            if (ksFile.exists()) {
                storeFile = ksFile
                storePassword = "androiddebugkey"
                keyAlias = "androiddebugkey"
                keyPassword = "androiddebugkey"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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

    androidResources {
        // Keep _locales directory inside bundled WebExtensions (AAPT ignores _* by default)
        ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:!CVS:!thumbs.db:!picasa.ini:!*~"
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")

    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")

    // Standalone Mozilla GeckoView Engine (WebRender GPU + SurfaceView)
    implementation("org.mozilla.geckoview:geckoview-arm64-v8a:157.0.20261005135250")
}
