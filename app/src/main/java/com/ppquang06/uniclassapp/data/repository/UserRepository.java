package com.ppquang06.uniclassapp.data.repository;

import android.content.Context;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.MutableLiveData;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.ppquang06.uniclassapp.data.api.ApiClient;
import com.ppquang06.uniclassapp.data.api.UserClassApiService;
import com.ppquang06.uniclassapp.data.local.UniClassDatabase;
import com.ppquang06.uniclassapp.data.local.dao.AssignmentDao;
import com.ppquang06.uniclassapp.data.local.dao.ClassDao;
import com.ppquang06.uniclassapp.data.local.entity.AssignmentEntity;
import com.ppquang06.uniclassapp.data.local.entity.ClassEntity;
import com.ppquang06.uniclassapp.data.model.ApiResponse;
import com.ppquang06.uniclassapp.data.model.request.ChangePasswordRequest;
import com.ppquang06.uniclassapp.data.model.request.UpdateProfileRequest;
import com.ppquang06.uniclassapp.data.model.response.AssignmentItem;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.FileUploadResponse;
import com.ppquang06.uniclassapp.data.model.response.HomeSummaryResponse;
import com.ppquang06.uniclassapp.data.model.response.NotificationItemResponse;
import com.ppquang06.uniclassapp.data.model.response.SemesterScheduleResponse;
import com.ppquang06.uniclassapp.data.model.response.TodayScheduleItem;
import com.ppquang06.uniclassapp.data.model.response.UserResponse;
import com.ppquang06.uniclassapp.ui.common.UiState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Repository encapsulating user profile, home summary (with offline Room caching),
 * notifications, and file uploads.
 */
public class UserRepository extends BaseRepository {

    private final UserClassApiService apiService;
    @Nullable
    private final ClassDao classDao;
    @Nullable
    private final AssignmentDao assignmentDao;
    private final Executor executor;
    private final ClassCacheVersions cacheVersions;
    private long lastHomeVersion;
    @Nullable
    private final UniClassDatabase database;

    public UserRepository(@NonNull Context context) {
        UniClassDatabase db = UniClassDatabase.getInstance(context);
        this.apiService = ApiClient.getUserClassApiService(context);
        this.classDao = db.classDao();
        this.assignmentDao = db.assignmentDao();
        this.executor = UniClassDatabase.databaseWriteExecutor;
        this.database = db;
        this.cacheVersions = ClassCacheVersions.forStore(classDao);
    }

    public UserRepository(@NonNull UserClassApiService apiService) {
        this(apiService, null, null, Runnable::run);
    }

    public UserRepository(@NonNull UserClassApiService apiService,
                          @Nullable ClassDao classDao,
                          @Nullable AssignmentDao assignmentDao,
                          @NonNull Executor executor) {
        this.apiService = apiService;
        this.classDao = classDao;
        this.assignmentDao = assignmentDao;
        this.executor = executor != null ? executor : Runnable::run;
        this.database = null;
        this.cacheVersions = ClassCacheVersions.forStore(classDao != null ? classDao : assignmentDao);
    }

    public Call<ApiResponse<UserResponse>> getCurrentUser() {
        return apiService.getCurrentUser();
    }

    public Call<ApiResponse<UserResponse>> updateCurrentUser(UpdateProfileRequest request) {
        return apiService.updateCurrentUser(request);
    }

    public Call<ApiResponse<Void>> changePassword(ChangePasswordRequest request) {
        return apiService.changePassword(request);
    }

    public Call<ApiResponse<HomeSummaryResponse>> getHomeSummary() {
        return apiService.getHomeSummary();
    }

    public Call<ApiResponse<List<AssignmentItem>>> getGradingAssignments() {
        return apiService.getGradingAssignments();
    }

    public Call<ApiResponse<List<AssignmentItem>>> getUpcomingAssignments() {
        return apiService.getUpcomingAssignments();
    }

    public Call<ApiResponse<List<TodayScheduleItem>>> getTodaySchedule() {
        return apiService.getTodaySchedule();
    }

    public Call<ApiResponse<SemesterScheduleResponse>> getSemesterSchedule() {
        return apiService.getSemesterSchedule();
    }

    public Call<ApiResponse<List<NotificationItemResponse>>> getNotifications() {
        return apiService.getNotifications();
    }

    public Call<ApiResponse<FileUploadResponse>> uploadFile(MultipartBody.Part file, RequestBody folder) {
        return apiService.uploadFile(file, folder);
    }

