import java.util.Properties

plugins {
    id("com.google.gms.google-services")
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val pushTest = providers.gradleProperty("royPushTest").orNull == "true"

// Only the app-scoped client registration key belongs in the two Firebase builds.
val localProps = Properties()
rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { localProps.load(it) }
val pushAppKey = providers.environmentVariable("ROY7_PUSH_APP_KEY")
    .orElse(providers.gradleProperty("roy7PushAppKey"))
    .getOrElse(localProps.getProperty("roy7PushAppKey", "")).trim()
val keyReady = pushAppKey.matches(Regex("[0-9a-fA-F]{64}"))
val clientKey = if (keyReady) pushAppKey else ""
val requirePushKey = tasks.register("requireRoyPushKey") {
    doLast {
        check(keyReady) { "Set ROY7_PUSH_APP_KEY or roy7PushAppKey for Push ID 17" }
    }
}
tasks.matching { it.name == "preReleaseBuild" || (pushTest && it.name == "preDebugBuild") }
    .configureEach { dependsOn(requirePushKey) }

android {
    namespace = "com.orbitstrike.game"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.orbitstrike.game"
        minSdk = 24
        targetSdk = 36
        versionCode = 6
        versionName = "2.1.1"
        manifestPlaceholders["admobAppId"] = "ca-app-pub-4389180719495550~9577225546"
    }

    buildTypes {
        debug {
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
            val debugKey = if (pushTest) clientKey else ""
            buildConfigField("String", "ROY7_PUSH_APP_KEY", "\"$debugKey\"")
            if (!pushTest) applicationIdSuffix = providers.gradleProperty("royTestSuffix").orElse(".test2").get()
        }
        release {
            buildConfigField("String", "ROY7_PUSH_APP_KEY", "\"$clientKey\"")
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

}

kotlin { jvmToolchain(17) }

tasks.withType<com.google.gms.googleservices.GoogleServicesTask>().configureEach {
    if (name.contains("Debug")) {
        if (!pushTest) enabled = false
    }
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-messaging")
    implementation("androidx.work:work-runtime-ktx:2.10.5")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation(project(":interhostAds"))
    implementation("com.google.android.gms:play-services-ads:25.6.0")
    implementation("com.google.android.ump:user-messaging-platform:4.0.0")
    implementation("com.yandex.android:mobileads:8.8.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
