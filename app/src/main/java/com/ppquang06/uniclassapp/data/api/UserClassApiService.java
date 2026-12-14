package com.ppquang06.uniclassapp.data.api;

import com.ppquang06.uniclassapp.data.model.ApiResponse;
import com.ppquang06.uniclassapp.data.model.request.AddClassStudentRequest;
import com.ppquang06.uniclassapp.data.model.request.AttendanceCheckInRequest;
import com.ppquang06.uniclassapp.data.model.request.ChangePasswordRequest;
import com.ppquang06.uniclassapp.data.model.request.CreateAssignmentRequest;
import com.ppquang06.uniclassapp.data.model.request.CreateClassScheduleRequest;
import com.ppquang06.uniclassapp.data.model.request.CreateMaterialRequest;
import com.ppquang06.uniclassapp.data.model.request.CreateScheduleExceptionRequest;
import com.ppquang06.uniclassapp.data.model.request.GradeSubmissionRequest;
import com.ppquang06.uniclassapp.data.model.request.OpenAttendanceSessionRequest;
import com.ppquang06.uniclassapp.data.model.request.RequestChangePasswordOtpRequest;
import com.ppquang06.uniclassapp.data.model.request.SubmitAssignmentRequest;
import com.ppquang06.uniclassapp.data.model.request.UpdateProfileRequest;
import com.ppquang06.uniclassapp.data.model.request.UpdateAttendanceStatusRequest;
import com.ppquang06.uniclassapp.data.model.response.AssignmentDetailResponse;
import com.ppquang06.uniclassapp.data.model.response.AssignmentItem;
import com.ppquang06.uniclassapp.data.model.response.AssignmentSubmissionListResponse;
import com.ppquang06.uniclassapp.data.model.response.AttendanceCheckInResponse;
import com.ppquang06.uniclassapp.data.model.response.ChangePasswordOtpResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassGradesResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassMemberItemResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassScheduleItem;
import com.ppquang06.uniclassapp.data.model.response.ClassStatisticsResponse;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.SemesterItem;
import com.ppquang06.uniclassapp.data.model.response.OpenCourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.FileUploadResponse;
import com.ppquang06.uniclassapp.data.model.response.HomeSummaryResponse;
import com.ppquang06.uniclassapp.data.model.response.LiveAttendanceSessionResponse;
import com.ppquang06.uniclassapp.data.model.response.NotificationItemResponse;
import com.ppquang06.uniclassapp.data.model.response.ScheduleExceptionItem;
import com.ppquang06.uniclassapp.data.model.response.SemesterScheduleResponse;
import com.ppquang06.uniclassapp.data.model.response.TodayScheduleItem;
import com.ppquang06.uniclassapp.data.model.response.UserResponse;

import java.util.List;

import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.Multipart;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Part;
import retrofit2.http.Path;
import retrofit2.http.Query;

public interface UserClassApiService {
    @GET("users/me")
    Call<ApiResponse<UserResponse>> getCurrentUser();

    @PUT("users/me")
    Call<ApiResponse<UserResponse>> updateCurrentUser(@Body UpdateProfileRequest request);

    @POST("users/me/password/otp")
    Call<ApiResponse<ChangePasswordOtpResponse>> requestPasswordOtp(@Body RequestChangePasswordOtpRequest request);

    @PUT("users/me/password")
    Call<ApiResponse<Void>> changePassword(@Body ChangePasswordRequest request);

    @GET("home/summary")
    Call<ApiResponse<HomeSummaryResponse>> getHomeSummary();

    @GET("home/grading-assignments")
    Call<ApiResponse<List<AssignmentItem>>> getGradingAssignments();

    @GET("home/upcoming-assignments")
    Call<ApiResponse<List<AssignmentItem>>> getUpcomingAssignments();

    @GET("home/today-schedule")
    Call<ApiResponse<List<TodayScheduleItem>>> getTodaySchedule();

    @GET("home/semester-schedule")
    Call<ApiResponse<SemesterScheduleResponse>> getSemesterSchedule();

    @GET("classes")
    Call<ApiResponse<List<CourseClassItem>>> getClasses(@Query("semesterId") String semesterId);

    @GET("semesters")
    Call<ApiResponse<List<SemesterItem>>> getSemesters();

    @GET("classes/open")
    Call<ApiResponse<List<OpenCourseClassItem>>> getOpenClasses(@Query("q") String query,
                                                                @Query("semesterId") String semesterId);

    @POST("classes/{classId}/enroll")
    Call<ApiResponse<CourseClassItem>> enrollClass(@Path("classId") String classId);

    @DELETE("classes/{classId}/leave")
    Call<ApiResponse<Void>> leaveClass(@Path("classId") String classId,
                                       @Header("Idempotency-Key") String requestId);

    @PUT("classes/leave-requests/{id}/cancel")
    Call<ApiResponse<String>> cancelLeaveRequest(@Path("id") String requestId);

    @GET("classes/{id}")
    Call<ApiResponse<ClassDetailResponse>> getClassDetail(@Path("id") String classId);

    @GET("notifications")
    Call<ApiResponse<List<NotificationItemResponse>>> getNotifications();

    @retrofit2.http.PATCH("notifications/{id}/read")
    Call<ApiResponse<Boolean>> markNotificationRead(@retrofit2.http.Path("id") String id,
            @retrofit2.http.Query("unread") boolean unread);

