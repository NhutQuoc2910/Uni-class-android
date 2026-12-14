package com.ppquang06.uniclassapp.data.repository;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.MutableLiveData;

import com.ppquang06.uniclassapp.data.api.ApiClient;
import com.ppquang06.uniclassapp.data.api.UserClassApiService;
import com.ppquang06.uniclassapp.data.local.UniClassDatabase;
import com.ppquang06.uniclassapp.utils.SessionManager;
import com.ppquang06.uniclassapp.data.local.dao.AssignmentDao;
import com.ppquang06.uniclassapp.data.local.dao.ClassDao;
import com.ppquang06.uniclassapp.data.local.entity.AssignmentEntity;
import com.ppquang06.uniclassapp.data.local.entity.ClassEntity;
import com.ppquang06.uniclassapp.data.model.ApiResponse;
import com.ppquang06.uniclassapp.data.model.request.AddClassStudentRequest;
import com.ppquang06.uniclassapp.data.model.request.CreateClassScheduleRequest;
import com.ppquang06.uniclassapp.data.model.request.CreateMaterialRequest;
import com.ppquang06.uniclassapp.data.model.request.CreateScheduleExceptionRequest;
import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassGradesResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassMemberItemResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassScheduleItem;
import com.ppquang06.uniclassapp.data.model.response.ClassStatisticsResponse;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.SemesterItem;
import com.ppquang06.uniclassapp.data.model.response.OpenCourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.FileUploadResponse;
import com.ppquang06.uniclassapp.data.model.response.ScheduleExceptionItem;
import com.ppquang06.uniclassapp.ui.common.UiState;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import okhttp3.MultipartBody;
import okhttp3.Request;
import okhttp3.RequestBody;
import okio.Timeout;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Repository encapsulating class management endpoints and offline Room caching
 * via {@link ClassDao} and {@link AssignmentDao}.
 */
public class ClassRepository extends BaseRepository {

    private final UserClassApiService apiService;
    @Nullable
    private final ClassDao classDao;
    @Nullable
    private final AssignmentDao assignmentDao;
    private final Executor executor;
    private final BooleanSupplier currentSession;
    private final ClassCacheVersions cacheVersions;
    private final AtomicLong latestClassListRequest = new AtomicLong();
    private final AtomicLong latestClassDetailRequest = new AtomicLong();
    @Nullable
    private final UniClassDatabase database;

    public ClassRepository(@NonNull Context context) {
        SessionManager manager = SessionManager.getInstance(context);
        SessionManager.AuthSnapshot auth = manager.captureAuth();
        String accountKey = UniClassDatabase.accountKey(auth);
        UniClassDatabase db = UniClassDatabase.getInstance(context, accountKey);
        this.apiService = ApiClient.getScopedUserClassApiService(context, auth);
        this.currentSession = () -> manager.isCurrent(auth);
        this.classDao = db == null ? null : db.classDao();
        this.assignmentDao = db == null ? null : db.assignmentDao();
        this.executor = UniClassDatabase.databaseWriteExecutor;
        this.database = db;
        this.cacheVersions = ClassCacheVersions.forStore(classDao, context.getApplicationContext(), accountKey);
    }

    public ClassRepository(@NonNull UserClassApiService apiService) {
        this(apiService, null, null, Runnable::run);
    }

    public ClassRepository(@NonNull UserClassApiService apiService,
                           @Nullable ClassDao classDao,
                           @NonNull Executor executor) {
        this(apiService, classDao, null, executor);
    }

    public ClassRepository(@NonNull UserClassApiService apiService,
                           @Nullable ClassDao classDao,
                           @Nullable AssignmentDao assignmentDao,
                           @NonNull Executor executor) {
        this(apiService, classDao, assignmentDao, executor, null, () -> true);
    }

    ClassRepository(@NonNull UserClassApiService apiService, @Nullable ClassDao classDao,
                    @Nullable AssignmentDao assignmentDao, @NonNull Executor executor,
                    @Nullable UniClassDatabase database, BooleanSupplier currentSession) {
        this.apiService = apiService;
        this.currentSession = currentSession;
        this.classDao = classDao;
        this.assignmentDao = assignmentDao;
        this.executor = executor != null ? executor : Runnable::run;
        this.database = database;
        this.cacheVersions = ClassCacheVersions.forStore(classDao != null ? classDao : assignmentDao);
    }

    public Call<ApiResponse<List<CourseClassItem>>> getClasses() {
        return getClasses(null);
    }

    public Call<ApiResponse<List<CourseClassItem>>> getClasses(@Nullable String semesterId) {
        return apiService.getClasses(semesterId);
    }

