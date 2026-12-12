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

    public static int sourceLabel(String source) {
        if ("DEVICE_REPORTED_GPS".equals(source)) return R.string.attendance_source_device;
        if ("LECTURER".equals(source)) return R.string.attendance_source_lecturer;
        return 0;
    }

    public static AttendanceStatus from(String value) {
        if ("PRESENT".equalsIgnoreCase(value)) return PRESENT;
        if ("ABSENT".equalsIgnoreCase(value)) return ABSENT;
        return PENDING;
    }
}
