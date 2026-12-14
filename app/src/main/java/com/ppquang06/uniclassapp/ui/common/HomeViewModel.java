package com.ppquang06.uniclassapp.ui.common;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.ppquang06.uniclassapp.data.model.response.AssignmentItem;
import com.ppquang06.uniclassapp.data.model.response.HomeSummaryResponse;
import com.ppquang06.uniclassapp.data.model.response.NotificationItemResponse;
import com.ppquang06.uniclassapp.data.model.response.SemesterScheduleResponse;
import com.ppquang06.uniclassapp.data.model.response.TodayScheduleItem;
import com.ppquang06.uniclassapp.data.model.response.UserResponse;
import com.ppquang06.uniclassapp.data.repository.UserRepository;

import java.util.List;

/**
 * ViewModel managing home summary (with offline Room caching), today's schedule,
 * notifications, and current user profile state.
 */
public class HomeViewModel extends BaseViewModel {

    private final UserRepository userRepository;

    private final MutableLiveData<UiState<HomeSummaryResponse>> homeSummaryState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<List<TodayScheduleItem>>> todayScheduleState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<SemesterScheduleResponse>> semesterScheduleState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<List<NotificationItemResponse>>> notificationsState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<UserResponse>> currentUserState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<List<AssignmentItem>>> gradingAssignmentsState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<List<AssignmentItem>>> upcomingAssignmentsState = new MutableLiveData<>(UiState.idle());

    public HomeViewModel(@NonNull Application application) {
        this(application, new UserRepository(application));
    }

    public HomeViewModel(@NonNull UserRepository userRepository) {
        this(new Application(), userRepository);
    }

    public HomeViewModel(@NonNull Application application, @NonNull UserRepository userRepository) {
        super(application);
        this.userRepository = userRepository;
    }

    public LiveData<UiState<HomeSummaryResponse>> getHomeSummaryState() {
        return homeSummaryState;
    }

    public LiveData<UiState<List<TodayScheduleItem>>> getTodayScheduleState() {
        return todayScheduleState;
    }

    public LiveData<UiState<SemesterScheduleResponse>> getSemesterScheduleState() {
        return semesterScheduleState;
    }

    public LiveData<UiState<List<NotificationItemResponse>>> getNotificationsState() {
        return notificationsState;
    }

    public LiveData<UiState<UserResponse>> getCurrentUserState() {
        return currentUserState;
    }

    public LiveData<UiState<List<AssignmentItem>>> getGradingAssignmentsState() {
        return gradingAssignmentsState;
    }

    public LiveData<UiState<List<AssignmentItem>>> getUpcomingAssignmentsState() {
        return upcomingAssignmentsState;
    }

    public void loadHomeSummary() {
        userRepository.fetchHomeSummaryOfflineFirst(homeSummaryState, getActiveCallsMutable());
    }

    public void loadTodaySchedule() {
        executeCall(
                userRepository.getTodaySchedule(),
                todayScheduleState,
                "Không thể tải lịch học hôm nay"
        );
    }

    public void loadSemesterSchedule() {
        executeCall(
                userRepository.getSemesterSchedule(),
                semesterScheduleState,
                "Không thể tải thời khóa biểu học kỳ"
        );
    }

    public void loadNotifications() {
        loadNotifications(notificationsState);
    }

    public LiveData<UiState<List<NotificationItemResponse>>> loadNotificationsForTarget() {
        MutableLiveData<UiState<List<NotificationItemResponse>>> result = new MutableLiveData<>();
        loadNotifications(result);
        return result;
    }

    private void loadNotifications(MutableLiveData<UiState<List<NotificationItemResponse>>> state) {
        executeCall(userRepository.getNotifications(), state, "Không thể tải danh sách thông báo");
    }

    public void loadCurrentUser() {
        executeCall(
                userRepository.getCurrentUser(),
                currentUserState,
                "Không thể tải thông tin người dùng"
        );
    }

    public void loadGradingAssignments() {
        executeCall(
                userRepository.getGradingAssignments(),
                gradingAssignmentsState,
                "Không thể tải danh sách bài tập cần chấm"
        );
    }

    public void loadUpcomingAssignments() {
        executeCall(
                userRepository.getUpcomingAssignments(),
                upcomingAssignmentsState,
                "Không thể tải danh sách bài tập sắp đến hạn"
        );
    }
}
