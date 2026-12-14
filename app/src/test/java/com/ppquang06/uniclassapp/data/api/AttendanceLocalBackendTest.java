package com.ppquang06.uniclassapp.data.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import com.ppquang06.uniclassapp.data.model.ApiResponse;
import com.ppquang06.uniclassapp.data.model.request.AttendanceCheckInRequest;
import com.ppquang06.uniclassapp.data.model.request.AttendanceLocationRequest;
import com.ppquang06.uniclassapp.data.model.request.CreateClassScheduleRequest;
import com.ppquang06.uniclassapp.data.model.request.LoginRequest;
import com.ppquang06.uniclassapp.data.model.request.OpenAttendanceSessionRequest;
import com.ppquang06.uniclassapp.data.model.response.AttendanceCheckInResponse;
import com.ppquang06.uniclassapp.data.model.response.AuthResponse;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.LiveAttendanceSessionResponse;
import com.ppquang06.uniclassapp.data.model.response.TodayScheduleItem;
import com.ppquang06.uniclassapp.ui.lecturer.attendance.AttendanceRoster;

import org.junit.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import okhttp3.OkHttpClient;
import retrofit2.Call;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.http.Body;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;

/**
 * Opt in with UNICLASS_ATTENDANCE_TEST_URL (local demo API base, including /api/v1/)
 * and the seeded DEMO_ACCOUNT_PASSWORD and DEMO_ADMIN_PASSWORD. Run :app:testDebugUnitTest --tests '*AttendanceLocalBackendTest'
 * --rerun. Each run creates and archives its own single-day class in the seeded demo database.
 */
public class AttendanceLocalBackendTest {

    @Test
    public void studentChecksInFromScheduleAndLecturerSeesStudentPresent() throws Exception {
        String url = System.getenv("UNICLASS_ATTENDANCE_TEST_URL");
        assumeTrue("Set UNICLASS_ATTENDANCE_TEST_URL to run the local demo test", url != null);
        InetAddress host = InetAddress.getByName(URI.create(url).getHost());
        assertTrue("Use the demo server on this machine", NetworkInterface.getByInetAddress(host) != null);
        String password = System.getenv("DEMO_ACCOUNT_PASSWORD");
        assertNotNull("Export DEMO_ACCOUNT_PASSWORD for the seeded demo accounts", password);

        Retrofit retrofit = new Retrofit.Builder().baseUrl(url)
                .addConverterFactory(GsonConverterFactory.create()).build();
        AuthApiService auth = retrofit.create(AuthApiService.class);
        AuthResponse lecturerLogin = data(auth.login(new LoginRequest("lecturer@uit.edu.vn", password)));
        AuthResponse studentLogin = data(auth.login(new LoginRequest("student1@uit.edu.vn", password)));
        String lecturerCode = lecturerLogin.getUser().getLecturerId();
        String studentCode = studentLogin.getUser().getStudentId();
        assertNotNull(lecturerCode);
        assertNotNull(studentCode);
        assertTrue(lecturerCode.matches("GV[0-9]{7}"));
        assertTrue(studentCode.matches("SV[0-9]{7}"));
        UserClassApiService lecturer = signedIn(retrofit, lecturerLogin);
        UserClassApiService student = signedIn(retrofit, studentLogin);

        String adminPassword = System.getenv("DEMO_ADMIN_PASSWORD");
        assertNotNull("Export DEMO_ADMIN_PASSWORD for the seeded admin", adminPassword);
        AuthResponse adminLogin = data(auth.login(new LoginRequest("admin@uit.edu.vn", adminPassword)));
        AdminFixtureApi admin = signedIn(retrofit, adminLogin, AdminFixtureApi.class);
        Instant now = Instant.now();
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        String suffix = UUID.randomUUID().toString().substring(0, 12);
        SemesterFixture semester = data(admin.createSemester(Map.of(
                "name", "GPS test " + suffix, "startDate", today.toString(), "endDate", today.toString(),
                "enrollmentOpenAt", now.minusSeconds(3600).toString(), "enrollmentCloseAt", now.plusSeconds(3600).toString(),
                "autoArchiveAt", now.plusSeconds(7200).toString())));
        CourseClassItem course = data(admin.createClass(Map.of(
                "name", "Attendance contract test", "code", "GPS-IT-" + suffix, "semesterId", semester.id,
                "lecturerId", lecturerLogin.getUser().getId(), "room", "GPS test", "maxStudents", 20,
                "visibilityOverride", "FORCE_PRIVATE")));
        try {
            Response<ApiResponse<Void>> added = admin.addMember(course.getId(), Map.of("studentId", studentLogin.getUser().getId())).execute();
            assertTrue("Admin adds the student to a private class", added.isSuccessful() && added.body() != null && added.body().isSuccess());
            data(lecturer.createClassSchedule(course.getId(), new CreateClassScheduleRequest(
                    today.getDayOfWeek().getValue(), "00:00:00", "23:59:59", null,
                    today.toString(), today.toString())));

            TodayScheduleItem lesson = lessonFor(lecturer, course.getId());
            assertNotNull(lesson.getOccurrenceKey());
            assertEquals("GPS test", lesson.getRoom());
            AttendanceLocationRequest location = new AttendanceLocationRequest(10.87, 106.8031, 5, false, 0);
            LiveAttendanceSessionResponse opened = data(lecturer.openAttendanceSession(course.getId(),
                    new OpenAttendanceSessionRequest(lesson.getOccurrenceKey(), location)));
            String sessionId = opened.getSessionId();
            assertNotNull(sessionId);
            try {
                assertEquals("OPEN", opened.getStatus());
                assertEquals(1, opened.getPendingCount());

                TodayScheduleItem visible = lessonFor(student, course.getId());
                assertEquals(lesson.getOccurrenceKey(), visible.getOccurrenceKey());
                assertEquals(sessionId, visible.getAttendanceSessionId());
                assertTrue("Student can check in from the schedule", visible.canCheckIn());
                AttendanceCheckInResponse receipt = data(student.checkInAttendance(new AttendanceCheckInRequest(
                        visible.getAttendanceSessionId(), "gps-contract-device", location)));
                assertEquals(sessionId, receipt.getSessionId());
                assertEquals("PRESENT", receipt.getStatus());

                LiveAttendanceSessionResponse roster = data(lecturer.getLiveAttendanceSession(sessionId));
                assertEquals(1, roster.getPresentCount());
                assertEquals(0, roster.getPendingCount());
                assertEquals(1, roster.getAttendees().size());
                LiveAttendanceSessionResponse.AttendeeItem attendee = roster.getAttendees().get(0);
                assertEquals(studentLogin.getUser().getId(), attendee.getStudentId());
                assertEquals(studentCode, attendee.getStudentCode());
                assertEquals("PRESENT", attendee.getStatus());
                assertEquals(attendee.getStudentId(),
                        AttendanceRoster.filter(roster.getAttendees(), studentCode.toLowerCase(Locale.ROOT),
                                "PRESENT", false).get(0).getStudentId());
            } finally {
                assertEquals("CLOSED", data(lecturer.closeAttendanceSession(sessionId)).getStatus());
            }
            var history = data(student.getClassDetail(course.getId())).getAttendanceRecords();
            assertTrue("Student history contains the closed session and the recorded status",
                    history.stream().anyMatch(record -> sessionId.equals(record.getSessionId())
                            && "PRESENT".equals(record.getStatus())));
        } finally {
            data(admin.archiveClass(course.getId()));
        }
    }

