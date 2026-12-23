plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

repositories {
    google()
    mavenCentral()
}

val appVersion = providers.gradleProperty("phone3dmouseVersion").get()

// 配布用APKの署名。環境変数がなければ署名なしになる (docs/development.md 参照)
val keystorePath: String? = System.getenv("PHONE3DMOUSE_KEYSTORE")

android {
    namespace = "phone3dmouse.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.krsw.phone3dmouse"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersion.split('.').map(String::toInt).let { (a, b, c) -> a * 10000 + b * 100 + c }
        versionName = appVersion
    }

    if (keystorePath != null) {
        signingConfigs.create("release") {
            storeFile = file(keystorePath)
            storePassword = System.getenv("PHONE3DMOUSE_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("PHONE3DMOUSE_KEY_ALIAS")
            keyPassword = System.getenv("PHONE3DMOUSE_KEYSTORE_PASSWORD")
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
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
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("junit:junit:4.13.2")
}