    @GET("assignments/{id}")
    Call<ApiResponse<AssignmentDetailResponse>> getAssignmentDetail(@Path("id") String id);

    @POST("assignments/{id}/submit")
    Call<ApiResponse<AssignmentDetailResponse>> submitAssignment(@Path("id") String id, @Body SubmitAssignmentRequest request);

    @Multipart
    @POST("storage/upload")
    Call<ApiResponse<FileUploadResponse>> uploadFile(
            @Part MultipartBody.Part file,
            @Part("folder") RequestBody folder
    );

    @POST("attendance/check-in")
    Call<ApiResponse<AttendanceCheckInResponse>> checkInAttendance(@Body AttendanceCheckInRequest request);

    @GET("classes/{id}/grades")
    Call<ApiResponse<ClassGradesResponse>> getClassGrades(@Path("id") String classId);

    // Lecturer Management Endpoints

    @GET("classes/{classId}/members")
    Call<ApiResponse<List<ClassMemberItemResponse>>> getClassMembers(@Path("classId") String classId);

    @POST("classes/{classId}/members")
    Call<ApiResponse<Void>> addClassStudent(@Path("classId") String classId, @Body AddClassStudentRequest request);

    @POST("classes/{classId}/materials")
    Call<ApiResponse<ClassDetailResponse.MaterialItem>> createMaterial(@Path("classId") String classId, @Body CreateMaterialRequest request);

    @DELETE("classes/{classId}/materials/{materialId}")
    Call<ApiResponse<Void>> deleteMaterial(@Path("classId") String classId, @Path("materialId") String materialId);

    @GET("classes/{classId}/statistics")
    Call<ApiResponse<ClassStatisticsResponse>> getClassStatistics(@Path("classId") String classId);

    @POST("classes/{classId}/assignments")
    Call<ApiResponse<ClassDetailResponse.ClassAssignmentItem>> createAssignment(@Path("classId") String classId, @Body CreateAssignmentRequest request);

    @DELETE("classes/{classId}/assignments/{assignmentId}")
    Call<ApiResponse<Void>> deleteAssignment(@Path("classId") String classId, @Path("assignmentId") String assignmentId);

    @GET("assignments/{assignmentId}/submissions")
    Call<ApiResponse<AssignmentSubmissionListResponse>> getAssignmentSubmissions(@Path("assignmentId") String assignmentId);

    @PUT("assignments/{assignmentId}/submissions/{studentId}/grade")
    Call<ApiResponse<AssignmentSubmissionListResponse>> gradeSubmission(@Path("assignmentId") String assignmentId, @Path("studentId") String studentId, @Body GradeSubmissionRequest request);

    @POST("classes/{classId}/attendance-sessions")
    Call<ApiResponse<LiveAttendanceSessionResponse>> openAttendanceSession(@Path("classId") String classId, @Body OpenAttendanceSessionRequest request);

    @GET("attendance-sessions/{sessionId}/live")
    Call<ApiResponse<LiveAttendanceSessionResponse>> getLiveAttendanceSession(@Path("sessionId") String sessionId);

    @PUT("attendance-sessions/{sessionId}/close")
    Call<ApiResponse<LiveAttendanceSessionResponse>> closeAttendanceSession(@Path("sessionId") String sessionId);

    @PUT("attendance-sessions/{sessionId}/students/{studentId}")
    Call<ApiResponse<LiveAttendanceSessionResponse>> updateAttendanceStatus(
            @Path("sessionId") String sessionId, @Path("studentId") String studentId,
            @Body UpdateAttendanceStatusRequest request);

    // ==========================================
    // Class Schedule & Exceptions
    // ==========================================

    @GET("classes/{classId}/schedules")
    Call<ApiResponse<List<ClassScheduleItem>>> getClassSchedules(@Path("classId") String classId);

    @POST("classes/{classId}/schedules")
    Call<ApiResponse<ClassScheduleItem>> createClassSchedule(@Path("classId") String classId, @Body CreateClassScheduleRequest request);

    @PUT("classes/{classId}/schedules/{scheduleId}")
    Call<ApiResponse<ClassScheduleItem>> updateClassSchedule(@Path("classId") String classId, @Path("scheduleId") String scheduleId, @Body CreateClassScheduleRequest request);

    @DELETE("classes/{classId}/schedules/{scheduleId}")
    Call<ApiResponse<Void>> deleteClassSchedule(@Path("classId") String classId, @Path("scheduleId") String scheduleId);

    @GET("classes/{classId}/schedule-exceptions")
    Call<ApiResponse<List<ScheduleExceptionItem>>> getClassScheduleExceptions(@Path("classId") String classId);

    @POST("classes/{classId}/schedule-exceptions")
    Call<ApiResponse<ScheduleExceptionItem>> createScheduleException(@Path("classId") String classId, @Body CreateScheduleExceptionRequest request);

    @PATCH("classes/{classId}/schedule-exceptions/{exceptionId}/publish")
    Call<ApiResponse<ScheduleExceptionItem>> publishScheduleException(@Path("classId") String classId, @Path("exceptionId") String exceptionId);

    @PATCH("classes/{classId}/schedule-exceptions/{exceptionId}/revoke")
    Call<ApiResponse<ScheduleExceptionItem>> revokeScheduleException(@Path("classId") String classId, @Path("exceptionId") String exceptionId);
}
