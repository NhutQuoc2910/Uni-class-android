package com.ppquang06.uniclassapp.ui.lecturer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.ui.common.attendance.AttendanceStatus;
import com.ppquang06.uniclassapp.ui.lecturer.attendance.AttendanceViewModel;
import com.ppquang06.uniclassapp.data.model.response.ClassMemberItemResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassStatisticsResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassStatisticsResponse.ScoreBucket;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.LiveAttendanceSessionResponse;
import com.ppquang06.uniclassapp.data.model.response.LiveAttendanceSessionResponse.AttendeeItem;
import com.ppquang06.uniclassapp.ui.lecturer.attendance.AttendanceRoster;
import com.ppquang06.uniclassapp.ui.lecturer.classes.LecturerClassStatisticsFragment;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class LecturerAttendanceAndStatsFlowTest {

    private Gson gson;

    @Before
    public void setUp() {
        gson = new Gson();
    }

    @Test
    public void statisticsSeparatesAttendanceOfCompletedLessonsFromSessionProgress() {
        ClassStatisticsResponse stats = gson.fromJson(
                "{\"attendanceRate\":80,\"plannedSessions\":10,\"completedAttendanceSessions\":5,"
                        + "\"recordedAttendanceCount\":100,\"attendanceSummary\":{\"plannedLessonCount\":10,"
                        + "\"completedLessonCount\":7,\"closedSessionCount\":5,\"presentCount\":80,"
                        + "\"expectedCount\":140,\"rate\":57.1}}", ClassStatisticsResponse.class);

        assertEquals("57,1%", LecturerClassStatisticsFragment.formatAttendanceRate(stats));
        assertEquals(50, LecturerClassStatisticsFragment.sessionProgress(5, 10));
        assertEquals(100, LecturerClassStatisticsFragment.sessionProgress(12, 10));
        assertEquals(0, LecturerClassStatisticsFragment.sessionProgress(5, 0));
    }

    @Test
    public void statisticsDoesNotTreatUnknownAttendanceAsZero() {
        ClassStatisticsResponse legacy = gson.fromJson("{\"attendanceRate\":85}", ClassStatisticsResponse.class);
        ClassStatisticsResponse beforeFirstLesson = gson.fromJson(
                "{\"attendanceSummary\":{\"expectedCount\":0,\"rate\":null}}", ClassStatisticsResponse.class);
        ClassStatisticsResponse noCheckIn = gson.fromJson(
                "{\"attendanceSummary\":{\"expectedCount\":1,\"rate\":0}}", ClassStatisticsResponse.class);

        assertEquals("—", LecturerClassStatisticsFragment.formatAttendanceRate(legacy));
        assertEquals("—", LecturerClassStatisticsFragment.formatAttendanceRate(beforeFirstLesson));
        assertEquals("0%", LecturerClassStatisticsFragment.formatAttendanceRate(noCheckIn));
    }

    @Test
    public void attendanceMessagesUseTheSameCodesAsTheBackend() {
        assertEquals(R.string.attendance_location_timeout, AttendanceViewModel.errorMessage(40028));
        assertEquals(R.string.attendance_location_inaccurate_student, AttendanceViewModel.errorMessage(40029));
        assertEquals(R.string.attendance_location_mock, AttendanceViewModel.errorMessage(40030));
        assertEquals(R.string.attendance_occurrence_unavailable, AttendanceViewModel.errorMessage(40031));
        assertEquals(R.string.attendance_marked_absent, AttendanceViewModel.errorMessage(40032));
        for (int scheduleCode = 40023; scheduleCode <= 40027; scheduleCode++) {
            assertEquals(R.string.attendance_send_error, AttendanceViewModel.errorMessage(scheduleCode));
        }
    }

    @Test
    public void rosterDistinguishesGpsReportsFromLecturerMarksAndOlderRecords() {
        for (String source : new String[]{"DEVICE_REPORTED_GPS", "LECTURER"}) {
            AttendeeItem row = gson.fromJson("{\"source\":\"" + source + "\"}", AttendeeItem.class);
            assertEquals("LECTURER".equals(source) ? R.string.attendance_source_lecturer
                    : R.string.attendance_source_device, AttendanceStatus.sourceLabel(row.getSource()));
        }
        assertEquals(0, AttendanceStatus.sourceLabel(gson.fromJson("{}", AttendeeItem.class).getSource()));
    }

    @Test
    public void rosterKeepsClassCountsAndFiltersAfterTwoUpdates() {
        List<AttendeeItem> roster = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            roster.add(new AttendeeItem("s" + i, i == 6 ? "Đặng Văn An" : "Nguyễn Văn An",
                    String.valueOf(21520000 + i), null, "PENDING", null));
        }
        assertEquals(99, AttendanceRoster.filter(roster, "nguyen", "PENDING", false).size());
        assertEquals("s6", AttendanceRoster.filter(roster, "Đăng", "PENDING", false).get(0).getStudentId());
        assertEquals("s2", AttendanceRoster.filter(roster, "21520002", "PENDING", false).get(0).getStudentId());
        assertEquals("s6", AttendanceRoster.filter(roster, "", null, false).get(0).getStudentId());

        roster.set(5, new AttendeeItem("s5", "Nguyễn Văn An", "21520005", null, "PRESENT", null));
        roster.set(6, new AttendeeItem("s6", "Đặng Văn An", "21520006", null, "ABSENT", null));
        assertEquals(100, roster.size());
        assertEquals(98, AttendanceRoster.filter(roster, "An", "PENDING", false).size());
        assertEquals("s5", AttendanceRoster.filter(roster, "", null, true).get(0).getStudentId());
    }

    @Test
    public void acceptsOnlyNewerSnapshotsForTheCurrentSession() {
        LiveAttendanceSessionResponse current = snapshot("ses-101", 42, "OPEN");
        assertEquals(100, current.getTotalStudents());
        assertEquals(60, current.getPendingCount());
        assertFalse(AttendanceRoster.shouldApplySnapshot("ses-101", current, snapshot("another-session", 43, "OPEN"), false));
        assertFalse(AttendanceRoster.shouldApplySnapshot("ses-101", current, snapshot("ses-101", 41, "OPEN"), true));
        assertTrue(AttendanceRoster.shouldApplySnapshot("ses-101", current, snapshot("ses-101", 43, "CLOSED"), false));
        assertFalse(AttendanceRoster.shouldApplySnapshot("ses-101", current, snapshot("ses-101", 42, "OPEN"), false));
        assertTrue(AttendanceRoster.shouldApplySnapshot("ses-101", current, snapshot("ses-101", 42, "OPEN"), true));
        assertFalse(AttendanceRoster.shouldApplySnapshot("ses-101", snapshot("ses-101", 43, "CLOSED"),
                snapshot("ses-101", 43, "OPEN"), true));
    }

    private LiveAttendanceSessionResponse snapshot(String id, int revision, String status) {
        return gson.fromJson("{\"sessionId\":\"" + id + "\",\"revision\":" + revision
                + ",\"status\":\"" + status + "\",\"totalStudents\":100,\"presentCount\":38,"
                + "\"absentCount\":2,\"pendingCount\":60,\"scheduledEndAt\":\"2026-12-12T03:00:00Z\"}",
                LiveAttendanceSessionResponse.class);
    }

    // =========================================================================
    // 3. Warning Absence Calculation (>20% Threshold) Tests
    // =========================================================================

    @Test
    public void testWarningAbsenceCalculation() {
        int totalSessions = 15;

        // 3 absences = 3/15 = 20.0% -> NOT exceeding 20%
        assertFalse(isAbsenceExceedingThreshold(3, totalSessions, 0.20));

        // 4 absences = 4/15 = 26.67% -> EXCEEDING 20%
        assertTrue(isAbsenceExceedingThreshold(4, totalSessions, 0.20));

        // 5 absences = 5/15 = 33.33% -> EXCEEDING 20%
        assertTrue(isAbsenceExceedingThreshold(5, totalSessions, 0.20));
    }

    @Test
    public void testFilterWarningStudents() {
        List<ClassMemberItemResponse> members = new ArrayList<>();
        members.add(new ClassMemberItemResponse("s1", "Nguyễn Văn An", "an@uit.edu.vn", "21520001", "NA", 93, 1, 15, 3, 3, 8.5, null));
        members.add(new ClassMemberItemResponse("s2", "Trần Thị Bích", "bich@uit.edu.vn", "21520002", "TB", 87, 2, 15, 3, 3, 7.5, null));
        members.add(new ClassMemberItemResponse("s3", "Lê Hoàng Cường", "cuong@uit.edu.vn", "21520003", "LC", 80, 3, 15, 2, 3, 6.0, null));
        members.add(new ClassMemberItemResponse("s4", "Phạm Đăng Dũng", "dung@uit.edu.vn", "21520004", "PD", 73, 4, 15, 1, 3, 5.0, null)); // >20%
        members.add(new ClassMemberItemResponse("s5", "Hoàng Mai Em", "em@uit.edu.vn", "21520005", "HE", 67, 5, 15, 1, 3, 4.5, null)); // >20%

        List<ClassMemberItemResponse> warningStudents = filterWarningStudents(members, 0.20);
        assertEquals(2, warningStudents.size());
        assertEquals("21520004", warningStudents.get(0).getStudentCode());
        assertEquals("21520005", warningStudents.get(1).getStudentCode());
    }

    // =========================================================================
    // 4. 6-Bucket Score Distribution Calculation Tests
    // =========================================================================

    @Test
    public void testScoreDistributionBuckets() {
        List<Double> scores = Arrays.asList(
                1.5,        // 0-2 (1)
                2.5, 3.8,   // 2-4 (2)
                4.2, 5.0, 5.5, 5.8, // 4-6 (4)
                6.5, 7.0, 7.2, 7.5, 7.8, // 6-8 (5)
                8.2, 8.5, 8.8, // 8-9 (3)
                9.2, 9.8    // 9-10 (2)
        );

        List<ScoreBucket> buckets = computeScoreDistribution(scores);
        assertEquals(6, buckets.size());

        assertEquals("0–2", buckets.get(0).getLabel());
        assertEquals(1, buckets.get(0).getCount());

        assertEquals("2–4", buckets.get(1).getLabel());
        assertEquals(2, buckets.get(1).getCount());

        assertEquals("4–6", buckets.get(2).getLabel());
        assertEquals(4, buckets.get(2).getCount());

        assertEquals("6–8", buckets.get(3).getLabel());
        assertEquals(5, buckets.get(3).getCount());

        assertEquals("8–9", buckets.get(4).getLabel());
        assertEquals(3, buckets.get(4).getCount());

        assertEquals("9–10", buckets.get(5).getLabel());
        assertEquals(2, buckets.get(5).getCount());

        // Total count matches sample size
        int totalCalculated = 0;
        int totalPercentage = 0;
        for (ScoreBucket b : buckets) {
            totalCalculated += b.getCount();
            totalPercentage += b.getPercentage();
        }
        assertEquals(scores.size(), totalCalculated);
        assertTrue("Total percentage should be approximately 100%", totalPercentage >= 98 && totalPercentage <= 102);
    }

    @Test
    public void testEmptyScoreDistribution_allBucketsZero() {
        List<Double> emptyScores = new ArrayList<>();
        List<ScoreBucket> buckets = computeScoreDistribution(emptyScores);
        assertEquals(6, buckets.size());

        for (ScoreBucket b : buckets) {
            assertEquals(0, b.getCount());
            assertEquals(0, b.getPercentage());
        }
    }

    @Test
    public void testAverageScoreCalculation() {
        List<Double> scores = Arrays.asList(8.0, 7.0, 9.0, 8.0);
        double avg = calculateAverage(scores);
        assertEquals(8.0, avg, 0.001);

        assertEquals(0.0, calculateAverage(new ArrayList<>()), 0.001);
    }

    // =========================================================================
    // 5. Archive Class Status Transition Tests
    // =========================================================================

    @Test
    public void testArchiveClassStatusTransition() {
        CourseClassItem courseClass = new CourseClassItem(
                "c-01", "NT118.Q11", "Mạng máy tính", "HK1 (2026-2027)", "B2.10", "TS. Nguyễn Văn B",
                "K7M-2QX", "ACTIVE", 60, 42
        );

        assertTrue("Class should be active initially", isClassActive(courseClass));
        assertFalse("Class should not be archived initially", isClassArchived(courseClass));

        // Perform archive transition
        courseClass.setStatus("ARCHIVED");

        assertFalse("Class should not be active after archive", isClassActive(courseClass));
        assertTrue("Class should be archived after transition", isClassArchived(courseClass));
    }

    @Test
    public void testClassStatisticsResponseDto() {
        ClassStatisticsResponse stats = new ClassStatisticsResponse(
                "c-01", "NT118.Q11", "Mạng máy tính", "HK1 (2026-2027)", "ACTIVE",
                42, 88, 3, 7.8, new ArrayList<>(), new ArrayList<>()
        );

        assertEquals("c-01", stats.getClassId());
        assertEquals(88, stats.getAttendanceRate());
        assertEquals(3, stats.getWarningAbsentCount());
        assertEquals(7.8, stats.getAverageScore(), 0.001);
    }

    // =========================================================================
    // Helper Logic Methods Matching Application Code
    // =========================================================================

    private boolean isAbsenceExceedingThreshold(int absentSessions, int totalSessions, double threshold) {
        if (totalSessions <= 0) return false;
        double ratio = (double) absentSessions / totalSessions;
        return ratio > threshold;
    }

    private List<ClassMemberItemResponse> filterWarningStudents(List<ClassMemberItemResponse> list, double threshold) {
        List<ClassMemberItemResponse> result = new ArrayList<>();
        if (list == null) return result;
        for (ClassMemberItemResponse m : list) {
            int total = m.getTotalSessions() > 0 ? m.getTotalSessions() : 15;
            if (isAbsenceExceedingThreshold(m.getAbsentSessions(), total, threshold)) {
                result.add(m);
            }
        }
        return result;
    }

    private List<ScoreBucket> computeScoreDistribution(List<Double> scores) {
        int[] counts = new int[6];
        if (scores != null) {
            for (Double s : scores) {
                if (s == null) continue;
                if (s >= 0.0 && s < 2.0) counts[0]++;
                else if (s >= 2.0 && s < 4.0) counts[1]++;
                else if (s >= 4.0 && s < 6.0) counts[2]++;
                else if (s >= 6.0 && s < 8.0) counts[3]++;
                else if (s >= 8.0 && s < 9.0) counts[4]++;
                else if (s >= 9.0 && s <= 10.0) counts[5]++;
            }
        }

        int total = scores != null ? scores.size() : 0;
        List<ScoreBucket> buckets = new ArrayList<>();
        String[] labels = new String[]{"0–2", "2–4", "4–6", "6–8", "8–9", "9–10"};

        for (int i = 0; i < 6; i++) {
            int pct = total > 0 ? (int) Math.round((counts[i] * 100.0) / total) : 0;
            buckets.add(new ScoreBucket(labels[i], counts[i], pct));
        }
        return buckets;
    }

    private double calculateAverage(List<Double> scores) {
        if (scores == null || scores.isEmpty()) return 0.0;
        double sum = 0.0;
        for (Double s : scores) {
            sum += (s != null ? s : 0.0);
        }
        return sum / scores.size();
    }

    private boolean isClassActive(CourseClassItem item) {
        return item != null && "ACTIVE".equalsIgnoreCase(item.getStatus());
    }

    private boolean isClassArchived(CourseClassItem item) {
        return item != null && "ARCHIVED".equalsIgnoreCase(item.getStatus());
    }
}