    public Call<ApiResponse<List<SemesterItem>>> getSemesters() {
        return apiService.getSemesters();
    }

    public Call<ApiResponse<List<OpenCourseClassItem>>> getOpenClasses(@Nullable String query,
                                                                     @Nullable String semesterId) {
        return apiService.getOpenClasses(query, semesterId);
    }

    public Call<ApiResponse<CourseClassItem>> enrollClass(@NonNull String classId) {
        Call<ApiResponse<CourseClassItem>> call = apiService.enrollClass(classId);
        return membershipCall(call, classId, result -> {
            ClassEntity item = ClassEntity.fromCourseClassItem(result);
            if (classDao != null && item != null) classDao.insertClass(item);
        });
    }

    public Call<ApiResponse<Void>> leaveClass(@NonNull String classId) {
        String requestId = UUID.randomUUID().toString();
        Call<ApiResponse<Void>> call = apiService.leaveClass(classId, requestId);
        return call == null ? null : new MembershipCall<>(call, classId, ignored -> {
            clearCachedClass(classId);
            if (assignmentDao != null) assignmentDao.clearUnassigned();
        }, requestId);
    }

    private <T> Call<ApiResponse<T>> membershipCall(@Nullable Call<ApiResponse<T>> call, String classId,
                                                    Consumer<T> updateCache) {
        return call == null ? null : new MembershipCall<>(call, classId, updateCache, null);
    }

    private final class MembershipCall<T> implements Call<ApiResponse<T>> {
        private final Call<ApiResponse<T>> delegate;
        private final String classId;
        private final Consumer<T> updateCache;
        @Nullable private final String leaveRequestId;
        private final boolean enrolling;
        private long enrollingVersion;

        MembershipCall(Call<ApiResponse<T>> delegate, String classId, Consumer<T> updateCache,
                       @Nullable String leaveRequestId) {
            this.delegate = delegate;
            this.classId = classId;
            this.updateCache = updateCache;
            this.leaveRequestId = leaveRequestId;
            this.enrolling = leaveRequestId == null;
        }

        private boolean succeeded(Response<ApiResponse<T>> response) {
            return response.isSuccessful() && response.body() != null && response.body().isSuccess();
        }

        private void prepare() throws IOException {
            if (!currentSession.getAsBoolean()) throw new IOException("Phiên đăng nhập đã thay đổi");
            if (leaveRequestId != null) {
                cacheVersions.beginLeave(classId, leaveRequestId);
            } else {
                synchronized (cacheVersions) {
                    if (cacheVersions.hasUnresolvedLeave(classId)) {
                        throw new IOException("Vui lòng làm mới danh sách lớp trước khi ghi danh lại");
                    }
                    enrollingVersion = cacheVersions.snapshot(classId);
                }
            }
        }

        private void settle(@Nullable Response<ApiResponse<T>> response) {
            synchronized (cacheVersions) {
                if (!enrolling) cacheVersions.endLeave(classId);
                if (!currentSession.getAsBoolean()) return;
                if (enrolling && enrollingVersion != cacheVersions.snapshot(classId)) return;
                try {
                    if (response != null && succeeded(response)) {
                        if (enrolling) {
                            // Membership is confirmed by the server even if Room is unavailable.
                            try {
                                cacheVersions.allow(classId);
                            } catch (IOException error) {
                                Log.e("ClassRepository", "Lỗi khi khôi phục lớp học ngoại tuyến", error);
                            }
                        } else {
                            cacheVersions.confirmLeaveApplied(classId);
                        }
                        runCacheTransaction(() -> {
                            if (!currentSession.getAsBoolean()) return;
                            updateCache.accept(response.body().getData());
                            if (!currentSession.getAsBoolean()) throw new CancellationException();
                        });
                    } else if (!enrolling && response != null && response.code() == 400) {
                        // An ordinary policy rejection is definitive. 409 includes cancelled/replayed keys.
                        cacheVersions.allow(classId);
                    }
                } catch (CancellationException ignored) {
                    // Leaving the session rolls back the Room transaction.
                } catch (Exception e) {
                    Log.e("ClassRepository", "Lỗi khi cập nhật cache thành viên lớp học", e);
                } finally {
                    if (!enrolling || response != null && succeeded(response)) {
                        cacheVersions.membershipChanged(classId);
                    }
                }
            }
        }

