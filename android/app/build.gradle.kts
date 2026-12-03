plugins {
    id("com.android.application")
}

android {
    namespace = "com.noirmd.brickup"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.noirmd.brickup"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1"
    }

    signingConfigs {
        val keystorePath = System.getenv("BRICKUP_KEYSTORE_FILE")
        if (keystorePath != null && file(keystorePath).exists()) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("BRICKUP_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("BRICKUP_KEY_ALIAS")
                keyPassword = System.getenv("BRICKUP_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isDebuggable = false
            val releaseConfig = signingConfigs.findByName("release")
            if (releaseConfig != null) {
                signingConfig = releaseConfig
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
