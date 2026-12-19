

# R8 rules for Kotlin Coroutines & Coil
-dontwarn kotlinx.coroutines.**
-keepattributes *Annotation*,InnerClasses,Signature,EnclosingMethod

# Preserve source file names and line numbers for Google Play Console crash reports
-keepattributes SourceFile,LineNumberTable

# Keep annotated classes and members
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Keep AndroidX EdgeToEdge names so Play Console recognizes official compatibility shims
-keep class androidx.activity.EdgeToEdge { *; }
-keepnames class androidx.activity.EdgeToEdge** { *; }
-keepnames class androidx.activity.SystemBarStyle** { *; }
