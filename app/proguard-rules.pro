# Keep JNA classes for Vosk native bridge
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-keep interface * extends com.sun.jna.Library { *; }
-keepclassmembers class * implements com.sun.jna.Structure { *; }
-dontwarn java.awt.**
-dontwarn java.beans.**

# Keep Vosk native bindings
-keep class org.vosk.** { *; }

# Keep ML Kit Translate & Language ID
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# Keep Kotlin coroutines & app data models
-dontwarn kotlinx.coroutines.**
-keep class com.voxlive.captions.data.model.** { *; }

# Keep NewPipeExtractor, Rhino JS engine, Jsoup, NanoJSON
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-keep class org.schabi.newpipe.extractor.** { *; }
-keep class org.jsoup.** { *; }
-keep class com.grack.nanojson.** { *; }
-dontwarn org.mozilla.javascript.tools.**
-dontwarn org.mozilla.javascript.**
-dontwarn org.schabi.newpipe.**
-dontwarn javax.annotation.**
-dontwarn org.jspecify.annotations.**
-dontwarn org.jetbrains.annotations.**
-dontwarn com.google.errorprone.**
-dontwarn com.google.j2objc.**
-dontwarn org.checkerframework.**
-dontwarn org.codehaus.mojo.animal_sniffer.**

# OkHttp / Okio / TLS optional providers
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**

# Keep Media3 ExoPlayer reflective factories
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.ui.** { *; }
-dontwarn androidx.media3.**

# Keep Sherpa-ONNX neural TTS JNI bridge
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**

# Keep FFmpegKit 8.1 LTS + smart-exception
-keep class com.arthenica.ffmpegkit.** { *; }
-keep class com.arthenica.smartexception.** { *; }
-dontwarn com.arthenica.**