    private static TodayScheduleItem lessonFor(UserClassApiService api, String classId) throws IOException {
        return data(api.getTodaySchedule()).stream()
                .filter(item -> classId.equals(item.getClassId())).findFirst()
                .orElseThrow(() -> new AssertionError("Missing test class from today's schedule"));
    }

    private static UserClassApiService signedIn(Retrofit retrofit, AuthResponse login) {
        return signedIn(retrofit, login, UserClassApiService.class);
    }

    private static <T> T signedIn(Retrofit retrofit, AuthResponse login, Class<T> type) {
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> chain.proceed(
                chain.request().newBuilder().header("Authorization", "Bearer " + login.getToken()).build()))
                .build();
        return retrofit.newBuilder().client(client).build().create(type);
    }

    static final class SemesterFixture { String id; }

    interface AdminFixtureApi {
        @POST("admin/semesters")
        Call<ApiResponse<SemesterFixture>> createSemester(@Body Map<String, Object> input);

        @POST("admin/classes")
        Call<ApiResponse<CourseClassItem>> createClass(@Body Map<String, Object> input);

        @POST("admin/classes/{id}/members")
        Call<ApiResponse<Void>> addMember(@Path("id") String classId, @Body Map<String, String> input);

        @PUT("admin/classes/{id}/archive")
        Call<ApiResponse<CourseClassItem>> archiveClass(@Path("id") String classId);
    }

    private static <T> T data(Call<ApiResponse<T>> call) throws IOException {
        Response<ApiResponse<T>> response = call.execute();
        String route = call.request().url().encodedPath();
        assertTrue(route + " HTTP " + response.code(), response.isSuccessful());
        ApiResponse<T> body = response.body();
        assertNotNull(route, body);
        assertTrue(route + " API code " + body.getCode(), body.isSuccess());
        assertNotNull(route + " data", body.getData());
        return body.getData();
    }
}