        @Override
        public void enqueue(Callback<ApiResponse<T>> callback) {
            executor.execute(() -> {
                try {
                    prepare();
                } catch (IOException error) {
                    runOnMain(() -> callback.onFailure(this, error));
                    return;
                }
                delegate.enqueue(new Callback<ApiResponse<T>>() {
                    @Override
                    public void onResponse(Call<ApiResponse<T>> ignored, Response<ApiResponse<T>> response) {
                        executor.execute(() -> {
                            settle(response);
                            runOnMain(() -> {
                                if (!currentSession.getAsBoolean()) return;
                                if (succeeded(response) && enrolling) refreshCachedRoster();
                                callback.onResponse(MembershipCall.this, response);
                            });
                        });
                    }

                    @Override
                    public void onFailure(Call<ApiResponse<T>> ignored, Throwable error) {
                        executor.execute(() -> {
                            settle(null);
                            runOnMain(() -> {
                                if (currentSession.getAsBoolean()) callback.onFailure(MembershipCall.this, error);
                            });
                        });
                    }
                });
            });
        }

        @Override
        public Response<ApiResponse<T>> execute() throws IOException {
            prepare();
            Response<ApiResponse<T>> response;
            try {
                response = delegate.execute();
            } catch (IOException error) {
                settle(null);
                throw error;
            }
            settle(response);
            if (succeeded(response) && enrolling) runOnMain(ClassRepository.this::refreshCachedRoster);
            return response;
        }

        @Override public Call<ApiResponse<T>> clone() {
            return new MembershipCall<>(delegate.clone(), classId, updateCache, leaveRequestId);
        }
        @Override public boolean isExecuted() { return delegate.isExecuted(); }
        @Override public void cancel() { delegate.cancel(); }
        @Override public boolean isCanceled() { return delegate.isCanceled(); }
        @Override public Request request() { return delegate.request(); }
        @Override public Timeout timeout() { return delegate.timeout(); }
    }

    public Call<ApiResponse<ClassDetailResponse>> getClassDetail(String classId) {
        return apiService.getClassDetail(classId);
    }

    public Call<ApiResponse<List<ClassMemberItemResponse>>> getClassMembers(String classId) {
        return apiService.getClassMembers(classId);
    }

    public Call<ApiResponse<Void>> addClassStudent(String classId, AddClassStudentRequest request) {
        return membershipCall(apiService.addClassStudent(classId, request), classId, ignored -> {
            if (classDao == null) return;
            ClassEntity cached = classDao.getClassById(classId);
            if (cached != null) {
                // The server's response has no member count. Wait for the authoritative refresh.
                cached.setEnrolledCount(-1);
                classDao.insertClass(cached);
            }
        });
    }

    public Call<ApiResponse<ClassDetailResponse.MaterialItem>> createMaterial(String classId,
                                                                              CreateMaterialRequest request) {
        return apiService.createMaterial(classId, request);
    }

    public Call<ApiResponse<Void>> deleteMaterial(String classId, String materialId) {
        return apiService.deleteMaterial(classId, materialId);
    }

    public Call<ApiResponse<Void>> deleteAssignment(String classId, String assignmentId) {
        return apiService.deleteAssignment(classId, assignmentId);
    }

    public Call<ApiResponse<ClassStatisticsResponse>> getClassStatistics(String classId) {
        return apiService.getClassStatistics(classId);
    }

    public Call<ApiResponse<ClassGradesResponse>> getClassGrades(String classId) {
        return apiService.getClassGrades(classId);
    }

    public Call<ApiResponse<FileUploadResponse>> uploadFile(MultipartBody.Part file, RequestBody folder) {
        return apiService.uploadFile(file, folder);
    }

    public Call<ApiResponse<List<ClassScheduleItem>>> getClassSchedules(String classId) {
        return apiService.getClassSchedules(classId);
    }

    public Call<ApiResponse<ClassScheduleItem>> createClassSchedule(String classId, CreateClassScheduleRequest request) {
        return apiService.createClassSchedule(classId, request);
    }

    public Call<ApiResponse<ClassScheduleItem>> updateClassSchedule(String classId, String scheduleId, CreateClassScheduleRequest request) {
        return apiService.updateClassSchedule(classId, scheduleId, request);
    }

    public Call<ApiResponse<Void>> deleteClassSchedule(String classId, String scheduleId) {
        return apiService.deleteClassSchedule(classId, scheduleId);
    }

    public Call<ApiResponse<List<ScheduleExceptionItem>>> getClassScheduleExceptions(String classId) {
        return apiService.getClassScheduleExceptions(classId);
    }

    public Call<ApiResponse<ScheduleExceptionItem>> createScheduleException(String classId, CreateScheduleExceptionRequest request) {
        return apiService.createScheduleException(classId, request);
    }

