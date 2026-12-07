# ==============================================================================
# MedTracker Release R8 / ProGuard Rules (100% On-Device Offline APK)
# ==============================================================================

# Preserve line numbers for readable stack traces without leaking local build paths
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault
-renamesourcefileattribute SourceFile

# Explicit @androidx.annotation.Keep support across DTOs, Room entities & Enums
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# ------------------------------------------------------------------------------
# 1. Room Database Entities, DAOs, Database & TypeConverters
# ------------------------------------------------------------------------------
-keep class com.coutts.medtracker.data.local.** { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-keep class * extends androidx.room.RoomDatabase {
    *;
}
-keepclassmembers class * {
    @androidx.room.TypeConverter *;
}

# ------------------------------------------------------------------------------
# 2. JSON Backup DTOs, Domain Enums & Kotlinx Serialization Models
#    Guarantees R8 minification NEVER renames serialized JSON keys!
# ------------------------------------------------------------------------------
-keep class com.coutts.medtracker.data.model.** { *; }
-keep class com.coutts.medtracker.data.backup.** { *; }
-keep class com.coutts.medtracker.domain.model.** { *; }
-keep class com.coutts.medtracker.domain.ocr.ScannedMedicationDraft { *; }
-keep class com.coutts.medtracker.domain.ocr.PrescriptionScanParseResult { *; }

-keepclassmembers class com.coutts.medtracker.data.backup.MedTrackerBackupPayload {
    <fields>;
    <init>(...);
    public *;
    static kotlinx.serialization.KSerializer[] $childSerializers;
    static kotlin.Lazy[] $childSerializers;
}
-keepclassmembers class com.coutts.medtracker.data.model.MedicationEntity {
    <fields>;
    <init>(...);
    public *;
    static kotlinx.serialization.KSerializer[] $childSerializers;
    static kotlin.Lazy[] $childSerializers;
}
-keepclassmembers class com.coutts.medtracker.data.model.DoseLogEntity {
    <fields>;
    <init>(...);
    public *;
    static kotlinx.serialization.KSerializer[] $childSerializers;
    static kotlin.Lazy[] $childSerializers;
}
-keep,includedescriptorclasses class com.coutts.medtracker.data.backup.**$$serializer { *; }
-keep,includedescriptorclasses class com.coutts.medtracker.data.model.**$$serializer { *; }
-keepclassmembers class com.coutts.medtracker.data.backup.** {
    *** Companion;
    static kotlinx.serialization.KSerializer[] $childSerializers;
    static kotlin.Lazy[] $childSerializers;
    static kotlin.Lazy $cachedSerializer$delegate;
}
-keepclassmembers class com.coutts.medtracker.data.model.** {
    *** Companion;
    static kotlinx.serialization.KSerializer[] $childSerializers;
    static kotlin.Lazy[] $childSerializers;
    static kotlin.Lazy $cachedSerializer$delegate;
}

# Preserve all Enum constants, values(), valueOf(), and entries across the app
-keepclassmembers enum com.coutts.medtracker.** {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
    public static kotlin.enums.EnumEntries getEntries();
}

# Official Kotlinx Serialization 1.10+ / Kotlin 2.3+ R8 Full-Mode Rules
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
    <fields>;
    static kotlinx.serialization.KSerializer[] $childSerializers;
    static kotlin.Lazy[] $childSerializers;
    static kotlin.Lazy $cachedSerializer$delegate;
}

-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

-if @kotlinx.serialization.Serializable class **
-keep,includedescriptorclasses class <1>$$serializer { *; }

-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ------------------------------------------------------------------------------
# 3. Activities, BroadcastReceivers, Quick Settings TileService & Glance Widget
# ------------------------------------------------------------------------------
# Zero-UI Home Screen Quick-Log Trampoline Activity
-keep class com.coutts.medtracker.ui.shortcuts.** { *; }

# Alarm, Notification Action, Boot/Time-Change & Refill BroadcastReceivers
-keep class com.coutts.medtracker.alarm.*Receiver {
    public <init>();
    *;
}
-keep class com.coutts.medtracker.notifications.*Receiver {
    public <init>();
    *;
}
-keep class * extends android.content.BroadcastReceiver {
    public <init>();
}

# Pixel Quick Settings TileService
-keep class com.coutts.medtracker.tile.MedTrackerTileService {
    public <init>();
    *;
}
-keep class * extends android.service.quicksettings.TileService {
    public <init>();
}

# Jetpack Glance, WorkManager SessionWorker, Widget Receiver & ActionCallbacks
-keep class androidx.glance.** { *; }
-keep class androidx.work.** { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidget {
    public <init>();
    *;
}
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
    *;
}
-keep class com.coutts.medtracker.widget.** { *; }

# ------------------------------------------------------------------------------
# 4. Bundled On-Device Google ML Kit Text Recognition (JNI & Vision Classes)
# ------------------------------------------------------------------------------
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }
-keep class com.google.android.libraries.vision.visionkit.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.internal.mlkit_vision_text_common.**
-dontwarn com.google.android.gms.internal.mlkit_vision_common.**
-dontwarn com.google.android.gms.internal.mlkit_common.**
