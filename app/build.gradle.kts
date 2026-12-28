plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.orbitstrike.game"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.orbitstrike.game"
        minSdk = 24
        targetSdk = 36
        versionCode = 4
        versionName = "2.0.1"
        buildConfigField("boolean", "ADS_ENABLED", "false")
    }

    buildTypes {
        debug {
            applicationIdSuffix = providers.gradleProperty("royTestSuffix").orElse(".test2").get()
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        buildConfig = true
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
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("com.google.android.gms:play-services-ads:23.6.0")
    implementation("com.google.android.ump:user-messaging-platform:3.1.0")
    // Для Казахстана / СНГ можно раскомментировать медиацию Yandex Ads:
    // implementation("com.yandex.android:mobileads:7.9.0")
    // implementation("com.yandex.ads.mediation:mobileads-google:23.6.0.0")
}
