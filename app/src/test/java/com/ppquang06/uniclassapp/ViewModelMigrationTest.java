package com.ppquang06.uniclassapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;
import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.gson.Gson;
import com.ppquang06.uniclassapp.data.api.AuthApiService;
import com.ppquang06.uniclassapp.data.api.UserClassApiService;
import com.ppquang06.uniclassapp.data.model.ApiResponse;
import com.ppquang06.uniclassapp.data.model.request.AttendanceCheckInRequest;
import com.ppquang06.uniclassapp.data.model.request.AttendanceLocationRequest;
import com.ppquang06.uniclassapp.data.model.request.CreateAssignmentRequest;
import com.ppquang06.uniclassapp.data.model.request.GradeSubmissionRequest;
import com.ppquang06.uniclassapp.data.model.request.LoginRequest;
import com.ppquang06.uniclassapp.data.model.request.SubmitAssignmentRequest;
import com.ppquang06.uniclassapp.data.model.response.AcademicUnit;
import com.ppquang06.uniclassapp.data.model.response.AssignmentDetailResponse;
import com.ppquang06.uniclassapp.data.model.response.AssignmentSubmissionListResponse;
import com.ppquang06.uniclassapp.data.model.response.AttendanceCheckInResponse;
import com.ppquang06.uniclassapp.data.model.response.AuthResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.OpenCourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.HomeSummaryResponse;
import com.ppquang06.uniclassapp.data.model.response.TodayScheduleItem;
import com.ppquang06.uniclassapp.data.repository.AssignmentRepository;
import com.ppquang06.uniclassapp.data.repository.AttendanceRepository;
import com.ppquang06.uniclassapp.data.repository.AuthRepository;
import com.ppquang06.uniclassapp.data.repository.ClassRepository;
import com.ppquang06.uniclassapp.data.repository.UserRepository;
import com.ppquang06.uniclassapp.ui.auth.AuthViewModel;
import com.ppquang06.uniclassapp.ui.common.HomeViewModel;
import com.ppquang06.uniclassapp.ui.common.UiState;
import com.ppquang06.uniclassapp.ui.common.profile.ProfileViewModel;
import com.ppquang06.uniclassapp.ui.lecturer.assignments.GradingViewModel;
import com.ppquang06.uniclassapp.ui.lecturer.attendance.AttendanceViewModel;
import com.ppquang06.uniclassapp.ui.lecturer.classes.LecturerManagementViewModel;
import com.ppquang06.uniclassapp.ui.student.classes.StudentOpenClassesViewModel;
import com.ppquang06.uniclassapp.ui.student.classes.StudentAssignmentViewModel;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.ResponseBody;
import okio.Timeout;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ViewModelMigrationTest {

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
    }

    @After
    public void tearDown() {
        ArchTaskExecutor.getInstance().setDelegate(null);
    }

    private static <T> ApiResponse<T> createSuccess(T data) {
        ApiResponse<T> res = new ApiResponse<>();
        res.setSuccess(true);
        res.setCode(200);
        res.setData(data);
        return res;
    }

    private static UserClassApiService createMockUserClassApi(InvocationHandler handler) {
        return (UserClassApiService) Proxy.newProxyInstance(
                UserClassApiService.class.getClassLoader(),
                new Class<?>[]{UserClassApiService.class},
                handler
        );
    }

    private static AuthApiService createMockAuthApi(InvocationHandler handler) {
        return (AuthApiService) Proxy.newProxyInstance(
                AuthApiService.class.getClassLoader(),
                new Class<?>[]{AuthApiService.class},
                handler
        );
    }

    private static class FakeCall<T> implements Call<ApiResponse<T>> {
        private boolean canceled = false;
        private Callback<ApiResponse<T>> callback;
        private final ApiResponse<T> successResponse;
        private final int errorCode;
        private final String errorJson;

        public FakeCall(ApiResponse<T> successResponse) {
            this.successResponse = successResponse;
            this.errorCode = 200;
            this.errorJson = null;
        }

        public FakeCall(int errorCode, String errorJson) {
            this.successResponse = null;
            this.errorCode = errorCode;
            this.errorJson = errorJson;
        }

        @Override
        public Response<ApiResponse<T>> execute() throws IOException {
            return null;
        }

        @Override
        public void enqueue(Callback<ApiResponse<T>> callback) {
            this.callback = callback;
            if (successResponse != null) {
                callback.onResponse(this, Response.success(successResponse));
            } else {
                ResponseBody body = ResponseBody.create(
                        MediaType.parse("application/json"),
                        errorJson != null ? errorJson : "{\"message\":\"Error\"}"
                );
                callback.onResponse(this, Response.error(errorCode, body));
            }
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
            return new Request.Builder().url("https://example.com").build();
        }

        @Override
        public Timeout timeout() {
            return Timeout.NONE;
        }
    }

    @Test
    public void lateMajorResponseCannotReplaceLecturerCatalogAfterRetryOrRecreation() {
        class DeferredCatalog extends FakeCall<List<AcademicUnit>> {
            Callback<ApiResponse<List<AcademicUnit>>> pending;

            DeferredCatalog() { super(createSuccess(Collections.emptyList())); }

            @Override
            public void enqueue(Callback<ApiResponse<List<AcademicUnit>>> callback) {
                pending = callback;
            }
        }
        DeferredCatalog student = new DeferredCatalog();
        AcademicUnit faculty = new com.google.gson.Gson().fromJson(
                "{\"key\":\"faculty-math\",\"name\":\"Bộ môn Toán - Lý\"}", AcademicUnit.class);
        AtomicInteger facultyCalls = new AtomicInteger();
        AuthViewModel vm = new AuthViewModel(new AuthRepository(createMockAuthApi((proxy, method, args) -> {
            if ("ROLE_STUDENT".equals(args[0])) return student;
            return facultyCalls.incrementAndGet() == 1 ? new FakeCall<>(503, "{}")
                    : new FakeCall<>(createSuccess(Collections.singletonList(faculty)));
        })));

        vm.academicUnits("ROLE_STUDENT", false);
        assertTrue(vm.academicUnits("ROLE_LECTURER", false).getValue().isError());
        LiveData<UiState<List<AcademicUnit>>> current = vm.academicUnits("ROLE_LECTURER", true);
        student.pending.onResponse(student, Response.success(createSuccess(Collections.emptyList())));

        assertEquals("faculty-math", current.getValue().getData().get(0).getKey());
        assertEquals("faculty-math", vm.academicUnits("ROLE_LECTURER", false).getValue().getData().get(0).getKey());
        assertEquals(2, facultyCalls.get());
    }

    @Test
    public void testAuthViewModel_LoginSuccess() {
        AuthApiService mockApi = createMockAuthApi((proxy, method, args) -> {
            if ("login".equals(method.getName())) {
                AuthResponse auth = new AuthResponse();
                auth.setToken("test_token_123");
                return new FakeCall<>(createSuccess(auth));
            }
            return null;
        });

        AuthRepository repo = new AuthRepository(mockApi);
        AuthViewModel viewModel = new AuthViewModel(repo);
        assertEquals(UiState.Status.IDLE, viewModel.getLoginState().getValue().getStatus());

        viewModel.login(new LoginRequest("test@uniclass.edu", "password123"));

        UiState<AuthResponse> state = viewModel.getLoginState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.SUCCESS, state.getStatus());
        assertEquals("test_token_123", state.getData().getToken());
    }

    @Test
    public void testHomeViewModel_SummarySuccess() {
        HomeSummaryResponse summary = new HomeSummaryResponse();
        summary.setActiveCoursesCount(5);

        UserClassApiService mockApi = createMockUserClassApi((proxy, method, args) -> {
            if ("getHomeSummary".equals(method.getName())) {
                return new FakeCall<>(createSuccess(summary));
            }
            return null;
        });

        UserRepository repo = new UserRepository(mockApi);
        HomeViewModel viewModel = new HomeViewModel(repo);
        viewModel.loadHomeSummary();

        UiState<HomeSummaryResponse> state = viewModel.getHomeSummaryState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.SUCCESS, state.getStatus());
        assertEquals(5, state.getData().getActiveCoursesCount());
    }

    @Test
    public void homeViewModel_loadTodaySchedule_emitsSuccessState() {
        TodayScheduleItem item = new TodayScheduleItem();
        item.setClassId("class-1");
        item.setClassCode("NT118.Q11");
        item.setClassName("Phat trien ung dung tren thiet bi di dong");
        item.setStartTime("07:30:00");
        item.setEndTime("11:30:00");
        item.setRoom("B3.10");
        item.setScheduleType("REGULAR");

        UserClassApiService api = createMockUserClassApi((proxy, method, args) -> {
            if ("getTodaySchedule".equals(method.getName())) {
                return new FakeCall<>(createSuccess(java.util.Collections.singletonList(item)));
            }
            return null;
        });

        HomeViewModel viewModel = new HomeViewModel(new UserRepository(api));
        viewModel.loadTodaySchedule();

        UiState<java.util.List<TodayScheduleItem>> state = viewModel.getTodayScheduleState().getValue();
        assertNotNull(state);
        assertTrue(state.isSuccess());
        assertNotNull(state.getData());
        assertEquals(1, state.getData().size());
        assertEquals("07:30 - 11:30", state.getData().get(0).getFormattedTimeRange());
        assertEquals("Lịch định kỳ", state.getData().get(0).getScheduleTypeLabel());
    }

    @Test
    public void homeViewModel_loadGradingAssignments_emitsSuccessState() {
        com.ppquang06.uniclassapp.data.model.response.AssignmentItem item = new com.ppquang06.uniclassapp.data.model.response.AssignmentItem();
        item.setId("assign-1");
        item.setTitle("Báo cáo Giữa kỳ");
        item.setClassName("NT118.O21");
        item.setDueDate("2026-11-20T23:59:59");

        UserClassApiService api = createMockUserClassApi((proxy, method, args) -> {
            if ("getGradingAssignments".equals(method.getName())) {
                return new FakeCall<>(createSuccess(java.util.Collections.singletonList(item)));
            }
            return null;
        });

        HomeViewModel viewModel = new HomeViewModel(new UserRepository(api));
        viewModel.loadGradingAssignments();

        UiState<java.util.List<com.ppquang06.uniclassapp.data.model.response.AssignmentItem>> state = viewModel.getGradingAssignmentsState().getValue();
        assertNotNull(state);
        assertTrue(state.isSuccess());
        assertNotNull(state.getData());
        assertEquals(1, state.getData().size());
        assertEquals("assign-1", state.getData().get(0).getId());
        assertEquals("Báo cáo Giữa kỳ", state.getData().get(0).getTitle());
    }

    @Test
    public void testProfileViewModel_ChangePasswordError() {
        UserClassApiService mockApi = createMockUserClassApi((proxy, method, args) -> {
            if ("changePassword".equals(method.getName())) {
                return new FakeCall<>(400, "{\"code\":40006,\"message\":\"Mật khẩu cũ không đúng\"}");
            }
            return null;
        });

        UserRepository repo = new UserRepository(mockApi);
        ProfileViewModel viewModel = new ProfileViewModel(repo);
        viewModel.changePassword("oldPass", "newPass", "012345");

        UiState<Void> state = viewModel.getChangePasswordState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.ERROR, state.getStatus());
        assertEquals("Mật khẩu hiện tại không chính xác", state.getMessage());
    }

    @Test
    public void testPublicEnrollmentReportsTheNumericCodeWithoutAMessage() {
        var openClass = new com.google.gson.Gson().fromJson("{\"id\":\"class-open\"}", OpenCourseClassItem.class);
        UserClassApiService mockApi = createMockUserClassApi((proxy, method, args) -> {
            if ("getOpenClasses".equals(method.getName())) {
                return new FakeCall<>(createSuccess(Collections.singletonList(openClass)));
            }
            if ("enrollClass".equals(method.getName())) {
                return new FakeCall<>(400, "{\"code\":40034}");
            }
            return null;
        });

        StudentOpenClassesViewModel viewModel = new StudentOpenClassesViewModel(
                new android.app.Application(), new ClassRepository(mockApi));
        viewModel.refresh();
        viewModel.enroll("class-open");

        UiState<CourseClassItem> state = viewModel.getEnrollmentState().getValue();
        assertNotNull(state);
        assertTrue(state.isError());
        assertEquals(40034, state.getErrorCode());
    }

    @Test
    public void testStudentAssignmentViewModel_SubmitSuccess() {
        AssignmentDetailResponse detail = new AssignmentDetailResponse();
        detail.setId("assign_1");
        detail.setSubmitted(true);

        UserClassApiService mockApi = createMockUserClassApi((proxy, method, args) -> {
            if ("submitAssignment".equals(method.getName())) {
                return new FakeCall<>(createSuccess(detail));
            }
            return null;
        });

        AssignmentRepository repo = new AssignmentRepository(mockApi);
        StudentAssignmentViewModel viewModel = new StudentAssignmentViewModel(repo);
        viewModel.submitAssignment("assign_1", new SubmitAssignmentRequest("https://url.com/file.pdf", "file.pdf"));

        UiState<AssignmentDetailResponse> state = viewModel.getSubmitAssignmentState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.SUCCESS, state.getStatus());
        assertTrue(state.getData().isSubmitted());
    }

    @Test
    public void forbiddenAssignmentDetailClearsPreviousData() {
        AssignmentDetailResponse detail = new AssignmentDetailResponse();
        detail.setId("assignment");
        detail.setAttachmentUrl("/api/v1/storage/files/assignments/brief.pdf");
        java.util.concurrent.atomic.AtomicBoolean accessGranted = new java.util.concurrent.atomic.AtomicBoolean(true);
        UserClassApiService api = createMockUserClassApi((proxy, method, args) ->
                accessGranted.get() ? new FakeCall<>(createSuccess(detail))
                        : new FakeCall<>(403, "{\"code\":40309,\"message\":\"Class access revoked\"}")
        );
        StudentAssignmentViewModel viewModel = new StudentAssignmentViewModel(new AssignmentRepository(api));
        viewModel.loadAssignmentDetail("assignment");
        assertEquals(detail, viewModel.getAssignmentDetailState().getValue().getData());

        accessGranted.set(false);
        viewModel.loadAssignmentDetail("assignment");

        UiState<AssignmentDetailResponse> denied = viewModel.getAssignmentDetailState().getValue();
        assertTrue(denied.isError());
        assertEquals(403, denied.getErrorCode());
        assertNull(denied.getData());
    }

    @Test
    public void testLecturerManagementViewModel_LoadsClassesForSelectedSemester() {
        CourseClassItem item = new CourseClassItem();
        item.setId("class_current");
        item.setName("Lập trình Java");
        UserClassApiService mockApi = createMockUserClassApi((proxy, method, args) -> {
            if ("getClasses".equals(method.getName())) {
                assertEquals("term-current", args[0]);
                return new FakeCall<>(createSuccess(Collections.singletonList(item)));
            }
            return null;
        });

        LecturerManagementViewModel viewModel = new LecturerManagementViewModel(new ClassRepository(mockApi));
        androidx.lifecycle.Observer<UiState<List<CourseClassItem>>> observer = ignored -> {};
        viewModel.getClassesState().observeForever(observer);
        viewModel.selectSemester("term-current");

        UiState<List<CourseClassItem>> state = viewModel.getClassesState().getValue();
        assertNotNull(state);
        assertTrue(state.isSuccess());
        assertEquals("Lập trình Java", state.getData().get(0).getName());
        viewModel.getClassesState().removeObserver(observer);
    }

    @Test
    public void lecturerCanAddByCodeToAnOnlinePrivateClassAndPreventsDuplicateRequests() {
        Gson gson = new Gson();
        ClassDetailResponse detail = gson.fromJson(
                "{\"id\":\"class-1\",\"status\":\"ACTIVE\",\"effectiveVisibility\":\"PRIVATE\"}", ClassDetailResponse.class);
        AtomicInteger addRequests = new AtomicInteger();
        AtomicReference<Callback<ApiResponse<Void>>> pending = new AtomicReference<>();
        FakeCall<Void> addCall = new FakeCall<Void>(createSuccess(null)) {
            @Override public void enqueue(Callback<ApiResponse<Void>> callback) {
                pending.set(callback);
            }
        };
        UserClassApiService mockApi = createMockUserClassApi((proxy, method, args) -> {
            if ("getClassDetail".equals(method.getName())) {
                return new FakeCall<>(createSuccess(detail));
            }
            if ("addClassStudent".equals(method.getName())) {
                assertEquals("class-1", args[0]);
                assertEquals("{\"studentCode\":\"SV2606000\"}", gson.toJson(args[1]));
                addRequests.incrementAndGet();
                return addCall;
            }
            throw new AssertionError(method.getName());
        });
        LecturerManagementViewModel viewModel = new LecturerManagementViewModel(new ClassRepository(mockApi));

        assertFalse(viewModel.addStudent("class-1", "SV2606000"));
        viewModel.loadClassDetail("class-1");
        assertTrue(viewModel.canAddStudent("class-1"));
        assertFalse(viewModel.addStudent("another-class", "SV2606000"));
        assertFalse(viewModel.addStudent("class-1", "SV2606"));
        assertTrue(viewModel.addStudent("class-1", "  sv2606000  "));
        assertFalse(viewModel.addStudent("class-1", "SV2606000"));
        assertEquals(1, addRequests.get());

        pending.get().onResponse(addCall, Response.success(createSuccess(null)));
        assertTrue(viewModel.getAddStudentState().getValue().isSuccess());
        detail.setStatus("ARCHIVED");
        viewModel.loadClassDetail("class-1");
        assertFalse(viewModel.addStudent("class-1", "SV2606000"));
        assertEquals(1, addRequests.get());
    }

    @Test
    public void testGradingViewModel_GradeSubmissionSuccess() {
        AssignmentSubmissionListResponse res = new AssignmentSubmissionListResponse();
        res.setAssignmentTitle("Bài tập lớn");

        UserClassApiService mockApi = createMockUserClassApi((proxy, method, args) -> {
            if ("gradeSubmission".equals(method.getName())) {
                return new FakeCall<>(createSuccess(res));
            }
            return null;
        });

        AssignmentRepository repo = new AssignmentRepository(mockApi);
        GradingViewModel viewModel = new GradingViewModel(repo);
        viewModel.gradeSubmission("assign_1", "student_1", new GradeSubmissionRequest(9.5, "Rất tốt", true));

        UiState<AssignmentSubmissionListResponse> state = viewModel.getGradeState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.SUCCESS, state.getStatus());
        assertEquals("Bài tập lớn", state.getData().getAssignmentTitle());
    }

    @Test
    public void resettingAnOperationClearsOnlyCompletedMeasurementErrors() {
        AttendanceViewModel model = new AttendanceViewModel(
                new AttendanceRepository(createMockUserClassApi((proxy, method, args) -> null)));
        MutableLiveData<UiState<AttendanceLocationRequest>> measurement =
                (MutableLiveData<UiState<AttendanceLocationRequest>>) model.getMeasurementState();
        measurement.setValue(UiState.error("", 40023, null));
        model.clearOperation();
        assertTrue(model.getMeasurementState().getValue().isIdle());
        measurement.setValue(UiState.loading());
        model.clearOperation();
        assertTrue(model.getMeasurementState().getValue().isLoading());
    }

    @Test
    public void testAttendanceViewModel_CheckInSessionClosed() {
        UserClassApiService mockApi = createMockUserClassApi((proxy, method, args) -> {
            if ("checkInAttendance".equals(method.getName())) {
                return new FakeCall<>(400, "{\"code\":40010,\"errorCode\":\"SESSION_CLOSED\",\"message\":\"Phiên đã đóng\"}");
            }
            return null;
        });

        AttendanceRepository repo = new AttendanceRepository(mockApi);
        AttendanceViewModel viewModel = new AttendanceViewModel(repo);
        viewModel.checkIn(new AttendanceCheckInRequest("sess_1", "dev_123",
                new AttendanceLocationRequest(10.5, 106.5, 8.0, false, 3)));

        UiState<AttendanceCheckInResponse> state = viewModel.getCheckInState().getValue();
        assertNotNull(state);
        assertEquals(UiState.Status.ERROR, state.getStatus());
        assertEquals(AttendanceViewModel.SESSION_CLOSED, state.getErrorCode());
        assertEquals("Phiên đã đóng", state.getMessage());
    }
}
