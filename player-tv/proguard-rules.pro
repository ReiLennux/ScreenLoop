# Keep kotlinx.serialization models and Ktor reflection/serializers intact
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class org.screenloop.shared.**$$serializer { *; }
-keepclassmembers class org.screenloop.shared.** {
    *** Companion;
}
