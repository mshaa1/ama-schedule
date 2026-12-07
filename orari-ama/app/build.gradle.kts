plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "it.orari.ama"
    compileSdk = 35

    defaultConfig {
        applicationId = "it.orari.ama"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "1.8.2"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Firmata con la chiave di debug: è un'app personale installata a mano.
            signingConfig = signingConfigs.getByName("debug")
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

dependencies {
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    testImplementation("junit:junit:4.13.2")
}
