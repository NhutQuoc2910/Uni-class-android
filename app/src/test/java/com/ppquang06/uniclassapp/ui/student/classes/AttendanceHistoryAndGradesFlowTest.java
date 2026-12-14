package com.ppquang06.uniclassapp.ui.student.classes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.ppquang06.uniclassapp.data.model.response.AttendanceSummaryResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassGradesResponse;
import com.ppquang06.uniclassapp.ui.common.UiBadgeHelper;
import com.ppquang06.uniclassapp.utils.AttendanceSummaryFormatter;

import org.junit.Test;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.ui.common.attendance.AttendanceStatus;

import java.util.ArrayList;
import java.util.List;

public class AttendanceHistoryAndGradesFlowTest {

    @Test
    public void bothHistoryViewsCanLabelPendingWithoutMarkingAbsence() {
        assertEquals(R.string.attendance_pending, AttendanceStatus.from("PENDING").label);
        assertEquals(R.string.attendance_absent, AttendanceStatus.from("ABSENT").label);
        assertEquals(R.string.attendance_present, AttendanceStatus.from("PRESENT").label);
    }

    private final Gson gson = new Gson();

    @Test
    public void usesCompletedLessonsEvenWhenOnlyFiveSessionsWereClosed() {
        ClassDetailResponse detail = gson.fromJson("{\"totalSessions\":5,\"attendanceRate\":80,"
                + "\"attendanceSummary\":{\"plannedLessonCount\":10,\"completedLessonCount\":7,"
                + "\"closedSessionCount\":5,\"presentCount\":4,\"expectedCount\":7,\"rate\":57.1}}",
                ClassDetailResponse.class);
        AttendanceSummaryResponse summary = detail.getAttendanceSummary();
        assertEquals("4 / 7", AttendanceSummaryFormatter.formatFraction(summary.getPresentCount(), summary.getExpectedCount()));
        assertEquals("57,1%", AttendanceSummaryFormatter.formatRate(summary.getRate()));
        assertEquals(Long.valueOf(3), StudentAttendanceHistoryFragment.remainingLessons(summary));
    }

    @Test
    public void showsUnknownWhenSummaryIsMissingAndZeroWhenLessonsLackAttendance() {
        ClassDetailResponse legacy = gson.fromJson("{\"totalSessions\":5,\"attendanceRate\":80}", ClassDetailResponse.class);
        assertNull(legacy.getAttendanceSummary());
        assertNull(StudentAttendanceHistoryFragment.remainingLessons(legacy.getAttendanceSummary()));
        assertEquals("—", AttendanceSummaryFormatter.formatFraction(null, null));
        assertEquals("—", AttendanceSummaryFormatter.formatRate(null));
        assertEquals("0%", AttendanceSummaryFormatter.formatRate(0.0));
        assertEquals("0 / 7", AttendanceSummaryFormatter.formatFraction(0L, 7L));
    }

    @Test
    public void absenceWarningUsesRecordedAbsencesAndASeparateWholeCourseDenominator() {
        AttendanceSummaryResponse exactlyThreshold = gson.fromJson("{\"plannedExpectedCount\":10,"
                + "\"expectedCount\":7,\"presentCount\":4,\"recordedAbsentCount\":2}", AttendanceSummaryResponse.class);
        AttendanceSummaryResponse aboveThreshold = gson.fromJson("{\"plannedExpectedCount\":10,"
                + "\"expectedCount\":7,\"presentCount\":4,\"recordedAbsentCount\":3}", AttendanceSummaryResponse.class);
        assertEquals("20%", AttendanceSummaryFormatter.formatRate(exactlyThreshold.getAbsenceRate()));
        assertFalse(exactlyThreshold.exceedsAbsenceThreshold());
        assertEquals("30%", AttendanceSummaryFormatter.formatRate(aboveThreshold.getAbsenceRate()));
        assertTrue(aboveThreshold.exceedsAbsenceThreshold());
    }

    @Test
    public void gradeBadgeStatusAndLabel_resolvesCorrectColorAndLabel() {
        // >= 8.0: green (Status.PRESENT)
        assertEquals(UiBadgeHelper.Status.PRESENT, UiBadgeHelper.resolveGradeStatus(9.5));
        assertEquals("9.5 / 10", UiBadgeHelper.resolveGradeLabel(9.5));

        assertEquals(UiBadgeHelper.Status.PRESENT, UiBadgeHelper.resolveGradeStatus(8.0));
        assertEquals("8.0 / 10", UiBadgeHelper.resolveGradeLabel(8.0));

        // >= 5.0 and < 8.0: primary (Status.OPEN)
        assertEquals(UiBadgeHelper.Status.OPEN, UiBadgeHelper.resolveGradeStatus(7.5));
        assertEquals("7.5 / 10", UiBadgeHelper.resolveGradeLabel(7.5));

        assertEquals(UiBadgeHelper.Status.OPEN, UiBadgeHelper.resolveGradeStatus(5.0));
        assertEquals("5.0 / 10", UiBadgeHelper.resolveGradeLabel(5.0));

        // < 5.0: error (Status.OVERDUE)
        assertEquals(UiBadgeHelper.Status.OVERDUE, UiBadgeHelper.resolveGradeStatus(4.5));
        assertEquals("4.5 / 10", UiBadgeHelper.resolveGradeLabel(4.5));

        // null: warning/gray (Status.DUE_SOON)
        assertEquals(UiBadgeHelper.Status.DUE_SOON, UiBadgeHelper.resolveGradeStatus(null));
        assertEquals("Chưa chấm", UiBadgeHelper.resolveGradeLabel(null));
    }

