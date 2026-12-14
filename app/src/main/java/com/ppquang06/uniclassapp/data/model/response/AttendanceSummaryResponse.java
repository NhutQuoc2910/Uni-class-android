package com.ppquang06.uniclassapp.data.model.response;

import com.google.gson.annotations.SerializedName;

import java.io.Serializable;

public class AttendanceSummaryResponse implements Serializable {
    private static final long serialVersionUID = 1L;

    @SerializedName("plannedLessonCount")
    private Long plannedLessonCount;

    @SerializedName("completedLessonCount")
    private Long completedLessonCount;

    @SerializedName("closedSessionCount")
    private Long closedSessionCount;

    @SerializedName("presentCount")
    private Long presentCount;

    @SerializedName("expectedCount")
    private Long expectedCount;

    @SerializedName("recordedAbsentCount")
    private Long recordedAbsentCount;

    @SerializedName("plannedExpectedCount")
    private Long plannedExpectedCount;

    @SerializedName("rate")
    private Double rate;

    public Long getPlannedLessonCount() {
        return plannedLessonCount;
    }

    public Long getCompletedLessonCount() {
        return completedLessonCount;
    }

    public Long getClosedSessionCount() {
        return closedSessionCount;
    }

    public Long getPresentCount() {
        return presentCount;
    }

    public Long getExpectedCount() {
        return expectedCount;
    }

    public Long getRecordedAbsentCount() {
        return recordedAbsentCount;
    }

    public Long getPlannedExpectedCount() {
        return plannedExpectedCount;
    }

    public Double getRate() {
        return rate;
    }

    public Double getAbsenceRate() {
        return recordedAbsentCount == null || plannedExpectedCount == null || plannedExpectedCount <= 0
                ? null : recordedAbsentCount * 100.0 / plannedExpectedCount;
    }

    public boolean exceedsAbsenceThreshold() {
        return recordedAbsentCount != null && plannedExpectedCount != null && plannedExpectedCount > 0
                && recordedAbsentCount > plannedExpectedCount / 5;
    }
}
