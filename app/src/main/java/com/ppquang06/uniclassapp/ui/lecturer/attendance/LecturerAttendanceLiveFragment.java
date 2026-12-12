package com.ppquang06.uniclassapp.ui.lecturer.attendance;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.api.StompWebSocketClient;
import com.ppquang06.uniclassapp.data.model.response.LiveAttendanceSessionResponse;
import com.ppquang06.uniclassapp.data.model.response.LiveAttendanceSessionResponse.AttendeeItem;
import com.ppquang06.uniclassapp.databinding.FragmentLecturerAttendanceLiveBinding;
import com.ppquang06.uniclassapp.ui.common.UiState;
import com.ppquang06.uniclassapp.ui.common.attendance.AttendanceNavigation;
import com.ppquang06.uniclassapp.ui.common.attendance.AttendanceStatus;
import com.ppquang06.uniclassapp.utils.SessionManager;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import static com.ppquang06.uniclassapp.ui.common.attendance.AttendanceEntryFragment.CAMPUS_ZONE;

public class LecturerAttendanceLiveFragment extends Fragment {
    private static final long RECONNECT_DELAY_MS = 5_000;
    private static final long HANDSHAKE_TIMEOUT_MS = 10_000;
    private static final long RECONCILE_DELAY_MS = 15_000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Gson gson = new Gson();
    private final Runnable reconnect = this::connect;
    private final Runnable reconcile = this::reconcile;
    private final Runnable deadline = () -> {
        renderRoster(true);
        refresh();
    };

    private FragmentLecturerAttendanceLiveBinding binding;
    private AttendanceViewModel viewModel;
    private LiveAttendeeAdapter adapter;
    private LinearLayoutManager layoutManager;
    private StompWebSocketClient stompClient;
    private AlertDialog editDialog;
    private AlertDialog closeDialog;
    private String sessionId;
    @Nullable private AttendanceStatus filter;
    private boolean sortByStatus;
    private boolean started;
    private boolean subscribed;
    private boolean refreshFailed;
    private boolean refreshAfterInFlight;
    private final Runnable handshakeTimeout = () -> {
        if (stompClient != null && !subscribed) retryConnection(stompClient);
    };

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        binding = FragmentLecturerAttendanceLiveBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        viewModel = new ViewModelProvider(this).get(AttendanceViewModel.class);
        Bundle args = getArguments() == null ? Bundle.EMPTY : getArguments();
        sessionId = args.getString(AttendanceNavigation.SESSION_ID, "");
        if (state != null) {
            String savedFilter = state.getString("filter");
            filter = savedFilter == null ? null : AttendanceStatus.from(savedFilter);
            sortByStatus = state.getBoolean("sortByStatus");
            binding.editRosterSearch.setText(state.getString("query", ""));
        }

        binding.topAppBar.tvTitle.setText(R.string.attendance_live_title);
        binding.topAppBar.tvRoleBadge.setVisibility(View.GONE);
        binding.topAppBar.ivAvatar.setVisibility(View.GONE);
        binding.topAppBar.ivBack.setVisibility(View.VISIBLE);
        binding.topAppBar.ivBack.setOnClickListener(v -> NavHostFragment.findNavController(this).popBackStack());
        if (args.containsKey(AttendanceNavigation.ACCURACY)) {
            binding.tvAnchorAccuracy.setText(getString(R.string.attendance_anchor_accuracy, args.getDouble(AttendanceNavigation.ACCURACY)));
            binding.tvAnchorAccuracy.setVisibility(View.VISIBLE);
        }

