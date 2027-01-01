# DroidDive R8 keep rules. Tujuan: shrink + obfuscate aman, fitur tidak rusak.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Nama kelas sendiri dipertahankan (reflection/plugin/mini-app/log crash), isi tetap di-shrink.
-keepnames class com.wangzan101.mika.** { *; }

# kotlinx.serialization: serializer dicari lewat companion/reflection.
-keep @kotlinx.serialization.Serializable class ** { *; }
-keepclassmembers class ** {
    @kotlinx.serialization.SerialName <fields>;
    static **$Companion Companion;
}
-keepclasseswithmembers class ** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class **$$serializer { *; }
-keepclassmembers class **$$serializer { *; }
-dontwarn kotlinx.serialization.**

# JNI: method native dan kelas yang dipanggil dari native.
-keepclasseswithmembernames class * { native <methods>; }
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class org.webrtc.** { *; }
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class com.googlecode.tesseract.android.** { *; }
-keep class cz.adaptech.tesseract4android.** { *; }
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**
-dontwarn org.webrtc.**
-dontwarn com.google.mlkit.**
-dontwarn com.googlecode.tesseract.android.**
-dontwarn cz.adaptech.tesseract4android.**

# WebView bridge terminal/mini-app.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Enum & Parcelable dicari lewat nama/CREATOR.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# Compose/OkHttp/protobuf membawa consumer rules sendiri; jaga yang reflektif.
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keep class com.google.protobuf.** { *; }
-dontwarn com.google.protobuf.**
