# Keep Kotlinx Serialization models & generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.data.local.**$$serializer { *; }
-keep,includedescriptorclasses class com.example.domain.**$$serializer { *; }
-keep class com.example.data.local.SplitShare { *; }
-keep class com.example.domain.SetupConfigBackup { *; }
-keep class com.example.domain.SetupPersonDto { *; }
-keep class com.example.domain.SetupAccountDto { *; }
-keep class com.example.domain.SetupCategoryDto { *; }
-keep class com.example.domain.SetupSubCategoryDto { *; }
-keep class com.example.domain.SetupRecurringRuleDto { *; }

# Keep Room entities, converters & DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>(...);
}

# Keep AndroidX Biometric prompt callbacks
-keepclassmembers class androidx.biometric.** { *; }

