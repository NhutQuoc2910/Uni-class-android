package com.ppquang06.uniclassapp.ui.student.classes;

import android.app.Application;
import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassGradesResponse;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.repository.ClassRepository;
import com.ppquang06.uniclassapp.ui.common.BaseViewModel;
import com.ppquang06.uniclassapp.ui.common.UiState;

import java.util.List;

/**
 * ViewModel for student class listing, class details with offline Room caching, leaving a class,
 * and class gradebook. Preserves legacy LiveData getters for child tab fragments.
 */
public class ClassDetailViewModel extends BaseViewModel {

    private final ClassRepository classRepository;

    private final MutableLiveData<ClassDetailResponse> classDetail = new MutableLiveData<>();
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private final MutableLiveData<String> errorMessage = new MutableLiveData<>(null);

    private final MutableLiveData<UiState<ClassDetailResponse>> classDetailState =
            new MutableLiveData<UiState<ClassDetailResponse>>(UiState.idle()) {
                @Override
                public void setValue(UiState<ClassDetailResponse> value) {
                    super.setValue(value);
                    syncLegacyLiveData(value);
                }
            };

    private final MutableLiveData<UiState<List<CourseClassItem>>> classesState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<Void>> leaveClassState = new MutableLiveData<UiState<Void>>(UiState.idle()) {
        @Override
        public void setValue(UiState<Void> state) {
            if (state.isSuccess()) {
                classDetailState.setValue(UiState.idle());
            } else if (state.isError()) {
                refresh();
            }
            super.setValue(state);
        }
    };
    private final MutableLiveData<UiState<ClassGradesResponse>> classGradesState = new MutableLiveData<>(UiState.idle());

    private String lastClassId;
    private String lastClassCode;
    private String lastClassName;
    private String lastSemester;

    public ClassDetailViewModel(@NonNull Application application) {
        this(application, new ClassRepository(application));
    }

    public ClassDetailViewModel(@NonNull ClassRepository classRepository) {
        this(new Application(), classRepository);
    }

    public ClassDetailViewModel(@NonNull Application application, @NonNull ClassRepository classRepository) {
        super(application);
        this.classRepository = classRepository;
    }

    public LiveData<ClassDetailResponse> getClassDetail() {
        return classDetail;
    }

    public LiveData<Boolean> getIsLoading() {
        return isLoading;
    }

    public LiveData<String> getErrorMessage() {
        return errorMessage;
    }

    public LiveData<UiState<ClassDetailResponse>> getClassDetailState() {
        return classDetailState;
    }

    public LiveData<UiState<List<CourseClassItem>>> getClassesState() {
        return classesState;
    }

    public LiveData<UiState<Void>> getLeaveClassState() {
        return leaveClassState;
    }

    public LiveData<UiState<ClassGradesResponse>> getClassGradesState() {
        return classGradesState;
    }

    public String getLastClassId() {
        return lastClassId != null ? lastClassId : "";
    }

    public String getLastClassCode() {
        return lastClassCode != null ? lastClassCode : "";
    }

    public String getLastClassName() {
        return lastClassName != null ? lastClassName : "";
    }

    public String getLastSemester() {
        return lastSemester != null ? lastSemester : "";
    }

    public void loadClasses() {
        classRepository.fetchClassesOfflineFirst(classesState, getActiveCallsMutable());
    }

    public boolean canLeave() {
        UiState<ClassDetailResponse> detailState = classDetailState.getValue();
        UiState<Void> leaveState = leaveClassState.getValue();
        return detailState.isSuccess() && detailState.getData() != null && lastClassId != null
                && lastClassId.equals(detailState.getData().getId()) && detailState.getData().getCanLeave()
                && !leaveState.isLoading() && !leaveState.isSuccess();
    }

    public void leaveClass() {
        if (canLeave()) {
            executeMembershipChange(classRepository.leaveClass(lastClassId), leaveClassState);
        }
    }

    void consumeLeaveClassResult() {
        leaveClassState.setValue(UiState.idle());
    }

    public void loadClassGrades(@NonNull String classId) {
        executeCall(
                classRepository.getClassGrades(classId),
                classGradesState,
                "Không thể tải bảng điểm lớp học"
        );
    }

    public void loadClassDetail(@Nullable Context context,
                                @NonNull String classId,
                                @Nullable String classCode,
                                @Nullable String className,
                                @Nullable String semester) {
        loadClassDetail(classId, classCode, className, semester);
    }

    public void loadClassDetail(@NonNull String classId,
                                @Nullable String classCode,
                                @Nullable String className,
                                @Nullable String semester) {
        this.lastClassId = classId;
        this.lastClassCode = classCode;
        this.lastClassName = className;
        this.lastSemester = semester;

        classRepository.fetchClassDetailOfflineFirst(classId, classDetailState, getActiveCallsMutable());
    }

    public void loadClassDetail(@NonNull String classId) {
        loadClassDetail(classId, lastClassCode, lastClassName, lastSemester);
    }

    public void refresh(@Nullable Context context) {
        refresh();
    }

    public void refresh() {
        if (lastClassId == null) {
            return;
        }
        loadClassDetail(lastClassId, lastClassCode, lastClassName, lastSemester);
    }

    private void syncLegacyLiveData(@Nullable UiState<ClassDetailResponse> state) {
        if (state == null || state.isIdle()) {
            return;
        }
        if (state.isLoading()) {
            dispatchState(isLoading, true);
            dispatchState(errorMessage, null);
            ClassDetailResponse cached = state.getData();
            if (cached != null) {
                enrichFallbackFields(cached);
                dispatchState(classDetail, cached);
            }
        } else if (state.isSuccess()) {
            dispatchState(isLoading, false);
            dispatchState(errorMessage, null);
            ClassDetailResponse data = state.getData();
            if (data != null) {
                enrichFallbackFields(data);
            }
            dispatchState(classDetail, data);
        } else if (state.isError()) {
            dispatchState(isLoading, false);
            dispatchState(errorMessage, state.getMessage());
            ClassDetailResponse fallback = state.getData();
            if (fallback != null) {
                enrichFallbackFields(fallback);
            }
            dispatchState(classDetail, fallback);
        }
    }

    private void enrichFallbackFields(@NonNull ClassDetailResponse detail) {
        if ((detail.getCode() == null || detail.getCode().isEmpty()) && lastClassCode != null) {
            detail.setCode(lastClassCode);
        }
        if ((detail.getName() == null || detail.getName().isEmpty()) && lastClassName != null) {
            detail.setName(lastClassName);
        }
        if ((detail.getSemester() == null || detail.getSemester().isEmpty()) && lastSemester != null) {
            detail.setSemester(lastSemester);
        }
    }
}
