# Finora ProGuard / R8 rules

# ---------------------------------------------------------------------------
# Logging: strip every android.util.Log call from release builds so no
# financial data (amounts, merchants, balances) can reach logcat.
# ---------------------------------------------------------------------------
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
    public static java.lang.String getStackTraceString(java.lang.Throwable);
}

# ---------------------------------------------------------------------------
# Room entities live in com.finora.app.domain.model (there is no separate
# entity package). Room's generated code accesses fields directly, but keep
# the members so column names stay stable for raw snapshot/restore SQL.
# ---------------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class com.finora.app.domain.model.** { *; }
-dontwarn androidx.room.paging.**

# ---------------------------------------------------------------------------
# kotlinx.serialization (snapshots, Koala import, JSON import/export, nav args)
# ---------------------------------------------------------------------------
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class com.finora.app.**$$serializer { *; }
-keepclassmembers @kotlinx.serialization.Serializable class com.finora.app.** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# Hilt
-keepnames @dagger.hilt.android.lifecycle.HiltViewModel class * extends androidx.lifecycle.ViewModel

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