    public Call<ApiResponse<ScheduleExceptionItem>> publishScheduleException(String classId, String exceptionId) {
        return apiService.publishScheduleException(classId, exceptionId);
    }

    public Call<ApiResponse<ScheduleExceptionItem>> revokeScheduleException(String classId, String exceptionId) {
        return apiService.revokeScheduleException(classId, exceptionId);
    }

    /**
     * Fetches the list of classes with offline-first Room caching via {@link ClassDao}.
     * <ul>
     *   <li>Reads cached classes on the background executor to emit {@link UiState#loading(Object)} if non-empty.</li>
     *   <li>On network success: clears and saves fresh classes into {@link ClassDao} and emits {@link UiState#success(Object)}.</li>
     *   <li>On network failure: reads cached classes from {@link ClassDao} and emits {@link UiState#error(String, Throwable, Object)}.</li>
     * </ul>
     */
    public void fetchClassesOfflineFirst(@NonNull MutableLiveData<UiState<List<CourseClassItem>>> liveData,
                                         @Nullable Set<Call<?>> activeCalls) {
        if (!currentSession.getAsBoolean()) return;
        long version = cacheVersions.snapshot(null);
        long request = latestClassListRequest.incrementAndGet();
        BooleanSupplier currentRequest = () -> currentSession.getAsBoolean() && version == cacheVersions.snapshot(null)
                && request == latestClassListRequest.get();
        final List<CourseClassItem> previousData = liveData.getValue() != null ? liveData.getValue().getData() : null;
        dispatchState(liveData, UiState.loading(classDao == null ? previousData : null));

        Runnable retryInvalidated = () -> runOnMain(() -> {
            if (currentSession.getAsBoolean() && request == latestClassListRequest.get()
                    && version != cacheVersions.snapshot(null)) {
                fetchClassesOfflineFirst(liveData, activeCalls);
            }
        });

        final AtomicBoolean networkCompleted = new AtomicBoolean(false);
        if (classDao != null) {
            executor.execute(() -> {
                if (networkCompleted.get() || !currentRequest.getAsBoolean()) {
                    return;
                }
                List<CourseClassItem> cached = getCachedCourseClasses();
                if (!cached.isEmpty() && !networkCompleted.get()) {
                    UiState<List<CourseClassItem>> current = liveData.getValue();
                    if (current == null || current.isLoading()) {
                        dispatchIfCurrent(liveData, UiState.loading(cached), currentRequest);
                    }
                }
            });
        }

        Call<ApiResponse<List<CourseClassItem>>> call = getClasses();
        if (call == null) {
            networkCompleted.set(true);
            emitCachedClassesOnError(liveData, "Không thể tải danh sách lớp học", null, previousData, currentRequest, retryInvalidated, null);
            return;
        }
        if (activeCalls != null) {
            activeCalls.add(call);
        }

        call.enqueue(new Callback<ApiResponse<List<CourseClassItem>>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<List<CourseClassItem>>> c,
                                   @NonNull Response<ApiResponse<List<CourseClassItem>>> response) {
                if (activeCalls != null) {
                    activeCalls.remove(c);
                }
                if (c.isCanceled()) return;
                if (!currentRequest.getAsBoolean()) {
                    retryInvalidated.run();
                    return;
                }
                networkCompleted.set(true);

                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()
                        && response.body().getData() != null) {
                    final List<CourseClassItem> freshClasses = response.body().getData();
                    executor.execute(() -> {
                        long reconciledVersion;
                        synchronized (cacheVersions) {
                            if (c.isCanceled()) return;
                            if (!currentRequest.getAsBoolean()) {
                                retryInvalidated.run();
                                return;
                            }
                            try {
                                runCacheTransaction(() -> replaceCachedClasses(freshClasses));
                                cacheVersions.reconcileRoster(freshClasses);
                            } catch (Exception e) {
                                Log.e("ClassRepository", "Lỗi khi lưu danh sách lớp học vào Room DB", e);
                            }
                            reconciledVersion = cacheVersions.snapshot(null);
                        }
                        runOnMain(() -> {
                            if (c.isCanceled()) return;
                            if (currentSession.getAsBoolean() && request == latestClassListRequest.get()
                                    && reconciledVersion == cacheVersions.snapshot(null)) {
                                dispatchState(liveData, UiState.success(visibleCourses(freshClasses)));
                            } else {
                                retryInvalidated.run();
                            }
                        });
                        recoverPendingLeaves(() -> {
                            if (request == latestClassListRequest.get() && !c.isCanceled()) {
                                fetchClassesOfflineFirst(liveData, activeCalls);
                            } else {
                                refreshCachedRoster();
                            }
                        });
                    });
                } else {
                    String errorMessage = extractErrorMessage(response, "Không thể tải danh sách lớp học");
                    emitCachedClassesOnError(liveData, errorMessage, null, previousData, currentRequest, retryInvalidated, c);
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<List<CourseClassItem>>> c, @NonNull Throwable t) {
                if (activeCalls != null) {
                    activeCalls.remove(c);
                }
                if (c.isCanceled()) return;
                if (!currentRequest.getAsBoolean()) {
                    retryInvalidated.run();
                    return;
                }
                networkCompleted.set(true);

                String errorMessage = (t.getMessage() != null && !t.getMessage().trim().isEmpty())
                        ? t.getMessage()
                        : "Lỗi kết nối máy chủ";
                emitCachedClassesOnError(liveData, errorMessage, t, previousData, currentRequest, retryInvalidated, c);
            }
        });
    }

    private void refreshCachedRoster() {
        if (classDao != null && currentSession.getAsBoolean()) {
            new ClassRepository(apiService, classDao, assignmentDao, executor, database, currentSession)
                    .fetchClassesOfflineFirst(new MutableLiveData<>(), null);
        }
    }

    private void recoverPendingLeaves(Runnable reloadRoster) {
        if (!currentSession.getAsBoolean()) return;
        cacheVersions.startLeaveRecovery().forEach((classId, requestId) -> {
            Call<ApiResponse<String>> resolution = apiService.cancelLeaveRequest(requestId);
            if (resolution == null) {
                cacheVersions.finishLeaveRecovery(classId, requestId, null);
                return;
            }
            resolution.enqueue(new Callback<ApiResponse<String>>() {
                @Override
                public void onResponse(@NonNull Call<ApiResponse<String>> call,
                                       @NonNull Response<ApiResponse<String>> response) {
                    ApiResponse<String> body = response.body();
                    String outcome = currentSession.getAsBoolean() && response.isSuccessful()
                            && body != null && body.isSuccess() ? body.getData() : null;
                    executor.execute(() -> {
                        if (cacheVersions.finishLeaveRecovery(classId, requestId,
                                currentSession.getAsBoolean() ? outcome : null)) {
                            // Only a roster dispatched after the server settles this request may restore the class.
                            runOnMain(reloadRoster);
                        }
                    });
                }

                @Override
                public void onFailure(@NonNull Call<ApiResponse<String>> call, @NonNull Throwable failure) {
                    executor.execute(() -> cacheVersions.finishLeaveRecovery(classId, requestId, null));
                }
            });
        });
    }

    /**
     * Fetches class detail with offline-first Room caching via {@link ClassDao} and {@link AssignmentDao}.
     * <ul>
     *   <li>On network success: caches assignments into {@link AssignmentDao} and updates the class record in {@link ClassDao}, then emits {@link UiState#success(Object)}.</li>
     *   <li>On network failure: reconstructs a fallback {@link ClassDetailResponse} from {@link ClassDao} and {@link AssignmentDao} if cached data is found, and emits {@link UiState#error(String, Throwable, Object)}.</li>
     * </ul>
     */
    public void fetchClassDetailOfflineFirst(@NonNull String classId,
                                             @NonNull MutableLiveData<UiState<ClassDetailResponse>> liveData,
                                             @Nullable Set<Call<?>> activeCalls) {
        if (!currentSession.getAsBoolean()) return;
        long version = cacheVersions.snapshot(classId);
        long request = latestClassDetailRequest.incrementAndGet();
        BooleanSupplier currentRequest = () -> currentSession.getAsBoolean() && version == cacheVersions.snapshot(classId)
                && request == latestClassDetailRequest.get();
        ClassDetailResponse available = liveData.getValue() == null ? null : liveData.getValue().getData();
        final ClassDetailResponse previousData = available != null && classId.equals(available.getId())
                && !cacheVersions.excludes(classId) ? available : null;
        dispatchState(liveData, UiState.loading(previousData));

        Runnable finishInvalidated = () -> runOnMain(() -> {
            if (currentSession.getAsBoolean() && request == latestClassDetailRequest.get()
                    && version != cacheVersions.snapshot(classId)) {
                if (cacheVersions.excludes(classId)) {
                    dispatchState(liveData, UiState.error("Không thể tải lớp học", 403, null));
                } else {
                    fetchClassDetailOfflineFirst(classId, liveData, activeCalls);
                }
            }
        });

        final AtomicBoolean networkCompleted = new AtomicBoolean(false);
        if (previousData == null && (classDao != null || assignmentDao != null)) {
            executor.execute(() -> {
                if (networkCompleted.get() || !currentRequest.getAsBoolean()) {
                    return;
                }
                ClassDetailResponse cachedDetail = buildCachedClassDetail(classId);
                if (cachedDetail != null && !networkCompleted.get() && currentRequest.getAsBoolean()) {
                    UiState<ClassDetailResponse> current = liveData.getValue();
                    if (current == null || current.isLoading()) {
                        dispatchIfCurrent(liveData, UiState.loading(cachedDetail), currentRequest);
                    }
                }
            });
        }

        Call<ApiResponse<ClassDetailResponse>> call = apiService.getClassDetail(classId);
        if (call == null) {
            networkCompleted.set(true);
            emitCachedClassDetailOnError(classId, liveData, "Không thể tải thông tin lớp học", null,
                    previousData, currentRequest, finishInvalidated);
            return;
        }
        if (activeCalls != null) {
            activeCalls.add(call);
        }

        call.enqueue(new Callback<ApiResponse<ClassDetailResponse>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<ClassDetailResponse>> c,
                                   @NonNull Response<ApiResponse<ClassDetailResponse>> response) {
                if (activeCalls != null) {
                    activeCalls.remove(c);
                }
                if (c.isCanceled()) return;
                if (!currentRequest.getAsBoolean()) {
                    finishInvalidated.run();
                    return;
                }
                networkCompleted.set(true);

                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()
                        && response.body().getData() != null) {
                    final ClassDetailResponse detail = response.body().getData();
                    executor.execute(() -> {
                        synchronized (cacheVersions) {
                            if (c.isCanceled()) return;
                            if (!currentRequest.getAsBoolean()) {
                                finishInvalidated.run();
                                return;
                            }
                            if (!cacheVersions.excludes(classId)) cacheClassDetail(classId, detail);
                        }
                        runOnMain(() -> {
                            if (c.isCanceled()) return;
                            if (currentRequest.getAsBoolean()) {
                                dispatchState(liveData, UiState.success(detail));
                            } else {
                                finishInvalidated.run();
                            }
                        });
                    });
                } else {
                    String errorMessage = extractErrorMessage(response, "Không thể tải thông tin lớp học");
                    int status = response.code();
                    if (status == 403 || status == 404) {
                        executor.execute(() -> {
                            final long deniedVersion;
                            synchronized (cacheVersions) {
                                if (!currentRequest.getAsBoolean()) {
                                    finishInvalidated.run();
                                    return;
                                }
                                try {
                                    runCacheTransaction(() -> clearCachedClass(classId));
                                } catch (Exception e) {
                                    Log.e("ClassRepository", "Lỗi khi xóa cache lớp học", e);
                                }
                                if (!cacheVersions.pruneUnavailableClass(classId)) {
                                    Log.w("ClassRepository", "Không thể lưu trang chủ sau khi thu hồi quyền lớp");
                                }
                                deniedVersion = cacheVersions.snapshot(classId);
                            }
                            runOnMain(() -> {
                                if (c.isCanceled() || !currentSession.getAsBoolean()
                                        || request != latestClassDetailRequest.get()) return;
                                if (deniedVersion == cacheVersions.snapshot(classId)) {
                                    dispatchState(liveData, UiState.error(errorMessage, status, null));
                                } else {
                                    finishInvalidated.run();
                                }
                            });
                        });
                    } else {
                        emitCachedClassDetailOnError(classId, liveData, errorMessage, null,
                                previousData, currentRequest, finishInvalidated);
                    }
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<ClassDetailResponse>> c, @NonNull Throwable t) {
                if (activeCalls != null) {
                    activeCalls.remove(c);
                }
                if (c.isCanceled()) return;
                if (!currentRequest.getAsBoolean()) {
                    finishInvalidated.run();
                    return;
                }
                networkCompleted.set(true);

                String errorMessage = (t.getMessage() != null && !t.getMessage().trim().isEmpty())
                        ? t.getMessage()
                        : "Lỗi kết nối máy chủ";
                emitCachedClassDetailOnError(classId, liveData, errorMessage, t,
                        previousData, currentRequest, finishInvalidated);
            }
        });
    }

    private void cacheClassDetail(String classId, ClassDetailResponse detail) {
        String effectiveClassId = (detail.getId() != null && !detail.getId().isEmpty())
                ? detail.getId()
                : classId;

        if (classDao != null && effectiveClassId != null) {
            try {
                ClassEntity existing = classDao.getClassById(effectiveClassId);
                ClassEntity classEntity = new ClassEntity();
                classEntity.setId(effectiveClassId);
                classEntity.setCode(detail.getCode() != null ? detail.getCode()
                        : (existing != null ? existing.getCode() : null));
                classEntity.setName(detail.getName() != null ? detail.getName()
                        : (existing != null ? existing.getName() : null));
                classEntity.setSemester(detail.getSemester() != null ? detail.getSemester()
                        : (existing != null ? existing.getSemester() : null));
                classEntity.setRoom(detail.getRoom() != null ? detail.getRoom()
                        : (existing != null ? existing.getRoom() : null));
                classEntity.setLecturerName(detail.getLecturerName() != null ? detail.getLecturerName()
                        : (existing != null ? existing.getLecturerName() : null));
                classEntity.setInviteCode(detail.getInviteCode() != null ? detail.getInviteCode()
                        : (existing != null ? existing.getInviteCode() : null));
                classEntity.setStatus(detail.getStatus() != null ? detail.getStatus()
                        : (existing != null ? existing.getStatus() : "ACTIVE"));
                classEntity.setProgress(existing != null ? existing.getProgress()
                        : detail.getAttendanceRate());
                classEntity.setAttendanceSummary(detail.getAttendanceSummary());
                classEntity.setEnrolledCount(detail.getEnrolledCount());
                classEntity.setUpdatedAt(System.currentTimeMillis());
                classDao.insertClass(classEntity);
            } catch (Exception e) {
                Log.e("ClassRepository", "Lỗi khi lưu chi tiết lớp học vào Room DB (classId=" + effectiveClassId + ")", e);
            }
        }

        if (assignmentDao != null && effectiveClassId != null) {
            try {
                assignmentDao.clearByClass(effectiveClassId);
                List<ClassDetailResponse.ClassAssignmentItem> items = detail.getAssignments();
                if (items != null && !items.isEmpty()) {
                    List<AssignmentEntity> assignmentEntities = new ArrayList<>();
                    for (ClassDetailResponse.ClassAssignmentItem item : items) {
                        AssignmentEntity entity = AssignmentEntity.fromClassAssignmentItem(
                                effectiveClassId,
                                detail.getName(),
                                item
                        );
                        if (entity != null) {
                            assignmentEntities.add(entity);
                        }
                    }
                    if (!assignmentEntities.isEmpty()) {
                        assignmentDao.insertAssignments(assignmentEntities);
                    }
                }
            } catch (Exception e) {
                Log.e("ClassRepository", "Lỗi khi lưu danh sách bài tập vào Room DB (classId=" + effectiveClassId + ")", e);
            }
        }

    }

    private void clearCachedClass(String classId) {
        if (assignmentDao != null) assignmentDao.clearByClass(classId);
        if (classDao != null) classDao.deleteClass(classId);
    }

    private <T> void dispatchIfCurrent(MutableLiveData<UiState<T>> liveData, UiState<T> state,
                                       BooleanSupplier currentRequest) {
        runOnMain(() -> {
            if (currentRequest.getAsBoolean()) dispatchState(liveData, state);
        });
    }

    private void runCacheTransaction(@NonNull Runnable operation) {
        if (database != null) {
            database.runInTransaction(operation);
        } else {
            operation.run();
        }
    }

    private void replaceCachedClasses(@NonNull List<CourseClassItem> classes) {
        List<ClassEntity> entities = new ArrayList<>();
        List<String> classIds = new ArrayList<>();
        for (CourseClassItem item : classes) {
            ClassEntity entity = ClassEntity.fromCourseClassItem(item);
            if (entity != null) {
                entities.add(entity);
                classIds.add(entity.getId());
            }
        }
        if (assignmentDao != null) {
            if (classIds.isEmpty()) {
                assignmentDao.clearAll();
            } else {
                assignmentDao.clearMissingClasses(classIds);
            }
        }
        if (classDao != null) {
            classDao.clearClasses();
            if (!entities.isEmpty()) {
                classDao.insertClasses(entities);
            }
        }
    }

    private void emitCachedClassesOnError(@NonNull MutableLiveData<UiState<List<CourseClassItem>>> liveData,
                                          @NonNull String errorMessage,
                                          @Nullable Throwable t,
                                          @Nullable List<CourseClassItem> previousData,
                                          BooleanSupplier currentRequest, Runnable retryInvalidated,
                                          @Nullable Call<?> call) {
        executor.execute(() -> {
            List<CourseClassItem> fallback = classDao != null ? getCachedCourseClasses() : previousData;
            runOnMain(() -> {
                if (call != null && call.isCanceled()) return;
                if (currentRequest.getAsBoolean()) {
                    dispatchState(liveData, UiState.error(errorMessage, t, fallback == null ? null : visibleCourses(fallback)));
                } else {
                    retryInvalidated.run();
                }
            });
        });
    }

    private void emitCachedClassDetailOnError(@NonNull String classId,
                                              @NonNull MutableLiveData<UiState<ClassDetailResponse>> liveData,
                                              @NonNull String errorMessage,
                                              @Nullable Throwable t,
                                              @Nullable ClassDetailResponse previousData,
                                              BooleanSupplier currentRequest, Runnable finishInvalidated) {
        executor.execute(() -> {
            if (!currentRequest.getAsBoolean()) {
                finishInvalidated.run();
                return;
            }
            ClassDetailResponse fallbackDetail = buildCachedClassDetail(classId);
            if (fallbackDetail == null && classDao == null && assignmentDao == null) {
                fallbackDetail = previousData;
            } else if (fallbackDetail != null && previousData != null) {
                fallbackDetail.setAttendanceRecords(previousData.getAttendanceRecords());
            }
            UiState<ClassDetailResponse> fallback = UiState.error(errorMessage, t, fallbackDetail);
            runOnMain(() -> {
                if (currentRequest.getAsBoolean()) dispatchState(liveData, fallback);
                else finishInvalidated.run();
            });
        });
    }

    @Nullable
    private ClassDetailResponse buildCachedClassDetail(@NonNull String classId) {
        if (cacheVersions.excludes(classId)) return null;
        ClassEntity cachedClass = null;
        if (classDao != null) {
            try {
                cachedClass = classDao.getClassById(classId);
            } catch (Exception e) {
                Log.e("ClassRepository", "Lỗi khi đọc cache chi tiết lớp học từ Room DB (classId=" + classId + ")", e);
            }
        }

        List<AssignmentEntity> cachedAssignments = null;
        if (assignmentDao != null) {
            try {
                cachedAssignments = assignmentDao.getAssignmentsByClass(classId);
            } catch (Exception e) {
                Log.e("ClassRepository", "Lỗi khi đọc cache danh sách bài tập từ Room DB (classId=" + classId + ")", e);
            }
        }

        boolean hasAssignments = cachedAssignments != null && !cachedAssignments.isEmpty();
        if (cachedClass != null || hasAssignments) {
            ClassDetailResponse fallbackDetail = new ClassDetailResponse();
            fallbackDetail.setId(classId);
            if (cachedClass != null) {
                fallbackDetail.setId(cachedClass.getId());
                fallbackDetail.setCode(cachedClass.getCode());
                fallbackDetail.setName(cachedClass.getName());
                fallbackDetail.setSemester(cachedClass.getSemester());
                fallbackDetail.setRoom(cachedClass.getRoom());
                fallbackDetail.setLecturerName(cachedClass.getLecturerName());
                fallbackDetail.setInviteCode(cachedClass.getInviteCode());
                fallbackDetail.setStatus(cachedClass.getStatus());
                fallbackDetail.setEnrolledCount(cachedClass.getEnrolledCount());
                fallbackDetail.setAttendanceRate(cachedClass.getProgress());
                fallbackDetail.setAttendanceSummary(cachedClass.getAttendanceSummary());
            }
            if (hasAssignments) {
                List<ClassDetailResponse.ClassAssignmentItem> items = new ArrayList<>();
                for (AssignmentEntity entity : cachedAssignments) {
                    if (entity != null) {
                        items.add(entity.toClassAssignmentItem());
                        if (fallbackDetail.getName() == null && entity.getClassName() != null) {
                            fallbackDetail.setName(entity.getClassName());
                        }
                    }
                }
                fallbackDetail.setAssignments(items);
            }
            return fallbackDetail;
        }
        return null;
    }

    private List<CourseClassItem> visibleCourses(List<CourseClassItem> courses) {
        List<CourseClassItem> visible = new ArrayList<>();
        for (CourseClassItem course : courses) {
            if (course != null && !cacheVersions.excludes(course.getId())) visible.add(course);
        }
        return visible;
    }

    @NonNull
    private List<CourseClassItem> getCachedCourseClasses() {
        List<CourseClassItem> result = new ArrayList<>();
        if (classDao != null) {
            try {
                List<ClassEntity> entities = classDao.getAllClasses();
                if (entities != null) {
                    for (ClassEntity entity : entities) {
                        if (entity != null && !cacheVersions.excludes(entity.getId())) {
                            result.add(entity.toCourseClassItem());
                        }
                    }
                }
            } catch (Exception e) {
                Log.e("ClassRepository", "Lỗi khi đọc danh sách lớp học từ cache Room DB", e);
            }
        }
        return result;
    }

}
