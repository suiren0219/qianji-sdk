plugins {
    id("com.android.application")
}

android {
    namespace = "com.qianji.sdk.smoke"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.qianji.sdk.smoke"
        minSdk = 26
        targetSdk = 35
        versionCode = 20261129
        versionName = "20261129"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

dependencies {
    implementation("com.qianji.sdk:qianji-sdk-android:20261129233546")
}
