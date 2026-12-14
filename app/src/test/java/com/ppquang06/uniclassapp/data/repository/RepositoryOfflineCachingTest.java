package com.ppquang06.uniclassapp.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;
import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;
import androidx.lifecycle.MutableLiveData;

import com.google.gson.Gson;
import com.ppquang06.uniclassapp.data.api.UserClassApiService;
import com.ppquang06.uniclassapp.data.local.dao.AssignmentDao;
import com.ppquang06.uniclassapp.data.local.dao.ClassDao;
import com.ppquang06.uniclassapp.data.local.entity.AssignmentEntity;
import com.ppquang06.uniclassapp.data.local.entity.ClassEntity;
import com.ppquang06.uniclassapp.data.model.ApiResponse;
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
import com.ppquang06.uniclassapp.ui.common.UiState;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import okio.Timeout;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class RepositoryOfflineCachingTest {

    private static class FakeCall<T> implements Call<ApiResponse<T>> {
        private boolean canceled = false;
        private Callback<ApiResponse<T>> callback;

        @Override
        public Response<ApiResponse<T>> execute() {
            return null;
        }

        @Override
        public void enqueue(Callback<ApiResponse<T>> callback) {
            this.callback = callback;
        }

        @Override
        public boolean isExecuted() {
            return callback != null;
        }

        @Override
        public void cancel() {
            canceled = true;
        }

        @Override
        public boolean isCanceled() {
            return canceled;
        }

        @Override
        public Call<ApiResponse<T>> clone() {
            return this;
        }

        @Override
        public Request request() {
            return new Request.Builder().url("http://localhost/").build();
        }

        @Override
        public Timeout timeout() {
            return Timeout.NONE;
        }

        public void succeed(T payload) {
            ApiResponse<T> apiResponse = new ApiResponse<>();
            apiResponse.setSuccess(true);
            apiResponse.setCode(200);
            apiResponse.setData(payload);
            callback.onResponse(this, Response.success(apiResponse));
        }

        public void fail(Throwable t) {
            callback.onFailure(this, t);
        }

        public void respondHttpError(int statusCode, String jsonBody) {
            ResponseBody body = ResponseBody.create(jsonBody, MediaType.parse("application/json"));
            callback.onResponse(this, Response.error(statusCode, body));
        }
    }

    private static class InMemoryClassDao implements ClassDao {
        private final Map<String, ClassEntity> store = new LinkedHashMap<>();

        @Override
        public List<ClassEntity> getAllClasses() {
            return new ArrayList<>(store.values());
        }

        @Override
        public ClassEntity getClassById(String classId) {
            return store.get(classId);
        }

        @Override
        public void insertClasses(List<ClassEntity> classes) {
            if (classes == null) return;
            for (ClassEntity entity : classes) {
                if (entity != null) {
                    store.put(entity.getId(), entity);
                }
            }
        }

        @Override
        public void insertClass(ClassEntity classEntity) {
            if (classEntity != null) {
                store.put(classEntity.getId(), classEntity);
            }
        }

        @Override
        public void deleteClass(String classId) {
            store.remove(classId);
        }

        @Override
        public void clearClasses() {
            store.clear();
        }
    }

    private static class InMemoryAssignmentDao implements AssignmentDao {
        private final Map<String, AssignmentEntity> store = new LinkedHashMap<>();

        @Override
        public List<AssignmentEntity> getAllAssignments() {
            return new ArrayList<>(store.values());
        }

        @Override
        public List<AssignmentEntity> getAssignmentsByClass(String classId) {
            List<AssignmentEntity> list = new ArrayList<>();
            for (AssignmentEntity entity : store.values()) {
                if (classId != null && classId.equals(entity.getClassId())) {
                    list.add(entity);
                }
            }
            return list;
        }

        @Override
        public void insertAssignments(List<AssignmentEntity> assignments) {
            if (assignments == null) return;
            for (AssignmentEntity entity : assignments) {
                if (entity != null) {
                    store.put(entity.getId(), entity);
                }
            }
        }

        @Override
        public void clearByClass(String classId) {
            store.entrySet().removeIf(entry ->
                    classId != null && classId.equals(entry.getValue().getClassId()));
        }

        @Override
        public void clearUnassigned() {
            store.entrySet().removeIf(entry -> entry.getValue().getClassId() == null);
        }

        @Override
        public void clearMissingClasses(List<String> classIds) {
            store.entrySet().removeIf(entry -> !classIds.contains(entry.getValue().getClassId()));
        }

        @Override
        public void clearAll() {
            store.clear();
        }
    }

    private static class StubUserClassApiService implements UserClassApiService {
        FakeCall<CourseClassItem> enrollCall = new FakeCall<>();
        FakeCall<Void> leaveCall = new FakeCall<>();
        FakeCall<String> cancelLeaveCall;
        String leaveRequestId;
        String cancelledLeaveRequestId;
        FakeCall<List<CourseClassItem>> classesCall = new FakeCall<>();
        FakeCall<ClassDetailResponse> classDetailCall = new FakeCall<>();
        FakeCall<HomeSummaryResponse> homeSummaryCall = new FakeCall<>();

        @Override
        public Call<ApiResponse<UserResponse>> getCurrentUser() { return null; }

        @Override
        public Call<ApiResponse<UserResponse>> updateCurrentUser(UpdateProfileRequest request) { return null; }

        @Override
        public Call<ApiResponse<Void>> changePassword(ChangePasswordRequest request) { return null; }

        @Override
        public Call<ApiResponse<ChangePasswordOtpResponse>> requestPasswordOtp(RequestChangePasswordOtpRequest request) { return null; }

        @Override
        public Call<ApiResponse<HomeSummaryResponse>> getHomeSummary() { return homeSummaryCall; }

        @Override
        public Call<ApiResponse<List<AssignmentItem>>> getGradingAssignments() { return null; }

        @Override
        public Call<ApiResponse<List<AssignmentItem>>> getUpcomingAssignments() { return null; }

        @Override
        public Call<ApiResponse<List<TodayScheduleItem>>> getTodaySchedule() { return null; }

        @Override
        public Call<ApiResponse<List<CourseClassItem>>> getClasses(String semesterId) { return classesCall; }

        @Override
        public Call<ApiResponse<List<SemesterItem>>> getSemesters() { return null; }

        @Override
        public Call<ApiResponse<List<OpenCourseClassItem>>> getOpenClasses(String query, String semesterId) { return null; }

        @Override
        public Call<ApiResponse<CourseClassItem>> enrollClass(String classId) { return enrollCall; }

        @Override
        public Call<ApiResponse<Void>> leaveClass(String classId, String requestId) {
            leaveRequestId = requestId;
            return leaveCall;
        }

        @Override
        public Call<ApiResponse<String>> cancelLeaveRequest(String requestId) {
            cancelledLeaveRequestId = requestId;
            return cancelLeaveCall;
        }

        @Override
        public Call<ApiResponse<ClassDetailResponse>> getClassDetail(String classId) { return classDetailCall; }

        @Override
        public Call<ApiResponse<List<NotificationItemResponse>>> getNotifications() { return null; }

        @Override
        public Call<ApiResponse<Boolean>> markNotificationRead(String id, boolean unread) {
            throw new UnsupportedOperationException("Notification read state is not part of offline caching tests");
        }

        @Override
        public Call<ApiResponse<AssignmentDetailResponse>> getAssignmentDetail(String id) { return null; }

        @Override
        public Call<ApiResponse<AssignmentDetailResponse>> submitAssignment(String id, SubmitAssignmentRequest request) { return null; }

        @Override
        public Call<ApiResponse<FileUploadResponse>> uploadFile(MultipartBody.Part file, RequestBody folder) { return null; }

        @Override
        public Call<ApiResponse<AttendanceCheckInResponse>> checkInAttendance(AttendanceCheckInRequest request) { return null; }

        @Override
        public Call<ApiResponse<ClassGradesResponse>> getClassGrades(String classId) { return null; }

        @Override
        public Call<ApiResponse<List<ClassMemberItemResponse>>> getClassMembers(String classId) { return null; }

        @Override
        public Call<ApiResponse<Void>> addClassStudent(String classId,
                com.ppquang06.uniclassapp.data.model.request.AddClassStudentRequest request) { return null; }

        @Override
        public Call<ApiResponse<ClassDetailResponse.MaterialItem>> createMaterial(String classId, CreateMaterialRequest request) { return null; }

        @Override
        public Call<ApiResponse<ClassStatisticsResponse>> getClassStatistics(String classId) { return null; }

        @Override
        public Call<ApiResponse<ClassDetailResponse.ClassAssignmentItem>> createAssignment(String classId, CreateAssignmentRequest request) { return null; }

        @Override
        public Call<ApiResponse<AssignmentSubmissionListResponse>> getAssignmentSubmissions(String assignmentId) { return null; }

        @Override
        public Call<ApiResponse<AssignmentSubmissionListResponse>> gradeSubmission(String assignmentId, String studentId, GradeSubmissionRequest request) { return null; }

        @Override
        public Call<ApiResponse<LiveAttendanceSessionResponse>> openAttendanceSession(String classId, OpenAttendanceSessionRequest request) { return null; }

        @Override
        public Call<ApiResponse<LiveAttendanceSessionResponse>> updateAttendanceStatus(
                String sessionId, String studentId, UpdateAttendanceStatusRequest request) { return null; }

        @Override
        public Call<ApiResponse<LiveAttendanceSessionResponse>> getLiveAttendanceSession(String sessionId) { return null; }

        @Override
        public Call<ApiResponse<LiveAttendanceSessionResponse>> closeAttendanceSession(String sessionId) { return null; }

        @Override
        public Call<ApiResponse<SemesterScheduleResponse>> getSemesterSchedule() { return null; }

        @Override
        public Call<ApiResponse<List<ClassScheduleItem>>> getClassSchedules(String classId) { return null; }

        @Override
        public Call<ApiResponse<ClassScheduleItem>> createClassSchedule(String classId, CreateClassScheduleRequest request) { return null; }

        @Override
        public Call<ApiResponse<ClassScheduleItem>> updateClassSchedule(String classId, String scheduleId, CreateClassScheduleRequest request) { return null; }

        @Override
        public Call<ApiResponse<List<ScheduleExceptionItem>>> getClassScheduleExceptions(String classId) { return null; }

        @Override
        public Call<ApiResponse<ScheduleExceptionItem>> createScheduleException(String classId, CreateScheduleExceptionRequest request) { return null; }

        @Override
        public Call<ApiResponse<ScheduleExceptionItem>> publishScheduleException(String classId, String exceptionId) { return null; }

        @Override
        public Call<ApiResponse<ScheduleExceptionItem>> revokeScheduleException(String classId, String exceptionId) { return null; }

        @Override
        public Call<ApiResponse<Void>> deleteMaterial(String classId, String materialId) { return null; }

        @Override
        public Call<ApiResponse<Void>> deleteAssignment(String classId, String assignmentId) { return null; }

        @Override
        public Call<ApiResponse<Void>> deleteClassSchedule(String classId, String scheduleId) { return null; }
    }

    private InMemoryClassDao classDao;
    private InMemoryAssignmentDao assignmentDao;
    private StubUserClassApiService apiService;
    private final Executor directExecutor = Runnable::run;

    @Before
    public void setUp() {
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            @Override
            public void executeOnDiskIO(@NonNull Runnable runnable) {
                runnable.run();
            }

            @Override
            public void postToMainThread(@NonNull Runnable runnable) {
                runnable.run();
            }

            @Override
            public boolean isMainThread() {
                return true;
            }
        });
        classDao = new InMemoryClassDao();
        assignmentDao = new InMemoryAssignmentDao();
        apiService = new StubUserClassApiService();
    }

    @After
    public void tearDown() {
        ArchTaskExecutor.getInstance().setDelegate(null);
    }

    @Test
    public void fetchClassesOfflineFirst_networkSuccess_persistsToClassDaoAndEmitsSuccess() {
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<List<CourseClassItem>>> liveData = new MutableLiveData<>();
        Set<Call<?>> activeCalls = Collections.newSetFromMap(new ConcurrentHashMap<>());

        // Pre-populate stale class to verify clearClasses() replaces old cache
        classDao.insertClass(ClassEntity.fromCourseClassItem(
                new CourseClassItem("stale-id", "OLD101", "Old Class", "HK1", 10, 5)
        ));

        repository.fetchClassesOfflineFirst(liveData, activeCalls);
        assertEquals(1, activeCalls.size());
        assertNotNull(liveData.getValue());
        assertTrue(liveData.getValue().isLoading());

        List<CourseClassItem> freshList = new ArrayList<>();
        freshList.add(new CourseClassItem("cls-1", "NT118", "Mobile Dev", "HK1 2025-2026", "C302", "Dr. Quang", "INV1", "ACTIVE", 80, 45));
        freshList.add(new CourseClassItem("cls-2", "SE104", "Software Eng", "HK1 2025-2026", "B104", "Dr. Minh", "INV2", "ACTIVE", 60, 50));

        apiService.classesCall.succeed(freshList);

        assertEquals(0, activeCalls.size());
        assertNotNull(liveData.getValue());
        assertTrue(liveData.getValue().isSuccess());
        assertEquals(2, liveData.getValue().getData().size());

        List<ClassEntity> cachedEntities = classDao.getAllClasses();
        assertEquals(2, cachedEntities.size());
        assertEquals("cls-1", cachedEntities.get(0).getId());
        assertEquals("NT118", cachedEntities.get(0).getCode());
        assertEquals("cls-2", cachedEntities.get(1).getId());
    }

    @Test
    public void fetchClassesOfflineFirst_networkFailure_emitsCachedClassesFromClassDao() {
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<List<CourseClassItem>>> liveData = new MutableLiveData<>();
        Set<Call<?>> activeCalls = Collections.newSetFromMap(new ConcurrentHashMap<>());

        classDao.insertClass(ClassEntity.fromCourseClassItem(
                new CourseClassItem("cls-cached", "NT118", "Cached Mobile Dev", "HK1", "C302", "Dr. Quang", "INV99", "ACTIVE", 75, 40)
        ));

        repository.fetchClassesOfflineFirst(liveData, activeCalls);

        // Should emit LOADING with cached list while waiting for network
        assertNotNull(liveData.getValue());
        assertTrue(liveData.getValue().isLoading());
        assertNotNull(liveData.getValue().getData());
        assertEquals(1, liveData.getValue().getData().size());
        assertEquals("cls-cached", liveData.getValue().getData().get(0).getId());

        IOException networkError = new IOException("No internet connection");
        apiService.classesCall.fail(networkError);

        assertEquals(0, activeCalls.size());
        assertNotNull(liveData.getValue());
        assertTrue(liveData.getValue().isError());
        assertEquals("No internet connection", liveData.getValue().getMessage());
        assertEquals(networkError, liveData.getValue().getError());
        assertNotNull(liveData.getValue().getData());
        assertEquals(1, liveData.getValue().getData().size());
        assertEquals("Cached Mobile Dev", liveData.getValue().getData().get(0).getName());
    }

    @Test
    public void fetchClassDetailOfflineFirst_networkSuccess_persistsClassAndAssignments() {
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<ClassDetailResponse>> liveData = new MutableLiveData<>();
        Set<Call<?>> activeCalls = Collections.newSetFromMap(new ConcurrentHashMap<>());

        repository.fetchClassDetailOfflineFirst("cls-101", liveData, activeCalls);
        assertEquals(1, activeCalls.size());

        ClassDetailResponse detail = new ClassDetailResponse();
        detail.setId("cls-101");
        detail.setCode("NT118");
        detail.setName("Mobile Application Development");
        detail.setSemester("HK1 2025-2026");
        detail.setRoom("C302");
        detail.setLecturerName("Dr. Quang");
        detail.setInviteCode("JOIN101");
        detail.setEnrolledCount(42);
        detail.setAttendanceRate(90);

        List<ClassDetailResponse.ClassAssignmentItem> assignments = new ArrayList<>();
        assignments.add(new ClassDetailResponse.ClassAssignmentItem(
                "asg-1", "Lab 1", "Setup Android Studio", "2026-11-01T23:59:00Z", null, true, 9.0, "Good"
        ));
        assignments.add(new ClassDetailResponse.ClassAssignmentItem(
                "asg-2", "Lab 2", "Room Offline Cache", "2026-11-15T23:59:00Z", "https://example.com/lab2.pdf", false, null, null
        ));
        detail.setAssignments(assignments);

        apiService.classDetailCall.succeed(detail);

        assertEquals(0, activeCalls.size());
        assertNotNull(liveData.getValue());
        assertTrue(liveData.getValue().isSuccess());
        assertEquals("Mobile Application Development", liveData.getValue().getData().getName());

        ClassEntity cachedClass = classDao.getClassById("cls-101");
        assertNotNull(cachedClass);
        assertEquals("NT118", cachedClass.getCode());
        assertEquals("Mobile Application Development", cachedClass.getName());
        assertEquals("C302", cachedClass.getRoom());

        List<AssignmentEntity> cachedAssignments = assignmentDao.getAssignmentsByClass("cls-101");
        assertEquals(2, cachedAssignments.size());
        assertEquals("asg-1", cachedAssignments.get(0).getId());
        assertEquals("Lab 1", cachedAssignments.get(0).getTitle());
        assertEquals(Double.valueOf(9.0), cachedAssignments.get(0).getScore());
        assertEquals("asg-2", cachedAssignments.get(1).getId());
    }

    @Test
    public void fetchClassDetailOfflineFirst_networkFailure_reconstructsClassDetailFromCache() {
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<ClassDetailResponse>> liveData = new MutableLiveData<>();

        classDao.insertClass(new ClassEntity(
                "cls-101", "NT118", "Mobile App Dev", "HK1 2025-2026", "C302",
                "Dr. Quang", "INV101", "ACTIVE", 85, 42, System.currentTimeMillis()
        ));

        List<AssignmentEntity> cachedAsgs = new ArrayList<>();
        cachedAsgs.add(AssignmentEntity.fromClassAssignmentItem(
                "cls-101",
                "Mobile App Dev",
                new ClassDetailResponse.ClassAssignmentItem(
                        "asg-99", "Offline Cached Lab", "Complete offline mode", "2026-12-01T00:00:00Z",
                        null, true, 10.0, "Excellent"
                )
        ));
        assignmentDao.insertAssignments(cachedAsgs);

        repository.fetchClassDetailOfflineFirst("cls-101", liveData, null);
        apiService.classDetailCall.fail(new IOException("Server unreachable"));

        assertNotNull(liveData.getValue());
        assertTrue(liveData.getValue().isError());
        assertEquals("Server unreachable", liveData.getValue().getMessage());

        ClassDetailResponse fallback = liveData.getValue().getData();
        assertNotNull(fallback);
        assertEquals("cls-101", fallback.getId());
        assertEquals("NT118", fallback.getCode());
        assertEquals("Mobile App Dev", fallback.getName());
        assertEquals("HK1 2025-2026", fallback.getSemester());
        assertEquals("C302", fallback.getRoom());
        assertEquals("Dr. Quang", fallback.getLecturerName());
        assertEquals(42, fallback.getEnrolledCount());
        assertEquals(85, fallback.getAttendanceRate());
        assertEquals(1, fallback.getAssignments().size());
        assertEquals("asg-99", fallback.getAssignments().get(0).getId());
        assertEquals("Offline Cached Lab", fallback.getAssignments().get(0).getTitle());
        assertEquals(Double.valueOf(10.0), fallback.getAssignments().get(0).getScore());
    }

    @Test
    public void forbiddenClassClearsCachedDetails() {
        assertUnavailableClassClearsCache(403);
    }

    @Test
    public void missingClassClearsCachedDetails() {
        assertUnavailableClassClearsCache(404);
    }

    private void assertUnavailableClassClearsCache(int status) {
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<ClassDetailResponse>> state = new MutableLiveData<>();
        addCachedClassWithAssignment("removed");

        repository.fetchClassDetailOfflineFirst("removed", state, null);
        assertNotNull(state.getValue().getData());
        apiService.classDetailCall.respondHttpError(status, "{\"message\":\"Class unavailable\"}");

        assertTrue(state.getValue().isError());
        assertEquals(status, state.getValue().getErrorCode());
        assertNull(state.getValue().getData());
        assertNull(classDao.getClassById("removed"));
        assertTrue(assignmentDao.getAssignmentsByClass("removed").isEmpty());

        apiService.classDetailCall = new FakeCall<>();
        repository.fetchClassDetailOfflineFirst("removed", state, null);
        apiService.classDetailCall.fail(new IOException("Offline"));
        assertNull(state.getValue().getData());
    }

    @Test
    public void missingMembershipDropsClassOnRefresh() {
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<List<CourseClassItem>>> state = new MutableLiveData<>();
        addCachedClassWithAssignment("removed");
        addCachedClassWithAssignment("retained");
        // An assignment from older releases can remain even without its class row.
        addCachedClassWithAssignment("orphan");
        classDao.deleteClass("orphan");

        repository.fetchClassesOfflineFirst(state, null);
        apiService.classesCall.succeed(Collections.singletonList(
                new CourseClassItem("retained", "KEEP", "Retained", "HK1", 5, 4)
        ));

        assertTrue(state.getValue().isSuccess());
        assertEquals(1, state.getValue().getData().size());
        assertEquals("retained", state.getValue().getData().get(0).getId());
        assertNull(classDao.getClassById("removed"));
        assertTrue(assignmentDao.getAssignmentsByClass("removed").isEmpty());
        assertTrue(assignmentDao.getAssignmentsByClass("orphan").isEmpty());
        assertEquals(1, assignmentDao.getAssignmentsByClass("retained").size());

        apiService.classesCall = new FakeCall<>();
        repository.fetchClassesOfflineFirst(state, null);
        apiService.classesCall.succeed(Collections.emptyList());
        assertTrue(classDao.getAllClasses().isEmpty());
        assertTrue(assignmentDao.getAllAssignments().isEmpty());
    }

    @Test
    public void offlineRefreshDoesNotRestoreClassAlreadyRemovedFromTheCache() {
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<ClassDetailResponse>> detailState = new MutableLiveData<>();
        CourseClassItem stale = new CourseClassItem("removed", "OLD", "Removed", "HK1", 5, 4);
        MutableLiveData<UiState<List<CourseClassItem>>> classesState =
                new MutableLiveData<>(UiState.success(Collections.singletonList(stale)));
        addCachedClassWithAssignment("removed");

        repository.fetchClassDetailOfflineFirst("removed", detailState, null);
        apiService.classDetailCall.respondHttpError(403, "{\"message\":\"Class unavailable\"}");
        repository.fetchClassesOfflineFirst(classesState, null);
        apiService.classesCall.fail(new IOException("Offline"));

        assertTrue(classesState.getValue().isError());
        assertTrue(classesState.getValue().getData().isEmpty());
    }

    private void addCachedClassWithAssignment(String classId) {
        addCachedClassWithAssignment(classId, assignmentDao);
    }

    private void addCachedClassWithAssignment(String classId, AssignmentDao cache) {
        classDao.insertClass(ClassEntity.fromCourseClassItem(
                new CourseClassItem(classId, "NT118", "Mobile App Dev", "HK1", 5, 4)
        ));
        cache.insertAssignments(Collections.singletonList(AssignmentEntity.fromClassAssignmentItem(
                classId, "Mobile App Dev", new ClassDetailResponse.ClassAssignmentItem(
                        "assignment-" + classId, "Lab", "Exercise", "2026-12-01T00:00:00Z",
                        "/api/v1/storage/files/assignments/lab.pdf", false, null, null
                )
        )));
    }

    @Test
    public void fetchHomeSummaryOfflineFirst_networkSuccess_persistsClassesAndAssignments() {
        UserRepository userRepository = new UserRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<HomeSummaryResponse>> liveData = new MutableLiveData<>();
        Set<Call<?>> activeCalls = Collections.newSetFromMap(new ConcurrentHashMap<>());

        userRepository.fetchHomeSummaryOfflineFirst(liveData, activeCalls);
        assertEquals(1, activeCalls.size());
        assertNotNull(liveData.getValue());
        assertTrue(liveData.getValue().isLoading());

        HomeSummaryResponse summary = new HomeSummaryResponse();
        summary.setActiveCoursesCount(1);
        summary.setPendingAssignmentsCount(1);
        summary.setAttendanceRate(95);

        List<CourseClassItem> courses = new ArrayList<>();
        courses.add(new CourseClassItem("cls-home-1", "NT118", "Mobile Dev", "HK1", "C302", "Dr. Quang", 95, 40));
        summary.setCourses(courses);

        List<AssignmentItem> dueSoon = new ArrayList<>();
        AssignmentItem asg = new AssignmentItem();
        asg.setId("asg-home-1");
        asg.setTitle("Homework 3");
        asg.setClassName("Mobile Dev");
        asg.setDueDate("2026-11-20T23:59:00Z");
        asg.setSubmitted(false);
        dueSoon.add(asg);
        summary.setDueSoonAssignments(dueSoon);

        apiService.homeSummaryCall.succeed(summary);

        assertEquals(0, activeCalls.size());
        assertNotNull(liveData.getValue());
        assertTrue(liveData.getValue().isSuccess());
        assertEquals(95, liveData.getValue().getData().getAttendanceRate());

        assertEquals(1, classDao.getAllClasses().size());
        assertEquals("cls-home-1", classDao.getAllClasses().get(0).getId());

        assertEquals(1, assignmentDao.getAllAssignments().size());
        assertEquals("asg-home-1", assignmentDao.getAllAssignments().get(0).getId());
        assertEquals("cls-home-1", assignmentDao.getAllAssignments().get(0).getClassId());
        assertEquals("Homework 3", assignmentDao.getAllAssignments().get(0).getTitle());
    }

    @Test
    public void successfulHomeSyncReconcilesArchivedAndRevokedCoursesWithTheFullList() {
        UserRepository userRepository = new UserRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<HomeSummaryResponse>> state = new MutableLiveData<>();
        addCachedClassWithAssignment("removed");
        addCachedClassWithAssignment("archived");
        HomeSummaryResponse freshSummary = new HomeSummaryResponse();
        freshSummary.setCourses(Collections.emptyList());
        freshSummary.setDueSoonAssignments(Collections.emptyList());

        userRepository.fetchHomeSummaryOfflineFirst(state, null);
        apiService.homeSummaryCall.succeed(freshSummary);

        assertTrue(state.getValue().isSuccess());
        assertNotNull(classDao.getClassById("archived"));
        assertNotNull(classDao.getClassById("removed"));

        CourseClassItem archived = new CourseClassItem();
        archived.setId("archived");
        archived.setStatus("ARCHIVED");
        apiService.classesCall.succeed(Collections.singletonList(archived));

        assertEquals("ARCHIVED", classDao.getClassById("archived").getStatus());
        assertEquals(1, assignmentDao.getAssignmentsByClass("archived").size());
        assertNull(classDao.getClassById("removed"));
        assertTrue(assignmentDao.getAssignmentsByClass("removed").isEmpty());
    }

    @Test
    public void leaveClearsBothCachesAndIgnoresInFlightSnapshotsAcrossRepositories() {
        ClassRepository mutation = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        ClassRepository reads = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        UserRepository home = new UserRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<ClassDetailResponse>> detailState = new MutableLiveData<>();
        MutableLiveData<UiState<List<CourseClassItem>>> listState = new MutableLiveData<>();
        MutableLiveData<UiState<HomeSummaryResponse>> homeState = new MutableLiveData<>();
        addCachedClassWithAssignment("leaving");
        addCachedClassWithAssignment("retained");
        AssignmentItem legacy = new AssignmentItem();
        legacy.setId("legacy");
        assignmentDao.insertAssignments(Collections.singletonList(AssignmentEntity.fromAssignmentItem(legacy)));
        reads.fetchClassDetailOfflineFirst("leaving", detailState, null);
        reads.fetchClassesOfflineFirst(listState, null);
        home.fetchHomeSummaryOfflineFirst(homeState, null);
        AtomicBoolean completed = new AtomicBoolean(false);
        mutation.leaveClass("leaving").enqueue(new Callback<ApiResponse<Void>>() {
            @Override public void onResponse(Call<ApiResponse<Void>> call, Response<ApiResponse<Void>> response) {
                assertNull(classDao.getClassById("leaving"));
                assertTrue(assignmentDao.getAssignmentsByClass("leaving").isEmpty());
                completed.set(true);
            }
            @Override public void onFailure(Call<ApiResponse<Void>> call, Throwable error) { throw new AssertionError(error); }
        });
        apiService.leaveCall.succeed(null);

        ClassDetailResponse stale = new ClassDetailResponse();
        stale.setId("leaving");
        apiService.classDetailCall.succeed(stale);
        CourseClassItem oldCourse = new CourseClassItem();
        oldCourse.setId("leaving");
        apiService.classesCall.succeed(Collections.singletonList(oldCourse));
        HomeSummaryResponse oldHome = new HomeSummaryResponse();
        oldHome.setCourses(Collections.singletonList(oldCourse));
        apiService.homeSummaryCall.succeed(oldHome);
        assertTrue(completed.get());
        assertNull(classDao.getClassById("leaving"));
        assertTrue(assignmentDao.getAssignmentsByClass("leaving").isEmpty());
        assertFalse(detailState.getValue().isSuccess());
        assertFalse(listState.getValue().isSuccess());
        assertFalse(homeState.getValue().isSuccess());
        assertEquals(1, assignmentDao.getAllAssignments().size());
        assertEquals("assignment-retained", assignmentDao.getAllAssignments().get(0).getId());

        apiService.classesCall = new FakeCall<>();
        reads.fetchClassesOfflineFirst(listState, null);
        apiService.classesCall.fail(new IOException("offline"));
        assertTrue(listState.getValue().isError());
        assertEquals(1, listState.getValue().getData().size());
        assertEquals("retained", listState.getValue().getData().get(0).getId());
    }

    @Test
    public void invalidatedHomeAndListRequestsReloadTheirVisibleStates() {
        ClassRepository mutation = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        ClassRepository reads = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        UserRepository home = new UserRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<List<CourseClassItem>>> list = new MutableLiveData<>();
        MutableLiveData<UiState<HomeSummaryResponse>> summary = new MutableLiveData<>();
        addCachedClassWithAssignment("leaving");
        FakeCall<List<CourseClassItem>> oldList = apiService.classesCall;
        FakeCall<HomeSummaryResponse> oldHome = apiService.homeSummaryCall;
        reads.fetchClassesOfflineFirst(list, null);
        home.fetchHomeSummaryOfflineFirst(summary, null);
        mutation.leaveClass("leaving").enqueue(ignoreLeaveResponse());
        apiService.leaveCall.succeed(null);

        apiService.classesCall = new FakeCall<>();
        apiService.homeSummaryCall = new FakeCall<>();
        CourseClassItem removed = new CourseClassItem();
        removed.setId("leaving");
        oldList.succeed(Collections.singletonList(removed));
        HomeSummaryResponse stale = new HomeSummaryResponse();
        stale.setCourses(Collections.singletonList(removed));
        FakeCall<HomeSummaryResponse> homeRetryBeforeRoster = apiService.homeSummaryCall;
        oldHome.succeed(stale);
        assertTrue(homeRetryBeforeRoster.isExecuted());
        apiService.classesCall.succeed(Collections.emptyList());

        apiService.homeSummaryCall = new FakeCall<>();
        homeRetryBeforeRoster.succeed(new HomeSummaryResponse());
        assertTrue(apiService.homeSummaryCall.isExecuted());
        apiService.homeSummaryCall.succeed(new HomeSummaryResponse());

        assertTrue(list.getValue().isSuccess());
        assertTrue(list.getValue().getData().isEmpty());
        assertTrue(summary.getValue().isSuccess());
        assertTrue(summary.getValue().getData().getCourses().isEmpty());
    }

    @Test
    public void expiredEnrollmentCannotUpdateCacheOrPublishAResponse() {
        AtomicBoolean currentSession = new AtomicBoolean(true);
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao,
                directExecutor, null, currentSession::get);
        AtomicBoolean callbackPublished = new AtomicBoolean();
        repository.enrollClass("new-class").enqueue(trackEnrollmentResponse(callbackPublished));

        currentSession.set(false);
        CourseClassItem enrolled = new CourseClassItem();
        enrolled.setId("new-class");
        apiService.enrollCall.succeed(enrolled);

        assertNull(classDao.getClassById("new-class"));
        assertFalse(apiService.classesCall.isExecuted());
        assertFalse(callbackPublished.get());
    }

    @Test
    public void enrollmentDoesNotAbandonVisibleListInTheSameRepository() {
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<List<CourseClassItem>>> list = new MutableLiveData<>();
        FakeCall<List<CourseClassItem>> oldList = apiService.classesCall;
        repository.fetchClassesOfflineFirst(list, null);
        repository.enrollClass("new-class").enqueue(trackEnrollmentResponse(new AtomicBoolean()));
        FakeCall<List<CourseClassItem>> silentRefresh = new FakeCall<>();
        apiService.classesCall = silentRefresh;
        CourseClassItem enrolled = new CourseClassItem();
        enrolled.setId("new-class");
        apiService.enrollCall.succeed(enrolled);
        silentRefresh.succeed(Collections.singletonList(enrolled));

        apiService.classesCall = new FakeCall<>();
        oldList.succeed(Collections.emptyList());
        assertTrue(apiService.classesCall.isExecuted());
        apiService.classesCall.succeed(Collections.singletonList(enrolled));

        assertTrue(list.getValue().isSuccess());
        assertEquals("new-class", list.getValue().getData().get(0).getId());
    }

    private Callback<ApiResponse<CourseClassItem>> trackEnrollmentResponse(AtomicBoolean callbackPublished) {
        return new Callback<ApiResponse<CourseClassItem>>() {
            @Override
            public void onResponse(Call<ApiResponse<CourseClassItem>> call,
                                   Response<ApiResponse<CourseClassItem>> response) {
                callbackPublished.set(true);
            }

            @Override
            public void onFailure(Call<ApiResponse<CourseClassItem>> call, Throwable error) {
                callbackPublished.set(true);
            }
        };
    }

    @Test
    public void leaveRemainsExcludedOfflineEvenIfPurgeFailsOrResponseIsLost() {
        InMemoryAssignmentDao brokenPurge = new InMemoryAssignmentDao() {
            @Override public void clearByClass(String classId) {
                throw new IllegalStateException("disk unavailable");
            }
        };
        ClassRepository repository = new ClassRepository(apiService, classDao, brokenPurge, directExecutor);
        addCachedClassWithAssignment("confirmed", brokenPurge);
        addCachedClassWithAssignment("unknown", brokenPurge);
        addCachedClassWithAssignment("still-enrolled", brokenPurge);
        repository.leaveClass("confirmed").enqueue(ignoreLeaveResponse());
        apiService.leaveCall.succeed(null);
        apiService.leaveCall = new FakeCall<>();
        repository.leaveClass("unknown").enqueue(ignoreLeaveResponse());
        apiService.leaveCall.fail(new IOException("response lost"));

        MutableLiveData<UiState<List<CourseClassItem>>> list = new MutableLiveData<>();
        repository.fetchClassesOfflineFirst(list, null);
        apiService.classesCall.fail(new IOException("offline"));
        assertTrue(list.getValue().isError());
        assertEquals(1, list.getValue().getData().size());
        assertEquals("still-enrolled", list.getValue().getData().get(0).getId());
        assertEquals(1, brokenPurge.getAssignmentsByClass("still-enrolled").size());

        MutableLiveData<UiState<ClassDetailResponse>> detail = new MutableLiveData<>();
        repository.fetchClassDetailOfflineFirst("unknown", detail, null);
        apiService.classDetailCall.fail(new IOException("offline"));
        assertNull(detail.getValue().getData());
    }

    @Test
    public void confirmedEnrollmentClearsLeaveExclusionEvenWhenRoomInsertFails() {
        CourseClassItem course = new CourseClassItem("returning", "NT118", "Mobile App", "HK1", 5, 4);
        InMemoryClassDao failingDao = new InMemoryClassDao() {
            @Override public void insertClass(ClassEntity entity) {
                throw new IllegalStateException("Room write failed");
            }
        };
        failingDao.insertClasses(Collections.singletonList(ClassEntity.fromCourseClassItem(course)));
        ClassRepository repository = new ClassRepository(apiService, failingDao, assignmentDao, directExecutor);
        repository.leaveClass(course.getId()).enqueue(ignoreLeaveResponse());
        apiService.leaveCall.fail(new IOException("leave response lost"));

        AtomicBoolean delivered = new AtomicBoolean();
        repository.enrollClass(course.getId()).enqueue(trackEnrollmentResponse(delivered));
        assertTrue(delivered.get());
        assertFalse(apiService.enrollCall.isExecuted());

        apiService.cancelLeaveCall = new FakeCall<>();
        repository.fetchClassesOfflineFirst(new MutableLiveData<>(), null);
        apiService.classesCall.succeed(Collections.singletonList(course));
        apiService.classesCall = new FakeCall<>();
        apiService.cancelLeaveCall.succeed("APPLIED");
        apiService.classesCall.fail(new IOException("could not confirm roster"));

        delivered.set(false);
        repository.enrollClass(course.getId()).enqueue(trackEnrollmentResponse(delivered));
        apiService.enrollCall.succeed(course);
        assertTrue(delivered.get());

        MutableLiveData<UiState<List<CourseClassItem>>> list = new MutableLiveData<>();
        apiService.classesCall = new FakeCall<>();
        repository.fetchClassesOfflineFirst(list, null);
        apiService.classesCall.fail(new IOException("offline"));
        assertEquals(1, list.getValue().getData().size());
        assertEquals(course.getId(), list.getValue().getData().get(0).getId());
    }

    @Test
    public void rosterPresenceCannotRestoreMembershipAfterUnknownLeave() {
        CourseClassItem course = new CourseClassItem("staying", "NT118", "Mobile App", "HK1", 5, 4);
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<List<CourseClassItem>>> list = new MutableLiveData<>();
        addCachedClassWithAssignment(course.getId());
        repository.leaveClass(course.getId()).enqueue(ignoreLeaveResponse());

        repository.fetchClassesOfflineFirst(list, null);
        apiService.classesCall.succeed(Collections.singletonList(course));
        assertTrue(list.getValue().getData().isEmpty());

        apiService.leaveCall.fail(new IOException("leave response lost"));
        apiService.classesCall = new FakeCall<>();
        repository.fetchClassesOfflineFirst(list, null);
        apiService.classesCall.succeed(Collections.singletonList(course));
        assertTrue(list.getValue().isSuccess());
        assertTrue(list.getValue().getData().isEmpty());
        assertEquals(1, assignmentDao.getAssignmentsByClass(course.getId()).size());

        apiService.classesCall = new FakeCall<>();
        repository.fetchClassesOfflineFirst(list, null);
        apiService.classesCall.fail(new IOException("offline"));
        assertTrue(list.getValue().getData().isEmpty());
    }

    @Test
    public void settledKeyConflictStillRequiresAnAuthoritativeOutcome() {
        CourseClassItem course = new CourseClassItem("staying", "NT118", "Mobile App", "HK1", 5, 4);
        addCachedClassWithAssignment(course.getId());
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        repository.leaveClass(course.getId()).enqueue(ignoreLeaveResponse());
        apiService.leaveCall.respondHttpError(409, "{\"code\":40908}");

        MutableLiveData<UiState<List<CourseClassItem>>> list = new MutableLiveData<>();
        repository.fetchClassesOfflineFirst(list, null);
        apiService.classesCall.succeed(Collections.singletonList(course));

        assertEquals(apiService.leaveRequestId, apiService.cancelledLeaveRequestId);
        assertTrue(list.getValue().isSuccess());
        assertTrue(list.getValue().getData().isEmpty());
    }

    @Test
    public void cancelledLeaveRestoresMembershipFromARequestStartedAfterCancellation() {
        assertRosterRestoresMembershipAfterSettlement("CANCELLED");
    }

    @Test
    public void appliedLeaveAllowsLaterMembershipConfirmedByFreshRoster() {
        assertRosterRestoresMembershipAfterSettlement("APPLIED");
    }

    private void assertRosterRestoresMembershipAfterSettlement(String outcome) {
        CourseClassItem course = new CourseClassItem("staying", "NT118", "Mobile App", "HK1", 5, 4);
        addCachedClassWithAssignment(course.getId());
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<List<CourseClassItem>>> list = new MutableLiveData<>();
        repository.leaveClass(course.getId()).enqueue(ignoreLeaveResponse());
        String requestId = apiService.leaveRequestId;
        assertEquals(requestId, UUID.fromString(requestId).toString());
        apiService.leaveCall.fail(new IOException("leave response lost"));

        apiService.cancelLeaveCall = new FakeCall<>();
        repository.fetchClassesOfflineFirst(list, null);
        apiService.classesCall.succeed(Collections.singletonList(course));
        assertEquals(requestId, apiService.cancelledLeaveRequestId);
        assertTrue(apiService.cancelLeaveCall.isExecuted());
        assertTrue(list.getValue().getData().isEmpty());

        apiService.classesCall = new FakeCall<>();
        apiService.cancelLeaveCall.succeed(outcome);
        assertTrue(apiService.classesCall.isExecuted());
        assertTrue(list.getValue().getData() == null || list.getValue().getData().isEmpty());
        apiService.classesCall.succeed(Collections.singletonList(course));
        assertTrue(list.getValue().isSuccess());
        assertEquals(course.getId(), list.getValue().getData().get(0).getId());
        assertEquals(1, assignmentDao.getAssignmentsByClass(course.getId()).size());
    }

    @Test
    public void expiredCancellationCannotAuthorizeRecovery() {
        CourseClassItem course = new CourseClassItem("staying", "NT118", "Mobile App", "HK1", 5, 4);
        addCachedClassWithAssignment(course.getId());
        AtomicBoolean currentSession = new AtomicBoolean(true);
        ClassRepository expired = new ClassRepository(apiService, classDao, assignmentDao,
                directExecutor, null, currentSession::get);
        expired.leaveClass(course.getId()).enqueue(ignoreLeaveResponse());
        apiService.leaveCall.fail(new IOException("leave response lost"));
        apiService.cancelLeaveCall = new FakeCall<>();
        expired.fetchClassesOfflineFirst(new MutableLiveData<>(), null);
        apiService.classesCall.succeed(Collections.singletonList(course));
        assertTrue(apiService.cancelLeaveCall.isExecuted());

        currentSession.set(false);
        apiService.classesCall = new FakeCall<>();
        apiService.cancelLeaveCall.succeed("CANCELLED");
        assertFalse(apiService.classesCall.isExecuted());
        apiService.cancelLeaveCall = null;
        ClassRepository fresh = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<List<CourseClassItem>>> list = new MutableLiveData<>();
        fresh.fetchClassesOfflineFirst(list, null);
        apiService.classesCall.succeed(Collections.singletonList(course));
        assertTrue(list.getValue().isSuccess());
        assertTrue(list.getValue().getData().isEmpty());
    }

    @Test
    public void olderDetailAndRosterCannotUndoAuthoritativeLeaveCleanup() {
        CourseClassItem course = new CourseClassItem("removed", "NT118", "Mobile App", "HK1", 5, 4);
        addCachedClassWithAssignment(course.getId());
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        ClassRepository olderRepository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        repository.leaveClass(course.getId()).enqueue(ignoreLeaveResponse());
        apiService.leaveCall.succeed(null);
        MutableLiveData<UiState<ClassDetailResponse>> detail = new MutableLiveData<>();
        MutableLiveData<UiState<List<CourseClassItem>>> list = new MutableLiveData<>();
        FakeCall<ClassDetailResponse> olderDetail = apiService.classDetailCall;
        FakeCall<List<CourseClassItem>> olderList = apiService.classesCall;
        olderRepository.fetchClassDetailOfflineFirst(course.getId(), detail, null);
        olderRepository.fetchClassesOfflineFirst(list, null);
        apiService.classesCall = new FakeCall<>();
        repository.fetchClassesOfflineFirst(new MutableLiveData<>(), null);
        apiService.classesCall.succeed(Collections.emptyList());
        assertFalse(ClassCacheVersions.forStore(classDao).excludes(course.getId()));

        ClassDetailResponse staleDetail = new ClassDetailResponse();
        staleDetail.setId(course.getId());
        apiService.classesCall = new FakeCall<>();
        olderDetail.succeed(staleDetail);
        olderList.succeed(Collections.singletonList(course));

        assertNull(classDao.getClassById(course.getId()));
        assertTrue(assignmentDao.getAssignmentsByClass(course.getId()).isEmpty());
        assertFalse(detail.getValue().isSuccess());
        assertTrue(apiService.classesCall.isExecuted());
        apiService.classesCall.succeed(Collections.emptyList());
        assertTrue(list.getValue().isSuccess());
        assertTrue(list.getValue().getData().isEmpty());
    }

    @Test
    public void olderHomeResponseCannotRestoreClassAfterRosterConfirmsLeave() {
        CourseClassItem course = new CourseClassItem("removed", "NT118", "Mobile App", "HK1", 5, 4);
        addCachedClassWithAssignment(course.getId());
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        UserRepository home = new UserRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<HomeSummaryResponse>> homeState = new MutableLiveData<>();
        repository.fetchClassesOfflineFirst(new MutableLiveData<>(), null);
        apiService.classesCall.succeed(Collections.singletonList(course));

        repository.leaveClass(course.getId()).enqueue(ignoreLeaveResponse());
        apiService.leaveCall.fail(new IOException("leave response lost"));

        FakeCall<HomeSummaryResponse> olderHome = apiService.homeSummaryCall;
        home.fetchHomeSummaryOfflineFirst(homeState, null);
        apiService.classesCall = new FakeCall<>();
        repository.fetchClassesOfflineFirst(new MutableLiveData<>(), null);
        apiService.classesCall.succeed(Collections.emptyList());
        assertNull(classDao.getClassById(course.getId()));

        apiService.homeSummaryCall = new FakeCall<>();
        HomeSummaryResponse stale = new HomeSummaryResponse();
        stale.setCourses(Collections.singletonList(course));
        olderHome.succeed(stale);
        assertNull(classDao.getClassById(course.getId()));
        assertTrue(apiService.homeSummaryCall.isExecuted());

        apiService.homeSummaryCall.fail(new IOException("offline"));
        assertTrue(homeState.getValue().isError());
        assertTrue(homeState.getValue().getData().getCourses().isEmpty());
    }

    @Test
    public void rejectedLeaveRestoresCourseAndAssignmentFromOfflineHome() {
        CourseClassItem course = new CourseClassItem("staying", "NT118", "Mobile App", "HK1", 5, 4);
        AssignmentItem assignment = new AssignmentItem();
        assignment.setId("due-soon");
        assignment.setClassId(course.getId());
        assignment.setClassName(course.getName());
        HomeSummaryResponse serverSummary = new HomeSummaryResponse();
        serverSummary.setCourses(Collections.singletonList(course));
        serverSummary.setDueSoonAssignments(Collections.singletonList(assignment));

        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        UserRepository home = new UserRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<HomeSummaryResponse>> homeState = new MutableLiveData<>();
        repository.leaveClass(course.getId()).enqueue(ignoreLeaveResponse());

        home.fetchHomeSummaryOfflineFirst(homeState, null);
        apiService.homeSummaryCall.succeed(serverSummary);
        assertTrue(homeState.getValue().getData().getCourses().isEmpty());
        assertTrue(homeState.getValue().getData().getDueSoonAssignments().isEmpty());
        repository.fetchClassesOfflineFirst(new MutableLiveData<>(), null);
        apiService.classesCall.succeed(Collections.singletonList(course));

        apiService.leaveCall.respondHttpError(400, "{\"message\":\"Leave rejected\"}");
        apiService.homeSummaryCall = new FakeCall<>();
        home.fetchHomeSummaryOfflineFirst(homeState, null);
        apiService.homeSummaryCall.fail(new IOException("offline"));

        assertTrue(homeState.getValue().isError());
        assertEquals(1, homeState.getValue().getData().getCourses().size());
        assertEquals(course.getId(), homeState.getValue().getData().getCourses().get(0).getId());
        assertEquals(1, homeState.getValue().getData().getDueSoonAssignments().size());
        assertEquals(assignment.getId(), homeState.getValue().getData().getDueSoonAssignments().get(0).getId());
    }

    private Callback<ApiResponse<Void>> ignoreLeaveResponse() {
        return new Callback<ApiResponse<Void>>() {
            @Override public void onResponse(Call<ApiResponse<Void>> call, Response<ApiResponse<Void>> response) {}
            @Override public void onFailure(Call<ApiResponse<Void>> call, Throwable error) {}
        };
    }

    @Test
    public void offlineHomeDoesNotReviveOmittedClassesWhenCanonicalListFails() {
        UserRepository home = new UserRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<HomeSummaryResponse>> summary = new MutableLiveData<>();
        addCachedClassWithAssignment("archived-on-server");
        home.fetchHomeSummaryOfflineFirst(summary, null);
        apiService.homeSummaryCall.succeed(new HomeSummaryResponse());
        apiService.classesCall.fail(new IOException("could not reconcile full roster"));
        assertNotNull(classDao.getClassById("archived-on-server"));
        apiService.homeSummaryCall = new FakeCall<>();
        home.fetchHomeSummaryOfflineFirst(summary, null);
        apiService.homeSummaryCall.fail(new IOException("offline"));
        assertTrue(summary.getValue().getData().getCourses().isEmpty());
        assertTrue(summary.getValue().getData().getDueSoonAssignments().isEmpty());
    }

    @Test
    public void offlineHomePreservesOldServerAssignmentsWhenClassesShareAName() {
        UserRepository home = new UserRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<HomeSummaryResponse>> summary = new MutableLiveData<>();
        CourseClassItem first = new CourseClassItem();
        first.setId("one");
        first.setName("Mạng máy tính");
        CourseClassItem second = new CourseClassItem();
        second.setId("two");
        second.setName(first.getName());
        AssignmentItem unkeyed = new AssignmentItem();
        unkeyed.setId("legacy");
        unkeyed.setClassName(first.getName());
        AssignmentItem keyed = new AssignmentItem();
        keyed.setId("keyed");
        keyed.setClassId(second.getId());
        keyed.setClassName(second.getName());
        HomeSummaryResponse response = new HomeSummaryResponse();
        response.setCourses(java.util.Arrays.asList(first, second));
        response.setDueSoonAssignments(java.util.Arrays.asList(unkeyed, keyed));
        home.fetchHomeSummaryOfflineFirst(summary, null);
        apiService.homeSummaryCall.succeed(response);
        assertEquals(1, assignmentDao.getAssignmentsByClass(second.getId()).size());
        assertTrue(assignmentDao.getAssignmentsByClass(first.getId()).isEmpty());
        apiService.homeSummaryCall = new FakeCall<>();
        home.fetchHomeSummaryOfflineFirst(summary, null);
        apiService.homeSummaryCall.fail(new IOException("offline"));
        assertEquals(2, summary.getValue().getData().getDueSoonAssignments().size());
    }

    @Test
    public void offlineHomeHidesAttendanceAggregateAfterRosterChangesAndRefreshRestoresIt() {
        Gson gson = new Gson();
        HomeSummaryResponse original = gson.fromJson("{\"courses\":[{\"id\":\"staying\","
                + "\"attendanceSummary\":{\"rate\":57.1}},{\"id\":\"removed\"}],"
                + "\"attendanceSummary\":{\"rate\":66.7}}", HomeSummaryResponse.class);
        ClassRepository roster = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        UserRepository home = new UserRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<HomeSummaryResponse>> state = new MutableLiveData<>();

        home.fetchHomeSummaryOfflineFirst(state, null);
        apiService.homeSummaryCall.succeed(original);
        assertEquals(Double.valueOf(66.7), state.getValue().getData().getAttendanceSummary().getRate());

        roster.fetchClassesOfflineFirst(new MutableLiveData<>(), null);
        apiService.classesCall.succeed(Collections.singletonList(original.getCourses().get(0)));
        apiService.homeSummaryCall = new FakeCall<>();
        home.fetchHomeSummaryOfflineFirst(state, null);
        apiService.homeSummaryCall.fail(new IOException("offline"));
        HomeSummaryResponse fallback = state.getValue().getData();
        assertEquals(1, fallback.getCourses().size());
        assertEquals(Double.valueOf(57.1), fallback.getCourses().get(0).getAttendanceSummary().getRate());
        assertNull(fallback.getAttendanceSummary());

        apiService.homeSummaryCall = new FakeCall<>();
        home.fetchHomeSummaryOfflineFirst(state, null);
        HomeSummaryResponse refreshed = gson.fromJson("{\"courses\":[{\"id\":\"staying\"}],"
                + "\"attendanceSummary\":{\"rate\":57.1}}", HomeSummaryResponse.class);
        apiService.homeSummaryCall.succeed(refreshed);
        assertEquals(Double.valueOf(57.1), state.getValue().getData().getAttendanceSummary().getRate());
    }

    @Test
    public void deniedClassDetailPrunesCachedHomeAndInvalidatesAnOlderHomeResponse() {
        Gson gson = new Gson();
        HomeSummaryResponse original = gson.fromJson("{\"courses\":[{\"id\":\"staying\"},{\"id\":\"removed\"}],"
                + "\"attendanceSummary\":{\"rate\":66.7}}", HomeSummaryResponse.class);
        ClassRepository classes = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        UserRepository home = new UserRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<HomeSummaryResponse>> state = new MutableLiveData<>();
        home.fetchHomeSummaryOfflineFirst(state, null);
        apiService.homeSummaryCall.succeed(original);

        var stale = new FakeCall<HomeSummaryResponse>();
        apiService.homeSummaryCall = stale;
        home.fetchHomeSummaryOfflineFirst(state, null);
        MutableLiveData<UiState<ClassDetailResponse>> detail = new MutableLiveData<>();
        classes.fetchClassDetailOfflineFirst("removed", detail, null);
        apiService.classDetailCall.respondHttpError(403, "{\"message\":\"Class unavailable\"}");
        assertEquals(403, detail.getValue().getErrorCode());

        apiService.homeSummaryCall = new FakeCall<>();
        stale.succeed(original);
        assertTrue(state.getValue().isLoading());
        apiService.homeSummaryCall.fail(new IOException("offline"));
        assertEquals(1, state.getValue().getData().getCourses().size());
        assertEquals("staying", state.getValue().getData().getCourses().get(0).getId());
        assertNull(state.getValue().getData().getAttendanceSummary());

        apiService.homeSummaryCall = new FakeCall<>();
        home.fetchHomeSummaryOfflineFirst(state, null);
        apiService.homeSummaryCall.succeed(gson.fromJson("{\"courses\":[{\"id\":\"staying\"}],"
                + "\"attendanceSummary\":{\"rate\":57.1}}", HomeSummaryResponse.class));
        assertEquals(Double.valueOf(57.1), state.getValue().getData().getAttendanceSummary().getRate());
    }

    @Test
    public void cachedClassesKeepSummariesWithoutTreatingLegacyProgressAsAttendance() {
        Gson gson = new Gson();
        CourseClassItem known = gson.fromJson("{\"id\":\"known\",\"progress\":80,"
                + "\"attendanceSummary\":{\"presentCount\":4,\"expectedCount\":7,\"rate\":57.1}}", CourseClassItem.class);
        CourseClassItem legacy = gson.fromJson("{\"id\":\"legacy\",\"progress\":100}", CourseClassItem.class);
        classDao.insertClass(ClassEntity.fromCourseClassItem(known));
        classDao.insertClass(ClassEntity.fromCourseClassItem(legacy));
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<ClassDetailResponse>> state = new MutableLiveData<>();

        repository.fetchClassDetailOfflineFirst("known", state, null);
        apiService.classDetailCall.fail(new IOException("offline"));
        assertEquals(Double.valueOf(57.1), state.getValue().getData().getAttendanceSummary().getRate());
        assertEquals(Double.valueOf(57.1), classDao.getClassById("known").toCourseClassItem().getAttendanceSummary().getRate());

        apiService.classDetailCall = new FakeCall<>();
        repository.fetchClassDetailOfflineFirst("legacy", state, null);
        apiService.classDetailCall.fail(new IOException("offline"));
        assertNull(state.getValue().getData().getAttendanceSummary());
        assertNull(classDao.getClassById("legacy").toCourseClassItem().getAttendanceSummary());
    }

    @Test
    public void homeDoesNotReusePreviousSummaryAfterLeavingTheLastClass() {
        ClassRepository membership = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        UserRepository home = new UserRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<HomeSummaryResponse>> state = new MutableLiveData<>();
        CourseClassItem item = new CourseClassItem();
        item.setId("last-course");
        item.setName("Lập trình Java");
        HomeSummaryResponse summary = new HomeSummaryResponse();
        summary.setCourses(Collections.singletonList(item));
        home.fetchHomeSummaryOfflineFirst(state, null);
        apiService.homeSummaryCall.succeed(summary);
        assertEquals(1, state.getValue().getData().getCourses().size());

        membership.leaveClass("last-course").enqueue(new Callback<ApiResponse<Void>>() {
            @Override public void onResponse(Call<ApiResponse<Void>> call, Response<ApiResponse<Void>> response) {}
            @Override public void onFailure(Call<ApiResponse<Void>> call, Throwable error) { throw new AssertionError(error); }
        });
        apiService.leaveCall.succeed(null);
        apiService.homeSummaryCall = new FakeCall<>();
        home.fetchHomeSummaryOfflineFirst(state, null);
        assertTrue(state.getValue().getData().getCourses().isEmpty());
        apiService.homeSummaryCall.fail(new IOException("offline"));
        assertTrue(state.getValue().isError());
        assertTrue(state.getValue().getData().getCourses().isEmpty());
    }

    @Test
    public void homeDoesNotReplaceKeyedAssignmentsWhenClassNameIsAmbiguous() {
        UserRepository home = new UserRepository(apiService, classDao, assignmentDao, directExecutor);
        CourseClassItem first = new CourseClassItem();
        first.setId("group-one");
        first.setName("Mạng máy tính");
        CourseClassItem second = new CourseClassItem();
        second.setId("group-two");
        second.setName(first.getName());
        AssignmentItem assignment = new AssignmentItem();
        assignment.setId("due-soon");
        assignment.setClassName(first.getName());
        AssignmentEntity keyed = AssignmentEntity.fromAssignmentItem(assignment);
        keyed.setClassId(first.getId());
        assignmentDao.insertAssignments(Collections.singletonList(keyed));
        HomeSummaryResponse summary = new HomeSummaryResponse();
        summary.setCourses(java.util.Arrays.asList(first, second));
        summary.setDueSoonAssignments(Collections.singletonList(assignment));

        home.fetchHomeSummaryOfflineFirst(new MutableLiveData<>(), null);
        apiService.homeSummaryCall.succeed(summary);
        assertEquals(1, assignmentDao.getAssignmentsByClass(first.getId()).size());
    }

    @Test
    public void homeKeepsArchivedHistoryInRoomButOmitsItFromOfflineSummary() {
        UserRepository home = new UserRepository(apiService, classDao, assignmentDao, directExecutor);
        addCachedClassWithAssignment("archived");
        ClassEntity archived = classDao.getClassById("archived");
        archived.setStatus("ARCHIVED");
        classDao.insertClass(archived);

        HomeSummaryResponse fresh = new HomeSummaryResponse();
        fresh.setCourses(Collections.emptyList());
        fresh.setDueSoonAssignments(Collections.emptyList());
        MutableLiveData<UiState<HomeSummaryResponse>> state = new MutableLiveData<>();
        home.fetchHomeSummaryOfflineFirst(state, null);
        apiService.homeSummaryCall.succeed(fresh);
        assertEquals("ARCHIVED", classDao.getClassById("archived").getStatus());
        assertEquals(1, assignmentDao.getAssignmentsByClass("archived").size());

        apiService.homeSummaryCall = new FakeCall<>();
        home.fetchHomeSummaryOfflineFirst(state, null);
        apiService.homeSummaryCall.fail(new IOException("offline"));
        assertTrue(state.getValue().getData().getCourses().isEmpty());
        assertTrue(state.getValue().getData().getDueSoonAssignments().isEmpty());
    }

    @Test
    public void lateClassDetailResponseCannotRestoreRevokedClass() {
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<ClassDetailResponse>> state = new MutableLiveData<>();
        addCachedClassWithAssignment("removed");
        FakeCall<ClassDetailResponse> earlier = apiService.classDetailCall;
        repository.fetchClassDetailOfflineFirst("removed", state, null);
        apiService.classDetailCall = new FakeCall<>();
        repository.fetchClassDetailOfflineFirst("removed", state, null);
        apiService.classDetailCall.respondHttpError(403, "{\"message\":\"Class unavailable\"}");

        ClassDetailResponse oldDetail = new ClassDetailResponse();
        oldDetail.setId("removed");
        earlier.succeed(oldDetail);

        assertTrue(state.getValue().isError());
        assertNull(classDao.getClassById("removed"));
    }

    @Test
    public void fetchHomeSummaryOfflineFirst_networkFailure_emitsFallbackSummaryFromCache() {
        UserRepository userRepository = new UserRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<HomeSummaryResponse>> liveData = new MutableLiveData<>();

        classDao.insertClass(ClassEntity.fromCourseClassItem(
                new CourseClassItem("cls-home-cached", "NT118", "Cached Course", "HK1", 80, 35)
        ));

        AssignmentItem cachedItem = new AssignmentItem();
        cachedItem.setId("asg-home-cached");
        cachedItem.setTitle("Cached Assignment");
        cachedItem.setClassName("NT118");
        cachedItem.setDueDate("2026-11-25T23:59:00Z");
        cachedItem.setSubmitted(false);
        AssignmentEntity cachedAssignment = AssignmentEntity.fromAssignmentItem(cachedItem);
        cachedAssignment.setClassId("cls-home-cached");
        assignmentDao.insertAssignments(Collections.singletonList(cachedAssignment));

        userRepository.fetchHomeSummaryOfflineFirst(liveData, null);
        IOException ioException = new IOException("Timeout");
        apiService.homeSummaryCall.fail(ioException);

        assertNotNull(liveData.getValue());
        assertTrue(liveData.getValue().isError());
        assertEquals("Timeout", liveData.getValue().getMessage());
        assertEquals(ioException, liveData.getValue().getError());

        HomeSummaryResponse fallback = liveData.getValue().getData();
        assertNotNull(fallback);
        assertEquals(1, fallback.getActiveCoursesCount());
        assertEquals(1, fallback.getPendingAssignmentsCount());
        assertEquals(1, fallback.getCourses().size());
        assertEquals("cls-home-cached", fallback.getCourses().get(0).getId());
        assertEquals(1, fallback.getDueSoonAssignments().size());
        assertEquals("asg-home-cached", fallback.getDueSoonAssignments().get(0).getId());
    }

    @Test
    public void assignmentRepository_cacheAndGetCachedClassAssignments_roundTrip() {
        AssignmentRepository assignmentRepository = new AssignmentRepository(apiService, assignmentDao, directExecutor);

        List<ClassDetailResponse.ClassAssignmentItem> items = new ArrayList<>();
        items.add(new ClassDetailResponse.ClassAssignmentItem(
                "asg-r1", "Quiz 1", "Chapter 1-3", "2026-10-10T10:00:00Z", null, true, 8.5, "Well done"
        ));

        assignmentRepository.cacheClassAssignments("cls-77", "NT118", items);

        List<ClassDetailResponse.ClassAssignmentItem> cached =
                assignmentRepository.getCachedClassAssignments("cls-77");
        assertEquals(1, cached.size());
        assertEquals("asg-r1", cached.get(0).getId());
        assertEquals("Quiz 1", cached.get(0).getTitle());
        assertEquals(Double.valueOf(8.5), cached.get(0).getScore());
    }

    @Test
    public void fetchClassesOfflineFirst_fastNetworkResponseBeforeInitialCacheRead_doesNotOverwriteSuccess() {
        List<Runnable> deferredTasks = new ArrayList<>();
        Executor deferredInitialReadExecutor = new Executor() {
            private boolean firstTaskDeferred = false;

            @Override
            public void execute(Runnable command) {
                if (!firstTaskDeferred) {
                    firstTaskDeferred = true;
                    deferredTasks.add(command);
                } else {
                    command.run();
                }
            }
        };

        classDao.insertClass(ClassEntity.fromCourseClassItem(
                new CourseClassItem("cls-stale", "OLD101", "Stale Cached Class", "HK1", 10, 5)
        ));

        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, deferredInitialReadExecutor);
        MutableLiveData<UiState<List<CourseClassItem>>> liveData = new MutableLiveData<>();

        repository.fetchClassesOfflineFirst(liveData, null);
        assertEquals(1, deferredTasks.size());

        // Network succeeds BEFORE the initial cache read runnable executes
        List<CourseClassItem> freshList = Collections.singletonList(
                new CourseClassItem("cls-fresh", "NT118", "Fresh Class", "HK1", 90, 45)
        );
        apiService.classesCall.succeed(freshList);

        assertNotNull(liveData.getValue());
        assertTrue(liveData.getValue().isSuccess());
        assertEquals("cls-fresh", liveData.getValue().getData().get(0).getId());

        // Now the delayed initial cache read finally runs on the worker thread
        deferredTasks.get(0).run();

        // Must remain SUCCESS with fresh data, never overwritten by LOADING(cached)
        assertNotNull(liveData.getValue());
        assertTrue(liveData.getValue().isSuccess());
        assertEquals("cls-fresh", liveData.getValue().getData().get(0).getId());
    }

    @Test
    public void fetchClassesOfflineFirst_httpErrorBodyJson_extractsErrorMessageAndEmitsCachedData() {
        ClassRepository repository = new ClassRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<List<CourseClassItem>>> liveData = new MutableLiveData<>();

        classDao.insertClass(ClassEntity.fromCourseClassItem(
                new CourseClassItem("cls-cached", "NT118", "Cached Class", "HK1", 80, 40)
        ));

        repository.fetchClassesOfflineFirst(liveData, null);
        apiService.classesCall.respondHttpError(403, "{\"success\":false,\"code\":403,\"message\":\"Phiên đăng nhập đã hết hạn\"}");

        assertNotNull(liveData.getValue());
        assertTrue(liveData.getValue().isError());
        assertEquals("Phiên đăng nhập đã hết hạn", liveData.getValue().getMessage());
        assertNotNull(liveData.getValue().getData());
        assertEquals(1, liveData.getValue().getData().size());
        assertEquals("cls-cached", liveData.getValue().getData().get(0).getId());
    }

    @Test
    public void fetchHomeSummaryOfflineFirst_canceledCall_ignoresResponseAndRemovesFromActiveCalls() {
        UserRepository userRepository = new UserRepository(apiService, classDao, assignmentDao, directExecutor);
        MutableLiveData<UiState<HomeSummaryResponse>> liveData = new MutableLiveData<>();
        Set<Call<?>> activeCalls = Collections.newSetFromMap(new ConcurrentHashMap<>());

        userRepository.fetchHomeSummaryOfflineFirst(liveData, activeCalls);
        assertEquals(1, activeCalls.size());
        assertTrue(liveData.getValue().isLoading());

        apiService.homeSummaryCall.cancel();
        apiService.homeSummaryCall.fail(new IOException("Canceled"));

        assertEquals(0, activeCalls.size());
        assertTrue(liveData.getValue().isLoading());
    }
}