        layoutManager = new LinearLayoutManager(requireContext());
        adapter = new LiveAttendeeAdapter(this::editStudent);
        binding.rvLiveAttendees.setLayoutManager(layoutManager);
        binding.rvLiveAttendees.setAdapter(adapter);
        binding.swipeRefreshLive.setOnRefreshListener(this::refresh);
        binding.btnRetryLive.setOnClickListener(v -> {
            refresh();
            if (!subscribed) connect();
        });
        binding.btnRosterAll.setOnClickListener(v -> filterBy(null));
        binding.btnRosterPresent.setOnClickListener(v -> filterBy(AttendanceStatus.PRESENT));
        binding.btnRosterMissing.setOnClickListener(v -> {
            LiveAttendanceSessionResponse data = viewModel.getSnapshot().getValue();
            filterBy(isClosed(data) ? AttendanceStatus.ABSENT : AttendanceStatus.PENDING);
        });
        binding.btnRosterFilter.setOnClickListener(v -> showFilters());
        binding.btnRosterSort.setOnClickListener(v -> {
            sortByStatus = !sortByStatus;
            renderRoster(false);
        });
        binding.btnCloseSessionLive.setOnClickListener(v -> confirmClose());
        binding.editRosterSearch.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                renderRoster(false);
            }
            @Override public void afterTextChanged(android.text.Editable text) {}
        });

        viewModel.getSnapshot().observe(getViewLifecycleOwner(), data -> {
            renderRoster(true);
            scheduleDeadlineCheck();
            if (isClosed(data)) {
                disconnect();
                handler.removeCallbacks(reconcile);
            }
            renderConnection();
        });
        viewModel.getLiveSessionState().observe(getViewLifecycleOwner(), stateChange -> {
            if (stateChange.isIdle()) return;
            if (stateChange.isLoading()) {
                binding.pbLoadingLive.setVisibility(viewModel.getSnapshot().getValue() == null ? View.VISIBLE : View.GONE);
                return;
            }
            binding.pbLoadingLive.setVisibility(View.GONE);
            binding.swipeRefreshLive.setRefreshing(false);
            refreshFailed = stateChange.isError();
            if (stateChange.isSuccess()) viewModel.acceptSnapshot(sessionId, stateChange.getData(), true);
            renderConnection();
            if (refreshAfterInFlight) {
                refreshAfterInFlight = false;
                refresh();
            }
        });
        viewModel.getChangeState().observe(getViewLifecycleOwner(), this::handleChange);
        renderRoster(true);
    }

    @Override
    public void onStart() {
        super.onStart();
        started = true;
        renderRoster(true);
        renderConnection();
        refresh();
        connect();
        scheduleReconcile();
        scheduleDeadlineCheck();
    }

    @Override
    public void onStop() {
        started = false;
        handler.removeCallbacksAndMessages(null);
        disconnect();
        if (editDialog != null) editDialog.dismiss();
        if (closeDialog != null) closeDialog.dismiss();
        super.onStop();
    }

    private void renderRoster(boolean preserveScroll) {
        LiveAttendanceSessionResponse data = viewModel.getSnapshot().getValue();
        if (data == null) return;
        boolean closed = isClosed(data);
        boolean editable = canEdit(data);
        if (!editable && editDialog != null) editDialog.dismiss();
        if (!canClose(data) && closeDialog != null) closeDialog.dismiss();
        binding.tvLiveClassName.setText(data.getClassName());
        binding.tvLiveClassCodeRoom.setText(data.getRoom() == null || data.getRoom().isEmpty()
                ? data.getClassCode() : getString(R.string.attendance_class_room, data.getClassCode(), data.getRoom()));
        Instant endsAt = scheduledEnd(data);
        if (endsAt != null) {
            binding.tvScheduledEnd.setText(getString(R.string.attendance_scheduled_end,
                    DateTimeFormatter.ofPattern("HH:mm").withZone(CAMPUS_ZONE).format(endsAt)));
        }
        binding.tvLiveSessionStatus.setText(closed ? R.string.session_status_closed
                : editable ? R.string.attendance_session_open : R.string.attendance_finalizing);
        binding.btnRosterAll.setText(getString(R.string.attendance_total_metric, data.getTotalStudents()));
        binding.btnRosterPresent.setText(getString(R.string.attendance_present_metric, data.getPresentCount()));
        binding.btnRosterMissing.setText(getString(closed ? R.string.attendance_absent_metric : R.string.attendance_pending_metric,
                closed ? data.getAbsentCount() : data.getPendingCount()));
        binding.btnRosterFilter.setText(getString(R.string.attendance_filter_by,
                getString(filter == null ? R.string.attendance_all : filter.label)));
        binding.btnRosterSort.setText(sortByStatus ? R.string.attendance_sort_status : R.string.attendance_sort_name);
        binding.btnCloseSessionLive.setVisibility(canClose(data) ? View.VISIBLE : View.GONE);
        binding.btnCloseSessionLive.setEnabled(!viewModel.getChangeState().getValue().isLoading());

        String query = binding.editRosterSearch.getText().toString();
        List<AttendeeItem> attendees = AttendanceRoster.filter(data.getAttendees(), query,
                filter == null ? null : filter.name(), sortByStatus);
        List<LiveAttendeeAdapter.Row> rows = new ArrayList<>(attendees.size());
        for (AttendeeItem item : attendees) rows.add(new LiveAttendeeAdapter.Row(item, editable));
        binding.tvLiveAttendeesCountLabel.setText(getString(R.string.attendance_result_count, rows.size()));
        binding.tvRosterEmpty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        submitRows(rows, preserveScroll);
    }

    private void submitRows(List<LiveAttendeeAdapter.Row> rows, boolean preserveScroll) {
        List<LiveAttendeeAdapter.Row> previous = adapter.getCurrentList();
        int first = layoutManager.findFirstVisibleItemPosition();
        if (!preserveScroll || first < 0 || first >= previous.size()) {
            adapter.submitList(rows, () -> {
                if (!preserveScroll && binding != null) layoutManager.scrollToPosition(0);
            });
            return;
        }
        int last = Math.min(layoutManager.findLastVisibleItemPosition(), previous.size() - 1);
        for (int oldIndex = first; oldIndex <= last; oldIndex++) {
            String studentId = previous.get(oldIndex).attendee.getStudentId();
            int newIndex = indexOfStudent(rows, studentId);
            View child = layoutManager.findViewByPosition(oldIndex);
            if (newIndex >= 0 && child != null) {
                int offset = layoutManager.getDecoratedTop(child) - binding.rvLiveAttendees.getPaddingTop();
                adapter.submitList(rows, () -> {
                    if (binding != null && binding.rvLiveAttendees.getScrollState() == RecyclerView.SCROLL_STATE_IDLE) {
                        layoutManager.scrollToPositionWithOffset(newIndex, offset);
                    }
                });
                return;
            }
        }
        adapter.submitList(rows);
    }

    private int indexOfStudent(List<LiveAttendeeAdapter.Row> rows, String studentId) {
        for (int i = 0; i < rows.size(); i++) {
            if (studentId.equals(rows.get(i).attendee.getStudentId())) return i;
        }
        return -1;
    }

    private void showFilters() {
        AttendanceStatus[] statuses = AttendanceStatus.values();
        String[] labels = new String[statuses.length + 1];
        labels[0] = getString(R.string.attendance_all);
        for (int i = 0; i < statuses.length; i++) labels[i + 1] = getString(statuses[i].label);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.attendance_filter_title)
                .setSingleChoiceItems(labels, filter == null ? 0 : filter.ordinal() + 1, (dialog, index) -> {
                    filterBy(index == 0 ? null : statuses[index - 1]);
                    dialog.dismiss();
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .show();
    }

    private void filterBy(@Nullable AttendanceStatus status) {
        filter = status;
        renderRoster(false);
    }

    private void editStudent(AttendeeItem attendee) {
        if (!canEdit(viewModel.getSnapshot().getValue()) || viewModel.getChangeState().getValue().isLoading()) return;
        AttendanceStatus current = AttendanceStatus.from(attendee.getStatus());
        AttendanceStatus[] options = {AttendanceStatus.PRESENT, AttendanceStatus.ABSENT};
        String[] labels = {getString(options[0].label), getString(options[1].label)};
        int selected = current == AttendanceStatus.PENDING ? -1 : current == AttendanceStatus.PRESENT ? 0 : 1;
        int[] choice = {selected};
        editDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.attendance_edit_student, attendee.getStudentName(), attendee.getStudentCode()))
                .setSingleChoiceItems(labels, selected, (dialog, index) -> {
                    choice[0] = index;
                    ((AlertDialog) dialog).getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                })
                .setNegativeButton(R.string.dialog_cancel, null)
                .setPositiveButton(R.string.attendance_save, (dialog, which) -> {
                    if (choice[0] != -1 && canEdit(viewModel.getSnapshot().getValue())) {
                        viewModel.updateStatus(sessionId, attendee.getStudentId(), options[choice[0]].name());
                    }
                })
                .create();
        editDialog.setOnDismissListener(dialog -> editDialog = null);
        editDialog.show();
        editDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(selected != -1);
        if (current == AttendanceStatus.PENDING) editDialog.setTitle(getString(
                R.string.attendance_edit_pending, attendee.getStudentName(), attendee.getStudentCode()));
    }

    private void confirmClose() {
        if (!canClose(viewModel.getSnapshot().getValue()) || viewModel.getChangeState().getValue().isLoading()) return;
        closeDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.dialog_close_session_title)
                .setMessage(R.string.dialog_close_session_msg)
                .setNegativeButton(R.string.dialog_cancel, null)
                .setPositiveButton(R.string.btn_close_session_confirm, (dialog, which) -> {
                    if (canClose(viewModel.getSnapshot().getValue())) viewModel.closeSession(sessionId);
                })
                .create();
        closeDialog.setOnDismissListener(dialog -> closeDialog = null);
        closeDialog.show();
    }

    private void handleChange(UiState<LiveAttendanceSessionResponse> state) {
        binding.btnCloseSessionLive.setEnabled(!state.isLoading());
        if (state.isSuccess()) {
            viewModel.acceptSnapshot(sessionId, state.getData(), true);
            viewModel.clearChangeState();
        } else if (state.isError()) {
            if (state.getErrorCode() == AttendanceViewModel.SESSION_CLOSED) {
                viewModel.lockByServer();
                renderRoster(true);
                refresh();
                Toast.makeText(requireContext(), R.string.session_status_closed, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(requireContext(), R.string.attendance_change_error, Toast.LENGTH_LONG).show();
            }
            viewModel.clearChangeState();
        }
    }

    private void refresh() {
        if (sessionId.isEmpty()) {
            refreshFailed = true;
            renderConnection();
            return;
        }
        viewModel.loadLiveSession(sessionId);
    }

    StompWebSocketClient createStompClient() {
        return new StompWebSocketClient();
    }

    private void connect() {
        handler.removeCallbacks(reconnect);
        if (!started || sessionId.isEmpty() || isClosed(viewModel.getSnapshot().getValue())) return;
        disconnect();
        StompWebSocketClient client = createStompClient();
        stompClient = client;
        String token = SessionManager.getInstance(requireContext()).getToken();
        handler.postDelayed(handshakeTimeout, HANDSHAKE_TIMEOUT_MS);
        client.connect(StompWebSocketClient.getDefaultWebSocketUrl(), token, new StompWebSocketClient.StompListener() {
            @Override public void onConnected() {
                if (client != stompClient) return;
                handler.removeCallbacks(handshakeTimeout);
                client.subscribe("/topic/attendance-sessions/" + sessionId + "/live", payload -> {
                    if (client != stompClient) return;
                    try {
                        viewModel.acceptSnapshot(sessionId, gson.fromJson(payload, LiveAttendanceSessionResponse.class), false);
                    } catch (JsonParseException ignored) {
                        refresh();
                    }
                });
                subscribed = true;
                renderConnection();
                if (viewModel.getLiveSessionState().getValue().isLoading()) refreshAfterInFlight = true;
                else refresh();
            }

            @Override public void onDisconnected() { retryConnection(client); }
            @Override public void onError(Throwable error) { retryConnection(client); }
        });
    }

    private void retryConnection(StompWebSocketClient client) {
        if (client != stompClient || !started) return;
        disconnect();
        renderConnection();
        handler.postDelayed(reconnect, RECONNECT_DELAY_MS);
    }

    private void disconnect() {
        handler.removeCallbacks(handshakeTimeout);
        handler.removeCallbacks(reconnect);
        StompWebSocketClient previous = stompClient;
        stompClient = null;
        subscribed = false;
        refreshAfterInFlight = false;
        if (previous != null) previous.disconnect();
    }

    private void renderConnection() {
        LiveAttendanceSessionResponse data = viewModel.getSnapshot().getValue();
        boolean visible = !isClosed(data) && (!subscribed || refreshFailed);
        binding.tvLiveConnection.setVisibility(visible ? View.VISIBLE : View.GONE);
        binding.tvLiveConnection.setText(data == null
                ? refreshFailed ? R.string.attendance_live_load_error : R.string.attendance_live_connecting
                : R.string.attendance_live_updates_delayed);
        binding.btnRetryLive.setVisibility(visible && (data != null || refreshFailed) ? View.VISIBLE : View.GONE);
    }

    private void reconcile() {
        if (started && !isClosed(viewModel.getSnapshot().getValue())) {
            refresh();
            scheduleReconcile();
        }
    }

    private void scheduleReconcile() {
        if (started && !sessionId.isEmpty() && !isClosed(viewModel.getSnapshot().getValue())) {
            handler.postDelayed(reconcile, subscribed ? RECONCILE_DELAY_MS : RECONNECT_DELAY_MS);
        }
    }

    private void scheduleDeadlineCheck() {
        handler.removeCallbacks(deadline);
        LiveAttendanceSessionResponse data = viewModel.getSnapshot().getValue();
        if (!started || data == null || isClosed(data)) return;
        Instant end = scheduledEnd(data);
        if (end != null) {
            long delay = end.toEpochMilli() - System.currentTimeMillis();
            if (delay > 0) handler.postDelayed(deadline, delay);
        }
    }

    private static boolean canClose(@Nullable LiveAttendanceSessionResponse data) {
        return data != null && "OPEN".equals(data.getStatus());
    }

    private boolean canEdit(@Nullable LiveAttendanceSessionResponse data) {
        if (!canClose(data) || viewModel.isLockedByServer()) return false;
        Instant end = scheduledEnd(data);
        return end != null && Instant.now().isBefore(end);
    }

    private static boolean isClosed(@Nullable LiveAttendanceSessionResponse data) {
        return data != null && "CLOSED".equals(data.getStatus());
    }

    @Nullable
    private static Instant scheduledEnd(LiveAttendanceSessionResponse data) {
        String end = data.getScheduledEndAt();
        if (end == null) return null;
        try {
            return Instant.parse(end);
        } catch (DateTimeException e) {
            return null;
        }
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle state) {
        super.onSaveInstanceState(state);
        if (filter != null) state.putString("filter", filter.name());
        state.putBoolean("sortByStatus", sortByStatus);
        if (binding != null) state.putString("query", binding.editRosterSearch.getText().toString());
    }

    @Override
    public void onDestroyView() {
        binding.rvLiveAttendees.setAdapter(null);
        binding = null;
        super.onDestroyView();
    }
}
