# TravelGo Android R8 / ProGuard rules
# Keep rules are scoped explicitly — never use blanket `-dontwarn **`.

# Preserve stack trace metadata and runtime annotations required by Kotlin, Hilt, Room & Serialization
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,InnerClasses,Signature,EnclosingMethod
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,RuntimeVisibleTypeAnnotations

# ---------------------------------------------------------------------------
# kotlinx.serialization
# ---------------------------------------------------------------------------
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep generated $$serializer, Companion, and @Serializable DTOs across TravelGo
-keep,includedescriptorclasses class com.travelgo.app.**$$serializer { *; }
-keepclassmembers class com.travelgo.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.travelgo.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class com.travelgo.app.** { *; }

# Keep baseline dataset models, snapshot parser/storage, and data-update DTOs
-keep class com.travelgo.app.core.model.** { *; }
-keep class com.travelgo.app.core.baseline.** { *; }
-keep class com.travelgo.app.feature.dataupdate.data.** { *; }

# ---------------------------------------------------------------------------
# Dagger Hilt
# ---------------------------------------------------------------------------
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-keep @dagger.hilt.android.HiltAndroidApp class * { *; }
-keep @dagger.hilt.android.AndroidEntryPoint class * { *; }
-keep @dagger.hilt.android.lifecycle.HiltViewModel class * { *; }
-keep @dagger.hilt.EntryPoint class * { *; }
-keep class * extends dagger.hilt.android.internal.managers.ViewComponentManager$FragmentContextWrapper { *; }
-keep class com.travelgo.app.**_HiltComponents** { *; }
-keep class com.travelgo.app.**_GeneratedInjector { *; }
-keep class com.travelgo.app.**_MembersInjector { *; }
-keep class com.travelgo.app.**_Factory { *; }
-keep class dagger.hilt.internal.aggregatedroot.codegen.** { *; }
-keep class hilt_aggregated_deps.** { *; }

# ---------------------------------------------------------------------------
# Room Database
# ---------------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Database class * { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-keep class com.travelgo.app.core.database.** { *; }
-dontwarn androidx.room.paging.**

# ---------------------------------------------------------------------------
# osmdroid (OpenStreetMap map view & tile providers)
# ---------------------------------------------------------------------------
-keep class org.osmdroid.** { *; }
-keep interface org.osmdroid.** { *; }
-dontwarn org.osmdroid.**

# ---------------------------------------------------------------------------
# OkHttp, Okio & Kotlinx Coroutines
# ---------------------------------------------------------------------------
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase
-keepclassmembers class * extends kotlinx.coroutines.CoroutineExceptionHandler {
    void handleException(kotlin.coroutines.CoroutineContext, java.lang.Throwable);
}
-keepclassmembers class kotlinx.coroutines.android.AndroidDispatcherFactory { *; }
-keepclassmembers class kotlinx.coroutines.android.AndroidExceptionPreHandler { *; }

# Suppress harmless compile-only / optional JVM platform annotation references
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.*
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
-dontwarn okhttp3.internal.platform.**
-dontwarn okio.**
