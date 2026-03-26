# Add project specific ProGuard rules here.
# Keep Room entities
-keep class com.routinemed.app.data.models.** { *; }
# Keep Firestore/FCM document models - field names must remain stable for reflection mapping
-keep class com.routinemed.app.data.remote.models.** { *; }
# Keep Room DAO interfaces and database wiring
-keep interface com.routinemed.app.data.local.** { *; }
-keep class androidx.room.RoomDatabase
# Keep Hilt
-keep class dagger.hilt.** { *; }
-keep @dagger.hilt.android.HiltAndroidApp class * { *; }
-keep @dagger.hilt.android.AndroidEntryPoint class * { *; }
