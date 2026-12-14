package com.ppquang06.uniclassapp.ui.common.attendance;

import static com.ppquang06.uniclassapp.ui.common.attendance.AttendanceNavigation.*;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.AttendanceCheckInResponse;
import com.ppquang06.uniclassapp.data.model.response.TodayScheduleItem;
import com.ppquang06.uniclassapp.databinding.FragmentAttendanceEntryBinding;
import com.ppquang06.uniclassapp.ui.lecturer.attendance.AttendanceViewModel;
import com.ppquang06.uniclassapp.utils.HardwareSensorAttendanceHelper;

import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

public class AttendanceEntryFragment extends Fragment implements AttendanceLocationStep.Screen {
    private static final long DISCOVERY_INTERVAL_MS = 5_000L;
    private static final String SELECTED_SESSION = "selectedSession";
    private static final String SELECTED_KEY = "selectedOccurrence";
    public static final ZoneId CAMPUS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final AttendanceLocationStep locationStep = new AttendanceLocationStep(this, this);
    private final List<TodayScheduleItem> choices = new ArrayList<>();
    private FragmentAttendanceEntryBinding binding;
    private AttendanceViewModel viewModel;
    private boolean lecturer;
    private String selectedKey;
    private boolean incompleteSchedule;
    private String selectedSession;
    private TodayScheduleItem selected;
    private final Runnable refreshWaitingStudent = () -> {
        if (selected == null && !stateLocked()) viewModel.loadSchedule();
    };

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        binding = FragmentAttendanceEntryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        lecturer = args().getBoolean("lecturer");
        selectedKey = savedInstanceState == null ? null : savedInstanceState.getString(SELECTED_KEY);
        selectedSession = savedInstanceState == null ? null : savedInstanceState.getString(SELECTED_SESSION);
        viewModel = new ViewModelProvider(this).get(AttendanceViewModel.class);
        binding.topAppBar.tvTitle.setText(lecturer ? R.string.attendance_open : R.string.nav_attendance);
        binding.topAppBar.tvRoleBadge.setVisibility(View.GONE);
        binding.topAppBar.ivAvatar.setVisibility(View.GONE);
        binding.topAppBar.ivBack.setVisibility(lecturer || args().getBoolean(SHOW_BACK) ? View.VISIBLE : View.GONE);
        binding.topAppBar.ivBack.setOnClickListener(v -> NavHostFragment.findNavController(this).popBackStack());
        binding.btnChooseOccurrence.setOnClickListener(v -> showChoices());
        binding.btnReloadOccurrences.setOnClickListener(v -> {
            viewModel.clearOperation();
            viewModel.loadSchedule();
        });

