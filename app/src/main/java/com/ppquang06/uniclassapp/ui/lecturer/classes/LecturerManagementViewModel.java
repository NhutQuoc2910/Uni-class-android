package com.ppquang06.uniclassapp.ui.lecturer.classes;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.ApiResponse;
import com.ppquang06.uniclassapp.data.model.request.AddClassStudentRequest;
import com.ppquang06.uniclassapp.data.model.request.CreateClassScheduleRequest;
import com.ppquang06.uniclassapp.data.model.request.CreateMaterialRequest;
import com.ppquang06.uniclassapp.data.model.request.CreateScheduleExceptionRequest;
import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassMemberItemResponse;
import com.ppquang06.uniclassapp.data.model.response.ClassScheduleItem;
import com.ppquang06.uniclassapp.data.model.response.ClassStatisticsResponse;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.FileUploadResponse;
import com.ppquang06.uniclassapp.data.model.response.ScheduleExceptionItem;
import com.ppquang06.uniclassapp.data.model.response.SemesterItem;
import com.ppquang06.uniclassapp.data.repository.ClassRepository;
import com.ppquang06.uniclassapp.ui.common.BaseViewModel;
import com.ppquang06.uniclassapp.ui.common.UiState;
import com.ppquang06.uniclassapp.utils.WeeklyTimetableCalculator;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;

/** Loads lecturer classes and handles teaching actions within a class. */
public class LecturerManagementViewModel extends BaseViewModel {

    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Pattern STUDENT_CODE = Pattern.compile("SV[0-9]{7}");

    private final ClassRepository classRepository;
    private final MediatorLiveData<UiState<List<CourseClassItem>>> classesState = new MediatorLiveData<>();
    private final MutableLiveData<UiState<List<SemesterItem>>> semestersState = new MutableLiveData<>(UiState.idle());
    private MutableLiveData<UiState<List<CourseClassItem>>> classesRequest;
    private String previousSemesterId;
    private String selectedSemesterId;
    private boolean showArchived;

    private final MutableLiveData<UiState<ClassDetailResponse>> classDetailState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<List<ClassMemberItemResponse>>> membersState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<Void>> addStudentState = new MutableLiveData<>(UiState.idle());
    private Call<ApiResponse<List<ClassMemberItemResponse>>> membersCall;
    private final MutableLiveData<UiState<ClassDetailResponse.MaterialItem>> createMaterialState = new MutableLiveData<>(UiState.idle());
    private Call<ApiResponse<FileUploadResponse>> currentUpload;
    private final MutableLiveData<UiState<FileUploadResponse>> uploadFileState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<ClassStatisticsResponse>> statisticsState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<List<ClassScheduleItem>>> classSchedulesState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<ClassScheduleItem>> createScheduleState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<List<ScheduleExceptionItem>>> classExceptionsState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<ScheduleExceptionItem>> createExceptionState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<ScheduleExceptionItem>> exceptionActionState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<Void>> deleteItemState = new MutableLiveData<>(UiState.idle());

    public LecturerManagementViewModel(@NonNull Application application) {
        this(application, new ClassRepository(application));
    }

    public LecturerManagementViewModel(@NonNull ClassRepository classRepository) {
        this(new Application(), classRepository);
    }

    public LecturerManagementViewModel(@NonNull Application application,
                                       @NonNull ClassRepository classRepository) {
        super(application);
        this.classRepository = classRepository;
    }

    public LiveData<UiState<List<CourseClassItem>>> getClassesState() {
        return classesState;
    }

    public LiveData<UiState<ClassDetailResponse>> getClassDetailState() {
        return classDetailState;
    }

    public LiveData<UiState<List<ClassMemberItemResponse>>> getMembersState() {
        return membersState;
    }

    public LiveData<UiState<Void>> getAddStudentState() {
        return addStudentState;
    }

    public LiveData<UiState<ClassDetailResponse.MaterialItem>> getCreateMaterialState() {
        return createMaterialState;
    }

    public LiveData<UiState<FileUploadResponse>> getUploadFileState() {
        return uploadFileState;
    }

    public LiveData<UiState<ClassStatisticsResponse>> getStatisticsState() {
        return statisticsState;
    }

    public LiveData<UiState<List<ClassScheduleItem>>> getClassSchedulesState() {
        return classSchedulesState;
    }

