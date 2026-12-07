package com.mochyy.mochymusic.core.updater;

import android.app.NotificationManager;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import android.util.Log;

public final class OpusQaNotification {
    private OpusQaNotification() {}

    public static StatusBarNotification[] awaitActiveNotifications(NotificationManager manager) {
        var channel = manager.getNotificationChannel("updates");
        Log.i("OpusUpdaterQA", "Notifications enabled=" + manager.areNotificationsEnabled()
            + ", update channel importance=" + (channel == null ? "absent" : channel.getImportance()));

        // NotificationManager posts asynchronously. Wait for the update channel
        // to appear in the active list before the test inspects the title.
        long deadline = SystemClock.elapsedRealtime() + 5_000;
        do {
            var active = manager.getActiveNotifications();
            for (var notice : active) {
                if ("updates".equals(notice.getNotification().getChannelId())) {
                    Log.i("OpusUpdaterQA", "Android reports an active update notification");
                    return active;
                }
            }
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < deadline);
        return manager.getActiveNotifications();
    }
}
