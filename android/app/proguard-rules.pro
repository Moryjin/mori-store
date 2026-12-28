-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# kotlinx.serialization
-keep,includedescriptorclasses class com.moryjin.moristore.core.model.**$$serializer { *; }
-keepclassmembers class com.moryjin.moristore.core.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.moryjin.moristore.core.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room
-keep class androidx.room.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