    public LiveData<UiState<ClassScheduleItem>> getCreateScheduleState() {
        return createScheduleState;
    }

    public LiveData<UiState<List<ScheduleExceptionItem>>> getClassExceptionsState() {
        return classExceptionsState;
    }

    public LiveData<UiState<ScheduleExceptionItem>> getCreateExceptionState() {
        return createExceptionState;
    }

    public LiveData<UiState<ScheduleExceptionItem>> getExceptionActionState() {
        return exceptionActionState;
    }

    public LiveData<UiState<Void>> getDeleteItemState() {
        return deleteItemState;
    }

    public LiveData<UiState<List<SemesterItem>>> getSemestersState() {
        return semestersState;
    }

    public void loadSemesters() {
        UiState<List<SemesterItem>> state = semestersState.getValue();
        if (state != null && state.isLoading()) return;
        executeCall(classRepository.getSemesters(), semestersState);
    }

    @Nullable
    public String getSelectedSemesterId() {
        return selectedSemesterId;
    }

    public void selectSemester(@Nullable String semesterId) {
        if (!Objects.equals(selectedSemesterId, semesterId)) {
            selectedSemesterId = semesterId;
            loadClasses();
        }
    }

    public boolean isShowingArchived() {
        return showArchived;
    }

    public void setShowArchived(boolean showArchived) {
        this.showArchived = showArchived;
    }

    public List<CourseClassItem> getVisibleClasses() {
        UiState<List<CourseClassItem>> state = classesState.getValue();
        List<CourseClassItem> classes = state != null ? state.getData() : null;
        if (classes == null) return Collections.emptyList();

        List<CourseClassItem> visible = new ArrayList<>();
        for (CourseClassItem item : classes) {
            if ("ARCHIVED".equalsIgnoreCase(item.getStatus()) == showArchived) {
                visible.add(item);
            }
        }
        return visible;
    }

    public void loadClasses() {
        // A detached request may still finish, but it cannot publish over the current selection.
        if (classesRequest != null) classesState.removeSource(classesRequest);
        UiState<List<CourseClassItem>> previous = Objects.equals(previousSemesterId, selectedSemesterId)
                ? classesState.getValue() : null;
        previousSemesterId = selectedSemesterId;
        classesRequest = new MutableLiveData<>(previous);
        classesState.addSource(classesRequest, classesState::setValue);

        if (selectedSemesterId == null) {
            classRepository.fetchClassesOfflineFirst(classesRequest, getActiveCallsMutable());
        } else {
            executeCall(classRepository.getClasses(selectedSemesterId), classesRequest);
        }
    }

    public static boolean isCurrentSemester(@NonNull SemesterItem semester, @NonNull Instant now) {
        LocalDate start = WeeklyTimetableCalculator.parseLocalDate(semester.getStartDate());
        LocalDate end = WeeklyTimetableCalculator.parseLocalDate(semester.getEndDate());
        LocalDate today = now.atZone(VIETNAM_ZONE).toLocalDate();
        return "ACTIVE".equalsIgnoreCase(semester.getStatus()) && start != null && end != null
                && !today.isBefore(start) && !today.isAfter(end);
    }

    public void loadClassDetail(@NonNull String classId) {
        classRepository.fetchClassDetailOfflineFirst(classId, classDetailState, getActiveCallsMutable());
    }

    public void loadClassDetail(@NonNull String classId,
                                @Nullable String classCode,
                                @Nullable String className,
                                @Nullable String semester) {
        loadClassDetail(classId);
    }

    public void loadClassMembers(@NonNull String classId) {
        if (membersCall != null && getActiveCallsMutable().remove(membersCall)) {
            membersCall.cancel();
        }
        membersCall = classRepository.getClassMembers(classId);
        executeCall(
                membersCall,
                membersState,
                "Không thể tải danh sách sinh viên"
        );
    }

    public boolean canAddStudent(@NonNull String classId) {
        UiState<ClassDetailResponse> state = classDetailState.getValue();
        ClassDetailResponse detail = state.getData();
        return state.isSuccess() && detail != null && classId.equals(detail.getId())
                && "ACTIVE".equals(detail.getStatus());
    }

    public boolean addStudent(@NonNull String classId, @NonNull String input) {
        String studentCode = input.trim().toUpperCase(Locale.ROOT);
        if (!canAddStudent(classId) || addStudentState.getValue().isLoading()
                || !STUDENT_CODE.matcher(studentCode).matches()) {
            return false;
        }
        executeMembershipChange(classRepository.addClassStudent(classId, new AddClassStudentRequest(studentCode)),
                addStudentState);
        return true;
    }

