# TradePulse Production R8 / ProGuard Rules (Pillar 8)
# Preserves Room entities/DAOs, Firebase AI Logic/Firestore/Auth/AppCheck,
# OkHttp, WorkManager workers, Compose runtime, and Kotlin reflection/coroutines metadata.

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlin & Coroutines
-keep class kotlin.Metadata { *; }
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}
-dontwarn kotlinx.coroutines.**

# Room Database (Entities, DAOs, Generated Impl)
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class com.example.data.local.** { *; }

# WorkManager Workers (constructed via reflection)
-keep public class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.worker.** { *; }

# Firebase AI Logic, Firestore, Auth, Storage, App Check & Google Identity
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class androidx.credentials.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
-dontwarn com.google.android.gms.internal.recaptchabase.**

# App Data & Domain Models serialized with JSON / Firestore
-keep class com.example.data.** { *; }
-keep class com.example.domain.UnifiedRegimeAndTrapState { *; }
-keep class com.example.domain.CloudCatalystAssessment { *; }
-keep class com.example.domain.UnifiedKellySizingResult { *; }
-keep class com.example.domain.UnifiedKellyHaircut { *; }
-keep class com.example.domain.AssetMarketProfile { *; }
-keep class com.example.domain.GemmaBackgroundState { *; }
-keep class com.example.domain.GemmaBackgroundRole { *; }

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Coil SVG / Image Loading
-dontwarn coil.**
-dontwarn com.caverock.androidsvg.**

# Jetpack Compose
-keepclassmembers class * {
    @androidx.compose.runtime.Composable <methods>;
}

# Strip verbose/debug logs in production Release APKs
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
