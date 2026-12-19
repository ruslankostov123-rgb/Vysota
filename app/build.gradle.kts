plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.ruslan.vysota"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.ruslan.vysota"
        minSdk = 26
        targetSdk = 34
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.0." + (System.getenv("GITHUB_RUN_NUMBER") ?: "1")
    }

    // Один и тот же ключ на каждой сборке, чтобы новые версии ставились поверх старой.
    signingConfigs {
        create("vysota") {
            storeFile = file("vysota.jks")
            storePassword = "vysota123"
            keyAlias = "vysota"
            keyPassword = "vysota123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("vysota")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
