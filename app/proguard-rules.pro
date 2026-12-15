# Keep JNA classes for Vosk native bridge
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-keep interface * extends com.sun.jna.Library { *; }
-keepclassmembers class * implements com.sun.jna.Structure { *; }
-dontwarn java.awt.**

# Keep Vosk classes
-keep class org.vosk.** { *; }

# Keep ML Kit Translate & Language ID
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# Keep AndroidX DataStore / Coroutines
-dontwarn kotlinx.coroutines.**

# Rules for NewPipeExtractor (Rhino JS engine)
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-dontwarn org.schabi.newpipe.**
