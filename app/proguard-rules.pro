# Guardian release R8 rules (v1.4.0, minify + shrinkResources on).
# Conservative on purpose: a slightly larger APK that works beats a
# small one that crashes. Firebase/Hilt/Room/WorkManager also ship
# their own consumer rules; the keeps below cover reflection/JNI entry
# points those do not.

# Keep crash reports readable.
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*
-renamesourcefileattribute SourceFile

# ---- Guardian data model (Room entities + synced data classes) ----
-keep class com.guardian.core.data.** { *; }
-keep class com.guardian.core.update.** { *; }
-keep class com.guardian.core.device.ChecklistKeys { *; }
# Services/receivers are manifest entry points (R8 keeps them), but
# their companion state is read across classes — keep names stable.
-keep class com.guardian.parental.child.service.** { *; }
-keep class com.guardian.parental.child.admin.** { *; }

# ---- Room ----
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Database class * { *; }
-keep class **_Impl { *; }
-dontwarn androidx.room.paging.**

# ---- Hilt / Dagger (generated components are looked up by name) ----
-keep class dagger.hilt.** { *; }
-keep class **_HiltModules { *; }
-keep class **_Factory { *; }
-keep class **_MembersInjector { *; }
-keep class hilt_aggregated_deps.** { *; }
-keep @dagger.hilt.android.lifecycle.HiltViewModel class * { *; }
-dontwarn dagger.internal.**

# ---- Firebase / Play services (consumer rules + JNI/reflection) ----
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
-dontwarn io.grpc.**
-dontwarn com.google.protobuf.**
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }

# ---- WebRTC (native JNI callbacks into org.webrtc) ----
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# ---- Compose / Kotlin ----
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**
-keepclassmembers class ** {
    @androidx.compose.runtime.Composable *;
}
-dontwarn kotlin.**
-keep class kotlin.Metadata { *; }

# ---- WorkManager workers (instantiated by class name) ----
-keep class * extends androidx.work.ListenableWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}
-dontwarn androidx.work.**

# ---- ML Kit code scanner / ZXing ----
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.zxing.**

# ---- Generic Android reflection entry points ----
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepclassmembers class * {
    native <methods>;
}
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn java.lang.invoke.StringConcatFactory
