# Only the instrumented QA 1000 target uses these rules. AGP excludes shared
# runtime libraries from the test APK, so preserve the test-facing API here.
-keep class androidx.tracing.** { *; }
-keep class androidx.concurrent.futures.** { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class kotlinx.serialization.** { *; }
# The separate QA APK calls these Kotlin classes directly. Keep their members
# too: applying the release mapping alone cannot restore R8-removed members.
-keep class com.mochyy.mochymusic.core.updater.** { *; }
-keep class com.mochyy.mochymusic.ui.screens.update.UpdateNotificationsKt { *; }
