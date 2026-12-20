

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
# EdgeToEdge.enable(ComponentActivity, ...) 的參數型別若被混淆（例如變成 Lat;），
# Play Console 會比對不到官方簽名而顯示「可能不會向所有使用者顯示無邊框畫面」
-keepnames class androidx.activity.ComponentActivity
