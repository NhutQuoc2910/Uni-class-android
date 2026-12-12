package com.ppquang06.uniclassapp.ui.lecturer.attendance;

import androidx.annotation.Nullable;

import com.ppquang06.uniclassapp.data.model.response.LiveAttendanceSessionResponse;
import com.ppquang06.uniclassapp.data.model.response.LiveAttendanceSessionResponse.AttendeeItem;
import com.ppquang06.uniclassapp.ui.common.attendance.AttendanceStatus;

import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class AttendanceRoster {
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");

    private AttendanceRoster() {}

    public static List<AttendeeItem> filter(List<AttendeeItem> attendees, String query,
                                             @Nullable String status, boolean sortByStatus) {
        String term = normalized(query).trim();
        List<AttendeeItem> result = new ArrayList<>();
        for (AttendeeItem attendee : attendees) {
            if (attendee == null || attendee.getStudentId() == null) continue;
            if (status != null && AttendanceStatus.from(attendee.getStatus()) != AttendanceStatus.from(status)) continue;
            if (!normalized(attendee.getStudentName()).contains(term)
                    && !normalized(attendee.getStudentCode()).contains(term)) continue;
            result.add(attendee);
        }

        Collator names = Collator.getInstance(new Locale("vi", "VN"));
        Comparator<AttendeeItem> byName = Comparator.<AttendeeItem, String>comparing(
                        item -> emptyIfNull(item.getStudentName()), names)
                .thenComparing(item -> emptyIfNull(item.getStudentCode()))
                .thenComparing(AttendeeItem::getStudentId);
        result.sort(sortByStatus
                ? Comparator.<AttendeeItem, AttendanceStatus>comparing(item -> AttendanceStatus.from(item.getStatus()))
                        .thenComparing(byName)
                : byName);
        return result;
    }

    public static boolean shouldApplySnapshot(String sessionId, @Nullable LiveAttendanceSessionResponse current,
                                              @Nullable LiveAttendanceSessionResponse incoming, boolean fromRest) {
        if (incoming == null || !sessionId.equals(incoming.getSessionId())) return false;
        if (current == null) return true;
        if ("CLOSED".equals(current.getStatus()) && !"CLOSED".equals(incoming.getStatus())) return false;
        return incoming.getRevision() > current.getRevision()
                || fromRest && incoming.getRevision() == current.getRevision();
    }

    private static String normalized(String text) {
        String lowercase = emptyIfNull(text).toLowerCase(Locale.ROOT).replace('đ', 'd');
        return DIACRITICS.matcher(Normalizer.normalize(lowercase, Normalizer.Form.NFD)).replaceAll("");
    }

    private static String emptyIfNull(String value) {
        return value == null ? "" : value;
    }
}
