# RailFocus R8 / ProGuard rules

# Kotlinx Serialization (@Serializable models, Navigation type-safe routes, Backup JSON)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.hsr.railfocus.**$$serializer { *; }
-keepclassmembers class com.hsr.railfocus.** {
    *** Companion;
}
-keepclasseswithmembers class com.hsr.railfocus.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Navigation type-safe Screen routes
-keep class com.hsr.railfocus.ui.navigation.Screen** { *; }

# Keep domain enums used with valueOf()
-keepclassmembers enum com.hsr.railfocus.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Room databases & DAOs
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# AMap loads its renderer and overlay callbacks through JNI and reflection.
-keep class com.amap.api.** { *; }
-keep class com.autonavi.** { *; }
# The combined SDK references these only in its GNSS and APS location paths.
# Rail Focus uses its existing system and Play Services location providers.
-dontwarn com.amap.ams.gnss.GnssSoftLocator
-dontwarn net.jafama.FastMath

# Glance AppWidget & EntryPoint
-keep class com.hsr.railfocus.ui.widget.** { *; }

# Strip debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
