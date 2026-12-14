package com.ppquang06.uniclassapp.ui.common.notifications;

import android.graphics.Rect;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.view.OneShotPreDrawListener;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.RecyclerView;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.NotificationItemResponse;
import com.ppquang06.uniclassapp.ui.common.attendance.AttendanceNavigation;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;

public final class NotificationNavigation {
    public static final String TARGET_TYPE = "notificationTargetType";
    public static final String ITEM_ID = "notificationItemId";
    public static final String ANNOUNCEMENT = "ANNOUNCEMENT";
    public static final String MATERIAL = "MATERIAL";
    public static final String SCHEDULE_EXCEPTION_ID = "scheduleExceptionId";

    private NotificationNavigation() {}

    static int notificationsDestination(boolean lecturer) {
        return lecturer ? R.id.nav_lecturer_notifications : R.id.nav_student_notifications;
    }

    public static void open(Fragment fragment, boolean lecturer, NotificationItemResponse item) {
        NavController nav = NavHostFragment.findNavController(fragment);
        NavDestination current = nav.getCurrentDestination();
        if (current == null || current.getId() != notificationsDestination(lecturer)) return;

        Route route = resolve(item, lecturer);
        if (route == null) {
            showUnavailable(fragment);
            return;
        }
        Bundle args = new Bundle();
        if (route.classId != null) args.putString("classId", route.classId);
        args.putString("classCode", item.getCourseCode() == null ? "" : item.getCourseCode());
        switch (route.type) {
            case "ASSIGNMENT":
            case "SUBMISSION":
                args.putString("assignmentId", route.itemId);
                break;
            case "ATTENDANCE":
                args.putString(AttendanceNavigation.SESSION_ID, route.itemId);
                args.putBoolean(AttendanceNavigation.SHOW_BACK, true);
                break;
            case ANNOUNCEMENT:
            case MATERIAL:
                args.putString(TARGET_TYPE, route.type);
                args.putString(ITEM_ID, route.itemId);
                break;
            case "SCHEDULE":
                args.putString(SCHEDULE_EXCEPTION_ID, route.itemId);
                break;
        }
        nav.navigate(route.destination, args);
    }

    public static void showUnavailable(Fragment fragment) {
        if (fragment.isAdded()) {
            Toast.makeText(fragment.requireContext(), R.string.notification_target_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    public static boolean isAttendance(@Nullable NotificationItemResponse item) {
        if (item == null) return false;
        if (item.getTarget() != null) return "ATTENDANCE".equals(item.getTarget().getType());
        return item.getId() != null && item.getId().startsWith("att-");
    }

    @Nullable
    static Route resolve(@Nullable NotificationItemResponse item, boolean lecturer) {
        if (item == null) return null;
        NotificationItemResponse.Target target = item.getTarget();
        if (target == null) target = legacyTarget(item.getId());
        if (target == null) return null;

        String type = target.getType();
        String classId = uuidOrNull(target.getClassId());
        String itemId = uuidOrNull(target.getItemId());
        int classDestination = lecturer ? R.id.nav_lecturer_class_detail : R.id.nav_student_class_detail;
        if (type != null && itemId != null) {
            switch (type) {
                case "ASSIGNMENT":
                    return new Route(lecturer ? R.id.nav_lecturer_assignment_submissions
                            : R.id.nav_student_assignment_detail, type, classId, itemId);
                case "SUBMISSION":
                    if (lecturer) {
                        return new Route(R.id.nav_lecturer_assignment_submissions, type, classId, itemId);
                    }
                    break;
                case "ATTENDANCE":
                    return new Route(lecturer ? R.id.nav_lecturer_attendance_live
                            : R.id.nav_student_attendance, type, classId, itemId);
                case ANNOUNCEMENT:
                case MATERIAL:
                    if (classId != null) return new Route(classDestination, type, classId, itemId);
                    break;
                case "SCHEDULE":
                    return new Route(lecturer ? R.id.nav_lecturer_semester_schedule
                            : R.id.nav_student_semester_schedule, type, classId, itemId);
            }
        }
        return classId == null ? null : new Route(classDestination, "CLASS", classId, null);
    }

    @Nullable
    private static NotificationItemResponse.Target legacyTarget(@Nullable String notificationId) {
        if (notificationId == null) return null;
        if (notificationId.startsWith("att-")) {
            return new NotificationItemResponse.Target("ATTENDANCE", null, notificationId.substring(4));
        }
        if (notificationId.startsWith("assign-") || notificationId.startsWith("urgent-")) {
            return new NotificationItemResponse.Target("ASSIGNMENT", null, notificationId.substring(7));
        }
        return null;
    }

    @Nullable
    static String uuidOrNull(@Nullable String value) {
        if (value == null || value.length() != 36) return null;
        try {
            String normalized = UUID.fromString(value).toString();
            return normalized.equalsIgnoreCase(value) ? normalized : null;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    @Nullable
    public static String announcementId(@Nullable String id) {
        return id != null && id.startsWith("mat-") ? id.substring(4) : id;
    }

    public static <T> boolean revealItem(RecyclerView list, @Nullable List<T> items,
                                         String itemId, Function<T, String> idOf) {
        if (items == null || itemId == null) return false;
        for (int index = 0; index < items.size(); index++) {
            if (!itemId.equals(idOf.apply(items.get(index)))) continue;
            int position = index;
            list.scrollToPosition(position);
            OneShotPreDrawListener.add(list, () -> {
                RecyclerView.ViewHolder holder = list.findViewHolderForAdapterPosition(position);
                if (holder == null) return;
                View row = holder.itemView;
                row.requestRectangleOnScreen(new Rect(0, 0, row.getWidth(), row.getHeight()), true);
            });
            return true;
        }
        return false;
    }

    static final class Route {
        final int destination;
        final String type;
        final String classId;
        final String itemId;

        Route(int destination, String type, String classId, String itemId) {
            this.destination = destination;
            this.type = type;
            this.classId = classId;
            this.itemId = itemId;
        }
    }
}
