package com.ppquang06.uniclassapp.ui.lecturer.attendance;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.request.AttendanceCheckInRequest;
import com.ppquang06.uniclassapp.data.model.request.AttendanceLocationRequest;
import com.ppquang06.uniclassapp.data.model.request.OpenAttendanceSessionRequest;
import com.ppquang06.uniclassapp.data.model.request.UpdateAttendanceStatusRequest;
import com.ppquang06.uniclassapp.data.model.response.AttendanceCheckInResponse;
import com.ppquang06.uniclassapp.data.model.response.LiveAttendanceSessionResponse;
import com.ppquang06.uniclassapp.data.model.response.TodayScheduleItem;
import com.ppquang06.uniclassapp.data.repository.AttendanceRepository;
import com.ppquang06.uniclassapp.ui.common.BaseViewModel;
import com.ppquang06.uniclassapp.ui.common.UiState;
import com.ppquang06.uniclassapp.utils.HardwareSensorAttendanceHelper;

import java.util.List;

public class AttendanceViewModel extends BaseViewModel {
    public static final int SESSION_CLOSED = 40010;
    public static final int ALREADY_CHECKED_IN = 40014;
    private static final int LOCATION_UNAVAILABLE = 40028;
    public static final int LOCATION_INACCURATE = 40029;
    private static final int LOCATION_MOCK = 40030;
    public static final int OCCURRENCE_NOT_ACTIVE = 40031;
    public static final int ATTENDANCE_MARKED_ABSENT = 40032;
    private final AttendanceRepository repository;
    private final MutableLiveData<UiState<List<TodayScheduleItem>>> schedule = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<LiveAttendanceSessionResponse>> open = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<LiveAttendanceSessionResponse>> live = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<LiveAttendanceSessionResponse>> change = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<AttendanceCheckInResponse>> checkIn = new MutableLiveData<>(UiState.idle());

    private final MutableLiveData<LiveAttendanceSessionResponse> snapshot = new MutableLiveData<>();
    private boolean lockedByServer;
    private final MutableLiveData<UiState<AttendanceLocationRequest>> measurement = new MutableLiveData<>(UiState.idle());
    private Runnable cancelMeasurement;
    private double lastAccuracyMeters;

    public AttendanceViewModel(@NonNull Application application) {
        this(application, new AttendanceRepository(application));
    }

    public AttendanceViewModel(@NonNull AttendanceRepository repository) {
        this(new Application(), repository);
    }

    public AttendanceViewModel(@NonNull Application application, @NonNull AttendanceRepository repository) {
        super(application);
        this.repository = repository;
    }

    public LiveData<UiState<List<TodayScheduleItem>>> getScheduleState() { return schedule; }
    public LiveData<UiState<LiveAttendanceSessionResponse>> getOpenSessionState() { return open; }
    public LiveData<UiState<LiveAttendanceSessionResponse>> getLiveSessionState() { return live; }
    public LiveData<UiState<LiveAttendanceSessionResponse>> getChangeState() { return change; }
    public LiveData<UiState<AttendanceCheckInResponse>> getCheckInState() { return checkIn; }
    public LiveData<LiveAttendanceSessionResponse> getSnapshot() { return snapshot; }
    public boolean isLockedByServer() { return lockedByServer; }
    public void lockByServer() { lockedByServer = true; }

    public void acceptSnapshot(String sessionId, LiveAttendanceSessionResponse response, boolean fromRest) {
        if (AttendanceRoster.shouldApplySnapshot(sessionId, snapshot.getValue(), response, fromRest)) {
            dispatchState(snapshot, response);
        }
    }

    public double getLastAccuracyMeters() { return lastAccuracyMeters; }
    public LiveData<UiState<AttendanceLocationRequest>> getMeasurementState() { return measurement; }

    public void measureLocation(TodayScheduleItem occurrence, boolean lecturer, @Nullable String deviceId) {
        if (measurement.getValue().isLoading() || open.getValue().isLoading() || checkIn.getValue().isLoading()) return;
        clearOperation();
        dispatchState(measurement, UiState.loading());
        cancelMeasurement = HardwareSensorAttendanceHelper.getCurrentLocation(getApplication(), (sample, problem) -> {
            cancelMeasurement = null;
            if (sample == null) {
                int code = problem == HardwareSensorAttendanceHelper.SampleProblem.INACCURATE ? LOCATION_INACCURATE
                        : problem == HardwareSensorAttendanceHelper.SampleProblem.MOCK ? LOCATION_MOCK : LOCATION_UNAVAILABLE;
                dispatchState(measurement, UiState.error("", code, null));
                return;
            }
            lastAccuracyMeters = sample.getAccuracyMeters();
            dispatchState(measurement, UiState.idle());
            if (lecturer) {
                openSession(occurrence.getClassId(), new OpenAttendanceSessionRequest(occurrence.getOccurrenceKey(), sample));
            } else {
                checkIn(new AttendanceCheckInRequest(occurrence.getAttendanceSessionId(), deviceId, sample));
            }
        });
    }

    public void cancelMeasurement() {
        if (cancelMeasurement == null) return;
        cancelMeasurement.run();
        cancelMeasurement = null;
        dispatchState(measurement, UiState.idle());
    }

    @Override
    protected void onCleared() {
        cancelMeasurement();
        super.onCleared();
    }

    public void loadSchedule() {
        if (!schedule.getValue().isLoading()) executeCall(repository.getTodaySchedule(), schedule);
    }

    public void openSession(String classId, OpenAttendanceSessionRequest request) {
        if (!open.getValue().isLoading()) executeCall(repository.openAttendanceSession(classId, request), open);
    }

    public void loadLiveSession(String sessionId) {
        if (!live.getValue().isLoading()) executeCall(repository.getLiveAttendanceSession(sessionId), live);
    }

    public void closeSession(String sessionId) {
        if (!change.getValue().isLoading()) executeCall(repository.closeAttendanceSession(sessionId), change);
    }

    public void updateStatus(String sessionId, String studentId, String status) {
        if (!change.getValue().isLoading()) {
            executeCall(repository.updateAttendanceStatus(sessionId, studentId, new UpdateAttendanceStatusRequest(status)), change);
        }
    }

    public void checkIn(AttendanceCheckInRequest request) {
        if (!checkIn.getValue().isLoading()) executeCall(repository.checkInAttendance(request), checkIn);
    }

    public void clearOperation() {
        if (measurement.getValue().isError()) dispatchState(measurement, UiState.idle());
        dispatchState(open, UiState.idle());
        dispatchState(checkIn, UiState.idle());
    }

    public void clearChangeState() { dispatchState(change, UiState.idle()); }

    public static int errorMessage(int code) {
        switch (code) {
            case SESSION_CLOSED:
            case 40404: return R.string.attendance_session_unavailable;
            case 40012: return R.string.attendance_out_of_range;
            case 40013: return R.string.attendance_device_used;
            case ALREADY_CHECKED_IN: return R.string.attendance_already_recorded;
            case LOCATION_UNAVAILABLE: return R.string.attendance_location_timeout;
            case LOCATION_INACCURATE: return R.string.attendance_location_inaccurate_student;
            case LOCATION_MOCK: return R.string.attendance_location_mock;
            case OCCURRENCE_NOT_ACTIVE: return R.string.attendance_occurrence_unavailable;
            case ATTENDANCE_MARKED_ABSENT: return R.string.attendance_marked_absent;
            case 40300: return R.string.attendance_access_denied;
            default: return R.string.attendance_send_error;
        }
    }
}
