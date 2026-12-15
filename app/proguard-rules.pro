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
