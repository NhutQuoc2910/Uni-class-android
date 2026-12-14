package com.ppquang06.uniclassapp.ui.common.attendance;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.gson.Gson;
import com.ppquang06.uniclassapp.LoginActivity;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.AttendanceCheckInResponse;
import com.ppquang06.uniclassapp.data.model.response.TodayScheduleItem;
import com.ppquang06.uniclassapp.ui.common.UiState;
import com.ppquang06.uniclassapp.ui.lecturer.attendance.AttendanceViewModel;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class AttendanceDiscoveryTest {
    public static class StudentEntry extends AttendanceEntryFragment {
        final CountDownLatch opened = new CountDownLatch(1);
        final MutableLiveData<UiState<AttendanceCheckInResponse>> checkIn = new MutableLiveData<>(UiState.idle());
        boolean waitForDiscovery = true;
        String studentAttendanceStatus;

        @Override public void onCreate(Bundle state) {
            super.onCreate(state);
            new ViewModelProvider(this, new ViewModelProvider.Factory() {
                @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> type) {
                    return type.cast(new AttendanceViewModel(requireActivity().getApplication(), null) {
                        final MutableLiveData<UiState<List<TodayScheduleItem>>> feed =
                                new MutableLiveData<>(UiState.idle());
                        boolean requested;

                        @Override public LiveData<UiState<List<TodayScheduleItem>>> getScheduleState() { return feed; }
                        @Override public LiveData<UiState<AttendanceCheckInResponse>> getCheckInState() { return checkIn; }

                        @Override public void clearOperation() {
                            super.clearOperation();
                            checkIn.setValue(UiState.idle());
                        }

                        @Override public void loadSchedule() {
                            if (waitForDiscovery && !requested) {
                                requested = true;
                                feed.setValue(UiState.success(Collections.emptyList()));
                                return;
                            }
                            String mark = studentAttendanceStatus == null ? "null" : "\"" + studentAttendanceStatus + "\"";
                            TodayScheduleItem session = new Gson().fromJson("{\"className\":\"Lớp thử\","
                                    + "\"attendanceSessionId\":\"test-session\",\"attendanceSessionStatus\":\"OPEN\","
                                    + "\"studentAttendanceStatus\":" + mark + "}", TodayScheduleItem.class);
                            feed.setValue(UiState.success(Collections.singletonList(session)));
                            opened.countDown();
                        }
                    });
                }
            }).get(AttendanceViewModel.class);
        }
    }

    @Test public void studentWaitingOnScreenDiscoversNewSessionById() throws InterruptedException {
        try (ActivityScenario<LoginActivity> host = ActivityScenario.launch(LoginActivity.class)) {
            StudentEntry entry = new StudentEntry();
            host.onActivity(activity -> {
                activity.getSupportFragmentManager().beginTransaction()
                        .replace(android.R.id.content, entry).commitNow();
                assertEquals(View.GONE, entry.requireView().findViewById(R.id.btnAttendanceAction).getVisibility());
            });
            assertTrue("Expected the open session to appear on the next poll", entry.opened.await(10, TimeUnit.SECONDS));
            host.onActivity(activity -> {
                Button action = entry.requireView().findViewById(R.id.btnAttendanceAction);
                assertEquals(View.VISIBLE, action.getVisibility());
                assertEquals(activity.getString(R.string.nav_attendance), action.getText().toString());
            });
        }
    }

    @Test public void studentCanRetryFailureButCannotCheckInAfterReloadingASuccess() {
        try (ActivityScenario<LoginActivity> host = ActivityScenario.launch(LoginActivity.class)) {
            StudentEntry entry = new StudentEntry();
            entry.waitForDiscovery = false;
            host.onActivity(activity -> {
                activity.getSupportFragmentManager().beginTransaction()
                        .replace(android.R.id.content, entry).commitNow();
                View screen = entry.requireView();
                Button action = screen.findViewById(R.id.btnAttendanceAction);

                entry.checkIn.setValue(UiState.error("", 40012, null));
                assertEquals(View.VISIBLE, action.getVisibility());
                assertEquals(activity.getString(R.string.attendance_retry), action.getText().toString());

                entry.checkIn.setValue(UiState.success(new Gson().fromJson(
                        "{\"sessionId\":\"test-session\",\"status\":\"PRESENT\"}", AttendanceCheckInResponse.class)));
                assertEquals(View.GONE, action.getVisibility());

                entry.studentAttendanceStatus = "PRESENT";
                screen.findViewById(R.id.btnReloadOccurrences).performClick();
                assertEquals(View.GONE, action.getVisibility());
                TextView status = screen.findViewById(R.id.tvAttendanceState);
                assertEquals(activity.getString(R.string.attendance_recorded), status.getText().toString());

                StudentEntry reopened = new StudentEntry();
                reopened.waitForDiscovery = false;
                reopened.studentAttendanceStatus = "PRESENT";
                activity.getSupportFragmentManager().beginTransaction()
                        .replace(android.R.id.content, reopened).commitNow();
                assertEquals(View.GONE, reopened.requireView().findViewById(R.id.btnAttendanceAction).getVisibility());
            });
        }
    }
}
