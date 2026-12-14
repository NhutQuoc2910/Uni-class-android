package com.ppquang06.uniclassapp.utils;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;

import androidx.annotation.RequiresApi;
import androidx.annotation.StringRes;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.ppquang06.uniclassapp.NotificationEntryActivity;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.ui.common.notifications.NotificationNavigation;
import com.ppquang06.uniclassapp.ui.common.notifications.SystemNotificationNavigation;
import com.ppquang06.uniclassapp.data.model.response.NotificationItemResponse;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class NotificationAlerts {

    private static final String CHANNEL_URGENT = "channel_urgent";
    private static final String CHANNEL_ATTENDANCE = "channel_attendance";
    private static final String CHANNEL_CLASSES = "channel_classes";
    private static final long RECENT_THRESHOLD_SECONDS = 60L;

    private final Context context;
    private final SharedPreferences preferences;
    private final NotificationManagerCompat notificationManager;

    NotificationAlerts(Context context) {
        this.context = context;
        preferences = context.getSharedPreferences("uniclass_shown_notifications", Context.MODE_PRIVATE);
        notificationManager = NotificationManagerCompat.from(context);
    }

    void publish(String userScope, List<NotificationItemResponse> items) {
        boolean canPost = notificationManager.areNotificationsEnabled();
        String shownKey = "shown_ids_" + userScope;
        String baselineKey = "baseline_init_" + userScope;
        boolean hasBaseline = preferences.getBoolean(baselineKey, false);
        Set<String> shown = new HashSet<>(preferences.getStringSet(shownKey, Collections.emptySet()));
        int previousSize = shown.size();
        Instant cutoff = Instant.now().minusSeconds(RECENT_THRESHOLD_SECONDS);

        for (NotificationItemResponse item : items) {
            if (item == null || TextUtils.isEmpty(item.getId()) || !shown.add(item.getId())) continue;
            if (canPost && (hasBaseline || isRecent(item.getCreatedAt(), cutoff))) show(userScope, item);
        }

        if (!hasBaseline || shown.size() != previousSize) {
            preferences.edit().putStringSet(shownKey, shown).putBoolean(baselineKey, true).apply();
        }
    }

    private static boolean isRecent(String createdAt, Instant cutoff) {
        if (TextUtils.isEmpty(createdAt)) return false;
        try {
            return Instant.parse(createdAt.trim()).isAfter(cutoff);
        } catch (DateTimeParseException ignored) {
            return false;
        }
    }

    private void show(String userScope, NotificationItemResponse item) {
        String id = item.getId();
        boolean attendance = NotificationNavigation.isAttendance(item);
        String channel = CHANNEL_CLASSES;
        if (attendance) channel = CHANNEL_ATTENDANCE;
        else if ("URGENT".equalsIgnoreCase(item.getCategory()) || id.startsWith("urgent-")) channel = CHANNEL_URGENT;

        String title = TextUtils.isEmpty(item.getTitle())
                ? context.getString(R.string.notification_default_title) : item.getTitle();
        String code = item.getCourseCode();
        String displayTitle = !TextUtils.isEmpty(code) && !title.contains(code) ? "[" + code + "] " + title : title;
        String body = TextUtils.isEmpty(item.getBody()) ? title : item.getBody();

        Intent intent = new Intent(context, NotificationEntryActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .setData(Uri.fromParts(SystemNotificationNavigation.SCHEME, id, null));
        SystemNotificationNavigation.putRequest(intent, id, userScope);
        PendingIntent pendingIntent = PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new NotificationCompat.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(displayTitle)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build();

        try {
            notificationManager.notify(id, 0, notification);
        } catch (SecurityException ignored) {
            // Notification permission can change between the check and posting.
        }
    }

    void ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        createChannel(CHANNEL_URGENT, R.string.notification_channel_urgent, R.string.notification_channel_urgent_description);
        createChannel(CHANNEL_ATTENDANCE, R.string.notification_channel_attendance, R.string.notification_channel_attendance_description);
        createChannel(CHANNEL_CLASSES, R.string.notification_channel_classes, R.string.notification_channel_classes_description);
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private void createChannel(String id, @StringRes int name, @StringRes int description) {
        NotificationChannel channel = new NotificationChannel(id, context.getString(name), NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(context.getString(description));
        channel.enableVibration(true);
        channel.enableLights(true);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        notificationManager.createNotificationChannel(channel);
    }
}
