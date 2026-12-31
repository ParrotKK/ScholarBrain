# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.scholarbrain.app.core.model.**$$serializer { *; }
-keepclassmembers class com.scholarbrain.app.core.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.scholarbrain.app.core.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
