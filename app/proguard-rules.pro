# AMed - ProGuard / R8 Keep Rules

# Keep Room entities & generated database implementations
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-dontwarn androidx.room.paging.**

# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.amed.clinic.**$$serializer { *; }
-keepclassmembers class com.amed.clinic.** {
    *** Companion;
}
-keepclasseswithmembers class com.amed.clinic.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep WorkManager Workers instantiated by reflection
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Preserve line numbers for offline crash logger readability
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
