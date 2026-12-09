-keep @kotlinx.serialization.Serializable class it.lorefice.fabscan.core.** { *; }
-keep class it.lorefice.fabscan.core.**$$serializer { *; }
-keepclassmembers class it.lorefice.fabscan.core.** {
    *** Companion;
}
-keepclasseswithmembers class it.lorefice.fabscan.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**
-dontwarn com.gemalto.jp2.**
