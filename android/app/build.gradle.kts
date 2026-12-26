plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseKeystore = rootProject.file("keystore/agh-release.jks")
// 签名口令只从环境变量读取，不写进仓库
val keystorePass = System.getenv("AGH_KEYSTORE_PASS")
val keyPass = System.getenv("AGH_KEY_PASS") ?: keystorePass
val canSignRelease = releaseKeystore.exists() && !keystorePass.isNullOrBlank()

android {
    namespace = "top.ozero.aghmanage"
    compileSdk = 35

    defaultConfig {
        applicationId = "top.ozero.aghmanage"
        minSdk = 24
        targetSdk = 35
        versionCode = 44
        // 客户端版本独立于插件版本号演进
        versionName = "0.1.27"
    }

    signingConfigs {
        if (canSignRelease) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = keystorePass
                keyAlias = System.getenv("AGH_KEY_ALIAS") ?: "agh"
                keyPassword = keyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            if (canSignRelease) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("at.favre.lib:bcrypt:0.10.2")

    testImplementation("junit:junit:4.13.2")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