    /**
     * Fetches home summary with offline-first caching into {@link ClassDao} and {@link AssignmentDao}.
     * On network success: persists courses and dueSoonAssignments, then emits {@link UiState#success(Object)}.
     * On network failure: builds a fallback {@link HomeSummaryResponse} from Room cache if available
     * and emits {@link UiState#error(String, Throwable, Object)}.
     */
    public void fetchHomeSummaryOfflineFirst(@NonNull MutableLiveData<UiState<HomeSummaryResponse>> liveData,
                                             @Nullable Set<Call<?>> activeCalls) {
        long version = cacheVersions.snapshot(null);
        boolean membershipChanged = version != lastHomeVersion;
        lastHomeVersion = version;
        final HomeSummaryResponse previousData = membershipChanged || liveData.getValue() == null
                ? null : liveData.getValue().getData();
        dispatchState(liveData, UiState.loading(membershipChanged ? new HomeSummaryResponse() : previousData));

        final AtomicBoolean networkCompleted = new AtomicBoolean(false);
        if (previousData == null && (classDao != null || assignmentDao != null)) {
            executor.execute(() -> {
                if (networkCompleted.get() || version != cacheVersions.snapshot(null)) {
                    return;
                }
                HomeSummaryResponse cached = buildCachedHomeSummary();
                if (cached != null && !networkCompleted.get()) {
                    UiState<HomeSummaryResponse> current = liveData.getValue();
                    if (current == null || current.isLoading()) {
                        dispatchHomeIfCurrent(liveData, UiState.loading(cached), version);
                    }
                }
            });
        }

        Call<ApiResponse<HomeSummaryResponse>> call = apiService.getHomeSummary();
        if (call == null) {
            networkCompleted.set(true);
            emitFallbackHomeSummaryOnError(liveData, "Không thể tải dữ liệu trang chủ", null, previousData, version);
            return;
        }
        if (activeCalls != null) {
            activeCalls.add(call);
        }

        call.enqueue(new Callback<ApiResponse<HomeSummaryResponse>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<HomeSummaryResponse>> c,
                                   @NonNull Response<ApiResponse<HomeSummaryResponse>> response) {
                if (activeCalls != null) {
                    activeCalls.remove(c);
                }
                if (c.isCanceled() || version != cacheVersions.snapshot(null)) {
                    return;
                }
                networkCompleted.set(true);

                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()
                        && response.body().getData() != null) {
                    final HomeSummaryResponse data = response.body().getData();
                    executor.execute(() -> {
                        synchronized (cacheVersions) {
                            if (c.isCanceled() || version != cacheVersions.snapshot(null)) return;
                            try {
                                boolean needsClassSync = hasMissingActiveCourses(data);
                                if (database != null) {
                                    database.runInTransaction(() -> cacheHomeSummary(data));
                                } else {
                                    cacheHomeSummary(data);
                                }
                                if (needsClassSync) {
                                    runOnMain(() -> {
                                        if (version == cacheVersions.snapshot(null)) {
                                            new ClassRepository(apiService, classDao, assignmentDao, executor, database)
                                                    .fetchClassesOfflineFirst(new MutableLiveData<>(), null);
                                        }
                                    });
                                }
                            } catch (Exception e) {
                                Log.e("HomeRepository", "Lỗi khi lưu dữ liệu trang chủ vào Room DB", e);
                            }
                        }
                        if (!c.isCanceled()) dispatchHomeIfCurrent(liveData, UiState.success(data), version);
                    });
                } else {
                    String errorMessage = extractErrorMessage(response, "Không thể tải dữ liệu trang chủ");
                    emitFallbackHomeSummaryOnError(liveData, errorMessage, null, previousData, version);
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<HomeSummaryResponse>> c, @NonNull Throwable t) {
                if (activeCalls != null) {
                    activeCalls.remove(c);
                }
                if (c.isCanceled() || version != cacheVersions.snapshot(null)) {
                    return;
                }
                networkCompleted.set(true);

                String errorMessage = (t.getMessage() != null && !t.getMessage().trim().isEmpty())
                        ? t.getMessage()
                        : "Lỗi kết nối máy chủ";
                emitFallbackHomeSummaryOnError(liveData, errorMessage, t, previousData, version);
            }
        });
    }

    private void dispatchHomeIfCurrent(MutableLiveData<UiState<HomeSummaryResponse>> liveData,
                                       UiState<HomeSummaryResponse> state, long version) {
        runOnMain(() -> {
            if (version == cacheVersions.snapshot(null)) dispatchState(liveData, state);
        });
    }

    private void cacheHomeSummary(HomeSummaryResponse summary) {
        Map<String, String> classIdsByName = new HashMap<>();
        if (summary.getCourses() != null) {
            List<ClassEntity> classes = new ArrayList<>();
            for (CourseClassItem item : summary.getCourses()) {
                ClassEntity entity = ClassEntity.fromCourseClassItem(item);
                if (entity != null) {
                    classes.add(entity);
                    if (entity.getName() != null) {
                        classIdsByName.merge(entity.getName(), entity.getId(),
                                (first, next) -> first.equals(next) ? first : "");
                    }
                }
            }
            if (classDao != null && !classes.isEmpty()) {
                classDao.insertClasses(classes);
            }
        }
        if (assignmentDao != null && summary.getDueSoonAssignments() != null) {
            List<AssignmentEntity> assignments = new ArrayList<>();
            for (AssignmentItem item : summary.getDueSoonAssignments()) {
                AssignmentEntity entity = AssignmentEntity.fromAssignmentItem(item);
                if (entity != null) {
                    String classId = classIdsByName.get(entity.getClassName());
                    if (classId != null && !classId.isEmpty()) {
                        entity.setClassId(classId);
                        assignments.add(entity);
                    }
                }
            }
            if (!assignments.isEmpty()) {
                assignmentDao.insertAssignments(assignments);
            }
        }
    }

    private boolean hasMissingActiveCourses(HomeSummaryResponse summary) {
        if (classDao == null || summary.getCourses() == null) return false;

        Set<String> activeIds = new HashSet<>();
        for (CourseClassItem item : summary.getCourses()) {
            if (item != null) activeIds.add(item.getId());
        }
        // The home response omits archived classes. Use the complete list to reconcile omissions.
        for (ClassEntity cached : classDao.getAllClasses()) {
            if (!"ARCHIVED".equalsIgnoreCase(cached.getStatus()) && !activeIds.contains(cached.getId())) {
                return true;
            }
        }
        return false;
    }

    private void emitFallbackHomeSummaryOnError(@NonNull MutableLiveData<UiState<HomeSummaryResponse>> liveData,
                                                @NonNull String errorMessage,
                                                @Nullable Throwable t,
                                                @Nullable HomeSummaryResponse previousData, long version) {
        executor.execute(() -> {
            HomeSummaryResponse fallback = buildCachedHomeSummary();
            if (fallback == null) {
                fallback = classDao != null || assignmentDao != null ? new HomeSummaryResponse() : previousData;
            }
            dispatchHomeIfCurrent(liveData, UiState.error(errorMessage, t, fallback), version);
        });
    }

    @Nullable
    private HomeSummaryResponse buildCachedHomeSummary() {
        List<CourseClassItem> cachedCourses = new ArrayList<>();
        Set<String> activeClassIds = new HashSet<>();
        if (classDao != null) {
            try {
                List<ClassEntity> entities = classDao.getAllClasses();
                if (entities != null) {
                    for (ClassEntity entity : entities) {
                        if (entity != null && !"ARCHIVED".equalsIgnoreCase(entity.getStatus())) {
                            cachedCourses.add(entity.toCourseClassItem());
                            activeClassIds.add(entity.getId());
                        }
                    }
                }
            } catch (Exception e) {
                Log.e("HomeRepository", "Lỗi khi đọc cache danh sách lớp học cho trang chủ từ Room DB", e);
            }
        }

        List<AssignmentItem> cachedAssignments = new ArrayList<>();
        if (assignmentDao != null) {
            try {
                List<AssignmentEntity> entities = assignmentDao.getAllAssignments();
                if (entities != null) {
                    for (AssignmentEntity entity : entities) {
                        if (entity != null && entity.getClassId() != null
                                && (classDao == null || activeClassIds.contains(entity.getClassId()))) {
                            cachedAssignments.add(entity.toAssignmentItem());
                        }
                    }
                }
            } catch (Exception e) {
                Log.e("HomeRepository", "Lỗi khi đọc cache danh sách bài tập cho trang chủ từ Room DB", e);
            }
        }

        if (!cachedCourses.isEmpty() || !cachedAssignments.isEmpty()) {
            HomeSummaryResponse fallback = new HomeSummaryResponse();
            fallback.setCourses(cachedCourses);
            fallback.setDueSoonAssignments(cachedAssignments);
            fallback.setActiveCoursesCount(cachedCourses.size());
            fallback.setPendingAssignmentsCount(cachedAssignments.size());
            return fallback;
        }
        return null;
    }

}