        viewModel.getScheduleState().observe(getViewLifecycleOwner(), state -> {
            binding.getRoot().removeCallbacks(refreshWaitingStudent);
            binding.btnReloadOccurrences.setEnabled(!state.isLoading());
            if (state.isLoading()) showLocationState(R.string.attendance_loading, 0, null);
            if (state.isError()) showLocationState(R.string.attendance_schedule_error, R.string.attendance_retry, viewModel::loadSchedule);
            if (state.isSuccess()) bindSchedule(state.getData());
            if (state.isSuccess() || state.isError()) scheduleDiscovery();
        });
        viewModel.getMeasurementState().observe(getViewLifecycleOwner(), state -> {
            if (state.isLoading()) showLocationState(R.string.attendance_measuring, 0, null);
            if (state.isError() && selected != null) showSendError(state.getErrorCode());
        });
        viewModel.getOpenSessionState().observe(getViewLifecycleOwner(), state -> {
            if (state.isLoading()) showLocationState(R.string.attendance_sending, 0, null);
            if (state.isSuccess() && state.getData() != null) {
                navigateLive(state.getData().getSessionId(), true);
            }
            if (state.isError()) showSendError(state.getErrorCode());
        });
        viewModel.getCheckInState().observe(getViewLifecycleOwner(), state -> {
            if (state.isLoading()) showLocationState(R.string.attendance_sending, 0, null);
            if (state.isSuccess() && state.getData() != null) showResult(state.getData());
            if (state.isError()) showSendError(state.getErrorCode());
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        if (viewModel.getScheduleState().getValue().isIdle()) viewModel.loadSchedule();
        else scheduleDiscovery();
    }

    private void scheduleDiscovery() {
        binding.getRoot().removeCallbacks(refreshWaitingStudent);
        boolean awaitingTarget = args().getString(SESSION_ID) != null || args().getString(OCCURRENCE_KEY) != null;
        if (!lecturer && selected == null && (choices.isEmpty() || awaitingTarget) && !stateLocked()
                && !viewModel.getCheckInState().getValue().isSuccess()) {
            binding.getRoot().postDelayed(refreshWaitingStudent, DISCOVERY_INTERVAL_MS);
        }
    }

    @Override
    public void onStop() {
        binding.getRoot().removeCallbacks(refreshWaitingStudent);
        super.onStop();
    }

    private void bindSchedule(@Nullable List<TodayScheduleItem> schedule) {
        choices.clear();
        incompleteSchedule = false;
        selected = null;
        String classId = args().getString(CLASS_ID);
        String targetSession = selectedSession != null || selectedKey != null
                ? selectedSession : args().getString(SESSION_ID);
        String targetOccurrence = selectedKey == null ? args().getString(OCCURRENCE_KEY) : selectedKey;
        if (schedule != null) {
            for (TodayScheduleItem item : schedule) {
                if (item == null || item.isCancelled()) continue;
                if (classId != null && !classId.isEmpty() && !classId.equals(item.getClassId())) continue;
                if (!lecturer && item.isOngoing(campusMinutes()) && item.getOccurrenceKey() == null
                        && item.getAttendanceSessionStatus() == null && item.getAttendanceSessionId() == null) {
                    incompleteSchedule = true;
                }
                boolean matchesTarget = targetSession != null ? targetSession.equals(item.getAttendanceSessionId())
                        : targetOccurrence != null && targetOccurrence.equals(item.getOccurrenceKey());
                boolean available = lecturer
                        ? item.getAttendanceSessionId() != null || item.canOpenAttendance(campusMinutes())
                        : item.canCheckIn() || (item.hasAttendanceResult()
                                && (matchesTarget || "OPEN".equals(item.getAttendanceSessionStatus())));
                if (available) {
                    choices.add(item);
                    if (matchesTarget) selected = item;
                }
            }
        }
        if (selected == null && targetSession == null && targetOccurrence == null && choices.size() == 1) {
            selected = choices.get(0);
        }
        binding.tvOccurrence.setVisibility(selected == null ? View.GONE : View.VISIBLE);
        if (selected != null) binding.tvOccurrence.setText(label(selected));
        if (stateLocked() || viewModel.getCheckInState().getValue().isSuccess()) return;
        if (selected == null && choices.isEmpty() && incompleteSchedule) {
            showLocationState(R.string.attendance_schedule_missing_link, 0, null);
        } else if (selected == null && (targetSession != null || targetOccurrence != null)) {
            binding.tvOccurrence.setVisibility(View.GONE);
            showLocationState(R.string.attendance_session_unavailable, 0, null);
        } else {
            renderSelection();
        }
    }

    private void showChoices() {
        if (stateLocked() || choices.isEmpty() || viewModel.getScheduleState().getValue().isLoading()) return;
        List<TodayScheduleItem> displayedChoices = new ArrayList<>(choices);
        String[] labels = new String[displayedChoices.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = label(displayedChoices.get(i));
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.attendance_choose_occurrence)
                .setItems(labels, (dialog, index) -> {
                    TodayScheduleItem choice = displayedChoices.get(index);
                    selectedKey = choice.getOccurrenceKey();
                    selectedSession = choice.getAttendanceSessionId();
                    viewModel.clearOperation();
                    if (viewModel.getScheduleState().getValue().isSuccess()) {
                        bindSchedule(viewModel.getScheduleState().getValue().getData());
                    }
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    private void renderSelection() {
        binding.tvOccurrence.setVisibility(selected == null ? View.GONE : View.VISIBLE);
        if (selected == null) {
            showLocationState(choices.isEmpty() ? (lecturer ? R.string.attendance_no_occurrence
                    : R.string.attendance_no_open_session) : R.string.attendance_select_help, 0, null);
            return;
        }
        binding.tvOccurrence.setText(label(selected));
        if (lecturer && selected.getAttendanceSessionId() != null) {
            boolean closed = "CLOSED".equals(selected.getAttendanceSessionStatus());
            showLocationState(closed ? R.string.session_status_closed : R.string.attendance_session_open,
                    R.string.attendance_view_roster, () -> navigateLive(selected.getAttendanceSessionId(), false));
        } else if (!lecturer && selected.hasAttendanceResult()) {
            showLocationState("ABSENT".equals(selected.getStudentAttendanceStatus())
                    ? R.string.attendance_absent : R.string.attendance_recorded, 0, null);
        } else {
            showLocationState(lecturer ? R.string.attendance_location_help_lecturer : R.string.attendance_location_help_student,
                    lecturer ? R.string.attendance_open : R.string.nav_attendance, () -> locationStep.start(lecturer));
        }
    }

    @Override
    public boolean canResumeLocation() {
        return binding != null && selected != null && !stateLocked()
                && viewModel.getScheduleState().getValue().isSuccess()
                && (lecturer || (selected.canCheckIn() && !viewModel.getCheckInState().getValue().isSuccess()));
    }

    @Override
    public void showLocationState(int text, int action, Runnable onClick) {
        binding.tvAttendanceState.setText(text);
        binding.btnAttendanceAction.setVisibility(action == 0 ? View.GONE : View.VISIBLE);
        if (action != 0) binding.btnAttendanceAction.setText(action);
        binding.btnAttendanceAction.setOnClickListener(onClick == null ? null : v -> onClick.run());
        boolean locked = stateLocked() || viewModel.getScheduleState().getValue().isLoading();
        binding.progressAttendance.setVisibility(locked ? View.VISIBLE : View.GONE);
        binding.btnChooseOccurrence.setVisibility(!locked && (choices.size() > 1 || selected == null && !choices.isEmpty())
                ? View.VISIBLE : View.GONE);
        binding.btnReloadOccurrences.setEnabled(!locked);
    }

    @Override
    public void measureLocation() {
        if (!canResumeLocation()) return;
        TodayScheduleItem occurrence = selected;
        if (lecturer && !occurrence.canOpenAttendance(campusMinutes())) {
            showSendError(AttendanceViewModel.OCCURRENCE_NOT_ACTIVE);
            return;
        }
        String deviceId = lecturer ? null : HardwareSensorAttendanceHelper.getDeviceId(requireContext());
        if (!lecturer && deviceId == null) {
            showLocationState(R.string.attendance_no_device_id, 0, null);
            return;
        }
        viewModel.measureLocation(occurrence, lecturer, deviceId);
    }

    private void showSendError(int code) {
        int message = code == AttendanceViewModel.LOCATION_INACCURATE && lecturer ? R.string.attendance_location_inaccurate_lecturer
                : AttendanceViewModel.errorMessage(code);
        if (code == AttendanceViewModel.ALREADY_CHECKED_IN || code == AttendanceViewModel.ATTENDANCE_MARKED_ABSENT) {
            showLocationState(message, 0, null);
            return;
        }
        boolean reload = code == AttendanceViewModel.SESSION_CLOSED || code == 40404 || code == AttendanceViewModel.OCCURRENCE_NOT_ACTIVE;
        int action = reload ? R.string.attendance_reload_schedule
                : code == AttendanceViewModel.LOCATION_INACCURATE ? R.string.attendance_measure_again : R.string.attendance_retry;
        showLocationState(message, action, reload ? () -> {
            viewModel.clearOperation();
            viewModel.loadSchedule();
        } : () -> locationStep.start(lecturer));
    }

    private void showResult(AttendanceCheckInResponse result) {
        selectedSession = result.getSessionId();
        int message = "ABSENT".equals(result.getStatus()) ? R.string.attendance_marked_absent
                : "DEVICE_REPORTED_GPS".equals(result.getSource()) ? R.string.attendance_recorded_device
                : R.string.attendance_recorded;
        showLocationState(message, 0, null);
        if (result.getDistanceMeters() != null) {
            binding.tvOccurrence.setText(getString(R.string.attendance_result_details,
                    result.getClassName(), result.getDistanceMeters(), viewModel.getLastAccuracyMeters()));
            binding.tvOccurrence.setVisibility(View.VISIBLE);
        }
    }

    private void navigateLive(String sessionId, boolean measured) {
        Bundle args = new Bundle();
        args.putString(SESSION_ID, sessionId);
        if (measured) args.putDouble(ACCURACY, viewModel.getLastAccuracyMeters());
        NavHostFragment.findNavController(this).navigate(R.id.nav_lecturer_attendance_live, args,
                new NavOptions.Builder().setPopUpTo(R.id.nav_lecturer_attendance_open, true).build());
    }

    private String label(TodayScheduleItem item) {
        return getString(R.string.attendance_occurrence_info, item.getClassName(),
                item.getFormattedTimeRange(), item.getRoom() == null || item.getRoom().isEmpty()
                        ? getString(R.string.attendance_no_room) : item.getRoom());
    }

    private boolean stateLocked() {
        return viewModel.getMeasurementState().getValue().isLoading()
                || viewModel.getOpenSessionState().getValue().isLoading()
                || viewModel.getCheckInState().getValue().isLoading();
    }

    public static int campusMinutes() {
        LocalTime now = LocalTime.now(CAMPUS_ZONE);
        return now.getHour() * 60 + now.getMinute();
    }

    private Bundle args() {
        Bundle args = getArguments();
        return args == null ? Bundle.EMPTY : args;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (selected != null) {
            outState.putString(SELECTED_KEY, selected.getOccurrenceKey());
            outState.putString(SELECTED_SESSION, selected.getAttendanceSessionId());
        }
    }

    @Override
    public void onDestroyView() {
        if (!requireActivity().isChangingConfigurations()) viewModel.cancelMeasurement();
        binding = null;
        super.onDestroyView();
    }
}
