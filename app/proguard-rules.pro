# KOKORO Release ProGuard / R8 Rules
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Firestore Data Models & Enums
-keepclassmembers class com.example.data.** {
    <fields>;
    <init>(...);
    *;
}
-keep class com.example.data.** { *; }

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Stream WebRTC Android
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# Credential Manager & Google Identity
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