    void consumeAddStudentResult() {
        addStudentState.setValue(UiState.idle());
    }

    public void createMaterial(@NonNull String classId, @NonNull CreateMaterialRequest request) {
        executeCall(
                classRepository.createMaterial(classId, request),
                createMaterialState,
                "Không thể tải lên tài liệu"
        );
    }

    public void uploadFile(@NonNull MultipartBody.Part file, @NonNull RequestBody folder) {
        resetUploadFileState();
        currentUpload = classRepository.uploadFile(file, folder);
        executeCall(
                currentUpload,
                uploadFileState,
                "Tải tệp lên thất bại"
        );
    }

    public void loadClassStatistics(@NonNull String classId) {
        if (statisticsState.getValue().isLoading()) return;
        executeCall(
                classRepository.getClassStatistics(classId),
                statisticsState,
                getApplication().getString(R.string.stats_load_error),
                true
        );
    }

    public void loadClassSchedules(@NonNull String classId) {
        executeCall(
                classRepository.getClassSchedules(classId),
                classSchedulesState,
                "Không thể tải lịch dạy của lớp"
        );
    }

    public void createClassSchedule(@NonNull String classId, @NonNull CreateClassScheduleRequest request) {
        executeCall(
                classRepository.createClassSchedule(classId, request),
                createScheduleState,
                "Không thể tạo lịch dạy"
        );
    }

    public void updateClassSchedule(@NonNull String classId, @NonNull String scheduleId, @NonNull CreateClassScheduleRequest request) {
        executeCall(
                classRepository.updateClassSchedule(classId, scheduleId, request),
                createScheduleState,
                "Không thể cập nhật lịch dạy"
        );
    }

    public void loadClassExceptions(@NonNull String classId) {
        executeCall(
                classRepository.getClassScheduleExceptions(classId),
                classExceptionsState,
                "Không thể tải danh sách thay đổi lịch dạy"
        );
    }

    public void createScheduleException(@NonNull String classId, @NonNull CreateScheduleExceptionRequest request) {
        executeCall(
                classRepository.createScheduleException(classId, request),
                createExceptionState,
                "Không thể tạo thay đổi lịch dạy"
        );
    }

    public void publishScheduleException(@NonNull String classId, @NonNull String exceptionId) {
        executeCall(
                classRepository.publishScheduleException(classId, exceptionId),
                exceptionActionState,
                "Không thể công bố thay đổi lịch dạy"
        );
    }

    public void revokeScheduleException(@NonNull String classId, @NonNull String exceptionId) {
        executeCall(
                classRepository.revokeScheduleException(classId, exceptionId),
                exceptionActionState,
                "Không thể thu hồi thay đổi lịch dạy"
        );
    }

    public void deleteMaterial(@NonNull String classId, @NonNull String materialId) {
        executeCall(
                classRepository.deleteMaterial(classId, materialId),
                deleteItemState,
                "Không thể xóa tài liệu"
        );
    }

    public void deleteAssignment(@NonNull String classId, @NonNull String assignmentId) {
        executeCall(
                classRepository.deleteAssignment(classId, assignmentId),
                deleteItemState,
                "Không thể xóa bài tập"
        );
    }

    public void deleteClassSchedule(@NonNull String classId, @NonNull String scheduleId) {
        executeCall(
                classRepository.deleteClassSchedule(classId, scheduleId),
                deleteItemState,
                "Không thể xóa lịch dạy"
        );
    }

    public void resetCreateMaterialState() {
        dispatchState(createMaterialState, UiState.idle());
    }

    public void resetUploadFileState() {
        if (currentUpload != null) {
            currentUpload.cancel();
            currentUpload = null;
        }
        dispatchState(uploadFileState, UiState.idle());
    }

    public void resetCreateScheduleState() {
        dispatchState(createScheduleState, UiState.idle());
    }

    public void resetCreateExceptionState() {
        dispatchState(createExceptionState, UiState.idle());
    }

    public void resetExceptionActionState() {
        dispatchState(exceptionActionState, UiState.idle());
    }

    public void resetDeleteItemState() {
        dispatchState(deleteItemState, UiState.idle());
    }
}
