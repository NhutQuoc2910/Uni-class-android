package com.ppquang06.uniclassapp.data.repository;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.MutableLiveData;

import com.ppquang06.uniclassapp.data.api.ApiClient;
import com.ppquang06.uniclassapp.data.api.UserClassApiService;
import com.ppquang06.uniclassapp.data.local.UniClassDatabase;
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
    private final ClassCacheVersions cacheVersions;
    private final AtomicLong latestClassListRequest = new AtomicLong();
    private final AtomicLong latestClassDetailRequest = new AtomicLong();
    @Nullable
    private final UniClassDatabase database;

    public ClassRepository(@NonNull Context context) {
        UniClassDatabase db = UniClassDatabase.getInstance(context);
        this.apiService = ApiClient.getUserClassApiService(context);
        this.classDao = db.classDao();
        this.assignmentDao = db.assignmentDao();
        this.executor = UniClassDatabase.databaseWriteExecutor;
        this.database = db;
        this.cacheVersions = ClassCacheVersions.forStore(classDao);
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
        this(apiService, classDao, assignmentDao, executor, null);
    }

    ClassRepository(@NonNull UserClassApiService apiService, @Nullable ClassDao classDao,
                    @Nullable AssignmentDao assignmentDao, @NonNull Executor executor,
                    @Nullable UniClassDatabase database) {
        this.apiService = apiService;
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
        }, true);
    }

    public Call<ApiResponse<Void>> leaveClass(@NonNull String classId) {
        return membershipCall(apiService.leaveClass(classId), classId, ignored -> {
            clearCachedClass(classId);
            if (assignmentDao != null) assignmentDao.clearUnassigned();
        }, false);
    }

    private <T> Call<ApiResponse<T>> membershipCall(@Nullable Call<ApiResponse<T>> call, String classId,
                                                    Consumer<T> updateCache, boolean refreshClasses) {
        return call == null ? null : new MembershipCall<>(call, classId, updateCache, refreshClasses);
    }

    private final class MembershipCall<T> implements Call<ApiResponse<T>> {
        private final Call<ApiResponse<T>> delegate;
        private final String classId;
        private final Consumer<T> updateCache;
        private final boolean refreshClasses;

        MembershipCall(Call<ApiResponse<T>> delegate, String classId, Consumer<T> updateCache, boolean refreshClasses) {
            this.delegate = delegate;
            this.classId = classId;
            this.updateCache = updateCache;
            this.refreshClasses = refreshClasses;
        }

        private boolean succeeded(Response<ApiResponse<T>> response) {
            return response.isSuccessful() && response.body() != null && response.body().isSuccess();
        }

        private void cacheSuccess(T result) {
            synchronized (cacheVersions) {
                cacheVersions.membershipChanged(classId);
                try {
                    runCacheTransaction(() -> updateCache.accept(result));
                } catch (Exception e) {
                    Log.e("ClassRepository", "Lỗi khi cập nhật cache thành viên lớp học", e);
                }
            }
        }

        private void refreshList() {
            if (refreshClasses && classDao != null) {
                fetchClassesOfflineFirst(new MutableLiveData<>(), null);
            }
        }

        @Override
        public void enqueue(Callback<ApiResponse<T>> callback) {
            delegate.enqueue(new Callback<ApiResponse<T>>() {
                @Override
                public void onResponse(Call<ApiResponse<T>> ignored, Response<ApiResponse<T>> response) {
                    if (!succeeded(response)) {
                        callback.onResponse(MembershipCall.this, response);
                        return;
                    }
                    executor.execute(() -> {
                        cacheSuccess(response.body().getData());
                        runOnMain(() -> {
                            refreshList();
                            callback.onResponse(MembershipCall.this, response);
                        });
                    });
                }

                @Override
                public void onFailure(Call<ApiResponse<T>> ignored, Throwable error) {
                    callback.onFailure(MembershipCall.this, error);
                }
            });
        }

        @Override
        public Response<ApiResponse<T>> execute() throws IOException {
            Response<ApiResponse<T>> response = delegate.execute();
            if (succeeded(response)) {
                cacheSuccess(response.body().getData());
                runOnMain(this::refreshList);
            }
            return response;
        }

        @Override public Call<ApiResponse<T>> clone() {
            return new MembershipCall<>(delegate.clone(), classId, updateCache, refreshClasses);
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
        return apiService.addClassStudent(classId, request);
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
        long version = cacheVersions.snapshot(null);
        long request = latestClassListRequest.incrementAndGet();
        BooleanSupplier currentRequest = () -> version == cacheVersions.snapshot(null)
                && request == latestClassListRequest.get();
        final List<CourseClassItem> previousData = liveData.getValue() != null ? liveData.getValue().getData() : null;
        dispatchState(liveData, UiState.loading(classDao == null ? previousData : null));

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
            emitCachedClassesOnError(liveData, "Không thể tải danh sách lớp học", null, previousData, currentRequest);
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
                if (c.isCanceled() || !currentRequest.getAsBoolean()) {
                    return;
                }
                networkCompleted.set(true);

                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()
                        && response.body().getData() != null) {
                    final List<CourseClassItem> freshClasses = response.body().getData();
                    executor.execute(() -> {
                        synchronized (cacheVersions) {
                            if (c.isCanceled() || !currentRequest.getAsBoolean()) return;
                            try {
                                runCacheTransaction(() -> replaceCachedClasses(freshClasses));
                            } catch (Exception e) {
                                Log.e("ClassRepository", "Lỗi khi lưu danh sách lớp học vào Room DB", e);
                            }
                        }
                        if (!c.isCanceled()) dispatchIfCurrent(liveData, UiState.success(freshClasses), currentRequest);
                    });
                } else {
                    String errorMessage = extractErrorMessage(response, "Không thể tải danh sách lớp học");
                    emitCachedClassesOnError(liveData, errorMessage, null, previousData, currentRequest);
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<List<CourseClassItem>>> c, @NonNull Throwable t) {
                if (activeCalls != null) {
                    activeCalls.remove(c);
                }
                if (c.isCanceled() || !currentRequest.getAsBoolean()) {
                    return;
                }
                networkCompleted.set(true);

                String errorMessage = (t.getMessage() != null && !t.getMessage().trim().isEmpty())
                        ? t.getMessage()
                        : "Lỗi kết nối máy chủ";
                emitCachedClassesOnError(liveData, errorMessage, t, previousData, currentRequest);
            }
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
        long version = cacheVersions.snapshot(classId);
        long request = latestClassDetailRequest.incrementAndGet();
        BooleanSupplier currentRequest = () -> version == cacheVersions.snapshot(classId)
                && request == latestClassDetailRequest.get();
        final ClassDetailResponse previousData = liveData.getValue() != null ? liveData.getValue().getData() : null;
        dispatchState(liveData, UiState.loading(previousData));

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
            emitCachedClassDetailOnError(classId, liveData, "Không thể tải thông tin lớp học", null, previousData, currentRequest);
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
                if (c.isCanceled() || !currentRequest.getAsBoolean()) {
                    return;
                }
                networkCompleted.set(true);

                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()
                        && response.body().getData() != null) {
                    final ClassDetailResponse detail = response.body().getData();
                    executor.execute(() -> {
                        synchronized (cacheVersions) {
                            if (c.isCanceled() || !currentRequest.getAsBoolean()) {
                                return;
                            }
                            cacheClassDetail(classId, detail);
                        }
                        if (!c.isCanceled() && currentRequest.getAsBoolean()) {
                            dispatchIfCurrent(liveData, UiState.success(detail), currentRequest);
                        }
                    });
                } else {
                    String errorMessage = extractErrorMessage(response, "Không thể tải thông tin lớp học");
                    int status = response.code();
                    if (status == 403 || status == 404) {
                        executor.execute(() -> {
                            synchronized (cacheVersions) {
                                if (!currentRequest.getAsBoolean()) return;
                                try {
                                    runCacheTransaction(() -> clearCachedClass(classId));
                                } catch (Exception e) {
                                    Log.e("ClassRepository", "Lỗi khi xóa cache lớp học", e);
                                }
                            }
                            dispatchIfCurrent(liveData, UiState.error(errorMessage, status, null), currentRequest);
                        });
                    } else {
                        emitCachedClassDetailOnError(classId, liveData, errorMessage, null, previousData, currentRequest);
                    }
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<ClassDetailResponse>> c, @NonNull Throwable t) {
                if (activeCalls != null) {
                    activeCalls.remove(c);
                }
                if (c.isCanceled() || !currentRequest.getAsBoolean()) {
                    return;
                }
                networkCompleted.set(true);

                String errorMessage = (t.getMessage() != null && !t.getMessage().trim().isEmpty())
                        ? t.getMessage()
                        : "Lỗi kết nối máy chủ";
                emitCachedClassDetailOnError(classId, liveData, errorMessage, t, previousData, currentRequest);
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
                                          BooleanSupplier currentRequest) {
        executor.execute(() -> {
            List<CourseClassItem> fallback = classDao != null ? getCachedCourseClasses() : previousData;
            dispatchIfCurrent(liveData, UiState.error(errorMessage, t, fallback), currentRequest);
        });
    }

    private void emitCachedClassDetailOnError(@NonNull String classId,
                                              @NonNull MutableLiveData<UiState<ClassDetailResponse>> liveData,
                                              @NonNull String errorMessage,
                                              @Nullable Throwable t,
                                              @Nullable ClassDetailResponse previousData,
                                              BooleanSupplier currentRequest) {
        executor.execute(() -> {
            if (!currentRequest.getAsBoolean()) {
                return;
            }
            ClassDetailResponse fallbackDetail = buildCachedClassDetail(classId);
            if (fallbackDetail == null && classDao == null && assignmentDao == null) {
                fallbackDetail = previousData;
            }
            dispatchIfCurrent(liveData, UiState.error(errorMessage, t, fallbackDetail), currentRequest);
        });
    }

    @Nullable
    private ClassDetailResponse buildCachedClassDetail(@NonNull String classId) {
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

    @NonNull
    private List<CourseClassItem> getCachedCourseClasses() {
        List<CourseClassItem> result = new ArrayList<>();
        if (classDao != null) {
            try {
                List<ClassEntity> entities = classDao.getAllClasses();
                if (entities != null) {
                    for (ClassEntity entity : entities) {
                        if (entity != null) {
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
