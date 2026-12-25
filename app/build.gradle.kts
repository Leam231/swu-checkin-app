plugins {
    id("com.android.application")
}

android {
    namespace = "com.leam.swucheckin"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.leam.swucheckin"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.work:work-runtime:2.9.1")
}
