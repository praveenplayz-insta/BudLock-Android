plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.budlock.demo"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.budlock.demo"
        minSdk = 26
        // Deliberately 31 (Android 12): Android 13+ only lets apps built for Android 12 or older
        // call BluetoothAdapter.disable(). BudLock uses it to release the buds after a correct code.
        targetSdk = 31
        versionCode = 5
        versionName = "0.5"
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
    testImplementation("junit:junit:4.13.2")
}
