plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.services)
}

val djangoDevelopmentBaseUrl = providers.gradleProperty("zrouterDjangoBaseUrl")
    .orElse("http://192.168.1.106:8080/")
    .get()
val djangoReleaseBaseUrl = providers.gradleProperty("zrouterDjangoReleaseBaseUrl")
    .orElse("https://api.example.invalid")
    .get()

android {
    namespace = "com.zrouter.gps"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.zrouter.gps"
        minSdk = 34
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "DJANGO_BASE_URL", "\"$djangoReleaseBaseUrl\"")
        manifestPlaceholders["usesCleartextTraffic"] = "false"
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            buildConfigField("String", "DJANGO_BASE_URL", "\"$djangoDevelopmentBaseUrl\"")
            manifestPlaceholders["usesCleartextTraffic"] = "true"
        }
        release {
            isMinifyEnabled = false
            buildConfigField("String", "DJANGO_BASE_URL", "\"$djangoReleaseBaseUrl\"")
            manifestPlaceholders["usesCleartextTraffic"] = "false"
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {

    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.drawerlayout)
    implementation(libs.constraintlayout)
    implementation(libs.socket.io)
    implementation(libs.okhttp)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.gson)
    implementation(libs.osmdroid)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}