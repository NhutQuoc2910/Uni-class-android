package com.ppquang06.uniclassapp.utils;

import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

public final class AttendanceSummaryFormatter {
    private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");
    private static final String UNKNOWN = "—";

    private AttendanceSummaryFormatter() {}

    public static String formatRate(Double rate) {
        if (rate == null) return UNKNOWN;
        NumberFormat format = NumberFormat.getNumberInstance(VIETNAMESE);
        format.setMaximumFractionDigits(1);
        format.setRoundingMode(RoundingMode.HALF_UP);
        return format.format(rate) + "%";
    }

    public static String formatFraction(Long count, Long total) {
        return count == null || total == null ? UNKNOWN : formatCount(count) + " / " + formatCount(total);
    }

    public static String formatCount(Long count) {
        return count == null ? UNKNOWN : NumberFormat.getIntegerInstance(VIETNAMESE).format(count);
    }
}
