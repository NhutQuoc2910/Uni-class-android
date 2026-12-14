package com.ppquang06.uniclassapp.data.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.ppquang06.uniclassapp.data.model.request.AttendanceCheckInRequest;
import com.ppquang06.uniclassapp.data.model.request.AttendanceLocationRequest;
import com.ppquang06.uniclassapp.data.model.request.OpenAttendanceSessionRequest;
import com.ppquang06.uniclassapp.data.model.request.UpdateAttendanceStatusRequest;
import com.ppquang06.uniclassapp.data.model.request.SubmitAssignmentRequest;
import com.ppquang06.uniclassapp.data.model.response.AssignmentDetailResponse;
import com.ppquang06.uniclassapp.data.model.response.AttendanceCheckInResponse;
import com.ppquang06.uniclassapp.data.model.response.AttendanceSummaryResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse.MaterialItem;
import com.ppquang06.uniclassapp.data.model.response.ClassMemberItemResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassStatisticsResponse;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.HomeSummaryResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassGradesResponse;
import com.ppquang06.uniclassapp.ui.student.classes.ClassMaterialsTabFragment;
import com.ppquang06.uniclassapp.ui.student.classes.ClassMaterialsTabFragment.MaterialFilter;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class AssignmentAndAttendanceDtoTest {

    private Gson gson;

    @Before
    public void setUp() {
        gson = new Gson();
    }

    @Test
    public void attendanceSummaryMatchesSpringAcrossAllResponseScopes() {
        String json = "{\"attendanceSummary\":{\"plannedLessonCount\":10,\"completedLessonCount\":7,"
                + "\"closedSessionCount\":5,\"presentCount\":80,\"expectedCount\":140,"
                + "\"recordedAbsentCount\":20,\"plannedExpectedCount\":200,\"rate\":57.1}}";
        List<AttendanceSummaryResponse> summaries = Arrays.asList(
                gson.fromJson(json, ClassDetailResponse.class).getAttendanceSummary(),
                gson.fromJson(json, ClassMemberItemResponse.class).getAttendanceSummary(),
                gson.fromJson(json, ClassStatisticsResponse.class).getAttendanceSummary(),
                gson.fromJson(json, CourseClassItem.class).getAttendanceSummary(),
                gson.fromJson(json, HomeSummaryResponse.class).getAttendanceSummary());
        for (AttendanceSummaryResponse summary : summaries) {
            assertEquals(Long.valueOf(10), summary.getPlannedLessonCount());
            assertEquals(Long.valueOf(7), summary.getCompletedLessonCount());
            assertEquals(Long.valueOf(5), summary.getClosedSessionCount());
            assertEquals(Long.valueOf(80), summary.getPresentCount());
            assertEquals(Long.valueOf(140), summary.getExpectedCount());
            assertEquals(Long.valueOf(20), summary.getRecordedAbsentCount());
            assertEquals(Long.valueOf(200), summary.getPlannedExpectedCount());
            assertEquals(Double.valueOf(57.1), summary.getRate());
        }
    }

    @Test
    public void attendanceSummaryDistinguishesZeroFromUnknown() {
        String zero = "{\"attendanceSummary\":{\"expectedCount\":7,\"presentCount\":0,\"rate\":0}}";
        String unknown = "{\"attendanceSummary\":{\"expectedCount\":0,\"rate\":null}}";
        assertEquals(Double.valueOf(0), gson.fromJson(zero, HomeSummaryResponse.class).getAttendanceSummary().getRate());
        assertNull(gson.fromJson(unknown, ClassDetailResponse.class).getAttendanceSummary().getRate());
        assertNull(gson.fromJson(unknown, ClassDetailResponse.class).getAttendanceSummary().getPresentCount());
        assertNull(gson.fromJson("{\"attendanceRate\":100}", HomeSummaryResponse.class).getAttendanceSummary());
    }

    @Test
    public void submitAssignmentRequest_serializationAndDeserialization() {
        SubmitAssignmentRequest request = new SubmitAssignmentRequest("https://storage.example.com/reports/hw1.pdf", "hw1.pdf");
        String json = gson.toJson(request);

        assertTrue(json.contains("\"fileUrl\":\"https://storage.example.com/reports/hw1.pdf\""));
        assertTrue(json.contains("\"fileName\":\"hw1.pdf\""));

        SubmitAssignmentRequest deserialized = gson.fromJson(json, SubmitAssignmentRequest.class);
        assertEquals("https://storage.example.com/reports/hw1.pdf", deserialized.getFileUrl());
        assertEquals("hw1.pdf", deserialized.getFileName());

        // Single-arg constructor
        SubmitAssignmentRequest singleArg = new SubmitAssignmentRequest("https://storage.example.com/reports/hw2.pdf");
        assertEquals("https://storage.example.com/reports/hw2.pdf", singleArg.getFileUrl());
        assertNull(singleArg.getFileName());
    }

    @Test
    public void attendanceRequestsMatchSpringContract() {
        AttendanceLocationRequest location = new AttendanceLocationRequest(10.87, 106.803, 19, false, 125);
        AttendanceCheckInRequest request = new AttendanceCheckInRequest("session-id", "device-id", location);
        JsonObject json = gson.toJsonTree(request).getAsJsonObject();
        assertEquals(3, json.size());
        assertEquals("session-id", json.get("sessionId").getAsString());
        assertEquals("device-id", json.get("deviceId").getAsString());
        JsonObject coordinates = json.getAsJsonObject("location");
        assertEquals(5, coordinates.size());
        assertEquals(10.87, coordinates.get("latitude").getAsDouble(), 0.001);
        assertEquals(106.803, coordinates.get("longitude").getAsDouble(), 0.001);
        assertEquals(19, coordinates.get("accuracyMeters").getAsDouble(), 0.001);
        assertEquals(false, coordinates.get("isMock").getAsBoolean());
        assertEquals(125, coordinates.get("ageMillis").getAsLong());

        JsonObject open = gson.toJsonTree(new OpenAttendanceSessionRequest("schedule/class/2026-12-12", location)).getAsJsonObject();
        assertEquals(2, open.size());
        assertEquals("schedule/class/2026-12-12", open.get("occurrenceKey").getAsString());
        assertEquals(coordinates, open.getAsJsonObject("location"));
        assertEquals("{\"status\":\"ABSENT\"}", gson.toJson(new UpdateAttendanceStatusRequest("ABSENT")));
    }

    @Test
    public void assignmentDetailResponse_serializationAndDeserialization() {
        String json = "{\n" +
                "  \"id\": \"assign-1\",\n" +
                "  \"classId\": \"class-10\",\n" +
                "  \"classCode\": \"NT118.Q11\",\n" +
                "  \"className\": \"Phát triển ứng dụng di động\",\n" +
                "  \"lecturerName\": \"ThS. Nguyễn Văn A\",\n" +
                "  \"title\": \"Bài tập lớn tuần 3\",\n" +
                "  \"description\": \"Xây dựng giao diện ứng dụng theo bản vẽ Figma\",\n" +
                "  \"deadline\": \"2026-11-15T23:59:59Z\",\n" +
                "  \"attachmentUrl\": \"https://example.com/specs.pdf\",\n" +
                "  \"submitted\": true,\n" +
                "  \"submittedFileUrl\": \"https://example.com/submission.zip\",\n" +
                "  \"submittedAt\": \"2026-11-14T20:15:00Z\",\n" +
                "  \"score\": 9.5,\n" +
                "  \"feedback\": \"Giao diện chuẩn chỉ, code sạch sẽ\"\n" +
                "}";

        AssignmentDetailResponse response = gson.fromJson(json, AssignmentDetailResponse.class);
        assertNotNull(response);
        assertEquals("assign-1", response.getId());
        assertEquals("class-10", response.getClassId());
        assertEquals("NT118.Q11", response.getClassCode());
        assertEquals("Phát triển ứng dụng di động", response.getClassName());
        assertEquals("ThS. Nguyễn Văn A", response.getLecturerName());
        assertEquals("Bài tập lớn tuần 3", response.getTitle());
        assertEquals("Xây dựng giao diện ứng dụng theo bản vẽ Figma", response.getDescription());
        assertEquals("2026-11-15T23:59:59Z", response.getDeadline());
        assertEquals("https://example.com/specs.pdf", response.getAttachmentUrl());
        assertTrue(response.isSubmitted());
        assertEquals("https://example.com/submission.zip", response.getSubmittedFileUrl());
        assertEquals("2026-11-14T20:15:00Z", response.getSubmittedAt());
        assertEquals(Double.valueOf(9.5), response.getScore());
        assertEquals("Giao diện chuẩn chỉ, code sạch sẽ", response.getFeedback());

        // Re-serialize and verify
        String reSerialized = gson.toJson(response);
        assertTrue(reSerialized.contains("\"submitted\":true"));
        assertTrue(reSerialized.contains("\"score\":9.5"));
    }

    @Test
    public void attendanceCheckInResponse_serializationAndDeserialization() {
        String json = "{\n" +
                "  \"recordId\": \"rec-456\",\n" +
                "  \"sessionId\": \"sess-789\",\n" +
                "  \"classCode\": \"NT118\",\n" +
                "  \"className\": \"Ứng dụng di động\",\n" +
                "  \"room\": \"B4.02\",\n" +
                "  \"lecturerName\": \"ThS. Nguyễn Văn A\",\n" +
                "  \"scannedAt\": \"2026-10-28T08:15:30Z\",\n" +
                "  \"status\": \"PRESENT\",\n" +
                "  \"distanceMeters\": 12.5\n" +
                "}";

        AttendanceCheckInResponse response = gson.fromJson(json, AttendanceCheckInResponse.class);
        assertNotNull(response);
        assertEquals("rec-456", response.getRecordId());
        assertEquals("sess-789", response.getSessionId());
        assertEquals("NT118", response.getClassCode());
        assertEquals("Ứng dụng di động", response.getClassName());
        assertEquals("B4.02", response.getRoom());
        assertEquals("ThS. Nguyễn Văn A", response.getLecturerName());
        assertEquals("2026-10-28T08:15:30Z", response.getScannedAt());
        assertEquals("PRESENT", response.getStatus());
        assertEquals(12.5, response.getDistanceMeters(), 0.001);
    }

    @Test
    public void classGradesResponse_serializationAndDeserialization() {
        ClassGradesResponse.GradeItem item1 = new ClassGradesResponse.GradeItem(
                "assign-1", "Lab 1", "2026-10-10T10:00:00Z", true, 9.0, "Tốt", "Trần Minh Khoa", "TMK"
        );
        ClassGradesResponse.GradeItem item2 = new ClassGradesResponse.GradeItem(
                "assign-2", "Lab 2", null, false, null, null, "Trần Minh Khoa", "TMK"
        );

        ClassGradesResponse response = new ClassGradesResponse(
                "class-1",
                "NT118.Q11",
                "Phát triển ứng dụng",
                "ThS. Trần Minh Khoa",
                9.0,
                1,
                2,
                Arrays.asList(item1, item2)
        );

        String json = gson.toJson(response);
        ClassGradesResponse deserialized = gson.fromJson(json, ClassGradesResponse.class);

        assertNotNull(deserialized);
        assertEquals("class-1", deserialized.getClassId());
        assertEquals("NT118.Q11", deserialized.getClassCode());
        assertEquals("Phát triển ứng dụng", deserialized.getClassName());
        assertEquals("ThS. Trần Minh Khoa", deserialized.getLecturerName());
        assertEquals(9.0, deserialized.getAverageScore(), 0.001);
        assertEquals(1, deserialized.getGradedCount());
        assertEquals(2, deserialized.getTotalAssignments());
        assertEquals(2, deserialized.getGrades().size());

        ClassGradesResponse.GradeItem dItem1 = deserialized.getGrades().get(0);
        assertEquals("assign-1", dItem1.getAssignmentId());
        assertEquals("Lab 1", dItem1.getAssignmentTitle());
        assertTrue(dItem1.isSubmitted());
        assertEquals(Double.valueOf(9.0), dItem1.getScore());
        assertEquals("Tốt", dItem1.getFeedback());
        assertEquals("Trần Minh Khoa", dItem1.getLecturerName());
        assertEquals("TMK", dItem1.getLecturerInitial());

        ClassGradesResponse.GradeItem dItem2 = deserialized.getGrades().get(1);
        assertFalse(dItem2.isSubmitted());
        assertNull(dItem2.getScore());
        assertNull(dItem2.getFeedback());
    }

    @Test
    public void materialFiltering_allFilterReturnsAllItems() {
        List<MaterialItem> items = Arrays.asList(
                new MaterialItem("1", "Tài liệu môn học.pdf", "https://example.com/1.pdf", "PDF", "2026-10-01"),
                new MaterialItem("2", "Đề cương chi tiết.docx", "https://example.com/2.docx", "WORD", "2026-10-02"),
                new MaterialItem("3", "Slide bài giảng chương 1.pptx", "https://example.com/3.pptx", "PPTX", "2026-10-03")
        );

        List<MaterialItem> result = ClassMaterialsTabFragment.filterMaterials(items, MaterialFilter.ALL);
        assertEquals(3, result.size());
    }

    @Test
    public void materialFiltering_pdfFilterMatchesOnlyPdf() {
        List<MaterialItem> items = Arrays.asList(
                new MaterialItem("1", "Tài liệu môn học.pdf", "https://example.com/1.pdf", "PDF", "2026-10-01"),
                new MaterialItem("2", "Tài liệu 2.pdf", "https://example.com/2.pdf", "pdf", "2026-10-02"),
                new MaterialItem("3", "Đề cương chi tiết.docx", "https://example.com/3.docx", "doc", "2026-10-03"),
                new MaterialItem("4", "Slide bài giảng.pptx", "https://example.com/4.pptx", "pptx", "2026-10-04")
        );

        List<MaterialItem> result = ClassMaterialsTabFragment.filterMaterials(items, MaterialFilter.PDF);
        assertEquals(2, result.size());
        assertEquals("1", result.get(0).getId());
        assertEquals("2", result.get(1).getId());
    }

    @Test
    public void materialFiltering_wordFilterMatchesDocAndWord() {
        List<MaterialItem> items = Arrays.asList(
                new MaterialItem("1", "Tài liệu môn học.pdf", "https://example.com/1.pdf", "PDF", "2026-10-01"),
                new MaterialItem("2", "Đề cương Word.doc", "https://example.com/2.doc", "DOC", "2026-10-02"),
                new MaterialItem("3", "Kế hoạch giảng dạy.docx", "https://example.com/3.docx", "docx", "2026-10-03"),
                new MaterialItem("4", "Biểu mẫu.word", "https://example.com/4.word", "word", "2026-10-04"),
                new MaterialItem("5", "Slide bài giảng.pptx", "https://example.com/5.pptx", "presentation", "2026-10-05")
        );

        List<MaterialItem> result = ClassMaterialsTabFragment.filterMaterials(items, MaterialFilter.WORD);
        assertEquals(3, result.size());
        assertEquals("2", result.get(0).getId());
        assertEquals("3", result.get(1).getId());
        assertEquals("4", result.get(2).getId());
    }

    @Test
    public void materialFiltering_powerPointFilterMatchesPptAndSlides() {
        List<MaterialItem> items = Arrays.asList(
                new MaterialItem("1", "Tài liệu môn học.pdf", "https://example.com/1.pdf", "PDF", "2026-10-01"),
                new MaterialItem("2", "Đề cương Word.docx", "https://example.com/2.docx", "DOCX", "2026-10-02"),
                new MaterialItem("3", "Chương 1.ppt", "https://example.com/3.ppt", "PPT", "2026-10-03"),
                new MaterialItem("4", "Chương 2.pptx", "https://example.com/4.pptx", "pptx", "2026-10-04"),
                new MaterialItem("5", "Bài thuyết trình.powerpoint", "https://example.com/5.ppt", "powerpoint", "2026-10-05"),
                new MaterialItem("6", "Slide tham khảo", "https://example.com/6.ppt", "slide", "2026-10-06")
        );

        List<MaterialItem> result = ClassMaterialsTabFragment.filterMaterials(items, MaterialFilter.POWERPOINT);
        assertEquals(4, result.size());
        assertEquals("3", result.get(0).getId());
        assertEquals("4", result.get(1).getId());
        assertEquals("5", result.get(2).getId());
        assertEquals("6", result.get(3).getId());
    }

    @Test
    public void materialFiltering_handlesNullAndEmptyCollectionsGracefully() {
        assertEquals(0, ClassMaterialsTabFragment.filterMaterials(null, MaterialFilter.PDF).size());
        assertEquals(0, ClassMaterialsTabFragment.filterMaterials(Collections.emptyList(), MaterialFilter.ALL).size());

        List<MaterialItem> itemsWithNulls = new ArrayList<>();
        itemsWithNulls.add(null);
        itemsWithNulls.add(new MaterialItem("1", "No Ext", "https://example.com/file", null, "2026-10-01"));
        itemsWithNulls.add(new MaterialItem("2", "Valid PDF", "https://example.com/file.pdf", "pdf", "2026-10-02"));

        List<MaterialItem> filtered = ClassMaterialsTabFragment.filterMaterials(itemsWithNulls, MaterialFilter.PDF);
        assertEquals(1, filtered.size());
        assertEquals("2", filtered.get(0).getId());
    }
    @org.junit.Test public void materialsExcludeBothAnnouncementKinds() {
        com.google.gson.Gson gson = new com.google.gson.Gson();
        MaterialItem regular = gson.fromJson("{\"fileType\":\"XLSX\"}", MaterialItem.class);
        MaterialItem notice = gson.fromJson("{\"fileType\":\"ANNOUNCEMENT\"}", MaterialItem.class);
        MaterialItem urgent = gson.fromJson("{\"fileType\":\"URGENT_ANNOUNCEMENT\"}", MaterialItem.class);
        assertEquals(1, ClassMaterialsTabFragment.filterMaterials(java.util.Arrays.asList(regular, notice, urgent), MaterialFilter.ALL).size());
    }
    @org.junit.Test public void draftCapabilityMustBeExplicit() {
        com.google.gson.Gson gson = new com.google.gson.Gson();
        assertFalse(gson.fromJson("{}", com.ppquang06.uniclassapp.data.model.response.AssignmentSubmissionListResponse.class).isDraftActionsSupported());
        assertTrue(gson.fromJson("{\"draftActionsSupported\":true}", com.ppquang06.uniclassapp.data.model.response.AssignmentSubmissionListResponse.class).isDraftActionsSupported());
    }
    @Test
    public void gradeReviewVersionsFollowBackendContract() {
        var row = gson.fromJson("{\"submissionVersion\":\"s1\",\"draftVersion\":\"d1\",\"draftBatchVersion\":\"b1\",\"draftScore\":8.5}",
                com.ppquang06.uniclassapp.data.model.response.AssignmentSubmissionListResponse.SubmissionItem.class);
        var one = new com.ppquang06.uniclassapp.data.model.request.GradeSubmissionRequest(8.5, "draft", false, "SAVE_DRAFT")
                .withReviewVersions(row.getSubmissionVersion(), row.getDraftVersion(), null);
        JsonObject saved = gson.toJsonTree(one).getAsJsonObject();
        assertEquals("SAVE_DRAFT", saved.get("action").getAsString());
        assertEquals("s1", saved.get("submissionVersion").getAsString());
        assertEquals("d1", saved.get("draftVersion").getAsString());
        assertFalse(saved.has("draftBatchVersion"));
        var all = new com.ppquang06.uniclassapp.data.model.request.GradeSubmissionRequest(8.5, "official", true, "PUBLISH_ALL")
                .withReviewVersions(row.getSubmissionVersion(), null, row.getDraftBatchVersion());
        JsonObject published = gson.toJsonTree(all).getAsJsonObject();
        assertEquals("PUBLISH_ALL", published.get("action").getAsString());
        assertEquals("b1", published.get("draftBatchVersion").getAsString());
        assertFalse(published.has("draftVersion"));
        assertEquals(Double.valueOf(8.5), row.getDraftScore());
        assertNull(row.getScore());
    }
}
