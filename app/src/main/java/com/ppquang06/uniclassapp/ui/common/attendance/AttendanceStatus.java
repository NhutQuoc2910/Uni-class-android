package com.ppquang06.uniclassapp.ui.common.attendance;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.ui.common.UiBadgeHelper;

public enum AttendanceStatus {
    PRESENT(R.string.attendance_present, UiBadgeHelper.Status.PRESENT),
    PENDING(R.string.attendance_pending, UiBadgeHelper.Status.DUE_SOON),
    ABSENT(R.string.attendance_absent, UiBadgeHelper.Status.ABSENT);

    public final int label;
    public final UiBadgeHelper.Status badge;

    AttendanceStatus(int label, UiBadgeHelper.Status badge) {
        this.label = label;
        this.badge = badge;
    }

    public static AttendanceStatus from(String value) {
        if ("PRESENT".equalsIgnoreCase(value)) return PRESENT;
        if ("ABSENT".equalsIgnoreCase(value)) return ABSENT;
        return PENDING;
    }
}
