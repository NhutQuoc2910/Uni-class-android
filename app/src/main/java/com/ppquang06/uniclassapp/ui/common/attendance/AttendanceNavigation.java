package com.ppquang06.uniclassapp.ui.common.attendance;

import android.content.Intent;
import android.os.Bundle;

import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.NotificationItemResponse;
import com.ppquang06.uniclassapp.data.model.response.TodayScheduleItem;

import java.util.UUID;

public final class AttendanceNavigation {
    public static final String CLASS_ID = "classId";
    public static final String SESSION_ID = "sessionId";
    public static final String OCCURRENCE_KEY = "occurrenceKey";
    public static final String SHOW_BACK = "showBack";
    private static final String ATTENDANCE_NOTIFICATION = "attendanceNotification";
    public static final String ACCURACY = "accuracy";

    private AttendanceNavigation() {}

    public static void openSchedule(Fragment fragment, boolean lecturer, TodayScheduleItem item) {
        Bundle args = new Bundle();
        args.putString(OCCURRENCE_KEY, item.getOccurrenceKey());
        args.putString(SESSION_ID, item.getAttendanceSessionId());
        openPicker(fragment, lecturer, item.getClassId(), args);
    }

    public static void openClass(Fragment fragment, boolean lecturer, String classId) {
        openPicker(fragment, lecturer, classId, new Bundle());
    }

    public static boolean openNotification(Fragment fragment, boolean lecturer, NotificationItemResponse item) {
        String id = item.getId();
        if (id == null || !id.startsWith("att-") || id.length() <= 4) return false;
        String sessionId = id.substring(4);
        openNotificationSession(NavHostFragment.findNavController(fragment), lecturer, sessionId);
        return true;
    }

    public static void copyNotificationTarget(Intent source, Intent target) {
        if (source == null) return;
        String id = source.getStringExtra(ATTENDANCE_NOTIFICATION);
        String notificationId = source.getStringExtra("notificationId");
        if (id == null && notificationId != null && notificationId.startsWith("att-")) {
            id = notificationId.substring(4);
        }
        if (id == null) id = source.getStringExtra(SESSION_ID);
        if (id == null) return;
        try {
            target.putExtra(ATTENDANCE_NOTIFICATION, UUID.fromString(id).toString());
        } catch (IllegalArgumentException ignored) {
            // Ignore invalid extras from notification intents.
        }
    }

    public static void openNotificationIntent(NavController nav, Intent intent) {
        if (intent == null) return;
        Intent target = new Intent();
        copyNotificationTarget(intent, target);
        String id = target.getStringExtra(ATTENDANCE_NOTIFICATION);
        if (id == null) return;
        intent.removeExtra(ATTENDANCE_NOTIFICATION);
        intent.removeExtra("notificationId");
        intent.removeExtra(SESSION_ID);
        openNotificationSession(nav, false, id);
    }

    private static void openNotificationSession(NavController nav, boolean lecturer, String sessionId) {
        Bundle args = new Bundle();
        args.putString(SESSION_ID, sessionId);
        args.putBoolean(SHOW_BACK, true);
        nav.navigate(lecturer ? R.id.nav_lecturer_attendance_live : R.id.nav_student_attendance, args);
    }

    private static void openPicker(Fragment fragment, boolean lecturer, String classId, Bundle args) {
        args.putString(CLASS_ID, classId);
        args.putBoolean(SHOW_BACK, true);
        NavHostFragment.findNavController(fragment).navigate(
                lecturer ? R.id.nav_lecturer_attendance_open : R.id.nav_student_attendance, args);
    }
}
