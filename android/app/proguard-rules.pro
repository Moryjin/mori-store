-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# kotlinx.serialization
-keep,includedescriptorclasses class com.moryjin.moristore.core.model.**$$serializer { *; }
-keep,includedescriptorclasses class com.moryjin.moristore.core.data.**$$serializer { *; }
-keepclassmembers class com.moryjin.moristore.core.model.** {
    *** Companion;
}
-keepclassmembers class com.moryjin.moristore.core.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.moryjin.moristore.core.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.moryjin.moristore.core.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room
-keep class androidx.room.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
