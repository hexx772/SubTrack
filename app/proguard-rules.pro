# --- kotlinx.serialization (type-safe navigation routes are @Serializable) ---
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations, EnclosingMethod
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class app.subtrack.**$$serializer { *; }
-keepclassmembers class app.subtrack.** {
    *** Companion;
}
-keepclasseswithmembers class app.subtrack.** {
    kotlinx.serialization.KSerializer serializer(...);
}
# Route classes: navigation looks them up by KClass / serial name.
-keep class app.subtrack.ui.navigation.** { *; }

# --- Room ---
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep class app.subtrack.data.db.** { *; }

# --- WorkManager / receivers / services created by the framework ---
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class app.subtrack.work.** { *; }
-keep class app.subtrack.detection.PaymentNotificationListener { *; }

# --- Glance widgets ---
-keep class app.subtrack.widget.** { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class * extends androidx.glance.action.ActionCallback { *; }
-dontwarn androidx.glance.**
