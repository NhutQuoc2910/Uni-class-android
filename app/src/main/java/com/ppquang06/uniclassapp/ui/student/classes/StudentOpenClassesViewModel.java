package com.ppquang06.uniclassapp.ui.student.classes;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.ppquang06.uniclassapp.data.model.ApiResponse;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.OpenCourseClassItem;
import com.ppquang06.uniclassapp.data.repository.ClassRepository;
import com.ppquang06.uniclassapp.ui.common.BaseViewModel;
import com.ppquang06.uniclassapp.ui.common.UiState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import retrofit2.Call;

public class StudentOpenClassesViewModel extends BaseViewModel {

    private final ClassRepository repository;
    private final MutableLiveData<UiState<List<OpenCourseClassItem>>> classesState =
            new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<Map<String, String>> semesterOptions = new MutableLiveData<>();
    private final MutableLiveData<UiState<CourseClassItem>> enrollmentState =
            new MutableLiveData<UiState<CourseClassItem>>(UiState.idle()) {
                @Override
                public void setValue(UiState<CourseClassItem> state) {
                    if (state.isSuccess() && state.getData() != null) {
                        showEnrollment(state.getData());
                    }
                    if (state.isSuccess() || state.isError()) {
                        refresh();
                    }
                    super.setValue(state);
                }
            };

    private String query;
    private String semesterId;
    private Call<ApiResponse<List<OpenCourseClassItem>>> catalogCall;
    private Call<ApiResponse<List<OpenCourseClassItem>>> optionsCall;
    private long catalogGeneration;
    private long optionsGeneration;

    public StudentOpenClassesViewModel(@NonNull Application application) {
        this(application, new ClassRepository(application));
    }

    public StudentOpenClassesViewModel(@NonNull Application application, @NonNull ClassRepository repository) {
        super(application);
        this.repository = repository;
    }

    public LiveData<UiState<List<OpenCourseClassItem>>> getClassesState() {
        return classesState;
    }

    public LiveData<Map<String, String>> getSemesterOptions() {
        return semesterOptions;
    }

    public LiveData<UiState<CourseClassItem>> getEnrollmentState() {
        return enrollmentState;
    }

    @Nullable
    String getQuery() {
        return query;
    }

    @Nullable
    String getSemesterId() {
        return semesterId;
    }

    public void setQuery(@NonNull String input) {
        String trimmed = input.trim();
        String next = trimmed.isEmpty() ? null : trimmed;
        if (!Objects.equals(query, next)) {
            query = next;
            loadCatalog(false, false);
        }
    }

    public void selectSemester(@Nullable String id) {
        if (!Objects.equals(semesterId, id)) {
            semesterId = id;
            loadCatalog(false, false);
        }
    }

    void load() {
        loadCatalog(false, true);
    }

    public void refresh() {
        loadCatalog(true, true);
    }

    public void enroll(@NonNull String classId) {
        UiState<List<OpenCourseClassItem>> catalog = classesState.getValue();
        if (enrollmentState.getValue().isLoading() || !catalog.isSuccess() || catalog.getData() == null) {
            return;
        }
        for (OpenCourseClassItem item : catalog.getData()) {
            if (classId.equals(item.getId()) && !item.isEnrolled() && !item.isFull()) {
                executeMembershipChange(repository.enrollClass(classId), enrollmentState);
                return;
            }
        }
    }

    void consumeEnrollmentResult() {
        enrollmentState.setValue(UiState.idle());
    }

    private void loadCatalog(boolean keepResults, boolean refreshOptions) {
        long generation = ++catalogGeneration;
        cancel(catalogCall);
        boolean unfiltered = query == null && semesterId == null;
        if (unfiltered) {
            ++optionsGeneration;
            cancel(optionsCall);
            optionsCall = null;
        }

        UiState<List<OpenCourseClassItem>> previous = keepResults ? classesState.getValue() : UiState.idle();
        catalogCall = repository.getOpenClasses(query, semesterId);
        executeCall(catalogCall, new MutableLiveData<UiState<List<OpenCourseClassItem>>>(previous) {
            @Override
            public void setValue(UiState<List<OpenCourseClassItem>> state) {
                if (catalogGeneration != generation) {
                    return;
                }
                classesState.setValue(state);
                if (unfiltered && state.isSuccess()) {
                    updateSemesterOptions(state.getData());
                }
            }
        });

        if (!unfiltered && (refreshOptions || (optionsCall == null && semesterOptions.getValue() == null))) {
            loadSemesterOptions();
        }
    }

    private void loadSemesterOptions() {
        long generation = ++optionsGeneration;
        cancel(optionsCall);
        optionsCall = repository.getOpenClasses(null, null);
        executeCall(optionsCall, new MutableLiveData<UiState<List<OpenCourseClassItem>>>() {
            @Override
            public void setValue(UiState<List<OpenCourseClassItem>> state) {
                if (optionsGeneration == generation && !state.isLoading()) {
                    optionsCall = null;
                    if (state.isSuccess()) {
                        updateSemesterOptions(state.getData());
                    }
                }
            }
        });
    }

    private void updateSemesterOptions(@Nullable List<OpenCourseClassItem> unfiltered) {
        Map<String, String> options = new LinkedHashMap<>();
        if (unfiltered != null) {
            for (OpenCourseClassItem item : unfiltered) {
                if (item.getSemesterId() != null && item.getSemester() != null) {
                    options.putIfAbsent(item.getSemesterId(), item.getSemester());
                }
            }
        }
        boolean clearFilter = semesterId != null && (options.size() < 2 || !options.containsKey(semesterId));
        if (clearFilter) {
            semesterId = null;
        }
        if (!options.equals(semesterOptions.getValue())) {
            semesterOptions.setValue(options);
        }
        if (clearFilter) {
            loadCatalog(false, false);
        }
    }

    private void showEnrollment(@NonNull CourseClassItem result) {
        List<OpenCourseClassItem> current = classesState.getValue().getData();
        if (current == null || result.getId() == null) {
            return;
        }
        List<OpenCourseClassItem> updated = new ArrayList<>(current);
        for (int i = 0; i < current.size(); i++) {
            OpenCourseClassItem item = current.get(i);
            if (result.getId().equals(item.getId())) {
                updated.set(i, item.withEnrollment(result.getEnrolledCount()));
                classesState.setValue(UiState.success(updated));
                return;
            }
        }
    }

    private void cancel(@Nullable Call<?> call) {
        if (call != null && getActiveCallsMutable().remove(call)) {
            call.cancel();
        }
    }
}
