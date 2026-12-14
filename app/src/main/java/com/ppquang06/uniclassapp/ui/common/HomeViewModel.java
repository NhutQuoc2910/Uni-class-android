package com.ppquang06.uniclassapp.ui.common;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.ApiResponse;
import com.ppquang06.uniclassapp.data.model.response.AssignmentItem;
import com.ppquang06.uniclassapp.data.model.response.HomeSummaryResponse;
import com.ppquang06.uniclassapp.data.model.response.NotificationItemResponse;
import com.ppquang06.uniclassapp.data.model.response.SemesterScheduleResponse;
import com.ppquang06.uniclassapp.data.model.response.TodayScheduleItem;
import com.ppquang06.uniclassapp.data.model.response.UserResponse;
import com.ppquang06.uniclassapp.data.repository.UserRepository;

import com.ppquang06.uniclassapp.utils.NotificationReadState;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * ViewModel managing home summary (with offline Room caching), today's schedule,
 * notifications, and current user profile state.
 */
public class HomeViewModel extends BaseViewModel {

    private final UserRepository userRepository;
    private Call<ApiResponse<List<NotificationItemResponse>>> visibleFeed;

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
        var started = NotificationReadState.beginFeed(getApplication());
        var request = userRepository.getNotifications();
        if (state == notificationsState) {
            if (visibleFeed != null) visibleFeed.cancel();
            visibleFeed = request;
        }
        getActiveCallsMutable().add(request);
        var previous = state.getValue() == null ? null : state.getValue().getData();
        dispatchState(state, UiState.loading(previous));
        request.enqueue(new Callback<ApiResponse<List<NotificationItemResponse>>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<List<NotificationItemResponse>>> call,
                                   @NonNull Response<ApiResponse<List<NotificationItemResponse>>> response) {
                if (!complete()) return;
                var body = response.body();
                if (!response.isSuccessful() || body == null || !body.isSuccess() || body.getData() == null) {
                    fail();
                } else if (started.apply(getApplication(), body.getData())) {
                    dispatchState(state, UiState.success(body.getData()));
                } else {
                    loadNotifications(state);
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<List<NotificationItemResponse>>> call,
                                  @NonNull Throwable error) {
                if (complete()) fail();
            }

            private boolean complete() {
                getActiveCallsMutable().remove(request);
                if (visibleFeed == request) visibleFeed = null;
                return !request.isCanceled() && started.isCurrentSession(getApplication());
            }

            private void fail() {
                dispatchState(state, UiState.error(getApplication().getString(R.string.error_notification_feed),
                        0, previous));
            }
        });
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
