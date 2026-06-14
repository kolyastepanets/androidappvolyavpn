# Moshi
-keep class com.volya.vpn.data.api.dto.** { *; }
-keepclassmembers class com.volya.vpn.data.api.dto.** { *; }

# Retrofit
-keepattributes Signature
-keepattributes *Annotation*
-keep class retrofit2.** { *; }
-keepclasseswithmembers class * {
    @retrofit2.http.* <methods>;
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**

# WireGuard
-keep class com.wireguard.** { *; }
