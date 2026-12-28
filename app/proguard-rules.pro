# Keep WebView JS <-> Kotlin bridge intact during R8/ProGuard shrinking
-keepclassmembers class com.orbitstrike.game.MainActivity$AndroidAdsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface
-keepattributes *Annotation*

# Google Mobile Ads
-keep class com.google.android.gms.ads.** { *; }
-dontwarn com.google.android.gms.ads.**

# Google UMP Consent SDK
-keep class com.google.android.ump.** { *; }
-dontwarn com.google.android.ump.**

# Yandex Mobile Ads (if enabled)
-keep class com.yandex.mobile.ads.** { *; }
-dontwarn com.yandex.mobile.ads.**
