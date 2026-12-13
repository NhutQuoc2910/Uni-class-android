package com.ppquang06.uniclassapp.ui.student.classes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;
import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.arch.core.executor.TaskExecutor;

import com.google.gson.Gson;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.api.UserClassApiService;
import com.ppquang06.uniclassapp.data.model.ApiResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.OpenCourseClassItem;
import com.ppquang06.uniclassapp.data.repository.ClassRepository;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.ResponseBody;
import okio.Timeout;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class StudentEnrollmentFlowTest {
    private final List<CatalogRequest> catalogRequests = new ArrayList<>();
    private final List<PendingCall<CourseClassItem>> enrollmentRequests = new ArrayList<>();
    private final List<PendingCall<ClassDetailResponse>> detailRequests = new ArrayList<>();
    private final List<PendingCall<Void>> leaveRequests = new ArrayList<>();
    private final List<String> enrollmentIds = new ArrayList<>();
    private final List<String> leaveIds = new ArrayList<>();
    private ClassRepository repository;
    private StudentOpenClassesViewModel viewModel;

    @Before
    public void setUp() {
        ArchTaskExecutor.getInstance().setDelegate(new TaskExecutor() {
            @Override public void executeOnDiskIO(@NonNull Runnable runnable) { runnable.run(); }
            @Override public void postToMainThread(@NonNull Runnable runnable) { runnable.run(); }
            @Override public boolean isMainThread() { return true; }
        });
        UserClassApiService api = (UserClassApiService) Proxy.newProxyInstance(
                UserClassApiService.class.getClassLoader(), new Class<?>[]{UserClassApiService.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getOpenClasses":
                            CatalogRequest request = new CatalogRequest((String) args[0], (String) args[1]);
                            catalogRequests.add(request);
                            return request.call;
                        case "enrollClass":
                            enrollmentIds.add((String) args[0]);
                            return addCall(enrollmentRequests);
                        case "getClassDetail":
                            return addCall(detailRequests);
                        case "leaveClass":
                            leaveIds.add((String) args[0]);
                            return addCall(leaveRequests);
                        case "getClasses":
                            PendingCall<List<CourseClassItem>> classes = new PendingCall<>();
                            return classes;
                        default:
                            throw new AssertionError(method.getName());
                    }
                });
        repository = new ClassRepository(api);
        viewModel = new StudentOpenClassesViewModel(new android.app.Application(), repository);
    }

    @After
    public void tearDown() {
        ArchTaskExecutor.getInstance().setDelegate(null);
    }

    @Test
    public void enrollmentButton_enrolledTakesPrecedenceOverFull() {
        assertEquals(R.string.student_enrollment_register,
                StudentOpenClassAdapter.actionLabel(openClass("c1", "s1", false, false)));
        assertEquals(R.string.student_enrollment_full,
                StudentOpenClassAdapter.actionLabel(openClass("c1", "s1", false, true)));
        assertEquals(R.string.student_enrollment_registered,
                StudentOpenClassAdapter.actionLabel(openClass("c1", "s1", true, true)));
    }

    @Test
    public void semesterOptionsSurviveSearchAndFilterAndRefreshUsesCurrentInputs() {
        OpenCourseClassItem first = openClass("c1", "s1", false, false);
        OpenCourseClassItem second = openClass("c2", "s2", false, false);
        viewModel.refresh();
        catalogRequests.get(0).call.succeed(Arrays.asList(first, second));

        viewModel.setQuery("  Di động  ");
        CatalogRequest oldSearch = catalogRequests.get(1);
        assertEquals("Di động", oldSearch.query);
        viewModel.selectSemester("s2");
        CatalogRequest filteredSearch = catalogRequests.get(2);
        assertEquals("Di động", filteredSearch.query);
        assertEquals("s2", filteredSearch.semester);
        filteredSearch.call.succeed(Collections.singletonList(second));
        oldSearch.call.succeed(Collections.singletonList(first));

        assertEquals(Collections.singletonList(second), viewModel.getClassesState().getValue().getData());
        assertEquals(Arrays.asList("s1", "s2"), new ArrayList<>(viewModel.getSemesterOptions().getValue().keySet()));

        viewModel.refresh();
        assertTrue(catalogRequests.subList(3, catalogRequests.size()).stream()
                .anyMatch(request -> "Di động".equals(request.query) && "s2".equals(request.semester)));
        assertTrue(catalogRequests.subList(3, catalogRequests.size()).stream()
                .anyMatch(request -> request.query == null && request.semester == null));
    }

    @Test
    public void enrollSuccessUpdatesSeatCountBeforeRefreshAndIgnoresAnOlderCatalogResponse() {
        OpenCourseClassItem first = openClass("c1", "s1", false, false);
        viewModel.refresh();
        catalogRequests.get(0).call.succeed(Collections.singletonList(first));

        viewModel.enroll("c1");
        viewModel.enroll("c1");
        assertEquals(Collections.singletonList("c1"), enrollmentIds);
        viewModel.refresh();
        CatalogRequest oldCatalog = catalogRequests.get(1);
        enrollmentRequests.get(0).succeed(new CourseClassItem("c1", "NT118", "Di động", "Kỳ 1", 0, 30));
        oldCatalog.call.succeed(Collections.singletonList(first));

        OpenCourseClassItem updated = viewModel.getClassesState().getValue().getData().get(0);
        assertEquals(30, updated.getEnrolledCount());
        assertTrue(updated.isEnrolled());
        assertTrue(updated.isFull());
    }

    @Test
    public void numericEnrollmentErrorsRefreshCatalogWithoutRetryingMutation() {
        int[] codes = {40904, 40034, 40015, 40029};
        for (int code : codes) {
            viewModel.refresh();
            catalogRequests.get(catalogRequests.size() - 1).call.succeed(Collections.singletonList(
                    openClass("c1", "s1", false, false)));
            viewModel.enroll("c1");
            int mutationsBeforeError = enrollmentRequests.size();
            int readsBeforeError = catalogRequests.size();
            enrollmentRequests.get(mutationsBeforeError - 1).fail(code == 40904 ? 409 : 400, code, "");
            assertEquals(code, viewModel.getEnrollmentState().getValue().getErrorCode());
            assertTrue(catalogRequests.size() > readsBeforeError);
            assertEquals(mutationsBeforeError, enrollmentRequests.size());
        }
    }

    @Test
    public void leavePermissionRequiresFreshOnlineDetailAndIsDisabledAfterLeave() {
        ClassDetailViewModel detail = new ClassDetailViewModel(repository);
        detail.leaveClass();
        assertTrue(leaveRequests.isEmpty());

        detail.loadClassDetail("c1");
        assertFalse(detail.canLeave());
        detailRequests.get(0).succeed(classDetail(true));
        assertTrue(detail.canLeave());

        detail.refresh();
        assertFalse(detail.canLeave());
        detailRequests.get(1).disconnect();
        assertFalse(detail.canLeave());
        detail.leaveClass();
        assertTrue(leaveRequests.isEmpty());

        detail.refresh();
        detailRequests.get(2).succeed(classDetail(true));
        detail.leaveClass();
        detail.leaveClass();
        assertFalse(detail.canLeave());
        assertEquals(Collections.singletonList("c1"), leaveIds);
        leaveRequests.get(0).succeed(null);
        assertTrue(detail.getLeaveClassState().getValue().isSuccess());
        assertFalse(detail.canLeave());
    }

    @Test
    public void leavingTheScreenDoesNotCancelAnInFlightMembershipChange() {
        ClassDetailViewModel detail = new ClassDetailViewModel(repository);
        detail.loadClassDetail("c1");
        detailRequests.get(0).succeed(classDetail(true));
        detail.leaveClass();

        detail.cancelAllCalls();

        assertFalse(leaveRequests.get(0).isCanceled());
        leaveRequests.get(0).succeed(null);
        assertTrue(detail.getLeaveClassState().getValue().isSuccess());
    }

    @Test
    public void closedAndArchivedLeaveResponsesRequireFreshPermissionBeforeRetry() {
        int[] codes = {40034, 40015, 40029};
        for (int code : codes) {
            ClassDetailViewModel detail = new ClassDetailViewModel(repository);
            detail.loadClassDetail("c1");
            detailRequests.get(detailRequests.size() - 1).succeed(classDetail(true));
            detail.leaveClass();
            int readsBeforeError = detailRequests.size();
            int mutationsBeforeError = leaveRequests.size();
            leaveRequests.get(mutationsBeforeError - 1).fail(400, code, "changed by server");
            assertEquals(code, detail.getLeaveClassState().getValue().getErrorCode());
            assertEquals(readsBeforeError + 1, detailRequests.size());
            assertFalse(detail.canLeave());
            detailRequests.get(readsBeforeError).succeed(classDetail(false));
            detail.leaveClass();
            assertEquals(mutationsBeforeError, leaveRequests.size());
        }
    }

    private static OpenCourseClassItem openClass(String id, String semesterId, boolean enrolled, boolean full) {
        return new Gson().fromJson("{\"id\":\"" + id + "\",\"semesterId\":\"" + semesterId
                + "\",\"semester\":\"" + semesterId + "\",\"enrolledCount\":20,\"maxStudents\":30,"
                + "\"enrolled\":" + enrolled + ",\"full\":" + full + "}", OpenCourseClassItem.class);
    }

    private static ClassDetailResponse classDetail(boolean canLeave) {
        return new Gson().fromJson("{\"id\":\"c1\",\"canLeave\":" + canLeave + "}", ClassDetailResponse.class);
    }

    private static <T> PendingCall<T> addCall(List<PendingCall<T>> calls) {
        PendingCall<T> call = new PendingCall<>();
        calls.add(call);
        return call;
    }

    private static final class CatalogRequest {
        final String query;
        final String semester;
        final PendingCall<List<OpenCourseClassItem>> call = new PendingCall<>();

        CatalogRequest(String query, String semester) {
            this.query = query;
            this.semester = semester;
        }
    }

    private static final class PendingCall<T> implements Call<ApiResponse<T>> {
        private Callback<ApiResponse<T>> callback;
        private boolean canceled;

        void succeed(T data) {
            ApiResponse<T> body = new ApiResponse<>();
            body.setSuccess(true);
            body.setCode(200);
            body.setData(data);
            callback.onResponse(this, Response.success(body));
        }

        void fail(int status, int code, String message) {
            ResponseBody body = ResponseBody.create(MediaType.get("application/json"),
                    "{\"code\":" + code + ",\"message\":\"" + message + "\"}");
            callback.onResponse(this, Response.error(status, body));
        }

        void disconnect() {
            callback.onFailure(this, new IOException("Offline"));
        }

        @Override public Response<ApiResponse<T>> execute() { throw new UnsupportedOperationException(); }
        @Override public void enqueue(Callback<ApiResponse<T>> callback) { this.callback = callback; }
        @Override public boolean isExecuted() { return callback != null; }
        @Override public void cancel() { canceled = true; }
        @Override public boolean isCanceled() { return canceled; }
        @Override public Call<ApiResponse<T>> clone() { return new PendingCall<>(); }
        @Override public Request request() { throw new UnsupportedOperationException(); }
        @Override public Timeout timeout() { return Timeout.NONE; }
    }
}
