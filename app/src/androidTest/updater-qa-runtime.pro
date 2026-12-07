# Only the instrumented QA 1000 target uses these rules. AGP excludes shared
# runtime libraries from the test APK, so preserve the test-facing API here.
-keep class androidx.tracing.** { *; }
-keep class androidx.concurrent.futures.** { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class kotlinx.serialization.** { *; }
-keep class com.mochyy.mochymusic.core.updater.UpdatePreferencesKt { *; }
