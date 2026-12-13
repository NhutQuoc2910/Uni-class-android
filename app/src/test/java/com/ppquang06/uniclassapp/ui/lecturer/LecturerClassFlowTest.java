package com.ppquang06.uniclassapp.ui.lecturer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.ppquang06.uniclassapp.data.api.UserClassApiService;
import com.ppquang06.uniclassapp.data.model.request.CreateAssignmentRequest;
import com.ppquang06.uniclassapp.data.model.request.CreateMaterialRequest;
import com.ppquang06.uniclassapp.data.model.request.GradeSubmissionRequest;
import com.ppquang06.uniclassapp.data.model.response.AssignmentSubmissionListResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassMemberItemResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassStatisticsResponse;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.LiveAttendanceSessionResponse;
import com.ppquang06.uniclassapp.data.model.response.SemesterItem;
import com.ppquang06.uniclassapp.ui.lecturer.classes.LecturerManagementViewModel;

import org.junit.Before;
import org.junit.Test;

import java.time.Instant;
import java.util.Collections;

import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class LecturerClassFlowTest {

    private Gson gson;

    @Before
    public void setUp() {
        gson = new Gson();
    }

    @Test
    public void classListUrlIncludesSemesterOnlyWhenSelected() {
        UserClassApiService api = new Retrofit.Builder()
                .baseUrl("https://example.test/api/v1/")
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()
                .create(UserClassApiService.class);

        assertEquals("/api/v1/semesters", api.getSemesters().request().url().encodedPath());
        assertEquals("/api/v1/classes", api.getClasses(null).request().url().encodedPath());
        assertNull(api.getClasses(null).request().url().query());

        String semesterId = "f5f68bce-8242-45e9-bfd6-f5261f8e709a";
        assertEquals(semesterId,
                api.getClasses(semesterId).request().url().queryParameter("semesterId"));
    }

    @Test
    public void classListAndDetailReadCapacityAndEnrollmentVisibility() {
        String json = "{\"semesterId\":\"semester-1\",\"semesterStartDate\":\"2026-09-01\","
                + "\"semesterEndDate\":\"2026-12-31\",\"status\":\"ACTIVE\","
                + "\"maxStudents\":50,\"enrolledCount\":43,\"effectiveVisibility\":\"PRIVATE\"}";

        CourseClassItem item = gson.fromJson(json, CourseClassItem.class);
        assertEquals("semester-1", item.getSemesterId());
        assertEquals(50, item.getMaxStudents());
        assertEquals(43, item.getEnrolledCount());
        assertEquals("PRIVATE", item.getEffectiveVisibility());

        ClassDetailResponse detail = gson.fromJson(json, ClassDetailResponse.class);
        assertEquals("semester-1", detail.getSemesterId());
        assertEquals("2026-09-01", detail.getSemesterStartDate());
        assertEquals("2026-12-31", detail.getSemesterEndDate());
        assertEquals(50, detail.getMaxStudents());
        assertEquals(43, detail.getEnrolledCount());
        assertEquals("PRIVATE", detail.getEffectiveVisibility());
    }

    @Test
    public void otherRequestDtos_serializationAndDeserialization() {
        CreateMaterialRequest matReq = new CreateMaterialRequest("Slide Bài 1", "https://cdn.example.com/slide1.pdf", "PDF", true);
        String matJson = gson.toJson(matReq);
        CreateMaterialRequest matDeserialized = gson.fromJson(matJson, CreateMaterialRequest.class);
        assertEquals("Slide Bài 1", matDeserialized.getTitle());
        assertTrue(matDeserialized.getUrgentAnnouncement());

        CreateAssignmentRequest assignReq = new CreateAssignmentRequest("Bài tập 1", "Mô tả", "2026-11-01T23:59:00Z", "https://cdn.example.com/spec.pdf", true, false);
        String assignJson = gson.toJson(assignReq);
        CreateAssignmentRequest assignDeserialized = gson.fromJson(assignJson, CreateAssignmentRequest.class);
        assertEquals("Bài tập 1", assignDeserialized.getTitle());
        assertFalse(assignDeserialized.getAllowLate());

        GradeSubmissionRequest gradeReq = new GradeSubmissionRequest(9.5, "Làm tốt", true);
        String gradeJson = gson.toJson(gradeReq);
        GradeSubmissionRequest gradeDeserialized = gson.fromJson(gradeJson, GradeSubmissionRequest.class);
        assertEquals(Double.valueOf(9.5), gradeDeserialized.getScore());
        assertTrue(gradeDeserialized.getPublishAll());

    }

    @Test
    public void classMemberItemResponse_serializationAndDeserialization() {
        ClassMemberItemResponse.MemberAssignmentSummary summary = new ClassMemberItemResponse.MemberAssignmentSummary(
                "assign-1", "Bài tập 1", "2026-11-01", true, "2026-10-30T10:00:00Z", 9.0
        );

        ClassMemberItemResponse member = new ClassMemberItemResponse(
                "student-001",
                "Trần Thị B",
                "b@uit.edu.vn",
                "21520001",
                "B",
                95,
                1,
                15,
                4,
                4,
                8.7,
                Collections.singletonList(summary)
        );

        String json = gson.toJson(member);
        assertTrue(json.contains("\"studentCode\":\"21520001\""));
        assertTrue(json.contains("\"recentAssignments\":["));

        ClassMemberItemResponse deserialized = gson.fromJson(json, ClassMemberItemResponse.class);
        assertEquals("student-001", deserialized.getStudentId());
        assertEquals("Trần Thị B", deserialized.getFullName());
        assertEquals(95, deserialized.getAttendanceRate());
        assertEquals(Double.valueOf(8.7), deserialized.getAverageScore());
        assertEquals(1, deserialized.getRecentAssignments().size());
        assertEquals(Double.valueOf(9.0), deserialized.getRecentAssignments().get(0).getScore());
    }

    @Test
    public void assignmentSubmissionListResponse_serializationAndDeserialization() {
        AssignmentSubmissionListResponse.SubmissionItem item = new AssignmentSubmissionListResponse.SubmissionItem(
                "sub-1", "student-1", "Nguyễn Văn C", "21520002", "C", true, false, "2026-10-29", "https://cdn.example.com/b1.zip", 8.5, "Bài làm khá"
        );

        AssignmentSubmissionListResponse response = new AssignmentSubmissionListResponse(
                "assign-1", "Bài tập Figma", "NT118.O21", "2026-11-01 23:59", 40, 35, 10, 30, 5, 5,
                Collections.singletonList(item)
        );

        String json = gson.toJson(response);
        AssignmentSubmissionListResponse deserialized = gson.fromJson(json, AssignmentSubmissionListResponse.class);

        assertEquals("assign-1", deserialized.getAssignmentId());
        assertEquals(40, deserialized.getTotalStudents());
        assertEquals(35, deserialized.getSubmittedCount());
        assertEquals(1, deserialized.getSubmissions().size());
        assertEquals(Double.valueOf(8.5), deserialized.getSubmissions().get(0).getScore());
    }

    @Test
    public void liveAttendanceSessionResponse_serializationAndDeserialization() {
        String json = "{\"sessionId\":\"sess-1\",\"status\":\"OPEN\",\"presentCount\":38,"
                + "\"attendees\":[{\"studentId\":\"student-1\",\"status\":\"PRESENT\"}]}";
        LiveAttendanceSessionResponse deserialized = gson.fromJson(json, LiveAttendanceSessionResponse.class);

        assertEquals("sess-1", deserialized.getSessionId());
        assertEquals("OPEN", deserialized.getStatus());
        assertEquals(38, deserialized.getPresentCount());
        assertEquals(1, deserialized.getAttendees().size());
        assertEquals("PRESENT", deserialized.getAttendees().get(0).getStatus());
    }

    @Test
    public void classStatisticsResponse_serializationAndDeserialization() {
        ClassStatisticsResponse.ScoreBucket b1 = new ClassStatisticsResponse.ScoreBucket("8–9", 15, 33);
        ClassStatisticsResponse stats = new ClassStatisticsResponse(
                "class-1", "NT118.O21", "Thiết kế UI", "HK1 (2026-2027)", "ACTIVE",
                45, 92, 3, 8.2,
                Collections.emptyList(),
                Collections.singletonList(b1)
        );

        String json = gson.toJson(stats);
        ClassStatisticsResponse deserialized = gson.fromJson(json, ClassStatisticsResponse.class);

        assertEquals("class-1", deserialized.getClassId());
        assertEquals(92, deserialized.getAttendanceRate());
        assertEquals(8.2, deserialized.getAverageScore(), 0.001);
        assertEquals(1, deserialized.getScoreDistribution().size());
        assertEquals("8–9", deserialized.getScoreDistribution().get(0).getLabel());
    }

    @Test
    public void marksAnActiveSemesterCurrentOnVietnameseStartAndEndDates() {
        SemesterItem semester = gson.fromJson(
                "{\"startDate\":\"2026-09-01\",\"endDate\":\"2026-09-30\",\"status\":\"ACTIVE\"}",
                SemesterItem.class);
        assertFalse(LecturerManagementViewModel.isCurrentSemester(
                semester, Instant.parse("2026-08-31T16:59:59Z")));
        assertTrue(LecturerManagementViewModel.isCurrentSemester(
                semester, Instant.parse("2026-08-31T17:00:00Z")));
        assertTrue(LecturerManagementViewModel.isCurrentSemester(
                semester, Instant.parse("2026-09-30T16:59:59Z")));
        assertFalse(LecturerManagementViewModel.isCurrentSemester(
                semester, Instant.parse("2026-09-30T17:00:00Z")));

        SemesterItem undatedSemester = gson.fromJson("{\"status\":\"ACTIVE\"}", SemesterItem.class);
        assertFalse(LecturerManagementViewModel.isCurrentSemester(
                undatedSemester, Instant.parse("2026-09-15T00:00:00Z")));

        SemesterItem archivedSemester = gson.fromJson(
                "{\"startDate\":\"2026-09-01\",\"endDate\":\"2026-09-30\",\"status\":\"ARCHIVED\"}",
                SemesterItem.class);
        assertFalse(LecturerManagementViewModel.isCurrentSemester(
                archivedSemester, Instant.parse("2026-09-15T00:00:00Z")));
    }

    @Test
    public void classDetailResponse_emptyListsAndZeroMetrics_deserializesCleanly() {
        ClassDetailResponse response = new ClassDetailResponse();
        response.setId("c-empty-001");
        response.setCode("NT118.NEW");
        response.setName("Lớp mới tạo");
        response.setSemester("HK1 (2026-2027)");
        response.setRoom("B1.01");
        response.setLecturerName("TS. Nguyễn Văn A");
        response.setEnrolledCount(0);
        response.setAttendanceRate(0);
        response.setPresentCount(0);
        response.setAbsentCount(0);
        response.setTotalSessions(15);
        response.setAnnouncements(Collections.emptyList());
        response.setMaterials(Collections.emptyList());
        response.setAssignments(Collections.emptyList());

        String json = gson.toJson(response);
        ClassDetailResponse deserialized = gson.fromJson(json, ClassDetailResponse.class);

        response.setStatus("ARCHIVED");
        json = gson.toJson(response);
        deserialized = gson.fromJson(json, ClassDetailResponse.class);
        assertEquals("ARCHIVED", deserialized.getStatus());

        assertEquals(0, deserialized.getEnrolledCount());
        assertEquals(0, deserialized.getAttendanceRate());
        assertEquals(0, deserialized.getPresentCount());
        assertEquals(0, deserialized.getAbsentCount());
        assertNotNull(deserialized.getAnnouncements());
        assertTrue(deserialized.getAnnouncements().isEmpty());
        assertNotNull(deserialized.getMaterials());
        assertTrue(deserialized.getMaterials().isEmpty());
        assertNotNull(deserialized.getAssignments());
        assertTrue(deserialized.getAssignments().isEmpty());
    }
}
