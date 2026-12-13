package com.ppquang06.uniclassapp;

import com.google.gson.Gson;
import com.ppquang06.uniclassapp.data.api.UserClassApiService;
import com.ppquang06.uniclassapp.data.model.request.AddClassStudentRequest;
import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;

import org.junit.Test;

import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

import static org.junit.Assert.*;

public class AcademicClassApiContractTest {
    @Test
    public void classesAndSemestersUseTheBackendRoutes() {
        UserClassApiService service = new Retrofit.Builder()
                .baseUrl("http://localhost/api/v1/")
                .addConverterFactory(GsonConverterFactory.create())
                .build().create(UserClassApiService.class);

        var all = service.getClasses(null);
        var filtered = service.getClasses("dcd55abd-8408-483b-8c75-037d30cd5170");
        var terms = service.getSemesters();
        assertEquals("/api/v1/classes", all.request().url().encodedPath());
        assertNull(all.request().url().query());
        assertEquals("dcd55abd-8408-483b-8c75-037d30cd5170", filtered.request().url().queryParameter("semesterId"));
        assertEquals("/api/v1/semesters", terms.request().url().encodedPath());
    }

    @Test
    public void publicEnrollmentUsesNoInvitePayload() throws Exception {
        UserClassApiService service = new Retrofit.Builder()
                .baseUrl("http://localhost/api/v1/")
                .addConverterFactory(GsonConverterFactory.create())
                .build().create(UserClassApiService.class);
        var query = service.getOpenClasses("Mạng máy tính", "term").request();
        var enroll = service.enrollClass("class-id").request();
        String requestId = "dcd55abd-8408-483b-8c75-037d30cd5170";
        var leave = service.leaveClass("class-id", requestId).request();
        var cancel = service.cancelLeaveRequest(requestId).request();

        assertEquals("/api/v1/classes/open", query.url().encodedPath());
        assertEquals("Mạng máy tính", query.url().queryParameter("q"));
        assertEquals("term", query.url().queryParameter("semesterId"));
        assertNull(service.getOpenClasses(null, null).request().url().query());
        assertEquals("POST", enroll.method());
        assertEquals("/api/v1/classes/class-id/enroll", enroll.url().encodedPath());
        assertNotNull(enroll.body());
        assertEquals(0L, enroll.body().contentLength());
        assertEquals("DELETE", leave.method());
        assertEquals("/api/v1/classes/class-id/leave", leave.url().encodedPath());
        assertEquals(requestId, leave.header("Idempotency-Key"));
        assertEquals("PUT", cancel.method());
        assertEquals("/api/v1/classes/leave-requests/" + requestId + "/cancel", cancel.url().encodedPath());
        assertNotNull(cancel.body());
        assertEquals(0L, cancel.body().contentLength());
    }

    @Test
    public void lecturerAddsAStudentByCodeWithoutCapacityOverride() throws Exception {
        UserClassApiService service = new Retrofit.Builder()
                .baseUrl("http://localhost/api/v1/")
                .addConverterFactory(GsonConverterFactory.create())
                .build().create(UserClassApiService.class);
        okhttp3.Request request = service.addClassStudent("class-id", new AddClassStudentRequest("SV2606000")).request();
        okio.Buffer body = new okio.Buffer();
        request.body().writeTo(body);
        assertEquals("POST", request.method());
        assertEquals("/api/v1/classes/class-id/members", request.url().encodedPath());
        assertEquals("{\"studentCode\":\"SV2606000\"}", body.readUtf8());
    }

    @Test
    public void gsonReadsFlatSemesterFieldsAndDefaultsToReadOnlyForOldData() throws Exception {
        String payload = "{\"semesterId\":\"term\",\"semesterStartDate\":\"2026-12-01\","
                + "\"semesterEndDate\":\"2027-01-01\",\"maxStudents\":42,\"effectiveVisibility\":\"PUBLIC\","
                + "\"enrollmentOpenAt\":\"2026-12-08T01:00:00Z\",\"enrollmentCloseAt\":\"2026-12-08T02:00:00Z\",\"canLeave\":true}";
        Gson gson = new Gson();
        for (Class<?> type : new Class<?>[]{CourseClassItem.class, ClassDetailResponse.class}) {
            Object dto = gson.fromJson(payload, type);
            assertEquals("term", type.getMethod("getSemesterId").invoke(dto));
            assertEquals("2026-12-01", type.getMethod("getSemesterStartDate").invoke(dto));
            assertEquals("2027-01-01", type.getMethod("getSemesterEndDate").invoke(dto));
            assertEquals(42, type.getMethod("getMaxStudents").invoke(dto));
            assertEquals("PUBLIC", type.getMethod("getEffectiveVisibility").invoke(dto));
            assertEquals(true, type.getMethod("getCanLeave").invoke(dto));
            assertEquals(false, type.getMethod("getCanLeave").invoke(gson.fromJson("{}", type)));
        }
    }
}