    @Test
    public void averageScore_formatsCorrectly() {
        assertEquals("8.5", StudentGradesFragment.formatAverageScore(8.5));
        assertEquals("7.0", StudentGradesFragment.formatAverageScore(7.0));
        assertEquals("10.0", StudentGradesFragment.formatAverageScore(10.0));

    }

    @Test
    public void directGradeAtZeroIsPublishedEvenWithoutASubmission() {
        var directGrade = new ClassGradesResponse.GradeItem(
                "direct", "Bài", null, false, 0.0, "Nhận xét", "GV", "GV");
        assertEquals(R.string.grades_published, com.ppquang06.uniclassapp.ui.common.adapter.GradeAdapter.statusLabel(directGrade));
    }

    @Test
    public void dtoRoundtripping_classGradesResponse() {
        List<ClassGradesResponse.GradeItem> grades = new ArrayList<>();
        grades.add(new ClassGradesResponse.GradeItem(
                "assign-1",
                "Bài tập 1: Layout XML",
                "2026-10-24T14:30:00Z",
                true,
                8.5,
                "Bài làm rất tốt",
                "ThS. Trần Minh Khoa",
                "K"
        ));
        grades.add(new ClassGradesResponse.GradeItem(
                "assign-2",
                "Bài tập 2: Retrofit API",
                null,
                false,
                null,
                null,
                "ThS. Trần Minh Khoa",
                "K"
        ));

        ClassGradesResponse response = new ClassGradesResponse(
                "cls-100",
                "NT118.Q11",
                "Phát triển ứng dụng di động",
                "ThS. Trần Minh Khoa",
                8.5,
                1,
                2,
                grades
        );

        String json = gson.toJson(response);
        ClassGradesResponse deserialized = gson.fromJson(json, ClassGradesResponse.class);

        assertNotNull(deserialized);
        assertEquals("cls-100", deserialized.getClassId());
        assertEquals("NT118.Q11", deserialized.getClassCode());
        assertEquals("Phát triển ứng dụng di động", deserialized.getClassName());
        assertEquals(8.5, deserialized.getAverageScore(), 0.001);
        assertEquals(1, deserialized.getGradedCount());
        assertEquals(2, deserialized.getTotalAssignments());
        assertEquals(2, deserialized.getGrades().size());

        ClassGradesResponse.GradeItem item1 = deserialized.getGrades().get(0);
        assertEquals("assign-1", item1.getAssignmentId());
        assertTrue(item1.isSubmitted());
        assertEquals(Double.valueOf(8.5), item1.getScore());
        assertEquals("Bài làm rất tốt", item1.getFeedback());

        ClassGradesResponse.GradeItem item2 = deserialized.getGrades().get(1);
        assertEquals("assign-2", item2.getAssignmentId());
        assertFalse(item2.isSubmitted());
    }

    @Test
    public void dtoRoundtripping_classDetailAttendanceRecords() {
        ClassDetailResponse response = new ClassDetailResponse();
        response.setId("cls-100");
        response.setName("Lập trình Di động");
        response.setPresentCount(4);
        response.setAbsentCount(2);
        response.setTotalSessions(6);

        List<ClassDetailResponse.AttendanceSessionRecordItem> records = new ArrayList<>();
        records.add(new ClassDetailResponse.AttendanceSessionRecordItem("s-1", 1, "2026-10-01", "PRESENT", "2026-10-01T07:31:00Z"));
        records.add(new ClassDetailResponse.AttendanceSessionRecordItem("s-2", 2, "2026-10-08", "ABSENT", null));
        response.setAttendanceRecords(records);

        String json = gson.toJson(response);
        ClassDetailResponse deserialized = gson.fromJson(json, ClassDetailResponse.class);

        assertNotNull(deserialized);
        assertEquals(4, deserialized.getPresentCount());
        assertEquals(2, deserialized.getAbsentCount());
        assertEquals(6, deserialized.getTotalSessions());
        assertEquals(2, deserialized.getAttendanceRecords().size());
        assertEquals("PRESENT", deserialized.getAttendanceRecords().get(0).getStatus());
        assertEquals("ABSENT", deserialized.getAttendanceRecords().get(1).getStatus());
    }
}
