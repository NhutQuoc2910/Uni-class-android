package com.ppquang06.uniclassapp.ui.common.attendance;

import android.os.Bundle;

import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.NotificationItemResponse;
import com.ppquang06.uniclassapp.data.model.response.TodayScheduleItem;

public final class AttendanceNavigation {
    public static final String CLASS_ID = "classId";
    public static final String SESSION_ID = "sessionId";
    public static final String OCCURRENCE_KEY = "occurrenceKey";
    public static final String SHOW_BACK = "showBack";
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
