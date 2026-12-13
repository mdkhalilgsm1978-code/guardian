# Consumer rules for :core — applied when the app module runs R8.
# Conservative keeps for reflection/JNI entry points (see also
# app/proguard-rules.pro).
-keep class com.guardian.core.data.** { *; }
-keep class com.guardian.core.update.** { *; }
-keep class com.guardian.core.device.ChecklistKeys { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Database class * { *; }
-keep class **_Impl { *; }
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class org.webrtc.** { *; }
-keep class androidx.compose.** { *; }
-keep class * extends androidx.work.ListenableWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
-dontwarn org.webrtc.**
-dontwarn io.grpc.**
-dontwarn com.google.protobuf.**
